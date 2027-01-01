"""The Modern Age: concrete, glass and steel, helipads, radar and rockets (exported by stronghold.py)."""
from era_gunpowder import flames
from eraparts import *  # noqa: F401,F403

ROOF = 0x6E767E
OLIVE, OLIVE_D = 0x7C8660, 0x565E42
TARMAC = 0x5A6066
WHITE = 0xF2F5F6
LAMP = 0xFF5A3A


def pad(k, half=0.48, h=0.05, mark=True):
    """A concrete slab with a painted edge."""
    k.slab(half, 0.08, 0, h, CONC_D, bevel=0.008)
    if mark:
        for i, a, z in around(k, half * 2, half * 2):
            floor(k, -a + 0.1, z - 0.045, a - 0.1, z - 0.03, h + 0.002, HAZARD)


def panels(k, w, d, y0, y1, color=CONC, seams=3, joint=None):
    """A concrete box with joints and tie holes."""
    k.box(-w / 2, y0, -d / 2, w / 2, y1, d / 2, color, bevel=0.008)
    dark = joint or mix(color, 0x30343A, 0.4)
    for i, a, z in around(k, w, d):
        for s in range(1, seams):
            x = -a + 2 * a * s / seams
            quad(k, x - 0.003, y0 + 0.01, x + 0.003, y1 - 0.01, z + 0.0015, dark)
        n = max(1, round((y1 - y0) / 0.16))
        for j in range(1, n):
            y = y0 + (y1 - y0) * j / n
            quad(k, -a + 0.01, y - 0.003, a - 0.01, y + 0.003, z + 0.0015, dark)


def glazing(k, w, d, y0, y1, cols=0.08, rows=0.09, lit=0.35, frame=WHITE, walls=(0, 1, 2, 3)):
    """A curtain wall: glass with thin mullions; some rooms have their lights on."""
    k.box(-w / 2, y0, -d / 2, w / 2, y1, d / 2, mix(GLASS_D, 0x101820, 0.3), bevel=0)
    for i, a, z in around(k, w, d):
        if i not in walls:
            continue
        nx, ny = max(2, round(2 * a / cols)), max(1, round((y1 - y0) / rows))
        cw, rh = 2 * a / nx, (y1 - y0) / ny
        for x in range(nx):
            for y in range(ny):
                on = k.rnd.random() < lit
                c = 0xFFDF9A if on else mix(GLASS, k.rnd.choice((GLASS_L, GLASS_D)), k.rnd.uniform(0, 0.7))
                quad(k, -a + x * cw + 0.004, y0 + y * rh + 0.004, -a + (x + 1) * cw - 0.004, y0 + (y + 1) * rh - 0.004, z + 0.002, c, GLOW if on else GLOSS)
        for y in range(1, ny):
            k.box(-a, y0 + y * rh - 0.004, z, a, y0 + y * rh + 0.004, z + 0.008, frame, bevel=0)
        for x in (-a, a):
            k.box(x - 0.008, y0, z - 0.008, x + 0.008, y1, z + 0.01, frame, bevel=0)


def flat_roof(k, w, d, y, color=ROOF, edge=CONC_L, h=0.03):
    """Gravel roof behind a parapet."""
    for i, a, z in around(k, w, d):
        k.box(-a - 0.008, y - 0.01, z - 0.022, a + 0.008, y + h, z + 0.01, edge, bevel=0)
    k.box(-w / 2 + 0.01, y - 0.01, -d / 2 + 0.01, w / 2 - 0.01, y + 0.005, d / 2 - 0.01, color, bevel=0)


def solar(k, x, z, y, w=0.16, d=0.1):
    with k.at(x, y + 0.03, z, pitch=24):
        k.box(-w / 2, 0, -d / 2, w / 2, 0.01, d / 2, 0xC8D0D8, bevel=0)
        for i in range(3):
            for j in range(2):
                floor(k, -w / 2 + w * i / 3 + 0.004, -d / 2 + d * j / 2 + 0.004, -w / 2 + w * (i + 1) / 3 - 0.004, -d / 2 + d * (j + 1) / 2 - 0.004, 0.012, 0x25467E, GLOSS)
    for s in (-1, 1):
        k.beam((x + s * w * 0.35, y, z - d * 0.3), (x + s * w * 0.35, y + 0.055, z - d * 0.3), 0.01, STEEL_D, bevel=0)


def mast(k, x, z, y, h, lamp=True):
    with k.at(x, y, z):
        k.lathe([(0.012, 0), (0.006, h)], STEEL_L, n=5)
        for q in (0.45, 0.65, 0.82):
            k.beam((-0.045 * (1.3 - q), h * q, 0), (0.045 * (1.3 - q), h * q, 0), 0.007, STEEL_L, bevel=0)
        if lamp:
            k.ball(0.016, LAMP, 0, h + 0.01, 0, mat=GLOW, n=7)


def archer(level):
    """A concrete watchtower with a glazed guard room under an open, sandbagged roof."""
    k = Kit(3011 + level)
    y = (0.52, 0.68, 0.86)[level - 1]
    pad(k)
    w = 0.5
    panels(k, w, w, 0.04, y - 0.2, CONC)
    for i, a, z in around(k, w, w):
        k.box(-0.07, 0.05, z, 0.07, y - 0.24, z + 0.018, BLUE if i % 2 == 0 else CONC_L, bevel=0.004)
        if i == 0:
            k.box(-0.05, 0.05, z + 0.01, 0.05, 0.22, z + 0.028, STEEL_D, bevel=0.004)
            quad(k, -0.03, 0.15, 0.03, 0.19, z + 0.03, 0xFFDF9A, GLOW)
    glazing(k, 0.56, 0.56, y - 0.2, y - 0.07, cols=0.11, rows=0.14, lit=0.3)
    k.slab(0.42, 0.08, y - 0.07, y - 0.002, CONC_L, bevel=0.01)
    k.slab(0.385, 0.07, y - 0.01, y + 0.001, ROOF, bevel=0)
    sandbags(k, 0.42, y - 0.002, 10, 350, rows=2 if level > 1 else 1, n=16)
    if level >= 2:
        crate(k, -0.2, -0.22, y, 0.1, 15, OLIVE)
        mast(k, 0.28, -0.28, y, 0.5)
    if level >= 3:
        for sx in (-1, 1):
            with k.at(sx * 0.3, y - 0.14, 0.31, pitch=24):
                k.box(-0.05, -0.03, 0, 0.05, 0.04, 0.035, STEEL_D, bevel=0.004)
                quad(k, -0.04, -0.02, 0.04, 0.03, 0.037, 0xFFF4C8, GLOW)
        with k.at(-0.29, y + 0.02, -0.1, yaw=40, pitch=35, s=0.8):
            dish(k, 0.1)
    return k, {"headY": y}


