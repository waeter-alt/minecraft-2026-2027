# Conception : cité impériale, retouches n° 1 (stand de tir, Entrepôts de la Couronne, éditeur de PNJ, foule, reliquats B2)

> **Version révisée (2026-12-11)** après les deux critiques (robustesse, conformité). La suite donnée à chaque critique est au §13. Le découpage final en tâches est au §10.
>
> **Emplacement.** La session de révision a de nouveau été refusée par le harnais pour toute écriture dans le worktree (« inside another session's worktree »). Le document reste dans le dossier temporaire et **n'est pas commité**. **T0 le copie tel quel à `docs/oneshot/cite-retouches-1-conception.md` dans le worktree et le commite seul, dans un commit à part** (ou la session principale le fait si T0 est refusée aussi).

Fiche : `.claude/oneshot/cite-retouches-1/fiche.md`. Branche `feature/cite-b2c`, worktree `.claude/worktrees/cite-b2c`. HEAD de départ `5d2e132f`, en retard de 164 commits sur `origin/main` (relevé le 2026-12-10 à 23:38Z).

Ce document a été rédigé en lecture seule du code, sans tâche lourde. Les numéros de ligne sont ceux d'avant le merge de `main`.

---

## 0. À lire d'abord : points impossibles, contradictoires ou à faire trancher par Duncan

Aucun de ces points n'est contourné. Chacun figure aussi dans « questions ».

1. **Portail d'arène : il ne peut pas « téléporter » sans une décision hors périmètre.**
   - Les 7 arènes n'existent que dans le monde séparé « Arene Semaine ». Aucune dimension d'arène n'existe, ni sur le serveur de la cité, ni dans `origin/main` : on n'y trouve que `atelier/docs/arene_*.md` et le mod `atelier/donjon/arene`.
   - Toutes les destinations de `cite_portails.json` sont vides. Le fichier prévient lui-même que recopier les coordonnées d'« Arene Semaine » dans l'overworld enverrait le joueur au mauvais endroit.
   - Le choix est la question Q11 du rapport B2c (§7), que la fiche met **hors périmètre**.
   - **Conception** : aucune destination ne change. Le portail garde l'inscription à la file du jour, avec un message clair. Le rapport marque ce reliquat « bloqué par Q11 ».
2. **`check_blueprints.py` ne s'applique pas au toit du stand.**
   - Ce script ne lit que des `.blueprint` MineColonies. Les bâtiments de la cité, eux, sont dessinés en Java (`CiteStructure`).
   - **Preuve équivalente**, déjà utilisée de B1 à B2c : `CiteChecks.roofsClimb` et `CiteChecks.roofsClosed`, sur la structure en mémoire.
   - On lance quand même `check_blueprints.py` pour le journal, sans en faire une preuve du toit.
3. **Emplacement des Entrepôts de la Couronne.**
   - Le plan logique n'a plus aucun lot libre au bord de l'axe sud. `plan-circulation.json` le dit : « aucune place libre plus loin dans l'enceinte hors zones réservées ».
   - La fiche réserve à Duncan tout retrait d'un élément visible.
   - **Proposition, qui ne retire rien** : le stand de tir devient un bâtiment fermé et n'a plus besoin de son champ de 30 blocs en plein air. Son lot effectif, `[9, 57, 54, 77]` (46 × 21, porte sur l'axe sud en x = 9), est donc **partagé en trois bandes** (cotes révisées, §3.3) :
     - passage de 3 blocs le long du bord nord, sur toute la longueur : x 9…54, z 57…59 ;
     - Entrepôts à l'avant, sur l'axe : x 9…26, z 60…77, soit **18 × 18** ;
     - stand fermé à l'arrière : x 27…54, z 60…77, soit **28 × 18**, porte sur le passage.
   - Le stand perd ainsi sa façade sur l'axe. Duncan doit valider (question). Repli au §3.3.
4. **Toit rouge du stand.** La mémoire `feedback-cite-lisibilite-gameplay` (2026-12-03) réserve les toits rouges aux maisons. La fiche du 2026-12-10, d'après la capture OoT, demande un toit rouge pour le stand. La demande la plus récente l'emporte : toit rouge, et le conflit est signalé.
5. **Deux PNJ au stand.**
   - Aujourd'hui, `maitre_archer` ouvre `ArcheryScreen`, qui sert à la fois à jouer et à sa boutique. Changer ce comportement est une décision réservée.
   - **Conception** : un **nouveau** PNJ, `maitre_du_tir`, lance les parties. `maitre_archer` ne change pas et sert de vendeur de matériel.
   - **Conséquence assumée tant que Duncan n'a pas tranché** : `maitre_archer` garde son bouton « Jouer » (`Jeux.java:39`, `ShopBehaviour` de `ArcheryService.VENDOR`), donc deux PNJ peuvent lancer une partie. Les deux passent par le même `ArcheryService.start`, avec les mêmes contrôles. Retirer ce bouton change le comportement d'un marchand existant : question.
6. **Prix et prime** : `FEE = 25` et `PRIME_PER_POINT = 20` ne changent pas (décisions réservées, question). Pour que la **récompense réelle** ne change pas non plus, le barème garde l'ordre de grandeur actuel (une touche vaut 10 au plus, série +5 au plus) : voir §2.4.
7. **Mesure de performance avec un client caché.**
   - Le client de test est caché et plafonné à 30 i/s (`ArrierePlan.FPS_MAX`, sur `main`). Un FPS brut n'y veut rien dire.
   - On réutilise `ShaderBench` (sur `main`) : il mesure le temps GPU par image avec des requêtes OpenGL et relève le plafond à 240 pendant la mesure.
   - On l'étend au temps CPU par image et au MSPT du serveur intégré (§6.4). Le rapport donne ces grandeurs et explique pourquoi elles remplacent un « FPS ».
8. **« Nom à jour partout » touche aussi le bloc `interregne:marche_imperial`.**
   - `ImperialMarketSeed` pose ce bloc au spawn de chaque monde neuf, hors de la cité, comme arrivée des caravanes.
   - On renomme son nom affiché, pas son identifiant. Le bloc isolé du spawn s'appellera donc aussi « Entrepôts de la Couronne ». À confirmer (faible enjeu).
   - **Le comptoir posé dans la cité n'est pas ce bloc-là** (§3.2) : c'est un bloc frère, `interregne:comptoir_entrepots`, qui ouvre la même fenêtre sur le même stock mais **n'est pas un quai** des caravanes. Sinon `ImperialGate` (le quai le plus proche d'abord) ferait tracer à une colonie proche une route impériale permanente jusqu'à l'intérieur de la cité, à travers ses remparts (`RouteEnds.of` ne protège que les colonies). Faire arriver les caravanes à une porte de la cité serait une décision de Duncan (question).
9. **Reliquat des 266 fichiers « modifiés » par les fins de ligne.**
   - Ces fichiers sont dans le worktree `cite-b2a`, **pas dans `cite-b2c`**. Leur index est en LF, et `git diff` est vide : seul l'état de stat est sale.
   - Dans `cite-b2c`, aucun fichier `i/crlf`.
   - La cause : `gen_kit.py` écrit en LF, alors que `core.autocrlf=true` attend du CRLF.
   - Correction (R6) : un `.gitattributes` en `eol=lf` pour les JSON générés, en commit isolé, sans toucher au worktree `cite-b2a`.
10. **Valeurs en points par couleur.** La fiche ne les réserve pas, mais elles fixent la prime du record, qui l'est. Proposition au §2.4, à l'échelle actuelle, à valider avec le prix (question).
11. **`tools/gametest_repete.sh` n'existe pas sur `main`** : on ne le trouve que sur les branches non mergées `feature/arenes-gameplay` et `feature/mode-pvp`. T0 le rapatrie tel quel (`git show feature/arenes-gameplay:mod/tools/gametest_repete.sh`), dans un commit à part. Le script compte les fichiers non suivis de `mod/` comme « arbre non propre ». `CineShot.java`, que la fiche interdit de commiter ou de supprimer, le rend donc toujours sale. Le contrôle final accepte ce seul écart et le rapport le dit. Tout autre fichier non suivi ou modifié reste bloquant.

---

## 1. Ordre de travail et dépendances

```
T0  merge origin/main + base verte + copie de ce document + gametest_repete.sh + .gitattributes (R6)
 ├─> T2  reliquats code ─────────────────────────────┐
 ├─> T3  reliquats cité                              │
 ├─> T8  musique de mini-jeu (+ R5 Small Ships)      │
 └─> T5  assets Blockbench + nouveaux PNJ            │
       ├─> T9  renommage + comptoir non-quai ─┬──────┴─> T10 éditeur de PNJ ──┐
       │                                      └─> T6  plan + bâtiments        │
       │                                            └─> T7 mini-jeu (après T8 aussi)
       └─> T11a foule : logique ──────────────────────────────────────────────┴─> T11b foule : rendu, branchement éditeur, mesure
T12 Cite_test_80 régénéré + publié (après T2, T3, T7, T11b)
```

Les reliquats (T2, T3) passent en premier, conformément à la fiche. Le §10 attribue chaque fichier à une seule tâche parmi celles qui tournent en parallèle ; une tâche qui en suit une autre peut reprendre ses fichiers.

---

## 2. Stand de tir fermé et mini-jeu

### 2.1 Existant (lu)

**Bâtiment** : `cite/jeux/StandDeTir.java` (561 lignes), id `stand_de_tir`, lié à l'élément `stand_de_tir_a_l_arc` par `Jeux.register`.
- Repère canonique : 45 × 20, piste vers +x.
- Composition : loge à colombages, pergola, gradins, pelouse de 30 blocs, butte, palissades, arc géant, toit vert.
- `pas_de_tir` posé en (13, 9).
- `cite/sud/StandDeTir.java` est une ancienne version, enregistrée mais liée à aucun élément. On n'y touche pas.

