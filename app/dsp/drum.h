/* SPDX-License-Identifier: MPL-2.0 */
/* A drum: no sample but a small synthesizer of 40 numbers: a tone whose pitch falls, three partials, two noises through a
 * filter each, a cluster of six squares for metal, a burst for claps. Numbers 0..127, all of them logarithmic. */
#pragma once
#include <stdint.h>
enum { D_F0, D_PA, D_PT, D_TL, D_TD, D_TS, D_TA, D_R2, D_L2, D_D2, D_R3, D_L3, D_D3, D_R4, D_L4, D_D4,
       D_NF, D_NQ, D_NL, D_NA, D_ND, D_NM, D_XF, D_XQ, D_XL, D_XA, D_XD, D_XM, D_MF, D_ML, D_MD, D_MH, D_BN, D_BT, D_NE, D_XE, ND };
typedef struct { uint8_t p[ND]; } drum_t;
typedef struct {
    float x[4], y[4], a[4], da[4], w[4];        /* four turning pairs, their levels and falls */
    float pm, pe, dpe, pa, w0, shape, ta, dta;
    float s1, s2, n_a, n_d, n_l, n_up, nf, nk, m0, m1, m2, ne;
    float t1, t2, x_a, x_d, x_l, x_up, xf, xk, k0, k1, k2, xe;
    float mp[6], mi[6], ma, md, h1, h2, mh;
    uint32_t rnd, t, bt; int32_t bn;
    uint8_t on, rev;
} dvoice_t;
#ifndef DR_EXP2                          /* the fitting tool on a computer brings its own */
#include "fastmath.h"
#define DR_EXP2(x) fm_exp2f(x)
#define DR_SIN(x) fm_sinf(x)
#define DR_COS(x) fm_cosf(x)
#define DR_TAN(x) fm_tanf(x)
#define fabsf fm_fabsf
#endif
static inline float dr_log(int v, float lo, float octs) { return lo * DR_EXP2((float)v * (1.0f / 127.0f) * octs); }
static inline float dr_lev(int v) { return v ? DR_EXP2((float)(v - 127) * (10.0f / 127.0f)) : 0.0f; }       /* 60 dB */
static inline float dr_fall(int v, float r) { return DR_EXP2(-9.97f / (dr_log(v, 0.004f, 11.0f) * 44100.0f) * r); }    /* 60 dB in 4 ms .. 8 s */
static void dr_filter(int f, int q, int m, float r, float *g, float *k, float *lp, float *bp, float *hp)
{
    float fc = dr_log(f, 60.0f, 8.1f) * r, w;
    if (fc > 17000.0f) fc = 17000.0f;
    w = DR_TAN(3.14159265f * fc / 44100.0f);
    *g = w;
    *k = 2.0f * DR_EXP2(-(float)q * (5.0f / 127.0f));
    *lp = m < 64 ? 1.0f - (float)m / 64.0f : 0.0f;
    *hp = m > 64 ? (float)(m - 64) / 63.0f : 0.0f;
    *bp = (1.0f - *lp - *hp) * *k;
}
static void drum_on(dvoice_t *v, const drum_t *d, float r)      /* r: speed, as a sample played faster */
{
    const uint8_t *p = d->p;
    static const float RT[6] = {1.0f, 1.342f, 1.2312f, 1.6532f, 1.9523f, 2.1523f};
    int i;
    v->w0 = dr_log(p[D_F0], 25.0f, 8.0f) * r * (6.2831853f / 44100.0f);
    v->pa = (float)p[D_PA] * (6.0f / 127.0f);                   /* octaves */
    v->pe = v->pm = 1.0f;
    v->dpe = DR_EXP2(-1.4427f * r / (dr_log(p[D_PT], 0.0008f, 9.5f) * 44100.0f));
    v->shape = (float)p[D_TS] * (1.0f / 127.0f);
    for (i = 0; i < 4; i++) {
        v->x[i] = 1.0f; v->y[i] = 0.0f;
        v->a[i] = dr_lev(i ? p[D_L2 + (i - 1) * 3] : p[D_TL]);
        v->da[i] = dr_fall(i ? p[D_D2 + (i - 1) * 3] : p[D_TD], r);
        v->w[i] = i ? dr_log(p[D_R2 + (i - 1) * 3], 0.4f, 6.0f) : 1.0f;
    }
    v->ta = 0.0f; v->dta = r / (1.0f + (float)(p[D_TA] * p[D_TA]) * 0.08f * (p[D_TA] > 100 ? DR_EXP2((float)(p[D_TA] - 100) * 0.2f) : 1.0f));
    v->rev = p[D_TA] > 100;                                      /* a sound played backwards: up to its end, then gone */
    dr_filter(p[D_NF], p[D_NQ], p[D_NM], r, &v->nf, &v->nk, &v->m0, &v->m1, &v->m2);
    dr_filter(p[D_XF], p[D_XQ], p[D_XM], r, &v->xf, &v->xk, &v->k0, &v->k1, &v->k2);
    v->n_l = dr_lev(p[D_NL]) * 2.0f; v->x_l = dr_lev(p[D_XL]) * 2.0f;
    v->n_a = v->x_a = 0.0f;
    v->n_up = r / (1.0f + 44100.0f * (dr_log(p[D_NA], 0.0002f, 13.0f) - 0.0002f));
    v->x_up = r / (1.0f + 44100.0f * (dr_log(p[D_XA], 0.0002f, 13.0f) - 0.0002f));
    v->n_d = dr_fall(p[D_ND], r); v->x_d = dr_fall(p[D_XD], r);
    v->ne = v->xe = 1.0f;
    v->s1 = v->s2 = v->t1 = v->t2 = v->h1 = v->h2 = 0.0f;
    v->ma = dr_lev(p[D_ML]); v->md = dr_fall(p[D_MD], r);
    for (i = 0; i < 6; i++) { v->mp[i] = 0.13f * (float)i; v->mi[i] = dr_log(p[D_MF], 120.0f, 4.5f) * RT[i] * r / 44100.0f; if (v->mi[i] > 0.45f) v->mi[i] = 0.45f; }
    { float fc = dr_log(p[D_MH], 1000.0f, 4.0f) * r; v->mh = DR_EXP2(-9.0647f * (fc > 16000.0f ? 16000.0f : fc) / 44100.0f); }
    v->bn = p[D_BN] * 5 / 128; v->bt = (uint32_t)(dr_log(p[D_BT], 0.003f, 3.5f) * 44100.0f / r);
    v->rnd = 0x1234567u; v->t = 0; v->on = 1;
}
static void drum_run(dvoice_t *v, float *out, int n)             /* adds n samples */
{
    float c[4], s[4], lv = 0;
    int i, j;
    if (!v->on) return;
    { float k = v->w0 * v->pm * DR_EXP2(v->pa * v->pe);
      for (j = 0; j < 4; j++) { float w = k * v->w[j]; if (w > 2.9f) { w = 0; v->a[j] = 0; } c[j] = DR_COS(w); s[j] = DR_SIN(w); } }
    { int act[4]; for (j = 0; j < 4; j++) act[j] = v->a[j] > 1e-5f;
      float drv = 1.0f + 7.0f * v->shape * v->shape;
      int nn = v->n_l > 0.002f, xx = v->x_l > 0.002f, mm = v->ma > 1e-5f;
      float d1 = 1.0f / (1.0f + v->nf * (v->nf + v->nk)), d2 = 1.0f / (1.0f + v->xf * (v->xf + v->xk));
      for (i = 0; i < n; i++) {
        float o = 0.0f, z;
        for (j = 0; j < 4; j++) if (act[j]) {
            float x = v->x[j] * c[j] - v->y[j] * s[j];
            v->y[j] = v->x[j] * s[j] + v->y[j] * c[j]; v->x[j] = x;
            z = v->y[j];
            if (j == 0 && v->shape > 0.0f) { z *= drv; z = z / (1.0f + fabsf(z)) * (1.0f + drv) / drv; }
            o += z * v->a[j]; v->a[j] *= v->da[j];
        }
        if (v->ta < 1.0f) { v->ta += v->dta; if (v->ta > 1.0f) { v->ta = 1.0f; if (v->rev) for (j = 0; j < 4; j++) v->da[j] *= 0.997f; } o *= v->rev ? v->ta * v->ta : v->ta; }
        v->rnd = v->rnd * 1664525u + 1013904223u;
        z = (float)(int32_t)v->rnd * (1.0f / 2147483648.0f);
        if (v->bn > 0 && ++v->t >= v->bt) { v->t = 0; v->bn--; v->n_a = 0.0f; v->ne = 1.0f; }
        if (nn) {
            float hp = (z - (v->nk + v->nf) * v->s1 - v->s2) * d1, bp = v->nf * hp + v->s1, lp = v->nf * bp + v->s2;
            v->s1 = v->nf * hp + bp; v->s2 = v->nf * bp + lp;
            if (v->n_a < 1.0f) v->n_a += v->n_up; else v->ne *= v->bn > 0 ? v->n_d * v->n_d * v->n_d : v->n_d;
            o += (lp * v->m0 + bp * v->m1 + hp * v->m2) * v->n_l * (v->n_a < 1.0f ? v->n_a * v->n_a : 1.0f) * v->ne;
        }
        if (xx) {
            float y = -z, hp = (y - (v->xk + v->xf) * v->t1 - v->t2) * d2, bp = v->xf * hp + v->t1, lp = v->xf * bp + v->t2;
            v->t1 = v->xf * hp + bp; v->t2 = v->xf * bp + lp;
            if (v->x_a < 1.0f) v->x_a += v->x_up; else v->xe *= v->x_d;
            o += (lp * v->k0 + bp * v->k1 + hp * v->k2) * v->x_l * (v->x_a < 1.0f ? v->x_a * v->x_a : 1.0f) * v->xe;
        }
        if (mm) {
            float q = 0.0f, h, e = v->pm;
            for (j = 0; j < 6; j++) { v->mp[j] += v->mi[j] * e; if (v->mp[j] >= 1.0f) v->mp[j] -= 1.0f; q += v->mp[j] < 0.5f ? 0.3f : -0.3f; }
            h = q - v->h1; v->h1 = q - v->mh * h; q = h; h = q - v->h2; v->h2 = q - v->mh * h;
            o += h * v->ma; v->ma *= v->md;
        }
        out[i] += o;
      }
    }
    for (i = 0; i < 4; i++) { float m = 1.5f - 0.5f * (v->x[i] * v->x[i] + v->y[i] * v->y[i]); v->x[i] *= m; v->y[i] *= m; lv += v->a[i]; }
    for (i = 0; i < n; i += 32) { float q = v->dpe; q *= q; q *= q; q *= q; q *= q; q *= q; v->pe *= q; }
    lv += v->ma + (v->n_a < 1.0f || v->bn > 0 ? 1.0f : v->ne) * v->n_l * (v->n_l > 0.002f) + (v->x_a < 1.0f ? 1.0f : v->xe) * v->x_l * (v->x_l > 0.002f);
    if (lv < 0.0004f) v->on = 0;
}
