"""The Gunpowder Age: star forts of brick, bronze guns, gabions and slate mansards (built and exported by stronghold.py)."""
from eraparts import *  # noqa: F401,F403

SLATE = BLUE


def foot(k, r=0.46, n=8):
    """A sloping brick scarp with a stone cordon, the foot of every work of this age."""
    ph = math.pi / n
    k.lathe([(r + 0.025, 0), (r - 0.02, 0.085)], BRICK_D, n=n, phase=ph, dense=9)
    k.lathe([(r - 0.005, 0.08), (r + 0.004, 0.095), (r - 0.012, 0.112)], STONE_L, n=n, phase=ph, dense=9)


def drum_tower(k, r, y0, y1, bands=(0.5,)):
    rcourses(k, r, r * 0.95, y0, y1)
    for f in bands:
        rr = r * (1 - 0.05 * f) + 0.012
        yy = y0 + (y1 - y0) * f
        k.lathe([(rr, yy), (rr + 0.004, yy + 0.012), (rr, yy + 0.026)], STONE_L, n=20, dense=9)


def archer(level):
    k = Kit(1011 + level)
    y = (0.52, 0.68, 0.86)[level - 1]
    foot(k)
    drum_tower(k, 0.35, 0.1, y - 0.12, bands=(0.5,) if level < 3 else (0.34, 0.68))
    # Musket loops in stone frames between long drapes.
    for i in range(6):
        with k.at(yaw=i * 60 + 30):
            if i % 2:
                k.cloth(0, y - 0.15, 0.335, 0.15, 0.2 + 0.07 * level)
            else:
                k.box(-0.04, y - 0.32, 0.325, 0.04, y - 0.17, 0.357, STONE_L, bevel=0.005)
                k.box(-0.012, y - 0.305, 0.34, 0.012, y - 0.185, 0.361, 0x1E1A1C, bevel=0)
    # A flared platform on stone corbels, its parapet of brick with embrasures.
    for i in range(12):
        k.sector(0.32, 0.4, i * 30 + 11, i * 30 + 19, y - 0.14, y - 0.05, STONE_L, steps=1, grow=0.02)
    k.lathe([(0.33, y - 0.13), (0.42, y - 0.045), (0.43, y)], BRICK_D, n=20, dense=9, colors=[BRICK_D, STONE_L])
    k.lathe([(0.36, y - 0.01), (0.36, y + 0.004)], WOOD_L, n=20)
    for i in range(6):
        a = i * 60 + 30
        k.sector(0.36, 0.43, a - 20, a + 20, y - 0.002, y + 0.09, BRICK, steps=3, bevel=0.006)
        k.sector(0.35, 0.44, a - 21, a + 21, y + 0.085, y + 0.108, GOLD if level >= 3 else STONE_L, steps=3, bevel=0.006, mat=GLOSS if level >= 3 else MATTE)
    if level >= 2:
        barrel(k, -0.24, -0.18, y, 0.9)
        barrel(k, -0.15, -0.26, y, 0.8)
    if level >= 3:
        with k.at(yaw=40):
            k.flag(0.0, y, y + 0.66, -0.35, w=0.32, h=0.2)
        for i in range(3):
            k.ball(0.03, 0x33353C, 0.2 + (i % 2) * 0.05, y + 0.03, -0.2 - (i // 2) * 0.05, n=8)
    return k, {"headY": y}


def bastion(k, y, level, r=0.46):
    """A low square gun platform with pointed corners: brick scarp, stone edges, planked floor."""
    half = r - 0.05
    k.slab(r + 0.01, 0.1, 0, 0.06, STONE_D, bevel=0.015)
    for i, a, z in around(k, half * 2, half * 2):
        with k.at(0, 0, z + 0.012, pitch=-math.degrees(math.atan2(half * 0.1, y))):
            courses(k, -a + 0.05, 0.05, a - 0.05, y - 0.05, 0.004)
    k.slab(half + 0.008, 0.08, 0.04, y - 0.03, BRICK_D, top=0.9, bevel=0.005)
    for sx in (-1, 1):
        for sz in (-1, 1):
            with k.at(sx * half * 0.89, 0, sz * half * 0.89, yaw=45 * sx * sz):
                for j in range(max(2, round(y / 0.075))):
                    h = y / max(2, round(y / 0.075))
                    e = 0.066 if j % 2 else 0.052
                    k.box(-e, j * h + 0.002, -e, e, (j + 1) * h - 0.002, e, k.stone(STONE_L), bevel=0.004)
    k.slab(half + 0.03, 0.1, y - 0.045, y - 0.012, STONE_L, bevel=0.008)
    k.slab(half - 0.01, 0.08, y - 0.02, y, WOOD_D, bevel=0.004)
    n = 8
    for i in range(n):
        x0, x1 = -half + 0.02 + (2 * half - 0.04) * i / n + 0.003, -half + 0.02 + (2 * half - 0.04) * (i + 1) / n - 0.003
        z = half - 0.02 if max(abs(x0), abs(x1)) < half - 0.07 else half - 0.08
        floor(k, x0, -z, x1, z, y + 0.002, mix(WOOD_L, k.rnd.choice((0x8A5A30, 0xF0D0A0)), k.rnd.uniform(0, 0.3)))


def ballista(level):
    """The culverin battery."""
    k = Kit(1031 + level)
    y = (0.4, 0.54, 0.7)[level - 1]
    bastion(k, y, level)
    for i in range(4):
        with k.at(yaw=i * 90):
            if y > 0.5:
                pane(k, 0, y * 0.42, 0.372, 0.07, 0.07, nx=1, ny=1, frame=STONE_L, lit=False, glass=0x1E1A1C, arch=True, sill=False)
            k.cloth(0, y - 0.05, 0.415, 0.17, 0.14 + 0.05 * level)
    for sx in (-1, 1):
        for sz in (-1, 1):
            gabion(k, sx * 0.36, sz * 0.36, y, 0.062, 0.13)
    if level >= 2:
        for i in range(4):
            with k.at(yaw=i * 90):
                k.box(-0.26, y, 0.37, -0.08, y + 0.06, 0.43, BRICK, bevel=0.005)
                k.box(0.08, y, 0.37, 0.26, y + 0.06, 0.43, BRICK, bevel=0.005)
                for s in (-0.17, 0.17):
                    k.box(s - 0.1, y + 0.056, 0.36, s + 0.1, y + 0.075, 0.44, GOLD if level >= 3 else STONE_L, bevel=0.004, mat=GLOSS if level >= 3 else MATTE)
    return k, {"headY": y + 0.002}


def carriage(k, color=0x6E8A5A):
    """A wheeled gun carriage; the axle lies at z = 0."""
    for sx in (-1, 1):
        k.hull([(sx * (0.075 + d), yy, z) for d in (0, 0.035) for yy, z in ((0.1, 0.1), (0.2, 0.12), (0.24, 0.0), (0.06, -0.38), (0.01, -0.4), (0.06, -0.06))], color)
        with k.at(sx * 0.16, 0.125, 0.0, roll=90):
            k.sector_ring(0.1, 0.125, -0.018, 0.018, WOOD_D, n=16)
            k.lathe([(0.126, -0.01), (0.126, 0.01)], IRON, n=16, mat=GLOSS)
            k.lathe([(0.03, -0.03), (0.03, 0.03)], BRONZE, n=8, mat=GLOSS)
            for a in range(8):
                k.beam((0, 0, 0), (math.cos(a * TAU / 8) * 0.105, 0, math.sin(a * TAU / 8) * 0.105), 0.014, color, bevel=0)
    k.beam((-0.15, 0.125, 0), (0.15, 0.125, 0), 0.034, IRON)


def gun(k, y, pitch, s=1.0, length=0.62, color=BRONZE):
    """A cast gun barrel with reinforcing rings, pointing along +z."""
    with k.at(0, y, 0, pitch=90 - pitch, s=s):
        prof = [(0.0, -0.3), (0.03, -0.29), (0.035, -0.265), (0.085, -0.24), (0.085, -0.02), (0.07, 0.0), (0.055, length - 0.12), (0.06, length - 0.08), (0.08, length - 0.03), (0.07, length), (0.042, length)]
        k.lathe(prof, color, n=14, mat=GLOSS, dense=9)
        k.lathe([(0.043, length - 0.002), (0.0, length - 0.004)], 0x16120E, n=10, dense=9)
        for yy, r in ((-0.2, 0.089), (-0.03, 0.088), (length * 0.42, 0.07)):
            k.lathe([(r, yy - 0.012), (r + 0.006, yy), (r, yy + 0.012)], mix(color, 0xFFF0B0, 0.35), n=14, mat=GLOSS, dense=9)
        k.ball(0.03, color, 0, -0.32, 0, n=8)
        for sx in (-1, 1):
            k.beam((0, 0.06, 0), (sx * 0.11, 0.06, 0), 0.034, color, bevel=0.004, mat=GLOSS)


def ballista_head():
    k = Kit(1071)
    carriage(k)
    gun(k, 0.265, 4, length=0.6)
    return k, {}


def catapult(level):
    """A sunken mortar bed ringed with gabions."""
    k = Kit(1051 + level)
    y = (0.26, 0.36, 0.5)[level - 1]
    n, ph = 8, math.pi / 8
    k.lathe([(0.5, 0), (0.49, 0.05)], STONE_D, n=n, phase=ph)
    for i in range(n):
        with k.at(yaw=i * 45):
            k.box(-0.17, 0.04, 0.3, 0.17, y - 0.03, 0.418, BRICK_D, bevel=0.004)
            courses(k, -0.17, 0.05, 0.17, y - 0.04, 0.42)
            if level >= 2 and i % 2 == 0:
                k.box(-0.07, 0.1, 0.41, 0.07, y - 0.08, 0.442, SLATE, bevel=0.006)
                k.ball(0.028, GOLD, 0, (y + 0.02) / 2, 0.442, n=8)
        with k.at(yaw=i * 45 + 22.5):
            k.box(-0.045, 0.02, 0.4, 0.045, y - 0.02, 0.475, STONE_L, bevel=0.008, top=0.9)
    k.lathe([(0.45, y - 0.045), (0.468, y - 0.03), (0.46, y - 0.006)], STONE_L, n=n, phase=ph, dense=9)
    k.lathe([(0.4, y - 0.02), (0.4, y + 0.004)], 0x8A6A48, n=n, phase=ph)
    for i in range(n):
        a = math.radians(i * 45 + 22.5)
        gabion(k, math.cos(a) * 0.4, math.sin(a) * 0.4, y - 0.005, 0.066, 0.1 + 0.01 * level)
    for i, (x, z) in enumerate(((-0.24, -0.2), (-0.31, -0.14), (-0.27, -0.27), (-0.27, -0.2))):
        k.ball(0.042, 0x33353C, x, y + 0.04 + (0.065 if i == 3 else 0), z, n=8)
    if level >= 3:
        with k.at(yaw=-60):
            k.flag(0, y, y + 0.55, -0.4, w=0.28, h=0.17)
    return k, {"headY": y + 0.004}


def catapult_head():
    k = Kit(1072)
    for sx in (-1, 1):
        k.hull([(sx * (0.11 + d), yy, z) for d in (0, 0.07) for yy, z in ((0.0, -0.26), (0.0, 0.24), (0.1, 0.24), (0.24, 0.07), (0.24, -0.07), (0.1, -0.26))], 0x6E8A5A)
        with k.at(sx * 0.185, 0.2, 0.0, roll=90):
            k.lathe([(0.05, -0.012), (0.05, 0.012)], BRONZE, n=10, mat=GLOSS)
    for z in (-0.2, 0.18):
        k.box(-0.12, 0.01, z - 0.035, 0.12, 0.08, z + 0.035, WOOD_D, bevel=0.008)
    with k.at(0, 0.2, 0, pitch=38):
        k.lathe([(0.0, -0.17), (0.08, -0.15), (0.115, -0.09), (0.115, 0.0), (0.14, 0.04), (0.14, 0.24), (0.165, 0.27), (0.165, 0.32), (0.11, 0.325)], BRONZE, n=16, mat=GLOSS, dense=9)
        k.lathe([(0.112, 0.322), (0.1, 0.25), (0.0, 0.24)], 0x1A1410, n=14, dense=9)
        for yy, r in ((0.05, 0.143), (0.16, 0.143)):
            k.lathe([(r, yy - 0.012), (r + 0.007, yy), (r, yy + 0.012)], 0xF0C870, n=16, mat=GLOSS, dense=9)
        k.ball(0.095, 0x33353C, 0, 0.3, 0, n=10)
    return k, {}


def frost(level):
    """The alchemist's tower: a copper dome over a flask of cold."""
    k = Kit(1081 + level)
    y = (0.44, 0.56, 0.7)[level - 1]
    foot(k)
    drum_tower(k, 0.31, 0.1, y - 0.06, bands=(0.5,))
    for i in range(4):
        with k.at(yaw=i * 90):
            k.box(-0.062, 0.17, 0.28, 0.062, 0.32, 0.318, STONE_L, bevel=0.006)
            quad(k, -0.04, 0.19, 0.04, 0.3, 0.32, ICE, FROST)
            for v in (-0.0135, 0.0135):
                k.box(v - 0.003, 0.19, 0.318, v + 0.003, 0.3, 0.324, STONE_D, bevel=0)
    k.lathe([(0.3, y - 0.07), (0.38, y - 0.02), (0.38, y + 0.006)], STONE_L, n=20, dense=9)
    k.sector_ring(0.35, 0.392, y - 0.012, y + 0.014, BRONZE, n=20, mat=GLOSS)
    # Four bronze posts hold the glass.
    for i in range(4):
        a = math.radians(i * 90 + 45)
        x, z = math.cos(a) * 0.3, math.sin(a) * 0.3
        k.beam((x, y, z), (x * 0.86, y + 0.44, z * 0.86), 0.034, BRONZE, bevel=0.006, mat=GLOSS)
        k.ball(0.03, GOLD, x * 0.86, y + 0.45, z * 0.86, n=8)
    k.lathe([(0.0, y), (0.1, y + 0.01), (0.2, y + 0.1), (0.21, y + 0.18), (0.16, y + 0.28), (0.07, y + 0.35), (0.06, y + 0.44), (0.085, y + 0.455), (0.0, y + 0.46)], ICE, n=14, mat=FROST, dense=9,
            colors=[ICE_D, ICE_D, ICE, ICE, 0xCFF6FF, 0xE8FBFF, 0xE8FBFF, 0xFFFFFF])
    k.sector_ring(0.25, 0.275, y + 0.41, y + 0.435, BRONZE, n=16, mat=GLOSS)
    for i in range(1 + level):
        a = i * TAU / (1 + level) + 0.3
        x, z = math.cos(a), math.sin(a)
        pipe(k, [(x * 0.2, y + 0.14, z * 0.2), (x * 0.4, y + 0.1, z * 0.4), (x * 0.4, 0.1, z * 0.4)], 0.02, BRONZE, collar=GOLD)
        with k.at(x * 0.4, 0.09, z * 0.4):
            k.hull([(0.04, 0, 0), (-0.04, 0, 0), (0, 0, 0.04), (0, 0, -0.04), (0, 0.13, 0)], ICE, mat=FROST)
    return k, {"headY": y + 0.6}


def brazier(level):
    """A bronze foundry kettle over a brick furnace."""
    k = Kit(1091 + level)
    y = (0.42, 0.52, 0.64)[level - 1]
    foot(k)
    k.slab(0.3, 0.08, 0.1, y - 0.04, BRICK_D, top=0.95, bevel=0.004)
    for i, a, z in around(k, 0.6, 0.6):
        courses(k, -a + 0.08, 0.11, a - 0.08, y - 0.06, z - 0.004, holes=((-0.09, 0, 0.09, 0.3),))
        k.hull([(math.cos(math.pi * q / 6) * 0.095, 0.2 + math.sin(math.pi * q / 6) * 0.09, zz) for q in range(7) for zz in (z - 0.01, z + 0.02)] + [(sx * 0.095, 0.1, zz) for sx in (-1, 1) for zz in (z - 0.01, z + 0.02)], STONE_L)
        k.faces([(0, 0.12, z + 0.022)] + [(math.cos(math.pi * q / 6) * 0.065, 0.195 + math.sin(math.pi * q / 6) * 0.065, z + 0.022) for q in range(7)] , [[0, q + 1, q + 2] for q in range(6)], [FIRE] * 6, mat=GLOW)
        quad(k, -0.065, 0.11, 0.065, 0.196, z + 0.022, FIRE, GLOW)
        for v in (-0.03, 0.0, 0.03):
            k.box(v - 0.004, 0.11, z + 0.02, v + 0.004, 0.25, z + 0.03, SOOT, bevel=0)
    k.slab(0.33, 0.09, y - 0.05, y - 0.01, STONE_L, bevel=0.008)
    k.lathe([(0.2, y - 0.02), (0.3, y + 0.03), (0.34, y + 0.12), (0.35, y + 0.19), (0.37, y + 0.2), (0.37, y + 0.225), (0.31, y + 0.225), (0.29, y + 0.17)], BRONZE, n=18, mat=GLOSS, dense=9)
    k.lathe([(0.295, y + 0.18), (0.0, y + 0.2)], FIRE, n=18, mat=GLOW, dense=9)
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            k.ball(0.035, GOLD, 0, y + 0.13, 0.35, n=8)
            k.beam((0, y - 0.02, 0.37), (0, y + 0.16, 0.37), 0.03, IRON, bevel=0.004)
    flames(k, y + 0.17, 0.95 + 0.1 * level)
    if level >= 2:
        chimney(k, -0.31, -0.31, 0.06, y + 0.2 + 0.08 * level, 0.07)
    return k, {"headY": y + 0.36}


def flames(k, y, size, r=0.17):
    """Tongues of fire, as on the medieval brazier."""
    def flame(x, z, rr, h, col, yaw):
        with k.at(x, y, z, yaw=yaw):
            prof = [(0.0, 0.0), (rr * 0.8, h * 0.1), (rr, h * 0.25), (rr * 0.62, h * 0.55), (rr * 0.26, h * 0.8), (0.0, h)]
            k.lathe(prof, col, n=7, colors=[mix(FIRE, 0xD83A10, 0.4), FIRE, mix(FIRE, col, 0.5), col, FIRE_L], mat=GLOW, dense=9, grad=0)
    flame(0, 0, r * size, 0.5 * size, FIRE_L, 0)
    for i in range(4):
        a = i * TAU / 4 + 0.5
        flame(math.cos(a) * r, math.sin(a) * r, r * 0.56 * size, (0.28 + 0.05 * (i % 2)) * size, 0xFFA02E, i * 40)


def banner(level):
    """Regimental colours over drums and trumpets."""
    k = Kit(1131 + level)
    foot(k, 0.42)
    k.slab(0.24, 0.07, 0.1, 0.3, BRICK_D, bevel=0.005)
    for i, a, z in around(k, 0.48, 0.48):
        courses(k, -a + 0.07, 0.11, a - 0.07, 0.28, z - 0.002)
    k.slab(0.27, 0.08, 0.29, 0.33, STONE_L, bevel=0.008)
    top = 1.36 + 0.1 * level
    k.lathe([(0.036, 0.3), (0.026, top)], WOOD_L, n=8)
    k.lathe([(0.0, top - 0.02), (0.04, top + 0.02), (0.012, top + 0.07), (0.05, top + 0.1), (0.0, top + 0.22)], GOLD, n=8, mat=GLOSS, dense=9)
    # The colours fly from the pole in long waves, quartered in blue and cream.
    cols, rows, w, h = 8, 4, 0.72, 0.56
    at = lambda u, v: (0.03 + u * w, top - 0.03 - v * h - 0.07 * u * u, 0.0 + math.sin(u * 7.0) * 0.045 * u)
    pts, fs, cs = [], [], []
    for side in (1, -1):
        b = len(pts)
        pts += [tuple(Vector(at(i / cols, j / rows)) + Vector((0, 0, 0.003 * side))) for j in range(rows + 1) for i in range(cols + 1)]
        for j in range(rows):
            for i in range(cols):
                p = b + j * (cols + 1) + i
                f = [p, p + cols + 1, p + cols + 2, p + 1]
                fs.append(f if side > 0 else f[::-1])
                cs.append(lin(BLUE if (i < cols // 2) == (j < rows // 2) else CREAM) * (1 + 0.14 * math.cos(i * 0.9)))
    k.faces(pts, fs, cs)
    for v in (0, 1):
        for i in range(cols):
            a, b = at(i / cols, v), at((i + 1) / cols, v)
            k.beam(a, b, 0.016, GOLD, bevel=0)
    # Drums at the foot.
    for i in range(1 + level):
        a = math.radians(60 + i * 75)
        x, z = math.cos(a) * 0.32, math.sin(a) * 0.32
        with k.at(x, 0.1, z):
            k.lathe([(0.075, 0), (0.075, 0.1)], BLUE, n=12)
            for yy in (0.004, 0.088):
                k.lathe([(0.08, yy - 0.008), (0.08, yy + 0.008)], GOLD, n=12, mat=GLOSS)
            k.lathe([(0.072, 0.1), (0.0, 0.103)], CREAM, n=12, dense=9)
    if level >= 3:
        for sx in (-1, 1):
            with k.at(sx * 0.2, 0.33, 0.2):
                k.flag(0, 0, 0.5, 0, w=0.2, h=0.13, color=BLUE_L)
    return k, {}


def repeater(level):
    """An organ gun behind a breastwork of brick and gabions."""
    k = Kit(1101 + level)
    y = (0.36, 0.48, 0.62)[level - 1]
    k.lathe([(0.49, 0), (0.48, 0.05)], STONE_D, n=6)
    for i in range(6):
        with k.at(yaw=i * 60 + 30):
            with k.at(0, 0, 0.36, pitch=-6):
                k.box(-0.21, 0.04, -0.1, 0.21, y - 0.04, 0.012, BRICK_D, bevel=0.003)
                courses(k, -0.2, 0.05, 0.2, y - 0.05, 0.014)
                if level >= 2:
                    k.box(-0.07, y - 0.22, 0.0, 0.07, y - 0.09, 0.03, SLATE, bevel=0.006)
                    k.ball(0.022, GOLD, 0, y - 0.155, 0.03, n=8)
        with k.at(yaw=i * 60):
            k.pier(-0.05, 0.03, 0.36, 0.05, y - 0.03, 0.45, STONE_L, size=0.1)
    k.lathe([(0.42, y - 0.05), (0.45, y - 0.03), (0.44, y - 0.004)], STONE_L, n=6, dense=9)
    k.lathe([(0.4, y - 0.01), (0.4, y + 0.004)], WOOD_L, n=6)
    for i in range(6):
        with k.at(yaw=i * 60):
            gabion(k, 0, 0.39, y, 0.056, 0.1)
    barrel(k, -0.26, -0.2, y, 0.9)
    if level >= 3:
        barrel(k, 0.27, -0.2, y, 0.9)
    return k, {"headY": y + 0.004}


def repeater_head():
    k = Kit(1121)
    carriage(k, 0x7E5A3A)
    k.box(-0.13, 0.2, -0.17, 0.13, 0.245, 0.14, WOOD_D, bevel=0.008)
    for j in range(2):
        for i in range(7):
            x = (i - 3) * 0.036
            yy = 0.262 + j * 0.042
            tube(k, (x, yy, -0.16), (x, yy + 0.02, 0.44), 0.017, BRONZE, n=7, mat=GLOSS)
            tube(k, (x, yy + 0.0195, 0.435), (x, yy + 0.02, 0.442), 0.011, 0x16120E, n=6)
    for z in (-0.13, 0.1, 0.33):
        k.box(-0.135, 0.24, z - 0.014, 0.135, 0.335, z + 0.014, IRON, bevel=0.004)
    return k, {}


def wall_block():
    k = Kit(1009)
    k.box(-0.5, 0, -0.44, 0.5, 0.06, 0.44, STONE_D, bevel=0.01)
    k.hull([(x, yy, z) for x in (-0.5, 0.5) for yy, z in ((0.04, -0.4), (0.04, 0.4), (0.4, 0.31), (0.4, -0.31))], BRICK_D)
    for side in (0, 180):
        with k.at(0, 0.05, 0, yaw=side):
            with k.at(0, 0, 0.398, pitch=-14):
                courses(k, -0.5, 0, 0.5, 0.35, 0.002, size=0.1, row=0.05)
    k.box(-0.5, 0.385, -0.34, 0.5, 0.425, 0.34, STONE_L, bevel=0.01)
    # An earthen top behind two rows of brick merlons.
    k.box(-0.5, 0.42, -0.2, 0.5, 0.445, 0.2, 0x8A9A54, bevel=0)
    for x in (-0.25, 0.25):
        for sz in (-1, 1):
            k.box(x - 0.17, 0.42, sz * 0.25 - 0.065, x + 0.17, 0.53, sz * 0.25 + 0.065, BRICK, bevel=0.004, top=0.96)
            k.box(x - 0.18, 0.525, sz * 0.25 - 0.075, x + 0.18, 0.55, sz * 0.25 + 0.075, STONE_L, bevel=0.005)
    return k, {}


def stepped_gable(k, w, y, h, z, t=0.035, steps=5, color=BRICK):
    """A Dutch gable: brick steps capped with stone, facing +z."""
    sh = h / steps
    for i in range(steps):
        a = (w / 2) * (1 - i / steps)
        k.box(-a, y + i * sh, z - t, a, y + (i + 1) * sh, z, BRICK_D, bevel=0)
        courses(k, -a, y + i * sh, a, y + (i + 1) * sh, z, color, row=sh / max(1, round(sh / 0.045)))
        b = (w / 2) * (1 - (i + 1) / steps)
        for sx in (-1, 1):
            x0, x1 = sorted((sx * (b - 0.004), sx * (a + 0.01)))
            k.box(x0, y + (i + 1) * sh, z - t - 0.008, x1, y + (i + 1) * sh + 0.014, z + 0.012, STONE_L, bevel=0)
    k.ball(0.022, STONE_L, 0, y + h + 0.02, z - t / 2, mat=MATTE, n=7)


def gable_roof(k, w, d, y, h, color, over=0.03, rows=6):
    """A plain pitched roof with its ridge along z."""
    W, D = w / 2 + over, d / 2
    k.hull([(sx * W, yy, sz * D) for sx in (-1, 1) for sz in (-1, 1) for yy in (y - 0.012, y)] + [(0, y + h - 0.004, sz * D) for sz in (-1, 1)], mix(color, 0x101018, 0.5))
    cols = max(4, round(d / 0.075))
    slope(k, (W, y, D), (W, y, -D), (0, y + h, D), (0, y + h, -D), rows, cols, color)
    slope(k, (-W, y, -D), (-W, y, D), (0, y + h, -D), (0, y + h, D), rows, cols, color)
    k.beam((0, y + h + 0.004, -D), (0, y + h + 0.004, D), 0.024, mix(color, 0xFFFFFF, 0.3), bevel=0)


def house(level):
    """A merchant's town house with a stepped gable."""
    k = Kit(1141 + level)
    w, d = 0.56, 0.6
    h = (0.36, 0.56, 0.72)[level - 1]
    k.box(-w / 2 - 0.02, 0, -d / 2 - 0.02, w / 2 + 0.02, 0.04, d / 2 + 0.02, STONE_D, bevel=0.008)
    brickhouse(k, w, d, 0.03, h, holes=lambda i: [(-0.08, 0, 0.08, 0.24)] if i == 0 else [])
    quoins(k, w, d, 0.03, h)
    floors = (1, 2, 3)[level - 1]
    for f in range(floors):
        y = 0.1 + f * 0.19
        for i, a, z in around(k, w, d):
            xs = ((-0.17, 0.17) if f == 0 else (-0.17, 0.0, 0.17)) if i == 0 else (-0.14, 0.14) if i != 2 else (0.0,)
            for x in xs:
                pane(k, x, y + 0.02, z + 0.005, 0.072, 0.1, frame=CREAM, lit=k.rnd.random() < 0.75, arch=f == 0 and i == 0)
                if i == 0 and f:
                    k.shutters(x, y + 0.02, z + 0.005, 0.072, 0.1, BLUE)
            if f:
                k.box(-a - 0.012, y - 0.025, z - 0.01, a + 0.012, y - 0.008, z + 0.014, STONE_L, bevel=0)
    k.door(0.11, 0.2, d / 2 + 0.005, y=0.035, color=BLUE, frame=STONE_L)
    k.box(-0.09, 0, d / 2, 0.09, 0.035, d / 2 + 0.09, STONE_L, bevel=0.006)
    cornice(k, w, d, h - 0.008, 0.02, STONE_L, out=0.016, bevel=0)
    rise = 0.3
    gable_roof(k, w, d - 0.05, h + 0.01, rise, TERRA)
    for side in (0, 180):
        with k.at(yaw=side):
            stepped_gable(k, w + 0.02, h + 0.01, rise + 0.05, d / 2 + 0.008)
            pane(k, 0, h + 0.07, d / 2 + 0.012, 0.07, 0.07, frame=CREAM, arch=True)
    k.box(0.1, h + 0.1, -0.2, 0.19, h + rise + 0.12, -0.11, BRICK_D, bevel=0.004)
    k.box(0.09, h + rise + 0.11, -0.21, 0.2, h + rise + 0.135, -0.1, STONE_L, bevel=0.004)
    if level >= 2:
        # A hoist beam, a shop sign and flower boxes.
        k.beam((0, h + 0.2, d / 2), (0, h + 0.2, d / 2 + 0.1), 0.02, WOOD_D, bevel=0)
        k.beam((0, h + 0.2, d / 2 + 0.09), (0, h + 0.08, d / 2 + 0.09), 0.006, CREAM, bevel=0)
        for x in (-0.17, 0.17):
            k.flowers(x, 0.285, d / 2 + 0.01, 0.1)
        barrel(k, w / 2 + 0.07, 0.15)
        crate(k, w / 2 + 0.07, 0.02, s=0.09, yaw=20)
    k.tufts(w / 2 + 0.03, d / 2 + 0.03)
    return k, {}


def lumber(level):
    """A windmill that drives the saw."""
    k = Kit(1151 + level)
    with k.at(-0.1, 0, -0.12):
        h = (0.5, 0.6, 0.7)[level - 1]
        k.lathe([(0.29, 0), (0.28, 0.07)], STONE_D, n=8, dense=9)
        for i in range(8):
            with k.at(yaw=i * 45 + 22.5):
                a0, a1 = 0.27 * math.sin(math.pi / 8), 0.17 * math.sin(math.pi / 8)
                z0, z1 = 0.27 * math.cos(math.pi / 8), 0.17 * math.cos(math.pi / 8)
                for j in range(8):
                    f0, f1 = j / 8, (j + 1) / 8
                    p = lambda f, s, o=0.0: (s * (a0 + (a1 - a0) * f), 0.06 + (h - 0.06) * f, z0 + (z1 - z0) * f + o)
                    c = lin(mix(0xC8693E, k.rnd.choice((0xFFFFFF, 0x5A2A20)), k.rnd.uniform(0, 0.18)))
                    k.faces([p(f0, -1, 0.008), p(f0, 1, 0.008), p(f1, 1), p(f1, -1), p(f0, -1), p(f0, 1)], [[0, 1, 2, 3], [4, 5, 1, 0]], [c, c * 0.5])
        k.sector_ring(0.17, 0.205, h - 0.01, h + 0.03, CREAM, n=16)
        dome(k, 0.19, h + 0.02, 0.17, BLUE, n=12)
        pane(k, 0, 0.3, 0.225, 0.06, 0.08, frame=CREAM)
        k.door(0.1, 0.17, 0.26, y=0.02, frame=CREAM)
        # Sails in front of the cap.
        hub = (0.0, h + 0.07, 0.25)
        tube(k, (0, h + 0.07, 0.1), (0, h + 0.07, 0.27), 0.022, WOOD_D)
        for i in range(4):
            with k.at(*hub, roll=i * 90 + 24):
                k.beam((0, 0, 0), (0, 0.4, 0), 0.018, WOOD_D, bevel=0)
                sail = [(0.012, 0.07, 0.006), (0.1, 0.07, 0.016), (0.1, 0.39, 0.016), (0.012, 0.39, 0.006)]
                k.faces(sail, [[0, 1, 2, 3]], [0xF6EEDC])
                k.faces([(a, b, c - 0.002) for a, b, c in sail], [[3, 2, 1, 0]], [0xD8CDB4])
                for j in range(5):
                    k.beam((0, 0.08 + j * 0.076, 0.012), (0.102, 0.08 + j * 0.076, 0.022), 0.007, WOOD_D, bevel=0)
    for x, yy in ((0.3, 0.05), (0.41, 0.05), (0.355, 0.14)) + (((0.3, 0.23), (0.41, 0.23)) if level == 3 else ()):
        with k.at(x, yy, 0.02, pitch=90):
            k.lathe([(0.052, -0.22), (0.052, 0.22)], WOOD, n=9)
            k.lathe([(0.043, -0.223), (0.043, 0.223)], 0xEBC58C, n=9)
    # Stacked planks.
    for j in range(2 + level):
        for i in range(3):
            k.box(-0.36 + i * 0.1, 0.01 + j * 0.03, 0.28, -0.27 + i * 0.1, 0.035 + j * 0.03, 0.47, mix(WOOD_L, 0xFFE8C0, k.rnd.uniform(0, 0.4)), bevel=0)
    with k.at(0.26, 0, 0.36):
        k.box(-0.12, 0.08, -0.05, 0.12, 0.1, 0.05, WOOD, bevel=0)
        for x in (-0.1, 0.1):
            k.box(x - 0.012, 0, -0.04, x + 0.012, 0.085, 0.04, WOOD_D, bevel=0)
        with k.at(0, 0.1, 0, roll=90):
            k.lathe([(0.07, -0.005), (0.07, 0.005)], 0xDCE4EE, n=14, mat=GLOSS)
    return k, {}


def quarry(level):
    """Blasting in the rock: powder kegs, a treadwheel crane and dressed blocks."""
    k = Kit(1161 + level)
    for i, (x, z, r) in enumerate(((-0.2, -0.22, 0.24), (0.12, -0.3, 0.19), (-0.38, 0.03, 0.13), (-0.05, -0.1, 0.14))):
        k.rock(r * (1 + 0.06 * level), x, r * 0.62, z, color=0xC2A888 if i % 2 else 0xA88E74, seed=i + 13, squash=1.05)
    for i, (x, y, z) in enumerate(((-0.02, 0, 0.3), (0.15, 0, 0.34), (0.06, 0.1, 0.32), (0.3, 0, 0.3))[:level + 1]):
        with k.at(x, y, z, yaw=i * 17 - 8):
            k.box(-0.075, 0, -0.055, 0.075, 0.095, 0.055, 0xE2D2B2, bevel=0.008)
    # The crane with its great wheel.
    with k.at(0.27, 0, -0.06, yaw=-28):
        for sx in (-1, 1):
            k.beam((sx * 0.1, 0, -0.12), (sx * 0.05, 0.6, 0), 0.034, WOOD_D, bevel=0)
            k.beam((sx * 0.1, 0, 0.14), (sx * 0.05, 0.6, 0), 0.034, WOOD_D, bevel=0)
            with k.at(sx * 0.055, 0.24, 0, roll=90):
                k.sector_ring(0.16, 0.185, -0.012, 0.012, WOOD_L, n=16)
                for a in range(6):
                    k.beam((0, 0, 0), (math.cos(a * TAU / 6) * 0.165, 0, math.sin(a * TAU / 6) * 0.165), 0.014, WOOD, bevel=0)
        k.beam((-0.08, 0.24, 0), (0.08, 0.24, 0), 0.03, IRON, bevel=0)
        k.beam((0, 0.58, -0.1), (0, 0.78, 0.4), 0.04, WOOD, bevel=0.005)
        k.beam((0, 0.76, 0.37), (0, 0.42, 0.37), 0.009, CREAM, bevel=0)
        k.box(-0.05, 0.32, 0.32, 0.05, 0.42, 0.42, 0xE2D2B2, bevel=0.008)
        if level >= 3:
            k.flag(0, 0.6, 0.98, 0, w=0.2, h=0.13)
    for i, (x, z) in enumerate(((-0.34, 0.3), (-0.24, 0.37), (-0.4, 0.4), (-0.3, 0.33))[:1 + level]):
        barrel(k, x, z, 0.1 if i == 3 else 0.0, 0.95, color=0x9A4A34)
    return k, {}


def barracks(level):
    """A long brick barracks under a slate mansard."""
    k = Kit(1171 + level)
    w, d = 0.76, 0.6
    h = (0.34, 0.48, 0.56)[level - 1]
    k.box(-w / 2 - 0.04, 0, -d / 2 - 0.04, w / 2 + 0.04, 0.05, d / 2 + 0.04, STONE_D, bevel=0.01)
    brickhouse(k, w, d, 0.04, h, holes=lambda i: [(-0.1, 0, 0.1, 0.3)] if i == 0 else [])
    quoins(k, w, d, 0.04, h)
    rows = 1 if level == 1 else 2
    for f in range(rows):
        y = 0.13 + f * 0.19
        for i, a, z in around(k, w, d):
            for x in ((-0.28, -0.175, 0.175, 0.28) if i == 0 and f == 0 else (-0.28, -0.14, 0.0, 0.14, 0.28) if i % 2 == 0 else (-0.17, 0.0, 0.17)):
                pane(k, x, y, z + 0.005, 0.062, 0.1, frame=CREAM, lit=k.rnd.random() < 0.7)
    k.door(0.15, 0.25, d / 2 + 0.006, y=0.045, color=BLUE, frame=STONE_L)
    cornice(k, w, d, h - 0.01, 0.028, STONE_L, out=0.02)
    hipped(k, w, d, h + 0.018, 0.2, BLUE, top=0.46, topd=0.26, rows=5, over=0.02)
    # A bell turret over the gate.
    with k.at(0, h + 0.2, 0):
        k.box(-0.07, 0, -0.07, 0.07, 0.05, 0.07, CREAM, bevel=0.004)
        for sx in (-1, 1):
            for sz in (-1, 1):
                k.beam((sx * 0.055, 0.05, sz * 0.055), (sx * 0.055, 0.15, sz * 0.055), 0.022, CREAM, bevel=0)
        k.lathe([(0.045, 0.06), (0.032, 0.08), (0.02, 0.12), (0.0, 0.125)], GOLD, n=9, mat=GLOSS, dense=9)
        dome(k, 0.1, 0.15, 0.1, BRONZE if level >= 3 else BLUE, n=10)
    for i in (-0.25, 0.25):
        with k.at(i, 0, 0):
            k.box(-0.05, h + 0.06, d / 2 - 0.06, 0.05, h + 0.15, d / 2 - 0.0, CREAM, bevel=0.004)
            pane(k, 0, h + 0.075, d / 2, 0.055, 0.055, nx=2, ny=2, frame=CREAM, sill=False)
            gable = [(-0.065, h + 0.15), (0.065, h + 0.15), (0, h + 0.2)]
            k.hull([(x, y, z) for x, y in gable for z in (d / 2 - 0.1, d / 2 + 0.015)], BLUE_D)
    if level >= 2:
        # A stand of muskets and a field gun before the gate.
        with k.at(-0.26, 0, d / 2 + 0.1):
            for a in range(3):
                q = a * TAU / 3
                k.beam((math.cos(q) * 0.045, 0, math.sin(q) * 0.045), (-math.cos(q) * 0.015, 0.2, -math.sin(q) * 0.015), 0.012, WOOD_D, bevel=0)
        with k.at(0.26, 0, d / 2 + 0.11, yaw=18, s=0.42):
            carriage(k)
            gun(k, 0.265, 6)
    if level >= 3:
        for sx in (-1, 1):
            k.cloth(sx * 0.13, h - 0.03, d / 2 + 0.02, 0.07, 0.3)
        k.flag(0.3, h + 0.15, h + 0.58, -0.1, w=0.26, h=0.16)
    return k, {}


def keep(level):
    """A star fort: four arrow-shaped bastions around a domed palace."""
    k = Kit(1007 + level)
    # Dry ditch edge and the star itself: curtain walls and bastions with sloping brick scarps.
    k.slab(1.0, 0.3, 0, 0.05, STONE_D, bevel=0.015)
    y1 = 0.42

    def scarp(points, holes=()):
        """A sloping brick face through (x, z) points, outside on the left."""
        for (ax, az), (bx, bz) in zip(points, points[1:]):
            dx, dz = bx - ax, bz - az
            n = math.hypot(dx, dz)
            with k.at((ax + bx) / 2, 0.04, (az + bz) / 2, yaw=math.degrees(math.atan2(-dz, dx))):
                with k.at(0, 0, 0, pitch=-8):
                    courses(k, -n / 2, 0, n / 2, y1 - 0.05, 0.004, size=0.1, row=0.05, holes=holes)
                k.box(-n / 2, y1 - 0.05, -0.11, n / 2, y1 - 0.015, -0.03, STONE_L, bevel=0)
    for q in range(4):
        with k.at(yaw=q * 90):
            tip, sh1, sh2, n1, n2 = (0.93, 0.93), (0.52, 0.86), (0.86, 0.52), (0.5, 0.68), (0.68, 0.5)
            base = [n1, sh1, tip, sh2, n2, (0.45, 0.45)]
            k.hull([(x, 0.03, z) for x, z in base] + [(x * 0.935, y1, z * 0.935) for x, z in base], BRICK_D)
            scarp([sh1, tip])
            scarp([tip, sh2])
            # Parapet along the two faces, earth and a gun inside.
            for a, b in ((sh1, tip), (tip, sh2)):
                pa, pb = Vector((a[0] * 0.9, 0, a[1] * 0.9)), Vector((b[0] * 0.9, 0, b[1] * 0.9))
                for s0, s1 in ((0.02, 0.4), (0.58, 0.97)):
                    p, r = pa + (pb - pa) * s0, pa + (pb - pa) * s1
                    k.beam((p.x, y1 + 0.04, p.z), (r.x, y1 + 0.04, r.z), 0.075, BRICK, h=0.09, bevel=0.005)
                    k.beam((p.x, y1 + 0.092, p.z), (r.x, y1 + 0.092, r.z), 0.09, STONE_L, h=0.018, bevel=0)
            k.faces([(x * 0.86, y1 + 0.004, z * 0.86) for x, z in base[1:4]] + [(0.5, y1 + 0.004, 0.5)], [[0, 1, 2, 3]], [0xA89468])
            with k.at(0.63, y1 + 0.004, 0.63, yaw=45, s=0.5):
                carriage(k)
                gun(k, 0.265, 5)
            for s in (-1, 1):
                with k.at(0.58 + s * 0.06, y1, 0.58 - s * 0.06):
                    k.ball(0.022, 0x33353C, 0, 0.022, 0, n=6)
            # Curtain wall towards the front of this side, with a walkway.
            k.hull([(x, 0.03, z) for x in (-0.52, 0.52) for z in (0.5, 0.74)] + [(x, 0.4, z) for x in (-0.52, 0.52) for z in (0.5, 0.69)], BRICK_D)
            with k.at(0, 0.04, 0.742, pitch=-8):
                courses(k, -0.5, 0, 0.5, 0.35, 0.003, size=0.1, row=0.05, holes=[(-0.19, 0, 0.19, 0.5)] if q == 0 else ())
            k.box(-0.52, 0.385, 0.48, 0.52, 0.415, 0.715, STONE_L, bevel=0.006)
            for x in (-0.36, 0.36) if q == 0 else (-0.36, -0.12, 0.12, 0.36):
                k.box(x - 0.085, 0.41, 0.635, x + 0.085, 0.49, 0.705, BRICK, bevel=0.004)
                k.box(x - 0.093, 0.487, 0.627, x + 0.093, 0.507, 0.713, STONE_L, bevel=0)
    # The gate: white stone, columns and a pediment.
    k.box(-0.2, 0.04, 0.62, 0.2, 0.52, 0.8, CREAM, bevel=0.008)
    k.door(0.2, 0.33, 0.805, y=0.05, color=BLUE, frame=STONE_L)
    for sx in (-1, 1):
        with k.at(sx * 0.165, 0, 0.82):
            k.box(-0.035, 0.03, -0.035, 0.035, 0.08, 0.035, STONE_L, bevel=0.005)
            k.lathe([(0.026, 0.08), (0.022, 0.42)], CREAM, n=10, dense=9)
            k.box(-0.034, 0.42, -0.034, 0.034, 0.45, 0.034, STONE_L, bevel=0.004)
    k.box(-0.22, 0.45, 0.62, 0.22, 0.5, 0.86, STONE_L, bevel=0.006)
    k.hull([(x, yy, z) for x, yy in ((-0.24, 0.5), (0.24, 0.5), (0.0, 0.64)) for z in (0.62, 0.87)], CREAM)
    k.ball(0.034, GOLD, 0, 0.55, 0.872, n=10)
    for i in range(2):
        k.box(-0.18 - 0.03 * i, 0, 0.82 + 0.05 * i, 0.18 + 0.03 * i, 0.05 - 0.02 * i, 0.92 + 0.05 * i, STONE_L, bevel=0.006)
    # The palace.
    h = 0.84 + 0.08 * level
    w = 0.74
    k.slab(0.42, 0.06, 0.05, 0.4, STONE, bevel=0.01)
    k.box(-w / 2, 0.38, -w / 2, w / 2, h, w / 2, CREAM, bevel=0.006)
    quoins(k, w, w, 0.4, h - 0.01, color=STONE_L, size=0.07, step=0.08)
    for i, a, z in around(k, w, w):
        for f in range(2):
            y = 0.46 + f * (h - 0.44) * 0.5
            for x in (-0.24, -0.08, 0.08, 0.24):
                pane(k, x, y, z, 0.08, 0.13, frame=STONE_L, lit=k.rnd.random() < 0.8, arch=f == 0)
        k.box(-a - 0.01, 0.4 + (h - 0.44) * 0.5, z - 0.005, a + 0.01, 0.42 + (h - 0.44) * 0.5, z + 0.016, GOLD, bevel=0, mat=GLOSS)
    cornice(k, w, w, h, 0.035, STONE_L, out=0.035)
    hipped(k, w, w, h + 0.03, 0.26, BLUE, top=0.44, topd=0.44, rows=6, over=0.02, cap=GOLD)
    for i, a, z in around(k, w, w):
        for x in (-0.18, 0.18):
            k.box(x - 0.05, h + 0.05, z - 0.08, x + 0.05, h + 0.16, z - 0.01, CREAM, bevel=0.004)
            pane(k, x, h + 0.07, z - 0.01, 0.055, 0.07, nx=2, ny=2, frame=STONE_L, sill=False)
            k.hull([(x + a2, yy, zz) for a2, yy in ((-0.068, h + 0.16), (0.068, h + 0.16), (0, h + 0.215)) for zz in (z - 0.13, z + 0.008)], BLUE_D)
    # Drum, clock and dome.
    yy = h + 0.28
    k.lathe([(0.25, yy), (0.235, yy + 0.2)], CREAM, n=16, dense=9)
    for i in range(8):
        with k.at(yaw=i * 45):
            if i % 2 == 0:
                with k.at(0, yy + 0.1, 0.236, pitch=90):
                    k.lathe([(0.062, 0), (0.062, 0.012), (0.05, 0.014), (0.0, 0.014)], GOLD, n=14, dense=9, mat=GLOSS, colors=[GOLD, GOLD, 0xFFF8E4])
                k.beam((0, yy + 0.1, 0.253), (0, yy + 0.14, 0.253), 0.008, SOOT, bevel=0)
                k.beam((0, yy + 0.1, 0.253), (0.028, yy + 0.1, 0.253), 0.008, SOOT, bevel=0)
            else:
                pane(k, 0, yy + 0.05, 0.234, 0.05, 0.09, nx=1, ny=3, frame=STONE_L, arch=True, sill=False)
    k.lathe([(0.27, yy + 0.19), (0.28, yy + 0.22)], GOLD, n=16, mat=GLOSS)
    dome(k, 0.255, yy + 0.22, 0.24 + 0.04 * level, BLUE, n=16, ribs=GOLD)
    top = yy + 0.46 + 0.04 * level
    k.flag(0, top + 0.05, top + 0.46, 0, w=0.36, h=0.21)
    if level >= 2:
        # Long drapes, and sentry boxes on the points of the star.
        for sx in (-1, 1):
            k.cloth(sx * 0.16, h - 0.02, w / 2 + 0.03, 0.08, 0.36)
        for q in range(4):
            with k.at(yaw=q * 90):
                with k.at(0.85, 0, 0.85):
                    k.lathe([(0.02, 0.2), (0.075, 0.36), (0.075, 0.56), (0.085, 0.565)], CREAM, n=8, dense=9, colors=[BRICK_D, CREAM, STONE_L])
                    with k.at(yaw=45):
                        k.box(-0.018, 0.44, 0.06, 0.018, 0.53, 0.078, 0x1E1A1C, bevel=0)
                    dome(k, 0.088, 0.565, 0.1, BLUE if level < 3 else GOLD, n=8)
    if level >= 3:
        for sx in (-1, 1):
            for sz in (-1, 1):
                with k.at(sx * 0.36, h, sz * 0.36):
                    k.lathe([(0.085, -0.3), (0.085, 0.16)], CREAM, n=10)
                    k.lathe([(0.1, 0.15), (0.1, 0.175)], GOLD, n=10, mat=GLOSS)
                    dome(k, 0.095, 0.17, 0.14, BLUE, n=10)
    return k, {}


LEVELED = dict(archer=archer, ballista=ballista, catapult=catapult, frost=frost, brazier=brazier, banner=banner, repeater=repeater,
               house=house, lumber=lumber, quarry=quarry, barracks=barracks, keep=keep)
SINGLE = dict(ballista_head=ballista_head, catapult_head=catapult_head, repeater_head=repeater_head, wall_block=wall_block)
