"""Renders exported game models: a QA contact sheet and/or transparent UI icons.

  blender --background --factory-startup --python tools/blender/render_previews.py -- <project-root> sheet|icons|ages|enemies|chars [only-key ...]
"""
import json
import math
import os
import sys

import bpy

sys.path.insert(0, os.path.dirname(__file__))
import common as c  # noqa: E402
import kit  # noqa: E402

ROOT, MODE, *ONLY = sys.argv[sys.argv.index("--") + 1:]
MODELS = os.path.join(ROOT, "app", "src", "main", "assets", "models")
ICONS = os.path.join(ROOT, "app", "src", "main", "res", "drawable-nodpi")
AGE_ICONS = os.path.join(ROOT, "app", "src", "main", "assets", "icons")
OUTDIR = os.path.join(ROOT, "tools", "blender", "out")
with open(os.path.join(MODELS, "models.json")) as f:
    META = json.load(f)


def load(name, x=0.0, y=0.0, z=0.0, rot=0.0, scale=1.0, pose=None, frame=6):
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=os.path.join(MODELS, name + ".glb"))
    new = [o for o in bpy.data.objects if o not in before]
    for o in new:
        if o.type == 'MESH' and o.data.materials and o.data.materials[0].name.startswith("Neon"):
            # The lights of the last age shine in the game's own shader; here in a material that looks the same.
            o.data.materials[0].name = "Imported"
            o.data.materials[0] = kit.material(kit.LIGHT)
    for r in [o for o in new if o.parent is None]:
        r.location = c.gl(x, y, z)
        r.rotation_euler = (0, 0, math.radians(rot))
        r.scale = (scale,) * 3
    if pose:
        for o in new:
            if o.type == 'ARMATURE' and pose in bpy.data.actions:
                o.animation_data_create()
                o.animation_data.action = bpy.data.actions[pose]
                bpy.context.scene.frame_set(frame)
    return new


def tower(kind, level, x=0.0, z=0.0):
    objs = load("%s_%d" % (kind, level), x=x, z=z)
    head_y = META["%s_%d" % (kind, level)].get("headY", 0.0)
    if kind in ("frost", "brazier", "banner", "spikes", "storm"):
        return objs
    if kind == "archer":
        objs += load("archer_crew", x=x, y=head_y, z=z, scale=0.5, pose="holding-both-shoot")
    else:
        objs += load("%s_head" % kind, x=x, y=head_y, z=z, rot=-30)
    return objs


def sheet():
    c.reset()
    towers = ["archer", "ballista", "catapult", "repeater", "frost", "brazier", "banner"]
    rows = [[("%s_%d" % (k, l), k) for k in towers] for l in (1, 2, 3)]
    rows += [[("%s_%d" % (k, l), None) for k in ("house", "lumber", "quarry", "barracks")] for l in (1, 2, 3)]
    rows += [[("keep", None), ("wall_block", None), ("arrow", None), ("boulder", None), ("selection", None)]]
    for r, row in enumerate(rows):
        for i, (name, kind) in enumerate(row):
            x, z = i * 1.6, r * 1.9
            if kind:
                tower(kind, int(name[-1]), x=x, z=z)
            else:
                load(name, x=x - (0.8 if name == "keep" else 0.0), z=z)
    c.setup_render(res=1400, transparent=False)
    c.frame_camera(margin=0.9, yaw=20.0, pitch=40.0)
    c.render(os.path.join(OUTDIR, "sheet.png"))


ICON_SET = {
    "archer": lambda: tower("archer", 1),
    "ballista": lambda: tower("ballista", 1),
    "catapult": lambda: tower("catapult", 1),
    "frost": lambda: tower("frost", 1),
    "brazier": lambda: tower("brazier", 1),
    "repeater": lambda: tower("repeater", 1),
    "banner": lambda: tower("banner", 1),
    "spikes": lambda: tower("spikes", 1),
    "storm": lambda: tower("storm", 1),
    "bombard": lambda: tower("bombard", 1),
    "dragon": lambda: tower("dragon", 1),
    "wall": lambda: load("wall_block"),
    "house": lambda: load("house_1"),
    "lumber": lambda: load("lumber_1"),
    "quarry": lambda: load("quarry_1"),
    "barracks": lambda: load("barracks_1"),
    "unit_swordsman": lambda: load("swordsman", pose="idle", frame=4),
    "unit_bowman": lambda: load("archer_crew", pose="holding-both-shoot", frame=4),
    "unit_knight": lambda: load("knight", pose="idle", frame=4),
    "unit_pikeman": lambda: load("pikeman", pose="idle", frame=4),
}


