#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""app/patterns.h: the factory patterns, written here and packed by the firmware's own dsp/pat.c."""
import ctypes as C, math, os, re, subprocess, sys, tempfile
here = os.path.dirname(os.path.abspath(__file__)); dsp = os.path.join(here, '..', 'dsp'); inc = os.path.join(here, '..', '..', 'base', 'include')
so = os.path.join(tempfile.mkdtemp(), 'e.so')
subprocess.check_call('cc -O1 -shared -fPIC -w -DPLAT_HOST -I%s -I%s -o %s %s/*.c -lm' % (inc, dsp, so, dsp), shell=True)
L = C.CDLL(so)
h = open(os.path.join(dsp, 'engine.h')).read()
class Fx(C.Structure): _fields_ = [(x, C.c_uint8) for x in ('type', 'e1', 'e2', 'mot')]
class Pat(C.Structure):
    _fields_ = [('magic', C.c_uint32), ('name', C.c_uint8 * 8), ('bpm10', C.c_uint16)] + [(x, C.c_uint8) for x in 'len beat last swing roll scale centre chain'.split()] + [
        ('fx', Fx * 3), ('lpf12', C.c_uint8), ('rsv', C.c_uint8 * 3), ('q', (C.c_uint8 * 32) * 16), ('trig', (C.c_uint8 * 16) * 11), ('note', (C.c_uint8 * 128) * 5),
        ('gate', (C.c_uint8 * 128) * 5), ('motp', C.c_uint8 * 24), ('motq', C.c_uint8 * 24), ('mot', (C.c_uint8 * 128) * 24)]
Q = {n[2:].lower(): i for i, n in enumerate(re.search(r'enum \{ (Q_WAVE.*?), NQ', h, re.S)[1].replace('\n', '').replace(' ', '').split(','))}
PART = {n: i for i, n in enumerate('D1 D2 D3 D4 D5 D6A D6B D7A D7B S1 S2 S3 S4 S5 DA SA'.split())}
DN = [l.split('\t')[0] for l in open(os.path.join(here, 'drums.txt')) if l.strip()]
OSC = 'wave dual chord uni ring sync cross vpm ws add comb form noise pcmc pcmw aud'.split()
FX = 'rev bpmd sdly mdly grain cho pha ring talk pitch comp dist deci eq lpf hpf'.split()
PCM = re.findall(r'"([^"]+)"', open(os.path.join(dsp, 'pcm.h')).read().split('PCM_NAME')[1])
SHAPE = {'saw': 0, 'squ': 1, 'pulse': 1, 'tri': 2, 'sin': 3, 'ns': 4}
MT = {'saw': 0, 'squ': 1, 'tri': 2, 'sh': 3, 'eg': 4}; MD = {'pitch': 0, 'ed1': 1, 'ed2': 2, 'cut': 3, 'amp': 4, 'pan': 5}
SEMI = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}
def note(s): return 12 * (int(s[-1]) + 1) + SEMI[s[0]] + s.count('#') - s[1:].count('b')
def owave(o, w):
    if o in ('pcmc', 'pcmw'): return PCM.index(w)
    if o in ('dual', 'ring', 'cross'): a, b = w.split('+'); return SHAPE[a] * 5 + SHAPE[b]
    if o == 'uni': return SHAPE[w[:-1]] + 4 * (int(w[-1]) - 3)
    if o == 'ws': return int(w) - 1
    return SHAPE.get(w, 0)
OUT = []
class P_:
    def __init__(s, name, bpm, bars=1, swing=50, **k):
        s.p = Pat(); L.eng_defaults(C.byref(s.p)); p = s.p; s.nm = 0
        for i, c in enumerate('%-8s' % name): p.name[i] = ord(c)
        p.bpm10 = round(bpm * 10); p.len = bars; p.swing = swing
        for a, v in k.items(): setattr(p, a, v)
        s.n = bars * p.last; OUT.append(s)
    def set(s, part, **k):
        q = s.p.q[PART[part]]
        for a, v in k.items():
            if a == 'fx': q[Q['send']] = 1; q[Q['fx']] = v - 1
            elif a == 'mod':              # (type, to, speed, depth) and True when in time
                q[Q['mtype']] = MT[v[0]]; q[Q['mdst']] = MD[v[1]]; q[Q['mspd']] = v[2]; q[Q['mdep']] = 64 + v[3]; q[Q['msync']] = int(len(v) > 4)
            elif a in ('egi', 'pitch', 'pan'): q[Q[a]] = 64 + v
            elif a == 'env': q[Q['ampeg']] = 1; q[Q['egt']] = v
            elif a == 'hold': q[Q['ampeg']] = 0; q[Q['egt']] = v
            else: q[Q[a]] = v
        return s
    def d(s, part, wave, steps, **k):     # x a hit, X with the accent, . none
        i = PART[part]; s.p.q[i][Q['wave']] = DN.index(wave); st = ''.join(steps.split()); st = (st * 128)[:s.n]
        for t, c in enumerate(st):
            if c in 'xX': s.p.trig[i][t >> 3] |= 1 << (t & 7)
            if c == 'X': s.p.trig[9][t >> 3] |= 1 << (t & 7)
        return s.set(part, **k)
    def s_(s, part, osc, wave, notes, **k):       # C2 a note, C2~ into the next, - held on, . a rest, C2! the accent
        i = PART[part]; q = s.p.q[i]; q[Q['osc']] = OSC.index(osc); q[Q['wave']] = owave(osc, wave)
        tk = notes.replace('|', ' ').split(); tk = (tk * 128)[:s.n]; last = None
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
    def acc(s, d=64, sy=64): s.p.q[14][Q['level']] = d; s.p.q[15][Q['level']] = sy; return s
up = lambda a, b: (lambda x: a + (b - a) * x)
arch = lambda a, b: (lambda x: a + (b - a) * math.sin(math.pi * x))
wob = lambda a, b, n: (lambda x: a + (b - a) * (.5 - .5 * math.cos(2 * math.pi * n * x)))

# ------------------------------------------------------------------------------------------------ the patterns
p = P_('TubeHous', 124, 2, 56)
p.d('D1', 'BD-99 1', 'X...x...X...x...', level=118).d('D2', 'Clp-99 1', '....x.......x...', level=88, fx=1).d('D3', 'RM-Dry', '..x..x....x..x..', level=60, pan=-22)
p.d('D6A', 'HH-99 1C', 'x.xxx.xxx.xxx.xx', level=62, env=70).d('D6B', 'HH-99 1O', '..x...x...x...x.', level=70, env=74).d('D5', 'Shaker1', 'x.x.x.x.x.x.x.x.', level=48, pan=25)
p.s_('S1', 'pcmw', 'HsOrgan', 'A1 . . A1 . . C2 . . A1 . . G1 . . E1 | F1 . . F1 . . A1 . . F1 . . G1 . G1 .', level=104, cut=74, egi=26, env=62, drv=40)
p.s_('S2', 'pcmc', 'CH-HsPia', '. . . . . . A4 . . . . . . . . . | . . . . . . . . . . . . . . . .', level=78)
p.s_('S3', 'chord', 'saw', '. . A3 . . . . . . A3 . . . . . . | . . F3 . . . . . . F3 . . G3 . . .', level=70, ed1=56, cut=70, res=30, egi=22, env=58, fx=2)
p.e(1, 'rev', 50, 58).e(2, 'bpmd', 74, 56).e(3, 'cho', 34, 44)

