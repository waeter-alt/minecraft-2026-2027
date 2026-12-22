# [claude-build] Un clic droit sur le bloc musical 1 : on remet sa note ; si la melodie est finie et l'enigme pas resolue, on compte le coup.
execute in interregne:donjon_1 run setblock 3 14 -37 minecraft:note_block[instrument=bell,note=5,powered=false]
execute in interregne:donjon_1 run execute positioned 3 14 -37 run particle minecraft:note ~ ~1.2 ~ 0.2 0.2 0.2 1 3
execute in interregne:donjon_1 run execute if score #mt suspendu matches 0 if score #mok suspendu matches 0 run function atelier:suspendu_mus_joue1
