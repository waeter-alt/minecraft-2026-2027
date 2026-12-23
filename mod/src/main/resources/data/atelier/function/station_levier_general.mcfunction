# [claude-build] Le levier general : d'abord les trois vagues ; elles finies, la porte du Poste s'ouvre sur la Coursive et la bonde de la Cuve s'ouvre en cinematique.
execute in interregne:donjon_2 run execute if score #vg station matches 1..3 run return 0
execute in interregne:donjon_2 run execute if score #vg station matches 0 run return run function atelier:station_vagues_debut
execute in interregne:donjon_2 run scoreboard players set #lg station 1
execute in interregne:donjon_2 run scoreboard players set #etape station 0
execute in interregne:donjon_2 run setblock 23 23 -174 minecraft:air
execute in interregne:donjon_2 run setblock 23 23 -173 minecraft:air
execute in interregne:donjon_2 run setblock 23 23 -172 minecraft:air
execute in interregne:donjon_2 run setblock 23 24 -174 minecraft:air
execute in interregne:donjon_2 run setblock 23 24 -173 minecraft:air
execute in interregne:donjon_2 run setblock 23 24 -172 minecraft:air
execute in interregne:donjon_2 run setblock 23 25 -174 minecraft:air
execute in interregne:donjon_2 run setblock 23 25 -173 minecraft:air
execute in interregne:donjon_2 run setblock 23 25 -172 minecraft:air
execute in interregne:donjon_2 run setblock 23 26 -174 minecraft:air
execute in interregne:donjon_2 run setblock 23 26 -173 minecraft:air
execute in interregne:donjon_2 run setblock 23 26 -172 minecraft:air
execute in interregne:donjon_2 run scoreboard players operation #libre cine_d2 = #t cine_d2
execute in interregne:donjon_2 run execute if score #libre cine_d2 matches 0 run function atelier:station_cine_debut_bonde
execute in interregne:donjon_2 run execute unless score #libre cine_d2 matches 0 run function atelier:station_bonde_ouvrir
