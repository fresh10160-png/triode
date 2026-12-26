/* SPDX-License-Identifier: MPL-2.0 */
/* TRIODE on the FM-1: the panel, the screen, MIDI, the patterns and songs in flash, the phone. Part of the unity build. */
#include "dsp/engine.h"
#include "dsp/pat.h"
#include "dsp/drums.h"
#include "patterns.h"
#include "dsp/sounds.h"
#include "dsp/spk.h"
#include "dsp/out.h"
#include "fastmath.h"

#define P eng_pat
#define NPAT (NFACT + NUSER)
#define NSONG 16u
#define SONGLEN 64u
typedef struct { uint32_t magic; struct { uint8_t pat, tr; } s[NSONG][SONGLEN]; } song_t;       /* pat: 255 the end, 0..127; tr: 64 + semitones */
#define SONG_MAGIC 0x31475354u
#define SET_MAGIC 0x31525453u
static struct { uint32_t magic; uint8_t speaker, vel, sync_out, tube, arp_rev, voice, room, nf; } set;      /* nf: how many factory patterns there were when the songs were kept (0: 32) */
static song_t song;
static uint8_t moved;                    /* the songs were put right for this version's factory patterns: to be kept (app_frame) */
static pat_t P_next PLAT_POOL, orig PLAT_POOL, scratch PLAT_POOL;
static uint8_t told[sizeof(pat_t)] PLAT_POOL;            /* what the app has */
static int16_t delays[4u * 1024u * 5u + 96000u] PLAT_POOL;
static volatile uint8_t next_ready, came;
static uint8_t part = D1;                /* the part in hand; 14, 15 the accents */

static const char *const PART_NM[16] = {"DRUM 1", "DRUM 2", "DRUM 3", "DRUM 4", "DRUM 5", "DRUM 6A", "DRUM 6B", "DRUM 7A", "DRUM 7B",
                                        "SYNTH 1", "SYNTH 2", "SYNTH 3", "SYNTH 4", "SYNTH 5", "DRUM ACC", "SYN ACC"};
static const char *const PART_SH[16] = {"1", "2", "3", "4", "5", "6A", "6B", "7A", "7B", "S1", "S2", "S3", "S4", "S5", "DA", "SA"};
static const char *const OSC_NM[NOSC] = {"WAVEFORM", "DUAL OSC", "CHORD", "UNISON", "RING MOD", "OSC SYNC", "CROSS MOD", "VPM", "WAVESHAPE", "ADDITIVE", "COMB",
                                         "FORMANT", "NOISE", "PCM+COMB", "PCM+WS", "AUDIO IN"};
static const char *const ED_NM[NOSC][2] = {{"SHAPE", "OSC2 PIT"}, {"BALANCE", "OSC2 PIT"}, {"CHORD", "VOICING"}, {"DETUNE", "OSC1 PIT"}, {"RING", "MOD PIT"},
    {"SHAPE", "SYNC PIT"}, {"X-MOD", "MOD PIT"}, {"DEPTH", "HARMONIC"}, {"SHAPE", "OSC2 PIT"}, {"OSC2 HRM", "OSC3 HRM"}, {"FEEDBACK", "COMB PIT"}, {"FORMANT", "OFFSET"},
    {"RATE", "COLOUR"}, {"FEEDBACK", "COMB PIT"}, {"SHAPE", "CHARACTR"}, {"FEEDBACK", "COMB PIT"}};
static const char *const FX_NM[NFX] = {"REVERB", "BPM DELAY", "SHORT DLY", "MOD DELAY", "GRAIN SHF", "CHO/FLG", "PHASER", "RING MOD", "TALKING", "PITCH SHF", "COMPRESS",
                                       "DISTORT", "DECIMATOR", "EQ", "LPF", "HPF"};
static const char *const FXE[NFX][2] = {{"TIME", "LEVEL"}, {"TIME", "DEPTH"}, {"TIME", "DEPTH"}, {"TIME", "DEPTH"}, {"SPEED", "BALANCE"}, {"SPEED", "DEPTH"}, {"SPEED", "DEPTH"},
    {"FREQ", "BALANCE"}, {"FORMANT", "OFFSET"}, {"PITCH", "BALANCE"}, {"SENS", "ATTACK"}, {"GAIN", "LEVEL"}, {"FREQ", "BIT"}, {"LOW", "HIGH"}, {"CUTOFF", "RESO"}, {"CUTOFF", "RESO"}};
static const char *const CHORD_NM[16] = {"Maj", "6", "7", "M7", "7b5", "min", "m6", "m7", "mM7", "dim", "dim7", "m7b5", "aug", "aug7", "sus4", "7sus4"};

/* -------------------------------------------------------------- parameters --- */
enum { K_NONE, K_Q = 0x100, K_FX = 0x200, K_G = 0x300 };                             /* + a Q_*, slot * 4 + e, a G_* */
enum { G_BPM, G_SWING, G_LEN, G_LAST, G_BEAT, G_ROLL, G_SCALE, G_CENTRE, G_CHAIN, G_LPF, G_TUBE, G_SPK, G_CLK, G_VEL, G_SONG, G_REV, G_TRANS, G_VOICE, G_ROOM, G_NG };
typedef struct { const char *nm; uint8_t g; uint16_t k[4]; } page_t;
enum { G_SCOPE, G_VCF, G_LFO, G_EG, G_FX };
#define Q(x) (uint16_t)(K_Q + Q_##x)
#define F(s, e) (uint16_t)(K_FX + (s) * 4 + (e))
#define GG(x) (uint16_t)(K_G + G_##x)
/* a section's pages for a synth part, and for a drum */
static const page_t PG_SYN[] = {
    {"PERFORM", G_SCOPE, {Q(SND), Q(CUT), Q(RES), Q(EGT)}}, {"PERFORM", G_SCOPE, {Q(ED1), Q(ED2), Q(EGI), Q(LEVEL)}},
    {"EG", G_EG, {Q(EGT), Q(AMPEG), Q(EGI), Q(GLIDE)}}, {"LEVEL", G_SCOPE, {Q(LEVEL), Q(PAN), Q(ROLL), Q(ACC)}},
    {"MODULATION", G_LFO, {Q(MSPD), Q(MDEP), Q(MTYPE), Q(MDST)}}, {"MODULATION", G_LFO, {Q(MSPD), Q(MSYNC), Q(MOT), 0}},
    {"OSCILLATOR", G_SCOPE, {Q(OSC), Q(WAVE), Q(ED1), Q(ED2)}}, {"FILTER", G_VCF, {Q(CUT), Q(RES), Q(EGI), Q(DRV)}}, {"FILTER", G_VCF, {Q(FTYPE), Q(EGT), Q(TUNE), Q(SWING)}},
};
static const page_t PG_DRM[] = {
    {"PERFORM", G_SCOPE, {Q(WAVE), Q(PITCH), Q(EGT), Q(LEVEL)}}, {"PERFORM", G_SCOPE, {Q(PAN), Q(MDEP), Q(SEND), Q(ROLL)}},
    {"EG", G_EG, {Q(EGT), Q(AMPEG), Q(ROLL), Q(LEVEL)}}, {"LEVEL", G_SCOPE, {Q(LEVEL), Q(PAN), Q(ROLL), Q(ACC)}},
    {"MODULATION", G_LFO, {Q(MSPD), Q(MDEP), Q(MTYPE), Q(MDST)}}, {"MODULATION", G_LFO, {Q(MSPD), Q(MSYNC), Q(MOT), 0}},
    {"SOUND", G_SCOPE, {Q(WAVE), Q(PITCH), Q(EGT), Q(AMPEG)}}, {"SOUND", G_SCOPE, {Q(ACC), Q(SWING), Q(MOT), 0}}, {"SOUND", G_SCOPE, {Q(PAN), Q(LEVEL), Q(SEND), Q(FX)}},
};
static const page_t PG_ALL[] = {
    {"EFFECT 1", G_FX, {F(0, 0), F(0, 1), F(0, 2), F(0, 3)}}, {"EFFECT 2", G_FX, {F(1, 0), F(1, 1), F(1, 2), F(1, 3)}}, {"EFFECT 3", G_FX, {F(2, 0), F(2, 1), F(2, 2), F(2, 3)}},
    {"ROUTING", G_SCOPE, {Q(SEND), Q(FX), GG(CHAIN), GG(TUBE)}},
    {"PATTERN", G_SCOPE, {GG(BPM), GG(SWING), GG(LEN), GG(LAST)}}, {"PATTERN", G_SCOPE, {GG(BEAT), GG(ROLL), GG(SCALE), GG(CENTRE)}},
    {"MACHINE", G_SCOPE, {GG(TUBE), GG(LPF), GG(SONG), GG(TRANS)}}, {"SETUP", G_SCOPE, {GG(SPK), GG(VOICE), GG(VEL), GG(CLK)}}, {"SETUP", G_SCOPE, {GG(ROOM), GG(REV), 0, 0}},
    {"ACCENT", G_SCOPE, {Q(LEVEL), Q(MOT), 0, 0}},
};
enum { S_HOME, S_ENV, S_LFO, S_EDIT, S_FX, S_GLO, NSEC };
static const uint8_t SEC_AT[NSEC] = {0, 2, 4, 6, 0, 4}, SEC_N[NSEC] = {2, 2, 2, 3, 4, 5};

