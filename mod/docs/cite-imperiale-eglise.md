# Cité impériale : l'église, la salle des portails et le tableau des groupes

Chantier « église » (n° 11 et 16 de `cite-imperiale-batiments.md`). Code dans `fr.kodistan.interregne.cite.eglise` (écrans dans `client.cite`), blocs générés par `art/cite-eglise/gen_eglise.py`.

## Ce qu'on y trouve

- **La cathédrale** (28 × 44, entrée au sud, sol à Y84) : nef de 15 de large avec voûte en ogive, bas-côtés, arcs-boutants, abside en demi-rond sous un toit conique, vitraux colorés, jardin derrière (deux cerisiers, deux bassins, haies, bancs, un chat) et parvis devant (marches, jardinières, colporteur et son étal, un chat).
- **Le grand clocher** (environ 68 blocs de haut, le repère de la ville après le palais) : porche et grand portail à trois voussures, **rosace** de 13 blocs, tribune avec l'orgue, salle de l'horloge avec **un cadran sur chaque face**, beffroi aux **cloches** (de vraies cloches du jeu, elles sonnent), couronne à créneaux et quatre pinnacles, lanterne ronde, flèche d'ardoise et girouette. On y monte à pied, par une suite d'escaliers, jusqu'à la plateforme.
- **La salle des portails**, sous la nef, par le grand escalier du porche : cinq portails dans les deux murs longs (le portail de l'arène du jour en rouge et or, quatre donjons en violet et noir), une estrade au fond avec une gemme géante, deux livres flottants et **le portier des portails**.
- **Le tableau des groupes** : un petit abri de bois à six panneaux, devant l'église.

## Les portails : où ils mènent, et la file d'attente

**Le principe, en clair** (décision de Duncan, 2026-12-08) : **un portail par donjon (4 depuis le 2026-12-24), et UN SEUL portail pour l'arène.** Le portail d'arène mène à **l'arène ouverte en ce moment** : celle de la rotation de la semaine (`Config` `arena.rotation`, lundi à dimanche, heure de Paris), ou celle qu'un intendant a ouverte ou fermée (`/arene ouvrir|fermer|auto`, bientôt `/admin`). Il n'y a plus de calendrier propre au portail (l'ancien `ArenaDuJour` et les « jours » de `cite_portails.json` ont été retirés le 2026-12-16) : le portail et `/arene rejoindre` ne peuvent plus diverger. Son nom dit l'arène : « Arène du jour : Le Feu ».

### Entrer dans l'arène par le portail

Marcher dans la surface, cliquer dessus ou « Entrer » chez le portier, c'est **la même entrée que `/arene rejoindre`** (`ArenaSessions.enter`) : inventaire mis à l'abri, mode Aventure, kit de base. Un refus s'affiche tel quel (barre d'action en marchant, chat au clic, bandeau dans la fenêtre du portier) :

| L'arène est… (`ArenaRuntime.status()`) | Le portail répond | Fenêtre du portier |
|---|---|---|
| ouverte | entrée | « Ouverte · n joueurs », bouton « Entrer » |
| en cours de pose | « Arène en préparation : elle ouvre dans un instant. » | « En préparation », bouton grisé |
| fermée par un intendant | « L'arène est fermée par un intendant. » | « Fermée », bouton grisé |
| aucune aujourd'hui | « Aucune arène n'est ouverte en ce moment. » | « Fermée », bouton grisé |
| pose en échec | « L'arène du jour n'a pas pu être installée : préviens un intendant. » | « Indisponible » |

Les autres refus sont ceux de `/arene rejoindre` : frappé il y a moins de 10 s, guerre de sa ville en cours, spectateur, réserve d'inventaire pas réglée, plus **une partie en cours au stand de tir** (l'arc et les flèches prêtés partiraient dans la réserve et reviendraient à la sortie). Cas particuliers :

- **À cheval ou en bateau** : la monture traverse le portail, le joueur en descend, elle reste dans la salle.
- **En créatif** : marcher dans le portail n'emmène pas (pour bâtir la salle sans se retrouver dans l'arène), un clic sur la surface le fait ; le mode créatif est rendu à la sortie.
- **Double clic, deux joueurs en même temps** : l'entrée est faite sur le fil du serveur, le second clic répond « Tu es déjà dans l'arène. ».
- La fenêtre du portier ne se rouvre pas par-dessus l'arène après « Entrer ».

