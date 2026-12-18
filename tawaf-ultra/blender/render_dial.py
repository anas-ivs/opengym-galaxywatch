# Wal-Asr: render the fixed dial as one 3D image (960x960 = 2x of the 480 px watch).
# Coordinates: "watch" = SVG px with y down, centre (0,0). Inner dial parts use the SVG's
# scale(.95) "local" frame, converted by L(). Moving/dynamic parts are overlays in the mockup.
import bpy, math, sys, os, json
from mathutils import Vector
import shapely
from shapely.geometry import Point, Polygon, box, LineString
from shapely.ops import unary_union
from shapely import affinity

ARGS = sys.argv[sys.argv.index('--') + 1:]
OUT, FONTDIR, OFFS = ARGS[0], ARGS[1], json.load(open(ARGS[2]))
SAMPLES = int(ARGS[3]) if len(ARGS) > 3 else 160

bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene
sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'
sc.cycles.samples = SAMPLES; sc.cycles.use_denoising = True
sc.render.resolution_x = sc.render.resolution_y = 960
sc.render.film_transparent = True
sc.view_settings.view_transform = 'AgX'; sc.view_settings.look = 'AgX - Base Contrast'

S = .95
ZK = 1.6  # height exaggeration so stacked plates cast readable shadows
def L(x, y): return (x * S, -y * S)          # local (scaled) SVG -> Blender
def W(x, y): return (x, -y)                  # watch SVG -> Blender
def pt(r, a): return (r * math.sin(math.radians(a)), -r * math.cos(math.radians(a)))  # SVG polar (0=12 o'clock, clockwise)

# ---------------- materials ----------------
def node_mat(name, color, rough=.4, metal=0., aniso=0., clear=0., emit=None, bump=None, bscale=1.):
    m = bpy.data.materials.new(name); nt = m.node_tree if m.node_tree else None
    m.use_nodes = True; nt = m.node_tree; b = nt.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = (*color, 1); b.inputs['Roughness'].default_value = rough
    b.inputs['Metallic'].default_value = metal
    if aniso: b.inputs['Anisotropic'].default_value = aniso
    if clear: b.inputs['Coat Weight'].default_value = clear; b.inputs['Coat Roughness'].default_value = .05
    if emit: b.inputs['Emission Color'].default_value = (*emit[0], 1); b.inputs['Emission Strength'].default_value = emit[1]
    if bump:
        tc = nt.nodes.new('ShaderNodeTexCoord')
        if bump == 'grain':
            tx = nt.nodes.new('ShaderNodeTexNoise'); tx.inputs['Scale'].default_value = 900 * bscale; tx.inputs['Detail'].default_value = 8
            nt.links.new(tc.outputs['Object'], tx.inputs['Vector']); out = tx.outputs['Fac']; strength = .25
        elif bump == 'brush':
            mp = nt.nodes.new('ShaderNodeMapping'); mp.inputs['Scale'].default_value = (1, 160 * bscale, 1)
            tx = nt.nodes.new('ShaderNodeTexNoise'); tx.inputs['Scale'].default_value = 6; tx.inputs['Detail'].default_value = 10
            nt.links.new(tc.outputs['Object'], mp.inputs['Vector']); nt.links.new(mp.outputs['Vector'], tx.inputs['Vector']); out = tx.outputs['Fac']; strength = .12
        elif bump == 'knurl':
            w1 = nt.nodes.new('ShaderNodeTexWave'); w2 = nt.nodes.new('ShaderNodeTexWave')
            for w, rot in ((w1, 45), (w2, -45)):
                mp = nt.nodes.new('ShaderNodeMapping'); mp.inputs['Rotation'].default_value = (0, 0, math.radians(rot))
                nt.links.new(tc.outputs['Object'], mp.inputs['Vector']); nt.links.new(mp.outputs['Vector'], w.inputs['Vector'])
                w.inputs['Scale'].default_value = .9 * bscale; w.wave_profile = 'SAW'
            mx = nt.nodes.new('ShaderNodeMath'); mx.operation = 'MINIMUM'
            nt.links.new(w1.outputs['Fac'], mx.inputs[0]); nt.links.new(w2.outputs['Fac'], mx.inputs[1]); out = mx.outputs[0]; strength = .9
        bn = nt.nodes.new('ShaderNodeBump'); bn.inputs['Strength'].default_value = strength; bn.inputs['Distance'].default_value = .2
        nt.links.new(out, bn.inputs['Height']); nt.links.new(bn.outputs['Normal'], b.inputs['Normal'])
    return m

