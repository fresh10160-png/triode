/* SPDX-License-Identifier: MPL-2.0 */
/* A pattern made small: what differs from an empty one, runs of nothing counted. */
#pragma once
#include "engine.h"
uint32_t pat_pack(const pat_t *p, uint8_t *out, uint32_t room);  /* the bytes, 0: no room */
int pat_unpack(const uint8_t *in, uint32_t n, pat_t *p);         /* 0: all of it was there */
void pat_trim(pat_t *p);                                         /* nothing beyond the last step, no empty motion */
void pat_kill_step(pat_t *p, uint32_t part, uint32_t s);
