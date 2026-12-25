/* SPDX-License-Identifier: MPL-2.0 */
/* The screen, as a piece of the front it belongs to: a two-line display behind glass, four knobs on blue metal with the
 * names printed, a row of part keys and sixteen step keys lit from below. Included by app.c. */
#define COL_BG RGB(44, 74, 126)
#define COL_BLUE_HI RGB(62, 96, 152)
#define COL_BLUE_LO RGB(28, 50, 92)
#define COL_PRINT RGB(236, 240, 246)
#define COL_GLASS RGB(198, 209, 170)
#define COL_GHOST RGB(186, 198, 158)
#define COL_INK RGB(26, 34, 20)
#define COL_BLACK RGB(10, 10, 11)
#define COL_KEY RGB(208, 211, 206)
#define COL_KEYD RGB(150, 153, 150)
#define COL_LIT RGB(255, 74, 40)
#define COL_LITH RGB(255, 176, 140)
#define COL_REC RGB(255, 64, 36)
#define COL_LAMP RGB(84, 22, 18)

static const uint8_t DOTS[95][5] = {
    {0x00, 0x00, 0x00, 0x00, 0x00}, {0x00, 0x00, 0x5F, 0x00, 0x00}, {0x00, 0x07, 0x00, 0x07, 0x00}, {0x14, 0x7F, 0x14, 0x7F, 0x14}, {0x24, 0x2A, 0x7F, 0x2A, 0x12},
    {0x23, 0x13, 0x08, 0x64, 0x62}, {0x36, 0x49, 0x56, 0x20, 0x50}, {0x00, 0x08, 0x07, 0x03, 0x00}, {0x00, 0x1C, 0x22, 0x41, 0x00}, {0x00, 0x41, 0x22, 0x1C, 0x00},
    {0x2A, 0x1C, 0x7F, 0x1C, 0x2A}, {0x08, 0x08, 0x3E, 0x08, 0x08}, {0x00, 0x80, 0x70, 0x30, 0x00}, {0x08, 0x08, 0x08, 0x08, 0x08}, {0x00, 0x00, 0x60, 0x60, 0x00},
    {0x20, 0x10, 0x08, 0x04, 0x02}, {0x3E, 0x51, 0x49, 0x45, 0x3E}, {0x00, 0x42, 0x7F, 0x40, 0x00}, {0x72, 0x49, 0x49, 0x49, 0x46}, {0x21, 0x41, 0x49, 0x4D, 0x33},
    {0x18, 0x14, 0x12, 0x7F, 0x10}, {0x27, 0x45, 0x45, 0x45, 0x39}, {0x3C, 0x4A, 0x49, 0x49, 0x31}, {0x41, 0x21, 0x11, 0x09, 0x07}, {0x36, 0x49, 0x49, 0x49, 0x36},
    {0x46, 0x49, 0x49, 0x29, 0x1E}, {0x00, 0x00, 0x14, 0x00, 0x00}, {0x00, 0x40, 0x34, 0x00, 0x00}, {0x00, 0x08, 0x14, 0x22, 0x41}, {0x14, 0x14, 0x14, 0x14, 0x14},
    {0x00, 0x41, 0x22, 0x14, 0x08}, {0x02, 0x01, 0x59, 0x09, 0x06}, {0x3E, 0x41, 0x5D, 0x59, 0x4E}, {0x7C, 0x12, 0x11, 0x12, 0x7C}, {0x7F, 0x49, 0x49, 0x49, 0x36},
    {0x3E, 0x41, 0x41, 0x41, 0x22}, {0x7F, 0x41, 0x41, 0x41, 0x3E}, {0x7F, 0x49, 0x49, 0x49, 0x41}, {0x7F, 0x09, 0x09, 0x09, 0x01}, {0x3E, 0x41, 0x41, 0x51, 0x73},
    {0x7F, 0x08, 0x08, 0x08, 0x7F}, {0x00, 0x41, 0x7F, 0x41, 0x00}, {0x20, 0x40, 0x41, 0x3F, 0x01}, {0x7F, 0x08, 0x14, 0x22, 0x41}, {0x7F, 0x40, 0x40, 0x40, 0x40},
    {0x7F, 0x02, 0x1C, 0x02, 0x7F}, {0x7F, 0x04, 0x08, 0x10, 0x7F}, {0x3E, 0x41, 0x41, 0x41, 0x3E}, {0x7F, 0x09, 0x09, 0x09, 0x06}, {0x3E, 0x41, 0x51, 0x21, 0x5E},
    {0x7F, 0x09, 0x19, 0x29, 0x46}, {0x26, 0x49, 0x49, 0x49, 0x32}, {0x03, 0x01, 0x7F, 0x01, 0x03}, {0x3F, 0x40, 0x40, 0x40, 0x3F}, {0x1F, 0x20, 0x40, 0x20, 0x1F},
    {0x3F, 0x40, 0x38, 0x40, 0x3F}, {0x63, 0x14, 0x08, 0x14, 0x63}, {0x03, 0x04, 0x78, 0x04, 0x03}, {0x61, 0x59, 0x49, 0x4D, 0x43}, {0x00, 0x7F, 0x41, 0x41, 0x41},
    {0x02, 0x04, 0x08, 0x10, 0x20}, {0x00, 0x41, 0x41, 0x41, 0x7F}, {0x04, 0x02, 0x01, 0x02, 0x04}, {0x40, 0x40, 0x40, 0x40, 0x40}, {0x00, 0x03, 0x07, 0x08, 0x00},
    {0x20, 0x54, 0x54, 0x78, 0x40}, {0x7F, 0x28, 0x44, 0x44, 0x38}, {0x38, 0x44, 0x44, 0x44, 0x28}, {0x38, 0x44, 0x44, 0x28, 0x7F}, {0x38, 0x54, 0x54, 0x54, 0x18},
    {0x00, 0x08, 0x7E, 0x09, 0x02}, {0x18, 0xA4, 0xA4, 0x9C, 0x78}, {0x7F, 0x08, 0x04, 0x04, 0x78}, {0x00, 0x44, 0x7D, 0x40, 0x00}, {0x20, 0x40, 0x40, 0x3D, 0x00},
    {0x7F, 0x10, 0x28, 0x44, 0x00}, {0x00, 0x41, 0x7F, 0x40, 0x00}, {0x7C, 0x04, 0x78, 0x04, 0x78}, {0x7C, 0x08, 0x04, 0x04, 0x78}, {0x38, 0x44, 0x44, 0x44, 0x38},
    {0xFC, 0x18, 0x24, 0x24, 0x18}, {0x18, 0x24, 0x24, 0x18, 0xFC}, {0x7C, 0x08, 0x04, 0x04, 0x08}, {0x48, 0x54, 0x54, 0x54, 0x24}, {0x04, 0x04, 0x3F, 0x44, 0x24},
    {0x3C, 0x40, 0x40, 0x20, 0x7C}, {0x1C, 0x20, 0x40, 0x20, 0x1C}, {0x3C, 0x40, 0x30, 0x40, 0x3C}, {0x44, 0x28, 0x10, 0x28, 0x44}, {0x4C, 0x90, 0x90, 0x90, 0x7C},
    {0x44, 0x64, 0x54, 0x4C, 0x44}, {0x00, 0x08, 0x36, 0x41, 0x00}, {0x00, 0x00, 0x77, 0x00, 0x00}, {0x00, 0x41, 0x36, 0x08, 0x00}, {0x02, 0x01, 0x02, 0x04, 0x02},
};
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
/* letters of 5 x 8 points, three pixels a point, the glass showing the points that are off */
static void dots(int32_t x, int32_t y, const char *s, uint32_t n)
{
    uint32_t i, c, r;
    for (i = 0; i < n; i++) {
        uint32_t ch = *s ? (uint32_t)(uint8_t)*s++ - 32u : 0u;
        if (ch > 94u) ch = 31u;
        for (c = 0; c < 5u; c++) for (r = 0; r < 8u; r++) {
            int32_t dx = x + (int32_t)(i * 6u + c) * 3, dy = y + (int32_t)r * 3;
            if (DOTS[ch][c] >> r & 1u) { cv_rect(dx, dy, 3, 3, RGB(84, 96, 68)); cv_rect(dx, dy, 2, 2, COL_INK); } else cv_rect(dx, dy, 2, 2, COL_GHOST);
        }
    }
}
static void metal(int32_t h, int32_t y0)                         /* blue, a little lighter at the top, grained */
{
    int32_t y;
    uint32_t r = 7u + (uint32_t)y0, i;
    for (y = 0; y < h; y++) { float t = (float)(y + y0) * (1.0f / 240.0f); cv_rect(0, y, 240, 1, RGB((uint32_t)(60.0f - 30.0f * t), (uint32_t)(94.0f - 40.0f * t), (uint32_t)(150.0f - 54.0f * t))); }
    for (i = 0; i < (uint32_t)h * 24u; i++) { r = r * 1664525u + 1013904223u; cv_mix((int32_t)((r >> 8) % 240u), (int32_t)((r >> 18) % (uint32_t)h), r >> 31 ? 0xFFFFu : 0u, 0.05f); }
}
/* a ribbed black knob with a white line, the scale printed round it; a lamp where the saved pattern has it */
static void knob(int32_t cx, int32_t cy, float v, float o, int mid, float live)
{
    int32_t x, y, i;
    float an = (v * 270.0f - 135.0f) * (1.0f / 360.0f), sx_ = fm_sin_turns(an), cx_ = fm_sin_turns(an + 0.25f);
    for (i = 0; i <= 10; i++) {
        float a = ((float)i * 27.0f - 135.0f) * (1.0f / 360.0f), s = fm_sin_turns(a), c = fm_sin_turns(a + 0.25f), r1 = i % 5 ? 18.0f : 19.5f;
        cv_line(cx + (int32_t)(s * 16.0f + 30.5f) - 30, cy - (int32_t)(c * 16.0f + 30.5f) + 30, cx + (int32_t)(s * r1 + 30.5f) - 30, cy - (int32_t)(c * r1 + 30.5f) + 30, COL_PRINT);
    }
    if (mid) { cv_rect(cx - 2, cy - 21, 5, 1, COL_PRINT); cv_rect(cx - 1, cy - 20, 3, 1, COL_PRINT); }
    for (y = -14; y <= 18; y++) for (x = -14; x <= 17; x++) {
        float r = fm_sqrtf((float)(x * x + y * y)), q = fm_sqrtf((float)((x - 3) * (x - 3) + (y - 4) * (y - 4))), t, l;
        if (r > 13.6f) { cv_mix(cx + x, cy + y, 0, 0.55f * fm_clampf((15.0f - q) * 0.3f, 0.0f, 1.0f)); if (r > 14.2f) continue; }
        l = fm_clampf(0.5f - (float)(x + y) * 0.035f, 0.0f, 1.0f);
        if (r > 10.4f) { uint32_t g = (uint32_t)(14.0f + 62.0f * l * l); if (((x * 5 + y * 3) & 3) == 0) g = g * 2u / 3u; cv_mix(cx + x, cy + y, RGB(g, g, g + 2u), fm_clampf(14.2f - r, 0.0f, 1.0f)); }
        else { uint32_t g = (uint32_t)(30.0f + 42.0f * l); cv_pset(cx + x, cy + y, RGB(g, g + 1u, g + 4u)); }
        t = (float)x * sx_ - (float)y * cx_;
        if (t > 1.5f && t < 13.2f) cv_mix(cx + x, cy + y, 0xFFFFu, fm_clampf(1.7f - fm_fabsf((float)x * cx_ + (float)y * sx_), 0.0f, 1.0f));
    }
    if (live >= 0.0f) o = live;
    if (o >= 0.0f) { float a = (o * 270.0f - 135.0f) * (1.0f / 360.0f); int32_t lx = cx + (int32_t)(fm_sin_turns(a) * 17.5f + 30.5f) - 30, ly = cy - (int32_t)(fm_sin_turns(a + 0.25f) * 17.5f + 30.5f) + 30; if (live >= 0.0f || fm_fabsf(o - v) > 0.012f) { cv_rect(lx - 1, ly - 1, 3, 3, COL_REC); } }
}
static void key_(int32_t x, int32_t y, int32_t w, int32_t h, uint32_t lit)      /* a rubber key: 0 off, 1 half, 2 lit */
{
    cv_rect(x - 1, y - 1, w + 2, h + 2, COL_BLACK);
    cv_rect(x, y, w, h, lit == 2u ? COL_LIT : lit ? RGB(232, 140, 118) : COL_KEY);
    if (lit == 2u && h > 16) { cv_rect(x + 2, y + h / 3, w - 4, h / 2, RGB(255, 112, 74)); cv_rect(x + 3, y + h / 3 + 3, w - 6, h / 2 - 6, COL_LITH); }
    cv_rect(x, y, w, 1, 0xFFFFu); cv_rect(x, y + h - 1, w, 1, lit ? RGB(176, 48, 28) : COL_KEYD);
    cv_pset(x, y, COL_BLACK); cv_pset(x + w - 1, y, COL_BLACK); cv_pset(x, y + h - 1, COL_BLACK); cv_pset(x + w - 1, y + h - 1, COL_BLACK);
}
static void draw_top(void)
{
    const page_t *pg = page_now();
    char a[32], b[32], u[12];
    int32_t i, x, n = SEC_N[ui.sec];
    uint32_t lv, k;
    int msg = ui.msg_until && plat_ms() < ui.msg_until;
    eng_level(&lv);
    a[0] = b[0] = 0;
    if (msg) { cat(a, ui.msg[0]); cat(b, ui.msg[1]); }
    else if (ui.saving) { cat(a, "WRITE TO"); pat_name(ui.slot + (int32_t)NFACT, b); cat(b, user_len((uint32_t)ui.slot) ? " IN USE" : " EMPTY"); }
    else if (led.k) { cat(a, prm_name(led.k)); prm_text(led.k, prm_get(&P, led.k), b); }
    else {
        pat_name(ui.want, a); cat(a, " ");
        for (i = 0; i < 8; i++) u[i] = P.name[i];
        for (i = 8; i && u[i - 1] == ' '; i--) { }
        u[i] = 0; cat(a, u);
        cat(b, PART_SH[part]); cat(b, " ");
        if (!ui.ph && ui.sec == S_FX && ui.page[S_FX] < 3u) { b[0] = 'F'; b[1] = 'X'; b[2] = (char)('1' + ui.page[S_FX]); b[3] = ' '; b[4] = 0; cat(b, FX_NM[P.fx[ui.page[S_FX]].type]); }
        else if (part < NDR) cat(b, DRUM_NAME[P.q[part][Q_WAVE]]); else if (part < NPT) cat(b, P.q[part][Q_SND] && P.q[part][Q_SND] <= NSOUND ? SOUND[P.q[part][Q_SND] - 1u].name : OSC_NM[P.q[part][Q_OSC]]); else cat(b, "ACCENT");
    }
    cv_begin(240, 100, COL_BLACK);
    cv_rect(0, 0, 240, 1, COL_BLUE_HI); cv_rect(0, 0, 1, 100, COL_BLUE_HI); cv_rect(0, 98, 240, 2, COL_BLUE_LO);
    cv_rect(5, 5, 230, 90, COL_GLASS); cv_rect(5, 5, 230, 2, RGB(140, 150, 116)); cv_rect(5, 7, 230, 1, RGB(176, 188, 148)); cv_rect(5, 5, 1, 90, RGB(150, 160, 126));
    dots(13, 11, a, 12); dots(13, 39, b, 12);
    /* the page, what runs, the tempo */
    b[0] = 0;
    if (ui.steps && ui.kstep) { cat(b, "STEP "); itoa_(ui.kstep, u); cat(b, u); }
    else if (ui.ph) cat(b, ph_nm);
    else if (ui.sec == S_GLO && ui.page[S_GLO] == 3u) { cat(b, "LOAD "); itoa_((int32_t)plat_cpu_pct(), u); cat(b, u); cat(b, "%"); }
    else if (part < NPT || ui.sec >= S_FX) { cat(b, pg->nm); if (ui.sec != S_FX || ui.page[S_FX] == 3u) { cat(b, " "); itoa_(ui.page[ui.sec] + 1, u); cat(b, u); cat(b, "/"); itoa_(n, u); cat(b, u); } }
    else cat(b, "ACCENT");
    cv_text(13, 68, &FONT_XS, b, COL_INK);
    itoa_(P.bpm10 / 10, b); u[0] = '.'; u[1] = (char)('0' + P.bpm10 % 10); u[2] = 0; cat(b, u);
    x = 227 - text_w(&FONT_XS, b);
    cv_text(x, 68, &FONT_XS, b, COL_INK);
    if (eng_playing()) for (i = 0; i < 5; i++) cv_rect(x - 12 + i, 73 + i, 1, 9 - 2 * i, COL_INK);
    if (eng_rec) cv_rect(x - 24, 73, 8, 8, COL_INK);
    if (ph_on()) { cv_rect(x - 38, 71, 7, 12, COL_INK); cv_rect(x - 37, 73, 5, 7, COL_GLASS); }
    if (ui.dirty) cv_rect(x - 48, 75, 4, 4, COL_INK);
    for (k = 0; k < NPT; k++) cv_rect(13 + (int32_t)k * 15 + (k >= NDR ? 5 : 0), 87, 13, 4, eng_mute >> k & 1u ? COL_GLASS : lv >> k & 1u ? COL_INK : RGB(158, 170, 132));
    cv_blit(0, 0);
}
static void draw_params(void)
{
    uint32_t k;
    char t[24];
    int lit = ui.rk_t && plat_ms() - ui.rk_t < 700u;
    cv_begin(240, 78, COL_BG);
    metal(78, 100);
    if (ui.saving) {
        int32_t x = 14, i;
        int used = user_len((uint32_t)ui.slot) != 0;
        cv_text(14, 6, &FONT_XS, used ? "IN USE: PRESS SAVE TO REPLACE" : "EMPTY: PRESS SAVE", used ? COL_PRINT : COL_PRINT);
        for (i = 0; i < 8; i++) {
            t[0] = P.name[i] < 32 ? ' ' : P.name[i]; t[1] = 0;
            cv_rect(x, 26, 24, 24, i == ui.name_at ? COL_PRINT : COL_BLUE_LO);
            txt_c(x + 12, 30, &FONT_B, t, i == ui.name_at ? COL_BLUE_LO : COL_PRINT);
            x += 27;
        }
        cv_text(14, 56, &FONT_XS, "PRESET: PLACE   K1 K2: NAME", COL_PRINT);
        cv_blit(0, 100);
        return;
    }
    (void)lit;
    for (k = 0; k < 4u; k++) {
        int32_t cx = (int32_t)k * 60 + 30, v, lo, hi;
        uint32_t q = page_now()->k[k], i = q & 0xFFu, kind = q & 0xF00u;
        int mid, inv = kind == K_Q && (i == Q_OSC || i == Q_SND || i == Q_ED1 || i == Q_ED2 || i == Q_CUT || i == Q_EGI || i == Q_RES || i == Q_DRV || i == Q_FTYPE);
        const char *nm;
        if (ui.steps && ui.kstep && part >= NDR && part < NPT) {
            uint32_t s = ui.kstep - 1u;
            static const char *const N[4] = {"NOTE NO.", "GATE", "OCTAVE", "ACCENT"};
            int32_t nn = P.note[part - NDR][s] ? P.note[part - NDR][s] : ui.lastnote, gt = P.gate[part - NDR][s];
            t[0] = 0;
            if (k == 0) note_name(nn, t);
            else if (k == 1u) { float g_ = gate_steps((uint32_t)gt); itoa_((int32_t)g_, t); cat(t, &".00\0.25\0.50\0.75"[4 * ((int32_t)(g_ * 4.0f) & 3)]); }
            else if (k == 2u) itoa_(nn / 12 - 1, t);
            else cat(t, P.trig[10][s >> 3] >> (s & 7u) & 1 ? "ON" : "OFF");
            txt_c(cx, 0, &FONT_XS, N[k], COL_PRINT);
            knob(cx, 38, k == 1u ? (float)gt / 128.0f : k == 3u ? (float)(P.trig[10][s >> 3] >> (s & 7u) & 1) : (float)nn / 127.0f, -1.0f, 0, -1.0f);
            txt_c(cx, 59, &FONT_B, t, COL_PRINT);
            continue;
        }
        if (!q) continue;
        v = prm_get(&P, q);
        prm_text(q, v, t);
        prm_range(q, &lo, &hi);
        mid = (kind == K_Q && (i == Q_PITCH || i == Q_PAN || i == Q_MDEP || i == Q_EGI || i == Q_TUNE || (i == Q_ED2 && lo == 1))) || (kind == K_FX && lo == 1) || q == GG(TRANS);
        nm = prm_name(q);
        if (inv) { int32_t w = text_w(&FONT_XS, nm) + 6; if (w > 58) w = 58; cv_rect(cx - w / 2, 2, w, 13, COL_PRINT); txt_c(cx, 0, &FONT_XS, nm, COL_BLUE_LO); }
        else txt_c(cx, 0, &FONT_XS, nm, COL_PRINT);
        if (hi - lo == 1 || (hi - lo <= 3 && kind != K_FX)) {     /* a switch: its places as lamps */
            int32_t j, m = hi - lo + 1;
            for (j = 0; j < m; j++) { int32_t x = cx - m * 6 + j * 12 + 2; cv_rect(x, 33, 8, 8, COL_BLACK); cv_rect(x + 1, 34, 6, 6, j == v - lo ? COL_REC : COL_LAMP); if (j == v - lo) cv_rect(x + 2, 35, 2, 2, COL_LITH); }
        } else {
            float live = eng_playing() && kind == K_Q && part < NPT && eng_live_q(part, i) != (uint32_t)v ? (float)((int32_t)eng_live_q(part, i) - lo) / (float)(hi - lo) : -1.0f;
            knob(cx, 38, fm_clampf((float)(v - lo) / (float)(hi - lo), 0.0f, 1.0f), kind == K_G && i >= G_TUBE ? -1.0f : (float)(prm_get(&orig, q) - lo) / (float)(hi - lo), mid, live);
        }
        txt_c(cx, 59, text_w(&FONT_B, t) > 58 ? &FONT_XS : &FONT_B, t, COL_PRINT);
    }
    cv_blit(0, 100);
}
static void draw_steps(void)
{
    uint32_t i, lv;
    int32_t x, st = eng_step(), base;
    int run = eng_playing();
    eng_level(&lv);
    cv_begin(240, 62, COL_BG);
    metal(62, 178);
    cv_rect(0, 0, 240, 1, COL_PRINT);
    for (i = 0; i < 16u; i++) {          /* the fourteen parts and two accents */
        int on = i < NPT ? (int)(lv >> i & 1u) : run && (P.trig[9u + i - NPT][st >> 3] >> (st & 7) & 1), mu = i < NPT && (eng_mute >> i & 1u);
        x = 2 + (int32_t)i * 15;
        key_(x, 5, 12, 15, i == part ? 2u : on && !mu ? 1u : 0u);
        txt_c(x + 6, 4, &FONT_XS, i >= NDR && i < NPT ? PART_SH[i] + 1 : i == P_DACC ? "A" : i == P_SACC ? "A" : i >= D6A ? (i == D6A ? "6" : i == D6B ? "6" : "7") : PART_SH[i], mu ? COL_KEYD : COL_INK);
        if (i == D6B || i == D7B) cv_rect(x + 3, 18, 7, 1, COL_INK);                 /* the B of a pair is underlined */
    }
    if (run && ui.steps == 0) base = st / P.last * P.last; else base = steps_pos();
    for (i = 0; i < 16u; i++) {
        uint32_t s = (uint32_t)base + i;
        int on, here = run && st == (int32_t)s;
        x = 3 + (int32_t)i * 14 + (int32_t)(i >> 2) * 4;
        if (P.beat >= BT_8T) x = 3 + (int32_t)i * 17 + (int32_t)(i / 3u) * 7;
        if (i >= P.last) { if (P.beat < BT_8T) { cv_rect(x, 27, 12, 24, COL_BLUE_LO); cv_rect(x, 51, 12, 1, COL_BLUE_HI); } continue; }
        on = step_on(s);
        key_(x, 27, 12, 24, on != here ? 2u : here ? 1u : 0u);
        if (ui.kstep == s + 1u) cv_rect(x, 53, 12, 1, COL_PRINT);
        else if (P.trig[part < NDR || part == P_DACC ? 9 : 10][s >> 3] >> (s & 7u) & 1) cv_rect(x + 4, 53, 4, 1, COL_PRINT);
    }
    for (i = 0; i < 8u; i++) {           /* the bars: red the one on the keys, green the one playing */
        x = 60 + (int32_t)i * 16;
        cv_rect(x, 56, 6, 5, COL_BLACK);
        if (i < P.len) cv_rect(x + 1, 57, 4, 3, run && i == (uint32_t)(st / P.last) ? RGB(90, 236, 84) : i == (uint32_t)(base / P.last) ? COL_REC : COL_LAMP);
    }
    cv_blit(0, 178);
}