M = {
    'plate':   node_mat('plate', (.030, .031, .034), rough=.55, bump='grain'),
    'plate2':  node_mat('plate2', (.040, .041, .045), rough=.5, bump='grain'),
    'gun':     node_mat('gun', (.20, .21, .23), rough=.32, metal=1, aniso=.6, bump='brush'),
    'gunDark': node_mat('gunDark', (.055, .058, .063), rough=.3, metal=1, aniso=.7, bump='brush'),
    'steel':   node_mat('steel', (.78, .79, .81), rough=.2, metal=1, aniso=.4, bump='brush', bscale=1.5),
    'silver':  node_mat('silver', (.70, .71, .73), rough=.42, metal=.85, bump='knurl'),
    'dome':    node_mat('dome', (.012, .012, .014), rough=.08, clear=1),
    'lcd':     node_mat('lcd', (.66, .68, .64), rough=.35, emit=((.62, .64, .60), .35)),
    'inkDark': node_mat('inkDark', (.006, .006, .007), rough=.85),
    'inkWhite':node_mat('inkWhite', (.80, .81, .82), rough=.5),
    'inkGrey': node_mat('inkGrey', (.30, .31, .33), rough=.5),
    'red':     node_mat('red', (.80, .07, .04), rough=.45),
    'socket':  node_mat('socket', (.008, .008, .009), rough=.3),
    'engrave': node_mat('engrave', (.055, .057, .062), rough=.7),
    'glassDk': node_mat('glassDk', (.02, .022, .025), rough=.15, clear=.6),
}

# ---------------- geometry helpers ----------------
def to_curve(geom, z0, z1, mat, bevel=.5, conv=L, name='g'):
    geoms = [geom] if geom.geom_type == 'Polygon' else list(geom.geoms)
    cu = bpy.data.curves.new(name, 'CURVE'); cu.dimensions = '2D'; cu.fill_mode = 'BOTH'
    for g in geoms:
        if g.is_empty or g.area < .01: continue
        for ring in [g.exterior] + list(g.interiors):
            pts = list(ring.coords)[:-1]
            sp = cu.splines.new('POLY'); sp.points.add(len(pts) - 1)
            for i, (x, y) in enumerate(pts):
                bx, by = conv(x, y); sp.points[i].co = (bx, by, 0, 1)
            sp.use_cyclic_u = True
    z0, z1 = z0 * ZK, z1 * ZK
    h = (z1 - z0) / 2
    cu.extrude = max(.01, h - bevel); cu.bevel_depth = min(bevel, h * .95); cu.bevel_resolution = 3
    ob = bpy.data.objects.new(name, cu); ob.location.z = (z0 + z1) / 2
    sc.collection.objects.link(ob); ob.data.materials.append(M[mat] if isinstance(mat, str) else mat)
    return ob

def circle(cx, cy, r, res=96): return Point(cx, cy).buffer(r, resolution=res)
def ring(cx, cy, r0, r1): return circle(cx, cy, r1).difference(circle(cx, cy, r0))
def arcband(r0, r1, a0, a1, n=120):
    outer = [pt(r1, a0 + (a1 - a0) * i / n) for i in range(n + 1)]
    inner = [pt(r0, a1 - (a1 - a0) * i / n) for i in range(n + 1)]
    return Polygon(outer + inner)
def bar(r0, r1, a, w):  # radial tick as a thin rectangle
    p0, p1 = pt(r0, a), pt(r1, a)
    return LineString([p0, p1]).buffer(w / 2, cap_style=2)
def pill(x0, y, h, x1=320): return unary_union([box(x0 + h / 2, y, x1, y + h), circle(x0 + h / 2, y + h / 2, h / 2)])
def bezier(p0, p1, p2, p3, n=24):
    return [tuple((1 - t) ** 3 * a + 3 * (1 - t) ** 2 * t * b + 3 * (1 - t) * t * t * c + t ** 3 * d for a, b, c, d in zip(p0, p1, p2, p3)) for t in [i / n for i in range(n + 1)]]

