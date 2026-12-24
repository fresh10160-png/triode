# SPDX-License-Identifier: MPL-2.0
"""The firmware's own engine on this computer, for the tools that make sounds and patterns, and the ear they judge by."""
import ctypes as C, os, re, subprocess, tempfile
import numpy as np
from scipy import signal
here = os.path.dirname(os.path.abspath(__file__)); dsp = os.path.join(here, '..', 'dsp'); inc = os.path.join(here, '..', '..', 'base', 'include')
so = os.path.join(tempfile.mkdtemp(), 'e.so')
subprocess.check_call('cc -O2 -shared -fPIC -w -DPLAT_HOST -I%s -I%s -o %s %s/*.c -lm' % (inc, dsp, so, dsp), shell=True)
L = C.CDLL(so)
h = open(os.path.join(dsp, 'engine.h')).read()
class Fx(C.Structure): _fields_ = [(x, C.c_uint8) for x in ('type', 'e1', 'e2', 'mot')]
class Pat(C.Structure):
    _fields_ = [('magic', C.c_uint32), ('name', C.c_uint8 * 8), ('bpm10', C.c_uint16)] + [(x, C.c_uint8) for x in 'len beat last swing roll scale centre chain'.split()] + [
        ('fx', Fx * 3), ('lpf12', C.c_uint8), ('rsv', C.c_uint8 * 3), ('q', (C.c_uint8 * 32) * 16), ('trig', (C.c_uint8 * 16) * 11), ('note', (C.c_uint8 * 128) * 5),
        ('gate', (C.c_uint8 * 128) * 5), ('motp', C.c_uint8 * 24), ('motq', C.c_uint8 * 24), ('mot', (C.c_uint8 * 128) * 24)]
Q = {n[2:].lower(): i for i, n in enumerate(re.search(r'enum \{ (Q_WAVE.*?), NQ', h, re.S)[1].replace('\n', '').replace(' ', '').split(','))}
PART = {n: i for i, n in enumerate('D1 D2 D3 D4 D5 D6A D6B D7A D7B S1 S2 S3 S4 S5 DA SA'.split())}
OSC = 'wave dual chord uni ring sync cross vpm ws add comb form noise pcmc pcmw aud'.split()
PCM = re.findall(r'"([^"]+)"', open(os.path.join(dsp, 'pcm.h')).read().split('PCM_NAME')[1])
SHAPE = {'saw': 0, 'squ': 1, 'pulse': 1, 'tri': 2, 'sin': 3, 'ns': 4}
MT = {'saw': 0, 'squ': 1, 'tri': 2, 'sh': 3, 'eg': 4}; MD = {'pitch': 0, 'ed1': 1, 'ed2': 2, 'cut': 3, 'amp': 4, 'pan': 5}
def owave(o, w):
    if o in ('pcmc', 'pcmw'): return PCM.index(w)
    if o in ('dual', 'ring', 'cross'): a, b = w.split('+'); return SHAPE[a] * 5 + SHAPE[b]
    if o == 'uni': return SHAPE[w[:-1]] + 4 * (int(w[-1]) - 3)
    if o == 'ws': return int(w) - 1
    return SHAPE.get(w, 0)
P = Pat.in_dll(L, 'eng_pat'); TUBE = C.c_uint8.in_dll(L, 'eng_tube'); MUTE = C.c_uint16.in_dll(L, 'eng_mute')
_m = (C.c_int16 * (20480 + 110000))(); L.eng_init(_m, C.sizeof(_m))
_osc0 = {}
def osc0(o):                              # a type's own two edits
    if o not in _osc0: L.eng_osc_defaults(9, o); _osc0[o] = (P.q[9][Q['ed1']], P.q[9][Q['ed2']])
    return _osc0[o]
def setq(q, k):                           # words to numbers, into a part's 32
    for a, v in k.items():
        if a == 'fx': q[Q['send']] = 1; q[Q['fx']] = v - 1
        elif a == 'mod': q[Q['mtype']] = MT[v[0]]; q[Q['mdst']] = MD[v[1]]; q[Q['mspd']] = v[2]; q[Q['mdep']] = 64 + v[3]; q[Q['msync']] = int(len(v) > 4)
        elif a in ('egi', 'pitch', 'pan'): q[Q[a]] = 64 + v
        elif a == 'env': q[Q['ampeg']] = 1; q[Q['egt']] = v
        elif a == 'hold': q[Q['ampeg']] = 0
        else: q[Q[a]] = v
def run(s):
    n = int(s * 44100 / 128) * 128; a = np.zeros((2, n), 'f4')
    for i in range(0, n, 128): L.eng_render(a[0][i:].ctypes.data_as(C.c_void_p), a[1][i:].ctypes.data_as(C.c_void_p), 128)
    return a
def load(p): C.memmove(C.byref(P), C.byref(p), C.sizeof(Pat)); L.eng_reset()
def blank(): p = Pat(); L.eng_defaults(C.byref(p)); return p
# loudness: BS.1770's weighting, half of it as a small loudspeaker leaves it
_SP = signal.butter(3, 260 / 22050, 'high', output='sos')
def kw(x): x = signal.lfilter([1.53512486, -2.69169619, 1.19839281], [1, -1.69065929, .73248077], x); return signal.lfilter([1, -2, 1], [1, -1.99004745, .99007225], x)
def _mom(y, w): c = np.concatenate([[0], np.cumsum(y ** 2)]); w = min(w, len(y)); return (c[w:] - c[:-w]) / w
def loud(a, w=.2, how='max'):             # dB; a: 2 x n
    o = []
    for f in (lambda x: x, lambda x: signal.sosfilt(_SP, x)):
        m = sum(_mom(kw(f(x)), int(w * 44100)) for x in a); v = m.max() if how == 'max' else m[m > m.max() * .05].mean(); o.append(10 * np.log10(max(v, 1e-12)))
    return .5 * (o[0] + o[1])
