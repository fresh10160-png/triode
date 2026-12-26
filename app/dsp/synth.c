/* SPDX-License-Identifier: MPL-2.0 */
#define DRUM_ELSEWHERE
#include "synth.h"
#include "hot.h"
#include "pcm.h"
#include "drums.h"
#define FS2 88200.0f
#define AI static inline __attribute__((always_inline))
const float *eng_ain;

/* ------------------------------------------------------------------ shapes --- */
AI float wrap(float p) { return p >= 1.0f ? p - 1.0f : p; }
AI float sinp(float p)                   /* sin(2 pi p), p 0..1: -90 dB */
{
    float x = p < 0.25f ? 4.0f * p : p < 0.75f ? 2.0f - 4.0f * p : 4.0f * p - 4.0f, y = x * x;
    return x * (1.5707949f + y * (-0.64592099f + y * (0.07948766f + y * -0.00436248f)));
}
AI float sin_any(float p) { p -= fm_floorf(p); return sinp(p >= 1.0f ? 0.0f : p); }
AI float trip(float p) { return p < 0.25f ? 4.0f * p : p < 0.75f ? 2.0f - 4.0f * p : 4.0f * p - 4.0f; }
AI float blep(float p, float d, float id)      /* a step of +2 at p = 0, what a naive one lacks */
{
    if (p < d) { p = p * id - 1.0f; return -p * p; }
    if (p > 1.0f - d) { p = (p - 1.0f) * id + 1.0f; return p * p; }
    return 0.0f;
}
AI float saw(float p, float d, float id) { return 2.0f * p - 1.0f - blep(p, d, id); }
AI float squ(float p, float w, float d, float id)
{
    float q = p - w;
    if (q < 0.0f) q += 1.0f;
    return (p < w ? 1.0f : -1.0f) + blep(p, d, id) - blep(q, d, id);
}
AI float tsat(float x)                   /* tanh, near enough */
{
    float y;
    if (x > 3.0f) return 1.0f;
    if (x < -3.0f) return -1.0f;
    y = x * x;
    return x * (27.0f + y) / (27.0f + 9.0f * y);
}
AI uint32_t rnd_(uint32_t *r) { return *r = *r * 1664525u + 1013904223u; }
AI float noise(uint32_t *r) { return (float)(int32_t)rnd_(r) * (1.0f / 2147483648.0f); }
/* a basic wave into b; w: saw, square, triangle, sine, noise */
HOT static void gen(uint32_t w, float *ph, float d, float *b, uint32_t n, uint32_t *rnd)
{
    float p = *ph, id;
    uint32_t i;
    if (d > 0.45f) d = 0.45f;
    id = 1.0f / d;
    switch (w) {
    case 0: for (i = 0; i < n; i++) { b[i] = -saw(p, d, id); p = wrap(p + d); } break;      /* falling, as the original's: two waves add from the bottom up */
    case 1: for (i = 0; i < n; i++) { b[i] = squ(p, 0.5f, d, id); p = wrap(p + d); } break;
    case 2: for (i = 0; i < n; i++) { b[i] = trip(p); p = wrap(p + d); } break;
    case 3: for (i = 0; i < n; i++) { b[i] = sinp(p); p = wrap(p + d); } break;
    default: for (i = 0; i < n; i++) b[i] = noise(rnd) * 0.9f; break;
    }
    *ph = p;
}
/* how EDIT 1 bends a wave, fitted to recordings of an EMX-1 (docs/ACCURACY.md) */
#define PMI (7.2f / 6.2831853f)
#define PMP(a) (0.30f * (a) - 0.10f)
static const float LV[5] = {0.75f, 0.62f, 1.0f, 0.95f, 0.8f};      /* about as loud as each other */

/* the manual's pitch knob: nothing about the middle, then detuning, +-14 .. +-47 semitones 1..12, +-63 two octaves */
AI float osc_semis(float e)          /* e: -63..63 */
{
    float a = fm_fabsf(e), s;
    if (a < 2.0f) return 0.0f;
    if (a < 14.0f) s = (a - 2.0f) * (a - 2.0f) * 0.004f;                          /* up to 58 cents */
    else if (a < 47.5f) s = fm_floorf((a - 11.0f) * (1.0f / 3.0f) + 0.01f);
    else s = fm_floorf(12.5f + (a - 47.0f) * 0.75f);
    return e < 0.0f ? -s : s;
}
AI float ratio(float semis) { return fm_exp2f(semis * (1.0f / 12.0f)); }
AI float harm(float e) { return 0.25f * (fm_floorf(e + 0.5f) + 1.0f); }
AI float smooth_oct(float e) { return fm_exp2f(e * (4.0f / 127.0f)); }        /* 0..4 octaves: 31, 63, 95, 127 */

static const uint8_t CHORD[16][4] = {{0, 4, 7, 12}, {0, 4, 7, 9}, {0, 4, 7, 10}, {0, 4, 7, 11}, {0, 4, 6, 10}, {0, 3, 7, 12},
    {0, 3, 7, 9}, {0, 3, 7, 10}, {0, 3, 7, 11}, {0, 3, 6, 12}, {0, 3, 6, 9}, {0, 3, 6, 10}, {0, 4, 8, 12}, {0, 4, 8, 10}, {0, 5, 7, 12}, {0, 5, 7, 10}};

