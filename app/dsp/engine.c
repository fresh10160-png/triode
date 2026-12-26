/* SPDX-License-Identifier: MPL-2.0 */
/* The machine around the voices: fourteen parts, their modulation and envelopes, the mixer, the sequencer with its
 * swing, rolls, accents and motion, the arpeggiator. */
#define DRUM_FN
#include "engine.h"
#include "hot.h"
#include "synth.h"
#include "fx.h"
#include "drums.h"

pat_t eng_pat;
#define ROOM 0.85f                        /* what the mix has over it for its peaks, before the tube: that one is there for its colour, not to flatten the drums */
volatile uint8_t eng_tube = 24, eng_rec;
volatile uint16_t eng_mute, eng_solo;
int (*eng_next)(pat_t *);
int (*eng_cpu2_run)(void (*)(uint32_t), uint32_t);
int (*eng_cpu2_wait)(void);
void (*eng_cpu2_sync)(void);

#define NCT (BLK / CT)
enum { EV_NONE, EV_ON, EV_LEGATO, EV_OFF, EV_KILL };
typedef struct { uint8_t kind, note, roll; float vel; } ev_t;
typedef struct {
    float vel, eg, feg, ph, sh, m, gl, gr, gate, pitch, target, hold, drift, as;
    uint32_t rnd;
    uint8_t on, first, wave, idx, held; /* held: the note is down */
} part_t;
static part_t pt[NPT];
static sv_t sv[NSY];
static dvoice_t dv[NDR][2];
static ev_t ev[NCT][NPT];
static uint8_t lq[16][NQ], lfx[3][3];    /* what sounds: the pattern's values, or motion's */
static uint8_t trq[16][NQ];              /* trig hold: a motion's value when the note began (255: none) */
typedef struct { float b[4][2][BLK]; } bus_t;
static bus_t bus[2];
static float ain[BLK];
static float scope[256]; static uint32_t scope_w;

static struct {
    volatile uint8_t playing, start, stop;
    float ph, step_len, bpm, bend;
    int32_t step, cyc;                   /* the step now; how many times round */
    int32_t pstep[NPT]; int8_t psub[NPT];
    float gleft[NSY];                    /* what is left of the sequenced gate, steps */
    float rgate[NSY];                    /* and what a roll began with */
    uint8_t rnote[NPT]; float rvel[NPT];
    /* live */
    uint8_t live[NPT];                   /* a key or pad is down: its note (0 none) */
    float lvel[NPT], lroll[NPT];
    uint8_t held[8], hpart[8], nheld;    /* the keys that are down, and whose they are */
    /* recording */
    int32_t rstep[NSY]; float rlen[NSY];
    uint8_t mrec[NMOT]; int32_t mleft[NMOT]; uint8_t mval[NMOT];
    /* arpeggiator */
    uint8_t arp_part, arp_rib, arp_rev, arp_i; int8_t arp_sl; float arp_ph, arp_gate; uint8_t arp_note;
    /* outside clock */
    volatile uint8_t ext; uint32_t ck_frame, ck_n; float ck_per; volatile float ck_pos; float ck_now;
    uint32_t frame;
    volatile uint32_t level;
} g;
typedef struct { uint8_t kind, part, note, vel; } live_t;
static volatile live_t lvq[32]; static volatile uint32_t lvw, lvr;

/* ------------------------------------------------------------------ tables --- */
const char *const SCALE_NAME[31] = {"Chroma", "Ionian", "Dorian", "Phrygi", "Lydian", "MixLyd", "Aeolia", "Locria", "MBlues", "mBlues", "Dim",
    "ComDim", "MPenta", "mPenta", "Raga1", "Raga2", "Raga3", "Spansh", "Gypsy", "Arabia", "Egypt", "Hawaii", "Pelog", "Japan", "Ryukyu", "Whole",
    "M3rd", "m3rd", "4th", "5th", "Octave"};
static const uint16_t SCALE[31] = {0xFFF, 0xAB5, 0x6AD, 0x5AB, 0xAD5, 0x6B5, 0x5AD, 0x56B, 0x699, 0x4E9, 0xB6D, 0x6DB, 0x295, 0x4A9, 0x9B3, 0xAD3, 0x9CB,
    0x5BB, 0x9CD, 0x575, 0x4A5, 0x28D, 0x18B, 0x1A3, 0x8B1, 0x555, 0x111, 0x249, 0x421, 0x081, 0x001};     /* bit a semitone above the root */
/* the modulation in time with the tempo: beats a cycle, 8/1 .. 1/64 */
static const float SYNCQ[18] = {32, 16, 12, 8, 6, 4, 3, 2, 1.5f, 1.333333f, 1, 0.75f, 0.666667f, 0.5f, 0.333333f, 0.25f, 0.125f, 0.0625f};
const char *const SYNC_NAME[18] = {"8/1", "4/1", "3/1", "2/1", "3/2", "1/1", "3/4", "1/2", "3/8", "1/3", "1/4", "3/16", "1/6", "1/8", "1/12", "1/16", "1/32", "1/64"};
float eng_sync_beats(uint32_t v) { return SYNCQ[v * 18u / 128u > 17u ? 17u : v * 18u / 128u]; }

static float drum_semis(float v)         /* the manual's list: 6 a semitone, 39 an octave, 63 two */
{
    float e = v - 64.0f, a = fm_fabsf(e), s;
    s = a < 6.0f ? a * (1.0f / 6.0f) : a < 40.0f ? fm_floorf(a * (1.0f / 3.0f) - 1.0f + 0.01f) : 12.0f + fm_floorf((a - 39.0f) * 0.5f + 0.01f);
    return e < 0.0f ? -s : s;
}
int32_t eng_scale_note(const pat_t *p, int32_t sl)               /* the slider: +-63, steps of the scale about the centre */
{
    uint32_t m = SCALE[p->scale < 31u ? p->scale : 0u];
    int32_t n = p->centre, k = (sl >= 0 ? sl + 2 : sl - 2) / 5, dir = k < 0 ? -1 : 1, d = 0;
    if (k < 0) k = -k;
    while (k--) {
        do d += dir; while (!(m >> (uint32_t)((d % 12 + 12) % 12) & 1u));
        if (n + d < 1 || n + d > 126) { d -= dir; break; }
    }
    return n + d;
}
static int smooth_q(uint32_t q)          /* knobs move smoothly; switches only at a trigger */
{
    return q == Q_PITCH || q == Q_EGT || q == Q_PAN || q == Q_LEVEL || q == Q_MSPD || q == Q_MDEP || q == Q_ED1 || q == Q_ED2 || q == Q_CUT ||
           q == Q_EGI || q == Q_RES || q == Q_DRV || q == Q_GLIDE;
}
int eng_motion_find(const pat_t *p, uint32_t part, uint32_t q)
{
    uint32_t i;
    for (i = 0; i < NMOT; i++) if (p->motp[i] == part && p->motq[i] == q) return (int)i;
    return -1;
}
void eng_motion_clear(pat_t *p, int part)
{
    uint32_t i;
    for (i = 0; i < NMOT; i++) if (part < 0 || p->motp[i] == part) { p->motp[i] = 255; g.mrec[i] = 0; }
}

