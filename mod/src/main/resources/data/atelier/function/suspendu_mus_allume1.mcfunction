# [claude-build] La lampe du bloc musical 1 s'allume, avec sa note.
execute in interregne:donjon_1 run setblock 3 16 -37 minecraft:sea_lantern
execute in interregne:donjon_1 run execute positioned 3 14 -37 run playsound minecraft:block.note_block.bell master @a[distance=..30] ~ ~ ~ 2 0.7071
