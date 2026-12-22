# Retours 3 des arènes (2026-12-14)

Fiche (objectif et critères) : `.claude/oneshot/arenes-retours-3/fiche.md`. Conception : `docs/oneshot/arenes-retours-3-conception.md`. Règles de jeu changées : en tête de [`../arenes-gameplay.md`](../arenes-gameplay.md). **Personne n'a joué.**

## Pages

Chaque tâche écrit la sienne dans ce dossier, avec ce qui est codé, ce qui est prouvé et ce qui ne l'est pas.

| Page | Sujet (critères de la fiche) |
|---|---|
| `outils.md` | client de test muet, Solas en RouteShot, combattant PlayDriver |
| `boucles.md` | boucles musicales (1) |
| `sons.md` | bruitages téléchargés (4) |
| `casse.md` | bruit d'objet cassé (3) |
| `coeurs.md` | le bonus de soin unique (7) |
| `ramassage.md` | effets de ramassage et orbes (10) |
| `faisceaux.md` | faisceaux des socles (8) |
| `feu.md` | fumée des cheminées et crue de lave (2, 12) |
| `zones.md` | zones à capturer (5) |
| `largages.md` | fumée des largages et coffre qui surgit (6, 15) |
| `roue.md` | roue des objets (16) |
| `annonceuse.md` | multi-éliminations (9) |
| `tenebres.md` | le noir de la Panne (11) |
| `nage.md` | nage avec la cape lestée (13) |
| `jauge.md` | jauge d'Influence pendant une capture (14) |

## Fondations : ce qui existe pour les autres tâches

Les fichiers partagés ont été écrits une seule fois. Un texte oublié passe par `translatableWithFallback`.

| Besoin | Ce qui est là |
|---|---|
| Réglages | `Config.ARENA_HEART_GOLD_PERCENT_SMALL` / `_LARGE`, `ARENA_FEU_FLOOD_TOP`, `ARENA_FEU_FLOOD_LAYER_TICKS`, `ARENA_ABYSSES_CAPE_SWIM_FACTOR` |
| Sons | tous dans `ArenaSounds`, sur des sons du jeu en attendant : `HEART`, `GOLDEN_HEART`, `PICKUP_BONUS`, `PICKUP_BIG_BONUS`, `PICKUP_ITEM`, `PICKUP_GOLD`, `PICKUP_RELIC`, `CHEST_CRACK`, `CHEST_RISE`, `WHEEL_TICK`, `WHEEL_LOCK`, `WHEEL_REWARD`, et un par ancien appel en dur (K.O., piège prêt, Surtension, transfert, Cœur, grand feu, Feu, Porte dorée, Ténèbres) |
| Textes | `interregne.arena.announce.sextuple` (le `penta` français dit « QUINTUPLÉ »), `interregne.arena.pedestal.coeur` / `coeur_or` / `family.coeur`, `item.interregne.arena_heart` / `_gold`, `interregne.arena.airdrop.rising`, `interregne.arena.essai.coeur` / `coeur_or` / `largage` |
| Panache | `new ArenaPlumeOptions(vie, taille, 0xRRGGBB)` (`interregne:arena_plume`) : campfire coloré, pleine luminosité, garde sa vitesse de départ, un plafond l'arrête, grossit de moitié et s'efface sur son dernier tiers ; envoyer avec `force` |
| Hauteur d'un faisceau | `PedestalBeam.height(level, pos, max)` : de la face basse de `pos` au dessous du premier bloc à collision (barrières et lumière ignorées), entre 1 et `max` ; la case `pos` n'est pas regardée |
| Zones | chaque objectif `zone` envoie dans `extra.objectifs` : `i`, `rayon`, `hauteur`, `attente` (le reste est dans `ArenaGimmickPayload.Objective`) ; les volutes sont retirées |
| Colline noyée | `ArenaGimmick.submerged(level, pos)` (faux par défaut), `pos` étant la case de la colline dans le fichier d'arène ; `ArenaObjectives.submergedForTest` pour les GameTests |
| Captures | `SoundShots`, `ZoneShots`, `HeartShots`, `PickupFxShots`, `GaugeShots`, `WheelShots`, `DarknessShots` : vides, déjà inscrites dans `ArenaShots` |

Restent à nettoyer quand les cœurs seront en place (les fichiers de langue n'ont qu'un propriétaire) : les clés `pedestal.vie_*`, `ration`, `boost_*`, `family.vie` / `faim` / `boost`.

Deux hauteurs de lecture hors de 0,8 à 1,25 restent, dans des fichiers hors de la portée des fondations : `ArenaBounty` (0,6 et 0,75 sur `arene.prime`) et `ArenaSafeZones` (1,4 sur le dernier `arene.zone.tictac`).
