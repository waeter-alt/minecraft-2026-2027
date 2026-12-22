# [claude-build] Fin de la cinematique (ou arret force) : tous les joueurs sont rendus, la camera disparait.
execute in interregne:donjon_1 run execute as @a[distance=0..,tag=cine] run function atelier:suspendu_cine_retour_joueur
execute in interregne:donjon_1 run kill @e[distance=0..,type=minecraft:armor_stand,tag=cine_cam]
execute in interregne:donjon_1 run kill @e[distance=0..,type=minecraft:marker,tag=cine_retour]
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 0
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 0
