# SPDX-License-Identifier: MPL-2.0
"""TRIODE's tubes as solid things: a double triode of nine pins, its glass, getter, mica plates, two ribbed anodes with a slot, grids, cathodes and heaters.
python tube3d.py one|pair|wide room|glow WIDTH SAMPLES -> out/<scene>-<light>.npy, linear light. The room's light and the tubes' own are two
pictures; pictures.py adds them, so every heat between cold and hot comes from the same two. Needs Blender's module: pip install bpy numpy."""
import bpy, math, sys, os
import numpy as np
from mathutils import Vector
scene, light, W, SPP = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4]); OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'out', '')
bpy.ops.wm.read_factory_settings(use_empty=True); s = bpy.context.scene; s.render.engine = 'CYCLES'; c = s.cycles
c.samples = SPP; c.use_adaptive_sampling = True; c.adaptive_threshold = .012; c.use_denoising = True; c.denoiser = 'OPENIMAGEDENOISE'; c.max_bounces = 10; c.transparent_max_bounces = 24; c.sample_clamp_indirect = 3; c.caustics_reflective = False; c.caustics_refractive = False
s.render.image_settings.file_format = 'OPEN_EXR'; s.render.image_settings.color_depth = '16'; s.view_settings.view_transform = 'Raw' if 'Raw' in [i.identifier for i in s.view_settings.bl_rna.properties['view_transform'].enum_items] else 'Standard'
ROOM = light == 'room'
def new(name):
    m = bpy.data.materials.new(name); m.use_nodes = True; t = m.node_tree; return m, t, t.nodes['Principled BSDF'], t.nodes['Material Output']
def mat(name, col, rough, metal=0., glow=None, bump=0., scale=20.):
    m, t, b, o = new(name); b.inputs['Base Color'].default_value = (*col, 1); b.inputs['Roughness'].default_value = rough; b.inputs['Metallic'].default_value = metal
    if glow and not ROOM: b.inputs['Emission Color'].default_value = (*glow[0], 1); b.inputs['Emission Strength'].default_value = glow[1]
    if bump:
        n = t.nodes.new('ShaderNodeTexNoise'); n.inputs['Scale'].default_value = scale; k = t.nodes.new('ShaderNodeBump'); k.inputs['Strength'].default_value = bump; k.inputs['Distance'].default_value = .02
        q = t.nodes.new('ShaderNodeTexCoord'); t.links.new(q.outputs['Object'], n.inputs['Vector']); t.links.new(n.outputs[0], k.inputs['Height']); t.links.new(k.outputs[0], b.inputs['Normal'])
    return m
def glassmat():                                  # a thin wall: what is behind it stays where it is, its edges and lamps shine
    m, t, b, o = new('glass'); t.nodes.remove(b); f = t.nodes.new('ShaderNodeLayerWeight'); f.inputs[0].default_value = .30; r = t.nodes.new('ShaderNodeMapRange'); r.inputs[1].default_value = 0; r.inputs[2].default_value = 1; r.inputs[3].default_value = .045; r.inputs[4].default_value = .92
    p = t.nodes.new('ShaderNodeMath'); p.operation = 'POWER'; p.inputs[1].default_value = 1.7; t.links.new(f.outputs['Facing'], p.inputs[0]); t.links.new(p.outputs[0], r.inputs[0])
    a = t.nodes.new('ShaderNodeBsdfTransparent'); a.inputs[0].default_value = (.965, .975, .98, 1); g = t.nodes.new('ShaderNodeBsdfGlossy'); g.inputs['Roughness'].default_value = .03; g.inputs[0].default_value = (.95, .98, 1, 1)
    x = t.nodes.new('ShaderNodeMixShader'); t.links.new(r.outputs[0], x.inputs[0]); t.links.new(a.outputs[0], x.inputs[1]); t.links.new(g.outputs[0], x.inputs[2]); t.links.new(x.outputs[0], o.inputs[0]); return m
def gettermat(z0, z1):                           # the mirror on the inside of the dome, thin and brown at its edge
    m, t, b, o = new('getter'); t.nodes.remove(b); g = t.nodes.new('ShaderNodeBsdfGlossy'); g.inputs['Roughness'].default_value = .16; a = t.nodes.new('ShaderNodeBsdfTransparent'); x = t.nodes.new('ShaderNodeMixShader')
    q = t.nodes.new('ShaderNodeTexCoord'); sp = t.nodes.new('ShaderNodeSeparateXYZ'); n = t.nodes.new('ShaderNodeTexNoise'); n.inputs['Scale'].default_value = 1.7; ad = t.nodes.new('ShaderNodeMath'); ad.operation = 'MULTIPLY_ADD'; ad.inputs[1].default_value = .34
    t.links.new(q.outputs['Object'], sp.inputs[0]); t.links.new(q.outputs['Object'], n.inputs['Vector']); t.links.new(n.outputs[0], ad.inputs[0]); t.links.new(sp.outputs['Z'], ad.inputs[2])
    r = t.nodes.new('ShaderNodeMapRange'); r.interpolation_type = 'SMOOTHERSTEP'; r.inputs[1].default_value = z0 + .17; r.inputs[2].default_value = z1 + .17; r.inputs[3].default_value = 0; r.inputs[4].default_value = .97; t.links.new(ad.outputs[0], r.inputs[0])
    col = t.nodes.new('ShaderNodeMix'); col.data_type = 'RGBA'; t.links.new(r.outputs[0], col.inputs[0]); col.inputs[6].default_value = (.30, .20, .13, 1); col.inputs[7].default_value = (.66, .68, .72, 1); t.links.new(col.outputs[2], g.inputs[0])
    t.links.new(r.outputs[0], x.inputs[0]); t.links.new(a.outputs[0], x.inputs[1]); t.links.new(g.outputs[0], x.inputs[2]); t.links.new(x.outputs[0], o.inputs[0]); return m
def mesh(V, F, m, at=(0, 0, 0), smooth=True):
    me = bpy.data.meshes.new('m'); me.from_pydata([tuple(v) for v in V], [], F); me.update(); o = bpy.data.objects.new('m', me); o.location = at; s.collection.objects.link(o); me.materials.append(m)
    if smooth: me.polygons.foreach_set('use_smooth', [True] * len(me.polygons))
    return o
def soft(P, k=3):                                # corners cut again and again: a round line
    P = [np.array(p, float) for p in P]
    for _ in range(k): P = [P[0]] + [q for a, b in zip(P, P[1:]) for q in (a * .75 + b * .25, a * .25 + b * .75)] + [P[-1]]
    return P
def lathe(P, m, at, K=160):
    V = [(r * math.cos(2 * math.pi * k / K), r * math.sin(2 * math.pi * k / K), z) for r, z in P for k in range(K)]; n = len(P)
    return mesh(V, [(i * K + k, (i + 1) * K + k, (i + 1) * K + (k + 1) % K, i * K + (k + 1) % K) for i in range(n - 1) for k in range(K)], m, at)
def wire(P, r, m, at=(0, 0, 0), closed=False, K=10):    # a round wire through points
    cu = bpy.data.curves.new('w', 'CURVE'); cu.dimensions = '3D'; cu.bevel_depth = r; cu.bevel_resolution = 3; sp = cu.splines.new('POLY'); sp.points.add(len(P) - 1); sp.use_cyclic_u = closed
    for p, q in zip(sp.points, P): p.co = (*q, 1)
    o = bpy.data.objects.new('w', cu); o.location = at; s.collection.objects.link(o); cu.materials.append(m); return o
def strip(path, z0, z1, th, m, at):              # a sheet bent along a path (x, y), standing from z0 to z1
    o = mesh([(x, y, z) for z in (z0, z1) for x, y in path], [(i, i + 1, len(path) + i + 1, len(path) + i) for i in range(len(path) - 1)], m, at); q = o.modifiers.new('s', 'SOLIDIFY'); q.thickness = th; q.offset = 0; b = o.modifiers.new('b', 'BEVEL'); b.width = th * .3; b.segments = 2; b.limit_method = 'ANGLE'; return o
