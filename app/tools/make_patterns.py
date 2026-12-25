#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""app/patterns.h: the factory patterns, written here, mixed by ear's arithmetic (each part heard alone, set to its place under the
kick) and packed by the firmware's own dsp/pat.c."""
import math, sys
sys.path.insert(0, __import__('os').path.dirname(__import__('os').path.abspath(__file__)))
from eng import *; from eng import _mom; from sounds import S; from make_sounds import sound
DN = [l.split('\t')[0].strip() for l in open(os.path.join(here, 'drums.txt')) if l.strip()]
FX = 'rev bpmd sdly mdly grain cho pha ring talk pitch comp dist deci eq lpf hpf'.split()
SEMI = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}
def note(s): return 12 * (int(s[-1]) + 1) + SEMI[s[0]] + s.count('#') - s[1:].count('b')
# where a part stands under the kick, dB (200 ms at the loudest)
def place(n):
    if n.startswith(('BD', 'BigB')): return 0
    if n.startswith(('SD', 'Clp')): return -0.5
    if n.startswith('RM'): return -7
    if n.startswith('HH'): return -5.5 if n.endswith('O') else -7.5
    if n.startswith('Rid'): return -10.5
    if n.startswith(('Crs', 'Rev')): return -8.5
    if n.startswith(('Shak', 'Cab', 'Tamb', 'Slei', 'Trian')): return -13
    return -7.5
# as separated recordings of the instrument's own patterns have it: the bass four decibels under the drums, all the rest together nine
CAT = {'BASS': -3.5, 'LEAD': -6., 'PLUCK': -6.5, 'CHORD': -5.5, 'PAD': -8., 'KEYS': -6., 'FX': -10.}
STAND = {'D6A': 12, 'D6B': 12, 'D7A': -14, 'D7B': -16}       # hats a little to one side, cymbals to the other, where a pattern does not say
OUT = []
class P_:
    def __init__(s, name, bpm, bars=1, swing=50, loud=-24., **k):
        s.p = blank(); p = s.p; s.nm = 0; s.at = {}; s.want = loud
        for i, c in enumerate('%-8s' % name): p.name[i] = ord(c)
        p.bpm10 = round(bpm * 10); p.len = bars; p.swing = swing
        for a, v in k.items(): setattr(p, a, v)
        s.n = bars * p.last; OUT.append(s)
    def set(s, part, **k): setq(s.p.q[PART[part]], k); return s
    def d(s, part, wave, steps, mix=0, **k):     # x a hit, X with the accent, . none
        k.setdefault('pan', STAND.get(part, 0)); i = PART[part]; s.p.q[i][Q['wave']] = DN.index(wave); st = ''.join(steps.split()); st = (st * 128)[:s.n]; s.at[i] = place(wave) + mix
        for t, c in enumerate(st):
            if c in 'xX': s.p.trig[i][t >> 3] |= 1 << (t & 7)
            if c == 'X': s.p.trig[9][t >> 3] |= 1 << (t & 7)
        return s.set(part, **k)
    def y(s, part, snd, notes, mix=0, **k):       # C2 a note, C2~ into the next, - held on, . a rest, C2! the accent
        i = PART[part]; q = s.p.q[i]
        for a in range(32): q[a] = sound(snd).q[9][a]
        s.at[i] = CAT[S[snd][0]] + mix - 4 * snd.startswith('Acid'); tk = notes.replace('|', ' ').split(); tk = (tk * 128)[:s.n]; last = None
        for t, c in enumerate(tk):
            if c == '.': last = None; continue
            if c == '-':
                if last is not None: s.p.gate[i - 9][last] = min(64, s.p.gate[i - 9][last] + 4)
                continue
            leg = '~' in c; ac = '!' in c; c = c.strip('~!'); s.p.note[i - 9][t] = note(c); s.p.gate[i - 9][t] = 5 if leg else 3; last = t
            if ac: s.p.trig[10][t >> 3] |= 1 << (t & 7)
        return s.set(part, **k)
    def e(s, n, t, a, b, mot=0): f = s.p.fx[n - 1]; f.type = FX.index(t); f.e1 = a; f.e2 = b; f.mot = mot; return s
    def m(s, part, q, f, hold=False):     # motion: f(0..1 through the pattern) -> 0..127
        k = s.nm; s.nm += 1
        if isinstance(part, int): s.p.motp[k] = 15 + part; s.p.motq[k] = q; s.p.fx[part - 1].mot = 1
        else: s.p.motp[k] = PART[part]; s.p.motq[k] = Q[q]; s.p.q[PART[part]][Q['mot']] = 2 if hold else 1
        for t in range(s.n): s.p.mot[k][t] = max(0, min(127, int(f(t / s.n))))
        return s
    def ch(s, part, *c):                  # a chord's kind for each equal share of the pattern
        K = {'M': 0, '7': 16, 'M7': 24, 'm': 40, 'm7': 56, 'sus': 112, '7s': 120, 'm6': 48, 'dim': 72}; return s.m(part, 'ed1', lambda x: K[c[int(x * len(c))]] + 2, True)
    def acc(s, d=64, sy=64): s.p.q[14][Q['level']] = d; s.p.q[15][Q['level']] = sy; return s
    def secs(s): return s.n * {0: .25, 1: .125, 2: 1 / 3, 3: 1 / 6}[s.p.beat] * 600 / s.p.bpm10
    def mix(s):
        MUTE.value = 0; TUBE.value = 0; T = min(s.secs(), 9.)
        for turn in range(3):
            load(s.p); L.eng_play(1); worst = 0
            for i, w in s.at.items():
                MUTE.value = 0x3FFF & ~(1 << i); load(s.p); L.eng_play(1); a = run(T); L.eng_play(0); run(.05); l = loud(a, .2)
                if l < -70: continue
                q = s.p.q[i]; g = s.want + 3 + w - l; v = q[Q['level']] * 10 ** (g / 40); worst = max(worst, abs(g) if v <= 127 else 0); q[Q['level']] = int(np.clip(round(v), 12, 127))
            if worst < .4: break
        MUTE.value = 0; TUBE.value = 24                             # and the whole: every pattern as loud as the next one
        for turn in range(3):
            load(s.p); L.eng_play(1); a = run(T); L.eng_play(0); run(.05); g = WHOLE + (s.want + 24.) - lufs(a)
            if abs(g) < .3: break
            k = min([g] + [40 * math.log10(127 / s.p.q[i][Q['level']]) for i in s.at])
            for i in s.at: q = s.p.q[i]; q[Q['level']] = int(np.clip(round(q[Q['level']] * 10 ** (k / 40)), 8, 127))
        return a
WHOLE = -15.
def lufs(a): m = sum(_mom(kw(x), 17640)[::4410] for x in a); m = m[m > 1e-7]; m = m[m > m.mean() * .1]; return -.7 + 10 * math.log10(m.mean()) if len(m) else -70.
up = lambda a, b: (lambda x: a + (b - a) * x)
arch = lambda a, b: (lambda x: a + (b - a) * math.sin(math.pi * x))
wob = lambda a, b, n: (lambda x: a + (b - a) * (.5 - .5 * math.cos(2 * math.pi * n * x)))
R = lambda n: ' '.join(['.'] * n)
H = lambda s, n: s + ' -' * (n - 1)       # held n steps

