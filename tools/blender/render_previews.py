"""Renders exported game models: a QA contact sheet and/or transparent UI icons.

  blender --background --factory-startup --python tools/blender/render_previews.py -- <project-root> sheet|icons
"""
import json
import math
import os
import sys

import bpy

sys.path.insert(0, os.path.dirname(__file__))
import common as c  # noqa: E402
import kit  # noqa: E402

ROOT, MODE = sys.argv[sys.argv.index("--") + 1:][:2]
MODELS = os.path.join(ROOT, "app", "src", "main", "assets", "models")
ICONS = os.path.join(ROOT, "app", "src", "main", "res", "drawable-nodpi")
OUTDIR = os.path.join(ROOT, "tools", "blender", "out")
with open(os.path.join(MODELS, "models.json")) as f:
    META = json.load(f)


def load(name, x=0.0, y=0.0, z=0.0, rot=0.0, scale=1.0, pose=None, frame=6):
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=os.path.join(MODELS, name + ".glb"))
    new = [o for o in bpy.data.objects if o not in before]
    for r in [o for o in new if o.parent is None]:
        r.location = c.gl(x, y, z)
        r.rotation_euler = (0, 0, math.radians(rot))
        r.scale = (scale,) * 3
    if pose:
        for o in new:
            if o.type == 'ARMATURE':
                o.animation_data_create()
                o.animation_data.action = bpy.data.actions[pose]
                bpy.context.scene.frame_set(frame)
    return new


def tower(kind, level, x=0.0, z=0.0):
    objs = load("%s_%d" % (kind, level), x=x, z=z)
    head_y = META["%s_%d" % (kind, level)].get("headY", 0.0)
    if kind in ("frost", "brazier", "banner"):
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
    "wall": lambda: load("wall_block"),
    "house": lambda: load("house_1"),
    "lumber": lambda: load("lumber_1"),
    "quarry": lambda: load("quarry_1"),
    "barracks": lambda: load("barracks_1"),
    "unit_swordsman": lambda: load("swordsman", pose="idle", frame=4),
    "unit_bowman": lambda: load("archer_crew", pose="holding-both-shoot", frame=4),
    "unit_knight": lambda: load("knight", pose="idle", frame=4),
}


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


ABILITY_ICON_SET = {
    "ability_volley": falling_arrows,
    "ability_militia": lambda: load("swordsman", pose="attack-melee-right", frame=4),
    "ability_tar": tar_barrel,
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
    items = ENEMY_ICON_SET if only_enemies else {**ICON_SET, **ABILITY_ICON_SET, **ENEMY_ICON_SET}
    for key, fn in items.items():
        c.reset()
        objs = fn()
        # Little fill light: the icons sit on dark cards and need their shadows.
        c.setup_render(res=256, transparent=True, ambient=0.42, sun=2.7)
        if key == "ability_militia":
            c.frame_camera(box=((0.0, 0.0, 0.56), 0.86), margin=1.0, yaw=28.0, pitch=14.0)
        elif key.startswith("ability_"):
            c.frame_camera(objs, margin=0.86, yaw=12.0, pitch=24.0)
        elif key.startswith("unit_") or key.startswith("enemy_"):
            # Skinned meshes report loose bounds; characters are ~1 unit tall from the origin.
            c.frame_camera(box=((0.0, 0.0, 0.48), 1.02), margin=1.0, yaw=28.0, pitch=14.0)
        else:
            c.frame_camera(objs, margin=1.0 if key == "wall" else 0.9, yaw=35.0, pitch=28.0)
        fname = ("ic_%s.png" if key.startswith(("unit_", "enemy_", "ability_")) else "ic_build_%s.png") % key
        c.render(os.path.join(ICONS, fname))


def chars():
    c.reset()
    for i, name in enumerate(["raider", "brute", "outrider", "warlord", "rival", "shaman", "archer_crew", "swordsman", "knight"]):
        load(name, x=i * 1.3, z=0.0, pose="walk", frame=8)
        load(name, x=i * 1.3, z=1.6, pose="holding-right", frame=2)
    c.setup_render(res=1200, transparent=False)
    c.frame_camera(margin=0.75, yaw=25.0, pitch=18.0)
    c.render(os.path.join(OUTDIR, "chars.png"))


if MODE == "sheet":
    sheet()
elif MODE == "chars":
    chars()
elif MODE == "enemies":
    icons(only_enemies=True)
else:
    icons()
print("DONE", MODE)
