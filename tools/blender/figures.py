"""Original big-headed figures (defenders in blue and gold, green-skinned raiders) modelled with kit.py and skinned
rigidly to the Kenney Mini Characters skeleton (CC0), so all its animations keep working.

  blender --background --factory-startup --python tools/blender/figures.py -- <project-root> [only-name ...] [--sheet out.png]

Rest pose: arms stretched sideways, facing +z. Hands sit at x = +-0.35, y = 0.29. The right hand is at -x.
"""
import json
import math
import os
import sys

import bpy

sys.path.insert(0, os.path.dirname(__file__))
import common as c  # noqa: E402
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
KEEP_ACTIONS = {"idle", "walk", "sprint", "die", "attack-melee-right", "holding-right", "holding-right-shoot", "holding-both-shoot"}

SKIN, SKIN_D = 0xF2C096, 0xC98A60
GREEN, GREEN_D, GREEN_L = 0x86BE46, 0x5C9234, 0xA8D65C
RED, RED_D = 0xC8402E, 0x8E2A22
LEATHER, LEATHER_D = 0x8A5A34, 0x5E3C24
STEEL = 0xC6D0DC
BONE_W = 0xF2EAD2


def legs(k, boots, trousers, thick=1.0):
    for sx, bone in ((1, "leg-left"), (-1, "leg-right")):
        k.bone = bone
        x = sx * 0.08
        w = 0.058 * thick
        k.box(x - w * 0.9, 0.08, -0.055, x + w * 0.9, 0.21, 0.07, trousers, bevel=0.02)
        k.box(x - w, 0.0, -0.075, x + w, 0.1, 0.125, boots, bevel=0.028)


def torso(k, color, belt=LEATHER_D, buckle=GOLD, wide=1.0, skirt=None):
    k.bone = "torso"
    a, b = 0.135 * wide, 0.115 * wide
    k.hull([(sx * hw, y, sz * d) for sx in (-1, 1) for sz in (-1, 1) for hw, y, d in
            ((a - 0.03, 0.165, 0.09), (a, 0.165, 0.06), (a, 0.24, 0.07), (a - 0.03, 0.24, 0.1), (b, 0.345, 0.06), (b - 0.03, 0.36, 0.08))], color)
    k.box(-a - 0.008, 0.185, -0.1, a + 0.008, 0.225, 0.108, belt, bevel=0.014)
    k.box(-0.03, 0.182, 0.095, 0.03, 0.228, 0.12, buckle, bevel=0.008, mat=GLOSS)
    if skirt:
        for sx in (-1, 1):
            k.hull([(sx * x, y, z) for x, y in ((0.0, 0.2), (a, 0.2), (a + 0.02, 0.11), (0.012, 0.1)) for z in (0.075, 0.11)], skirt)
            k.hull([(sx * x, y, z) for x, y in ((0.0, 0.2), (a, 0.2), (a + 0.02, 0.11), (0.012, 0.1)) for z in (-0.105, -0.07)], skirt)


def arms(k, sleeve, hand, cuff=None, thick=1.0):
    for sx, bone in ((1, "arm-left"), (-1, "arm-right")):
        k.bone = bone
        t = 0.05 * thick
        x0, x1 = sorted((sx * 0.09, sx * 0.24))
        k.box(x0, 0.29 - t, -t + 0.005, x1, 0.29 + t, t + 0.005, sleeve, bevel=0.022)
        x0, x1 = sorted((sx * 0.22, sx * 0.3))
        k.box(x0, 0.29 - t * 0.85, -t * 0.85 + 0.005, x1, 0.29 + t * 0.85, t * 0.85 + 0.005, cuff or hand, bevel=0.016)
        x0, x1 = sorted((sx * 0.29, sx * 0.39))
        k.box(x0, 0.29 - t * 1.05, -t * 1.05 + 0.005, x1, 0.29 + t * 1.05, t * 1.05 + 0.005, hand, bevel=0.03)


