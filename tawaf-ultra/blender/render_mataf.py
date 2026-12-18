# Render the mataf scene: the Kaaba with concentric rings of pilgrims, night lighting (960x960)
import bpy, math, random, sys
from mathutils import Vector

OUT = sys.argv[sys.argv.index('--') + 1]
MODE = sys.argv[sys.argv.index('--') + 2] if len(sys.argv) > sys.argv.index('--') + 2 else 'full'
random.seed(7)
bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene
sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'
sc.cycles.samples = 128; sc.cycles.use_denoising = True
sc.render.resolution_x = sc.render.resolution_y = 960
sc.view_settings.view_transform = 'AgX'
sc.view_settings.look = 'AgX - High Contrast'

world = bpy.data.worlds.new('w'); sc.world = world; world.use_nodes = True
world.node_tree.nodes['Background'].inputs[0].default_value = (0.004, 0.005, 0.008, 1)

def mat(name, color, rough=0.5, metal=0.0, sheen=0.0, emit=None, bump=None):
    m = bpy.data.materials.new(name); m.use_nodes = True
    nt = m.node_tree; b = nt.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = (*color, 1)
    b.inputs['Roughness'].default_value = rough
    b.inputs['Metallic'].default_value = metal
    if sheen: b.inputs['Sheen Weight'].default_value = sheen
    if emit:
        b.inputs['Emission Color'].default_value = (*emit[0], 1); b.inputs['Emission Strength'].default_value = emit[1]
    if bump:
        tex = nt.nodes.new('ShaderNodeTexNoise') if bump[0] == 'noise' else nt.nodes.new('ShaderNodeTexWave')
        tex.inputs['Scale'].default_value = bump[1]
        bn = nt.nodes.new('ShaderNodeBump'); bn.inputs['Strength'].default_value = bump[2]
        nt.links.new(tex.outputs['Fac'], bn.inputs['Height']); nt.links.new(bn.outputs['Normal'], b.inputs['Normal'])
    return m

M_KISWAH = mat('kiswah', (0.006, 0.006, 0.007), rough=0.55, sheen=0.25, bump=('noise', 60, 0.25))
M_GOLD = mat('gold', (1.0, 0.72, 0.30), rough=0.28, metal=1.0, bump=('wave', 18, 0.5))
M_WHITE = mat('cloth', (0.82, 0.82, 0.80), rough=0.85)
M_FLOOR = mat('floor', (0.035, 0.036, 0.04), rough=0.32)
M_MARBLE = mat('marble', (0.75, 0.75, 0.74), rough=0.3)
M_IHRAM = mat('ihram', (0.95, 0.95, 0.93), rough=0.7, emit=((1, 1, 0.97), 0.25))
M_DARK = mat('abaya', (0.03, 0.03, 0.035), rough=0.6)

def box(name, size, loc, m, rot=0):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc, rotation=(0, 0, rot))
    o = bpy.context.object; o.name = name; o.scale = size
    o.data.materials.append(m); return o

# floor
bpy.ops.mesh.primitive_circle_add(radius=400, vertices=128, fill_type='NGON', location=(0, 0, 0))
bpy.context.object.data.materials.append(M_FLOOR)
if MODE == 'kaaba': bpy.context.object.is_shadow_catcher = True; sc.render.film_transparent = True
if MODE == 'crowd': bpy.context.object.hide_render = True; sc.render.film_transparent = True

# the Kaaba: 11 x 12 x 13 m, turned so a corner faces the camera
KR = math.radians(-58)
root = bpy.data.objects.new('kaaba', None); sc.collection.objects.link(root); root.rotation_euler = (0, 0, KR)
def kpart(name, size, loc, m):
    o = box(name, size, loc, m); o.parent = root; return o
kpart('body', (11, 12, 10.2), (0, 0, 3.0 + 5.1), M_KISWAH)
kpart('base_white', (11.05, 12.05, 3.0), (0, 0, 1.5), M_WHITE)          # kiswah raised during Hajj
kpart('hizam', (11.12, 12.12, 1.05), (0, 0, 9.2), M_GOLD)               # gold belt band
kpart('hizam_line', (11.14, 12.14, 0.12), (0, 0, 8.55), M_GOLD)
kpart('door', (0.25, 2.1, 3.9), (5.55, 1.6, 4.4), M_GOLD)               # door, raised above the floor
kpart('door_panel', (0.3, 1.5, 0.35), (5.58, 1.6, 6.0), M_GOLD)
kpart('plinth', (11.6, 12.6, 0.35), (0, 0, 0.17), M_MARBLE)             # shadharwan
# Hijr Ismail: low semicircular wall
bpy.ops.mesh.primitive_torus_add(major_radius=8.5, minor_radius=0.7, location=(0, 0, 0.7))
hij = bpy.context.object; hij.scale = (1, 1, 1.6); hij.data.materials.append(M_MARBLE)
bpy.ops.object.mode_set(mode='EDIT'); bpy.ops.mesh.select_all(action='DESELECT'); bpy.ops.object.mode_set(mode='OBJECT')
for v in hij.data.vertices: v.select = v.co.x > -0.5
bpy.ops.object.mode_set(mode='EDIT'); bpy.ops.mesh.delete(type='VERT'); bpy.ops.object.mode_set(mode='OBJECT')
hij.location = (-6.0, 0, 0.7); hij.parent = root
# Maqam Ibrahim: small gold dome near the door side
bpy.ops.mesh.primitive_uv_sphere_add(radius=1.0, location=(12, 3.5, 1.6)); mq = bpy.context.object
mq.scale = (1, 1, 1.4); mq.data.materials.append(M_GOLD); mq.parent = root
box('maqam_base', (1.6, 1.6, 0.8), (12, 3.5, 0.4), M_MARBLE).parent = root

