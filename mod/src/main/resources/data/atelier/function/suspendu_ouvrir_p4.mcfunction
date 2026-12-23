# [claude-build] Ouvre la porte 4 (verte) avec la cle verte : la dalle monte, les barrieres s'en vont.
execute in interregne:donjon_1 run clear @s donjon:cle_verte 1
execute in interregne:donjon_1 run scoreboard players set #p4 suspendu 1
execute in interregne:donjon_1 run execute as @e[distance=0..,type=donjon:porte_donjon,tag=porte4] run data merge entity @s {Ouverte:1b}
execute in interregne:donjon_1 run fill -10 30 -21 -6 37 -17 minecraft:air replace minecraft:barrier
execute in interregne:donjon_1 run playsound minecraft:block.piston.extend master @a[distance=0..] -7.5 32 -18.5 3 0.4
execute in interregne:donjon_1 run schedule function atelier:suspendu_p4_glisse 2t
execute in interregne:donjon_1 run tellraw @a[distance=0..] {"text":"La porte verte se lève.","color":"gray"}