def pads(k, color, trim=None, r=0.085, spike=None):
    """Round shoulder guards."""
    for sx, bone in ((1, "arm-left"), (-1, "arm-right")):
        k.bone = bone
        with k.at(sx * 0.155, 0.315, 0.0, roll=-sx * 22):
            k.lathe([(r, -0.02), (r * 0.94, 0.02), (r * 0.6, 0.055), (0.0, 0.068)], color, n=10, mat=GLOSS)
            if trim:
                k.lathe([(r + 0.008, -0.03), (r + 0.008, -0.006)], trim, n=10, mat=GLOSS)
            if spike:
                k.lathe([(0.026, 0.05), (0.0, 0.14)], spike, n=6)


def head(k, skin, eyes=0x2A2230, brow=None, ears=None, size=1.0, tusks=False, nose=True):
    """Big rounded head around y = 0.52."""
    k.bone = "head"
    r = 0.19 * size
    y = 0.345 + r * 0.93
    prof = [(0.0, y - r * 0.95), (r * 0.62, y - r * 0.88), (r * 0.94, y - r * 0.45), (r, y + r * 0.05), (r * 0.9, y + r * 0.5), (r * 0.55, y + r * 0.85), (0.0, y + r * 0.97)]
    k.lathe(prof, skin, n=14, dense=9)
    zf = r * 0.93
    for sx in (-1, 1):
        x = sx * r * 0.4
        k.box(x - 0.03, y - 0.022, zf - 0.02, x + 0.03, y + 0.05, zf + 0.012, 0xFFFFFF if eyes != 0x2A2230 or tusks else eyes, bevel=0.014, mat=GLOSS)
        if eyes != 0x2A2230 or tusks:
            k.box(x - 0.03, y - 0.022, zf - 0.018, x + 0.03, y + 0.046, zf + 0.014, eyes, bevel=0.014, mat=GLOSS)
            k.box(x - sx * 0.006 - 0.012, y - 0.006, zf, x - sx * 0.006 + 0.012, y + 0.03, zf + 0.02, 0x20161C, bevel=0.005)
        if brow:
            k.beam((sx * 0.02, y + 0.045, zf + 0.012), (sx * 0.12, y + 0.075, zf - 0.018), 0.026, brow, bevel=0.006)
        if ears:
            k.hull([(sx * r * 0.88, y + 0.055, 0.02), (sx * r * 0.88, y - 0.05, 0.02), (sx * r * 0.88, y, -0.035), (sx * r * 0.9, y, 0.05), (sx * (r + ears), y + 0.07, -0.05)], skin)
        if tusks:
            k.lathe_at(sx * 0.055, y - 0.105, zf - 0.012, [(0.016, 0), (0.0, 0.05)], BONE_W)
    if nose:
        k.box(-0.022, y - 0.045, zf, 0.022, y - 0.005, zf + 0.04, mix(skin, 0xE07050, 0.18), bevel=0.014)
    if tusks:
        k.box(-0.075, y - 0.115, zf - 0.03, 0.075, y - 0.085, zf - 0.002, mix(skin, 0x202010, 0.35), bevel=0.01)
    return y, r


def lathe_at(self, x, y, z, prof, color, n=6, mat=MATTE):
    with self.at(x, y, z):
        self.lathe(prof, color, n=n, mat=mat)


Kit.lathe_at = lathe_at


def dome(k, y, r, color, mat=GLOSS, low=0.12, n=14):
    """Helmet shell covering the head from `low` above its center."""
    q = r + 0.018
    k.lathe([(q, y + low * r), (q * 0.97, y + r * 0.35), (q * 0.78, y + r * 0.72), (q * 0.42, y + r * 0.98), (0.0, y + r * 1.1)], color, n=n, mat=mat, dense=9)