def text_obj(body, font, size, x, y, z, mat, rot=0, conv=L, extrude=.15, align='CENTER'):
    cu = bpy.data.curves.new('t', 'FONT'); cu.body = body; cu.font = bpy.data.fonts.load(font)
    # Blender sets Chakra Petch at ~0.55x the browser's size, so Latin labels are scaled up
    cu.size = size * (1.0 if 'kufi' in font else 1.32); cu.align_x = align; cu.align_y = 'CENTER'; cu.extrude = extrude
    ob = bpy.data.objects.new('t', cu); sc.collection.objects.link(ob)
    bx, by = conv(x, y); ob.location = (bx, by, z * ZK + extrude); ob.rotation_euler.z = math.radians(-rot)
    if conv is L: ob.scale = (S, S, 1)
    ob.data.materials.append(M[mat]); return ob

def screw(x, y, r, z, rot=30, conv=L):
    k = S if conv is L else 1
    bx, by = conv(x, y)
    z = z * ZK
    bpy.ops.mesh.primitive_cylinder_add(radius=(r + 1) * k, depth=1, location=(bx, by, z - .2)); bpy.context.object.data.materials.append(M['socket'])
    bpy.ops.mesh.primitive_uv_sphere_add(radius=r * k, location=(bx, by, z), segments=32, ring_count=16); s = bpy.context.object
    s.scale.z = .45; s.data.materials.append(M['steel']); bpy.ops.object.shade_smooth()
    bpy.ops.mesh.primitive_cube_add(size=1, location=(bx, by, z + r * k * .42)); sl = bpy.context.object
    sl.scale = (r * k * 1.5, r * k * .32, r * k * .5); sl.rotation_euler.z = math.radians(rot); sl.data.materials.append(M['socket'])

def dome(cx, cy, r, z, rimw=4.6):
    to_curve(ring(cx, cy, r + .4, r + rimw), z, z + 3, 'gun', bevel=1.2, name='rim')
    to_curve(ring(cx, cy, r + rimw - .1, r + rimw + 1.4), z - 2, z + .5, 'socket', bevel=.3, name='rimShadow')
    bx, by = L(cx, cy)
    bpy.ops.mesh.primitive_uv_sphere_add(radius=r * S, location=(bx, by, z * ZK - r * S * .1), segments=64, ring_count=32)
    d = bpy.context.object; d.scale.z = .38; d.data.materials.append(M['dome']); bpy.ops.object.shade_smooth()

def arabic_shape(text, font, size):
    """Shape Arabic text with HarfBuzz and return a shapely geometry (SVG coords, centred)."""
    import uharfbuzz as hb
    from fontTools.ttLib import TTFont
    from fontTools.pens.recordingPen import DecomposingRecordingPen
    blob = hb.Blob.from_file_path(font); face = hb.Face(blob); hfont = hb.Font(face)
    buf = hb.Buffer(); buf.add_str(text); buf.guess_segment_properties(); hb.shape(hfont, buf)
    tt = TTFont(font); gs = tt.getGlyphSet(); upem = tt['head'].unitsPerEm; order = tt.getGlyphOrder()
    polys, x = [], 0
    for info, pos in zip(buf.glyph_infos, buf.glyph_positions):
        pen = DecomposingRecordingPen(gs); gs[order[info.codepoint]].draw(pen)
        cur, rings = [], []
        for op, args in pen.value:
            if op == 'moveTo': cur = [args[0]]
            elif op == 'lineTo': cur.append(args[0])
            elif op == 'qCurveTo':
                pts = [cur[-1]] + list(args)
                # expand implied on-curve points
                segs = []
                for i in range(1, len(pts) - 1):
                    c = pts[i]; e = pts[i + 1] if i == len(pts) - 2 else ((pts[i][0] + pts[i + 1][0]) / 2, (pts[i][1] + pts[i + 1][1]) / 2)
                    s0 = cur[-1]
                    for t in [k / 6 for k in range(1, 7)]:
                        cur.append(((1 - t) ** 2 * s0[0] + 2 * (1 - t) * t * c[0] + t * t * e[0], (1 - t) ** 2 * s0[1] + 2 * (1 - t) * t * c[1] + t * t * e[1]))
            elif op == 'curveTo':
                s0 = cur[-1]; c1, c2, e = args
                cur += bezier(s0, c1, c2, e, 8)[1:]
            elif op in ('closePath', 'endPath'):
                if len(cur) > 2: rings.append([(px + x + pos.x_offset, py + pos.y_offset) for px, py in cur])
                cur = []
        g = None
        for r in rings:
            p = Polygon(r).buffer(0)
            g = p if g is None else g.symmetric_difference(p)
        if g is not None: polys.append(g)
        x += pos.x_advance
    geom = unary_union(polys)
    k = size / upem
    geom = affinity.scale(geom, k, -k, origin=(0, 0))
    c = geom.centroid; minx, miny, maxx, maxy = geom.bounds
    return affinity.translate(geom, -(minx + maxx) / 2, -(miny + maxy) / 2)

