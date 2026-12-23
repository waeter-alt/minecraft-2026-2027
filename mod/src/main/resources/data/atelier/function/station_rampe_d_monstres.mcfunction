# [claude-build] Un joueur entre : les monstres de « rampe_d » apparaissent (une seule fois).
execute in interregne:donjon_2 run scoreboard players set #chD station 1
execute in interregne:donjon_2 run summon minecraft:drowned 41 -26 -186 {Tags:["station_emb","station_m_rampe_d"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned 41 -26 -186 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned 40 -16 -187 {Tags:["station_emb","station_m_rampe_d"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}],HandItems:[{id:"minecraft:trident",count:1},{}],HandDropChances:[0.0f,0.0f]}
execute in interregne:donjon_2 run execute positioned 40 -16 -187 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned 39 -6 -187 {Tags:["station_emb","station_m_rampe_d"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned 39 -6 -187 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:guardian 39 -21 -198 {Tags:["station_emb","station_m_rampe_d"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned 39 -21 -198 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon donjon:anguille 38 -11 -198 {Tags:["station_emb","station_m_rampe_d"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned 38 -11 -198 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
