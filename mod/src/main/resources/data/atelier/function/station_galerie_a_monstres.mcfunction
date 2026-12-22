# [claude-build] Un joueur entre : les monstres de « galerie_a » apparaissent (une seule fois).
execute in interregne:donjon_2 run scoreboard players set #gA station 1
execute in interregne:donjon_2 run summon donjon:anguille -44 3 -186 {Tags:["station_emb","station_m_galerie_a"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned -44 3 -186 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon donjon:anguille -44 3 -170 {Tags:["station_emb","station_m_galerie_a"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned -44 3 -170 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon donjon:anguille -44 3 -154 {Tags:["station_emb","station_m_galerie_a"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned -44 3 -154 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned -44 3 -178 {Tags:["station_emb","station_m_galerie_a"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned -44 3 -178 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
execute in interregne:donjon_2 run summon minecraft:drowned -44 3 -162 {Tags:["station_emb","station_m_galerie_a"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]}
execute in interregne:donjon_2 run execute positioned -44 3 -162 run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20
