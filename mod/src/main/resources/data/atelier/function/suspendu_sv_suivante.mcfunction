# [claude-build] La salle est videe (ou le combat commence) : la vague suivante s'annonce puis arrive ; apres la 3e, la cle jaune.
execute in interregne:donjon_1 run scoreboard players add #vague suspendu 1
execute in interregne:donjon_1 run scoreboard players set #vpret suspendu 0
execute in interregne:donjon_1 run execute if score #vague suspendu matches 1 positioned -30 30 3 run title @a[distance=..30] actionbar {"text":"Vague 1 sur 3","color":"gold"}
execute in interregne:donjon_1 run execute if score #vague suspendu matches 2 positioned -30 30 3 run title @a[distance=..30] actionbar {"text":"Vague 2 sur 3","color":"gold"}
execute in interregne:donjon_1 run execute if score #vague suspendu matches 3 positioned -30 30 3 run title @a[distance=..30] actionbar {"text":"Vague 3 sur 3","color":"gold"}
execute in interregne:donjon_1 run execute if score #vague suspendu matches 1 run schedule function atelier:suspendu_sv_vague_1 60t
execute in interregne:donjon_1 run execute if score #vague suspendu matches 2 run schedule function atelier:suspendu_sv_vague_2 60t
execute in interregne:donjon_1 run execute if score #vague suspendu matches 3 run schedule function atelier:suspendu_sv_vague_3 60t
execute in interregne:donjon_1 run execute if score #vague suspendu matches 1..3 positioned -30 30 3 run playsound minecraft:entity.ravager.roar master @a[distance=..40] ~ ~ ~ 1 1.8
execute in interregne:donjon_1 run execute if score #vague suspendu matches 4 run function atelier:suspendu_sv_fin
