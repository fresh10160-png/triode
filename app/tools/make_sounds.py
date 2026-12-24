#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""app/dsp/sounds.h from sounds.py: each sound at the same loudness, as this engine plays it."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from eng import *; from sounds import S
QS = 'osc wave ed1 ed2 tune cut egi res drv ftype ampeg egt mspd mdep mtype mdst msync glide level'.split()
CATS = 'BASS LEAD PLUCK CHORD PAD KEYS FX'.split()
def base(name):                           # a part's 32 with this sound in
    cat, o, w, k = S[name]; p = blank(); q = p.q[9]; i = OSC.index(o); q[Q['osc']] = i; q[Q['wave']] = owave(o, w); e = osc0(i); q[Q['ed1']], q[Q['ed2']] = (0 if o == 'pcmw' else e[0]), e[1]; setq(q, k); return p
def note_of(cat): return {'BASS': 36, 'PAD': 57, 'CHORD': 57}.get(cat, 60)
def play(p, n, s=.3, rel=.4, lev=100):
    p.q[9][Q['level']] = lev; load(p); TUBE.value = 0; run(.02); L.eng_trig(9, n, 100); a = run(s); L.eng_untrig(9, n); return np.concatenate([a, run(rel)], 1)
# how much of it is up where a sound is told from another: the share of BRI's band, dB; the filter is turned until it is there
BRI = {'BASS': (600, 5000, -17.), 'LEAD': (1800, 12000, -13.), 'PLUCK': (1500, 12000, -13.5), 'CHORD': (1500, 12000, -12.5), 'PAD': (1500, 12000, -17.)}
DARK = {'DeepSine': -26, '88 Bass': -26, 'SubSaw': -21, 'DubBass': -24, 'DarkPad': -26, 'DubChord': -18, 'WarmPad': -21, 'SineLead': -26, 'Reese': -18, 'SweepPad': -22, 'AcidSaw': -19, 'AcidSqr': -19, 'WobbleBs': -16, 'ResoPluk': -12}
def bright(p, cat, name):
    if cat not in BRI: return p
    lo, hi, want = BRI[cat]; want = DARK.get(name, want); q = p.q[9]; least = q[Q['cut']] - 9
    for k in range(30):
        a = play(p, note_of(cat), .5, .1); F = np.abs(np.fft.rfft(a.mean(0))) ** 2; f = np.fft.rfftfreq(a.shape[1], 1 / 44100); r = 10 * np.log10(F[(f > lo) & (f < hi)].sum() / F[(f > 25) & (f < 16000)].sum())
        if want - .7 < r < want + 1.5 or (r <= want and q[Q['cut']] >= 118) or (r > want and q[Q['cut']] <= least) or k == 29: return p
        q[Q['cut']] = min(127, q[Q['cut']] + (3 if r < want - 6 else 1)) if r < want else q[Q['cut']] - (3 if r > want + 6 else 1)
_made = {}
def sound(name):                          # the finished 32, its LEVEL too
    if name not in _made:
        p = bright(base(name), S[name][0], name); lv, _ = level(name, p); p.q[9][Q['level']] = lv; p.q[9][Q['snd']] = list(S).index(name) + 1; _made[name] = p
    return _made[name]
def level(name, p, want=-17.):               # LEVEL is squared
    cat = S[name][0]; n = note_of(cat); s = 1.2 if cat in ('PAD', 'KEYS') else .4; l = np.mean([loud(play(p, n + d, s)) for d in (-5, 0, 5)]); return int(np.clip(round(100 * 10 ** ((want - l) / 40)), 30, 127)), l
if __name__ == '__main__':
    o = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_sounds.py */', '#pragma once', '#define NSOUND %du' % len(S), 'static const uint8_t SOUND_Q[%d] = {%s};' % (len(QS), ', '.join('Q_' + {'tune': 'TUNE'}.get(x, x.upper()) for x in QS)),
         'static const char *const SOUND_CAT[%d] = {%s};' % (len(CATS), ', '.join('"%s"' % c for c in CATS)), 'typedef struct { char name[9]; uint8_t cat, v[%d]; } sound_t;' % len(QS), 'static const sound_t SOUND[NSOUND] = {']
    for n in S:
        p = sound(n); lv = p.q[9][Q['level']]; o.append('    {"%s", %d, {%s}},' % (n, CATS.index(S[n][0]), ', '.join(str(p.q[9][Q[x]]) for x in QS)))
        if '-v' in sys.argv:
            a = play(p, note_of(S[n][0]), .8, .3, lv); m = a.mean(0); F = np.abs(np.fft.rfft(m * np.hanning(len(m)))) ** 2; f = np.fft.rfftfreq(len(m), 1 / 44100); T = F.sum() + 1e-12
            print('%-9s %-5s cut %3d lev %3d peak %.2f dc %+.3f  ' % (n, S[n][0], p.q[9][Q['cut']], lv, abs(a).max(), m.mean()) + ' '.join('%4.0f' % (10 * np.log10(F[(f >= x) & (f < y)].sum() / T + 1e-6)) for x, y in ((20, 100), (100, 300), (300, 900), (900, 3000), (3000, 8000), (8000, 20000))))
    open(os.path.join(dsp, 'sounds.h'), 'w').write('\n'.join(o + ['};', '']))
