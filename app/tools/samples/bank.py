from models import *
L=load
def air(x,f,db): return rbj(x,'hs',f,db)
def ac(n,**k): return L(n)
B={}   # name: (samples, rate, seconds)
def put(n,x,rate,s): B[n]=(fade(norm(x),s),rate,s)
# kicks
put('k99',bd99(),22050,.42); put('k99t',bd99(56,3.2,.024,.26,.65,.5),22050,.26); put('k99l',bd99(47,2.2,.045,.62,.35,.25,ln=.8),16000,.62)
put('k88',bd88(50,1.0),11025,.85); put('k88s',bd88(56,.42,.4),16000,.36)
put('kdst',norm(clip(bd99(50,3,.03,.5,.7,.6),3.2)),22050,.42); put('kgab',norm(sat(rbj(bd99(54,4.5,.05,.55,.9,.6,ln=.7),'pk',1800,8),9,.15)),22050,.40)
put('kdark',lp(bd99(46,1.7,.03,.5,.2,.1),700),8000,.5); put('ksq',comp(sat(bd99(60,3,.02,.3,.8,.7),2.2),.2,6),22050,.26)
put('kzap',sweep(1900,48,.018,.42,.5),22050,.4); put('kfm',norm(np.tanh(1.5*sweep(420,52,.03,.4,.5,fm=2.2,fr=1.5))),22050,.36); put('kdig',crush(bd99(58,3,.02,.28,.4,.8),16000,8),22050,.26)
put('khaus',L('bd_haus'),22050,.22); put('kfat',sat(L('bd_fat'),1.6),16000,.23); put('ktek',air(L('bd_tek'),2500,8),22050,.23); put('kzum',L('bd_zum'),22050,.13); put('kada',L('bd_ada'),22050,.10)
def ak(x,cl,s,g=1.6): x=rbj(rbj(x,'pk',340,-7,.9),'pk',3200,9,.8); return comp(sat(rbj(x,'ls',90,3),g),.3,3)
put('kdry',ak(L('v_k')+0,0,.3),16000,.30); put('kheavy',comp(sat(air(L('drum_heavy_kick'),2500,6),1.8),.3,3),22050,.26); put('kjazz',L('drum_bass_soft'),16000,.34); put('krock',comp(air(L('drum_bass_hard'),3000,5),.25,4),16000,.40)
put('kmar',comp(sat(L('w_mkr')*.8+air(L('w_mkb'),1500,10)[:len(L('w_mkr'))]*.7,1.8),.25,4),16000,.34)
# snares
put('s99',sd99(),32000,.21); put('s99t',sd99(212,.75,.6,.13,.14,7000),32000,.15); put('s99n',sd99(172,.45,1.,.2,.32,10000),32000,.30)
put('s88',sd88(),32000,.17); put('s88n',sd88(190,.35,1.,.12,.26),32000,.24)
def asn(top,bot,g,d,hf=9,k=.9): 
    n=max(len(top),len(bot)); a=np.zeros(n); a[:len(top)]+=rbj(top,'pk',420,-5,.8); a[:len(bot)]+=k*hp(bot,900)*1.6; return dec(comp(sat(rbj(air(a,4500,hf),'ls',150,-3),g),.22,4),d,.05)
