# [claude-build] Le levier 2 est tire : une cinematique montre son pilier qui monte de la fosse (ou sa chaine qui descend du plafond) puis son ancrage (ou tout apparait tout de suite si une autre cinematique est en cours).
execute in interregne:donjon_1 run scoreboard players set #l2 suspendu 1
execute in interregne:donjon_1 run execute positioned 62 -16 -16 run playsound minecraft:block.beacon.activate master @a[distance=..40] ~ ~ ~ 1 1.4
execute in interregne:donjon_1 run scoreboard players operation #libre cine_d1 = #t cine_d1
execute in interregne:donjon_1 run execute if score #libre cine_d1 matches 0 run function atelier:suspendu_cine_debut_levier2
execute in interregne:donjon_1 run execute unless score #libre cine_d1 matches 0 run function atelier:suspendu_ss2_l2_tout
