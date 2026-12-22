# [claude-build] Pose le donjon (sans pause).
execute in interregne:donjon_1 run forceload add -74 -86 93 121
execute in interregne:donjon_1 run forceload add 94 -86 261 121
execute in interregne:donjon_1 run tellraw @a[distance=0..] {"text":"Donjon Suspendu : 30 secondes de chargement, puis la pose par morceaux (environ une minute, le jeu peut ralentir). Ne mets pas en pause.","color":"gold"}
execute in interregne:donjon_1 run schedule function atelier:suspendu_pose_2 600t