/* ---------------------------------------------------------------- patterns --- */
void eng_osc_defaults(uint32_t part, uint32_t osc)      /* a type just chosen: its knobs where it speaks plainly */
{
    static const uint8_t D[NOSC][2] = {{0, 64}, {64, 68}, {40, 64}, {48, 64}, {100, 85}, {0, 40}, {50, 64}, {50, 3}, {40, 64}, {3, 7}, {90, 31}, {30, 64}, {0, 64}, {0, 0}, {0, 0}, {80, 0}};
    if (part >= NDR && part < NPT && osc < NOSC) {
        eng_pat.q[part][Q_OSC] = (uint8_t)osc; eng_pat.q[part][Q_WAVE] = 0;
        eng_pat.q[part][Q_ED1] = D[osc][0]; eng_pat.q[part][Q_ED2] = D[osc][1];
    }
}
void eng_defaults(pat_t *p)
{
    static const uint8_t DW[NDR] = {1, 41, 87, 82, 130, 94, 95, 126, 120};
    uint32_t i, k;
    uint8_t *b = (uint8_t *)p;
    for (i = 0; i < sizeof *p; i++) b[i] = 0;
    p->magic = PAT_MAGIC;
    for (i = 0; i < 8u; i++) p->name[i] = "Init    "[i];
    p->bpm10 = 1300; p->len = 1; p->beat = BT_16; p->last = 16; p->swing = 50; p->roll = 2; p->scale = 13; p->centre = 60; p->lpf12 = 1;
    p->fx[0].type = FX_REV; p->fx[0].e1 = 60; p->fx[0].e2 = 60;
    p->fx[1].type = FX_BPMD; p->fx[1].e1 = 74; p->fx[1].e2 = 60;
    p->fx[2].type = FX_CHO; p->fx[2].e1 = 30; p->fx[2].e2 = 40;
    for (i = 0; i < 16u; i++) {
        uint8_t *q = p->q[i];
        q[Q_PITCH] = 64; q[Q_EGT] = 127; q[Q_PAN] = 64; q[Q_LEVEL] = 100; q[Q_AMPEG] = AE_EG; q[Q_MSPD] = 40; q[Q_MDEP] = 64; q[Q_TUNE] = 64;
        q[Q_SWING] = 1; q[Q_ACC] = 1; q[Q_ED2] = 64; q[Q_CUT] = 127; q[Q_EGI] = 64;
        if (i < NDR) q[Q_WAVE] = DW[i];
        else if (i < NPT) { q[Q_EGT] = 80; q[Q_AMPEG] = AE_GATE; }
        else q[Q_LEVEL] = 64;
    }
    for (i = 0; i < NSY; i++) for (k = 0; k < NSTEP; k++) p->gate[i][k] = 3;
    for (i = 0; i < NMOT; i++) p->motp[i] = 255;
}
static uint8_t lim(uint8_t v, uint32_t lo, uint32_t hi) { return v < lo ? (uint8_t)lo : v > hi ? (uint8_t)hi : v; }
void eng_sane(pat_t *p)
{
    uint32_t i, k;
    p->magic = PAT_MAGIC;
    for (i = 0; i < 8u; i++) if ((uint8_t)p->name[i] < 32u || (uint8_t)p->name[i] > 126u) p->name[i] = ' ';
    if (p->bpm10 < 200u) p->bpm10 = 200;
    if (p->bpm10 > 3000u) p->bpm10 = 3000;
    p->len = lim(p->len, 1, 8); p->beat = lim(p->beat, 0, 3); p->last = lim(p->last, 1, p->beat >= BT_8T ? 12 : 16); p->swing = lim(p->swing, 50, 75);
    p->roll = lim(p->roll, 2, 4); p->scale = lim(p->scale, 0, 30); p->centre = lim(p->centre, 12, 115); p->chain = lim(p->chain, 0, 3);
    for (i = 0; i < 3u; i++) { p->fx[i].type = lim(p->fx[i].type, 0, NFX - 1); p->fx[i].e1 &= 127; p->fx[i].e2 &= 127; p->fx[i].mot = lim(p->fx[i].mot, 0, 1); }
    p->lpf12 = lim(p->lpf12, 0, 1);
    for (i = 0; i < 16u; i++) {
        uint8_t *q = p->q[i];
        for (k = 0; k < NQ; k++) if (k != Q_WAVE) q[k] &= 127;
        q[Q_AMPEG] = lim(q[Q_AMPEG], 0, 1); q[Q_ROLL] = lim(q[Q_ROLL], 0, 1); q[Q_SEND] = lim(q[Q_SEND], 0, 1); q[Q_FX] = lim(q[Q_FX], 0, 2);
        q[Q_MTYPE] = lim(q[Q_MTYPE], 0, 4); q[Q_MDST] = lim(q[Q_MDST], 0, 5); q[Q_MSYNC] = lim(q[Q_MSYNC], 0, 1); q[Q_OSC] = lim(q[Q_OSC], 0, NOSC - 1);
        q[Q_FTYPE] = lim(q[Q_FTYPE], 0, 3); q[Q_SWING] = lim(q[Q_SWING], 0, 1); q[Q_ACC] = lim(q[Q_ACC], 0, 1); q[Q_MOT] = lim(q[Q_MOT], 0, 2);
        q[Q_WAVE] = lim(q[Q_WAVE], 0, i < NDR ? 206 : osc_waves(q[Q_OSC]) - 1u);
        if (i < NDR && q[Q_MDST] >= MD_ED1 && q[Q_MDST] <= MD_CUT) q[Q_MDST] = MD_PITCH;
    }
    for (i = 0; i < NSY; i++) for (k = 0; k < NSTEP; k++) { p->note[i][k] = lim(p->note[i][k], 0, 127); p->gate[i][k] = lim(p->gate[i][k], 1, 128); }
    for (i = 0; i < NMOT; i++) { if (p->motp[i] > 18u || p->motq[i] >= NQ) p->motp[i] = 255; for (k = 0; k < NSTEP; k++) p->mot[i][k] &= 127; }
}
static void live_all(void)
{
    uint32_t i, k;
    for (i = 0; i < 16u; i++) for (k = 0; k < NQ; k++) { lq[i][k] = eng_pat.q[i][k]; trq[i][k] = 255; }
    for (i = 0; i < 3u; i++) { lfx[i][0] = eng_pat.fx[i].type; lfx[i][1] = eng_pat.fx[i].e1; lfx[i][2] = eng_pat.fx[i].e2; }
}

