# [claude-build] Le levier 5 est tire : une cinematique montre les ancrages qui apparaissent un a un vers l'ile de la cle, puis le coffre de la cle de la derniere porte (ou tout apparait tout de suite si une autre cinematique est en cours).
execute in interregne:donjon_1 run scoreboard players set #l5 suspendu 1
execute in interregne:donjon_1 run execute positioned 27 -17 100 run playsound minecraft:block.beacon.activate master @a[distance=..40] ~ ~ ~ 1 1.4
execute in interregne:donjon_1 run scoreboard players operation #libre cine_d1 = #t cine_d1
execute in interregne:donjon_1 run execute if score #libre cine_d1 matches 0 run function atelier:suspendu_cine_debut_cle
execute in interregne:donjon_1 run execute unless score #libre cine_d1 matches 0 run function atelier:suspendu_ss2_cle_tout
