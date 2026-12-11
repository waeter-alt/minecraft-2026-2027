# Donjon de la Station : refonte du décor, des monstres et des cinématiques (conception)

Rédigé le 10/12/2026 à la demande de Luca. Worktree `Worktrees Minecraft\wt-station-decor`, branche `feature/station-decor` (depuis `origin/main` `da0b788c`). Rien poussé, pas de PR sans l'accord de Luca.

## Pourquoi

Luca a joué le donjon 2. Le chemin lui va, mais le lieu ne fait pas assez « station de pompage » ni « piscine » : le décor est surtout fait de blocs de Minecraft et de Create. Les monstres n'ont pas de sens : il y a des zombies et un squelette sans arc dans une piscine. Il veut le même traitement que le donjon 3 : de nouveaux blocs faits avec Blockbench, des monstres en rapport avec le lieu, et des cinématiques qui font comprendre seules quoi faire et où aller.

## Ce qu'on fait

1. **Le décor de chaque salle est refait** : une vraie piscine pour le Hall et le Vestiaire, une vraie station de pompage pour la suite (tuyauteries, cuves, machines, cadrans, passerelles de service).
2. **De nouveaux blocs** du mod `donjon`, modèles et textures faits avec Blockbench (`.bbmodel` dans `atelier/modeles/station/`, exports dans `atelier/donjon/arene/src/main/resources/assets/donjon/`).
3. **Les monstres changent (choix C de Luca)** : des monstres d'eau de Minecraft (noyés, gardiens) là où ils ont du sens, et **2 ou 3 nouveaux monstres à nous** (Blockbench + code Java) là où Minecraft n'a rien qui colle, surtout dans les zones sèches. Plus aucun zombie ni squelette. Le Scaphandrier rouillé et le Léviathan restent.
4. **Les cinématiques sont revues** : aucun texte qui explique (ni titre, ni sous-titre, ni barre d'action). Chaque étape a sa scène, qui montre où aller et quoi faire.

## Ce qu'on ne fait pas

- **On garde le chemin et les énigmes tels quels** : volants du Hall, cape au Vestiaire, Drain, mise en eau puis baisse de la Cuve, secteurs A, B et C et leurs mécanismes, Cheminée, Poste, bonde, Réservoir, Léviathan, Exutoire. Pas de salle ajoutée ou déplacée, aucune énigme changée. Les distances que le grappin et la nage demandent restent les mêmes.
- Le monde de Luca n'est ni recréé ni renommé.
- NeoForge reste en 21.1.216.

## Ce qui serait un échec, même si ça marche

- Un panneau, un texte ou une ligne de chat qui donne la solution, ou des points cardinaux.
- Un banc d'essai : téléportations, vitrine de blocs, kit donné. Chaque étape livrée se joue depuis l'entrée.
- Des retouches de Luca perdues.
- Un jar installé qui n'a pas un bloc présent dans un monde (le bloc devient de l'air) : voir « Version du mod ».
- Un bloc qui gêne le passage (un décor qui bouche une échelle, un ancrage, un trou de nage).

## Comment on le construit (choix de Luca : approche 1)

| Approche | Pour | Contre |
|---|---|---|
| **1. Dossier puis zone par zone (choisie)** | Luca voit les blocs, les monstres et les scènes en images avant qu'ils existent ; il peut corriger ou arrêter entre deux zones | On commence plus lentement |
| 2. Zone par zone sans dossier | On commence vite | Luca découvre tout en jeu ; un bloc refusé coûte plus cher à refaire qu'une image |
| 3. Tout d'un coup | Une seule installation | Rien à voir pendant longtemps ; une erreur de goût touche tout le donjon |

### Étape 0 : le dossier (PDF)

Sur le modèle de celui de la Tour des Souffles (`atelier/docs/donjon_3/tour_des_souffles/` : `build_dossier.py`, `blocs.py`, `rendu.py`, `apercus/`). Il va dans `atelier/docs/donjon_station/refonte/`. Il contient :

- pour chaque zone : le décor prévu (ce qui change, en mots et en images), avec une capture de l'état actuel à côté ;
- **la liste des nouveaux blocs**, avec l'aperçu de chacun (rendu du `.bbmodel`) ;
- **les nouveaux monstres** : apparence (aperçu Blockbench), où ils apparaissent, comment ils se battent, en quelques lignes ;
- **la scène de chaque cinématique** : de quoi elle part, ce que la caméra montre, ce que le joueur doit en comprendre ;
- la liste de tout ce qui est retiré (textes, panneaux, monstres).

