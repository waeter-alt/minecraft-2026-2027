# Audit des mods du pack (point 3 et 4 du plan de la semaine)

Document de décision. **Rien n'a été retiré** : ni du pack (`launcher/pack/mods/`), ni de `mod/env/mods.txt`. Duncan tranche la liste finale (section « Décisions à prendre par Duncan »), ensuite seulement on exécute les retraits.

Date de l'audit : 2026-11-30. Base : `main` au commit `dde37ce`. Le pack déclare **67 fiches** `.pw.toml` (les 65 mods tiers + `interregne` + `donjon`, nos propres jars).

## Comment c'est établi

- Les 67 jars ont été retéléchargés depuis les URL des fiches (hash vérifié, tous conformes). Les deux mods CurseForge sans URL directe (Multi-Piston, TownTalk) l'ont été via le CDN CurseForge, hash vérifié aussi.
- **Dépendances déclarées** : lues dans le `META-INF/neoforge.mods.toml` de chaque jar (`required` / `optional`).
- **Dépendances réelles non déclarées** : recherche, dans le bytecode de chaque jar, des paquets des 66 autres (par exemple `net/spell_engine/api`). Une mention dans une classe de compatibilité facultative compte comme « souple ».
- **Usage par notre propre mod** : recherche dans `mod/src` des identifiants `create:`, `sophisticatedbackpacks:`, etc., et lecture de `docs/` et `launcher/*.md` pour les intentions déjà écrites.
- **Côté** : celui de la fiche packwiz (`side`).
- « Dans `mods.txt` » : le mod est installé par `./gradlew syncEnv` dans le client de dev. 33 fiches du pack ne sont pas dans `mods.txt`. Certaines viennent de `mod/libs/` (MineColonies, Structurize, BlockUI, Domum Ornamentum, Create), les mods de rendu sont exclus volontairement, et les autres (simple-planes, small-ships, multi-piston, towntalk, tree-harvester, Distant Horizons, Xaero's, etc.) ne sont installés nulle part en dev. Un retrait de ceux-là ne touche donc que le pack du lanceur.

Légende des verdicts : **utile** (notre jeu s'en sert, ou la doc le prévoit) ; **dépendance** (un autre mod du pack le charge) ; **reliquat probable** (aucun mod ni aucun de nos fichiers ne s'en sert, aucune intention écrite) ; **à discuter** (doute ou choix de design : décision de Duncan) ; **conserver** (décision déjà prise).

## Tableau, un mod par ligne

### Cœur du projet

| Mod (fiche) | Rôle | Côté | Dans mods.txt | Dépend de (obl. / opt.) | Qui en dépend | Verdict |
|---|---|---|---|---|---|---|
| interregne | Notre mod | both | non (build local) | geckolib, minecolonies / — | — | utile |
| donjon | Nos donjons : grappin, arène | both | `local:` 4.9.0 (le pack a **4.8.0**, voir « Écarts relevés ») | accessories / — | — | utile |
| minecolonies | Colonies | both | non (`mod/libs`) | structurize, blockui, domum-ornamentum / jei, journeymap, dynamictrees | interregne | utile |
| structurize | Blueprints, outils de pose | both | non (`mod/libs`) | blockui, domum-ornamentum / — | minecolonies, multi-piston | utile |
| blockui | Bibliothèque d'interface de MineColonies | both | non (`mod/libs`) | — | minecolonies, structurize, multi-piston | dépendance |
| domum-ornamentum | Matériaux de décoration | both | non (`mod/libs`) | — | minecolonies, structurize | dépendance |
| geckolib | Moteur d'animation | both | non | — / — | interregne ; accessories (souple) | dépendance |

### Pile RPG Series (documentée dans `docs/arene-pvp-et-progression.md`, ligne 106)

| Mod (fiche) | Rôle | Côté | Dans mods.txt | Dépend de (obl. / opt.) | Qui en dépend | Verdict |
|---|---|---|---|---|---|---|
| spell-engine | Moteur de sorts | both | oui | cloth-config, playeranimator, spell-power / curios | archers, armory, arsenal, elemental-wizards, gazebos, paladins, relics, rogues, skill-tree, wizards | utile |
| spell-power | Attributs de puissance magique | both | oui | — | spell-engine, jewelry, skill-tree | utile |
| wizards | Classe mage | both | oui | armor-model-api, spell-engine, runes, structure-pool-api | elemental-wizards | utile |
| paladins-and-priests | Classes paladin et prêtre | both | oui | armor-model-api, spell-engine, runes | — | utile |
| rogues-and-warriors | Classes voleur et guerrier | both | oui | armor-model-api, spell-engine, structure-pool-api | — | utile |
| archers | Classe archer | both | oui | armor-model-api, spell-engine, bundle-api, ranged-weapon-api / curios | — | utile |
| jewelry | Bijoux | both | oui | spell-power, ranged-weapon-api, structure-pool-api / curios | — | utile |
| relics-rpg | Reliques | both | oui | spell-engine, ranged-weapon-api / curios | — | utile |
| armory-rpg-series | Armures épiques | both | oui | spell-engine, ranged-weapon-api, armor-model-api | — | utile |
| arsenal-rpg-series | Armes légendaires | both | oui | spell-engine, ranged-weapon-api | — | utile |
| elemental-wizards-rpg | Mage élémentaire | both | oui | armor-model-api, spell-engine, more-rpg-library, wizards | — | utile |
| skill-tree | Arbre de compétences (touche K) | both | oui | spell-engine, spell-power, puffish-skills | — | utile |
| gazebos | Gazebos dans les villages | **serveur** | oui (serveur) | spell-engine, structure-pool-api | — | utile (listé dans la pile documentée) |
| more-rpg-library | Bibliothèque commune | both | oui | — / spell-engine, spell-power, playeranimator, bettercombat, combat_roll | elemental-wizards | dépendance |
| better-combat | Combat de mêlée | both | oui | playeranimator, cloth-config | more-rpg-library (opt.), spell-engine (souple) | utile (doc : « non touché ») |
| critical-strike | Coups critiques | both | oui | — | — | utile (doc : « non touché ») |
| armor-model-api | Rendu des armures géo | both | oui | — | archers, armory, elemental-wizards, paladins, rogues, wizards | dépendance |
| ranged-weapon-api | Arcs et arbalètes | both | oui | — | archers, armory, arsenal, jewelry, relics | dépendance |
| structure-pool-api | Injection de structures | both | oui | — | gazebos, jewelry, rogues, wizards (archers, souple) | dépendance |
| runes | Runes comme munitions | both | oui | — | paladins, wizards | dépendance |
| shield-api | Boucliers custom | both | oui | — | arsenal, paladins (bytecode, non déclaré) | dépendance |
| bundle-api | Paquets filtrés | both | oui | — | archers ; runes (bytecode) | dépendance |
| puffish-skills | Système de compétences | both | oui | — | skill-tree | dépendance |
| playeranimator | Animations du joueur | both | oui | — | better-combat, spell-engine, more-rpg-library (opt.) | dépendance |
| cloth-config | Écrans de config | both | oui | — | better-combat, spell-engine ; simple-voice-chat (opt.) | dépendance |
| accessories | Emplacements d'accessoires | both | oui | owo-lib / — | donjon | dépendance |
| owo-lib | Bibliothèque d'interface | both | oui | — | accessories | dépendance |
| forgified-fabric-api | API Fabric portée sur NeoForge | both | oui | — | **aucun en déclaré** ; owo-lib et accessories appellent `net.fabricmc.fabric.api.event` (bytecode) | dépendance probable non déclarée : voir remarque 1 |
| azurelib-armor | Variante de GeckoLib pour armures | both | oui | — | **aucun** (déclaré ni bytecode). La doc écrit « AzureLib Armor n'est plus requis (retirable) », `docs/arene-pvp-et-progression.md` ligne 106 | **reliquat probable** |
| gachaaddiction | Animation « gacha » à l'ouverture des coffres | both | oui | — | aucun | utile : prévu pour les coffres de donjon (`docs/arene-pvp-et-progression.md` lignes 99-100) ; à confirmer par Duncan (il agit sur **tous** les coffres) |

### Menus, rendu, interface client

| Mod (fiche) | Rôle | Côté | Dans mods.txt | Dépend de (obl. / opt.) | Qui en dépend | Verdict |
|---|---|---|---|---|---|---|
| fancymenu | Habillage des menus | client | oui | konkrete, melody / watermedia (vidéo du titre), autres | — | utile (`mod/docs/fancymenu.md`) |
| konkrete | Bibliothèque de FancyMenu | client | oui | — | fancymenu | dépendance |
| melody | Musique de FancyMenu | client | oui | — | fancymenu | dépendance |
| shoulder-surfing-reloaded | Caméra par-dessus l'épaule | client | oui | — / — | interregne (compileOnly, facultatif) | utile |
| sodium | Moteur de rendu | client | non | — | iris ; create (opt.) | utile |
| iris | Shaders (avec le shaderpack Complementary) | client | non | sodium / — | — | utile |
| enchantment-descriptions | Descriptions d'enchantements en infobulle | client | non | bookshelf, prickle | — | à discuter (confort, rien ne s'en sert) |
| bookshelf-lib | Bibliothèque | both | non | — | enchantment-descriptions | dépendance (suit le sort d'enchantment-descriptions) |
| prickle | Bibliothèque de config | both | non | — | enchantment-descriptions | dépendance (idem) |
| team-capes | Capes colorées selon les équipes vanilla | client | non | — | aucun | à discuter : la cape de faction est-elle une autre mécanique ? voir question 5 |
| appleskin | HUD de la faim et de la saturation | both | non | — | aucun | à discuter (confort joueur, HOSTING le garde pour la synchro de saturation) |
| jei | Recettes et objets | both | non | — | minecolonies (opt.), accessories (souple) | utile |
| xaeros-minimap | Minicarte | both | non | — / openpartiesandclaims | xaeros-world-map (souple) | à discuter : voir remarque 3 |
| xaeros-world-map | Carte plein écran | both | non | — / openpartiesandclaims | xaeros-minimap (souple), create (compat des trains) | à discuter : voir remarque 3 |

### Serveur, social, performance

| Mod (fiche) | Rôle | Côté | Dans mods.txt | Dépend de (obl. / opt.) | Qui en dépend | Verdict |
|---|---|---|---|---|---|---|
| simple-voice-chat | Chat vocal de proximité | both | non | — / cloth-config | aucun | utile : « alcôves vocales privées » prévues (`docs/dossier-source/data.py` C6), UDP 24454 dans `launcher/HOSTING.md` |
| lithium | Optimisation du serveur | both | non | — | create (opt.) | utile |
| distanthorizons | Terrain lointain (LOD) | both | non | — | iris (compat souple) | **à discuter** : section Distant Horizons |
| tree-harvester | Abattage d'un arbre entier d'un coup | **serveur** | non | collective | aucun | **conserver** (décision de Duncan). Voir remarque 4 sur les murailles en bois |
| collective | Bibliothèque de l'auteur de Tree Harvester | both | non | — | tree-harvester | dépendance |
| what-are-they-up-to | Voir si un joueur écrit, est inactif, dans une interface | both | non | coroutil | aucun | à discuter (fonction sociale, aucune intention écrite) |
| coroutil | Bibliothèque de ce mod | both | non | — | what-are-they-up-to | dépendance (suit son sort) |
| sophisticated-backpacks | Sacs à dos | both | non | sophisticated-core | aucun ; **cité** par `data/interregne/tags/item/drops_on_death.json` (facultatif) | utile (notre mod en tient compte à la mort) |
| sophisticated-core | Bibliothèque des sacs | both | non | — | sophisticated-backpacks | dépendance |
| worldedit | Éditeur de monde (commandes `//`) | both | non | — | aucun | à discuter : outil d'atelier, pas de joueur ? voir remarque 2 |

### Contenu hors thème ou d'origine 2025

| Mod (fiche) | Rôle | Côté | Dans mods.txt | Dépend de (obl. / opt.) | Qui en dépend | Verdict |
|---|---|---|---|---|---|---|
| create | Mécanismes (courroies, éoliennes…) | both (fiche en **6.0.8**, `mod/libs` en 6.0.9) | non (`mod/libs`, `localRuntime`) | flywheel, ponder, Registrate (inclus dans le jar) / sodium, lithium, journeymap | aucun mod ; **notre mod** : `DepotDecor` pose des blocs Create dans le Dépôt Régional (`data/interregne/depot_decor.json`, 108 blocs) | à discuter : voir remarque 5 |
| simple-planes | Avions et hélicoptères | both | non | — | aucun | **reliquat probable** |
| small-ships | Bateaux « vanilla friendly » | both | non | — | aucun (le plan de test ne parle que des bateaux vanilla) | à discuter : un bateau médiéval peut convenir au thème ; rien ne le prévoit |
| multi-piston | Bloc qui déplace des blocs par une interface | both | non | blockui, structurize | **aucun** | **reliquat probable**. Le plan supposait que c'était une dépendance : c'est faux, c'est une feuille (il dépend de nos deux libs, rien ne dépend de lui) |
| towntalk | Voix des citoyens MineColonies (pack de ressources, 52 Mo) | both | non | — | aucun | à discuter : purement cosmétique, licence non déclarée (`launcher/MISSING_MODS.md`), référencé par `launcher/prism-instance/minecraft/options.txt` |
| architectury-api | Couche multi-loader | both | non | — | **aucun** : les mods n'y font référence que par l'annotation de compilation `ExpectPlatform` ; seul `sophisticated-core` l'appelle (compat REI, absente) | **reliquat probable** |

Les 67 lignes des tableaux correspondent une à une aux 67 fichiers `launcher/pack/mods/*.pw.toml`.

## Résumé court

- **Reliquats probables (4)** : `simple-planes`, `azurelib-armor`, `architectury-api`, `multi-piston`.
- **À discuter (11)** : `distanthorizons`, `create`, `small-ships`, `towntalk`, `what-are-they-up-to`, `worldedit`, `xaeros-minimap` + `xaeros-world-map`, `team-capes`, `appleskin`, `enchantment-descriptions` (avec ses deux bibliothèques `bookshelf-lib` et `prickle`, qui suivent son sort). `gachaaddiction` est « utile selon la doc » mais Duncan l'a cité : à confirmer en une ligne.
- **Conserver** : `tree-harvester` (et `collective`, qu'il exige).
- **Pièges sur lesquels il ne faut pas se tromper** : Multi-Piston et TownTalk **ne sont pas** des dépendances (contrairement à l'hypothèse du plan). `forgified-fabric-api` n'est déclaré par personne mais `owo-lib` et `accessories` s'en servent probablement : ne pas le retirer sans test.

## Remarques par mod

1. **Forgified Fabric API.** Aucune fiche `neoforge.mods.toml` ne le déclare, mais le bytecode d'`owo-lib` (12 classes) et d'`accessories` (42 classes) appelle `net.fabricmc.fabric.api.event`. Les deux sont requis par `donjon`. Les autres mentions (collective, tree-harvester, worldedit, DH, mods de données) sont des moitiés Fabric des jars multi-loader, sans effet sur NeoForge. Verdict : on garde, sauf si quelqu'un lance un client sans lui et que tout charge (à faire hors de cet audit, il n'y a pas eu de `runClient`).
2. **WorldEdit.** Utilisé par l'atelier (`atelier/docs/MANIFEST.md` ligne 116 : jar installé dans l'instance de construction). Pour un joueur normal il ne sert à rien (commandes réservées aux opérateurs). Question : le garder dans le pack de tous ou le réserver à l'instance de Duncan ?
3. **Xaero's** (retiré le 2026-12-30 : la carte du royaume est la seule carte, voir `docs/carte-relief.md`). Le dossier du projet prévoit des caravanes « visibles par tous sur la carte » (`docs/dossier-source/data.py`, F2), et `launcher/README.md` parle de cartes Xaero : donc probablement voulu. **Point à vérifier en jeu : la touche de la carte du monde de Xaero est M par défaut, comme notre `MapKey` (carte du royaume), voir point 7 du plan.** Je n'ai pas pu le vérifier (pas de client lancé).
4. **Tree Harvester et les murailles en bois.** Décision : on le garde. Le problème du point 2 du plan (une muraille de style bois partirait avec l'arbre) reste donc à traiter dans notre mod ou par la config de Tree Harvester (côté serveur uniquement, fiche `side = "server"`). Hors périmètre de cet audit.
5. **Create.** Notre mod s'en sert seulement comme décor du Dépôt Régional : motors cachés, courroies, éolienne. La javadoc de `DepotDecor` dit « Without Create installed this does nothing » : on peut le retirer sans casser le chargement, mais le Dépôt perdrait son décor animé. Coût : 19 Mo, une version différente entre le pack et le dev (6.0.8 contre 6.0.9), et les configs `create-*.toml`, `flywheel-client.toml`, `ponder-client.toml` dans `mod/env/config/`. Ce n'est donc pas un reliquat : c'est un choix de décor.
6. **Gazebos et Tree Harvester** sont des mods serveur : le joueur ne les installe pas.

## Le « mod à la hache en bois »

Aucun jar du pack n'ajoute une hache ou un outil **en bois** (recherche dans les modèles, textures, recettes et fichiers de langue de tous les jars : seuls des haches doubles en fer/pierre/or/diamant/netherite apparaissent, dans Arsenal et Rogues & Warriors, et une icône d'emplacement vide dans Sophisticated Backpacks). Donc « le mod à la hache en bois » est un mod qui **utilise** la hache en bois vanilla :

1. **WorldEdit** (candidat le plus probable). Sa baguette par défaut est `minecraft:wooden_axe` : la chaîne `wooden_axe` est dans `com/sk89q/worldedit/LocalConfiguration.class` (8 occurrences dans le jar) ; `//wand` donne exactement cette hache en bois. Un opérateur qui tape `//wand` ou qui a joué avec l'atelier voit une hache en bois.
2. **Tree Harvester.** Son icône dans la liste des mods montre un arbre qui se désagrège avec une hache. Elle est **en diamant**, pas en bois, mais c'est le seul mod du pack dont l'icône est une hache, et il est lié au point 2 (arbres abattus d'un coup). À confirmer avec Duncan : « la hache » était-elle dans la liste de mods ou dans le jeu ?
3. **MineColonies.** Ses quêtes de tutoriel demandent « une hache en bois ou en pierre entourée de planches » pour fabriquer la hutte du forestier (`minecolonies.quests.tutorial.forester`, et `data/minecolonies/compatibility/itemnbtmatching.json`). Candidat faible : ce n'est pas un mod à part, et notre catalogue pose les huttes sans cette recette.

Question la plus directe pour trancher : où Duncan a-t-il vu la hache (liste de mods du lanceur, en main dans le jeu, dans une infobulle) ?

## Distant Horizons (point 4)

**Ce qui est configuré dans le repo : rien.**
- `launcher/pack/mods/distanthorizons.pw.toml` : version 2.4.5-b, jar `fabric-neoforge`, côté `both`, épinglé.
- Aucun fichier de config versionné : rien dans `launcher/pack/config/` (seuls `fancymenu` et `fml.toml`), `mod/env/config/`, ni `launcher/serveur/config/` (seulement `interregne-server.toml` et `minecolonies-server.toml`). Chaque joueur et le serveur tournent donc sur les réglages **par défaut** du mod, ce qui contredit la règle « le repo est la seule source de vérité » du `CLAUDE.md`.
- `launcher/HOSTING.md` (lignes 17 à 20 et 148) prévoit pourtant de limiter ses threads de génération côté serveur dans `config/DistantHorizons.toml`, et décrit des Go de données LOD et des pics d'envoi réseau. Aucun fichier ne l'applique.
- Le client de test n'a **jamais** DH (absent de `mod/env/mods.txt`) : aucune de nos captures ni de nos GameTests ne l'a exercé. Le playtest avec Ariuk est le premier contact réel.
- `launcher/serveur/server.properties` : `view-distance=10`, `simulation-distance=8`.

**Alternatives et compléments, vérifiés sur l'API Modrinth le 2026-11-30 (NeoForge 1.21.1) :**
- Distant Horizons lui-même : 38,6 millions de téléchargements, c'est la référence. Compléments : *Distant Horizons SeedGen* (génération de terrain plus rapide, client requis, serveur non supporté), *Turbo for Distant Horizons* (génération plus rapide, arbres et structures inclus), *Chunksmith* (pré-génère les chunks avec un frein adaptatif et construit les données LOD pour les clients), *Xaero's Minimap Distant Horizons Compat*.
- Famille Voxy : l'écosystème existe pour NeoForge 1.21.1 (*Voxy Server Side* 428 000 téléchargements, *LOD Server Support* « multijoueur Voxy non officiel », *Voxygen*, *Voxy Auto LOD*, *Voxy SeedGen*), mais **le mod Voxy lui-même n'est pas sorti dans ma recherche** : je ne sais pas s'il est disponible sur NeoForge ni sous quelle licence. Non vérifié.
- Je n'ai **pas** vérifié la compatibilité de ces mods avec notre pack (Iris, Create, MineColonies) ni leur stabilité : c'est un tri d'existence, pas une recommandation.

**Questions à poser à Duncan** (la plainte exacte n'est pas connue) :
1. Qu'est-ce qui a déplu : le **lag ou les images par seconde**, la mémoire, le **rendu** (terrain lointain qui ne ressemble pas à ce qui est construit, colonies et murailles absentes de loin, brouillard, « chunks fantômes »), un **crash**, la taille du dossier de données, ou le coût côté serveur ?
2. Sur quelle machine (celle d'Ariuk, la sienne) ? Avec les shaders (Iris) activés ?
3. Le besoin sous-jacent est-il « voir loin » (carte, caravanes, murailles vues de loin) ou n'importe-t-il pas ?
4. Préférence : (a) le garder et **versionner une config** (distance, threads serveur, qualité) dans `launcher/pack/config/` et `launcher/serveur/config/` ; (b) le retirer et monter la distance de rendu du serveur avec Sodium ; (c) basculer sur une autre solution du tableau ci-dessus après test ?

## Retirer proprement : commandes préparées (non exécutées)

Valable pour les **reliquats probables**, si et seulement si Duncan valide. À lancer depuis la racine du repo, dans une branche dédiée (`chore/retrait-mods-reliquats`), client Minecraft fermé.

```bash
# 1. Supprimer les fiches du pack
git rm launcher/pack/mods/simple-planes.pw.toml
git rm launcher/pack/mods/azurelib-armor.pw.toml
git rm launcher/pack/mods/architectury-api.pw.toml
git rm launcher/pack/mods/multi-piston.pw.toml

# 2. Retirer la ligne de mods.txt (seul azurelib-armor y figure ; les trois autres ne sont pas installés en dev)
#    Fichier : mod/env/mods.txt, ligne 12 : « both azurelib-armor »

# 3. Recalculer l'index du pack et le hash de pack.toml (jamais à la main)
powershell -ExecutionPolicy Bypass -File launcher\scripts\refresh-index.ps1

# 4. Désinstaller le jar du client de dev, puis vérifier (depuis mod/, Git Bash, client fermé)
./gradlew syncEnv --console=plain      # affiche « - client/mods/azurelib... (plus déclaré) »
./gradlew checkEnv --console=plain     # ne doit afficher aucune ligne PROBLÈME
./gradlew build --console=plain -q
```

Fichiers de documentation à mettre à jour dans la même PR (ils citent ces mods ou le nombre de mods) :
- `launcher/HOSTING.md` : lignes 107 (Multi-Piston dans la liste MineColonies), 109 (Simple Planes), 111 (Architectury API) et 113 (total « 51 mods serveur », « 56 mods dans le pack ») ; recompter avec `ls launcher/pack/mods | wc -l`.
- `launcher/MISSING_MODS.md` : ligne 27 (Multi-Piston) et la mention d'AzureLib Armor le cas échéant.
- `launcher/README.md` : ligne 21 (« 56 mods et 1 shaderpack »).
- `docs/arene-pvp-et-progression.md` ligne 106 : « AzureLib Armor n'est plus requis (retirable) » devient « retiré ».
- Vérifier ensuite qu'**un client lancé depuis le pack complet** charge (`./gradlew runClient` n'a pas été lancé pour cet audit) : le seul vrai test de l'absence de dépendance cachée. Test minimal : démarrer, ouvrir un monde, ouvrir un coffre, équiper une pièce d'armure RPG, ouvrir l'inventaire des accessoires.

Cas particuliers **si Duncan tranche « retirer » sur un mod « à discuter »** (rien n'est préparé en dehors de cette liste) :
- **towntalk** : `git rm launcher/pack/mods/towntalk.pw.toml`, puis enlever `"mod/towntalk:respack"` de la ligne `resourcePacks:` de `launcher/prism-instance/minecraft/options.txt` (ligne 28).
- **create** : `git rm launcher/pack/mods/create.pw.toml`, retirer `mod/libs/create-1.21.1-6.0.9.jar` et la ligne `localRuntime files('libs/create-...jar')` de `mod/build.gradle` (ligne 173), supprimer `create-*.toml`, `flywheel-client.toml`, `ponder-client.toml` de `mod/env/config/` ; `DepotDecor` ne fait alors plus rien (prévu par sa javadoc). Les 108 blocs de `depot_decor.json` restent de la donnée inerte.
- **distanthorizons**, **xaeros-***, **worldedit**, **small-ships**, **appleskin**, **team-capes**, **what-are-they-up-to** (avec `coroutil`), **enchantment-descriptions** (avec `bookshelf-lib` et `prickle`) : `git rm` de la fiche, puis `refresh-index.ps1` ; aucune ligne dans `mods.txt`. Pour un mod avec bibliothèques, retirer d'abord le mod, vérifier que plus rien ne charge la bibliothèque (tableau ci-dessus), puis la bibliothèque.

## Écarts relevés en passant (hors décision, à corriger séparément)

- **Create** : le pack distribue 6.0.8, le dev (`mod/libs`) teste 6.0.9. Un test passé en dev ne dit rien de la version des joueurs.
- **Donjon** : le pack distribue `donjon-4.8.0.jar`, le dev installe `local:atelier/exports/donjon-4.9.0.jar`. Même écart de version entre test et distribution.
- **Fell** : `mod/libs/fell-1.0.0.jar` est chargé en `localRuntime` pour le défrichage des routes, mais n'est **pas** dans le pack ni dans `mods.txt`. Si le défrichage des routes en dépend, il ne fonctionne pas pour les joueurs du pack (je n'ai pas relu le code des routes pour le confirmer) : à vérifier avant de dire que le défrichage marche en survie.
- **Environnement partagé** : 33 fiches du pack ne sont pas dans `mods.txt` (voir plus haut), dont plusieurs mods sans équivalent dans `mod/libs`. Un défaut qui vient de l'un d'eux (Tree Harvester, Distant Horizons, Xaero's, Simple Voice Chat) ne se reproduit pas sur un client de test. À garder en tête pour le point 2 (arbres) et le point 4.

## Décisions à prendre par Duncan

1. **Valider les 4 reliquats probables** (`simple-planes`, `azurelib-armor`, `architectury-api`, `multi-piston`) : oui, non, ou lesquels. Après un oui, les commandes ci-dessus s'exécutent telles quelles, dans une PR à part.
2. **`create`** : on garde le décor animé du Dépôt Régional (et on aligne la version pack/dev), ou on retire Create et le Dépôt perd sa roue et ses courroies ?
3. **`small-ships`** : un bateau a-t-il une place dans le jeu (exploration, commerce par mer) ? Sinon retirer.
4. **`towntalk`** : on garde la voix des citoyens (52 Mo, licence floue) ou on retire ?
5. **`team-capes`** : sert-il à quelque chose pour les capes de faction, ou est-ce un reliquat ? (Notre cape est une autre mécanique : `cape-lestee`, PR #53.)
6. **`what-are-they-up-to`** : on veut voir qui écrit ou est inactif ? Sinon retirer avec `coroutil`.
7. **`worldedit`** : dans le pack des joueurs, ou réservé à l'atelier ?
8. **`xaeros-minimap` / `xaeros-world-map`** : fait, retirés ; Diorama sert de fond à la carte du royaume.
9. **`appleskin`, `enchantment-descriptions`, `gachaaddiction`** : confirmer que ce sont des conforts voulus (gachaaddiction : prévu pour les coffres de donjon).
10. **Distant Horizons** : répondre aux quatre questions de la section dédiée ; puis régler et versionner sa config, ou le retirer, ou changer d'outil.
11. **Hache en bois** : confirmer s'il s'agit de WorldEdit (`//wand`), de Tree Harvester (icône) ou d'autre chose ; si WorldEdit, voir la décision 7.
12. **Tree Harvester** : conservé. Reste à décider séparément comment éviter qu'il abatte les murailles en bois (point 2 du plan).

## Ce qui n'a pas été vérifié

- Aucun client ni serveur lancé : rien n'a été chargé sans l'un des mods, donc « reliquat probable » repose sur la lecture des jars et des sources, pas sur un essai.
- Les dépendances par bytecode se détectent par noms de paquets : une dépendance par réflexion, par données (tags, recettes d'un datapack) ou par un nom de classe construit à l'exécution ne serait pas vue. Pour les 4 reliquats probables, j'ai aussi cherché leurs identifiants de ressource dans `mod/src` et dans les données des autres jars : rien.
- Les recherches Modrinth ont été faites par l'API publique, sans tester la compatibilité des alternatives à Distant Horizons.
- La licence de Multi-Piston et de TownTalk n'a pas été relue.
