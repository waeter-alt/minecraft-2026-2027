# [claude-build] Lance la cinematique « sortie » (le Gardien est vaincu) : la camera, puis les joueurs de la caverne (en spectateur).
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 41
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 1
execute in interregne:donjon_1 run scoreboard players set #nb cine_d1 0
execute in interregne:donjon_1 run summon minecraft:armor_stand 213.500 12.500 -25.500 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[-95.711f,19.201f]}
execute in interregne:donjon_1 run execute positioned 205 -58 -20 as @a[distance=..90,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur
