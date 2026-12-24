#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""app/loader/tube.h: one triode, 48 x 62 points of 16 colours, each colour cold and hot: the start and the update screen mix the two."""
import math, cairocffi as C, numpy as np
from pathlib import Path
W, H, S = 48, 62, 8
def draw(hot):
    s = C.ImageSurface(C.FORMAT_RGB24, W * S, H * S); c = C.Context(s); c.scale(S, S); c.set_source_rgb(.016, .016, .02); c.paint()
    def lin(x0, y0, x1, y1, *st):
        g = C.LinearGradient(x0, y0, x1, y1)
        for o, r, gg, b, a in st: g.add_color_stop_rgba(o, r, gg, b, a)
        return g
    if hot:
        g = C.RadialGradient(24, 38, 0, 24, 38, 27); g.add_color_stop_rgba(0, 1, .5, .14, .75); g.add_color_stop_rgba(.55, .9, .28, .05, .30); g.add_color_stop_rgba(1, .5, .1, 0, 0); c.set_source(g); c.paint()
    # pins' base, mica plates, the two halves of the anode, the heater between and behind them
    for x in (8.5, 27.5):
        k = (.42, .30, .22) if hot else (.33, .34, .36)
        c.rectangle(x, 25, 12, 26); c.set_source(lin(x, 0, x + 12, 0, (0, k[0] * .5, k[1] * .5, k[2] * .5, 1), (.45, *k, 1), (1, k[0] * .4, k[1] * .4, k[2] * .4, 1))); c.fill()
        for y in range(4): c.rectangle(x + 3.5, 28 + y * 5.6, 5, 3.2); c.set_source_rgb(*((1, .62, .22) if hot else (.05, .05, .06))); c.fill()
    c.rectangle(21.6, 24, 4.8, 28); c.set_source_rgb(*((1, .55, .16) if hot else (.10, .07, .06))); c.fill()
    c.rectangle(23, 23, 2, 30); c.set_source_rgb(*((1, .96, .78) if hot else (.22, .13, .09))); c.fill()
    for y in (22, 51): c.rectangle(6, y, 36, 2.2); c.set_source_rgb(*((.86, .66, .44) if hot else (.52, .51, .47))); c.fill()
    # the bulb: its edge catches the light, silver getter on top
    def bulb(): c.new_path(); c.move_to(3, 62); c.line_to(3, 19); c.curve_to(3, 9, 11, 7, 20, 5.6); c.curve_to(22, 5, 22, 2, 24, 1.5); c.curve_to(26, 2, 26, 5, 28, 5.6); c.curve_to(37, 7, 45, 9, 45, 19); c.line_to(45, 62)
    bulb(); c.set_source(lin(0, 4, 0, 22, (0, .70, .73, .78, .95), (.6, .36, .38, .42, .55), (1, .3, .3, .3, 0))); c.fill()
    bulb(); c.set_source(lin(3, 0, 45, 0, (0, .85, .9, 1, .5), (.13, .85, .9, 1, .10), (.8, .85, .9, 1, .03), (1, .85, .9, 1, .38))); c.fill()
    bulb(); c.set_line_width(1); c.set_source_rgba(.86, .9, .96, .6); c.stroke()
    c.rectangle(6.4, 17, 1.7, 34); c.set_source_rgba(1, 1, 1, .5); c.fill()
    a = np.frombuffer(s.get_data(), np.uint8).reshape(H * S, s.get_stride(), order="C")[:, :W * S * 4].reshape(H, S, W, S, 4).mean((1, 3))[:, :, 2::-1]
    return a
a, b = draw(0), draw(1); v = np.concatenate([a, b], 2).reshape(-1, 6)
rng = np.random.default_rng(4); k = v[rng.choice(len(v), 16, False)]; k[0] = v[0]
for _ in range(60):
    d = ((v[:, None] - k[None]) ** 2).sum(2); q = d.argmin(1)
    for i in range(16):
        if (q == i).any(): k[i] = v[q == i].mean(0)
        else: k[i] = v[d.min(1).argmax()]
q = ((v[:, None] - k[None]) ** 2).sum(2).argmin(1); o = q[0::2] << 4 | q[1::2]
L = ["/* SPDX-License-Identifier: MPL-2.0 */", "/* made by tools/make_tube.py: a triode, two points a byte; its 16 colours cold and hot, r g b */", f"#define TUBE_W {W}u", f"#define TUBE_H {H}u",
     "static const uint8_t TUBE_RGB[16][6] = {" + ", ".join("{" + ", ".join(str(int(round(x))) for x in r) + "}" for r in k) + "};", f"static const uint8_t TUBE_PX[{len(o)}] = {{"]
L += ["    " + ", ".join(str(x) for x in o[i:i + 32]) + "," for i in range(0, len(o), 32)] + ["};"]
(Path(__file__).resolve().parent.parent / "loader/tube.h").write_text("\n".join(L) + "\n")
if __name__ == "__main__":
    import sys
    if len(sys.argv) > 1:
        from PIL import Image
        r = k[q].reshape(H, W, 6); Image.fromarray(np.concatenate([a, b, r[:, :, :3], r[:, :, 3:], r[:, :, :3] * .5 + r[:, :, 3:] * .5], 1).astype("u1")).resize((W * 5 * 5, H * 5), 0).save(sys.argv[1])
