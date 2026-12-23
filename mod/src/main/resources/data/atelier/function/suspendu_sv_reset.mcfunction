# [claude-build] Remise a zero de la salle verte : monstres et coffre retires, porte verte refermee, cle verte reprise.
execute in interregne:donjon_1 run kill @e[distance=0..,tag=suspendu_sv]
execute in interregne:donjon_1 run bossbar remove atelier:suspendu_sv
execute in interregne:donjon_1 run scoreboard players set #sv suspendu 0
execute in interregne:donjon_1 run scoreboard players set #vague suspendu 0
execute in interregne:donjon_1 run scoreboard players set #vpret suspendu 0
execute in interregne:donjon_1 run scoreboard players set #p4 suspendu 0
execute in interregne:donjon_1 run schedule clear atelier:suspendu_sv_vague_1
execute in interregne:donjon_1 run schedule clear atelier:suspendu_sv_vague_2
execute in interregne:donjon_1 run schedule clear atelier:suspendu_sv_vague_3
execute in interregne:donjon_1 run schedule clear atelier:suspendu_p4_glisse
execute in interregne:donjon_1 run schedule clear atelier:suspendu_p4_fin
execute in interregne:donjon_1 run setblock -30 30 3 minecraft:air
execute in interregne:donjon_1 run clear @a[distance=0..] donjon:cle_verte
execute in interregne:donjon_1 run execute if score #verte2 suspendu matches 2 run kill @e[distance=0..,type=donjon:porte_donjon,tag=porte4]
execute in interregne:donjon_1 run execute if score #verte2 suspendu matches 2 run summon donjon:porte_donjon -7.50 30 -18.50 {Tags:["porte4","suspendu_porte"],Rotation:[-135.0f,0f],Couleur:3,Largeur:6.0f,Hauteur:8.0f}
execute in interregne:donjon_1 run execute if score #verte2 suspendu matches 2 run function atelier:suspendu_p4_barrieres
