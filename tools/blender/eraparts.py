"""Building parts shared by the later ages (eras.py): flat brickwork, window grids, pipes, railings, roofs and roof clutter.

The medieval masonry of kit.py lays every stone as a solid. These ages are built from flat, cheap surfaces instead, so a
whole street of them costs the phone no more than before.
"""
from kit import *  # noqa: F401,F403

BRICK, BRICK_D, CREAM = 0xC06A4E, 0x8E4836, 0xF2E6CA
BRONZE = 0xCE9040
STEEL, STEEL_D, STEEL_L, SOOT = 0x7E8A9C, 0x4C5464, 0xAEB9C8, 0x35363E
CONC, CONC_D, CONC_L = 0xB9BEBF, 0x8C9297, 0xD6DADB
GLASS, GLASS_D, GLASS_L = 0x4E9DBB, 0x2A5B78, 0x9CD6E6
HAZARD = 0xFFA928
HULL, HULL_D, HULL_L, PALE = 0x46527C, 0x2A3152, 0x6B7AAA, 0xBCC7E6
CYAN, MAGENTA, AMBER, VIOLET, GREEN, ORANGE = 0x39DCFF, 0xFF4AC8, 0xFFBE4A, 0xA27BFF, 0x4DF5A8, 0xFF8038


def quad(k, x0, y0, x1, y1, z, color, mat=MATTE):
    k.faces([(x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z)], [[0, 1, 2, 3]], [color], mat=mat)


def floor(k, x0, z0, x1, z1, y, color, mat=MATTE):
    k.faces([(x0, y, z1), (x1, y, z1), (x1, y, z0), (x0, y, z0)], [[0, 1, 2, 3]], [color], mat=mat)


def around(k, w, d):
    """Runs over the four walls of a w x d house: yields (number, half width, distance) with the wall facing +z."""
    for i in range(4):
        with k.at(yaw=i * 90):
            yield (i, w / 2, d / 2) if i % 2 == 0 else (i, d / 2, w / 2)


def courses(k, x0, y0, x1, y1, z, color=BRICK, size=0.085, row=0.042, holes=(), mortar=None):
    """Flat brickwork on the plane z, facing +z."""
    rnd = k.rnd
    quad(k, x0, y0, x1, y1, z + 0.001, mortar or mix(color, 0xE8DCC8, 0.42))
    rows = max(1, round((y1 - y0) / row))
    rh = (y1 - y0) / rows
    pts, fs, cs = [], [], []
    for r in range(rows):
        y = y0 + r * rh
        x = x0 - (0.5 * size if r % 2 else 0)
        while x < x1 - 0.004:
            a, b = max(x, x0), min(x + size, x1)
            x += size
            if any(y + rh > h[1] + 0.006 and y < h[3] - 0.006 and a < h[2] - 0.004 and b > h[0] + 0.004 for h in holes) or b - a < 0.012:
                continue
            n = len(pts)
            pts += [(a + 0.003, y + 0.0035, z + 0.005), (b - 0.003, y + 0.0035, z + 0.005), (b - 0.003, y + rh - 0.0035, z + 0.005), (a + 0.003, y + rh - 0.0035, z + 0.005)]
            fs.append([n, n + 1, n + 2, n + 3])
            cs.append(lin(mix(color, rnd.choice((0xFFD8B8, 0x5A2A24, color, 0xA08070)), rnd.uniform(0.0, 0.3))) * rnd.uniform(0.88, 1.12))
    if fs:
        k.faces(pts, fs, cs)


def rcourses(k, r0, r1, y0, y1, color=BRICK, size=0.1, row=0.048):
    """Flat brickwork around a tapering round wall."""
    rows = max(1, round((y1 - y0) / row))
    rh = (y1 - y0) / rows
    k.lathe([(r0, y0), (r1, y1)], mix(color, 0xE8DCC8, 0.42), n=20, dense=9)
    p = lambda a, r, y: (math.cos(a) * r, y, math.sin(a) * r)
    pts, fs, cs = [], [], []
    for q in range(rows):
        ya, yb = y0 + q * rh + 0.0035, y0 + (q + 1) * rh - 0.0035
        ra, rb = (r0 + (r1 - r0) * (y - y0) / (y1 - y0) + 0.007 for y in (ya, yb))
        n = max(8, round(TAU * r0 / size))
        for i in range(n):
            a0, a1 = (i + (0.5 if q % 2 else 0)) * TAU / n + 0.012, (i + 1 + (0.5 if q % 2 else 0)) * TAU / n - 0.012
            v = len(pts)
            pts += [p(a1, ra, ya), p(a0, ra, ya), p(a0, rb, yb), p(a1, rb, yb)]
            fs.append([v, v + 1, v + 2, v + 3])
            cs.append(lin(mix(color, k.rnd.choice((0xFFD8B8, 0x5A2A24, color, 0xA08070)), k.rnd.uniform(0.0, 0.3))) * k.rnd.uniform(0.88, 1.12))
    k.faces(pts, fs, cs)


def brickhouse(k, w, d, y0, y1, color=BRICK, holes=None, **kw):
    """A brick box; `holes(i)` gives the openings of wall i."""
    k.box(-w / 2, y0, -d / 2, w / 2, y1, d / 2, mix(color, 0x3A2A28, 0.35), bevel=0.003)
    for i, a, z in around(k, w, d):
        courses(k, -a, y0, a, y1, z, color, holes=holes(i) if holes else (), **kw)


def quoins(k, w, d, y0, y1, color=STONE_L, size=0.06, step=0.075):
    """Dressed stones on the four corners."""
    n = max(1, round((y1 - y0) / step))
    h = (y1 - y0) / n
    for sx in (-1, 1):
        for sz in (-1, 1):
            for r in range(n):
                a, b = (size, size * 0.66) if r % 2 else (size * 0.66, size)
                xs, zs = sorted((sx * (w / 2 + 0.012), sx * (w / 2 - a))), sorted((sz * (d / 2 + 0.012), sz * (d / 2 - b)))
                k.box(xs[0], y0 + r * h + 0.002, zs[0], xs[1], y0 + (r + 1) * h - 0.002, zs[1], k.stone(color), bevel=0)


def cornice(k, w, d, y, h, color, out=0.03, mat=MATTE, bevel=0.006):
    k.box(-w / 2 - out, y, -d / 2 - out, w / 2 + out, y + h, d / 2 + out, color, bevel=bevel, mat=mat)


def pane(k, x, y, z, w, h, nx=2, ny=3, frame=CREAM, lit=True, glass=GLASS_D, arch=False, sill=True):
    """A window with glazing bars; arched ones get a fan light."""
    t = min(0.013, w * 0.16)
    k.box(x - w / 2 - t, y - t, z - 0.004, x + w / 2 + t, y + h + t, z + 0.012, frame, bevel=0)
    if sill:
        k.box(x - w / 2 - t * 1.8, y - t * 1.9, z - 0.004, x + w / 2 + t * 1.8, y - t * 0.5, z + 0.026, frame, bevel=0)
    col, mat = (0xFFCB72, GLOW) if lit else (glass, GLOSS)
    gx, gy = w / nx, h / ny
    for i in range(nx):
        for j in range(ny):
            c = col if lit else mix(col, 0xBFE8F4, k.rnd.uniform(0, 0.4))
            quad(k, x - w / 2 + i * gx + 0.003, y + j * gy + 0.003, x - w / 2 + (i + 1) * gx - 0.003, y + (j + 1) * gy - 0.003, z + 0.0135, c, mat)
    if arch:
        r = w / 2
        rim = [(x + math.cos(math.pi * i / 6) * (r + t), y + h + math.sin(math.pi * i / 6) * (r + t)) for i in range(7)]
        k.hull([(a, b, zz) for a, b in rim for zz in (z - 0.004, z + 0.012)], frame)
        k.faces([(x, y + h + 0.004, z + 0.0135)] + [(x + math.cos(math.pi * i / 6) * (r - 0.003), y + h + 0.004 + math.sin(math.pi * i / 6) * (r - 0.005), z + 0.0135) for i in range(7)],
                [[0, i + 1, i + 2] for i in range(6)], [col] * 6, mat=mat)


def tube(k, a, b, r, color, n=8, mat=MATTE, r1=None):
    """A round bar from a to b."""
    a, b = Vector(a), Vector(b)
    d = (b - a).normalized()
    s = d.cross(Vector((0, 1, 0)) if abs(d.y) < 0.95 else Vector((1, 0, 0))).normalized()
    u = s.cross(d)
    ring = lambda p, q: [tuple(p + (s * math.cos(i * TAU / n) + u * math.sin(i * TAU / n)) * q) for i in range(n)]
    k.hull(ring(a, r) + ring(b, r if r1 is None else r1), color, mat=mat, grad=0.04)


