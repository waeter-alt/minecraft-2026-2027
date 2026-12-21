# Hutte Écurie : conception

Chantier `/oneshot hutte-ecurie`, branche `feature/hutte-ecurie`. Référence : `.claude/oneshot/hutte-ecurie/fiche.md`. Ce document couvre toute la fiche : architecture, fichiers touchés, points d'extension, risques, et la preuve de chaque critère de « fini ». Il a été écrit après lecture du code (aucune tâche lourde).

## 0. Écarts entre la fiche et le code (à lire en premier)

1. **Le « ferré de frais » n'est pas codé.** La fiche le range parmi les « règles déjà codées des écuries ». Or `mod/docs/ecuries.md` (« À brancher plus tard ») le dit : ni le ferré de frais ni le changement de monture partout n'ont de code serveur. Seul l'écran des box l'affiche (`BoxScreen.bonus` : « +10 % pendant 5 min en sortant de l'écurie »), avec `Ecuries.NIVEAU_FERRE = 3` et `FERRE_MINUTES = 5`. La fiche n'exclut que le changement de monture partout.
   → **Proposition par défaut** (petite, dans `ecurie/`, réversible) : coder le ferré de frais en même temps que la hutte. C'est un modificateur de vitesse transitoire de +10 %, posé sur le cheval quand il sort en selle de l'écurie de SA ville (action `PARTIR` du contexte ville) au niveau 3 et plus, et retiré au bout de 5 min. Sinon, la fiche hutte et l'écran des box promettent un bonus qui n'existe pas. **Question posée à Duncan.**
2. **On ne peut pas « poser » (ranger) un cheval.** Duncan demande que l'affichage suive « si je prends ou pose un cheval dans l'écurie ». Aujourd'hui, un cheval ne rentre au box que dans trois cas : on en choisit un autre (`CHOISIR` / `PARTIR`), il est blessé, ou il est revendu. Le cheval actif qui est dehors ne peut pas être rangé seul.
   → **Proposition par défaut** : une action `RANGER` dans l'écran des box, seulement dans le contexte ville, pour le cheval actif qui est dehors. Elle appelle `Montures.rentrer`, et le cheval reste actif. C'est un bouton de plus, pas un écran refait. **Question posée à Duncan.**
3. **« Sorti » n'est pas un état qu'on peut lire aujourd'hui.** Le cheval actif peut très bien être au box : c'est le cas juste après l'achat, puisque `acheter` le rend actif sans le faire sortir. Et un cheval sorti dans un chunk déchargé est introuvable par `Montures.trouver`. Il faut donc un indicateur sur la monture (voir 3.2). Ce n'est pas une contradiction, mais une donnée à ajouter.

Rien d'autre dans la fiche n'est impossible. La forme validée ne bouge pas : l'enseigne et la girouette se posent sur des cases libres ou à la place du paratonnerre, et les ancrages ne sont que des données.

## 1. Vue d'ensemble

```
gen_ecurie_blueprints.py ──► ecurie1..5.blueprint (+ enseigne, girouette fer à cheval)
        │                    └► pad_blueprints.py ► check_blueprints.py / check_ecurie.py (+ contrôle des ancrages)
        └──────────────────► data/interregne/ecurie_ancres.json (8 rangs + point de sortie, relatifs à la hutte)

Serveur                                         Client (chaque joueur, pour SES chevaux)
 EcurieHutte (enregistrement bloc + bâtiment)    EcurieHutBody (fiche hutte) ─► bouton « Ouvrir les box »
 BuildingEcurie (5 niveaux)                      ExpositionClient (rendu des chevaux dans les boxes,
 Montures.niveauEcurie = niveau de la hutte          RenderLevelStageEvent, faux chevaux hors du monde)
 EcurieVille : calcule l'exposition ──paquet──►  cache d'exposition ──► XaeroEcurie (repère sur la carte, si Xaero)
   (ancres en coordonnées monde + chevaux par rang)
 EcurieService : contexte ville des box (VILLE), RANGER, ferré de frais
```

Principes :
- **Une seule source pour les ancrages** : le générateur écrit `ecurie_ancres.json`. Le serveur le lit, applique la rotation et le miroir de la hutte posée (`RotationMirror`), puis envoie des coordonnées monde. Le client ne lit aucun fichier de plan.
- **Aucune entité** : le serveur n'envoie que des données (race et apparence). Le client dessine des `AbstractHorse` créés par `MontureEntites.creer(mc.level, race)`, jamais ajoutés au niveau, comme les aperçus des écrans (`client/ecurie/Chevaux`).
- **Par joueur** : chaque membre ne reçoit que ses propres chevaux, et rien sur une autre ville. Un visiteur ne reçoit rien et voit donc des boxes vides (décision de la fiche).

## 2. Blueprints, enseigne, girouette, ancrages (critères 1, 2, 8)

### 2.1 Générateur (`mod/tools/gen_ecurie_blueprints.py`)
- **Enseigne** : `interregne:enseigne_fer_a_cheval` existe déjà. C'est un bloc du kit de la cité, modélisé dans Blockbench (`art/cite-kit/bbmodel/enseigne_fer_a_cheval.bbmodel`, sorte `facing`, dos contre le mur). On le réutilise, sans nouveau modèle. Il se pose sur le pignon avant, au-dessus de la bande de linteau et sous la fenêtre du pignon : `(0, 8, -9)`, `facing=north`, accroché au mur du pignon en `z=-8`. La case est sur la rangée de parvis, au-dessus du sol : rien ne dépasse devant le bord avant (`assert_front`), et elle reste hors du gabarit du cavalier (porte de 4 de haut, linteau en y 5). Elle est posée aux 5 niveaux. Si le rendu montre un conflit avec les poutres de levage du niveau 2+ (en x ±4, donc loin de x 0), on la descend en y 7 : c'est la même case du pignon, aucune forme ne bouge.
- **Girouette** : un nouveau bloc du kit, `girouette_fer_a_cheval` (sorte `deco`). C'est un épi de girouette surmonté du fer à cheval de l'enseigne : même dessin, à plat, sur une tige, dans la palette dorée de `girouette`. Il remplace le `lightning_rod` du lanternon (`cupola()`, `(0, ridge+7, -2)`), au niveau 5 seulement. Il suit le circuit du kit (section 5.2).
- **Ancrages** : le générateur calcule un ancrage par box nommé et écrit `mod/src/main/resources/data/interregne/ecurie_ancres.json` (sortie par défaut, comme `mine_pile.json`) :
  ```json
  {"rangs": [{"rang": 0, "box": "A_ouest", "x": -4.6, "y": 0.0625, "z": -5.5, "lacet": -90}, ...],
   "sortie": {"x": 0.5, "y": 0, "z": -9.5, "lacet": 180}}
  ```
  Coordonnées relatives au bloc de la hutte, en blocs (y = pieds du cheval, sur la paille). Lacet Minecraft : 0 = sud, 90 = ouest, 180 = nord, -90 = est.
  - Ordre des rangs : **A_ouest, A_est, B_ouest, B_est, B5, B6, B7, B8**, soit `RANGS = [...]` dans le générateur. Ce sont les noms de `BARN_BOXES` puis de `ROW_BAYS` hors forge. L'ordre suit `Ecuries.PLACE` : rangs 0 à 2 dès le niveau 1, le rang 3 au niveau 2 (au niveau 1, B_est est la réserve), puis 4, 5, 6 et 7. C'est le même ordre que les places de `BoxScreen` (index de `ecurie.montures`).
  - Boxes de la grange : la tête vers l'allée (est → lacet 90, ouest → lacet -90). Le centre est décalé vers l'allée pour que la croupe passe entre le foin et le chaudron, qui occupent les deux coins du fond.
  - Boxes de la rangée du fond : la tête vers la porte et la cour (lacet 180).
  - `sortie` : le parvis devant la porte, face à la rue. C'est là que « Partir en selle » fait sortir le cheval dans le contexte ville.
- Le json ne dépend pas du niveau : la hutte est au même endroit dans les 5 plans (`pad_blueprints.py`), et un rang n'existe qu'à partir de `Ecuries.niveauPlace(rang)`.
- Ordre d'exécution : `gen_ecurie_blueprints.py` → `pad_blueprints.py ecurie ecurie` → `check_blueprints.py` → `check_ecurie.py`.

### 2.2 Vérifications Python
- `check_ecurie.py` :
  - **support** : l'enseigne `facing` est tenue par le bloc derrière elle, comme une bannière murale ; la girouette par le bloc dessous. On ajoute les deux identifiants à `PARTIAL`.
  - **nouveau contrôle `ancres`** : chaque rang a un ancrage. Son empreinte de cheval (Belge, le plus grand : 1,59 de large ; longueur de modèle prise à 2,4) est entièrement dans les cases du box au niveau où il apparaît. Elle ne touche ni le foin, ni le chaudron, ni une cloison, et le sol sous elle est de la paille.
- `check_blueprints.py` : inchangé, il doit répondre OK.

### 2.3 JUnit (`mod/src/test/java/...`)
- `EcurieBlueprintTest` (sur le modèle de `MineBlueprintTest` / `RelaisBlueprintTest`) : une seule hutte à l'ancre, même taille à tous les niveaux, même ancre, de plus en plus de blocs.
- `BlueprintGroundTest` et `BlueprintEntranceTest` : `"ecurie/ecurie"` ajouté à `PACKS`.
- `EcurieAncresTest` :
  - 8 ancres, rangs 0 à 7 dans l'ordre des noms ;
  - pour chaque rang, dans `ecurie<n>` avec n = max(1, `niveauPlace`), la case sous l'ancre est un tapis jaune (paille de box) et appartient au bon box ;
  - la transformation ancre → monde (`EcurieAncres.monde`) donne, pour les 8 `RotationMirror`, la même chose que `RotationMirror.applyToPos` sur des points entiers. Le lacet tourne comme le vecteur de direction.
- `BuildingUnlocksTest` : le total passe de 51 à 52, plus une au niveau 1.

### 2.4 Fantôme du niveau max (critère 8)
`getMaxBuildingLevel() == 5` et des chemins `ecurie/ecurie1..5.blueprint` dans le pack partagé, ce qui est automatique. Preuve : `/voisins` en jeu (log : ligne `ecurie` « chargé … en … ms »), puis une capture du fantôme du niveau 5 à côté d'un autre plan, outil de construction en main (PlayDriver).

## 3. Serveur

### 3.1 Enregistrement de la hutte (critère 3)
Nouveau paquet `fr.kodistan.interregne.ecurie.hutte` (ou à plat dans `ecurie/`), calqué sur `economy/mine` et `RegionalBanks` (pas de citoyen, pas de job) :
- `EcurieHutte` : `DeferredRegister` du bloc `interregne:ecurie`, de son `ItemBlockHut` et du `BuildingEntry` ; `BlockEntityTypeAddBlocksEvent` (comme `MineCouronnes.addHutToBuildingEntity`). Appel de `register(modEventBus)` dans `InterregneMod`.
- `EcurieHutBlock extends AbstractBlockHut` : `getHutName() = "blockhutecurie"`.
- `BuildingEcurie extends AbstractBuilding` : `getSchematicName() = "ecurie"`, `getMaxBuildingLevel() = 5`, et une `View` vide.
- Ressources :
  - `blockstates/ecurie.json` (4 `facing`, comme `mine_couronnes`), `models/block/ecurie.json` et `models/item/ecurie.json`, exportés de Blockbench (section 5.1) ;
  - `loot_table/blocks/ecurie.json` et le tag `mineable/axe` ;
  - les langues (`block.`, `item.`, `com.interregne.building.ecurie[.desc]`) ;
  - l'entrée `"ecurie"` de `building_info.json` : « Écurie », au tutoiement, avec « ville », sans lore (par exemple « Tes chevaux y ont chacun leur box. Plus de places et un repos plus court à chaque niveau. Une seule par ville. »).
- `BuildingUnlocks` : `add(Group.FUNDAMENTALS, 1, true, "ecurie")`. La description de la catégorie Fondamentaux (`CatalogueIndex`) peut citer l'écurie. `CatalogueIndex` lit les plans tout seul : aucun code de carte à écrire.
- `UniqueHuts` : `LABELS.put("ecurie", "écurie")`, et `message()` traite « écurie » au féminin (« Une ville n'a qu'une écurie : celle de … »). Le refus à la pose (`SurvivalHandlerMixin`), la carte grisée du catalogue et `PlacementCheck` en découlent **sans toucher à ces fichiers**, qui sont réservés au chantier terraformation.
- Prix : il n'y a rien à décider. La règle commune `BuildCosts.forLevel(id, niveau)` (`COST_PER_LEVEL × niveau`) s'applique d'office, comme aux autres huttes. On le dira dans le rapport.
- `/playtest hutte <colonie> ecurie <niveau>` (`PlaytestBot`) : on ajoute un cas `ecurie` qui **construit** la hutte niveau après niveau (comme le chemin `ferme`, par le chantier instantané en créatif), pour les captures.

### 3.2 Niveau de l'écurie et état « dehors »
- `Montures.niveauEcurie(player)` devient `niveau(Membership.colonyOf(...))`, avec `public static int niveau(@Nullable IColony)` qui renvoie le plus haut niveau construit parmi les bâtiments `ecurie` de la ville (0 sans ville ou sans écurie). Effets d'office : `Ecuries.places` limite l'achat, `Ecuries.repos` règle le repos après une blessure, et les écrans de la cité montent aussi (« les mêmes chevaux dans toutes les écuries »).
- Un doublon (vieux monde, commande de test) : on prend le niveau le plus haut et on expose dans celui-là. Les autres reçoivent le message de `UniqueHuts` (procédure, point 5).
- `Monture.dehors` (sauvegardé) passe à **vrai** après un `addFreshEntity` réussi (`partir` et `sortir`), et à **faux** dans `rentrer`. Invariant : toute copie plus ancienne est déjà refusée par la génération, donc `dehors` dit exactement si le corps qui compte est dans le monde, chargé ou non. Pas de compatibilité avec les vieilles sauvegardes (règle du projet).
- Règle d'exposition : le cheval du rang i est dans son box **si et seulement si** i < places(niveau) et la monture n'est pas `dehors`. Le cheval actif sorti n'y est donc pas. Un cheval au repos y est, et y reste, puisque `rentrer` est appelé à la blessure.

### 3.3 Données envoyées : `EcurieVille` + `EcurieExpositionPayload` (critère 5)
- `EcurieVille.exposition(ServerPlayer)` renvoie `Optional<Exposition>` (vide sans ville, sans écurie construite ou hors du mod de chevaux). `Exposition` contient :
  - la dimension, la position du bloc de hutte et le niveau ;
  - les armes de la ville (bannière portée) ;
  - une liste de `Box(rang, x, y, z, lacet, Optional<Apparence>)` en coordonnées monde.
- `Apparence` = race + `Style` + **les attributs visuels de Better Horses hors `Style`**. Le rendu doit être le « modèle exact » : l'implémentation commence par lister ce que lisent le rendu et le modèle de Better Horses 2.1.8. Les attachements `GENDER`, `BREED`, `SPECIES` et `BREED_MIXED` existent, à côté de ceux que `Chevaux.habiller` pose déjà. Chaque champ visuel est lu dans `Monture.corps` par `MontureEntites` (seul code qui touche au mod de chevaux), puis appliqué côté client.
- Fonction pure, testable sans ville : `EcurieVille.parRang(EcurieData.Ecurie, int places)` donne `List<Optional<Apparence>>`.
- **Envoi** :
  1. tout de suite après chaque action qui change l'état : `EcurieService.onAction` (achat, choisir, partir, style, soin, revente, ranger), `Montures.appeler` (sifflet), `onDeath` (blessure) ;
  2. un filet de sécurité toutes les 10 ticks par joueur connecté. L'exposition est recalculée, et envoyée seulement si sa signature (hash) a changé. Cela couvre la hutte construite, améliorée, déplacée ou démolie, l'entrée ou la sortie d'une ville, le changement d'apparence à la main d'un cheval rentré depuis, et la connexion.
  Le calcul est léger : une ville, ses bâtiments, au plus 8 chevaux, et aucune recherche d'entité grâce à `dehors`.
- Côté client, ce paquet remplit un cache unique (`ExpositionClient`) qui sert au rendu et au repère Xaero.

### 3.4 Écran des box dans le contexte ville (critère 4)
- Nouveau paquet client → serveur `EcurieOuvrirPayload(BlockPos hutte)`. Le serveur vérifie trois choses : le joueur est membre de la ville de cette hutte, la hutte est une écurie de niveau ≥ 1, et il est **à portée** (dans l'emprise du bâtiment, gonflée de 4 blocs). Il répond alors `EcurieService.envoyer(..., Ecran.BOX, EcurieService.VILLE, ...)` avec `Contexte.ville = true` et `niveau` = celui de la hutte. `etat()` prend `ville` en paramètre (aujourd'hui `false` en dur).
- `EcurieService.VILLE` est un identifiant sentinelle (négatif, jamais une entité). Dans `onAction`, quand `entity == VILLE`, on remplace la vérification du vendeur par la même vérification de portée, avec les actions `PARTIR`, `CHOISIR`, `STYLE`, `SOIGNER` et `RANGER`. `ACHETER` et `REVENDRE` restent refusés : la revente est déjà cachée dans le contexte ville. `PARTIR` place le cheval au point `sortie` de la hutte, tourné vers la rue.
- Pourquoi la portée : depuis le hub de la ville, la fiche s'ouvre de loin. Sans portée, « Partir en selle » ferait apparaître un cheval n'importe où, en contournant les refus du sifflet (arène, assaut). Loin de l'écurie, le bouton de la fiche est grisé, avec l'infobulle « Approche-toi de ton écurie ».
- **Ferré de frais** (si Duncan dit oui, voir 0.1) : `PARTIR` dans le contexte ville au niveau ≥ 3 pose un `AttributeModifier` transitoire de vitesse (+10 %, identifiant fixe) sur le cheval, avec l'heure de fin dans ses données persistantes. Un tick serveur (ou `onJoin`) le retire après `FERRE_MINUTES`. `photographier` ne le garde pas.
- **Ranger** (si Duncan dit oui, voir 0.2) : `Montures.ranger(player)` appelle `rentrer(server, active)` quand il est `dehors` et n'est pas attelé. Le bouton n'apparaît dans `BoxScreen` que dans le contexte ville, sur le cheval actif dehors.

## 4. Client

### 4.1 Fiche hutte (critère 4)
- `client/hut/EcurieBody implements HutBody`, enregistré dans `HutBodies` (`case "ecurie"`). On utilise les blocs de `BodyKit` (carte héros, bouton principal, montants), jamais un écran à part.
  - Carte : « Tes chevaux : n / places » (lu dans le cache d'exposition).
  - Trois tuiles reprises de `BoxScreen.bonus` : places, repos (en minutes), ferré de frais (grisé avec « niv. 3 » en dessous).
  - Bouton principal « Ouvrir les box » (grisé si loin, voir 3.4).
- `upgradeGains(building, cible)` : « 4 places », « Repos en 7 min », « Ferré de frais » au niveau 3, « 8 places » au niveau 5. Les nombres viennent de `Ecuries` : aucun nombre écrit en double.
- `UiScenarios` : `ecurie-1`, `ecurie-3`, `ecurie-5`, `ecurie-loin` (bouton grisé) et `ecurie-sans-cheval` via `ownBody(colony, "ecurie", ...)`. Les cibles `ville-*` de l'écran des box existent déjà (`EcurieClient.CAPTURES`). On y ajoute `ville-ranger` si l'action est retenue.

### 4.2 Chevaux exposés (critère 5)
- `client/ecurie/ExpositionClient` (même paquet que `Chevaux`, dont on réutilise la création et l'habillage) :
  - Cache : la dernière `Exposition` reçue, et un faux cheval par box, de clé `"box:" + rang`. On le recrée seulement si la race change, et on le rhabille si l'apparence change. Le cache est séparé de celui des écrans : `Chevaux.vider()` (fermeture d'un écran) ne touche pas les chevaux exposés, et inversement.
  - Rendu : `RenderLevelStageEvent`, étape `AFTER_ENTITIES`, avec les conditions suivantes :
    - même dimension, et distance ≤ 64 blocs ;
    - le chunk de l'ancre est chargé côté client ;
    - test de frustum (`event.getFrustum().isVisible(aabb)`).
    Pour chaque box occupé, `horse.setPos(ancre)`, les rotations du corps et de la tête au lacet, `tickCount` sur le temps de jeu (respiration), aucune allure. La lumière vient de `LevelRenderer.getLightColor(level, pos)`, et le dessin passe par `EntityRenderDispatcher.render` en coordonnées relatives à la caméra, ombre au sol comprise.
  - Nom : il s'affiche comme sur un vrai cheval nommé, quand le réticule le vise. Rayon caméra contre la boîte du cheval, plus proche que `mc.hitResult` et à moins de 5 blocs ; `setCustomNameVisible` est vrai pour cette image seulement.
  - Nettoyage : à la déconnexion, au changement de dimension et quand la race change, on appelle `BhEquineGait.remove(id)` (l'état d'allure de Better Horses est indexé par l'identifiant d'entité). Les identifiants négatifs sont tirés du même compteur que `Chevaux`.
  - Interrupteur de développement `ExpositionClient.actif`, pour la mesure avant/après.
- `Chevaux.habiller` passe de `private` à la visibilité du paquet, et on lui ajoute l'application des attributs visuels hors `Style` (3.3). La modification est minimale.

### 4.3 Repère Xaero (critère 6)
- Dépendance : `compileOnly "maven.modrinth:xaeros-world-map:3WghnUq9"` (la version 1.39.12, celle de `launcher/pack/mods/xaeros-world-map.pw.toml`), et la ligne `client xaeros-world-map` dans `mod/env/mods.txt` (règle du CLAUDE.md).
- `client/carte/XaeroEcurie` n'est chargé que si `ModList.get().isLoaded("xaeroworldmap")`. Aucune autre classe ne référence `xaero.*`, et l'appel est entouré d'un `catch (LinkageError | RuntimeException)` qui écrit une ligne d'avertissement.
- API, vue dans le jar :
  - `xaero.map.WorldMap.mapElementRenderHandler` (statique public, créé pendant l'initialisation client de Xaero) ;
  - `MapElementRenderHandler.add(ElementRenderer)` (public) ;
  - les classes abstraites publiques `ElementRenderer`, `ElementReader` et `ElementRenderProvider`.
  **Pas de mixin.** On s'inscrit à la première ouverture de la carte de Xaero, ou au premier tick client où le gestionnaire n'est plus nul, pour ne pas dépendre de l'ordre d'initialisation des mods.
- Un seul élément : l'écurie de SA ville, lue dans le cache d'exposition, montrée si la dimension de la carte est la bonne. L'icône est une image 16×16 de l'écurie miniature (`textures/gui/carte/ecurie.png`, rendue depuis le modèle Blockbench). Au survol : « Écurie de ta ville · niv. N ».
- `PlayerTrackerSystemManager` (piste vue au cadrage) ne sert pas : il est fait pour des joueurs suivis.

## 5. Modèles Blockbench (critère 3 et section 2.1)
Blockbench passe par le MCP (mémoire `blockbench-mcp-setup`). **S'il ne répond pas : question immédiate, aucun repli par script.**

### 5.1 Bloc de la hutte = écurie miniature
- Source : `art/ecurie/ecurie_hutte.bbmodel`, sur le modèle de `art/mine_couronnes/mine_couronnes.bbmodel`. C'est une petite grange à pignon dans les matériaux de la maquette : sapin, colombages, soubassement de pierre, toit de bardeaux rouges, porte de grange ouverte, et un minuscule fer à cheval sur le pignon. Elle tient dans un bloc, posée sur le comptoir.
- Export Java Block/Item : `models/block/ecurie.json` et ses textures `textures/block/ecurie*.png`. L'item hérite du bloc. Affichages main, sol, GUI et cadre réglés dans Blockbench. Le même modèle donne l'icône de la carte du catalogue (rendu de l'item) et, en capture 16×16, l'icône du repère Xaero.

### 5.2 Girouette fer à cheval (niveau 5)
- Circuit du kit (`art/cite-kit/gen_kit.py`, doc générée) :
  - l'entrée `girouette_fer_a_cheval` dans `kit_models.py` (sorte `deco`, son métal, hitbox d'une tige) ;
  - un script `art/cite-kit/blockbench-scripts/build*.js` qui part de `girouette.bbmodel` et du fer de `enseigne_fer_a_cheval.bbmodel` ;
  - `KB.make("girouette_fer_a_cheval")`, qui exporte le modèle, les textures et le `.bbmodel` ;
  - puis `gen_kit.py`, qui régénère `kit.json`, le blockstate, la loot table et les langues.
- `KitTests` (GameTest) couvre déjà les blocs du kit.

## 6. Fichiers touchés

| Zone | Fichiers |
|---|---|
| Plans | `mod/tools/gen_ecurie_blueprints.py`, `mod/tools/check_ecurie.py`, `resources/blueprints/interregne/interregne/ecurie/ecurie1..5.blueprint` (nouveaux), `resources/data/interregne/ecurie_ancres.json` (nouveau), `mod/tools/planche_ecurie.py` (nouveau, planches « maquette \| jeu ») |
| Hutte | `ecurie/hutte/EcurieHutte.java`, `EcurieHutBlock.java`, `BuildingEcurie.java` (nouveaux) ; `InterregneMod.java` (une ligne `register`) |
| Règles | `ecurie/Montures.java` (`niveau`, `dehors`, `ranger`, ferré), `ecurie/Monture.java` (`dehors`), `ecurie/EcurieService.java` (VILLE, portée, `etat(ville)`, envois, commande de test `donner`), `ecurie/EcurieActionPayload.java` (`RANGER`), `ecurie/MontureEntites.java` (attributs visuels), `ecurie/EcurieVille.java`, `EcurieExpositionPayload.java`, `EcurieOuvrirPayload.java`, `EcurieAncres.java` (nouveaux) |
| Ville | `colony/BuildingUnlocks.java`, `colony/UniqueHuts.java`, `client/catalogue/CatalogueIndex.java` (texte de catégorie seulement), `dev/playtest/PlaytestBot.java` |
| Client | `client/hut/EcurieBody.java` (nouveau), `client/hut/HutBodies.java`, `client/ecurie/ExpositionClient.java` (nouveau), `client/ecurie/Chevaux.java` (visibilité), `client/ecurie/BoxScreen.java` (bouton Ranger), `client/ecurie/EcurieClient.java` (cible `ville-ranger`), `client/carte/XaeroEcurie.java` (nouveau), `client/dev/UiScenarios.java`, `client/dev/EcurieBench.java` (nouveau) |
| Ressources | blockstate, modèles, textures, loot table, tags, `lang/fr_fr.json` et `en_us.json`, `building_info.json`, kit (`kit.json` et fichiers générés), `textures/gui/carte/ecurie.png` |
| Art | `art/ecurie/ecurie_hutte.bbmodel`, `art/cite-kit/bbmodel/girouette_fer_a_cheval.bbmodel`, script Blockbench, `kit_models.py` |
| Build/env | `mod/build.gradle` (compileOnly Xaero), `mod/env/mods.txt` (`client xaeros-world-map`) |
| Tests | `EcurieBlueprintTest`, `EcurieAncresTest`, `BlueprintGroundTest`, `BlueprintEntranceTest`, `BuildingUnlocksTest` (JUnit) ; `EcurieHutteTests`, `EcurieExpositionTests` (GameTests, nouveaux) |
| Doc | `mod/docs/ecuries.md` (hutte, exposition, Xaero, outils) |

**Fichiers interdits, et donc non touchés** : `CatalogueScreen.java`, `client/build/*`, `SurvivalHandlerMixin.java`, `ConstructionSite.java`, `BuildCosts.java`, `PlacementOverlap.java`. Tout passe par `UniqueHuts`, `BuildingUnlocks` et le pack partagé, qu'ils lisent déjà.

## 7. Preuve de chaque critère de « fini »

| # | Critère | Preuve |
|---|---|---|
| 1 | 5 blueprints + enseigne + json, `pad`, checks | `python -I -X utf8 mod/tools/gen_ecurie_blueprints.py`, puis `pad_blueprints.py ecurie ecurie`, `check_blueprints.py` (OK) et `check_ecurie.py` (OK aux 5 niveaux, contrôle `ancres` compris). On colle les sorties dans le rapport. |
| 2 | JUnit | `./gradlew test --tests '*Ecurie*' --tests '*BlueprintGroundTest' --tests '*BlueprintEntranceTest' --tests '*BuildingUnlocksTest'` (via `heavy.sh`) : tout vert. |
| 3 | Hutte enregistrée | GameTests `EcurieHutteTests` (une passe de `runGameTestServer`) : (a) l'entrée produit `BuildingEcurie`, `getMaxBuildingLevel()==5`, schéma `ecurie` ; (b) `ecurie1..5` posés par Structurize (`PlaceStructureOperation`, comme `BlueprintGroundTests`) sur terrain plat et sur pente, le terrain autour du sol reste en place et le bloc de hutte est là ; (c) `UniqueHuts.refusal(villeTémoin, EcurieHutte.BLOCK)` refuse quand la ville a déjà une écurie, avec le message au féminin ; (d) `Montures.niveau(villeTémoin)` vaut le niveau du bâtiment, et `Ecuries.places` donne 3, 4, 5, 6, 8 pour les niveaux 1 à 5. La ville témoin est un `Proxy` d'`IColony`, comme dans `MineTests`, avec un gestionnaire de bâtiments qui rend la carte voulue. `BuildingUnlocks.rule("ecurie")` : Fondamentaux, niveau 1. L'icône est vue en jeu (critère 7). |
| 4 | Fiche hutte | UiShot `screen=hut` avec les cibles `ecurie-*`, aux échelles par défaut ET en `1280x720@3` : `layout` à 0 problème. Captures jointes. |
| 5 | Chevaux exposés | GameTest `EcurieExpositionTests` avec un vrai joueur de test (celui d'`ArenaSessionTests`) et le mod de chevaux (déjà en `gametest`) : après l'achat, le cheval est au rang 0 ; après `partir`, le rang 0 est vide (dehors) ; après `rentrer`/`ranger`, il revient ; après `changerStyle`, l'apparence envoyée change ; après une blessure, il est au box. On teste `parRang` et la signature du paquet. Aucune entité `AbstractHorse` en trop dans le niveau. En jeu : captures des boxes au niveau 5 avec 8 chevaux, via la commande de test `/interregne ecurie donner <joueur> <race> [n]` (opérateur, gratuite, pour les tests). Une capture avant et après un changement d'apparence, une autre après une sortie. Compteur d'entités : ligne de log de `EcurieBench` (`level.entitiesForRendering()` dans un rayon de 32, identique avec et sans exposition). FPS : `EcurieBench` (modèle `ShaderBench` : limite relevée à 260 i/s, pose fixe dans l'allée du niveau 5, 4 mesures alternées avec et sans exposition, temps d'image moyen et 95e centile). On rapporte l'écart. |
| 6 | Repère Xaero | Capture de la carte du monde Xaero (PlayDriver ouvre la carte, ou UiShot si l'écran s'y prête), avec l'icône à la position de la hutte. Puis un démarrage du client **sans** le jar de Xaero (on le retire de `run/client/mods` du worktree le temps du lancement, puis on le remet) : log sans erreur ni exception venant de `interregne`. |
| 7 | Captures de chaque niveau | Monde SandboxV2, `/playtest hutte <ville> ecurie N`, PlayDriver (client caché et muet) pour les vues : avant, arrière, pignon et enseigne de près, allée, un box avec son cheval, grenier (niv. 2+), sellerie, forge (niv. 3+), girouette (niv. 5), carte du catalogue, fiche hutte. `planche_ecurie.py` assemble la planche « maquette \| jeu » par niveau dans `.claude/oneshot/hutte-ecurie/captures/`. On les regarde soi-même (mémoire `feedback-build-meticulous`). |
| 8 | Fantôme niveau max | Log de `/voisins` (ligne `ecurie` chargée), et capture PlayDriver d'un autre plan prévisualisé près de l'écurie, outil de construction en main. |
| 9 | Compilation, tests, env, `jouer` | `compileJava`, les tests de la zone (2), une passe de GameTests et `./gradlew checkEnv` (0 `PROBLÈME`) via `heavy.sh`. Puis la fusion de `jouer` dans la branche et `side-projects/mc-jouer/jouer/integrer.ps1 feature/hutte-ecurie`. |

## 8. Risques

1. **Rendu sous shaders (Iris + Solas)**. Le client de test tourne avec Solas (`iris.properties`). Des entités dessinées à `AFTER_ENTITIES`, hors de la boucle d'entités, peuvent sortir mal éclairées, sans ombre, voire invisibles sous Iris. Les captures du critère 7 le montreront, puisqu'elles se font sous Solas. Si le rendu est faux : un mixin dans la boucle d'entités de `LevelRenderer` (zone `mixin/client`), à soumettre en question avant d'y aller.
2. **« Modèle exact »**. Des attributs de Better Horses hors `Style` (sexe, mélange de races…) peuvent changer le modèle. Ils sont listés au début de l'implémentation (3.3). S'il en manque, le cheval exposé diffère du vrai, et seule la capture côte à côte le montre.
3. **Fuites** dans `BhEquineGait` (indexé par identifiant) si les faux chevaux ne sont pas retirés : voir le nettoyage en 4.2.
4. **Xaero** n'a pas d'API officielle : ce sont des classes publiques internes de la 1.39.12. Une mise à jour peut les casser. D'où le garde `LinkageError` et un seul point d'entrée. Le jeu marche sans.
5. **Chantiers en parallèle** : `enseigne-enchanteur` touche sans doute au kit (`kit.json`, `kit_models.py`, langues), `colonie-ville` aux textes « ville » (`building_info.json`, langues), et terraformation aux fichiers interdits. Conflits attendus à l'intégration dans `jouer` : à résoudre en gardant les deux côtés. Les fichiers générés du kit se régénèrent par `gen_kit.py`, jamais à la main.
6. **Mesure des FPS** : un client caché est limité à 30 i/s. `EcurieBench` relève la limite comme `ShaderBench` et mesure le temps d'image, pas le nombre d'images. Sur une machine chargée par d'autres chantiers, les mesures sont alternées et répétées pour sortir la dérive.
7. **Encombrement des grands chevaux** : le Belge (1,59 × 1,95) dans un box de 4 × 3 frôle le foin et le chaudron. Le contrôle `ancres` de `check_ecurie.py` et la capture d'un box le montrent. On ajuste le centre de l'ancre, **jamais la forme**. Si aucun centre ne convient : question.
8. **Capture du fantôme** : elle passe par l'outil de construction (`client/build/*`, interdit en écriture, utilisé tel quel par PlayDriver). Si PlayDriver ne sait pas le tenir, la preuve se limite au log de `/voisins` et on le dit.
9. **Portée de l'écran des box dans le contexte ville** : la vérification serveur (3.4) est la seule barrière contre un cheval sorti n'importe où. Un GameTest refuse `PARTIR` en contexte ville quand on est loin de la hutte.
10. **Pas de ville en GameTest** : tout ce qui demande une ville passe par des villes témoins (`Proxy`) et des fonctions pures (`niveau(IColony)`, `parRang`). La vraie chaîne (Membership, construction, mise à jour en jeu) n'est vue qu'en jeu, aux critères 5 et 7.
11. **`Monture.dehors`** : il doit suivre tous les chemins qui font entrer ou sortir un corps (`partir`, `sortir`, `rentrer`). Un chemin oublié fausse l'affichage. Les GameTests du critère 5 passent par chacun.

## 9. Ordre de travail proposé (vagues)
1. Plans : générateur (enseigne, ancrages, json), checks, puis les tests JUnit des plans et des ancrages. Seule la girouette attend son bloc : le paratonnerre reste jusqu'à la vague 2.
2. Blockbench : la hutte miniature, puis la girouette fer à cheval avec `gen_kit.py` ; on régénère les plans niveau 5.
3. Serveur : enregistrement de la hutte, unlocks, unique, `niveau`, `dehors`, VILLE et portée, `RANGER` et ferré (selon les réponses), exposition et paquets, commande `donner`, `/playtest hutte ecurie` ; les GameTests.
4. Client : `EcurieBody` et `UiScenarios`, puis `ExpositionClient`, `EcurieBench` et `XaeroEcurie`.
5. Preuves en jeu (un seul lancement client groupé par vague de captures), planches, `checkEnv`, intégration dans `jouer`.