def horns(k, y, r, size=1.0, color=BONE_W):
    for sx in (-1, 1):
        k.beam((sx * r * 0.85, y + r * 0.42, 0), (sx * (r + 0.075 * size), y + r * 0.55, 0), 0.062 * size, color, bevel=0.018)
        k.hull([(sx * (r + 0.055 * size), y + r * 0.55 + d, e) for d, e in ((-0.03 * size, 0), (0.03 * size, 0), (0, -0.03 * size), (0, 0.03 * size))] +
               [(sx * (r + 0.12 * size), y + r * 0.55 + 0.15 * size, 0.0)], color)


def cape(k, color, trim=GOLD, w=0.13, low=0.06):
    k.bone = "torso"
    k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((w * 0.75, 0.355, -0.075), (w * 0.75, 0.355, -0.1), (w * 1.25, low, -0.16), (w * 1.25, low, -0.185))], color)
    k.box(-w * 1.26, low - 0.006, -0.19, w * 1.26, low + 0.02, -0.155, trim, bevel=0.006)


def sword(k, length=0.36, blade=STEEL, guard=GOLD, wide=0.05, hand=-1):
    """Held pointing forward, so it stays readable from above."""
    k.bone = "arm-right" if hand < 0 else "arm-left"
    x = hand * 0.345
    k.beam((x, 0.29, -0.08), (x, 0.29, 0.08), 0.032, LEATHER_D)
    k.box(x - 0.075, 0.27, 0.07, x + 0.075, 0.31, 0.1, guard, bevel=0.01, mat=GLOSS)
    k.hull([(x + a, 0.29 + b, z) for a, b, z in ((wide, 0, 0.095), (-wide, 0, 0.095), (0, 0.014, 0.095), (0, -0.014, 0.095), (wide, 0, 0.1 + length * 0.75), (-wide, 0, 0.1 + length * 0.75),
                                                 (0, 0.014, 0.1 + length * 0.75), (0, -0.014, 0.1 + length * 0.75), (0, 0, 0.1 + length))], blade, mat=GLOSS)


def shield(k, color, rim, boss=GOLD, r=0.17, tall=1.0):
    """On the left arm, facing forward."""
    k.bone = "arm-left"
    with k.at(0.3, 0.29, 0.1, pitch=90):
        prof = [(r, -0.012), (r, 0.02), (r * 0.86, 0.034)]
        k.lathe(prof, rim, n=12, mat=GLOSS)
        k.lathe([(r * 0.86, 0.02), (r * 0.8, 0.044), (0.0, 0.052)], color, n=12)
        k.lathe([(r * 0.28, 0.045), (r * 0.2, 0.08), (0.0, 0.09)], boss, n=10, mat=GLOSS)


# ------------------------------------------------------------------ defenders

def archer_crew():
    k = Kit(1)
    legs(k, LEATHER_D, 0x3A4A6A)
    torso(k, BLUE, skirt=BLUE_D)
    arms(k, BLUE, SKIN, cuff=LEATHER)
    y, r = head(k, SKIN, brow=0x7A4A2A)
    # Cap with a golden rim, a neck cloth and a feather.
    dome(k, y, r, BLUE, mat=MATTE, low=0.3)
    k.lathe([(r + 0.026, y + r * 0.24), (r + 0.03, y + r * 0.42)], GOLD, n=14, mat=GLOSS)
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((r * 0.98, y + r * 0.3, 0.02), (r * 0.8, y - r * 0.75, -0.02), (r * 0.72, y - r * 0.7, -r * 0.85), (r * 0.78, y + r * 0.35, -r * 0.8))], BLUE_D)
    k.hull([(0.1, y + r * 0.6, 0.02), (0.125, y + r * 0.6, 0.0), (0.12, y + r * 1.0, -0.13), (0.16, y + r * 1.35, -0.2), (0.17, y + r * 1.0, -0.17)], 0xF4F6FA)
    # Quiver.
    k.bone = "torso"
    with k.at(0.05, 0.2, -0.13, roll=-18):
        k.lathe([(0.042, 0), (0.05, 0.2)], LEATHER, n=8)
        for i in range(3):
            k.box(-0.025 + i * 0.02, 0.19, -0.012, -0.013 + i * 0.02, 0.27, 0.012, 0xF4F6FA, bevel=0.003)
    # Bow: its belly faces outward from the left hand.
    k.bone = "arm-left"
    pts = [(0.41, 0.0), (0.40, 0.11), (0.34, 0.215), (0.31, 0.26)]
    for s in (-1, 1):
        for i in range(3):
            (x0, a0), (x1, a1) = pts[i], pts[i + 1]
            k.beam((x0, 0.29 + s * a0, 0.005), (x1, 0.29 + s * a1, 0.005), 0.042 - i * 0.008, GOLD if i == 2 else WOOD, bevel=0.008)
    k.beam((0.315, 0.04, 0.005), (0.315, 0.54, 0.005), 0.007, 0xF4F6FA, bevel=0.001)
    return k