p = P_('AcidTube', 130, 2, 52)
p.d('D1', 'BD-99 2', 'X...x...x...x...', level=120).d('D2', 'SD-99 1', '....X.......X...', level=84).d('D6A', 'HH-99 1C', 'x.x.x.x.x.x.x.xx', level=56, env=60).d('D6B', 'HH-99 1O', '..x...x...x...x.', level=74, env=70)
p.d('D4', 'Clp-99 2', '....x.......x..x', level=70, fx=1)
p.s_('S1', 'wave', 'saw', 'C2 C2 C3! C2 . Eb2~ C2 . C2 G2! . C2 Bb1~ C2 C3 . | C2 . C2 C3! C2 . F2~ Eb2 C2 . G1 C2~ C3! . Bb1 C2', level=104, cut=44, res=108, egi=34, env=64, drv=66, glide=58)
p.m('S1', 'cut', wob(34, 76, 1)).e(1, 'rev', 40, 50).e(2, 'bpmd', 88, 44).e(3, 'dist', 60, 80)

p = P_('BoomBap1', 90, 2, 62)
p.d('D1', 'BD-Hip', 'X..x......xx....X..x..x...x.....', level=122).d('D2', 'SD-Dry3', '....X.......X..x....X.......X...', level=108).d('D6A', 'HH-Nrm1C', 'x.x.x.x.x.x.x.xx', level=62, env=72).d('D6B', 'HH-Nrm1O', '..............x.................', level=60, env=76)
p.d('D3', 'RM-Ambi1', '.......x.........x.....x........', level=56, pan=20).d('D7B', 'Rid-Jazz', 'x...x...x...x...', level=40, pan=-24)
p.s_('S1', 'pcmw', 'A.Bass', 'D2 . . D2 . . . . . . A1 . C2 . . . | G1 . . G1 . . Bb1 . . . A1 . . . C2 .', level=108, cut=78, drv=26)
p.s_('S2', 'pcmc', 'CH-EPian', 'D4 - - - . . . . . . D4 . . . . . | G4 - - - . . . . . . . . . . . .', level=80, cut=88, fx=3)
p.s_('S3', 'pcmw', 'Vibe', '. . . . . . A4 . C5 . . . . . D5 . | . . . . . . . . Bb4 . A4 . . . . .', level=60, fx=2, pan=18)
p.e(1, 'rev', 36, 40).e(2, 'bpmd', 88, 50).e(3, 'pha', 26, 40).acc(48)

p = P_('Trap 808', 142, 2)
p.d('D1', 'BD-88 1', 'X......x..x.....X.....x...x..x..', level=120, env=112).d('D2', 'Clp-88 1', '........X...............X.......', level=104, fx=1).d('D3', 'SD-88 2', '........x...............x.....xx', level=66)
p.d('D6A', 'HH-88 C', 'x.x.x.x.x.x.x.x.x.x.x.x.x.x.x.x.', level=66, env=62, mot=2).d('D6B', 'HH-88 O', '............x...................', level=58, env=80).d('D5', 'Cowbell', '.................x..x...........', level=40, pan=30)
p.s_('S1', 'pcmw', '88Bass', 'E1 - - - - - - E1 - - G1~ - - - - - | E1 - - - - - D1 - - - C1~ - - B0 - -', level=118, glide=70, drv=48, cut=80)
p.s_('S2', 'pcmc', 'SynVox1', 'E4 - - - . . G4 - . . B4 - - - . . | F#4 - - - . . E4 - . . D#4 - - - . .', level=62, fx=2, cut=84)
p.s_('S3', 'vpm', 'sin', '. . . . B5 . . . . . E5 . . . . . | . . . . C6 . . . . . B5 . . . . .', level=48, ed1=30, ed2=13, env=70, fx=2)
p.m('D6A', 'roll', lambda x: 1 if x > .72 and x < .82 or .34 < x < .42 else 0, True); p.p.roll = 3
p.e(1, 'rev', 60, 56).e(2, 'bpmd', 88, 46).e(3, 'dist', 40, 90)

p = P_('DeepDub', 121, 4, 54)
p.d('D1', 'BD-Soft', 'X...x...x...x...', level=118).d('D4', 'Clp-R&B1', '....x.......x...', level=70, fx=1).d('D6B', 'HH-Nrm2O', '..x...x...x...x.', level=62, env=70).d('D5', 'Shaker2', 'x.xxx.xxx.xxx.xx', level=44, pan=-26).d('D3', 'Cng-Lo1', '...x..x.........', level=56, pan=30).d('D7A', 'RM-88', '.......x......x.', level=46, fx=2)
p.s_('S1', 'dual', 'sin+squ', 'F1 . . F1 . . F1 . . . C2 . . Eb1 . . | F1 . . F1 . . F1 . . . Ab1 . . Bb1 . . | Db1 . . Db1 . . Db1 . . . Ab1 . . Db1 . . | Eb1 . . Eb1 . . Eb1 . . . Bb1 . . C1 . .', level=112, ed1=30, ed2=111, cut=66)
p.s_('S2', 'chord', 'saw', '. . . F3 . . . . . . F3 . . . . . | . . . F3 . . . . . . . . . . . . | . . . Db3 . . . . . . Db3 . . . . . | . . . Eb3 . . . . . . . . Eb3 . . .', level=84, ed1=60, cut=54, res=44, egi=18, env=60, fx=2)
p.s_('S3', 'uni', 'saw6', 'C4 - - - - - - - - - - - - - - - | - - - - - - - - - - - - - - - - | Ab3 - - - - - - - - - - - - - - - | Bb3 - - - - - - - - - - - - - - -', level=44, ed1=50, cut=50, fx=3)
p.m('S2', 'cut', arch(44, 82)).e(1, 'rev', 74, 60).e(2, 'bpmd', 95, 74).e(3, 'pha', 20, 60); p.p.chain = 2

