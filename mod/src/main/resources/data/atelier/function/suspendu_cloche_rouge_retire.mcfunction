# [claude-build] Sa salle n'est plus resolue (remise a zero) : la cloche de racine disparait (ile de la cle rouge, a cote de son coffre).
execute in interregne:donjon_1 run scoreboard players set #cloche_rouge suspendu 0
execute in interregne:donjon_1 run execute if block 153 -17 98 donjon:cloche_racine run setblock 153 -17 98 minecraft:air
