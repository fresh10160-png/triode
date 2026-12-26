/* SPDX-License-Identifier: MPL-2.0 */
/* What the engine promises, measured without the room and the curve over the mix (FINISH OFF): pitch, the filter, the sequencer's time, swing, rolls, motion, chokes, the packing. */
#include <stdio.h>
#include <string.h>
#include <math.h>
#include "../app/dsp/engine.h"
#include "../app/dsp/pat.h"
#include "../app/dsp/fx.h"
static int16_t mem[20480 + 104000];
static float L[44100 * 14], R[44100 * 14];
static int fails;
#define CHECK(c, ...) do { int ok_ = (c); printf("%s ", ok_ ? "  ok  " : "  FAIL"); printf(__VA_ARGS__); puts(""); if (!ok_) fails++; } while (0)
static uint32_t run(double s) { uint32_t n = (uint32_t)(s * SR / BLK) * BLK, i; for (i = 0; i < n; i += BLK) eng_render(L + i, R + i, BLK); return n; }
static void fresh(void) { eng_defaults(&eng_pat); eng_reset(); eng_tube = 0; eng_dry = 1; eng_mute = eng_solo = 0; eng_rec = 0; run(.02); }
static double pitch(const float *x, int n) { int i, c = 0; double a = 0, b = 0; for (i = 1; i < n; i++) if (x[i - 1] <= 0 && x[i] > 0) { double t = i - x[i] / (x[i] - x[i - 1]); if (!c) a = t; b = t; c++; } return c > 1 ? (c - 1) * 44100. / (b - a) : 0; }
static double rms(const float *x, int n) { double s = 0; int i; for (i = 0; i < n; i++) s += x[i] * (double)x[i]; return sqrt(s / n); }
static int onsets(const float *x, uint32_t n, uint32_t *at, int max) { uint32_t i; int c = 0; uint32_t last = 0; for (i = 1; i < n && c < max; i++) if (fabsf(x[i]) > .01f && (c == 0 || i - last > 900)) { uint32_t k, q = 1; for (k = i < 40 ? 500 : 30; k < 500 && k <= i; k++) if (fabsf(x[i - k]) > .004f) q = 0; if (q) { at[c++] = i; last = i; } } return c; }
int main(void)
{
    uint32_t n, at[64], i; int c;
    eng_init(mem, sizeof mem);
    /* the bent waves against recordings of an EMX-1 at C2 (docs/ACCURACY.md): harmonics 2..6, dB under the strongest of the first eight */
    { static const struct { uint8_t osc, wave, e1; float h[8]; } T[] = {{OSC_WAVE, 0, 64, {0, -3.9f, -9.6f, -16.2f, -13.7f, -13.4f, -17.1f, -22.2f}}, {OSC_WAVE, 0, 110, {0, -13.1f, -11.1f, -14.2f, -19.5f, -15.7f, -32.1f, -17.9f}},
        {OSC_WAVE, 1, 64, {0, -2.9f, -9.3f, -43.5f, -14.0f, -12.4f, -16.5f, -43.6f}}, {OSC_DUAL, 3, 64, {0, -14.7f, -18.1f, -20.3f, -23.0f, -24.0f, -25.5f, -26.5f}}};
      uint32_t j; int a, b;
      for (j = 0; j < 4u; j++) { double m[8], e = 0; fresh(); eng_set(S1, Q_OSC, T[j].osc); eng_set(S1, Q_WAVE, T[j].wave); eng_set(S1, Q_ED1, T[j].e1); eng_set(S1, Q_ED2, 64); eng_set(S1, Q_AMPEG, AE_GATE); eng_trig(S1, 48, 100); run(.3); n = run(.4);
        for (a = 1; a <= 8; a++) { double c1 = 0, s1 = 0, f = 440 * pow(2, (48 - 69) / 12.) * a; for (i = 0; i < n; i++) { double w = .5 - .5 * cos(6.28318530718 * i / n); c1 += w * L[i] * cos(6.28318530718 * f * i / SR); s1 += w * L[i] * sin(6.28318530718 * f * i / SR); } m[a - 1] = 10 * log10(c1 * c1 + s1 * s1 + 1e-9); }
        for (b = 1; b < 8; b++) if (T[j].h[b] > -30) e = fmax(e, fabs(m[b] - m[0] - T[j].h[b])); CHECK(e < 2.5, "type %d wave %d EDIT1 %d as recorded: %.1f dB off at most", T[j].osc, T[j].wave, T[j].e1, e); eng_untrig(S1, 48); run(.1); } }
    /* pitch */
    fresh(); eng_set(S1, Q_OSC, OSC_WAVE); eng_set(S1, Q_WAVE, 3); eng_trig(S1, 69, 100); n = run(.5);
    { double f = pitch(L + 4000, (int)n - 4000); CHECK(fabs(f - 440) < 1.6, "A4 is %.2f Hz", f); }
    eng_untrig(S1, 69); run(.1); eng_set(S1, Q_TUNE, 127); eng_trig(S1, 57, 100); n = run(.5);
    { double f = pitch(L + 4000, (int)n - 4000); CHECK(fabs(1200 * log2(f / 220) - 50) < 6, "tune +50 cents: %.1f", 1200 * log2(f / 220)); }
    /* the filter's slopes */
    { double v[2][3]; int k, s; for (s = 0; s < 2; s++) for (k = 0; k < 3; k++) { fresh(); eng_pat.lpf12 = (uint8_t)s; eng_set(S1, Q_OSC, OSC_WAVE); eng_set(S1, Q_WAVE, 3); eng_set(S1, Q_CUT, 46); eng_trig(S1, 60 + 12 * k + 12, 100); n = run(.4); v[s][k] = 20 * log10(rms(L + 6000, (int)n - 6000)); }
      CHECK(v[0][1] - v[0][2] > 19 && v[0][1] - v[0][2] < 27, "low-pass, 24 dB: %.1f dB an octave", v[0][1] - v[0][2]); CHECK(v[1][1] - v[1][2] > 9 && v[1][1] - v[1][2] < 14, "low-pass, 12 dB: %.1f dB an octave", v[1][1] - v[1][2]); }
    /* time: rim shots each step at 120, then swing, then a roll of three */
    fresh(); eng_pat.bpm10 = 1200; eng_set(D1, Q_WAVE, 86); eng_set(D1, Q_LEVEL, 127); eng_set(D1, Q_EGT, 20); memset(eng_pat.trig[0], 255, 16);
    eng_play(1); n = run(4.0); c = onsets(L, n, at, 64); eng_play(0); run(.2);
    CHECK(c == 32, "32 steps in four seconds at 120: %d", c); { double e = 0; for (i = 1; (int)i < c; i++) e = fmax(e, fabs(at[i] - at[0] - i * 5512.5)); CHECK(e < 45, "furthest off its place: %.1f samples", e); }
    eng_pat.swing = 66; eng_play(1); n = run(2.0); c = onsets(L, n, at, 64); eng_play(0); run(.2);
    { double sw = 100. * (at[1] - at[0]) / (at[2] - at[0]); CHECK(fabs(sw - 66) < 1, "swing 66: %.1f %%", sw); }
    eng_pat.swing = 50; memset(eng_pat.trig[0], 0, 16); eng_pat.trig[0][0] = 1; eng_pat.roll = 3; eng_set(D1, Q_ROLL, 1); eng_play(1); n = run(1.9); c = onsets(L, n, at, 64); eng_play(0); run(.2); CHECK(c == 3 && abs((int)(at[1] - at[0]) - 1837) < 45, "a roll of three: %d hits, %u apart", c, c > 1 ? at[1] - at[0] : 0);
    /* accents, chokes, mute */
    fresh(); eng_set(D1, Q_WAVE, 86); eng_pat.trig[0][0] = 0x11; eng_pat.trig[9][0] = 1; eng_set(P_DACC, Q_LEVEL, 127); eng_play(1); run(1.0); eng_play(0); { int st = (int)(SR * 60 / 130 / 4); double a = rms(L + 20, 1200), b = rms(L + 4 * st + 20, 1200); CHECK(a / b > 1.8 && a / b < 2.4, "an accent: %.2f times", a / b); }
    fresh(); eng_set(D6A, Q_WAVE, 94); eng_set(D6B, Q_WAVE, 126); eng_trig(D6B, 60, 127); run(.2); { double a; eng_trig(D6A, 60, 1); run(.06); n = run(.2); a = rms(L, (int)n); eng_level(&i); CHECK(!(i >> D6B & 1), "6A stops 6B (%.4f left)", a); }
    fresh(); eng_pat.trig[0][0] = 1; eng_mute = 1; eng_play(1); n = run(.5); eng_play(0); CHECK(rms(L, (int)n) < 1e-5, "a muted part is silent"); eng_mute = 0;
    /* a key of one part, let go while another part's is still down, leaves its own part to the sequence again */
    fresh(); { uint32_t k; double a; for (k = 0; k < 16; k += 4) { eng_pat.note[1][k] = 57; eng_pat.gate[1][k] = 6; } eng_set(S1 + 1, Q_OSC, OSC_WAVE); eng_set(S1 + 1, Q_WAVE, 3); eng_set(S1 + 4, Q_LEVEL, 0); eng_trig(S1 + 4, 36, 100); run(.2); eng_trig(S1 + 1, 60, 100); run(.1); eng_untrig(S1 + 1, 60); run(.6); eng_play(1); n = run(1.); a = pitch(L + 1500, 3000); CHECK(rms(L + 1500, 3000) > .004 && fabs(a - 220) < 4, "a part plays on after its key, another part's still down: %.0f Hz", a); eng_play(0); eng_untrig(S1 + 4, 36); run(.2); }
    /* legato: a gate into the next note bends, and does not begin again */
    fresh(); eng_set(S1, Q_OSC, OSC_WAVE); eng_set(S1, Q_WAVE, 3); eng_set(S1, Q_AMPEG, AE_EG); eng_set(S1, Q_EGT, 100); eng_pat.note[0][0] = 57; eng_pat.gate[0][0] = 5; eng_pat.note[0][1] = 69; eng_pat.bpm10 = 600; eng_play(1); n = run(.5); eng_play(0);
    { double f = pitch(L + 13000, 3000), a = rms(L + 9000, 1500), b = rms(L + 12500, 1500); CHECK(fabs(f - 440) < 3 && b < a, "legato: %.0f Hz, its EG goes on falling (%.3f, %.3f)", f, a, b); }
    /* motion: recorded for one time round, then played */
    fresh(); eng_set(S1, Q_MOT, MO_SMOOTH); eng_pat.note[0][0] = 50; eng_rec = 1; eng_play(1); for (i = 0; i < 16; i++) { eng_set(S1, Q_CUT, i * 8); run(60. / 130 / 4); } run(.3); eng_rec = 0;
    { int k = eng_motion_find(&eng_pat, S1, Q_CUT); CHECK(k >= 0 && eng_pat.mot[k][12] > eng_pat.mot[k][3] + 50, "a turned knob becomes motion: %d .. %d", k < 0 ? -1 : eng_pat.mot[k][3], k < 0 ? -1 : eng_pat.mot[k][12]); { uint32_t lo = 127, hi = 0; for (i = 0; i < 200; i++) { uint32_t v; run(.0117); v = eng_live_q(S1, Q_CUT); if (v < lo) lo = v; if (v > hi) hi = v; } CHECK(hi > lo + 80, "and plays: %u .. %u", lo, hi); } } eng_play(0); run(.1);
    /* notes played in while it records land on the step */
    fresh(); eng_rec = 1; eng_play(1); run(60. / 130 / 4 * 4.1); eng_trig(S2, 64, 100); run(.2); eng_untrig(S2, 64); run(.1); eng_play(0); eng_rec = 0; run(.05); CHECK(eng_pat.note[1][4] == 64 && eng_pat.gate[1][4] >= 5 && eng_pat.gate[1][4] <= 9, "recorded: step 5, note %d, gate %.2f", eng_pat.note[1][4], gate_steps(eng_pat.gate[1][4]));
    /* the arpeggiator walks its scale */
    { pat_t p; int k, ok = 1, last = 0; static const int M[] = {0, 3, 5, 7, 10}; eng_defaults(&p); for (k = -63; k <= 63; k++) { int v = eng_scale_note(&p, k), m = ((v - 60) % 12 + 12) % 12, j, in = 0; for (j = 0; j < 5; j++) in |= M[j] == m; if (!in || (k > -63 && v < last)) ok = 0; last = v; } CHECK(ok && eng_scale_note(&p, 0) == 60 && eng_scale_note(&p, 5) == 63, "minor pentatonic about C4, %d at the top", last); }
    /* an outside clock at 100 */
    fresh(); eng_pat.bpm10 = 1800; eng_set(D1, Q_WAVE, 86); eng_set(D1, Q_EGT, 20); eng_set(D1, Q_LEVEL, 127); memset(eng_pat.trig[0], 0x11, 16); { double t = 0, nx = 0; uint32_t k = 0; eng_clock(2, 0); for (n = 0; n < 44100 * 8; n += BLK) { while (nx <= t) { eng_clock(1, (uint32_t)(k * 600000.)); k++; nx = k * 1102.5; } eng_render(L + n, R + n, BLK); t += BLK; } c = onsets(L, n, at, 64); { double e = 0; for (i = 4; (int)i < c; i++) e = fmax(e, fabs((double)(at[i] - at[i - 1]) - 26460)); CHECK(c >= 13 && e < 200, "follows a clock of 100 BPM: %d beats, %.0f samples off at most", c, e); } } eng_play(0); eng_clock(0, 0); run(.2);
    /* the tubes, against what was measured */
    { static const float X[] = {.175f, .375f, .575f, .925f}, H[] = {.242f, .493f, .673f, .912f}, F[] = {.304f, .517f, .617f, .798f}; int g, k; double e = 0; for (g = 1; g < 3; g++) for (k = 0; k < 4; k++) { static float a[4096], b[4096]; int j; double m = 0; for (j = 0; j < 60; j++) { memset(a, 0, sizeof a); tube_run(a, b, 128, g * .5f); } for (j = 0; j < 4096; j++) a[j] = b[j] = X[k] * sinf(j * .05f); tube_run(a, b, 4096, g * .5f); for (j = 1000; j < 4096; j++) m = fmax(m, a[j]); e = fmax(e, fabs(m - (g == 1 ? H[k] : F[k]))); } CHECK(e < .02, "TUBE GAIN 50 and 100 %%: within %.3f of the original's curve", e); }
    /* a pattern packed and back */
    { static pat_t p, q; static uint8_t b[4084]; uint32_t k, r = 7, m; eng_defaults(&p); p.len = 8; for (i = 0; i < 5; i++) for (k = 0; k < 128; k++) { r = r * 1664525 + 1013904223; p.note[i][k] = (r >> 20) & 1 ? (r >> 24) & 127 : 0; } for (i = 0; i < 24; i++) { p.motp[i] = (uint8_t)(9 + i % 5); p.motq[i] = Q_CUT; for (k = 0; k < 128; k++) p.mot[i][k] = (uint8_t)(k < 64 ? k : 64); } pat_trim(&p); m = pat_pack(&p, b, sizeof b); CHECK(m && !pat_unpack(b, m, &q) && !memcmp(&p, &q, sizeof p), "a full pattern packs into %u bytes and comes back", m); }
    printf("%s\n", fails ? "FAILED" : "all good");
    return fails != 0;
}
