import sys,json; sys.path.insert(0,'art/palais-imperial/outils')
from blocs3d import *; import palais
W=os.path.abspath('.claude/maquettes-palais').replace('\\','/')
def ouvre(n='lame'):
    p=palais.TOUTES[n](); p.interieur(); return p
LAMPES=[[x,y,z,e,c,1.2] for x,y,z,e,c in (
  [(s*7.5,117,z,900,[1,.72,.42]) for s in (-1,1) for z in (-226,-219,-212)]+[(s*17.5,108,-207,500,[1,.6,.3]) for s in (-1,1)]+[(s*8.5,107.5,-229.5,500,[1,.6,.3]) for s in (-1,1)]
  +[(s*9,112,-197,500,[1,.72,.42]) for s in (-1,1)]+[(s*9,123,-198,500,[1,.75,.45]) for s in (-1,1)]+[(s*9,97,-220,400,[1,.75,.4]) for s in (-1,1)]+[(0,98,-222,900,[1,.8,.5]),(0,96,-229,300,[1,.75,.4]),(0,93,-205,200,[1,.72,.42]),(5,109,-243,300,[1,.7,.45]),(-5,107,-245,150,[1,.7,.4]),(-7.5,97,-237,60,[1,.7,.4])])]
BASE={'ciel':[[.8,.8,.9],[.5,.65,.95]],'ciel_force':2.2,'soleil_force':5,'soleil_dir':[.75,-.5,-.35],'lampes':[[a,b,c,e*4,f,g] for a,b,c,e,f,g in LAMPES]+[[0,132,-222,30000,[1,.86,.72],5],[0,112,-196.5,1500,[1,.8,.6],1.5],[0,124,-198,2500,[1,.85,.65],1.5]],'rebonds':8,'samples':128,'expo':.6}
if __name__=='__main__':
    p=ouvre(); m=Maillage(); m.blocs(p.A,p.cles,(-50,palais.Y0,-250)); m.bbmodel('art/palais-imperial/trones/trone_lames.bbmodel',(0,106,-236.3),180,1,('joyau','losange')); m.ecrit(W+'/int')
    json.dump({'scenes':[{'nom':'int',**BASE,'samples':48,'maillages':[W+'/int'],'vues':[
     {'de':[0,104.8,-192.2],'vers':[0,106,-240],'fov':70,'sortie':W+'/i_hall.png'},
     {'de':[0,104.6,-205.6],'vers':[0,111,-240],'fov':75,'sortie':W+'/i_trone.png'},
     {'de':[-16.5,126.2,-222.2],'vers':[7,104,-214],'fov':80,'sortie':W+'/i_haut.png'},
     {'de':[18.6,120.2,-195.6],'vers':[-6,117.2,-200],'fov':78,'sortie':W+'/i_intend.png'},
     {'de':[0,91.7,-206],'vers':[0,92.6,-230],'fov':75,'sortie':W+'/i_tresor.png'},
     {'de':[8,104.6,-242],'vers':[-5,104,-247],'fov':80,'sortie':W+'/i_chambre.png'}]}]},open(W+'/int.json','w'))
