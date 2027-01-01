# Tour des Souffles, donjon 4.25.0 : plan de construction

> **Pour l'agent qui exécute :** sous-compétence superpowers:executing-plans, tâche par tâche, test d'abord. Les étapes se cochent.

**But :** le Séraphin de la Tour devient « l'école du plongeon » et le Roc gagne la trombe, dans un seul jar 4.25.0 posé avec le Parvis
éclairé (déjà fait, `ad19a4e`).

**Dossier de conception :** `atelier/docs/souffles_v425_conception.md`, validé par Luca le 9/12 (« Oui, construis »).

**Technologies :** Java 21, NeoForge 21.1.216 figée, MC 1.21.1, JUnit 5, GameTests NeoForge, Python 3 (`unittest`).

## Contraintes globales

- Ne jamais toucher `neo_version`. Gradle depuis `atelier/donjon/arene`, en Git Bash, avec le JDK 21 de `test-local/outils`.
- Le Séraphin d'ailleurs (sans `Perche`) ne change pas : chaque règle nouvelle est conditionnée à `perche != null`.
- Aucun nouveau réglage ne doit dépendre d'une valeur écrite à la main dans un `.toml` : une clé dont la valeur change de sens est
  renommée, pour que NeoForge écrive le nouveau défaut tout seul.
- Commiter `souffles_retouches.*` et les `souffles_*.nbt` dont le contenu change (corrigé le 30/12).

## Découverte qui change le « comment » (pas le « quoi »)

- La Tour pose `gamerule fallDamage false` : aucune chute n'y blesse.
- La trombe compte donc sa propre chute :
  - le joueur projeté est marqué ;
  - à son atterrissage, `LivingFallEvent` donne la distance (la paravoile la remet à zéro à chaque tick où elle plane) ;
  - le mod applique alors un dégât `donjon:trombe` de `(distance − chute sans risque) × multiplicateurs`, comme une vraie chute, puis
    annule l'événement.
