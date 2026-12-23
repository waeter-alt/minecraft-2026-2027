execute in interregne:donjon_2 run execute unless score #boss station matches 1 run return 0
# [claude-build] Le Leviathan passe en 2e phase (tag donjon:leviathan_phase2 appele par le mod) : il appelle des renforts.
execute in interregne:donjon_2 run summon donjon:anguille 0 -50 -153 {Tags:["station_emb","station_renfort"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon minecraft:drowned 20 -50 -163 {Tags:["station_emb","station_renfort"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}],HandItems:[{id:"minecraft:trident",count:1},{}],HandDropChances:[0.0f,0.0f]}
execute in interregne:donjon_2 run summon donjon:anguille 2 -50 -145 {Tags:["station_emb","station_renfort"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon minecraft:drowned 22 -50 -157 {Tags:["station_emb","station_renfort"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}],HandItems:[{id:"minecraft:trident",count:1},{}],HandDropChances:[0.0f,0.0f]}
execute in interregne:donjon_2 run summon donjon:anguille 2 -50 -165 {Tags:["station_emb","station_renfort"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon minecraft:drowned 14 -50 -147 {Tags:["station_emb","station_renfort"],PersistenceRequired:1b,active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}],HandItems:[{id:"minecraft:trident",count:1},{}],HandDropChances:[0.0f,0.0f]}
execute in interregne:donjon_2 run execute positioned 0 -50 -153 run particle minecraft:bubble_column_up ~ ~ ~ 0.5 1 0.5 0.1 40 force
execute in interregne:donjon_2 run execute positioned 20 -50 -163 run particle minecraft:bubble_column_up ~ ~ ~ 0.5 1 0.5 0.1 40 force
execute in interregne:donjon_2 run execute positioned 2 -50 -145 run particle minecraft:bubble_column_up ~ ~ ~ 0.5 1 0.5 0.1 40 force
execute in interregne:donjon_2 run execute positioned 22 -50 -157 run particle minecraft:bubble_column_up ~ ~ ~ 0.5 1 0.5 0.1 40 force
execute in interregne:donjon_2 run execute positioned 2 -50 -165 run particle minecraft:bubble_column_up ~ ~ ~ 0.5 1 0.5 0.1 40 force
execute in interregne:donjon_2 run execute positioned 14 -50 -147 run particle minecraft:bubble_column_up ~ ~ ~ 0.5 1 0.5 0.1 40 force
