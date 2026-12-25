/* SPDX-License-Identifier: MPL-2.0 */
/* TRIODE: nine drum parts, five synth parts, three effects, two triodes and a sequencer of 128 steps with motion,
 * laid out after the Korg EMX-1's published manual (docs/FACTS.md). The code and every sound are our own. */
#pragma once
#include <stdint.h>
#include <stddef.h>

#define SR 44100.0f
#define CT 32u                           /* a control tick: 0.73 ms (the original's is 1.1 ms) */
#define BLK 128u                         /* an audio block, at most */
#define NDR 9
#define NSY 5
#define NPT 14                           /* parts that sound; 14 and 15 are the drum and the synth accent */
#define P_DACC 14
#define P_SACC 15
#define NSTEP 128
#define NMOT 24

enum { D1, D2, D3, D4, D5, D6A, D6B, D7A, D7B, S1, S2, S3, S4, S5 };
/* a part's parameters, 0..127 as the original's CC values: a signed one is 64 +- 63 */
enum { Q_WAVE, Q_PITCH, Q_EGT, Q_PAN, Q_LEVEL, Q_AMPEG, Q_ROLL, Q_SEND, Q_FX, Q_MSPD, Q_MDEP, Q_MTYPE, Q_MDST, Q_MSYNC,
       Q_OSC, Q_ED1, Q_ED2, Q_TUNE, Q_CUT, Q_EGI, Q_RES, Q_DRV, Q_FTYPE, Q_SWING, Q_ACC, Q_MOT, Q_GLIDE, Q_MUTE,
       Q_SND, NQ = 32 };
enum { AE_GATE, AE_EG };
enum { MT_SAW, MT_SQU, MT_TRI, MT_SH, MT_EG };
enum { MD_PITCH, MD_ED1, MD_ED2, MD_CUT, MD_AMP, MD_PAN };
enum { FT_LPF, FT_HPF, FT_BPF, FT_BPFP };
enum { OSC_WAVE, OSC_DUAL, OSC_CHORD, OSC_UNI, OSC_RING, OSC_SYNC, OSC_CROSS, OSC_VPM, OSC_WS, OSC_ADD, OSC_COMB, OSC_FORM,
       OSC_NOISE, OSC_PCMC, OSC_PCMW, OSC_AUD, NOSC };
enum { FX_REV, FX_BPMD, FX_SDLY, FX_MDLY, FX_GRAIN, FX_CHO, FX_PHA, FX_RING, FX_TALK, FX_PITCH, FX_COMP, FX_DIST, FX_DECI,
       FX_EQ, FX_LPF, FX_HPF, NFX };
enum { MO_OFF, MO_SMOOTH, MO_TRIG };
enum { BT_16, BT_32, BT_8T, BT_16T };
enum { CH_NONE, CH_12, CH_23, CH_123 };
/* motion: part 0..15 with a Q_*, or 16..18 (effect 1..3) with 0 / 1 (its edit); 255 none */

#define PAT_MAGIC 0x31445254u            /* "TRD1" */
typedef struct {
    uint32_t magic;
    char name[8];
    uint16_t bpm10;                      /* 200..3000 */
    uint8_t len, beat, last, swing;      /* bars 1..8; BT_*; steps a bar 1..16; 50..75 */
    uint8_t roll, scale, centre, chain;  /* 2..4; 0..30; a note; CH_* */
    struct { uint8_t type, e1, e2, mot; } fx[3];
    uint8_t lpf12, rsv[3];
    uint8_t q[16][NQ];
    uint8_t trig[11][NSTEP / 8];         /* the nine drums, drum accent, synth accent */
    uint8_t note[NSY][NSTEP];            /* 0 a rest, else the note */
    uint8_t gate[NSY][NSTEP];            /* gate_steps() */
    uint8_t motp[NMOT], motq[NMOT];
    uint8_t mot[NMOT][NSTEP];
} pat_t;

static inline float gate_steps(uint32_t g) { return g <= 64u ? (float)g * 0.25f : g <= 96u ? 16.0f + (float)(g - 64u) * 0.5f : 32.0f + (float)(g - 96u) * 3.0f; }
static inline uint32_t pat_steps(const pat_t *p) { return (uint32_t)p->len * p->last; }

extern pat_t eng_pat;                    /* what plays */
extern uint8_t eng_dry;                  /* 1: without the room (dsp/room.h) */
extern volatile uint8_t eng_tube;        /* TUBE GAIN 0..127 (of the machine, not the pattern) */
extern volatile uint8_t eng_solo_d, eng_live;
extern volatile uint16_t eng_mute;       /* bit a part */
extern volatile uint16_t eng_solo;       /* parts that alone sound, 0: all */

/* playing */
enum { TR_STOP, TR_PLAY };
void eng_init(void *mem, uint32_t bytes);      /* mem: the delays' */
void eng_reset(void);                          /* silence, effects empty */
void eng_play(int on);
int eng_playing(void);
void eng_locate(int32_t step);
int32_t eng_step(void);                        /* the step playing, 0..127 */
void eng_clock(int what, uint32_t t24);    /* outside clock: 1 a tick (24 a quarter), 2 start, 3 stop, 4 continue */
int eng_ext(void);
extern int (*eng_next)(pat_t *);               /* asked at a pattern's end (audio): 1 = the next one has been put in */
int eng_bar_wrap(void);                        /* counts the pattern's turns */

void eng_trig(uint32_t part, uint32_t note, uint32_t vel);     /* a key or a pad now */
void eng_untrig(uint32_t part, uint32_t note);
void eng_bend(float semis);
void eng_set(uint32_t part, uint32_t q, uint32_t v);           /* a knob: the pattern and the sound now, motion recorded */
void eng_set_fx(uint32_t fx, uint32_t e, uint32_t v);          /* e: 0 type, 1 edit 1, 2 edit 2, 3 motion */
uint32_t eng_live_q(uint32_t part, uint32_t q);                /* what sounds now, motion counted in */
int eng_motion_find(const pat_t *p, uint32_t part, uint32_t q);
void eng_motion_clear(pat_t *p, int part);                     /* -1: all */
extern volatile uint8_t eng_rec;                               /* 1 armed or recording: notes and knobs go in */
/* arpeggiator: ribbon 0 lets go, 1..127 plays; slider -63..63 */
void eng_arp(uint32_t part, uint32_t ribbon, int32_t slider, int reverse);
int32_t eng_scale_note(const pat_t *p, int32_t slider);
extern const char *const SCALE_NAME[31];

void eng_render(float *l, float *r, uint32_t n);
void eng_share(void);                    /* after it, when the app's own work on the block is done: what is left of the second core's */
void eng_level(uint32_t *parts);               /* parts sounding, a bit each */
const float *eng_scope(uint32_t *n);
extern int (*eng_cpu2_run)(void (*)(uint32_t), uint32_t);
extern int (*eng_cpu2_wait)(void);
extern void (*eng_cpu2_sync)(void);
void eng_audio_in(const float *x, uint32_t n);
void eng_defaults(pat_t *p);
void eng_sane(pat_t *p);
void eng_osc_defaults(uint32_t part, uint32_t osc);
uint32_t osc_waves(uint32_t osc);
void osc_wave_name(uint32_t osc, uint32_t w, char *b);
float eng_sync_beats(uint32_t v);              /* the modulation's tempo table: beats a cycle */
extern const char *const SYNC_NAME[];
