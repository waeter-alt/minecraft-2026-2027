# [claude-build] Un joueur descend dans le bassin de 50 m : embuscade (une seule fois) : huit baigneurs noyes surgissent du fond (Luca, 10/12 :
# des zombies et des squelettes sans arc n'ont pas de sens dans une piscine).
execute in interregne:donjon_2 run scoreboard players set #emb station 1
execute in interregne:donjon_2 run summon donjon:baigneur_noye -20 20 -65 {Tags:["station_emb"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon donjon:baigneur_noye -5 20 -56 {Tags:["station_emb"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon donjon:baigneur_noye 10 20 -63 {Tags:["station_emb"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon donjon:baigneur_noye 2 20 -60 {Tags:["station_emb"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon donjon:baigneur_noye -25 20 -57 {Tags:["station_emb"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon donjon:baigneur_noye -12 20 -61 {Tags:["station_emb"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon donjon:baigneur_noye 7 20 -66 {Tags:["station_emb"],PersistenceRequired:1b}
execute in interregne:donjon_2 run summon donjon:baigneur_noye 15 20 -57 {Tags:["station_emb"],PersistenceRequired:1b}
execute in interregne:donjon_2 run execute positioned -20 20 -65 run particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.05 20
execute in interregne:donjon_2 run execute positioned -5 20 -56 run particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.05 20
execute in interregne:donjon_2 run execute positioned 10 20 -63 run particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.05 20
execute in interregne:donjon_2 run execute positioned 2 20 -60 run particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.05 20
execute in interregne:donjon_2 run execute positioned -25 20 -57 run particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.05 20
execute in interregne:donjon_2 run execute positioned -12 20 -61 run particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.05 20
execute in interregne:donjon_2 run execute positioned 7 20 -66 run particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.05 20
execute in interregne:donjon_2 run execute positioned 15 20 -57 run particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.05 20
execute in interregne:donjon_2 run execute positioned -30 20 -68 run playsound minecraft:entity.drowned.ambient hostile @a[distance=..60] ~ ~ ~ 2 0.6
