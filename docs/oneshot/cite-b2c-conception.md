# Conception : chantier B2c « interfaces des boutiques, raretés et jetons »

Branche `feature/cite-b2c`, tirée de `feature/cite-b2b` (`107155a7`). Références : la fiche `.claude/oneshot/cite-b2c/fiche.md`, la spécification `.claude/oneshot/cite-b2/interfaces-boutiques.md` (validée par Duncan le 2026-12-08) et la maquette `.claude/oneshot/cite-b2/maquette/maquette-boutiques.html` (avec `template2.html` et `build_data.py`, qui contiennent la logique de la maquette et les règles de rareté en Python).

Ce document a été écrit après une lecture du code, sans build ni lancement du jeu.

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

Le worktree n'a pas encore de `run/client/mods` : le premier passage lourd est `./gradlew syncEnv`.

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
5. **Objets du mod `interregne`** : on applique la règle, et **toutes** les lignes sont marquées « à classer avec Duncan » (décision réservée). Seuls les trois objets de donjon sont tranchés.

La fonction renvoie `(Rarete, String regle)`, pour que la table dise pourquoi chaque objet a sa rareté.

### 4.3 Le générateur

- `/interregne raretes generer`, enregistré seulement hors production (`!FMLEnvironment.production`, comme les autres outils de dev), et lancé dans le **client** : le serveur intégré y voit tous les objets du pack, mods côté client compris. On le déclenche par UiShot (`commands=interregne raretes generer` et `screen=none`), ce qui ne demande aucune nouvelle mécanique de lancement.
- La commande parcourt `BuiltInRegistries.ITEM` et lit les catalogues avec `ShopCatalogs`, déjà chargés côté serveur.
- Elle écrit dans `<gameDir>/../../src/main/resources/data/interregne/data_maps/item/rarete.json` (le `gameDirectory` vaut `mod/run/client`) et dans `../../docs/raretes/`.
- **Toutes** les entrées sont écrites, communs compris : c'est ce qui fait « couvrir tout le pack », et la commande affiche `N objets, 0 sans entrée`.
- Une entrée d'un espace de noms autre que `minecraft` et `interregne` est écrite avec une condition : `{"value": "rare", "neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "<ns>"}]}`.
  - Vérifié dans les sources 21.1.216 : `DataMapLoader.resolve` journalise une **erreur** par identifiant inconnu (sans arrêter le chargement). Le serveur de GameTests ne charge que Kirri, et le serveur dédié n'a pas les mods côté client : sans condition, il y aurait des centaines d'erreurs.
- On ne lance la commande qu'une fois les corrections écrites. La table produite est relue (critère 5, « sa table est relue ») et jointe au rapport, avec dans le chat un résumé par mod et par rareté et la liste des objets douteux.

### 4.4 Le client

