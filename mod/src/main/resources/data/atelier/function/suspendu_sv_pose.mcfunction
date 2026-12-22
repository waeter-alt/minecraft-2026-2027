# [claude-build] Pose, une seule fois, de la 4e porte (verte), de son couloir et de la salle ronde des vagues.
execute in interregne:donjon_1 run place template atelier:suspendu_salle_verte -50 29 -22
execute in interregne:donjon_1 run function atelier:suspendu_p4_barrieres
execute in interregne:donjon_1 run kill @e[distance=0..,type=donjon:porte_donjon,tag=porte4]
execute in interregne:donjon_1 run summon donjon:porte_donjon -7.50 30 -18.50 {Tags:["porte4","suspendu_porte"],Rotation:[-135.0f,0f],Couleur:3,Largeur:6.0f,Hauteur:8.0f}
execute in interregne:donjon_1 run forceload remove -50 -22 -5 23
execute in interregne:donjon_1 run scoreboard players set #verte2 suspendu 2
