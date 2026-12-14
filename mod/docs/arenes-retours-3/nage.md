# Abysses : nage rapide avec la cape lestée (critère 13)

## Cause
La cape lestée vient du mod donjon. Sa nage (`CapeClient$Nage`) réécrit la vitesse du joueur à chaque tick client : la Grâce du dauphin donnée par la Faveur du Cœur ne changeait rien.

## Ce qui est fait
`client/arena/gimmick/AbyssesSwimBoost` passe après la cape (`ClientTickEvent.Pre`, priorité la plus basse). Tant que la ligne « Faveur du Cœur » est au HUD et que la cape nage, le joueur reçoit la vitesse de la cape multipliée par `arena.abysses.capeSwimFactor` (1,5 par défaut, de 1 à 4). Les élans de la cape passent par la même vitesse et grandissent avec.

Quand la cape cesse de piloter (avancer relâché, sirène, grappin) et que le joueur est encore dans l'eau, le facteur est retiré une fois de sa vitesse : la cape repart de cette vitesse à l'appui suivant, et le facteur se cumulait à chaque relâchement (vitesse sans limite en retapotant avancer). Hors de l'eau, rien n'est retiré : le bond de sortie est posé par la cape depuis sa propre vitesse, la Faveur ne le grandit ni ne l'affaiblit.

Le jar du mod donjon n'est pas modifié : quatre champs sont lus par réflexion. Si une nouvelle version les renomme, le journal du client le dit une fois et la nage reste celle de la cape ; `AbyssesSwimBoostTest` échoue aussi sur le jar installé par le dépôt.

## Mesure en jeu
Client caché piloté par PlayDriver, sans shader, arène des Abysses, cape au dos, 40 ticks tout droit dans l'eau depuis le même point (-30,5 ; 100 ; -7,5). Deux essais identiques à chaque fois.

| Cas | Distance en 40 ticks |
|---|---|
| Sans la Faveur | 15,8 blocs |
| Faveur, facteur 1,5 | 23,3 blocs |
| Témoin : Faveur, facteur 1,0 | 15,8 blocs |

Le gain (+47 %) vient donc de notre code seul. La Faveur était donnée par `/arene dev objectif coeur capturer`.

Pas mesuré : les élans, et une vraie partie à plusieurs.

## Refaire la mesure
`ORDRES=<fichier> bash ../atelier/scripts/pilote-arene.sh`, sous `heavy.sh`. Ordres par mesure : `say /tp @s -30.5 100 -7.5 -90 0`, `look -90 0`, `wait 15`, `state`, `walk 40`, `state`. Le monde `Arene Hub` peut s'ouvrir sur un joueur qui meurt d'une chute : commencer par `click Ressusciter`.
