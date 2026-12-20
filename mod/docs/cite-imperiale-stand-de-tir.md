# Stand de tir à l'arc (n° 25) et Entrepôts de la Couronne (n° 10) : le lot partagé de l'axe sud

> **cite-retouches-1 (2026-12-11).** Le stand devient un bâtiment **fermé**, sur le modèle du stand de tir de Zelda OoT (retours de Duncan du 2026-12-10). Il n'a plus besoin de son champ de 30 blocs en plein air : il cède l'avant de son lot aux **Entrepôts de la Couronne**, le bâtiment des caisses. Ce fichier décrit le **bâtiment** (tâche T6). Le mini-jeu (paiement, arc prêté, cibles, score) a sa propre section, écrite par la tâche du jeu (T7).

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
| Piste | x 8…24, z 4…14, sol de grès, plafond au sol + 9 | lanternes suspendues au plafond le long des murs (sol + 8), fenêtres hautes (sol + 6…+ 7 ; côté nord en x 11, 15, 19, 23) |
| Poutres éclairées | x 10, 14, 18, 22 : poutre de colombage au sol + 6, de z 4 à z 14 | sous chacune, au sol + 5 : `lustre_dore` en z 9, `lanterne_suspendue` en z 5 et z 13 (voir « Éclairage ») |
| Rails des rangées | dalles de pierre noire au sol, à 7, 11, 12 et 15 blocs du pas de tir | décor seulement : ce sont les rangées de la conception |
| Toile de fond | géant `toile_desert` (11 × 8, Blockbench), x 24, z 4…14, sol + 1…+ 8, tournée vers le tireur | ferme toute la piste |
| Arrière | z 0…2 | herbe, fleurs, foin, tonneaux de flèches, une cible de rechange |

### Éclairage (cite-retouches-3)

Duncan trouvait la salle trop sombre sous Solas. La lumière de bloc perd 1 par bloc de distance (Manhattan) : avec les seules lanternes du plafond (sol + 8), les cibles n'avaient que 8 et les coins du couloir 1. Une source doit être à 4 blocs au plus d'une cible, donc **juste au-dessus du volume de tir, au sol + 5** :

- quatre poutres transversales de colombage au sol + 6 (x 10, 14, 18, 22, de z 4 à z 14, comme la poutre de l'arche), chacune avec un `lustre_dore` sur l'axe (z 9) et une `lanterne_suspendue` près de chaque mur (z 5 et z 13), au sol + 5 ; constantes `LAMP_X` et `LAMP_Y` ;
- dans le hall, deux lanternes de plus, au sol + 5 sur une chaîne depuis le plafond : au-dessus du comptoir du maître du tir (x 3, z 6) et au-dessus du pas de tir (x 7, z 9), au-dessus des têtes ;
- la fenêtre nord de x 22 passe en x 23, pour que la poutre de x 22 ne bute pas contre la vitre (fenêtres nord en x 11, 15, 19, 23).

Valeurs calculées source par source (poutres, arche, comptoir et toile comme obstacles) :

| Où | Lumière |
|---|---|
| Centre des plans de cibles x 14 / 18 / 19 / 22, au sol + 1 | 11 / 11 / 10 / 11 |
| Même chose au sol + 2 | 12 / 12 / 11 / 12 |
| Sable de la piste au sol + 1 | 7 au moins (entre deux rangées de lampes), 11 au plus |
| Haut du volume de tir (sol + 4), juste sous une lampe | 14 |
| Devant le comptoir (x 3 et 4, z 7) / pas de tir, au sol + 1 | 10 et 9 / 11 |

Les cibles ressortent sans que le sol éblouisse. GameTest `tirSalleEclairee` (lot `tir`) : le stand est construit sur terrain plat 40 blocs au-dessus des tests du lot, pour ne jamais croiser leurs pistes. Après 40 ticks, il vérifie une lumière de bloc d'au moins 10 au sol + 1 et 11 au sol + 2 au centre de chaque plan, d'au moins 7 sur la piste (grille de 2 blocs) et d'au moins 9 devant le comptoir et sur le pas de tir, puis retire le stand. Ces seuils viennent du calcul, ce ne sont pas des valeurs espérées. Le rendu sous Solas reste à voir en capture (pose `93_interieur_stand_tir`).

### Contrat avec le jeu

- Un seul bloc `pas_de_tir`, posé par le marqueur `interregne:pas_de_tir` (couche « pnj »), tourné vers la piste.
- **Volume de tir vide** : de 1 à `LANE_FREE_END − ANCHOR_X` (16) blocs devant le pas de tir, à ± `LANE_HALF` (5) blocs de l'axe, du sol + 1 au sol + `SHOT_HEIGHT` (4). Rien n'y est construit, lanternes, lustres, poutres et arche comprises : tout l'éclairage est au sol + 5 et au-dessus.
- `MAX_DEPTH` = 15 : la rangée de cibles la plus lointaine que la piste admet (une colonne libre derrière). Les cibles d'`ArcheryRange` restent dans ce volume : profondeur ≤ 15, course latérale ≤ 4,5 (vérifié par `ArcheryRangeTest`).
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

## Le mini-jeu (T7 : `ArcheryGame`, `ArcheryRange`, `ArcheryService`, `TirKit`, `ArcheryClient`)

### Lancer une partie

- Le **maître du tir** (`maitre_du_tir`, au comptoir face à la porte) ouvre la fenêtre du stand : tableau des meilleurs tireurs, record, meilleur score du joueur, prime du record, bouton **Jouer** avec le prix dedans (`PriceButton`, 25 Couronnes).
- Le **maître archer** (`maitre_archer`) ouvre la même fenêtre, avec en plus le bouton de sa boutique (arcs, flèches). Il garde son bouton « Jouer » tant que Duncan n'a pas tranché (le retirer changerait le comportement d'un marchand existant) : les deux PNJ passent par le même `ArcheryGame.start`.
- Contrôles **avant** de prendre une Couronne, dans cet ordre : pas de partie déjà en cours pour ce joueur ; piste libre (un tireur à la fois) ; **deux cases libres** dans l'inventaire principal (« Libère deux cases… ») ; de quoi payer (or porté, puis Banque impériale et ses frais). Le pas de tir est cherché autour du PNJ (14 blocs).
- Après paiement : le stand **prête** l'arc et les flèches, place le joueur au milieu du pas de tir, regard vers la piste (`teleportTo`), le bloque et lance la musique. Titre « Prêt ? », 3 s de préparation, puis le tir.

