# [claude-build] Lance la cinematique « sortie » : la camera, puis les joueurs proches (en spectateur, par les yeux de la camera).
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 32
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 1
execute in interregne:donjon_2 run scoreboard players set #nb cine_d2 0
execute in interregne:donjon_2 run summon minecraft:item_display 3.500 -55.000 -117.500 {Silent:1b,Invulnerable:1b,teleport_duration:3,Tags:["cine_cam"],Rotation:[8.531f,11.188f]}
execute in interregne:donjon_2 run execute positioned 10 -50 -153 as @a[distance=..120,gamemode=!spectator,tag=!donjon_trouvaille] at @s run function atelier:station_cine_joueur
