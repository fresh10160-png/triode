#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""app/loader/tube.h: one tube, 48 x 62 points of 16 colours, each colour cold and hot: the start and the update screen mix the two.
From tube-cold.png and tube-hot.png beside this file, which art/tube/pictures.py makes of the tube modelled there. With an argument: a picture of cold, half and hot."""
import sys, numpy as np
from pathlib import Path
from PIL import Image
HERE = Path(__file__).resolve().parent; W, H = 48, 62
def points(n):                                  # made small, then a little sharper
    a = np.asarray(Image.open(HERE / n).convert("RGB"), np.float32) / 255; S = a.shape[0] // H; a = a.reshape(H, S, W, S, 3).mean((1, 3))
    p = np.pad(a, ((1, 1), (1, 1), (0, 0)), "edge"); m = (p[:-2, 1:-1] + p[2:, 1:-1] + p[1:-1, :-2] + p[1:-1, 2:]) / 4; return np.clip(a + .35 * (a - m), 0, 1) * 255
a, b = points("tube-cold.png"), points("tube-hot.png"); v = np.concatenate([a, b], 2).reshape(-1, 6); best = None
for seed in range(12):                           # sixteen pairs of colours, the best of twelve tries
    rng = np.random.default_rng(seed); k = [v[0]]
    while len(k) < 16: d = np.min([((v - q) ** 2).sum(1) for q in k], 0); k.append(v[rng.choice(len(v), p=d / d.sum())])
    k = np.array(k)
    for _ in range(60):
        d = ((v[:, None] - k[None]) ** 2).sum(2); q = d.argmin(1)
        for i in range(16): k[i] = v[q == i].mean(0) if (q == i).any() else v[d.min(1).argmax()]
    e = ((v - k[q]) ** 2).sum()
    if best is None or e < best[0]: best = e, k
k = best[1][np.argsort(best[1].sum(1))]; q = ((v[:, None] - k[None]) ** 2).sum(2).argmin(1); o = q[0::2] << 4 | q[1::2]
L = ["/* SPDX-License-Identifier: MPL-2.0 */", "/* made by tools/make_tube.py: a tube, two points a byte; its 16 colours cold and hot, r g b */", f"#define TUBE_W {W}u", f"#define TUBE_H {H}u",
     "static const uint8_t TUBE_RGB[16][6] = {" + ", ".join("{" + ", ".join(str(int(round(x))) for x in r) + "}" for r in k) + "};", f"static const uint8_t TUBE_PX[{len(o)}] = {{"]
L += ["    " + ", ".join(str(x) for x in o[i:i + 32]) + "," for i in range(0, len(o), 32)] + ["};"]
(HERE.parent / "loader/tube.h").write_text("\n".join(L) + "\n")
if len(sys.argv) > 1: Image.fromarray(np.hstack([(k[q, :3] * (1 - h) + k[q, 3:] * h).reshape(H, W, 3) for h in (0, .5, 1)]).astype(np.uint8)).save(sys.argv[1])
