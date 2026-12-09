# Cité impériale — catalogue des schématiques (étape 3)

> Liens envoyés par Duncan le 2026-12-02, lus un par un. Les numéros entre parenthèses renvoient à [`cite-imperiale-batiments.md`](cite-imperiale-batiments.md).
> **Je n'achète et je ne télécharge rien moi-même** : les fichiers vont dans `art/schematiques/cite-imperiale/`, déposés par Duncan.

## Gratuites (3)

| Lien | Nom | Ce que c'est | Format | Usage proposé |
|---|---|---|---|---|
| [26269](https://www.minecraft-schematics.com/schematic/26269/) | Medieval Cathedral | Cathédrale gothique, deux flèches, rosace, grand escalier d'entrée | .litematic | **Église / salle des portails (11)** |
| [31546](https://www.minecraft-schematics.com/schematic/31546/) | Large Garden with Orchard | Grand jardin avec verger, cultures | .schem | Jardins du palais (plateforme, 1) |
| [31535](https://www.minecraft-schematics.com/schematic/31535/) | Garden with Orchard | Jardin moyen avec verger | .schem | Faubourgs (35) ou parcelles de la colonie |

## Payantes (16) — à toi de décider lesquelles tu achètes

| Lien | Nom | Ce que c'est | Format | Où l'acheter | Usage proposé |
|---|---|---|---|---|---|
| [Velmont Crest](https://www.planetminecraft.com/project/velmont-crest-medieval-manor-survival-friendly/) | Velmont Crest | Grand manoir, toits sombres, murs blancs à colombages, intérieur complet (15 739 blocs) | .schem, .litematic, monde | Patreon de Guuis | **Banque impériale (8)** ou Hôtel des Ventes (9) |
| [Emberpeak Lodge](https://www.planetminecraft.com/project/emberpeak-lodge-fairytale-medieval-manor-survival-friendly/) | Emberpeak Lodge | Manoir de conte, toits roses, tours pointues, sans intérieur (9 190 blocs) | .schem, .litematic, monde | Patreon de Guuis | **Tour du mage (18)**, en passant les toits du rose au violet |
| [32226](https://www.minecraft-schematics.com/schematic/32226/) | Frostforge Manor | Petit manoir, pierre sombre, bois chaud, toit raide (décor enneigé) | ? | minecraft-schematics (payant) | **Forge (14)** |
| [32317](https://www.minecraft-schematics.com/schematic/32317/) | Dark Spire Medieval House | Petite maison, flèche de pierre sombre, toits gothiques, balcons | ? | minecraft-schematics (payant) | **Enchanteur (20)** |
| [32242](https://www.minecraft-schematics.com/schematic/32242/) | Amanita | Maison champignon féerique, 57 × 36 × 52 | .litematic, .schem, monde | minecraft-schematics / Patreon de 130RED | **Apothicaire (21)**, mais bien plus grande que prévu (20 × 18) |
| [32071](https://www.minecraft-schematics.com/schematic/32071/) | Medieval House (tour-manoir) | Manoir avec tour d'angle, toit orange, colombages, intérieur meublé | .litematic, monde | minecraft-schematics (payant) | **Bazar (22)** ou bijouterie (23) |
| [31776](https://www.minecraft-schematics.com/schematic/31776/) | Set Red-roofed Medieval Houses | Lot de bâtiments assortis à toits rouges : manoirs, tours, maisons de ville | .litematic, monde | minecraft-schematics (payant), même autrice que 32071 | **Maisons (29) et petites boutiques** : colle pile à la direction artistique |
| [32080](https://www.minecraft-schematics.com/schematic/32080/) | Medieval Street | Îlot dense : maisons hautes à colombages, pignons à redans, place pavée, étals, auvents | ? | boutique Spaleforce | **Maisons du sud (29) et étals du marché (10)** |
| [31736](https://www.minecraft-schematics.com/schematic/31736/) | Honey Garden Shop | Boutique-jardin sur le thème des abeilles, intérieur décoré | .schematic, .litematic, monde | minecraft-schematics (payant) | Petite boutique de la place (épicerie, miel) : pas dans la liste, à placer si tu la gardes |
| [31870](https://www.minecraft-schematics.com/schematic/31870/) | Custom Trees Normal | Arbres sur mesure | ? | Patreon de MellowHat | Arbres dans la ville |
| [31871](https://www.minecraft-schematics.com/schematic/31871/) | Custom Poplar Yellow Trees | Peupliers jaunes | ? | Patreon de MellowHat | Arbres dans la ville, bords des canaux |
| [31957](https://www.minecraft-schematics.com/schematic/31957/) | Custom Poplar Red Trees | Peupliers rouges | ? | Patreon de MellowHat | Arbres dans la ville |
| [30662](https://www.minecraft-schematics.com/schematic/30662/) | Oak Tree Building Package | Pack de chênes de toutes tailles, jeunes pousses → bosquets | .litematic, Axiom .bp | minecraft-schematics (payant) | Forêt NO et campagne (remplace les arbres vanilla) |
| [30200](https://www.minecraft-schematics.com/schematic/30200/) | Big Flowered Tree | Grand arbre tordu avec lanternes violettes | ? | minecraft-schematics (payant) | **À côté de la tour du mage (18)** : le violet colle |
| [32316](https://www.minecraft-schematics.com/schematic/32316/) | Beech Lantern Tree | Hêtre tordu avec grosses lanternes, socle de pierre | ? | minecraft-schematics (payant) | Place de la fontaine (6) ou jardins du palais |
| [28453](https://www.minecraft-schematics.com/schematic/28453/) | Japanese Bridge | Pont japonais | ? | Patreon de MellowHat | Ponts des canaux ; attention, style japonais au milieu du médiéval |

## Ce qui manque encore (priorité 1 et 2)

Aucun lien pour l'instant pour : **palais impérial (1)**, **porte principale à tours rondes (31)**, **taverne (15)**, **atelier d'armes (17)**, **écuries (13)**, Hôtel des Ventes (9) si Velmont Crest va à la banque, casino (24), stand de tir (25).

## Quand les fichiers arrivent

- Formats que je devrai lire : `.litematic` (le plus courant ici), `.schem`, `.schematic`. Les mondes complets (« Java world ») servent seulement de secours. Axiom `.bp` n'est pas prévu.
- Pour chaque fichier : taille réelle, orientation de l'entrée, sens des toits (`check_blueprints.py`), puis remplacement des blocs vanilla par notre kit custom.
- Plusieurs bâtiments ne feront pas la taille prévue dans le plan chiffré (Amanita : 57 × 36). Je décale les parcelles, pas le style.

## Décision du 2026-12-02 : on télécharge les gratuites, on s'inspire des payantes

Duncan : « télécharge ce que tu peux télécharger et pour les autres contente toi de les reproduire à partir des images ».

- **Gratuites (3)** : le téléchargement sur minecraft-schematics.com demande un compte. Duncan se connecte lui-même dans le panneau navigateur, puis je télécharge.
- **Payantes (16)** : on n'achète rien. Je construis **nos propres bâtiments dans le même esprit** (silhouette, matériaux, couleurs), générés par le mod comme le terrain. Ce ne sont pas des copies bloc par bloc : quelques images ne le permettent pas, et nos blocs custom remplaceront de toute façon le vanilla.

## Fiches de style (relevées sur les images)

| Pour | Inspiré de | Silhouette | Matériaux et couleurs | Détails qui font le style |
|---|---|---|---|---|
| Forge (14) | Frostforge Manor | Maison-pignon très haute et étroite (pignon raide, 3 niveaux sous le toit), appentis de forge ouvert sur le côté | Toit ardoise gris foncé ; charpente bois brun foncé ; remplissage crème ; soubassement pierre grise | Haute cheminée de pierre qui fume ; foyer rougeoyant sous l'appentis ; lanternes ; lierre sur la pierre ; petite fenêtre ronde dans le pignon |
| Banque (8) | Velmont Crest | Grand manoir large, toiture complexe à plusieurs pignons et lucarnes | Toit ardoise sombre ; murs blancs à colombages bois foncé ; soubassement pierre ; fenêtres bleutées | Balcons de bois en encorbellement ; lucarnes nombreuses ; aspect cossu et massif |
| Tour du mage (18) | Emberpeak Lodge | Corps de manoir + tour centrale très haute à flèche + tourelle conique | Toits roses → **violets** chez nous ; colombages bois clair ; pierre au pied | Flèches très pointues ; tourelles en encorbellement ; arbre aux lanternes violettes à côté (Big Flowered Tree) |
| Apothicaire (21) | Amanita | Maison champignon : grand chapeau rouge à pois blancs, chapeaux secondaires, tronc crème | Rouge et blanc, brun, mousse, fleurs violettes | Escalier extérieur qui tourne ; plus petit que l'original (20 × 18 dans notre plan) |
| Bazar (22) | Tour-manoir orange | Maison haute avec tour d'angle élancée à toit conique et flèche | Toit orange vif ; colombages bois clair sur crépi blanc ; soubassement pierre | Étages en encorbellement ; petit balcon ; épi de faîtage |
| Maisons (29) et petites boutiques | Lot à toits rouges + Medieval Street | Maisons de ville de 2 à 4 étages, pignons sur rue, parfois à redans, tourelles d'angle | Toits rouges dominants (variantes ardoise et brun) ; façades crème et colombages | Rez-de-chaussée en pierre ; étals, auvents rayés et tonneaux au pied des maisons de la place |
| Enchanteur (20) | Dark Spire (image indisponible) | Maison gothique avec flèche de pierre sombre | Pierre sombre, bois chaud | Balcons, drapeau en haut de la flèche |
| Arbres de la ville | Peupliers et hêtres aux lanternes | Peupliers fins et hauts ; grands arbres tordus avec lanternes suspendues | Feuillages vert, jaune d'or, rouge | Rangées de peupliers le long des canaux ; un grand arbre à lanternes sur la place |
