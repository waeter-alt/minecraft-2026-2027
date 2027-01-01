# [claude-build] A chaque chargement : les objectifs du donjon et des cinematiques, pas d'apparition de monstres.
execute in interregne:donjon_2 run scoreboard objectives add station dummy
execute in interregne:donjon_2 run scoreboard objectives add cine_d2 dummy
execute in interregne:donjon_2 run scoreboard objectives add cine_mode_d2 dummy
execute in interregne:donjon_2 run execute unless score #t cine_d2 matches 0.. run scoreboard players set #t cine_d2 0
# [interregne] « gamerule doMobSpawning false » retiré : ce réglage vaut pour tout le serveur, la cité comprise
execute in interregne:donjon_2 run bossbar remove atelier:station
execute in interregne:donjon_2 run bossbar add atelier:station_chrono ""
execute in interregne:donjon_2 run bossbar set atelier:station_chrono max 100
execute in interregne:donjon_2 run bossbar set atelier:station_chrono color red
execute in interregne:donjon_2 run bossbar set atelier:station_chrono style notched_10
execute in interregne:donjon_2 run bossbar set atelier:station_chrono visible false
execute in interregne:donjon_2 run bossbar add atelier:station_vagues ""
execute in interregne:donjon_2 run bossbar set atelier:station_vagues color red
execute in interregne:donjon_2 run bossbar set atelier:station_vagues visible false
execute in interregne:donjon_2 run bossbar add atelier:station_scaph "Scaphandrier rouillé"
execute in interregne:donjon_2 run bossbar set atelier:station_scaph color red
execute in interregne:donjon_2 run bossbar set atelier:station_scaph style notched_10
execute in interregne:donjon_2 run bossbar set atelier:station_scaph visible false
execute in interregne:donjon_2 run execute unless score #vg station matches -2147483648.. run scoreboard players set #vg station 0
execute in interregne:donjon_2 run execute unless score #vgn station matches -2147483648.. run scoreboard players set #vgn station 0
execute in interregne:donjon_2 run execute unless score #vgt station matches -2147483648.. run scoreboard players set #vgt station 0
execute in interregne:donjon_2 run execute unless score #vgmax station matches -2147483648.. run scoreboard players set #vgmax station 0
execute in interregne:donjon_2 run execute unless score #gA station matches -2147483648.. run scoreboard players set #gA station 0
execute in interregne:donjon_2 run execute unless score #cB station matches -2147483648.. run scoreboard players set #cB station 0
execute in interregne:donjon_2 run execute unless score #chD station matches -2147483648.. run scoreboard players set #chD station 0
execute in interregne:donjon_2 run execute unless score #att_pA station matches -2147483648.. run scoreboard players set #att_pA station 0
execute in interregne:donjon_2 run execute unless score #att_col station matches -2147483648.. run scoreboard players set #att_col station 0
execute in interregne:donjon_2 run execute unless score #att_pB station matches -2147483648.. run scoreboard players set #att_pB station 0
execute in interregne:donjon_2 run execute unless score #att_t1 station matches -2147483648.. run scoreboard players set #att_t1 station 0
execute in interregne:donjon_2 run execute unless score #att_pC station matches -2147483648.. run scoreboard players set #att_pC station 0
execute in interregne:donjon_2 run execute unless score #vc station matches -2147483648.. run scoreboard players set #vc station 0
execute in interregne:donjon_2 run execute unless score #vp station matches -2147483648.. run scoreboard players set #vp station 0
execute in interregne:donjon_2 run execute unless score #niv station matches -2147483648.. run scoreboard players set #niv station 0
execute in interregne:donjon_2 run execute unless score #pompes station matches -2147483648.. run scoreboard players set #pompes station 0
execute in interregne:donjon_2 run execute unless score #pA station matches -2147483648.. run scoreboard players set #pA station 0
execute in interregne:donjon_2 run execute unless score #pB station matches -2147483648.. run scoreboard players set #pB station 0
execute in interregne:donjon_2 run execute unless score #pC station matches -2147483648.. run scoreboard players set #pC station 0
execute in interregne:donjon_2 run execute unless score #a3 station matches -2147483648.. run scoreboard players set #a3 station 0
execute in interregne:donjon_2 run execute unless score #a4 station matches -2147483648.. run scoreboard players set #a4 station 0
execute in interregne:donjon_2 run execute unless score #b2 station matches -2147483648.. run scoreboard players set #b2 station 0
execute in interregne:donjon_2 run execute unless score #b3 station matches -2147483648.. run scoreboard players set #b3 station 0
execute in interregne:donjon_2 run execute unless score #rotor station matches -2147483648.. run scoreboard players set #rotor station 0
execute in interregne:donjon_2 run execute unless score #pl1 station matches -2147483648.. run scoreboard players set #pl1 station 0
execute in interregne:donjon_2 run execute unless score #pl2 station matches -2147483648.. run scoreboard players set #pl2 station 0
execute in interregne:donjon_2 run execute unless score #pl3 station matches -2147483648.. run scoreboard players set #pl3 station 0
execute in interregne:donjon_2 run execute unless score #vap station matches -2147483648.. run scoreboard players set #vap station 0
execute in interregne:donjon_2 run execute unless score #g1 station matches -2147483648.. run scoreboard players set #g1 station 0
execute in interregne:donjon_2 run execute unless score #g2 station matches -2147483648.. run scoreboard players set #g2 station 0
execute in interregne:donjon_2 run execute unless score #c1a station matches -2147483648.. run scoreboard players set #c1a station 0
execute in interregne:donjon_2 run execute unless score #c1b station matches -2147483648.. run scoreboard players set #c1b station 0
execute in interregne:donjon_2 run execute unless score #c1t station matches -2147483648.. run scoreboard players set #c1t station 0
execute in interregne:donjon_2 run execute unless score #w1 station matches -2147483648.. run scoreboard players set #w1 station 0
execute in interregne:donjon_2 run execute unless score #w3 station matches -2147483648.. run scoreboard players set #w3 station 0
execute in interregne:donjon_2 run execute unless score #d station matches -2147483648.. run scoreboard players set #d station 0
execute in interregne:donjon_2 run execute unless score #dvu station matches -2147483648.. run scoreboard players set #dvu station 0
execute in interregne:donjon_2 run execute unless score #lg station matches -2147483648.. run scoreboard players set #lg station 0
execute in interregne:donjon_2 run execute unless score #boss station matches -2147483648.. run scoreboard players set #boss station 0
execute in interregne:donjon_2 run execute unless score #rvn station matches -2147483648.. run scoreboard players set #rvn station 0
execute in interregne:donjon_2 run execute unless score #sm station matches -2147483648.. run scoreboard players set #sm station 0
execute in interregne:donjon_2 run execute unless score #rca station matches -2147483648.. run scoreboard players set #rca station 0
execute in interregne:donjon_2 run execute unless score #rcb station matches -2147483648.. run scoreboard players set #rcb station 0
execute in interregne:donjon_2 run execute unless score #rcc station matches -2147483648.. run scoreboard players set #rcc station 0
execute in interregne:donjon_2 run execute unless score #v1 station matches -2147483648.. run scoreboard players set #v1 station 0
execute in interregne:donjon_2 run execute unless score #v2 station matches -2147483648.. run scoreboard players set #v2 station 0
execute in interregne:donjon_2 run execute unless score #v3 station matches -2147483648.. run scoreboard players set #v3 station 0
execute in interregne:donjon_2 run execute unless score #temoins station matches -2147483648.. run scoreboard players set #temoins station 0
execute in interregne:donjon_2 run execute unless score #emb station matches -2147483648.. run scoreboard players set #emb station 0
execute in interregne:donjon_2 run execute unless score #eau station matches -2147483648.. run scoreboard players set #eau station 0
execute in interregne:donjon_2 run execute unless score #tic station matches -2147483648.. run scoreboard players set #tic station 0
execute in interregne:donjon_2 run execute unless score #obj station matches -2147483648.. run scoreboard players set #obj station 0
execute in interregne:donjon_2 run execute unless score #vest station matches -2147483648.. run scoreboard players set #vest station 0
execute in interregne:donjon_2 run execute unless score #cape station matches -2147483648.. run scoreboard players set #cape station 0
execute in interregne:donjon_2 run execute unless score #sasp station matches -2147483648.. run scoreboard players set #sasp station 0
execute in interregne:donjon_2 run execute unless score #dep station matches -2147483648.. run scoreboard players set #dep station 0
execute in interregne:donjon_2 run execute unless score #sclev station matches -2147483648.. run scoreboard players set #sclev station 0
execute in interregne:donjon_2 run execute unless score #attente station matches -2147483648.. run scoreboard players set #attente station 0
execute in interregne:donjon_2 run execute unless score #etape station matches -2147483648.. run scoreboard players set #etape station 0
execute in interregne:donjon_2 run execute unless score #calme station matches -2147483648.. run scoreboard players set #calme station 0
execute in interregne:donjon_2 run execute unless score #q1 station matches -2147483648.. run scoreboard players set #q1 station 0
execute in interregne:donjon_2 run execute unless score #q2 station matches -2147483648.. run scoreboard players set #q2 station 0
execute in interregne:donjon_2 run execute unless score #q3 station matches -2147483648.. run scoreboard players set #q3 station 0
execute in interregne:donjon_2 run execute unless score #q4 station matches -2147483648.. run scoreboard players set #q4 station 0
execute in interregne:donjon_2 run execute unless score #q5 station matches -2147483648.. run scoreboard players set #q5 station 0
execute in interregne:donjon_2 run execute unless score #q6 station matches -2147483648.. run scoreboard players set #q6 station 0
execute in interregne:donjon_2 run execute unless score #q7 station matches -2147483648.. run scoreboard players set #q7 station 0
execute in interregne:donjon_2 run execute unless score #q8 station matches -2147483648.. run scoreboard players set #q8 station 0
execute in interregne:donjon_2 run execute unless score #q9 station matches -2147483648.. run scoreboard players set #q9 station 0
execute in interregne:donjon_2 run execute unless score #q10 station matches -2147483648.. run scoreboard players set #q10 station 0
execute in interregne:donjon_2 run execute unless score #q11 station matches -2147483648.. run scoreboard players set #q11 station 0
execute in interregne:donjon_2 run execute unless score #q12 station matches -2147483648.. run scoreboard players set #q12 station 0
execute in interregne:donjon_2 run execute unless score #q13 station matches -2147483648.. run scoreboard players set #q13 station 0
execute in interregne:donjon_2 run execute unless score #q14 station matches -2147483648.. run scoreboard players set #q14 station 0
execute in interregne:donjon_2 run execute unless score #q15 station matches -2147483648.. run scoreboard players set #q15 station 0
execute in interregne:donjon_2 run execute unless score #q16 station matches -2147483648.. run scoreboard players set #q16 station 0
execute in interregne:donjon_2 run execute unless score #lance station matches -2147483648.. run scoreboard players set #lance station 0
execute in interregne:donjon_2 run bossbar set atelier:station_chrono name ""
execute in interregne:donjon_2 run function atelier:station_a3_sortir_lits
execute in interregne:donjon_2 run function atelier:station_coffres_convertir
execute in interregne:donjon_2 run scoreboard objectives add butin dummy
# [interregne] La version que le mod apporte
execute in interregne:donjon_2 run scoreboard objectives add interregne_donjons dummy
execute in interregne:donjon_2 run scoreboard players set #donjon_2_version interregne_donjons 1874844316
