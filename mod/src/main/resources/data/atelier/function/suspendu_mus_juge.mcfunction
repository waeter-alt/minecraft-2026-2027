# [claude-build] #mf = bloc frappe, #mc = bloc attendu (celui de la note numero #mq+1). Bon avant faux : bon avance #mq, mais faux relit #mf et #mc, qui n'ont pas change.
execute in interregne:donjon_1 run execute if score #mq suspendu matches 0 run scoreboard players operation #mc suspendu = #m1 suspendu
execute in interregne:donjon_1 run execute if score #mq suspendu matches 1 run scoreboard players operation #mc suspendu = #m2 suspendu
execute in interregne:donjon_1 run execute if score #mq suspendu matches 2 run scoreboard players operation #mc suspendu = #m3 suspendu
execute in interregne:donjon_1 run execute if score #mq suspendu matches 3 run scoreboard players operation #mc suspendu = #m4 suspendu
execute in interregne:donjon_1 run execute if score #mq suspendu matches 4 run scoreboard players operation #mc suspendu = #m5 suspendu
execute in interregne:donjon_1 run execute if score #mf suspendu = #mc suspendu run function atelier:suspendu_mus_bon
execute in interregne:donjon_1 run execute unless score #mf suspendu = #mc suspendu run function atelier:suspendu_mus_faux