### Durée de la partie = durée du morceau (cite-retouches-3)

- La musique part au paiement, avec le « Prêt ? », et se termine avec la partie, **sans boucle** : préparation + tir = la longueur exacte du morceau `minijeu/stand_de_tir`.
- La longueur est lue dans le `.ogg` à sa publication et livrée dans `data/interregne/musiques/durees.json` (voir `mod/docs/musiques.md`, « Durées des morceaux ») : 2 761 248 échantillons à 44,1 kHz, 62,6 s, soit **1 252 ticks**. `ArcheryGame.duree()` = 1 252 − 60 de préparation = **1 192 ticks de tir (59,6 s)**. La fenêtre du stand et le décompte de la barre d'action lisent `duree()`.
- Entrée absente de `durees.json` : tir de 1 200 ticks (`DURATION`) et un avertissement au journal ; `checkEnv` signale ce cas comme PROBLÈME.
- Remplacer le morceau : `publishMusique` récrit la durée, la partie suit d'elle-même.
- **Limite connue** : la partie se compte en ticks serveur, le morceau en temps réel. Sous 20 TPS, la partie dure plus que le morceau et finit en silence (à 18 TPS, environ 7 s). Non corrigé (hors du chantier) : question posée à Duncan.
- Question ouverte à Duncan : le morceau couvre aujourd'hui préparation + tir. L'autre lecture (musique au début du tir, tir de 62,6 s) tient en une ligne déplacée dans `ArcheryGame.start` et un `duree()` changé.

### Arc et flèches prêtés (`TirKit`)

