# Cité impériale : boutiques et vendeurs

Ce que vend chaque PNJ de la cité, à quel prix, et comment le retoucher. L'API commune (entité, catalogue JSON, paiement, écran) est dans `cite-imperiale-architecture.md` ; ici, ce qui est propre à ce chantier.

## Où vit quoi

| Quoi | Où |
|---|---|
| Les catalogues (7 vendeurs à boutique) | `data/interregne/cite_shops/<vendeur>.json`, **générés** par `python -I -X utf8 mod/tools/gen_boutiques.py` |
| Les prix | `mod/tools/gen_boutiques.py` : un seul endroit, trois paliers d'armure communs (`T1`, `T2`, `T3`) et des tables par rayon. On le retouche puis on relance le script. |
| Les comportements spéciaux | `cite/boutiques/` : `Banquier`, `CrieurMarche`, `Aubergiste`, enregistrés par `Boutiques` au démarrage |
| Les skins | `art/vendeurs/gen_skins.py` (source) → `assets/interregne/textures/entity/vendeur/<id>.png`, aperçu `art/vendeurs/apercu.png` |
| La liste des objets du pack | `src/test/resources/objets_du_pack.txt`, extraite des fichiers de langue des jars (`item.<mod>.<id>` et `block.<mod>.<id>`) |

Ne retouche pas un catalogue JSON à la main : le prochain lancement du script l'écraserait.

## Les vendeurs

| Vendeur | Ce qu'il fait | Rayons |
|---|---|---|
| **Armurier** (n° 17) | Classes physiques : guerrier, voleur, paladin, archer. 134 lignes. | Guerrier, Voleur, Paladin, Archer, Munitions, Légendaire |
| **Mage** (n° 18 et 19) | Classes de magie : mage, élémentaliste, prêtre ; runes ; **Orbe d'Oblivion**. 127 lignes. | Mage, Élémentaliste, Prêtre, Runes, Oblivion |
| **Enchanteur** (n° 20) | Livres enchantés vanilla, un enchantement par livre, et le matériel (table, lapis, bibliothèques). 78 lignes. | Armes, Armures, Outils, Distance, Matériel |
| **Apothicaire** (n° 21) | Potions, potions à lancer, ingrédients, herbes, alambic. 58 lignes. | Potions, Lancer, Ingrédients, Herbes, Alambic |
| **Marchand du bazar** (n° 22) | Sacs à dos Sophisticated Backpacks et leurs améliorations, établis des classes, voyage, outils, maison. 54 lignes. | Sacs à dos, Établis, Voyage, Outils, Maison |
| **Joaillier** | Gemmes, anneaux et colliers de Jewelry, atelier. 38 lignes. | Gemmes, Anneaux, Colliers, Atelier |
| **Aubergiste** (n° 15) | Plats et boissons à effets, provisions, **nuitée**. 22 lignes. | Chambre, Plats, Boissons, Provisions |
| **Banquier** (n° 8) | Pas de boutique : un clic ouvre le compte de la Banque impériale au guichet le plus proche (4 blocs autour de lui). | |
| **Crieur du marché** (n° 10) | Pas de boutique : un clic explique le marché impérial et lit les prix du jour (stock, prix d'achat et de vente de chaque caisse, pris en direct). | |

Chaque vendeur à boutique rachète aussi quelques matières de son métier (rayon « Revendre »), toujours à bien moins que le prix d'achat.

### Prix : la logique

- Trois paliers d'armure partout les mêmes, pour pouvoir comparer les classes : **T1** (casque 130, plastron 220, jambières 180, bottes 110), **T2** environ 5 fois plus (720, 1180, 950, 580), **T3** (netherite) environ 4 fois plus encore (2900, 4600, 3700, 2300).
- Armes : pierre ou silex 35 à 90, fer 120 à 270, or un peu au-dessus du fer, diamant 750 à 1250, rubis 1500 à 2200, netherite 3100 à 4700.
- **Légendaire** (armes aether et aeternium) : 7 200 à 11 000, **une seule en rayon**, qui revient 4 heures après la première vente.
- Les objets de butin de donjon ne sont pas à vendre : les « uniques » d'Arsenal et de Jewelry, les reliques (Relics), les ensembles d'Armory (justicar, onslaught, deathmantle, etc.) et leurs cristaux d'amélioration. Ils restent la récompense des donjons.
- L'Orbe d'Oblivion coûte 2 500 Couronnes : réinitialiser un arbre de compétences doit faire réfléchir.
- Un petit nombre de lignes a un stock limité (flèches spectrales, larmes de Ghast, souffle de dragon, sac à dos en netherite) : voir `stock` et `reappro_minutes` dans le script.

Toutes ces valeurs sont **à rééquilibrer en jeu** (voir `equilibrage.md`) : elles sont cohérentes entre elles, pas calibrées sur le revenu réel d'un joueur.

## Orbe d'Oblivion (n° 19) : faisable, livré

Le mod Skill Tree (RPG Series) fournit déjà l'objet `skill_tree_rpgs:orb_of_oblivion` (« Réinitialise tous les points de compétence dépensés dans l'arbre de classe »). Le mage le vend, rayon « Oblivion » : rien à coder de plus.

## L'auberge

- **Plats** : de vrais aliments vanilla (ragoût de lapin, côtelette, tourte…) dont le **nom, l'infobulle et les effets** sont dans l'objet lui-même (composants `custom_name`, `lore` et `food` du catalogue). Aucun objet ni texture de plus : le client les rend comme les vanilla.
- **Boissons** : des potions vanilla avec des effets personnalisés (hydromel, cidre, bière brune, vin chaud).
- **Nuitée** (60 Couronnes) : un service, pas un objet. Elle fait pour le joueur (`Aubergiste.rest`) : point de réapparition **à l'auberge**, soins complets, faim comblée, effets négatifs retirés, Régénération II 20 secondes, Absorption II 10 minutes. Elle ne saute pas la nuit : un monde partagé ne doit pas dépendre d'un seul joueur.
- Une ligne du catalogue est un service quand son objet porte `custom_data` `{"service": "nuitee"}`.

## Interface

L'écran de boutique (`ShopScreen`) gagne, pour les longues listes :
- des **pastilles de rayon** (« Tout » puis une par rayon, retour à la ligne automatique) quand le catalogue nomme `"categorie"` sur ses lignes ;
- un **champ de recherche** à partir de 9 lignes.

`ShopCatalogTest` impose une catégorie à chaque ligne d'un catalogue de plus de 12 lignes.

## Devantures

Chaque boutique porte un panneau de devanture imposant, modélisé dans Blockbench, qui annonce son métier et donne envie d'entrer (comme les grandes enseignes d'une ville d'Ocarina of Time) : fiole géante pour l'apothicaire, tête de cheval pour les écuries, enclume et marteau pour la forge, bouclier et épées croisées pour l'armurier, bague au saphir pour le joaillier, grimoire ouvert pour l'enchanteur, chapeau pointu pour le mage, chope débordante pour la taverne, sac d'or pour le bazar, pièce de Couronne pour la banque, marteau de commissaire-priseur pour l'Hôtel des Ventes, dés pour le casino, cible criblée de flèches pour le stand de tir. Blocs `devanture_<métier>`, mode d'emploi dans `cite-imperiale-kit.md`. `ShopFrontSignsTest` vérifie que chaque bâtiment en a une, accrochée à un mur, avec la place autour.

## Tests

- **JUnit** `ShopCatalogTest` : chaque catalogue se lit sans avertissement (les objets vanilla pour de vrai, les objets de mods contre `objets_du_pack.txt`), aucun prix nul, les plats portent leurs effets, les livres leur enchantement, les potions leur potion.
- **GameTests** `BoutiquesTests` : un achat à chacun des 7 vendeurs (prix exact, objet livré), un plat qui garde ses effets, la nuitée (soins, poison retiré, point de réapparition, pas de lit donné), le banquier, le crieur. Le serveur de GameTest n'a pas les mods RPG : il achète la ligne la moins chère qui a chargé.
- **UiShot** : `screen=boutique:armurier,boutique:apothicaire,...` photographie le vrai catalogue (Tout, un rayon, Revendre).

## Limites connues

- Les identifiants de Sophisticated Backpacks (sacs et améliorations) sont ceux de la version 3 du mod, **non vérifiés** : son jar n'est pas dans le dépôt. Une ligne dont l'objet n'existe pas est simplement écartée au chargement, avec un avertissement dans le journal.
- Les ensembles et armes des mods RPG viennent des fichiers de langue des jars : un objet qui n'aurait pas d'entrée de langue serait refusé par le script alors qu'il existe. À ajouter à `objets_du_pack.txt` si ça arrive.
- Les paliers T1/T2/T3 supposent que `warrior`, `rogue`, `paladin`, `archer`, `wizard`, `priest`, `kelp` sont des ensembles de début, `berserker`, `assassin`, `crusader`, `ranger`, `arcane/fire/frost`, `prior`, `hurricane/mountain/ocean` de milieu de jeu et `netherite_*` de fin. À confirmer avec les statistiques réelles des mods.
- Les rouleaux et livres de sorts (Spell Engine) ne sont pas à vendre : ce sont des objets pilotés par données, sans identifiant propre.