AGES = ("gunpowder", "industrial", "modern", "cyberpunk")


def age_icons():
    """The buildings and soldiers of the later ages for the build bar (ONLY = ages or names)."""
    os.makedirs(AGE_ICONS, exist_ok=True)
    names = ["archer", "ballista", "catapult", "frost", "brazier", "repeater", "banner", "wall", "house", "lumber", "quarry", "barracks",
             "unit_swordsman", "unit_bowman", "unit_knight"]
    for age in AGES:
        for key in names:
            if ONLY and age not in ONLY and key not in ONLY:
                continue
            c.reset()
            if key.startswith("unit_"):
                objs = load("%s_%s" % ({"unit_bowman": "archer_crew"}.get(key, key[5:]), age), pose="idle", frame=4)
            elif key == "wall":
                objs = load("wall_block_%s" % age)
            else:
                name = "%s_2_%s" % (key, age)
                objs = load(name)
                y = META[name].get("headY", 0.0)
                if key == "archer":
                    objs += load("archer_crew_%s" % age, y=y, scale=0.5, pose="idle")
                elif key in ("ballista", "catapult", "repeater"):
                    objs += load("%s_head_%s" % (key, age), y=y, rot=-30)
            c.setup_render(res=192, transparent=True, ambient=0.5 if age == "cyberpunk" else 0.42, sun=2.7)
            if key.startswith("unit_") and any(o.type == 'ARMATURE' for o in objs):
                c.frame_camera(box=((0.0, 0.0, 0.48), 1.02), margin=1.0, yaw=28.0, pitch=14.0)
            else:
                c.frame_camera(objs, margin=1.0 if key == "wall" else 0.9, yaw=35.0, pitch=28.0)
            c.render(os.path.join(AGE_ICONS, "%s_%s.png" % (key, age)))


def falling_arrows():
    """Three arrows coming down side by side (thickened: a real shaft would vanish at icon size)."""
    objs = []
    for i, (x, z) in enumerate(((-0.17, 0.06), (0.0, -0.05), (0.17, 0.06))):
        new = load("arrow")
        for r in [o for o in new if o.parent is None]:
            r.rotation_mode = 'XYZ'
            r.rotation_euler = (math.radians(90), math.radians(-14), 0)
            r.scale = (2.4, 1.15, 2.4)
            r.location = (x, 0, z)
        objs += new
    return objs


def tar_barrel():
    k = kit.Kit(5)
    k.lathe([(0.0, 0.0), (0.46, 0.0), (0.43, 0.035), (0.0, 0.05)], 0x2A2028, n=16, mat=kit.GLOSS)
    k.lathe([(0.17, 0.04), (0.23, 0.2), (0.235, 0.3), (0.18, 0.5)], kit.WOOD_L, n=12)
    for y, r in ((0.13, 0.215), (0.38, 0.226)):
        k.lathe([(r, y - 0.025), (r + 0.012, y), (r, y + 0.025)], kit.GOLD, n=12, mat=kit.GLOSS)
    k.lathe([(0.19, 0.47), (0.2, 0.52), (0.13, 0.55), (0.0, 0.56)], 0x2A2028, n=12, mat=kit.GLOSS)
    for a, l in ((20, 0.16), (75, 0.1), (-35, 0.12)):
        s, q = math.sin(math.radians(a)), math.cos(math.radians(a))
        k.beam((s * 0.205, 0.5, q * 0.205), (s * 0.235, 0.5 - l, q * 0.235), 0.07, 0x2A2028, mat=kit.GLOSS)
    return [k.finish("tar")]


