# Where the sounds come from

**Drums.** 207 names, each made here on a computer: metal (sums of partials that do not fit together), noise, sines and gliding bodies,
led band by band along the outline that was measured on the original's sound of that name (`app/tools/samples/own`,
`app/tools/outline.py`). The numbers of the outline are all that comes from the original. One is not made that way: BigBreak, a loop
in the public domain (`app/tools/samples/shots/SOURCES.tsv`).

Most are kept in two parts (`own.tsv`): what lies low at a low rate, and the bright part at 32 to 44 kHz for as long as it is heard. Four
bits a sample for what has a pitch, three or two for noise, where the coding's own noise is only a little more of the same, six on a
logarithmic scale for metal (`bitn.py`, `logq.py`). Each has its own speed, fall, low-pass, push and level (`app/tools/drums.txt`).
None of Korg's sound is in the source or in the firmware.

**Synth waves.** Twenty-two are recordings with a loop, or made from them (piano, electric piano, FM piano, clav, marimba, vibraphone, tenor
saxophone, flute, violin, muted trumpet, trombone, strings, choir, pizzicato, guitars, basses, stabs, orchestra hit: `tones.py`), the others sets of harmonics.
Besides the above: VSCO 2 CE, a double bass by D. Smolken, J. Learman's Rhodes, FreePats' electric bass and guitars by
Karoryfer Samples, CC0 too.

**Whole sounds.** 96 for the synth parts (`app/tools/sounds.py`), each opened until its overtones have their place and set to the same
loudness, by this engine's own output.

**Patterns.** @N@ and an empty one (`app/tools/make_patterns.py`); each part is heard alone by the tool and set to its place under the kick,
where that kind of part stands in recordings of the original; `app/tools/tuned.json` has what was turned after that.

**The last touch.** A small room round all that is not bass, a little width, and a soft curve under three and a half kilohertz, as on
tape (`app/dsp/room.h`, `warm.h`). GLO, SETUP, FINISH turns the three off. What is added on the left is taken away on the right, so one
loudspeaker has the plain sound back.

**The FM-1's loudspeaker.** With nothing in the headphone jack, what lies under 165 Hz is taken out and heard by its overtones instead, and
a limiter keeps the rest clean (`app/dsp/spk.h`). GLO, SETUP, VOICED turns it off. Headphones and the cable get everything.