# ------------------------------------------------------------------------------------------------ the patterns
p = P_('TubeHous', 124, 4, 55)
p.d('D1', 'BD-99 1', 'X...x...X...x...').d('D2', 'Clp-99 1', '....x.......x...', fx=1).d('D3', 'RM-88', '...x..x....x..x.', pan=-22).d('D5', 'Shaker1', 'x.xxx.xxx.xxx.xx', pan=25).d('D4', 'Cng-Hi1', '.......x..x.....', pan=30)
p.d('D6A', 'HH-99 1C', 'xx.xxx.xxx.xxx.x').d('D6B', 'HH-99 1O', '..x...x...x...x.')
p.y('S1', 'OrganBs', 'A1 . . A1 . . C2 . . A1 . . G1 . E1 . | F1 . . F1 . . A1 . . F1 . . G1 . G1 . | A1 . . A1 . . C2 . . A1 . . G1 . E1 . | F1 . . F1 . . C2 . . F1 . G1 . . G#1 .')
p.y('S2', 'HousePno', 'A3 . . A3 . . A3 . . . . . . . . . | F3 . . F3 . . F3 . . . . . G3 . . . | A3 . . A3 . . A3 . . . . . . . . . | F3 . . F3 . . F3 . . G3 . . G3 . . .', fx=1)
p.y('S3', 'Min7Stab', R(10) + ' A3 . . A3 . . | ' + R(16) + ' | ' + R(10) + ' A3 . . A3 . . | ' + R(16), fx=2)
p.y('S4', 'Strings', H('E4', 32) + ' ' + H('C4', 16) + ' ' + H('B3', 16), fx=1)
p.e(1, 'rev', 50, 50).e(2, 'bpmd', 74, 56).e(3, 'cho', 34, 44)

p = P_('BoomBap1', 90, 4, 61)
p.d('D1', 'BD-Hip', 'X..x......xx....X..x..x...x.....').d('D2', 'SD-Dry3', '....X.......X..x....X.......X...').d('D6A', 'HH-Nrm1C', 'x.x.x.x.x.x.x.xx').d('D6B', 'HH-Nrm1O', '..............x.................')
p.d('D3', 'RM-Ambi1', '.......x.........x.....x........', -4, pan=20).d('D7B', 'Rid-Jazz', 'x...x...x...x...', pan=-24)
p.y('S1', 'Upright', 'D2 . . D2 . . . . . . A1 . C2 . . . | G1 . . G1 . . Bb1 . . . A1 . . . C2 . | D2 . . D2 . . F2 . . . D2 . C2 . . . | G1 . . G1 . . . . A1 . . A1 C#2 . . .', 1)
p.y('S2', 'RhodesCh', H('D4', 5) + ' . . . . . D4 . . . . . | ' + H('G3', 5) + ' ' + R(11) + ' | ' + H('D4', 5) + ' . . . . . F4 . . . . . | ' + H('G3', 5) + ' . . . ' + H('A3', 6) + ' . .', fx=3)
p.y('S3', 'Vibes', '. . . . . . A4 . C5 . . . . . D5 . | . . . . . . . . Bb4 . A4 . . . . . | ' + R(16) + ' | . . . . . . D5 . . C5 . A4 . . . .', fx=2, pan=18)
p.y('S4', 'MuteTpt', R(32) + ' | . . . . A4 - C5~ D5 - - - . C5 A4 . . | G4 - - - . . . . ' + R(8), -2, fx=2, pan=-14)
p.e(1, 'rev', 36, 40).e(2, 'bpmd', 88, 44).e(3, 'pha', 26, 40).acc(48)

p = P_('Trap 808', 142, 4)
p.d('D1', 'BD-88 1', 'X......x..x.....X.....x...x..x..').d('D2', 'Clp-88 1', '........X...............X.......', fx=1).d('D3', 'SD-88 2', '........x...............x.......' + '........x...............x...x.xx', -3)
p.d('D6A', 'HH-88 C', 'x.x.x.x.x.x.x.x.x.x.x.x.x.x.x.x.').d('D6B', 'HH-88 O', '............x...................').d('D5', 'Cowbell', '.................x..x...........', pan=30)
p.y('S1', '88 Bass', 'E1 - - - - - - E1 - - G1~ - - - - - | E1 - - - - - D1 - - - C1~ - - B0 - - | E1 - - - - - - E1 - - B1~ - - - - - | C1 - - - - - C1 - - - D1~ - - D#1 - -', glide=60)
p.y('S2', 'Choir', H('E4', 8) + ' ' + H('G4', 8) + ' | ' + H('F#4', 8) + ' ' + H('D#4', 8) + ' | ' + H('E4', 8) + ' ' + H('B4', 8) + ' | ' + H('C5', 8) + ' ' + H('B4', 8), 1, fx=1)
p.y('S3', 'FM Bell', '. . . . B5 . . . . . E5 . . . . . | . . . . C6 . . . . . B5 . . . . . | . . . . B5 . . G5 . . E5 . . . . . | . . . . C6 . . A5 . . F#5 . . D#5 . .', fx=2)
p.m('D6A', 'roll', lambda x: 1 if .36 < x % .5 < .42 or .23 < x < .25 or .86 < x < .94 else 0, True); p.p.roll = 3
p.e(1, 'rev', 66, 50).e(2, 'bpmd', 88, 44).e(3, 'dist', 40, 90)

p = P_('DeepDub', 121, 4, 54)
p.d('D1', 'BD-Soft', 'X...x...x...x...').d('D4', 'Clp-R&B1', '....x.......x...', -1, fx=1).d('D6B', 'HH-Nrm2O', '..x...x...x...x.').d('D5', 'Shaker2', 'x.xxx.xxx.xxx.xx', pan=-26).d('D3', 'Cng-Lo1', '...x..x..........x....x.....x...', pan=30).d('D7A', 'RM-88', '.......x......x.', -3, fx=2)
p.y('S1', 'DubBass', 'F1 . . F1 . . F1 . . . C2 . . Eb1 . . | F1 . . F1 . . F1 . . . Ab1 . . Bb1 . . | Db1 . . Db1 . . Db1 . . . Ab1 . . Db1 . . | Eb1 . . Eb1 . . Eb1 . . . Bb1 . . C2 . .')
p.y('S2', 'DubChord', '. . . F3 . . . . . . F3 . . . . . | . . . F3 . . . . . . . . . . . . | . . . Bb3 . . . . . . Bb3 . . . . . | . . . C4 . . . . . . . . C4 . . .', 1, fx=2).m('S2', 'cut', arch(46, 74))
p.y('S3', 'WarmPad', H('C4', 32) + ' ' + H('Ab3', 16) + ' ' + H('Bb3', 16), fx=3)
p.e(1, 'rev', 74, 52).e(2, 'bpmd', 95, 70).e(3, 'pha', 20, 60); p.p.chain = 2

p = P_('Warehous', 136, 4)
p.d('D1', 'BD-Dist3', 'X...x...x...x...').d('D2', 'Clp-99 1', '....x.......x...', fx=1).d('D6B', 'HH-99 2O', '..x...x...x...x.').d('D7B', 'Rid-99 1', 'x.x.x.x.x.x.x.x.').d('D5', 'BD-Dark', '..x..x.x..x..x.x', -5, fx=3).d('D6A', 'HH-99 2C', 'xxxxxxxxxxxxxxxx', -3)
p.y('S1', 'SyncBass', 'A1 . A1 A1 . A1 . A1! A1 . A1 . A1 C2! . A1', fx=2).m('S1', 'ed2', arch(20, 84))
p.y('S2', 'RaveMin', R(16) + ' | A3 . . A3 . . A3 . . . . . . . . . | ' + R(16) + ' | A3 . . A3 . . C4 . . C4 . . B3 . . .', fx=2)
p.y('S3', 'DarkPad', H('A3', 32) + ' ' + H('C4', 16) + ' ' + H('B3', 16), fx=1)
p.e(1, 'rev', 80, 52).e(2, 'bpmd', 74, 46).e(3, 'lpf', 46, 60)

p = P_('Elektro', 128, 4)
p.d('D1', 'BD-88 2', 'X.....x...x.....X.....x..xx.....').d('D2', 'SD-88 1', '....X.......X...').d('D4', 'Clp-88 2', '....x.......x.......x.......x.x.', -1, fx=1).d('D6A', 'HH-88 C', 'xxxxxxxxxxxxxxxx').d('D6B', 'HH-88 O', '......x.......x.').d('D3', 'Cowbell', '..x..x..x....x..', -1, pan=26).d('D5', 'Cng-Lo1', '.......x..x.....', pan=-26, pitch=9)
p.y('S1', 'PulseBs', 'E1 . E2 E1 . E1 E2 . G1 . G2 . D1 . D2 .', 1)
p.y('S2', 'TalkLead', 'E3 . . . E3 . G3 . . . . . . . . . | E3 . . . E3 . D3 . . . B2 . . . . .', fx=2, mod=('sh', 'ed1', 82, 40, 1))
p.y('S4', 'JunoPad', H('B3', 16) + ' ' + H('D4', 16) + ' ' + H('E4', 16) + ' ' + H('D4', 16), 1, fx=3)
p.y('S3', 'SqrPluck', R(32) + ' | E5 . B4 . G4 . E4 . . B4 . G4 . . D5 . | E5 . B4 . G4 . E4 . . D4 . E4 . . . .', fx=2, pan=-16)
p.e(1, 'rev', 46, 46).e(2, 'bpmd', 88, 46).e(3, 'cho', 40, 50)

p = P_('Jungle 1', 172, 4)
p.d('D1', 'BD-D&B1', 'X.........x..x..X.x.......x.....').d('D2', 'SD-D&B', '....X..x.x..X..x....X..x.x....X.').d('D3', 'SD-Brk2', '.......x.x.....x.......x.x......', -7, pan=14).d('D6A', 'HH-OldC', 'x.x.x.x.x.x.x.x.').d('D7B', 'Rid-KPR', 'x...x...x...x...', 1).d('D7A', 'Crs-Norm', 'x' + '.' * 63)
p.y('S1', 'SubSaw', 'E1 - - - - - - . . . G1 - - . . . | D1 - - - - - - - . . E1 - F1~ - E1 . | E1 - - - - - - . . . B1 - - . . . | C1 - - - - - - - . . D1 - D#1~ - D1 .', 1, glide=50)
p.y('S2', 'StrChord', H('E3', 32) + ' ' + H('C3', 16) + ' ' + H('D3', 16), 0, fx=1)
p.y('S3', 'RaveOct', R(16) + ' | . . . E4 . . E4 . . . . . . . . . | ' + R(16) + ' | . . . E4 . . G4 . . . D4 . . . . .', fx=2)
p.y('S4', 'E Piano', '. . . . G4 . B4 . . D5 . . . . . . | ' + R(16) + ' | . . . . G4 . B4 . . E5 . . F#5 . . . | ' + R(16), fx=2, pan=20)
p.e(1, 'rev', 74, 46).e(2, 'bpmd', 74, 56).e(3, 'pha', 30, 50).acc(50)

p = P_('BigBeats', 132, 4)
p.d('D1', 'BigBreak', 'X.........x.....X..x......x.....').d('D2', 'SD-Brk1', '....X.......X.......X....x..X..x').d('D6A', 'HH-CrspC', 'x.x.x.x.x.x.x.x.').d('D6B', 'HH-CrspO', '......x.......x.').d('D5', 'Tambouri', '..x...x...x...x.', pan=24).d('D7A', 'Crs-Norm', 'x' + '.' * 63)
p.y('S1', 'DistBass', 'G1 . G1 . . G2 G1 . Bb1 . . Bb1 C2 . Db2~ C2', 1)
p.y('S2', 'FunkGtr', '. . G3 . . . G3 . . . . . F3 . . . | . . G3 . . . G3 . . Bb3 . . C4 . . .', 1, fx=2, pan=-18)
p.y('S3', 'DistLead', R(48) + ' | . . . . . . . . G4 - - - F4~ - D4 -', fx=1); p.y('S4', 'OrchHit', 'G3 ' + R(31) + ' | G3 ' + R(15) + ' Bb3 . . Bb3 . . C4 ' + R(9), fx=1)
p.e(1, 'rev', 40, 42).e(2, 'pha', 50, 70).e(3, 'dist', 60, 80)

p = P_('Ambient1', 84, 4, loud=-27.)
p.d('D1', 'BD-Soft', 'x...............', -3).d('D3', 'SynPerc3', '......x.......................x.', -4, pan=-30, fx=2).d('D4', 'Triangle', '....................x...........', pan=26, fx=2).d('D7B', 'Rid-Edg1', '........x.......', -2, fx=1)
p.y('S1', 'WarmPad', ' '.join(H(a, 16) for a in ('D3', 'A2', 'Bb2', 'F3')), 5, fx=1); p.y('S2', 'GlassPad', H('A3', 32) + ' ' + H('F3', 32), 3, fx=3)
p.y('S3', 'Glass', 'A4 . . D5 . . E5 . . . A5 . . . . . | . . C5 . . E5 . . G4 . . . . . . . | D5 . . F5 . . A5 . . . C6 . . . . . | . . A4 . . C5 . . F4 . . . . . . .', 1, fx=2, pan=16)
p.y('S4', 'NoiseAir', H('C3', 64), -5, fx=1); p.y('S5', 'DeepSine', ' '.join(H(a, 15) + ' .' for a in ('D2', 'A1', 'Bb1', 'F1')), -1)
p.e(1, 'rev', 112, 76).e(2, 'bpmd', 95, 70).e(3, 'cho', 16, 40)

p = P_('TranceUp', 138, 4)
p.d('D1', 'BD-99 1', 'X...x...x...x...').d('D2', 'Clp-99 2', '....x.......x...', fx=1).d('D6B', 'HH-99 1O', '..x...x...x...x.', 1).d('D6A', 'HH-99 2C', 'xx.xxx.xxx.xxx.x').d('D7A', 'Crs-99 1', 'x' + '.' * 63).d('D3', 'SD-99 3', '.' * 56 + '..x.xxxx', -5)
p.y('S1', 'FatOct', '. . F1 F1 . . F1 F1 . . F1 F1 . . F1 F1 | . . Db1 Db1 . . Db1 Db1 . . Eb1 Eb1 . . Eb1 Eb1 | . . Ab1 Ab1 . . Ab1 Ab1 . . Ab1 Ab1 . . Ab1 Ab1 | . . Db1 Db1 . . Db1 Db1 . . Eb1 Eb1 . . C2 C2')
p.y('S2', 'TrancePl', 'F4 . F4 C4 . F4 Ab4 . F4 . C5 . Ab4 . F4 . | F4 . F4 Db4 . F4 Ab4 . G4 . Bb4 . G4 . Eb4 . | Eb4 . Eb4 C4 . Eb4 Ab4 . Eb4 . C5 . Ab4 . Eb4 . | F4 . F4 Db4 . F4 Ab4 . G4 . Bb4 . Eb5 . Bb4 .', 1, fx=2).m('S2', 'cut', up(52, 84))
p.y('S3', 'SuperSaw', H('Ab4', 16) + ' ' + H('F4', 8) + ' ' + H('G4', 8) + ' ' + H('C5', 16) + ' ' + H('Db5', 8) + ' ' + H('Bb4', 8), -2, fx=3); p.y('S4', 'JunoPad', H('C4', 16) + ' ' + H('Db4', 8) + ' ' + H('Bb3', 8) + ' ' + H('Eb4', 16) + ' ' + H('F4', 8) + ' ' + H('Eb4', 8), 1, fx=1)
p.e(1, 'rev', 70, 48).e(2, 'bpmd', 88, 56).e(3, 'cho', 30, 50)

