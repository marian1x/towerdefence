"""Original towers, Keep, walls and town buildings, modelled with kit.py. One tile = one unit.

  blender --background --factory-startup --python tools/blender/stronghold.py -- <project-root> [only-name ...] [--sheet out.png]

Writes app/src/main/assets/models/<name>.glb and updates models.json (headY = where the weapon or crew stands).
"""
import json
import math
import os
import random
import sys

import bpy

sys.path.insert(0, os.path.dirname(__file__))
import arsenal  # noqa: E402
import common as c  # noqa: E402
import era_cyberpunk  # noqa: E402
import era_gunpowder  # noqa: E402
import era_industrial  # noqa: E402
import era_modern  # noqa: E402
from kit import *  # noqa: E402,F403

ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
SHEET = None
if "--sheet" in ARGS:
    i = ARGS.index("--sheet")
    SHEET = ARGS[i + 1]
    del ARGS[i:i + 2]
ROOT = ARGS[0] if ARGS else os.getcwd()
ONLY = set(ARGS[1:])
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "models")
META = os.path.join(OUT, "models.json")


# ------------------------------------------------------------------ towers

def rim(k, r, y, h, level, n=8):
    """Parapet: a blue ring carrying chunky merlons; golden caps from level 3."""
    k.sector_ring(r - 0.075, r, y, y + h * 0.5, BLUE)
    k.merlons(r - 0.085, r + 0.012, y + h * 0.45, h * 0.62, n, STONE_L, cap=GOLD if level >= 3 else None, phase=22.5)


def planks(k, r, y, n=5):
    """Wooden deck: round floor with plank seams."""
    n += 3
    for i in range(n):
        x0, x1 = -r + 2 * r * i / n + 0.004, -r + 2 * r * (i + 1) / n - 0.004
        z0, z1 = (math.sqrt(max(r * r - x * x, 0.0004)) - 0.006 for x in (x0, x1))
        yy = y + k.rnd.uniform(0.001, 0.005)
        k.faces([(x0, yy, z0), (x1, yy, z1), (x1, yy, -z1), (x0, yy, -z0)], [[0, 1, 2, 3]], [lin(k.rnd.choice((WOOD_L, 0xB98A54, 0xC39058, 0xA67A48))) * k.rnd.uniform(0.85, 1.1)])
    k.lathe([(r, y - 0.028), (r, y - 0.001)], WOOD_D, n=24)


def archer(level):
    k = Kit(11 + level)
    y = (0.50, 0.66, 0.84)[level - 1]
    plinth(k)
    r0, r1 = 0.365, 0.315
    k.lathe([(r0, 0.05), (r1, y - 0.16)], STONE, n=24)
    k.bricks(r0 - 0.004, 0.12, y - 0.2, 7 + 4 * level, taper=r0 - r1)
    # Flared head: corbel, golden band, deck, parapet.
    k.lathe([(r1 + 0.012, y - 0.2), (r1 + 0.022, y - 0.16)], GOLD if level >= 2 else STONE_D, n=24, mat=GLOSS if level >= 2 else MATTE)
    k.lathe([(r1, y - 0.16), (0.41, y - 0.045), (0.42, y - 0.005)], STONE_L, n=24)
    for i in range(12):
        a = i * 30 + 15
        k.sector(r1 - 0.02, r1 + 0.05, a - 4, a + 4, y - 0.15, y - 0.07, STONE_D, steps=1, grow=0.03)
    planks(k, 0.36, y)
    rim(k, 0.425, y - 0.01, 0.15, level)
    # Long blue drapes between arrow slits.
    drop = (0.2, 0.28, 0.36)[level - 1]
    for a in (90, 210, 330) if level < 3 else (45, 135, 225, 315):
        with k.at(yaw=90 - a):
            k.cloth(0, y - 0.13, 0.335, 0.17, drop)
    for a in (30, 150, 270) if level < 3 else (90, 180, 0):
        with k.at(yaw=90 - a):
            k.box(-0.028, y - 0.36 if level > 1 else 0.17, r1 + 0.005, 0.028, y - 0.22 if level > 1 else 0.29, r1 + 0.035, DARK, bevel=0.01)
    if level >= 2:
        for i in range(4 if level == 2 else 6):
            with k.at(yaw=i * (90 if level == 2 else 60) + 30):
                k.box(-0.05, 0.05, 0.3, 0.05, 0.3 + 0.06 * level, 0.42, STONE_D, top=0.72, bevel=0.015)
    if level >= 3:
        with k.at(yaw=35):
            k.flag(0.0, y, y + 0.62, -0.37, w=0.3, h=0.18)
    return k, {"headY": y}


def ballista(level):
    k = Kit(31 + level)
    y = (0.44, 0.58, 0.74)[level - 1]
    k.slab(0.45, 0.14, 0, 0.09, STONE_D)
    k.slab(0.37, 0.09, 0.09, y - 0.1, SAND, top=0.93)
    # Stone corner piers with blue armour plates between them.
    for sx in (-1, 1):
        for sz in (-1, 1):
            with k.at(sx * 0.32, 0, sz * 0.32, yaw=45 * sx * sz):
                k.pier(-0.078, 0.06, -0.078, 0.078, y - 0.09, 0.078, STONE, size=0.11)
                k.box(-0.095, 0.05, -0.095, 0.095, 0.15, 0.095, STONE_L, bevel=0.02)
    for i in range(4):
        with k.at(yaw=i * 90):
            k.box(-0.18, 0.13, 0.33, 0.18, y - 0.13, 0.385, BLUE, top=0.94, bevel=0.018)
            k.box(-0.19, y - 0.16, 0.335, 0.19, y - 0.115, 0.4, GOLD if level >= 2 else BLUE_D, bevel=0.01, mat=GLOSS if level >= 2 else MATTE)
            for sx in (-1, 1):
                k.ball(0.017, GOLD, sx * 0.14, 0.175, 0.39, n=6)
            if level >= 2:
                k.hull([(px, 0.13 + (y - 0.29) / 2 + py, pz) for px, py in ((0, 0.07), (0.06, 0), (0, -0.07), (-0.06, 0)) for pz in (0.38, 0.4)], GOLD, mat=GLOSS)
    # Wide timber deck on beams.
    k.slab(0.44, 0.12, y - 0.1, y - 0.035, WOOD_D)
    k.slab(0.46, 0.12, y - 0.035, y, WOOD_D)
    for i in range(9):
        x0, x1 = -0.455 + 0.91 * i / 9 + 0.004, -0.455 + 0.91 * (i + 1) / 9 - 0.004
        z = 0.45 if max(abs(x0), abs(x1)) < 0.35 else 0.35
        k.faces([(x0, y + 0.003, z), (x1, y + 0.003, z), (x1, y + 0.003, -z), (x0, y + 0.003, -z)], [[0, 1, 2, 3]], [lin(k.rnd.choice((WOOD_L, 0xB98A54, 0xC39058, 0xA67A48))) * k.rnd.uniform(0.85, 1.1)])
    for sx in (-1, 1):
        for sz in (-1, 1):
            with k.at(sx * 0.35, y - 0.02, sz * 0.35, yaw=45):
                k.box(-0.07, 0, -0.07, 0.07, 0.13, 0.07, STONE_L, top=0.85, bevel=0.02)
                if level >= 3:
                    k.lathe([(0.055, 0.12), (0.045, 0.16), (0.0, 0.25)], GOLD, n=8, mat=GLOSS)
                elif level == 2:
                    k.ball(0.042, GOLD, 0, 0.155, 0, n=8)
    if level >= 3:
        for sx in (-1, 1):
            k.cloth(sx * 0.0, y - 0.1, 0.4 if sx > 0 else -0.43, 0.2, 0.34)
    return k, {"headY": y}


