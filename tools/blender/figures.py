"""Original big-headed figures (defenders in blue and gold, goblin raiders) modelled with kit.py and skinned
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
import ages  # noqa: E402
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
GREEN, GREEN_D, GREEN_L = 0x7CAE42, 0x527F30, 0x9CC856
RED, RED_D = 0xC8402E, 0x8E2A22
LEATHER, LEATHER_D = 0x8A5A34, 0x5E3C24
STEEL = 0xC6D0DC
BONE_W = 0xF2EAD2


def squash(k, x=0.0, y=0.0, z=0.0, sx=1.0, sy=1.0, sz=1.0):
    """Like k.at, but with a different scale along each axis (oval bodies, eyes, feet)."""
    class Scope:
        def __enter__(self):
            k.m.append(k.m[-1] @ T(x, y, z) @ Matrix.Diagonal((sx, sy, sz, 1)))

        def __exit__(self, *_):
            k.m.pop()
    return Scope()


def legs(k, boots, trousers, thick=1.0, bare=False):
    """Tapered legs in soft boots with a turned-down cuff; `bare` shows goblin feet with toes."""
    for sx, bone in ((1, "leg-left"), (-1, "leg-right")):
        k.bone = bone
        x = sx * 0.08
        w = 0.06 * thick
        with squash(k, x, 0, 0.005, sz=1.12):
            k.lathe([(w * 0.8, 0.07), (w * 0.98, 0.14), (w * 1.02, 0.22)], trousers, n=10, dense=9)
            if not bare:
                k.lathe([(w * 0.9, 0.02), (w * 0.86, 0.085), (w * 1.02, 0.105), (w * 1.06, 0.13), (w * 0.9, 0.135)], boots, n=10, dense=9, colors=[boots, mix(boots, 0xFFFFFF, 0.12), mix(boots, 0xFFFFFF, 0.2), mix(boots, 0xFFFFFF, 0.1)])
        # Foot: heel, instep and a rounded toe.
        skin = trousers if bare else boots
        k.hull([(x + a * w, y, z) for a, y, z in ((-0.8, 0, -0.06), (0.8, 0, -0.06), (-0.75, 0.06, -0.065), (0.75, 0.06, -0.065), (-1.0, 0, 0.03), (1.0, 0, 0.03), (-0.8, 0.075, 0.02), (0.8, 0.075, 0.02),
                                                 (-0.9, 0, 0.1), (0.9, 0, 0.1), (-0.7, 0.045, 0.095), (0.7, 0.045, 0.095), (-0.4, 0, 0.135), (0.4, 0, 0.135), (-0.35, 0.03, 0.13), (0.35, 0.03, 0.13))], skin)
        if bare:
            for a in (-0.6, 0.0, 0.6):
                k.ball(0.021 * thick, skin, x + a * w, 0.019, 0.128 - abs(a) * 0.012, mat=MATTE, n=6)


def torso(k, color, belt=LEATHER_D, buckle=GOLD, wide=1.0, skirt=None, ragged=False):
    """Oval body with chest and waist, a belt and a pleated skirt."""
    k.bone = "torso"
    a = 0.135 * wide
    with squash(k, 0, 0, 0.004, sz=0.76):
        k.lathe([(a * 0.86, 0.165), (a * 0.95, 0.2), (a * 0.96, 0.25), (a * 1.0, 0.295), (a * 0.9, 0.335), (a * 0.5, 0.366), (0.0, 0.37)], color, n=14, dense=9)
        k.lathe([(a * 1.0, 0.186), (a * 1.06, 0.192), (a * 1.06, 0.22), (a * 1.0, 0.226)], belt, n=14, dense=9)
    k.box(-0.03, 0.182, a * 0.79, 0.03, 0.228, a * 0.79 + 0.026, buckle, bevel=0.008, mat=GLOSS)
    if skirt:
        n = 18
        rows = []
        for r, y in ((a * 0.98, 0.196), (a * 1.13, 0.145), (a * 1.26, 0.092)):
            f = (0.196 - y) / 0.104
            rows.append([(math.cos(i * TAU / n) * r * (1 + (0.07 if i % 2 else -0.05) * f), y + (k.rnd.uniform(-0.02, 0.025) * (f > 0.9) if ragged else 0), math.sin(i * TAU / n) * r * 0.8 * (1 + (0.07 if i % 2 else -0.05) * f) + 0.004) for i in range(n)])
        pts = sum(rows, [])
        fs = [[q * n + i, q * n + (i + 1) % n, (q + 1) * n + (i + 1) % n, (q + 1) * n + i] for q in range(2) for i in range(n)]
        cs = [lin(skirt) * ((1.06 if i % 2 else 0.8) * (1 - 0.08 * q)) for q in range(2) for i in range(n)]
        k.faces(pts, fs, cs)
        k.faces(pts, [f[::-1] for f in fs], [c * 0.5 for c in cs])


def arms(k, sleeve, hand, cuff=None, thick=1.0):
    """Tapered arms with closed fists: thumb and finger joints."""
    for sx, bone in ((1, "arm-left"), (-1, "arm-right")):
        k.bone = bone
        t = 0.05 * thick
        with k.at(0, 0.29, 0.005, roll=-90 * sx):
            k.lathe([(t * 0.9, 0.085), (t * 1.12, 0.12), (t * 1.0, 0.18), (t * 0.86, 0.245)], sleeve, n=10, dense=9)
            k.lathe([(t * 0.8, 0.225), (t * 0.98, 0.235), (t * 0.9, 0.295), (t * 0.7, 0.3)], cuff or hand, n=10, dense=9)
        x = sx * 0.34
        with squash(k, x, 0.29, 0.004, 1.0, 0.95, 0.98):
            k.ball(t * 1.08, hand, 0, 0, 0, mat=MATTE, n=10)
        # Fingers curl around the front, the thumb over them.
        for i in range(4):
            fx = x + sx * (i - 1.3) * t * 0.5
            k.ball(t * 0.34, mix(hand, 0x000000, 0.06), fx, 0.29 - t * 0.25, t * 0.92, mat=MATTE, n=6)
        k.beam((x - sx * t * 0.9, 0.29 + t * 0.5, t * 0.3), (x + sx * t * 0.1, 0.29 + t * 0.72, t * 0.85), t * 0.5, hand, bevel=0.006)


def pads(k, color, trim=None, r=0.085, spike=None):
    """Layered shoulder guards."""
    for sx, bone in ((1, "arm-left"), (-1, "arm-right")):
        k.bone = bone
        with k.at(sx * 0.155, 0.315, 0.0, roll=-sx * 22):
            k.lathe([(r * 0.99, -0.045), (r * 0.9, -0.01)], mix(color, 0x20242C, 0.25), n=12, mat=GLOSS)
            k.lathe([(r, -0.02), (r * 0.96, 0.02), (r * 0.72, 0.05), (r * 0.35, 0.066), (0.0, 0.07)], color, n=12, mat=GLOSS, dense=9)
            if trim:
                k.lathe([(r + 0.004, -0.03), (r + 0.009, -0.018), (r + 0.004, -0.006)], trim, n=12, mat=GLOSS, dense=9)
            if spike:
                k.lathe([(0.026, 0.05), (0.018, 0.1), (0.0, 0.14)], spike, n=7, dense=9)


def sculpt(k, r, y, color, jaw=0.8, brow=0.0, tint=None):
    """Head shape: rounded skull, narrower jaw, eye hollows and cheeks; returns the surface function."""
    n, m = 18, 11

    def at(la, lo):
        cx, cy, cz = math.cos(la) * math.sin(lo), math.sin(la), math.cos(la) * math.cos(lo)
        q = r * (1.0 if cy > 0 else 1.0)
        low = max(-cy, 0)
        w = 1 - (1 - jaw) * low ** 1.3
        front = max(cz, 0)
        px, py, pz = cx * q * w, cy * q * 0.96, cz * q * (1 - 0.06 * low)
        # Chin forward, hollows for the eyes, a ridge above them.
        pz += r * 0.07 * front * math.exp(-((cy + 0.72) / 0.22) ** 2) * math.exp(-(cx / 0.35) ** 2)
        eye = math.exp(-((abs(cx) - 0.4) / 0.2) ** 2 - ((cy - 0.07) / 0.17) ** 2) * front
        pz -= r * 0.07 * eye
        pz += r * (0.04 + brow) * front * math.exp(-((cy - 0.34) / 0.1) ** 2) * math.exp(-(cx / 0.7) ** 4)
        pz += r * 0.05 * front * math.exp(-((abs(cx) - 0.5) / 0.2) ** 2 - ((cy + 0.25) / 0.18) ** 2)
        return Vector((px, y + py, pz))
    rows = [[at(math.pi * (i / m - 0.5), TAU * j / n) for j in range(n)] for i in range(1, m)]
    pts = sum(rows, []) + [at(-math.pi / 2, 0), at(math.pi / 2, 0)]
    fs, cs = [], []
    base = lin(color)
    for i in range(m - 2):
        for j in range(n):
            f = [i * n + j, i * n + (j + 1) % n, (i + 1) * n + (j + 1) % n, (i + 1) * n + j]
            fs.append(f)
            c = sum((pts[q] for q in f), Vector()) / 4
            cs.append(tint(c, base) if tint else base)
    for j in range(n):
        fs.append([len(pts) - 2, (j + 1) % n, j])
        cs.append(base * 0.8)
        fs.append([len(pts) - 1, (m - 2) * n + j, (m - 2) * n + (j + 1) % n])
        cs.append(base)
    k.faces(pts, fs, cs)
    return at


def eye(k, x, y, z, w, h, iris, white=0xFBF7F0, slit=False, yaw=0.0, look=0.0):
    """Oval eye: white, iris, pupil and a highlight."""
    with k.at(x, y, z, yaw=yaw):
        k.m.append(k.m[-1] @ Matrix.Diagonal((w, h, w * 0.5, 1)) @ R('X', 90))
        k.lathe([(1.0, -0.3), (0.98, 0.1), (0.62, 0.62), (0.34, 0.8), (0.3, 0.84), (0.0, 0.88)] if not slit else [(1.0, -0.3), (0.98, 0.1), (0.74, 0.5), (0.26, 0.82), (0.22, 0.86), (0.0, 0.9)], white, n=12, mat=GLOSS, dense=9,
                colors=[white, white, iris, mix(iris, 0x000000, 0.5), 0x120C10], grad=0, jitter=0)
        k.m.pop()
        k.ball(w * 0.17, 0xFFFFFF, -w * 0.24, h * 0.3, w * 0.42, n=6)


def head(k, skin, eyes=0x4A7AA8, brow=None, ears=None, size=1.0, tusks=False, nose=True, beard=None, mood=0.5):
    """Big expressive head around y = 0.52. `mood`: how far the brows are drawn together (0..1)."""
    k.bone = "head"
    r = 0.19 * size
    y = 0.345 + r * 0.93
    goblin = bool(ears)
    if not nose and not tusks:
        # A face in the shadow of a closed helmet: only the eyes show.
        k.lathe([(0.0, y - r * 0.95), (r * 0.62, y - r * 0.88), (r * 0.94, y - r * 0.45), (r, y + r * 0.05), (r * 0.9, y + r * 0.5), (r * 0.55, y + r * 0.85), (0.0, y + r * 0.97)], skin, n=14, dense=9)
        for sx in (-1, 1):
            k.hull([(sx * r * a, y + r * b, r * 0.9 + c) for a, b in ((0.16, 0.0), (0.62, 0.14), (0.6, 0.02), (0.2, -0.08)) for c in (-0.03, 0.006 - a * 0.03)], eyes, mat=GLOSS)
        return y, r
    flush = mix(skin, 0xE06A50 if not goblin else 0xB8A040, 0.34)
    dark = mix(skin, 0x3A2018 if not goblin else 0x1E3010, 0.3)

    def tint(c, base):
        x, h = abs(c.x) / r, (c.y - y) / r
        if c.z < 0:
            return base * (0.92 if h > -0.4 else 0.8)
        if abs(x - 0.52) < 0.17 and -0.42 < h < -0.12:
            return lin(flush)
        if abs(x - 0.38) < 0.2 and -0.06 < h < 0.24:
            return lin(dark)
        return base
    at = sculpt(k, r, y, skin, jaw=0.68 if goblin else 0.82, brow=0.05 if goblin else 0.02, tint=tint)
    zf = r * 0.9
    for sx in (-1, 1):
        x = sx * r * 0.39
        ew, eh = (r * 0.23, r * 0.2) if goblin else (r * 0.19, r * 0.22)
        eye(k, x, y + r * 0.08, zf - r * 0.03, ew, eh, eyes, 0xFFF3B0 if goblin else 0xFBF7F0, slit=goblin, yaw=sx * 16)
        # Upper lid and brow carry the expression.
        drop = mood * r * 0.13
        lid = mix(skin, 0x000000, 0.14)
        k.hull([(sx * r * a, y + r * b - c * drop, zf + r * d) for a, b, c, d in ((0.14, 0.27, 1.0, 0.0), (0.14, 0.2, 1.0, 0.13), (0.66, 0.34, 0.0, -0.22), (0.66, 0.26, 0.0, -0.1), (0.4, 0.36, 0.3, -0.06), (0.4, 0.26, 0.3, 0.1), (0.14, 0.3, 0.6, -0.1), (0.66, 0.36, 0, -0.3))], lid)
        if brow:
            t = 0.05 if not goblin else 0.065
            k.hull([(sx * r * a, y + r * b - c * drop, zf + r * d) for a, b, c, d in ((0.09, 0.3, 1.25, 0.06), (0.09, 0.3 + t * 2.2, 1.25, 0.03), (0.1, 0.32, 1.25, 0.16), (0.42, 0.42, 0.2, 0.07), (0.42, 0.42 + t * 2.4, 0.2, -0.02), (0.72, 0.33, 0.0, -0.18), (0.7, 0.39, 0.0, -0.22), (0.42, 0.43, 0.2, -0.08))], brow)
        if goblin:
            # Long cupped ears: a green leaf with a lighter hollow.
            e = ears * 1.25
            root, tip = Vector((sx * r * 0.86, y, -0.01)), Vector((sx * (r + e), y + 0.085 + e * 0.15, -0.07))
            top, low = Vector((sx * (r + e * 0.3), y + 0.095, -0.03)), Vector((sx * (r + e * 0.28), y - 0.05, -0.03))
            k.hull([tuple(v) for v in (root + Vector((0, 0.06, 0)), root - Vector((0, 0.055, 0)), tip, top, low, root + Vector((0, 0, -0.04)), (top + low) / 2 + Vector((0, 0, -0.022)))], skin)
            q = Vector((0, 0, 0.011))
            mid = (root + tip + top + low) / 4
            ring = [mid + (v - mid) * 0.74 + q for v in (root + Vector((0, 0.045, 0.012)), root - Vector((0, 0.04, -0.012)), low, tip, top)]
            k.hull([tuple(v) for v in ring] + [tuple(v - q * 1.6) for v in ring], mix(skin, 0xE0907A, 0.5))
        else:
            k.hull([(sx * r * a, y + r * b, r * d) for a, b, d in ((0.9, 0.16, 0.02), (0.92, -0.2, 0.06), (1.08, 0.2, -0.06), (1.07, -0.12, -0.02), (0.94, 0.22, -0.12), (0.94, -0.16, -0.1))], mix(skin, 0xE07A5A, 0.15))
    nz = at(-0.06, 0).z
    if nose and not goblin:
        k.hull([(sx * r * a, y + r * b, nz + r * d) for sx in (-1, 1) for a, b, d in ((0.05, 0.16, -0.03), (0.13, -0.2, 0.0), (0.085, -0.17, 0.2), (0.04, -0.06, 0.17), (0.06, -0.25, 0.1))], mix(skin, 0xE07050, 0.16))
    if goblin and nose:
        # Hooked nose with a wart.
        k.hull([(sx * r * a, y + r * b, nz + r * d) for sx in (-1, 1) for a, b, d in ((0.06, 0.2, -0.04), (0.16, -0.16, 0.0), (0.09, 0.02, 0.24), (0.1, -0.14, 0.34))], mix(skin, 0xC89040, 0.14))
        k.hull([(sx * r * a, y + r * b, nz + r * d) for sx in (-1, 1) for a, b, d in ((0.1, -0.12, 0.34), (0.1, -0.16, 0.1), (0.05, -0.36, 0.33), (0.08, -0.06, 0.28))], mix(skin, 0xC89040, 0.22))
        k.ball(r * 0.045, mix(skin, 0x6A3A1A, 0.4), r * 0.11, y + r * 0.02, nz + r * 0.17, mat=MATTE, n=6)
    my = y - r * (0.5 if not goblin else 0.52)
    mz = at(-0.52, 0).z
    if tusks:
        # Grinning mouth full of uneven teeth.
        k.hull([(sx * r * a, my + r * b, mz + r * d) for sx in (-1, 1) for a, b, d in ((0.5, 0.15, -0.2), (0.42, 0.05, -0.1), (0.25, -0.13, 0.03), (0.0, -0.15, 0.05), (0.2, 0.06, 0.05), (0.0, 0.05, 0.06), (0.3, 0.0, -0.3))], 0x2A100E)
        for i in range(-3, 4):
            x = i * r * 0.11
            zz = mz + r * (0.065 - 0.02 * i * i / 2)
            h = r * (0.085 + 0.03 * (i % 2))
            k.hull([(x + d * r * 0.045, my + r * 0.07 + 0.012 * r * i * i, zz + e) for d in (-1, 1) for e in (-0.008, 0.004)] + [(x, my + r * 0.07 - h, zz)], BONE_W)
        for sx in (-1, 1):
            k.hull([(sx * r * 0.33 + a, my - r * 0.1, mz + r * 0.0 + b) for a, b in ((-0.012, 0), (0.012, 0), (0, 0.014), (0, -0.01))] + [(sx * r * 0.38, my + r * 0.24, mz + r * 0.05)], BONE_W)
        k.hull([(sx * r * a, my + r * b, mz + r * d) for sx in (-1, 1) for a, b, d in ((0.3, -0.13, 0.0), (0.26, -0.2, -0.02), (0.0, -0.15, 0.08), (0.0, -0.23, 0.06), (0.0, -0.18, -0.05))], mix(skin, 0x6A3A2A, 0.25))
    elif nose:
        lip = mix(skin, 0xA04038, 0.5)
        k.hull([(sx * r * a, my + r * b, mz + r * d) for sx in (-1, 1) for a, b, d in ((0.24, 0.0, -0.03), (0.0, 0.05, 0.04), (0.0, 0.0, 0.06), (0.1, 0.055, 0.035), (0.0, 0.02, -0.06))], mix(lip, 0x000000, 0.3))
        k.hull([(sx * r * a, my + r * b, mz + r * d) for sx in (-1, 1) for a, b, d in ((0.18, -0.01, -0.02), (0.0, -0.01, 0.055), (0.0, -0.085, 0.035), (0.1, -0.075, 0.015), (0.0, -0.04, -0.06))], lip)
    if beard:
        b2 = mix(beard, 0xFFFFFF, 0.1)
        for sx in (-1, 1):
            # Side whiskers, chin tufts and moustache.
            k.hull([(sx * r * a, y + r * b, r * d) for a, b, d in ((0.86, 0.02, 0.36), (0.94, -0.1, 0.1), (0.8, -0.55, 0.2), (0.72, -0.5, 0.58), (0.56, -0.86, 0.45), (0.78, -0.2, 0.55), (0.45, -0.62, 0.84), (0.4, -0.95, 0.5))], beard)
            k.hull([(sx * r * a, y + r * b, r * d) for a, b, d in ((0.5, -0.6, 0.8), (0.0, -0.68, 0.98), (0.0, -1.22, 0.78), (0.3, -1.08, 0.74), (0.5, -0.92, 0.55), (0.0, -0.9, 0.4), (0.28, -0.68, 0.94))], b2 if sx > 0 else beard)
            k.hull([(sx * r * a, my + r * b, mz + r * d) for a, b, d in ((0.0, 0.14, 0.12), (0.0, 0.06, 0.12), (0.2, 0.12, 0.1), (0.42, -0.1, -0.06), (0.24, 0.0, 0.07), (0.1, 0.1, -0.05), (0.36, 0.02, -0.1))], b2)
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
    y, r = head(k, SKIN, eyes=0x5A8A3A, brow=0x8A5228, mood=0.55)
    # Cap with a golden rim, a neck cloth and a feather.
    dome(k, y, r, BLUE, mat=MATTE, low=0.46)
    k.lathe([(r + 0.018, y + r * 0.44), (r + 0.026, y + r * 0.47), (r + 0.024, y + r * 0.6), (r + 0.014, y + r * 0.62)], GOLD, n=16, mat=GLOSS, dense=9)
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((r * 1.02, y + r * 0.45, -0.02), (r * 0.84, y - r * 0.75, -0.05), (r * 0.72, y - r * 0.7, -r * 0.85), (r * 0.78, y + r * 0.35, -r * 0.8))], BLUE_D)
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
    y, r = head(k, SKIN, brow=0x5A3018, beard=0x7A4420, mood=0.9)
    dome(k, y, r, STEEL, low=0.42)
    k.lathe([(r + 0.02, y + r * 0.4), (r + 0.028, y + r * 0.44), (r + 0.026, y + r * 0.56), (r + 0.016, y + r * 0.58)], GOLD, n=16, mat=GLOSS, dense=9)
    # Cheek and neck guards.
    for sx in (-1, 1):
        k.hull([(sx * r * a, y + r * b, r * d) for a, b, d in ((1.1, 0.46, 0.25), (1.1, 0.46, -0.3), (1.07, -0.3, 0.1), (1.05, -0.3, -0.25), (0.98, 0.4, 0.3), (0.98, -0.25, 0.1), (0.98, 0.4, -0.35))], STEEL, mat=GLOSS)
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.95, 0.46, -0.55), (0.5, 0.46, -1.06), (0.95, -0.45, -0.6), (0.5, -0.5, -1.15), (0.85, 0.4, -0.45), (0.85, -0.4, -0.45))], STEEL, mat=GLOSS)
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
    y, r = head(k, SKIN, eyes=0x6A4A2A, brow=0x8A5A2A, beard=0xA8662E, mood=0.7)
    # Broad kettle hat.
    k.lathe([(r * 1.42, y + r * 0.42), (r * 1.4, y + r * 0.48), (r + 0.02, y + r * 0.56), (r * 0.8, y + r * 0.9), (r * 0.4, y + r * 1.12), (0.0, y + r * 1.18)], STEEL, n=16, mat=GLOSS, dense=9)
    k.lathe([(r + 0.03, y + r * 0.54), (r + 0.022, y + r * 0.66)], GOLD, n=16, mat=GLOSS)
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
    y, r = head(k, SKIN, eyes=0x6A4A2A, brow=0x6A4428, mood=0.1)
    k.lathe([(r * 1.55, y + r * 0.46), (r * 1.5, y + r * 0.52), (r * 1.02, y + r * 0.56), (r * 0.86, y + r * 0.95), (r * 0.5, y + r * 1.12), (0, y + r * 1.14)], STRAW, n=14, dense=9)
    k.lathe([(r * 1.04, y + r * 0.56), (r * 0.99, y + r * 0.7)], RED, n=14)
    return k


def villager_f():
    k = Kit(5)
    legs(k, LEATHER_D, 0x7A4A62)
    torso(k, 0xD8705A, belt=0xF1E5CA, skirt=0xD8705A)
    arms(k, 0xF1E5CA, SKIN)
    y, r = head(k, SKIN, eyes=0x4A8A5A, brow=0x8A4E22, mood=0.0)
    # Fringe and a bun under the headscarf.
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((r * 0.1, y + r * 0.66, r * 0.86), (r * 0.9, y + r * 0.34, r * 0.5), (r * 0.8, y + r * 0.62, r * 0.5), (r * 0.1, y + r * 0.5, r * 0.98), (r * 0.5, y + r * 0.44, r * 0.88))], 0x9A5A2A)
    k.ball(r * 0.36, 0x9A5A2A, 0, y + r * 0.35, -r * 1.12, mat=MATTE, n=10)
    dome(k, y, r, 0xF1E5CA, mat=MATTE, low=0.5)
    k.hull([(sx * a, b, z) for sx in (-1, 1) for a, b, z in ((r * 0.98, y + r * 0.4, 0.0), (r * 0.85, y - r * 0.7, -0.03), (r * 0.6, y - r * 0.8, -r * 0.9), (r * 0.78, y + r * 0.35, -r * 0.8))], 0x9A5A2A)
    return k


# ------------------------------------------------------------------ raiders

def raider():
    k = Kit(11)
    legs(k, LEATHER_D, GREEN, bare=True)
    # Wrapped shins.
    for sx, bone in ((1, "leg-left"), (-1, "leg-right")):
        k.bone = bone
        with squash(k, sx * 0.08, 0, 0.005, sz=1.12):
            k.lathe([(0.055, 0.06), (0.062, 0.075), (0.057, 0.09), (0.064, 0.105), (0.058, 0.12), (0.066, 0.135), (0.058, 0.145)], 0xC4AE82, n=10, dense=9, jitter=0.1)
    torso(k, LEATHER, belt=0xB89A62, buckle=STEEL, skirt=RED, ragged=True)
    k.bone = "torso"
    # Strap with a stitched patch.
    k.beam((-0.1, 0.335, 0.075), (0.1, 0.225, 0.108), 0.034, LEATHER_D, h=0.014, bevel=0.004)
    k.box(0.03, 0.255, 0.098, 0.085, 0.305, 0.111, 0xA8743E, bevel=0.004)
    arms(k, GREEN, GREEN, cuff=0xC4AE82)
    k.bone = "arm-right"
    with k.at(-0.15, 0.315, 0.0, roll=22):
        k.lathe([(0.082, -0.02), (0.078, 0.02), (0.055, 0.05), (0.0, 0.066)], 0x6E6A68, n=12, mat=GLOSS, dense=9)
        k.lathe([(0.084, -0.03), (0.09, -0.018), (0.084, -0.006)], LEATHER_D, n=12, dense=9)
        for z in (-0.035, 0.0, 0.035):
            k.lathe_at(0, 0.045, z, [(0.014, 0), (0.0, 0.06)], BONE_W, n=6)
    y, r = head(k, GREEN, eyes=0xF2B81E, brow=0x3A5220, ears=0.15, tusks=True, mood=1.0)
    dome(k, y, r, 0x77736E, low=0.5)
    k.lathe([(r + 0.012, y + r * 0.46), (r + 0.026, y + r * 0.5), (r + 0.024, y + r * 0.62), (r + 0.012, y + r * 0.64)], LEATHER_D, n=16, dense=9)
    for i in range(8):
        a = i * TAU / 8 + 0.3
        k.ball(0.011, STEEL, math.cos(a) * (r + 0.027), y + r * 0.56, math.sin(a) * (r + 0.027), n=6)
    k.lathe_at(0, y + r * 1.04, 0, [(0.04, 0), (0.022, 0.05), (0.0, 0.13)], STEEL, n=8, mat=GLOSS)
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
    y, r = head(k, GREEN_L, eyes=0xF2B81E, brow=0x3A5220, ears=0.17, tusks=True, size=0.96, mood=0.8)
    k.lathe([(r + 0.006, y + r * 0.44), (r + 0.012, y + r * 0.5), (r * 0.94, y + r * 0.62)], RED, n=16, dense=9)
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
    y, r = head(k, 0x74A83E, eyes=0xFFB52E, brow=0x34501C, ears=0.1, tusks=True, size=1.02, mood=1.0)
    dome(k, y, r, 0x58606E, low=0.48)
    k.lathe([(r + 0.024, y + r * 0.44), (r + 0.03, y + r * 0.6)], GOLD_D, n=14, mat=GLOSS)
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
    y, r = head(k, 0x6A9E38, eyes=0xFF6A2E, brow=0x2E4A1A, ears=0.08, tusks=True, size=1.04, mood=1.0)
    dome(k, y, r, 0x4A5264, low=0.48)
    k.lathe([(r + 0.026, y + r * 0.44), (r + 0.034, y + r * 0.64)], GOLD, n=14, mat=GLOSS)
    for i in range(5):
        a = math.radians(20 + i * 35)
        k.lathe_at(math.cos(a) * (r + 0.02), y + r * 0.6, math.sin(a) * (r + 0.02), [(0.026, 0), (0.0, 0.085)], GOLD, n=6, mat=GLOSS)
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
    y, r = head(k, GREEN_L, eyes=0x58E088, brow=0x3A5220, ears=0.15, tusks=True, mood=0.7)
    dome(k, y, r, 0x7A4AA0, mat=MATTE, low=0.48)
    k.lathe([(r + 0.02, y + r * 0.44), (r + 0.026, y + r * 0.58)], BONE_W, n=14)
    # Feathers fanned over the brow.
    for i, col in enumerate((0x4ED8A0, 0xF08A2E, 0xF2EAD2, 0xF08A2E, 0x4ED8A0)):
        a = (i - 2) * 0.42
        x, h = math.sin(a), math.cos(a)
        base = (x * 0.09, y + r * 0.8, 0.09)
        k.hull([(base[0] + d, base[1], base[2] + e) for d in (-0.02, 0.02) for e in (-0.006, 0.006)] +
               [(base[0] + x * 0.12 + d, base[1] + h * 0.13, 0.05 + e) for d in (-0.034, 0.034) for e in (-0.006, 0.006)] + [(base[0] + x * 0.22, base[1] + h * 0.24, 0.0)], col)
    return k


# ------------------------------------------------------------------ great beasts of the online map

def spline(pts, steps):
    """Smooth curve through points of any size (here x, y, z, radius)."""
    q = [pts[0]] + list(pts) + [pts[-1]]
    out = []
    for i in range(1, len(q) - 2):
        for s in range(steps):
            f = s / steps
            out.append([0.5 * (2 * b + (c_ - a) * f + (2 * a - 5 * b + 4 * c_ - d) * f * f + (3 * b - a - 3 * c_ + d) * f ** 3) for a, b, c_, d in zip(q[i - 1], q[i], q[i + 1], q[i + 2])])
    return out + [list(pts[-1])]


def tube(k, pts, back, belly=None, n=12, steps=5, flat=1.0, side=None, rough=0.1):
    """A living limb: a round skin along a curve of (x, y, z, radius), paler on its belly."""
    path = spline(pts, steps)
    ps = [Vector(p[:3]) for p in path]
    s = side and Vector(side)
    rows = []
    for i, p in enumerate(ps):
        d = (ps[min(i + 1, len(ps) - 1)] - ps[max(i - 1, 0)]).normalized()
        s = Vector((0, 1, 0)).cross(d) if s is None else s - d * s.dot(d)
        s.normalize()
        u = s.cross(d)
        r = max(path[i][3], 0.001)
        rows.append([tuple(p + (s * math.cos(a) * flat + u * math.sin(a)) * r) for a in (TAU * j / n for j in range(n))])
    fs, cs = [], []
    for i in range(len(rows) - 1):
        for j in range(n):
            low = math.sin(TAU * (j + 0.5) / n)
            fs.append([i * n + (j + 1) % n, i * n + j, (i + 1) * n + j, (i + 1) * n + (j + 1) % n])
            tone = belly if belly is not None and low > 0.45 else mix(back, 0x000000, 0.22) if low < -0.8 else back
            # Belly plates lie across, scales along the back.
            cs.append(lin(tone) * ((0.88 if i % 2 else 1.06) if tone == belly else 1 + k.rnd.uniform(-rough, rough)))
    fs += [list(range(n)), [len(rows) * n - 1 - j for j in range(n)]]
    cs += [lin(back)] * 2
    k.faces(sum(rows, []), fs, cs)


def claws(k, x, y, z, w, size, color=BONE_W, n=3):
    for i in range(n):
        a = (i / (n - 1) - 0.5) * 2
        q = x + a * w
        k.hull([(q - size * 0.35, y, z), (q + size * 0.35, y, z), (q, y + size * 0.55, z - size * 0.1), (q + a * size * 0.3, y - size * 0.25, z + size * 1.3)], color, mat=GLOSS)


def moss(k, x, y, z, w, d, count=26):
    k.leaves((x, y - 0.014, z), (w * 0.62, 0.006, d * 0.62), count, size=0.024, n=(0, 1, 0))


def troll():
    """Troll King: a mossy hill of a fellow with a tree for a club."""
    k = Kit(31)
    hide, pale = 0x6F8C88, 0xA8B596
    legs(k, hide, hide, thick=1.6, bare=True)
    torso(k, hide, belt=LEATHER_D, buckle=GOLD_D, wide=1.3, skirt=0x6B4A30, ragged=True)
    k.bone = "torso"
    with squash(k, 0, 0, 0.0, sz=0.92):
        k.lathe([(0.15, 0.2), (0.196, 0.235), (0.2, 0.275), (0.19, 0.32), (0.15, 0.365), (0.08, 0.392), (0, 0.395)], hide, n=18, dense=9, colors=[hide] * 6)
    with squash(k, 0, 0.27, 0.075, 0.83, 0.62, 0.78):
        k.ball(0.165, pale, mat=MATTE, n=16)
    for x, y in ((-0.06, 0.33), (0.085, 0.24), (0.03, 0.2)):
        k.ball(0.011, mix(pale, 0x4A5A30, 0.5), x, y, 0.198 - abs(y - 0.27) * 0.5, mat=MATTE, n=6)
    # A necklace of skulls and a fur on the back.
    for i in range(7):
        a = math.radians(18 + i * 24)
        k.ball(0.024 if i % 3 == 0 else 0.015, BONE_W, math.cos(a) * 0.15, 0.345 - math.sin(a) * 0.05, 0.07 + math.sin(a) * 0.1, mat=MATTE, n=8)
    k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((0.17, 0.37, -0.06), (0.1, 0.4, -0.02), (0.2, 0.2, -0.17), (0.12, 0.11, -0.2), (0.15, 0.3, -0.19))], 0x5A4030)
    arms(k, hide, mix(hide, pale, 0.3), cuff=LEATHER, thick=1.7)
    for sx, bone in ((1, "arm-left"), (-1, "arm-right")):
        k.bone = bone
        with squash(k, sx * 0.17, 0.335, 0, 1.0, 0.85, 1.0):
            k.ball(0.105, hide, mat=MATTE, n=12)
        moss(k, sx * 0.18, 0.42, -0.01, 0.045, 0.04)
    y, r = head(k, hide, eyes=0xFFD23A, brow=0x46502C, ears=0.1, tusks=True, size=0.98, mood=1.0)
    # Moss beard and a crown that is much too small.
    k.hull([(sx * r * a, y + r * b, r * d) for sx in (-1, 1) for a, b, d in ((0.72, -0.5, 0.6), (0.5, -0.9, 0.72), (0.0, -1.25, 0.86), (0.3, -0.8, 0.95), (0.0, -0.85, 0.99), (0.6, -0.8, 0.3))], 0x5E7234)
    k.lathe([(r * 0.66, y + r * 0.78), (r * 0.74, y + r * 0.84), (r * 0.76, y + r * 1.04), (r * 0.7, y + r * 1.04), (r * 0.66, y + r * 0.86)], GOLD, n=16, mat=GLOSS, dense=9)
    for i in range(7):
        a = TAU * i / 7 + 0.22
        k.lathe_at(math.cos(a) * r * 0.73, y + r * 1.0, math.sin(a) * r * 0.73, [(0.022, 0), (0.0, 0.085)], GOLD, n=5, mat=GLOSS)
        k.ball(0.014, RED, math.cos(a) * r * 0.77, y + r * 0.93, math.sin(a) * r * 0.77, n=6)
    # The club: a young tree, roots first.
    k.bone = "arm-right"
    x = -0.36
    tube(k, [(x, 0.29, -0.16, 0.03), (x, 0.29, 0.05, 0.036), (x + 0.01, 0.3, 0.25, 0.055), (x - 0.01, 0.31, 0.42, 0.085), (x, 0.3, 0.54, 0.07), (x, 0.3, 0.58, 0.02)], WOOD_D, n=9, steps=3, rough=0.2)
    for i in range(9):
        a, z = i * 2.4, 0.3 + 0.03 * i
        c_, s_ = math.cos(a), math.sin(a)
        k.hull([(x + c_ * 0.06 + d * s_, 0.3 + s_ * 0.06 - d * c_, z + e) for d, e in ((-0.02, 0), (0.02, 0), (0, 0.022), (0, -0.022))] + [(x + c_ * 0.145, 0.3 + s_ * 0.145, z + 0.02)], STEEL if i % 2 else BONE_W, mat=GLOSS)
    return k


def colossus():
    """Stone Colossus: boulders held together by something that glows."""
    k = Kit(32)
    light, tone, deep = 0xA9A79E, 0x8A8C8E, 0x6C7076

    def glow(pts):
        k.hull(pts, 0x6FF0FF, mat=GLOW, jitter=0, grad=0)
    for sx, bone in ((1, "leg-left"), (-1, "leg-right")):
        k.bone = bone
        k.rock(0.1, sx * 0.105, 0.05, 0.025, deep, 0.7, seed=3 + sx)
        k.rock(0.088, sx * 0.1, 0.145, 0.0, tone, 0.9, seed=8 + sx)
        k.ball(0.06, 0x6FF0FF, sx * 0.1, 0.1, 0.005, mat=GLOW, n=8)
    k.bone = "torso"
    k.rock(0.155, 0, 0.215, 0.0, deep, 0.62, seed=5)
    k.ball(0.14, 0x6FF0FF, 0, 0.25, 0.0, mat=GLOW, n=10)
    with squash(k, 0, 0, 0, 1.18, 1.0, 0.92):
        k.rock(0.185, 0, 0.335, 0.0, light, 0.68, seed=12)
    k.rock(0.1, 0.085, 0.3, 0.095, tone, 0.8, seed=21)
    k.rock(0.1, -0.085, 0.3, 0.095, light, 0.8, seed=22)
    k.rock(0.085, 0.0, 0.225, 0.095, tone, 0.7, seed=23)
    # A rune on the breast.
    for a, b in (((-0.03, 0.375), (0.03, 0.335)), ((0.03, 0.335), (-0.03, 0.3)), ((-0.03, 0.3), (0.03, 0.262))):
        k.beam((a[0], a[1], 0.178), (b[0], b[1], 0.188), 0.016, 0x6FF0FF, mat=GLOW, bevel=0.003)
    for sx, bone in ((1, "arm-left"), (-1, "arm-right")):
        k.bone = bone
        k.rock(0.118, sx * 0.19, 0.36, 0.0, light if sx > 0 else tone, 0.85, seed=31 + sx)
        k.ball(0.06, 0x6FF0FF, sx * 0.255, 0.3, 0.0, mat=GLOW, n=8)
        k.rock(0.085, sx * 0.3, 0.295, 0.0, tone, 0.9, seed=34 + sx)
        k.rock(0.125, sx * 0.405, 0.29, 0.015, light if sx < 0 else deep, 0.88, seed=37 + sx)
        for i in range(3):
            k.rock(0.045, sx * (0.36 + i * 0.045), 0.255, 0.115, tone, 0.9, seed=41 + i)
        moss(k, sx * 0.19, 0.455, -0.01, 0.05, 0.05, 34)
    # A little fir has taken root on one shoulder.
    k.bone = "arm-left"
    k.beam((0.2, 0.44, -0.02), (0.2, 0.52, -0.02), 0.018, WOOD_D)
    for i, (q, yy) in enumerate(((0.062, 0.48), (0.05, 0.52), (0.034, 0.565))):
        k.lathe_at(0.2, yy, -0.02, [(q, 0), (q * 0.5, 0.035), (0.0, 0.075)], (0x3E6A34, 0x4A7A3A, 0x5B8A44)[i], n=9)
    k.bone = "head"
    k.rock(0.125, 0, 0.495, 0.03, tone, 0.84, seed=51)
    # Heavy brow, deep eyes, a jaw like a doorstep.
    k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((0.1, 0.555, 0.09), (0.085, 0.52, 0.155), (0.02, 0.51, 0.172), (0.1, 0.525, 0.1), (0.03, 0.56, 0.15))], light)
    k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((0.085, 0.455, 0.09), (0.075, 0.41, 0.13), (0.03, 0.4, 0.158), (0.06, 0.45, 0.155), (0.06, 0.4, 0.06))], light)
    k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((0.018, 0.525, 0.15), (0.026, 0.465, 0.165), (0.012, 0.48, 0.185))], deep)
    k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((0.09, 0.515, 0.08), (0.08, 0.465, 0.08), (0.08, 0.5, 0.125), (0.02, 0.5, 0.14), (0.02, 0.47, 0.14))], DARK)
    for sx in (-1, 1):
        glow([(sx * x, y, z) for x, y, z in ((0.03, 0.512, 0.15), (0.072, 0.505, 0.138), (0.066, 0.482, 0.138), (0.034, 0.484, 0.15), (0.05, 0.498, 0.156), (0.05, 0.498, 0.12))])
    moss(k, 0, 0.6, 0.0, 0.05, 0.045, 34)
    return k


def dragon():
    """Elder Dragon on its hoard, modelled as it sits (see SEATED)."""
    k = Kit(33)
    red, belly, horn = 0xB23A2A, 0xE6B878, 0x4A3A34
    skin, skin_d = 0xE8823A, 0x8E2E22
    k.bone = "leg-left"
    # The hoard.
    k.lathe([(0.42, 0.0), (0.4, 0.02), (0.3, 0.045), (0.16, 0.06), (0.0, 0.065)], GOLD_D, n=20, mat=GLOSS, dense=0.06, jitter=0.1)
    for i in range(84):
        a, q = i * 2.39996, 0.12 + 0.3 * math.sqrt(k.rnd.random())
        y = 0.05 * (1 - (q / 0.46) ** 2) + 0.006
        with k.at(math.cos(a) * q, y, math.sin(a) * q, pitch=k.rnd.uniform(-35, 35), roll=k.rnd.uniform(-35, 35)):
            k.lathe([(0.021, 0.0), (0.021, 0.007), (0.0, 0.009)], GOLD if i % 3 else 0xFFDE7A, n=7, mat=GLOSS, dense=9)
    for x, z, col in ((0.3, 0.2, 0x58B8FF), (-0.33, 0.12, 0xFF5A7A), (-0.2, 0.3, 0x7CF08A), (0.16, 0.34, 0xC08AFF)):
        k.hull([(x + a * 0.025, 0.03 + b * 0.03, z + d * 0.025) for a, b, d in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, 1.3, 0), (0, -1, 0))], col, mat=GLOSS)
    k.bone = "torso"
    body = [(0.33, 0.06, 0.3, 0.004), (0.41, 0.065, 0.14, 0.022), (0.39, 0.07, -0.06, 0.036), (0.25, 0.09, -0.24, 0.056), (0.08, 0.13, -0.27, 0.088), (0.0, 0.19, -0.17, 0.128), (0.0, 0.25, -0.03, 0.14), (0.0, 0.33, 0.07, 0.118), (0.0, 0.4, 0.095, 0.085)]
    tube(k, body, red, belly, n=14, steps=5)
    # The tip of the tail, and plates down the back.
    k.hull([(0.33, 0.065, 0.29), (0.285, 0.06, 0.345), (0.365, 0.06, 0.36), (0.31, 0.1, 0.34), (0.32, 0.055, 0.42)], skin_d)
    neck = [(0.0, 0.35, 0.08, 0.108), (0.0, 0.46, 0.115, 0.078), (0.0, 0.56, 0.085, 0.063), (0.0, 0.655, 0.055, 0.058), (0.0, 0.725, 0.09, 0.056), (0.0, 0.745, 0.15, 0.05)]
    for row, bone, count in ((body[2:], "torso", 11), (neck[:-1], "head", 8)):
        k.bone = bone
        path = spline(row, 8)
        for i in range(count):
            j = int((i + 0.5) / count * (len(path) - 2))
            p, q = Vector(path[j][:3]), Vector(path[j + 1][:3])
            d = (q - p).normalized()
            side = Vector((0, 1, 0)).cross(d)
            side = side.normalized() if side.length > 0.25 and bone == "torso" else Vector((1, 0, 0))
            up = d.cross(side)
            r = path[j][3]
            b = p + up * r * 0.93
            h = 0.03 + r * 0.32
            k.hull([tuple(b + d * h * 0.55 + side * 0.008), tuple(b + d * h * 0.55 - side * 0.008), tuple(b - d * h * 0.55 + side * 0.008), tuple(b - d * h * 0.55 - side * 0.008), tuple(b + up * h - d * h * 0.5)], skin_d)
    k.bone = "head"
    tube(k, neck, red, belly, n=12, steps=4, side=(1, 0, 0))
    with k.at(0, 0.755, 0.13, pitch=12):
        # Skull, long snout, open jaw.
        k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((0.05, 0.045, -0.06), (0.075, 0.02, -0.02), (0.07, 0.052, 0.03), (0.06, -0.035, -0.03), (0.062, -0.01, 0.05), (0.02, 0.07, -0.01))], red)
        k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((0.058, 0.05, 0.02), (0.06, -0.008, 0.04), (0.036, 0.034, 0.15), (0.042, 0.0, 0.17), (0.022, 0.032, 0.205), (0.024, -0.002, 0.21))], mix(red, 0xFFFFFF, 0.05))
        k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((0.052, -0.02, 0.0), (0.05, -0.05, 0.0), (0.034, -0.062, 0.14), (0.034, -0.042, 0.15), (0.014, -0.056, 0.18))], belly)
        k.hull([(sx * x, y, z) for sx in (-1, 1) for x, y, z in ((0.046, -0.004, 0.02), (0.04, -0.045, 0.02), (0.026, -0.01, 0.17), (0.022, -0.045, 0.14))], 0x5A1414)
        for sx in (-1, 1):
            # Teeth, nostrils, angry eyes, cheek spikes and horns.
            for z, h in ((0.19, 0.026), (0.155, 0.018), (0.12, 0.02), (0.085, 0.014)):
                q = 0.021 + (0.2 - z) * 0.17
                k.hull([(sx * q - 0.006, 0.002, z), (sx * q + 0.006, 0.002, z), (sx * q, 0.002, z + 0.008), (sx * q, 0.002 - h, z)], BONE_W, mat=GLOSS)
            k.ball(0.011, mix(red, 0x000000, 0.35), sx * 0.02, 0.033, 0.19, mat=MATTE, n=6)
            eye(k, sx * 0.062, 0.03, 0.045, 0.02, 0.019, 0xFF9A1E, 0xFFE070, slit=True, yaw=sx * 52)
            k.hull([(sx * x, y, z) for x, y, z in ((0.035, 0.045, 0.09), (0.07, 0.056, 0.055), (0.078, 0.06, 0.0), (0.05, 0.075, 0.02), (0.045, 0.06, 0.075))], skin_d)
            tube(k, [(sx * 0.05, 0.05, -0.035, 0.022), (sx * 0.078, 0.095, -0.085, 0.018), (sx * 0.1, 0.12, -0.15, 0.011), (sx * 0.095, 0.155, -0.2, 0.001)], horn, n=7, steps=3)
            tube(k, [(sx * 0.066, -0.01, -0.03, 0.013), (sx * 0.1, 0.0, -0.08, 0.008), (sx * 0.115, 0.01, -0.115, 0.001)], horn, n=6, steps=2)
    # Legs: folded hind legs, straight front legs, all with claws.
    for sx, bone in ((1, "leg-left"), (-1, "leg-right")):
        k.bone = bone
        with squash(k, sx * 0.135, 0.15, -0.13, 0.6, 1.0, 1.12):
            k.ball(0.115, red, mat=MATTE, n=14)
        tube(k, [(sx * 0.16, 0.12, -0.08, 0.05), (sx * 0.175, 0.07, -0.02, 0.038), (sx * 0.175, 0.05, 0.05, 0.034), (sx * 0.175, 0.045, 0.09, 0.02)], red, n=9, steps=3, side=(1, 0, 0))
        claws(k, sx * 0.175, 0.045, 0.09, 0.026, 0.03)
        k.bone = "torso"
        with squash(k, sx * 0.095, 0.31, 0.075, 0.7, 1.0, 0.9):
            k.ball(0.082, red, mat=MATTE, n=12)
        tube(k, [(sx * 0.115, 0.31, 0.09, 0.056), (sx * 0.13, 0.2, 0.125, 0.038), (sx * 0.13, 0.1, 0.15, 0.031), (sx * 0.13, 0.055, 0.185, 0.034), (sx * 0.13, 0.05, 0.215, 0.02)], red, n=9, steps=3, side=(1, 0, 0))
        claws(k, sx * 0.13, 0.05, 0.215, 0.026, 0.032)
    # Wings, half spread.
    for sx, bone in ((1, "arm-left"), (-1, "arm-right")):
        k.bone = bone
        v = lambda x, y, z: Vector((sx * x, y, z))
        root, elbow, wrist = v(0.07, 0.38, 0.0), v(0.25, 0.56, -0.1), v(0.33, 0.78, -0.06)
        tips = [v(0.72, 0.72, -0.16), v(0.68, 0.48, -0.22), v(0.5, 0.3, -0.24), v(0.13, 0.27, -0.17)]
        tube(k, [(*root, 0.042), (*((root + elbow) / 2 + v(0, 0, -0.01)), 0.03), (*elbow, 0.027), (*((elbow + wrist) / 2 + v(0.012, 0, 0)), 0.02), (*wrist, 0.019)], red, n=8, steps=3, side=(0, 0, 1))
        k.hull([tuple(wrist + q) for q in (v(0.014, 0, 0), v(-0.014, 0, 0), v(0, 0, 0.014), v(0, 0, -0.014), v(-0.02, 0.085, 0.03))], BONE_W, mat=GLOSS)
        starts = [wrist, wrist, wrist, elbow]
        bow = lambda a, b, f, up: a + (b - a) * f + Vector((0, up * math.sin(f * math.pi), 0))
        for a, b in zip(starts, tips):
            tube(k, [(*bow(a, b, f, 0.05), 0.015 * (1 - f) + 0.002) for f in (0, 0.33, 0.66, 1.0)], red, n=6, steps=2, side=(0, 0, 1))
        # Skin between the fingers: hangs a little and ends in an arc.
        m, w = 6, 5
        edges = [(lambda f, a=a, b=b: bow(a, b, f, 0.05)) for a, b in zip(starts, tips)] + [lambda f: root + (v(0.03, 0.22, -0.13) - root) * f]
        for q in range(4):
            pts, fs, cs = [], [], []
            for i in range(m + 1):
                f = i / m
                a, b = edges[q](f), edges[q + 1](f)
                if q == 2:
                    a = elbow + (wrist - elbow) * max(0, 1 - f * 2.2) if f < 0.0 else a
                mid = (a + b) / 2
                for j in range(w + 1):
                    g = j / w
                    sag = math.sin(g * math.pi)
                    hang = starts[min(q, 3)] * 0.5 + (starts[q + 1] if q < 3 else root) * 0.5
                    p_ = a + (b - a) * g
                    p_ = p_ + (hang - mid) * sag * 0.22 * f * f + Vector((0, 0, -0.03 * sag * f))
                    pts.append(tuple(p_))
            for i in range(m):
                for j in range(w):
                    a = i * (w + 1) + j
                    fs.append([a, a + 1, a + w + 2, a + w + 1])
                    cs.append(lin(mix(skin, skin_d, 0.55 * i / m + (0.16 if j in (0, w - 1) else 0))))
            k.faces(pts, fs, cs)
            k.faces(pts, [f[::-1] for f in fs], [c_ * 0.8 for c_ in cs])
    return k


# These were modelled in the "idle" pose of the skeleton, not with their arms stretched out.
SEATED = {"beast_dragon"}


def unpose(arm, obj):
    """Moves every vertex to where it belongs in the rest pose, so that "idle" shows the model as it was made."""
    act = next(a for a in bpy.data.actions if a.name.split(".")[0] == "idle")
    arm.animation_data_create()
    tracks = [(t, t.mute) for t in arm.animation_data.nla_tracks]
    for t, _ in tracks:
        t.mute = True
    arm.animation_data.action = act
    if act.slots:
        arm.animation_data.action_slot = act.slots[0]
    bpy.context.scene.frame_set(int(act.frame_range[0]))
    bpy.context.view_layer.update()
    back = {b.name: (b.matrix @ b.bone.matrix_local.inverted()).inverted() for b in arm.pose.bones}
    names = {g.index: g.name for g in obj.vertex_groups}
    for v in obj.data.vertices:
        if v.groups:
            v.co = back[names[v.groups[0].group]] @ v.co
    arm.animation_data.action = None
    for t, mute in tracks:
        t.mute = mute
    for b in arm.pose.bones:
        b.matrix_basis.identity()


FIGURES = dict(archer_crew=archer_crew, swordsman=swordsman, knight=knight, pikeman=pikeman, villager=villager, villager_f=villager_f,
               raider=raider, outrider=outrider, brute=brute, warlord=warlord, rival=rival, shaman=shaman,
               beast_troll=troll, beast_colossus=colossus, beast_dragon=dragon)
ages.setup(globals())
FIGURES.update(ages.SOLDIERS)
FIGURES.update(ages.VEHICLES)
FIGURES.update(ages.TOWNSFOLK)


def build(name):
    """Swaps the skeleton's own meshes for ours. Vehicles have no skeleton."""
    if name in ages.VEHICLES:
        obj = FIGURES[name]().finish(name, ao=0.7, reach=0.3)
        return obj, obj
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
    if name in SEATED:
        unpose(arm, obj)
    return arm, obj


def main():
    if SHEET:
        c.reset()
        names = sorted(ONLY) if ONLY else list(FIGURES)
        for i, name in enumerate(names):
            for row, (pose, frame) in enumerate((("idle" if name.startswith("beast") else "walk", 5), ("holding-both-shoot" if name == "archer_crew" else "attack-melee-right", 3))):
                arm, _ = build(name)
                if name in ages.VEHICLES:
                    arm.location = c.gl((i % 6) * 0.95, 0, (i // 6) * 2.3 + row * 1.1)
                    arm.rotation_euler = (0, 0, math.radians(40 if row else -40))
                    continue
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
        c.export_glb(os.path.join(OUT, name + ".glb"), animations=name not in ages.VEHICLES, vertex_colors=True)
        meta[name] = {"animations": sorted(a.name for a in bpy.data.actions), "height": 1.0}
        print("BUILT", name, "tris", sum(len(p.vertices) - 2 for p in obj.data.polygons), meta[name]["animations"])
    with open(META, "w") as f:
        json.dump(meta, f, indent=1, sort_keys=True)


main()