p = P_('LoFi Tea', 78, 4, 60, loud=-25.5)
p.d('D1', 'BD-Jazz', 'X.....xx..x.....X......x..x.....').d('D2', 'SD-Bras1', '....x.......x...', -1).d('D3', 'SD-Crckl', '....x.......x..x', -7).d('D6A', 'HH-OldC', 'x.x.x.x.x.x.x.x.').d('D7B', 'Rid-Jazz', 'x.....x.x.....x.')
p.y('S1', 'Upright', 'Eb2 . . . . . Eb2 . . . Bb1 . . . . . | Ab1 . . . . . Ab1 . . . Db2 . . . D2 . | Eb2 . . . . . G2 . . . Bb2 . . . . . | Ab1 . . . . . C2 . . . Bb1 . . . D2 .', 1)
p.y('S2', 'PianoChd', H('Eb4', 5) + ' . . . . . ' + H('Eb4', 3) + ' . . . | ' + H('Ab3', 5) + ' . . . . . ' + H('Bb3', 3) + ' . . .', 1, fx=3, mod=('tri', 'pitch', 44, 9))
p.y('S3', 'Flute', '. . . . . . . . G4 - Bb4 - - - . . | . . . . . . . . F4 - Eb4 - - - . . | . . . . . . . . Bb4 - D5~ C5 - - . . | G4 - - - F4 - Eb4 - - - . . . . . .', -1, fx=2); p.y('S4', 'A Guitar', '. . Eb4 . G4 . . . Bb4 . . . . . . . | . . C4 . Eb4 . . . Ab4 . . . . . . .', fx=1, pan=-22)
p.e(1, 'rev', 44, 42).e(2, 'bpmd', 95, 46).e(3, 'deci', 34, 40).acc(40)

p = P_('Hoover92', 142, 4)
p.d('D1', 'BD-99 2', 'X...x...x...x..xX...x...x...x.x.').d('D2', 'SD-Brk3', '....X.......X...').d('D3', 'Clp-99 1', '....x.......x...', -2, fx=1).d('D6B', 'HH-99 1O', '..x...x...x...x.', 1).d('D5', 'BigBreak', '..x....x.x....x.', -8).d('D6A', 'HH-99 1C', 'xx.xxx.xxx.xxx.x')
p.y('S1', 'Hoover', 'A2 - - - . . C3~ - B2 - - - . . G2 . | A2 - - - . . E3~ - D3 - - - C3 - B2 .', 2, fx=3)
p.y('S2', 'RaveMin', R(32) + ' | A4 . . A4 . . A4 . . . . . . . . . | G4 . . G4 . . F4 . . . F4 . . . . .', fx=2); p.y('S3', 'Piano', R(32) + ' | . . . . . . . . . . E5 . . D5 . . | . . . . . . . . . . C5 . . B4 . .', fx=2)
p.y('S4', 'PulseBs', 'A1 A1 . A1 A1 . A1 . A1 A1 . A1 . G1 . G1')
p.e(1, 'rev', 56, 48).e(2, 'bpmd', 74, 42).e(3, 'cho', 50, 70)

p = P_('DiscoVlv', 118, 4, 53)
p.d('D1', 'BD-Dry1', 'X...x...x...x...').d('D2', 'SD-Disco', '....X.......X...').d('D6A', 'HH-Nrm1C', 'xx..xx..xx..xx..').d('D6B', 'HH-Nrm1O', '..x...x...x...x.').d('D5', 'Tambouri', '....x..x....x..x', pan=26).d('D3', 'Cng-Hi1', '..x....x..x..x..', pan=-24).d('D4', 'Clp-R&B1', '....x.......x...', -4, fx=1)
p.y('S1', 'E Bass', 'E2 . E3 . E2 . E3 . E2 . E3 . D2 . D3 . | C2 . C3 . C2 . C3 . D2 . D3 . D#2 . D#3 .', 1)
p.y('S2', 'Strings', 'B4 - - - - - - - E5 - - - D5~ - B4 - | C5 - - - - - - - D5 - - - F#5~ - - - | G5 - - - - - - - E5 - - - F#5~ - G5 - | E5 - - - - - - - D5 - - - B4 - - -', 2, fx=1)
p.y('S3', 'FunkGtr', '. . E4 E4 . . E4 . . E4 . E4 . . D4 . | . . C4 C4 . . C4 . . D4 . D4 . . D4 .', fx=3, pan=-20); p.y('S4', 'RhodesCh', 'E4 - - . . . E4 . . . . . D4 . . . | C4 - - . . . C4 . . . D4 - - . . .', fx=3)
p.e(1, 'rev', 50, 44).e(2, 'bpmd', 88, 40).e(3, 'pha', 36, 60)

p = P_('MetalWrk', 125, 4)
p.d('D1', 'BD-Dist6', 'X.....x.x..x....X.....x.x.x.....').d('D2', 'SD-Ambi2', '....X.......X...').d('D3', 'Junk1', '..x..x....x..x..', pan=-34, fx=2).d('D4', 'Junk2', '.......x.......x', pan=34, fx=2).d('D6A', 'HH-Syn2C', 'x.xxx.xxx.xxx.xx').d('D7A', 'Rev-SD1', '..........................x.....')
p.y('S1', 'GrowlBs', 'F1 F1 . F1 . F1! F1 . F1 . Ab1 . F1 E1! . F1', 1, fx=3).m('S1', 'ed1', wob(30, 90, 2))
p.y('S2', 'RingBell', '. . . . . . . . C4 - - - - - . . | ' + R(16), fx=1); p.y('S3', 'DarkPad', H('F3', 32) + ' ' + H('Ab3', 16) + ' ' + H('G3', 16), 1, fx=1); p.y('S4', 'Scream', R(48) + ' | . . . . . . . . C5 - B4~ - Ab4 - - -', -3, fx=2)
p.e(1, 'rev', 78, 52).e(2, 'ring', 70, 40).e(3, 'dist', 46, 74)

p = P_('Dembow', 96, 4)
p.d('D1', 'BD-Def', 'X...x...x...x...').d('D2', 'SD-88 3', '...x..x....x..x.').d('D3', 'Timb-Hi1', '...x..x....x..xx', -3, pan=24).d('D4', 'Timb-Lo1', '.......x.......x', -2, pan=-24).d('D6A', 'HH-88 C', 'x.x.x.x.x.x.x.x.').d('D5', 'Shaker2', 'xxxxxxxxxxxxxxxx')
p.y('S1', '88 Bass', 'A1 - - A1 - - A1 . F1 - - F1 - - F1 . | G1 - - G1 - - G1 . E1 - - E1 - - E1 .')
p.y('S2', 'Marimba', 'A4 . . C5 . . E5 . A4 . . C5 . . F5 . | G4 . . B4 . . D5 . E4 . . G#4 . . B4 .', 1, fx=2); p.y('S3', 'SuperSaw', R(32) + ' | ' + H('E4', 8) + ' ' + H('F4', 8) + ' ' + H('D4', 8) + ' ' + H('B3', 8), 0, fx=1); p.y('S4', 'Flute', R(32) + ' | A4 - - C5~ - - B4 - A4 - - . . . . . | G4 - - B4~ - - A4 - G#4 - - - E4 - - .', fx=2, pan=-12)
p.e(1, 'rev', 56, 46).e(2, 'bpmd', 88, 42).e(3, 'cho', 40, 40)

