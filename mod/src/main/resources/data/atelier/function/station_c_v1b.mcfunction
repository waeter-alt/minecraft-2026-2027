# [claude-build] La valve B de l'etage 1 est tournee : elle retombe dans 5 s ; si l'autre est tournee avant, la trappe 1 s'ouvre.
execute in interregne:donjon_2 run scoreboard players set #c1b station 1
execute in interregne:donjon_2 run scoreboard players set #c1t station 100
execute in interregne:donjon_2 run execute positioned 15 -14 -204 run playsound minecraft:block.chain.break master @a[distance=..60] ~ ~ ~ 2 0.8
execute in interregne:donjon_2 run execute if score #c1a station matches 1 run function atelier:station_c_trappe_1
