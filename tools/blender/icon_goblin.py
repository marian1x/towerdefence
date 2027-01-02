"""The hero of the launcher icon: a goblin with the stolen crown of the king.

    blender --background --factory-startup --python tools/blender/icon_goblin.py -- <out.png> [size] [samples]

The head is sculpted as one smooth surface from distance fields (numpy and the OpenVDB that comes with Blender),
so it has no seams. Only for pictures: the models of the game stay light and are built by build_assets.py.
"""
import math
import sys

import bpy
import numpy as np
import openvdb as vdb
from mathutils import Matrix, Vector

ARGS = sys.argv[sys.argv.index("--") + 1:]
OUT = ARGS[0]
SIZE = int(ARGS[1]) if len(ARGS) > 1 else 1024
SAMPLES = int(ARGS[2]) if len(ARGS) > 2 else 96
VOXEL = 0.016 if SIZE > 600 else 0.026


# ---------------------------------------------------------------- distance fields

def ball(p, c, r):
    """Ellipsoid (the usual good approximation)."""
    r = np.array(r if hasattr(r, "__len__") else (r, r, r), dtype=np.float32)
    q = [(p[i] - c[i]) / r[i] for i in range(3)]
    k0 = np.sqrt(sum(a * a for a in q))
    k1 = np.sqrt(sum((a / b) ** 2 for a, b in zip(q, r)))
    return k0 * (k0 - 1) / np.maximum(k1, 1e-6)


def cone(p, a, b, ra, rb, flat=(1, 1, 1)):
    """Round cone from a to b; [flat] squeezes it along the axes."""
    a = np.array(a) / flat
    b = np.array(b) / flat
    q = [p[i] / flat[i] for i in range(3)]
    d = b - a
    t = np.clip(sum((q[i] - a[i]) * d[i] for i in range(3)) / (d @ d), 0, 1)
    dist = np.sqrt(sum((q[i] - a[i] - t * d[i]) ** 2 for i in range(3)))
    return (dist - (ra + (rb - ra) * t)) * min(flat)


def join(a, b, k):
    h = np.clip(0.5 + 0.5 * (b - a) / k, 0, 1)
    return b + (a - b) * h - k * h * (1 - h)


def cut(a, b, k):
    return -join(-a, b, k)


def smile(x):
    """Lower and upper edge of the grin at [x]; it climbs higher on one side."""
    s = x + 0.05
    low = -0.80 + 0.95 * s * s + 0.13 * s
    high = -0.50 + 0.42 * s * s + 0.13 * s
    return low, high


def mouth(p):
    low, high = smile(p[0])
    d = np.maximum(p[2] - high, low - p[2]) * 0.8
    return np.maximum(d, p[1] + 0.34)


EYES = {-1: (-0.38, -0.68, 0.16), 1: (0.38, -0.68, 0.17)}
EYE_R = 0.315


def lid(p, side):
    """The upper lid: a shell over the eye, cut by a slanted plane - low at the nose, so the look is sly."""
    c = EYES[side]
    drop = 0.10 if side < 0 else 0.155
    shell = ball(p, c, EYE_R + 0.055)
    edge = (p[2] - c[2] - drop) + 0.34 * (p[0] - c[0]) * -side - 0.10 * (p[1] - c[1])
    return np.maximum(shell, -edge)


def bag(p, side):
    c = EYES[side]
    shell = ball(p, c, EYE_R + 0.045)
    edge = (p[2] - c[2] + 0.17) - 0.16 * (p[0] - c[0]) * side
    return np.maximum(shell, edge)


