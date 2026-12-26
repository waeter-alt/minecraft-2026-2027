# [claude-build] Lance la cinematique « valves_c » : la camera, puis les joueurs proches (en spectateur, par les yeux de la camera).
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 33
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 1
execute in interregne:donjon_2 run scoreboard players set #nb cine_d2 0
execute in interregne:donjon_2 run summon minecraft:item_display 0.500 -10.500 -188.500 {Silent:1b,Invulnerable:1b,teleport_duration:3,Tags:["cine_cam"],Rotation:[146.310f,-31.390f]}
execute in interregne:donjon_2 run execute positioned 0 -11 -204 as @a[distance=..30,gamemode=!spectator,tag=!donjon_trouvaille] at @s run function atelier:station_cine_joueur