wt,wb,et,eb=L('w_s_top'),L('w_s_btm'),L('w_se_top'),L('w_se_btm')
put('sdry1',asn(wt,wb,1.8,.42),32000,.24); put('sdry2',asn(et,eb,1.8,.45,9),32000,.24)
put('spic',asn(pit(L('v_srim'),5),pit(wb,7),2.,.3,12),32000,.17); put('sbr',asn(L('v_srim'),wb,1.6,.5,11),32000,.26); put('shard',comp(air(L('drum_snare_hard'),5000,5),.25,4),32000,.24)
put('sdolf',L('sn_dolf'),32000,.28); put('sdub',L('sn_dub'),32000,.27); put('szome',air(L('sn_zome'),4000,7),32000,.26); put('sgen',air(L('sn_generic'),4000,6),22050,.30)
put('selec',L('elec_snare'),22050,.30); put('selh',L('elec_hi_snare'),32000,.19); put('scrk',crush(comp(asn(wt,wb,2.6,.5),.12,8),14700,7),22050,.24)
put('ssq',norm(sat(bp(nz(int(.3*SR)),700,9000)*np.exp(-np.arange(int(.3*SR))/SR/.05),2)+.5*np.interp(np.arange(int(.3*SR)),np.arange(len(tom(210,.12))),tom(210,.12))[:int(.3*SR)]),22050,.2)
put('ssimm',norm(simm(150,.25)+0),22050,.24)
# rims and claps
put('rm88',rim88(),44100,.045); put('rmx',comp(air(L('v_sx'),4000,8),.3,3),32000,.11); put('rmsh',comp(air(pit(L('v_srim'),3),3500,10),.25,3),32000,.12); put('rmel',L('elec_wood'),16000,.2)
put('c99',clap(1180,1.5,.0108,.24,3,.42),32000,.24); put('c88',clap(1000,1.25,.0102,.17,3,.18),32000,.19); put('cgrp',comp(L('c_clp'),.25,3),32000,.18); put('csnp',L('perc_snap'),32000,.13); put('cnois',norm(bp(nz(int(.25*SR)),1500,9000)*np.exp(-np.arange(int(.25*SR))/SR/.045)),22050,.2)
# hats
put('h88',metal(.055),44100,.06); put('h88o',metal(.42),44100,.36)
def hat99(x,f=6000,r=29400): return crush(comp(hp(x,f),.15,4),r,7)
dc,do=L('drum_cymbal_closed'),L('drum_cymbal_open')
put('h99',dec(hat99(L('c_hc')),.16),44100,.09); put('h99o',dec(hat99(do),1.1),32000,.34); put('h99b',dec(hat99(L('hat_raw'),7000),.3),44100,.10)
put('hnrm',hp(L('w_ht'),900),32000,.12); put('hnrmo',dec(hp(L('w_ho'),1500),1.6),32000,.40); put('hcrs',L('hat_cab'),44100,.09); put('hped',hp(dc,1200),32000,.14); put('hcrso',dec(hp(L('drum_cymbal_soft'),2500),1.2),32000,.36)
put('hold',lp(hp(L('hat_zild'),700),9000),22050,.18); put('hln',crush(dec(hp(dc,4000),.12),22050,8),44100,.07); put('hlno',crush(dec(hp(L('c_ho'),3500),1.0),22050,8),22050,.36)
put('hsyn',L('hat_gnu'),44100,.13); put('hsyn2',L('hat_bdu'),32000,.08); put('hsyn3',L('hat_star'),44100,.07); put('hnz',norm(hp(nz(int(.3*SR)),8000)*np.exp(-np.arange(int(.3*SR))/SR/.06)),32000,.24)
# cymbals
put('ride',dec(hp(L('w_rd'),500),2.4),32000,.55); put('rideb',dec(comp(L('v_rb'),.4,2),2.2),22050,.55); put('ridej',dec(hp(L('v_rd'),400),2.6),22050,.55)
put('crash',dec(hp(L('w_cr'),350),2.6),32000,.95); put('splsh',dec(hp(L('w_sp'),600),1.2),32000,.42)
# toms
put('t99',tom(105,.5,.9,.2,tp=.03),16000,.45); put('t88',tom(92,.62,.28,.08,tp=.05),11025,.55); put('tsim',simm(),22050,.42); put('thi',comp(air(L('w_t2'),3000,2),.3,3),22050,.36); put('tlo',comp(air(L('w_t4'),3000,2),.3,3),22050,.45)
# hands
for n,f,r,s in (('bh','c_bgh',22050,.22),('bs','c_bgs',22050,.10),('bl','c_bgl',22050,.24),('ch','c_cgh',16000,.30),('cs','c_cgs',22050,.16),('cl','c_cgl',16000,.34),('cm','c_cgm',22050,.14),('dj','w_dj',22050,.36),('djs','w_db',32000,.13),('djt','w_dj10',22050,.2),
  ('clv','c_clv',22050,.12),('cow','c_cow1',22050,.16),('cowm','c_cow3',22050,.14),('agh','c_agh',22050,.20),('tri','c_tri',32000,.50),('tam','c_tam',32000,.20),('slb','c_slb',32000,.22),('shk','c_sh2',32000,.12),('shk2','c_cab2',32000,.12),('cab','c_cab1',44100,.05),
  ('gus','c_gus',22050,.20),('gul','c_gul',22050,.44),('wb','c_wbh',22050,.09),('whi','c_whi',16000,.24),('anv','c_brk2',22050,.26),
  ('tna','tabla_na_o',16000,.32),('tte','tabla_te1',22050,.08),('ghe','tabla_ghe3',8000,.55),('tun','tabla_tun1',11025,.4),('tk','c_taiko',11025,.6),
  ('wbm','elec_blip',22050,.15),('bong','elec_bong',11025,.2),('twg','elec_twang',16000,.35),('scr','vinyl_scratch',22050,.25)):
    x=L(f); x=air(x,3500,5) if n in('bh','bl','ch','cl','cm','cs','bs') else x; put(n,comp(x,.35,2.5) if n in ('bh','bl','ch','cl','cs','dj','tk') else x,r,s)
put('cow88',bell88(),22050,.26); put('zap',sweep(6500,90,.03,.24,.3),22050,.2); put('zap2',sweep(2600,2,.055,.3,.4,fm=3,fr=2.01),22050,.24); put('sp1',ping(880,.16,.7,b=.4,r=1.41),22050,.14); put('sp2',sweep(300,900,.05,.2,.3,fm=1.5,fr=3.),22050,.16)
put('rvs',rev(sd99(172,.45,1.,.2,.4,10000),.3),22050,.3); put('rvc',rev(dec(hp(L('w_cr'),350),2.2),.8),16000,.8)
if __name__=='__main__':  # sizes
    tot=0
    for n,(x,r,s) in B.items(): tot+=len(x)/SR*r/2
    print(len(B),'sounds',int(tot),'bytes')
