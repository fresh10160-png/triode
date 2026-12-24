# SPDX-License-Identifier: MPL-2.0
"""The sounds a synth part can be given in one go: an oscillator, its filter, envelope and modulation. Read by make_patterns.py,
which measures each one's loudness and writes app/dsp/sounds.h. (type, wave, then what differs from a plain sound)"""
eg = lambda to, sp, d: ('eg', to, sp, d)
soft = lambda sp=74: ('eg', 'amp', sp, -63)      # the modulation's own envelope upside down on the level: a slow start
S = {}
def g(cat, **k):
    for n, v in k.items(): S[n.replace('_', ' ').replace('8 8', '88').strip()] = (cat, v[0], v[1], v[2])
b = lambda o, w, **k: (o, w, k)
g('BASS', AcidSaw=b('wave', 'saw', cut=46, res=100, egi=34, env=78, drv=44, glide=50), AcidSqr=b('wave', 'pulse', cut=46, res=98, egi=34, env=76, drv=50, glide=50),
  MoogBass=b('dual', 'saw+squ', ed1=52, ed2=17, cut=50, egi=24, env=78, res=34, drv=48), FatOct=b('dual', 'saw+saw', ed1=60, ed2=17, cut=58, egi=22, env=74, res=24, drv=40),
  SubSaw=b('dual', 'sin+saw', ed1=30, ed2=64, cut=66, egi=10, env=88, drv=44), DeepSine=b('wave', 'sin', ed1=22, drv=52, cut=84), Reese=b('uni', 'saw3', ed1=64, cut=62, drv=46, mod=('tri', 'cut', 24, 10)),
  DubBass=b('dual', 'sin+squ', ed1=34, ed2=64, cut=58, drv=34), FM_Bass=b('vpm', 'sin', ed1=28, ed2=3, env=88, drv=20, mod=eg('ed1', 88, 34)), FM_Hard=b('vpm', 'sin', ed1=44, ed2=7, env=84, drv=34, mod=eg('ed1', 92, 40)),
  SyncBass=b('sync', 'saw', ed1=0, ed2=34, cut=70, egi=16, env=74, drv=40, mod=eg('ed2', 86, 30)), PulseBs=b('wave', 'pulse', ed1=46, cut=62, egi=20, env=74, drv=34, mod=('tri', 'ed1', 40, 14)),
  Rubber=b('wave', 'tri', ed1=52, cut=62, egi=22, env=76, res=44, drv=40), WobbleBs=b('uni', 'saw5', ed1=54, ed2=17, cut=50, res=52, drv=60, mod=('tri', 'cut', 92, 30, 1)),
  DistBass=b('ws', '2', ed1=70, ed2=17, cut=70, egi=14, env=80, res=30, drv=50), GrowlBs=b('cross', 'squ+saw', ed1=44, ed2=40, cut=58, res=62, egi=20, env=76, drv=70), HooverBs=b('uni', 'saw6', ed1=80, ed2=17, cut=84, drv=30),
  TechnoBs=b('cross', 'sin+sin', ed1=44, ed2=83, cut=80, env=72, drv=40), OrganBs=b('pcmw', 'HsOrgan', ed1=40, cut=90, egi=18, env=76, drv=40), HouseBs=b('pcmw', 'HsBass', ed1=60, cut=96, egi=14, env=78, drv=34),
  Upright=b('pcmw', 'A.Bass', cut=100, drv=20), E_Bass=b('pcmw', 'E.Bass', cut=104, drv=24), PickBass=b('pcmw', 'PickBass', cut=112, drv=46, egi=8, env=84), L_8_8_Bass=b('pcmw', '88Bass', ed1=54, drv=40, cut=110))
S['88 Bass'] = S.pop('L 88 Bass') if 'L 88 Bass' in S else S.pop(next(k for k in S if k.startswith('L ')))
g('LEAD', SawLead=b('wave', 'saw', ed1=16, ed2=68, cut=88, egi=14, env=96, hold=1, drv=30, glide=46), SqrLead=b('wave', 'pulse', ed1=30, ed2=67, cut=90, drv=20, glide=46),
  SuperSaw=b('uni', 'saw6', ed1=62, cut=106, drv=10), SyncLead=b('sync', 'saw', ed2=60, cut=100, drv=24, mod=('tri', 'ed2', 46, 24)), SyncSwp=b('sync', 'saw', ed2=40, cut=96, drv=30, mod=eg('ed2', 60, 50)),
  PWM_Lead=b('wave', 'pulse', ed1=50, ed2=67, cut=92, mod=('tri', 'ed1', 58, 30)), SineLead=b('wave', 'sin', ed1=16, drv=24, glide=70, mod=('tri', 'pitch', 62, 9)), FM_Lead=b('vpm', 'saw', ed1=34, ed2=7, cut=96, drv=14),
  DistLead=b('uni', 'saw3', ed1=40, cut=82, res=30, drv=104), Hoover=b('uni', 'saw6', ed1=92, ed2=17, cut=96, res=16, glide=56, mod=('tri', 'pitch', 66, 9)), TalkLead=b('form', '-', ed1=50, drv=20, mod=('tri', 'ed1', 58, 50)),
  ChipLead=b('wave', 'pulse', ed1=64, cut=120, mod=('tri', 'pitch', 64, 8)), RingLead=b('ring', 'saw+sin', ed1=90, ed2=83, cut=98), Scream=b('wave', 'saw', ed2=69, cut=70, res=96, drv=84, mod=('tri', 'cut', 30, 24)))
