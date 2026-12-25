# SPDX-License-Identifier: MPL-2.0
"""two and three bits a sample for what is noise: the coding's own noise is led under the sound's spectrum, so that it is only a little more of the same"""
import numpy as np,numba as nb,adpcm
S_=np.asarray(adpcm.S,np.int64); I2=np.array([-1,2],np.int64); I3=np.array([-1,-1,1,3],np.int64)
@nb.njit(cache=True)
def encn(x,ix0,A,bits,S_,I,W=12):
    n=len(x); M=len(A); nc=1<<bits; hb=nc>>1; bk=np.zeros((n,W),np.uint8); bp=np.zeros((n,W),np.int16); P=np.zeros(W,np.int64); X=np.zeros(W,np.int64); C=np.full(W,1e300); H=np.zeros((W,M)); C[0]=0; X[0]=ix0; m=1; cc=np.zeros(W*nc); ee=np.zeros(W*nc)
    for t in range(n):
        k=0
        for w in range(m):
            st=S_[X[w]]; h=0.
            for z in range(M): h+=A[z]*H[w,z]
            for c in range(nc):
                u=c&(hb-1); d=((2*u+1)*st)>>(bits-1); p=P[w]-d if c&hb else P[w]+d; p=min(32767,max(-32768,p)); e=x[t]-p; ee[k]=e; cc[k]=C[w]+(e+h)**2; k+=1
        o=np.argsort(cc[:k])[:min(W,k)]; m2=len(o); P2=np.zeros(W,np.int64); X2=np.zeros(W,np.int64); C2=np.full(W,1e300); H2=np.zeros((W,M))
        for j in range(m2):
            q=o[j]; w=q//nc; c=q%nc; u=c&(hb-1); st=S_[X[w]]; d=((2*u+1)*st)>>(bits-1); p=P[w]-d if c&hb else P[w]+d; P2[j]=min(32767,max(-32768,p)); X2[j]=min(88,max(0,X[w]+I[u])); C2[j]=cc[q]-cc[o[0]]
            H2[j,0]=ee[q]
            for z in range(1,M): H2[j,z]=H[w,z-1]
            bk[t,j]=c; bp[t,j]=w
        P,X,C,H,m=P2,X2,C2,H2,m2
    j=0; out=np.zeros(n,np.uint8)
    for t in range(n-1,-1,-1): out[t]=bk[t,j]; j=bp[t,j]
    return out
@nb.njit(cache=True)
def decn(c,ix,bits,S_,I):
    o=np.zeros(len(c)); p=0; hb=1<<(bits-1)
    for t in range(len(c)): st=S_[ix]; u=int(c[t])&(hb-1); d=((2*u+1)*st)>>(bits-1); p=p-d if c[t]&hb else p+d; p=min(32767,max(-32768,p)); ix=min(88,max(0,ix+I[u])); o[t]=p
    return o
def white(y,M=10,g=.92):
    n=1<<int(np.ceil(np.log2(2*len(y)))); X=np.fft.rfft(y,n); r=np.fft.irfft(abs(X)**2)[:M+1].copy(); r[0]*=1.0005; r[0]+=1e-9; a=np.zeros(M); e=r[0]
    for i in range(M):
        k=-(r[i+1]+(a[:i]*r[i:0:-1]).sum())/e; b=a.copy(); b[i]=k
        for j in range(i): b[j]=a[j]+k*a[i-1-j]
        a=b; e*=1-k*k
    return a*g**np.arange(1,M+1)
def enc(z,bits,M=10,g=.92,W=12):          # z -1..1 -> codes, first step, what comes out
    v=np.round(np.asarray(z)*31000); I=I2 if bits==2 else I3; A=white(v,M,g); b=None; a0=abs(np.diff(v[:32])).mean()+1
    for k in(0,8,-8,16): 
        ix=int(np.clip(np.searchsorted(S_,a0*1.2)+k,0,88)); c=encn(v,ix,A,bits,S_,I,W); d=decn(c,ix,bits,S_,I); e=(((v-d)[:200])**2).sum()
        if b is None or e<b[0]: b=(e,c,ix,d)
    return b[1],b[2],b[3]/31000.
