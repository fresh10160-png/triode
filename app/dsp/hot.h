/* SPDX-License-Identifier: MPL-2.0 */
/* What runs from RAM: the parts' own loops, out of the way of the flash cache, which the two cores share. Code there may call none in the flash, so its helpers
 * are all part of it. */
#pragma once
#include "plat.h"
#define inline __inline__ __attribute__((always_inline))
#include "fastmath.h"
#undef inline
#define HOT PLAT_RAM_CODE
#define FAR(f) PLAT_FAR(f)
#ifdef __clang__
#define TURN _Pragma("clang loop unroll_count(4)")      /* a loop's branch costs as much as three sums */
#else
#define TURN
#endif
