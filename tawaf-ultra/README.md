# Tawaf Ultra

Watch face for the Galaxy Watch Ultra (480 × 480, Wear OS). It has a futuristic tool-watch layout
and a mirrored dial: large, raised Eastern Arabic numerals run counter-clockwise and all hands turn
counter-clockwise, like tawaf.

- **Option 1 · Tool:** the tool layout with a step-goal or seconds sub-dial.
- **Option 2 · Kaaba:** the same layout with a 3D Kaaba at the centre, mataf rings and a 24-hour prayer sub-dial.

## Status

1. `mockup/index.html`: interactive HTML mockup for tuning the design (open it in a browser). **Current stage: v3.**
2. Watch Face Format (WFF) build: not started.
3. Data app: not started (see the backlog).

## Feature backlog

WFF can't provide Hijri dates, prayer times, qibla or countdowns by itself: its date sources are
Gregorian only, and it has no location, compass or sunrise/sunset source. These come from our own
**complication data app**. It will be added to the existing Wear OS app in `watch/`, later.

- [ ] **Hijri date:** Umm al-Qura calendar, English or Arabic text.
- [ ] **Prayer times:** next prayer, time left, and all 5 times for the Option 2 prayer ring. The calculation method is not chosen yet (e.g. JAKIM).
- [ ] **Qibla bearing:** a fixed bearing in degrees, worked out from location. A live compass needle is not possible in a watch face.
- [ ] **Hajj countdown:** days to 9 Dhul Hijjah (Day of Arafah), or a date the user sets. Refreshes once a day.
- [ ] WFF watch face: user settings for accent, numerals, sub-dial, Hijri language, date bubble and design option.
- [ ] Always-on mode for both options.

## Fonts

DSEG7/DSEG14 (OFL-1.1, see `mockup/fonts/DSEG-LICENSE.txt`), Chakra Petch and Noto Kufi Arabic (Google Fonts, OFL).
