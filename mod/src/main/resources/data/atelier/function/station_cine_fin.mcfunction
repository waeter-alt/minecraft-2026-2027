# [claude-build] Fin de la cinematique (ou arret force) : tous les joueurs sont rendus, la camera disparait.
execute in interregne:donjon_2 run execute as @a[distance=0..,tag=cine] run function atelier:station_cine_retour_joueur
execute in interregne:donjon_2 run kill @e[distance=0..,type=minecraft:item_display,tag=cine_cam]
execute in interregne:donjon_2 run kill @e[distance=0..,type=minecraft:marker,tag=cine_retour]
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 0
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 0
