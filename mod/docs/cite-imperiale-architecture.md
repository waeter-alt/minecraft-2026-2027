# Cité impériale : architecture du code

Comment le code de la cité est découpé, et comment chaque chantier (palais, place, église, boutiques, murailles, décor, hors les murs…) y ajoute son travail **sans toucher à celui des autres**. À lire avant d'écrire la première ligne d'un chantier.

Documents voisins : `cite-imperiale-plan-chiffre.md` (le plan et ses chiffres), `cite-imperiale-batiments.md` (la liste des bâtiments), `cite-imperiale-schematiques.md`.

## En deux phrases

Chaque structure se **dessine en mémoire**, sur sa parcelle du plan, tournée vers sa rue, avec des pinceaux communs (murs, colombages, fenêtres, toits…). Ensuite, soit le générateur recopie ce dessin dans le monde, soit les tests le vérifient et en tirent des images, **sans lancer le jeu**.

## Les paquets

| Paquet | Contenu |
|---|---|
| `cite` | Le plan (`CitePlan`), le terrain (`CiteTerrain`), le modèle des remparts (`CiteWalls`, que `cite.murailles` dessine), le générateur (`CiteGenerator`), les PNJ posés (`CiteSpawns`). |
| `cite.murailles` | Courtines, tours, porte sud, pont-levis, péages (couche `remparts`, voir `cite-imperiale-murailles.md`). |
| `cite.build` | Le socle commun : canevas, cadre et rotation, matériaux et palettes, pinceaux, registre des chantiers. |
| `cite.rues` | Pavage des rues et places, canaux et passerelles (couche `rues`). |
| `cite.maisons` | Maison à colombages n° 29 et quartiers de maisons (couche `batiments`). |
| `cite.shop` | Vendeurs : entité, catalogues JSON, stock, paiement, comportements spéciaux. |
| `cite.eglise` | Église et salle des portails (n° 11), tableau des groupes (n° 16) : voir `cite-imperiale-eglise.md`. |
| `client.cite` | Écran de boutique et rendu des vendeurs. |

Un nouveau chantier crée **son propre paquet** (`cite.palais`, `cite.place`, `cite.eglise`…) : rien de ce qu'il écrit n'est dans le paquet d'un autre.

## Les fichiers partagés (une ligne par chantier, pas plus)

Ce sont les seuls fichiers que plusieurs chantiers modifient. On y ajoute **une ligne** et on ne touche pas aux lignes des autres : les fusions restent triviales.

| Fichier | Ce qu'on y ajoute |
|---|---|
| `cite/build/CiteChantiers.java` | L'appel `MonChantier.register(r);` sous le titre de son chantier. |
| `resources/interregne/cite_imperiale/plan.json`, liste `"annexes"` | Rien : les 12 annexes y sont déjà (`plan-rues`, `plan-maisons`, `plan-palais`, `plan-place`, `plan-eglise`, `plan-boutiques`, `plan-services`, `plan-murailles`, `plan-decor`, `plan-vie`, `plan-jardins`, `plan-hors-murs`). Chaque chantier écrit **son** fichier annexe. |
| `cite/shop/Vendors.java` | Liste figée des ids de vendeurs (voir plus bas). On n'en change pas un id : on peut en ajouter un. |
| `assets/interregne/lang/fr_fr.json`, `en_us.json` | Les noms d'objets et de blocs ajoutés. |

## Coordonnées

- Repère du plan : l'origine est la fontaine, `x` va vers l'est, `z` vers le sud, `y` est absolu (le fleuve est à Y62).
- Le générateur pose le plan où l'on veut : `/interregne cite generer <couche> <x> <y> <z>`, avec `(x, z)` l'emplacement de la fontaine et `y` le niveau du fleuve.
- Une structure ne voit **jamais** ces coordonnées. Elle dessine dans le repère de sa parcelle (`Site`) :
  - `x` va de 0 à `width - 1`, le long de la façade ;
  - `z` va de 0 (le fond) à `depth - 1` (la façade, côté rue) ;
  - `y` est absolu ;
  - `site.ground(x, z)` donne le sol, `site.y()` le niveau du plan de l'élément.
- **On dessine toujours façade au sud** (vers `z` croissant). Le cadre (`Frame`) tourne le dessin vers la rue :
  - le côté de la rue est le champ `"entree"` de l'élément (`"nord"`, `"sud"`, `"est"`, `"ouest"`, ou un point `[x, z]`) ;
  - sans `"entree"`, c'est le côté le plus proche d'une route.
- Escaliers, portes, volets et marqueurs tournent avec le dessin.

## Le pipeline d'une structure

1. `CiteRegistry.Job.build(plan, terrain)` crée un `MemoryCanvas`, puis la structure dessine dedans.
2. Pour la couche `batiments`, la parcelle est vidée au-dessus du sol sur `clearHeight()` blocs (40 par défaut). Tout ce qui n'a pas été dessiné y devient de l'air : reconstruire une parcelle ne garde rien de l'ancienne.
3. `ShapeFix` calcule les angles d'escaliers et les liaisons des barrières, vitres et barreaux. Le monde ne le fait pas : les blocs sont posés sans mise à jour des voisins, comme le terrain, pour que rien ne tombe, ne coule ni ne casse pendant la construction.
4. Ensuite, deux chemins possibles :
   - le générateur recopie le canevas dans le monde (`WorldCanvas`), environ 40 000 blocs par tick ;
   - les tests lisent le canevas tel quel.

## Ajouter une structure

1. **La classe.** Dans son paquet, écrire une classe qui implémente `CiteStructure` :

   ```java
   public final class Fontaine implements CiteStructure
   {
       @Override
       public void build(final Site site)
       {
           final Canvas c = site.canvas();
           final int g = site.ground(site.width() / 2, site.depth() / 2);
           Brush.wall(c, 2, 2, site.width() - 3, site.depth() - 3, g + 1, g + 1, Palettes.PIERRE.get());
           // …
       }

       @Override
       public boolean needsDoor()
       {
           return false; // une fontaine n'a pas de porte : le test « porte sur la rue » ne s'applique pas
       }

       @Override
       public List<Sample> samples()
       {
           // dessinée aussi sur terrain plat dans les tests, pour la regarder seule
           return List.of(new Sample("petite", 9, 9, 1), new Sample("grande", 15, 15, 2));
       }
   }
   ```

   Ce qu'on peut surcharger d'autre :
   - `clearHeight()` : la hauteur vidée au-dessus de la parcelle (0 pour ne rien vider) ;
   - `site.random()` et `site.seed()` : un hasard **déterministe**, stable d'une génération à l'autre ;
   - `site.lot(x, z, w, d, facing, seed, nom)` : une sous-parcelle tournée, pour bâtir une structure dans une autre (le quartier de maisons bâtit ses maisons ainsi).
2. **L'enregistrement.** Dans une classe de son paquet (par exemple `Place.register(CiteRegistry r)`), l'enregistrer et la relier au plan :

   ```java
   r.structure("fontaine", CiteRegistry.DECOR, new Fontaine());   // id unique, couche rues | batiments | decor
   r.element("place_de_la_fontaine", "fontaine");                 // sur un élément déjà dans plan.json
   ```

   Les quatre façons de relier une structure au plan, de la plus simple à la plus large :
   - `"structure": "fontaine"` (ou une liste) sur un élément de son annexe : rien à écrire en Java ;
   - `r.element(idElement, idStructure)` : un élément de plan.json ;
   - `r.kind("maisons", "quartier_maisons")` : tous les éléments d'un genre qui ne nomment pas de structure ;
   - `r.pass("lanternes_rues")` : aucune parcelle, la structure travaille sur tout le plan (dans le repère du plan).
