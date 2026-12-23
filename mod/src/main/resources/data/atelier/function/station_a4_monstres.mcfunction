# [claude-build] Un joueur entre : les monstres de « a4 » apparaissent (une seule fois).
execute in interregne:donjon_2 run scoreboard players set #a4 station 1
execute in interregne:donjon_2 run summon minecraft:guardian -114 4 -223 {Tags:["station_emb","station_m_a4"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned -114 4 -223 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:guardian -114 4 -207 {Tags:["station_emb","station_m_a4"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned -114 4 -207 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon donjon:anguille -110 4 -223 {Tags:["station_emb","station_m_a4"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned -110 4 -223 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon donjon:anguille -110 4 -207 {Tags:["station_emb","station_m_a4"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned -110 4 -207 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