def head(p):
    d = ball(p, (0, 0.05, 0.22), (1.0, 0.88, 0.80))
    d = join(d, ball(p, (0, -0.10, -0.46), (0.80, 0.68, 0.52)), 0.26)
    for s in (-1, 1):
        d = join(d, ball(p, (s * 0.60, -0.50, -0.27), (0.34, 0.30, 0.27)), 0.16)
        # Ears: a wide leaf with a hollow, drooping a little at the tip.
        ear = cone(p, (s * 0.78, 0.10, 0.10), (s * 1.50, 0.16, 0.44), 0.36, 0.25, (1, 0.34, 1))
        ear = join(ear, cone(p, (s * 1.45, 0.16, 0.42), (s * 2.08, 0.22, 0.62), 0.245, 0.03, (1, 0.34, 1)), 0.10)
        ear = cut(ear, cone(p, (s * 0.98, -0.05, 0.16), (s * 1.78, 0.06, 0.52), 0.20, 0.07, (1, 0.42, 1)), 0.07)
        d = join(d, ear, 0.13)
        d = cut(d, ball(p, EYES[s], EYE_R + 0.03), 0.10)
    # Chin.
    d = join(d, ball(p, (0.02, -0.56, -0.92), (0.25, 0.20, 0.15)), 0.16)
    # The mouth, with soft lips around it.
    low, high = smile(p[0])
    front = p[1] + 0.30
    band = np.maximum(np.abs(np.maximum(p[2] - high, low - p[2])) - 0.045, front)
    d = join(d, np.maximum(band, d - 0.05), 0.05)
    d = cut(d, mouth(p), 0.035)
    # Brows: one down, one raised.
    d = join(d, cone(p, (-0.13, -0.90, 0.36), (-0.66, -0.60, 0.53), 0.12, 0.085), 0.09)
    d = join(d, cone(p, (0.13, -0.90, 0.38), (0.64, -0.60, 0.66), 0.12, 0.085), 0.09)
    for s in (-1, 1):
        d = join(d, lid(p, s), 0.03)
        d = join(d, bag(p, s), 0.04)
    # The long nose with its wings.
    nose = cone(p, (0, -0.80, 0.17), (0.0, -1.32, -0.20), 0.13, 0.185)
    for s in (-1, 1):
        nose = join(nose, ball(p, (s * 0.15, -1.08, -0.21), (0.115, 0.14, 0.10)), 0.06)
        nose = cut(nose, ball(p, (s * 0.135, -1.20, -0.315), (0.05, 0.07, 0.05)), 0.03)
    d = join(d, nose, 0.09)
    # A wart, of course.
    return join(d, ball(p, (0.50, -0.80, -0.16), 0.045), 0.03)


def sculpt(field, low, high, voxel):
    axes = [np.arange(l, h, voxel, dtype=np.float32) for l, h in zip(low, high)]
    p = np.meshgrid(*axes, indexing="ij", sparse=True)
    values = np.clip(np.broadcast_to(field(p), [len(a) for a in axes]), -voxel * 3, voxel * 3).astype(np.float32)
    grid = vdb.FloatGrid(voxel * 3)
    grid.copyFromArray(np.ascontiguousarray(values))
    points, quads = grid.convertToQuads(0.0)
    return points * voxel + np.array(low, dtype=np.float32), quads


# ---------------------------------------------------------------- Blender

def srgb(h):
    c = [((h >> s) & 255) / 255 for s in (16, 8, 0)]
    return tuple(x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c)


def material(name, color, rough=0.4, metal=0.0, coat=0.0, sss=0.0, vertex=False, glow=0.0, through=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*srgb(color), 1)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Metallic"].default_value = metal
    b.inputs["Coat Weight"].default_value = coat
    b.inputs["Coat Roughness"].default_value = 0.12
    b.inputs["Transmission Weight"].default_value = through
    if sss:
        b.inputs["Subsurface Weight"].default_value = sss
        b.inputs["Subsurface Radius"].default_value = (0.9, 0.75, 0.2)
        b.inputs["Subsurface Scale"].default_value = 0.09
    if glow:
        b.inputs["Emission Color"].default_value = (*srgb(color), 1)
        b.inputs["Emission Strength"].default_value = glow
    if vertex:
        a = m.node_tree.nodes.new("ShaderNodeVertexColor")
        a.layer_name = "Col"
        m.node_tree.links.new(a.outputs["Color"], b.inputs["Base Color"])
    return m


def mesh(name, points, faces, mat, parent=None, smooth=True):
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(map(float, v)) for v in points], [], [tuple(map(int, f)) for f in faces])
    me.materials.append(mat)
    me.polygons.foreach_set("use_smooth", [smooth] * len(me.polygons))
    o = bpy.data.objects.new(name, me)
    bpy.context.collection.objects.link(o)
    o.parent = parent
    return o


def orb(c, r, mat, parent=None, rings=32):
    r = r if hasattr(r, "__len__") else (r, r, r)
    bpy.ops.mesh.primitive_uv_sphere_add(segments=rings * 2, ring_count=rings)
    o = bpy.context.object
    o.scale = r
    o.location = c
    o.data.materials.append(mat)
    bpy.ops.object.shade_smooth()
    o.parent = parent
    return o


def soft(o, width=0.02, levels=2):
    b = o.modifiers.new("bevel", "BEVEL")
    b.width = width
    b.segments = 3
    b.limit_method = "ANGLE"
    if levels:
        s = o.modifiers.new("subsurf", "SUBSURF")
        s.levels = s.render_levels = levels
    return o


