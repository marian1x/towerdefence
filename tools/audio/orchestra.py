"""Small offline orchestra: a sampler, a hall reverb and a mixer in plain numpy.

It plays the CC0 orchestral samples of VSCO 2 Community Edition
(https://github.com/sgossner/VSCO-2-CE) and is used by compose.py and effects.py.
"""
import os
import re
import struct

import numpy as np

SR = 44100
NOTE = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}


def midi(name):
    """C4 = 60."""
    m = re.fullmatch(r"([A-G])([#b]?)(-?\d)", name)
    return 12 * (int(m[3]) + 1) + NOTE[m[1]] + {"#": 1, "b": -1, "": 0}[m[2]]


def hz(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def db(x):
    return 10 ** (x / 20)


# ------------------------------------------------------------------ wav files

def read_wav(path):
    """Float array of shape (n, 2) at 44.1 kHz."""
    b = open(path, "rb").read()
    assert b[:4] == b"RIFF" and b[8:12] == b"WAVE", path
    p, fmt, data = 12, None, None
    while p + 8 <= len(b):
        cid, n = b[p:p + 4], struct.unpack("<I", b[p + 4:p + 8])[0]
        if cid == b"fmt ":
            fmt = struct.unpack("<HHIIHH", b[p + 8:p + 24])
        elif cid == b"data":
            data = b[p + 8:p + 8 + n]
        p += 8 + n + (n & 1)
    _, ch, rate, _, _, bits = fmt
    if bits == 16:
        x = np.frombuffer(data[:len(data) // 2 * 2], "<i2").astype(np.float32) / 32768
    elif bits == 24:
        raw = np.frombuffer(data[:len(data) // 3 * 3], np.uint8).reshape(-1, 3).astype(np.int32)
        v = raw[:, 0] | (raw[:, 1] << 8) | (raw[:, 2] << 16)
        x = (np.where(v >= 1 << 23, v - (1 << 24), v) / float(1 << 23)).astype(np.float32)
    elif bits == 32:
        x = np.frombuffer(data[:len(data) // 4 * 4], "<f4").astype(np.float32)
    else:
        raise ValueError(f"{path}: {bits} bit")
    x = x[:len(x) // ch * ch].reshape(-1, ch)
    x = np.repeat(x, 2, axis=1) if ch == 1 else x[:, :2]
    return x if rate == SR else resample(x, rate / SR)


def write_wav(path, x):
    x = np.asarray(x)
    if x.ndim == 1:
        x = x[:, None]
    ch = x.shape[1]
    rng = np.random.default_rng(1)
    dither = (rng.random(x.shape) - rng.random(x.shape)) / 32768
    data = (np.clip(x + dither, -1, 1) * 32767).astype("<i2").tobytes()
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(b"RIFF" + struct.pack("<I", 36 + len(data)) + b"WAVEfmt " +
                struct.pack("<IHHIIHH", 16, 1, ch, SR, SR * 2 * ch, 2 * ch, 16) +
                b"data" + struct.pack("<I", len(data)) + data)


def resample(x, ratio):
    """Reads [x] at [ratio] times the speed (cubic interpolation)."""
    if abs(ratio - 1) < 1e-6:
        return x
    n = int((len(x) - 3) / ratio)
    if n <= 0:
        return x[:0]
    pos = np.arange(n) * ratio
    i = pos.astype(np.int64)
    t = (pos - i).astype(np.float32)
    if x.ndim == 2:
        t = t[:, None]
    p0, p1, p2, p3 = x[np.maximum(i - 1, 0)], x[i], x[i + 1], x[i + 2]
    return p1 + 0.5 * t * (p2 - p0 + t * (2 * p0 - 5 * p1 + 4 * p2 - p3 + t * (3 * (p1 - p2) + p3 - p0)))


# -------------------------------------------------------------------- filters

def spectral(x, curve):
    """Zero-phase filter: [curve] maps an array of frequencies to gains."""
    n = len(x)
    size = 1 << int(np.ceil(np.log2(n + SR // 4)))
    f = np.fft.rfftfreq(size, 1 / SR)
    g = curve(np.maximum(f, 1e-3))
    if x.ndim == 2:
        g = g[:, None]
    return np.fft.irfft(np.fft.rfft(x, size, axis=0) * g, size, axis=0)[:n].astype(np.float32)


def lowpass(x, fc, order=2):
    return spectral(x, lambda f: 1 / np.sqrt(1 + (f / fc) ** (2 * order)))


def highpass(x, fc, order=2):
    return spectral(x, lambda f: 1 / np.sqrt(1 + (fc / f) ** (2 * order)))


def bandpass(x, lo, hi, order=2):
    return spectral(x, lambda f: 1 / np.sqrt((1 + (lo / f) ** (2 * order)) * (1 + (f / hi) ** (2 * order))))


def bell(x, fc, gain_db, width=1.0):
    """Peaking EQ, [width] in octaves."""
    return spectral(x, lambda f: db(gain_db * np.exp(-0.5 * (np.log2(f / fc) / width) ** 2)))


def convolve(x, ir):
    n = len(x) + len(ir) - 1
    size = 1 << int(np.ceil(np.log2(n)))
    return np.fft.irfft(np.fft.rfft(x, size, axis=0) * np.fft.rfft(ir, size, axis=0), size, axis=0)[:n].astype(np.float32)


def hall(seconds=2.6, predelay=0.022, seed=3, bright=1.0):
    """Stereo impulse response of a concert hall: early reflections and a tail that darkens."""
    rng = np.random.default_rng(seed)
    n = int(SR * seconds * 1.25)
    t = np.arange(n) / SR
    out = np.zeros((n, 2), np.float32)
    bands = [(60, 250, 1.10), (250, 1000, 1.0), (1000, 3500, 0.78 * bright), (3500, 11000, 0.42 * bright)]
    gains = [0.55, 1.0, 0.8, 0.4]
    for (lo, hi, k), g in zip(bands, gains):
        noise = bandpass(rng.standard_normal((n, 2)).astype(np.float32), lo, hi, 3)
        noise /= np.sqrt(np.mean(noise ** 2))
        out += noise * (g * np.exp(-6.91 * t / (seconds * k)))[:, None].astype(np.float32)
    out *= np.minimum(1, t / 0.03)[:, None]
    for _ in range(14):
        d = int(SR * rng.uniform(0.006, 0.075))
        amp = rng.uniform(1.5, 4.0) * np.exp(-d / SR / 0.05)
        out[d, 0] += amp * rng.uniform(0.3, 1)
        out[d + int(rng.integers(0, 40)), 1] += amp * rng.uniform(0.3, 1)
    pad = np.zeros((int(SR * predelay), 2), np.float32)
    out = np.concatenate([pad, out])
    return out / np.sqrt(np.sum(out ** 2) / 2)


def limiter(x, ceiling=0.89, window=0.006):
    """Look-ahead peak limiter."""
    step = 32
    n = len(x) // step * step
    peak = np.abs(x).max(axis=1) if x.ndim == 2 else np.abs(x)
    blocks = np.concatenate([peak[:n].reshape(-1, step).max(axis=1), [peak[n:].max() if n < len(x) else 0.0]])
    need = np.minimum(1.0, ceiling / np.maximum(blocks, 1e-9))
    w = max(1, int(window * SR / step))
    pad = np.pad(need, (w, w), mode="edge")
    low = np.min(np.lib.stride_tricks.sliding_window_view(pad, 2 * w + 1), axis=1)
    r = max(1, int(0.05 * SR / step))  # slow release
    env = low.copy()
    k = 1 / r
    for i in range(1, len(env)):
        if env[i] > env[i - 1]:
            env[i] = env[i - 1] + (env[i] - env[i - 1]) * k
    win = np.hanning(2 * w + 3)
    win /= win.sum()
    env = np.minimum(np.convolve(np.pad(env, (w + 1, w + 1), mode="edge"), win, "valid"), 1.0)
    g = np.interp(np.arange(len(x)), np.arange(len(env)) * step + step / 2, env).astype(np.float32)
    y = x * (g[:, None] if x.ndim == 2 else g)
    return np.clip(y, -ceiling * 1.05, ceiling * 1.05)


def loudness(x):
    """Rough K-weighted loudness in dB of the louder parts (gated)."""
    m = highpass(x, 60) if x.ndim == 1 else highpass(x, 60).mean(axis=1)
    m = spectral(m, lambda f: 1 + 0.58 * (f / 1700) ** 2 / (1 + (f / 1700) ** 2))
    b = int(0.4 * SR)
    if len(m) < b:
        return 10 * np.log10(np.mean(m ** 2) + 1e-12)
    e = np.mean(m[:len(m) // b * b].reshape(-1, b) ** 2, axis=1)
    e = e[e > e.max() * 0.03]
    return 10 * np.log10(e.mean() + 1e-12)


# ---------------------------------------------------------------- instruments

def _pitch(x, guess):
    """Precise pitch (as a midi number) near [guess]."""
    m = x.mean(axis=1)
    a = int(np.argmax(np.abs(m) > np.abs(m).max() * 0.2))
    seg = m[a + int(0.08 * SR):a + int(0.08 * SR) + SR]
    if len(seg) < SR // 5:
        seg = m[a:a + SR // 2]
    size = 1 << 18
    sp = np.abs(np.fft.rfft(seg * np.hanning(len(seg)), size))
    f = np.fft.rfftfreq(size, 1 / SR)
    best, score = guess, -1.0
    for cents in range(-45, 46, 2):
        p = guess + cents / 100
        s = sum(sp[int(round(hz(p) * h * size / SR))] / h ** 0.3 for h in range(1, 9) if hz(p) * h < 9000)
        if s > score:
            best, score = p, s
    return best


class Instrument:
    """Samples of one instrument and articulation, by pitch and dynamic layer."""

    def __init__(self, folder, pattern, sustain, gain=0.0, pan=0.0, send=0.3, width=1.0, early=0.0, release=0.3, tone=None, octave=12):
        """[pattern] finds note and layer in the file name; most of the library counts octaves from C3 = 60."""
        self.sustain, self.pan, self.send, self.width = sustain, pan, send, width
        self.early, self.release = early, release
        self.zones = {}  # layer -> [(pitch, [samples])]
        found = {}
        for name in sorted(os.listdir(folder)):
            m = re.fullmatch(pattern, name)
            if not m:
                continue
            x = read_wav(os.path.join(folder, name))
            env = np.abs(x).max(axis=1)
            start = int(np.argmax(env > env.max() * (0.02 if sustain else 0.06)))
            x = x[max(0, start - 60):]
            note = m["note"]
            layer = int(m["layer"]) if "layer" in m.re.groupindex else 1
            if tone:
                x = tone(x)
            found.setdefault((layer, midi(note) + octave), []).append(x)
        assert found, folder
        pitches = {}
        for (layer, guess), xs in found.items():
            if guess not in pitches:
                pitches[guess] = _pitch(xs[0], guess)
            for i, x in enumerate(xs):
                body = x[int(0.15 * SR):int(1.6 * SR)] if sustain else x[:int(0.35 * SR)]
                xs[i] = x * (0.1 / np.sqrt(np.mean(body ** 2) + 1e-9) * db(gain))
            self.zones.setdefault(layer, []).append((pitches[guess], xs))
        for z in self.zones.values():
            z.sort(key=lambda e: e[0])
        self.layers = sorted(self.zones)
        self.pitches = pitches

    def note(self, pitch, dur, vel, rng):
        layer = self.layers[min(len(self.layers) - 1, int(vel * len(self.layers)))]
        p, xs = min(self.zones[layer], key=lambda e: abs(e[0] - pitch))
        x = xs[int(rng.integers(len(xs)))]
        ratio = 2 ** ((pitch - p) / 12)
        need = int((dur + self.release * 3) * SR)
        if self.sustain and len(x) > need * ratio + 8:
            x = x[:int(need * ratio) + 8]
        x = resample(x, ratio)
        if self.sustain:
            if len(x) < need:
                x = _extend(x, need)
            hold, n = int(dur * SR), min(len(x), need)
            x = x[:n].copy()
            k = np.arange(n)
            x *= np.where(k < hold, 1.0, np.exp(-(k - hold) / (self.release * SR * 0.5))).astype(np.float32)[:, None]
        x = x.copy()
        fade = min(400, len(x))
        x[-fade:] *= np.linspace(1, 0, fade)[:, None]
        return x * db(-14 * (1 - vel))


def _extend(x, need):
    """Loops the steady middle part of a sustained note with cross-fades."""
    a, b = int(len(x) * 0.35), int(len(x) * 0.8)
    seg = x[a:b]
    f = min(len(seg) // 3, int(0.35 * SR))
    ramp = np.sin(np.linspace(0, np.pi / 2, f))[:, None].astype(np.float32)
    out = x[:b].copy()
    while len(out) < need:
        nxt = seg.copy()
        nxt[:f] *= ramp
        out[-f:] *= ramp[::-1]
        joined = np.zeros((len(out) + len(nxt) - f, 2), np.float32)
        joined[:len(out)] += out
        joined[len(out) - f:] += nxt
        out = joined
    return out


class Drum:
    """Unpitched hits, by file name, soft to loud."""

    def __init__(self, files, gain=0.0, pan=0.0, send=0.3, width=1.0, cut=None, tone=None):
        self.pan, self.send, self.width, self.early = pan, send, width, 0.0
        self.layers = []
        for group in files:
            xs = []
            for f in group:
                x = read_wav(f)
                env = np.abs(x).max(axis=1)
                x = x[max(0, int(np.argmax(env > env.max() * 0.08)) - 40):]
                if cut:
                    x = x[:int(cut * SR)].copy()
                    k = min(len(x), int(0.4 * cut * SR))
                    x[-k:] *= (np.linspace(1, 0, k) ** 2)[:, None]
                if tone:
                    x = tone(x)
                xs.append(x * (0.5 / np.abs(x).max() * db(gain)))
            self.layers.append(xs)

    def note(self, pitch, dur, vel, rng):
        xs = self.layers[min(len(self.layers) - 1, int(vel * len(self.layers)))]
        x = xs[int(rng.integers(len(xs)))]
        return resample(x, 2 ** ((pitch or 0) / 12) * rng.uniform(0.99, 1.01)) * db(-20 * (1 - vel))


class Kettles:
    """Timpani: a set of tuned drums, the nearest one plays the note."""

    def __init__(self, drums, pan=0.05, send=0.45):
        self.drums, self.pan, self.send, self.width, self.early = drums, pan, send, 1.0, 0.0

    def note(self, pitch, dur, vel, rng):
        p, d = min(self.drums, key=lambda e: abs(e[0] - pitch))
        return d.note(pitch - p, dur, vel, rng)


# ----------------------------------------------------------------------- mix

class Mix:
    """A stereo bus with a reverb send. [loop] seconds folds the tail back to the start."""

    def __init__(self, seconds, tail=5.0, seed=1):
        self.n = int(round(seconds * SR))
        self.dry = np.zeros((self.n + int(tail * SR), 2), np.float32)
        self.wet = np.zeros_like(self.dry)
        self.rng = np.random.default_rng(seed)

    def add(self, x, at, gain=1.0, pan=0.0, send=0.3, width=1.0):
        if x.ndim == 1:
            x = np.repeat(x[:, None], 2, axis=1)
        if width != 1.0:
            mid = x.mean(axis=1, keepdims=True)
            x = mid + (x - mid) * width
        i = int(round(at * SR))
        if i < 0:
            if self.loops:  # sounds before the loop point belong to its end
                i += self.n
            else:
                x, i = x[-i:], 0
        x = x[:max(0, len(self.dry) - i)]
        a = (pan + 1) * np.pi / 4
        g = np.array([np.cos(a), np.sin(a)], np.float32) * np.sqrt(2) * gain
        self.dry[i:i + len(x)] += x * g
        self.wet[i:i + len(x)] += x * g * send

    loops = False

    def play(self, inst, pitch, at, dur=1.0, vel=0.7, gain=1.0, human=0.008):
        x = inst.note(pitch, dur, float(np.clip(vel, 0.02, 0.999)), self.rng)
        t = at - inst.early + (self.rng.normal(0, human) if human else 0)
        self.add(x, t, gain, inst.pan, inst.send, inst.width)

    def render(self, ir, wet=0.32, loop=False):
        y = self.dry + convolve(self.wet, ir)[:len(self.dry)] * wet
        if loop:
            out = y[:self.n].copy()
            tail = y[self.n:]
            out[:len(tail)] += tail[:len(out)]
            return out
        return y


def master(x, target, ceiling=0.89, low=0.0, high=0.0, presence=0.0, width=0.72, loop=False):
    """EQ, loudness to [target] dB and peak limiting; loops are processed with their surroundings."""
    pad = min(len(x), SR)
    y = np.concatenate([x[-pad:], x, x[:pad]]) if loop else x
    y = highpass(y, 32)
    mid = y.mean(axis=1, keepdims=True)  # a little narrower, so that phone speakers keep everything
    y = mid + (y - mid) * width
    if presence:
        y = bell(y, 2600, presence, 0.9)
    if low:
        y = bell(y, 90, low, 1.2)
    if high:
        y = spectral(y, lambda f: db(high * (f / 6000) ** 2 / (1 + (f / 6000) ** 2)))
    for _ in range(3):
        core = y[pad:-pad] if loop else y
        y = limiter(y * db(target - loudness(core)), ceiling)
    return y[pad:-pad] if loop else y