/* ------------------------------------------------------------------- knobs --- */
static void mot_record(uint32_t part, uint32_t q, uint32_t v, int on)
{
    int k = eng_motion_find(&eng_pat, part, q);
    uint32_t i;
    if (!eng_rec || !g.playing || !on) return;
    if (k < 0) {
        for (i = 0; i < NMOT && eng_pat.motp[i] != 255u; i++) { }
        if (i >= NMOT) return;
        k = (int)i;
        eng_pat.motp[k] = (uint8_t)part; eng_pat.motq[k] = (uint8_t)q;
        g.mrec[k] = 0;
    }
    if (!g.mrec[k]) {                    /* one time round from here */
        for (i = 0; i < NSTEP; i++) eng_pat.mot[k][i] = (uint8_t)v;
        g.mrec[k] = 1; g.mleft[k] = (int32_t)pat_steps(&eng_pat);
    }
    g.mval[k] = (uint8_t)v;
    eng_pat.mot[k][g.step] = (uint8_t)v;
}
void eng_set(uint32_t part, uint32_t q, uint32_t v)
{
    if (part >= 16u || q >= NQ) return;
    eng_pat.q[part][q] = (uint8_t)v;
    lq[part][q] = (uint8_t)v; trq[part][q] = 255;
    if (smooth_q(q) || q == Q_AMPEG || q == Q_ROLL || q == Q_SEND || q == Q_FX || q == Q_MTYPE || q == Q_MDST || q == Q_MSYNC || q == Q_FTYPE)
        mot_record(part, q, v, eng_pat.q[part][Q_MOT] != MO_OFF);
}
void eng_set_fx(uint32_t s, uint32_t e, uint32_t v)
{
    if (s >= 3u || e > 3u) return;
    ((uint8_t *)&eng_pat.fx[s])[e] = (uint8_t)v;
    if (e < 3u) lfx[s][e] = (uint8_t)v;
    if (e == 1u || e == 2u) mot_record(16u + s, e - 1u, v, eng_pat.fx[s].mot);
}
uint32_t eng_live_q(uint32_t part, uint32_t q) { return part < 16u ? lq[part][q] : lfx[part - 16u][q + 1u]; }

