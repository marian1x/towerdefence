"""Paints the tileable detail texture of the battlefield floor (needs only Python + numpy).

  python tools/art/ground_texture.py [project-root]

Output: app/src/main/assets/textures/ground.png, 1024x1024 px covering 8x8 tiles. Colors come from the chapter
palettes in PaintedGround.kt; the channels only hold neutral detail (0.5 = no change):
  R  painted grass: soft brush blotches and overlapping blades, lit at the tips
  G  dirt: brushed clouds, streaks, hairline cracks and small lit pebbles
  B  blade height, used to let grass hang over the edges of roads and ponds
Blades point to -row (= -z in the world, up on the screen in the default view).
"""
import os
import struct
import sys
import zlib

import numpy as np

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.getcwd()
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "textures", "ground.png")
N = 1024
rng = np.random.default_rng(11)


def noise(cells, seed):
    """Smooth tileable value noise in 0..1."""
    r = np.random.default_rng(seed).random((cells, cells))
    t = np.arange(N) * cells / N
    i = t.astype(int)
    f = t - i
    f = f * f * f * (f * (f * 6 - 15) + 10)
    j = (i + 1) % cells
    a = r[np.ix_(i, i)] * (1 - f)[None, :] + r[np.ix_(i, j)] * f[None, :]
    b = r[np.ix_(j, i)] * (1 - f)[None, :] + r[np.ix_(j, j)] * f[None, :]
    return a * (1 - f)[:, None] + b * f[:, None]


def fbm(cells, seed, octaves=4):
    out = np.zeros((N, N))
    amp, total = 1.0, 0.0
    for o in range(octaves):
        out += noise(cells * 2 ** o, seed + o) * amp
        total += amp
        amp *= 0.5
    return out / total


def stroke(img, height, x, y, length, width, lean, curve, dark, light, alpha):
    """One tapered, curved blade from its root (x, y) upward, blended over [img]; also raises [height]."""
    reach = int(abs(lean) + abs(curve) + width + 2)
    x0, y0 = int(x) - reach, int(y - length) - 1
    w, h = 2 * reach + 1, int(length) + 3
    ys, xs = np.mgrid[y0:y0 + h, x0:x0 + w]
    t = np.clip((y - ys) / length, 0, 1)
    mid = x + lean * t + curve * t * t
    half = width * (1 - t) ** 0.7 * (0.55 + 0.9 * t * (1 - t) * 2)
    cover = np.clip(half - np.abs(xs - mid) + 0.5, 0, 1) * ((ys <= y) & (ys >= y - length))
    # Lit on one side of the blade, so each stroke reads as a brush mark.
    side = np.clip((xs - mid) / (half + 0.5), -1, 1)
    value = dark + (light - dark) * t ** 0.8 - 0.05 * side
    ix = np.ix_(ys[:, 0] % N, xs[0] % N)
    a = cover * alpha
    img[ix] = img[ix] * (1 - a) + value * a
    height[ix] = np.maximum(height[ix] * (1 - cover), cover * t)


def grass():
    img = 0.5 + (fbm(5, 100) - 0.5) * 0.34 + (fbm(24, 120, 3) - 0.5) * 0.12
    height = np.zeros((N, N))
    lush = fbm(4, 140, 3)
    lush = (lush - lush.min()) / (lush.max() - lush.min())
    tufts = 5200
    px = rng.random(tufts) * N
    py = np.sort(rng.random(tufts) * N)  # far to near, so nearer tufts overlap
    for x, y in zip(px, py):
        k = lush[int(y) % N, int(x) % N]
        blades = 3 + int(k * 5)
        size = 9 + 15 * k + rng.random() * 6
        tone = (rng.random() - 0.5) * 0.12
        strength = 0.28 + 0.5 * k
        for b in range(blades):
            s = (b + 0.5) / blades * 2 - 1
            stroke(
                img, height, x + s * size * 0.32, y + rng.random() * 3, size * (1.0 - 0.35 * abs(s)) * (0.8 + rng.random() * 0.4),
                1.5 + 1.5 * k, s * size * 0.45, s * size * 0.25, 0.36 + tone, 0.64 + tone, strength,
            )
    return np.clip(img, 0, 1), np.clip(height, 0, 1)


def dirt():
    img = 0.5 + (fbm(4, 200) - 0.5) * 0.5 + (fbm(16, 220, 3) - 0.5) * 0.18
    ys, xs = np.mgrid[0:N, 0:N]
    # Broad horizontal and diagonal brush streaks.
    for _ in range(900):
        x, y = rng.random(2) * N
        l = 14 + rng.random() * 40
        a = rng.normal(0, 0.35)
        tone = (rng.random() - 0.5) * 0.16
        r = int(l) + 4
        yy, xx = np.mgrid[int(y) - r:int(y) + r, int(x) - r:int(x) + r]
        u = (xx - x) * np.cos(a) + (yy - y) * np.sin(a)
        v = -(xx - x) * np.sin(a) + (yy - y) * np.cos(a)
        m = np.exp(-(u / l) ** 4 * 3) * np.exp(-(v / 3.2) ** 2)
        ix = np.ix_(yy[:, 0] % N, xx[0] % N)
        img[ix] += m * tone
    # Small pebbles: lit top-left, dark contact shadow below.
    for _ in range(420):
        x, y = rng.random(2) * N
        r = 1.8 + rng.random() ** 2 * 5
        q = int(r * 2.5) + 3
        yy, xx = np.mgrid[int(y) - q:int(y) + q, int(x) - q:int(x) + q]
        dx, dy = (xx - x) / r, (yy - y) / (r * 0.75)
        d = np.hypot(dx, dy)
        shadow = np.clip(1.4 - np.hypot(dx - 0.25, dy - 0.6), 0, 1) * 0.16
        body = np.clip((1 - d) * r + 0.5, 0, 1)
        ix = np.ix_(yy[:, 0] % N, xx[0] % N)
        cur = img[ix] - shadow
        img[ix] = cur * (1 - body) + (0.66 - 0.16 * (dx * 0.5 + dy)) * body
    return np.clip(img, 0, 1)


def write_png(path, rgb):
    raw = np.zeros((N, N * 3 + 1), np.uint8)
    # "Up" filter: compresses painted detail noticeably better than no filter.
    raw[:, 0] = 2
    flat = rgb.reshape(N, N * 3).astype(np.int16)
    raw[0, 1:] = flat[0] & 0xFF
    raw[1:, 1:] = (flat[1:] - flat[:-1]) & 0xFF

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))

    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", N, N, 8, 2, 0, 0, 0)))
        f.write(chunk(b"IDAT", zlib.compress(raw.tobytes(), 9)) + chunk(b"IEND", b""))


g, h = grass()
d = dirt()
# Keep the average neutral so palettes stay exact.
g += 0.5 - g.mean()
d += 0.5 - d.mean()
write_png(OUT, (np.clip(np.stack([g, d, h], -1), 0, 1) * 255 + 0.5).astype(np.uint8))
print("WROTE", OUT, os.path.getsize(OUT))
