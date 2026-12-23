# [claude-build] 5 secondes sans que l'autre valve soit tournee : la premiere retombe.
execute in interregne:donjon_2 run scoreboard players set #c1a station 0
execute in interregne:donjon_2 run scoreboard players set #c1b station 0
execute in interregne:donjon_2 run bossbar set atelier:station_chrono visible false
execute in interregne:donjon_2 run setblock -15 -14 -204 donjon:valve_station[couleur=rouge,tournee=false,waterlogged=true]
execute in interregne:donjon_2 run setblock 15 -14 -204 donjon:valve_station[couleur=bleu,tournee=false,waterlogged=true]
execute in interregne:donjon_2 run execute positioned -15 -14 -204 run playsound minecraft:block.piston.contract master @a[distance=..60] ~ ~ ~ 2 0.6
execute in interregne:donjon_2 run execute positioned 15 -14 -204 run playsound minecraft:block.piston.contract master @a[distance=..60] ~ ~ ~ 2 0.6
