# Le Roc des Souffles, boss final de la Tour — dossier de conception (5/12/2026)

Gros chantier : une nouvelle créature dans le mod `donjon`, son modèle Blockbench et la fin de la Couronne. Dossier à valider par Luca
avant tout code. Les choix marqués *(choix de Claude)* n'ont pas été demandés par Luca : il peut les corriger en lisant.

## Pourquoi

La Couronne, au sommet de la Tour, est vide depuis que le Séraphin est descendu dans l'Aire (4/12) : on y arrive, le Grand Saut est déjà
ouvert, il n'y a pas de fin. Le dossier de la Tour veut que le grappin, la Cape lestée et la paravoile servent tous contre le dernier
boss. Le Roc donne aussi un sens à ce qu'on a traversé : le Nid est le sien, et les trois pennes (azur, cuivre, orage) sont ses plumes.

## Ce que Luca a décidé (5/12)

- **Le boss : le Roc des Souffles**, maître du Nid, parmi trois idées.
- **Son allure : A « trois pennes »** (maquette `souffles_roc_maquettes.png`, à côté de ce fichier) :
  - ardoise bleutée, ventre plus clair ;
  - bord d'attaque des ailes blanc ;
  - grandes plumes du bout des ailes aux couleurs des pennes, deux de chaque par aile, d'avant en arrière : azur `#5ab4ea`, cuivre `#d9813e`, orage `#8f5bc9` ;
  - crête de trois longues plumes (cuivre, azur, orage) ;
  - bec et serres dorés `#e8b93a` ;
  - yeux cyan lumineux `#7ff3ff`.
- **Sa taille : 18 blocs d'envergure, 10 de long** (proposée sur la maquette, acceptée avec le déroulé).
- **Le déroulé du combat** (« Oui, ça me va ») : la phase 1 (la chasse) et la phase 2 (la tempête) décrites plus bas.

Ses règles de boss, tirées de ses retours sur le Séraphin (4–5/12), valent ici aussi :

- il attaque souvent ;
- aucune fenêtre gratuite : quand on peut le frapper, c'est qu'on l'a mérité ;
- **jamais de soin** ni de remise à neuf pendant le combat, même si tout le monde part ou meurt ;
- **tout ce qui fait des dégâts le blesse** : épée, arc, feu, magie à venir ;
- il ne doit pas passer son temps hors de portée de l'épée (« trop dans les airs, il s'éloigne quand on se rapproche »).

## Objectifs

1. Un vrai boss final, plus long et plus riche que le Séraphin. *(Choix de Claude : environ **5 minutes** pour un joueur seul en
   netherite, épée Tranchant V ; réglable.)*
2. Les trois outils de la Tour sont nécessaires :
   - le grappin, pour monter le frapper sur les mâts et pour se rattraper ;
   - la Cape lestée, pour descendre au fond du bassin pendant la tempête ;
   - la paravoile, pour piquer sur son dos.
3. Le combat se lit sans texte qui donne la solution, comme le reste de la Tour : des signes (ombre, vent, roues, courant), un objectif
   en barre d'action, pas de mode d'emploi dans le chat.
4. Jouable depuis la vraie entrée de la Tour, pas sur un banc d'essai.

## Ce qu'on ne fait pas

- On ne touche pas au Séraphin : ni son code, ni ses réglages, ni l'Aire. Son combat est validé. Le Roc a ses propres classes, y
  compris sa plume (`donjon:plume_roc`) : celle du Séraphin porte ses dégâts et son type de dégâts. Appeler les fonctions pures de
  `SeraphinLogique` sans les changer est permis.
- Pas de nouveau mod tiers (pas de GeckoLib), pas de MCreator.
- Pas de contenu des coffres : ils restent vides, Luca les remplira plus tard.
- Pas de troisième phase, pas de sbires.

## Anti-objectifs (raté même si ça marche)