def tooth(x, z, length, width, mat, parent, lean=0.0, y=-0.60):
    """A curved fang; a negative length points down."""
    rings, n = 12, 18
    points, faces = [], []
    for i in range(rings):
        t = max(0, i - 1) / (rings - 2)
        r = width * math.sqrt(max(0.0, 1 - t ** 1.7)) * (0.05 if i == 0 else 1) + 0.002
        for j in range(n):
            a = j / n * math.tau
            points.append((x + lean * t * t + math.cos(a) * r, y - 0.07 * math.sin(t * 2.2) + math.sin(a) * r * 0.8, z + length * t))
    for i in range(rings - 1):
        for j in range(n):
            a, b = i * n + j, i * n + (j + 1) % n
            faces.append((a, b, b + n, a + n) if length > 0 else (b, a, a + n, b + n))
    return mesh("tooth", points, faces, mat, parent)


def eye(side, parent):
    c = Vector(EYES[side])
    o = orb(c, EYE_R, material("white", 0xFFF6DA, 0.12, coat=0.6), parent, 160)
    me = o.data
    names = [("iris_o", 0xC85A00), ("iris", 0xFFB300), ("iris_i", 0xFFE14A), ("pupil", 0x160A08)]
    for n, col in names:
        me.materials.append(material(n, col, 0.1, coat=1.0, glow=0.25 if n.startswith("iris") else 0))
    # Both eyes look a little to the side, at something shiny.
    look = Vector((0.24, -1, -0.03)).normalized()
    for f in me.polygons:
        a = math.degrees(f.center.normalized().angle(look))
        # A cat's pupil: narrow sideways.
        rel = f.center.normalized() - look
        slit = math.hypot(rel.x / 0.22, rel.z / 0.36)
        f.material_index = 4 if slit < 1 else 3 if a < 26 else 2 if a < 36 else 1 if a < 41 else 0
    light = material("spark", 0xFFFFFF, 0.2, glow=3.0)
    orb(c + Vector((-0.045, -EYE_R - 0.005, 0.085)), (0.05, 0.02, 0.05), light, parent, 12)
    orb(c + Vector((0.125, -EYE_R + 0.03, -0.075)), (0.022, 0.012, 0.022), light, parent, 12)


def crown(parent):
    gold = material("gold", 0xFFC531, 0.27, metal=0.45, coat=0.5, glow=0.10)
    deep = material("gold_d", 0xF09A18, 0.3, metal=0.5, glow=0.06)
    velvet = material("velvet", 0xC2183C, 0.75)
    holder = bpy.data.objects.new("crown", None)
    bpy.context.collection.objects.link(holder)
    holder.parent = parent
    holder.matrix_local = Matrix.Translation((0.10, -0.02, 0.84)) @ Matrix.Rotation(math.radians(13), 4, "Y") @ Matrix.Rotation(math.radians(9), 4, "X")
    points_n, per = 6, 20
    n = points_n * per
    rows = [0.0, 0.16, 0.32, 1.0]
    pts, faces = [], []
    for row in rows:
        for j in range(n):
            a = (j / n) * math.tau - math.pi / 2
            t = abs(((j / per) + 0.5) % 1 - 0.5) * 2   # 0 at a spike, 1 in the valley
            top = 0.34 + 0.44 * (1 - t) ** 0.85
            z = row * 0.30 / 0.32 if row < 1 else top
            r = 0.72 + 0.20 * z
            pts.append((math.cos(a) * r, math.sin(a) * r * 0.94, z))
    for i in range(len(rows) - 1):
        for j in range(n):
            a, b = i * n + j, i * n + (j + 1) % n
            faces.append((a, b, b + n, a + n))
    o = mesh("crown", pts, faces, gold, holder)
    s = o.modifiers.new("solid", "SOLIDIFY")
    s.thickness = 0.06
    s.offset = 0
    soft(o, 0.018, 1)
    for z, r, thick in ((0.015, 0.735, 0.062), (0.285, 0.785, 0.045)):
        bpy.ops.mesh.primitive_torus_add(major_radius=r, minor_radius=thick, major_segments=96, minor_segments=20)
        ring = bpy.context.object
        ring.scale = (1, 0.945, 1)
        ring.location = (0, 0, z)
        ring.data.materials.append(gold if z > 0.1 else deep)
        bpy.ops.object.shade_smooth()
        ring.parent = holder
    orb((0, 0, 0.20), (0.70, 0.66, 0.42), velvet, holder)
    ruby = material("ruby", 0xFF1F3D, 0.06, coat=1.0, glow=0.35)
    blue = material("sapphire", 0x2A7BFF, 0.06, coat=1.0, glow=0.35)
    for i in range(points_n):
        a = i / points_n * math.tau - math.pi / 2
        z = 0.78
        r = 0.72 + 0.20 * z
        orb((math.cos(a) * r, math.sin(a) * r * 0.94, z + 0.05), 0.10, gold, holder, 20)
        # The great ruby sits in front, smaller stones around the band.
        big = i == 0
        g = orb((math.cos(a) * 0.80, math.sin(a) * 0.80 * 0.94, 0.17 if not big else 0.20), (0.135, 0.07, 0.155) if big else (0.075, 0.05, 0.075), ruby if i % 2 == 0 else blue, holder, 20)
        g.rotation_euler = (0, 0, a + math.pi / 2)
        if big:
            f = orb((math.cos(a) * 0.775, math.sin(a) * 0.775 * 0.94, 0.20), (0.175, 0.06, 0.195), deep, holder, 24)
            f.rotation_euler = (0, 0, a + math.pi / 2)
    for i in range(points_n):
        a = (i + 0.5) / points_n * math.tau - math.pi / 2
        orb((math.cos(a) * 0.795, math.sin(a) * 0.795 * 0.94, 0.15), 0.042, material("pearl", 0xFFF4E0, 0.15, coat=1.0), holder, 14)


