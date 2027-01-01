"""Soldiers and vehicles of the later ages (built and exported by figures.py).

The soldiers share the skeleton and the body parts of the medieval ones, so hats, packs and weapons are part of the
skinned model and follow every move. Blue stays the colour of the owner: the game turns it crimson for an enemy.

Weapons lie along +z in the right hand. With the arm hanging down, the model's +x side of the hand is up: sights go
to +x and magazines to -x.
"""
from kit import *  # noqa: F401,F403

WHITE, LINEN = 0xEDEEF2, 0xDCD6C6
STEEL_G, GUN, GUN_L = 0xC6D0DC, 0x3A404C, 0x5A6272
BRASS = 0xE0AC46
CLOTH = 0x3F6FB8
PEARL, PEARL_D = 0xF0F3FA, 0xB9C4DA
CYAN = 0x66E6FF
HAND = -0.345


def setup(f):
    """Takes the body parts from figures.py (which imports this file)."""
    global legs, torso, arms, pads, head, dome, cape, squash, SKIN, LEATHER, LEATHER_D
    legs, torso, arms, pads, head, dome, cape, squash = f["legs"], f["torso"], f["arms"], f["pads"], f["head"], f["dome"], f["cape"], f["squash"]
    SKIN, LEATHER, LEATHER_D = f["SKIN"], f["LEATHER"], f["LEATHER_D"]


# ------------------------------------------------------------------ parts

def belts(k, color=WHITE, both=True):
    """Crossed straps over the chest."""
    k.bone = "torso"
    for s in (-1, 1) if both else (1,):
        k.hull([(s * a, b, z) for a, b, z in ((-0.1, 0.34, 0.075), (-0.065, 0.35, 0.075), (-0.1, 0.34, 0.1), (-0.065, 0.35, 0.1), (0.07, 0.215, 0.1), (0.105, 0.225, 0.09), (0.07, 0.215, 0.118), (0.105, 0.225, 0.108))], color)


def collar(k, color, r=0.085):
    k.bone = "torso"
    with squash(k, 0, 0, 0.004, sz=0.9):
        k.lathe([(r, 0.33), (r * 1.08, 0.37), (r * 0.86, 0.385)], color, n=12, dense=9)


def knapsack(k, color, roll=None, w=0.1, h=0.16, d=0.085):
    """Pack on the back, with a flap, straps and a rolled blanket."""
    k.bone = "torso"
    z = -0.1
    k.box(-w, 0.19, z - d, w, 0.19 + h, z + 0.02, color, bevel=0.022)
    k.box(-w * 0.94, 0.19 + h * 0.52, z - d - 0.012, w * 0.94, 0.19 + h * 1.04, z - d + 0.02, mix(color, 0x000000, 0.18), bevel=0.01)
    for sx in (-1, 1):
        k.box(sx * w * 0.5 - 0.011, 0.2, z - d - 0.02, sx * w * 0.5 + 0.011, 0.19 + h, z - d + 0.01, LEATHER_D, bevel=0.003)
        k.box(sx * w * 0.5 - 0.014, 0.245, z - d - 0.026, sx * w * 0.5 + 0.014, 0.265, z - d - 0.01, BRASS, bevel=0.003, mat=GLOSS)
    if roll:
        with k.at(0, 0.19 + h + 0.03, z - d * 0.45, roll=90):
            k.lathe([(0.0, -w * 1.15), (0.036, -w * 1.15), (0.039, 0.0), (0.036, w * 1.15), (0.0, w * 1.15)], roll, n=10, dense=9)
            for yy in (-w * 0.55, w * 0.55):
                k.lathe([(0.041, yy - 0.01), (0.041, yy + 0.01)], LEATHER_D, n=10, dense=9)


def pouches(k, color, n=2, y=0.205, z=0.1):
    k.bone = "torso"
    for i in range(n):
        x = (i - (n - 1) / 2) * 0.056
        k.box(x - 0.024, y, z - 0.006 - abs(x) * 0.18, x + 0.024, y + 0.05, z + 0.032 - abs(x) * 0.18, color, bevel=0.008)


def rifle(k, length=0.5, wood=WOOD_D, bayonet=True, scope=False, magazine=False, thick=1.0):
    """Long gun in the right hand, at the hip."""
    k.bone = "arm-right"
    x, y, t = HAND, 0.29, 0.03 * thick
    k.hull([(x + a, y + b, z) for a, b, z in ((-0.045, -t * 0.5, -0.2), (-0.045, t * 0.5, -0.2), (0.022, -t * 0.5, -0.2), (0.022, t * 0.5, -0.2), (0.014, -t * 0.45, -0.05), (0.014, t * 0.45, -0.05), (-0.018, -t * 0.45, -0.05), (-0.018, t * 0.45, -0.05))], wood)
    k.box(x - 0.018, y - t * 0.55, -0.06, x + 0.022, y + t * 0.55, 0.09, GUN_L if magazine else wood, bevel=0.006, mat=GLOSS if magazine else MATTE)
    k.beam((x - 0.002, y, 0.08), (x - 0.002, y, 0.08 + length * 0.5), t * 0.95, GUN if magazine else wood, bevel=0.007)
    k.beam((x + 0.012, y, 0.04), (x + 0.012, y, 0.1 + length * 0.86), t * 0.6, GUN, bevel=0.005, mat=GLOSS)
    k.box(x - 0.016, y - t * 0.7, 0.08 + length * 0.42, x + 0.024, y + t * 0.7, 0.1 + length * 0.42, BRASS if not magazine else GUN, bevel=0.004, mat=GLOSS)
    if magazine:
        k.hull([(x + a, y + b, z) for b in (-0.011, 0.011) for a, z in ((-0.012, 0.03), (-0.012, 0.072), (-0.085, 0.055), (-0.078, 0.1))], GUN, mat=GLOSS)
        k.box(x + 0.02, y - 0.008, -0.01, x + 0.045, y + 0.008, 0.05, GUN, bevel=0.004)
    if scope:
        k.beam((x + 0.05, y, -0.03), (x + 0.05, y, 0.13), 0.026, GUN, bevel=0.007, mat=GLOSS)
        k.box(x + 0.039, y - 0.012, 0.13, x + 0.063, y + 0.012, 0.145, 0x8FD0FF, bevel=0.003, mat=GLOSS)
        k.box(x + 0.02, y - 0.006, 0.03, x + 0.045, y + 0.006, 0.05, GUN, bevel=0.003)
    if bayonet:
        z = 0.1 + length * 0.86
        k.hull([(x + 0.012 + a, y + b, q) for a, b, q in ((0.013, 0, z - 0.03), (-0.013, 0, z - 0.03), (0, 0.006, z - 0.03), (0, -0.006, z - 0.03), (0.011, 0, z + 0.1), (-0.011, 0, z + 0.1), (0, 0, z + 0.15))], STEEL_G, mat=GLOSS)


# ------------------------------------------------------------------ gunpowder

def tricorn(k, y, r, color, trim=GOLD):
    """Three turned-up brims around a low crown."""
    k.lathe([(r * 1.02, y + r * 0.46), (r * 0.98, y + r * 0.8), (r * 0.8, y + r * 1.04), (0.0, y + r * 1.1)], color, n=14, dense=9)
    for a in (30, 150, 270):
        p, q = math.radians(a - 60), math.radians(a + 60)
        m = math.radians(a)
        o = r * 1.62
        pts = [(math.cos(p) * o, y + r * 0.56, -math.sin(p) * o), (math.cos(q) * o, y + r * 0.56, -math.sin(q) * o)]
        rim = [(math.cos(p) * o * 0.96, y + r * 0.68, -math.sin(p) * o * 0.96), (math.cos(q) * o * 0.96, y + r * 0.68, -math.sin(q) * o * 0.96), (math.cos(m) * r * 1.24, y + r * 1.0, -math.sin(m) * r * 1.24)]
        base = [(math.cos(m) * r * 1.02, y + r * 0.42, -math.sin(m) * r * 1.02), (math.cos(m) * r * 0.95, y + r * 0.9, -math.sin(m) * r * 0.95)]
        k.hull(pts + rim + base, color)
        for s in (0, 1):
            k.beam(rim[s], rim[2], 0.016, trim, bevel=0.003, mat=GLOSS)


