"""Les silhouettes posées dans la vraie cité + comparaison à l'échelle."""
import sys,json; sys.path.insert(0,'.claude/maquettes-palais')
from interieur import *
d=np.load(W+'/site.npz'); S=d['A']; SK=[str(k) for k in d['cles']]; X0,Yb,Z0=map(int,d['origine'])
def tissus(m,p,dx=0):
    k=m.a.bloc('interregne:block/banniere_imperiale_tissu')
    for x,y,z,l,h in p.tissus: m.quads([[(x-50-l/2+dx,y,z-250+.6),(x-50-l/2+dx,y-h,z-250+.6),(x-50+l/2+dx,y-h,z-250+.6),(x-50+l/2+dx,y,z-250+.6)]],[m.a.uv(k,*q) for q in ((0,0),(0,.9),(1,.9),(1,0))])
SOL=(np.arange(palais.Y0,palais.Y0+palais.H)>=100)[:,None,None]
AIRX=.30
V={'face':{'de':[0,81.6,-14],'vers':[0,134,-190],'fov':64,'taille':[1500,1100]},'34':{'de':[150,190,-52],'vers':[2,150,-218],'fov':50,'taille':[1500,1100]},'dos':{'de':[-105,175,-360],'vers':[0,158,-220],'fov':58,'taille':[1100,1100]},
   'rue':{'de':[0,103.6,-142],'vers':[0,136,-200],'fov':80,'taille':[1100,1100]}}
sc=[]; trou=S.copy(); trou[101-Yb:, -250-Z0:-190-Z0, -50-X0:50-X0]=0; trou[100-Yb,-250-Z0:-190-Z0,-50-X0:50-X0]=0
for n in ['actuel']+list(palais.TOUTES):
    m=Maillage(); m.blocs(S if n=='actuel' else trou,SK,(X0,Yb,Z0))
    if n!='actuel': p=ouvre(n); m.blocs(p.A,p.cles,(-50,palais.Y0,-250),garde=SOL&np.ones(p.A.shape,bool)); tissus(m,p)
    m.skin((1.0,79,-26)); m.ecrit(f'{W}/v_{n}')
    sc.append({'nom':n,'maillages':[f'{W}/v_{n}'],'samples':80,'brume':[120,900,.35],'horizon':[.70,.79,.90],'vues':[{**v,'sortie':f'{W}/v_{n}_{k}.png'} for k,v in V.items()]})
# comparaison, vue de face sans perspective
m=Maillage(); s=S[100-Yb:,-250-Z0:-190-Z0,-50-X0:50-X0]
m.blocs(s,SK,(-50-168-0,100,-250))
for i,n in enumerate(palais.TOUTES):
    p=ouvre(n); m.blocs(p.A,p.cles,(-50-168+112*(i+1),palais.Y0,-250),garde=SOL&np.ones(p.A.shape,bool)); tissus(m,p,-168+112*(i+1))
m.boite((-420,98.9,-420),(420,99.9,-120),teinte=(.20,.30,.14)); m.ecrit(W+'/comp')
sc.append({'nom':'comp','maillages':[W+'/comp'],'samples':80,'ciel':[[.72,.81,.92],[.4,.58,.85]],'vues':[{'de':[0,185,300],'vers':[0,185,-200],'ortho':470,'taille':[2350,980],'sortie':W+'/comparaison.png'}]})
json.dump({'scenes':sc},open(W+'/cite.json','w'))
