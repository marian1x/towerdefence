"""Builds the sound effects, short fanfares and nature loops.

python -I effects.py <vsco folder> <folder with the Kenney packs as wav> <output folder> [name ...]

Every effect is layered from CC0 recordings (Kenney impact/RPG/interface packs, VSCO 2 orchestra) and
synthesized parts, and most have several variants so that a busy battle never sounds like a loop.
Musical ones are in D; the game shifts them to the key of the current theme.
"""
import os
import site
import sys

sys.path.append(site.getusersitepackages())
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import numpy as np

from bank import Bank
from compose import roll, Score
from orchestra import SR, bandpass, convolve, db, hall, highpass, limiter, loudness, lowpass, midi, read_wav, resample, spectral, write_wav

BANK = KIT = None


# ------------------------------------------------------------------- helpers

def kenney(name, i=0):
    """Mono sample [i] of a Kenney sound, silence trimmed."""
    files = sorted(f for f in os.listdir(KIT) if f.startswith(name) and f[len(name):].rstrip(".wav").strip("_").isdigit() or f == name + ".wav")
    x = read_wav(os.path.join(KIT, files[i % len(files)])).mean(axis=1)
    a = int(np.argmax(np.abs(x) > np.abs(x).max() * 0.04))
    x = x[max(0, a - 30):]
    return x / np.abs(x).max()


def speed(x, r):
    return resample(x, r)


def empty(sec, ch=1):
    return np.zeros((int(sec * SR), ch), np.float32) if ch > 1 else np.zeros(int(sec * SR), np.float32)


def put(out, x, at=0.0, gain=1.0, pan=0.0):
    i = int(at * SR)
    x = x[:max(0, len(out) - i)]
    if out.ndim == 2 and x.ndim == 1:
        a = (pan + 1) * np.pi / 4
        x = x[:, None] * np.array([np.cos(a), np.sin(a)], np.float32) * 1.414
    out[i:i + len(x)] += x * gain
    return out


def noise(sec, rng):
    return rng.standard_normal(int(sec * SR)).astype(np.float32)


def env(sec, attack, decay, hold=0.0):
    t = np.arange(int(sec * SR)) / SR
    return (np.clip(t / max(attack, 1e-4), 0, 1) * np.exp(-np.maximum(0, t - attack - hold) / decay)).astype(np.float32)


def sweep(f0, f1, sec, curve=3.0):
    """Sine gliding from f0 to f1."""
    t = np.linspace(0, 1, int(sec * SR))
    f = f1 + (f0 - f1) * np.exp(-curve * t)
    return np.sin(2 * np.pi * np.cumsum(f) / SR).astype(np.float32)


def moving_band(x, centers, width=0.7, size=2048):
    """Band-pass whose centre follows [centers] over the length of the sound (overlap-add)."""
    hop = size // 4
    pad = np.concatenate([np.zeros(size, np.float32), x, np.zeros(size, np.float32)])
    out = np.zeros_like(pad)
    w = np.hanning(size + 1)[:-1].astype(np.float32)
    f = np.maximum(np.fft.rfftfreq(size, 1 / SR), 1)
    n = (len(pad) - size) // hop + 1
    c = np.interp(np.linspace(0, 1, n), np.linspace(0, 1, len(centers)), np.log2(centers))
    for k in range(n):
        s = pad[k * hop:k * hop + size] * w
        g = np.exp(-0.5 * ((np.log2(f) - c[k]) / width) ** 2)
        out[k * hop:k * hop + size] += np.fft.irfft(np.fft.rfft(s) * g, size).astype(np.float32) * w
    return out[size:size + len(x)] / 1.5


def norm(x):
    return x / (np.abs(x).max() + 1e-9)


def crackle(sec, rate, rng, lo=900, hi=7000):
    """Little random snaps, like burning wood or falling stones."""
    out = empty(sec)
    for _ in range(rng.poisson(sec * rate)):
        n = int(rng.uniform(0.002, 0.012) * SR)
        s = rng.standard_normal(n) * np.exp(-np.linspace(0, 6, n))
        put(out, s.astype(np.float32), rng.uniform(0, max(0.01, sec - 0.02)), rng.uniform(0.1, 1) ** 2)
    return norm(bandpass(out, lo, hi))


def drive(x, k):
    return np.tanh(x * k) / np.tanh(k)


def pluck(freq, sec, rng, decay=0.992, bright=0.6):
    n = max(2, int(SR / freq))
    ring = rng.uniform(-1, 1, n)
    out = np.empty(int(sec * SR), np.float32)
    for i in range(0, len(out), n):
        k = min(n, len(out) - i)
        out[i:i + k] = ring[:k]
        ring = (ring * (0.5 + bright / 2) + np.roll(ring, 1) * (0.5 - bright / 2)) * decay
    return norm((out - out.mean()) * np.exp(-np.linspace(0, 5, len(out))).astype(np.float32))


def note(inst, name, sec, vel=0.6):
    x = BANK[inst].note(midi(name) if isinstance(name, str) else name, sec, vel, np.random.default_rng(3))
    return norm(x)


ROOM = None


def room(x, amount=0.2, sec=None):
    """Puts a dry sound into the hall; stereo result."""
    global ROOM
    if ROOM is None:
        ROOM = hall(1.5, 0.012, seed=8)
    if x.ndim == 1:
        x = np.repeat(x[:, None], 2, axis=1)
    y = convolve(x, ROOM) * amount
    n = len(y) if sec is None else min(len(y), int(sec * SR))
    out = y[:n].copy()
    out[:min(n, len(x))] += x[:n]
    k = min(n, int(0.25 * SR))
    out[-k:] *= (np.linspace(1, 0, k) ** 2)[:, None]
    return out