def pike_guard():
    k = Kit(301)
    legs(k, 0x26242C, WHITE)
    torso(k, BLUE, belt=WHITE, skirt=BLUE_D)
    belts(k)
    collar(k, RED_C)
    arms(k, BLUE, SKIN, cuff=RED_C)
    y, r = head(k, SKIN, eyes=0x5A7A4A, brow=0x6A4428, mood=0.7)
    # Powdered side curls and a pigtail.
    for sx in (-1, 1):
        k.ball(r * 0.2, WHITE, sx * r * 0.98, y - r * 0.08, -r * 0.05, mat=MATTE, n=8)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.8, 0.5, -0.4), (0.5, 0.5, -1.02), (0.72, -0.4, -0.45), (0.4, -0.45, -0.98))], WHITE)
    k.beam((0, y - r * 0.3, -r * 1.0), (0, y - r * 1.25, -r * 1.12), 0.036, WHITE, bevel=0.008)
    k.box(-0.034, y - r * 0.75, -r * 1.2, 0.034, y - r * 0.55, -r * 1.0, 0x26242C, bevel=0.006)
    tricorn(k, y, r, 0x2B2A34)
    knapsack(k, LEATHER, roll=LINEN)
    # Half pike with a broad blade and a tassel.
    k.bone = "arm-right"
    x = HAND
    k.beam((x, 0.29, -0.36), (x, 0.29, 0.5), 0.032, WOOD)
    k.hull([(x + a, 0.29 + b, z) for a, b, z in ((0.07, 0, 0.58), (-0.07, 0, 0.58), (0, 0.016, 0.58), (0, -0.016, 0.58), (0.02, 0, 0.5), (-0.02, 0, 0.5), (0, 0, 0.78))], STEEL_G, mat=GLOSS)
    k.beam((x - 0.085, 0.29, 0.5), (x + 0.085, 0.29, 0.5), 0.024, BRASS, bevel=0.005, mat=GLOSS)
    k.hull([(x + a, 0.29 + b, z) for a, b, z in ((0.026, 0, 0.47), (-0.026, 0, 0.47), (0, 0.026, 0.47), (0, -0.026, 0.47), (0.034, 0, 0.39), (-0.034, 0, 0.39), (0, 0.034, 0.39), (0, -0.034, 0.39))], BLUE_L)
    return k


def sharpshooter():
    k = Kit(302)
    legs(k, LEATHER_D, 0xC9BFA6)
    torso(k, BLUE, belt=LEATHER_D, skirt=BLUE_D)
    belts(k, LEATHER, both=False)
    collar(k, GOLD)
    arms(k, BLUE, SKIN, cuff=GOLD)
    y, r = head(k, SKIN, eyes=0x4A7AA8, brow=0x3A2618, beard=None, mood=0.6)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.95, 0.5, 0.1), (0.95, -0.25, 0.05), (0.5, 0.45, -1.02), (0.5, -0.5, -1.0), (0.9, 0.45, -0.5), (0.85, -0.45, -0.5))], 0x4A3020)
    # Shako: a tall felt cap with a brass plate, a peak and a plume.
    k.lathe([(r * 1.04, y + r * 0.4), (r * 1.0, y + r * 0.5), (r * 0.96, y + r * 1.3), (r * 1.06, y + r * 1.48), (r * 0.9, y + r * 1.53), (0, y + r * 1.55)], 0x2B2E3E, n=16, dense=9)
    k.lathe([(r * 1.06, y + r * 0.42), (r * 1.05, y + r * 0.56)], GOLD, n=16, mat=GLOSS)
    k.lathe([(r * 1.07, y + r * 1.34), (r * 1.1, y + r * 1.46)], GOLD, n=16, mat=GLOSS)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.7, 0.46, 0.7), (0.66, 0.4, 0.72), (0.5, 0.3, 1.34), (0.5, 0.36, 1.36), (0.0, 0.3, 1.48), (0.0, 0.36, 1.5), (0.0, 0.5, 0.95))], 0x1E1C24, mat=GLOSS)
    k.hull([(x * r, y + r * b, r * (0.96 + d)) for x, b in ((0, 1.22), (0.26, 1.05), (0.2, 0.72), (0, 0.6), (-0.2, 0.72), (-0.26, 1.05)) for d in (0, 0.1)], BRASS, mat=GLOSS)
    k.hull([(a, y + r * b, r * d) for a in (-0.026, 0.026) for b, d in ((1.45, 0.72), (1.45, 0.98), (2.0, 0.66), (2.06, 0.9), (1.9, 1.06))], WHITE)
    k.bone = "torso"
    k.box(0.07, 0.15, -0.12, 0.17, 0.235, -0.03, 0x26242C, bevel=0.012)
    rifle(k, 0.62, scope=False)
    return k


def dragoon():
    k = Kit(303)
    legs(k, 0x26242C, WHITE, thick=1.12)
    torso(k, STEEL_G, belt=GOLD_D, wide=1.12, skirt=BLUE)
    k.bone = "torso"
    k.hull([(x, yy, z) for x, yy in ((0, 0.34), (0.05, 0.3), (0.035, 0.25), (-0.035, 0.25), (-0.05, 0.3)) for z in (0.085, 0.114)], BRASS, mat=GLOSS)
    collar(k, RED_C)
    arms(k, BLUE, WHITE, cuff=WHITE, thick=1.1)
    pads(k, BRASS, RED_C, r=0.086)
    cape(k, BLUE)
    y, r = head(k, SKIN, eyes=0x4A5A78, brow=0x4A2E1A, beard=0x5A3820, mood=0.85)
    # Crested brass helmet with a black mane.
    dome(k, y, r, BRASS, low=0.4)
    k.lathe([(r + 0.02, y + r * 0.38), (r + 0.03, y + r * 0.44), (r + 0.026, y + r * 0.62)], 0x3A2A20, n=16, dense=9)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.7, 0.46, 0.78), (0.5, 0.36, 1.32), (0.5, 0.42, 1.34), (0.0, 0.36, 1.45), (0.0, 0.42, 1.47), (0.0, 0.55, 1.0))], BRASS, mat=GLOSS)
    k.hull([(d, y + r * b, r * z) for d in (-0.016, 0.016) for b, z in ((0.9, 0.75), (1.42, 0.6), (1.5, 0.2), (1.36, -0.5), (0.9, -0.85))], BRASS, mat=GLOSS)
    k.hull([(d, y + r * b, r * z) for d in (-0.034, 0.034) for b, z in ((1.3, 0.66), (1.68, 0.56), (1.78, 0.0), (1.5, -0.75), (1.1, -0.95), (1.15, -0.3))], 0x26222A)
    k.hull([(d, y + r * b, r * z) for d in (-0.03, 0.03) for b, z in ((1.4, -0.7), (1.0, -0.85), (0.2, -1.5), (-0.5, -1.45), (-0.5, -1.2), (0.1, -1.1))], 0x26222A)
    # Sabre.
    k.bone = "arm-right"
    x = HAND
    k.beam((x, 0.29, -0.07), (x, 0.29, 0.08), 0.03, 0x26242C)
    k.hull([(x + a, 0.29 + b, z) for b in (-0.016, 0.016) for a, z in ((-0.05, 0.085), (0.04, 0.085), (0.04, 0.1), (-0.05, 0.1))], BRASS, mat=GLOSS)
    k.beam((x - 0.045, 0.29, 0.09), (x - 0.045, 0.29, -0.06), 0.014, BRASS, bevel=0.003, mat=GLOSS)
    for a0, z0, a1, z1 in ((0.0, 0.1, 0.012, 0.3), (0.012, 0.3, 0.05, 0.5)):
        k.hull([(x + a + e, 0.29 + b, z) for a, z in ((a0, z0), (a1, z1)) for e, b in ((0.028, 0.0), (-0.024, 0.007), (-0.024, -0.007))] + ([(x + 0.095, 0.29, 0.58)] if z1 == 0.5 else []), STEEL_G, mat=GLOSS)
    return k


