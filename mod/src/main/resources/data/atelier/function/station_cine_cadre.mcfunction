# [claude-build] Un tick de cinematique (appelee quand #t cine est au moins 1).
execute in interregne:donjon_2 run scoreboard players add #t cine_d2 1
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 10 run function atelier:station_cine_bas
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 11 run function atelier:station_cine_bonde
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 12 run function atelier:station_cine_bouche_a
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 13 run function atelier:station_cine_bouche_b
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 14 run function atelier:station_cine_bouche_c
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 15 run function atelier:station_cine_cape
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 16 run function atelier:station_cine_depart
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 17 run function atelier:station_cine_eau
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 18 run function atelier:station_cine_leviathan
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 19 run function atelier:station_cine_levier_sas
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 20 run function atelier:station_cine_median
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 21 run function atelier:station_cine_plaque1
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 22 run function atelier:station_cine_plaque2
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 23 run function atelier:station_cine_plaque3
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 24 run function atelier:station_cine_pompe_1
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 25 run function atelier:station_cine_pompe_2
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 26 run function atelier:station_cine_pompe_3
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 27 run function atelier:station_cine_poste
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 28 run function atelier:station_cine_sas
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 29 run function atelier:station_cine_scaph
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 30 run function atelier:station_cine_scaph_grille
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 31 run function atelier:station_cine_scaph_intro
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 32 run function atelier:station_cine_sortie
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 33 run function atelier:station_cine_valves_c
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 34 run function atelier:station_cine_vanne_d
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 35 run function atelier:station_cine_volant_1
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 36 run function atelier:station_cine_volant_2
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 37 run function atelier:station_cine_volant_3
execute in interregne:donjon_2 run execute if score #t cine_d2 matches 6.. as @a[distance=0..,tag=cine] at @s unless entity @e[type=minecraft:item_display,tag=cine_cam,distance=..1.5] run function atelier:station_cine_retour_joueur
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 10 if score #t cine_d2 matches 172.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 11 if score #t cine_d2 matches 172.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 12 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 13 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 14 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 15 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 16 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 17 if score #t cine_d2 matches 302.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 18 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 19 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 20 if score #t cine_d2 matches 172.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 21 if score #t cine_d2 matches 82.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 22 if score #t cine_d2 matches 82.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 23 if score #t cine_d2 matches 82.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 24 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 25 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 26 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 27 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 28 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 29 if score #t cine_d2 matches 72.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 30 if score #t cine_d2 matches 82.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 31 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 32 if score #t cine_d2 matches 122.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 33 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 34 if score #t cine_d2 matches 182.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 35 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 36 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
execute in interregne:donjon_2 run execute if score #id cine_d2 matches 37 if score #t cine_d2 matches 112.. run function atelier:station_cine_fin