### Le retour : devant le portail, jamais aussitôt dedans

À l'entrée, la position de retour (`RETURN` du joueur et `Depart` de la réserve, toujours le même point) est **calculée devant le portail** (`PortalExit`) : du côté d'où vient le joueur (sa position par rapport à la surface, peu importe où il regarde : entrer à reculons ne change rien), à 2 blocs, sinon 3 puis 1, sinon de l'autre côté ; il faut un sol, deux blocs libres, ni liquide ni feu ; le joueur revient **tourné vers la salle**. Si aucun point n'est sûr, le portail refuse (« Ce portail n'a pas de sortie sûre devant lui : préviens un intendant. ») plutôt que de renvoyer quelqu'un dans le mur. Depuis la fenêtre du portier, le retour est l'endroit où le joueur se tient.

Toutes les sorties ramènent là : `/arene quitter`, le bouton « Quitter l'arène » du guichet, la fermeture par un intendant, le changement d'arène à minuit, une nouvelle pose, et la déconnexion (le joueur se reconnecte devant le portail). Ensuite le portail **ne reprend pas le joueur pendant 5 s** (`PortalService.RETURN_GRACE`) : « Tu reviens de l'arène : attends un instant avant d'y retourner. »

### Sortir sans connaître `/arene quitter`

Le menu du **guichetier** (le menu des kits ouvert au comptoir de l'arène) a un bouton rouge **« Quitter l'arène »** à droite du compte à rebours. Il suit exactement la règle de `/arene quitter` (`ArenaSessions.leave`, revérifiée par le serveur) : grisé pendant 10 s après un coup reçu, avec « Tu viens d'être frappé : pas de fuite en plein combat (encore n s). » au survol. Il n'est pas proposé dans le menu des kits ouvert depuis l'écran de mort : un joueur mort vient d'être frappé, le bouton y serait presque toujours grisé, et l'écran de mort garde son comportement.

### Pour `/admin`

- `ArenaRuntime.status()` : `OPEN`, `PREPARING`, `FAILED` ou `CLOSED` ; `open()`, `preparing()`, `failedArena()` disent quelle arène.
- `PortalQueues.peek(key)` (file sans effet de bord) et `since(key, joueur)` ; la clé d'une file est `PortalQueues.key(def)` (l'id du donjon).
- `PortalService.adminView(server)` : pour l'arène, statut, arène montrée, nom lu par les joueurs, forçage, joueurs dedans et réponse du portail ; pour chaque donjon, destination (ou null), dimension dédiée ou non, file (nom et attente) et joueurs présents dans sa dimension si elle est dédiée.

Chaque portail est un cadre de pierre autour d'un bloc `interregne:portail_surface`. Quel portail c'est se lit dans l'état du bloc (propriété `portail`, de 0 à 10, dans `PortalDefs`) : l'arène du jour garde l'index 0 (l'ancienne arène 1), les donjons 1 à 4 les index 7 à 10. **Un index ne change jamais de sens**, parce qu'il est enregistré dans chaque monde déjà généré. Les index 1 à 6 (les six autres arènes, retirées le 2026-12-08) ne correspondent plus à rien : un bloc d'un vieux monde qui les porte encore est un portail inerte (une ligne dans le journal par index et par démarrage), jusqu'à ce que la salle soit régénérée.

Dans la salle : le portail d'arène occupe une **grande baie** sur les travées 2 et 3 du mur ouest (7 de large, 6 de haut, linteau clouté d'or, bande de laine rouge et or incrustée dans le dallage devant, à fleur du sol pour que le passage reste de plain-pied) ; les quatre donjons occupent les travées 2 à 5 du mur est, dans l'ordre depuis l'estrade. Les autres travées sont des **niches** (bannière, brasero, deux bancs du kit) qui gardent le rythme des piliers et des lanternes. La voûte, le tapis, les lustres, l'estrade, le portier, la gemme et les livres ne bougent pas.

**Destinations des donjons** : `data/interregne/cite_portails.json`, relu à chaque `/reload` (le journal dit « N portails configurés, M donjons ouverts »).

```json
{ "portails": {
    "arene":    { "nom": "Arène du jour" },
    "donjon_1": { "nom": "Donjon 1",
                  "destination": { "dimension": "minecraft:overworld", "x": 120.5, "y": 70, "z": -40.5, "orientation": 90 } } } }
```

- Les ids sont `arene` et `donjon_1` à `donjon_4` (les anciens `arene_1` à `arene_7` sont refusés, avec une ligne dans le journal). `nom` est facultatif. `orientation` : sens du regard à l'arrivée (0 = sud, 90 = ouest, 180 = nord, -90 = est).
- L'arène n'a qu'un nom : une `destination` ou des `jours` laissés pour elle sont ignorés, avec une ligne dans le journal.
- **Donjons 3 et 4 : destination vide**, portail « Bientôt ». Le donjon 4 (Luca) n'a encore ni nom (« Quatrième donjon » est provisoire) ni dimension : voir « Brancher le donjon 4 » plus bas.
- **Dans un donjon, on ne perd rien en mourant** (décision de Duncan, 2026-12-20) : ni or, ni sac à dos, ni objet, ni accessoire, ni XP, lave et vide compris. Cela se déclare à un seul endroit, `data/interregne/tags/dimension_type/sans_perte.json` : **à l'ouverture d'un donjon, y ajouter une ligne**, le type de sa dimension (par exemple `"interregne:donjon_1"`, le fichier de `dimension_type/`). Le donjon a donc besoin de son propre type de dimension : ajouter `minecraft:overworld` supprimerait la perte dans tout le monde normal. Si un portail ouvert mène à une dimension oubliée, le journal le dit au démarrage et à chaque `/reload`. Les deux types des arènes y sont déjà. Code : `pvp/SansPerte`, lu par `pvp/DeathRule`.
- Une destination à moitié remplie, ou une dimension qui n'existe pas, laisse le portail inactif, avec une ligne dans le journal ; elle n'abîme jamais le reste du fichier.

**Ce qui se passe quand on s'approche d'un donjon** (`PortalService`, tout côté serveur) :