Luca le lit et corrige. Rien n'est construit dans le jeu avant son accord sur le dossier.

### Étapes 1 à 6 : une zone à la fois

1. Le Hall des Bassins et le Vestiaire (avec l'embuscade du bassin de 50 m).
2. La Grande Cuve, sa Coursive et le Drain.
3. Le secteur A, la Filtration.
4. Le secteur B, la Chaufferie (les blazes de la halle haute sont remplacés).
5. Le secteur C, les Turbines.
6. La Cheminée, le Poste, le Réservoir et l'Exutoire.

Chaque étape : construite, vérifiée hors jeu, installée dans le monde de Luca avec son accord (jeu fermé), jouable depuis l'entrée. Il peut arrêter, réordonner ou changer d'avis entre deux étapes.

## Les monstres (à préciser dans le dossier)

Pistes données à Luca (il en a vu les exemples avec le choix C) :

| Zone | Aujourd'hui | Piste |
|---|---|---|
| Hall (sec), embuscade du bassin de 50 m | 6 zombies, 2 squelettes | **Un ancien baigneur noyé** (nouveau) : bonnet, maillot, peau gonflée ; marche au sec et nage |
| Secteur A, salle des lits et salle de la pompe | gardiens et noyés | gardiens, noyés, et **une anguille des tuyaux** (nouveau) qui sort des conduites |
| Secteur B, halle haute (sèche) | 3 blazes | **Un crabe de rouille** (nouveau ; choisi par Luca le 10/12, plutôt qu'un esprit de vapeur) |
| Secteur B, chaudières (noyées) | noyés | noyés |
| Secteur C | noyés et gardiens en vagues (étages 1 et 3), le Scaphandrier rouillé à l'étage 2 (refait le 25/11) | inchangé |
| Réservoir | Léviathan | inchangé |

Les nouveaux monstres suivent le modèle du Scaphandrier rouillé et du Rôdeur (`Scaphandrier*.java`, `Rodeur*.java` dans `atelier/donjon/arene/src/main/java/fr/atelier/grappin/` : géométrie, squelette, animations, rendu, logique). Il en faut 2 ou 3, pas plus.

## Les cinématiques

- **Aujourd'hui** : deux scènes du premier acte (le Sas, la mise en eau), puis les pompes, la vanne D, la bonde, le boss et la sortie (`station_cine.py`, `donjon_station.py`, `station_logique.py`). Elles affichent des titres et des barres d'action (« Va au fond de la Cuve », « La pompe tourne : la Cuve baisse… », « Niveau MÉDIAN », « Le Léviathan »…).
- **Après** : plus aucun de ces textes. La caméra montre ce qui vient de s'ouvrir et le chemin pour y aller. Il y a une scène de plus aux étapes qui n'en ont pas mais qui en ont besoin, par exemple au début, pour montrer les trois volants du Hall.
- **Caméra** : un `item_display` (`suspendu_cine.AFFICHAGE`), comme dans le donjon 3. Le porte-armure se voit pour un spectateur qui a Shoulder Surfing, et la Station l'utilise encore.
- Modèle à suivre : `atelier/scripts/souffles_scenes.py` (une scène par étape).

## Retirer aussi les textes de guidage (décidé par Luca : « Oui, tout retirer »)

On retire la barre « Station : pompes n/3 », l'objectif écrit toutes les 2 s en barre d'action, et tous les panneaux : Hall, Vestiaire, Sas, volants, bouches A, B, C, repères HAUT, MÉDIAN, BAS. On le fait zone par zone, en même temps que les cinématiques.

Ce sont donc les scènes qui guident partout. Il en faut une à chaque étape qui ouvre quelque chose ou envoie ailleurs : les trois volants au départ, la cape, la mise en eau, les bouches qui s'ouvrent, chaque baisse de la Cuve, la vanne D, la bonde, le boss, la sortie. **La scène de l'étape en cours se rejoue à qui reste bloqué 3 minutes**, comme dans le donjon 3 (choix de Claude, que Luca avait pris pour le donjon 3).

## Contraintes de travail

- **Les retouches de Luca** : avant chaque installation, jeu fermé, `atelier/scripts/capture_retouches_station.py`. Le générateur repose les retouches en dernier, par-dessus le nouveau décor. Une retouche qui tombe dans une zone refaite (un ancien bloc gardé là où le décor change) se signale à Luca, qui décide ; on ne la jette jamais en silence. Les coordonnées ne bougent pas, puisque le chemin est gardé.
- **Sauvegarder le monde** dans `mod/run/client/sauvegardes/` avant de le modifier, et demander de fermer le jeu avant de toucher au jar ou au monde. Un seul client de test.
- **Contrôle avant d'installer** : la pose sur une copie du monde de Luca doit donner 0 écart. Ce sont les mêmes pièges que pour le donjon 3 : l'eau qui coule pendant la pose, une porte qui ne se repose que si l'on retire d'abord ses deux moitiés.
- **Version du mod** : chaque nouveau bloc ou monstre veut dire un nouveau jar `donjon`. La conversation « Donjon 1 : cloches de retour et mort par chute » ajoute en ce moment un bloc au même mod (4.26.0 aujourd'hui). Avant de construire ou d'installer un jar, on se met d'accord avec elle sur les numéros de version, et le jar installé contient les blocs des deux. Client et serveur ont le même jar. `mod/env/mods.txt` ne change qu'à l'installation. Le pack du launcher (`launcher/pack/`) ne change qu'avec l'accord de Duncan.
- **Tests existants à garder verts** : `atelier/tests/test_station.py`, `verif_station.py`, `verif_station_suite.py` (passages, lumière, portes). Un décor qui bouche un passage doit faire échouer `verif_station*`.
- **Ce qui ne se vérifie qu'en jeu** : le rendu des blocs (en main, posé, de près), les monstres, les scènes. Luca joue chaque étape ; je ne dis pas « fini » sur un build qui passe.

## Réponses aux questions de la relecture

- **Point de départ du générateur** : `origin/main`. Vérifié le 10/12 : les fonctions et les huit structures du monde de Luca sont identiques à `main` (même contenu NBT). Aucune autre branche n'a de travail sur la Station absent de `main`.
- **Jusqu'où va le décor (choix de Claude)** : on peut changer les matériaux des murs, des sols et des plafonds, et habiller les salles. Le volume des salles ne change pas : ni hauteurs, ni emprises, ni ouvertures. Le décor reste hors des passages, des échelles, des ancrages et des trous de nage. On évite ainsi qu'une grande part des retouches tombe dans du décor refait.
- **Où on installe (choix de Claude)** : seulement le Client de test de Luca (`mod/run/client`), et le serveur de test (`mod/run/server`) s'il faut le même jar. Pas le serveur de playtest ni le pack du launcher sans l'accord de Duncan. On ouvre une PR seulement si Luca la demande.
- **Accord du jar avec le donjon 1 (choix de Claude)** : avant de construire un jar à installer, on envoie un message à la conversation du donjon 1 (`local_a1f236e3-332b-4b2c-98c1-2fbe2ac8622e`) pour connaître sa branche et son numéro de version. On prend ensuite le numéro mineur suivant. Le jar installé se construit depuis une branche qui contient les deux travaux (fusion locale de sa branche dans `feature/station-decor`, sans force-push). On vérifie que le jar contient bien ses blocs avant de l'installer. Si elle n'a encore rien installé, on s'entend sur qui installe en premier.
- **État au 10/12 au soir (message de la conversation du donjon 1)** : `donjon` 4.27.0 est pris. Il contient le nouveau bloc `cloche_racine`, vient de la branche locale `feature/donjon1-retours` (worktree `wt-donjon-retours`) et est installé dans le client de test. Le premier jar de la Station sera au plus tôt 4.28.0, construit depuis une branche qui contient `feature/donjon1-retours`.

## Laissé au constructeur

La liste exacte des blocs et leurs textures, le détail du décor salle par salle, les statistiques et le comportement des monstres, le cadrage des scènes, le découpage du code et le numéro de chaque version du jar (dans l'accord avec la conversation du donjon 1). Le dossier de l'étape 0 fixe tout ça, et Luca le valide.

## Choix de Luca sur le dossier (10/12)

- Crabe de rouille pour la halle haute (pas d’esprit de vapeur).
- Les 15 blocs du dossier gardés tels quels.
- Chrono des valves du secteur C : on garde la barre, sans mots.
- Messages du Léviathan « La perle est exposée ! » et « Le Léviathan se déchaîne ! » retirés (Java, nouvelle version du mod) ; sa barre de vie reste.
