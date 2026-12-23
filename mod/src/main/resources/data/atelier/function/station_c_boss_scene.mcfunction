# [claude-build] La trappe 2 puis la grille de la salle de la pompe, en cinematique (ou tout de suite si une autre scene est en cours).
execute in interregne:donjon_2 run scoreboard players operation #libre cine_d2 = #t cine_d2
execute in interregne:donjon_2 run execute if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_scaph
execute in interregne:donjon_2 run execute unless score #libre cine_d2 matches 0 run function atelier:station_c_boss_ouvrir