def pipe(k, pts, r, color, mat=GLOSS, collar=None, n=7):
    """A pipe through the points, with balls at its bends."""
    for a, b in zip(pts, pts[1:]):
        tube(k, a, b, r, color, n=n, mat=mat)
    for p in pts[1:-1]:
        k.ball(r * 1.12, collar or color, *p, mat=mat, n=7)
    if collar:
        for p, q in ((pts[0], pts[1]), (pts[-1], pts[-2])):
            d = (Vector(q) - Vector(p)).normalized() * r * 1.1
            tube(k, p, tuple(Vector(p) + d), r * 1.45, collar, n=n, mat=mat)


def railing(k, pts, h=0.07, color=STEEL_D, closed=False, step=0.13):
    """Posts and two rails along the points (at floor height)."""
    pts = list(pts) + ([pts[0]] if closed else [])
    for a, b in zip(pts, pts[1:]):
        va, vb = Vector(a), Vector(b)
        n = max(1, round((vb - va).length / step))
        for i in range(n):
            p = va + (vb - va) * i / n
            k.beam(tuple(p), (p.x, p.y + h, p.z), 0.011, color, bevel=0)
        for q in (h, h * 0.52):
            k.beam((va.x, va.y + q, va.z), (vb.x, vb.y + q, vb.z), 0.01, color, bevel=0)


def ngon(r, y, n=12, phase=0.0):
    return [(math.cos(phase + i * TAU / n) * r, y, math.sin(phase + i * TAU / n) * r) for i in range(n)]


def slope(k, a0, a1, b0, b1, rows, cols, color, lift=0.007, tones=(0xFFFFFF, 0x101828)):
    """A tiled roof face: a = eaves, b = ridge, left to right seen from outside."""
    a0, a1, b0, b1 = (Vector(v) for v in (a0, a1, b0, b1))
    n = (a1 - a0).cross(b0 - a0 if (b0 - a0).length > 1e-4 else b1 - a0).normalized()
    pts, fs, cs = [], [], []
    for r in range(rows):
        f0, f1 = r / rows, min((r + 1) / rows + 0.1 / rows, 1)
        s = 0.5 if r % 2 else 0.0
        for c in range(-1 if s else 0, cols):
            g0, g1 = max((c + s) / cols, 0.0) + 0.05 / cols, min((c + 1 + s) / cols, 1.0) - 0.05 / cols
            at = lambda f, g: (a0 + (a1 - a0) * g) * (1 - f) + (b0 + (b1 - b0) * g) * f
            p, q, u, v = at(f0, g0) + n * lift, at(f0, g1) + n * lift, at(f1, g1) + n * 0.001, at(f1, g0) + n * 0.001
            i = len(pts)
            pts += [p, q, u, v, at(f0, g0), at(f0, g1)]
            t = lin(mix(color, k.rnd.choice((*tones, color)), k.rnd.uniform(0.02, 0.2))) * k.rnd.uniform(0.88, 1.1)
            fs += [[i, i + 1, i + 2, i + 3], [i + 4, i + 5, i + 1, i]]
            cs += [t, t * 0.5]
    k.faces([tuple(p) for p in pts], fs, cs)


def hipped(k, w, d, y, h, color, top=0.0, topd=None, rows=5, over=0.03, cap=STONE_L, under=None):
    """A hipped or mansard roof on a w x d house; its upper edge is `top` x `topd` wide."""
    W, D = w / 2 + over, d / 2 + over
    tw, td = top / 2, (topd if topd is not None else max(d - w + top, 0)) / 2
    low, up = [(-W, D), (W, D), (W, -D), (-W, -D)], [(-tw, td), (tw, td), (tw, -td), (-tw, -td)]
    k.hull([(x, yy, z) for x, z in low for yy in (y - 0.012, y)] + [(x * 0.995, y + h - 0.004, z * 0.995) for x, z in up], under or mix(color, 0x101018, 0.5))
    for i in range(4):
        (ax, az), (bx, bz) = low[i], low[(i + 1) % 4]
        (cx, cz), (dx, dz) = up[i], up[(i + 1) % 4]
        cols = max(3, round(math.hypot(bx - ax, bz - az) / 0.075))
        slope(k, (ax, y, az), (bx, y, bz), (cx, y + h, cz), (dx, y + h, dz), rows, cols, color)
    for (ax, az), (bx, bz) in zip(low, up):
        k.beam((ax, y + 0.004, az), (bx, y + h + 0.004, bz), 0.018, mix(color, 0xFFFFFF, 0.25), bevel=0)
    if tw > 0.02:
        cornice(k, top, td * 2, y + h - 0.006, 0.02, cap, out=0.012, bevel=0)


