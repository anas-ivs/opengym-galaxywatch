# openGym on Galaxy Watch: study and proposal

Status: proposal, awaiting approval. No code yet.
Date: 2026-10-21

## 1. What openGym is (verified from source)

openGym is a self-hosted gym and body-weight tracker by Duarte Santos, AGPL-3.0-or-later.
Canonical source: https://github.com/DuarteSantos8/openGym (mirror: https://gitlab.com/DuarteSantos8/opengym).
Current version studied: v1.4.1 (commit e348fc17, 2026-10-13).

| Part | Tech |
|---|---|
| Frontend | React 19 + Vite, Zustand store, PWA. No TypeScript, no linter. |
| Backend | Node, no framework (`api/server.js`), JSON files under `./data`, one blob per user |
| Auth | WebAuthn passkeys (browser) or Bearer token (paired phone). Optional password login |
| Phone app | Capacitor shell of the same web app (`ch.duartesantos.opengym`), minSdk 23, targetSdk 35. Sideloaded APK, not on Play Store |
| Exercise library | 1,324 exercises, each with `img` (webp) and `gif` (mp4) media |
| Watch support | None. Roadmap only mentions an Apple Watch rest timer "later" (v1.4.8+, 2027) |

### Two deployment flavours (this decides the watch architecture)

| | Self-hosted | Standalone phone app |
|---|---|---|
| Data lives | on your server (`state-<uid>.json`) | only on the phone |
| Phone talks to server | yes, Bearer token after pairing | no (unless paired to a self-hosted server) |
| Watch can reach data via | HTTP API | only through the phone |

### Data model the watch needs

- **Routine**: `{ id, name, emoji, ex: [...] }`, mapped to weekdays via `week` (0 = Sunday) and per-date overrides in `dayPlan`.
- **Active session** (`S.active`): `{ id, d, start, routineIds, name, bw, cur, entries[] }`.
  Each entry: `{ id (exercise id), target, plan, sets[] }`.
  Set shapes by mode: reps `{ w, r, done }`, timed `{ sec, w, done }`, cardio `{ min, speed, done }`. Optional `rir` or `rpe`.
- **Supersets**: consecutive entries grouped into "units"; rest starts only after the last exercise of a unit.
- **Finished workout**: `{ id, d, start, end, routineId, name, bw, vol, prs[], entries[] }` appended to `workouts[]`.
- **Timers** (`frontend/src/store/useUI.js`): a **rest timer** (`restSec`, default 90, ±seconds, skip, beeps at 3 s, vibrate at 0) and a separate **work timer** for timed holds (logs elapsed seconds on early finish). They never run together.

### Sync contract (server API, from `api/openapi.yaml`)

- `POST /api/pair/create` (from a signed-in browser) mints an 8-char code, valid 5 min, one-shot.
- `POST /api/pair/redeem {code}` returns `{ token, user }`. Then `Authorization: Bearer <token>`. Token lasts `SESSION_DAYS` (default 90); `GET /api/me` renews it past half-life.
- `GET /api/data` returns the whole state plus `rev`. `GET /api/data/rev` is the cheap poll.
- `PUT /api/data { state, baseRev }` is a conditional whole-document replace. 409 returns the current doc; the client merges and retries. Writers that do not stamp changes get their deletions and edits stamped server-side, and fields they never knew are kept.
- **Critical constraint**: the server **strips `active` on every save**. A live, in-progress workout never reaches the server. "A running session belongs to the device running it."
- `POST /api/push/rest-timer {seconds, deviceId}` schedules a Web Push "rest over" alert. Useful only to browsers with a push subscription.
- CORS reflects any origin without credentials, so a non-browser client can only use Bearer. Plain `http://` home servers are allowed for pairing.

### Phone app native layer (relevant bridge points)

`frontend/android/.../RestAlertPlugin.java` + `RestTimerService.java`: the phone already runs the rest countdown as a native foreground service with an ongoing notification and pause / −15 s / +15 s / skip actions, and emits `rest` events (`endsAt, totalMs, leftMs, paused`) back to the WebView. This is the natural place to mirror the timer to a watch.

