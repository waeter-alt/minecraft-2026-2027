# [claude-build] Lance la cinematique « levier4 » : la camera, puis les joueurs de la salle (en spectateur, tournes vers la camera).
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 64
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 1
execute in interregne:donjon_1 run scoreboard players set #nb cine_d1 0
execute in interregne:donjon_1 run summon minecraft:armor_stand 47.045 -12.000 68.550 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[3.691f,3.576f]}
execute in interregne:donjon_1 run execute positioned 47 -17 61 as @a[distance=..45,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur
