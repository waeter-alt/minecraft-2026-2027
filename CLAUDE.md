# Projet Kodistan / mod Interrègne — règles de travail

Ce fichier s'applique à tout le monde qui travaille sur ce repo avec Claude Code (ou un autre agent). Ni Duncan ni les autres contributeurs ne sont développeurs de formation — ces règles remplacent l'expérience qu'on n'a pas, donc on les suit à la lettre plutôt que d'improviser.

Contexte : mod NeoForge custom (`mod/`) pour un serveur Minecraft communautaire annuel (Kodistan), construit par-dessus MineColonies/Structurize. Le reste du repo (`docs/`, `launcher/`, `art/`) accompagne le même projet.

## Règle n°1 — jamais de push direct sur `main`

- Toujours travailler sur une branche dédiée : `git checkout -b feature/nom-court` (ou `fix/...`).
- Push la branche, ouvre une Pull Request vers `main` sur GitHub.
- **Duncan délègue GitHub à Claude** (le manager et ses sessions, décision du 2026-12-23) : Claude ouvre et fusionne lui-même les PR vers `main` (`gh pr merge`, `--admin` si besoin), une fois passés le build complet, les GameTests ×3 et `checkEnv` sans `PROBLÈME`.
- Un contributeur humain (Luca…) ouvre toujours une PR et ne fusionne jamais lui-même : c'est Claude ou Duncan qui la fusionne.
- Jamais de `git push --force` sur une branche partagée, jamais de réécriture de l'historique de `main`, jamais de `--no-verify`.
- Une PR = un sujet. Ne mélange pas un fix et une feature dans la même PR.

## Avant de coder quoi que ce soit