- Un Roc qui vole presque tout le temps hors de portée de l'épée.
- Un Roc perché qui ne fait rien pendant qu'on le frappe.
- Un Roc qui se soigne, ou qui repart à neuf quand les joueurs meurent ou s'en vont.
- Une source de dégâts qui ne lui fait rien.
- Un second Séraphin : cercle rouge, plongeon esquivé, écrasé au sol, on tape.
- Un joueur coincé ou tué pour de bon par un enlèvement raté (vide, camera bloquée, joueur éjecté du serveur pour vol).

## Approches envisagées

1. **Retenue — une nouvelle créature du mod `donjon`, en plusieurs pièces.**
   - Elle est bâtie comme le Golem et le Léviathan : une entité principale et des `PartEntity` pour les boîtes de coups, avec une boîte
     de dessin élargie.
   - Son modèle est fait dans Blockbench et exporté en modèle d'entité Java vanilla (`EntityModel` + `LayerDefinition`), comme
     `SeraphinModele`.
   - Les attaques et les déplacements sont en Java.
   - L'état de la Couronne est dans le datapack de la Tour : combat, phases, victoire, coffres, Grand Saut, roues, courants.
   - **Pourquoi :** c'est ce que le mod sait déjà faire, et chaque pièce a un modèle à copier dans le dépôt.
2. **Écartée — habiller le Séraphin en Roc.**
   - Son combat est validé : on n'y touche pas.
   - Ses attaques (rayon, œil) n'ont rien d'un oiseau qui chasse.
3. **Écartée — GeckoLib pour les animations.**
   - C'est un mod de plus à déclarer dans le pack, sur une NeoForge figée.
   - Le mod n'en utilise nulle part.
