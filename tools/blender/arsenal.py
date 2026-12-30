"""Weapons won in the campaign (built and exported by stronghold.py)."""
from kit import *  # noqa: F401,F403

STEEL = 0xC6D0DC
VIOLET, VIOLET_D = 0x8E5CFF, 0x5A34D0
SCALE_R, SCALE_D, BELLY = 0xD8402C, 0x96241E, 0xF6C35A


def spikes(level):
    """Trap lying flat on the road."""
    k = Kit(201 + level)
    k.slab(0.44, 0.1, 0, 0.035, IRON, bevel=0.012)
    k.slab(0.39, 0.09, 0.03, 0.05, DARK, bevel=0.006)
    for i in range(4):
        with k.at(yaw=i * 90):
            k.box(-0.36, 0.02, 0.36, 0.36, 0.075, 0.43, GOLD if level >= 3 else WOOD_D, bevel=0.012, mat=GLOSS if level >= 3 else MATTE)
        with k.at(yaw=i * 90 + 45):
            k.box(-0.05, 0.02, 0.47, 0.05, 0.09, 0.56, GOLD if level >= 2 else IRON, bevel=0.014, mat=GLOSS)
    n = 3 if level == 1 else 4
    for ix in range(n):
        for iz in range(n):
            x, z = ((v / (n - 1)) * 0.56 - 0.28 for v in (ix, iz))
            h = 0.24 + 0.03 * level + (0.05 if (ix + iz) % 2 else 0)
            with k.at(x, 0.04, z, roll=k.rnd.uniform(-7, 7), pitch=k.rnd.uniform(-7, 7)):
                k.lathe([(0.05, 0), (0.046, 0.03)], IRON, n=6)
                k.lathe([(0.036, 0.02), (0.024, h * 0.6), (0.0, h)], STEEL, n=6, mat=GLOSS, dense=9)
    return k, {}


def storm(level):
    k = Kit(211 + level)
    y = (0.78, 0.92, 1.06)[level - 1]
    plinth(k)
    ph = math.pi / 4
    k.lathe([(0.37, 0.05), (0.34, 0.15), (0.29, 0.17)], STONE_L, n=4, phase=ph)
    k.lathe([(0.27, 0.16), (0.17, y - 0.08)], 0x3E4A86, n=4, phase=ph)
    for f in (0.0, 0.5, 1.0) if level >= 2 else (0.0, 1.0):
        yy = 0.18 + (y - 0.3) * f
        r = 0.283 - 0.1 * f
        k.lathe([(r, yy), (r, yy + 0.045)], GOLD, n=4, phase=ph, mat=GLOSS)
    # Glowing runes on every face.
    for i in range(4):
        with k.at(yaw=i * 90):
            for j in range(1 + level):
                yy = 0.29 + j * 0.13
                if yy > y - 0.2:
                    break
                z = (0.27 - 0.1 * (yy - 0.16) / (y - 0.24)) * math.cos(ph)
                k.hull([(px, yy + py, z + pz) for px, py in ((0, 0.05), (0.032, 0), (0, -0.05), (-0.032, 0)) for pz in (-0.02, 0.012)], VIOLET, mat=FROST)
    # Prongs cradling a storm orb.
    k.lathe([(0.17, y - 0.09), (0.21, y - 0.03), (0.15, y)], GOLD, n=8, mat=GLOSS)
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            k.beam((0, y - 0.04, 0.15), (0, y + 0.13, 0.235), 0.045, GOLD, bevel=0.01, mat=GLOSS)
            k.beam((0, y + 0.12, 0.235), (0, y + 0.31 + 0.03 * level, 0.13), 0.036, GOLD, bevel=0.01, mat=GLOSS)
    k.ball(0.115 + 0.012 * level, VIOLET, 0, y + 0.17, 0, mat=FROST, n=14)
    if level >= 2:
        for i in range(level + 1):
            a = i * TAU / (level + 1) + 0.6
            with k.at(math.cos(a) * 0.36, 0.08, math.sin(a) * 0.36, yaw=i * 50, pitch=10):
                k.hull([(px, 0, pz) for px, pz in ((0.05, 0), (-0.05, 0), (0, 0.05), (0, -0.05))] + [(0, 0.2 + 0.03 * level, 0)], VIOLET_D, mat=FROST)
    return k, {"headY": y + 0.17}


