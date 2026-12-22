# [claude-build] Lance la cinematique « verte » (les 3 vagues sont vaincues) : la camera, puis les joueurs de la salle (en spectateur).
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 43
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 1
execute in interregne:donjon_1 run scoreboard players set #nb cine_d1 0
execute in interregne:donjon_1 run summon minecraft:armor_stand -22.500 37.500 -4.500 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[41.186f,33.365f]}
execute in interregne:donjon_1 run execute positioned -30 30 3 as @a[distance=..26,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur
