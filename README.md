# TRIODE

**It comes in two halves. [1. The firmware, for the FM-1](https://fresh10160-png.github.io/triode/install/) · [2. The app, for the Android phone](https://github.com/fresh10160-png/triode/releases/download/v0.6.0/TRIODE-0.6.0.apk)**

> **Version 0.6.0 is a test version.** It runs in a simulator and on an emulated FM-1. Nobody has tried it on a real one yet.
> New in 0.6.0: all 207 drums made anew, a small room and a soft curve over the whole mix, 30 new or reworked patterns, and a tune to make yourself, Low Glow. Mended: a synth part could fall silent in a pattern after its key was let go while another part's was down, and some sounds chosen on the phone reached the FM-1 with the wrong wave. Your own patterns and songs stay. Where a song of yours plays a factory pattern, it plays the one that has that number now.
> Coming from a TRIODE before 0.4, install it from the new app and not from this page: the app carries your patterns over. The last one before the test versions: [0.4.2](https://fresh10160-png.github.io/triode/app/TRIODE-0.4.2.apk), with [its firmware](https://fresh10160-png.github.io/triode/firmware/triode-0.4.2.fwsc).
> Please report what goes wrong in the [issues](https://github.com/fresh10160-png/triode/issues).

A tube groovebox for the M-VAVE FM-1 and an Android phone, played as one instrument: the FM-1 makes all the sound and plays
alone too, the phone is the front panel. The second of the HALFBOX series, after [APM-5](https://github.com/fresh10160-png/apm5) and before
[NEXT-8](https://github.com/fresh10160-png/next-8):
old grooveboxes rebuilt as two halves.

[![TRIODE: the front panel, its tubes lit. Watch: one bar from nothing, two and a half minutes](site/img/film-play.jpg)](https://fresh10160-png.github.io/triode/#watch)

**[Install](https://fresh10160-png.github.io/triode/install/)** · **[Listen, watch, read](https://fresh10160-png.github.io/triode/)** ·
**[Try it in the browser](https://fresh10160-png.github.io/triode/emu/)** · **[Manual](https://fresh10160-png.github.io/triode/manual/)** · **[All of the playground](https://ungiftedkids.github.io/)**

It follows Korg's EMX-1 of 2003 as its owner's manual and service manual describe it.

- Nine drum parts (6A/6B and 7A/7B choke each other) with 207 drum sounds, made here in the measured outline of the original's (one is a public domain loop), none of them Korg's
- 96 whole sounds for the synth parts, a tap each
- What you touch on the phone is under the FM-1's four knobs at once
- Five synth parts, sixteen oscillator types, a filter of four types with drive, an EG, a modulation with six targets
- Three effects of sixteen types, chained if you like
- TUBE GAIN: two triodes, their curve measured from the original's output
- 1 to 128 steps, swing, rolls of 2, 3 or 4, accents for drums and for synths, 24 motion sequences a pattern
- An arpeggiator with ribbon and slider and 31 scales
- 30 factory patterns and an empty one, 32 of your own on the FM-1, any number on the phone, 16 songs
- The app puts the firmware on the FM-1 by itself, over the same cable
- MIDI by the original's controller numbers, clock in and out; the sound over USB, to hear or record on the phone

[How close it is](docs/ACCURACY.md) · [What the documents say](docs/FACTS.md) · [The link](PROTOCOL.md) · [The sounds](docs/SOUNDS.md)

## Tested

In fm1-base's simulator, on an emulation of the FM-1's chip, and the app against the same firmware. Version 0.6.0 has not been confirmed on a real FM-1 yet, and none beside an EMX-1. [docs/ACCURACY.md](docs/ACCURACY.md) says what is
documented, measured and estimated.

## What is where

- `app/dsp/` the sound, `app/app.c` the panel, the screen, MIDI and the phone, `app/tools/` makes the drums, waves and factory patterns
- `android/` the app, in Kotlin
- `site/` the site: `make.py`; `tests/` scripts for the simulator and the phone link
- `base/` [fm1-base](https://github.com/charlesvestal/fm1-base), a submodule

## Build

    git submodule update --init --recursive && base/tools/setup_toolchain.sh
    ./build.sh                                  # app/build/triode.fwsc
    sh tests/run_tests.sh
    cd android && gradle :app:assembleRelease   # takes the firmware along; TRIODE_KEY and TRIODE_PASS name your own signing key

The site: `./build.sh --release X.Y.Z`, `./build.sh --web --release X.Y.Z` (Emscripten), then `site/make.py X.Y.Z APK DEMO.mp3 FILM.mp4 OUT`.

## Licence

Built on [fm1-base](https://github.com/charlesvestal/fm1-base) by Charles Vestal and felucca-bsp by Leo Kuroshita. MPL-2.0 ([LICENSE](LICENSE)).
Korg, EMX-1, M-VAVE and FM-1 are names of their owners; TRIODE is not affiliated with any of them. You install it at your own risk.