3. **La ligne partagée.** Ajouter une ligne dans `CiteChantiers.registerAll` : `fr.kodistan.interregne.cite.place.Place.register(r);`.
4. **Les tests.** Lancer les tests (voir plus bas) et **regarder les images**. Une structure n'est pas finie tant que ses images n'ont pas été regardées.

## Ajouter une annexe de plan

Chaque chantier a son fichier à côté de `plan.json`, déjà listé dans `"annexes"`. Un fichier absent est ignoré. Une annexe peut contenir :
- des `"routes"`, au même format que dans plan.json ;
- de l'`"eau"` (des canaux) ;
- des `"elements"`.

```json
{
  "elements": [
    {
      "id": "kiosque_musique",
      "name": "Kiosque à musique",
      "kind": "decor",
      "y": 82,
      "circle": [40, -12, 5],
      "structure": "kiosque",
      "entree": "sud"
    }
  ]
}
```

Les champs d'un élément :
- **`id`** : facultatif ; par défaut c'est le nom en minuscules sans accents. Deux éléments ne peuvent pas avoir le même id : le chargement s'arrête et dit lequel.
- **La forme**, un seul de ces champs :
  - `"rect": [x0, z0, x1, z1]` ;
  - `"circle": [cx, cz, r]` ;
  - `"ring": [cx, cz, r1, r2]` ;
  - `"arc": [cx, cz, r1, r2, a0, a1]` (angles en degrés, de +x vers +z) ;
  - `"poly": [[x, z], …]`.
- **`y`** : le niveau du sol du plan.
- **`structure`** et **`entree`** : facultatifs.

Tout autre champ est libre : la structure le lit avec `site.element().data()`.

Les genres `batiment`, `porte`, `pont`, `escalier`, `plateforme` et `marche` gardent leur propre sol : la couche `rues` ne les pave pas.

## Ajouter une couche de décor

Le décor, c'est la couche `decor`, construite après les bâtiments. Elle ne vide pas la parcelle : elle **ajoute** des blocs, sans rien raser. Deux cas :
- **Décor posé sur une parcelle** (une fontaine, un jardin, un kiosque) : un élément dans `plan-decor.json`, `plan-jardins.json` ou `plan-vie.json`, avec `"structure"`.
- **Décor réparti sur toute la ville** (lanternes le long des rues, bacs à fleurs aux fenêtres, linge entre deux maisons) : une structure enregistrée avec `r.pass(id)`.
  - Elle reçoit le plan entier : `site.plan()`, `site.roadDistance(x, z)`, `site.ground(x, z)`.
  - Elle ne doit **jamais** poser dans une parcelle de bâtiment : `Shape.containsBlock(x, z)` de chaque élément `batiment` le dit.

Les « zones juste jolies » demandées pour la cité (bosquets, bancs, treilles, pigeonniers) vont ici.

## Pinceaux et palettes

`Brush` (toutes les méthodes prennent le canevas et des coordonnées locales) :
- **Murs** :
  - `wall` : un mur plein ;
  - `stoneWall` : un mur de pierre, avec ses blocs usés ;
  - `timberWall` : un mur à colombages, en `POTEAUX`, `CROIX` ou `CHEVRONS` ;
  - `posts` : où tombent les poteaux.
- **Ouvertures** :
  - `window` : avec appui et volets, ou jardinière ;
  - `door` ;
  - `wallLantern`, `hangingLantern`.
- **Volumes** :
  - `flight` : un escalier qui tient (des marches renversées dessous) ;
  - `chimney` : un feu de camp allumé au sommet ;
  - `corbel` : un encorbellement ;
  - `balcony`.
- **Toits** :
  - `roof(c, x0, z0, x1, z1, yBase, PIGNON_X | PIGNON_Z | CROUPE, débord, pente, toit, pignon)` : les marches regardent toujours le faîte, le faîtage est fermé, et un rang renversé sous chaque marche donne l'épaisseur vue d'en dessous ;
  - `cone` : une tour ronde.
