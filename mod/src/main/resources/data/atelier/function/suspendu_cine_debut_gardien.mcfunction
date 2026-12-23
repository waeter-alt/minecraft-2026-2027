# [claude-build] Lance la cinematique « gardien » : la camera, puis les joueurs de la caverne (en spectateur).
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 44
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 1
execute in interregne:donjon_1 run scoreboard players set #nb cine_d1 0
execute in interregne:donjon_1 run summon minecraft:armor_stand 198.352 -46.000 -39.140 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[-20.000f,-0.000f]}
execute in interregne:donjon_1 run execute positioned 205 -40 -20 as @a[distance=..70,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur
