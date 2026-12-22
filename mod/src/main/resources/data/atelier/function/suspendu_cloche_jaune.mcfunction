# [claude-build] Sa salle est resolue : la cloche de racine apparait (salle de l'enigme musicale, a cote du coffre de la cle jaune).
execute in interregne:donjon_1 run scoreboard players set #cloche_jaune suspendu 1
execute in interregne:donjon_1 run setblock 12 13 -38 donjon:cloche_racine[face=floor,facing=north,powered=false]
execute in interregne:donjon_1 run execute positioned 12 13 -38 run particle minecraft:happy_villager ~0.5 ~0.5 ~0.5 0.3 0.3 0.3 0.1 15
