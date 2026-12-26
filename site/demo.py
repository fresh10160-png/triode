#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""The front page's twelve patterns, played by the whole firmware in fm1-base's simulator and taken from its USB (after ./build.sh --host):
  site/demo.py OUT.mp3      also writes site/demo.json: number and name, what it is and its tempo"""
import json, subprocess, sys, tempfile
from pathlib import Path
import numpy as np, soundfile
HERE = Path(__file__).resolve().parent; HOST = HERE.parent / "app/build/host/triode_host"; FS = 44100; LEN, FADE = int(7.8 * FS), 6000      # index.html's SEG
W = [("LowGlow1", "DEEP HOUSE"), ("Downtown", "SLOW, DARK"), ("DeepDub", "DUB TECHNO"), ("WestSide", "WEST COAST"), ("Chamber", "R&B"), ("Breaker", "BREAKS"),
     ("Basement", "GARAGE"), ("LoFi Tea", "LO-FI"), ("Jungle 1", "JUNGLE"), ("SoulChop", "BOOM BAP"), ("Trap 808", "TRAP"), ("AfroPerc", "AFRO HOUSE")]
sx = lambda *b: "sysex F07D5452" + "".join("%02X" % v for v in b) + "F7"
def run(d, n):
    c = ["wait 2500", sx(0x10), "wait 500", sx(0x12, n >> 7, n & 127), "wait 1500", "usb_rec o.wav", sx(0x11, 1), "wait 8200", "usb_recstop", "wait 20", "sysex_out"]
    r = subprocess.run([str(HOST), "/dev/stdin", d], input="\n".join(c) + "\n", capture_output=True, text=True, cwd=d); return soundfile.read(d + "/o.wav")[0], r.stdout
names = json.loads(subprocess.run([sys.executable, str(HERE.parent / "app/tools/names.py")], capture_output=True, text=True, check=True).stdout); out = []; js = []
with tempfile.TemporaryDirectory() as d:
    for n, what in W:
        k = [x[0] for x in names].index(n); x, _ = run(d, k); i = int(np.argmax(np.abs(x).max(1) > .01)); i = max(0, i - 200); x = x[i:i + LEN + FADE].copy(); assert len(x) == LEN + FADE and np.abs(x).max() > .1, n
        x[-FADE:] *= np.linspace(1, 0, FADE)[:, None] ** 2; x[:100] *= np.linspace(0, 1, 100)[:, None]; out.append(x); js.append(["A%02d %s" % (k + 1, n), "%s, %d" % (what, round(names[k][1]))])
y = np.concatenate(out); y *= .95 / np.abs(y).max()
subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(FS), "-ac", "2", "-i", "-", "-b:a", "192k", sys.argv[1]], input=y.astype("<f4").tobytes(), check=True)
(HERE / "demo.json").write_text(json.dumps(js)); print(js)
