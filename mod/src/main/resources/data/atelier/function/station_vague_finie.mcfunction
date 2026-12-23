# [claude-build] Une vague videe : la suivante dans 5 s ; apres la troisieme, c'est fini.
execute in interregne:donjon_2 run scoreboard players add #vg station 1
execute in interregne:donjon_2 run scoreboard players set #vgn station 0
execute in interregne:donjon_2 run scoreboard players set #vgt station -100
execute in interregne:donjon_2 run playsound minecraft:block.bell.use master @a[distance=0..] 27 24 -188 3 0.6
execute in interregne:donjon_2 run execute if score #vg station matches 4.. run function atelier:station_vagues_fin
