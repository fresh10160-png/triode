#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""The app's copy of what the firmware knows: the pattern's layout as the compiler sees it, the names, the empty pattern."""
import os, re, subprocess, tempfile
here = os.path.dirname(os.path.abspath(__file__)); dsp = os.path.join(here, '..', 'dsp'); inc = os.path.join(here, '..', '..', 'base', 'include')
F = 'name bpm10 len beat last swing roll scale centre chain fx lpf12 q trig note gate motp motq mot'.split()
c = '#include <stdio.h>\n#include "engine.h"\n#include "drums.h"\n#include "fx.h"\nconst char*pcm_name(uint32_t);int main(void){static pat_t p;unsigned i;eng_defaults(&p);'
c += ''.join('printf("const val %s = %%u\\n",(unsigned)offsetof(pat_t,%s));' % (f.upper().rstrip('0123456789') if f != 'lpf12' else 'LPF', f) for f in F)
c += 'printf("const val SIZE = %u\\n",(unsigned)sizeof(pat_t));puts("#DRUM");for(i=0;i<207;i++)puts(DRUM_NAME[i]);puts("#PCM");for(i=0;i<76;i++)puts(pcm_name(i));puts("#SCALE");for(i=0;i<31;i++)puts(SCALE_NAME[i]);puts("#SYNC");for(i=0;i<18;i++)puts(SYNC_NAME[i]);puts("#DLY");for(i=0;i<18;i++)puts(DLY_NAME[i]);puts("#BLANK");for(i=0;i<sizeof p;i++)printf("%u ",((uint8_t*)&p)[i]);puts("");return 0;}'
d = tempfile.mkdtemp(); open(d + '/a.c', 'w').write(c)
subprocess.check_call('cc -w -DPLAT_HOST -I%s -I%s -o %s/a %s/a.c %s/*.c -lm' % (dsp, inc, d, d, dsp), shell=True)
t = subprocess.check_output([d + '/a']).decode(); part = re.split(r'#(\w+)\n', t); m = {part[i]: part[i + 1].strip().split('\n') for i in range(1, len(part), 2)}
q = [x[2:].lower() for x in re.search(r'enum \{ (Q_WAVE.*?), NQ', open(dsp + '/engine.h').read(), re.S)[1].replace('\n', '').replace(' ', '').split(',')]
app = open(os.path.join(here, '..', 'app.c')).read()
def arr(n): return re.findall(r'"([^"]*)"', re.search(re.escape(n) + r'.*?=\s*\{(.*?)\};', app, re.S)[1])
k = lambda a: 'arrayOf(%s)' % ', '.join('"%s"' % x for x in a)
b = [int(x) for x in m['BLANK'][0].split()]; runs = []; i = 0
while i < len(b):
    j = i
    while j < len(b) and b[j] == b[i]: j += 1
    runs += [j - i, b[i]]; i = j
o = ['// SPDX-License-Identifier: MPL-2.0', '// made by app/tools/make_app_tables.py from the firmware', 'package hr.juso.triode', '', '/** where things are in a pattern */', 'object O {'] + ['    ' + x for x in part[0].strip().split('\n')]
o += ['}', '/** a part\'s parameters */', 'object Q {'] + ['    const val %s = %d' % (x.upper(), i) for i, x in enumerate(q)] + ['}', 'object Names {']
for n, a in (('DRUM', m['DRUM']), ('PCM', m['PCM']), ('SCALE', m['SCALE']), ('SYNC', m['SYNC']), ('DLY', m['DLY']), ('PART', arr('PART_NM[16]')), ('PARTS', arr('PART_SH[16]')), ('OSC', arr('OSC_NM[NOSC]')), ('OSCED', arr('ED_NM[NOSC][2]')), ('FX', arr('FX_NM[NFX]')), ('FXED', arr('FXE[NFX][2]')), ('CHORD', arr('CHORD_NM[16]'))): o.append('    val %s = %s' % (n, k(a)))
sh = open(os.path.join(dsp, 'sounds.h')).read(); sq = [x[2:].lower() for x in re.search(r'SOUND_Q\[\d+\] = \{(.*?)\}', sh)[1].split(', ')]; sn = re.findall(r'\{"([^"]+)", (\d), \{([^}]*)\}\}', sh)
o += ['    /** whole sounds for a synth part: the names, how many of each kind, what they set and to what */', '    val SOUND = %s' % k([x[0] for x in sn]), '    val SOUNDCAT = %s' % k(re.findall(r'"([A-Z]+)"', re.search(r'SOUND_CAT.*?;', sh)[0])), '    val SOUNDN = intArrayOf(%s)' % ', '.join(str(sum(int(x[1]) == c for x in sn)) for c in range(7)), '    val SOUNDQ = intArrayOf(%s)' % ', '.join(str(q.index(x)) for x in sq), '    val SOUNDV = intArrayOf(%s)' % ', '.join(x[2] for x in sn)]
o += ['    /** the empty pattern: how many, of what */', '    val BLANK = intArrayOf(%s)' % ', '.join(map(str, runs)), '}']
open(os.path.join(here, '..', '..', 'android', 'app', 'src', 'main', 'java', 'hr', 'juso', 'triode', 'Tables.kt'), 'w').write('\n'.join(o) + '\n')
