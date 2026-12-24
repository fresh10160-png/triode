import numpy as np, subprocess, glob, os
from scipy import signal
SR=44100
def load(n):
    f=n if os.path.exists(n) else glob.glob('raw/'+n+'.*')[0]
    b=subprocess.run(['ffmpeg','-v','error','-i',f,'-ac','1','-ar','44100','-f','f32le','-'],capture_output=True).stdout
    x=np.frombuffer(b,'f4').astype(float)
    p=np.abs(x).max(); 
    if p>0: x=x/p
    s=np.argmax(np.abs(x)>.02); s=max(0,s-22); return x[s:]
def env(x,ms=5):
    n=int(ms*44.1); k=len(x)//n; return np.sqrt(np.mean(x[:k*n].reshape(k,n)**2,1)+1e-12)
def dur(x,db=-40):
    e=env(x); m=e.max(); i=np.where(e>m*10**(db/20))[0]; return (i[-1]+1)*.005 if len(i) else 0
def feat(x):
    y=x[:int(.25*SR)]; S=np.abs(np.fft.rfft(y*1.,1<<15))**2; f=np.fft.rfftfreq(1<<15,1/SR); T=S.sum()
    b=[10*np.log10(S[(f>=a)&(f<c)].sum()/T+1e-9) for a,c in ((20,100),(100,300),(300,1000),(1000,3500),(3500,9000),(9000,20000))]
    pk=f[np.argmax(S)]; c=(f*S).sum()/T; return pk,c,b