p = P_('MinimalX', 126, 2, 54)
p.d('D1', 'BD-Syn4', 'X...x...x...x...', level=118).d('D2', 'Clp-Nois', '............x...', level=60, fx=1).d('D3', 'SynPerc1', '..x..x..........x.....x.........', level=66, pan=-30, mod=('eg', 'pitch', 80, 30)).d('D4', 'SynPerc4', '.......x.....x..', level=58, pan=28)
p.d('D6A', 'HH-Syn1C', '..x...x...x...x.', level=66, env=60).d('D7A', 'Zap2', '..............................x.', level=48, fx=2).d('D5', 'HH-Syn3C', 'xx.xxx.xxx.xxx.x', level=36, pan=16)
p.s_('S1', 'cross', 'sin+sin', 'G1 . . . . . G1 . . . . G1 . . . . | G1 . . . . . G1 . . . Bb1 . . . . .', level=108, ed1=26, ed2=17, env=66, cut=80)
p.s_('S2', 'comb', 'noise', '. . . . G4 . . . . . . . . . G5 . | . . . . . . . . D5 . . . . . . .', level=70, ed1=122, ed2=0, env=58, fx=2)
p.m('S1', 'ed1', wob(16, 66, 2)).e(1, 'rev', 40, 60).e(2, 'sdly', 98, 60).e(3, 'deci', 40, 40)

p = P_('Warehous', 136, 2)
p.d('D1', 'BD-Dist3', 'X...x...x...x...', level=120).d('D2', 'Clp-99 1', '....x.......x...', level=72, fx=1).d('D6B', 'HH-99 2O', '..x...x...x...x.', level=78, env=70).d('D7B', 'Rid-99 1', 'x.x.x.x.x.x.x.x.', level=44).d('D5', 'BD-Dark', '..x..x.x..x..x.x', level=70, fx=3, pitch=-12)
p.s_('S1', 'sync', 'saw', 'A1 . A1 A1 . A1 . A1! A1 . A1 . A1 C2! . A1', level=92, ed1=0, ed2=30, cut=62, res=70, egi=24, env=58, drv=70, fx=2)
p.s_('S2', 'ring', 'squ+sin', '. . . . . . . . . . . . . . . . | E4 - - - . . . . . . . . E4 . . .', level=54, ed1=127, ed2=90, fx=1, env=90)
p.m('S1', 'ed2', arch(16, 92)).e(1, 'rev', 80, 58).e(2, 'bpmd', 74, 50).e(3, 'lpf', 46, 60)

p = P_('Elektro', 128, 2)
p.d('D1', 'BD-88 2', 'X.....x...x.....X.....x..xx.....', level=120, env=100).d('D2', 'SD-88 1', '....X.......X...', level=96).d('D4', 'Clp-88 2', '....x.......x.......x.......x.x.', level=70, fx=1).d('D6A', 'HH-88 C', 'xxxxxxxxxxxxxxxx', level=54, env=58).d('D6B', 'HH-88 O', '......x.......x.', level=58, env=70)
p.d('D3', 'Cowbell', '..x..x..x....x..', level=46, pan=26).d('D5', 'Cng-Lo1', '.......x..x.....', level=52, pan=-26, pitch=9)
p.s_('S1', 'wave', 'pulse', 'E1 . E2 E1 . E1 E2 . G1 . G2 . D1 . D2 .', level=100, ed1=40, cut=58, res=50, egi=30, env=60, drv=30)
p.s_('S2', 'form', '-', 'E3 . . . E3 . G3 . . . . . . . . . | E3 . . . E3 . D3 . . . B2 . . . . .', level=80, ed1=30, fx=2, mod=('sh', 'ed1', 82, 40, 1))
p.s_('S4', 'uni', 'pulse5', 'B3 - - - - - - - - - - - - - - - | D4 - - - - - - - - - - - - - - -', level=46, ed1=56, cut=70, fx=3)
p.e(1, 'rev', 46, 50).e(2, 'bpmd', 88, 50).e(3, 'cho', 40, 50)

p = P_('Jungle 1', 172, 2)
p.d('D1', 'BD-D&B1', 'X.........x..x..X.x.......x.....', level=118).d('D2', 'SD-D&B', '....X..x.x..X..x....X..x.x....X.', level=100).d('D3', 'SD-Brk2', '.......x.x.....x.......x.x......', level=54, pan=14).d('D6A', 'HH-OldC', 'x.x.x.x.x.x.x.x.', level=60, env=66).d('D7B', 'Rid-KPR', 'x...x...x...x...', level=42)
p.s_('S1', 'dual', 'sin+saw', 'E1 - - - - - - . . . G1 - - . . . | D1 - - - - - - - . . E1 - F1~ - E1 .', level=116, ed1=20, ed2=111, cut=54, drv=44, glide=50)
p.s_('S2', 'pcmc', 'CH-Strgs', 'E3 - - - - - - - - - - - - - - - | - - - - - - - - - - - - - - - -', level=54, cut=70, fx=1)
p.s_('S3', 'pcmc', 'RaveHit4', '. . . . . . . . . . . . . . . . | . . . E4 . . E4 . . . . . . . . .', level=52, fx=2)
p.e(1, 'rev', 74, 52).e(2, 'bpmd', 74, 60).e(3, 'pha', 30, 50).acc(50)

p = P_('BigBeats', 132, 2)
p.d('D1', 'BigBreak', 'X.........x.....X..x......x.....', level=116).d('D2', 'SD-Brk1', '....X.......X.......X....x..X..x', level=104).d('D6A', 'HH-CrspC', 'x.x.x.x.x.x.x.x.', level=60, env=70).d('D6B', 'HH-CrspO', '......x.......x.', level=56, env=76).d('D5', 'Tambouri', '..x...x...x...x.', level=46, pan=24).d('D7A', 'Crs-Norm', 'x...............................', level=50)
p.s_('S1', 'ws', '2', 'G1 . G1 . . G2 G1 . Bb1 . . Bb1 C2 . Db2~ C2', level=104, ed1=60, ed2=111, cut=62, res=66, egi=26, env=66, drv=60)
p.s_('S2', 'pcmw', 'FunkGtr', '. . G3 . . . G3 . . . . . F3 . . . | . . G3 . . . G3 . . Bb3 . . C4 . . .', level=66, fx=2, cut=84)
p.s_('S3', 'uni', 'saw5', '. . . . . . . . . . . . . . . . | . . . . . . . . G4 - - - F4 - D4 -', level=58, ed1=60, cut=78, fx=1)
p.e(1, 'rev', 40, 46).e(2, 'pha', 50, 70).e(3, 'dist', 60, 80)

