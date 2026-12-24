# [claude-build] Lance la cinematique « levier_sas » : la camera, puis les joueurs proches (en spectateur, par les yeux de la camera).
execute in interregne:donjon_2 run scoreboard players set #id cine_d2 19
execute in interregne:donjon_2 run scoreboard players set #t cine_d2 1
execute in interregne:donjon_2 run scoreboard players set #nb cine_d2 0
execute in interregne:donjon_2 run summon minecraft:item_display -81.500 25.500 -48.500 {Silent:1b,Invulnerable:1b,teleport_duration:3,Tags:["cine_cam"],Rotation:[-96.710f,3.343f]}
execute in interregne:donjon_2 run execute positioned -80 23 -53 as @a[distance=..40,gamemode=!spectator,tag=!donjon_trouvaille] at @s run function atelier:station_cine_joueur
