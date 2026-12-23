# [claude-build] Le coffre du grappin apparait sur l'estrade (au milieu de la cinematique, ou tout de suite) ; on repart d'une case vide, setblock viderait un coffre deja la.
execute in interregne:donjon_1 run setblock -19 -5 14 minecraft:air
execute in interregne:donjon_1 run setblock -19 -5 14 donjon:coffre_racines[facing=north]{NeoForgeData:{par_joueur:"suspendu"},Items:[{Slot:13b,id:"donjon:grappin",count:1}]}
execute in interregne:donjon_1 run execute positioned -19 -5 14 run particle minecraft:happy_villager ~ ~0.5 ~ 0.4 0.4 0.4 0.1 30
execute in interregne:donjon_1 run execute positioned -19 -5 14 run particle minecraft:end_rod ~ ~1 ~ 0.3 0.6 0.3 0.05 25
execute in interregne:donjon_1 run execute positioned -19 -5 14 run playsound minecraft:block.chest.open master @a[distance=..60] ~ ~ ~ 2 1
