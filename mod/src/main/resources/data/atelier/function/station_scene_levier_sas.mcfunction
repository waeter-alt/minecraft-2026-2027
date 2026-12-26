# [claude-build] Lance la scene « levier_sas », ou la met en attente si une autre joue.
execute in interregne:donjon_2 run scoreboard players set #sclev station 0
execute in interregne:donjon_2 run execute if score #sasp station matches 1 run return 0
execute in interregne:donjon_2 run scoreboard players operation #libre cine_d2 = #t cine_d2
execute in interregne:donjon_2 run execute if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_levier_sas
execute in interregne:donjon_2 run execute unless score #libre cine_d2 matches 0 run scoreboard players set #q6 station 1
execute in interregne:donjon_2 run execute unless score #libre cine_d2 matches 0 run scoreboard players set #attente station 1
execute in interregne:donjon_2 run scoreboard players set #etape station 3
execute in interregne:donjon_2 run scoreboard players set #calme station 0