static page_t PG_PHONE;                  /* what the phone put under the four knobs: the part of its front last touched */
static char ph_nm[13];

static struct {
    char msg[2][24];
    uint32_t msg_until, keys, btn, rk_t, held_t;
    uint8_t sec, page[NSEC], steps, arp, bar, redraw, dirty, saving, sel_used, rk, name_at, kedit;
    uint8_t kstep;                       /* a step key held: its step + 1 */
    uint8_t ph;                          /* the phone's page is up */
    uint8_t lastnote;
    int8_t oct;
    int32_t pat, want, slot, trans;
    uint8_t song, songpos;               /* 0: patterns; 1..: that song */
    uint8_t knote[NKEYS], kpart[NKEYS], kon[NKEYS];
} ui;

static void cat(char *d, const char *s) { while (*d) d++; while (*s) *d++ = *s++; *d = 0; }
static void itoa_(int32_t v, char *b)
{
    char t[12]; int n = 0; uint32_t u = (uint32_t)(v < 0 ? -v : v);
    do t[n++] = (char)('0' + u % 10u); while ((u /= 10u) && n < 11);
    if (v < 0) *b++ = '-';
    while (n) *b++ = t[--n];
    *b = 0;
}
static void sgn(int32_t v, char *b) { if (v > 0) *b++ = '+'; itoa_(v, b); }
void app_say(const char *a, const char *b)
{
    uint32_t i;
    char t[48];
    for (i = 0; i < 23u && a && a[i]; i++) ui.msg[0][i] = a[i];
    ui.msg[0][i] = 0;
    for (i = 0; i < 23u && b && b[i]; i++) ui.msg[1][i] = b[i];
    ui.msg[1][i] = 0;
    ui.msg_until = plat_ms() + 1200u;
    ui.redraw = 1;
    if (ann_on()) { t[0] = 0; cat(t, ui.msg[0]); cat(t, " "); cat(t, ui.msg[1]); ann_say(t, 0, ANN_NOW); }
}
static void note_name(int32_t n, char *b)
{
    static const char NN[] = "C C#D EbE F F#G AbA BbB ";
    int32_t k = n % 12;
    b[0] = NN[2 * k]; b[1] = 0;
    if (NN[2 * k + 1] != ' ') { b[1] = NN[2 * k + 1]; b[2] = 0; }
    { char t[6]; itoa_(n / 12 - 1, t); cat(b, t); }
}

/* ---------------------------------------------------------------- patterns --- */
static void pat_name(int32_t n, char *b)
{
    char t[8];
    b[0] = n < (int32_t)NFACT ? 'A' : 'B'; b[1] = 0;
    n = n < (int32_t)NFACT ? n + 1 : n - (int32_t)NFACT + 1;
    if (n < 10) cat(b, "0");
    itoa_(n, t); cat(b, t);
}
static uint32_t sum32(const uint8_t *p, uint32_t n) { uint32_t s = 0x811C9DC5u; while (n--) s = (s ^ *p++) * 16777619u; return s; }
/* a user pattern: "TRDQ" ("TRDP" before 0.4, elsewhere in the flash), its packed length, a sum, the bytes */
static uint32_t user_len(uint32_t s)
{
    const uint8_t *d = plat_data(USER_AT(s));
    uint32_t n, c;
    if (!d || d[0] != 'T' || d[1] != 'R' || d[2] != 'D' || d[3] != 'Q') return 0;
    n = (uint32_t)d[4] | (uint32_t)d[5] << 8;
    c = (uint32_t)d[8] | (uint32_t)d[9] << 8 | (uint32_t)d[10] << 16 | (uint32_t)d[11] << 24;
    return n && n <= (USER_BEHIND(s) ? HALF - 12u : 4084u) && sum32(d + 12, n) == c ? n : 0;
}
static int pat_read(int32_t n, pat_t *p)
{
    uint32_t k;
    if (n < (int32_t)NFACT) return pat_unpack(FACT_DATA + FACT[n], FACT[n + 1] - FACT[n], p);
    if ((k = user_len((uint32_t)n - NFACT)) != 0) { pat_unpack(plat_data(USER_AT((uint32_t)n - NFACT)) + 12, k, p); eng_sane(p); return 0; }
    eng_defaults(p);
    return -1;
}
static int next_cb(pat_t *p)             /* the audio interrupt, at a pattern's end */
{
    uint32_t i, n = (uint32_t)sizeof(pat_t) / 4u;
    const uint32_t *a = (const uint32_t *)(const void *)&P_next;
    uint32_t *b = (uint32_t *)(void *)p;
    if (!next_ready) return 0;
    for (i = 0; i < n; i++) b[i] = a[i];
    next_ready = 0; came = 1;
    return 1;
}
static void pat_take(void)               /* now */
{
    uint32_t f = plat_lock();
    next_ready = 0;
    P = P_next;
    came = 1;
    plat_unlock(f);
    { uint32_t i, k; for (i = 0; i < 16u; i++) for (k = 0; k < NQ; k++) if (k < 28u) eng_set(i, k, P.q[i][k]); for (i = 0; i < 3u; i++) for (k = 0; k < 4u; k++) eng_set_fx(i, k, ((const uint8_t *)&P.fx[i])[k]); }
}
static void pat_ask(int32_t n)           /* at the pattern's end, or now when nothing plays */
{
    ui.want = n;
    next_ready = 0;
    pat_read(n, &P_next);
    if (eng_playing()) next_ready = 1; else pat_take();
    ui.redraw = 1;
}
static uint8_t secbuf[4096] PLAT_POOL;
static int pat_save(uint32_t s)
{
    uint32_t sec = USER_AT(s) & ~4095u, i, n, c, mate = USER_FRONT(s) ? s + 7u : USER_BEHIND(s) ? s - 7u : s, room = 4084u, from = USER_BEHIND(s) ? HALF : 0u;
    uint8_t *b = secbuf + from;
    scratch = P;
    pat_trim(&scratch);
    for (i = 0; i < 4096u; i++) secbuf[i] = 0xFF;
    if (USER_BEHIND(s)) { room = HALF - 12u; if (user_len(mate) > HALF - 12u) return -3; }      /* the one before it reaches into this half */
    n = pat_pack(&scratch, b + 12, room);
    if (!n) return -2;
    if (mate != s && user_len(mate)) {   /* the sector's other pattern stays */
        const uint8_t *d = plat_data(USER_AT(mate));
        uint8_t *m = secbuf + (HALF - from);
        if (USER_FRONT(s) && n > HALF - 12u) return -3;
        for (i = 0; i < user_len(mate) + 12u; i++) m[i] = d[i];
    }
    c = sum32(b + 12, n);
    b[0] = 'T'; b[1] = 'R'; b[2] = 'D'; b[3] = 'Q'; b[4] = (uint8_t)n; b[5] = (uint8_t)(n >> 8); b[6] = b[7] = 0;
    for (i = 0; i < 4u; i++) b[8u + i] = (uint8_t)(c >> (8u * i));
    if (plat_data_erase(sec)) return -1;
    for (i = 0; i < 4096u; i += 256u) {
        for (c = 0; c < 256u && secbuf[i + c] == 0xFFu; c++) {}
        if (c < 256u && plat_data_write(sec + i, secbuf + i, 256u)) return -1;
    }
    return user_len(s) == n ? 0 : -1;
}
static int save_to(uint32_t s)
{
    char t[8];
    int r = pat_save(s);
    pat_name((int32_t)(s + NFACT), t);
    if (r == 0) { ui.pat = ui.want = (int32_t)(s + NFACT); ui.dirty = 0; orig = P; app_say("SAVED", t); }
    else app_say("NOT SAVED", r == -3 ? "TOO LONG FOR IT" : r == -2 ? "TOO MUCH MOTION" : "FLASH ERROR");
    return r;
}
/* a song: the next pattern is put ready while one plays */
static void song_go(int first)
{
    uint32_t s = ui.song - 1u, p = first ? 0u : ui.songpos + 1u;
    if (!ui.song) return;
    if (p >= SONGLEN || song.s[s][p].pat == 255u) p = 0;
    if (song.s[s][p].pat == 255u) return;
    ui.want = song.s[s][p].pat;
    if (ui.want >= (int32_t)NPAT) ui.want = 0;
    next_ready = 0;
    pat_read(ui.want, &P_next);
    ui.songpos = (uint8_t)p;
    if (first && !eng_playing()) pat_take(); else next_ready = 1;
}