/* the start: the display lights and spells the name, two tubes warm up, the step keys come on one by one. The FM-1 plays
 * from the first moment; anything touched ends it. The update loader's screen (loader/ldr_screen.c) has the same tubes. */
#include "loader/tube.h"
#define INTRO_MS 2300
static uint8_t intro_on;
static uint32_t intro_t0;
static uint32_t ramp(int32_t ms, int32_t from, int32_t len) { ms = (ms - from) * 256 / len; return ms < 0 ? 0u : ms > 256 ? 256u : (uint32_t)ms; }
static uint16_t between(uint32_t r0, uint32_t g0, uint32_t b0, uint32_t r1, uint32_t g1, uint32_t b1, uint32_t f)
{
    return RGB((r0 * (256u - f) + r1 * f) >> 8, (g0 * (256u - f) + g1 * f) >> 8, (b0 * (256u - f) + b1 * f) >> 8);
}
static void draw_intro(int32_t ms)
{
    static const char NAME[7] = "TRIODE";
    uint32_t i, x, y, lamp = ramp(ms, 80, 320), heat = ramp(ms, 350, 1500), lit = ramp(ms, 700, 1300) * 16u >> 8;
    uint16_t glass = between(40, 46, 36, 198, 209, 170, lamp), ghost = between(38, 43, 34, 186, 198, 158, lamp), pal[16];
    if (ms > 1500) { int32_t f = (ms * 7) & 255; heat = heat * (uint32_t)(244 + (f < 128 ? f : 255 - f) / 10) >> 8; }       /* alive, not a lamp */
    cv_begin(240, 100, COL_BLACK);
    cv_rect(0, 0, 240, 1, COL_BLUE_HI); cv_rect(0, 0, 1, 100, COL_BLUE_HI); cv_rect(0, 98, 240, 2, COL_BLUE_LO);
    cv_rect(5, 5, 230, 90, glass);
    for (i = 0; i < 6u; i++) {
        int on = ms > 300 + (int32_t)i * 130;
        uint32_t ch = (uint32_t)NAME[i] - 32u;
        for (x = 0; x < 5u; x++) for (y = 0; y < 8u; y++)
            if (y < 7u) cv_rect(15 + (int32_t)(i * 6u + x) * 6, 14 + (int32_t)y * 6, 5, 5, on && (DOTS[ch][x] >> y & 1u) ? COL_INK : ghost);
    }
    if (ms > 1150) { txt_c(120, 68, &FONT_XS, "HALFBOX SERIES   " APP_VERSION, COL_INK); }
    cv_blit(0, 0);
    cv_begin(240, 78, COL_BG);
    metal(78, 100);
    cv_rect(44, 4, 152, 70, COL_BLACK);
    for (i = 0; i < 16u; i++) {                             /* red comes first, as in what glows */
        const uint8_t *k = TUBE_RGB[i];
        uint32_t late = heat * heat >> 8, r = k[0] * (256u - heat) + k[3] * heat, g = k[1] * (256u - late) + k[4] * late, b = k[2] * (256u - late) + k[5] * late;
        pal[i] = RGB(r >> 8, g >> 8, b >> 8);
    }
    for (y = 0; y < TUBE_H; y++) for (x = 0; x < TUBE_W; x++) {
        uint32_t q = y * TUBE_W + x, b = TUBE_PX[q >> 1];
        uint16_t c = pal[q & 1u ? b & 15u : b >> 4];
        cv_pset(64 + (int32_t)x, 10 + (int32_t)y, c); cv_pset(128 + (int32_t)x, 10 + (int32_t)y, c);
    }
    cv_blit(0, 100);
    cv_begin(240, 62, COL_BG);
    metal(62, 178);
    cv_rect(0, 0, 240, 1, COL_PRINT);
    for (i = 0; i < 16u; i++) {
        key_(2 + (int32_t)i * 15, 5, 12, 15, 0u);
        key_(3 + (int32_t)i * 14 + (int32_t)(i >> 2) * 4, 27, 12, 24, i < lit ? 2u : i == lit && ms > 700 ? 1u : 0u);
    }
    cv_blit(0, 178);
}
