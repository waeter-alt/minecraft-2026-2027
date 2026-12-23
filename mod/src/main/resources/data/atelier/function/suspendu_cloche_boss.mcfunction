# [claude-build] Sa salle est resolue : la cloche de racine apparait (petite salle derriere la sortie du boss).
execute in interregne:donjon_1 run scoreboard players set #cloche_boss suspendu 1
execute in interregne:donjon_1 run setblock 239 4 -28 donjon:cloche_racine[face=floor,facing=west,powered=false]
execute in interregne:donjon_1 run execute positioned 239 4 -28 run particle minecraft:happy_villager ~0.5 ~0.5 ~0.5 0.3 0.3 0.3 0.1 15
