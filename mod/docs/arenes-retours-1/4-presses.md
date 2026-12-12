# Retours 1, point 4 : les presses reviennent (et les données de la Surtension)

Tâche T4 du chantier `arenes-retours-1`. Code : `arena/gimmick/PiegePresses.java` (nouveau), crochets dans `PiegeGimmick` et `PiegeParts`, ombre dans `client/arena/gimmick/PiegeFx` et `PiegeClientParts`. Données : `atelier/scripts/arene_pvp_piege.py`, `arene/piege.json`, `structure/arene/piege.nbt`. Vérification : `atelier/scripts/verif_presses_piege.py`. Tests : JUnit `PiegePressesTest`, GameTests dans `ArenaPiegeTests`.

## Ce qui change en jeu

Les 6 marteaux des couloirs nord et sud (têtes de laiton au-dessus des tapis Create) **tombent en continu toute la partie**, comme l'horloge du premier build :

| Moment | Ce qu'on voit et entend |
|---|---|
| 20 ticks avant | son de piston qui monte, ombre sombre sur le sol sous la tête, qui fonce et s'élargit jusqu'au coup |
| descente | la tête descend de Y89 à Y87, une couche toutes les 2 ticks (6 ticks en tout) |
| coup (Y87) | son de frappe grave, explosion et fumée au sol ; la tête reste 10 ticks en bas |
| remontée | couche par couche, une toutes les 10 ticks (30 ticks du coup au repos) |

- Cadence : un coup toutes les 6 s par presse (`arena.piege.pressPeriodTicks` = 120), les 6 presses décalées de 20 ticks (`pressOffsetTicks`), de la grande salle vers le rempart : la vague suit le sens des tapis. Pendant la Surtension, **double cadence** (période divisée par 2, jamais sous 60 ticks) ; un coup en cours va toujours à son terme. Les presses suivent une **horloge commune** : une presse au repos est recalée chaque tick sur cette horloge et son décalage, et les décalages se resserrent avec la période (0, 10… 50 ticks sur 60). Elles restent donc décalées pendant la Surtension et le redeviennent exactement après (avant ce correctif, 3 presses sur 6 se calaient ensemble pour le reste de la partie).
- **Écrasé = mort**, même sous la protection d'apparition (type de dégâts `interregne:arene_presse`, qui passe l'armure, le bouclier et l'invulnérabilité). Coup de la cadence : mort sans auteur, le dernier frappeur des 10 s prend le kill. Coup de console : le tireur prend le kill si la victime est son ennemie ; un coéquipier du tireur meurt quand même, sans crédit.
- **Joueur épargné** (immunité aux pièges du camp qui a pris le Noyau, ou joueur épargné par les options du coup) : la couche qui croiserait son corps **n'est pas posée**, la tête s'arrête au-dessus de lui pour ce coup (piston bloqué, étincelles). Les ennemis dans la même colonne meurent quand même. Jamais de joueur muré.
- Les morts et les joueurs en zone sûre ne comptent pas (`ArenaTargets.fighters`) : une tête descend à travers un mort sans le retuer.
- **Consoles des marteaux réaffectées** (question 1 de la conception) : tirer le levier d'un couloir, après le signal habituel d'1 s, fait tomber **tout de suite** les têtes de ce couloir (celles dont l'emprise est dans le volume du piège). Une presse déjà en plein coup le finit. Après, la cadence reprend.
- Blocs : seules des cases d'air sont remplies (laiton de Create ; bloc de cuivre si Create manque, avec une erreur au journal). Tout est noté et rendu à la fermeture de l'arène (l'arrêt du serveur passe par la même fermeture, avant la sauvegarde), à l'ouverture et si le fichier d'arène change.

## Le Piège inscrit enfin ses réglages

`PiegeParts` inscrit le `Tuning` du Piège (fléchettes, gaz, ressort, lus dans `arena.piege.*` à chaque usage) et le gestionnaire des marteaux (`PiegePresses.slam`). Le point 3 est donc actif en jeu à partir d'ici.

## Données ajoutées à `piege.json` (écrites par le générateur)

- `gimmick.presses` : 6 presses `{ id, couloir, de, a, repos, bas, decalage }`. Emprise de la tête (4 × 2), `repos` = 90 (dessous de la tête au repos), `bas` = 87 (pieds), décalages 0, 20, 40 (nord), 60, 80, 100 (sud). Le générateur relève les têtes dans le build tel qu'il est et refuse de s'exécuter si la colonne n'est pas libre ou s'il manque un tapis.
- `gimmick.moteurs` : les 2 moteurs créatifs des tapis des couloirs (`[2, 86, -34]` et `[2, 86, 33]`), pour la Surtension (T5).
- `gimmick.dallesArc` : 10 positions **du bloc de sol** (Y86) des dalles à arcs (T5). Chaque dalle est en cuivre oxydé ciré ; le premier bloc au-dessus est un paratonnerre pendu (`facing=down`) sous le plafond. 2 au bord de la grande salle (plafond à Y95), 8 dans les ailes (plafond à Y93). Jamais sur un tapis, sur la trappe, sur le ressort, près d'une zone sûre, d'une console, d'un tremplin, d'un socle ou du Noyau.

Le `.nbt` ne change que de 20 blocs : les 10 sols de dalles et les 10 paratonnerres. Rien n'est retiré du build.

## Poses RouteShot (dans `mod/tools/captures-arenes/piege.txt`)

- Passe `presses` (le spectateur rejoint l'arène pour que l'horloge tourne) : `piege-presses-couloir-nord`, `piege-presses-galerie-sud`.
- Passe `surtension-refaite` (Surtension tenue active 10 min) : `piege-surtension-couloir-sud`, `piege-surtension-dalle`. Les arcs eux-mêmes sont l'affaire de T5.

## Vérifier

```
cd atelier/scripts
python arene_pvp_piege.py && python arene_pvp_json.py piege   # régénère le .nbt et le JSON
python verif_presses_piege.py                                 # 6 lignes OK + dalles OK, code 0
```

GameTests (`ArenaPiegeTests`) : `aPlayerCrushedUnderAPressDies`, `aPressSparesTheShelteredAndTheDead`, `aPressStopsAboveASparedPlayer`, `pressBlocksAreGivenBackOnClose`, `theHammerConsoleSlamsTheCorridor`. JUnit `PiegePressesTest` : phases d'un coup, décalages, double cadence qui ne coupe jamais un coup, décalages tenus pendant et après une Surtension (`thePressesStayOffsetDuringAndAfterTheSurge`).

## Écarts à la conception

- Dégâts de mort : 1 000 000 au lieu de `Float.MAX_VALUE / 2`, qu'une mise à l'échelle des dégâts transformerait en infini.
- `pressOffsetTicks` met à l'échelle les décalages du fichier (écrits pour un pas de 20) au lieu d'être ignoré.
- L'arrêt du serveur ne passe pas par un écouteur `ServerStoppingEvent` propre : `ArenaRuntime` ferme déjà le gimmick ouvert à ce moment (avant la sauvegarde), ce qui appelle `PiegePresses.onClose`.
- Un joueur épargné arrête la tête pour tout le coup, même s'il sort de la colonne pendant la tenue.

## Pas prouvé

- Le rythme et la lisibilité en jeu (ombre, son) : personne n'a joué. L'ombre n'a pas été vue en capture dans cette tâche (les poses sont écrites, la capture se fait au contrôle d'intégration).
- Le comportement des tapis Create sous une tête posée par le code (le tapis n'est pas touché, la tête est posée au-dessus) n'a pas été vu en jeu.
