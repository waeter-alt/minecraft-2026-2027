# [claude-build] La lampe du bloc musical 5 s'allume, avec sa note.
execute in interregne:donjon_1 run setblock 3 16 -29 minecraft:sea_lantern
execute in interregne:donjon_1 run execute positioned 3 14 -29 run playsound minecraft:block.note_block.xylophone master @a[distance=..30] ~ ~ ~ 2 1.2599
