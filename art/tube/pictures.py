#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""TRIODE's pictures of tubes, from tube3d.py's renders in out/ (one, pair and wide, each in room and glow):

  python pictures.py      the app's window and icon, the page's window, and tube-cold.png and tube-hot.png for app/tools/make_tube.py"""
import cv2, numpy as np
from pathlib import Path
from PIL import Image
HERE = Path(__file__).resolve().parent; ROOT = HERE.parent.parent; RES = ROOT / "android/app/src/main/res"
load = lambda n: np.load(HERE / "out" / f"{n}.npy").astype(np.float32)
DEEP = np.array([1, .70, .45], np.float32); EMBER = np.array([1, .20, .025], np.float32)          # what glows, and its light on what is behind it
lin = lambda h: np.array([((int(h[i:i + 2], 16) / 255 + .055) / 1.055) ** 2.4 for i in (0, 2, 4)], np.float32)
def spill(g, k):                                 # light that spills round what glows, in the lens
    h, w = g.shape[:2]; o = np.zeros_like(g)
    for q, a in ((.006, .5), (.02, .3), (.06, .2)):
        f = max(1, int(q * h / 3)); t = cv2.GaussianBlur(cv2.resize(g, (max(8, w // f), max(8, h // f)), interpolation=cv2.INTER_AREA), (0, 0), q * h / f); o += a * cv2.resize(t, (w, h), interpolation=cv2.INTER_CUBIC)
    return g + k * 4 * np.maximum(o, 0)
def film(x):                                     # linear light to a picture: it rolls off, and the brightest leans to white
    x = np.maximum(x, 0); l = x.max(-1, keepdims=True); d = np.clip((l - 1.2) / 9, 0, 1) ** .8 * .05; x = x * (1 - d) + l * d * np.array([1, .86, .60], np.float32); y = np.clip((x * (2.51 * x + .03)) / (x * (2.43 * x + .59) + .14), 0, 1); return np.where(y < .0031308, y * 12.92, 1.055 * y ** (1 / 2.4) - .055)
def unlit(r, g, s): return r * (1 - cv2.GaussianBlur(np.clip(g.max(-1) / 2.5, 0, 1), (0, 0), s)[..., None] * np.array([.55, .74, .84], np.float32))      # what will glow is dark and brown until then
def save(a, p, w=None, **k):
    if w: a = cv2.resize(a, (w, round(w * a.shape[0] / a.shape[1])), interpolation=cv2.INTER_AREA)
    p.parent.mkdir(parents=True, exist_ok=True); Image.fromarray((np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)).save(p, **k); print(p.relative_to(ROOT), p.stat().st_size)
def two(n, heat, room=1.35):                     # both tubes in front of their wall
    r, g = load(n + "-room")[..., :3], load(n + "-glow")[..., :3] * DEEP; return film((r if heat else unlit(r, g, 3)) * room + spill(g, .14) * heat)
U = 1000 / 5.5                                   # points a unit in the render of one tube, its middle at a height of 2.36
def one(S, k, x, y):                             # it alone at k times its size, that middle at x, y
    M = np.float32([[k, 0, x - 500 * k], [0, k, y - 500 * k]]); put = lambda a: cv2.warpAffine(cv2.GaussianBlur(a, (0, 0), .42 / k) if k < .77 else a, M, (S, S), flags=cv2.INTER_LINEAR)
    r, g = put(load("one-room")), put(load("one-glow")); return r[..., :3], np.clip(r[..., 3:], 0, 1), g[..., :3] * DEEP
def small(heat, w=40, S=496):                    # for 48 x 62 points, at eight times their size
    u = S / 62; r, a, g = one(S, w * u / (2 * U), 24 * u, (2.2 + 2.56 * w / 2) * u); yy, xx = np.mgrid[0:S, 0:S].astype(np.float32) / u; e = np.clip(np.minimum(xx, 48 - xx) / 9, 0, 1)[..., None]
    o = lin("040406") + EMBER * np.exp(-((xx - 24) / 19) ** 2 - ((yy - 40) / 30) ** 2)[..., None] * .10 * heat * e; o = o * (1 - a) + (r if heat else unlit(r, g, 2)) * 1.35; return film(o + (spill(g, .16) - g) * heat * e + g * heat)[:, :384]
def icon(S=1296, w=38, cy=73, x0=30, y0=25.5, x1=78, y1=84.5, rad=9, heat=.50):       # the panel's metal, its window, one tube; in 108ths, as Android measures icons
    yy, xx = np.mgrid[0:S, 0:S].astype(np.float32) / S * 108; at = lambda rx, ry: np.exp(-((xx - 54) / rx) ** 2 - ((yy - cy + ry * 0) / ry) ** 2)[..., None]
    n = cv2.GaussianBlur(np.random.default_rng(3).normal(0, 1, (S, S)).astype(np.float32), (0, 0), S / 700); o = lin("34568f") * ((1.30 - .75 * yy / 108 - .30 * xx / 108) * (1 + .11 * n))[..., None] * .92
    qx = np.abs(xx - (x0 + x1) / 2) - (x1 - x0) / 2 + rad; qy = np.abs(yy - (y0 + y1) / 2) - (y1 - y0) / 2 + rad; d = np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - rad; hole = np.clip(.5 - d * S / 108, 0, 1)[..., None]
    r, a, g = one(S, w / 108 * S / (2 * U), S / 2, cy / 108 * S); i = lin("060608") + EMBER * (at(w * .62, w * .95) * .08 + at(w * .35, w * .8) * .13); i = i * (1 - a) + r * 1.55 + spill(g, .17) * heat
    i *= (np.clip((yy - y0) / 9, 0, 1) ** .6 * .88 + .12)[..., None] * (np.clip(np.minimum(xx - x0, x1 - xx) / 5, 0, 1) ** .5 * .7 + .3)[..., None]
    ny = np.gradient(d, axis=0); ny /= np.abs(ny).max(); lip = np.exp(-((d - .75) / .62) ** 2)[..., None]         # the hole's edge: shade above, light below
    o = o * (1 - lip * .85) + lip * .85 * (lin("0b1732") * (.5 - .5 * ny)[..., None] + lin("b4cdf2") * (np.clip(.5 + .5 * ny, 0, 1) ** 2)[..., None]); o *= 1 - .55 * (np.exp(-np.maximum(d - 1.4, 0) / 2.2) * np.clip(-ny, 0, 1))[..., None]
    o += np.array([1, .33, .09], np.float32) * (np.exp(-np.maximum(d, 0) / 3.5) * np.clip(.35 + .65 * ny, 0, 1) * .13 * (d > 0))[..., None]; return film(o * (1 - hole) + i * hole)
if __name__ == "__main__":
    W = dict(quality=90, method=6)
    for n, h in (("warm", .10), ("hot", .50)): save(two("pair", h), RES / f"drawable-nodpi/tubes_{n}.webp", 640, **W)
    a = icon(); save(a, RES / "drawable-xxxhdpi/icon_bg.webp", 432, quality=94, method=6); save(a[216:1080, 216:1080], ROOT / "site/img/icon.png", 192)
    for n, h in (("cold", 0), ("hot", .50)): save(two("wide", h), ROOT / f"site/img/tubes-{n}.webp", 1100, **W)
    for n, h in (("cold", 0), ("hot", .42)): save(small(h), ROOT / f"app/tools/tube-{n}.png")
