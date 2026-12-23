# [claude-build] Ouvre la porte 2 (jaune) avec sa cle : elle se leve tout de suite, sous les yeux du joueur (pas de cinematique).
execute in interregne:donjon_1 run clear @s donjon:cle_jaune 1
execute in interregne:donjon_1 run scoreboard players set #p2 suspendu 1
execute in interregne:donjon_1 run function atelier:suspendu_p2_lever
