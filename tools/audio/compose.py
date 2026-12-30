"""Renders the soundtrack: python -I compose.py <vsco folder> <output folder> [theme ...]

Every battlefield theme is one piece of music in three versions with the same bars and harmony:
  calm    woodwinds, harp and soft strings while the player builds
  battle  string ostinato, drums and brass while raiders are on the field
  boss    timpani, low brass and tremolo strings on top of the battle when a warlord comes
The game cross-fades between them at any moment, so they must stay the same length to the sample.
"""
import os
import site
import sys

sys.path.append(site.getusersitepackages())
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import itertools
import re

import numpy as np

from bank import Bank
from orchestra import SR, Mix, convolve, db, hall, loudness, master, midi, write_wav

PC = {"C": 0, "C#": 1, "Db": 1, "D": 2, "D#": 3, "Eb": 3, "E": 4, "F": 5, "F#": 6, "Gb": 6, "G": 7, "G#": 8, "Ab": 8, "A": 9, "A#": 10, "Bb": 10, "B": 11}
SHAPES = {"": (0, 4, 7), "m": (0, 3, 7), "sus4": (0, 5, 7), "sus2": (0, 2, 7), "5": (0, 7, 12)}


def chord(name):
    m = re.fullmatch(r"([A-G][#b]?)(.*)", name)
    root = PC[m[1]]
    return root, [(root + s) % 12 for s in SHAPES[m[2]]]


def tune(text):
    """'D5:1.5 r:1' -> [(start beat, midi or None, beats)]"""
    out, t = [], 0.0
    for tok in text.replace("|", " ").split():
        n, d = tok.split(":")
        out.append((t, None if n == "r" else midi(n), float(d)))
        t += float(d)
    return out, t


def near(pc, low):
    """The lowest pitch of class [pc] at or above [low]."""
    return low + (pc - low) % 12


