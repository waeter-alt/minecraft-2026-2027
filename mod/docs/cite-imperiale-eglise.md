# Cité impériale : l'église, la salle des portails et le tableau des groupes

Chantier « église » (n° 11 et 16 de `cite-imperiale-batiments.md`). Code dans `fr.kodistan.interregne.cite.eglise` (écrans dans `client.cite`), blocs générés par `art/cite-eglise/gen_eglise.py`.

## Ce qu'on y trouve

- **La cathédrale** (28 × 44, entrée au sud, sol à Y84) : nef de 15 de large avec voûte en ogive, bas-côtés, arcs-boutants, abside en demi-rond sous un toit conique, vitraux colorés, jardin derrière (deux cerisiers, deux bassins, haies, bancs, un chat) et parvis devant (marches, jardinières, colporteur et son étal, un chat).
- **Le grand clocher** (environ 68 blocs de haut, le repère de la ville après le palais) : porche et grand portail à trois voussures, **rosace** de 13 blocs, tribune avec l'orgue, salle de l'horloge avec **un cadran sur chaque face**, beffroi aux **cloches** (de vraies cloches du jeu, elles sonnent), couronne à créneaux et quatre pinnacles, lanterne ronde, flèche d'ardoise et girouette. On y monte à pied, par une suite d'escaliers, jusqu'à la plateforme.
- **La salle des portails**, sous la nef, par le grand escalier du porche : dix portails dans les deux murs longs (sept arènes en rouge et or, trois donjons en violet et noir), une estrade au fond avec une gemme géante, deux livres flottants et **le portier des portails**.
- **Le tableau des groupes** : un petit abri de bois à six panneaux, devant l'église.

## Les portails : où ils mènent, et la file d'attente

Chaque portail est un cadre de pierre autour d'un bloc `interregne:portail_surface`. Quel portail c'est se lit dans l'état du bloc (propriété `portail`, de 0 à 9 : arène 1 à 7, puis donjon 1 à 3, dans `PortalDefs`) : **l'ordre ne change jamais**, un nouveau portail va à la fin.

**Destinations** : `data/interregne/cite_portails.json`, relu à chaque `/reload` (le journal dit « N portails configurés, M actifs »).

```json
{ "portails": { "arene_1": { "nom": "Arène du Croissant",
    "destination": { "dimension": "minecraft:overworld", "x": 120.5, "y": 70, "z": -40.5, "orientation": 90 } } } }
```

- Les ids sont `arene_1` à `arene_7` et `donjon_1` à `donjon_3`. `nom` est facultatif. `orientation` : sens du regard à l'arrivée (0 = sud, 90 = ouest, 180 = nord, -90 = est).
- **Aujourd'hui toutes les destinations sont vides** (`dimension` vide, `x`, `y`, `z` à `null`) : les dix portails sont inactifs. Pour en ouvrir un, il suffit de remplir ces quatre champs puis `/reload`.
- Une destination à moitié remplie, ou une dimension qui n'existe pas, laisse le portail inactif, avec une ligne dans le journal ; elle n'abîme jamais le reste du fichier.

**Ce qui se passe quand on s'approche** (`PortalService`, tout côté serveur) :

