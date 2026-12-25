# SPDX-License-Identifier: MPL-2.0
"""app/dsp/smp.c and drums.c: the 207 drums. Each is made here (samples/own/*.flac: metal, noise and sines of our own in the outline measured on the
instrument's sound of that name; tools/outline.py) and kept as own.tsv says: whole at one rate, or in two, what lies under a crossover at a low rate and the rest
at a full one; two to six bits a sample. BigBreak is a loop from samples/shots.
--drums packs them anew; the synth waves stay as they are in smp.c (tools/samples/tones.py made them, from what fetch.sh gets)."""
import os, re, subprocess, sys
import numpy as np
here = os.path.dirname(os.path.abspath(__file__)); dsp = os.path.join(here, '..', 'dsp'); sdir = os.path.join(here, 'samples'); SR = 44100
NAMES = [l.split('\t')[0].strip() for l in open(os.path.join(here, 'drums.txt')) if l.strip()]; assert len(NAMES) == 207
OWN = {r[0]: r[1:] for r in (l.rstrip('\n').split('\t') for l in open(os.path.join(sdir, 'own', 'own.tsv')) if l.strip() and l[0] != '#')}
GAIN = 100 / .305                          # a drum's level: 100 is a peak of .305 out of the engine at a part's own settings
if '--drums' in sys.argv:
    sys.path.insert(0, sdir)
    import soundfile as sf
    from scipy import signal as S
    import adpcm, bitn, logq
    OLD = open(os.path.join(dsp, 'smp.c')).read(); out, dat, use = [], bytearray(), {}
    def rs(x, a, b): g = int(np.gcd(a, b)); return S.resample_poly(x, b // g, a // g, window=('kaiser', 7.)) if a != b else x
    def split(x, fx):
        y = np.r_[np.zeros(1024), x, np.zeros(1024)]; n = 1 << int(np.ceil(np.log2(len(y)))); f = np.fft.rfftfreq(n, 1 / SR); h = 1 / (1 + (np.maximum(f, 1) / fx) ** 10); lo = np.fft.irfft(np.fft.rfft(y, n) * h, n)[:len(y)]
        return lo[1024:1024 + len(x)], (y - lo)[1024:1024 + len(x)]
    def lev(x, k): return np.sqrt(np.convolve(x ** 2, np.ones(k) / k, 'same'))
    def aud(x, top, db):                   # as long as it is heard beside the whole sound's loudest moment
        w = np.where(lev(x, 265) > top * 10 ** (db / 20))[0]; i = min(len(x), w[-1] + 200); y = x[:i].copy(); q = min(i, 300 + i // 10); y[-q:] *= np.linspace(1, 0, q) ** 1.4; return y
    def tailcut(x, db):
        e = lev(x, 441); i = min(len(x), np.where(e > e.max() * 10 ** (db / 20))[0][-1] + 301); y = x[:i].copy(); q = min(i, int(.012 * SR) + i // 12); y[-q:] *= np.linspace(1, 0, q) ** 1.5; return y
    def put(name, x, q, b):                # -> its peak
        z = rs(x, SR, q); z = z[:len(z) // 8 * 8]; p = np.abs(z).max(); z = z / p * .98; z[-16:] *= np.linspace(1, 0, 16); assert len(z) < 65536, name
        if b == 6: c, _, snr = logq.enc(z, 6); ix = 254; d = bytes(c)
        elif b == 4: c, ix, snr = adpcm.encode(z); d = bytes((c[0::2] | c[1::2] << 4).astype(np.uint8))
        else:
            c, ix, y = bitn.enc(z, b, W=16); snr = 10 * np.log10((z ** 2).sum() / ((z - y) ** 2).sum()); c = c.astype(np.uint32).reshape(-1, 8)
            if b == 2 and ix > 63: ix = 63; c = bitn.encn(np.round(z * 31000), 63, bitn.white(np.round(z * 31000)), 2, bitn.S_, bitn.I2, 16).astype(np.uint32).reshape(-1, 8)
            w = sum(c[:, k] << (b * k) for k in range(8)); d = np.stack([w >> 8 * k & 255 for k in range(b)], 1).astype(np.uint8).tobytes(); ix = (189 if b == 2 else 100) + ix
        out.append((name, len(dat), len(z), q, ix)); dat.extend(d); print('%s %d/%d %.0f' % (name, q, b, snr), end='  '); return p
    for n in NAMES:
        if n == 'BigBreak':
            y = np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', os.path.join(sdir, 'shots', 'bigbreak.flac'), '-f', 'f32le', '-'], capture_output=True, check=True).stdout, 'f4').astype(float); r = int([l for l in open(os.path.join(sdir, 'shots', 'SOURCES.tsv')) if l.startswith('bigbreak\t')][0].split('\t')[1])
            c, ix, _ = adpcm.encode(y); out.append(('bigbreak', len(dat), len(y), r, ix)); dat.extend(bytes((c[0::2] | c[1::2] << 4).astype(np.uint8))); use[n] = ('bigbreak', None, 1., 0, 104.); continue
        f, how, l = OWN[n]; l = float(l)
        if how[0] == '=': continue
        x, _ = sf.read(os.path.join(sdir, 'own', f + '.flac')); h = [int(v) for v in how.split()]
        if len(h) == 3: use[n] = (f, None, put(f, tailcut(x, h[2]), h[0], h[1]) / .98 * l * GAIN, 0, None); continue
        a, b = split(x, h[0]); top = lev(x, 265).max(); pa = put(f + '_l', aud(a, top, h[5]), h[1], h[2]); pb = put(f + '_h', aud(b, top, h[5]), h[3], h[4])
        use[n] = (f + '_l', f + '_h', pa / .98 * l * GAIN, pb / pa, None) if pb < 1.9 * pa else (f + '_h', f + '_l', pb / .98 * l * GAIN, pa / pb, None)
    # the synth waves, as they are
    i = OLD.index('SMP_DATA['); od = bytes(map(int, re.findall(r'\d+', OLD[OLD.index('{', i):]))); tn = []
    for m in re.finditer(r'\{(\d+), (\d+), (\d+), (\d+), ([\d.]+)f, ([\d.]+)f\}, /\* (\w+) \*/', OLD[:i]):
        a, k, ls, ix = map(int, m.groups()[:4]); tn.append((m[7], len(dat), k, float(m[5]), ix, ls, float(m[6]))); dat += od[a:a + (k + 1) // 2]
    assert len(out) < 65535; rows = []; at = {o[0]: k for k, o in enumerate(out)}; fall = lambda d: 127 if d <= 0 else int(np.clip(round(127 / 8 * np.log2(d / .012)), 0, 126))
    for n in NAMES:
        b, p, d = n, 0, 0.
        if n not in use: m = re.match(r'= (.+) (-?\d+) ([\d.]+)$', OWN[n][1]); b, p, d = m[1], int(m[2]), float(m[3])
        a, c, l, l2, fix = use[b]; l = fix or l; drv = 34 if n == 'BigBreak' else 0
        rows.append('    {%d, %d, %d, %d, %d, %d, %d, 127, %d, %d}, /* %s */' % (at[a], at[c] if c else 65535, p, fall(d), p, fall(d), round(np.sqrt(l2 * 8064.5)) if c else 0, drv, min(255, round(l)), n))
    o = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_drums.py --drums: our own drums (tools/samples/own) and the synth waves, docs/SOUNDS.md */', '#include "drums.h"', 'const smp_t SMP[] = {']
    o += ['    {%d, %d, %d, %d}, /* %s */' % (a, n, r, x, m) for m, a, n, r, x in out] + ['};', 'const tone_t TONE[] = {'] + ['    {%d, %d, %d, %d, %.1ff, %.3ff}, /* %s */' % (a, n, ls, ix, r, root, m) for m, a, n, r, ix, ls, root in tn] + ['};', 'const uint8_t SMP_DATA[%d] = {' % len(dat)]
    o += [','.join(map(str, dat[k:k + 48])) + ',' for k in range(0, len(dat), 48)] + ['};']
    open(os.path.join(dsp, 'smp.c'), 'w').write('\n'.join(o) + '\n'); print('\n', len(out), 'one-shots,', len(dat), 'bytes')
    c = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_drums.py */', '#include "drums.h"', 'const drum_t DRUM[207] = {'] + rows + ['};', 'const char *const DRUM_NAME[207] = {'] + ['    ' + ', '.join('"%s"' % r for r in NAMES[k:k + 10]) + ',' for k in range(0, 207, 10)] + ['};']
    open(os.path.join(dsp, 'drums.c'), 'w').write('\n'.join(c) + '\n')
