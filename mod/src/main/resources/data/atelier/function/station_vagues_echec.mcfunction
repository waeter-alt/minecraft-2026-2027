# [claude-build] Plus personne dans le Poste pendant les vagues (mort, chute) : tout repart a zero, le levier se releve.
execute in interregne:donjon_2 run kill @e[distance=0..,tag=station_vg]
execute in interregne:donjon_2 run scoreboard players set #vg station 0
execute in interregne:donjon_2 run scoreboard players set #vgn station 0
execute in interregne:donjon_2 run fill 31 23 -202 31 30 -182 minecraft:air replace donjon:vanne_station
execute in interregne:donjon_2 run bossbar set atelier:station_vagues visible false
execute in interregne:donjon_2 run setblock 27 23 -192 donjon:levier_station[face=floor,facing=east,powered=false]
