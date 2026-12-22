# [claude-build] Sa salle n'est plus resolue (remise a zero) : la cloche de racine disparait (petite salle derriere la sortie du boss).
execute in interregne:donjon_1 run scoreboard players set #cloche_boss suspendu 0
execute in interregne:donjon_1 run execute if block 239 4 -28 donjon:cloche_racine run setblock 239 4 -28 minecraft:air
