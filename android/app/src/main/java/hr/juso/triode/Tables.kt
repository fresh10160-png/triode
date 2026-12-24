// SPDX-License-Identifier: MPL-2.0
// made by app/tools/make_app_tables.py from the firmware
package hr.juso.triode

/** where things are in a pattern */
object O {
    const val NAME = 4
    const val BPM = 12
    const val LEN = 14
    const val BEAT = 15
    const val LAST = 16
    const val SWING = 17
    const val ROLL = 18
    const val SCALE = 19
    const val CENTRE = 20
    const val CHAIN = 21
    const val FX = 22
    const val LPF = 34
    const val Q = 38
    const val TRIG = 550
    const val NOTE = 726
    const val GATE = 1366
    const val MOTP = 2006
    const val MOTQ = 2030
    const val MOT = 2054
    const val SIZE = 5128
}
/** a part's parameters */
object Q {
    const val WAVE = 0
    const val PITCH = 1
    const val EGT = 2
    const val PAN = 3
    const val LEVEL = 4
    const val AMPEG = 5
    const val ROLL = 6
    const val SEND = 7
    const val FX = 8
    const val MSPD = 9
    const val MDEP = 10
    const val MTYPE = 11
    const val MDST = 12
    const val MSYNC = 13
    const val OSC = 14
    const val ED1 = 15
    const val ED2 = 16
    const val TUNE = 17
    const val CUT = 18
    const val EGI = 19
    const val RES = 20
    const val DRV = 21
    const val FTYPE = 22
    const val SWING = 23
    const val ACC = 24
    const val MOT = 25
    const val GLIDE = 26
    const val MUTE = 27
}
object Names {
    val DRUM = arrayOf("BD-Dark", "BD-99 1", "BD-99 2", "BD-Syn1", "BD-Syn2", "BD-Syn3", "BD-Syn4", "BD-Syn5", "BD-Syn6", "BD-Syn7", "BD-Syn8", "BD-Syn9", "BD-Syn10", "BD-Dist1", "BD-Dist2", "BD-Dist3", "BD-Dist4", "BD-Dist5", "BD-Dist6", "BD-Dist7", "BD-Squas", "BD-88 1", "BD-88 2", "BD-Digi", "BD-DDD1", "BD-DDD2", "BD-Lynn", "BD-Dry1", "BD-Dry2", "BD-Dry3", "BD-Dry4", "BD-Soft", "BD-Hip", "BD-R&B", "BD-Jazz", "BD-Break", "BD-Ambi", "BD-Def", "BD-D&B1", "BD-D&B2", "BigBreak", "SD-99 1", "SD-99 2", "SD-99 3", "SD-99 4", "SD-99 5", "SD-88 1", "SD-88 2", "SD-88 3", "SD-Syn1", "SD-Syn2", "SD-77", "SD-Lynn", "SD-Disco", "SD-Dry1", "SD-Dry2", "SD-Dry3", "SD-Dry4", "SD-Dry5", "SD-Dry6", "SD-Ambi1", "SD-Ambi2", "SD-Ambi3", "SD-Picl1", "SD-Picl2", "SD-Picl3", "SD-Bras1", "SD-Bras2", "SD-Crckl", "SD-Brk1", "SD-Brk2", "SD-Brk3", "SD-Brk4", "SD-D&B", "SD-Clap1", "SD-Clap2", "SD-R&B1", "SD-R&B2", "SD-R&B3", "SD-R&B4", "SD-R&B5", "RM-Ambi1", "RM-Ambi2", "RM-Dry", "RM-DDD", "RM-Lynn", "RM-88", "Clp-99 1", "Clp-99 2", "Clp-88 1", "Clp-88 2", "Clp-Nois", "Clp-R&B1", "Clp-R&B2", "HH-99 1C", "HH-99 1O", "HH-99 2C", "HH-99 2H", "HH-99 2O", "HH-99 3C", "HH-99 3O", "HH-88 C", "HH-88 O", "HH-Syn1C", "HH-Syn1H", "HH-Syn1O", "HH-Syn2C", "HH-Syn2O", "HH-Syn3C", "HH-Syn3O", "HH-Nrm1C", "HH-Nrm1O", "HH-Nrm2C", "HH-Nrm2O", "HH-CrspC", "HH-CrspO", "HH-OldC", "HH-OldO", "HH-LynnC", "HH-LynnO", "Rid-99 1", "Rid-99 2", "Rid-KPR", "Rid-Edg1", "Rid-Edg2", "Rid-Jazz", "Crs-99 1", "Crs-99 2", "Crs-Norm", "Crs-Spls", "Tom-99", "Tom-88", "Tom-Simm", "Tom-NrmH", "Tom-NrmL", "Tom-NrmF", "Tom-Jazz", "Bng-Hi", "Bng-Slap", "Bng-Lo1", "Bng-Lo2", "Cng-Hi1", "Cng-Hi2", "Cng-HiMt", "Cng-Lo1", "Cng-Lo2", "Cng-LoMt", "Cng-LynH", "Cng-LynL", "Timb-Hi1", "Timb-Hi2", "Timb-Lo1", "Timb-Lo2", "Timb-Rim", "Claves", "Cowbell", "ChaChaBl", "MamboBel", "Agogo", "Triangle", "Tambouri", "Junk1", "Junk2", "SleighBl", "Shaker1", "Shaker2", "Cabasa1", "Cabasa2", "Cabasa3", "Guiro-S", "Guiro-L", "Wbl-DDDH", "Wbl-DDDL", "Whistle", "Baya-Ghe", "Baya-Mt1", "Baya-Mt2", "Tbla-Na", "Tbla-Tin", "Tbla-Mt1", "Tbla-Mt2", "Djmb-1a", "Djmb-1b", "Djmb-1c", "Djmb-2a", "Djmb-2b", "Djmb-2c", "Udu", "Taiko-Op", "Taiko-Rm", "Tsuzumi", "GtrWah", "Zap1", "Zap2", "SynPerc1", "SynPerc2", "SynPerc3", "SynPerc4", "SynPerc5", "SynPerc6", "Rev-BD", "Rev-SD1", "Rev-SD2", "Rev-Crsh", "Scratch1", "Scratch2", "Scratch3")
    val PCM = arrayOf("Piano", "E.Piano", "Clav", "HsOrgan", "Organ", "Marimba", "Vibe", "Cymbell", "Flute", "AltoSax", "T.Sax", "Trumpet", "MuteTp", "BrassEns", "VoiceAh", "Choir", "VoiceWav", "Violin", "Strings", "Pizzicat", "F.Guitar", "A.Guitar", "MuteGtr", "FunkGtr", "Sitar", "A.Bass", "E.Bass", "HsBass", "PickBass", "SlapBass", "FMBass", "88Bass", "BoostSaw", "SawSqMix", "HPFSaw", "OctBass1", "OctBass2", "Saw5th", "Squ5th", "SynSin1", "SynSin2", "SynSin3", "SynSin4", "SynSin5", "SynWire1", "SynWire2", "Digi1", "Digi2", "Digi3", "Digi4", "SynVox1", "SynVox2", "Endless", "Syn-FX1", "Syn-FX2", "OrchHit", "BandHit1", "BandHit2", "DiscoHit", "RaveHit1", "RaveHit2", "RaveHit3", "RaveHit4", "RaveHit5", "RaveHit6", "CH-Piano", "CH-HsPia", "CH-EPian", "CH-Organ", "CH-Strgs", "CH-Gtr1", "CH-Gtr2", "DR-BDs", "DR-SDs", "DR-CymTm", "DR-Percs")
    val SCALE = arrayOf("Chroma", "Ionian", "Dorian", "Phrygi", "Lydian", "MixLyd", "Aeolia", "Locria", "MBlues", "mBlues", "Dim", "ComDim", "MPenta", "mPenta", "Raga1", "Raga2", "Raga3", "Spansh", "Gypsy", "Arabia", "Egypt", "Hawaii", "Pelog", "Japan", "Ryukyu", "Whole", "M3rd", "m3rd", "4th", "5th", "Octave")
    val SYNC = arrayOf("8/1", "4/1", "3/1", "2/1", "3/2", "1/1", "3/4", "1/2", "3/8", "1/3", "1/4", "3/16", "1/6", "1/8", "1/12", "1/16", "1/32", "1/64")
    val DLY = arrayOf("1/64", "1/48", "1/32", "1/24", "3/64", "1/16", "1/12", "3/32", "1/8", "1/6", "3/16", "1/4", "1/3", "3/8", "1/2", "2/3", "3/4", "1/1")
    val PART = arrayOf("DRUM 1", "DRUM 2", "DRUM 3", "DRUM 4", "DRUM 5", "DRUM 6A", "DRUM 6B", "DRUM 7A", "DRUM 7B", "SYNTH 1", "SYNTH 2", "SYNTH 3", "SYNTH 4", "SYNTH 5", "DRUM ACC", "SYN ACC")
    val PARTS = arrayOf("1", "2", "3", "4", "5", "6A", "6B", "7A", "7B", "S1", "S2", "S3", "S4", "S5", "DA", "SA")
    val OSC = arrayOf("WAVEFORM", "DUAL OSC", "CHORD", "UNISON", "RING MOD", "OSC SYNC", "CROSS MOD", "VPM", "WAVESHAPE", "ADDITIVE", "COMB", "FORMANT", "NOISE", "PCM+COMB", "PCM+WS", "AUDIO IN")
    val OSCED = arrayOf("SHAPE", "OSC2 PIT", "BALANCE", "OSC2 PIT", "CHORD", "VOICING", "DETUNE", "OSC1 PIT", "RING", "MOD PIT", "SHAPE", "SYNC PIT", "X-MOD", "MOD PIT", "DEPTH", "HARMONIC", "SHAPE", "OSC2 PIT", "OSC2 HRM", "OSC3 HRM", "FEEDBACK", "COMB PIT", "FORMANT", "OFFSET", "RATE", "COLOUR", "FEEDBACK", "COMB PIT", "SHAPE", "CHARACTR", "FEEDBACK", "COMB PIT")
    val FX = arrayOf("REVERB", "BPM DELAY", "SHORT DLY", "MOD DELAY", "GRAIN SHF", "CHO/FLG", "PHASER", "RING MOD", "TALKING", "PITCH SHF", "COMPRESS", "DISTORT", "DECIMATOR", "EQ", "LPF", "HPF")
    val FXED = arrayOf("TIME", "LEVEL", "TIME", "DEPTH", "TIME", "DEPTH", "TIME", "DEPTH", "SPEED", "BALANCE", "SPEED", "DEPTH", "SPEED", "DEPTH", "FREQ", "BALANCE", "FORMANT", "OFFSET", "PITCH", "BALANCE", "SENS", "ATTACK", "GAIN", "LEVEL", "FREQ", "BIT", "LOW", "HIGH", "CUTOFF", "RESO", "CUTOFF", "RESO")
    val CHORD = arrayOf("Maj", "6", "7", "M7", "7b5", "min", "m6", "m7", "mM7", "dim", "dim7", "m7b5", "aug", "aug7", "sus4", "7sus4")
    /** the empty pattern: how many, of what */
    val BLANK = intArrayOf(1, 84, 1, 82, 1, 68, 1, 49, 1, 73, 1, 110, 1, 105, 1, 116, 4, 32, 1, 20, 1, 5, 1, 1, 1, 0, 1, 16, 1, 50, 1, 2, 1, 13, 1, 60, 2, 0, 2, 60, 1, 0, 1, 1, 1, 74, 1, 60, 1, 0, 1, 5, 1, 30, 1, 40, 5, 0, 1, 1, 1, 64, 1, 127, 1, 64, 1, 100, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 7, 0, 1, 41, 1, 64, 1, 127, 1, 64, 1, 100, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 7, 0, 1, 87, 1, 64, 1, 127, 1, 64, 1, 100, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 7, 0, 1, 82, 1, 64, 1, 127, 1, 64, 1, 100, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 7, 0, 1, 130, 1, 64, 1, 127, 1, 64, 1, 100, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 7, 0, 1, 94, 1, 64, 1, 127, 1, 64, 1, 100, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 7, 0, 1, 95, 1, 64, 1, 127, 1, 64, 1, 100, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 7, 0, 1, 126, 1, 64, 1, 127, 1, 64, 1, 100, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 7, 0, 1, 120, 1, 64, 1, 127, 1, 64, 1, 100, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 8, 0, 1, 64, 1, 80, 1, 64, 1, 100, 4, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 8, 0, 1, 64, 1, 80, 1, 64, 1, 100, 4, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 8, 0, 1, 64, 1, 80, 1, 64, 1, 100, 4, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 8, 0, 1, 64, 1, 80, 1, 64, 1, 100, 4, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 8, 0, 1, 64, 1, 80, 1, 64, 1, 100, 4, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 8, 0, 1, 64, 1, 127, 2, 64, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 8, 0, 1, 64, 1, 127, 2, 64, 1, 1, 3, 0, 1, 40, 1, 64, 5, 0, 2, 64, 1, 127, 1, 64, 3, 0, 2, 1, 823, 0, 640, 3, 24, 255, 3098, 0)
}
