# [claude-build] Trois secondes apres la mort du boss : la cinematique montre la porte de sortie qui s'ouvre (ou elle s'ouvre tout de suite si une autre scene est en cours).
execute in interregne:donjon_2 run scoreboard players operation #libre cine_d2 = #t cine_d2
execute in interregne:donjon_2 run execute if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_sortie
execute in interregne:donjon_2 run execute unless score #libre cine_d2 matches 0 run function atelier:station_sortie_ouvrir
