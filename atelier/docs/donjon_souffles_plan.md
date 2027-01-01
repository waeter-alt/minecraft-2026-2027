<!-- [claude-build] -->
# Donjon 3 « La Tour des Souffles » : plan de construction

Version du 1/12/2026, **validée par Luca** (« Oui, étape 1 »). Base : le dossier de conception du 1/12 (28 pages) et les 6 images
envoyées par Luca le 1/12, décrites dans [`donjon_souffles/references.md`](donjon_souffles/references.md) (fichiers à déposer dans
`donjon_souffles/images/`). Le PDF joint au même message est la version du 30/11, sans les ajouts sur les courants.

## 1. Ce qui reste, ce qui change

**Reste (dossier validé)** : les 19 salles et leur ordre, les énigmes, la paravoile gagnée au milieu (salle 10), les routes fermées
qu'on revient chercher, le grappin et la cape obligatoires, la Bourrasque, le Séraphin, les courants d'air invisibles avec témoin et
son, les 15 coffres à butin (vides pour l'instant) en plus des coffres des clés, aucun panneau qui donne une solution, aucun point
cardinal en jeu.

**Change (demande du 1/12)** : le décor suit les images. La Tour devient une grande **île céleste** fleurie, avec des passages
intérieurs. La règle « pas d'îles flottantes » du 19/11 est donc remplacée.

## 2. Les images et leurs lieux

| Image | Lieux du dossier |
|---|---|
| Île flottante, arbre géant, ruines, racines, cœur bleu, pont brisé | La silhouette du donjon ; le mât du Grand Souffle devient le tronc de l'arbre ; la gorge devient un pont brisé ; les trois ailes sont des îles à part |
| Galerie dorée, cerisiers, canal à margelle blanche | Citerne Haute (7), Sanctuaire du Nid (10), pertuis noyé |
| Salle envahie de lierre, piliers, dalles lumineuses | Soufflets (3), Rotors (6) |
| Escalier blanc à garde-corps de verre sur un champ de fleurs | Parvis, escaliers entre étages, montée à la Couronne |
| Couloir courbe fleuri, hautes fenêtres | Galerie (4) et couloirs entre salles |
| Tunnel bleu ciel ouvert sur les nuages | Sorties vers les balcons, fenêtre du premier envol, entrées des ailes |

## 3. Les blocs Blockbench

Premier lot (décor, étape 1) : parterres fleuris (mauve, rose et bleu, pastel, flamboyant) ; grappe de fleurs de cerisier ; rideau de
lierre ; garde-corps de verre à main courante blanche ; colonne et arc de pierre blonde ; margelle blanche et carreaux de bassin ;
dalle lumineuse et plafond à lames ; enduit bleu ciel ; nuage ; racines pendantes et cœur bleu.

Puis, à chaque étape, les mécanismes du dossier (manche à air d'abord), repeints dans les mêmes tons.

Les blocs de Minecraft (quartz, cerisier, azalée, tulipes, vignes, mousse) complètent. Des cubes en 16 × 16 ne rendront pas la
lumière des images : sans shader, le rendu sera plus plat. C'est à juger dès l'étape 1.

## 4. Les versions (nouveau découpage, proposé le 1/12 après les retours de Luca)

Retours : la paravoile ne se donne pas au début ; le grappin n'a plus de balancier, les plateformes d'essai étaient hors
d'atteinte ; il faut un vrai donjon avec un but, comme les donjons 1 et 2, sans boutons de téléportation. La première version
construite (puits, vitrine, essais) était un banc d'essai.

Désormais **chaque version est le donjon lui-même**, joué depuis l'entrée, et allonge la précédente. On entre avec le grappin et la
cape seulement. Plus de pupitre, de boutons de téléportation, de vitrine ni d'îlots d'essai ; le Puits devient la salle 2, ses
courants endormis jusqu'à la paravoile. Les cloches de rappel du dossier (retour au Fond du Puits) restent.

**Règle du grappin** (dossier § 4.4) : il tire tout droit et lâche à 1,2 bloc ; chaque ancrage est donc **au-dessus de l'arrivée**,
3 à 4 blocs plus haut et à 3,5 blocs du bord. Un contrôle simule le tir de chaque passage, depuis l'entrée.

| Version | Salles | Ce qu'on y fait | Ce que le mod doit apprendre |
|---|---|---|---|
| 1 | 1 à 3 | Gorge au grappin, poterne et pont-levis, passage noyé à la cape, Fond du Puits, les deux roues ; l'escalier s'ouvre : fin | Le tourbillon lance une roue ; roue, soufflet |
| 2 | 4 à 6 | Brèches ventées, anneau, énigme des rotors, clé d'étain | Anneau de traction, déflecteur, rotor |
| 3 | 7 et 8 | Bond puis grappin, énigme du Carillon, clé du Nid | Bouton-carillon, fanion |
| 4 | 9 à 11 | Mini-boss, coffre de la paravoile, premier envol, Grand Souffle | Don de la paravoile ; Bourrasque |
| 5 | 12 à 17 | Les trois ailes, trois pennes | Lampes de penne |
| 6 | 18 et 19 | Porte, Séraphin, Grand Saut | Séraphin adapté ; râtelier de secours |

**Objectif à l'écran** (comme à la Station, en barre d'action, jamais la solution) : « Entre dans la Tour endormie », « Rends son
souffle à la Tour », puis « L'escalier est ouvert : la suite arrive ».

Le client d'essai reste à part (double-clic), le monde « Tour des Souffles » est mis à jour, jamais recréé.

## 5. À essayer tôt

**Le Grand Souffle** (simulation du calcul de vol du mod sur un courant de 5 × 5, pas encore vu en jeu ; il faut monter de 16 à
24 blocs) :

| Ce que fait le joueur | Aujourd'hui, courant libre | Courant adossé au tronc | Avec la retenue proposée |
|---|---|---|---|
| Aucune touche | 8 blocs, puis on sort | réussit si l'on regarde le tronc à 30° près ; à 90° : 10 blocs | réussit, quel que soit le regard |
| Avancer tenu | 6 blocs | réussit jusqu'à 45° ; à 60° : 15 blocs ; à 90° : 8 | la retenue n'agit pas : il faut le tronc |

Retenu pour construire :

- **retenue** dans le mod : dans un courant montant, sans toucher Avancer, on reste sur place et on monte. Elle évite aussi d'avoir
  à reculer pour monter (le défaut avec la vue de dos) ;
- **règle de géométrie** : chaque courant du Grand Souffle est adossé au tronc, pour qui garde Avancer. Reste un échec possible :
  garder Avancer en regardant à côté du tronc, et ressortir avant le haut (on tombe dans le bassin) ;
- le haut de chaque courant dépasse le balcon visé de **6 blocs** (le dossier dit 4 : trop juste si l'on regarde vers le bas).

**Gestes risqués** (viser en plein vol, lâcher le grappin en route, bond puis ancrage à la Citerne) : essayés dans leur propre
salle, quand elle est construite.

**Les chutes** (règle de construction) : le bassin central reste sous tous les balcons intérieurs ; y tomber finit dans l'eau,
comme au dossier (ses contrôles de progression restent vrais). Sur les bords extérieurs et les îles des ailes, tomber ramène au
dernier endroit sûr, sans dégâts.

## 6. Fini, pour une étape

Générateur et blocs commités en local, tests verts, pose vérifiée sur un serveur d'essai, monde installé, et la liste franche de ce
qui n'a pas été vu en jeu. Un serveur d'essai ne vérifie pas le vol (calculé chez le joueur) : seuls la simulation, puis Luca.

## 7. Dépendances

- Branche `feature/donjon-tour-souffles`, partie de la PR 131 (pas fusionnée).
- Le mod est en 4.12.0 (4.9.1, 4.10.1 et 4.11.0 sont pris). La PR 132 (paravoile à la déconnexion,
  `fix/paravoile-deconnexion`) change aussi `ParavoileClient.java`, mais pas le calcul du vol : la branche fusionnée en second
  refait version, `mod/env/mods.txt` et jar.
- La place des nouveaux blocs dans le mod `donjon` est à valider par Duncan : ajout provisoire, dit dans la PR.

## État de la version 1 (1/12/2026 au soir)

L'étape 1 (Puits, vitrine, essais) était un banc d'essai ; elle est remplacée. La version 1 va du Parvis à la salle des soufflets,
avec le grappin et la cape seuls, quatre cinématiques et l'objectif en barre d'action (mod `donjon` 4.12.0).

**Vérifié**
- Tests (235 Python, 128 Java) : parcours calculé sur les blocs posés (sans grappin on reste sur le Parvis, sans la cape on
  s'arrête à la poterne), tirs de grappin simulés, mécanismes, caméras qui ne traversent aucun mur.
- Serveur d'essai, version finale, sans joueur : 92 274 blocs posés à l'identique ; pont, grille, rotation et arrêt d'une roue,
  réussite à deux roues (lancées par commande), soufflets, ouverture de l'escalier, deux noyés, remise à zéro.
- Client piloté, mod seul, version finale (second passage, accord de Luca) : le parcours entier. Arrivée, grappin, pont,
  passage noyé (lesté seulement), sortie du bassin par une marche, grille et son bouton, marche jusqu'aux soufflets, **les deux
  roues lancées par un vrai tourbillon en nage rapide**, réussite, les quatre cinématiques, cloche de rappel, **escalier monté
  jusqu'au palier**, chute dans la gorge, remise à zéro. Le pilote se téléporte entre certains essais, reçoit résistance et
  respiration, et les noyés sont retirés par commande.
  Ses échecs du second passage viennent d'un contrôle périmé (il attendait l'ancien bois du pont), qui a fait rater les deux
  premiers des cinq essais sans lest ; les cinq avaient réussi au premier passage, et les trois autres encore au second.

**Pas vu en jeu** : le combat contre les noyés ; le pack complet (caméra à l'épaule) ; un joueur humain ; le multijoueur ; les
sons ; les performances sur un PC moins puissant. Les `.bbmodel` sont écrits par script, jamais ouverts dans Blockbench.

**Retouches de décor (demandées par Luca après le second passage, faites et photographiées en jeu)** : quatre soufflets sur socles
devant un orgue, que la cinématique filme de face sans pilier devant ; la cage de l'escalier a ses colonnes, ses fenêtres, une
arche éclairée sur la porte, du lierre et des fleurs ; la salle vue de dehors a ses fenêtres couleur de ciel, ses pilastres, une
corniche et un jardin sur le toit (cerisiers, kiosque au cœur bleu). Elles sont posées dans le monde de Luca sans l'avoir rouvert.

**Écarts au dossier** : ceux de l'étage 2 (54), du balcon 3 (66), des hauts de courants et des racines restent ; le pertuis a son
propre courant (`donjon:courant_pertuis`), car celui de la Station se remontait en rasant le fond ou en enchaînant les
tourbillons ; tous les courants du Puits dorment jusqu'à la paravoile ; coffres vides.

**Ouvrir le monde** : `Lancer la Tour des Souffles.bat` à la racine de ce worktree (fichier local ; un raccourci du même nom est
dans `test-local` du dépôt principal), puis Solo, « Tour des Souffles ». Le monde se repose à l'ouverture (une vingtaine de
secondes). Le monde d'avant la version 1 est gardé dans `mod/run/client/sauvegardes/`. Après une modification :
`atelier/scripts/capture_retouches_souffles.py` (jeu fermé), puis `donjon_souffles.py --retouches-capturees`. La capture refuse
un monde installé mais pas encore rouvert (ses blocs sont ceux de la version d'avant : le 1/12, une seconde capture en avait fait
58 000 fausses retouches, défaites sans dégât). Commiter ensuite `atelier/donjon/souffles_retouches.json` et les
`atelier/exports/souffles_*.nbt` dont le contenu change : jusqu'au 30/12 ils restaient sur le PC de Luca, et les autres avaient une
Tour sans ses retouches. Depuis un clone, `python atelier/scripts/donjon_souffles.py` suffit : il crée le monde, retouches comprises.

## Version 2 : la Galerie, les Deux Souffles, les Rotors (plan du 1/12/2026 au soir)

Demandée par Luca (« tu peux faire la suite du donjon »). Elle prolonge la version 1 depuis l'escalier : salles 4 à 6 du dossier, avec le
grappin et la cape seuls, jusqu'à la clé d'étain. Mod `donjon` 4.13.0.

**Parcours (tel que construit).** Le sol de l'étage 1 est à 36. En haut de l'escalier, une passerelle suit le palier jusqu'à une
arche percée dans le mur nord de la salle des soufflets : elle donne sur la Galerie (salle 4). Quatre plateformes de 21 de large
(x -48 à -28) et 7 de long (la première, plus longue, reçoit l'arche), séparées de brèches de 7, 8 et 7 ; un ancrage sous un portique
au milieu de chacune, à 3,5 blocs au-dessus des pieds et de ses deux bords (il sert dans les deux sens). Des courants de travers
(poussée à pied, force 2) soufflent sur la deuxième (vers l'ouest) et la troisième (vers l'est) ; le levier 1 (première plateforme) et
le levier 2 (deuxième) retournent chacun le sien, la manche à air suit. Deux squelettes au casque incassable (le jour ne les brûle
pas). Un petit pont mène de la quatrième plateforme à la Salle des Deux Souffles (salle 5, 34 × 24, coins arrondis, au nord du puits,
sans lien avec lui), gardée par une Brise. À l'est : le couloir du haut (une grille baissée, que lève l'anneau de traction accroché au
mur nord de la salle ; une brèche de 10 avec un ancrage de chaque côté ; la Chambre des Rotors au bout) et le couloir du bas (22 blocs
de vide, un courant ascendant endormi au milieu, une rive 3 blocs plus haut, une porte d'étain scellée : fermé jusqu'à la paravoile,
version 4). Trois cloches de rappel (Galerie, salle 5, Chambre) ramènent à la salle des soufflets.

**Chambre des Rotors.** Grille de 9 × 7 cases de 2 blocs (x 40 à 57, z -74 à -61), murs de 3 de haut, entrée par une antichambre
(coffre, levier de remise, cloche). Le souffle entre par la case de gauche de la quatrième ligne, cinq déflecteurs (clic droit : quart
de tour, A à E), trois rotors ; les rubans sont de vrais courants d'air (force 1) que le datapack pose. Une seule solution pour A à D
(le déflecteur E est un leurre), vérifiée sur les 1 024 réglages. Le jeu ne calcule pas le souffle : il lit le réglage (un nombre de 0 à
1 023) et appelle l'une des 16 fonctions de trajet, écrites d'après le modèle du dossier (`souffles_rotors.py`). Réussite : cinématique,
le coffre de la clé d'étain apparaît. Aucun monstre.

**Mod (4.13.0).** `anneau_traction` (dans le tag `donjon:ancrages`, passe à `tire` quand le crochet s'y prend), `deflecteur`,
`rotor_vent` (`tourne`, `phase`), objet `cle_etain`.

**Écarts au dossier** : la Galerie est au nord de la salle des soufflets (le dossier la met sur son toit couvert) et ses plateformes font
21 de large ; la première en a 9 de long ; l'arche et la passerelle remplacent la grille haute de la cage sans la supprimer ; la salle 5 n'a
pas de balcon sur le puits ; le levier S1 et l'échelle du Balcon 1 ne sont pas construits (le retour rapide est la cloche de rappel) ; la
Chambre des Rotors est à l'est de la salle 5, derrière le couloir du haut ; la rive du couloir du bas et sa porte sont construites mais
inertes ; l'anneau pend dans la salle 5 (le dossier le met « de l'autre côté de la brèche »). La porte d'étain des soufflets reste
fermée : la clé d'étain sert à la version 3. Les poussées de côté de la Galerie sont douces (0,08 bloc par tick, à pied comme en
l'air) : pour que les leviers comptent, l'ancrage de la deuxième et de la troisième plateformes n'est pas au milieu mais à 5,5 blocs du
bord vers lequel pousse le courant du départ (15,5 de l'autre côté) : qui s'attarde sous l'ancrage y finit en trois secondes et
demie ; le levier retourne le courant vers le large, la manche à air le montre d'avance. Ce que cela donne en jeu n'est pas vu.

**Contrôles** : parcours calculé sur les blocs posés (sans grappin on ne passe pas la première brèche, sans la cape ni les roues on
n'arrive pas à la Galerie, l'anneau doit être tiré avant la grille, la rive du couloir du bas reste hors d'atteinte), tirs de grappin
simulés dans les deux sens depuis tout le bord de chaque brèche, la grille des rotors relue dans la structure, les fonctions des
rotors rejouées pour les 1 024 réglages.

## Version 3 : la Citerne Haute et le Carillon (2/12/2026)

Demandée par Luca (« Oui, version 3 »). Elle prolonge la version 2 : salles 7 et 8 du dossier, avec le grappin et la cape seuls, jusqu'à
la clé du Nid. Mod `donjon` 4.14.0 (un seul ajout : l'objet `cle_nid`).

**Parcours (tel que construit).** Retour à la salle des soufflets : la porte d'étain est maintenant dans son **mur sud** (l'ancienne,
au mur est, donnait sur une ruelle trop étroite entre la salle et le puits : elle redevient un mur). Elle s'ouvre toute seule pour qui
porte la clé d'étain à moins de 3,5 blocs. Derrière, une tour à escalier en vis (64 demi-marches, 32 blocs) monte à l'embarcadère de la
**Citerne Haute** (à l'ouest, y 52) : un bassin de 8 de fond sous une voûte basse, dont le courant (`courant_pertuis`, vers l'embarcadère)
repousse tout nageur sauf le lesté. Au bout, une cheminée de 8 × 8 en eau calme et à ciel ouvert ; sa corniche est 11 blocs plus haut que
l'eau : le bond de la cape (8 blocs) ne suffit pas, il faut tirer le grappin sur l'ancrage de l'alcove au sommet du bond (il n'est visible
d'aucun point de l'eau). Trois noyés, un coffre immergé dans une niche. De l'alcove, un couloir et une **galerie** (une demi-marche par
colonne, de 64 à 51) mènent au **Carillon** (40 × 27) : quatre piliers de 6 portant chacun un bouton-carillon (A à D) et, au-dessus, son
ancrage ; cinq fanions au fond ; deux squelettes et une Brise ; une alcove haute avec un coffre vide (hors de portée sans la paravoile) ;
la porte du Nid, scellée.

**Énigme du Carillon.** Table du dossier (`souffles_carillon.py`) : A bascule les fanions 1, 4 et 5 ; B les 1, 2 et 3 ; C les 2, 4 et 5 ;
D les 3, 4 et 5. Les cinq doivent flotter : appuyer sur A, C et D, une fois chacun, dans n'importe quel ordre (B est un leurre). Les fanions
sont des manches à air (molles, tendues). La réussite lance la cinématique, puis le coffre de la clé du Nid apparaît.

**Écarts au dossier** : la Citerne et le Carillon sont à l'ouest de la salle des soufflets, pas à côté du puits (la place manque : la
ruelle entre la salle et le puits ne peut pas porter l'escalier) ; le Carillon n'a donc pas la porte S3 vers la plateforme du premier
envol ni le levier S2 (version 4) ; la tour d'escalier remplace le « long escalier » ; la corniche n'a pas de lèvre en blocs (le mur du
bassin cache l'ancrage) ; les fanions sont des manches à air (pas de bloc fanion) ; la clé du Nid n'ouvre encore rien. Les nuages de la mer
ne couvrent pas l'aile ouest.

**Limite connue du saut de la Citerne** : le tir ne réussit qu'après un bond presque **à la verticale** (environ une seconde pour viser) ;
en regardant l'alcove (50° au-dessus de l'horizontale) le bond dérive vers le mur sud et son bord cache l'ancrage (0 réussite sur 12
départs). Approfondir la cheminée rend l'ancrage visible depuis l'eau (le saut n'est plus nécessaire). C'est la première chose à
essayer en jeu ; le recours du dossier est un second ancrage sur le côté de la cheminée.

**Contrôles** : le bond de la cape et le grappin simulés (bond tout droit vers le haut) ; l'ancrage caché
de tous les points de l'eau de la cheminée ; chaque pilier se gagne de 7 blocs au moins ; le parcours calculé sur les blocs posés ; les
suites d'appuis du Carillon jusqu'à six rejouées sur les fonctions. Pas vu en jeu : le bond et le tir réels, le temps pour viser, les
noyés dans le courant, les squelettes et la Brise, les sons, les trois caméras de l'étage.

## Version 4 : le Nid, la paravoile et le premier envol (2/12/2026)

Demandée par Luca (« tu peux passer à l'étape suivante, oublie pas de rajouter des cinématiques, des explications et surtout le joueur doit
savoir pourquoi il fait ça »). Salles 9 à 11 du dossier ; aucun nouveau bloc ni objet dans le mod (4.14.0).

**Le joueur sait pourquoi (tout le donjon, versions 1 à 4).** `souffles_explications.py` est la source unique : un objectif par étape en barre
d'action (« but : raison », 17 étapes), et pour chaque lieu un titre et un sous-titre, au moment où le joueur y arrive ou que quelque chose
change. Les deux clés disent dans leur infobulle ce qu'elles ouvrent. Aucun texte ne donne une solution ni un point cardinal (un test le
vérifie). **Rien dans le chat** pendant le parcours (Luca, 2/12, après avoir joué la V4 : les lignes de « journal » s'empilaient) ; restent
seulement les deux messages de pose et le conseil de la cape, une fois (un test le vérifie).

**La caméra des cinématiques ne se voit pas.** Luca (2/12) a vu un armor stand dans la première cinématique. Cause (lue dans le code de
Minecraft) : un spectateur voit les entités invisibles, en fantôme ; et son mod de vue à l'épaule (Shoulder Surfing) détache la vue de l'entité
regardée, qui se dessine alors (`LevelRenderer` : l'entité caméra n'est sautée que si la vue n'est pas détachée). La caméra est donc un
`item_display` sans objet, qui ne dessine rien (`teleport_duration:3` le fait glisser d'une image à l'autre, comme le porte-armure). Les
cinématiques des donjons Suspendu et Station gardent le porte-armure (même défaut chez quiconque joue avec la vue à l'épaule).

**Parcours.** La clé du Nid ouvre la porte scellée du Carillon (elle s'ouvre toute seule pour qui la porte). Derrière : une galerie qui monte
d'une demi-marche par colonne vers l'est, puis un pont vers le nord, 16 blocs plus haut, jusqu'à l'**Aire de la Bourrasque** (salle 9) :
un cercle de 18 de rayon à ciel ouvert, ceint de piliers, un bassin carré de 12 sur 5 de fond, quatre mâts de 8, deux herses. Un couloir mène
au **Sanctuaire du Nid** (salle 10, au-dessus de la salle des soufflets, 31 × 28) : un nid de brindilles et de laine, un coffre, et une immense
fenêtre ouverte dans la paroi du puits sur le Balcon 3 (le nid : voir « Un vrai nid » plus bas). Du Balcon 3, la plateforme du premier envol (salle 11, le balcon de l'étage 2) est 12
blocs plus bas ; on la rejoint à la paravoile en contournant le tronc par le nord (les racines barrent le sud), en une centaine de ticks sur 200.

**Le combat (dossier § 7.2).** La Bourrasque est une Brise de Minecraft sans cerveau (NoAI), 80 points de vie, que le datapack déplace :
1. les rafales (20 s) : intouchable, elle tourne à 9 blocs ; de l'air pousse vers le bassin depuis les bords ;
2. elle boit (6 s) : elle descend sur le bassin, touchable ; 12 points de vie perdus depuis le début de la phase lui déchirent le manteau ;
3. à nu (7 s) : sonnée au-dessus d'un mât (qui change à chaque tour), à portée d'épée d'un joueur tiré au grappin.
Sous 40 points de vie, l'eau du bassin tourne pendant qu'elle boit, sauf juste sous elle. Entrer dans l'Aire fait tomber la herse d'entrée et
pose les ancrages des mâts (ils ne sont pas dans la structure : sinon on les tirerait de la tour d'escalier ou de la Citerne sans la clé).
Victoire : le vent tombe, les deux herses se lèvent, trois coffres vides apparaissent. Si tous les joueurs partent ou meurent, le combat
recommence. Le tourbillon blesse déjà tout être vivant à sa portée (le mod) : il sert de « déchireur ».

**La paravoile.** À la victoire, elle est posée au milieu du coffre du Nid : on l'ouvre et on la prend. Une par joueur (comme le dit le
dossier) : un autre joueur sans la sienne devant le coffre vide le retrouve garni 3 s plus tard. Une seule cinématique, à la première prise.
Elle porte une infobulle. (Avant le 3/12 elle était donnée à 2,5 blocs d'un coffre vide : on l'ouvre de plus loin, elle n'arrivait pas.)
**Le premier envol** : à l'atterrissage sur
la plateforme 11, cinématique : les quatre courants du mât se lèvent l'un après l'autre, les manches à air se tendent, le Grand Souffle rugit ;
le levier de la corniche passe en position haute (sans cela il éteindrait tout).

**Cinématiques ajoutées** : l'Aire (la herse tombe), la victoire (la herse de sortie, les trois coffres), la paravoile, l'envol.

**Un vrai nid (2/12 soir, mod 4.15.0).** Le nid de foin ressemblait à un tas de balles de foin et son bord de 2 blocs fermait l'entrée à pied
(on n'arrivait qu'à 2,8 blocs du coffre ; la paravoile se donne à 2,5). Le nouveau bloc `donjon:nid_brindilles` (cube de brindilles tressées,
deux modèles avec des bouts de branches qui dépassent, tournés au hasard ; se casse à la main) remplace le foin : au Sanctuaire, une cuvette
au bord irrégulier (1 bloc de haut du côté de l'arrivée, à l'est ; 2 ailleurs ; 3 derrière le coffre seulement, car la caméra de la
cinématique de la paravoile passe de l'autre côté) autour du lit de laine ; dans l'Aire, un nid au pied de chaque mât, des tas au pied de la
ceinture et un petit nid au sommet d'un pilier sur trois (jamais à moins de 5 cases d'une herse, ni dans le bassin, ni sur un ancrage).
Tests : le nid s'atteint à pied jusqu'à 2 blocs du coffre, la caméra ne traverse rien. Dossier : `souffles_nid_conception.md`, plan :
`souffles_nid_plan.md`. Rendu du bloc pas encore vu en jeu. Le bloc de la lampe de l'aile C passe en 4.16.0.

**Le nid passe à la paille** (`donjon` 4.23.1, 5/12). Luca : « que ça fasse plus paille », piste A choisie sur trois (paille dorée ;
les autres : paille mêlée de brindilles, paille sèche pâle). Textures seules (`nid_brindilles`, et `nid_branche` pour les brins qui
dépassent, presque unie : un brin d'un pixel n'en montre qu'une ligne) ; modèles, collision et identifiant inchangés, donc la Tour n'est
pas reposée pour ça. Le nom reste « Nid de brindilles ». Pas vu en jeu : en main, au sol, dans les nids.

**Écarts au dossier** : l'Aire et le Sanctuaire ne sont pas à côté de la Citerne : l'Aire est à l'est du Carillon, au-dessus du Parvis, et le
Sanctuaire au-dessus de la salle des soufflets ; ni S2 ni S3 (le retour se fait par l'eau du puits) ; les flèches ne sont pas détournées ;
les rafales sont de vrais courants d'air (poussée douce).

**Contrôles** : le parcours calculé (la clé ouvre la porte, rien de l'étage 3 sans elle, aucun raccourci vers l'Aire ni le Sanctuaire, pas de
plateforme 11 sans paravoile), le vol simulé depuis tout le bord du Balcon 3, la machine à phases du combat rejouée tick par tick sur les
fonctions (durées, intouchable, déchirure, mâts, victoire une seule fois), et sur le serveur d'essai avec une vraie Brise. Pas vu en jeu : le
combat réel (durées, dégâts du tourbillon, toucher la Bourrasque au grappin à son mât), la poussée des rafales, la paravoile et le vol, les quatre
caméras, les sons.

## Version 5, aile A : le couloir ventilé, la Salle des Travers, le Perchoir (2/12/2026)

La version 5 (salles 12 à 17, trois ailes, trois pennes) se livre en trois morceaux jouables : **A** (cette section), puis B, puis C. Chaque
morceau est installé chez Luca seulement sur son accord. Aucun nouveau bloc ni objet dans le mod (4.14.1 inchangé).

**Parcours.** Une fois la première paravoile donnée, un ruban d'air se lève au milieu du vide du second couloir de la salle des Deux Souffles
(sa manche à air se tend) ; il monte aussi 10 blocs sous le sol du couloir, pour qu'un planeur qui plonge y soit repris. On le traverse en vol
(22 blocs, arrivée 3 plus haut) et, dès qu'on se tient sur la rive, la **porte de cuivre** s'ouvre pour de bon (objectif 17). Derrière :
- **Salle des Travers** (salle 12, close, fenêtres de verre teinté) : une lèvre de 4 blocs, 30 blocs de vide, un mur de roche qui barre le
  chemin tout droit, et un courant de travers (vers le sud) qui aide à le contourner : premier vol, 30 blocs pour 10 de chute, jusqu'au
  perchoir de la salle (ce perchoir fixe le point de réapparition). Un fantôme y vole (un seul, apparu à la première entrée). Sur ce
  perchoir, un levier-girouette et sa manche à air : au second vol (28 blocs, chute de 9) le courant pousse d'abord vers la roche ; le levier
  le retourne.
- **Le Perchoir** (salle 13, objectif 18) : un piédestal, la penne d'azur (un `item_display` plume qui flotte, posé à l'arrivée), un coffre vide
  (pour plus tard), une cloche de rappel. Prendre la penne (à moins de 2,5 blocs) la retire, allume la **lampe d'azur** du perron de l'étage 4
  (sur la façade de la Porte des Trois Pennes, dans le Puits) pendant une cinématique, et passe à l'objectif 19. Retour : un passage de 3 de large
  vers le chemin de ronde du Puits, fermé par une porte de fer qui ne s'ouvre que depuis le tunnel (une plaque de pierre de ce côté-ci
  seulement) : on ne repart pas par là où l'on est venu.

**Cinématique ajoutée** : la penne (la caméra part de l'intérieur du Puits et s'approche de la lampe, qui s'allume en chemin).

**Écarts au dossier** : les trois lampes sont des blocs de Minecraft (verre teinté devant un fond : gris et béton noir éteints, teinte et
lanterne marine allumées), pas le bloc `lampe_penne` du mod (jar inchangé) ; seule la lampe d'azur existe à l'allumage, les deux autres sont
posées éteintes (cuivre, orage) ; les salles sont closes sous un plafond (un fantôme brûle à ciel ouvert) ; le passage de retour est un
tunnel jusqu'au chemin de ronde du Puits ; les cotes diffèrent un peu des figures (la salle 12 fait 44 × 28, le Perchoir 14 × 15).

**Le vol simulé** (`souffles_vol.py`) sait maintenant les courants de travers : même formule que le mod (dérive visée 0,25 × (1 + (force − 2) × 0,3)
par direction, rattrapée de 25 % par tick, deux courants opposés s'annulent). Les deux vols sont rejoués depuis tout le bord de départ, avec le
bon courant (ils posent) et sans (ils ratent) ; le vol du couloir aussi, avec et sans le ruban.

**Contrôles** : la forme des salles (sol, vide, mur, lumière ≥ 5 partout), les vols simulés, le parcours, la logique (ruban, porte de cuivre
ouverte une fois, un seul fantôme, le levier retourne le second courant et sa manche, la penne n'allume que la lampe d'azur, la remise à zéro
rend tout), la caméra (rien devant la lampe). Pas vu en jeu : la sensation des courants de travers et du ruban qui soutient, le fantôme, la
caméra de la penne à 90 blocs, la porte de fer à sens unique en mode aventure, la lampe vue depuis le fond du Puits.

## Version 5, aile B : la Fosse aux Rabattants, la Roue Maîtresse (2/12/2026)

L'aile B se fait avant ou après l'aile A. Elle s'ouvre par une **arche** percée dans le mur ouest de la salle des soufflets, au bout de sa corniche
haute (celle que le courant monte depuis le sol). Aucun nouveau bloc ni objet dans le mod (4.14.1 inchangé).

**Parcours.**
- **La Fosse aux Rabattants** (salle 14, close, 88 × 25, fond au niveau 12, plafond au niveau 50) : une lèvre (sol 32), puis 24 blocs de vide
  traversés par **trois courants qui rabattent** (3 de large, sur toute la largeur de la salle, descendants, force 2 : 0,45 bloc par tick, plus fort
  que le courant qui monte). Ils soufflent 3 s puis se taisent 4 s (le dossier disait 3 s et 3 s : 4 s laisse une fenêtre de vol plus large) ; une
  manche à air sur la lèvre et une sur le perchoir se tendent et retombent avec eux, un grondement prévient 12 ticks avant. Le cycle ne tourne que
  quand quelqu'un est dans la Fosse. Un monde neuf arrive en plein silence. Le perchoir (sol 22, 10 plus bas) fixe le point de réapparition.
- **Le bassin** : 20 blocs de long, eau du niveau 13 au 18 (surface 19), rebords de roche tout autour. Puis un **vide de 12 blocs** et la **corniche**
  de la Roue (sol 22, 4 au-dessus de la surface). Le bond de la cape depuis l'eau (8 de haut, 10 de portée) ne suffit pas pour la corniche : il
  faut ouvrir la paravoile à son sommet. Simulé : depuis le bord ouest jusqu'à environ 8 blocs du perchoir, bond + voile pose sur la corniche ;
  le bond seul ne la touche jamais ; la paravoile seule depuis le rebord non plus.
- **La Roue Maîtresse** (salle 15) : sous la corniche, jamais sous un vide (qui rate le saut est rattrapé, il ne tombe pas dans la salle). Salle
  noyée de 18 × 11, toit de deux blocs, entrée par un puits dans le sol de la corniche (eau calme au pied). Entre le puits et le fond, un
  **courant qui pousse vers le puits** (le `courant_pertuis` du mod : seul le porteur de la cape lestée le remonte), puis un muret et une **poche
  calme** où se tient la **roue**, retenue par **trois freins de bois** (`planche_station`, que le tourbillon brise). Deux
  noyés nagent dans le courant (apparus à la première entrée). Le tourbillon exige de ne pas être lesté : on remonte le courant lesté, on se délie
  dans la poche, on frappe.
- **Les freins et la roue.** Le tourbillon brise les freins ET lance la roue dans le même instant. Le datapack le sait : tant que les trois
  freins n'ont pas été vus brisés, une roue lancée est remise à l'arrêt ; le coup qui brise le dernier frein ne lance donc pas la roue, il en
  faut un **second** (recharge 16 ticks). Alors la roue tourne pour toujours, le courant de la salle retombe en eau calme, et la **penne de cuivre**
  apparaît sur le piédestal de la corniche. La prendre (à moins de 2,5 blocs) l'efface, allume la **lampe de cuivre** du perron de l'étage 4
  pendant une cinématique (même caméra que l'azur, un autre ton).
- **Retours** : trois cloches de rappel (perchoir, rebord nord du bassin, corniche) ramènent à la salle des soufflets, comme les autres étages.

**Avancement.** `#progb` (1 la Fosse, 2 le perchoir, 3 la corniche, 4 la salle noyée, 5 les freins ont cédé, 6 la roue tourne, 7 la penne est
prise) ne fait que monter ; sa ligne d'objectif remplace celle du moment **tant qu'on est dans la Fosse** (les deux ailes ne s'ordonnent pas :
`#etape` reste la piste de l'aile A). `#aile` (1 : A, 2 : B) retient la dernière aile visitée pour choisir le point de réapparition de qui arrive.
Quand les deux lampes brillent, `#etape` passe à 20 (« deux lampes sont allumées : la dernière attend »), dans l'ordre qu'on veut.

**Écarts au dossier** : pas de colonne de bulles ni de porte à sens unique vers le Puits (les cloches ramènent) ; la salle 15 est sous la corniche
et non sous la salle 14 ; les lampes restent des blocs de Minecraft ; cycle 3 s / 4 s ; une rangée de lumières invisibles au-dessus des rebords
et de la corniche (≥ 5 partout où l'on marche).

**Le vol simulé** sait maintenant les courants descendants (`souffles_vol.vol(..., rabat_actif=…)`, qui l'emportent sur la montée comme dans le
mod) et le bond suivi de la voile (`souffles_grappin.bond_puis_voile`). Le premier vol est rejoué depuis toute la lèvre, pour tous les points
du cycle : en plongeant dès qu'on a passé la troisième colonne, la fenêtre de départ dépasse 40 ticks (2 s) ; parti pendant le souffle, on finit au
fond de la Fosse (le rattrapage ramène au dernier perchoir) ; à plat sans aucun courant on survole le perchoir.

**Contrôles** : la forme (sol, vide, eau, toit, lumière ≥ 5, rien d'écrasé), les vols, la logique rejouée sur un petit modèle (les freins : un
premier coup ne lance pas la roue, un coup qui ne brise que deux freins non plus, le second oui), la caméra (rien devant la lampe de cuivre),
les textes (but et raison, sans solution, sans point cardinal). Pas vu en jeu : le grondement et la sensation des courants qui rabattent, le vrai
tourbillon sur les freins (portée, recharge), la remontée du courant avec la cape lestée, les noyés, la caméra de la penne de cuivre, la roue qui
tourne sous l'eau.

**La pose et l'eau (vu à l'installation de l'aile B, 2/12)** : la pose vide l'emprise par tranches de 32 en x. Avec l'emprise de l'aile B
(x0 -144), les frontières des tranches tombent à x -49 / -48 et -17 / -16, en plein milieu de l'eau des fosses des soufflets et de la citerne :
l'eau de la tranche pas encore vidée coulait dans la tranche vidée juste avant, y restait en cascade (jusqu'à y -26, 400 à 800 cases), et lavait
7 blocs de nuage plus bas. Les cascades se figeaient dans les chunks déchargés après la pose. L'aile A n'avait pas ce défaut par hasard de
grille. Correctif : `souffles_pose_eau`, appelée au début de la première étape, retire toute l'eau de l'emprise (`fill ... air replace water`
sur les mêmes boîtes) dans le même tick ; aucune source ne reste à côté d'une tranche vidée. Test : `test_l_eau_part_d_un_seul_coup_...`.
Contrôle sur une copie du monde de Luca : `ident.py` (0 case d'eau hors plan) après une pose à froid. À refaire à chaque changement de
l'emprise (`BORNES`), pour l'aile C.

**Le toit de la Citerne (retour de Luca, 3/12) : on ne doit pas y monter.** Deux accès fermés : la paroi est de la cheminée, restée à la
hauteur de la voûte (elle monte désormais jusqu'à `HAUT_CHEMINEE`), et le bord nord de la galerie (un mur de quatre blocs à partir de la
marche, avec des jours à hauteur d'yeux). Un garde-corps ne suffit pas : c'est un bloc de barreaux, haut d'un bloc, qu'on saute. Restait
la chute depuis le bord ouest de l'Aire (et la paravoile) : qui se pose sur ce toit ou sur le dessus de la tour de l'escalier est renvoyé au
dernier perchoir (`HORS_TOIT`, `souffles_rattrape`, trois boîtes dans le tick). Ni en créatif ni en spectateur.

**La remise à zéro** reprend aussi les clés d'étain et du Nid et redonne l'équipement de départ. Elle ne vide pas les emplacements
d'accessoires (paravoile au dos, cape).

## Version 5, aile C : la Volière, la passerelle haute, le Paratonnerre (3/12/2026)

L'aile se fait dans n'importe quel ordre avec A et B. On y entre depuis le perron de l'étage 4, par un couloir percé au nord dans la paroi
du Puits. Aucun changement du mod : la paravoile se replie déjà quand le crochet tient, la lampe d'orage est en blocs de Minecraft.

- **La Volière (salle 16)** : une cage fermée (trois fantômes). 21 blocs de vide séparent le sol d'entrée du second perchoir, 6 blocs plus
  haut. Un pan de pierre pend au-dessus du vide et cache l'ancrage depuis l'entrée. On s'élance voile ouverte, on passe sous le pan, on tire,
  la voile se replie pendant la traction, on la rouvre (ESPACE) et on plane jusqu'au perchoir. Marge simulée pour rouvrir : environ 0,6 s.
- **La passerelle haute**, puis **le Paratonnerre (salle 17)** : un anneau de traction lève pour de bon un courant au-dessus du gouffre ;
  on y monte et on plane jusqu'à la tour, 6 blocs plus haut que le départ. La penne d'orage allume la troisième lampe du perron.
- **Retour** : trois cloches ramènent au perron (`souffles_rappel_perron`).
- **Trois lampes** : `souffles_lampes_etape`, appelée par les trois pennes ; deux lampes = étape 20, trois = étape 21.

**Écarts avec le dossier de conception** : l'ancrage de la Volière est plus haut (y 104) et le perchoir plus grand et plus près de l'entrée
(sinon il fallait rouvrir la voile en moins de 0,3 s) ; il touche la paroi ouest pour qu'un vol trop long ne finisse pas dans le vide. Le
« grand saut » de retour est remplacé par une cloche : il ne passait pas la margelle du Puits. L'orage est un décor (sons et étincelles),
aucun éclair n'est appelé.

**La grille de la cage** : les montants sont en `quartz_pillar` (plein), pas en colonne blonde. Le jeu recalcule les raccords des barreaux à
la pose et ne les raccorde pas à une colonne de 12 pixels : il restait des jours aux montants, et 1 402 barreaux différaient du gabarit (la
capture les aurait gardés comme des retouches). `_raccorder` écrit les raccords tels que le jeu les rend ; vérifier avec `ident.py` (0 écart).

**Pas de sortie de parcours** : depuis l'aile on planait jusqu'aux toits de l'aile A et de l'étage 1, et sur le faîte du Puits. Règle
`rattrapage` : qui a foulé en dernier une plateforme de l'aile C revient à elle dès que ses pieds passent sous y 76 (où qu'il soit) ou
qu'il survole le haut du Puits. Les lignes viennent après celles qui retiennent la dernière plateforme. Restent possibles, sans danger : se
tenir sur les garde-corps de la passerelle ou sur l'anneau.

**La suite** : la Porte des Trois Pennes et Séraphin, version 6 ci-dessous.

## Version 6a : la Porte des Trois Pennes, la Couronne, le Séraphin tel quel, le Grand Saut (3/12/2026)

Choix de Luca (3/12) : arène sur une île à part au sud ; deux étapes (6a : tout le parcours avec le Séraphin du mod tel qu'il est, aucun
changement du mod ; 6b : le Séraphin adapté et sa tempête, donjon 4.16.0 sur son PC seulement, accord de Duncan avant tout partage) ; le
Grand Saut finit dans un lac sur une île plus bas.

- **La porte** : trois lampes allumées et aucune scène en cours, la porte de cuivre du perron disparaît (cinématique « pennes »).
- **Le chemin** : un couloir à travers la paroi du Puits, un palier, 32 demi-marches vers le sud (aucun saut), une passerelle, l'entrée de la
  Couronne. Départ à y 84, arrivée à y 100.
- **La Couronne** : disque de 44 de large, bassin central de 14 sur 6 de profondeur avec ses deux roues (inutiles en 6a), quatre mâts à
  ancrage, garde-corps tout autour sauf l'entrée.
- **Le combat** : le Séraphin (`donjon:seraphin`, 300 PV) apparaît à la première entrée, point de réapparition à l'entrée. Il est ramené s'il
  s'éloigne de plus de 40 blocs. Personne pendant 10 s : il disparaît et reviendra avec toute sa vie. Mourir ne la lui rend pas si
l'on réapparaît aussitôt : on revient à l'entrée de la Couronne. Une chute avant la victoire ramène aussi à l'entrée.
- **La victoire** : le mod appelle le tag `donjon:seraphin_mort` (écrit par `donjon_souffles.py`) ; six coffres vides (contenu à décider par
  Luca) et le garde-corps de l'est s'ouvre.
- **Le Grand Saut** : on tombe de 72 blocs dans le lac ; deux cloches sur la rive ramènent au Parvis, « La Tour des Souffles est délivrée ».
- **Pas de sortie de parcours** : tombé de l'escalier (pieds sous 82) ou de la Couronne avant la victoire (sous 90) : retour à la dernière
  plateforme ; de l'escalier comme de la Couronne on ne rejoint pas le faîte du Puits, même en planant.

**Écarts avec le dossier de conception** : la Couronne n'est pas au sommet du Puits (la cime de l'arbre géant l'occupe) mais sur une île au
sud ; en 6a il n'y a ni courants ascendants ni tempête, le Séraphin se bat comme dans l'archipel.

**Garde-corps** : à côté de la paroi, l'escalier touche la margelle double du faîte ; `puits.raccorder` raccorde désormais aux dalles doubles,
comme le jeu.

Pour essayer sans refaire la Tour : `/tp @s -12.5 275 -12.5 90 0`, `/give @s donjon:paravoile`, `/gamemode adventure`, puis
`/scoreboard players set #lampes souffles 3`.

## Version 6b, première livraison : le Siège (3/12/2026)

Choix de Luca (3/12) : **5 plongeons réussis par phase**, quelle que soit l'arme ; le Siège livré avant la Tempête ; le râtelier de secours
après le combat.

- **Le mod** (`donjon` 4.16.0, sur son PC seulement, accord de Duncan avant tout partage) : un Séraphin invoqué avec `Perche:[x,y,z]` monte à
  cette perche (10 au-dessus du sol, au centre du bassin) dès que son œil s'ouvre (charge du rayon puis 5 s) au lieu de descendre près du
  joueur. Seul un coup au corps à corps (quelle que soit l'arme) porté en l'air sur l'œil ouvert le blesse : un dixième de sa vie, un seul par passage
  (`seraphinPlongeonsParPhase`). Flèches, coups au sol et second coup rebondissent (bruit de bouclier) ; `/kill` passe. Sans perche, il se bat
  comme avant. Dans les deux cas il ne retombe plus après un `/summon` ou un chargement.
- **Le joueur** : monter à un mât au grappin, sauter, ouvrir la paravoile (au dos ou en main secondaire, pour garder l'épée en main) et fondre
  sur l'œil.
- **Phase 2** : le même Siège, avec deux rayons et des attaques rapprochées (définitive depuis le 4/12, voir « Le Séraphin devient un
  mini-boss »).
- **Tests** : `SeraphinLogiqueTest`, `SeraphinGameTests` (`./gradlew runGameTestServer`), `TestPlongeon` (le vol rejoué depuis les mâts).
- **Reste** : le râtelier de secours.

Vérifié sans joueur humain : au serveur d'essai (la perche est lue, une flèche ne le blesse pas, `/kill` donne la victoire) et par des essais
en jeu du mod où rien n'est forcé (le boss atteint sa perche environ 1 s après l'ouverture de l'œil et y reste 5,5 s ; un mât sur sa route ne
l'arrête pas). La fenêtre et le plongeon à l'épée restent à juger en jouant (`seraphinOeilOuvert`, `seraphinPlongeonsParPhase`).

## Retours de Luca du 4/12 : l'Aire et le message de la paravoile

- **L'Aire n'a plus de herse d'entrée ni de cinématique à l'arrivée.** La boîte qui lançait le combat allait jusqu'à la rangée de la herse (elle
  tombait devant le joueur, encore sur le seuil), et la même boîte, haute de 5 blocs, servait à « tout le monde est parti » : un grappin sur un
  mât, un plongeon dans le bassin ou un pas en arrière relançaient le combat, cinématique comprise. Deux boîtes désormais : `declenche` (bien
  après la porte) et `zone` (du fond du bassin au-dessus des mâts, seuil compris). La herse de sortie reste : sans elle on atteint le Sanctuaire
  sans battre la Bourrasque.
- **« Tu as la paravoile… » s'efface 7 s après la prise** (`#parmsg`), sans compter la cinématique du coffre qui cache l'écran. Les autres
  objectifs restent affichés.
- **La Volière devinable** (« comment on est censé passer sans courant d'air ? ») : sous l'ancrage caché pendent une chaîne et sa lanterne,
  visibles de l'entrée sous le pan. Ce sont des `block_display` posés à la première arrivée, sans collision : le vol et le grappin ne changent
  pas. Et la paravoile doit être au dos (case « Back » d'Accessories, sans français) ou en seconde main, sinon elle se ferme quand on prend le
  grappin : le sous-titre à la prise et l'infobulle le disent maintenant. Les simulations de vol ne connaissent pas les mains : elles ne
  pouvaient pas voir ce défaut.
- **Un clic gauche suffit sur les roues à aubes** (les cinq). En aventure, le jeu n'envoie rien au serveur pour un clic sur un bloc : chaque
  roue porte une zone cliquable (`minecraft:interaction`, posée à la fin de la pose) que le datapack lit. La roue repart pour 25 s, comme avec
  la Cape, qui marche toujours ; une roue verrouillée ne bouge pas. Les freins de la Roue Maîtresse se brisent toujours à la Cape. Datapack
  seul, mod inchangé.
- **Le clic passe maintenant par le mod** (`donjon` 4.16.1) : pour Luca, le clic n'a « jamais » lancé une roue. Deux défauts certains, sans
  preuve que ce soient ceux qu'il a rencontrés (probable) : entre 3 et 4,5 blocs, la zone cliquable passe devant le bloc mais hors de la
  portée du jeu (le clic ne donne rien) ; une roue verrouillée ne disait rien. `RoueClic` prend l'appui à la souris avant le jeu, la Cape et
  Better Combat, vise la roue telle qu'on la voit jusqu'à 6 blocs, et le serveur la lance (`RoueAubes.cliquer`) ou dit qu'elle est
  verrouillée ; le journal le note (`[Roue]`). Les zones du datapack restent en
  place, inutiles à la souris : à retirer à la prochaine reconstruction (pas de repose pour cela seul). Un vrai clic n'est pas testable
  sans joueur.
- **Clic droit, et jusqu'à 10 blocs** (`donjon` 4.16.2, demande de Luca « clic droit pas gauche »). La 4.16.1 recevait bien le clic de près
  (journal `[Roue]`, 6 fois), mais Luca ne voyait rien : depuis le bord du bassin il était à 8 blocs (portée 6) ; les roues des soufflets
  étaient déjà verrouillées ; et leur message était recouvert en moins de 2 s par l'objectif, de la même couleur. Une roue verrouillée donne
  maintenant un coup de bois et des étincelles. Le clic gauche tout contre la roue marche encore (zones du datapack) : à retirer, avec leur
  test `test_souffles_roues.py`, à la prochaine reconstruction.

## Le Séraphin devient un mini-boss (4/12)

Choix de Luca (4/12) : le Séraphin n'est plus le boss final de la Tour ; le boss final sera modélisé plus tard (Blockbench).

- **Même arène, même Siège, plus court** : 3 plongeons réussis par moitié de sa vie, 6 en tout (au lieu de 10). C'est le réglage
  `seraphinPlongeonsParPhase` de `mod/env/config/donjon-common.toml` ; mod et datapack inchangés. Il ne vaut que pour un Séraphin invoqué
  avec `Perche`, donc la Tour seule.
- **Points de vie** : inchangés. Au Siège chaque plongeon retire une part fixe de la vie, leur nombre ne change pas la durée du combat.
- **La Tempête est abandonnée** pour le Séraphin ; les deux roues du bassin restent sans usage.
- **Le Grand Saut reste la sortie** tant que le boss final n'existe pas.
- **Pas essayé en jeu** : un plongeon demande un vrai joueur.

## Le Séraphin prend l'Aire (4/12)

Choix de Luca (4/12, « Oui, remplace-la ») : le Séraphin tient la place de la Bourrasque dans l'Aire de l'étage 3. La Bourrasque est
retirée (vent, bassin, phases) ; le sommet reste vide jusqu'au boss final.

- **La paravoile est à l'entrée de l'Aire** (coffre à droite en arrivant) : le Séraphin ne se touche qu'en plongeant. Le coffre du nid, au
  Sanctuaire, reste en place mais vide (contenu à décider par Luca).
- **Les mâts passent de 10 à 12** : mêmes hauteurs relatives qu'à la Couronne, le plongeon passe depuis les quatre.
- **Une limite dans le mod** (`donjon` 4.17.0) : son vol se règle sur le joueur et sortait de l'Aire (la ceinture, le couloir, et la roche
  de la Couronne qui surplombe le sud-est à partir de y 88). Invoqué avec `Arene:[cx, cz, rayon, plafond]`, il reste dans ce cylindre
  (rayon 13, 17 au-dessus du sol). Sans `Arene`, rien ne change.
- **Après la victoire** : herse de sortie, trois coffres, Sanctuaire. La Couronne ouvre directement le Grand Saut.
- **Ce que la paravoile seule ouvrait** : l'aile A et le levier du Grand Souffle (sur la corniche du Puits) demandent maintenant le
  Séraphin vaincu ; sans cela on montait la Tour sans le combattre. La Fosse de l'aile B reste faisable avant lui avec la paravoile et la
  Cape, en redescendant par la corniche des soufflets : non fermé.
- **Pas essayé en jeu** : le combat dans l'Aire.
- **L'armure compte contre lui** (`donjon` 4.18.0, choix de Luca après l'avoir joué : mort en 2 coups en netherite complète). Ses coups ont
  leur propre type de dégâts (`donjon:seraphin`, jamais mis à l'échelle de la difficulté) au lieu de « magic », qui ignore l'armure. Chiffres
  inchangés ; en netherite complète sans enchantement : rayon environ 4,4, coup d'aile 2,8, plume 1,8. Sans armure, rien ne change. Vaut pour
  tout Séraphin, ancien donjon céleste compris.
- **Le rayon s'esquive** (`donjon` 4.19.0, « Oui, fige-la ») : il suit sa cible, puis le point visé se fige 10 ticks (0,5 s) avant le tir
  (réglage `seraphinRayonFige`, 0 = comme avant). Un point et non une direction : le boss vole pendant la charge, le rayon part de son œil
  vers ce point. Marcher de côté suffit ; immobile, on est touché. Pas essayé en jeu.
- **Il se touche à l'épée** (`donjon` 4.20.0, Luca : « il est trop dans les airs », puis « Chaque coup compte »). Après son rayon il descend
  (25 ticks au plus) se poser à 4,5 blocs du joueur, du côté d'où il venait, et ne bouge plus tant que l'œil est ouvert (environ 5 s au sol) ;
  puis il remonte, et son coup d'aile pousse qui reste collé. Tout coup porté à la main sur l'œil ouvert retire ses vrais dégâts, du sol
  comme en plongeant ; œil fermé, ou flèche, rien (bruit de bouclier). Le réglage `seraphinPlongeonsParPhase` et sa « part fixe » par
  plongeon disparaissent : la durée du combat dépend de l'arme (environ 5 descentes avec une épée en netherite sans enchantement). Mod seul :
  la Tour n'est pas reposée. Le sous-titre de l'entrée (« Son œil ne craint que les coups venus du ciel ») et l'objectif restent faux jusqu'à la
  prochaine reconstruction. Pas essayé en jeu, dont la portée sous Better Combat.
- **La Roue Maîtresse se passe au clic droit** (`donjon` 4.20.0, Luca : « celui la aussi doit s'activer avec un clic droit » ; remplace
  « Garde la Cape »). Son clic arrivait déjà au serveur, mais les freins tenant, le datapack la remettait aussitôt à l'arrêt ; et viser le
  frein du haut, devant son cœur, perdait le clic. Désormais un premier clic droit sur la roue brise les planches `donjon:cassable` qui la
  touchent, sans la lancer (« Les freins ont cédé »), et le suivant la lance. La Cape marche toujours. Mod seul. Le clic à la souris n'est pas
  testable sans joueur.
- **Son dessin ne s'enfonce plus** (`donjon` 4.21.0, « Avec les attaques », après ses idées sur le Séraphin). Il était centré sur ses pieds :
  la moitié sous la surface une fois posé. L'œil est maintenant au milieu de sa boîte (le rayon et les plumes en partent) ; posé, il flotte
  0,9 au-dessus du sol, les ailes du bas repliées. Sur le bassin il se pose sur l'eau (en 4.20.0 il allait au fond, hors d'atteinte).
- **Le coup d'aile se voit venir** : 1 s (réglage `seraphinBalayagePrevient`, 20 ticks, 0 = comme avant) ailes levées, teinte orangée qui
  pulse, bruit de brise qui se charge et cercle de nuages à la portée du coup ; sortir du cercle l'évite. Une demi-seconde, d'abord proposée,
  ne laissait pas le temps d'en sortir. Il n'en prépare pas pendant son plongeon.
- **Fenêtre après le plongeon** (la Tour seulement, avec `Perche`) : le plongeon s'arrête au choc, puis, touché ou raté, il se pose près de
  sa cible, œil ouvert, environ 2 s au sol (réglage `seraphinSonne`, 40 ticks, 0 = comme avant). Mod seul : la Tour n'est pas reposée.
- **Pas vu en jeu** (4.21.0) : le dessin posé (mesuré avec le vrai modèle, hors du jeu), la teinte, les particules, les sons.
- **La fenêtre se mérite** (`donjon` 4.22.0). Luca, après la 4.21.0 : « il n'attaque pas assez », « il suffit d'attendre qu'il descende ».
  Journal de son combat : environ 50 s, dont 22 s posé sans attaquer. Choix « B : à mériter », dans la Tour seulement (avec `Perche`) :
  pauses entre attaques de 90 à 45 ticks (30 en phase 2), coup d'aile toutes les 60 ; le rayon ne le fait plus descendre (œil refermé au tir) ;
  il plonge toutes les 11 à 14 s : un cercle de 3 blocs de rayon suit la cible 1,5 s (blanc), se fige (rouge, `seraphinPlongeonFige`
  10 ticks) puis il fond dessus. Dedans : touché, pas de fenêtre. Dehors : il s'écrase à la marque, œil ouvert (`seraphinSonne` 70 au lieu
  de 40). Un sous-titre le dit jusqu'à la première réussite. Il ne plonge pas sur qui est à plus de 15,5 blocs du centre : son cercle ne
  pourrait pas le couvrir. Un rayon pouvait couper le plongeon (deux fenêtres collées) : plus rien ne le coupe. 300 PV inchangés.
- Cela remplace la pose après le rayon (4.20.0, à 4,5 blocs du joueur) et la fenêtre après tout plongeon (4.21.0).
- **Pas vu en jeu** (4.22.0) : la difficulté (les essais prouvent les mécanismes, pas qu'elle est juste), le cercle, les sous-titres, les sons.
- **Retours sur la 4.22.0** (`donjon` 4.23.0). Luca : « interminable », « il s'est soigné », « c'est un mini-boss », « l'arc ne lui fait pas
  de dégâts, on aura accès à de la magie, il faut qu'il prenne les dégâts de tout ce qui peut en faire ».
  - *Soin* : c'était le redémarrage du datapack (10 s sans personne dans l'Aire : Séraphin retiré puis réinvoqué à pleine vie). Cause
    déduite du journal (phase 2 puis phase 1 après un passage en créatif), les positions n'y sont pas. Le redémarrage est retiré : une fois
    venu, il reste tel qu'il est jusqu'à sa mort ou la remise à zéro.
  - *Dégâts* (avec `Perche`) : la porte « arme en main seulement » est retirée, et le feu et la lave le blessent aussi. Ailes fermées il n'en
    prend que 30 % (`seraphinAilesFermees`, la règle de l'ancien donjon ; 1.0 = tout, tout le temps), tout sur l'œil ouvert. L'étouffement
    dans un mât, la noyade et l'écrasement entre créatures ne comptent pas.
  - *Durée* : 150 PV au lieu de 300, écrits dans l'invocation du datapack (`VIE`) ; la config `seraphinVie` ne sert plus qu'à l'ancien donjon.
  - *Textes* : le sous-titre d'arrivée « Son œil ne craint que les coups venus du ciel », devenu faux, est réécrit.
- **Validé** (4.23.0, joué par Luca le 5/12) : « le combat est bien, on laisse comme ça ». Son journal : environ 1 min 40 jusqu'au début
  de la phase 2 puis sa mort ; la victoire n'y est pas.
- **Pas vu en jeu** (4.23.0) : les sorts des mods de magie (essayés avec la magie du jeu seulement). Connu, lu dans le code : quand il brûle,
  aucune flamme ne s'affiche sur lui (il perd bien de la vie).
- **La paravoile s'obtient après le mini-boss** (5/12, Luca : « la paravoile s'obtient après le mini boss », « enlever le coffre que tu
  m'as mis avec ») : le coffre de l'entrée de l'Aire est retiré. À la victoire elle est posée dans le coffre du Nid, au Sanctuaire, comme
  avant la 4.17.0, sans la cinématique qui accompagnait la prise. Objectifs : « vaincs-le », « un coffre y attend », « Ouvre le coffre du
  Nid », puis « lance-toi ». Remplace la première puce de cette section ; la Fosse de l'aile B ne se fait plus avant lui.
  - Le combat validé avait été joué paravoile en main : sans elle, plus de plongeon depuis les mâts. Restent l'arc, et l'épée quand il est
    au sol. Aucun réglage du combat n'a changé.
  - Données seulement (pas de nouveau jar) : la Tour se repose et la progression repart de zéro. Un joueur qui portait la paravoile au dos
    la perd à son arrivée (le `clear` de l'équipement de départ atteint les cases d'Accessories).
  - Essayé sur le serveur local : ancienne place vide, coffre du Nid vide avant et pendant le combat, paravoile dedans à la victoire, vide
    après la remise à zéro. **Pas vu en jeu** : la prise par un joueur et la suite des objectifs.

## Le Roc des Souffles, étape 1 (donjon 4.24.0, 5/12)

Le boss final, choisi par Luca le 5/12 (allure A « trois pennes ») : dossier `souffles_roc_conception.md`, plan `souffles_roc_plan.md`.

- **Le Roc** : entité en plusieurs pièces (modèle Blockbench `atelier/modeles/roc/roc.bbmodel`), 18 blocs d'envergure. Tout ce qui fait
  des dégâts le blesse à 100 %. Il a 200 PV, écrits dans l'invocation, et une laisse de 22,4 blocs sous un plafond au sol + 16.
- **La chasse (phase 1)** : il tourne, puis il pique (ombre qui suit puis se fige), lance une rafale (cône qui repousse) ou cinq plumes.
  Toutes les quatre ou cinq attaques, il va se percher sur le mât le plus loin de sa cible : battements qui repoussent, une plume sur qui
  reste au sol. Trois coups au perchoir le font partir, et il projette celui qui l'a frappé. Sans cible, il attend perché, sans se soigner.
- **Les hunes** : une plateforme sous l'ancrage de chaque mât, où le grappin dépose le joueur pour frapper le Roc perché. *Écart* : rondes,
  de 5 blocs de large, au lieu du carré de 5 × 5 du dossier : les coins carrés cachaient l'ancrage depuis le sol jusqu'à 13,5 blocs du mât
  en diagonale.
- **Le combat** : entrer sur la Couronne invoque le Roc et lance sa scène. Le Grand Saut ne s'ouvre plus qu'à sa mort (tag
  `donjon:roc_mort`), avec six coffres (vides). La remise à zéro le retire, même en plein combat, sans que cela compte pour une victoire.
  *Écart* : la caméra de la scène ne tourne pas (comme toutes celles de la Tour). Elle cadre à la fois le centre et le mât où il se pose.
- **Jar** : `atelier/exports/donjon-4.24.0.jar`. La ligne de `mod/env/mods.txt` reste sur 4.23.1 jusqu'au mot de Luca.
- **Essayé sur une copie de son monde** (serveur local, sans joueur) :
  - pose identique au plan, 0 écart ;
  - la Couronne atteinte invoque le Roc (200 PV, laisse, mâts), qui se pose au perchoir que la scène cadre ;
  - sa mort donne la victoire, l'ouverture du bord et les six coffres ;
  - la remise à zéro en plein combat repart de zéro ;
  - journal sans erreur du donjon.
- **Pas vu en jeu** : le rendu et les animations, les sons et les particules, la lisibilité des attaques, le grappin vers la hune, la
  durée et la difficulté du combat.
- **Plus tard** : l'étape 2 (il enlève un joueur au-dessus du vide) et l'étape 3 (la tempête), planifiées après l'essai de Luca.

## Parvis éclairé, Séraphin école du plongeon, trombe du Roc (donjon 4.25.0, 9/12)

Luca a fini la Tour le 8/12 avec le Roc 4.24.0 (« combat impeccable »). Fiche `souffles_v425_conception.md`, plan `souffles_v425_plan.md`.

- **Le Parvis** : la Couronne lui cachait le ciel. Une lumière invisible (`minecraft:light` 15) dans chaque case où l'on marche, le point
  d'arrivée excepté (de l'air pur, éclairé à 14 par ses voisines).
- **Le Séraphin de la Tour** : pas de rayon en phase 1, un seul en phase 2, tous les coups comptent en entier, 120 PV, 5 s au sol quand
  son plongeon rate (clé `seraphinSonneDuree`, qui remplace `seraphinSonne`). Hors de la Tour, rien ne change.
- **La trombe du Roc** : voir `souffles_roc_conception.md`, section « La trombe ». *Écart* : la Tour coupe les chutes
  (`gamerule fallDamage false`), donc la trombe inflige elle-même les dégâts de sa chute (type `donjon:trombe`, classe `RocTrombe`).
- **Jar** : `atelier/exports/donjon-4.25.0.jar`, et la ligne de `mod/env/mods.txt` de la branche passe à 4.25.0.
- **Vérifié** : JUnit ; les 39 GameTests (dont la trombe : 27 blocs, 23 de dégâts en retombant, 0 pour un témoin sans trombe) ; la
  suite Python.
- **Essayé sur une copie de son monde** (serveur local, sans joueur, 9/12) :
  - deux retouches nouvelles capturées (un parterre, un bloc ôté) ;
  - pose identique au plan, 0 écart ;
  - les lumières du Parvis en place, l'arrivée vide, encore après une remise à zéro ;
  - le Séraphin invoqué avec 120 PV.
- **La paravoile** ne s'ouvre que tenue en main ou portée au dos : le sous-titre de la trombe le dit.
- **Après l'installation (9/12, demande de Luca)** : deux fois plus de monstres à chaque place qui en invoquait déjà (squelettes,
  brises, noyés, fantômes ; pas les boss), dans `souffles_monstres.py`. Les squelettes portent un arc incassable : invoqués avec des
  données, le jeu ne leur en donnait pas et ils tapaient à la main. Essai jetable en jeu : armé, il recule à 7 blocs et tire ; l'ancien
  venait au contact sans tirer. Le datapack seul change (pas le jar), mais sa version change : l'installer repose la Tour.
- **Pas vu en jeu** : la lecture du cercle, le geste d'ouvrir la paravoile dans la montée, la nouvelle difficulté du Séraphin.

## Pour l'agent qui construit

`atelier/scripts/donjon_souffles.py` et `souffles_*.py`, `verif_souffles.py`, tests `atelier/tests/test_souffles.py`, sources
Blockbench dans `atelier/modeles/souffles/` (copiées du dossier, qui n'est pas commité ; ne pas relancer son `blocs.py`). Monde mis à
jour par un numéro de version de pose lu au chargement ; `capture_retouches_souffles.py` avant toute nouvelle pose, jeu fermé. Jamais
recréer ni renommer un monde de Luca ; lui demander de fermer le jeu avant de toucher au jar ou à un monde. Client d'essai :
`mod/run/client` de ce worktree (le serveur d'essai demande `allow-flight=true` et le JDK 21).
