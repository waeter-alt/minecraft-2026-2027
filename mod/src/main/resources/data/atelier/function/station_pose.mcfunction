# [claude-build] Pose la station (sans pause).
execute in interregne:donjon_2 run forceload add -120 -238 119 1
execute in interregne:donjon_2 run tellraw @a[distance=0..] {"text":"Station : 30 secondes de chargement, puis la pose par morceaux (le jeu peut ralentir). Ne mets pas en pause.","color":"gold"}
execute in interregne:donjon_2 run schedule clear atelier:station_pose
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_1
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_10
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_11
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_12
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_13
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_14
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_15
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_16
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_17
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_18
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_19
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_2
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_3
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_4
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_5
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_6
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_7
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_8
execute in interregne:donjon_2 run schedule clear atelier:station_pose_2_9
execute in interregne:donjon_2 run schedule clear atelier:station_pose_3
execute in interregne:donjon_2 run schedule clear atelier:station_pose_fin
execute in interregne:donjon_2 run scoreboard players reset * station
execute in interregne:donjon_2 run function atelier:station_charger
