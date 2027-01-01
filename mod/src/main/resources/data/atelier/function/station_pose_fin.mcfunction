# [interregne] Fin de la pose : ménage et remise à zéro, une fois le monde lancé.
execute in interregne:donjon_2 run kill @e[distance=0..,type=!player,type=!item]
execute in interregne:donjon_2 run kill @e[distance=0..,type=item]
execute in interregne:donjon_2 run function atelier:station_reset
execute in interregne:donjon_2 run schedule function atelier:station_pose_3 100t