# ------------------------------------------------------------------ industrial

def trench_infantry():
    k = Kit(311)
    legs(k, LEATHER_D, 0x6A7486)
    # Puttees.
    for sx, bone in ((1, "leg-left"), (-1, "leg-right")):
        k.bone = bone
        for i in range(3):
            with squash(k, sx * 0.08, 0, 0.005, sz=1.12):
                k.lathe([(0.061, 0.125 + i * 0.022), (0.066, 0.135 + i * 0.022), (0.061, 0.145 + i * 0.022)], 0xA8A48E, n=10, dense=9)
    torso(k, CLOTH, belt=LEATHER_D, skirt=mix(CLOTH, 0x101828, 0.25), buckle=BRASS)
    belts(k, LEATHER, both=True)
    collar(k, mix(CLOTH, 0x101828, 0.3), r=0.095)
    pouches(k, LEATHER, n=4)
    # Gas mask case on the chest.
    k.box(-0.055, 0.245, 0.085, 0.055, 0.32, 0.135, 0xB9AD86, bevel=0.01)
    k.box(-0.058, 0.295, 0.083, 0.058, 0.325, 0.142, 0x9A8E68, bevel=0.006)
    arms(k, CLOTH, SKIN, cuff=mix(CLOTH, 0x101828, 0.3))
    y, r = head(k, SKIN, eyes=0x5A6A7A, brow=0x5A3A20, mood=0.8)
    for sx in (-1, 1):
        # Moustache and chin strap.
        k.hull([(sx * r * a, y - r * 0.34 + r * b, r * d) for a, b, d in ((0.0, 0.06, 1.06), (0.0, -0.05, 1.04), (0.26, 0.04, 1.02), (0.44, -0.1, 0.9), (0.24, -0.06, 1.0), (0.1, 0.0, 0.92))], 0x6A4424)
        k.hull([(sx * r * a, y + r * b, r * d) for a, b, d in ((1.01, 0.42, 0.14), (1.01, 0.42, 0.04), (0.9, -0.42, 0.42), (0.88, -0.48, 0.3), (0.5, -0.9, 0.62), (0.48, -0.95, 0.5), (0.93, 0.4, 0.1), (0.8, -0.4, 0.32))], LEATHER_D)
    # Steel helmet: a shallow bowl with a wide brim.
    k.lathe([(r * 1.46, y + r * 0.34), (r * 1.48, y + r * 0.38), (r * 1.12, y + r * 0.56), (r * 1.0, y + r * 0.84), (r * 0.66, y + r * 1.1), (0.0, y + r * 1.19)], 0x5C7C9C, n=18, mat=GLOSS, dense=9)
    k.lathe([(r * 1.475, y + r * 0.335), (r * 1.5, y + r * 0.36), (r * 1.475, y + r * 0.385)], 0x3E566E, n=18, dense=9)
    k.lathe([(r * 1.14, y + r * 0.55), (r * 1.08, y + r * 0.68)], BLUE, n=18, dense=9)
    knapsack(k, 0x8A8060, roll=0x6A7486)
    # Spade on the pack.
    k.beam((0.12, 0.2, -0.17), (0.12, 0.42, -0.17), 0.018, WOOD)
    k.hull([(0.12 + a, b, -0.17 + d) for d in (-0.008, 0.008) for a, b in ((-0.035, 0.42), (0.035, 0.42), (0.035, 0.49), (0.0, 0.53), (-0.035, 0.49))], 0x6A7484, mat=GLOSS)
    rifle(k, 0.5)
    return k


def marksman():
    k = Kit(312)
    legs(k, LEATHER_D, 0x7A6E58)
    torso(k, 0x6E5A42, belt=LEATHER_D, skirt=0x5E4C38, buckle=BRASS)
    # Long leather coat open over a blue waistcoat, and a scarf in the wind.
    k.bone = "torso"
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.05, 0.345, 0.07), (0.05, 0.345, 0.098), (0.04, 0.23, 0.1), (0.04, 0.23, 0.118))], BLUE)
    for i in range(3):
        k.ball(0.009, BRASS, 0, 0.255 + i * 0.03, 0.115 - i * 0.006, n=6)
    belts(k, LEATHER, both=False)
    collar(k, BLUE, r=0.105)
    k.hull([(x, b, z) for x in (0.02, 0.09) for b, z in ((0.37, -0.08), (0.34, -0.11), (0.2, -0.24), (0.18, -0.21))], BLUE_L)
    arms(k, 0x6E5A42, 0x4A3828, cuff=0x5E4C38)
    y, r = head(k, SKIN, eyes=0x3A6A4A, brow=0x8A4A22, beard=0x9A5426, mood=0.65)
    # Flat peaked cap and brass goggles above the peak.
    k.lathe([(r * 1.05, y + r * 0.42), (r * 1.06, y + r * 0.58), (r * 1.16, y + r * 0.78), (r * 1.02, y + r * 0.96), (0.0, y + r * 1.06)], BLUE_D, n=16, dense=9)
    k.lathe([(r * 1.07, y + r * 0.44), (r * 1.08, y + r * 0.58)], LEATHER_D, n=16)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.72, 0.46, 0.75), (0.5, 0.3, 1.34), (0.5, 0.37, 1.36), (0.0, 0.3, 1.48), (0.0, 0.37, 1.5), (0.0, 0.5, 1.0))], 0x26242C, mat=GLOSS)
    for sx in (-1, 1):
        with k.at(sx * r * 0.36, y + r * 0.66, r * 1.04, pitch=70):
            k.lathe([(r * 0.27, -0.02), (r * 0.27, 0.022), (r * 0.2, 0.026)], BRASS, n=10, mat=GLOSS, dense=9)
            k.lathe([(r * 0.2, 0.02), (0.0, 0.032)], 0x8FD8F0, n=10, mat=GLOSS, dense=9)
    k.bone = "torso"
    with k.at(0.06, 0.2, -0.13, roll=-16):
        k.lathe([(0.04, 0), (0.04, 0.17), (0.03, 0.19), (0, 0.195)], LEATHER, n=10, dense=9)
    rifle(k, 0.66, wood=WOOD, bayonet=False, scope=True)
    return k


# ------------------------------------------------------------------ modern

def tactical(k, seed_color):
    """Plate carrier with pouches, and knee pads."""
    k.bone = "torso"
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.075, 0.35, 0.04), (0.075, 0.345, 0.095), (0.11, 0.3, 0.09), (0.112, 0.225, 0.085), (0.1, 0.22, 0.118), (0.09, 0.32, 0.11))], seed_color)
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.075, 0.35, -0.03), (0.08, 0.345, -0.105), (0.11, 0.22, -0.08), (0.1, 0.22, -0.125))], seed_color)
    for i in range(3):
        x = (i - 1) * 0.062
        k.box(x - 0.026, 0.2, 0.1, x + 0.026, 0.268, 0.142, mix(seed_color, 0xFFFFFF, 0.14), bevel=0.008)
        k.box(x - 0.027, 0.25, 0.098, x + 0.027, 0.275, 0.147, mix(seed_color, 0x000000, 0.2), bevel=0.005)
    k.box(0.03, 0.3, 0.1, 0.085, 0.325, 0.116, BLUE_L, bevel=0.003)
    for sx, bone in ((1, "leg-left"), (-1, "leg-right")):
        k.bone = bone
        k.hull([(sx * 0.08 + a, b, z) for a in (-0.04, 0.04) for b, z in ((0.12, 0.05), (0.19, 0.05), (0.13, 0.082), (0.18, 0.082))], 0x3A4250, mat=GLOSS)


