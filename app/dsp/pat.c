/* SPDX-License-Identifier: MPL-2.0 */
#include "pat.h"
/* the empty pattern, byte by byte, without keeping one */
static uint8_t empty_at(uint32_t i)
{
    static pat_t e; static uint8_t ok;
    if (!ok) { eng_defaults(&e); ok = 1; }
    return ((const uint8_t *)&e)[i];
}
void pat_trim(pat_t *p)
{
    uint32_t i, k, n = pat_steps(p);
    for (k = n; k < NSTEP; k++) {
        for (i = 0; i < 11u; i++) p->trig[i][k >> 3] &= (uint8_t)~(1u << (k & 7u));
        for (i = 0; i < NSY; i++) { p->note[i][k] = 0; p->gate[i][k] = 3; }
    }
    for (i = 0; i < NSY; i++) for (k = 0; k < n; k++) if (!p->note[i][k]) p->gate[i][k] = 3;
    for (i = 0; i < NMOT; i++) for (k = p->motp[i] == 255u ? 0 : n; k < NSTEP; k++) p->mot[i][k] = 0;
    for (i = 0; i < NMOT; i++) if (p->motp[i] == 255u) p->motq[i] = 0;
}
uint32_t pat_pack(const pat_t *p, uint8_t *o, uint32_t room)     /* 0..127: that many + 1 bytes as they are; 128..: (n - 127) the same as empty; motion as steps from the last */
{
    const uint8_t *b = (const uint8_t *)p;
    uint32_t i = 0, n = 0, k, end = (uint32_t)sizeof *p, m0 = (uint32_t)offsetof(pat_t, mot);
#define X(i) ((uint8_t)((i) >= m0 && (((i) - m0) % NSTEP) ? b[i] - b[(i) - 1u] : b[i] ^ empty_at(i)))
    while (i < end) {
        for (k = 0; i + k < end && k < 128u && X(i + k) == 0u; k++) { }
        if (k) { if (n >= room) return 0; o[n++] = (uint8_t)(127u + k); i += k; continue; }
        for (k = 1; i + k < end && k < 128u && (X(i + k) || (i + k + 1u < end && X(i + k + 1u))); k++) { }
        if (n + k + 1u > room) return 0;
        o[n++] = (uint8_t)(k - 1u);
        while (k--) { o[n++] = X(i); i++; }
    }
#undef X
    return n;
}
int pat_unpack(const uint8_t *in, uint32_t n, pat_t *p)
{
    uint8_t *b = (uint8_t *)p;
    uint32_t i = 0, k, at = 0, end = (uint32_t)sizeof *p, m0 = (uint32_t)offsetof(pat_t, mot);
    while (at < n && i < end) {
        uint32_t c = in[at++], lit = c < 128u;
        k = lit ? c + 1u : c - 127u;
        while (k-- && i < end) {
            uint8_t v = lit && at < n ? in[at++] : 0u;
            b[i] = i >= m0 && ((i - m0) % NSTEP) ? (uint8_t)(b[i - 1u] + v) : (uint8_t)(v ^ empty_at(i));
            i++;
        }
    }
    if (i < end || p->magic != PAT_MAGIC) { eng_defaults(p); return -1; }
    return 0;
}