def bombard(level):
    k = Kit(221 + level)
    y = (0.30, 0.40, 0.52)[level - 1]
    k.lathe([(0.49, 0), (0.49, 0.06), (0.46, 0.085)], STONE_D, n=24)
    k.lathe([(0.45, 0.08), (0.42, y - 0.06)], STONE, n=24)
    k.bricks(0.445, 0.1, y - 0.1, 8 + 3 * level, taper=0.03)
    k.lathe([(0.43, y - 0.07), (0.47, y - 0.03), (0.46, y)], STONE_L, n=24)
    k.lathe([(0.4, y - 0.02), (0.4, y + 0.008)], WOOD_L, n=24)
    k.sector_ring(0.33, 0.35, y, y + 0.02, IRON)
    # Low breastwork with gaps for the muzzle.
    for i in range(8):
        a = i * 45 + 22.5
        k.sector(0.39, 0.475, a - 15, a + 15, y - 0.01, y + 0.11, BLUE if i % 2 else STONE_L, steps=3, bevel=0.02)
        if level >= 3:
            k.sector(0.385, 0.48, a - 15.5, a + 15.5, y + 0.105, y + 0.13, GOLD, steps=3, mat=GLOSS)
    if level >= 2:
        for i in range(6):
            with k.at(yaw=i * 60 + 30):
                k.box(-0.055, 0.05, 0.4, 0.055, y - 0.05, 0.475, IRON, bevel=0.015, top=0.9)
                k.ball(0.022, GOLD, 0, y - 0.1, 0.47, n=6)
    return k, {"headY": y + 0.008}


def bombard_head():
    k = Kit(229)
    for sx in (-1, 1):
        k.hull([(sx * (0.15 + d), yy, z) for d in (0, 0.05) for yy, z in ((0.0, -0.3), (0.0, 0.22), (0.24, 0.12), (0.26, -0.04), (0.1, -0.3))], WOOD)
        with k.at(sx * 0.225, 0.11, 0.1, roll=90):
            k.lathe([(0.115, -0.025), (0.115, 0.025)], WOOD_D, n=14)
            k.lathe([(0.12, -0.012), (0.12, 0.012)], IRON, n=14, mat=GLOSS)
            k.lathe([(0.035, -0.045), (0.035, 0.045)], GOLD, n=8, mat=GLOSS)
    k.box(-0.16, 0.02, -0.28, 0.16, 0.08, -0.2, WOOD_D, bevel=0.014)
    # Stubby barrel, muzzle forward and slightly up.
    with k.at(0, 0.27, -0.02, pitch=80):
        body = 0x4A5264
        k.lathe([(0.0, -0.35), (0.09, -0.33), (0.155, -0.24), (0.165, -0.05), (0.14, 0.22), (0.15, 0.3), (0.175, 0.34), (0.175, 0.41), (0.12, 0.42)], body, n=18, mat=GLOSS, dense=9)
        k.lathe([(0.12, 0.405), (0.115, 0.425)], 0x14161E, n=18)
        for yy, r in ((-0.22, 0.172), (0.0, 0.172), (0.2, 0.152)):
            k.lathe([(r, yy), (r + 0.01, yy + 0.025), (r, yy + 0.05)], GOLD, n=18, mat=GLOSS)
        k.ball(0.045, GOLD, 0, -0.38, 0, n=10)
    k.box(-0.018, 0.4, -0.27, 0.018, 0.47, -0.235, WOOD_L, bevel=0.006)
    k.ball(0.028, FIRE_L, 0, 0.485, -0.252, mat=GLOW, n=8)
    return k, {}


def dragon(level):
    """A crag with a hoard: the dragon itself is dragon_head."""
    k = Kit(231 + level)
    y = (0.5, 0.64, 0.78)[level - 1]
    plinth(k, 0.47)
    k.lathe([(0.4, 0.05), (0.33, 0.2), (0.29, y - 0.18), (0.37, y - 0.05), (0.38, y)], 0x6E6470, n=9, colors=[0x5A5260, 0x6E6470, 0x7C727E, 0x8E8490])
    for i in range(9):
        a = math.radians(i * 40 + 12)
        r = 0.36 - 0.02 * (i % 3)
        k.rock(0.11 + 0.02 * (i % 2), math.cos(a) * r, 0.09 + 0.05 * (i % 3), math.sin(a) * r, color=0x6A6070 if i % 2 else 0x80768A, seed=i + 3)
    k.lathe([(0.305, y - 0.24), (0.32, y - 0.2)], GOLD, n=18, mat=GLOSS)
    # Fangs of rock around the nest.
    for i in range(6 + level):
        with k.at(yaw=i * 360 / (6 + level) + 20):
            k.hull([(sx * 0.05, y - 0.07, z) for sx in (-1, 1) for z in (0.3, 0.41)] + [(0, y + 0.13 + 0.02 * level, 0.43)], 0x8E8490 if i % 2 else 0x746A78)
    for i in range(6 + 5 * level):
        a, r = k.rnd.uniform(0, TAU), k.rnd.uniform(0.08, 0.3)
        with k.at(math.cos(a) * r, y, math.sin(a) * r, pitch=k.rnd.uniform(-25, 25), roll=k.rnd.uniform(-25, 25)):
            k.lathe([(0.036, 0.0), (0.036, 0.016)], GOLD, n=8, mat=GLOSS)
    for i in range(3):
        with k.at(yaw=i * 120 + 60):
            k.cloth(0, y - 0.24, 0.31, 0.16, 0.16 + 0.05 * level, color=0xB8322A)
    return k, {"headY": y}


