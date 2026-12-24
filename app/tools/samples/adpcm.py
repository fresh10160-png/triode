import numpy as np, numba as nb
S=np.array([7,8,9,10,11,12,13,14,16,17,19,21,23,25,28,31,34,37,41,45,50,55,60,66,73,80,88,97,107,118,130,143,157,173,190,209,230,253,279,307,337,371,408,449,494,544,598,658,724,796,876,963,1060,1166,1282,1411,1552,1707,1878,2066,2272,2499,2749,3024,3327,3660,4026,4428,4871,5358,5894,6484,7132,7845,8630,9493,10442,11487,12635,13899,15289,16818,18500,20350,22385,24623,27086,29794,32767],np.int64)
I=np.array([-1,-1,-1,-1,2,4,6,8],np.int64)
@nb.njit(cache=True)
def enc(x,ix0,W=24):                 # a beam of W paths through the codes, least squared error
    n=len(x); bk=np.zeros((n,W),np.uint8); bp=np.zeros((n,W),np.int16)
    P=np.zeros(W,np.int64); X=np.zeros(W,np.int64); C=np.full(W,1e30); C[0]=0; X[0]=ix0; m=1
    cc=np.zeros(W*16); 
    for t in range(n):
        k=0
        for w in range(m):
            st=S[X[w]]
            for c in range(16):
                d=st>>3
                if c&1: d+=st>>2
                if c&2: d+=st>>1
                if c&4: d+=st
                p=P[w]-d if c&8 else P[w]+d
                p=min(32767,max(-32768,p)); e=x[t]-p; cc[k]=C[w]+e*e; k+=1
        o=np.argsort(cc[:k])
        nP=np.zeros(W,np.int64); nX=np.zeros(W,np.int64); nC=np.zeros(W); q=0
        for j in o:
            w=j//16; c=j%16; st=S[X[w]]; d=st>>3
            if c&1: d+=st>>2
            if c&2: d+=st>>1
            if c&4: d+=st
            p=P[w]-d if c&8 else P[w]+d
            p=min(32767,max(-32768,p)); i=min(88,max(0,X[w]+I[c&7])); dup=False
            for z in range(q):
                if nP[z]==p and nX[z]==i: dup=True; break
            if dup: continue
            nP[q]=p; nX[q]=i; nC[q]=cc[j]; bk[t,q]=c; bp[t,q]=w; q+=1
            if q==W: break
        P,X,C,m=nP,nX,nC,q
    out=np.zeros(n,np.uint8); w=int(np.argmin(C[:m])); best=C[w]
    for t in range(n-1,-1,-1): out[t]=bk[t,w]; w=bp[t,w]
    return out,best
def encode(x):                        # -1..1 floats -> (nibbles, first step, SNR dB)
    y=np.round(np.asarray(x)*32000); b=None
    for ix in (0,16,32,44,52,60,68):
        c,e=enc(y,ix); 
        if b is None or e<b[2]: b=(c,ix,e)
    return b[0],b[1],10*np.log10((y**2).sum()/max(b[2],1))
