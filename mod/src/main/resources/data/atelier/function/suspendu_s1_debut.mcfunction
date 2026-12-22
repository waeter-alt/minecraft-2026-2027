# [claude-build] Un joueur est arrive au centre de la salle 1 : trois zombies apparaissent (une seule fois).
execute in interregne:donjon_1 run scoreboard players set #s1 suspendu 1
execute in interregne:donjon_1 run summon donjon:sentinelle_racines -9 30 -34 {Tags:["suspendu_s1"],PersistenceRequired:1b}
execute in interregne:donjon_1 run summon donjon:sentinelle_racines 10 30 -34 {Tags:["suspendu_s1"],PersistenceRequired:1b}
execute in interregne:donjon_1 run summon donjon:sentinelle_racines 6 30 -24 {Tags:["suspendu_s1"],PersistenceRequired:1b}
execute in interregne:donjon_1 run execute positioned 1 30 -30 run title @a[distance=..40] times 10 50 20
execute in interregne:donjon_1 run execute positioned 1 30 -30 run title @a[distance=..40] subtitle {"text":"Le coffre apparaîtra ensuite","color":"gray"}
execute in interregne:donjon_1 run execute positioned 1 30 -30 run title @a[distance=..40] title {"text":"Vainquez les 6 sentinelles","color":"red"}
execute in interregne:donjon_1 run execute positioned 1 30 -30 run playsound minecraft:entity.zombie.ambient master @a[distance=..40] ~ ~ ~ 2 0.7
# [claude-build] renforts
execute in interregne:donjon_1 run summon donjon:sentinelle_racines -9 30 -34 {Tags:["suspendu_s1"],PersistenceRequired:1b}
execute in interregne:donjon_1 run summon donjon:sentinelle_racines 10 30 -34 {Tags:["suspendu_s1"],PersistenceRequired:1b}
execute in interregne:donjon_1 run summon donjon:sentinelle_racines 6 30 -24 {Tags:["suspendu_s1"],PersistenceRequired:1b}
