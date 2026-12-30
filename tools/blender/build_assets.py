"""Builds the remaining props (selection ring, realm landmarks) from the Kenney CC0 packs.
Towers, the Keep and town buildings come from stronghold.py, characters from figures.py.

  blender --background --factory-startup --python tools/blender/build_assets.py -- <project-root> [only-name ...]

Outputs:
  app/src/main/assets/models/<name>.glb   game models (static ones merged into a single mesh)
  app/src/main/assets/models/models.json  metadata (weapon mount heights, animations)

"""
import json
import os
import sys

import bpy

sys.path.insert(0, os.path.dirname(__file__))
import common as c  # noqa: E402

ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
ROOT = ARGS[0] if ARGS else os.getcwd()
ONLY = set(ARGS[1:])
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "models")
META_PATH = os.path.join(OUT, "models.json")

meta = {}
if os.path.exists(META_PATH):
    with open(META_PATH) as f:
        meta = json.load(f)


# ------------------------------------------------------------------ helpers

def place(pack, name, x=0.0, y=0.0, z=0.0, rot=0.0, scale=1.0):
    objs = c.imp(pack, name, at=(x, y, z), rot_y=rot, scale=scale)
    lo, hi = c.bounds(objs)
    return objs, hi.z - lo.z


def build_static(name, fn):
    if ONLY and name not in ONLY:
        return
    c.reset()
    info = fn() or {}
    obj = c.join_static(name)
    lo, hi = c.bounds()
    info["height"] = round(hi.z - lo.z, 3)
    meta[name] = {**meta.get(name, {}), **info}
    c.export_glb(os.path.join(OUT, name + ".glb"), animations=False)
    print("BUILT", name, info)


# ------------------------------------------------------------------ realm (3D world map) landmarks, ~1x1 footprint

def realm_camp():
    place("nature", "tent_detailedOpen", x=-0.2, z=-0.12, rot=20, scale=0.5)
    place("nature", "tent_smallClosed", x=0.28, z=-0.25, rot=-35, scale=0.45)
    place("nature", "tent_smallOpen", x=-0.3, z=0.3, rot=120, scale=0.4)
    place("nature", "campfire_logs", x=0.12, z=0.18, scale=0.55)
    place("nature", "log_stack", x=0.35, z=0.32, rot=70, scale=0.4)
    place("td", "weapon-ammo-arrow", x=0.0, z=0.38, rot=30, scale=0.5)


def realm_cache():
    place("town", "cart-high", x=-0.08, z=0.02, rot=30, scale=0.42)
    place("nature", "pot_large", x=0.3, z=-0.22, scale=0.55)
    place("nature", "pot_small", x=0.38, z=0.08, scale=0.55)
    place("nature", "log_stack", x=-0.32, z=-0.3, scale=0.38)


def realm_ruins():
    place("nature", "statue_columnDamaged", x=-0.28, z=-0.22, scale=0.55)
    place("nature", "statue_column", x=0.26, z=-0.28, scale=0.55)
    place("nature", "statue_columnDamaged", x=0.3, z=0.26, rot=90, scale=0.55)
    place("nature", "statue_block", x=-0.22, z=0.28, rot=30, scale=0.55)
    place("nature", "statue_obelisk", x=0.0, z=0.0, scale=0.5)
    place("castle", "rocks-small", x=0.05, z=0.4, scale=0.5)


# ------------------------------------------------------------------ props

def selection():
    place("td", "selection-a")


# ------------------------------------------------------------------ main

def main():
    build_static("selection", selection)
    build_static("realm_camp", realm_camp)
    build_static("realm_cache", realm_cache)
    build_static("realm_ruins", realm_ruins)
    with open(META_PATH, "w") as f:
        json.dump(meta, f, indent=1, sort_keys=True)
    print("META", META_PATH)


main()
