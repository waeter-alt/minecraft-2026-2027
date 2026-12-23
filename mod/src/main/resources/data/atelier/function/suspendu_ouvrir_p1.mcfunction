# [claude-build] Ouvre la porte 1 (bleue) avec sa cle : elle se leve tout de suite, sous les yeux du joueur (pas de cinematique).
execute in interregne:donjon_1 run clear @s donjon:cle_bleue 1
execute in interregne:donjon_1 run scoreboard players set #p1 suspendu 1
execute in interregne:donjon_1 run function atelier:suspendu_p1_lever
