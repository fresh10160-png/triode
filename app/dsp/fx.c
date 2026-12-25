/* SPDX-License-Identifier: MPL-2.0 */
#include "fx.h"
#include "hot.h"
#include "hb.h"
#define AI static inline __attribute__((always_inline))
#define Q 8192.0f                        /* full scale in the 16-bit delays: 12 dB of room */
typedef struct { int16_t *m; uint32_t n, w; } line_t;            /* a delay line of any length */
typedef struct {
    uint32_t type, want;
    int16_t *mem; uint32_t len;
    float a, b, bpm, step;
    float e1, e2;
    line_t ln[2];
    float d0, d1, xf, lp[4], hp[4];      /* delays: the two taps and the fade between them */
    float lfo, z[16], g[4], env, ph, hold[2];
    float p1, p2, p3, p4;                /* gliding coefficients */
    uint32_t pos, glen, gint, gt;        /* grain shifter */
    line_t rv[12]; float rd[8], rdc;
    float hu[2][HB_UP], hd[2][HB_DN];    /* the curves' way up in rate and down again: two channels, or two octaves */
    uint8_t fresh, armed;
    uint32_t clr;                        /* how much of the memory is wiped */
    uint32_t quiet;                      /* samples since anything went in or came out */
} fx_t;
static fx_t F[3];
float *fx_work;                          /* room to work in, 1024 floats: the effects run one after another, on one core */
#define w1_ (fx_work)
#define w2_ (fx_work + 256)
#define wh (fx_work + 512)
static int16_t *mem_at; static uint32_t mem_n;

AI float clampf(float x, float a, float b) { return x < a ? a : x > b ? b : x; }
AI float tsat(float x) { float y; if (x > 3.0f) return 1.0f; if (x < -3.0f) return -1.0f; y = x * x; return x * (27.0f + y) / (27.0f + 9.0f * y); }
AI int16_t s16(float x) { x *= Q; x = x > 32767.0f ? 32767.0f : x < -32767.0f ? -32767.0f : x; return (int16_t)(x + (x < 0.0f ? -0.5f : 0.5f)); }
AI void put(line_t *l, float x) { l->m[l->w] = s16(x); if (++l->w >= l->n) l->w = 0; }
AI float tap(const line_t *l, uint32_t d) { uint32_t k = l->w >= d ? l->w - d : l->w + l->n - d; return (float)l->m[k] * (1.0f / Q); }   /* d 1..n */
AI float tapf(const line_t *l, float d)
{
    uint32_t i = (uint32_t)d, k; float f = d - (float)i, a, b;
    k = l->w >= i ? l->w - i : l->w + l->n - i;
    a = (float)l->m[k];
    k = k ? k - 1u : l->n - 1u;
    b = (float)l->m[k];
    return (a + f * (b - a)) * (1.0f / Q);
}
AI float sinc_(float p) { float x = p < 0.25f ? 4.0f * p : p < 0.75f ? 2.0f - 4.0f * p : 4.0f * p - 4.0f, y = x * x; return x * (1.5707949f + y * (-0.64592099f + y * (0.07948766f + y * -0.00436248f))); }
AI float tri_(float p) { return p < 0.5f ? 4.0f * p - 1.0f : 3.0f - 4.0f * p; }
#define FROM(n, l, r) uint32_t i; for (i = 0; i < n; i++)

/* 1/64 .. 1/1 of a bar, triplets and dots between: quarters */
static const float DLYQ[] = {0.0625f, 0.083333f, 0.125f, 0.166667f, 0.1875f, 0.25f, 0.333333f, 0.375f, 0.5f, 0.666667f, 0.75f, 1.0f, 1.333333f, 1.5f, 2.0f, 2.666667f, 3.0f, 4.0f};
const char *const DLY_NAME[] = {"1/64", "1/48", "1/32", "1/24", "3/64", "1/16", "1/12", "3/32", "1/8", "1/6", "3/16", "1/4", "1/3", "3/8", "1/2", "2/3", "3/4", "1/1"};
uint32_t dly_index(float e) { uint32_t k = (uint32_t)(e * (18.0f / 128.0f)); return k > 17u ? 17u : k; }

