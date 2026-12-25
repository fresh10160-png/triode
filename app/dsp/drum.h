/* SPDX-License-Identifier: MPL-2.0 */
/* A drum: one or two one-shots (dsp/smp.c), each with its speed and its fall, through a low-pass and a push. Mostly two: what lies low at a low rate, and the
 * bright part at a full one for as long as it is heard. Four bits a sample for what has a pitch, three or two for noise, where the coding's own noise is
 * only a little more of the same. All made on a computer: tools/make_drums.py, tools/samples/own. */
#pragma once
#include <stdint.h>
#include "hb.h"
typedef struct { uint32_t at; uint16_t n, rate; uint8_t ix; } smp_t;     /* where, samples, their rate, the first step; IX3 and IX2 on it: three and two bits a sample; IX6: six, on a logarithmic scale */
#define IX3 100
#define IX2 189
#define IX6 254
extern const smp_t SMP[];
extern const uint8_t SMP_DATA[];
typedef struct { uint16_t s1, s2; int8_t p1; uint8_t d1; int8_t p2; uint8_t d2, l2, lp, drv, lev; } drum_t;     /* pitch: quarter tones; falls and low-pass: 127 none; s2 65535: none */
typedef struct { const uint8_t *d; uint32_t i, n; int32_t pred, ix; float h[4], f, inc, a, da; uint8_t bits; } splay_t;
typedef struct {
    splay_t s[2];
    float pm, lp, z1, z2, dr, lev, hu[HB_UP], hd[HB_DN];
    uint8_t on;
} dvoice_t;
#ifndef HOT                              /* hot.h: what runs from RAM */
#define HOT
#define FAR(f) (f)
#endif
#ifndef DRUM_FN
#define DRUM_FN static                   /* engine.c has the code, for itself and for synth.c, which says DRUM_ELSEWHERE */
#endif
#ifdef DRUM_ELSEWHERE
extern const int16_t IMA_S[89];
extern const int8_t IMA_I[8];
void drum_on(dvoice_t *v, const drum_t *d, float r);
void drum_run(dvoice_t *v, float *out, int n);
#else
#ifndef DR_EXP2
#include "fastmath.h"
#define DR_EXP2(x) fm_exp2f(x)
#endif
DRUM_FN const int16_t IMA_S[89] = {7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130,
    143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878,
    2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818,
    18500, 20350, 22385, 24623, 27086, 29794, 32767};
