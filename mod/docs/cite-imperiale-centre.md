# Cité impériale : chantier « centre »

Banque impériale (n° 8), Hôtel des Ventes (n° 9), taverne-auberge (n° 15), casino (n° 24) et parcelle de l'hôtel de ville (n° 7). Code dans `fr.kodistan.interregne.cite.centre`, branché sur le socle (voir `cite-imperiale-architecture.md`) par `Centre.register`, appelé depuis `CiteChantiers`.

## Ce qui est livré

| Structure | Élément du plan | Ce qu'on voit | Vendeurs et comptoirs posés |
|---|---|---|---|
| `banque` | `banque_imperiale` | Manoir à colombages sur soubassement de pierre, toit d'ardoise à pignons croisés, pavillon d'entrée avec balcon, lucarnes derrière. Hall à double hauteur avec galerie et lustres, rangée de guichets, coffre-fort visible derrière une grille (or, coffres), étages de bureaux et salle du conseil. Mare et cerisiers dans les cours latérales. | `banquier` ; plusieurs `interregne:guichet_imperial` |
| `hotel_des_ventes` | `hotel_des_ventes` | Grande halle à colombages, arcade d'étals à auvents, pavillon d'entrée à pignon, beffroi d'angle avec une vraie cloche. Estrade du commissaire avec pupitre et enclume, bancs, étals, mannequins, galerie, comptoir de réception. Cour arrière : caisses, charrette de foin, poules. | `commissaire_priseur` (au comptoir de réception) |
| `taverne` | `taverne_auberge` | Auberge de quatre niveaux, façade à deux balcons, aile de cuisine derrière, grosse cheminée sur le pignon est. Salle commune : bar et tonneaux, tables, foyer, estrade avec jukebox, lustres. Trois étages de chambres le long d'un couloir, chacune avec un vrai lit. Terrasse sous guirlande de lanternes, potager, chat. | `aubergiste` |
| `casino` | `casino` | Façade chic, deux tours rondes à toit conique, auvent rayé, tapis rouge et colonnes. Salle de jeu au sol damier (tables de feutre, roulette, machines à sous, roue de la fortune, vitrine du gros lot), cage du caissier, bar, galerie VIP. | `croupier` ; deux `interregne:comptoir_casino` (le bloc est à enregistrer par le chantier des jeux, la couche pnj journalise un comptoir inconnu sans rien casser) |
| `parcelle_hotel_de_ville` | `parcelle_hotel_de_ville` | Rien dans la parcelle : une bordure (muret bas, haie fleurie, bornes à lanterne), une entrée avec deux bannières côté rue. Duncan y pose la hutte. | aucun |

## Logique de jeu livrée avec

- **Banquier** (`Banquier`) : un clic droit ouvre le compte du joueur, depuis le guichet le plus proche (le même écran et les mêmes règles de distance que le bloc `guichet_imperial`). Enregistré au démarrage de la mod. Test : `CentreTests` (GameTest).
- **Catalogues** : `aubergiste.json` (plats, soupe, miel, une chope de la maison qui donne de la vitesse, rachat de légumes) et `commissaire_priseur.json` (l'Empire rachète une liste de matières à prix fixe et les revend 50 % plus cher, sans stock : aucune boucle de gain possible). Lus par `ShopCatalogTest`.
- **Croupier** : le PNJ et les comptoirs sont posés, le jeu lui-même est celui d'un autre chantier (`ShopBehaviour.register("croupier", …)`).

## Outils d'écriture communs au chantier

- `Toiture` : un toit fait de plusieurs ailes qui se croisent (pignons, croupes, lucarnes) ; chaque colonne prend la hauteur de l'aile la plus haute, les marches regardent toujours le faîtage, une aile basse qui s'appuie sur une plus haute ne mord pas dans ses pièces. `Toiture.cone` fait un cône dont chaque rang s'appuie sur le précédent.
- `Detail` : coque d'un bâtiment (fondations, murs, planchers), fenêtres par travée, tour ronde, mobilier (table, chaise, lit, lustre, bibliothèque), lierre, arbre, bassin, descente douce vers la rue.
- `Detail.descente` : le plateau de la cité domine le terrain de plusieurs blocs par endroits ; les dernières rangées de la cour descendent d'un bloc par rangée pour qu'on puisse sortir de la parcelle à pied (le test de porte l'exige).

## Tests et images

```bash
./gradlew test --tests "fr.kodistan.interregne.cite.*" --console=plain -q
```

`CiteStructuresTest` vérifie chaque structure sur sa vraie parcelle et en exemple (sur la parcelle, toits qui montent, rien ne flotte, porte sur la rue). `CentreCoupesTest` dessine les plans d'étage (`build/cite-shots/<structure>/coupe-y<n>.png` : points rouges pour les vendeurs, jaunes pour les comptoirs, bleus pour les animaux) et vérifie que chaque bâtiment demande bien son vendeur et ses comptoirs. Les blocs du kit n'ont pas de couleur de carte : `CiteKitColors` leur en donne une dans les images, sans quoi les toits y sont invisibles.

## Reste à faire (hors de ce chantier, ou à voir en jeu)

- Voir le rendu réel en jeu : lumières, blocs du kit, jukebox, cloche, lits, eau des mares (les images de contrôle sont vues du dessus ou de côté, couleurs de carte).
- Les entrées des plots sont celles que le socle calcule (route la plus proche) : banque et taverne au nord, hôtel des ventes et casino au sud. Un champ `"entree"` dans le plan les tournerait vers la fontaine si on préfère.
- Le jeu du casino et la logique de l'enchère à l'estrade (le commissaire ne vend que son catalogue).
- Peaux des PNJ (`textures/entity/vendeur/<id>.png`) faites dans Blockbench.
