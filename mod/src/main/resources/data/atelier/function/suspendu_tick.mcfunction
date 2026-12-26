# [claude-build] Chaque tick : les cinematiques, le combat de la salle 1 et les portes a cle.
execute in interregne:donjon_1 run execute if score #t cine_d1 matches 1.. run function atelier:suspendu_cine_cadre
execute in interregne:donjon_1 run execute unless score #t cine_d1 matches 1.. as @a[distance=0..,tag=cine] run function atelier:suspendu_cine_retour_joueur
execute in interregne:donjon_1 run execute if score #s1 suspendu matches 0 positioned 1 30 -30 if entity @a[gamemode=!spectator,distance=..13] run function atelier:suspendu_s1_debut
execute in interregne:donjon_1 run execute if score #s1 suspendu matches 1 if loaded -32 30 -64 if loaded -32 30 -48 if loaded -32 30 -32 if loaded -32 30 -16 if loaded -32 30 0 if loaded -32 30 16 if loaded -16 30 -64 if loaded -16 30 -48 if loaded -16 30 -32 if loaded -16 30 -16 if loaded -16 30 0 if loaded -16 30 16 if loaded 0 30 -64 if loaded 0 30 -48 if loaded 0 30 -32 if loaded 0 30 -16 if loaded 0 30 0 if loaded 0 30 16 if loaded 16 30 -64 if loaded 16 30 -48 if loaded 16 30 -32 if loaded 16 30 -16 if loaded 16 30 0 if loaded 16 30 16 if loaded 32 30 -64 if loaded 32 30 -48 if loaded 32 30 -32 if loaded 32 30 -16 if loaded 32 30 0 if loaded 32 30 16 unless entity @e[distance=0..,type=donjon:sentinelle_racines,tag=suspendu_s1] run function atelier:suspendu_s1_fin
execute in interregne:donjon_1 run execute if score #p1 suspendu matches 0 positioned 11 32 -41 as @a[gamemode=!spectator,distance=..5] if items entity @s weapon.mainhand minecraft:tripwire_hook[minecraft:custom_name='"Clé bleu"'] run function atelier:suspendu_ouvrir_p1
execute in interregne:donjon_1 run execute if score #p2 suspendu matches 0 positioned -13 32 -42 as @a[gamemode=!spectator,distance=..5] if items entity @s weapon.mainhand minecraft:tripwire_hook[minecraft:custom_name='"Clé jaune"'] run function atelier:suspendu_ouvrir_p2
execute in interregne:donjon_1 run execute if score #p3 suspendu matches 0 positioned -2 32 -48 as @a[gamemode=!spectator,distance=..8] if items entity @s weapon.mainhand minecraft:tripwire_hook[minecraft:custom_name='"Clé rouge"'] run function atelier:suspendu_ouvrir_p3
execute in interregne:donjon_1 run execute if score #s2 suspendu matches 0 positioned 7 2 -3 if entity @a[gamemode=!spectator,distance=..9] run function atelier:suspendu_ss1_petite_debut
execute in interregne:donjon_1 run execute if score #s2 suspendu matches 1 if loaded 0 2 -48 if loaded 0 2 -32 if loaded 0 2 -16 if loaded 0 2 0 if loaded 16 2 -48 if loaded 16 2 -32 if loaded 16 2 -16 if loaded 16 2 0 if loaded 32 2 -48 if loaded 32 2 -32 if loaded 32 2 -16 if loaded 32 2 0 unless entity @e[distance=0..,tag=suspendu_ss1a] run function atelier:suspendu_ss1_petite_fin
execute in interregne:donjon_1 run execute if score #s3 suspendu matches 0 positioned 15 13 -35 if entity @a[gamemode=!spectator,distance=..14] run function atelier:suspendu_ss1_musicale_debut
execute in interregne:donjon_1 run execute if score #s3a suspendu matches 1.. run function atelier:suspendu_ss1_musicale_apparition
execute in interregne:donjon_1 run execute if score #s4 suspendu matches 0 positioned -30 -26 -30 if entity @a[gamemode=!spectator,distance=..22] run function atelier:suspendu_ss1_boss_debut
execute in interregne:donjon_1 run execute if score #s4 suspendu matches 1 if loaded -64 -26 -64 if loaded -64 -26 -48 if loaded -64 -26 -32 if loaded -64 -26 -16 if loaded -64 -26 0 if loaded -64 -26 16 if loaded -48 -26 -64 if loaded -48 -26 -48 if loaded -48 -26 -32 if loaded -48 -26 -16 if loaded -48 -26 0 if loaded -48 -26 16 if loaded -32 -26 -64 if loaded -32 -26 -48 if loaded -32 -26 -32 if loaded -32 -26 -16 if loaded -32 -26 0 if loaded -32 -26 16 if loaded -16 -26 -64 if loaded -16 -26 -48 if loaded -16 -26 -32 if loaded -16 -26 -16 if loaded -16 -26 0 if loaded -16 -26 16 if loaded 0 -26 -64 if loaded 0 -26 -48 if loaded 0 -26 -32 if loaded 0 -26 -16 if loaded 0 -26 0 if loaded 0 -26 16 unless entity @e[distance=0..,tag=suspendu_ss1m] run function atelier:suspendu_ss1_boss_fin
# [claude-build] pas de coffre du grappin tant que le Rodeur n'est pas vaincu, meme si la remise a zero a ete lancee de loin
execute in interregne:donjon_1 run execute unless score #s4 suspendu matches 2 if loaded -19 -5 14 if block -19 -5 14 donjon:coffre_racines run setblock -19 -5 14 minecraft:air
execute in interregne:donjon_1 run execute if score #s4 suspendu matches 2 if loaded -19 -5 14 if block -19 -5 14 donjon:coffre_racines if data block -19 -5 14 Items[{id:"donjon:grappin"}] unless data block -19 -5 14 NeoForgeData.par_joueur run data merge block -19 -5 14 {NeoForgeData:{par_joueur:"suspendu"}}
execute in interregne:donjon_1 run execute if score #mt suspendu matches 1.. run function atelier:suspendu_mus_cadre
execute in interregne:donjon_1 run execute if score #mt suspendu matches 0 if score #mok suspendu matches 0 if block 3 14 -40 minecraft:stone_button[powered=true] run function atelier:suspendu_mus_start
execute in interregne:donjon_1 run execute if block 3 14 -37 minecraft:note_block[note=6] run function atelier:suspendu_mus_pad1
execute in interregne:donjon_1 run execute if block 3 14 -35 minecraft:note_block[note=9] run function atelier:suspendu_mus_pad2
execute in interregne:donjon_1 run execute if block 3 14 -33 minecraft:note_block[note=11] run function atelier:suspendu_mus_pad3
execute in interregne:donjon_1 run execute if block 3 14 -31 minecraft:note_block[note=13] run function atelier:suspendu_mus_pad4
execute in interregne:donjon_1 run execute if block 3 14 -29 minecraft:note_block[note=16] run function atelier:suspendu_mus_pad5
execute in interregne:donjon_1 run execute if score #l1 suspendu matches 0 if block 122 -17 -44 minecraft:lever[powered=true] run function atelier:suspendu_ss2_levier1
execute in interregne:donjon_1 run execute if score #l2 suspendu matches 0 if block 62 -16 -16 minecraft:lever[powered=true] run function atelier:suspendu_ss2_levier2
execute in interregne:donjon_1 run execute if score #l3 suspendu matches 0 if block 87 -17 -60 minecraft:lever[powered=true] run function atelier:suspendu_ss2_levier3
execute in interregne:donjon_1 run execute if score #l4 suspendu matches 0 if block 47 -17 61 minecraft:lever[powered=true] run function atelier:suspendu_ss2_levier4
execute in interregne:donjon_1 run execute if score #l5 suspendu matches 0 if block 27 -17 100 minecraft:lever[powered=true] run function atelier:suspendu_ss2_levier5
execute in interregne:donjon_1 run execute if score #e_B suspendu matches 0 positioned 120 -17 -37 if entity @a[gamemode=!spectator,distance=..36] run function atelier:suspendu_ss2_ennemis_b
execute in interregne:donjon_1 run execute if score #e_C suspendu matches 0 positioned 64 -17 -14 if entity @a[gamemode=!spectator,distance=..36] run function atelier:suspendu_ss2_ennemis_c
execute in interregne:donjon_1 run execute if score #e_A suspendu matches 0 positioned 87 -17 -58 if entity @a[gamemode=!spectator,distance=..36] run function atelier:suspendu_ss2_ennemis_a
execute in interregne:donjon_1 run execute if score #e_F suspendu matches 0 positioned 58 -17 60 if entity @a[gamemode=!spectator,distance=..36] run function atelier:suspendu_ss2_ennemis_f
execute in interregne:donjon_1 run execute if score #e_PONT suspendu matches 0 positioned 76 -17 53 if entity @a[gamemode=!spectator,distance=..36] run function atelier:suspendu_ss2_ennemis_pont
execute in interregne:donjon_1 run execute if score #e_G suspendu matches 0 positioned 127 -17 44 if entity @a[gamemode=!spectator,distance=..36] run function atelier:suspendu_ss2_ennemis_g
execute in interregne:donjon_1 run execute if score #e_H suspendu matches 0 positioned 32 -17 101 if entity @a[gamemode=!spectator,distance=..36] run function atelier:suspendu_ss2_ennemis_h
execute in interregne:donjon_1 run execute if score #e_I suspendu matches 0 positioned 143 -17 98 if entity @a[gamemode=!spectator,distance=..36] run function atelier:suspendu_ss2_ennemis_i
# [claude-build] salle du boss rangee des qu'on s'en approche, meme si la remise a zero a ete lancee de loin
execute in interregne:donjon_1 run execute if score #boss suspendu matches 0 positioned 205 -58 -20 run kill @e[type=donjon:golem,distance=..150]
execute in interregne:donjon_1 run execute unless score #boss suspendu matches 3 if loaded 233 4 -29 if block 233 4 -29 minecraft:air run function atelier:suspendu_ss3_fermer_sortie
execute in interregne:donjon_1 run execute if score #boss suspendu matches 0 if loaded 205 -58 -20 positioned 203 -24 -37 if entity @a[gamemode=!spectator,dx=4,dy=5,dz=4] run function atelier:suspendu_ss3_annonce
execute in interregne:donjon_1 run execute positioned 177 -62 -69 as @a[dx=56,dy=12,dz=77] run function atelier:suspendu_ss3_chute
execute in interregne:donjon_1 run execute positioned 177 -62 -69 run kill @e[type=item,dx=56,dy=12,dz=77]
execute in interregne:donjon_1 run execute positioned 85 -34 -84 as @a[dx=8,dy=3,dz=17] run function atelier:suspendu_ss3_fosse_1
execute in interregne:donjon_1 run execute positioned 130 -34 -84 as @a[dx=7,dy=3,dz=17] run function atelier:suspendu_ss3_fosse_2
execute in interregne:donjon_1 run execute positioned 142 -34 -84 as @a[dx=7,dy=3,dz=17] run function atelier:suspendu_ss3_fosse_3
execute in interregne:donjon_1 run execute positioned 175 -34 -84 as @a[dx=8,dy=3,dz=17] run function atelier:suspendu_ss3_fosse_4
# [claude-build] retours
execute in interregne:donjon_1 run execute as @a[distance=0..,tag=!suspendu_ici] run function atelier:suspendu_arrivee
execute in interregne:donjon_1 run scoreboard players set #prise_jaune suspendu 0
execute in interregne:donjon_1 run execute if block 12 13 -36 donjon:coffre_racines unless data block 12 13 -36 Items[{id:"donjon:cle_verte"}] run scoreboard players set #prise_jaune suspendu 1
execute in interregne:donjon_1 run scoreboard players set #prise_rouge suspendu 0
execute in interregne:donjon_1 run execute if block 153 -17 100 donjon:coffre_racines unless data block 153 -17 100 Items[{id:"donjon:cle_rouge"}] run scoreboard players set #prise_rouge suspendu 1
execute in interregne:donjon_1 run execute if score #prise_jaune suspendu matches 1 unless score #cloche_jaune suspendu matches 1 if loaded 12 13 -38 if block 12 13 -38 minecraft:air run function atelier:suspendu_cloche_jaune
execute in interregne:donjon_1 run execute unless score #prise_jaune suspendu matches 1 if score #cloche_jaune suspendu matches 1 if loaded 12 13 -38 run function atelier:suspendu_cloche_jaune_retire
execute in interregne:donjon_1 run execute if block 12 13 -38 donjon:cloche_racine[powered=true] positioned 12 13 -38 as @a[distance=..4,gamemode=!spectator] run function atelier:suspendu_retour
execute in interregne:donjon_1 run execute if score #prise_rouge suspendu matches 1 unless score #cloche_rouge suspendu matches 1 if loaded 153 -17 98 if block 153 -17 98 minecraft:air run function atelier:suspendu_cloche_rouge
execute in interregne:donjon_1 run execute unless score #prise_rouge suspendu matches 1 if score #cloche_rouge suspendu matches 1 if loaded 153 -17 98 run function atelier:suspendu_cloche_rouge_retire
execute in interregne:donjon_1 run execute if block 153 -17 98 donjon:cloche_racine[powered=true] positioned 153 -17 98 as @a[distance=..4,gamemode=!spectator] run function atelier:suspendu_retour
execute in interregne:donjon_1 run execute if score #boss suspendu matches 3 unless score #cloche_boss suspendu matches 1 if loaded 239 4 -28 if block 239 4 -28 minecraft:air run function atelier:suspendu_cloche_boss
execute in interregne:donjon_1 run execute unless score #boss suspendu matches 3 if score #cloche_boss suspendu matches 1 if loaded 239 4 -28 run function atelier:suspendu_cloche_boss_retire
execute in interregne:donjon_1 run execute if block 239 4 -28 donjon:cloche_racine[powered=true] positioned 239 4 -28 as @a[distance=..4,gamemode=!spectator] run function atelier:suspendu_retour
