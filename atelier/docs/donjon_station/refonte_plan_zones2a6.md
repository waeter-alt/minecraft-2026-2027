# Refonte de la Station, zones 2 à 6 : de la Grande Cuve à l'Exutoire — plan de travail

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** appliquer à tout le reste du donjon ce que Luca a validé dans le Hall (11/12 : « le visuel des monstres dans la piscine sont bien, maintenant applique ça à tout le donjon ») : les 6 blocs restants du dossier, l'anguille des conduites et le crabe de rouille, le nouveau décor de chaque salle, des monstres en rapport avec le lieu, les scènes sans texte et la fin de tous les textes de guidage. Le tout installé dans le monde de Luca, jouable depuis l'entrée.

**Architecture:** même chaîne que la zone 1 (`refonte_plan_zone1.md`) : `.bbmodel` du dossier → `atelier/modeles/station/` → `bbmodel_vers_bloc.py` / `bbmodel_vers_java.py` → mod `donjon`. Le décor se pose dans le générateur, par une fonction `refonte_<zone>(blocs, sources)` appelée quand `refonte=True`, à côté de `refonte_piscine` (`station_acte1.py` pour la Cuve, `station_secteurs.py` pour A, B, C, Cheminée, Réservoir). Les scènes vont dans `station_scenes.py` (`SCENES`, `ORDRE`, `ETAPES`), sur le modèle déjà en place.

**Tech Stack:** NeoForge 21.1.216 (figé), Java 21, Gradle (`atelier/donjon/arene`, Git Bash, `JAVA_HOME=…/test-local/outils/jdk-21.0.13+9`), Python du venv `D:/PROJET/Minecraft/Minecraft_build/.venv/Scripts/python.exe` (`unittest`), Blockbench.

**Spec:** `refonte_decor_conception.md` et le dossier `refonte/` validé le 10/12 : `refonte/build_dossier.py` (`DECOR`, zone par zone), `refonte/blocs.py` (`CATALOGUE`), `refonte/monstres.py` (`MONSTRES`, `MINECRAFT`), `refonte/scenes.py` (`SCENES`, inventaire des textes).

**Où :** worktree `Worktrees Minecraft\wt-station-decor`, branche `feature/station-decor`, PR #151 (brouillon). Commit et push à la fin de chaque tâche (Luca a demandé la PR le 11/12).

## Global Constraints

- Chemin, énigmes et volume des salles inchangés ; aucun bloc à collision sur un passage, une échelle, un ancrage, un trou de nage. `verif_station.py` et `verif_station_suite.py` restent conformes.
- Plus aucun texte qui guide, nulle part dans la Station : ni `title`, `subtitle`, `actionbar`, `tellraw` qui explique, ni panneau (HAUT, MÉDIAN, BAS, bouches A B C, Sas, Poste…), ni barre « pompes n/3 », ni objectif. Restent : la barre du chrono des valves du secteur C **sans mots**, la barre de vie du Léviathan, le message de remise à zéro et le lien d'entrée de la pose.
- Plus aucun zombie, squelette ni blaze dans la Station.
- Les scènes : un travelling droit qui ne tourne pas, caméra `item_display`, une lueur sur ce qu'il faut voir, rien qui change le monde (le déclencheur agit, la scène montre), file d'attente si une autre joue, rediffusion à 3 minutes (étendre `ETAPES` à chaque étape qui envoie quelque part).
- Version du mod : la suivante libre après 4.29.0, **à confirmer avec la conversation du donjon 1** (`local_a1f236e3-332b-4b2c-98c1-2fbe2ac8622e`, à qui la 4.30.0 a été annoncée le 11/12) avant de construire le jar ; le jar contient tout son travail.
- Monde de Luca : jamais recréé ni renommé ; jeu fermé, sauvegarde dans `mod/run/client/sauvegardes/`, capture des retouches, conflits listés. **Après la régénération, remettre `#station atelier` à 0 dans `data/scoreboard.dat`**, sinon la pose ne rejoue pas (piège du 11/12). Toujours passer `--saves` du checkout principal à `donjon_station.py`.