def catapult(level):
    k = Kit(51 + level)
    y = (0.30, 0.42, 0.56)[level - 1]
    n = 8
    ph = math.pi / 8
    k.lathe([(0.49, 0), (0.49, 0.06), (0.46, 0.085)], STONE_D, n=n, phase=ph)
    k.lathe([(0.45, 0.08), (0.42, y - 0.09)], STONE, n=n, phase=ph)
    for i in range(n):
        with k.at(yaw=i * 45):
            blue = i % 2 == 0
            if blue:
                k.box(-0.13, 0.09, 0.36, 0.13, y - 0.08, 0.415, BLUE, bevel=0.012, top=0.96)
            k.wall(-0.15, 0.09, 0.15, y - 0.08, 0.402, STONE, size=0.11)
            if blue and level >= 2:
                k.ball(0.03, GOLD, 0, (0.09 + y - 0.08) / 2, 0.415, n=8)
        with k.at(yaw=i * 45 + 22.5):
            k.box(-0.05, 0.04, 0.39, 0.05, y + 0.02, 0.475, WOOD, bevel=0.014, top=0.9)
            if level >= 3:
                k.box(-0.055, y - 0.03, 0.385, 0.055, y + 0.045, 0.48, GOLD, bevel=0.014, mat=GLOSS)
    k.lathe([(0.45, y - 0.09), (0.46, y - 0.035), (0.445, y)], WOOD_D, n=n, phase=ph)
    k.lathe([(0.41, y - 0.02), (0.41, y + 0.006)], WOOD_L, n=n, phase=ph)
    for i in range(1, 6):
        x = -0.38 + 0.76 * i / 6
        half = 0.39 if abs(x) < 0.17 else 0.39 - (abs(x) - 0.17)
        k.box(x - 0.005, y - 0.005, -half, x + 0.005, y + 0.009, half, WOOD_D, bevel=0.001)
    # Ammunition by the edge.
    for i, (a, r) in enumerate(((200, 0.33), (225, 0.34), (212, 0.3)) if level > 1 else ((200, 0.33), (225, 0.34))):
        k.rock(0.062, math.cos(math.radians(a)) * r, y + 0.045 + (0.07 if i == 2 else 0), math.sin(math.radians(a)) * r, color=0x767C88, seed=i + 2)
    if level >= 3:
        with k.at(yaw=-60):
            k.flag(0, y, y + 0.55, -0.4, w=0.26, h=0.16)
    return k, {"headY": y + 0.006}


def ballista_head():
    k = Kit(71)
    k.lathe([(0.19, 0), (0.19, 0.035), (0.15, 0.06)], IRON, n=16)
    k.lathe([(0.17, 0.03), (0.175, 0.05), (0.15, 0.055)], GOLD, n=16, mat=GLOSS)
    for sx in (-1, 1):
        k.box(sx * 0.115 - 0.028, 0.04, -0.12, sx * 0.115 + 0.028, 0.29, 0.12, BLUE, bevel=0.018, top=0.8)
        k.ball(0.034, GOLD, sx * 0.145, 0.21, 0.0, n=8)
    # Stock with a sliding groove.
    k.box(-0.065, 0.17, -0.42, 0.065, 0.27, 0.4, WOOD, bevel=0.018)
    k.box(-0.03, 0.262, -0.38, 0.03, 0.285, 0.4, WOOD_D, bevel=0.006)
    for z in (-0.3, 0.02, 0.33):
        k.box(-0.075, 0.16, z - 0.022, 0.075, 0.282, z + 0.022, GOLD, bevel=0.008, mat=GLOSS)
    k.box(-0.11, 0.18, -0.47, 0.11, 0.26, -0.41, IRON, bevel=0.012)
    for sx in (-1, 1):
        k.ball(0.028, GOLD, sx * 0.12, 0.22, -0.44, n=8)
    # Recurved bow: thick at the grip, golden tips.
    pts = [(0.05, 0.30), (0.17, 0.335), (0.3, 0.27), (0.41, 0.15), (0.47, 0.1)]
    for sx in (-1, 1):
        for i in range(len(pts) - 1):
            w = 0.082 - i * 0.014
            (x0, z0), (x1, z1) = pts[i], pts[i + 1]
            k.beam((sx * x0, 0.24, z0), (sx * x1, 0.24, z1), w, BLUE_L if i < 3 else GOLD, h=w * 1.25, mat=MATTE if i < 3 else GLOSS, bevel=0.014)
        k.beam((sx * 0.45, 0.255, 0.11), (0, 0.29, -0.24), 0.012, 0xF4EEDC, bevel=0.002)
    k.box(-0.1, 0.165, 0.26, 0.1, 0.32, 0.36, IRON, bevel=0.02)
    # The bolt: steel head, blue fletching.
    k.beam((0, 0.305, -0.24), (0, 0.305, 0.44), 0.034, WOOD_L)
    k.hull([(0, 0.305, 0.6), (0.055, 0.305, 0.43), (-0.055, 0.305, 0.43), (0, 0.345, 0.43), (0, 0.265, 0.43), (0, 0.305, 0.41)], 0xE4EAF2, mat=GLOSS)
    k.box(-0.05, 0.299, -0.25, 0.05, 0.311, -0.13, BLUE_L, bevel=0.003)
    k.box(-0.006, 0.305, -0.25, 0.006, 0.355, -0.13, BLUE_L, bevel=0.003)
    return k, {}


def catapult_head():
    k = Kit(72)
    for sx in (-1, 1):
        x = sx * 0.16
        k.box(x - 0.035, 0.0, -0.33, x + 0.035, 0.07, 0.33, WOOD_D, bevel=0.014)
        k.beam((x, 0.05, -0.17), (x, 0.36, 0.06), 0.055, WOOD, bevel=0.012)
        k.beam((x, 0.05, 0.25), (x, 0.36, 0.06), 0.055, WOOD, bevel=0.012)
        k.hull([(x + sx * 0.03 + d, y, z) for d in (0, sx * 0.018) for y, z in ((0.07, -0.13), (0.07, 0.22), (0.3, 0.09), (0.3, 0.03))], BLUE)
        with k.at(x + sx * 0.035, 0.36, 0.06, roll=90):
            k.lathe([(0.055, -0.03), (0.055, 0.03)], GOLD, n=10, mat=GLOSS)
    k.beam((-0.2, 0.36, 0.06), (0.2, 0.36, 0.06), 0.05, IRON)
    k.box(-0.19, 0.01, 0.27, 0.19, 0.085, 0.34, WOOD, bevel=0.014)
    k.box(-0.19, 0.01, -0.34, 0.19, 0.085, -0.27, WOOD, bevel=0.014)
    # Throwing arm resting on its spoon, heavy counterweight in front.
    k.beam((0, 0.47, 0.27), (0, 0.22, -0.35), 0.062, WOOD_L, bevel=0.014)
    for t in (0.25, 0.72):
        z = 0.27 - 0.62 * t
        k.box(-0.042, 0.47 - 0.25 * t - 0.045, z - 0.022, 0.042, 0.47 - 0.25 * t + 0.045, z + 0.022, IRON, bevel=0.008)
    k.box(-0.115, 0.3, 0.2, 0.115, 0.5, 0.37, BLUE, bevel=0.028)
    k.box(-0.122, 0.37, 0.193, 0.122, 0.42, 0.377, GOLD, bevel=0.01, mat=GLOSS)
    with k.at(0, 0.19, -0.38):
        k.lathe([(0.05, 0), (0.115, 0.045), (0.125, 0.09)], IRON, n=12)
    k.rock(0.098, 0, 0.315, -0.38, color=0x7E8490, squash=0.95, seed=4)
    return k, {}


def frost(level):
    k = Kit(81 + level)
    y = (0.42, 0.54, 0.66)[level - 1]
    plinth(k)
    k.lathe([(0.36, 0.05), (0.27, 0.2), (0.25, y - 0.12), (0.36, y - 0.02), (0.37, y + 0.02)], STONE, n=24)
    k.bricks(0.268, 0.2, y - 0.14, color=STONE, taper=0.014)
    k.lathe([(0.276, y - 0.17), (0.289, y - 0.13)], GOLD, n=24, mat=GLOSS)
    k.sector_ring(0.28, 0.385, y, y + 0.05, BLUE)
    # Claws holding the crystal.
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            k.beam((0, y - 0.03, 0.34), (0, y + 0.17, 0.33), 0.075, STONE_L, bevel=0.018)
            k.beam((0, y + 0.15, 0.335), (0, y + 0.3, 0.23), 0.058, GOLD if level >= 2 else BLUE_L, bevel=0.014, mat=GLOSS)

    def shard(x, z, yy, r, h, yaw=0.0, lean=0.0):
        with k.at(x, yy, z, yaw=yaw, pitch=lean):
            ring = lambda rr, yv, o: [(math.cos(i * TAU / 6 + o) * rr, yv, math.sin(i * TAU / 6 + o) * rr) for i in range(6)]
            k.hull([(0, 0, 0)] + ring(r, h * 0.42, 0) + ring(r * 0.72, h * 0.7, 0) + [(0, h, 0)], ICE, mat=FROST,
                   tint=lambda co, f: ICE_D if co.y < h * 0.3 else 0xE8FBFF if co.y > h * 0.9 else mix(ICE_D, ICE, 0.35 + 0.65 * max(0, f.normal.x * 0.6 + f.normal.z * 0.5)), grad=0)
    shard(0, 0, y + 0.02, 0.165 + 0.012 * level, 0.62 + 0.06 * level)
    for i in range(2 + level):
        a = i * 360 / (2 + level) + 20
        shard(math.sin(math.radians(a)) * 0.16, math.cos(math.radians(a)) * 0.16, y, 0.07, 0.3 + 0.03 * level, yaw=a, lean=24)
    for i in range(level + 2):
        a = i * 360 / (level + 2) + 60
        shard(math.sin(math.radians(a)) * 0.36, math.cos(math.radians(a)) * 0.36, 0.06, 0.05, 0.2, yaw=a, lean=18)
    return k, {"headY": y + 0.75}


