# [claude-build] Levier 3 : l'ancrage 2 sur 2 apparait (avec son pilier s'il est au dessus du vide).
execute in interregne:donjon_1 run fill 119 -14 41 119 -6 41 minecraft:chain[axis=y]
execute in interregne:donjon_1 run setblock 119 -15 41 donjon:ancrage
execute in interregne:donjon_1 run execute positioned 119 -15 41 run particle minecraft:end_rod ~ ~ ~ 0.3 0.6 0.3 0.05 30
execute in interregne:donjon_1 run execute positioned 119 -15 41 run playsound minecraft:block.chain.place master @a[distance=..60] ~ ~ ~ 2 0.8
