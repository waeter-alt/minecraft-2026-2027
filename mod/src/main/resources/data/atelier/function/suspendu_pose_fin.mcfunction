# [interregne] Fin de la pose : ménage et remise à zéro, une fois le monde lancé.
execute in interregne:donjon_1 run kill @e[distance=0..,type=!player,type=!item]
execute in interregne:donjon_1 run kill @e[distance=0..,type=item]
execute in interregne:donjon_1 run function atelier:suspendu_reset
execute in interregne:donjon_1 run schedule function atelier:suspendu_pose_3 100t
