# [claude-build] Chaque tick : les cinematiques, les valves et leurs traits de lumiere, l'embuscade, le Vestiaire, le levier du Sas, la mise en eau, le bruit du Drain.
execute in interregne:donjon_2 run execute if score #t cine_d2 matches 1.. run function atelier:station_cine_cadre
execute in interregne:donjon_2 run execute unless score #t cine_d2 matches 1.. as @a[distance=0..,tag=cine] run function atelier:station_cine_retour_joueur
execute in interregne:donjon_2 run execute if score #v1 station matches 0 if block -43 23 -58 donjon:valve_station[tournee=true] run function atelier:station_volant_1
execute in interregne:donjon_2 run execute if score #v2 station matches 0 if block 21 23 -50 donjon:valve_station[tournee=true] run function atelier:station_volant_2
execute in interregne:donjon_2 run execute if score #v3 station matches 0 if block 30 33 -60 donjon:valve_station[tournee=true] run function atelier:station_volant_3
execute in interregne:donjon_2 run execute as @e[distance=0..,type=minecraft:marker,tag=station_trait_1] at @s facing -60.5 29.5 -54.5 run function atelier:station_trait_1
execute in interregne:donjon_2 run execute as @e[distance=0..,type=minecraft:marker,tag=station_trait_2] at @s facing -60.5 29.5 -53.5 run function atelier:station_trait_2
execute in interregne:donjon_2 run execute as @e[distance=0..,type=minecraft:marker,tag=station_trait_3] at @s facing -60.5 29.5 -52.5 run function atelier:station_trait_3
execute in interregne:donjon_2 run scoreboard players add #obj station 1
execute in interregne:donjon_2 run execute if score #obj station matches 40.. run function atelier:station_objectif
execute in interregne:donjon_2 run execute if score #emb station matches 0 positioned -30 20 -68 if entity @a[gamemode=!spectator,dx=49,dy=2,dz=15] run function atelier:station_embuscade
execute in interregne:donjon_2 run execute if score #emb station matches 1 unless entity @e[distance=0..,tag=station_emb] run function atelier:station_embuscade_fin
execute in interregne:donjon_2 run execute if score #vest station matches 0 if score #temoins station matches 3 positioned -106 23 -75 if entity @a[gamemode=!spectator,dx=41,dy=2,dz=43] run function atelier:station_vestiaire_entree
execute in interregne:donjon_2 run execute if score #cape station matches 0 if loaded -92 23 -44 if block -92 23 -44 donjon:casier unless data block -92 23 -44 NeoForgeData.par_joueur run data merge block -92 23 -44 {NeoForgeData:{par_joueur:"station"}}
execute in interregne:donjon_2 run execute if score #vest station matches 1 if score #cape station matches 0 if data block -92 23 -44 NeoForgeData.par_joueur_pris[0] store result score #tour station run data get block -92 23 -44 NeoForgeData.par_joueur_tour
execute in interregne:donjon_2 run execute if score #vest station matches 1 if score #cape station matches 0 if data block -92 23 -44 NeoForgeData.par_joueur_pris[0] unless score #tour station < station butin run function atelier:station_cape_prise
execute in interregne:donjon_2 run execute if score #vest station matches 1 if score #cape station matches 0 unless data block -92 23 -44 Items[{id:"donjon:cape_lestee"}] run function atelier:station_cape_prise
execute in interregne:donjon_2 run execute if score #sclev station matches 1 positioned -91.5 23.5 -43.5 if entity @a[tag=donjon_trouvaille,distance=..8] run schedule function atelier:station_scene_levier_sas 20t
execute in interregne:donjon_2 run execute if score #cape station matches 1 if score #sasp station matches 0 if block -65 24 -51 donjon:levier_station[powered=true] run function atelier:station_levier_sas
execute in interregne:donjon_2 run execute if score #eau station matches 0 positioned -35 -31 -178 if entity @a[gamemode=!spectator,dx=70,dy=64,dz=70] run function atelier:station_mise_en_eau
execute in interregne:donjon_2 run execute if score #dep station matches 0 positioned -5 23 -34 if entity @a[gamemode=!spectator,dx=9,dy=2,dz=8] run function atelier:station_scene_depart
execute in interregne:donjon_2 run execute if score #attente station matches 1.. unless score #t cine_d2 matches 1.. run function atelier:station_attente
execute in interregne:donjon_2 run execute if score #etape station matches 1.. run scoreboard players add #calme station 1
execute in interregne:donjon_2 run execute if score #calme station matches 3600.. unless score #t cine_d2 matches 1.. run function atelier:station_rejoue
execute in interregne:donjon_2 run execute if loaded -68 0 -188 if block -68 0 -188 donjon:coffre_station unless data block -68 0 -188 NeoForgeData.butin run data merge block -68 0 -188 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded -20 -61 -118 if block -20 -61 -118 donjon:coffre_station unless data block -20 -61 -118 NeoForgeData.butin run data merge block -20 -61 -118 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded -5 -61 -146 if block -5 -61 -146 donjon:coffre_station unless data block -5 -61 -146 NeoForgeData.butin run data merge block -5 -61 -146 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded -5 -61 -140 if block -5 -61 -140 donjon:coffre_station unless data block -5 -61 -140 NeoForgeData.butin run data merge block -5 -61 -140 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded -5 20 -60 if block -5 20 -60 donjon:coffre_station unless data block -5 20 -60 NeoForgeData.butin run data merge block -5 20 -60 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 0 -61 -149 if block 0 -61 -149 donjon:coffre_station unless data block 0 -61 -149 NeoForgeData.butin run data merge block 0 -61 -149 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 0 -61 -137 if block 0 -61 -137 donjon:coffre_station unless data block 0 -61 -137 NeoForgeData.butin run data merge block 0 -61 -137 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 0 -35 -83 if block 0 -35 -83 donjon:coffre_station unless data block 0 -35 -83 NeoForgeData.butin run data merge block 0 -35 -83 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 3 1 -206 if block 3 1 -206 donjon:coffre_station unless data block 3 1 -206 NeoForgeData.butin run data merge block 3 1 -206 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 3 1 -204 if block 3 1 -204 donjon:coffre_station unless data block 3 1 -204 NeoForgeData.butin run data merge block 3 1 -204 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 3 1 -202 if block 3 1 -202 donjon:coffre_station unless data block 3 1 -202 NeoForgeData.butin run data merge block 3 1 -202 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 5 -61 -146 if block 5 -61 -146 donjon:coffre_station unless data block 5 -61 -146 NeoForgeData.butin run data merge block 5 -61 -146 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 5 -61 -140 if block 5 -61 -140 donjon:coffre_station unless data block 5 -61 -140 NeoForgeData.butin run data merge block 5 -61 -140 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 6 24 -235 if block 6 24 -235 donjon:coffre_station unless data block 6 24 -235 NeoForgeData.butin run data merge block 6 24 -235 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if loaded 83 2 -152 if block 83 2 -152 donjon:coffre_station unless data block 83 2 -152 NeoForgeData.butin run data merge block 83 2 -152 {NeoForgeData:{butin:"station"}}
execute in interregne:donjon_2 run execute if score #niv station matches 1.. if score #pA station matches 0 positioned -105 0 -215 run particle minecraft:end_rod ~0.5 ~1.5 ~0.5 0.15 2 0.15 0.01 3 force @a[distance=..96]
execute in interregne:donjon_2 run execute if score #niv station matches 1.. if score #pB station matches 0 positioned 106 2 -142 run particle minecraft:end_rod ~0.5 ~1.5 ~0.5 0.15 2 0.15 0.01 3 force @a[distance=..96]
execute in interregne:donjon_2 run execute if score #niv station matches 1.. if score #pC station matches 0 positioned 0 24 -232 run particle minecraft:end_rod ~0.5 ~1.5 ~0.5 0.15 2 0.15 0.01 3 force @a[distance=..96]
execute in interregne:donjon_2 run execute if score #a3 station matches 0 positioned -98 -1 -235 if entity @a[dx=54,dy=13,dz=39,gamemode=!spectator] run function atelier:station_a3_monstres
execute in interregne:donjon_2 run execute if score #a4 station matches 0 positioned -118 -1 -226 if entity @a[dx=18,dy=11,dz=22,gamemode=!spectator] run function atelier:station_a4_monstres
execute in interregne:donjon_2 run execute if score #gA station matches 0 positioned -45 2 -195 if entity @a[dx=2,dy=2,dz=48,gamemode=!spectator] run function atelier:station_galerie_a_monstres
execute in interregne:donjon_2 run execute if score #pA station matches 0 if block -105 0 -215 donjon:valve_station[tournee=true] run function atelier:station_pompe_a
execute in interregne:donjon_2 run execute if score #b2 station matches 0 positioned 69 -22 -168 if entity @a[dx=39,dy=10,dz=51,gamemode=!spectator] run function atelier:station_b2_monstres
execute in interregne:donjon_2 run execute if score #b3 station matches 0 positioned 69 -4 -168 if entity @a[dx=39,dy=14,dz=51,gamemode=!spectator] run function atelier:station_b3_monstres
execute in interregne:donjon_2 run execute if score #cB station matches 0 positioned 41 -31 -145 if entity @a[dx=27,dy=13,dz=4,gamemode=!spectator] run function atelier:station_collecteur_b_monstres
execute in interregne:donjon_2 run execute if score #pl1 station matches 0 if block 80 -22 -143 donjon:plaque_station[active=true] run function atelier:station_b_plaque_1
execute in interregne:donjon_2 run execute if score #pl2 station matches 0 if block 92 -22 -158 donjon:plaque_station[active=true] run function atelier:station_b_plaque_2
execute in interregne:donjon_2 run execute if score #pl3 station matches 0 if block 102 -22 -128 donjon:plaque_station[active=true] run function atelier:station_b_plaque_3
execute in interregne:donjon_2 run execute if score #pl1 station matches 0 positioned 92 -20 -156 if entity @a[distance=..20] run particle minecraft:bubble_column_up ~ ~ ~ 1 2 0.2 0.3 6
execute in interregne:donjon_2 run execute if score #pl2 station matches 0 positioned 102 -20 -130 if entity @a[distance=..20] run particle minecraft:bubble_column_up ~ ~ ~ 1 2 0.2 0.3 6
execute in interregne:donjon_2 run execute if score #b3 station matches 1.. run scoreboard players add #vap station 1
execute in interregne:donjon_2 run execute if score #vap station matches 80.. run scoreboard players set #vap station 0
execute in interregne:donjon_2 run execute if score #b3 station matches 1.. if score #vap station matches 0..19 positioned 86 2 -142 run particle minecraft:cloud ~ ~0.5 ~ 1.8 1 1 0.02 12
execute in interregne:donjon_2 run execute if score #vap station matches 0 positioned 86 2 -142 run playsound minecraft:block.fire.extinguish master @a[distance=..30] ~ ~ ~ 1.5 0.6
execute in interregne:donjon_2 run execute if score #vap station matches 5 positioned 85 2 -143 as @a[dx=3,dy=1,dz=2,gamemode=!spectator] run damage @s 2 minecraft:hot_floor
execute in interregne:donjon_2 run execute if score #vap station matches 15 positioned 85 2 -143 as @a[dx=3,dy=1,dz=2,gamemode=!spectator] run damage @s 2 minecraft:hot_floor
execute in interregne:donjon_2 run execute if score #b3 station matches 1.. if score #vap station matches 0..19 positioned 96 2 -142 run particle minecraft:cloud ~ ~0.5 ~ 1.3 1 1 0.02 12
execute in interregne:donjon_2 run execute if score #vap station matches 0 positioned 96 2 -142 run playsound minecraft:block.fire.extinguish master @a[distance=..30] ~ ~ ~ 1.5 0.6
execute in interregne:donjon_2 run execute if score #vap station matches 5 positioned 95 2 -143 as @a[dx=2,dy=1,dz=2,gamemode=!spectator] run damage @s 2 minecraft:hot_floor
execute in interregne:donjon_2 run execute if score #vap station matches 15 positioned 95 2 -143 as @a[dx=2,dy=1,dz=2,gamemode=!spectator] run damage @s 2 minecraft:hot_floor
execute in interregne:donjon_2 run execute if score #pB station matches 0 if block 106 2 -142 donjon:valve_station[tournee=true] run function atelier:station_pompe_b
execute in interregne:donjon_2 run execute if score #w1 station matches 0 positioned -18 -13 -222 if entity @a[dx=36,dy=12,dz=36,gamemode=!spectator] run function atelier:station_c1_monstres
execute in interregne:donjon_2 run execute if score #w3 station matches 0 positioned -18 15 -222 if entity @a[dx=36,dy=8,dz=36,gamemode=!spectator] run function atelier:station_c3_monstres
execute in interregne:donjon_2 run execute if score #g1 station matches 0 if score #c1a station matches 0 if block -15 -14 -204 donjon:valve_station[tournee=true] run function atelier:station_c_v1a
execute in interregne:donjon_2 run execute if score #g1 station matches 0 if score #c1a station matches 1 positioned -15 -14 -204 run particle minecraft:end_rod ~0.5 ~1.3 ~0.5 0.1 0.3 0.1 0.01 1
execute in interregne:donjon_2 run execute if score #g1 station matches 0 if score #c1b station matches 0 if block 15 -14 -204 donjon:valve_station[tournee=true] run function atelier:station_c_v1b
execute in interregne:donjon_2 run execute if score #g1 station matches 0 if score #c1b station matches 1 positioned 15 -14 -204 run particle minecraft:end_rod ~0.5 ~1.3 ~0.5 0.1 0.3 0.1 0.01 1
execute in interregne:donjon_2 run execute if score #g1 station matches 0 if score #c1t station matches 1.. run scoreboard players remove #c1t station 1
execute in interregne:donjon_2 run execute if score #g1 station matches 0 if score #c1t station matches 1.. run function atelier:station_c_chrono
execute in interregne:donjon_2 run execute if score #g1 station matches 0 if score #c1t station matches 0 if score #c1a station matches 1 run function atelier:station_c_v1_retombe
execute in interregne:donjon_2 run execute if score #g1 station matches 0 if score #c1t station matches 0 if score #c1b station matches 1 run function atelier:station_c_v1_retombe
execute in interregne:donjon_2 run execute if score #vc station matches 0 positioned -18 -14 -222 if entity @a[dx=36,dy=13,dz=36,gamemode=!spectator] run function atelier:station_c_arrivee
execute in interregne:donjon_2 run execute if score #rotor station matches 1 if score #g2 station matches 0 if score #sm station matches 0 positioned 0 7 -204 if entity @a[distance=..40] unless entity @e[distance=0..,tag=station_rotor] run function atelier:station_c_boss_mort
execute in interregne:donjon_2 run execute if score #rotor station matches 0 positioned -18 1 -222 if entity @a[dx=36,dy=12,dz=36,gamemode=!spectator] run function atelier:station_rotor_monstres
execute in interregne:donjon_2 run execute if score #rotor station matches 1 if score #rvn station matches 0 positioned 0 7 -204 if entity @a[distance=..40] unless entity @e[distance=0..,tag=station_rotor_cristal] run function atelier:station_rotor_vulnerable
execute in interregne:donjon_2 run execute if score #rotor station matches 1 if score #rvn station matches 0 as @e[distance=0..,tag=station_rotor] at @s run particle minecraft:enchanted_hit ~ ~1 ~ 0.5 0.9 0.5 0.1 3
execute in interregne:donjon_2 run execute if score #rotor station matches 1 if score #sm station matches 0 positioned 0 7 -204 if entity @a[distance=..40] if entity @e[distance=0..,type=donjon:scaphandrier,tag=station_rotor,limit=1] run function atelier:station_rotor_barre
execute in interregne:donjon_2 run execute positioned 0 7 -204 unless entity @a[distance=..40] run bossbar set atelier:station_scaph visible false
execute in interregne:donjon_2 run execute as @e[distance=0..,type=minecraft:elder_guardian,tag=station_rotor] at @s run function atelier:station_rotor_remplacer
execute in interregne:donjon_2 run execute if score #pC station matches 0 if block 0 24 -232 donjon:valve_station[tournee=true] run function atelier:station_pompe_c
execute in interregne:donjon_2 run execute if score #pA station matches 1 if score #rca station matches 0 if score #niv station matches 1..58 run function atelier:station_raccourci_a
execute in interregne:donjon_2 run execute if score #pB station matches 1 if score #rcb station matches 0 if score #niv station matches 1..58 run function atelier:station_raccourci_b
execute in interregne:donjon_2 run execute if score #pC station matches 1 if score #rcc station matches 0 if score #niv station matches 1..58 run function atelier:station_raccourci_c
execute in interregne:donjon_2 run execute if score #d station matches 1 if score #dvu station matches 0 positioned 20 -31 -166 run particle minecraft:end_rod ~0.5 ~1 ~0.5 0.3 5 0.3 0.02 6 force @a[distance=..120]
execute in interregne:donjon_2 run execute if score #d station matches 1 if score #dvu station matches 0 positioned 20 -31 -166 if entity @a[distance=..5,gamemode=!spectator] run scoreboard players set #dvu station 1
execute in interregne:donjon_2 run execute if score #chD station matches 0 positioned 32 -31 -199 if entity @a[dx=16,dy=27,dz=16,gamemode=!spectator] run function atelier:station_rampe_d_monstres
execute in interregne:donjon_2 run execute if score #vp station matches 0 positioned 27 23 -192 if entity @a[distance=..5,gamemode=!spectator] run function atelier:station_poste_arrivee
execute in interregne:donjon_2 run execute if score #lg station matches 0 if block 27 23 -192 donjon:levier_station[powered=true] run function atelier:station_levier_general
execute in interregne:donjon_2 run execute if score #lg station matches 1 positioned 0 -20 -143 run particle minecraft:bubble_column_up ~ ~-4 ~ 4 4 4 0.3 20
execute in interregne:donjon_2 run execute if score #vg station matches 1..3 run function atelier:station_vagues_tick
execute in interregne:donjon_2 run execute if score #vg station matches 1..3 unless entity @a[x=25,y=16,z=-202,dx=34,dy=14,dz=20,gamemode=!spectator] unless entity @a[x=26,y=23,z=-181,dx=2,dy=5,dz=9,gamemode=!spectator] unless entity @a[x=24,y=23,z=-174,dx=1,dy=5,dz=2,gamemode=!spectator] run function atelier:station_vagues_echec
execute in interregne:donjon_2 run execute if score #boss station matches 0 positioned -44 -61 -187 if entity @a[dx=88,dy=23,dz=88,gamemode=!spectator] run function atelier:station_boss_debut
execute in interregne:donjon_2 run execute if score #boss station matches 1 positioned -44 -61 -187 if entity @a[dx=88,dy=23,dz=88] unless entity @e[distance=0..,tag=station_boss] run function atelier:station_boss_vaincu
execute in interregne:donjon_2 run execute if score #boss station matches 2 positioned 0 -35 -89 if entity @a[distance=..10] run function atelier:station_victoire
execute in interregne:donjon_2 run execute if score #boss station matches 2.. positioned 0 -35 -86 run particle minecraft:end_rod ~0.5 ~0.5 ~0.5 0.8 1 0.8 0.01 3
execute in interregne:donjon_2 run execute if score #boss station matches 2.. positioned -1 -35 -87 as @a[dx=2,dy=1,dz=2,gamemode=!spectator] run function atelier:station_sortie
execute in interregne:donjon_2 run execute if score #att_pA station matches 1 run function atelier:station_pompe_a_reveil
execute in interregne:donjon_2 run execute if score #att_col station matches 1 run function atelier:station_b_ouvrir_3_reveil
execute in interregne:donjon_2 run execute if score #att_pB station matches 1 run function atelier:station_pompe_b_reveil
execute in interregne:donjon_2 run execute if score #att_t1 station matches 1 run function atelier:station_c_trappe_1_reveil
execute in interregne:donjon_2 run execute if score #att_pC station matches 1 run function atelier:station_pompe_c_reveil
