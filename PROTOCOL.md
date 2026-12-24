# The phone and the FM-1 as one instrument

Both hold the same pattern, `pat_t` in `app/dsp/engine.h` (5128 bytes), and send each other only what changes. Messages are SysEx
over USB-MIDI: `F0 7D 54 52 cmd data F7`. A number of two bytes has its high seven bits first. Pattern bytes go in sevens, each
seven after a byte with their top bits (bit 0 the first one's).

| From the phone | |
|---|---|
| 10 | hello: status and the whole pattern come back |
| 11 n | 0 stop, 1 play, 2 either, 3 the first step |
| 12 hi lo / 13 hi lo | a pattern (at the end of the one playing) / save to user place 0..31 |
| 15 n | record |
| 17 hi lo n (top b*7)* | n pattern bytes from this offset |
| 18 hi lo n | names of up to eight patterns |
| 1A title*12 (hi lo)*4 | the four knobs: a title and four places in the pattern (3FFE TUBE GAIN, 3FFF none), until a section button is pressed on the FM-1 |
| 19 p / 1D / 1E | the part in hand / the pattern as saved / the whole pattern again |
| 20 p n v / 21 p n | a note on part p / its end |
| 22 p r s | the arpeggiator: ribbon 1..127 or 0, slider + 64 |
| 23 / 24 hi lo | mutes / solos, a bit a part |
| 25 v / 26 hi lo / 27 p | TUBE GAIN / bend / a part's motion out (127: all) |
| 28 n / 29 n (pat+1 tr+64)* / 2A n / 2B t | song n on (0 off) / its list / asks for it / transpose |

| From the FM-1 | |
|---|---|
| 01 .. | status, on a change and every 0.4 s: flags (1 playing, 2 recording, 4 unsaved, 8 outside clock, 16 the phone has everything, 32 speaker resting, 64 steps on the keys), step, pattern, pattern asked for, parts sounding, mutes, solos, tube, part, version, saves, song, its place, turns, the four knobs' offsets (3FFF none, 3FFE tube), a sum of the pattern, CPU %, transpose + 64, factory patterns, user places |
| 02 hi lo n (used name)* | names, eight letters each |
| 03 n | frames taken, modulo 128: the phone keeps no more than twelve on the way |
| 04 hi lo n (top b*7)* | pattern bytes |
| 05 n (pat+1 tr+64)* | a song |

The sum settles what crosses on the cable: when it does not match with nothing on the way, the phone asks for the pattern again.
