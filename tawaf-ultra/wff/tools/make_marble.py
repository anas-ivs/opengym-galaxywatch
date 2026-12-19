"""Marble mataf edition: white-marble hub, Kaaba x1.4, mataf x1.05, black LCD glass,
dark pilgrim rings, darker hand edges. Writes the 450 px watch-face drawables.
Run from tawaf-ultra/:  python3 wff/tools/make_marble.py
Rings and hands are processed in place: restore them from git (commit ae073ef) before re-running."""
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
RAW = 'assets-raw/'; D = 'wff/watchface/src/main/res/drawable/'
W, C, RD, KS = 2048, 1024, 370, 1.4
DIAL_DY = 10
HEXA = [(1024, 846.5), (1170, 989), (1170, 1086.5), (1024, 1221.5), (876.5, 1086.5), (876.5, 989)]
BIG = [(C + (x - C) * KS, C + (y - C) * KS) for x, y in HEXA]
rng = np.random.default_rng(7)

def noise(sz, octaves=6):
    out = np.zeros((sz, sz))
    for o in range(octaves):
        n = 2 ** (o + 2); g = rng.random((n + 1, n + 1))
        out += np.array(Image.fromarray((g * 255).astype('uint8')).resize((sz, sz), Image.BICUBIC), float) / 255 / (1.7 ** o)
    return out / out.max()

def marble(S):
    n1 = noise(S); yy, xx = np.mgrid[0:S, 0:S]
    v = np.abs(np.sin((xx * 0.9 + yy * 0.45) / 38.0 + n1 * 9.0)); veins = (1 - v) ** 6 * 0.55
    v2 = np.abs(np.sin((xx * 0.3 - yy * 0.8) / 23.0 + n1 * 13.0)); veins2 = (1 - v2) ** 10 * 0.5
    veins = np.array(Image.fromarray((veins * 255).astype('uint8')).filter(ImageFilter.GaussianBlur(2.5)), float) / 255
    lum = 0.93 + 0.05 * noise(S, 4) - 0.16 * veins - 0.08 * veins2
    r = np.hypot(xx - S / 2, yy - S / 2)
    lum *= 1 - 0.10 * np.clip((r - RD * 0.55) / (RD * 0.45), 0, 1) ** 2
    lum += 0.012 * np.sin(r / 6.0)
    return Image.fromarray(np.stack([lum * 246, lum * 244, lum * 238], -1).clip(0, 255).astype('uint8')).convert('RGBA')

MARBLE = marble(2 * RD + 40)