p = P_('AfroPerc', 121, 4, 56)
p.d('D1', 'BD-Dry3', 'X...x...x...x...').d('D2', 'Djmb-1a', 'x..x..x...x.x...', pan=-20).d('D3', 'Djmb-1b', '..x..x..x..x..xx', -2, pan=20).d('D4', 'Udu', '....x.....x..x..', fx=2).d('D5', 'Cabasa1', 'x.xxx.xxx.xxx.xx', pan=28).d('D6A', 'Claves', 'x..x..x...x.x...', -2, pan=-30).d('D6B', 'HH-Nrm2O', '..x...x...x...x.').d('D7A', 'Clp-R&B1', '....x.......x...', -2, fx=1)
p.y('S1', 'DeepSine', 'D2 . . D2 . . . . F2 . . D2 . . C2 . | D2 . . D2 . . . . A1 . . C2 . . . .', 1); p.y('S2', 'Kalimba', 'D4 . F4 . A4 . . F4 . . C5 . A4 . . . | D4 . F4 . G4 . . F4 . . D4 . C4 . . .', fx=2)
p.y('S3', 'Min7Stab', '. . . D4 . . . . . . D4 . . . . . | . . . . . . . . . . C4 . . . . .', fx=2); p.y('S4', 'Choir', R(32) + ' ' + H('A4', 8) + ' ' + H('C5', 8) + ' ' + H('G4', 16), 1, fx=1)
p.e(1, 'rev', 60, 48).e(2, 'bpmd', 74, 48).e(3, 'pha', 40, 40).acc(44)

p = P_('WestSide', 94, 4, 54)
p.d('D1', 'BD-R&B', 'X......x..x.....X......x..xx....').d('D2', 'SD-R&B1', '....X.......X...').d('D4', 'Clp-R&B1', '....x.......x...', fx=1).d('D6A', 'HH-Nrm2C', 'x.x.x.x.x.x.x.x.').d('D5', 'SleighBl', 'x...x...x...x...', pan=24)
p.y('S1', 'Rubber', 'F1 - - F1 . . Ab1 - . . Bb1 - . . C2 . | F1 - - F1 . . Eb1 - . . F1 - . . Ab1~ F1', 1, glide=40)
p.y('S2', 'SineLead', 'C6 - - - Bb5~ - Ab5 - - - - . F5 - Ab5~ - | Bb5 - - - Ab5~ - F5 - - - - . . . . . | C6 - - - Eb6~ - C6 - - - Bb5 . Ab5 - Bb5~ - | F5 - - - - - - - . . . . . . . .', fx=2)
p.y('S3', 'PianoChd', 'F4 . . . F4 . . . F4 . . . F4 . . . | F4 . . . F4 . . . Bb3 . . . Bb3 . . .', 1); p.y('S4', 'Strings', H('C5', 16) + ' ' + H('Ab4', 8) + ' ' + H('Bb4', 8), 0, fx=1)
p.e(1, 'rev', 44, 42).e(2, 'bpmd', 95, 40).e(3, 'cho', 30, 40)

p = P_('VoxBox', 126, 4)
p.d('D1', 'BD-99 1', 'X...x...x...x...').d('D2', 'Clp-99 1', '....x.......x...', fx=1).d('D6B', 'HH-Syn1O', '..x...x...x...x.', 1).d('D6A', 'HH-Syn1C', 'x.xxx.xxx.xxx.xx').d('D3', 'SynPerc5', '.....x....x.....', pan=-26, fx=2)
p.y('S1', 'HooverBs', 'G1 . G1 G2 . G1 . G1 Bb1 . Bb2 . C2 . C3 .'); p.y('S2', 'MinStab', 'G3 - - - . . G3 - . . F3 - - - . . | Eb3 - - - . . F3 - . . G3 - - - . .', 1, fx=3, env=90)
p.y('S3', 'TalkLead', R(32) + ' | . . . . D4 - . . . . D4 - F4~ - . . | . . . . C4 - . . . . D4 - G4~ - F4 -', fx=2); p.y('S4', 'SawPluck', 'G4 . D4 . Bb4 . D4 . G4 . D4 . C5 . D4 .', -1, fx=2, pan=16)
p.e(1, 'rev', 50, 44).e(2, 'bpmd', 88, 50).e(3, 'talk', 20, 60).m(3, 0, lambda x: [0, 30, 64, 96, 127, 64, 30, 96][int(x * 8)])

p = P_('Twelve8', 108, 4, 50, beat=2, last=12)
p.d('D1', 'BD-Dry4', 'X.....x.....X..x..x.....').d('D2', 'SD-Dry2', '...X.....X..').d('D6A', 'HH-Nrm2C', 'xxxxxxxxxxxx').d('D3', 'Cng-Hi2', '..x..x..x..x', pan=-26).d('D4', 'Cng-Lo2', 'x...x...x...', pan=26).d('D7B', 'Rid-99 2', 'x..x..x..x..')
p.y('S1', 'E Bass', 'A1 . . . . A1 C2 . . . . D2 | E2 . . . . D2 C2 . . . B1 .', 1); p.y('S2', 'HouseOrg', 'A3 - . . . . A3 . . . . . | D4 - . . . . E4 . . . . .', fx=1, env=110)
p.y('S3', 'E Piano', 'E5 . C5 A4 . . . . G4 A4 . . | F#5 . D5 A4 . . . . B4 G#4 . . | A5 . E5 C5 . . . . B4 C5 . . | D5 . A4 F#4 . . E4 . G#4 B4 . .', fx=2)
p.e(1, 'cho', 60, 40).e(2, 'bpmd', 68, 44).e(3, 'rev', 40, 40).acc(46)

p = P_('HalfTime', 150, 4)
p.d('D1', 'BD-Def', 'X.....x.............x...x.......').d('D2', 'SD-Ambi1', '........X...............X.......', 1, fx=1).d('D3', 'SD-Picl2', '...............x.............x.x', -6, pan=18).d('D6A', 'HH-99 3C', 'x...x...x..xx...').d('D7A', 'Crs-99 1', 'x' + '.' * 63, fx=1)
p.y('S1', 'WobbleBs', 'E1 - - - - - - - . . . . E1 - G1 - | F1 - - - - - - - . . . . F1 - E1 -', 2).m('S1', 'mspd', lambda x: [92, 92, 104, 92, 98, 92, 110, 104][int(x * 8)], True)
p.y('S2', 'SquPad', H('B3', 16) + ' ' + H('C4', 16) + ' ' + H('E4', 16) + ' ' + H('D4', 16), 1, fx=2); p.y('S3', 'FM Bell', '. . . . . . B5 . . . G5 . . . . . | . . . . . . C6 . . . A5 . . F5 . .', fx=2)
p.e(1, 'rev', 70, 50).e(2, 'mdly', 88, 54).e(3, 'dist', 50, 80)

p = P_('PixelRun', 150, 4)
p.d('D1', 'BD-Syn8', 'X...x...X...x.x.').d('D2', 'SD-Syn2', '....x.......x...').d('D6A', 'HH-Syn3C', 'x.x.x.x.x.x.x.xx')
p.y('S1', 'ChipLead', 'C5 E5 G5 C6 G5 E5 C5 E5 A4 C5 E5 A5 E5 C5 A4 C5 | F4 A4 C5 F5 C5 A4 F4 A4 G4 B4 D5 G5 D5 B4 G4 B4', -3, env=66, fx=2); p.y('S2', 'Rubber', 'C2 . C3 . C2 . C3 . A1 . A2 . A1 . A2 . | F1 . F2 . F1 . F2 . G1 . G2 . G1 . G2 .')
p.y('S3', 'ChipLead', 'G5 - - - E5 - C5 - E5 - - - - - . . | A5 - - - F5 - C5 - D5 - - - B4 - . . | C6 - - - G5 - E5 - A5 - - - - - . . | F5 - - - A5 - C6 - B5 - - - G5 - . .', 1, ed1=20)
p.e(1, 'deci', 30, 50).e(2, 'bpmd', 74, 36).e(3, 'rev', 30, 30)

