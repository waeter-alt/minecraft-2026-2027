# [claude-build] Les trois voyants sont allumes : la porte du Vestiaire s'ouvre.
execute in interregne:donjon_2 run data modify entity @e[distance=0..,type=donjon:porte_station,tag=station_porte_vestiaire,limit=1] Ouverte set value 1b
execute in interregne:donjon_2 run execute positioned -61.5 24 -53.5 run playsound minecraft:block.piston.extend master @a[distance=..60] ~ ~ ~ 3 0.5
execute in interregne:donjon_2 run execute positioned -61.5 24 -53.5 run playsound minecraft:block.iron_door.open master @a[distance=..60] ~ ~ ~ 2 0.5
execute in interregne:donjon_2 run schedule function atelier:station_vestiaire_barriere 40t
execute in interregne:donjon_2 run function atelier:station_scene_cape
