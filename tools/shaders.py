"""Fetches the compiled shaders from a device into app/src/main/assets/shaders.

The app compiles every shader it has no matching file for and keeps the result in its cache. So after a change in
engine/Shaders.kt (or a new Filament): install the DEBUG build, start it, wait for the main menu, then run

    python tools/shaders.py [device serial]

and build again. Files of older shaders are removed. Unit test: ShadersTest.
"""
import os
import re
import subprocess
import sys

APP = "com.marian1x.agesofsiege"
HERE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "shaders")
adb = [os.path.join(os.environ.get("ANDROID_HOME") or os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk"), "platform-tools", "adb")]
if len(sys.argv) > 1:
    adb += ["-s", sys.argv[1]]


def run(*args):
    return subprocess.run(adb + ["exec-out", "run-as", APP, *args], check=True, capture_output=True).stdout


names = [n for n in run("ls", "cache/shaders").decode().split() if re.fullmatch(r"\w+-[0-9a-f]{10}\.filamat", n)]
os.makedirs(HERE, exist_ok=True)
for name in names:
    data = run("cat", "cache/shaders/" + name)
    for old in os.listdir(HERE):
        if old.rsplit("-", 1)[0] == name.rsplit("-", 1)[0]:
            os.remove(os.path.join(HERE, old))
    with open(os.path.join(HERE, name), "wb") as f:
        f.write(data)
    print(f"{name}  {len(data) / 1024:.0f} KB")
print(len(names), "shaders fetched")
