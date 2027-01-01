# [claude-build] Pose le donjon (sans pause).
execute in interregne:donjon_1 run forceload add -74 -86 93 121
execute in interregne:donjon_1 run forceload add 94 -86 261 121
execute in interregne:donjon_1 run tellraw @a[distance=0..] {"text":"Donjon Suspendu : 30 secondes de chargement, puis la pose par morceaux (environ une minute, le jeu peut ralentir). Ne mets pas en pause.","color":"gold"}
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_1
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_10
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_11
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_12
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_13
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_14
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_15
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_16
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_17
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_2
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_3
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_4
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_5
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_6
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_7
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_8
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_2_9
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_3
execute in interregne:donjon_1 run schedule clear atelier:suspendu_pose_fin
execute in interregne:donjon_1 run scoreboard players reset * suspendu
execute in interregne:donjon_1 run function atelier:suspendu_charger
execute in interregne:donjon_1 run function atelier:suspendu_mus_charger
execute in interregne:donjon_1 run function atelier:suspendu_cp_charger
execute in interregne:donjon_1 run function atelier:suspendu_butin_charger
