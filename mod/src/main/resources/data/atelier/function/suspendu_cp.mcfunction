# [claude-build] Chaque tick : les points de reapparition des salles (pas pendant une cinematique : les joueurs y sont en spectateur).
execute in interregne:donjon_1 run execute as @a[distance=0..,gamemode=!spectator,tag=suspendu_ici] at @s run function atelier:suspendu_cp_joueur
