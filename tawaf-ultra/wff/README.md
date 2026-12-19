# Wal-Asr – Watch Face Format build

Resource-only Wear OS watch face (Watch Face Format **v2**, Wear OS 5+, minSdk 34) for the Galaxy Watch Ultra.

## Layers (bottom → top)

1. Base plate: `base_ccw` (mirrored numerals) or `base_cw` (standard numerals), chosen by the **Hand direction** setting.
2. Tawaf dot rings: always counter-clockwise, one turn per minute (`-[SECOND_MILLISECOND] * 6`), hidden in always-on.
3. Fixed art (`overlay_static`): day letters, icons, scales, unlit LCD segments (exported from the mockup).
4. Live data: active day, moon phase, date, month, steps, battery bars and %, AM/PM, LCD time, goal and battery needles.
5. Complication slots for our own data app (later): **Hijri date** (LCD second row) and **next prayer** (red window).
6. Hands: counter-clockwise on the mirrored base, clockwise on the standard base. All hand images pivot at the centre.

## Wal-Asr Data app (`dataapp/`)

A small Wear OS app that feeds the face (or any watch face) through complications, all calculated on the watch, offline:

| Complication | Example | Source |
| --- | --- | --- |
| Hijri date | `9 RAJAB 1448` | Android ICU Islamic calendar, Umm al-Qura |
| Next prayer (JAKIM) | `ASR 15:35` | per-zone model below; sent as a timeline so it switches at each prayer time |
| Days to Hajj | `148D` | days to the next 9 Dhul Hijjah (Umm al-Qura) |
| Qibla bearing | `293°` | great-circle bearing to the Kaaba from the last detected position |

Prayer times follow JAKIM's zone system: open the app and tap **Detect my zone** (or **Choose zone**). The zone is found
offline from simplified JAKIM zone outlines (mptwaktusolat/malaysia.geojson). Times use standard solar equations
(Fajr/Isha 18°, Shafi'i Asr, 0.833° sunrise/sunset) with a per-zone reference latitude and per-prayer offsets fitted to
JAKIM e-Solat history (Aug 2022 – Mar 2024, mptwaktusolat/api-waktusolat; `tools/jakim/fit_zones.py`). SGR01 (Bangi,
Hulu Langat, Petaling, Sepang, Gombak) matches all 609 official days within 1 minute (77% to the exact minute); most zones
are within 1 minute, a few Kedah/Negeri Sembilan zones within 2–4 minutes. The per-zone maximum is shown in the app.

On the face: long-press → Customise → Complications → set **Hijri date** slot to *Wal-Asr Data → Hijri date* and the
**Next prayer** slot to *Wal-Asr Data → Next prayer (JAKIM)*. Until then the slots show today's date and heart rate.

## Build

```bash
python3 tools/gen_watchface.py                 # regenerate res/raw/watchface.xml (edit the generator, not the XML)
pip install xmlschema && git clone --depth 1 https://github.com/google/watchface /tmp/watchface
python3 tools/validate.py /tmp/watchface 2     # validate against Google's WFF schema
./gradlew :watchface:assembleDebug :dataapp:assembleDebug   # needs the Android SDK; CI does this and publishes both APKs
```

CI uploads the debug APK as the `wal-asr-watchface-debug` artifact.

## Install on the watch

Enable developer options and wireless debugging on the watch, then:

```bash
adb connect <watch-ip>:<port>
adb install watchface-debug.apk
```

Then long-press the current watch face and choose **Wal-Asr**. The **Hand direction** setting is in the face's customise screen.

## Not yet verified on a device

- Text positions (steps, battery, LCD time) were placed from the mockup; WFF's text box alignment may need a few pixels of nudging after a first look on the watch.
- `[HEART_RATE]` is not shown yet (the reference shows battery % there).

## Fonts

DSEG7 / DSEG14 (OFL-1.1, see `watchface/FONTS-LICENSES-DSEG.txt`), Chakra Petch (OFL-1.1, Google Fonts).