def dome(k, r, y, h, color, n=14, ribs=None, mat=GLOSS, lantern=GOLD):
    prof = [(math.cos(t * math.pi / 12) * r, y + math.sin(t * math.pi / 12) * h) for t in range(6)] + [(r * 0.1, y + h)]
    k.lathe(prof, color, n=n, mat=mat, dense=9, grad=0.2)
    if ribs is not None:
        for i in range(8):
            a = i * TAU / 8
            for (r0, y0), (r1, y1) in zip(prof, prof[1:]):
                k.beam((math.cos(a) * r0, y0, math.sin(a) * r0), (math.cos(a) * r1, y1, math.sin(a) * r1), 0.014, ribs, bevel=0)
    if lantern is not None:
        k.lathe([(r * 0.2, y + h - 0.02), (r * 0.18, y + h + 0.05), (r * 0.26, y + h + 0.055), (0.0, y + h + 0.13)], lantern, n=8, mat=GLOSS, dense=9)


def chimney(k, x, z, y0, y1, r, color=BRICK, cap=STONE_L, smoke=False):
    """A tall round factory chimney with collars and a dark mouth."""
    with k.at(x, 0, z):
        k.box(-r * 1.35, y0, -r * 1.35, r * 1.35, y0 + r * 1.6, r * 1.35, mix(color, 0x3A2A28, 0.15), bevel=0.006)
        rcourses(k, r * 1.08, r * 0.74, y0 + r * 1.5, y1, color, size=0.07, row=0.05)
        for f in (0.38, 0.72):
            rr = r * (1.08 - 0.34 * f)
            yy = y0 + (y1 - y0) * f
            k.lathe([(rr + 0.008, yy), (rr + 0.008, yy + 0.016)], cap, n=14, dense=9)
        k.lathe([(r * 0.76, y1 - 0.05), (r * 1.02, y1 - 0.015), (r * 1.02, y1 + 0.02), (r * 0.62, y1 + 0.02), (r * 0.56, y1 - 0.02), (0.0, y1 - 0.02)], cap, n=14, dense=9,
                colors=[cap, cap, cap, SOOT, 0x18181C])


def barrel(k, x, z, y=0.0, s=1.0, color=0x80532F, hoop=0x44464E):
    with k.at(x, y, z, s=s):
        k.lathe([(0.04, 0), (0.05, 0.045), (0.05, 0.065), (0.04, 0.11), (0.0, 0.108)], color, n=9, dense=9)
        for yy in (0.02, 0.088):
            k.lathe([(0.0475, yy - 0.005), (0.049, yy + 0.005)], hoop, n=9)


def crate(k, x, z, y=0.0, s=0.1, yaw=0.0, color=WOOD):
    with k.at(x, y, z, yaw=yaw):
        k.box(-s / 2, 0, -s / 2, s / 2, s * 0.85, s / 2, color, bevel=0)
        for i, a, zz in around(k, s, s):
            quad(k, -a * 0.72, s * 0.14, a * 0.72, s * 0.71, zz + 0.002, mix(color, 0x2A1810, 0.35))


def gabion(k, x, z, y, r=0.06, h=0.12):
    """A wicker basket filled with earth."""
    with k.at(x, y, z):
        k.lathe([(r * 0.94, 0), (r, h * 0.25), (r * 0.95, h * 0.5), (r, h * 0.75), (r * 0.94, h), (r * 0.7, h + 0.004), (0, h + 0.022)], 0xB98E54, n=9, dense=9,
                colors=[0x9A7442, 0xC49A5E, 0x9A7442, 0xC49A5E, 0xA88450, 0x6E5238])


def sandbags(k, r, y, a0, a1, rows=2, color=0xC8B184, h=0.042, n=None):
    """A curved breastwork of sandbags (angles in degrees, 90 = front)."""
    n = n or max(2, round(abs(a1 - a0) / 24))
    for q in range(rows):
        for i in range(n):
            s = 0.5 if q % 2 else 0.0
            b0, b1 = (a0 + (a1 - a0) * min(max((i + s + e) / n, 0), 1) for e in (0.03, 0.97))
            if b1 - b0 > 2:
                k.sector(r - 0.062, r, b0, b1, y + q * h * 0.92, y + (q + 1) * h, mix(color, k.rnd.choice((0xFFFFFF, 0x6A5A3A)), k.rnd.uniform(0, 0.2)), steps=2, bevel=0.014)


