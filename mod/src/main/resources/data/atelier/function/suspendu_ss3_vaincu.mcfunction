# [claude-build] Le Gardien des Racines est mort : la sortie de la salle du boss s'ouvre.
execute in interregne:donjon_1 run scoreboard players set #boss suspendu 3
execute in interregne:donjon_1 run scoreboard players operation #libre cine_d1 = #t cine_d1
execute in interregne:donjon_1 run execute if score #libre cine_d1 matches 0 run function atelier:suspendu_cine_debut_sortie
execute in interregne:donjon_1 run execute unless score #libre cine_d1 matches 0 run function atelier:suspendu_ss3_ouvrir_sortie
execute in interregne:donjon_1 run execute positioned 205 -58 -20 run title @a[distance=..90] title {"text":"Le Gardien est vaincu","color":"green"}
