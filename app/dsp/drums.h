/* SPDX-License-Identifier: MPL-2.0 */
/* made by tools/make_drums.py */
#pragma once
#include "drum.h"
extern const drum_t DRUM[207];
extern const char *const DRUM_NAME[207];
/* the sampled synth waves: where, samples, the loop from (65535: none), the first step, rate, the note it was */
typedef struct { uint32_t at; uint16_t n, loop; uint8_t ix; float rate, root; } tone_t;
extern const tone_t TONE[];
enum { TN_PIA, TN_EPN, TN_RHO, TN_CLV, TN_MAR, TN_VIB, TN_SAX, TN_FLU, TN_MUT, TN_BRS, TN_VIO, TN_STR, TN_CHO, TN_PIZ, TN_AGT, TN_FGT, TN_ABS, TN_EBS, TN_PBS, TN_RV1, TN_RV2, TN_ORH };
