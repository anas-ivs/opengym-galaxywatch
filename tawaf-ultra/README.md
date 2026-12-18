# والعصر · Wal-Asr (project folder: tawaf-ultra)

Watch face for the Galaxy Watch Ultra (480 × 480, Wear OS). It has a futuristic tool-watch layout
and a mirrored dial: large, raised Eastern Arabic numerals run counter-clockwise and all hands turn
counter-clockwise, like tawaf.

The numerals and the Kaaba scene are **rendered in Blender** (`blender/`) and used as image layers.
WFF supports image layers, so the watch can use the same images.

- **Option 1 · Tool (v7, tactical skeuomorphic):**
  - gunmetal chapter ring with fine ticks and slim brushed-steel Kufi numerals (Blender);
  - micro-grain dial plate, thick gunmetal bezels and inset shadows on every LCD window, recessed screw heads;
  - etched tawaf rings around the pinion that turn slowly counter-clockwise, with an engraved Kaaba;
  - 270° concave battery dial, qibla micro-module, darker contoured hands, one crimson accent throughout.
- **Option 1 (v6 notes):** MD242-style tactical layout. Satin-gunmetal 3D numerals rendered in Blender. Brushed-silver day arc and goal gauge with a fine knurled texture. One recessed LCD module holding AM/PM, the time and the Hijri date. A moon-phase dial. The background is a faded mataf scene whose pilgrim layer turns slowly counter-clockwise (one turn every 2 minutes).
- **Option 2 · Mataf:** the rendered Kaaba scene (Kaaba, Hijr Ismail, Maqam Ibrahim, rings of pilgrims at night) fills the dial. Hijri date, qibla, next prayer, steps and heart rate, time and days to Hajj float over it on dark glass panels.

### Re-rendering the assets

Dial and hands (Blender as a Python module):

```bash
bl/bin/pip install bpy shapely uharfbuzz fonttools
bl/bin/python blender/render_dial.py  -- mockup/assets/dial.png <fontdir> blender/numeral_offsets.json 160
bl/bin/python blender/render_hands.py -- mockup/assets
```
`<fontdir>` holds kufi560.ttf / kufi700.ttf (Noto Kufi Arabic instances), ChakraPetch-Bold/SemiBold.ttf (Google Fonts, OFL).


```bash
python3 -m venv bl && bl/bin/pip install bpy fonttools   # bpy = Blender as a Python module
# Noto Kufi Arabic (OFL) from github.com/google/fonts, instanced to weight 800 with fontTools
NUM_OFFS=blender/numeral_offsets.json bl/bin/python blender/render_numerals.py -- kufi560.ttf numerals.png  # offsets centre each numeral (blender/numcheck.py)
bl/bin/python blender/render_mataf.py -- mataf.png          # full scene
bl/bin/python blender/render_mataf.py -- kaaba.png kaaba    # Kaaba only (shadow catcher)
bl/bin/python blender/render_mataf.py -- crowd.png crowd    # pilgrims from above (animated layer)
```

`mockup/assets/mataf_hero.png` and `mataf_bg.png` are `mataf.png` with a radial fade (the bg version is also darkened and blurred).

## Status

1. `mockup/index.html`: interactive HTML mockup for tuning the design (open it in a browser). **Current stage: v15.** Built from the user-supplied raw layers in `assets-raw/` (2048 px): base plate, tawaf dot rings, hour/minute/second hands, plus the reference composite. The v14 Blender mockup is kept as `mockup/v14.html`.
2. Watch Face Format (WFF) build: not started.
3. Data app: not started (see the backlog).

## Layers (v15, for Watch Face Studio)

Bottom to top: `base_plate.jpg` → `tawaf_rings.png` (rotate counter-clockwise about the centre, e.g. `-([SEC]*6)` for one turn a minute) → live complications/text → `hand_hour.png` → `hand_minute.png` → `hand_second.png`.
Each hand's hub is at the image centre (pivot 50%, 50%). In the mockup the hands are scaled to the reference composite's lengths: hour 56%, minute 87%, second 90%; the rings 37%.
Two bases: `base_plate_ccw.jpg` (mirrored numerals, default) is used with counter-clockwise hands; `base_plate.jpg` (standard numerals) with clockwise hands. The tawaf rings always turn counter-clockwise. In WFF this becomes a user setting that swaps the base image and the sign of the hand rotation.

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
- [ ] Moon phase: WFF has moon-phase data sources (`MOON_PHASE_*`).
- [ ] Pilgrim rotation in WFF: the crowd image rotated by a time expression inside a squashed group. Not verified yet.

## Fonts

DSEG7/DSEG14 (OFL-1.1, see `mockup/fonts/DSEG-LICENSE.txt`), Chakra Petch and Noto Kufi Arabic (Google Fonts, OFL).
