# Hutte Écurie : conception

Chantier `/oneshot hutte-ecurie`, branche `feature/hutte-ecurie`. Référence : `.claude/oneshot/hutte-ecurie/fiche.md`. Ce document couvre toute la fiche : architecture, fichiers touchés, points d'extension, risques, et la preuve de chaque critère de « fini ». Il a été écrit après lecture du code (aucune tâche lourde), puis **révisé après deux critiques** (robustesse et conformité) : ce qui a changé et pourquoi est en section 10.

## 0. Écarts entre la fiche et le code (à lire en premier)

1. **Le « ferré de frais » n'est pas codé.** La fiche le range parmi les « règles déjà codées des écuries ». Or `mod/docs/ecuries.md` (« À brancher plus tard ») le dit : ni le ferré de frais ni le changement de monture partout n'ont de code serveur. Seul l'écran des box l'affiche (`BoxScreen.bonus` : « +10 % pendant 5 min en sortant de l'écurie »), avec `Ecuries.NIVEAU_FERRE = 3` et `FERRE_MINUTES = 5`. La fiche n'exclut que le changement de monture partout.
   → **Proposition par défaut** (petite, dans `ecurie/`, réversible) : coder le ferré de frais en même temps que la hutte. C'est un modificateur de vitesse transitoire de +10 %, posé sur le cheval quand il sort en selle de l'écurie de SA ville (action `PARTIR` du contexte ville) au niveau 3 et plus, et retiré au bout de 5 min. Sinon, la fiche hutte et l'écran des box promettent un bonus qui n'existe pas. **Question posée à Duncan.** Le code est isolé (une méthode, un identifiant de modificateur) pour se retirer d'un bloc s'il dit non.
2. **On ne peut pas « poser » (ranger) un cheval.** Duncan demande que l'affichage suive « si je prends ou pose un cheval dans l'écurie ». Aujourd'hui, un cheval ne rentre au box que dans trois cas : on en choisit un autre (`CHOISIR` / `PARTIR`), il est blessé, ou il est revendu. Le cheval actif qui est dehors ne peut pas être rangé seul.
   → **Proposition par défaut** : une action `RANGER` dans l'écran des box, seulement dans le contexte ville, pour le cheval actif qui est dehors. Elle appelle `Montures.rentrer`, et le cheval reste actif. C'est un bouton de plus, pas un écran refait. **Question posée à Duncan** (sa réponse « si je prends ou pose un cheval » va dans ce sens).
3. **« Sorti » n'est pas un état qu'on peut lire aujourd'hui.** Le cheval actif peut très bien être au box : c'est le cas juste après l'achat, puisque `acheter` le rend actif sans le faire sortir. Et un cheval sorti dans un chunk déchargé est introuvable par `Montures.trouver`. Il faut donc un indicateur sur la monture (voir 3.2). Ce n'est pas une contradiction, mais une donnée à ajouter.
4. **L'enseigne existante ne convient pas** (révision). `interregne:enseigne_fer_a_cheval` est une enseigne suspendue à potence : sa plaque est perpendiculaire au mur, le fer n'y est qu'une texture peinte, et vue de la rue on n'en voit que la tranche (1,8 px). La fiche demande « un fer à cheval, un bloc à nous modélisé dans Blockbench » : on fait donc un **nouveau bloc**, un fer à cheval en volume posé à plat contre le pignon (5.2). Ce n'est pas une décision réservée : la réponse 4 de Duncan et la fiche décrivent déjà ce bloc ; c'est la première version de ce document qui s'en écartait. `fer_cheval_geant` (écuries de la cité) est un ensemble de plusieurs blocs, trop grand pour un pignon de hutte : écarté.

Rien d'autre dans la fiche n'est impossible. La forme validée ne bouge pas : l'enseigne et la girouette se posent sur des cases libres ou à la place du paratonnerre, et les ancrages ne sont que des données.

## 1. Vue d'ensemble

```
gen_ecurie_blueprints.py ──► ecurie1..5.blueprint (+ enseigne fer à cheval, girouette fer à cheval)
        │                    └► pad_blueprints.py ► check_blueprints.py / check_ecurie.py (+ contrôle des ancrages)
        └──────────────────► data/interregne/ecurie_ancres.json (8 rangs + point de sortie, relatifs à la hutte)

Serveur                                         Client (chaque joueur, pour SES chevaux)
 EcurieHutte (enregistrement bloc + bâtiment)    EcurieBody (fiche hutte) ─► bouton « Ouvrir les box »
 BuildingEcurie (5 niveaux)                      ExpositionClient (cache : dernière exposition reçue)
 Montures.niveau(ville) = niveau de la hutte        ├► ExpositionRendu (faux chevaux, RenderLevelStageEvent)
 Monture.apparence (calculée une fois)               └► XaeroEcurie (repère sur la carte, si Xaero)
 EcurieVille : calcule l'exposition ──paquet──►
   (ancres en coordonnées monde + apparences par rang + total)
 EcurieService : contexte ville des box (VILLE), RANGER, ferré de frais
```

Principes :
- **Une seule source pour les ancrages** : le générateur écrit `ecurie_ancres.json`. Le serveur le lit, applique la rotation et le miroir de la hutte posée (`RotationMirror`), puis envoie des coordonnées monde. Le client ne lit aucun fichier de plan.
- **Aucune entité** : le serveur n'envoie que des données (race et apparence). Le client dessine des `AbstractHorse` créés par `MontureEntites.creer(mc.level, race)`, jamais ajoutés au niveau, comme les aperçus des écrans (`client/ecurie/Chevaux`).
- **Aucune entité non plus côté serveur pour calculer l'exposition** : l'apparence de chaque monture est calculée une fois, quand son corps change, et rangée dans `Monture` (3.2). Le calcul de l'exposition ne reconstruit jamais un cheval.
- **Par joueur** : chaque membre ne reçoit que ses propres chevaux, et rien sur une autre ville. Un visiteur ne reçoit rien et voit donc des boxes vides (décision de la fiche).

## 2. Blueprints, enseigne, girouette, ancrages (critères 1, 2, 8)

### 2.1 Générateur (`mod/tools/gen_ecurie_blueprints.py`)
- **Enseigne** : nouveau bloc du kit `interregne:enseigne_ecurie` (sorte `facing`, 5.2) : un fer à cheval en volume, à plat, dos contre le mur, ouverture vers le haut. Il se pose sur le pignon avant, au-dessus de la bande de linteau et sous la fenêtre du pignon : `(0, 8, -9)`, `facing=north`, le modèle collé à la face sud de sa case, donc contre le mur du pignon en `z=-8`. La case est sur la rangée de parvis, au-dessus du sol : rien ne dépasse devant le bord avant (`assert_front`), et elle reste hors du gabarit du cavalier (porte de 4 de haut, linteau en y 5). Elle est posée aux 5 niveaux. Si le rendu montre un conflit avec les poutres de levage du niveau 2+ (en x ±4, donc loin de x 0), on la descend en y 7 : c'est la même case du pignon, aucune forme ne bouge.
- **Girouette** : nouveau bloc du kit `girouette_fer_a_cheval` (sorte `deco`). C'est un épi de girouette surmonté du **même fer à cheval en volume** que l'enseigne (même géométrie, redressée sur une tige), dans la palette dorée de `girouette`. Il remplace le `lightning_rod` du lanternon (`cupola()`, `(0, ridge+7, -2)`), au niveau 5 seulement.
- **Ancrages** : le générateur calcule un ancrage par box nommé et écrit `mod/src/main/resources/data/interregne/ecurie_ancres.json` (sortie par défaut, comme `mine_pile.json`) :
  ```json
  {"rangs": [{"rang": 0, "box": "A_ouest", "x": -3.5, "y": 0.0625, "z": -5.5, "lacet": -90}, ...],
   "sortie": {"x": 0.5, "y": 0, "z": -8.5, "lacet": 180}}
  ```
  **Origine** : le coin minimal du bloc de hutte (comme un `BlockPos` monde), en blocs ; le centre du bloc de hutte est donc `(0.5, ·, 0.5)`. Le bloc de hutte est en `(0, 1, 0)` dans le générateur ; `y` = pieds du cheval, sur le tapis de paille (y 1 + 1/16 dans le générateur, d'où 0.0625). Lacet Minecraft : 0 = sud, 90 = ouest, 180 = nord, -90 = est. Les valeurs ci-dessus sont des ordres de grandeur ; les vraies sont calculées par le générateur et vérifiées par `check_ecurie.py`.
  - **Ordre des rangs, en dur** (et non dérivé de `ROW_BAYS`, rangé d'ouest en est) :
    `RANGS = ['A_ouest', 'A_est', 'B_ouest', 'B_est', 'B5', 'B6', 'B7', 'B8']`.
    Il suit `Ecuries.PLACE` : rangs 0 à 2 dès le niveau 1, le rang 3 au niveau 2 (au niveau 1, B_est est la réserve), puis 4 (B5, niv. 3), 5 (B6, niv. 4), 6 et 7 (B7, B8, niv. 5). Le générateur **vérifie** (assert) que `Ecuries.niveauPlace(rang)` (recopié en dur dans le script, comme `BOXES_BY_LEVEL`) égale le niveau d'apparition du box : 4e colonne de `ROW_BAYS` pour la rangée du fond, 1 pour A_ouest, A_est et B_ouest, 2 pour B_est. C'est le même ordre que les places de `BoxScreen` (index de `ecurie.montures`).
  - Boxes de la grange (intérieur x 3..6 à l'est, -6..-3 à l'ouest, 3 cases de profondeur en z) : le cheval est couché dans l'axe x, la tête vers l'allée (est → lacet 90, ouest → lacet -90). Le foin et le chaudron occupent la colonne du fond (x = ±6), aux deux coins (z0 et z1). La **croupe s'arrête devant cette colonne** : l'espace libre fait 3 blocs de long (x de -5.0 à -2.0 à l'ouest), pour un cheval de 2,4 ; en largeur, 3 blocs pour 1,59. Le centre est donc à mi-chemin de cet espace libre, au milieu du box en z.
  - Boxes de la rangée du fond : la tête vers la porte et la cour (lacet 180), centre au milieu des cases intérieures.
  - `sortie` : la case centrale du parvis, devant la porte (`z = FRONT = -9`, centre `-8.5`), face à la rue. C'est le point de départ de la recherche de place libre de « Partir en selle » dans le contexte ville (3.4).
- Le json ne dépend pas du niveau : la hutte est au même endroit dans les 5 plans (`pad_blueprints.py`), et un rang n'existe qu'à partir de `Ecuries.niveauPlace(rang)`.
- Ordre d'exécution : `gen_ecurie_blueprints.py` → `pad_blueprints.py ecurie ecurie` → `check_blueprints.py` → `check_ecurie.py`.

### 2.2 Vérifications Python
- `check_ecurie.py` :
  - **support** : l'enseigne `facing` est tenue par le bloc derrière elle, comme une bannière murale ; la girouette par le bloc dessous. On ajoute les deux identifiants à `PARTIAL`.
  - **nouveau contrôle `ancres`** : chaque rang a un ancrage. Son empreinte de cheval (Belge, le plus grand : 1,59 de large ; longueur de modèle prise à 2,4), orientée selon le lacet, est entièrement dans les cases du box au niveau où il apparaît. Elle ne touche ni le foin, ni le chaudron, ni une cloison, ni les barreaux, et le sol sous elle est de la paille. L'ordre des rangs et `niveauPlace` sont contrôlés aussi.
  - **`sortie`** : la case est dans l'emprise (rangée de parvis), libre sur 2 de haut dans le plan.
- `check_blueprints.py` : inchangé, il doit répondre OK.

### 2.3 JUnit (`mod/src/test/java/...`)
- `EcurieBlueprintTest` (sur le modèle de `MineBlueprintTest` / `RelaisBlueprintTest`) : une seule hutte à l'ancre, même taille à tous les niveaux, même ancre, de plus en plus de blocs.
- `BlueprintGroundTest` et `BlueprintEntranceTest` : `"ecurie/ecurie"` ajouté à `PACKS`.
- `EcurieAncresTest` :
  - 8 ancres, rangs 0 à 7 dans l'ordre de `RANGS` ;
  - pour chaque rang, dans `ecurie<n>` avec n = max(1, `niveauPlace`), la case sous l'ancre est un tapis jaune (paille de box) et appartient au bon box ; et le box n'existe pas (pas de paille) au niveau n-1 pour les rangs 3 à 7 ;
  - la transformation ancre → monde (`EcurieAncres.monde`) donne, pour les 8 `RotationMirror`, la même chose que `RotationMirror.applyToPos` sur des points entiers. Le lacet tourne comme le vecteur de direction.
- `BuildingUnlocksTest` (`theTableIsDuncans`) : `perLevel[0]` 9 → 10, `unlocked(1)` 9 → 10, `unlocked(2)` 27 → 28, `total()` et `unlocked(MAX)` 51 → 52, `perGroup` FUNDAMENTALS 7 → 8, et le commentaire « Duncan's table » complété (« plus l'Écurie, 2026-12-21, Fondamentaux niveau 1 »).
- `PlacementCloseTest` (`test/.../client/build/`) : `UniqueHuts.ids().size()` 6 → 7. C'est un fichier de **test**, voisin du dossier `client/build/*` réservé à la terraformation mais pas dedans ; la modification est d'une ligne, mais on la signale à Duncan (question). Effet voulu : comme pour les autres bâtiments uniques, `PlacementClose` ferme le mode construction après la pose d'une écurie.

### 2.4 Fantôme du niveau max (critère 8)
`getMaxBuildingLevel() == 5` et des chemins `ecurie/ecurie1..5.blueprint` dans le pack partagé, ce qui est automatique. Preuve : `/voisins` en jeu (log : ligne `ecurie` « chargé … en … ms »), puis une capture du fantôme du niveau 5 à côté d'un autre plan, outil de construction en main (PlayDriver).

## 3. Serveur

### 3.1 Enregistrement de la hutte (critère 3)
Nouveau paquet `fr.kodistan.interregne.ecurie.hutte`, calqué sur `economy/mine` et `RegionalBanks` (pas de citoyen, pas de job) :
- `EcurieHutte` : `DeferredRegister` du bloc `interregne:ecurie`, de son `ItemBlockHut` et du `BuildingEntry` ; `BlockEntityTypeAddBlocksEvent` (comme `MineCouronnes.addHutToBuildingEntity`). Appel de `register(modEventBus)` dans `InterregneMod`.
- `EcurieHutBlock extends AbstractBlockHut` : `getHutName() = "blockhutecurie"`.
- `BuildingEcurie extends AbstractBuilding` : `getSchematicName() = "ecurie"`, `getMaxBuildingLevel() = 5`, et une `View` vide.
- Ressources :
  - `blockstates/ecurie.json` (4 `facing`, comme `mine_couronnes`), `models/block/ecurie.json` et `models/item/ecurie.json`, exportés de Blockbench (section 5.1) ;
  - `loot_table/blocks/ecurie.json` et le tag `mineable/axe` ;
  - les langues (`block.`, `item.`, `com.interregne.building.ecurie[.desc]`, et la clé du survol Xaero « Écurie de ta ville · niv. %s ») ;
  - l'entrée `"ecurie"` de `building_info.json` : « Écurie », au tutoiement, avec « ville », sans lore (par exemple « Tes chevaux y ont chacun leur box. Plus de places et un repos plus court à chaque niveau. Une seule par ville. »).
- `BuildingUnlocks` : `add(Group.FUNDAMENTALS, 1, true, "ecurie")`. La description de la catégorie Fondamentaux (`CatalogueIndex`) peut citer l'écurie. `CatalogueIndex` lit les plans tout seul : aucun code de carte à écrire.
- `UniqueHuts` : `LABELS.put("ecurie", "écurie")`, et `message()` traite « écurie » au féminin (« Une ville n'a qu'une écurie : celle de … »). Le refus à la pose (`SurvivalHandlerMixin`), la carte grisée du catalogue et `PlacementCheck` en découlent **sans toucher à ces fichiers**, qui sont réservés au chantier terraformation.
- Prix : il n'y a rien à décider. La règle commune `BuildCosts.forLevel(id, niveau)` (`COST_PER_LEVEL × niveau`) s'applique d'office, comme aux autres huttes. On le dira dans le rapport.
- `/playtest hutte <colonie> ecurie <niveau>` (`PlaytestBot`) : on ajoute un cas `ecurie` qui **construit** la hutte niveau après niveau (comme le chemin `ferme`, par le chantier instantané en créatif), pour les captures.

### 3.2 Niveau de l'écurie, état « dehors », apparence rangée
- `Montures.niveauEcurie(player)` devient `niveauEcurie(MinecraftServer, UUID)` = `niveau(Membership.colonyOf(server, uuid))`, avec `public static int niveau(@Nullable IColony)` qui renvoie le plus haut niveau construit parmi les bâtiments `ecurie` de la ville (0 sans ville ou sans écurie). `colonyOf(server, UUID)` marche **hors ligne** : `onDeath` l'utilise avec le propriétaire du cheval, même déconnecté (sinon un cheval blessé pendant l'absence de son maître se repose 10 min au lieu du repos de son écurie). Effets d'office : `Ecuries.places` limite l'achat, `Ecuries.repos` règle le repos après une blessure, et les écrans de la cité montent aussi (« les mêmes chevaux dans toutes les écuries »).
- Un doublon (vieux monde, commande de test) : on prend le niveau le plus haut et on expose dans celui-là. Les autres reçoivent le message de `UniqueHuts` (procédure, point 5).
- `Monture.dehors` (sauvegardé) passe à **vrai** après un `addFreshEntity` réussi (`partir` et `sortir`), et à **faux** dans `rentrer`. Invariant : toute copie plus ancienne est déjà refusée par la génération, donc `dehors` dit si le corps qui compte est dans le monde, chargé ou non. Pas de compatibilité avec les vieilles sauvegardes (règle du projet).
  - **Limite assumée** : si le corps sort du monde par un autre chemin que `rentrer()` (`discard` par un autre mod ou un nettoyage d'entités, corps laissé pour toujours dans un chunk jamais rechargé), `dehors` reste vrai et le box reste vide jusqu'au sifflet (qui reconstruit) ou à `RANGER`. `onLeave` ne fait que photographier : il ne sait pas distinguer un déchargement de chunk d'une disparition. `RANGER` quand `trouver()` renvoie `null` remet `dehors` à faux et rentre la photo (le corps perdu est déjà périmé par la génération) ; on ne peut alors pas vérifier « attelé » : une charrette restée attachée au corps perdu n'est pas récupérée. C'est écrit dans `mod/docs/ecuries.md` et couvert par un GameTest (corps `discard` puis `RANGER`).
- **`Monture.apparence`** (sauvegardée, petit `CompoundTag` ou record) : calculée **une fois**, à partir du cheval vivant, partout où son corps change, c'est-à-dire dans `photographier()` (seul point qui écrit `corps`) et juste après `habiller()`/`changerStyle` et l'achat. `MontureEntites.apparence(AbstractHorse)` est le seul code qui la lit dans Better Horses. Le calcul de l'exposition (3.3) ne fait que lire ce champ : **aucun `reconstruire()`**, donc aucun `BhBreedHorse` créé ni inscrit dans le `HorseTracker` de Better Horses par le filet de sécurité.
- Règle d'exposition : le cheval du rang i est dans son box **si et seulement si** i < places(niveau) et la monture n'est pas `dehors`. Le cheval actif sorti n'y est donc pas. Un cheval au repos y est, et y reste, puisque `rentrer` est appelé à la blessure.
- **Rang = index dans `EcurieData.Ecurie.montures`**, comme les places de `BoxScreen`. Conséquence assumée : une revente (`montures.remove`, possible seulement chez le marchand de la cité) décale les chevaux suivants d'un box. La fiche veut seulement que l'ordre des places suive l'ordre des boxes ; un box attaché à vie à un cheval demanderait un champ de plus et changerait l'ordre de l'écran des box. On le dit dans le rapport.

### 3.3 Données envoyées : `EcurieVille` + `EcurieExpositionPayload` (critère 5)
- `EcurieVille.exposition(ServerPlayer)` renvoie `Optional<Exposition>` (vide sans ville, sans écurie construite ou hors du mod de chevaux). Elle délègue à une fonction **injectable**, `exposition(UUID joueur, @Nullable IColony ville, @Nullable EcurieData.Ecurie ecurie)`, que les GameTests appellent avec une ville témoin (3.5). `Exposition` contient :
  - la dimension, la position du bloc de hutte et le niveau ;
  - les armes de la ville (bannière portée) ;
  - **`total`** : le nombre de montures du joueur (dehors et au-delà des places compris), pour la carte « Tes chevaux : n / places » de la fiche hutte ;
  - une liste de `Box(rang, x, y, z, lacet, Optional<Apparence>)` en coordonnées monde.
- `Apparence` = race + `Style` + **tout ce que Better Horses dessine hors `Style`**. Le « modèle exact » commence par un inventaire, fait au début de la tâche dans le jar `icys-better-horses` 2.1.8 (renderers, `GeoModel` et calques, dont `BelgianStabilizerGeoModel`) :
  - les attachements de sang et d'aspect : `GENDER`, `BREED`, `SPECIES`, `BREED_MIXED`, et tout autre attachement synchronisé que lit le rendu ;
  - **tout le conteneur d'équipement** (chaque `GearSlot` : sacoches, tapis, fers `HOOVES`, stabilisateur…) et `GEAR_FLAGS` en entier, pas seulement `CHEST|CARPET` comme `Chevaux.habiller` aujourd'hui ;
  - l'attache `ENDER_CHEST` ;
  - l'armure, la bannière, le nom.
  L'inventaire est écrit en commentaire de `MontureEntites.apparence` (champ par champ, et la classe du rendu qui le lit). Tout ce qui y figure part dans `Apparence` et est rejoué côté client.
- Fonction pure, testable sans ville : `EcurieVille.parRang(EcurieData.Ecurie, int places)` donne `List<Optional<Apparence>>`.
- **Lecture sans écriture** : `EcurieData.trouver(UUID)` (un `get`, `null` si absent) remplace `de()` (qui fait `computeIfAbsent`) dans tout le chemin de l'exposition ; sinon le filet créerait et sauvegarderait une écurie vide pour chaque joueur passé par le serveur.
- **Envoi** :
  1. tout de suite après chaque action qui change l'état : `EcurieService.onAction` (achat, choisir, partir, style, soin, revente, ranger), `Montures.appeler` (sifflet), `onDeath` (blessure) ;
  2. un filet de sécurité toutes les 10 ticks par joueur connecté : l'exposition est recalculée (une ville, ses bâtiments, au plus 8 ancres transformées, les apparences déjà rangées, un hash) et envoyée seulement si sa signature a changé. Cela couvre la hutte construite, améliorée, déplacée ou démolie, l'entrée ou la sortie d'une ville, et le changement d'apparence fait hors de l'écran (photographié au départ du corps).
- **Table des signatures** (`Map<UUID, Integer>` dans `EcurieVille`) : l'entrée du joueur est **retirée** sur `PlayerLoggedOutEvent`, `PlayerChangedDimensionEvent` et `PlayerRespawnEvent`. Le tick suivant renvoie donc tout : après une reconnexion, un changement de dimension ou une réapparition, les boxes se remplissent sans attendre un vrai changement, et la table ne grossit pas.
- Côté client, ce paquet remplit un cache unique (`ExpositionClient`) qui sert au rendu, à la fiche hutte et au repère Xaero.
- **Envoi interceptable** : l'envoi passe par un champ statique `EcurieVille.envoi` (un `BiConsumer<ServerPlayer, payload>`) (par défaut `PacketDistributor.sendToPlayer`), remplacé dans les GameTests pour capturer les paquets.

### 3.4 Écran des box dans le contexte ville (critère 4)
- Nouveau paquet client → serveur `EcurieOuvrirPayload(BlockPos hutte)`. Le serveur vérifie trois choses : le joueur est membre de la ville de cette hutte, la hutte est une écurie de niveau ≥ 1, et il est **à portée** (dans l'emprise du bâtiment, gonflée de 4 blocs). Il répond alors `EcurieService.envoyer(..., Ecran.BOX, EcurieService.VILLE, ...)` avec `Contexte.ville = true` et `niveau` = celui de la hutte. `etat()` prend `ville` en paramètre (aujourd'hui `false` en dur).
- `EcurieService.VILLE` est un identifiant sentinelle (négatif, jamais une entité). Dans `onAction`, quand `entity == VILLE`, on remplace la vérification du vendeur par la même vérification de portée, avec les actions `PARTIR`, `CHOISIR`, `STYLE`, `SOIGNER` et `RANGER`. `ACHETER` et `REVENDRE` restent refusés : la revente est déjà cachée dans le contexte ville.
- **`PARTIR` en ville, place libre** : le placement actuel (`placeLibre(player, horse, devant(vendor, rue), rue)`) dépend du PNJ par `devant(vendor)`, mais `placeLibre` lui-même prend déjà une case de départ et une direction. Dans le contexte ville, on l'appelle avec la case `sortie` de la hutte (tournée et miroitée) et la direction de la rue (lacet de `sortie` tourné). **La place est cherchée avant d'appeler `Montures.partir`** : s'il n'y en a pas (un joueur a construit ou décoré devant la porte), l'action est refusée avec « Pas de place devant ton écurie pour sortir ton cheval. », sans repli sur `HorsePlacement` autour du joueur (qui donnerait l'allée de la grange). Le joueur n'est téléporté qu'à cette place libre.
- Pourquoi la portée : depuis le hub de la ville, la fiche s'ouvre de loin. Sans portée, « Partir en selle » ferait apparaître un cheval n'importe où, en contournant les refus du sifflet (arène, assaut). Loin de l'écurie, le bouton de la fiche est grisé, avec l'infobulle « Approche-toi de ton écurie ».
- **Ferré de frais** (si Duncan dit oui, voir 0.1) : `PARTIR` dans le contexte ville au niveau ≥ 3 pose un `AttributeModifier` transitoire de vitesse (+10 %, identifiant fixe) sur le cheval, avec l'heure de fin dans ses données persistantes. Un tick serveur (ou `onJoin`) le retire après `FERRE_MINUTES`. `photographier` ne le garde pas.
- **Ranger** (si Duncan dit oui, voir 0.2) : `Montures.ranger(player)` appelle `rentrer(server, active)` quand il est `dehors` et n'est pas attelé (si le corps est introuvable : voir la limite en 3.2). Le bouton n'apparaît dans `BoxScreen` que dans le contexte ville, sur le cheval actif dehors.

### 3.5 Tests serveur sans vraie ville
Il n'y a pas de ville en GameTest. Pour que le critère 5 suive **la vraie chaîne d'envoi** et pas seulement `parRang` :
- `EcurieVille.villeDe` (par défaut `Membership.colonyOf(server, uuid)`) et `EcurieVille.envoi` (3.3) sont des points d'injection statiques, remis à leur valeur par défaut en fin de test (`try/finally`).
- Le GameTest injecte une ville témoin (`Proxy` d'`IColony`, comme dans `MineTests`) qui contient une écurie de niveau 5 à une position du plateau, et capture les paquets envoyés. Il passe par les vrais déclencheurs : `acheter` (via `onAction`), `partir`, `RANGER`, `changerStyle`, l'ajout d'un fer (`GearSlot.HOOVES`) sur le corps puis photographie, `onDeath`, et le filet (un tick du filet après chaque étape, sans changement : aucun envoi ; après le retrait de la signature : un renvoi).
- Ce qui reste vu seulement en jeu : `Membership` réel, la construction et l'amélioration par MineColonies, le rendu. Le rapport le dit.

## 4. Client

### 4.1 Fiche hutte (critère 4)
- `client/hut/EcurieBody implements HutBody`, enregistré dans `HutBodies` (`case "ecurie"`). On utilise les blocs de `BodyKit` (carte héros, bouton principal, montants), jamais un écran à part.
  - Carte : « Tes chevaux : n / places », avec n = `total` du cache d'exposition (et non le nombre de boxes occupés : un cheval dehors ou au-delà des places compte aussi).
  - Trois tuiles reprises de `BoxScreen.bonus` : places, repos (en minutes), ferré de frais (grisé avec « niv. 3 » en dessous).
  - Bouton principal « Ouvrir les box » (grisé si loin, voir 3.4).
- `upgradeGains(building, cible)` : « 4 places », « Repos en 7 min », « Ferré de frais » au niveau 3, « 8 places » au niveau 5. Les nombres viennent de `Ecuries` : aucun nombre écrit en double.
- `UiScenarios` : les fiches hutte passent par `screen=block:<nom>` (`blocks.put`, avec un vrai bâtiment dans la colonie, posé avant par `/playtest hutte`). Noms : `ecurie-hutte-1`, `ecurie-hutte-3`, `ecurie-hutte-5`, `ecurie-hutte-loin` (bouton grisé) et `ecurie-hutte-sans-cheval`, via `ownBody(colony, "ecurie", ...)`. Le préfixe `ecurie-hutte-` évite la confusion avec les cibles `ecurie-<page>` des écrans d'achat et de box (`EcurieClient.CAPTURES`). On ajoute `ville-ranger` à ces dernières si l'action est retenue.

### 4.2 Chevaux exposés (critère 5)
- `client/ecurie/ExpositionClient` : le cache, rempli par le paquet. Il ne contient **que des données** (la dernière `Exposition`). Il est vidé à la déconnexion seulement (le serveur a alors retiré la signature et renverra tout à la connexion suivante) ; **jamais** au changement de dimension.
- `client/ecurie/ExpositionRendu` (même paquet que `Chevaux`, dont on réutilise la création et l'habillage) :
  - Un faux cheval par box, de clé `"box:" + rang`. On le recrée seulement si la race change, et on le rhabille si l'apparence change. Ce cache de faux chevaux est séparé de celui des écrans : `Chevaux.vider()` (fermeture d'un écran) ne touche pas les chevaux exposés, et inversement.
  - Rendu : `RenderLevelStageEvent`, étape `AFTER_ENTITIES`, avec les conditions suivantes :
    - même dimension, et distance ≤ 64 blocs ;
    - le chunk de l'ancre est chargé côté client ;
    - test de frustum (`event.getFrustum().isVisible(aabb)`).
    Pour chaque box occupé, `horse.setPos(ancre)`, les rotations du corps et de la tête au lacet, `tickCount` sur le temps de jeu (respiration), aucune allure. La lumière vient de `LevelRenderer.getLightColor(level, pos)`, et le dessin passe par `EntityRenderDispatcher.render` en coordonnées relatives à la caméra, ombre au sol comprise.
  - Nom : il s'affiche comme sur un vrai cheval nommé, quand le réticule le vise. Rayon caméra contre la boîte du cheval, plus proche que `mc.hitResult` et à moins de 5 blocs ; `setCustomNameVisible` est vrai pour cette image seulement.
  - Nettoyage des **faux chevaux seulement** (pas du cache de données) : à la déconnexion, au changement de dimension et quand la race change, on appelle `BhEquineGait.remove(id)` (l'état d'allure de Better Horses est indexé par l'identifiant d'entité). Les identifiants négatifs sont tirés du même compteur que `Chevaux`.
  - Interrupteur de développement `ExpositionRendu.actif`, pour la mesure avant/après.
- `Chevaux.habiller` passe de `private` à la visibilité du paquet, et applique toute l'`Apparence` (3.3) : attachements, conteneur d'équipement complet et `GEAR_FLAGS` en entier, `ENDER_CHEST`. Les écrans d'achat et de box en profitent (même modèle partout).

### 4.3 Repère Xaero (critère 6)
- Dépendance : `compileOnly "maven.modrinth:xaeros-world-map:3WghnUq9"` (la version 1.39.12, celle de `launcher/pack/mods/xaeros-world-map.pw.toml`), et la ligne `client xaeros-world-map` dans `mod/env/mods.txt` (règle du CLAUDE.md).
- **Chargement des classes** (NeoForge charge les classes `@EventBusSubscriber` à l'analyse ; une référence à `xaero.*` dans l'une d'elles donnerait `NoClassDefFoundError` sans Xaero) :
  - `client/carte/XaeroCrochet` : **aucun type `xaero.*`** dans son code ni ses signatures. C'est lui qui porte l'écouteur de tick client. Si `ModList.get().isLoaded("xaeroworldmap")`, il appelle `XaeroEcurie.essayer()` à chaque tick jusqu'à ce que l'inscription réussisse (puis se désactive), dans un `catch (LinkageError | RuntimeException)` qui écrit une ligne d'avertissement une seule fois.
  - `client/carte/XaeroEcurie` : **pas d'`@EventBusSubscriber`**, n'est cité par aucune signature d'une classe chargée au démarrage ; seul `XaeroCrochet` l'appelle, après `isLoaded`. Ses classes internes qui étendent `ElementRenderer`, `ElementReader`, `ElementRenderProvider` vivent dedans.
- API, vue dans le jar :
  - `xaero.map.WorldMap.mapElementRenderHandler` (statique public, créé pendant l'initialisation client de Xaero) ;
  - `MapElementRenderHandler.add(ElementRenderer)` (public) ;
  - les classes abstraites publiques `ElementRenderer`, `ElementReader` et `ElementRenderProvider`.
  **Pas de mixin.** On s'inscrit au premier tick client où le gestionnaire n'est plus nul, pour ne pas dépendre de l'ordre d'initialisation des mods.
- Un seul élément : l'écurie de SA ville, lue dans le cache d'exposition, montrée si la dimension de la carte est la bonne. L'icône est une image 16×16 de l'écurie miniature (`textures/gui/carte/ecurie.png`, rendue depuis le modèle Blockbench). Au survol : « Écurie de ta ville · niv. N » (clé de langue posée avec la hutte).
- `PlayerTrackerSystemManager` (piste vue au cadrage) ne sert pas : il est fait pour des joueurs suivis.

## 5. Modèles Blockbench (critère 3 et section 2.1)
Blockbench passe par le MCP (mémoire `blockbench-mcp-setup`). **S'il ne répond pas : question immédiate, aucun repli par script.** Une seule tâche à la fois utilise Blockbench.

### 5.1 Bloc de la hutte = écurie miniature
- Source : `art/ecurie/ecurie_hutte.bbmodel`, sur le modèle de `art/mine_couronnes/mine_couronnes.bbmodel`. C'est une petite grange à pignon dans les matériaux de la maquette : sapin, colombages, soubassement de pierre, toit de bardeaux rouges, porte de grange ouverte, et un minuscule fer à cheval sur le pignon. Elle tient dans un bloc, posée sur le comptoir.
- Export Java Block/Item : `models/block/ecurie.json` et ses textures `textures/block/ecurie*.png`, le blockstate `blockstates/ecurie.json`. L'item hérite du bloc. Affichages main, sol, GUI et cadre réglés dans Blockbench. Le même modèle donne l'icône de la carte du catalogue (rendu de l'item) et, en capture 16×16, l'icône du repère Xaero (`textures/gui/carte/ecurie.png`).

### 5.2 Fer à cheval : enseigne du pignon et girouette (niveau 5)
- Deux blocs du kit, un seul dessin : le fer à cheval en volume (une branche en arc de cubes, les clous en relief, palette fer bruni et laiton).
  - `enseigne_ecurie` (sorte `facing`) : le fer posé à plat contre le mur, ouverture vers le haut, sur une petite plaque de bois sombre, collé à la face arrière de sa case ; hitbox fine contre le mur.
  - `girouette_fer_a_cheval` (sorte `deco`) : l'épi de `girouette.bbmodel` (tige, boule, croix des points cardinaux) surmonté du même fer, redressé ; hitbox d'une tige.
- Circuit du kit (`art/cite-kit/gen_kit.py`, doc générée) :
  - les deux entrées dans `kit_models.py` (sorte, métal, hitbox, nom en jeu : « Enseigne d'écurie », « Girouette au fer à cheval ») ;
  - un script `art/cite-kit/blockbench-scripts/build*.js` qui construit le fer une fois et le réutilise dans les deux modèles ;
  - `KB.make(...)`, qui exporte les modèles, les textures et les `.bbmodel` ;
  - puis `gen_kit.py`, qui régénère `kit.json`, les blockstates, les loot tables et les langues.
- `KitTests` (GameTest) couvre déjà les blocs du kit.

## 6. Fichiers touchés

| Zone | Fichiers |
|---|---|
| Plans | `mod/tools/gen_ecurie_blueprints.py`, `mod/tools/check_ecurie.py`, `resources/blueprints/interregne/interregne/ecurie/ecurie1..5.blueprint` (nouveaux), `resources/data/interregne/ecurie_ancres.json` (nouveau), `ecurie/EcurieAncres.java` (nouveau : lecture du json et transformation, sans dépendance serveur) |
| Hutte | `ecurie/hutte/EcurieHutte.java`, `EcurieHutBlock.java`, `BuildingEcurie.java` (nouveaux) ; `InterregneMod.java` (une ligne `register`) |
| Règles | `ecurie/Montures.java` (`niveau`, `dehors`, `apparence`, `ranger`, ferré, `onDeath` hors ligne), `ecurie/Monture.java` (`dehors`, `apparence`), `ecurie/MontureEntites.java` (inventaire et lecture de l'apparence), `ecurie/EcurieData.java` (`trouver`), `ecurie/EcurieService.java` (VILLE, portée, `etat(ville)`, place libre en ville, envois, commande de test `donner`), `ecurie/EcurieActionPayload.java` (`RANGER`), `ecurie/EcurieVille.java`, `EcurieExpositionPayload.java`, `EcurieOuvrirPayload.java` (nouveaux) |
| Ville | `colony/BuildingUnlocks.java`, `colony/UniqueHuts.java`, `client/catalogue/CatalogueIndex.java` (texte de catégorie seulement), `dev/playtest/PlaytestBot.java` |
| Client | `client/hut/EcurieBody.java` (nouveau), `client/hut/HutBodies.java`, `client/ecurie/ExpositionClient.java` et `ExpositionRendu.java` (nouveaux), `client/ecurie/Chevaux.java` (visibilité, apparence complète), `client/ecurie/BoxScreen.java` (bouton Ranger), `client/ecurie/EcurieClient.java` (cible `ville-ranger`), `client/carte/XaeroCrochet.java` et `XaeroEcurie.java` (nouveaux), `client/dev/UiScenarios.java`, `client/dev/EcurieBench.java` (nouveau) |
| Ressources | blockstate, modèles, textures, loot table, tags, `lang/fr_fr.json` et `en_us.json`, `building_info.json`, kit (`kit.json` et fichiers générés), `textures/gui/carte/ecurie.png` |
| Art | `art/ecurie/ecurie_hutte.bbmodel`, `art/cite-kit/bbmodel/enseigne_ecurie.bbmodel` et `girouette_fer_a_cheval.bbmodel`, script Blockbench, `kit_models.py` |
| Build/env | `mod/build.gradle` (compileOnly Xaero), `mod/env/mods.txt` (`client xaeros-world-map`) |
| Tests | `EcurieBlueprintTest`, `EcurieAncresTest`, `BlueprintGroundTest`, `BlueprintEntranceTest`, `BuildingUnlocksTest`, `PlacementCloseTest` (une ligne) (JUnit) ; `EcurieHutteTests`, `EcurieVilleBoxTests`, `EcurieExpositionTests` (GameTests, nouveaux) |
| Doc | `mod/docs/ecuries.md` (hutte, exposition, limite de `dehors`, Xaero, outils), `mod/docs/outils-de-test.md` (`EcurieBench`, cibles `ecurie-hutte-*`) |

**Fichiers interdits, et donc non touchés** : `CatalogueScreen.java`, `client/build/*` (sources), `SurvivalHandlerMixin.java`, `ConstructionSite.java`, `BuildCosts.java`, `PlacementOverlap.java`. Tout passe par `UniqueHuts`, `BuildingUnlocks` et le pack partagé, qu'ils lisent déjà. Seul le test `PlacementCloseTest` (dossier de tests) change d'une ligne, signalé en question.

## 7. Preuve de chaque critère de « fini »

| # | Critère | Preuve |
|---|---|---|
| 1 | 5 blueprints + enseigne + json, `pad`, checks | `python -I -X utf8 mod/tools/gen_ecurie_blueprints.py`, puis `pad_blueprints.py ecurie ecurie`, `check_blueprints.py` (OK) et `check_ecurie.py` (OK aux 5 niveaux, contrôles `ancres` et `sortie` compris). On colle les sorties dans le rapport. |
| 2 | JUnit | `./gradlew test --tests '*Ecurie*' --tests '*BlueprintGroundTest' --tests '*BlueprintEntranceTest' --tests '*BuildingUnlocksTest' --tests '*PlacementCloseTest'` (via `heavy.sh`) : tout vert. |
| 3 | Hutte enregistrée | GameTests `EcurieHutteTests` (une passe de `runGameTestServer`) : (a) l'entrée produit `BuildingEcurie`, `getMaxBuildingLevel()==5`, schéma `ecurie` ; (b) `ecurie1..5` posés par Structurize (`PlaceStructureOperation`, comme `BlueprintGroundTests`) sur terrain plat et sur pente, le terrain autour du sol reste en place et le bloc de hutte est là ; (c) `UniqueHuts.refusal(villeTémoin, EcurieHutte.BLOCK)` refuse quand la ville a déjà une écurie, avec le message au féminin ; (d) `Montures.niveau(villeTémoin)` vaut le niveau du bâtiment, et `Ecuries.places` donne 3, 4, 5, 6, 8 pour les niveaux 1 à 5. `BuildingUnlocks.rule("ecurie")` : Fondamentaux, niveau 1. **Pose réelle par le catalogue** (procédure, points 2 et 6), en jeu, client caché : catalogue ouvert, carte Écurie choisie, pose avec la baguette dans un style quelconque (PlayDriver) → capture du chantier créé et ligne de log du chantier (pas de « plan introuvable ») ; puis seconde pose → refus `UniqueHuts` (capture ou log du message). Si PlayDriver ne sait pas piloter la baguette, on le dit dans le rapport et la preuve reste au refus par `UniqueHuts` + pose par `/playtest`. L'icône est vue en jeu (critère 7). |
| 4 | Fiche hutte | UiShot `screen=block:ecurie-hutte-1,…` (cibles `ecurie-hutte-*`, après `/playtest hutte <ville> ecurie N`), aux échelles par défaut ET en `1280x720@3` : `layout` à 0 problème. Captures jointes. |
| 5 | Chevaux exposés | GameTest `EcurieExpositionTests` (3.5) : ville témoin injectée, envoi intercepté, vrai joueur de test (celui d'`ArenaSessionTests`) et le mod de chevaux (déjà en `gametest`). Après l'achat, le paquet capturé a le cheval au rang 0 et `total` = 1 ; après `partir`, le rang 0 est vide (dehors) et `total` = 1 ; après `ranger`, il revient ; après `changerStyle` puis l'ajout d'un fer, l'apparence envoyée change ; après une blessure, il est au box ; le filet n'envoie rien sans changement et renvoie tout après le retrait de la signature (déconnexion simulée) ; l'`EcurieData` d'un joueur sans cheval n'a pas d'entrée après le filet. Aucune entité `AbstractHorse` en trop dans le niveau. En jeu : captures des boxes au niveau 5 avec 8 chevaux, via la commande de test `/interregne ecurie donner <joueur> <race> [n]` (opérateur, gratuite, pour les tests). Une capture avant et après un changement d'apparence, une autre après une sortie. Compteur d'entités : ligne de log de `EcurieBench` (`level.entitiesForRendering()` dans un rayon de 32, identique avec et sans exposition). FPS : `EcurieBench` (modèle `ShaderBench` : limite relevée à 260 i/s, pose fixe dans l'allée du niveau 5, 4 mesures alternées avec et sans exposition, temps d'image moyen et 95e centile). On rapporte l'écart. |
| 6 | Repère Xaero | Capture de la carte du monde Xaero (PlayDriver ouvre la carte, ou UiShot si l'écran s'y prête), avec l'icône à la position de la hutte. Puis un démarrage du client **sans** Xaero : jar retiré de `run/client/mods` du worktree, client lancé avec **`-PskipEnvSync`** (sinon `syncEnvAuto` le remet avant `runClient`), log vérifié : `xaeroworldmap` absent de la liste des mods chargés, aucune erreur ni exception venant de `interregne` ; puis le jar est remis. |
| 7 | Captures de chaque niveau | Monde SandboxV2, `/playtest hutte <ville> ecurie N`, PlayDriver (client caché et muet) pour les vues : avant, arrière, pignon et enseigne de près (le fer à cheval doit se lire de face), allée, un box avec son cheval, grenier (niv. 2+), sellerie, forge (niv. 3+), girouette (niv. 5), carte du catalogue, fiche hutte. Un script de planches (phase de captures) assemble la planche « maquette \| jeu » par niveau dans `.claude/oneshot/hutte-ecurie/captures/`. On les regarde soi-même (mémoire `feedback-build-meticulous`). |
| 8 | Fantôme niveau max | Log de `/voisins` (ligne `ecurie` chargée), et capture PlayDriver d'un autre plan prévisualisé près de l'écurie, outil de construction en main. |
| 9 | Compilation, tests, env, `jouer` | `compileJava`, les tests de la zone (2), une passe de GameTests et `./gradlew checkEnv` (0 `PROBLÈME`) via `heavy.sh`. Puis la fusion de `jouer` dans la branche et `side-projects/mc-jouer/jouer/integrer.ps1 feature/hutte-ecurie`. |

## 8. Risques

1. **Rendu sous shaders (Iris + Solas)**. Le client de test tourne avec Solas (`iris.properties`). Des entités dessinées à `AFTER_ENTITIES`, hors de la boucle d'entités, peuvent sortir mal éclairées, sans ombre, voire invisibles sous Iris. Les captures du critère 7 le montreront, puisqu'elles se font sous Solas. Si le rendu est faux : un mixin dans la boucle d'entités de `LevelRenderer` (zone `mixin/client`), à soumettre en question avant d'y aller.
2. **« Modèle exact »**. L'inventaire de 3.3 couvre attachements, conteneur d'équipement complet et `ENDER_CHEST`. S'il manque un champ, le cheval exposé diffère du vrai, et seule la capture côte à côte le montre : la capture du critère 5 se fait avec un cheval portant fers et stabilisateur.
3. **Fuites** dans `BhEquineGait` (indexé par identifiant) si les faux chevaux ne sont pas retirés : voir le nettoyage en 4.2. Côté serveur, aucun cheval n'est reconstruit pour l'exposition (3.2), donc rien n'entre dans le `HorseTracker`.
4. **Xaero** n'a pas d'API officielle : ce sont des classes publiques internes de la 1.39.12. Une mise à jour peut les casser. D'où la séparation `XaeroCrochet` / `XaeroEcurie`, le garde `LinkageError` et un seul point d'entrée. Le jeu marche sans.
5. **Chantiers en parallèle** : `enseigne-enchanteur` touche sans doute au kit (`kit.json`, `kit_models.py`, langues), `colonie-ville` aux textes « ville » (`building_info.json`, langues), et terraformation aux fichiers interdits (et peut-être à `PlacementCloseTest`). Conflits attendus à l'intégration dans `jouer` : à résoudre en gardant les deux côtés. Les fichiers générés du kit se régénèrent par `gen_kit.py`, jamais à la main.
6. **Mesure des FPS** : un client caché est limité à 30 i/s. `EcurieBench` relève la limite comme `ShaderBench` et mesure le temps d'image, pas le nombre d'images. Sur une machine chargée par d'autres chantiers, les mesures sont alternées et répétées pour sortir la dérive.
7. **Encombrement des grands chevaux** : le Belge (1,59 × 1,95) dans un box de 4 × 3. L'espace libre devant la colonne du foin et du chaudron fait 3 × 3 (2.1). Le contrôle `ancres` de `check_ecurie.py` et la capture d'un box le montrent. On ajuste le centre de l'ancre, **jamais la forme**. Si aucun centre ne convient : question.
8. **Capture du fantôme et pose par le catalogue** : elles passent par l'outil de construction (`client/build/*`, interdit en écriture, utilisé tel quel par PlayDriver). Si PlayDriver ne sait pas le tenir, la preuve se limite au log de `/voisins` (et au refus `UniqueHuts` pour le catalogue) et on le dit.
9. **Portée de l'écran des box dans le contexte ville** : la vérification serveur (3.4) est la seule barrière contre un cheval sorti n'importe où. Un GameTest refuse `PARTIR` en contexte ville quand on est loin de la hutte, et refuse quand la case de sortie est bouchée.
10. **Pas de ville en GameTest** : traité par les points d'injection de 3.5. Ce qui reste vu seulement en jeu (Membership réel, construction MineColonies, rendu) est dit dans le rapport.
11. **`Monture.dehors`** : il doit suivre tous les chemins qui font entrer ou sortir un corps (`partir`, `sortir`, `rentrer`). Un corps disparu sans `rentrer` laisse `dehors` vrai (3.2) ; couvert par un GameTest et documenté.
12. **Décalage des rangs à la revente** (3.2) : assumé, dit dans le rapport.

## 9. Ordre de travail (tâches)
Le découpage exact (12 tâches au plus, dépendances, preuves) est rendu au workflow avec ce document. Grandes lignes :
1. Blockbench, kit : enseigne et girouette fer à cheval. Puis Blockbench : la hutte miniature (une seule tâche Blockbench à la fois).
2. Plans : générateur (enseigne, girouette, ancrages, json), checks, tests JUnit des plans et des ancrages.
3. Serveur : enregistrement de la hutte ; règles (`niveau`, `dehors`, `apparence`, ranger, ferré) ; contexte ville des box ; exposition, paquets, injection et GameTests.
4. Client, en parallèle une fois l'exposition faite : fiche hutte, rendu des chevaux exposés, repère Xaero.
5. Preuves en jeu (un seul lancement client groupé par vague de captures), planches, `checkEnv`, intégration dans `jouer` : phases communes du chantier.

## 10. Révision après critique (2026-12-21)
Toutes les critiques reçues ont été vérifiées dans le code ; aucune n'était fausse. Ce qui change :
- **Coût du filet** : l'apparence est rangée dans `Monture` et calculée quand le corps change ; le filet ne reconstruit aucun cheval (3.2, 3.3).
- **Table des signatures** : purgée à la déconnexion, au changement de dimension et à la réapparition ; le client ne vide jamais ses données au changement de dimension, seulement ses faux chevaux (3.3, 4.2).
- **Modèle exact** : inventaire du conteneur d'équipement complet, `GEAR_FLAGS` entier et `ENDER_CHEST` (3.3, 4.2).
- **Enseigne** : nouveau bloc à plat au lieu de l'enseigne à potence vue de profil (0.4, 2.1, 5.2). Une critique demandait de laisser Duncan trancher : **écarté**, la fiche (réponse 4) demande déjà un fer à cheval modélisé dans Blockbench, et c'est la réutilisation qui s'en écartait. On le rappelle dans le rapport.
- **Ordre des rangs** : liste `RANGS` en dur, contrôlée contre `niveauPlace` (2.1).
- **Coordonnées des ancres** : origine précisée, croupe devant la colonne foin/chaudron (et non entre les deux), `sortie` dans l'emprise (z -8.5) (2.1).
- **Place libre en ville** : recherche autour de la sortie avant `partir`, refus explicite sans repli (3.4).
- **Tests** : `PlacementCloseTest` (question), `BuildingUnlocksTest` en détail (2.3) ; points d'injection pour suivre la vraie chaîne d'envoi (3.5) ; preuve de pose par le catalogue (7, critère 3) ; cibles UiShot `block:ecurie-hutte-*` (4.1, 7).
- **Xaero** : classe d'écoute sans type `xaero.*`, `XaeroEcurie` jamais abonnée (4.3) ; démarrage sans Xaero avec `-PskipEnvSync` et vérification de la liste des mods (7, critère 6).
- **Lecture seule** de `EcurieData` dans l'exposition (3.3) ; `onDeath` hors ligne (3.2) ; `total` dans le paquet (3.3, 4.1) ; limite de `dehors` documentée et testée (3.2) ; décalage des rangs à la revente assumé (3.2).
