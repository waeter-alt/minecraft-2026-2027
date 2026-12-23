# [claude-build] Le Scaphandrier est vaincu : trois coffres apparaissent dans sa salle ; deux secondes plus tard, la cinematique montre ce qui s'ouvre.
execute in interregne:donjon_2 run scoreboard players set #sm station 1
execute in interregne:donjon_2 run bossbar set atelier:station_scaph visible false
execute in interregne:donjon_2 run setblock 3 1 -206 donjon:coffre_station[facing=west,waterlogged=true]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned 3 1 -206 run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force
execute in interregne:donjon_2 run setblock 3 1 -204 donjon:coffre_station[facing=west,waterlogged=true]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned 3 1 -204 run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force
execute in interregne:donjon_2 run setblock 3 1 -202 donjon:coffre_station[facing=west,waterlogged=true]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned 3 1 -202 run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force
execute in interregne:donjon_2 run execute positioned 3 1 -204 run playsound minecraft:block.beacon.activate master @a[distance=..60] ~ ~ ~ 2 1.3
execute in interregne:donjon_2 run schedule function atelier:station_c_boss_scene 40t