**Jeu** : `ArcheryGame`, `ArcheryRange`, `ArcheryService`, `ArcheryScores` (SavedData, prime de 20 par point d'avance), `ArcheryBoard`, `ArcheryScreen`, payloads `Archery*`.
- 4 cibles identiques (`BlockDisplay` de `cible_tir`) glissent à 27-30 blocs.
- Points à la précision (anneaux 10, 7, 5, 3), bonus de série jusqu'à +5.
- On abandonne si l'on s'éloigne à plus de 4,5 blocs.
- Pas d'arc fourni, pas de verrouillage, pas de vue imposée.

**Preuves existantes** : GameTests dans `JeuxTests` (lot `tir`), cibles UiShot `tir-*` et `tir-libre-riche`.

### 2.2 Bâtiment (T6)

`cite/jeux/StandDeTir.java` est réécrit pour un lot de **28 × 18** (x 27…54, z 60…77) : l'arrière du lot partagé, au sud du passage du §3.3. Sa porte donne sur ce passage, au nord.

**Extérieur**
- Colombages sur soubassement de briques, toit rouge.
- **Grande enseigne cible** (géant Blockbench `enseigne_cible`, posé par `Geant.put`) à la place de l'arc géant.
- Fanions et lanternes.
- Bâtiment entièrement fermé : plus de pelouse, de gradins, de pergola ni de palissades.

**Intérieur** (bois et briques)
- Hall d'entrée de 7 blocs : comptoir du `maitre_du_tir` face à la porte, coin boutique du `maitre_archer` (étal d'arcs, râtelier), tableau des records (même marqueur qu'aujourd'hui).
- Pas de tir au bord du hall, sous une arche basse qui cadre la vue en première personne.
- Piste fermée de 18 blocs de long et 11 de large, plafond à 8.
- Toile de fond `toile_desert` (géant Blockbench, désert peint) sur tout le mur du fond.
- Lampes hautes, rien dans le volume de tir.

**Contrat géométrique avec le jeu** (repère local)
- Pas de tir en (7, 9).
- Rangées de cibles à 7, 11-12 et 15 blocs (profondeurs exactes au §2.3).
- Piste de ±4,5 blocs autour de l'axe.
- Rien de construit entre le sol et sol + 4 dans ce volume.

Ces constantes appartiennent à `ArcheryRange` (T7). T6 les lit, il ne les recopie pas.

**Marqueurs** : `maitre_du_tir`, `maitre_archer`, `pas_de_tir`. Tout le lot compte comme intérieur pour la foule.

### 2.3 Mini-jeu (T7)

Fichiers modifiés :
- `ArcheryGame`, `ArcheryRange`, `ArcheryService` ;
- `ArcheryActionPayload` (action `QUIT`) ;
- `ArcheryStatePayload` si besoin ;
- `JeuxTests`.

Fichiers nouveaux :
- `ArcheryLockPayload` (du serveur vers le client) ;
- `TirKit` (arc et flèches marqués) ;
- `client/cite/ArcheryClient`.

**Lancement**
- `maitre_du_tir` lance une partie. Son `ShopBehaviour` est déclaré dans `Jeux.registerPayloads` et ouvre `ArcheryScreen`. `maitre_archer` garde provisoirement son bouton « Jouer » (§0.5) ; les deux passent par le même `ArcheryService.start`.
- Le prix est **dans** le bouton (`PriceButton`).
- `ArcheryScreen.openForUiShot(String)` garde sa signature : T7 ne touche pas à `UiScenarios` (T10 le possède). Une nouvelle variante passe par une nouvelle valeur de la chaîne.
- Vérifications avant paiement, sans débit si l'une échoue :
  1. pas de partie déjà en cours ;
  2. piste libre ;
  3. **2 cases libres dans l'inventaire principal** (sinon « Libérez deux cases ») : une pour les flèches, une pour l'objet de la case sélectionnée (voir « Arc et flèches ») ;
  4. bourse suffisante.
- Paiement par `Wallet.pay`. Le joueur n'a plus à se placer lui-même : c'est le jeu qui le place.

**Placement et verrouillage**
- Le serveur :
  - place le joueur au centre du pas de tir, regard vers la piste, par `ServerPlayer.teleportTo` (qui marche aussi pour les joueurs de test) ;
  - envoie `ArcheryLockPayload(true, x, y, z, yaw)` ;
  - à chaque tick **de la partie** (`ArcheryGame.tick`, appelé par `LevelTickEvent`, pas par un `PlayerTickEvent`), si la dérive horizontale dépasse 0,3 bloc, replace le joueur par `teleportTo` en gardant son regard.
- Le client (`ArcheryClient`) :
  - annule déplacement, saut et accroupi (`MovementInputUpdateEvent`) ;
  - force `CameraType.FIRST_PERSON` à chaque tick ;
  - rétablit la vue au déverrouillage ;
  - **se réinitialise à la déconnexion** (`ClientPlayerNetworkEvent.LoggingOut`, même motif que `ClientMusic.onLogout` et `ClientTreasury.onLogout`) et au changement de niveau : un serveur qui tombe ou expulse en pleine partie ne laisse jamais le joueur bloqué dans le monde suivant.
- Restent possibles : viser, tirer, ouvrir Échap.
- **Abandon** : maintenir Maj 1,5 s, avec une barre affichée. Vérifié côté serveur, sans score.
- **Testabilité** : `tick(ServerLevel, ServerPlayer)` devient public, comme `judge`. Les GameTests l'appellent directement avec une horloge donnée.

**Arc et flèches**
- Un `minecraft:bow` incassable, sans enchantement, et 64 `minecraft:arrow`, marqués `CustomData {interregne_tir: 1}`.
- L'arc va dans la case sélectionnée de la barre d'action. Si elle est occupée, son objet part dans une case libre de l'inventaire principal ; la partie retient les deux cases. À la fin, l'objet revient à sa case s'il est encore là et si la case est libre ; sinon il reste où il est (rien n'est jamais détruit).
- **Seules les flèches tirées avec l'arc marqué comptent** : `AbstractArrow.getWeaponItem()` doit porter la marque. Une flèche d'une autre arme (arc enchanté, arbalète à tir multiple) n'est ni jugée ni pénalisante : elle ne gonfle pas le score et ne casse pas la série.
- Les flèches tirées avec l'arc marqué passent en `pickup = DISALLOWED` à leur apparition. Elles ne sont **pas** retirées en vol : on les retire quand elles sont plantées (`inGround`) ou une fois au-delà du dernier plan de cibles.
- **Reprise à toute fin de partie** (normale, abandon, mort, déconnexion, changement de dimension, `clearAll`) : `TirKit.reprendre` retire les objets marqués de l'inventaire, de la main secondaire et du curseur, puis rend l'objet déplacé.
- **Filets de sécurité** :
  - `ItemTossEvent` annule le jet d'un objet marqué ;
  - `LivingDropsEvent` retire les objets marqués du butin ;
  - `PlayerLoggedInEvent` balaie l'inventaire (cas d'un crash).

**Cibles** : 5 cibles typées dans `ArcheryRange.TARGETS`. **Deux cibles n'ont jamais la même profondeur si elles peuvent se croiser** : les deux bleues sont à 11 et 12 blocs (aujourd'hui, le code évite déjà le croisement en donnant à chaque cible sa profondeur). Les deux rouges sont fixes, à la même profondeur mais à x = −2 et x = +2 : elles ne bougent pas latéralement et restent à 4 blocs l'une de l'autre, plus que la somme de leurs rayons.

| Rangée | Profondeur | Genre | Couleur (bloc Blockbench) | Mouvement | Rayon |
|---|---|---|---|---|---|
| 1 | 7 | `BASCULE` | rouge, `cible_tir_rouge` | fixe en x = −2 ; debout 2 à 3 s, couchée 1 à 2 s (graine) ; se couche 1,5 s quand on la touche | 0,60 |
| 1 | 7 | `BASCULE` | rouge | fixe en x = +2 ; idem, en décalage de phase | 0,60 |
| 2 | 11 | `GLISSE` | bleue, `cible_tir_bleue` | ±4 blocs, 0,10 bloc/tick | 0,50 |
| 2 | 12 | `GLISSE` | bleue | ±4 blocs, 0,14 bloc/tick, en opposition | 0,50 |
| 3 | 15 | `GLISSE_BASCULE` | or, `cible_tir_or` | va-et-vient rapide (0,18), couchée 1 s sur 3 | 0,35 |

- Le basculement est une rotation du `BlockDisplay` autour de son arête basse (`left_rotation` interpolée), comme la glissade actuelle.
- **État d'une cible** = fonction de l'horloge, de la graine **et du journal des touchés de la partie** : `ArcheryGame` garde, par cible, le tick de son dernier touché. `ArcheryRange.state(i, clock, seed, lastHit)` est pure. Serveur, affichage et tests lisent tous ce même état ; rien n'est déduit d'ailleurs.

