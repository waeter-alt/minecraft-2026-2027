# [claude-build] La lampe du bloc musical 2 s'allume, avec sa note.
execute in interregne:donjon_1 run setblock 3 16 -35 minecraft:sea_lantern
execute in interregne:donjon_1 run execute positioned 3 14 -35 run playsound minecraft:block.note_block.chime master @a[distance=..30] ~ ~ ~ 2 0.8409
