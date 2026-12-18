# Wal-Asr – Watch Face Format build

Resource-only Wear OS watch face (Watch Face Format **v2**, Wear OS 5+, minSdk 34) for the Galaxy Watch Ultra.

## Layers (bottom → top)

1. Base plate: `base_ccw` (mirrored numerals) or `base_cw` (standard numerals), chosen by the **Hand direction** setting.
2. Tawaf dot rings: always counter-clockwise, one turn per minute (`-[SECOND_MILLISECOND] * 6`), hidden in always-on.
3. Fixed art (`overlay_static`): day letters, icons, scales, unlit LCD segments (exported from the mockup).
4. Live data: active day, moon phase, date, month, steps, battery bars and %, AM/PM, LCD time, goal and battery needles.
5. Complication slots for our own data app (later): **Hijri date** (LCD second row) and **next prayer** (red window).
6. Hands: counter-clockwise on the mirrored base, clockwise on the standard base. All hand images pivot at the centre.

## Build

```bash
python3 tools/gen_watchface.py                 # regenerate res/raw/watchface.xml (edit the generator, not the XML)
pip install xmlschema && git clone --depth 1 https://github.com/google/watchface /tmp/watchface
python3 tools/validate.py /tmp/watchface 2     # validate against Google's WFF schema
./gradlew :watchface:assembleDebug             # needs the Android SDK; CI does this in .github/workflows/walasr-watchface.yml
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
