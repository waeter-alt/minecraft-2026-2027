# [claude-build] Decharge le gabarit et annonce.
execute in interregne:donjon_2 run forceload remove -120 -238 119 1
execute in interregne:donjon_2 run tellraw @a[distance=0..] [{"text":"La Station est prête. Entrée : ","color":"green"},{"text":"[/tp @s -1 47 0 0 0]","color":"aqua","underlined":true,"clickEvent":{"action":"run_command","value":"/tp @s -1 47 0 0 0"},"hoverEvent":{"action":"show_text","contents":"Cliquer pour y aller"}}]
execute in interregne:donjon_2 run scoreboard players set #donjon_2 interregne_donjons 1874844316
