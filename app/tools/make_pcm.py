#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""app/dsp/pcm.h: the 76 "sampled" waves of the PCM oscillators, none of them a sample: each is a set of 40 harmonics at
four moments, written here from how the instrument behaves, with an attack noise and a decay. Four are the drums."""
import math, os
N = 40
def lv(a): return 0 if a < 0.0011 else max(1, min(255, round(255 + 24 * math.log2(a))))
def roll(p, b=0.0): return [h ** -p * math.exp(-b * (h - 1)) for h in range(1, N + 1)]
def mul(a, b): return [x * y for x, y in zip(a, b)]
def pluck(pos, p=1.0, b=0.0): return mul([abs(math.sin(math.pi * h * pos)) for h in range(1, N + 1)], roll(p, b))
def res(c, w, g):   # a bump at harmonic c
    return [1 + g * math.exp(-((h - c) / w) ** 2) for h in range(1, N + 1)]
def bars(**k): return [k.get('h%d' % h, 0.0) for h in range(1, N + 1)]
def odd(a, e=0.05): return [x if i % 2 == 0 else x * e for i, x in enumerate(a)]
def fold(a, b, t): return [x + (y - x) * t for x, y in zip(a, b)]
S = []
def add(name, st, decay=0, sus=1, attack=0, noise=0, breath=0, vib=0, speed=36, chord=0):
    st = st if len(st) == 4 else [st[0]] * 4
    S.append((name, st, decay, sus, attack, noise, breath, vib, speed, chord))
def dying(a, b=(0, .06, .16, .35), lo=1.0): return [mul(a, [math.exp(-x * (h - 1)) for h in range(1, N + 1)]) for x in b]
piano = dying(mul(pluck(1 / 8, .75, .035), res(3, 2, .4)), (0, .03, .09, .2))
add('Piano', piano, 5, 0, 0, 30)
ep = [bars(h1=1, h2=.28, h3=.12, h4=.05, h7=.12, h14=.22, h15=.1), bars(h1=1, h2=.25, h3=.1, h4=.03, h14=.06), bars(h1=1, h2=.2, h3=.05), bars(h1=1, h2=.12, h3=.02)]
add('E.Piano', ep, 4, 0, 0, 10)
clav = dying(mul(pluck(1 / 6.3, .45, .02), res(6, 4, .7)), (0, .04, .1, .22)); add('Clav', clav, 8, 0, 0, 20)
horg = [bars(h1=1, h2=.75, h3=.55, h4=.3, h6=.34, h8=.12, h12=.08), bars(h1=1, h2=.7, h3=.32, h4=.16, h6=.1, h8=.05), bars(h1=1, h2=.66, h3=.2, h4=.1), bars(h1=1, h2=.66, h3=.2, h4=.1)]
add('HsOrgan', horg, 0, 1, 0, 14)
org = [bars(h1=1, h2=.9, h3=.75, h4=.55, h6=.4, h8=.5, h10=.15, h12=.18, h16=.3)] * 4; add('Organ', org, 0, 1, 0, 8, 0, 6)
add('Marimba', [bars(h1=1, h4=.5, h10=.3), bars(h1=1, h4=.12, h10=.02), bars(h1=1, h4=.02), bars(h1=1)], 22, 0, 0, 22)
add('Vibe', [bars(h1=1, h4=.42, h10=.2), bars(h1=1, h4=.25, h10=.04), bars(h1=1, h4=.12), bars(h1=1, h4=.05)], 5, 0, 0, 8)
add('Cymbell', [bars(h1=.7, h2=.3, h3=.55, h5=.6, h7=.5, h9=.45, h13=.4, h17=.3, h23=.25), bars(h1=.8, h3=.5, h5=.42, h7=.3, h9=.2, h13=.15), bars(h1=.9, h3=.4, h5=.25, h7=.1), bars(h1=1, h3=.3, h5=.1)], 7, 0, 0, 25)
add('Flute', [bars(h1=1, h2=.5, h3=.3, h4=.12, h5=.06)] + [bars(h1=1, h2=.32, h3=.14, h4=.05, h5=.02)] * 3, 0, 1, 20, 20, 26, 14)
sax = mul(roll(.75, .06), res(3, 2, 1.1)); add('AltoSax', [mul(sax, roll(.5))] + [sax] * 3, 0, 1, 14, 18, 12, 10)
tsax = mul(roll(.7, .07), res(4, 2.5, 1.4)); add('T.Sax', [mul(tsax, roll(.4))] + [tsax] * 3, 0, 1, 10, 24, 16, 8)
tp = mul(roll(.35, .11), res(5, 3, .6)); add('Trumpet', [mul(tp, roll(.9)), tp, tp, tp], 0, 1, 12, 10, 4, 8)
mt = mul(roll(.1, .07), res(8, 4, 2.2)); add('MuteTp', [mul(mt, roll(.6)), mt, mt, mt], 0, 1, 10, 12, 6, 8)
br = roll(.75, .05); add('BrassEns', [mul(br, roll(.8)), br, mul(br, roll(.1)), mul(br, roll(.1))], 0, 1, 16, 10, 4, 5)
ah = mul(roll(1.0, .03), [a + b for a, b in zip(res(3.2, 1.6, 2.2), res(11, 3, 1.2))]); add('VoiceAh', [ah] * 4, 0, 1, 40, 4, 16, 14)
ch = mul(roll(1.1, .03), [a + b for a, b in zip(res(2, 1.3, 1.6), res(10, 3, 1.6))]); add('Choir', [ch] * 4, 0, 1, 60, 2, 20, 10)
vw = mul(roll(.8, .02), [a + b for a, b in zip(res(2, 1, 2), res(8, 1.6, 3.4))]); add('VoiceWav', [vw] * 4, 0, 1)
vi = mul(roll(.85, .02), res(5, 3, .9)); add('Violin', [mul(vi, roll(.5))] + [vi] * 3, 0, 1, 30, 14, 5, 18)
st = roll(1.0, .03); add('Strings', [st] * 4, 0, 1, 70, 4, 8, 12)
add('Pizzicat', dying(pluck(1 / 7, .9, .05), (0, .2, .5, .9)), 30, 0, 0, 26)
add('F.Guitar', dying(pluck(1 / 5, .7, .03), (0, .04, .1, .2)), 7, 0, 0, 24)
add('A.Guitar', dying(mul(pluck(1 / 7, .55, .02), res(8, 6, .5)), (0, .05, .12, .25)), 7, 0, 0, 30)
add('MuteGtr', dying(pluck(1 / 9, .6, .05), (0, .15, .4, .8)), 34, 0, 0, 34)
add('FunkGtr', dying(mul(pluck(1 / 10, .3, .02), res(9, 4, .9)), (0, .05, .14, .3)), 16, 0, 0, 40)
add('Sitar', [mul(pluck(1 / 13, .2, .0), res(10 + 4 * k, 4, 1.2)) for k in (0, 1, 2, 1)], 6, 0, 0, 20)
add('A.Bass', dying(pluck(1 / 4, 1.25, .06), (0, .1, .25, .45)), 8, 0, 0, 20)
add('E.Bass', dying(pluck(1 / 5, .95, .06), (0, .06, .14, .3)), 5, 0, 0, 14)
add('HsBass', [bars(h1=1, h2=.8, h3=.5, h4=.4, h5=.2, h6=.2, h8=.12, h12=.1), bars(h1=1, h2=.6, h3=.2, h4=.12), bars(h1=1, h2=.45, h3=.08), bars(h1=1, h2=.3)], 9, 0, 0, 16)
add('PickBass', dying(pluck(1 / 9, .7, .04), (0, .05, .12, .25)), 6, 0, 0, 26)
add('SlapBass', dying(mul(pluck(1 / 11, .35, .01), res(12, 6, .8)), (0, .08, .2, .4)), 8, 0, 0, 36)
add('FMBass', [bars(h1=1, h2=.7, h3=.75, h4=.6, h5=.5, h6=.4, h7=.3, h8=.2, h9=.12), bars(h1=1, h2=.55, h3=.4, h4=.22, h5=.1), bars(h1=1, h2=.35, h3=.12), bars(h1=1, h2=.2)], 7, 0)
add('88Bass', [bars(h1=1, h2=.12, h3=.08)] + [bars(h1=1, h2=.05, h3=.03)] * 3, 4, 0, 0, 4)
sw = roll(1.0); add('BoostSaw', [mul(sw, res(1, 1.2, 1.2))])
add('SawSqMix', [[a + .8 * b for a, b in zip(sw, odd(roll(1.0), 0))]])
add('HPFSaw', [mul(sw, [h / (h + 7) * 5 for h in range(1, N + 1)])])
add('OctBass1', [[a + (.9 * sw[(h - 1) // 2] if h % 2 == 0 else 0) for h, a in enumerate(roll(1.1, .05), 1)]])
add('OctBass2', dying([a + (1.1 * sw[(h - 1) // 2] if h % 2 == 0 else 0) for h, a in enumerate(odd(roll(.9)), 1)], (0, .06, .15, .3)), 6, 0)
f5 = [(sw[h // 2 - 1] if h % 2 == 0 else 0) + (sw[h // 3 - 1] if h % 3 == 0 else 0) for h in range(1, N + 1)]; add('Saw5th', [f5])
sq = odd(roll(1.0), 0); add('Squ5th', [[(sq[h // 2 - 1] if h % 2 == 0 else 0) + (sq[h // 3 - 1] if h % 3 == 0 else 0) for h in range(1, N + 1)]])
add('SynSin1', [bars(h1=1, h2=.5)]); add('SynSin2', [bars(h1=1, h3=.4)]); add('SynSin3', [bars(h1=1, h2=.4, h4=.4, h8=.3)]); add('SynSin4', [bars(h1=1, h5=.3, h7=.2)]); add('SynSin5', [bars(h1=1, h2=.7, h3=.5, h4=.35, h5=.2)])

def peak(c, w, g, p=.6): return mul(roll(p, .02), res(c, w, g))
add('SynWire1', [peak(13, 3, 5), peak(11, 3, 4), peak(8, 3, 3), peak(12, 3, 4)], 0, 1, 0, 0, 0, 0, 24)
add('SynWire2', [peak(20, 4, 7, .8), peak(24, 4, 7, .8), peak(17, 4, 7, .8), peak(22, 4, 7, .8)], 0, 1, 0, 0, 0, 0, 24)
def prime(k): return [1 / (1 + (h * k) % 7) * h ** -.5 if (h * k) % 3 else 0.02 for h in range(1, N + 1)]
for i, k in enumerate((2, 4, 5, 8)): add('Digi%d' % (i + 1), [mul(prime(k), roll(.1 * i)), prime(k), prime(k), prime(k)])
add('SynVox1', [mul(roll(.7, .02), [a + b for a, b in zip(res(3, 1, 3), res(9, 1.4, 3))])] * 4, 0, 1, 8, 0, 6, 8)
add('SynVox2', [mul(roll(.7, .02), [a + b for a, b in zip(res(c, 1, 3), res(d, 1.4, 4))]) for c, d in ((3, 6), (2, 10), (1.5, 14), (3, 8))], 0, 1, 8, 0, 4, 6, 30)
octs = [1.0 if h in (1, 2, 4, 8, 16, 32) else 0 for h in range(1, N + 1)]
add('Endless', [mul(octs, [math.exp(-((math.log2(h) - c) / 1.5) ** 2) for h in range(1, N + 1)]) for c in (3, 2.5, 2, 1)], 0, 1, 10, 0, 0, 0, 16)
add('Syn-FX1', [peak(4, 2, 5, .5), peak(12, 3, 6, .5), peak(26, 4, 8, .5), peak(6, 2, 5, .5)], 0, 1, 0, 0, 0, 0, 20)
add('Syn-FX2', [peak(30, 5, 9, .7), peak(16, 4, 6, .7), peak(7, 3, 5, .7), peak(3, 2, 3, .7)], 0, 1, 0, 10, 30, 0, 14)
hit = dying(roll(.8, .03), (0, .04, .1, .22))
add('OrchHit', dying(mul(roll(.7, .02), res(4, 3, .5)), (0, .05, .12, .25)), 9, 0, 4, 40, 0, 0, 36, 1)
add('BandHit1', dying(mul(br, res(5, 4, .6)), (0, .02, .06, .2)), 8, 0, 3, 30, 0, 0, 36, 2)
add('BandHit2', dying(mul(br, res(7, 4, .9)), (0, .02, .06, .2)), 10, 0, 3, 34, 0, 0, 36, 3)
add('DiscoHit', dying(mul(st, res(3, 3, .5)), (0, .02, .05, .1)), 7, 0, 10, 24, 0, 0, 36, 4)
add('RaveHit1', dying(sw, (0, .01, .04, .1)), 7, 0, 0, 6, 0, 0, 36, 5)
add('RaveHit2', dying(odd(roll(.9), 0), (0, .01, .04, .1)), 8, 0, 0, 6, 0, 0, 36, 5)
add('RaveHit3', dying(peak(6, 3, 3), (0, .02, .06, .1)), 8, 0, 0, 8, 0, 0, 36, 4)
add('RaveHit4', dying(mul(horg[0], roll(-.3)), (0, .03, .1, .2)), 9, 0, 0, 16, 0, 0, 36, 5)
add('RaveHit5', dying(peak(10, 4, 4, .4), (0, .03, .09, .2)), 12, 0, 0, 20, 0, 0, 36, 2)
add('RaveHit6', dying(mul(sw, res(2, 2, 1)), (0, .02, .1, .3)), 6, 0, 0, 10, 0, 0, 36, 6)
base = {s[0]: s for s in S}
def like(name, of, chord): b = base[of]; S.append((name,) + b[1:9] + (chord,))
like('CH-Piano', 'Piano', 7); S.append(('CH-HsPia', dying(mul(piano[0], roll(-.35)), (0, .02, .06, .14)), 6, 0, 0, 34, 0, 0, 36, 7))
like('CH-EPian', 'E.Piano', 7); like('CH-Organ', 'HsOrgan', 7); like('CH-Strgs', 'Strings', 7); like('CH-Gtr1', 'FunkGtr', 8); like('CH-Gtr2', 'MuteGtr', 9)
M, m, M7, m7 = (0, 4, 7, 12), (0, 3, 7, 12), (0, 4, 7, 11), (0, 3, 7, 10)
s47, s4, O = (0, 5, 7, 10), (0, 5, 7, 12), (0, 12, 0, 12)
CH = [((0, 0, 0, 0),) * 4, ((0, 7, 12, 24),) * 4, (M,) * 4, ((0, 3, 7, 10),) * 4, ((0, 3, 7, 12),) * 4, ((0, 7, 10, 15),) * 4, ((0, 4, 9, 12),) * 4,
      (M, m, M7, m7), (m, s47, m7, m7), (m, m, s4, O)]
assert len(S) == 72, len(S)
SN = [math.sin(2 * math.pi * ((i * i * .5) / 16 + .13 * i)) for i in range(16)]; CS = [math.cos(2 * math.pi * ((i * i * .5) / 16 + .13 * i)) for i in range(16)]
def wave(a): return [sum(a[h] * (CS[h & 15] * math.sin(2 * math.pi * (h + 1) * i / 256) + SN[h & 15] * math.cos(2 * math.pi * (h + 1) * i / 256)) for h in range(N) if a[h]) for i in range(256)]
o = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_pcm.py: not samples, sets of harmonics */', '#pragma once', '#include <stdint.h>', '#define PCMH %d' % N,
     'typedef struct { uint8_t h[4][PCMH], decay, sus, attack, noise, breath, vib, speed, chord; } pcm_t;']
o.append('static const uint8_t PCM_CH[%d][4][4] = {%s};' % (len(CH), ', '.join('{%s}' % ', '.join('{%d, %d, %d, %d}' % tuple(z) for z in c) for c in CH)))
f = lambda v: '%.6ff' % v
o.append('static const float PCM_SN[16] = {%s};' % ', '.join(map(f, SN))); o.append('static const float PCM_CS[16] = {%s};' % ', '.join(map(f, CS)))
o.append('static const pcm_t PCM[72] = {')
for s in S:
    st = []
    for k, a in enumerate(s[1]):
        w = wave(a); pk = max(map(abs, w)); rm = math.sqrt(sum(x * x for x in w) / 256)
        g = min(1.0 / pk, .42 / rm); st.append([x * g for x in a])
    o.append('    {{%s}, %s}, /* %s */' % (', '.join('{%s}' % ','.join(str(lv(x)) for x in a) for a in st), ', '.join(str(int(x)) for x in s[2:]), s[0]))
o.append('};'); names = [s[0] for s in S] + ['DR-BDs', 'DR-SDs', 'DR-CymTm', 'DR-Percs']
o.append('static const char *const PCM_NAME[76] = {%s};' % ', '.join('"%s"' % n for n in names))
open(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'dsp', 'pcm.h'), 'w').write('\n'.join(o) + '\n'); print(len(S), 'sounds')
