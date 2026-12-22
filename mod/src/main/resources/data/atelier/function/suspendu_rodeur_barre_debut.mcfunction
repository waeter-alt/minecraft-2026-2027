# [claude-build] Le Rodeur est la : sa barre de vie (maximum = sa vie de depart, reglee dans la config du mod).
execute in interregne:donjon_1 run bossbar remove atelier:suspendu_rodeur
execute in interregne:donjon_1 run bossbar add atelier:suspendu_rodeur {"text":"Rôdeur des Racines","color":"red"}
execute in interregne:donjon_1 run bossbar set atelier:suspendu_rodeur color red
execute in interregne:donjon_1 run bossbar set atelier:suspendu_rodeur style notched_10
execute in interregne:donjon_1 run execute store result bossbar atelier:suspendu_rodeur max run attribute @e[distance=0..,type=donjon:rodeur,tag=suspendu_ss1m,limit=1] minecraft:generic.max_health get
execute in interregne:donjon_1 run scoreboard players set #rbarre suspendu 1
