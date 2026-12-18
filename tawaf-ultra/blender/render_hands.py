# Wal-Asr: render hour, minute and second hands + pinion cap as separate sprites (pointing to 12, pivot at image centre).
import bpy, math, sys
from mathutils import Vector
from shapely.geometry import Polygon, Point, box
from shapely.ops import unary_union
OUTDIR = sys.argv[sys.argv.index('--') + 1]
SZ = 480; RES = 960  # sprite covers the full 480 px watch so pivot = centre

def setup():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'; sc.cycles.samples = 128; sc.cycles.use_denoising = True
    sc.render.resolution_x = sc.render.resolution_y = RES; sc.render.film_transparent = True
    sc.view_settings.view_transform = 'AgX'; sc.view_settings.look = 'AgX - Base Contrast'
    w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True; w.node_tree.nodes['Background'].inputs[0].default_value = (.04, .042, .046, 1)
    cd = bpy.data.cameras.new('c'); cd.type = 'ORTHO'; cd.ortho_scale = SZ
    cam = bpy.data.objects.new('c', cd); sc.collection.objects.link(cam); sc.camera = cam; cam.location = (0, 0, 800)
    def area(loc, e, size, col=(1, 1, 1)):
        ld = bpy.data.lights.new('a', 'AREA'); ld.energy = e; ld.size = size; ld.color = col
        lo = bpy.data.objects.new('a', ld); lo.location = loc; sc.collection.objects.link(lo)
        lo.rotation_euler = (Vector((0, 0, 0)) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
    area((-400, 450, 500), 1.6e6, 400, (1, .97, .93)); area((400, -300, 400), 3e5, 300, (.85, .9, 1))
    bpy.ops.mesh.primitive_plane_add(size=900, location=(-250, 350, 1000)); rb = bpy.context.object; rb.location = (0, 0, 1000)
    m = bpy.data.materials.new('rb'); m.use_nodes = True; nt = m.node_tree; nt.nodes.clear()
    e = nt.nodes.new('ShaderNodeEmission'); e.inputs['Strength'].default_value = 1.6; o = nt.nodes.new('ShaderNodeOutputMaterial'); nt.links.new(e.outputs[0], o.inputs[0])
    tc = nt.nodes.new('ShaderNodeTexCoord'); sp = nt.nodes.new('ShaderNodeSeparateXYZ'); rp = nt.nodes.new('ShaderNodeValToRGB')
    nt.links.new(tc.outputs['Generated'], sp.inputs[0]); nt.links.new(sp.outputs['X'], rp.inputs[0]); nt.links.new(rp.outputs[0], e.inputs['Color'])
    cr = rp.color_ramp; cr.elements[0].position = 0; cr.elements[0].color = (.04, .04, .045, 1); cr.elements[1].position = 1; cr.elements[1].color = (.3, .3, .32, 1)
    cr.elements.new(.36).color = (.35, .36, .38, 1); cr.elements.new(.47).color = (1, 1, 1, 1); cr.elements.new(.6).color = (.85, .86, .88, 1); cr.elements.new(.66).color = (.12, .12, .13, 1)
    rb.data.materials.append(m); rb.visible_camera = False; rb.visible_shadow = False
    return sc

def mat(name, color, rough, metal=0, aniso=0, emit=None, clear=0):
    m = bpy.data.materials.new(name); m.use_nodes = True; b = m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = (*color, 1); b.inputs['Roughness'].default_value = rough; b.inputs['Metallic'].default_value = metal
    if aniso: b.inputs['Anisotropic'].default_value = aniso
    if clear: b.inputs['Coat Weight'].default_value = clear
    if emit: b.inputs['Emission Color'].default_value = (*emit, 1); b.inputs['Emission Strength'].default_value = 1.3
    return m

def solid(geom, z0, z1, m, bevel):
    cu = bpy.data.curves.new('s', 'CURVE'); cu.dimensions = '2D'; cu.fill_mode = 'BOTH'
    for g in ([geom] if geom.geom_type == 'Polygon' else geom.geoms):
        for ringg in [g.exterior] + list(g.interiors):
            pts = list(ringg.coords)[:-1]; sp = cu.splines.new('POLY'); sp.points.add(len(pts) - 1)
            for i, (x, y) in enumerate(pts): sp.points[i].co = (x, y, 0, 1)
            sp.use_cyclic_u = True
    h = (z1 - z0) / 2; cu.extrude = max(.01, h - bevel); cu.bevel_depth = min(bevel, h * .95); cu.bevel_resolution = 4
    ob = bpy.data.objects.new('s', cu); ob.location.z = (z0 + z1) / 2; bpy.context.scene.collection.objects.link(ob); ob.data.materials.append(m)
    return ob

def blade(L, w, tail):
    """Skeleton blade pointing up (+y): narrow neck at the pivot, parallel body, short point."""
    hw, nk, n0, sh, tip0 = w / 2, w * .25, 14, 40, L - w * .65
    outer = Polygon([(-nk, -tail), (-nk, n0), (-hw, sh), (-hw * .94, tip0), (0, L), (hw * .94, tip0), (hw, sh), (nk, n0), (nk, -tail)])
    fr = 3.4
    inner = Polygon([(-hw + fr, sh + 4), (-hw * .94 + fr, tip0 - 1), (0, L - fr * 2.6), (hw * .94 - fr, tip0 - 1), (hw - fr, sh + 4)])
    lume = Polygon([(-(hw - fr) * .34, sh + 6), (-(hw * .94 - fr) * .34, tip0 - 2), (0, L - fr * 3.6), ((hw * .94 - fr) * .34, tip0 - 2), ((hw - fr) * .34, sh + 6)])
    return outer, inner, lume

def render(name):
    bpy.context.scene.render.filepath = f'{OUTDIR}/{name}.png'; bpy.ops.render.render(write_still=True)

for name, L, w, tail in (('hand_hour', 118, 23, 14), ('hand_minute', 180, 18, 16)):
    setup()
    steel = mat('steel', (.80, .81, .84), .1, 1, 0); glass = mat('glass', (.012, .02, .024), .32)
    lume = mat('lume', (.9, .93, .88), .5, emit=(.85, .9, .82))
    outer, inner, lm = blade(L, w, tail)
    solid(outer.difference(inner.buffer(1.0)), 0, 4.2, steel, 1.0)          # frame with bevel
    solid(inner.buffer(.3), 0, 2.4, glass, .3)                   # dark glass channel
    solid(lm, 2.2, 3.2, lume, .35)                                # slim lume strip
    render(name)

# second hand: thin steel needle with a capsule counterweight
setup()
steel = mat('steel', (.82, .83, .85), .16, 1, .5); red = mat('red', (.8, .07, .04), .35)
needle = Polygon([(-1.4, -50), (-.9, 190), (.9, 190), (1.4, -50)])
cw = unary_union([box(-4, -56, 4, -24), Point(0, -56).buffer(4), Point(0, -24).buffer(4)])
solid(unary_union([needle, cw]), 0, 2.6, steel, .6)
solid(box(-1.6, -50, 1.6, -30).union(Point(0, -50).buffer(1.6)).union(Point(0, -30).buffer(1.6)), 2.2, 3.0, mat('slot', (.03, .05, .06), .1, clear=1), .2)
solid(Polygon([(-.95, 172), (-.9, 190), (.9, 190), (.95, 172)]), 2.5, 2.9, red, .1)
render('hand_second')

# pinion cap
setup()
steel = mat('steel', (.82, .83, .85), .14, 1, .3); dark = mat('dark', (.02, .02, .022), .3)
solid(Point(0, 0).buffer(13, resolution=64), 0, 4, steel, 1.6)
solid(Point(0, 0).buffer(9.2, resolution=64), 3.6, 4.6, dark, .4)
solid(Point(0, 0).buffer(7.3, resolution=64), 4.4, 7, steel, 1.4)
solid(Point(0, 0).buffer(2.8, resolution=48), 6.8, 7.6, dark, .3)
render('pinion')
print('done')
