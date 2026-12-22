# [claude-build] Le levier du Sas est tire : la porte du Sas monte, en cinematique (ou tout de suite si une autre est en cours).
execute in interregne:donjon_2 run scoreboard players set #sasp station 1
execute in interregne:donjon_2 run scoreboard players set #etape station 0
execute in interregne:donjon_2 run scoreboard players set #calme station 0
execute in interregne:donjon_2 run scoreboard players operation #libre cine_d2 = #t cine_d2
execute in interregne:donjon_2 run execute if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_sas
execute in interregne:donjon_2 run execute unless score #libre cine_d2 matches 0 run function atelier:station_sas_ouvrir
