# Conception : cité impériale, retouches n° 3 (révisée après critique)

Fiche : `.claude/oneshot/cite-retouches-3/fiche.md`, validée le 2026-12-11. Captures de Duncan : `captures/screen1.webp` à `screen5.webp`, toutes relues avant d'écrire ce document.
Base : branche `feature/cite-b2c`, HEAD `4a4924d9` (conception v1 sur `f42d9734`), worktree `.claude/worktrees/cite-b2c`. Une seule PR pour toute la cité. Pas de push, pas de PR, pas de merge.

La v1 de ce document a été critiquée (19 remarques, dont plusieurs en double). Le bilan est au §10 : chaque remarque y est retenue ou écartée, avec la raison. Le corps du document intègre déjà les corrections retenues.

## 0. À lire d'abord : ce que l'exploration a changé

1. **Un critère de la fiche ne se fait pas à la lettre : l'écriteau de la Forge (§4).** « Retourne-le de 180° » sur les mêmes cases colle sa face peinte contre la façade de la forge (écriteau en z 21, mur avant plein en z 20, sans jeu) : on ne la lirait de nulle part. Le sens à donner à la flèche rouge est **réservé à Duncan** (question 1). Le chantier pose une version qui respecte l'intention (« se lit depuis l'allée par laquelle on arrive »), la prouve lisible, et pose la question.
2. Deux autres points ont une lecture à trancher : la musique couvre-t-elle aussi les 3 s de « Prêt ? » (§3.2, question 2) ? L'enseigne « Bijouterie » est-elle un bandeau au-dessus de la bague ou un cadre autour d'elle (§5, question 3) ? Une version est construite pour chacun, le chantier n'attend pas.
3. **Point 6 (runes) : à moitié fait sur `main`.** La PR #158 (`fix/sorts-sans-runes`, `95d19421`, mergée) a retiré les runes de `mage.json` et `marchand_bazar.json` et ajouté `SudShopsTest.noShopSellsRunes`. Mais **elle n'a pas touché le générateur** `mod/tools/gen_boutiques.py`, source déclarée des catalogues (`Boutiques.java:12`), qui écrit toujours 6 pierres, 3 bourses et l'autel chez le mage (l. 203-207) et l'autel au Bazar (l. 297). Il faut corriger le script et régénérer les deux JSON (§6).
4. **« Tous les passants ont le modèle des enfants » : la cause est trouvée.** Dans Minecraft 1.21.1, `EntityModel.young` vaut **`true` par défaut** (`neoforge-21.1.216-sources.jar`, `EntityModel.java` l. 14). Le rendu vanilla le remet à jour à chaque image ; `FouleRenderer` pose son `PlayerModel` à la main et ne touche jamais ce champ : tous les passants sont dessinés en bébés. Les imposteurs lointains sont à taille adulte, d'où aussi un changement de taille au seuil de 48 blocs.
5. **Sauts des passants : cinq causes trouvées dans le code** (§2.3). La principale est le changement de voie à un croisement (`FouleSim.bifurquer`).
6. **Durée du morceau du stand de tir : 62,61 s** (2 761 248 échantillons à 44 100 Hz, en-tête Ogg du fichier du cache `fdc18992…`). La partie dure 3 s + 60 s = 63 s, et `ClientMusic` relance le morceau parce que la piste d'un mini-jeu boucle.
7. **La cité n'est pas faite de blueprints** : elle est construite en Java (`Brush`, `Geant`, `Canvas`). Aucun `.blueprint` n'est touché. `check_blueprints.py` tourne quand même au contrôle et le rapport le dit.
8. **Le plan d'éclairage de la v1 était faux** (§3.1) : des lustres à sol + 8 ne donnent que 8 de lumière aux cibles. Le nouveau plan est calculé source par source.
9. **Charge** : 4 h, c'est serré. Le plan v1 a été allégé (pas d'atlas doublé, pas de plafonniers, pas de propriété de banc `foule_facteur`, mesure « avant » relue dans les résultats du n° 2). Ordre de renoncement si le temps manque : §9.

## 1. Enseigne de l'Enchanteur : texte agrandi (capture 1)

### Constat
- `livre_geant` mesure 14 × 8 × 2 (`geants.json`), posé par `cite/sud/Enchanteur.java:154`.
- Les pages sont une seule texture : `textures/block/mat_livre_geant_pages.png`, 256 × 144 (environ 18 px par bloc). Source : `art/cite-kit/bbmodel/livre_geant.bbmodel` (commit `e9dc7db0`).
- Disposition actuelle : « Enchantements » en haut de la page gauche (environ 107 px, capitale d'environ 12 px, soit 0,65 bloc), un filet, trois lignes pointillées, « de qualité » en bas à gauche ; à droite le cercle de runes, deux lignes pointillées, « supérieure ». Le texte n'occupe qu'un tiers de la hauteur.
- **La reliure n'est pas plane** : le dos `[104,0,26]-[120,128,32]` se voit entre les pages (x 110 à 114 du modèle, la barre verticale de la capture 1), et les segments `page_*_4` sont en retrait de 4 unités (z 12) par rapport à `page_*_3` (z 8). Un mot posé à cheval sur les deux pages serait coupé par la barre et décalé par la marche.
- Le script qui avait peint la calligraphie n'a pas été commité. Il faut un générateur versionné.

### Ce qu'on fait
- **Aucune lettre sur la reliure.** Le script lit dans le `.bbmodel` les UV des segments `page_*_4` et du dos, et les traite comme zone interdite : il échoue si un pixel de glyphe y tombe. Chaque ligne reste donc sur une seule page, sur ses segments plans.
- **Nouvelle mise en page** :
  - page gauche : « Enchantements » sur toute la largeur plane de la page, capitales d'environ 1 bloc (1,5 fois l'actuel), initiale dorée conservée, sur une ou deux hauteurs de ligne selon ce que le tracé permet ;
  - page droite : « de qualité » puis « supérieure », chacun sur toute la largeur plane de la page, hauteur d'x d'environ 0,7 bloc ;
  - les lignes pointillées sont supprimées ; le cercle de runes passe en petit dans un coin bas de la page gauche, sans toucher le texte ; un seul filet fin sous chaque ligne, seulement s'il ne colle pas aux lettres ;
  - le signet rouge (cube sur la reliure, moitié basse) ne couvre aucune lettre, ce que la zone interdite garantit aussi.
- **Résolution doublée** : 512 × 288, même rapport. Les UV des modèles Java (0…16) ne changent pas ; au diff, seuls le `.png` et le `.bbmodel` doivent bouger. La résolution sert à un tracé propre, la lisibilité vient de la taille des lettres.
- **Outil** : texture peinte par `art/cite-kit/blockbench-scripts/livre_pages.py` (PIL, glyphes calligraphiques dessinés dans le script, sans police externe), puis **appliquée et exportée par Blockbench (MCP)**. Si Blockbench ne répond pas : le dire aussitôt dans `questions`, sans contourner.
- **Leçon de `6ea2b347`** : au diff, le bloc `display` de `livre_geant_objet.json` doit être toujours là.

### Fichiers
`art/cite-kit/blockbench-scripts/livre_pages.py` (nouveau), `art/cite-kit/bbmodel/livre_geant.bbmodel`, `mod/src/main/resources/assets/interregne/textures/block/mat_livre_geant_pages.png`. Si l'export les réécrit : `models/block/livre_geant_*.json`, vérifiés au diff.

### Preuve
- Contrôle chiffré affiché par le script et noté dans le rapport : capitales de « Enchantements » ≥ 0,95 bloc, hauteur d'x des deux autres lignes ≥ 0,65 bloc, 0 pixel de glyphe en zone interdite.
- Captures Solas à la pose `93_enseigne_enchanteur` (cadrage de Duncan) et à la nouvelle pose `93_enseigne_enchanteur_place` (centre de la place devant la boutique, distance calculée dans `CitePoses` depuis le plan). Critère de relecture : les trois mots se lisent sans zoomer, en 1920 × 1080.

## 2. Foule (capture 2)

### 2.1 Densité ÷ 1,5
- Passants côté client : `round(FouleSim.nombre(clipped) × FouleClient.FACTEUR)`, avec `FACTEUR = 2,5` et `nombre = round(longueur / 9)`.
- **`FACTEUR` passe à 2,5 / 1,5 = 5/3** (il reste `final`). `FouleSim.DENSITE` reste à 9 (serveur et GameTests). Le budget `FouleNiveaux` (160 modèles) ne bouge pas.
- **Mesure avant/après** :
  - JUnit `FouleDensiteTest` : sur le graphe réel de la cité, nombre de passants avec 2,5 puis 5/3 : rapport 1,5 ± 1 passant ;
  - en jeu : les chiffres « avant » existent déjà, `screenshots/cite-retouches-2-controle-final/` contient `passants_foule`, `foule_modele` et `foule_imposteurs` par pose (code de `f42d9734`, même foule que `35ea83f6`). On relance `ShaderBench` aux mêmes poses sur le nouveau code. Le rapport donne le tableau pose par pose. Pas de propriété de banc `foule_facteur` (abandonnée).

### 2.2 Adultes 70 %, enfants 30 %, peaux variées
- **Logique pure** (`FouleSim.Passant`, testable en JUnit) : champs `enfant` (probabilité `PART_ENFANTS = 0,3`) et `peau` (identifiant), tirés de la graine du passant. Déterministe : tous les clients voient les mêmes enfants. Les listes de peaux vivent dans `FouleSim` : `PEAUX_ADULTES` = les 4 peaux actuelles (`passant`, `passante`, `bourgeois`, `ouvrier`), `PEAUX_ENFANTS` = `enfant_garcon`, `enfant_fille`, `enfant_mousse`.
- **Rôles et répliques** : `FouleSim.ROLES` ne change pas (les 4 rôles adultes, toujours égaux à `Vendors.STROLLERS`). Un adulte parle selon son rôle actuel. Les enfants ont un rôle à part, `FouleSim.ROLE_ENFANT = "enfant"`, hors de `ROLES`. `dialogues.json` reçoit **8 répliques** `enfant` (le minimum que `DialoguesTest` exige des passants), neutres, sans lieu, sans mécanique de jeu, sans lore. `DialoguesTest.eightLinesPerPasserBy` est étendu à `ROLE_ENFANT`. `Vendors.NAMES` reçoit « Enfant ».
- **Peaux d'enfants** : 3 peaux nouvelles faites dans **Blockbench** comme les peaux de vendeurs (`art/cite-foule/<id>.bbmodel` et `.png`, export dans `textures/entity/foule/<id>.png`), palette des adultes, visages sans barbe.
- **`FouleSkins`** charge une peau par identifiant : `textures/entity/foule/<id>.png` d'abord, puis `textures/entity/vendeur/<id>.png` (les 4 peaux adultes actuelles). **Plus de repli silencieux** sur une peau vanilla : une peau introuvable s'écrit dans le journal en erreur, et un JUnit (`FoulePeauxTest`) vérifie que chaque identifiant de `PEAUX_ADULTES` et `PEAUX_ENFANTS` a son fichier sur le classpath.
- **Rendu** (`FouleRenderer.modeles`) : `model.young = passant.enfant()` avant chaque `renderToBuffer`. Ce seul champ rend leur taille aux adultes. Taille : adultes 0,95…1,05, enfants 0,95…1,05 du modèle `young`.
- **Imposteurs** : l'atlas **garde 16 × 32 par vignette** (pas de doublement : `HAUT` et `LARGE` en dérivent, doubler la vignette doublerait les imposteurs). La vignette d'un enfant est dessinée aux proportions `young` (tête 6 px, corps 6 px, jambes 6 px, 18 px de haut), posée en bas de sa case de 32 px : le quad garde la même taille, et l'enfant y occupe 18/32 de la hauteur, comme le modèle. Un passant ne change donc ni de taille ni de silhouette au seuil de 48 blocs. `HAUT` et `LARGE` deviennent des constantes de taille dans le monde, sans lien avec la résolution de l'atlas.
- **Clic** (`FouleInteraction`) : la boîte de clic suit la taille, 1,8 × taille pour un adulte, 1,8 × 18/32 × taille pour un enfant.
- **Preuve du ratio** : JUnit `FouleEnfantsTest`. Sur le graphe réel, avec la graine du client (`0x43495445`) et le nombre réel de passants : part d'enfants entre 27 et 33 %, chacune des 3 peaux d'enfant et des 4 peaux d'adulte présente au moins une fois, tirage déterministe (deux simulations, même liste).

