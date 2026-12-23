# [claude-build] La trappe 1 (la vanne dans le trou de la grille) s'ouvre : on peut monter a l'etage suivant.
execute in interregne:donjon_2 run scoreboard players set #g1 station 1
execute in interregne:donjon_2 run bossbar set atelier:station_chrono visible false
execute in interregne:donjon_2 run setblock -12 0 -206 minecraft:water
execute in interregne:donjon_2 run setblock -12 0 -205 minecraft:water
execute in interregne:donjon_2 run setblock -12 0 -204 minecraft:water
execute in interregne:donjon_2 run setblock -12 0 -203 minecraft:water
execute in interregne:donjon_2 run setblock -12 0 -202 minecraft:water
execute in interregne:donjon_2 run setblock -11 0 -206 minecraft:water
execute in interregne:donjon_2 run setblock -11 0 -205 minecraft:water
execute in interregne:donjon_2 run setblock -11 0 -204 minecraft:water
execute in interregne:donjon_2 run setblock -11 0 -203 minecraft:water
execute in interregne:donjon_2 run setblock -11 0 -202 minecraft:water
execute in interregne:donjon_2 run setblock -10 0 -206 minecraft:water
execute in interregne:donjon_2 run setblock -10 0 -205 minecraft:water
execute in interregne:donjon_2 run setblock -10 0 -204 minecraft:water
execute in interregne:donjon_2 run setblock -10 0 -203 minecraft:water
execute in interregne:donjon_2 run setblock -10 0 -202 minecraft:water
execute in interregne:donjon_2 run setblock -9 0 -206 minecraft:water
execute in interregne:donjon_2 run setblock -9 0 -205 minecraft:water
execute in interregne:donjon_2 run setblock -9 0 -204 minecraft:water
execute in interregne:donjon_2 run setblock -9 0 -203 minecraft:water
execute in interregne:donjon_2 run setblock -9 0 -202 minecraft:water
execute in interregne:donjon_2 run setblock -8 0 -206 minecraft:water
execute in interregne:donjon_2 run setblock -8 0 -205 minecraft:water
execute in interregne:donjon_2 run setblock -8 0 -204 minecraft:water
execute in interregne:donjon_2 run setblock -8 0 -203 minecraft:water
execute in interregne:donjon_2 run setblock -8 0 -202 minecraft:water
execute in interregne:donjon_2 run execute positioned -10 0 -204 run playsound minecraft:block.piston.extend master @a[distance=..60] ~ ~ ~ 3 0.6
execute in interregne:donjon_2 run execute positioned -10 0 -204 run particle minecraft:bubble_column_up ~ ~-1 ~ 2 0.5 2 0.2 60 force
