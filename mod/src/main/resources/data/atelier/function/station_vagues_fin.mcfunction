# [claude-build] Les trois vagues sont finies : la grille remonte, le levier agit enfin (porte du Poste, bonde : le raccourci).
execute in interregne:donjon_2 run scoreboard players set #vg station 4
execute in interregne:donjon_2 run fill 31 23 -202 31 30 -182 minecraft:air replace donjon:vanne_station
execute in interregne:donjon_2 run bossbar set atelier:station_vagues visible false
execute in interregne:donjon_2 run playsound minecraft:ui.toast.challenge_complete master @a[distance=0..] 27 24 -188 1 1
execute in interregne:donjon_2 run function atelier:station_levier_general