| Le portail est… | Clic droit sur la surface | Marcher dedans |
|---|---|---|
| ouvert | téléporte, et sort de toute file | téléporte |
| en préparation (donjon de Luca en cours de pose) | s'inscrit dans sa file ; un deuxième clic en sort | s'inscrit (jamais ne sort, et pas plus d'une fois par 3 s) |
| sans destination (« Bientôt ») | « pas encore ouvert », aucune inscription (une file qui ne s'ouvrirait jamais) | idem |
| ouvert mais sa dimension n'existe pas | message d'erreur, rien ne bouge, pas d'inscription | idem |

La file : ordre d'arrivée, **une file par joueur** (s'inscrire ailleurs le déplace), 64 places par portail, expiration après 30 minutes, vidée à la déconnexion et au redémarrage du serveur. Toutes les secondes, un portail qui vient de recevoir sa destination **envoie dans l'ordre tous ceux qui l'attendent** (message « s'ouvre : tu y es envoyé »).

**Le portier** (`portier_portails`, comportement spécial du vendeur, skin fait par `art/cite-eglise/gen_portier.py`) : un clic droit ouvre sa fenêtre, qui explique le principe et liste les cinq portails (arène : Ouverte · n joueurs / En préparation / Fermée ; donjons : Ouvert / Fermé · n en file / ta place), avec le bouton « Entrer », « S'inscrire » ou « Quitter ». Chaque clic est contrôlé par le serveur : le portier doit être là et à moins de 6 blocs.

### Les textes flottants, et le portail 4 dans un monde existant

`PortailsEnPlace` s'occupe de la salle telle qu'elle est dans le monde, sans génération (la cité est verrouillée). Une fois la salle chargée, il la retrouve par la zone de la cité et le portail de l'arène, puis, toutes les secondes :

- **Portail 4** : si sa travée est encore une niche, il dessine le portail (même dessin que `SalleDesPortails`), sur ces blocs seulement. Une seule fois : dès que le texte du portail existe (`CiteSpawns`, clé `portails/texte-donjon_4`), la travée n'est plus jamais touchée.
- **Un texte par portail** (`text_display`) : le nom de `cite_portails.json`, puis une seconde ligne seulement si elle sert : l'arène ouverte, « Bientôt », « En préparation », « Fermée » ou « Indisponible ». Un donjon ouvert n'a que son nom. Le texte suit l'état du portail et `/reload` ; un texte supprimé revient.
- **Hauteur et taille** (`PortailsEnPlace.place`) : réglées sur captures. Ceux des donjons passent sous les lanternes et assez haut pour que, depuis l'entrée, la perspective les étage au lieu de les superposer. À revérifier en jeu si on y touche.

### Brancher le donjon 4 (quand la PR de Luca arrive)

1. **Le donjon** : l'ajouter à `DONJONS` dans `mod/tools/donjons_datapack.py` (id `donjon_4`, son générateur, ses retouches) et lancer le script ; créer `dimension/donjon_4.json` avec un type de dimension listé dans `sans_perte.json` (sinon on y perd son or et ses sacs en mourant).
2. **L'arrivée** : une ligne `new Instance("donjon_4", …)` dans `DonjonInstances.ALL` (point d'arrivée de Luca, portail de retour derrière).
3. **Le portail** : dans `cite_portails.json`, le vrai nom et la même destination que l'étape 2. Portail, texte, fenêtre du portier et tablette suivent seuls.

La musique est à part : `MusicSource`, `TrackPools`, `MusicSync` et `DonjonMusique` ne connaissent que les donjons 1 à 3 ; sans elle, le donjon 4 s'ouvre quand même.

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

- `./gradlew test --tests "fr.kodistan.interregne.cite.*"` : `EgliseLogicTest` (config, l'arène qui ne garde que son nom, files et `peek`, annonces, expiration, nettoyage des notes), `EgliseBuildTest` (cinq portails aux index 0, 7, 8 et 9 : 42 blocs pour l'arène, 15 pour chaque donjon, un seul portier, quatre cadrans, la hauteur du clocher, les fichiers de chaque bloc), **`EgliseWalkTest`** (un marcheur part de la rue et doit atteindre l'autel, la nef, la tribune, la salle de l'horloge, le beffroi, la plateforme, le portier et le devant des dix travées (quatre portails, six niches) : il a déjà attrapé un orgue qui bouchait un escalier), et les contrôles communs de `CiteStructuresTest` (toits qui montent vers le faîte, rien ne flotte, porte avec une sortie à pied).
- `./gradlew runGameTestServer` : `PortailsEnPlaceTests` (monde existant : portail 4 posé une seule fois, rien d'autre ne bouge dans la salle, un texte par portail, sans doublon, qui suit la config) ; `EgliseTests`, sur un vrai serveur (file qui se vide dans l'ordre à l'ouverture, portail ouvert, dimension absente, portée du portier, tableau) ; `PortalArenaTests`, avec de vrais joueurs dans Les Portes (entrée en marchant, retour devant le portail tourné vers la salle, réserve et retour au même point, pas de ré-entrée pendant 5 s puis ré-entrée, double clic, mur derrière le portail et entrée à reculons, deux joueurs à la fois, bateau, créatif, bouton « Quitter l'arène » grisé après un coup puis actif, déconnexion en partie puis reconnexion devant le portail, fermeture par un intendant en pleine partie, nouvelle pose en pleine partie avec « en préparation » puis réouverture).
- Images : `build/cite-shots/cathedrale/` (`apercu-iso-0…3`, `apercu-sud`, `apercu-dessus`, coupes `coupe-longitudinale`, `coupe-nef`, `coupe-tour`, `crypte-*`).
- UiShot : `screen=portails` (arène ouverte), `portails-preparation`, `portails-fermee`, `screen=tableau` ; menu du guichet avec « Quitter l'arène » : `arene-guichet` (actif), `arene-guichet-pauvre` (grisé après un coup).

## Ce qui n'a pas pu être vérifié sans client

Rien de ce qui suit n'a été vu dans le jeu (aucun client n'a été lancé pour ce chantier) : le **rendu** des blocs custom (portail translucide et animé, vitraux, cadran, panneau), les **deux fenêtres** (la mise en page suit les composants des autres écrans, mais pas de capture UiShot), le **skin** du portier, la lumière des cloches et du clocher la nuit, et les modifications de terrain à Y84 sur le vrai monde. À regarder en premier : `/interregne cite generer tout` sur un monde plat, puis traverser le parvis, descendre à la salle des portails et cliquer sur un portail et sur le portier.

## Changements dans les fichiers partagés

- `plan.json` : l'église passe de Y86 à Y84 avec `"entree": "sud"`, le tableau reçoit `"entree": "sud"` (sans quoi sa façade tournait vers l'ouest). Y86 faisait tomber le parvis de 5 blocs sur 3 rangées de marches ; à Y84 on descend d'un bloc par marche jusqu'à la rue.
- `InterregneMod.java` (deux lignes), `CiteChantiers.java` (une ligne), `UiScenarios.java` (deux lignes), `fr_fr.json` (les noms des blocs).
