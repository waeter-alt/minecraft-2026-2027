# [claude-build] Un joueur entre : les monstres de « collecteur_b » apparaissent (une seule fois).
execute in interregne:donjon_2 run scoreboard players set #cB station 1
execute in interregne:donjon_2 run summon minecraft:drowned 46 -29 -143 {Tags:["station_emb","station_m_collecteur_b"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned 46 -29 -143 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned 54 -26 -143 {Tags:["station_emb","station_m_collecteur_b"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned 54 -26 -143 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned 62 -24 -143 {Tags:["station_emb","station_m_collecteur_b"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned 62 -24 -143 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon donjon:anguille 50 -28 -143 {Tags:["station_emb","station_m_collecteur_b"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned 50 -28 -143 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon donjon:anguille 58 -25 -143 {Tags:["station_emb","station_m_collecteur_b"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned 58 -25 -143 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
