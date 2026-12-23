# [claude-build] Un joueur entre dans la salle ronde : les vagues commencent (une seule fois).
execute in interregne:donjon_1 run scoreboard players set #sv suspendu 1
execute in interregne:donjon_1 run scoreboard players set #vague suspendu 0
execute in interregne:donjon_1 run execute positioned -30 30 3 run title @a[distance=..30] times 10 50 20
execute in interregne:donjon_1 run execute positioned -30 30 3 run title @a[distance=..30] subtitle {"text":"Trois vagues","color":"gray"}
execute in interregne:donjon_1 run execute positioned -30 30 3 run title @a[distance=..30] title {"text":"La meute des racines","color":"red"}
execute in interregne:donjon_1 run bossbar remove atelier:suspendu_sv
execute in interregne:donjon_1 run bossbar add atelier:suspendu_sv ""
execute in interregne:donjon_1 run bossbar set atelier:suspendu_sv color red
execute in interregne:donjon_1 run bossbar set atelier:suspendu_sv style notched_10
execute in interregne:donjon_1 run bossbar set atelier:suspendu_sv value 0
execute in interregne:donjon_1 run function atelier:suspendu_sv_suivante
