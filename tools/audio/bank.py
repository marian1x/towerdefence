"""The players of the orchestra: which samples they use, where they sit and how much hall they get."""
import glob
import os
from functools import lru_cache

from orchestra import Drum, Instrument, Kettles, bell, highpass

N = r"(?P<note>[A-G]#?-?\d)"


class Bank:
    def __init__(self, root):
        self.root = root

    def _dir(self, *p):
        return os.path.join(self.root, *p)

    @lru_cache(None)
    def __getitem__(self, name):
        return getattr(self, name)()

    # -- strings (left to right: violins, violas, cellos, basses)
    def violins(self):
        return Instrument(self._dir("Strings", "Violin Section", "susVib"), rf"VlnEns_susVib_{N}_v(?P<layer>\d)\.wav",
                          True, pan=-0.45, send=0.45, early=0.05, release=0.35, tone=lambda x: bell(x, 3200, -2.5, 0.8))

    def tremolo(self):
        return Instrument(self._dir("Strings", "Violin Section", "Trem"), rf"VlnEns_Trem_{N}_v(?P<layer>\d)\.wav",
                          True, pan=-0.4, send=0.5, early=0.04, release=0.3)

    def spiccato(self):
        return Instrument(self._dir("Strings", "Violin Section", "Spic"), rf"VlnEns_Spic_{N}_v(?P<layer>\d)_rr\d\.wav",
                          False, pan=-0.4, send=0.3, early=0.01)

    def pizzicato(self):
        return Instrument(self._dir("Strings", "Violin Section", "Pizz"), rf"VlnEns_Pizz_{N}_v(?P<layer>\d)_rr\d\.wav",
                          False, pan=-0.35, send=0.4)

    def violas(self):
        return Instrument(self._dir("Strings", "Viola Section", "susvib"), rf"ViolaEns_susvib_{N}_v(?P<layer>\d)_1\.wav",
                          True, pan=0.15, send=0.45, early=0.05, release=0.35)

    def cellos(self):
        return Instrument(self._dir("Strings", "Cello Section", "susvib"), rf"susvib_{N}_v(?P<layer>\d)_1\.wav",
                          True, pan=0.35, send=0.4, early=0.05, release=0.35)

    def cello_spiccato(self):
        return Instrument(self._dir("Strings", "Cello Section", "spic"), rf"spic_{N}_v(?P<layer>\d)_RR\d\.wav",
                          False, pan=0.3, send=0.28, early=0.01)

    def cello_pizzicato(self):
        return Instrument(self._dir("Strings", "Cello Section", "pizzT"), rf"pizzT_{N}_v(?P<layer>\d)_RR\d\.wav",
                          False, pan=0.3, send=0.35)

    def basses(self):
        return Instrument(self._dir("Strings", "Solo Contrabass", "SusVib"), rf"BKCtbss_SusVib_{N}_v(?P<layer>\d)_rr1\.wav",
                          True, pan=0.4, send=0.25, early=0.05, release=0.25, width=0.6)

    def harp(self):
        return Instrument(self._dir("Strings", "Harp"), rf"KSHarp_{N}_\w+\.wav", False, pan=-0.25, send=0.45, octave=0)

    # -- woodwinds
    def flute(self):
        return Instrument(self._dir("Woodwinds", "Flute", "susvib"), rf"LDFlute_susvib_{N}_v(?P<layer>\d)_\d\.wav",
                          True, pan=-0.1, send=0.6, early=0.03, release=0.2, width=0.6)

    def oboe(self):
        return Instrument(self._dir("Woodwinds", "Oboe", "Vib"), rf"Oboe_Vib_{N}_v(?P<layer>\d)_Main\.wav",
                          True, pan=0.1, send=0.6, early=0.03, release=0.18, width=0.6, tone=lambda x: bell(x, 2800, -3, 0.8))

    # -- brass
    def horns(self):
        return Instrument(self._dir("Brass", "F Horn", "sus"), rf"MOHorn_sus_{N}_v(?P<layer>\d)_1\.wav",
                          True, pan=-0.2, send=0.6, early=0.03, release=0.25)

    def horns_short(self):
        return Instrument(self._dir("Brass", "F Horn", "stac"), rf"MOHorn_stac_{N}_v(?P<layer>\d)_rr\d\.wav",
                          False, pan=-0.2, send=0.5)

    def trumpets(self):
        return Instrument(self._dir("Brass", "Trumpet", "sus"), rf"Sum_SHTrumpet_sus_{N}_v(?P<layer>\d)_rr1\.wav",
                          True, pan=0.2, send=0.5, early=0.02, release=0.2, tone=lambda x: bell(x, 3500, -3, 0.9))

    def trumpets_short(self):
        return Instrument(self._dir("Brass", "Trumpet", "stac"), rf"Sum_SHTrumpet_stac_{N}_v(?P<layer>\d)_rr\d\.wav",
                          False, pan=0.2, send=0.45)

    def trombones(self):
        return Instrument(self._dir("Brass", "Tenor Trombone", "sus"), rf"tenortbn_sus_{N}_v(?P<layer>\d)_1\.wav",
                          True, pan=0.3, send=0.45, early=0.02, release=0.2)

    def tuba(self):
        return Instrument(self._dir("Brass", "Tuba", "sus"), rf"Tuba3_sus_{N}_v(?P<layer>\d)_rr1_Mid\.wav",
                          True, pan=0.4, send=0.35, early=0.02, release=0.2, width=0.7)

    # -- pitched percussion
    def glock(self):
        return Instrument(self._dir("Percussion", "Glock"), rf"glock_medium_{N}\.wav", False, pan=-0.3, send=0.6)

    # -- drums, soft to loud
    def _hits(self, *patterns, base=("VSCO 1 Percussion", "drums")):
        return [sorted(f for q in p.split("|") for f in glob.glob(self._dir(*base, q))) for p in patterns]

    def timpani(self):
        def drum(n):
            return Drum(self._hits(f"Timpani{n}_Hit_v1_*", f"Timpani{n}_Hit_v3_*", f"Timpani{n}_Hit_v[34]_*", base=("Percussion", "Timpani")))
        return Kettles([(41.45, drum(1)), (46.8, drum(2)), (49.5, drum(3)), (52.4, drum(4))])

    def bass_drum(self):
        return Drum(self._hits("bass/bdrum_mp_*", "bass/bdrum_f_*", "bass/bdrum_ff_*", "bass/bdrum_fff_*"), send=0.35, cut=2.2)

    def giant(self):
        g = "other/ethnic/giant/"
        return Drum(self._hits(g + "hand/*hit_mp_*", g + "hand/*hit_f_*", g + "mallet/*_f_*|" + g + "hand/*hit_ff_*", g + "mallet/*_ff_*|" + g + "sticks/*_fff_*"),
                    pan=-0.15, send=0.4, tone=lambda x: bell(x, 90, 4, 0.9))

    def sticks(self):
        g = "other/ethnic/giant/"
        return Drum(self._hits(g + "sticks/*_p_*", g + "sticks/*_m*", g + "sticks/*_f_*", g + "sticks/*_fff_*"), pan=0.25, send=0.35)

    def rim(self):
        return Drum(self._hits("other/ethnic/giant/*rimshot*"), pan=0.35, send=0.4)

    def tenor(self):
        t = "tenor/tenor_lower/tenor_"
        return Drum(self._hits(t + "mp_*", t + "mf_*", t + "f_*", t + "ff_*", t + "fff_*"), pan=0.35, send=0.35)

    def tenor_high(self):
        t = "tenor/tenor_higher/tenorH_"
        return Drum(self._hits(t + "p_*", t + "mf_*", t + "f_*", t + "ff_*", t + "fff_*"), pan=-0.35, send=0.35)

    def snare(self):
        s = "snare/drum2/snare2_"
        return Drum(self._hits(s + "p_*", s + "mp_*", s + "mf_*", s + "f_*", s + "ff_*"), pan=0.1, send=0.3,
                    tone=lambda x: highpass(x, 140))

    def clash(self):
        return Drum(self._hits("clash/crash_hit_mp_*", "clash/crash_hit_ff_loose*", "clash/crash_hit_fff_loose*", base=("VSCO 1 Percussion", "varMetal", "Cymbals")),
                    pan=0.1, send=0.35, cut=4, tone=lambda x: bell(x, 5000, -4, 1.2))

    def swell(self):
        return Drum(self._hits("susp/*roll2_cresc*", base=("VSCO 1 Percussion", "varMetal", "Cymbals")), send=0.35)

    def cymbal(self):
        return Drum(self._hits("susp/*softmall_mp*", "susp/*softmall_f.*", "susp/*softmall_ff.*", base=("VSCO 1 Percussion", "varMetal", "Cymbals")),
                    pan=-0.15, send=0.35, cut=4)

    def gong(self):
        return Drum(self._hits("gong_hit_p.*", "gong_hit_mf.*", "gong_hit_f.*", "gong_hit_ff.*", base=("VSCO 1 Percussion", "varMetal", "Gong")),
                    pan=0, send=0.3, cut=7)