| Le portail est… | Clic droit sur la surface | Marcher dedans |
|---|---|---|
| ouvert | téléporte, et sort de toute file | téléporte |
| fermé | s'inscrit dans sa file ; un deuxième clic en sort | s'inscrit (jamais ne sort, et pas plus d'une fois par 3 s) |
| ouvert mais sa dimension n'existe pas | message d'erreur, rien ne bouge, pas d'inscription | idem |

La file : ordre d'arrivée, **une file par joueur** (s'inscrire ailleurs le déplace), 64 places par portail, expiration après 30 minutes, vidée à la déconnexion et au redémarrage du serveur. Toutes les secondes, un portail qui vient de recevoir sa destination **envoie dans l'ordre tous ceux qui l'attendent** (message « s'ouvre : vous y êtes envoyé »).

**Le portier** (`portier_portails`, comportement spécial du vendeur, skin fait par `art/cite-eglise/gen_portier.py`) : un clic droit ouvre sa fenêtre, qui explique le principe et liste les dix portails (Ouvert / Fermé · n en file / votre place), avec le bouton « Entrer », « S'inscrire » ou « Quitter ». Chaque clic est contrôlé par le serveur : le portier doit être là et à moins de 6 blocs.

## Le tableau des groupes

Un clic droit sur n'importe quel panneau (`interregne:tableau_groupes`) ouvre la même liste, partagée par tout le serveur : les annonces « je cherche un groupe pour… » (arène ou donjon, numéro ou « au choix », un mot de 32 caractères au plus), la plus récente en haut, avec le temps restant. **Une annonce par joueur** (en publier une autre remplace la première), **vingt minutes** de vie, 40 annonces au plus, sauvegardées avec le monde (`GroupBoardData`). Le serveur vérifie qu'un vrai panneau est là, à moins de 8 blocs, et nettoie la note (pas de codes de formatage, une seule ligne).

## Les blocs

Dans l'onglet créatif « Église et portails » :

| Bloc | Rôle |
|---|---|
| `portail_surface` | voile d'énergie animé (rouge et or pour une arène, violet et turquoise pour un donjon), sans collision, lumière 11, incassable hors créatif |
| `pierre_runique` | pierre à runes lumineuses des cadres (lumière 6) |
| `vitrail_bleu` `_rouge` `_or` `_vert` `_violet` | verre au plomb translucide (lumière 7) : fenêtres et rosace |
| `cadran_horloge` | cadran des quatre faces du clocher |
| `tableau_groupes` | panneau d'affichage |

Pour retoucher l'apparence : ouvrir `art/cite-eglise/bbmodel/<bloc>.bbmodel` dans Blockbench, ou modifier `gen_eglise.py` puis `python art/cite-eglise/gen_eglise.py` (régénère textures, modèles, blockstates, loot et noms français). La logique reste du Java.

## Les générer et les regarder

```
/interregne cite generer batiments <x> <y> <z> sync     # l'église et le tableau
/interregne cite generer pnj <x> <y> <z> sync           # le portier, le colporteur, les chats
```

L'église dessine tout son sol : la cave, les escaliers et le parvis comprennent. Reconstruire la parcelle ne double rien (les PNJ sont remplacés, pas ajoutés).

## Tests

- `./gradlew test --tests "fr.kodistan.interregne.cite.*"` : `EgliseLogicTest` (config, files, annonces, expiration, nettoyage des notes), `EgliseBuildTest` (dix portails de 15 blocs chacun, un seul portier, quatre cadrans, la hauteur du clocher, les fichiers de chaque bloc), **`EgliseWalkTest`** (un marcheur part de la rue et doit atteindre l'autel, la nef, la tribune, la salle de l'horloge, le beffroi, la plateforme, le portier et le devant des dix portails : il a déjà attrapé un orgue qui bouchait un escalier), et les contrôles communs de `CiteStructuresTest` (toits qui montent vers le faîte, rien ne flotte, porte avec une sortie à pied).
- `./gradlew runGameTestServer` : `EgliseTests`, sur un vrai serveur (file qui se vide dans l'ordre à l'ouverture, portail ouvert, dimension absente, portée du portier, tableau).
- Images : `build/cite-shots/cathedrale/` (`apercu-iso-0…3`, `apercu-sud`, `apercu-dessus`, coupes `coupe-longitudinale`, `coupe-nef`, `coupe-tour`, `crypte-*`).
- UiShot : `screen=portails`, `screen=tableau`.

## Ce qui n'a pas pu être vérifié sans client

Rien de ce qui suit n'a été vu dans le jeu (aucun client n'a été lancé pour ce chantier) : le **rendu** des blocs custom (portail translucide et animé, vitraux, cadran, panneau), les **deux fenêtres** (la mise en page suit les composants des autres écrans, mais pas de capture UiShot), le **skin** du portier, la lumière des cloches et du clocher la nuit, et les modifications de terrain à Y84 sur le vrai monde. À regarder en premier : `/interregne cite generer tout` sur un monde plat, puis traverser le parvis, descendre à la salle des portails et cliquer sur un portail et sur le portier.

## Changements dans les fichiers partagés

- `plan.json` : l'église passe de Y86 à Y84 avec `"entree": "sud"`, le tableau reçoit `"entree": "sud"` (sans quoi sa façade tournait vers l'ouest). Y86 faisait tomber le parvis de 5 blocs sur 3 rangées de marches ; à Y84 on descend d'un bloc par marche jusqu'à la rue.
- `InterregneMod.java` (deux lignes), `CiteChantiers.java` (une ligne), `UiScenarios.java` (deux lignes), `fr_fr.json` (les noms des blocs).
