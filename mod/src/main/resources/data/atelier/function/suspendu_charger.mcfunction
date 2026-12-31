# [claude-build] A chaque chargement : les objectifs de scores du donjon et des cinematiques, la regle des monstres.
execute in interregne:donjon_1 run scoreboard objectives add suspendu dummy
execute in interregne:donjon_1 run scoreboard objectives add cine_d1 dummy
execute in interregne:donjon_1 run scoreboard objectives add cine_mode_d1 dummy
execute in interregne:donjon_1 run execute unless score #t cine_d1 matches 0.. run scoreboard players set #t cine_d1 0
# [interregne] « gamerule doMobSpawning false » retiré : ce réglage vaut pour tout le serveur, la cité comprise
# [claude-build] retours
# [interregne] « gamerule spawnRadius 0 » retiré : ce réglage vaut pour tout le serveur, la cité comprise
# [interregne] La version que le mod apporte
execute in interregne:donjon_1 run scoreboard objectives add interregne_donjons dummy
execute in interregne:donjon_1 run scoreboard players set #donjon_1_version interregne_donjons 835392047
