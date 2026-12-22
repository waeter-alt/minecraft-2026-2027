# [claude-build] Sa salle n'est plus resolue (remise a zero) : la cloche de racine disparait (salle de l'enigme musicale, a cote du coffre de la cle jaune).
execute in interregne:donjon_1 run scoreboard players set #cloche_jaune suspendu 0
execute in interregne:donjon_1 run execute if block 12 13 -38 donjon:cloche_racine run setblock 12 13 -38 minecraft:air
