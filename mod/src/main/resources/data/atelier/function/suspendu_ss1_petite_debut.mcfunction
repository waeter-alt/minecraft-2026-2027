# [claude-build] Un joueur entre dans la petite salle : un zombie et un squelette apparaissent (une seule fois) ; la porte s'ouvrira quand ils seront vaincus.
execute in interregne:donjon_1 run scoreboard players set #s2 suspendu 1
execute in interregne:donjon_1 run summon donjon:sentinelle_racines 4 2 -4 {Tags:["suspendu_ss1a"],PersistenceRequired:1b}
execute in interregne:donjon_1 run summon donjon:archer_ecorce 10 2 -6 {Tags:["suspendu_ss1a"],PersistenceRequired:1b}
execute in interregne:donjon_1 run execute positioned 7 2 -3 run title @a[distance=..30] title {"text":"Vainquez les gardiens","color":"red"}
execute in interregne:donjon_1 run execute positioned 7 2 -3 run playsound minecraft:entity.zombie.ambient master @a[distance=..30] ~ ~ ~ 2 0.7
# [claude-build] renforts
execute in interregne:donjon_1 run summon donjon:sentinelle_racines 4 2 -4 {Tags:["suspendu_ss1a"],PersistenceRequired:1b}
execute in interregne:donjon_1 run summon donjon:archer_ecorce 10 2 -6 {Tags:["suspendu_ss1a"],PersistenceRequired:1b}
