#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""app/dsp/drums.h from app/tools/drums.txt: a line a drum, its name and the 36 numbers of drum.h's synthesizer.
drums.txt was found by a search (docs/ACCURACY.md) that turned those numbers until the synthesizer's spectrum over time came
close to a recording's. No recording is in the source or in the firmware."""
import os
here = os.path.dirname(os.path.abspath(__file__))
R = [l.rstrip('\n').split('\t') for l in open(os.path.join(here, 'drums.txt')) if l.strip()]
assert len(R) == 207 and all(len(r[1].split()) == 36 for r in R)
o = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_drums.py: not samples, 36 numbers each for drum.h */', '#pragma once', '#include "drum.h"',
     'extern const drum_t DRUM[207];', 'extern const char *const DRUM_NAME[207];']
open(os.path.join(here, '..', 'dsp', 'drums.h'), 'w').write('\n'.join(o) + '\n')
c = ['/* SPDX-License-Identifier: MPL-2.0 */', '/* made by tools/make_drums.py */', '#include "drums.h"', 'const drum_t DRUM[207] = {']
c += ['    {{%s}}, /* %s */' % (', '.join(r[1].split()), r[0]) for r in R] + ['};', 'const char *const DRUM_NAME[207] = {']
c += ['    ' + ', '.join('"%s"' % r[0] for r in R[i:i + 10]) + ',' for i in range(0, 207, 10)] + ['};']
open(os.path.join(here, '..', 'dsp', 'drums.c'), 'w').write('\n'.join(c) + '\n')
