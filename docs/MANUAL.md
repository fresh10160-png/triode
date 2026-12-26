# TRIODE manual

![The front panel, on the phone](img/panel.webp)

## On the FM-1

![The FM-1's screen](img/fm1.png)

Switched on, the tubes take two seconds to warm. It plays from the first moment, and anything you touch ends the picture.

The first line shows the pattern and tempo, the next the part in hand and its sound, then what the four knobs do, then the
sixteen steps.

| Control | Does |
|---|---|
| SELECT | the part: drums 1 to 7B, synths S1 to S5, the two accents |
| ALGO | TUBE GAIN; with SEL held, the tempo |
| PRESET | the pattern (it changes at the pattern's end while playing); with SEL, eight at a time |
| K1 to K4 | what the screen says; with SEL, finely |
| GLO, fourth page | SPEAKER, VOICED (AUTO: the small loudspeaker spared what it cannot play, when no headphones are in; FLAT: never), VELOCITY, CLK OUT |
| GLO, last page | FINISH (a small room and a soft curve over the whole mix, as it leaves the box; OFF: neither), ARP CTRL |
| HOME, EDIT, ENV, LFO, FX, GLO | the pages; press again for the next one |
| SEQ | the white keys become the sixteen steps, the first nine black keys choose the drums, the last two the synths and the accents |
| hold a step | K1 note, K2 gate, K3 octave, K4 accent (synth parts) |
| OCT- OCT+ | the octave, or the bar while steps are on the keys |
| ARP | the white keys become the arpeggiator: which key is the pitch in the scale (for a drum, the speed), how hard it is pressed the gate |
| REC | notes and knobs go into the pattern; a knob is only kept where MOTION is on |
| SEL + REC | takes the part's motion out |
| SEL + white key | mutes that part |
| SAVE | first press: choose a place with PRESET and a name with K1 and K2; second press saves. SEL + SAVE brings back what was saved |

With a drum in hand the first nine white keys are its pads. GLO, fourth page: whether the FM-1's own speaker rests while the phone
listens (AUTO), clock out, velocity; the last: how the ribbon and slider share the arpeggiator.

## On the phone

**Touch, and the FM-1 follows.** Whatever part of the front you touch, its four controls are under the FM-1's KNOB 1 to 4 at once. Red
numbers on the phone show which is which, a red lamp the section. A part key brings that part's sound, cutoff, resonance and EG time
(a drum: sound, pitch, EG time, level). A section button on the FM-1 goes back to its own pages.

**Sounds.** The small window over the last step keys names the sound in hand: its arrows step, its name opens them all by kind, each
heard as you tap it.

**The dial** turns the control you touched last, one step at a time.

Plug the FM-1 in by USB; the app finds it. The front is worked as hardware of its kind is.

- **Display and dial.** The printed menu says what the dial can turn. The mode keys choose a column (again for the next line), the
  arrows a line, or touch the line itself. The dial turns round and round, or up and down from its middle; a tap is one step.
- **Knobs** turn by dragging up or down. The display shows the value, and ORIGINAL VALUE when it is as written. Two quick taps
  bring that value back. A small red light runs round a knob that motion is moving.
- **Part keys** play and choose a part. Hold MUTE or SOLO and press parts, or tap MUTE first and it stays on. Hold SOLO and turn the
  dial to transpose.
- **Step keys** switch steps on and off. For accents choose an ACCENT key first. On a synth part drag a step up or down for its
  note. KEYBOARD makes them play, PATTERN SET makes them choose patterns, STEP EDIT makes them choose a step for the dial.
- **SHIFT**, then a step key: what is printed under it. WRITE carries it out, STOP lets it go. SHIFT and WRITE rename; hold the
  reset key after SHIFT while it plays and the part is erased as it passes.
- **WRITE** asks where; the dial chooses, WRITE again saves. COMPARE brings back what was written.
- **RIBBON and slider**: the arpeggiator. Hold keys in KEYBOARD to give it a chord.
- **Tap the display** (or DISPLAY) and it opens over the upper half: patterns, settings, notes, motion, songs, sound. PLAY stays at
  its top. In NOTES a tap sets a note, a tap on it takes it out, and drawing along a row makes it longer; slide the keys at the left
  for other octaves.
- GLOBAL, BODY: the metal in blue, aluminium, black or red.

## One bar, from an empty pattern

![NOTES: the bass of Low Glow](img/notes.webp)

The [film](https://fresh10160-png.github.io/triode/#watch) makes one bar of Low Glow from nothing, and the recipe stands at its end. Start from Init, the last factory
pattern: its levels, places and effects are set so that what you tap in sits together at once. The whole tune is patterns A01 to A05,
and Song 1 plays them in order, if that place was empty.

![SONG: Low Glow](img/song.webp)

## Patterns from an EMX-1

PATTERNS, IN (or SHIFT and step key 13) reads a MIDI dump of an EMX-1 (.syx: one pattern or a bank) and its card file (.emx). One
pattern goes straight onto the panel; a bank lands under PHONE, with EMX-1 places for names: tap one to hear it, WRITE keeps it on
the FM-1. Everything in the pattern is taken over but outputs, mutes and songs; the sounds are TRIODE's own, so turn a level or two.

## Putting the firmware on the FM-1 from the phone

The app carries the firmware. No computer and no browser is needed.

1. Plug the FM-1 into the phone and switch it on. Close other music apps.
2. Tap the display, or SHIFT and step key 16. Press INSTALL.
3. Leave the cable in until it says DONE. The FM-1 shows UPDATING or stays dark, then starts by itself.

If the cable comes out while it is written, the FM-1 waits in its update mode: plug it in, press INSTALL, and it goes on from
there. ANOTHER FIRMWARE takes any FM-1 package (.fwsc) from the phone's files, M-VAVE's own too, which is the way back.
Coming from a TRIODE before 0.4 the app first takes your own patterns off the FM-1, keeps them on the phone (PATTERNS, PHONE) and
puts them back afterwards. What another firmware has saved can be lost.