def swordsman():
    k = Kit(2)
    legs(k, IRON, 0x3A4A6A)
    torso(k, BLUE, skirt=BLUE_D)
    arms(k, BLUE_D, STEEL)
    pads(k, STEEL, GOLD, r=0.075)
    y, r = head(k, SKIN, brow=0x5A3A22)
    dome(k, y, r, STEEL, low=0.3)
    k.lathe([(r + 0.028, y + r * 0.22), (r + 0.03, y + r * 0.42)], GOLD, n=14, mat=GLOSS)
    k.box(-0.018, y - 0.03, r * 0.9, 0.018, y + r * 0.5, r + 0.03, STEEL, bevel=0.008, mat=GLOSS)
    # Blue crest from front to back.
    k.hull([(d, b, z) for d in (-0.024, 0.024) for b, z in ((y + r * 0.95, 0.1), (y + r * 1.32, 0.06), (y + r * 1.36, -0.08), (y + r * 0.95, -0.17), (y + r * 0.7, -0.2))], BLUE_L)
    sword(k)
    shield(k, BLUE, GOLD)
    return k


def knight():
    k = Kit(3)
    legs(k, STEEL, IRON, thick=1.15)
    torso(k, STEEL, belt=GOLD_D, wide=1.12, skirt=BLUE)
    arms(k, IRON, STEEL, cuff=GOLD, thick=1.15)
    pads(k, BLUE, GOLD, r=0.098)
    k.bone = "torso"
    k.hull([(x, yy, z) for x, yy in ((0, 0.335), (0.045, 0.29), (0, 0.24), (-0.045, 0.29)) for z in (0.085, 0.112)], GOLD, mat=GLOSS)
    cape(k, BLUE)
    y, r = head(k, 0x2A2E3A, nose=False)
    q = r + 0.02
    k.lathe([(q * 0.8, y - r * 0.95), (q, y - r * 0.4), (q, y - r * 0.08)], STEEL, n=14, mat=GLOSS, dense=9)
    dome(k, y, r, STEEL, low=0.24)
    k.lathe([(q + 0.012, y + r * 0.2), (q + 0.012, y + r * 0.36)], GOLD, n=14, mat=GLOSS)
    k.box(-0.022, y - r * 0.6, r * 0.9, 0.022, y + r * 0.3, r + 0.04, GOLD, bevel=0.01, mat=GLOSS)
    k.hull([(d, b, z) for d in (-0.03, 0.03) for b, z in ((y + r * 1.0, 0.08), (y + r * 1.5, 0.02), (y + r * 1.55, -0.12), (y + r * 0.9, -0.28), (y + r * 0.7, -0.2))], BLUE_L)
    sword(k, 0.44, wide=0.058)
    shield(k, BLUE, GOLD, r=0.19)
    return k


