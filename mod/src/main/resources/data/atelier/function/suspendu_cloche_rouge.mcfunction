# [claude-build] Sa salle est resolue : la cloche de racine apparait (ile de la cle rouge, a cote de son coffre).
execute in interregne:donjon_1 run scoreboard players set #cloche_rouge suspendu 1
execute in interregne:donjon_1 run setblock 153 -17 98 donjon:cloche_racine[face=floor,facing=north,powered=false]
execute in interregne:donjon_1 run execute positioned 153 -17 98 run particle minecraft:happy_villager ~0.5 ~0.5 ~0.5 0.3 0.3 0.3 0.1 15