g('PLUCK', SawPluck=b('wave', 'saw', ed2=68, cut=54, egi=38, env=72, res=26), SqrPluck=b('wave', 'pulse', ed1=10, ed2=67, cut=52, egi=38, env=70, res=20), TrancePl=b('uni', 'saw6', ed1=56, cut=60, egi=34, env=74, res=18),
  ResoPluk=b('dual', 'saw+squ', ed1=50, ed2=68, cut=46, egi=40, env=70, res=84), FM_Pluck=b('vpm', 'sin', ed1=40, ed2=7, env=78, mod=eg('ed1', 98, 40)), FM_Bell=b('vpm', 'sin', ed1=48, ed2=13, env=92, mod=eg('ed1', 78, 30)),
  Glass=b('add', 'sin', ed1=11, ed2=19, env=84), CombPluk=b('comb', 'noise', ed1=116, ed2=0, env=86, cut=110, mod=eg('amp', 104, 40)), Kalimba=b('vpm', 'sin', ed1=30, ed2=22, env=80, mod=eg('ed1', 108, 40)),
  Marimba=b('pcmw', 'Marimba', env=88), Pizzicat=b('pcmw', 'Pizzicat', env=84), A_Guitar=b('pcmw', 'A.Guitar', env=94), FunkGtr=b('pcmw', 'FunkGtr'), Harp=b('add', 'tri', ed1=7, ed2=3, env=92, cut=84, egi=14))
g('CHORD', MinStab=b('chord', 'saw', ed1=40, cut=66, egi=30, env=76, res=22, drv=20), Min7Stab=b('chord', 'saw', ed1=56, cut=64, egi=30, env=76, res=22, drv=20), MajStab=b('chord', 'saw', ed1=0, cut=66, egi=30, env=76, res=22, drv=20),
  DubChord=b('chord', 'saw', ed1=56, cut=50, egi=22, env=82, res=58, drv=24), SquChord=b('chord', 'squ', ed1=40, cut=70, egi=20, env=80), HouseOrg=b('pcmc', 'CH-Organ', cut=96, env=84), HousePno=b('pcmc', 'CH-HsPia', cut=112, env=92),
  PianoChd=b('pcmc', 'CH-Piano', env=104), RhodesCh=b('pcmc', 'CH-EPian', env=106, drv=16), StrChord=b('pcmc', 'CH-Strgs', cut=100, mod=soft(78)), RaveMin=b('pcmc', 'RaveHit1'), RaveOct=b('pcmc', 'RaveHit4'), OrchHit=b('pcmc', 'OrchHit'),
  GtrChord=b('pcmc', 'CH-Gtr1', env=96))
g('PAD', WarmPad=b('uni', 'saw6', ed1=52, cut=64, res=10, mod=soft(70)), JunoPad=b('uni', 'pulse4', ed1=44, cut=74, mod=soft(74)), SweepPad=b('uni', 'saw6', ed1=56, cut=74, res=40, mod=('tri', 'cut', 14, 24)),
  DarkPad=b('uni', 'saw6', ed1=48, ed2=17, cut=52, res=20, mod=soft(66)), GlassPad=b('add', 'sin', ed1=7, ed2=11, mod=soft(70)), Strings=b('pcmc', 'Strings', cut=104, mod=soft(84)), Choir=b('pcmc', 'Choir', cut=104, mod=soft(86)),
  VoxPad=b('form', '-', ed1=24, cut=90, mod=('tri', 'ed1', 20, 24)), SquPad=b('uni', 'squ6', ed1=50, cut=60, mod=soft(72)), AirPad=b('uni', 'saw6', ed1=60, cut=70, ftype=1, mod=soft(72)), OrganPad=b('pcmc', 'Organ', cut=84, mod=soft(88)),
  NoiseAir=b('noise', '-', ed1=0, ed2=40, cut=96, mod=('tri', 'amp', 14, 44)))
g('KEYS', Piano=b('pcmc', 'Piano', env=108), E_Piano=b('pcmc', 'E.Piano', env=106, drv=14), Clav=b('pcmw', 'Clav', cut=104, egi=10, env=86), Organ=b('pcmc', 'Organ', cut=100), HsOrgan=b('pcmc', 'HsOrgan', env=84),
  Vibes=b('pcmw', 'Vibe', env=100, mod=('tri', 'amp', 62, 24)), Flute=b('pcmw', 'Flute'), Sax=b('pcmw', 'T.Sax', drv=14), MuteTpt=b('pcmw', 'MuteTp'), Brass=b('pcmw', 'BrassEns', cut=92, egi=10, env=100, hold=1))
g('FX', Zapper=b('wave', 'saw', cut=100, env=66, mod=eg('pitch', 92, 63)), Laser=b('sync', 'saw', ed2=90, env=80, mod=eg('ed2', 70, 63)), Bleeps=b('wave', 'sin', env=58, mod=('sh', 'pitch', 96, 34, 1)), Siren=b('wave', 'saw', cut=84, mod=('tri', 'pitch', 40, 26)),
  NoiseHit=b('noise', '-', ed1=0, ed2=64, cut=90, env=72), Wind=b('noise', '-', ed1=0, ed2=30, cut=86, res=60, ftype=2, mod=('tri', 'cut', 20, 30)), RingBell=b('ring', 'sin+squ', ed1=127, ed2=90, env=92), CombFX=b('comb', 'saw', ed1=120, ed2=40, mod=('sh', 'ed2', 88, 40, 1)))
