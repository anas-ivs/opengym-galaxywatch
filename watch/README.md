# openGym for Galaxy Watch

A standalone Wear OS app for [openGym](https://github.com/DuarteSantos8/openGym) self-hosters.
It pairs with your own server the same way the phone app does and shows today's plan.
Workout control, timers and the exercise views follow (see `../docs/PROPOSAL.md`).

Status: steps 1–3 of the proposal: project, CI, pairing, Today screen.

## Build

The APK is built by GitHub Actions on every push that touches `watch/`
(workflow "Watch APK"). Download `opengym-watch-debug` from the run's artifacts.

Locally, with Android Studio (JDK 17+, Android SDK 36):

```sh
cd watch
./gradlew assembleDebug        # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest
```

## Install on the watch (Galaxy Watch Ultra, Wear OS 6)

1. On the watch: Settings → About watch → Software → tap *Software version* five times to unlock
   Developer options.
2. Settings → Developer options → turn on *ADB debugging* and *Wireless debugging*. Keep the
   watch on the same Wi-Fi as your computer (set Wi-Fi to *Always on* while you do this).
3. Under *Wireless debugging* choose *Pair new device*; it shows a code, an IP and a port.
4. On the computer:

```sh
adb pair <ip>:<pairing-port>      # enter the code shown on the watch
adb connect <ip>:<port>           # the port listed on the Wireless debugging screen
adb install -r app-debug.apk
```

## Pair with your openGym server

1. In openGym on your phone or PC (signed in): Settings → *Pair the mobile app*. It shows an
   8-character code that lasts 5 minutes.
2. On the watch: open openGym → *Server* → type your instance's address (for example
   `gym.example.com`, or `http://192.168.1.20:8080` at home) → *Pairing code* → type the code
   → *Pair*.

The watch stores the same Bearer token the phone app would. *Disconnect* forgets it. Signing
out everywhere in openGym revokes it too.

## What it reads

`GET /api/data` (the whole profile document) when `GET /api/data/rev` says it changed.
Today's routines come from `dayPlan` (a per-date override, `"rest"` wins) and `week`
(weekday → routine ids). The planner's floating queue is not read yet.
