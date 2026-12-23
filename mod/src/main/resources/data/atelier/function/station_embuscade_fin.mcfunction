# [claude-build] Les monstres du bassin sont tous vaincus : un coffre apparait au fond de la piscine, qui est vide (a remplir par Luca).
execute in interregne:donjon_2 run scoreboard players set #emb station 2
execute in interregne:donjon_2 run setblock -5 20 -60 donjon:coffre_station[facing=north,waterlogged=false]{NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute positioned -5 20 -60 run particle minecraft:end_rod ~0.5 ~0.6 ~0.5 0.3 0.8 0.3 0.05 40 force
execute in interregne:donjon_2 run execute positioned -5 20 -60 run playsound minecraft:block.beacon.activate master @a[distance=..70] ~ ~ ~ 2 1.3
