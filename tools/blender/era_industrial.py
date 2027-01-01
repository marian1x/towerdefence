"""The Industrial Age: red brick works, riveted steel, chimneys, brass pipes and glowing furnaces (exported by stronghold.py)."""
from era_gunpowder import flames, gable_roof  # noqa: F401
from eraparts import *  # noqa: F401,F403

RED, RED_D = 0xAE4F3C, 0x74352C
BRASS = 0xE0AC48


def stud(k, x, y, z, s=0.011, color=STEEL_L):
    """A rivet head on a plane facing +z."""
    k.hull([(x - s, y, z), (x + s, y, z), (x, y - s, z), (x, y + s, z), (x, y, z + s)], color, mat=GLOSS)


def plate(k, x0, y0, x1, y1, z, color=STEEL, rivets=True, t=0.014):
    """A riveted steel plate facing +z."""
    k.box(x0, y0, z - 0.004, x1, y1, z + t, color, bevel=0.005, mat=GLOSS)
    if rivets:
        for y in (y0 + 0.018, y1 - 0.018):
            n = max(2, round((x1 - x0) / 0.07))
            for i in range(n):
                stud(k, x0 + 0.018 + (x1 - x0 - 0.036) * i / (n - 1), y, z + t)


def girder(k, a, b, w=0.045, color=STEEL_D):
    """A riveted I-beam, shown as a flat bar with two flanges."""
    k.beam(a, b, w * 0.5, color, h=w * 0.5, bevel=0)
    a, b = Vector(a), Vector(b)
    d = (b - a).normalized()
    s = d.cross(Vector((0, 1, 0)) if abs(d.y) < 0.95 else Vector((0, 0, 1))).normalized()
    u = s.cross(d)
    for q in (-1, 1):
        o = u * w * 0.42 * q
        k.beam(tuple(a + o), tuple(b + o), w, mix(color, 0xFFFFFF, 0.12), h=w * 0.18, bevel=0)


def base(k, h=0.1, n=8):
    ph = math.pi / n
    k.lathe([(0.49, 0), (0.49, 0.04), (0.47, 0.055)], 0x6A6664, n=n, phase=ph, dense=9)
    k.lathe([(0.45, 0.05), (0.44, h)], RED_D, n=n, phase=ph, dense=9)
    k.lathe([(0.455, h - 0.01), (0.455, h + 0.008)], 0x9A948E, n=n, phase=ph, dense=9)


def gear(k, r, t, color, teeth=12):
    """A cog lying in the xz plane."""
    k.sector_ring(r * 0.68, r, -t / 2, t / 2, color, n=teeth * 2, mat=GLOSS)
    for i in range(teeth):
        a = (i + 0.5) * 360 / teeth
        k.sector(r * 0.96, r * 1.16, a - 90 / teeth, a + 90 / teeth, -t / 2, t / 2, color, steps=1, mat=GLOSS)
    k.lathe([(r * 0.25, -t * 0.8), (r * 0.25, t * 0.8)], color, n=10, mat=GLOSS)
    for i in range(5):
        a = i * TAU / 5
        k.beam((0, 0, 0), (math.cos(a) * r * 0.75, 0, math.sin(a) * r * 0.75), r * 0.16, color, h=t * 0.7, bevel=0, mat=GLOSS)


def deck(k, r, y, n=8, rail=True, color=STEEL_D):
    ph = math.pi / n
    k.lathe([(r * 0.9, y - 0.05), (r, y - 0.03), (r, y - 0.004)], color, n=n, phase=ph, dense=9)
    k.lathe([(r * 0.95, y - 0.01), (r * 0.95, y)], 0x8C95A4, n=n, phase=ph, dense=9)
    for i in range(-3, 4):
        x = i * r * 0.26
        z = math.sqrt(max((r * 0.9) ** 2 - x * x, 0.001))
        floor(k, x - 0.004, -z, x + 0.004, z, y + 0.002, STEEL_D)
    if rail:
        railing(k, [(math.cos(ph + i * TAU / n) * r * 0.97, y, math.sin(ph + i * TAU / n) * r * 0.97) for i in range(n)], h=0.085, closed=True, step=0.2)


def archer(level):
    """A water-tower like lookout on steel legs over a brick guardhouse."""
    k = Kit(2011 + level)
    y = (0.54, 0.7, 0.88)[level - 1]
    base(k)
    h = 0.3
    k.lathe([(0.3, 0.1), (0.3, h)], RED_D, n=8, phase=math.pi / 8)
    for i in range(8):
        with k.at(yaw=i * 45):
            z = 0.3 * math.cos(math.pi / 8)
            a = 0.3 * math.sin(math.pi / 8)
            courses(k, -a, 0.11, a, h, z, RED)
            if i % 2 == 0:
                pane(k, 0, 0.15, z + 0.005, 0.1, 0.1, frame=STEEL_D, arch=False)
    k.lathe([(0.33, h), (0.33, h + 0.02), (0.2, h + 0.07)], STEEL_D, n=8, phase=math.pi / 8, dense=9)
    for i in range(4):
        q = math.radians(i * 90 + 45)
        x, z = math.cos(q), math.sin(q)
        girder(k, (x * 0.4, 0.1, z * 0.4), (x * 0.33, y - 0.04, z * 0.33), 0.05)
        q2 = math.radians(i * 90 + 135)
        x2, z2 = math.cos(q2), math.sin(q2)
        if y - h > 0.2:
            for (u, v) in ((0.16, 0.92), (0.92, 0.16)):
                at = lambda f, xx, zz: (xx * (0.4 - 0.07 * f), 0.1 + (y - 0.14) * (0.45 + 0.55 * f), zz * (0.4 - 0.07 * f))
                k.beam(at(u, x, z), at(v, x2, z2), 0.014, STEEL, bevel=0)
    k.lathe([(0.15, h), (0.15, y - 0.03)], STEEL, n=12, mat=GLOSS)
    for yy in (h + 0.1, y - 0.12):
        k.lathe([(0.157, yy), (0.157, yy + 0.02)], BRASS, n=12, mat=GLOSS)
    deck(k, 0.43, y)
    for i in range(8):
        with k.at(yaw=i * 45):
            z = 0.43 * math.cos(math.pi / 8)
            if i % 2 == 0 or level >= 3:
                plate(k, -0.13, y, 0.13, y + 0.075, z - 0.006, BLUE if i % 2 == 0 else STEEL, rivets=level >= 2)
    if level >= 2:
        crate(k, -0.2, -0.24, y, 0.11, 20, 0x6E7A52)
        k.box(0.17, y, -0.3, 0.27, y + 0.06, -0.2, 0x6E7A52, bevel=0.004)
    if level >= 3:
        # A searchlight.
        with k.at(0.0, y, -0.33):
            k.beam((0, 0, 0), (0, 0.2, 0), 0.02, STEEL_D, bevel=0)
            with k.at(0, 0.24, 0, pitch=78):
                k.lathe([(0.0, -0.05), (0.05, -0.04), (0.07, 0.05), (0.06, 0.055)], BRASS, n=12, mat=GLOSS, dense=9)
                k.lathe([(0.06, 0.052), (0.0, 0.058)], 0xFFF0B8, n=12, mat=GLOW, dense=9)
    return k, {"headY": y}


def pedestal(k, y, level, r=0.44, accents=True):
    """An armoured gun mount: riveted plates on a brick foot."""
    base(k)
    n, ph = 8, math.pi / 8
    k.lathe([(r - 0.03, 0.1), (r - 0.07, y - 0.05)], STEEL_D, n=n, phase=ph, dense=9)
    for i in range(n):
        with k.at(yaw=i * 45):
            z = (r - 0.05) * math.cos(ph)
            a = r * math.sin(ph) - 0.022
            with k.at(0, 0, z + 0.034, pitch=-math.degrees(math.atan2(0.04, y - 0.15))):
                plate(k, -a, 0.11, a, y - 0.06, 0.0, BLUE if accents and i % 2 == 0 and level >= 2 else STEEL)
                if level >= 3 and i % 2:
                    k.box(-0.05, 0.16, 0.012, 0.05, 0.2, 0.02, FIRE_L, bevel=0, mat=GLOW)
    k.lathe([(r - 0.07, y - 0.07), (r + 0.01, y - 0.035), (r + 0.01, y - 0.004)], STEEL_L, n=n, phase=ph, dense=9)
    k.lathe([(r - 0.03, y - 0.01), (r - 0.03, y + 0.002)], 0x6F7888, n=n, phase=ph, dense=9)
    if level >= 2:
        k.lathe([(r + 0.014, y - 0.03), (r + 0.014, y - 0.014)], BRASS, n=n, phase=ph, dense=9, mat=GLOSS)
    for i in range(16):
        a = i * TAU / 16
        k.ball(0.011, STEEL_L, math.cos(a) * (r - 0.06), y + 0.004, math.sin(a) * (r - 0.06), n=5)


def ballista(level):
    k = Kit(2031 + level)
    y = (0.38, 0.52, 0.68)[level - 1]
    pedestal(k, y, level)
    if level >= 3:
        for i in range(4):
            with k.at(yaw=i * 90 + 45):
                pipe(k, [(0, 0.1, 0.44), (0, y * 0.6, 0.44), (0, y * 0.75, 0.36)], 0.02, BRASS, collar=STEEL_D)
    return k, {"headY": y + 0.002}


def ballista_head():
    """A long naval gun behind a shield."""
    k = Kit(2071)
    k.lathe([(0.2, 0), (0.2, 0.03), (0.16, 0.055)], STEEL_D, n=16, dense=9)
    for sx in (-1, 1):
        k.hull([(sx * (0.09 + d), yy, z) for d in (0, 0.03) for yy, z in ((0.04, -0.15), (0.04, 0.13), (0.3, 0.04), (0.3, -0.06))], STEEL, mat=GLOSS)
        gearx = sx * 0.135
        with k.at(gearx, 0.2, -0.02, roll=90):
            gear(k, 0.06, 0.016, BRASS, 9)
    # Sloping shield with the gun through it.
    k.hull([(x, yy, z) for x, yy, z0 in ((-0.24, 0.07, 0.13), (0.24, 0.07, 0.13), (-0.19, 0.42, 0.04), (0.19, 0.42, 0.04)) for z in (z0, z0 + 0.022)], BLUE)
    for x in (-0.19, 0.19):
        for q in range(3):
            stud(k, x * (1 - 0.06 * q), 0.12 + q * 0.12, 0.145 - q * 0.03, 0.012)
    k.box(-0.055, 0.12, 0.1, 0.055, 0.36, 0.16, STEEL_D, bevel=0.008)
    with k.at(0, 0.27, 0, pitch=87):
        k.lathe([(0.0, -0.34), (0.06, -0.33), (0.07, -0.2), (0.07, 0.1), (0.05, 0.14), (0.042, 0.5), (0.035, 0.52), (0.035, 0.66), (0.052, 0.67), (0.052, 0.73), (0.03, 0.735)], STEEL_L, n=12, mat=GLOSS, dense=9)
        k.lathe([(0.031, 0.733), (0.0, 0.728)], 0x101218, n=10, dense=9)
        for yy, r in ((-0.22, 0.075), (0.02, 0.075), (0.3, 0.052)):
            k.lathe([(r, yy), (r, yy + 0.025)], BRASS, n=12, mat=GLOSS)
    k.box(-0.045, 0.21, -0.42, 0.045, 0.32, -0.33, STEEL_D, bevel=0.008)
    tube(k, (0.085, 0.33, -0.25), (0.085, 0.35, 0.03), 0.014, BRASS, mat=GLOSS)
    return k, {}


def catapult(level):
    k = Kit(2051 + level)
    y = (0.26, 0.36, 0.5)[level - 1]
    base(k)
    n = 12
    k.lathe([(0.45, 0.1), (0.44, y - 0.02)], RED_D, n=n, dense=9)
    rcourses(k, 0.455, 0.45, 0.11, y + 0.03, RED, size=0.11)
    k.sector_ring(0.37, 0.475, y + 0.03, y + 0.075, CONC_D, n=16)
    k.lathe([(0.38, y - 0.01), (0.38, y + 0.002)], 0x6F7888, n=16)
    k.sector_ring(0.3, 0.32, y, y + 0.016, STEEL_L, n=20, mat=GLOSS)
    for i in range(6):
        with k.at(yaw=i * 60 + 30):
            girder(k, (0, 0.06, 0.475), (0, y + 0.07, 0.475), 0.05)
            if level >= 2:
                k.ball(0.02, BRASS, 0, y + 0.085, 0.475, n=7)
    # Shells in a rack.
    for i in range(2 + level):
        a = math.radians(200 + i * 16)
        with k.at(math.cos(a) * 0.3, y, math.sin(a) * 0.3):
            shell(k, 0.026, 0.13)
    if level >= 3:
        for a in (20, 160):
            sx = math.cos(math.radians(a))
            sz = math.sin(math.radians(a))
            with k.at(sx * 0.42, y + 0.07, -sz * 0.42):
                k.beam((0, 0, 0), (0, 0.2, 0), 0.016, STEEL_D, bevel=0)
                k.ball(0.035, 0xFFE6A0, 0, 0.22, 0, mat=GLOW, n=8)
    return k, {"headY": y + 0.004}


def shell(k, r, h, color=BRASS, tip=STEEL_D):
    k.lathe([(r, 0), (r, h * 0.62)], color, n=8, mat=GLOSS, dense=9)
    k.lathe([(r * 0.95, h * 0.62), (r * 0.8, h * 0.8), (0.0, h)], tip, n=8, mat=GLOSS, dense=9)


