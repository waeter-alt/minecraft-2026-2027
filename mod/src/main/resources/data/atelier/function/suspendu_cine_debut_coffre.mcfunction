# [claude-build] Lance la cinematique « coffre » : la camera, puis les joueurs de la salle (en spectateur, tournes vers la camera).
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 10
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 1
execute in interregne:donjon_1 run scoreboard players set #nb cine_d1 0
execute in interregne:donjon_1 run summon minecraft:armor_stand 12.500 35.000 -28.500 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[104.036f,19.992f]}
execute in interregne:donjon_1 run execute positioned 1 30 -30 as @a[distance=..45,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur
