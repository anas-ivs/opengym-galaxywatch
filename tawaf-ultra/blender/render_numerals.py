# Render mirrored Eastern Arabic numerals as a transparent 3D steel layer (960x960 = 2x of 480 watch px)
import bpy, math, sys

FONT = sys.argv[sys.argv.index('--') + 1]
OUT = sys.argv[sys.argv.index('--') + 2]
import json, os
OFFS = json.load(open(os.environ['NUM_OFFS'])) if os.environ.get('NUM_OFFS') else {}
DIGITS = '٠١٢٣٤٥٦٧٨٩'
ar = lambda n: ''.join(DIGITS[int(c)] for c in str(n))

bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene
sc.render.engine = 'CYCLES'
sc.cycles.device = 'CPU'
sc.cycles.samples = 96
sc.cycles.use_denoising = True
sc.render.film_transparent = True
sc.render.resolution_x = sc.render.resolution_y = 960
sc.view_settings.view_transform = 'Standard'

# world: dark, slight fill
world = bpy.data.worlds.new('w'); sc.world = world; world.use_nodes = True
world.node_tree.nodes['Background'].inputs[0].default_value = (0.02, 0.02, 0.022, 1)
world.node_tree.nodes['Background'].inputs[1].default_value = 1.0

# camera: orthographic, top-down with a slight tilt so extruded sides show
cam_data = bpy.data.cameras.new('cam'); cam_data.type = 'ORTHO'; cam_data.ortho_scale = 480
cam = bpy.data.objects.new('cam', cam_data); sc.collection.objects.link(cam); sc.camera = cam
tilt = math.radians(6)
cam.location = (0, -600 * math.sin(tilt), 600 * math.cos(tilt))
cam.rotation_euler = (tilt, 0, 0)
cam_data.clip_end = 3000

# steel material
mat = bpy.data.materials.new('steel'); mat.use_nodes = True
b = mat.node_tree.nodes['Principled BSDF']
b.inputs['Base Color'].default_value = (0.92, 0.93, 0.95, 1)
b.inputs['Metallic'].default_value = 1.0
b.inputs['Roughness'].default_value = 0.38
b.inputs['Anisotropic'].default_value = 0.6
# per-glyph vertical gradient in the tint: polished highlight at top, darker steel lower down
nt = mat.node_tree
tc = nt.nodes.new('ShaderNodeTexCoord'); sep = nt.nodes.new('ShaderNodeSeparateXYZ'); ramp = nt.nodes.new('ShaderNodeValToRGB')
nt.links.new(tc.outputs['Generated'], sep.inputs[0]); nt.links.new(sep.outputs['Y'], ramp.inputs[0])
cr = ramp.color_ramp
cr.elements[0].position = 0.0; cr.elements[0].color = (0.34, 0.35, 0.37, 1)
cr.elements[1].position = 1.0; cr.elements[1].color = (0.70, 0.71, 0.74, 1)
nt.links.new(ramp.outputs[0], b.inputs['Base Color'])

# reflection studio: striped emissive dome behind the camera gives a chrome look
def emissive_plane(name, loc, rot, size, strength, stripes=True):
    bpy.ops.mesh.primitive_plane_add(size=size, location=loc, rotation=rot)
    p = bpy.context.object; p.name = name
    m = bpy.data.materials.new(name); m.use_nodes = True
    nt = m.node_tree; nt.nodes.clear()
    out = nt.nodes.new('ShaderNodeOutputMaterial'); em = nt.nodes.new('ShaderNodeEmission')
    em.inputs['Strength'].default_value = strength
    if stripes:
        tc = nt.nodes.new('ShaderNodeTexCoord'); ramp = nt.nodes.new('ShaderNodeValToRGB'); sep = nt.nodes.new('ShaderNodeSeparateXYZ')
        nt.links.new(tc.outputs['Generated'], sep.inputs[0]); nt.links.new(sep.outputs['Y'], ramp.inputs[0])
        cr = ramp.color_ramp
        cr.elements[0].position = 0.0; cr.elements[0].color = (0.05, 0.05, 0.06, 1)
        cr.elements[1].position = 1.0; cr.elements[1].color = (1, 1, 1, 1)
        e = cr.elements.new(0.45); e.color = (1, 1, 1, 1)
        e = cr.elements.new(0.55); e.color = (0.12, 0.12, 0.14, 1)
        e = cr.elements.new(0.8); e.color = (0.6, 0.62, 0.66, 1)
        nt.links.new(ramp.outputs[0], em.inputs['Color'])
    nt.links.new(em.outputs[0], out.inputs[0])
    p.data.materials.append(m)
    p.visible_camera = False
    return p

emissive_plane('dome', (0, 0, 900), (0, 0, 0), 2600, 0.9, stripes=False)
emissive_plane('key', (-500, 500, 300), (math.radians(60), 0, math.radians(-135)), 400, 1.8, stripes=False)
emissive_plane('rim', (500, -400, 200), (math.radians(-60), 0, math.radians(45)), 300, 0.6, stripes=False)

font = bpy.data.fonts.load(FONT)
for h in range(1, 13):
    a = math.radians(-h * 30)  # mirrored: counter-clockwise
    r = 225.5 + OFFS.get(str(h), 0)
    x, y = r * math.sin(a), r * math.cos(a)
    major = h % 3 == 0
    cu = bpy.data.curves.new(f'n{h}', 'FONT')
    cu.body = ar(h); cu.font = font
    cu.size = 49 if major else 42
    cu.align_x = 'CENTER'; cu.align_y = 'CENTER'
    cu.extrude = 2.2; cu.bevel_depth = 0.7; cu.bevel_resolution = 3
    ob = bpy.data.objects.new(f'n{h}', cu); sc.collection.objects.link(ob)
    ob.location = (x, y - 2, 0)
    ob.data.materials.append(mat)

sc.render.filepath = OUT
bpy.ops.render.render(write_still=True)
print('done', OUT)
