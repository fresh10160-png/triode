# Where the sounds come from

**Drums.** 207 names, each one or two one-shots at four bits a sample (`app/dsp/smp.c`, 103 of them), with its own speed, fall,
low-pass and push (`app/tools/drums.txt`). Two kinds:

- recordings in the public domain (CC0): Sonic Pi's samples (freesound.org), the Versilian Community Sample Library, VSCO 2 CE,
  Virtuosity Drums, Swirly Drums. `app/tools/samples/fetch.sh` names every file; `bank.py` says what was done to it.
- circuits worked out on a computer at four times the rate (`models.py`): the well-known analog kicks, snares, claps, hats, bells
  and toms, from how such circuits are known to work.

Which one-shot serves a name, how fast and how short, a search chose: nearest to the measured course of the original's bands
(207 recordings of an EMX-1, median 6.4 dB off). None of Korg's sound is in the source or in the firmware.

**Synth waves.** Eighteen are recordings with a loop, or made from them (piano, FM piano, clav, marimba, tenor saxophone, flute, muted
trumpet, trombone, strings, choir, pizzicato, guitars, basses, stabs, orchestra hit: `tones.py`), the others sets of harmonics.
Besides the above: a double bass by D. Smolken and guitars by Karoryfer Samples, CC0 too.

**Whole sounds.** 96 for the synth parts (`app/tools/sounds.py`), each opened until its overtones have their place and set to the same
loudness, by this engine's own output.

**Patterns.** 31 and an empty one (`app/tools/make_patterns.py`); each part is heard alone by the tool and set to its place under the kick.

**The FM-1's loudspeaker.** With nothing in the headphone jack, what lies under 165 Hz is taken out and heard by its overtones instead, and
a limiter keeps the rest clean (`app/dsp/spk.h`). GLO, SETUP, VOICED turns it off. Headphones and the cable get everything.
