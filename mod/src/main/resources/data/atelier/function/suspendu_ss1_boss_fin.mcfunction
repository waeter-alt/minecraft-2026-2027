# [claude-build] Le mini-boss est vaincu : une cinematique montre le coffre du grappin qui apparait sur l'estrade (ou le coffre apparait tout de suite si une autre cinematique est en cours).
execute in interregne:donjon_1 run scoreboard players set #s4 suspendu 2
execute in interregne:donjon_1 run scoreboard players operation #libre cine_d1 = #t cine_d1
execute in interregne:donjon_1 run execute if score #libre cine_d1 matches 0 run function atelier:suspendu_cine_debut_boss
execute in interregne:donjon_1 run execute unless score #libre cine_d1 matches 0 run function atelier:suspendu_ss1_boss_coffre
