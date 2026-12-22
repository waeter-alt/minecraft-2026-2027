# [claude-build] Chaque tick pres du Scaphandrier : sa barre de vie suit ses points de vie.
execute in interregne:donjon_2 run execute store result bossbar atelier:station_scaph max run attribute @e[distance=0..,type=donjon:scaphandrier,tag=station_rotor,limit=1] minecraft:generic.max_health get
execute in interregne:donjon_2 run execute store result bossbar atelier:station_scaph value run data get entity @e[distance=0..,type=donjon:scaphandrier,tag=station_rotor,limit=1] Health
execute in interregne:donjon_2 run execute positioned 0 7 -204 run bossbar set atelier:station_scaph players @a[distance=..40]
execute in interregne:donjon_2 run bossbar set atelier:station_scaph visible true
