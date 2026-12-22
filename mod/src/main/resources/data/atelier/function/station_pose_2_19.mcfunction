# [claude-build] Pose de la station, etape 20 sur 20.
execute in interregne:donjon_2 run place template atelier:station_retouches -119 -32 -208
execute in interregne:donjon_2 run kill @e[distance=0..,type=item]
execute in interregne:donjon_2 run function atelier:station_reset
execute in interregne:donjon_2 run schedule function atelier:station_pose_3 100t
