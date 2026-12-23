# [claude-build] Pendant les vagues : un monstre toutes les 8 ticks jusqu'au compte de la vague ; la vague videe, la suivante apres 5 s.
execute in interregne:donjon_2 run scoreboard players set #pts station 12
execute in interregne:donjon_2 run scoreboard players set #trois station 3
execute in interregne:donjon_2 run execute if score #vg station matches 1 run scoreboard players set #vgmax station 8
execute in interregne:donjon_2 run execute if score #vg station matches 2 run scoreboard players set #vgmax station 12
execute in interregne:donjon_2 run execute if score #vg station matches 3 run scoreboard players set #vgmax station 16
execute in interregne:donjon_2 run execute positioned 20 -22 -208 run kill @e[tag=station_vg,dx=42,dy=41,dz=40]
execute in interregne:donjon_2 run scoreboard players add #vgt station 1
execute in interregne:donjon_2 run execute if score #vgt station matches 8.. if score #vgn station < #vgmax station run function atelier:station_vague_un
execute in interregne:donjon_2 run execute if score #vgt station matches 8.. run scoreboard players set #vgt station 0
execute in interregne:donjon_2 run execute store result score #vgr station if entity @e[distance=0..,tag=station_vg]
execute in interregne:donjon_2 run scoreboard players operation #vgr station += #vgmax station
execute in interregne:donjon_2 run scoreboard players operation #vgr station -= #vgn station
execute in interregne:donjon_2 run execute store result bossbar atelier:station_vagues max run scoreboard players get #vgmax station
execute in interregne:donjon_2 run execute store result bossbar atelier:station_vagues value run scoreboard players get #vgr station
execute in interregne:donjon_2 run bossbar set atelier:station_vagues name [{"text":"Vague "},{"score":{"name":"#vg","objective":"station"}},{"text":"/3  -  "},{"score":{"name":"#vgr","objective":"station"}},{"text":" monstres"}]
execute in interregne:donjon_2 run execute if score #vgn station >= #vgmax station if score #vgr station matches 0 run function atelier:station_vague_finie