p = P_('Ambient1', 84, 4)
p.d('D1', 'BD-Soft', 'x...............', level=80).d('D3', 'SynPerc3', '......x.......................x.', level=40, pan=-30, fx=2).d('D4', 'Triangle', '....................x...........', level=34, pan=26, fx=2).d('D7B', 'Rid-Edg1', '........x.......', level=26, fx=1)
A = ' '.join(['D3 -' + ' -' * 14, 'A2 -' + ' -' * 14, 'Bb2 -' + ' -' * 14, 'F3 -' + ' -' * 14])
p.s_('S1', 'uni', 'saw6', A, level=60, ed1=62, cut=56, res=20, fx=1, mod=('tri', 'cut', 14, 12))
p.s_('S2', 'uni', 'tri6', 'A3 ' + '- ' * 31 + 'F3 ' + '- ' * 31, level=60, ed1=54, fx=3)
p.s_('S3', 'add', 'sin', 'A4 . . D5 . . E5 . . . A5 . . . . . | . . C5 . . E5 . . G4 . . . . . . . | D5 . . F5 . . A5 . . . C6 . . . . . | . . A4 . . C5 . . F4 . . . . . . .', level=54, ed1=11, ed2=15, env=88, fx=2, pan=16)
p.s_('S4', 'noise', '-', 'C3 ' + '- ' * 63, level=26, ed2=30, cut=80, fx=1, mod=('tri', 'amp', 10, 50))
p.e(1, 'rev', 112, 84).e(2, 'bpmd', 95, 74).e(3, 'cho', 16, 40); p.p.chain = 0

p = P_('TranceUp', 138, 2)
p.d('D1', 'BD-99 1', 'X...x...x...x...', level=120).d('D2', 'Clp-99 2', '....x.......x...', level=80, fx=1).d('D6B', 'HH-99 1O', '..x...x...x...x.', level=76, env=72).d('D6A', 'HH-99 2C', 'xx.xxx.xxx.xxx.x', level=50, env=60)
p.s_('S1', 'wave', 'saw', '. . F1 F1 . . F1 F1 . . F1 F1 . . F1 F1 | . . Db1 Db1 . . Db1 Db1 . . Eb1 Eb1 . . Eb1 Eb1', level=100, cut=60, egi=30, env=58, drv=30, ed2=68)
p.s_('S2', 'uni', 'saw6', 'F4 . F4 C4 . F4 Ab4 . F4 . C5 . Ab4 . F4 . | F4 . F4 Db4 . F4 Ab4 . G4 . Bb4 . G4 . Eb4 .', level=76, ed1=60, cut=66, res=26, egi=20, env=66, fx=2)
p.s_('S3', 'chord', 'saw', 'F3 - - - - - - - - - - - - - - - | Db3 - - - - - - - Eb3 - - - - - - -', level=50, ed1=40, cut=64, fx=3)
p.m('S2', 'cut', up(50, 100)).e(1, 'rev', 70, 56).e(2, 'bpmd', 88, 62).e(3, 'cho', 30, 50)

p = P_('2 Step', 132, 2, 64)
p.d('D1', 'BD-Dry2', 'X.........x.....X.....x...x.....', level=118).d('D2', 'SD-R&B2', '....X.......X...', level=96, fx=1).d('D3', 'RM-Lynn', '.......x..x.......x....x......x.', level=60, pan=22).d('D6A', 'HH-CrspC', 'x.xxx.x.x.xxx.x.', level=62, env=62).d('D6B', 'HH-OldO', '......x.......x.', level=52, env=66).d('D5', 'Shaker1', '.x.x.x.x.x.x.x.x', level=44, pan=-22)
p.s_('S1', 'dual', 'sin+squ', 'C2 . . C2 . . . . Eb2 . . . . C2 . . | Ab1 . . Ab1 . . . . Bb1 . . . . G1 . .', level=112, ed1=26, ed2=17, cut=70)
p.s_('S2', 'pcmc', 'CH-Organ', '. . . C4 . . . . . . C4 . . . . . | . . . Ab3 . . . . . . Bb3 . . . . .', level=78, fx=3)
p.s_('S3', 'form', '-', '. . . . . . G4 . . . . . . . . . | . . . . . . . . . . Eb4 . F4 . . .', level=54, ed1=70, ed2=80, fx=2)
p.e(1, 'rev', 36, 44).e(2, 'bpmd', 88, 56).e(3, 'pha', 30, 40)

p = P_('LoFi Tea', 78, 2, 60)
p.d('D1', 'BD-Jazz', 'X.....xx..x.....X......x..x.....', level=112, fx=3).d('D2', 'SD-Bras1', '....x.......x...', level=88).d('D3', 'SD-Crckl', '....x.......x..x', level=52).d('D6A', 'HH-OldC', 'x.x.x.x.x.x.x.x.', level=50, env=76).d('D7B', 'Rid-Jazz', 'x.....x.x.....x.', level=34)
p.s_('S1', 'pcmw', 'A.Bass', 'Eb2 . . . . . Eb2 . . . Bb1 . . . . . | Ab1 . . . . . Ab1 . . . Db2 . . . D2 .', level=106, cut=66)
p.s_('S2', 'pcmc', 'CH-Piano', 'Eb4 - - - - . . . . . Eb4 - - . . . | Ab4 - - - - . . . . . Db4 - - . . .', level=74, cut=70, fx=3, mod=('tri', 'pitch', 44, 9))
p.s_('S3', 'pcmw', 'Flute', '. . . . . . . . G4 - Bb4 - - - . . | . . . . . . . . F4 - Eb4 - - - . .', level=46, fx=2, cut=80)
p.e(1, 'rev', 44, 44).e(2, 'bpmd', 95, 52).e(3, 'deci', 44, 52).acc(40)

p = P_('Hoover92', 142, 2)
p.d('D1', 'BD-99 2', 'X...x...x...x..xX...x...x...x.x.', level=118).d('D2', 'SD-Brk3', '....X.......X...', level=84).d('D3', 'Clp-99 1', '....x.......x...', level=74, fx=1).d('D6B', 'HH-99 1O', '..x...x...x...x.', level=74, env=68).d('D5', 'BigBreak', '..x....x.x....x.', level=50)
p.s_('S1', 'uni', 'saw6', 'A2 - - - . . C3~ - B2 - - - . . G2 . | A2 - - - . . E3~ - D3 - - - C3 - B2 .', level=86, ed1=92, ed2=17, cut=92, res=20, fx=3, glide=56, mod=('tri', 'pitch', 66, 9))
p.s_('S2', 'pcmc', 'RaveHit1', 'A4 . . A4 . . A4 . . . . . . . . . | G4 . . G4 . . F4 . . . . . . . . .', level=74, fx=2)
p.s_('S3', 'pcmc', 'HsPia' if 'HsPia' in PCM else 'Piano', '. . . . . . . . . . E5 . . D5 . . | . . . . . . . . . . C5 . . B4 . .', level=62, fx=2)
p.s_('S4', 'wave', 'pulse', 'A1 A1 . A1 A1 . A1 . A1 A1 . A1 . G1 . G1', level=88, cut=62, drv=40)
p.e(1, 'rev', 56, 54).e(2, 'bpmd', 74, 46).e(3, 'cho', 50, 70)