def bush(k, x, z, y=0.0, r=0.05, color=0x5E9A3C):
    k.rock(r, x, y + r * 0.7, z, color=color, seed=k.rnd.randint(1, 99))


def tree(k, x, z, y=0.0, s=1.0, color=0x5E9A3C):
    k.beam((x, y, z), (x, y + 0.1 * s, z), 0.016 * s, WOOD_D, bevel=0)
    k.rock(0.06 * s, x, y + 0.14 * s, z, color=color, squash=1.0, seed=k.rnd.randint(1, 99))
    k.rock(0.042 * s, x + 0.022 * s, y + 0.2 * s, z - 0.01, color=mix(color, 0xD8F080, 0.25), squash=1.0, seed=k.rnd.randint(1, 99))


def dish(k, r, color=CONC_L, back=CONC_D):
    """A parabolic dish opening upwards (tilt it with k.at)."""
    k.lathe([(0.0, 0.0), (r * 0.5, r * 0.1), (r, r * 0.42), (r * 0.97, r * 0.46), (r * 0.48, r * 0.17), (0.0, r * 0.08)], color, n=16, dense=9, colors=[back, back, color, color, color])
    for i in range(3):
        a = i * TAU / 3
        k.beam((math.cos(a) * r * 0.62, r * 0.24, math.sin(a) * r * 0.62), (0, r * 0.72, 0), 0.008, back, bevel=0)
    k.ball(r * 0.1, back, 0, r * 0.72, 0, n=6)


def fan(k, x, y, z, s=0.07, color=CONC_L):
    """A roof unit with a fan."""
    k.box(x - s, y, z - s, x + s, y + s * 0.95, z + s, color, bevel=0.005)
    with k.at(x, y + s * 0.95, z):
        k.lathe([(s * 0.74, 0), (s * 0.74, 0.006), (s * 0.62, 0.006), (s * 0.6, 0.001), (0, 0.001)], STEEL_D, n=12, dense=9, colors=[STEEL_D, STEEL_D, SOOT, SOOT])
        for i in range(3):
            with k.at(yaw=i * 60):
                k.box(-s * 0.55, 0.002, -0.006, s * 0.55, 0.007, 0.006, STEEL_L, bevel=0)


def helipad(k, r, y, deck=CONC_D, line=HAZARD, lights=None, n=16, thick=0.03):
    """A round landing pad with an H."""
    k.lathe([(r * 0.9, y - thick), (r, y - thick * 0.5), (r, y)], deck, n=n, dense=9)
    ring = lambda a, b, c, mat: k.faces([p for i in range(n) for p in ((math.cos(i * TAU / n) * a, y + 0.0025, math.sin(i * TAU / n) * a), (math.cos(i * TAU / n) * b, y + 0.0025, math.sin(i * TAU / n) * b))],
                                        [[2 * i, 2 * ((i + 1) % n), 2 * ((i + 1) % n) + 1, 2 * i + 1] for i in range(n)], [c] * n, mat=mat)
    ring(r * 0.74, r * 0.84, line, LIGHT if lights else MATTE)
    w = r * 0.13
    mark = PALE if lights else 0xFFFFFF
    m = DIM if lights else MATTE
    floor(k, -r * 0.34 - w / 2, -r * 0.42, -r * 0.34 + w / 2, r * 0.42, y + 0.003, mark, m)
    floor(k, r * 0.34 - w / 2, -r * 0.42, r * 0.34 + w / 2, r * 0.42, y + 0.003, mark, m)
    floor(k, -r * 0.34, -w / 2, r * 0.34, w / 2, y + 0.003, mark, m)
    for i in range(8):
        a = (i + 0.5) * TAU / 8
        x, z = math.cos(a) * r * 0.94, math.sin(a) * r * 0.94
        k.box(x - 0.011, y, z - 0.011, x + 0.011, y + 0.014, z + 0.011, lights or 0xFF5A3A, bevel=0, mat=LIGHT if lights else GLOW)


def stripes(k, x0, y0, x1, y1, z, n=6, a=HAZARD, b=0x2C2E34):
    """Warning stripes on a plane facing +z."""
    quad(k, x0, y0, x1, y1, z, b)
    h, w = y1 - y0, (x1 - x0) / n
    for i in range(n):
        p = x0 + i * w
        k.faces([(p, y0, z + 0.002), (p + w * 0.5, y0, z + 0.002), (min(p + w * 0.5 + h * 0.6, x1), y1, z + 0.002), (min(p + h * 0.6, x1), y1, z + 0.002)], [[0, 1, 2, 3]], [a])