- **Fleurs** : `pottedFlower`, `flower`.
- `noise(seed, x, y, z)` : un hasard stable par bloc, pour user une pierre ou fleurir une fenêtre.

`Palettes` donne des matériaux nommés (`Mat`). Chacun cherche d'abord un bloc de notre kit `interregne:<nom>` et prend le bloc vanilla indiqué tant que le kit n'existe pas : **quand un bloc Blockbench arrive dans le kit sous ce nom, toute la cité l'utilise sans changer une ligne**.

Le kit est livré (`cite.kit`, 55 blocs, liste complète et orientations dans `cite-imperiale-kit.md`) et branché : les noms ci-dessous sont ceux que `Palettes` demande, et les cases « kit » existent déjà. Un matériau sans bloc de kit garde son équivalent vanilla.

| Groupe | Noms demandés à `Palettes` | Résolus par le kit |
|---|---|---|
| Toits | `tuile_rouge`, `tuile_ardoise`, `tuile_violette` (chacun avec `_escalier` et `_dalle`) | oui. `tuile_rouge_sombre` et `tuile_brune` restent vanilla |
| Murs | `crepi_creme`, `colombage_droit`, `soubassement_pierre_moussue`, `pave_cite_a` | oui. `crepi_blanc`, `crepi_ocre`, `colombage_brun`, `plancher`, `pierre_taillee`, `pierre_chainage` restent vanilla |
| Détails | `jardiniere` (posée avec `facing` vers la rue) | oui. `lanterne`, `haie`, `rambarde`, `brique_cheminee`, volets, portes, vitres restent vanilla |

Blocs du kit pas encore utilisés par une palette, à employer directement via `KitBlocks.get("<id>")` ou `Mat.kit` : `colombage_croix`, `colombage_diagonale` (propriété `miroir`), `colombage_losange`, `colombage_fenetre`, `pave_cite_b`, `pave_place`, `dalle_quai`, `lanterne_rue`, `banc`, `fontaine_bec`, `borne`, `auvent_raye_{rouge,bleu,vert}`, `etal_marche`, `caisse_marchandises_{pommes,poissons,tissus,legumes}`, `tonneau_couche`, les 13 `enseigne_*`, `merlon_cite`, `banniere_imperiale`, `girouette`, `cible_tir`, `mannequin_armure`, `pot_geant`, `gemme_geante`, `livre_flottant`. Pour ajouter un bloc, voir `cite-imperiale-kit.md`.

Une `Palette` (enduit, bois, soubassement, fenêtre, porte, volets, toit…) se décline avec ses méthodes `with…`. `Palettes.COLOMBAGES` et `Palettes.PIERRE_NOBLE` servent de base.

## Marqueurs : PNJ, comptoirs, animaux

Une structure ne crée jamais d'entité elle-même. Elle **pose un marqueur**, et c'est la couche `pnj` qui le fait vivre :
- `site.vendor(x, y, z, facing, "armurier")` : un vendeur debout sur ce bloc, tourné vers `facing` ;
- `site.counter(x, y, z, facing, "interregne:guichet")` : un bloc de travail, tourné vers `facing`, posé avec les mises à jour normales ;
- `site.animal(x, y, z, "minecraft:cat", "chat")` : un animal du lieu, qui ne disparaît pas.

Chaque marqueur a une clé : la structure, l'élément, puis le nom donné. `CiteSpawns` se souvient de l'entité actuelle pour chaque clé, ce qui rend la couche idempotente :
- relancer la couche `pnj` **remplace** les vendeurs et les animaux au lieu de les doubler ;
- une vieille copie qui se recharge plus tard avec son chunk est refusée.

Deux marqueurs d'une même structure doivent donc avoir des noms différents (`poule-0`, `poule-1`).

## Vendeurs et catalogues

**Ids figés** (`Vendors.IDS`) :

