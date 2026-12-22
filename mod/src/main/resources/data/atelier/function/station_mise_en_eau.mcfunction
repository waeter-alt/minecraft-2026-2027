# [claude-build] Un joueur entre dans la Grande Cuve (par le Sas) : la station se met en route et la Cuve se remplit, en cinematique (ou d'un coup si une autre est en cours). Une seule fois.
execute in interregne:donjon_2 run scoreboard players set #eau station 1
execute in interregne:donjon_2 run scoreboard players operation #libre cine_d2 = #t cine_d2
execute in interregne:donjon_2 run execute if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_eau
execute in interregne:donjon_2 run execute unless score #libre cine_d2 matches 0 run function atelier:station_eau_tout
