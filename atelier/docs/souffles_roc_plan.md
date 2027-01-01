# Le Roc des Souffles, étape 1 (le Roc et la chasse) — plan de construction

> **Pour l'agent qui exécute :** sous-compétence requise : superpowers:subagent-driven-development (conseillée) ou
> superpowers:executing-plans, tâche par tâche. Les étapes se cochent (`- [ ]`).

**But :** le Roc des Souffles vit dans la Couronne et y livre toute sa phase 1 (la chasse). Il meurt à 0 PV, ce qui ouvre le Grand Saut
et fait apparaître six coffres. L'étape est jouable depuis l'entrée de la Tour.

**Architecture :**
- **Le Roc :** une nouvelle entité du mod `donjon`, en plusieurs pièces de collision (`PartEntity`), comme le Léviathan.
- **Son comportement :** un seul goal à états, appuyé sur une classe de calcul pure testée sans Minecraft.
- **Son modèle :** un `.bbmodel` écrit par script, traduit en Java par `bbmodel_vers_java.py`, comme le Golem.
- **La Couronne :** le datapack de la Tour gère l'arrivée, le combat, la victoire et la remise à zéro. Le décor gagne quatre hunes.

**Technologies :** Java 21, NeoForge 21.1.216 figée, Minecraft 1.21.1, GameTests NeoForge, JUnit 5, Python 3 (générateur de la Tour et
tests `unittest`).

**Dossier de conception :** `atelier/docs/souffles_roc_conception.md` (validé par Luca le 5/12). Le plan s'appuie dessus : le lire avant
chaque tâche.

## Contraintes globales

- **NeoForge et outils de modèle**
  - Ne jamais toucher `neo_version` (`mod/gradle.properties`).
  - Pas de GeckoLib, pas de MCreator.
  - Source du modèle : `atelier/modeles/roc/roc.bbmodel`.
- **Le Séraphin n'est pas modifié**
  - Fichiers concernés : `Seraphin*.java`, `Plume.java`, ses clés de `Reglages`, `souffles_logique_e3.py`, l'Aire.
  - Appeler `SeraphinLogique.dansLArene` / `anglesEventail` sans les changer est permis.
- **Ce qui blesse le Roc**
  - Tout ce qui fait des dégâts le blesse à 100 %, sur chaque pièce.
  - Seuls `IN_WALL`, `DROWN`, `CRAMMING` et `FALL` ne le blessent pas.
- **Pas de soin, pas de reprise à zéro.** Aucun soin. Aucune règle de présence ne le tue, ne le réinvoque ou ne le remet à neuf. Seule
  `souffles_reset` le retire.
- **Qui il prend pour cible :** les joueurs vivants ni en créatif, ni en spectateur, ni marqués `cine`.
- **Chiffres de l'étape 1, en données** (pas en code) :
  - invocation avec **200 PV** ;
  - `Arene` = centre de la Couronne, rayon **22,4**, plafond **sol + 16**.
- **Dégâts de départ** (réglages, armure comprise) :
  - `rocPiqueDegats` 12 ;
  - `rocRafaleDegats` 4 ;
  - `rocPlumeDegats` 6.
- **Type de dégâts :** `donjon:roc`, `scaling: never`.
- **Version et dépendances**
  - Version du mod : **4.24.0**, jar `atelier/exports/donjon-4.24.0.jar`.
  - Ligne `both local:atelier/exports/donjon-4.24.0.jar` dans `mod/env/mods.txt` de la branche.
- **Générateur de la Tour**
  - Toujours avec `--saves <dossier>` : par défaut, il vise le jeu de Luca.
  - Commiter `souffles_retouches.json` et son export après chaque capture (corrigé le 30/12).
  - Aucun chemin absolu dans un fichier versionné.