/* ---------------------------------------------------------------- one part --- */
typedef struct { float lev, dep, egk, mi; } pk_t;     /* what of a part stays the same for a block */
static void part_on(uint32_t p, uint32_t c, bus_t *o) /* a note, or its end */
{
    part_t *t = &pt[p];
    const uint8_t *q = lq[p];
    const ev_t *e = &ev[c][p];
    int synth = p >= NDR;
    uint32_t i, b;
    if (e->kind == EV_ON || e->kind == EV_LEGATO) {
        int leg = e->kind == EV_LEGATO, tied = t->on && t->held;
        t->vel = e->vel; t->held = 1;
        if (!leg) {
            t->eg = t->feg = 1.0f;
            t->hold = q[Q_EGT] >= 127u ? 1e9f : 0.004f * fm_exp2f((float)q[Q_EGT] * (10.5f / 127.0f)) * SR;       /* a drum's gate: EG TIME long */
            if (q[Q_MTYPE] != MT_TRI) { t->ph = 0.0f; t->sh = 2.0f * (float)((t->rnd = t->rnd * 1664525u + 1013904223u) >> 8) * (1.0f / 16777216.0f) - 1.0f; }
        }
        if (synth) {
            t->target = (float)e->note;
            if (!leg || !t->on) t->pitch = t->target;
            sv_start(&sv[p - NDR], q[Q_OSC], q[Q_WAVE], t->target, e->vel, leg && t->on, tied);
            if (!leg && t->as < 0.02f) t->gate = 0.0f;
        } else {
            dvoice_t *old = &dv[p][t->idx];
            if (old->on) {               /* the last one's tail fades in one tick */
                float z[CT];
                for (i = 0; i < CT; i++) z[i] = 0.0f;
                FAR(drum_run)(old, z, (int)CT);
                b = q[Q_SEND] ? 1u + q[Q_FX] : 0u;
                for (i = 0; i < CT; i++) { float k = 1.0f - (float)i * (1.0f / (float)CT); o->b[b][0][c * CT + i] += z[i] * t->gl * k; o->b[b][1][c * CT + i] += z[i] * t->gr * k; }
                old->on = 0;
            }
            t->idx ^= 1u;
            drum_on(&dv[p][t->idx], &DRUM[q[Q_WAVE] < 207u ? q[Q_WAVE] : 0u], fm_exp2f(drum_semis((float)q[Q_PITCH]) * (1.0f / 12.0f)));
            t->gate = 1.0f;
            t->first = 1;
        }
        t->on = 1;
    } else if (e->kind == EV_OFF) t->held = 0;
    else if (e->kind == EV_KILL) { t->held = 0; t->hold = 0.0f; t->eg *= 0.02f; if (!synth) t->gate = 0.0f; }
}
HOT static void part_tick(uint32_t p, uint32_t c, bus_t *o, const pk_t *pk)
{
    part_t *t = &pt[p];
    const uint8_t *q = lq[p];
    uint32_t i, b;
    float x[CT], m, u, amp, pan = (float)q[Q_PAN] - 64.0f, gl, gr, md[6], dep = pk->dep;
    int synth = p >= NDR;
    for (i = 0; i < 6u; i++) md[i] = 0.0f;
    /* modulation runs whether it sounds or not */
    if (q[Q_MTYPE] == MT_EG) {
        m = u = t->m;
        if (ev[c][p].kind == EV_ON) m = u = 1.0f;
        t->m = m * fm_exp2f(-6.0f * (float)CT / (SR * 6.0f * fm_exp2f((float)q[Q_MSPD] * (-10.0f / 127.0f))));
    } else {
        uint32_t ty = q[Q_MTYPE];
        if (ty == MT_SAW) m = 1.0f - 2.0f * t->ph;
        else if (ty == MT_SQU) m = t->ph < 0.5f ? 1.0f : -1.0f;
        else if (ty == MT_TRI) m = t->ph < 0.25f ? 4.0f * t->ph : t->ph < 0.75f ? 2.0f - 4.0f * t->ph : 4.0f * t->ph - 4.0f;
        else m = t->sh;
        u = 0.5f * (m + 1.0f);
        t->ph += pk->mi;
        if (t->ph >= 1.0f) {
            t->ph -= fm_floorf(t->ph);
            t->sh = 2.0f * (float)((t->rnd = t->rnd * 1664525u + 1013904223u) >> 8) * (1.0f / 16777216.0f) - 1.0f;
        }
    }
    if (!t->on) return;
    md[q[Q_MDST]] = m * dep;
    amp = 1.0f;
    if (q[Q_MDST] == MD_AMP) amp = dep >= 0.0f ? 1.0f - dep * (1.0f - u) : 1.0f + dep * u;
    pan += md[MD_PAN] * 63.0f;
    pan = pan < -63.0f ? -63.0f : pan > 63.0f ? 63.0f : pan;
    if (synth) {
        sv_t *v = &sv[p - NDR];
        float gt = t->held || q[Q_AMPEG] == AE_EG ? 1.0f : 0.0f, k, semis;
        if (q[Q_GLIDE] && !q[Q_ROLL]) {  /* its time follows the tempo: up to a half note */
            k = 1.0f - fm_exp2f(-6.0f * (float)CT / (g.step_len * 0.02f * fm_exp2f((float)q[Q_GLIDE] * (8.6f / 127.0f))));
            t->pitch += (t->target - t->pitch) * k;
        } else t->pitch = t->target;
        t->drift += ((float)(int32_t)(t->rnd = t->rnd * 1664525u + 1013904223u) * (0.0022f / 2147483648.0f)) - t->drift * 0.002f;      /* never quite still */
        semis = t->pitch + g.bend + t->drift + ((float)q[Q_TUNE] - 64.0f) * (0.5f / 63.0f) + md[MD_PITCH] * fm_fabsf(dep) * 36.0f;
        sv_run(v, x, semis, fm_clampf((float)q[Q_ED1] + md[MD_ED1] * 127.0f, 0.0f, 127.0f), fm_clampf((float)q[Q_ED2] + md[MD_ED2] * 127.0f, 0.0f, 127.0f),
               (float)q[Q_CUT] + ((float)q[Q_EGI] - 64.0f) * (127.0f / 63.0f) * t->feg + md[MD_CUT] * 127.0f, (float)q[Q_RES], (float)q[Q_DRV], q[Q_FTYPE], eng_pat.lpf12);
        /* gate: 2 ms up, 4 ms down; a note struck into the last one climbs, it does not jump */
        t->gate = gt > 0.5f ? fm_minf(1.0f, t->gate + (float)CT / (SR * 0.0016f)) : fm_maxf(0.0f, t->gate - (float)CT / (SR * 0.004f));
        t->feg *= pk->egk;
        if (q[Q_AMPEG] == AE_EG) t->eg *= pk->egk; else t->eg = 1.0f;
        amp *= t->gate * t->eg;
        if (amp > t->as + 0.42f) amp = t->as + 0.42f;
        t->as = amp;
        v->amp = amp;
        if ((t->gate <= 0.0f && gt < 0.5f) || t->eg < 0.0005f) { t->on = 0; v->on = 0; v->s1 = v->s2 = v->s3 = v->s4 = 0.0f; amp = 0.0f; }
    } else {
        dvoice_t *d = &dv[p][t->idx];
        for (i = 0; i < CT; i++) x[i] = 0.0f;
        d->pm = q[Q_MDST] == MD_PITCH && dep != 0.0f ? fm_exp2f(md[MD_PITCH] * fm_fabsf(dep) * 3.0f) : 1.0f;
        if (d->on) drum_run(d, x, (int)CT);
        if (q[Q_AMPEG] == AE_EG) t->eg *= pk->egk;
        else { t->hold -= (float)CT; if (t->hold <= 0.0f) t->eg *= 0.55f; }
        if (t->gate <= 0.0f) t->eg *= 0.55f;                         /* choked */
        amp *= t->eg;
        if (!d->on || t->eg < 0.0004f) { d->on = 0; t->on = 0; }
    }
    amp *= pk->lev * t->vel;
    gl = amp * (pan > 0.0f ? 1.0f - pan * pan * (1.0f / 3969.0f) : 1.0f);
    gr = amp * (pan < 0.0f ? 1.0f - pan * pan * (1.0f / 3969.0f) : 1.0f);
    if (t->first) { t->gl = gl; t->gr = gr; t->first = 0; }
    b = q[Q_SEND] ? 1u + q[Q_FX] : 0u;
    {
        float dl = (gl - t->gl) * (1.0f / (float)CT), dr = (gr - t->gr) * (1.0f / (float)CT), A = t->gl, B = t->gr, *L = &o->b[b][0][c * CT], *R = &o->b[b][1][c * CT];
        TURN
        for (i = 0; i < CT; i++) { A += dl; B += dr; L[i] += x[i] * A; R[i] += x[i] * B; }
        t->gl = gl; t->gr = gr;
    }
}
static void part_run(uint32_t p, bus_t *o)
{
    const uint8_t *q = lq[p];
    uint32_t c;
    pk_t k;
    k.lev = (float)q[Q_LEVEL] * (1.0f / 127.0f); k.dep = ((float)q[Q_MDEP] - 64.0f) * (1.0f / 63.0f);
    k.egk = q[Q_EGT] >= 127u ? 1.0f : fm_exp2f(-9.97f * (float)CT / (SR * 0.014f * fm_exp2f((float)q[Q_EGT] * (9.8f / 127.0f))));     /* 60 dB in 14 ms .. 12 s */
    k.lev = k.lev * k.lev * (p >= NDR ? 0.90f : 0.80f);
    if (q[Q_MSYNC]) k.mi = (float)CT / (eng_sync_beats(q[Q_MSPD]) * 60.0f / g.bpm * SR);
    else k.mi = (float)CT / SR * 0.04f * fm_exp2f((float)q[Q_MSPD] * (11.0f / 127.0f));
    for (c = 0; c < NCT; c++) {
        if (ev[c][p].kind != EV_NONE) part_on(p, c, o);
        if (p >= NDR && pt[p].on) sv_prep(&sv[p - NDR], q[Q_OSC], q[Q_WAVE], pt[p].pitch);
        FAR(part_tick)(p, c, o, &k);
    }
}
/* The parts, shared by the two cores: the second takes them from the front, the heaviest first, this one from the back once it has put the block before through the
 * effects. Each word has one writer: f and done2 are the second's, b and done1 this one's. Whoever says "mine" first plays it; one that both left is played at the end. */
