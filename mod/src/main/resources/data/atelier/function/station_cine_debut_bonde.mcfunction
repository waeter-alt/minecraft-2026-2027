# [claude-build] Lance la cinematique « bonde » : la camera, puis les joueurs proches (en spectateur, par les yeux de la camera).
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 11
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 1
execute in interregne:donjon_2 run scoreboard players set #nb cine_d2 0
execute in interregne:donjon_2 run summon minecraft:item_display 12.856 12.000 -158.321 {Silent:1b,Invulnerable:1b,teleport_duration:3,Tags:["cine_cam"],Rotation:[40.000f,65.308f]}
execute in interregne:donjon_2 run execute positioned 0 22 -143 as @a[distance=..400,gamemode=!spectator,tag=!donjon_trouvaille] at @s run function atelier:station_cine_joueur