def catapult_head():
    """A heavy howitzer with recoil cylinders."""
    k = Kit(2072)
    k.lathe([(0.24, 0), (0.24, 0.03), (0.2, 0.05)], STEEL_D, n=16, dense=9)
    for sx in (-1, 1):
        k.hull([(sx * (0.12 + d), yy, z) for d in (0, 0.045) for yy, z in ((0.03, -0.24), (0.03, 0.14), (0.28, 0.05), (0.28, -0.06), (0.1, -0.24))], BLUE)
        for yy, z in ((0.07, -0.19), (0.07, 0.08), (0.23, 0.0)):
            k.ball(0.013, STEEL_L, sx * 0.167, yy, z, n=5)
        with k.at(sx * 0.18, 0.22, 0.0, roll=90):
            k.lathe([(0.055, -0.012), (0.055, 0.016)], BRASS, n=12, mat=GLOSS)
    with k.at(0, 0.24, 0, pitch=42):
        k.lathe([(0.0, -0.22), (0.1, -0.2), (0.115, -0.1), (0.115, 0.12), (0.09, 0.15), (0.085, 0.36), (0.11, 0.38), (0.11, 0.45), (0.07, 0.455)], STEEL, n=14, mat=GLOSS, dense=9)
        k.lathe([(0.072, 0.452), (0.0, 0.44)], 0x101218, n=12, dense=9)
        for yy, r in ((-0.06, 0.12), (0.09, 0.12), (0.24, 0.092)):
            k.lathe([(r, yy), (r, yy + 0.022)], BRASS, n=14, mat=GLOSS)
        for sx in (-1, 1):
            tube(k, (sx * 0.07, -0.08, -0.1), (sx * 0.07, 0.26, -0.085), 0.026, STEEL_L, mat=GLOSS)
    return k, {}


def frost(level):
    """An ammonia ice works: a frosted steel vessel, coils and gauges."""
    k = Kit(2081 + level)
    y = (0.42, 0.54, 0.68)[level - 1]
    base(k)
    k.lathe([(0.25, 0.1), (0.25, y)], STEEL_D, n=14, dense=9)
    for j in range(round((y - 0.16) / 0.065)):
        yy = 0.15 + j * 0.065
        k.lathe([(0.275, yy - 0.018), (0.295, yy), (0.275, yy + 0.018)], 0xD4E8F2 if j % 2 else BRASS, n=16, mat=GLOSS, dense=9)
    for i in range(4):
        with k.at(yaw=i * 90 + 45):
            girder(k, (0, 0.1, 0.37), (0, y + 0.02, 0.33), 0.05)
    k.lathe([(0.34, y - 0.01), (0.36, y + 0.005), (0.36, y + 0.03)], STEEL_L, n=16, dense=9)
    # The vessel: steel cage around glowing cold.
    r = 0.22
    k.lathe([(0.1, y + 0.02), (r, y + 0.1), (r, y + 0.36), (0.1, y + 0.45)], ICE, n=16, mat=FROST, dense=9, colors=[ICE_D, ICE, 0xCFF6FF])
    for yy, rr in ((y + 0.09, r + 0.012), (y + 0.22, r + 0.012), (y + 0.35, r + 0.012)):
        k.lathe([(rr, yy), (rr, yy + 0.026)], STEEL, n=16, mat=GLOSS)
    for i in range(6):
        a = i * TAU / 6
        x, z = math.cos(a) * (r + 0.008), math.sin(a) * (r + 0.008)
        k.beam((x, y + 0.03, z), (x, y + 0.38, z), 0.022, STEEL, bevel=0, mat=GLOSS)
    k.lathe([(0.16, y + 0.42), (0.14, y + 0.47), (0.05, y + 0.5), (0.05, y + 0.56), (0.075, y + 0.57), (0.0, y + 0.59)], BRASS, n=12, mat=GLOSS, dense=9)
    for i in range(1 + level):
        q = i * TAU / (1 + level) + 0.2
        x, z = math.cos(q), math.sin(q)
        pipe(k, [(x * 0.1, y + 0.47, z * 0.1), (x * 0.42, y + 0.44, z * 0.42), (x * 0.42, 0.1, z * 0.42)], 0.022, 0xD4E8F2, collar=STEEL_D)
        with k.at(x * 0.42, y * 0.55, z * 0.42):
            k.ball(0.034, BRASS, 0, 0, 0, n=8)
    return k, {"headY": y + 0.55}


def brazier(level):
    """A blast furnace with a tipping ladle."""
    k = Kit(2091 + level)
    y = (0.42, 0.53, 0.66)[level - 1]
    base(k)
    rcourses(k, 0.34, 0.27, 0.1, y, RED, size=0.1)
    for f in (0.25, 0.75):
        yy, rr = 0.1 + (y - 0.1) * f, 0.34 - 0.07 * f
        k.lathe([(rr + 0.014, yy), (rr + 0.014, yy + 0.03)], STEEL_D, n=20, dense=9)
    for i in range(3):
        with k.at(yaw=i * 120):
            k.box(-0.075, 0.1, 0.27, 0.075, 0.27, 0.352, STEEL_D, bevel=0.008)
            quad(k, -0.05, 0.12, 0.05, 0.24, 0.354, FIRE, GLOW)
            for v in (-0.025, 0.0, 0.025):
                k.box(v - 0.004, 0.12, 0.352, v + 0.004, 0.24, 0.362, SOOT, bevel=0)
        with k.at(yaw=i * 120 + 60):
            girder(k, (0, 0.08, 0.41), (0, y + 0.02, 0.33), 0.05)
    k.lathe([(0.29, y - 0.02), (0.36, y + 0.01), (0.36, y + 0.035)], STEEL_L, n=16, dense=9)
    k.lathe([(0.2, y + 0.02), (0.29, y + 0.07), (0.32, y + 0.22), (0.35, y + 0.235), (0.35, y + 0.26), (0.28, y + 0.26), (0.26, y + 0.2)], SOOT, n=18, dense=9, mat=GLOSS, colors=[SOOT, 0x4A4C58, STEEL, STEEL_L, STEEL_L, SOOT])
    k.lathe([(0.27, y + 0.205), (0.0, y + 0.23)], FIRE_L, n=18, mat=GLOW, dense=9)
    for sx in (-1, 1):
        girder(k, (sx * 0.4, 0.1, 0), (sx * 0.4, y + 0.24, 0), 0.055)
        with k.at(sx * 0.37, y + 0.2, 0, roll=90):
            gear(k, 0.07, 0.02, BRASS, 9)
    flames(k, y + 0.19, 0.82 + 0.1 * level, r=0.15)
    if level >= 2:
        chimney(k, 0.02, -0.38, 0.05, y + 0.3 + 0.08 * level, 0.066, RED, STEEL_D)
    return k, {"headY": y + 0.38}