def build(src, dst):
    base = Image.open(RAW + src).convert('RGBA'); orig = base.copy()
    # black LCD glass, divider kept as a thin grey line
    ba = np.array(base).astype(float); L = ba[..., :3].mean(-1); yy, xx = np.mgrid[0:W, 0:W]
    inr = (xx > 190) & (xx < 810) & (yy > 1140) & (yy < 1490)
    glass = inr & (L > 150); g = 12 + (L - 180) * 0.18
    div = inr & (L > 95) & (L <= 150) & (xx > 215) & (xx < 785) & (yy > 1360) & (yy < 1382)
    for ch in range(3):
        ba[..., ch] = np.where(glass, np.clip(g + ch * 1.2, 6, 30), ba[..., ch])
        ba[..., ch] = np.where(div, 58, ba[..., ch])
    out = Image.fromarray(ba.astype('uint8')); lcd_src = out.copy()
    # D/M labels removed from the art (redrawn in the overlay, centred above their bubbles): inpaint the glyph pixels
    import cv2
    arr = np.array(out.convert('RGB'))
    mask = np.zeros(arr.shape[:2], np.uint8)
    for x0, y0, x1, y1 in ((428, 547, 474, 600), (460, 774, 510, 823)):
        reg = arr[y0:y1, x0:x1].mean(-1)
        mask[y0:y1, x0:x1] = (reg > np.percentile(reg, 50) + 25).astype(np.uint8) * 255
    mask = cv2.dilate(mask, np.ones((7, 7), np.uint8))
    arr = cv2.inpaint(arr, mask, 9, cv2.INPAINT_TELEA)
    out = Image.fromarray(arr).convert('RGBA')
    # wordmark nudged left so it clears the lowered BATT dial
    x0, y0, x1, y1, sx = 628, 1698, 830, 1788, 30
    arr = np.array(out).astype(float); reg = arr[y0:y1, x0:x1].copy()
    lum = reg[..., :3].mean(-1); red = (reg[..., 0] - reg[..., 1]) > 40
    txt = (lum > 55) | red
    txt = np.array(Image.fromarray((txt * 255).astype('uint8')).filter(ImageFilter.MaxFilter(3))) > 0
    bg = reg.copy()
    for yy in range(reg.shape[0]):
        ok = ~txt[yy]
        if ok.any(): bg[yy][~ok] = np.median(reg[yy][ok], 0)
    arr[y0:y1, x0:x1] = bg
    tm = np.zeros(txt.shape); tm[txt] = 1
    arr[y0:y1, x0 - sx:x1 - sx] = np.where(tm[..., None] > 0, reg, arr[y0:y1, x0 - sx:x1 - sx])
    out = Image.fromarray(arr.astype('uint8'))
    # BATT dial moved down so it clears the larger mataf (DIAL_DY watch px)
    dy = round(DIAL_DY * W / 450); dcx, dcy, dr = 1024, 1594, 226
    dm = Image.new('L', (W, W)); ImageDraw.Draw(dm).ellipse([dcx - dr, dcy - dr, dcx + dr, dcy + dr], fill=255)
    dial = out.copy(); dial.putalpha(dm.filter(ImageFilter.GaussianBlur(1.5)))
    ring = np.array(out)[dcy - 270:dcy + 270, dcx - 270:dcx + 270, :3].reshape(-1, 3)
    fill = tuple(int(v) for v in np.median(ring, 0)) + (255,)
    plate = Image.new('RGBA', (W, W), fill); out.paste(plate, (0, 0), dm.filter(ImageFilter.GaussianBlur(3)))
    out.alpha_composite(dial, (0, dy))
    # marble disc (hole for the enlarged Kaaba)
    m = Image.new('L', (W, W)); d = ImageDraw.Draw(m)
    d.ellipse([C - RD, C - RD, C + RD, C + RD], fill=255); d.polygon(BIG, fill=0)
    m = m.filter(ImageFilter.GaussianBlur(1.2))
    layer = Image.new('RGBA', (W, W)); layer.paste(MARBLE, (C - MARBLE.width // 2, C - MARBLE.height // 2)); layer.putalpha(m)
    out.alpha_composite(layer)
    # recess shadow under the rim
    sh = Image.new('L', (W, W)); ds = ImageDraw.Draw(sh)
    ds.ellipse([C - RD - 40, C - RD - 40, C + RD + 40, C + RD + 40], fill=255); ds.ellipse([C - RD + 10, C - RD + 18, C + RD - 10, C + RD + 2], fill=0)
    sh = Image.composite(sh.filter(ImageFilter.GaussianBlur(22)), Image.new('L', (W, W)), m)
    dk = Image.new('RGBA', (W, W), (40, 38, 35, 255)); dk.putalpha(sh.point(lambda v: int(v * 0.55))); out.alpha_composite(dk)
    # Kaaba x1.4 with soft shadow on the marble
    ks = Image.new('L', (W, W)); ImageDraw.Draw(ks).polygon([(x + 34, y + 50) for x, y in BIG], fill=150)
    dk = Image.new('RGBA', (W, W), (40, 38, 35, 255)); dk.putalpha(ks.filter(ImageFilter.GaussianBlur(34))); out.alpha_composite(dk)
    km = Image.new('L', (W, W)); ImageDraw.Draw(km).polygon(HEXA, fill=255)
    kaaba = orig.copy(); kaaba.putalpha(km.filter(ImageFilter.GaussianBlur(1)))
    kaaba = kaaba.resize((int(W * KS), int(W * KS)), Image.LANCZOS); off = int(C - C * KS)
    out.alpha_composite(kaaba.crop((-off, -off, -off + W, -off + W)))
    # thin metal bevel ring at the marble edge
    bev = Image.new('RGBA', (W, W)); bd = ImageDraw.Draw(bev)
    bd.ellipse([C - RD - 9, C - RD - 9, C + RD + 9, C + RD + 9], outline=(70, 72, 76, 255), width=10)
    bd.ellipse([C - RD - 4, C - RD - 4, C + RD + 4, C + RD + 4], outline=(150, 152, 156, 255), width=3)
    out.alpha_composite(bev)
    small = out.convert('RGB').resize((450, 450), Image.LANCZOS); small.save(D + dst)
    if dst == 'base_ccw.png':
        # LCD panel as its own layer, drawn above the mataf and pilgrim rings (same art in both bases)
        pm = Image.new('L', (W, W)); ImageDraw.Draw(pm).rounded_rectangle([560, 1103, 832, 1508], radius=48, fill=255)
        pm.paste(255, (560, 1103, 700, 1508))
        pm = pm.resize((450, 450), Image.LANCZOS)
        panel = lcd_src.convert('RGB').resize((450, 450), Image.LANCZOS).convert('RGBA'); panel.putalpha(pm); panel.save(D + 'lcd_panel.png')

build('base_plate_ccw_thin.png', 'base_ccw.png')
build('base_plate_cw_thin.png', 'base_cw.png')

# pilgrims: dark grey dots on the white marble
r = np.array(Image.open(D + 'tawaf_rings.png').convert('RGBA'))
r[..., 0], r[..., 1], r[..., 2] = 70, 72, 76; r[..., 3] = (r[..., 3] * 0.85).astype('uint8')
Image.fromarray(r).save(D + 'tawaf_rings.png')

# hands: darken the outer edge band and add a thin dark outline
for name in ('hand_hour', 'hand_minute', 'hand_second'):
    h = Image.open(D + name + '.png').convert('RGBA'); A = h.split()[3]
    grow = A.filter(ImageFilter.MaxFilter(3)); shrink = A.filter(ImageFilter.MinFilter(3))
    ha = np.array(h).astype(float); band = (np.array(A, float) - np.array(shrink, float)) / 255
    ha[..., :3] *= (1 - 0.55 * band[..., None])
    stroke = Image.new('RGBA', h.size, (18, 19, 21, 255)); stroke.putalpha(grow)
    stroke.alpha_composite(Image.fromarray(ha.clip(0, 255).astype('uint8'))); stroke.save(D + name + '.png')
print('marble edition written')
