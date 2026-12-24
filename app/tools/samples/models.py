"""Analog drum circuits and recordings, worked into finished one-shots. 4x oversampled where it bends."""
from lib import *
OS=4; FS=SR*OS
rng=np.random.default_rng(7)
def T(s,fs=FS): return np.arange(int(s*fs))/fs
def down(x): return signal.resample_poly(x,1,OS,window=('kaiser',9.0))
def nz(n): return rng.standard_normal(n)*.33
def bw(x,k,f,o=2,fs=SR):
    s=signal.butter(o,np.array(f)/(fs/2) if np.ndim(f) else min(f/(fs/2),.98),k,output='sos'); return signal.sosfilt(s,x)
def hp(x,f,o=2,fs=SR): return bw(x,'high',f,o,fs)
def lp(x,f,o=2,fs=SR): return bw(x,'low',f,o,fs)
def bp(x,a,b,o=2,fs=SR): return bw(x,'band',(a,b),o,fs)
def rbj(x,kind,f,db=0,q=.7,fs=SR):
    A=10**(db/40); w=2*np.pi*f/fs; c,s=np.cos(w),np.sin(w); al=s/(2*q)
    if kind=='pk': b=[1+al*A,-2*c,1-al*A]; a=[1+al/A,-2*c,1-al/A]
    elif kind=='hs': r=2*np.sqrt(A)*al; b=[A*((A+1)+(A-1)*c+r),-2*A*((A-1)+(A+1)*c),A*((A+1)+(A-1)*c-r)]; a=[(A+1)-(A-1)*c+r,2*((A-1)-(A+1)*c),(A+1)-(A-1)*c-r]
    else: r=2*np.sqrt(A)*al; b=[A*((A+1)-(A-1)*c+r),2*A*((A-1)-(A+1)*c),A*((A+1)-(A-1)*c-r)]; a=[(A+1)+(A-1)*c+r,-2*((A-1)+(A+1)*c),(A+1)+(A-1)*c-r]
    return signal.lfilter(np.array(b)/a[0],np.array(a)/a[0],x)
def sat(x,g,asym=0.): 
    y=signal.resample_poly(x,OS,1); y=np.tanh(y*g+asym)-np.tanh(asym); return down(y)
def clip(x,g): y=signal.resample_poly(x,OS,1)*g; return down(np.clip(y,-1,1)*.7+.3*np.tanh(y))
def norm(x,p=1.): return x*p/(np.abs(x).max()+1e-9)
def fade(x,s,ms=12):
    n=min(len(x),int(s*SR)); x=x[:n].copy(); k=min(n,int(ms*44.1)); x[-k:]*=.5+.5*np.cos(np.linspace(0,np.pi,k)); return x
def dec(x,t60,hold=0.): t=np.arange(len(x))/SR; return x*np.where(t<hold,1,10**(-3*(t-hold)/t60))
def comp(x,thr=.25,ratio=4,att=.0008,rel=.06,mk=True):
    e=0;g=np.empty(len(x)); a=np.exp(-1/(att*SR)); r=np.exp(-1/(rel*SR))
    for i,v in enumerate(np.abs(x)): e=v+(e-v)*(a if v>e else r); g[i]=(e/thr)**(1/ratio-1) if e>thr else 1.
    return norm(x*g) if mk else x*g
def crush(x,rate,bits): 
    n=int(round(SR/rate)); y=np.repeat(x[::n],n)[:len(x)]; q=2**(bits-1); return np.round(y*q)/q
def mix(*a):
    n=max(len(x) for x,_ in a); o=np.zeros(n)
    for x,g in a: o[:len(x)]+=x*g
    return norm(o)
def at(x,ms): return np.concatenate([np.zeros(int(ms*44.1)),x])
def pit(x,semi): return signal.resample(x,int(len(x)/2**(semi/12)))
# ------------------------------------------------------------------ the circuits
def bd99(f=52,amt=2.6,tp=.032,d=.42,shape=.5,click=.35,ln=.6,snap=.0045):      # a triangle pushed round, falling in two stages; a knock and a breath of noise
    t=T(ln); fr=f*(1+amt*np.exp(-t/tp)+1.9*amt*np.exp(-t/snap)); ph=np.cumsum(fr)/FS
    tri=2*np.abs(2*((ph+.25)%1)-1)-1; s=np.sin(np.pi/2*tri); x=(1-shape)*s+shape*np.tanh(1.7*tri)/np.tanh(1.7)
    e=np.where(t<.012,1,np.exp(-(t-.012)/(d/3.2))); x=x*e*np.minimum(1,t/.0004)
    n=lp(nz(len(t)),6500,1,FS)*np.exp(-t/.0035)+.6*np.exp(-t/.0007)*np.minimum(1,t/.00005); return norm(down(np.tanh(1.25*x+click*n)))
def bd88(f=49,d=.9,tone=.25,ln=1.2,bend=1.1):                                   # a ringing bridged T, struck; its pitch up for the first 6 ms, sagging at the end
    t=T(ln); fr=f*(1+bend*np.exp(-t/.0055)+.06*np.exp(-t/.09)); x=np.sin(2*np.pi*np.cumsum(fr)/FS)*np.exp(-t/(d/4.6))*(1-np.exp(-t/.0009))
    x+=tone*np.exp(-t/.0016)*np.minimum(1,t/.0001); return norm(down(np.tanh(1.15*x)))