- **Git**
  - Commits locaux, en français, message terminé par `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
  - Ne commiter que les fichiers touchés par la tâche.
  - Pas de push sans le mot de Luca, pas de PR.
- **Commandes**
  - Gradle, en Git Bash depuis `atelier/donjon/arene` : `./gradlew build --console=plain -q`, `./gradlew test`,
    `./gradlew runGameTestServer`.
  - Python, depuis `atelier/tests` : `../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest <module>`.
  - Pour les scripts, prendre ce même Python : depuis la racine du worktree, `../../minecraft-2026-2027/test-local/venv/Scripts/python.exe`.
    Le Python du système n'a pas Pillow.
- **Échec connu, à ne pas corriger ici :** `test_souffles.TestVols.test_en_gardant_avancer_vers_le_tronc_aussi` (bûches retirées par
  Luca).

## Points de vigilance

Les cinq cas que le dossier implique sans qu'une tâche les teste d'office. Chacun a son test dans la tâche indiquée.

1. **Deux joueurs.** Sa cible meurt ou part au milieu d'une attaque, ou d'un souffle : il prend l'autre joueur, sans plantage ni attaque
   dans le vide. Test : `ilChangeDeCibleQuandLaSienneDisparait`, tâche 4.
2. **Monde rechargé en plein combat.**
   - Il garde ses PV, son absence de gravité, son `Arene` et ses `Mats`.
   - Il repart en vol et la barre de boss revient.
   - Test : `relireSesDonneesGardeToutSonEtat`, tâche 3.
3. **Personne pendant un souffle.** S'il n'a plus de cible pendant un souffle, il ne reste pas posé indéfiniment en attente de coups :
   il finit le souffle, puis se repose sur un mât sans minuterie, et reprend la chasse dès qu'une cible revient, sans soin. Test :
   `sansCibleIlAttendPerchéSansSeSoigner`, tâche 4.
4. **Hors de sa laisse ou coincé.**
   - Repoussé hors de sa laisse (explosion), il y revient.
   - Coincé dans un mât, il n'y perd rien.
   - Tests : `RocLogiqueTest.laLaisseRameneDansLaCouronne` (tâche 1) et `leDecorNeLUsePas` (tâche 3).
5. **Remise à zéro pendant le combat.**
   - `souffles_reset` le retire avec ses plumes.
   - Aucune barre de boss ne reste à l'écran.
   - Tests : `test_la_remise_a_zero_retire_le_roc_et_ses_coffres` (tâche 6), `retirerLeRocVideSaBarre` (tâche 3).

---

### Task 1 : `RocLogique`, les calculs du combat sans Minecraft

**Fichiers :**
- Créer : `atelier/donjon/arene/src/main/java/fr/atelier/grappin/RocLogique.java`
- Test : `atelier/donjon/arene/src/test/java/fr/atelier/grappin/RocLogiqueTest.java`

**Interfaces produites** (toutes `public static`, aucune dépendance à Minecraft) :
- `enum Attaque { PIQUE, RAFALE, PLUMES }`.
- `Attaque attaque(double u, Attaque precedente)`
  - `u` est dans [0, 1[ ; poids 0,45 / 0,30 / 0,25.
  - Jamais deux `RAFALE` de suite : on retire alors la rafale et on rééchelonne `u` sur le reste.
- `boolean souffle(int attaquesDepuisSouffle, double u)` : vrai à 5 attaques et plus, ou à 4 si `u < 0.5`.
- `int matLePlusLoin(double[][] mats, double x, double z)` : `mats[i] = {x, y, z}` de l'ancrage ; on mesure en distance horizontale.
- `double[] perchoir(double[] mat, double depuisX, double depuisZ)`
  - Rend `{x, y, z}` du corps.
  - Placé à 1,5 bloc de l'axe du mât, du côté opposé à `(depuisX, depuisZ)`.
  - Pieds à `mat[1] - 2` : le dessus de la hune.
- `double[] arrivee(double[] mat, double depuisX, double depuisZ)`
  - Rend `{x, y, z}` des pieds du joueur que le grappin dépose.
  - On recule de 1,2 bloc (`distanceArrivee`) depuis le centre de l'ancrage vers `(depuisX, depuisZ)`, puis on tombe sur la hune
    (`y = mat[1] - 2`).
- `double distanceBoite(double[] p, double[] centre, double largeur, double hauteur)` : distance d'un point à une boîte posée sur
  `centre` (pieds au centre).
- `double[][] piecesDecalees(float lacetDegres, boolean replie)`
  - Rend `{dx, dy, dz, taille}` pour, dans l'ordre :
    `TETE, AILE_G_INT, AILE_G_EXT, AILE_D_INT, AILE_D_EXT, QUEUE` (constantes `int` du même nom, 0 à 5).
  - Ailes dépliées : bouts à ±8,5 blocs. Repliées : contre le corps (±2,2).
  - Les décalages sont tournés selon le lacet comme le fait Minecraft (`dx = -sin(lacet)…`).
- `double rayonOmbre(int tick, int annonce)` : de 1 à 3 blocs, linéaire sur l'annonce.

- [ ] **Étape 1 : écrire les tests qui échouent.** Dans `RocLogiqueTest` :

  | Test | Ce qu'il vérifie |
  | --- | --- |
  | `jamaisDeuxRafalesDeSuite` | Pour `u` de 0 à 0,999 par pas de 0,001, `attaque(u, RAFALE) != RAFALE`. |
  | `lesPoidsDesAttaques` | `attaque(0.44, PIQUE) == PIQUE` ; `attaque(0.46, PIQUE) == RAFALE` ; `attaque(0.76, PIQUE) == PLUMES`. |
  | `unSouffleToutesLesQuatreOuCinqAttaques` | `!souffle(3, 0)` ; `souffle(4, 0.2)` ; `!souffle(4, 0.8)` ; `souffle(5, 0.99)`. |
  | `leMatLePlusLoinDeLaCible` | Mâts aux quatre coins (±11, ±11), cible en (8, 9) : l'index du mât (-11, -11). |
  | `depuisLaHuneSonCorpsEstAPortee` | Huit directions d'arrivée, tous les 45°. Pour chacune, `distanceBoite(arrivee(...), perchoir(...), 4, 3) <= 3.0`. |
  | `onArriveSurLaHune` | L'arrivée tient dans le carré de ±2,5 autour de l'axe, et `y == mat[1] - 2`. |
  | `laLaisseRameneDansLaCouronne` | `SeraphinLogique.dansLArene(30, 140, 0, 0, 0, 22.4, 116)` rend un point à ≤ 22,4 du centre et y = 116. Repli 4 des points de vigilance. |
  | `piecesSymetriquesEtTournees` | Lacet 0, ailes dépliées : `AILE_G_EXT.dx == -AILE_D_EXT.dx` et `|dx| == 8.5`. Lacet 90 : les `dx` deviennent des `dz`. Ailes repliées : `|dx| <= 2.2`. |
  | `lOmbreGrandit` | `rayonOmbre(0, 30) == 1` ; `rayonOmbre(30, 30) == 3`. |

- [ ] **Étape 2 : vérifier qu'ils échouent.** `./gradlew test --tests fr.atelier.grappin.RocLogiqueTest` doit échouer, car `RocLogique`
  n'existe pas encore.
- [ ] **Étape 3 : écrire `RocLogique`** avec les signatures ci-dessus.
- [ ] **Étape 4 : vérifier.** Même commande : PASS. Puis `./gradlew test` : tout est vert.
- [ ] **Étape 5 : commit.** Message : « Roc des Souffles : les calculs du combat (attaques, souffle, perchoir, pièces) ».

### Task 2 : le modèle et la texture du Roc (allure A)

**Fichiers :**
- Créer : `atelier/scripts/roc_vers_bbmodel.py`. Il écrit :
  - `atelier/modeles/roc/roc.bbmodel`, texture incluse ;
  - `atelier/donjon/arene/src/main/resources/assets/donjon/textures/entity/roc.png`.
- Créés par `bbmodel_vers_java.py` : `RocGeometrie.java`, `RocAnimations.java`, `RocSquelette.java` (ce dernier ne sert pas, on le
  garde tel que généré).
- Test : `atelier/tests/test_roc_modele.py`.

**Interfaces produites :**
- **Os.** `corps`, `cou`, `tete`, `bec`, `crete`, `lueur_oeil_g`, `lueur_oeil_d`, `aile_g_bras`, `aile_g_avant`, `aile_g_main`,
  les mêmes en `_d`, `queue`, `patte_g`, `patte_d`.
  - Six grandes plumes par main : cubes de l'os `aile_*_main`.
  - Crête : trois cubes.
- **Animations :**
  - `vol` : boucle, 1,2 s ;
  - `plane` : boucle ;
  - `pique` : tenue ;
  - `rafale` : 1,3 s ;
  - `perche` : boucle ;
  - `battement` : 0,6 s.
- **Classes générées :** `RocGeometrie.creerCouche()` et `RocGeometrie.LUEURS` (les deux yeux) ; `RocAnimations.VOL`, `PLANE`,
  `PIQUE`, `RAFALE`, `PERCHE`, `BATTEMENT`.
- **Échelle et texture :**
  - modèle dessiné à demi-taille : 1 unité = 1/8 bloc, rendu × 2 ;
  - envergure dépliée 144 unités, longueur 80 unités ;
  - texture de 256 × 256 en box UV ;
  - couleurs du dossier, section « Ce que Luca a décidé ».

- [ ] **Étape 1 : écrire le test qui échoue.** Dans `test_roc_modele.py` :
  - `test_les_os_et_les_animations` : tous les os et les six animations ci-dessus existent dans `roc.bbmodel`.
  - `test_envergure_et_longueur` : 144 ± 4 unités d'aile à aile, 80 ± 4 du bec à la queue, ailes dépliées à l'instant 0 de `plane`.
  - `test_les_couleurs_de_l_allure_A`. Dans `roc.png` :
    - présentes : l'ardoise `#5b6b80`, l'azur `#5ab4ea`, le cuivre `#d9813e`, l'orage `#8f5bc9`, l'or `#e8b93a`, le cyan
      `#7ff3ff` ;
    - tolérance de 24 par canal ;
    - au moins 40 pixels chacune.
- [ ] **Étape 2 : vérifier qu'il échoue.** Le test échoue : `roc.bbmodel` est introuvable.
- [ ] **Étape 3 : écrire `roc_vers_bbmodel.py`**, sur le modèle de `golem_vers_bbmodel.py` (texture peinte par le script, UUID fixes,
  `"box_uv": true`). Le lancer avec le Python du venv. Puis lancer
  `bbmodel_vers_java.py atelier/modeles/roc/roc.bbmodel atelier/donjon/arene/src/main/java/fr/atelier/grappin --nom Roc`.
- [ ] **Étape 4 : vérifier.** Le test passe. `./gradlew build --console=plain -q` compile les trois classes générées.
- [ ] **Étape 5 : aperçu pour Luca.**
  - Lancer `atelier/scripts/apercu_bbmodel.py atelier/modeles/roc/roc.bbmodel <scratchpad>/roc_apercu.png`, puis
    `--anim perche --temps 0` et `--anim pique --temps 0.5`.
  - Lui envoyer l'image.
  - Retoucher le script s'il le demande, **avant** la tâche 3.
  - Une fois le `.bbmodel` retouché à la main dans Blockbench, c'est lui la source : ne plus relancer le script (il l'écraserait).
- [ ] **Étape 6 : commit.** Message : « Roc des Souffles : modèle Blockbench, texture et animations ».

### Task 3 : l'entité Roc, ses pièces, son rendu

**Fichiers :**
- Créer :
  - `Roc.java`, `RocPiece.java`, `PlumeRoc.java`, `RocModele.java`, `RocRendu.java` (paquet `fr.atelier.grappin`) ;
  - `RocGameTests.java` (main, comme `SeraphinGameTests`).
