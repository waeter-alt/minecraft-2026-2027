# [claude-build] Un joueur entre dans la cinematique : sa place et son mode de jeu sont gardes, puis il regarde par la camera. Execute en tant que ce joueur.
execute in interregne:donjon_1 run tag @s add cine
execute in interregne:donjon_1 run scoreboard players add #nb cine_d1 1
execute in interregne:donjon_1 run scoreboard players operation @s cine_d1 = #nb cine_d1
execute in interregne:donjon_1 run execute store result score @s cine_mode_d1 run data get entity @s playerGameType
execute in interregne:donjon_1 run summon minecraft:marker ~ ~ ~ {Tags:["cine_retour","cine_neuf"]}
execute in interregne:donjon_1 run tp @e[distance=0..,type=minecraft:marker,tag=cine_neuf] @s
execute in interregne:donjon_1 run scoreboard players operation @e[distance=0..,type=minecraft:marker,tag=cine_neuf] cine_d1 = @s cine_d1
execute in interregne:donjon_1 run tag @e[distance=0..,type=minecraft:marker,tag=cine_neuf] remove cine_neuf
execute in interregne:donjon_1 run gamemode spectator @s
execute in interregne:donjon_1 run spectate @e[distance=0..,type=minecraft:armor_stand,tag=cine_cam,limit=1]
