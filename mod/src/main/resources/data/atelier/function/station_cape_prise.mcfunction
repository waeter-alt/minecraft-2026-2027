# [claude-build] Un premier joueur a sa cape : un levier apparait dans le Vestiaire (au mur, pres de l'entree) : il ouvre la grande porte du Sas.
execute in interregne:donjon_2 run scoreboard players set #cape station 1
execute in interregne:donjon_2 run setblock -65 24 -51 donjon:levier_station[face=wall,facing=west,powered=false]
execute in interregne:donjon_2 run execute positioned -65 24 -51 run particle minecraft:end_rod ~0.5 ~1 ~0.5 0.3 0.6 0.3 0.05 40 force
execute in interregne:donjon_2 run execute positioned -65 24 -51 run playsound minecraft:block.beacon.activate master @a[distance=..80] ~ ~ ~ 2 1.4
execute in interregne:donjon_2 run scoreboard players set #sclev station 1
execute in interregne:donjon_2 run schedule function atelier:station_scene_levier_sas 20t