p = P_('DiscoVlv', 118, 2, 54)
p.d('D1', 'BD-Dry1', 'X...x...x...x...', level=118).d('D2', 'SD-Disco', '....X.......X...', level=96).d('D6A', 'HH-Nrm1C', 'xx..xx..xx..xx..', level=58, env=66).d('D6B', 'HH-Nrm1O', '..x...x...x...x.', level=70, env=70).d('D5', 'Tambouri', '....x..x....x..x', level=48, pan=26).d('D3', 'Cng-Hi1', '..x....x..x..x..', level=52, pan=-28).d('D4', 'Clp-R&B2', '....x.......x...', level=60)
p.s_('S1', 'pcmw', 'E.Bass', 'E2 . E3 . E2 . E3 . E2 . E3 . D2 . D3 . | C2 . C3 . C2 . C3 . D2 . D3 . D#2 . D#3 .', level=108, cut=86, drv=20)
p.s_('S2', 'pcmc', 'Strings', 'B4 - - - - - - - E5 - - - D5 - B4 - | C5 - - - - - - - D5 - - - F#5 - - -', level=58, fx=1)
p.s_('S3', 'pcmw', 'FunkGtr', '. . E4 E4 . . E4 . . E4 . E4 . . D4 . | . . C4 C4 . . C4 . . D4 . D4 . . D4 .', level=60, fx=3, pan=-20)
p.s_('S4', 'pcmc', 'CH-EPian', 'E4 - - . . . E4 . . . . . D4 . . . | C4 - - . . . C4 . . . D4 - - . . .', level=62, fx=3)
p.e(1, 'rev', 50, 50).e(2, 'bpmd', 88, 40).e(3, 'pha', 36, 60)

p = P_('SynPop83', 112, 2)
p.d('D1', 'BD-Lynn', 'X.....x.X.....x.', level=114).d('D2', 'SD-Lynn', '....X.......X...', level=100, fx=1).d('D6A', 'HH-LynnC', 'x.x.x.x.x.x.x.x.', level=60, env=66).d('D6B', 'HH-LynnO', '..............x.', level=56, env=72).d('D5', 'Tom-Simm', '..........................x.x.xx', level=66, pan=20, mod=('eg', 'pitch', 70, 26)).d('D4', 'Clp-88 1', '....x.......x...', level=60)
p.s_('S1', 'wave', 'saw', 'A1 A1 A2 A1 A1 A1 A2 A1 A1 A1 A2 A1 G1 G1 G2 G1 | F1 F1 F2 F1 F1 F1 F2 F1 G1 G1 G2 G1 G1 G1 G2 G1', level=94, ed2=69, cut=58, res=36, egi=26, env=58)
p.s_('S2', 'uni', 'pulse4', 'E4 - - - - - - - C4 - - - D4 - - - | C4 - - - - - - - B3 - - - D4 - - -', level=56, ed1=40, cut=72, fx=3)
p.s_('S3', 'vpm', 'sin', 'A5 . E5 . C5 . . . B5 . G5 . D5 . . . | A5 . F5 . C5 . . . B5 . G5 . D5 . . .', level=54, ed1=46, ed2=13, env=78, fx=2)
p.e(1, 'rev', 64, 56).e(2, 'bpmd', 88, 50).e(3, 'cho', 40, 46)

p = P_('MetalWrk', 125, 2)
p.d('D1', 'BD-Dist6', 'X.....x.x..x....X.....x.x.x.....', level=118).d('D2', 'SD-Ambi2', '....X.......X...', level=94).d('D3', 'Junk1', '..x..x....x..x..', level=66, pan=-34, fx=2).d('D4', 'Junk2', '.......x.......x', level=62, pan=34, fx=2).d('D6A', 'HH-Syn2C', 'x.xxx.xxx.xxx.xx', level=50, env=60).d('D7A', 'Rev-SD1', '............x...', level=44)
p.s_('S1', 'cross', 'squ+saw', 'F1 F1 . F1 . F1! F1 . F1 . Ab1 . F1 E1! . F1', level=90, ed1=54, ed2=40, cut=60, res=70, egi=24, env=60, drv=90, fx=3)
p.s_('S2', 'ring', 'saw+tri', '. . . . . . . . C4 - - - - - . . | . . . . . . . . . . . . . . . .', level=54, ed1=127, ed2=106, env=94, fx=1)
p.e(1, 'rev', 78, 60).e(2, 'ring', 70, 50).e(3, 'dist', 56, 84).m('S1', 'ed1', wob(30, 100, 2))

p = P_('Dembow', 96, 2)
p.d('D1', 'BD-Def', 'X...x...x...x...', level=120).d('D2', 'SD-88 3', '...x..x....x..x.', level=98).d('D3', 'Timb-Hi1', '...x..x....x..xx', level=62, pan=24).d('D4', 'Timb-Lo1', '.......x.......x', level=52, pan=-24).d('D6A', 'HH-88 C', 'x.x.x.x.x.x.x.x.', level=54, env=60).d('D5', 'Shaker2', 'xxxxxxxxxxxxxxxx', level=36)
p.s_('S1', 'pcmw', '88Bass', 'A1 - - A1 - - A1 . F1 - - F1 - - F1 . | G1 - - G1 - - G1 . E1 - - E1 - - E1 .', level=112, drv=36)
p.s_('S2', 'pcmw', 'Marimba', 'A4 . . C5 . . E5 . A4 . . C5 . . F5 . | G4 . . B4 . . D5 . E4 . . G#4 . . B4 .', level=70, fx=2)
p.s_('S3', 'uni', 'saw5', 'E4 - - - - - - - F4 - - - - - - - | D4 - - - - - - - B3 - - - - - - -', level=46, ed1=52, cut=64, fx=1)
p.e(1, 'rev', 56, 54).e(2, 'bpmd', 88, 46).e(3, 'cho', 40, 40)

p = P_('AfroPerc', 121, 2, 57)
p.d('D1', 'BD-Dry3', 'X...x...x...x...', level=114).d('D2', 'Djmb-1a', 'x..x..x...x.x...', level=72, pan=-20).d('D3', 'Djmb-1b', '..x..x..x..x..xx', level=60, pan=20).d('D4', 'Udu', '....x.....x..x..', level=70, fx=2).d('D5', 'Cabasa1', 'x.xxx.xxx.xxx.xx', level=46, pan=28).d('D6A', 'Claves', 'x..x..x...x.x...', level=44, pan=-32).d('D7A', 'Agogo', '..x...x..x..x...', level=42, pan=30).d('D7B', 'Taiko-Op', 'x...............................', level=66, fx=1)
p.s_('S1', 'dual', 'sin+tri', 'D2 . . D2 . . . . F2 . . D2 . . C2 . | D2 . . D2 . . . . A1 . . C2 . . . .', level=108, ed1=30, ed2=111)
p.s_('S2', 'pcmw', 'Marimba', 'D4 . F4 . A4 . . F4 . . C5 . A4 . . . | D4 . F4 . G4 . . F4 . . D4 . C4 . . .', level=64, fx=2)
p.e(1, 'rev', 60, 54).e(2, 'bpmd', 74, 52).e(3, 'pha', 40, 40).acc(44)