p = P_('Downtown', 88, 4, 57)
p.d('D1', 'BD-Ambi', 'X.........x.....X......x..x.....').d('D2', 'SD-Brk4', '....X.......X...').d('D6A', 'HH-OldC', 'x.x.x.x.x.x.x.x.').d('D3', 'RM-DDD', '.......x..............x..x......', pan=20, fx=2)
p.y('S1', 'SubSaw', 'C2 - . . . . C2 . . . . G1 Bb1 . . . | C2 - . . . . C2 . . . Eb2 . F2 . . . | Ab1 - . . . . Ab1 . . . . Eb2 C2 . . . | G1 - . . . . G1 . . . B1 . D2 . . .', 1); p.y('S2', 'StrChord', H('C4', 32) + ' ' + H('Ab3', 16) + ' ' + H('G3', 16), 0, fx=1)
p.y('S3', 'MuteTpt', '. . . . . . . . G4 - - Bb4~ - - C5 - | - - - - ' + R(12) + ' | . . . . . . . . C5 - - Eb5~ - - D5 - | - - - - B4 - - - ' + R(8), 1, fx=2, mod=('tri', 'pitch', 58, 7)); p.y('S4', 'E Piano', '. . Eb4 . . G4 . . . . . . . . . . | . . Eb4 . . G4 . . Bb4 . . . . . . .', -2, fx=2, pan=-16)
p.e(1, 'rev', 70, 48).e(2, 'bpmd', 95, 48).e(3, 'pha', 30, 50)

p = P_('PWM Pads', 100, 4, loud=-25.5)
p.d('D1', 'BD-88 1', 'x.......x..x....').d('D2', 'RM-88', '....x.......x..x', fx=2).d('D6A', 'HH-88 C', '..x...x...x...x.').d('D4', 'Clp-88 1', '............x...', -4, fx=1)
C4 = lambda *a: ' '.join(H(x, 16) for x in a)
p.y('S1', 'DeepSine', C4('A1', 'F1', 'C2', 'G1'), 0); p.y('S2', 'JunoPad', C4('E4', 'F4', 'E4', 'D4'), 3, fx=3); p.y('S3', 'JunoPad', C4('C4', 'C4', 'G3', 'B3'), 3, fx=3, pan=-24); p.y('S4', 'JunoPad', C4('A3', 'A3', 'C4', 'G3'), 3, fx=3, pan=24)
p.y('S5', 'Harp', 'A4 . E5 . C5 . . . B4 . E5 . . . . . | A4 . F5 . C5 . . . A4 . C5 . . . . . | G4 . E5 . C5 . . . G5 . E5 . . . . . | G4 . D5 . B4 . . . D5 . G5 . . . . .', 1, fx=2)
p.e(1, 'rev', 80, 54).e(2, 'bpmd', 88, 56).e(3, 'cho', 30, 56)

p = P_('DroneLab', 70, 4, loud=-27.)
p.y('S1', 'Reese', H('D2', 64), 0, fx=1); p.y('S2', 'SweepPad', H('A3', 32) + ' ' + H('G3', 32), 4, fx=3); p.y('S3', 'Wind', H('D4', 64), -2, fx=1); p.y('S4', 'CombFX', '. . . . D4 ' + R(27) + ' | . . . . . . . . . . A3 ' + R(21), 1, fx=2); p.y('S5', 'Choir', R(32) + ' ' + H('D5', 16) + ' ' + H('C5', 16), 2, fx=1)
p.d('D4', 'Taiko-Op', 'x' + '.' * 63, 2, fx=1).e(1, 'rev', 120, 84).e(2, 'mdly', 92, 74).e(3, 'pha', 10, 60)

p = P_('SoulChop', 86, 4, 60)
p.d('D1', 'BD-Break', 'X..x......x.....X.....x...xx....').d('D2', 'SD-Dry5', '....X.......X......xX.......X...').d('D6A', 'HH-OldC', 'x.x.x.x.x.x.x.x.').d('D5', 'Tambouri', '....x.......x...', pan=22).d('D3', 'SD-Crckl', '..............x.', -7)
p.y('S1', 'E Bass', 'F1 . . F1 . . Ab1 . . . C2 . . Bb1 . . | Db2 . . Db2 . . C2 . . . Bb1 . . . E1 .', 1); p.y('S2', 'RhodesCh', H('F3', 5) + ' . . . . . F3 . . F3 . . | ' + H('Db4', 5) + ' . . . . . C4 - - . . .', fx=3)
p.y('S3', 'Brass', R(16) + ' | . . . . . . . . Db4 . . C4 - - . . | ' + R(16) + ' | . . . . . . . . F4 . . Eb4~ - C4 - .', 0, fx=1); p.y('S4', 'Sax', 'C5 - Ab4~ - F4 - - . . . . . . . . . | ' + R(16) + ' | C5 - Eb5~ - F5 - - - Eb5~ - C5 - . . . . | ' + R(16), -1, fx=2, pan=14)
p.e(1, 'rev', 44, 42).e(2, 'bpmd', 95, 44).e(3, 'pha', 24, 40).acc(50)

# ---- slow, heavy, warm: what two triodes are for
UB = 'G1 - - - - - - - G1 - - - F1~ - G1 - | G1 - - - - - - - Bb1 - - - A1~ - F1 - | Eb1 - - - - - - - Eb1 - - - D1~ - Eb1 - | F1 - - - - - - - D1 - - - F#1 - - -'
p = P_('Undertow', 76, 4)
p.d('D1', 'BD-Ambi', 'X.....x...X.....X.....x...X..x..', 1).d('D2', 'SD-Ambi1', '....X.......X...', 1, fx=1).d('D3', 'SD-Brk1', '....x.......x..........x.x......', -5, pan=-10).d('D6A', 'HH-OldC', 'x.x.x.x.x.x.x.x.').d('D6B', 'HH-OldO', '..............x.' + '.' * 16)
p.d('D4', 'RM-Ambi2', '..........x............x......x.', -3, fx=2, pan=24).d('D5', 'Tambouri', '....x.......x...', 1, pan=-26).d('D7B', 'Rid-Edg1', 'x...x...x...x...', -2)
p.y('S1', 'Reese', UB, 1.5).y('S5', 'DeepSine', UB, -1).y('S2', 'DarkPad', ' '.join(H(a, 16) for a in ('G3', 'Bb3', 'Eb3', 'D3')), 2, fx=3)
p.y('S3', 'Strings', H('D5', 16) + ' ' + H('D5', 8) + ' ' + H('C5', 8) + ' ' + H('Bb4', 16) + ' ' + H('A4', 16), 1, fx=1)
p.y('S4', 'E Piano', '. . . . D4 . . G4 . . Bb4 . A4 . . . | F4 - - - . . . . . . . . . . . . | . . . . G4 . . Bb4 . . D5 . C5 . . . | A4 - - - . . F#4 . D4 . . . . . . .', 1, fx=2)
p.e(1, 'rev', 88, 60).e(2, 'bpmd', 95, 54).e(3, 'cho', 22, 50).acc(44)
p = P_('Undertw2', 76, 4)
p.d('D1', 'BD-Ambi', 'X.....x.x.X.....X.....x.x.X..x..', 1).d('D2', 'SD-Ambi1', '....X.......X.......X.......X.x.', 1, fx=1).d('D3', 'SD-Brk1', '....x..x.x..x.......x..x.x..x..x', -3, pan=-10).d('D6A', 'HH-OldC', 'xxx.xxx.xxx.xxx.').d('D6B', 'HH-OldO', '..............x.')
p.d('D4', 'Tom-NrmL', '.' * 48 + '..........x.x.xx', 1, fx=1, pan=20).d('D5', 'Tambouri', 'x.x.x.x.', 1, pan=-26).d('D7B', 'Rid-Edg2', 'x...x...x...x...', 1).d('D7A', 'Crs-Norm', 'x' + '.' * 63, 1, fx=1)
p.y('S1', 'Reese', UB, 1.5).y('S5', 'DeepSine', UB, -1).y('S2', 'DarkPad', ' '.join(H(a, 16) for a in ('G3', 'Bb3', 'Eb3', 'D3')), 2, fx=3)
p.y('S3', 'Strings', H('G5', 16) + ' ' + H('F5', 16) + ' ' + H('D5', 8) + ' ' + H('Eb5', 8) + ' ' + H('D5', 8) + ' ' + H('A5', 8), 2.5, fx=1)
p.y('S4', 'DistLead', H('G3', 12) + ' F3~ - G3 - | ' + H('G3', 8) + ' ' + H('Bb3', 4) + ' ' + H('A3', 4) + ' | ' + H('Eb3', 12) + ' D3~ - Eb3 - | ' + H('F3', 8) + ' ' + H('D3', 4) + ' ' + H('F#3', 4), 1, fx=1).m('S4', 'cut', up(48, 84))
p.e(1, 'rev', 88, 60).e(2, 'bpmd', 95, 54).e(3, 'cho', 22, 50).acc(44)

