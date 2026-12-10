# Monstres du Donjon Suspendu Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deux monstres du mod `donjon` (sentinelle de racines, archer d'écorce) qui se battent comme le zombie et le squelette mais ont l'apparence du Donjon Suspendu, et qui les remplacent dans le datapack du donjon 1.

**Architecture:** Deux classes Java qui héritent de `Zombie` et `Skeleton` (même IA), dessinées par un `HierarchicalModel` généré depuis un `.bbmodel` (script Python → `bbmodel_vers_java.py`, comme le Rôdeur et la cloche), avec une couche lumineuse pour les yeux d'ambre. Le datapack est retouché par `suspendu_retours.py` (remplacement des types dans les fonctions `suspendu_*`).

**Tech Stack:** NeoForge 21.1.216 (Minecraft 1.21.1, figé), Java 21, Python 3 (PIL) pour les modèles, unittest, GameTests NeoForge.

**Spec:** `docs/superpowers/specs/2026-12-10-monstres-donjon1-design.md`

## Global Constraints

- NeoForge 21.1.216, jamais d'autre version ; mod `atelier/donjon/arene`, `mod_version=4.28.0` ; `mod/env/mods.txt` → `both local:atelier/exports/donjon-4.28.0.jar`.
- Identifiants : `donjon:sentinelle_racines` (hérite de `Zombie`), `donjon:archer_ecorce` (hérite de `Skeleton`).
- Mêmes attributs et IA que le zombie / le squelette ; ni brûlure au soleil, ni conversion (noyé, vagabond), ni bébé, ni renforts.
- Butin = celui du zombie (chair putréfiée) et du squelette (os, flèches) ; l'arc tenu ne tombe jamais.
- Matières et palette du donjon : celles de `atelier/scripts/donjon_3d.py` (PIERRE, BOIS, MOUSSE, AMBRE). Yeux : partie `lueur_*`, dessinée en pleine lumière.
- `.bbmodel` dans `atelier/modeles/donjon/`, généré par script puis source (ne plus relancer le script après retouche Blockbench). Ne jamais lancer `donjon_3d.py` (il réécrit le levier et les portes).
- Monde de Luca : jamais régénéré ni renommé, jeu fermé avant de toucher jar ou monde, sauvegarde dans `mod/run/client/sauvegardes/` avant ; essai d'abord sur une copie (serveur d'essai `atelier/donjon/arene/run`).
- Aucun texte qui donne une solution, aucun point cardinal.
- Pas de commit/push/PR sans demande de Luca.

## Review Focus

- Un monstre invoqué par `/summon` passe par `finalizeSpawn` : la sentinelle ne doit jamais être un bébé ni monter un poulet (test GameTest `sentinellePasBebe`).
- Au soleil (salle 1 sous un toit, mais on peut les attirer dehors), aucun des deux ne brûle (GameTest `pasDeBrulure`).
- L'archer doit vraiment tirer : il garde un arc en main (invisible au rendu) sinon le squelette ne tire pas (GameTest `archerTientArc`).
- Le datapack compte les zombies de la salle 1 par type (`@e[type=minecraft:zombie,tag=suspendu_s1]`) : après retouche, le coffre de la clé bleue doit toujours apparaître quand les sentinelles sont mortes (test unittest `test_plus_aucun_zombie` + essai serveur).
- Relancer le script de retouches ne doit rien doubler ni casser (test `test_idempotent`).

---

### Task 1: Modèles Blockbench et aperçu

**Files:**
- Create: `atelier/scripts/monstres_donjon1_3d.py`
- Create (généré) : `atelier/modeles/donjon/sentinelle_racines.bbmodel`, `atelier/modeles/donjon/archer_ecorce.bbmodel`, `atelier/donjon/arene/src/main/resources/assets/donjon/textures/entity/{sentinelle_racines,archer_ecorce}.png`
- Test: `atelier/scripts/tests/test_monstres_donjon1.py`

