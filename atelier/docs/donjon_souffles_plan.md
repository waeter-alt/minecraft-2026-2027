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
- Le mod passerait en 4.11.0 (numéro libre : 4.10.1 et 4.9.1 sont pris). La PR 132 (paravoile à la déconnexion,
  `fix/paravoile-deconnexion`) change aussi `ParavoileClient.java`, mais pas le calcul du vol : la branche fusionnée en second
  refait version, `mod/env/mods.txt` et jar.
- La place des nouveaux blocs dans le mod `donjon` est à valider par Duncan : ajout provisoire, dit dans la PR.

## État de l'étape 1 (1/12/2026)

**Construite et vue en jeu** (client d'essai du mod seul, piloté automatiquement, mod `donjon` 4.11.0) : le monde s'ouvre et se
pose seul, l'équipement est donné, les 9 vols du Puits réussissent (le Petit Souffle, et les 4 courants du Grand Souffle sans
toucher Avancer puis Avancer tenu), le rattrapage d'une chute et un bouton du pupitre marchent. Un serveur d'essai a posé les
78 000 blocs à l'identique, et un monde déjà joué se repose quand le générateur change.

**Pas essayé** : un joueur humain ; les trois essais (ancrage en plein vol, vide à lâcher, bond de la Citerne) ; le pack complet
(caméra à l'épaule) ; le multijoueur ; les sons ; les performances sur un PC moins puissant. Les `.bbmodel` sont écrits par script,
jamais ouverts dans Blockbench. L'escalier blanc de la vitrine est grossier.

**Écarts au dossier** : plateforme de l'étage 2 à 54 (56) et balcon de l'étage 3 à 66 (68), pour des courants de 24 blocs au plus
et 12 blocs de descente au premier envol ; haut de chaque courant 6 blocs au-dessus du perchoir visé (4) ; grosses racines au bord
des courants 1 et 3 ; corniche du levier déplacée ; balcons avancés jusqu'à 11 blocs du centre. Le troisième vol du Grand Souffle
prend 8,4 s sur les 10 s de jauge : le plus juste.

**Ouvrir le monde** : `Lancer la Tour des Souffles.bat` à la racine de ce worktree (fichier local), puis Solo, « Tour des
Souffles ». Après une modification : `atelier/scripts/capture_retouches_souffles.py` (jeu fermé), puis `donjon_souffles.py
--retouches-capturees` (le générateur refuse un monde déjà ouvert sans cette option). Avec tous les mods, un serveur sans joueur
a posé le monde à l'identique le 1/12 (Interrègne y ajoute son bloc de Marché impérial tout au fond du vide).

## Pour l'agent qui construit

`atelier/scripts/donjon_souffles.py` et `souffles_*.py`, `verif_souffles_*.py`, tests `atelier/tests/test_souffles_*.py`, sources
Blockbench dans `atelier/modeles/souffles/` (copiées du dossier, qui n'est pas commité ; ne pas relancer son `blocs.py`). Monde mis à
jour par un numéro de version de pose lu au chargement ; `capture_retouches_souffles.py` avant toute nouvelle pose, jeu fermé. Jamais
recréer ni renommer un monde de Luca ; lui demander de fermer le jeu avant de toucher au jar ou à un monde. Client d'essai :
`mod/run/client` de ce worktree (le serveur d'essai demande `allow-flight=true` et le JDK 21).
