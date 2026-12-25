/* SPDX-License-Identifier: MPL-2.0 */
/* The three effects of sixteen types, and the triodes after them. */
#pragma once
#include "engine.h"
void fx_mem(int16_t *m, uint32_t n);     /* the delays' memory, all three effects' */
void fx_reset(void);
/* a block: the tempo, and 128ths of a step the pattern stands at (grain shifter); before fx_run */
void fx_setup(uint32_t slot, uint32_t type, float e1, float e2, float bpm, float step_len);
void fx_run(uint32_t slot, float *l, float *r, uint32_t n);
void tube_run(float *l, float *r, uint32_t n, float gain);      /* gain 0..1, the knob */
extern float *fx_work;                   /* 1024 floats nobody else needs while the effects run */
extern const char *const DLY_NAME[];
uint32_t dly_index(float e);
