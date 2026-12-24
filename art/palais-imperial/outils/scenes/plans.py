import sys,json; sys.path.insert(0,'.claude/maquettes-palais')
from interieur import *
p=ouvre('lame'); H_,D_,L_=p.A.shape; yy,zz,xx=np.meshgrid(np.arange(H_)+palais.Y0,np.arange(D_),np.arange(L_),indexing='ij'); sc=[]
F={'ciel':[[.9,.92,1],[.9,.92,1]],'ciel_force':1.5,'soleil_force':2.0,'samples':64,'fond':[.045,.04,.05],'expo':-.1}
def sc_(nom,g,vues,sol,tr=True):
    m=Maillage(); m.blocs(p.A,p.cles,(-50,palais.Y0,-250),garde=g)
    if tr: m.bbmodel('art/palais-imperial/trones/trone_lames.bbmodel',(0,106,-236.3),180,1,('joyau','losange'))
    m.ecrit(f'{W}/pl_{nom}'); sc.append({'nom':nom,**F,'soleil_dir':sol,'maillages':[f'{W}/pl_{nom}'],'vues':vues})
corps=(xx>=26)&(xx<=73)
T=[960,1200]; O=62  # 1200 px = 62 blocs
for nom,g in (('rdc',(yy<=105)&(yy>=100)),('bas',(yy<=94)),('haut',(yy<=121)&(yy>=100))):
    sc_(nom,g&corps,[{'de':[0,300,-220],'vers':[0,0,-220.001],'ortho':O,'taille':T,'sortie':f'{W}/plan_{nom}.png'}],[-.35,-1,.25],nom!='bas')
sc_('coupe',(xx<=49)&(xx>=0),[{'de':[200,118,-220],'vers':[0,118,-220],'ortho':70,'taille':[1400,1400],'sortie':W+'/coupe_basse.png'},{'de':[200,180,-220],'vers':[0,180,-220],'ortho':200,'taille':[800,1600],'sortie':W+'/coupe_haute.png'}],[-1,-.28,-.12])
json.dump({'scenes':sc},open(W+'/plans.json','w'))
W2='.claude/maquettes-palais/'
s=[]
for f in ('trones','int','silh','plans','classements','cite'): s+=json.load(open(W2+f+'.json'))['scenes']
json.dump({'scenes':s},open(W2+'lot.json','w'))