- **Infobulle** (`RareteTooltip`, `ItemTooltipEvent`, priorité `LOW` pour passer après les mods qui renomment) :
  - la ligne 0 devient `Component.empty().append(nom).withColor(couleurInfobulle)` (avec `withColor` sur le composant racine, plus une copie des enfants sans couleur propre si la couleur ne prend pas : à vérifier à l'image, car un nom de mod peut porter sa propre couleur) ;
  - on insère en ligne 1 `Rareté : Rare`, dans la couleur de la rareté ;
  - un objet abîmé (`DamagedGearTooltip`) garde son nom en rouge, qui a priorité, et la ligne de rareté s'ajoute sous la mention « abîmé ». Les deux handlers sont ordonnés : `DamagedGearTooltip` en `NORMAL`, la rareté en `LOW`, et la rareté ne recolore pas un nom déjà rouge.
  - Les objets communs n'ont pas de ligne « Rareté », pour ne pas alourdir toutes les infobulles du jeu. **Écart à faire valider** : la spécification dit « avec une ligne Rareté en dessous » sans exception (question Q3).
- **Cadre** (`RareteDecorator`) : sur `RegisterItemDecorationsEvent`, on enregistre le même décorateur pour **chaque** objet de `BuiltInRegistries.ITEM`.
  - C'est l'API prévue : le décorateur passe partout où le jeu appelle `renderItemDecorations`, c'est-à-dire tous les `AbstractContainerScreen` (vanilla et mods), la barre d'action, et nos grilles.
  - Il dessine un cadre de 1 px aux bords de la case de 16×16 à z+200 (au-dessus de l'objet, sous le nombre), et rien pour un objet commun.
  - Le légendaire scintille : alpha 0,6 à 1,0 sur une période de 1,5 s (`Util.getMillis()`), avec un pixel clair qui fait le tour.
  - **Limite connue** : un écran qui dessine les objets sans appeler `renderItemDecorations` n'aura pas de cadre. On n'ajoute pas de mixin sur `AbstractContainerScreen.renderSlot` sauf si la capture d'un conteneur d'un autre mod montre qu'il manque (dans ce cas : mixin `@Inject` en tête de `renderSlot`, cadre derrière l'objet).
- **Boutiques** : les noms sur parchemin prennent la couleur parchemin de la rareté, les pastilles comptent et filtrent par rareté, et la fiche affiche une étiquette de rareté. Tout vient de `Raretes.of`.

### 4.5 Preuves (critère 5)

- JUnit `RareteReglesTest` :
  - un cas par règle (aether, netherite, diamond, iron, ruby, tenues de rang 1 et 2, `iron_bars` douteux, prix à 399, 400, 1 499 et 1 500) ;
  - les livres : Raccommodage épique, Tranchant V épique, Tranchant IV rare, Tranchant III peu commun, Aqua affinité I rare, Châtiment ×2 (max 2) rare ;
  - les corrections : `donjon:*` légendaire ;
  - un livre à plusieurs enchantements garde le maximum.
- JUnit `RareteDataMapTest` : le fichier généré se lit, n'a pas de valeur inconnue, et contient les trois `donjon:*` en `legendaire`.
- UiShot `inventaire` (InventoryScreen vanilla) et `conteneur` (§9), avec `hover=` sur une case rare : on voit le cadre, le nom en couleur et la ligne « Rareté ».
- `mod/docs/raretes/table.tsv` jointe au rapport.

## 5. Jetons et casino (critère 3)

- **Objet** : `Jetons.JETON = ITEMS.register("jeton", () -> new Item(new Item.Properties()))`, empilable par 64.
  - Il va dans l'onglet « Cité impériale » (`KitBlocks.TAB`), puisque le casino fait partie de la cité (règle des onglets du `CLAUDE.md`).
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
- **Kirri** : dans `mod/env/config/kirriscasino.json`, `currency`, `acceptedMaterials` et `slotMaterial` passent à `interregne:jeton`, et rien d'autre ne change.
  - La procédure de la fiche : modifier la config du client du worktree (`run/client/config/kirriscasino.json`), lancer `./gradlew captureConfig`, puis vérifier que `mod/env/config/kirriscasino.json` est bien celui qui a changé.
  - On crée `launcher/pack/config/kirriscasino.json` (même contenu), puis on lance `launcher/scripts/refresh-index.ps1` en PowerShell (léger, mais il réécrit l'index du pack : commiter le résultat).
  - `syncEnv` ne recopie `env/config` que vers `run/client/config` (`env.gradle`, `cfgDest`) : le serveur de GameTests ne voit pas la config du pack (risque R4).
- **Le mod accepte-t-il un objet qui n'est pas un lingot ?** Oui, en pratique : il prend aujourd'hui `interregne:couronne`, qui n'est pas un lingot (`acceptAllIngots=false`, `allowAnyMaterial=false`). On le vérifie à la capture du casino.

**Preuves** :

- GameTest `JeuxTests.dixCouronnesDixJetonsDixCouronnes`, qui remplace `theChangerExchangesAtParAndKeepsTheSingleCoins` :
  1. un joueur avec 10 Couronnes achète le lot de 10 jetons, et vérifie : 0 Couronne, 10 jetons ;
  2. il vend 10 lots de 1 (une action avec quantité 10), et vérifie : 10 Couronnes, 0 jeton ;
  3. il vérifie que `Wallet.value` n'a jamais compté les jetons.
  - `theChangerRefusesWhatThePurseCannotPay` est adapté aux jetons.
- JUnit `KirriJetonsConfigTest` : il lit `mod/env/config/kirriscasino.json` et `launcher/pack/config/kirriscasino.json`, et exige `interregne:jeton` dans `currency`, `slotMaterial` et `acceptedMaterials` (seule valeur), dans les deux fichiers. On n'écrit pas de GameTest par réflexion sur `CasinoConfig` : le serveur de GameTests ne reçoit pas la config du pack (R4).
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

- `ShopActionPayload(entity, action, index, count)` : `count` vaut 1 par défaut (Maj+clic, bouton de la fiche), jusqu'à MAX.
  - Nouvelles actions : `SELL_ALL` (tout ce que le vendeur rachète), `BUY_BACK` (`index` = place dans la liste des ventes récentes).
- `ShopStatePayload` gagne :
  - `vendor` (id), pour l'en-tête, le visage et le nom de l'onglet ;
  - par ligne : `service` (bool), `detail` (texte calculé par le comportement, par exemple « Pioche en fer, usée à 63 % ») et `restockMinutes` ;
  - `recent` : les ventes récentes (`stack`, prix reçu).
- `ServiceActionPayload` gagne les actions `SELL_ALL` et `BUY_BACK`. `quote` reste la garde contre un prix qui change.
- `ServiceStatePayload` gagne `recent`. `second` reste la liste des cases du sac qu'on peut vendre (`index` = case). Le client compose la grille du sac (27 + 9 cases) depuis l'inventaire local, et pose le prix venu du serveur sur les cases listées.

### 7.2 Logique

- **Quantité** (`ShopService.buy(player, vendor, index, count)`) :
  - `count` est borné à 1..64, et au stock restant si l'offre est limitée ;
  - prix total = `behaviour.price × count`, payé **en une fois** (on refuse tout, ou on fait tout) ;
  - livraison : `count` copies (le reste tombe au sol, comme aujourd'hui) ;
  - un service (`service=true`) n'accepte que `count=1`.
- **Vente de N lots** : on vérifie qu'on a `N × quantité`, on retire, on paie.
- **`SELL_ALL`** : pour chaque ligne de rachat, on vend `floor(possédé / quantité)` lots. Le résultat est une notice unique « Tout vendu : +X ».
- **Rachat récent** (`cite/shop/RecentSales`, en mémoire, non persisté) :
  - les 6 dernières ventes par joueur et par vendeur, pendant 10 minutes, effacées à la déconnexion ;
  - racheter coûte **exactement** le prix reçu, et rend la pile vendue (composants compris) ;
  - aucun gain possible, puisqu'on rachète au prix reçu ;
  - c'est le même mécanisme pour l'HdV (`AuctionHouse`) et pour les boutiques.
- **Service et détail** : deux nouvelles méthodes par défaut de `ShopBehaviour`.
  - `boolean service(offer)` : vrai si l'offre a un `custom_data.service` ou si sa catégorie est « Services ». Cela couvre la nuitée de l'aubergiste et les deux réparations du forgeron.
  - `String detail(player, vendor, offer)` : vide par défaut. `SudShops.Smith` décrit l'objet tenu et son usure, en reprenant ses propres calculs de prix (aucune statistique inventée).

**Preuves** : GameTests dans `ShopTests` et `ServicesTests`.

- `buyThreeLotsPaysThreeTimesAtOnce` : l'achat de 3 lots coûte 3 fois le prix en une fois, et un achat qui dépasse la bourse ne prend rien ;
- `sellAllEmptiesWhatTheVendorBuys` ;
- `buyBackCostsWhatWasReceived` (boutique et HdV) ;
- `aServiceIsBoughtOnce`.

## 8. Écrans (critère 1)

### 8.1 Dispositions et seuils

Le cadre fait au plus 560×300 (`ParchmentScreen`). La configuration de Duncan, la plus serrée, est 1553×1011 à l'échelle 4, soit environ 388×252 px d'interface.

| Région | Large (≥ 470 px) | Moyen (360-469) | Étroit (< 360) |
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
- **Fiche** :
  - un piédestal (`renderItem` sous `pose().scale(2)`, ou 3 en large) avec un halo de la couleur du cadre ;
  - l'étiquette de rareté et le stock ;
  - le nom dans la couleur parchemin de la rareté ;
  - puis l'**infobulle réelle** : `Screen.getTooltipFromItem(mc, stack)` sans la ligne 0 (le nom est déjà affiché), avec ses couleurs, en défilement si elle est longue ;
  - puis l'**écart avec l'équipement**, s'il s'agit d'une arme ou d'une armure : pour le groupe d'emplacement de l'objet (`ATTRIBUTE_MODIFIERS`), on fait la somme par attribut de l'offre moins celle de la pièce portée dans cet emplacement (ou en main principale pour une arme), avec une ligne par attribut qui change : « +2 Armure » en vert, « −1,5 Dégâts d'attaque » en rouge. Seuls les modificateurs réels sont lus, on n'invente aucune statistique ;
  - puis « Réassort : N min après la dernière vente » si l'offre a un `restockMinutes` ;
  - puis la quantité −/+/MAX (MAX = min(stock, ce que la bourse paie, 64)) ;
  - puis le bouton à prix : « Acheter », « Réparer » ou « Réserver », avec le total. Si le joueur n'a pas de quoi payer, le bouton est gris et affiche `a / coût` en rouge, avec « Il manque N couronnes » dessous ;
  - puis « Il vous restera N ».
- **Onglet de vente** (Revendre, Encaisser, « Vendre à l'Empire ») :
  - le sac en grille, 27 cases plus 9 cases de barre d'action, chaque case avec son prix (`+N`, ou `—`), vert si on peut la vendre ;
  - puis le bouton « Tout vendre +N » ;
  - puis, en boutique, la grille de « Ce qu'il rachète », avec les lots ;
  - la fiche de vente affiche « Rachète par lots de q », le nombre possédé, la quantité et le bouton « Vendre q +N ».
- **En-tête** : le visage du vendeur, tiré de sa skin (`textures/entity/vendeur/<id>.png`, tête et chapeau, 8×8 agrandis), son nom et sa ligne. La bourse est déjà dessinée par `ParchmentScreen.drawWallet`.
- **Modèles 3D** : toutes les icônes d'objets passent par `GuiGraphics.renderItem` (ItemRenderer, donc les BEWLR et les modèles GeckoLib et Sophisticated rendent en relief). On n'utilise **jamais** `Icon.of`, qui est une texture plate, pour une offre.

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
  - les têtes de colonnes deviennent CAISSE, STOCK IMPÉRIAL et SUR VOUS ;
  - le stock a une petite barre, ambre et « bas ↑ » sous le seuil ;
  - les deux boutons passent par `PriceButton` (« Vendre N », « Acheter N », avec `a / coût` en rouge si la bourse ne suffit pas) ;
  - l'astuce « Maj : par 4 » passe dans le survol du bouton Acheter.
  - **Ligne de bas de page** : elle n'existe pas dans `MarketScreen`. Le texte « Pour les grosses cargaisons… » et la phrase « L'Empire vend cher… » sont des lignes de **chat** du crieur (`CrieurMarche.interact`). Lecture retenue : on retire ces deux lignes du crieur et on garde le reste de son annonce (Q5).
- **Tir** : deux colonnes au-delà de 300 px, une seule en dessous.
  - Gauche : une carte d'introduction avec l'icône de cible et le texte de la maquette (« 3 s pour vous placer, puis 60 s de tir… séries jusqu'à ×5 »), vérifié dans `ArcheryGame` : `WARMUP = 60` ticks, `DURATION = 1200` ticks, `STREAK_CAP = 5`. Les chiffres sont lus dans ces constantes, pas recopiés, puis les puces Record et « Votre meilleur », la carte de prime, un grand bouton « Jouer » avec son prix, la raison dessous, et le bouton « Équipement du maître archer (N) ».
  - Droite : « Meilleurs tireurs » avec les médailles, et la ligne du joueur sur fond bleu. Le nom du joueur est comparé côté client, sans changer le payload. Le nombre d'articles de l'équipement exige un champ `shopCount` dans `ArcheryStatePayload`, rempli côté serveur depuis `ShopCatalogs.get("maitre_archer")`.

### 8.5 Preuves (critère 1)

- Les cibles UiShot existantes sont mises à jour, et chacune passe aux tailles `1553x1011@4,1553x1011@3,1553x1011@2` (critère : 2, 3 et 4), plus `854x480@2` pour l'étroit. La liste complète :
  - `boutique:armurier`, `boutique:mage`, `boutique:enchanteur` (liste de livres), `boutique:apothicaire` (potions), `boutique:marchand_bazar` (sacs à dos 3D), `boutique:forgeron` (services en cartes), `boutique:aubergiste` (nuitée), `boutique:palefrenier` (chevaux en liste), `boutique:croupier`, `boutique:maitre_archer` ;
  - chaque vendeur avec ses variantes `-riche` et `-revente`, plus une variante `-fiche` (article sélectionné, `DevOverrides`) et `-rachat` (bande de rachat remplie) ;
  - `services:hdv` et `services:hdv-vente` ;
  - `block:bank` et `block:market` ;
  - `tir` et `tir-occupe`.
- Il faut `Layout problems: 0` dans `done.txt` : aucune ligne `!` (`cut`, `cropped`, `offscreen`, `overlap`, `on item`).
- On regarde les images soi-même, assemblées en planches de 4 (PIL), en vérifiant à l'échelle 4 que rien n'est tronqué.
- Les noms anglais restants se voient sur les planches, et le test du §10 les attrape.

## 9. Captures d'inventaire (preuves du critère 5)

- `inventaire` : `commands=give @p donjon:grappin;give @p minecraft:netherite_sword;give @p minecraft:diamond_helmet;give @p minecraft:iron_pickaxe;give @p minecraft:enchanted_book[stored_enchantments={levels:{"minecraft:mending":1}}];give @p minecraft:golden_apple`, puis `InventoryScreen` en survie (la cible bascule le mode de jeu si besoin), avec `hover=` sur le grappin.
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
  - S'il ne trouve aucun jar de mod, il **échoue** avec le message « lancez ./gradlew syncEnv » (et ne passe pas à vide), pour que le test ne dépende pas d'un état local implicite.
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
  - `ShopBehaviour.register` note toute clé déjà présente dans un ensemble `DUPLICATES`, et journalise un avertissement (le comportement ne change pas : le dernier enregistré gagne toujours) ;
  - un GameTest `noVendorRegisteredTwice` exige que `DUPLICATES` soit vide après le setup.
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
- `cite/boutiques/Boutiques` (banquier), suppression de `cite/boutiques/Banquier` ; `cite/boutiques/CrieurMarche` (deux lignes)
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
| R11 | Le rachat récent pourrait servir d'exploit. | On rachète au prix reçu exactement, et la liste est en mémoire, limitée à 6 ventes et 10 minutes. Le GameTest le vérifie. |
| R12 | La charge machine : un client pour UiShot, plus les GameTests et JUnit. | Tout passe par `heavy.sh`, une chose à la fois. Une seule session UiShot regroupe toutes les cibles et la commande de raretés si possible (la commande d'abord, puis le build, puis la session de captures). |

## 15. Découpage proposé (10 tâches au plus)

| Vague | Tâche | Contenu | Dépend de |
|---|---|---|---|
| 1 | T1 Raretés, cœur | `rarete/*` sauf la commande, JUnit des règles, enregistrement de la data map, `corrections.json` | |
| 1 | T2 Jetons et légendaires | objet jeton (Blockbench), `gen_boutiques.py` (25 lignes en moins, croupier en jetons), régénération, `ChangeurBehaviour`, `Appraisal`, config Kirri (env, lanceur, index), `BoutiquesSansLegendaireTest` (a besoin de `RareteRegles` : arrive après T1, ou dans la même session) | T1 (test) |
| 1 | T3 Traductions | surcharges `fr_fr`, `TraductionsBoutiquesTest` | |
| 1 | T4 Serveur boutiques | payloads, quantité, `SELL_ALL`, `RecentSales`, `service/detail`, `ArcheryStatePayload.shopCount`, détection des doublons de `ShopBehaviour` et banquier, GameTests du §7 et du §11 | |
| 2 | T5 Client raretés | `RareteTooltip`, `RareteDecorator`, `RaretesCommande` (générateur), cibles `inventaire` et `conteneur` | T1 |
| 2 | T6 CatalogScreen | `CatalogScreen`, `CatalogEntry`, `ItemSheet`, `PriceButton` ; `ShopScreen` et `ServiceScreen` réécrits ; `DevOverrides` et cibles UiShot | T1, T4 |
| 2 | T7 Banque, marché, tir | les trois écrans du §8.4, avec `PriceButton` (à prendre de T6 : la même session, ou T6 en premier), crieur | T6 (`PriceButton`) |
| 3 | T8 Génération et vérification lourde | build, puis lancement de la commande de raretés dans le client, commit de la data map et de la table, JUnit, GameTests, session UiShot complète (2, 3 et 4), capture du casino, `checkEnv` | tout |
| 3 | T9 Rapport | rapport de B2c et récapitulatif de B2a, B2b et B2c (critère 9) | T8 |

Les tâches T1 à T4 touchent des fichiers disjoints, sauf T2, qui lit `RareteRegles`. Si les tâches tournent en parallèle, T2 écrit son test en dernier. Aucune tâche de la vague 1 ne lance de tâche lourde, à part `compileJava`, avec le verrou.

## 16. Comment chaque critère de « fini » sera prouvé

| # | Critère | Preuve | Où on la lit |
|---|---|---|---|
| 1 | Les 5 écrans d'après la maquette | Les cibles UiShot du §8.5 aux échelles 2, 3 et 4 (et 854×480@2), avec `Layout problems: 0`. Les planches regardées par l'agent. Les GameTests du §7 pour la quantité, le rachat et « Tout vendre ». | `run/client/uishot/done.txt`, planches dans `mod/docs/oneshot/cite-b2c/`, `gametest.log` |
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

- **Q1 (réservée)** : le classement des objets propres au mod `interregne`, autres que ceux de donjon (couronnes et lingots, caisses, blocs de la cité, bannières…). La table les marque tous « à classer ».
- **Q2 (réservée)** : les objets que les règles classent de façon douteuse. Ils sont listés dans `resume.txt`, par exemple `minecraft:iron_bars`, `golden_carrot`, `diamond_horse_armor`, et les blocs décoratifs de mods qui contiennent `frost` ou `royal`.
- **Q3** : la ligne « Rareté : Commun » sur les objets communs. Proposition : ne pas l'afficher.
- **Q4** : la saisie libre du montant à la banque, absente de la maquette. Proposition : la garder sous la grille des montants.
- **Q5** : le « bandeau » et la « ligne de bas de page » du marché. Dans le code, le bandeau est le `hero` de `MarketScreen`, et le texte de la spécification correspond aux lignes de **chat** du crieur. Lecture retenue : on retire le `hero`, et ces deux lignes du crieur.
- **Q6** : les stocks des boutiques dans les mondes déjà joués (indices décalés, R1). On accepte (alpha).