**Interfaces:**
- Produces: os racine `racine`, et sous lui `corps`, `tete`, `bras_g`, `bras_d`, `jambe_g`, `jambe_d` (humanoïde, pieds en 0, ~30 px de haut pour la sentinelle, ~31 px pour l'archer) ; l'archer a en plus `arc` (enfant de `bras_g`). Yeux : cubes `lueur_oeil_g`, `lueur_oeil_d` dans `tete`. Animations : `marcher` (boucle, 1.0 s), `frapper` (0.5 s, sentinelle), `tirer` (1.0 s, archer : bras tendus, corde tirée).

- [ ] **Step 1: Test** `test_monstres_donjon1.py` : pour chaque modèle, charge le `.bbmodel` avec `bbmodel_vers_java.normaliser`, vérifie que les os ci-dessus existent avec ce parent, que `tete` a deux cubes dont le nom commence par `lueur_`, que les animations nommées existent (`marcher`+`frapper` / `marcher`+`tirer`), et que tous les cubes tiennent en x,z dans [-8, 8] et en y dans [0, 32].
- [ ] **Step 2:** `python -m unittest atelier/scripts/tests/test_monstres_donjon1.py` → échoue (fichiers absents).
- [ ] **Step 3:** Écrire `monstres_donjon1_3d.py` sur le modèle de `cloche_racine_3d.py` (importe `Modele`, `bbmodel`, palettes de `donjon_3d`, sans lancer son `main`). Sentinelle : torse de racines tressées autour d'un cœur `pierre_gravee`, épaules moussues, tête de souche, deux yeux d'ambre. Archer : silhouette fine en écorce (`racine`), capuche de racines, arc de racine courbe (3 à 5 cubes tournés), yeux d'ambre. Texture 128.
- [ ] **Step 4:** Lancer le script, puis le test → passe.
- [ ] **Step 5:** Aperçu avec `apercu_bbmodel.py` (repos, `marcher` 0.25 s, `frapper`/`tirer` 0.3 s), agrandi par recadrage comme pour la cloche ; **le montrer à Luca et attendre son accord avant la tâche 2** (retouches éventuelles ici).

### Task 2: Créatures Java, rendu, enregistrement

**Files:**
- Create: `SentinelleRacines.java`, `ArcherEcorce.java`, `SentinelleModele.java`, `ArcherModele.java`, `MonstreDonjonRendu.java` (rendu générique + couche des yeux), `MonstresGameTests.java` dans `atelier/donjon/arene/src/main/java/fr/atelier/grappin/`
- Create (généré par `bbmodel_vers_java.py --nom Sentinelle` / `--nom Archer`) : `Sentinelle{Geometrie,Animations,Squelette}.java`, `Archer{Geometrie,Animations,Squelette}.java`
- Create: `data/donjon/loot_table/entities/{sentinelle_racines,archer_ecorce}.json` (copies des tables vanilla zombie / squelette), entrées `lang` fr/en (« Sentinelle de racines » / « Root Sentinel », « Archer d'écorce » / « Bark Archer »), œufs d'apparition dans l'onglet du mod
- Modify: `Grappin.java` (types d'entité, attributs, œufs), `GrappinClient.java` (couches et rendus), `gradle.properties` (4.28.0)

**Interfaces:**
- Consumes: les os et animations de la tâche 1.
- Produces: `Grappin.SENTINELLE`, `Grappin.ARCHER` (`DeferredHolder<EntityType<?>, EntityType<…>>`, `MobCategory.MONSTER`, tailles 0.6 × 1.95 et 0.6 × 1.99) ; `SentinelleRacines.attributs()` = `Zombie.createAttributes()` avec `SPAWN_REINFORCEMENTS_CHANCE` 0 ; `ArcherEcorce.attributs()` = `AbstractSkeleton.createAttributes()`.

- [ ] **Step 1: GameTests** dans `MonstresGameTests` : `sentinellePasBebe` (20 invocations par `/summon`-équivalent `finalizeSpawn` → aucune `isBaby()`, aucune montée sur un véhicule) ; `pasDeBrulure` (les deux posés à ciel ouvert, jour, 100 ticks → `getRemainingFireTicks()==0`) ; `archerTientArc` (après `finalizeSpawn`, main principale = arc, `handDropChances` main = 0).
- [ ] **Step 2:** Lancer les GameTests du mod (`./gradlew runGameTestServer` depuis `atelier/donjon/arene`, JDK 21 de `test-local/outils`) → échec à la compilation (classes absentes).
- [ ] **Step 3:** `SentinelleRacines extends Zombie` : `isSunSensitive()` false, `convertsInWater()` false, `setBaby` sans effet (toujours adulte), pas de jockey, `randomizeReinforcementsChance` → 0. `ArcherEcorce extends Skeleton` : `isSunBurnTick()` false, pas de conversion en vagabond (`isShaking`/`setFreezeConverting` neutralisés), arc en main avec probabilité de chute 0. Modèles : `HierarchicalModel`, `animateWalk(MARCHER…)`, `frapper` sur `isAggressive()`/`attackAnim`, `tirer` quand l'archer bande son arc (`isUsingItem()`), tête qui suit le regard (±30°). `MonstreDonjonRendu<T extends Mob, M extends HierarchicalModel<T>>` : `MobRenderer` + couche qui redessine seulement les parties `LUEURS` en `LightTexture.FULL_BRIGHT` (même méthode que `ClocheRendu`). Pas d'objet tenu dessiné (l'arc est dans le modèle).
- [ ] **Step 4:** `./gradlew build` puis GameTests → tout passe (y compris les tests existants).
- [ ] **Step 5:** Copier `build/libs/donjon-4.28.0.jar` dans `atelier/exports/`, ligne `mods.txt` mise à jour.

### Task 3: Retouche du datapack du donjon 1

**Files:**
- Modify: `atelier/scripts/suspendu_retours.py` (nouvelle fonction `remplacer_monstres(dossier: Path) -> int`, appelée par `main`)
- Test: `atelier/tests/test_suspendu_retours.py`

**Interfaces:**
- Produces: `remplacer_monstres(dossier)` remplace, dans tous les `suspendu_*.mcfunction` du dossier, `minecraft:zombie` → `donjon:sentinelle_racines` et `minecraft:skeleton` → `donjon:archer_ecorce` ; renvoie le nombre de fichiers changés.

- [ ] **Step 1: Tests** sur un faux datapack (dossier temporaire avec un `suspendu_tick` contenant `@e[type=minecraft:zombie,tag=suspendu_s1]`, un `suspendu_ss2_ennemis_b` avec `summon minecraft:zombie` et `summon minecraft:skeleton`, et un `autre.mcfunction` avec `minecraft:zombie`) : `test_plus_aucun_zombie` (plus de `minecraft:zombie`/`minecraft:skeleton` dans les `suspendu_*`, `autre` inchangé) ; `test_idempotent` (deuxième passage → 0 fichier changé, contenu identique ; le bloc des cloches n'est pas doublé).
- [ ] **Step 2:** Lancer les tests → échec.
- [ ] **Step 3:** Implémenter.
- [ ] **Step 4:** Tests → passent.

### Task 4: Essai sur copie, installation, vu en jeu

- [ ] **Step 1:** Copie fraîche du monde de Luca dans `atelier/donjon/arene/run/world` (region, entities, poi, data, datapacks, playerdata, level.dat), `suspendu_retours.py` dessus, serveur d'essai (`runServer`), RCON : `forceload` salle 1, `function atelier:suspendu_s1_debut` → 3 `donjon:sentinelle_racines` présentes ; `kill` → `#s1 suspendu` passe à 2 et le coffre en `0 30 -32` existe ; `function atelier:suspendu_ss2_ennemis_b` → une sentinelle et un archer ; `stop`. Journal sans `ERROR` lié au donjon.
- [ ] **Step 2:** Vérifier que le jeu est fermé (aucun java hors démon Gradle, `session.lock` ancien) ; sauvegarde `sauvegardes/Donjon Suspendu - avant monstres - 2026-12-10`.
- [ ] **Step 3:** Installer : jar 4.28.0 dans `mod/run/client/mods` (4.27.0 rangé dans `sauvegardes/`), copie dans `atelier/exports/` du dépôt principal, ligne `mods.txt` du dépôt principal, `suspendu_retours.py` sur le monde de Luca. Vérifier `interregne:marche_imperial` toujours en `20 30 6`.
- [ ] **Step 4:** Lancer le client (comme d'habitude, `explorer.exe` sur `test-local\Lancer client test.bat`), écran titre sans erreur ; Luca regarde en jeu (combat salle 1, sous-sol 2). Fini quand il le valide.
