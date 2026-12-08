# Cité impériale : l'église, la salle des portails et le tableau des groupes

Chantier « église » (n° 11 et 16 de `cite-imperiale-batiments.md`). Code dans `fr.kodistan.interregne.cite.eglise` (écrans dans `client.cite`), blocs générés par `art/cite-eglise/gen_eglise.py`.

## Ce qu'on y trouve

- **La cathédrale** (28 × 44, entrée au sud, sol à Y84) : nef de 15 de large avec voûte en ogive, bas-côtés, arcs-boutants, abside en demi-rond sous un toit conique, vitraux colorés, jardin derrière (deux cerisiers, deux bassins, haies, bancs, un chat) et parvis devant (marches, jardinières, colporteur et son étal, un chat).
- **Le grand clocher** (environ 68 blocs de haut, le repère de la ville après le palais) : porche et grand portail à trois voussures, **rosace** de 13 blocs, tribune avec l'orgue, salle de l'horloge avec **un cadran sur chaque face**, beffroi aux **cloches** (de vraies cloches du jeu, elles sonnent), couronne à créneaux et quatre pinnacles, lanterne ronde, flèche d'ardoise et girouette. On y monte à pied, par une suite d'escaliers, jusqu'à la plateforme.
- **La salle des portails**, sous la nef, par le grand escalier du porche : quatre portails dans les deux murs longs (le portail de l'arène du jour en rouge et or, trois donjons en violet et noir), une estrade au fond avec une gemme géante, deux livres flottants et **le portier des portails**.
- **Le tableau des groupes** : un petit abri de bois à six panneaux, devant l'église.

## Les portails : où ils mènent, et la file d'attente

**Le principe, en clair** (décision de Duncan, 2026-12-08) : **3 portails pour les 3 donjons, et UN SEUL portail pour l'arène.** La destination du portail d'arène change chaque jour : une arène par jour de la semaine, en heure de Paris. La salle garde son ambiance.

| Jour (heure de Paris) | Arène (`atelier/docs/semaine.md`) |
|---|---|
| 1, lundi | Le Croissant |
| 2, mardi | Le Feu |
| 3, mercredi | La Jungle |
| 4, jeudi | Le Piège |
| 5, vendredi | Les Abysses |
| 6, samedi | Les Ténèbres |
| 7, dimanche | Les Portes |

`semaine.md` numérote les jours de 1 à 7 sans les nommer : **jour 1 = lundi est une hypothèse** (ordre de la semaine française), à confirmer par Duncan. Toute la correspondance vit dans `cite_portails.json` : la changer ne demande pas de code. Le jour se calcule dans `ArenaDuJour` (fuseau `Europe/Paris`, changements d'heure compris) ; le nom du portail dit l'arène du jour : « Arène du jour : Le Feu ».

Chaque portail est un cadre de pierre autour d'un bloc `interregne:portail_surface`. Quel portail c'est se lit dans l'état du bloc (propriété `portail`, de 0 à 9, dans `PortalDefs`) : l'arène du jour garde l'index 0 (l'ancienne arène 1), les donjons 1 à 3 les index 7 à 9. **Un index ne change jamais de sens**, parce qu'il est enregistré dans chaque monde déjà généré. Les index 1 à 6 (les six autres arènes, retirées le 2026-12-08) ne correspondent plus à rien : un bloc d'un vieux monde qui les porte encore est un portail inerte (une ligne dans le journal par index et par démarrage), jusqu'à ce que la salle soit régénérée.

Dans la salle : le portail d'arène occupe une **grande baie** sur les travées 2 et 3 du mur ouest (7 de large, 6 de haut, linteau clouté d'or, bande de laine rouge et or incrustée dans le dallage devant, à fleur du sol pour que le passage reste de plain-pied) ; les trois donjons occupent les travées 2 à 4 du mur est. Les autres travées sont des **niches** (bannière, brasero, deux bancs du kit) qui gardent le rythme des piliers et des lanternes. La voûte, le tapis, les lustres, l'estrade, le portier, la gemme et les livres ne bougent pas.

**Destinations** : `data/interregne/cite_portails.json`, relu à chaque `/reload` (le journal dit « N portails configurés, M actifs »).

```json
{ "portails": {
    "arene":    { "nom": "Arène du jour",
                  "jours": { "1": { "nom": "Le Croissant",
                                    "destination": { "dimension": "minecraft:overworld", "x": 57.5, "y": 87, "z": -255.5, "orientation": 90 } },
                             "…": "…",
                             "7": { "nom": "Les Portes", "destination": { … } } } },
    "donjon_1": { "nom": "Donjon 1",
                  "destination": { "dimension": "minecraft:overworld", "x": 120.5, "y": 70, "z": -40.5, "orientation": 90 } } } }
```