/* ------------------------------------------------------------- values --- */
static void prm_range(uint32_t k, int32_t *lo, int32_t *hi)
{
    uint32_t i = k & 0xFFu;
    *lo = 0; *hi = 127;
    if ((k & 0xF00u) == K_Q) {
        switch (i) {
        case Q_WAVE: *hi = part < (int)NDR ? 206 : (int32_t)osc_waves(P.q[part < NPT ? part : (uint8_t)S1][Q_OSC]) - 1; break;
        case Q_SND: *lo = 1; *hi = (int32_t)NSOUND; break;
        case Q_PITCH: case Q_PAN: case Q_MDEP: case Q_EGI: case Q_TUNE: *lo = 1; break;
        case Q_AMPEG: case Q_ROLL: case Q_SEND: case Q_MSYNC: case Q_SWING: case Q_ACC: *hi = 1; break;
        case Q_FX: case Q_MOT: *hi = 2; break;
        case Q_MTYPE: *hi = 4; break;
        case Q_MDST: *hi = 5; break;
        case Q_OSC: *hi = NOSC - 1; break;
        case Q_FTYPE: *hi = 3; break;
        case Q_ED2: { uint32_t o = P.q[part < NPT ? part : S1][Q_OSC]; if (o <= OSC_CROSS && o != OSC_SYNC && o != OSC_CHORD) *lo = 1; if (o == OSC_WS || o == OSC_FORM || o == OSC_NOISE) *lo = 1; break; }
        default: break;
        }
    } else if ((k & 0xF00u) == K_FX) {
        if ((i & 3u) == 0u) *hi = NFX - 1; else if ((i & 3u) == 3u) *hi = 1;
        else if ((P.fx[i >> 2].type == FX_PITCH && (i & 3u) == 1u) || P.fx[i >> 2].type == FX_EQ || (P.fx[i >> 2].type == FX_TALK && (i & 3u) == 2u)) *lo = 1;
    } else switch (i) {
        case G_BPM: *lo = 200; *hi = 3000; break;
        case G_SWING: *lo = 50; *hi = 75; break;
        case G_LEN: *lo = 1; *hi = 8; break;
        case G_LAST: *lo = 1; *hi = P.beat >= BT_8T ? 12 : 16; break;
        case G_BEAT: case G_CHAIN: *hi = 3; break;
        case G_ROLL: *lo = 2; *hi = 4; break;
        case G_SCALE: *hi = 30; break;
        case G_CENTRE: *lo = 12; *hi = 115; break;
        case G_LPF: case G_CLK: case G_REV: case G_ROOM: *hi = 1; break;
        case G_SPK: case G_VOICE: *hi = 2; break;
        case G_SONG: *hi = (int32_t)NSONG; break;
        case G_TRANS: *lo = -24; *hi = 24; break;
        default: break;
    }
}
static int32_t prm_get(const pat_t *p, uint32_t k)
{
    uint32_t i = k & 0xFFu;
    if ((k & 0xF00u) == K_Q) return p->q[part][i];
    if ((k & 0xF00u) == K_FX) return ((const uint8_t *)&p->fx[i >> 2])[i & 3u];
    switch (i) {
    case G_BPM: return p->bpm10;
    case G_SWING: return p->swing;
    case G_LEN: return p->len;
    case G_LAST: return p->last;
    case G_BEAT: return p->beat;
    case G_ROLL: return p->roll;
    case G_SCALE: return p->scale;
    case G_CENTRE: return p->centre;
    case G_CHAIN: return p->chain;
    case G_LPF: return p->lpf12;
    case G_TUBE: return eng_tube;
    case G_SPK: return set.speaker;
    case G_CLK: return set.sync_out;
    case G_VEL: return set.vel;
    case G_SONG: return ui.song;
    case G_REV: return set.arp_rev;
    case G_VOICE: return set.voice;
    case G_ROOM: return set.room;
    default: return ui.trans;
    }
}
static uint32_t prm_byte(uint32_t k)     /* its place in the pattern; 3FFF: not there */
{
    uint32_t i = k & 0xFFu;
    static const uint16_t G[] = {offsetof(pat_t, bpm10), offsetof(pat_t, swing), offsetof(pat_t, len), offsetof(pat_t, last), offsetof(pat_t, beat), offsetof(pat_t, roll),
                                 offsetof(pat_t, scale), offsetof(pat_t, centre), offsetof(pat_t, chain), offsetof(pat_t, lpf12)};
    if ((k & 0xF00u) == K_Q) return (uint32_t)offsetof(pat_t, q) + part * NQ + i;
    if ((k & 0xF00u) == K_FX) return (uint32_t)offsetof(pat_t, fx) + i;
    if ((k & 0xF00u) == K_G && i < 10u) return G[i];
    return i == G_TUBE && k ? 0x3FFEu : 0x3FFFu;
}
static void len_fix(void) { if (P.last > (P.beat >= BT_8T ? 12u : 16u)) P.last = 12; if (ui.bar >= P.len) ui.bar = (uint8_t)(P.len - 1u); }
static void transpose(int32_t d)         /* every synth part's notes */
{
    uint32_t i, k;
    for (i = 0; i < NSY; i++) for (k = 0; k < NSTEP; k++) if (P.note[i][k]) P.note[i][k] = (uint8_t)clamp(P.note[i][k] + d, 1, 127);
}
static void set_store(void);
static void sound_set(uint32_t p, uint32_t n)                    /* a whole sound into a synth part; it stays as loud beside the others as the last one */
{
    uint32_t i, was = P.q[p][Q_SND], lv = P.q[p][Q_LEVEL];
    const uint32_t L = sizeof SOUND_Q - 1u;
    if (p < NDR || p >= NPT || n < 1u || n > NSOUND) return;
    for (i = 0; i < L; i++) eng_set(p, SOUND_Q[i], SOUND[n - 1u].v[i]);
    if (was >= 1u && was <= NSOUND) lv = lv * SOUND[n - 1u].v[L] / (SOUND[was - 1u].v[L] ? SOUND[was - 1u].v[L] : 1u); else lv = SOUND[n - 1u].v[L] * 3u / 4u;
    eng_set(p, Q_LEVEL, lv > 127u ? 127u : lv < 12u ? 12u : lv);
    P.q[p][Q_SND] = (uint8_t)n;
}
static void prm_set(uint32_t k, int32_t v)
{
    uint32_t i = k & 0xFFu;
    if (k == Q(SND)) { sound_set(part, (uint32_t)v); ui.dirty = 1; return; }
    if ((k & 0xF00u) == K_Q) {
        if (i == Q_OSC && part >= NDR && part < NPT) {
            eng_osc_defaults(part, (uint32_t)v);
            eng_set(part, Q_WAVE, P.q[part][Q_WAVE]); eng_set(part, Q_ED1, P.q[part][Q_ED1]); eng_set(part, Q_ED2, P.q[part][Q_ED2]);
        }
        eng_set(part, i, (uint32_t)v);
        ui.dirty = 1;
        return;
    }
    if ((k & 0xF00u) == K_FX) { eng_set_fx(i >> 2, i & 3u, (uint32_t)v); ui.dirty = 1; return; }
    ui.dirty = 1;
    switch (i) {
    case G_BPM: P.bpm10 = (uint16_t)v; break;
    case G_SWING: P.swing = (uint8_t)v; break;
    case G_LEN: P.len = (uint8_t)v; len_fix(); break;
    case G_LAST: P.last = (uint8_t)v; break;
    case G_BEAT: P.beat = (uint8_t)v; if (v >= BT_8T) P.last = 12; else if (P.last == 12u) P.last = 16; len_fix(); break;
    case G_ROLL: P.roll = (uint8_t)v; break;
    case G_SCALE: P.scale = (uint8_t)v; break;
    case G_CENTRE: P.centre = (uint8_t)v; break;
    case G_CHAIN: P.chain = (uint8_t)v; break;
    case G_LPF: P.lpf12 = (uint8_t)v; break;
    case G_TUBE: eng_tube = set.tube = (uint8_t)v; ui.held_t = plat_ms(); break;
    case G_SPK: set.speaker = (uint8_t)v; set_store(); break;
    case G_CLK: set.sync_out = (uint8_t)v; set_store(); break;
    case G_VEL: set.vel = (uint8_t)v; set_store(); break;
    case G_REV: set.arp_rev = (uint8_t)v; set_store(); break;
    case G_VOICE: set.voice = (uint8_t)v; set_store(); break;
    case G_ROOM: set.room = (uint8_t)v; set_store(); break;
    case G_SONG: ui.song = (uint8_t)v; ui.songpos = 0; if (v) song_go(1); break;
    case G_TRANS: transpose(v - ui.trans); ui.trans = v; break;
    default: break;
    }
}
static void osc_ed_text(uint32_t o, uint32_t e, int32_t v, char *b)
{
    b[0] = 0;
    if (o == OSC_CHORD) { if (!e) cat(b, CHORD_NM[(v >> 3) & 15]); else sgn(v * 7 / 128 - 3, b); }
    else if ((o == OSC_VPM && e) || o == OSC_ADD) { int32_t q = v + 1; itoa_(q / 4, b); cat(b, &".00\0.25\0.50\0.75"[5 * (q & 3) - (q & 3)]); }
    else if (e && (o == OSC_SYNC || o == OSC_COMB || o == OSC_PCMC || o == OSC_PCMW || o == OSC_AUD)) itoa_(v, b);
    else if (e) sgn(v - 64, b);
    else itoa_(v, b);
}
static void prm_text(uint32_t k, int32_t v, char *b)
{
    static const char *const ON[2] = {"OFF", "ON"}, *const MT[5] = {"SAW", "SQUARE", "TRI", "S&H", "EG"}, *const MDS[6] = {"PITCH", "EDIT 1", "EDIT 2", "CUTOFF", "AMP", "PAN"},
        *const FT[4] = {"LPF", "HPF", "BPF", "BPF+"}, *const MO[3] = {"OFF", "SMOOTH", "TRIG HLD"}, *const BT[4] = {"16", "32", "8 TRI", "16 TRI"}, *const CH[4] = {"OFF", "1>2", "2>3", "1>2>3"},
        *const SP[3] = {"AUTO", "ON", "OFF"};
    uint32_t i = k & 0xFFu;
    b[0] = 0;
    if ((k & 0xF00u) == K_Q) {
        switch (i) {
        case Q_WAVE: if (part < NDR) cat(b, DRUM_NAME[v < 207 ? v : 0]); else osc_wave_name(P.q[part][Q_OSC], (uint32_t)v, b); break;
        case Q_SND: cat(b, v >= 1 && v <= (int32_t)NSOUND ? SOUND[v - 1].name : "---"); break;
        case Q_PITCH: case Q_MDEP: case Q_EGI: sgn(v - 64, b); break;
        case Q_TUNE: sgn((v - 64) * 50 / 63, b); break;
        case Q_PAN: if (v == 64) cat(b, "C"); else { b[0] = v < 64 ? 'L' : 'R'; itoa_(v < 64 ? 64 - v : v - 64, b + 1); } break;
        case Q_AMPEG: cat(b, v ? "DECAY" : "GATE"); break;
        case Q_ROLL: case Q_SEND: case Q_MSYNC: case Q_SWING: case Q_ACC: cat(b, ON[v & 1]); break;
        case Q_FX: cat(b, "FX"); itoa_(v + 1, b + 2); break;
        case Q_MOT: cat(b, MO[v]); break;
        case Q_MTYPE: cat(b, MT[v]); break;
        case Q_MDST: cat(b, MDS[v]); break;
        case Q_OSC: cat(b, OSC_NM[v]); break;
        case Q_FTYPE: cat(b, FT[v]); break;
        case Q_MSPD: if (P.q[part][Q_MSYNC]) cat(b, SYNC_NAME[v * 18 / 128]); else itoa_(v, b); break;
        case Q_ED1: case Q_ED2: osc_ed_text(P.q[part][Q_OSC], i == Q_ED2, v, b); break;
        default: itoa_(v, b); break;
        }
        return;
    }
    if ((k & 0xF00u) == K_FX) {
        uint32_t t = P.fx[i >> 2].type, e = i & 3u;
        if (e == 0) cat(b, FX_NM[v]);
        else if (e == 3u) cat(b, ON[v & 1]);
        else if (e == 1u && (t == FX_BPMD || t == FX_MDLY)) { extern const char *const DLY_NAME[]; cat(b, DLY_NAME[clamp(v * 18 / 128, 0, 17)]); }
        else if (t == FX_EQ || (t == FX_TALK && e == 2u)) sgn(v - 64, b);
        else if (t == FX_PITCH && e == 1u) sgn((v - 64) * 2400 / 63, b);
        else itoa_(v, b);
        return;
    }
    switch (i) {
    case G_BPM: itoa_(v / 10, b); { char t[4] = {'.', (char)('0' + v % 10), 0, 0}; cat(b, t); } break;
    case G_SWING: itoa_(v, b); cat(b, "%"); break;
    case G_BEAT: cat(b, BT[v & 3]); break;
    case G_SCALE: cat(b, SCALE_NAME[v]); break;
    case G_CENTRE: note_name(v, b); break;
    case G_CHAIN: cat(b, CH[v & 3]); break;
    case G_LPF: cat(b, v ? "12 dB" : "24 dB"); break;
    case G_SPK: cat(b, SP[v]); break;
    case G_VOICE: cat(b, v == 1 ? "SPEAKER" : v == 2 ? "FLAT" : "AUTO"); break;
    case G_CLK: cat(b, ON[v & 1]); break;
    case G_VEL: if (v) itoa_(v, b); else cat(b, "TOUCH"); break;
    case G_SONG: if (v) itoa_(v, b); else cat(b, "OFF"); break;
    case G_REV: cat(b, v ? "REVERSE" : "NORMAL"); break;
    case G_ROOM: cat(b, v ? "OFF" : "ON"); break;
    case G_TRANS: sgn(v, b); break;
    default: itoa_(v, b); break;
    }
}
static const char *prm_name(uint32_t k)
{
    static const char *const N[NQ] = {"WAVE", "PITCH", "EG TIME", "PAN", "LEVEL", "AMP EG", "ROLL", "FX SEND", "FX SEL", "SPEED", "DEPTH", "TYPE", "DEST", "BPM SYNC", "OSC TYPE", "", "", "TUNE",
                                      "CUTOFF", "EG INT", "RESO", "DRIVE", "FILTER", "SWING", "ACCENT", "MOTION", "GLIDE", "MUTE", "SOUND", "", "", ""};
    static const char *const G[G_NG] = {"BPM", "SWING", "LENGTH", "LAST STP", "BEAT", "ROLL", "SCALE", "CENTRE", "CHAIN", "LPF", "TUBE", "SPEAKER", "CLK OUT", "VELOCITY", "SONG", "ARP CTRL", "TRANSPOS", "VOICED", "FINISH"};
    uint32_t i = k & 0xFFu;
    if (k == Q(WAVE) && part < NDR) return "SOUND";
    if ((k & 0xF00u) == K_Q) { if (i == Q_ED1 || i == Q_ED2) return ED_NM[P.q[part][Q_OSC] & 15u][i == Q_ED2]; return N[i & 31u]; }
    if ((k & 0xF00u) == K_FX) return (i & 3u) == 0 ? "TYPE" : (i & 3u) == 3u ? "MOTION" : FXE[P.fx[i >> 2].type & 15u][(i & 3u) - 1u];
    return i < G_NG ? G[i] : "";
}
static const page_t *page_now(void)
{
    const page_t *t = part >= NDR ? PG_SYN : PG_DRM;
    if (ui.ph) return &PG_PHONE;
    if (ui.sec >= S_FX) return &PG_ALL[SEC_AT[ui.sec] + ui.page[ui.sec]];
    if (part >= NPT) return &PG_ALL[9];
    return &t[SEC_AT[ui.sec] + ui.page[ui.sec]];
}
static int32_t steps_pos(void) { return ui.bar * P.last; }                           /* the first step on the keys */
static struct { uint32_t k, t; } led;    /* what was turned last, here or on the phone */
static void prm_turn(uint32_t n, int32_t e, int fast)
{
    uint32_t k = page_now()->k[n];
    int32_t lo, hi, v;
    if (!k) return;
    prm_range(k, &lo, &hi);
    v = prm_get(&P, k);
    if (k == GG(BPM)) e *= fast ? 1 : 10;
    else if (hi - lo > 40) e *= fast ? 1 : 2;
    if (k == Q(WAVE) || k == GG(SCALE) || k == Q(SND)) e = fast ? e * 10 : e / 2 ? e / 2 : e;
    if (hi - lo <= 16) e = e > 0 ? 1 : -1;
    v = clamp(v + e, lo, hi);
    if (v != prm_get(&P, k)) prm_set(k, v);
    ui.rk = (uint8_t)n; ui.rk_t = plat_ms(); led.k = k; led.t = plat_ms();
    ui.redraw = 1;
}

