# Refonte de la Station, zone 1 : le Hall et le Vestiaire — plan de travail

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** le Hall des Bassins et le Vestiaire refaits comme dans le dossier : 9 nouveaux blocs dans le mod `donjon`, le baigneur noyé à la place des zombies et des squelettes, le nouveau décor, les scènes sans texte de la zone (départ, trois volants, cape, levier du Sas) et la rediffusion à qui bloque. Le tout installé dans le monde « Donjon de la Station » de Luca, avec son accord, et jouable depuis l'entrée.

**Architecture:** les `.bbmodel` du dossier (`atelier/docs/donjon_station/refonte/modeles/`) deviennent des blocs du mod par la chaîne existante (`atelier/scripts/bbmodel_vers_bloc.py`, `bbmodel_vers_java.py`). Le générateur Python de la Station (`station_acte1.py` pour le décor, `donjon_station.py` pour les fonctions et les scènes) pose les nouveaux blocs et les nouvelles scènes. Le reste du donjon (zones 2 à 6) n'est pas touché.

**Tech Stack:** NeoForge 21.1.216 (figé), Java 21, Gradle (`atelier/donjon/arene`, en Git Bash), Python du venv `D:/PROJET/Minecraft/Minecraft_build/.venv/Scripts/python.exe` (`unittest`), Blockbench.

**Spec:** `atelier/docs/donjon_station/refonte_decor_conception.md` et le dossier `atelier/docs/donjon_station/refonte/` (validé par Luca le 10/12 : les 15 blocs, le crabe de rouille, le chrono sans mots, les messages du Léviathan retirés).

**Où :** worktree `D:\PROJET\Minecraft\Worktrees Minecraft\wt-station-decor`, branche `feature/station-decor`. Commandes Python depuis la racine du worktree ; Gradle depuis `atelier/donjon/arene`.

## Global Constraints