def banner(level):
    """A cast-iron clock post with steam sirens and banners."""
    k = Kit(2131 + level)
    base(k)
    k.lathe([(0.2, 0.1), (0.17, 0.18), (0.09, 0.24), (0.07, 0.3)], SOOT, n=8, mat=GLOSS, dense=9)
    top = 1.1 + 0.1 * level
    k.lathe([(0.055, 0.28), (0.042, top - 0.1)], 0x3E4A5E, n=8, mat=GLOSS, dense=9)
    for yy in (0.3, 0.6, top - 0.14):
        k.lathe([(0.065, yy), (0.075, yy + 0.015), (0.065, yy + 0.03)], BRASS, n=10, mat=GLOSS, dense=9)
    k.box(-0.11, top - 0.1, -0.11, 0.11, top + 0.14, 0.11, 0x3E4A5E, bevel=0.012, mat=GLOSS)
    for i, a, z in around(k, 0.22, 0.22):
        with k.at(0, top + 0.02, z, pitch=90):
            k.lathe([(0.092, 0), (0.092, 0.014), (0.076, 0.016), (0.0, 0.016)], BRASS, n=16, mat=GLOSS, dense=9, colors=[BRASS, BRASS, 0xFFF6DA])
        k.beam((0, top + 0.02, z + 0.018), (0, top + 0.08, z + 0.018), 0.01, SOOT, bevel=0)
        k.beam((0, top + 0.02, z + 0.018), (0.042, top + 0.02, z + 0.018), 0.01, SOOT, bevel=0)
    hipped(k, 0.24, 0.24, top + 0.14, 0.12, BLUE, top=0.05, topd=0.05, rows=3, cap=BRASS)
    k.lathe([(0.02, top + 0.25), (0.012, top + 0.4), (0.0, top + 0.43)], BRASS, n=7, mat=GLOSS, dense=9)
    # Arm with two long banners.
    k.beam((-0.38, top - 0.16, 0), (0.38, top - 0.16, 0), 0.035, 0x3E4A5E, bevel=0.005)
    for sx in (-1, 1):
        k.ball(0.03, BRASS, sx * 0.39, top - 0.16, 0, n=8)
        k.cloth(sx * 0.235, top - 0.18, -0.008, 0.25, 0.5)
        with k.at(sx * 0.235, top - 0.18, 0.0, yaw=180):
            k.cloth(0, 0, 0.0, 0.25, 0.5)
    for i in range(level):
        with k.at(0, 0.5 + i * 0.1, 0, yaw=i * 120 + 30, pitch=70):
            k.lathe([(0.02, 0.05), (0.03, 0.12), (0.075, 0.22), (0.07, 0.225), (0.0, 0.14)], BRASS, n=10, mat=GLOSS, dense=9)
    return k, {}


def repeater(level):
    k = Kit(2101 + level)
    y = (0.36, 0.48, 0.62)[level - 1]
    pedestal(k, y, level, r=0.42, accents=False)
    for i in range(8):
        with k.at(yaw=i * 45 + 22.5):
            k.box(-0.055, y, 0.37, 0.055, y + 0.07, 0.43, BLUE if i % 2 else STEEL, bevel=0.006)
    crate(k, -0.25, -0.17, y, 0.1, 30, 0x6E7A52)
    if level >= 2:
        crate(k, 0.25, -0.17, y, 0.1, -30, 0x6E7A52)
    return k, {"headY": y + 0.002}


def repeater_head():
    """A hand-cranked gatling gun."""
    k = Kit(2121)
    k.lathe([(0.15, 0), (0.15, 0.03), (0.06, 0.07), (0.05, 0.16)], STEEL_D, n=14, dense=9)
    for sx in (-1, 1):
        k.box(sx * 0.11 - 0.014, 0.14, -0.06, sx * 0.11 + 0.014, 0.3, 0.06, STEEL, bevel=0.005, mat=GLOSS)
    k.box(-0.12, 0.13, -0.05, 0.12, 0.16, 0.05, STEEL, bevel=0.005, mat=GLOSS)
    with k.at(0, 0.28, 0, pitch=88):
        k.lathe([(0.0, -0.26), (0.06, -0.25), (0.092, -0.2), (0.092, 0.06), (0.08, 0.08)], BRASS, n=16, mat=GLOSS, dense=9)
        for i in range(8):
            a = i * TAU / 8
            tube(k, (math.cos(a) * 0.056, 0.06, math.sin(a) * 0.056), (math.cos(a) * 0.056, 0.5, math.sin(a) * 0.056), 0.018, STEEL_L, n=7, mat=GLOSS)
            tube(k, (math.cos(a) * 0.056, 0.498, math.sin(a) * 0.056), (math.cos(a) * 0.056, 0.503, math.sin(a) * 0.056), 0.011, 0x101218, n=6)
        for yy in (0.2, 0.43):
            k.lathe([(0.0, yy), (0.086, yy), (0.086, yy + 0.028), (0.0, yy + 0.028)], STEEL_D, n=16, mat=GLOSS, dense=9)
    k.box(-0.022, 0.36, -0.12, 0.022, 0.56, -0.05, SOOT, bevel=0.005)
    k.box(-0.028, 0.53, -0.126, 0.028, 0.56, -0.044, BRASS, bevel=0.004, mat=GLOSS)
    k.beam((0.09, 0.28, -0.18), (0.16, 0.28, -0.18), 0.016, STEEL_L, bevel=0)
    k.beam((0.155, 0.28, -0.18), (0.155, 0.2, -0.2), 0.016, STEEL_L, bevel=0)
    k.ball(0.02, WOOD, 0.17, 0.2, -0.2, n=7)
    return k, {}


def wall_block():
    k = Kit(2009)
    k.box(-0.5, 0, -0.4, 0.5, 0.1, 0.4, RED_D, bevel=0.006)
    for side in (0, 180):
        with k.at(yaw=side):
            courses(k, -0.5, 0.0, 0.5, 0.095, 0.4, RED, size=0.1)
            for x in (-0.25, 0.25):
                plate(k, x - 0.24, 0.1, x + 0.24, 0.46, 0.27, STEEL)
                k.box(x - 0.1, 0.33, 0.28, x + 0.1, 0.37, 0.292, SOOT, bevel=0)
            for x in (-0.5, 0.0, 0.5):
                e = 0.022
                k.box(max(x - e, -0.5), 0.05, 0.27, min(x + e, 0.5), 0.5, 0.325, STEEL_D, bevel=0)
            k.beam((-0.25, 0.1, 0.38), (-0.25, 0.38, 0.29), 0.03, STEEL_D, bevel=0)
            k.beam((0.25, 0.1, 0.38), (0.25, 0.38, 0.29), 0.03, STEEL_D, bevel=0)
    k.box(-0.5, 0.1, -0.265, 0.5, 0.45, 0.265, STEEL_D, bevel=0)
    k.box(-0.5, 0.45, -0.3, 0.5, 0.485, 0.3, STEEL_L, bevel=0.006)
    for x in (-0.375, -0.125, 0.125, 0.375):
        floor(k, x - 0.1, -0.2, x + 0.1, 0.2, 0.487, 0x6F7888)
    for sz in (-1, 1):
        k.box(-0.5, 0.48, sz * 0.27 - 0.018, 0.5, 0.55, sz * 0.27 + 0.018, BLUE, bevel=0)
    return k, {}