void fx_mem(int16_t *m, uint32_t n) { mem_at = m; mem_n = n; }
static uint32_t need(uint32_t t)
{
    switch (t) {
    case FX_REV: return 33600u;
    case FX_SDLY: return 2u * 8900u;
    case FX_CHO: return 2u * 800u;
    case FX_PITCH: return 4096u;
    default: return 0;
    }
}
static int flexes(uint32_t t) { return t == FX_BPMD || t == FX_MDLY || t == FX_GRAIN; }
static void fx_clear(fx_t *f)
{
    uint32_t i;
    f->clr = 0;                          /* the memory is wiped a piece a block, the sound passes as it is until then */
    for (i = 0; i < 4u; i++) f->lp[i] = f->hp[i] = f->g[i] = 0.0f;
    for (i = 0; i < 16u; i++) f->z[i] = 0.0f;
    for (i = 0; i < 8u; i++) f->rd[i] = 0.0f;
    f->env = f->ph = f->lfo = f->rdc = 0.0f; f->hold[0] = f->hold[1] = 0.0f;
    f->pos = f->gt = 0; f->armed = 0; f->quiet = 0;
    f->fresh = 1;
}
static void lines(fx_t *f)
{
    static const uint16_t RL[12] = {210, 158, 561, 410, 996, 6601, 2667, 5513, 1343, 6249, 3936, 4688};     /* a plate: Dattorro's lengths at 44.1 kHz */
    uint32_t i, at = 0;
    if (f->type == FX_REV) {
        for (i = 0; i < 12u; i++) { f->rv[i].m = f->mem + at; f->rv[i].n = RL[i]; f->rv[i].w = 0; at += RL[i]; }
        return;
    }
    if (f->type == FX_BPMD || f->type == FX_SDLY || f->type == FX_CHO) {
        f->ln[0].n = f->ln[1].n = f->len / 2u; f->ln[0].m = f->mem; f->ln[1].m = f->mem + f->len / 2u;
    } else { f->ln[0].n = f->len; f->ln[0].m = f->mem; }
    f->ln[0].w = f->ln[1].w = 0;
}
static void share(void)                  /* the memory, dealt again: the effects with delays start empty */
{
    uint32_t k, fixed = 0, flex = 0, at = 0;
    for (k = 0; k < 3u; k++) { fixed += need(F[k].type); flex += (uint32_t)flexes(F[k].type); }
    for (k = 0; k < 3u; k++) {
        uint32_t n = flexes(F[k].type) ? ((mem_n - fixed) / flex) & ~1u : need(F[k].type);
        int same = F[k].mem == mem_at + at && F[k].len == n && !F[k].fresh;
        if (!same || F[k].want != F[k].type) { F[k].mem = mem_at + at; F[k].len = n; fx_clear(&F[k]); if (n) lines(&F[k]); }
        F[k].want = F[k].type;
        at += n;
    }
}
void fx_reset(void)
{
    uint32_t k;
    for (k = 0; k < 3u; k++) { F[k].fresh = 1; }
    share();
}
static float fit(float t, float max)     /* a time that does not fit is halved, as the original does */
{
    while (t > max) t *= 0.5f;
    while (t < 32.0f) t *= 2.0f;
    return t;
}
void fx_setup(uint32_t s, uint32_t type, float e1, float e2, float bpm, float step_len)
{
    fx_t *f = &F[s];
    if (type >= NFX) type = 0;
    if (type != f->type) { f->type = type; share(); }
    f->e1 = clampf(e1, 0.0f, 127.0f); f->e2 = clampf(e2, 0.0f, 127.0f);
    f->bpm = bpm; f->step = step_len;
}
static void glide_tap(fx_t *f, float t)  /* a new time fades in over the old one */
{
    if (f->fresh) { f->d0 = f->d1 = t; f->xf = 1.0f; }
    if (f->xf >= 1.0f && fm_fabsf(t - f->d1) > 0.5f) { f->d0 = f->d1; f->d1 = t; f->xf = 0.0f; }
}
/* ----------------------------------------------------------------- reverb --- */
AI float ap(line_t *l, float x, float g) { float d = tap(l, l->n), y = d - g * x; put(l, x + g * y); return y; }
static void reverb(fx_t *f, float *l, float *r, uint32_t n)          /* a plate: Dattorro's figure of eight */
{
    uint32_t i;
    float dec = 0.35f + 0.635f * fm_powf(f->e1 / 127.0f + 1e-6f, 0.6f), lev = f->e2 / 127.0f, damp = 0.72f - 0.2f * f->e1 / 127.0f;
    line_t *v = f->rv;
    lev = lev * lev * 1.1f;
    for (i = 0; i < n; i++) {
        float x = (l[i] + r[i]) * 0.38f, a, b, m, q;
        f->hp[0] += (x - f->hp[0]) * 0.012f; x -= f->hp[0];                          /* no boom: 85 Hz */
        f->lp[0] += (x - f->lp[0]) * 0.75f; x = f->lp[0];
        x = ap(&v[0], x, 0.75f); x = ap(&v[1], x, 0.75f); x = ap(&v[2], x, 0.625f); x = ap(&v[3], x, 0.625f);
        f->lfo += 1.0f / 44100.0f; if (f->lfo >= 1.0f) f->lfo -= 1.0f;
        q = tri_(f->lfo);
        a = x + dec * f->rd[1]; b = x + dec * f->rd[0];
        m = (float)v[4].n - 18.0f + 14.0f * q; m = tapf(&v[4], m); a += 0.7f * m; put(&v[4], a); a = m - 0.7f * a;
        m = tap(&v[5], v[5].n); put(&v[5], a); f->lp[1] += (m - f->lp[1]) * damp; a = f->lp[1] * dec;
        a = ap(&v[6], a, 0.5f);
        f->rd[0] = tap(&v[7], v[7].n); put(&v[7], a);
        m = (float)v[8].n - 18.0f - 14.0f * q; m = tapf(&v[8], m); b += 0.7f * m; put(&v[8], b); b = m - 0.7f * b;
        m = tap(&v[9], v[9].n); put(&v[9], b); f->lp[2] += (m - f->lp[2]) * damp; b = f->lp[2] * dec;
        b = ap(&v[10], b, 0.5f);
        f->rd[1] = tap(&v[11], v[11].n); put(&v[11], b);
        a = tap(&v[9], 394) + tap(&v[9], 4401) - tap(&v[10], 2831) + tap(&v[11], 2954) - tap(&v[5], 2945) - tap(&v[6], 277) - tap(&v[7], 1578);
        b = tap(&v[5], 522) + tap(&v[5], 5368) - tap(&v[6], 1817) + tap(&v[7], 3956) - tap(&v[9], 3124) - tap(&v[10], 496) - tap(&v[11], 179);
        l[i] += lev * a; r[i] += lev * b;
    }
}
/* ----------------------------------------------------------------- delays --- */
static void delay_x(fx_t *f, float *l, float *r, uint32_t n, float t, float depth, int slew)      /* crossed: left into right */
{
    uint32_t i;
    float wet = depth * (1.6f - 0.6f * depth), fb = depth * 0.93f, max = (float)f->ln[0].n - 4.0f;
    if (t > max) t = max;
    if (slew) { if (f->fresh) f->d1 = t; } else glide_tap(f, t);
    for (i = 0; i < n; i++) {
        float a, b;
        if (slew) { f->d1 += (t - f->d1) * 0.0006f; a = tapf(&f->ln[0], f->d1); b = tapf(&f->ln[1], f->d1); }
        else {
            a = tapf(&f->ln[0], f->d1); b = tapf(&f->ln[1], f->d1);
            if (f->xf < 1.0f) {
                float g = f->xf;
                a = a * g + tapf(&f->ln[0], f->d0) * (1.0f - g); b = b * g + tapf(&f->ln[1], f->d0) * (1.0f - g);
                f->xf += 0.002f;
            }
        }
        f->lp[0] += (a - f->lp[0]) * 0.8f; f->lp[1] += (b - f->lp[1]) * 0.8f;
        put(&f->ln[0], tsat((l[i] + f->lp[1] * fb) * 0.35f) * (1.0f / 0.35f));
        put(&f->ln[1], tsat((r[i] + f->lp[0] * fb) * 0.35f) * (1.0f / 0.35f));
        l[i] += b * wet; r[i] += a * wet;
    }
}
static void delay_mod(fx_t *f, float *l, float *r, uint32_t n)
{
    uint32_t i;
    float t = fit(DLYQ[dly_index(f->e1)] * 60.0f / f->bpm * SR, (float)f->ln[0].n - 200.0f), d = f->e2 / 127.0f, wet = d * (1.6f - 0.6f * d), fb = d * 0.93f;
    glide_tap(f, t);
    for (i = 0; i < n; i++) {
        float m = 70.0f * (1.0f + sinc_(f->lfo)) + 2.0f, a = tapf(&f->ln[0], f->d1 + m);
        f->lfo += 0.55f / SR; if (f->lfo >= 1.0f) f->lfo -= 1.0f;
        if (f->xf < 1.0f) { a = a * f->xf + tapf(&f->ln[0], f->d0 + m) * (1.0f - f->xf); f->xf += 0.002f; }
        f->lp[0] += (a - f->lp[0]) * 0.75f;
        put(&f->ln[0], tsat((0.5f * (l[i] + r[i]) + f->lp[0] * fb) * 0.35f) * (1.0f / 0.35f));
        l[i] += a * wet; r[i] += a * wet;
    }
}
/* ---------------------------------------------------------- grain shifter --- */
static float grain_steps(float v)        /* the manual's table */
{
    static const uint8_t AT[] = {2, 6, 10, 14, 22, 26, 34, 38, 42, 50, 54, 84};
    static const float ST[] = {128, 32, 16, 12, 8, 6, 4, 3, 8.0f / 3.0f, 2, 4.0f / 3.0f, 1};
    uint32_t i;
    for (i = 0; i < 12u; i++) if (v < (float)AT[i]) return ST[i];
    return 0.9f - (float)(((uint32_t)v - 84u) / 2u) * (0.8f / 21.0f);
}
static void grain(fx_t *f, float *l, float *r, uint32_t n)
{
    static const uint8_t LO[] = {0, 2, 6, 10, 14, 22, 26, 34, 38, 42, 50, 54, 84};
    uint32_t i, k = 0, lo, hi;
    float every = grain_steps(f->e1) * f->step, bal = f->e2 / 127.0f, in, len;
    while (k < 12u && f->e1 >= (float)LO[k + 1u > 12u ? 12u : k + 1u] && k + 1u <= 12u) k++;
    lo = LO[k]; hi = k < 12u ? LO[k + 1u] : 128u;
    in = (f->e1 - (float)lo) / (float)(hi - lo);                     /* within a region the piece gets shorter */
    len = f->step * (1.0f - 0.75f * in) * (k >= 11u ? 0.25f : 0.5f);
    if (len > every) len = every;
    if (len < 90.0f) len = 90.0f;
    if (len > (float)f->ln[0].n - 2.0f) len = (float)f->ln[0].n - 2.0f;
    f->gint = (uint32_t)every;
    if (f->gint < 100u) f->gint = 100u;
    for (i = 0; i < n; i++) {
        float x = 0.5f * (l[i] + r[i]), y, g, e;
        if (f->gt == 0u) { f->glen = (uint32_t)len; f->pos = 0; f->armed = 1; }
        if (++f->gt >= f->gint) f->gt = 0;
        if (f->armed == 1u) { f->ln[0].m[f->pos] = s16(x); y = x; if (++f->pos >= f->glen) { f->pos = 0; f->armed = 2; } }
        else if (f->armed == 2u) {       /* the piece again and again, a little duller each time */
            uint32_t p = f->pos, q = p + 1u >= f->glen ? 0 : p + 1u;
            float a = (float)f->ln[0].m[p], b = (float)f->ln[0].m[q];
            y = a * (1.0f / Q);
            f->ln[0].m[p] = (int16_t)(a + (b - a) * 0.06f);
            e = 48.0f < (float)f->glen * 0.25f ? 48.0f : (float)f->glen * 0.25f;
            g = (float)p < e ? (float)p / e : (float)(f->glen - p) < e ? (float)(f->glen - p) / e : 1.0f;
            y *= g;
            f->pos = q;
        } else y = 0.0f;
        l[i] += (y - l[i]) * bal; r[i] += (y - r[i]) * bal;
    }
}
/* ------------------------------------------------------------- modulation --- */
static float lfo_hz(float e) { return e < 0.5f ? 0.0f : 0.06f * fm_exp2f(e * (7.4f / 127.0f)); }
static void chorus(fx_t *f, float *l, float *r, uint32_t n)
{
    uint32_t i;
    float d = f->e2 / 127.0f, sp = lfo_hz(f->e1) / SR, c = 430.0f - 390.0f * d, w = (d < 0.5f ? 40.0f + 260.0f * d : 170.0f - 260.0f * (d - 0.5f)), fb = d < 0.45f ? 0.0f : (d - 0.45f) * 1.6f, mix = d < 0.1f ? d * 7.0f : 0.7f;
    if (w > c - 8.0f) w = c - 8.0f;
    if (f->fresh) { f->p1 = c; f->p2 = w; }
    for (i = 0; i < n; i++) {
        float a, b, q = f->lfo + 0.25f;
        if (q >= 1.0f) q -= 1.0f;
        f->p1 += (c - f->p1) * 0.001f; f->p2 += (w - f->p2) * 0.001f;
        a = tapf(&f->ln[0], f->p1 + f->p2 * sinc_(f->lfo)); b = tapf(&f->ln[1], f->p1 + f->p2 * sinc_(q));
        put(&f->ln[0], l[i] + tsat(a * fb)); put(&f->ln[1], r[i] + tsat(b * fb));
        l[i] = l[i] * (1.0f - 0.25f * mix) + a * mix; r[i] = r[i] * (1.0f - 0.25f * mix) + b * mix;
        f->lfo += sp; if (f->lfo >= 1.0f) f->lfo -= 1.0f;
    }
}
static void phaser(fx_t *f, float *l, float *r, uint32_t n)
{
    uint32_t i, k, c;
    float d = f->e2 / 127.0f, sp = lfo_hz(f->e1) / SR, fb = 0.85f * d;
    for (i = 0; i < n; i++) {
        if ((i & 15u) == 0u) {
            for (c = 0; c < 2u; c++) {
                float q = f->lfo + 0.12f * (float)c, w;
                if (q >= 1.0f) q -= 1.0f;
                w = fm_tanf(FM_PI / SR * 800.0f * fm_exp2f((0.6f + 1.9f * d) * tri_(q)));
                f->g[c] = (w - 1.0f) / (w + 1.0f);
            }
            f->lfo += sp * 16.0f; while (f->lfo >= 1.0f) f->lfo -= 1.0f;
        }
        for (c = 0; c < 2u; c++) {
            float *z = &f->z[8u * c], x = c ? r[i] : l[i], y = x + fb * tsat(z[7]), g = f->g[c];
            for (k = 0; k < 6u; k++) { float o = g * y + z[k]; z[k] = y - g * o; y = o; }
            z[7] = y;
            y = 0.6f * (x + y * (0.3f + 0.7f * d));
            if (c) r[i] = y; else l[i] = y;
        }
    }
}
static void ring(fx_t *f, float *l, float *r, uint32_t n)
{
    uint32_t i;
    float sp = 2.0f * fm_exp2f(f->e1 * (12.0f / 127.0f)) / SR, b = f->e2 / 127.0f;
    for (i = 0; i < n; i++) {
        float m = 1.0f - b + 1.3f * b * sinc_(f->ph);
        f->ph += sp; if (f->ph >= 1.0f) f->ph -= 1.0f;
        l[i] *= m; r[i] *= m;
    }
}
static void talk(fx_t *f, float *l, float *r, uint32_t n)
{
    static const float V[5][3] = {{760, 1180, 2550}, {480, 1850, 2550}, {290, 2250, 3000}, {460, 830, 2600}, {310, 750, 2400}};     /* a e i o u */
    float p = f->e1 * (4.0f / 127.0f), sh = fm_exp2f((f->e2 - 64.0f) * (1.3f / 63.0f)), t, g[3];
    uint32_t i, k, j = (uint32_t)p;
    if (j > 3u) j = 3u;
    t = p - (float)j;
    for (k = 0; k < 3u; k++) {
        float w = V[j][k] * fm_powf(V[j + 1u][k] / V[j][k], t) * sh;
        g[k] = fm_tanf(FM_PI * clampf(w, 60.0f, 15000.0f) / SR);
        if (f->fresh) f->g[k] = g[k];
    }
    for (i = 0; i < n; i++) {
        static const float A[3] = {1.5f, 1.25f, 0.8f}, K[3] = {0.16f, 0.1f, 0.09f};
        float x = 0.5f * (l[i] + r[i]), y = 0.0f;
        for (k = 0; k < 3u; k++) {
            float *z = &f->z[2u * k], G, hp, bp, lp;
            f->g[k] += (g[k] - f->g[k]) * 0.004f;
            G = f->g[k];
            hp = (x - (K[k] + G) * z[0] - z[1]) / (1.0f + G * (G + K[k])); bp = G * hp + z[0]; lp = G * bp + z[1];
            z[0] = G * hp + bp; z[1] = G * bp + lp;
            y += bp * K[k] * A[k] * 1.9f;
        }
        l[i] = r[i] = y;
    }
}
static void pitch(fx_t *f, float *l, float *r, uint32_t n)
{
    float win = 1900.0f, e = f->e1 - 64.0f, sp, b = f->e2 / 127.0f;
    uint32_t i;
    if (fm_fabsf(e) < 1.0f) e = 0.0f;
    sp = (1.0f - fm_exp2f(e * (2.0f / 63.0f))) / win;
    for (i = 0; i < n; i++) {
        float x = 0.5f * (l[i] + r[i]), q = f->ph + 0.5f, a, c, y;
        if (q >= 1.0f) q -= 1.0f;
        put(&f->ln[0], x);
        a = tapf(&f->ln[0], 4.0f + win * f->ph); c = tapf(&f->ln[0], 4.0f + win * q);
        { float g = 1.0f - fm_fabsf(2.0f * f->ph - 1.0f); g = g * g * (3.0f - 2.0f * g); y = a * g + c * (1.0f - g); }
        f->ph += sp; if (f->ph >= 1.0f) f->ph -= 1.0f; else if (f->ph < 0.0f) f->ph += 1.0f;
        l[i] += (y - l[i]) * b; r[i] += (y - r[i]) * b;
    }
}
/* --------------------------------------------------------------- dynamics --- */
static void comp(fx_t *f, float *l, float *r, uint32_t n)
{
    float s = f->e1 / 127.0f, thr = fm_exp2f(-1.0f - 5.0f * s), at = 1.0f - fm_exp2f(-1.0f / (SR * 0.0002f * fm_exp2f(f->e2 * (8.5f / 127.0f)))), re = 0.00022f, mk = fm_exp2f(3.3f * s);
    uint32_t i;
    for (i = 0; i < n; i++) {
        float a = fm_fabsf(l[i]), b = fm_fabsf(r[i]), g;
        if (b > a) a = b;
        f->env += (a - f->env) * (a > f->env ? at : re);
        g = f->env > thr ? fm_powf(thr / f->env, 0.8f) : 1.0f;
        g *= mk;
        l[i] *= g; r[i] *= g;
    }
    for (i = 0; i < 2u; i++) {
        float *b = i ? r : l, *t = w1_;
        uint32_t k;
        FAR(hb_up)(f->hu[i], b, n, t, wh);
        for (k = 0; k < 2u * n; k++) t[k] = 1.2f * tsat(t[k] * 0.8333f);
        FAR(hb_down)(f->hd[i], t, n, b, wh);
    }
}
static void dist(fx_t *f, float *l, float *r, uint32_t n)       /* the curve at four times the rate; 64 at a time */
{
    float d = f->e1 / 127.0f, g = 1.5f * fm_exp2f(7.5f * d), lev = f->e2 / 127.0f, *m = l, *t = w1_, *u = w2_;
    uint32_t i;
    lev = lev * lev * 1.1f;
    for (i = 0; i < n; i++) {
        float x = 0.5f * (l[i] + r[i]);
        f->hp[0] += (x - f->hp[0]) * 0.008f;
        m[i] = (x - f->hp[0]) * g;
    }
    FAR(hb_up)(f->hu[0], m, n, t, wh); FAR(hb_up)(f->hu[1], t, 2u * n, u, wh);
    for (i = 0; i < 4u * n; i++) u[i] = u[i] > 0.0f ? tsat(u[i]) : 0.82f * tsat(u[i] * 1.3f);
    FAR(hb_down)(f->hd[1], u, 2u * n, t, wh); FAR(hb_down)(f->hd[0], t, n, m, wh);
    for (i = 0; i < n; i++) {
        float y = m[i];
        f->hp[1] += (y - f->hp[1]) * 0.0015f; y -= f->hp[1];
        f->lp[0] += (y - f->lp[0]) * 0.55f;
        l[i] = r[i] = f->lp[0] * lev;
    }
}
static void deci(fx_t *f, float *l, float *r, uint32_t n)
{
    float st = fm_exp2f(-f->e1 * (6.2f / 127.0f)), q = fm_exp2f(15.0f - f->e2 * (13.5f / 127.0f)), iq = 1.0f / q;
    uint32_t i;
    for (i = 0; i < n; i++) {
        f->ph += st;
        if (f->ph >= 1.0f) {
            f->ph -= 1.0f;
            f->hold[0] = (float)(int32_t)(clampf(l[i], -2.0f, 2.0f) * q) * iq; f->hold[1] = (float)(int32_t)(clampf(r[i], -2.0f, 2.0f) * q) * iq;
        }
        l[i] = f->hold[0]; r[i] = f->hold[1];
    }
}
static void eq(fx_t *f, float *l, float *r, uint32_t n)
{
    float a = fm_exp2f((f->e1 - 64.0f) * (2.5f / 63.0f)) - 1.0f, b = fm_exp2f((f->e2 - 64.0f) * (2.5f / 63.0f)) - 1.0f;      /* +-15 dB */
    uint32_t i;
    if (f->fresh) { f->p1 = a; f->p2 = b; }
    for (i = 0; i < n; i++) {
        f->p1 += (a - f->p1) * 0.004f; f->p2 += (b - f->p2) * 0.004f;
        f->lp[0] += (l[i] - f->lp[0]) * 0.0113f; f->lp[1] += (r[i] - f->lp[1]) * 0.0113f;    /* 80 Hz */
        f->lp[2] += (l[i] - f->lp[2]) * 0.82f; f->lp[3] += (r[i] - f->lp[3]) * 0.82f;         /* 12 kHz */
        l[i] = tsat((l[i] + f->p1 * f->lp[0] + f->p2 * (l[i] - f->lp[2])) * 0.4f) * 2.5f;
        r[i] = tsat((r[i] + f->p1 * f->lp[1] + f->p2 * (r[i] - f->lp[3])) * 0.4f) * 2.5f;
    }
}
static void filt(fx_t *f, float *l, float *r, uint32_t n, int hp_)
{
    float g = fm_tanf(FM_PI * clampf(24.0f * fm_exp2f(f->e1 * (9.6f / 127.0f)), 20.0f, 18500.0f) / SR), k = 1.6f * fm_exp2f(-6.0f * f->e2 / 127.0f);
    uint32_t i, c;
    if (f->fresh) { f->p1 = g; f->p2 = k; }
    for (i = 0; i < n; i++) {
        float G, K, D;
        f->p1 += (g - f->p1) * 0.008f; f->p2 += (k - f->p2) * 0.008f;
        G = f->p1; K = f->p2;
        for (c = 0; c < 2u; c++) {
            float *z = &f->z[2u * c], x = c ? r[i] : l[i], kk = K + 0.08f * z[0] * z[0], hp, bp, lp;
            D = 1.0f / (1.0f + G * (G + kk));
            hp = (x - (kk + G) * z[0] - z[1]) * D; bp = G * hp + z[0]; lp = G * bp + z[1];
            z[0] = G * hp + bp; z[1] = G * bp + lp;
            x = hp_ ? hp : lp;
            if (c) r[i] = x; else l[i] = x;
        }
    }
}
void fx_run(uint32_t s, float *l, float *r, uint32_t n)
{
    fx_t *f = &F[s];
    uint32_t i;
    float a = 0.0f;
    if (f->clr < f->len) {
        uint32_t e = f->clr + 6000u;
        if (e > f->len) e = f->len;
        for (i = f->clr; i < e; i++) f->mem[i] = 0;
        f->clr = e;
        return;
    }
    for (i = 0; i < n; i++) a += fm_fabsf(l[i]) + fm_fabsf(r[i]);
    if (a > 1e-5f) f->quiet = 0;
    else if (f->quiet > (f->type >= FX_CHO ? 8820u : 5u * 44100u)) return;               /* nothing in, nothing left: it rests (a grain or a delay may wait up to that long) */
    switch (f->type) {
    case FX_REV: reverb(f, l, r, n); break;
    case FX_BPMD: delay_x(f, l, r, n, fit(DLYQ[dly_index(f->e1)] * 60.0f / f->bpm * SR, (float)f->ln[0].n - 8.0f), f->e2 / 127.0f, 0); break;
    case FX_SDLY: delay_x(f, l, r, n, SR * 0.0008f * fm_exp2f(f->e1 * (7.95f / 127.0f)), f->e2 / 127.0f, 1); break;
    case FX_MDLY: delay_mod(f, l, r, n); break;
    case FX_GRAIN: grain(f, l, r, n); break;
    case FX_CHO: chorus(f, l, r, n); break;
    case FX_PHA: phaser(f, l, r, n); break;
    case FX_RING: ring(f, l, r, n); break;
    case FX_TALK: talk(f, l, r, n); break;
    case FX_PITCH: pitch(f, l, r, n); break;
    case FX_COMP: comp(f, l, r, n); break;
    case FX_DIST: for (i = 0; i < n; i += 64u) dist(f, l + i, r + i, n - i < 64u ? n - i : 64u); break;
    case FX_DECI: deci(f, l, r, n); break;
    case FX_EQ: eq(f, l, r, n); break;
    case FX_LPF: filt(f, l, r, n, 0); break;
    default: filt(f, l, r, n, 1); break;
    }
    f->fresh = 0;
    a = 0.0f;
    for (i = 0; i < n; i++) a += fm_fabsf(l[i]) + fm_fabsf(r[i]);
    if (a > 1e-4f) f->quiet = 0; else f->quiet += n;
}
/* ----------------------------------------------------------------- triodes --- */
/* The curve measured from an EMX-1's own output: 47 drums recorded at 0, 50 and 100 % TUBE GAIN and laid over each other.
 * Points at an input of .025, .075 .. .925 of full scale. */
