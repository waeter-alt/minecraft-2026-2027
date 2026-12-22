# [claude-build] Un joueur est tombe dans une fosse du tunnel : on decroche son grappin, chute lente (pas de degats), retour au bord d'ou il est venu.
execute in interregne:donjon_1 run data modify storage atelier:suspendu chute.uuid set from entity @s UUID
execute in interregne:donjon_1 run function atelier:suspendu_ss3_decrocher with storage atelier:suspendu chute
execute in interregne:donjon_1 run effect give @s minecraft:slow_falling 3 0 true
execute in interregne:donjon_1 run tp @s 141.5 -24.0 -73.5 0 0
execute in interregne:donjon_1 run title @s actionbar {"text":"Tu es tombé !","color":"red"}