def pikeman():
    k = Kit(6)
    legs(k, LEATHER_D, IRON, thick=1.05)
    torso(k, 0x3E5A9A, belt=GOLD_D, wide=1.05, skirt=GOLD)
    k.bone = "torso"
    k.hull([(sx * x, yy, z) for sx in (-1, 1) for x, yy, z in ((0.1, 0.34, 0.07), (0.1, 0.34, 0.1), (0.115, 0.24, 0.08), (0.115, 0.24, 0.112), (0.02, 0.2, 0.115))], STEEL, mat=GLOSS)
    arms(k, BLUE, SKIN, cuff=STEEL)
    pads(k, STEEL, GOLD, r=0.085)
    y, r = head(k, SKIN, brow=0x5A3A22)
    # Broad kettle hat.
    k.lathe([(r * 1.42, y + r * 0.26), (r * 1.4, y + r * 0.34), (r + 0.02, y + r * 0.5), (r * 0.8, y + r * 0.9), (r * 0.4, y + r * 1.12), (0.0, y + r * 1.18)], STEEL, n=16, mat=GLOSS, dense=9)
    k.lathe([(r + 0.03, y + r * 0.46), (r + 0.022, y + r * 0.6)], GOLD, n=16, mat=GLOSS)
    # A pike twice as long as the man, pointing at the enemy.
    k.bone = "arm-right"
    x = -0.345
    k.beam((x, 0.29, -0.42), (x, 0.29, 0.78), 0.034, WOOD)
    k.hull([(x + a, 0.29 + b, z) for a, b, z in ((0.055, 0, 0.84), (-0.055, 0, 0.84), (0, 0.02, 0.84), (0, -0.02, 0.84), (0, 0, 1.02), (0, 0, 0.76))], STEEL, mat=GLOSS)
    k.hull([(x + a, 0.29 + b, 0.74 + e) for a, b, e in ((0.03, 0, 0), (-0.03, 0, 0), (0, 0.03, 0), (0, -0.03, 0), (0.09, -0.02, -0.12), (0.0, -0.1, -0.13))], BLUE_L)
    return k


def villager():
    k = Kit(4)
    legs(k, LEATHER_D, 0x6A5A48)
    torso(k, 0xE8DCC0, belt=LEATHER)
    k.hull([(sx * x, yy, z) for sx in (-1, 1) for x, yy, z in ((0.09, 0.32, 0.075), (0.09, 0.32, 0.095), (0.11, 0.17, 0.09), (0.11, 0.17, 0.115))], 0x4E8A4A)
    arms(k, 0xE8DCC0, SKIN)
    y, r = head(k, SKIN)
    k.lathe([(r * 1.55, y + r * 0.34), (r * 1.5, y + r * 0.42), (r * 0.98, y + r * 0.5), (r * 0.86, y + r * 0.95), (r * 0.5, y + r * 1.12), (0, y + r * 1.14)], STRAW, n=14, dense=9)
    k.lathe([(r * 1.01, y + r * 0.5), (r * 0.97, y + r * 0.64)], RED, n=14)
    return k


def villager_f():
    k = Kit(5)
    legs(k, LEATHER_D, 0x7A4A62)
    torso(k, 0xD8705A, belt=0xF1E5CA, skirt=0xD8705A)
    arms(k, 0xF1E5CA, SKIN)
    y, r = head(k, SKIN)
    # Fringe and a bun under the headscarf.
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((r * 0.2, y + r * 0.5, r * 0.9), (r * 0.75, y + r * 0.22, r * 0.68), (r * 0.7, y + r * 0.5, r * 0.62), (r * 0.2, y + r * 0.46, r * 0.98))], 0x9A5A2A)
    k.ball(r * 0.36, 0x9A5A2A, 0, y + r * 0.35, -r * 1.12, mat=MATTE, n=10)
    dome(k, y, r, 0xF1E5CA, mat=MATTE, low=0.35)
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((r * 0.98, y + r * 0.4, 0.0), (r * 0.85, y - r * 0.7, -0.03), (r * 0.6, y - r * 0.8, -r * 0.9), (r * 0.78, y + r * 0.35, -r * 0.8))], 0x9A5A2A)
    return k


# ------------------------------------------------------------------ raiders

