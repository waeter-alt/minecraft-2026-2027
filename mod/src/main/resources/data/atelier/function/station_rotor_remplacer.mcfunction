# [claude-build] L'ancien gardien du rotor (gardien des profondeurs) est remplace par le Scaphandrier rouille, a sa place.
execute in interregne:donjon_2 run summon donjon:scaphandrier ~ ~ ~ {PersistenceRequired:1b,Tags:["station_emb","station_rotor"],active_effects:[{id:"minecraft:resistance",amplifier:4,duration:-1,show_particles:0b}],CustomName:'"Scaphandrier rouillé"'}
execute in interregne:donjon_2 run tag @s remove station_rotor
execute in interregne:donjon_2 run tp @s ~ -400 ~
execute in interregne:donjon_2 run kill @s
