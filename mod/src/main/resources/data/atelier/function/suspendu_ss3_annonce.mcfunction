# [claude-build] Un joueur est arrive sur la plateforme de depart de la salle du boss : une cinematique montre le Gardien des Racines qui sort de la lave (ou il apparait apres 5 s si une autre cinematique est en cours). Une seule fois, sans texte.
execute in interregne:donjon_1 run scoreboard players set #boss suspendu 1
execute in interregne:donjon_1 run scoreboard players operation #libre cine_d1 = #t cine_d1
execute in interregne:donjon_1 run execute if score #libre cine_d1 matches 0 run function atelier:suspendu_cine_debut_gardien
execute in interregne:donjon_1 run execute unless score #libre cine_d1 matches 0 run schedule function atelier:suspendu_ss3_invoque 100t
