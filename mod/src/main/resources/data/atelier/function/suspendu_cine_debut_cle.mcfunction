# [claude-build] Lance la cinematique « cle » : la camera, puis les joueurs de la salle (en spectateur, tournes vers la camera).
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 60
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 1
execute in interregne:donjon_1 run scoreboard players set #nb cine_d1 0
execute in interregne:donjon_1 run summon minecraft:armor_stand 58.536 -9.000 108.000 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[-164.578f,62.585f]}
execute in interregne:donjon_1 run execute positioned 27 -17 100 as @a[distance=..45,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur
