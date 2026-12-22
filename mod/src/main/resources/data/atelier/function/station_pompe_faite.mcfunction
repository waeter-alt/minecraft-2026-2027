# [claude-build] Une pompe de plus : son temoin s'allume sur la Coursive ; la Cuve baisse d'un cran (cinematique, ou tout de suite si une autre est en cours) ; a la troisieme, la vanne D se leve.
execute in interregne:donjon_2 run scoreboard players add #pompes station 1
execute in interregne:donjon_2 run execute if score #pompes station matches 1 run setblock -2 29 -108 minecraft:waxed_copper_bulb[lit=true,powered=false]
execute in interregne:donjon_2 run execute if score #pompes station matches 2 run setblock 0 29 -108 minecraft:waxed_copper_bulb[lit=true,powered=false]
execute in interregne:donjon_2 run execute if score #pompes station matches 3 run setblock 2 29 -108 minecraft:waxed_copper_bulb[lit=true,powered=false]
execute in interregne:donjon_2 run scoreboard players operation #libre cine_d2 = #t cine_d2
execute in interregne:donjon_2 run execute if score #pompes station matches 1 if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_median
execute in interregne:donjon_2 run execute if score #pompes station matches 1 unless score #libre cine_d2 matches 0 run function atelier:station_baisse_median
execute in interregne:donjon_2 run execute if score #pompes station matches 2 if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_bas
execute in interregne:donjon_2 run execute if score #pompes station matches 2 unless score #libre cine_d2 matches 0 run function atelier:station_baisse_bas
execute in interregne:donjon_2 run execute if score #pompes station matches 3 run setblock 18 -61 -176 donjon:pompe_station[facing=south,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run execute if score #pompes station matches 3 run setblock 37 -61 -143 donjon:pompe_station[facing=west,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run execute if score #pompes station matches 3 run setblock 18 -61 -111 donjon:pompe_station[facing=north,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run execute if score #pompes station matches 3 run setblock -19 -61 -111 donjon:pompe_station[facing=north,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run execute if score #pompes station matches 3 run setblock -37 -61 -143 donjon:pompe_station[facing=east,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run execute if score #pompes station matches 3 run setblock -19 -61 -176 donjon:pompe_station[facing=south,en_marche=true,waterlogged=true]
execute in interregne:donjon_2 run execute if score #pompes station matches 3 if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_vanne_d
execute in interregne:donjon_2 run execute if score #pompes station matches 3 unless score #libre cine_d2 matches 0 run function atelier:station_vanne_d