static struct { uint8_t order[NPT]; volatile uint32_t f, done2, b, done1; } wk;
static void sync2(void) { if (eng_cpu2_sync) eng_cpu2_sync(); }
static void bus_clear(bus_t *o) { float *z = &o->b[0][0][0]; uint32_t i; for (i = 0; i < 4u * 2u * BLK; i += 4u) z[i] = z[i + 1u] = z[i + 2u] = z[i + 3u] = 0.0f; }
static void order(void)                  /* by what they cost, about */
{
    static const uint8_t OW[NOSC] = {5, 6, 8, 9, 5, 5, 5, 5, 5, 6, 6, 6, 4, 7, 5, 5};
    uint32_t p, c, w[NPT];
    for (p = 0; p < NPT; p++) {
        uint32_t o = lq[p][Q_OSC], x = pt[p].on, i = p;
        for (c = 0; c < NCT; c++) x |= ev[c][p].kind == EV_ON;
        x = !x ? 0u : p < NDR ? 2u : o >= OSC_PCMC && o <= OSC_PCMW ? 4u + 3u * sv[p - NDR].chn : o < NOSC ? OW[o] : 5u;
        while (i && w[i - 1u] < x) { w[i] = w[i - 1u]; wk.order[i] = wk.order[i - 1u]; i--; }
        w[i] = x; wk.order[i] = (uint8_t)p;
    }
    wk.f = wk.done2 = wk.done1 = 0; wk.b = NPT;
}
static void job(uint32_t to)             /* the second core's: parts until there are none */
{
    uint32_t i;
    bus_clear(&bus[to & 1u]);
    for (i = 0; i < NPT; i++) {
        wk.f = i + 1u; sync2();
        if (i >= wk.b) break;
        part_run(wk.order[i], &bus[to & 1u]);
        wk.done2 |= 1u << wk.order[i];
    }
    sync2();
}