/* ------------------------------------------------------------------- SysEx --- */
#define FQ 8192u
static uint8_t fq[FQ] PLAT_POOL;
static volatile uint32_t fq_w, fq_r;
static uint32_t fq_at;
static uint8_t fq_in, sx[600];
static uint32_t sxn;
int app_sysex(const uint8_t *p, uint32_t n) { return n > 2u && p[0] == 0x7Du && p[1] == 0x54u && p[2] == 0x52u; }       /* ours, taken byte by byte below */
void app_sysex_byte(uint8_t b)           /* the USB interrupt */
{
    if (b == 0xF0u) { fq_at = fq_w; fq_in = 1; return; }
    if (!fq_in) return;
    if (fq_in == 1u) { if (b != 0x7Du) { fq_in = 0; return; } fq_in = 2; }
    if (fq_at + 1u - fq_r > FQ) { fq_in = 0; return; }                               /* no room: the frame is let go, never half taken */
    fq[fq_at++ % FQ] = b;
    if (b == 0xF7u) { fq_in = 0; fq_w = fq_at; }
}
static int sysex_take(void)
{
    uint32_t r = fq_r, n = 0;
    if (r == fq_w) return 0;
    for (;;) { uint8_t b = fq[r++ % FQ]; if (b == 0xF7u) break; if (n < sizeof sx) sx[n++] = b; }
    fq_r = r;
    sxn = n;
    return 1;
}

