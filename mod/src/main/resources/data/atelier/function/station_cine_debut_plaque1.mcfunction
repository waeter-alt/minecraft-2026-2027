# [claude-build] Lance la cinematique « plaque1 » : la camera, puis les joueurs proches (en spectateur, par les yeux de la camera).
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 21
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 1
execute in interregne:donjon_2 run scoreboard players set #nb cine_d2 0
execute in interregne:donjon_2 run summon minecraft:item_display 88.500 -15.000 -143.500 {Silent:1b,Invulnerable:1b,teleport_duration:3,Tags:["cine_cam"],Rotation:[-161.565f,19.583f]}
execute in interregne:donjon_2 run execute positioned 80 -22 -143 as @a[distance=..70,gamemode=!spectator,tag=!donjon_trouvaille] at @s run function atelier:station_cine_joueur
