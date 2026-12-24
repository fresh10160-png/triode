/* SPDX-License-Identifier: MPL-2.0
 * Copyright (C) 2026 hdavid, Juso */
/* TRIODE's update screen (app/loader/ldr_screen.c) on felucca-bsp's model of the panel (bsp/tests/ldr_screen_test.c):
 * what is sent lands in a 240x240 frame and is read back. The lines and the percentage; sixteen keys and the tubes'
 * heat that only grow; "USB LOST" after 2 s of silence in an install, never before or after one; nothing sent when
 * nothing changes. With an argument: 101 frames, 0 to 100 %, and DONE, into that folder. */
#include <stdio.h>
#include <stdint.h>
#include <string.h>
static uint16_t frame[240][240];
static uint32_t win[4], wx, wy, sent, most, bad;
static uint8_t cmd, inits;
static void fm1_lcd_hw_init(void) { inits++; }
static void fm1_delay_ms(uint32_t ms) { (void)ms; }
static void fm1_lcd_wait(void) {}
static void fm1_lcd_deselect(void) {}
static void fm1_lcd_send_cmd(uint8_t c) { cmd = c; sent++; if (c == 0x2C) wx = win[0], wy = win[2]; }
static void fm1_lcd_send_data(const void *p, uint32_t n)
{
    const uint8_t *b = p;
    uint32_t i;
    sent += n;
    if (cmd == 0x2A || cmd == 0x2B) { uint32_t *w = win + (cmd == 0x2B ? 2 : 0); w[0] = (uint32_t)b[0] << 8 | b[1]; w[1] = (uint32_t)b[2] << 8 | b[3]; return; }
    if (cmd != 0x2C) return;
    if (win[1] > 239u || win[3] > 239u) bad++;
    for (i = 0; i + 1 < n; i += 2) {
        if (wx < 240 && wy < 240) frame[wy][wx] = (uint16_t)(b[i] << 8 | b[i + 1]); else bad++;
        if (++wx > win[1]) wx = win[0], wy++;
    }
}
#define LDR_SCREEN_TEST 1
#include "../app/loader/ldr_screen.c"
static int fails;
#define CHECK(c, ...) do { if (!(c)) { fails++; printf("FAIL line %d: ", __LINE__); printf(__VA_ARGS__); printf("\n"); } } while (0)
/* s, centred, is all there is in the band: x0..x1, 7 * scale rows; gap: a point's own last row and column stay empty */
static int line_is(uint32_t y, const char *s, uint32_t scale, uint16_t bg, uint16_t fg, uint32_t x0, uint32_t x1, uint32_t gap)
{
    uint32_t len = (uint32_t)strlen(s), w = len ? len * 6u * scale - scale : 0, l = (240u - w) / 2u, x, r, f;
    if (gap) l = (240u - 23u * scale) / 2u + (4u - len) * 3u * scale;
    for (r = 0; r < 7u * scale; r++) for (x = x0; x < x1; x++) {
        uint16_t want = bg;
        if (x >= l && x < l + w && (x - l) % (6u * scale) < 5u * scale && r % scale < scale - gap && (x - l) % scale < scale - gap)
            for (f = 0; f < sizeof SCR_FONT / sizeof SCR_FONT[0]; f++)
                if (SCR_FONT[f].c == s[(x - l) / (6u * scale)] && SCR_FONT[f].rows[r / scale] & (0x10u >> ((x - l) % (6u * scale) / scale))) want = fg;
        if (frame[y + r][x] != want) { printf("  \"%s\": pixel (%u, %u) is %04x, not %04x\n", s, x, y + r, frame[y + r][x], want); return 0; }
    }
    return 1;
}
static uint32_t keys(uint16_t c) { uint32_t i, n = 0; for (i = 0; i < 16u; i++) n += frame[SCR_KEY_Y + 4u][scr_key_x(i) + 5u] == c; return n; }
static uint32_t light(void) { uint32_t x, y, n = 0; for (y = 97; y < 159; y++) for (x = 64; x < 176; x++) n += frame[y][x] >> 11; return n; }
static void screen(const char *big, const char *small, const char *pc, uint32_t lit, int line)
{
    CHECK(line_is(SCR_BIG_Y, big, 3, SCR_GLASS, SCR_INK, 8, 232, 0), "(%d) \"%s\"", line, big);
    CHECK(line_is(SCR_SMALL_Y, small, 2, SCR_BG, SCR_FG, 0, 240, 0), "(%d) \"%s\"", line, small);
    CHECK(line_is(SCR_POWER_Y, strcmp(big, "DONE") ? "DO NOT POWER OFF" : "", 2, SCR_BG, SCR_FG, 0, 240, 0), "(%d) the power line", line);
    CHECK(line_is(SCR_PC_Y, pc, 5, SCR_GLASS, SCR_INK, 8, 232, 1), "(%d) \"%s\"", line, pc);
    CHECK(keys(SCR_LIT) == lit, "(%d) %u keys lit, not %u", line, keys(SCR_LIT), lit);
}
static void ticks(uint32_t n) { while (n--) ldr_screen_tick(); }
static void dump(const char *dir, uint32_t n)
{
    char p[300]; FILE *f; uint32_t i;
    snprintf(p, sizeof p, "%s/u%03u.ppm", dir, n);
    if (!(f = fopen(p, "wb"))) return;
    fprintf(f, "P6\n240 240\n255\n");
    for (i = 0; i < 240u * 240u; i++) { uint32_t c = frame[i / 240u][i % 240u]; fputc((int)((c >> 11) * 255u / 31u), f); fputc((int)((c >> 5 & 63u) * 255u / 63u), f); fputc((int)((c & 31u) * 255u / 31u), f); }
    fclose(f);
}
int main(int argc, char **argv)
{
    uint32_t i, l0, l1;
    ldr_screen_init();
    CHECK(inits == 1, "the panel is started once");
    screen("UPDATING", "DO NOT UNPLUG", "0%", 0, __LINE__);
    if (argc > 1) { for (i = 0; i <= 100u; i++) { ldr_screen_progress(i ? i : 0, 100); dump(argv[1], i); } ldr_screen_done(); dump(argv[1], 101); return 0; }
    sent = 0;
    ticks(SCR_SWEEP_POLLS - 1u);
    CHECK(sent == 0 && keys(SCR_HALF) == 0, "%u bytes before the first sweep step", sent);
    for (i = 0; i < 40u; i++) { ticks(i ? SCR_SWEEP_POLLS : 1); CHECK(keys(SCR_HALF) == 1u && scr_sweep == i % 16u + 1u, "sweep step %u: %u keys", i, keys(SCR_HALF)); }
    screen("UPDATING", "DO NOT UNPLUG", "0%", 0, __LINE__);
    ldr_screen_progress(0, 1);
    CHECK(keys(SCR_HALF) == 0, "the sweep is gone");
    sent = 0; l0 = light();
    ticks(SCR_SWEEP_POLLS * 3u);
    CHECK(sent == 0, "%u bytes: the sweep in an install", sent);
    ldr_screen_heard(); ldr_screen_progress(42, 100);
    screen("UPDATING", "DO NOT UNPLUG", "42%", 6, __LINE__);
    l1 = light(); CHECK(l1 > l0, "the tubes are warmer");
    sent = 0;
    ldr_screen_progress(42, 100); ldr_screen_progress(4201, 10000);
    for (i = 0; i < 10u; i++) { ticks(SCR_LOST_POLLS - 1u); ldr_screen_heard(); }
    ticks(SCR_LOST_POLLS - 1u);
    CHECK(sent == 0, "%u bytes for no change", sent);
    ticks(1);
    screen("USB LOST", "RECONNECT THE CABLE", "42%", 6, __LINE__);
    sent = 0; ticks(10u * SCR_LOST_POLLS); CHECK(sent == 0, "%u bytes while lost", sent);
    ldr_screen_heard();
    screen("UPDATING", "DO NOT UNPLUG", "42%", 6, __LINE__);
    sent = 0; ldr_screen_heard(); ldr_screen_progress(0, 1); ldr_screen_progress(10, 100);
    CHECK(sent == 0 && light() == l1, "%u bytes for a smaller step", sent);
    for (i = 43; i <= 100u; i++) { char t[8]; sent = 0; ldr_screen_progress(i, 100); if (sent > most) most = sent; snprintf(t, sizeof t, "%u%%", i); screen("UPDATING", "DO NOT UNPLUG", t, i * 16u / 100u, __LINE__); }
    CHECK(most < 26000u, "at most %u bytes a step", most);
    ldr_screen_done(); screen("DONE", "RESTARTING", "100%", 16, __LINE__);
    sent = 0; ticks(3 * SCR_LOST_POLLS); ldr_screen_heard(); CHECK(sent == 0, "%u bytes after done", sent);
    scr_on = 0, scr_shown = 0, scr_pc = 0, scr_state = 0, scr_armed = 0, scr_quiet = 0, scr_wait = 0, scr_sweep = 0, scr_heat = 0;
    ldr_screen_init(); ldr_screen_progress(7, 10); ldr_screen_done(); screen("DONE", "RESTARTING", "100%", 16, __LINE__);
    CHECK(!bad, "%u pixels off the panel", bad);
    printf("%s; at most %u bytes a step\n", fails ? "FAILED" : "ok", most);
    return fails != 0;
}
