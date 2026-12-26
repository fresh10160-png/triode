#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""The factory patterns' names and tempos, out of patterns.h, as JSON."""
import ctypes as C, json, re, os
from eng import L, Pat, here
t = open(os.path.join(here, '..', 'patterns.h')).read(); at = [int(v) for v in re.search(r'FACT\[.*?\{(.*?)\}', t).group(1).split(',')]
d = bytes(int(v) for v in re.search(r'FACT_DATA\[\d+\] = \{(.*?)\}', t, re.S).group(1).replace('\n', '').split(',') if v.strip()); L.pat_unpack.argtypes = [C.c_char_p, C.c_uint32, C.c_void_p]; o = []
for i in range(len(at) - 1): p = Pat(); L.pat_unpack(d[at[i]:at[i + 1]], at[i + 1] - at[i], C.byref(p)); o.append([bytes(p.name).decode().strip(), p.bpm10 / 10])
print(json.dumps(o))
