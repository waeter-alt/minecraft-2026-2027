# Un vrai nid — plan de construction (2/12/2026)

> Pour l'agent qui construit : une tâche à la fois, les tests d'abord, un seul commit local à la fin (rien n'est poussé).

**But.** Le bloc `donjon:nid_brindilles`, puis le nid du Sanctuaire (côté bas, atteignable à pied) et l'habillage de l'Aire avec lui.

**Architecture.** Texture et modèles Blockbench par `souffles_blocs.py` → fichiers du mod par `souffles_modeles.sh` et
`souffles_ressources.py` → enregistrement dans `IlesBlocs.java` → dessin des deux salles dans `souffles_etage3.py` → jar 4.15.0.

**Dossier de conception.** `atelier/docs/souffles_nid_conception.md` (validé le 2/12 : approche B, Sanctuaire et Aire).

Commandes depuis `D:\PROJET\Minecraft\Worktrees Minecraft\wt-tour-souffles` (Git Bash), `PY=D:/PROJET/Minecraft/minecraft-2026-2027/test-local/venv/Scripts/python.exe`.
Tests : `cd atelier/tests && $PY -m unittest discover -s . -p "test_*.py"` (457 tests, 4 à 6 minutes : en arrière-plan) ; un seul
fichier : `$PY -m unittest test_souffles_etage3`.

## Contraintes globales

- Version du mod `donjon` : 4.14.1 → **4.15.0** ; NeoForge ne bouge pas.
- Le jar 4.15.0 ne part pas dans le monde de Luca sans l'accord de Duncan, son feu vert et son jeu fermé (au moment de l'installation : vérifier les processus `java`/`javaw` et la date de `level.dat`, pas le drapeau `.claude/testing.flag`, qui est celui du lanceur de Luca).
- Rien n'est poussé, aucune PR. Ne pas commiter : `Lancer la Tour des Souffles.bat`. Les retouches de Luca, elles, se commitent
  (corrigé le 30/12, voir « Ouvrir le monde » dans `donjon_souffles_plan.md`).
- Les mâts, leurs ancrages (`lightning_rod` à E3+9), le bassin, les herses (entrée, sortie) et la route du combat ne changent pas.
- Les exports régénérés ne diffèrent que par l'en-tête gzip : comparer décompressés (`compare_exports.py`, scratchpad).

## Ce que les tests ne couvrent pas, et ce qu'on en attend (revue)

1. Les bouts de branches qui dépassent du cube, vus de près et dans la main : seulement en jeu (Luca).
2. Aucun nid dans les couloirs des herses : testé (tâche 4).
3. Le nid reste atteignable à pied : testé (tâche 3), avec des marches de 1 bloc au plus.
4. Les cases du nid restent dans l'emprise de la tour (E3+9 = 75 pour les couronnes de piliers) : testé par le test d'emprise existant.
5. Le jar 4.15.0 existe, mais `mods.txt` reste sur 4.14.1 jusqu'à l'installation : `./gradlew checkEnv` passe tel quel (tâche 6) ; il
   signalera le jar 4.15.0 « déclaré mais absent » dès que `mods.txt` change, jusqu'à la synchro de l'installation.

## Tâche 1 — Le bloc : texture, modèles, fichiers du mod

**Fichiers.** `atelier/scripts/souffles_blocs.py`, `atelier/scripts/souffles_modeles.sh`, `atelier/scripts/souffles_ressources.py`,
`atelier/tests/test_souffles_etage3.py` (classe `TestLeBlocNidBrindilles`).

- [ ] **Étape 1 : écrire le test (il échoue).** `test_le_bloc_nid_brindilles_a_tous_ses_fichiers` : existent
  `blockstates/nid_brindilles.json` (quatre variantes `""` tournées de 0/90/180/270 sur les modèles `nid_brindilles_a`, `_b`, `_a`, `_b`),
  `models/block/souffles/nid_brindilles_a.json` et `_b.json`, `models/item/nid_brindilles.json` (parent `..._a_objet`),
  `loot_table/blocks/nid_brindilles.json`, les clés de langue `block.donjon.nid_brindilles` en `fr_fr` (« Nid de brindilles ») et
  `en_us` (« Twig Nest »), les textures `textures/block/souffles/nid_brindilles.png` et `nid_branche.png` (16 × 16).
