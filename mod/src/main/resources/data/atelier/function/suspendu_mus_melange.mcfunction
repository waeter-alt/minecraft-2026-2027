# [claude-build] Tire au hasard l'ordre des 5 blocs de la melodie (#m1 a #m5 : quel bloc joue la 1re, 2e... note).
execute in interregne:donjon_1 run scoreboard players set #m1 suspendu 1
execute in interregne:donjon_1 run scoreboard players set #m2 suspendu 2
execute in interregne:donjon_1 run scoreboard players set #m3 suspendu 3
execute in interregne:donjon_1 run scoreboard players set #m4 suspendu 4
execute in interregne:donjon_1 run scoreboard players set #m5 suspendu 5
execute in interregne:donjon_1 run execute store result score #r suspendu run random value 1..5
execute in interregne:donjon_1 run execute if score #r suspendu matches 1 run scoreboard players operation #m5 suspendu >< #m1 suspendu
execute in interregne:donjon_1 run execute if score #r suspendu matches 2 run scoreboard players operation #m5 suspendu >< #m2 suspendu
execute in interregne:donjon_1 run execute if score #r suspendu matches 3 run scoreboard players operation #m5 suspendu >< #m3 suspendu
execute in interregne:donjon_1 run execute if score #r suspendu matches 4 run scoreboard players operation #m5 suspendu >< #m4 suspendu
execute in interregne:donjon_1 run execute store result score #r suspendu run random value 1..4
execute in interregne:donjon_1 run execute if score #r suspendu matches 1 run scoreboard players operation #m4 suspendu >< #m1 suspendu
execute in interregne:donjon_1 run execute if score #r suspendu matches 2 run scoreboard players operation #m4 suspendu >< #m2 suspendu
execute in interregne:donjon_1 run execute if score #r suspendu matches 3 run scoreboard players operation #m4 suspendu >< #m3 suspendu
execute in interregne:donjon_1 run execute store result score #r suspendu run random value 1..3
execute in interregne:donjon_1 run execute if score #r suspendu matches 1 run scoreboard players operation #m3 suspendu >< #m1 suspendu
execute in interregne:donjon_1 run execute if score #r suspendu matches 2 run scoreboard players operation #m3 suspendu >< #m2 suspendu
execute in interregne:donjon_1 run execute store result score #r suspendu run random value 1..2
execute in interregne:donjon_1 run execute if score #r suspendu matches 1 run scoreboard players operation #m2 suspendu >< #m1 suspendu
