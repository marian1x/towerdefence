"""A small modelling kit for original, chunky architecture with natural surfaces (used by stronghold.py).

Everything is authored in game coordinates (x right, y up, z towards the camera). Parts are closed solids with
chamfered edges and vertex colors; `finish` bakes ambient occlusion into those colors, so a whole tower is one mesh
with one draw call and still looks painted.
"""
import math
import random

import bmesh
import bpy
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree

BLUE, BLUE_D, BLUE_L = 0x2E68C4, 0x1F4890, 0x5292E2
STONE, STONE_D, STONE_L = 0xB0B1B0, 0x83858A, 0xC8C5BD
SAND, SAND_D, SAND_L = 0xCDB992, 0xA58F6C, 0xDCCDAC
GOLD, GOLD_D = 0xF6BC3A, 0xC98A20
WOOD, WOOD_D, WOOD_L = 0xA86C3A, 0x744826, 0xCF9A5E
IRON, DARK = 0x6A7484, 0x343A48
PLASTER = 0xF1E5CA
TERRA, TERRA_D = 0xDB6F3E, 0xB04E2A
STRAW = 0xE8BC5C
ICE, ICE_D = 0x8FE6FF, 0x3E9BE0
FIRE, FIRE_L = 0xFF7A22, 0xFFD45E
ROCK, ROCK_L = 0x8D919A, 0xB6BABE

MATTE, GLOSS, GLOW, FROST = 0, 1, 2, 3
# Light in its own colour, full and half as bright. A model that uses them has a single material: the game draws it
# with its neon shader, which reads the brightness from the alpha of the vertex colours.
LIGHT, DIM = 4, 5
TAU = math.tau


def lin(c):
    out = []
    for s in (16, 8, 0):
        v = (c >> s & 255) / 255
        out.append(v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4)
    return Vector(out)


def mix(a, b, t):
    return sum(int(round((a >> s & 255) * (1 - t) + (b >> s & 255) * t)) << s for s in (16, 8, 0))


def T(x=0.0, y=0.0, z=0.0):
    return Matrix.Translation((x, y, z))


def R(axis, deg):
    return Matrix.Rotation(math.radians(deg), 4, axis)


class Kit:
    def __init__(self, seed=1):
        self.bm = bmesh.new()
        self.col = self.bm.loops.layers.float_color.new("Color")
        self.m = [Matrix.Identity(4)]
        # Rigid skinning: every solid belongs to the current bone (figures.py).
        self.bones = []
        self.bone = None
        self.bone_layer = self.bm.verts.layers.int.new("bone")
        self.rnd = random.Random(seed)

    # -- transforms: `with k.at(x, y, z, yaw=..)`
    def at(self, x=0.0, y=0.0, z=0.0, yaw=0.0, pitch=0.0, roll=0.0, s=1.0):
        kit = self
        local = T(x, y, z) @ R('Y', yaw) @ R('X', pitch) @ R('Z', roll) @ Matrix.Scale(s, 4)

        class Scope:
            def __enter__(self):
                kit.m.append(kit.m[-1] @ local)

            def __exit__(self, *_):
                kit.m.pop()
        return Scope()

    # -- adding finished solids
    def _add(self, tmp, color, mat, jitter, grad, tint=None):
        bmesh.ops.recalc_face_normals(tmp, faces=list(tmp.faces))
        ys = [v.co.y for v in tmp.verts]
        lo, span = min(ys), max(max(ys) - min(ys), 1e-6)
        shift = 1.0 + (self.rnd.random() - 0.5) * 2 * jitter
        m = self.m[-1]
        made = {v: self.bm.verts.new(m @ v.co) for v in tmp.verts}
        if self.bone:
            if self.bone not in self.bones:
                self.bones.append(self.bone)
            for v in made.values():
                v[self.bone_layer] = self.bones.index(self.bone)
        for f in tmp.faces:
            try:
                nf = self.bm.faces.new([made[v] for v in f.verts])
            except ValueError:
                continue
            nf.material_index = mat
            nf.smooth = True
            for lp, src in zip(nf.loops, f.loops):
                base = tint(src.vert.co, f) if tint else color
                g = shift * ((1 - grad) + 1.4 * grad * (src.vert.co.y - lo) / span)
                c = lin(base) * g
                lp[self.col] = (min(c.x, 1), min(c.y, 1), min(c.z, 1), 1.0)
        tmp.free()

    def faces(self, pts, faces, colors, mat=MATTE, smooth=True):
        """Open surface pieces with one sRGB or linear colour each; faces run counter-clockwise seen from outside."""
        m = self.m[-1]
        made = [self.bm.verts.new(m @ Vector(p)) for p in pts]
        if self.bone:
            if self.bone not in self.bones:
                self.bones.append(self.bone)
            for v in made:
                v[self.bone_layer] = self.bones.index(self.bone)
        for f, c in zip(faces, colors):
            c = lin(c) if isinstance(c, int) else c
            nf = self.bm.faces.new([made[i] for i in f])
            nf.material_index = mat
            nf.smooth = smooth
            for lp in nf.loops:
                lp[self.col] = (min(c[0], 1), min(c[1], 1), min(c[2], 1), 1.0)

    def pillow(self, ring, inner, color, bottom=True):
        """One raised stone: outer and inner ring (4 points each, counter-clockwise from the lower left)."""
        c = lin(color) * (0.86 + self.rnd.random() * 0.26)
        self.faces(ring + inner, [[4, 5, 6, 7]] + [[i, (i + 1) % 4, 4 + (i + 1) % 4, 4 + i] for i in range(4)], [c, c * 0.6, c * 0.8, c * 1.12, c * 0.8])

    def stone(self, color):
        """A tone near the wall's own colour: lighter, darker, warmer or cooler."""
        return mix(color, self.rnd.choice((0xFFFFFF, 0x4A4A50, 0xB89A70, 0x8090A8, color, color)), self.rnd.uniform(0.05, 0.26))

    def wall(self, x0, y0, x1, y1, z, color=STONE, size=0.13, row=0.075, out=0.014, holes=()):
        """Coursed masonry on the plane z, facing +z. `holes` are (x0, y0, x1, y1) openings."""
        rows = max(1, round((y1 - y0) / row))
        rh = (y1 - y0) / rows
        rnd = self.rnd
        self.faces([(x0, y0, z + 0.002), (x1, y0, z + 0.002), (x1, y1, z + 0.002), (x0, y1, z + 0.002)], [[0, 1, 2, 3]], [lin(mix(color, 0x3A3630, 0.42))])
        for r in range(rows):
            y = y0 + r * rh
            x = x0 - (rnd.uniform(0.3, 0.6) * size if r % 2 else 0)
            while x < x1 - 0.01:
                a, b = max(x, x0), min(x + size * rnd.uniform(0.75, 1.35), x1)
                if x1 - b < size * 0.35:
                    b = x1
                x = b
                for hx0, hy0, hx1, hy1 in holes:
                    if y + rh > hy0 + 0.01 and y < hy1 - 0.01 and a < hx1 and b > hx0:
                        if a < hx0 - 0.02:
                            b = x = hx0
                        else:
                            a, b = 0, 0
                            x = hx1
                if b - a < 0.02:
                    continue
                g, e = 0.004, min(0.013, (b - a) * 0.25)
                q = out * rnd.uniform(0.7, 1.4)
                j = lambda: rnd.uniform(-0.003, 0.003)
                ring = [(a + g + j(), y + g, z), (b - g + j(), y + g, z), (b - g + j(), y + rh - g, z), (a + g + j(), y + rh - g, z)]
                inner = [(a + g + e, y + g + e, z + q), (b - g - e, y + g + e, z + q), (b - g - e, y + rh - g - e, z + q), (a + g + e, y + rh - g - e, z + q)]
                self.pillow(ring, inner, self.stone(color))

    def hull(self, pts, color, mat=MATTE, jitter=0.03, grad=0.1, tint=None):
        tmp = bmesh.new()
        for p in pts:
            tmp.verts.new(p)
        r = bmesh.ops.convex_hull(tmp, input=list(tmp.verts))
        loose = [g for g in dict.fromkeys(r["geom_interior"] + r["geom_unused"]) if isinstance(g, bmesh.types.BMVert) and g.is_valid]
        if loose:
            bmesh.ops.delete(tmp, geom=loose, context='VERTS')
        bmesh.ops.dissolve_limit(tmp, angle_limit=0.02, verts=list(tmp.verts), edges=list(tmp.edges))
        self._add(tmp, color, mat, jitter, grad, tint)

    def box(self, x0, y0, z0, x1, y1, z1, color, bevel=0.012, mat=MATTE, top=1.0, **kw):
        """Chamfered box; `top` scales the upper face (tapering)."""
        cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
        b = min(bevel, (x1 - x0) * 0.45, (y1 - y0) * 0.45, (z1 - z0) * 0.45)
        if b <= 0.0045:
            # Small parts: a chamfer nobody sees would cost four times the triangles.
            self.hull([(cx + (x - cx) * q, y, cz + (z - cz) * q) for x in (x0, x1) for y, q in ((y0, 1.0), (y1, top)) for z in (z0, z1)], color, mat, **kw)
            return
        pts = []
        for ix, sx in ((x0, 1), (x1, -1)):
            for iy, sy in ((y0, 1), (y1, -1)):
                for iz, sz in ((z0, 1), (z1, -1)):
                    k = top if sy < 0 else 1.0
                    for dx, dy, dz in ((0, b, b), (b, 0, b), (b, b, 0)):
                        px, py, pz = ix + sx * dx, iy + sy * dy, iz + sz * dz
                        pts.append((cx + (px - cx) * k, py, cz + (pz - cz) * k))
        self.hull(pts, color, mat, **kw)

    def cbox(self, w, h, d, color, y=0.0, **kw):
        self.box(-w / 2, y, -d / 2, w / 2, y + h, d / 2, color, **kw)

    def beam(self, a, b, w, color, h=None, bevel=0.008, **kw):
        """A square bar from a to b."""
        a, b = Vector(a), Vector(b)
        d = b - a
        up = Vector((0, 1, 0)) if abs(d.normalized().y) < 0.95 else Vector((0, 0, 1))
        side = up.cross(d).normalized()
        upv = d.cross(side).normalized()
        rot = Matrix((side, upv, d.normalized())).transposed().to_4x4()
        self.m.append(self.m[-1] @ Matrix.Translation(a) @ rot)
        h = h or w
        self.box(-w / 2, -h / 2, 0, w / 2, h / 2, d.length, color, bevel=bevel, **kw)
        self.m.pop()

    def lathe(self, profile, color, n=22, phase=0.0, mat=MATTE, colors=None, dense=0.16, **kw):
        """Turned solid from (radius, y) pairs, bottom to top; `colors` gives one color per profile segment."""
        rows, seg_of = [profile[0]], []
        for i in range(1, len(profile)):
            (r0, y0), (r1, y1) = profile[i - 1], profile[i]
            steps = max(1, int(math.hypot(r1 - r0, y1 - y0) / dense + 0.5))
            for s in range(1, steps + 1):
                rows.append((r0 + (r1 - r0) * s / steps, y0 + (y1 - y0) * s / steps))
                seg_of.append(i - 1)
        tmp = bmesh.new()
        tag = tmp.faces.layers.int.new("seg")
        rings = []
        for r, y in rows:
            if r < 1e-4:
                rings.append([tmp.verts.new((0, y, 0))])
            else:
                rings.append([tmp.verts.new((math.cos(phase + i * TAU / n) * r, y, math.sin(phase + i * TAU / n) * r)) for i in range(n)])
        for k in range(len(rings) - 1):
            a, b = rings[k], rings[k + 1]
            for i in range(n):
                j = (i + 1) % n
                if len(a) == 1 and len(b) == 1:
                    continue
                vs = [a[0], b[j], b[i]] if len(a) == 1 else [a[i], a[j], b[0]] if len(b) == 1 else [a[i], a[j], b[j], b[i]]
                tmp.faces.new(vs)[tag] = seg_of[k]
        if len(rings[0]) > 1:
            tmp.faces.new(rings[0])[tag] = 0
        if len(rings[-1]) > 1:
            tmp.faces.new(rings[-1])[tag] = len(profile) - 2
        tint = (lambda _co, f: colors[f[tag]]) if colors else None
        self._add(tmp, color, mat, kw.pop("jitter", 0.02), kw.pop("grad", 0.1), tint)

    def sector(self, r0, r1, a0, a1, y0, y1, color, steps=4, bevel=0.0, mat=MATTE, grow=0.0, **kw):
        """A curved block: from radius r0 to r1 between two angles (degrees; 90 = towards the camera)."""
        tmp = bmesh.new()
        b = bevel
        section = [(r0, y0), (r1, y0), (r1 + grow, y1 - b), (r1 + grow - b, y1), (r0 + b, y1), (r0, y1 - b)] if b else \
            [(r0, y0), (r1, y0), (r1 + grow, y1), (r0, y1)]
        rows = []
        for i in range(steps + 1):
            a = math.radians(a0 + (a1 - a0) * i / steps)
            rows.append([tmp.verts.new((math.cos(a) * r, y, math.sin(a) * r)) for r, y in section])
        m = len(section)
        for i in range(steps):
            for k in range(m):
                tmp.faces.new([rows[i][k], rows[i][(k + 1) % m], rows[i + 1][(k + 1) % m], rows[i + 1][k]])
        tmp.faces.new(rows[0])
        tmp.faces.new(rows[-1])
        self._add(tmp, color, mat, kw.pop("jitter", 0.03), kw.pop("grad", 0.1))

    def slab(self, half, chamfer, y0, y1, color, top=1.0, bevel=0.015, **kw):
        """Square block with cut corners (`half` = half its width), slightly beveled at the top."""
        def ring(h, y):
            c = chamfer * h / half
            return [(sx * a, y, sz * b) for sx in (-1, 1) for sz in (-1, 1) for a, b in ((h, h - c), (h - c, h))]
        self.hull(ring(half, y0) + ring(half * top, y1 - bevel) + ring(half * top - bevel, y1), color, **kw)

    def ball(self, r, color, x=0.0, y=0.0, z=0.0, mat=GLOSS, n=12):
        prof = [(math.sin(t * math.pi / 6) * r, y - math.cos(t * math.pi / 6) * r) for t in range(7)]
        prof[0] = (0, prof[0][1])
        prof[-1] = (0, prof[-1][1])
        with self.at(x, 0, z):
            self.lathe(prof, color, n=n, mat=mat, dense=9)

    def rock(self, r, x=0.0, y=0.0, z=0.0, color=ROCK, squash=0.8, seed=1):
        rnd = random.Random(seed)
        pts = []
        for i in range(15):
            u = 1 - 2 * (i + 0.5) / 15
            a = i * 2.39996 + rnd.random() * 0.7
            q = math.sqrt(1 - u * u)
            k = r * (0.82 + rnd.random() * 0.3)
            pts.append((x + math.cos(a) * q * k, max(y + u * k * squash, 0.0), z + math.sin(a) * q * k))
        self.hull(pts, color, grad=0.18)

    def cloth(self, x, y, z, w, h, color=BLUE, trim=GOLD, emblem=True, swallow=True):
        """A hanging banner facing +z: it falls in folds, with a golden hem, edge and emblem."""
        cut = w * 0.32 if swallow else 0.0
        cols, rows = 6, 5
        ph = self.rnd.uniform(0, 6)
        amp = min(0.016, w * 0.06)

        def at(u, v, d=0.0):
            wave = math.sin(u * 7.5 + ph) * amp * (0.25 + 0.75 * v) + amp
            return (x + u * w / 2 * (1 - 0.04 * v), y - h * v + cut * (1 - abs(u)) * v ** 3, z + wave + d)
        us = [-1 + 2 * i / cols for i in range(cols + 1)]
        pts = [at(u, v / rows) for v in range(rows + 1) for u in us]
        base = lin(color)
        fs, cs = [], []
        for v in range(rows):
            for i in range(cols):
                p = v * (cols + 1) + i
                fs.append([p, p + cols + 1, p + cols + 2, p + 1])
                cs.append(base * (1 + 0.16 * math.cos((us[i] + 1 / cols) * 7.5 + ph)))
        self.faces(pts, fs, cs)
        self.faces([(a, b, c - 0.004) for a, b, c in pts], [f[::-1] for f in fs], [c * 0.6 for c in cs])
        # Woven edge along the sides and the hem.
        gold = lin(trim)
        e = w * 0.075
        low = [(u, 1.0) for u in us]
        strip = [at(u, v, 0.003) for u, v in low] + [(at(u, v, 0.003)[0], at(u, v)[1] + e, at(u, v * (1 - e / h), 0.003)[2]) for u, v in low]
        self.faces(strip, [[i, i + 1, i + cols + 2, i + cols + 1] for i in range(cols)], [gold] * cols)
        for s in (-1, 1):
            side = [at(s, v / rows, 0.0035) for v in range(rows + 1)] + [at(s * (1 - 2 * e / w), v / rows, 0.0035) for v in range(rows + 1)]
            fs = [[v, v + 1, v + rows + 2, v + rows + 1] for v in range(rows)]
            self.faces(side, fs if s < 0 else [f[::-1] for f in fs], [gold] * rows)
        self.beam((x - w / 2 - 0.02, y + 0.004, z + amp), (x + w / 2 + 0.02, y + 0.004, z + amp), 0.022, trim, bevel=0.006, mat=GLOSS)
        if emblem:
            s = w * 0.2
            self.hull([(x + a, y - h * 0.42 + b, c) for a, b in ((0, s * 1.3), (s, 0), (0, -s * 1.3), (-s, 0)) for c in (z + amp, z + amp * 2 + 0.006)], trim, mat=GLOSS)

    def flag(self, x, y0, y1, z, w=0.24, h=0.15, color=BLUE):
        self.lathe([(0.014, y0), (0.011, y1)], WOOD_D, n=6) if not (x or z) else self._pole(x, y0, y1, z)
        self.ball(0.024, GOLD, x, y1 + 0.015, z, n=8)
        n = 5
        tmp = bmesh.new()
        rows = []
        for i in range(n + 1):
            f = i / n
            zz = z + math.sin(f * 5.0) * 0.028 * f
            hh = h * (1 - 0.25 * f)
            rows.append([tmp.verts.new((x + 0.012 + f * w, y1 - 0.02 - (h - hh) / 2 - a * hh, zz + b)) for a, b in ((0, 0.005), (1, 0.005), (1, -0.005), (0, -0.005))])
        for i in range(n):
            for k in range(4):
                tmp.faces.new([rows[i][k], rows[i][(k + 1) % 4], rows[i + 1][(k + 1) % 4], rows[i + 1][k]])
        tmp.faces.new(rows[0])
        tmp.faces.new(rows[-1])
        self._add(tmp, color, MATTE, 0, 0.1)

    def _pole(self, x, y0, y1, z):
        with self.at(x, 0, z):
            self.lathe([(0.014, y0), (0.011, y1)], WOOD_D, n=6)

    # -- common architecture
    def merlons(self, r0, r1, y, h, n, color, fill=0.56, cap=None, phase=0.0, grow=0.0):
        """Battlements: two rough courses and a coping slab each."""
        for i in range(n):
            a = phase + i * 360 / n
            half = 180 / n * fill
            j = lambda: self.rnd.uniform(-0.12, 0.12) * half
            m = a + j() * 2
            plain = color == BLUE
            tone = (lambda: color) if plain else (lambda: self.stone(color))
            self.sector(r0, r1, a - half, m, y, y + h * 0.46, tone(), steps=1, bevel=0.008, grow=grow)
            self.sector(r0, r1, m, a + half, y, y + h * 0.46, tone(), steps=1, bevel=0.008, grow=grow)
            self.sector(r0 + 0.004, r1 - 0.004, a - half + 0.5, a + half - 0.5, y + h * 0.46, y + h * 0.84, tone(), steps=2, bevel=0.008, grow=grow)
            self.sector(r0 - 0.01, r1 + grow + 0.01, a - half - 1, a + half + 1, y + h * 0.84, y + h + (0.008 if cap else 0), cap or tone(), steps=2, bevel=0.007, mat=GLOSS if cap else MATTE)

    def battlement(self, x0, x1, y, z0, z1, h, color, cap=None):
        """One straight merlon between x0 and x1."""
        m = (x0 + x1) / 2 + self.rnd.uniform(-0.15, 0.15) * (x1 - x0)
        tone = (lambda: color) if color == BLUE else (lambda: self.stone(color))
        self.box(x0, y, z0, m - 0.0015, y + h * 0.5, z1, tone(), bevel=0, top=0.97)
        self.box(m + 0.0015, y, z0, x1, y + h * 0.5, z1, tone(), bevel=0, top=0.97)
        self.box(x0 + 0.004, y + h * 0.5, z0 + 0.004, x1 - 0.004, y + h * 0.84, z1 - 0.004, tone(), bevel=0)
        self.box(x0 - 0.008, y + h * 0.84, z0 - 0.008, x1 + 0.008, y + h, z1 + 0.008, cap or tone(), bevel=0.007, mat=GLOSS if cap else MATTE)

    def paving(self, x0, z0, x1, z1, y, color=STONE, size=0.15):
        """Flagstones on a level floor."""
        with self.at(0, y, 0, pitch=-90):
            self.wall(x0, -z1, x1, -z0, 0, color, size=size, row=size * 0.8, out=0.005)

    def pier(self, x0, y0, z0, x1, y1, z1, color, row=0.085, size=0.13):
        """A square pillar of masonry (all four sides)."""
        self.box(x0 + 0.004, y0, z0 + 0.004, x1 - 0.004, y1, z1 - 0.004, mix(color, 0x3A3630, 0.3), bevel=0.003)
        cx, cz, w, d = (x0 + x1) / 2, (z0 + z1) / 2, (x1 - x0) / 2, (z1 - z0) / 2
        for i in range(4):
            a, z = (w, d) if i % 2 == 0 else (d, w)
            with self.at(cx, 0, cz, yaw=i * 90):
                self.wall(-a, y0, a, y1, z, color, size=size, row=row, out=0.012)

    def bricks(self, r, y0, y1, n=0, color=STONE, spread=0.07, taper=0.0, size=0.125):
        """Coursed masonry around a tapering round wall (`taper`: how much thinner it is at y1)."""
        rows = max(1, round((y1 - y0) / 0.072))
        rh = (y1 - y0) / rows
        rad = lambda y: r - taper * (y - y0) / max(y1 - y0, 1e-3)
        n = 20
        p = lambda a, rr, y: (math.cos(a) * rr, y, math.sin(a) * rr)
        ring = [p(i * TAU / n, rad(y) + 0.006, y) for y in (y0, y1) for i in range(n)]
        self.faces(ring, [[(i + 1) % n, i, n + i, n + (i + 1) % n] for i in range(n)], [lin(mix(color, 0x3A3630, 0.42))] * n)
        for k in range(rows):
            y = y0 + k * rh
            ra, rb = rad(y) + 0.003, rad(y + rh) + 0.003
            count = max(5, round(TAU * ra / size))
            cuts = [(i + self.rnd.uniform(-0.18, 0.18) + (0.5 if k % 2 else 0)) * TAU / count for i in range(count)]
            for i in range(count):
                a0, a1 = cuts[i], cuts[(i + 1) % count] + (TAU if i == count - 1 else 0)
                g = 0.004 / ra
                e = 0.012 / ra
                q = 0.017 * self.rnd.uniform(0.8, 1.3)
                outer = [p(a1 - g, ra, y + 0.004), p(a0 + g, ra, y + 0.004), p(a0 + g, rb, y + rh - 0.004), p(a1 - g, rb, y + rh - 0.004)]
                inner = [p(a1 - g - e, ra + q, y + 0.015), p(a0 + g + e, ra + q, y + 0.015), p(a0 + g + e, rb + q, y + rh - 0.015), p(a1 - g - e, rb + q, y + rh - 0.015)]
                self.pillow(outer, inner, self.stone(color))

    def tile(self, a0, a1, b0, b1, n, down, tone, lift=0.013):
        """One roof tile with a rounded lower edge: a = upper edge, b = lower edge, left to right seen from outside."""
        a0, a1, b0, b1, n = (Vector(v) for v in (a0, a1, b0, b1, n))
        n = n.normalized()
        d = Vector(down).normalized()
        w = (b1 - b0).length
        b0, b1 = b0 + n * lift, b1 + n * (lift + self.rnd.uniform(-0.002, 0.003))
        mid = (b0 + b1) / 2 + d * w * 0.16 + n * 0.006
        top = (a0 + a1) / 2 + n * 0.006
        t = n * 0.013
        c = lin(tone) * (0.84 + 0.3 * self.rnd.random())
        self.faces([a0, top, a1, b1, mid, b0, b1 - t, mid - t, b0 - t], [[1, 0, 5, 4], [2, 1, 4, 3], [4, 5, 8, 7], [3, 4, 7, 6]], [c, c * 0.92, c * 0.5, c * 0.5])

    def cone_roof(self, r, y, h, color, rows=5, n=20, finial=True):
        """Witch-hat roof laid with single slates; the eaves flare out a little."""
        curve = lambda f: r * (max(1 - f, 0) ** 1.18)
        n = max(n, 12)
        under = mix(color, 0x101830, 0.55)
        self.lathe([(r * 0.8, y - 0.012), (r * 0.985, y - 0.012)] + [(max(curve(i / rows) - 0.006, 0.0), y + h * i / rows) for i in range(1, rows + 1)], under, n=n, dense=9, grad=0)
        rows = rows + 2
        for k in range(rows):
            f0, f1 = k / rows, min((k + 1) / rows + 0.02, 1)
            lo, hi = curve(f0), curve(f1)
            count = max(6, round(n * (0.25 + 0.75 * lo / r)))
            for i in range(count):
                s = 0.5 if k % 2 else 0
                a0, a1 = (i + s) * TAU / count, (i + 1 + s) * TAU / count
                am, g = (a0 + a1) / 2, 0.02 / count * TAU
                p = lambda a, rr, yy: (math.cos(a) * rr, yy, math.sin(a) * rr)
                up = Vector((math.cos(am) * (hi - lo), h * (f1 - f0), math.sin(am) * (hi - lo)))
                side = Vector((-math.sin(am), 0, math.cos(am)))
                nrm = up.cross(side)
                if nrm.dot(Vector((math.cos(am), 0.2, math.sin(am)))) < 0:
                    nrm = -nrm
                tone = mix(color, self.rnd.choice((0xFFFFFF, 0x0A1A50, color, color)), self.rnd.uniform(0.04, 0.2))
                self.tile(p(a1 - g, hi, y + h * f1), p(a0 + g, hi, y + h * f1), p(a1 - g, lo, y + h * f0), p(a0 + g, lo, y + h * f0), nrm, -up, tone)
        if finial:
            self.lathe([(0.0, y + h - 0.07), (0.03, y + h - 0.06), (0.012, y + h + 0.03), (0.0, y + h + 0.09)], GOLD, n=8, mat=GLOSS)
            self.ball(0.03, GOLD, y=y + h + 0.01, n=8)

    def gable(self, w, d, y, h, color, over=0.06, thick=0.045, rows=4, gable_color=PLASTER, sag=0.018, cols=None):
        """Pitched roof with its ridge along z: single tiles over a sagging ridge, oak barge boards, filled gable ends."""
        rnd = self.rnd
        self.hull([(sx * w / 2, y, sz * d / 2) for sx in (-1, 1) for sz in (-1, 1)] + [(0, y + h - 0.01, sz * d / 2) for sz in (-1, 1)], gable_color)
        half, dd = w / 2 + over, d / 2 + over
        rows = max(5, round(math.hypot(half, h * half / (w / 2)) / 0.068))
        cols = cols or max(6, round(2 * dd / 0.072))

        def at(sx, f, g):
            yy = y + h * (1 - f * half / (w / 2)) + 0.02 + 0.05 * max(f - 0.65, 0) ** 2 / 0.12 * h - sag * math.sin(g * math.pi) * (1 - 0.6 * f)
            return Vector((sx * half * f, yy, -dd + 2 * dd * g))
        for sx in (-1, 1):
            # Boards below the tiles, closed towards the eaves.
            tmp = []
            for f in (0.0, 0.5, 1.0):
                for g in (0.0, 0.5, 1.0):
                    tmp += [at(sx, f, g) + Vector((0, -0.004, 0)), at(sx, f, g) + Vector((0, -0.028, 0))]
            i = lambda f, g, s: (f * 3 + g) * 2 + s
            fs = [[i(f, g, 0), i(f + 1, g, 0), i(f + 1, g + 1, 0), i(f, g + 1, 0)] for f in (0, 1) for g in (0, 1)]
            fs += [[i(f, g, 1), i(f, g + 1, 1), i(f + 1, g + 1, 1), i(f + 1, g, 1)] for f in (0, 1) for g in (0, 1)]
            fs += [[i(2, g, 0), i(2, g, 1), i(2, g + 1, 1), i(2, g + 1, 0)] for g in (0, 1)]
            flip = (at(sx, 1, 0) - at(sx, 0, 0)).cross(at(sx, 0, 1) - at(sx, 0, 0)).y < 0
            self.faces(tmp, [f[::-1] for f in fs] if flip else fs, [lin(WOOD_D) * 0.55] * len(fs))
            for r in range(rows):
                f0, f1 = r / rows, min((r + 1) / rows + 0.02, 1.02)
                down = at(sx, f1, 0.5) - at(sx, f0, 0.5)
                nrm = down.cross(Vector((0, 0, 1)))
                nrm = nrm if nrm.y > 0 else -nrm
                for c in range(-1, cols):
                    s = 0.5 if r % 2 else 0
                    g0, g1 = max((c + s) / cols, 0), min((c + 1 + s) / cols, 1)
                    if g1 - g0 < 0.2 / cols:
                        continue
                    g0, g1 = g0 + 0.03 / cols, g1 - 0.03 / cols
                    if sx > 0:
                        g0, g1 = g1, g0
                    fe = f1 + rnd.uniform(-0.01, 0.01)
                    tone = mix(color, rnd.choice((0xFFFFFF, 0x3A1A10, color, 0xD8A070, color)) if color not in (BLUE,) else rnd.choice((0xFFFFFF, 0x0A1A50, color)), rnd.uniform(0.04, 0.22))
                    if color not in (BLUE,) and rnd.random() < 0.14 * f0 + 0.03:
                        tone = mix(tone, 0x6E7F3A, rnd.uniform(0.25, 0.5))
                    self.tile(at(sx, f0, g0), at(sx, f0, g1), at(sx, fe, g0), at(sx, fe, g1), nrm, down, tone)
            for g, s in ((0.0, -1), (1.0, 1)):
                off = Vector((0, -0.014, s * 0.008))
                ps = [at(sx, f, g) + off for f in (0, 0.55, 1.0)]
                for a, b in zip(ps, ps[1:]):
                    self.beam(tuple(a), tuple(b + (b - a) * 0.03), 0.02, WOOD_D, h=0.042, bevel=0.005)
        # Ridge caps.
        for i in range(0, cols, 2):
            a, b = at(1, 0, i / cols), at(1, 0, min((i + 2.15) / cols, 1))
            self.hull([(sx * x * s, p.y + yy * s, p.z) for p, s in ((a, 1.0), (b, 1.12)) for sx in (-1, 1) for x, yy in ((0.036, -0.014), (0.026, 0.018), (0.0, 0.028))], mix(color, 0x201010, rnd.uniform(0.05, 0.25)))

    def door(self, w, h, z, y=0.0, color=WOOD, frame=STONE_D, x=0.0):
        """Arched plank door facing +z, with iron straps, in a surround of single stones."""
        r = w / 2
        top = lambda a: y + h - r + math.sqrt(max(r * r - a * a, 0))
        rnd = self.rnd
        n = 5
        self.faces([(x - r, y, z + 0.004), (x + r, y, z + 0.004)] + [(x + math.cos(i * math.pi / 8) * r, y + h - r + math.sin(i * math.pi / 8) * r, z + 0.004) for i in range(9)], [list(range(11))], [0x24160E])
        for i in range(n):
            a0, a1 = -r + w * i / n + 0.002, -r + w * (i + 1) / n - 0.002
            m = (a0 + a1) / 2
            self.faces([(x + a0, y, z + 0.014), (x + a1, y, z + 0.014), (x + a1, top(a1), z + 0.014), (x + m, top(m), z + 0.014), (x + a0, top(a0), z + 0.014)], [[0, 1, 2, 3, 4]], [lin(color) * rnd.uniform(0.72, 1.12)])
        for q in (0.2, 0.6):
            self.box(x - r + 0.004, y + h * q - 0.009, z + 0.012, x + r * 0.72, y + h * q + 0.009, z + 0.023, DARK, bevel=0.003)
        self.ball(0.012, GOLD, x + r * 0.62, y + h * 0.42, z + 0.026, n=6)
        # Surround.
        t = max(0.032, w * 0.16)
        posts = max(2, round((h - r) / 0.07))
        for s in (-1, 1):
            for i in range(posts):
                y0, y1 = y + (h - r) * i / posts, y + (h - r) * (i + 1) / posts
                e = t * (1.35 if i % 2 else 1.0)
                a0, a1 = sorted((x + s * r, x + s * (r + e)))
                self.box(a0, y0 + 0.002, z - 0.01, a1, y1 - 0.002, z + 0.026 * rnd.uniform(0.85, 1.15), self.stone(frame), bevel=0.007)
        k = 7
        for i in range(k):
            a0, a1 = math.pi * (i + 0.04) / k, math.pi * (i + 0.96) / k
            e = t * (1.35 if i == k // 2 else 1.1)
            self.hull([(x + math.cos(a) * q, y + h - r + math.sin(a) * q, zz) for a in (a0, a1) for q in (r, r + e) for zz in (z - 0.01, z + 0.028)], self.stone(frame))

    def window(self, x, y, z, w=0.07, h=0.09, lit=True, frame=WOOD_D):
        """Leaded window in a proud frame with a sill."""
        b = 0.016
        self.box(x - w / 2, y, z - 0.006, x + w / 2, y + h, z + 0.006, 0xFFCF7A if lit else DARK, bevel=0.002, mat=GLOW if lit else MATTE)
        for s in (-1, 1):
            a0, a1 = sorted((x + s * w / 2, x + s * (w / 2 + b)))
            self.box(a0, y - 0.01, z - 0.008, a1, y + h + 0.01, z + 0.02, frame, bevel=0.004)
        self.box(x - w / 2 - b - 0.006, y + h, z - 0.008, x + w / 2 + b + 0.006, y + h + b * 1.2, z + 0.024, frame, bevel=0.004)
        self.box(x - w / 2 - b - 0.008, y - b * 1.1, z - 0.008, x + w / 2 + b + 0.008, y, z + 0.032, frame, bevel=0.004)
        c = lin(0x33261C)
        q = z + 0.0085
        for i in (1, 2) if w > 0.06 else (1,):
            a = x - w / 2 + w * i / (3 if w > 0.06 else 2)
            self.faces([(a - 0.003, y, q), (a + 0.003, y, q), (a + 0.003, y + h, q), (a - 0.003, y + h, q)], [[0, 1, 2, 3]], [c])
        for i in (1, 2):
            a = y + h * i / 3
            self.faces([(x - w / 2, a - 0.003, q), (x + w / 2, a - 0.003, q), (x + w / 2, a + 0.003, q), (x - w / 2, a + 0.003, q)], [[0, 1, 2, 3]], [c])

    def shutters(self, x, y, z, w, h, color=BLUE):
        for s in (-1, 1):
            for i in range(2):
                a0, a1 = sorted((x + s * (w / 2 + 0.018 + i * 0.024), x + s * (w / 2 + 0.040 + i * 0.024)))
                self.box(a0, y, z, a1, y + h, z + 0.014, color, bevel=0.003, jitter=0.1)
            a0, a1 = sorted((x + s * (w / 2 + 0.018), x + s * (w / 2 + 0.064)))
            for q in (0.2, 0.8):
                self.box(a0, y + h * q - 0.005, z + 0.01, a1, y + h * q + 0.005, z + 0.018, DARK, bevel=0.002)

    def leaves(self, at, spread, count, size=0.022, tones=(0x5B8A34, 0x4A7A2C, 0x6FA040, 0x3E6A28), n=(0, 0, 1)):
        """Small folded leaves scattered around a point, mostly facing `n`."""
        rnd = self.rnd
        n = Vector(n).normalized()
        for _ in range(count):
            p = Vector([a + rnd.gauss(0, s) for a, s in zip(at, spread)])
            d = Vector((rnd.uniform(-1, 1), rnd.uniform(-1, 0.6), rnd.uniform(-1, 1)))
            d = (d - n * d.dot(n) * 0.75).normalized()
            s = d.cross(n + Vector((rnd.uniform(-0.5, 0.5), rnd.uniform(0, 0.7), rnd.uniform(-0.5, 0.5)))).normalized()
            up = s.cross(d)
            z = size * rnd.uniform(0.7, 1.3)
            c = lin(rnd.choice(tones)) * rnd.uniform(0.8, 1.2)
            self.faces([p - d * z, p - s * z * 0.62 + up * z * 0.25, p + d * z, p + s * z * 0.62 + up * z * 0.25], [[0, 3, 2], [0, 2, 1]], [c * 1.1, c * 0.88])

    def ivy(self, x, y0, y1, z, width=0.06, drift=0.08):
        """Ivy climbing a wall that faces +z."""
        steps = max(3, round((y1 - y0) / 0.045))
        for i in range(steps):
            t = i / (steps - 1)
            self.leaves((x + drift * t + 0.02 * math.sin(t * 8), y0 + (y1 - y0) * t, z + 0.012), (width * (1 - 0.6 * t), 0.018, 0.004), 7, 0.021)

    def flowers(self, x, y, z, w):
        """A flower box facing +z."""
        self.box(x - w / 2, y - 0.032, z, x + w / 2, y, z + 0.036, WOOD_D, bevel=0.006)
        self.leaves((x, y + 0.006, z + 0.022), (w * 0.3, 0.006, 0.008), 14, 0.016, n=(0, 1, 0.6))
        self.leaves((x, y + 0.018, z + 0.026), (w * 0.3, 0.006, 0.008), 9, 0.013, (0xE2483C, 0xF2B632, 0xF4EEE2, 0xD8568A), n=(0, 1, 0.6))

    def tufts(self, half_w, half_d, count=14):
        """Grass and weeds at the foot of a rectangular building."""
        for i in range(count):
            t = self.rnd.uniform(-1, 1)
            side = i % 4
            x, z = ((t * half_w, half_d), (t * half_w, -half_d), (half_w, t * half_d), (-half_w, t * half_d))[side]
            self.leaves((x, 0.012, z), (0.018, 0.004, 0.018), 4, 0.024, (0x6C9438, 0x587F2E, 0x83A848), n=(0, 1, 0))

    # -- finishing
    def finish(self, name, ao=0.75, reach=0.5, ground=True):
        """Bakes occlusion into the colors and creates the object (materials: Paint, Shine, Glow, Frost)."""
        bm = self.bm
        bm.normal_update()
        verts = [v.co.copy() for v in bm.verts]
        bm.verts.index_update()
        polys = [[v.index for v in f.verts] for f in bm.faces]
        if ground:
            n = len(verts)
            verts += [Vector((-3, 0, -3)), Vector((3, 0, -3)), Vector((3, 0, 3)), Vector((-3, 0, 3))]
            polys.append([n, n + 1, n + 2, n + 3])
        tree = BVHTree.FromPolygons(verts, polys)
        rnd = random.Random(5)
        dirs = []
        for i in range(36):
            u = (i + 0.5) / 36
            a = i * 2.39996
            r = math.sqrt(u)
            dirs.append((math.cos(a) * r, math.sin(a) * r, math.sqrt(1 - u)))
        cache = {}
        grime = lambda p: math.sin(p.x * 23 + 4 * math.sin(p.z * 9 + p.y * 7)) * math.sin(p.y * 19 + 3 * math.sin(p.x * 11)) * math.sin(p.z * 21 + 1.3)
        for f in bm.faces:
            if f.material_index >= GLOW:
                continue
            if f.material_index == MATTE and ground:
                # Uneven tone and damp feet: nothing on a building is one flat colour.
                for lp in f.loops:
                    p = lp.vert.co
                    g = 1 + 0.10 * grime(p) - 0.16 * max(0.0, 1 - p.y / 0.14)
                    q = lp[self.col]
                    lp[self.col] = (min(q[0] * g, 1), min(q[1] * g, 1), min(q[2] * g, 1), 1.0)
            nrm = f.normal
            t = (Vector((1, 0, 0)) if abs(nrm.x) < 0.8 else Vector((0, 1, 0))).cross(nrm).normalized()
            b = nrm.cross(t)
            mid = f.calc_center_median()
            shade = []
            for lp in f.loops:
                p = lp.vert.co
                key = (round(p.x, 3), round(p.y, 3), round(p.z, 3), round(nrm.x, 1), round(nrm.y, 1), round(nrm.z, 1))
                k = cache.get(key)
                if k is None:
                    o = p + (mid - p) * 0.06 + nrm * 0.004
                    hit, inside = 0.0, 0
                    for dx, dy, dz in dirs:
                        d = t * dx + b * dy + nrm * dz
                        h = tree.ray_cast(o, d, reach)
                        if h[0] is not None:
                            hit += 1.0 - 0.6 * h[3] / reach
                            inside += h[1].dot(d) > 0
                    # A corner buried in another part says nothing about the visible face.
                    k = -1.0 if inside > len(dirs) * 0.3 else 1.0 - ao * min(hit / len(dirs), 1.0)
                    cache[key] = k
                shade.append(k)
            seen = [s for s in shade if s >= 0]
            fill = (sum(seen) / len(seen)) * 0.85 if seen else 0.7
            for lp, k in zip(f.loops, shade):
                k = k if k >= 0 else fill
                c = lp[self.col]
                # Shaded creases turn slightly cooler instead of just darker.
                lp[self.col] = (c[0] * k ** 1.15, c[1] * k, c[2] * k ** 0.85, 1.0)
        for v in bm.verts:
            v.co = Vector((v.co.x, -v.co.z, v.co.y))
        used = sorted({f.material_index for f in bm.faces})
        if used[-1] >= LIGHT:
            for f in bm.faces:
                if f.material_index >= LIGHT:
                    for lp in f.loops:
                        lp[self.col] = (*lp[self.col][:3], 0.0 if f.material_index == LIGHT else 0.5)
            used = [LIGHT]
        for f in bm.faces:
            f.material_index = used.index(f.material_index) if len(used) > 1 else 0
        owner = [v[self.bone_layer] for v in bm.verts]
        bm.verts.layers.int.remove(self.bone_layer)
        me = bpy.data.meshes.new(name)
        bm.to_mesh(me)
        bm.free()
        for u in used:
            me.materials.append(material(u))
        me.color_attributes.active_color_index = 0
        me.color_attributes.render_color_index = 0
        me.set_sharp_from_angle(angle=math.radians(38))
        obj = bpy.data.objects.new(name, me)
        bpy.context.scene.collection.objects.link(obj)
        for i, bone in enumerate(self.bones):
            obj.vertex_groups.new(name=bone).add([v for v, o in enumerate(owner) if o == i], 1.0, 'REPLACE')
        return obj


def sector_ring(self, r0, r1, y0, y1, color, n=24, mat=MATTE):
    """Closed ring wall."""
    tmp = bmesh.new()
    b = 0.01
    sec = [(r0, y0), (r1, y0), (r1, y1 - b), (r1 - b, y1), (r0 + b, y1), (r0, y1 - b)]
    rows = [[tmp.verts.new((math.cos(i * TAU / n) * r, y, math.sin(i * TAU / n) * r)) for r, y in sec] for i in range(n)]
    for i in range(n):
        a, d = rows[i], rows[(i + 1) % n]
        for j in range(len(sec)):
            tmp.faces.new([a[j], a[(j + 1) % len(sec)], d[(j + 1) % len(sec)], d[j]])
    self._add(tmp, color, mat, 0.02, 0.1)


Kit.sector_ring = sector_ring


def plinth(k, r=0.45, accent=True):
    """Round stone foot shared by the whole defence line: alternating blue and stone kerb blocks."""
    k.lathe([(r - 0.02, 0), (r - 0.02, 0.05), (r - 0.06, 0.065)], STONE_D, n=24)
    for i in range(8):
        a = i * 45
        k.sector(r - 0.12, r, a - 20.5, a + 20.5, 0, 0.1, BLUE if accent and i % 2 else STONE, steps=4, bevel=0.018)


def material(kind):
    name = ("Paint", "Shine", "Glow", "Frost", "Neon")[kind]
    mat = bpy.data.materials.get(name)
    if mat:
        return mat
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    mat.use_backface_culling = True
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    bsdf = nodes.get("Principled BSDF")
    attr = nodes.new("ShaderNodeVertexColor")
    attr.layer_name = "Color"
    links.new(attr.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Metallic"].default_value = 0.0
    bsdf.inputs["Roughness"].default_value = (0.78, 0.32, 0.5, 0.2, 0.34)[kind]
    if kind == LIGHT:
        # Only for pictures: the game has its own shader.
        flip = nodes.new("ShaderNodeMath")
        flip.operation = 'SUBTRACT'
        flip.inputs[0].default_value = 1.0
        links.new(attr.outputs["Alpha"], flip.inputs[1])
        links.new(attr.outputs["Color"], bsdf.inputs["Emission Color"])
        links.new(flip.outputs[0], bsdf.inputs["Emission Strength"])
    elif kind >= GLOW:
        bsdf.inputs["Emission Color"].default_value = (0.5, 0.2, 0.03, 1) if kind == GLOW else (0.04, 0.2, 0.36, 1)
        bsdf.inputs["Emission Strength"].default_value = 1.0
    return mat
