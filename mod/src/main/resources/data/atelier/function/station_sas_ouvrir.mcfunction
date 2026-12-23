# [claude-build] La porte du Sas monte dans son linteau : le chemin de la Grande Cuve est ouvert.
execute in interregne:donjon_2 run data modify entity @e[distance=0..,type=donjon:porte_station,tag=station_porte_sas,limit=1] Ouverte set value 1b
execute in interregne:donjon_2 run playsound minecraft:block.piston.contract master @a[distance=0..] 0 25 -81 3 0.5
execute in interregne:donjon_2 run playsound minecraft:block.iron_door.open master @a[distance=0..] 0 25 -81 3 0.6
execute in interregne:donjon_2 run schedule function atelier:station_sas_barriere 40t
