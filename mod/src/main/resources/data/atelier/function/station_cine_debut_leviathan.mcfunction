# [claude-build] Lance la cinematique « leviathan » : la camera, puis les joueurs proches (en spectateur, par les yeux de la camera).
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 18
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 1
execute in interregne:donjon_2 run scoreboard players set #nb cine_d2 0
execute in interregne:donjon_2 run summon minecraft:item_display -1.070 -45.000 -138.711 {Silent:1b,Invulnerable:1b,teleport_duration:3,Tags:["cine_cam"],Rotation:[-140.000f,12.529f]}
execute in interregne:donjon_2 run execute positioned 10 -50 -153 as @a[distance=..60,gamemode=!spectator,tag=!donjon_trouvaille] at @s run function atelier:station_cine_joueur