def sawtooth(k, w, d, y, h, teeth, wall=RED, lit=True):
    """A factory roof: teeth along x, each with a wall of glass towards -x and slates towards +x."""
    t = w / teeth
    for i in range(teeth):
        x0, x1 = -w / 2 + i * t, -w / 2 + (i + 1) * t
        k.hull([(x, yy, z) for z in (-d / 2, d / 2) for x, yy in ((x0, y), (x1, y), (x0 + 0.02, y + h))], mix(wall, 0x3A2A28, 0.2))
        slope(k, (x1 + 0.006, y, d / 2 + 0.01), (x1 + 0.006, y, -d / 2 - 0.01), (x0 + 0.02, y + h, d / 2 + 0.01), (x0 + 0.02, y + h, -d / 2 - 0.01), 4, max(4, round(d / 0.09)), 0x66738A)
        n = max(3, round(d / 0.1))
        for j in range(n):
            z0, z1 = -d / 2 + 0.01 + (d - 0.02) * j / n, -d / 2 + 0.01 + (d - 0.02) * (j + 1) / n
            f = lambda q: x0 + 0.02 * q - 0.003
            k.faces([(f(0.12), y + h * 0.12, z0 + 0.005), (f(0.12), y + h * 0.12, z1 - 0.005), (f(0.9), y + h * 0.9, z1 - 0.005), (f(0.9), y + h * 0.9, z0 + 0.005)], [[0, 1, 2, 3]], [0xFFD27A if lit else GLASS], mat=GLOW if lit else GLOSS)
        k.beam((x0 + 0.02, y + h, -d / 2 - 0.012), (x0 + 0.02, y + h, d / 2 + 0.012), 0.022, STEEL_L, bevel=0)


def house(level):
    """A workers' terrace: two narrow houses with bay windows, more storeys with every level."""
    k = Kit(2141 + level)
    w, d = 0.7, 0.56
    h = (0.36, 0.54, 0.74)[level - 1]
    k.box(-w / 2 - 0.02, 0, -d / 2 - 0.02, w / 2 + 0.02, 0.04, d / 2 + 0.02, 0x6A6664, bevel=0.006)
    brickhouse(k, w, d, 0.03, h, RED)
    for i in range(level):
        y = 0.1 + i * 0.19
        for q, a, z in around(k, w, d):
            for x in ((-0.26, -0.09, 0.09, 0.26) if q % 2 == 0 else (-0.13, 0.13)):
                if q == 0 and i == 0 and abs(x) < 0.1:
                    continue
                pane(k, x, y, z + 0.005, 0.07, 0.105, frame=0xE8E0D0, lit=k.rnd.random() < 0.7)
            if i:
                k.box(-a - 0.008, y - 0.04, z - 0.01, a + 0.008, y - 0.024, z + 0.013, 0xD8C8B0, bevel=0)
    for sx in (-1, 1):
        with k.at(sx * 0.09, 0, 0):
            k.box(-0.05, 0.03, d / 2, 0.05, 0.24, d / 2 + 0.014, 0xE8E0D0, bevel=0)
            k.box(-0.036, 0.03, d / 2 + 0.01, 0.036, 0.2, d / 2 + 0.02, BLUE if sx < 0 else 0x4A7A4A, bevel=0)
            quad(k, -0.034, 0.206, 0.034, 0.232, d / 2 + 0.016, 0xFFCB72, GLOW)
            k.ball(0.007, BRASS, 0.024, 0.11, d / 2 + 0.024, n=5)
            k.box(-0.06, 0, d / 2, 0.06, 0.035, d / 2 + 0.07, 0xB8B0A4, bevel=0)
    cornice(k, w, d, h - 0.005, 0.03, 0xE2D4BC, out=0.02, bevel=0.004)
    # Slates with the ridge along x, and chimney blocks with pots on the party walls.
    with k.at(yaw=90):
        gable_roof(k, d, w - 0.06, h + 0.024, 0.2, 0x66738A, over=0.02, rows=4)
    for sx in (-1, 1):
        k.hull([(sx * (w / 2 + e), yy, z) for e in (-0.03, 0.008) for yy, z in ((h + 0.02, -d / 2 - 0.02), (h + 0.02, d / 2 + 0.02), (h + 0.25, 0.0))], RED)
    for x in (-0.3, 0.0, 0.3) if level > 1 else (-0.3, 0.3):
        k.box(x - 0.045, h + 0.1, -0.075, x + 0.045, h + 0.33, 0.075, RED_D, bevel=0.003)
        k.box(x - 0.055, h + 0.32, -0.085, x + 0.055, h + 0.345, 0.085, 0xD8C8B0, bevel=0)
        for zz in (-0.045, 0.0, 0.045):
            tube(k, (x, h + 0.34, zz), (x, h + 0.39, zz), 0.014, TERRA, n=6, r1=0.011)
    if level >= 2:
        # An iron stair zigzags down the side.
        with k.at(yaw=90):
            z = w / 2
            for i in range(level - 1):
                y = 0.25 + i * 0.19
                k.box(-0.2, y, z + 0.004, 0.2, y + 0.012, z + 0.085, SOOT, bevel=0)
                railing(k, [(-0.2, y, z + 0.082), (0.2, y, z + 0.082)], h=0.06, color=SOOT)
                s = 1 if i % 2 else -1
                k.beam((s * 0.18, y, z + 0.05), (-s * 0.14, y - 0.18, z + 0.05), 0.03, SOOT, h=0.01, bevel=0)
    with k.at(-0.37, 0, d / 2 + 0.1):
        # A gas lamp.
        k.lathe([(0.018, 0), (0.008, 0.05), (0.007, 0.26)], SOOT, n=6, dense=9)
        k.box(-0.018, 0.26, -0.018, 0.018, 0.3, 0.018, 0xFFE09A, bevel=0, mat=GLOW)
        k.hull([(x, 0.3, z) for x in (-0.024, 0.024) for z in (-0.024, 0.024)] + [(0, 0.325, 0)], SOOT)
    return k, {}