def nova_crystal():
    """A star of ice shards."""
    k = kit.Kit(6)

    def shard(yaw, roll, r, h):
        with k.at(0, 0.3, 0, yaw=yaw):
            with k.at(roll=roll):
                ring = lambda rr, y: [(math.cos(i * kit.TAU / 6) * rr, y, math.sin(i * kit.TAU / 6) * rr) for i in range(6)]
                k.hull([(0, 0, 0)] + ring(r, h * 0.45) + ring(r * 0.7, h * 0.7) + [(0, h, 0)], kit.ICE, mat=kit.FROST)
    shard(0, 0, 0.11, 0.56)
    for i in range(6):
        shard(-20, 60 * i + 60, 0.085, 0.42 if i % 2 else 0.5)
    for i in range(5):
        shard(i * 72 + 90, 62, 0.07, 0.34)
    k.ball(0.13, 0xE8FBFF, 0, 0.3, 0, mat=kit.FROST, n=12)
    return [k.finish("nova", ground=False)]


def meteor():
    k = kit.Kit(7)
    k.rock(0.25, 0, 0.26, 0, color=0x4A3432, squash=0.95, seed=3)
    for i in range(9):
        a, b = i * 2.4, 0.5 + 0.8 * math.sin(i * 1.7)
        x, y, z = math.cos(a) * math.cos(b) * 0.225, 0.26 + math.sin(b) * 0.2, math.sin(a) * math.cos(b) * 0.225
        k.rock(0.06, x, y, z, color=kit.FIRE, seed=i)
    # Flames streaming up and back.
    for i, (dx, r, h, col) in enumerate(((0.0, 0.2, 0.75, kit.FIRE_L), (-0.13, 0.13, 0.55, 0xFFA02E), (0.14, 0.13, 0.6, 0xFFA02E), (-0.02, 0.16, 0.5, kit.FIRE))):
        with k.at(dx * 0.7, 0.3, -0.05 * i, roll=-24 - dx * 60):
            k.lathe([(0.0, 0.0), (r, h * 0.12), (r * 0.8, h * 0.4), (r * 0.35, h * 0.72), (0.0, h)], col, n=9, mat=kit.GLOW,
                    colors=[0xD83A10, kit.FIRE, kit.mix(kit.FIRE, col, 0.6), col])
    return [k.finish("meteor", ground=False)]


def war_horn():
    k = kit.Kit(8)
    pts = [(-0.42, 0.42, 0.03), (-0.34, 0.27, 0.05), (-0.2, 0.17, 0.075), (-0.02, 0.15, 0.1), (0.16, 0.23, 0.13), (0.3, 0.4, 0.17)]
    for i in range(len(pts) - 1):
        (x0, y0, r0), (x1, y1, r1) = pts[i], pts[i + 1]
        dx, dy = x1 - x0, y1 - y0
        n = math.hypot(dx, dy)

        def ring(x, y, r):
            return [(x - dy / n * math.cos(a) * r, y + dx / n * math.cos(a) * r, math.sin(a) * r) for a in (j * kit.TAU / 12 for j in range(12))]
        k.hull(ring(x0, y0, r0) + ring(x1, y1, r1), 0xF2EAD2 if i % 2 else 0xE2D2A8, mat=kit.GLOSS)
        if i in (1, 3, 4):
            e = 0.03 if i < 4 else 0.05
            k.hull(ring(x1 - dx / n * e, y1 - dy / n * e, r1 + 0.018) + ring(x1 + dx / n * 0.015, y1 + dy / n * 0.015, r1 + 0.02), kit.GOLD, mat=kit.GLOSS)
    k.hull([(0.3 - 0.02 + math.cos(a) * 0.0, 0.42, 0) for a in (0,)] + [(0.31 - 0.83 * math.cos(a) * 0.14, 0.415 + 0.5 * math.cos(a) * 0.14, math.sin(a) * 0.14) for a in (j * kit.TAU / 12 for j in range(12))], 0x5A3A22)
    # Blue cord with a tassel.
    for (a, b) in (((-0.34, 0.24, 0.05), (-0.2, -0.02, 0.08)), ((-0.2, -0.02, 0.08), (0.02, -0.04, 0.09)), ((0.02, -0.04, 0.09), (0.14, 0.12, 0.09))):
        k.beam(a, b, 0.035, kit.BLUE_L, bevel=0.01)
    k.hull([(-0.09 + d, y, 0.09 + e) for d, y in ((-0.03, -0.03), (0.03, -0.03), (-0.055, -0.2), (0.055, -0.2)) for e in (-0.02, 0.03)], kit.BLUE)
    return [k.finish("horn", ground=False)]


