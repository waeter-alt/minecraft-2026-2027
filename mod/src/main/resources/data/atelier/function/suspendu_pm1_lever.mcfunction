# [claude-build] La porte m1 se leve : l'entite donjon:porte_donjon joue son ouverture (le sceau s'illumine, la dalle monte), les barrieres invisibles s'en vont.
execute in interregne:donjon_1 run execute as @e[distance=0..,type=donjon:porte_donjon,tag=portem1] run data merge entity @s {Ouverte:1b}
execute in interregne:donjon_1 run fill 2 2 -10 12 9 -9 minecraft:air replace minecraft:barrier
execute in interregne:donjon_1 run playsound minecraft:block.piston.extend master @a[distance=0..] 7 4 -10 3 0.4
execute in interregne:donjon_1 run schedule function atelier:suspendu_pm1_glisse 2t
execute in interregne:donjon_1 run tellraw @a[distance=0..] {"text":"La porte bleue se lève.","color":"gray"}