- Les ids sont `arene` et `donjon_1` à `donjon_3` (les anciens `arene_1` à `arene_7` sont refusés, avec une ligne dans le journal). `nom` est facultatif. `orientation` : sens du regard à l'arrivée (0 = sud, 90 = ouest, 180 = nord, -90 = est).
- L'arène n'a pas de destination à elle : chaque jour de `jours` (clés `1` à `7`, toute autre clé est refusée et journalisée) a son nom et sa destination. La destination est lue **au moment du passage**, pas à l'ouverture de la fenêtre du portier.
- **Aujourd'hui toutes les destinations sont vides** (`dimension` vide, `x`, `y`, `z` à `null`) : les quatre portails sont inactifs. Les arènes vivent dans le monde à part `Arene Semaine`, qui n'est pas sur le serveur de la cité ; comment elles y arriveront reste à décider. Pour ouvrir un portail, il suffit de remplir ces quatre champs puis `/reload`.
- Une destination à moitié remplie, ou une dimension qui n'existe pas, laisse le portail inactif, avec une ligne dans le journal ; elle n'abîme jamais le reste du fichier.

**Ce qui se passe quand on s'approche** (`PortalService`, tout côté serveur) :

| Le portail est… | Clic droit sur la surface | Marcher dedans |
|---|---|---|
| ouvert | téléporte, et sort de toute file | téléporte |
| fermé | s'inscrit dans sa file ; un deuxième clic en sort | s'inscrit (jamais ne sort, et pas plus d'une fois par 3 s) |
| ouvert mais sa dimension n'existe pas | message d'erreur, rien ne bouge, pas d'inscription | idem |

La file : ordre d'arrivée, **une file par joueur** (s'inscrire ailleurs le déplace), 64 places par portail, expiration après 30 minutes, vidée à la déconnexion et au redémarrage du serveur. Toutes les secondes, un portail qui vient de recevoir sa destination **envoie dans l'ordre tous ceux qui l'attendent** (message « s'ouvre : vous y êtes envoyé »).

**La file de l'arène vaut pour son jour** (clé `arene@<jour>`) : à minuit, heure de Paris, la file de la veille est **vidée sans téléportation**, et chacun reçoit « La file de l'arène a été vidée : l'arène du jour a changé. ». Personne n'est donc envoyé d'office dans l'arène du lendemain, pas même un joueur qui s'était inscrit la veille et n'est plus devant son clavier. Garder les inscrits pour l'arène du lendemain serait une autre règle, à changer dans `PortalService.release`.

**Le portier** (`portier_portails`, comportement spécial du vendeur, skin fait par `art/cite-eglise/gen_portier.py`) : un clic droit ouvre sa fenêtre, qui explique le principe et liste les quatre portails (Ouvert / Fermé · n en file / votre place), avec le bouton « Entrer », « S'inscrire » ou « Quitter ». Chaque clic est contrôlé par le serveur : le portier doit être là et à moins de 6 blocs.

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

- `./gradlew test --tests "fr.kodistan.interregne.cite.*"` : `EgliseLogicTest` (config, files, annonces, expiration, nettoyage des notes), `ArenaDuJourTest` (les 7 jours, minuit, décalage avec l'heure UTC, les deux changements d'heure, le nom qui suit le jour), `EgliseBuildTest` (quatre portails aux index 0, 7, 8 et 9 : 42 blocs pour l'arène, 15 pour chaque donjon, un seul portier, quatre cadrans, la hauteur du clocher, les fichiers de chaque bloc), **`EgliseWalkTest`** (un marcheur part de la rue et doit atteindre l'autel, la nef, la tribune, la salle de l'horloge, le beffroi, la plateforme, le portier et le devant des dix travées (quatre portails, six niches) : il a déjà attrapé un orgue qui bouchait un escalier), et les contrôles communs de `CiteStructuresTest` (toits qui montent vers le faîte, rien ne flotte, porte avec une sortie à pied).
- `./gradlew runGameTestServer` : `EgliseTests`, sur un vrai serveur (file qui se vide dans l'ordre à l'ouverture, portail ouvert, dimension absente, portée du portier, file de l'arène jamais envoyée dans l'arène du lendemain, tableau).
- Images : `build/cite-shots/cathedrale/` (`apercu-iso-0…3`, `apercu-sud`, `apercu-dessus`, coupes `coupe-longitudinale`, `coupe-nef`, `coupe-tour`, `crypte-*`).
- UiShot : `screen=portails`, `screen=tableau`.

## Ce qui n'a pas pu être vérifié sans client

Rien de ce qui suit n'a été vu dans le jeu (aucun client n'a été lancé pour ce chantier) : le **rendu** des blocs custom (portail translucide et animé, vitraux, cadran, panneau), les **deux fenêtres** (la mise en page suit les composants des autres écrans, mais pas de capture UiShot), le **skin** du portier, la lumière des cloches et du clocher la nuit, et les modifications de terrain à Y84 sur le vrai monde. À regarder en premier : `/interregne cite generer tout` sur un monde plat, puis traverser le parvis, descendre à la salle des portails et cliquer sur un portail et sur le portier.

## Changements dans les fichiers partagés

- `plan.json` : l'église passe de Y86 à Y84 avec `"entree": "sud"`, le tableau reçoit `"entree": "sud"` (sans quoi sa façade tournait vers l'ouest). Y86 faisait tomber le parvis de 5 blocs sur 3 rangées de marches ; à Y84 on descend d'un bloc par marche jusqu'à la rue.
- `InterregneMod.java` (deux lignes), `CiteChantiers.java` (une ligne), `UiScenarios.java` (deux lignes), `fr_fr.json` (les noms des blocs).
