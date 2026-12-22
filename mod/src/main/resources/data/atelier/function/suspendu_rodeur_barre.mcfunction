# [claude-build] Chaque tick : la barre de vie du Rodeur des Racines apparait avec lui, suit sa vie, disparait avec lui.
execute in interregne:donjon_1 run execute unless score #rbarre suspendu matches 1 if entity @e[distance=0..,type=donjon:rodeur,tag=suspendu_ss1m,limit=1] run function atelier:suspendu_rodeur_barre_debut
execute in interregne:donjon_1 run execute if score #rbarre suspendu matches 1 store result bossbar atelier:suspendu_rodeur value run data get entity @e[distance=0..,type=donjon:rodeur,tag=suspendu_ss1m,limit=1] Health
execute in interregne:donjon_1 run execute if score #rbarre suspendu matches 1 positioned -30 -26 -30 run bossbar set atelier:suspendu_rodeur players @a[distance=..40]
execute in interregne:donjon_1 run execute if score #rbarre suspendu matches 1 unless entity @e[distance=0..,type=donjon:rodeur,tag=suspendu_ss1m,limit=1] run function atelier:suspendu_rodeur_barre_fin
