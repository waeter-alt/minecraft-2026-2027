# [claude-build] Un joueur entre : les monstres de « c1 » apparaissent (une seule fois).
execute in interregne:donjon_2 run scoreboard players set #w1 station 1
execute in interregne:donjon_2 run summon minecraft:drowned -8 -8 -198 {Tags:["station_emb","station_m_c1"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned -8 -8 -198 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned 8 -8 -210 {Tags:["station_emb","station_m_c1"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned 8 -8 -210 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned 6 -8 -194 {Tags:["station_emb","station_m_c1"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned 6 -8 -194 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:guardian -6 -6 -212 {Tags:["station_emb","station_m_c1"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned -6 -6 -212 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
