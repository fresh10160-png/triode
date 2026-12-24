/* SPDX-License-Identifier: MPL-2.0 */
/* The screen: a graphite panel with copper lines, two tubes that glow with the sound, cream knobs. Included by app.c. */
#define COL_BG RGB(20, 22, 28)
#define COL_PAN RGB(12, 13, 17)
#define COL_FACE RGB(38, 42, 52)
#define COL_LN RGB(66, 72, 86)
#define COL_CU RGB(222, 142, 78)
#define COL_CUD RGB(110, 70, 42)
#define COL_CREAM RGB(244, 232, 210)
#define COL_TX RGB(160, 164, 176)
#define COL_HI RGB(255, 252, 244)
#define COL_REC RGB(255, 58, 48)
#define COL_OFF RGB(58, 62, 74)
#define COL_TEAL RGB(86, 206, 196)
#define COL_HOT RGB(255, 150, 54)

static void txt_c(int32_t x, int32_t y, const felucca_font_t *f, const char *s, uint16_t c) { cv_text(x - text_w(f, s) / 2, y, f, s, c); }
static void cv_mix(int32_t x, int32_t y, uint16_t c, float a)    /* c over what is there, a 0..1 */
{
    uint32_t p, k = (uint32_t)(fm_clampf(a, 0.0f, 1.0f) * 32.0f), r, g, b;
    if ((uint32_t)x >= cv_w || (uint32_t)y >= cv_h || !k) return;
    p = swap16(cv_px[(uint32_t)y * cv_w + (uint32_t)x]);
    r = ((p >> 11) * (32u - k) + (uint32_t)(c >> 11) * k) >> 5;
    g = ((p >> 5 & 63u) * (32u - k) + (uint32_t)(c >> 5 & 63u) * k) >> 5;
    b = ((p & 31u) * (32u - k) + (uint32_t)(c & 31u) * k) >> 5;
    cv_px[(uint32_t)y * cv_w + (uint32_t)x] = swap16(r << 11 | g << 5 | b);
}
/* a knob: a dark cap, a ring that fills in copper, a mark where the saved pattern has it */
static void knob(int32_t cx, int32_t cy, float v, float o, int mid, int touched, uint16_t col)
{
    int32_t x, y;
    float an = (v * 270.0f - 135.0f) * (1.0f / 360.0f), sx_ = fm_sin_turns(an), cx_ = fm_sin_turns(an + 0.25f), ov = o * 0.75f + 0.125f;
    float lo = mid ? fm_minf(v, 0.5f) : 0.0f, hi = mid ? fm_maxf(v, 0.5f) : v;
    lo = lo * 0.75f + 0.125f; hi = hi * 0.75f + 0.125f;
    if (mid && hi - lo < 0.012f) { lo = 0.494f; hi = 0.506f; }
    for (y = -20; y <= 20; y++) for (x = -20; x <= 20; x++) {
        float r2 = (float)(x * x + y * y), r, t;
        if (r2 > 410.0f) continue;
        r = fm_sqrtf(r2);
        if (r > 15.0f) {
            float ax = fm_fabsf((float)x), ay = fm_fabsf((float)y), q = fm_minf(ax, ay) / fm_maxf(ax, ay), a = q * (0.1590f - 0.0308f * q * q + 0.0068f * q * q * q), w;
            if (ax > ay) a = 0.25f - a;
            a = y > 0 ? (x <= 0 ? a : 1.0f - a) : (x <= 0 ? 0.5f - a : 0.5f + a);
            if (a < 0.122f || a > 0.878f) continue;
            w = fm_clampf(r - 15.6f, 0.0f, 1.0f) * fm_clampf(19.6f - r, 0.0f, 1.0f);
            cv_mix(cx + x, cy + y, a >= lo && a <= hi ? (touched ? COL_HI : col) : COL_LN, w);
            if (o >= 0.0f && fm_fabsf(a - ov) < 0.010f) cv_mix(cx + x, cy + y, COL_HI, w);
        } else {
            cv_mix(cx + x, cy + y, COL_LN, fm_clampf(13.8f - r, 0.0f, 1.0f));
            cv_mix(cx + x, cy + y, y < -4 ? RGB(50, 54, 66) : y > 6 ? RGB(18, 20, 26) : RGB(32, 35, 44), fm_clampf(12.8f - r, 0.0f, 1.0f));
            t = (float)x * sx_ - (float)y * cx_;
            if (t > 4.0f && t < 12.0f) cv_mix(cx + x, cy + y, COL_CREAM, fm_clampf(1.9f - fm_fabsf((float)x * cx_ + (float)y * sx_), 0.0f, 1.0f));
        }
    }
}
/* a glass tube seen from the front, 22 x 42, its heater as bright as the gain and the sound make it */
static void tube(int32_t x0, int32_t y0, float glow)
{
    int32_t x, y;
    for (y = -4; y < 46; y++) for (x = -8; x < 30; x++) {
        float dx = ((float)x - 10.5f) * (1.0f / 11.0f), top = y < 11 ? (11.0f - (float)y) * (1.0f / 11.0f) : 0.0f, d = dx * dx + top * top, e;
        float hx = ((float)x - 10.5f) * 0.12f, hy = ((float)y - 26.0f) * 0.06f, h = hx * hx + hy * hy;
        cv_mix(x0 + x, y0 + y, COL_HOT, glow * 0.85f / (1.0f + 5.0f * h) - 0.10f);
        if (y < 0 || y > 37) continue;
        if (d <= 1.0f) {
            e = fm_clampf((d - 0.72f) * 5.0f, 0.0f, 1.0f);
            cv_mix(x0 + x, y0 + y, RGB(150, 160, 178), 0.10f + 0.42f * e);
            if (x >= 4 && x <= 17 && y >= 12 && y <= 33) {       /* the plate, a slot in it, the heater behind */
                int slot = x >= 9 && x <= 12;
                if (slot) cv_mix(x0 + x, y0 + y, glow > 0.55f ? RGB(255, 226, 150) : COL_HOT, 0.25f + glow);
                else cv_mix(x0 + x, y0 + y, y % 5 == 0 ? RGB(40, 42, 50) : RGB(86, 90, 104), 0.85f);
            }
            if (x == 4 && y > 7 && y < 32) cv_mix(x0 + x - 1, y0 + y, COL_HI, 0.35f);
            if (y < 6 && x > 7 && x < 14) cv_mix(x0 + x, y0 + y, RGB(190, 196, 210), 0.35f);
        }
    }
    cv_rect(x0 + 1, y0 + 37, 20, 6, RGB(70, 52, 40)); cv_rect(x0 + 1, y0 + 37, 20, 1, COL_CU);
}
static float loud(void)                  /* the level out, for the glow: quick up, slow down */
{
    static float v;
    uint32_t n, i;
    const float *s = eng_scope(&n);
    float m = 0.0f;
    for (i = 0; i < 256u; i += 3u) { float a = fm_fabsf(s[i]) * 0.5f; if (a > m) m = a; }
    v = m > v ? m : v + (m - v) * 0.25f;
    return v;
}
static void curve(const float *v, int32_t n, int32_t x0, int32_t w, int32_t y0, int32_t h, uint16_t c)
{
    int32_t i, py = 0;
    for (i = 0; i < w; i++) {
        float p = (float)i * (float)(n - 1) / (float)(w - 1), f, a;
        int32_t k = (int32_t)p, y;
        if (k > n - 2) k = n - 2;
        f = p - (float)k; a = fm_clampf(v[k] + f * (v[k + 1] - v[k]), 0.0f, 1.0f);
        y = y0 + h - 2 - (int32_t)(a * (float)(h - 2));
        if (i) cv_line(x0 + i - 1, py, x0 + i, y, c);
        cv_pset(x0 + i, y + 1, c);
        py = y;
    }
}
static void draw_graph(uint32_t g, int32_t x0, int32_t y0, int32_t w, int32_t h)
{
    float v[48];
    int32_t i;
    const uint8_t *q = P.q[part];
    cv_rect(x0, y0, w, h, COL_PAN);
    cv_rect(x0, y0 + h / 2, w, 1, COL_FACE);
    if (g == G_VCF && part >= NDR && part < NPT) {                /* what the filter lets through, 20 Hz .. 20 kHz */
        float fc = 24.0f * fm_exp2f((float)eng_live_q(part, Q_CUT) * (9.63f / 127.0f)), k = 2.0f * fm_exp2f(-5.0f * (float)eng_live_q(part, Q_RES) / 127.0f);
        for (i = 0; i < 48; i++) {
            float f = 20.0f * fm_exp2f((float)i * (10.0f / 47.0f)) / fc, a = 1.0f - f * f, d = a * a + k * k * f * f, m = 1.0f / fm_sqrtf(d + 1e-4f);
            switch (q[Q_FTYPE]) { case FT_LPF: if (!P.lpf12) m *= 1.0f / fm_sqrtf(1.0f + f * f * f * f); break; case FT_HPF: m *= f * f; break; case FT_BPF: m *= f * (k < 0.6f ? 0.6f : k); break; default: m = m * f * 0.9f + 0.7f; break; }
            v[i] = 0.55f + 0.11f * fm_log2f(m + 1e-4f);
        }
        curve(v, 48, x0, w, y0, h, COL_CU);
    } else if (g == G_LFO) {
        float dep = ((float)q[Q_MDEP] - 64.0f) / 63.0f;
        for (i = 0; i < 48; i++) {
            float t = (float)i * (3.0f / 48.0f), p = t - (float)(int32_t)t, m;
            switch (q[Q_MTYPE]) {
            case MT_SAW: m = 1.0f - 2.0f * p; break;
            case MT_SQU: m = p < 0.5f ? 1.0f : -1.0f; break;
            case MT_TRI: m = p < 0.25f ? 4.0f * p : p < 0.75f ? 2.0f - 4.0f * p : 4.0f * p - 4.0f; break;
            case MT_SH: { static const float R[6] = {0.4f, -0.7f, 0.9f, -0.2f, 0.6f, -0.9f}; m = R[(int32_t)(t * 2.0f) % 6]; break; }
            default: m = fm_exp2f(-t * 2.4f); break;
            }
            v[i] = 0.5f + 0.46f * m * dep;
        }
        curve(v, 48, x0, w, y0, h, COL_TEAL);
    } else if (g == G_EG) {
        float t60 = q[Q_EGT] >= 127u ? 1e6f : 0.006f * fm_exp2f((float)q[Q_EGT] * (10.6f / 127.0f));
        for (i = 0; i < 48; i++) { float t = fm_exp2f((float)i * (10.0f / 47.0f)) * 0.004f; v[i] = (part < NPT && q[Q_AMPEG] == AE_EG) ? fm_exp2f(-5.0f * t / t60) : t < t60 ? 0.96f : 0.02f; }
        curve(v, 48, x0, w, y0, h, COL_CU);
    } else {
        uint32_t n, k, at;
        const float *s = eng_scope(&n);
        int32_t py = 0;
        at = n - 250u;
        for (k = 0; k < 86u; k++, at++) if (s[at & 255u] <= 0.0f && s[(at + 1u) & 255u] > 0.0f) break;            /* stands still on a steady tone */
        for (i = 0; i < w; i++) {
            float a = s[(at + (uint32_t)i) & 255u] * 0.62f;
            int32_t y = y0 + h / 2 - (int32_t)(fm_clampf(a, -1.0f, 1.0f) * (float)(h / 2 - 1));
            if (i) cv_line(x0 + i - 1, py, x0 + i, y, COL_HOT);
            py = y;
        }
    }
}
static void draw_top(void)
{
    const page_t *pg = page_now();
    char t[32], u[12];
    int32_t x, i, n = SEC_N[ui.sec];
    float lv = loud(), gl;
    cv_begin(240, 100, COL_BG);
    /* the pattern, the tempo, what runs */
    pat_name(ui.saving ? ui.slot + (int32_t)NFACT : ui.want, t);
    x = cv_text(6, 2, &FONT_M, t, ui.want != ui.pat && !ui.saving ? COL_TX : COL_CU);
    if (ui.msg_until && plat_ms() < ui.msg_until) {
        x = cv_text(x + 8, 7, &FONT_XS, ui.msg[0], COL_CU);
        cv_text(x + 6, 6, &FONT_B, ui.msg[1], COL_HI);
    } else if (led.k && !ui.saving) {
        prm_text(led.k, prm_get(&P, led.k), t);
        x = cv_text(x + 8, 7, &FONT_XS, prm_name(led.k), COL_CU);
        cv_text(x + 6, 6, &FONT_B, t, COL_HI);
    } else {
        for (i = 0; i < 8; i++) t[i] = P.name[i];
        for (i = 8; i && t[i - 1] == ' '; i--) { }
        t[i] = 0;
        if (ui.dirty) cat(t, "*");
        cv_text(x + 8, 6, &FONT_B, t, COL_HI);
        itoa_((eng_ext() ? P.bpm10 : P.bpm10) / 10, t); u[0] = '.'; u[1] = (char)('0' + P.bpm10 % 10); u[2] = 0; cat(t, u);
        x = 222 - text_w(&FONT_B, t);
        cv_text(x, 6, &FONT_B, t, eng_ext() ? COL_TEAL : COL_TX);
    }
    cv_rect(228, 6, 7, 7, eng_playing() && (eng_step() & 3) < 2 ? COL_CU : COL_OFF);
    cv_rect(228, 16, 7, 7, eng_rec ? COL_REC : COL_OFF);
    cv_rect(0, 28, 240, 1, COL_CU);
    /* the part and its wave */
    t[0] = 0; cat(t, PART_NM[part]);
    cv_rect(0, 29, 240, 71, COL_FACE);
    x = cv_text(6, 32, &FONT_B, t, part >= NDR && part < NPT ? COL_TEAL : COL_CU);
    if (part < NPT && (eng_mute >> part & 1u)) cv_text(x + 6, 33, &FONT_XS, "MUTE", COL_REC);
    else if (ph_on()) cv_text(x + 6, 33, &FONT_XS, "PHONE", COL_TX);
    t[0] = 0;
    if (ui.sec == S_FX && ui.page[S_FX] < 3u) cat(t, FX_NM[P.fx[ui.page[S_FX]].type]);
    else if (part < NDR) cat(t, DRUM_NAME[P.q[part][Q_WAVE]]);
    else if (part < NPT) { cat(t, OSC_NM[P.q[part][Q_OSC]]); osc_wave_name(P.q[part][Q_OSC], P.q[part][Q_WAVE], u); cat(t, " "); if (u[0] != '-') cat(t, u); }
    else cat(t, "ACCENT LEVEL");
    cv_text(6, 48, &FONT_B, t, COL_HI);
    draw_graph(ui.saving || ui.steps ? G_SCOPE : pg->g, 6, 66, 160, 30);
    gl = 0.10f + (float)eng_tube * (0.45f / 127.0f) + lv * (0.25f + (float)eng_tube * (0.5f / 127.0f));
    tube(180, 45, gl); tube(210, 45, gl);
    /* what the knobs are on */
    t[0] = 0;
    if (ui.saving) cat(t, "SAVE"); else if (ui.steps && ui.kstep) { cat(t, "STEP "); itoa_(ui.kstep, u); cat(t, u); }
    else if (ui.sec == S_GLO && ui.page[S_GLO] == 3u) { cat(t, "CPU "); itoa_((int32_t)plat_cpu_pct(), u); cat(t, u); cat(t, "%"); if (plat_xruns()) { cat(t, " LATE "); itoa_((int32_t)plat_xruns(), u); cat(t, u); } }
    else cat(t, pg->nm);
    x = 234 - text_w(&FONT_XS, t);
    cv_text(x, 31, &FONT_XS, t, COL_TX);
    if (part < NPT && !ui.saving) for (i = 0; i < n; i++) cv_rect(x - 6 - (n - i) * 6, 37, 4, 4, i == ui.page[ui.sec] ? COL_CU : COL_LN);
    cv_blit(0, 0);
}
static void draw_params(void)
{
    uint32_t k;
    char t[24];
    int lit = ui.rk_t && plat_ms() - ui.rk_t < 700u;
    cv_begin(240, 78, COL_BG);
    if (ui.saving) {
        int32_t x = 14, i;
        int used = user_len((uint32_t)ui.slot) != 0;
        cv_text(14, 6, &FONT_XS, used ? "IN USE: PRESS SAVE TO REPLACE" : "EMPTY: PRESS SAVE", used ? COL_REC : COL_TEAL);
        for (i = 0; i < 8; i++) {
            t[0] = P.name[i] < 32 ? ' ' : P.name[i]; t[1] = 0;
            cv_rect(x, 26, 24, 24, i == ui.name_at ? COL_CU : COL_FACE);
            txt_c(x + 12, 30, &FONT_B, t, i == ui.name_at ? COL_BG : COL_HI);
            x += 27;
        }
        cv_text(14, 56, &FONT_XS, "PRESET: PLACE   K1 K2: NAME", COL_TX);
        cv_blit(0, 100);
        return;
    }
    for (k = 0; k < 4u; k++) {
        int32_t cx = (int32_t)k * 60 + 30, v, lo, hi;
        uint32_t q = page_now()->k[k], i = q & 0xFFu, kind = q & 0xF00u;
        int hot = lit && ui.rk == k, mid;
        if (ui.steps && ui.kstep && part >= NDR && part < NPT) {
            uint32_t s = ui.kstep - 1u;
            static const char *const N[4] = {"NOTE", "GATE", "OCTAVE", "ACCENT"};
            int32_t nn = P.note[part - NDR][s] ? P.note[part - NDR][s] : ui.lastnote, gt = P.gate[part - NDR][s];
            t[0] = 0;
            if (k == 0) note_name(nn, t);
            else if (k == 1u) { float g_ = gate_steps((uint32_t)gt); itoa_((int32_t)g_, t); cat(t, &".00\0.25\0.50\0.75"[4 * ((int32_t)(g_ * 4.0f) & 3)]); }
            else if (k == 2u) itoa_(nn / 12 - 1, t);
            else cat(t, P.trig[10][s >> 3] >> (s & 7u) & 1 ? "ON" : "OFF");
            txt_c(cx, 1, &FONT_XS, N[k], COL_CU);
            knob(cx, 38, k == 1u ? (float)gt / 128.0f : k == 3u ? (float)(P.trig[10][s >> 3] >> (s & 7u) & 1) : (float)nn / 127.0f, -1.0f, 0, 0, COL_TEAL);
            txt_c(cx, 59, &FONT_B, t, COL_HI);
            continue;
        }
        if (!q) continue;
        v = prm_get(&P, q);
        prm_text(q, v, t);
        prm_range(q, &lo, &hi);
        mid = (kind == K_Q && (i == Q_PITCH || i == Q_PAN || i == Q_MDEP || i == Q_EGI || i == Q_TUNE || (i == Q_ED2 && lo == 1))) || (kind == K_FX && lo == 1) || q == GG(TRANS);
        txt_c(cx, 1, &FONT_XS, prm_name(q), hot ? COL_HI : COL_TX);
        if (hi - lo == 1 || (hi - lo <= 3 && kind != K_FX)) {     /* a switch: its places as lamps */
            int32_t j, m = hi - lo + 1;
            for (j = 0; j < m; j++) cv_rect(cx - m * 5 + j * 10 + 1, 34, 8, 8, j == v - lo ? COL_CU : COL_LN);
        } else {
            uint32_t live = kind == K_Q ? eng_live_q(part, i) : (uint32_t)v;
            float now_ = eng_playing() && kind == K_Q ? (float)((int32_t)live - lo) : (float)(v - lo);
            knob(cx, 38, fm_clampf(now_ / (float)(hi - lo), 0.0f, 1.0f), kind == K_G && i >= G_TUBE ? -1.0f : (float)(prm_get(&orig, q) - lo) / (float)(hi - lo), mid, hot, part >= NDR && kind == K_Q ? COL_TEAL : COL_CU);
        }
        txt_c(cx, 59, text_w(&FONT_B, t) > 58 ? &FONT_XS : &FONT_B, t, COL_HI);
    }
    cv_blit(0, 100);
}
static void draw_steps(void)
{
    uint32_t i, lv;
    int32_t x, st = eng_step(), base;
    int run = eng_playing();
    eng_level(&lv);
    cv_begin(240, 62, COL_PAN);
    /* the fourteen parts and two accents: which is in hand, which sound */
    for (i = 0; i < 16u; i++) {
        int on = i < NPT ? (int)(lv >> i & 1u) : run && (P.trig[9u + i - NPT][st >> 3] >> (st & 7) & 1), mu = i < NPT && (eng_mute >> i & 1u);
        uint16_t c = i >= NDR && i < NPT ? COL_TEAL : COL_CU;
        x = 1 + (int32_t)i * 15;
        cv_rect(x, 3, 13, 15, i == part ? c : COL_FACE);
        txt_c(x + 7, 2, &FONT_XS, PART_SH[i], i == part ? COL_BG : mu ? COL_REC : on ? c : COL_TX);
        if (on) cv_rect(x, 19, 13, 2, c);
    }
    if (run && ui.steps == 0) base = st / P.last * P.last; else base = steps_pos();
    for (i = 0; i < 16u; i++) {
        uint32_t s = (uint32_t)base + i;
        int on, here = run && st == (int32_t)s;
        x = 4 + (int32_t)i * 14 + (int32_t)(i >> 2) * 3;
        if (P.beat >= BT_8T) x = 4 + (int32_t)i * 17 + (int32_t)(i / 3u) * 7;
        if (i >= P.last) { if (P.beat < BT_8T) cv_rect(x, 40, 12, 1, COL_LN); continue; }
        on = step_on(s);
        cv_rect(x, 26, 12, 24, here ? COL_HI : on ? (part >= NDR && part < NPT ? COL_TEAL : COL_CU) : COL_FACE);
        if (here && on) cv_rect(x + 2, 28, 8, 20, COL_HOT);
        if (ui.kstep == s + 1u) cv_rect(x, 52, 12, 2, COL_HI);
        else if (P.trig[part < NDR || part == P_DACC ? 9 : 10][s >> 3] >> (s & 7u) & 1) cv_rect(x + 4, 52, 4, 2, COL_CREAM);
    }
    for (i = 0; i < P.len; i++) cv_rect(4 + (int32_t)i * 29, 57, 26, 3, i == (uint32_t)(base / P.last) ? COL_CU : run && i == (uint32_t)(st / P.last) ? COL_TX : COL_FACE);
    cv_blit(0, 178);
}