def bunker(k, y, level, color=CONC, r=0.45):
    """A sloped concrete emplacement."""
    pad(k, 0.49, 0.045, mark=False)
    k.slab(r, 0.13, 0.04, y - 0.05, color, top=0.86, bevel=0.01)
    k.slab(r * 0.95, 0.12, y - 0.055, y - 0.002, CONC_L, bevel=0.012)
    k.slab(r * 0.86, 0.11, y - 0.01, y + 0.001, ROOF, bevel=0)
    for i in range(4):
        with k.at(yaw=i * 90):
            z = r * 0.965
            with k.at(0, 0.05, z, pitch=-math.degrees(math.atan2(r * 0.14, y - 0.1))):
                h = y - 0.13
                if i % 2 == 0:
                    k.box(-0.16, h * 0.5, -0.02, 0.16, h * 0.5 + 0.06, 0.006, 0x20262C, bevel=0)
                    k.box(-0.18, h * 0.5 + 0.06, -0.03, 0.18, h * 0.5 + 0.085, 0.03, CONC_L, bevel=0.004)
                else:
                    k.box(-0.13, 0.0, -0.02, 0.13, h * 0.82, 0.01, BLUE, bevel=0.005)
                    quad(k, -0.1, h * 0.36, 0.1, h * 0.44, 0.0115, WHITE)
        if level >= 2:
            with k.at(yaw=i * 90 + 45):
                zz = r * math.sqrt(2) - 0.14
                with k.at(0, 0, zz):
                    k.box(-0.06, 0.04, -0.04, 0.06, y + 0.02, 0.03, CONC_D, top=0.85, bevel=0.008)
                    stripes(k, -0.05, y - 0.07, 0.05, y - 0.02, 0.032, n=4)
                    if level >= 3:
                        k.ball(0.022, LAMP, 0, y + 0.035, -0.01, mat=GLOW, n=8)


def ballista(level):
    k = Kit(3031 + level)
    y = (0.38, 0.52, 0.68)[level - 1]
    bunker(k, y, level)
    return k, {"headY": y + 0.002}


def turntable(k, r=0.19):
    k.lathe([(r, 0), (r, 0.03), (r - 0.04, 0.05)], STEEL_D, n=18, dense=9)
    k.lathe([(r - 0.05, 0.05), (r - 0.07, 0.11)], OLIVE_D, n=14, dense=9)


def ballista_head():
    """Twin anti-tank missile launcher with a sight."""
    k = Kit(3071)
    turntable(k)
    k.box(-0.07, 0.08, -0.09, 0.07, 0.3, 0.07, OLIVE, bevel=0.014, top=0.8)
    for sx in (-1, 1):
        k.box(sx * 0.16 - 0.072, 0.2, -0.3, sx * 0.16 + 0.072, 0.35, 0.36, OLIVE, bevel=0.014)
        for z in (-0.18, 0.05, 0.27):
            k.box(sx * 0.16 - 0.078, 0.195, z - 0.014, sx * 0.16 + 0.078, 0.356, z + 0.014, OLIVE_D, bevel=0)
        k.box(sx * 0.16 - 0.052, 0.222, 0.35, sx * 0.16 + 0.052, 0.328, 0.366, 0x1A1E22, bevel=0)
        with k.at(sx * 0.16, 0.275, 0.33, pitch=90):
            k.lathe([(0.042, 0), (0.042, 0.03), (0.0, 0.09)], LAMP, n=10, dense=9, colors=[WHITE, 0xE8442E])
    k.box(-0.045, 0.3, -0.06, 0.045, 0.41, 0.09, STEEL_D, bevel=0.01)
    quad(k, -0.03, 0.335, 0.03, 0.39, 0.092, GLASS_L, GLOSS)
    k.box(-0.24, 0.255, -0.04, 0.24, 0.285, 0.0, STEEL_D, bevel=0)
    return k, {}


def catapult(level):
    k = Kit(3051 + level)
    y = (0.24, 0.34, 0.48)[level - 1]
    pad(k, 0.49, 0.045, mark=False)
    k.lathe([(0.47, 0.04), (0.45, y - 0.01)], CONC, n=8, phase=math.pi / 8, dense=9)
    for i in range(8):
        with k.at(yaw=i * 45):
            z = 0.46 * math.cos(math.pi / 8)
            if i % 2:
                stripes(k, -0.13, y - 0.085, 0.13, y - 0.03, z + 0.006, n=5)
            elif y > 0.3:
                k.box(-0.11, 0.07, z - 0.02, 0.11, y - 0.05, z + 0.012, BLUE, bevel=0.005)
    k.sector_ring(0.38, 0.475, y - 0.02, y + 0.05, CONC_L, n=8)
    k.lathe([(0.4, y - 0.02), (0.4, y + 0.002)], TARMAC, n=16)
    k.sector_ring(0.3, 0.315, y, y + 0.006, HAZARD, n=20)
    for i in range(2 + level):
        a = math.radians(205 + i * 17)
        with k.at(math.cos(a) * 0.33, y, math.sin(a) * 0.33):
            k.lathe([(0.024, 0), (0.024, 0.14), (0.0, 0.2)], WHITE, n=8, dense=9, colors=[WHITE, 0xE8442E])
    if level >= 3:
        for sx in (-1, 1):
            with k.at(sx * 0.36, y + 0.04, -0.2):
                k.beam((0, 0, 0), (0, 0.28, 0), 0.016, STEEL_D, bevel=0)
                with k.at(0, 0.28, 0.01, pitch=30):
                    k.box(-0.04, -0.025, 0, 0.04, 0.025, 0.025, STEEL_D, bevel=0)
                    quad(k, -0.034, -0.02, 0.034, 0.02, 0.0265, 0xFFF4C8, GLOW)
    return k, {"headY": y + 0.004}


def catapult_head():
    """A rocket battery: twelve tubes in a tilted box."""
    k = Kit(3072)
    turntable(k, 0.22)
    for sx in (-1, 1):
        k.hull([(sx * (0.2 + d), yy, z) for d in (0, 0.03) for yy, z in ((0.05, -0.16), (0.05, 0.12), (0.26, 0.02), (0.26, -0.06))], OLIVE_D)
    with k.at(0, 0.24, -0.02, pitch=-36):
        k.box(-0.19, -0.1, -0.26, 0.19, 0.13, 0.28, OLIVE, bevel=0.014)
        for z in (-0.2, 0.0, 0.2):
            k.box(-0.198, -0.108, z - 0.014, 0.198, 0.138, z + 0.014, OLIVE_D, bevel=0)
        for i in range(4):
            for j in range(3):
                x, yy = (i - 1.5) * 0.09, 0.015 + (j - 1) * 0.07
                with k.at(x, yy, 0.281, pitch=90):
                    k.lathe([(0.036, 0), (0.036, 0.005), (0.03, 0.006), (0.0, 0.004)], 0x22282C, n=9, dense=9)
                    k.lathe([(0.024, 0.0), (0.0, 0.035)], 0xE8442E if (i + j) % 2 else WHITE, n=8, dense=9)
        for sx in (-1, 1):
            tube(k, (sx * 0.12, -0.1, -0.05), (sx * 0.12, -0.13, 0.1), 0.02, STEEL_L, mat=GLOSS)
    tube(k, (0, 0.08, 0.1), (0, 0.24, 0.17), 0.024, STEEL_L, mat=GLOSS)
    return k, {}


