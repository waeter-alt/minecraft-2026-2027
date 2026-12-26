# [claude-build] Lance la cinematique « bouche_c » : la camera, puis les joueurs proches (en spectateur, par les yeux de la camera).
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 14
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 1
execute in interregne:donjon_2 run scoreboard players set #nb cine_d2 0
execute in interregne:donjon_2 run summon minecraft:item_display 0.000 -8.500 -152.000 {Silent:1b,Invulnerable:1b,teleport_duration:3,Tags:["cine_cam"],Rotation:[-180.000f,5.711f]}
execute in interregne:donjon_2 run execute positioned 0 -2 -143 as @a[distance=..50,gamemode=!spectator,tag=!donjon_trouvaille] at @s run function atelier:station_cine_joueur