## Review Focus

1. **Une passerelle en caillebotis qui ne porte pas** : le joueur tombe à travers ou se cogne. Test : `caillebotisPorteLeJoueur` (tâche 1 : collision à 16 de haut) et `verif_station` vert sur la halle haute (tâche 6).
2. **Un monstre d'eau qui sort de l'eau ou s'échoue** : l'anguille. Test GameTest `anguilleResteDansLEau` (tâche 2).
3. **Le crabe qui pousse dans un trou où l'on ne peut pas remonter** : le recul doit rester celui d'un coup fort, pas une éjection. Test : `CrabeRouilleTest` borne le recul (tâche 3) ; essai en jeu par Luca.
4. **Une scène de pompe qui montre la Cuve avant que l'eau ait baissé** : la scène se lance après la baisse, pas au moment du clic. Test : `test_scene_pompe_apres_baisse` (tâche 8).
5. **Un texte oublié** dans une fonction qu'aucune zone ne nomme. Test : `test_station_sans_texte_qui_guide` sur **toutes** les fonctions `station_*` (tâche 9).

---

### Task 1 : les 6 derniers blocs dans le mod

**Files:** copier `refonte/modeles/{conduite_*,filtre_sable,armoire_elec_*,caillebotis,hublot,rotor_turbine_*}.bbmodel` → `atelier/modeles/station/` ; `atelier/scripts/piscine_blocs.py` (ou un `machines_blocs.py` jumeau) ; `StationBlocs.java` ; `ModelesStationTest.java`.

- [ ] Tests d'abord (`ModelesStationTest`) : chaque id a blockstate, modèle, objet, loot, noms fr/en ; `caillebotisPorteLeJoueur` (forme pleine en haut, y 13→16) ; `armoireLumineuseSeulementAllumee` ; `conduiteQuatreFormes` (propriété `forme` = droit, coude, jonction, bride).
- [ ] Les blocs : `conduite` (forme + facing, pleine), `filtre_sable` (plein, rendu vitré cutout), `armoire_elec` (allumee, partielle, lumière 7 allumée), `caillebotis` (dalle haute, rendu cutout), `hublot` (plein, cutout), `rotor_turbine` (marche, partiel, sans collision au centre).
- [ ] `./gradlew test build` vert ; commit, push.

### Task 2 : l'anguille des conduites

**Files:** `atelier/modeles/station/anguille.bbmodel` (du dossier, avec racine et animations nager, mordre, guetter) ; `Anguille*.java` générés + `Anguille.java`, `AnguilleLogique.java`, `AnguilleModele.java` ; `Grappin.java`, `GrappinClient.java`, `MonstresDonjonRendu` ; texture, œuf, noms ; `MonstresGameTests`.

- [ ] Tests : `AnguilleTest` (vie 14, dégâts 5, recul après morsure 40 ticks) ; GameTests `anguilleResteDansLEau` (posée dans l'eau, 100 ticks, toujours dans l'eau) et `anguilleMord`.
- [ ] Monstre d'eau (`Monster` + navigation et `MoveControl` de nage comme le gardien), sans laser : approche, morsure, repli 2 s, retour. Ne sort jamais de l'eau, ne laisse rien tomber d'autre que ce que dit sa table de butin.
- [ ] Build, GameTests (« All N required tests passed »), commit, push.

### Task 3 : le crabe de rouille

**Files:** idem pour `crabe_rouille` (animations marcher de côté, pincer, repos).

- [ ] Tests : `CrabeRouilleTest` (vie 30, dégâts 6, recul de la pince ≤ 1.2, dégâts reçus de face ×0.5, de dos ×1.5) ; GameTests `crabeResteLuiMeme`, `crabeDurDeFace`.
- [ ] Monstre terrestre, marche de côté vers sa cible, pince avec un recul net mais borné ; ne brûle pas, ne ramasse rien.
- [ ] Build, GameTests, commit, push.

### Task 4 : le Léviathan sans messages