| | | | |
|---|---|---|---|
| `armurier` | `mage` | `enchanteur` | `apothicaire` |
| `marchand_bazar` | `joaillier` | `aubergiste` | `forgeron` |
| `palefrenier` | `commissaire_priseur` | `croupier` | `maitre_archer` |
| `portier_portails` | `banquier` | `crieur_marche` | `colporteur` |

Un id de vendeur relie trois choses : le marqueur, le catalogue et l'apparence.
- **Catalogue** : `data/interregne/cite_shops/<id>.json`, relu à chaque `/reload`. Exemple complet : `colporteur.json`.

  ```json
  {
    "nom": "Armurier",
    "offres": [
      { "objet": "minecraft:iron_sword", "prix": 120 },
      { "objet": "minecraft:arrow", "quantite": 32, "prix": 40, "stock": 10, "reappro_minutes": 30 },
      { "objet": "minecraft:shield", "composants": { "minecraft:custom_name": "\"Écu de la garde\"" }, "prix": 300 }
    ],
    "rachat": [ { "objet": "minecraft:iron_ingot", "quantite": 8, "prix": 20 } ]
  }
  ```

  Les règles du catalogue :
  - **Prix** : en Couronnes.
  - **Stock** :
    - sans `stock`, l'offre ne s'épuise jamais ;
    - avec un `stock`, elle s'épuise, puis revient entière `reappro_minutes` après sa première vente ;
    - le stock d'une offre est rangé par sa **place dans la liste** : on ajoute les nouvelles offres à la fin.
  - **`composants`** : les composants d'objet comme dans un datapack. Un nom est du texte JSON dans la chaîne, d'où les guillemets échappés.
  - **Revente** : la ligne de `rachat` demande l'objet exact (mêmes composants), dans la quantité indiquée.
  - **Lignes illisibles** : un objet inconnu, des composants illisibles ou une ligne sans prix sont écartés avec un avertissement dans le journal ; le reste du catalogue se charge. `ShopCatalogTest` lit tous les catalogues livrés et échoue au moindre avertissement.
- **Apparence** : `assets/interregne/textures/entity/vendeur/<id>.png`.
  - C'est un skin de joueur 64 × 64, au format bras larges, **fait dans Blockbench** ; le source `.bbmodel` ou `.png` va dans `art/`.
  - Sans fichier, le vendeur prend l'un des skins par défaut du jeu, toujours le même pour un id donné.
