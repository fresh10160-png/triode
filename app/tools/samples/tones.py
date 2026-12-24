"""The sampled synth waves: a start and a loop each, twenty-two of them."""
from models import *
L=load
def f0(x,lo=30,hi=1200,a=.12,b=.32):
    y=x[int(a*SR):int(b*SR)]; y=y-y.mean(); n=len(y); c=np.fft.irfft(np.abs(np.fft.rfft(y*np.hanning(n),4*n))**2)[:n]; c/=np.maximum(np.fft.irfft(np.abs(np.fft.rfft(np.hanning(n),4*n))**2)[:n],1e-9)
    k0,k1=int(SR/hi),int(SR/lo); p=c[k0:k1]; m=p.max(); i=next(i for i in range(1,len(p)-1) if p[i]>.88*m and p[i]>=p[i-1] and p[i]>=p[i+1])+k0
    d=(c[i-1]-c[i+1])/(2*(c[i-1]-2*c[i]+c[i+1])); return SR/(i+d)
def midi(f): return 69+12*np.log2(f/440)
def looped(x,rate,at,ln,hz=None,flat=True,xf=.35):          # x at 44.1k; loop from at s, about ln s -> samples at rate, loop start, root
    hz=hz or f0(x); s=int(at*SR); W=int(.03*SR)
    if flat:                                                  # what dies away is held up from the loop on; the engine lets it fall
        e=env(x,20); t=np.arange(len(e))*.02+.01; q=(t>at)&(t<at+ln*1.6)&(e>e.max()*.004); 
        if q.sum()>3: k=np.polyfit(t[q],np.log(e[q]),1)[0]; tt=np.arange(len(x))/SR; x=x*np.exp(-np.minimum(k,0)*np.clip(tt-at,0,None)); dk=-k
        else: dk=0
    else: dk=0
    P=SR/hz; best=None
    for m in range(max(1,int(ln*.8*hz)),int(ln*1.25*hz)+2):
        for dd in np.arange(-3,4):
            L=int(round(m*P))+dd; 
            if s+L+W>len(x): continue
            a=x[s-W:s+W]; b=x[s+L-W:s+L+W]; r=(a*b).sum()/np.sqrt((a*a).sum()*(b*b).sum()+1e-12)
            if best is None or r>best[0]: best=(r,L)
    r,L=best; X=int(min(L*xf,s*.9)); w=np.linspace(0,1,X); y=x[:s+L].copy(); y[s+L-X:]=y[s+L-X:]*np.sqrt(1-w)*(1 if r<.9 else np.sqrt(1-w))+x[s-X:s]*np.sqrt(w)*(1 if r<.9 else np.sqrt(w))
    # to the rate, the loop a whole number of samples: the whole is stretched a hair
    n2=2*int(round(L*rate/SR/2)); rr=n2/L; z=signal.resample(np.concatenate([y,y[s:s+L],y[s:s+min(L,4000)]]),int(round((len(y)+L+min(L,4000))*rr))); ls=int(round(s*rr)); z=z[:ls+n2]; 
    z,ls=(z[1:],ls-1) if ls&1 else (z,ls); return norm(z,.98),ls,hz,dk,r,n2,rr*SR