- Modifier :
  - `Grappin.java` : types `ROC` et `PLUME_ROC`, objet `ROC_OEUF`, onglet, attributs ;
  - `GrappinClient.java` : couche `RocModele.COUCHE`, rendus ; `PLUME_ROC` en `NoopRenderer` + particules, comme la plume ;
  - `Reglages.java` : clés `roc*` ;
  - `data/donjon/damage_type/roc.json` ;
  - `assets/donjon/lang/fr_fr.json` et `en_us.json`.

**Interfaces consommées :** `RocLogique` (tâche 1), `RocGeometrie`, `RocAnimations` (tâche 2).

**Interfaces produites :**
- **Classe.** `public class Roc extends Monster`.
  - `static final ResourceKey<DamageType> DEGATS` : `donjon:roc`.
  - Données NBT : `Arene:[cx, cz, rayon, plafond]` et `Mats:[x, y, z ×4]` (les ancrages). Elles sont relues dans
    `readAdditionalSaveData`, qui remet aussi `setNoGravity(true)`.
- **État synchronisé.** `ETAT` (byte) : `VOL = 0`, `PIQUE = 1`, `RAFALE = 2`, `PERCHE = 3`, `BATTEMENT = 4`.
  - Accès : `byte etat()` et `void setEtat(byte)`.
  - Côté client : `AnimationState vol, pique, rafale, perche, battement`, que `tick()` démarre et arrête selon `ETAT`.
- **Accès aux données.**
  - `double[][] mats()`.
  - `double[] arene()` : `null` si absente.
  - `Vec3 dansLArene(Vec3)`.
  - `DamageSource sourceDegats()`.
- **Coups au perchoir.** `int coupsAuPerchoir()` et `void remettreCoupsAuPerchoir()`. Seuls les coups reçus en `PERCHE` sont
  comptés.
- **Pièces.** `RocPiece[] pieces()`.
  - `isMultipartEntity() == true`.
  - `void placerPieces(boolean replie)` est appelé à chaque tick, avec `RocLogique.piecesDecalees`.
- **Blessures.** `hurt` :
  - refuse `IN_WALL`, `DROWN`, `CRAMMING`, `FALL` ;
  - sinon prend 100 % des dégâts ;
  - en `PERCHE`, incrémente `coupsAuPerchoir`.
- **Mort.** `die` exécute le tag de fonctions `donjon:roc_mort` (même code que le Séraphin, constante `TAG_MORT`).
- **Barre de boss.** `ServerBossEvent` « Le Roc des Souffles », `LIGHT_BLUE`, `NOTCHED_10`. `remove` vide la barre.
- **Persistance et rendu.**
  - `removeWhenFarAway` faux, `requiresCustomPersistence` vrai, `shouldDespawnInPeaceful` faux, `causeFallDamage` faux.
  - `canAttack` : `cible.canBeSeenAsEnemy()`.
  - `getBoundingBoxForCulling().inflate(12)`.
- **Attributs.** `static AttributeSupplier.Builder attributs()` : `MAX_HEALTH` 400, `KNOCKBACK_RESISTANCE` 1, `FLYING_SPEED` 0,7,
  `FOLLOW_RANGE` 64.
- **Type d'entité.** `Grappin.ROC` : `.sized(4.0F, 3.0F)`, `.clientTrackingRange(16)`, `.fireImmune()` absent.
- **`RocPiece extends PartEntity<Roc>`.**
  - Calquée sur `LeviathanPiece`.
  - `hurt` renvoie vers `getParent().hurt(source, montant)`.
  - `is(autre)` est vrai pour le parent.
  - Toujours `isPickable()`.
- **`PlumeRoc`.**
  - Constructeur `PlumeRoc(Level, Roc tireur, Vec3 direction)`, calqué sur `Plume`.
  - Dégâts `Reglages.ROC_PLUME_DEGATS` avec `Roc.DEGATS`.
  - Particules aux couleurs des pennes.
- **`RocModele extends HierarchicalModel<Roc>`.**
  - `static final ModelLayerLocation COUCHE` (`donjon:roc`, `main`).
  - `setupAnim` anime les cinq états.
  - Les yeux (`RocGeometrie.LUEURS`) sont rendus pleine lumière, comme `GolemModele`.
- **`RocRendu extends MobRenderer<Roc, RocModele>`** : texture `donjon:textures/entity/roc.png`, `scale` ×2, ombre 0.
- **Réglages.** Clés `Reglages` (catégorie du Roc) :
  - `ROC_PIQUE_DEGATS` (`rocPiqueDegats`, 12) ;
  - `ROC_RAFALE_DEGATS` (4) ;
  - `ROC_PLUME_DEGATS` (6) ;
  - `ROC_RAFALE_POUSSEE` (1,6 bloc/tick) ;
  - `ROC_ATTAQUE_DELAI` (70 ticks) ;
  - `ROC_PIQUE_ANNONCE` (30) ;
  - `ROC_PIQUE_FIGE` (10) ;
  - `ROC_RAFALE_PREVIENT` (20) ;
  - `ROC_SOUFFLE_DUREE` (160) ;
  - `ROC_SOUFFLE_BATTEMENT` (40) ;
  - `ROC_SOUFFLE_COUPS` (3).
- **Langues.**
  - `entity.donjon.roc` : « Le Roc des Souffles » / « The Roc of the Winds ».
  - `entity.donjon.plume_roc`.
  - `item.donjon.roc_spawn_egg`.
  - `death.attack.donjon.roc` (et `.player`) : « Le Roc des Souffles a emporté %1$s ».