def assault_infantry():
    k = Kit(321)
    legs(k, 0x3A3E48, CLOTH)
    torso(k, CLOTH, belt=0x3A4250, buckle=0x59616E, skirt=None)
    with squash(k, 0, 0, 0.004, sz=0.8):
        k.bone = "torso"
        k.lathe([(0.115, 0.15), (0.135, 0.17), (0.135, 0.2)], mix(CLOTH, 0x101828, 0.2), n=14, dense=9)
    tactical(k, 0x46586E)
    arms(k, CLOTH, 0x3A3E48, cuff=mix(CLOTH, 0x101828, 0.3))
    pads(k, 0x46586E, None, r=0.072)
    y, r = head(k, SKIN, eyes=0x4A6A4A, brow=0x3A2418, mood=0.9)
    # Combat helmet with a cover band, goggles and a headset.
    k.lathe([(r * 1.1, y + r * 0.34), (r * 1.13, y + r * 0.5), (r * 1.02, y + r * 0.9), (r * 0.66, y + r * 1.16), (0.0, y + r * 1.25)], BLUE_D, n=18, dense=9)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((1.1, 0.45, 0.05), (1.06, -0.18, -0.1), (1.05, -0.15, -0.55), (0.55, 0.0, -1.1), (0.95, 0.5, -0.62), (0.5, 0.6, -1.06), (0.96, 0.4, 0.05), (0.92, -0.1, -0.1))], BLUE_D)
    k.lathe([(r * 1.14, y + r * 0.46), (r * 1.13, y + r * 0.6)], 0x2C3442, n=18)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.66, 0.86, 0.72), (0.74, 0.56, 0.8), (0.0, 0.9, 1.0), (0.0, 0.54, 1.14), (0.4, 0.54, 1.08), (0.4, 0.88, 0.94))], 0x2C3442)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.56, 0.82, 0.84), (0.6, 0.62, 0.92), (0.0, 0.84, 1.08), (0.0, 0.6, 1.19), (0.3, 0.62, 1.12))], 0x7FD4F2, mat=GLOSS)
    k.ball(r * 0.24, 0x2C3442, r * 1.04, y - r * 0.05, 0.0, n=8)
    k.beam((r * 1.02, y - r * 0.14, r * 0.1), (r * 0.5, y - r * 0.56, r * 0.98), 0.014, 0x2C3442, bevel=0.003)
    knapsack(k, 0x46586E, w=0.095, h=0.17, d=0.09)
    k.box(0.05, 0.3, -0.2, 0.1, 0.4, -0.15, 0x2C3442, bevel=0.006)
    k.beam((0.085, 0.39, -0.175), (0.1, 0.72, -0.2), 0.011, 0x20242C, bevel=0.002)
    rifle(k, 0.42, wood=GUN, bayonet=False, scope=True, magazine=True, thick=1.15)
    return k


def drone(k, x, y, z, s=1.0):
    """A small quadcopter."""
    with k.at(x, y, z, yaw=45, s=s):
        k.box(-0.045, -0.014, -0.045, 0.045, 0.022, 0.045, PEARL, bevel=0.012, mat=GLOSS)
        for i in range(4):
            with k.at(yaw=i * 90):
                k.beam((0, 0.004, 0.03), (0, 0.012, 0.115), 0.015, 0x2C3442, bevel=0.003)
                with k.at(0, 0.02, 0.118):
                    k.lathe([(0.012, -0.014), (0.012, 0.012)], BLUE_L, n=6, mat=GLOSS)
                    k.lathe([(0.0, 0.009), (0.052, 0.01), (0.052, 0.013), (0.0, 0.014)], 0xA9B8CC, n=10, dense=9)
    k.ball(0.018 * s, CYAN, x, y - 0.012 * s, z + 0.05 * s, mat=FROST, n=8)


def drone_operator():
    k = Kit(322)
    legs(k, 0x3A3E48, 0x7C8470)
    torso(k, BLUE, belt=0x3A4250, buckle=0x59616E)
    with squash(k, 0, 0, 0.004, sz=0.8):
        k.bone = "torso"
        k.lathe([(0.115, 0.15), (0.135, 0.17), (0.135, 0.2)], 0x6A725E, n=14, dense=9)
    tactical(k, 0x6A725E)
    arms(k, BLUE, SKIN, cuff=0x3A4250)
    y, r = head(k, SKIN, eyes=0x3A6A9A, brow=0x7A4A22, mood=0.3)
    # Cap worn with a big headset.
    dome(k, y, r, BLUE_D, mat=MATTE, low=0.46)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.74, 0.5, 0.74), (0.62, 0.42, 1.44), (0.62, 0.48, 1.46), (0.0, 0.46, 1.6), (0.0, 0.52, 1.6), (0.0, 0.62, 1.0))], BLUE_D)
    k.hull([(x * r, y + r * b, r * (1.0 + d)) for x, b in ((0, 0.92), (0.17, 0.76), (0, 0.6), (-0.17, 0.76)) for d in (0, 0.07)], WHITE)
    with k.at(0, y, 0, pitch=90):
        k.sector(r * 1.12, r * 1.24, -195, 15, -0.016, 0.016, 0x2C3442, steps=10)
    for sx in (-1, 1):
        with k.at(sx * r * 1.0, y + r * 0.02, 0, roll=90):
            k.lathe([(r * 0.3, -0.03), (r * 0.33, 0.0), (r * 0.3, 0.03)], 0x2C3442, n=10, dense=9)
            k.lathe([(r * 0.16, -0.036), (r * 0.16, 0.036)], CYAN, n=8, mat=FROST)
    k.beam((-r * 1.02, y - r * 0.1, r * 0.12), (-r * 0.45, y - r * 0.56, r * 1.0), 0.014, 0x2C3442, bevel=0.003)
    # Launch frame on the back with a drone ready to start.
    k.bone = "torso"
    k.box(-0.085, 0.19, -0.18, 0.085, 0.36, -0.09, 0x4A5260, bevel=0.018)
    for sx in (-1, 1):
        k.beam((sx * 0.06, 0.34, -0.14), (sx * 0.06, 0.78, -0.24), 0.016, 0x2C3442, bevel=0.003)
    drone(k, 0, 0.82, -0.25, 1.25)
    rifle(k, 0.36, wood=GUN, bayonet=False, scope=True, magazine=True, thick=1.1)
    return k


# ------------------------------------------------------------------ cyber

def powered(k, heavy=True):
    """White shell armour over a dark suit, with light in the seams."""
    suit = 0x2A3552
    legs(k, PEARL, suit, thick=1.06)
    for sx, bone in ((1, "leg-left"), (-1, "leg-right")):
        k.bone = bone
        k.hull([(sx * 0.08 + a, b, z) for a in (-0.05, 0.05) for b, z in ((0.11, 0.03), (0.2, 0.03), (0.1, 0.075), (0.16, 0.088), (0.205, 0.07))], PEARL, mat=GLOSS)
    torso(k, suit, belt=PEARL_D, buckle=CYAN)
    k.bone = "torso"
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.06, 0.355, 0.05), (0.11, 0.335, 0.055), (0.125, 0.29, 0.07), (0.07, 0.245, 0.11), (0.05, 0.345, 0.1), (0.115, 0.295, 0.1), (0.02, 0.24, 0.125), (0.02, 0.33, 0.125))], PEARL, mat=GLOSS)
    k.hull([(x, b, z) for x, b in ((0, 0.325), (0.03, 0.295), (0, 0.255), (-0.03, 0.295)) for z in (0.11, 0.137)], CYAN, mat=FROST)
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.1, 0.345, -0.05), (0.11, 0.24, -0.06), (0.075, 0.35, -0.13), (0.07, 0.21, -0.135))], BLUE, mat=GLOSS)
    with squash(k, 0, 0, 0.004, sz=0.8):
        k.lathe([(0.15, 0.13), (0.14, 0.18), (0.13, 0.19)], BLUE, n=14, dense=9)
    arms(k, suit, PEARL_D, cuff=PEARL, thick=1.05)
    pads(k, PEARL, BLUE, r=0.094 if heavy else 0.078)


def visor(k, y, r, color=CYAN, single=False):
    """Closed helmet: a smooth white shell with a band of light for a face."""
    k.lathe([(0.0, y - r * 0.98), (r * 0.66, y - r * 0.9), (r * 0.98, y - r * 0.45), (r * 1.07, y + r * 0.05), (r * 1.02, y + r * 0.5), (r * 0.74, y + r * 0.9), (r * 0.36, y + r * 1.08), (0.0, y + r * 1.12)], PEARL, n=18, mat=GLOSS, dense=9)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.0, 0.42, 1.06), (0.0, -0.28, 1.12), (0.62, 0.4, 0.86), (0.56, -0.24, 0.94), (0.96, 0.3, 0.45), (0.9, 0.0, 0.5), (0.5, 0.2, 0.6))], 0x16203A, mat=GLOSS)
    if single:
        with k.at(r * 0.36, y + r * 0.2, r * 0.96, pitch=84):
            k.lathe([(r * 0.3, -0.01), (r * 0.3, 0.03), (r * 0.22, 0.036)], PEARL_D, n=12, mat=GLOSS, dense=9)
            k.lathe([(r * 0.21, 0.02), (0.0, 0.05)], color, n=10, mat=FROST, dense=9)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.0, 0.2, 1.14), (0.0, 0.02, 1.16), (0.58, 0.2, 0.98), (0.56, 0.06, 1.0), (0.9, 0.22, 0.58), (0.88, 0.12, 0.58), (0.0, 0.1, 1.0))], color, mat=FROST)


def cyber_vanguard():
    k = Kit(331)
    powered(k)
    k.bone = "head"
    r = 0.185
    y = 0.345 + r * 0.95
    visor(k, y, r)
    # Blue crest and ear pods.
    k.hull([(d, y + r * b, r * z) for d in (-0.02, 0.02) for b, z in ((0.85, 0.66), (1.2, 0.42), (1.4, -0.35), (1.12, -0.85), (0.7, -0.9))], BLUE, mat=GLOSS)
    for sx in (-1, 1):
        with k.at(sx * r * 1.04, y, -0.01, roll=90):
            k.lathe([(r * 0.3, -0.022), (r * 0.24, 0.022)], PEARL_D, n=10, mat=GLOSS)
        k.hull([(sx * (r * 1.08 + a), y + b, -0.02 + d) for a, b, d in ((0.0, 0.02, 0), (0.025, 0.0, 0), (0.0, 0.0, 0.03), (0.0, 0.0, -0.03), (0.03, 0.17, -0.05))], BLUE, mat=GLOSS)
    # Energy blade.
    k.bone = "arm-right"
    x = HAND
    k.beam((x, 0.29, -0.09), (x, 0.29, 0.1), 0.036, 0x2A3552, bevel=0.008)
    k.box(x - 0.05, 0.268, 0.085, x + 0.05, 0.312, 0.118, PEARL, bevel=0.01, mat=GLOSS)
    k.hull([(x + a, 0.29 + b, z) for a, b, z in ((0.034, 0, 0.11), (-0.034, 0, 0.11), (0, 0.014, 0.11), (0, -0.014, 0.11), (0.03, 0, 0.44), (-0.03, 0, 0.44), (0, 0.012, 0.44), (0, -0.012, 0.44), (-0.02, 0, 0.56))], CYAN, mat=FROST)
    # Shield of hard light in a white frame.
    k.bone = "arm-left"
    ring = ((0, 0.2), (0.125, 0.12), (0.125, -0.08), (0, -0.2), (-0.125, -0.08), (-0.125, 0.12))
    at = lambda a, b, s, z: (0.3 + b * s, 0.29 + a * s, z)
    k.hull([at(a, b, 1.0, z) for a, b in ring for z in (0.085, 0.105)], PEARL, mat=GLOSS)
    k.hull([at(a, b, 0.84, z) for a, b in ring for z in (0.1, 0.118)], BLUE, mat=GLOSS)
    k.hull([at(a, b, 0.46, z) for a, b in ring for z in (0.11, 0.135)], CYAN, mat=FROST)
    return k


def plasma_sniper():
    k = Kit(332)
    powered(k, heavy=False)
    cape(k, BLUE, trim=PEARL, w=0.115, low=0.1)
    k.bone = "head"
    r = 0.18
    y = 0.345 + r * 0.95
    visor(k, y, r, single=True)
    # Hood over the shell.
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.0, 1.36, 0.55), (0.78, 1.12, 0.5), (1.24, 0.45, 0.3), (1.16, -0.5, 0.05), (0.84, -0.9, -0.4), (0.0, 1.34, -0.6), (0.5, 1.3, -0.3), (0.98, 0.6, -0.85), (0.0, 0.3, -1.32), (0.5, -0.8, -1.0))], BLUE)
    # Plasma rifle: white shell, coils of light and a long open muzzle.
    k.bone = "arm-right"
    x = HAND
    k.hull([(x + a, 0.29 + b, z) for b in (-0.017, 0.017) for a, z in ((0.02, -0.2), (-0.045, -0.2), (0.025, 0.14), (-0.022, 0.14), (0.034, 0.0))], PEARL, mat=GLOSS)
    k.beam((x + 0.004, 0.29, 0.1), (x + 0.004, 0.29, 0.56), 0.024, 0x2A3552, bevel=0.005)
    for i in range(4):
        z = 0.18 + i * 0.085
        k.box(x - 0.022, 0.264, z, x + 0.03, 0.316, z + 0.03, CYAN if i % 2 else PEARL, bevel=0.007, mat=FROST if i % 2 else GLOSS)
    for s in (-1, 1):
        k.hull([(x + 0.004 + s * a, 0.29 + b, z) for b in (-0.009, 0.009) for a, z in ((0.014, 0.5), (0.034, 0.5), (0.016, 0.68), (0.028, 0.66))], PEARL, mat=GLOSS)
    k.ball(0.018, CYAN, x + 0.004, 0.29, 0.58, mat=FROST, n=8)
    k.beam((x + 0.058, 0.29, -0.04), (x + 0.058, 0.29, 0.1), 0.028, PEARL_D, bevel=0.007, mat=GLOSS)
    k.box(x + 0.047, 0.279, 0.1, x + 0.07, 0.301, 0.114, CYAN, bevel=0.003, mat=FROST)
    return k


# ------------------------------------------------------------------ vehicles (no skeleton, front at +z)

def track(k, x, w, line, color, tread, wheels=(), cover=None):
    """A caterpillar band along the closed polygon `line` of (z, y) points, with cleats and road wheels."""
    for i in range(len(line)):
        (z0, y0), (z1, y1) = line[i], line[(i + 1) % len(line)]
        long = math.hypot(z1 - z0, y1 - y0)
        n = max(1, round(long / 0.062))
        for j in range(n):
            f0, f1 = (j + 0.14) / n, (j + 0.86) / n
            a, b = (x, y0 + (y1 - y0) * f0, z0 + (z1 - z0) * f0), (x, y0 + (y1 - y0) * f1, z0 + (z1 - z0) * f1)
            k.beam(a, b, w, tread, h=0.034, bevel=0.003)
    cy, cz = sum(p[1] for p in line) / len(line), sum(p[0] for p in line) / len(line)
    k.hull([(x + sx * w * 0.36, cy + (yy - cy) * 0.97, cz + (z - cz) * 0.98) for sx in (-1, 1) for z, yy in line], color)
    for z, yy, r in wheels:
        for sx in (-1, 1):
            with k.at(x + sx * w * 0.36, yy, z, roll=90):
                k.lathe([(r, -0.018), (r, 0.018)], mix(color, 0xFFFFFF, 0.16), n=12)
                k.lathe([(r * 0.62, -0.026), (r * 0.62, 0.026)], mix(color, 0x000000, 0.25), n=12)
                k.lathe([(r * 0.28, -0.034), (r * 0.28, 0.034)], BRASS, n=8, mat=GLOSS)


def rivets(k, points, color, r=0.011):
    for p in points:
        k.ball(r, color, *p, n=5)


def cannon(k, x, y, z, length, r, color=GUN, brake=True, pitch=86):
    with k.at(x, y, z, pitch=pitch):
        k.lathe([(r * 1.7, -0.02), (r * 1.55, 0.06), (r * 1.15, 0.09), (r, length * 0.75), (r, length)], color, n=12, mat=GLOSS, dense=9)
        if brake:
            k.lathe([(r * 1.5, length - 0.06), (r * 1.5, length + 0.02), (r * 0.9, length + 0.022)], mix(color, 0x000000, 0.2), n=12, mat=GLOSS, dense=9)
        k.lathe([(r * 0.72, length + 0.015), (r * 0.7, length + 0.026)], 0x14161E, n=10)


def landship():
    """A rhomboid of riveted steel crawling on tracks that run around the whole hull."""
    k = Kit(341)
    hull, dark = 0x6E86A8, 0x4A5668
    line = [(-0.42, 0.02), (0.3, 0.02), (0.6, 0.3), (0.52, 0.42), (-0.3, 0.42), (-0.6, 0.2), (-0.58, 0.1)]
    for sx in (-1, 1):
        track(k, sx * 0.35, 0.15, line, dark, 0x343A46)
        # Sponson with a short gun.
        k.hull([(sx * a, b, z) for a, b, z in ((0.4, 0.13, -0.2), (0.4, 0.34, -0.2), (0.4, 0.13, 0.2), (0.4, 0.34, 0.2), (0.53, 0.15, -0.1), (0.53, 0.33, -0.1), (0.53, 0.15, 0.1), (0.53, 0.33, 0.1))], hull)
        cannon(k, sx * 0.485, 0.24, 0.1, 0.24, 0.026)
        rivets(k, [(sx * 0.535, 0.17 + 0.07 * i, z) for i in range(3) for z in (-0.08, 0.08)], BRASS)
    k.box(-0.28, 0.1, -0.5, 0.28, 0.44, 0.4, hull, bevel=0.03)
    k.hull([(sx * 0.27, b, z) for sx in (-1, 1) for b, z in ((0.14, 0.38), (0.42, 0.38), (0.2, 0.54), (0.34, 0.5))], hull)
    # Command cabin with vision slits, a blue band and a hatch.
    k.box(-0.19, 0.42, 0.06, 0.19, 0.62, 0.38, mix(hull, 0xFFFFFF, 0.1), bevel=0.025, top=0.92)
    k.box(-0.2, 0.445, 0.05, 0.2, 0.485, 0.39, BLUE, bevel=0.008)
    for sx in (-1, 1):
        k.box(sx * 0.09 - 0.05, 0.525, 0.365, sx * 0.09 + 0.05, 0.56, 0.385, 0x14161E, bevel=0.004)
        k.box(sx * 0.09 - 0.055, 0.56, 0.36, sx * 0.09 + 0.055, 0.575, 0.41, hull, bevel=0.004)
    with k.at(0, 0.61, 0.2):
        k.lathe([(0.09, 0), (0.09, 0.03), (0.07, 0.045), (0, 0.05)], dark, n=14, mat=GLOSS, dense=9)
    cannon(k, 0, 0.3, 0.46, 0.3, 0.036)
    # Boiler deck: slatted vents, chimneys with brass rings and a flag.
    for i in range(5):
        k.box(-0.19, 0.435, -0.4 + i * 0.078, 0.19, 0.458, -0.355 + i * 0.078, dark, bevel=0.005)
    for sx in (-1, 1):
        with k.at(sx * 0.12, 0.43, -0.44):
            k.lathe([(0.046, 0), (0.04, 0.2), (0.052, 0.21), (0.052, 0.25), (0.034, 0.252)], 0x3E4450, n=10, mat=GLOSS, dense=9)
            k.lathe([(0.047, 0.08), (0.046, 0.11)], BRASS, n=10, mat=GLOSS)
    k.flag(0.17, 0.44, 0.86, -0.02, w=0.2, h=0.13)
    rivets(k, [(sx * 0.27, 0.43, -0.44 + i * 0.1) for sx in (-1, 1) for i in range(5)] + [(-0.2 + i * 0.1, 0.22, 0.525) for i in range(5)], BRASS)
    k.box(-0.24, 0.17, -0.57, 0.24, 0.33, -0.49, 0x8A6A44, bevel=0.02)
    return k


def battle_tank():
    """Low wedge hull, skirts over the tracks, and a long gun on a faceted turret."""
    k = Kit(342)
    hull, dark = 0x5E7696, 0x36404E
    line = [(-0.44, 0.02), (0.38, 0.02), (0.56, 0.14), (0.54, 0.22), (-0.52, 0.22), (-0.58, 0.14)]
    for sx in (-1, 1):
        track(k, sx * 0.34, 0.15, line, dark, 0x2A303A, wheels=[(-0.38 + i * 0.165, 0.085, 0.068) for i in range(6)])
        # Side skirts in plates.
        for i in range(4):
            z = -0.5 + i * 0.25
            k.hull([(sx * a, b, q) for a, b in ((0.405, 0.27), (0.43, 0.26), (0.44, 0.14), (0.42, 0.135)) for q in (z + 0.006, z + 0.24)], mix(hull, 0xFFFFFF, 0.06 * (i % 2)))
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.27, 0.07, 0.42), (0.27, 0.07, -0.5), (0.41, 0.24, 0.48), (0.3, 0.2, 0.66), (0.41, 0.3, 0.3), (0.41, 0.32, -0.54), (0.38, 0.2, -0.6))], hull)
    k.box(-0.3, 0.3, -0.53, 0.3, 0.335, -0.22, dark, bevel=0.01)
    for i in range(6):
        k.box(-0.26, 0.33, -0.5 + i * 0.045, 0.26, 0.345, -0.48 + i * 0.045, mix(hull, 0x000000, 0.1), bevel=0.003)
    for sx in (-1, 1):
        k.box(sx * 0.3 - 0.035, 0.245, 0.5, sx * 0.3 + 0.035, 0.285, 0.545, 0xFFF0C0, bevel=0.008, mat=GLOSS)
        k.beam((sx * 0.13, 0.245, 0.62), (sx * 0.19, 0.285, 0.55), 0.02, 0xC8D0DA, bevel=0.004)
    # Turret.
    k.lathe([(0.24, 0.29), (0.23, 0.345)], dark, n=18)
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.13, 0.35, 0.32), (0.29, 0.34, 0.06), (0.28, 0.34, -0.3), (0.1, 0.46, 0.24), (0.22, 0.52, 0.0), (0.22, 0.52, -0.26), (0.24, 0.42, -0.36))], mix(hull, 0xFFFFFF, 0.08))
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.235, 0.515, -0.03), (0.225, 0.525, -0.03), (0.295, 0.355, 0.0), (0.235, 0.515, -0.1), (0.295, 0.35, -0.07), (0.225, 0.525, -0.1))], BLUE)
    k.box(-0.075, 0.37, 0.24, 0.075, 0.47, 0.36, dark, bevel=0.018)
    cannon(k, 0, 0.42, 0.34, 0.5, 0.03, color=0x4C586A, pitch=88)
    with k.at(0, 0.42, 0.6, pitch=88):
        k.lathe([(0.036, 0), (0.042, 0.02), (0.042, 0.09), (0.036, 0.11)], dark, n=12, dense=9)
    # Hatches, machine gun, stowage and an aerial.
    with k.at(0.1, 0.515, -0.1):
        k.lathe([(0.075, 0), (0.075, 0.035), (0.06, 0.045), (0, 0.048)], dark, n=14, dense=9)
    k.beam((0.1, 0.59, -0.1), (0.1, 0.61, 0.16), 0.022, GUN, bevel=0.005, mat=GLOSS)
    k.beam((0.1, 0.55, -0.09), (0.1, 0.6, -0.07), 0.026, GUN, bevel=0.005)
    k.box(-0.17, 0.515, -0.04, -0.07, 0.575, 0.05, dark, bevel=0.012)
    k.box(-0.16, 0.53, 0.045, -0.08, 0.565, 0.056, 0x7FD4F2, bevel=0.003, mat=GLOSS)
    k.box(-0.2, 0.4, -0.47, 0.2, 0.49, -0.35, 0x8A8468, bevel=0.02)
    k.beam((-0.18, 0.5, -0.3), (-0.2, 0.96, -0.36), 0.012, 0x20242C, bevel=0.002)
    for sx in (-1, 1):
        for i in range(3):
            with k.at(sx * 0.255, 0.45, -0.02 - i * 0.05, roll=-sx * 50, pitch=20):
                k.lathe([(0.016, 0), (0.016, 0.06)], 0x2A303A, n=7)
    return k


def hover_mech():
    """A white skimmer on four lift pads, with a plasma lance."""
    k = Kit(343)
    for sx in (-1, 1):
        for z, s in ((0.34, 0.95), (-0.34, 1.1)):
            k.hull([(sx * a, b, z + d) for a, b, d in ((0.16, 0.3, -0.08), (0.16, 0.3, 0.08), (0.16, 0.4, 0.0), (0.36, 0.25, -0.05), (0.36, 0.25, 0.05), (0.36, 0.33, 0.0))], PEARL_D, mat=GLOSS)
            with k.at(sx * 0.4, 0.13, z, s=s):
                k.lathe([(0.12, 0.0), (0.165, 0.03), (0.17, 0.09), (0.12, 0.15), (0.06, 0.17), (0, 0.172)], PEARL, n=16, mat=GLOSS, dense=9)
                k.lathe([(0.174, 0.045), (0.176, 0.075)], BLUE, n=16, mat=GLOSS)
                k.lathe([(0.0, -0.012), (0.115, -0.01), (0.118, 0.01)], CYAN, n=16, mat=FROST, dense=9)
    # Hull: a pointed shell over a dark belly.
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.1, 0.2, 0.46), (0.2, 0.2, 0.0), (0.16, 0.2, -0.46), (0.22, 0.3, 0.2), (0.24, 0.3, -0.36))], 0x2A3552)
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.03, 0.28, 0.74), (0.2, 0.28, 0.3), (0.29, 0.3, -0.05), (0.25, 0.3, -0.5), (0.04, 0.34, 0.66), (0.17, 0.45, 0.16), (0.2, 0.47, -0.2), (0.17, 0.42, -0.52))], PEARL, mat=GLOSS)
    for sx in (-1, 1):
        k.hull([(sx * a, b, z) for a, b, z in ((0.05, 0.31, 0.7), (0.2, 0.33, 0.3), (0.285, 0.335, -0.05), (0.25, 0.335, -0.46), (0.055, 0.325, 0.7), (0.19, 0.355, 0.3), (0.275, 0.36, -0.05), (0.24, 0.36, -0.46), (0.15, 0.33, -0.2))], BLUE, mat=GLOSS)
        k.hull([(sx * a, b, z) for a, b, z in ((0.06, 0.345, 0.64), (0.19, 0.372, 0.28), (0.055, 0.352, 0.62), (0.175, 0.385, 0.28), (0.1, 0.35, 0.4))], CYAN, mat=FROST)
        # Fins and thrusters.
        k.hull([(sx * (0.17 + a), b, z) for a in (0, 0.022) for b, z in ((0.43, -0.28), (0.43, -0.5), (0.7, -0.62), (0.68, -0.5))], BLUE, mat=GLOSS)
        with k.at(sx * 0.11, 0.35, -0.5, pitch=-90):
            k.lathe([(0.075, 0), (0.085, 0.07), (0.07, 0.085)], PEARL_D, n=12, mat=GLOSS, dense=9)
            k.lathe([(0.06, 0.07), (0.0, 0.1)], CYAN, n=12, mat=FROST, dense=9)
    # Canopy and the lance on top.
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.02, 0.4, 0.42), (0.1, 0.44, 0.16), (0.03, 0.5, 0.2), (0.08, 0.53, 0.04), (0.1, 0.48, -0.06))], 0x3E8EE8, mat=GLOSS)
    with k.at(0, 0, -0.16):
        k.lathe([(0.13, 0.46), (0.13, 0.52), (0.1, 0.56), (0, 0.57)], PEARL_D, n=14, mat=GLOSS, dense=9)
    for sx in (-1, 1):
        k.hull([(sx * (0.035 + a), b, z) for a in (0, 0.03) for b, z in ((0.55, -0.3), (0.64, -0.3), (0.56, 0.4), (0.62, 0.36), (0.66, -0.1))], PEARL, mat=GLOSS)
    for i in range(4):
        k.box(-0.038, 0.575, -0.16 + i * 0.13, 0.038, 0.625, -0.11 + i * 0.13, CYAN, bevel=0.006, mat=FROST)
    k.ball(0.032, CYAN, 0, 0.595, 0.4, mat=FROST, n=10)
    return k


RED_C = 0xC8402E

# ------------------------------------------------------------------ townspeople

def hair(k, y, r, color, bun=False):
    """A cap of hair with a fringe, and a bun at the back."""
    k.lathe([(r * 1.04, y + r * 0.36), (r * 1.0, y + r * 0.62), (r * 0.72, y + r * 0.94), (0.0, y + r * 1.1)], color, n=14, dense=9)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.1, 0.66, 0.86), (0.9, 0.34, 0.5), (0.8, 0.62, 0.5), (0.1, 0.5, 0.98), (0.5, 0.44, 0.88))], color)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((1.02, 0.45, 0.0), (0.92, -0.35, -0.2), (0.6, -0.5, -0.95), (0.8, 0.4, -0.8))], color)
    if bun:
        k.ball(r * 0.36, color, 0, y + r * 0.45, -r * 1.12, mat=MATTE, n=10)


def lapels(k, coat, shirt, tie=None):
    """An open coat over a shirt."""
    k.bone = "torso"
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.045, 0.345, 0.07), (0.045, 0.345, 0.098), (0.03, 0.23, 0.1), (0.03, 0.23, 0.116))], shirt)
    if tie:
        k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.012, 0.34, 0.1), (0.018, 0.25, 0.118), (0.0, 0.23, 0.12), (0.006, 0.34, 0.085))], tie)
    for sx in (-1, 1):
        k.hull([(sx * a, b, z) for a, b, z in ((0.05, 0.35, 0.09), (0.085, 0.32, 0.092), (0.035, 0.24, 0.12), (0.055, 0.35, 0.105), (0.03, 0.245, 0.11))], mix(coat, 0x000000, 0.2))


