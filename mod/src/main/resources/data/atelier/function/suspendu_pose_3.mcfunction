# [claude-build] Decharge le gabarit et annonce.
execute in interregne:donjon_1 run forceload remove -74 -86 93 121
execute in interregne:donjon_1 run forceload remove 94 -86 261 121
execute in interregne:donjon_1 run tellraw @a[distance=0..] [{"text":"Le Donjon Suspendu est prêt. Entrée : ","color":"green"},{"text":"[/tp @s 0 30 0 0 0]","color":"aqua","underlined":true,"clickEvent":{"action":"run_command","value":"/tp @s 0 30 0 0 0"},"hoverEvent":{"action":"show_text","contents":"Cliquer pour y aller"}}]
execute in interregne:donjon_1 run scoreboard players set #donjon_1 interregne_donjons 835392047