def finish(x, level=-13.0, mono=True):
    """Fade, loudness of the loudest 80 ms to [level] dB, peak limit."""
    if mono and x.ndim == 2:
        x = x.mean(axis=1)
    x = highpass(x, 35).copy()
    k = min(len(x) // 3, int(0.02 * SR))
    f = np.linspace(1, 0, k)
    x[-k:] *= f if x.ndim == 1 else f[:, None]
    m = x if x.ndim == 1 else x.mean(axis=1)
    w = int(0.08 * SR)
    p = np.convolve(m ** 2, np.ones(w) / w, "same") if len(m) > w else np.array([np.mean(m ** 2)])
    return limiter(x * db(level) / np.sqrt(p.max() + 1e-12), 0.9, 0.002)


# --------------------------------------------------------------- building kit

def explosion(rng, size=1.0, sub=100, dirt=0.5):
    """[size] 0.5 is a small bomb, 2 a meteor."""
    sec = 0.7 + 0.9 * size
    out = empty(sec)
    # Most of the punch sits between 200 Hz and 2 kHz, where a phone speaker can still play it.
    put(out, sweep(sub, 32, sec, 6) * env(sec, 0.002, 0.16 * size + 0.08), gain=0.65)
    blast = moving_band(noise(sec, rng), [5000, 2200, 1100, 600, 350], 1.5) * env(sec, 0.001, 0.2 * size + 0.08)
    put(out, norm(drive(norm(blast), 3)), gain=1.1)
    put(out, highpass(noise(0.05, rng), 1500) * env(0.05, 0.0005, 0.008), gain=0.25)
    rumble = lowpass(noise(sec, rng), 140) * env(sec, 0.05, 0.35 * size)
    put(out, norm(rumble), gain=0.5)
    put(out, crackle(sec, 45, rng, 500, 4000) * env(sec, 0.08, 0.35 * size), gain=0.25 * dirt)
    return drive(norm(out), 1.8)


def flame(rng, sec=0.6, low=300, high=1800, rough=0.5):
    x = moving_band(noise(sec, rng), [low, high, high * 0.7, low], 1.3) * env(sec, 0.05, sec * 0.3)
    wob = 1 - rough * 0.5 + rough * 0.5 * norm(lowpass(noise(sec, rng), 28))
    y = norm(x) * wob
    put(y, crackle(sec, 40, rng), gain=0.35)
    put(y, norm(lowpass(noise(sec, rng), 160)) * env(sec, 0.04, sec * 0.3), gain=0.4)
    return y


def whoosh(rng, sec=0.45, lo=400, hi=2200, peak=0.4):
    x = moving_band(noise(sec, rng), [lo, hi, lo * 0.8], 0.8)
    t = np.linspace(0, 1, len(x))
    return norm(x * np.exp(-0.5 * ((t - peak) / 0.18) ** 2).astype(np.float32))


def growl(rng, pitch=38, sec=1.3, rough=30, seed_pan=0):
    """A beast: distorted low brass with throat noise and moving formants."""
    b = note("trombones", 40, sec + 0.6, 0.95).mean(axis=1)
    x = resample(b, 2 ** ((pitch - 40) / 12))[:int(sec * SR)]
    t = np.arange(len(x)) / SR
    x = np.interp(np.arange(len(x)) * 1.0 + 60 * np.sin(2 * np.pi * 3.1 * t) * t, np.arange(len(x)), x).astype(np.float32)
    flutter = 0.55 + 0.45 * np.sin(2 * np.pi * np.cumsum(rough + 7 * lowpass(noise(sec, rng), 6)[:len(x)] * 8) / SR)
    x = drive(norm(x), 6) * flutter
    x = norm(x) + 0.5 * norm(bandpass(noise(sec, rng)[:len(x)], 200, 1800)) * flutter
    y = moving_band(x.astype(np.float32), [260, 620, 780, 520, 300], 0.75) + 0.6 * moving_band(x.astype(np.float32), [900, 1700, 1500, 1100, 800], 0.4)
    y = norm(y) + 0.6 * norm(lowpass(x.astype(np.float32), 150))
    return norm(y * env(len(x) / SR, 0.09, sec * 0.35, sec * 0.25)[:len(x)])


def zap(rng, sec=0.7):
    out = empty(sec)
    t = np.arange(len(out)) / SR
    gate = (lowpass(noise(sec, rng), 90) > 0).astype(np.float32)
    buzz = np.sign(np.sin(2 * np.pi * np.cumsum(110 + 400 * np.exp(-t * 14) + 60 * gate) / SR)).astype(np.float32)
    put(out, highpass(buzz, 700) * gate * env(sec, 0.001, 0.09), gain=0.5)
    put(out, norm(highpass(noise(sec, rng), 1200)) * (0.3 + 0.7 * gate) * env(sec, 0.0005, 0.05), gain=0.9)
    put(out, crackle(sec, 90, rng, 2000, 12000) * env(sec, 0.01, 0.15), gain=0.5)
    put(out, norm(lowpass(noise(sec, rng), 240)) * env(sec, 0.004, 0.16), gain=0.6)
    return drive(norm(out), 2)


def ice(rng, sec=0.9, notes=("D7", "A7"), bright=1.0):
    out = empty(sec)
    for k, n in enumerate(notes):
        f = 440 * 2 ** ((midi(n) - 69) / 12)
        for h, g in ((1, 1), (2.76, 0.5), (5.4, 0.25)):
            if f * h < 17000:
                put(out, np.sin(2 * np.pi * f * h * np.arange(int(sec * SR)) / SR).astype(np.float32) * env(sec, 0.001, 0.22 / h ** 0.5), k * 0.035, 0.3 * g * bright)
    put(out, highpass(noise(sec, rng), 5000) * env(sec, 0.01, 0.06), gain=0.12)
    return out


def stereo(*layers, sec):
    out = empty(sec, 2)
    for x, at, gain, pan in layers:
        put(out, x, at, gain, pan)
    return out


def music(bpm, beats, parts, write, target=-15.0, wet=0.4, seconds=None):
    """A fanfare: [write] plays notes into the named parts."""
    s = Score.__new__(Score)
    s.loop = False
    Score.__init__(s, BANK, beats, bpm, 77, tail=3.0)
    s.loop = False
    for n, level in parts.items():
        s.part(n, level).loops = False
    write(s)
    y = s.mixdown(target, wet=wet, high=4.0, presence=2.0)
    n = min(len(y), int(seconds * SR))
    y = y[:n].copy()
    k = int(0.5 * SR)
    y[-k:] *= (np.linspace(1, 0, k) ** 1.5)[:, None]
    return y


# -------------------------------------------------------------------- effects

FX = {}


def fx(name, variants=1, level=-13.0, mono=True):
    def wrap(f):
        FX[name] = (f, variants, level, mono)
        return f
    return wrap


@fx("bow", 5, -15)
def _(i, r):
    o = empty(0.32)
    put(o, lowpass(pluck(150 + 18 * i, 0.16, r, 0.9, 0.3), 1800), gain=0.7)
    put(o, whoosh(r, 0.24, 1100, 4200 + 300 * i, 0.3), 0.012, 0.42)
    return put(o, speed(kenney("impactWood_light", i), 1.25), gain=0.3)


@fx("repeater", 4, -16)
def _(i, r):
    o = empty(0.24)
    put(o, speed(kenney("impactWood_light", i), 1.7), gain=0.55)
    put(o, speed(kenney("metalClick"), 1.2 + 0.08 * i), gain=0.35)
    return put(o, whoosh(r, 0.18, 1600, 5200, 0.3), 0.01, 0.3)


@fx("twang", 4, -13)
def _(i, r):
    o = empty(0.6)
    put(o, lowpass(pluck(74 + 4 * i, 0.55, r, 0.95, 0.35), 1500), gain=0.8)
    put(o, speed(kenney("impactPlank_medium", i), 0.8), gain=0.7)
    return put(o, whoosh(r, 0.4, 500, 2600, 0.3), 0.02, 0.5)


@fx("launch", 3, -13)
def _(i, r):
    o = empty(0.9)
    put(o, speed(kenney("creak", i), 1.5)[:int(0.22 * SR)], 0, 0.4)
    put(o, speed(kenney("impactWood_heavy", i), 0.7), 0.1, 0.9)
    return put(o, whoosh(r, 0.6, 180, 900, 0.35), 0.12, 0.8)


@fx("boom", 5, -11)
def _(i, r):
    o = explosion(r, 0.8 + 0.1 * i, 105 - 5 * i, 0.8)
    return put(o, speed(kenney("impactMining", i), 0.7), 0.02, 0.3)


@fx("cannon", 4, -11.5)
def _(i, r):
    o = explosion(r, 0.5, 130, 0.2)
    put(o, speed(kenney("impactMetal_heavy", i), 0.6), gain=0.25)
    return put(o, whoosh(r, 0.4, 300, 1500, 0.2), 0.03, 0.2)


@fx("meteor_hit", 2, -9.5, False)
def _(i, r):
    o = room(explosion(r, 2.1, 80, 1.0), 0.35, 3.6)
    put(o, norm(BANK["giant"].layers[3][i % 3].mean(axis=1)), 0, 0.5)
    put(o, crackle(2.6, 30, r, 300, 3000) * env(2.6, 0.3, 0.8), 0.25, 0.3, 0.3)
    return o


@fx("meteor_fall", 1, -13, False)
def _(i, r):
    sec = 1.5
    t = np.linspace(0, 1, int(sec * SR))
    a = norm(moving_band(noise(sec, r), [3200, 2200, 1200, 500], 0.5)) * t ** 1.8
    b = sweep(900, 180, sec, 1.6) * t ** 2 * 0.25 + norm(lowpass(noise(sec, r), 200)) * t ** 2 * 0.8
    return stereo(((a + b).astype(np.float32), 0, 0.8, -0.2), (crackle(sec, 60, r) * t.astype(np.float32), 0, 0.3, 0.3), sec=sec)


@fx("fire", 4, -15)
def _(i, r):
    return flame(r, 0.6 + 0.05 * i, 280 + 40 * i, 1700 + 150 * i)


@fx("dragon", 3, -12)
def _(i, r):
    o = flame(r, 1.1, 220, 1300, 0.7)
    return put(o, growl(r, 45 + i, 0.8, 34), 0, 0.35)


@fx("roar", 3, -10, False)
def _(i, r):
    return room(growl(r, 36 - 2 * i, 1.6 + 0.2 * i, 27 + 2 * i), 0.3, 2.6)


@fx("chime", 4, -18)
def _(i, r):
    return put(ice(r, 0.6, (["D7", "A7"], ["E7", "B7"], ["A6", "E7"], ["B6", "F#7"])[i]), speed(kenney("impactGlass_light", i), 1.5), 0, 0.25)


@fx("frost_hit", 4, -16)
def _(i, r):
    o = ice(r, 0.45, (["A7"], ["B7"], ["E7"], ["D7"])[i], 0.6)
    return put(o, speed(kenney("impactGlass_medium", i), 1.3), 0, 0.6)


@fx("shatter", 4, -12)
def _(i, r):
    o = empty(1.0)
    put(o, kenney("impactGlass_heavy", i), 0, 0.9)
    for k in range(7):
        put(o, speed(kenney("impactGlass_light", k + i), r.uniform(1.0, 2.0)), 0.04 + r.uniform(0, 0.4), r.uniform(0.1, 0.4))
    return o


@fx("nova", 1, -10, False)
def _(i, r):
    sec = 2.2
    o = empty(sec, 2)
    put(o, sweep(140, 34, 1.2, 5) * env(1.2, 0.002, 0.25), 0, 0.5)
    put(o, norm(moving_band(noise(sec, r), [6000, 3200, 1800, 3500], 1.0)) * env(sec, 0.01, 0.6), 0, 0.8)
    for k in range(12):
        put(o, speed(kenney("impactGlass_light", k), r.uniform(0.9, 1.8)), r.uniform(0.02, 0.8), r.uniform(0.15, 0.4), r.uniform(-0.8, 0.8))
    for k, n in enumerate(("D6", "A6", "D7", "F#7", "A7")):
        put(o, note("glock", n, 1.5), 0.04 * k, 0.3, -0.5 + 0.25 * k)
    return room(o, 0.35, 2.8)


@fx("zap", 5, -13)
def _(i, r):
    return zap(r, 0.6 + 0.06 * i)


@fx("spikes", 4, -16)
def _(i, r):
    o = empty(0.35)
    put(o, speed(kenney("drawKnife", i), 1.5), 0, 0.6)
    return put(o, speed(kenney("impactMetal_light", i), 1.4), 0.03, 0.5)


@fx("arrow_hit", 5, -16)
def _(i, r):
    o = empty(0.25)
    put(o, speed(kenney("impactSoft_medium", i), 1.3), 0, 0.7)
    return put(o, speed(kenney("impactWood_light", i + 2), 1.5), 0, 0.4)


@fx("bolt_hit", 4, -14)
def _(i, r):
    o = empty(0.45)
    put(o, kenney("impactPlate_medium", i), 0, 0.6)
    return put(o, speed(kenney("impactPunch_heavy", i), 0.9), 0, 0.7)


@fx("volley", 2, -13, False)
def _(i, r):
    o = empty(1.2, 2)
    for k in range(9):
        put(o, lowpass(pluck(r.uniform(130, 210), 0.15, r, 0.9, 0.3), 1800), r.uniform(0, 0.18), 0.25, r.uniform(-0.7, 0.7))
        put(o, whoosh(r, r.uniform(0.5, 0.9), 900, r.uniform(2500, 4500), 0.45), r.uniform(0.02, 0.2), 0.3, r.uniform(-0.8, 0.8))
    return o


@fx("volley_hit", 2, -12, False)
def _(i, r):
    o = empty(1.0, 2)
    for k in range(16):
        n = ("impactSoft_medium", "impactWood_medium", "impactPunch_medium", "impactWood_light")[k % 4]
        put(o, speed(kenney(n, k), r.uniform(0.9, 1.4)), abs(r.normal(0, 0.16)), r.uniform(0.3, 0.8), r.uniform(-0.8, 0.8))
    return room(o, 0.12, 1.3)


@fx("die", 6, -15)
def _(i, r):
    o = empty(0.55)
    put(o, speed(kenney("impactPunch_medium", i), 0.95), 0, 0.8)
    put(o, speed(kenney("cloth", i), 1.2), 0.03, 0.35)
    return put(o, speed(kenney("impactSoft_heavy", i), 0.9), 0.14, 0.55)


@fx("big_die", 2, -10, False)
def _(i, r):
    o = room(growl(r, 40, 1.9, 24), 0.35, 3.4)
    o[:, :] *= np.interp(np.arange(len(o)), [0, len(o) * 0.5, len(o)], [1, 0.8, 0])[:, None]
    put(o, explosion(r, 1.2, 70, 0.9), 0.9, 0.7)
    return put(o, speed(kenney("impactPlate_heavy", i), 0.6), 0.95, 0.4)


@fx("coins", 4, -17)
def _(i, r):
    o = empty(0.6)
    put(o, speed(kenney("handleCoins", i), 1.1 + 0.1 * (i // 2)), 0, 0.8)
    return put(o, note("glock", ("A7", "D7", "F#7", "A6")[i], 0.5).mean(axis=1), 0.02, 0.18)


@fx("treasure", 1, -14, False)
def _(i, r):
    o = empty(1.6, 2)
    for k, n in enumerate(("D6", "F#6", "A6", "D7", "F#7", "A7")):
        put(o, note("glock", n, 1), 0.055 * k, 0.4, -0.5 + 0.2 * k)
    put(o, kenney("handleCoins", 0), 0.1, 0.6)
    return room(o, 0.3, 2.0)


@fx("build", 4, -13)
def _(i, r):
    o = empty(0.7)
    put(o, speed(kenney("impactWood_heavy", i), 0.9), 0, 0.8)
    put(o, speed(kenney("impactPlank_medium", i), 1.1), 0.13, 0.7)
    return put(o, speed(kenney("impactMining", i), 1.0), 0.27, 0.6)


@fx("wall", 4, -14)
def _(i, r):
    o = empty(0.4)
    put(o, speed(kenney("impactMining", i), 0.85), 0, 0.8)
    return put(o, speed(kenney("impactSoft_heavy", i), 0.8), 0.01, 0.6)


@fx("wall_smash", 3, -10)
def _(i, r):
    o = explosion(r, 0.9, 85, 1.0)
    for k in range(9):
        put(o, speed(kenney("impactMining", k + i), r.uniform(0.6, 1.1)), abs(r.normal(0, 0.25)), r.uniform(0.2, 0.6))
    return o


@fx("chop", 3, -12)
def _(i, r):
    o = empty(0.9)
    put(o, speed(kenney("impactPlank_medium", i), 0.65), 0, 0.9)
    put(o, speed(kenney("impactWood_heavy", i + 1), 0.8), 0.06, 0.7)
    return put(o, crackle(0.7, 30, r, 500, 3500) * env(0.7, 0.02, 0.2), 0.04, 0.35)


@fx("creak", 3, -16)
def _(i, r):
    return speed(kenney("creak", i), 0.8)[:int(1.2 * SR)]


@fx("tar", 2, -12)
def _(i, r):
    o = empty(1.0)
    for k in range(9):
        f = r.uniform(120, 380)
        put(o, sweep(f, f * 2.2, 0.09, -1.5) * env(0.09, 0.01, 0.03), 0.05 + 0.07 * k + r.uniform(0, 0.05), r.uniform(0.2, 0.5))
    put(o, speed(kenney("impactSoft_heavy", i), 0.6), 0, 0.9)
    return put(o, norm(moving_band(noise(0.8, r), [900, 500, 250], 0.7)) * env(0.8, 0.01, 0.16), 0, 0.5)


@fx("blade", 5, -16)
def _(i, r):
    o = empty(0.6)
    put(o, speed(kenney("knifeSlice" if i % 2 else "drawKnife", i), 1.0), 0, 0.8)
    return put(o, speed(kenney("impactMetal_medium", i), 1.3), 0.05, 0.25)


@fx("squad", 2, -13, False)
def _(i, r):
    o = empty(1.5, 2)
    for k in range(10):
        put(o, speed(kenney("footstep_concrete", k), 0.85), 0.12 * k + r.uniform(0, 0.02), 0.45, r.uniform(-0.5, 0.5))
    for k in range(5):
        put(o, speed(kenney("impactMetal_light", k), 0.9), 0.05 + 0.22 * k, 0.16, r.uniform(-0.6, 0.6))
    put(o, kenney("drawKnife", i), 0.75, 0.6, 0.1)
    return room(o, 0.15, 1.7)


@fx("march", 3, -16)
def _(i, r):
    o = empty(0.9)
    for k in range(6):
        put(o, speed(kenney("footstep_grass", k + i), 0.9), 0.12 * k, 0.6)
    return put(o, speed(kenney("impactMetal_light", i), 0.8), 0.1, 0.2)


@fx("keep_hit", 4, -10)
def _(i, r):
    o = empty(1.1)
    g = BANK["giant"].layers[3]
    put(o, norm(speed(g[i % len(g)].mean(axis=1), 0.8)), 0, 0.9)
    put(o, speed(kenney("impactMining", i), 0.6), 0, 0.7)
    return put(o, crackle(0.8, 25, r, 400, 2500) * env(0.8, 0.05, 0.2), 0.08, 0.25)


@fx("bell", 1, -13, False)
def _(i, r):
    o = empty(3.0)
    t = np.arange(len(o)) / SR
    for f, g, d in ((0.5, 0.5, 1.4), (1, 1, 1.0), (1.2, 0.5, 0.7), (1.5, 0.35, 0.6), (2, 0.6, 0.5), (2.67, 0.3, 0.3), (4.1, 0.2, 0.15)):
        o += (np.sin(2 * np.pi * 294 * f * t) * np.exp(-t / d) * g).astype(np.float32)
    put(o, kenney("impactBell_heavy", 0), 0, 0.8)
    return room(o, 0.25, 3.2)


@fx("heal", 2, -19)
def _(i, r):
    o = empty(1.0, 2)
    for k, n in enumerate((("D5", "F#5", "A5", "D6"), ("E5", "A5", "B5", "E6"))[i]):
        put(o, note("harp", n, 0.8, 0.4), 0.05 * k, 0.6)
    return o


@fx("upgrade", 3, -13, False)
def _(i, r):
    o = empty(1.4, 2)
    put(o, speed(kenney("impactMetal_medium", i), 1.0), 0, 0.55, -0.1)
    put(o, speed(kenney("impactMetal_medium", i + 1), 1.12), 0.14, 0.6, 0.1)
    for k, n in enumerate((("D5", "A5", "D6", "F#6"), ("F#5", "A5", "D6", "A6"), ("A4", "D5", "F#5", "D6"))[i]):
        put(o, note("harp", n, 1, 0.7), 0.2 + 0.05 * k, 0.5)
    return room(o, 0.25, 1.7)


@fx("specialize", 1, -12, False)
def _(i, r):
    o = empty(2.0, 2)
    for k in range(3):
        put(o, speed(kenney("impactMetal_heavy", k), 1.0 + 0.1 * k), 0.13 * k, 0.45)
    for k, n in enumerate(("D4", "A4", "D5", "F#5", "A5", "D6")):
        put(o, note("harp", n, 1.5, 0.8), 0.38 + 0.03 * k, 0.45)
    for n in ("D4", "F#4", "A4"):
        put(o, note("horns_short", n, 0.6, 0.9), 0.4, 0.35)
    put(o, note("glock", "D7", 1), 0.55, 0.3)
    return room(o, 0.35, 2.4)


@fx("confirm", 2, -15, False)
def _(i, r):
    o = empty(0.9, 2)
    for k, n in enumerate((("A5", "D6"), ("D5", "A5"))[i]):
        put(o, note("harp", n, 0.8, 0.7), 0.07 * k, 0.7)
    return room(put(o, note("glock", "D7", 0.8), 0.07, 0.25), 0.2, 1.2)


@fx("sell", 2, -14)
def _(i, r):
    o = empty(0.9)
    put(o, speed(kenney("impactWood_medium", i), 0.9), 0, 0.5)
    return put(o, kenney("handleCoins", i), 0.1, 0.9)


@fx("rank_up", 1, -15, False)
def _(i, r):
    o = empty(1.2, 2)
    for k, n in enumerate(("A5", "D6", "F#6", "A6", "D7")):
        put(o, note("glock", n, 1), 0.06 * k, 0.45, -0.4 + 0.2 * k)
    for n in ("D5", "A5"):
        put(o, note("harp", n, 1, 0.7), 0, 0.5)
    return room(o, 0.25, 1.6)


@fx("combo", 1, -14, False)
def _(i, r):
    o = empty(0.7, 2)
    put(o, note("glock", "D6", 0.7), 0, 0.6, -0.2)
    put(o, note("glock", "A6", 0.7), 0.06, 0.6, 0.2)
    put(o, norm(BANK["tenor"].layers[3][0].mean(axis=1)), 0, 0.6)
    return room(o, 0.2, 1.0)


@fx("star", 1, -14, False)
def _(i, r):
    o = empty(1.1, 2)
    put(o, note("glock", "D6", 1), 0, 0.7)
    put(o, note("glock", "A6", 1), 0.03, 0.4)
    put(o, note("harp", "D5", 1, 0.8), 0, 0.5)
    put(o, highpass(noise(0.8, r), 7000) * env(0.8, 0.005, 0.12), 0, 0.06)
    return room(o, 0.3, 1.5)


# -- interface

@fx("click", 3, -20)
def _(i, r):
    return speed(kenney("impactWood_light", i), 1.6)[:int(0.09 * SR)]


@fx("select", 2, -19)
def _(i, r):
    return note("pizzicato", ("D5", "A5")[i], 0.4, 0.5).mean(axis=1)[:int(0.35 * SR)]


@fx("toggle", 2, -18)
def _(i, r):
    return speed(kenney("impactWood_light", i + 2), 1.2 + 0.2 * i)[:int(0.12 * SR)]


@fx("open", 1, -17)
def _(i, r):
    o = empty(0.45)
    put(o, whoosh(r, 0.35, 500, 1900, 0.4), 0, 0.4)
    return put(o, speed(kenney("bookOpen"), 1.2), 0.02, 0.8)


@fx("close", 1, -17)
def _(i, r):
    return speed(kenney("bookClose"), 1.15)[:int(0.4 * SR)]


@fx("page", 3, -15)
def _(i, r):
    return kenney("bookFlip", i)[:int(0.6 * SR)]


@fx("error", 1, -16)
def _(i, r):
    o = empty(0.5)
    put(o, note("cello_pizzicato", "D3", 0.4, 0.7).mean(axis=1), 0, 0.8)
    return put(o, note("cello_pizzicato", "Db3", 0.4, 0.7).mean(axis=1), 0.11, 0.8)


@fx("whoosh", 3, -14)
def _(i, r):
    return whoosh(r, 0.55, 300, 1500 + 300 * i, 0.4)


@fx("bong", 1, -13, False)
def _(i, r):
    o = empty(2.2, 2)
    put(o, norm(BANK["giant"].layers[3][0]), 0, 0.8)
    put(o, norm(BANK["bass_drum"].layers[2][0]), 0, 0.8)
    put(o, note("tuba", "D2", 1.6, 0.6), 0, 0.3)
    return room(o, 0.35, 2.6)


# -- fanfares in D

def tones(s, part, inst, seq, vel=0.8):
    """'D4+A4:1.5' chords in sequence, r rests."""
    t = 0.0
    for tok in seq.split():
        n, d = tok.split(":")
        if n != "r":
            for p in n.split("+"):
                s.play(part, inst, midi(p), t, float(d) * 0.95, vel, human=0.004)
        t += float(d)


@fx("horn", 1, -12, False)  # the raiders come: horn call over a drum hit
def _(i, r):
    def w(s):
        tones(s, "horn", "horns", "D3+D4:.75 A3+A4:.25 A3+D4+A4:2", 0.9)
        tones(s, "low", "trombones", "r:1 D3:2", 0.6)
        for t, v in ((0, 0.8), (0.75, 0.6), (1, 0.98)):
            s.play("drum", "giant", 0, t, 1, v)
        s.play("drum", "bass_drum", 0, 1, 2, 0.95)
    return music(100, 3, dict(horn=-18, low=-24, drum=-20), w, -14, seconds=3.0)


@fx("warhorn", 1, -10, False)  # a warlord or a big assault
def _(i, r):
    def w(s):
        tones(s, "horn", "trombones", "D2+A2:.5 D2+A2:.5 D2+A2+Eb3:3", 0.98)
        tones(s, "horn", "tuba", "D2:.5 D2:.5 D2:3", 0.95)
        tones(s, "high", "tremolo", "r:1 D5+Eb5:3", 0.7)
        for t in (0, 0.5, 1):
            s.play("drum", "giant", -3, t, 1, 0.98)
            s.play("drum", "bass_drum", -2, t, 2, 0.98)
        s.play("gong", "gong", 0, 1, 6, 0.85)
        roll(s, "gong", 1, 0.8, 0.6)
    return music(84, 4, dict(horn=-16, high=-25, drum=-18, gong=-24), w, -13, seconds=4.6)


@fx("rally", 1, -12, False)
def _(i, r):
    def w(s):
        tones(s, "horn", "trumpets_short", "A4:.33 A4:.33 A4:.34", 0.9)
        tones(s, "horn", "trumpets", "r:1 D4+F#4+A4+D5:1.6", 0.8)
        tones(s, "low", "horns", "r:1 D3+A3+D4:1.6", 0.9)
        for k, v in enumerate((0.6, 0.6, 0.7)):
            s.play("drum", "snare", 0, k / 3, 1, v)
        s.play("drum", "giant", 0, 1, 1, 0.95)
        s.play("drum", "clash", 0, 1, 3, 0.6)
    return music(126, 3, dict(horn=-18, low=-21, drum=-22), w, -14, seconds=2.6)


@fx("wave_clear", 1, -13, False)
def _(i, r):
    def w(s):
        tones(s, "horn", "horns", "A3+D4:.5 B3+E4:.5 A3+D4+F#4:2", 0.75)
        tones(s, "horn", "trumpets", "r:1 A4:2", 0.5)
        for k, n in enumerate(("D4", "F#4", "A4", "D5", "F#5", "A5", "D6")):
            s.play("harp", "harp", midi(n), 1 + k / 10, 2, 0.7)
        s.play("harp", "glock", midi("D7"), 1.7, 2, 0.6)
        s.play("drum", "timpani", 50, 1, 2, 0.7)
    return music(120, 3, dict(horn=-19, harp=-22, drum=-24), w, -15, seconds=2.8)


@fx("victory", 1, -11, False)
def _(i, r):
    def w(s):
        tones(s, "brass", "trumpets", "A4:.33 A4:.33 A4:.34 D5:1 C5:.5 D5:.5 E5:1 F#4+A4+D5+F#5:3.5", 0.8)
        tones(s, "brass", "horns", "A3:.33 A3:.33 A3:.34 F#3+A3+D4:1 E3+G3+C4:1 E3+A3+C#4:1 D3+A3+D4+F#4:3.5", 0.85)
        tones(s, "low", "trombones", "r:1 D3:1 C3:1 A2:1 D3+A3:3.5", 0.7)
        tones(s, "low", "tuba", "r:1 D2:1 C2:1 A1:1 D2:3.5", 0.7)
        tones(s, "strings", "violins", "r:1 F#5+A5:1 G5+C6:1 E5+A5:1 D5+F#5+A5+D6:3.5", 0.8)
        tones(s, "strings", "violas", "r:1 D4:1 E4:1 C#4:1 F#4+A4:3.5", 0.8)
        for t, v in ((0, 0.5), (0.33, 0.5), (0.66, 0.6), (1, 0.9), (2, 0.9), (3, 0.9), (4, 0.99)):
            s.play("drum", "timpani", 50 if t != 3 else 45, t, 1, v)
            s.play("drum", "snare", 0, t, 1, v * 0.7)
        s.play("drum", "bass_drum", 0, 4, 2, 0.95)
        roll(s, "metal", 4, 0.8, 1.6)
        s.play("metal", "clash", 0, 4, 4, 0.8)
        for k, n in enumerate(("D4", "F#4", "A4", "D5", "F#5", "A5", "D6", "F#6", "A6", "D7")):
            s.play("harp", "harp", midi(n), 4 + k / 12, 2, 0.8)
    return music(112, 7.5, dict(brass=-17, low=-22, strings=-22, drum=-22, metal=-27, harp=-25), w, -14, seconds=5.6)


@fx("defeat", 1, -12, False)
def _(i, r):
    def w(s):
        tones(s, "strings", "cellos", "D4:1 C4:.5 Bb3:.5 A3:1 G3:.5 F3:.5 D3+A3:3", 0.7)
        tones(s, "strings", "violas", "F4:2 E4:2 D4+F4:3", 0.6)
        tones(s, "strings", "violins", "D5:2 C#5:2 A4+D5:3", 0.5)
        tones(s, "low", "basses", "Bb1:2 A1:2 D2:3", 0.7)
        tones(s, "low", "horns", "r:4 D3+A3:3", 0.4)
        for t, v in ((0, 0.6), (2, 0.6), (4, 0.75), (5, 0.4), (6, 0.3)):
            s.play("drum", "timpani", 50 if t != 2 else 45, t, 2, v)
        s.play("drum", "gong", 0, 4, 6, 0.4)
    return music(84, 7, dict(strings=-18, low=-22, drum=-25), w, -16, seconds=5.7)


@fx("achievement", 1, -12, False)
def _(i, r):
    def w(s):
        tones(s, "brass", "horns", "D3+A3:.5 E3+B3:.5 F#3+C4:.0 F#3+D4+A4:2", 0.8)
        tones(s, "brass", "trumpets", "r:.5 A4:.25 B4:.25 D5+F#5:2", 0.7)
        for k, n in enumerate(("D5", "F#5", "A5", "D6", "F#6", "A6", "D7")):
            s.play("harp", "harp", midi(n), 1 + k / 12, 2, 0.8)
            s.play("harp", "glock", midi(n), 1.05 + k / 12, 2, 0.4)
        s.play("drum", "timpani", 50, 1, 2, 0.85)
        s.play("drum", "clash", 0, 1, 4, 0.5)
    return music(108, 3, dict(brass=-18, harp=-21, drum=-24), w, -14.5, seconds=3.4)


@fx("reveal", 1, -12, False)  # a new card turns over
def _(i, r):
    def w(s):
        roll(s, "metal", 2, 0.9, 1.1)
        for k in range(16):
            s.play("harp", "harp", 62 + (0, 2, 4, 7, 9)[k % 5] + 12 * (k // 5), 0.9 + k / 14, 2, 0.45 + 0.03 * k)
        tones(s, "brass", "horns", "r:2 D3+A3+D4+F#4:2.5", 0.85)
        tones(s, "brass", "trumpets", "r:2 A4+D5:2.5", 0.65)
        tones(s, "strings", "violins", "r:2 F#5+A5+D6:2.5", 0.7)
        tones(s, "strings", "cellos", "r:2 D3+A3:2.5", 0.8)
        s.play("drum", "timpani", 50, 2, 2, 0.95)
        s.play("drum", "bass_drum", 0, 2, 2, 0.9)
        s.play("metal", "clash", 0, 2, 4, 0.7)
        for k, n in enumerate(("D7", "A6", "F#7", "D7", "A7")):
            s.play("harp", "glock", midi(n), 2.2 + k / 6, 2, 0.5)
    return music(116, 4.5, dict(metal=-24, harp=-20, brass=-18, strings=-21, drum=-23), w, -14, seconds=4.2)


@fx("secret", 1, -13, False)  # a hidden battle appears on the map
def _(i, r):
    def w(s):
        for k, p in enumerate((62, 66, 68, 74, 78, 80, 86, 90)):
            s.play("harp", "harp", p, k / 6, 3, 0.6)
            s.play("glock", "glock", p + 12 if p < 80 else p, 0.1 + k / 6, 3, 0.4)
        tones(s, "strings", "tremolo", "D5+G#5:1.5 D5+F#5+A5:2.5", 0.5)
        tones(s, "strings", "cellos", "D3:1.5 D3+A3:2.5", 0.5)
        tones(s, "horn", "horns", "r:1.5 A3+D4:.5 F#3+D4+F#4:2", 0.6)
        s.play("drum", "gong", 0, 0, 6, 0.3)
        roll(s, "drum", 1.5, 0.6, 1.0)
    return music(92, 4, dict(harp=-19, glock=-24, strings=-23, horn=-21, drum=-26), w, -15, seconds=4.4)


@fx("offer", 1, -15, False)  # the spoils of war are on the table
def _(i, r):
    o = empty(1.6, 2)
    put(o, kenney("bookFlip", 0), 0, 0.5)
    for k, n in enumerate(("D5", "A5", "E6", "F#6")):
        put(o, note("harp", n, 1.4, 0.6), 0.12 + 0.08 * k, 0.5)
    return room(o, 0.3, 2.0)


# ---------------------------------------------------------------- nature loops

AMBIENCE = {}
LOOP = 24.0


def amb(f):
    AMBIENCE[f.__name__] = f
    return f


def looped(x, over=2.0):
    """Cross-fades the end into the start; [x] is [over] seconds longer than the loop."""
    n, k = int(LOOP * SR), int(over * SR)
    out = x[:n].copy()
    w = np.sin(np.linspace(0, np.pi / 2, k))[:, None]
    out[:k] = out[:k] * w + x[n:n + k] * w[::-1]
    return out


def wind(r, lo, hi, gust=0.6):
    sec = LOOP + 2
    out = empty(sec, 2)
    for c in (0, 1):
        g = lowpass(noise(sec, r), 0.25)
        g = (g - g.min()) / (g.max() - g.min())
        pts = lo + (hi - lo) * np.interp(np.linspace(0, 1, 60), np.linspace(0, 1, len(g)), g)
        out[:, c] = norm(moving_band(noise(sec, r), pts, 0.9)) * (1 - gust + gust * g ** 1.5)
    mid = out.mean(axis=1, keepdims=True)
    return out * 0.7 + mid * 0.4


def scatter(out, r, count, make, gain, spread=0.9):
    for _ in range(count):
        x = make()
        at = r.uniform(0, LOOP - len(x) / SR - 0.1)
        put(out, x, at, gain * r.uniform(0.35, 1), r.uniform(-spread, spread))


def bird(r):
    """One of a few made-up songbirds: quick whistled syllables."""
    kind, base = int(r.integers(4)), r.uniform(2600, 4600)
    o = empty(1.8)
    t0 = 0.0
    for k in range(int(r.integers(3, 8))):
        d = r.uniform(0.05, 0.16)
        t = np.linspace(0, 1, int(d * SR))
        f = base * (1 + {0: 0.25 * np.sin(np.pi * t), 1: 0.35 * (1 - t), 2: 0.3 * t, 3: 0.08 * np.sin(2 * np.pi * 6 * t)}[kind]) * r.uniform(0.94, 1.06)
        s = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.sin(np.pi * t) ** 0.8
        put(o, s.astype(np.float32), t0, r.uniform(0.5, 1))
        t0 += d + r.uniform(0.03, 0.12)
    return o


def cricket(r, f):
    n = int(r.integers(3, 6))
    o = empty(0.05 * n + 0.05)
    for k in range(n):
        t = np.arange(int(0.028 * SR)) / SR
        put(o, (np.sin(2 * np.pi * f * t) * np.sin(np.pi * t / 0.028)).astype(np.float32), 0.045 * k)
    return o


def owl(r):
    o = empty(2.2)
    for at, d in ((0, 0.28), (0.45, 0.16), (0.7, 0.16), (1.0, 0.6)):
        t = np.arange(int(d * SR)) / SR
        f = 390 * (1 + 0.03 * np.sin(np.pi * t / d))
        put(o, (np.sin(2 * np.pi * np.cumsum(f) / SR) * np.sin(np.pi * t / d) ** 0.7).astype(np.float32), at)
    return o


def frog(r):
    f, n = r.uniform(160, 330), int(r.integers(5, 12))
    o = empty(0.05 * n + 0.1)
    for k in range(n):
        d = 0.035
        t = np.arange(int(d * SR)) / SR
        put(o, (np.sin(2 * np.pi * f * t) + 0.6 * np.sin(2 * np.pi * f * 3.1 * t)).astype(np.float32) * env(d, 0.003, 0.01), 0.045 * k, 0.5 + 0.5 * k / n)
    return o


def drip(r):
    f = r.uniform(500, 1300)
    return sweep(f, f * 1.8, 0.09, -2) * env(0.09, 0.002, 0.025)


@amb
def meadow(r):
    x = looped(wind(r, 250, 700) * 0.5)
    scatter(x, r, 22, lambda: bird(r), 0.16)
    return x


@amb
def autumn(r):
    x = wind(r, 300, 1100, 0.75) * 0.7
    leaves = highpass(noise(LOOP + 2, r), 2500) * (lowpass(noise(LOOP + 2, r), 1.5) * 40).clip(0, 1)
    put(x, norm(leaves.astype(np.float32)), 0, 0.18, -0.3)
    x = looped(x)
    scatter(x, r, 7, lambda: bird(r), 0.1)
    return x


@amb
def frost(r):
    x = wind(r, 350, 1500, 0.85) + 0.35 * wind(r, 1500, 3200, 0.9)
    return looped(x)


@amb
def night(r):
    x = looped(wind(r, 180, 420) * 0.4)
    for f, pan in ((4300, -0.7), (4750, 0.6), (3900, 0.1)):
        at = r.uniform(0, 0.5)
        while at < LOOP - 0.5:
            put(x, cricket(r, f), at, 0.07, pan)
            at += r.uniform(0.35, 0.9)
    scatter(x, r, 2, lambda: owl(r), 0.2, 0.6)
    return room_loop(x)


@amb
def marsh(r):
    x = looped(wind(r, 160, 380) * 0.45)
    scatter(x, r, 26, lambda: frog(r), 0.2)
    scatter(x, r, 20, lambda: drip(r), 0.2)
    for f, pan in ((5200, -0.5), (4600, 0.7)):
        at = 0.2
        while at < LOOP - 0.5:
            put(x, cricket(r, f), at, 0.035, pan)
            at += r.uniform(0.5, 1.1)
    return room_loop(x)


@amb
def ember(r):
    sec = LOOP + 2
    x = empty(sec, 2)
    for c in (0, 1):
        x[:, c] = norm(lowpass(noise(sec, r), 110)) * (0.6 + 0.4 * norm(lowpass(noise(sec, r), 0.6)))
    x += 0.35 * wind(r, 220, 600)
    put(x, crackle(sec, 9, r, 700, 5000), 0, 0.35, -0.5)
    put(x, crackle(sec, 7, r, 700, 5000), 0, 0.35, 0.5)
    return looped(x)


def room_loop(x):
    y = convolve(x, hall(1.2, 0.03, seed=12)) * 0.18
    out = x + y[:len(x)]
    tail = y[len(x):]
    out[:len(tail)] += tail
    return out


# ----------------------------------------------------------------------- main

def main():
    global BANK, KIT
    BANK, KIT, out, only = Bank(sys.argv[1]), sys.argv[2], sys.argv[3], sys.argv[4:]
    for n, (f, variants, level, mono) in FX.items():
        if only and n not in only:
            continue
        for i in range(variants):
            x = finish(np.asarray(f(i, np.random.default_rng(1000 * len(n) + ord(n[0]) * 17 + i)), np.float32), level, mono)
            assert np.isfinite(x).all() and len(x) * (1 if x.ndim == 1 else 2) * 2 < 1_040_000, n  # SoundPool keeps 1 MB per sound
            write_wav(os.path.join(out, "sfx", f"{n}_{i}.wav" if variants > 1 else f"{n}.wav"), x)
        print(f"{n:12s} x{variants} {len(x) / SR:4.1f} s  peak {np.abs(x).max():.2f}", flush=True)
    for n, f in AMBIENCE.items():
        if only and "ambience" not in only:
            continue
        x = f(np.random.default_rng(len(n) * 31 + ord(n[1])))
        x = limiter(highpass(np.asarray(x, np.float32), 45) * db(-24 - loudness(x)), 0.8)
        write_wav(os.path.join(out, "music", f"{n}_nature.wav"), np.concatenate([x, x[:4096]]))
        print(f"{n}_nature {len(x)} frames", flush=True)


if __name__ == "__main__":
    main()
