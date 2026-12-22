# Le Feu : fumée des cheminées et lave qui inonde le sous-sol (critères 2 et 12)

## Fumée des cheminées

- Le serveur envoie dans l'état du gimmick (`feu_cheminees`) la bouche de chaque cheminée : le dessus du plus haut bloc qui borde le conduit (y 87 sur l'arène).
- Le client (`FeuFx`) y monte en permanence, à moins de 80 blocs, 7 à 9 panaches blancs par tick (`interregne:arene_plume`, envoyés en `force`), plus quelques-uns dans le conduit. Un seul fil quand on est soi-même dans la cheminée, pour ne pas aveugler.
- La fumée grise du serveur est retirée, les flammes restent ; la bouffée de sortie est blanche.

## Crue

- `gimmick.crue` de `feu.json` : boîte `[-42, 65, -42]` à `[41, 89, 41]`. Elle remplace le lit du lac ; les rivières et fosses de surface (`lits`) montent d'un bloc comme avant.
- Sommet `arena.feu.floodTop` (78), une couche toutes les `arena.feu.floodLayerTicks` (40), moins si l'Éruption est trop courte pour monter et redescendre à ce rythme (`FeuGimmick.Calendar`). La montée et la descente finissent avec l'événement. Au plus 400 cases changées par tick.
- Chaque couche : l'air et les blocs de lumière posés sur de la lave ou sur la couche d'en dessous, étendus à toute la boîte. Les cheminées restent sèches.
- Tant que la crue existe, aucune lave de la boîte ne coule (`ArenaFrozenLavaMixin`). Chaque case garde son bloc d'avant et le retrouve à la fin de l'Éruption, à la fermeture et à l'arrêt. L'ouverture ne balaie jamais la boîte de la crue (elle contient des lacs d'origine).
- Cheminées : ni rebond, ni dégât, feu éteint. Sous la lave, ou sans rive, sous le sommet de la crue : un coup de lave au plus, puis la cheminée la plus proche recrache en surface.
- Un spectateur (observateur, caméra de capture) n'est ni touché ni emporté.
- Une colline de la Forge recouverte par la lave se déplace (`submerged`).

## Commande de test

`/arene dev gimmick crue<0-100>` (collé : `crue50`) tient la lave à cette part de sa montée ; `montee` = tout, `descente` = tout retirer. La commande ne prend qu'un mot, d'où l'écriture collée.

## Preuves

- JUnit `FeuCrueTest` (calendrier).
- GameTests `ArenaFeuTests` : l'arène réelle (aucune couche vide, cycle complet, blocs identiques, cheminées sèches, au journal les cases par couche et le tick le plus long) ; bassin avec ouverture (niveaux, rien ne coule, lumière remise, joueur au fond recraché).
- RouteShot : `tools/captures-arenes/retours3-feu-feu.txt` (fumée de près et de loin, crue à 30, 60 et 100 %).

Le générateur `atelier/scripts/arene_pvp_feu.py` est mis à jour (`lits`, `crue`) mais n'a pas été relancé.
