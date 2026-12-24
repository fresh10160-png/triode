/* SPDX-License-Identifier: MPL-2.0 */
/* a small stage for the tests: renders to a float file */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <math.h>
#include "../app/dsp/engine.h"
static int16_t mem[(20480 + 110000)];
static FILE *f; static double pk; static int bad;
static void run(double s)
{
    static float l[BLK], r[BLK]; int n = (int)(s * SR / BLK);
    while (n--) { eng_render(l, r, BLK); for (unsigned i = 0; i < BLK; i++) { if (!(fabsf(l[i]) < 50) || !(fabsf(r[i]) < 50)) bad = 1; if (fabs(l[i]) > pk) pk = fabs(l[i]); if (f) { fwrite(&l[i], 4, 1, f); fwrite(&r[i], 4, 1, f); } } }
}
int main(int c, char **v)
{
    int o, w, i;
    eng_init(mem, sizeof mem); eng_tube = 0;
    if (c > 1 && !strcmp(v[1], "osc")) {      /* every oscillator and wave, three places of its knobs: level and NaN */
        for (o = 0; o < NOSC; o++) for (w = 0; w < (int)osc_waves(o); w++) for (i = 0; i < 4; i++) {
            char nm[24]; clock_t t;
            eng_defaults(&eng_pat); eng_osc_defaults(S1, o); eng_set(S1, Q_OSC, o); eng_set(S1, Q_WAVE, w);
            eng_set(S1, Q_ED1, eng_pat.q[S1][Q_ED1]); eng_set(S1, Q_ED2, eng_pat.q[S1][Q_ED2]);
            if (i == 1) { eng_set(S1, Q_ED1, 127); } if (i == 2) { eng_set(S1, Q_ED2, 127); } if (i == 3) { eng_set(S1, Q_ED1, 127); eng_set(S1, Q_ED2, 0); }
            eng_set(S1, Q_LEVEL, 127); eng_reset(); pk = 0; t = clock();
            eng_trig(S1, 48, 100); run(.25); eng_untrig(S1, 48); run(.1);
            osc_wave_name(o, w, nm);
            if (bad || pk > 1.3 || pk < .05 || c > 2) printf("%2d %-10s %d peak %.2f %s  %.1f%%\n", o, nm, i, pk, bad ? "BAD" : "", 100. * (clock() - t) / CLOCKS_PER_SEC / .35);
            bad = 0;
        }
        return 0;
    }
    if (c > 1 && !strcmp(v[1], "fx")) {
        for (o = 0; o < NFX; o++) for (i = 0; i < 9; i++) {
            clock_t t; static const uint8_t E[3] = {0, 64, 127};
            eng_defaults(&eng_pat); eng_set(D1, Q_SEND, 1); eng_set(S1, Q_SEND, 1); eng_set_fx(0, 0, o); eng_set_fx(0, 1, E[i / 3]); eng_set_fx(0, 2, E[i % 3]); eng_reset(); pk = 0;
            for (w = 0; w < 16; w += 4) eng_pat.trig[D1][w >> 3] |= 1 << (w & 7);
            for (w = 0; w < 16; w += 3) eng_pat.note[0][w] = 45 + w;
            t = clock(); eng_play(1); run(4); eng_play(0); run(1);
            if (bad || pk > 1.8 || c > 2) printf("fx %2d e1 %3d e2 %3d peak %.2f %s %.1f%%\n", o, E[i / 3], E[i % 3], pk, bad ? "BAD" : "", 100. * (clock() - t) / CLOCKS_PER_SEC / 5);
            bad = 0;
        }
        return 0;
    }
    return 0;
}