**Jugement des flèches** (réécrit : le jugement actuel s'arrête au premier plan franchi)
- Aujourd'hui, `judge` marque une flèche « jugée » dès qu'elle franchit un plan sans toucher, puis ne la teste plus jamais. Avec des rangées à 7, 11-12 et 15 blocs, une flèche (environ 3 blocs par tick) franchit les plans à des ticks différents : toute flèche visant une bleue ou l'or serait comptée ratée en passant la rangée 1. Le défaut était caché tant que les 4 cibles étaient à 27-30 blocs.
- **Nouveau jugement** : par flèche, l'ensemble des plans déjà franchis (un masque de bits). À chaque tick, on teste chaque plan franchi entre la position précédente et la position actuelle, **une seule fois par plan**.
- La flèche est **close** :
  - sur un touché (le premier touché l'emporte ; la flèche est alors retirée) ;
  - ou une fois au-delà du dernier plan (15 + 1), plantée, ou disparue.
- **Une flèche close sans aucun touché casse la série** (une seule fois par flèche). Une flèche qui passe à côté d'une rouge pour aller toucher l'or ne casse rien : elle compte comme un touché de l'or.
- Une cible couchée ne peut pas être touchée : la flèche la traverse et continue.

**Points** : la couleur donne la valeur.
- Un touché sur une cible **dressée**, à moins de son rayon du centre, rapporte la valeur de la couleur, plus le bonus de série actuel (+1 par touche déjà dans la série, +5 au plus, inchangé).
- La précision par anneaux disparaît : `TargetKind.value()` remplace `points(distance)`.

**Score, record et musique**
- `ArcheryScores.submit` ne change pas : titre « Score : N », « Nouveau record ! » quand c'est le cas, `ArcheryBoard` rafraîchi.
- Musique : `MiniJeuMusique.start(player, "stand_de_tir")` au départ, `stop` à toute fin.
- Durée : préparation de 3 s, puis 60 s de jeu.

### 2.4 Valeurs proposées (à valider)

- **Rouge 5, bleue 7, or 10**, réglables dans `ArcheryRange.TargetKind`. C'est l'échelle des anneaux actuels (10, 7, 5, 3) : une touche vaut toujours 10 au plus, série +5 au plus. Une partie rapporte donc le même ordre de points qu'aujourd'hui, et la prime de record (20 × l'avance, record de départ à 0) garde son ordre de grandeur.
- Un premier jet (rouge 10, bleue 25, or 50) aurait multiplié la prime par 3 à 5 sans décision de Duncan : écarté.
- Prix d'une partie (25) et prime (20 par point d'avance) : inchangés. Les deux, et le barème, restent des questions pour Duncan.

### 2.5 Musique de mini-jeu (T8)

**Téléchargement** (accordé par la fiche), dans `$TEMP/cite-retouches-1/musique/`, hors du dépôt :
1. `yt-dlp -f bestaudio -o "source.%(ext)s" <url>` ;
2. `ffmpeg -i source.* -vn -ac 2 -ar 44100 -c:a libvorbis -q:a 5 stand_de_tir.ogg`.

yt-dlp et ffmpeg sont installés (winget, vérifié).

**Publication**
1. Dans `env.gradle`, la tâche `publishMusique` accepte la pool `minijeu` : liste (l. 498), usage (l. 489 et 496), message de `checkEnv` (l. 403).
2. `./gradlew publishMusique -Pfichier=<.ogg> -Ppool=minijeu -Pnom=stand_de_tir`.
3. Commit de `launcher/pack/interregne/musiques/`.
4. `launcher/scripts/refresh-index.ps1`, puis commit de l'index.

**Code**
- `TrackPools.MINIGAME = "minijeu"`.
- `MusicSource.MINIGAME`, la source la plus forte.
- `MiniJeuMusicPayload(boolean on, String track)`, enregistré dans `MusicNetwork`.
- `ClientMusic` lit la nouvelle pool (l. 277). Tant que `on` est vrai, la piste joue en boucle et coupe la cité et la musique vanilla (fondu `Fade`).
- L'état « mini-jeu » de `ClientMusic` est remis à zéro dans `ClientMusic.onLogout` (l. 242), qui existe déjà : la musique du tir ne survit jamais à une déconnexion ou à un serveur tombé.
- Côté serveur, `music/MiniJeuMusique.java` porte `start`, `stop` et `playing`.
- Pool vide : partie en silence, et un seul avertissement dans le journal.

**Preuves**
- `checkEnv` sans musique locale, et le morceau est téléchargé par `syncEnv`.
- `TrackPoolsTest` couvre la pool `minijeu`.
- GameTest `tirMusique`.
- Au contrôle d'intégration, `/musique` affiche « Mini-jeu » pendant une partie lancée par PlayDriver.
- Doc mise à jour : `mod/docs/musiques.md`, **et le `CLAUDE.md` du projet** (section « Nouveau morceau de musique » : `-Ppool=cite|colonie|creatif|minijeu`), comme le CLAUDE.md l'exige dans la même PR pour toute nouvelle catégorie.

**R5 (Small Ships `client` → `both`) revient aussi à T8**, parce qu'il touche les mêmes fichiers du launcher : `mod/env/mods.txt`, le `side` de `launcher/pack/mods/<small ships>.pw.toml` s'il le faut, puis un seul `refresh-index.ps1` pour les deux changements.

---

## 3. Entrepôts de la Couronne

### 3.1 Existant (lu)

- Le bloc `interregne:marche_imperial` (`region/Crates.MARCHE`, `region/MarketBlock`) ouvre `MarketScreen`, titrée « Marché impérial ». Ses prix suivent le stock (`ImperialMarket`).
- Poser le bloc l'enregistre dans `MarketSites` (`onPlace`), ce qui en fait une **arrivée des caravanes** (`ImperialGate`).
- **Aucun bâtiment de la cité ne le porte.** Le crieur parle d'un « Marché impérial » qui n'existe pas sur place.
- La « landmark » de la fiche est dans l'ancien générateur `citadel/CitadelPlan.java` (l. 406-409).
- Autres occurrences du nom :
  - langues : `lang/fr_fr.json` l. 233, `en_us.json` l. 33 ;
  - écrans : `MarketScreen` l. 47, `client/hut/RelaisBody` l. 125 et 136 ;
  - commerce : `CommerceCommands`, `ImperialRoutes`, `ImperialGate`, `ImperialMarketSeed`, `RelaisDesk`, `Relais*Payload` ;
  - `Config.java` (commentaires) et `RouteButtonTests` ;
  - docs : `cite-imperiale-batiments.md`, `boucle-de-jeu-colonies.md`, `plan-de-test-playtest.md`, `passation-cite-b2b.md`, `outils-de-test.md`, `launcher/serveur/LISEZMOI.md` ;
  - `tools/cite_imperiale/concepts.json` et `maquette-boutiques.html`.

### 3.2 Bâtiment (T6)

Nouvelle structure `cite/entrepots/Entrepots.java` (id `entrepots_couronne`, couche `batiments`), liée à un nouvel élément `entrepots_de_la_couronne` : lot de **18 × 18** à l'avant (x 9…26, z 60…77), porte sur l'axe sud.

**Reconnaissable au premier coup d'œil**
- Halle à porte charretière ouverte sur l'axe.
- **Enseigne énorme** « ENTREPÔTS DE LA COURONNE » (géant Blockbench `enseigne_entrepots` : couronne et lettrage) sur toute la largeur de la façade.
- **Caisses empilées en façade**, 2 à 3 de haut, prises au kit `caisse_marchandises_*`.
- Palan et poulie.
- Toit sans tuile rouge, en bardeaux sombres ou en ardoise.

**Dedans**
- Le **comptoir** posé par `site.counter` est le bloc frère `interregne:comptoir_entrepots` (T9), **pas** `marche_imperial` :
  - `MarketBlock` reçoit un drapeau `dock` dans son constructeur. `marche_imperial` garde `dock = true`, sans aucun changement de comportement. `comptoir_entrepots` a `dock = false`.
  - Avec `dock = false`, ni `onPlace` ni `useWithoutItem` n'appellent `MarketSites.add` : le comptoir n'est jamais un quai, et `ImperialGate` ne le voit pas. Aucune route impériale ne vise la cité ; le quai par défaut des colonies ne change pas.
  - Même fenêtre (`MarketScreen`), même stock (`ImperialMarket`, commun à tous les marchés), même `onAction` (qui teste `instanceof MarketBlock`).
  - Même modèle que `marche_imperial` (blockstate qui pointe sur son modèle), onglet « Cité impériale ».
  - Faire arriver les caravanes à une porte de la cité reste une décision de Duncan (question).
- Le commis `commis_entrepots` (§3.4).
- Des rayonnages.

Tout le lot compte comme intérieur pour la foule.

### 3.3 Plan (T6)

**`plan.json`** : le stand est rétréci à l'arrière, et l'élément « Entrepôts de la Couronne » (`batiment`) est ajouté à l'avant.

**Cotes du lot partagé** `[9, 57, 54, 77]` (corrigées : la première version faisait passer le passage à travers les Entrepôts) :

| Bande | x | z | Taille |
|---|---|---|---|
| Passage vers le stand | 9…54 | 57…59 | 46 × 3 |
| Entrepôts de la Couronne | 9…26 | 60…77 | 18 × 18 |
| Stand de tir | 27…54 | 60…77 | 28 × 18 |

**`plan-circulation.json`**
- Entrée `entrepots_de_la_couronne` : `service`, porte sur l'axe sud (x = 9, z ≈ 68), façade ouest, `regarde: axe_sud`.
- Le stand prend une nouvelle porte sur sa façade nord (z = 60), desservie par le passage z 57…59, tracé dans `chemins` depuis l'axe (x = 9).
- Les deux lots ne se recouvrent pas, et le passage ne recouvre aucun lot.

**Repli**, si `check_plan_logique.py` refuse : le stand garde sa porte en façade ouest, et les Entrepôts prennent la moitié nord du lot, sur l'axe. Rien de visible n'est retiré. Le choix fait est noté dans le rapport et dans les questions.

**`concepts.json`** : un nouveau concept « Entrepôts », et le concept du stand mis à jour. Le concept `etals_du_marche` perd sa parenthèse « (Marché impérial) » (renommage fait ici par T6, propriétaire du fichier).

**Contrôles**
- `check_plan_logique.py --variante toutes` et `test_check_plan_logique.py` à 0 ;
- `check_concepts.py` à 0 ;
- `CitePlanExport`, puis contrôleur sur `--res build/cite-plan-effectif` ;
- **`reduire_plan.py --verifier` mis à jour sur le plan final (R14)**.

### 3.4 Renommage et comptoir non-quai (T9 ; le plan et `concepts.json` reviennent à T6)

- **Bloc** : nom affiché « Entrepôts de la Couronne » (fr) et « Crown Warehouses » (en). L'identifiant ne change pas. Nouveau bloc `comptoir_entrepots` (§3.2) : même nom affiché, enregistré dans `region/Crates.java`, drapeau `dock` dans `MarketBlock`.
- **`MarketBlock.open(ServerPlayer, BlockPos)`** devient public (T9, propriétaire de `MarketBlock`) ; T6 l'appelle depuis le commis.
- **Textes joueurs** :
  - titre de `MarketScreen` ;
  - réplique de `CrieurMarche` : « Aux Entrepôts de la Couronne… » (texte demandé par la fiche, pas de changement de comportement) ;
  - `RelaisBody`, `RelaisDesk`, `ImperialRoutes`, `CommerceCommands` ;
  - **`region/RegionCommands.java:116`** (« Marché impérial : » dans le stock affiché), oublié dans la première version.
- **Javadoc** : `ImperialGate`, `ImperialMarketSeed`, `MarketBlock`, `ImperialMarket`, `Crates`, `Relais*Payload`, `network/OpenMarketPayload`, `RouteButtonTests`, `src/test/.../routes/AllianceRoadTest.java`, `citadel/CitadelPlan.java` (landmark).
- **Docs** : `cite-imperiale-batiments.md` (la ligne 10 est **réécrite** : le n° 10 n'est plus « étals du croissant » mais le bâtiment des Entrepôts sur l'axe sud ; les étals restent les étals du marché), `boucle-de-jeu-colonies.md`, `plan-de-test-playtest.md`, `plan-semaine-retours-playtest-ariuk.md`, `launcher/serveur/LISEZMOI.md`, `maquette-boutiques.html`.
- Docs renommées par une autre tâche, propriétaire du fichier : `passation-cite-b2b.md` par T3, `outils-de-test.md` par T11b, `concepts.json` par T6.
- **Exceptions, non touchées, listées dans le rapport** :
  - `Config.java` et `mod/env/config/interregne-server.toml` (commentaires générés depuis `Config`) : la branche `recolte-caisses` modifie les deux ;
  - `network/RegionActionPayload.java` (Javadoc) : modifié par `recolte-caisses`, et c'est le Dépôt, que ce chantier ne touche pas ;
  - l'historique `docs/oneshot/*`.
- **Commis** : `commis_entrepots` est ajouté à `Vendors` par T5. Son `ShopBehaviour` (dans `cite/entrepots/`, par T6) appelle `MarketBlock.open` sur le comptoir le plus proche à moins de 12 blocs. S'il n'en trouve pas, il dit une réplique.
- **Preuves** :
  - `git grep -n "Marché impérial" -- . ':!docs/oneshot' ':!mod/src/main/java/fr/kodistan/interregne/Config.java' ':!mod/env/config/interregne-server.toml' ':!mod/src/main/java/fr/kodistan/interregne/network/RegionActionPayload.java'` ne renvoie rien, une fois T3, T6, T9 et T11b faites (T9 le lance sur ses fichiers, le contrôle final sur tout) ;
  - GameTest `entrepotsComptoirNestPasUnQuai` (T9) : poser `comptoir_entrepots`, l'utiliser, puis `MarketSites` ne le contient pas et `ImperialGate` renvoie le même quai qu'avant ; poser `marche_imperial` l'inscrit toujours ;
  - **carte** : la carte de la cité (`tools/cite_map.sh`, `CiteMapScenario`) lit les noms du plan ; T6 vérifie dans `plan.json` et `build/cite-plan-effectif` que l'élément porte « Entrepôts de la Couronne », et la capture de la carte est refaite au contrôle d'intégration.

### 3.5 Preuves

- **JUnit `EntrepotsBuildTest`** :
  - le comptoir `comptoir_entrepots` est présent, et aucun `marche_imperial` ;
  - l'enseigne est sur la façade côté axe ;
  - au moins 12 caisses ont leur face ouest à l'air ;
  - `roofsClimb` et `roofsClosed` sont vides ;
  - `doorOnEntrance` et `nothingFloats` passent.
- **GameTest `entrepotsComptoirNestPasUnQuai`** (T9, §3.4). L'ancien `entrepotsMarketIsADock` est abandonné : il prouvait justement le défaut.
- **RouteShot** : depuis l'axe sud à 40 puis à 20 blocs, façade, intérieur, dos.

---

## 4. Éditeur de PNJ (T10)

### 4.1 Existant (lu)

- Les PNJ sont des `ShopkeeperEntity` qui portent une clé de marqueur (`interregne_cite`).
- `CiteSpawns.apply` est le **seul point** où une régénération pose un PNJ : il retire l'ancien qui porte la même clé, puis calcule la position (`standing`) et le lacet.
- L'origine de la cité n'est pas sauvegardée. La clé est le seul repère stable.

### 4.2 Données

- **SavedData `cite/editeur/PnjPositions`** : à chaque clé correspondent un **écart** (dx, dy, dz) en doubles, au pas de 1/16, **relatif au point que donne le marqueur**, et un lacet absolu.
  - Pourquoi un écart : il survit à une régénération à une autre origine et suit le bâtiment si le plan le déplace un peu.
- **`CiteSpawns.apply`** fait son calcul habituel, puis, si la clé a une entrée, applique base + écart et le lacet enregistré, **sans** passer par `standing()`.
- **Base dans l'entité** : la base (position et lacet d'origine) est aussi écrite dans `interregne_cite_base`. L'éditeur calcule ainsi l'écart et peut revenir à l'origine sans relire le plan.
- **Survie à une régénération dans un monde neuf** (corrigé : la première version ne la tenait que dans le même monde). Le flux réel est : Duncan édite dans `run/client` (monde `Cite_test_80`), puis la cité est régénérée par `cite_test_world.sh` dans `run/server`, un autre monde. Le SavedData seul ne suffit donc pas. Trois sources, lues **à la génération** par `CiteSpawns.apply` et fusionnées dans cet ordre (la dernière l'emporte par clé) :
  1. le fichier livré `src/main/resources/interregne/cite_imperiale/pnj-positions.json` (dans le jar, donc partagé avec Luca par git) ;
  2. le fichier du serveur `<dossier du jeu>/interregne/cite-pnj-positions.json` (édition sur un vrai serveur) ;
  3. le SavedData du monde.
- **Écriture à chaque enregistrement** :
  - SavedData du monde, et fichier 2 du côté **serveur** (intégré en solo), pas du client ;
  - **en dev uniquement**, directement dans le fichier livré du dépôt : `build.gradle` passe aux runs `client`, `server` et `gameTestServer` la propriété `interregne.depot` = `project.rootDir` (calculée par Gradle, aucun chemin écrit en dur). Sans cette propriété (jar de prod), rien n'est écrit dans un dépôt.
  - Le prochain `runServer` relit le fichier livré (traité par `processResources`) : la régénération de `cite_test_world.sh` reprend donc les retouches sans copie à la main. Le partage avec Luca = commiter ce JSON, comme n'importe quel changement.
- Doc : `mod/docs/editeur-pnj.md`.

**Clés stables** (ajouté) : les écarts sont rangés par clé de marqueur. Les vendeurs ont des clés stables, mais les gardes de rue de `Foule` sont numérotés `"rue" + n` dans l'ordre de parcours de `plan.roads` : retracer une rue décale toute la numérotation. T11a remplace ces clés par une clé fondée sur la position dans le plan : `rue:<x>:<z>` en coordonnées du plan, `b` pour le second d'une paire. Un écart orphelin (clé absente du plan) est ignoré et compté dans le journal.

**Orientation qui tient** (ajouté) : tous les `ShopkeeperEntity` ont `LookAtPlayerGoal` et `RandomLookAroundGoal`, et le corps suit la tête (`BodyRotationControl`). Un PNJ tourné par l'éditeur se retournerait vers l'éditeur lui-même quelques secondes plus tard.
- Un PNJ **qui a un lacet enregistré** reçoit `interregne_cite_lacet` (NBT) : chaque tick, `yBodyRot` est ramené à ce lacet ; la tête reste libre de suivre les joueurs, dans la limite de rotation de tête vanilla.
- Les PNJ sans écart enregistré gardent exactement leur comportement actuel (règle de la fiche sur les marchands existants).

### 4.3 Interface (ni commande ni config)

**Entrée dans l'éditeur**
- Touche « Éditeur de PNJ », F7 par défaut, sans conflit selon le journal `[Touches]`. **F7 entre et sort** du mode.
- Réservée aux opérateurs (niveau 2) ou au mode créatif. Le serveur revérifie à chaque action.
- On se déplace comme d'habitude : vol en créatif, marche pour un opérateur en survie (pas de « vol libre » promis : il n'existe pas en survie).

**Entrées du jeu neutralisées** (corrigé : la première version laissait le jeu prendre plusieurs touches, et le clic gauche en créatif frappait le PNJ visé ou cassait net un bloc de la cité)
- Tant que le mode est actif, `InputEvent.InteractionKeyMappingTriggered` est **annulé** pour l'attaque et pour l'utilisation (sans balancer le bras) : le clic gauche sert à sélectionner, le clic droit à lâcher. Aucun coup n'est envoyé, aucun bloc n'est cassé, aucune boutique ne s'ouvre.
- Filet côté serveur : `ShopkeeperEntity.hurt` refuse les dégâts d'un joueur que le serveur sait en mode éditeur (l'état est connu par le payload d'entrée et de sortie, remis à zéro à la déconnexion). Hors éditeur, `hurt` ne change pas.
- Les touches de l'éditeur sont **toutes des `KeyMapping` du mod, sur des touches qu'aucune action vanilla n'utilise** : plus de Q (jeter), E (inventaire), Tab (liste des joueurs), P (interactions sociales) ni Échap. Le journal `[Touches]` doit n'y signaler aucun conflit (MineColonies compris).
- **Échap** garde son rôle vanilla (menu pause) : le mode et la sélection survivent au menu. On quitte par F7.
- La molette, quand un PNJ est sélectionné, tourne le PNJ : `InputEvent.MouseScrollingEvent` est annulé, la barre d'action ne défile pas.

**Mode éditeur** (surimpression en jeu)
- Le PNJ visé au réticule (à 24 blocs au plus) est entouré d'un contour, avec une étiquette : nom, clé courte, « modifié ».
- Clic gauche : sélectionner. Clic droit : lâcher.
- Inser : ouvrir la liste des PNJ à 64 blocs (écran sans pause), triée par distance, avec un filtre et une pastille « modifié ».

**PNJ sélectionné**
- Un **fantôme translucide** montre la position et le lacet en attente. Le vrai PNJ ne bouge qu'à l'enregistrement.
- **Poignées** colorées au pied : flèches X, Z et Y, et un anneau de rotation.
- **Panneau d'aide** compact, qui suit l'échelle de l'interface :

  | Touches | Action |
  |---|---|
  | flèches | avancer, reculer, gauche, droite (par rapport à la caméra), au demi-bloc |
  | PgHaut / PgBas | monter, descendre |
  | molette | tourner de 15° |
  | Maj + touche ou molette | pas fin : 1/16 de bloc, 1° |
  | Fin | placer au réticule |
  | Origine | revenir à l'origine |
  | Entrée | enregistrer |
  | Ctrl+Z | annuler (pile de la session, chaque enregistrement est annulable) |
  | Inser | liste des PNJ |
  | clic droit / F7 | lâcher / quitter le mode |

- État client remis à zéro à la déconnexion (`ClientPlayerNetworkEvent.LoggingOut`).

**Réseau**
- `PnjEditPayload(entityId, action, dx, dy, dz, yaw)`, avec les actions `SAVE`, `RESET` et `UNDO_TO`, et `PnjEditStatePayload` en réponse.
- Vérifications du serveur : opérateur ou créatif, PNJ de la cité vivant et porteur d'une clé, à moins de 64 blocs, écart d'au plus 16 blocs par axe.
- Le serveur déplace ensuite l'entité, puis écrit le SavedData et les JSON (§4.2).
- Après chaque `SAVE`, `RESET` ou `UNDO_TO`, le serveur publie un évènement `PnjPositions.Changed` (bus NeoForge du jeu). T11b s'y abonne pour recalculer les zones de la foule (§5.2) : T10 n'a aucune dépendance vers la foule.

**Classes**
- Communes : `cite/editeur/*`.
- Client : `client/cite/editeur/*` (`PnjEditorMode`, `PnjEditorHud`, `PnjListScreen`, `PnjGhostRenderer`, `PnjEditorKeys`).

### 4.4 Preuves

- **GameTest `PnjEditeurTests.deplacerTournerSauverRegenerer`** :
  1. poser un PNJ par `CiteSpawns.apply` ;
  2. `SAVE` +2, 0, −1, lacet 90 : l'entité suit ;
  3. relancer `CiteSpawns.apply` (régénération) : la nouvelle entité est au même endroit, au même lacet, et elle est seule ;
  4. **300 ticks plus tard**, un joueur de test à 3 blocs sur le côté : `yBodyRot` est toujours le lacet enregistré (à 1° près) ;
  5. **régénération dans un niveau sans SavedData** (on l'efface) : la position vient du fichier serveur, même résultat ;
  6. `UNDO_TO` : elle revient à l'origine ;
  7. un joueur ni opérateur ni en créatif est refusé, sans aucun changement ;
  8. un joueur en mode éditeur ne blesse pas le PNJ (`hurt` renvoie faux).
- Les joueurs de test sont créés par `GameTestHelper.makeMockServerPlayerInLevel()` (dans la `PlayerList`), pas par `FakePlayerFactory`.
- **JUnit** : sérialisation et fusion des trois sources de `PnjPositions` (ordre de priorité, clés orphelines ignorées).
- **UiShot** : `pnj-editeur-hud` et `pnj-editeur-liste` (12 PNJ factices aux noms longs), en 1553 × 1011 aux échelles 2, 3 et 4, et en 1024 × 768 à l'échelle 3. Critère : `Layout problems: 0`. Sous 360 px de large, l'aide passe en icônes.
- **Doc** : `mod/docs/editeur-pnj.md`.

---

## 5. Population : foule hors entités, dialogues, zones de sécurité

### 5.1 Existant (lu)

- `cite/decor/Foule.java` pose, tous les 38 blocs de rue dans l'enceinte, un PNJ : passant, passante, bourgeois ou ouvrier. Un sur neuf est un garde, et une fois sur trois le passant est en conversation avec un deuxième.
- Les marcheurs (`Vendors.WALKERS`) se promènent dans un rayon de 7 blocs autour de leur point (`restrictTo` + `WaterAvoidingRandomStrollGoal`), **sans zone interdite**. D'où les passants collés aux vendeurs.
- Ce sont des entités serveur : MSPT, réseau, et CPU de rendu côté client.
- Les répliques sont écrites en dur dans `Figurants.java` : 8 rôles, 31 répliques.

### 5.2 Architecture retenue

```
serveur (couche « pnj »)                                    client
 CiteGenerator ─ marqueurs + plan ─> FouleVoies.build()     FoulePayload ─> FouleClient
   └─> SavedData CiteFoule ── à l'entrée dans la cité ──>    │  FouleSim (logique pure, partagée)
                                                             │  FouleRenderer (RenderLevelStageEvent)
                                                             └  FouleInteraction (clic droit : réplique)
```

**Logique pure, commune** (`cite/foule/`, testable en JUnit et en GameTest)

- `FouleVoies` construit un graphe de voies **brut** : des polylignes au bloc près, avec la hauteur des pieds. Il part de `plan.roads` et des places, et reprend le décalage et la hauteur de `Foule.Street.feet`.
- Sont **exclus du graphe brut** (géométrie fixe) :
  - les éléments `batiment`, `porte`, `pont` et `marche`, et les lots des bâtiments ;
  - les marches de seuil, que la foule franchit sans s'y arrêter ;
  - l'eau.
- `FouleZones` contient les disques interdits de **R = 4** autour de chaque **position réelle** de vendeur et de chaque comptoir. Position réelle = point du marqueur **plus l'écart enregistré par l'éditeur** (`PnjPositions`, §4.2). Les zones ne sont donc pas figées à la génération.
- `FouleVoies.clip(graphe brut, zones)`, pure : coupe le graphe par les zones. Une voie coupée est scindée en deux, et le passant fait demi-tour à son extrémité.
- `FouleSim` déplace N passants.
  - Chacun a une graine qui fixe son rôle, son skin, sa vitesse (0,035 à 0,06), ses arrêts (2 à 6 s) et ses choix aux carrefours. La simulation est déterministe.
  - Invariant vérifié dans `step()` : aucun passant ne se trouve dans une zone interdite (sinon, il fait demi-tour).
  - Sur une même voie, à moins de 0,8 bloc, le passant de derrière ralentit.

**Serveur**
- À la couche « pnj », `CiteGenerator` appelle `FouleVoies.build`, puis sauvegarde le graphe brut et les marqueurs de vendeurs et de comptoirs dans le SavedData `CiteFoule` (environ 3 octets par point, de l'ordre de 12 ko).
- `FoulePayload` porte le graphe brut **et les zones calculées au moment de l'envoi** (marqueurs + écarts de `PnjPositions`). Le client fait le `clip`. Il est envoyé quand le joueur entre dans la zone de la cité ou s'y connecte, et découpé en morceaux de 256 ko au plus.
  - La détection d'entrée est un abonné propre à `cite/foule/` (tick joueur toutes les 20 ticks, qui **lit** `CityZone`) : T11a ne modifie pas `music/ZoneTracker`, qui appartient à T8.
- **Après une édition de PNJ** (`PnjPositions.Changed`, §4.3), le serveur renvoie les zones (petit payload `FouleZonesPayload`) à tous les joueurs de la cité. Branché par T11b, qui vient après T10 et T11a.
- `Foule` ne pose plus aucun marcheur en entité. Le serveur ne simule rien : le MSPT de la foule est nul.
- Les gardes de rue de `Foule` (toujours des entités) prennent des clés stables `rue:<x>:<z>` (§4.2).

**Client** (`client/cite/foule/`)
- `FouleClient` simule à chaque tick les passants à moins de 128 blocs, et les autres une fois toutes les 20 ticks. Densité : 1 passant pour 9 blocs de voie, contre 1 pour 38 aujourd'hui.
- `FouleRenderer` (étape `AFTER_ENTITIES`) dessine les passants **sans passer par `EntityRenderDispatcher`** (corrigé : la première version payait, par passant, le coût CPU complet d'une vraie entité, et le gain se limitait au serveur et au réseau). Trois niveaux de détail :
  - **proche (< 24 blocs)** : `PlayerModel` posé et animé à la main (membres, tête), dessiné directement dans le `VertexConsumer` du skin, sans ombre, sans étiquette, sans couches (armure, objets) ni boîte de collision. Les passants sont **groupés par skin** : un seul changement de texture par skin et par image ;
  - **moyen (24 à 48 blocs)** : même modèle, membres figés (pas de calcul d'animation), couche de chapeau omise ;
  - **loin (> 48 blocs)** : **imposteur**, un quad face caméra texturé par une vignette du skin rendue une fois au chargement (atlas `foule_imposteurs`), en un seul lot pour toute la foule lointaine.
  - Le test de visibilité (frustum) passe avant tout. Budget : 160 passants en détail proche et moyen au plus, les plus proches d'abord ; les imposteurs ne comptent pas dans ce budget.
  - Pas d'entité factice, donc pas de `ShopkeeperEntity` construite côté client.
- `FouleInteraction` : un clic droit à moins de 4 blocs arrête le passant, le tourne vers le joueur pendant 3 s et affiche une réplique **localement**, en gris, sans réseau.
- Un passant à moins d'un bloc du joueur ralentit et s'écarte de 0,5 bloc. Le joueur n'est jamais bloqué.
- **Nettoyage** : `FouleClient` vide voies, zones et passants à la déconnexion (`ClientPlayerNetworkEvent.LoggingOut`) **et à chaque changement de niveau client** (autre dimension, autre monde en solo). On ne voit jamais la foule de la cité aux mêmes coordonnées dans un autre monde.

**Interrupteur de mesure** (dev seulement) : la propriété `interregne.fouleEntites=true`
- remet l'ancienne foule en entités **et rétablit `Vendors.WALKERS`** (les marcheurs qui se promènent), pour que le monde « avant » reproduise vraiment l'ancien coût serveur ;
- le serveur n'envoie alors pas de `FoulePayload` : la foule client est coupée sans réglage client ;
- elle passe par une option du script : `bash tools/cite_test_world.sh <nom> --foule-entites`, qui la transmet à `./gradlew runServer -Pinterregne.fouleEntites=true` ; `build.gradle` la recopie en `systemProperty` du run `server` (et seulement si elle est donnée). Les deux fichiers reviennent à T11b ;
- documentée dans `cite-imperiale-foule.md`.

### 5.3 Ce qui reste en entités

- **Les marchands**, conformément à la fiche.
- **Les figurants immobiles** : gardes, courtisans, ménestrel, prêtre, crieur.
- **Les marcheurs** (`passant`, `passante`, `bourgeois`, `ouvrier`) sont remplacés par la foule client, bien plus nombreuse. C'est un remplacement, pas un retrait, et le rapport le précise.
- Un marcheur posé directement par une structure devient immobile (`Vendors.WALKERS` vide).
- Les anciens mondes ne sont pas pris en charge (`feedback-no-old-save-compat`) : `Cite_test_80` est régénéré.

### 5.4 Zone de sécurité autour des vendeurs

- La zone est garantie par construction : R = 4 autour de la position **réelle** de chaque vendeur (écart de l'éditeur compris) et de chaque comptoir, plus l'invariant de `FouleSim`. Un vendeur déplacé par l'éditeur emporte sa zone avec lui dès l'enregistrement.
- R = 4 couvre un comptoir et son devant (un étal fait 5 × 5).

### 5.5 Dialogues et astuces en RP

- Fichier `resources/interregne/cite_imperiale/dialogues.json`, lu par le classpath des deux côtés.
  - Une astuce porte `"astuce": true` et `"feature": "<chemin dans le dépôt>"`.
  - `Figurants.LINES` y est déplacé.
- Objectif : au moins 8 répliques par rôle de marcheur et **au moins 15 astuces**. Le rédacteur ouvre chaque feature et vérifie que l'astuce dit vrai, sans lieu ni mécanique inventés (`feedback-no-invented-lore`).
- Features à vérifier une à une :
  - Banque (`cite/centre/Banquier.java`, `Banque.java`) ;
  - HdV, « Tout vendre », rachat (`cite/services/AuctionHouse.java`, `cite/shop/RecentSales.java`) ;
  - jetons au pair (`cite/jeux/Jetons.java`, `ChangeurBehaviour.java`) ;
  - raretés (`rarete/Raretes.java`) ;
  - record du tir (`ArcheryScores.java`) ;
  - Entrepôts (`region/ImperialMarket.java`) ;
  - caravanes et route impériale (`commerce/ImperialRoutes.java`, `docs/boucle-de-jeu-colonies.md`) ;
  - portails des donjons et tableau des groupes (`cite/eglise/PortalService.java`, `GroupBoardService.java`).

  Aucune astuce sur l'arène du jour (§0.1).
- Preuves :
  - JUnit `DialoguesTest` : chaque `feature` existe, aucune réplique vide ni en double, au moins 15 astuces ;
  - tableau « réplique → feature » dans `mod/docs/cite-imperiale-foule.md`, recopié dans le rapport.

### 5.6 Preuves de la population

**JUnit `FouleVoiesTest`**, sur le plan entier (`CiteScene`, avec les marqueurs réels) :
- aucun point de voie à moins de R d'un vendeur ou d'un comptoir ;
- aucun point dans un bâtiment ;
- `FouleSim` sur 20 000 ticks : aucune entrée en zone ;
- **zones déplacées** : un vendeur décalé de 10 blocs par un écart de `PnjPositions` ; après `clip`, aucun point de voie à moins de R de sa nouvelle position, et l'ancienne redevient praticable ;
- clés des gardes de rue : retracer une rue sans rapport ne change pas les clés des autres ;
- au moins 4 fois plus de passants que de marcheurs dans l'ancien `Foule`, compté avec l'interrupteur.

**GameTest `FouleTests.aucunPassantDansLaZoneDUnVendeur`**
1. Une rue de 30 blocs, avec un vendeur posé par `CiteSpawns.apply` et un comptoir.
2. Les voies sont construites à partir du monde du test.
3. `FouleSim` tourne 2 400 ticks.
4. À chaque tick, aucun passant n'est à moins de R ; aucun passant n'est une entité dans le volume.

**Mesure avant/après** : voir §6.4.

---

## 6. Preuve de chaque critère de « fini »

| Critère de la fiche | Preuve | Tâche |
|---|---|---|
| Merge, build + JUnit + GameTests verts avant et après, 3/3 sur le HEAD final, `checkEnv` sans `PROBLÈME` | T0 : merge, build, JUnit, un passage de GameTests, `checkEnv`, et rapatriement de `tools/gametest_repete.sh` (§0.11). Final : `tools/gametest_repete.sh 3` + build + JUnit + `checkEnv` | T0, contrôle |
| Stand : GameTests du paiement, de l'arc donné et repris, du déplacement bloqué, du score selon la couleur, du record et de la sortie propre | §6.1 | T7 |
| Stand : captures dehors, dedans, au pas de tir, de près, de dos | §6.3 | contrôle |
| Stand : toit et escaliers | `roofsClimb` et `roofsClosed` dans `JeuxBuildTest` (§0.2) | T6 |
| Entrepôts : captures et nom partout (textes, plan, carte) | §3.5 et §3.4 (grep, plan effectif, capture de la carte au contrôle) | T6, T9, contrôle |
| Éditeur : GameTest, UiShot à 3 échelles | §4.4 | T10 |
| Population : foule hors entités, mesure, GameTest, liste des dialogues | §5.6 et §6.4 | T11a, T11b |
| Reliquats B2 | §7 | T2, T3, T6 |
| `Cite_test_80` publié, reconstruit par `syncEnv` | §8 | T12 |
| Docs à jour | §9 | chaque tâche |

### 6.1 GameTests du stand (T7, `JeuxTests`, lot `tir`)

**Joueur de test** (corrigé) : `JeuxTests.player()` crée aujourd'hui un `FakePlayer` (`FakePlayerFactory`). Or un `FakePlayer` n'est pas dans la `PlayerList` (`ArcheryGame.onLevelTick` reçoit `null` et termine la partie au premier tick), et ses `teleport`, `tick` et `die` ne font rien (sources NeoForge 21.1.216, `FakePlayer.java` l. 113, 116, 223, 307). Les tests du tir utilisent donc **`GameTestHelper.makeMockServerPlayerInLevel()`** : un vrai `ServerPlayer` dans la `PlayerList`, avec une connexion simulée. Les tests existants qui n'ont pas besoin du tick gardent `player()`. Chaque test retire son joueur à la fin (`PlayerList.remove`, légitime puisqu'il y est). Les tests pilotent l'horloge par `ArcheryGame.tick(level, joueur)` public, et non en attendant des ticks réels.

1. **`tirPayeEtArcDonne`** : la bourse baisse du prix ; l'inventaire contient 1 arc et 64 flèches marqués, l'arc dans la case sélectionnée ; l'objet qui y était est passé dans une autre case ; le joueur est au pas de tir (`teleportTo`) ; un second départ est refusé sans débit.
2. **`tirRefuseSansPlace`** : inventaire plein, départ refusé, bourse intacte, rien donné.
3. **`tirDeplacementBloque`** : `teleportTo` à 3 blocs, puis un appel à `tick` : le joueur est revenu à moins de 0,3 bloc, la partie continue et `locked` reste vrai.
4. **`tirScoreSelonLaCouleur`** : rouge, puis bleue, puis or, toutes dressées. Score attendu : 5 + (7 + 1) + (10 + 2). Une cible couchée ne compte pas.
5. **`tirJugementMultiPlans`** (nouveau, le défaut de la première version) : une **vraie flèche** de l'arc marqué, lancée par `shootFromRotation` vers l'or, sur des ticks successifs : elle franchit le plan 7 sans toucher (rouges à côté), puis touche l'or à 15 ; score = 10, série intacte, flèche non retirée avant le plan 15. Une flèche qui ne touche rien casse la série une seule fois.
6. **`tirArmeEtrangereIgnoree`** (nouveau) : une flèche tirée avec un arc non marqué traverse une cible dressée ; score inchangé, série intacte.
7. **`tirRecordEnregistre`** : `bestOf`, `record()` et la prime ont les valeurs attendues.
8. **`tirArcReprisEnFin`** : plus d'objets marqués, flèches retirées, objet déplacé rendu à sa case, `locked` faux.
9. **`tirSortiePropreMort`** : le joueur simulé meurt (`hurt` avec `genericKill`, un vrai `die` puisque ce n'est pas un `FakePlayer`) ; pas de score, rien de marqué dans le butin (`LivingDropsEvent` réel), piste libre.
10. **`tirSortiePropreDeconnexion`** : `PlayerList.remove` sur le joueur simulé ; pas de score ; les objets marqués sont retirés avant la sauvegarde du joueur ; piste libre et cibles retirées.
11. **`tirMusique`** : `playing` vaut vrai pendant la partie, faux après.

### 6.2 JUnit du stand

**`ArcheryRangeTest`** (T7)
- L'état des cibles est déterministe pour une horloge, une graine et un journal de touchés donnés.
- Deux cibles qui peuvent se croiser n'ont jamais la même profondeur ; sur une partie entière, deux cibles de même profondeur restent à plus de la somme de leurs rayons.
- Une cible touchée est couchée pendant 1,5 s, puis reprend son cycle.

**`JeuxBuildTest`** (T6, **nouveau fichier**, il n'existe pas encore)
- Un seul pas de tir, tourné vers la piste.
- Volume de tir vide.
- Toile de fond au bout de la piste.
- Bâtiment fermé : depuis le pas de tir, on ne sort que par la porte.
- Enseigne sur la façade de la porte.
- Deux marqueurs de PNJ.
- Toits valides (`roofsClimb`, `roofsClosed`).
- `nothingFloats` passe, une seule entrée.

### 6.3 Captures (contrôle d'intégration, un lancement par outil)

**RouteShot** (sur `Cite_test_80` régénéré)
- **Stand** :
  - dehors à 30 blocs, de près et de dos ;
  - dedans depuis la porte ;
  - vue au pas de tir pendant une partie lancée par PlayDriver : cibles levées, arc en main, en première personne ;
  - toile de fond.
- **Entrepôts** : à 40 et à 20 blocs sur l'axe, façade, intérieur, dos.
- **Reliquats** :
  - étals ;
  - bannières des remparts, de près et à 30 blocs ;
  - face nord du clocher ;
  - terrasse d'angle de nuit.

**UiShot**
- `tir-*` et `tir-libre-riche` ;
- `pnj-editeur-hud` et `pnj-editeur-liste` ;
- boutiques en 1024 × 768 à l'échelle 3 ;
- `block-market`.

**Carte** : capture de la carte de la cité (`tools/cite_map.sh`) avec le nom « Entrepôts de la Couronne ».

### 6.4 Mesure avant/après de la foule (T11b)

**Outil** : `ShaderBench`, configuration `off.txt` (sans shader) pour les chiffres, plus **une pose sous Solas** (le shader livré aux joueurs, Iris) dans le même lancement, avec capture : la foule doit y être dessinée, à la bonne lumière, sans artefact. Si la capture la montre cassée, le repli par mixin du §11.2 devient obligatoire, sinon il n'est pas fait.

**Trois colonnes ajoutées** :
- `cpu_ms` : temps CPU **d'une même image**, de `RenderFrameEvent.Pre` à `RenderFrameEvent.Post` (corrigé : entre deux `Post`, on mesurait l'image entière, attente GPU et limiteur compris) ;
- `mspt` : moyenne de `IntegratedServer.getAverageTickTimeNanos()` ;
- `passants` : marcheurs entités chargés, plus passants client simulés et dessinés.

**Mondes** : deux mondes jetables, générés par `cite_test_world.sh` sur le même HEAD.
- `Cite_perf_avant` : avec `-Dinterregne.fouleEntites=true` ;
- `Cite_perf_apres` : avec la foule client.

Ils restent dans `run/`, ne sont pas publiés et sont supprimés à la fin.

**Conditions de mesure**
- 3 poses : la fontaine, l'axe sud et la place du Croissant ;
- midi, distance de rendu 12 ;
- 150 images par pose, 3 répétitions (`baseline`).

**Critères de réussite** (alignés sur la fiche : « à perf égale ou meilleure », « sans baisse de perf » ; la première version tolérait +5 % CPU et +10 % GPU, ce que la fiche refuse)
- au moins 3 fois plus de passants à chaque pose ;
- `cpu_ms`, GPU et `mspt` « après » **pas plus hauts** qu'« avant », à la **marge de bruit près** : la marge est l'écart maximal mesuré entre les 3 répétitions du monde « avant » à la même pose (elle est écrite dans le rapport, chiffre à l'appui, pas fixée d'avance).

**Si un critère échoue** : on réduit d'abord le budget de détail (160 → 120 → 80, les imposteurs restent), puis la distance du détail proche (24 → 16), et l'on remesure à chaque cran, tant que la densité reste au moins 3 fois supérieure. Si aucun cran ne tient les deux à la fois, le rapport le dit tel quel, avec les chiffres : on ne déclare pas le critère réussi en baissant la densité sous ce seuil.

**Limites, écrites dans le rapport** : client caché, une seule machine ; chiffres sans shader, Solas contrôlé par une capture seulement.

---

## 7. Reliquats B2 (traités en premier, juste après T0)

| # | Reliquat | Correction | Preuve | Tâche |
|---|---|---|---|---|
| R1 | Docs : casino en Couronnes | `cite-imperiale-jeux.md` (l. 10-11), `passation-cite-imperiale.md` (l. 107) | diff dans le rapport | T2 |
| R1b | Passation B2b périmée | `passation-cite-b2b.md` : cadran nord (après R10), éclairage, monde régénéré | diff | T3 |
| R2 | `estEquipement` | lit aussi les modificateurs par défaut (`ARMOR`, `ARMOR_TOUGHNESS`) | `RareteReglesTest` ; générateur relancé pour `resume.txt` seulement. Si la data map change, elle n'est pas commitée (table hors périmètre) et une question est posée | T2 |
| R3 | Total « Tout vendre » surestimé | `ShopService` (l. 70) et `ShopScreen` : une pile compte une fois, à la meilleure ligne | GameTest `ShopTests.toutVendreDeuxLignesMemeTotal` | T2 |
| R4 | Rail d'onglets sans compteur (disposition moyenne) | `CatalogScreen` : badge du nombre d'articles | UiShot en 1024 × 768 à l'échelle 3, `Layout problems: 0` | T2 |
| R5 | Small Ships déclaré `client` | `env/mods.txt` (l. 49) : `both`, et `side` du `.pw.toml` si besoin, un seul `refresh-index.ps1` avec la musique | `checkEnv` ; `syncEnv` serveur | T8 |
| R6 | 266 fins de ligne | `.gitattributes` `eol=lf` sur les JSON générés, **commit isolé** ; `--renormalize` ne doit rien changer ; worktree `cite-b2a` intact | `gen_kit.py` : `git status` propre ; aucun `i/crlf` | T0 (avant que T5 régénère le kit) |
| R7 | Portail d'arène | **bloqué par Q11** (§0.1) | question | — |
| R8 | ~117 petites bannières | les bannières murales vanilla des remparts deviennent des `BanniereTissuBlock` moyennes (2 × 4, avec une propriété `taille` si besoin) | JUnit : 0 bannière murale vanilla ; captures | T3 |
| R9 | Étals à 2 caisses et un tonneau vide | `Marche.java` (l. 341-343), `Etals.METIERS` : 3e caisse et denrées du kit | JUnit : 0 tonneau sur les comptoirs ; capture | T3 |
| R10 | `EgliseBuildTest` : 3 aiguilles | face nord : aiguilles avancées d'un bloc, ou toit de la nef arrêté sous le cadran ; le test exige 4 | `EgliseBuildTest` ; capture | T3 |
| R11 | Borne murée en 2794 -13 -165 | trouver la structure fautive et interdire une borne entourée de plein | JUnit | T3 |
| R12 | ~390 cases à lumière 0 sur les terrasses d'angle | lanternes ajoutées (`Eclairage`) | `CiteEclairageTest` étendu : 0 | T3 |
| R13 | Chat dans la tourelle | marqueur déplacé sur un sol plein (ou trappe sur l'ouverture) | `CiteSpawnsClearTest` | T3 |
| R14 | `reduire_plan.py --verifier` | mis à jour sur le plan final | 0 écart | T6 |
| R15 | `Cite_test_80` | §8 | §8 | T12 |
| R16 | Décalage des stocks (Q6) | rien à faire : tranché par Duncan | — | — |

---

## 8. `Cite_test_80` (T12, en dernier)

1. `bash tools/cite_test_world.sh Cite_test_80`, lancé via le verrou.
2. Dans `level.dat` : `allowCommands=1` et mode créatif. Si ce n'est pas le cas, corriger `CiteScenario` ou le script.
3. `./gradlew publishSave -Psave="Cite_test_80"` (accordé par la fiche), puis commit de `mod/env/saves.json`.
4. Preuve : avec la copie locale mise de côté, `syncEnv` retélécharge le monde (`↓`) et `checkEnv` ne signale aucun `PROBLÈME`.

---

## 9. Documentation (rédigée par la tâche qui code)

| Document | Tâche |
|---|---|
| `cite-imperiale-stand-de-tir.md` | T6 (bâtiment), puis T7 (jeu) |
| `cite-imperiale-batiments.md`, `boucle-de-jeu-colonies.md`, `plan-de-test-playtest.md`, `plan-semaine-retours-playtest-ariuk.md`, `launcher/serveur/LISEZMOI.md` | T9 |
| `editeur-pnj.md` | T10 |
| `cite-imperiale-foule.md` | T11a, puis T11b (mesure, interrupteur) |
| `musiques.md` et `CLAUDE.md` du projet (pool `minijeu`) | T8 |
| `outils-de-test.md` | T11b |
| `cite-imperiale-jeux.md`, `passation-cite-imperiale.md` | T2 |
| `passation-cite-b2b.md` (reliquats et renommage) | T3 |

---

## 10. Découpage et propriété des fichiers

12 tâches. Deux tâches sans lien de dépendance ne touchent jamais le même fichier ; une tâche qui en suit une autre peut reprendre ses fichiers. Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`.

| Id | Titre | Après | Fichiers |
|---|---|---|---|
| T0 | Merge de `origin/main`, base verte, copie de ce document, `gametest_repete.sh`, `.gitattributes` | — | fichiers en conflit du merge ; `CineShot.java` mis de côté seulement s'il casse le build ; `docs/oneshot/cite-retouches-1-conception.md` ; `mod/tools/gametest_repete.sh` ; `.gitattributes` |
| T2 | Reliquats de code (R1, R2, R3, R4) | T0 | `rarete/Raretes.java` et ses tests, `mod/docs/raretes/resume.txt`, `cite/shop/ShopService.java`, `client/cite/ShopScreen.java`, **`client/ui/CatalogScreen.java`**, `dev/gametest/ShopTests.java`, `client/dev/UiScenarios.java` (cible 1024 × 768 si besoin), `mod/docs/{cite-imperiale-jeux,passation-cite-imperiale}.md` |
| T3 | Reliquats de la cité (R1b, R8 à R13) | T0 | `cite/murailles/*`, `cite/eglise/{BanniereTissu*,Cathedrale*,Aiguilles}.java`, `client/cite/BanniereTissuRenderer.java`, `cite/place/{Marche,Etals}.java`, `cite/decor/{Eclairage,Lampadaires}.java`, leurs tests, `CiteSpawnsClearTest`, `mod/docs/passation-cite-b2b.md`. **Ne touche ni `cite/kit/*`, ni `kit_models.py`, ni les sorties de `gen_kit.py`, ni `cite/decor/Foule.java`, ni `CiteSpawns.java`** : si R11 ou R13 demande un autre fichier, le point va dans les questions |
| T5 | Assets Blockbench et nouveaux PNJ | T0 | 6 `.bbmodel` dans `art/`, `kit_models.py`, sorties de `gen_kit.py`, `cite/kit/*`, skins de `maitre_du_tir` et `commis_entrepots`, `cite/shop/Vendors.java` (2 id), `lang/{fr_fr,en_us}.json` |
| T8 | Musique de mini-jeu et R5 | T0 | `env.gradle`, `music/*`, `client/music/ClientMusic.java`, `TrackPoolsTest`, `launcher/pack/interregne/musiques/**`, `launcher/pack/mods/<small ships>.pw.toml`, index du launcher, `mod/env/mods.txt`, `musiques.md`, `CLAUDE.md` |
| T9 | Renommage et comptoir non-quai | T5 | `lang/{fr_fr,en_us}.json`, `client/blocks/MarketScreen.java`, `cite/boutiques/CrieurMarche.java`, `client/hut/RelaisBody.java`, `commerce/*` (textes, Javadoc), `region/{MarketBlock,Crates,ImperialMarket,RegionCommands}.java`, `network/OpenMarketPayload.java`, `citadel/CitadelPlan.java`, blockstate et modèle d'objet de `comptoir_entrepots`, `RouteButtonTests`, `AllianceRoadTest`, `dev/gametest/EntrepotsTests.java` (nouveau), docs du §9 attribuées à T9, `maquette-boutiques.html` |
| T6 | Plan et bâtiments | T5, T9 | `cite/jeux/StandDeTir.java`, `cite/jeux/Jeux.java` (structure), `cite/entrepots/*`, `cite/build/CiteChantiers.java`, `cite/boutiques/Boutiques.java`, `plan.json`, `plan-circulation.json`, `tools/cite_imperiale/{concepts.json,reduire_plan.py,check_plan_logique.py si besoin}`, `JeuxBuildTest` (nouveau), `EntrepotsBuildTest` (nouveau), `cite-imperiale-stand-de-tir.md` (bâtiment) |
| T7 | Mini-jeu de tir | T5, T6, T8 | `cite/jeux/Archery*`, `cite/jeux/TirKit.java`, `cite/jeux/Jeux.java` (payloads et comportement), `client/cite/{ArcheryScreen,ArcheryClient}.java`, `dev/gametest/JeuxTests.java`, `ArcheryRangeTest`, `cite-imperiale-stand-de-tir.md` (jeu). Ne touche pas `UiScenarios` (signature de `openForUiShot` gardée) |
| T10 | Éditeur de PNJ | T2, T9 | `cite/editeur/*`, `cite/CiteSpawns.java`, `cite/shop/ShopkeeperEntity.java` (lacet verrouillé, `hurt` en mode éditeur), `client/cite/editeur/*`, `InterregneMod.java` (une ligne), `lang/fr_fr.json` et `en_us.json` (touches), `client/dev/UiScenarios.java`, `mod/build.gradle` (`interregne.depot`), `PnjEditeurTests`, `PnjPositionsTest`, `resources/interregne/cite_imperiale/pnj-positions.json`, `editeur-pnj.md` |
| T11a | Foule : logique et dialogues | T5 | `cite/foule/*` (avec ses propres abonnés), `cite/decor/Foule.java` (clés stables), `cite/CiteGenerator.java`, `cite/shop/{Figurants,Vendors}.java`, `resources/interregne/cite_imperiale/dialogues.json`, `FouleVoiesTest`, `DialoguesTest`, `FouleTests`, `cite-imperiale-foule.md`. Lit `CityZone` sans toucher à `music/*` |
| T11b | Foule : rendu, branchement de l'éditeur, mesure | T10, T11a | `client/cite/foule/*`, `cite/foule/*` (zones renvoyées après édition), abonnement à `PnjPositions.Changed`, `client/dev/ShaderBench.java`, `mod/build.gradle` (`interregne.fouleEntites`), `mod/tools/cite_test_world.sh` (`--foule-entites`), `outils-de-test.md`, `cite-imperiale-foule.md` (mesure) |
| T12 | `Cite_test_80` régénéré et publié | T2, T3, T7, T11b | `dev/CiteScenario.java` et `tools/cite_test_world.sh` si besoin, `mod/env/saves.json` |

- Seule T5 utilise Blockbench.
- T0 tourne d'abord seule. Ensuite, le verrou limite à 2 tâches lourdes à la fois.

---

## 11. Risques

1. **Merge de 164 commits** : conflits attendus, et changement des outils de capture (client caché). `CineShot.java` est à mettre de côté s'il casse le build.
2. **Foule sous shader (Iris, Solas)** : les ombres peuvent différer. Une pose sous Solas est capturée dans la mesure (§6.4). Repli : un mixin juste après la boucle des entités dans `LevelRenderer`, seulement si cette capture le montre.
3. **Rendu direct de la foule** : on n'a plus d'entités factices. Le risque passe sur la pose manuelle du `PlayerModel` et l'atlas des imposteurs. Le JUnit couvre le choix du niveau de détail ; le rendu se juge sur la capture.
4. **Payload de la foule** : découpé en morceaux ; le codec est testé en JUnit.
5. **Client modifié qui ignore le verrouillage** : le serveur replace le joueur à chaque tick, et seules les flèches de l'arc marqué sont jugées.
6. **Fuite des objets marqués** : trois filets en plus de la reprise.
7. **Partage du lot** : le passage nord peut être refusé. Repli au §3.3.
8. **Blockbench injoignable** : le signaler tout de suite. Les géants ont un repli. Les cibles colorées n'en ont pas : elles retombent sur `cible_tir`, et la dette est déclarée.
9. **R2** : aucun changement de la data map des raretés n'est commité.
10. **Publications** : elles demandent `gh auth`. Sans authentification, on le note, sans chercher de contournement.
11. **Échéance** : T11b et T12 sont les plus exposées.
12. **Ce document n'est pas commité** (voir l'en-tête) : T0 le copie dans le worktree et le commite.
13. **`makeMockServerPlayerInLevel`** : si la connexion simulée gêne un test précis (paquet refusé), ce test passe par `teleportTo` et l'appel direct à `tick` ; il ne revient jamais au `FakePlayer`.

---

## 12. Hors périmètre

- Les questions du §7 du rapport B2c, sauf les reliquats que la fiche intègre.
- La table de rareté.
- Les arènes et la destination de leur portail.
- Push, PR et merge.

---

## 13. Suite donnée aux critiques (2026-12-11)

Toutes les critiques ont été vérifiées dans le code (`ArcheryGame.java` l. 255-360, `ArcheryRange.java` l. 35-45, `ShopkeeperEntity.java` l. 53-58 et 133-138, `ArcheryScores.java` l. 80-82, `JeuxTests.java` l. 88-96, `Foule.java` l. 125-150, `MarketBlock.java`, `git grep "Marché impérial" origin/main`, `cite_test_world.sh` sur `origin/main`, branches qui contiennent `gametest_repete.sh`). **Aucune n'est fausse** ; certaines étaient en double (éditeur et clavier, lot partagé, joueurs de test, lacet). Une nuance est notée.

| Critique | Gravité | Suite | Où |
|---|---|---|---|
| Jugement des flèches cassé avec 3 rangées | bloquant | Retenue. Masque des plans franchis par flèche, clôture sur touché ou après le dernier plan, une flèche sans touché casse la série une seule fois, flèches jamais retirées en vol. GameTest `tirJugementMultiPlans` avec une vraie flèche | §2.3, §6.1 |
| Comptoir des Entrepôts devenu quai des caravanes | bloquant | Retenue. Bloc frère `comptoir_entrepots` avec `dock = false`, ni `onPlace` ni `use` ne l'inscrivent. Quai par défaut inchangé. Arrivée à une porte de la cité : question | §0.8, §3.2, §3.4 |
| Clic gauche de l'éditeur qui tue le PNJ, touches prises par le jeu | majeur (deux fois) | Retenue. Attaque et utilisation annulées, `hurt` refusé en mode éditeur côté serveur, touches du mod sans conflit vanilla, Échap laissé au jeu, F7 pour quitter, plus de « vol libre » promis | §4.3 |
| Prime ×3 à ×5 par le barème, armes étrangères | majeur | Retenue. Barème 5 / 7 / 10 à l'échelle actuelle ; seules les flèches de l'arc marqué sont jugées | §2.3, §2.4 |
| GameTests impossibles avec `FakePlayer` | majeur (deux fois) | Retenue. `makeMockServerPlayerInLevel`, `teleportTo`, `tick` public, verrou porté par `LevelTickEvent` | §2.3, §6.1 |
| Deux cibles bleues qui se croisent | majeur | Retenue. Profondeurs 11 et 12 ; rouges fixes à 4 blocs l'une de l'autre | §2.3, §6.2 |
| États client jamais nettoyés | majeur | Retenue. `LoggingOut` pour `ArcheryClient`, `ClientMusic` (mini-jeu) et `FouleClient`, plus changement de niveau | §2.3, §2.5, §5.2 |
| Zones de la foule figées alors que l'éditeur déplace les vendeurs | majeur | Retenue. Graphe brut + zones calculées à l'envoi avec les écarts ; évènement `PnjPositions.Changed` branché par T11b après T10 et T11a | §4.3, §5.2, §5.4 |
| Lacet de l'éditeur qui ne tient pas | majeur + mineur | Retenue. Corps verrouillé sur le lacet enregistré (tête libre), seulement pour les PNJ édités ; contrôle à 300 ticks | §4.2, §4.4 |
| Perf client non tenue par construction, mauvaise mesure du CPU | majeur | Retenue. Rendu direct groupé par skin, 3 niveaux de détail dont imposteurs, `cpu_ms` de `Pre` à `Post` | §5.2, §6.4 |
| Critères de perf plus laxistes que la fiche | majeur | Retenue. « Pas plus haut qu'avant » à la marge de bruit mesurée près, crans de repli, échec dit tel quel | §6.4 |
| Interrupteur `fouleEntites` qui n'atteint pas la génération, `WALKERS` vide | majeur | Retenue. Option `--foule-entites` du script, propriété Gradle, `WALKERS` rétabli ; les deux fichiers à T11b | §5.2, §10 |
| `gametest_repete.sh` absent de `main` | majeur | Retenue. Rapatrié par T0 ; l'écart dû à `CineShot.java` est accepté et dit | §0.11 |
| Renommage incomplet | majeur | Retenue. `RegionCommands`, `ImperialMarket`, `OpenMarketPayload`, `AllianceRoadTest`, `concepts.json`, `plan-semaine-retours-playtest-ariuk.md` ajoutés ; ligne 10 réécrite ; exceptions explicites (`Config.java`, `interregne-server.toml`, `RegionActionPayload.java`, `docs/oneshot`) dans la commande de preuve | §3.4 |
| Fichiers disputés entre tâches parallèles | majeur + mineur | Retenue. `CitadelPlan` et `MarketBlock` à T9 seule ; T6 après T9 ; `UiScenarios` à T2 puis T10 (T7 n'y touche pas) ; T11a lit `CityZone` sans toucher à `music/*` ; R5 et R6 déplacés pour éviter les conflits de launcher et de kit ; T3 interdit de toucher au kit | §10 |
| Survie de l'éditeur seulement dans le même monde | majeur | Retenue. Trois sources fusionnées à la génération, écriture côté serveur, écriture dans le dépôt en dev par `interregne.depot` ; GameTest sans SavedData | §4.2, §4.4 |
| Cotes contradictoires du lot partagé | mineur + majeur | Retenue. Trois bandes : passage 46 × 3, Entrepôts 18 × 18, stand 28 × 18 | §0.3, §3.3 |
| Bascule dépendante des touchés, barre d'action pleine | mineur | Retenue. Journal des touchés dans la partie, état pur ; objet de la case sélectionnée déplacé puis rendu | §2.3 |
| Clés des gardes de rue instables | mineur | Retenue. Clés `rue:<x>:<z>` (T11a), écarts orphelins ignorés | §4.2, §5.2 |
| Aucune capture sous Solas | mineur | Retenue. Une pose Solas avec capture dans la mesure | §6.4, §11.2 |
| Chemins faux, numérotation du §6 | mineur | Retenue. `client/ui/CatalogScreen.java`, `cite/shop/RecentSales.java`, `JeuxBuildTest` créé, §6.1 à §6.4 | §5.5, §6, §10 |
| `maitre_archer` qui lance aussi la partie | mineur | Retenue, avec une nuance : la contradiction est levée en l'écrivant (deux PNJ lancent tant que Duncan n'a pas tranché), pas en retirant le bouton, car ce serait changer le comportement d'un marchand existant, décision réservée | §0.5, §2.3 |
| Pool `minijeu` absente du CLAUDE.md, preuve de la carte | mineur | Retenue. `CLAUDE.md` à T8 ; nom vérifié dans le plan effectif et capture de la carte au contrôle | §2.5, §3.4, §6.3 |
