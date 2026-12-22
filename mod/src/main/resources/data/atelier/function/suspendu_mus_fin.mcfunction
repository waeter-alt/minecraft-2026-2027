# [claude-build] La melodie est rejouee en entier : l'enigme est resolue, toutes les lampes s'allument et le coffre de la cle jaune apparait (on repart d'une case vide, setblock viderait un coffre deja la).
execute in interregne:donjon_1 run scoreboard players set #mok suspendu 1
execute in interregne:donjon_1 run setblock 3 16 -37 minecraft:sea_lantern
execute in interregne:donjon_1 run setblock 3 16 -35 minecraft:sea_lantern
execute in interregne:donjon_1 run setblock 3 16 -33 minecraft:sea_lantern
execute in interregne:donjon_1 run setblock 3 16 -31 minecraft:sea_lantern
execute in interregne:donjon_1 run setblock 3 16 -29 minecraft:sea_lantern
execute in interregne:donjon_1 run execute positioned 3 14 -40 run playsound minecraft:block.note_block.chime master @a[distance=..40] ~ ~ ~ 2 1.5
execute in interregne:donjon_1 run execute positioned 3 14 -40 run playsound minecraft:entity.player.levelup master @a[distance=..40] ~ ~ ~ 1 1
execute in interregne:donjon_1 run scoreboard players operation #libre cine_d1 = #t cine_d1
execute in interregne:donjon_1 run execute if score #libre cine_d1 matches 0 run function atelier:suspendu_cine_debut_musique
execute in interregne:donjon_1 run execute unless score #libre cine_d1 matches 0 run function atelier:suspendu_mus_coffre