p = P_('Concrete', 91, 4, 60)
p.d('D1', 'BD-Hip', 'X..x...x..x.....X......x..xx....', 1).d('D2', 'SD-Brk4', '....X.......X...', 1).d('D3', 'SD-Dry3', '....x..x.x..x.......x..x....x..x', -5, pan=-12).d('D6A', 'HH-Nrm1C', 'x.x.x.xxx.x.x.x.').d('D6B', 'HH-Nrm1O', '..............x.' + '.' * 16)
p.d('D5', 'Tambouri', '....x.......x...', pan=-24).d('D4', 'RM-Dry', '..........x.....' + '......x.......x.', -3, pan=22, fx=2)
CB = 'A1 - - A1 . . . C2 - . A1 . G1 - . . | F1 - - F1 . . . A1 - . F1 . E1 - . . | D2 - - D2 . . . F2 - . D2 . C2 - . . | E1 - - E1 . . . G#1 - . B1 . E2 - D2 .'
p.y('S1', 'SubSaw', CB, 1.5).y('S5', 'Upright', CB, -1).y('S2', 'DubChord', H('A3', 6) + ' . . . . A3 . . . . . | ' + H('F3', 6) + ' . . . . F3 . . . . . | ' + H('D4', 6) + ' . . . . D4 . . . . . | ' + H('E3', 6) + ' . . . . E3 . . . . .', 1.5, fx=3, res=16, cut=62, env=96).ch('S2', 'm7', 'M7', 'm7', '7s')
p.y('S3', 'Strings', H('E5', 14) + ' . . | ' + H('E5', 14) + ' . . | ' + H('F5', 14) + ' . . | ' + H('D5', 14) + ' . .', 1, fx=1)
p.y('S4', 'Vibes', R(32) + ' | . . . . . . A4 . C5 . . D5 . . E5 . | . . . . D5 . . B4 . . G#4 . . . . .', 1, fx=2, pan=16)
p.e(1, 'rev', 40, 44).e(2, 'bpmd', 88, 46).e(3, 'pha', 22, 46).acc(48)

p = P_('Breaker', 127, 4)
p.d('D1', 'BD-Break', 'X..x......x.x...X..x..x...x.....', 1).d('D2', 'SD-Brk2', '....X..x.x..X..x' * 3 + '....X..x.x..X.xx', 1).d('D3', 'SD-Brk4', '....x.......x...', -2, pan=-10).d('D6A', 'HH-CrspC', 'x.xxx.xxx.xxx.xx').d('D6B', 'HH-CrspO', '..x.......x.....')
p.d('D4', 'Cng-Hi2', '...x..x....x..x.', -2, pan=26).d('D5', 'Tambouri', 'x.x.x.x.x.x.x.x.', pan=-26).d('D7A', 'Crs-99 2', 'x' + '.' * 63, fx=1)
p.y('S1', 'GrowlBs', 'A1 A1 . A1 . . A1 . C2 . A1 . G1 . E1 G1 | A1 A1 . A1 . . A1 . D2 . C2~ A1 . G1 . G1', 1.5, res=36).y('S5', 'DeepSine', 'A1 - - - - - - - C2 - - - G1 - - - | A1 - - - - - - - D2 - - - G1 - - -', 0)
p.y('S2', 'RaveMin', 'A3 . . A3 . . A3 . . . . . . . . . | ' + R(16) + ' | A3 . . A3 . . A3 . . . . . . . C4 . | . . C4 . . . . . . . . . . . . .', 1, fx=2); p.y('S3', 'Strings', H('E5', 16) + ' ' + H('D5', 16) + ' ' + H('C5', 16) + ' ' + H('D5', 8) + ' ' + H('G5', 8), 1.5, fx=1)
p.y('S4', 'OrchHit', 'A3 ' + R(47) + ' | . . . . . . . . . . G3 . . G3 . .', 2, fx=1); p.e(1, 'rev', 56, 48).e(2, 'bpmd', 74, 44).e(3, 'dist', 40, 70)

p = P_('Chamber', 100, 4, 54)
p.d('D1', 'BD-R&B', 'X.....x...x.....X..x..x...x...x.', 1).d('D2', 'SD-R&B1', '....X.......X...', 1, fx=1).d('D3', 'SD-Dry5', '....x..x....x..x', -5).d('D6A', 'HH-Nrm2C', 'x.x.x.x.x.x.x.x.').d('D6B', 'HH-Nrm2O', '......x.........').d('D5', 'Shaker2', 'x.xxx.xxx.xxx.xx', -2, pan=-24).d('D7A', 'Crs-Norm', 'x' + '.' * 63, fx=1)
p.y('S1', 'E Bass', 'C2 - - C2 . . . . G1 - - . Bb1 - . . | Ab1 - - Ab1 . . . . Eb2 - - . C2 - . . | F1 - - F1 . . . . C2 - - . Ab1 - . . | G1 - - G1 . . . . D2 - - . B1 - . .', 1.5)
p.y('S5', 'DeepSine', ' '.join(H(a, 15) + ' .' for a in ('C2', 'Ab1', 'F1', 'G1')), -1); p.y('S2', 'StrChord', ' '.join(H(a, 15) + ' .' for a in ('C4', 'Ab3', 'F3', 'G3')), 3, fx=1)
p.y('S3', 'Harp', 'C5 . G4 . Eb4 . G4 . C5 . Eb5 . G5 . Eb5 . | C5 . Ab4 . Eb4 . Ab4 . C5 . Eb5 . Ab5 . Eb5 . | C5 . Ab4 . F4 . Ab4 . C5 . F5 . Ab5 . F5 . | B4 . G4 . D4 . G4 . B4 . D5 . G5 . F5 .', 0, fx=2, pan=14)
p.y('S4', 'Choir', H('G5', 16) + ' ' + H('Eb5', 16) + ' ' + H('F5', 16) + ' ' + H('D5', 16), 2, fx=1); p.e(1, 'rev', 84, 56).e(2, 'bpmd', 88, 48).e(3, 'cho', 30, 50).acc(46)

