import sys,json; sys.path.insert(0,'.claude/maquettes-palais')
from interieur import *; import classement as c, palais
trone=sys.argv[1] if len(sys.argv)>1 else 'lames'; sc=[]
for prop in 'abc':
    p=palais.TOUTES['lame'](); p.interieur(verriere=prop!='b',gradin=prop!='b'); g=np.zeros(p.A.shape,bool); g[:, :47, 26:74]=True; g[70:]=False
    for cas,vals in c.CAS.items():
        m=Maillage(); m.blocs(p.A,p.cles,(-50,palais.Y0,-250),garde=g); m.bbmodel(f'art/palais-imperial/trones/trone_{trone}.bbmodel',(0,106,-236.3),180,1,('joyau','losange','faille','coeur'))
        if prop in 'ac': c.steles(m,vals)
        if prop=='b': c.tableau(m,vals)
        if prop=='c': c.grande_banniere(m,c.V[0])
        m.skin((1.8,104 if False else 103,-211.5)); b=f'{W}/c_{prop}_{cas}'; m.ecrit(b)
        v=[{'de':[0,104.62,-205.6],'vers':[0,113.5,-237],'fov':70,'sortie':b+'_loin.png'}]
        if True:
            v.append({'de':[-6.2,106.3,-228.3],'vers':[-7.6,108.6,-237],'fov':70,'sortie':b+'_pres.png'} if prop!='b' else {'de':[0,106.6,-226],'vers':[0,120.6,-237.9],'fov':70,'sortie':b+'_pres.png'})
        sc.append({'nom':b[-14:],**BASE,'samples':96,'maillages':[b],'vues':v})
json.dump({'scenes':sc},open(W+'/classements.json','w'))
