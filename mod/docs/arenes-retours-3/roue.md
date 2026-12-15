# Roue des objets des largages (critère 16)

Remplace la roue verticale d'une seconde de `mod/docs/mode-pvp.md`, 5.7. L'objet reste donné au clic droit : la roue n'est que l'image, un coup reçu n'y change rien. La même sert au coffre qui surgit du sol (elle part du même paquet `ArenaCrateOpenedPayload`).

## Déroulé (30 ticks, soit 1,5 s ; `arena/AirdropReveal`)

| Ticks | À l'écran | Son |
|---|---|---|
| 0 à 20 | Bande de 5 cases identiques qui défile sous un repère fixe (24 objets/s au départ, 12 objets, ralentissement jusqu'à l'arrêt). Tension : le fond s'assombrit, les bords de la bande s'allument, la case sous le repère enfle ; le repère tressaute à chaque objet. | `arene.roue.tic` à chaque objet sous le repère, de plus en plus aigu |
| 20 | Verrouillage : la bande est secouée (3 ticks), flash à la couleur de la rareté, les autres cases s'effacent. | `arene.roue.verrou` |
| 20 à 30 | La case gagnante grandit (jusqu'à 2,4 fois, puis 2), rayons, onde ronde, nom de l'objet. | `arene.roue.recompense` au tick 22 |
| 30 | L'écran se ferme seul. | |

La couleur est celle de la rareté de l'objet ; un objet commun prend l'or (du blanc ne se lirait pas comme un gain). Plus aucun son de GachaAddiction ni clic d'interface.

La bande fait tourner les objets différents du tirage dans l'ordre : avec deux récompenses enregistrées (batte, bannière), deux voisins diffèrent toujours.

## Centrage (`client/arena/parts/ItemBounds`)

Le milieu d'une case n'est pas celui de l'objet : la transformation `gui` d'un modèle le décale (la batte) et la bannière, dessinée par GeckoLib, sort en haut à droite de sa case. Chaque objet est donc dessiné une fois hors écran, comme dans l'inventaire, et ce sont ses pixels opaques qui sont mesurés (rectangle mis en cache, refait après un rechargement des ressources). Il est ensuite recentré et mis à la même taille (22 unités sur son plus grand côté dans une case de 34). Aucun objet n'a de centrage par défaut.

Écart à la conception (§16) : elle mesurait le sprite ou les quads du modèle et laissait les rendus spéciaux au centrage par défaut ; la bannière serait restée décalée.

Le décalage de la bannière vient de `client/arena/ArenaTroopRenderer.BannerItemRenderer` (translation en double de celle de GeckoLib) : il reste dans l'inventaire et la barre, hors de la portée de cette tâche.

## Preuves

- JUnit `AirdropRevealTest` : chronologie, tension, secousse, rectangle visible.
- UiShot `screen=arene-roue` : la roue figée à 0, 6, 15, 20,2, 22,5 et 29 ticks.
- UiShot `screen=arene-roue-cases` puis `python tools/controle_roue.py` : toutes les récompenses et quatre objets vanilla en case sur fond magenta, décalage d'au plus 1 pixel GUI mesuré sur l'image.
- UiShot `screen=arene-largage-revelation` : la cible `-mesure` joue une vraie révélation, sa durée est au journal (`révélation du largage fermée après …`).

La sensation (tension, récompense, sons) reste à juger en jeu.