- Si la tâche touche des internals MineColonies/Structurize, des mixins, ou une zone du code que tu ne connais pas encore : fais d'abord un passage d'exploration (lecture, pas d'écriture), et si un choix d'architecture a des conséquences durables, demande confirmation à Duncan avant de partir sur l'implémentation. C'est le genre de zone qui casse silencieusement et coûte cher à déboguer après coup.
- Ne touche pas à `neo_version` dans `mod/gradle.properties` — cette version de NeoForge (**21.1.268**, montée par Duncan le 2026-12-15, auparavant 21.1.216) est figée pour tout le projet. Seul Duncan décide d'une nouvelle montée, toujours dans Minecraft 1.21.1. Si une dépendance tierce ne colle pas avec cette version, c'est elle qu'on downgrade/adapte, jamais NeoForge qu'on monte.
- **Tout développement fait pour ce projet (mod, outils, sandbox type `atelier/`) doit cibler la version de NeoForge figée dans `mod/gradle.properties`** — pas une autre version installée localement par un contributeur. Aucune exception, aucun "pour l'instant" : si une PR arrive sur une version différente, elle n'est pas mergeable telle quelle, il faut la refaire sur la bonne version avant.

## Build & test (depuis `mod/`, en Git Bash — pas PowerShell pour les commandes Gradle)

- Outils de test (JUnit, GameTests, captures UiShot, scénarios de colonie) : mode d'emploi dans `mod/docs/outils-de-test.md`.
- Build : `./gradlew build --console=plain -q`
  - Ferme le client Minecraft avant de builder : Gradle ne peut pas réécrire les classes si le jeu tient les fichiers ouverts (verrou Windows).
- Serveur de test : `./gradlew runServer`
- Client de test : `./gradlew runClient`
- "Build qui passe" n'est pas "la feature marche" : si le changement touche à du gameplay ou de l'UI, teste-le réellement en jeu (ou demande à quelqu'un de le tester) avant de dire que c'est fait.
- **Un script ou outil de test ne doit jamais supposer un état local déjà en place** (dossier datapack monté à la main, save pré-existante, config locale) — sinon ça ne marche que chez son auteur et personne d'autre ne peut reproduire le test. Rencontré sur la PR #5 (`donjon_temple.py`) : le script n'écrivait la structure et les fonctions que si `datapacks/atelier/...` existait déjà dans la save visée, sans jamais le créer lui-même ; sur une save neuve, il échouait en silence, sans la moindre erreur. Deux solutions, au choix de l'auteur : le script crée lui-même tout ce qu'il lui faut (dossiers, `pack.mcmeta`), ou la PR fournit une save/datapack prêt à copier dans `mod/run/client/saves/`.

## Environnement partagé — le repo est la seule source de vérité

Tout ce qui sert à développer ou tester (mods installés, configs, options, mondes de test, outils) doit pouvoir être reconstruit **depuis un simple clone** par `./gradlew syncEnv`. Si une ressource n'existe que sur la machine de quelqu'un, c'est un bug à corriger dans la foulée, pas une surprise à découvrir plus tard. Détail technique : `mod/env.gradle` et le dossier `mod/env/`.

Exception voulue : le pack de l'annonceuse de l'arène (`interregne/annonceuse/`) est privé, construit par `./gradlew annonceusePrivee` depuis `atelier/arenePVP/sorted/`, jamais commité ; tout marche sans lui, et `checkEnv` ne le signale pas.

### Mettre à jour mon environnement (séquence pour l'agent)

À suivre dans l'ordre quand l'utilisateur demande de se mettre à jour / d'avoir le même environnement que Duncan, et après chaque `git pull` qui touche `mod/env/`, `launcher/pack/` ou `mod/build.gradle` :

1. **Repo présent ?** Sinon : `git clone https://github.com/waeter-alt/minecraft-2026-2027.git` puis se placer dedans. **JDK 21** requis (`java -version` doit dire 21) ; sinon `winget install EclipseAdoptium.Temurin.21.JDK`, puis rouvrir le terminal.
2. **Protéger le travail en cours** : `git status`. S'il y a des changements non commités, les commiter sur leur branche ou `git stash push -u -m "avant-synchro"` (jamais de `reset`/`clean`).
3. **Récupérer le code** : `git fetch origin`, puis `git checkout main && git pull --ff-only`. Si l'utilisateur travaille sur une branche : `git merge origin/main` dans cette branche.
4. **Synchroniser l'environnement** (Git Bash, depuis `mod/`, client Minecraft fermé) : `./gradlew syncEnv --console=plain`. Le premier passage télécharge les mods, les mondes de test et les musiques : compte plusieurs minutes. Les passages suivants sont instantanés.
5. **Vérifier** : `./gradlew checkEnv --console=plain` doit se terminer sans ligne `PROBLÈME`. Un `AVERTISSEMENT` se lit et se rapporte, il ne bloque pas.
6. **Compiler** : `./gradlew build --console=plain -q`.
7. **Rapporter** à l'utilisateur ce qui a été installé (lignes `+`, `-`, `↓`), les avertissements restants, et ce qui a échoué. Ne jamais dire « à jour » sans que les étapes 4 à 6 aient réussi.

Aucune étape ne demande à l'utilisateur de créer un monde, copier un fichier ou taper une commande : si une étape exige ça, c'est la séquence qui est cassée, pas l'utilisateur.

### Quand on ajoute une ressource (obligatoire, pour Duncan comme pour Luca, humain ou agent)

- **Nouveau mod tiers** : entrée `launcher/pack/mods/<slug>.pw.toml` (URL + hash, comme les autres) **et** une ligne `client <slug>` (ou `server`/`both`) dans `mod/env/mods.txt`. Mod ou jar versionné dans le repo : ligne `local:<chemin depuis la racine>`. Mod dont un GameTest a besoin : ligne `gametest <slug>` en plus (installée dans `run/gametest/mods` avant chaque `runGameTestServer`).
- **Réglage de config** qui compte pour les tests : `./gradlew captureConfig`, puis commit de `mod/env/config/`.
- **Nouveau morceau de musique** (cité impériale, colonies, mélange créatif, mini-jeux de la cité, arènes) : jamais dans le jar du mod ni dans git. `./gradlew publishMusique -Pfichier=<chemin.ogg> -Ppool=cite|colonie|creatif|minijeu|arene -Pnom=<nom>` (pool `minijeu` : `-Pnom` = le nom que le jeu demande, ex. `stand_de_tir`) l'envoie en release GitHub « env-musiques » et écrit sa méta (URL + hash) et son entrée de sons dans `launcher/pack/interregne/musiques/` ; commiter ce dossier, puis `launcher/scripts/refresh-index.ps1`. La commande écrit aussi la durée du morceau dans `mod/src/main/resources/data/interregne/musiques/durees.json`, à commiter avec (un mini-jeu cale sa partie dessus ; `./gradlew musiqueDurees` la recalcule, `checkEnv` signale un écart). Le mod active seul ce pack depuis `<dossier du jeu>/interregne/musiques/`, que `syncEnv` reconstruit. Détail : `mod/docs/musiques.md`.
- **Nouvelle version d'un de NOS mods déjà sur le serveur** (donjon, qui contient le Grappin…) : `./gradlew publishMod -Pfichier=<chemin du jar>` (version montée dans son `neoforge.mods.toml`, jamais une version déjà publiée). La release `<modId>-<version>` apparaît dans l'onglet Mods du panneau du serveur : « Mettre à jour » ouvre la PR du pack des joueurs, Duncan fusionne, puis « Installer sur le serveur ». Ne jamais poser le jar à la main sur le serveur : un serveur en avance sur le pack refuse tous les joueurs.
- **Nouveau monde de test** : `./gradlew publishSave -Psave="Nom du monde"` (client fermé ; demande `gh auth login` une fois), puis commit de `mod/env/saves.json`. Un monde ne va jamais dans git.
- **Nouveau shaderpack** : entrée `launcher/pack/shaderpacks/<slug>.pw.toml` (URL + hash, comme un mod) ; `syncEnv` le télécharge dans `run/client/shaderpacks/`. Le pack actif du client de test se règle dans `mod/env/config/iris.properties` (`shaderPack=<nom du zip>`), à commiter. Un shaderpack ne va jamais dans git. Ses réglages imposés aux joueurs vont à côté, dans `launcher/pack/shaderpacks/<nom du zip>.txt` (format écrit par Iris) : `syncEnv` le recopie dans le client de test, le pack l'installe chez les joueurs. Ne le changer que sur mesures (`ShaderBench`, voir `mod/docs/shader-solas.md`).
- **Touches du clavier** : `client/touches/ReglesTouches.java` dit ce qui reste sans touche (menus de réglages, de débogage, de shaders, rechargements), ce qui est déplacé et ce qui peut partager une touche ; le jeu l'applique une seule fois à chaque joueur, sans écraser une touche qu'il a changée. Après l'ajout ou la mise à jour d'un mod client (`checkEnv` le signale) : poser **tous** les mods de `launcher/pack/mods` dans `run/client/mods` (ceux qui ne sont que chez les joueurs compris), `./gradlew runClient -PreleveTouches` (réécrit `env/touches.tsv` et ferme le jeu), puis `./gradlew test --tests "*ReglesTouchesTest"` et commiter le relevé.
- **Toute nouvelle catégorie de ressource** (un outil à installer, un binaire, un dossier hors git…) : l'ajouter à `mod/env.gradle` **et** à cette section, dans la même PR. C'est ce qui évite d'y revenir à la main.
- **Aucun chemin absolu ni réglage propre à une machine** dans un fichier versionné (`gradle.properties`, `settings.json`…).
- **Avant de dire « prêt »**, d'ouvrir une PR ou de répondre à « c'est sur GitHub ? » : lancer `./gradlew checkEnv`. Un `PROBLÈME` bloque ; un `AVERTISSEMENT` se règle (commande ci-dessus) ou se justifie explicitement.

## Nouveaux items, blocs, entités — modèles et textures

- **Blockbench** est l'outil de référence pour tout nouveau modèle 3D, texture ou animation (item, bloc, entité). On ne devine pas un modèle JSON à la main : on le fait dans Blockbench, on l'exporte au format Java Block/Item (ou GeckoLib/entité si besoin) et on le range dans `mod/src/main/resources/assets/`.
- Blockbench ne fait que l'**apparence**. La logique (enregistrement, comportement, recettes) reste du code Java écrit à la main dans `mod/`, sur la version de NeoForge figée.
- **MCreator est exclu** : il génère son propre projet de mod avec sa propre version de NeoForge, ce qui casse la règle de la version figée et mélange du code généré avec le nôtre.
- Un fichier source `.bbmodel` va dans `art/` (pas dans `assets/`), pour pouvoir retoucher le modèle plus tard ; seul l'export va dans le mod.
- Un nouvel item/bloc avec modèle n'est "fini" qu'une fois vu en jeu (rendu en main, au sol, dans l'inventaire), pas seulement quand le build passe.

## Barre de progression (savvy-progress)

Au début de toute tâche de plusieurs étapes (même seuil que la liste de tâches), la session principale appelle `mcp__savvy-progress__progress` avec `title`, `total` et `done: 0`, `phase: "delegate"` (avec `"plan"`, la barre reste sans compteur) ; met `done` à jour à chaque étape finie ; appelle une dernière fois avec `finished: true`. Pas pour une question simple ni une commande unique. Un sous-agent n'appelle jamais `progress` : il utilise `mcp__savvy-progress__step`. Si l'outil n'est pas installé chez le contributeur, on continue sans (ce n'est pas bloquant).

## Pendant un build/test

- Tant qu'un build, un serveur ou un client de test tourne en arrière-plan, signale-le clairement (par ex. un fichier `.claude/testing.flag` + un indicateur dans le statusline) et retire le signal une fois terminé. Objectif : ne jamais dire "c'est prêt" alors que ça tourne encore.

## Git — hygiène générale

- Avant tout `git reset`/`checkout`/`clean` destructif sur un dossier qui a du travail non commité : vérifie `git status` d'abord, stash (`-u` pour les fichiers non suivis) ou commit ce qui s'y trouve.
- Commits : message court, explique le **pourquoi** plutôt que de reformuler le diff. En français, comme l'historique existant.
- Ne commit jamais de secrets, clés, ou fichiers de config locale (`.claude/` est ignoré par git, sauf `settings.json`, `statusline.sh` et `launch.json` qui sont partagés et ne contiennent aucun secret).

## Qui décide quoi

- **Duncan** : direction créative du projet, test final en jeu. Il garde le dernier mot sur `main`, mais délègue à Claude la gestion de GitHub (PR et fusions).
- **Claude** (le manager et ses sessions) : ouvre et fusionne les PR vers `main` après les tests (règle n°1).
- **Contributeurs humains** : implémentation sur les features réparties, PR systématique, jamais de merge solo même en cas d'urgence. Claude ou Duncan fusionne.

## Style de code

- Pas d'abstraction ou de refactor au-delà de ce que la tâche demande. Un bug fix n'a pas besoin de nettoyage autour.
- Pas de commentaires qui répètent ce que le code dit déjà ; un commentaire seulement si le POURQUOI n'est pas évident (contrainte cachée, contournement d'un bug précis, invariant subtil).
- Si tu introduis une incohérence ou un truc à moitié fini, dis-le explicitement plutôt que de livrer en silence.

## Textes dans les interfaces

Tout écran, HUD, carte de tuto ou infobulle, neuf ou retouché, suit `mod/docs/ui-textes.md`. Le joueur a déjà vu des centaines d'interfaces : on n'écrit pas ce qu'il sait ou découvre en jouant. Chaque texte passe deux questions : **sert-il la décision prise sur cet écran, maintenant ?** et **peut-on l'apprendre en le faisant, sans que ça coûte ?** On garde seulement si c'est oui puis non. Les repères (« PRIX »), les blocages avec leur remède, les touches cachées et les outils admin font exception : la doc les liste.

## Menus du jeu (FancyMenu)

L'écran titre et les menus s'habillent avec FancyMenu, pas avec un écran Java. Mode d'emploi complet : `mod/docs/fancymenu.md`. L'essentiel :
- un écran doit être listé dans `config/fancymenu/customizablemenus.txt`, sinon son layout est ignoré ;
- les layouts ne sont relus qu'au démarrage du client : relancer après chaque modif ;
- vérifier avec UiShot `screen=menu` ;
- toute modif se recopie dans `mod/env/config/fancymenu/` **et** `launcher/pack/config/fancymenu/`, puis `launcher/scripts/refresh-index.ps1`.

## Nouvelle hutte (bâtiment MineColonies à nous)

Toute nouvelle hutte suit la checklist `mod/docs/procedure-nouvelle-hutte.md` : blueprints des 5 niveaux **à la même taille** (`mod/tools/pad_blueprints.py`), fiche hutte commune (`HutBody`, jamais un écran à part), pose depuis le catalogue, fantôme niveau max des voisins (`/voisins`), tests en jeu. Chaque point vient d'un défaut déjà rencontré en playtest.