- [ ] **Étape 1 : écrire les GameTests qui échouent.** Dans `RocGameTests` (gabarit `vide`, Roc invoqué 40 blocs plus haut à cause des
  barrières du gabarit ; `timeoutTicks` au-dessus de l'attente du test ; joueurs factices ajoutés au monde puis `discard`) :

  | Test | Ce qu'il vérifie |
  | --- | --- |
  | `relireSesDonneesGardeToutSonEtat` | Sauvegarde puis rechargement, sans `NoGravity` dans les données : sans gravité, mêmes PV, même `Arene`, mêmes `Mats`, `etat() == VOL`. Repli 2 des points de vigilance. |
  | `toutCeQuiFaitDesDegatsLeBlessePartout` | Les sources épée, flèche, magie, explosion, brûlure, lave et générique (liste de `auSiegeToutCeQuiFaitDesDegatsLeBlesse`), sur le corps et sur chacune des six pièces : il perd exactement 10. |
  | `leDecorNeLUsePas` | `inWall`, `drown`, `cramming`, `fall` : il perd 0. |
  | `ilNeDisparaitNiNeSeSoigne` | Blessé à 150/400, 400 ticks sans joueur : toujours vivant, 150 PV. |
  | `sesPiecesSuiventSesAiles` | Après `placerPieces(false)` à lacet 0, `AILE_D_EXT` est à 8,5 ± 0,1 bloc du corps ; après `placerPieces(true)`, à 2,2 ± 0,1 au plus. |
  | `retirerLeRocVideSaBarre` | Après `discard()`, la barre n'a plus de joueurs. Repli 5 des points de vigilance. |
  | `laPlumeDuRocBlesseAvecSonType` | Une `PlumeRoc` touche un joueur factice : la cause est `donjon:roc`, 6 dégâts avant armure. |

- [ ] **Étape 2 : vérifier qu'ils échouent.** `./gradlew runGameTestServer` échoue à la compilation, car `Roc` n'existe pas.
- [ ] **Étape 3 : écrire les classes, l'enregistrement, les ressources** (interfaces ci-dessus).
- [ ] **Étape 4 : vérifier.** `./gradlew runGameTestServer` : les 7 tests du Roc passent, et ceux du Séraphin aussi (ils ne doivent pas
  bouger). Puis `./gradlew build --console=plain -q`.
- [ ] **Étape 5 : commit.** Message : « Roc des Souffles : l'entité en plusieurs pièces, son rendu, sa plume, tout le blesse ».

### Task 4 : la chasse (phase 1)

**Fichiers :**
- Créer : `atelier/donjon/arene/src/main/java/fr/atelier/grappin/RocChasse.java`.
- Modifier :
  - `Roc.java` : `registerGoals` ajoute `RocChasse` et le choix de cible ;
  - `RocGameTests.java`.

**Interfaces consommées :** `Roc` (tâche 3), `RocLogique` (tâche 1).

**Interfaces produites :**
- `class RocChasse extends Goal`, `RocChasse(Roc roc)`. C'est une machine à états, dans l'ordre :
  1. **Tourner.** Orbite à 15 blocs du centre de `Arene`, entre sol + 8 et sol + 14.
  2. **Attaque.** Après `ROC_ATTAQUE_DELAI`, l'attaque est tirée par `RocLogique.attaque`.
  3. **Souffle.** Après chaque attaque, on demande `RocLogique.souffle`.
- **Le piqué.**
  - L'ombre (particules de poussière sombre, rayon `rayonOmbre`) suit la cible pendant `ROC_PIQUE_ANNONCE - ROC_PIQUE_FIGE`, puis se
    fige.
  - Le Roc fond sur le point figé.
  - Les joueurs à 2,5 blocs à l'horizontale et 3 à la verticale prennent `ROC_PIQUE_DEGATS` et un recul.
  - Il remonte sans se poser.
- **La rafale.**
  - `ETAT RAFALE` pendant `ROC_RAFALE_PREVIENT`.
  - Puis un cône de 60° et 16 blocs vers la cible.
  - Chaque joueur dedans prend `ROC_RAFALE_DEGATS` et `ROC_RAFALE_POUSSEE` à l'horizontale, loin du Roc (`hurtMarked = true`).
- **Les plumes** : cinq `PlumeRoc`, avec `SeraphinLogique.anglesEventail(5, 40)`.
- **Le souffle.**
  - Mât choisi : `matLePlusLoin`.
  - Vol jusqu'à `perchoir(mat, cible.getX(), cible.getZ())`, puis `ETAT PERCHE` pendant `ROC_SOUFFLE_DUREE`.
  - Toutes les `ROC_SOUFFLE_BATTEMENT` : `ETAT BATTEMENT` et une poussée horizontale de 1,0 vers l'extérieur sur les joueurs à 6 blocs
    de l'axe du mât.
  - Décalé de 20 ticks : une `PlumeRoc` sur un joueur resté au sol (pieds sous la hune − 1).
  - Fin à la durée, ou à `ROC_SOUFFLE_COUPS` coups.
  - Il s'envole alors, avec une poussée de 1,4 vers l'extérieur et 0,5 vers le haut sur le dernier qui l'a frappé.
- **Le choix de cible.**
  - Repris du Séraphin : `NearestAttackableTargetGoal` avec un prédicat (pas créatif, pas spectateur, pas d'étiquette `cine`).
  - Toutes les 40 ticks, il passe à un joueur nettement plus proche.
  - Si sa cible devient invalide en pleine attaque, l'attaque s'arrête et il en choisit une autre.
  - Sans cible : il finit son souffle, puis se pose sur le mât le plus proche, `PERCHE` sans minuterie, jusqu'à ce qu'une cible revienne.
- **Laisse** : après les goals, comme `Seraphin.resterDansLArene`, avec `SeraphinLogique.dansLArene`.
- **Sons** (vanilla, au choix du constructeur, tirés plus grave) : un cri à l'annonce du piqué, des battements d'ailes pour la rafale et
  au perchoir, un cri quand il s'envole du mât.

- [ ] **Étape 1 : écrire les GameTests qui échouent.**

  Le décor des tests : une plateforme de 30 × 30 posée par le test à 40 blocs de haut. Quatre mâts y sont placés comme ceux de la
  Couronne, dans une copie réduite : hunes à ±8 au lieu de ±11. `Mats` et `Arene` sont fournis à l'invocation.

  | Test | Ce qu'il vérifie |
  | --- | --- |
  | `unCycleDeChasseFinitParUnSouffle` | Un joueur factice au sol. En 60 s au plus, `etat()` passe à `PERCHE`, à moins de 0,5 bloc du `perchoir` du mât le plus loin du joueur. |
  | `perchéSonCorpsEstAPorteeDepuisLaHune` | Pour chacun des quatre mâts, un joueur factice à `arrivee(...)` : distance à la boîte du Roc ≤ 3. |
  | `troisCoupsAuPerchoirLeFontPartir` | Trois coups au perchoir : `etat() != PERCHE` en 10 ticks, et le frappeur a une vitesse horizontale > 1 vers l'extérieur. |
  | `lePiquéSEsquiveApresLeGel` | Un joueur qui sort du cercle après le gel ne perd rien. Un joueur qui reste perd `ROC_PIQUE_DEGATS` moins l'armure (sans armure : 12). |
  | `laRafalePousseLoinDuRoc` | La vitesse du joueur, après la rafale, s'éloigne du Roc et vaut au moins 1,2 en horizontal. |
  | `ilIgnoreCreatifSpectateurEtCine` | Un joueur en créatif ou marqué `cine` n'est jamais pris pour cible (200 ticks) ; un joueur en survie l'est. |
  | `ilChangeDeCibleQuandLaSienneDisparait` | Deux joueurs. On retire la cible pendant l'annonce du piqué : en 40 ticks au plus, il vise l'autre, sans exception. Repli 1 des points de vigilance. |
  | `sansCibleIlAttendPerchéSansSeSoigner` | La cible est retirée pendant un souffle. Après la durée, `PERCHE` sur un mât, PV inchangés. Un nouveau joueur arrive : il reprend la chasse (`etat() != PERCHE` en 100 ticks). Repli 3 des points de vigilance. |

- [ ] **Étape 2 : vérifier qu'ils échouent.** `./gradlew runGameTestServer` : les 8 nouveaux tests échouent (le Roc n'a pas de goal).
- [ ] **Étape 3 : écrire `RocChasse`** et brancher les goals dans `Roc.registerGoals`.
- [ ] **Étape 4 : vérifier.**
  - `./gradlew runGameTestServer` : tout est vert.
  - Contrôle des tests : retirer l'appel `placerPieces`, puis la poussée de la rafale. `sesPiecesSuiventSesAiles`, puis
    `laRafalePousseLoinDuRoc` doivent échouer.
  - Remettre le code.
- [ ] **Étape 5 : commit.** Message : « Roc des Souffles : la chasse (piqué, rafale, plumes, souffle sur les mâts) ».

### Task 5 : les hunes de la Couronne

**Fichiers :**
- Modifier : `atelier/scripts/souffles_couronne.py`.
- Test : `atelier/tests/test_souffles_couronne.py`.

**Interfaces produites :**
- Constante `Y_HUNE = Y_ANCRE - 3` : le bloc de la hune ; on se tient dessus à `Y_ANCRE - 2`.
- Hunes de 5 × 5 en `minecraft:smooth_quartz` autour de chaque mât, sauf l'axe. Le `quartz_pillar` continue jusqu'à `Y_ANCRE - 1`.
- Dans `infos["couronne"]` : `"mats"` est la liste des quatre ancrages `(x, Y_ANCRE, z)`, et `"hunes"` celle des quatre `(x, Y_HUNE, z)`.

- [ ] **Étape 1 : écrire les tests qui échouent.** Dans une nouvelle classe `TestHunes` :
  - `test_quatre_hunes_sous_les_ancrages` : pour chaque mât, 24 blocs de hune pleins à `Y_HUNE`, le pilier dans l'axe de `Y1 + 1` à
    `Y_ANCRE - 1`, l'ancrage à `Y_ANCRE`, et de l'air au-dessus de la hune hors de l'axe.
  - `test_depuis_le_sol_on_vise_chaque_ancrage_a_dix_blocs_et_plus`.
    - Échantillon : de l'œil (sol + 1,62) à 10, 15, 20 et 25 blocs du mât, dans 8 directions, jusqu'au point le plus haut de l'ancrage
      (centre de sa face du dessus).
    - Le segment est découpé par pas de 0,05.
    - Il ne traverse que de l'air ou `minecraft:light`, sauf le dernier bloc.
    - On ignore les positions hors de la Couronne ou dans un autre mât.
  - `test_le_grappin_depose_sur_la_hune` : pour 8 directions, le point à 1,2 bloc du centre de l'ancrage, vers le joueur, tombe sur un
    bloc de hune (colonne de 0,6 de large).
  - Mettre à jour `test_quatre_mats_avec_leur_ancrage` et la liste `PLEINS` : `smooth_quartz` y est déjà.
- [ ] **Étape 2 : vérifier qu'ils échouent.** Lancer `-m unittest test_souffles_couronne` : `TestHunes` échoue.
- [ ] **Étape 3 : poser les hunes** dans `souffles_couronne.py`.
- [ ] **Étape 4 : vérifier.** `test_souffles_couronne` passe en entier, puis toute la suite `test_souffles*` (un seul échec, le connu).
- [ ] **Étape 5 : commit.** Message : « Couronne : une hune sous l'ancrage de chaque mât, pour frapper le Roc perché ».

### Task 6 : le combat dans le datapack de la Couronne

**Fichiers :**
- Modifier :
  - `atelier/scripts/souffles_logique_couronne.py` ;
  - `atelier/scripts/donjon_souffles.py` (tag `donjon/tags/function/roc_mort`) ;
  - `atelier/scripts/souffles_explications.py`.
- Tests :
  - `atelier/tests/test_souffles_couronne.py` : classe `TestLeSommet` réécrite, plus `TestScenes` ;
  - `atelier/tests/test_souffles_explications.py` si le compte change (il ne doit pas : 26 étapes).

**Interfaces produites :**
- **Constantes.**
  - `VIE_ROC = 200`.
  - `ROC = "donjon:roc"`.
  - `BOSS_ROC` : chaîne d'invocation avec `PersistenceRequired:1b`, `NoGravity:1b`, `Arene` (rayon 22,4, plafond sol + 16), `Mats`
    (monde), `max_health` et `Health` à `VIE_ROC`, `Tags:["souffles_roc","souffles_mob"]`.
- **`souffles_couronne_atteinte`** (première entrée) fait :
  - `#couronne 1` ;
  - étape 23 ;
  - point de réapparition ;
  - `souffles_expl_couronne` ;
  - le ménage (`kill` du Roc et de `donjon:plume_roc`) ;
  - le `summon` à `infos["couronne"]["apparition"]` ;
  - si aucune scène ne joue, la scène `roc`.

  Il n'ouvre **plus** le Grand Saut.
- **`souffles_roc_mort`**
  - `execute unless score #couronne souffles matches 1 run return 0`.
  - Puis :
    - `#couronne 2` ;
    - `kill @e[type=donjon:plume_roc]` ;
    - étape 24 ;
    - `souffles_expl_roc_vaincu` ;
    - `souffles_saut_ouvre` ;
    - `souffles_coffres_couronne`.
- **`souffles_coffres_couronne`** : six `minecraft:chest[facing=east]` aux places de `COFFRES`.
- **La scène `roc`** : environ 100 ticks. La caméra part de l'entrée et regarde le centre, puis le mât où il se pose. Une note grave à
  20, une aiguë à 60.
- **Remise à zéro** : `kill` du Roc et de ses plumes, et de l'air à la place des six coffres. `#couronne 0` et le bord sont déjà en place.
- **Explications.**
  - `ETAPES[23]` : « La Couronne : le Roc des Souffles garde le sommet, abats-le ».
  - `ETAPES[24]` : « Le Roc est tombé : le Grand Saut t'attend au bord de la Couronne ».
  - `LIEUX["couronne"]` : (« La Couronne », « Le maître du Nid fond sur toi »).
  - Nouveau `LIEUX["roc_vaincu"]` : (« Le Roc des Souffles est tombé », « Au bord, le Grand Saut s'ouvre »).

- [ ] **Étape 1 : écrire les tests qui échouent.** Remplacer `TestLeSommet` par :

  | Test | Ce qu'il vérifie |
  | --- | --- |
  | `test_y_entrer_lance_le_combat_une_seule_fois` | Une seule règle de tick, qui commence par `execute if score #couronne souffles matches 0 if entity @a[`. La fonction contient `scoreboard players set #couronne souffles 1` (et plus `… 2`), l'étape 23, `summon donjon:roc ` avec `Health:200f` et `Arene:[` ; pas de `function atelier:souffles_saut_ouvre`. |
  | `test_le_grand_saut_reste_ferme_pendant_le_combat` | La seule règle de tick qui appelle `souffles_saut_ouvre` demande `#couronne 2` ; aucune fonction appelée à `#couronne 1` n'ouvre le bord. |
  | `test_la_victoire_seulement_pendant_le_combat` | Les lignes de `souffles_roc_mort` dans l'ordre, la première étant le `return 0`. |
  | `test_six_coffres_a_la_victoire_seulement` | Les `setblock ... minecraft:chest` des six `COFFRES` ne sont que dans `souffles_coffres_couronne`. |
  | `test_le_monde_declare_le_tag_que_le_mod_appelle_a_la_mort_du_roc` | Calqué sur le test du Séraphin : `roc_mort.json` garde la valeur d'un autre donjon, sans doublon, et ajoute `atelier:souffles_roc_mort`. |
  | `test_aucune_regle_de_presence_ne_le_remet_a_zero` | Aucune ligne de `souffles_tick` (ni des fonctions qu'il appelle, sauf `souffles_couronne_atteinte`) ne contient `kill @e[type=donjon:roc` ou `summon donjon:roc`. |
  | `test_la_remise_a_zero_retire_le_roc_et_ses_coffres` | `souffles_reset` contient `kill @e[type=donjon:roc,tag=souffles_roc]`, `kill @e[type=donjon:plume_roc]`, et de l'air aux six coffres. Repli 5 des points de vigilance. |
  | `test_les_nouveaux_objectifs` (mis à jour) | `"Roc" in ETAPES[23]` ; `"Grand Saut" in ETAPES[24]` ; 26 étapes. |
  | `TestScenes.SCENES` | Vaut `("pennes", "roc")`. |

- [ ] **Étape 2 : vérifier qu'ils échouent.** `-m unittest test_souffles_couronne test_souffles_explications`.
- [ ] **Étape 3 : écrire la logique**, la déclaration du tag et les textes.
- [ ] **Étape 4 : vérifier.** Les deux modules passent, puis toute la suite `test_souffles*` (un seul échec, le connu).
- [ ] **Étape 5 : commit.** Message : « Couronne : le combat du Roc, la victoire ouvre le Grand Saut et six coffres ».

### Task 7 : version 4.24.0 et essai sur une copie du monde de Luca

**Fichiers :**
- Modifier : `atelier/donjon/arene/gradle.properties` (`mod_version=4.24.0`), `mod/env/mods.txt` (ligne du `donjon`).
- Créer : `atelier/exports/donjon-4.24.0.jar` (copie du jar construit).
- Ajouter à `atelier/docs/donjon_souffles_plan.md` un paragraphe daté « Le Roc des Souffles, étape 1 (donjon 4.24.0, …) ».

- [ ] **Étape 1 : la suite complète.** `./gradlew build`, `./gradlew test`, `./gradlew runGameTestServer`, et tous les
  `test_souffles*` + `test_roc_modele`. Attendu : tout est vert, sauf l'échec connu.
- [ ] **Étape 2 : le jar.** Copier le jar construit dans `atelier/exports/donjon-4.24.0.jar`. Mettre à jour la ligne de `mods.txt`.
  `./gradlew checkEnv` depuis `mod/` : pas de PROBLÈME venant de ce changement.
- [ ] **Étape 3 : pose à froid sur une copie du monde de Luca** (outils de la mémoire du projet : copie dans
  `atelier/donjon/arene/run/<nom>`, `level-name`, `./gradlew runServer`, rcon 25575).
  - Attendu : `#pret souffles` vaut 1, et `ident.py` donne 0 écart (eau comprise).
- [ ] **Étape 4 : contrôles par rcon.**
  1. `tp` d'un joueur factice ou d'un vrai joueur en survie à l'entrée de la Couronne → `#couronne 1`, et `execute if entity
     @e[type=donjon:roc]` vaut 1.
  2. `kill @e[type=donjon:roc]` → `#couronne 2`, les six coffres présents, le bord est en air.
  3. `function atelier:souffles_reset` → plus de Roc, plus de coffres, bord rétabli, `#couronne 0`.
  4. Le journal ne contient aucune erreur du donjon.
- [ ] **Étape 5 : commit.** Message : « Tour des Souffles : donjon 4.24.0, le Roc des Souffles (étape 1) ».

### Task 8 : installation chez Luca (seulement sur son « installe »)

- [ ] **Étape 1 : vérifier qu'il est d'accord.** Lui demander s'il est d'accord, en lui rappelant que la Tour se repose, que sa
  progression repart de zéro et que ses 298 retouches sont reposées. Attendre son accord **et** qu'il ait fermé le jeu.
- [ ] **Étape 2 : vérifier que le jeu est fermé.** Verrou de `saves/Tour des Souffles/session.lock` libre (PowerShell
  `FileStream.Lock(0,1)`).
- [ ] **Étape 3 : sauvegarde et capture.**
  - Copie du monde : `sauvegardes/Tour des Souffles - avant Roc étape 1 - <date>`.
  - Capture des retouches (`capture_retouches_souffles.py --monde "<chemin complet>"`), puis pose à froid sur une nouvelle copie, 0 écart.
- [ ] **Étape 4 : installation.**
  - Jar 4.24.0 dans `mod/run/client/mods` et `mod/run/server/mods` du dépôt principal ; 4.23.1 dans `mods_hors_env/`.
  - Ligne de `mods.txt` du dépôt principal.
  - Datapack écrit par le générateur avec `--saves` vers le client de test.
  - `checkEnv` : seul PROBLÈME admis, `ForgematicaPrinter`.
- [ ] **Étape 5 : prévenir Luca.**
  - La Tour se repose à l'ouverture.
  - Le combat se joue en survie ou en aventure.
  - Retour direct : `/tp` à l'entrée de la Couronne.
  - Ce qui n'est pas vu en jeu : rendu, lecture des attaques, grappin vers la hune, durée.
