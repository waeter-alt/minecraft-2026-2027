# [claude-build] Le Leviathan est vaincu : six coffres apparaissent au fond, l'Exutoire s'ouvre, un courant ascendant ramene a la surface.
execute in interregne:donjon_2 run scoreboard players set #boss station 2
execute in interregne:donjon_2 run kill @e[distance=0..,tag=station_cristal]
execute in interregne:donjon_2 run setblock 0 -61 -149 donjon:coffre_station[facing=south,waterlogged=true]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned 0 -61 -149 run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force
execute in interregne:donjon_2 run setblock 5 -61 -146 donjon:coffre_station[facing=west,waterlogged=true]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned 5 -61 -146 run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force
execute in interregne:donjon_2 run setblock 5 -61 -140 donjon:coffre_station[facing=west,waterlogged=true]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned 5 -61 -140 run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force
execute in interregne:donjon_2 run setblock 0 -61 -137 donjon:coffre_station[facing=north,waterlogged=true]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned 0 -61 -137 run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force
execute in interregne:donjon_2 run setblock -5 -61 -140 donjon:coffre_station[facing=east,waterlogged=true]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned -5 -61 -140 run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force
execute in interregne:donjon_2 run setblock -5 -61 -146 donjon:coffre_station[facing=east,waterlogged=true]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned -5 -61 -146 run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force
execute in interregne:donjon_2 run execute positioned 0 -61 -137 run playsound minecraft:block.beacon.activate master @a[distance=..60] ~ ~ ~ 2 1.3
execute in interregne:donjon_2 run schedule function atelier:station_sortie_scene 60t
