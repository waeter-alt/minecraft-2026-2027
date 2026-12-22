# [claude-build] Lance la cinematique « boss » : la camera, puis les joueurs de la salle (en spectateur, tournes vers la camera).
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 40
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 1
execute in interregne:donjon_1 run scoreboard players set #nb cine_d1 0
execute in interregne:donjon_1 run summon minecraft:armor_stand -14.500 4.500 -1.500 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[14.036f,28.622f]}
execute in interregne:donjon_1 run execute positioned -19 -5 14 as @a[distance=..70,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur
