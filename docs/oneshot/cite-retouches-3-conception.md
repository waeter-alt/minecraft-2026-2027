# Conception : cité impériale, retouches n° 3

Fiche : `.claude/oneshot/cite-retouches-3/fiche.md`, validée le 2026-12-11. Captures de Duncan : `captures/screen1.webp` à `screen5.webp`, toutes relues avant d'écrire ce document.
Base : branche `feature/cite-b2c`, HEAD `f42d9734`, worktree `.claude/worktrees/cite-b2c`. Une seule PR pour toute la cité. Pas de push, pas de PR, pas de merge.

## 0. À lire d'abord : ce que l'exploration a changé

1. **Aucun critère de la fiche n'est impossible ni contradictoire.** Deux points ont une lecture à trancher : la musique couvre-t-elle aussi les 3 s de « Prêt ? » (§3.2) ? L'enseigne « Bijouterie » doit-elle tenir sur une rangée au-dessus de la bague, ou dans un cadre autour d'elle (§5) ? Une version est proposée et construite pour chacun, et la question est posée à Duncan (voir « Questions »). Le chantier n'attend pas sa réponse.
2. **Point 6 (runes) : déjà fait sur `main`.** La PR #158 (`fix/sorts-sans-runes`, commit `95d19421`, mergée) retire de `mage.json` et `marchand_bazar.json` les pierres de rune, les bourses et l'autel. Elle ajoute aussi `SudShopsTest.noShopSellsRunes`. Pour ce chantier, il reste à faire `git merge origin/main` (étape 0) et à résoudre un **conflit sur `mage.json`**, puis à vérifier. Comme cette décision de Duncan retire aussi bourses et autel, ce n'est pas une question ouverte.
3. **« Tous les passants ont le modèle des enfants » : la cause est trouvée.** Dans Minecraft 1.21.1, `EntityModel.young` vaut **`true` par défaut** (vérifié dans `neoforge-21.1.216-sources.jar`, `EntityModel.java` ligne 14). Le rendu vanilla le remet à jour à chaque image (`model.young = entity.isBaby()`). Mais `FouleRenderer` pose son `PlayerModel` à la main et ne touche jamais ce champ. Résultat : `AgeableListModel.renderToBuffer` dessine tous les passants en bébés (tête × 0,75, corps × 0,5). C'est ce qu'on voit sur la capture 2. Les imposteurs lointains, eux, sont dessinés à taille adulte : en plus, chaque passant change donc brusquement de taille en passant le seuil de 48 blocs.
4. **Sauts des passants : quatre causes trouvées dans le code** (§2.3). La principale est le changement de voie à un croisement (`FouleSim.bifurquer`), qui téléporte le passant d'au plus 1,4 bloc en un tick, voire plus.
5. **Durée du morceau du stand de tir : 62,61 s** (2 761 248 échantillons à 44 100 Hz, lus dans l'en-tête Ogg du fichier du cache `fdc18992…`). La partie dure aujourd'hui 3 s + 60 s = 63 s : le morceau finit 0,4 s avant elle, et `ClientMusic` le relance parce que la piste d'un mini-jeu tourne en boucle.
6. **La cité n'est pas faite de blueprints** : elle est construite en Java (`Brush`, `Geant`, `Canvas`). Aucun fichier `.blueprint` n'est touché, et `check_blueprints.py` ne concerne donc aucun fichier de ce chantier. On le lance quand même au contrôle (il doit rester vert) et le rapport le dit.

## 1. Enseigne de l'Enchanteur : texte agrandi (capture 1)

### Constat
- `livre_geant` mesure 14 × 8 × 2 (`geants.json`). Il est posé par `cite/sud/Enchanteur.java:154` (`Geant.put(c, "livre_geant", DOOR_X, yg + 8, ZF + 1, SOUTH)`).
- Les pages ne forment qu'une texture : `textures/block/mat_livre_geant_pages.png`, 256 × 144, soit environ 18 px par bloc. La source est `art/cite-kit/bbmodel/livre_geant.bbmodel` (commit `e9dc7db0`).
- Disposition actuelle : « Enchantements » en haut de la page gauche (environ 107 px de large, majuscule d'environ 12 px, soit 0,65 bloc), un filet, trois lignes pointillées, « de qualité » en bas à gauche ; à droite, le cercle de runes, deux lignes pointillées, « supérieure ». Le texte n'occupe donc qu'environ un tiers de la hauteur des pages.
- Le script qui avait peint la calligraphie n'a **pas été commité**. `build6.js` dit seulement que le livre « est fait à part ». Il faudra donc refaire le générateur, cette fois versionné.

### Ce qu'on fait
- **Nouvelle mise en page, sur toute la double page** :
  - ligne 1 : « Enchantements », **à cheval sur les deux pages**, sur environ 90 % de la largeur. Les lettres font environ 2 fois la taille actuelle : capitales d'environ 1,3 bloc, initiale dorée conservée ;
  - ligne 2 : « de qualité » sur la page gauche, « supérieure » sur la page droite, chacun sur toute la largeur de sa page. Hauteur d'x d'environ 0,9 bloc, environ 1,4 fois la taille actuelle ;
  - **les lignes pointillées sont supprimées et le cercle de runes passe en petit**, entre les deux lignes de texte ou dans un coin (à placer pour ne pas gêner la lecture). On garde un seul filet fin sous chaque ligne, et seulement s'il ne colle pas aux lettres ;
  - le signet rouge (cube du modèle sur la reliure, moitié basse) ne doit couvrir aucune lettre : la ligne 1 passe au-dessus. On le vérifie sur la capture.
- **Résolution doublée** : la texture passe à 512 × 288, au même rapport. Les UV des modèles Java sont en unités 0…16, donc les 16 tuiles `livre_geant_t*.json` et `livre_geant_objet.json` ne changent pas si l'on garde le rapport. On le vérifie quand même au diff : seuls le `.png` et le `.bbmodel` doivent bouger. La résolution doublée sert seulement à garder un tracé calligraphique propre aux grandes tailles. C'est la taille des lettres qui rend le texte lisible, pas la résolution.
- **Outil** : la texture est peinte par un script versionné, `art/cite-kit/blockbench-scripts/livre_pages.py` (PIL, glyphes calligraphiques dessinés en pixels dans le script, sans police externe). Elle est ensuite **appliquée et exportée par Blockbench (MCP)** dans `livre_geant.bbmodel`, comme le veut la règle des assets. Si Blockbench ne répond pas : le dire aussitôt dans `questions`, sans contourner en silence.
- **Leçon de `6ea2b347`** : la réexportation avait perdu le bloc `display` de `livre_geant_objet.json`. Au diff, on vérifie que `display` est toujours là. Le `.bbmodel` le contient désormais.

### Fichiers
`art/cite-kit/blockbench-scripts/livre_pages.py` (nouveau), `art/cite-kit/bbmodel/livre_geant.bbmodel`, `mod/src/main/resources/assets/interregne/textures/block/mat_livre_geant_pages.png`. Si l'export les réécrit : `models/block/livre_geant_*.json`, à vérifier au diff.

### Preuve
- Capture Solas à la pose `93_enseigne_enchanteur` (le cadrage de Duncan, `CitePoses` : 18 blocs, de face, œil à 5), plus une capture **depuis le centre de la place devant la boutique** (nouvelle pose `93_enseigne_enchanteur_place`, à la distance réelle du centre de la place, calculée dans `CitePoses` à partir du plan). Critère de relecture : les trois mots se lisent sans zoomer sur la capture en 1920 × 1080.
- Contrôle chiffré, dans le script : hauteur des capitales de la ligne 1 ≥ 1,2 bloc et hauteur d'x de la ligne 2 ≥ 0,8 bloc, affichées à la génération et notées dans le rapport.

## 2. Foule (capture 2)

### 2.1 Densité ÷ 1,5
- Le nombre de passants côté client vaut `round(FouleSim.nombre(clipped) × FouleClient.FACTEUR)`, avec `FACTEUR = 2,5` et `nombre = round(longueur / 9)`.
- **On passe `FACTEUR` à 2,5 / 1,5 = 5/3.** `FouleSim.DENSITE` reste à 9 : ce nombre sert au serveur et aux GameTests, et le toucher décalerait des tests sans rien changer à ce qu'on voit. Le budget de dessin `FouleNiveaux` (160 modèles) ne bouge pas.
- **Mesure avant/après** :
  - JUnit `FouleDensiteTest` : sur le graphe réel de la cité, rapport entre les passants simulés avant (`2,5`) et après (`5/3`) = 1,5 ± 1 passant ;
  - en jeu, `ShaderBench` donne déjà `passants_foule` dans un rayon de 128 blocs et `foule_modele`/`foule_imposteurs` par pose. On le lance aux mêmes poses sur le code de `35ea83f6` (chiffres déjà présents dans `screenshots/cite-retouches-2-controle-final/` si les colonnes y sont, sinon relevés une fois avec `FACTEUR = 2,5` forcé par une propriété de banc `foule_facteur`), puis sur le nouveau code. Le rapport donne le tableau pose par pose.

### 2.2 Adultes 70 %, enfants 30 %, peaux variées
- **Modèle** : `FouleSim.Passant` reçoit un champ `enfant`, tiré de sa graine (hash propre, comme la teinte dans `FouleClient`) avec une probabilité `PART_ENFANTS = 0,3`. Il est déterministe : tous les clients voient les mêmes enfants.
- **Peaux** : on sépare la peau du rôle.
  - Adultes : les 4 peaux actuelles (`passant`, `passante`, `bourgeois`, `ouvrier`), avec la teinte et la taille propres à chacun (`a3a8c29f`). La taille adulte passe à 0,95…1,05 × celle d'un joueur.
  - Enfants : **3 peaux nouvelles** (`enfant_garcon`, `enfant_fille`, `enfant_mousse`), faites dans **Blockbench** comme les peaux de vendeurs (`art/cite-foule/<id>.bbmodel` et `.png`, export dans `textures/entity/foule/<id>.png`). Elles reprennent la palette des adultes (tissus bruns, rose, bleu), visages sans barbe. La taille enfant varie de 0,95 à 1,05 du modèle `young`.
  - `FouleSkins` gère une liste de peaux par identifiant (`ADULTES`, `ENFANTS`), et non plus `FouleSim.ROLES`. Le passant garde un rôle pour les répliques : le nom de sa peau pour un adulte, `enfant` pour un enfant.
- **Rendu** (`FouleRenderer.modeles`) : `model.young = FouleClient.enfant(i)` avant chaque `renderToBuffer`. Ce seul champ corrige le défaut constaté (§0.3) : les adultes redeviennent des adultes.
- **Imposteurs** : l'atlas passe à 2 vignettes (face, dos) par peau, à résolution doublée (32 × 64 par vignette, pixels doublés pour les adultes). La vignette d'un enfant reprend les proportions du modèle `young` (tête × 0,75, corps × 0,5, en tout 18/32 de la hauteur adulte), pour qu'un passant ne change ni de taille ni de silhouette en passant le seuil de 48 blocs. Le quad d'un enfant fait 18/32 de `HAUT`.
- **Répliques** : `dialogues.json` reçoit un rôle `enfant` avec 4 ou 5 répliques neutres, sans lieu, sans mécanique de jeu et sans lore (règle « pas de lore inventé »). `DialoguesTest` les couvre comme les autres. `Vendors.NAMES` reçoit le nom affiché « Enfant ».
- **Preuve du ratio** : JUnit `FouleEnfantsTest`. Sur le graphe réel, avec la graine du client (`0x43495445`) et le nombre réel de passants, la part d'enfants est comprise entre 27 et 33 %, chacune des 3 peaux d'enfant et des 4 peaux d'adulte apparaît au moins une fois, et le tirage est déterministe (deux simulations donnent la même liste).

### 2.3 Plus de sauts
Causes relevées dans le code, de la plus grave à la moins grave :

| # | Où | Effet |
|---|---|---|
| A | `FouleSim.bifurquer` | Au croisement, `p.s` prend la case **entière** d'une voie voisine (jusqu'à 1 bloc en diagonale, ± 1 en hauteur), et la position fractionnaire est perdue. Le passant se déplace de 0,5 à environ 2 blocs **en un tick**. En dessous de `SAUT = 1,5`, `FouleClient` l'interpole sur un seul tick (un glissé de 50 ms, vu comme un saut) ; au-dessus, il le téléporte. Le changement arrive aussi en bout de voie (chance 0,7). |
| B | `FouleClient.onTick`, branche `saut` | Quand un saut est détecté, le pas de côté (`coteX/Z`, jusqu'à 1,25 bloc) est remis à zéro d'un coup : saut latéral en plus. |
| C | `FouleClient.cote` | Le pas de côté se rapproche de sa cible à 12 % par tick. Si la cible change d'un côté à l'autre (2,5 blocs), le passant glisse de 0,3 bloc par tick : trop vite pour une marche. |
| D | `FouleClient.recevoir` | À chaque réception, toute la foule est **reconstruite** et chacun repart d'une nouvelle place. Cela arrive quand on rentre dans la cité après en être sorti, même pour quelques mètres au bord, ou sur un renvoi. |
| E | `FouleRenderer` | Le modèle (bébé, voir §0.3) et l'imposteur (adulte) n'ont pas la même taille au seuil de 48 blocs. C'est corrigé par §2.2. |

L'interpolation (`getGameTimeDeltaPartialTick`, `x0 → x1`) et le pas de simulation (un tick par passant à moins de 128 blocs) sont corrects. Le changement de niveau de détail ne déplace pas les passants : il n'agit que sur la taille (E). La synchro réseau n'entre pas en jeu : chaque client fait marcher la foule lui-même. Elle intervient seulement au renvoi (D).

**Correctifs** :
- **A, dans la logique pure** : à une bifurcation, `FouleSim` garde un **raccord** `(rx, ry, rz)` = ancienne position − nouvelle position. La position publiée (`x()`, `y()`, `z()`) vaut la position sur la voie plus le raccord. Le raccord se résorbe en ligne droite à au plus `vitesse` par tick. La vitesse vue reste donc ≤ 2 × `VITESSE_MAX` = 0,12 bloc/tick, et le passant rejoint sa nouvelle voie en quelques pas au lieu de sauter. Parmi les cases liées, on prend désormais celle qui est la plus proche de la position fractionnaire, pas une au hasard. La règle des zones reste vraie : le raccord va d'une case hors zone à une autre case hors zone, voisine. Si le point affiché tombe quand même dans une zone, le raccord est remis à zéro et ce cas est compté dans `refus()`, qui doit rester à 0 sur un graphe coupé (test existant).
- **B** : on supprime la remise à zéro du pas de côté. La branche `saut` ne sert plus qu'à la (re)construction et aux passants lointains (> 128 blocs, simulés par paquets de 20 ticks), qui sont hors de vue.
- **C** : le pas de côté se rapproche de sa cible d'au plus 0,04 bloc par tick (lissage plafonné).
- **D** : `FouleClient.recevoir` compare le graphe et les zones reçus à ceux qu'il a déjà (mêmes octets). S'ils sont identiques, la simulation continue sans reconstruction. On ne reconstruit que si les données changent vraiment (nouvelle génération, éditeur de PNJ).
- **Logique client testable** : le pas client (pas de côté, écart devant le joueur, détection de saut) est sorti de `FouleClient` dans une classe pure, `cite/foule/FouleLissage`, sans classe Minecraft. Le test des blocs (`libre`) y est un prédicat injecté. `FouleClient` n'en garde que le branchement.

**Preuves** :
- JUnit `FouleSautsTest` : graphe réel de la cité (comme `FouleVoiesTest`), tous les passants actifs, 6 000 ticks, `FouleSim` puis `FouleLissage` (avec un prédicat `libre` qui refuse une case sur trois, pour exercer les pas de côté). Il vérifie que, pour chaque passant et chaque tick, la distance affichée parcourue est ≤ 0,15 bloc. Il vérifie aussi qu'au moins 500 bifurcations ont eu lieu (le test passe bien là où le défaut était) et que `refus() == 0`.
- En jeu : `ShaderBench` ajoute à `results.csv` deux colonnes mesurées côté client sur les passants à moins de 48 blocs pendant toute la durée de la mesure : `foule_pas_max` (plus grande distance `x1 − x0` en un tick) et `foule_sauts` (nombre de pas > 0,25 bloc). Critère : `foule_pas_max ≤ 0,15` et `foule_sauts = 0` à toutes les poses de rue. On ajoute une **rafale de 8 captures**, une tous les 5 ticks, au cadrage de la capture 2 (nouvelle pose `94_foule_rafale`, si `RouteShot` sait faire une rafale ; sinon `ShaderBench` avec `repeat`). Le rapport la montre.

### Fichiers
`cite/foule/FouleSim.java`, `cite/foule/FouleLissage.java` (nouveau), `client/cite/foule/FouleClient.java`, `FouleRenderer.java`, `FouleSkins.java`, `FouleInteraction.java` (rôle de l'enfant), `cite/shop/Vendors.java` (nom), `resources/interregne/cite_imperiale/dialogues.json`, `art/cite-foule/*.bbmodel|png`, `textures/entity/foule/*.png`, `client/dev/ShaderBench.java` (colonnes), tests `FouleDensiteTest`, `FouleEnfantsTest`, `FouleSautsTest`, docs `mod/docs/cite-imperiale-foule.md`.

### Capture
Même cadrage que la capture 2 (rue au pied de la tour du mage, regard vers la halle et l'horloge, œil à hauteur de joueur), nouvelle pose `94_foule_rue` dans `CitePoses`. Elle sert à juger le nombre, les adultes et les enfants. Capture avant prise sur `35ea83f6` (ou relue dans les captures du n° 2 si la même pose y est), capture après sur le nouveau code.

## 3. Stand de tir (capture 3)

### 3.1 Éclairage
- Constat (`cite/jeux/StandDeTir.java`) : le plafond est à sol + 9. Il y a 8 lanternes suspendues à sol + 8, contre les murs (z 4 et 14), et 3 dans la halle. Les cibles sont sur l'axe z 9, à 1,25 bloc du sol, à environ 5 blocs en largeur et 6 en hauteur de la lanterne la plus proche : la lumière de bloc y vaut environ 4 à 6. C'est ce que montre la capture 3.
- Contrainte : rien dans le volume de tir (x 8…23, z 4…14, sol + 1…+ 4).
- **Ce qu'on pose** :
  - une rangée de **lustres** du kit (`lustre_dore`, déjà au catalogue) **sur l'axe du couloir** (z 9), à sol + 8, aux x 10, 14, 18 et 22, au-dessus du volume de tir ;
  - des **plafonniers encastrés** : un bloc de plafond sur deux, le long de deux lignes (z 6 et z 12), remplacé par un bloc lumineux du kit ou de la lanterne de mer habillée. Le bloc exact est choisi dans `kit.json` (`lumiere` > 0, aspect bois ou fer forgé, pas un néon). Il éclaire le sable et les rails de façon uniforme ;
  - deux **appliques** au-dessus de la toile du désert (x 23, sol + 5, z 6 et 12), tournées vers la piste, pour que les cibles de la dernière rangée ne soient pas à contre-jour ;
  - dans la halle, une lanterne de plus au-dessus du comptoir et une près du pas de tir.
- **Pas de surexposition** : on vise une lumière de bloc de 12 à 14 aux cibles, et non 15 partout. Le rendu Solas tranche à la capture : si le sable sature, on enlève les plafonniers d'une ligne.
- **Preuves** :
  - GameTest `tirSalleEclairee` (lot `tir` de `JeuxTests`, construit avec `Site.flat` comme le casino ligne 160) : après la construction et 40 ticks de moteur de lumière, `getBrightness(LightLayer.BLOCK)` ≥ 11 au centre de chaque plan de cibles (`ArcheryRange`, profondeurs 7, 11, 12 et 15) à sol + 1 et sol + 2, ≥ 10 sur le sol du couloir sur une grille de 2 blocs et dans la halle, et rien dans le volume de tir (le test de contrat existant reste vert) ;
  - capture Solas au cadrage de la capture 3 (depuis le comptoir de la halle, regard vers la toile, pose `93_interieur_stand_tir`), de jour, en partie lancée pour que les cibles soient debout. Si `RouteShot` ne peut pas lancer de partie, on prend une seconde capture du couloir avec les cibles posées en `BlockDisplay` par une commande de dev, si elle existe. Sinon le rapport le dit.

### 3.2 Durée de la partie = durée du morceau, sans boucle
- **Lecture du fichier** : le serveur ne possède pas le `.ogg`. Le pack de musiques est `side = "client"` et n'est jamais dans le jar. La durée est donc **lue dans le fichier au moment où il est publié**, puis transmise au serveur par une donnée du mod :
  - `env.gradle` : un petit lecteur Ogg/Vorbis (fréquence dans l'en-tête d'identification, position de granule de la dernière page) donne le nombre d'échantillons ;
  - `publishMusique` écrit `mod/src/main/resources/data/interregne/musiques/durees.json` : `{ "minijeu/stand_de_tir": { "echantillons": 2761248, "frequence": 44100 } }`. Toutes les pistes y passent, mais seul le pool `minijeu` sert pour l'instant ;
  - une tâche `musiqueDurees` remplit ce fichier pour les pistes déjà publiées, à partir du cache de `syncEnv`. On la lance une fois dans ce chantier pour `stand_de_tir` ;
  - `checkEnv` signale un **PROBLÈME** si une piste du pack n'a pas d'entrée dans `durees.json`, ou si son entrée ne correspond pas au fichier synchronisé. Un morceau remplacé ne peut donc plus désynchroniser le jeu sans que personne le voie.
- **Côté jeu** : la classe `music/MusiqueDurees` (lecture de `durees.json` au chargement des données, comme les catalogues `cite_shops`) donne `ticks(piste)` = arrondi de (échantillons / fréquence × 20). Pour le stand, c'est 1 252 ticks. `ArcheryGame` remplace la constante `DURATION` par `duree()` = `MusiqueDurees.ticks("minijeu/stand_de_tir") − WARMUP`, soit **1 192 ticks (59,6 s)**. Si l'entrée manque, on revient à 1 200 et on l'écrit dans le journal. `ArcheryScreen` (« 60 s ») et les deux usages de `JeuxTests` lisent `duree()`.
- **Lecture proposée (question 1)** : la musique part au paiement, avec le « Prêt ? » (`ArcheryGame.start`, ligne 191, inchangé). Le morceau couvre donc préparation + tir, et la partie finit avec lui. L'autre lecture, où la musique part à la fin de la préparation et où le tir dure 62,6 s, se fait en déplaçant une ligne et en changeant `duree()`. Elle est décrite dans la question.
- **Sans boucle** : dans `ClientMusic.startTrack`, la piste d'un mini-jeu est jouée **sans boucle** (`new ZoneMusicInstance(id, owner == CITY)`). Une fois la piste finie pendant que `owner == MINIGAME`, `onTick` ne la relance pas : un drapeau `miniJeuJoue`, remis à zéro à chaque `MiniJeuMusicPayload(true, …)`, empêche le redémarrage après `CITY_RESTART`. À la fin de partie (paiement de fin, abandon, mort), le comportement actuel reste : fondu court à l'arrêt. Pour une partie allée au bout, le fondu tombe sur un morceau déjà fini, à 1 tick près.
- **Preuves** :
  - JUnit `ArcheryDureeTest` : `WARMUP + duree() == MusiqueDurees.ticks("minijeu/stand_de_tir")`, à partir de `durees.json` lu sur le classpath. Si le `.ogg` synchronisé est présent (`run/client/interregne/musiques/…/stand_de_tir.ogg`, ou le cache `run/.env-cache/musiques/`), le test relit l'en-tête Ogg et vérifie que `durees.json` dit vrai, à un tick près. Sans le fichier, cette seconde partie est sautée par `Assumptions`, et c'est alors `checkEnv` qui garantit la cohérence ;
  - GameTest `tirMusique` étendu : la partie se termine (`end(…, true)`) au tick `startTick + MusiqueDurees.ticks(...)`, et `MiniJeuMusique.playing` devient faux à ce tick-là ;
  - le fait que la piste ne boucle pas côté client se vérifie en jeu : une partie complète dans le client caché, journal `ClientMusic` (une ligne au démarrage de piste, une à la fin) avec 1 démarrage, 0 relance et une fin à ± 1 s de la fin de partie. Le rapport cite ces lignes.

### Fichiers
`cite/jeux/StandDeTir.java`, `cite/jeux/ArcheryGame.java`, `client/cite/ArcheryScreen.java`, `client/music/ClientMusic.java`, `music/MusiqueDurees.java` (nouveau), `data/interregne/musiques/durees.json` (nouveau), `mod/env.gradle`, `dev/gametest/JeuxTests.java`, test `ArcheryDureeTest`, docs `mod/docs/cite-imperiale-stand-de-tir.md` et `mod/docs/musiques.md` (la durée y est notée), et la section « Quand on ajoute une ressource » du `CLAUDE.md` si `publishMusique` change d'usage (une ligne : la durée est écrite d'elle-même).

## 4. Écriteau de la Forge retourné (capture 4)

- Constat : `cite/sud/Forge.java:182` pose `Geant.put(c, "ecriteau_forge", X1 + 1, yg + 1, ZF + 1, SOUTH)`. La pièce fait 4 × 3 × 1, avec l'accroche `[0, 0, 0]` et les poteaux aux x 15 et 18. Le texte est peint d'un seul côté.
- **Ce qu'on fait** : tourner de 180°, face `NORTH`, **sur les mêmes cases**. Comme l'accroche est au coin, il faut la déplacer à l'autre extrémité : on calcule les cellules avec `Geant.pose(...)`, et un test vérifie qu'elles sont les mêmes avant et après. Les poteaux restent aux x 15 et 18. Les rayons de la rue vers l'emblème du forgeron, qui passent au-dessus de l'écriteau (commentaire de `Forge.java`), ne changent donc pas.
- **Tests** : `CiteEnseignesTest` exige qu'une enseigne regarde la façade déclarée du bâtiment. On ajoute un champ `retourne` à `Sign` (vrai pour `ecriteau_forge`) : le test attend alors la face opposée. Toutes ses autres règles restent : adossée, rien de caché, cases dans la parcelle.
- **Capture** : la pose `93_enseigne_forge` de `CitePoses` est refaite **depuis l'allée de la flèche rouge**, c'est-à-dire du côté où l'on arrive vers la face retournée. Même distance (10) et même hauteur d'œil (4) que la capture de Duncan, angle symétrique. On ajoute une capture de contrôle au cadrage exact de la capture 4, où l'on doit voir le dos de l'écriteau.
- Fichiers : `cite/sud/Forge.java`, `src/test/.../CiteEnseignesTest.java`, `src/test/.../CitePoses.java`.

## 5. Enseigne « Bijouterie » (capture 5)

### Mesure de la surface autour de la bague (exigée par les notes de lancement)
Repère de `cite/sud/Bijouterie.java` : façade à z = 12, `DOOR_X = 7`, rez-de-chaussée `yg…yg+5`, bande dorée de l'étage 1 à `f1 = yg+6`, bande de l'étage 2 à `f2 = yg+10`. Plan des enseignes : z = 13, devant le mur.

| Rangée | Ce qu'il y a en z = 13 | Libre |
|---|---|---|
| yg+7, yg+8 | Fenêtres de l'étage 1 en x 3-4 et 10-11 (dans le mur). Volets bleus en x 2, **5**, **9** et 12. **Bague** (`Devanture` « joaillier ») en (7, yg+7), son modèle montant dans yg+8 | x 6 et 8 seulement, qui sont des voisines de la bague (interdites par la règle « rien dans les 8 cases autour d'un emblème ») |
| **yg+9** | Rien, sauf une applique de fenêtre possible en x 4 et x 11 (`Brush.window`, tirage `noise < 0,6`). La capture 5 n'en montre aucune | **x 5…9 au moins, x 3…11 sans appliques** |
| yg+10 | Rebords (trappes) des fenêtres de l'étage 2 en x 3-4 et 10-11 | x 5…9 |

Le cadre rouge de Duncan va de x 5 à x 9 et de yg+7 à yg+9. La seule place qui tient **sans rien toucher à la structure**, ni aux volets, ni aux fenêtres, ni à la bague, est la **rangée yg+9, juste au-dessus de la bague**, dans le cadre.

### Ce qu'on fait
- Nouvelle pièce géante **`enseigne_bijouterie`, 7 × 1 × 1**, accroche `[3, 0, 0]`, posée en (7, yg+9, 13) face au SUD. Elle couvre x 4…10, déborde d'un bloc de chaque côté du cadre et reste centrée sur la bague. Si le tirage pose une applique en x 4 ou x 11, l'appel `Brush.window` de ces deux fenêtres reçoit un `false` pour l'applique : ce n'est pas un changement de structure, juste une lanterne en moins.
- Si l'on tient strictement au cadre, une variante en **5 × 1** (x 5…9) est prête : même texte, police proportionnelle.
- Style des autres enseignes (`build6.js`, retouches n° 2) : bandeau bois sombre et laiton, texte peint dans la texture, police étroite 4 × 7 à l'échelle 2. « Bijouterie » fait 10 lettres × 10 px = 100 px ≤ 112 px (7 blocs). Lettres de 14 px, comme le minimum fixé au n° 2. Couleurs du joaillier : bleu `0x2C6AD8` (`CiteKitColors`) et or. Le modèle peut dépasser de 2 à 3 px en haut et en bas de sa rangée, pour un cadre plus épais, sans entrer dans une case occupée.
- Fait dans **Blockbench** (script `build7.js`, sur le modèle de `build6.js`). On écrit `geants.json` (entrée et nom), `lang` fr/en, les modèles des tuiles et `geants_cellules.json` (par `saveGeant`). La pièce rejoint l'onglet créatif « Cité impériale » avec les autres géants : on vérifie qu'elle y est bien et qu'elle ne déborde pas de sa case.
- `CiteEnseignesTest` : nouvelle ligne `Sign("enseigne_bijouterie", "bijouterie", "Bijouterie", 9, 9, false)`. `CitePoses` : cadrage de la capture 5 (de face, environ 12 blocs, œil à hauteur de joueur), pose `93_enseigne_bijouterie`.
- **Question 2** : si Duncan voulait un cadre **autour** de la bague et pas un bandeau au-dessus, il faut avancer la bague d'un bloc (z 14) pour qu'elle pende devant le panneau. Ce serait une retouche de la pose de l'emblème. On ne la fait pas sans son accord.

### Fichiers
`art/cite-kit/blockbench-scripts/build7.js` (nouveau), `art/cite-kit/bbmodel/enseigne_bijouterie.bbmodel` (nouveau), textures et modèles `enseigne_bijouterie*`, `data/interregne/cite_kit/geants.json`, `geants_cellules.json`, `lang/fr_fr.json` et `en_us.json`, `cite/sud/Bijouterie.java`, `CiteEnseignesTest.java`, `CitePoses.java`.

## 6. Plus de runes en vente
- Étape 0 : `git merge origin/main`. **Conflits attendus** (vérifiés par `git merge-tree`) :
  - `mod/src/main/resources/data/interregne/cite_shops/mage.json` : garder les ajouts de la branche et la suppression de `main` (catégorie « Runes » entière : 6 pierres, 3 bourses, autel) ;
  - `launcher/pack/pack.toml` : prendre `main`, puis `launcher/scripts/refresh-index.ps1` pour recalculer l'empreinte de l'index.
- `main` ajoute 10 lignes à `mod/env/mods.txt` (Spell Engine et dépendances, pour `SpellCostTests`) : `./gradlew syncEnv` est **obligatoire** (tâche lourde) avant le build et les GameTests.
- Vérifications :
  - `SudShopsTest.noShopSellsRunes` (venu de `main`), vert, aussi sur les boutiques ajoutées par la branche (le test parcourt tout le dossier) ;
  - un `grep` des répliques (`dialogues.json`) et des textes de boutique : aucune mention de runes à acheter ;
  - GameTest `SpellCostTests` (de `main`), vert dans la branche.
- Capture : UiShot de la fenêtre de boutique du mage, onglets visibles, sans catégorie « Runes », puis celle du Bazar. Ces cibles existent dans `UiScenarios` ; sinon on en ajoute une. Pas de shader, inutile pour une fenêtre. Le rapport le dit.

## 7. Ordre des tâches et partage des fichiers

```
T0 merge main + syncEnv + build/tests ──┬─> T1 livre (Blockbench) ─> T5 Bijouterie (Blockbench) ─> T6 peaux d'enfants (Blockbench)
                                         ├─> T2 foule : logique, lissage, rendu (Java) ──────────────────────┘ (T6 branche les peaux)
                                         ├─> T3a stand : lumière (StandDeTir.java + GameTest)
                                         ├─> T3b stand : durée + musique (ArcheryGame, ClientMusic, env.gradle, durees.json)
                                         └─> T4 Forge (Forge.java, CiteEnseignesTest, CitePoses)
Contrôle : captures Solas (un seul client, toutes les poses), ShaderBench foule avant/après, suite complète, checkEnv
Fin : Cite_test_80 régénéré et republié UNE fois, puis rapport
```

- **Un seul Blockbench** : T1, T5 et T6 se suivent. T5 et T1 réécrivent tous deux `geants_cellules.json`.
- **Fichiers partagés** : `CiteEnseignesTest` et `CitePoses` sont touchés par T4 puis T5 : T5 attend que T4 soit commité. `JeuxTests` est touché par T3a et T3b : T3b attend T3a, ou les deux vont dans une même tâche si l'ordonnanceur le préfère. `CitePoses` reçoit aussi les poses de foule (T2) et du stand (T3a) : on les ajoute pendant la phase de contrôle, dans un seul commit, pour éviter les conflits.
- **Preuve ciblée par tâche** (profil) : `compileJava`, puis `test --tests '<zone>*'`, un passage de GameTests si la tâche en touche, et aucun client. Tous les clients sont regroupés en **un seul lancement** de captures au contrôle.
- `Cite_test_80` : `bash tools/cite_test_world.sh Cite_test_80`, puis `./gradlew publishSave -Psave="Cite_test_80"`, puis commit de `mod/env/saves.json`. **Une seule fois**, après le dernier commit qui change la cité, et `level.dat` vérifié (créatif, commandes autorisées).

## 8. Comment chaque critère de « fini » est prouvé

| Critère de la fiche | Preuve |
|---|---|
| Capture Solas par point, au cadrage de Duncan, relue | Un lancement `RouteShot` + `ShaderBench final=solas` avec les poses `93_enseigne_enchanteur`, `93_enseigne_enchanteur_place`, `94_foule_rue`, `94_foule_rafale`, `93_interieur_stand_tir`, `93_enseigne_forge` (allée) et contrôle (cadrage capture 4), `93_enseigne_bijouterie`, plus UiShot des boutiques mage et Bazar. Chacune est relue et commentée dans le rapport, avant/après côte à côte |
| Foule : densité avant/après | `FouleDensiteTest` (1,5 ± 1), puis `ShaderBench` `passants_foule`/`foule_modele` aux mêmes poses, sur `35ea83f6` et sur le nouveau code |
| Foule : ratio adultes/enfants par un test | `FouleEnfantsTest` (27 à 33 %, toutes les peaux, déterministe) |
| Foule : plus de saut | `FouleSautsTest` (≤ 0,15 bloc/tick, plus de 500 bifurcations, `refus = 0`), colonnes `foule_pas_max` / `foule_sauts` de `ShaderBench`, rafale `94_foule_rafale` |
| Stand : partie = morceau, par un test | `ArcheryDureeTest` + `tirMusique` étendu ; `checkEnv` pour la cohérence fichier ↔ `durees.json` ; journal `ClientMusic` d'une partie complète (pas de relance) |
| Stand : éclairage | GameTest `tirSalleEclairee` (lumière ≥ 11 aux cibles) + capture Solas |
| `check_blueprints.py` sur chaque blueprint touché | Aucun blueprint touché (cité en Java). Le script tourne quand même au contrôle et le rapport le dit |
| Build, JUnit, GameTests verts, `checkEnv` sans PROBLÈME | Contrôle final : `build`, `test` avec `-Dinterregne.enseignes.strict=true`, `tools/gametest_repete.sh 3`, `checkEnv` |
| `Cite_test_80` une seule fois, à la fin | §7, commit `saves.json` dernier commit « cité » du chantier |
| Rapport avec captures avant/après | Avant : captures de Duncan et poses relancées sur `35ea83f6` (ou celles du n° 2 au même cadrage) ; après : contrôle final |

## 9. Risques

- **Blockbench indisponible** : T1, T5 et T6 bloqués. On le dit aussitôt (`questions`), sans repli en script seul.
- **Lisibilité du livre sous Solas** : de très grandes lettres calligraphiques peuvent « baver » avec le flou du shader. La capture tranche. Si besoin, on épaissit les pleins plutôt que d'ajouter de la taille.
- **`model.young` et les calques** : `PlayerModel` en `young` dessine aussi le chapeau, la veste et les manches avec le même facteur (ils sont dans `bodyParts()`/`headParts()`). À vérifier en capture de près.
- **Raccord et zones** : le point affiché pendant un raccord pourrait frôler le coin d'une zone de vendeur. C'est couvert par la remise à zéro et le compteur `refus`, testé à 0.
- **Changement de tirage de la foule** : ajouter `enfant` et la peau consomme des tirages. Toute la foule est redistribuée et aucun ancien emplacement n'est gardé. C'est sans effet : il n'y a pas de compatibilité de sauvegarde à garder (règle du projet).
- **Durée du stand** : 59,6 s au lieu de 60 s rend les scores un peu moins comparables avec les records existants. Il n'y a rien en production : c'est sans enjeu.
- **Fin de musique à ± 1 tick** : le flux audio démarre avec une petite latence côté client. La fin de partie tombe au plus quelques centièmes de seconde avant la fin du morceau, et le fondu d'arrêt la couvre.
- **Conflit `pack.toml`** : il faut recalculer l'index (`refresh-index.ps1`) et ne pas recopier une empreinte à la main.
- **Un seul client** : toutes les captures et la partie de stand jouée passent par un lancement unique, sous le verrou. Si la partie automatique n'est pas faisable par `PlayDriver`, on prend la preuve « sans boucle » dans les journaux d'une partie lancée par commande de dev. Si elle manque aussi, le rapport le dit.

## Questions pour Duncan (le chantier ne les attend pas)

1. Stand de tir : le morceau (62,6 s) doit-il couvrir les 3 s de « Prêt ? » et le tir (proposé et construit : tir de 59,6 s), ou démarrer à la fin de la préparation, avec un tir de 62,6 s ?
2. Bijouterie : un bandeau « Bijouterie » d'une rangée juste au-dessus de la bague (proposé : il tient sans toucher la façade) te convient-il, ou veux-tu un cadre autour de la bague, ce qui oblige à l'avancer d'un bloc ?
3. Foule : 4 peaux d'adultes (teintes et tailles variées) et 3 peaux d'enfants nouvelles te suffisent-elles, ou veux-tu d'autres peaux d'adultes ?
4. Foule : les enfants disent 4 ou 5 répliques neutres au clic droit (sans lieu ni mécanique de jeu). Préfères-tu qu'ils ne disent rien ?
