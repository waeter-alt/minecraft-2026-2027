# [claude-build] Le levier est tire : la porte du Poste reste fermee, la premiere vague arrive dans la salle aux trous.
execute in interregne:donjon_2 run scoreboard players set #vg station 1
execute in interregne:donjon_2 run scoreboard players set #vgn station 0
execute in interregne:donjon_2 run scoreboard players set #vgt station -40
execute in interregne:donjon_2 run playsound minecraft:block.iron_door.close master @a[distance=0..] 27 24 -188 3 0.5
execute in interregne:donjon_2 run playsound minecraft:entity.elder_guardian.curse master @a[distance=0..] 27 24 -188 2 0.6
execute in interregne:donjon_2 run bossbar set atelier:station_vagues visible true
execute in interregne:donjon_2 run bossbar set atelier:station_vagues players @a[distance=0..]
