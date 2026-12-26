# [claude-build] Lance la cinematique « scaph » : la camera, puis les joueurs proches (en spectateur, par les yeux de la camera).
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 29
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 1
execute in interregne:donjon_2 run scoreboard players set #nb cine_d2 0
execute in interregne:donjon_2 run summon minecraft:item_display -15.500 4.000 -197.500 {Silent:1b,Invulnerable:1b,teleport_duration:3,Tags:["cine_cam"],Rotation:[-135.000f,-51.058f]}
execute in interregne:donjon_2 run execute positioned 0 7 -204 as @a[distance=..60,gamemode=!spectator,tag=!donjon_trouvaille] at @s run function atelier:station_cine_joueur
