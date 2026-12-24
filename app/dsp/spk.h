/* SPDX-License-Identifier: MPL-2.0 */
/* For the FM-1's own small loudspeaker, when nothing is in the headphone jack: what lies below its reach is taken out, so that the
 * cone does not rattle, and heard instead by overtones made from it (the ear fills in the note under them); then a limiter. */
#pragma once
static const float SPK_C[5][5] = {{0.96975076f, -1.93950153f, 0.96975076f, -1.95694826f, 0.95748914f}, {1.00000000f, -2.00000000f, 1.00000000f, -1.98162171f, 0.98216941f},       /* high-pass, 24 dB at 165 Hz */
    {0.00014419f, 0.00028837f, 0.00014419f, -1.96574975f, 0.96632649f}, {0.98104035f, -1.96208070f, 0.98104035f, -1.96172120f, 0.96244020f}, {0.00551890f, 0.01103779f, 0.00551890f, -1.77913052f, 0.80120610f}};                      /* the bass itself; its overtones, 190 .. 1100 Hz */
static struct { float z[7][2], env, mix; } spk;
static inline float spk_bq(float x, const float *c, float *z) { float y = c[0] * x + z[0]; z[0] = c[1] * x - c[3] * y + z[1]; z[1] = c[2] * x - c[4] * y; return y; }
static void spk_run(float *l, float *r, uint32_t n, int on)
{
    uint32_t i;
    float m = spk.mix, to = on ? 1.0f : 0.0f;
    if (m == 0.0f && !on) return;
    for (i = 0; i < n; i++) {
        float b = spk_bq(0.5f * (l[i] + r[i]), SPK_C[2], spk.z[0]), h = b * 5.0f, a, L, R, g;
        h = h > 1.0f ? 1.0f : h < -1.0f ? -1.0f : h;
        h = 1.5f * h - 0.5f * h * h * h + 0.55f * (b < 0.0f ? -b : b) * 5.0f;
        h = spk_bq(spk_bq(h, SPK_C[3], spk.z[1]), SPK_C[4], spk.z[2]) * 0.30f;
        L = (spk_bq(spk_bq(l[i], SPK_C[0], spk.z[3]), SPK_C[1], spk.z[4]) + h) * 1.55f;
        R = (spk_bq(spk_bq(r[i], SPK_C[0], spk.z[5]), SPK_C[1], spk.z[6]) + h) * 1.55f;
        a = L < 0.0f ? -L : L; g = R < 0.0f ? -R : R; if (g > a) a = g;
        spk.env = a > spk.env ? spk.env + (a - spk.env) * 0.06f : spk.env * 0.99985f;
        g = spk.env > 0.62f ? 0.62f / spk.env : 1.0f;
        L *= g; R *= g;
        L = L > 0.86f ? 0.86f : L < -0.86f ? -0.86f : L; R = R > 0.86f ? 0.86f : R < -0.86f ? -0.86f : R;
        m += (to - m) * 0.002f;
        l[i] += (L - l[i]) * m; r[i] += (R - r[i]) * m;
    }
    spk.mix = !on && m < 0.001f ? 0.0f : m;
}
