# [claude-build] Un pas du regard : sur une cloche, le message ; sinon un pas plus loin (rend 1 si une cloche est vue).
execute in interregne:donjon_1 run execute if block ~ ~ ~ donjon:cloche_racine run title @s actionbar {"text":"Sonnez la cloche pour revenir devant les portes","color":"gold"}
execute in interregne:donjon_1 run execute if block ~ ~ ~ donjon:cloche_racine run return 1
execute in interregne:donjon_1 run scoreboard players add #pas suspendu 1
execute in interregne:donjon_1 run execute if score #pas suspendu matches ..20 positioned ^ ^ ^0.25 run return run function atelier:suspendu_cloche_vise
execute in interregne:donjon_1 run return 0
