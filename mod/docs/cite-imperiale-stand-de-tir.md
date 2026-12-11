# Stand de tir à l'arc (n° 25) et Entrepôts de la Couronne (n° 10) : le lot partagé de l'axe sud

> **cite-retouches-1 (2026-12-11).** Le stand devient un bâtiment **fermé**, sur le modèle du stand de tir de Zelda OoT (retours de Duncan du 2026-12-10). Il n'a plus besoin de son champ de 30 blocs en plein air : il cède l'avant de son lot aux **Entrepôts de la Couronne**, le bâtiment des caisses (ex-« Marché impérial »). Ce fichier décrit le **bâtiment** (tâche T6). Le mini-jeu (paiement, arc prêté, cibles, score) a sa propre section, écrite par la tâche du jeu (T7).

## Le lot partagé

Le lot du stand, `[9, 57, 54, 77]` dans `plan-circulation.json` (cases x 9…53, z 57…76), est partagé en trois bandes. Rien de visible n'est retiré : le stand perd seulement sa façade sur l'axe.

| Bande | Rect (plan) | Cases | Rôle |
|---|---|---|---|
| Passage du stand | chemin `passage_du_stand_de_tir`, largeur 3, `[[5, 58.5], [52.5, 58.5], [55.5, 55.5]]` | z 57…59 | de l'axe sud (pont-dalle `dalle_passage_du_stand_de_tir` sur la rigole) à la diagonale SE, devant la porte du stand |
| (rangée libre) | — | z 60, x 9…26 | sépare le passage des Entrepôts : sans elle, le contrôleur du plan voit le passage comme le chemin le plus proche des Entrepôts, et leur façade ouest ne le regarde pas (contrôle 5) |
| Entrepôts de la Couronne | élément `entrepots_de_la_couronne`, `rect [9, 61, 27, 77]`, `y = 76` | x 9…26, z 61…76 (18 × 16) | façade ouest sur l'axe sud, porte `[9, 69]`, allée `allee_entrepots_de_la_couronne` et parvis sur la rigole |
| Stand de tir | `deplace.rect [27, 60, 54, 77]`, `y = 76` | x 27…53, z 60…76 (27 × 17) | façade nord sur le passage, porte `[50.5, 60]` (`porte_decentree` : le hall est au bout est), porte du bâtiment `[50.5, 61]` |

Les tailles réelles diffèrent un peu de la conception (18 × 18 et 28 × 18) : un `rect` compte ses cases de x0 à x1 − 1, et la rangée libre z 60 manque aux Entrepôts.

Le plan se retrouve aussi dans `reduire_plan.py` (`RETOUCHES`, rejouées après la réduction) : `reduire_plan.py --verifier` sort à 0.

## Le stand fermé (`cite/jeux/StandDeTir.java`, id `stand_de_tir`)

Repère local (façade au sud, porte à z = 15), 27 × 17. Sur la parcelle, la façade regarde le **nord** du plan : `x_plan = 53 − x_local`, `z_plan = 76 − z_local`. Le hall est donc au bout **est** du lot, la toile du fond à l'ouest, contre les Entrepôts.