def lumber(level):
    """A steam sawmill."""
    k = Kit(2151 + level)
    w, d = 0.62, 0.5
    h = 0.26 + 0.03 * level
    with k.at(-0.1, 0, -0.14):
        k.box(-w / 2 - 0.02, 0, -d / 2 - 0.02, w / 2 + 0.02, 0.03, d / 2 + 0.02, 0x6A6664, bevel=0.005)
        brickhouse(k, w, d, 0.02, h, RED, holes=lambda i: [(-0.22, 0, 0.1, 0.22)] if i == 0 else [])
        k.box(-0.23, 0.02, d / 2 - 0.01, 0.11, 0.24, d / 2 + 0.014, STEEL_D, bevel=0)
        quad(k, -0.21, 0.03, 0.09, 0.22, d / 2 + 0.016, 0x2A2420)
        for x in (-0.16, -0.06, 0.04):
            quad(k, x - 0.03, 0.16, x + 0.03, 0.2, d / 2 + 0.018, 0xFFCB72, GLOW)
        pane(k, 0.21, 0.1, d / 2 + 0.005, 0.1, 0.1, nx=3, ny=3, frame=STEEL_D)
        for s in (90, -90):
            with k.at(yaw=s):
                for x in (-0.12, 0.12):
                    pane(k, x, 0.1, w / 2 + 0.005, 0.1, 0.11, nx=3, ny=3, frame=STEEL_D, arch=True)
        sawtooth(k, w, d, h, 0.15, 2 if level < 3 else 3)
        chimney(k, 0.22, -0.16, 0.02, 0.78 + 0.12 * level, 0.066, RED, 0xD8C8B0)
        pipe(k, [(0.1, h + 0.02, -0.12), (0.1, h + 0.16, -0.12), (0.2, h + 0.16, -0.14)], 0.022, BRASS, collar=STEEL_D)
    # A log on rails runs into the blade.
    with k.at(-0.16, 0, 0.3, yaw=0):
        for z in (-0.05, 0.05):
            k.box(-0.28, 0.0, z - 0.008, 0.28, 0.02, z + 0.008, STEEL_L, bevel=0, mat=GLOSS)
        for i in range(6):
            k.box(-0.27 + i * 0.1, 0, -0.08, -0.235 + i * 0.1, 0.01, 0.08, WOOD_D, bevel=0)
        with k.at(-0.06, 0.075, 0, yaw=90, pitch=90):
            k.lathe([(0.052, -0.2), (0.052, 0.2)], WOOD, n=9)
            k.lathe([(0.044, -0.203), (0.044, 0.203)], 0xEBC58C, n=9)
        with k.at(0.17, 0.07, 0, yaw=90, roll=90):
            gear(k, 0.085, 0.008, 0xDCE4EE, 16)
    for j in range(1 + level):
        for i in range(3):
            k.box(0.27, 0.01 + j * 0.035, 0.0 + i * 0.09, 0.47, 0.04 + j * 0.035, 0.08 + i * 0.09, mix(WOOD_L, 0xFFE8C0, k.rnd.uniform(0, 0.4)), bevel=0)
    return k, {}