static const float T50[20] = {0, .0355f, .104f, .174f, .242f, .309f, .374f, .439f, .493f, .547f, .595f, .638f, .673f, .708f, .737f, .767f, .803f, .841f, .883f, .915f};
static const float T100[20] = {0, .0450f, .133f, .222f, .304f, .373f, .429f, .480f, .517f, .552f, .578f, .602f, .617f, .639f, .657f, .682f, .706f, .735f, .772f, .800f};
#define TN 160
static float tt[TN + 2], tt_g = -1.0f, tz[2];
static float tpt(const float *t, float x)      /* x in full scale */
{
    float p = x * 20.0f + 0.5f, f;
    int i = (int)p;
    if (x < 0.025f) return t[1] * x * 40.0f;
    if (i >= 19) return t[19] + (x - 0.925f) * 0.35f / (1.0f + (x - 0.925f) * 1.6f);     /* past what was recorded: flatter still */
    f = p - (float)i;
    return t[i] + f * (t[i + 1] - t[i]);
}
static void tube_table(float g)
{
    int i, k;
    for (i = 0; i <= TN + 1; i++) {
        float x = (float)i * (2.0f / (float)TN), a, y;
        a = x < 0.9f ? x : 0.9f + (x - 0.9f) / (1.0f + (x - 0.9f) * 1.8f);                  /* the clean path's own ends */
        y = g < 0.5f ? a + (tpt(T50, x) - a) * g * 2.0f : tpt(T50, x) + (tpt(T100, x) - tpt(T50, x)) * (g * 2.0f - 1.0f);
        tt[i] = y;
    }
    for (k = 0; k < 3; k++) for (i = 1; i <= TN; i++) tt[i] = 0.25f * (tt[i - 1] + tt[i + 1]) + 0.5f * tt[i];       /* no corners */
    tt_g = g;
}
AI float tube1(float x)
{
    float a = fm_fabsf(x) * ((float)TN * 0.5f), f, y;
    int i;
    if (a > (float)TN) a = (float)TN;
    i = (int)a; f = a - (float)i;
    y = tt[i] + f * (tt[i + 1] - tt[i]);
    return x < 0.0f ? -y * (1.0f + 0.03f * y) : y;
}
void tube_run(float *l, float *r, uint32_t n, float gain)
{
    static float hu[2][HB_UP], hd[2][HB_DN];
    uint32_t i, c;
    if (tt_g < 0.0f || fm_fabsf(gain - tt_g) > 0.004f) tube_table(tt_g < 0.0f ? gain : tt_g + clampf(gain - tt_g, -0.03f, 0.03f));
    for (c = 0; c < 2u; c++) {
        float *b = c ? r : l, dc = tz[c], *t = w1_;
        FAR(hb_up)(hu[c], b, n, t, wh);
        for (i = 0; i < 2u * n; i++) t[i] = tube1(t[i]);
        FAR(hb_down)(hd[c], t, n, b, wh);
        for (i = 0; i < n; i++) { dc += (b[i] - dc) * 0.0004f; b[i] -= dc; }
        tz[c] = dc;
    }
}
