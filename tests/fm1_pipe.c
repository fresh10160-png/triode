/* SPDX-License-Identifier: MPL-2.0 */
/* A firmware of fm1-base waiting for an update, on a pipe: bsp/chip/ota.c itself over a flash kept in a file, for the
 * app's installer test (android InstallTest.kt). The update loader's half is bsp/tests/ldr_pipe.c on the same file.
 *   fm1_pipe init FLASH OLD.fwsc     the flash of an FM-1 with that package on it
 *   fm1_pipe run FLASH               answers who it is (-DFELUCCA_ID), takes the upgrade command; 0 when it restarts */
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <fcntl.h>
#include <time.h>
#include <unistd.h>
#include <sys/mman.h>
#include <sys/select.h>
#define FELUCCA_OTA_DRYRUN 0
static uint8_t *nor, in_b[8192], fr[8192];
static uint32_t in_n, fr_n, full, req, eof, committed;
static void poll_in(void)
{
    fd_set r; struct timeval tv = {0, 0}; uint8_t b[4096]; ssize_t n, i;
    FD_ZERO(&r); FD_SET(0, &r);
    if (eof || select(1, &r, 0, 0, &tv) <= 0) return;
    n = read(0, b, sizeof b);
    if (n <= 0) { eof = 1; return; }
    for (i = 0; i < n; i++) {
        if (b[i] == 0xF0) in_n = 0;
        if (in_n < sizeof in_b) in_b[in_n++] = b[i];
        if (b[i] == 0xF7) {
            if (in_n == 6 && in_b[1] == 0x22 && in_b[2] == 0x24 && in_b[3] == 0x35) req = 1;
            else if (!full && in_n > 2) { memcpy(fr, in_b + 1, in_n - 2); fr_n = in_n - 2; full = 1; }
            in_n = 0;
        }
    }
}
static int ota_wire_send(const uint8_t *p, uint32_t n) { fwrite(p, 1, n, stdout); fflush(stdout); return 0; }
static int ota_frame_get(const uint8_t **p, uint32_t *n) { poll_in(); if (!full) return 0; *p = fr; *n = fr_n; return 1; }
static void ota_frame_done(void) { full = 0; }
static uint32_t ota_now_ms(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return (uint32_t)(t.tv_sec * 1000 + t.tv_nsec / 1000000); }
static void ota_idle(void) { if (eof) exit(3); usleep(100); }
static int inside(uint32_t o, uint32_t n) { return o >= 0xE0000u && o + n <= 0xE5000u; }
static int ota_erase(uint32_t o) { if (!inside(o, 0x1000)) { fprintf(stderr, "ERASE %#x\n", o); exit(9); } memset(nor + o, 0xFF, 0x1000); return 0; }
static int ota_prog(uint32_t o, const void *p, uint32_t n) { uint32_t i; if (!inside(o, n)) { fprintf(stderr, "PROG %#x\n", o); exit(9); } for (i = 0; i < n; i++) nor[o + i] &= ((const uint8_t *)p)[i]; return 0; }
static int ota_fread(uint32_t o, void *p, uint32_t n) { memcpy(p, nor + o, n); return 0; }
static void ota_show(uint32_t s, int32_t c) { (void)s; (void)c; }
static void ota_commit(const uint8_t *p) { (void)p; committed = 1; }
#include "../base/bsp/chip/ota.c"
int main(int argc, char **argv)
{
    int fd = argc > 2 ? open(argv[2], O_RDWR | O_CREAT, 0644) : -1;
    if (fd < 0 || ftruncate(fd, 0x100000)) return 2;
    nor = mmap(0, 0x100000, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
    if (!strcmp(argv[1], "init")) {
        static uint8_t raw[0x200000], lg[0x200000], h[0x400]; FILE *f = fopen(argv[3], "rb"); size_t n; uint32_t i;
        if (!f) return 2;
        n = fread(raw, 1, sizeof raw, f);
        for (i = 0; i < 20; i++) memcpy(lg + i * 47, raw + i * 48, 47);
        memcpy(lg + 940, raw + 960, n - 960);
        memcpy(h, lg, sizeof h); ota_jl_enc(h, 0x40);
        memset(nor, 0xFF, 0x100000);
        for (i = 0; i < ota_rd16(h + 8); i++) { uint8_t *e = h + 0x40 + i * 0x50u; ota_jl_enc(e, 0x50); if (ota_rd16(e) == 0) { memcpy(nor, lg + ota_rd32(e + 8), 0x93000); return 0; } }
        return 2;
    }
    for (;;) {
        poll_in();
        if (eof) return 3;
        ota_service();
        if (req) { int rc; req = 0; rc = ota_session(); fprintf(stderr, "session %d\n", rc); if (committed) return 0; }
        usleep(200);
    }
}