### 2.3 Plus de sauts
Causes relevées dans le code :

| # | Où | Effet |
|---|---|---|
| A | `FouleSim.bifurquer` | Au croisement, `p.s` prend la case **entière** d'une voie voisine, la position fractionnaire est perdue. De plus, `liens()` ne garde qu'**un** lien par voie voisine, le premier trouvé (dx, dz de −1 à 1), donc souvent un coin et pas la case la plus proche : jusqu'à √2 en plan et ± 1 en hauteur. Déplacement de 0,5 à environ 2 blocs en un tick, glissé sur un tick (< `SAUT = 1,5`) ou téléportation (au-delà). Arrive aussi en bout de voie (chance 0,7). |
| B | `FouleClient.onTick`, branche `saut` | Le pas de côté (`coteX/Z`, jusqu'à 1,25 bloc) est remis à zéro d'un coup. |
| C | `FouleClient.cote` | Le pas de côté se rapproche de sa cible à 12 % par tick : jusqu'à 0,3 bloc par tick quand la cible change de côté. |
| D | `FouleClient.recevoir` | À chaque réception, toute la foule est reconstruite (retour dans la cité, renvoi). |
| E | `FouleClient`, écart devant le joueur | La cible de `decalX/Z` passe de 0 à `ECART = 0,5` dès que d < 1, et sa direction (dx/d) tourne d'un coup quand le passant croise le joueur ; lissage à 30 % par tick : jusqu'à 0,15 à 0,3 bloc en un tick, plus la marche. |
| F | `FouleRenderer` | Modèle (bébé) et imposteur (adulte) n'ont pas la même taille au seuil de 48 blocs. Corrigé par §2.2. |

L'interpolation (`x0 → x1` avec le tick partiel) et le pas de simulation sont corrects. Le niveau de détail ne déplace personne (il n'agit que sur la taille, F). La synchro réseau n'intervient qu'au renvoi (D).

**Correctifs** :
- **A, dans la logique pure** :
  - `liens()` garde, pour chaque case et chaque voie voisine, **la case de cette voie la plus proche** de la case de départ (distance 3D), et non plus la première trouvée ;
  - à une bifurcation, `FouleSim` garde un **raccord** `(rx, ry, rz)` = ancienne position affichée − nouvelle position sur la voie. La position publiée (`x()`, `y()`, `z()`) vaut position sur la voie + raccord. Le raccord se résorbe en ligne droite d'au plus `RACCORD_MAX = 0,03` bloc par tick ;
  - quand un pas est refusé à cause d'une zone, `avancer` remet `voie`, `s` **et le raccord** à leur valeur d'avant le pas ;
  - si le point affiché tombe dans une zone, le raccord est remis à zéro et le cas compte dans `refus()`, qui doit rester à 0 sur un graphe coupé (test existant).
- **B** : plus de remise à zéro du pas de côté. La branche `saut` ne sert plus qu'à la (re)construction et aux passants lointains (> 128 blocs, simulés par paquets de 20 ticks), hors de vue.
- **C** : le pas de côté se rapproche de sa cible d'au plus `COTE_MAX = 0,03` bloc par tick.
- **D** : `FouleClient.recevoir` compare le graphe et les zones reçus à ceux qu'il a (mêmes octets). Identiques : la simulation continue. On ne reconstruit que si les données changent.
- **E** : la cible de l'écart devient continue (`ECART × max(0, 1 − d)` le long de dx/d, nulle au contact comme à 1 bloc), et `decal` se rapproche de sa cible d'au plus `DECAL_MAX = 0,03` bloc par tick.
- **Budget de vitesse** (pire cas aligné, en plan) : marche 0,06 + raccord 0,03 + côté 0,03 = **0,12** en JUnit (sans joueur), **0,15** en jeu avec l'écart devant le joueur. En hauteur, une voie en pente ajoute au plus la pente × 0,06 (≤ 0,06) plus le raccord vertical, compris dans les 0,03.
- **Logique client testable** : le pas client (pas de côté, écart devant le joueur, détection de saut) sort de `FouleClient` dans une classe pure, `cite/foule/FouleLissage`, sans classe Minecraft ; le test des blocs (`libre`) y est un prédicat injecté, la position du joueur un paramètre.

**Preuves** :
- JUnit `FouleSautsTest` : graphe réel de la cité, tous les passants actifs, 6 000 ticks, `FouleSim` puis `FouleLissage` (prédicat `libre` qui refuse une case sur trois ; un « joueur » fictif qui traverse la foule sur une voie, pour exercer l'écart). Pour chaque passant et chaque tick : déplacement en plan ≤ **0,16** bloc et en hauteur ≤ **0,10** bloc. Le seuil couvre le budget (0,15) avec une petite marge d'arrondi, sans tricher : un saut de la v1 faisait de 0,5 à 2 blocs. Le test vérifie aussi qu'au moins 500 bifurcations ont eu lieu et que `refus() == 0`.
- En jeu : `ShaderBench` ajoute à `results.csv` deux colonnes mesurées côté client sur les passants à moins de 48 blocs pendant la mesure : `foule_pas_max` (plus grand déplacement en plan `x1 − x0` en un tick) et `foule_sauts` (nombre de pas > 0,25 bloc en 3D). Critère : `foule_pas_max ≤ 0,16` et `foule_sauts = 0` à toutes les poses de rue. Rafale de 8 captures, une tous les 5 ticks, au cadrage de la capture 2 (pose `94_foule_rafale`) si `RouteShot` sait la faire ; sinon `ShaderBench` avec `repeat` ; sinon le rapport le dit et s'appuie sur les colonnes.

### Fichiers
`cite/foule/FouleSim.java`, `cite/foule/FouleLissage.java` (nouveau), `client/cite/foule/FouleClient.java`, `FouleRenderer.java`, `FouleSkins.java`, `FouleInteraction.java`, `cite/shop/Vendors.java` (nom), `resources/.../cite_imperiale/dialogues.json`, `art/cite-foule/*.bbmodel|png`, `textures/entity/foule/*.png`, `client/dev/ShaderBench.java` (colonnes), tests `FouleDensiteTest`, `FouleEnfantsTest`, `FouleSautsTest`, `FoulePeauxTest`, `DialoguesTest`, doc `mod/docs/cite-imperiale-foule.md`.

### Capture
Cadrage de la capture 2 (rue au pied de la tour du mage, regard vers la halle et l'horloge, œil à hauteur de joueur), pose `94_foule_rue`. Avant : relue dans les captures du n° 2 si la même vue y est, sinon la capture de Duncan sert d'avant.

## 3. Stand de tir (capture 3)

### 3.1 Éclairage
- Constat (`cite/jeux/StandDeTir.java`) : plafond à sol + 9 (`ceiling = g + 9`), 8 lanternes à sol + 8 contre les murs (z 4 et 14), 3 dans la halle. Les plans de cibles sont aux x 14, 18, 19 et 22 (`RAILS = {7, 11, 12, 15}` depuis `ANCHOR_X = 7`), sur l'axe z 9.
- Contrainte : rien dans le volume de tir (x 8…23, z 4…14, sol + 1 … + 4, `SHOT_HEIGHT = 4`).
- **Calcul** (lumière de bloc : 15 à la source, −1 par bloc en distance de Manhattan, salle ouverte). Le plan de la v1 (lustres à sol + 8 sur l'axe) donne 8 à sol + 1 aux cibles et 1 dans les coins du couloir : il ne pouvait pas tenir ses seuils. Une source doit être à 4 blocs au plus d'une cible, donc **à sol + 5, juste au-dessus du volume de tir**.
- **Ce qu'on pose** : trois rangées de luminaires à **sol + 5**, aux x 10, 14, 18 et 22 :
  - sur l'axe (z 9) : `lustre_dore` du kit (lumière 15, modèle dans le haut de sa case, tout au-dessus de sol + 4) ;
  - le long des murs (z 5 et 13) : `lanterne` du kit (lumière 15, suspendue) ;
  - chacun accroché à une **poutre transversale** en colombage à sol + 6, comme la poutre de l'arche existante en x 8 (`Palettes.COLOMBAGE`, axe Z, de z 4 à z 14). Les poutres ajoutent un rythme de charpente au couloir et restent au-dessus du volume de tir ;
  - dans la halle : une `lanterne` de plus au-dessus du comptoir et une au-dessus du pas de tir, à sol + 5 au plus haut, hors du passage.
- Valeurs calculées (script de calcul dans la tâche, résultat dans la Javadoc) : cibles x 14 / 18 / 19 / 22 à sol + 1 : 11 / 11 / 10 / 11 ; à sol + 2 : 12 / 12 / 11 / 12 ; minimum sur tout le sable du couloir à sol + 1 : 7 ; maximum à sol + 1 : 11. **Pas de surexposition** : rien ne dépasse 12 dans le volume de tir.
- **Plafonniers et appliques de la v1 abandonnés** : aucun bloc plein lumineux du kit n'a l'aspect voulu (le seul est `neon_cyan`), et la lanterne de mer serait du vanilla détourné.
- **Preuves** :
  - GameTest `tirSalleEclairee` (lot `tir` de `JeuxTests`, `Site.flat` comme le casino) : après la construction et 40 ticks de moteur de lumière, `getBrightness(LightLayer.BLOCK)` ≥ **10** à sol + 1 et ≥ **11** à sol + 2 au centre de chaque plan de cibles, ≥ **7** sur le couloir à sol + 1 sur une grille de 2 blocs, ≥ **9** à sol + 1 devant le comptoir et sur le pas de tir, et rien dans le volume de tir (le test de contrat existant reste vert). Ces seuils sont ceux du calcul, pas des valeurs espérées ;
  - capture Solas au cadrage de la capture 3 (depuis le comptoir, regard vers la toile, pose `93_interieur_stand_tir`), de jour, cibles debout si une partie peut être lancée ; sinon le rapport le dit.

### 3.2 Durée de la partie = durée du morceau, sans boucle
- **Lecture du fichier** : le serveur n'a pas le `.ogg` (pack de musiques `side = "client"`, jamais dans le jar). La durée est lue dans le fichier **à sa publication**, puis livrée au jeu par une donnée du mod :
  - `env.gradle` : un petit lecteur Ogg/Vorbis (fréquence dans l'en-tête d'identification, granule de la dernière page) donne le nombre d'échantillons ;
  - `publishMusique` écrit l'entrée de la piste dans `mod/src/main/resources/data/interregne/musiques/durees.json` : `{ "minijeu/stand_de_tir": { "echantillons": 2761248, "frequence": 44100 } }` ;
  - une tâche `musiqueDurees` remplit ce fichier pour **toutes** les pistes du pack présentes dans le cache de `syncEnv` (lecture d'en-tête seulement, rapide). On la lance une fois dans ce chantier ;
  - `checkEnv` : **PROBLÈME** si une piste du pool `minijeu` n'a pas d'entrée, ou si une entrée existante ne correspond pas au fichier synchronisé ; **AVERTISSEMENT** si une piste d'un autre pool n'a pas d'entrée (la commande à lancer est donnée). Après `musiqueDurees`, aucune ligne ne doit rester.
- **Côté jeu** : `music/MusiqueDurees` lit `durees.json` **sur le classpath, de façon paresseuse**, comme `Geant` lit `geants.json` (`Geant.PIECES`). Pas de `SimpleJsonResourceReloadListener` : ainsi la donnée existe côté serveur, côté client relié à un serveur dédié, et dans JUnit. `ticks(piste)` = arrondi de (échantillons / fréquence × 20) : 1 252 pour le stand. `ArcheryGame` remplace `DURATION` par `duree()` = `MusiqueDurees.ticks("minijeu/stand_de_tir") − WARMUP` = **1 192 ticks (59,6 s)**. Entrée absente : 1 200 et une ligne au journal. `ArcheryScreen` et les deux usages de `JeuxTests` lisent `duree()`.
- **Lecture proposée (question 2)** : la musique part au paiement, avec le « Prêt ? » (`ArcheryGame.start`, inchangé) ; le morceau couvre préparation + tir. L'autre lecture (musique à la fin de la préparation, tir de 62,6 s) tient en une ligne déplacée et un `duree()` changé.
- **Sans boucle** : dans `ClientMusic.startTrack`, la piste d'un mini-jeu est jouée sans boucle (`new ZoneMusicInstance(id, owner == CITY)`). Une fois finie pendant que `owner == MINIGAME`, `onTick` ne la relance pas (drapeau `miniJeuJoue`, remis à zéro à chaque `MiniJeuMusicPayload(true, …)`). En fin de partie, comportement actuel : fondu court.
- **Limite connue, écrite dans la doc et le rapport** : la partie se compte en ticks serveur, le morceau en temps réel. Avec un serveur en retard (TPS < 20), la partie dure plus que le morceau (à 18 TPS : environ 7 s de silence en fin de partie, puisque la piste ne boucle plus). On ne cale pas la partie sur l'horloge murale dans ce chantier (hors liste) ; c'est noté dans `mod/docs/cite-imperiale-stand-de-tir.md` et dans le rapport.
- **Preuves** :
  - JUnit `ArcheryDureeTest` : `WARMUP + duree() == MusiqueDurees.ticks("minijeu/stand_de_tir")`, données lues sur le classpath. Si le `.ogg` synchronisé est présent (`run/client/interregne/musiques/…`, ou le cache `run/.env-cache/musiques/`), le test relit l'en-tête et vérifie `durees.json` à un tick près ; sinon cette partie est sautée par `Assumptions` et c'est `checkEnv` qui garantit la cohérence ;
  - GameTest `tirMusique` étendu : la partie se termine au tick `startTick + MusiqueDurees.ticks(...)`, et `MiniJeuMusique.playing` devient faux à ce tick ;
  - en jeu, si une partie complète peut être jouée dans le client caché : journal `ClientMusic` avec 1 démarrage, 0 relance, une fin à ± 1 s de la fin de partie. Sinon le rapport le dit.

### Fichiers
`cite/jeux/StandDeTir.java`, `cite/jeux/ArcheryGame.java`, `client/cite/ArcheryScreen.java`, `client/music/ClientMusic.java`, `music/MusiqueDurees.java` (nouveau), `data/interregne/musiques/durees.json` (nouveau), `mod/env.gradle`, `dev/gametest/JeuxTests.java`, test `ArcheryDureeTest`, docs `mod/docs/cite-imperiale-stand-de-tir.md` et `mod/docs/musiques.md`, et une ligne dans la section « Quand on ajoute une ressource » du `CLAUDE.md` (la durée est écrite d'elle-même par `publishMusique`).

## 4. Écriteau de la Forge (capture 4)

- Constat : `cite/sud/Forge.java:182` pose `Geant.put(c, "ecriteau_forge", X1 + 1, yg + 1, ZF + 1, SOUTH)`. Pièce 4 × 3 × 1, accroche `[0, 0, 0]`, poteaux aux x 15 et 18, en z 21. Le mur avant de la forge est en z 20, plein en x 16-17 (pilier droit, la baie s'arrête à x 15) ; x 18 est hors du bâtiment. Le texte est peint d'un seul côté.
- **Pourquoi pas « 180° sur place »** : face au nord, la face peinte serait collée à la façade, sans un bloc de jeu. Illisible de partout. Le test `CiteEnseignesTest` ne l'aurait pas vu : il saute la règle « dos au mur » pour un écriteau sur poteaux (`post = true`) et ne regarde rien devant.
- **Ce qu'on fait** (version proposée, question 1) : l'écriteau garde sa face peinte **tournée vers l'allée d'arrivée de la flèche rouge** et la face reste dégagée. Deux candidats sont mesurés par la tâche, dans cet ordre :
  1. **tourné de 90° vers l'est**, face à l'allée nord-sud qui longe le bâtiment côté est (x ≥ 18, la bande d'herbe et de pierre de la capture 4), sur des cases libres de la parcelle, à l'écart du lampadaire en z 22 ;
  2. **tourné de 180° et avancé** vers la rue, de sorte qu'il reste au moins 2 blocs libres entre sa face et la façade.
  La tâche retient le premier candidat qui passe les règles ci-dessous, le pose, et décrit l'autre dans la question. Elle ne choisit pas une troisième voie sans Duncan.
- **Règles ajoutées à `CiteEnseignesTest`** pour les écriteaux sur poteaux (`post = true`) : les 2 cases devant chaque case de la face peinte sont libres (air, ou sol bas franchissable), et la face ne regarde pas un mur du bâtiment à moins de 3 blocs. Le champ `retourne` de la v1 est remplacé par une face attendue explicite dans `Sign` (la face posée), pour que le test vérifie l'orientation réelle. Les autres règles restent : rien de caché, cases dans la parcelle, rayons de la rue vers l'emblème du forgeron dégagés.
- **Poses** (`CitePoses`) : `93_enseigne_forge` refaite **devant la nouvelle face**, à 10 blocs dans l'axe de la face, œil à 4, sur l'allée ; le rayon œil → centre du panneau est vérifié libre (le cadrage symétrique de la v1 passait par le coin du bâtiment). Une capture de contrôle au cadrage exact de la capture 4 montre le nouvel état depuis le point de vue de Duncan.
- Fichiers : `cite/sud/Forge.java`, `src/test/.../CiteEnseignesTest.java`, `src/test/.../CitePoses.java`.

## 5. Enseigne « Bijouterie » (capture 5)

### Mesure de la surface autour de la bague (exigée par les notes de lancement)
Repère de `cite/sud/Bijouterie.java` : façade à z = 12, `DOOR_X = 7`, rez-de-chaussée `yg…yg+5`, bande dorée de l'étage 1 à `yg+6`, de l'étage 2 à `yg+10`. Plan des enseignes : z = 13.

| Rangée | Ce qu'il y a en z = 13 | Libre |
|---|---|---|
| yg+7, yg+8 | Fenêtres de l'étage 1 en x 3-4 et 10-11 (dans le mur). Volets bleus en x 2, **5**, **9** et 12. **Bague** (`Devanture` « joaillier ») en (7, yg+7), son modèle montant dans yg+8 | x 6 et 8 seulement, voisines de la bague (interdites) |
| **yg+9** | Rien, sauf une applique de fenêtre possible en x 4 et x 11 (tirage interne de `Brush.window`) | **x 5…9** dans tous les cas |
| yg+10 | Rebords des fenêtres de l'étage 2 en x 3-4 et 10-11 | x 5…9 |

Le cadre rouge de Duncan va de x 5 à x 9 et de yg+7 à yg+9. La seule place qui tient **sans toucher à la structure** est la rangée **yg+9, x 5…9**, juste au-dessus de la bague.

### Ce qu'on fait
- Nouvelle pièce géante **`enseigne_bijouterie`, 5 × 1 × 1**, accroche `[2, 0, 0]`, posée en (7, yg+9, 13) face au SUD : exactement le cadre rouge, centrée sur la bague. La version 7 × 1 de la v1 est abandonnée : elle sortait du cadre et demandait d'ôter une applique, ce que `Brush.window` ne sait pas faire sans changer une signature utilisée dans toute la cité.
- **Le texte tient en 5 blocs** avec une police **proportionnelle** à l'échelle 2 (même dessin étroit 7 px de haut que les enseignes du n° 2, mais chaque lettre à sa largeur : i 1, j 2, B 4, les autres 3, plus 1 d'espace) : « Bijouterie » = 26 + 9 = 35 unités × 2 = **70 px ≤ 80 px** (5 blocs à 16 px), capitales de **14 px**, le minimum du n° 2. La v1 comptait 10 px par lettre (police à chasse fixe), d'où son 100 px. Le script de la pièce calcule et affiche cette largeur, et échoue au-delà de 80 px.
- Style des autres enseignes (`build6.js`) : bandeau bois sombre et laiton, texte peint dans la texture, couleurs du joaillier (bleu `0x2C6AD8`, `CiteKitColors`, et or). Le cadre peut dépasser de 2 à 3 px en haut et en bas sans entrer dans une case occupée.
- Fait dans **Blockbench** (script `build7.js`, sur le modèle de `build6.js`). On écrit `geants.json` (entrée et nom), `lang` fr/en, les modèles des tuiles et `geants_cellules.json` (par `saveGeant`). La pièce rejoint l'onglet créatif « Cité impériale » ; on vérifie qu'elle y est et qu'elle ne déborde pas.
- `CiteEnseignesTest` : `Sign("enseigne_bijouterie", "bijouterie", "Bijouterie", 9, 9, false)`. `CitePoses` : cadrage de la capture 5 (de face, environ 12 blocs, œil à hauteur de joueur), pose `93_enseigne_bijouterie`.
- **Question 3** : un cadre **autour** de la bague demanderait de l'avancer d'un bloc (z 14). Pas sans l'accord de Duncan.

### Fichiers
`art/cite-kit/blockbench-scripts/build7.js` (nouveau), `art/cite-kit/bbmodel/enseigne_bijouterie.bbmodel` (nouveau), textures et modèles `enseigne_bijouterie*`, `data/interregne/cite_kit/geants.json`, `geants_cellules.json`, `lang/fr_fr.json` et `en_us.json`, `cite/sud/Bijouterie.java`, `CiteEnseignesTest.java`, `CitePoses.java`.

## 6. Plus de runes en vente
- Étape 0 : `git merge origin/main`. **Conflits attendus** (vérifiés par `git merge-tree`) :
  - `cite_shops/mage.json` : résolu en prenant la version de la branche, puis **régénéré** (ci-dessous) ;
  - `launcher/pack/pack.toml` : prendre `main`, puis `launcher/scripts/refresh-index.ps1`.
- `main` ajoute 10 lignes à `mod/env/mods.txt` (Spell Engine et dépendances) : `./gradlew syncEnv` obligatoire (lourd) avant build et GameTests.
- **Générateur** : dans `mod/tools/gen_boutiques.py`, on retire la catégorie « Runes » de `mage()` (6 pierres, 3 bourses, autel) et `runes:crafting_altar` de `bazar()`. Rien d'autre. Puis on régénère `mage.json` et `marchand_bazar.json` **depuis le script** (`python -I -X utf8 mod/tools/gen_boutiques.py`) au lieu de fusionner le JSON à la main. Au diff, les deux JSON ne doivent différer de la version de la branche que par les offres de runes retirées ; si le script réécrit d'autres catalogues différemment, c'est que la branche a des retouches faites à la main dans les JSON : on les reporte dans le script, et on le dit dans le rapport.
- Vérifications : `SudShopsTest.noShopSellsRunes` (venu de `main`) vert sur tout le dossier ; un `grep` de `dialogues.json` et des textes de boutique : aucune rune à acheter ; GameTest `SpellCostTests` (de `main`) vert dans la branche ; `grep -n "runes:" mod/tools/gen_boutiques.py` vide.
- **Capture** : la fiche demande une capture en jeu avec Solas pour chaque point. La fenêtre de boutique est une interface : on tente de la prendre dans le lancement Solas du contrôle (UiShot ou boutique ouverte par `PlayDriver`). Si ce n'est pas faisable, on prend la UiShot sans shader et **le rapport le présente comme un écart à la fiche**, pas comme conforme.

## 7. Ordre des tâches et partage des fichiers

```
T0 merge main + syncEnv + build/tests
 ├─> T1 runes (gen_boutiques.py, mage.json, marchand_bazar.json)
 ├─> T2 livre (Blockbench) ─────────────> T5 Bijouterie (Blockbench) ──> T6 peaux d'enfants (Blockbench)
 ├─> T3 foule : logique pure ──> T4 foule : client, rendu, ShaderBench   (T6 attend aussi T3)
 ├─> T7 Forge + poses du chantier ──────> T5 (CiteEnseignesTest, CitePoses)
 └─> T8 stand : lumière ──> T9 stand : durée et musique (JeuxTests, doc du stand)
Contrôle : captures Solas (un seul client, toutes les poses), ShaderBench foule, suite complète, checkEnv
Fin : Cite_test_80 régénéré et republié UNE fois, puis rapport
```

- **Un seul Blockbench** : T2, T5 et T6 se suivent.
- **Fichiers partagés** : `CiteEnseignesTest` et `CitePoses` : T7 puis T5. T7 ajoute aussi à `CitePoses` les poses des autres points (`93_enseigne_enchanteur_place`, `94_foule_rue`, `94_foule_rafale`, et `93_interieur_stand_tir` si elle manque) : un seul auteur pour ce fichier avant T5. `JeuxTests` et la doc du stand : T8 puis T9. `dialogues.json`, `Vendors.java` et `DialoguesTest` : T3 seul.
- **Preuve ciblée par tâche** (profil) : `compileJava`, `test --tests '<zone>*'`, un passage de GameTests si la tâche en touche, aucun client. Tous les clients sont regroupés en **un seul lancement** de captures au contrôle.
- `Cite_test_80` : `bash tools/cite_test_world.sh Cite_test_80`, `./gradlew publishSave -Psave="Cite_test_80"`, commit de `mod/env/saves.json`. **Une seule fois**, après le dernier commit qui change la cité, `level.dat` vérifié (créatif, commandes autorisées).

## 8. Comment chaque critère de « fini » est prouvé

| Critère de la fiche | Preuve |
|---|---|
| Capture Solas par point, au cadrage de Duncan, relue | Un lancement `RouteShot` + `ShaderBench final=solas` : `93_enseigne_enchanteur`, `93_enseigne_enchanteur_place`, `94_foule_rue`, `94_foule_rafale`, `93_interieur_stand_tir`, `93_enseigne_forge` et contrôle au cadrage de la capture 4, `93_enseigne_bijouterie`, plus les boutiques mage et Bazar (Solas si possible, sinon écart déclaré, §6). Chacune relue et commentée, avant/après côte à côte |
| Foule : densité avant/après | `FouleDensiteTest` (1,5 ± 1) ; `ShaderBench` `passants_foule`/`foule_modele` : avant relu dans `cite-retouches-2-controle-final`, après au contrôle |
| Foule : ratio adultes/enfants par un test | `FouleEnfantsTest` (27 à 33 %, toutes les peaux, déterministe) ; `FoulePeauxTest` (fichiers présents) |
| Foule : plus de saut | `FouleSautsTest` (≤ 0,16 en plan, ≤ 0,10 en hauteur, ≥ 500 bifurcations, `refus = 0`) ; colonnes `foule_pas_max` (≤ 0,16) / `foule_sauts` (= 0) ; rafale `94_foule_rafale` si faisable |
| Stand : partie = morceau, par un test | `ArcheryDureeTest` + `tirMusique` étendu ; `checkEnv` (cohérence fichier ↔ `durees.json`) ; journal `ClientMusic` d'une partie complète si faisable |
| Stand : éclairage | GameTest `tirSalleEclairee` (seuils calculés, §3.1) + capture Solas |
| `check_blueprints.py` sur chaque blueprint touché | Aucun blueprint touché. Le script tourne au contrôle et le rapport le dit |
| Build, JUnit, GameTests verts, `checkEnv` sans PROBLÈME | Contrôle : `build`, `test` avec `-Dinterregne.enseignes.strict=true`, `tools/gametest_repete.sh 3`, `checkEnv` |
| `Cite_test_80` une seule fois, à la fin | §7 |
| Rapport avec captures avant/après | Avant : captures de Duncan et du n° 2 au même cadrage ; après : contrôle |

## 9. Risques et ordre de renoncement

- **Blockbench indisponible** : T2, T5 et T6 bloqués. On le dit aussitôt (`questions`), sans repli en script seul.
- **Lisibilité du livre sous Solas** : de grandes lettres calligraphiques peuvent baver avec le flou du shader. On épaissit les pleins plutôt que d'agrandir.
- **`model.young` et les calques** : en `young`, `PlayerModel` réduit aussi chapeau, veste et manches. À vérifier de près en capture.
- **Raccord et zones** : couvert par la remise à zéro et `refus`, testé à 0.
- **Changement de tirage de la foule** : toute la foule est redistribuée. Sans effet : aucune compatibilité de sauvegarde à garder.
- **Durée du stand** : 59,6 s au lieu de 60 s. Rien en production. Le décalage ticks / temps réel en cas de TPS bas est une limite déclarée (§3.2).
- **Poutres du stand** : elles changent un peu la silhouette du plafond ; la capture tranche. Si elles gênent, des chaînes depuis le plafond portent les mêmes luminaires à la même hauteur (même calcul).
- **Conflit `pack.toml`** : recalculer l'index (`refresh-index.ps1`), jamais d'empreinte recopiée à la main.
- **Un seul client** : toutes les captures et la partie jouée passent par un lancement unique, sous le verrou.
- **Échéance de 4 h** : si le temps manque, on renonce dans cet ordre, et le rapport le dit : (1) la rafale `94_foule_rafale` (les colonnes `ShaderBench` et `FouleSautsTest` prouvent déjà) ; (2) la partie complète jouée pour le journal `ClientMusic` (GameTest + JUnit restent) ; (3) la capture Solas de la boutique (écart déclaré). Jamais : les tests de la fiche, `checkEnv`, la republication de `Cite_test_80`.

## 10. Bilan de la critique de la v1

| Remarque | Verdict | Suite |
|---|---|---|
| Éclairage : les seuils ≥ 11 / ≥ 10 sont inatteignables avec des lustres à sol + 8 (deux remarques) | **Retenue.** Recalculé : 8 aux cibles, 1 dans les coins | §3.1 : sources à sol + 5 sur 3 rangées, seuils tirés du calcul (≥ 10 / ≥ 11 / ≥ 7 / ≥ 9) |
| Plafonniers : aucun bloc du kit ne convient, la lanterne de mer est du vanilla | **Retenue** | Plafonniers et appliques abandonnés |
| Forge : 180° sur place colle la face au mur ; pose de capture masquée par le coin (deux remarques) | **Retenue** | §4 : décision réservée (question 1), version proposée face dégagée, nouvelles règles du test, pose dans l'axe de la face |
| Runes : `gen_boutiques.py` vend toujours les runes (deux remarques) | **Retenue**, vérifiée sur la branche et sur `origin/main` | §6 : script corrigé, JSON régénérés |
| Foule : `liens()` ne garde qu'un lien par voie ; raccord non restauré au refus | **Retenue** | §2.3 A |
| Foule : budget de vitesse au-dessus de 0,15 ; écart devant le joueur non traité (deux remarques) | **Retenue** | §2.3 : plafonds 0,03, cible d'écart continue, budget 0,12 / 0,15, seuils 0,16 en plan et 0,10 en hauteur justifiés par le budget |
| `checkEnv` échouerait sur toutes les pistes sans durée | **Retenue** | `musiqueDurees` sur toutes les pistes ; PROBLÈME seulement pour `minijeu` ou une entrée fausse |
| `MusiqueDurees` vide côté client dédié et en JUnit (deux remarques) | **Retenue** | Lecture paresseuse sur le classpath, comme `Geant` |
| Musique sans boucle et TPS bas : silence en fin de partie | **Retenue** comme limite | Notée dans la doc et le rapport ; correction hors liste |
| Imposteurs : doubler la vignette double la taille ; chemin `vendeur/` et repli vanilla silencieux (deux remarques) | **Retenue** | Atlas gardé à 16 × 32, taille dans le monde séparée, chemin `foule/` puis `vendeur/`, plus de repli silencieux, `FoulePeauxTest` |
| `DialoguesTest` : 8 répliques par rôle, `STROLLERS = ROLES` ; tirage de peau en classe client ; boîte de clic ; `FACTEUR` final (deux remarques) | **Retenue** | Rôle `enfant` hors de `ROLES`, 8 répliques, test étendu ; tirage dans `FouleSim.Passant` ; boîte de clic à la taille ; propriété `foule_facteur` abandonnée, `FACTEUR` reste final |
| Bijouterie : le 7 × 1 sort du cadre et `Brush.window` n'a pas de paramètre d'applique | **Retenue** | 7 × 1 abandonné |
| Bijouterie : le 5 × 1 ne tient pas (100 px > 80 px) | **Écartée** : le calcul suppose une chasse fixe de 10 px par lettre. Avec une police proportionnelle au même dessin, « Bijouterie » fait 70 px à capitales de 14 px | §5 : 5 × 1 dans le cadre, largeur calculée et vérifiée par le script |
| Livre : « Enchantements » à cheval coupé par la reliure et les marches | **Retenue** | §1 : une ligne par page, zone interdite lue dans le `.bbmodel` |
| Runes : pas de capture Solas, écart à la fiche ; plan chargé pour 4 h | **Retenue** | §6 : tentative Solas, sinon écart déclaré ; §0.9 et §9 : plan allégé, ordre de renoncement |

## Questions pour Duncan (le chantier ne les attend pas)

1. Forge : retourner l'écriteau de 180° sur place colle sa face peinte contre la façade (illisible). Laquelle préfères-tu : le tourner de 90° pour qu'il regarde l'allée nord-sud à l'est du bâtiment, ou le retourner et l'avancer vers la rue ? La version construite est indiquée dans le rapport.
2. Stand de tir : le morceau (62,6 s) doit-il couvrir les 3 s de « Prêt ? » et le tir (construit : tir de 59,6 s), ou démarrer à la fin de la préparation, avec un tir de 62,6 s ?
3. Bijouterie : un bandeau « Bijouterie » 5 × 1 juste au-dessus de la bague, dans ton cadre rouge, te convient-il, ou veux-tu un cadre autour de la bague (il faut alors l'avancer d'un bloc) ?
4. Foule : 4 peaux d'adultes (teintes et tailles variées) et 3 peaux d'enfants nouvelles te suffisent-elles, ou veux-tu d'autres peaux d'adultes ?
5. Foule : les enfants disent 8 répliques neutres au clic droit (sans lieu ni mécanique de jeu). Préfères-tu qu'ils ne disent rien ?
6. Stand de tir : sur un serveur en retard, la partie dure plus longtemps que le morceau et finit en silence. Faut-il, plus tard, caler la partie sur le temps réel ?
