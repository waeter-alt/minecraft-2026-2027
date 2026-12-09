# Conception : chantier B2c « interfaces des boutiques, raretés et jetons »

Branche `feature/cite-b2c`, tirée de `feature/cite-b2b` (`107155a7`). Références : la fiche `.claude/oneshot/cite-b2c/fiche.md`, la spécification `.claude/oneshot/cite-b2/interfaces-boutiques.md` (validée par Duncan le 2026-12-08) et la maquette `.claude/oneshot/cite-b2/maquette/maquette-boutiques.html` (avec `template2.html` et `build_data.py`, qui contiennent la logique de la maquette et les règles de rareté en Python).

Ce document a été écrit après une lecture du code, sans build ni lancement du jeu. **Révisé le 2026-12-09** après deux critiques (conformité et robustesse) : chaque critique, retenue ou écartée, est listée au §18, et les sections touchées le disent.

## 0. Ce qu'il faut retenir

- **Une seule donnée de rareté**, côté commun (serveur et client) : `fr.kodistan.interregne.rarete`.
  - Une data map NeoForge `interregne:rarete` sur le registre des objets, synchronisée au client.
  - Une fonction `Raretes.of(ItemStack)` lit la data map. Pour un livre enchanté, la rareté se calcule sur la pile elle-même : une data map est indexée par objet, et tous les livres sont `minecraft:enchanted_book`.
  - Infobulle, cadre des cases et boutiques passent tous par cette fonction.
- **Les règles de rareté sont en Java** (`RareteRegles`, fonctions pures, testées en JUnit).
  - Le générateur est une commande de développement lancée dans le client, où le registre contient tous les objets du pack. Il écrit la data map et une table de relecture.
  - On ne dérive pas la liste des objets de `objets_du_pack.txt` : ce fichier ne couvre que 687 objets, sans Sophisticated Backpacks, Create, Kirri, Gacha ni `donjon`.
- **Les écrans à catalogue** (`ShopScreen`, `ServiceScreen`) partagent une nouvelle base, `client/ui/CatalogScreen` : onglets à gauche, outils, grille ou liste au centre, fiche à droite, bande de rachat.
  - `BankScreen`, `MarketScreen` et `ArcheryScreen` gardent leur base. On change leur disposition d'après la maquette.
  - Les cinq écrans partagent un bouton à prix unique, `client/ui/PriceButton`, qui remplace les trois copies actuelles de `priceButton`.
- **Le serveur doit savoir plus de choses** : acheter ou vendre N lots d'un coup, « Tout vendre », racheter ce qu'on vient de vendre, marquer une ligne comme service et lui donner un détail.
  - Ces changements portent sur les payloads `ShopActionPayload`, `ShopStatePayload`, `ServiceActionPayload` et `ServiceStatePayload`.
  - Le serveur continue de tout revérifier.
- **Les jetons** : `interregne:jeton` est un objet simple, et surtout pas un `CoinItem` (le Wallet ne doit pas le compter). Il est modélisé dans Blockbench.
  - Le croupier vend et rachète les jetons au pair grâce au catalogue ordinaire.
  - La logique « Couronnes simples » de `ChangeurBehaviour` disparaît.
  - L'Hôtel des Ventes refuse les jetons.
- **Le critère 7 (forgeron) est déjà fait dans le code** (commit `1a9724ba`), et le GameTest `ServicesTests.onlyOneSmith` le garde.
  - En lisant le code, on trouve une **autre double clé** : `banquier`, enregistrée par `cite/boutiques/Banquier` **et** par `cite/centre/Banquier`.
  - La preuve proposée est générale : `ShopBehaviour.register` garde les doublons, et un test refuse toute clé enregistrée deux fois.

## 1. État de départ (lu dans le code)

