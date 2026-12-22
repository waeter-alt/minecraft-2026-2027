# [claude-build] Une cloche de racine a ete sonnee : elle tinte a sa place, le grappin se decroche et on revient devant les trois portes.
execute in interregne:donjon_1 run playsound minecraft:block.bell.use block @a[distance=0..] ~ ~ ~ 2 0.8
execute in interregne:donjon_1 run data modify storage atelier:suspendu chute.uuid set from entity @s UUID
execute in interregne:donjon_1 run function atelier:suspendu_ss3_decrocher with storage atelier:suspendu chute
execute in interregne:donjon_1 run effect give @s minecraft:resistance 3 4 true
execute in interregne:donjon_1 run tp @s 0.5 30 -35.5 180 0
execute in interregne:donjon_1 run spawnpoint @s 0 30 -36 180
execute in interregne:donjon_1 run title @s actionbar {"text":"Tu reviens devant les trois portes","color":"gold"}
execute in interregne:donjon_1 run execute at @s run playsound minecraft:block.bell.resonate player @s ~ ~ ~ 1 1.2
