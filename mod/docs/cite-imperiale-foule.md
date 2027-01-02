# Cité impériale : la foule hors entités

*Chantier cite-retouches-1 : T11a (logique, données, dialogues) et T11b (rendu côté client, renvoi des zones après une édition de PNJ, mesure avant/après), 2026-12-11. Retouches n° 3 (visite de Duncan du 2026-12-11) : densité ÷ 1,5, adultes et enfants, plus de sauts.*

## En bref

Les passants de la cité ne sont plus des entités Minecraft. Le serveur dessine une fois des **voies** (les chemins que la foule peut prendre) quand la couche « pnj » est générée, les garde avec le monde, et les envoie aux joueurs qui entrent dans la cité. Chaque client fait marcher la foule lui-même, sans entité, sans réseau et sans coût serveur.

Ce qui reste en entités : les marchands (on interagit avec eux), les gardes de rue, les courtisans, le ménestrel, le prêtre, le crieur. Les quatre rôles de marcheurs (`passant`, `passante`, `bourgeois`, `ouvrier`) sont **remplacés** par la foule client, bien plus nombreuse : 1 passant pour 9 blocs de voie, contre 1 marcheur pour 38 blocs de rue avant.

## La foule selon l'heure (2027-01-01)

Demandé par Duncan : moins de monde le jour, presque personne la nuit, de la vie devant la taverne et le casino.

| Moment | Ce qui se passe |
|---|---|
| Jour | 30 % de passants en moins qu'avant (`FACTEUR = 5/3 × 0,7`). |
| Soir (11 500 à 13 200) | Chacun a son heure. Il marche jusqu'à la porte la plus proche, elle s'ouvre, il passe, elle se referme. Les enfants partent les premiers (avant 12 300). |
| Nuit | 15 % de l'effectif du jour : un tiers environ se promène dans toute la ville à toute heure, le reste sort de la taverne et du casino vers 12 400 – 13 800 et s'attarde à moins de 14 blocs de leur façade. Aucun enfant. |
| Aube (23 000 à 900) | Ceux de la nuit rentrent, les autres ressortent un par un, chacun par la porte proche de son quartier. |
| Heure sautée (lit, `/time set`) | Chacun se met en route dans les 30 s, au pas le plus vif. Personne ne surgit ni ne disparaît dans la rue. |

Marchands, gardes et figurants sont de vraies entités : rien ne change pour eux.

- **Qui est dehors à quelle heure** : `FouleHeures`, fonction pure de la graine du passant et de l'heure du monde. Le serveur n'envoie et ne calcule rien de plus. Un joueur qui arrive la nuit reçoit tout de suite la foule de nuit.
- **Les portes** : `FoulePortes` lit `interregne/cite_imperiale/portes-foule.json`, relevé une fois dans les blocs de `Couronne_vacante` par `tools/cite_monde/portes_foule.py` (lecture seule) : 41 vraies portes, avec le chemin à pied depuis la voie et la hauteur exacte à chaque case. Les places de `plan.json` sont périmées, on ne s'en sert pas. Le fichier vaut aussi pour `Cite_test_80` (même cité, posée ailleurs). Les portes dont le chemin passe à moins de 4,5 blocs d'un vendeur sont écartées à l'exécution. **Après avoir déplacé une porte, un seuil ou les voies, relancer l'outil.** Si les voies du monde ne sont pas celles du relevé (cité régénérée, monde de test), il n'y a pas de porte, et la foule de jour reste dehors à toute heure.
- **Le chemin** : `FouleChamp` calcule une fois, pour chaque case de voie, la case suivante vers la porte la plus proche.
- **Porte vue de l'intérieur** : si le joueur est derrière une porte (dans la taverne, à moins de 24 blocs), elle ne sert plus et les passants en prennent une autre : ils ne disparaissent pas sous ses yeux.
- **Cases remises au sol** : le même relevé note les 35 cases de voie enregistrées à un bloc du sol (pavé relevé ou abaissé après leur tracé, surtout devant la taverne) ; `FoulePortes.auSol` les corrige à la réception, sans toucher au monde. Sans cela les passants y marchent enfoncés jusqu'à la poitrine.
- **Ouverture des portes** : `FoulePortesClient` ouvre et ferme la porte dans la copie du monde de ce client seulement. Dès que le serveur parle de cette porte (un joueur s'en sert), elle redevient la sienne (`ClientLevelPortesMixin`).
- **Disparaître sans être vu** : un passant qui rentre va jusqu'à la case derrière la porte, le battant se referme, et il ne disparaît qu'à ce moment (ou quand le suivant, dans l'embrasure, le cache) ; c'est l'inverse pour sortir (`FouleSim.masquee`). Cinq portes du monde sont laissées ouvertes : elles se ferment le temps d'un passage, puis se rouvrent.
- **Attroupement devant la taverne et le casino** : ceux qui veillent s'étalent jusqu'à 2,5 blocs de leur voie, se tournent vers leur voisin à l'arrêt, et ne s'arrêtent jamais contre quelqu'un d'arrêté (sinon ils forment une file).
- **Effectifs mesurés** : 468 dehors à midi (668 avant), 70 à minuit dont 49 devant la taverne et le casino, aucun enfant. 35 portes servent en jeu.
- **Coût mesuré** (`foule_fps.txt`, sans shaders, aucun jeu ouvert, 2 janvier 2027, avant → après, temps processeur par image) : place à midi 2,45 → 1,91 ms, rue à midi 2,10 → 2,06 ms, portes au crépuscule 1,82 → 1,94 ms, place la nuit 2,20 → 1,63 ms, taverne la nuit 1,89 → 1,87 ms. Un seul passage de chaque côté.
- **Preuves** : `FouleHeuresTest`, sur les voies et les portes du vrai monde (`src/test/resources/cite/couronne_vacante_foule.dat`). En jeu : `tools/fpsbanc/foule.txt` (captures du jour, du soir, de la nuit, de l'aube et d'une nuit sautée) , `foule_portes.txt` (portes de près) et `foule_fps.txt` (mesure).

## Les pièces (`cite/foule/`)

| Classe | Rôle |
|---|---|
| `FouleVoies` | `build(plan, terrain, sol)` : graphe **brut**, deux couloirs le long de chaque rue dans l'enceinte (un seul au milieu sous 6 blocs de large) et une boucle dans chaque place. Exclus : éléments `batiment`, `porte`, `pont`, `marche`, `escalier`, `plateforme`, `parcelle`, marches de seuil, eau et bord des canaux. Ce que le plan ignore (lampadaire, banc, charrette) est jugé par un `Sol` qui lit le monde (`FouleSol`) ou la scène des tests. `clip(brut, zones)` coupe le graphe par les zones ; pure. |
| `FouleZones` | Disques interdits de **R = 4** autour de chaque vendeur et de chaque comptoir. Centre = case du marqueur **plus l'écart enregistré par l'éditeur de PNJ** (interface `Ecarts`, branchée par l'éditeur ; aucun écart tant qu'il ne l'est pas). Une case de voie à moins de R + 0,5 est coupée, ce qui garde aussi les pas en diagonale hors de R. |
| `FouleSim` | Fait marcher N passants, de façon déterministe (une graine par passant : rôle, vitesse de 0,035 à 0,06 bloc par tick, arrêts de 2 à 6 s, choix aux carrefours). Deux règles à chaque pas : jamais dans une zone (un pas qui y entrerait est refusé, le passant fait demi-tour, compté dans `refus()`) ; à moins de 0,8 bloc derrière quelqu'un qui va dans le même sens sur la même voie, on ralentit. `step(actif, lointains)` : les passants loin des joueurs avancent par paquets de ticks. |
| `FouleGraphe` | Les voies : cases successives voisines, codées en un octet par case. |
| `CiteFoule` | SavedData du monde : graphe brut en coordonnées du monde, vendeurs et comptoirs (clé, case). Écrit par `CiteGenerator` à la couche « pnj » (`CiteFoule.poser`). Les zones sont calculées **à l'envoi**, avec les écarts du moment, lus dans `PnjPositions.lookup` (les trois sources de l'éditeur fusionnées, comme pour la pose des PNJ). |
| `FoulePayload` | Graphe brut + zones, en morceaux de 256 ko au plus. Zéro morceau = « pas de foule ici ». |
| `FouleEntree` | Abonné propre : toutes les 20 ticks, regarde si le joueur est dans la zone de la cité (`CityZone` de la musique, en lecture seule ; à défaut, les bornes des voies), et envoie la foule à l'entrée ou à la connexion dans la cité. `renvoyer(server)` la renvoie à tous ceux qui sont dedans (après une régénération). Abonné aussi à `PnjPositions.Changed` (éditeur de PNJ : enregistrement, retrait, annulation) : renvoie aux joueurs de la cité les zones du moment (`FouleZonesPayload`). |
| `FouleZonesPayload` | Les zones seules (quelques centaines d'octets) : le client garde ses voies brutes, les recoupe et refait marcher la foule. |
| `FouleReception` | Côté client, sans classe client : recolle les morceaux et passe le résultat à `FouleReception.ecouteur`, et des zones seules à `ecouteurZones` (branchés par `client/cite/foule/FouleClient`). |
| `Dialogues` | Lit `interregne/cite_imperiale/dialogues.json` (des deux côtés). `Figurants` y prend ses répliques. |

## Côté client (`client/cite/foule/`)

| Classe | Rôle |
|---|---|
| `FouleClient` | Reçoit voies et zones, coupe les voies (`FouleVoies.clip`), fait marcher la foule (`FouleSim`, même graine sur tous les clients) : à chaque tick à moins de **128 blocs** du joueur, par paquets de 20 ticks au-delà. Passants côté client : `FouleSim.nombre × FACTEUR`, **`FACTEUR = 5/3 × 0,7`** (2,5 jusqu'à la visite du 2026-12-11, divisé par 1,5, puis 30 % de moins le 2027-01-01 ; `FouleDensiteTest`). Le pas de côté et l'écart devant un joueur sont délégués à `cite/foule/FouleLissage` (logique pure, `FouleSautsTest`), qui garde la place du tick d'avant et du tick courant (le rendu interpole) ; `FouleClient` garde le cap, la foulée, la teinte et la taille (0,95 à 1,05, du modèle adulte ou enfant). Une foule **renvoyée à l'identique** (mêmes octets de voies et de zones, même niveau) n'est pas reconstruite : elle continue de marcher. **Vide tout** à la déconnexion (`ClientPlayerNetworkEvent.LoggingOut`) et dès que le niveau du client change (autre dimension, autre monde) : la foule de la cité ne se montre jamais aux mêmes coordonnées ailleurs. |
| `FouleNiveaux` | Choix du niveau de détail, pur (JUnit `FouleNiveauxTest`) : seuls les passants dans le champ de la caméra sont dessinés ; les plus proches, **160 au plus**, ont le modèle, animé à moins de **24 blocs**, membres figés de 24 à **48 blocs** ; tous les autres vus, jusqu'à 128 blocs (ou la distance de rendu si elle est plus courte), sont des imposteurs, qui ne comptent pas dans le budget. |
| `FouleRenderer` | Étape `AFTER_ENTITIES`, **sans entité ni `EntityRenderDispatcher`**. Les modèles sont groupés par peau (un seul lot par peau et par image) : `PlayerModel` posé à la main, **`model.young = enfant`** avant chaque passant (le champ vaut `true` par défaut dans `EntityModel` : avant la retouche n° 3, tous les passants étaient dessinés en enfants) (bras et jambes au rythme de la foulée, comme un mob qui marche), sans ombre, nom, couche (armure, objet) ni boîte de collision ; au niveau moyen, membres au repos et couche du chapeau omise. Les imposteurs : un quad face à la caméra par passant, tous dans un seul lot, de taille fixe dans le monde (2 × 1 bloc à l'échelle du modèle, sans lien avec la résolution de l'atlas) ; la vignette d'un enfant n'en occupe que les 18/32 du bas, comme le modèle enfant : aucun passant ne change de taille au seuil de 48 blocs. Lumière du bloc et du ciel là où se tient chaque passant, type de rendu des entités (`entityCutoutNoCull`) : même lumière et même brouillard qu'une entité. |
| `FouleSkins` | Une peau par identifiant de `FouleSim.PEAUX_ADULTES` (les 4 marcheurs) et `PEAUX_ENFANTS` (3 enfants), lue dans `textures/entity/foule/<id>.png`, sinon `textures/entity/vendeur/<id>.png` (peaux d'adultes des vendeurs, comme `ShopRenderers`). Une peau introuvable s'écrit **en erreur** dans le journal (la peau Minecraft par défaut la remplace pour que la foule marche quand même ; `FoulePeauxTest` vérifie que chaque fichier existe). Atlas des imposteurs `interregne:foule_imposteurs`, fait une fois au premier usage : pour chaque peau, une case de face et une de dos de 16 × 32 pixels (tête, corps, bras, jambes, couche extérieure par-dessus) ; pour un enfant, la vignette a les proportions du modèle enfant (tête 6 × 6, corps 4 × 6, membres 2 × 6, 18 pixels de haut), posée en bas de sa case. Refait après un rechargement des ressources. |
| `FouleInteraction` | Clic droit sur un passant à moins de **4 blocs** (un bloc ou une vraie entité plus proche sous le viseur garde le clic) : il s'arrête, se tourne vers le joueur 3 secondes et dit une réplique de son rôle (`dialogues.json`, rôle `enfant` pour un enfant), en gris dans le chat de ce joueur seulement, sans réseau. Boîte de clic à la taille dessinée : 1,8 × taille, × 18/32 pour un enfant. |

Ce qui manque à côté d'une entité, et pourquoi c'est voulu : pas d'ombre au sol en vanilla ; sous Solas (Iris), la foule n'est pas dessinée dans la passe d'ombre du shader, elle ne projette donc pas d'ombre non plus. On ne pousse pas un passant et il ne bloque personne. Un passant ne ralentit pas devant un joueur, il s'écarte seulement, d'au plus un demi-bloc (`0,5 × (1 − d)` à une distance d < 1).

## Clés stables des gardes de rue

Les gardes de rue (`decor/Foule`) avaient pour clé `rue<n>`, `n` étant leur rang dans le parcours de toutes les rues : retracer une rue décalait toute la numérotation, et l'éditeur de PNJ range ses écarts par clé. Leur clé est maintenant leur place dans le plan : `rue:<x>:<z>` (`b` en plus pour le second d'une paire, avec l'interrupteur). Chaque rue compte ses propres emplacements et alterne ses propres côtés : une rue redessinée ne change rien aux autres (`FouleVoiesTest`).

## Interrupteur de mesure (dev seulement)

`-Dinterregne.fouleEntites=true` (`FouleMode`) :
- remet les marcheurs en entités dans `decor/Foule` (un emplacement sur neuf reste un garde, les autres retrouvent leurs passants, seuls ou à deux) ;
- rétablit `Vendors.WALKERS` (les marcheurs se promènent à nouveau autour de leur point) ;
- coupe l'envoi de la foule aux clients.

Il sert à reproduire le coût serveur de l'ancienne foule pour la mesure avant/après. Il passe par l'option `--foule-entites` de `tools/cite_test_world.sh` (génération du monde « avant »), qui lance `./gradlew runServer -Pinterregne.fouleEntites=true` ; `build.gradle` recopie la propriété Gradle en propriété système des runs `server` et `client`, **seulement si elle est donnée**. Le run `client` en a besoin aussi : la mesure du monde « avant » se fait sur le serveur intégré du client, qui doit faire se promener les marcheurs comme avant (`Vendors.WALKERS` est lu au démarrage de la JVM). Un monde de joueurs ne le met jamais.

## Preuves

- JUnit `FouleVoiesTest` (plan entier, marqueurs réels) : aucune case de voie dans une zone ni entre deux cases ; aucune case dans un élément exclu ni sans place pour un corps ; 20 000 ticks de `FouleSim` sans entrée en zone et sans pas refusé ; un vendeur décalé de 10 blocs emporte sa zone et libère l'ancienne ; clés des gardes indépendantes de l'ordre des rues ; au moins 4 fois plus de passants que de marcheurs de l'ancienne foule (comptés avec l'interrupteur) ; envoi en morceaux recollé à l'identique ; même graine, même marche ; ralentissement derrière un autre.
- JUnit `DialoguesTest` : chaque astuce nomme un fichier du dépôt qui existe, aucune réplique vide ou en double, au moins 15 astuces, au moins 8 répliques par rôle de passant, aucune astuce sur l'arène.
- JUnit `FouleNiveauxTest` : par distance (modèle animé, figé, imposteur, rien au-delà), rien hors du champ de vue, budget tenu par les plus proches, imposteurs hors budget.
- GameTest `FouleTests.aucunPassantDansLaZoneDUnVendeur` : une rue en L d'une trentaine de blocs, un vendeur posé par `CiteSpawns.apply`, un comptoir, un poteau sur la voie ; voies tirées des blocs du test, 2 400 ticks : aucun passant à moins de R du vendeur (à sa vraie place) ni du comptoir, aucun passant en entité.

## Mesure avant/après (T11b, 2026-12-11, relue au contrôle)

**État : critère de la fiche non prouvé.** La mesure ci-dessous compare des passants *simulés* près de la caméra, pas des passants *dessinés*, et elle n'a pas été faite dans `Cite_test_80`. Elle montre que la foule client ne coûte pas plus cher que l'ancienne pour ce qu'elle dessine ; elle ne montre pas qu'on voit nettement plus de monde.

**Mondes** : deux mondes jetables générés sur le même code par `tools/cite_test_world.sh`, `Cite_perf_avant` (avec `--foule-entites` : ancienne foule en entités, marcheurs qui se promènent) et `Cite_perf_apres` (foule hors entités). **Écart à la fiche**, qui demande la mesure dans `Cite_test_80` : celui-ci a été régénéré et publié après la mesure (T12), sur le code final, avec le même script ; et le monde « avant » ne peut de toute façon pas être `Cite_test_80`, puisqu'il faut le générer avec l'interrupteur. `Cite_perf_avant` a été supprimé ; **`Cite_perf_apres` est encore dans `mod/run/client/saves/`** (le contrôle y a refait la mesure « après »), jamais publié, d'où l'avertissement « non partagé » de `checkEnv`.

**Outil** : `ShaderBench` (`client/dev/ShaderBench.java`), un lancement client par monde (l'interrupteur est lu au démarrage de la JVM : `./gradlew runClient -Pinterregne.fouleEntites=true` pour le monde « avant »), client caché du verrou. Requête : `size=1920x1080`, `distance=12`, `frames=150`, `repeat=3` sur `off.txt` (sans shader), puis `final=solas.txt` (Solas, réglages par défaut) pour les captures. Trois vues à midi : `fontaine` (3000 -23.38 27, vers le nord), `axe_sud` (2999 -30.38 128, vers le nord), `croissant_haut` (3000 -5 55, plongée sur la place du Croissant).

**Pourquoi pas de « FPS »** : le client caché est plafonné à 30 images par seconde ; `ShaderBench` lève le plafond pendant chaque mesure et chronomètre le GPU par requêtes OpenGL, le CPU d'une image de `RenderFrameEvent.Pre` à `Post` (`cpu_ms`), et relève le temps de tick du serveur intégré (`mspt`).

**Ce que comptent les colonnes de `results.csv`** (lu dans `ShaderBench`) :
- `passants_entites` : marcheurs en entités chargés par le client à moins de 128 blocs de la caméra, **dessinés ou non** (derrière la caméra, hors champ ou au-delà de la distance de dessin des entités, environ 64 blocs pour un corps de joueur en vanilla, ils ne sont pas dessinés). Après, ce sont les passants immobiles posés par les structures.
- `passants_foule` : passants de la foule client **simulés** à moins de 128 blocs, dessinés ou non.
- `foule_modele`, `foule_imposteurs` : passants de la foule **réellement dessinés** à la dernière image (dans le champ de la caméra, modèle ou imposteur).
- `foule_pas_max` (retouches n° 3) : plus grand déplacement **en plan** d'un passant à moins de 48 blocs de la caméra en un tick, pendant la mesure, saut non lissé compris (mesuré entre les places dessinées de deux ticks qui se suivent). Attendu : **≤ 0,16** (marche 0,06 + raccord de carrefour 0,03 + pas de côté 0,03 + écart devant le joueur 0,03).
- `foule_sauts` : nombre de pas de plus de **0,25 bloc en 3D** dans le même rayon et le même temps. Attendu : **0** à toutes les poses de rue.

**Simulés ou chargés à moins de 128 blocs** (moyenne des 3 répétitions sans shader) : c'est de là que vient le « ×3,7 » de la première version de cette page, qui n'est **pas** un gain de densité visible.

| Vue | Avant (entités) | Après (entités fixes + foule simulée) | × |
|---|---|---|---|
| fontaine | 63 | 240 (35 + 205) | 3,8 |
| axe_sud | 51 | 188 (26 + 162 à 167) | 3,7 |
| croissant_haut | 67 | 250 (38 + 212) | 3,7 |

**Dessinés** (foule client, après ; mesure T11b, `screenshots/cite-retouches-1-controle/shaderbench-t11b/results.csv`, et contrôle, `…/shaderbench/results.csv`, mêmes chiffres à 4 près) :

| Vue | Foule simulée | Foule dessinée (modèles + imposteurs) | Part dessinée |
|---|---|---|---|
| fontaine | 202 à 206 | 38 à 44 (16 à 23 + 21 à 24) | 1 sur 5 |
| axe_sud | 162 à 167 | 135 à 139 (7 à 11 + 127 à 128) | 4 sur 5 |
| croissant_haut | 212 | 77 à 84 (27 à 31 + 50 à 54) | 2 sur 5 |

Avant, le nombre d'entités **dessinées** n'a pas été relevé : on ne sait donc pas si la foule dessinée après est plus dense que l'ancienne vue de la même place. À la fontaine, les 41 passants dessinés en moyenne, plus au mieux les 35 passants fixes (79 au total sur la répétition 1), sont à comparer à au plus 63 entités avant, sans doute moins une fois retirées celles hors champ : **pas de gain net démontré**, et les captures `solas__fontaine.png` / `off#*__fontaine.png` montrent une place clairsemée. Le seul gain visible probable est sur `axe_sud`, où la rue entière est dans le champ (environ 137 passants dessinés, dont 128 imposteurs).

**Temps mesurés** :

| Vue | cpu_ms avant → après (marge) | GPU ms avant → après (marge) | mspt avant → après (marge) |
|---|---|---|---|
| fontaine | 2,14 → 2,51 (1,21) | 0,89 → 0,73 (0,55) | 8,62 → 7,98 (12,91) |
| axe_sud | 2,11 → 2,24 (0,42) | 0,72 → 0,74 (0,08) | 5,09 → 3,91 (2,23) |
| croissant_haut | 3,96 → 4,13 (0,39) | 1,23 → 1,08 (0,36) | 4,43 → 3,62 (0,96) |

Moyennes des 3 répétitions sans shader. **Marge de bruit** = écart maximal entre les 3 répétitions du monde « avant » à la même vue, comme fixé par la conception. La première répétition de chaque lancement porte le démarrage du monde (mspt de 17 à la fontaine), ce qui élargit la marge ; sans elle (répétitions 2 et 3) : CPU égal à la fontaine (1,74 → 1,75) et sur l'axe (1,98 → 1,98), **+0,12 ms (+3 %) en plongée sur le Croissant** (3,83 → 3,94, marge 0,01), GPU égal ou plus bas partout (0,75 → 0,53, 0,70 → 0,70, 1,28 → 1,02), mspt plus bas partout d'environ 1 ms (4,34 → 3,10, 4,36 → 3,15, 4,12 → 3,17). Le `results.csv` du monde « avant » n'a pas été gardé : ces chiffres « avant » ne se revérifient plus que par une nouvelle mesure.

**Ce qu'on peut en dire** :
- mspt plus bas d'environ 1 ms : vrai et sans ambiguïté, le serveur ne fait plus marcher personne.
- CPU et GPU tenus : vrai **pour ce qui est dessiné**, c'est-à-dire 40 à 140 passants de la foule selon la vue. Comme le nombre dessiné avant est inconnu, la parité peut venir en partie de ce que la foule ne dessine pas (passants hors champ). Le cas le plus parlant est `axe_sud` : environ 137 passants dessinés pour un GPU égal (0,72 → 0,74), parce que 128 d'entre eux sont des imposteurs.
- Densité « nettement supérieure » : **non démontrée** sur ce qui se voit, et non mesurée dans `Cite_test_80`.

Pour prouver le critère, il faudrait : relever le nombre d'entités marcheuses **dessinées** avant (même règle de champ que la foule), mesurer dans un monde « avant » et dans `Cite_test_80` aux mêmes vues, et juger la densité visible sur capture ; puis, si la fontaine reste clairsemée, régler la densité ou la place des voies (hors de cette page).

**Sous Solas** (une pose par vue, captures `solas__<vue>.png`) : la foule est dessinée, éclairée comme les marchands voisins, sans artefact ; mêmes temps GPU qu'avant (4,28 → 4,44 à la fontaine, 4,62 → 4,36 sur l'axe, 5,13 → 5,19 en plongée, une seule mesure chacun). Elle ne projette pas d'ombre (pas dessinée dans la passe d'ombre d'Iris) : le repli par mixin n'a pas été fait, la capture ne le demandait pas.

**Limites** : une seule machine, client caché, mesures courtes (150 images) ; chiffres sans shader, Solas jugé sur capture et une mesure par vue. Le ressenti en jeu (mouvement, densité) reste à juger par un humain.

## Dialogues et astuces

Fichier `mod/src/main/resources/interregne/cite_imperiale/dialogues.json`. Une astuce porte `"astuce": true` et `"feature"`, le fichier qui fait ce qu'elle dit. Chacune a été vérifiée dans ce fichier ; aucune ne parle de l'arène, aucune n'invente un lieu ou une mécanique, aucune ne cite le prix d'une partie de tir ni la récompense d'un record (décisions réservées à Duncan).

Les répliques déjà présentes (gardes, passants, courtisans, ménestrel, prêtre) sont reprises telles quelles. Chaque rôle de passant a maintenant 8 ou 9 répliques ; 20 astuces en tout.

| Rôle | Astuce | Feature | Ce que le code fait |
|---|---|---|---|
| passant | Déposer ses Couronnes à la Banque impériale ne coûte rien. C'est le retrait qui se paie. | `mod/src/main/java/fr/kodistan/interregne/economy/ImperialBank.java` | « Deposits are free, withdrawals cost a fee » (`feeFor`). |
| passant | Mon compte à la Banque, je n'y touche qu'à ses guichets, ici, dans la cité. | `mod/src/main/java/fr/kodistan/interregne/economy/ImperialBank.java` | Compte personnel « reached only at its counters in the citadel ». |
| passant | Les tables du casino ne prennent que des jetons. Le changeur vous les vend une Couronne pièce, et vous les rachète au même prix. | `mod/src/main/java/fr/kodistan/interregne/cite/jeux/ChangeurBehaviour.java` | Le croupier vend et rachète les jetons au pair ; les tables ne prennent que des jetons. |
| passant | Un portail qui ne mène encore nulle part vous inscrit dans sa file. On part dans l'ordre, dès qu'il s'ouvre. | `mod/src/main/java/fr/kodistan/interregne/cite/eglise/PortalService.java` | Portail sans destination : file d'attente, vidée dans l'ordre quand la destination existe. |
| passant | Le maître du tir tient le tableau des dix meilleurs tireurs. Un jour, mon nom y sera. | `mod/src/main/java/fr/kodistan/interregne/cite/jeux/ArcheryScores.java` | Tableau des meilleurs scores gardé avec le monde, `BOARD = 10`. |
| passante | Payez sans compter vos pièces : la monnaie vous revient d'elle-même, dans le moins de pièces possible. | `mod/src/main/java/fr/kodistan/interregne/economy/Wallet.java` | Le paiement prend les pièces et rend la monnaie « in the fewest pieces ». |
| passante | Dix Couronnes font une bourse, et chaque pièce en vaut dix de la précédente, jusqu'au Trésor du dragon. | `mod/src/main/java/fr/kodistan/interregne/economy/Couronnes.java` | Six paliers ×10 : couronne 1, bourse 10 … trésor du dragon 100 000. |
| passante | Les jetons du casino ne comptent pas dans la bourse : n'espérez pas payer le boulanger avec. | `mod/src/main/java/fr/kodistan/interregne/cite/jeux/Jetons.java` | « the Wallet never counts it » ; le rachat de l'Empire le refuse. |
| passante | Regardez le cadre des objets : vert, c'est peu commun, bleu rare, violet épique, et l'or, légendaire. | `mod/src/main/java/fr/kodistan/interregne/rarete/Rarete.java` | Couleurs des raretés (vert, bleu, violet, or) ; infobulle, cadre des cases et boutiques via `Raretes.of`. |
| passante | Au tableau des groupes, c'est une annonce par tête, et elle s'efface au bout de vingt minutes. | `mod/src/main/java/fr/kodistan/interregne/cite/eglise/GroupBoardService.java` | « one announcement per player, twenty minutes each ». |
| bourgeois | À l'Hôtel des Ventes, c'est l'Empire qui fixe le prix. Il rachète tout ce qui a de la valeur et le revend plus cher. | `mod/src/main/java/fr/kodistan/interregne/cite/services/AuctionHouse.java` | Rachat à prix fixe, revente plus chère, jamais d'ordre entre joueurs. |
| bourgeois | « Tout vendre » ne prend que le sac, jamais ce que vous gardez sous la main dans la barre. | `mod/src/main/java/fr/kodistan/interregne/cite/services/AuctionHouse.java` | « Tout vendre only sells the bag (never the hotbar) ». |
| bourgeois | Vendu trop vite ? Le marchand vous la rend au prix qu'il vous a payé, si vous revenez dans les dix minutes. | `mod/src/main/java/fr/kodistan/interregne/cite/shop/RecentSales.java` | Ventes récentes rachetables au prix reçu, `TTL_TICKS` = 10 min. |
| bourgeois | Aux Entrepôts de la Couronne, plus on achète de caisses, plus elles coûtent ; plus on en vend, moins on en tire. | `mod/src/main/java/fr/kodistan/interregne/region/ImperialMarket.java` | Acheter vide le stock et monte le prix, vendre le remplit et le baisse. |
| bourgeois | Laissés tranquilles, les stocks des Entrepôts reviennent peu à peu à leur niveau. Il suffit d'attendre son heure. | `mod/src/main/java/fr/kodistan/interregne/region/ImperialMarket.java` | « Left alone, each stock drifts back to its base » (une caisse par période). |
| ouvrier | Une colonie ouvre sa route vers l'Empire depuis son Relais commercial, sur son trésor. Une fois bâtie, la route reste. | `mod/src/main/java/fr/kodistan/interregne/commerce/ImperialRoutes.java` | Ouverte depuis le Relais commercial, payée par le trésor, « it stays for good ». |
| ouvrier | Les caravanes qui montent vers l'Empire prennent la route impériale de leur colonie. | `mod/src/main/java/fr/kodistan/interregne/commerce/ImperialRoutes.java` | « Caravans to the Empire (Contracts#sellImperial) walk it ». |
| ouvrier | Pour commercer avec une colonie, il faut une alliance, et une route entre les deux. | `mod/docs/boucle-de-jeu-colonies.md` | Tableau « Commerce (contrats, caravanes) : exige une alliance et une route ». |
| ouvrier | Une alliance signée trace d'elle-même la route entre les deux colonies. | `mod/docs/boucle-de-jeu-colonies.md` | « La signature trace cette route toute seule, gratuitement (AllianceRoad) ». |
| ouvrier | Le banquier n'ouvre votre compte que s'il a un guichet à côté de lui. | `mod/src/main/java/fr/kodistan/interregne/cite/centre/Banquier.java` | Ouvre le compte depuis le guichet le plus proche ; sans guichet, simple PNJ. |

## Limites connues

- La couche « pnj » seule (sans « tout ») ne reconstruit pas les remparts en mémoire : un vendeur posé par les remparts n'aurait pas de zone après un `generer pnj`. Aucun vendeur n'y est posé aujourd'hui.
- Les sauts relevés à la visite du 2026-12-11 sont corrigés (retouches n° 3) : passage d'une voie à l'autre à un carrefour résorbé par un raccord de 0,03 bloc par tick (`FouleSim`), pas de côté et écart devant le joueur bornés à 0,03 bloc par tick (`FouleLissage`), pas de côté gardé quand un passant saute, foule renvoyée à l'identique non reconstruite. Seuls sautent encore les passants à plus de 128 blocs du joueur (marchés par paquets de 20 ticks, hors de vue) et la foule entière à une vraie reconstruction (voies ou zones changées, édition de PNJ).
- Une édition de PNJ refait la marche de toute la foule sur les voies recoupées : les passants repartent d'autres places, une fois, chez les joueurs présents.