def paint(points):
    """Skin colours: warm nose, ear hollows and cheeks, darker above and behind."""
    p = [points[:, i] for i in range(3)]
    def near(d, w):
        return np.clip(1 - d / w, 0, 1)[:, None]
    base = np.array(srgb(0x7AD62E))
    col = np.repeat(base[None], len(points), 0)
    def mix(color, k):
        nonlocal col
        col = col + (np.array(srgb(color)) - col) * k
    mix(0x4DAA2A, np.clip((p[1] + 0.15) / 0.7, 0, 1)[:, None] * 0.8)
    mix(0xB4EC48, near(np.abs(p[2] + 0.18) + np.abs(np.abs(p[0]) - 0.58) * 0.8 + np.maximum(0, p[1] + 0.5), 0.4) * 0.75)
    for s in (-1, 1):
        ear = cone(p, (s * 1.0, -0.05, 0.16), (s * 1.78, 0.06, 0.52), 0.17, 0.05, (1, 0.42, 1))
        mix(0xE58A62, np.clip(1 - ear / 0.06, 0, 1)[:, None] * 0.85 * (p[1] < 0.16)[:, None])
        mix(0x2F7A25, near(np.minimum(np.abs(lid(p, s)) + 0.0, 9), 0.03) * 0.35)
    nose = cone(p, (0, -1.0, 0.0), (0, -1.32, -0.20), 0.05, 0.16)
    mix(0xCDEB50, near(np.maximum(nose, 0), 0.16) * 0.75)
    mix(0xF0865A, near(ball(p, (0, -1.44, -0.20), (0.16, 0.12, 0.14)), 0.12) * 0.55)
    mix(0x2F7A25, near(np.maximum(cone(p, (-0.13, -0.94, 0.38), (-0.66, -0.64, 0.56), 0.10, 0.07), 0), 0.05) * 0.75)
    mix(0x2F7A25, near(np.maximum(cone(p, (0.13, -0.94, 0.40), (0.64, -0.64, 0.69), 0.10, 0.07), 0), 0.05) * 0.75)
    low, high = smile(p[0])
    lips = np.abs(np.maximum(p[2] - high, low - p[2]))
    mix(0x3C8A2A, near(lips + np.maximum(0, p[1] + 0.34) * 3, 0.07) * 0.6)
    inside = (np.clip(-np.maximum(p[2] - high, low - p[2]) / 0.02, 0, 1) * (p[1] < 0))[:, None]
    mix(0x3A0A1C, inside)
    return col


