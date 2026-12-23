# [claude-build] Chaque tick : pose de la salle verte (une fois), porte verte, vagues.
execute in interregne:donjon_1 run execute unless score #verte2 suspendu matches 1.. run function atelier:suspendu_sv_charger
execute in interregne:donjon_1 run execute if score #verte2 suspendu matches 1 if loaded -50 29 -22 if loaded -5 29 -22 if loaded -50 29 23 if loaded -5 29 23 run function atelier:suspendu_sv_pose
execute in interregne:donjon_1 run execute if score #p4 suspendu matches 0 positioned -7.5 31 -18.5 as @a[gamemode=!spectator,distance=..5] if items entity @s weapon.mainhand donjon:cle_verte run function atelier:suspendu_ouvrir_p4
execute in interregne:donjon_1 run execute if score #sv suspendu matches 0 positioned -30 30 3 if entity @a[gamemode=!spectator,distance=..16] run function atelier:suspendu_sv_debut
execute in interregne:donjon_1 run execute if score #sv suspendu matches 1 if score #vpret suspendu matches 1 unless entity @e[distance=0..,tag=suspendu_sv] positioned -30 30 3 if entity @a[gamemode=!spectator,distance=..20] run function atelier:suspendu_sv_suivante
execute in interregne:donjon_1 run execute if score #sv suspendu matches 1 store result score #vreste suspendu if entity @e[distance=0..,tag=suspendu_sv]
execute in interregne:donjon_1 run execute if score #sv suspendu matches 1 store result bossbar atelier:suspendu_sv value run scoreboard players get #vreste suspendu
execute in interregne:donjon_1 run execute if score #sv suspendu matches 1 if score #vpret suspendu matches 1 run bossbar set atelier:suspendu_sv name [{"text":"Vague ","color":"red"},{"score":{"name":"#vague","objective":"suspendu"}},{"text":" sur 3 — "},{"score":{"name":"#vreste","objective":"suspendu"}},{"text":" monstres restants"}]
execute in interregne:donjon_1 run execute if score #sv suspendu matches 1 if score #vpret suspendu matches 0 run bossbar set atelier:suspendu_sv name [{"text":"La vague ","color":"red"},{"score":{"name":"#vague","objective":"suspendu"}},{"text":" arrive…"}]
execute in interregne:donjon_1 run execute if score #sv suspendu matches 1 positioned -30 30 3 run bossbar set atelier:suspendu_sv players @a[distance=..24]
execute in interregne:donjon_1 run execute if score #sv suspendu matches 1 if score #vreste suspendu matches 1..3 run effect give @e[distance=0..,tag=suspendu_sv] minecraft:glowing 2 0 true
execute in interregne:donjon_1 run execute if score #sv suspendu matches 1 positioned -30 30 3 as @e[tag=suspendu_sv,distance=21..] run tp @s -30 30 3