- [ ] Test : plus aucune des deux phrases « La perle est exposée ! » et « Le Léviathan se déchaîne ! » dans les sources ni dans les fichiers de langue (JUnit qui lit les sources, comme `ModelesStationTest`). La barre de vie reste.
- [ ] Retirer les deux envois ; garder les sons et effets qui les accompagnent. Build, commit, push.

### Task 5 : la Grande Cuve, sa Coursive et le Drain

- [ ] Tests (`TestRefonteCuve`) : décor hors passages ; plus de panneau HAUT/MÉDIAN/BAS ; bandes de béton taché aux trois niveaux d'eau ; conduites jamais devant une bouche ; bouée + lampe à chaque balcon ; grilles autour de la vanne D ; 3 noyés à trident dans la Cuve pleine (posés par la fin de la mise en eau, retirés au reset).
- [ ] `refonte_cuve(blocs, sources)` d'après `DECOR["cuve"]`.
- [ ] Scènes `mise_en_eau` (l'actuelle « eau », retouchée : sans texte, la caméra suit l'eau jusqu'aux bouches) et `bouches` (enchaînée). Textes de la zone retirés.
- [ ] Unittest, `verif_station*`, génération d'essai ; commit, push.

### Task 6 : le secteur A, la Filtration

- [ ] Tests : les trois murets deviennent des rangées de `filtre_sable` à la même emprise (même slalom) ; conduites au plafond ; lampes éteintes sauf autour de la Pompe A ; les gardiens de la salle des lits remplacés en partie par 3 anguilles ; noyés gardés.
- [ ] `refonte_a`, monstres, textes et panneaux du secteur retirés. Vérifs, commit, push.

### Task 7 : le secteur B, la Chaufferie

- [ ] Tests : passerelles de la halle haute en `caillebotis`, trous aux mêmes places ; plus aucun blaze, 3 crabes de rouille à la place ; armoires éteintes près de la Pompe B qui s'allument quand elle repart (dans la fonction de la pompe) ; hublots dans la paroi des chaudières ; scène `plaques_b` sans texte.
- [ ] `refonte_b`, vérifs (`verif_station_suite` sur la halle haute), commit, push.

### Task 8 : le secteur C, les Turbines

- [ ] Tests : rotors de rechange arrêtés, conduites et hublots le long du puits, caillebotis et armoires dans la salle de la Pompe C ; grilles et trappes intactes ; barre du chrono sans mots ; scènes `valves_c` (arrivée + trappe 1) et `scaphandrier` sans texte ; `test_scene_pompe_apres_baisse` : `pompe_1`, `pompe_2`, `pompe_3` partent à la fin de la baisse de la Cuve (fonction de fin de baisse), quel que soit le secteur.
- [ ] `refonte_c`, scènes des pompes, vérifs, commit, push.

### Task 9 : la Cheminée, le Poste, le Réservoir, l'Exutoire

- [ ] Tests : une lampe par lacet de la rampe, un rotor en marche près de la turbine, armoires sous les cadrans du Poste et sol en caillebotis ; hublots, conduites brisées et lampes mortes au Réservoir ; scènes `poste`, `bonde`, `leviathan`, `sortie` ; `test_station_sans_texte_qui_guide` sur toutes les fonctions `station_*` ; plus de barre « pompes n/3 » ni d'objectif (la fonction `station_objectif` disparaît ou ne garde rien qui s'affiche).
- [ ] `refonte_cheminee`, `refonte_reservoir`, vérifs, commit, push.

### Task 10 : essai, jar, installation

- [ ] Génération complète dans le scratchpad, `verif_station*` conformes, conflits de retouches listés (0 attendu, sinon demander à Luca).
- [ ] Accord de version avec le donjon 1 ; montée de version ; build ; le jar contient les 15 blocs, les 4 monstres, `cloche_racine`.
- [ ] Jeu fermé : sauvegarde, capture des retouches, régénération (`--saves` du checkout principal), `#station` remis à 0, jar dans `atelier/exports/`, `mod/env/mods.txt`, `syncEnvAuto`, `checkEnv`.
- [ ] Commit, push ; prévenir le donjon 1 ; mémoire à jour.