G = glassmat(); GET = gettermat(3.42, 4.02); ANODE = mat('anode', (.115, .118, .126), .40, .7, bump=.25, scale=34); MICA = mat('mica', (.60, .57, .50), .42); NICKEL = mat('nickel', (.62, .60, .57), .26, 1); COPPER = mat('copper', (.78, .42, .24), .3, 1)
CATH = mat('cathode', (.75, .70, .62), .6, 0, ((1, .215, .024), 6.5)); HEAT = mat('heater', (.8, .75, .7), .5, 0, ((1, .42, .10), 46)); SOCK = mat('socket', (.018, .018, .020), .38); RING = mat('ring', (.72, .73, .75), .22, 1)
def tube(cx, turn=0.):
    at = (cx, 0, 0); R = math.radians(turn); rot = lambda x, y: (x * math.cos(R) - y * math.sin(R), x * math.sin(R) + y * math.cos(R))
    P = soft([(0, 4.90), (.055, 4.90), (.085, 4.80), (.10, 4.66), (.22, 4.56), (.62, 4.46), (.97, 4.20), (1.0, 3.75), (1.0, 3.0)], 3) + [np.array(q) for q in ((1., 2.), (1., 1.), (1., .5))] + soft([(1.0, .42), (.99, .20), (.90, .05), (.70, .02)], 2); lathe(P, G, at)
    lathe([(r * .985, z - .012) for r, z in P if z > 3.2], GET, at)
    # mica: a disc with teeth that hold it in the glass
    for z in (3.26, .80):
        K = 240; E = [(.905 + .045 * min(1, max(0, 4 * math.sin(12 * a) - 1))) for a in (2 * math.pi * k / K for k in range(K))]; V = [(E[k] * math.cos(2 * math.pi * k / K), E[k] * math.sin(2 * math.pi * k / K), z + d) for d in (-.018, .018) for k in range(K)]
        mesh(V, [tuple(range(K - 1, -1, -1)), tuple(range(K, 2 * K))] + [(k, (k + 1) % K, K + (k + 1) % K, K + k) for k in range(K)], MICA, at, False)
    for sx in (-1, 1):
        ox = sx * .43; w, d, r, gap = .290, .30, .11, .084
        arc = lambda x, y, a0, a1: [(x + r * math.cos(a), y + r * math.sin(a)) for a in np.linspace(a0, a1, 9)]; h = math.pi / 2
        path = [(gap, -d + .055), (gap, -d)] + arc(w - r, -d + r, -h, 0) + arc(w - r, d - r, 0, h) + arc(-w + r, d - r, h, 2 * h) + arc(-w + r, -d + r, 2 * h, 3 * h) + [(-gap, -d), (-gap, -d + .055)]; path = [rot(ox + x, y) for x, y in path]
        strip(path, .93, 3.13, .034, ANODE, at)
        for k in range(6):                       # its ribs
            z = 1.13 + k * .36; rib = [rot(ox + x * 1.075, y * 1.07) for x, y in ([(gap + .03, -d)] + arc(w - r, -d + r, -h, 0) + arc(w - r, d - r, 0, h) + arc(-w + r, d - r, h, 2 * h) + arc(-w + r, -d + r, 2 * h, 3 * h) + [(-gap - .03, -d)])]; strip(rib, z - .035, z + .035, .03, ANODE, at)
        a, b = rot(ox + sx * (w + .01), 0), rot(ox + sx * (w + .135), 0); strip([a, b], .97, 3.09, .034, ANODE, at)
        X, Y = rot(ox, 0)
        wire([(X, Y, .70), (X, Y, 3.37)], .070, CATH, at); 
        for z, e in ((3.40, 1), (.66, -1)): wire([(X - .032, Y, z - .03 * e), (X - .032, Y, z + .055 * e), (X - .014, Y, z + .085 * e), (X + .014, Y, z + .085 * e), (X + .032, Y, z + .055 * e), (X + .032, Y, z - .03 * e)], .017, HEAT, at)
        for e in (-1, 1): p = rot(ox + e * .155, 0); wire([(*p, .62), (*p, 3.42)], .020, COPPER, at)
        n = 26 * 14; wire([(X + .155 * math.cos(2 * math.pi * k / 14), Y + .155 * math.sin(2 * math.pi * k / 14), .95 + 2.16 * k / n) for k in range(n)], .0085, NICKEL, at)
    # the getter's ring on its post, the leads, the pressed foot
    T = [(.40 * math.cos(a), .40 * math.sin(a) * .95 + .05, 3.74 + .05 * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 48, False)]; wire(T, .038, NICKEL, at, True); wire([(0, .42, 3.28), (0, .42, 3.76)], .022, NICKEL, at)
    for k in range(9):
        a = 2 * math.pi * (k + .5) / 10 - h + .35; p = (.60 * math.cos(a), .60 * math.sin(a)); q = rot(*[(-.43, 0), (.43, 0), (-.58, .1), (.58, .1), (-.28, -.05), (.28, -.05), (-.70, 0), (.70, 0), (0, .3)][k]); wire([(*p, .0), (*p, .28), ((p[0] * .4 + q[0] * .6), (p[1] * .4 + q[1] * .6), .55), (*q, .80)], .022, NICKEL if k % 3 else COPPER, at)
    lathe(soft([(0, .20), (.62, .20), (.74, .10), (.76, .0)], 2), G, at)
    lathe(soft([(1.02, .20), (1.10, .22), (1.13, .16), (1.13, -.10), (1.10, -.16)], 2), RING, at); lathe(soft([(0, .02), (1.0, .02), (1.03, .06), (1.05, -.02), (1.36, -.06), (1.40, -.14), (1.40, -.8)], 2), SOCK, at)