/* ------------------------------------------------------------- oscillators --- */
HOT static void comb_run(sv_t *v, float *x, float hz, float ed1, float ed2)
{
    float L = FS2 / (hz * smooth_oct(ed2)), fb = ed1 * (1.0f / 127.0f), t, dl, g;
    uint32_t i, w = v->cw;
    if (L > (float)COMB - 8.0f) L = (float)COMB - 8.0f;
    if (L < 6.0f) L = 6.0f;
    L -= 1.0f;                           /* the damping's own delay */
    fb = fb * (1.98f - 0.985f * fb);     /* 0 .. 0.995, most of it at the top */
    if (v->first) { v->cdl = L; v->cfb = fb; }
    dl = (L - v->cdl) * (1.0f / (float)N2);
    g = (fb - v->cfb) * (1.0f / (float)N2);
    for (i = 0; i < N2; i++) {
        uint32_t k;
        float f, y;
        v->cdl += dl; v->cfb += g;
        k = (uint32_t)v->cdl;
        f = v->cdl - (float)k;
        t = (float)v->comb[(w - k) & (COMB - 1u)];
        y = t + f * ((float)v->comb[(w - k - 1u) & (COMB - 1u)] - t);
        v->clp += (y - v->clp) * 0.62f;
        t = x[i] * 8000.0f + v->clp * v->cfb;
        if (t > 24000.0f || t < -24000.0f) t = (t > 0.0f ? 24000.0f : -24000.0f) + (t - (t > 0.0f ? 24000.0f : -24000.0f)) * 0.2f;
        if (t > 32767.0f) t = 32767.0f;
        if (t < -32767.0f) t = -32767.0f;
        w++;
        v->comb[w & (COMB - 1u)] = (int16_t)t;
        x[i] = t * (1.0f / 8000.0f) * (1.0f - 0.45f * v->cfb);
    }
    v->cw = w;
}
static void pcm_stage(sv_t *v, int k)    /* one of its four stages, the harmonics below half the rate */
{
    const pcm_t *s = &PCM[v->built];
    float *t = v->tab[k];
    int h, i;
    for (i = 0; i < PCMT; i++) t[i] = 0.0f;
    for (h = 0; h < v->bnh; h++) {
        float a = s->h[k][h] ? fm_exp2f((float)(s->h[k][h] - 255) * (1.0f / 24.0f)) : 0.0f, c, sn, x, y;
        if (a < 0.002f) continue;
        sn = fm_sinf((float)(h + 1) * (6.2831853f / (float)PCMT)); c = fm_cosf((float)(h + 1) * (6.2831853f / (float)PCMT));
        x = a * PCM_SN[h & 15]; y = a * PCM_CS[h & 15];
        for (i = 0; i < PCMT; i++) { float q = x * c - y * sn; t[i] += y; y = x * sn + y * c; x = q; }
    }
    t[PCMT] = t[0];
}
static void pcm_build(sv_t *v, uint32_t wave, float hz)          /* two stages now, the others in the next ticks; none when they are there */
{
    static const uint8_t STEP[13] = {40, 32, 25, 20, 16, 12, 9, 7, 5, 4, 3, 2, 1};
    int nh = (int)(20000.0f / (hz < 20.0f ? 20.0f : hz)), k = 0;
    while (k < 12 && STEP[k] > nh) k++;
    if (v->bnh == STEP[k] && v->built == wave) return;
    v->bnh = STEP[k]; v->built = (uint8_t)wave;
    pcm_stage(v, 0); pcm_stage(v, 1);
    v->bleft = 12;
}
/* the waves that are recordings (tools/samples/tones.py); the others are sets of harmonics */
static uint32_t tone_of(uint32_t wave)
{
    static const uint8_t T[72] = {
        [0] = TN_PIA + 1, [1] = TN_RHO + 1, [2] = TN_CLV + 1, [5] = TN_MAR + 1, [6] = TN_VIB + 1, [8] = TN_FLU + 1, [9] = TN_SAX + 1,
        [10] = TN_SAX + 1, [11] = TN_BRS + 1, [12] = TN_MUT + 1, [13] = TN_BRS + 1, [14] = TN_CHO + 1, [15] = TN_CHO + 1, [17] = TN_VIO + 1,
        [18] = TN_STR + 1, [19] = TN_PIZ + 1, [20] = TN_AGT + 1, [21] = TN_AGT + 1, [22] = TN_FGT + 1, [23] = TN_FGT + 1, [25] = TN_ABS + 1,
        [26] = TN_EBS + 1, [28] = TN_PBS + 1, [29] = TN_PBS + 1, [55] = TN_ORH + 1, [59] = TN_RV1 + 1, [62] = TN_RV2 + 1, [65] = TN_PIA + 1,
        [67] = TN_EPN + 1, [69] = TN_STR + 1, [70] = TN_AGT + 1};
    return wave < 72u ? T[wave] : 0u;
}
HOT static float tone_next(tplay_t *s)
{
    uint32_t c;
    int32_t st, d;
    if (s->i >= s->n) {
        if (s->loop >= s->n) return 0.0f;
        s->i = s->loop; s->pred = s->lp; s->ix = s->li;
    } else if (s->i == s->loop) { s->lp = s->pred; s->li = s->ix; }
    c = s->d[s->i >> 1] >> ((s->i & 1u) << 2) & 15u;
    s->i++;
    st = IMA_S[s->ix];
    d = st >> 3;
    if (c & 1u) d += st >> 2;
    if (c & 2u) d += st >> 1;
    if (c & 4u) d += st;
    s->pred += c & 8u ? -d : d;
    if (s->pred > 32767) s->pred = 32767; else if (s->pred < -32768) s->pred = -32768;
    s->ix += IMA_I[c & 7u];
    if (s->ix < 0) s->ix = 0; else if (s->ix > 88) s->ix = 88;
    return (float)s->pred * (1.0f / 32768.0f);
}
AI void tone_run(sv_t *v, float *x, float d)
{
    const tone_t *m = &TONE[v->tone - 1u];
    const pcm_t *s = &PCM[v->pcm_n];
    float t[CT], a = 1.0f, g = v->chn > 1u ? 0.5f : 0.95f, base = d * FS2 * (1.0f / 440.0f) * fm_exp2f((69.0f - m->root) * (1.0f / 12.0f)) * m->rate * (1.0f / SR);
    float at = m->loop < 65535u ? (float)m->loop / m->rate : 1.0f;
    uint32_t i, c;
    if (!s->sus && v->pt > at) a = fm_exp2f(-(v->pt - at) * (float)s->decay * 0.3f);
    for (i = 0; i < CT; i++) t[i] = 0.0f;
    for (c = 0; c < v->chn; c++) {
        tplay_t *q = &v->tn[c];
        float inc = base * (v->ch[c] ? ratio((float)v->ch[c]) : 1.0f), f = q->f, h0 = q->h[0], h1 = q->h[1], h2 = q->h[2], h3 = q->h[3];
        if (inc > 8.0f) inc = 8.0f;
        for (i = 0; i < CT; i++) {
            float c1 = 0.5f * (h2 - h0), c2 = h0 - 2.5f * h1 + 2.0f * h2 - 0.5f * h3, c3 = 0.5f * (h3 - h0) + 1.5f * (h1 - h2);
            t[i] += (((c3 * f + c2) * f + c1) * f + h1) * g;
            f += inc;
            while (f >= 1.0f) { f -= 1.0f; h0 = h1; h1 = h2; h2 = h3; h3 = tone_next(q); }
        }
        q->f = f; q->h[0] = h0; q->h[1] = h1; q->h[2] = h2; q->h[3] = h3;
    }
    for (i = 0; i < CT; i++) { float y = t[i] * a; x[2u * i] = 0.5f * (v->hist + y); x[2u * i + 1u] = y; v->hist = y; }
    v->pt += (float)CT / SR;
}
static void pcm_chord(sv_t *v, uint32_t wave, int n)
{
    v->chn = 1; v->ch[0] = 0;
    if (PCM[wave].chord) {
        const uint8_t *c = PCM_CH[PCM[wave].chord][(n / 12) & 3];
        int i;
        for (i = 0; i < 4; i++) v->ch[i] = (int8_t)c[i];
        v->chn = 4;
    }
}
static void pcm_tables(sv_t *v, uint32_t wave, float note) { pcm_build(v, wave, 440.0f * fm_exp2f((note - 69.0f + (float)v->ch[v->chn - 1]) * (1.0f / 12.0f))); }
static int pcm_tie(sv_t *v, uint32_t wave, float note)   /* what goes on as long as it is held goes on into the next note, with no new stroke of the bow */
{
    if (wave >= 72u || !PCM[wave].sus) return 0;
    pcm_chord(v, wave, (int)(note + 0.5f));
    if (!v->tone) pcm_tables(v, wave, note);
    return 1;
}
static void pcm_start(sv_t *v, uint32_t wave, float note)
{
    int n = (int)(note + 0.5f);
    v->pt = 0.0f; v->pw = 1.0f; v->pcm_n = wave;
    v->chn = 1; v->ch[0] = 0; v->dr_v.on = 0; v->tone = 0;
    if (wave >= 72u) {                   /* the drums across the keys, from C2 */
        static const uint8_t LO[5] = {0, 41, 94, 137, 207};
        int lo = LO[wave - 72u], c = LO[wave - 71u] - lo, k = n - 36;
        k = k < 0 ? 0 : k >= c ? c - 1 : k;
        drum_on(&v->dr_v, &DRUM[lo + k], 1.0f);
        return;
    }
    pcm_chord(v, wave, n);
    v->tone = (uint8_t)tone_of(wave);
    if (v->tone) {
        const tone_t *m = &TONE[v->tone - 1u];
        uint32_t c, j;
        for (c = 0; c < v->chn; c++) {
            tplay_t *q = &v->tn[c];
            q->d = SMP_DATA + m->at; q->i = 0; q->n = m->n; q->loop = m->loop; q->pred = 0; q->ix = m->ix; q->f = 0.0f;
            q->h[0] = 0.0f; for (j = 1; j < 4u; j++) q->h[j] = FAR(tone_next)(q);
        }
        return;
    }
    pcm_tables(v, wave, note);
}
HOT static void pcm_run(sv_t *v, float *x, float d)
{
    uint32_t i, c;
    for (i = 0; i < N2; i++) x[i] = 0.0f;
    if (v->pcm_n >= 72u) {
        float t[CT];
        for (i = 0; i < CT; i++) t[i] = 0.0f;
        drum_run(&v->dr_v, t, (int)CT);
        for (i = 0; i < CT; i++) { x[2u * i] = 0.5f * (v->hist + t[i]); x[2u * i + 1u] = t[i]; v->hist = t[i]; }
        return;
    }
    if (v->tone) { tone_run(v, x, d); return; }
    {
        const pcm_t *s = &PCM[v->pcm_n];
        static const float T[4] = {0.0f, 0.05f, 0.25f, 1.1f};
        float t = v->pt * (0.25f + (float)s->speed * (1.0f / 48.0f)), f, a, g = v->chn > 1u ? 0.42f : 1.0f;
        int k = t < T[1] ? 0 : t < T[2] ? 1 : 2;
        const float *A = v->tab[k], *B = v->tab[k + 1];
        f = t >= T[3] ? 1.0f : (t - T[k]) / (T[k + 1] - T[k]);
        a = s->sus ? 1.0f : fm_exp2f(-v->pt * (float)s->decay * 0.25f);            /* a struck one dies away */
        if (s->attack) { float u = v->pt * 400.0f / (float)s->attack; a *= u > 1.0f ? 1.0f : 0.05f + 0.95f * u; }
        if (s->vib) d *= 1.0f + 0.0004f * (float)s->vib * sin_any(v->pt * 5.3f) * (v->pt > 0.25f ? 1.0f : v->pt * 4.0f);
        for (c = 0; c < v->chn; c++) {
            float p = v->ph[c], dd = d * (v->ch[c] ? ratio((float)v->ch[c]) : 1.0f);
            if (dd > 0.45f) dd = 0.45f;
            for (i = 0; i < N2; i++) {
                float q = p * (float)PCMT, u, w;
                int j = (int)q;
                q -= (float)j;
                u = A[j] + q * (A[j + 1] - A[j]);
                w = B[j] + q * (B[j + 1] - B[j]);
                x[i] += (u + f * (w - u)) * g * a;
                p = wrap(p + dd);
            }
            v->ph[c] = p;
        }
        if (s->noise || s->breath) {
            float na = (float)s->noise * (1.0f / 160.0f), nb = (float)s->breath * (1.0f / 400.0f) * a;
            for (i = 0; i < N2; i++) {
                v->nz += (noise(&v->rnd) - v->nz) * 0.45f;
                x[i] += v->nz * (na * v->pw + nb);
                v->pw *= 0.9988f;
            }
        }
        v->pt += (float)N2 / FS2;
    }
}
AI void wshape(float *x, uint32_t type, float dep, float chr)
{
    uint32_t i;
    float a = dep * (1.0f / 127.0f);
    if (type == 0u) {                    /* the wave folded back on itself by a sine */
        float g = 0.25f * (1.0f + 5.0f * a * a), m = a > 0.15f ? 1.0f : a * 6.67f;
        for (i = 0; i < N2; i++) { float s = sin_any(x[i] * g + chr); x[i] += m * (s - x[i]); }
    } else {                             /* pushed against the ends, one side first */
        float g = 1.0f + 15.0f * a * a, b = 0.5f * a + chr, o = tsat(b), n = 1.0f / (1.0f + 0.5f * a);
        for (i = 0; i < N2; i++) x[i] = (tsat(x[i] * g + b) - o) * n;
    }
}
static const float DET[6] = {0.0f, -1.0f, 0.93f, -0.52f, 0.47f, -0.17f}, DET0[6] = {0.0f, 0.025f, -0.189f, -0.010f, 0.008f, -0.099f};      /* DET0: with DETUNE at 0, measured */

