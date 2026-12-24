import sys; sys.path.insert(0,'.claude/maquettes-palais')
from interieur import *
m=Maillage()
def coul(cles):
    o=[]
    for c in cles:
        q,_=m.mod.etat(c)
        if not q: o.append((0,0,0)); continue
        u=np.array(q[0][1]); 
        x0,x1=(u[:,0].min()*4096,u[:,0].max()*4096); y0,y1=((1-u[:,1].max())*4096,(1-u[:,1].min())*4096)
        a=np.asarray(m.a.im.crop((int(x0),int(y0),max(int(x1),int(x0)+1),max(int(y1),int(y0)+1)))).reshape(-1,4)[:,:3].mean(0); o.append(tuple(a))
    return np.array(o)
def vue(A,C,axe,sens,fond=(150,175,205)):
    B=np.moveaxis(A,axe,0)[::sens]; pl=B!=0; i=pl.argmax(0); ok=pl.any(0); col=C[np.take_along_axis(B,i[None],0)[0]]
    prof=i/B.shape[0]; e=np.clip(1.9-1.1*prof,.5,2)[...,None]; r=np.clip(col*e+18,0,255); r[~ok]=fond; return r.astype(np.uint8)
def enr(r,n,k=6): Image.fromarray(r).resize((r.shape[1]*k,r.shape[0]*k),0).save(W+'/'+n)
T=[]
for n in palais.TOUTES:
    p=ouvre(n); C=coul(p.cles); A=p.A[16:192]
    T+=[vue(A,C,1,-1)[::-1],vue(A,C,2,-1)[::-1],vue(A,C,1,1)[::-1]]
enr(np.concatenate([np.pad(t,((0,0),(2,2),(0,0))) for t in T],1),'q1.png',3)
p=ouvre('lame'); C=coul(p.cles); A=p.A
enr(vue(A[:70,:,:50],C,2,-1)[::-1],'q2.png',14)
enr(np.concatenate([vue(A[a:b,:,26:74],C,0,-1) for a,b in((0,10),(16,24),(16,37))],1),'q3.png',11)