def area(loc, to, size, en, col):
    a = bpy.data.lights.new('a', 'AREA'); a.shape = 'RECTANGLE'; a.size, a.size_y = size; a.energy = en; a.color = col; o = bpy.data.objects.new('a', a); o.location = loc; o.rotation_euler = (Vector(to) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler(); s.collection.objects.link(o); return o
w = bpy.data.worlds.new('w'); s.world = w; w.use_nodes = True; bg = w.node_tree.nodes.get('Background') or w.node_tree.nodes.new('ShaderNodeBackground'); bg.inputs[0].default_value = (.5, .6, .8, 1); bg.inputs[1].default_value = .012 if ROOM else 0
cam = bpy.data.cameras.new('c'); o = bpy.data.objects.new('c', cam); s.collection.objects.link(o); s.camera = o; cam.clip_end = 100
if scene != 'one':
    A = 1.39 if scene == 'pair' else 2.4; D = 17.; tube(-1.42, 7); tube(1.42, -7); H = 5.22 if scene == 'pair' else 5.5; mid = 2.44
    wall = mat('wall', (.016, .013, .012) if ROOM else (.045, .034, .030), .42, .3, bump=.12, scale=8); mesh([(-9, 2.1, -3), (9, 2.1, -3), (9, 2.1, 9), (-9, 2.1, 9)], [(0, 1, 2, 3)], wall); mesh([(-9, -3, -.42), (9, -3, -.42), (9, 2.1, -.42), (-9, 2.1, -.42)], [(0, 1, 2, 3)], wall)
else:
    A = 1.; D = 17.; tube(0, 0); H = 5.5; mid = 2.36; s.render.film_transparent = True
o.location = (0, -D, mid + .55); o.rotation_euler = (Vector((0, 0, mid)) - o.location).to_track_quat('-Z', 'Y').to_euler(); cam.sensor_fit = 'VERTICAL'; cam.angle = 2 * math.atan(H / 2 / D)
s.render.resolution_x = W; s.render.resolution_y = round(W / A)
if ROOM:
    # two tall lamps a little behind on both sides draw the glass's edges, a wide one above and in front shows what is inside
    area((-13, 3.4, 3.2), (0, 0, 2.6), (1.6, 9), 1500, (.80, .90, 1)); area((12, 2.6, 3.0), (0, 0, 2.6), (1.6, 9), 1500, (.72, .85, 1))
    area((-4, -13, 9.5), (0, 0, 2.2), (5, 4), 900, (1, .96, .90)); area((2.5, -5, 12), (0, 0, 3.8), (10, 5), 900, (.95, .97, 1))
else:                                            # the lamp the original has behind its tubes, on the wall
    for x in ([-1.42, 1.42] if scene != 'one' else []):
        l = bpy.data.lights.new('p', 'POINT'); l.energy = 620; l.color = (1, .30, .05); l.shadow_soft_size = .4; q = bpy.data.objects.new('p', l); q.location = (x, 1.25, 1.9); s.collection.objects.link(q); q.visible_camera = False; q.visible_glossy = False
s.render.filepath = os.path.join(OUT, f'{scene}-{light}.exr'); bpy.ops.render.render(write_still=True)
im = bpy.data.images.load(os.path.abspath(s.render.filepath)); im.colorspace_settings.name = 'Non-Color'; w, h = im.size; a = np.empty(w * h * 4, np.float32); im.pixels.foreach_get(a); np.save(s.render.filepath[:-4] + '.npy', a.reshape(h, w, 4)[::-1].astype(np.float16)); os.remove(s.render.filepath)