/* ------------------------------------------------------------------- phone --- */
static uint32_t phone, ph_sync;          /* the USB session it said hello in; the bytes of a whole pattern sent */
static uint8_t ph_ack, ph_acked, ph_saved, spk_quiet, ph_arp;
#define PH_VER 5u                         /* 5: B24 .. B30 lie elsewhere than before */
static int ph_on(void) { return phone && phone == plat_usb_session(); }
static uint32_t ph_head(uint8_t *f, uint8_t cmd) { f[0] = 0xF0; f[1] = 0x7D; f[2] = 0x54; f[3] = 0x52; f[4] = cmd; return 5; }
static int ph_send(uint8_t *f, uint32_t n) { f[n++] = 0xF7; return plat_sysex_room() >= n + 8u && plat_sysex_send(f, n) == 0; }
static uint32_t ph_put(uint8_t *f, uint32_t n, uint32_t v) { f[n] = (uint8_t)(v >> 7 & 127u); f[n + 1u] = (uint8_t)(v & 127u); return n + 2u; }
static int ph_same(void)
{
    uint32_t i;
    if (ph_sync < sizeof P) return 0;
    for (i = 4; i < sizeof P; i++) if (((const uint8_t *)&P)[i] != told[i]) return 0;
    return 1;
}
static void ph_status(uint32_t now)
{
    static uint8_t last[60];
    static uint32_t at;
    uint8_t f[72];
    uint32_t n = ph_head(f, 1), i, d = 0, lv;
    int same = ph_same();
    f[n++] = (uint8_t)((eng_playing() ? 1u : 0u) | (eng_rec ? 2u : 0u) | (ui.dirty ? 4u : 0u) | (eng_ext() ? 8u : 0u) | (same ? 16u : 0u) | (spk_quiet ? 32u : 0u) | (ui.steps ? 64u : 0u));
    f[n++] = (uint8_t)(eng_step() & 127);
    n = ph_put(f, n, (uint32_t)ui.pat); n = ph_put(f, n, (uint32_t)ui.want);
    eng_level(&lv);
    n = ph_put(f, n, lv); n = ph_put(f, n, eng_mute); n = ph_put(f, n, eng_solo);
    f[n++] = eng_tube; f[n++] = part; f[n++] = PH_VER; f[n++] = ph_saved; f[n++] = ui.song; f[n++] = ui.songpos & 127u; f[n++] = (uint8_t)(eng_bar_wrap() & 127);
    for (i = 0; i < 4u; i++) { uint32_t k = ui.saving ? 0 : page_now()->k[i]; n = ph_put(f, n, k ? prm_byte(k) : 0x3FFFu); }
    {
        static uint32_t sum;
        if (same) for (sum = 7, i = 4; i < sizeof P; i++) sum = sum * 31u + ((const uint8_t *)&P)[i];
        n = ph_put(f, n, sum);
    }
    f[n++] = (uint8_t)(plat_cpu_pct() & 127u); f[n++] = ui.trans + 64;
    f[n++] = NFACT; f[n++] = NUSER;
    for (i = 5; i < n - 4u; i++) if (f[i] != last[i - 5u]) d = 1;
    if (now - at < (d ? 25u : 400u)) return;
    for (i = 5; i < n; i++) last[i - 5u] = f[i];
    if (ph_send(f, n)) at = now;
}
static void ph_run(uint32_t from, uint32_t n)                    /* pattern bytes: seven at a time, their top bits before them */
{
    uint8_t f[220];
    uint32_t k = ph_head(f, 4), i, j;
    const uint8_t *b = (const uint8_t *)&P;
    k = ph_put(f, k, from); f[k++] = (uint8_t)n;
    for (i = 0; i < n; i += 7u) {
        uint32_t h = k++, top = 0;
        for (j = 0; j < 7u && i + j < n; j++) { uint8_t v = b[from + i + j]; top |= (uint32_t)(v >> 7) << j; f[k++] = v & 127u; told[from + i + j] = v; }
        f[h] = (uint8_t)top;
    }
    if (!ph_send(f, k)) for (i = 0; i < n; i++) told[from + i] = (uint8_t)~b[from + i];           /* next time */
}
static void phone_tick(uint32_t now)
{
    uint32_t i, k, m;
    const uint8_t *b = (const uint8_t *)&P;
    if (!ph_on()) return;
    if (ph_ack != ph_acked) { uint8_t f[8]; k = ph_head(f, 3); f[k++] = ph_ack & 127u; if (ph_send(f, k)) ph_acked = ph_ack; }
    ph_status(now);
    for (m = 0; m < 5u && ph_sync < sizeof P; m++) {
        k = (uint32_t)sizeof P - ph_sync;
        if (k > 126u) k = 126;
        if (plat_sysex_room() < 170u) return;
        ph_run(ph_sync, k);
        ph_sync += k;
    }
    if (ph_sync < sizeof P) return;
    for (i = 4, m = 0; i < sizeof P && m < 6u; i++) if (b[i] != told[i]) {
        k = i;
        while (k + 1u < sizeof P && k + 1u - i < 120u && (b[k + 1u] != told[k + 1u] || (k + 2u < sizeof P && b[k + 2u] != told[k + 2u]))) k++;
        if (plat_sysex_room() < 170u) return;
        ph_run(i, k + 1u - i);
        i = k; m++;
    }
}
static uint32_t prm_at(uint32_t o)       /* the panel's name for a pattern byte */
{
    uint32_t q0 = (uint32_t)offsetof(pat_t, q), f0 = (uint32_t)offsetof(pat_t, fx), i;
    if (o >= q0 && o < q0 + 16u * NQ) return K_Q + (o - q0) % NQ;
    if (o >= f0 && o < f0 + 12u) return K_FX + o - f0;
    for (i = 0; i < 10u; i++) if (prm_byte(K_G + i) == o) return K_G + i;
    return 0;
}
static void ph_write(uint32_t o, uint8_t v)
{
    uint32_t q0 = (uint32_t)offsetof(pat_t, q), f0 = (uint32_t)offsetof(pat_t, fx);
    if (o < 4u || o >= sizeof P) return;
    told[o] = v;
    if (o >= q0 && o < q0 + 16u * NQ) eng_set((o - q0) / NQ, (o - q0) % NQ, v);
    else if (o >= f0 && o < f0 + 12u) eng_set_fx((o - f0) >> 2, (o - f0) & 3u, v);
    else ((uint8_t *)&P)[o] = v;
}
static void song_store(void) { (void)plat_store_save(OBJ_SONG, &song, sizeof song); }
static void phone_in(const uint8_t *p, uint32_t n)
{
    uint32_t v = n > 1u ? p[1] : 0u, v2 = n > 2u ? p[1] << 7 | p[2] : 0u, i, j, c, f;
    ph_ack++;
    switch (p[0]) {
    case 0x10: phone = plat_usb_session(); ph_sync = 0; ph_ack = 1; ph_acked = 0; app_say("PHONE", "CONNECTED"); break;
    case 0x11: if (v == 3u) eng_locate(0); else { int on = v == 2u ? !eng_playing() : v == 1u; if (on && ui.song) song_go(1); eng_play(on); if (!on) eng_rec = 0; } break;
    case 0x12: if (n > 2u) { ui.song = 0; pat_ask(clamp((int32_t)v2, 0, (int32_t)NPAT - 1)); } break;
    case 0x13: if (n > 2u && v2 < NUSER && save_to(v2) == 0) ph_saved = (ph_saved + 1u) & 127u; break;
    case 0x15: eng_rec = v & 1u; break;
    case 0x17:                           /* pattern bytes: offset, count, sevens with their top bits */
        if (n < 5u) break;
        c = p[3];
        f = plat_lock();
        for (i = 0, j = 4; i < c && j < n; i += 7u) {
            uint32_t top = p[j++], m;
            for (m = 0; m < 7u && i + m < c && j < n; m++) ph_write(v2 + i + m, (uint8_t)(p[j++] | (top >> m & 1u) << 7));
        }
        plat_unlock(f);
        eng_sane(&P);
        len_fix();
        ui.dirty = 1;
        if (c <= 2u && (led.k = prm_at(v2)) != 0) led.t = plat_ms();
        break;
    case 0x18:                           /* the patterns' names, up to eight at a time */
        if (n > 3u) {
            uint8_t o[112];
            uint32_t k = ph_head(o, 2);
            c = p[3] > 8u ? 8u : p[3];
            if (v2 + c > NPAT) c = NPAT > v2 ? NPAT - v2 : 0;
            k = ph_put(o, k, v2); o[k++] = (uint8_t)c;
            for (i = 0; i < c; i++) {
                int ok = pat_read((int32_t)(v2 + i), &scratch) == 0;
                o[k++] = (uint8_t)ok;
                for (j = 0; j < 8u; j++) o[k++] = ok && scratch.name[j] >= 32 && scratch.name[j] < 127 ? (uint8_t)scratch.name[j] : 32u;
            }
            ph_send(o, k);
        }
        break;
    case 0x19: if (v < 16u && v != part) { part = (uint8_t)v; ui.redraw = 1; } break;
    case 0x1A:                           /* what was touched on the phone's front: its title, then four places in the pattern for the four knobs */
        if (n < 21u) break;
        for (i = 0; i < 12u; i++) ph_nm[i] = p[1u + i] >= 32u && p[1u + i] < 127u ? (char)p[1u + i] : ' ';
        for (i = 12; i && ph_nm[i - 1u] == ' '; i--) { }
        ph_nm[i] = 0;
        for (i = 0; i < 4u; i++) { v = p[13u + 2u * i] << 7 | p[14u + 2u * i]; PG_PHONE.k[i] = (uint16_t)(v == 0x3FFEu ? GG(TUBE) : v == 0x3FFFu ? 0u : prm_at(v)); }
        PG_PHONE.nm = ph_nm; PG_PHONE.g = G_SCOPE; ui.ph = 1; ui.saving = 0; led.k = 0; ui.msg_until = 0;
        break;
    case 0x1D: if (ui.song) break; pat_ask(ui.pat); break;       /* as it was saved */
    case 0x1E: ph_sync = 0; break;
    case 0x20: if (n > 3u) { eng_trig(v, p[2], p[3] ? p[3] : 1u); if (v >= NDR) ui.lastnote = p[2]; } break;
    case 0x21: if (n > 2u) eng_untrig(v, p[2]); break;
    case 0x22: if (n > 3u) { eng_arp(v, p[2], (int32_t)p[3] - 64, set.arp_rev); ph_arp = p[2]; } break;
    case 0x23: if (n > 2u) eng_mute = (uint16_t)v2; break;
    case 0x24: if (n > 2u) eng_solo = (uint16_t)v2; break;
    case 0x25: prm_set(GG(TUBE), (int32_t)v); led.k = GG(TUBE); led.t = plat_ms(); break;
    case 0x26: if (n > 2u) eng_bend(((float)v2 - 8192.0f) * (2.0f / 8192.0f)); break;
    case 0x27: eng_motion_clear(&P, v == 127u ? -1 : (int)v); ui.dirty = 1; break;
    case 0x28: prm_set(GG(SONG), clamp((int32_t)v, 0, (int32_t)NSONG)); break;
    case 0x29:                           /* a song: number, then pattern + 1 (0 the end) and transpose + 64 */
        if (v < NSONG) { for (i = 0; i < SONGLEN; i++) { uint32_t a = 2u + 2u * i; int ok = a + 1u < n && p[a]; song.s[v][i].pat = ok ? (uint8_t)(p[a] - 1u) : 255u; song.s[v][i].tr = ok ? p[a + 1u] : 64u; } song_store(); }
        break;
    case 0x2A:                           /* a song asked for */
        if (v < NSONG) { uint8_t o[160]; uint32_t k = ph_head(o, 5); o[k++] = (uint8_t)v; for (i = 0; i < SONGLEN && song.s[v][i].pat != 255u; i++) { o[k++] = (uint8_t)(song.s[v][i].pat + 1u); o[k++] = song.s[v][i].tr & 127u; } ph_send(o, k); }
        break;
    case 0x2B: prm_set(GG(TRANS), clamp((int32_t)v - 64, -24, 24)); break;
    default: break;
    }
    ui.redraw = 1;
}
static void sysex_do(void) { if (sxn > 3u && sx[0] == 0x7Du && sx[1] == 0x54u && sx[2] == 0x52u) phone_in(sx + 3, sxn - 3u); }