/* --------------------------------------------------------------- sequencer --- */
static int part_muted(uint32_t p) { return (eng_mute >> p & 1u) || (eng_solo && !(eng_solo >> p & 1u)); }
static float accent(uint32_t p, uint32_t s)
{
    uint32_t a = p < NDR ? 9u : 10u, b = p < NDR ? P_DACC : P_SACC;
    float on = (eng_pat.trig[a][s >> 3] >> (s & 7u) & 1u) && eng_pat.q[p][Q_ACC] ? 1.0f : 0.0f;
    return 0.7f * (1.0f + on * (float)lq[b][Q_LEVEL] * (1.1f / 127.0f));
}
static void put_ev(uint32_t c, uint32_t p, uint32_t kind, uint32_t note, float vel)
{
    ev_t *e = &ev[c][p];
    if (kind == EV_OFF && (e->kind == EV_ON || e->kind == EV_LEGATO)) return;
    if (kind == EV_KILL && e->kind == EV_ON) return;
    e->kind = (uint8_t)kind; e->note = (uint8_t)note; e->vel = vel;
    if (kind == EV_ON) {                 /* open and closed: one at a time */
        uint32_t o = p == D6A ? D6B : p == D6B ? D6A : p == D7A ? D7B : p == D7B ? D7A : 99u;
        if (o != 99u && ev[c][o].kind != EV_ON) ev[c][o].kind = EV_KILL;
    }
}
static void trq_note(uint32_t p, uint32_t s)    /* a note begins: trig hold takes the motion's value here */
{
    uint32_t i;
    for (i = 0; i < NMOT; i++)
        if (eng_pat.motp[i] == p && (eng_pat.q[p][Q_MOT] == MO_TRIG || !smooth_q(eng_pat.motq[i]) || p >= P_DACC)) trq[p][eng_pat.motq[i]] = eng_pat.mot[i][s];
}
static void motion(void)                 /* what sounds, at the block's start */
{
    uint32_t i, n = pat_steps(&eng_pat), s = (uint32_t)g.step, s2 = s + 1u >= n ? 0 : s + 1u;
    for (i = 0; i < NMOT; i++) {
        uint32_t p = eng_pat.motp[i], q = eng_pat.motq[i], v;
        const uint8_t *m = eng_pat.mot[i];
        if (p > 18u || g.mrec[i]) continue;
        v = (uint32_t)((float)m[s] + ((float)m[s2] - (float)m[s]) * g.ph + 0.5f);
        if (p >= 16u) { if (eng_pat.fx[p - 16u].mot) lfx[p - 16u][q + 1u] = (uint8_t)v; continue; }
        if (p >= P_DACC) { if (eng_pat.q[p][Q_MOT]) lq[p][q] = m[s]; continue; }
        if (eng_pat.q[p][Q_MOT] == MO_OFF) { lq[p][q] = eng_pat.q[p][q]; continue; }
        if (eng_pat.q[p][Q_MOT] == MO_SMOOTH && smooth_q(q)) lq[p][q] = (uint8_t)v;
        else if (trq[p][q] != 255u) lq[p][q] = trq[p][q];
    }
}
static float spq(void) { static const uint8_t N[4] = {4, 8, 3, 6}; return (float)N[eng_pat.beat & 3u]; }
static void new_step(void)               /* a step begins: recording */
{
    uint32_t i;
    for (i = 0; i < NMOT; i++) if (g.mrec[i]) {
        if (--g.mleft[i] <= 0) g.mrec[i] = 0; else eng_pat.mot[i][g.step] = g.mval[i];
    }
}
static void rec_note(uint32_t p, uint32_t note)          /* to the nearest step */
{
    int32_t n = (int32_t)pat_steps(&eng_pat), s = g.step + (g.ph > 0.5f ? 1 : 0);
    if (!eng_rec || !g.playing) return;
    if (s >= n) s = 0;
    if (p < NDR) eng_pat.trig[p][s >> 3] |= (uint8_t)(1u << (s & 7));
    else {
        eng_pat.note[p - NDR][s] = (uint8_t)(note ? note : 1u); eng_pat.gate[p - NDR][s] = 3;
        g.rstep[p - NDR] = s; g.rlen[p - NDR] = 0.0f;
    }
}
static uint32_t keys(uint32_t p) { uint32_t i, n = 0; for (i = 0; i < g.nheld; i++) n += g.hpart[i] == p; return n; }
static uint8_t key_at(uint32_t p, uint32_t k) { uint32_t i; for (i = 0; i < g.nheld; i++) if (g.hpart[i] == p && k-- == 0u) return g.held[i]; return 0; }
static void key_down(uint32_t p, uint32_t note)
{
    uint32_t i;
    for (i = 0; i < g.nheld; i++) if (g.hpart[i] == p && g.held[i] == note) return;
    if (g.nheld < 8u) { g.hpart[g.nheld] = (uint8_t)p; g.held[g.nheld++] = (uint8_t)note; }
}
static void live_take(uint32_t c)
{
    while (lvr != lvw) {
        live_t e;
        uint32_t p, i;
        volatile live_t *q = &lvq[lvr & 31u];
        e.kind = q->kind; e.part = q->part; e.note = q->note; e.vel = q->vel;
        lvr++;
        p = e.part;
        if (e.kind == 1u) {
            float v = 0.7f * (0.45f + (float)e.vel * (0.75f / 127.0f));
            if (g.arp_rib && p == g.arp_part && p >= NDR) { key_down(p, e.note); continue; }
            if (p >= NDR) key_down(p, e.note);
            if (ev[c][p].kind == EV_ON) { lvr--; return; }             /* one a tick */
            put_ev(c, p, p >= NDR && g.live[p] ? EV_LEGATO : EV_ON, e.note, v);
            g.live[p] = e.note ? e.note : 1u; g.lvel[p] = v; g.lroll[p] = 0.0f;
            if (!eng_pat.q[p][Q_ROLL] || !g.playing) rec_note(p, e.note);
        } else {
            for (i = 0; i < g.nheld; i++) if (g.held[i] == e.note && g.hpart[i] == p) { g.nheld--; for (; i < g.nheld; i++) { g.held[i] = g.held[i + 1u]; g.hpart[i] = g.hpart[i + 1u]; } break; }
            if (p >= NDR && g.live[p] == e.note && keys(p)) {          /* back to this part's key that is still down; another part's is none of its business */
                g.live[p] = key_at(p, keys(p) - 1u); put_ev(c, p, EV_LEGATO, g.live[p], g.lvel[p]);
            } else if (g.live[p] == e.note || p < NDR) {
                g.live[p] = 0;
                put_ev(c, p, p >= NDR ? EV_OFF : EV_NONE, 0, 0);
                if (p >= NDR && g.rstep[p - NDR] >= 0) {
                    uint32_t k = (uint32_t)(g.rlen[p - NDR] * 4.0f + 0.5f);
                    eng_pat.gate[p - NDR][g.rstep[p - NDR]] = (uint8_t)(k < 1u ? 1u : k > 64u ? 64u : k);
                    g.rstep[p - NDR] = -1;
                }
            }
        }
    }
}
static const float ARPD[9] = {4, 3, 2, 1.5f, 1, 0.666667f, 0.5f, 0.333333f, 0.25f};      /* steps between a drum's hits, along the ribbon */
static void arp_tick(uint32_t c, float dst)
{
    uint32_t p = g.arp_part;
    int32_t sl = g.arp_sl, rib = g.arp_rib;
    float every = 1.0f;
    if (!g.arp_rib) {
        if (g.arp_note) { put_ev(c, p, p >= NDR ? EV_OFF : EV_NONE, 0, 0); g.arp_note = 0; g.arp_ph = -1.0f; g.arp_i = 0; }
        return;
    }
    if (g.arp_rev) { int32_t t = sl; sl = rib - 64; rib = t + 64; if (rib < 1) rib = 1; }
    if (p < NDR) every = ARPD[(uint32_t)rib * 9u / 128u];
    if (g.arp_ph < 0.0f) {               /* touched now: in time when something plays */
        g.arp_ph = every; g.arp_i = 0;
    } else g.arp_ph += dst;
    if (g.arp_note && p >= NDR) { g.arp_gate -= dst; if (g.arp_gate <= 0.0f && g.arp_note) { put_ev(c, p, EV_OFF, 0, 0); g.arp_note = 0; } }
    if (g.arp_ph >= every) {
        uint32_t n = 60;
        g.arp_ph -= every;
        if (g.playing && g.arp_ph < 0.01f) { float f = g.ph; g.arp_ph = every < 1.0f ? 0.0f : (f < 0.5f ? f : 0.0f); }
        if (g.arp_ph > every) g.arp_ph = 0.0f;
        if (p >= NDR) {
            int32_t base = eng_pat.centre, k;
            if (keys(p)) base = key_at(p, g.arp_i % keys(p));
            k = eng_scale_note(&eng_pat, sl) - eng_pat.centre + base;
            n = (uint32_t)(k < 1 ? 1 : k > 126 ? 126 : k);
            g.arp_i++;
            g.arp_gate = 0.08f + (float)rib * (1.35f / 127.0f);
            put_ev(c, p, g.arp_note && eng_pat.q[p][Q_GLIDE] ? EV_LEGATO : EV_ON, n, 0.8f);
        } else put_ev(c, p, EV_ON, 60, 0.8f);
        g.arp_note = (uint8_t)n;
        rec_note(p, n);
    }
}
static void seq_tick(uint32_t c)
{
    uint32_t p, n = pat_steps(&eng_pat);
    float sl = SR * 60.0f / (g.bpm * spq()), ds = (float)CT / sl, sw;
    g.step_len = sl;
    if (g.stop) {
        g.stop = 0;
        if (g.playing) { g.playing = 0; for (p = 0; p < NPT; p++) { put_ev(c, p, p >= NDR ? EV_OFF : EV_NONE, 0, 0); g.rstep[p >= NDR ? p - NDR : 0] = -1; } for (p = 0; p < NMOT; p++) g.mrec[p] = 0; live_all(); }
    }
    if (g.start) {
        g.start = 0; g.playing = 1; g.ph = 0.0f; g.step = 0; g.cyc = 0; g.ck_now = 0.0f;
        for (p = 0; p < NPT; p++) { g.pstep[p] = -1; g.psub[p] = 0; }
        for (p = 0; p < NSY; p++) g.gleft[p] = 0.0f;
        for (p = 0; p < 16u * NQ; p++) (&trq[0][0])[p] = 255;
    } else if (g.playing) {
        if (g.ext) {                     /* follow the clock: its rate, and pulled to where it stands */
            float want = g.ck_pos * spq() * (1.0f / 24.0f), err = want - g.ck_now;
            if (err > 2.0f || err < -2.0f) { g.ck_now = want; err = 0; }
            ds *= 1.0f + fm_clampf(err * 0.5f, -0.4f, 0.4f);
            g.ck_now += ds;
        }
        g.ph += ds;
        if (g.ph >= 1.0f) {
            g.ph -= 1.0f;
            if (++g.step >= (int32_t)n) {
                g.step = 0; g.cyc++;
                if (eng_next && eng_next(&eng_pat)) { live_all(); n = pat_steps(&eng_pat); for (p = 0; p < NMOT; p++) g.mrec[p] = 0; }
                for (p = 0; p < NPT; p++) if (g.pstep[p] >= (int32_t)n) g.pstep[p] = -1;
            }
            new_step();
        }
    }
    live_take(c);
    arp_tick(c, ds);
    for (p = 0; p < NSY; p++) if (g.rstep[p] >= 0) g.rlen[p] += ds;
    /* a pad or key held with ROLL on */
    for (p = 0; p < NPT; p++) if (g.live[p] && eng_pat.q[p][Q_ROLL]) {
        g.lroll[p] += ds;
        if (g.lroll[p] >= 1.0f / (float)eng_pat.roll) { g.lroll[p] -= 1.0f / (float)eng_pat.roll; put_ev(c, p, EV_ON, g.live[p], g.lvel[p]); }
    }
    if (!g.playing) return;
    sw = eng_pat.beat >= BT_8T ? 0.0f : (float)(eng_pat.swing - 50u) * 0.02f;
    for (p = 0; p < NPT; p++) {
        float d = eng_pat.q[p][Q_SWING] ? sw : 0.0f, lo, dur;
        int32_t s = g.step, sub;
        int odd = (g.step % eng_pat.last) & 1;
        const int roll = lq[p][Q_ROLL];
        if (odd && g.ph < d) { s = g.step - 1; dur = 1.0f + d; lo = (1.0f + g.ph) / dur; }
        else if (odd) { dur = 1.0f - d; lo = (g.ph - d) / dur; }
        else { dur = ((g.step + 1) % eng_pat.last) ? 1.0f + d : 1.0f; lo = g.ph / dur; }
        sub = roll ? (int32_t)(lo * (float)eng_pat.roll) : 0;
        if (p >= NDR && g.gleft[p - NDR] > 0.0f) {
            g.gleft[p - NDR] -= ds / dur;
            if (g.gleft[p - NDR] <= 0.0f && !g.live[p]) put_ev(c, p, EV_OFF, 0, 0);
        }
        if (s != g.pstep[p]) {
            uint32_t note = 60;
            int hit;
            g.pstep[p] = s; g.psub[p] = 0;
            if (p < NDR) { hit = eng_pat.trig[p][s >> 3] >> (s & 7) & 1; g.rnote[p] = (uint8_t)hit; }
            else { note = eng_pat.note[p - NDR][s]; hit = note != 0u; if (hit) g.rnote[p] = (uint8_t)note; }
            if (hit && !part_muted(p) && !(g.arp_rib && g.arp_part == p) && !(p >= NDR && g.live[p])) {
                int leg = p >= NDR && g.gleft[p - NDR] > 0.03f && !roll;
                trq_note(p, (uint32_t)s);
                g.rvel[p] = accent(p, (uint32_t)s);
                put_ev(c, p, leg ? EV_LEGATO : EV_ON, note, g.rvel[p]);
                if (p >= NDR) {          /* one that is to last whole steps is still held when the next begins: they flow into each other */
                    float gs = gate_steps(eng_pat.gate[p - NDR][s]);
                    g.gleft[p - NDR] = gs == fm_floorf(gs) ? gs + 1.2f * ds / dur : gs;
                }
            }
        } else if (roll && sub != g.psub[p]) {
            g.psub[p] = (int8_t)sub;
            if (!part_muted(p) && (p < NDR ? g.rnote[p] : g.gleft[p - NDR] > 0.0f)) put_ev(c, p, EV_ON, g.rnote[p], g.rvel[p]);
        }
    }
    for (p = P_DACC; p <= P_SACC; p++) trq_note(p, (uint32_t)g.step);
}