def raider():
    k = Kit(11)
    legs(k, LEATHER_D, 0x6A4A34)
    torso(k, LEATHER, buckle=STEEL, skirt=RED)
    arms(k, GREEN, GREEN, cuff=LEATHER_D)
    y, r = head(k, GREEN, eyes=0xFFE14A, brow=GREEN_D, ears=0.15, tusks=True)
    dome(k, y, r, IRON, low=0.42)
    k.lathe([(r + 0.022, y + r * 0.36), (r + 0.026, y + r * 0.5)], LEATHER_D, n=14)
    k.lathe_at(0, y + r * 1.04, 0, [(0.04, 0), (0.0, 0.12)], STEEL, n=8, mat=GLOSS)
    k.bone = "arm-right"
    # Jagged cleaver.
    x = -0.345
    k.beam((x, 0.29, -0.08), (x, 0.29, 0.1), 0.034, LEATHER_D)
    k.hull([(x + d, 0.29 + b, z) for d in (-0.009, 0.009) for b, z in ((-0.02, 0.09), (0.045, 0.1), (0.085, 0.36), (0.03, 0.42), (-0.03, 0.33))], STEEL, mat=GLOSS)
    return k


def outrider():
    k = Kit(12)
    legs(k, RED_D, 0x4A3A34, thick=0.92)
    torso(k, RED, buckle=STEEL, wide=0.92)
    arms(k, GREEN_L, GREEN_L, cuff=RED_D, thick=0.9)
    y, r = head(k, GREEN_L, eyes=0xFFE14A, brow=GREEN_D, ears=0.19, tusks=True, size=0.96)
    k.lathe([(r + 0.012, y + r * 0.24), (r * 0.99, y + r * 0.44)], RED, n=14, dense=9)
    # Mohawk.
    for i in range(5):
        a = math.radians(35 + i * 30)
        cy, cz = math.sin(a) * r, math.cos(a) * r
        k.hull([(sx * 0.024, y + cy * 0.88, cz * 0.9 + d) for sx in (-1, 1) for d in (-0.04, 0.04)] + [(0, y + cy * 1.32 + 0.02, cz * 1.3 - 0.05)], 0xF08A2E)
    k.bone = "arm-right"
    x = -0.345
    k.beam((x, 0.29, -0.38), (x, 0.29, 0.44), 0.032, WOOD)
    k.hull([(x + 0.055, 0.29, 0.45), (x - 0.055, 0.29, 0.45), (x, 0.312, 0.45), (x, 0.268, 0.45), (x, 0.29, 0.62), (x, 0.29, 0.41)], STEEL, mat=GLOSS)
    k.box(x - 0.028, 0.262, 0.38, x + 0.028, 0.318, 0.42, RED, bevel=0.01)
    return k


def brute():
    k = Kit(13)
    legs(k, IRON, LEATHER_D, thick=1.2)
    torso(k, IRON, belt=LEATHER_D, buckle=GOLD_D, wide=1.2, skirt=LEATHER)
    arms(k, GREEN_D, GREEN_D, cuff=IRON, thick=1.3)
    pads(k, IRON, LEATHER_D, r=0.105, spike=BONE_W)
    y, r = head(k, 0x74A83E, eyes=0xFFB52E, brow=0x3E6A24, ears=0.1, tusks=True, size=1.02)
    dome(k, y, r, 0x58606E, low=0.36)
    k.lathe([(r + 0.024, y + r * 0.28), (r + 0.03, y + r * 0.46)], GOLD_D, n=14, mat=GLOSS)
    horns(k, y, r, 1.15)
    # Double axe.
    k.bone = "arm-right"
    x = -0.35
    k.beam((x, 0.29, -0.16), (x, 0.29, 0.42), 0.042, WOOD_D)
    for s in (-1, 1):
        k.hull([(x + d, 0.29 + s * b, z) for d in (-0.014, 0.014) for b, z in ((0.015, 0.26), (0.015, 0.38), (0.14, 0.18), (0.17, 0.32), (0.14, 0.46))], STEEL, mat=GLOSS)
    shield(k, WOOD, IRON, boss=IRON, r=0.18)
    return k


