#!/bin/sh
# SPDX-License-Identifier: MPL-2.0
# The recordings tones.py starts from, all CC0 (public domain), into raw/. Then: tools/make_drums.py --samples
set -e
cd "$(dirname "$0")"; mkdir -p raw
get() { [ -s "raw/$4" ] || curl -sfL --create-dirs -o "raw/$4" "https://media.githubusercontent.com/media/$1/$2/$3" || curl -sfL -o "raw/$4" "https://raw.githubusercontent.com/$1/$2/$3"; }
get sgossner/VCSL c1ea7bcc3c73 'Membranophones/Struck%20Membranophones/Bass%20Drum%201/BDrumNew_hit_v7_rr1_Sum.wav' c_taiko.wav
get sfzinstruments/dsmolken.double-bass c2985eb64710 'pizz/pizz_d2_fa.wav' t_abs.wav
get sfzinstruments/karoryfer.shinyguitar 57243cca8527 'Samples/acoustic/c4_vl3_rr1_1.wav' t_agt.wav
get sgossner/VSCO-2-CE 440300901dfe 'Strings/Cello%20Section/susvib/susvib_G3_v3_1.wav' t_cel.wav
get sgossner/VCSL c1ea7bcc3c73 'Electrophones/TX81Z/Clavisynth/Clavisynth_C2_vl3.wav' t_clv.wav
get sfzinstruments/karoryfer.black-and-green-guitars b3b3249d37dc 'Samples/black/stac/staccato_c4_rr1.wav' t_fgt.wav
get sgossner/VSCO-2-CE 440300901dfe 'Woodwinds/Flute/expvib/LDFlute_expvib_C4_v1_1.wav' t_flu.wav
get sgossner/VCSL c1ea7bcc3c73 'Electrophones/TX81Z/FM%20Piano/FMPiano_C4_vl3.wav' t_fmp.wav
get sgossner/VCSL c1ea7bcc3c73 'Idiophones/Struck%20Idiophones/Marimba/Marimba_hit_Outrigger_C4_loud_01.wav' t_mar.wav
get sgossner/VSCO-2-CE 440300901dfe 'Brass/Trumpet/harmonM-sus/Sum_SHTrumpet_harmonM-sus_G%233_v1_rr1.wav' t_mut.wav
get sgossner/VCSL c1ea7bcc3c73 'Chordophones/Zithers/Grand%20Piano%2C%20Steinway%20B/Sus/JHPiano_Sus_Close_C4_vl4_rr1.wav' t_pia.wav
get sgossner/VSCO-2-CE 440300901dfe 'Strings/Viola%20Section/pizz/ViolaEns_pizz_C4_v2_rr1.wav' t_piz.wav
get sgossner/VCSL c1ea7bcc3c73 'Aerophones/Reed%20Aerophones/Tenor%20Saxophone/Vibrato/BrettTenor_Vib_Main_E3_var3.wav' t_sax.wav
get sgossner/VSCO-2-CE 440300901dfe 'Brass/Tenor%20Trombone/sus/tenortbn_sus_C%233_v1_1.wav' t_tbn.wav
get sgossner/VSCO-2-CE 440300901dfe 'Strings/Viola%20Section/susvib/ViolaEns_susvib_A3_v2_1.wav' t_vla.wav
get sgossner/VSCO-2-CE 440300901dfe 'Strings/Viola%20Section/susvib/ViolaEns_susvib_C4_v2_1.wav' t_vlc.wav
get sfzinstruments/karoryfer.swirly-drums c40dafe0011c 'Samples/crash/crash_vl11_rr1.wav' w_cr.wav
get sgossner/VCSL c1ea7bcc3c73 'Idiophones/Struck%20Idiophones/Vibraphone/Hard%20Mallets/Vibes_hard_B3_v2_rr1_Main.wav' t_vib.wav
get sgossner/VSCO-2-CE 440300901dfe 'Strings/Solo%20Violin/Arco%20Vib/LLVln_ArcoVib_C4_f.wav' t_vio.wav
get sfzinstruments/jlearman.jRhodes3d 4508215a0ec6 'jRhodes3d-mono/A_059__B3_4.flac' t_rho.flac
get freepats/electric-bass-YR 8dcb7ea9116f 'samples/pick/A.flac' t_pbs.flac
get freepats/electric-bass-YR 8dcb7ea9116f 'samples/finger/A.flac' t_fbs.flac