def townsman(age):
    k = Kit(341 + len(age))
    coat, legs_c, boots, shirt, tie = dict(gunpowder=(0x8A3E34, 0xC9B48A, 0x2E2A2C, WHITE, None), industrial=(0x6A5240, 0x4A4E5A, 0x2A2420, 0xD8D0BC, 0xB0483A),
                                           modern=(0xE08A2E, 0x3E4E74, 0x3A3A42, 0x2E3640, None), cyberpunk=(0x33406A, 0x28304C, PEARL, 0x1E2640, None))[age]
    legs(k, boots, legs_c)
    torso(k, coat, belt=LEATHER_D if age != "cyberpunk" else CYAN, skirt=coat if age in ("gunpowder", "cyberpunk") else None, buckle=BRASS)
    arms(k, coat, SKIN, cuff=WHITE if age == "gunpowder" else CYAN if age == "cyberpunk" else None)
    if age != "modern":
        lapels(k, coat, shirt, tie)
    y, r = head(k, SKIN, eyes=0x5A6A4A, brow=0x5A3A20, mood=0.1)
    hair(k, y, r, 0x5A3A20 if age != "cyberpunk" else 0x2E2440)
    if age == "gunpowder":
        # Three-cornered hat.
        k.lathe([(r * 0.98, y + r * 0.6), (r * 0.92, y + r * 1.0), (r * 0.6, y + r * 1.2), (0.0, y + r * 1.25)], 0x3A2C2A, n=14, dense=9)
        for i in range(3):
            a = math.radians(90 + i * 120)
            b = a + TAU / 3
            p, q = (math.cos(a) * r * 1.6, math.sin(a) * r * 1.6), (math.cos(b) * r * 1.6, math.sin(b) * r * 1.6)
            k.hull([(p[0], y + r * 0.6, p[1]), (q[0], y + r * 0.6, q[1]), (p[0] * 0.5, y + r * 0.6, p[1] * 0.5), (q[0] * 0.5, y + r * 0.6, q[1] * 0.5), (p[0] * 0.95, y + r * 0.78, p[1] * 0.95), (q[0] * 0.95, y + r * 0.78, q[1] * 0.95),
                    ((p[0] + q[0]) * 0.48, y + r * 1.06, (p[1] + q[1]) * 0.48), ((p[0] + q[0]) * 0.44, y + r * 0.6, (p[1] + q[1]) * 0.44)], 0x4A3834)
    elif age == "industrial":
        # Bowler hat.
        k.lathe([(r * 1.34, y + r * 0.6), (r * 1.36, y + r * 0.66), (r * 1.0, y + r * 0.66), (r * 0.98, y + r * 1.06), (r * 0.66, y + r * 1.34), (0.0, y + r * 1.42)], 0x34302E, n=18, dense=9)
        k.lathe([(r * 1.02, y + r * 0.66), (r * 1.01, y + r * 0.82)], 0xB0483A, n=18)
    elif age == "modern":
        # A builder: safety vest and hard hat.
        k.bone = "torso"
        for sx in (-1, 1):
            k.hull([(sx * a, b, z) for a, b, z in ((0.05, 0.35, 0.085), (0.075, 0.35, 0.085), (0.055, 0.22, 0.108), (0.08, 0.22, 0.1), (0.05, 0.35, 0.1), (0.075, 0.35, 0.1), (0.055, 0.22, 0.12), (0.08, 0.22, 0.112))], 0xEAF27A)
        k.bone = "head"
        k.lathe([(r * 1.16, y + r * 0.5), (r * 1.18, y + r * 0.56), (r * 1.05, y + r * 0.62), (r * 0.96, y + r * 1.0), (r * 0.6, y + r * 1.24), (0.0, y + r * 1.3)], 0xF6C832, n=16, mat=GLOSS, dense=9)
        k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.7, 0.52, 0.8), (0.0, 0.5, 1.5), (0.45, 0.5, 1.36), (0.7, 0.6, 0.8), (0.0, 0.57, 1.5), (0.45, 0.57, 1.36))], 0xF6C832, mat=GLOSS)
    else:
        # Glasses of light and a headset.
        k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.0, 0.24, 1.12), (0.0, -0.02, 1.14), (0.62, 0.24, 0.94), (0.6, 0.0, 0.96), (0.96, 0.18, 0.4), (0.96, 0.06, 0.4))], CYAN, mat=FROST)
        for sx in (-1, 1):
            k.ball(r * 0.26, PEARL, sx * r * 1.04, y + r * 0.08, 0.0, n=8)
    return k


def townswoman(age):
    k = Kit(351 + len(age))
    dress, top, boots, locks = dict(gunpowder=(0x4E7A9A, 0x4E7A9A, LEATHER_D, 0xA8622C), industrial=(0x7A3E5A, 0xE6DCC8, LEATHER_D, 0x3A2620),
                                    modern=(0xD85A6A, 0xF2F0EA, 0xF0F0F4, 0xD8A850), cyberpunk=(0xC84AA8, PEARL, 0x2A3050, 0x6ADCF0))[age]
    legs(k, boots, SKIN if age == "modern" else mix(dress, 0x101828, 0.4))
    torso(k, top, belt=mix(dress, 0x000000, 0.25), skirt=dress, buckle=BRASS if age != "cyberpunk" else CYAN)
    arms(k, top, SKIN, cuff=WHITE if age == "gunpowder" else CYAN if age == "cyberpunk" else None)
    if age == "gunpowder":
        k.bone = "torso"
        k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((0.05, 0.19, 0.1), (0.05, 0.19, 0.125), (0.075, 0.1, 0.13), (0.075, 0.1, 0.15))], WHITE)
    y, r = head(k, SKIN, eyes=0x4A7A8A, brow=mix(locks, 0x201010, 0.5), mood=0.0)
    hair(k, y, r, locks, bun=age != "modern")
    if age == "gunpowder":
        # White bonnet.
        k.lathe([(r * 1.16, y + r * 0.5), (r * 1.12, y + r * 0.62), (r * 1.12, y + r * 0.8), (r * 0.74, y + r * 1.16), (0.0, y + r * 1.26)], WHITE, n=14, dense=9)
    elif age == "industrial":
        # Wide hat with a ribbon and a flower.
        k.lathe([(r * 1.6, y + r * 0.62), (r * 1.62, y + r * 0.68), (r * 0.94, y + r * 0.72), (r * 0.86, y + r * 1.04), (0.0, y + r * 1.12)], 0xE8D8B4, n=18, dense=9)
        k.lathe([(r * 0.97, y + r * 0.72), (r * 0.94, y + r * 0.86)], dress, n=18)
        k.ball(r * 0.22, 0xE0596A, r * 0.8, y + r * 0.88, r * 0.5, mat=MATTE, n=8)
    elif age == "modern":
        k.ball(r * 0.34, locks, 0, y + r * 0.2, -r * 1.2, mat=MATTE, n=10)
        k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.2, 0.3, -1.1), (0.24, -0.3, -1.4), (0.08, -0.9, -1.35), (0.16, -0.2, -1.15))], locks)
    else:
        k.lathe([(r * 1.07, y + r * 0.52), (r * 1.08, y + r * 0.62), (r * 1.03, y + r * 0.7)], CYAN, n=16, mat=FROST)
    return k


AGE_NAMES = ("gunpowder", "industrial", "modern", "cyberpunk")
TOWNSFOLK = {**{"villager_" + a: (lambda a=a: townsman(a)) for a in AGE_NAMES}, **{"villager_f_" + a: (lambda a=a: townswoman(a)) for a in AGE_NAMES}}

SOLDIERS = dict(swordsman_gunpowder=pike_guard, archer_crew_gunpowder=sharpshooter, knight_gunpowder=dragoon,
                swordsman_industrial=trench_infantry, archer_crew_industrial=marksman,
                swordsman_modern=assault_infantry, archer_crew_modern=drone_operator,
                swordsman_cyberpunk=cyber_vanguard, archer_crew_cyberpunk=plasma_sniper)
VEHICLES = dict(knight_industrial=landship, knight_modern=battle_tank, knight_cyberpunk=hover_mech)