p = P_('WestSide', 94, 2, 54)
p.d('D1', 'BD-R&B', 'X......x..x.....X......x..xx....', level=118).d('D2', 'SD-R&B1', '....X.......X...', level=100).d('D4', 'Clp-R&B1', '....x.......x...', level=72, fx=1).d('D6A', 'HH-Nrm2C', 'x.x.x.x.x.x.x.x.', level=56, env=64).d('D5', 'SleighBl', 'x...x...x...x...', level=40, pan=24)
p.s_('S1', 'wave', 'tri', 'F1 - - F1 . . Ab1 - . . Bb1 - . . C2 . | F1 - - F1 . . Eb1 - . . F1 - . . Ab1~ F1', level=114, ed1=20, drv=30, glide=40)
p.s_('S2', 'wave', 'sin', 'C6 - - - Bb5~ - Ab5 - - - - . F5 - Ab5~ - | Bb5 - - - Ab5~ - F5 - - - - . . . . .', level=46, glide=76, fx=2, mod=('tri', 'pitch', 58, 9))
p.s_('S3', 'pcmc', 'CH-Piano', 'F4 . . . F4 . . . F4 . . . F4 . . . | F4 . . . F4 . . . Bb4 . . . Bb4 . . .', level=66)
p.e(1, 'rev', 44, 44).e(2, 'bpmd', 95, 44).e(3, 'cho', 30, 40)

p = P_('Grainy', 108, 2)
p.d('D1', 'BD-Digi', 'X..x....x.x..x..X..x......x..xx.', level=112).d('D2', 'SD-Syn1', '....X..x....X...', level=88, fx=3).d('D3', 'Zap1', '..x......x....x.', level=48, pan=-28).d('D4', 'Scratch1', '...........x........x...........', level=50, pan=28).d('D6A', 'HH-Syn2C', 'xx.x.xx.xx.x.xxx', level=50, env=56, fx=3).d('D5', 'GtrWah', '........x...............x..x....', level=48)
p.s_('S1', 'vpm', 'squ', 'C2 . C2 . . Eb2 . C2 . . G1 . Bb1 . . . | C2 . . C3 . Eb2 . . C2 . F2 . . Gb2 . .', level=94, ed1=54, ed2=5, cut=70, env=62, drv=40)
p.s_('S2', 'pcmc', 'Digi3', 'G4 - - . Bb4 - . . F4 - - - . . . . | Eb4 - - . G4 - . . D4 - - - . . . .', level=58, ed1=60, ed2=31, fx=1)
p.s_('S3', 'noise', '-', 'C5 . . C6 . . G5 . . . . . C4 . . .', level=54, ed1=60, ed2=20, env=54, pan=18, mod=('sh', 'cut', 80, 50, 1))
p.e(1, 'bpmd', 81, 62).e(2, 'rev', 60, 50).e(3, 'grain', 60, 90).m(3, 0, lambda x: 60 if x < .7 else 96).m('S1', 'ed2', lambda x: [5, 5, 9, 13, 5, 7, 5, 23][int(x * 8)], True)

p = P_('VoxBox', 126, 2)
p.d('D1', 'BD-99 1', 'X...x...x...x...', level=118).d('D2', 'Clp-99 1', '....x.......x...', level=76, fx=1).d('D6B', 'HH-Syn1O', '..x...x...x...x.', level=66, env=68).d('D6A', 'HH-Syn1C', 'x.xxx.xxx.xxx.xx', level=44, env=58).d('D3', 'SynPerc5', '.....x....x.....', level=50, pan=-26, fx=2)
p.s_('S1', 'uni', 'saw5', 'G1 . G1 G2 . G1 . G1 Bb1 . Bb2 . C2 . C3 .', level=94, ed1=36, cut=60, res=40, egi=28, env=60, drv=50)
p.s_('S2', 'chord', 'saw', 'G3 - - - . . G3 - . . F3 - - - . . | Eb3 - - - . . F3 - . . G3 - - - . .', level=88, ed1=60, fx=3)
p.s_('S3', 'form', '-', '. . . . D4 - . . . . . . . . . . | . . . . C4 - . . . . D4 - F4 - . .', level=64, ed1=20, fx=2)
p.e(1, 'rev', 50, 50).e(2, 'bpmd', 88, 56).e(3, 'talk', 20, 64).m(3, 0, lambda x: [0, 30, 64, 96, 127, 64, 30, 96][int(x * 8)])

p = P_('Twelve8', 108, 2, 50, beat=2, last=12)
p.d('D1', 'BD-Dry4', 'X.....x.....X..x..x.....', level=114).d('D2', 'SD-Dry2', '...X.....X..', level=94).d('D6A', 'HH-Nrm2C', 'xxxxxxxxxxxx', level=54, env=64).d('D3', 'Cng-Hi2', '..x..x..x..x', level=54, pan=-26).d('D4', 'Cng-Lo2', 'x...x...x...', level=54, pan=26).d('D7B', 'Rid-99 2', 'x..x..x..x..', level=38)
p.s_('S1', 'pcmw', 'E.Bass', 'A1 . . . . A1 C2 . . . . D2 | E2 . . . . D2 C2 . . . B1 .', level=108)
p.s_('S2', 'pcmc', 'CH-Organ', 'A4 - . . . . A4 . . . . . | D4 - . . . . E4 . . . . .', level=64, fx=1)
p.s_('S3', 'pcmw', 'M1Pia' if 'M1Pia' in PCM else 'Vibe', 'E5 . C5 A4 . . . . G4 A4 . . | F#5 . D5 A4 . . . . B4 G#4 . .', level=54, fx=2)
p.e(1, 'cho', 60, 40).e(2, 'bpmd', 68, 50).e(3, 'rev', 40, 40).acc(46)

p = P_('HalfTime', 150, 2)
p.d('D1', 'BD-Def', 'X.....x.............x...x.......', level=120).d('D2', 'SD-Ambi1', '........X...............X.......', level=108, fx=1).d('D3', 'SD-Picl2', '...............x.............x.x', level=50, pan=18).d('D6A', 'HH-99 3C', 'x...x...x..xx...', level=58, env=62).d('D7A', 'Crs-99 1', 'x...............................', level=44, fx=1)
p.s_('S1', 'wave', 'saw', 'E1 - - - - - - - . . . . E1 - G1 - | F1 - - - - - - - . . . . F1 - E1 -', level=106, ed2=66, cut=40, res=66, drv=96, mod=('tri', 'cut', 82, 34, 1))
p.s_('S2', 'uni', 'squ6', 'B3 - - - - - - - - - - - - - - - | C4 - - - - - - - - - - - - - - -', level=44, ed1=70, cut=60, fx=2)
p.m('S1', 'mspd', lambda x: [82, 82, 96, 82, 92, 82, 104, 96][int(x * 8)], True).e(1, 'rev', 70, 56).e(2, 'mdly', 88, 60).e(3, 'dist', 50, 80)