# ------------------------------------------------------------------ the last age

def city_light(k, warm=0.5):
    """Colour and strength of a lit window."""
    r = k.rnd.random()
    return (0xFFD890, DIM) if r < warm else (0x8FE8FF, DIM) if r < warm + 0.28 else (0xFF9AE0, DIM) if r < warm + 0.36 else (0xFFF4D8, LIGHT)


def facade(k, w, d, y0, y1, hull=HULL, glass=0x2F5E92, lit=0.45, fl=0.075, cell=0.07, fins=True, warm=0.5, walls=(0, 1, 2, 3)):
    """A skyscraper section: storeys of windows, many of them lit, between floor lines and corner fins."""
    k.box(-w / 2, y0, -d / 2, w / 2, y1, d / 2, hull, bevel=0.004)
    n = max(1, round((y1 - y0) / fl))
    h = (y1 - y0) / n
    for i, a, z in around(k, w, d):
        if i not in walls:
            continue
        cols = max(2, round(2 * a * 0.9 / cell))
        cw = 2 * a * 0.9 / cols
        for j in range(n):
            ya = y0 + j * h
            quad(k, -a, ya, a, ya + h * 0.16, z + 0.003, mix(hull, PALE, 0.3))
            run, on = 0, False
            for c in range(cols):
                if run == 0:
                    run, on = k.rnd.randint(1, 3), k.rnd.random() < lit
                    col, mat = city_light(k, warm) if on else (mix(glass, 0x9AD4F0, k.rnd.uniform(0, 0.35)), MATTE)
                run -= 1
                x = -a * 0.9 + c * cw
                quad(k, x + 0.004, ya + h * 0.26, x + cw - 0.004, ya + h * 0.9, z + 0.004, col, mat)
    if fins:
        for sx in (-1, 1):
            for sz in (-1, 1):
                x, z = sx * w / 2, sz * d / 2
                k.box(x - 0.012, y0, z - 0.012, x + 0.012, y1 + 0.012, z + 0.012, HULL_L, bevel=0)


def strip(k, a, b, color, w=0.014, mat=LIGHT):
    """A neon tube."""
    k.beam(a, b, w, color, bevel=0, mat=mat)


def sign(k, x, y, z, w, h, color, second=None, seed=0):
    """A neon sign facing +z: frame, dark board and unreadable glyphs."""
    rnd = random.Random(seed + 3)
    k.box(x - w / 2, y, z, x + w / 2, y + h, z + 0.02, 0x1C2038, bevel=0)
    e, f = z + 0.021, 0.007
    for c in ((x - w / 2, y, x + w / 2, y + f), (x - w / 2, y + h - f, x + w / 2, y + h), (x - w / 2, y, x - w / 2 + f, y + h), (x + w / 2 - f, y, x + w / 2, y + h)):
        quad(k, *c, e, color, LIGHT)
    tall = h > w
    n = max(1, round((h if tall else w) / (w if tall else h) * 1.05))
    s = (h if tall else w) / n
    for i in range(n):
        cx, cy = (x, y + h - (i + 0.5) * s) if tall else (x - w / 2 + (i + 0.5) * s, y + h / 2)
        g = min(s, w, h) * 0.3
        col = second if second and i % 2 else color
        for q in range(3):
            yy = cy - g + q * g
            if rnd.random() < 0.8:
                quad(k, cx - g * rnd.uniform(0.5, 1), yy - 0.0045, cx + g * rnd.uniform(0.5, 1), yy + 0.0045, e + 0.001, col, LIGHT)
        for sx in (-1, 1):
            if rnd.random() < 0.65:
                xx = cx + sx * g * rnd.choice((0.0, 0.8))
                quad(k, xx - 0.0045, cy - g, xx + 0.0045, cy + g * rnd.choice((0.2, 1)), e + 0.0015, col, LIGHT)


def kerbstone(k, half=0.49, color=0x8C97BC, light=CYAN):
    """Pavement under a building of the last age, with a line of light."""
    k.slab(half, 0.07, 0, 0.035, color, bevel=0.008)
    for i, a, z in around(k, half * 2, half * 2):
        strip(k, (-half + 0.09, 0.036, half - 0.03), (half - 0.09, 0.036, half - 0.03), light, 0.01)
