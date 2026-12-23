# [claude-build] Un tick de cinematique (appelee quand #t cine est au moins 1).
execute in interregne:donjon_1 run scoreboard players add #t cine_d1 1
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 10 run function atelier:suspendu_cine_coffre
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 24 run function atelier:suspendu_cine_portem1
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 40 run function atelier:suspendu_cine_boss
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 45 run function atelier:suspendu_cine_rodeur
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 44 run function atelier:suspendu_cine_gardien
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 42 run function atelier:suspendu_cine_musique
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 43 run function atelier:suspendu_cine_verte
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 41 run function atelier:suspendu_cine_sortie
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 60 run function atelier:suspendu_cine_cle
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 61 run function atelier:suspendu_cine_levier1
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 62 run function atelier:suspendu_cine_levier2
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 63 run function atelier:suspendu_cine_levier3
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 64 run function atelier:suspendu_cine_levier4
execute in interregne:donjon_1 run execute if score #t cine_d1 matches 6.. as @a[distance=0..,tag=cine] at @s unless entity @e[type=minecraft:armor_stand,tag=cine_cam,distance=..1.5] run function atelier:suspendu_cine_retour_joueur
execute in interregne:donjon_1 run execute unless score #id cine_d1 matches 60 unless score #id cine_d1 matches 61 unless score #id cine_d1 matches 62 unless score #id cine_d1 matches 63 unless score #id cine_d1 matches 64 unless score #id cine_d1 matches 44 if score #t cine_d1 matches 112.. run function atelier:suspendu_cine_fin
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 60 if score #t cine_d1 matches 212.. run function atelier:suspendu_cine_fin
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 61 if score #t cine_d1 matches 112.. run function atelier:suspendu_cine_fin
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 62 if score #t cine_d1 matches 112.. run function atelier:suspendu_cine_fin
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 63 if score #t cine_d1 matches 112.. run function atelier:suspendu_cine_fin
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 64 if score #t cine_d1 matches 112.. run function atelier:suspendu_cine_fin
execute in interregne:donjon_1 run execute if score #id cine_d1 matches 44 if score #t cine_d1 matches 162.. run function atelier:suspendu_cine_fin
