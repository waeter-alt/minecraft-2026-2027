# [claude-build] La lampe du bloc musical 4 s'allume, avec sa note.
execute in interregne:donjon_1 run setblock 3 16 -31 minecraft:sea_lantern
execute in interregne:donjon_1 run execute positioned 3 14 -31 run playsound minecraft:block.note_block.iron_xylophone master @a[distance=..30] ~ ~ ~ 2 1.0595
