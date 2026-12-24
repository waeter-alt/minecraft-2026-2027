import sys,json; sys.path.insert(0,'art/palais-imperial/outils')
from blocs3d import *
W=os.path.abspath('.claude/maquettes-palais').replace('\\','/'); sc=[]
LUM=('joyau_','joyau','faille','coeur','losange')
for n in ('lames','faille'):
    m=Maillage(); A=np.zeros((1,20,20),int); C=['minecraft:deepslate_tiles','minecraft:polished_deepslate']
    A[0]=np.add.outer(np.arange(20),np.arange(20))%2; m.blocs(A,C,(-10,-1,-10))
    m.bbmodel(f'art/palais-imperial/trones/trone_{n}.bbmodel',(0,0,0),180,1.0,tuple(l for l in LUM if l!='joyau_'))
    m.skin((-3.2,0,1.2),0); m.ecrit(f'{W}/tr_{n}')
    v=[(-.6,3.4,13.5,-.6,3.75,0),(8.6,5,10.4,0,3.7,0),(-8.4,5,-10.6,0,3.7,0)]
    sc.append({'nom':n,'maillages':[f'{W}/tr_{n}'],'samples':96,'fond':[.045,.04,.05],'ciel':[[.5,.5,.6],[.8,.85,1]],'ciel_force':.55,'soleil_force':2.6,'soleil_dir':[-.6,-.8,-.7],
      'lampes':[[4,5,-6,500,[1,.75,.5],1.5]],
      'vues':[{'de':[a,b,c],'vers':[d,e,f],'fov':40,'taille':[900,1100],'sortie':f'{W}/trone_{n}_{k}.png'} for k,(a,b,c,d,e,f) in zip(('face','34','dos'),v)]})
json.dump({'scenes':sc},open(W+'/trones.json','w'))