- Le chemin et les énigmes ne changent pas. Le volume des salles non plus : aucun bloc à collision sur un passage, une échelle, un ancrage ou un trou de nage. `verif_station.py` doit rester vert.
- Aucun texte qui explique : ni `title`, ni `subtitle`, ni `actionbar`, ni `tellraw`, ni panneau dans ce que la zone 1 affiche. Pas de point cardinal.
- Toutes les caméras de la Station passent à `suspendu_cine.AFFICHAGE` (l'`item_display` invisible).
- La scène de l'étape en cours se rejoue à qui n'a pas avancé depuis 3 minutes, comme dans `souffles_logique.py` (`souffles_rejoue`).
- Version du mod : **4.29.0** (la 4.28.0 a été prise par le donjon 1, PR #147 ; la Station part de sa branche). Elle contient le bloc `cloche_racine` du donjon 1 (4.27.0, conversation `local_a1f236e3-332b-4b2c-98c1-2fbe2ac8622e`, worktree `wt-donjon-retours`). Au 10/12 au soir, sa branche `feature/donjon1-retours` n'a encore aucun commit au-delà de `main` : son travail n'est pas commité. Le jar ne se construit pas avant d'avoir fusionné son travail (tâche 6).
- Le monde de Luca n'est jamais recréé ni renommé. Avant d'y toucher : jeu fermé (aucun `java`/`javaw` du client, date de `level.dat` stable), sauvegarde dans `mod/run/client/sauvegardes/`, capture des retouches. Un seul client de test.
- Pas de commit, de push ni de PR sans que Luca le demande. Les étapes « Commit » se font seulement s'il a dit oui. Sinon on les saute et on garde le travail non commité dans le worktree.
- Les `.bbmodel` copiés dans `atelier/modeles/station/` deviennent la source (retouches Blockbench). On ne relance plus `refonte/blocs.py` dessus.

## Review Focus

1. **Un nouveau bloc qui bouche un passage** : un transat, un plongeoir ou une grille posé sur une case de marche ou d'échelle. Test : `verif_station.py` vert, plus `test_decor_hall_hors_passages` (tâche 3).
2. **Une retouche de Luca écrasée ou qui écrase le nouveau décor** : les retouches sont reposées en dernier. Celles qui tombent dans une case dont le bloc de base change sont listées pour Luca avant l'installation. Test : `test_retouches_en_conflit_listees` (tâche 3).
3. **Un jar sans le bloc du donjon 1** : `cloche_racine` devient de l'air dans son monde. Contrôle : la tâche 6 vérifie le contenu du jar avant de l'installer.
4. **Une scène qui ne part pas** parce qu'une autre joue : les trois volants peuvent se faire très vite à la suite. Test : `test_scenes_volants_en_file` (tâche 4). La scène suivante attend la fin de la précédente, ou se joue en rediffusion.
5. **Le baigneur qui brûle au soleil ou se change en noyé** : le Hall est souterrain, mais l'entité ne doit hériter d'aucun de ces comportements de zombie. Test : `BaigneurNoyeTest` (tâche 2).

---

### Task 1 : les 9 blocs de la zone dans le mod

**Files:**
- Copy: `atelier/docs/donjon_station/refonte/modeles/{plongeoir_planche,plongeoir_pied,ligne_eau,echelle_bassin,bouee,transat_tete,transat_pied,chrono_mural,grille_bonde,cabine_libre,cabine_occupe,lampe_cage_allumee,lampe_cage_eteinte}.bbmodel` → `atelier/modeles/station/`
- Modify: `atelier/scripts/station_decor_modeles.sh` (une ligne par modèle, `--textures`, `--objet` pour ceux qui débordent)
- Modify: `atelier/donjon/arene/src/main/java/fr/atelier/grappin/StationBlocs.java`
- Create (par l'export puis à la main) : `assets/donjon/blockstates/<id>.json`, `models/block/station/*.json`, `models/item/<id>.json`, `textures/block/station/*.png`, `data/donjon/loot_table/blocks/<id>.json`, entrées de `lang/fr_fr.json` et `en_us.json`, tag `data/minecraft/tags/block/climbable.json` (ajout de `donjon:echelle_bassin`)
- Modify: `atelier/donjon/arene/gradle.properties` (`mod_version=4.28.0`, seulement à la tâche 6, après la fusion du donjon 1)
- Test: `atelier/donjon/arene/src/test/java/fr/atelier/grappin/ModelesStationTest.java`

**Interfaces:**
- Produces, pour le générateur : les identifiants de bloc et leurs états, que la tâche 3 pose :
  - `donjon:plongeoir_planche` et `donjon:plongeoir_pied` (deux blocs : `facing`, `waterlogged`) ;
  - `donjon:ligne_eau` (`facing`, `waterlogged`) ;
  - `donjon:echelle_bassin` (`facing`, `waterlogged`, grimpable) ;
  - `donjon:bouee` (murale ; `facing`, `waterlogged`) ;
  - `donjon:transat_tete` et `donjon:transat_pied` (deux blocs : `facing`, `waterlogged`) ;
  - `donjon:chrono_mural` (mural) ;
  - `donjon:grille_bonde` (`facing`, `waterlogged`, sans collision, hauteur 1 px) ;
  - `donjon:cabine` (murale ; `facing`, `occupee` : booléen) ;
  - `donjon:lampe_cage` (plafond ; `facing`, `allumee` : booléen, lumière 12 si allumée).
- Les formes (`DecorStation`, boîtes en pixels, face au nord) se lisent dans les cubes des `.bbmodel`.

- [ ] **Step 1 :** dans `ModelesStationTest.BLOCS`, ajouter les 9 identifiants avec leur propriété booléenne (`cabine` → `occupee`, `lampe_cage` → `allumee`, les autres → `""`). Les deux blocs de plongeoir et de transat comptent séparément, ce qui fait 11 entrées. Ajouter `echelleBassinEstGrimpable()` : le tag `climbable` contient `donjon:echelle_bassin`.
- [ ] **Step 2 :** `./gradlew test --console=plain -q` depuis `atelier/donjon/arene`. Attendu : ÉCHEC, fichiers absents.
- [ ] **Step 3 :** copier les `.bbmodel`, ajouter les lignes d'export à `station_decor_modeles.sh`, lancer `bash atelier/scripts/station_decor_modeles.sh "D:/PROJET/Minecraft/Minecraft_build/.venv/Scripts/python.exe"`.
- [ ] **Step 4 :** inscrire les blocs dans `StationBlocs`. Les décors simples sont des `DecorStation` ; `cabine` et `lampe_cage` sont des sous-classes de `DecorStation` qui ajoutent leur booléen ; `echelle_bassin` est une `DecorStation` du tag `climbable`. Écrire les blockstates (variantes par `facing` et par booléen), les modèles d'objet, les butins et les traductions (noms du dossier).
- [ ] **Step 5 :** `./gradlew test` puis `./gradlew build --console=plain -q`. Attendu : vert.
- [ ] **Step 6 :** commit (si Luca l'a demandé) : « Station refonte : les 9 blocs du Hall et du Vestiaire ».

### Task 2 : le baigneur noyé

**Files:**
- Copy: `atelier/docs/donjon_station/refonte/modeles/monstres/baigneur_noye.bbmodel` → `atelier/modeles/station/baigneur_noye.bbmodel` (ajouter dans Blockbench, ou par script, les animations `marche` et `frappe` : bras tendus vers l'avant comme un zombie, balancement des jambes)
- Create (générés par `atelier/scripts/bbmodel_vers_java.py --nom BaigneurNoye`) : `BaigneurNoyeGeometrie.java`, `BaigneurNoyeSquelette.java`, `BaigneurNoyeAnimations.java`
- Create: `BaigneurNoye.java`, `BaigneurNoyeModele.java`, `BaigneurNoyeRendu.java`
- Modify: `Grappin.java` (entité `baigneur_noye`, œuf, attributs), `GrappinClient.java` (rendu), `lang/*.json`, `textures/entity/baigneur_noye.png`
- Test: `atelier/donjon/arene/src/test/java/fr/atelier/grappin/BaigneurNoyeTest.java`

**Interfaces:**
- Produces: l'entité `donjon:baigneur_noye`, invoquée par la tâche 3 avec les étiquettes du datapack (`Tags:["station_emb"]`) à la place des zombies et des squelettes de `EMBUSCADE`.

- [ ] **Step 1 :** `BaigneurNoyeTest` (JUnit, sans monde). Les règles se mettent dans `BaigneurNoyeLogique`, sur le modèle de `ScaphandrierLogique` :
  - `ne_brule_pas_au_soleil` : `BaigneurNoyeLogique.brule(true)` est faux ;
  - `ne_se_change_pas_dans_l_eau` : `BaigneurNoyeLogique.seConvertit()` est faux ;
  - `agrippe_ralentit` : un coup porté donne `RALENTI_TICKS == 20` et `RALENTI_NIVEAU == 1` ;
  - `vie_et_degats` : `VIE == 24`, `DEGATS == 4`.
- [ ] **Step 2 :** `./gradlew test`. Attendu : ÉCHEC.
- [ ] **Step 3 :** `BaigneurNoye extends Zombie`. On surcharge `isSunSensitive` (faux) et `convertsInWater` (faux). Les attributs viennent de `BaigneurNoyeLogique`. `doHurtTarget` ajoute la lenteur. Pas de bébé, pas d'objet en main. Rendu : le modèle généré, animé par la marche et la frappe. Ajouter les sons de noyé.
- [ ] **Step 4 :** `./gradlew test build`. Attendu : vert.
- [ ] **Step 5 :** commit (si demandé) : « Station refonte : le baigneur noyé ».

### Task 3 : le décor du Hall et du Vestiaire

**Files:**
- Modify: `atelier/scripts/station_acte1.py`. Zones concernées : `amenager_vestiaire` (cabines, lignes 113-130) ; « l'esprit piscine » (lignes 441-540) : la chaise, les parasols et transats (458), les gradins (471), les plongeoirs (489), les bouées (509) ; les échelles du bassin de 50 m ; `EMBUSCADE` (6 zombies et 2 squelettes → 8 baigneurs noyés).
- Modify: `atelier/scripts/donjon_station.py` : la fonction de l'embuscade invoque `donjon:baigneur_noye`.
- Create: `atelier/scripts/station_retouches_conflits.py` : `conflits(base_avant: dict, base_apres: dict, retouches: dict) -> list[tuple[pos, avant, apres, retouche]]`, les retouches dont la case de base a changé.
- Test: `atelier/tests/test_station.py`

**Interfaces:**
- Consumes: les identifiants de la tâche 1, `donjon:baigneur_noye` de la tâche 2.
- Produces: `station_acte1.construire()` garde sa signature ; `infos` gagne `"horloges"`, `"lampes_hall"` (pour les scènes de la tâche 4).

Le décor, d'après le dossier :
- les plongeoirs : une planche et un pied au bord de chaque plateforme P1 à P3, tournés vers le grand bain, et à la place des trois planches du bord du grand bain ;
- 6 lignes de nage en vrac au fond du bassin de 50 m, des segments posés en biais : jamais sur l'allée qui mène au volant jaune ;
- des échelles de bassin à la place des échelles vanilla du bassin de 50 m (même case, même sens) ;
- 2 horloges au mur des gradins ;
- les transats à la place des transats en dalles (les parasols restent) ;
- des bouées à la place des bouées en laine ;
- des grilles d'évacuation tous les 10 blocs le long des plages ;
- au Vestiaire, des portes `cabine` à la place des portes de bouleau, sauf à la cabine orange de la cape ;
- des lampes de service sous les gradins et dans les couloirs ;
- l'usure : 5 % des carreaux des plages en `calcite` ou `polished_diorite`, choisis par un hachage fixe, jamais d'eau ni de bloc qui tombe.

- [ ] **Step 1 :** tests dans `test_station.py`.
  - `test_decor_hall_hors_passages` : aucune case des nouveaux blocs à collision (tous sauf `grille_bonde`, `ligne_eau`, `bouee`, `chrono_mural` et `lampe_cage`) n'est une case de marche ou d'échelle trouvée par `verif_station` (fonction de parcours à pied).
  - `test_plus_de_zombie_ni_squelette` : `minecraft:zombie` et `minecraft:skeleton` n'apparaissent plus dans les fonctions générées.
  - `test_huit_baigneurs` : 8 invocations de `donjon:baigneur_noye` dans la fonction de l'embuscade.
  - `test_cabine_de_la_cape_garde_sa_porte` : la case devant `CASIER` n'est pas une `donjon:cabine`.
  - `test_retouches_en_conflit_listees` : avec une base et une retouche fabriquées, `conflits()` rend exactement la case changée.
- [ ] **Step 2 :** lancer `-m unittest atelier.tests.test_station`. Attendu : ÉCHEC sur les nouveaux tests.
- [ ] **Step 3 :** écrire le décor dans `station_acte1.py`, l'embuscade et `station_retouches_conflits.py`.
- [ ] **Step 4 :** `-m unittest atelier.tests.test_station` vert, puis `python atelier/scripts/verif_station.py`, qui doit dire que tous les contrôles passent.
- [ ] **Step 5 :** avec `vues.py` du dossier, refaire la vue de dessus du Hall (coupe 86) et la comparer à `refonte/vues/actuel_hall_y86.png` : le nouveau décor se voit, le plan des passages est le même.
- [ ] **Step 6 :** commit (si demandé) : « Station refonte : le décor du Hall et du Vestiaire ».

### Task 4 : les scènes sans texte de la zone et la rediffusion

**Files:**
- Modify: `atelier/scripts/donjon_station.py` :
  - nouvelles scènes `depart`, `volant_1`, `volant_2`, `volant_3`, `cape` et `levier_sas`, à côté de `scene_sas` et `scene_eau` ;
  - `station_cine.fonctions(..., camera=sc.AFFICHAGE)` ;
  - textes retirés, lignes 188-189 (« cabines orange »), 229 (« … » du Sas), 253-255 (objectifs du Hall, de la cape et du levier) ;
  - les objectifs des zones 2 à 6 restent jusqu'à leur zone.
- Modify: `atelier/scripts/station_logique.py` : passer aussi `camera=sc.AFFICHAGE`.
- Create: `atelier/scripts/station_scenes.py` (sur le modèle de `souffles_scenes.py` : `SCENES`, `LANCEES`, `ENCHAINEES`, `lancer(nom)`).
- Test: `atelier/tests/test_station.py`

**Interfaces:**
- Consumes: `infos` de la tâche 3 (positions des volants `a1.LEVIERS`, des voyants `a1.TEMOINS_SAS`, `a1.CASIER`, `a1.LEVIER_SAS`, `a1.X_PORTE_VESTIAIRE`).
- Produces: `station_scenes.SCENES: dict[str, tuple[cible, depart, centre, rayon]]`. Les déclencheurs de `LANCEES` :
  - entrée dans le Hall au bas de l'escalier, une fois → `depart` ;
  - arrivée du trait de la valve k → `volant_k` ;
  - troisième voyant → `cape`, enchaînée après `volant_k` ;
  - cape prise → `levier_sas`.
  
  La rediffusion : `#etape station` retient la dernière scène de la zone. Celui qui n'a pas avancé depuis 3600 ticks la revoit (`station_rejoue`).

- [ ] **Step 1 :** tests dans `test_station.py`.
  - `test_zone1_sans_texte` : aucune fonction de la zone 1 (`station_valve_*`, `station_vestiaire_*`, `station_cape*`, `station_levier_sas`, `station_cine_*` de ces scènes) ne contient `title`, `actionbar`, `tellraw` ni `subtitle`.
  - `test_camera_invisible` : aucune fonction `station_cine_*` n'invoque `armor_stand`.
  - `test_scenes_volants_en_file` : si une scène joue (`#t cine` non nul), un volant tourné met sa scène en attente (`#attente`). Elle part à la fin de la scène en cours.
  - `test_rediffusion_3_min` : `station_rejoue` ne part qu'après 3600 ticks sans changement de `#etape`.
  - `test_depart_une_seule_fois` : la scène de départ pose un drapeau qui l'empêche de repartir.
- [ ] **Step 2 :** lancer les tests. Attendu : ÉCHEC.
- [ ] **Step 3 :** écrire `station_scenes.py`. Les départs de caméra se cherchent bloc par bloc, comme dans `souffles_scenes.py` : aucun mur traversé, la cible toujours en vue. Puis brancher les déclencheurs dans `donjon_station.py`, retirer les textes et passer la caméra en `AFFICHAGE`.
- [ ] **Step 4 :** tests verts, `verif_station.py` et `verif_station_suite.py` verts.
- [ ] **Step 5 :** mettre à jour l'inventaire du dossier : `refonte/scenes.py` relu sur le nouveau générateur. Les textes de la zone 1 n'y figurent plus ; ceux des zones 2 à 6 restent.
- [ ] **Step 6 :** commit (si demandé) : « Station refonte : scènes sans texte du Hall et du Vestiaire ».

### Task 5 : contrôle sur une copie du monde de Luca

**Files:**
- Modify: `atelier/scripts/donjon_station.py`, nouvelle option `--saves <dossier>`, qui vise un autre dossier de mondes que `mod/run/client/saves` (même rôle que dans `donjon_souffles.py`). Sans l'option, rien ne change.

- [ ] **Step 1 :** copier le monde de Luca (jeu fermé, ou une copie de `mod/run/client/sauvegardes/`) dans un dossier d'essai, par exemple `atelier/donjon/arene/run/saves/station-essai`.
- [ ] **Step 2 :** `capture_retouches_station.py` sur la copie, puis `station_retouches_conflits.py`. La liste des conflits est gardée pour Luca.
- [ ] **Step 3 :** `donjon_station.py --saves <copie> --monde <nom>`, puis ouvrir la copie sur un serveur d'essai, comme dans la note de mémoire « serveur d'essai sans Gradle ». La pose doit se terminer sans fonction en échec, et aucune case ne doit s'écarter du plan.
- [ ] **Step 4 :** sur le serveur d'essai, invoquer l'embuscade (`function atelier:station_embuscade`), vérifier 8 baigneurs, puis la remise à zéro.

### Task 6 : l'installation chez Luca (avec son accord, jeu fermé)

- [ ] **Step 1 :** envoyer un message à la conversation du donjon 1 (`local_a1f236e3-332b-4b2c-98c1-2fbe2ac8622e`) pour avoir le commit qui porte `cloche_racine` (4.27.0). Le fusionner dans `feature/station-decor` (fusion locale, jamais de force-push), passer `mod_version=4.28.0`.
- [ ] **Step 2 :** `./gradlew build`, copier le jar dans `atelier/exports/donjon-4.28.0.jar`. Vérifier qu'il contient `assets/donjon/blockstates/cloche_racine.json` et les 9 nouveaux blocs (`unzip -l`).
- [ ] **Step 3 :** demander à Luca : « Fermer le jeu et installer ? » Après son oui :
  1. vérifier que le jeu est fermé ;
  2. sauvegarder le monde dans `mod/run/client/sauvegardes/Donjon de la Station - avant zone 1 - <date>` ;
  3. capturer ses retouches ;
  4. lui montrer les retouches en conflit, s'il y en a, et attendre son choix ;
  5. lancer `donjon_station.py` sur son monde ;
  6. mettre à jour la ligne de `mod/env/mods.txt` (4.26 ou 4.27 → 4.28.0) ;
  7. lancer `./gradlew syncEnv` puis `checkEnv` (aucun `PROBLÈME`) ;
  8. comparer le jar du client à celui du dépôt.
- [ ] **Step 4 :** prévenir la conversation du donjon 1 que le client est en 4.28.0.
- [ ] **Step 5 :** Luca joue la zone 1 depuis l'entrée. Ce qu'il dit devient la liste des retouches, avant la zone 2.
