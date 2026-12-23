# [claude-build] Plaque lestee 3 : un joueur leste s'est tenu dessus ; une courte cinematique montre ce qu'elle ouvre (ou ca s'ouvre tout de suite si une autre scene est en cours).
execute in interregne:donjon_2 run scoreboard players set #pl3 station 1
execute in interregne:donjon_2 run execute positioned 102 -22 -128 run particle minecraft:wax_on ~0.5 ~0.5 ~0.5 0.8 0.2 0.8 0.1 30
execute in interregne:donjon_2 run execute positioned 102 -22 -128 run playsound minecraft:block.copper_bulb.turn_on master @a[distance=..40] ~ ~ ~ 2 0.7
execute in interregne:donjon_2 run scoreboard players operation #libre cine_d2 = #t cine_d2
execute in interregne:donjon_2 run execute if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_plaque3
execute in interregne:donjon_2 run execute unless score #libre cine_d2 matches 0 run function atelier:station_b_ouvrir_3