# =====================================================================
# 1. Chapter ring (watch coords) with mirrored Eastern Arabic numerals
to_curve(ring(0, 0, 212, 240.5), 0, 4.5, 'gunDark', bevel=1.4, conv=W, name='chapter')
for i in range(60):
    if i % 5: to_curve(bar(236.8, 239.6, -i * 6, .9), 4.4, 4.9, 'inkGrey', bevel=.1, conv=W)
for i in range(120):
    if i % 10: to_curve(bar(213.6, 214.6 if i % 2 else 215.4, -i * 3, .6), 4.4, 4.8, 'inkGrey', bevel=.1, conv=W)
DIG = '٠١٢٣٤٥٦٧٨٩'
for h in range(1, 13):
    a = -h * 30; r = 225.5 + OFFS.get(str(h), 0)
    x, y = pt(r, a)
    t = text_obj(''.join(DIG[int(c)] for c in str(h)), os.path.join(FONTDIR, 'kufi560.ttf'), 49 if h % 3 == 0 else 42, x, y + 2, 4.5, 'steel', conv=W, extrude=1.1)
    t.data.bevel_depth = .35; t.data.bevel_resolution = 2
to_curve(Polygon([pt(215.6, -1.9), pt(215.6, 1.9), pt(209, 0)]), 4.2, 5, 'red', bevel=.1, conv=W)
for a in (45, 135, 225, 315):
    x, y = pt(226, a); screw(x, y, 3.2, 5, a + 20, conv=W)

# 2. Stacked plates (local coords), tucking under the raised inner ring
CLIP = circle(0, 0, 201)
p1 = [(-320, -320), (320, -320), (320, -104), (10, -104)] + bezier((10, -104), (-24, -104), (-36, -76), (-52, -52))[1:] \
     + bezier((-52, -52), (-70, -24), (-92, -4), (-124, -2))[1:] + [(-320, -2)]
P1 = Polygon(p1).intersection(CLIP)
P2 = pill(-30, -132, 38).intersection(CLIP)
P3 = pill(-62, -88, 46).intersection(CLIP)
P4 = unary_union([circle(0, 0, 28), box(0, -38, 320, 7)]).intersection(CLIP)
to_curve(P1, 0, 2.2, 'plate2', bevel=.8, name='P1')
to_curve(P2, 0, 3.8, 'plate2', bevel=.9, name='P2')
to_curve(P3, 0, 5.4, 'plate2', bevel=.9, name='P3')
# engraved wordmark on the hub plate (boolean difference)
p4 = to_curve(P4, 0, 7.0, 'plate2', bevel=.9, name='P4')
wm = arabic_shape('والعصر', os.path.join(FONTDIR, 'kufi700.ttf'), 15)
wm = affinity.translate(wm, 80, -22)
cut = to_curve(wm, 6.2, 9, 'engrave', bevel=.05, name='wmcut')
to_curve(wm, 5.9, 6.3, 'engrave', bevel=.02, name='wmfloor')
for o in (p4, cut):
    bpy.context.view_layer.objects.active = o; o.select_set(True)
bpy.ops.object.select_all(action='DESELECT')
for o in (p4, cut):
    o.select_set(True); bpy.context.view_layer.objects.active = o; bpy.ops.object.convert(target='MESH'); o.select_set(False)
mod = p4.modifiers.new('eng', 'BOOLEAN'); mod.operation = 'DIFFERENCE'; mod.object = cut
cut.hide_render = True
to_curve(LineString([(68, -8), (92, -8)]).buffer(.6, cap_style=2), 6.6, 7.3, 'red', bevel=.1)

# raised inner ring + minute track
to_curve(ring(0, 0, 198.5, 204.5), 0, 9, 'gun', bevel=1.4, name='innerRing')
for i in range(60):
    a = i * 6; n = ((a + 180) % 360) - 180
    if -87 < n < -15 or 6 < n < 46: continue
    big = i % 5 == 0
    to_curve(bar(204.8 if big else 206, 209.5, a, 2.2 if big else .9), 0, .8, 'inkWhite' if big else 'inkGrey', bevel=.1)

