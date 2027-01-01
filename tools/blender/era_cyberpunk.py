"""The Cyberpunk Age: skyscrapers with lit windows, neon signs, landing pads and energy weapons (exported by stronghold.py).

Every model here uses LIGHT, so it has a single material and the game draws it with its neon shader.
"""
from eraparts import *  # noqa: F401,F403

METAL, METAL_D, METAL_L = 0x96A1C2, 0x5A6488, 0xD4DCF2
PAVE = 0xA8B2D0
LEAF = 0x3FBF86


def octo(k, r0, r1, y0, y1, color, n=8):
    k.lathe([(r0, y0), (r1, y1)], color, n=n, phase=math.pi / n, dense=9)


def ringlight(k, r, y, color, h=0.014, n=8, mat=LIGHT):
    k.lathe([(r, y), (r, y + h)], color, n=n, phase=math.pi / n, dense=9, mat=mat, grad=0)
    octo(k, r - 0.014, r - 0.03, y + h - 0.002, y + h + 0.01, METAL_D, n)


def podium(k, color, half=0.49):
    """Pavement and a low octagonal foot with a ring of light."""
    k.slab(half, 0.09, 0, 0.035, PAVE, bevel=0.008)
    octo(k, 0.44, 0.42, 0.03, 0.08, HULL_D)
    ringlight(k, 0.425, 0.08, color)


def deck(k, r, y, color, n=8):
    """The platform a weapon stands on."""
    octo(k, r * 0.72, r, y - 0.09, y - 0.035, HULL_D, n)
    octo(k, r, r, y - 0.035, y - 0.004, METAL, n)
    octo(k, r * 0.9, r * 0.9, y - 0.008, y, METAL_D, n)
    ringlight(k, r + 0.004, y - 0.028, color, 0.014, n)


def mast(k, x, y, z, h, color=MAGENTA):
    k.beam((x, y, z), (x, y + h, z), 0.012, METAL_L, bevel=0)
    k.beam((x - 0.03, y + h * 0.6, z), (x + 0.03, y + h * 0.6, z), 0.008, METAL_L, bevel=0)
    k.ball(0.014, color, x, y + h, z, mat=LIGHT, n=6)


def roof(k, w, d, y, color=METAL_D, units=1, seed=0):
    """A flat roof with a rim and machinery."""
    rnd = random.Random(seed)
    for i, a, z in around(k, w, d):
        k.box(-a, y - 0.005, z - 0.018, a, y + 0.022, z + 0.004, METAL, bevel=0)
    floor(k, -w / 2, -d / 2, w / 2, d / 2, y + 0.002, color)
    for i in range(units):
        x, z = rnd.uniform(-0.25, 0.25) * w, rnd.uniform(-0.25, 0.25) * d
        s = min(w, d) * rnd.uniform(0.12, 0.18)
        k.box(x - s, y, z - s, x + s, y + s * 1.1, z + s, METAL, bevel=0.004)
        floor(k, x - s * 0.7, z - s * 0.7, x + s * 0.7, z + s * 0.7, y + s * 1.1 + 0.001, HULL_D)


def skycar(k, color=MAGENTA):
    """A hovering car, its nose along +z."""
    k.hull([(x * w, yy, z) for x in (-1, 1) for w, yy, z in ((0.05, 0.0, -0.12), (0.055, 0.0, 0.08), (0.03, 0.01, 0.14), (0.055, 0.04, -0.12), (0.055, 0.04, 0.06))], METAL_L)
    k.hull([(x * w, yy, z) for x in (-1, 1) for w, yy, z in ((0.045, 0.04, -0.08), (0.045, 0.04, 0.05), (0.032, 0.075, -0.05), (0.032, 0.075, 0.01))], 0x27406E)
    for sx in (-1, 1):
        k.box(sx * 0.055 - 0.012, -0.012, -0.1, sx * 0.055 + 0.012, 0.004, 0.06, CYAN, bevel=0, mat=LIGHT)
        quad(k, sx * 0.03 - 0.012, 0.016, sx * 0.03 + 0.012, 0.03, 0.118, 0xFFF4D8, LIGHT)
    with k.at(yaw=180):
        quad(k, -0.045, 0.014, 0.045, 0.026, 0.1205, color, LIGHT)


def palm(k, x, z, y=0.035, s=1.0, color=LEAF):
    """A street tree in a planter of light."""
    k.box(x - 0.035 * s, y, z - 0.035 * s, x + 0.035 * s, y + 0.03 * s, z + 0.035 * s, METAL_D, bevel=0)
    k.beam((x, y, z), (x, y + 0.1 * s, z), 0.012 * s, 0x6A5A7A, bevel=0)
    k.rock(0.055 * s, x, y + 0.14 * s, z, color=color, squash=1.0, seed=k.rnd.randint(1, 99))


# ------------------------------------------------------------------ towers

def archer(level):
    """A guard tower: a slim block of lit floors with a neon sign and a landing deck for the marksman."""
    k = Kit(4011 + level)
    y = (0.6, 0.78, 0.98)[level - 1]
    podium(k, CYAN)
    facade(k, 0.46, 0.46, 0.06, y - 0.1, lit=0.4)
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            k.beam((0, 0.05, 0.4), (0, y - 0.08, 0.345), 0.045, METAL_D, bevel=0)
            strip(k, (0, 0.12, 0.422), (0, y - 0.14, 0.37), CYAN, 0.01)
    deck(k, 0.43, y, CYAN)
    sign(k, 0.0, 0.13, 0.232, 0.13, y - 0.28, MAGENTA, CYAN, seed=level)
    with k.at(yaw=90):
        sign(k, 0.0, y * 0.45, 0.232, 0.26, 0.09, AMBER, seed=level + 5)
    for i in range(8):
        if i % 2 or level >= 2:
            with k.at(yaw=i * 45):
                z = 0.42 * math.cos(math.pi / 8)
                k.box(-0.13, y, z - 0.012, 0.13, y + 0.07, z + 0.006, METAL_D if i % 2 else HULL, bevel=0)
                quad(k, -0.11, y + 0.05, 0.11, y + 0.062, z + 0.0075, CYAN, LIGHT)
    if level >= 2:
        mast(k, -0.28, y, -0.27, 0.42)
    if level >= 3:
        k.box(0.16, y, -0.34, 0.32, y + 0.1, -0.2, METAL, bevel=0.005)
        quad(k, 0.18, y + 0.03, 0.3, y + 0.08, -0.198, GREEN, DIM)
    return k, {"headY": y}


def weapon_base(k, y, level, color, r=0.43):
    """An armoured pedestal with power lines running up to the weapon."""
    podium(k, color)
    octo(k, r - 0.06, r - 0.12, 0.08, y - 0.07, HULL)
    for i in range(8):
        with k.at(yaw=i * 45):
            z0, z1 = (r - 0.06) * math.cos(math.pi / 8), (r - 0.12) * math.cos(math.pi / 8)
            with k.at(0, 0.08, z0, pitch=-math.degrees(math.atan2(z0 - z1, y - 0.15))):
                h = y - 0.16
                if i % 2 == 0:
                    k.box(-0.095, 0.02, -0.01, 0.095, h, 0.022, METAL_D, bevel=0.005)
                    k.box(-0.05, h * 0.18, 0.015, 0.05, h * 0.82, 0.03, HULL_D, bevel=0)
                    n = 1 + level
                    for j in range(n):
                        ya = h * (0.24 + 0.54 * j / n)
                        quad(k, -0.036, ya, 0.036, ya + h * 0.54 / n * 0.55, 0.031, color, LIGHT)
                else:
                    strip(k, (0, 0.0, 0.006), (0, h, 0.006), color, 0.013)
    deck(k, r, y, color)
    if level >= 2:
        for i in range(4):
            with k.at(yaw=i * 90 + 45):
                k.box(-0.05, 0.04, 0.36, 0.05, 0.2 + 0.06 * level, 0.45, METAL, top=0.75, bevel=0.006)
                k.box(-0.014, 0.1, 0.43, 0.014, 0.17 + 0.05 * level, 0.452, AMBER if level >= 3 else color, bevel=0, mat=LIGHT)


def ballista(level):
    k = Kit(4031 + level)
    y = (0.42, 0.56, 0.72)[level - 1]
    weapon_base(k, y, level, VIOLET)
    return k, {"headY": y}


def swivel(k, color, r=0.18):
    octo(k, r, r * 0.86, 0, 0.05, METAL_D, 12)
    ringlight(k, r * 0.9, 0.045, color, 0.012, 12)


def ballista_head():
    """A rail gun."""
    k = Kit(4071)
    swivel(k, VIOLET)
    k.box(-0.1, 0.05, -0.17, 0.1, 0.24, 0.1, METAL, bevel=0.02, top=0.85)
    k.box(-0.13, 0.13, -0.3, 0.13, 0.3, -0.06, HULL, bevel=0.02)
    for z in (-0.25, -0.19, -0.13):
        k.box(-0.135, 0.17, z, 0.135, 0.27, z + 0.025, VIOLET, bevel=0, mat=LIGHT)
    for sx in (-1, 1):
        k.hull([(sx * (0.05 + d), yy, z) for d in (0, 0.045) for yy, z in ((0.16, -0.08), (0.29, -0.08), (0.27, 0.62), (0.2, 0.68), (0.18, 0.62))], METAL_L)
        k.beam((sx * 0.045, 0.225, -0.05), (sx * 0.045, 0.225, 0.63), 0.016, VIOLET, h=0.05, bevel=0, mat=LIGHT)
    for z in (0.06, 0.24, 0.42):
        k.box(-0.11, 0.145, z, 0.11, 0.175, z + 0.05, METAL_D, bevel=0)
        for sx in (-1, 1):
            k.box(sx * 0.1 - 0.014, 0.145, z, sx * 0.1 + 0.014, 0.31, z + 0.05, METAL_D, bevel=0)
    k.box(-0.03, 0.29, -0.2, 0.03, 0.35, -0.02, HULL_D, bevel=0.006)
    quad(k, -0.02, 0.305, 0.02, 0.338, -0.018, CYAN, LIGHT)
    return k, {}


def catapult(level):
    k = Kit(4051 + level)
    y = (0.3, 0.42, 0.56)[level - 1]
    weapon_base(k, y, level, MAGENTA, r=0.45)
    for i in range(3 + level):
        a = math.radians(200 + i * 20)
        with k.at(math.cos(a) * 0.33, y, math.sin(a) * 0.33):
            octo(k, 0.035, 0.035, 0, 0.1, METAL_D, 6)
            ringlight(k, 0.037, 0.035, MAGENTA, 0.03, 6)
    return k, {"headY": y}


def catapult_head():
    """A plasma mortar: a cage of coils around a burning sphere."""
    k = Kit(4072)
    swivel(k, MAGENTA, 0.21)
    for sx in (-1, 1):
        k.hull([(sx * (0.15 + d), yy, z) for d in (0, 0.05) for yy, z in ((0.04, -0.16), (0.04, 0.12), (0.3, 0.04), (0.3, -0.06))], METAL)
        k.box(sx * 0.2 - 0.004, 0.16, -0.05, sx * 0.2 + 0.008, 0.24, 0.02, MAGENTA, bevel=0, mat=LIGHT)
    with k.at(0, 0.27, 0, pitch=40):
        k.lathe([(0.0, -0.2), (0.1, -0.18), (0.14, -0.08), (0.14, 0.08), (0.11, 0.12)], HULL, n=14, dense=9)
        for i in range(6):
            a = i * TAU / 6
            k.beam((math.cos(a) * 0.12, 0.05, math.sin(a) * 0.12), (math.cos(a) * 0.15, 0.4, math.sin(a) * 0.15), 0.028, METAL_L, bevel=0)
        for yy, r in ((0.13, 0.142), (0.24, 0.15), (0.37, 0.165)):
            k.sector_ring(r - 0.012, r + 0.014, yy, yy + 0.028, METAL_D, n=14)
            k.sector_ring(r + 0.006, r + 0.02, yy + 0.008, yy + 0.02, MAGENTA, n=14, mat=LIGHT)
        k.ball(0.105, 0xFF9AE8, 0, 0.22, 0, mat=LIGHT, n=12)
    return k, {}


def reactor(k, y, color, core, level, r=0.36):
    """Body shared by the towers that carry a floating core: three arms over a ring of pipes."""
    podium(k, color)
    octo(k, 0.3, 0.24, 0.08, y - 0.1, HULL)
    for i in range(6):
        with k.at(yaw=i * 60):
            strip(k, (0, 0.1, 0.285), (0, y - 0.12, 0.235), core, 0.014)
    octo(k, 0.24, 0.34, y - 0.1, y - 0.03, METAL_D)
    octo(k, 0.34, 0.33, y - 0.03, y, METAL)
    ringlight(k, 0.345, y - 0.026, color)
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            k.beam((0, 0.05, 0.43), (0, y * 0.55, 0.42), 0.06, METAL_D, bevel=0.006)
            k.beam((0, y * 0.52, 0.42), (0, y + 0.1, 0.36), 0.052, METAL, bevel=0.006)
            k.beam((0, y + 0.08, 0.365), (0, y + 0.34, 0.27), 0.04, METAL_L, bevel=0.005)
            strip(k, (0, 0.1, 0.462), (0, y * 0.5, 0.455), color, 0.012)
            k.box(-0.018, y + 0.32, 0.23, 0.018, y + 0.36, 0.28, core, bevel=0, mat=LIGHT)


def frost(level):
    k = Kit(4081 + level)
    y = (0.46, 0.6, 0.76)[level - 1]
    reactor(k, y, CYAN, 0x9CF0FF, level)
    ring = lambda rr, yv: [(math.cos(i * TAU / 6) * rr, yv, math.sin(i * TAU / 6) * rr) for i in range(6)]
    k.hull([(0, y + 0.0, 0)] + ring(0.15, y + 0.17) + ring(0.12, y + 0.34) + [(0, y + 0.56, 0)], 0x8CE8FF, mat=LIGHT)
    for i in range(3 + level):
        a = i * 360 / (3 + level)
        with k.at(math.sin(math.radians(a)) * 0.15, y, math.cos(math.radians(a)) * 0.15, yaw=a, pitch=26):
            k.hull([(0.04, 0, 0), (-0.04, 0, 0), (0, 0, 0.04), (0, 0, -0.04), (0, 0.24, 0)], 0xC8F8FF, mat=DIM)
    k.sector_ring(0.24, 0.265, y + 0.2, y + 0.22, METAL_L, n=18)
    return k, {"headY": y + 0.5}


def brazier(level):
    k = Kit(4091 + level)
    y = (0.46, 0.58, 0.72)[level - 1]
    reactor(k, y, ORANGE, 0xFFC45A, level)
    k.ball(0.15, 0xFFB648, 0, y + 0.22, 0, mat=LIGHT, n=14)
    for i, (tilt, r) in enumerate(((20, 0.22), (-28, 0.25), (74, 0.235))[:1 + level]):
        with k.at(0, y + 0.22, 0, yaw=i * 70, roll=tilt):
            k.sector_ring(r - 0.01, r + 0.01, -0.008, 0.008, ORANGE if i % 2 else 0xFF5A3A, n=22, mat=LIGHT)
    return k, {"headY": y + 0.36}


def banner(level):
    """A hologram of the colours over a projector, with advertising screens around the column."""
    k = Kit(4131 + level)
    podium(k, AMBER)
    h = 0.34 + 0.05 * level
    octo(k, 0.25, 0.2, 0.08, h, HULL)
    for i in range(4):
        with k.at(yaw=i * 90):
            sign(k, 0, 0.13, 0.2, 0.22, h - 0.18, (AMBER, MAGENTA, CYAN, MAGENTA)[i], seed=i + level)
        with k.at(yaw=i * 90 + 45):
            k.beam((0, 0.05, 0.38), (0, h + 0.02, 0.3), 0.045, METAL, bevel=0.005)
    octo(k, 0.3, 0.34, h, h + 0.04, METAL_D)
    octo(k, 0.3, 0.3, h + 0.03, h + 0.05, METAL)
    ringlight(k, 0.345, h + 0.014, AMBER)
    k.ball(0.09, 0xFFE6A8, 0, h + 0.05, 0, mat=LIGHT, n=10)
    # The flag of light: bars of blue around a golden diamond, held by two masts.
    w, y0, y1 = 0.36, h + 0.2, h + 0.74 + 0.05 * level
    for sx in (-1, 1):
        k.beam((sx * w, h + 0.04, 0), (sx * w, y1 + 0.06, 0), 0.026, METAL_L, bevel=0)
        k.ball(0.024, AMBER, sx * w, y1 + 0.07, 0, mat=LIGHT, n=7)
    n = 9
    for side in (0, 180):
        with k.at(yaw=side):
            for j in range(n):
                ya, yb = y0 + (y1 - y0) * j / n, y0 + (y1 - y0) * (j + 0.78) / n
                quad(k, -w + 0.03, ya, w - 0.03, yb, 0.012, 0x3E8CFF if j % 2 else 0x2A6AF0, DIM)
            c = (y0 + y1) / 2
            s = 0.17
            k.faces([(0, c + s, 0.015), (-s, c, 0.015), (0, c - s, 0.015), (s, c, 0.015)], [[0, 1, 2, 3]], [AMBER], mat=LIGHT)
            s = 0.09
            k.faces([(0, c + s, 0.017), (-s, c, 0.017), (0, c - s, 0.017), (s, c, 0.017)], [[0, 1, 2, 3]], [0x2A4AB0], mat=DIM)
    return k, {}


def repeater(level):
    k = Kit(4101 + level)
    y = (0.4, 0.54, 0.7)[level - 1]
    weapon_base(k, y, level, GREEN, r=0.42)
    for sx in (-1, 1):
        k.box(sx * 0.27 - 0.06, y, -0.24, sx * 0.27 + 0.06, y + 0.1, -0.12, METAL, bevel=0.006)
        quad(k, sx * 0.27 - 0.04, y + 0.04, sx * 0.27 + 0.04, y + 0.065, -0.118, GREEN, LIGHT)
    return k, {"headY": y}


def repeater_head():
    """Two rotary pulse guns on a sensor mast."""
    k = Kit(4121)
    swivel(k, GREEN)
    k.box(-0.08, 0.05, -0.12, 0.08, 0.36, 0.1, METAL, bevel=0.02, top=0.8)
    k.box(-0.06, 0.36, -0.07, 0.06, 0.44, 0.08, HULL_D, bevel=0.012)
    quad(k, -0.045, 0.385, 0.045, 0.415, 0.082, GREEN, LIGHT)
    k.beam((-0.16, 0.22, -0.02), (0.16, 0.22, -0.02), 0.06, METAL_D, bevel=0.005)
    for sx in (-1, 1):
        with k.at(sx * 0.17, 0.22, 0, pitch=90):
            k.lathe([(0.0, -0.2), (0.06, -0.19), (0.075, -0.14), (0.075, 0.1), (0.06, 0.12)], METAL_L, n=12, dense=9)
            k.lathe([(0.077, -0.06), (0.077, -0.03)], GREEN, n=12, dense=9, mat=LIGHT)
            for i in range(5):
                a = i * TAU / 5
                tube(k, (math.cos(a) * 0.04, 0.1, math.sin(a) * 0.04), (math.cos(a) * 0.04, 0.42, math.sin(a) * 0.04), 0.015, METAL_D, n=6)
                k.ball(0.015, GREEN, math.cos(a) * 0.04, 0.425, math.sin(a) * 0.04, mat=LIGHT, n=6)
            k.sector_ring(0.035, 0.066, 0.3, 0.33, METAL, n=12)
    return k, {}


def wall_block():
    """Armoured plates with a field of energy above them."""
    k = Kit(4009)
    k.box(-0.5, 0, -0.34, 0.5, 0.05, 0.34, PAVE, bevel=0.006)
    k.hull([(x, yy, z) for x in (-0.5, 0.5) for yy, z in ((0.04, -0.27), (0.04, 0.27), (0.3, 0.17), (0.3, -0.17))], HULL_D)
    for side in (0, 180):
        with k.at(yaw=side):
            with k.at(0, 0.05, 0.268, pitch=-21):
                for x in (-0.25, 0.25):
                    k.box(x - 0.2, 0.02, -0.01, x + 0.2, 0.235, 0.02, HULL, bevel=0.006)
                    quad(k, x - 0.15, 0.1, x + 0.15, 0.125, 0.0215, CYAN, LIGHT)
                    quad(k, x - 0.15, 0.15, x + 0.02, 0.16, 0.0215, 0x8FB8FF, DIM)
            for y0, c, m in ((0.33, 0x2C9CE8, DIM), (0.415, 0x3CB4F4, DIM), (0.5, CYAN, LIGHT)):
                quad(k, -0.43, y0, 0.43, y0 + (0.075 if m == DIM else 0.02), 0.012, c, m)
    for x in (-0.47, 0.47):
        k.box(x - 0.03, 0.04, -0.2, x + 0.03, 0.56, 0.2, METAL, bevel=0.008, top=0.7)
        k.box(x - 0.016, 0.56, -0.05, x + 0.016, 0.59, 0.05, CYAN, bevel=0, mat=LIGHT)
    k.box(-0.44, 0.29, -0.06, 0.44, 0.325, 0.06, METAL, bevel=0)
    return k, {}


# ------------------------------------------------------------------ town

def house(level):
    """Apartments over a noodle bar: two slim towers joined by a bridge, with signs in the street."""
    k = Kit(4141 + level)
    kerbstone(k, 0.48, PAVE, AMBER)
    h = (0.5, 0.8, 1.12)[level - 1]
    # The shop.
    k.box(-0.36, 0.03, -0.3, 0.34, 0.22, 0.26, HULL, bevel=0.006)
    quad(k, -0.33, 0.05, 0.05, 0.17, 0.262, 0xFFC878, DIM)
    for x in (-0.24, -0.14, -0.04):
        k.box(x - 0.005, 0.05, 0.26, x + 0.005, 0.17, 0.27, METAL_D, bevel=0)
    k.hull([(x, yy, z) for x in (-0.35, 0.07) for yy, z in ((0.19, 0.26), (0.2, 0.26), (0.165, 0.36), (0.172, 0.36))], MAGENTA)
    strip(k, (-0.35, 0.168, 0.363), (0.07, 0.168, 0.363), 0xFF9AE0, 0.01)
    quad(k, 0.12, 0.035, 0.22, 0.17, 0.262, CYAN, DIM)
    sign(k, 0.28, 0.06, 0.262, 0.09, 0.2, AMBER, seed=level)
    # Towers.
    with k.at(-0.13, 0, -0.1):
        facade(k, 0.38, 0.34, 0.22, h, lit=0.55, warm=0.62)
        roof(k, 0.38, 0.34, h, units=1, seed=level)
        sign(k, 0.0, h - 0.34, 0.172, 0.12, 0.3, MAGENTA, CYAN, seed=level + 9)
        if level >= 2:
            k.box(-0.15, h, -0.12, 0.05, h + 0.1, 0.06, HULL_L, bevel=0.005)
            quad(k, -0.13, h + 0.03, 0.03, h + 0.07, 0.062, 0xFFD890, DIM)
            mast(k, -0.05, h + 0.1, -0.05, 0.22)
    hb = h * 0.72
    with k.at(0.2, 0, -0.06):
        facade(k, 0.24, 0.36, 0.22, hb, hull=0x55487C, lit=0.55, warm=0.4)
        roof(k, 0.24, 0.36, hb, units=0)
        for x, z in ((-0.06, 0.08), (0.05, 0.02), (0.0, -0.08)):
            k.rock(0.045, x, hb + 0.03, z, color=LEAF, seed=int(x * 100) + 20)
        strip(k, (-0.125, hb + 0.024, 0.185), (0.125, hb + 0.024, 0.185), GREEN, 0.012)
    for f in range(level):
        y = 0.34 + f * 0.2
        if y < h - 0.1:
            k.box(-0.3, y, 0.07, -0.1, y + 0.012, 0.13, METAL, bevel=0)
            strip(k, (-0.3, y + 0.006, 0.132), (-0.1, y + 0.006, 0.132), (CYAN, AMBER, MAGENTA)[f], 0.009)
    palm(k, 0.38, 0.38)
    palm(k, -0.41, 0.4, s=0.85)
    if level >= 3:
        with k.at(0.34, 0.62, 0.3, yaw=-70, s=0.9):
            skycar(k)
    return k, {}


