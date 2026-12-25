/* SPDX-License-Identifier: MPL-2.0 */
/* The air around the machine: a small room for all that is not bass (six early walls, four lines that go on for two thirds of a second) and a little width: what
 * is added on the left is taken away on the right, so one loudspeaker has the plain sound back. At half the rate: a room is dull anyway. */
#pragma once
#define RM_N 1024u
static int16_t RMM[6][RM_N] PLAT_POOL;
static struct { uint32_t w; float lo, up, dm[4], ph, pl, pr; } rm;
static void room_run(float *L, float *R, uint32_t n, float amt, float wide)
{
    static const uint16_t LEN[4] = {593, 717, 849, 989};
    static const float G[4] = {0.7600f, 0.7180f, 0.6750f, 0.6310f};     /* 60 dB in two thirds of a second, halved by the matrix below */
    const uint32_t m = RM_N - 1u;
    uint32_t i, k;
    float off, d;
    rm.ph += 0.37f * (float)n * (1.0f / SR); if (rm.ph >= 1.0f) rm.ph -= 1.0f;
    off = 215.0f + 35.0f * (rm.ph < 0.5f ? 4.0f * rm.ph - 1.0f : 3.0f - 4.0f * rm.ph); k = (uint32_t)off; d = off - (float)k;
    for (i = 0; i < n; i += 2u) {
        const uint32_t w = rm.w;
        const int16_t *e = RMM[0], *y = RMM[5];
        float x = 0.25f * (L[i] + L[i + 1u] + R[i] + R[i + 1u]), a[4], h, l, r, s, z;
        uint32_t j;
        rm.lo += 0.062f * (x - rm.lo); h = x - rm.lo; rm.up += 0.80f * (h - rm.up); x = rm.up * 16000.0f;                  /* from 220 Hz to 6 kHz */
        RMM[0][w & m] = (int16_t)(int32_t)(x > 32000.0f ? 32000.0f : x < -32000.0f ? -32000.0f : x);
        l = 0.62f * (float)e[(w - 199u) & m] + 0.46f * (float)e[(w - 441u) & m] - 0.36f * (float)e[(w - 713u) & m];
        r = 0.62f * (float)e[(w - 261u) & m] - 0.46f * (float)e[(w - 371u) & m] + 0.36f * (float)e[(w - 831u) & m];
        for (j = 0; j < 4u; j++) { float v = (float)RMM[1u + j][(w - LEN[j]) & m]; rm.dm[j] += 0.75f * (v - rm.dm[j]); a[j] = rm.dm[j] * G[j]; }
        l += 0.8f * (a[0] - a[2]); r += 0.8f * (a[1] - a[3]);
        s = 0.5f * (a[0] + a[1] + a[2] + a[3]); z = x * 0.7f;
        for (j = 0; j < 4u; j++) { float v = a[j] - s + (j & 1u ? -z : z); RMM[1u + j][w & m] = (int16_t)(int32_t)(v > 32000.0f ? 32000.0f : v < -32000.0f ? -32000.0f : v); }
        z = h * 16000.0f; RMM[5][w & m] = (int16_t)(int32_t)(z > 32000.0f ? 32000.0f : z < -32000.0f ? -32000.0f : z);
        z = (float)y[(w - k) & m]; z = (z + d * ((float)y[(w - k - 1u) & m] - z)) * wide * (2.0f / 16000.0f);
        l = l * amt * (2.0f / 16000.0f) + z; r = r * amt * (2.0f / 16000.0f) - z;
        L[i] += 0.5f * (rm.pl + l); R[i] += 0.5f * (rm.pr + r); L[i + 1u] += l; R[i + 1u] += r; rm.pl = l; rm.pr = r;
        rm.w = w + 1u;
    }
}