AI void osc_run(sv_t *v, float *x, uint32_t osc, uint32_t wave, float d, float hz, float ed1, float ed2)
{
    float y[N2], a = ed1 * (1.0f / 127.0f), e2 = ed2 - 64.0f, id = 1.0f / d;
    uint32_t i, k;
    switch (osc) {
    case OSC_WAVE: {                     /* two of a shape that bends */
        float p = v->ph[0], semis = osc_semis(e2), so = 1.0f - 0.5f * a, sb = a * fm_sqrtf(a), pmx = a * a * PMI, pmp = 1.0f + PMP(a);
        int two = fm_fabsf(e2) >= 2.0f;
        for (k = 0; k < (two ? 2u : 1u); k++) {
            float dd = k ? d * ratio(semis) : d, i2;
            float w = 0.5f * (1.0f - a), g = 1.0f + 2.0f * a, m = two ? 0.62f : 1.0f;
            if (dd > 0.45f) dd = 0.45f;
            i2 = 1.0f / dd;
            p = v->ph[k];
            if (!k) for (i = 0; i < N2; i++) x[i] = 0.0f;
            if (w < 0.001f) w = 0.0f;
            switch (wave & 3u) {
            case 0: m *= 0.75f; for (i = 0; i < N2; i++) { x[i] -= m * (saw(p, dd, i2) - sb * saw(wrap(p + so), dd, i2)); p = wrap(p + dd); } break;       /* less itself, later and later: a square at the end */
            case 1: m *= 0.62f; for (i = 0; i < N2; i++) { x[i] += w > 0.0f ? m * (squ(p, w, dd, i2) + 1.0f - 2.0f * w) : 0.0f; p = wrap(p + dd); } break;
            case 2: for (i = 0; i < N2; i++) { float t = trip(p) * g; if (t > 1.0f) t = 2.0f - t; else if (t < -1.0f) t = -2.0f - t; x[i] += m * t; p = wrap(p + dd); } break;
            default: for (i = 0; i < N2; i++) { x[i] += m * sin_any(p + pmx * sin_any(p + pmp)); p = wrap(p + dd); } break;       /* its own phase moved by a sine */
            }
            v->ph[k] = p;
        }
        (void)id;
        break;
    }
    case OSC_DUAL: {
        uint32_t w1 = (wave / 5u) & 3u, w2 = wave % 5u;
        gen(w1, &v->ph[0], d, x, N2, &v->rnd);
        gen(w2, &v->ph[1], d * ratio(osc_semis(e2)), y, N2, &v->rnd);
        for (i = 0; i < N2; i++) x[i] = 0.85f * (x[i] * (1.0f - a) + y[i] * a * (w2 == 4u ? 0.9f : 1.0f));         /* the two as high as each other */
        break;
    }
    case OSC_CHORD: {
        const uint8_t *c = CHORD[(uint32_t)ed1 >> 3 & 15u];
        int vo = (int)fm_floorf((ed2) * (7.0f / 128.0f)) - 3, j;
        for (i = 0; i < N2; i++) x[i] = 0.0f;
        for (j = 0; j < 4; j++) {
            int s = c[j];
            if (vo > 0 && j < vo) s += 12;
            if (vo < 0 && j >= 4 + vo) s -= 12;
            gen(wave & 3u, &v->ph[j], d * ratio((float)s), y, N2, &v->rnd);
            for (i = 0; i < N2; i++) x[i] += y[i];
        }
        for (i = 0; i < N2; i++) x[i] *= 0.36f * LV[wave & 3u];
        break;
    }
    case OSC_UNI: {
        uint32_t w = wave & 3u, n = 3u + (wave >> 2 & 3u);
        float det = a * a * 0.55f, g = LV[w] * (n == 3u ? 0.5f : n == 4u ? 0.44f : n == 5u ? 0.39f : 0.36f);
        for (i = 0; i < N2; i++) x[i] = 0.0f;
        for (k = 0; k < n; k++) {
            gen(w, &v->ph[k], d * ratio(k ? DET0[k] + DET[k] * det : osc_semis(e2)), y, N2, &v->rnd);
            for (i = 0; i < N2; i++) x[i] += y[i];
        }
        for (i = 0; i < N2; i++) x[i] *= g;
        break;
    }
    case OSC_RING: {
        uint32_t w1 = (wave / 5u) & 3u, w2 = wave % 5u;
        gen(w1, &v->ph[0], d, x, N2, &v->rnd);
        gen(w2, &v->ph[1], d * ratio(osc_semis(e2)), y, N2, &v->rnd);
        for (i = 0; i < N2; i++) x[i] = LV[w1] * x[i] * (1.0f - a + a * 1.25f * y[i]);
        break;
    }
    case OSC_SYNC: {                     /* the slave started again by the master, the step it makes smoothed */
        float pm = v->ph[0], ps = v->ph[1], ds = d * smooth_oct(ed2), i2, w = 0.5f * (1.0f - a), g = 1.0f + 2.0f * a, h = v->hist, m = LV[wave & 3u], so = 1.0f - 0.5f * a, sb = a * fm_sqrtf(a), pmx = a * a * PMI, pmp = 1.0f + PMP(a);
        if (ds > 0.45f) ds = 0.45f;
        i2 = 1.0f / ds;
        for (i = 0; i < N2; i++) {
            float o, p2 = ps + ds, re = -1.0f, q = pm + d;
            if (q >= 1.0f) { q -= 1.0f; re = q * id; if (re > 1.0f) re = 1.0f; }
#define SHP(p) (wave == 0u ? 2.0f * (p) - 1.0f - sb * (2.0f * wrap((p) + so) - 1.0f) : wave == 1u ? ((p) < w ? 1.0f : -1.0f) + 1.0f - 2.0f * w : \
                wave == 2u ? fold1(trip(p) * g) : sin_any((p) + pmx * sin_any((p) + pmp)))
#define fold1(t) ((t) > 1.0f ? 2.0f - (t) : (t) < -1.0f ? -2.0f - (t) : (t))
            if (re >= 0.0f) {            /* re: how long ago, in samples */
                float was = wrap(ps + (1.0f - re) * ds), t0 = trip(was) * g, st, now = re * ds;
                float before = wave == 2u ? fold1(t0) : SHP(was), after = wave == 2u ? 0.0f : SHP(0.0f);
                (void)t0;
                st = after - before;
                o = wave == 2u ? fold1(trip(now) * g) : SHP(now);
                o -= st * 0.5f * (1.0f - re) * (1.0f - re);
                h += st * 0.5f * re * re;
                ps = now;
            } else {
                ps = wrap(p2);
                o = wave == 2u ? fold1(trip(ps) * g) : SHP(ps);
                if (wave == 0u) o += -blep(ps, ds, i2) + sb * blep(wrap(ps + so), ds, i2);
                else if (wave == 1u) { float r = ps - w; if (r < 0.0f) r += 1.0f; o += blep(ps, ds, i2) - blep(r, ds, i2); }
            }
            x[i] = h * m;
            h = o;
            pm = q;
        }
        v->ph[0] = pm; v->ph[1] = ps; v->hist = h;
        break;
    }
    case OSC_CROSS: {
        uint32_t w1 = (wave / 5u) & 3u, w2 = wave % 5u;
        float p = v->ph[0], g = a * a * 10.0f, m = LV[w1];
        gen(w2, &v->ph[1], d * ratio(osc_semis(e2)), y, N2, &v->rnd);
        for (i = 0; i < N2; i++) {
            float dd = d * (1.0f + g * y[i]), t;
            int back = dd < 0.0f;
            t = back ? -dd : dd;
            if (t > 0.4f) t = 0.4f;
            if (t < 1e-5f) t = 1e-5f;
            x[i] = m * (w1 == 0u ? saw(p, t, 1.0f / t) : w1 == 1u ? squ(p, 0.5f, t, 1.0f / t) : w1 == 2u ? trip(p) : sinp(p));
            p = back ? p - t : p + t;
            if (p >= 1.0f) p -= 1.0f; else if (p < 0.0f) p += 1.0f;
        }
        v->ph[0] = p;
        break;
    }
    case OSC_VPM: {
        float p = v->ph[0], pm = v->ph[1], dm = d * harm(ed2), g = a * a * 1.3f, was = v->prevm, m = LV[wave & 3u];
        if (dm > 0.45f) dm = 0.45f;
        for (i = 0; i < N2; i++) {
            float md = g * sinp(pm), q = p + md, t = d + md - was;
            was = md;
            q -= fm_floorf(q);
            if (q >= 1.0f) q = 0.0f;
            t = fm_fabsf(t);
            if (t > 0.4f) t = 0.4f;
            if (t < 1e-4f) t = 1e-4f;
            x[i] = m * ((wave & 3u) == 0u ? saw(q, t, 1.0f / t) : (wave & 3u) == 1u ? squ(q, 0.5f, t, 1.0f / t) : (wave & 3u) == 2u ? trip(q) : sinp(q));
            p = wrap(p + d); pm = wrap(pm + dm);
        }
        v->ph[0] = p; v->ph[1] = pm; v->prevm = was;
        break;
    }
    case OSC_WS: {                       /* two mixed, then through a sine, further and further: saws (type 1), or sines pressed first (type 2) */
        float u = ed1 * 0.01f, p = v->ph[0], r = v->ph[1], dr = d * ratio(osc_semis(e2)), ir;
        int two = fm_fabsf(e2) >= 2.0f;
        if (dr > 0.45f) dr = 0.45f;
        ir = 1.0f / dr;
        if (!(wave & 1u)) {
            float G1 = (1.942f + u * (11.127f + u * 10.0f)) * (1.0f / 6.2831853f), B1 = (4.086f * u - 2.317f) * (1.0f / 6.2831853f);
#define W1(z) sin_any(G1 * (z) + B1)
            for (i = 0; i < N2; i++) {
                float s1 = 1.0f - 2.0f * p, s2 = two ? 1.0f - 2.0f * r : 0.0f, z = two ? 0.55f * (s1 + s2) : s1;
                x[i] = W1(z);
                if (p < d || p > 1.0f - d) { float h = two ? 0.55f : 1.0f, q = two ? 0.55f * s2 : 0.0f; x[i] += 0.5f * (W1(q + h) - W1(q - h)) * blep(p, d, id); }      /* its step, smoothed */
                if (two && (r < dr || r > 1.0f - dr)) { float q = 0.55f * s1; x[i] += 0.5f * (W1(q + 0.55f) - W1(q - 0.55f)) * blep(r, dr, ir); }
                p = wrap(p + d); r = wrap(r + dr);
            }
        } else {
            float G2 = (2.228f + u * (7.889f + u * 1.731f)) * (1.0f / 6.2831853f) * 1.371f;            /* 1 / tanh .928 */
            for (i = 0; i < N2; i++) { float z = two ? 0.55f * (sinp(p) + sinp(r)) : sinp(p); x[i] = sin_any(G2 * tsat(0.928f * z)); p = wrap(p + d); r = wrap(r + dr); }
        }
        v->ph[0] = p; v->ph[1] = r;
        break;
    }
    case OSC_ADD: {
        float m = LV[wave & 3u] * 0.45f, z[N2];
        gen(wave & 3u, &v->ph[0], d, x, N2, &v->rnd);
        gen(wave & 3u, &v->ph[1], d * harm(ed1), y, N2, &v->rnd);
        gen(wave & 3u, &v->ph[2], d * harm(ed2), z, N2, &v->rnd);
        for (i = 0; i < N2; i++) x[i] = (x[i] + y[i] + z[i]) * m;
        break;
    }
    case OSC_COMB:
        gen(wave % 5u, &v->ph[0], d, x, N2, &v->rnd);
        for (i = 0; i < N2; i++) x[i] *= LV[wave % 5u] * 0.8f;
        comb_run(v, x, hz, ed1, ed2);
        break;
    case OSC_FORM: {                     /* bursts at the note's rate, each two formants under a window; where they lie, measured at EDIT 1 0, 40, 80, 120 */
        static const float F1[5] = {9.656f, 9.464f, 8.124f, 7.40f, 7.30f}, F2[5] = {10.129f, 10.095f, 10.751f, 11.648f, 11.75f}, L2[5] = {0.23f, 0.42f, 1.06f, 0.52f, 0.5f}, N1[5] = {0.0f, 0.6f, 1.0f, 0.1f, 0.0f};      /* octaves over 1 Hz; the second's level; how narrow the window is */
        float nw, f1, f2, l2, p = v->ph[0], sh = e2 * (1.5f / 63.0f), z = ed1 * (1.0f / 40.0f), lim = 0.45f / d;
        int j = z >= 3.0f ? 3 : (int)z;
        z = j == 3 ? (ed1 - 120.0f) * (1.0f / 7.0f) : z - (float)j;
        f1 = fm_exp2f(F1[j] + z * (F1[j + 1] - F1[j]) + sh) / (d * FS2); f2 = fm_exp2f(F2[j] + z * (F2[j + 1] - F2[j]) + sh) / (d * FS2); l2 = L2[j] + z * (L2[j + 1] - L2[j]); nw = N1[j] + z * (N1[j + 1] - N1[j]);
        if (f2 > lim) f2 = lim;
        if (f1 > lim) f1 = lim;
        for (i = 0; i < N2; i++) {
            float e = p < 0.06f ? 0.5f - 0.5f * sin_any(0.25f + p * 8.3333f) : 0.5f + 0.5f * sin_any(0.25f + (p - 0.06f) * 0.5319f);
            e *= 1.0f - nw + nw * e;
            x[i] = 1.1f * e * (sin_any(p * f1 + 0.1f) + l2 * sin_any(p * f2 + 0.1f));
            p = wrap(p + d);
        }
        v->ph[0] = p;
        break;
    }
    case OSC_NOISE: {                    /* noise at a rate, a low-pass and a high-pass that ring at the note */
        float r = fm_exp2f(-6.5f * a), p = v->ph[0], g = fm_tanf(FM_PI * (d > 0.42f ? 0.42f : d)), kk = 0.045f, D = 1.0f / (1.0f + g * (g + kk));
        float ml = (63.0f - e2) * (1.0f / 126.0f), mh = 1.0f - ml;
        if (ml < 0.0f) ml = 0.0f;
        for (i = 0; i < N2; i++) {
            float hp, bp, lp;
            p += r;
            if (p >= 1.0f) { p -= 1.0f; v->nz = noise(&v->rnd); }
            hp = (v->nz - (kk + g) * v->b1 - v->b2) * D; bp = g * hp + v->b1; lp = g * bp + v->b2;
            v->b1 = g * hp + bp; v->b2 = g * bp + lp;
            x[i] = 0.9f * tsat((lp * ml * 1.5f + hp * mh) * 0.8f);
        }
        v->ph[0] = p;
        break;
    }
    case OSC_PCMC: pcm_run(v, x, d); comb_run(v, x, hz, ed1, ed2); break;
    case OSC_PCMW: pcm_run(v, x, d); if (ed1 > 0.5f) wshape(x, 1, ed1, (ed2 - 0.0f) * (1.2f / 127.0f)); break;
    default:                             /* audio in, through the comb */
        for (i = 0; i < CT; i++) { float t = eng_ain ? eng_ain[i] : 0.0f; x[2u * i] = 0.5f * (v->hist + t); x[2u * i + 1u] = t; v->hist = t; }
        comb_run(v, x, hz, ed1, ed2);
        break;
    }
}
uint32_t osc_waves(uint32_t o)
{
    static const uint8_t N[NOSC] = {4, 20, 4, 16, 20, 4, 20, 4, 2, 4, 5, 1, 1, 76, 76, 1};
    return N[o < NOSC ? o : 0];
}