/* -------------------------------------------------------------------- MIDI --- */
/* the original's numbers: synth parts on channels 1..5, drums on 10 */
static uint32_t frames;
static volatile int32_t pc_ask = -1;
static volatile uint32_t clock_out;
static void cc_in(uint32_t ch, uint32_t c, uint32_t v)
{
    static const struct { uint8_t cc, q, n; } C[] = {{14, Q_ED1, 0}, {15, Q_ED2, 0}, {74, Q_CUT, 0}, {71, Q_RES, 0}, {79, Q_EGI, 0}, {84, Q_DRV, 0}, {5, Q_GLIDE, 0}, {10, Q_PAN, 0}, {75, Q_EGT, 0},
        {7, Q_LEVEL, 0}, {89, Q_MSPD, 0}, {90, Q_MDEP, 0}, {86, Q_AMPEG, 2}, {85, Q_ROLL, 2}, {91, Q_SEND, 2}, {82, Q_MSYNC, 2}, {83, Q_FTYPE, 4}, {81, Q_FX, 3}, {80, Q_MOT, 3}, {70, Q_OSC, 16}};
    uint32_t i, p = ch < 5u ? S1 + ch : ch == 9u ? (part < NDR ? part : 0u) : 99u;
    if (c == 1u) return;
    if ((c >= 92u && c <= 95u) || c == 25u || c == 26u) { eng_set_fx(c >= 92u ? (c - 92u) >> 1 : 2u, c >= 92u ? 1u + (c & 1u) : c - 24u, v); return; }
    if (c == 12u || c == 13u || c == 24u) { eng_set_fx(c == 24u ? 2u : c - 12u, 0, v >> 3); return; }
    if (c == 23u) { P.chain = (uint8_t)(v >> 5); return; }
    if (p == 99u) return;
    for (i = 0; i < sizeof C / sizeof C[0]; i++) if (C[i].cc == c) {
        uint32_t x = C[i].n ? v * C[i].n / 128u : v;
        if (c == 80u && x > 2u) x = 2;
        if (c == 87u) x = v >> 4 > 4u ? 4u : v >> 4;
        eng_set(p, C[i].q, x);
        return;
    }
    if (c == 87u) eng_set(p, Q_MTYPE, v >> 4 > 4u ? 4u : v >> 4);
    if (c == 88u) eng_set(p, Q_MDST, v >> 4 > 5u ? 5u : v >> 4);
}
static void midi_in(void)
{
    uint32_t pkt;
    int port;
    static uint32_t quiet;
    while (plat_midi_in(&pkt, &port)) {
        uint32_t st = pkt >> 8 & 0xFFu, d1 = pkt >> 16 & 127u, d2 = pkt >> 24 & 127u, ch = st & 15u;
        if (st >= 0xF8u) {
#ifdef PLAT_HOST
            uint32_t at = frames * 544u;                                             /* the simulator runs faster than the clock on the wall */
#else
            uint32_t at = plat_midi_in_t24();
#endif
            if (st == 0xF8u) { eng_clock(1, at); quiet = frames; } else if (st == 0xFAu) eng_clock(2, at); else if (st == 0xFBu) eng_clock(4, at); else if (st == 0xFCu) eng_clock(3, at);
            continue;
        }
        switch (st & 0xF0u) {
        case 0x90: case 0x80: {
            int on = (st & 0x10u) && d2;
            if (ch < 5u) { if (on) eng_trig(S1 + ch, d1, d2); else eng_untrig(S1 + ch, d1); }
            else if (ch == 9u) { static const uint8_t M[12] = {D1, D3, D2, D4, D2, D3, D6A, D3, D6A, D4, D6B, D4}; uint32_t p = d1 >= 60u && d1 < 69u ? d1 - 60u : d1 == 49u || d1 == 57u ? D7A : d1 == 51u || d1 == 59u ? D7B : M[d1 % 12u]; if (on) eng_trig(p, 60, d2); else eng_untrig(p, 60); }
            break; }
        case 0xB0: cc_in(ch, d1, d2); break;
        case 0xC0: pc_ask = (int32_t)d1; break;
        case 0xE0: eng_bend(((float)(d2 << 7 | d1) - 8192.0f) * (2.0f / 8192.0f)); break;
        default: break;
        }
    }
    if (eng_ext() && !eng_playing() && frames - quiet > 88200u) eng_clock(0, 0);
}
static int32_t cap[2u * APP_BLOCK];
const int32_t *app_usb_capture(const int32_t *lr, uint32_t n) { (void)lr; (void)n; return cap; }
void app_render(int32_t *lr, uint32_t n, uint32_t master_q12)
{
    static float l[APP_BLOCK], r[APP_BLOCK], ck, gain;
    static out_t out;
    static uint8_t was;
    int vo;
    uint32_t i, on = (uint32_t)eng_playing();
    float want = (float)master_q12 * (1.0f / 4096.0f) * 7600000.0f, full = 7600000.0f, dg;
    midi_in();
    eng_dry = set.room;
    eng_render(l, r, n);
    frames += n;
    vo = !spk_quiet && (set.voice == 1u || (set.voice == 0u && plat_headphones() != 1));
    dg = (want - gain) * (1.0f / (float)n);
    out_run(&out, l, r, n, 1.0f);        /* the engine leaves the room (engine.c ROOM) */
    for (i = 0; i < n; i++) { cap[2u * i] = (int32_t)(l[i] * full); cap[2u * i + 1u] = (int32_t)(r[i] * full); }  /* the cable gets the sound even while the speaker rests, and never the speaker's voicing */
    spk_run(l, r, n, vo);
    for (i = 0; i < n; i++) { gain += dg; lr[2u * i] = spk_quiet ? 0 : (int32_t)(l[i] * gain); lr[2u * i + 1u] = spk_quiet ? 0 : (int32_t)(r[i] * gain); }
    if (set.sync_out && !eng_ext()) {
        if (on != was) { plat_midi_send(0x0Fu | (on ? 0xFAu : 0xFCu) << 8, TO_USB); ck = 0; }
        ck += (float)n * (float)P.bpm10 * (24.0f / (10.0f * 60.0f * 44100.0f));
        while (ck >= 1.0f) { ck -= 1.0f; plat_midi_send(0x0Fu | 0xF8u << 8, TO_USB); }
    }
    was = (uint8_t)on;
    eng_share();
}
void app_panic(void) { eng_play(0); eng_reset(); }

