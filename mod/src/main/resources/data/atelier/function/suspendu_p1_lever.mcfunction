# [claude-build] La porte 1 se leve : l'entite donjon:porte_donjon joue son ouverture (le sceau s'illumine, la dalle monte), les barrieres invisibles s'en vont.
execute in interregne:donjon_1 run execute as @e[distance=0..,type=donjon:porte_donjon,tag=porte1] run data merge entity @s {Ouverte:1b}
execute in interregne:donjon_1 run fill 9 30 -43 13 37 -39 minecraft:air replace minecraft:barrier
execute in interregne:donjon_1 run playsound minecraft:block.piston.extend master @a[distance=0..] 11 32 -41 3 0.4
execute in interregne:donjon_1 run schedule function atelier:suspendu_p1_glisse 2t
execute in interregne:donjon_1 run tellraw @a[distance=0..] {"text":"La porte bleue se lève.","color":"gray"}
