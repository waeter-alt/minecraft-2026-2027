# [claude-build] Un joueur entre : les monstres de « b2 » apparaissent (une seule fois).
execute in interregne:donjon_2 run scoreboard players set #b2 station 1
execute in interregne:donjon_2 run summon minecraft:drowned 75 -18 -153 {Tags:["station_emb","station_m_b2"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned 75 -18 -153 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned 95 -18 -134 {Tags:["station_emb","station_m_b2"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}],HandItems:[{id:"minecraft:trident",count:1},{}],HandDropChances:[0.0f,0.0f]}
execute in interregne:donjon_2 run execute positioned 95 -18 -134 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned 85 -18 -123 {Tags:["station_emb","station_m_b2"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned 85 -18 -123 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned 104 -18 -148 {Tags:["station_emb","station_m_b2"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}],HandItems:[{id:"minecraft:trident",count:1},{}],HandDropChances:[0.0f,0.0f]}
execute in interregne:donjon_2 run execute positioned 104 -18 -148 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
