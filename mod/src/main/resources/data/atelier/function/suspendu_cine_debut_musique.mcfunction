# [claude-build] Lance la cinematique « musique » (l'enigme est resolue) : la camera, puis les joueurs de la salle (en spectateur).
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 42
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 1
execute in interregne:donjon_1 run scoreboard players set #nb cine_d1 0
execute in interregne:donjon_1 run summon minecraft:armor_stand 22.500 17.500 -28.500 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[124.992f,18.144f]}
execute in interregne:donjon_1 run execute positioned 15 13 -35 as @a[distance=..30,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur
