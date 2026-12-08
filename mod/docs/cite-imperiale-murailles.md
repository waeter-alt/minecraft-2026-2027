# Cité impériale : murailles, tours, porte sud, pont et péages (n° 3, 31, 32, 33)

Chantier « murailles » : l'enceinte n'est plus un mur crénelé colonne par colonne, c'est un vrai ouvrage dessiné bloc par bloc. Code dans `cite/murailles/`, couche `remparts` du registre, tests dans `src/test/.../cite/murailles/`.

![La cité vue de dessus, remparts et porte sud](img/murailles-ville.png)

## Inspiration (recherche du 2026-12-02)

Lecture de glossaires d'architecture militaire ([glossaire illustré des châteaux](https://www.worldhistory.org/article/1233/an-illustrated-glossary-of-castle-architecture), [mâchicoulis](https://en.wikipedia.org/wiki/Machicolation), [anatomie d'un château](https://great-castles.com/anatomy.html)) et de guides de construction Minecraft ([guide de château, Planet Minecraft](https://www.planetminecraft.com/blog/a-guide-to-castle-building-part-1/)), plus ce qu'on sait des enceintes de Carcassonne (double enceinte, hourds de bois, tours à toit conique), Ávila (tours rondes très rapprochées, chemin de ronde continu), Rothenburg (chemin de ronde abrité, portes à tour), Dubrovnik (tours épaisses et courtines hautes sur le front de mer) et Conwy (tours rondes régulières, porte à deux tours). Rien n'est copié d'un lieu : on garde des principes.

Retenu, et où le voir :

| Principe | Ce que ça donne chez nous |
|---|---|
| **Fruit / talus** : le pied du mur s'évase, il est plus dur à saper et il ancre visuellement l'ouvrage | deux marches de pierre au pied côté campagne, une seule côté ville |
| **Contreforts** | piliers de 3 blocs de large tous les 22 blocs, coiffés d'un escalier qui les relie au mur |
| **Chemin de ronde et parapet** | chemin de 4 blocs, parapet haut côté campagne, muret et lanternes côté ville |
| **Créneaux et merlons à meurtrières** | un merlon sur deux est le bloc `merlon_cite` du kit, meurtrière tournée vers l'extérieur |
| **Mâchicoulis** | sur des tronçons : consoles de marches renversées, plancher en saillie, trappes au sol de trois en trois |
| **Hourds de bois** | sur les murs bien droits seulement (est et ouest) : galerie en saillie, toit en tuiles brunes, parapet de pierre doublé de bois derrière |
| **Échauguettes** | petite tour ronde en encorbellement entre deux tours, toit conique, girouette |
| **Tours rondes régulières** | une tour de flanc environ tous les 50 blocs, moitié dans le mur moitié dehors, ouverte sur le chemin de ronde |
| **Tours d'angle massives** | tambour de rayon 22, pilastres, anneau de consoles, terrasse en jardin et tourelle centrale à toit d'ardoise |
| **Châtelet et barbacane** | porte sud : deux tours, herse relevée, voûte, mâchicoulis et blason ; puis avant-porte sur le fleuve |
| **Mur intérieur plus léger** | mêmes épaisseur et parapets, mais 13 de haut au lieu de 18, sans mâchicoulis ni hourds |
| **Matériaux en patchs** | mousse en bas et à l'humidité, quelques pierres fissurées, une réparation d'andésite : par plaques de 3 à 6 blocs, jamais bloc par bloc ; soubassement et cordons d'andésite polie qui marquent les étages |

Ce qui donne de la vie sans fonction : vignes qui pendent par plaques, bandes de fleurs et de haies au pied des deux côtés, jardinières, lanternes sur muret, bannières impériales sous le chemin de ronde, jardins et bancs sur les terrasses des tours d'angle, braseros sur les tours de guet, tonneaux et foin sur le chemin de ronde, bancs et bacs fleuris sur l'avenue de la barbacane, poules et chat au péage.

## Ce qui est construit

| | |
|---|---|
| ![Tour d'angle](img/murailles-tour-angle.png) | ![Châtelet de la porte sud](img/murailles-chatelet.png) |
| ![Barbacane](img/murailles-barbacane.png) | ![Courtine à hourd, vignes, passage et herse](img/murailles-courtine-hourd.png) |
| ![Péage](img/murailles-peage.png) | |

(Vues de blocs en couleurs approchées, produites par `MurailleVueTest` : pas le rendu du jeu.)

- **Courtines** (`courtine_0` à `courtine_9`) : 6 pans de l'enceinte (6 de large, 18 au-dessus du sol le plus haut alentour, sommet ajusté d'au plus un bloc d'une case à l'autre, avec une marche dans le chemin de ronde quand il monte) et 4 murs intérieurs (V et mur du palais, 6 de large, 13 de haut).
- **Passages** : aux endroits calculés depuis les routes du plan (inchangés). Voûte, jambages en pierre taillée, herse relevée (barreaux sous la clef), lanternes suspendues, pilastres à bannière de chaque côté. Le linteau reste toujours sous le chemin de ronde : on peut le traverser par-dessus.
- **Escaliers** : dans l'épaisseur du mur (un escalier à vis serait un luxe, un escalier extérieur ne tient pas dans les quartiers). Une porte côté ville ouvre sur un petit vestibule, puis l'escalier monte le long du mur, éclairé, et sort sur le chemin de ronde. Deux à trois par pan, en alternant le sens de montée. Voir `Escaliers`.
- **Tours** (`tours`) : 4 tours d'angle (rayon 22), le bastion du nord (rayon 14), les jonctions des murs intérieurs (rayon 8) et les tours de flanc (rayon 6). Chacune a une salle à hauteur du chemin de ronde, une échelle jusqu'à la terrasse ou au grenier, des meurtrières. Les petites finissent par un toit conique (tuiles rouges en majorité, brunes ou d'ardoise en variante) ou par un belvédère à brasero.
- **Porte principale** (`porte_sud`, élément 31) : châtelet à deux tours rondes sur le sommet sud de l'hexagone (le sol de son chemin de ronde est à 19 blocs au-dessus de la route), voûte de 11 de large, deux herses relevées, trous-meurtriers, mâchicoulis sur la façade, blason de l'Empire (écu rouge, bord et couronne d'or) au-dessus de l'arc. La barbacane avance de là sur le fleuve : avenue de 17 de large entre deux murs crénelés flanqués de tourelles, qui passe sur deux arches de pierre au-dessus de l'eau et finit par l'avant-porte (arche, herse, deux tourelles).
- **Pont-levis** (`pont_levis`, élément « pont de la porte ») : le tablier de bois est baissé et descend de l'avant-porte (Y70) jusqu'au pont (Y66) sur deux chaînes ; le pont est en pierre, sur piles et arches basses, avec garde-corps, lanternes, pots de fleurs et bannières, et remonte doucement vers la rive sud.
- **Péages** (`peage`, SO et SE) : guérite à colombages avec guichet, barrière à bras rouge et blanc de chaque côté de la voie, caisses et tonneaux à taxer, banc, haie fleurie, deux poules et un chat (marqueurs de la couche `pnj`).

## Le code

| Fichier | Rôle |
|---|---|
| `Murailles` | `register(r)` : les structures et leur lien au plan. Une ligne dans `CiteChantiers`. |
| `Rempart` | La géométrie, sans dessiner : chaque pan (`Cote`) avec son repère (s le long, d en travers, positif vers la campagne), son sommet lissé, les tours rondes (`Round`) et leur sol. |
| `Courtines` | Dessine un pan à partir de (s, d) : même détail sur un mur droit ou en diagonale. |
| `Escaliers` | Les escaliers dans le mur. |
| `Tour` | Une tour ronde, de la petite tour de flanc au tambour d'angle. |
| `Pierre` | La maçonnerie par patchs et les blocs du kit (merlon, bannière, girouette). |
| `PorteSud`, `PontLevis`, `Peage` | Les trois ouvrages à part. |

Choix à connaître :
- **Une couche `remparts`** (`CiteRegistry.REMPARTS`), construite avant `rues` pour que le pavage passe dans les passages. `/interregne cite generer remparts …` la fait seule ; `pnj` seul ne la reconstruit pas (elle n'a pas de marqueurs). L'ancien dessin colonne par colonne du générateur est supprimé, `CiteWalls` ne garde que le modèle (tracé, passages, sommets) que `Rempart` lit.
- **Les structures de passe** (`courtine_N`, `tours`) travaillent dans le repère du plan. `porte_sud` et `pont_levis`, posés sur leur élément, dessinent aussi dans le repère du plan (le tracé de la porte ne dépend pas de la rue) ; `peage` suit le cadre normal d'un bâtiment et tourne vers sa route.
- **Le sol vient de `CiteTerrain`**, pas de `site.ground` : sur un élément tourné, `site.ground` prend des coordonnées locales.
- **Murs intérieurs à 6 de large** (4 avant) : un escalier dans le mur laisse un chemin de 2 de large. Sur une diagonale, une bande de 1 n'est pas praticable (deux cases qui se touchent par un coin ne laissent pas passer).
- **Hourds seulement sur les murs droits** : sur une diagonale les marches de toit ne tomberaient pas contre le mur.
- **`ShapeFix` sait maintenant relier les murets** (`WallBlock`) : jusque-là, un muret posé sans mise à jour des voisins restait un poteau isolé.
- Pour les autres chantiers : ne rien poser sur les remparts. `new CiteWalls(plan, sol).near(x, z)` dit si une colonne est à moins d'une épaisseur d'un mur ; la boîte du châtelet est `Rempart.GATE`.

## Tests

`./gradlew test --tests "fr.kodistan.interregne.cite.*"` (environ 1 min). En plus de ceux de `CiteStructuresTest` (rien ne flotte, toits qui montent vers le faîte, rien hors parcelle), `MurailleTest` marche vraiment dans les ouvrages, comme le test de porte d'un bâtiment :
- chaque passage voûté se traverse à pied ;
- chaque chemin de ronde s'atteint depuis la ville par ses escaliers (au moins 90 % des cases, tours comprises) ;
- la porte sud se traverse de la ville à l'avant-porte, avec au moins 6 blocs de haut sous la voûte, et le pont se traverse de bout en bout ;
- les marches des hourds ont un bloc plein devant elles ;
- les tours ne se chevauchent pas, le sol des deux tours de la porte est le même ;
- deux constructions donnent les mêmes blocs ; la taille totale reste raisonnable (le générateur copie environ 40 000 blocs par tick).

`MurailleVueTest` dessine, dans `build/cite-shots/murailles/`, des vues en perspective en vraies couleurs (`*-r0.png`, `*-r1.png`, `*-r3.png`) et des coupes (`coupe-*.png`) de chaque ouvrage : à regarder avant de dire qu'une modification est finie. `SondeTest` est un bac à sable qui écrit `build/cite-shots/sonde.txt`.

## Reste à faire

- **Voir en jeu** : générer `remparts` puis `batiments` sur le monde `Cite_test` (`/interregne cite generer remparts 3000 -42 0 sync`), faire le tour à pied. Les images sont des vues de blocs, pas du rendu : ni les modèles du kit (merlon, bannière, girouette), ni la lumière, ni les chaînes du tablier n'ont été vus dans le moteur.
- **Les jambes de la porte sur le terrain réel** : le châtelet repose sur le sol du plan (Y70) ; si le terrain est retouché, relancer la couche.
- **Bannières** : ce sont celles du kit, sans texte ni motif au sol ; le blason de la porte est fait de blocs de couleur (terre cuite rouge, or, améthyste).
- **Fleuve** : les piles du pont et de la barbacane descendent jusqu'au lit ; aucun éclairage sous les arches.
- **Vie** : seuls les péages portent des marqueurs d'animaux ; des gardes ne sont pas posés (la liste des vendeurs est figée et les gardes ne sont pas des citoyens MineColonies).

## Relief et matières (passe de détail)

- Matières de `Pierre` : socle en briques d'ardoise sombre au pied, cordons crème (grès lisse) qui découpent le mur en niveaux, reprises de grès taillé et de briques de tuf en plaques dans la pierre grise.
- Courtines : alcôves aveugles tous les 16 blocs avec bannière et lanternes, fanions sur mât au-dessus d'un merlon, braises de veille, râteliers de lances, chats endormis (marqueurs animaux `mur_chat_*`), lierre plus fréquent et plus long, hourds plus nombreux (jamais contre une tour).
- Tours : socle sombre, cordons crème tous les 8 blocs, meurtrières à l'étage, fenêtres, étage supérieur à colombages crème sur les tours à toit conique, pilastres sur toutes les tours, lierre en plaques, chat sur chaque terrasse.

## B2a : remparts refaits (chantier `cite-b2a`, 2026-12-08)

Retours 1 à 4 de Duncan du 2026-12-08. La conception, avec ses 5 références de vrais remparts (porte Narbonnaise de Carcassonne, remparts de Rothenburg, guides et portes de Planet Minecraft et GrabCraft), est `docs/oneshot/cite-b2a-conception.md` §1 à §4. **Rien n'a été vu en jeu par un humain** : les preuves sont les tests et les captures RouteShot de `mod/docs/img/cite-b2a/`.

- **Tours, du pied au deck, au double de leur hauteur** (une tour de flanc passe d'environ 20 à 40 blocs, une tour d'angle d'environ 23 à 46). Tout passe par une seule constante, `Tour.ECHELLE_HAUTEUR = 2.0`, et une seule méthode, `Tour.deck`. Si Duncan pensait plutôt à « doubler ce qui dépasse de la courtine », c'est cette méthode qu'on change. Étages tous les 7 à 8 blocs, avec cordon, meurtrières, fenêtres et un peu de mobilier ; corbeaux et mâchicoulis sous le deck ; talus au pied, côté campagne seulement (C11 inchangé) ; cône plus raide (pente 2) au-delà d'un deck de 30 blocs ; bannières au tiers haut.
- **Montée** : l'échelle jusqu'au premier plancher, puis un escalier à vis autour d'un noyau dans les grandes tours (coin, bastion, porte, jonction), ou des échelles à paliers décalés (8 barreaux au plus d'un seul tenant) dans les tours de flanc. Rien n'entre dans la voie du chemin de ronde, qui traverse la salle de la tour (`MurailleTest`).
- **Courtines** : merlons hauts à meurtrière tous les 3, appuis de créneaux, cordon en saillie, mâchicoulis continus sur 8 blocs de part et d'autre de chaque tour et de chaque porte, contreforts à ressauts, arcades aveugles, et chemin de ronde couvert d'un appentis de tuiles brunes sur un tronçon sur trois des murs latéraux. Le tracé, l'épaisseur, la hauteur et les percements ne changent pas.
- **Sortie sud** (`PorteSud`, `PontLevis`) : deux tours **à bec** (la proue vers la campagne, pointe en z 159, dans la boîte du châtelet `Rempart.GATE` inchangée) passent devant ; le corps central recule en 3 plans (socle taluté, arche brisée à claveaux avec herse relevée, bretèche sur trois consoles), puis la salle de garde, posée au-dessus du chemin de ronde, jamais à son niveau, avec le blason sur sa façade. Côté ville, un revers : arche, deux escaliers à palier vers le chemin de ronde, lanternes et bannières. Abords pavés (chaussée et caniveaux, bornes, bancs), créneaux de la barbacane comme sur les courtines, plus de marche pleine entre le pont-levis et le pont. `PorteSudTest` : passage de 11 × 6, aucun pas de plus d'un demi-bloc de la ville à l'autre rive, proue dans la boîte.
- **Portes de ville sur les murs intérieurs** (`PortesDeVille`, nouveau) : à chaque percement d'un mur intérieur (les deux passages de la Rue du Croissant dans le V), une tour-porte carrée à cheval sur le mur, arc à claveaux, herse relevée, salle traversée par le chemin de ronde, toit en bâtière de tuiles rouges. `Rempart.cityGates()` donne leur boîte aux autres passes, et C11 connaît leur saillie. **Sur un mur en diagonale (le V), le toit n'a pas d'avant-toit** et chaque marche est remplie jusqu'à sa voisine du dessous : les rangs d'un toit tramé en biais ne se touchent que par les coins, et 122 blocs « flottaient » dans `CiteStructuresTest` (corrigé à l'intégration, commit `ec518514`). L'avant-toit d'un mur droit est gardé.
- **Seuils** (`Rues.level`, `Seuils`, nouveau) : la grande marche de terre du percement (capture 09) devient un escalier large, 1 bloc de montée pour 2 de longueur, calculé dans `Rues.level` (on relève, on ne creuse jamais) ; `Seuils` habille les contremarches de marches de pierre, et pose de part et d'autre des talus (1 bloc par bloc sur 3 blocs) ou un mur de soutènement à couronnement. Depuis l'intégration, `Seuils` pose aussi son propre remblai sous chaque marche, la même pierre que celui de `Rues` (38 marches « flottaient » dans `CiteStructuresTest`). `SeuilsTest` vérifie la pente sur la longueur, percement par percement.

**À regarder en premier** (doutes pour Duncan) : le ressenti des tours doublées et de la sortie sud, la vue de dos de la porte sud (`porte_sud_dos` : le revers reste un grand pan, avec ses deux escaliers en diagonale), et le seuil du V vu depuis la place (`porte_ville_ouest_place`) : l'escalier tramé en biais sur un mur oblique donne un amas de marches irrégulier. La porte de ville carrée (modèle Rothenburg) est un choix de conception, à confirmer.

**Images** : `mod/docs/img/cite-b2a/Cite_b2a/` (jour et `_nuit`), poses dans `mod/docs/oneshot/cite-b2a-poses.txt` ; vues et coupes hors jeu de `MurailleVueTest` dans `mod/docs/img/cite-b2a/murailles/`.
