# [claude-build] Levier 5 : l'ancrage 4 sur 4 apparait (avec son pilier s'il est au dessus du vide).
execute in interregne:donjon_1 run fill 141 -14 86 141 -6 86 minecraft:chain[axis=y]
execute in interregne:donjon_1 run setblock 141 -15 86 donjon:ancrage
execute in interregne:donjon_1 run execute positioned 141 -15 86 run particle minecraft:end_rod ~ ~ ~ 0.3 0.6 0.3 0.05 30
execute in interregne:donjon_1 run execute positioned 141 -15 86 run playsound minecraft:block.chain.place master @a[distance=..60] ~ ~ ~ 2 0.8