def brazier(level):
    k = Kit(91 + level)
    y = (0.42, 0.52, 0.64)[level - 1]
    plinth(k)
    k.lathe([(0.35, 0.05), (0.24, 0.18), (0.21, y - 0.16), (0.27, y - 0.1)], STONE, n=20)
    k.bricks(0.238, 0.18, y - 0.17, color=STONE, taper=0.022)
    k.lathe([(0.24, y - 0.2), (0.258, y - 0.16)], GOLD, n=20, mat=GLOSS)
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            k.beam((0, 0.08, 0.38), (0, y - 0.02, 0.3), 0.085, BLUE, bevel=0.02)
            k.beam((0, y - 0.06, 0.29), (0, y + 0.13, 0.415), 0.062, GOLD, bevel=0.016, mat=GLOSS)
    k.lathe([(0.2, y - 0.12), (0.34, y - 0.02), (0.39, y + 0.09), (0.33, y + 0.09), (0.3, y + 0.05)], IRON, n=20,
            colors=[DARK, IRON, STONE_D, DARK])
    k.sector_ring(0.325, 0.4, y + 0.07, y + 0.115, GOLD, mat=GLOSS)
    for i in range(9):
        a = i * 2.4
        r = 0.08 + 0.022 * i
        k.rock(0.075, math.cos(a) * r, y + 0.085, math.sin(a) * r, color=0x3A2A28 if i % 3 else 0xE8501C, seed=i)
    size = 0.9 + 0.12 * level

    def flame(x, z, r, h, col, yaw):
        with k.at(x, y + 0.06, z, yaw=yaw):
            prof = [(0.0, 0.0), (r * 0.8, h * 0.1), (r, h * 0.25), (r * 0.62, h * 0.55), (r * 0.26, h * 0.8), (0.0, h)]
            tmpc = [mix(FIRE, 0xD83A10, 0.4), FIRE, mix(FIRE, col, 0.5), col, FIRE_L]
            k.lathe(prof, col, n=7, colors=tmpc, mat=GLOW, dense=9, grad=0)
    flame(0, 0, 0.17 * size, 0.56 * size, FIRE_L, 0)
    for i in range(4):
        a = i * TAU / 4 + 0.5
        flame(math.cos(a) * 0.17, math.sin(a) * 0.17, 0.095 * size, (0.3 + 0.05 * (i % 2)) * size, 0xFFA02E, i * 40)
    return k, {"headY": y + 0.3}


def repeater(level):
    k = Kit(101 + level)
    y = (0.40, 0.52, 0.66)[level - 1]
    n = 6
    k.lathe([(0.48, 0), (0.48, 0.06), (0.45, 0.085)], STONE_D, n=n)
    k.lathe([(0.41, 0.08), (0.34, y - 0.1)], STONE, n=n)
    for i in range(n):
        with k.at(yaw=i * 60):
            z = 0.36
            if i % 2 == 0:
                k.box(-0.14, 0.12, 0.27, 0.14, y - 0.11, z - 0.005, BLUE, bevel=0.012, top=0.88)
            else:
                k.pier(-0.13, 0.1, 0.24, 0.13, y - 0.11, z - 0.01, STONE_L)
            if i % 2 == 0:
                for dy in (0.0, 0.08):
                    if 0.17 + dy < y - 0.16:
                        k.box(-0.075, 0.17 + dy, z - 0.02, 0.075, 0.2 + dy, z + 0.008, GOLD if level >= 2 else BLUE_L, bevel=0.006, mat=GLOSS)
        with k.at(yaw=i * 60 + 30):
            k.beam((0, 0.05, 0.43), (0, y - 0.04, 0.37), 0.085, IRON if level < 3 else GOLD, bevel=0.018, mat=GLOSS)
    k.lathe([(0.37, y - 0.12), (0.45, y - 0.045), (0.45, y - 0.01), (0.42, y)], BLUE_D, n=n, colors=[STONE_D, BLUE, BLUE_L])
    k.lathe([(0.36, y - 0.02), (0.36, y + 0.008), (0.33, y + 0.014)], IRON, n=18)
    for i in range(n):
        with k.at(yaw=i * 60 + 30):
            k.ball(0.028 + 0.004 * level, GOLD, 0, y + 0.01, 0.4, n=8)
    # Ammunition crates.
    with k.at(-0.29, y, -0.2, yaw=35):
        k.box(-0.07, 0, -0.05, 0.07, 0.08, 0.05, WOOD, bevel=0.01)
        k.box(-0.075, 0.03, -0.055, 0.075, 0.05, 0.055, IRON, bevel=0.004)
    return k, {"headY": y + 0.014}


def repeater_head():
    k = Kit(121)
    k.lathe([(0.17, 0), (0.17, 0.04), (0.12, 0.07)], IRON, n=16)
    for sx in (-1, 1):
        k.box(sx * 0.13 - 0.025, 0.04, -0.1, sx * 0.13 + 0.025, 0.3, 0.1, BLUE, bevel=0.018, top=0.85)
        k.ball(0.032, GOLD, sx * 0.158, 0.23, 0, n=8)
    k.box(-0.1, 0.15, -0.26, 0.1, 0.33, 0.12, BLUE_L, bevel=0.035)
    k.box(-0.105, 0.21, -0.2, 0.105, 0.25, -0.15, GOLD, bevel=0.008, mat=GLOSS)
    # Slanted magazine and a drum of six barrels.
    k.box(-0.05, 0.3, -0.17, 0.05, 0.48, -0.03, WOOD, bevel=0.016)
    k.box(-0.056, 0.45, -0.176, 0.056, 0.485, -0.024, GOLD, bevel=0.008, mat=GLOSS)
    for i in range(6):
        a = i * TAU / 6 + 0.3
        x, yy = math.cos(a) * 0.062, 0.24 + math.sin(a) * 0.062
        k.beam((x, yy, 0.1), (x, yy, 0.45), 0.044, 0x8C97A8, bevel=0.012, mat=GLOSS)
        k.beam((x, yy, 0.445), (x, yy, 0.47), 0.026, DARK, bevel=0.004)
    for z in (0.17, 0.4):
        with k.at(0, 0.24, z, pitch=90):
            k.lathe([(0.102, -0.022), (0.102, 0.022)], GOLD, n=14, mat=GLOSS)
    return k, {}


def banner(level):
    k = Kit(131 + level)
    plinth(k, 0.43)
    k.lathe([(0.33, 0.05), (0.3, 0.16), (0.24, 0.2)], STONE, n=8, phase=math.pi / 8)
    k.lathe([(0.2, 0.18), (0.17, 0.3), (0.2, 0.34)], STONE_L, n=8, phase=math.pi / 8)
    k.lathe([(0.205, 0.33), (0.205, 0.365)], GOLD, n=8, mat=GLOSS, phase=math.pi / 8)
    top = 1.35 + 0.12 * level
    k.lathe([(0.042, 0.3), (0.032, top)], WOOD, n=10)
    k.beam((-0.36, top - 0.08, 0.0), (0.36, top - 0.08, 0.0), 0.045, WOOD_D)
    for sx in (-1, 1):
        k.ball(0.036, GOLD, sx * 0.37, top - 0.08, 0, n=8)
    # War standard with a golden crown emblem.
    k.cloth(0, top - 0.1, 0.02, 0.58, 0.82, emblem=False)
    yy = top - 0.44
    k.hull([(sx * 0.13, yy, z) for sx in (-1, 1) for z in (0.03, 0.042)] + [(sx * 0.13, yy - 0.05, z) for sx in (-1, 1) for z in (0.03, 0.042)], GOLD, mat=GLOSS)
    for x, h in ((-0.12, 0.11), (0, 0.15), (0.12, 0.11)):
        k.hull([(x * 0.85 + d, yy - 0.01, z) for d in (-0.05, 0.05) for z in (0.03, 0.042)] + [(x, yy + h, z) for z in (0.03, 0.042)], GOLD, mat=GLOSS)
    k.lathe([(0.0, top - 0.02), (0.05, top + 0.05), (0.0, top + 0.17)], GOLD, n=8, mat=GLOSS)
    if level >= 2:
        for a in (45, 135, 225, 315):
            with k.at(yaw=a):
                k.box(-0.055, 0.05, 0.31, 0.055, 0.3, 0.4, STONE, top=0.8, bevel=0.018)
                k.ball(0.045, GOLD, 0, 0.33, 0.35, n=8)
    if level >= 3:
        for sx in (-1, 1):
            with k.at(sx * 0.3, 0, -0.12):
                k.lathe([(0.018, 0.05), (0.014, 0.95)], WOOD_D, n=6)
                k.cloth(0, 0.93, 0.01, 0.2, 0.4, color=BLUE_L)
    return k, {}


# ------------------------------------------------------------------ fortress

def keep():
    """The player's fortress on a 2x2 tile footprint."""
    k = Kit(7)
    k.slab(1.0, 0.24, 0, 0.1, STONE_D, bevel=0.03)
    k.slab(0.95, 0.22, 0.1, 0.17, STONE, bevel=0.02)
    for i in range(3):
        k.box(-0.26 - 0.03 * i, 0, 0.9 + 0.045 * i, 0.26 + 0.03 * i, 0.17 - 0.05 * i, 1.0 + 0.045 * i, STONE_L, bevel=0.015)
    y0 = 0.16
    # Curtain walls with a walkway, merlons and blue hangings.
    for i in range(4):
        with k.at(yaw=i * 90):
            k.box(-0.6, y0, 0.6, 0.6, 0.62, 0.78, SAND, bevel=0.02)
            k.box(-0.6, 0.56, 0.585, 0.6, 0.62, 0.805, STONE_L, bevel=0.012)
            k.paving(-0.5, 0.59, 0.5, 0.715, 0.62, STONE)
            for j in range(5):
                x = -0.4 + j * 0.2
                k.battlement(x - 0.06, x + 0.06, 0.61, 0.72, 0.8, 0.13, SAND_L)
            k.wall(-0.58, y0 + 0.01, 0.58, 0.555, 0.78, SAND, size=0.17, row=0.1, holes=[(-0.34, 0, 0.34, 1)] if i == 0 else [])
            if i:
                k.cloth(-0.22, 0.55, 0.8, 0.16, 0.3)
                k.cloth(0.22, 0.55, 0.8, 0.16, 0.3)
    # Corner towers under blue witch hats.
    for sx in (-1, 1):
        for sz in (-1, 1):
            with k.at(sx * 0.7, 0, sz * 0.7):
                h = 0.98
                k.lathe([(0.27, 0.08), (0.25, 0.24), (0.215, 0.3), (0.2, h - 0.14)], SAND, n=20, colors=[STONE_D, STONE_L, SAND])
                k.bricks(0.212, 0.34, h - 0.2, 7, color=SAND, taper=0.01, size=0.15)
                k.lathe([(0.2, h - 0.16), (0.255, h - 0.06), (0.26, h + 0.03)], STONE_L, n=20, colors=[STONE_D, STONE_L])
                k.lathe([(0.212, h - 0.2), (0.222, h - 0.165)], GOLD, n=20, mat=GLOSS)
                k.cone_roof(0.3, h + 0.02, 0.5, BLUE, rows=5, n=20)
                for a in (45, 135) if sz > 0 else (225, 315):
                    with k.at(yaw=90 - a):
                        k.window(0, 0.55, 0.226, 0.05, 0.11, frame=STONE_D)
    # Gatehouse.
    for sx in (-1, 1):
        k.pier(sx * 0.25 - 0.085, y0, 0.66, sx * 0.25 + 0.085, 0.82, 0.915, STONE_L)
        k.box(sx * 0.25 - 0.105, 0.8, 0.645, sx * 0.25 + 0.105, 0.86, 0.935, BLUE, bevel=0.018)
        for z in (0.68, 0.84):
            k.battlement(sx * 0.25 - 0.1, sx * 0.25 - 0.035, 0.85, z, z + 0.07, 0.085, STONE_L)
            k.battlement(sx * 0.25 + 0.035, sx * 0.25 + 0.1, 0.85, z, z + 0.07, 0.085, STONE_L)
        k.ball(0.036, GOLD, sx * 0.25, 0.9, 0.79, n=10)
    k.box(-0.2, 0.55, 0.66, 0.2, 0.74, 0.86, SAND_L, bevel=0.02)
    k.box(-0.21, 0.72, 0.65, 0.21, 0.76, 0.875, GOLD, bevel=0.012, mat=GLOSS)
    k.door(0.28, 0.38, 0.86, y=y0, frame=STONE_D)
    # The great tower.
    k.slab(0.44, 0.12, y0, 0.3, STONE_L, bevel=0.03)
    k.slab(0.39, 0.1, 0.28, 1.2, SAND, top=0.93, bevel=0.01)
    for sx in (-1, 1):
        for sz in (-1, 1):
            with k.at(sx * 0.3, 0, sz * 0.3, yaw=45):
                k.pier(-0.07, 0.28, -0.07, 0.07, 1.2, 0.07, STONE_L, row=0.13, size=0.15)
    k.slab(0.40, 0.11, 1.16, 1.22, GOLD, bevel=0.012, mat=GLOSS)
    k.slab(0.46, 0.13, 1.22, 1.34, STONE_L, bevel=0.02)
    for i in range(4):
        with k.at(yaw=i * 90, pitch=0):
            k.wall(-0.22, 0.66, 0.22, 1.15, 0.383, SAND, size=0.14, row=0.08, holes=[(-0.19, 0.9, -0.07, 1.08), (0.07, 0.9, 0.19, 1.08)])
            k.wall(-0.22, 0.31, 0.22, 0.66, 0.388, SAND, size=0.14, row=0.08)
        with k.at(yaw=i * 90):
            for x in (-0.24, 0, 0.24):
                k.battlement(x - 0.07, x + 0.07, 1.33, 0.385, 0.46, 0.135, STONE_L)
            k.window(-0.13, 0.92, 0.386, 0.07, 0.13, frame=STONE_D)
            k.window(0.13, 0.92, 0.386, 0.07, 0.13, frame=STONE_D)
        with k.at(yaw=i * 90 + 45):
            k.battlement(-0.06, 0.06, 1.33, 0.45, 0.53, 0.15, STONE_L, cap=GOLD)
    k.cloth(0, 0.87, 0.405, 0.26, 0.42)
    # Crowning drum and high blue spire.
    k.lathe([(0.27, 1.32), (0.25, 1.62)], SAND, n=20)
    k.bricks(0.268, 1.33, 1.58, color=SAND, taper=0.018)
    k.lathe([(0.285, 1.58), (0.3, 1.64)], GOLD, n=8, mat=GLOSS, phase=math.pi / 8)
    for i in range(4):
        with k.at(yaw=i * 90):
            k.window(0, 1.42, 0.272, 0.075, 0.12, frame=STONE_D)
    k.cone_roof(0.36, 1.64, 0.72, BLUE, rows=6, n=8, finial=True)
    k.flag(0, 2.3, 2.68, 0, w=0.34, h=0.2)
    return k, {}


def rival_castle():
    """The same fortress in the rival realm's crimson and dark stone."""
    g = globals()
    old = {n: g[n] for n in ("BLUE", "BLUE_D", "BLUE_L", "SAND", "SAND_D", "SAND_L", "STONE_L")}
    g.update(BLUE=0xB8322A, BLUE_D=0x7E201E, BLUE_L=0xDC5A44, SAND=0x7C7480, SAND_D=0x5A5462, SAND_L=0x9A92A0, STONE_L=0xA8A4B0)
    try:
        return keep()
    finally:
        g.update(old)


def arrow():
    k = Kit(21)
    k.beam((0, 0, -0.2), (0, 0, 0.2), 0.022, WOOD_L, bevel=0.004)
    k.hull([(0.034, 0, 0.17), (-0.034, 0, 0.17), (0, 0.03, 0.17), (0, -0.03, 0.17), (0, 0, 0.29), (0, 0, 0.155)], 0xE4EAF2, mat=GLOSS)
    k.box(-0.04, -0.005, -0.22, 0.04, 0.005, -0.11, BLUE_L, bevel=0.002)
    k.box(-0.005, -0.04, -0.22, 0.005, 0.04, -0.11, BLUE_L, bevel=0.002)
    return k, {}


def boulder():
    k = Kit(22)
    with k.at(0, 0, 0):
        rnd = random.Random(3)
        pts = []
        for i in range(16):
            u = 1 - 2 * (i + 0.5) / 16
            a = i * 2.39996 + rnd.random() * 0.6
            q = math.sqrt(1 - u * u)
            r = 0.125 * (0.86 + rnd.random() * 0.24)
            pts.append((math.cos(a) * q * r, u * r, math.sin(a) * q * r))
        k.hull(pts, 0x7E8490, grad=0.15)
    return k, {}


def wall_block():
    k = Kit(9)
    k.box(-0.5, 0, -0.42, 0.5, 0.08, 0.42, STONE_D, bevel=0.02)
    k.box(-0.49, 0.06, -0.36, 0.49, 0.44, 0.36, STONE, bevel=0.02)
    k.box(-0.5, 0.41, -0.4, 0.5, 0.48, 0.4, STONE_L, bevel=0.02)
    for side in (0, 180):
        with k.at(yaw=side):
            k.wall(-0.49, 0.08, 0.49, 0.41, 0.36, STONE, size=0.17, row=0.082)
    for x in (-0.33, 0, 0.33):
        for sz in (-1, 1):
            k.battlement(x - 0.1, x + 0.1, 0.47, sz * 0.32 - 0.07, sz * 0.32 + 0.07, 0.15, STONE_L)
    k.paving(-0.5, -0.24, 0.5, 0.24, 0.481, STONE)
    return k, {}


# ------------------------------------------------------------------ town

OAK = 0x6B4527


def timber(k, w, d, y0, y1, posts=4):
    """Half-timbering on all four walls: uneven posts, rails and braces."""
    for i in range(4):
        with k.at(yaw=i * 90):
            a, z = (w / 2, d / 2) if i % 2 == 0 else (d / 2, w / 2)
            j = lambda: k.rnd.uniform(-0.006, 0.006)
            k.beam((-a - 0.016, y0 + 0.018, z + 0.002), (a + 0.016, y0 + 0.018 + j(), z + 0.002), 0.042, OAK, h=0.046, bevel=0.007)
            k.beam((-a - 0.014, y1 - 0.016, z + 0.002), (a + 0.014, y1 - 0.016 + j(), z + 0.002), 0.038, OAK, h=0.04, bevel=0.007)
            xs = [-a + 0.018 + (2 * a - 0.036) * p / (posts - 1) for p in range(posts)]
            for x in xs:
                k.beam((x + j(), y0 + 0.03, z), (x + j(), y1 - 0.03, z), 0.034, OAK, bevel=0.004, jitter=0.1)
            for x0, x1 in ((xs[0], xs[1]), (xs[-1], xs[-2])):
                s = 1 if x1 > x0 else -1
                k.beam((x0 + s * 0.02, y0 + 0.045, z - 0.002), (x1 - s * 0.018, y1 - 0.045, z - 0.002), 0.026, OAK, bevel=0.004, jitter=0.1)


def house(level):
    k = Kit(141 + level)
    w, d = (0.54, 0.54) if level == 1 else (0.56, 0.58)
    h1 = 0.30
    door_x, win_x = -0.11, 0.14
    k.box(-w / 2 - 0.02, 0, -d / 2 - 0.02, w / 2 + 0.02, 0.03, d / 2 + 0.02, STONE_D, bevel=0.01)
    k.box(-w / 2, 0.02, -d / 2, w / 2, h1, d / 2, 0x7E786C, bevel=0.005)
    grey = 0x9F998C
    for i in range(4):
        with k.at(yaw=i * 90):
            a, z = (w / 2, d / 2) if i % 2 == 0 else (d / 2, w / 2)
            front = i == 0
            holes = [(door_x - 0.11, 0, door_x + 0.11, 0.28), (win_x - 0.075, 0.10, win_x + 0.075, 0.245)] if front else [(-0.075, 0.10, 0.075, 0.245)] if i != 2 else []
            k.wall(-a + 0.05, 0.02, a - 0.05, h1, z, grey, size=0.1, row=0.056, holes=holes)
            if front:
                k.window(win_x, 0.12, z, 0.1, 0.1, frame=OAK)
                k.door(0.15, 0.235, z, y=0.025, x=door_x, frame=0xB2AA98, color=0x8A5630)
            elif i != 2:
                k.window(0, 0.12, z, 0.1, 0.1, frame=OAK)
    # Dressed corner stones.
    for sx in (-1, 1):
        for sz in (-1, 1):
            for r in range(4):
                a, b = (0.075, 0.05) if r % 2 else (0.05, 0.075)
                y0 = 0.02 + (h1 - 0.02) * r / 4
                xs, zs = sorted((sx * (w / 2 + 0.016), sx * (w / 2 - a))), sorted((sz * (d / 2 + 0.016), sz * (d / 2 - b)))
                k.box(xs[0], y0 + 0.002, zs[0], xs[1], y0 + (h1 - 0.02) / 4 - 0.002, zs[1], k.stone(0xB2AA98), bevel=0.01)
    top = h1
    W, D = w, d
    if level > 1:
        j = 0.028
        W, D = w + 2 * j, d + 2 * j
        top = h1 + (0.27 if level == 2 else 0.29)
        k.box(-W / 2, h1, -D / 2, W / 2, top, D / 2, PLASTER, bevel=0.004)
        timber(k, W, D, h1, top)
        for i in range(4):
            with k.at(yaw=i * 90):
                z = (D if i % 2 == 0 else W) / 2
                for x in (-0.2, -0.07, 0.07, 0.2):
                    k.box(x - 0.014, h1 - 0.03, z - 0.05, x + 0.014, h1 + 0.002, z + 0.012, WOOD_D, bevel=0.004)
                k.window(0, h1 + 0.095, z + 0.004, 0.105, 0.11, frame=OAK)
                if i != 2:
                    k.shutters(0, h1 + 0.095, z + 0.006, 0.105, 0.11, BLUE)
                if i == 0 or (level == 3 and i != 2):
                    k.flowers(0, h1 + 0.076, z + 0.02, 0.13)
    rise = 0.34 if level > 1 else 0.3
    k.gable(W + 0.01, D, top - 0.005, rise, TERRA if level > 1 else STRAW, over=0.075)
    # Timber in the gable ends.
    for yaw in (0, 180):
        with k.at(yaw=yaw):
            z = D / 2 + 0.004
            k.beam((0, top, z), (0, top + rise - 0.05, z), 0.032, OAK, bevel=0.006)
            for sx in (-1, 1):
                k.beam((sx * W * 0.3, top + 0.01, z - 0.002), (sx * 0.015, top + rise * 0.62, z - 0.002), 0.025, OAK, bevel=0.004)
            if level == 1:
                k.beam((-W / 2, top + 0.005, z), (W / 2, top + 0.005, z), 0.036, OAK, bevel=0.006)
    # Field stone chimney with clay pots.
    with k.at(0.15, top + 0.06, -0.13):
        h = rise + 0.06
        k.box(-0.05, 0, -0.05, 0.05, h, 0.05, 0x7E786C, bevel=0.004)
        for i in range(4):
            with k.at(yaw=i * 90):
                k.wall(-0.05, 0, 0.05, h, 0.05, 0x9A8C78, size=0.055, row=0.055, out=0.009)
        k.box(-0.068, h - 0.004, -0.068, 0.068, h + 0.022, 0.068, 0x8D867A, bevel=0.008)
        for x in (-0.024, 0.024):
            k.lathe([(0.02, h + 0.02), (0.016, h + 0.065), (0.02, h + 0.07), (0.012, h + 0.07), (0.011, h + 0.045), (0.0, h + 0.045)], 0xB4583A if level > 1 else 0x8D867A, n=8, dense=9) if abs(x) else None
    # Doorstep, lantern, bench, barrels, firewood, ivy.
    k.box(door_x - 0.1, 0, d / 2, door_x + 0.1, 0.024, d / 2 + 0.085, 0x9B958A, bevel=0.01)
    lx = door_x + 0.125
    k.beam((lx, 0.24, d / 2), (lx, 0.24, d / 2 + 0.055), 0.01, DARK)
    k.box(lx - 0.014, 0.19, d / 2 + 0.036, lx + 0.014, 0.226, d / 2 + 0.064, 0xFFD27A, bevel=0.004, mat=GLOW)
    k.hull([(lx + x, 0.226, d / 2 + 0.05 + z) for x in (-0.02, 0.02) for z in (-0.02, 0.02)] + [(lx, 0.245, d / 2 + 0.05)], DARK)
    for x, z, s in ((-0.345, 0.2, 1.0), (-0.35, 0.085, 0.85))[:1 if level == 1 else 2]:
        with k.at(x, 0, z, s=s):
            k.lathe([(0.046, 0), (0.06, 0.05), (0.06, 0.075), (0.046, 0.125), (0.038, 0.118), (0.0, 0.118)], 0x80532F, n=10, dense=9)
            for y in (0.022, 0.1):
                k.lathe([(0.0565, y - 0.006), (0.0585, y + 0.006)], 0x44464E, n=10)
    if level >= 2:
        k.box(0.04, 0.062, d / 2 + 0.03, 0.26, 0.078, d / 2 + 0.085, 0x8A5C36, bevel=0.005)
        for x in (0.06, 0.24):
            k.box(x - 0.012, 0, d / 2 + 0.035, x + 0.012, 0.064, d / 2 + 0.08, 0x6A4428, bevel=0.004)
        for i in range(3 if level == 3 else 2):
            for q in range(4 - i):
                with k.at(w / 2 + 0.075, 0.026 + i * 0.043, -0.13 + q * 0.05 + i * 0.025, roll=90):
                    k.lathe([(0.0, -0.058), (0.022, -0.058), (0.024, -0.05)], 0xD8B07C, n=7, dense=9, colors=[0xD8B07C, 0x6E4A2C])
                    k.lathe([(0.024, -0.05), (0.024, 0.05)], 0x6E4A2C, n=7, jitter=0.15)
                    k.lathe([(0.024, 0.05), (0.022, 0.058), (0.0, 0.058)], 0xD8B07C, n=7, dense=9, colors=[0x6E4A2C, 0xD8B07C])
        with k.at(yaw=-90):
            k.ivy(0.17, 0.02, h1 - 0.04 if level == 2 else top - 0.1, w / 2 + 0.014, 0.05, -0.04)
        k.ivy(-w / 2 + 0.03, 0.02, h1 - 0.03, d / 2 + 0.016, 0.02, -0.01)
    k.tufts(w / 2 + 0.035, d / 2 + 0.035)
    return k, {}


def lumber(level):
    k = Kit(151 + level)
    # Open saw shed.
    with k.at(-0.13, 0, -0.08):
        k.box(-0.3, 0, -0.3, 0.3, 0.035, 0.3, WOOD_L, bevel=0.008)
        for x in (-0.25, 0.25):
            for z in (-0.25, 0.25):
                k.box(x - 0.03, 0.02, z - 0.03, x + 0.03, 0.42, z + 0.03, WOOD_D, bevel=0.01)
        k.box(-0.27, 0.03, -0.27, 0.27, 0.36, -0.235, WOOD, bevel=0.008)
        for i in range(1, 5):
            k.box(-0.27, 0.03 + i * 0.066, -0.24, 0.27, 0.036 + i * 0.066, -0.228, WOOD_D, bevel=0.001)
        k.gable(0.6, 0.6, 0.41, 0.25, 0x4E9A5A if level < 3 else BLUE, gable_color=WOOD_L)
        # Bench with a log under the blade.
        k.box(-0.18, 0.12, -0.12, 0.18, 0.16, 0.2, WOOD_L, bevel=0.01)
        for x in (-0.14, 0.14):
            k.box(x - 0.02, 0.03, 0.12, x + 0.02, 0.13, 0.16, WOOD_D, bevel=0.005)
        with k.at(0.06, 0.18, 0.05, roll=90):
            k.lathe([(0.1, -0.008), (0.1, 0.008)], 0xDCE4EE, n=16, mat=GLOSS)

    def log(x, y, z, r=0.062, l=0.44, yaw=0.0):
        with k.at(x, y, z, yaw=yaw, pitch=90):
            k.lathe([(r, -l / 2), (r, l / 2)], WOOD, n=10)
            k.lathe([(r * 0.8, -l / 2 - 0.004), (r * 0.8, l / 2 + 0.004)], 0xEBC58C, n=10)
    rows = {1: ((0.29, 0.06), (0.42, 0.06), (0.355, 0.165)), 2: ((0.27, 0.06), (0.4, 0.06), (0.335, 0.165)), 3: ((0.26, 0.06), (0.39, 0.06), (0.325, 0.165), (0.325, 0.27))}[level]
    for x, y in rows:
        log(x, y, -0.15)
    with k.at(0.3, 0, 0.27):
        k.lathe([(0.105, 0), (0.09, 0.05), (0.085, 0.12)], WOOD, n=10)
        k.lathe([(0.075, 0.11), (0.075, 0.125)], 0xEBC58C, n=10)
        k.beam((0.0, 0.12, 0.0), (0.13, 0.33, 0.02), 0.024, WOOD_L)
        k.hull([(x, y, z) for x, y in ((-0.03, 0.1), (0.045, 0.1), (0.035, 0.18), (-0.02, 0.2)) for z in (-0.012, 0.012)], 0xDCE4EE, mat=GLOSS)
    if level >= 2:
        with k.at(-0.25, 0, 0.36, yaw=90):
            log(0, 0.05, 0, 0.05, 0.36)
            log(0.11, 0.05, 0.02, 0.05, 0.3)
    if level >= 3:
        k.flag(-0.13, 0.62, 0.95, -0.08, w=0.2, h=0.13)
    return k, {}