## 2. Galaxy Watch platform facts (verified Oct 2026)

- Galaxy Watch4 and newer run **Wear OS**. Tizen watches (Watch3 and earlier) can no longer install apps: Samsung closed the Tizen watch store on 30 Sept 2025. A new app must target Wear OS.
- Wear OS has **no WebView**. The watch UI cannot reuse the React app. It must be native Kotlin with **Compose for Wear OS** (current stable line 1.6.x; Wear OS 6 guidance says compileSdk/targetSdk 36).
- **Networking**: a Wear OS app uses normal HTTP (OkHttp/Ktor). Traffic is proxied through the phone's Bluetooth link when connected, else Wi-Fi/LTE. Google advises direct network sync over the Data Layer for anything that is not phone-to-watch RPC.
- **Data Layer API** (MessageClient/DataClient, phone ↔ watch over Bluetooth): requires the watch app and the phone app to have the **same applicationId and the same signing certificate**. Payloads are capped at about 100 KB per message. It does not work with an iPhone-paired watch.
- **Health Services** `ExerciseClient` (androidx.health.services.client 1.1.0-rc) gives heart rate, calories and an exercise session the OS treats as a workout. Optional for us.
- **Sideloading**: Developer options → ADB debugging → wireless debugging, then `adb connect <ip:port>` and `adb install`. No Play Store needed, same as openGym's own distribution philosophy.
- Play Store (if ever) requires 64-bit builds from 15 Sept 2026; irrelevant for sideloading.

## 3. Architecture options

### Option A: Standalone watch app that talks to your openGym server

Watch pairs with a code (same `pair/create` → `pair/redeem` flow the phone uses), pulls routines and history with `GET /api/data`, runs the workout session **on the watch**, and at finish appends the workout to `workouts[]` and pushes with `baseRev`.

| Pros | Cons |
|---|---|
| No changes to the phone app or server | Watch cannot mirror a session started on the phone (`active` is never synced). Phone and watch are alternative drivers, not a live mirror |
| Works with the official signed phone APK | Requires a self-hosted server; useless for the standalone phone flavour |
| Works over Wi-Fi/LTE without the phone | Whole-document sync; the watch must parse a state blob that can be large (up to 5 MiB; typical is far smaller) |
| Simplest to build and test | Rest-timer push from the server does not reach the watch; the watch runs its own timer (fine) |

### Option B: Companion watch app bridged to the phone app over the Data Layer

The watch mirrors and controls the phone's live session: next/prev exercise, check a set off, adjust weight/reps, rest timer with ±15 s/skip. The phone stays the source of truth and syncs to the server as it does today.

| Pros | Cons |
|---|---|
| True remote control and live timer mirror, exactly the "interface for control" ask | Same applicationId + same signing key required. You must build and sign **your own** phone APK from openGym source; the official APK cannot be bridged |
| Works for both flavours (self-hosted and standalone) | Needs a new Capacitor plugin on the phone (Kotlin/Java: `WearableListenerService`, `MessageClient`) plus small JS hooks in `useUI.js` / `useStore.js` to publish session and timer state and accept commands |
| Watch holds no credentials, no server code | Watch is useless without the phone nearby (Bluetooth) |
| | Carrying a fork of the phone app, or upstreaming it (upstream requires a CLA that grants relicensing rights; see `CLA.md`) |

### Option C: Hybrid (A now, B later)

Build the watch app with a clean "session repository" interface. Phase 1 backs it with the server (A). Phase 2 adds a Data Layer backend (B) if you decide to build your own phone APK. Screens and timer logic are shared.

## 4. Recommendation

**Option C, starting with A**, under these assumptions (please confirm):

