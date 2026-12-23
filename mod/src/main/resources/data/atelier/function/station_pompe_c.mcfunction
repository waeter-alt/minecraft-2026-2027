# [claude-build] Le volant C est tourne : la pompe C repart ; ses armoires electriques s'allument.
execute in interregne:donjon_2 run scoreboard players set #pC station 1
execute in interregne:donjon_2 run setblock 8 24 -235 donjon:armoire_elec[facing=west,allumee=true]
execute in interregne:donjon_2 run setblock 8 24 -231 donjon:armoire_elec[facing=west,allumee=true]
execute in interregne:donjon_2 run setblock 8 24 -226 donjon:armoire_elec[facing=west,allumee=true]
execute in interregne:donjon_2 run execute positioned -6 24 -233 run particle minecraft:bubble_column_up ~ ~2 ~ 1 2 1 0.2 100
execute in interregne:donjon_2 run execute positioned -6 24 -233 run playsound minecraft:block.beacon.power_select master @a[distance=..80] ~ ~ ~ 2 0.6
execute in interregne:donjon_2 run setblock -8 31 -234 create:creative_motor[facing=east]
execute in interregne:donjon_2 run setblock 4 24 -231 donjon:pompe_station[facing=west,en_marche=true,waterlogged=false]
execute in interregne:donjon_2 run function atelier:station_pompe_faite
