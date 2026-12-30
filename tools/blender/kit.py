"""A small modelling kit for original, chunky, toy-like architecture (used by stronghold.py).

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

BLUE, BLUE_D, BLUE_L = 0x2F74DC, 0x1D4FA6, 0x5CA0F6
STONE, STONE_D, STONE_L = 0xB9C0CA, 0x858E9D, 0xD2D7DE
SAND, SAND_D, SAND_L = 0xD8C49C, 0xB09A74, 0xE6D8B8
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

    def hull(self, pts, color, mat=MATTE, jitter=0.03, grad=0.1, tint=None):
        tmp = bmesh.new()
        for p in pts:
            tmp.verts.new(p)
        r = bmesh.ops.convex_hull(tmp, input=list(tmp.verts))
        loose = [g for g in r["geom_interior"] + r["geom_unused"] if isinstance(g, bmesh.types.BMVert) and g.is_valid]
        if loose:
            bmesh.ops.delete(tmp, geom=loose, context='VERTS')
        bmesh.ops.dissolve_limit(tmp, angle_limit=0.02, verts=list(tmp.verts), edges=list(tmp.edges))
        self._add(tmp, color, mat, jitter, grad, tint)

    def box(self, x0, y0, z0, x1, y1, z1, color, bevel=0.012, mat=MATTE, top=1.0, **kw):
        """Chamfered box; `top` scales the upper face (tapering)."""
        cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
        b = min(bevel, (x1 - x0) * 0.45, (y1 - y0) * 0.45, (z1 - z0) * 0.45)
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
        """A hanging banner facing +z with a golden hem and emblem."""
        d = 0.012
        cut = w * 0.32 if swallow else 0.0
        for sx in (-1, 1):
            self.hull([(x + sx * a, b, c) for a, b in ((0, y), (w / 2, y), (w / 2, y - h), (0, y - h + cut)) for c in (z, z + d)], color, jitter=0)
        self.box(x - w / 2 - 0.012, y - 0.012, z - 0.004, x + w / 2 + 0.012, y + 0.016, z + d + 0.008, trim, bevel=0.005, mat=GLOSS)
        if emblem:
            s = w * 0.2
            self.hull([(x + a, y - h * 0.42 + b, c) for a, b in ((0, s * 1.3), (s, 0), (0, -s * 1.3), (-s, 0)) for c in (z + d, z + d + 0.006)], trim, mat=GLOSS)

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
        for i in range(n):
            a = phase + i * 360 / n
            half = 180 / n * fill
            self.sector(r0, r1, a - half, a + half, y, y + h, color, steps=2, bevel=0.012, grow=grow)
            if cap:
                self.sector(r0 - 0.008, r1 + grow + 0.008, a - half - 0.8, a + half + 0.8, y + h - 0.004, y + h + 0.018, cap, steps=2, mat=GLOSS)

    def bricks(self, r, y0, y1, n, color=STONE, spread=0.07, taper=0.0):
        """A few raised stones scattered over a round wall."""
        for _ in range(n):
            a = self.rnd.uniform(0, 360)
            y = self.rnd.uniform(y0, y1 - 0.05)
            rr = r - taper * (y - y0) / max(y1 - y0, 1e-3)
            w = self.rnd.uniform(7, 12)
            self.sector(rr - 0.02, rr + 0.012, a - w, a + w, y, y + 0.052, mix(color, STONE_L if self.rnd.random() < 0.5 else STONE_D, 0.45), steps=2, bevel=0.006)

    def cone_roof(self, r, y, h, color, rows=5, n=20, finial=True):
        """Shingled witch-hat roof: overlapping rows with a slight flare at the eaves."""
        prof, cols = [(r * 0.8, y - 0.012), (r, y - 0.012)], [mix(color, 0x101830, 0.5)]
        for i in range(rows):
            f0, f1 = i / rows, (i + 1) / rows
            curve = lambda f: r * ((1 - f) ** 1.18)
            prof += [(curve(f0), y + h * f0 + 0.012), (max(curve(f1) - 0.004, 0.0) if i < rows - 1 else 0.0, y + h * f1)]
            cols += [mix(color, 0xFFFFFF, 0.12), color if i % 2 else mix(color, 0x0A1A50, 0.12)]
        self.lathe(prof, color, n=n, colors=cols, dense=9, grad=0.12)
        if finial:
            self.lathe([(0.0, y + h - 0.05), (0.022, y + h - 0.04), (0.012, y + h + 0.03), (0.0, y + h + 0.09)], GOLD, n=8, mat=GLOSS)
            self.ball(0.03, GOLD, y=y + h + 0.01, n=8)

    def gable(self, w, d, y, h, color, over=0.06, thick=0.045, rows=4, gable_color=PLASTER):
        """Pitched roof with its ridge along z: layered rows of tiles over filled gable ends."""
        self.hull([(sx * w / 2, y, sz * d / 2) for sx in (-1, 1) for sz in (-1, 1)] + [(0, y + h, sz * d / 2) for sz in (-1, 1)], gable_color)
        slope = Vector((w / 2 + over, h * (w / 2 + over) / (w / 2)))
        nrm = Vector((slope.y, slope.x)).normalized() * thick
        dd = d / 2 + over
        for sx in (-1, 1):
            for i in range(rows):
                f0, f1 = i / rows, (i + 1) / rows + (0.05 if i < rows - 1 else 0.0)
                pts = []
                for f, lift in ((f0, 0.25), (f1, 1.0)):
                    px, py = slope.x * f, y + h - slope.y * f
                    for t in (0.0, 1.0):
                        k = 0.3 * t + lift * t * 0.7
                        for sz in (-1, 1):
                            pts.append((sx * (px + nrm.x * k), py + nrm.y * k, sz * dd))
                self.hull(pts, color if i % 2 else mix(color, 0xFFFFFF, 0.08), jitter=0.04)
        self.box(-0.03, y + h - 0.005, -dd - 0.012, 0.03, y + h + 0.05, dd + 0.012, mix(color, 0x201010, 0.25), bevel=0.012)

    def door(self, w, h, z, y=0.0, color=WOOD, frame=STONE_D, x=0.0):
        """Arched door facing +z."""
        def arch(hw, top, z0, z1):
            pts = [(x - hw, y), (x + hw, y)] + [(x + math.cos(a * math.pi / 6) * hw, y + top - hw + math.sin(a * math.pi / 6) * hw) for a in range(7)]
            return [(px, py, pz) for px, py in pts for pz in (z0, z1)]
        self.hull(arch(w / 2 + 0.03, h + 0.03, z - 0.02, z + 0.016), frame)
        self.hull(arch(w / 2, h, z - 0.01, z + 0.026), color)
        for dx in (-w / 6, w / 6):
            self.box(x + dx - 0.004, y, z + 0.02, x + dx + 0.004, y + h * 0.82, z + 0.03, WOOD_D, bevel=0.001)
        self.ball(0.012, GOLD, x + w * 0.3, y + h * 0.42, z + 0.03, n=6)

    def window(self, x, y, z, w=0.07, h=0.09, lit=True, frame=WOOD_D):
        self.box(x - w / 2 - 0.014, y - 0.014, z - 0.01, x + w / 2 + 0.014, y + h + 0.014, z + 0.012, frame, bevel=0.004)
        self.box(x - w / 2, y, z, x + w / 2, y + h, z + 0.018, 0xFFD98A if lit else DARK, bevel=0.003, mat=GLOW if lit else MATTE)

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
        for f in bm.faces:
            if f.material_index >= GLOW:
                continue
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
        for f in bm.faces:
            f.material_index = used.index(f.material_index)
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
    name = ("Paint", "Shine", "Glow", "Frost")[kind]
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
    bsdf.inputs["Roughness"].default_value = (0.78, 0.32, 0.5, 0.2)[kind]
    if kind >= GLOW:
        bsdf.inputs["Emission Color"].default_value = (0.5, 0.2, 0.03, 1) if kind == GLOW else (0.04, 0.2, 0.36, 1)
        bsdf.inputs["Emission Strength"].default_value = 1.0
    return mat