DRUM_FN const int8_t IMA_I[8] = {-1, -1, -1, -1, 2, 4, 6, 8};
/* (101^(k/31) - 1) / 100: 27 dB over its own noise however loud, and that noise led under the sound's spectrum by the encoder (tools/samples/logq.py) */
static const float LG6[32] = {0.000000f, 0.001605f, 0.003468f, 0.005630f, 0.008139f, 0.011051f, 0.014431f, 0.018352f, 0.022904f, 0.028186f, 0.034315f, 0.041429f, 0.049685f, 0.059266f, 0.070385f, 0.083290f, 0.098265f, 0.115645f, 0.135814f, 0.159221f, 0.186386f, 0.217911f, 0.254498f, 0.296957f, 0.346232f, 0.403417f, 0.469782f, 0.546800f, 0.636182f, 0.739912f, 0.860294f, 1.000000f};
HOT static float ima_next(splay_t *s)
{
    uint32_t c, k = s->i;
    int32_t st, d;
    if (k >= s->n) return 0.0f;
    s->i++;
    if (s->bits == 6u) {
        const uint8_t *q = s->d + (k >> 2) * 3u;
        k = (k & 3u) * 6u;
        c = ((uint32_t)q[k >> 3] | (uint32_t)(k < 18u ? q[(k >> 3) + 1u] : 0u) << 8) >> (k & 7u) & 63u;
        return c & 32u ? -LG6[c & 31u] : LG6[c];
    }
    st = IMA_S[s->ix];
    if (s->bits == 2u) {
        c = s->d[k >> 2] >> ((k & 3u) << 1);
        d = c & 1u ? st + (st >> 1) : st >> 1;
        s->pred += c & 2u ? -d : d;
        s->ix += c & 1u ? 2 : -1;
    } else if (s->bits == 3u) {
        const uint8_t *q = s->d + (k >> 3) * 3u;
        k = (k & 7u) * 3u;
        c = ((uint32_t)q[k >> 3] | (uint32_t)(k < 16u ? q[(k >> 3) + 1u] : 0u) << 8) >> (k & 7u);
        d = (int32_t)(2u * (c & 3u) + 1u) * st >> 2;
        s->pred += c & 4u ? -d : d;
        s->ix += (c & 3u) == 3u ? 3 : (c & 2u) ? 1 : -1;
    } else {
        c = s->d[k >> 1] >> ((k & 1u) << 2) & 15u;
        d = st >> 3;
        if (c & 1u) d += st >> 2;
        if (c & 2u) d += st >> 1;
        if (c & 4u) d += st;
        s->pred += c & 8u ? -d : d;
        s->ix += IMA_I[c & 7u];
    }
    if (s->pred > 32767) s->pred = 32767; else if (s->pred < -32768) s->pred = -32768;
    if (s->ix < 0) s->ix = 0; else if (s->ix > 88) s->ix = 88;
    return (float)s->pred * (1.0f / 32768.0f);
}
static inline float dr_fall(int v, float r) { return v >= 127 ? 1.0f : DR_EXP2(-9.97f * r / (0.012f * DR_EXP2((float)v * (8.0f / 127.0f)) * 44100.0f)); }     /* 60 dB in 12 ms .. 3 s */
static void splay_on(splay_t *s, uint32_t k, int p, int d, float lev, float r)
{
    const smp_t *m = &SMP[k];
    float v = DR_EXP2((float)p * (1.0f / 24.0f)) * r;
    int j;
    s->d = SMP_DATA + m->at; s->i = 0; s->n = m->n; s->pred = 0;
    if (m->ix == IX6) { s->bits = 6u; s->ix = 0; } else if (m->ix >= IX2) { s->bits = 2u; s->ix = m->ix - IX2; } else if (m->ix >= IX3) { s->bits = 3u; s->ix = m->ix - IX3; } else { s->bits = 4u; s->ix = m->ix; }
    s->h[0] = 0.0f;
    for (j = 1; j < 4; j++) s->h[j] = FAR(ima_next)(s);
    s->f = 0.0f; s->inc = (float)m->rate * (1.0f / 44100.0f) * v; s->a = lev; s->da = dr_fall(d, v);
}
DRUM_FN void drum_on(dvoice_t *v, const drum_t *d, float r)      /* r: speed */
{
    splay_on(&v->s[0], d->s1, d->p1, d->d1, 1.0f, r);
    if (d->s2 != 65535u) splay_on(&v->s[1], d->s2, d->p2, d->d2, (float)(d->l2 * d->l2) * (1.0f / 8064.5f), r); else v->s[1].a = 0.0f;
    v->lp = d->lp >= 127u ? 0.0f : DR_EXP2((float)d->lp * (7.0f / 127.0f)) * 130.0f * (6.2831853f / 44100.0f) * (r > 1.0f ? r : 1.0f);
    if (v->lp > 0.9f) v->lp = 0.9f;
    v->z1 = v->z2 = 0.0f; v->pm = 1.0f;
    if (d->drv) { int j; for (j = 0; j < (int)HB_UP; j++) v->hu[j] = 0.0f; for (j = 0; j < (int)HB_DN; j++) v->hd[j] = 0.0f; }
    v->dr = d->drv ? 1.0f + (float)(d->drv * d->drv) * (11.0f / 16129.0f) : 0.0f;
    v->lev = (float)d->lev * (1.0f / 100.0f);
    v->on = 1;
}
HOT DRUM_FN void drum_run(dvoice_t *v, float *out, int n)         /* adds n samples */
{
    float t[32], lv = 0.0f;
    int i, k;
    if (!v->on) return;
    while (n > 0) {
        int m = n > 32 ? 32 : n;
        for (i = 0; i < m; i++) t[i] = 0.0f;
        for (k = 0; k < 2; k++) {
            splay_t *s = &v->s[k];
            float f = s->f, a = s->a, inc = s->inc * v->pm, h0 = s->h[0], h1 = s->h[1], h2 = s->h[2], h3 = s->h[3];
            if (a < 1e-4f || s->i >= s->n + 3u) { if (k == 0 || a < 1e-4f) s->a = 0.0f; continue; }
            if (inc > 8.0f) inc = 8.0f;
            for (i = 0; i < m; i++) {
                float c1 = 0.5f * (h2 - h0), c2 = h0 - 2.5f * h1 + 2.0f * h2 - 0.5f * h3, c3 = 0.5f * (h3 - h0) + 1.5f * (h1 - h2);
                t[i] += (((c3 * f + c2) * f + c1) * f + h1) * a;
                a *= s->da;
                f += inc;
                while (f >= 1.0f) { f -= 1.0f; h0 = h1; h1 = h2; h2 = h3; if (s->i < s->n) h3 = ima_next(s); else { h3 = 0.0f; s->i++; } }
            }
            s->f = f; s->a = a; s->h[0] = h0; s->h[1] = h1; s->h[2] = h2; s->h[3] = h3;
            lv += a;
        }
        if (v->lp > 0.0f) {
            float z1 = v->z1, z2 = v->z2, g = v->lp;
            for (i = 0; i < m; i++) { z1 += (t[i] - z1) * g; z2 += (z1 - z2) * g; t[i] = z2; }
            v->z1 = z1; v->z2 = z2;
        }
        if (v->dr > 0.0f) {
            float g = v->dr, q = 1.0f / (0.45f + 0.55f * (g > 3.0f ? 1.0f : g * (27.0f + g * g) / (27.0f + 9.0f * g * g)));
            float u[64], w[HB_DN + 64u];                    /* pushed at twice the rate */
            hb_up(v->hu, t, (uint32_t)m, u, w);
            for (i = 0; i < 2 * m; i++) { float x = u[i] * g, y; x = x > 3.0f ? 3.0f : x < -3.0f ? -3.0f : x; y = x * x; u[i] = x * (27.0f + y) / (27.0f + 9.0f * y) * q; }
            hb_down(v->hd, u, (uint32_t)m, t, w);
        }
        for (i = 0; i < m; i++) out[i] += t[i] * v->lev;
        out += m; n -= m;
    }
    if (lv < 1e-4f) v->on = 0;
}
#endif