/* ------------------------------------------------------------------- input --- */
static int cpu2_go(void (*fn)(uint32_t), uint32_t a) { return plat_cpu2_run(fn, a); }
static const uint8_t WK[16] = PLAT_WHITE_KEYS, BK[11] = PLAT_BLACK_KEYS;
static void set_store(void) { (void)plat_store_save(OBJ_SETTINGS, &set, sizeof set); }
static void part_to(uint32_t p) { if (ui.ph && (part < NDR) != ((p & 15u) < NDR)) ui.ph = 0; part = (uint8_t)(p & 15u); app_say("PART", PART_NM[part]); }
static uint8_t *trig_row(void) { return part < NDR ? P.trig[part] : part >= NPT ? P.trig[9u + part - NPT] : 0; }
static int step_on(uint32_t s) { uint8_t *t = trig_row(); return t ? t[s >> 3] >> (s & 7u) & 1 : P.note[part - NDR][s] != 0; }
static void step_flip(uint32_t s)
{
    uint8_t *t = trig_row();
    if (t) t[s >> 3] ^= (uint8_t)(1u << (s & 7u));
    else if (P.note[part - NDR][s]) P.note[part - NDR][s] = 0;
    else { P.note[part - NDR][s] = ui.lastnote; P.gate[part - NDR][s] = 3; }
    ui.dirty = 1;
}
static void step_turn(uint32_t k, int32_t e)                     /* a step held, or the one last touched: note, gate */
{
    uint32_t s = (ui.kstep ? ui.kstep : 1u) - 1u;
    if (part < NDR || part >= NPT || !ui.kstep) { prm_turn(k, e, 0); return; }
    ui.kedit = 1;
    if (!P.note[part - NDR][s]) step_flip(s);
    if (k == 0) { P.note[part - NDR][s] = (uint8_t)clamp(P.note[part - NDR][s] + e, 1, 127); ui.lastnote = P.note[part - NDR][s]; }
    if (k == 1u) P.gate[part - NDR][s] = (uint8_t)clamp(P.gate[part - NDR][s] + e, 1, 128);
    if (k == 2u) P.note[part - NDR][s] = (uint8_t)clamp(P.note[part - NDR][s] + 12 * (e > 0 ? 1 : -1), 1, 127);
    if (k == 3u) { uint32_t b = 1u << (s & 7u); if (e > 0) P.trig[10][s >> 3] |= (uint8_t)b; else P.trig[10][s >> 3] &= (uint8_t)~b; }
    ui.dirty = 1; ui.redraw = 1;
}
static void section(uint32_t s)
{
    if (ui.ph) ui.ph = 0;                /* back to its own pages, where they were */
    else if (ui.sec == s) ui.page[s] = (uint8_t)((ui.page[s] + 1u) % SEC_N[s]);
    ui.sec = (uint8_t)s;
    ui.redraw = 1;
}
static void save_press(void)
{
    if (!ui.saving) {
        ui.saving = 1; ui.name_at = 0;
        if (ui.pat >= (int32_t)NFACT) ui.slot = ui.pat - (int32_t)NFACT;
        else { ui.slot = 0; while (ui.slot < (int32_t)NUSER - 1 && user_len((uint32_t)ui.slot)) ui.slot++; }
    } else { ui.saving = 0; save_to((uint32_t)ui.slot); }
    ui.redraw = 1;
}
static void press(uint32_t k, int shift)
{
    char t[16];
    if (ui.saving && k != B_SAVE) { ui.saving = 0; ui.redraw = 1; return; }
    switch (k) {
    case B_HOME: section(S_HOME); break;
    case B_ENV: section(S_ENV); break;
    case B_LFO: section(S_LFO); break;
    case B_EDIT: section(S_EDIT); break;
    case B_FX: section(S_FX); break;
    case B_GLO: section(S_GLO); break;
    case B_SEQ: ui.steps = !ui.steps; ui.arp = 0; ui.kstep = 0; app_say("KEYS", ui.steps ? "STEPS" : part < NDR ? "PADS" : "KEYBOARD"); break;
    case B_ARP: ui.arp = !ui.arp; if (!ui.arp) eng_arp(part, 0, 0, set.arp_rev); app_say("ARPEGGIO", ui.arp ? "ON THE KEYS" : "OFF"); break;
    case B_PLAY:
        if (shift) { eng_locate(0); break; }
        if (eng_playing()) { eng_play(0); eng_rec = 0; } else { if (ui.song) song_go(1); eng_play(1); }
        break;
    case B_REC:
        if (shift) { eng_motion_clear(&P, part); ui.dirty = 1; app_say("MOTION ERASED", PART_NM[part]); break; }
        eng_rec = !eng_rec; ui.dirty |= eng_rec;
        app_say("RECORD", eng_rec ? "ON" : "OFF");
        break;
    case B_OCTDN: case B_OCTUP: {
        int32_t d = k == B_OCTUP ? 1 : -1;
        if (ui.steps) { ui.bar = (uint8_t)clamp(ui.bar + d, 0, P.len - 1); t[0] = 0; itoa_(ui.bar + 1, t); app_say("BAR", t); }
        else { ui.oct = (int8_t)clamp(ui.oct + d, -3, 4); sgn(ui.oct, t); app_say("OCTAVE", t); }
        break; }
    case B_SAVE:
        if (shift) { ui.sel_used = 1; pat_ask(ui.pat); app_say("AS SAVED", ""); } else save_press();
        break;
    default: break;
    }
    ui.redraw = 1;
}
static void key(uint32_t k, int down)
{
    uint32_t i, w = 99, b = 99;
    for (i = 0; i < 16u; i++) if (WK[i] == k) w = i;
    for (i = 0; i < 11u; i++) if (BK[i] == k) b = i;
    ui.redraw = 1;
    if (!down && ui.kon[k]) { eng_untrig(ui.kpart[k], ui.knote[k]); if (ui.kpart[k] >= NDR) plat_midi_send(0x08u | (0x80u | (ui.kpart[k] - NDR)) << 8 | (uint32_t)ui.knote[k] << 16, TO_USB); ui.kon[k] = 0; return; }
    if (plat_buttons() >> B_SEL & 1u) {  /* SEL held: whites 1..14 mute that part */
        if (down && w < NPT) { eng_mute ^= (uint16_t)(1u << w); ui.sel_used = 1; app_say(eng_mute >> w & 1u ? "MUTED" : "ON", PART_NM[w]); }
        return;
    }
    if (ui.arp) {                        /* whites: along the slider (a drum: the ribbon); blacks still play notes to hold */
        if (w < 16u) { if (down) ui.held_t = k + 1000u; else if (ui.held_t == k + 1000u) ui.held_t = 0; return; }
    }
    if (ui.steps) {
        if (w < 16u) {
            uint32_t s = (uint32_t)steps_pos() + w;
            if (w >= P.last) return;
            if (down) { ui.kstep = (uint8_t)(s + 1u); ui.kedit = 0; }
            else if (ui.kstep == s + 1u) { if (!ui.kedit) step_flip(s); ui.kstep = 0; }
        } else if (down) {
            if (b < NDR) part_to(b);
            else if (b == 9u) part_to(part >= NDR && part < S5 ? part + 1u : S1);
            else part_to(part == P_DACC ? P_SACC : P_DACC);
        }
        return;
    }
    if (down) {
        uint32_t v = set.vel ? set.vel : touch_vel(k), p = part;
        int32_t n = 41 + (int32_t)k + 12 * ui.oct;
        if (!v) v = 1;
        if (p < NDR || p >= NPT) { if (w >= NDR) return; p = w; n = 60; if (ui.ph && part >= NPT) ui.ph = 0; part = (uint8_t)w; }
        n = clamp(n, 1, 127);
        ui.kpart[k] = (uint8_t)p; ui.knote[k] = (uint8_t)n; ui.kon[k] = 1;
        eng_trig(p, (uint32_t)n, v);
        if (p >= NDR) { ui.lastnote = (uint8_t)n; plat_midi_send(0x09u | (0x90u | (p - NDR)) << 8 | (uint32_t)n << 16 | v << 24, TO_USB); }
        if (eng_rec && eng_playing()) ui.dirty = 1;
    }
}
static void arp_keys(void)               /* the key: where on the slider; how hard it leans: the ribbon */
{
    static uint8_t on;
    uint32_t i, w = 99;
    if (ui.arp && ui.held_t >= 1000u && ui.held_t < 1100u) for (i = 0; i < 16u; i++) if (WK[i] == ui.held_t - 1000u) w = i;
    if (w < 16u && part < NPT) {
        uint32_t k = WK[w], pr = touch_pressure(k);
        if (part < NDR) eng_arp(part, 1u + w * 8u, 0, 0);
        else eng_arp(part, 34u + pr * 90u / 127u, (int32_t)w * 5 - 35, 0);
        on = 1;
    } else if (on) { on = 0; if (!ph_arp) eng_arp(part, 0, 0, 0); }
}
static void lights(uint32_t btn)
{
    uint32_t b = btn & ~(1u << B_PLAY), k = 0, dk = 0, i, on = 0, lv;
    static const uint8_t SB[NSEC] = {B_HOME, B_ENV, B_LFO, B_EDIT, B_FX, B_GLO};
    int32_t st = eng_step();
    eng_level(&lv);
    if (btn >> B_SEL & 1u) { for (i = 0; i < NPT; i++) if (!(eng_mute >> i & 1u)) dk |= 1u << WK[i]; }
    else if (ui.arp) for (i = 0; i < 16u; i++) dk |= 1u << WK[i];
    else if (ui.steps) {
        for (i = 0; i < 16u && i < P.last; i++) {
            uint32_t s = (uint32_t)steps_pos() + i;
            int x = step_on(s);
            if (eng_playing() && st == (int32_t)s) x = !x;
            if (x) k |= 1u << WK[i]; else dk |= 1u << WK[i];
        }
        for (i = 0; i < NDR; i++) if (lv >> i & 1u) dk |= 1u << BK[i];
        if (part < NDR) k |= 1u << BK[part]; else k |= 1u << BK[part < NPT ? 9 : 10];
    } else {
        for (i = 0; i < NKEYS; i++) if (ui.kon[i]) k |= 1u << i;
        if (part < NDR) for (i = 0; i < NDR; i++) { if (lv >> i & 1u) k |= 1u << WK[i]; else dk |= 1u << WK[i]; }
    }
    if (!ui.ph) b |= 1u << SB[ui.sec];
    if (ui.steps) b |= 1u << B_SEQ;
    if (ui.arp) b |= 1u << B_ARP;
    if (ui.dirty || ui.saving) b |= 1u << B_SAVE;
    if (eng_rec) b |= 1u << B_REC;
    if (eng_playing()) on = (st & 3) == 0 ? LED_PLAY_GREEN : 0;
    plat_lights(b | on, k, 0x3FFFu & ~b, dk, 1);
}
static void input(void)
{
    uint32_t keys, btn = plat_buttons(), k, sh = btn >> B_SEL & 1u, ch;
    int32_t e;
    touch_poll();
    keys = touch_keys();
    ch = keys ^ ui.keys;
    ui.keys = keys;
    for (k = 0; k < NKEYS; k++) if (ch >> k & 1u) key(k, (int)(keys >> k & 1u));
    for (k = 0; k < NB; k++) if ((btn & 1u << k) && !(ui.btn & 1u << k) && k != B_SEL) press(k, (int)sh);
    if (btn != ui.btn) ui.redraw = 1;
    ui.btn = btn;
    arp_keys();
    if ((e = plat_enc(EN_PRESET)) != 0) {
        if (ui.saving) ui.slot = clamp(ui.slot + e, 0, (int32_t)NUSER - 1);
        else { ui.song = 0; pat_ask(clamp(ui.want + e * (sh ? 8 : 1), 0, (int32_t)NPAT - 1)); }
        ui.redraw = 1;
    }
    if ((e = plat_enc(EN_ALGO)) != 0) {  /* TUBE GAIN; with SEL the tempo */
        uint32_t g = sh ? GG(BPM) : GG(TUBE);
        int32_t lo, hi;
        prm_range(g, &lo, &hi);
        prm_set(g, clamp(prm_get(&P, g) + e * (sh ? 10 : 3), lo, hi));
        led.k = g; led.t = plat_ms(); ui.redraw = 1;
    }
    if ((e = plat_enc(EN_SELECT)) != 0) part_to((uint32_t)(part + 16 + (e > 0 ? 1 : -1)));
    for (k = 0; k < 4u; k++) if ((e = plat_enc((int)(EN_K1 + k))) != 0) {
        if (ui.saving) {
            if (k == 0) ui.name_at = (uint8_t)clamp(ui.name_at + e, 0, 7);
            if (k == 1u) P.name[ui.name_at] = (char)clamp(clamp(P.name[ui.name_at], 32, 122) + e, 32, 122);
            ui.redraw = 1;
        } else if (ui.steps && ui.kstep) step_turn(k, e);
        else prm_turn(k, e, (int)sh);
    }
    lights(btn);
}
void app_input_only(void) { input(); }
#include "screen.h"

