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


FIGURES = dict(archer_crew=archer_crew, swordsman=swordsman, knight=knight, pikeman=pikeman, villager=villager, villager_f=villager_f,
               raider=raider, outrider=outrider, brute=brute, warlord=warlord, rival=rival, shaman=shaman)


def build(name):
    """Swaps the skeleton's own meshes for ours."""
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
    return arm, obj


def main():
    if SHEET:
        c.reset()
        names = sorted(ONLY) if ONLY else list(FIGURES)
        for i, name in enumerate(names):
            for row, (pose, frame) in enumerate((("walk", 5), ("holding-both-shoot" if name == "archer_crew" else "attack-melee-right", 3))):
                arm, _ = build(name)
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
        c.export_glb(os.path.join(OUT, name + ".glb"), animations=True, vertex_colors=True)
        meta[name] = {"animations": sorted(a.name for a in bpy.data.actions), "height": 1.0}
        print("BUILT", name, "tris", sum(len(p.vertices) - 2 for p in obj.data.polygons), meta[name]["animations"])
    with open(META, "w") as f:
        json.dump(meta, f, indent=1, sort_keys=True)


main()
