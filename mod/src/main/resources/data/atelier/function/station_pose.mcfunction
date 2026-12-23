# [claude-build] Pose la station (sans pause).
execute in interregne:donjon_2 run forceload add -120 -238 119 1
execute in interregne:donjon_2 run tellraw @a[distance=0..] {"text":"Station : 30 secondes de chargement, puis la pose par morceaux (le jeu peut ralentir). Ne mets pas en pause.","color":"gold"}
execute in interregne:donjon_2 run schedule function atelier:station_pose_2 600t
