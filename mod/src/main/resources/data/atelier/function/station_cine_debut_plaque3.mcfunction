# [claude-build] Lance la cinematique « plaque3 » : la camera, puis les joueurs proches (en spectateur, par les yeux de la camera).
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 23
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 1
execute in interregne:donjon_2 run scoreboard players set #nb cine_d2 0
execute in interregne:donjon_2 run summon minecraft:item_display 79.000 -19.000 -148.000 {Silent:1b,Invulnerable:1b,teleport_duration:3,Tags:["cine_cam"],Rotation:[-62.354f,-35.644f]}
execute in interregne:donjon_2 run execute positioned 102 -22 -128 as @a[distance=..70,gamemode=!spectator,tag=!donjon_trouvaille] at @s run function atelier:station_cine_joueur
