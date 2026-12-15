# Abysses : nage rapide avec la cape lestée (critère 13)

## Cause
La cape lestée vient du mod donjon. Sa nage (`CapeClient$Nage`) réécrit la vitesse du joueur à chaque tick client : la Grâce du dauphin donnée par la Faveur du Cœur ne changeait rien.

## Ce qui est fait
`client/arena/gimmick/AbyssesSwimBoost` passe après la cape (`ClientTickEvent.Pre`, priorité la plus basse). Tant que la ligne « Faveur du Cœur » est au HUD et que la cape nage, le joueur reçoit la vitesse de la cape multipliée par `arena.abysses.capeSwimFactor` (1,5 par défaut, de 1 à 4). Les élans de la cape passent par la même vitesse et grandissent avec.

Quand la cape cesse de piloter (avancer relâché, sirène, grappin) et que le joueur est encore dans l'eau, le facteur est retiré une fois de sa vitesse : la cape repart de cette vitesse à l'appui suivant, et le facteur se cumulait à chaque relâchement (vitesse sans limite en retapotant avancer). Hors de l'eau, rien n'est retiré : le bond de sortie est posé par la cape depuis sa propre vitesse, la Faveur ne le grandit ni ne l'affaiblit.

Le jar du mod donjon n'est pas modifié : quatre champs sont lus par réflexion. Si une nouvelle version les renomme, le journal du client le dit une fois et la nage reste celle de la cape ; `AbyssesSwimBoostTest` échoue aussi sur le jar installé par le dépôt.

## Mesure en jeu
Client caché piloté par PlayDriver, sans shader, arène des Abysses, cape au dos, 40 ticks dans l'eau depuis le même point (-30,5 ; 100 ; -7,5).

| Avancer | Sans rien | Grâce du dauphin seule | Faveur, facteur 1,5 |
|---|---|---|---|
| Tenu | 15,8 blocs | 15,8 blocs | 23,3 blocs (x 1,47), deux fois |
| 1 tick appuyé, 1 relâché (20 appuis) | 6,3 blocs | 11,7 blocs | 14,6 blocs (x 1,25), deux fois |
| 3 ticks appuyés, 1 relâché | non mesuré | 13,7 blocs | 18,8 blocs (x 1,37) |

La Grâce du dauphin seule (`/effect give`) sert de témoin quand on retapote : relâché, c'est elle qui freine moins, comme sous la Faveur. En retapotant, le gain reste sous le facteur : rien ne se cumule. La Faveur était donnée par `/arene dev objectif coeur capturer`.

Pas mesuré : les élans, et une vraie partie à plusieurs. Sortir de l'eau par le côté, sans bond, garde l'élan accéléré tant que l'air ne l'a pas freiné.

## Refaire la mesure
`ORDRES=<fichier> bash ../atelier/scripts/pilote-arene.sh`, sous `heavy.sh`. Ordres par mesure : `say /tp @s -30.5 100 -7.5 -90 0`, `look -90 0`, `wait 20`, `state`, puis `walk 40` (ou 20 fois `walk 1`, 10 fois `walk 3`), `state`. Le monde `Arene Hub` peut s'ouvrir sur un joueur qui meurt d'une chute : commencer par `click Ressusciter`.
