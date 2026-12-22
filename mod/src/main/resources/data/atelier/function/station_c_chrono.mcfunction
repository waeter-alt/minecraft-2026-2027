# [claude-build] Chaque tick tant qu'une valve de l'etage 1 attend l'autre : le chrono en haut de l'ecran, sans mots (la barre se vide, un tic par seconde), pour qui est a cet etage.
execute in interregne:donjon_2 run execute store result bossbar atelier:station_chrono value run scoreboard players get #c1t station
execute in interregne:donjon_2 run execute positioned -18 -14 -222 run bossbar set atelier:station_chrono players @a[dx=36,dy=13,dz=36]
execute in interregne:donjon_2 run bossbar set atelier:station_chrono visible true
execute in interregne:donjon_2 run execute if score #c1t station matches 80 positioned -18 -14 -222 as @a[dx=36,dy=13,dz=36] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 1 1.2
execute in interregne:donjon_2 run execute if score #c1t station matches 60 positioned -18 -14 -222 as @a[dx=36,dy=13,dz=36] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 1 1.4
execute in interregne:donjon_2 run execute if score #c1t station matches 40 positioned -18 -14 -222 as @a[dx=36,dy=13,dz=36] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 1 1.6
execute in interregne:donjon_2 run execute if score #c1t station matches 20 positioned -18 -14 -222 as @a[dx=36,dy=13,dz=36] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 1 1.8