def lumber(level):
    """A vertical farm: trees growing in glass storeys under violet lamps."""
    k = Kit(4151 + level)
    kerbstone(k, 0.48, PAVE, GREEN)
    floors = 2 + level
    fh = 0.19
    w = 0.58
    with k.at(0, 0.035, -0.06):
        for f in range(floors):
            s = 1 - 0.07 * f
            y = f * fh
            k.slab(w * s / 2 + 0.03, 0.08, y, y + 0.032, METAL if f else METAL_D, bevel=0.005)
            with k.at(0, y + 0.025, 0):
                k.slab(w * s / 2 - 0.03, 0.06, 0, 0.012, 0x3E6A54, bevel=0)
            n = 7
            for i in range(n):
                a = (i + f * 0.5) * TAU / n
                r = w * s / 2 - 0.075
                k.rock(0.08, math.cos(a) * r * 1.06, y + 0.09, math.sin(a) * r * 1.06, color=mix(0x58D88A, k.rnd.choice((0xC8F070, 0x2F9A6A)), k.rnd.uniform(0, 0.5)), squash=1.0, seed=i + f * 9 + 1)
            for i in range(4):
                with k.at(yaw=i * 90 + 45):
                    z = w * s * 0.5 * 1.16
                    k.beam((0, y + 0.02, z), (0, y + fh + 0.01, z * 0.95), 0.022, METAL_L, bevel=0)
                with k.at(yaw=i * 90):
                    strip(k, (-w * s * 0.33, y + 0.016, w * s / 2 + 0.034), (w * s * 0.33, y + 0.016, w * s / 2 + 0.034), GREEN, 0.012)
                    if f:
                        strip(k, (-w * s * 0.3, y - 0.012, w * s / 2 - 0.06), (w * s * 0.3, y - 0.012, w * s / 2 - 0.06), VIOLET, 0.014)
            k.box(-0.07, y, -0.07, 0.07, y + fh, 0.07, HULL, bevel=0)
        top = floors * fh
        s = 1 - 0.07 * floors
        k.slab(w * s / 2 + 0.04, 0.08, top, top + 0.035, METAL, bevel=0.006)
        k.box(-0.1, top + 0.03, -0.1, 0.1, top + 0.1, 0.1, HULL_L, bevel=0.006)
        for i, a, z in around(k, 0.2, 0.2):
            quad(k, -0.07, top + 0.05, 0.07, top + 0.08, z + 0.001, GREEN, DIM)
        if level >= 3:
            for i in range(3):
                with k.at(yaw=i * 120 + 30):
                    k.box(0.1, top + 0.06, -0.06, 0.34, top + 0.07, 0.06, 0x274E8E, bevel=0)
                    strip(k, (0.34, top + 0.065, -0.06), (0.34, top + 0.065, 0.06), CYAN, 0.01)
    # Stacks of carbon ready for shipping.
    for i in range(1 + level):
        x = -0.3 + i * 0.17
        k.box(x - 0.065, 0.035, 0.34, x + 0.065, 0.1, 0.44, HULL_L, bevel=0.005)
        k.box(x - 0.067, 0.06, 0.338, x + 0.067, 0.072, 0.442, GREEN, bevel=0, mat=LIGHT)
    return k, {}


def quarry(level):
    """A laser drill over a shaft of molten rock."""
    k = Kit(4161 + level)
    for i, (x, z, r) in enumerate(((-0.36, -0.34, 0.15), (0.38, -0.34, 0.13), (-0.42, 0.0, 0.09), (0.42, 0.06, 0.08), (0.0, -0.44, 0.1))):
        k.rock(r, x, r * 0.55, z, color=0x6E6A92 if i % 2 else 0x827EA6, seed=i + 43)
    for i in range(5):
        a = i * 1.3 + 0.4
        x, z = math.cos(a) * 0.38, -abs(math.sin(a)) * 0.36
        with k.at(x, 0.05, z, yaw=i * 40, pitch=14):
            k.hull([(0.025, 0, 0), (-0.025, 0, 0), (0, 0, 0.025), (0, 0, -0.025), (0, 0.14, 0)], ORANGE, mat=LIGHT)
    k.sector_ring(0.15, 0.22, 0, 0.045, METAL_D, n=14)
    k.lathe([(0.15, 0.012), (0.0, 0.02)], 0xFF9A3C, n=14, mat=LIGHT, dense=9)
    h = 0.66 + 0.1 * level
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            k.beam((0, 0.0, 0.42), (0, h * 0.55, 0.34), 0.055, METAL_D, bevel=0.006)
            k.beam((0, h * 0.53, 0.345), (0, h, 0.14), 0.05, METAL, bevel=0.006)
            k.box(-0.05, 0, 0.36, 0.05, 0.05, 0.48, METAL_L, bevel=0.006)
            strip(k, (0, 0.08, 0.442), (0, h * 0.5, 0.376), ORANGE, 0.012)
    octo(k, 0.2, 0.2, h - 0.03, h + 0.07, HULL)
    ringlight(k, 0.203, h + 0.01, ORANGE, 0.026)
    octo(k, 0.15, 0.1, h + 0.07, h + 0.15, METAL)
    octo(k, 0.06, 0.11, h - 0.15, h - 0.03, METAL_L)
    k.lathe([(0.018, 0.02), (0.035, h - 0.14)], 0xFFD08A, n=8, mat=LIGHT, dense=9)
    for y in (h * 0.35, h * 0.55)[:level]:
        k.sector_ring(0.1, 0.125, y, y + 0.022, METAL_L, n=14)
    mast(k, 0.0, h + 0.15, 0.0, 0.16, ORANGE)
    for i in range(level):
        with k.at(-0.2 + i * 0.2, 0, 0.42):
            k.box(-0.07, 0.0, -0.05, 0.07, 0.06, 0.05, HULL_L, bevel=0.006)
            for j in range(3):
                k.rock(0.032, (j - 1) * 0.04, 0.065, 0, color=0xC8B8F0 if j % 2 else 0xFFB060, seed=j + 5)
    return k, {}


def barracks(level):
    """A drop-ship hangar with a landing pad on its roof."""
    k = Kit(4171 + level)
    k.slab(0.49, 0.07, 0, 0.035, PAVE, bevel=0.006)
    w, d = 0.78, 0.6
    h = (0.3, 0.38, 0.46)[level - 1]
    with k.at(0, 0, -0.08):
        k.hull([(x * w / 2 * q, yy, z * d / 2 * q) for x in (-1, 1) for z in (-1, 1) for yy, q in ((0.03, 1.0), (h, 0.9))], HULL)
        z = d / 2
        for i, a, zz in around(k, w, d):
            with k.at(0, 0.035, zz, pitch=-math.degrees(math.atan2(zz * 0.1, h))):
                if i == 0:
                    continue
                for x in ((-0.16, 0.16) if i != 2 else (-0.24, 0.0, 0.24)):
                    k.box(x - 0.1, 0.05, -0.005, x + 0.1, h - 0.09, 0.016, HULL_D, bevel=0)
                    for j in range(2):
                        quad(k, x - 0.08, 0.08 + j * (h - 0.2) * 0.5, x + 0.08, 0.08 + j * (h - 0.2) * 0.5 + 0.035, 0.0175, *city_light(k, 0.3))
        # The gate glows; its doors stand half open.
        k.box(-0.24, 0.03, z - 0.04, 0.24, h - 0.02, z + 0.012, METAL_D, bevel=0.006)
        quad(k, -0.2, 0.04, 0.2, h - 0.06, z + 0.0135, 0x8FE8FF, DIM)
        for sx in (-1, 1):
            x0, x1 = sorted((sx * 0.085, sx * 0.2))
            k.box(x0, 0.04, z + 0.01, x1, h - 0.06, z + 0.024, METAL, bevel=0.003)
            strip(k, (sx * 0.088, 0.05, z + 0.026), (sx * 0.088, h - 0.07, z + 0.026), CYAN, 0.01)
            k.box(sx * 0.3 - 0.045, 0.03, z - 0.06, sx * 0.3 + 0.045, h + 0.06, z + 0.03, METAL, bevel=0.008, top=0.85)
            k.box(sx * 0.3 - 0.012, 0.1, z + 0.02, sx * 0.3 + 0.012, h, z + 0.032, MAGENTA, bevel=0, mat=LIGHT)
        sign(k, 0, h - 0.015, z - 0.02, 0.42, 0.1, CYAN, MAGENTA, seed=level + 2)
        k.box(-w * 0.45, h - 0.005, -d * 0.45, w * 0.45, h + 0.012, d * 0.45, METAL_D, bevel=0)
        with k.at(-0.12 if level < 3 else -0.14, h + 0.045, -0.03):
            helipad(k, 0.23, 0.0, deck=HULL_L, line=AMBER, lights=CYAN)
            if level >= 2:
                with k.at(0, 0.03, 0, yaw=35):
                    dropship(k)
        if level >= 3:
            with k.at(0.25, 0, -0.06):
                facade(k, 0.18, 0.32, h, h + 0.34, lit=0.6)
                roof(k, 0.18, 0.32, h + 0.34, units=0)
                mast(k, 0, h + 0.34, 0, 0.2)
        else:
            k.box(0.2, h, -0.16, 0.34, h + 0.1, 0.04, METAL, bevel=0.006)
    for x in (-0.14, 0.14):
        strip(k, (x, 0.037, 0.26), (x, 0.037, 0.46), AMBER, 0.012)
    return k, {}


def dropship(k):
    k.hull([(x * a, yy, z) for x in (-1, 1) for a, yy, z in ((0.05, 0.0, -0.13), (0.06, 0.0, 0.08), (0.025, 0.02, 0.17), (0.06, 0.06, -0.13), (0.05, 0.08, 0.04))], METAL_L)
    k.hull([(x * a, yy, z) for x in (-1, 1) for a, yy, z in ((0.035, 0.078, 0.0), (0.035, 0.078, 0.06), (0.018, 0.045, 0.14), (0.025, 0.1, 0.02))], 0x274E8E)
    for sx in (-1, 1):
        k.hull([(sx * xx, yy, z) for xx, yy, z in ((0.05, 0.03, -0.09), (0.05, 0.03, 0.03), (0.16, 0.05, -0.08), (0.16, 0.05, -0.02), (0.05, 0.045, -0.03))], METAL)
        with k.at(sx * 0.165, 0.045, -0.05):
            k.lathe([(0.03, -0.035), (0.036, 0.0), (0.03, 0.035)], METAL_D, n=9, dense=9)
            k.lathe([(0.026, -0.037), (0.0, -0.045)], CYAN, n=9, dense=9, mat=LIGHT)
            k.lathe([(0.024, 0.037), (0.0, 0.038)], CYAN, n=9, dense=9, mat=LIGHT)
    with k.at(yaw=180):
        quad(k, -0.04, 0.015, 0.04, 0.045, 0.1305, MAGENTA, LIGHT)


