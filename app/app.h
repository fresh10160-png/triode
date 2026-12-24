/* SPDX-License-Identifier: MPL-2.0 */
/* TRIODE's half of the contract with fm1-base (device/unity.c, host/plat_host.c) */
#pragma once
#include <stdint.h>
#include "plat.h"
#define APP_NAME "TRIODE"
#ifndef APP_VERSION
#define APP_VERSION "0.2.0"
#endif
#define APP_SPLASH_RGB RGB(150, 186, 240)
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
#define USER_AT 0x97000u                 /* the 64 user patterns, 4 KB each, to 0xD7000 */
#define NUSER 64u
void app_init(void);
void app_render(int32_t *lr, uint32_t n, uint32_t master_q12);
void app_panic(void);
void app_ui_init(void);
void app_frame(void);
void app_input_only(void);
void app_say(const char *a, const char *b);
void app_sysex_byte(uint8_t b);
#define APP_HOST_EXPECT
int app_expect(const char *what, int *got);
