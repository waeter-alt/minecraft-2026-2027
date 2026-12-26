# [claude-build] Remise a zero : cinematique arretee, monstres retires, volants baisses, temoins eteints, Sas referme, casier referme, Cuve videe, scores a zero.
execute in interregne:donjon_2 run function atelier:station_cine_fin
execute in interregne:donjon_2 run kill @e[distance=0..,tag=station_emb]
execute in interregne:donjon_2 run scoreboard players add station butin 1
execute in interregne:donjon_2 run setblock -61 29 -55 minecraft:waxed_copper_bulb[lit=false,powered=false]
execute in interregne:donjon_2 run setblock -61 29 -54 minecraft:waxed_copper_bulb[lit=false,powered=false]
execute in interregne:donjon_2 run setblock -61 29 -53 minecraft:waxed_copper_bulb[lit=false,powered=false]
execute in interregne:donjon_2 run setblock -2 29 -108 minecraft:waxed_copper_bulb[lit=false,powered=false]
execute in interregne:donjon_2 run setblock 0 29 -108 minecraft:waxed_copper_bulb[lit=false,powered=false]
execute in interregne:donjon_2 run setblock 2 29 -108 minecraft:waxed_copper_bulb[lit=false,powered=false]
execute in interregne:donjon_2 run kill @e[distance=0..,type=minecraft:marker,tag=station_trait_1]
execute in interregne:donjon_2 run kill @e[distance=0..,type=minecraft:marker,tag=station_trait_2]
execute in interregne:donjon_2 run kill @e[distance=0..,type=minecraft:marker,tag=station_trait_3]
execute in interregne:donjon_2 run schedule clear atelier:station_vestiaire_barriere
execute in interregne:donjon_2 run schedule clear atelier:station_sas_barriere
execute in interregne:donjon_2 run schedule clear atelier:station_scene_levier_sas
execute in interregne:donjon_2 run kill @e[distance=0..,type=donjon:porte_station]
execute in interregne:donjon_2 run summon donjon:porte_station 0.5 23 -80.5 {Tags:["station_porte_sas"],Rotation:[0f,0f],Largeur:7f,Hauteur:5f,Ouverte:0b}
execute in interregne:donjon_2 run summon donjon:porte_station -61.5 23 -53.5 {Tags:["station_porte_vestiaire"],Rotation:[90f,0f],Largeur:5f,Hauteur:5f,Ouverte:0b}
execute in interregne:donjon_2 run fill -3 23 -81 3 27 -81 minecraft:barrier
execute in interregne:donjon_2 run fill -62 23 -56 -62 27 -52 minecraft:barrier
execute in interregne:donjon_2 run setblock -43 23 -58 donjon:valve_station[couleur=rouge,tournee=false]
execute in interregne:donjon_2 run setblock 21 23 -50 donjon:valve_station[couleur=vert,tournee=false]
execute in interregne:donjon_2 run setblock 30 33 -60 donjon:valve_station[couleur=bleu,tournee=false]
execute in interregne:donjon_2 run setblock -65 24 -51 minecraft:air
execute in interregne:donjon_2 run setblock -5 20 -60 minecraft:air
execute in interregne:donjon_2 run setblock -92 24 -44 minecraft:air
execute in interregne:donjon_2 run setblock -92 23 -44 minecraft:air
execute in interregne:donjon_2 run setblock -92 23 -44 donjon:casier[facing=north,couleur=orange]{Items:[{Slot:13b,id:"donjon:cape_lestee",count:1}]}
execute in interregne:donjon_2 run function atelier:station_vider
execute in interregne:donjon_2 run function atelier:station_ecluses_fermer
execute in interregne:donjon_2 run setblock -110 -1 -215 create:copper_casing
execute in interregne:donjon_2 run setblock -104 -1 -219 donjon:pompe_station[facing=west,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run setblock 104 7 -147 minecraft:air
execute in interregne:donjon_2 run setblock 104 2 -143 donjon:pompe_station[facing=west,en_marche=false,waterlogged=false]
execute in interregne:donjon_2 run setblock -8 31 -234 minecraft:air
execute in interregne:donjon_2 run setblock 4 24 -231 donjon:pompe_station[facing=west,en_marche=false,waterlogged=false]
execute in interregne:donjon_2 run setblock 18 -61 -176 donjon:pompe_station[facing=south,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run setblock 37 -61 -143 donjon:pompe_station[facing=west,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run setblock 18 -61 -111 donjon:pompe_station[facing=north,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run setblock -19 -61 -111 donjon:pompe_station[facing=north,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run setblock -37 -61 -143 donjon:pompe_station[facing=east,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run setblock -19 -61 -176 donjon:pompe_station[facing=south,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run scoreboard players set #a3 station 0
execute in interregne:donjon_2 run scoreboard players set #a4 station 0
execute in interregne:donjon_2 run scoreboard players set #gA station 0
execute in interregne:donjon_2 run setblock -89 -1 -206 donjon:pompe_station[facing=north,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run setblock -75 -1 -225 donjon:pompe_station[facing=south,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run setblock -61 -1 -206 donjon:pompe_station[facing=north,en_marche=false,waterlogged=true]
execute in interregne:donjon_2 run scoreboard players set #pA station 0
execute in interregne:donjon_2 run setblock -105 0 -215 donjon:valve_station[couleur=vert,tournee=false,waterlogged=true]
execute in interregne:donjon_2 run setblock 106 2 -142 donjon:valve_station[couleur=orange,tournee=false,waterlogged=false]
execute in interregne:donjon_2 run setblock 0 24 -232 donjon:valve_station[couleur=cyan,tournee=false,waterlogged=false]
execute in interregne:donjon_2 run scoreboard players set #b2 station 0
execute in interregne:donjon_2 run scoreboard players set #b3 station 0
execute in interregne:donjon_2 run scoreboard players set #cB station 0
execute in interregne:donjon_2 run scoreboard players set #pl1 station 0
execute in interregne:donjon_2 run setblock 80 -22 -143 donjon:plaque_station[active=false,waterlogged=true]
execute in interregne:donjon_2 run scoreboard players set #pl2 station 0
execute in interregne:donjon_2 run setblock 92 -22 -158 donjon:plaque_station[active=false,waterlogged=true]
execute in interregne:donjon_2 run scoreboard players set #pl3 station 0
execute in interregne:donjon_2 run setblock 102 -22 -128 donjon:plaque_station[active=false,waterlogged=true]
execute in interregne:donjon_2 run setblock 91 -22 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -21 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -20 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -19 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -18 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -22 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -21 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -20 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -19 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -18 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 93 -22 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 93 -21 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 93 -20 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 93 -19 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 93 -18 -156 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 101 -22 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 101 -21 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 101 -20 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 101 -19 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 101 -18 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 102 -22 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 102 -21 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 102 -20 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 102 -19 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 102 -18 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 103 -22 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 103 -21 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 103 -20 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 103 -19 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 103 -18 -130 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 86 -11 -146 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 86 -11 -145 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 86 -11 -144 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 86 -11 -143 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 86 -11 -142 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 86 -11 -141 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 86 -11 -140 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 87 -11 -146 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 87 -11 -145 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 87 -11 -144 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 87 -11 -143 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 87 -11 -142 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 87 -11 -141 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 87 -11 -140 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 88 -11 -146 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 88 -11 -145 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 88 -11 -144 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 88 -11 -143 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 88 -11 -142 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 88 -11 -141 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 88 -11 -140 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 89 -11 -146 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 89 -11 -145 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 89 -11 -144 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 89 -11 -143 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 89 -11 -142 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 89 -11 -141 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 89 -11 -140 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 90 -11 -146 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 90 -11 -145 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 90 -11 -144 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 90 -11 -143 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 90 -11 -142 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 90 -11 -141 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 90 -11 -140 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -11 -146 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -11 -145 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -11 -144 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -11 -143 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -11 -142 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -11 -141 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 91 -11 -140 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -11 -146 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -11 -145 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -11 -144 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -11 -143 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -11 -142 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -11 -141 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 92 -11 -140 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 88 -23 -144 minecraft:waxed_weathered_copper
execute in interregne:donjon_2 run setblock 88 -23 -143 minecraft:bricks
execute in interregne:donjon_2 run setblock 88 -23 -142 minecraft:waxed_weathered_copper
execute in interregne:donjon_2 run setblock 89 -23 -144 minecraft:bricks
execute in interregne:donjon_2 run setblock 89 -23 -143 minecraft:waxed_weathered_copper
execute in interregne:donjon_2 run setblock 89 -23 -142 minecraft:waxed_weathered_copper
execute in interregne:donjon_2 run setblock 90 -23 -144 minecraft:waxed_weathered_copper
execute in interregne:donjon_2 run setblock 90 -23 -143 minecraft:waxed_weathered_copper
execute in interregne:donjon_2 run setblock 90 -23 -142 minecraft:bricks
execute in interregne:donjon_2 run setblock 70 -11 -166 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 108 -4 -145 donjon:armoire_elec[facing=west,allumee=false]
execute in interregne:donjon_2 run setblock 108 -4 -137 donjon:armoire_elec[facing=west,allumee=false]
execute in interregne:donjon_2 run setblock 108 -4 -147 donjon:armoire_elec[facing=west,allumee=false]
execute in interregne:donjon_2 run setblock 108 -4 -135 donjon:armoire_elec[facing=west,allumee=false]
execute in interregne:donjon_2 run scoreboard players set #pB station 0
execute in interregne:donjon_2 run scoreboard players set #vap station 0
execute in interregne:donjon_2 run scoreboard players set #w1 station 0
execute in interregne:donjon_2 run scoreboard players set #w3 station 0
execute in interregne:donjon_2 run scoreboard players set #vc station 0
execute in interregne:donjon_2 run setblock -12 0 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -12 0 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -12 0 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -12 0 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -12 0 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 0 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 0 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 0 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 0 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 0 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 0 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 0 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 0 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 0 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 0 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 0 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 0 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 0 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 0 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 0 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 0 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 0 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 0 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 0 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 0 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run scoreboard players set #g1 station 0
execute in interregne:donjon_2 run setblock -12 14 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -12 14 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -12 14 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -12 14 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -12 14 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 14 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 14 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 14 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 14 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -11 14 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 14 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 14 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 14 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 14 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -10 14 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 14 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 14 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 14 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 14 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -9 14 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 14 -206 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 14 -205 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 14 -204 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 14 -203 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -8 14 -202 donjon:vanne_station[axis=y,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run scoreboard players set #g2 station 0
execute in interregne:donjon_2 run setblock -15 -14 -204 donjon:valve_station[couleur=rouge,tournee=false,waterlogged=true]
execute in interregne:donjon_2 run setblock 15 -14 -204 donjon:valve_station[couleur=bleu,tournee=false,waterlogged=true]
execute in interregne:donjon_2 run scoreboard players set #c1a station 0
execute in interregne:donjon_2 run scoreboard players set #c1b station 0
execute in interregne:donjon_2 run scoreboard players set #c1t station 0
execute in interregne:donjon_2 run bossbar set atelier:station_chrono visible false
execute in interregne:donjon_2 run setblock 3 1 -206 minecraft:water
execute in interregne:donjon_2 run setblock 3 1 -204 minecraft:water
execute in interregne:donjon_2 run setblock 3 1 -202 minecraft:water
execute in interregne:donjon_2 run schedule clear atelier:station_c_boss_scene
execute in interregne:donjon_2 run scoreboard players set #sm station 0
execute in interregne:donjon_2 run setblock -11 -15 -205 minecraft:prismarine_bricks
execute in interregne:donjon_2 run setblock -11 -15 -204 minecraft:prismarine_bricks
execute in interregne:donjon_2 run setblock -11 -15 -203 minecraft:prismarine_bricks
execute in interregne:donjon_2 run setblock -10 -15 -205 minecraft:prismarine_bricks
execute in interregne:donjon_2 run setblock -10 -15 -204 minecraft:sea_lantern
execute in interregne:donjon_2 run setblock -10 -15 -203 minecraft:prismarine_bricks
execute in interregne:donjon_2 run setblock -9 -15 -205 minecraft:prismarine_bricks
execute in interregne:donjon_2 run setblock -9 -15 -204 minecraft:prismarine_bricks
execute in interregne:donjon_2 run setblock -9 -15 -203 minecraft:prismarine_bricks
execute in interregne:donjon_2 run setblock -3 24 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -3 25 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -3 26 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -3 27 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -2 24 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -2 25 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -2 26 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -2 27 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -1 24 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -1 25 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -1 26 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -1 27 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 0 24 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 0 25 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 0 26 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 0 27 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 1 24 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 1 25 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 1 26 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 1 27 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 2 24 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 2 25 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 2 26 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 2 27 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 3 24 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 3 25 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 3 26 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 3 27 -224 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run scoreboard players set #rotor station 0
execute in interregne:donjon_2 run kill @e[distance=0..,tag=station_rotor_cristal]
execute in interregne:donjon_2 run scoreboard players set #rvn station 0
execute in interregne:donjon_2 run bossbar set atelier:station_scaph visible false
execute in interregne:donjon_2 run scoreboard players set #pC station 0
execute in interregne:donjon_2 run setblock 8 24 -235 donjon:armoire_elec[facing=west,allumee=false]
execute in interregne:donjon_2 run setblock 8 24 -231 donjon:armoire_elec[facing=west,allumee=false]
execute in interregne:donjon_2 run setblock 8 24 -226 donjon:armoire_elec[facing=west,allumee=false]
execute in interregne:donjon_2 run setblock -110 -1 -203 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -110 0 -203 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -110 1 -203 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -109 -1 -203 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -109 0 -203 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -109 1 -203 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -108 -1 -203 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -108 0 -203 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -108 1 -203 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -27 -23 -158 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -27 -22 -158 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -27 -21 -158 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -28 -23 -157 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -28 -22 -157 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -28 -21 -157 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -28 -23 -156 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -28 -22 -156 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -28 -21 -156 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -28 -23 -158 donjon:vanne_station[axis=z,east=true,north=false,south=true,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -28 -22 -158 donjon:vanne_station[axis=z,east=true,north=false,south=true,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -28 -21 -158 donjon:vanne_station[axis=z,east=true,north=false,south=true,waterlogged=false,west=false]
execute in interregne:donjon_2 run scoreboard players set #rca station 0
execute in interregne:donjon_2 run setblock 68 -3 -154 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 68 -3 -153 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 68 -3 -152 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 68 -2 -154 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 68 -2 -153 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 68 -2 -152 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 68 -1 -154 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 68 -1 -153 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 68 -1 -152 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 28 -3 -154 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 28 -2 -154 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 28 -1 -154 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 28 -3 -153 donjon:vanne_station[axis=z,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 28 -2 -153 donjon:vanne_station[axis=z,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 28 -1 -153 donjon:vanne_station[axis=z,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 29 -3 -152 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 29 -2 -152 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 29 -1 -152 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 29 -3 -153 donjon:vanne_station[axis=z,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 29 -2 -153 donjon:vanne_station[axis=z,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 29 -1 -153 donjon:vanne_station[axis=z,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run scoreboard players set #rcb station 0
execute in interregne:donjon_2 run setblock -9 24 -232 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -9 24 -231 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -9 24 -230 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -9 25 -232 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -9 25 -231 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -9 25 -230 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -9 26 -232 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -9 26 -231 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -9 26 -230 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -23 24 -171 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -23 25 -171 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -23 26 -171 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -22 24 -172 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -22 25 -172 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -22 26 -172 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -21 24 -172 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -21 25 -172 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -21 26 -172 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -23 24 -172 donjon:vanne_station[axis=x,east=true,north=false,south=true,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -23 25 -172 donjon:vanne_station[axis=x,east=true,north=false,south=true,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -23 26 -172 donjon:vanne_station[axis=x,east=true,north=false,south=true,waterlogged=false,west=false]
execute in interregne:donjon_2 run scoreboard players set #rcc station 0
execute in interregne:donjon_2 run setblock -2 29 -108 minecraft:waxed_copper_bulb[lit=false,powered=false]
execute in interregne:donjon_2 run setblock 0 29 -108 minecraft:waxed_copper_bulb[lit=false,powered=false]
execute in interregne:donjon_2 run setblock 2 29 -108 minecraft:waxed_copper_bulb[lit=false,powered=false]
execute in interregne:donjon_2 run scoreboard players set #pompes station 0
execute in interregne:donjon_2 run scoreboard players set #niv station 0
execute in interregne:donjon_2 run setblock 17 -31 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 17 -30 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 17 -29 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 17 -28 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 17 -27 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 17 -26 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 18 -31 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 18 -30 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 18 -29 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 18 -28 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 18 -27 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 18 -26 -168 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 19 -31 -167 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 19 -30 -167 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 19 -29 -167 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 19 -28 -167 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 19 -27 -167 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 19 -26 -167 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 20 -31 -167 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 20 -30 -167 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 20 -29 -167 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 20 -28 -167 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 20 -27 -167 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 20 -26 -167 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 20 -31 -166 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 20 -30 -166 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 20 -29 -166 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 20 -28 -166 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 20 -27 -166 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 20 -26 -166 donjon:vanne_station[axis=x,east=true,north=true,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 21 -31 -166 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 21 -30 -166 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 21 -29 -166 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 21 -28 -166 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 21 -27 -166 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 21 -26 -166 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 21 -31 -165 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 21 -30 -165 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 21 -29 -165 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 21 -28 -165 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 21 -27 -165 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 21 -26 -165 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 19 -31 -168 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 19 -30 -168 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 19 -29 -168 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 19 -28 -168 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 19 -27 -168 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run setblock 19 -26 -168 donjon:vanne_station[axis=x,east=false,north=false,south=true,waterlogged=false,west=true]
execute in interregne:donjon_2 run scoreboard players set #d station 0
execute in interregne:donjon_2 run scoreboard players set #dvu station 0
execute in interregne:donjon_2 run scoreboard players set #chD station 0
execute in interregne:donjon_2 run scoreboard players set #vp station 0
execute in interregne:donjon_2 run setblock 27 23 -192 donjon:levier_station[face=floor,facing=east,powered=false]
execute in interregne:donjon_2 run setblock 23 23 -174 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 23 -173 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 23 -172 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 24 -174 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 24 -173 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 24 -172 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 25 -174 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 25 -173 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 25 -172 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 26 -174 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 26 -173 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock 23 26 -172 donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=false,west=false]
execute in interregne:donjon_2 run setblock -5 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -5 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -5 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -5 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -4 -32 -147 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -4 -32 -146 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -4 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -4 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -4 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -4 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -4 -32 -141 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -4 -32 -140 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -3 -32 -147 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -3 -32 -146 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -3 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -3 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -3 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -3 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -3 -32 -141 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -3 -32 -140 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -148 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -147 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -146 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -141 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -140 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -2 -32 -139 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -148 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -147 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -146 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -141 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -140 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -1 -32 -139 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -148 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -147 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -146 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -141 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -140 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 0 -32 -139 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -148 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -147 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -146 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -141 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -140 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 1 -32 -139 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 2 -32 -147 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 2 -32 -146 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 2 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 2 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 2 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 2 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 2 -32 -141 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 2 -32 -140 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 3 -32 -147 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 3 -32 -146 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 3 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 3 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 3 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 3 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 3 -32 -141 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 3 -32 -140 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 4 -32 -145 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 4 -32 -144 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 4 -32 -143 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock 4 -32 -142 minecraft:waxed_copper_grate[waterlogged=false]
execute in interregne:donjon_2 run setblock -5 -37 -145 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -5 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -37 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -5 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -37 -143 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock -5 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -37 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -5 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -5 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -37 -147 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -4 -36 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -35 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -34 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -33 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -37 -146 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -4 -36 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -35 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -34 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -33 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -37 -145 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -4 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -37 -144 minecraft:sea_lantern
execute in interregne:donjon_2 run setblock -4 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -37 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -4 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -37 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -4 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -37 -141 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -4 -36 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -35 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -34 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -33 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -37 -140 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -4 -36 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -35 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -34 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -4 -33 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -37 -147 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -3 -36 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -35 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -34 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -33 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -37 -146 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -3 -36 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -35 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -34 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -33 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -37 -145 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock -3 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -37 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -3 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -37 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -3 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -37 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -3 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -37 -141 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -3 -36 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -35 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -34 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -33 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -37 -140 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -3 -36 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -35 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -34 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -3 -33 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -148 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -148 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -148 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -148 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -148 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -147 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -146 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -145 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -141 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -140 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -37 -139 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock -2 -36 -139 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -35 -139 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -34 -139 minecraft:stone
execute in interregne:donjon_2 run setblock -2 -33 -139 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -148 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -36 -148 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -148 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -148 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -148 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -147 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -36 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -147 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -146 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -36 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -146 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -145 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -141 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -36 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -141 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -140 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -36 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -140 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -37 -139 minecraft:sea_lantern
execute in interregne:donjon_2 run setblock -1 -36 -139 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -35 -139 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -34 -139 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -33 -139 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -148 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -36 -148 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -148 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -148 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -148 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -147 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -36 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -146 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -36 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -145 minecraft:sea_lantern
execute in interregne:donjon_2 run setblock 0 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -141 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -36 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -140 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -36 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -37 -139 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -36 -139 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -35 -139 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -34 -139 minecraft:stone
execute in interregne:donjon_2 run setblock 0 -33 -139 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -148 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -148 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -148 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -148 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -148 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -147 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -146 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -145 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -142 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -141 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -140 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -37 -139 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -36 -139 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -35 -139 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -34 -139 minecraft:stone
execute in interregne:donjon_2 run setblock 1 -33 -139 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -37 -147 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 2 -36 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -35 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -34 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -33 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -37 -146 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 2 -36 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -35 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -34 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -33 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -37 -145 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 2 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -37 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 2 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -37 -143 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock 2 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -37 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 2 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -37 -141 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 2 -36 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -35 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -34 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -33 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -37 -140 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 2 -36 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -35 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -34 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 2 -33 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -37 -147 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 3 -36 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -35 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -34 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -33 -147 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -37 -146 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 3 -36 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -35 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -34 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -33 -146 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -37 -145 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 3 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -37 -144 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock 3 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -37 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 3 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -37 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 3 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -37 -141 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 3 -36 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -35 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -34 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -33 -141 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -37 -140 minecraft:sea_lantern
execute in interregne:donjon_2 run setblock 3 -36 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -35 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -34 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 3 -33 -140 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -37 -145 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run setblock 4 -36 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -35 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -34 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -33 -145 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -37 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 4 -36 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -35 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -34 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -33 -144 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -37 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 4 -36 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -35 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -34 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -33 -143 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -37 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 4 -36 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -35 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -34 -142 minecraft:stone
execute in interregne:donjon_2 run setblock 4 -33 -142 minecraft:stone
execute in interregne:donjon_2 run setblock -1 -62 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -62 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -62 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -62 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -62 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -62 -142 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -62 -144 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -62 -143 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -62 -142 minecraft:cracked_deepslate_tiles
execute in interregne:donjon_2 run scoreboard players set #lg station 0
execute in interregne:donjon_2 run kill @e[distance=0..,tag=station_vg]
execute in interregne:donjon_2 run scoreboard players set #vg station 0
execute in interregne:donjon_2 run scoreboard players set #vgn station 0
execute in interregne:donjon_2 run scoreboard players set #vgt station 0
execute in interregne:donjon_2 run scoreboard players set #vgmax station 0
execute in interregne:donjon_2 run fill 31 23 -202 31 30 -182 minecraft:air replace donjon:vanne_station
execute in interregne:donjon_2 run bossbar set atelier:station_vagues visible false
execute in interregne:donjon_2 run setblock 0 -61 -149 minecraft:water
execute in interregne:donjon_2 run setblock 5 -61 -146 minecraft:water
execute in interregne:donjon_2 run setblock 5 -61 -140 minecraft:water
execute in interregne:donjon_2 run setblock 0 -61 -137 minecraft:water
execute in interregne:donjon_2 run setblock -5 -61 -140 minecraft:water
execute in interregne:donjon_2 run setblock -5 -61 -146 minecraft:water
execute in interregne:donjon_2 run schedule clear atelier:station_sortie_scene
execute in interregne:donjon_2 run kill @e[distance=0..,tag=station_boss]
execute in interregne:donjon_2 run kill @e[distance=0..,tag=station_cristal]
execute in interregne:donjon_2 run setblock -2 -61 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -2 -60 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -2 -59 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -2 -58 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -1 -61 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -1 -60 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -1 -59 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -1 -58 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 0 -61 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 0 -60 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 0 -59 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 0 -58 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 1 -61 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 1 -60 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 1 -59 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 1 -58 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 2 -61 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 2 -60 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 2 -59 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock 2 -58 -98 donjon:vanne_station[axis=x,east=false,north=false,south=false,waterlogged=true,west=false]
execute in interregne:donjon_2 run setblock -1 -62 -96 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -62 -95 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock -1 -62 -94 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -62 -96 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -62 -95 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 0 -62 -94 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -62 -96 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -62 -95 minecraft:deepslate_tiles
execute in interregne:donjon_2 run setblock 1 -62 -94 minecraft:deepslate_tiles
execute in interregne:donjon_2 run scoreboard players set #boss station 0
execute in interregne:donjon_2 run scoreboard players set #a3 station 0
execute in interregne:donjon_2 run scoreboard players set #a4 station 0
execute in interregne:donjon_2 run scoreboard players set #b2 station 0
execute in interregne:donjon_2 run scoreboard players set #b3 station 0
execute in interregne:donjon_2 run scoreboard players set #rotor station 0
execute in interregne:donjon_2 run scoreboard players set #att_pA station 0
execute in interregne:donjon_2 run scoreboard players set #att_col station 0
execute in interregne:donjon_2 run scoreboard players set #att_pB station 0
execute in interregne:donjon_2 run scoreboard players set #att_t1 station 0
execute in interregne:donjon_2 run scoreboard players set #att_pC station 0
execute in interregne:donjon_2 run scoreboard players set #gA station 0
execute in interregne:donjon_2 run scoreboard players set #cB station 0
execute in interregne:donjon_2 run scoreboard players set #chD station 0
execute in interregne:donjon_2 run scoreboard players set #v1 station 0
execute in interregne:donjon_2 run scoreboard players set #v2 station 0
execute in interregne:donjon_2 run scoreboard players set #v3 station 0
execute in interregne:donjon_2 run scoreboard players set #cv1 station 0
execute in interregne:donjon_2 run scoreboard players set #cv2 station 0
execute in interregne:donjon_2 run scoreboard players set #cv3 station 0
execute in interregne:donjon_2 run scoreboard players set #temoins station 0
execute in interregne:donjon_2 run scoreboard players set #emb station 0
execute in interregne:donjon_2 run scoreboard players set #eau station 0
execute in interregne:donjon_2 run scoreboard players set #tic station 0
execute in interregne:donjon_2 run scoreboard players set #obj station 0
execute in interregne:donjon_2 run scoreboard players set #vest station 0
execute in interregne:donjon_2 run scoreboard players set #cape station 0
execute in interregne:donjon_2 run scoreboard players set #sasp station 0
execute in interregne:donjon_2 run scoreboard players set #dep station 0
execute in interregne:donjon_2 run scoreboard players set #sclev station 0
execute in interregne:donjon_2 run scoreboard players set #attente station 0
execute in interregne:donjon_2 run scoreboard players set #etape station 0
execute in interregne:donjon_2 run scoreboard players set #calme station 0
execute in interregne:donjon_2 run scoreboard players set #q1 station 0
execute in interregne:donjon_2 run scoreboard players set #q2 station 0
execute in interregne:donjon_2 run scoreboard players set #q3 station 0
execute in interregne:donjon_2 run scoreboard players set #q4 station 0
execute in interregne:donjon_2 run scoreboard players set #q5 station 0
execute in interregne:donjon_2 run scoreboard players set #q6 station 0
execute in interregne:donjon_2 run scoreboard players set #q7 station 0
execute in interregne:donjon_2 run scoreboard players set #q8 station 0
execute in interregne:donjon_2 run scoreboard players set #q9 station 0
execute in interregne:donjon_2 run scoreboard players set #q10 station 0
execute in interregne:donjon_2 run scoreboard players set #q11 station 0
execute in interregne:donjon_2 run scoreboard players set #q12 station 0
execute in interregne:donjon_2 run scoreboard players set #q13 station 0
execute in interregne:donjon_2 run scoreboard players set #q14 station 0
execute in interregne:donjon_2 run scoreboard players set #q15 station 0
execute in interregne:donjon_2 run scoreboard players set #q16 station 0
execute in interregne:donjon_2 run scoreboard players set #lance station 0
execute in interregne:donjon_2 run tellraw @a[distance=0..] {"text":"Station remise à zéro.","color":"gray"}
