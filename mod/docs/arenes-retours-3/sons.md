# Bruitages de l'arène (retours 3, critère 4)

**Choisis à l'oreille par Duncan le 2026-12-15.** Ses choix priment sur « plus aucun son vanilla » : 30 clés jouent un
fichier à nous (dont le « HOME RUN »), les autres un son de Minecraft.

## Ce qui a été posé

| Action | Clé `arene.` | Fichier (n° Mixkit) |
|---|---|---|
| K.O. : propulsé comme une fusée | `ko.fusee` | `ko_fusee` (1344) |
| K.O. : explosion | `ko.explosion` | `ko_explosion` (1694) |
| Récompense de série | `serie.recompense` | `serie_recompense` (254) |
| Prime posée ou encaissée | `prime` | `pieces` (1936) |
| Gain d'Influence | `influence.gain` | `carillon` (2015) |
| Un événement va commencer | `evenement.preavis` | `evenement_preavis` (619) |
| La Frénésie démarre | `frenesie` | `frenesie` (1970) |
| Objet légendaire sur un socle | `socle.legendaire` | `socle_legendaire` (658) |
| Un socle devient doré | `socle.dore` | `cloche_fee` (864) |
| Cœur rouge ramassé | `coeur` | `coeur` (867) |
| Récompense du socle doré ramassée | `ramassage.dore` | `pieces` (1936) |
| Bonus de hâte | `hate` | `charge` (2040) |
| Bonus de bond | `bond` | `bond` (239, 0,09 s) |
| Le bouclier encaisse | `bouclier.absorbe` | `bouclier_absorbe` (836) |
| Le bouclier se brise | `bouclier.brise` | `bouclier_brise` (759) |
| Totem de dernière chance | `objet.totem` | `objet_totem` (880) |
| Le sol se fend | `coffre.fissure` | `coffre_fissure` (400) |
| Le coffre surgit | `coffre.sortie` | `coffre_sortie` (1343) |
| La roue donne la récompense | `roue.recompense` | `roue_recompense` (2068) |
| Objectif contesté | `objectif.conteste` | `objectif_conteste` (908) |
| Champ de force | `zone.repousse` | `zone_repousse` (278) |
| La batte se charge | `batte.charge` | `charge` (2040) |
| Jungle : bénédiction du Fromager | `jungle.benediction` | `cloche_fee` (864) |
| Glace : le grand feu s'allume | `glace.feu` | `glace_feu` (1349) |
| Glace : le feu rugit | `glace.feu_souffle` | `glace_feu_souffle` (1331) |
| Portes : elles se brouillent | `portes.brouillage` | `portes_brouillage` (1093) |
| Portes : récompense de la Porte | `portes.doree_gain` | `carillon` (2015) |
| Volcan : la lame s'allume | `feu.lame` | `feu_lame` (1327) |
| Abysses : faveur du Cœur | `abysses.capture` | `abysses_capture` (877) |

## Encore à trouver (aucun candidat n'a convenu)

| Action | Clé `arene.` | En attendant |
|---|---|---|
| Clameur du public après un kill | `foule.kill` | son d'avant |
| Grande ovation | `foule.grand` | son d'avant |
| Cœur doré ramassé | `coeur_or` | son Minecraft donné par la branche des arènes |
| Largage annoncé | `largage.annonce` | son d'avant |
| La roue s'arrête | `roue.verrou` | le son du mod de gacha selon la rareté, joué en dur par `AirdropRevealScreen` : pour poser un fichier, y rejouer `ArenaSounds.WHEEL_LOCK` |

## Garder le son d'avant

« Avant » veut dire ce que jouait la branche `jouer`, à la même hauteur et au même volume.

- Quand une clé n'a qu'une hauteur, elle est dans `sounds.json` (`"pitch"` sur la référence à l'événement) : remplacer
  l'entrée par un fichier l'efface, le code reste entre 0,8 et 1,25.
- Quand une clé en a plusieurs (coup porté, dernier tic, objectif, orage, blizzard, portail, éruption, maelström,
  pulsation du Cœur, bombes, lampe qui vacille, roue qui tourne, atterrissage de la caisse), elle est dans le code. Un
  fichier posé sur une de ces clés sera déformé tant que la hauteur n'y est pas revue.
- La relique ramassée ne joue plus `arene.ramassage.relique` : avant, on n'entendait que le son d'objectif.

## Deux clés séparées

Pour qu'un choix ne s'étende pas à ce qu'il n'a pas nommé : `arene.bonus.effet` (invisibilité, vampirisme, peau de fer ;
`arene.hate` reste à la seule hâte) et `arene.frenesie.preavis` (`arene.frenesie` ne joue plus qu'au démarrage). Les
deux gardent le son d'avant.

## Clés que plus aucun code ne joue

`arene.socle.{courant,rare,epique,legendaire}` (le ramassage joue `arene.ramassage.*`, `arene.coeur`, `arene.coeur_or`),
`arene.ramassage.relique`, `arene.roue.verrou`, `arene.cristal`, `arene.eclat`. Le choix « objet légendaire » (658) est
donc posé mais ne s'entend pas : le socle doré ramassé joue `ramassage.dore` (1936), son autre choix.

## Outils

| Outil | Rôle |
|---|---|
| `mod/tools/son_arene.py` | installe un fichier : mono, Ogg Vorbis, crête à -1,5 dBFS (volume perçu au-delà de 3 s), `sounds.json`, tableau de `../credits-sons.md` |
| `mod/tools/controle_sons.py` | bornes des fichiers, et aucune clé sur un son du jeu sans être dans une de ses listes |
| `ArenaSoundsReplacedTest` | chaque clé dans une seule de ses quatre listes (matière, gardée, à trouver, à nous) |
| UiShot `arene-sons` | demande chaque clé au gestionnaire de sons du client et liste les introuvables |

Pour poser un son plus tard : `python mod/tools/son_arene.py arene.<clé> <fichier> --source <page>`, puis déplacer la
clé vers la liste « à nous » du test et du script. La page d'écoute est dans
`.claude/oneshot/arenes-retours-3/ecoute/index.html` du worktree `arenes-retours-3-af9a75` (hors git).

Sources : `mixkit.co` (son serveur de fichiers a répondu « 403 » au fichier n° 2155, les téléchargements se sont arrêtés
là) ; `kenney.nl` (403) et `opengameart.org` (`robots.txt`) refusent l'accès des agents.
