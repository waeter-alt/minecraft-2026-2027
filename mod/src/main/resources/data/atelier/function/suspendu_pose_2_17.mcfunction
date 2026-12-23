# [claude-build] Pose du donjon, etape 18 sur 18 (le terrain du gabarit : pierre, terre, herbe, air ; puis les salles ; puis la remise a zero).
execute in interregne:donjon_1 run place template atelier:suspendu_ss3 -5 -63 -84
execute in interregne:donjon_1 run kill @e[distance=0..,type=item]
execute in interregne:donjon_1 run function atelier:suspendu_reset
execute in interregne:donjon_1 run schedule function atelier:suspendu_pose_3 100t
