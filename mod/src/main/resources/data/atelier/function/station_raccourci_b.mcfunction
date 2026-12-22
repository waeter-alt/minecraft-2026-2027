# [claude-build] La pompe B tourne et la Cuve est descendue : le raccourci B s'ouvre, de la salle de la pompe a la Grande Cuve.
execute in interregne:donjon_2 run scoreboard players set #rcb station 1
execute in interregne:donjon_2 run setblock 68 -3 -154 minecraft:air
execute in interregne:donjon_2 run setblock 68 -3 -153 minecraft:air
execute in interregne:donjon_2 run setblock 68 -3 -152 minecraft:air
execute in interregne:donjon_2 run setblock 68 -2 -154 minecraft:air
execute in interregne:donjon_2 run setblock 68 -2 -153 minecraft:air
execute in interregne:donjon_2 run setblock 68 -2 -152 minecraft:air
execute in interregne:donjon_2 run setblock 68 -1 -154 minecraft:air
execute in interregne:donjon_2 run setblock 68 -1 -153 minecraft:air
execute in interregne:donjon_2 run setblock 68 -1 -152 minecraft:air
execute in interregne:donjon_2 run setblock 28 -3 -154 minecraft:air
execute in interregne:donjon_2 run setblock 28 -2 -154 minecraft:air
execute in interregne:donjon_2 run setblock 28 -1 -154 minecraft:air
execute in interregne:donjon_2 run setblock 28 -3 -153 minecraft:air
execute in interregne:donjon_2 run setblock 28 -2 -153 minecraft:air
execute in interregne:donjon_2 run setblock 28 -1 -153 minecraft:air
execute in interregne:donjon_2 run setblock 29 -3 -152 minecraft:air
execute in interregne:donjon_2 run setblock 29 -2 -152 minecraft:air
execute in interregne:donjon_2 run setblock 29 -1 -152 minecraft:air
execute in interregne:donjon_2 run setblock 29 -3 -153 minecraft:air
execute in interregne:donjon_2 run setblock 29 -2 -153 minecraft:air
execute in interregne:donjon_2 run setblock 29 -1 -153 minecraft:air
execute in interregne:donjon_2 run execute positioned 68 -2 -153 run particle minecraft:end_rod ~0.5 ~0.5 ~0.5 0.8 0.8 0.8 0.03 40 force
execute in interregne:donjon_2 run execute positioned 68 -2 -153 run playsound minecraft:block.piston.extend master @a[distance=..70] ~ ~ ~ 2 0.6
execute in interregne:donjon_2 run execute positioned 29 -3 -152 run particle minecraft:end_rod ~0.5 ~0.5 ~0.5 0.8 0.8 0.8 0.03 40 force
execute in interregne:donjon_2 run execute positioned 29 -3 -152 run playsound minecraft:block.piston.extend master @a[distance=..70] ~ ~ ~ 2 0.6
