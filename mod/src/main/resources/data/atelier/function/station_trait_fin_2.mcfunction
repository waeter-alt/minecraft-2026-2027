# [claude-build] Le trait de la valve 2 touche son voyant : il s'allume ; le troisieme ouvre la porte du Vestiaire.
execute in interregne:donjon_2 run tag @s add arrive
execute in interregne:donjon_2 run scoreboard players add #temoins station 1
execute in interregne:donjon_2 run setblock -61 29 -54 minecraft:waxed_copper_bulb[lit=true,powered=false]
execute in interregne:donjon_2 run execute positioned -60.5 29.5 -53.5 run playsound minecraft:block.copper_bulb.turn_on master @a[distance=..80] ~ ~ ~ 2 0.8
execute in interregne:donjon_2 run execute positioned -60.5 29.5 -53.5 run playsound minecraft:block.note_block.chime master @a[distance=..60] ~ ~ ~ 2 1.20
execute in interregne:donjon_2 run execute positioned -60.5 29.5 -53.5 run particle minecraft:end_rod ~ ~ ~ 0.3 0.3 0.3 0.1 25 force
execute in interregne:donjon_2 run function atelier:station_scene_volant_2
execute in interregne:donjon_2 run execute if score #temoins station matches 3 run function atelier:station_vestiaire_ouvrir
execute in interregne:donjon_2 run kill @s