- **Le vendeur lui-même** (`ShopkeeperEntity`, id d'entité `interregne:vendeur`) :
  - il ne bouge pas, ne prend pas de coups, ne se laisse ni pousser ni mener en laisse ;
  - il ne disparaît pas ;
  - il suit le joueur du regard et affiche son nom ;
  - ce n'est **pas** un citoyen MineColonies.
- **Paiement** (`ShopService`) : tout se vérifie côté serveur, dans cet ordre :
  1. le vendeur est là, à moins de 6 blocs ;
  2. l'offre existe et il en reste ;
  3. le joueur paie avec le Wallet, et la monnaie lui est rendue ;
  4. l'objet va dans l'inventaire, ou à ses pieds s'il est plein, avec un message qui le dit.
- **Écran** (`client.cite.ShopScreen`) :
  - le prix est dans le bouton : pièce et montant, vert quand on peut payer, gris avec « ce que j'ai / ce que ça coûte » en rouge sinon ;
  - un onglet « Revendre » apparaît quand le vendeur rachète quelque chose ;
  - capture UiShot : `screen=boutique` (`boutique-achat`, `boutique-revente`).

## Ajouter un comportement spécial

Pour un vendeur qui fait plus que vendre son catalogue (le portier qui ouvre un portail, le croupier qui joue, un prix qui dépend du joueur), on implémente `ShopBehaviour` et on l'enregistre **depuis son chantier** :

```java
ShopBehaviour.register("portier_portails", new ShopBehaviour()
{
    @Override
    public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        // ouvre son propre écran ; true = la boutique ne s'ouvre pas
        return false;
    }

    @Override
    public ItemStack deliver(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
    {
        // téléporte au donjon ; EMPTY = rien à donner
        return ItemStack.EMPTY;
    }
});
```

Les quatre points d'entrée : `interact`, `price`, `refuse` et `deliver`. Tous tournent sur le serveur, **après** le contrôle de distance. Le paiement reste celui de `ShopService`.

## Services spéciaux : Hôtel des Ventes, forge, écuries

Paquet `cite.services`, écran `client.cite.ServiceScreen` pour l'Hôtel des Ventes ; la forge et les écuries sont des fenêtres de boutique dont `SudShops` (paquet `cite.sud`) règle le prix, le refus et la livraison. Trois vendeurs aux ids figés :
- `commissaire_priseur` : l'Empire **rachète** tout objet de valeur au prix de `data/interregne/cite_services/rachat.json` (prix par objet ou par étiquette, 0 ou `refuses` = refusé, durabilité et enchantements comptés, boîtes pleines refusées) et le **revend** 1,6 fois plus cher (toujours au moins 1 de plus) depuis `ResaleStock`, étagères partagées et sauvegardées (80 lots, le plus ancien part en premier). Ce n'est pas un ordre de vente entre joueurs.
- `forgeron` : réparation payante dans sa fenêtre de boutique (`SudShops.Smith`, deux premières lignes de `cite_shops/forgeron.json`) : l'objet en main, ou tout ce qui est porté et tenu, pour 3 Couronnes plus 1 par tranche de 8 points de dégâts, un quart de plus s'il est enchanté. Les objets du sac ne sont pas réparés.
- `palefrenier` : cinq chevaux de `SudShops.HORSES`, vendus dans sa fenêtre de boutique (vitesse, saut, santé, robe vanilla et marques ; le cheval de parade est le plus fort et porte une armure d'or). Le cheval apparaît apprivoisé, sellé et nommé « <Cheval> de <joueur> ». Chaque cheval porte la robe des écuries (`textures/entity/cheval/<id>.png`, source `art/cite-ecuries/chevaux.bbmodel`) : c'est un cheval vanilla, avec une seule chaîne `interregne_robe` dans ses données NeoForge. Le client la reçoit quand il commence à voir le cheval, et `RobeLayer` la peint par-dessus la robe vanilla, sans toucher à la selle ni à l'armure. Les chevaux des box et des prés générés prennent la leur à partir de leur marqueur (`Robes.coatForMarker`). Tests : `RobesTest` (JUnit) et les GameTests des écuries.

Chaque clic part avec le prix que le joueur a vu (`quote`) : si le prix a changé, le serveur ne facture pas et renvoie la fenêtre. Distance, ligne, stock et paiement (Wallet) sont revérifiés côté serveur. Tests : `ServicesTests` (GameTests : paiement exact, pas de duplication, refus, sauvegarde des étagères, chevaux), UiShot `screen=services` (`services-hdv-achat`, `-vente`). Forge et écuries : `SudShopTests`, `onlyOneSmith`, `onlyOneHorseVendor`.

## Générer en jeu

```
/interregne cite generer <terrain|remparts|rues|batiments|decor|pnj|tout> <x> <y> <z> [sync]
/interregne cite annuler
```

- `terrain` se calcule colonne par colonne.
- `remparts`, `rues`, `batiments` et `decor` bâtissent les structures enregistrées de leur couche (les remparts d'abord, pour que les rues pavent dans leurs passages).
- `pnj` refait les structures **en mémoire seulement**, pour retrouver leurs marqueurs, puis pose les vendeurs, les animaux et les comptoirs.
- `tout` enchaîne toutes les couches dans cet ordre.
- Sans `sync`, le travail s'étale sur les ticks et le serveur continue de tourner.

Régénérer une couche est sans risque :
- les bâtiments rasent leur parcelle avant de se reconstruire ;
- les PNJ sont remplacés, pas doublés.

## Tests et aperçus

Depuis `mod/`, en Git Bash :

```bash
./gradlew test --tests "fr.kodistan.interregne.cite.*" --console=plain -q   # plan, terrain, structures, catalogues (≈ 1 min)
./gradlew runGameTestServer > run/gametest.log 2>&1                         # dont ShopTests : achat, monnaie rendue, distance, stock, rachat, PNJ non doublés
grep -a -E "required tests passed|tests failed|failed at" run/gametest.log
```

`CiteStructuresTest` construit **chaque structure de chaque chantier** sur sa vraie parcelle, ainsi que chacun de ses `samples()` sur terrain plat, et vérifie quatre points :
- **sur sa parcelle** : aucun bloc hors de la forme de l'élément ;
- **les toits montent vers le faîte** : chaque marche de toit regarde un bloc au moins aussi haut, et rien de la même pente n'est plus haut derrière elle ;
- **rien ne flotte** : tout bloc touche, de proche en proche, un bloc posé au sol ;
- **une porte sur la rue** : on passe derrière elle, et devant elle on sort de la parcelle à pied, une marche à la fois, avec de la place pour la tête. Ce test ne s'applique pas si la structure renvoie `needsDoor() == false`.

Le message d'échec donne les coordonnées des premiers blocs fautifs.

Les images vont dans `build/cite-shots/` :
- `<structure>/<élément ou exemple>-dessus.png` : vue de dessus ;
- `-sud.png`, `-nord.png`, `-est.png`, `-ouest.png` : les façades, le plus proche devant ;
- `-iso.png` : vue en perspective isométrique depuis le sud-est ;
- `rotation/` : la maison n° 29 tournée vers les quatre rues ;
- `ville.png` : toute la cité vue de dessus, 1 pixel par bloc, terrain, remparts et structures ;
- `ville-centre.png` : le centre, 3 pixels par bloc.

Les couleurs sont celles de la carte du jeu, et le verre est en bleu clair.

**Lire les images avant de dire qu'une structure est finie.**
- Les tests attrapent ce qui est faux, pas ce qui est laid.
- Ce qu'on vérifie à l'œil :
  - un toit trop lourd pour ses murs ;
  - une façade trop régulière ;
  - une rue vide ;
  - deux toits qui se touchent mal.
- Le test en jeu reste dû pour tout ce qui est rendu (modèles Blockbench, lumières, PNJ) : générer la cité sur un monde plat, avec `sync`, et la parcourir.

## Ids des éléments de plan.json

| Genre | Ids |
|---|---|
| `batiment` | `palais_imperial`, `peage_so`, `peage_se`, `eglise_et_clocher_portails`, `tableau_des_groupes`, `banque_imperiale`, `hotel_des_ventes`, `taverne_auberge`, `casino`, `enchanteur`, `apothicaire`, `tour_du_mage`, `atelier_d_armes`, `bazar`, `bijouterie`, `forge`, `ecuries`, `stand_de_tir_a_l_arc` |
| `place`, `marche` | `place_du_croissant_marche`, `place_de_la_fontaine`, `etals_du_marche` |
| `maisons` (structure `quartier_maisons`) | `maisons_a_colombages_sud_ouest`, `maisons_a_colombages_ouest`, `maisons_a_colombages_sud_est` |
| `porte`, `pont`, `escalier`, `plateforme` | `porte_principale_et_barbacane_pont`, `pont_de_la_porte`, `grand_escalier`, `plateforme_du_palais` |
| `parcelle` | `faubourg_sud_ouest`, `faubourg_sud_est`, `parcelles_de_la_foret`, `parcelle_de_la_mine`, `moulin_du_fleuve`, `hameau_ouest`, `hameau_est`, `parcelle_hotel_de_ville`, `parcelle_maisons_colonie_a`, `parcelle_maisons_colonie_b` |
| `zone_libre` | `quartier_residentiel_{ouest,est}_tes_huttes_terrasse_y{86,82,78}` (les huttes des joueurs : la cité n'y bâtit rien) |
