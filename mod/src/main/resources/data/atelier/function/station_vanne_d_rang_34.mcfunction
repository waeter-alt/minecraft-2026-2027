# [claude-build] La vanne D se leve : sa rangee 34 disparait (de bas en haut).
execute in interregne:donjon_2 run setblock 17 -28 -168 minecraft:water
execute in interregne:donjon_2 run setblock 18 -28 -168 minecraft:water
execute in interregne:donjon_2 run setblock 19 -28 -167 minecraft:water
execute in interregne:donjon_2 run setblock 20 -28 -167 minecraft:water
execute in interregne:donjon_2 run setblock 20 -28 -166 minecraft:water
execute in interregne:donjon_2 run setblock 21 -28 -166 minecraft:water
execute in interregne:donjon_2 run setblock 21 -28 -165 minecraft:water
execute in interregne:donjon_2 run setblock 19 -28 -168 minecraft:water
execute in interregne:donjon_2 run execute positioned 20 -28 -166 run particle minecraft:bubble_column_up ~0.5 ~ ~0.5 1.2 0.3 1.2 0.2 40 force
execute in interregne:donjon_2 run execute positioned 20 -28 -166 run playsound minecraft:block.piston.contract master @a[distance=..120] ~ ~ ~ 2 0.74
