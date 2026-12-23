# [claude-build] Lance la cinematique « rodeur » (sa presentation) : la camera, puis les joueurs de la salle (en spectateur).
execute in interregne:donjon_1 run scoreboard players set #id cine_d1 45
execute in interregne:donjon_1 run scoreboard players set #t cine_d1 1
execute in interregne:donjon_1 run scoreboard players set #nb cine_d1 0
execute in interregne:donjon_1 run summon minecraft:armor_stand -25.000 -24.900 -37.294 {Invisible:1b,Marker:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Tags:["cine_cam"],Rotation:[30.000f,-3.180f]}
execute in interregne:donjon_1 run execute positioned -30 -26 -30 as @a[distance=..40,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur
