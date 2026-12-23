# [claude-build] Le volant A est tourne : la pompe A repart.
execute in interregne:donjon_2 run scoreboard players set #pA station 1
execute in interregne:donjon_2 run execute positioned -110 2 -215 run particle minecraft:bubble_column_up ~ ~2 ~ 1 3 1 0.2 200
execute in interregne:donjon_2 run execute positioned -110 2 -215 run playsound minecraft:block.beacon.power_select master @a[distance=..80] ~ ~ ~ 2 0.6
execute in interregne:donjon_2 run setblock -110 -1 -215 create:creative_motor[facing=up]
execute in interregne:donjon_2 run setblock -104 -1 -219 donjon:pompe_station[facing=west,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run setblock -89 -1 -206 donjon:pompe_station[facing=north,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run setblock -75 -1 -225 donjon:pompe_station[facing=south,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run setblock -61 -1 -206 donjon:pompe_station[facing=north,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run function atelier:station_pompe_faite