p = P_('PixelRun', 150, 2)
p.d('D1', 'BD-Syn8', 'X...x...X...x.x.', level=106).d('D2', 'SD-Syn2', '....x.......x...', level=80).d('D6A', 'HH-Syn3C', 'x.x.x.x.x.x.x.xx', level=44, env=54)
p.s_('S1', 'wave', 'pulse', 'C5 E5 G5 C6 G5 E5 C5 E5 A4 C5 E5 A5 E5 C5 A4 C5 | F4 A4 C5 F5 C5 A4 F4 A4 G4 B4 D5 G5 D5 B4 G4 B4', level=64, env=56, fx=2)
p.s_('S2', 'wave', 'tri', 'C2 . C3 . C2 . C3 . A1 . A2 . A1 . A2 . | F1 . F2 . F1 . F2 . G1 . G2 . G1 . G2 .', level=96)
p.s_('S3', 'wave', 'pulse', 'G5 - - - E5 - C5 - E5 - - - - - . . | A5 - - - F5 - C5 - D5 - - - B4 - . .', level=58, ed1=60, mod=('tri', 'pitch', 62, 9))
p.e(1, 'deci', 30, 50).e(2, 'bpmd', 74, 40).e(3, 'rev', 30, 30)

p = P_('PsyGlobe', 145, 2)
p.d('D1', 'BD-Syn1', 'X...x...x...x...', level=120).d('D6B', 'HH-99 3O', '..x...x...x...x.', level=70, env=64).d('D2', 'SD-Syn1', '....x.......x...', level=60).d('D3', 'Zap2', '.......x..............x.........', level=44, pan=-30, fx=2)
p.s_('S1', 'wave', 'saw', '. E1 E1 E1 . E1 E1 E1 . E1 E1 E1 . E1 E1 E1', level=106, cut=46, res=30, egi=30, env=50, drv=30)
p.s_('S2', 'sync', 'saw', 'E3 . E3 F3 . E3 . G3 E3 . D3 E3 . . B2 . | E3 . E3 F3 . E3 . Bb3 A3 . G3 F3 . . D3 .', level=66, ed2=50, cut=66, res=70, egi=16, env=54, fx=2, mod=('tri', 'ed2', 12, 40))
p.s_('S3', 'vpm', 'saw', '. . . . . . . . . . . . B4 B4 C5 B4 | . . . . . . . . . . . . . . . .', level=46, ed1=70, ed2=22, env=52, pan=24, fx=1)
p.m('S2', 'cut', wob(40, 104, 1)).e(1, 'rev', 60, 56).e(2, 'bpmd', 74, 60).e(3, 'pha', 24, 70)

p = P_('Downtown', 88, 4, 58)
p.d('D1', 'BD-Ambi', 'X.........x.....X......x..x.....', level=114).d('D2', 'SD-Brk4', '....X.......X...', level=94).d('D6A', 'HH-OldC', 'x.x.x.x.x.x.x.x.', level=52, env=70).d('D3', 'RM-DDD', '.......x..............x..x......', level=52, pan=20, fx=2)
p.s_('S1', 'dual', 'sin+saw', 'C2 - . . . . C2 . . . . G1 Bb1 . . . | C2 - . . . . C2 . . . Eb2 . F2 . . . | Ab1 - . . . . Ab1 . . . . Eb2 C2 . . . | G1 - . . . . G1 . . . B1 . D2 . . .', level=108, ed1=18, ed2=111, cut=60)
p.s_('S2', 'pcmc', 'CH-Strgs', 'C4 ' + '- ' * 31 + 'Ab3 ' + '- ' * 15 + 'G3 ' + '- ' * 15, level=56, cut=66, fx=1)
p.s_('S3', 'pcmw', 'MuteTp', '. . . . . . . . G4 - - Bb4 - - C5 - | - - - - . . . . . . . . . . . . | . . . . . . . . C5 - - Eb5 - - D5 - | - - - - B4 - - - . . . . . . . .', level=52, fx=2, mod=('tri', 'pitch', 58, 7))
p.e(1, 'rev', 70, 56).e(2, 'bpmd', 95, 54).e(3, 'pha', 30, 50)

p = P_('PWM Pads', 100, 4)
p.d('D1', 'BD-88 1', 'x.......x..x....', level=100).d('D2', 'RM-88', '....x.......x..x', level=54, fx=2).d('D6A', 'HH-88 C', '..x...x...x...x.', level=44, env=60)
C4 = lambda a, b, c, d: ' '.join('%s %s' % (x, '- ' * 15) for x in (a, b, c, d))
p.s_('S1', 'wave', 'pulse', C4('A3', 'F3', 'C4', 'G3'), level=56, ed1=50, ed2=68, cut=70, fx=3, mod=('tri', 'ed1', 26, 26))
p.s_('S2', 'wave', 'pulse', C4('C4', 'A3', 'E4', 'B3'), level=54, ed1=50, ed2=60, cut=70, fx=3, pan=-24, mod=('tri', 'ed1', 30, 28))
p.s_('S3', 'wave', 'pulse', C4('E4', 'C4', 'G4', 'D4'), level=54, ed1=50, ed2=67, cut=70, fx=3, pan=24, mod=('tri', 'ed1', 22, 30))
p.s_('S4', 'wave', 'tri', C4('A1', 'F1', 'C2', 'G1'), level=92)
p.s_('S5', 'vpm', 'sin', 'E5 . . A5 . . C6 . . . B5 . . . G5 .', level=48, ed1=36, ed2=13, env=80, fx=2)
p.e(1, 'rev', 80, 60).e(2, 'bpmd', 88, 60).e(3, 'cho', 34, 56); p.p.centre = 69; p.p.scale = 6

p = P_('DroneLab', 70, 4)
p.d('D1', 'Taiko-Op', 'x...............................', level=84, fx=1).d('D7B', 'Rev-Crsh', '................................x...............................', level=40, fx=1)
p.s_('S1', 'comb', 'noise', 'D2 ' + '- ' * 63, level=60, ed1=118, ed2=0, cut=60, fx=1, mod=('tri', 'ed2', 6, 30))
p.s_('S2', 'uni', 'saw6', 'D1 ' + '- ' * 63, level=74, ed1=70, cut=40, res=50, drv=60, mod=('tri', 'cut', 10, 22))
p.s_('S3', 'ring', 'sin+sin', 'A3 ' + '- ' * 63, level=44, ed1=127, ed2=86, fx=2, mod=('tri', 'ed2', 4, 20))
p.e(1, 'rev', 122, 92).e(2, 'mdly', 110, 84).e(3, 'pha', 10, 90); p.p.chain = 0

