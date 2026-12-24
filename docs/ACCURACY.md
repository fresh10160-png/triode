# How close it is, and how that is known

**From Korg's manuals** (as written there): the parts and their controls, all sixteen oscillator types with what EDIT 1 and 2 do
and their ranges, the drum pitch list, the filter's four types, six modulation shapes and targets, the sixteen effects with
their parameters, routing (stereo, mono, crossed) and chains, the grain shifter's table of intervals, swing, rolls, accents,
motion (smooth, trig hold, switches always trig hold), legato without a new EG, the 31 scales, MIDI controller numbers.

**Measured from recordings of an EMX-1** (207 drum sounds at 0, 50 and 100 % TUBE GAIN, published by R. Lopez Dato):
- the tubes' curve: 47 drums laid over each other; this one is within 0.005 of full scale at the points tested.
- the drums: a search chose, for each name, out of 4800 public-domain recordings and worked-out circuits the one nearest to
  the original's spectrum over time (docs/SOUNDS.md). The same kind of sound, not the same sound.
  No recording of an EMX-1 is in the source or in the firmware.

**An EMX-1's own patterns** come in through the phone (`Emx.kt`, after Korg's MIDI implementation 1.2): notes, gates, knobs, effects,
motion, swing and accents one to one; the outputs, mutes and songs are left out, and the sounds are TRIODE's.

**Not documented, so chosen by ear and habit:** the filter's slope (24 dB an octave by default, 12 dB in the pattern settings),
exact cutoff frequencies, EG and LFO times, how drive bends, the effects' inner workings. The 72 sampled synth waves are
our own: twenty-two from public-domain recordings, the others sets of harmonics. The same names and jobs, not the same sound.

**Different on purpose:** one stereo output (no individual outs), no audio input yet (the AUDIO IN oscillator stays silent), and
songs are lists of patterns with a transpose, without recorded events. Oscillators run at twice the rate and alias less.
