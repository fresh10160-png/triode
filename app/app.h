/* SPDX-License-Identifier: MPL-2.0 */
/* TRIODE's half of the contract with fm1-base (device/unity.c, host/plat_host.c) */
#pragma once
#include <stdint.h>
#define APP_GAIN(m) (((m) * (m) >> 12) * (m) >> 12)    /* MASTER's law: the cube, 18 dB down in the middle; the square was loud all the way */
#include "plat.h"
#define APP_NAME "TRIODE"
#ifndef APP_VERSION
#define APP_VERSION "0.6.0"
#endif
#define APP_SPLASH                       /* the boot screen is the start's first picture (screen.h draw_intro) */
#define APP_BLOCK 128u
#define APP_TOUCH
#define APP_CANVAS_PX (240u * 100u)
#define APP_SYSEX_BYTE
#define APP_SYSEX
int app_sysex(const uint8_t *p, uint32_t n);
#define APP_USB_CAPTURE
const int32_t *app_usb_capture(const int32_t *lr, uint32_t n);
enum { OBJ_SETTINGS, OBJ_PANEL, OBJ_SONG, OBJ_NOBJ };
#define APP_STORE_MAP {0xFC000u, 0xDC000u, 0xDA000u}
/* the 32 user patterns. The sounds have the flash up to 0xDA000 (fm1.toml), so 0xE5000 .. 0xFBFFF holds 23 sectors of 4 KB, a pattern in each,
 * and B24 .. B30 lie in the second halves of the last seven, behind B17 .. B23 (a pattern is 0.3 .. 1.5 KB as a rule); B31, B32 at 0xDE000 */
#define NUSER 32u
#define HALF 2048u
#define USER_BEHIND(s) ((s) >= 23u && (s) < 30u)
#define USER_FRONT(s) ((s) >= 16u && (s) < 23u)
#define USER_AT(s) ((s) < 23u ? 0xE5000u + (s) * 4096u : (s) < 30u ? 0xE5000u + ((s) - 7u) * 4096u + HALF : 0xDE000u + ((s) - 30u) * 4096u)
void app_init(void);
void app_render(int32_t *lr, uint32_t n, uint32_t master_q12);
void app_panic(void);
void app_ui_init(void);
void app_splash(void);
void app_frame(void);
void app_input_only(void);
void app_say(const char *a, const char *b);
void app_sysex_byte(uint8_t b);
#define APP_HOST_EXPECT
int app_expect(const char *what, int *got);