THEMES = {
    # The main theme of the game: broad, sunny, D major with a folk C chord.
    "meadow": dict(
        bpm=112, beats=4, call=0, lead=("flute", "oboe"), arp="harp",
        chords="D C G D D C G A Bm G D A Bm G A A G A Bm Bm G C D A",
        melody="""D5:1.5 E5:.5 F#5:1 A5:1 | G5:1.5 F#5:.5 E5:1 C5:1 | D5:1 B4:.5 C5:.5 D5:1 G5:1 | F#5:3 r:1
                  D5:1.5 E5:.5 F#5:1 A5:1 | G5:1.5 A5:.5 G5:1 E5:1 | D5:1 G5:1 F#5:.5 E5:.5 D5:1 | E5:3 r:1
                  F#5:1.5 G5:.5 F#5:1 D5:1 | B4:2 D5:1 G5:1 | F#5:1.5 E5:.5 D5:1 A4:1 | C#5:1 D5:1 E5:2
                  F#5:1.5 G5:.5 A5:1 B5:1 | B5:1 A5:1 G5:1 D5:1 | E5:1.5 F#5:.5 G5:1 E5:1 | C#5:1 E5:1 A5:2
                  B5:2 A5:1 G5:1 | A5:1.5 G5:.5 E5:2 | F#5:1 D5:1 B4:1 D5:1 | F#5:3 r:1
                  G5:1 F#5:1 E5:1 D5:1 | E5:1.5 D5:.5 C5:1 E5:1 | D5:4 | r:2 A4:1 C#5:1""",
        arpeggio="0.2.3.4.3.4.2.3.", cello="0.0.2.0.1.0.2.1.", violin="..0...1...2...1.",
        drums=dict(giant="9..5..7.8...7.5.", bass="9.......7.......", tenor="..4.6.4...4.6.55", snare="....7..3....7.33", sticks="4.2.4.2.4.2.4.2."),
        hand="6.....3.5...3..."),
    # A harvest dance in six-eight.
    "autumn": dict(
        bpm=126, beats=3, call=-2, lead=("oboe", "flute"), arp="pizzicato",
        chords="Am F C G Am F G Am C G Am F C G F E Am F C G Am F G C F C G Am F G Am E",
        melody="""A4:1 C5:.5 E5:1 D5:.5 | C5:1 A4:.5 F4:1 A4:.5 | G4:1 C5:.5 E5:1 C5:.5 | D5:1.5 B4:1.5
                  A4:1 C5:.5 E5:1 F5:.5 | A5:1 G5:.5 F5:1 E5:.5 | D5:1 E5:.5 D5:1 B4:.5 | A4:3
                  E5:1 F5:.5 G5:1 E5:.5 | D5:1 E5:.5 D5:1 B4:.5 | C5:1 D5:.5 E5:1 C5:.5 | A4:1.5 C5:1.5
                  E5:1 F5:.5 G5:1 A5:.5 | G5:1 D5:.5 B4:1 D5:.5 | C5:1 B4:.5 A4:1 G4:.5 | G#4:1.5 B4:1.5
                  A4:1 C5:.5 E5:1 D5:.5 | C5:1 A4:.5 F4:1 A4:.5 | G4:1 C5:.5 E5:1 C5:.5 | D5:1.5 B4:1.5
                  A4:1 C5:.5 E5:1 F5:.5 | A5:1 G5:.5 F5:1 E5:.5 | D5:1 B4:.5 C5:1 D5:.5 | E5:3
                  F5:1 E5:.5 C5:1 A4:.5 | G4:1 C5:.5 E5:1.5 | D5:1 C5:.5 B4:1 G4:.5 | A4:3
                  F5:1 G5:.5 A5:1 F5:.5 | G5:1 D5:.5 B4:1.5 | A4:3 | r:1.5 E4:.5 G#4:.5 B4:.5""",
        arpeggio="0.2.3.1.2.3.", cello="0.1.2.1.2.1.", violin="..0.1...1.2.",
        drums=dict(giant="9..5..8..5.5", bass="9.....6.....", tenor="..4.5...4.5.", snare="......8..3.3", sticks="5.2.2.5.2.2."),
        hand="6...3.5..3.."),
    # Thin winter air: glockenspiel, harp, a lonely flute over E minor.
    "frost": dict(
        bpm=84, beats=4, call=2, lead=("flute", "flute"), arp="harp", sparkle=True,
        chords="Em C G D Em C Am B C D Em G Am C Bsus4 B",
        melody="""B4:2 E5:1 F#5:1 | G5:3 E5:1 | D5:2 B4:1 D5:1 | A4:3 r:1
                  B4:2 E5:1 G5:1 | B5:2 A5:1 G5:1 | E5:1 A5:2 G5:1 | F#5:4
                  G5:1.5 F#5:.5 E5:2 | F#5:1.5 E5:.5 D5:2 | E5:1 F#5:1 G5:1 B5:1 | D5:3 r:1
                  C5:1 E5:1 A5:2 | G5:1 E5:1 C5:2 | B4:1 E5:1 F#5:2 | D#5:3 r:1""",
        arpeggio="0...2...3...4...", cello="0.1.2.1.0.1.2.1.", violin="0121012101210121",
        drums=dict(giant="9......58..5....", bass="9.......7.......", tenor="....5..5....5.55", snare="............6...", sticks="5233423352334233")),
    # Moonlight and lanterns in B minor.
    "night": dict(
        bpm=80, beats=4, call=-3, lead=("oboe", "violins"), arp="harp",
        chords="Bm Bm G Em Bm D F# F# G A Bm F#m Em G Em F#",
        melody="""F#4:1 B4:2 C#5:1 | D5:3 C#5:1 | B4:2 G4:1 B4:1 | E5:2 D5:1 B4:1
                  F#4:1 B4:2 D5:1 | F#5:3 E5:1 | C#5:2 A#4:2 | F#4:3 r:1
                  D5:1 B4:1 G4:1 D5:1 | C#5:1.5 D5:.5 E5:2 | D5:1 F#5:2 D5:1 | C#5:2 A4:2
                  G5:2 F#5:1 E5:1 | D5:2 B4:2 | E5:1 D5:1 C#5:1 B4:1 | A#4:3 r:1""",
        arpeggio="0.2...3...2.4...", cello="0..00.0.1..00.1.", violin="..0...0.....1...",
        drums=dict(giant="9..8....7..8..5.", bass="9.......5..7....", tenor="......5...5...55", sticks="4.234.234.234.23")),
    # A crooked waltz through the reeds.
    "marsh": dict(
        bpm=88, beats=3, call=-2, lead=("oboe", "oboe"), arp="pizzicato",
        chords="Cm Cm Db Cm Ab Fm Db G Cm Eb Bbm Fm Ab Db Gsus4 G Fm Cm Db Ab Fm Db G G",
        melody="""G4:1.5 Ab4:.5 G4:1 | Eb4:2 C4:1 | F4:1.5 Ab4:.5 Db5:1 | C5:3
                  C5:1.5 Db5:.5 C5:1 | Ab4:1 F4:2 | Db5:1 C5:1 Ab4:1 | B4:2 G4:1
                  C5:1.5 D5:.5 Eb5:1 | G5:2 Eb5:1 | F5:1.5 Eb5:.5 Db5:1 | C5:2 Ab4:1
                  Eb5:1.5 Db5:.5 C5:1 | Ab4:1 F4:2 | G4:1 C5:1 D5:1 | B4:3
                  F5:1 Eb5:1 C5:1 | G4:3 | Ab4:1 Db5:1 F5:1 | Eb5:2 C5:1
                  C5:1 Db5:1 C5:1 | Ab4:2 F4:1 | G4:3 | D5:1.5 B4:1.5""",
        arpeggio="0...2...3...", cello="0...1.1.2.1.", violin="....0...1...",
        drums=dict(giant="9...7.....5.", bass="9...........", tenor="....6..56...", rim="..5.....5..5", sticks="4.22..4.22..")),
    # Drums at the foot of the burning mountain, E phrygian.
    "ember": dict(
        bpm=126, beats=4, call=2, lead=("oboe", "violins"), arp="harp",
        chords="E F E F E F Dm E Am F Dm E Am G F E E F G F Dm F E E",
        melody="""E5:1.5 F5:.5 G#5:1 F5:1 | F5:1 E5:.5 D5:.5 C5:2 | B4:1 C5:.5 D5:.5 E5:2 | F5:1 C5:1 A4:2
                  E5:1.5 F5:.5 G#5:1 B5:1 | A5:1 G5:.5 F5:.5 A5:2 | D5:1 F5:1 A5:1 F5:1 | G#5:3 E5:1
                  A5:1.5 B5:.5 C6:1 A5:1 | F5:2 A5:1 C6:1 | A5:1 F5:1 D5:1 F5:1 | E5:3 B4:1
                  C5:1 E5:1 A5:1.5 B5:.5 | B5:1.5 A5:.5 G5:1 D5:1 | C5:1 F5:1 A5:1 G5:1 | G#5:4
                  E5:.5 F5:.5 E5:.5 D5:.5 E5:2 | F5:.5 G5:.5 F5:.5 E5:.5 F5:2 | G5:.5 A5:.5 G5:.5 F5:.5 G5:2 | A5:1 G5:1 F5:1 C5:1
                  D5:1 F5:1 A5:2 | C6:1 A5:1 F5:2 | E5:1.5 F5:.5 G#5:1 F5:1 | E5:3 r:1""",
        arpeggio="0...2.3.0...3.2.", cello="0.000.000.002.1.", violin="..0..0..0..0..1.",
        drums=dict(giant="9..8..8.9..8..55", bass="9...7...8...7...", tenor="..6..6.6..6..666", snare="....8.......8.44", sticks="6.446.446.446.44"),
        hand="5..3..4.5..3..3."),
}