| Sujet | Où | État |
|---|---|---|
| Boutique | `client/cite/ShopScreen` (398 l.) sur `PageScreen` | Une ligne par offre, des puces de catégorie, une recherche dès 9 lignes, un onglet Revendre, le prix dans le bouton. Un clic = 1 lot. |
| HdV | `client/cite/ServiceScreen` (241 l.) | Onglets Acheter et « Vendre à l'Empire », une ligne par pile du sac (`SELL_SLOT`). |
| Banque | `client/blocks/BankScreen` sur `CounterScreen` | Un bandeau avec le solde, « Déposer mes … », un panneau Retirer avec saisie et montants (10/100/1 000/10 000). |
| Marché | `client/blocks/MarketScreen` sur `CounterScreen` | Un bandeau « TRÉSOR + BOURSE … N caisses à vendre sur toi · Maj : par 4 », puis une ligne par caisse. |
| Tir | `client/cite/ArcheryScreen` sur `GameScreen` | Une seule colonne : Jouer, texte, puces, Équipement, classement. |
| Serveur boutique | `cite/shop/ShopService`, `ShopActionPayload(entity, action, index)` | `BUY` et `SELL` une fois. Pas de quantité, pas de « Tout vendre », pas de rachat récent. |
| Serveur HdV | `cite/services/Services`, `AuctionHouse`, `Appraisal` | `BUY_LOT`, `SELL_SLOT`. `Appraisal.refusal` refuse les `CoinItem`. |
| Croupier | `cite/jeux/ChangeurBehaviour` et `cite_shops/croupier.json` (écrit par `gen_boutiques.py::croupier()`) | Vend et rachète des `interregne:couronne`. Le paiement épargne les Couronnes simples. |
| Kirri | `mod/env/config/kirriscasino.json` | `currency`, `acceptedMaterials` et `slotMaterial` valent `interregne:couronne`. `launcher/pack/config/kirriscasino.json` n'existe pas (seuls `fancymenu/` et `fml.toml` y sont). |
| Légendaires | `tools/gen_boutiques.py` l. 117-123 (21 lignes d'armurier), 144, 158 et 164 (4 lignes de mage) | Ce sont des `rare(…, stock=1, reappro=240)`, présents dans `armurier.json` (21) et `mage.json` (4). |
| Rareté | aucune | Il n'y a ni data map, ni `RegisterItemDecorationsEvent`. Le seul `ItemTooltipEvent` est `client/DamagedGearTooltip` (nom en rouge pour un objet abîmé). |
| Objets de donjon | mod séparé `donjon` (`atelier/exports/donjon-4.10.2.jar`, ligne `both local:` de `env/mods.txt`) | Les identifiants sont `donjon:grappin`, `donjon:paravoile` et `donjon:cape_lestee`. |
| Traductions | jars de `run/client/mods` et `libs/` | Les jars synchronisés de `cite-b2a` donnent 34 objets vendus sans clé `fr_fr` chez `elemental_wizards_rpg` et 1 chez `sophisticatedbackpacks` (`copper_backpack`). Les 48 de `minecolonies` apparaissent seulement parce que son jar est dans `libs/` et non dans `run/client/mods` : le test devra lire les deux. |
| Forgeron | `SudShops.SMITH` | Une seule clé depuis `1a9724ba` ; le GameTest `onlyOneSmith` existe. |
| UiShot | `client/dev/UiScenarios` | Des cibles existent déjà : `boutique[:vendeur]`, `services`, `tir`, `block:bank` et `block:market`. Il manque `inventaire`, `conteneur` et `casino`. |

Le worktree n'a pas encore de `run/client/mods` : le premier passage lourd est `./gradlew syncEnv`. C'est la tâche T0 du découpage (§15), dont dépendent `captureConfig`, `TraductionsBoutiquesTest` et le générateur de raretés.

## 2. Architecture d'ensemble

```
commun (serveur + client)
  rarete/Rarete            enum COMMUN, PEU_COMMUN, RARE, EPIQUE, LEGENDAIRE (+ id, libellé, 3 couleurs, CODEC)
  rarete/RareteRegles      règles pures (id, prix unitaire, équipement ?, enchantements) -> Rarete + règle appliquée
  rarete/Raretes           DATA_MAP (RegisterDataMapTypesEvent, synced) ; of(ItemStack) ; livre -> RareteRegles.livre(...)
  rarete/RaretesCommande   /interregne raretes generer  (dev, hors production) -> data map + table
  cite/jeux/Jetons         DeferredItem JETON (Item simple, onglet « Cité impériale »)
  cite/shop/*              payloads enrichis (quantité, service, détail, vendeur), RecentSales (rachat récent)
  cite/services/*          SELL_ALL, BUY_BACK_RECENT ; Appraisal refuse le jeton

client
  rarete/RareteTooltip     ItemTooltipEvent : nom en couleur + ligne « Rareté : … »
  rarete/RareteDecorator   IItemDecorator enregistré pour tous les objets : cadre 1 px (+ scintillement légendaire)
  ui/PriceButton           bouton à prix commun aux 5 écrans
  ui/CatalogScreen         base des écrans à catalogue (onglets / outils / grille-liste / fiche / rachat)
  ui/ItemSheet             fiche d'article : piédestal, étiquette de rareté, infobulle réelle, écart avec l'équipement
  cite/ShopScreen          sur CatalogScreen
  cite/ServiceScreen       sur CatalogScreen (HdV)
  blocks/BankScreen, blocks/MarketScreen, cite/ArcheryScreen : nouvelles dispositions
```

**Pourquoi une base nouvelle plutôt que `PageScreen`** : `PageScreen.renderContent` est `final`, et il ne gère qu'une colonne avec un haut fixe. La boutique a besoin de trois régions : les onglets, le centre (qui défile) et la fiche, chacune avec son découpage. `CatalogScreen` étend donc `ParchmentScreen` et reprend le même mécanisme de clics et de survol qu'elle (la liste `hits`, les `slots`, `hint`, le découpage du défilement). Ce sont environ 60 lignes de plomberie copiées, ce qui vaut mieux qu'un remaniement de `PageScreen`, utilisé par une vingtaine d'écrans hors périmètre.

## 3. Noms fixés (à ne pas changer en route)

| Chose | Nom |
|---|---|
| Paquet | `fr.kodistan.interregne.rarete` (commun) et `fr.kodistan.interregne.client.rarete` |
| Data map | `interregne:rarete`, fichier `src/main/resources/data/interregne/data_maps/item/rarete.json` |
| Valeurs | `"commun"`, `"peu_commun"`, `"rare"`, `"epique"`, `"legendaire"` |
| Corrections à la main | `mod/tools/raretes/corrections.json` (`{"id": "rareté", …}`), lu par le générateur, et qui gagne toujours sur les règles |
| Table de relecture | `mod/docs/raretes/table.tsv` (id, mod, rareté, règle, prix, douteux) et `mod/docs/raretes/resume.txt` (comptes par mod et par rareté, puis la liste des « douteux ») |
| Jeton | `interregne:jeton` ; `art/jeton.bbmodel` ; `assets/interregne/models/item/jeton.json` ; `textures/item/jeton.png` ; FR « Jeton de casino » |
| Surcharges de langue | `src/main/resources/assets/<ns>/lang/fr_fr.json` (par exemple `assets/elemental_wizards_rpg/lang/fr_fr.json`) |
| Cibles UiShot nouvelles | `inventaire`, `conteneur`, `casino`, et les variantes `-s2/-s3/-s4` qu'on obtient par `sizes=` (et non par des noms) |

Couleurs (spécification §4, à recopier telles quelles dans `Rarete`) :

| Rareté | Cadre | Nom sur parchemin | Nom dans l'infobulle |
|---|---|---|---|
| commun | aucun | `#4A2A10` | `#FFFFFF` |
| peu_commun | `#3FBF3F` | `#1F7A12` | `#55FF55` |
| rare | `#3D8BFF` | `#1356B8` | `#5AA2FF` |
| epique | `#B35CFF` | `#7A2AB8` | `#C77DFF` |
| legendaire | `#FFB31A`, qui scintille | `#A86F00` | `#FFAA00` |

## 4. Raretés (critère 5)

### 4.1 Le type de données

- `Rarete` est une enum avec un `Codec` construit sur `StringRepresentable` (les valeurs ci-dessus).
- `Raretes.DATA_MAP = DataMapType.builder(id("rarete"), Registries.ITEM, Rarete.CODEC).synced(Rarete.CODEC, false).build()`, enregistrée sur `RegisterDataMapTypesEvent` (bus du mod).
  - `synced` : le client en a besoin pour l'infobulle et les cadres.
  - `mandatory=false` : un client sans le mod n'est pas en cause ici, mais cela évite qu'une connexion échoue pour une donnée cosmétique.
- `Raretes.of(ItemStack)` :
  1. pile vide : COMMUN ;
  2. `STORED_ENCHANTMENTS` non vide : `RareteRegles.livre(...)`, appelé pour chaque enchantement de la pile, dont on garde le maximum ;
  3. sinon : `stack.getItemHolder().getData(DATA_MAP)`, ou COMMUN si absent.
  - Une correction manuelle du livre reste possible : si la data map donne une valeur explicite pour `minecraft:enchanted_book`, elle n'est **pas** utilisée pour les livres qui portent des enchantements (règle de la spécification).

### 4.2 Les règles (`RareteRegles`, pur Java)

Elles reprennent `build_data.py::tier/rarity` avec deux corrections, notées dans la table.

1. **Corrections à la main** d'abord (`corrections.json`). On y met dès le départ : `donjon:grappin`, `donjon:paravoile` et `donjon:cape_lestee` en `legendaire` (décision de Duncan).
2. **Mots-clés de matériau**, appliqués au chemin de l'identifiant. Pour un objet vanilla, le chemin doit **commencer** par le mot-clé ; pour un objet de mod, il doit le **contenir**, comme dans la maquette.
   - `aether`, `aeternium` : légendaire ;
   - `netherite` : épique ;
   - `diamond`, `ruby`, et les tenues de rang 2 `berserker`, `assassin`, `crusader`, `ranger`, `prior`, `arcane`, `fire_robe`, `frost`, `royal` : rare ;
   - `iron`, `golden`, `gold_`, et les tenues de rang 1 `warrior`, `rogue`, `paladin_armor`, `archer_armor`, `wizard_robe`, `priest_robe` : peu commun.
   - **Correction 1** : le mot-clé ne tranche seul que pour l'**équipement**, c'est-à-dire un objet qui s'abîme (`MAX_DAMAGE > 0`) ou qui porte des `ATTRIBUTE_MODIFIERS` non vides, et pour le **matériau lui-même** (lingot, gemme, pépite, bloc de ce matériau : `diamond`, `iron_ingot`, `netherite_ingot`, `gold_block`…). Ailleurs (`iron_bars`, `iron_door`, `golden_carrot`, `diamond_horse_armor`…), la règle s'applique quand même, mais la ligne est marquée **douteuse** dans la table. Sans cette correction, la maquette classerait `minecraft:iron_bars` en peu commun.
3. **Prix** : on prend le prix unitaire le plus bas parmi les offres de `cite_shops/*` (`prix / quantité`). Rare dès 1 500, peu commun dès 400, commun en dessous.
   - Un objet qui n'est vendu nulle part est commun.
   - **Correction 2** : on ne se sert pas du prix de rachat de l'HdV (la spécification ne le demande pas).
4. **Livres** (`livre(enchantement, niveau, niveauMax)`) :
   - les enchantements trésor de la liste de la spécification (`mending`, `infinity`, `silk_touch`, `swift_sneak`, `soul_speed`, `frost_walker`) sont épiques ;
   - `niveau == max && max >= 3` : épique ;
   - `niveau >= max - 1` : rare ;
   - sinon : peu commun.
   - Le niveau maximum vient du registre (`Enchantment.getMaxLevel()`), pas de la table codée en dur de la maquette, pour que les enchantements de mods soient couverts.
5. **Objets propres au projet, mods `interregne` et `donjon`** : on applique la règle, et **toutes** les lignes sont marquées « à classer avec Duncan » (décision réservée). Cela vaut aussi pour les autres objets de `donjon` (ancrage, banc, casier, cadran, bouches, clés, œufs d'apparition…). Seuls `donjon:grappin`, `donjon:paravoile` et `donjon:cape_lestee` sont tranchés (légendaires). `resume.txt` liste toutes ces lignes « à classer » à part. *(Révision, critique n° 18.)*

La fonction renvoie `(Rarete, String regle)`, pour que la table dise pourquoi chaque objet a sa rareté.

### 4.3 Le générateur

- `/interregne raretes generer`, enregistré seulement hors production (`!FMLEnvironment.production`, comme les autres outils de dev), et lancé dans le **client** : le serveur intégré y voit tous les objets du pack, mods côté client compris. On le déclenche par UiShot (`commands=interregne raretes generer` et `screen=none`), ce qui ne demande aucune nouvelle mécanique de lancement.
- La commande parcourt `BuiltInRegistries.ITEM` et lit les catalogues avec `ShopCatalogs`, déjà chargés côté serveur.
- Elle écrit dans `<gameDir>/../../src/main/resources/data/interregne/data_maps/item/rarete.json` (le `gameDirectory` vaut `mod/run/client`) et dans `../../docs/raretes/`.
- *(Révision, critique n° 11.)* **Seules les entrées non communes sont écrites** dans la data map : une entrée absente vaut COMMUN, et des milliers d'entrées communes alourdiraient la synchronisation à chaque connexion et à chaque `/reload`. La couverture se prouve par la **table** : `table.tsv` a une ligne par objet du registre, communs compris, et la commande affiche `N objets classés (dont M non communs écrits)`.
- Une entrée d'un espace de noms autre que `minecraft` et `interregne` est écrite avec une condition exacte sur l'objet : `{"value": "rare", "neoforge:conditions": [{"type": "neoforge:item_exists", "item": "<id>"}]}`. *(Révision : `item_exists` plutôt que `mod_loaded`, qui supposait que l'espace de noms est le modid. Vérifié : `common/conditions/ItemExistsCondition.java` existe dans `neoforge-21.1.216-sources.jar`, champ `item`.)*
  - Vérifié dans les sources 21.1.216 : `DataMapLoader.resolve` journalise une **erreur** par identifiant inconnu (sans arrêter le chargement). Le serveur de GameTests ne charge que Kirri, et le serveur dédié n'a pas les mods côté client : sans condition, il y aurait des centaines d'erreurs.
- *(Révision, critiques n° 6 et 23.)* **Couverture du pack** : le client de dev ne charge pas tous les mods de `launcher/pack/mods`. Comparaison faite : manquent à `env/mods.txt` appleskin, blockui, bookshelf-lib, collective, coroutil, distanthorizons, enchantment-descriptions, jei, lithium, prickle, simple-voice-chat, **small-ships**, towntalk, tree-harvester, what-are-they-up-to, worldedit, xaeros-world-map (minecolonies, structurize, domum, create, geckolib viennent de `build.gradle`, `donjon` de la ligne `local:`). Parmi eux, **small-ships** ajoute des objets (bateaux, canons) : T0 ajoute la ligne `client small-ships` à `env/mods.txt` avant `syncEnv`, pour que le générateur le voie. Les autres n'ajoutent pas d'objets à vendre ou à porter (bibliothèques, interface, cartes) ; la table le dit dans un en-tête « mods du pack non chargés dans le client de dev », et T8 vérifie chaque jar par `unzip -l … | grep models/item` (ou `assets/<ns>/lang`) avant d'affirmer « aucun objet ». `gazebos` (`server` seul) : vérifié, son jar `gazebo-neoforge-2.2.0` n'a aucun `models/item` (seulement des modificateurs de génération de villages), donc rien à couvrir. Si small-ships empêche le client de démarrer, on retire la ligne, on le dit dans le rapport, et ses objets sont listés comme non couverts.
- On ne lance la commande qu'une fois les corrections écrites. La table produite est relue (critère 5, « sa table est relue ») et jointe au rapport, avec dans le chat un résumé par mod et par rareté et la liste des objets douteux.

### 4.4 Le client

- **Infobulle** (`RareteTooltip`, `ItemTooltipEvent`, priorité `LOW` pour passer après les mods qui renomment) :
  - *(Révision, critique n° 16.)* la ligne 0 devient `tooltip.get(0).copy().withColor(couleurInfobulle)` : on recolore la **copie de la racine elle-même**, comme `DamagedGearTooltip` le fait déjà. `Component.empty().append(nom).withColor(c)` ne prendrait pas : la racine de `getStyledHoverName` porte déjà la couleur de rareté vanilla (enchantés, livres, pomme dorée), et la couleur de l'enfant l'emporte sur celle d'un parent. Un nom de mod dont un **enfant** porte sa propre couleur reste un cas à vérifier à l'image (R5) ;
  - on insère en ligne 1 `Rareté : Rare`, dans la couleur de la rareté. Le composant de cette ligne est construit par une seule fonction `RareteTooltip.ligne(rarete)`, pour que la fiche des boutiques puisse la reconnaître et l'enlever (§8.2) ;
  - un objet abîmé (`DamagedGearTooltip`) garde son nom en rouge, qui a priorité, et la ligne de rareté s'ajoute sous la mention « abîmé ». Les deux handlers sont ordonnés : `DamagedGearTooltip` en `NORMAL`, la rareté en `LOW`, et la rareté ne recolore pas un nom déjà rouge.
  - *(Révision, critique n° 20.)* **On suit la spécification : la ligne « Rareté : Commun » s'affiche aussi sur les objets communs** (spécification §4 et critère 5, sans exception). Le choix inverse redevient une question (Q3), sans être appliqué par défaut.
  - **Limite connue, à dire au rapport** : la recoloration passe par l'infobulle seulement. Le nom affiché au-dessus de la barre d'action quand on change d'objet et `getStyledHoverName` dans le chat gardent la couleur de rareté vanilla. Le « partout » de la spécification vaut pour les infobulles et les cadres, pas pour ces deux endroits.
- **Cadre** (`RareteDecorator`) : sur `RegisterItemDecorationsEvent`, on enregistre le même décorateur pour **chaque** objet de `BuiltInRegistries.ITEM`.
  - C'est l'API prévue : le décorateur passe partout où le jeu appelle `renderItemDecorations`, c'est-à-dire tous les `AbstractContainerScreen` (vanilla et mods), la barre d'action, et nos grilles.
  - *(Révision, critique n° 10.)* Il dessine un cadre de 1 px aux bords de la case de 16×16 à **z+190**, et rien pour un objet commun. L'objet se rend vers z+150 et le nombre à z+200 ; comme `ItemDecoratorHandler` passe **après** le nombre et la barre d'usure dans `renderItemDecorations`, un cadre à z+200 recouvrirait les pixels du nombre en bas à droite. À z+190, le test de profondeur laisse le nombre par-dessus. On le vérifie à l'image sur une pile de 64.
  - Le légendaire scintille : alpha 0,6 à 1,0 sur une période de 1,5 s (`Util.getMillis()`), avec un pixel clair qui fait le tour.
  - **Limite connue** : un écran qui dessine les objets sans appeler `renderItemDecorations` n'aura pas de cadre. On n'ajoute pas de mixin sur `AbstractContainerScreen.renderSlot` sauf si la capture d'un conteneur d'un autre mod montre qu'il manque (dans ce cas : mixin `@Inject` en tête de `renderSlot`, cadre derrière l'objet).
- **Boutiques** : les noms sur parchemin prennent la couleur parchemin de la rareté, les pastilles comptent et filtrent par rareté, et la fiche affiche une étiquette de rareté. Tout vient de `Raretes.of`.

### 4.5 Preuves (critère 5)

- JUnit `RareteReglesTest` :
  - un cas par règle (aether, netherite, diamond, iron, ruby, tenues de rang 1 et 2, `iron_bars` douteux, prix à 399, 400, 1 499 et 1 500) ;
  - les livres : Raccommodage épique, Tranchant V épique, Tranchant IV rare, Tranchant III peu commun, Aqua affinité I rare, Châtiment ×2 (max 2) rare ;
  - les corrections : `donjon:*` légendaire ;
  - un livre à plusieurs enchantements garde le maximum.
- JUnit `RareteDataMapTest` : le fichier généré se lit, n'a pas de valeur inconnue ni d'entrée `commun`, chaque entrée hors `minecraft`/`interregne` porte sa condition `item_exists`, et il contient les trois `donjon:*` en `legendaire`. En attendant la génération (T8), T5 commite un `rarete.json` valide qui ne contient que ces trois entrées, pour que le test passe dès T5.
- JUnit `RareteTableTest` : `table.tsv` existe, chaque ligne a une rareté connue, et chaque entrée non commune de la table est dans la data map (et inversement).
- UiShot `inventaire` (InventoryScreen vanilla) et `conteneur` (§9), avec `hover=` sur une case rare : on voit le cadre, le nom en couleur et la ligne « Rareté ».
- `mod/docs/raretes/table.tsv` jointe au rapport.

## 5. Jetons et casino (critère 3)

- **Objet** : `Jetons.JETON = ITEMS.register("jeton", () -> new Item(new Item.Properties()))`, empilable par 64.
  - Il va dans l'onglet « Cité impériale » (`KitBlocks.TAB`), puisque le casino fait partie de la cité (règle des onglets du `CLAUDE.md`). *(Révision, critique n° 22.)* `KitBlocks.TAB` remplit ses objets par `displayItems(… CiteItems.all() …)` : on ajoute `items.add(Jetons.JETON.get())` dans `cite/CiteItems.all()`, sans toucher `KitBlocks`. Sans cela, le jeton n'apparaîtrait dans aucun onglet.
  - Ce n'est pas un `CoinItem` : `Wallet.value` ne le compte pas, et `Wallet.pay` ne le fond pas.
  - Il a ses clés `fr_fr` et `en_us`.
- **Modèle** : il est fait dans Blockbench par le hook MCP (pas de repli par script). C'est un palet plat de type jeton de casino, rouge et or comme l'icône provisoire de la maquette, avec un affichage GUI de face.
  - `.bbmodel` dans `art/`, export Java Item vers `assets/interregne/models/item/jeton.json` et la texture.
  - Si Blockbench ne répond pas, on le dit dans le rapport, et le jeton n'est pas déclaré fini.
- **Catalogue** : dans `gen_boutiques.py::croupier()`, on remplace `interregne:couronne` par `interregne:jeton`.
  - Offres : 5, 10, 25, 50 et 64 au pair, catégorie « Jetons », lore « Seule mise acceptée aux tables ».
  - Rachat : **une** ligne `jeton ×1 → 1`. L'onglet « Encaisser » vend N lots grâce à la quantité (§7) et à « Tout vendre ».
  - Le nom de l'onglet de rachat est « Encaisser » chez le croupier et « Revendre » ailleurs. Le client le sait par le champ `vendor` du payload (§7.1).
- **ChangeurBehaviour** : `pay` et `bigValue` sont supprimés (la logique des Couronnes simples n'a plus d'objet). La classe reste enregistrée, réduite à la constante `VENDOR`, pour garder le point d'extension du croupier.
  - Le Javadoc de `CasinoImperial` (l. 30-31) est corrigé.
- **HdV** : `Appraisal.refusal` et `unit` refusent le jeton, avec le message « L'Empire ne rachète pas les jetons : encaissez-les chez le changeur. »
- *(Révision, critique n° 7.)* **HdV et sacs à dos** : `Appraisal.hasContents` ne voit que `CONTAINER` et `BUNDLE_CONTENTS`. Un sac Sophisticated Backpacks garde son contenu ailleurs (un identifiant de stockage vers les données du mod) : l'Empire le rachèterait comme vide, puis le revendrait plein. `Appraisal.refusal` refuse donc **tout objet de l'espace de noms `sophisticatedbackpacks`**, avec « L'Empire ne rachète pas les sacs : videz-le et revendez-le au bazar. ». Le défaut existait déjà ; « Tout vendre » le rendait plus facile à déclencher. Plausible seulement (le composant du sac n'a pas été lu dans le jar) : le refus par espace de noms marche dans les deux cas.
- **Kirri** : dans `mod/env/config/kirriscasino.json`, `currency`, `acceptedMaterials` et `slotMaterial` passent à `interregne:jeton`, et rien d'autre ne change.
  - La procédure de la fiche : modifier la config du client du worktree (`run/client/config/kirriscasino.json`), lancer `./gradlew captureConfig` (Gradle : sous `heavy.sh`), puis vérifier que `mod/env/config/kirriscasino.json` est bien celui qui a changé.
  - *(Révision, critique n° 17.)* `captureConfig` recopie **tout** fichier de `run/client/config` qui diffère de `env/config`. On le lance donc **juste après `syncEnv` (T0) et avant tout `runClient` ou UiShot**, quand `run/client/config` n'est qu'une copie de `env/config` plus la modification de Kirri. On n'ajoute à git **que** `mod/env/config/kirriscasino.json`. Si `git status` montre d'autres fichiers de `mod/env/config` modifiés, on ne les commite pas et on le dit au rapport. Repli équivalent, si `run/client/config` a déjà été pollué : modifier directement `mod/env/config/kirriscasino.json`, puis relancer `syncEnv`, qui le recopie.
  - On crée `launcher/pack/config/kirriscasino.json` (même contenu), puis on lance `launcher/scripts/refresh-index.ps1` en PowerShell (léger, mais il réécrit l'index du pack : commiter le résultat).
  - *(Révision, critique n° 4.)* **Serveur de playtest** : sa config vient de `launcher/serveur/config/` (`LISEZMOI.md` : « le dossier `config/` … vient de ce dossier du dépôt »), qui n'a que `interregne-server.toml` et `minecolonies-server.toml`. Kirri vérifie les mises **côté serveur** : sans fichier, les tables du vrai serveur garderaient la config par défaut de Kirri et refuseraient les jetons du croupier. On ajoute `launcher/serveur/config/kirriscasino.json` (même contenu) et une ligne au tableau de `launcher/serveur/LISEZMOI.md` (« `config/kirriscasino.json` : tables du casino en jetons `interregne:jeton` »).
  - `syncEnv` ne recopie `env/config` que vers `run/client/config` (`env.gradle`, `cfgDest`) : le serveur de GameTests ne voit pas la config du pack (risque R4).
- **Le mod accepte-t-il un objet qui n'est pas un lingot ?** Oui, en pratique : il prend aujourd'hui `interregne:couronne`, qui n'est pas un lingot (`acceptAllIngots=false`, `allowAnyMaterial=false`). On le vérifie à la capture du casino.

**Preuves** :

- GameTest `JeuxTests.dixCouronnesDixJetonsDixCouronnes`, qui remplace `theChangerExchangesAtParAndKeepsTheSingleCoins` :
  1. un joueur avec 10 Couronnes achète le lot de 10 jetons, et vérifie : `Wallet.value(sac) == 0`, 10 jetons ;
  2. il vend 10 fois le lot de rachat `jeton ×1 → 1` (par la signature à un lot `ShopService.sell(player, vendor, index)`, que T4 garde ; voir §7.1), et vérifie : `Wallet.value(sac) == 10`, 0 jeton ;
  3. il vérifie que `Wallet.value` n'a jamais compté les jetons.
  - *(Révision, critique n° 9.)* Les Couronnes se vérifient **toujours par `Wallet.value`**, jamais en comptant les objets `interregne:couronne` : `Wallet.give` rend la monnaie en pièces plus grosses, donc 10 Couronnes reçues peuvent arriver en une seule pièce.
  - `theChangerRefusesWhatThePurseCannotPay` est adapté aux jetons.
- JUnit `KirriJetonsConfigTest` : il lit `mod/env/config/kirriscasino.json`, `launcher/pack/config/kirriscasino.json` **et `launcher/serveur/config/kirriscasino.json`** (révision, critique n° 4), et exige `interregne:jeton` dans `currency`, `slotMaterial` et `acceptedMaterials` (seule valeur), dans les trois fichiers. On n'écrit pas de GameTest par réflexion sur `CasinoConfig` : le serveur de GameTests ne reçoit pas la config du pack (R4).
- GameTest `theEmpireRefusesTokens` (Appraisal).
- Capture du casino : UiShot `casino` = la fenêtre du changeur (`boutique:croupier`, onglets Acheter et Encaisser). En plus, une capture en jeu d'une machine à sous avec des jetons en main, par RouteShot sur `Cite_test_80` ou une capture manuelle par `PlayDriver`. Le moyen exact est au choix de l'implémenteur, mais une image du casino est exigée.

## 6. Aucun légendaire en boutique (critère 4)

- Dans `gen_boutiques.py`, on supprime les 25 lignes `rare(...)` aether/aeternium : l. 116-123 (armurier, 21), 144 (`wizards:aether_wizard_staff`), 158 (2 bâtons d'`elemental_wizards_rpg`) et 164 (`paladins:aether_holy_staff`). Puis `python -I -X utf8 mod/tools/gen_boutiques.py`, et le commit des JSON régénérés.
- **Indices de stock** (risque R1) : `ShopStock` est indexé par la place de la ligne dans le fichier. Retirer des lignes au milieu décale les indices des offres suivantes dans un monde déjà joué (`Cite_test_80`, serveur de playtest) : leurs stocks en cours se retrouvent attribués à d'autres lignes, une fois. Le projet est en alpha, les mondes de test sont régénérés, et l'on accepte cela. Le rapport le signale.
- **Preuve** : JUnit `BoutiquesSansLegendaireTest`. Pour chaque offre de `data/interregne/cite_shops/*.json` :
  - la rareté se calcule avec `RareteRegles` (correction, mots-clés, prix) ;
  - la data map générée est consultée en plus si elle contient l'objet ;
  - le test échoue sur toute offre légendaire, en donnant le vendeur et l'index.
  - Il tourne sans jeu ni pack : il lit les fichiers.

## 7. Serveur des boutiques (nécessaire au critère 1)

### 7.1 Payloads

- `ShopActionPayload(entity, action, index, count, quote)` : `count` vaut 1 par défaut (Maj+clic, bouton de la fiche), jusqu'à MAX.
  - Nouvelles actions : `SELL_ALL` (tout ce que le vendeur rachète), `BUY_BACK`.
  - *(Révision, critique n° 8.)* Pour `BUY_BACK`, `index` est l'**identifiant stable de la vente** (un `long` tiré d'un compteur de `RecentSales`, jamais réutilisé), et non sa place dans la liste : la liste change côté serveur (expiration à 10 minutes, limite de 6, vente chez un autre vendeur). `quote` porte le prix affiché ; le serveur refuse si la vente n'existe plus (« Cette vente n'est plus rachetable. ») ou si le prix diffère, comme `SELL_SLOT` le fait déjà.
  - **Compatibilité (R7)** : `ShopService.buy(player, vendor, index)` et `ShopService.sell(player, vendor, index)` restent, comme raccourcis de `count = 1`, pour que les GameTests et les appels existants (dont ceux de T2) compilent sans attendre la réécriture.
- `ShopStatePayload` gagne :
  - `vendor` (id), pour l'en-tête, le visage et le nom de l'onglet ;
  - par ligne : `service` (bool), `detail` (texte calculé par le comportement, par exemple « Pioche en fer, usée à 63 % ») et `restockMinutes` ;
  - `recent` : les ventes récentes (`id` stable, `stack`, prix reçu).
- `ServiceActionPayload` gagne les actions `SELL_ALL` et `BUY_BACK`. `quote` reste la garde contre un prix qui change : pour `SELL_ALL`, c'est le **total** affiché sur le bouton (révision, critique n° 2), et pour `BUY_BACK`, le prix de la vente (`index` = identifiant stable de la vente).
- `ServiceStatePayload` gagne `recent` et `sellAllTotal`. `second` reste la liste des cases du sac qu'on peut vendre (`index` = case). Le client compose la grille du sac (27 + 9 cases) depuis l'inventaire local, et pose le prix venu du serveur sur les cases listées.

### 7.2 Logique

- **Quantité** (`ShopService.buy(player, vendor, index, count)`) :
  - `count` est borné à 1..64, et au stock restant si l'offre est limitée ;
  - prix total = `behaviour.price × count`, payé **en une fois** (on refuse tout, ou on fait tout) ;
  - livraison : `count` copies (le reste tombe au sol, comme aujourd'hui) ;
  - *(Révision, critique n° 3.)* `count` est aussi borné par une nouvelle méthode par défaut **`int ShopBehaviour.maxCount(player, vendor, offer)`**, qui vaut 64, et **1** pour un service. `SudShops.Stable` la redéfinit à **1** pour les lignes de chevaux. Sans cela, `buy` appelait `refuse` (limite `MAX_HORSES = 3`) une seule fois, puis `deliver` `count` fois : ×64 faisait apparaître 64 chevaux apprivoisés d'un coup. Règle générale en plus, pour les comportements futurs : `ShopService.buy` rappelle `behaviour.refuse` **avant chaque lot** au-delà du premier, et s'arrête (en remboursant les lots non livrés) au premier refus.
- **Vente de N lots** : on vérifie qu'on a `N × quantité`, on retire, on paie.
- **`SELL_ALL` en boutique** : pour chaque ligne de rachat, on vend `floor(possédé / quantité)` lots. Le résultat est une notice unique « Tout vendu : +X ». Une boutique ne rachète que les lignes explicites de son catalogue : le risque de vendre tout le sac n'existe pas ici.
- *(Révision, critique n° 2.)* **`SELL_ALL` à l'HdV** : l'Empire rachète par défaut presque tout (`Appraisal` donne `table.base()` à tout objet ni listé ni refusé : outils en main, nourriture, torches, blocs). Pour que « Tout vendre » ne vide pas le sac par accident, la règle par défaut est :
  - seules les **27 cases du sac** comptent : la barre d'action (cases 0 à 8) et l'objet tenu en sont exclus. On peut toujours vendre une case de la barre une par une (`SELL_SLOT`) ;
  - seuls les objets **listés ou couverts par un tag** de la table de rachat comptent ; ceux qui n'ont que le prix par défaut `base()` restent vendables case par case, pas en masse ;
  - le bouton demande une **confirmation** : premier clic « Tout vendre +N », second clic « Confirmer +N » (3 s), comme un double appui ;
  - le serveur recalcule le total, et refuse si `quote` diffère (« Le prix vient de changer. ») ;
  - au plus **12 lots nouveaux** dans `ResaleStock` par `SELL_ALL` ; au-delà, l'action s'arrête et le dit. `ResaleStock.MAX_LOTS = 80` jette les lots les plus anciens : sans plafond, un seul joueur pourrait vider le catalogue partagé.
  - Ce périmètre est une proposition : **question Q7** à Duncan.
- **Rachat récent** (`cite/shop/RecentSales`, en mémoire, non persisté) :
  - les 6 dernières ventes par joueur et par vendeur, pendant 10 minutes, effacées à la déconnexion, chacune avec un **identifiant stable** (révision, critique n° 8) ;
  - racheter coûte **exactement** le prix reçu, et rend la pile vendue (composants compris) ;
  - **en boutique** : vérifié dans `ShopService.sell`, la vente à un vendeur ne met la pile dans aucun stock, donc la rendre ne duplique rien.
  - *(Révision, critiques n° 1 et 14, bloquant.)* **À l'HdV, ce n'est pas le même mécanisme** : `AuctionHouse.sell` met la pile vendue dans `ResaleStock` (`ResaleStock.get(...).add(sold)`), partagé et persisté, qui la fusionne dans un lot existant (`isSameItemSameComponents`, `lot.count += count`). Rendre la pile sans la retirer de `ResaleStock` la ferait exister deux fois. Donc :
    - `ResaleStock.add` renvoie l'**id du lot** où la pile est rangée ; `RecentSales` garde cet id avec la vente ;
    - nouvelle méthode `ResaleStock.take(lotId, item, count)` : retire `count` unités du lot si c'est le même objet (mêmes composants) et qu'il en reste assez, supprime le lot vide, et renvoie `false` sinon, sans rien retirer ;
    - `BUY_BACK` à l'HdV appelle `take` **avant** de faire payer ; si le lot n'existe plus ou n'a plus assez d'unités (acheté par un autre joueur, jeté par `MAX_LOTS`), le rachat échoue : « Cette pile a déjà été revendue par l'Empire. », et la vente disparaît de la liste ;
    - la phrase « aucun gain possible » de la version précédente était fausse pour l'HdV ; elle ne vaut qu'avec ce retrait.
- **Service et détail** : deux nouvelles méthodes par défaut de `ShopBehaviour`.
  - `boolean service(offer)` : vrai si l'offre a un `custom_data.service` ou si sa catégorie est « Services ». Cela couvre la nuitée de l'aubergiste et les deux réparations du forgeron.
  - `String detail(player, vendor, offer)` : vide par défaut. `SudShops.Smith` décrit l'objet tenu et son usure, en reprenant ses propres calculs de prix (aucune statistique inventée).

**Preuves** : GameTests dans `ShopTests` et `ServicesTests`.

- `buyThreeLotsPaysThreeTimesAtOnce` : l'achat de 3 lots coûte 3 fois le prix en une fois, et un achat qui dépasse la bourse ne prend rien ;
- `sellAllEmptiesWhatTheVendorBuys` ;
- `buyBackCostsWhatWasReceived` (boutique et HdV). À l'HdV, il vérifie aussi que le lot de `ResaleStock` a perdu les unités rachetées (le nombre total d'objets, sac + `ResaleStock`, est le même avant la vente et après le rachat) ;
- `buyBackFailsWhenTheEmpireResoldIt` : un second joueur achète le lot à l'HdV, le rachat du premier échoue sans débit ;
- `buyBackRefusesAStaleQuote` : un identifiant expiré ou un prix différent est refusé ;
- `hdvSellAllSkipsTheHotbar` : une épée en barre d'action et des torches au prix par défaut restent après `SELL_ALL`, et un `quote` faux ne vend rien ;
- `aServiceIsBoughtOnce` ;
- `horsesAreBoughtOneAtATime` (dans `SudShopTests`) : `count = 64` chez le palefrenier ne fait apparaître qu'un cheval, et rien au-delà de `MAX_HORSES`.
- `theEmpireRefusesTokens` et `theEmpireRefusesBackpacks` sont dans `JeuxTests` (tâche T2, qui possède `Appraisal`).

## 8. Écrans (critère 1)

### 8.1 Dispositions et seuils

Le cadre fait au plus 560×300 (`ParchmentScreen` : `w = min(width − 16, 560)`, `h = min(height − 16, 300)`). La configuration de Duncan, la plus serrée, est 1553×1011 à l'échelle 4, soit 388×252 px d'interface, donc un **cadre de 372×236** (révision, critique n° 15 : la version précédente disait 252 de haut, c'était l'écran et non le cadre).

*(Révision, critique n° 15.)* **Les seuils se mesurent sur `w`, la largeur du cadre** (pas sur `innerWidth() = w − 24`). À l'échelle 4 de Duncan, `w = 372` : c'est le mode **moyen**, avec fiche (centre ≈ 372 − 24 − 26 − 104 = 218 px, soit 9 cases de 22). L'étroit ne sert qu'aux écrans plus petits (854×480@2 : `w = 411`, moyen aussi). *(Correction après T6 : 854×480@3 est impossible, Minecraft plafonne l'échelle GUI à 2 sur cet écran car 854/3 < 320 ; UiShot retombait sur @2, donc sur le mode moyen.)* **L'étroit se voit à 1024×768@3** : 341×256 px d'interface, `w = 325`, ajouté aux tailles de preuve.

| Région (selon `w`) | Large (≥ 470 px) | Moyen (360-469) | Étroit (< 360) |
|---|---|---|---|
| Onglets | colonne de 88 px (icône, nom, nombre) | rail de 26 px (icône et nombre, nom au survol), comme `Ui.navWidth/rail` | rail de 26 px |
| Fiche | à droite, 118 px | à droite, 104 px | **pas de colonne** : la sélection ouvre une barre d'achat en bas du centre (quantité et bouton à prix), et l'infobulle tient lieu de fiche (le mode « Infobulle seule » de la maquette) |
| Centre | le reste ; grille de cases de 22×30 (case et prix dessous), ou liste de lignes de 22 px | idem | idem |

- La vue « Auto » passe en liste quand `icônes distinctes < 0,6 × articles` (règle de la maquette). C'est le cas des livres, des potions et des chevaux.
- Outils du centre, sur une ligne qui passe à la ligne si besoin : recherche (« Chercher dans N articles… »), puce « Abordable », puce de tri (Rayon, Prix ↑, Prix ↓), pastilles de rareté (nombre par rareté, clic = filtre). Les pastilles ne s'affichent que s'il y a au moins 2 raretés.
- Sur l'onglet « Tout », sans tri, le centre est découpé par catégorie avec un titre de section (comme la maquette).
- Les services viennent d'abord, en cartes larges.
- **Bande de rachat** sous le centre, visible seulement s'il y a des ventes récentes : « Vendu à l'instant : racheter » et jusqu'à 6 cases, chacune avec son prix.

### 8.2 `CatalogScreen` (base) et `ItemSheet` (fiche)

- Le modèle d'une ligne pour l'affichage est `CatalogEntry(stack, prix, stock, catégorie, rareté, service, détail, restock, actionId)`. `ShopScreen` et `ServiceScreen` le construisent depuis leurs payloads.
- **Clics** :
  - clic : sélection, qui remplit la fiche ;
  - Maj+clic : achat direct de 1 lot (`count=1`), sans sélection ;
  - dans l'onglet de vente, Maj+clic vend le lot de la case.
- **Fiche** : *(révision, critique n° 15)* elle a deux parties. Une partie **haute qui défile** (piédestal, étiquette, nom, infobulle réelle, écart, réassort), et un **pied fixe** en bas de la fiche, toujours visible : quantité, bouton à prix, « Il vous restera ». L'action principale ne sort jamais de l'écran, quelle que soit la longueur de l'infobulle (mémoire `feedback-responsive-ui`). Dans l'ordre :
  - un piédestal (`renderItem` sous `pose().scale(2)`, ou 3 en large) avec un halo de la couleur du cadre ;
  - l'étiquette de rareté et le stock ;
  - le nom dans la couleur parchemin de la rareté ;
  - puis l'**infobulle réelle** : `Screen.getTooltipFromItem(mc, stack)` sans la ligne 0 (le nom est déjà affiché) **et sans la ligne de rareté** que `RareteTooltip` insère (reconnue par égalité avec `RareteTooltip.ligne(rareté)`), puisque l'étiquette la montre déjà (révision, critique n° 12). La mention « abîmé » de `DamagedGearTooltip` reste : elle ne fait pas doublon. Avec ses couleurs, en défilement si elle est longue ;
  - puis l'**écart avec l'équipement**, s'il s'agit d'une arme ou d'une armure : pour le groupe d'emplacement de l'objet (`ATTRIBUTE_MODIFIERS`), on fait la somme par attribut de l'offre moins celle de la pièce portée dans cet emplacement (ou en main principale pour une arme), avec une ligne par attribut qui change : « +2 Armure » en vert, « −1,5 Dégâts d'attaque » en rouge. Seuls les modificateurs réels sont lus, on n'invente aucune statistique ;
  - puis « Réassort : N min après la dernière vente » si l'offre a un `restockMinutes` ;
  - **pied fixe** : la quantité −/+/MAX (MAX = min(stock, ce que la bourse paie, `maxCount` du serveur, 64) ; masquée quand `maxCount = 1`, pour les services et les chevaux) ;
  - le bouton à prix : « Acheter », « Réparer » ou « Réserver », avec le total. Si le joueur n'a pas de quoi payer, le bouton est gris et affiche `a / coût` en rouge, avec « Il manque N couronnes » dessous ;
  - « Il vous restera N ».
  - `ShopStatePayload` porte donc aussi `maxCount` par ligne.
- **Onglet de vente** (Revendre, Encaisser, « Vendre à l'Empire ») :
  - le sac en grille, 27 cases plus 9 cases de barre d'action, chaque case avec son prix (`+N`, ou `—`), vert si on peut la vendre ;
  - puis le bouton « Tout vendre +N », avec la confirmation à deux clics à l'HdV (§7.2). À l'HdV, les cases de la barre d'action et les objets au prix par défaut sont vendables un par un mais ne comptent pas dans « Tout vendre » : un petit texte sous le bouton le dit (« Hors barre d'action ») ;
  - puis, en boutique, la grille de « Ce qu'il rachète », avec les lots ;
  - la fiche de vente affiche « Rachète par lots de q », le nombre possédé, la quantité et le bouton « Vendre q +N ».
- **En-tête** : le visage du vendeur, tiré de sa skin (`textures/entity/vendeur/<id>.png`, tête et chapeau, 8×8 agrandis), son nom et sa ligne. La bourse est déjà dessinée par `ParchmentScreen.drawWallet`.
- **Modèles 3D** : toutes les icônes d'objets passent par `GuiGraphics.renderItem` (ItemRenderer, donc les BEWLR et les modèles GeckoLib et Sophisticated rendent en relief). *(Révision, critique n° 22 : la version précédente disait que `Icon.of` était une texture plate, c'était faux.)* `Icon.of(ItemStack)` appelle déjà `graphics.renderItem` (`Icon.java` l. 63 et 69) et peut servir ; seul `Icon` sur une texture (`ResourceLocation`) est plat et ne sert pas pour une offre.

### 8.3 `PriceButton`

- `PriceButton.draw(g, font, x, y, w, h, verbe, coût, aDeQuoi, possede, actif, pourquoi, gain)`. C'est la logique actuelle de `ShopScreen.priceButton`, factorisée :
  - le verbe tombe en premier si la place manque ;
  - puis `a / coût` redevient `coût` ;
  - une vente (`gain`) n'est jamais affichée en rouge.
- `ShopScreen`, `ServiceScreen`, `GameScreen`/`ArcheryScreen`, `BankScreen` et `MarketScreen` s'en servent tous. Les trois copies actuelles sont supprimées.

### 8.4 Les trois autres écrans

- **Banque** : deux colonnes au-delà de 300 px, une seule en dessous.
  - Colonne 1 : le bandeau du solde (« SOLDE DU COMPTE », la somme, « couronnes en sûreté, même si vous tombez »), puis une carte Déposer (« Sur vous : N », « Le dépôt est gratuit », bouton à prix « Tout déposer N »).
  - Colonne 2 : une carte Retirer avec la puce « + x % de frais », puis une grille de 7 montants (100, 500, 1 000, 5 000, 10 000, 25 000, Tout). Chaque bouton affiche en petit « débite N », ou « solde insuffisant » s'il est gris. Puis « Les frais s'ajoutent au montant… ».
  - La saisie libre (`amountField`) disparaît de la maquette. **On la garde quand même sous la grille** : retirer une fonction existante n'est pas demandé (question Q4).
  - Le serveur ne change pas (`BankActionPayload.WITHDRAW` avec un montant). « Tout » vaut `floor(solde / (1 + taux))`, comme dans la maquette.
- **Marché** (critère 6) :
  - on **retire le bandeau** (`hero`, la ligne « N caisses à vendre sur toi · Maj : par 4 ») ;
  - *(Révision, critique n° 19.)* le `hero` affichait aussi « TRÉSOR + BOURSE », c'est-à-dire que le trésor de la colonie compte dans le paiement, ce que `drawWallet` (la bourse seule) ne dit pas. Cette information passe sur la ligne des têtes de colonnes, à droite, en petit : « Trésor + bourse : N » avec l'icône de pièce. Elle n'est pas perdue, et ce n'est pas un bandeau ;
  - les têtes de colonnes deviennent CAISSE, STOCK IMPÉRIAL et SUR VOUS ;
  - le stock a une petite barre, ambre et « bas ↑ » sous le seuil ;
  - les deux boutons passent par `PriceButton` (« Vendre N », « Acheter N », avec `a / coût` en rouge si la bourse ne suffit pas) ;
  - l'astuce « Maj : par 4 » passe dans le survol du bouton Acheter.
  - **Ligne de bas de page** : elle n'existe pas dans `MarketScreen`. Le texte « Pour les grosses cargaisons… » et la phrase « L'Empire vend cher… » sont des lignes de **chat** du crieur (`CrieurMarche.interact`, l. 20 et 27). *(Révision, critique n° 19.)* La spécification dit « Le reste ne change pas », et ces textes venaient de la maquette, pas forcément du chat. **On ne touche pas au crieur** : on retire seulement le `hero` de `MarketScreen`, et la question des deux lignes de chat reste ouverte (Q5). La version précédente tranchait ; elle ne le fait plus.
- **Tir** : deux colonnes au-delà de 300 px, une seule en dessous.
  - Gauche : une carte d'introduction avec l'icône de cible et le texte de la maquette (« 3 s pour vous placer, puis 60 s de tir… séries jusqu'à ×5 »), vérifié dans `ArcheryGame` : `WARMUP = 60` ticks, `DURATION = 1200` ticks, `STREAK_CAP = 5`. Les chiffres sont lus dans ces constantes, pas recopiés, puis les puces Record et « Votre meilleur », la carte de prime, un grand bouton « Jouer » avec son prix, la raison dessous, et le bouton « Équipement du maître archer (N) ».
  - Droite : « Meilleurs tireurs » avec les médailles, et la ligne du joueur sur fond bleu. Le nom du joueur est comparé côté client, sans changer le payload. Le nombre d'articles de l'équipement exige un champ `shopCount` dans `ArcheryStatePayload`, rempli côté serveur depuis `ShopCatalogs.get("maitre_archer")`.

### 8.5 Preuves (critère 1)

- Les cibles UiShot existantes sont mises à jour, et chacune passe aux tailles `1553x1011@4,1553x1011@3,1553x1011@2` (critère : 2, 3 et 4), plus `1024x768@3` pour l'étroit (`w = 325`, §8.1 ; `854x480@3` retombe sur @2, donc sur le mode moyen). Dans `done.txt`, aucune ligne de l'étroit ne doit porter « (asked …) » : ce serait une échelle refusée. La liste complète :
  - `boutique:armurier`, `boutique:mage`, `boutique:enchanteur` (liste de livres), `boutique:apothicaire` (potions), `boutique:marchand_bazar` (sacs à dos 3D), `boutique:forgeron` (services en cartes), `boutique:aubergiste` (nuitée), `boutique:palefrenier` (chevaux en liste), `boutique:croupier`, `boutique:maitre_archer` ;
  - chaque vendeur avec ses variantes `-riche` et `-revente`, plus une variante `-fiche` (article sélectionné, `DevOverrides`) et `-rachat` (bande de rachat remplie) ;
  - `services` (révision, critique n° 21 : c'est le nom réel de la cible ; elle produit déjà `services-hdv-achat`, `services-hdv-vente` et leurs variantes `-riche`, auxquelles on ajoute `-fiche` et `-rachat`) ;
  - `inventaire`, `conteneur`, `casino` (nouvelles) ;
  - `block:bank` et `block:market` ;
  - `tir` et `tir-occupe`.
- Il faut `Layout problems: 0` dans `done.txt` : aucune ligne `!` (`cut`, `cropped`, `offscreen`, `overlap`, `on item`).
- On regarde les images soi-même, assemblées en planches de 4 (PIL), en vérifiant à l'échelle 4 que rien n'est tronqué.
- Les noms anglais restants se voient sur les planches, et le test du §10 les attrape.

## 9. Captures d'inventaire (preuves du critère 5)

- `inventaire` : `commands=give @p donjon:grappin;give @p minecraft:netherite_sword;give @p minecraft:diamond_helmet;give @p minecraft:iron_pickaxe;give @p minecraft:enchanted_book[stored_enchantments={levels:{"minecraft:mending":1}}];give @p minecraft:golden_apple`, puis `InventoryScreen` en survie (la cible bascule le mode de jeu si besoin), avec le survol sur le grappin.
  - *(Révision, critique n° 21.)* `hover=` de UiShot est une seule position en pixels GUI pour toute la session, alors qu'`InventoryScreen` est centré : la case du grappin ne serait survolée qu'à une échelle. La cible `inventaire` (et `conteneur`) calcule donc elle-même la position de survol après l'ouverture (`leftPos + slot.x + 8`, `topPos + slot.y + 8` de la case où le grappin a été mis) et l'écrit dans `DevOverrides.hover`, à chaque taille.
- `conteneur` : l'écran d'un sac Sophisticated Backpacks.
  - La cible donne un sac, le met en main et appelle `mc.gameMode.useItem`. Les cases du joueur, dans l'écran du mod, montrent les cadres.
  - **Repli**, si l'ouverture automatique ne marche pas : un coffre de rangement MineColonies (`minecolonies:blockminecoloniesrack`) posé à côté du joueur, puis un clic droit simulé.
  - Dans les deux cas, c'est l'écran d'un autre mod.

## 10. Traductions (critère 2)

- **Test** : JUnit `TraductionsBoutiquesTest`.
  - Il lit toutes les offres et les lignes de rachat de `cite_shops/*.json`, et ignore les espaces de noms `minecraft` (traduit par Mojang) et `interregne` (nos propres clés, vérifiées par un autre test s'il existe, sinon ajoutées à celui-ci sur `assets/interregne/lang/fr_fr.json`). Il ignore aussi les lignes avec `minecraft:custom_name`.
  - Pour chaque objet, il cherche `item.<ns>.<chemin>` ou `block.<ns>.<chemin>` dans les `fr_fr.json` de :
    - (a) tous les jars de `mod/run/client/mods`, ou à défaut `mod/run/.env-cache/mods` ;
    - (b) `mod/libs/*.jar` (MineColonies) ;
    - (c) nos surcharges `src/main/resources/assets/*/lang/fr_fr.json`.
  - S'il ne trouve aucun jar de mod, il **échoue** avec le message « Aucun jar dans run/client/mods : lancez d'abord ./gradlew syncEnv (CLAUDE.md, étape 4) », et ne passe pas à vide, pour que le test ne dépende pas d'un état local implicite.
  - *(Révision, critique n° 13.)* Ce test tourne dans `test`, donc dans `build` : sur un clone ou un worktree sans `syncEnv`, `./gradlew build` échoue. C'est conforme à l'ordre du `CLAUDE.md` (`syncEnv` avant `build`), mais toute étape de vérification de ce chantier commence par `syncEnv` (tâche T0, puis T8 le relance si `mods.txt` a changé).
  - Il donne la liste des objets manquants par mod.
- **Limite** : un mod qui ne se sert pas de `item.<ns>.<chemin>` comme clé échapperait au test. On le complète par un contrôle dans le client : `I18n.exists(stack.getDescriptionId())` pour chaque offre, écrit dans le journal à la cible UiShot `boutique:*`. C'est un indicateur, non bloquant.
- **Surcharges** :
  - `assets/elemental_wizards_rpg/lang/fr_fr.json` (environ 34 clés) ;
  - `assets/sophisticatedbackpacks/lang/fr_fr.json` (`copper_backpack` : vérifier d'abord si la clé du mod est différente) ;
  - toutes les autres que le test trouvera.
  - Les noms français suivent ceux de la maquette, s'ils existent, et le vocabulaire vanilla. On n'invente pas de lore : ce sont des traductions littérales des noms anglais.

## 11. Clé `forgeron` (critère 7)

- C'est déjà fait (`1a9724ba`). Le GameTest `ServicesTests.onlyOneSmith` garde le forgeron.
- **Ce qu'on ajoute** :
  - `ShopBehaviour.register` note dans un ensemble `DUPLICATES` toute clé déjà présente **avec un comportement d'une autre classe**, et journalise un avertissement (le comportement ne change pas : le dernier enregistré gagne toujours). Ré-enregistrer la même clé avec la même classe est ignoré sans bruit.
  - *(Révision, critique n° 5.)* Raison : `BoutiquesTests.vendor()` appelle `Boutiques.register()` à chaque vendeur créé, ce qui ré-enregistre `crieur_marche`, `aubergiste` et tous les figurants. Avec la première version, `DUPLICATES` se remplissait dès qu'un test de `BoutiquesTests` avait tourné, et le résultat dépendait de l'ordre des tests. Avec la règle « même classe = pas un doublon », le ré-enregistrement des tests ne compte plus, et `banquier` (deux classes différentes) est bien attrapé. On ne change pas `BoutiquesTests` pour cela.
  - un GameTest `noVendorRegisteredTwice` exige que `DUPLICATES` soit vide.
- **Conséquence** : `banquier` est aujourd'hui enregistré deux fois (`cite/boutiques/Banquier`, avec un rayon de 4, et `cite/centre/Banquier`, avec un rayon de 6). On garde `centre/Banquier` (public, constante `VENDOR`, rayon des guichets), et on retire la ligne de `Boutiques.register` ainsi que la classe `boutiques/Banquier`.
  - Ce n'est pas une décision de jeu : les deux font la même chose, et l'ordre d'enregistrement décide aujourd'hui au hasard lequel répond.
  - On vérifie que les GameTests `theBankerOpensTheBankAtHisCounter` passent toujours.

## 12. Fichiers touchés (prévision)

**Nouveaux**
- `mod/src/main/java/fr/kodistan/interregne/rarete/{Rarete,RareteRegles,Raretes,RaretesCommande}.java`
- `mod/src/main/java/fr/kodistan/interregne/client/rarete/{RareteTooltip,RareteDecorator}.java`
- `mod/src/main/java/fr/kodistan/interregne/client/ui/{CatalogScreen,CatalogEntry,ItemSheet,PriceButton}.java`
- `mod/src/main/java/fr/kodistan/interregne/cite/jeux/Jetons.java`, `cite/shop/RecentSales.java`
- `mod/src/main/resources/data/interregne/data_maps/item/rarete.json` (généré)
- `mod/src/main/resources/assets/interregne/models/item/jeton.json`, `textures/item/jeton.png`, `art/jeton.bbmodel`
- `mod/src/main/resources/assets/<ns>/lang/fr_fr.json` (surcharges)
- `mod/tools/raretes/corrections.json`, `mod/docs/raretes/table.tsv`, `mod/docs/raretes/resume.txt`
- `mod/docs/maquette-boutiques.html`, copiée depuis `.claude/oneshot/cite-b2/maquette/` (fiche)
- `launcher/pack/config/kirriscasino.json`
- Tests : `src/test/.../rarete/RareteReglesTest`, `RareteDataMapTest`, `cite/shop/BoutiquesSansLegendaireTest`, `TraductionsBoutiquesTest`

**Modifiés**
- `client/cite/ShopScreen`, `ServiceScreen` et `ArcheryScreen`, `GameScreen` (prix), `client/blocks/BankScreen` et `MarketScreen`, `CounterScreen` (si besoin pour la banque)
- `cite/shop/ShopActionPayload`, `ShopStatePayload`, `ShopService`, `ShopBehaviour` ; `cite/services/ServiceActionPayload`, `ServiceStatePayload`, `AuctionHouse`, `Appraisal`, `Services`
- `cite/sud/SudShops` (`detail`, `service`), `cite/jeux/ChangeurBehaviour`, `CasinoImperial` (Javadoc), `Jeux` ; `cite/jeux/ArcheryStatePayload` (`shopCount`), `ArcheryService`
- `cite/boutiques/Boutiques` (banquier), suppression de `cite/boutiques/Banquier` ; `cite/boutiques/CrieurMarche` **n'est plus touché** (révision, Q5)
- `cite/services/ResaleStock` (`add` renvoie l'id du lot, `take`) ; `cite/CiteItems` (jeton dans l'onglet) ; `dev/gametest/SudShopTests` (chevaux)
- `launcher/serveur/config/kirriscasino.json` (nouveau), `launcher/serveur/LISEZMOI.md` ; `mod/env/mods.txt` (`client small-ships`)
- Tests en plus : `rarete/RareteTableTest`, `cite/jeux/KirriJetonsConfigTest` (trois fichiers)
- `client/dev/UiScenarios` (cibles), `DevOverrides` (sélection et ventes récentes factices)
- `tools/gen_boutiques.py` ; `data/interregne/cite_shops/{armurier,mage,croupier}.json` (régénérés)
- `assets/interregne/lang/{fr_fr,en_us}.json` (jeton, libellés)
- `mod/env/config/kirriscasino.json`, et l'index du pack du lanceur (`refresh-index.ps1`)
- GameTests : `JeuxTests`, `ShopTests`, `ServicesTests`, `BoutiquesTests` (si un test compte les offres)
- `mod/docs/outils-de-test.md` (nouvelles cibles UiShot, commande de raretés)

**Pas touchés** : `PortalScreen`, `GroupBoardScreen` (hors périmètre), tous les générateurs de la cité, `neo_version`.

## 13. Points d'extension

- `ShopBehaviour.service/detail` : un futur vendeur de services n'a qu'à les redéfinir.
- `Raretes.of` : point d'entrée unique, à utiliser par tout futur écran (butin de donjon, coffre de boss).
- `corrections.json` : Duncan corrige un objet sans toucher au code, puis on relance le générateur.
- `CatalogScreen` : un futur marchand (donjon, PvP) obtient la même interface avec un payload adapté.

## 14. Risques

| # | Risque | Parade |
|---|---|---|
| R1 | Les indices de stock se décalent quand on retire les 25 lignes (§6). | Accepté (alpha), et dit dans le rapport. Les mondes de test sont régénérés. |
| R2 | Sur le serveur de GameTests, des identifiants de la data map n'existent pas (mods absents). | Une condition `mod_loaded` par entrée hors vanilla et `interregne` (§4.3). On vérifie qu'aucune ligne `doesn't exist` n'apparaît dans `gametest.log`. |
| R3 | Le décorateur n'est pas appelé par un écran de mod qui dessine ses objets lui-même. | La capture `conteneur` le montre. Sinon, un mixin sur `AbstractContainerScreen.renderSlot` (§4.4). |
| R4 | La config Kirri n'arrive pas dans `run/gametest/config` (vérifié : `syncEnv` ne copie que vers `run/client/config`). | La preuve passe par un JUnit sur les deux fichiers versionnés, et par la capture du casino dans le client (§5). |
| R5 | Une couleur de nom ne prend pas, parce que le nom d'un mod a déjà son style. | On le vérifie à l'image dans les captures `inventaire` et `conteneur`, avec des objets de mods. Sinon, on reconstruit le nom en littéral coloré (sans perdre l'italique d'un nom personnalisé). |
| R6 | La fiche est trop étroite à l'échelle 4 pour l'infobulle réelle (bâtons à 8 lignes de sorts). | La fiche fait défiler son contenu. Sous 360 px, il n'y a pas de fiche, et l'infobulle de survol fait foi (§8.1). |
| R7 | Changer les payloads casse d'autres appels (UiShot, GameTests, `ArcheryScreen`). | On garde des constructeurs de compatibilité, comme `Row(index, item, price, stock)` aujourd'hui, et `compileJava` doit passer après chaque vague. |
| R8 | Blockbench (MCP) ne répond pas. | On le dit dans `questions`, sans repli par script, et le jeton reste non fini. |
| R9 | La règle des mots-clés classe mal des objets de mods (`frost` dans un nom de bloc décoratif, `royal`…). | Le marqueur « douteux » s'applique à tout ce qui n'est pas de l'équipement ni un matériau, et Duncan relit la table. |
| R10 | Le test de traduction dépend des jars synchronisés. | Il échoue clairement si les jars manquent. `syncEnv` est la reconstruction officielle (`CLAUDE.md`). |
| R11 | Le rachat récent pourrait servir d'exploit. | On rachète au prix reçu exactement, la liste est en mémoire, limitée à 6 ventes et 10 minutes, avec un identifiant stable et un `quote`. **À l'HdV, le rachat retire les unités du lot de `ResaleStock`, ou échoue** (§7.2, révision critique n° 1). Les GameTests `buyBackCostsWhatWasReceived` et `buyBackFailsWhenTheEmpireResoldIt` le vérifient. |
| R13 | « Tout vendre » à l'HdV vide le sac par accident, ou chasse les lots partagés de `ResaleStock`. | Barre d'action et prix par défaut exclus, confirmation à deux clics, `quote` sur le total, 12 lots nouveaux au plus (§7.2). Q7 à Duncan. |
| R14 | Acheter N lots contourne une limite vérifiée une seule fois (chevaux). | `maxCount` par comportement, `refuse` rappelé avant chaque lot (§7.2). GameTest `horsesAreBoughtOneAtATime`. |
| R15 | Les tables Kirri du serveur de playtest refusent les jetons. | `launcher/serveur/config/kirriscasino.json` et sa ligne dans `LISEZMOI.md` ; le JUnit lit les trois fichiers (§5). |
| R12 | La charge machine : un client pour UiShot, plus les GameTests et JUnit. | Tout passe par `heavy.sh`, une chose à la fois. Une seule session UiShot regroupe toutes les cibles et la commande de raretés si possible (la commande d'abord, puis le build, puis la session de captures). |

## 15. Découpage (révisé : 10 tâches)

*(Révision, critique n° 17.)* `syncEnv` devient la tâche T0, en tête : `captureConfig` (T2), `TraductionsBoutiquesTest` (T3) et le générateur (T8) en dépendent.

**Règle** : deux tâches sans lien de dépendance ne touchent jamais les mêmes fichiers. Les possessions ci-dessous sont exclusives ; une tâche qui a besoin d'un fichier d'une autre l'attend (`après`). Aucune clé de langue nouvelle en T6 et T7 : leurs textes restent des littéraux, comme les écrans actuels (seul T2 touche `assets/interregne/lang`). Toute commande Gradle passe sous `heavy.sh`, y compris `compileJava`, `test --tests …` et `captureConfig`.

| Tâche | Possède (crée ou modifie) | Après |
|---|---|---|
| **T0 Environnement** | `mod/env/mods.txt` (ligne `client small-ships`) ; `syncEnv`, puis `checkEnv` | — |
| **T1 Raretés, cœur** | `rarete/{Rarete,RareteRegles,Raretes}.java` (data map enregistrée par `@EventBusSubscriber` dans `Raretes`), `mod/tools/raretes/corrections.json`, `RareteReglesTest` | — |
| **T2 Jetons, légendaires, Kirri, HdV refus** | `cite/jeux/{Jetons,ChangeurBehaviour,CasinoImperial,Jeux}.java`, `cite/CiteItems.java`, `cite/services/Appraisal.java` (jeton, sacs à dos), modèle, texture et `.bbmodel` du jeton, `assets/interregne/lang/{fr_fr,en_us}.json`, `tools/gen_boutiques.py`, `data/interregne/cite_shops/*.json` (régénérés), `mod/env/config/kirriscasino.json`, `launcher/pack/config/kirriscasino.json`, index du pack (`refresh-index.ps1`), `launcher/serveur/config/kirriscasino.json`, `launcher/serveur/LISEZMOI.md`, `KirriJetonsConfigTest`, `BoutiquesSansLegendaireTest`, `dev/gametest/JeuxTests.java` | T0 (`captureConfig`), T1 (test) |
| **T3 Traductions** | `assets/<ns>/lang/fr_fr.json` hors `interregne`, `TraductionsBoutiquesTest` | T0 |
| **T4 Serveur des boutiques** | `cite/shop/{ShopActionPayload,ShopStatePayload,ShopService,ShopBehaviour,RecentSales}.java`, `cite/services/{ServiceActionPayload,ServiceStatePayload,AuctionHouse,ResaleStock,Services}.java`, `cite/sud/SudShops.java`, `cite/boutiques/Boutiques.java` et suppression de `cite/boutiques/Banquier.java`, `cite/jeux/{ArcheryStatePayload,ArcheryService}.java`, `dev/gametest/{ShopTests,ServicesTests,SudShopTests}.java` ; garde les signatures à un lot (R7) | — |
| **T5 Client raretés et générateur** | `client/rarete/{RareteTooltip,RareteDecorator}.java`, `rarete/RaretesCommande.java`, `data/interregne/data_maps/item/rarete.json` (version d'attente à 3 entrées), `RareteDataMapTest`, `RareteTableTest` | T1 |
| **T6 Écrans à catalogue** | `client/ui/{CatalogScreen,CatalogEntry,ItemSheet,PriceButton}.java`, `client/cite/{ShopScreen,ServiceScreen}.java`, `client/dev/{UiScenarios,DevOverrides}.java` (toutes les cibles nouvelles, dont `inventaire`, `conteneur`, `casino`), `mod/docs/maquette-boutiques.html` | T1, T4, T5 (`RareteTooltip.ligne`) |
| **T7 Banque, marché, tir** | `client/blocks/{BankScreen,MarketScreen,CounterScreen}.java`, `client/cite/{ArcheryScreen,GameScreen}.java` ; reprend `client/dev/UiScenarios.java` après T6 (cible `tir-occupe`) | T6 |
| **T8 Génération et vérification lourde** | `rarete.json` (régénéré), `mod/docs/raretes/{table.tsv,resume.txt}`, planches dans `mod/docs/oneshot/cite-b2c/`, `mod/docs/outils-de-test.md` ; `syncEnv` si `mods.txt` a changé, build, commande de raretés dans le client, JUnit, GameTests, session UiShot complète (2, 3, 4 et 1024×768@3 pour l'étroit), casino, jeton en main, au sol et dans l'inventaire, `checkEnv` | T0 à T7 |
| **T9 Rapport** | rapport de B2c et récapitulatif B2a, B2b, B2c (critère 9), posté dans le chat (mémoire `feedback-no-md-to-read`) | T8 |

Vagues qui en découlent : T0, T1 et T4 tout de suite ; T3 après T0 ; T2 après T0 et T1 ; T5 après T1 ; T6 après T1, T4 et T5 ; T7 après T6 ; puis T8, puis T9. T2, T3, T4 et T5 peuvent tourner ensemble : leurs fichiers sont disjoints. Les tâches lourdes passent une à une par le verrou.

## 16. Comment chaque critère de « fini » sera prouvé

| # | Critère | Preuve | Où on la lit |
|---|---|---|---|
| 1 | Les 5 écrans d'après la maquette | Les cibles UiShot du §8.5 aux échelles 2, 3 et 4 (et 1024×768@3 pour l'étroit), avec `Layout problems: 0`. Les planches regardées par l'agent. Les GameTests du §7 pour la quantité, le rachat et « Tout vendre ». | `run/client/uishot/done.txt`, planches dans `mod/docs/oneshot/cite-b2c/`, `gametest.log` |
| 2 | Traductions | `TraductionsBoutiquesTest` au vert, avec 0 objet sans clé `fr_fr` | sortie de `./gradlew test` |
| 3 | Jetons | Le GameTest « 10 Couronnes → 10 jetons → 10 Couronnes », le JUnit de config Kirri, le refus de l'HdV, les captures `casino` et machine à sous, le jeton vu en main, au sol et dans l'inventaire (capture) | `gametest.log`, captures |
| 4 | Aucun légendaire | `BoutiquesSansLegendaireTest`, et un comptage de 0 sur `grep -c "aether\|aeternium" cite_shops/*.json` | sortie du test |
| 5 | Raretés | `RareteReglesTest` et `RareteDataMapTest`, les captures `inventaire` et `conteneur` (cadre, nom coloré, ligne « Rareté »), la table `mod/docs/raretes/table.tsv` jointe, les objets de donjon en légendaire | sortie des tests, captures, table |
| 6 | Marché sans bandeau ni bas de page | UiShot `block:market` aux échelles 2, 3 et 4 | captures |
| 7 | Une seule clé `forgeron` | `onlyOneSmith` et `noVendorRegisteredTwice` au vert | `gametest.log` |
| 8 | Build, JUnit, GameTests, `checkEnv` | `./gradlew build`, `test`, `runGameTestServer` (0 échec) et `checkEnv` sans `PROBLÈME`, tous lancés sous `heavy.sh` | journaux |
| 9 | Rapport des trois chantiers | Le rapport final (branches empilées B2a, puis B2b, puis B2c, ordre de merge, piège des PR empilées de la mémoire `project-alpha-status`, ce qui est fait, ce qui n'est pas vérifié, et les questions sans doublon) | rapport |

Rien de tout cela n'est un test en jeu par un humain : le rapport le dit.

## 17. Questions pour Duncan (à remonter, pas à trancher)

- **Q1 (réservée)** : le classement des objets propres au projet, mods `interregne` **et `donjon`**, autres que le grappin, le paravoile et la cape lestée (couronnes et lingots, caisses, blocs de la cité, bannières ; côté `donjon` : ancrage, banc, casier, cadran, bouches, clés, œufs…). La table les marque tous « à classer ».
- **Q2 (réservée)** : les objets que les règles classent de façon douteuse. Ils sont listés dans `resume.txt`, par exemple `minecraft:iron_bars`, `golden_carrot`, `diamond_horse_armor`, et les blocs décoratifs de mods qui contiennent `frost` ou `royal`.
- **Q3** : la ligne « Rareté : Commun » sur les objets communs. *(Révisé.)* On suit la spécification et on l'affiche ; faut-il la retirer pour alléger les infobulles ?
- **Q4** : la saisie libre du montant à la banque, absente de la maquette. Proposition : la garder sous la grille des montants.
- **Q5** : la « ligne de bas de page » du marché. Le `hero` de `MarketScreen` est retiré. Le texte de la spécification correspond aussi à deux lignes de **chat** du crieur (`CrieurMarche`) ; *(révisé)* on n'y touche pas : faut-il aussi les retirer du crieur ?
- **Q6** : les stocks des boutiques dans les mondes déjà joués (indices décalés, R1). On accepte (alpha).
- **Q7** *(nouvelle)* : le périmètre de « Tout vendre » à l'HdV. Proposition appliquée : sac sans la barre d'action ni l'objet tenu, seulement les objets listés ou couverts par un tag de la table de rachat, confirmation à deux clics, 12 lots nouveaux au plus. Faut-il l'élargir ou le restreindre ?
- **Q8** *(nouvelle)* : `small-ships` ajouté en `client` dans `env/mods.txt` pour que la table de rareté couvre ses objets (il est dans le pack, absent du client de dev). À garder ?
- **Q9** *(nouvelle, constat)* : les couleurs de rareté ne s'appliquent ni au nom affiché au-dessus de la barre d'action, ni aux noms dans le chat (couleur vanilla). Faut-il un mixin pour ces deux endroits ?

## 18. Révision après critiques (2026-12-09)

Les 23 critiques reçues, dans leur ordre. Les numéros sont ceux cités dans le texte (« révision, critique n° … »).

| # | Critique | Verdict | Où |
|---|---|---|---|
| 1 | Le rachat à l'HdV duplique les objets (la pile reste dans `ResaleStock`) | **Retenue, bloquante.** Vérifié : `AuctionHouse.sell` fait `ResaleStock.get(...).add(sold)`, et `add` fusionne dans un lot existant. Le rachat retire les unités du lot ou échoue. La phrase « aucun gain possible » était fausse pour l'HdV. En boutique, pas de duplication (vérifié : `ShopService.sell` ne stocke rien). | §7.2, R11 |
| 2 | « Tout vendre » à l'HdV vend presque tout le sac, sans `quote`, et chasse des lots partagés | Retenue. Vérifié : `Appraisal.unit` retombe sur `table.base()`, `items` = 36 cases, `MAX_LOTS = 80` avec `removeFirst`. Périmètre restreint par défaut, Q7. | §7.1, §7.2, §8.2, R13 |
| 3 | N lots contournent la limite de chevaux | Retenue. Vérifié : `refuse` une fois, `deliver` fait apparaître un cheval par appel. `maxCount`, `refuse` avant chaque lot. | §7.2, R14 |
| 4 | La config Kirri n'atteint pas le serveur de playtest | Retenue. Vérifié : `launcher/serveur/config` n'a que deux `.toml`. Fichier ajouté, `LISEZMOI.md`, JUnit sur trois fichiers. | §5, R15 |
| 5 | `noVendorRegisteredTwice` échouerait à cause de `BoutiquesTests.vendor()` | Retenue. Vérifié l. 61. Même classe = pas un doublon. | §11 |
| 6 | Le générateur ne voit pas tous les mods du pack | Retenue. Comparaison faite ; `small-ships` ajouté, les autres listés et contrôlés par jar. | §4.3, Q8 |
| 7 | Les sacs à dos pleins vendus comme vides | Retenue (plausible). Refus par espace de noms. | §5 |
| 8 | `BUY_BACK` par place dans la liste | Retenue. Identifiant stable et `quote`. | §7.1, §7.2 |
| 9 | Le GameTest des jetons doit lire `Wallet.value` | Retenue. | §5 |
| 10 | Le cadre à z+200 recouvre le nombre | Retenue. z+190 ; limite des couleurs hors infobulle dite (Q9). | §4.4 |
| 11 | Data map trop lourde, `mod_loaded` approximatif | Retenue. Non communs seulement, `item_exists` (vérifié dans les sources 21.1.216). | §4.3, §4.5 |
| 12 | La fiche montre deux fois la rareté | Retenue pour la ligne de rareté ; **écartée pour la mention « abîmé »**, qui ne fait pas doublon avec l'étiquette et informe le joueur. | §8.2 |
| 13 | `TraductionsBoutiquesTest` fait échouer `build` sans `syncEnv` | Retenue : message explicite, `syncEnv` en tête (T0). | §10 |
| 14 | Rachat HdV sans retrait de `ResaleStock` (doublon de la n° 1) | Retenue, traitée avec la n° 1 ; GameTests en plus. | §7.2 |
| 15 | Seuils ambigus, fiche qui cache le bouton à l'échelle 4 | Retenue. Vérifié : cadre 372×236. Seuils sur `w`, pied de fiche fixe. | §8.1, §8.2 |
| 16 | La couleur du nom ne prend pas sur un nom déjà coloré | Retenue. `tooltip.get(0).copy().withColor(c)`. | §4.4 |
| 17 | `syncEnv` absent du découpage, `captureConfig` copie tout | Retenue. T0, et seul `kirriscasino.json` est commité. | §5, §15 |
| 18 | Les objets `donjon` autres que les trois sont une décision réservée | Retenue. Vérifié dans le jar (ancrage, banc, casier, cadran, bouches…). | §4.2, Q1 |
| 19 | Toucher au chat du crieur sort du périmètre ; « Trésor + bourse » perdu | Retenue. Le crieur n'est plus touché (Q5), l'information « trésor + bourse » passe dans la ligne des têtes. | §8.4 |
| 20 | Masquer la ligne « Rareté » des communs s'écarte de la spécification | Retenue. On suit la spécification, Q3 inversée. | §4.4, Q3 |
| 21 | Cibles UiShot mal nommées, `hover=` unique | Retenue. Vérifié : cible `services`, `hover` global. Survol calculé par la cible. | §8.5, §9 |
| 22 | Jeton absent de tout onglet ; `Icon.of` n'est pas plat | Retenue. Vérifié : `displayItems` lit `CiteItems.all()` ; `Icon.of` appelle `renderItem`. | §5, §8.2 |
| 23 | `gazebos` hors du générateur | Vérifiée et **sans effet** : le jar `gazebo-neoforge-2.2.0` n'a aucun modèle d'objet (génération de villages seulement). Dit dans la table. | §4.3 |

Aucune critique n'a été écartée en entier : la n° 12 l'est en partie, la n° 23 est sans conséquence après vérification, et la n° 14 double la n° 1.
