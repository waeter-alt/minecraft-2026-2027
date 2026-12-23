# [claude-build] Ouvre la porte m1 (bleue) : une cinematique montre la porte qui se leve (ou elle se leve tout de suite si une cinematique est en cours).
execute in interregne:donjon_1 run scoreboard players set #pm1 suspendu 1
execute in interregne:donjon_1 run scoreboard players operation #libre cine_d1 = #t cine_d1
execute in interregne:donjon_1 run execute if score #libre cine_d1 matches 0 run function atelier:suspendu_cine_debut_portem1
execute in interregne:donjon_1 run execute unless score #libre cine_d1 matches 0 run function atelier:suspendu_pm1_lever