def sd99(f=188,tone=.55,snap=.8,d=.19,dn=.21,br=8200):
    t=T(.45); fr=1+.85*np.exp(-t/.0085); a=np.sin(2*np.pi*np.cumsum(f*fr)/FS); b=np.sin(2*np.pi*np.cumsum(f*1.78*fr)/FS+.4)
    body=(a*np.exp(-t/(d/4.2))+.62*b*np.exp(-t/(d/6)))*np.minimum(1,t/.0003)
    n=nz(len(t)); n1=lp(n,br,2,FS); n2=hp(n1,1500,2,FS); return norm(down(np.tanh(1.3*(tone*body+snap*(n1*.55*np.exp(-t/.03)+n2*1.35*np.exp(-t/(dn/3.6)))))))
def sd88(f=178,tone=.6,snap=.7,d=.16,dn=.17):
    t=T(.4); a=np.sin(2*np.pi*f*t*(1+.02*np.exp(-t/.01)))*np.exp(-t/(d/3.5)); b=np.sin(2*np.pi*f*1.86*t+.3)*np.exp(-t/(d/6)); 
    n=hp(nz(len(t)),1100,2,FS); n=lp(n,9500,1,FS); return norm(down(np.tanh(1.2*(tone*(a+.7*b)+snap*n*np.exp(-t/(dn/3.4))+.3*np.exp(-t/.0008)))))
def clap(fc=1080,q=1.4,gap=.0105,tail=.18,n3=3,br=.35):
    t=T(.5); e=np.zeros(len(t))
    for i in range(n3): u=t-i*gap*(1+.07*i); e+=np.where(u>=0,np.exp(-u/.0028),0)
    u=t-n3*gap; e+=np.where(u>=0,.95*np.exp(-u/(tail/4.2)),0); n=nz(len(t)); x=bp(n,fc/q,fc*q,1,FS)*2.2+br*hp(n,2500,2,FS); return norm(down(np.tanh(1.5*x*e)))
SQ=(205.3,304.4,369.6,522.7,540.,800.)
def metal(d,f=1.,lo=6900,q=1.,cut=7000,ln=None,noise=0.):                       # six squares, two bandpasses, a high-pass
    ln=ln or min(1.6,d*1.6); t=T(ln); x=sum(np.sign(np.sin(2*np.pi*(s*f)*t+i)) for i,s in enumerate(SQ))/6
    a=bp(x,lo*.86,lo*1.16,1,FS); b=bp(x,3440*.86,3440*1.16,1,FS)*q*.35; y=hp(a+b,cut,2,FS)+noise*hp(nz(len(t)),8000,2,FS); e=np.exp(-t/(d/4.6))*np.minimum(1,t/.0003); return norm(down(y*e))
def bell88(d=.35):                                                               # the cowbell: two squares, a bandpass
    t=T(.6); x=np.sign(np.sin(2*np.pi*540*t))+np.sign(np.sin(2*np.pi*800*t)); x=bp(x,700,3000,1,FS); return norm(down(x*(.55*np.exp(-t/.012)+.45*np.exp(-t/(d/3)))))
def ping(f,d,k=.3,ln=.35,b=0.,r=1.6): t=T(ln); fr=f*(1+b*np.exp(-t/.01)); p=2*np.pi*np.cumsum(fr)/FS; return norm(down(np.tanh((np.sin(p)+k*np.sin(p*r))*np.exp(-t/(d/4.6))*np.minimum(1,t/.0002)*1.3)))
def rim88(): t=T(.09); return norm(down(np.tanh(3*(np.sin(2*np.pi*1667*t)+.9*np.sin(2*np.pi*455*t))*np.exp(-t/.006))))
def tom(f,d=.45,b=.7,nl=.15,ln=.7,tp=.035,s=1.2): t=T(ln); p=2*np.pi*np.cumsum(f*(1+b*np.exp(-t/tp)))/FS; x=np.sin(p)*np.exp(-t/(d/4.2))+nl*lp(nz(len(t)),3500,1,FS)*np.exp(-t/(d/7))+.2*np.exp(-t/.001); return norm(down(np.tanh(s*x)))
def simm(f=95,d=.55): t=T(.7); fr=f*(1+3.2*np.exp(-t/.085)); ph=np.cumsum(fr)/FS; tri=2*np.abs(2*((ph+.25)%1)-1)-1; x=tri*np.exp(-t/(d/3.6))+.9*bp(nz(len(t)),600,5000,1,FS)*np.exp(-t/.028); return norm(down(np.tanh(1.4*x)))
def sweep(a,b,tp,d,ln=.4,sh='sin',fm=0.,fr=1.): t=T(ln); f=b+(a-b)*np.exp(-t/tp); p=np.cumsum(f)/FS; x=np.sin(2*np.pi*p+fm*np.sin(2*np.pi*p*fr)*np.exp(-t/tp)) if sh=='sin' else np.sign(np.sin(2*np.pi*p))*.7; return norm(down(x*np.exp(-t/(d/4.2))*np.minimum(1,t/.0004)))
def rev(x,ln): x=x[:int(ln*SR)][::-1].copy(); n=len(x); x*=np.linspace(0,1,n)**.6; k=60; x[-k:]*=np.linspace(1,0,k); return norm(x)