void app_splash(void) { draw_intro(0); }                /* at power-on, before the sound is up */
void app_ui_init(void)
{
    touch_on(1);
    plat_usb_audio_full(1);
    intro_on = 1; intro_t0 = plat_ms();
    ui.redraw = 1;
}
static void speaker(void)                /* AUTO: while a phone or a computer records, the FM-1 itself rests */
{
    static uint8_t was = 9;
    uint8_t q = set.speaker == 2u || (set.speaker == 0u && plat_usb_audio_rec());
    if (q != was) { was = q; ui.redraw = 1; }
    spk_quiet = q;
}
void app_frame(void)
{
    static uint32_t last_step, last_scope, tube_t;
    uint32_t now = plat_ms(), k, st, asked = ui.redraw;
    ui.redraw = 0;
    if (moved) { if (moved == 2u) song_store(); set_store(); moved = 0; }
    input();
    if (intro_on && (ui.redraw || ui.keys || ui.btn || ui.msg_until || eng_playing() || now - intro_t0 >= INTRO_MS)) { intro_on = 0; asked = 1; }
    ui.redraw |= (uint8_t)asked;
    for (k = 0; k < 24u && sysex_take(); k++) sysex_do();
    speaker();
    if (came) {                          /* the pattern asked for has come in */
        came = 0;
        ui.pat = ui.want; ui.dirty = 0; ui.trans = 0; orig = P;
        len_fix();
        if (ui.song) { int32_t tr = (int32_t)song.s[ui.song - 1u][ui.songpos].tr - 64; if (tr) transpose(tr); song_go(0); }
        ui.redraw = 1;
    }
    phone_tick(now);
    if (pc_ask >= 0) { pat_ask(clamp(pc_ask, 0, (int32_t)NPAT - 1)); pc_ask = -1; }
    if (set.tube != tube_t && now - led.t > 3000u && !eng_playing()) { tube_t = set.tube; set_store(); }
    if (ann_on() && ann_where()) { char t[40]; pat_name(ui.pat, t); cat(t, " "); cat(t, PART_NM[part]); cat(t, " "); cat(t, page_now()->nm); ann_say(t, 0, ANN_NOW); }
    ann_tick(now);
    if (ui.msg_until && now >= ui.msg_until) { ui.msg_until = 0; ui.redraw = 1; }
    if (ui.rk_t && now - ui.rk_t > 700u) { ui.rk_t = 0; ui.redraw = 1; }
    if (led.k && now - led.t >= 1500u) { led.k = 0; ui.redraw = 1; }
    st = (uint32_t)eng_step() | (uint32_t)eng_playing() << 8;
    if (ui.steps && eng_playing() && P.len > 1u && !ui.kstep && 0) ui.bar = (uint8_t)(eng_step() / P.last);
    if (intro_on) { draw_intro((int32_t)(now - intro_t0)); return; }
    if (ui.redraw) { ui.redraw = 0; draw_top(); draw_params(); draw_steps(); last_scope = now; last_step = st; }
    else if (st != last_step) { last_step = st; draw_steps(); }
    else if (now - last_scope >= 50u) { last_scope = now; draw_top(); }
}
void app_init(void)
{
    uint32_t i, k;
    if (plat_store_load(OBJ_SETTINGS, &set, sizeof set) != (int)sizeof set || set.magic != SET_MAGIC) {
        set.magic = SET_MAGIC; set.speaker = 0; set.vel = 0; set.sync_out = 1; set.tube = 48; set.arp_rev = 0;
    }
    if (plat_store_load(OBJ_SONG, &song, sizeof song) != (int)sizeof song || song.magic != SONG_MAGIC) {
        song.magic = SONG_MAGIC;
        for (i = 0; i < NSONG; i++) for (k = 0; k < SONGLEN; k++) { song.s[i][k].pat = 255; song.s[i][k].tr = 64; }
    }
    if (set.nf != NFACT) {               /* another version's factory patterns come before one's own: the songs still mean the same of these */
        uint32_t nf = set.nf ? set.nf : 32u, v, was = 0;
        for (i = 0; i < NSONG; i++) for (k = 0; k < SONGLEN; k++) if ((v = song.s[i][k].pat) != 255u) { was = 1; v = v >= nf ? v - nf + NFACT : v < NFACT ? v : 0u; song.s[i][k].pat = (uint8_t)(v < NPAT ? v : 0u); }
        if (song.s[0][0].pat == 255u) { static const uint8_t GLOW[14] = {4, 3, 3, 3, 2, 2, 1, 1, 4, 0, 0, 1, 0, 4}; for (k = 0; k < 14u; k++) song.s[0][k].pat = GLOW[k]; }      /* song 1, if nothing is there: LOW GLOW, the first five patterns */
        set.nf = NFACT; moved = was ? 2u : 1u;
    }
    eng_tube = set.tube;
    ui.lastnote = 48;
    pat_read(0, &P);
    orig = P;
    eng_next = next_cb;
    eng_init(delays, sizeof delays);
    if (plat_cpu2_set(1) == 0) { eng_cpu2_run = cpu2_go; eng_cpu2_wait = plat_cpu2_wait; eng_cpu2_sync = plat_cpu2_sync; }
}
#ifdef PLAT_HOST
int app_expect(const char *what, int *got)
{
    if (what[0] == 'q' && what[1] >= '0' && what[1] <= '9') *got = P.q[part][atoi(what + 1)];
    else if (!strncmp(what, "step", 4)) *got = step_on((uint32_t)atoi(what + 4));
    else if (!strncmp(what, "note", 4)) *got = part >= NDR && part < NPT ? P.note[part - NDR][atoi(what + 4)] : -1;
    else if (!strcmp(what, "pat")) *got = ui.pat;
    else if (!strcmp(what, "part")) *got = part;
    else if (!strcmp(what, "playing")) *got = eng_playing();
    else if (!strcmp(what, "tube")) *got = eng_tube;
    else if (!strcmp(what, "bpm")) *got = P.bpm10;
    else if (!strcmp(what, "dirty")) *got = ui.dirty;
    else if (!strcmp(what, "bar")) *got = ui.bar;
    else if (!strcmp(what, "mute")) *got = eng_mute;
    else if (!strcmp(what, "song")) *got = ui.song;
    else if (!strcmp(what, "level")) { uint32_t v; eng_level(&v); *got = (int)v; }
    else return 0;
    return 1;
}
#endif