# 3. Day-of-week arc (silver, knurled)
to_curve(arcband(181, 208, -84, -18).difference(arcband(183, 206, -83.4, -18.6)), 0, 9.5, 'gun', bevel=.9, name='dowFrame')
to_curve(arcband(183, 206, -83.4, -18.6), 0, 8.6, 'silver', bevel=.3, name='dowFace')
DAYS = 'SMTWTFS'
for k in range(7):
    a = -84 + 6 + k * ((-18 + 84 - 12) / 6); x, y = pt(194.5, a)
    text_obj(DAYS[k], os.path.join(FONTDIR, 'ChakraPetch-Bold.ttf'), 15, x, y, 8.62, 'red' if k == 0 else 'inkDark', rot=a, extrude=.05)
for a in (-84 + 2.6, -18 - 2.6):
    x, y = pt(194.5, a); screw(x, y, 2.4, 9.2, 20)

# 4. Bubbles, moon lamp, sockets
dome(-104, -76, 23, 9)
dome(-150, -28, 18, 9)
to_curve(ring(-52, -128, 12.2, 16.5), 0, 9.5, 'gun', bevel=1.1)
to_curve(circle(-52, -128, 12.3), 0, 6.5, 'socket', bevel=.2)
for (x, y) in ((-76, -106), (-112, -30)):
    to_curve(ring(x, y, 3.6, 5.6), 0, 4.2, 'steel', bevel=.6)
    to_curve(circle(x, y, 3.7), 0, 1.0, 'socket', bevel=.1)
text_obj('D', os.path.join(FONTDIR, 'ChakraPetch-Bold.ttf'), 13, -132, -100, 2.3, 'inkGrey')
text_obj('M', os.path.join(FONTDIR, 'ChakraPetch-Bold.ttf'), 13, -124, -48, 2.3, 'inkGrey')

# 5. LCD module: chamfered gunmetal frame, recessed backlit glass with engraved dividers
lcd = Polygon([(-172, 4), (-122, 4), (-110, 18), (-40, 18), (-28, 30), (-28, 92), (-40, 104), (-140, 104), (-172, 72)])
to_curve(lcd.buffer(4.5, join_style=2).difference(lcd), 0, 10, 'gun', bevel=1.3, name='lcdFrame')
to_curve(lcd.buffer(.2, join_style=2), 0, 5.5, 'lcd', bevel=.1, name='lcdGlass')
for (x0, x1, y) in ((-164, -28, 80), (-172, -110, 18)):
    to_curve(box(x0, y - .5, x1, y + .5), 5.3, 5.7, 'inkGrey', bevel=.05)

# 6. Goal gauge (silver face, printed scale, red hatch)
g0, g1 = 96, 144
to_curve(arcband(145, 187, g0 - 4, g1 + 10).difference(arcband(147, 185, g0 - 3.4, g1 + 9.4)), 0, 9.5, 'gun', bevel=.9, name='gFrame')
to_curve(arcband(147, 185, g0 - 3.4, g1 + 9.4), 0, 8.6, 'silver', bevel=.3, name='gFace')
for v in range(0, 101, 5):
    a = g0 + (g1 - g0) * v / 100; big = v % 25 == 0
    to_curve(bar(171 if big else 176, 184, a, 2.2 if big else 1), 8.5, 8.75, 'inkDark', bevel=.03)
    if big:
        x, y = pt(160, a); text_obj(str(v), os.path.join(FONTDIR, 'ChakraPetch-Bold.ttf'), 15.5, x, y, 8.62, 'inkDark', rot=a - 90, extrude=.05)
for j in range(4):
    a = g1 + 2.4 + j * 1.7; to_curve(bar(170, 184, a, 1.5).buffer(0), 8.5, 8.75, 'red', bevel=.03)
x, y = pt(131, 108); text_obj('GOAL', os.path.join(FONTDIR, 'ChakraPetch-Bold.ttf'), 10.5, x, y, 1.0, 'inkGrey', rot=18)

# 7. Battery sub-dial: steel bezel, concave face, printed scale
BX, BY = 0, 132
to_curve(ring(BX, BY, 46, 51), 0, 9, 'steel', bevel=1.4, name='bBezel')
bx, by = L(BX, BY)
bpy.ops.mesh.primitive_uv_sphere_add(radius=60 * S, location=(bx, by, 60 * S * .9 + 2), segments=96, ring_count=48)
cv = bpy.context.object; cv.data.materials.append(M['plate']); bpy.ops.object.shade_smooth()
to_curve(circle(BX, BY, 46.2), 0, 2.0, 'plate', bevel=.1, name='bFace')
cv.hide_render = True  # concavity faked by bezel shadow + face shading
ba = lambda v: 135 - 270 * v / 100
for v in range(0, 101, 5):
    p = bar(38.5 if v % 25 else 35, 42, ba(v), 1.5 if v % 25 == 0 else .7)
    to_curve(affinity.translate(p, BX, BY), 1.9, 2.3, 'inkWhite' if v % 25 == 0 else 'inkGrey', bevel=.05)