ABILITY_ICON_SET = {
    "ability_volley": falling_arrows,
    "ability_militia": lambda: load("swordsman", pose="attack-melee-right", frame=4),
    "ability_tar": tar_barrel,
    "ability_nova": nova_crystal,
    "ability_meteor": meteor,
    "ability_rally": war_horn,
}


def relic_horn():
    """The veterans' horn: a dark, gold-bound sister of the Rally Horn."""
    k = kit.Kit(11)
    pts = [(-0.4, 0.02, 0.04), (-0.36, 0.2, 0.06), (-0.24, 0.35, 0.085), (-0.04, 0.42, 0.115), (0.18, 0.38, 0.15), (0.36, 0.24, 0.2)]
    for i in range(len(pts) - 1):
        (x0, y0, r0), (x1, y1, r1) = pts[i], pts[i + 1]
        dx, dy = x1 - x0, y1 - y0
        n = math.hypot(dx, dy)

        def ring(x, y, r):
            return [(x - dy / n * math.cos(a) * r, y + dx / n * math.cos(a) * r, math.sin(a) * r) for a in (j * kit.TAU / 14 for j in range(14))]
        k.hull(ring(x0, y0, r0) + ring(x1, y1, r1), 0x7A4526 if i % 2 else 0x5C3018, mat=kit.GLOSS)
        e = 0.03 if i < 4 else 0.06
        k.hull(ring(x1 - dx / n * e, y1 - dy / n * e, r1 + 0.02) + ring(x1 + dx / n * 0.02, y1 + dy / n * 0.02, r1 + 0.024), kit.GOLD, mat=kit.GLOSS)
    k.ball(0.055, 0xE0403A, -0.04, 0.43, 0.115, mat=kit.GLOSS, n=10)
    return [k.finish("relic_horn", ground=False)]


def relic_hammer():
    k = kit.Kit(12)
    with k.at(0, 0, 0, roll=-28):
        k.lathe([(0.045, -0.35), (0.05, 0.3)], kit.WOOD_L, n=10)
        for y in (-0.33, -0.2, 0.16):
            k.lathe([(0.0, y - 0.03), (0.068, y - 0.03), (0.068, y + 0.03), (0.0, y + 0.03)], kit.GOLD, n=10, mat=kit.GLOSS)
        k.hull([(sx * 0.27, 0.36 + sy * 0.13, sz * 0.13) for sx in (-1, 1) for sy in (-1, 1) for sz in (-1, 1)], 0x9FB0C8, mat=kit.GLOSS)
        for sx in (-1, 1):
            k.hull([(sx * (0.24 + 0.09 * d), 0.36 + sy * (0.155 - 0.02 * d), sz * (0.155 - 0.02 * d)) for d in (0, 1) for sy in (-1, 1) for sz in (-1, 1)],
                   0x5D6E8C, mat=kit.GLOSS)
        k.hull([(sx * 0.06, 0.36 + sy * 0.145, sz * 0.145) for sx in (-1, 1) for sy in (-1, 1) for sz in (-1, 1)], kit.GOLD, mat=kit.GLOSS)
    return [k.finish("relic_hammer", ground=False)]


def relic_winter():
    """A heart cut from old ice, bound in silver."""
    k = kit.Kit(13)

    def lobe(sx):
        pts = []
        for i in range(9):
            a = math.pi * i / 8
            x, y = sx * (0.17 + math.cos(a) * 0.17), 0.36 + math.sin(a) * 0.16
            pts += [(x, y, 0.07), (x, y, -0.07), (sx * (0.17 + math.cos(a) * 0.1), 0.36 + math.sin(a) * 0.09, 0.14)]
        return pts + [(0, -0.12, 0.03), (0, -0.12, -0.03), (0, 0.33, 0.1), (0, 0.33, -0.1), (sx * 0.08, 0.12, 0.12)]
    k.hull(lobe(-1), 0x7FD8FF, mat=kit.FROST)
    k.hull(lobe(1), 0xA9E9FF, mat=kit.FROST)
    for x, y, r, h in ((-0.32, 0.5, 35, 0.2), (0.34, 0.48, -40, 0.18), (0.0, 0.46, 4, 0.24)):
        with k.at(x, y, 0, roll=r):
            ring = lambda rr, yy: [(math.cos(i * kit.TAU / 6) * rr, yy, math.sin(i * kit.TAU / 6) * rr) for i in range(6)]
            k.hull([(0, -0.08, 0)] + ring(0.05, 0.0) + [(0, h, 0)], 0xDDF6FF, mat=kit.FROST)
    k.beam((-0.27, 0.3, 0.13), (0.24, 0.08, 0.12), 0.035, 0xDCE6F2, mat=kit.GLOSS)
    k.beam((0.27, 0.3, 0.13), (-0.2, 0.06, 0.12), 0.035, 0xDCE6F2, mat=kit.GLOSS)
    return [k.finish("relic_winter", ground=False)]