def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    hero = bpy.data.objects.new("hero", None)
    scene.collection.objects.link(hero)
    hero.rotation_euler = (math.radians(2), math.radians(-4), math.radians(-9))

    points, quads = sculpt(head, (-2.25, -1.62, -1.25), (2.25, 1.05, 1.15), VOXEL)
    skin = material("skin", 0x63BF2A, 0.42, coat=0.18, sss=0.25, vertex=True)
    o = mesh("head", points, quads[:, ::-1], skin, hero)
    me = o.data
    attr = me.color_attributes.new("Col", "FLOAT_COLOR", "POINT")
    attr.data.foreach_set("color", np.concatenate([paint(points), np.ones((len(points), 1))], 1).astype(np.float32).ravel())
    o.modifiers.new("smooth", "CORRECTIVE_SMOOTH").iterations = 4

    for s in (-1, 1):
        eye(s, hero)
    ivory = material("ivory", 0xFFF3D2, 0.22, coat=0.6, sss=0.1)
    gold = material("goldtooth", 0xFFBE2E, 0.18, metal=0.8, coat=0.5)
    for x, size in ((-0.50, 0.11), (-0.35, 0.15), (-0.18, 0.15), (0.0, 0.14), (0.17, 0.155), (0.33, 0.15), (0.47, 0.12)):
        low, high = smile(x)
        tooth(x, high + 0.03, -size - 0.03, 0.078, gold if x == 0.17 else ivory, hero, y=-0.66 + 0.45 * x * x)
    for x, size in ((-0.27, 0.10), (-0.10, 0.09), (0.07, 0.09), (0.24, 0.10)):
        low, high = smile(x)
        tooth(x, low - 0.03, size + 0.03, 0.07, ivory, hero, y=-0.64 + 0.45 * x * x)
    # Two big tusks grow over the upper lip.
    for s, x in ((-1, -0.45), (1, 0.42)):
        low, high = smile(x)
        tooth(x, low - 0.05, 0.40, 0.085, ivory, hero, lean=s * 0.05, y=-0.74)
    orb((0.02, -0.44, -0.80), (0.30, 0.20, 0.13), material("tongue", 0xE2506A, 0.3, coat=0.5), hero)

    crown(hero)
    # The stolen cape of the king with its white fur, mostly outside the picture.
    orb((0, 0.25, -1.62), (1.15, 0.72, 0.62), material("cape", 0xB3123E, 0.7), hero)
    bpy.ops.mesh.primitive_torus_add(major_radius=0.72, minor_radius=0.20, major_segments=72, minor_segments=24)
    fur = bpy.context.object
    fur.data.materials.append(material("fur", 0xF4EBDD, 0.85))
    fur.location = (0, 0.10, -1.16)
    fur.scale = (1, 0.85, 0.8)
    bpy.ops.object.shade_smooth()
    fur.parent = hero

    # Light: a warm key, a soft front, and two strong rims that cut the head out of the background.
    def area(at, size, power, color):
        l = bpy.data.lights.new("l", "AREA")
        l.size, l.energy, l.color = size, power, srgb(color)
        ob = bpy.data.objects.new("l", l)
        ob.location = at
        ob.rotation_euler = (Vector((0, 0, 0.1)) - Vector(at)).to_track_quat("-Z", "Y").to_euler()
        scene.collection.objects.link(ob)
    area((-3.2, -4.2, 4.2), 2.2, 520, 0xFFF2DA)
    area((3.5, -5.0, 0.5), 4.0, 210, 0xCFE0FF)
    area((3.6, 2.6, 2.4), 1.8, 620, 0xFF8AE0)
    area((-3.8, 2.6, 1.4), 1.8, 480, 0x7FD8FF)
    world = bpy.data.worlds.new("w")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs[0].default_value = (0.62, 0.60, 0.85, 1)
    world.node_tree.nodes["Background"].inputs[1].default_value = 0.42
    scene.world = world

    cam = bpy.data.cameras.new("c")
    cam.type = "PERSP"
    cam.lens = 92
    co = bpy.data.objects.new("c", cam)
    target = Vector((0.06, 0, 0.30))
    co.location = target + Vector((0, -11.2, -0.9))
    co.rotation_euler = (target - co.location).to_track_quat("-Z", "Y").to_euler()
    scene.collection.objects.link(co)
    scene.camera = co

    r = scene.render
    r.engine = "CYCLES"
    scene.cycles.samples = SAMPLES
    scene.cycles.use_denoising = True
    r.resolution_x = r.resolution_y = SIZE
    r.film_transparent = True
    r.image_settings.file_format = "PNG"
    r.image_settings.color_mode = "RGBA"
    scene.view_settings.view_transform = "Standard"
    scene.view_settings.look = "None"
    r.filepath = OUT
    bpy.ops.render.render(write_still=True)
    print("ICON DONE", len(points))


main()