T_={}
def tone(n,x,rate,at,ln,root=None,**k):
    z,ls,hz,dk,r,n2,ar=looped(x,rate,at,ln,**k); rt=midi(hz)
    T_[n]=(z,ls,ar,rt,dk); print('%-5s hz %.1f midi %.2f loop %.3fs r %.2f fall %.1f/s  %d bytes'%(n,hz,rt,n2/rate,r,dk,len(z)//2))
def shot(n,x,rate,s,root): y=signal.resample(x[:int(s*SR)],int(s*rate)); y[-60:]*=np.linspace(1,0,60); y=norm(y,.98); y=y[:len(y)//2*2]; T_[n]=(y,-1,rate,root,0); print('%-5s one shot %d bytes'%(n,len(y)//2))
tone('pia',rbj(L('t_pia'),'hs',3000,4),22050,.62,.13)
tone('epn',L('t_fmp'),16000,.42,.08); tone('rho',comp(rbj(L('t_rho'),'hs',1800,7),.4,2),16000,.45,.09); tone('clv',L('t_clv'),22050,.26,.05,hz=261.9); tone('mar',L('t_mar'),16000,.16,.03,hz=None); tone('vib',L('t_vib'),16000,.34,.06)
sx=L('t_sax'); tone('sax',sx[int(.02*SR):],22050,.22,.19); fl=L('t_flu'); tone('flu',fl[int(.1*SR):],16000,.12,.19); tone('mut',L('t_mut')[int(.0*SR):],22050,.14,.12)
tb=L('t_tbn'); h=f0(tb); tone('brs',rbj(tb,'hs',2500,4),22050,.16,.17,hz=h)
vn=L('t_vio'); tone('vio',rbj(vn[int(.06*SR):],'hs',3000,3),22050,.20,.30)
def at_(x,semi): return signal.resample(x,int(len(x)/2**(semi/12)))
va=L('t_vla'); vc=L('t_vlc'); ce=L('t_cel'); m=lambda x:midi(f0(x,a=.4,b=.8)); ra=60.
q=[(at_(x,ra-m(x)+d)[int(o*SR):][:int(2.2*SR)],g) for x,d,o,g in ((va,.05,.05,1),(vc,-.06,.05,1),(ce,.0,.05,.7),(va,-.09,.33,.6),(vc,.1,.41,.6))]
tone('str',rbj(mix(*q),'hs',2500,5),22050,.16,.62,hz=440*2**((60-69)/12),flat=False,xf=.45)
def choir(f=261.63,s=1.6,n=9):                               # nine throats, each a little late, a little off and never still
    r=np.random.default_rng(11); t=T(s); o=np.zeros(int(s*SR)+4000)
    for k in range(n):
        g=2**(r.normal(0,7)/1200)*(1 if k<6 else .5); w=np.cumsum(r.normal(0,1,len(t)//2000+2)); w=np.interp(np.arange(len(t)),np.arange(len(w))*2000,w-w.mean()); fr=f*g*2**((9*np.sin(2*np.pi*r.uniform(4.6,5.8)*t+r.uniform(0,6))+1.3*w)/1200)
        p=(np.cumsum(fr)/FS+r.random())%1; x=np.where(p<.6,.5*(1-np.cos(np.pi*p/.6)),np.cos(np.pi*(p-.6)/.8)*(p<1)); x=np.diff(x,prepend=x[0])*60+.012*r.standard_normal(len(t)); x=down(x); v=r.uniform(.95,1.06)
        y=sum(a*signal.lfilter([1-np.exp(-2*np.pi*b/SR)],[1,-2*np.exp(-np.pi*b/SR)*np.cos(2*np.pi*c*v/SR),np.exp(-2*np.pi*b/SR)],x) for c,b,a in ((720,90,1.),(1180,110,.62),(2700,160,.30),(3400,200,.22),(4600,300,.1))); d=int(r.uniform(0,.03)*SR); o[d:d+len(y)]+=y[:len(o)-d]*r.uniform(.7,1.)
    return norm(o[:int(s*SR)]*np.minimum(1,np.arange(int(s*SR))/SR/.05))
tone('cho',choir(),22050,.2,.55,hz=261.63,flat=False,xf=.45)
tone('piz',L('t_piz'),16000,.17,.03); tone('agt',L('t_agt'),22050,.42,.06); shot('fgt',rbj(L('t_fgt'),'hs',2500,4),22050,.30,midi(f0(L('t_fgt'),a=.02,b=.1)))
tone('abs',rbj(L('t_abs'),'hs',1200,4),11025,.36,.09); tone('ebs',comp(rbj(L('t_fbs'),'hs',900,6),.35,2.5),16000,.42,.036,hz=55.1); tone('pbs',comp(rbj(rbj(L('t_pbs'),'hs',1400,7),'pk',2600,4),.35,2.5),22050,.34,.036,hz=55.1)
# stabs, made here: saws in a minor chord through a falling filter, sampled badly on purpose
def stab(notes,s,det=.1,n=3,fc=(7000,900),tc=.12,q=1.2,seed=3,sq=0.):
    t=T(s); r=np.random.default_rng(seed); x=np.zeros(len(t))
    for nn in notes:
        for k in range(n): f=440*2**((nn+(k-(n-1)/2)*det-69)/12); p=(f*t+r.random())%1; x+=(2*p-1)*(1-sq)+sq*np.sign(p-.5)
    x/=len(notes)*n; x=lp(x,16000,4,FS); y=down(x); N=256; o=np.zeros(len(y)); z=np.zeros((2,2)); zi=np.zeros((1,2)); a=0
    for i in range(0,len(y),N):
        c=fc[1]+(fc[0]-fc[1])*np.exp(-i/SR/tc); w=2*np.pi*c/SR; al=np.sin(w)/(2*q); b0=(1-np.cos(w))/2; sos=np.array([[b0,2*b0,b0,1+al,-2*np.cos(w),1-al]])/(1+al); o[i:i+N],zi=signal.sosfilt(sos,y[i:i+N],zi=zi)
    return o
R1=stab((60,63,67,72,48),.6); n0=lp(nz(int(.6*SR)),5000)*np.exp(-np.arange(int(.6*SR))/SR/.012); shot('rv1',norm(sat(crush(norm(R1)*.8+.25*n0,22050,9),1.8)*np.exp(-np.arange(len(R1))/SR/.32)),27563,.50,60)
R2=stab((60,67,72,79,55),.6,.16,4,(9000,1400),.2,sq=.5,seed=5); shot('rv2',norm(sat(norm(R2),2.2)*np.exp(-np.arange(len(R2))/SR/.25)),27563,.44,60)
oh=[(at_(L('t_tbn'),d+60-midi(f0(L('t_tbn')))),g) for d,g in ((-12,.8),(0,1),(7,.6))]+[(at_(L('t_piz'),d+60-midi(f0(L('t_piz')))),.8) for d in (0,12,16,19)]+[(at_(va,d+60-m(va))[int(.1*SR):],.7) for d in (0,4,7,12)]+[(L('c_taiko'),1.),(hp(L('w_cr'),2500),.25)]
o=mix(*[(x[:int(.75*SR)],g) for x,g in oh]); shot('orh',comp(sat(o,1.6),.3,3)*np.exp(-np.arange(len(o))/SR/.45),22050,.66,60)
if __name__=='__main__': print(sum(len(z[0])//2 for z in T_.values()))
