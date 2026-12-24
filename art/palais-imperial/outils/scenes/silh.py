import sys,json,numpy as np; sys.path.insert(0,'art/palais-imperial/outils')
from blocs3d import *; import palais
W=os.path.abspath('.claude/maquettes-palais').replace('\\','/')
quoi=sys.argv[1].split(','); scenes=[]
for n in quoi:
    p=palais.TOUTES[n](); m=Maillage(); m.blocs(p.A,p.cles,(-50,palais.Y0,-250),garde=(np.arange(palais.Y0,palais.Y0+palais.H)>=100)[:,None,None]&np.ones(p.A.shape,bool))
    print(n,'haut',np.argwhere(p.A.any((1,2))).max()+palais.Y0)
    k=m.a.bloc('interregne:block/banniere_imperiale_tissu')
    for x,y,z,l,h in p.tissus: m.quads([[(x-50-l/2,y,z-250+.6),(x-50-l/2,y-h,z-250+.6),(x-50+l/2,y-h,z-250+.6),(x-50+l/2,y,z-250+.6)]],[m.a.uv(k,*q) for q in ((0,0),(0,1),(1,1),(1,0))])
    m.boite((-140,99,-300),(140,100,-140),teinte=(.25,.35,.18)); m.skin((0.5,101,-186)); m.ecrit(f'{W}/s_{n}')
    v=[{'de':[0,125,-60],'vers':[0,165,-220],'fov':62,'taille':[800,900],'sortie':f'{W}/t_{n}_f.png'},
       {'de':[95,175,-90],'vers':[0,170,-220],'fov':64,'taille':[800,900],'sortie':f'{W}/t_{n}_34.png'},
       {'de':[-95,175,-345],'vers':[0,170,-220],'fov':64,'taille':[800,900],'sortie':f'{W}/t_{n}_dos.png'}]
    scenes.append({'nom':n,'maillages':[f'{W}/s_{n}'],'samples':24,'vues':v})
json.dump({'scenes':scenes},open(W+'/silh.json','w'))
