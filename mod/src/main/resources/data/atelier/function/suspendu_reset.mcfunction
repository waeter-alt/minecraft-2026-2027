# [claude-build] Remise a zero du donjon : cinematique arretee, monstres retires, coffres remis, portes refermees, scores a zero, cles retirees.
execute in interregne:donjon_1 run scoreboard objectives add suspendu dummy
execute in interregne:donjon_1 run scoreboard objectives add cine_d1 dummy
execute in interregne:donjon_1 run scoreboard objectives add cine_mode_d1 dummy
execute in interregne:donjon_1 run execute if score #t cine_d1 matches 1.. run function atelier:suspendu_cine_fin
# [interregne] « gamerule doMobSpawning false » retiré : ce réglage vaut pour tout le serveur, la cité comprise
execute in interregne:donjon_1 run scoreboard players set #s1 suspendu 0
execute in interregne:donjon_1 run scoreboard players set #s2 suspendu 0
execute in interregne:donjon_1 run scoreboard players set #s3 suspendu 0
execute in interregne:donjon_1 run scoreboard players set #s3a suspendu 0
execute in interregne:donjon_1 run scoreboard players set #s4 suspendu 0
execute in interregne:donjon_1 run scoreboard players set #p1 suspendu 0
execute in interregne:donjon_1 run scoreboard players set #p2 suspendu 0
execute in interregne:donjon_1 run scoreboard players set #p3 suspendu 0
execute in interregne:donjon_1 run scoreboard players set #pm1 suspendu 0
execute in interregne:donjon_1 run kill @e[distance=0..,type=donjon:sentinelle_racines,tag=suspendu_s1]
execute in interregne:donjon_1 run kill @e[distance=0..,tag=suspendu_ss1a]
execute in interregne:donjon_1 run kill @e[distance=0..,tag=suspendu_ss1b]
execute in interregne:donjon_1 run kill @e[distance=0..,tag=suspendu_ss1m]
execute in interregne:donjon_1 run setblock 0 30 -32 minecraft:air
execute in interregne:donjon_1 run schedule clear atelier:suspendu_p1_glisse
execute in interregne:donjon_1 run schedule clear atelier:suspendu_p1_fin
execute in interregne:donjon_1 run schedule clear atelier:suspendu_p2_glisse
execute in interregne:donjon_1 run schedule clear atelier:suspendu_p2_fin
execute in interregne:donjon_1 run schedule clear atelier:suspendu_p3_glisse
execute in interregne:donjon_1 run schedule clear atelier:suspendu_p3_fin
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pm1_glisse
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pm1_fin
execute in interregne:donjon_1 run kill @e[distance=0..,type=donjon:porte_donjon,tag=porte1]
execute in interregne:donjon_1 run summon donjon:porte_donjon 11.20 30 -40.50 {Tags:["porte1","suspendu_porte"],Rotation:[52.4f,0f],Couleur:0,Largeur:7.0f,Hauteur:8.0f}
execute in interregne:donjon_1 run kill @e[distance=0..,type=donjon:porte_donjon,tag=porte2]
execute in interregne:donjon_1 run summon donjon:porte_donjon -12.50 30 -42.00 {Tags:["porte2","suspendu_porte"],Rotation:[-49.4f,0f],Couleur:1,Largeur:7.0f,Hauteur:8.0f}
execute in interregne:donjon_1 run kill @e[distance=0..,type=donjon:porte_donjon,tag=porte3]
execute in interregne:donjon_1 run summon donjon:porte_donjon -1.00 30 -47.00 {Tags:["porte3","suspendu_porte"],Rotation:[0.0f,0f],Couleur:2,Largeur:12.0f,Hauteur:8.0f}
execute in interregne:donjon_1 run kill @e[distance=0..,type=donjon:porte_donjon,tag=portem1]
execute in interregne:donjon_1 run summon donjon:porte_donjon 7.50 2 -9.00 {Tags:["portem1","suspendu_porte"],Rotation:[0.0f,0f],Couleur:0,Largeur:11.0f,Hauteur:8.0f}
execute in interregne:donjon_1 run place template atelier:suspendu_porte1 9 30 -43
execute in interregne:donjon_1 run place template atelier:suspendu_porte2 -15 30 -45
execute in interregne:donjon_1 run place template atelier:suspendu_porte3 -7 30 -48
execute in interregne:donjon_1 run place template atelier:suspendu_portem1 2 2 -10
execute in interregne:donjon_1 run setblock -19 -5 14 minecraft:air
execute in interregne:donjon_1 run setblock 12 13 -36 minecraft:air
execute in interregne:donjon_1 run scoreboard players set #mt suspendu 0
execute in interregne:donjon_1 run scoreboard players set #mq suspendu 0
execute in interregne:donjon_1 run scoreboard players set #mok suspendu 0
execute in interregne:donjon_1 run setblock 3 16 -37 minecraft:red_concrete
execute in interregne:donjon_1 run setblock 3 16 -35 minecraft:blue_concrete
execute in interregne:donjon_1 run setblock 3 16 -33 minecraft:lime_concrete
execute in interregne:donjon_1 run setblock 3 16 -31 minecraft:yellow_concrete
execute in interregne:donjon_1 run setblock 3 16 -29 minecraft:purple_concrete
execute in interregne:donjon_1 run setblock 3 14 -37 minecraft:note_block[instrument=bell,note=5,powered=false]
execute in interregne:donjon_1 run setblock 3 14 -35 minecraft:note_block[instrument=chime,note=8,powered=false]
execute in interregne:donjon_1 run setblock 3 14 -33 minecraft:note_block[instrument=bit,note=10,powered=false]
execute in interregne:donjon_1 run setblock 3 14 -31 minecraft:note_block[instrument=iron_xylophone,note=12,powered=false]
execute in interregne:donjon_1 run setblock 3 14 -29 minecraft:note_block[instrument=xylophone,note=15,powered=false]
execute in interregne:donjon_1 run clear @a[distance=0..] donjon:cle_bleue
execute in interregne:donjon_1 run clear @a[distance=0..] donjon:cle_jaune
execute in interregne:donjon_1 run clear @a[distance=0..] donjon:cle_rouge
execute in interregne:donjon_1 run tellraw @a[distance=0..] {"text":"Donjon remis à zéro.","color":"gray"}
execute in interregne:donjon_1 run scoreboard players set #l1 suspendu 0
execute in interregne:donjon_1 run setblock 122 -17 -44 donjon:levier_racine[face=floor,facing=north,powered=false]
execute in interregne:donjon_1 run fill 90 -15 -28 90 -6 -28 minecraft:air
execute in interregne:donjon_1 run fill 82 -15 -22 82 -6 -22 minecraft:air
execute in interregne:donjon_1 run fill 89 -61 -30 91 -18 -30 minecraft:air
execute in interregne:donjon_1 run fill 88 -61 -29 92 -18 -29 minecraft:air
execute in interregne:donjon_1 run fill 88 -61 -28 92 -18 -28 minecraft:air
execute in interregne:donjon_1 run fill 88 -61 -27 92 -18 -27 minecraft:air
execute in interregne:donjon_1 run fill 89 -61 -26 91 -18 -26 minecraft:air
execute in interregne:donjon_1 run setblock 90 -16 -28 minecraft:air
execute in interregne:donjon_1 run scoreboard players set #l2 suspendu 0
execute in interregne:donjon_1 run setblock 62 -16 -16 donjon:levier_racine[face=floor,facing=north,powered=false]
execute in interregne:donjon_1 run fill 88 -15 -56 88 -6 -56 minecraft:air
execute in interregne:donjon_1 run scoreboard players set #l3 suspendu 0
execute in interregne:donjon_1 run setblock 87 -17 -60 donjon:levier_racine[face=floor,facing=north,powered=false]
execute in interregne:donjon_1 run fill 112 -15 14 112 -6 14 minecraft:air
execute in interregne:donjon_1 run fill 119 -15 41 119 -6 41 minecraft:air
execute in interregne:donjon_1 run fill 111 -61 12 113 -18 12 minecraft:air
execute in interregne:donjon_1 run fill 110 -61 13 114 -18 13 minecraft:air
execute in interregne:donjon_1 run fill 110 -61 14 114 -18 14 minecraft:air
execute in interregne:donjon_1 run fill 110 -61 15 114 -18 15 minecraft:air
execute in interregne:donjon_1 run fill 111 -61 16 113 -18 16 minecraft:air
execute in interregne:donjon_1 run setblock 112 -16 14 minecraft:air
execute in interregne:donjon_1 run scoreboard players set #l4 suspendu 0
execute in interregne:donjon_1 run setblock 47 -17 61 donjon:levier_racine[face=floor,facing=north,powered=false]
execute in interregne:donjon_1 run fill 45 -15 92 45 -6 92 minecraft:air
execute in interregne:donjon_1 run scoreboard players set #l5 suspendu 0
execute in interregne:donjon_1 run setblock 27 -17 100 donjon:levier_racine[face=floor,facing=north,powered=false]
execute in interregne:donjon_1 run fill 75 -15 93 75 -6 93 minecraft:air
execute in interregne:donjon_1 run fill 97 -15 91 97 -6 91 minecraft:air
execute in interregne:donjon_1 run fill 119 -15 89 119 -6 89 minecraft:air
execute in interregne:donjon_1 run fill 141 -15 86 141 -6 86 minecraft:air
execute in interregne:donjon_1 run fill 74 -61 91 76 -18 91 minecraft:air
execute in interregne:donjon_1 run fill 73 -61 92 77 -18 92 minecraft:air
execute in interregne:donjon_1 run fill 73 -61 93 77 -18 93 minecraft:air
execute in interregne:donjon_1 run fill 73 -61 94 77 -18 94 minecraft:air
execute in interregne:donjon_1 run fill 74 -61 95 76 -18 95 minecraft:air
execute in interregne:donjon_1 run setblock 75 -16 93 minecraft:air
execute in interregne:donjon_1 run fill 96 -61 89 98 -18 89 minecraft:air
execute in interregne:donjon_1 run fill 95 -61 90 99 -18 90 minecraft:air
execute in interregne:donjon_1 run fill 95 -61 91 99 -18 91 minecraft:air
execute in interregne:donjon_1 run fill 95 -61 92 99 -18 92 minecraft:air
execute in interregne:donjon_1 run fill 96 -61 93 98 -18 93 minecraft:air
execute in interregne:donjon_1 run setblock 97 -16 91 minecraft:air
execute in interregne:donjon_1 run fill 118 -61 87 120 -18 87 minecraft:air
execute in interregne:donjon_1 run fill 117 -61 88 121 -18 88 minecraft:air
execute in interregne:donjon_1 run fill 117 -61 89 121 -18 89 minecraft:air
execute in interregne:donjon_1 run fill 117 -61 90 121 -18 90 minecraft:air
execute in interregne:donjon_1 run fill 118 -61 91 120 -18 91 minecraft:air
execute in interregne:donjon_1 run setblock 119 -16 89 minecraft:air
execute in interregne:donjon_1 run scoreboard players set #e_B suspendu 0
execute in interregne:donjon_1 run scoreboard players set #e_C suspendu 0
execute in interregne:donjon_1 run scoreboard players set #e_A suspendu 0
execute in interregne:donjon_1 run scoreboard players set #e_F suspendu 0
execute in interregne:donjon_1 run scoreboard players set #e_PONT suspendu 0
execute in interregne:donjon_1 run scoreboard players set #e_G suspendu 0
execute in interregne:donjon_1 run scoreboard players set #e_H suspendu 0
execute in interregne:donjon_1 run scoreboard players set #e_I suspendu 0
execute in interregne:donjon_1 run kill @e[distance=0..,tag=suspendu_ss2e]
execute in interregne:donjon_1 run setblock 153 -17 100 minecraft:air
execute in interregne:donjon_1 run scoreboard players set #boss suspendu 0
execute in interregne:donjon_1 run kill @e[distance=0..,type=donjon:golem]
execute in interregne:donjon_1 run kill @e[distance=0..,type=donjon:graine]
execute in interregne:donjon_1 run schedule clear atelier:suspendu_ss3_invoque
execute in interregne:donjon_1 run function atelier:suspendu_ss3_fermer_sortie
# [claude-build] melodie au hasard
execute in interregne:donjon_1 run function atelier:suspendu_mus_melange
# [claude-build] fin melodie au hasard
# [claude-build] salle verte
execute in interregne:donjon_1 run function atelier:suspendu_sv_reset
# [claude-build] fin salle verte
# [claude-build] barre du rodeur
execute in interregne:donjon_1 run function atelier:suspendu_rodeur_barre_fin
# [claude-build] fin barre du rodeur
# [claude-build] Nouveau tour du donjon : chaque coffre vide redonne un objet a chaque joueur.
execute in interregne:donjon_1 run scoreboard objectives add butin dummy
execute in interregne:donjon_1 run scoreboard players add suspendu butin 1
