# [claude-build] Au chargement : un monde qui n'a pas encore de melodie tiree en recoit une.
execute in interregne:donjon_1 run scoreboard objectives add suspendu dummy
execute in interregne:donjon_1 run execute unless score #m5 suspendu matches 1.. run function atelier:suspendu_mus_melange
