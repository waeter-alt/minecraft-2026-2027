# [claude-build] La pompe A tourne et la Cuve est descendue : le raccourci A s'ouvre, de la salle de la pompe a la Grande Cuve.
execute in interregne:donjon_2 run scoreboard players set #rca station 1
execute in interregne:donjon_2 run setblock -110 -1 -203 minecraft:water
execute in interregne:donjon_2 run setblock -110 0 -203 minecraft:water
execute in interregne:donjon_2 run setblock -110 1 -203 minecraft:water
execute in interregne:donjon_2 run setblock -109 -1 -203 minecraft:water
execute in interregne:donjon_2 run setblock -109 0 -203 minecraft:water
execute in interregne:donjon_2 run setblock -109 1 -203 minecraft:water
execute in interregne:donjon_2 run setblock -108 -1 -203 minecraft:water
execute in interregne:donjon_2 run setblock -108 0 -203 minecraft:water
execute in interregne:donjon_2 run setblock -108 1 -203 minecraft:water
execute in interregne:donjon_2 run setblock -27 -23 -158 minecraft:water
execute in interregne:donjon_2 run setblock -27 -22 -158 minecraft:water
execute in interregne:donjon_2 run setblock -27 -21 -158 minecraft:water
execute in interregne:donjon_2 run setblock -28 -23 -157 minecraft:water
execute in interregne:donjon_2 run setblock -28 -22 -157 minecraft:water
execute in interregne:donjon_2 run setblock -28 -21 -157 minecraft:water
execute in interregne:donjon_2 run setblock -28 -23 -156 minecraft:water
execute in interregne:donjon_2 run setblock -28 -22 -156 minecraft:water
execute in interregne:donjon_2 run setblock -28 -21 -156 minecraft:water
execute in interregne:donjon_2 run setblock -28 -23 -158 minecraft:water
execute in interregne:donjon_2 run setblock -28 -22 -158 minecraft:water
execute in interregne:donjon_2 run setblock -28 -21 -158 minecraft:water
execute in interregne:donjon_2 run execute positioned -109 0 -203 run particle minecraft:end_rod ~0.5 ~0.5 ~0.5 0.8 0.8 0.8 0.03 40 force
execute in interregne:donjon_2 run execute positioned -109 0 -203 run playsound minecraft:block.piston.extend master @a[distance=..70] ~ ~ ~ 2 0.6
execute in interregne:donjon_2 run execute positioned -28 -23 -156 run particle minecraft:end_rod ~0.5 ~0.5 ~0.5 0.8 0.8 0.8 0.03 40 force
execute in interregne:donjon_2 run execute positioned -28 -23 -156 run playsound minecraft:block.piston.extend master @a[distance=..70] ~ ~ ~ 2 0.6