def dragon_head():
    """The whole dragon, crouching and looking along +z."""
    k = Kit(239)

    def loft(pts, color):
        """Tube of ellipses (y, z, half width, half height)."""
        rings = [[(math.cos(i * TAU / 8) * w, yy + math.sin(i * TAU / 8) * h, z) for i in range(8)] for yy, z, w, h in pts]
        for a, b in zip(rings, rings[1:]):
            k.hull(a + b, color, jitter=0.015)

    # Tail, body and neck.
    loft([(0.1, -0.52, 0.012, 0.012), (0.09, -0.4, 0.04, 0.04), (0.14, -0.26, 0.09, 0.085), (0.19, -0.1, 0.145, 0.14), (0.22, 0.06, 0.145, 0.15), (0.3, 0.16, 0.095, 0.11)], SCALE_R)
    loft([(0.3, 0.13, 0.09, 0.1), (0.42, 0.2, 0.07, 0.075), (0.54, 0.24, 0.062, 0.065), (0.62, 0.27, 0.075, 0.07)], SCALE_R)
    k.hull([(sx * w, yy, z) for sx in (-1, 1) for w, yy, z in ((0.07, 0.13, 0.16), (0.075, 0.24, 0.215), (0.05, 0.4, 0.272), (0.04, 0.52, 0.3), (0.05, 0.12, 0.05))], BELLY)
    # Head: skull, snout and jaw with fire between them.
    k.box(-0.1, 0.57, 0.18, 0.1, 0.73, 0.38, SCALE_R, bevel=0.04)
    k.box(-0.07, 0.6, 0.34, 0.07, 0.69, 0.56, SCALE_R, bevel=0.03, top=0.8)
    k.box(-0.06, 0.545, 0.3, 0.06, 0.59, 0.52, SCALE_D, bevel=0.016)
    k.box(-0.045, 0.585, 0.36, 0.045, 0.605, 0.545, FIRE_L, bevel=0.004, mat=GLOW)
    membrane = Vector((0, 0.006, 0.004))
    for sx in (-1, 1):
        k.hull([(sx * 0.05 + a, 0.7 + b, 0.22 + e) for a, b, e in ((0.028, 0, 0), (-0.028, 0, 0), (0, 0.02, 0.028), (0, 0, -0.03))] + [(sx * 0.12, 0.86, 0.04)], GOLD, mat=GLOSS)
        k.box(sx * 0.085 - 0.02, 0.655, 0.32, sx * 0.085 + 0.02, 0.7, 0.36, 0xFFF08A, bevel=0.012, mat=GLOSS)
        k.box(sx * 0.09 - 0.012, 0.66, 0.35, sx * 0.09 + 0.012, 0.692, 0.366, 0x20161C, bevel=0.004)
        k.ball(0.02, SCALE_D, sx * 0.035, 0.695, 0.53, n=6)
        for z in (0.42, 0.5):
            k.hull([(sx * 0.055 + a, 0.6, z + b) for a, b in ((0.01, 0), (-0.01, 0), (0, 0.012), (0, -0.012))] + [(sx * 0.055, 0.555, z)], 0xFFFFFF)
        # Legs with golden claws.
        k.hull([(sx * 0.1, 0.02, 0.0), (sx * 0.2, 0.02, 0.0), (sx * 0.1, 0.02, 0.2), (sx * 0.2, 0.02, 0.2), (sx * 0.09, 0.22, -0.02), (sx * 0.18, 0.2, 0.04), (sx * 0.12, 0.2, 0.12)], SCALE_D)
        for i in range(3):
            x = sx * (0.11 + i * 0.035)
            k.hull([(x - 0.014, 0.0, 0.19), (x + 0.014, 0.0, 0.19), (x, 0.035, 0.19), (x, 0.0, 0.25)], GOLD, mat=GLOSS)
        # Wings: arm bone, three fingers and membrane panels.
        root = Vector((sx * 0.1, 0.32, -0.02))
        wrist = Vector((sx * 0.36, 0.64, 0.02))
        tips = [Vector((sx * 0.74, 0.58, -0.06)), Vector((sx * 0.68, 0.44, -0.36)), Vector((sx * 0.44, 0.34, -0.52)), Vector((sx * 0.12, 0.27, -0.3))]
        k.beam(tuple(root), tuple(wrist), 0.05, SCALE_D, bevel=0.012)
        for t in tips[:3]:
            k.beam(tuple(wrist), tuple(t), 0.026, SCALE_D, bevel=0.006)
        k.hull([tuple(wrist + Vector(o)) for o in ((0.015, 0, 0), (-0.015, 0, 0), (0, 0.012, 0), (sx * 0.02, 0.1, 0.03))] + [tuple(wrist + Vector((0, 0, 0.012)))], GOLD, mat=GLOSS)
        panels = []
        for a, b in zip(tips, tips[1:]):
            mid = (a + b) / 2 + (wrist - (a + b) / 2) * 0.22
            panels += [(wrist, a, mid), (wrist, mid, b)]
        for panel in panels + [(wrist, root, tips[3])]:
            k.hull([tuple(v + s * membrane) for v in panel for s in (-1, 1)], 0xF08A3A, jitter=0.05)
    # Golden crest down the back and an arrow tail.
    for yy, z, h in ((0.72, 0.2, 0.08), (0.62, 0.19, 0.08), (0.5, 0.155, 0.08), (0.4, 0.09, 0.09), (0.36, -0.02, 0.09), (0.29, -0.14, 0.08), (0.2, -0.28, 0.07), (0.12, -0.41, 0.05)):
        k.hull([(d, yy, z + e) for d in (-0.012, 0.012) for e in (-0.04, 0.04)] + [(0, yy + h, z - 0.06)], GOLD, mat=GLOSS)
    k.hull([(0, 0.085, -0.5), (0, 0.125, -0.5), (-0.06, 0.105, -0.56), (0.06, 0.105, -0.56), (0, 0.12, -0.66)], GOLD, mat=GLOSS)
    return k, {}


def cannonball():
    k = Kit(23)
    k.ball(0.085, 0x3A404E, 0, 0, 0, n=12)
    return k, {}


LEVELED = dict(spikes=spikes, storm=storm, bombard=bombard, dragon=dragon)
SINGLE = dict(bombard_head=bombard_head, dragon_head=dragon_head, cannonball=cannonball)