4. **Écartée — un boss en datapack seul** (entités d'affichage) : pas de vraies boîtes de coups, pas de vol piloté.

## Le Roc

### Modèle et apparence

- **Source.** Modèle fait dans Blockbench (format « Modded Entity », export Java), source `.bbmodel` dans `atelier/modeles/roc/`, texture
  dans `assets/donjon/textures/entity/roc.png`.
- **Os :**
  - corps, cou, tête (bec, trois plumes de crête) ;
  - deux ailes en trois segments (bras, avant-bras, main), avec six grandes plumes au bout de chaque main ;
  - une queue en éventail de sept plumes ;
  - deux pattes avec leurs serres.
- **Poses animées dans `setupAnim`** (pas de bibliothèque) :
  - vol battu ;
  - vol plané ;
  - piqué, ailes rabattues en arrière ;
  - coup d'ailes : ailes levées, puis rabattues ;
  - perché, ailes repliées, serres sur la tête du mât ;
  - emport, serres en avant ;
  - sonné sur l'eau, ailes étalées.
- **Densité :** 8 pixels de texture par bloc, modèle dessiné à demi-taille et rendu × 2, texture de 256 × 256 *(choix de Claude)*.
- **Barre de boss** « Le Roc des Souffles » : bleu ciel en phase 1, violette en phase 2 *(choix de Claude)*.
- **Sons :** vanilla, tirés plus grave (cri de fantôme, de perroquet, battements d'ailes). Le constructeur choisit.

### Boîtes de coups

- **L'entité principale = le corps**, environ 4 × 3 blocs.
- **Pièces** (`RocPiece`, sur le modèle de `LeviathanPiece`) :
  - la tête ;
  - deux pièces par aile (intérieure, extérieure) ;
  - la queue.
- **Chaque pièce transmet ses dégâts au Roc sans réduction**, comme le veut la règle « tout le blesse ».
- **Boîte de dessin :** élargie (`getBoundingBoxForCulling().inflate(…)`, comme le Léviathan), sinon les ailes disparaissent quand le
  corps sort de l'écran.

### Données et règles communes

- **Type de dégâts à lui : `donjon:roc`.** L'armure compte et le Paisible ne l'annule pas, comme `donjon:seraphin`.
- **Il ne disparaît jamais** (persistant). **Sans gravité dès le constructeur**, et relu au chargement : piège déjà vu, un `/summon`
  sans `NoGravity` faisait tomber le Séraphin.
- **Reçu à l'invocation :**
  - `Arene:[cx, cz, rayon, plafond]`, sa laisse : le centre de la Couronne, un rayon de 22,4 + 12 pour l'enlèvement, un plafond au sol
    + 34 pour l'œil de la tempête ;
  - les quatre mâts : la position des ancrages ;
  - le bassin : son centre et la hauteur de l'eau.
- **Ses PV sont écrits dans l'invocation** (comme `VIE` pour le Séraphin), pas dans la config. *Choix de Claude : **400 PV**, phase 2 à
  200.*
- **Pas de dégâts au mur, à la noyade ou à l'écrasement :** un mât ou le bassin ne l'usent pas tout seuls. Le feu, la lave et les
  flèches le blessent.
- **Il ignore les joueurs en créatif et en spectateur**, comme tout monstre. **Les essais de Luca se font en survie ou en aventure.**
  Il ignore aussi les joueurs en cinématique (étiquette `cine`) : il n'attaque pas pendant celle de son arrivée.
- **À sa mort**, il appelle un tag de fonctions `donjon:roc_mort`, comme `donjon:seraphin_mort`.

## La phase 1 : la chasse (de 400 à 200 PV)

Il tourne au-dessus de la Couronne, entre 8 et 14 blocs au-dessus du sol, et ne reste jamais inactif. *Choix de Claude : une attaque
toutes les 3 à 4 s.*

### Ses attaques, au hasard pondéré

- **Le piqué**
  - **Annonce :** son ombre au sol grandit sous la cible pendant environ 1,5 s. Elle suit la cible, puis se fige 0,5 s avant l'impact,
    pour qu'on puisse l'esquiver.
  - **Touché, à l'étape 1 :** dégâts et recul.
  - **Touché, à l'étape 2 :** il t'enlève (voir plus bas).
  - **Raté :** il remonte, sans se poser au sol. C'est la différence avec le Séraphin.
- **La rafale.**
  - **Annonce :** ailes levées pendant 1 s.
  - **Effet :** un cône de vent pousse la cible de 6 à 8 blocs vers le bord.
  - **Le bord :** le garde-corps l'arrête. Le Grand Saut est fermé tant que le Roc vit.
- **La volée de plumes** : cinq `donjon:plume` en éventail sur la cible.

### Le souffle

- Toutes les 4 ou 5 attaques (environ 20 s), il se pose sur la tête d'un mât pour reprendre son souffle, environ 8 s. *Choix de Claude :
  le mât le plus éloigné de sa cible, pour qu'il faille traverser la Couronne.*
- **Ce n'est pas une pause.** Il bat des ailes toutes les 2 s : une poussée dans un rayon de 6 blocs autour du mât. Il lance aussi une
  plume sur qui reste au sol.
- **Pour le frapper :** on tire le grappin sur l'ancrage du mât (13 blocs au-dessus du sol) entre deux battements.
- **Une hune en haut de chaque mât** *(choix de Claude, nécessaire)* :
  - aujourd'hui, le mât n'est qu'un pilier d'un bloc, et le grappin s'arrête à côté de l'ancrage puis lâche le joueur : il retombe aussitôt
    (`GrappinClient`, environ 0,2 s pour agir) ;
  - chaque mât reçoit donc une hune, une plateforme ronde de 5 blocs de large (12 blocs autour du mât ; carrée, ses coins cacheraient
    l'ancrage en diagonale jusqu'à 13,5 blocs) sans garde-corps, dont le dessus est **2 blocs sous l'ancrage** : le mât
    continue au-dessus en poteau de 2 blocs ;
  - si la hune affleurait l'ancrage, son bord le cacherait depuis le sol à moins de 28 blocs, et le grappin ne l'atteindrait plus ; avec
    2 blocs de poteau, on le vise depuis le sol dès environ 10 blocs du mât (un test de ligne de vue le garde) ;
  - d'où que vienne le joueur, le grappin le dépose dessus ;
  - le Roc se perche sur la moitié de la hune opposée à celle où le joueur arrive ;
  - son corps doit être à portée d'épée (3 blocs au plus) du joueur sur la hune ; une GameTest le vérifie pour chacun des quatre mâts.
- **S'il reçoit 3 coups**, il s'envole plus tôt et projette celui qui l'a frappé. On retombe de 13 blocs : la paravoile amortit la
  chute, sinon on prend les dégâts de chute. *(Choix de Claude.)*
- **Si personne ne vient**, il repart au bout des 8 s avec une rafale.

**Arc et magie :** il les prend à plein tout le temps en phase 1. Il est souvent à portée de toute façon.

**Dégâts de départ** *(choix de Claude, avant armure, sur 20 PV de joueur ; réglables)* : piqué 12, rafale 4 plus la poussée, plume 6,
éclair (phase 2) 10.

## L'enlèvement (étape 2)

Quand un piqué touche sa cible en phase 1 :

1. **Il l'emporte dans ses serres.** Le joueur devient son passager, placé sous les serres : `positionRider`.
2. **On ne descend pas avec Maj** (`EntityMountEvent` annulé tant que le Roc ne lâche pas). Un joueur passager n'est pas jugé « en vol » par
   le serveur, ce qui évite l'éjection d'`allow-flight=false` après 4 s en l'air (piège déjà rencontré avec les courants).
3. Il monte et sort au-dessus du vide, au plus 10 blocs au-delà du garde-corps, pendant environ 3 s.
4. **Il lâche le joueur** à un point choisi pour que :
   - un ancrage de mât soit à 25 blocs au plus (le grappin porte à 30) ;
   - le joueur soit au moins 8 blocs au-dessus du sol de la Couronne.
5. **Pour revenir :** le grappin sur un mât, ou la paravoile jusqu'à la Couronne.
6. **Raté :** le rattrapage de la Tour existe déjà (pieds plus de 10 blocs sous le sol de la Couronne, renvoi à l'entrée de la Couronne
   avec Résistance). Pendant le combat, il retire en plus **4 cœurs** *(choix de Claude)*. Pas de chute dans le vide sans retour.
7. **Frapper le Roc pendant l'emport** le fait lâcher plus tôt. Les dégâts comptent. *(Choix de Claude.)*
8. **À plusieurs :** il n'enlève que sa cible. Pendant l'emport il n'attaque personne d'autre ; les autres peuvent tirer.

**Repli nommé**, si l'essai technique montre que le passager ne tient pas :

- causes possibles : la caméra de Shoulder Surfing, la vue qui tremble, Maj qui fait descendre malgré tout ;
- dans ce cas, le piqué réussi devient **« il t'agrippe et te jette »** : une forte poussée par-dessus le garde-corps, vers le vide ;
- tout le reste ne change pas : le point de chute, le grappin, la paravoile, le rattrapage.

On le décide dès le premier essai de l'étape 2, sans rouvrir ce dossier.

## La phase 2 : la tempête (de 200 à 0 PV)

- **Le passage.** À 200 PV il pousse un cri, la barre passe au violet, et il monte dans l'œil d'une tempête :
  - au-dessus du bassin, environ 22 blocs au-dessus du sol ;
  - il y tourne lentement, à 6–8 blocs du centre ;
  - nuages de particules et éclairs pour le décor seulement, sans changer la météo du monde.
- **Il attaque toujours :**
  - pluie de plumes sur les joueurs ;
  - éclairs annoncés par un cercle au sol 1,5 s avant ;
  - rafales venues d'en haut.
- **Le bassin bouillonne.**
  - Un courant d'eau repousse vers la surface, celui de la Roue Maîtresse (`CourantEauCalcul`, « que seul le leste remonte »).
  - Il faut la Cape lestée pour descendre au fond.
  - Les deux roues à aubes du fond (5 blocs sous le sol, à ±4 du centre) se lancent au clic droit, comme aujourd'hui.
- **Le courant montant.**
  - Quand les deux roues tournent, un courant d'air montant (`CourantAir`) s'élève du bassin jusqu'à environ 30 blocs au-dessus du sol,
    plus haut que le Roc.
  - Le courant d'eau qui repousse aide à ressortir.
  - Les roues tournent 30 s ; le courant monte tant qu'elles tournent. *(Choix de Claude.)*
- **Le piqué sur son dos.**
  - En paravoile, on monte dans le courant, on sort au-dessus de lui, et on pique sur son dos.
  - Le piqué compte quand un joueur qui descend vite touche la pièce du corps ou du dos par le haut.
  - **Mesurer la vitesse côté serveur** par la différence de position d'un tick à l'autre : le mouvement d'un joueur est calculé chez
    lui, et sa vitesse n'est pas fiable sur le serveur.
  - **Effet :** une part fixe de dégâts *(choix de Claude : 25 PV)*. Le Roc s'écrase sur l'eau du bassin et reste sonné environ 5 s : là,
    tous les coups comptent.
  - Puis il remonte, les roues s'arrêtent, le bassin rebouillonne.
  - Environ trois piqués finissent le combat (25 + 4 coups d'épée ≈ 70 PV par piqué).
- **À plusieurs :** une seule personne doit lancer les roues et une seule doit piquer. Les autres peuvent faire l'un ou l'autre, ou tirer.

**Arc et magie pendant la tempête : pleins dégâts** (Luca, 5/12). Conséquence acceptée : un bon archer peut finir la tempête sans
lancer les roues. Le piqué reste le chemin à mériter, avec sa part fixe et les coups d'épée pendant qu'il est sonné.

## La Couronne (datapack de la Tour)

- **L'arrivée.**
  - Aujourd'hui, l'entrée sur la Couronne donne `#couronne 2` et ouvre le Grand Saut.
  - Désormais, elle donne **`#couronne 1` (le combat)** :
    - les ancrages des mâts sont déjà dans le décor de la Couronne (`souffles_couronne.py`) ; les hunes s'y ajoutent ;
    - le Roc arrive ;
    - le point de réapparition est mis à l'entrée de la Couronne.
  - Le Grand Saut reste fermé.
- **La cinématique d'arrivée** *(choix de Claude, retirable s'il n'en veut pas)* :
  - courte, environ 5 s : le Roc descend du ciel, se pose sur un mât et crie ;
  - une seule fois, à la première entrée ;
  - si une autre cinématique est en cours, on la saute, comme pour le Séraphin.
- **Pendant le combat :**
  - aucune règle de présence ne remet le Roc à zéro ;
  - un joueur mort réapparaît à l'entrée de la Couronne et le combat continue ;
  - l'entrée reste ouverte, comme dans l'Aire : on peut redescendre l'escalier ;
  - **la zone de l'enlèvement compte comme dans la Couronne** pour tout ce qui teste la présence (rayon + 12, hauteur + 34).
- **La victoire.** Le tag `donjon:roc_mort` lance `souffles_roc_mort`. Pendant le combat seulement, il fait :
  - `#couronne 2` ;
  - le cri et la chute ;
  - les plumes aux trois couleurs ;
  - l'ouverture du Grand Saut (`souffles_saut_ouvre`, déjà écrit) ;
  - les **six coffres vides** aux places déjà prévues (`COFFRES`) ;
  - l'objectif suivant, puis le lac et la délivrance (inchangés).
- **La remise à zéro (`souffles_reset`)** fait :
  - tuer le Roc et ses plumes ;
  - arrêter les roues ;
  - retirer les courants ;
  - refermer le Grand Saut ;
  - retirer les coffres ;
  - remettre `#couronne 0`.
- **Les objectifs** (`souffles_explications.py`) : de nouvelles lignes pour l'arrivée, la tempête et la victoire. Elles disent pourquoi
  on agit, pas comment : « Le Roc fuit dans la tempête : il faut monter plus haut que lui ».

## Livraison en trois étapes, chacune jouable depuis l'entrée

| Étape | Ce qu'elle apporte | Mod |
| --- | --- | --- |
| 1 | Le Roc dessiné et animé, la phase 1 complète sans l'enlèvement (le piqué fait des dégâts), il meurt à 0 PV ; invoqué avec 200 PV, la part de la phase 1, et une laisse de 22,4 blocs sous un plafond au sol + 16. Couronne fermée jusqu'à sa mort, victoire, coffres, Grand Saut, hunes. | `donjon` 4.24.0 |
| 2 | L'enlèvement (ou son repli). L'essai technique du passager se fait en tout début d'étape, avant le reste. Laisse élargie de 12 blocs. | 4.25.0 |
| 3 | La tempête : phase 2 à 200 PV, bassin, roues, courant montant, piqué sur le dos. Invoqué avec 400 PV, plafond au sol + 34. | 4.26.0 |

**À dire à Luca à chaque installation :**

- chaque étape change le datapack, donc la Tour se repose à l'ouverture suivante ;
- sa progression repart de zéro ;
- ses 298 retouches sont reposées.

Les jars restent sur son PC. Ils n'entrent dans le pack qu'avec l'accord de Duncan.

## Contraintes

- NeoForge figée (`mod/gradle.properties`), modèles faits dans Blockbench, MCreator exclu, `.bbmodel` gardé dans `atelier/modeles/`.
- Le générateur se lance toujours avec `--saves` : son jeu ouvert est la cible par défaut.
- Avant toute installation :
  - le verrou `session.lock` libre ;
  - une copie du monde ;
  - la capture des retouches ;
  - la pose à froid sur une copie, avec 0 écart.
- `souffles_retouches.json` ne se commite jamais. Aucun chemin absolu dans un fichier versionné.
- La pose vide l'emprise par tranches : revérifier l'eau du bassin et des courants à la pose si l'emprise (`BORNES`) change.

## Comment on le vérifie

- **JUnit (`RocLogique`, sans monde)** :
  - le seuil des phases ;
  - le choix du mât ;
  - le point de lâcher : à 25 blocs au plus d'un ancrage, et au-dessus du sol ;
  - la laisse ;
  - la part fixe du piqué.
- **GameTests (`./gradlew runGameTestServer`)** :
  - un cycle de chasse avec un souffle sur chaque mât ;
  - le corps à portée depuis chaque ancrage ;
  - aucun soin quand les joueurs partent ;
  - dégâts par l'épée, l'arc et le feu, sur chaque pièce ;
  - l'enlèvement : Maj ne fait pas descendre, lâcher au bon endroit ;
  - le piqué sur le dos qui l'écrase, et celui qui le rate.

  Chaque test doit échouer si l'on retire ce qu'il garde.
- **Tests Python de la Tour :**
  - les états de la Couronne (0, 1, 2) ;
  - le Grand Saut fermé pendant le combat ;
  - les coffres à la victoire seulement ;
  - la remise à zéro ;
  - les objectifs.
- **Serveur d'essai sur copie de son monde :** pose à 0 écart, arrivée, mort du Roc, remise à zéro.
- **En jeu, par Luca (survie ou aventure)** :
  - la lecture des attaques ;
  - le grappin vers un Roc perché ;
  - la caméra pendant l'enlèvement ;
  - le piqué en paravoile ;
  - la durée.

  On ne règle les chiffres qu'après son essai.

## Ce qui reste au constructeur

- Les durées exactes (dans les réglages du mod, à la manière des réglages du Séraphin).
- Les particules et les sons.
- Les courbes d'animation.
- Le détail de la texture dans l'esprit de la maquette A.
- Les positions exactes de vol.

## Tranché avec Luca après relecture

- **L'arc et la magie pendant la tempête : pleins dégâts** (5/12), plutôt que 30 % ou rien. Aucune source de dégâts n'est réduite, à
  aucun moment du combat.
