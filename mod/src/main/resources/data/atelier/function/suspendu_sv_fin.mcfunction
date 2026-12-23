# [claude-build] Les 3 vagues sont vaincues : le coffre de la cle jaune apparait au centre (on repart d'une case vide).
execute in interregne:donjon_1 run scoreboard players set #sv suspendu 2
execute in interregne:donjon_1 run bossbar remove atelier:suspendu_sv
execute in interregne:donjon_1 run scoreboard players operation #libre cine_d1 = #t cine_d1
execute in interregne:donjon_1 run execute if score #libre cine_d1 matches 0 run function atelier:suspendu_cine_debut_verte
execute in interregne:donjon_1 run execute unless score #libre cine_d1 matches 0 run function atelier:suspendu_sv_coffre
