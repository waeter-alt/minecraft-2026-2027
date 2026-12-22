# [claude-build] Rend un joueur : il quitte la camera, retrouve sa place (et son regard) et son mode de jeu. Execute en tant que ce joueur.
execute in interregne:donjon_2 run spectate
execute in interregne:donjon_2 run scoreboard players operation #cherche cine_d2 = @s cine_d2
execute in interregne:donjon_2 run tag @s add cine_cible
execute in interregne:donjon_2 run execute as @e[distance=0..,type=minecraft:marker,tag=cine_retour] if score @s cine_d2 = #cherche cine_d2 run tp @a[distance=0..,tag=cine_cible,limit=1] @s
execute in interregne:donjon_2 run execute as @e[distance=0..,type=minecraft:marker,tag=cine_retour] if score @s cine_d2 = #cherche cine_d2 run kill @s
execute in interregne:donjon_2 run execute if score @s cine_mode_d2 matches 0 run gamemode survival @s
execute in interregne:donjon_2 run execute if score @s cine_mode_d2 matches 1 run gamemode creative @s
execute in interregne:donjon_2 run execute if score @s cine_mode_d2 matches 2 run gamemode adventure @s
execute in interregne:donjon_2 run tag @s remove cine_cible
execute in interregne:donjon_2 run tag @s remove cine