- Un arc **incassable**, sans enchantement, et 64 flèches, marqués `CustomData {interregne_tir: true}`.
- L'arc va dans la case sélectionnée de la barre d'action. Si elle était occupée, son objet part dans une case libre ; il **revient** à sa case à la fin, si elle est libre (sinon il reste où il est : rien n'est jamais détruit).
- **Reprise à toute fin de partie** (temps écoulé, abandon, mort, déconnexion, changement de dimension, arrêt) : tous les objets marqués de l'inventaire, de la main secondaire, de l'armure et du curseur.
- Trois filets en plus : un objet marqué jeté revient dans l'inventaire (et disparaît hors partie) ; aucun objet marqué dans le butin d'une mort ; un joueur qui se connecte avec des objets marqués (serveur arrêté en pleine partie) les perd.
- Les flèches de l'arc prêté ne se ramassent pas.
- L'arc prêté ne tire **que** les flèches prêtées (`TirKit.onProjectile`, sur `LivingGetProjectileEvent`) : sans ça, vanilla prendrait d'abord les flèches de la main secondaire puis de la première case qui en contient, souvent celles du joueur, qui seraient jugées puis retirées et perdues. Les 64 flèches tirées, l'arc ne tire plus rien.

### Verrouillage

- **Serveur** (`ArcheryGame.tick`, à chaque tick de la partie, y compris la préparation) : si le joueur s'écarte de plus de 0,3 bloc du pas de tir (ou de 0,6 en hauteur), il y est replacé, regard conservé.
- **Client** (`ArcheryClient`, paquet `ArcheryLockPayload`) : marche, saut et accroupi annulés, vue forcée en **première personne** (la vue d'avant est rendue à la fin). Restent possibles : viser, tirer, ouvrir Échap.
- **Abandon** : maintenir **Maj** 1,5 s (une barre s'affiche au-dessus de la barre d'action) ; le serveur termine la partie sans score.
- Le client se remet à zéro quand le serveur le libère, à la déconnexion (serveur tombé, expulsion) et au changement de niveau (réapparition, dimension) : personne ne reste bloqué dans le monde suivant.

### Les cibles (`ArcheryRange.TARGETS`)

| Cible | Profondeur | Genre | Mouvement | Rayon | Valeur |
|---|---|---|---|---|---|
| rouge (`cible_tir_rouge`) | 7, en x = −2 | `BASCULE` | fixe ; debout 2 à 3 s, couchée 1 à 2 s (tirés par la graine de la partie) | 0,60 | 5 |
| rouge | 7, en x = +2 | `BASCULE` | même rythme, une demi-période plus tard | 0,60 | 5 |
| bleue (`cible_tir_bleue`) | 11 | `GLISSE` | ± 4 blocs, 0,10 bloc/tick | 0,50 | 7 |
| bleue | 12 | `GLISSE` | ± 4 blocs, 0,14 bloc/tick | 0,50 | 7 |
| or (`cible_tir_or`) | 15 | `GLISSE_BASCULE` | ± 4 blocs, 0,18 bloc/tick, couchée 1 s sur 3 | 0,35 | 10 |

- Deux cibles qui peuvent se croiser n'ont jamais la même profondeur ; les deux rouges, à la même profondeur, ne bougent pas et restent à 4 blocs l'une de l'autre.
- Toute cible **touchée se couche 1,5 s**, puis reprend son rythme.
- L'état d'une cible (position, debout ou couchée) est une fonction pure de l'horloge de la partie, de sa graine et du tick de son dernier touché (`ArcheryRange.state`) : serveur, affichage et tests lisent la même réponse.
- Affichage : un `BlockDisplay` par cible (modèles Blockbench du kit, échelle 1, disque à 1,25 bloc du sol), mis à jour tous les deux ticks, interpolé ; la cible bascule en arrière autour de la charnière du pied (85°).

### Jugement et points

- Seules les flèches **tirées avec l'arc prêté** sont jugées (`getWeaponItem` porte la marque) : une flèche d'un autre arc (enchanté, arbalète…) ne compte ni ne casse la série.
- Par flèche, le jeu retient les plans (7, 11, 12, 15) déjà franchis et teste chaque plan franchi depuis le tick précédent, une seule fois, du plus proche au plus lointain. Une cible couchée laisse passer la flèche.
- Une flèche est **close** par son premier touché (elle disparaît), ou une fois un bloc au-delà du dernier plan, plantée ou disparue. Une flèche close sans touché casse la série, une seule fois. Aucune flèche n'est retirée en vol avant d'être close.
- Un touché rapporte la valeur de la couleur (**rouge 5, bleue 7, or 10**) plus le bonus de série (+1 par touche déjà dans la série, +5 au plus).
- Fin du temps : « Score : N » en titre (« Nouveau record ! » le cas échéant), score au tableau (`ArcheryScores`), prime du record (20 Couronnes par point d'avance sur l'ancien record), tableau rafraîchi.
- Musique : `MiniJeuMusique.start(joueur, "stand_de_tir")` au départ (pool `minijeu`), `stop` à toute fin.

### Valeurs à faire valider par Duncan

Prix (25), prime (20 par point d'avance) et barème (5 / 7 / 10, série +5) : le barème garde l'échelle des anciens anneaux (une touche vaut 10 au plus), donc la prime reste du même ordre qu'avant.

### Preuves

- JUnit `ArcheryDureeTest` : préparation + tir = durée du morceau lue dans `durees.json` ; si le `.ogg` synchronisé est présent (`run/client/interregne/musiques/…` ou `run/.env-cache/musiques/`), son en-tête est relu et doit donner la même durée à un tick près (sinon cette partie est sautée et `checkEnv` garantit la cohérence).
- JUnit `ArcheryRangeTest` : état déterministe, aucun chevauchement, cibles dans la piste et sans saut, rythme de chaque genre, bascule de 1,5 s après un touché puis retour au rythme.
- GameTests `JeuxTests`, lot `tir` : `tirPayeEtArcDonne`, `tirRefuseSansPlace`, `tirDeplacementBloque`, `tirScoreSelonLaCouleur`, `tirJugementMultiPlans`, `tirArmeEtrangereIgnoree`, `tirRecordEnregistre`, `tirArcReprisEnFin`, `tirFlechesDuJoueurEpargnees`, `tirSortiePropreMort`, `tirSortiePropreDeconnexion`, `tirMusique` (musique pendant la partie, partie finie à `startTick` + la durée du morceau avec la musique arrêtée à ce tick), `tirSalleEclairee` (éclairage, voir plus haut). Le tireur y est un vrai `ServerPlayer` sur une connexion muette (comme `PnjEditeurTests`) : `makeMockServerPlayerInLevel` l'inscrit à la liste des joueurs, et d'autres mods lui envoient alors des paquets non négociés qui arrêtent le serveur de test ; un `FakePlayer` ne se téléporte pas et ne meurt pas. Les tests pilotent l'horloge par `ArcheryGame.tick` et `judge`, publics.
- UiShot : `tir-*` et `tir-libre-riche` (fenêtre du stand).
- Non testé par un humain en jeu : le ressenti du verrouillage, la lisibilité des cibles depuis le pas de tir et la barre d'abandon restent à voir en partie réelle.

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
