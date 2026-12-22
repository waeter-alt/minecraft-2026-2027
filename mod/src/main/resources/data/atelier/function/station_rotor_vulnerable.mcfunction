# [claude-build] Les quatre cristaux sont brises : le Scaphandrier n'est plus protege.
execute in interregne:donjon_2 run scoreboard players set #rvn station 1
execute in interregne:donjon_2 run effect clear @e[distance=0..,tag=station_rotor] minecraft:resistance
execute in interregne:donjon_2 run effect give @e[distance=0..,tag=station_rotor] minecraft:glowing 40 0 true
execute in interregne:donjon_2 run execute as @e[distance=0..,tag=station_rotor] at @s run playsound minecraft:block.beacon.deactivate hostile @a[distance=..60] ~ ~ ~ 3 0.7
execute in interregne:donjon_2 run execute as @e[distance=0..,tag=station_rotor] at @s run particle minecraft:explosion ~ ~1 ~ 0.4 0.6 0.4 0.1 6
