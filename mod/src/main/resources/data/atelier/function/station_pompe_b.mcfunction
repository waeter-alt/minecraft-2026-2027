# [claude-build] Le volant B est tourne : la pompe B repart ; l'echelle de sortie vers les chaudieres s'ouvre.
execute in interregne:donjon_2 run scoreboard players set #pB station 1
execute in interregne:donjon_2 run setblock 70 -11 -166 minecraft:air
execute in interregne:donjon_2 run setblock 108 -4 -145 donjon:armoire_elec[facing=west,allumee=true]
execute in interregne:donjon_2 run setblock 108 -4 -137 donjon:armoire_elec[facing=west,allumee=true]
execute in interregne:donjon_2 run setblock 108 -4 -147 donjon:armoire_elec[facing=west,allumee=true]
execute in interregne:donjon_2 run setblock 108 -4 -135 donjon:armoire_elec[facing=west,allumee=true]
execute in interregne:donjon_2 run execute positioned 107 2 -141 run particle minecraft:large_smoke ~ ~2 ~ 0.5 2 0.5 0.05 60
execute in interregne:donjon_2 run execute positioned 107 2 -141 run playsound minecraft:block.beacon.power_select master @a[distance=..80] ~ ~ ~ 2 0.6
execute in interregne:donjon_2 run setblock 104 7 -147 create:creative_motor[facing=south]
execute in interregne:donjon_2 run setblock 104 2 -143 donjon:pompe_station[facing=west,en_marche=true,waterlogged=false]
execute in interregne:donjon_2 run function atelier:station_pompe_faite
