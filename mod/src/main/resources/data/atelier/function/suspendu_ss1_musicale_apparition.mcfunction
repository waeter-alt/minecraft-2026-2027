# [claude-build] Les monstres de la salle musicale sortent de terre : fumee et ames montent du sol, puis ils apparaissent dans un nuage.
execute in interregne:donjon_1 run scoreboard players add #s3a suspendu 1
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 2 positioned 20 13 -40 run playsound minecraft:block.sculk_shrieker.shriek hostile @a[distance=..30] ~ ~ ~ 0.6 0.6
execute in interregne:donjon_1 run execute positioned 20 13 -40 run particle minecraft:large_smoke ~ ~0.2 ~ 0.4 0.1 0.4 0.02 4
execute in interregne:donjon_1 run execute positioned 20 13 -40 run particle minecraft:soul ~ ~0.3 ~ 0.4 0.5 0.4 0.03 3
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 30 positioned 20 13 -40 run particle minecraft:poof ~ ~1 ~ 0.4 0.8 0.4 0.05 40
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 30 positioned 20 13 -40 run playsound minecraft:entity.evoker.prepare_summon hostile @a[distance=..30] ~ ~ ~ 1 0.8
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 2 positioned 29 13 -30 run playsound minecraft:block.sculk_shrieker.shriek hostile @a[distance=..30] ~ ~ ~ 0.6 0.6
execute in interregne:donjon_1 run execute positioned 29 13 -30 run particle minecraft:large_smoke ~ ~0.2 ~ 0.4 0.1 0.4 0.02 4
execute in interregne:donjon_1 run execute positioned 29 13 -30 run particle minecraft:soul ~ ~0.3 ~ 0.4 0.5 0.4 0.03 3
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 30 positioned 29 13 -30 run particle minecraft:poof ~ ~1 ~ 0.4 0.8 0.4 0.05 40
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 30 positioned 29 13 -30 run playsound minecraft:entity.evoker.prepare_summon hostile @a[distance=..30] ~ ~ ~ 1 0.8
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 30 run summon donjon:sentinelle_racines 20 13 -40 {Tags:["suspendu_ss1b"],PersistenceRequired:1b}
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 30 run summon donjon:archer_ecorce 29 13 -30 {Tags:["suspendu_ss1b"],PersistenceRequired:1b}
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 30 run summon donjon:sentinelle_racines 20 13 -40 {Tags:["suspendu_ss1b"],PersistenceRequired:1b}
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 30 run summon donjon:archer_ecorce 29 13 -30 {Tags:["suspendu_ss1b"],PersistenceRequired:1b}
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 30.. run scoreboard players set #s3a suspendu 0
