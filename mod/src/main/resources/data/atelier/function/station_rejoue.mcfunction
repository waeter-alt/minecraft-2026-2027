# [claude-build] Trois minutes sans avancer : la scene de l'etape ou l'on en est se rejoue (sans rien changer au monde).
execute in interregne:donjon_2 run scoreboard players set #calme station 0
execute in interregne:donjon_2 run execute if score #etape station matches 1 run function atelier:station_cine_debut_depart
execute in interregne:donjon_2 run execute if score #etape station matches 2 run function atelier:station_cine_debut_cape
execute in interregne:donjon_2 run execute if score #etape station matches 3 run function atelier:station_cine_debut_levier_sas
execute in interregne:donjon_2 run execute if score #etape station matches 4 run function atelier:station_cine_debut_bouche_a
execute in interregne:donjon_2 run execute if score #etape station matches 5 run function atelier:station_cine_debut_pompe_1
execute in interregne:donjon_2 run execute if score #etape station matches 6 run function atelier:station_cine_debut_pompe_2
execute in interregne:donjon_2 run execute if score #etape station matches 7 run function atelier:station_cine_debut_pompe_3
execute in interregne:donjon_2 run execute if score #etape station matches 8 run function atelier:station_cine_debut_poste