class Score:
    """One stem: a set of parts, each with its own loudness in the finished mix."""

    def __init__(self, bank, beats, bpm, seed, tail=5.0):
        self.bank, self.spb = bank, 60.0 / bpm
        self.seconds = round(beats * self.spb * SR) / SR
        self.parts, self.level, self.seed, self.tail = {}, {}, seed, tail
        self.loop = True

    def part(self, name, level):
        if name not in self.parts:
            self.seed += 1
            m = Mix(self.seconds, tail=self.tail, seed=self.seed)
            m.loops = self.loop
            self.parts[name], self.level[name] = m, level
        return self.parts[name]

    def play(self, part, inst, pitch, beat, beats, vel, human=0.008):
        self.parts[part].play(self.bank[inst], pitch, beat * self.spb, beats * self.spb, vel, human=human)

    def mixdown(self, target, wet=0.34, low=0.0, high=0.0, presence=0.0, room=None):
        dry, send = 0, 0
        for name, m in self.parts.items():
            g = db(self.level[name] - loudness(m.dry))
            dry, send = dry + m.dry * g, send + m.wet * g
        y = dry + convolve(send, hall() if room is None else room)[:len(dry)] * wet
        n = self.parts[next(iter(self.parts))].n
        if self.loop:
            out, tail = y[:n].copy(), y[n:]
            out[:len(tail)] += tail[:n]
            y = out
        return master(y, target, low=low, high=high, presence=presence, loop=self.loop)


def voicings(chords):
    """Smooth four-part string writing: every voice moves as little as possible."""
    ranges = [(66, 79), (59, 72), (53, 65), (43, 55)]
    prev, out = [71, 64, 57, 48], []
    for name in chords:
        root, pcs = chord(name)
        cand = [[p for p in range(lo, hi + 1) if p % 12 in pcs] for lo, hi in ranges]
        best, cost = None, 1e9
        for v in itertools.product(*cand):
            if not v[0] > v[1] > v[2] > v[3]:
                continue
            c = sum(abs(a - b) for a, b in zip(v, prev))
            have = {p % 12 for p in v}
            c += 14 * len(set(pcs) - have) + (4 if v[3] % 12 != root else 0)
            c += sum(2 for p in v if p % 12 == pcs[1]) - 2  # one third is enough
            if c < cost:
                best, cost = v, c
        out.append(best)
        prev = best
    return out


def spans(chords):
    """Joins repeated chords: [(first bar, bars)]"""
    out = []
    for i, c in enumerate(chords):
        if out and chords[out[-1][0]] == c:
            out[-1][1] += 1
        else:
            out.append([i, 1])
    return out


def swell(bar):
    """Every four-bar phrase breathes."""
    return 0.09 * np.sin(np.pi * ((bar % 4) + 0.5) / 4)


def sing(score, part, inst, notes, beats, vel, shift=0, bars=None):
    for t, p, d in notes:
        bar = t / beats
        if p is None or (bars and not bars[0] <= bar < bars[1]):
            continue
        accent = 0.06 if t % beats == 0 else (0.0 if t % 1 == 0 else -0.06)
        score.play(part, inst, p + shift, t, d * 0.97, vel + accent + swell(bar))


def fill(pattern, bar, bars):
    """The last bar of a phrase rolls into the next one."""
    if bar % 8 == 7 or bar == bars - 1:
        half = len(pattern) // 2
        return pattern[:half] + "6.67788999"[-half:].rjust(half, "7")
    if bar % 4 == 3:
        q = len(pattern) // 4
        return pattern[:-q] + "7788"[-q:].rjust(q, "6")
    return pattern


def calm(bank, t, seed):
    chords, beats = t["chords"].split(), t["beats"]
    notes, total = tune(t["melody"])
    bars = len(chords)
    assert abs(total - bars * beats) < 1e-6, (total, bars * beats)
    s = Score(bank, bars * beats, t["bpm"], seed)
    half = bars // 2 if bars <= 16 else 8
    s.part("lead", -21)
    sing(s, "lead", t["lead"][0], notes, beats, 0.55, bars=(0, half))
    sing(s, "lead", t["lead"][1], notes, beats, 0.55, bars=(half, half * 2))
    if bars > 16:
        sing(s, "lead", t["lead"][0], notes, beats, 0.6, bars=(half * 2, bars))
        s.part("echo", -29)  # a second voice joins an octave lower
        sing(s, "echo", "cellos", notes, beats, 0.45, shift=-12, bars=(half * 2, bars))
    s.part("pad", -28)
    s.part("bass", -29)
    s.part("arp", -25)
    voices = voicings(chords)
    for bar, n in spans(chords):
        v = 0.36 + swell(bar)
        for inst, p in zip(("violins", "violins", "violas", "cellos"), voices[bar]):
            s.play("pad", inst, p, bar * beats, n * beats * 0.98, v, human=0.02)
    for bar, name in enumerate(chords):
        root, pcs = chord(name)
        low = near(root, 38)
        s.play("bass", "cello_pizzicato", low, bar * beats, 1, 0.6)
        s.play("bass", "basses", low - 12 if low >= 43 else low, bar * beats, beats * 0.9, 0.35)
        if beats == 4:
            s.play("bass", "cello_pizzicato", near(pcs[2], 38), bar * beats + 2, 1, 0.4)
        base = near(root, 50)
        tones = sorted([base, near(pcs[1], base), near(pcs[2], base)])
        tones = [tones[0], tones[1], tones[2], tones[0] + 12, tones[1] + 12, tones[2] + 12]
        step = beats / len(t["arpeggio"])
        for i, c in enumerate(t["arpeggio"]):
            if c != ".":
                s.play("arp", t["arp"], tones[int(c)] + (12 if t["arp"] == "pizzicato" else 0), (bar + i / len(t["arpeggio"])) * beats, step,
                       0.62 if i == 0 else 0.45 + swell(bar))
        if t.get("sparkle"):
            s.part("sparkle", -31)
            for k, i in enumerate((0, 1.5, 2.5, 3) if bar % 2 else (0.5, 2)):
                s.play("sparkle", "glock", near(pcs[(k + bar) % 3], 79 if k % 2 else 86), bar * beats + i, 2, 0.4)
        if t.get("hand"):
            s.part("hand", -33)
            for i, c in enumerate(t["hand"]):
                if c != ".":
                    s.play("hand", "giant", 5, (bar + i / len(t["hand"])) * beats, 1, int(c) / 9 * 0.45)
    return s.mixdown(-20.5, wet=0.4, high=3.0)


def battle(bank, t, seed):
    chords, beats = t["chords"].split(), t["beats"]
    notes, _ = tune(t["melody"])
    bars = len(chords)
    s = Score(bank, bars * beats, t["bpm"], seed)
    last = bars - 8 if bars > 16 else 8  # the climax
    s.part("brass", -20)
    sing(s, "brass", "horns", notes, beats, 0.72, shift=-12)
    sing(s, "brass", "trumpets", notes, beats, 0.6, shift=-12, bars=(last, bars))
    s.part("strings", -23)
    sing(s, "strings", "violins", notes, beats, 0.75, bars=(bars // 3 if bars > 16 else 4, bars))
    s.part("low", -24)
    s.part("ostinato", -22)
    s.part("violins", -24)
    s.part("chords", -27)
    voices = voicings(chords)
    for bar, n in spans(chords):
        for inst, p in zip(("violas", "violas", "cellos"), voices[bar][1:]):
            s.play("chords", inst, p, bar * beats, n * beats * 0.98, 0.6 + swell(bar), human=0.015)
        if bar >= last:
            for p in voices[bar][2:]:
                s.play("chords", "trombones", p, bar * beats, n * beats * 0.95, 0.4, human=0.01)
    for bar, name in enumerate(chords):
        root, pcs = chord(name)
        low = near(root, 36)
        s.play("low", "basses", low if low < 43 else low - 12, bar * beats, beats * 0.95, 0.8)
        s.play("low", "cellos", low, bar * beats, beats * 0.95, 0.7)
        tones = [low, near(pcs[2], low), low + 12, near(pcs[1], low + 12)]
        for i, c in enumerate(t["cello"]):
            if c != ".":
                strong = i % 4 == 0 if beats == 4 else i % 6 == 0
                s.play("ostinato", "cello_spiccato", tones[int(c)], (bar + i / len(t["cello"])) * beats, 0.5, 0.85 if strong else 0.6, human=0.004)
        top = sorted(near(p, 62) for p in pcs)
        for i, c in enumerate(t["violin"]):
            if c != ".":
                s.play("violins", "spiccato", top[int(c)], (bar + i / len(t["violin"])) * beats, 0.5, 0.7 if i % 4 == 0 else 0.55, human=0.004)
        for drum, level, inst, tune_ in (("giant", -20, "giant", 0), ("bass", -22, "bass_drum", 0), ("tenor", -26, "tenor", 0),
                                         ("snare", -26, "snare", 0), ("sticks", -28, "sticks", 5), ("rim", -26, "rim", 0)):
            pat = t["drums"].get(drum)
            if not pat:
                continue
            s.part(drum, level)
            if drum in ("giant", "tenor"):
                pat = fill(pat, bar, bars)
            for i, c in enumerate(pat):
                if c != ".":
                    who = "tenor_high" if drum == "tenor" and i % 3 == 1 else inst
                    s.play(drum, who, tune_, (bar + i / len(pat)) * beats, 1, int(c) / 9 * 0.95, human=0.004)
    s.part("metal", -30)
    for bar in range(0, bars, 8):
        s.play("metal", "clash", 0, bar * beats, 4, 0.5 if bar else 0.75)
        roll(s, "metal", bar * beats, 0.7)
    return s.mixdown(-16.5, wet=0.3, high=6.0, presence=3.5)


def roll(s, part, beat, vel, seconds=2.6):
    """A cymbal roll that peaks exactly on [beat]."""
    x = s.bank["swell"].layers[0][0]
    env = np.convolve(np.abs(x).max(axis=1)[::50], np.ones(80) / 80, "same")
    peak = int(np.argmax(env)) * 50
    a = max(0, peak - int(seconds * SR))
    y = x[a:peak + int(0.5 * SR)].copy()
    k = min(peak - a, len(y))
    y[:k] *= (np.linspace(0, 1, k) ** 2)[:, None]
    y[-int(0.45 * SR):] *= np.linspace(1, 0, int(0.45 * SR))[:, None]
    s.parts[part].add(y * vel, beat * s.spb - k / SR, 1.0, 0.0, 0.3)


def boss(bank, t, seed):
    chords, beats = t["chords"].split(), t["beats"]
    bars = len(chords)
    s = Score(bank, bars * beats, t["bpm"], seed)
    s.part("timpani", -20)
    s.part("low brass", -20)
    s.part("tremolo", -25)
    s.part("drums", -22)
    s.part("metal", -27)
    s.part("stabs", -24)
    groove = "9..7..8." * 2 if beats == 4 else "9..7..8..77."
    pulse = "9.....7.8..." + "5.7." if beats == 4 else "9.....8..7.."
    for bar, name in enumerate(chords):
        root, pcs = chord(name)
        low, steps = near(root, 40), beats * 4
        drum = near(root, 41)
        for i, c in enumerate(groove):
            if c != ".":
                s.play("timpani", "timpani", drum if i < steps * 0.7 else near(pcs[2], 41), bar * beats + i / 4, 1, int(c) / 9 * 0.95, human=0.004)
        if bar % 4 == 3:  # roll into the next phrase
            for k in range(8):
                s.play("timpani", "timpani", drum, (bar + 1) * beats - 1 + k / 8, 0.5, 0.4 + 0.06 * k, human=0.003)
        for i, c in enumerate(pulse):
            if c != ".":
                s.play("low brass", "trombones", low, bar * beats + i / 4, 0.42, int(c) / 9 * 0.95, human=0.005)
                s.play("low brass", "tuba", low - 12 if low >= 46 else low, bar * beats + i / 4, 0.42, int(c) / 9 * 0.9, human=0.005)
        for p in (near(pcs[0], 74), near(pcs[1], 74)):
            s.play("tremolo", "tremolo", p, bar * beats, beats * 0.99, 0.55 + 0.1 * (bar % 4))
        for k in range(beats * 4):
            s.play("drums", "tenor" if k % 4 < 2 else "tenor_high", 0, bar * beats + k / 4, 0.5, 0.85 if k % (beats * 2) == 0 else 0.35 + 0.1 * (k % 2), human=0.004)
        s.play("drums", "bass_drum", -2, bar * beats, 2, 0.95)
        if bar % 2 == 1:  # short brass answers
            for i in (beats - 1.5, beats - 1):
                for p in (near(pcs[0], 58), near(pcs[1], 58), near(pcs[2], 58)):
                    s.play("stabs", "horns_short", p, bar * beats + i, 0.4, 0.9, human=0.004)
                    s.play("stabs", "trumpets_short", p + 12 if p < 62 else p, bar * beats + i, 0.4, 0.6, human=0.004)
        if bar % 8 == 0:
            s.play("metal", "gong", 0, bar * beats, 8, 0.7)
        if bar % 4 == 0:
            roll(s, "metal", bar * beats, 0.8, 2.0)
    return s.mixdown(-18.5, wet=0.3, high=6.0, presence=3.5)


def menu(bank, seed):
    """The main theme as an overture: a lone horn, then the strings, then everybody."""
    t = THEMES["meadow"]
    chords, beats, bars = t["chords"].split(), 4, 24
    notes, _ = tune(t["melody"])
    s = Score(bank, bars * beats, 96, seed)
    for name, level in dict(lead=-20, pad=-26, bass=-26, arp=-26, brass=-21, drums=-24, march=-30, metal=-30).items():
        s.part(name, level)
    sing(s, "lead", "horns", notes, beats, 0.45, shift=-12, bars=(0, 8))
    sing(s, "lead", "flute", notes, beats, 0.45, bars=(4, 8))
    sing(s, "lead", "violins", notes, beats, 0.65, bars=(8, 24))
    sing(s, "lead", "cellos", notes, beats, 0.55, shift=-12, bars=(8, 16))
    sing(s, "brass", "horns", notes, beats, 0.7, shift=-12, bars=(16, 24))
    sing(s, "brass", "trumpets", notes, beats, 0.6, shift=-12, bars=(16, 22))
    voices = voicings(chords)
    for bar, n in spans(chords):
        grow = 0.32 + 0.015 * bar
        for inst, p in zip(("violins", "violas", "violas", "cellos"), voices[bar]):
            s.play("pad", inst, p, bar * beats, n * beats * 0.98, grow + swell(bar), human=0.02)
        if bar >= 16:
            for p in voices[bar][1:]:
                s.play("pad", "trombones", p, bar * beats, n * beats * 0.95, 0.35)
    for bar, name in enumerate(chords):
        root, pcs = chord(name)
        low = near(root, 38)
        s.play("bass", "basses", low if low < 43 else low - 12, bar * beats, beats * 0.95, 0.4 + 0.015 * bar)
        s.play("bass", "cello_pizzicato", low, bar * beats, 1, 0.6)
        if bar >= 16:
            s.play("bass", "tuba", low, bar * beats, beats * 0.9, 0.4)
        base = near(root, 50)
        tones = sorted([base, near(pcs[1], base), near(pcs[2], base)])
        tones += [p + 12 for p in tones]
        for i, k in enumerate((0, 2, 3, 4, 5, 4, 3, 2)):
            s.play("arp", "harp", tones[k], bar * beats + i / 2, 0.5, 0.6 if i == 0 else 0.45)
        if bar >= 8:
            for i, c in enumerate("7.......5...3.4." if bar < 16 else fill("9..5..7.8...7.5.", bar, bars)):
                if c != ".":
                    s.play("drums", "giant", 0, bar * beats + i / 4, 1, int(c) / 9 * (0.55 if bar < 16 else 0.8), human=0.004)
        if bar >= 16:
            s.play("drums", "bass_drum", 0, bar * beats, 2, 0.7)
            for i, c in enumerate("6.446.4.6.446.44"):
                if c != ".":
                    s.play("march", "snare", 0, bar * beats + i / 4, 1, int(c) / 9 * 0.8, human=0.004)
    for bar in (8, 16):
        roll(s, "metal", bar * beats, 0.8, 3.0)
        s.play("metal", "clash" if bar == 16 else "cymbal", 0, bar * beats, 4, 0.7)
    return s.mixdown(-18.5, wet=0.4, high=4.0, presence=2.0)


def main():
    bank, out, only = Bank(sys.argv[1]), sys.argv[2], sys.argv[3:]
    jobs = [("menu", lambda: menu(bank, 900))]
    for i, (name, t) in enumerate(THEMES.items()):
        for j, (stem, make) in enumerate((("calm", calm), ("battle", battle), ("boss", boss))):
            jobs.append((f"{name}_{stem}", lambda make=make, t=t, s=100 * i + 30 * j: make(bank, t, s)))
    for name, make in jobs:
        if only and name.split("_")[0] not in only and name not in only:
            continue
        x = make()
        # A few spare frames: the encoder may bend the very end, the game loops before it.
        write_wav(os.path.join(out, f"{name}.wav"), np.concatenate([x, x[:4096]]))
        print(f"{name:14s} {len(x):8d} frames {len(x) / SR:5.1f} s  loudness {loudness(x):6.1f} dB  peak {np.abs(x).max():.2f}", flush=True)


if __name__ == "__main__":
    main()