def frost(level):
    """A cryogenic plant: white spheres, frosted pipes and a glowing core."""
    k = Kit(3081 + level)
    y = (0.42, 0.54, 0.68)[level - 1]
    pad(k)
    k.slab(0.3, 0.1, 0.045, y - 0.04, CONC, bevel=0.01)
    for i in range(4):
        with k.at(yaw=i * 90):
            k.box(-0.13, 0.1, 0.28, 0.13, y - 0.1, 0.315, BLUE, bevel=0.005)
            quad(k, -0.07, y * 0.42, 0.07, y * 0.42 + 0.05, 0.317, WHITE)
        with k.at(yaw=i * 90 + 45):
            with k.at(0, 0, 0.42):
                hh = 0.24 + 0.05 * level
                k.lathe([(0.075, 0.045), (0.075, hh), (0.05, hh + 0.045), (0.0, hh + 0.06)], WHITE, n=12, dense=9, mat=GLOSS)
                k.lathe([(0.0775, hh * 0.6), (0.0775, hh * 0.6 + 0.03)], ICE_D, n=12, dense=9)
                pipe(k, [(0, hh + 0.05, 0), (0, hh + 0.1, 0), (0, hh + 0.1, -0.16)], 0.013, 0xD4E8F2)
    k.lathe([(0.34, y - 0.05), (0.36, y - 0.02), (0.36, y + 0.005)], CONC_L, n=18, dense=9)
    railing(k, [(math.cos(i * TAU / 10) * 0.345, y + 0.005, math.sin(i * TAU / 10) * 0.345) for i in range(10)], h=0.07, color=HAZARD, closed=True, step=0.3)
    # Core: a glowing sphere held by white ribs.
    cy = y + 0.24
    k.lathe([(0.12, y), (0.09, y + 0.07)], STEEL_D, n=12, dense=9)
    prof = [(0.0, cy - 0.19)] + [(math.sin(t * math.pi / 8) * 0.19, cy - math.cos(t * math.pi / 8) * 0.19) for t in range(1, 8)] + [(0.0, cy + 0.19)]
    k.lathe(prof, ICE, n=16, mat=FROST, dense=9)
    for i in range(4):
        with k.at(yaw=i * 45):
            pts = [(math.sin(t * math.pi / 8) * 0.2, cy - math.cos(t * math.pi / 8) * 0.2, 0) for t in range(0, 9)]
            for s in (-1, 1):
                for a, b in zip(pts, pts[1:]):
                    k.beam((a[0] * s, a[1], 0), (b[0] * s, b[1], 0), 0.02, WHITE, bevel=0)
    k.lathe([(0.05, cy + 0.18), (0.04, cy + 0.24), (0.0, cy + 0.25)], STEEL_L, n=8, mat=GLOSS, dense=9)
    return k, {"headY": y + 0.5}


def brazier(level):
    """A gas flare: burner ring over valves and tanks."""
    k = Kit(3091 + level)
    y = (0.42, 0.53, 0.66)[level - 1]
    pad(k)
    k.lathe([(0.22, 0.045), (0.2, y)], STEEL_L, n=16, mat=GLOSS, dense=9)
    for f in (0.3, 0.65):
        k.lathe([(0.225, y * f), (0.225, y * f + 0.03)], HAZARD, n=16, dense=9)
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            k.beam((0, 0.05, 0.42), (0, y, 0.28), 0.034, STEEL_D, bevel=0)
            k.beam((0, y * 0.5, 0.35), (0, y * 0.5, 0.18), 0.022, STEEL_D, bevel=0)
        with k.at(yaw=i * 90):
            if i % 2 == 0:
                with k.at(0, 0.115, 0.36, roll=90):
                    k.lathe([(0.0, -0.14), (0.05, -0.13), (0.068, -0.09), (0.068, 0.09), (0.05, 0.13), (0.0, 0.14)], 0xE8442E, n=12, mat=GLOSS, dense=9)
                    k.lathe([(0.07, -0.02), (0.07, 0.02)], WHITE, n=12, dense=9)
            else:
                pipe(k, [(0, 0.05, 0.38), (0, 0.24, 0.38), (0, 0.24, 0.2)], 0.022, HAZARD, collar=STEEL_D)
                with k.at(0, 0.27, 0.38):
                    k.sector_ring(0.03, 0.04, 0, 0.01, 0xE8442E, n=10)
    k.lathe([(0.2, y - 0.03), (0.35, y + 0.05), (0.37, y + 0.16), (0.37, y + 0.18), (0.31, y + 0.18), (0.29, y + 0.1)], STEEL, n=18, mat=GLOSS, dense=9, colors=[STEEL_D, STEEL, HAZARD, STEEL_L, SOOT])
    k.lathe([(0.3, y + 0.11), (0.0, y + 0.13)], FIRE, n=18, mat=GLOW, dense=9)
    flames(k, y + 0.11, 0.95 + 0.1 * level)
    if level >= 2:
        for i in range(8):
            a = i * TAU / 8
            k.box(math.cos(a) * 0.37 - 0.02, y + 0.14, math.sin(a) * 0.37 - 0.02, math.cos(a) * 0.37 + 0.02, y + 0.24, math.sin(a) * 0.37 + 0.02, STEEL_D, bevel=0)
    return k, {"headY": y + 0.36}


def banner(level):
    """A radio tower with a turning dish and the colours on a screen."""
    k = Kit(3131 + level)
    pad(k)
    k.box(-0.3, 0.045, -0.26, 0.02, 0.24, 0.1, CONC_L, bevel=0.008)
    with k.at(-0.14, 0, -0.08):
        flat_roof(k, 0.32, 0.36, 0.24)
        fan(k, -0.05, 0.245, -0.05, 0.05)
    quad(k, -0.27, 0.12, -0.02, 0.19, 0.102, 0xFFDF9A, GLOW)
    top = 1.18 + 0.1 * level
    b, t = 0.16, 0.05
    with k.at(0.16, 0, 0.0):
        corner = lambda f, sx, sz: (sx * (b + (t - b) * f), 0.045 + (top - 0.045) * f, sz * (b + (t - b) * f))
        for sx in (-1, 1):
            for sz in (-1, 1):
                k.beam(corner(0, sx, sz), corner(1, sx, sz), 0.022, WHITE, bevel=0)
        n = 6
        for j in range(n):
            f0, f1 = j / n, (j + 1) / n
            col = LAMP if j % 2 else WHITE
            for (p, q) in (((-1, 1), (1, 1)), ((1, 1), (1, -1)), ((1, -1), (-1, -1)), ((-1, -1), (-1, 1))):
                k.beam(corner(f0, *p), corner(f1, *q), 0.011, col, bevel=0)
                k.beam(corner(f1, *p), corner(f1, *q), 0.011, col, bevel=0)
        k.box(-0.08, top - 0.005, -0.08, 0.08, top + 0.02, 0.08, CONC_D, bevel=0)
        mast(k, 0, 0, top + 0.02, 0.3)
        for i in range(level):
            with k.at(0, top * (0.86 - 0.17 * i), 0, yaw=(30, -100, 150)[i]):
                with k.at(0, 0, 0.1, pitch=78):
                    dish(k, 0.1)
        # The screen with the colours.
        with k.at(0, 0.58, 0.14):
            k.box(-0.3, 0, 0, 0.3, 0.36, 0.035, STEEL_D, bevel=0.008)
            quad(k, -0.28, 0.02, 0.28, 0.34, 0.036, BLUE, GLOSS)
            quad(k, -0.28, 0.02, 0.28, 0.05, 0.0375, GOLD)
            k.hull([(a, 0.19 + b2, z) for a, b2 in ((0, 0.11), (0.1, 0), (0, -0.11), (-0.1, 0)) for z in (0.036, 0.046)], GOLD, mat=GLOSS)
    return k, {}


def repeater(level):
    k = Kit(3101 + level)
    y = (0.36, 0.48, 0.62)[level - 1]
    pad(k)
    k.slab(0.4, 0.12, 0.045, y - 0.03, CONC, top=0.9, bevel=0.01)
    for i in range(4):
        with k.at(yaw=i * 90):
            with k.at(0, 0.05, 0.402, pitch=-math.degrees(math.atan2(0.04, y - 0.08))):
                h = y - 0.13
                k.box(-0.17, 0.0, -0.02, 0.17, h, 0.012, BLUE if i % 2 == 0 else STEEL_L, bevel=0.005)
                for j in range(3):
                    quad(k, -0.12, h * 0.25 + j * h * 0.2, 0.12, h * 0.25 + j * h * 0.2 + 0.016, 0.0135, 0x2A3036)
        if level >= 2:
            with k.at(yaw=i * 90 + 45):
                k.box(-0.055, y - 0.02, 0.4, 0.055, y + 0.05, 0.45, HAZARD if level >= 3 else CONC_L, bevel=0.006)
    k.slab(0.42, 0.13, y - 0.04, y - 0.002, CONC_L, bevel=0.01)
    k.lathe([(0.3, y - 0.01), (0.3, y + 0.002)], ROOF, n=18)
    return k, {"headY": y + 0.004}


def repeater_head():
    """A radar-guided rotary gun under its white dome."""
    k = Kit(3121)
    k.lathe([(0.2, 0), (0.2, 0.04), (0.17, 0.06)], STEEL_D, n=16, dense=9)
    for sx in (-1, 1):
        k.box(sx * 0.14 - 0.03, 0.05, -0.12, sx * 0.14 + 0.03, 0.34, 0.09, WHITE, bevel=0.012, top=0.85)
    k.box(-0.11, 0.1, -0.16, 0.11, 0.3, 0.14, STEEL_L, bevel=0.014)
    k.lathe([(0.11, 0.3), (0.13, 0.33), (0.13, 0.52), (0.11, 0.59), (0.06, 0.635), (0.0, 0.645)], WHITE, n=16, dense=9, mat=GLOSS)
    k.lathe([(0.1325, 0.38), (0.1325, 0.4)], BLUE, n=16, dense=9)
    with k.at(0, 0.2, 0.14, pitch=90):
        for i in range(6):
            a = i * TAU / 6
            tube(k, (math.cos(a) * 0.042, 0, math.sin(a) * 0.042), (math.cos(a) * 0.042, 0.38, math.sin(a) * 0.042), 0.015, STEEL_D, n=6, mat=GLOSS)
        for yy in (0.03, 0.2, 0.34):
            k.lathe([(0.0, yy), (0.066, yy), (0.066, yy + 0.022), (0.0, yy + 0.022)], STEEL, n=14, mat=GLOSS, dense=9)
    with k.at(0, 0.13, -0.05, roll=90):
        k.lathe([(0.1, -0.09), (0.1, 0.09)], OLIVE, n=14)
    return k, {}


def wall_block():
    k = Kit(3009)
    k.hull([(x, yy, z) for x in (-0.5, 0.5) for yy, z in ((0, -0.38), (0, 0.38), (0.06, 0.38), (0.16, 0.2), (0.16, -0.2), (0.06, -0.38))], CONC_D)
    for x in (-0.25, 0.25):
        k.box(x - 0.246, 0.1, -0.16, x + 0.246, 0.5, 0.16, CONC, bevel=0.012, top=0.99)
    k.box(-0.5, 0.1, -0.13, 0.5, 0.48, 0.13, CONC_D, bevel=0)
    for side in (0, 180):
        with k.at(yaw=side):
            for x in (-0.25, 0.25):
                stripes(k, x - 0.2, 0.19, x + 0.2, 0.245, 0.161, n=6)
                quad(k, x - 0.1, 0.34, x + 0.1, 0.4, 0.161, BLUE)
    k.box(-0.5, 0.49, -0.11, 0.5, 0.52, 0.11, CONC_L, bevel=0.006)
    for x in (-0.45, 0.0, 0.45):
        k.beam((x, 0.51, 0), (x, 0.66, 0), 0.016, STEEL_D, bevel=0)
    # Coils of wire.
    for i in range(10):
        a = i * 0.1 - 0.5
        r = 0.055
        ring = [(a + 0.1 * q / 6, 0.6 + math.sin(q * TAU / 6) * r, math.cos(q * TAU / 6) * r) for q in range(7)]
        for p, q in zip(ring, ring[1:]):
            k.beam(p, q, 0.007, STEEL_L, bevel=0)
    return k, {}


