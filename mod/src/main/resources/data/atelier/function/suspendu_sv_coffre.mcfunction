# [claude-build] Le coffre de la cle jaune apparait au centre de la salle verte (pendant la cinematique, ou tout de suite) ; on repart d'une case vide.
execute in interregne:donjon_1 run setblock -30 30 3 minecraft:air
execute in interregne:donjon_1 run setblock -30 30 3 donjon:coffre_racines[facing=north]{Items:[{Slot:13b,id:"donjon:cle_jaune",count:1,components:{"minecraft:lore":['"Ouvre la porte jaune"']}}]}
execute in interregne:donjon_1 run execute positioned -30 30 3 run particle minecraft:happy_villager ~0.5 ~0.5 ~0.5 0.4 0.4 0.4 0.1 30
execute in interregne:donjon_1 run execute positioned -30 30 3 run playsound minecraft:entity.player.levelup master @a[distance=..40] ~ ~ ~ 1 1