| Quoi | Local | Note |
|---|---|---|
| Murs | x 1…25, z 3…15 | soubassement de pierre jusqu'au sol + 3, colombages en croix jusqu'au plafond (sol + 9) |
| Toit | tuile rouge, deux pentes, faîtage le long de x, débord 1 | demandé par la fiche (capture OoT) ; voir les questions sur la règle « tuiles rouges = maisons » |
| Porte | x 3, z 15 | une porte sombre, une lanterne à côté, deux jardinières |
| Enseigne de métier | `devanture_stand_de_tir`, x 6, sol + 5, devant la façade | |
| Grande enseigne | géant `enseigne_cible_geante` (7 × 7, Blockbench), x 10…16, sol + 2…+ 8, accrochée devant la façade | se voit depuis le passage |
| Fanions | `fanion`, x 18…24, sol + 9, sous l'avant-toit | |
| Hall | x 2…7, z 4…14, plancher | comptoir du `maitre_du_tir` face à la porte (le PNJ en x 3, z 5), coin du `maitre_archer` contre la façade (comptoir x 6, table d'empennage, mannequin ; le PNJ en x 7, z 13), tableau des records sur le mur du bout (x 2, z 8…10, marqueur `tableau`) |
| Arche | x 8 : poutre au sol + 6, linteau jusqu'au plafond, deux corbeaux | cadre la vue depuis le pas de tir |
| Pas de tir | x 7, z 9, tourné vers +x local | seul bloc `pas_de_tir` (constantes `ANCHOR_X`, `ANCHOR_Z`) |
| Piste | x 8…24, z 4…14, sol de grès, plafond au sol + 9 | lanternes suspendues au plafond le long des murs (sol + 8), fenêtres hautes (sol + 6…+ 7) |
| Rails des rangées | dalles de pierre noire au sol, à 7, 11, 12 et 15 blocs du pas de tir | décor seulement : ce sont les rangées de la conception |
| Toile de fond | géant `toile_desert` (11 × 8, Blockbench), x 24, z 4…14, sol + 1…+ 8, tournée vers le tireur | ferme toute la piste |
| Arrière | z 0…2 | herbe, fleurs, foin, tonneaux de flèches, une cible de rechange |

### Contrat avec le jeu

- Un seul bloc `pas_de_tir`, posé par le marqueur `interregne:pas_de_tir` (couche « pnj »), tourné vers la piste.
- **Volume de tir vide** : de 1 à `LANE_FREE_END − ANCHOR_X` (16) blocs devant le pas de tir, à ± `LANE_HALF` (5) blocs de l'axe, du sol + 1 au sol + `SHOT_HEIGHT` (4). Rien n'y est construit, lanternes et arche comprises.
- `MAX_DEPTH` = 15 : la rangée de cibles la plus lointaine que la piste admet (une colonne libre derrière). Les cibles d'`ArcheryRange` doivent rester dans ce volume : profondeur ≤ 15, course latérale ≤ 4,5. **Au 2026-12-11, `ArcheryRange` vise encore l'ancien champ (cibles à 27…30 blocs, ± 7)** : c'est la tâche du jeu (T7) qui le ramène aux rangées 7, 11-12 et 15.
- Le stand est fermé : depuis le pas de tir, on ne sort que par la porte.

### Preuves (JUnit `JeuxBuildTest`)

- un seul pas de tir, la parcelle tournée vers le passage (nord) ;
- volume de tir vide ;
- la toile au bout de la piste, sur toute sa largeur ;
- un remplissage depuis le pas de tir ne sort jamais des murs et atteint la porte ;
- la grande cible et l'enseigne de métier sur la façade de la porte ;
- `maitre_du_tir`, `maitre_archer` et le tableau des records ;
- `roofsClimb` et `roofsClosed` vides, `nothingFloats`, `insidePlot`, porte qui donne sur le passage.

`check_blueprints.py` ne s'applique pas ici (il ne lit que des `.blueprint` MineColonies) : le toit est vérifié par `roofsClimb` et `roofsClosed` sur la structure en mémoire.

## Les Entrepôts de la Couronne (`cite/entrepots/Entrepots.java`, id `entrepots_couronne`)

Repère local (façade au sud, sur l'axe), 16 × 18. Sur la parcelle, la façade regarde l'**ouest** du plan : `x_plan = 26 − z_local`, `z_plan = 61 + x_local`.

| Quoi | Local | Note |
|---|---|---|
| Murs | x 1…14, z 2…15 | soubassement de pierre jusqu'au sol + 4, colombages bruns sur crépi ocre jusqu'au sol + 12 |
| Toit | ardoise, deux pentes, pignon sur l'axe, débord 1 | toit sombre : pas de tuile rouge |
| Porte charretière | x 6…9, 4 × 5, vantaux géants `vantail_bois_4x5` et double porte | une lanterne de chaque côté |
| Enseigne | géant `enseigne_entrepots` (16 × 6, Blockbench), x 0…15, sol + 7…+ 12, accrochée devant la façade | toute la largeur du lot |
| Caisses en façade | caisses `caisse_marchandises_*` du kit, empilées contre le mur (z 16) de chaque côté de la porte, 2-3-3-2-1 de haut, face à la rue | 22 caisses |
| Palan | poutre hors du pignon (sol + 17), chaîne, une caisse au crochet au-dessus de l'allée | |
| Dedans | une halle ouverte jusqu'au toit, entraits avec lanternes, rayonnages de caisses et de tonneaux le long des deux murs | |
| Comptoir | bureau du commis en travers de la halle (z 9), le comptoir `interregne:comptoir_entrepots` en son milieu (x 8), tourné vers la porte | posé par la couche « pnj » ; même fenêtre et même stock que `marche_imperial`, mais **pas un quai** des caravanes |
| Commis | `commis_entrepots`, derrière le comptoir (x 8, z 8) | parler au commis ouvre le comptoir le plus proche à 12 blocs (`CommisEntrepots`, enregistré par `Boutiques`), comme un clic dessus |

### Preuves (JUnit `EntrepotsBuildTest`)

- le nom « Entrepôts de la Couronne » dans le plan, la porte sur l'axe (ouest) ;
- un `comptoir_entrepots`, aucun `marche_imperial`, le commis ;
- l'enseigne sur toute la largeur de la façade ;
- au moins 12 caisses en façade, face à la rue ;
- toit d'ardoise, aucune tuile rouge ;
- `roofsClimb` et `roofsClosed` vides, `nothingFloats`, `insidePlot`, porte charretière sur l'axe.

## Annexe : l'ancien stand `cite.sud.StandDeTir`

> **État depuis le plan logique (B1)** : ce n'est plus ce bâtiment qui est posé dans la cité. La parcelle n° 25 a été déplacée et tournée par `plan-circulation.json` (`rect [9, 57, 54, 77]`, `y = 76`, porte en `[9, 67]`, façade à l'ouest, sur l'axe sud) et c'est le stand du chantier des jeux (`cite.jeux.StandDeTir`, id `stand_de_tir`) qui y est construit, avec son propre contrat de tir (`ArcheryRange` : le bloc `pas_de_tir`). Le stand décrit ici (`cite.sud.StandDeTir`, id `sud_stand_de_tir`) reste enregistré sans parcelle. Ses volumes réservés restent valables **dans son repère local** (colonne « Local », vérifiée par `SudBuildTest.archeryRangeZoneMatchesItsDoc`). La colonne « Plan » et le tableau des repères décrivent son **ancienne** parcelle (`rect [26, 66, 71, 86]`, rue au nord) : ils ne correspondent plus à rien dans le monde.

Le bâtiment pose tout ce qui se voit **et réserve** les volumes dont le mini-jeu de tir (cibles mobiles, scores) a besoin, de sorte qu'il n'y ait aucun bloc à déplacer le jour où la logique arrive. Ce fichier décrit ces volumes. Les constantes sont publiques dans `StandDeTir` ; `StandDeTir.lanesInPlan(plan, site)` et `StandDeTir.planBox(site, x0, z0, x1, z1)` les convertissent en coordonnées de plan pour un site donné.

### Repères (ancienne parcelle)

Le stand est dessiné dans son repère local (façade au sud, x le long de la façade, z du fond vers la rue), puis tourné vers sa rue. Sur l'ancienne parcelle, la rue était **au nord** du plan : `entree = nord`, rotation de 180°.

| | |
|---|---|
| Élément du plan (avant B1) | `rect [26, 66, 71, 86]`, `y = 76` |
| Taille locale | 45 × 20 (largeur x, profondeur z) |
| Local → plan (ancienne parcelle) | `x_plan = 70 - x_local`, `z_plan = 85 - z_local` |
| Niveau du sol | `y = 76` (le dernier bloc plein) ; les pieds du tireur sont à `y = 77` |

Dans le jeu, ajouter à `x_plan`, `z_plan` la position où la cité est générée (la fontaine est l'origine du plan : `/interregne cite generer tout <x> <y> <z>`).

### Volumes réservés

Les trois couloirs de tir sont parallèles à la rue (est-ouest). On tire vers l'**ouest** (vers les x du plan qui diminuent).

| Quoi | Local | Plan (ancienne parcelle) |
|---|---|---|
| Ligne de tir | `x = 20` (constante `LINE`) | `x = 50` |
| Couloir 1 | `z 4…6`, `x 20…40` | `z 79…81`, `x 30…50` |
| Couloir 2 | `z 8…10`, `x 20…40` | `z 75…77`, `x 30…50` |
| Couloir 3 | `z 12…14`, `x 20…40` | `z 71…73`, `x 30…50` |
| Cibles fixes (une par couloir, à 20 blocs de la ligne) | `x = 40 = TARGET_X`, milieu du couloir, `y = 79` | `x = 30` |
| Rail des cibles mobiles | `x = 42 = RAIL_X`, `z 3…15` (`RAIL_Z0…RAIL_Z1`) | `x = 28`, `z 70…82` |
| Mur de bottes de paille (pare-balles) | `x 43…44`, `z 2…16`, `y 77…79` | `x 26…27`, `z 69…83` |
| Panneau des scores | `x = 11 = PANEL_X`, `z 6…12`, `y 79…82`, tourné vers `+x` local | `x = 59`, `z 73…79`, `y 79…82`, tourné vers l'ouest |

Les couloirs font 3 blocs de large ; entre eux, des clôtures basses (`z = 3, 7, 11, 15`) servent de séparation. Des bandes de béton au sol marquent la ligne de tir (jaune) et les distances de 10 blocs (blanc) et 20 blocs (rouge) ; des piquets à lanterne les répètent sur les clôtures.

> Le gabarit annoncé par la liste des bâtiments est « pas de tir de 30 blocs » ; la parcelle fait 45 de long, dont 12 pour le club-house, d'où un couloir de 20 blocs de la ligne aux cibles et un pas de tir couvert de 8 blocs derrière la ligne (`x 12…19`).

#### Ce qui doit rester libre

Pour les cibles mobiles et leurs flèches :
- au-dessus de chaque couloir, de `y = 77` à `y = 84` : rien, sauf les piquets des clôtures et leurs lanternes (jusqu'à `y = 79`) ;
- sur le rail et de chaque côté (`x_local 41…43`) : rien d'autre que le rail et ses deux butoirs de pierre ;
- le pas de tir couvert (`x_local 12…19`) a un toit plat à `y = 81` : la ligne de tir est sous ce toit, les flèches partent à l'air libre.

Le rail est un vrai rail vanilla (`minecraft:rail`, axe nord-sud local) posé sur de la pierre lisse, de `z_local 3` à `15`, avec un butoir de pierre à chaque bout. Le mini-jeu peut y faire courir des wagonnets portant une cible, ou ignorer le rail et déplacer des entités : la zone est dégagée dans les deux cas.

#### Le panneau des scores

Une plaque noire (béton noir) encadrée de bois sombre, avec une barre dorée dessous, est incrustée dans le mur est du club-house, face aux couloirs : elle est visible depuis tout le pas de tir. Elle est **vide** : le mini-jeu y écrit le classement (afficheurs de texte ou panneaux) dans le volume `x = 59`, `z 73…79`, `y 79…82` (plan, tournée vers l'ouest). Une enseigne-cible (kit) la surmonte.

### Le maître archer

Le vendeur `maitre_archer` est dans le club-house, derrière son comptoir (local `x = 5, z = 9`, porte au sud de la façade). Son catalogue (`data/interregne/cite_shops/maitre_archer.json`) vend arcs, arbalètes, flèches, de quoi empenner et les arcs de la série RPG. Une inscription au concours, un prix d'entrée ou une remise de lots passeraient par un `ShopBehaviour` enregistré par le chantier du mini-jeu, comme le portier des portails.