lowzone = affinity.translate(arcband(38.5, 42, ba(15), ba(0)), BX, BY)
to_curve(lowzone, 1.9, 2.35, 'red', bevel=.05)
for v, x, y in ((0, 21, 24), (25, 22, -14), (50, 0, -27), (75, -22, -14), (100, -21, 24)):
    text_obj(str(v), os.path.join(FONTDIR, 'ChakraPetch-Bold.ttf'), 12, BX + x, BY + y, 2.2, 'inkWhite', extrude=.05)
text_obj('BATT', os.path.join(FONTDIR, 'ChakraPetch-Bold.ttf'), 10.5, BX, BY + 12, 2.2, 'inkGrey', extrude=.05)
for a in (180 - 62, 180 + 62):
    x, y = pt(47.8, a); screw(BX + x, BY + y, 1.6, 9.2, a)

# 8. App launcher, notification window
to_curve(ring(-100, 136, 13.5, 17.5), 0, 8, 'steel', bevel=1.2)
to_curve(circle(-100, 136, 13.6), 0, 4, 'dome', bevel=.6)
for i in range(9):
    to_curve(box(-105.5 + (i % 3) * 4.2, 130.5 + (i // 3) * 4.2, -102.7 + (i % 3) * 4.2, 133.3 + (i // 3) * 4.2), 3.5, 5.2, 'inkWhite', bevel=.2)
nw = box(118, -34, 182, -7).buffer(2, join_style=1)
to_curve(nw.buffer(3.4).difference(nw), 0, 10, 'gun', bevel=1.0, name='nFrame')
to_curve(nw, 0, 7.2, 'glassDk', bevel=.2, name='nGlass')

# inner ring screws (watch coords)
for a in (45, 135, 225, 315):
    x, y = pt(205.5, a); screw(x, y, 2.6, 10, a - 30, conv=W)

# base plate: shadow catcher (the mockup paints the plate colour and Kaaba layer underneath)
bpy.ops.mesh.primitive_plane_add(size=600, location=(0, 0, 0)); bp = bpy.context.object; bp.is_shadow_catcher = True

# ---------------- lights & camera ----------------
world = bpy.data.worlds.new('w'); sc.world = world; world.use_nodes = True
world.node_tree.nodes['Background'].inputs[0].default_value = (.035, .036, .04, 1)
def area(loc, energy, size, color=(1, 1, 1), target=(0, 0, 0), visible=False):
    ld = bpy.data.lights.new('a', 'AREA'); ld.energy = energy; ld.size = size; ld.color = color
    lo = bpy.data.objects.new('a', ld); lo.location = loc; sc.collection.objects.link(lo)
    lo.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
area((-560, 640, 420), 3.2e6, 420, (1, .97, .92))      # key: upper-left softbox
area((500, -300, 500), 5.5e5, 400, (.85, .9, 1))        # cool fill
area((0, 0, 900), 4e5, 900)                              # top fill
# reflection softbox (seen only in reflections)
bpy.ops.mesh.primitive_plane_add(size=900, location=(-300, 400, 1200)); rb = bpy.context.object
rm = bpy.data.materials.new('rb'); rm.use_nodes = True; rnt = rm.node_tree; rnt.nodes.clear()
e = rnt.nodes.new('ShaderNodeEmission'); e.inputs['Strength'].default_value = 1.4; o = rnt.nodes.new('ShaderNodeOutputMaterial'); rnt.links.new(e.outputs[0], o.inputs[0])
rb.data.materials.append(rm); rb.visible_camera = False; rb.visible_shadow = False

cd = bpy.data.cameras.new('cam'); cd.type = 'ORTHO'; cd.ortho_scale = 480; cd.clip_end = 5000
cam = bpy.data.objects.new('cam', cd); sc.collection.objects.link(cam); sc.camera = cam
cam.location = (0, 0, 1500)

sc.render.filepath = OUT
bpy.ops.render.render(write_still=True)
print('done', OUT)