def relic_lantern():
    k = kit.Kit(14)
    iron = 0x3A3F5C
    k.lathe([(0.0, 0.0), (0.2, 0.0), (0.2, 0.05), (0.15, 0.09), (0.0, 0.09)], iron, n=8, mat=kit.GLOSS)
    k.lathe([(0.0, 0.1), (0.12, 0.1), (0.15, 0.24), (0.12, 0.4), (0.0, 0.42)], 0xFFD25A, n=12, mat=kit.GLOW)
    for i in range(6):
        a = i * kit.TAU / 6 + 0.2
        k.beam((math.cos(a) * 0.17, 0.06, math.sin(a) * 0.17), (math.cos(a) * 0.17, 0.43, math.sin(a) * 0.17), 0.03, kit.GOLD, mat=kit.GLOSS)
    k.lathe([(0.0, 0.42), (0.21, 0.42), (0.21, 0.46), (0.1, 0.56), (0.04, 0.6), (0.0, 0.6)], iron, n=8, mat=kit.GLOSS)
    k.lathe([(0.19, 0.415), (0.225, 0.43), (0.19, 0.47)], kit.GOLD, n=8, mat=kit.GLOSS)
    prev = None
    for i in range(9):
        a = math.pi * i / 8
        p = (math.cos(a) * 0.1, 0.6 + math.sin(a) * 0.12, 0)
        if prev:
            k.beam(prev, p, 0.03, kit.GOLD, mat=kit.GLOSS)
        prev = p
    return [k.finish("relic_lantern", ground=False)]


def relic_feather():
    """A storm-blue feather with a bright shaft."""
    k = kit.Kit(15)
    with k.at(0, 0, 0, roll=-30):
        for side in (-1, 1):
            n = 9
            for i in range(n):
                t = i / (n - 1)
                y = -0.12 + 0.62 * t
                w = 0.17 * math.sin(math.pi * min(1.0, 0.18 + t * 0.86)) + 0.02
                col = kit.mix(0x2E5BE0, 0x9FE8FF, t)
                k.hull([(0, y - 0.05, 0.015), (0, y + 0.05, 0.015), (0, y, -0.02), (side * w, y + 0.12, 0.0), (side * w * 0.9, y + 0.04, -0.01),
                        (side * w * 0.5, y + 0.12, 0.02)], col, mat=kit.GLOSS)
        k.beam((0, -0.36, 0.02), (0, 0.55, 0.02), 0.028, 0xFFF3C4, mat=kit.GLOSS)
        k.lathe([(0.0, -0.4), (0.03, -0.38), (0.035, -0.26), (0.0, -0.24)], kit.GOLD, n=8, mat=kit.GLOSS)
        for pts in (((-0.02, 0.2), (0.06, 0.22), (-0.03, 0.04), (0.03, 0.06)), ((-0.01, 0.09), (0.08, 0.08), (-0.05, -0.12))):
            k.hull([(x, y, z) for x, y in pts for z in (0.035, 0.06)], 0xFFE04A, mat=kit.GLOW)
    return [k.finish("relic_feather", ground=False)]


