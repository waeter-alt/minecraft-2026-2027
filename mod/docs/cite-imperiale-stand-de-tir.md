# Stand de tir à l'arc (n° 25) : la zone réservée pour le mini-jeu

> **État depuis le plan logique (B1)** : ce n'est plus ce bâtiment qui est posé dans la cité. La parcelle n° 25 a été déplacée et tournée par `plan-circulation.json` (`rect [9, 57, 54, 77]`, `y = 76`, porte en `[9, 67]`, façade à l'ouest, sur l'axe sud) et c'est le stand du chantier des jeux (`cite.jeux.StandDeTir`, id `stand_de_tir`) qui y est construit, avec son propre contrat de tir (`ArcheryRange` : le bloc `pas_de_tir`). Le stand décrit ici (`cite.sud.StandDeTir`, id `sud_stand_de_tir`) reste enregistré sans parcelle. Ses volumes réservés restent valables **dans son repère local** (colonne « Local », vérifiée par `SudBuildTest.archeryRangeZoneMatchesItsDoc`). La colonne « Plan » et le tableau des repères décrivent son **ancienne** parcelle (`rect [26, 66, 71, 86]`, rue au nord) : ils ne correspondent plus à rien dans le monde.

Le bâtiment pose tout ce qui se voit **et réserve** les volumes dont le mini-jeu de tir (cibles mobiles, scores) a besoin, de sorte qu'il n'y ait aucun bloc à déplacer le jour où la logique arrive. Ce fichier décrit ces volumes. Les constantes sont publiques dans `StandDeTir` ; `StandDeTir.lanesInPlan(plan, site)` et `StandDeTir.planBox(site, x0, z0, x1, z1)` les convertissent en coordonnées de plan pour un site donné.

## Repères (ancienne parcelle)

Le stand est dessiné dans son repère local (façade au sud, x le long de la façade, z du fond vers la rue), puis tourné vers sa rue. Sur l'ancienne parcelle, la rue était **au nord** du plan : `entree = nord`, rotation de 180°.

| | |
|---|---|
| Élément du plan (avant B1) | `rect [26, 66, 71, 86]`, `y = 76` |
| Taille locale | 45 × 20 (largeur x, profondeur z) |
| Local → plan (ancienne parcelle) | `x_plan = 70 - x_local`, `z_plan = 85 - z_local` |
| Niveau du sol | `y = 76` (le dernier bloc plein) ; les pieds du tireur sont à `y = 77` |

Dans le jeu, ajouter à `x_plan`, `z_plan` la position où la cité est générée (la fontaine est l'origine du plan : `/interregne cite generer tout <x> <y> <z>`).

## Volumes réservés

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

### Ce qui doit rester libre

Pour les cibles mobiles et leurs flèches :
- au-dessus de chaque couloir, de `y = 77` à `y = 84` : rien, sauf les piquets des clôtures et leurs lanternes (jusqu'à `y = 79`) ;
- sur le rail et de chaque côté (`x_local 41…43`) : rien d'autre que le rail et ses deux butoirs de pierre ;
- le pas de tir couvert (`x_local 12…19`) a un toit plat à `y = 81` : la ligne de tir est sous ce toit, les flèches partent à l'air libre.

Le rail est un vrai rail vanilla (`minecraft:rail`, axe nord-sud local) posé sur de la pierre lisse, de `z_local 3` à `15`, avec un butoir de pierre à chaque bout. Le mini-jeu peut y faire courir des wagonnets portant une cible, ou ignorer le rail et déplacer des entités : la zone est dégagée dans les deux cas.

### Le panneau des scores

Une plaque noire (béton noir) encadrée de bois sombre, avec une barre dorée dessous, est incrustée dans le mur est du club-house, face aux couloirs : elle est visible depuis tout le pas de tir. Elle est **vide** : le mini-jeu y écrit le classement (afficheurs de texte ou panneaux) dans le volume `x = 59`, `z 73…79`, `y 79…82` (plan, tournée vers l'ouest). Une enseigne-cible (kit) la surmonte.

## Le maître archer

Le vendeur `maitre_archer` est dans le club-house, derrière son comptoir (local `x = 5, z = 9`, porte au sud de la façade). Son catalogue (`data/interregne/cite_shops/maitre_archer.json`) vend arcs, arbalètes, flèches, de quoi empenner et les arcs de la série RPG. Une inscription au concours, un prix d'entrée ou une remise de lots passeraient par un `ShopBehaviour` enregistré par le chantier du mini-jeu, comme le portier des portails.
