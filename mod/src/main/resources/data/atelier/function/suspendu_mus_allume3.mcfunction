# [claude-build] La lampe du bloc musical 3 s'allume, avec sa note.
execute in interregne:donjon_1 run setblock 3 16 -33 minecraft:sea_lantern
execute in interregne:donjon_1 run execute positioned 3 14 -33 run playsound minecraft:block.note_block.bit master @a[distance=..30] ~ ~ ~ 2 0.9439
