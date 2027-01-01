"""Builds the remaining prop (selection ring) from the Kenney CC0 packs.
Towers, the Keep, town buildings and realm landmarks come from stronghold.py, characters from figures.py.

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


# ------------------------------------------------------------------ props

def selection():
    place("td", "selection-a")


# ------------------------------------------------------------------ main

def main():
    build_static("selection", selection)
    with open(META_PATH, "w") as f:
        json.dump(meta, f, indent=1, sort_keys=True)
    print("META", META_PATH)


main()
