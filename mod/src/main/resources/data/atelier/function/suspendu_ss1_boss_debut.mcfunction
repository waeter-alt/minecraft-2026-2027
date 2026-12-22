# [claude-build] Un joueur s'approche du mini-boss de la grande salle : le Rodeur des Racines sort de la mousse et une cinematique le presente (gros plan, carte de nom) ; si une autre cinematique joue, on attend qu'elle finisse. Une seule fois. Sa vie et ses degats : config du mod donjon (rodeur*).
execute in interregne:donjon_1 run execute unless score #t cine_d1 matches 0 run return 0
execute in interregne:donjon_1 run scoreboard players set #s4 suspendu 1
execute in interregne:donjon_1 run summon donjon:rodeur -30 -26 -30 {Tags:["suspendu_ss1m"],PersistenceRequired:1b,CustomName:'{"text":"Rôdeur des Racines","color":"red"}',CustomNameVisible:1b}
execute in interregne:donjon_1 run function atelier:suspendu_cine_debut_rodeur