def warlord():
    k = Kit(14)
    legs(k, 0x3E4454, 0x3A2A2A, thick=1.25)
    torso(k, 0x4A5264, belt=GOLD_D, wide=1.25, skirt=RED)
    k.hull([(x, yy, z) for x, yy in ((0, 0.33), (0.05, 0.29), (0.03, 0.235), (-0.03, 0.235), (-0.05, 0.29)) for z in (0.09, 0.118)], BONE_W)
    arms(k, GREEN_D, 0x4E8030, cuff=GOLD_D, thick=1.3)
    pads(k, 0x4A5264, GOLD, r=0.115, spike=BONE_W)
    cape(k, RED, w=0.15)
    y, r = head(k, 0x6A9E38, eyes=0xFF6A2E, brow=0x365E20, ears=0.08, tusks=True, size=1.04)
    dome(k, y, r, 0x4A5264, low=0.34)
    k.lathe([(r + 0.026, y + r * 0.26), (r + 0.034, y + r * 0.5)], GOLD, n=14, mat=GLOSS)
    for i in range(5):
        a = math.radians(20 + i * 35)
        k.lathe_at(math.cos(a) * (r + 0.02), y + r * 0.46, math.sin(a) * (r + 0.02), [(0.026, 0), (0.0, 0.085)], GOLD, n=6, mat=GLOSS)
    horns(k, y, r, 1.5)
    k.bone = "arm-right"
    x = -0.35
    k.beam((x, 0.29, -0.2), (x, 0.29, 0.4), 0.048, 0x3A2A2A)
    # Spiked mace.
    with k.at(x, 0.29, 0.47):
        k.ball(0.1, 0x5A6274, 0, 0, 0, n=10)
        for v in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0.7, 0.7, 0), (-0.7, 0.7, 0), (0.7, -0.7, 0), (-0.7, -0.7, 0)):
            p = Vector(v) * 0.17
            side = Vector(v).orthogonal().normalized() * 0.028
            up = Vector(v).cross(side).normalized() * 0.028
            q = Vector(v) * 0.08
            k.hull([tuple(q + side), tuple(q - side), tuple(q + up), tuple(q - up), tuple(p)], GOLD, mat=GLOSS)
    return k


def rival():
    """Soldier of the rival realm: crimson and black steel."""
    k = Kit(15)
    legs(k, DARK, 0x4A2A2A, thick=1.05)
    torso(k, RED, belt=DARK, skirt=RED_D)
    arms(k, RED_D, 0x5A6274, cuff=DARK)
    pads(k, 0x5A6274, GOLD_D, r=0.082)
    y, r = head(k, 0x2A2226, eyes=0xFFB03A, nose=False)
    q = r + 0.02
    k.lathe([(q * 0.8, y - r * 0.95), (q, y - r * 0.4), (q, y - r * 0.12)], 0x5A6274, n=14, mat=GLOSS, dense=9)
    dome(k, y, r, 0x5A6274, low=0.3)
    k.lathe([(q + 0.01, y + r * 0.26), (q + 0.012, y + r * 0.42)], GOLD_D, n=14, mat=GLOSS)
    k.hull([(d, b, z) for d in (-0.026, 0.026) for b, z in ((y + r * 1.0, 0.06), (y + r * 1.42, 0.0), (y + r * 1.4, -0.12), (y + r * 0.8, -0.22))], RED)
    sword(k, 0.34, guard=GOLD_D)
    return k