def relic_crown():
    """Two crowns forged into one: gold around iron."""
    k = kit.Kit(16)
    for r, y0, h, n, col, turn in ((0.3, 0.0, 0.3, 8, kit.GOLD, 0.0), (0.235, 0.1, 0.36, 6, 0x59607E, 0.26)):
        for i in range(n * 2):
            a0, a1 = (turn + i * kit.TAU / (n * 2)), (turn + (i + 1) * kit.TAU / (n * 2))
            top = lambda i: y0 + (h if i % 2 == 0 else h * 0.5)
            pts = []
            for a, t in ((a0, top(i)), (a1, top(i + 1))):
                for rr in (r, r - 0.035):
                    pts += [(math.cos(a) * rr, y0, math.sin(a) * rr), (math.cos(a) * (rr + 0.03), t, math.sin(a) * (rr + 0.03))]
            k.hull(pts, col, mat=kit.GLOSS)
        for i in range(n):
            a = turn + i * kit.TAU / n
            k.ball(0.035, 0xFFF0A8 if col == kit.GOLD else 0xB9C4E0, math.cos(a) * (r + 0.025), y0 + h + 0.015, math.sin(a) * (r + 0.025), mat=kit.GLOSS, n=8)
    k.lathe([(0.3, 0.0), (0.325, 0.03), (0.3, 0.07)], 0xFFE58A, n=24, mat=kit.GLOSS)
    for i in range(8):
        a = (i + 0.5) * kit.TAU / 8
        k.ball(0.032, (0xE0403A, 0x3FA0FF)[i % 2], math.cos(a) * 0.31, 0.1, math.sin(a) * 0.31, mat=kit.GLOSS, n=8)
    return [k.finish("relic_crown", ground=False)]


RELIC_ICON_SET = {
    "relic_horn": relic_horn,
    "relic_hammer": relic_hammer,
    "relic_winter": relic_winter,
    "relic_lantern": relic_lantern,
    "relic_feather": relic_feather,
    "relic_crown": relic_crown,
}


ENEMY_ICON_SET = {
    "enemy_raider": lambda: load("raider", pose="walk", frame=8),
    "enemy_outrider": lambda: load("outrider", pose="sprint", frame=6),
    "enemy_brute": lambda: load("brute", pose="attack-melee-right", frame=6),
    "enemy_warlord": lambda: load("warlord", pose="attack-melee-right", frame=5),
    "enemy_shieldbearer": lambda: load("rival", pose="holding-right", frame=4),
    "enemy_shaman": lambda: load("shaman", pose="holding-right", frame=4),
    "enemy_harpy": lambda: load("outrider", pose="sprint", frame=3),
    "enemy_ram": lambda: load("brute", pose="walk", frame=6),
}


def icons(only_enemies=False):
    items = ENEMY_ICON_SET if only_enemies else {**ICON_SET, **ABILITY_ICON_SET, **RELIC_ICON_SET, **ENEMY_ICON_SET}
    for key, fn in items.items():
        if ONLY and key not in ONLY:
            continue
        c.reset()
        objs = fn()
        # Little fill light: the icons sit on dark cards and need their shadows.
        c.setup_render(res=256, transparent=True, ambient=0.42, sun=2.7)
        if key == "ability_militia":
            c.frame_camera(box=((0.0, 0.0, 0.56), 0.86), margin=1.0, yaw=28.0, pitch=14.0)
        elif key.startswith(("ability_", "relic_")):
            c.frame_camera(objs, margin=0.86, yaw=12.0, pitch=24.0)
        elif key.startswith("unit_") or key.startswith("enemy_"):
            # Skinned meshes report loose bounds; characters are ~1 unit tall from the origin.
            c.frame_camera(box=((0.0, 0.0, 0.48), 1.02), margin=1.0, yaw=28.0, pitch=14.0)
        else:
            c.frame_camera(objs, margin=1.0 if key == "wall" else 0.9, yaw=35.0, pitch=28.0)
        fname = ("ic_%s.png" if key.startswith(("unit_", "enemy_", "ability_", "relic_")) else "ic_build_%s.png") % key
        c.render(os.path.join(ICONS, fname))


def chars():
    c.reset()
    for i, name in enumerate(["raider", "brute", "outrider", "warlord", "rival", "shaman", "archer_crew", "swordsman", "knight", "pikeman"]):
        load(name, x=i * 1.3, z=0.0, pose="walk", frame=8)
        load(name, x=i * 1.3, z=1.6, pose="holding-right", frame=2)
    c.setup_render(res=1200, transparent=False)
    c.frame_camera(margin=0.75, yaw=25.0, pitch=18.0)
    c.render(os.path.join(OUTDIR, "chars.png"))


if MODE == "sheet":
    sheet()
elif MODE == "ages":
    age_icons()
elif MODE == "chars":
    chars()
elif MODE == "enemies":
    icons(only_enemies=True)
else:
    icons()
print("DONE", MODE)