- Le type `donjon:trombe` :
  - est hors de `minecraft:is_fall`, que la règle bloquerait ;
  - est dans `minecraft:bypasses_armor` (une chute ignore l'armure) et dans `no_knockback` ;
  - a `scaling: never`.
  - Protection le réduit, Plume ne le réduit pas.
- La marque saute dans tous ces cas :
  - un atterrissage, même sans dégât ;
  - l'eau ;
  - le sol plus de 10 ticks après le lancer ;
  - la mort, la réapparition, la déconnexion, un changement de monde ;
  - au bout de 200 ticks.
- Un joueur marqué n'est pas visé par le Roc. On ne compte pas sur le plafond, qui montera à sol + 34 à l'étape 3.

## Ce qui risque de mordre (couvert par une tâche)

1. Une marque oubliée rendrait mortelle une chute ordinaire de la Tour : nettoyage complet, et l'essai « sans marque, 0 dégât ».
2. Le joueur sorti du cercle figé ne doit pas partir : essai.
3. Le Séraphin hors de la Tour garde ses 30 % ailes fermées et ses deux rayons : essais.
4. `seraphinSonne = 70` est écrit dans le `.toml` de Luca : la clé est renommée `seraphinSonneDuree`, au défaut de 100.
5. Deux trombes ou deux rafales de suite : JUnit.

---

### Tâche 1 : le Séraphin, école du plongeon

**Fichiers :**
- `SeraphinLogique.java`
- `SeraphinLogiqueTest.java`
- `Seraphin.java` (`hurt`)
- `SeraphinAttaques.java` (choix rayon/volée, `tirer`)
- `Reglages.java` (`SONNE`)
- `SeraphinGameTests.java`

**Interfaces :**
- `SeraphinLogique.facteurDegats(boolean oeilOuvert, double facteurAilesFermees, boolean tour)` : `tour` → 1.
- `SeraphinLogique.nombreRayons(int phase, boolean tour)` : `tour` → 1, sinon 2 en phase 2.
- `SeraphinLogique.rayonPermis(int phase, boolean tour)` : `!tour || phase >= 2`.

- [ ] **JUnit d'abord.**
  - `facteurDegats(false, 0.3, true) == 1` et `facteurDegats(false, 0.3, false) == 0.3`.
  - `nombreRayons(2, true) == 1`, `nombreRayons(2, false) == 2`, `nombreRayons(1, false) == 1`.
  - `rayonPermis(1, true)` faux ; `rayonPermis(2, true)`, `rayonPermis(1, false)` vrais.
  - Lancer : rouge à la compilation.
- [ ] **Code de `SeraphinLogique`.** Lancer : vert.
- [ ] **GameTests mis à jour.**
  - `auSiegeToutCeQuiFaitDesDegatsLeBlesse` : à la Tour, la part ailes fermées vaut 1 ; un Séraphin sans perche garde
    `AILES_FERMEES`.
  - `dansLaTourSonRayonNeLeFaitPlusDescendre` : le boss d'abord à mi-vie (phase 2).
  - `lInvocationDeLaTourFixeSesPointsDeVie` : 120.
- [ ] **GameTest nouveau `dansLaTourEnPhase1IlNeTireJamaisSonRayon`.**
  - `sansDeplacements(tour, 12)`, 1500 ticks de `Combat.tick()` avec `annulerPlongeon()` : jamais `oeilOuvert()`, et des plumes.
  - Puis à mi-vie : un rayon dans les 1500 ticks.
- [ ] **Code.**
  - `Seraphin.hurt` passe `perche != null`.
  - Dans `Combat`, la Tour en phase 1 tire toujours une volée.
  - `tirer` utilise `nombreRayons(phase, perche != null)`.
  - `SONNE` devient la clé `seraphinSonneDuree`, défaut 100.
- [ ] **GameTests du Séraphin** (`runGameTestServer`) : verts, sauf échec connu à noter.
- [ ] **Commit.**

### Tâche 2 : la trombe du Roc

**Fichiers :**
- `RocLogique.java` et `RocLogiqueTest.java`
- `Reglages.java`
- `RocChasse.java`
- nouveau `RocTrombe.java`
- `data/donjon/damage_type/trombe.json`
- tags `bypasses_armor.json` et `no_knockback.json`
- `lang/fr_fr.json` et `lang/en_us.json`
- `RocGameTests.java`

**Interfaces :**
- `RocLogique.Attaque { PIQUE, RAFALE, PLUMES, TROMBE }`. `attaque(u, precedente)` utilise les poids 0,35 / 0,25 / 0,20 / 0,20. Après
  une rafale ou une trombe, celle-ci est exclue et les autres gardent leurs proportions.
- `RocTrombe.lancer(Player j, double elan)` : vitesse (0, élan, 0), marque.
- `RocTrombe.enLAir(Player j)` : marqué.
- `Reglages` :
  - `ROC_TROMBE_ANNONCE` (`rocTrombeAnnonce`, 30) ;
  - `ROC_TROMBE_FIGE` (`rocTrombeFige`, 20) ;
  - `ROC_TROMBE_ELAN` (`rocTrombeElan`, 2,4, max 3,9).

- [ ] **JUnit d'abord.**
  - Seuils après un piqué : 0,34 → PIQUE, 0,36 → RAFALE, 0,61 → PLUMES, 0,81 → TROMBE.
  - Jamais deux trombes de suite, jamais deux rafales de suite.
  - Après une rafale : 0,46 → PIQUE, 0,48 → PLUMES, 0,74 → TROMBE.
  - Lancer : rouge.
- [ ] **Code de `RocLogique`.** Vert.
- [ ] **GameTest `laTrombeLanceCeuxDuCercleEtLaChuteBlesse`** (lot à lui, `fallDamage` mis à faux puis rétabli).
  - Le visé sort du cercle après le gel : il ne monte pas.
  - Le voisin, resté dedans, monte de 20 blocs au moins et perd de 18 à 30 en retombant.
  - Un témoin lâché de 27 blocs, sans marque : il perd 0.
  - Lancer : rouge.
- [ ] **Code.**
  - Phase `TROMBE` dans `RocChasse` : cercle de vent tournant, rayon 3,5, qui suit puis se fige ; son de charge de Brise ; ailes
    levées ; projection à `annonce`.
  - `RocTrombe` : la chute et le nettoyage des marques.
  - `visable` exclut les joueurs marqués.
  - Sous-titre « Ouvre ta paravoile ! (Espace) », une fois par joueur et par Roc.
  - Le type de dégât, ses tags et les messages de mort.
- [ ] **GameTests du Roc et du Séraphin** : verts.
- [ ] **Commit.**

### Tâche 3 : le Séraphin à 120 PV (datapack)

- [ ] **Test Python d'abord :** `test_souffles_etage3.py` (vers la l. 472) attend `base:120d` et `Health:120f`. Rouge.
- [ ] **Code :** `VIE = 120` dans `souffles_logique_e3.py`, et le commentaire à jour. Vert.
- [ ] **Commit.**

### Tâche 4 : version, jar, documents

- [ ] `mod_version=4.25.0` ; build et JUnit ; jar copié dans `atelier/exports/donjon-4.25.0.jar`.
- [ ] `mod/env/mods.txt` de la branche passe à `donjon-4.25.0.jar`.
- [ ] Documents :
  - `souffles_roc_conception.md` : la section de l'enlèvement remplacée par la trombe, la ligne 2 du tableau des étapes à jour ;
  - le récit de la livraison dans `donjon_souffles_plan.md`.
- [ ] Suite Python complète en arrière-plan : seul l'échec connu `test_en_gardant_avancer_vers_le_tronc_aussi`.
- [ ] **Commit.**

### Tâche 5 : essai à froid sur une copie, puis installation sur le mot de Luca

- [ ] Pose à froid sur une copie de son monde, avec le serveur d'essai de l'arène :
  - `#pret souffles` à 1 ;
  - 0 différence avec `ident.py` ;
  - le Parvis éclairé, vu à la mesure de lumière.
- [ ] **Sur son « installe » seulement, jeu fermé :**
  - le jar dans `exports`, `mods`, `mods_hors_env` ;
  - `mods.txt` du dépôt principal ;
  - le datapack ;
  - `checkEnv`.
