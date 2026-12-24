# Where the sounds come from

**Drums.** 207 names, each a one-shot at four bits a sample (`app/dsp/smp.c`, 129 of them, 22 to 44 kHz) with its own speed, fall,
low-pass, push and level (`app/tools/drums.txt`). Two kinds:

- recordings in the public domain: Michael Fischer's TR-808, Karoryfer's Frankensnare, Unruly, Swirly and Big Rusty Drums, the
  Versilian Community Sample Library, FreePats' percussion, Sonic Pi's samples, the uzu drum kit, Meadowlark's kicks, SAMPire's machines.
- circuits worked out on a computer at four times the rate (`models.py`): the well-known analog kicks, snares, claps, hats and toms.

`app/tools/samples/shots/SOURCES.tsv` says which is which. Out of 4800 candidates a search chose, for each name, the one nearest to
the measured course of the original's bands (207 recordings of an EMX-1), gave it an equalizer of a few dB, a fall and a push, and
let near ones share. None of Korg's sound is in the source or in the firmware.

**Synth waves.** Twenty-two are recordings with a loop, or made from them (piano, electric piano, FM piano, clav, marimba, vibraphone, tenor
saxophone, flute, violin, muted trumpet, trombone, strings, choir, pizzicato, guitars, basses, stabs, orchestra hit: `tones.py`), the others sets of harmonics.
Besides the above: VSCO 2 CE, a double bass by D. Smolken, J. Learman's Rhodes, FreePats' electric bass and guitars by
Karoryfer Samples, CC0 too.

**Whole sounds.** 96 for the synth parts (`app/tools/sounds.py`), each opened until its overtones have their place and set to the same
loudness, by this engine's own output.

**Patterns.** 31 and an empty one (`app/tools/make_patterns.py`); each part is heard alone by the tool and set to its place under the kick.

**The FM-1's loudspeaker.** With nothing in the headphone jack, what lies under 165 Hz is taken out and heard by its overtones instead, and
a limiter keeps the rest clean (`app/dsp/spk.h`). GLO, SETUP, VOICED turns it off. Headphones and the cable get everything.
