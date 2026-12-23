# [claude-build] Supprime le crochet du grappin du joueur dont l'identifiant est passe en parametre.
$execute in interregne:donjon_1 run kill @e[distance=0..,type=donjon:crochet,nbt={Owner:$(uuid)}]
