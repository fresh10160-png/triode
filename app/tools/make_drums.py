#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""app/dsp/smp.c and drums.c: the one-shots of app/tools/samples/bank.py at four bits a sample, and from app/tools/drums.txt what
each of the 207 names plays of them: one-shot, quarter tones, fall, a second one the same with its level, low-pass, push, level.
Without the recordings (tools/samples/fetch.sh) only drums.c is made, from the one-shots' names in smp.c."""
import os, re, sys
here = os.path.dirname(os.path.abspath(__file__)); dsp = os.path.join(here, '..', 'dsp'); sdir = os.path.join(here, 'samples')
R = [l.rstrip('\n').split('\t') for l in open(os.path.join(here, 'drums.txt')) if l.strip()]
assert len(R) == 207 and all(len(r[1].split()) == 10 for r in R)
if '--samples' in sys.argv:
    sys.path.insert(0, sdir); os.chdir(sdir)
    from fractions import Fraction
    import numpy as np
    from scipy import signal
    from bank import B; from adpcm import encode
    used = {r[1].split()[0] for r in R} | {r[1].split()[3] for r in R}
    out, dat = [], bytearray()
    for n, (x, r, s) in B.items():
        if n not in used: continue
        f = Fraction(r, 44100).limit_denominator(1000); y = signal.resample_poly(x, f.numerator, f.denominator, window=('kaiser', 7.)); y = y / np.abs(y).max() * .98; y[-24:] *= np.linspace(1, 0, 24)
        if len(y) & 1: y = np.append(y, 0)
        c, ix, snr = encode(y); out.append((n, len(dat), len(y), r, ix)); dat += bytes((c[0::2] | c[1::2] << 4).astype(np.uint8))
    from tones import T_
    tn = []
    for n, (y, ls, r, root, dk) in T_.items():
        c, ix, snr = encode(y); tn.append((n, len(dat), len(y), r, ix, ls, root)); dat += bytes((c[0::2] | c[1::2] << 4).astype(np.uint8))
    o = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_drums.py --samples: CC0 recordings and worked-out circuits, docs/SOUNDS.md */', '#include "drums.h"', 'const smp_t SMP[] = {']
    o += ['    {%d, %d, %d, %d}, /* %s */' % (a, n, r, x, m) for m, a, n, r, x in out] + ['};', 'const tone_t TONE[] = {'] + ['    {%d, %d, %d, %d, %.1ff, %.3ff}, /* %s */' % (a, n, ls if ls >= 0 else 65535, ix, r, root, m) for m, a, n, r, ix, ls, root in tn] + ['};', 'const uint8_t SMP_DATA[%d] = {' % len(dat)]
    o += [','.join(map(str, dat[i:i + 48])) + ',' for i in range(0, len(dat), 48)] + ['};']
    open(os.path.join(dsp, 'smp.c'), 'w').write('\n'.join(o) + '\n'); print(len(out), 'one-shots,', len(dat), 'bytes')
ID = {m: i for i, m in enumerate(re.findall(r'^    \{[\d, ]+\}, /\* (\w+) \*/', open(os.path.join(dsp, 'smp.c')).read(), re.M))}
open(os.path.join(dsp, 'drums.h'), 'w').write('/* SPDX-License-Identifier: MPL-2.0 */\n/* made by tools/make_drums.py */\n#pragma once\n#include "drum.h"\nextern const drum_t DRUM[207];\nextern const char *const DRUM_NAME[207];\n/* the sampled synth waves: where, samples, the loop from (65535: none), the first step, rate, the note it was */\ntypedef struct { uint32_t at; uint16_t n, loop; uint8_t ix; float rate, root; } tone_t;\nextern const tone_t TONE[];\nenum { %s };\n' % ', '.join('TN_' + m.upper() for m in re.findall(r'^    \{[\d, .f]+f\}, /\* (\w+) \*/', open(os.path.join(dsp, 'smp.c')).read(), re.M)))
c = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_drums.py */', '#include "drums.h"', 'const drum_t DRUM[207] = {']
for r in R: v = r[1].split(); v[0] = str(ID[v[0]]); v[3] = '255' if v[3] == '-' else str(ID[v[3]]); c.append('    {%s}, /* %s */' % (', '.join(v), r[0]))
c += ['};', 'const char *const DRUM_NAME[207] = {'] + ['    ' + ', '.join('"%s"' % r[0] for r in R[i:i + 10]) + ',' for i in range(0, 207, 10)] + ['};']
open(os.path.join(dsp, 'drums.c'), 'w').write('\n'.join(c) + '\n')
