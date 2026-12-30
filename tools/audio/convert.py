"""Converts sound files with Blender's audio library (no other encoder is needed).

blender --background --factory-startup --python convert.py -- wav <folder with ogg files> <output folder>
blender --background --factory-startup --python convert.py -- ogg <folder with wav files> <output folder> <bitrate>
"""
import os
import sys
import wave

import aud
import numpy as np

mode, src, dst = sys.argv[sys.argv.index("--") + 1:][:3]
rate = int(sys.argv[-1]) if mode == "ogg" else 0
os.makedirs(dst, exist_ok=True)
for folder, _, files in os.walk(src):
    for f in sorted(files):
        name, ext = os.path.splitext(f)
        if ext != (".ogg" if mode == "wav" else ".wav"):
            continue
        sound = aud.Sound.file(os.path.join(folder, f))
        out = os.path.join(dst, name + "." + mode)
        channels = sound.specs[1]
        if mode == "wav":
            if sound.specs[0] != 44100:
                sound = sound.resample(44100, 2)
            with wave.open(out, "wb") as w:
                w.setparams((channels, 2, 44100, 0, "NONE", ""))
                w.writeframes((np.clip(sound.data(), -1, 1) * 32767).astype("<i2").tobytes())
        else:
            bits = rate if channels == 2 else rate * 2 // 3
            sound.write(out, 44100, channels, aud.FORMAT_S16, aud.CONTAINER_OGG, aud.CODEC_VORBIS, bits)
print("converted", mode, len(os.listdir(dst)))