def quarry(level):
    k = Kit(161 + level)
    for i, (x, z, r) in enumerate(((-0.2, -0.2, 0.25), (0.12, -0.28, 0.2), (-0.36, 0.05, 0.14), (0.33, -0.12, 0.12))):
        k.rock(r * (1 + 0.06 * level), x, r * 0.6, z, color=ROCK_L if i % 2 else ROCK, seed=i + 3, squash=1.0)
    # Gold-veined cut blocks.
    for i, (x, y, z) in enumerate(((0.12, 0, 0.22), (0.3, 0, 0.18), (0.2, 0.13, 0.2))[:level + 1]):
        with k.at(x, y, z, yaw=i * 25 - 10):
            k.box(-0.075, 0, -0.065, 0.075, 0.13, 0.065, STONE_L, bevel=0.018)
    # Cart on rails.
    with k.at(-0.2, 0, 0.28, yaw=80):
        for sx in (-1, 1):
            k.box(sx * 0.07 - 0.01, 0, -0.26, sx * 0.07 + 0.01, 0.02, 0.26, IRON, bevel=0.003)
        for z in (-0.2, -0.07, 0.07, 0.2):
            k.box(-0.11, 0, z - 0.018, 0.11, 0.012, z + 0.018, WOOD_D, bevel=0.003)
        k.box(-0.085, 0.05, -0.12, 0.085, 0.17, 0.12, WOOD, bevel=0.012, top=1.12)
        k.box(-0.1, 0.145, -0.135, 0.1, 0.175, 0.135, IRON, bevel=0.008)
        for sx in (-1, 1):
            for z in (-0.07, 0.07):
                with k.at(sx * 0.085, 0.05, z, roll=90):
                    k.lathe([(0.042, -0.012), (0.042, 0.012)], DARK, n=10)
        for i in range(4):
            k.rock(0.055, (i % 2 - 0.5) * 0.08, 0.185, (i // 2 - 0.5) * 0.11, color=ROCK_L, seed=i)
    if level >= 2:
        # Lifting crane.
        with k.at(0.36, 0, -0.3, yaw=-40):
            k.box(-0.035, 0, -0.035, 0.035, 0.75, 0.035, WOOD_D, bevel=0.01)
            k.beam((0, 0.72, -0.12), (0, 0.72, 0.42), 0.05, WOOD)
            k.beam((0, 0.45, 0), (0, 0.7, 0.22), 0.035, WOOD_L)
            k.beam((0, 0.71, 0.38), (0, 0.42, 0.38), 0.012, 0xF4EEDC, bevel=0.002)
            k.box(-0.06, 0.3, 0.32, 0.06, 0.42, 0.44, STONE_L, bevel=0.016)
            if level >= 3:
                k.flag(0, 0.74, 1.02, 0, w=0.2, h=0.13)
    return k, {}


def barracks(level):
    k = Kit(171 + level)
    w, d = 0.7, 0.66
    k.box(-w / 2 - 0.05, 0, -d / 2 - 0.05, w / 2 + 0.05, 0.08, d / 2 + 0.05, STONE_D, bevel=0.018)
    h = (0.42, 0.62, 0.68)[level - 1]
    k.box(-w / 2, 0.07, -d / 2, w / 2, h, d / 2, SAND, bevel=0.015)
    for i in range(4):
        with k.at(yaw=i * 90):
            a, z = (w / 2, d / 2) if i % 2 == 0 else (d / 2, w / 2)
            holes = [(-0.14, 0, 0.14, 0.4)] if i == 0 else [] if i == 2 else [(-0.2, 0.18, -0.08, 0.35), (0.08, 0.18, 0.2, 0.35)]
            k.wall(-a + 0.055, 0.08, a - 0.055, h - 0.02, z, SAND, holes=holes)
    for sx in (-1, 1):
        for sz in (-1, 1):
            k.pier(sx * w / 2 - 0.055, 0.05, sz * d / 2 - 0.055, sx * w / 2 + 0.03, h - 0.045, sz * d / 2 + 0.03, STONE_L, size=0.09)
    k.gable(w, d, h - 0.01, 0.34, BLUE, over=0.08, gable_color=SAND_L)
    k.door(0.22, 0.3, d / 2 + 0.01, y=0.07, frame=STONE_L)
    for sx in (-1, 1):
        k.cloth(sx * 0.235, h - 0.04, d / 2 + 0.015, 0.13, min(0.3, h - 0.16))
        with k.at(yaw=sx * 90):
            for x in (-0.14, 0.14):
                k.window(x, 0.2, w / 2, 0.09, 0.12, frame=STONE_D)
    # Crossed swords over a shield on the gable.
    zz = d / 2 + 0.005
    k.hull([(x, h + 0.13 + y, z) for x, y in ((-0.06, 0.06), (0.06, 0.06), (0.06, -0.01), (0, -0.08), (-0.06, -0.01)) for z in (zz, zz + 0.025)], GOLD, mat=GLOSS)
    if level >= 2:
        with k.at(0.3, 0, d / 2 + 0.11):
            k.beam((-0.12, 0.16, 0), (0.12, 0.16, 0), 0.026, WOOD_D)
            for x in (-0.11, 0.11):
                k.box(x - 0.015, 0, -0.015, x + 0.015, 0.18, 0.015, WOOD_D, bevel=0.004)
            for i in range(3):
                k.beam((-0.07 + i * 0.07, 0.01, 0.05), (-0.07 + i * 0.07, 0.3, -0.01), 0.018, 0xDCE4EE, mat=GLOSS)
    if level >= 3:
        for sx in (-1, 1):
            with k.at(sx * w / 2, h, -d / 2):
                k.lathe([(0.1, 0), (0.09, 0.2)], STONE_L, n=12)
                k.cone_roof(0.14, 0.2, 0.24, BLUE, rows=3, n=12)
        k.flag(0, h + 0.32, h + 0.7, 0.1, w=0.28, h=0.17)
    return k, {}


# ------------------------------------------------------------------ landmarks of the world map

def realm_camp():
    """A goblin camp: hide tents on crossed poles, a stake fence, a totem and a fire."""
    k = Kit(301)
    hide, hide_d = 0x9A7448, 0x6E4E30

    def tent(x, z, yaw, s, tone):
        with k.at(x, 0, z, yaw=yaw, s=s):
            n = 9
            r, h = 0.25, 0.36
            # Open towards +z: one panel is missing.
            ring = [(math.cos(math.radians(90 + 24 + i * 312 / n)) * r * (1 + 0.06 * (i % 2)), 0.0, math.sin(math.radians(90 + 24 + i * 312 / n)) * r * (1 + 0.06 * (i % 2))) for i in range(n + 1)]
            mid = [(a * 0.5, h * 0.48, b * 0.5) for a, _, b in ring]
            top = [(a * 0.1, h, b * 0.1) for a, _, b in ring]
            pts = ring + mid + top
            fs, cs = [], []
            for q in range(2):
                for i in range(n):
                    a = q * (n + 1) + i
                    fs.append([a + 1, a, a + n + 1, a + n + 2])
                    cs.append(lin(mix(tone, k.rnd.choice((hide_d, 0xC09A6A, tone)), 0.35)) * (1.05 if i % 2 else 0.85))
            k.faces(pts, fs, cs)
            k.faces(pts, [f[::-1] for f in fs], [c * 0.35 for c in cs])
            for i in range(5):
                a = math.radians(i * 72 + 20)
                k.beam((math.cos(a) * r * 1.02, 0, math.sin(a) * r * 1.02), (-math.cos(a) * 0.045, h + 0.07, -math.sin(a) * 0.045), 0.016, WOOD_D, bevel=0)
            k.box(-0.05, 0.12, r * 0.72, 0.05, 0.14, r * 0.74, 0xB8322A, bevel=0)
    tent(-0.22, -0.16, 25, 1.0, hide)
    tent(0.27, -0.2, -30, 0.85, 0x86603C)
    tent(-0.31, 0.27, 100, 0.72, 0xA8804E)
    # Sharpened stakes around the back.
    for i in range(17):
        a = math.radians(188 + i * 10.5)
        x, z = math.cos(a) * 0.5, math.sin(a) * 0.5
        h = k.rnd.uniform(0.17, 0.25)
        with k.at(x, 0, z, roll=k.rnd.uniform(-7, 7), pitch=k.rnd.uniform(-7, 7)):
            k.lathe([(0.021, 0), (0.019, h * 0.8), (0.0, h)], k.rnd.choice((WOOD, WOOD_D, 0x8A5E36)), n=6, dense=9)
    # Fire with stones and a spit.
    for i in range(7):
        a = i * TAU / 7
        k.rock(0.026, 0.08 + math.cos(a) * 0.075, 0.012, 0.16 + math.sin(a) * 0.075, seed=i)
    for i in range(3):
        with k.at(0.08, 0.02, 0.16, yaw=i * 60):
            k.beam((-0.055, 0, 0), (0.055, 0.012, 0), 0.02, 0x3A2A20, bevel=0)
    with k.at(0.08, 0.02, 0.16):
        k.lathe([(0.0, 0), (0.038, 0.03), (0.022, 0.075), (0.0, 0.13)], FIRE, n=6, mat=GLOW, dense=9, colors=[0xD83A10, FIRE, FIRE_L])
    for x in (-0.03, 0.19):
        k.beam((x, 0, 0.16), (x, 0.15, 0.16), 0.014, WOOD_D, bevel=0)
    k.beam((-0.05, 0.145, 0.16), (0.21, 0.145, 0.16), 0.01, WOOD_D, bevel=0)
    k.ball(0.032, 0xA05A30, 0.08, 0.145, 0.16, mat=MATTE, n=8)
    # Totem with a horned skull and a red rag.
    k.beam((0.37, 0, 0.26), (0.37, 0.42, 0.26), 0.03, WOOD_D, bevel=0.004)
    k.ball(0.045, 0xE8DCBC, 0.37, 0.4, 0.28, mat=MATTE, n=8)
    for sx in (-1, 1):
        k.hull([(0.37 + sx * 0.035, 0.41 + y, 0.28 + z) for y, z in ((0.014, 0), (-0.014, 0), (0, 0.014))] + [(0.37 + sx * 0.12, 0.49, 0.28)], 0xE8DCBC)
        k.ball(0.011, 0x201818, 0.37 + sx * 0.018, 0.4, 0.32, n=6)
    k.cloth(0.37, 0.34, 0.278, 0.09, 0.16, color=0xB8322A, trim=0x6E4E30, emblem=False)
    # Crates and a barrel.
    k.box(0.2, 0, 0.36, 0.3, 0.085, 0.45, WOOD, bevel=0.006)
    with k.at(-0.07, 0, 0.4):
        k.lathe([(0.036, 0), (0.046, 0.04), (0.046, 0.06), (0.036, 0.1), (0.0, 0.098)], 0x80532F, n=9, dense=9)
    return k, {}


def realm_cache():
    """An abandoned supply wagon with chests, sacks and spilled gold."""
    k = Kit(302)
    with k.at(-0.1, 0, -0.06, yaw=28, roll=7):
        for i in range(5):
            x = -0.13 + i * 0.065
            k.box(x - 0.03, 0.13, -0.25, x + 0.03, 0.15, 0.25, k.rnd.choice((WOOD, 0x96603A, 0x8A5632)), bevel=0)
        for sx in (-1, 1):
            for y in (0.16, 0.215):
                k.beam((sx * 0.16, y, -0.25), (sx * 0.17, y + 0.004, 0.25), 0.014, WOOD_D, h=0.046, bevel=0)
            for z in (-0.22, 0.0, 0.22):
                k.box(sx * 0.17 - 0.012, 0.12, z - 0.014, sx * 0.17 + 0.012, 0.25, z + 0.014, WOOD_D, bevel=0)
            for z in (-0.16, 0.16):
                with k.at(sx * 0.2, 0.11, z, roll=90):
                    k.sector_ring(0.085, 0.108, -0.014, 0.014, 0x5A3A24, n=14)
                    k.lathe([(0.025, -0.024), (0.025, 0.024)], IRON, n=8)
                    for a in range(6):
                        k.beam((0, 0, 0), (math.cos(a * TAU / 6) * 0.09, 0, math.sin(a * TAU / 6) * 0.09), 0.012, WOOD, bevel=0)
        # Torn canvas on hoops.
        rows = []
        for z in (-0.24, -0.08, 0.08):
            rows.append([(math.cos(math.radians(a)) * 0.17, 0.24 + math.sin(math.radians(a)) * 0.17, z + k.rnd.uniform(-0.015, 0.015)) for a in range(0, 181, 30)])
        pts = sum(rows, [])
        fs = [[q * 7 + i, q * 7 + i + 1, (q + 1) * 7 + i + 1, (q + 1) * 7 + i] for q in range(2) for i in range(6)]
        tone = [lin(0xE4D8BC) * k.rnd.uniform(0.8, 1.05) for _ in fs]
        k.faces(pts, [f[::-1] for f in fs], tone)
        k.faces(pts, fs, [c * 0.5 for c in tone])
        for i in range(3):
            k.ball(0.05, 0xC8A870, -0.07 + i * 0.07, 0.18, 0.17 - 0.03 * (i % 2), mat=MATTE, n=8)

    def chest(x, z, yaw, s, full):
        with k.at(x, 0, z, yaw=yaw, s=s):
            k.box(-0.09, 0, -0.06, 0.09, 0.08, 0.06, WOOD, bevel=0.005)
            for a in (-0.07, 0.07):
                k.box(a - 0.01, -0.001, -0.063, a + 0.01, 0.083, 0.063, GOLD, bevel=0.002, mat=GLOSS)
            with k.at(0, 0.08, -0.06, pitch=-70 if full else 0):
                k.hull([(sx * 0.092, y, z2) for sx in (-1, 1) for y, z2 in ((0, 0), (0, 0.122), (0.035, 0.105), (0.05, 0.06), (0.035, 0.015))], WOOD_D)
            if full:
                for i in range(12):
                    k.ball(0.017, GOLD, k.rnd.uniform(-0.07, 0.07), 0.082 + k.rnd.uniform(0, 0.014), k.rnd.uniform(-0.045, 0.045), n=6)
    chest(0.28, 0.16, -25, 1.15, True)
    chest(0.34, -0.16, 40, 0.9, False)
    for i in range(8):
        with k.at(0.2 + k.rnd.uniform(-0.1, 0.16), 0.002, 0.33 + k.rnd.uniform(-0.06, 0.06), pitch=k.rnd.uniform(-20, 20)):
            k.lathe([(0.016, 0), (0.016, 0.007)], GOLD, n=7, mat=GLOSS)
    with k.at(-0.33, 0, 0.3):
        k.lathe([(0.046, 0), (0.06, 0.05), (0.06, 0.075), (0.046, 0.125), (0.0, 0.12)], 0x80532F, n=10, dense=9)
        for y in (0.022, 0.1):
            k.lathe([(0.0565, y - 0.006), (0.0585, y + 0.006)], 0x44464E, n=10)
    k.tufts(0.4, 0.4, 10)
    return k, {}


def realm_ruins():
    """A broken watchtower with fallen columns, overgrown with ivy."""
    k = Kit(303)
    stone = 0xB4AC98
    k.lathe([(0.27, 0), (0.25, 0.03)], 0x8A8474, n=18)
    # The wall stands high on one side and is gone on the other.
    rows, n = 8, 11
    for q in range(rows):
        for i in range(n):
            a0 = (i + (0.5 if q % 2 else 0)) * 360 / n
            am = math.radians(a0 + 180 / n - 250)
            tall = 2.2 + 5.8 * (0.5 + 0.5 * math.cos(am)) + k.rnd.uniform(-0.5, 0.5)
            if q > tall or (q < 4 and abs((a0 + 16 - 90 + 180) % 360 - 180) < 30):
                continue
            k.sector(0.15, 0.225 + k.rnd.uniform(-0.006, 0.01), a0 + 1.2, a0 + 360 / n - 1.2, 0.03 + q * 0.062, 0.03 + q * 0.062 + 0.058, k.stone(stone), steps=1, bevel=0.007)
    # Columns: one standing, one broken, one lying in drums.
    def column(x, z, drums, cap):
        with k.at(x, 0, z):
            k.box(-0.055, 0, -0.055, 0.055, 0.03, 0.055, k.stone(stone), bevel=0.006)
            for i in range(drums):
                with k.at(k.rnd.uniform(-0.003, 0.003), 0.03 + i * 0.085, 0, yaw=k.rnd.uniform(0, 40)):
                    k.lathe([(0.038, 0.001), (0.036, 0.083)], k.stone(stone), n=10, dense=9)
            if cap:
                k.box(-0.052, 0.03 + drums * 0.085, -0.052, 0.052, 0.062 + drums * 0.085, 0.052, k.stone(stone), bevel=0.006)
    column(0.33, -0.27, 5, True)
    column(-0.35, -0.26, 3, False)
    column(0.36, 0.2, 2, False)
    for i, (x, z, yaw) in enumerate(((-0.3, 0.27, 20), (-0.2, 0.33, 35), (0.16, 0.38, 80))):
        with k.at(x, 0.036, z, yaw=yaw, pitch=90):
            k.lathe([(0.038, -0.045), (0.037, 0.045)], k.stone(stone), n=10, dense=9)
    for i in range(12):
        a, r = k.rnd.uniform(0, TAU), k.rnd.uniform(0.28, 0.46)
        k.rock(k.rnd.uniform(0.018, 0.045), math.cos(a) * r, 0.012, math.sin(a) * r, color=k.stone(stone), seed=i)
    for a in (200, 235, 300):
        q = math.radians(a)
        for t in range(6):
            k.leaves((math.cos(q + t * 0.05) * 0.235, 0.03 + t * 0.055, math.sin(q + t * 0.05) * 0.235), (0.025, 0.02, 0.025), 6, 0.022, n=(math.cos(q), 0.1, math.sin(q)))
    k.tufts(0.3, 0.3, 16)
    k.tufts(0.42, 0.4, 10)
    return k, {}


# ------------------------------------------------------------------ main

BUILDERS = {}
for _lvl in (1, 2, 3):
    for _name, _fn in (("archer", archer), ("ballista", ballista), ("catapult", catapult), ("frost", frost), ("brazier", brazier),
                       ("repeater", repeater), ("banner", banner), ("house", house), ("lumber", lumber), ("quarry", quarry), ("barracks", barracks),
                       *arsenal.LEVELED.items()):
        BUILDERS["%s_%d" % (_name, _lvl)] = (lambda f=_fn, l=_lvl: f(l))
BUILDERS.update(ballista_head=ballista_head, catapult_head=catapult_head, repeater_head=repeater_head, keep=keep, realm_rival_castle=rival_castle,
                wall_block=wall_block, realm_camp=realm_camp, realm_cache=realm_cache, realm_ruins=realm_ruins, arrow=arrow, boulder=boulder, **arsenal.SINGLE)
# The later ages: the same names with the age behind them.
AGES = dict(gunpowder=era_gunpowder, industrial=era_industrial, modern=era_modern, cyberpunk=era_cyberpunk)
for _age, _mod in AGES.items():
    for _name, _fn in _mod.LEVELED.items():
        for _lvl in (1, 2, 3):
            BUILDERS["%s_%d_%s" % (_name, _lvl, _age)] = (lambda f=_fn, l=_lvl: f(l))
    BUILDERS.update({"%s_%s" % (_name, _age): _fn for _name, _fn in _mod.SINGLE.items()})


def build(name):
    k, info = BUILDERS[name]()
    # (The neon city keeps its courts light: everything in it shines a little.)
    return k.finish(name, ao=0.38 if name.endswith("_cyberpunk") else 0.75, ground=name not in ("arrow", "boulder", "cannonball")), info


def main():
    if SHEET:
        c.reset()
        names = [n for n in BUILDERS if n in ONLY or any(o.startswith("@") and n.endswith(o[1:]) and "_head" not in n and "keep" not in n for o in ONLY)] if ONLY else list(BUILDERS)
        per = max(3, math.ceil(math.sqrt(len(names) * 1.7)))
        gap = 2.5 if all(n.startswith("keep") for n in names) else 1.35
        for i, name in enumerate(names):
            obj, info = build(name)
            obj.location = c.gl((i % per) * gap, 0, (i // per) * gap * 1.26)
            age = next((a for a in AGES if name.endswith("_" + a)), None)
            plain = name.removesuffix("_%s" % age)
            head = {"archer": None, "ballista": "ballista_head", "catapult": "catapult_head", "repeater": "repeater_head",
                    "bombard": "bombard_head", "dragon": "dragon_head"}.get(plain.rsplit("_", 1)[0]) if plain[-1].isdigit() else None
            if head:
                head += "_" + age if age else ""
                h, _ = build(head)
                h.location = c.gl((i % per) * gap, info["headY"], (i // per) * gap * 1.26)
                h.rotation_euler = (0, 0, math.radians(35))
        plane = bpy.data.meshes.new("floor")
        plane.from_pydata([(-3, -30, 0), (30, -30, 0), (30, 5, 0), (-3, 5, 0)], [], [(0, 1, 2, 3)])
        m = bpy.data.materials.new("Floor")
        m.use_nodes = True
        m.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (0.2, 0.36, 0.08, 1)
        plane.materials.append(m)
        c.setup_render(res=1500, transparent=False)
        c.frame_camera(margin=0.8, yaw=12.0, pitch=48.0)
        o = bpy.data.objects.new("floor", plane)
        bpy.context.scene.collection.objects.link(o)
        bpy.context.scene.render.resolution_y = 1100
        c.render(SHEET)
        return
    meta = {}
    if os.path.exists(META):
        with open(META) as f:
            meta = json.load(f)
    for name in BUILDERS:
        if ONLY and name not in ONLY and not any(o.startswith("@") and name.endswith(o[1:]) for o in ONLY):
            continue
        c.reset()
        obj, info = build(name)
        lo, hi = c.bounds()
        info["height"] = round(hi.z - lo.z, 3)
        info = {a: round(b, 3) for a, b in info.items()}
        meta[name] = {**meta.get(name, {}), **info}
        c.export_glb(os.path.join(OUT, name + ".glb"), vertex_colors=True)
        tris = sum(len(p.vertices) - 2 for p in obj.data.polygons)
        print("BUILT", name, info, "tris", tris, "radius", round(max(-lo.x, hi.x, -lo.y, hi.y), 2))
    with open(META, "w") as f:
        json.dump(meta, f, indent=1, sort_keys=True)


main()