/* ------------------------------------------------------------------- block --- */
static float work[1024] PLAT_POOL;       /* the effects' */
#include "room.h"
#include "warm.h"
#define WARM 3.65f
uint8_t eng_dry;
static uint32_t cur; static uint8_t shared;
void eng_share(void)                     /* after a render, when the app has done its own: this core takes what parts are left, and waits for the other */
{
    bus_t *mine = &bus[cur];             /* where the block before was: it is done with */
    float *A = &bus[cur ^ 1u].b[0][0][0], *B = &mine->b[0][0][0];
    uint32_t i, p;
    if (!shared) return;
    shared = 0;
    bus_clear(mine);
    while (wk.b && wk.f < wk.b) {
        uint32_t j = wk.b - 1u;
        wk.b = j; sync2();
        if (wk.f > j) break;
        part_run(wk.order[j], mine);
        wk.done1 |= 1u << wk.order[j];
    }
    if (eng_cpu2_wait && eng_cpu2_wait() != 0) { bus_clear(&bus[cur ^ 1u]); wk.done2 = 0; }      /* given up: what it had is lost */
    sync2();
    for (p = 0; p < NPT; p++) if (!((wk.done1 | wk.done2) >> p & 1u)) part_run(p, mine);
    for (i = 0; i < 4u * 2u * BLK; i += 4u) { A[i] += B[i]; A[i + 1u] += B[i + 1u]; A[i + 2u] += B[i + 2u]; A[i + 3u] += B[i + 3u]; }
}
void eng_render(float *l, float *r, uint32_t n)
{
    static float hl[BLK], hr[BLK]; static uint32_t have, at;
    uint32_t i, k = 0;
    while (k < n) {
        if (!have) {                     /* always whole blocks inside */
            eng_share();
            uint32_t c, p, s;
            float bp = (float)eng_pat.bpm10 * 0.1f;
            g.bpm = g.ext && g.ck_per > 0.0f ? fm_clampf(SR * 60.0f / (g.ck_per * 24.0f), 20.0f, 300.0f) : bp;
            for (c = 0; c < NCT; c++) for (p = 0; p < NPT; p++) ev[c][p].kind = EV_NONE;
            for (c = 0; c < NCT; c++) seq_tick(c);
            if (g.playing) motion();
            eng_ain = ain;
            /* the second core plays the fourteen parts of this block while this one puts the block before through the effects and the tube: twice the time for both,
             * three milliseconds later */
            cur ^= 1u;
            order();
            shared = (uint8_t)(eng_cpu2_run && eng_cpu2_run(job, cur ^ 1u));
            if (!shared) job(cur ^ 1u);
            fx_work = work;
            for (s = 0; s < 3u; s++) {
                float *L = bus[cur].b[1u + s][0], *R = bus[cur].b[1u + s][1], *tl = bus[cur].b[0][0], *tr = bus[cur].b[0][1];
                uint32_t ch = eng_pat.chain;
                fx_setup(s, lfx[s][0], lfx[s][1], lfx[s][2], g.bpm, g.step_len);
                fx_run(s, L, R, BLK);
                if ((s == 0u && (ch == CH_12 || ch == CH_123)) || (s == 1u && (ch == CH_23 || ch == CH_123))) { tl = bus[cur].b[2u + s][0]; tr = bus[cur].b[2u + s][1]; }
                for (i = 0; i < BLK; i++) { tl[i] += L[i]; tr[i] += R[i]; }
            }
            for (i = 0; i < BLK; i++) { hl[i] = ROOM * bus[cur].b[0][0][i]; hr[i] = ROOM * bus[cur].b[0][1][i]; }
            if (!eng_dry) { static warm_t w; room_run(hl, hr, BLK, 0.11f, 0.08f); warm_run(&w, hl, hr, BLK, WARM); }
            tube_run(hl, hr, BLK, (float)eng_tube * (1.0f / 127.0f));
            for (i = 0; i < BLK; i += 2u) { scope[scope_w & 255u] = hl[i] + hr[i]; scope_w++; }
            for (s = 0, p = 0; p < NPT; p++) if (pt[p].on && pt[p].eg > 0.02f) s |= 1u << p;
            g.level = s;
            g.frame += BLK;
            have = BLK; at = 0;
        }
        i = n - k < have ? n - k : have;
        have -= i;
        while (i--) { l[k] = hl[at]; r[k] = hr[at]; k++; at++; }
    }
}