- [ ] **Étape 2 : `def nid_brindilles() -> Image` et `def nid_branche() -> Image`** dans `souffles_blocs.py`, et leurs entrées dans
  `textures()` (`"nid_brindilles"`, `"nid_branche"`) : brindilles brunes tressées (tons bruns, brins clairs de paille, bruit
  déterministe comme les autres) ; l'écorce des branches, plus sombre.
- [ ] **Étape 3 : `def nid(version: str) -> Modele`** (`"a"` ou `"b"`) : un cœur plein `(0,0,0)-(16,16,16)` en `nid_brindilles`, plus 6 à 9
  petites branches (cubes fins en `nid_branche`, 1 × 1 px de section, qui dépassent de 1 à 3 px des faces haut et côtés ; deux d'entre
  elles inclinées de 22,5°). `a` et `b` n'ont pas les mêmes branches. Les ajouter à `modeles()` ; lancer `souffles_blocs.py`.
- [ ] **Étape 4 : `souffles_modeles.sh`** : `nid_brindilles_a $O --objet` et `nid_brindilles_b $O` (les branches débordent du bloc :
  l'objet en main prend la version réduite). Lancer le script pour écrire les modèles et les textures du mod.
- [ ] **Étape 5 : `souffles_ressources.py`** : `NOMS["nid_brindilles"] = ("Nid de brindilles", "Twig Nest")` ; `OBJET["nid_brindilles"] =
  "nid_brindilles_a_objet"` ; blockstate `e["nid_brindilles"] = {"variants": {"": [m(f"nid_brindilles_{'ab'[i % 2]}", y=90 * i) for i in
  range(4)]}}` (comme les parterres). Pas dans `PIOCHE` : le nid se casse à la main. Lancer le script.
- [ ] **Étape 6 : le test passe** ; envoyer la planche des deux textures et des deux modèles (image dans le scratchpad) à Luca.

## Tâche 2 — Le bloc dans le mod (Java) et sa version

**Fichiers.** `atelier/donjon/arene/src/main/java/fr/atelier/grappin/IlesBlocs.java`, `atelier/donjon/arene/gradle.properties`.

- [ ] **Étape 1 :** `inscrire("nid_brindilles", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5F)
  .sound(SoundType.MANGROVE_ROOTS)))` : un cube plein, solide, sans outil requis, dans la liste des blocs-objets (`inscrire` s'en charge).
- [ ] **Étape 2 :** `mod_version=4.15.0` dans `gradle.properties` ; la mention « 4.14.x » de `atelier/docs/donjon.md` et
  `atelier/docs/donjon_souffles_plan.md` (là où elle dit la version courante) passe à 4.15.0.
- [ ] **Étape 3 : construire le jar** depuis `atelier/donjon/arene` : `JAVA_HOME="D:/PROJET/Minecraft/minecraft-2026-2027/test-local/outils/jdk-21.0.13+9"
  ./gradlew build --console=plain -q` (la construction ne touche pas au jeu de Luca, qui lit son propre dossier de mods). Attendu : le
  jar `build/libs/donjon-4.15.0.jar` existe. Le copier dans `atelier/exports/` (les anciens jars restent).
- [x] **Étape 4 : `mod/env/mods.txt` NE CHANGE PAS à la construction** (changé à l'installation, voir plus bas). Piège trouvé : `runClient` lance
  une synchro douce (`syncEnvAuto`) ; avec `mods.txt` sur 4.15.0, le lanceur de Luca copierait le jar 4.15.0 à côté du 4.14.1 (la synchro douce ne
  retire pas les jars non déclarés) : deux jars du même mod, NeoForge plante au démarrage. À l'installation, avec son feu vert et son jeu
  fermé : `mods.txt` → `donjon-4.15.0.jar`, puis `./gradlew syncEnv -PremoveUnknown` depuis `mod/`, puis le monde (sauvegarde, capture, datapack).

## Tâche 3 — Le nid du Sanctuaire

**Fichiers.** `atelier/scripts/souffles_etage3.py` (le bloc « le nid », lignes 246 à 260), `atelier/tests/test_souffles_etage3.py`.

**Interfaces produites.** `NID = "donjon:nid_brindilles"` ; `def _hauteur_du_bord(x: int, z: int, cx: int, cz: int) -> int` (0 = pas de
bord ; 1 à 3) ; `def _nid_du_sanctuaire(b: dict, cx: int, cz: int) -> None` (appelée par `_sanctuaire` à la place de la boucle de foin).

- [ ] **Étape 1 : écrire les tests (ils échouent).**
  - `test_le_nid_est_de_brindilles_et_il_n_y_a_plus_de_foin` (remplace la recherche de `hay_block` de
    `test_le_nid_et_son_coffre_et_la_porte_du_couloir`) : du `donjon:nid_brindilles` autour du coffre, aucun `minecraft:hay_block` dans
    toute la boîte du Sanctuaire.
  - `test_le_nid_s_atteint_a_pied_jusqu_au_coffre` : marche à pied depuis `(-30, 8)` (cases à 4 voisins, marche montante de 1 bloc
    au plus, descente jusqu'à 3, deux blocs de vide au-dessus des pieds ; air, lumière, toile d'araignée et tapis se traversent) ;
    on atteint une case à **2,0 blocs au plus du centre du coffre** (le jeu donne la paravoile à 2,5). Un modèle prêt : le script
    `acces_nid.py` du scratchpad (la même marche, en lecture seule).
  - `test_le_bord_du_nid_ne_depasse_pas_un_bloc_du_cote_de_l_arrivee_et_monte_a_trois_ailleurs` : au centre du côté qui regarde l'arrivée
    (l'est, `cz` ± 3 en z, côté `x > cx`) le bord fait 1 bloc au plus ; ailleurs il monte à 3 en au moins un endroit.
- [ ] **Étape 2 : lancer les trois : ils échouent** (le foin ferme l'entrée : plus proche = 2,83).
- [ ] **Étape 3 : `_hauteur_du_bord` et `_nid_du_sanctuaire`.** Même centre que le foin (`cx = (x0 + x1) // 2 - 3`, `cz = 0`), même
  bruit déterministe `h01`. Dedans (r < 3,5) : laine blanche au sol `E3`, tapis blancs au hasard à `E3+1` (comme avant). Anneau
  3,5 ≤ r ≤ 5,2 : hauteur du bord tirée au hasard (1 à 3, plus haute vers l'extérieur), **limitée à 1 bloc dans le secteur de ±40°
  autour de l'est** (l'arrivée, en face du coffre, qui regarde déjà vers l'est). Quelques tas isolés d'un bloc (r de 5,2 à 6,4,
  une case sur dix, jamais dans le secteur de l'arrivée). Les toiles d'araignée et le coffre restent à leur place.
- [ ] **Étape 4 : les trois tests passent**, puis `$PY -m unittest test_souffles_etage3` entier.

## Tâche 4 — L'Aire : nids au pied des mâts, tas au pied de la ceinture, couronnes de piliers

**Fichiers.** `atelier/scripts/souffles_etage3.py` (`_aire`, `construire`), `atelier/tests/test_souffles_etage3.py`.

**Interfaces produites.** `def _habiller_l_aire(b: dict, entree: list, sortie: list) -> None`, appelée dans `construire` **après**
`_portes_de_l_aire` (pour ne rien poser dans les couloirs des herses).

- [ ] **Étape 1 : écrire le test (il échoue).** `test_l_aire_a_ses_nids_sans_barrer_les_herses_ni_le_bassin` : chaque mât a du nid sur
  ses quatre côtés au sol (les 4 cases qui étaient en `pierre_blonde`) ; au moins 5 couronnes de piliers (nid à `E3+9` ; il reste 15 piliers loin des herses, un sur trois) ;
  au moins 20 cases de nid au pied de la ceinture ; aucun nid à moins de 3 cases (carré) du centre d'une herse (le mât nord-ouest est à 3,7 de la herse de sortie ; les tas de ceinture et les couronnes gardent 5 cases), de `E3+1` à `E3+4` ; aucun nid
  dans le bassin (`BASSIN`, de `BASSIN_FOND` à `E3+2`) ; les ancrages `lightning_rod` à `E3+9` des quatre mâts sont intacts.
- [ ] **Étape 2 : il échoue.**
- [ ] **Étape 3 : `_habiller_l_aire`.** (a) Au pied de chaque mât : les 4 `pierre_blonde` deviennent `NID`, plus les 4 diagonales à
  `E3+1`, et une case sur deux des orthogonales monte d'un bloc (`E3+2`). (b) Tas au pied de la ceinture : tous les 6,7° environ, à
  `r = AIRE_R - 2.2`, une case d'un bloc à `E3+1` une fois sur deux (`h01 < 0.45`), sauf à moins de 4 cases du centre d'une herse. (c)
  Couronne : sur un pilier sur trois (`k % 3 == 0`) hors couloirs de herse, huit `NID` autour du chapeau à `E3+8` et un à `E3+9` au-dessus.
  Retirer de `_aire` les quatre `pierre_blonde` du pied des mâts. Les ancrages, le bassin et les lumières ne bougent pas.
- [ ] **Étape 4 : le test passe**, puis tout `test_souffles_etage3.py` (route, ancrages, combat rejoué tick par tick : ils doivent rester verts).

## Tâche 5 — Tous les tests, le générateur, le serveur d'essai

- [ ] **Étape 1 :** les 457 tests actuels + les nouveaux, en arrière-plan : tout vert. Un échec se lit et se règle, sans changer un
  test pour qu'il passe.
- [ ] **Étape 2 :** `$PY atelier/scripts/donjon_souffles.py` régénère les exports (`atelier/exports/souffles_*.nbt`, datapack,
  `atelier/mondes/` si le script les produit) ; comparer à ceux d'avant : seuls `souffles_etage3.nbt`, `souffles_aile_*`/les fonctions
  de version changent (les autres identiques décompressés).
- [ ] **Étape 3 : serveur d'essai** (`serveur_aile_b.sh` du scratchpad, copié en `serveur_nid.sh`, flag `.claude/testing.flag`) : le
  monde d'essai est posé à froid, `ident.py` (monde = plan) : 0 différence, `verif_serveur_v4.py`/`v4b.py` verts (l'Aire et le
  combat), journal du serveur sans erreur du donjon.
- [ ] **Étape 4 : copie du monde de Luca** (jamais son monde) : `serveur_pose_copie_aile_b.sh` adapté : pose à froid sur la copie,
  0 différence, aucune eau qui fuit (le contrôle de l'eau de l'aile B), les blocs du Sanctuaire et de l'Aire comptés.

## Tâche 6 — Passage en revue, commit local et notes

- [ ] **Étape 1 :** `./gradlew checkEnv --console=plain` depuis `mod/` : aucune ligne `PROBLÈME`.
- [ ] **Étape 2 : commit local** (jamais de push) des seuls fichiers touchés, message en français sur le pourquoi, avec la ligne
  d'attribution demandée ; mettre à jour la note commune et la mémoire (nid fait, version 4.15.0, accord de Duncan à demander,
  installation en attente du feu vert de Luca et du jeu fermé).
- [ ] **Étape 3 : rapport franc** : ce qui est testé (à pied, route, combat rejoué, pose à froid), ce qui ne l'est pas (le rendu en jeu :
  branches, objet en main).
