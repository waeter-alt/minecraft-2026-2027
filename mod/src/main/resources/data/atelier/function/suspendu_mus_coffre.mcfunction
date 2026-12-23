# [claude-build] Le coffre de la cle verte apparait au fond de la salle (pendant la cinematique, ou tout de suite) ; on repart d'une case vide, setblock viderait un coffre deja la.
execute in interregne:donjon_1 run setblock 12 13 -36 minecraft:air
execute in interregne:donjon_1 run setblock 12 13 -36 donjon:coffre_racines[facing=south]{Items:[{Slot:13b,id:"minecraft:tripwire_hook",count:1,components:{"minecraft:custom_name":'"Clé jaune"',"minecraft:lore":['"Ouvre la porte verte"']}}]}
execute in interregne:donjon_1 run execute positioned 12 13 -36 run particle minecraft:happy_villager ~ ~0.5 ~ 0.4 0.4 0.4 0.1 30
execute in interregne:donjon_1 run execute positioned 12 13 -36 run playsound minecraft:block.chest.open master @a[distance=..40] ~ ~ ~ 2 1