def quarry(level):
    """A pit head: winding wheel, engine shed and ore carts."""
    k = Kit(2161 + level)
    for i, (x, z, r) in enumerate(((-0.3, -0.3, 0.17), (0.34, -0.34, 0.14), (-0.42, -0.08, 0.1))):
        k.rock(r, x, r * 0.55, z, color=0x6E6A6C if i % 2 else 0x827C7A, seed=i + 23)
    h = 0.66 + 0.1 * level
    with k.at(-0.06, 0, -0.1):
        k.box(-0.15, 0, -0.15, 0.15, 0.03, 0.15, 0x6A6664, bevel=0.005)
        quad_dark = [(-0.09, 0.032, 0.09), (0.09, 0.032, 0.09), (0.09, 0.032, -0.09), (-0.09, 0.032, -0.09)]
        k.faces(quad_dark, [[0, 1, 2, 3]], [0x141216])
        for sx in (-1, 1):
            for sz in (-1, 1):
                girder(k, (sx * 0.14, 0.02, sz * 0.14), (sx * 0.07, h, sz * 0.06), 0.04, 0x8A3A30)
            for f in (0.3, 0.62):
                k.beam((sx * (0.14 - 0.07 * f), h * f, -(0.14 - 0.08 * f)), (sx * (0.14 - 0.07 * f), h * f, 0.14 - 0.08 * f), 0.02, 0x8A3A30, bevel=0)
        for sz in (-1, 1):
            for f, g in ((0.05, 0.3), (0.3, 0.62), (0.62, 0.95)):
                k.beam((-(0.14 - 0.07 * f), h * f, sz * (0.14 - 0.08 * f)), (0.14 - 0.07 * g, h * g, sz * (0.14 - 0.08 * g)), 0.016, 0x8A3A30, bevel=0)
        k.box(-0.1, h - 0.01, -0.1, 0.1, h + 0.02, 0.1, STEEL_D, bevel=0.004)
        for sx in (-1, 1):
            k.beam((sx * 0.05, h, 0), (sx * 0.05, h + 0.14, 0), 0.03, STEEL_D, bevel=0)
        with k.at(0, h + 0.13, 0, roll=90):
            k.sector_ring(0.12, 0.145, -0.014, 0.014, BRASS, n=18, mat=GLOSS)
            for a in range(6):
                k.beam((0, 0, 0), (math.cos(a * TAU / 6) * 0.125, 0, math.sin(a * TAU / 6) * 0.125), 0.014, STEEL_D, bevel=0)
            k.lathe([(0.03, -0.06), (0.03, 0.06)], STEEL_L, n=8, mat=GLOSS)
        k.beam((0, h + 0.13, 0.14), (0, 0.03, 0.02), 0.007, SOOT, bevel=0)
        k.beam((0.0, h + 0.27, 0.0), (0.3, 0.24, -0.06), 0.008, SOOT, bevel=0)
    with k.at(0.28, 0, -0.08):
        brickhouse(k, 0.3, 0.36, 0, 0.24, RED)
        gable_roof(k, 0.3, 0.38, 0.24, 0.1, 0x66738A, over=0.02, rows=3)
        pane(k, 0, 0.08, 0.185, 0.12, 0.1, nx=3, ny=2, frame=STEEL_D, arch=True)
        if level >= 2:
            chimney(k, 0.09, -0.12, 0.1, 0.62, 0.05, RED, 0xD8C8B0)
    # Carts on the track.
    with k.at(0.02, 0, 0.32, yaw=90):
        for sx in (-1, 1):
            k.box(sx * 0.055 - 0.007, 0, -0.44, sx * 0.055 + 0.007, 0.018, 0.44, STEEL_L, bevel=0, mat=GLOSS)
        for i in range(9):
            k.box(-0.09, 0, -0.42 + i * 0.1, 0.09, 0.01, -0.39 + i * 0.1, WOOD_D, bevel=0)
        for c in range(1 + (level > 1)):
            z = -0.22 + c * 0.28
            k.hull([(x * q, yy, z + zz * q) for x in (-0.075, 0.075) for zz in (-0.1, 0.1) for yy, q in ((0.05, 0.8), (0.16, 1.1))], STEEL_D, mat=GLOSS)
            for sx in (-1, 1):
                for zz in (-0.06, 0.06):
                    with k.at(sx * 0.055, 0.045, z + zz, roll=90):
                        k.lathe([(0.032, -0.01), (0.032, 0.01)], SOOT, n=8)
            for i in range(4):
                k.rock(0.045, (i % 2 - 0.5) * 0.07, 0.17, z + (i // 2 - 0.5) * 0.09, color=0xC88A4A if i % 2 else 0x8A8688, seed=i + 2)
    if level >= 3:
        for i, (x, z) in enumerate(((-0.34, 0.1), (-0.28, 0.16), (-0.38, 0.18))):
            k.rock(0.07, x, 0.05, z, color=0xC88A4A, seed=i + 40)
    return k, {}


def barracks(level):
    """An armoury: brick hall with a steel gate, sawtooth roof and towers."""
    k = Kit(2171 + level)
    w, d = 0.78, 0.62
    h = (0.34, 0.44, 0.54)[level - 1]
    k.box(-w / 2 - 0.04, 0, -d / 2 - 0.04, w / 2 + 0.04, 0.05, d / 2 + 0.04, 0x6A6664, bevel=0.01)
    brickhouse(k, w, d, 0.04, h, RED, holes=lambda i: [(-0.15, 0, 0.15, 0.32)] if i == 0 else [])
    for i, a, z in around(k, w, d):
        for x in ((-0.26, 0.26) if i == 0 else (-0.26, 0.0, 0.26) if i == 2 else (-0.17, 0.17)):
            pane(k, x, 0.13, z + 0.005, 0.12, min(0.15, h - 0.24), nx=3, ny=3, frame=STEEL_D, arch=True)
        for x in (-a + 0.03, a - 0.03):
            k.box(x - 0.035, 0.04, z - 0.005, x + 0.035, h, z + 0.022, RED_D, bevel=0.003)
    cornice(k, w, d, h - 0.01, 0.035, 0xD8C8B0, out=0.025)
    # Steel gate with the blue lion's share of the colour.
    z = d / 2
    k.box(-0.155, 0.04, z - 0.01, 0.155, 0.33, z + 0.02, 0xD8C8B0, bevel=0.005)
    for sx in (-1, 1):
        x0, x1 = sorted((sx * 0.006, sx * 0.135))
        plate(k, x0, 0.045, x1, 0.3, z + 0.018, BLUE)
        k.beam((x0 + 0.01, 0.07, z + 0.036), (x1 - 0.01, 0.27, z + 0.036), 0.016, BLUE_D, bevel=0)
    k.box(-0.18, 0.325, z - 0.01, 0.18, 0.36, z + 0.035, STEEL_D, bevel=0.005)
    sawtooth(k, w - 0.04, d - 0.04, h + 0.025, 0.13, 3)
    if level >= 2:
        for sx in (-1, 1):
            with k.at(sx * (w / 2 - 0.02), 0, d / 2 - 0.02):
                k.box(-0.085, 0.04, -0.085, 0.085, h + 0.14, 0.085, RED_D, bevel=0.004)
                for i, a, zz in around(k, 0.17, 0.17):
                    courses(k, -a, h - 0.1, a, h + 0.14, zz, RED)
                    pane(k, 0, h + 0.02, zz + 0.005, 0.05, 0.07, nx=1, ny=2, frame=STEEL_D, sill=False)
                cornice(k, 0.17, 0.17, h + 0.135, 0.03, 0xD8C8B0, out=0.016)
                hipped(k, 0.18, 0.18, h + 0.16, 0.13, BLUE, top=0.02, topd=0.02, rows=3, cap=BRASS)
                k.ball(0.018, BRASS, 0, h + 0.31, 0, n=7)
    if level >= 3:
        chimney(k, -0.24, -0.2, h, h + 0.5, 0.062, RED, 0xD8C8B0)
        k.flag(0.0, h + 0.1, h + 0.58, z - 0.05, w=0.26, h=0.16)
    for i in range(3):
        crate(k, 0.3 + (i % 2) * 0.1, z + 0.1 - (i // 2) * 0.0, 0.08 if i == 2 else 0.0, 0.09, i * 9, 0x6E7A52)
    return k, {}


def keep(level):
    """An ironclad citadel: brick halls, armoured corner turrets, a clock tower and stacks."""
    k = Kit(2007 + level)
    k.slab(1.0, 0.18, 0, 0.06, 0x6A6664, bevel=0.015)
    k.slab(0.96, 0.17, 0.06, 0.1, 0x8A8684, bevel=0.008)
    # Curtain walls: brick below, steel plates above.
    for i in range(4):
        with k.at(yaw=i * 90):
            k.box(-0.62, 0.08, 0.66, 0.62, 0.46, 0.8, RED_D, bevel=0.004)
            courses(k, -0.6, 0.09, 0.6, 0.3, 0.8, RED, size=0.1, row=0.05, holes=[(-0.22, 0, 0.22, 1)] if i == 0 else ())
            for x in (-0.42, -0.14, 0.14, 0.42):
                if i == 0 and abs(x) < 0.2:
                    continue
                plate(k, x - 0.13, 0.3, x + 0.13, 0.5, 0.8, STEEL)
                k.box(x - 0.06, 0.385, 0.81, x + 0.06, 0.415, 0.818, 0xFFC860, bevel=0, mat=GLOW)
            k.box(-0.62, 0.46, 0.62, 0.62, 0.49, 0.79, STEEL_D, bevel=0.004)
            for x in (-0.28, 0.0, 0.28) if i == 0 else (-0.56, -0.28, 0.0, 0.28, 0.56):
                if abs(x) < 0.5:
                    girder(k, (x, 0.08, 0.83), (x, 0.5, 0.82), 0.05)
    # Armoured turrets with guns on the corners.
    for sx in (-1, 1):
        for sz in (-1, 1):
            with k.at(sx * 0.7, 0, sz * 0.7, yaw=math.degrees(math.atan2(sx, sz))):
                rcourses(k, 0.25, 0.235, 0.08, 0.5, RED, size=0.11, row=0.05)
                k.lathe([(0.26, 0.3), (0.26, 0.325)], 0xD8C8B0, n=18)
                k.lathe([(0.24, 0.49), (0.28, 0.53), (0.28, 0.57)], STEEL_D, n=16, dense=9)
                k.lathe([(0.23, 0.56), (0.225, 0.68), (0.17, 0.76), (0.06, 0.79), (0.0, 0.795)], BLUE, n=16, dense=9)
                for a in range(8):
                    q = a * TAU / 8
                    k.ball(0.013, STEEL_L, math.cos(q) * 0.228, 0.61, math.sin(q) * 0.228, n=5)
                for g in ((-0.05, 0.05) if level >= 2 else (0.0,)):
                    tube(k, (g, 0.63, 0.15), (g, 0.67, 0.42), 0.027, STEEL_L, mat=GLOSS)
                    tube(k, (g, 0.666, 0.4), (g, 0.672, 0.44), 0.036, SOOT, mat=GLOSS)
                k.lathe([(0.05, 0.78), (0.05, 0.82), (0.0, 0.84)], BRASS, n=8, mat=GLOSS, dense=9)
    # Gate between two brick piers.
    for sx in (-1, 1):
        k.box(sx * 0.24 - 0.07, 0.08, 0.66, sx * 0.24 + 0.07, 0.66, 0.9, RED_D, bevel=0.005)
        with k.at(sx * 0.24, 0, 0):
            courses(k, -0.07, 0.09, 0.07, 0.62, 0.9, RED)
            k.box(-0.085, 0.62, 0.64, 0.085, 0.67, 0.92, 0xD8C8B0, bevel=0.006)
            k.beam((0, 0.67, 0.84), (0, 0.72, 0.84), 0.02, SOOT, bevel=0)
            k.ball(0.036, 0xFFE09A, 0, 0.75, 0.84, mat=GLOW, n=10)
    k.box(-0.18, 0.08, 0.7, 0.18, 0.56, 0.84, STEEL_D, bevel=0.005)
    for sx in (-1, 1):
        x0, x1 = sorted((sx * 0.005, sx * 0.155))
        plate(k, x0, 0.1, x1, 0.45, 0.842, BLUE)
        k.beam((x0 + 0.01, 0.13, 0.862), (x1 - 0.01, 0.42, 0.862), 0.018, BLUE_D, bevel=0)
    with k.at(0, 0.53, 0.845, pitch=90):
        gear(k, 0.062, 0.02, BRASS, 10)
    # Main hall with a glass roof, flanked by stacks.
    h = 0.78 + 0.07 * level
    w = 0.84
    k.box(-w / 2 - 0.02, 0.08, -w / 2 - 0.02, w / 2 + 0.02, 0.2, w / 2 + 0.02, 0x8A8684, bevel=0.008)
    brickhouse(k, w, w, 0.18, h, RED, size=0.1, row=0.05)
    for i, a, z in around(k, w, w):
        for x in (-0.27, 0.0, 0.27):
            pane(k, x, 0.44, z + 0.005, 0.15, h - 0.62, nx=3, ny=4, frame=STEEL_D, arch=True)
        for x in (-a, -0.135, 0.135, a):
            k.box(x - 0.028, 0.18, z - 0.008, x + 0.028, h, z + 0.026, RED_D, bevel=0.003)
            k.box(x - 0.034, h - 0.05, z - 0.008, x + 0.034, h - 0.02, z + 0.034, BRASS, bevel=0, mat=GLOSS)
    cornice(k, w, w, h - 0.01, 0.045, 0xD8C8B0, out=0.035)
    gl = h + 0.035
    k.hull([(x, yy, z) for z in (-w / 2, w / 2) for x, yy in ((-w / 2, gl), (w / 2, gl), (0.24, gl + 0.15), (-0.24, gl + 0.15))], STEEL_D)
    for sx in (-1, 1):
        for j in range(8):
            z0, z1 = -w / 2 + w * j / 8 + 0.008, -w / 2 + w * (j + 1) / 8 - 0.008
            p = [(sx * (w / 2 - 0.012), gl + 0.012, z0), (sx * (w / 2 - 0.012), gl + 0.012, z1), (sx * 0.252, gl + 0.147, z1), (sx * 0.252, gl + 0.147, z0)]
            k.faces([(a + sx * 0.003, b + 0.004, c) for a, b, c in p], [[0, 1, 2, 3] if sx < 0 else [3, 2, 1, 0]], [0xFFCE78 if k.rnd.random() < 0.6 else GLASS_L], mat=GLOSS)
    for sx, sz in ((-1, -1), (1, -1)) if level < 3 else ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        chimney(k, sx * 0.34, sz * 0.34, h, h + (0.62 if sz < 0 else 0.42) + 0.04 * level, 0.075, RED, 0xD8C8B0)
    # The clock tower.
    t = 0.19
    y2 = gl + 0.46 + 0.06 * level
    k.box(-t, gl, -t, t, y2, t, RED_D, bevel=0.004)
    for i, a, z in around(k, t * 2, t * 2):
        courses(k, -a, gl + 0.1, a, y2, z, RED)
        with k.at(0, y2 - 0.14, z + 0.006, pitch=90):
            k.lathe([(0.13, 0), (0.13, 0.018), (0.108, 0.02), (0.0, 0.02)], BRASS, n=20, mat=GLOSS, dense=9, colors=[BRASS, BRASS, 0xFFF6DA])
        k.beam((0, y2 - 0.14, z + 0.028), (0, y2 - 0.055, z + 0.028), 0.012, SOOT, bevel=0)
        k.beam((0, y2 - 0.14, z + 0.028), (0.055, y2 - 0.12, z + 0.028), 0.014, SOOT, bevel=0)
        for s in (-1, 1):
            k.box(s * t - 0.03, gl, z - 0.03, s * t + 0.03, y2, z + 0.016, 0xD8C8B0, bevel=0.004)
    cornice(k, t * 2, t * 2, y2 - 0.005, 0.045, BRASS, out=0.04, mat=GLOSS)
    for sx in (-1, 1):
        for sz in (-1, 1):
            k.box(sx * 0.14 - 0.022, y2 + 0.04, sz * 0.14 - 0.022, sx * 0.14 + 0.022, y2 + 0.2, sz * 0.14 + 0.022, 0xD8C8B0, bevel=0)
    k.lathe([(0.08, y2 + 0.06), (0.06, y2 + 0.1), (0.035, y2 + 0.17), (0.0, y2 + 0.18)], BRASS, n=12, mat=GLOSS, dense=9)
    cornice(k, 0.34, 0.34, y2 + 0.19, 0.025, 0xD8C8B0, out=0.02)
    hipped(k, 0.36, 0.36, y2 + 0.215, 0.34, BLUE, top=0.05, topd=0.05, rows=6, cap=BRASS, over=0.02)
    k.flag(0, y2 + 0.55, y2 + 0.92, 0, w=0.34, h=0.2)
    if level >= 2:
        for sx in (-1, 1):
            k.cloth(sx * 0.135, h - 0.06, w / 2 + 0.04, 0.1, 0.34)
            pipe(k, [(sx * 0.46, 0.14, -0.2), (sx * 0.46, h * 0.8, -0.2), (sx * 0.4, h * 0.8, -0.2)], 0.03, BRASS, collar=STEEL_D)
            pipe(k, [(sx * 0.46, 0.14, 0.12), (sx * 0.46, h * 0.62, 0.12), (sx * 0.4, h * 0.62, 0.12)], 0.024, 0xC07A4A, collar=STEEL_D)
    return k, {}


LEVELED = dict(archer=archer, ballista=ballista, catapult=catapult, frost=frost, brazier=brazier, banner=banner, repeater=repeater,
               house=house, lumber=lumber, quarry=quarry, barracks=barracks, keep=keep)
SINGLE = dict(ballista_head=ballista_head, catapult_head=catapult_head, repeater_head=repeater_head, wall_block=wall_block)