/* ----------------------------------------------------------------- outside --- */
void eng_audio_in(const float *x, uint32_t n) { uint32_t i; for (i = 0; i < BLK; i++) ain[i] = i < n ? x[i] : 0.0f; }
static void lv_put(uint32_t kind, uint32_t part, uint32_t note, uint32_t vel)
{
    volatile live_t *q = &lvq[lvw & 31u];
    if (lvw - lvr >= 31u || part >= NPT) return;
    q->kind = (uint8_t)kind; q->part = (uint8_t)part; q->note = (uint8_t)note; q->vel = (uint8_t)vel;
    lvw++;
}
void eng_trig(uint32_t p, uint32_t note, uint32_t vel) { lv_put(1, p, note, vel); }
void eng_untrig(uint32_t p, uint32_t note) { lv_put(0, p, note, 0); }
void eng_bend(float s) { g.bend = s; }
void eng_play(int on) { if (on) { g.stop = 0; g.start = 1; } else { g.start = 0; g.stop = 1; } }
int eng_playing(void) { return g.playing || g.start; }
int32_t eng_step(void) { return g.step; }
void eng_locate(int32_t s) { if (s >= 0 && s < (int32_t)pat_steps(&eng_pat)) { g.step = s; g.ph = 0.0f; } }
int eng_bar_wrap(void) { return g.cyc; }
int eng_ext(void) { return g.ext; }
void eng_clock(int what, uint32_t t24)      /* t24: when it landed, in ticks of 24 MHz */
{
    if (what == 1) {
        uint32_t d = (uint32_t)((float)(t24 - g.ck_frame) * (SR / 24e6f) + 0.5f);
        g.ck_frame = t24;
        if (d > 100u && d < 9000u) { g.ck_per = g.ck_n && fm_fabsf((float)d - g.ck_per) < g.ck_per * 0.3f ? g.ck_per + ((float)d - g.ck_per) * 0.1f : (float)d; g.ck_n = 1; g.ext = 1; }
        if (g.playing) g.ck_pos += 1.0f;
    } else if (what == 0) { g.ext = 0; g.ck_n = 0; g.ck_per = 0.0f; }          /* it went quiet */
    else if (what == 2) { g.ck_pos = -1.0f; g.ext = 1; g.start = 1; }
    else if (what == 3) g.stop = 1;
    else if (what == 4) { g.ext = 1; g.playing = 1; }
}
void eng_arp(uint32_t part, uint32_t rib, int32_t sl, int rev)
{
    if (part >= NPT) return;
    if (part != g.arp_part && g.arp_rib) { g.arp_rib = 0; return; }
    if (!g.arp_rib) g.arp_part = (uint8_t)part;
    g.arp_sl = (int8_t)(sl < -63 ? -63 : sl > 63 ? 63 : sl); g.arp_rev = (uint8_t)rev; g.arp_rib = (uint8_t)rib;
}
void eng_level(uint32_t *b) { *b = g.level; }
const float *eng_scope(uint32_t *n) { *n = scope_w; return scope; }
void eng_reset(void)
{
    uint32_t i;
    for (i = 0; i < NPT; i++) { pt[i].on = 0; pt[i].held = 0; pt[i].rnd = 0x1357u * (i + 1u); g.live[i] = 0; }
    for (i = 0; i < NDR; i++) dv[i][0].on = dv[i][1].on = 0;
    for (i = 0; i < NSY; i++) { sv[i].on = 0; g.rstep[i] = -1; g.gleft[i] = 0.0f; }
    g.nheld = 0; g.arp_rib = 0; g.arp_ph = -1.0f; g.arp_note = 0; g.bend = 0.0f;
    live_all();
    fx_reset();
}
void eng_init(void *mem, uint32_t bytes)
{
    int16_t *m = (int16_t *)mem;
    uint32_t i;
    for (i = 0; i < NSY; i++) sv[i].comb = m + i * COMB;
    fx_mem(m + NSY * COMB, bytes / 2u - NSY * COMB);
    for (i = 0; i < bytes / 2u; i++) m[i] = 0;
    if (eng_pat.magic != PAT_MAGIC) eng_defaults(&eng_pat);
    g.bpm = 130.0f; g.step_len = 5088.0f;
    eng_reset();
}
void osc_wave_name(uint32_t osc, uint32_t w, char *b)
{
    static const char *const S4[5] = {"Saw", "Squ", "Tri", "Sin", "Ns"}, *const P4[4] = {"Saw", "Pulse", "Tri", "Sin"};
    const char *a, *c = 0;
    char *o = b;
    if (w >= osc_waves(osc)) w = 0;
    switch (osc) {
    case OSC_WAVE: case OSC_SYNC: a = P4[w]; break;
    case OSC_DUAL: case OSC_RING: case OSC_CROSS: a = S4[w / 5u]; c = S4[w % 5u]; break;
    case OSC_UNI: a = S4[w & 3u]; c = &"3\0" "4\0" "5\0" "6"[2u * (w >> 2)]; break;
    case OSC_WS: a = w ? "Type2" : "Type1"; break;
    case OSC_COMB: a = w == 4u ? "Noise" : S4[w]; break;
    case OSC_FORM: case OSC_NOISE: case OSC_AUD: a = "---"; break;
    case OSC_PCMC: case OSC_PCMW: { extern const char *pcm_name(uint32_t); a = pcm_name(w); break; }
    default: a = S4[w & 3u]; break;
    }
    while (*a) *o++ = *a++;
    if (c) { if (osc != OSC_UNI) *o++ = '+'; else *o++ = ' '; while (*c) *o++ = *c++; }
    *o = 0;
}