1. You self-host openGym (or can). Without a server, only B is possible.
2. "Graphic view of exercise" means the animated exercise demo (the `gif` mp4 from the exercise library) plus a small progress chart (volume or top weight per session for the current exercise, from `workouts[]`). Both are feasible on the watch; the demo clip needs a media URL (your server's `/gif/<id>.mp4` or the CDN the phone app uses).
3. You are fine sideloading the watch app over ADB.
4. Your watch is a Galaxy Watch4 or newer (Wear OS).

Why A first: it needs nothing from the phone app, nothing signed with someone else's key, and a session on the watch is already a complete product (plan → sets → rest timer → finished workout synced to the server, visible on phone and desktop). B is additive.

## 5. Proposed watch app

**Stack**: Kotlin, Compose for Wear OS 1.6.x, Horologist (lists, media), Ktor or OkHttp + kotlinx.serialization, DataStore for the pairing token and the cached state, a foreground service for the timer with an **Ongoing Activity** chip on the watch face, Vibrator for haptics. Single-module Gradle project, `minSdk 30` (Wear OS 3), `targetSdk 36`. Project name in this repo: `watch/`.

**Screens** (swipe-dismiss navigation, round-screen safe):

1. **Pair**: enter the 8-char code (watch keyboard or rotary picker) + server URL. Stores Bearer token. Shows `GET /api/me` name.
2. **Today**: today's routine from `week` / `dayPlan`, "Start", other routines, freestyle.
3. **Control (session)**: exercise name, set list with weight × reps steppers (rotary bezel adjusts the focused number), check-off, Prev/Next unit, superset banner, "Finish". Checking the last set of a unit starts the rest timer.
4. **Timer**: full-screen rest countdown ring, −15 s / +15 s / Skip, haptic at 3-2-1 and at 0, ongoing-activity chip when you leave the screen. Work timer for timed holds, logs actual seconds on early stop.
5. **Graphic**: exercise demo clip (looping mp4) and a mini chart of the last 10 sessions for that exercise; "Last time" sets line.
6. **Finish**: duration, sets done, volume, PRs; then `PUT /api/data` with `baseRev`, retry on 409 by re-reading and re-appending.

**Optional later**: Health Services exercise session (heart rate on the Control screen, workout logged to Samsung Health), a Tile showing today's routine with a Start button, a complication for "rest left".

## 6. Phased plan

| Phase | Scope | Est. effort |
|---|---|---|
| 0 | Repo scaffold, Gradle, CI build of a debug APK, this doc | 0.5 day |
| 1 | Pairing + `GET /api/data` + Today screen (read-only) | 1 day |
| 2 | Session Control + rest/work timers + haptics + ongoing activity | 2–3 days |
| 3 | Finish + conditional `PUT` with 409 merge (append-only, never touching other lists) | 1 day |
| 4 | Graphic view: demo clip + mini chart | 1 day |
| 5 | Polish: rotary input, offline cache, token renewal, Tile | 1–2 days |
| B | Data Layer backend + Capacitor plugin in a phone-app fork | 3–4 days, only if wanted |

## 7. Risks and open points

- Sync: the watch writes the whole document. To stay safe it will only append to `workouts[]` on a freshly read revision and never resend lists it did not read. The server's stamping rules for non-stamping writers cover deletes/edits, but a 409 loop under heavy concurrent phone use is possible; the watch retries with backoff.
- Media on the watch: looping mp4 playback on Wear OS is supported but costs battery; the Graphic screen is on demand, not during the set list.
- Upstream contribution: possible later, but openGym's CLA grants the maintainer relicensing rights; decide before sending anything upstream.
- The demo site `opengym.duarte-santos.ch` could not be reached from this environment (network policy). All facts above come from the GitLab mirror source at v1.4.1 and official Android documentation.

## Sources

- https://gitlab.com/DuarteSantos8/opengym (v1.4.1: `api/openapi.yaml`, `docs/MOBILE.md`, `frontend/src/store/useUI.js`, `frontend/src/views/Workout.jsx`, `frontend/android/.../RestAlertPlugin.java`, `ROADMAP.md`, `CLA.md`)
- https://developer.android.com/training/wearables/data/network-access
- https://developer.android.com/training/wearables/data-layer
- https://developer.android.com/training/wearables/versions/6/setup
- https://developer.android.com/jetpack/androidx/releases/wear-compose
- https://developer.android.com/training/wearables/health-services/active
- https://heise.de/-10626720 (Tizen watch store closure)
- https://capawesome.io/blog/how-to-build-a-wear-os-app-for-your-capacitor-app/