def keep(level):
    """The megatower: a stepped spire in a ring of skyscrapers, bridged, signed and crowned with light."""
    k = Kit(4007 + level)
    k.slab(1.0, 0.16, 0, 0.05, PAVE, bevel=0.01)
    for i, a, z in around(k, 1.94, 1.94):
        strip(k, (-a + 0.24, 0.052, z - 0.03), (a - 0.24, 0.052, z - 0.03), CYAN, 0.016)
    k.slab(0.9, 0.16, 0.05, 0.13, HULL_D, bevel=0.01)
    # Plaza wall with a gate of light.
    for i in range(4):
        with k.at(yaw=i * 90):
            for x0, x1 in (((-0.52, -0.2), (0.2, 0.52)) if i == 0 else ((-0.52, 0.52),)):
                k.hull([(x, yy, z) for x in (x0, x1) for yy, z in ((0.1, 0.88), (0.32, 0.82), (0.32, 0.68), (0.1, 0.68))], HULL)
                k.box(x0, 0.31, 0.67, x1, 0.335, 0.835, METAL, bevel=0)
                strip(k, (x0 + 0.01, 0.325, 0.84), (x1 - 0.01, 0.325, 0.84), CYAN, 0.014)
                n = max(1, round((x1 - x0) / 0.26))
                for j in range(n):
                    c = x0 + (x1 - x0) * (j + 0.5) / n
                    with k.at(c, 0.12, 0.877, pitch=-15):
                        k.box(-0.1, 0.02, -0.01, 0.1, 0.16, 0.012, METAL_D, bevel=0)
                        quad(k, -0.08, 0.04 + 0.05 * (j % 2), 0.08, 0.07 + 0.05 * (j % 2), 0.0135, (0x8FE8FF, MAGENTA)[(i + j) % 2], DIM)
    for sx in (-1, 1):
        k.box(sx * 0.235 - 0.05, 0.05, 0.7, sx * 0.235 + 0.05, 0.56, 0.93, METAL, bevel=0.01, top=0.8)
        k.box(sx * 0.235 - 0.014, 0.12, 0.9, sx * 0.235 + 0.014, 0.48, 0.934, MAGENTA, bevel=0, mat=LIGHT)
    k.box(-0.2, 0.42, 0.72, 0.2, 0.5, 0.88, METAL_D, bevel=0.006)
    sign(k, 0, 0.43, 0.88, 0.32, 0.065, AMBER, seed=3)
    for j in range(6):
        quad(k, -0.19, 0.08 + j * 0.057, 0.19, 0.115 + j * 0.057, 0.8, 0x6FDCFF, DIM)
    # Four skyscrapers on the corners, each of its own kind.
    top = lambda q: 1.02 + 0.12 * level + (0.0, 0.16, 0.3, 0.1)[q]
    for q, (sx, sz) in enumerate(((-1, 1), (1, 1), (1, -1), (-1, -1))):
        h = top(q) * (0.82 if sz > 0 else 1.0)
        with k.at(sx * 0.7, 0, sz * 0.7):
            if q == 0:
                facade(k, 0.36, 0.36, 0.1, h * 0.62, lit=0.5)
                facade(k, 0.27, 0.27, h * 0.62, h, hull=HULL_L, lit=0.55)
                roof(k, 0.36, 0.36, h * 0.62, units=0)
                roof(k, 0.27, 0.27, h, seed=3)
                sign(k, 0.0, 0.2, 0.185, 0.15, h * 0.36, MAGENTA, CYAN, seed=11)
                mast(k, 0.07, h, -0.05, 0.26)
            elif q == 1:
                # A round tower with rings of light.
                k.lathe([(0.2, 0.1), (0.18, h)], 0x35548C, n=14, dense=9)
                n = round((h - 0.16) / 0.085)
                for j in range(n):
                    yy = 0.15 + j * 0.085
                    r = 0.2 - 0.02 * (yy / h)
                    k.lathe([(r + 0.008, yy), (r + 0.008, yy + 0.022)], METAL, n=14, dense=9)
                    for i in range(14):
                        if k.rnd.random() < 0.5:
                            a0, a1 = (i + 0.08) * TAU / 14, (i + 0.92) * TAU / 14
                            c, m = city_light(k)
                            p = lambda a, y: (math.cos(a) * (r + 0.004), y, math.sin(a) * (r + 0.004))
                            k.faces([p(a1, yy + 0.03), p(a0, yy + 0.03), p(a0, yy + 0.078), p(a1, yy + 0.078)], [[0, 1, 2, 3]], [c], mat=m)
                k.lathe([(0.21, h - 0.01), (0.23, h + 0.02)], METAL_D, n=14, dense=9)
                with k.at(0, h + 0.05, 0):
                    helipad(k, 0.24, 0.0, deck=HULL_L, line=AMBER, lights=MAGENTA)
                    if level >= 2:
                        with k.at(0, 0.03, 0, yaw=-30, s=0.95):
                            dropship(k)
            elif q == 2:
                facade(k, 0.3, 0.4, 0.1, h, hull=0x55487C, lit=0.5, warm=0.35)
                roof(k, 0.3, 0.4, h, seed=8)
                with k.at(0.0, h * 0.98, 0):
                    k.hull([(x, yy, z) for z in (-0.2, 0.2) for x, yy in ((-0.15, 0.0), (0.15, 0.0), (0.15, 0.2))], 0x35548C)
                    strip(k, (-0.15, 0.006, 0.203), (0.15, 0.206, 0.203), MAGENTA, 0.014)
                sign(k, 0.06, h * 0.4, 0.205, 0.12, h * 0.42, AMBER, MAGENTA, seed=21)
            else:
                facade(k, 0.4, 0.34, 0.1, h * 0.8, lit=0.55)
                roof(k, 0.4, 0.34, h * 0.8, units=2, seed=5)
                facade(k, 0.2, 0.2, h * 0.8, h * 1.05, hull=HULL_L, lit=0.6)
                octo(k, 0.15, 0.02, h * 1.05, h * 1.05 + 0.2, METAL, 4)
                with k.at(-0.04, 0, 0):
                    sign(k, 0.0, h * 0.5, 0.172, 0.26, 0.12, CYAN, seed=31)
    # The spire: three setbacks, blades of light and a crown.
    y0, y1, y2, y3 = 0.12, 0.72 + 0.05 * level, 1.3 + 0.12 * level, 1.72 + 0.2 * level
    facade(k, 0.74, 0.74, y0, y1, lit=0.5)
    roof(k, 0.74, 0.74, y1, units=0)
    facade(k, 0.54, 0.54, y1, y2, hull=HULL, lit=0.5)
    roof(k, 0.54, 0.54, y2, units=0)
    facade(k, 0.36, 0.36, y2, y3, hull=HULL_L, lit=0.6)
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            k.hull([(sx * 0.03, yy, z) for sx in (-1, 1) for yy, z in ((y0, 0.5), (y0, 0.62), (y1 + 0.2, 0.5), (y1 + 0.2, 0.36))], METAL)
            strip(k, (0, y0 + 0.06, 0.624), (0, y1 + 0.18, 0.505), CYAN, 0.02)
            k.hull([(sx * 0.022, yy, z) for sx in (-1, 1) for yy, z in ((y1, 0.34), (y1, 0.44), (y2 + 0.16, 0.34), (y2 + 0.16, 0.24))], METAL_L)
            strip(k, (0, y1 + 0.04, 0.44), (0, y2 + 0.14, 0.345), MAGENTA, 0.016)
    with k.at():
        sign(k, 0.0, y1 + 0.1, 0.272, 0.19, y2 - y1 - 0.18, AMBER, CYAN, seed=40)
        k.hull([(a, (y0 + y1) / 2 + 0.06 + b, z) for a, b in ((0, 0.13), (0.13, 0), (0, -0.13), (-0.13, 0)) for z in (0.37, 0.39)], 0x1C2038)
        c = (y0 + y1) / 2 + 0.06
        for s, col, m in ((0.115, AMBER, LIGHT), (0.085, 0x2A4AB0, DIM), (0.05, AMBER, LIGHT)):
            k.faces([(0, c + s, 0.3915 + (0.115 - s) * 0.02), (-s, c, 0.3915 + (0.115 - s) * 0.02), (0, c - s, 0.3915 + (0.115 - s) * 0.02), (s, c, 0.3915 + (0.115 - s) * 0.02)], [[0, 1, 2, 3]], [col], mat=m)
    # Landing decks reach out of the spire.
    for i, (a, yy) in enumerate(((90, y1 + 0.28), (-90, y1 + 0.42), (0, y2 + 0.08))[:level]):
        with k.at(yaw=a):
            with k.at(0, yy, 0.47 if i < 2 else 0.36):
                k.box(-0.06, -0.05, -0.24, 0.06, -0.02, 0.02, METAL_D, bevel=0)
                helipad(k, 0.17, 0.0, deck=HULL_L, line=CYAN, lights=AMBER, n=12)
                if i != 1:
                    with k.at(0, 0.025, 0, yaw=60 * i + 20, s=0.9):
                        skycar(k, CYAN)
    # Bridges to the corner towers.
    for q in range(4):
        with k.at(yaw=q * 90 + 45):
            yy = 0.52 + 0.08 * (q % 2)
            k.box(-0.045, yy, 0.4, 0.045, yy + 0.07, 0.86, METAL_L, bevel=0.005)
            k.box(-0.0475, yy + 0.022, 0.42, 0.0475, yy + 0.046, 0.84, 0x8FE8FF, bevel=0, mat=DIM)
    # Crown.
    k.slab(0.21, 0.05, y3, y3 + 0.05, METAL, bevel=0.006)
    octo(k, 0.15, 0.13, y3 + 0.05, y3 + 0.16, 0x6FDCFF, 8)
    for i in range(8):
        a = (i + 0.5) * TAU / 8
        k.beam((math.cos(a) * 0.16, y3 + 0.04, math.sin(a) * 0.16), (math.cos(a) * 0.145, y3 + 0.17, math.sin(a) * 0.145), 0.016, METAL_L, bevel=0)
    octo(k, 0.17, 0.05, y3 + 0.16, y3 + 0.26, METAL_L, 8)
    k.lathe([(0.04, y3 + 0.24), (0.006, y3 + 0.72)], METAL_L, n=6, dense=9)
    for yy, r, c in ((y3 + 0.34, 0.15, MAGENTA), (y3 + 0.45, 0.1, CYAN)):
        k.sector_ring(r - 0.014, r + 0.014, yy, yy + 0.02, c, n=20, mat=LIGHT)
        for i in range(3):
            a = i * TAU / 3
            k.beam((0, yy + 0.01, 0), (math.cos(a) * r, yy + 0.01, math.sin(a) * r), 0.008, METAL_L, bevel=0)
    k.ball(0.035, 0xFFF0C8, 0, y3 + 0.73, 0, mat=LIGHT, n=10)
    return k, {}


LEVELED = dict(archer=archer, ballista=ballista, catapult=catapult, frost=frost, brazier=brazier, banner=banner, repeater=repeater,
               house=house, lumber=lumber, quarry=quarry, barracks=barracks, keep=keep)
SINGLE = dict(ballista_head=ballista_head, catapult_head=catapult_head, repeater_head=repeater_head, wall_block=wall_block)
