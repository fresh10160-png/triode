/* SPDX-License-Identifier: MPL-2.0 */
/* A synth part: one of sixteen oscillators, a filter of four types with drive, an amplifier. Twice the sample rate. */
#pragma once
#include "engine.h"
#include "hb.h"
#include "drum.h"
#define N2 (2u * CT)
#define COMB 4096u                       /* the comb's line: 21 Hz at 88.2 kHz */
#define PCMT 256
typedef struct { const uint8_t *d; uint32_t i, n, loop; int32_t pred, ix, lp, li; float h[4], f; } tplay_t;     /* a sampled wave: its loop begins again from what the decoder knew there */
typedef struct {
    float ph[6], hist, prevm;            /* phases; the sample held back for a sync's correction */
    float b1, b2, nz;  /* the noise oscillator's and the formants' states */
    float cfb, cdl, clp;                 /* comb: feedback, length, damping (gliding) */
    uint32_t cw, rnd;
    int16_t *comb;
    float s1, s2, s3, s4, g, k, dr;      /* the filter */
    float amp;                           /* how loud it was last: a silent one starts afresh */
    float hz[HB_DN];                     /* decimation */
    float pt, pw;                        /* PCM: seconds since the start, the attack noise */
    uint8_t on, osc, wave, first, chn;
    int8_t ch[4];
    uint32_t pcm_n;
    uint8_t built, bnh, bleft;           /* what the tables hold: the sound, its harmonics; stages still to make */
    float tab[4][PCMT + 1];              /* four stages of a PCM sound, its harmonics below half the rate */
    dvoice_t dr_v;
    tplay_t tn[4]; uint8_t tone;
} sv_t;
extern const float *eng_ain;             /* audio in, CT samples, or 0 */
void sv_start(sv_t *v, uint32_t osc, uint32_t wave, float note, float vel, int legato, int tied);
/* one control tick: x[CT] out (mono, before level and pan). ed1, ed2, cut: 0..127 with the modulation in */
void sv_prep(sv_t *v, uint32_t osc, uint32_t wave, float semis);
void sv_run(sv_t *v, float *out, float semis, float ed1, float ed2, float cut, float res, float drv, uint32_t ft, int lpf12);