/* -------------------------------------------------------------------- voice --- */
void sv_start(sv_t *v, uint32_t osc, uint32_t wave, float note, float vel, int legato, int tied)       /* tied: the note before is still held */
{
    uint32_t i;
    (void)vel;
    if (legato) return;
    if (!v->on || v->amp < 0.001f || osc != v->osc) {
        for (i = 0; i < 6u; i++) v->ph[i] = i ? (float)((i * 97u) % 256u) * (1.0f / 256.0f) : 0.0f;
        if (osc <= OSC_DUAL || osc == OSC_RING || osc == OSC_CROSS || osc == OSC_ADD || osc == OSC_WS || osc == OSC_VPM) {
            uint32_t a1 = wave / 5u, b1 = wave % 5u;
            v->ph[1] = v->ph[2] = 0.0f;
            if (osc == OSC_DUAL && a1 == b1) v->ph[1] = 1.0f / 3.0f;          /* two alike stand apart, or they were one */
        }
        v->hist = v->prevm = 0.0f;
        v->first = 1;
    }
    if (!v->rnd) v->rnd = 0x2545F491u;
    if (osc == OSC_PCMC || osc == OSC_PCMW) { wave = wave < 76u ? wave : 0u; if (!(tied && v->on && v->osc == osc && v->wave == wave && pcm_tie(v, wave, note))) pcm_start(v, wave, note); }
    v->osc = (uint8_t)osc; v->wave = (uint8_t)wave;
    v->on = 1;
}
void sv_prep(sv_t *v, uint32_t osc, uint32_t wave, float semis)       /* before each tick of a voice: what sv_run, in RAM, may not call */
{
    if (wave >= osc_waves(osc)) wave = 0;
    if (osc != v->osc || wave != v->wave) {                /* the type or the wave turned while a note sounds */
        if (osc >= OSC_PCMC && osc <= OSC_PCMW) pcm_start(v, wave, semis);
        v->osc = (uint8_t)osc; v->wave = (uint8_t)wave;
        v->hist = 0.0f;
    }
    if (v->bleft && osc >= OSC_PCMC && osc <= OSC_PCMW && v->pcm_n < 72u && !v->tone) { v->bleft--; if (v->bleft == 6u) pcm_stage(v, 2); if (v->bleft == 0u) pcm_stage(v, 3); }
}
HOT void sv_run(sv_t *v, float *out, float semis, float ed1, float ed2, float cut, float res, float drv, uint32_t ft, int lpf12)
{
    float x[N2], hz = 440.0f * fm_exp2f((semis - 69.0f) * (1.0f / 12.0f)), d, fc, g, k, dg, dk, G, K, dr, ddr, id;
    uint32_t i;
    if (hz > 14000.0f) hz = 14000.0f;
    if (hz < 4.0f) hz = 4.0f;
    d = hz / FS2;
    osc_run(v, x, v->osc, v->wave, d, hz, ed1, ed2);

    /* the filter: 24 Hz .. 30 kHz, wide open at the top; two poles as in the original, four on request */
    fc = 24.0f * fm_exp2f(cut * (10.29f / 127.0f));
    if (fc > 30000.0f) fc = 30000.0f;
    g = fm_tanf(FM_PI * fc / FS2);
    res *= 1.0f / 127.0f;
    k = ft == FT_LPF && !lpf12 ? 4.35f * res * (1.45f - 0.45f * res) : 1.7f * fm_exp2f(-(3.5f + 4.5f * res) * res) - 0.0045f;
    drv *= 1.0f / 127.0f;
    dr = 1.0f + 14.0f * drv * drv + 2.0f * drv;
    if (v->first) { v->g = g; v->k = k; v->dr = dr; v->first = 0; }
    dg = (g - v->g) * (1.0f / (float)N2); dk = (k - v->k) * (1.0f / (float)N2); ddr = (dr - v->dr) * (1.0f / (float)N2);
    G = v->g; K = v->k; dr = v->dr;
    id = 1.0f / (0.55f + 0.45f * dr);
    id = id > 1.0f ? 1.0f : id * (1.0f + 2.6f * drv);      /* what drive adds is overtones first, then level */
    if (ft == FT_LPF && !lpf12) {
        float s1 = v->s1, s2 = v->s2, s3 = v->s3, s4 = v->s4;
        for (i = 0; i < N2; i++) {
            float a, G4, S, u, y, w;
            G += dg; K += dk; dr += ddr;
            w = 1.0f / (1.0f + G);
            a = G * w;
            G4 = a * a;
            S = w * (s4 + a * (s3 + a * (s2 + a * s1)));
            u = (x[i] * dr * (1.0f + 0.35f * K) - K * S) / (1.0f + K * G4 * G4);
            u = 1.25f * tsat(u * 0.8f);
            y = (u - s1) * a; u = y + s1; s1 = u + y;
            y = (u - s2) * a; u = y + s2; s2 = u + y;
            y = (u - s3) * a; u = y + s3; s3 = u + y;
            y = (u - s4) * a; u = y + s4; s4 = u + y;
            x[i] = u * id;
        }
        v->s1 = s1; v->s2 = s2; v->s3 = s3; v->s4 = s4;
    } else {
        float s1 = v->s1, s2 = v->s2;
        for (i = 0; i < N2; i++) {       /* the louder it rings the more it is held back: the peak bends over instead of breaking off, and what that adds is filtered once more */
            float hp, bp, lp, in, D, kk;
            G += dg; K += dk; dr += ddr;
            in = x[i] * dr;
            if (dr > 1.02f) in = 2.2f * tsat(in * (1.0f / 2.2f));
            kk = K + 0.09f * s1 * s1;
            if (kk > 2.5f) kk = 2.5f;
            D = 1.0f / (1.0f + G * (G + kk));
            hp = (in - (kk + G) * s1 - s2) * D; bp = G * hp + s1; lp = G * bp + s2;
            s1 = G * hp + bp; s2 = G * bp + lp;
            x[i] = id * (ft == FT_LPF ? lp : ft == FT_HPF ? hp : ft == FT_BPF ? bp * (K < 0.6f ? 0.6f : K) : in * 0.7f + bp * 0.9f);
        }
        v->s1 = s1; v->s2 = s2; v->s3 = v->s4 = 0.0f;
    }
    v->g = g; v->k = k; v->dr = dr;
    { float t[HB_DN + N2]; hb_down(v->hz, x, CT, out, t); }      /* down to 44.1 kHz */
}
const char *pcm_name(uint32_t w);
const char *pcm_name(uint32_t w) { return PCM_NAME[w < 76u ? w : 0u]; }