def house(level):
    """An apartment block: balconies, glass, and a garden on the roof."""
    k = Kit(3141 + level)
    w, d = 0.62, 0.52
    floors = (2, 3, 5)[level - 1]
    fh = 0.165
    h = 0.06 + floors * fh
    k.box(-0.42, 0, -0.38, 0.42, 0.02, 0.42, 0xB4BABC, bevel=0.005)
    with k.at(0, 0, -0.05):
        k.box(-w / 2, 0.02, -d / 2, w / 2, h, d / 2, WHITE, bevel=0.006)
        for i, a, z in around(k, w, d):
            for f in range(floors):
                y = 0.06 + f * fh
                if i == 0 and f:
                    # Balconies with glass fronts and plants.
                    for x in (-0.155, 0.155):
                        on = k.rnd.random() < 0.6
                        quad(k, x - 0.1, y + 0.012, x + 0.1, y + 0.125, z + 0.003, 0xFFDF9A if on else GLASS, GLOW if on else GLOSS)
                        for q in (-0.1, 0.0, 0.1):
                            k.box(x + q - 0.004, y + 0.012, z, x + q + 0.004, y + 0.125, z + 0.008, STEEL_D, bevel=0)
                        k.box(x - 0.13, y - 0.012, z, x + 0.13, y + 0.008, z + 0.095, CONC_L, bevel=0)
                        k.box(x - 0.13, y + 0.008, z + 0.085, x + 0.13, y + 0.06, z + 0.092, (BLUE_L, 0x7CC4D8)[(f + (x > 0)) % 2], bevel=0, mat=GLOSS)
                        if k.rnd.random() < 0.7:
                            bush(k, x + 0.07, z + 0.05, y + 0.005, 0.026)
                elif i == 0:
                    quad(k, -a + 0.03, y - 0.03, -0.08, y + 0.1, z + 0.003, 0xFFDF9A, GLOW)
                    quad(k, 0.08, y - 0.03, a - 0.03, y + 0.1, z + 0.003, GLASS, GLOSS)
                    k.box(-0.06, 0.02, z - 0.01, 0.06, y + 0.09, z + 0.012, BLUE, bevel=0)
                    k.box(-0.1, y + 0.105, z, 0.1, y + 0.12, z + 0.1, BLUE, bevel=0)
                else:
                    for x in (-0.16, 0.0, 0.16):
                        on = k.rnd.random() < 0.45
                        k.box(x - 0.056, y + 0.018, z - 0.003, x + 0.056, y + 0.122, z + 0.006, STEEL_L, bevel=0)
                        quad(k, x - 0.05, y + 0.024, x - 0.003, y + 0.116, z + 0.0075, 0xFFDF9A if on else GLASS, GLOW if on else GLOSS)
                        quad(k, x + 0.003, y + 0.024, x + 0.05, y + 0.116, z + 0.0075, 0xFFDF9A if on else GLASS_D, GLOW if on else GLOSS)
                if f:
                    k.box(-a - 0.004, y - 0.016, z - 0.01, a + 0.004, y - 0.006, z + 0.006, CONC_D, bevel=0)
        k.box(-w / 2 - 0.006, 0.02, -0.06, -w / 2 + 0.02, h + 0.02, 0.06, TERRA, bevel=0) if level > 1 else None
        flat_roof(k, w, d, h)
        k.box(0.08, h, -0.2, 0.24, h + 0.1, -0.06, WHITE, bevel=0.005)
        quad(k, 0.13, h + 0.01, 0.19, h + 0.08, -0.058, STEEL_D)
        fan(k, -0.2, h + 0.005, -0.14, 0.05)
        if level >= 2:
            solar(k, -0.04, 0.02, h + 0.005, 0.2, 0.13)
            for x in (-0.22, 0.2):
                k.box(x - 0.06, h, 0.1, x + 0.06, h + 0.03, 0.2, TERRA_D, bevel=0)
                bush(k, x - 0.02, 0.15, h + 0.02, 0.036)
                bush(k, x + 0.03, 0.14, h + 0.02, 0.028, 0x86B84C)
        if level >= 3:
            mast(k, 0.2, -0.12, h + 0.1, 0.22)
    # A car and a tree in front.
    with k.at(0.25, 0.02, 0.33, yaw=90, s=0.8):
        car(k, (0xE8442E, 0xF2B632, 0x3E8EDC)[level - 1])
    tree(k, -0.34, 0.33, 0.02, 1.0)
    return k, {}


def car(k, color):
    k.box(-0.055, 0.02, -0.12, 0.055, 0.065, 0.12, color, bevel=0.01, mat=GLOSS)
    k.box(-0.046, 0.06, -0.075, 0.046, 0.1, 0.05, GLASS_D, bevel=0.01, top=0.84, mat=GLOSS)
    k.box(-0.04, 0.098, -0.05, 0.04, 0.104, 0.03, color, bevel=0)
    for sx in (-1, 1):
        for z in (-0.075, 0.075):
            with k.at(sx * 0.05, 0.022, z, roll=90):
                k.lathe([(0.022, -0.01), (0.022, 0.01)], 0x22262A, n=8)
        quad(k, sx * 0.035 - 0.01, 0.038, sx * 0.035 + 0.01, 0.052, 0.1215, 0xFFF4C8, GLOW)


def container(k, x, y, z, color, l=0.26, yaw=0.0):
    with k.at(x, y, z, yaw=yaw):
        k.box(-l / 2, 0, -0.055, l / 2, 0.11, 0.055, color, bevel=0.003)
        for i, a, zz in around(k, l, 0.11):
            n = max(3, round(a * 2 / 0.022))
            for j in range(0, n, 2):
                xx = -a + 2 * a * j / n
                quad(k, xx + 0.003, 0.012, xx + 2 * a / n, 0.098, zz + 0.0015, mix(color, 0x101418, 0.25))


def lumber(level):
    """A timber yard: a hall with a solar roof, containers and a fork lift."""
    k = Kit(3151 + level)
    w, d = 0.6, 0.44
    h = 0.27 + 0.03 * level
    k.box(-0.47, 0, -0.45, 0.47, 0.015, 0.47, 0xA8AEB0, bevel=0)
    with k.at(-0.12, 0.01, -0.18):
        k.box(-w / 2, 0, -d / 2, w / 2, h, d / 2, CONC_L, bevel=0.005)
        for i, a, z in around(k, w, d):
            n = round(2 * a / 0.035)
            for j in range(0, n, 2):
                x = -a + 2 * a * j / n
                quad(k, x + 0.002, 0.01, x + 2 * a / n, h - 0.05, z + 0.0015, CONC_D)
            k.box(-a, h - 0.05, z - 0.003, a, h - 0.01, z + 0.006, 0x4E9A5A, bevel=0)
        for x in (-0.14, 0.13):
            k.box(x - 0.11, 0, d / 2, x + 0.11, 0.2, d / 2 + 0.01, STEEL_D, bevel=0)
            for j in range(5):
                quad(k, x - 0.1, 0.01 + j * 0.037, x + 0.1, 0.04 + j * 0.037, d / 2 + 0.0115, 0xE0E5E8 if x < 0 else 0xFFDF9A, MATTE if x < 0 else GLOW)
        with k.at(0, h, 0):
            k.hull([(x, yy, z) for z in (-d / 2 - 0.01, d / 2 + 0.01) for x, yy in ((-w / 2 - 0.015, -0.01), (w / 2 + 0.015, -0.01), (0, 0.1))], ROOF)
            for sx in (-1, 1):
                for j in range(3):
                    z0, z1 = -d / 2 + 0.02 + j * 0.138, -d / 2 + 0.145 + j * 0.138
                    p = lambda f, z: (sx * (w / 2 + 0.015) * (1 - f), -0.01 + 0.11 * f + 0.005, z)
                    for f0, f1 in ((0.12, 0.48), (0.52, 0.88)):
                        q = [p(f0, z0), p(f0, z1), p(f1, z1), p(f1, z0)]
                        k.faces(q, [[0, 1, 2, 3] if sx < 0 else [3, 2, 1, 0]], [0x2C4F8E], mat=GLOSS)
    for i in range(1 + level):
        for q in range(4):
            k.box(-0.4 + q * 0.065, 0.02 + i * 0.045, 0.16, -0.345 + q * 0.065, 0.058 + i * 0.045, 0.42, mix(WOOD_L, 0xFFE8C0, k.rnd.uniform(0, 0.5)), bevel=0)
    container(k, 0.34, 0.015, -0.26, 0x3E8EDC, yaw=90)
    if level >= 2:
        container(k, 0.34, 0.125, -0.24, 0xE8743A, yaw=90)
    if level >= 3:
        container(k, 0.34, 0.235, -0.27, 0x4E9A5A, yaw=90)
    with k.at(0.1, 0.015, 0.28, yaw=-60):
        k.box(-0.05, 0.02, -0.08, 0.05, 0.08, 0.06, HAZARD, bevel=0.008)
        for sx in (-1, 1):
            for z in (-0.06, 0.05):
                k.beam((sx * 0.042, 0.08, z), (sx * 0.038, 0.17, z - 0.005), 0.009, STEEL_D, bevel=0)
                with k.at(sx * 0.05, 0.024, z * 0.9, roll=90):
                    k.lathe([(0.025, -0.01), (0.025, 0.01)], 0x22262A, n=8)
            k.beam((sx * 0.03, 0.01, 0.07), (sx * 0.03, 0.2, 0.07), 0.012, STEEL_D, bevel=0)
            k.box(sx * 0.03 - 0.008, 0.05, 0.07, sx * 0.03 + 0.008, 0.058, 0.17, STEEL_L, bevel=0)
        k.box(-0.046, 0.168, -0.07, 0.046, 0.178, 0.055, HAZARD, bevel=0)
        k.box(-0.09, 0.058, 0.08, 0.09, 0.1, 0.16, WOOD_L, bevel=0)
    return k, {}


def quarry(level):
    """An open pit: excavator, conveyor belt and heaps of crushed stone."""
    k = Kit(3161 + level)
    for i, (x, z, r) in enumerate(((-0.34, -0.34, 0.15), (-0.12, -0.4, 0.12), (-0.43, -0.12, 0.09))):
        k.rock(r * (1 + 0.05 * level), x, r * 0.55, z, color=ROCK if i % 2 else 0xA49C90, seed=i + 33)
    for x, z, r, h in ((0.33, 0.1, 0.16, 0.17 + 0.03 * level), (0.3, 0.36, 0.1, 0.1))[:1 + (level > 1)]:
        with k.at(x, 0, z):
            k.lathe([(r, 0), (r * 0.62, h * 0.45), (r * 0.2, h * 0.9), (0, h)], 0xC8C2B4, n=12, jitter=0.1)
    # Conveyor from the crusher to the heap.
    k.box(-0.05, 0, -0.34, 0.17, 0.2, -0.14, HAZARD, bevel=0.01)
    k.hull([(0.06 + x * q, yy, -0.24 + z * q) for x in (-0.13, 0.13) for z in (-0.13, 0.13) for yy, q in ((0.19, 0.6), (0.33, 1.0))], STEEL, mat=GLOSS)
    floor(k, -0.05, -0.35, 0.17, -0.13, 0.332, 0x8A8478)
    stripes(k, -0.04, 0.03, 0.16, 0.07, -0.139, n=5)
    a, b = (0.14, 0.1, -0.2), (0.33, 0.42 + 0.03 * level, 0.06)
    k.beam(a, b, 0.09, STEEL_D, h=0.02, bevel=0)
    for s in (-1, 1):
        k.beam((a[0] + s * 0.035, a[1] + 0.015, a[2] - s * 0.025), (b[0] + s * 0.035, b[1] + 0.015, b[2] - s * 0.025), 0.014, HAZARD, h=0.03, bevel=0)
    for f in (0.2, 0.4, 0.6, 0.8, 0.95):
        k.rock(0.028, a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f + 0.025, a[2] + (b[2] - a[2]) * f, color=0xC8C2B4, seed=int(f * 20))
    k.beam((0.25, 0, -0.05), (0.27, 0.31, -0.03), 0.024, STEEL_D, bevel=0)
    # Excavator.
    with k.at(-0.2, 0, 0.18, yaw=150, s=1.0 + 0.06 * level):
        for sx in (-1, 1):
            k.box(sx * 0.085 - 0.03, 0, -0.14, sx * 0.085 + 0.03, 0.065, 0.14, 0x2A2E32, bevel=0.016)
            for z in (-0.09, 0.0, 0.09):
                with k.at(sx * 0.115, 0.032, z, roll=90):
                    k.lathe([(0.02, -0.004), (0.02, 0.004)], STEEL_L, n=8)
        k.box(-0.1, 0.07, -0.14, 0.1, 0.16, 0.1, HAZARD, bevel=0.012)
        k.box(-0.095, 0.16, -0.02, 0.0, 0.26, 0.1, GLASS_D, bevel=0.01, mat=GLOSS)
        k.box(-0.1, 0.255, -0.025, 0.005, 0.27, 0.105, HAZARD, bevel=0)
        k.box(-0.1, 0.16, -0.145, 0.1, 0.2, -0.06, STEEL_D, bevel=0.008)
        k.beam((0.05, 0.14, 0.08), (0.05, 0.36, 0.26), 0.04, HAZARD, bevel=0.005)
        k.beam((0.05, 0.36, 0.25), (0.05, 0.16, 0.42), 0.032, HAZARD, bevel=0.005)
        tube(k, (0.05, 0.18, 0.14), (0.05, 0.3, 0.25), 0.011, STEEL_L, mat=GLOSS)
        k.hull([(0.05 + sx * 0.05, yy, z) for sx in (-1, 1) for yy, z in ((0.17, 0.41), (0.15, 0.47), (0.06, 0.4), (0.07, 0.34))], STEEL_D)
    if level >= 3:
        mast(k, 0.02, -0.3, 0.3, 0.3)
    return k, {}


def barracks(level):
    """A hangar with a rolling gate, a helipad annexe and a flagpole."""
    k = Kit(3171 + level)
    w, d = 0.6, 0.66
    k.box(-0.49, 0, -0.44, 0.49, 0.025, 0.48, 0xA8AEB0, bevel=0.005)
    r = w / 2
    base = 0.14 + 0.04 * level
    with k.at(-0.14, 0.02, -0.07):
        n = 8
        arc = [(math.cos(math.pi * i / n) * r, base + math.sin(math.pi * i / n) * r * 0.72) for i in range(n + 1)]
        outline = [(r, 0)] + arc + [(-r, 0)]
        k.hull([(x * 0.985, yy * 0.99, z) for x, yy in outline for z in (-d / 2 + 0.01, d / 2 - 0.01)], CONC)
        ribs = 9
        for (x0, y0), (x1, y1) in zip(outline, outline[1:]):
            for j in range(ribs):
                z0, z1 = -d / 2 + d * j / ribs, -d / 2 + d * (j + 1) / ribs
                e = 0.006 if j % 2 == 0 else 0.0
                c = lin(OLIVE if j % 2 == 0 else mix(OLIVE, OLIVE_D, 0.5)) * k.rnd.uniform(0.95, 1.05)
                q = lambda x, yy: (x * (1 + e * 3), yy * (1 + e * 2))
                (a0, b0), (a1, b1) = q(x0, y0), q(x1, y1)
                k.faces([(a0, b0, z1), (a0, b0, z0), (a1, b1, z0), (a1, b1, z1)], [[0, 1, 2, 3]], [c])
        top = base + r * 0.72
        z = d / 2
        k.hull([(x * 1.03, yy * 1.025, zz) for x, yy in outline for zz in (z - 0.03, z - 0.008)], CONC_L)
        k.box(-0.2, 0, z - 0.01, 0.2, 0.3, z + 0.004, STEEL_D, bevel=0)
        for j in range(6):
            quad(k, -0.19, 0.008 + j * 0.049, 0.19, 0.05 + j * 0.049, z + 0.0055, BLUE if j < 5 else 0xFFDF9A, MATTE if j < 5 else GLOW)
        stripes(k, -0.2, 0.302, 0.2, 0.33, z + 0.006, n=9)
        for zz in (-0.16, 0.12):
            with k.at(0, top, zz):
                k.box(-0.06, -0.02, -0.05, 0.06, 0.025, 0.05, CONC_D, bevel=0.005)
    # Annexe with a landing pad.
    if level >= 2:
        k.box(0.18, 0.02, -0.36, 0.46, 0.24, -0.06, CONC_L, bevel=0.006)
        quad(k, 0.2, 0.12, 0.44, 0.18, -0.058, 0xFFDF9A, GLOW)
        with k.at(0.32, 0.27, -0.21):
            helipad(k, 0.2, 0.0)
        if level >= 3:
            with k.at(0.32, 0.272, -0.21, yaw=-35, s=0.62):
                helicopter(k)
    else:
        k.box(0.2, 0.02, -0.3, 0.44, 0.2, -0.08, OLIVE, bevel=0.006)
        quad(k, 0.25, 0.1, 0.39, 0.15, -0.078, 0xFFDF9A, GLOW)
    with k.at(0.32, 0.02, 0.22, yaw=10, s=0.85):
        car(k, OLIVE)
    k.flag(0.44, 0.02, 0.62 + 0.06 * level, 0.42, w=0.26, h=0.16)
    return k, {}


def helicopter(k):
    k.hull([(x * 0.075, 0.06 + yy, z) for x in (-1, 1) for yy, z in ((0.0, -0.1), (0.0, 0.14), (0.06, 0.19), (0.13, 0.1), (0.14, -0.08), (0.08, -0.16))], OLIVE, mat=GLOSS)
    k.hull([(x * 0.06, 0.06 + yy, z) for x in (-1, 1) for yy, z in ((0.04, 0.17), (0.06, 0.196), (0.136, 0.105), (0.12, 0.06))], GLASS_D, mat=GLOSS)
    k.hull([(x, 0.06 + yy, z) for x, yy, z in ((0.03, 0.06, -0.12), (-0.03, 0.06, -0.12), (0.0, 0.13, -0.12), (0.012, 0.1, -0.42), (-0.012, 0.1, -0.42), (0, 0.125, -0.42))], OLIVE)
    k.hull([(x, yy, z) for x in (-0.006, 0.006) for yy, z in ((0.14, -0.37), (0.27, -0.45), (0.27, -0.4), (0.14, -0.43))], OLIVE_D)
    k.beam((0, 0.19, 0), (0, 0.24, 0), 0.022, STEEL_D, bevel=0)
    for a in (20, 110):
        with k.at(0, 0.235, 0, yaw=a):
            k.box(-0.32, 0, -0.012, 0.32, 0.008, 0.012, 0x2A3036, bevel=0)
    for sx in (-1, 1):
        k.beam((sx * 0.06, 0.008, -0.1), (sx * 0.06, 0.008, 0.14), 0.011, STEEL_D, bevel=0)
        k.beam((sx * 0.06, 0.01, 0.07), (sx * 0.05, 0.07, 0.06), 0.009, STEEL_D, bevel=0)
        k.beam((sx * 0.06, 0.01, -0.05), (sx * 0.05, 0.07, -0.05), 0.009, STEEL_D, bevel=0)


def keep(level):
    """The command centre: a glass tower on a fortified concrete podium, with helipad, radar and missile corners."""
    k = Kit(3007 + level)
    k.slab(1.0, 0.2, 0, 0.05, CONC_D, bevel=0.012)
    for i, a, z in around(k, 1.96, 1.96):
        floor(k, -a + 0.26, z - 0.05, a - 0.26, z - 0.03, 0.052, HAZARD)
    # Perimeter wall of sloped concrete with slit windows.
    for i in range(4):
        with k.at(yaw=i * 90):
            for x0, x1 in (((-0.6, -0.2), (0.2, 0.6)) if i == 0 else ((-0.6, 0.6),)):
                k.hull([(x, yy, z) for x in (x0, x1) for yy, z in ((0.04, 0.86), (0.36, 0.78), (0.36, 0.62), (0.04, 0.62))], CONC)
                k.box(x0, 0.35, 0.61, x1, 0.385, 0.8, CONC_L, bevel=0.006)
                n = round((x1 - x0) / 0.2)
                for j in range(n):
                    c = x0 + (x1 - x0) * (j + 0.5) / n
                    with k.at(c, 0.05, 0.858, pitch=-14):
                        if i == 0 or j % 2 == 0:
                            k.box(-0.07, 0.03, -0.01, 0.07, 0.27, 0.008, BLUE, bevel=0.004)
                            quad(k, -0.05, 0.2, 0.05, 0.22, 0.0095, WHITE)
                        else:
                            k.box(-0.07, 0.17, -0.01, 0.07, 0.215, 0.005, 0x1E242A, bevel=0)
                            k.box(-0.08, 0.215, -0.02, 0.08, 0.235, 0.025, CONC_L, bevel=0)
    # The gate: a rolling barrier between guard posts.
    for sx in (-1, 1):
        k.box(sx * 0.25 - 0.08, 0.04, 0.66, sx * 0.25 + 0.08, 0.46, 0.92, CONC_L, bevel=0.01)
        with k.at(sx * 0.25, 0, 0):
            quad(k, -0.055, 0.28, 0.055, 0.37, 0.9215, 0xFFDF9A, GLOW)
            k.box(-0.09, 0.455, 0.65, 0.09, 0.48, 0.93, BLUE, bevel=0.005)
            k.ball(0.022, LAMP, 0, 0.5, 0.86, mat=GLOW, n=8)
    k.box(-0.17, 0.05, 0.76, 0.17, 0.36, 0.8, STEEL_D, bevel=0.004)
    for j in range(5):
        quad(k, -0.16, 0.06 + j * 0.058, 0.16, 0.11 + j * 0.058, 0.802, BLUE)
    stripes(k, -0.17, 0.36, 0.17, 0.41, 0.8, n=8)
    k.box(-0.17, 0.36, 0.74, 0.17, 0.41, 0.799, STEEL_D, bevel=0)
    # Corner works: missile silos in front, radar dome and helipad behind.
    for sx in (-1, 1):
        for sz in (-1, 1):
            with k.at(sx * 0.72, 0, sz * 0.72):
                k.slab(0.23, 0.07, 0.04, 0.5, CONC, top=0.92, bevel=0.01)
                k.slab(0.235, 0.075, 0.49, 0.53, CONC_L, bevel=0.008)
                for i, a, z in around(k, 0.44, 0.44):
                    quad(k, -0.09, 0.3, 0.09, 0.345, z - 0.002, 0xFFDF9A if (i + sx) % 2 else GLASS, GLOW if (i + sx) % 2 else GLOSS)
                if sz > 0:
                    with k.at(0, 0.53, 0, yaw=sx * 40):
                        turntable(k, 0.13)
                        with k.at(0, 0.16, 0, pitch=-32):
                            k.box(-0.12, -0.05, -0.17, 0.12, 0.075, 0.17, OLIVE, bevel=0.01)
                            for q in range(3):
                                for j in range(2):
                                    with k.at((q - 1) * 0.074, -0.018 + j * 0.056, 0.171, pitch=90):
                                        k.lathe([(0.025, 0), (0.025, 0.004), (0.0, 0.03)], WHITE, n=8, dense=9, colors=[0x22282C, 0xE8442E if (q + j) % 2 else WHITE])
                elif sx < 0:
                    k.lathe([(0.15, 0.53), (0.15, 0.58)], STEEL_D, n=16, dense=9)
                    prof = [(math.cos(t * math.pi / 12) * 0.17, 0.66 + math.sin(t * math.pi / 12) * 0.17) for t in range(-2, 6)] + [(0.0, 0.83)]
                    k.lathe(prof, WHITE, n=12, mat=GLOSS, dense=9)
                else:
                    k.beam((0, 0.52, 0), (0, 0.68, 0), 0.05, STEEL_D, bevel=0.005)
                    with k.at(0, 0.68, 0, yaw=35, pitch=52):
                        dish(k, 0.21)
    # Podium.
    w = 0.9
    k.box(-w / 2, 0.05, -w / 2, w / 2, 0.34, w / 2, CONC, bevel=0.008)
    glazing(k, w + 0.01, w + 0.01, 0.34, 0.52, cols=0.1, rows=0.09, lit=0.5)
    flat_roof(k, w + 0.02, w + 0.02, 0.53, h=0.035)
    for x, z in ((-0.36, 0.36), (0.36, 0.36), (-0.37, 0.25)):
        bush(k, x, z, 0.53, 0.045)
    # Tower: glass storeys between concrete blades.
    h = 1.25 + 0.16 * level
    t = 0.56
    glazing(k, t, t, 0.53, h, cols=0.093, rows=0.09, lit=0.4)
    for sx in (-1, 1):
        for sz in (-1, 1):
            k.box(sx * t / 2 - 0.045, 0.53, sz * t / 2 - 0.045, sx * t / 2 + 0.045, h + 0.07, sz * t / 2 + 0.045, WHITE, bevel=0.008)
    for i, a, z in around(k, t, t):
        k.box(-0.035, 0.53, z - 0.01, 0.035, h, z + 0.022, BLUE, bevel=0.004)
    y = h
    k.slab(0.36, 0.06, y, y + 0.05, CONC_L, bevel=0.01)
    k.slab(0.3, 0.06, y + 0.05, y + 0.19, GLASS_D, top=1.18, bevel=0.004, mat=GLOSS)
    for i in range(4):
        with k.at(yaw=i * 90):
            for j in range(5):
                x = -0.2 + j * 0.1
                k.beam((x, y + 0.05, 0.305), (x * 1.18, y + 0.19, 0.357), 0.012, WHITE, bevel=0)
            with k.at(0, y + 0.085, 0.316, pitch=20):
                quad(k, -0.19, 0, 0.19, 0.05, 0.006, 0xFFDF9A, GLOW)
    k.slab(0.38, 0.07, y + 0.19, y + 0.225, WHITE, bevel=0.008)
    with k.at(-0.04 if level == 1 else 0, y + 0.255, 0):
        helipad(k, 0.33, 0.0)
    if level >= 2:
        with k.at(0.0, y + 0.257, 0.0, yaw=-40, s=0.85):
            helicopter(k)
    for sx in (-1, 1):
        mast(k, sx * 0.3, -0.3, y + 0.22, 0.3 + 0.1 * level + 0.05 * sx)
    # Wings that grow with the level.
    if level >= 2:
        for sx in (-1, 1):
            with k.at(sx * 0.37, 0, -0.16):
                glazing(k, 0.15, 0.4, 0.53, 0.98, cols=0.1, rows=0.09, lit=0.4)
                flat_roof(k, 0.16, 0.41, 0.99)
                fan(k, 0, 0.995, 0.08, 0.045)
    if level >= 3:
        for sx in (-1, 1):
            k.cloth(sx * 0.17, h - 0.03, t / 2 + 0.024, 0.13, 0.42)
        solar(k, 0.0, -0.36, 0.535, 0.3, 0.12)
    k.flag(0.38, 0.55, 1.1, 0.38, w=0.3, h=0.18)
    return k, {}


LEVELED = dict(archer=archer, ballista=ballista, catapult=catapult, frost=frost, brazier=brazier, banner=banner, repeater=repeater,
               house=house, lumber=lumber, quarry=quarry, barracks=barracks, keep=keep)
SINGLE = dict(ballista_head=ballista_head, catapult_head=catapult_head, repeater_head=repeater_head, wall_block=wall_block)
