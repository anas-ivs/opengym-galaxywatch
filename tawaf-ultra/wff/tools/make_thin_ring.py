#!/usr/bin/env python3
"""Rebuild a base plate with a thinner numeral (chapter) ring.

The supplied base has its numeral band at r = 900..1020 (of 1024). The new band runs
r = R_NEW..1020: the inner dial (r < 900) is scaled up by SCALE = R_NEW / 900 to fill the freed
space, then a clean band (radial profile of the original, no numerals) is drawn on top with
smaller numerals and the screws moved onto it.

Usage: python3 make_thin_ring.py <base_in.jpg> <base_out.png> <ccw|cw> <kufi.ttf>
"""
import math, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

R_OLD, R_NEW, R_OUT = 900, 960, 1022
SCALE = R_NEW / R_OLD
SRC, DST, DIR, FONT = sys.argv[1:5]
N = 2048; C = N / 2

src = Image.open(SRC).convert('RGB')
arr = np.asarray(src).astype(np.float32)

# 1. inner dial scaled up about the centre
big = src.resize((round(N * SCALE),) * 2, Image.LANCZOS)
o = (big.size[0] - N) // 2
out = big.crop((o, o, o + N, o + N))

# 2. radial profile of the original band, averaged over clean angles (between numerals, away from screws)
def sample(r, a):
    x = C + r * math.sin(math.radians(a)); y = C - r * math.cos(math.radians(a))
    return arr[int(y), int(x)]
clean = [a + d for a in (15, 75, 105, 165, 195, 255, 285, 345) for d in (-4, -2, 0, 2, 4)]
prof = {r: np.median([sample(r, a) for a in clean], axis=0) for r in range(R_OLD - 6, R_OUT + 1)}

# 3. draw the new band: map r in [R_NEW-6, R_OUT] onto the old profile [R_OLD-6, R_OUT]
yy, xx = np.mgrid[0:N, 0:N]
rr = np.hypot(xx - C + .5, yy - C + .5)
band = rr >= R_NEW - 6   # everything outward is redrawn, so no old numerals survive at the edge
t = (rr[band] - (R_NEW - 6)) / (R_OUT - (R_NEW - 6))
r_old = np.clip((R_OLD - 6) + t * (R_OUT - (R_OLD - 6)), R_OLD - 6, R_OUT).astype(int)
lut = np.stack([prof[r] for r in range(R_OLD - 6, R_OUT + 1)])
o_arr = np.asarray(out).astype(np.float32).copy()
grain = np.random.default_rng(7).normal(0, 2.2, size=r_old.shape)[:, None]   # brushed-metal grain
o_arr[band] = np.clip(lut[r_old - (R_OLD - 6)] + grain, 0, 255)
o_arr[rr > R_OUT + 1] = 0   # outside the dial: black, as in the original
out = Image.fromarray(o_arr.astype(np.uint8))

# 4. smaller numerals, centred in the new band (upright, light grey like the original)
DIG = '٠١٢٣٤٥٦٧٨٩'
font = ImageFont.truetype(FONT, 60)
layer = Image.new('RGBA', (N, N), (0, 0, 0, 0)); d = ImageDraw.Draw(layer)
shadow = Image.new('RGBA', (N, N), (0, 0, 0, 0)); ds = ImageDraw.Draw(shadow)
r_num = (R_NEW + R_OUT) / 2 + 1
for h in range(1, 13):
    a = (-h if DIR == 'ccw' else h) * 30
    x = C + r_num * math.sin(math.radians(a)); y = C - r_num * math.cos(math.radians(a))
    s = ''.join(DIG[int(ch)] for ch in str(h))
    d.text((x, y), s, font=font, fill=(222, 223, 225, 255), anchor='mm')
    ds.text((x + 2, y + 3), s, font=font, fill=(0, 0, 0, 200), anchor='mm')
shadow = shadow.filter(ImageFilter.GaussianBlur(2.5))
out = out.convert('RGBA'); out.alpha_composite(shadow); out.alpha_composite(layer)

# 5. screws: copy one from the original (at 45 deg, r ~ 966) onto the new band at the 45-degree positions
sx = int(C + 966 * math.sin(math.radians(45))); sy = int(C - 966 * math.cos(math.radians(45)))
patch = src.crop((sx - 18, sy - 18, sx + 18, sy + 18)).convert('RGBA')
m = Image.new('L', (36, 36), 0); ImageDraw.Draw(m).ellipse((4, 4, 32, 32), fill=255); m = m.filter(ImageFilter.GaussianBlur(1.2))
patch.putalpha(m)
for a in (45, 135, 225, 315):
    x = C + r_num * math.sin(math.radians(a)); y = C - r_num * math.cos(math.radians(a))
    out.alpha_composite(patch.resize((30, 30), Image.LANCZOS), (int(x) - 15, int(y) - 15))

out.convert('RGB').save(DST)
print('saved', DST, 'scale', round(SCALE, 5))
