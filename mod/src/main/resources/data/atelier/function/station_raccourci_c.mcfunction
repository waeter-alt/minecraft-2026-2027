# [claude-build] La pompe C tourne et la Cuve est descendue : le raccourci C s'ouvre, de la salle de la pompe a la Grande Cuve.
execute in interregne:donjon_2 run scoreboard players set #rcc station 1
execute in interregne:donjon_2 run setblock -9 24 -232 minecraft:air
execute in interregne:donjon_2 run setblock -9 24 -231 minecraft:air
execute in interregne:donjon_2 run setblock -9 24 -230 minecraft:air
execute in interregne:donjon_2 run setblock -9 25 -232 minecraft:air
execute in interregne:donjon_2 run setblock -9 25 -231 minecraft:air
execute in interregne:donjon_2 run setblock -9 25 -230 minecraft:air
execute in interregne:donjon_2 run setblock -9 26 -232 minecraft:air
execute in interregne:donjon_2 run setblock -9 26 -231 minecraft:air
execute in interregne:donjon_2 run setblock -9 26 -230 minecraft:air
execute in interregne:donjon_2 run setblock -23 24 -171 minecraft:air
execute in interregne:donjon_2 run setblock -23 25 -171 minecraft:air
execute in interregne:donjon_2 run setblock -23 26 -171 minecraft:air
execute in interregne:donjon_2 run setblock -22 24 -172 minecraft:air
execute in interregne:donjon_2 run setblock -22 25 -172 minecraft:air
execute in interregne:donjon_2 run setblock -22 26 -172 minecraft:air
execute in interregne:donjon_2 run setblock -21 24 -172 minecraft:air
execute in interregne:donjon_2 run setblock -21 25 -172 minecraft:air
execute in interregne:donjon_2 run setblock -21 26 -172 minecraft:air
execute in interregne:donjon_2 run setblock -23 24 -172 minecraft:air
execute in interregne:donjon_2 run setblock -23 25 -172 minecraft:air
execute in interregne:donjon_2 run setblock -23 26 -172 minecraft:air
execute in interregne:donjon_2 run execute positioned -9 25 -231 run particle minecraft:end_rod ~0.5 ~0.5 ~0.5 0.8 0.8 0.8 0.03 40 force
execute in interregne:donjon_2 run execute positioned -9 25 -231 run playsound minecraft:block.piston.extend master @a[distance=..70] ~ ~ ~ 2 0.6
execute in interregne:donjon_2 run execute positioned -21 24 -172 run particle minecraft:end_rod ~0.5 ~0.5 ~0.5 0.8 0.8 0.8 0.03 40 force
execute in interregne:donjon_2 run execute positioned -21 24 -172 run playsound minecraft:block.piston.extend master @a[distance=..70] ~ ~ ~ 2 0.6