p = P_('Basement', 123, 4, 57)
p.d('D1', 'BD-99 2', 'X...x...x...x...', 1).d('D2', 'Clp-R&B1', '....x.......x...', 1, fx=1).d('D3', 'SD-Dry1', '....x.......x..x', -4).d('D6B', 'HH-99 1O', '..x...x...x...x.', 1).d('D6A', 'HH-99 1C', 'x..xx..xx..xx..x').d('D4', 'RM-DDD', '...x..x....x..x.', -2, fx=2, pan=22).d('D5', 'Cng-Lo1', '......x..x......', pan=-24)
p.y('S1', 'OrganBs', 'F1 . . F1 . . F1 . . Ab1 . . C2 . Eb2 . | F1 . . F1 . . F1 . . Ab1 . . Bb1 . . . | Db2 . . Db2 . . Db2 . . F2 . . Ab1 . . . | C2 . . C2 . . C2 . . E2 . . G1 . . .', 1)
p.y('S5', 'DeepSine', ' '.join(H(a, 15) + ' .' for a in ('F1', 'F1', 'Db2', 'C2')), -1); p.y('S2', 'Min7Stab', '. . F3 - . . F3 . . . F3 - - . . . | . . F3 - . . F3 . . . . . . . . . | . . Db4 - . . Db4 . . . Db4 - - . . . | . . C4 - . . C4 . . . C4 - - . . .', 2, fx=2).ch('S2', 'm7', 'm7', 'M7', '7s').m('S2', 'cut', arch(56, 84))
p.y('S3', 'Strings', H('C5', 32) + ' ' + H('Ab4', 16) + ' ' + H('Bb4', 16), 2, fx=1); p.y('S4', 'Vibes', R(8) + ' C5 . . Eb5 . . F5 . | . . . . ' + R(12) + ' | ' + R(8) + ' Ab5 . . G5 . . F5 . | . . Eb5 . ' + R(12), 0, fx=2, pan=16)
p.e(1, 'rev', 60, 50).e(2, 'bpmd', 88, 50).e(3, 'cho', 30, 50); p.p.chain = 2

p = P_('Voltage', 113, 4)
p.d('D1', 'BD-Dry4', 'X...x...x...x..xX...x...x..xx...', 1).d('D2', 'SD-Dry6', '....X.......X...', 1).d('D3', 'Clp-99 1', '....x.......x.......x.......x.x.', -1, fx=1).d('D6A', 'HH-Nrm1C', 'xxx.xxx.xxx.xxx.').d('D6B', 'HH-Nrm1O', '..x...x...x...x.', -1).d('D5', 'Tambouri', 'x.x.x.x.', pan=-26).d('D7A', 'Crs-99 1', 'x' + '.' * 63, fx=1)
VB = 'E1 . E1 E2 . E1 G1 . A1 . . A1 G1 . E1 . | E1 . E1 E2 . E1 G1 . B1 . A1 . G1 . D1 . | C2 . C2 C3 . C2 E2 . D2 . . D2 C2 . B1 . | A1 . A1 A2 . A1 C2 . B1 . . B1 B1 . D#2 .'
p.y('S1', 'DistBass', VB, 2).y('S5', 'SubSaw', VB, -1).y('S2', 'HouseOrg', H('E4', 7) + ' . . . . . E4 - . . | ' + H('E4', 7) + ' . . . . . D4 - . . | ' + H('C4', 7) + ' . . . . . C4 - . . | ' + H('A3', 7) + ' . . . . . B3 - . .', 1, fx=3, env=104)
p.y('S3', 'Strings', H('B5', 16) + ' ' + H('G5', 16) + ' ' + H('E5', 8) + ' ' + H('G5', 8) + ' ' + H('F#5', 8) + ' ' + H('D#5', 8), 2, fx=1); p.y('S4', 'SyncLead', R(32) + ' | . . . . G4 - E4 . . . G4 - A4~ - B4 . | . . . . E4 - A4 . . . F#4 - - - . .', 0, fx=2)
p.e(1, 'rev', 50, 46).e(2, 'bpmd', 88, 44).e(3, 'pha', 24, 50)

p = P_('Init', 120)
for a, w in zip('D1 D2 D3 D4 D5 D6A D6B D7A D7B'.split(), ('BD-99 1', 'SD-99 1', 'RM-88', 'Clp-99 1', 'Tom-99', 'HH-99 1C', 'HH-99 1O', 'Crs-99 1', 'Rid-99 1')): p.d(a, w, '.')
for a, w in zip('S1 S2 S3 S4 S5'.split(), ('MoogBass', 'Min7Stab', 'SawLead', 'WarmPad', 'FM Bell')): p.y(a, w, '.')
p.set('S2', fx=2).set('S3', fx=2).set('S4', fx=1).set('S5', fx=2).set('D4', fx=1).e(1, 'rev', 56, 48).e(2, 'bpmd', 88, 50).e(3, 'cho', 30, 50); p.init = 1

ORDER = 'Undertow|Undertw2|Concrete|Breaker|Chamber|Basement|Voltage|Trap 808|WestSide|BoomBap1|BigBeats|Jungle 1|HalfTime|Downtown|LoFi Tea|SoulChop|TubeHous|DiscoVlv|DeepDub|Elektro|TranceUp|Warehous|Hoover92|MetalWrk|Dembow|AfroPerc|VoxBox|Twelve8|PixelRun|PWM Pads|Ambient1|DroneLab|Init'.split('|')
OUT.sort(key=lambda x: ORDER.index(bytes(x.p.name).decode().strip())); assert len(OUT) == len(ORDER)

if __name__ == '__main__':
    songs = []; base_l = {}
    for x in OUT:
        if getattr(x, 'init', 0):          # no notes to hear: the middle of what the others came to
            for i in x.at:
                v = [y.p.q[i][Q['level']] for y in OUT[:-1] if i in y.at]; w = DN[x.p.q[i][Q['wave']]] if i < 9 else 0; x.p.q[i][Q['level']] = int(np.median(v))
            continue
        a = x.mix(); songs.append((bytes(x.p.name).decode(), a))
        if '-v' in sys.argv:
            m = a.mean(0); F = np.abs(np.fft.rfft(m)) ** 2; f = np.fft.rfftfreq(len(m), 1 / 44100); g = [i for i in range(14) if i in x.at and x.p.q[i][Q['level']] >= 127]
            print('%-8s int %.1f peak %.2f ' % (bytes(x.p.name).decode(), loud(a, .4, 'mean'), abs(a).max()) + ' '.join('%4.0f' % (10 * np.log10(F[(f >= u) & (f < v)].sum() / F.sum())) for u, v in ((20, 100), (100, 250), (250, 800), (800, 2500), (2500, 7000), (7000, 18000))), 'levels', [x.p.q[i][Q['level']] for i in sorted(x.at)], 'at the top' if g else '', g or '', flush=True)
    if '--wav' in sys.argv: import pickle; pickle.dump(songs, open('/tmp/t/songs.pkl', 'wb'))
    L.pat_pack.restype = C.c_uint32
    data = bytearray(); at = [0]
    for s in OUT:
        q = Pat(); C.memmove(C.byref(q), C.byref(s.p), C.sizeof(q)); L.eng_sane(C.byref(q)); L.pat_trim(C.byref(q))
        buf = (C.c_uint8 * 4084)(); n = L.pat_pack(C.byref(q), buf, 4084); assert n, bytes(s.p.name)
        z = Pat(); assert L.pat_unpack(buf, n, C.byref(z)) == 0 and bytes(z) == bytes(q)
        data += bytes(buf[:n]); at.append(len(data)); s.p = q
    o = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_patterns.py */', '#pragma once', '#define NFACT %du' % len(OUT),
         'static const uint32_t FACT[NFACT + 1u] = {%s};' % ', '.join(map(str, at)), 'static const uint8_t FACT_DATA[%d] = {' % len(data)]
    o += ['    ' + ', '.join(map(str, data[i:i + 32])) + ',' for i in range(0, len(data), 32)] + ['};']
    open(os.path.join(here, '..', 'patterns.h'), 'w').write('\n'.join(o) + '\n'); print(len(OUT), 'patterns,', len(data), 'bytes')
    if '--pat' in sys.argv:               # each whole, for the tests
        for i, s in enumerate(OUT): open(os.path.join(sys.argv[sys.argv.index('--pat') + 1], '%02d.pat' % (i + 1)), 'wb').write(bytes(s.p))
