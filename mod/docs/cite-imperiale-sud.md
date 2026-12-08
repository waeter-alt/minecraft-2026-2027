# Chantier « sud » : le quartier des classes, les boutiques et les écuries

Les bâtiments n° 13, 14, 17, 18, 20, 21, 22, 23 et 25 de la cité impériale, leurs vendeurs, leurs services et deux coins « juste jolis ». Code dans `fr.kodistan.interregne.cite.sud`, branché par `Sud.register(r)` (une ligne dans `CiteChantiers`). On suppose lus `cite-imperiale-architecture.md` et `cite-imperiale-kit.md`.

## Ce qui est construit

Toutes ces structures s'enregistrent en couche `batiments` sur leur élément de `plan.json` ; elles se dessinent façade au sud et le cadre les tourne vers leur rue. Le sol de chaque parcelle est plat mais le terrain naturel dehors est plus bas de 1 à 4 blocs : chaque bâtiment pose donc un mur de soutènement de pierre sur ses bords et une rampe pavée devant sa porte (`Bati.retain`, `Bati.ramp`), faute de quoi la porte donnerait sur le vide (le test « une porte sur la rue » l'exige).

| n° | Élément du plan | Structure | Taille (local) | Ce qu'on y trouve |
|---|---|---|---|---|
| 18 | `tour_du_mage` | `sud_tour_mage` | 20 × 20, ~45 de haut | Tour ronde en trois étages qui se resserrent, galeries à chaque étage, cône violet à girouette dorée. Rez-de-chaussée : la boutique (le mage derrière son comptoir, rouleaux de tissu, mannequins de robe, livres flottants au-dessus d'un tapis rond). Étages : atelier de tailleur (métiers à tisser), bibliothèque avec table d'enchantement, observatoire au sol étoilé. Bannières violettes dehors. |
| 21 | `apothicaire` | `sud_apothicaire` | 18 × 18 | Maison-champignon : pied crème sous un grand chapeau de blocs de champignon rouge, pot géant du kit au-dessus de la porte, petits champignons et carrés d'herbes dans la cour. Boutique + laboratoire à l'étage, **alambics utilisables** (six supports de potions), chaudrons, lit, chat. |
| 14 | `forge` | `sud_forge` | 19 × 25 | Maison-pignon haute (pierre et colombages) avec la boutique du forgeron, et un **appentis ouvert en libre-service** : 2 enclumes, table de forge, meule, établi, haut fourneau, trempe, sous une hotte dont la cheminée fume (feu de camp). Grosse enseigne d'enclume, bûcher, tonneaux, chat. |
| 17 | `atelier_d_armes` | `sud_atelier_armes` | 23 × 30 | Grande halle de bois et pierre derrière une arcade de mannequins d'armure et de râteliers, cour murée avec porche à enseigne d'épée, hangar de forge (enclumes libres), peaux tendues sur cadres, rond de sable avec mannequins de paille et cibles. |
| 20 | `enchanteur` | `sud_enchanteur` | 14 × 18, flèche ~35 | Maison gothique de pierre sombre, contreforts, toit d'ardoise très raide, tour d'entrée à flèche, œil de verre. **Deux tables d'enchantement utilisables à pleine puissance** (une par étage, 26 bibliothèques chacune ; un test le vérifie). Livres flottants, lutrins. |
| 22 | `bazar` | `sud_bazar` | 20 × 25 | Haute maison à toit orange et tour d'angle carrée (échelle intérieure), auvents rayés du kit, quatre étals encombrés dans la cour, caisses, tonneaux, sacs. |
| 23 | `bijouterie` | `sud_bijouterie` | 15 × 15 | Façade de quartz à vitrines (gemmes sur velours), gemme géante en enseigne et sur piédestaux, sol en damier, comptoir vitré, coffre-fort, atelier d'orfèvre à l'étage. |
| 13 | `ecuries` | `sud_ecuries` | 24 × 36 | Longue halle à toit rouge et lanterneau, vestibule du palefrenier puis allée entre dix box : cinq chevaux à vendre (marqueurs `minecraft:horse`), sellerie, grenier à foin, coin du maréchal-ferrant, box du poulain (âne), réserve ; deux enclos avec arbre, abreuvoir, saut ; cour avec barres d'attache, abreuvoir, charrette de foin. |
| 25 | `stand_de_tir_a_l_arc` | `sud_stand_de_tir` | 45 × 20 | Club-house (maître archer, trophées), pas de tir couvert, **trois couloirs** de 20 blocs avec bandes de distance, cibles fixes, rail réservé pour les cibles mobiles, botte de paille, **panneau des scores** réservé. Voir `cite-imperiale-stand-de-tir.md`. |
| 29 | `maisons_*` | (socle) | | Les quartiers de maisons à colombages sont ceux du socle (`quartier_maisons`) ; ce chantier n'y a rien ajouté. |
| 30 | `parcelle_maisons_colonie_a/b` | | | **Laissées vides et plates** : le terrain du plan les aplanit, aucun bloc n'est posé (ce sont les parcelles des logements MineColonies). |
| — | `arbre_du_mage` | `sud_arbre_violet` | 13 × 13 | Coin juste joli, couche `decor` : vieux chêne noir à couronne d'azalée fleurie d'où pendent des chaînes d'obsidienne pleureuse et de lanternes d'âme, bancs et améthystes. |
| — | `puits_des_voeux` | `sud_puits_voeux` | 7 × 6 | Coin juste joli : puits sous un petit toit rouge, lanterne au-dessus de l'eau, un bloc d'or qui brille au fond. |

Les deux coins décor sont déclarés dans `resources/interregne/cite_imperiale/plan-boutiques.json` (l'annexe « boutiques » de la liste des annexes de `plan.json`). L'arbre est au sud de la tour, entre la grand-rue et la courtine (il était d'abord à l'est, dans le mur et la tour d'angle), hors de la terrasse des huttes.

Chaque boutique porte un marqueur de vendeur à l'identifiant figé (`armurier`, `mage`, `enchanteur`, `apothicaire`, `marchand_bazar`, `joaillier`, `forgeron`, `palefrenier`, `maitre_archer`), plus un chat « du lieu » (et des chevaux, un âne, des poules aux écuries).

## Boutiques et services

Les catalogues sont dans `data/interregne/cite_shops/<id>.json`. Chacun vend de l'ordinaire du jeu et des objets du kit de la cité (blocs décoratifs), et rachète des matières premières.

- **`"facultatif": true`** (ajout à `ShopCatalog`) : une ligne dont l'objet n'existe pas est écartée **sans avertissement**. C'est ce qui permet de lister les objets des mods RPG (paladins, archers, magiciens, bijoux, sacs à dos Sophisticated) dans les catalogues : ils apparaissent quand le mod est là et disparaissent sinon, sans faire échouer `ShopCatalogTest`. Les identifiants ont été relevés dans les configs de `mod/env/config/` (armes, boucliers, bijoux) ; ceux des sacs à dos sont les identifiants habituels du mod. **Ils n'ont pas pu être vérifiés dans le jeu pendant ce chantier** (voir plus bas).
- **Forgeron** (`SudShops`) : ses deux premières lignes sont des services, pas des objets. « Réparer l'objet en main » et « Réparer tout ce que je porte » (mains et armure). Le prix est calculé par le forgeron à chaque ouverture : 3 Couronnes plus 1 par 8 points de durabilité manquants, un quart de plus pour un objet enchanté ; il refuse quand il n'y a rien à réparer. Le paiement passe par le Wallet du socle (monnaie rendue).
- **Palefrenier** : ses cinq premières lignes sont les chevaux (Bai 480, Alezan 900, Pie 1 500, Noir de jais 2 400, Étalon de parade 4 000, du plus lent au plus fort, `SudShops.HORSES`). L'achat fait sortir un vrai cheval apprivoisé au nom du joueur, sellé, nommé, avec la vitesse, le saut et la vie de sa ligne ; au-delà de trois chevaux à moins de 96 blocs, il refuse.
- Les tables d'enchantement et les alambics sont de vrais blocs du jeu : rien à coder.
- Pas encore branchée : l'Orbe d'Oblivion (n° 19, « à confirmer »), que la liste place dans la tour du mage.

Les apparences des neuf vendeurs sont des skins 64 × 64 propres à chacun (`assets/interregne/textures/entity/vendeur/<id>.png`), générés par `art/cite-vendeurs-sud/gen_skins.py` (planche de contrôle : `art/cite-vendeurs-sud/apercu.png`). Ils sont peints par code faute de Blockbench (le serveur MCP n'était pas joignable) : à reprendre à la main dans Blockbench quand il le sera.

## Tests

Depuis `mod/`, en Git Bash :

```bash
./gradlew test --tests "fr.kodistan.interregne.cite.sud.*" --no-daemon --console=plain      # ces bâtiments seuls, ~30 s, images dans build/cite-shots/sud/
./gradlew test --tests "fr.kodistan.interregne.cite.*" --no-daemon --console=plain          # toute la cité
./gradlew runGameTestServer > run/gametest.log 2>&1                                          # dont SudShopTests
```

- `SudBuildTest` : chaque bâtiment sur sa vraie parcelle (hors parcelle, toits qui montent, rien ne flotte, porte avec chemin de sortie), un vendeur de l'identifiant prévu par boutique, **les tables d'enchantement atteignent 15 bibliothèques**, enclumes et alambics présents, zone du stand de tir conforme à sa doc.
- `SudShopsTest` : les catalogues se lisent sans avertissement, les objets facultatifs disparaissent en silence, les lignes de service du forgeron et les cinq chevaux du palefrenier sont à leur place, le devis de réparation suit la durabilité.
- `SudShopTests` (GameTests) : le forgeron répare pour le bon prix sans toucher au reste, ne demande rien s'il n'y a rien à réparer ; le palefrenier remet un cheval apprivoisé, sellé, nommé, aux bonnes caractéristiques, prend exactement son prix et s'arrête à trois chevaux.

## Ce qui reste à faire en jeu

- Générer la cité sur un monde plat (`/interregne cite generer tout … sync`) et la parcourir : les images des tests sont à une couleur par bloc ; le rendu réel (modèles du kit, lumières, vendeurs, animaux) reste à voir.
- Vérifier dans le jeu les identifiants des objets de mods des catalogues et ajuster les prix à l'économie réelle.
- Les skins des vendeurs sont à reprendre dans Blockbench.