# pilgrim mesh: body + head, shared by all instances
bpy.ops.mesh.primitive_cylinder_add(radius=0.26, depth=1.35, location=(0, 0, 0.68), vertices=10)
body = bpy.context.object
bpy.ops.mesh.primitive_uv_sphere_add(radius=0.17, location=(0, 0, 1.5), segments=10, ring_count=6)
head = bpy.context.object
body.select_set(True); head.select_set(True); bpy.context.view_layer.objects.active = body; bpy.ops.object.join()
pil_white = body.data; pil_white.materials.append(M_IHRAM)
pil_dark = pil_white.copy(); pil_dark.materials[0] = M_DARK
sc.collection.objects.unlink(body)

# concentric rings, denser near the Kaaba, with gaps like the reference flow
count = 0
r = 10.5 if MODE != 'kaaba' else 999
while r < 62:
    density = 1.1 if r < 36 else 0.35 * max(0.1, 1 - (r - 36) / 26)
    n = int(2 * math.pi * r * density)
    for i in range(n):
        if random.random() < (0.05 if r < 36 else 0.2): continue
        a = (i / n) * 2 * math.pi + random.uniform(-0.02, 0.02)
        rr = r + random.uniform(-0.35, 0.35)
        x, y = rr * math.cos(a), rr * math.sin(a)
        if abs(x) < 9 and abs(y) < 9.5: continue
        o = bpy.data.objects.new('p', pil_white if random.random() < 0.8 else pil_dark)
        o.location = (x, y, 0.0); s_ = 0.62; o.scale = (s_, s_, s_ * random.uniform(0.9, 1.1))
        sc.collection.objects.link(o); count += 1
    r += random.choice([1.7, 1.7, 2.6]) if r < 36 else random.uniform(2.2, 3.6)
# scattered outer pilgrims
for _ in range(140 if MODE != 'kaaba' else 0):
    a = random.uniform(0, 2 * math.pi); rr = random.uniform(55, 95)
    o = bpy.data.objects.new('p', pil_white if random.random() < 0.7 else pil_dark)
    o.location = (rr * math.cos(a), rr * math.sin(a), 0); o.scale = (.62, .62, .62); sc.collection.objects.link(o); count += 1
print('pilgrims', count)

# lights: warm key from above, cool fill, soft top
def light(kind, loc, energy, color, size=10, target=(0, 0, 4)):
    ld = bpy.data.lights.new(kind, kind); ld.energy = energy; ld.color = color
    if kind == 'AREA': ld.size = size
    lo = bpy.data.objects.new(kind, ld); lo.location = loc; sc.collection.objects.link(lo)
    d = Vector(target) - Vector(loc); lo.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()
light('AREA', (-35, -40, 60), 60000, (1.0, 0.88, 0.72), 30)
light('AREA', (60, 70, 45), 5000, (0.65, 0.75, 1.0), 25)
sp = bpy.data.lights.new('spot', 'SPOT'); sp.energy = 900000; sp.spot_size = math.radians(48); sp.spot_blend = 0.9; sp.shadow_soft_size = 8
so = bpy.data.objects.new('spot', sp); so.location = (0, 0, 120); sc.collection.objects.link(so)

if MODE == 'crowd':
    for o in list(sc.objects):
        if o.type == 'MESH' and o.data not in (pil_white, pil_dark): o.hide_render = True
# camera
cd = bpy.data.cameras.new('cam'); cd.lens = 50; cd.clip_end = 1000
cam = bpy.data.objects.new('cam', cd); sc.collection.objects.link(cam); sc.camera = cam
elev = math.radians(30); dist = 118; az = math.radians(-90)
cam.location = (dist * math.cos(elev) * math.cos(az), dist * math.cos(elev) * math.sin(az), dist * math.sin(elev))
d = Vector((0, 0, 2.5)) - cam.location; cam.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()

if MODE == 'crowd':
    cd.type = 'ORTHO'; cd.ortho_scale = 200
    M_IHRAM.node_tree.nodes['Principled BSDF'].inputs['Emission Strength'].default_value = 3.0
    M_DARK.node_tree.nodes['Principled BSDF'].inputs['Base Color'].default_value = (0.25, 0.25, 0.27, 1)
    cam.location = (0, 0, 300); cam.rotation_euler = (0, 0, 0)
    sc.render.resolution_x = sc.render.resolution_y = 1600
else:
    from bpy_extras.object_utils import world_to_camera_view
    for name, v in [('c', (0, 0, 0)), ('px', (50, 0, 0)), ('nx', (-50, 0, 0)), ('py', (0, 50, 0)), ('ny', (0, -50, 0))]:
        q = world_to_camera_view(sc, cam, Vector(v)); print('PROJ', name, round(q.x, 4), round(1 - q.y, 4))
sc.render.filepath = OUT
bpy.ops.render.render(write_still=True)
print('done', OUT)