def shaman():
    k = Kit(16)
    legs(k, LEATHER_D, 0x4A3560)
    torso(k, 0x7A4AA0, belt=GOLD_D, skirt=0x5E3680)
    k.bone = "torso"
    for i in range(5):
        a = math.radians(30 + i * 30)
        k.ball(0.022, BONE_W, math.cos(a) * 0.1, 0.325 - math.sin(a) * 0.035, 0.05 + math.sin(a) * 0.045, n=6)
    arms(k, 0x7A4AA0, GREEN_L, cuff=0x5E3680)
    cape(k, 0x5E3680, w=0.12)
    y, r = head(k, GREEN_L, eyes=0x9CFFB8, brow=GREEN_D, ears=0.15, tusks=True)
    dome(k, y, r, 0x7A4AA0, mat=MATTE, low=0.32)
    k.lathe([(r + 0.024, y + r * 0.24), (r + 0.028, y + r * 0.42)], BONE_W, n=14)
    # Feathers fanned over the brow.
    for i, col in enumerate((0x4ED8A0, 0xF08A2E, 0xF2EAD2, 0xF08A2E, 0x4ED8A0)):
        a = (i - 2) * 0.42
        x, h = math.sin(a), math.cos(a)
        base = (x * 0.09, y + r * 0.8, 0.09)
        k.hull([(base[0] + d, base[1], base[2] + e) for d in (-0.02, 0.02) for e in (-0.006, 0.006)] +
               [(base[0] + x * 0.12 + d, base[1] + h * 0.13, 0.05 + e) for d in (-0.034, 0.034) for e in (-0.006, 0.006)] + [(base[0] + x * 0.22, base[1] + h * 0.24, 0.0)], col)
    return k


FIGURES = dict(archer_crew=archer_crew, swordsman=swordsman, knight=knight, pikeman=pikeman, villager=villager, villager_f=villager_f,
               raider=raider, outrider=outrider, brute=brute, warlord=warlord, rival=rival, shaman=shaman)


def build(name):
    """Swaps the skeleton's own meshes for ours."""
    before = set(bpy.data.objects)
    objs = c.imp("chars", "character-soldier")
    arm = next(o for o in objs if o.type == 'ARMATURE')
    for o in [o for o in bpy.data.objects if o not in before and o.type == 'MESH']:
        bpy.data.objects.remove(o, do_unlink=True)
    for pb in arm.pose.bones:
        pb.custom_shape = None
    obj = FIGURES[name]().finish(name + "-mesh", ao=0.65, reach=0.22, ground=False)
    obj.parent = arm
    obj.modifiers.new("Armature", 'ARMATURE').object = arm
    arm.name = name
    return arm, obj


def main():
    if SHEET:
        c.reset()
        names = sorted(ONLY) if ONLY else list(FIGURES)
        for i, name in enumerate(names):
            for row, (pose, frame) in enumerate((("walk", 5), ("holding-both-shoot" if name == "archer_crew" else "attack-melee-right", 3))):
                arm, _ = build(name)
                act = next(a for a in bpy.data.actions if a.name.split(".")[0] == pose)
                arm.animation_data_create()
                for t in list(arm.animation_data.nla_tracks):
                    arm.animation_data.nla_tracks.remove(t)
                arm.animation_data.action = act
                if act.slots:
                    arm.animation_data.action_slot = act.slots[0]
                arm.location = c.gl((i % 6) * 0.95, 0, (i // 6) * 2.3 + row * 1.1)
        bpy.context.scene.frame_set(4)
        c.setup_render(res=1500, transparent=False)
        c.frame_camera(margin=0.8, yaw=14.0, pitch=38.0)
        bpy.context.scene.render.resolution_y = 1100
        c.render(SHEET)
        return
    with open(META) as f:
        meta = json.load(f)
    for name in FIGURES:
        if ONLY and name not in ONLY:
            continue
        c.reset()
        _, obj = build(name)
        for a in list(bpy.data.actions):
            if a.name not in KEEP_ACTIONS:
                bpy.data.actions.remove(a)
        c.export_glb(os.path.join(OUT, name + ".glb"), animations=True, vertex_colors=True)
        meta[name] = {"animations": sorted(a.name for a in bpy.data.actions), "height": 1.0}
        print("BUILT", name, "tris", sum(len(p.vertices) - 2 for p in obj.data.polygons), meta[name]["animations"])
    with open(META, "w") as f:
        json.dump(meta, f, indent=1, sort_keys=True)


main()