p = P_('SoulChop', 92, 2, 63)
p.d('D1', 'BD-Break', 'X..x...x..x.....X..x......xx....', level=118).d('D2', 'SD-Brk1', '....X.......X...', level=100).d('D3', 'SD-Crckl', '.......x.......x', level=44).d('D6A', 'HH-OldC', 'x.x.x.x.x.x.x.x.', level=56, env=70).d('D6B', 'HH-OldO', '..........x.....', level=50, env=74)
p.s_('S1', 'pcmw', 'E.Bass', 'A1 - . A1 . . C2 . D2 . . E2 . . G1 . | F1 - . F1 . . A1 . E1 . . E1 . G1 G#1 .', level=110, cut=70, drv=30)
p.s_('S2', 'pcmc', 'CH-EPian', 'A4 - - . . . . A4 . . . . . . . . | F4 - - . . . . F4 . . E4 - . . . .', level=76, cut=76, fx=3)
p.s_('S3', 'pcmc', 'Strings', '. . . . . . . . E5 - D5 - C5 - - . | . . . . . . . . B4 - C5 - B4 - - .', level=50, cut=62, fx=1)
p.s_('S4', 'pcmw', 'AltoSax', '. . . . . . . . . . . . . . . . | A4~ - C5 - . . . . . . . . . . . .', level=50, fx=2, glide=40)
p.e(1, 'rev', 48, 48).e(2, 'bpmd', 95, 50).e(3, 'pha', 24, 40).acc(46)

P_('Init', 120)
assert len(OUT) == 32, len(OUT)

# ------------------------------------------------------------------------------------------------ the mix
# each part alone, as loud as its job asks (K weighting, the loudest 0.4 s), then the whole below full scale
import numpy as np
from scipy.signal import lfilter
mem = (C.c_int16 * (20480 + 104000))(); L.eng_init(mem, C.sizeof(mem)); LIVE = Pat.in_dll(L, 'eng_pat'); SOLO = C.c_uint16.in_dll(L, 'eng_solo'); TUBE = C.c_uint8.in_dll(L, 'eng_tube')
def render(p, solo, reps=1):
    C.memmove(C.byref(LIVE), C.byref(p), C.sizeof(p)); TUBE.value = 0 if solo else 48; SOLO.value = solo; L.eng_reset()
    t = p.len * p.last * {0: .25, 1: .125, 2: 1 / 3, 3: 1 / 6}[p.beat] * 600 / p.bpm10 * reps; n = int(min(t, 14) * 44100 / 128) * 128; a = np.zeros((2, n), 'f4')
    L.eng_play(1)
    for i in range(0, n, 128): L.eng_render(a[0][i:].ctypes.data_as(C.c_void_p), a[1][i:].ctypes.data_as(C.c_void_p), 128)
    L.eng_play(0); return a
def kw(a):                                # ITU-R BS.1770's two filters, at 44.1 kHz
    b1, a1 = [1.5308412300503478, -2.6509799951547297, 1.1690790799215869], [1, -1.6636551132560204, 0.7125954280732254]
    b2, a2 = [1, -2, 1], [1, -1.9891696736297957, 0.9891990357870394]
    y = lfilter(b2, a2, lfilter(b1, a1, a, axis=1), axis=1)
    w = 17640; e = np.cumsum((y ** 2).sum(0)); e = np.concatenate([[0], e]); m = (e[w::2205] - e[:-w:2205][:len(e[w::2205])]) / w
    return 10 * np.log10(m.max() + 1e-9) - .7
def role(p, i):
    if i < 9:
        n = DN[p.q[i][0]]
        if n.startswith('BD') and i == 0 or n == 'BigBreak' and i == 0 or n.startswith('Taiko') and i == 0: return 0
        for k, v in (('SD', -1.5), ('Clp', -5), ('HH', -11), ('Rid', -13), ('Crs', -11), ('Tambo', -13), ('Shak', -14), ('Cabasa', -14), ('Sleigh', -15), ('Rev', -13), ('BD', -7), ('Big', -7), ('Tri', -17)):
            if n.startswith(k): return v + (1.5 if n.endswith('O') and k == 'HH' else 0) - (4 if k == 'SD' and i != 1 else 0)
        return -9
    ns = [(p.note[i - 9][t], p.gate[i - 9][t]) for t in range(p.len * p.last) if p.note[i - 9][t]]
    if not ns: return None
    if np.mean([a for a, _ in ns]) < 46: return -1.5
    return -9 if np.mean([min(g, 64) for _, g in ns]) > 24 else -6.5
LV = Q['level']
if '--quick' not in sys.argv:
    for s in OUT[:-1]:
        p = s.p
        quiet = -5 if bytes(p.name).startswith((b'Ambient', b'Drone', b'PWM')) else 0
        for i in range(14):
            r = role(p, i)
            if r is None or (i < 9 and not any(p.trig[i])): continue
            for _ in range(2):
                d = -13.5 + quiet + r - kw(render(p, 1 << i)); p.q[i][LV] = max(8, min(127, round(p.q[i][LV] * 10 ** (d / 40))))
        for _ in range(3):
            k = np.abs(render(p, 0)).max()
            if .8 < k < .92 or (quiet and k < .92): break
            g = (.86 / k) ** .5
            for i in range(14): p.q[i][LV] = max(6, min(127, round(p.q[i][LV] * g)))
        a = render(p, 0); S = np.abs(np.fft.rfft(a.mean(0))) ** 2; f = np.fft.rfftfreq(a.shape[1], 1 / 44100)
        print(bytes(p.name).decode(), 'loud %.1f peak %.2f ' % (kw(a), np.abs(a).max()), ' '.join('%.0f' % (10 * np.log10(S[(f >= x) & (f < y)].sum() / S.sum())) for x, y in ((20, 120), (120, 500), (500, 2000), (2000, 6000), (6000, 18000))), [p.q[i][LV] for i in range(14)])

L.pat_pack.restype = C.c_uint32
data = bytearray(); at = [0]
for s in OUT:
    q = Pat(); C.memmove(C.byref(q), C.byref(s.p), C.sizeof(q)); L.eng_sane(C.byref(q)); L.pat_trim(C.byref(q))
    buf = (C.c_uint8 * 4084)(); n = L.pat_pack(C.byref(q), buf, 4084); assert n
    z = Pat(); assert L.pat_unpack(buf, n, C.byref(z)) == 0 and bytes(z) == bytes(q)
    data += bytes(buf[:n]); at.append(len(data)); s.p = q
o = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_patterns.py */', '#pragma once', '#define NFACT %du' % len(OUT),
     'static const uint32_t FACT[NFACT + 1u] = {%s};' % ', '.join(map(str, at)), 'static const uint8_t FACT_DATA[%d] = {' % len(data)]
o += ['    ' + ', '.join(map(str, data[i:i + 32])) + ',' for i in range(0, len(data), 32)] + ['};']
open(os.path.join(here, '..', 'patterns.h'), 'w').write('\n'.join(o) + '\n'); print(len(OUT), 'patterns,', len(data), 'bytes')
if len(sys.argv) > 1:                     # their packed bytes, for the tests
    for i, s in enumerate(OUT): open(os.path.join(sys.argv[1], '%02d.pat' % (i + 1)), 'wb').write(bytes(s.p))
