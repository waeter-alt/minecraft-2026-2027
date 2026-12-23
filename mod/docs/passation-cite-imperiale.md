# Passation : cité impériale (2026-12-02, soir)

> **Document historique, à ne pas suivre comme consigne.** Il décrit l'état du projet à sa date. Les règles en vigueur sont dans `CLAUDE.md` (dont la fusion des PR, déléguée à Claude) ; l'état réel se lit dans git.

Ce document permet de reprendre le chantier exactement là où il s'est arrêté. Il a été écrit à l'arrêt du workflow `wf_1b3e0249-2f9`, sur demande de Duncan.

## 1. Objectif

Demande de Duncan, une fois le plan validé après sa balade en jeu :

- une citadelle **terminée** : palais, tous les bâtiments, nos modèles custom faits dans Blockbench, le décor ;
- les PNJ vendeurs et les guichets posés, avec des interfaces fonctionnelles et une logique complète ;
- les murailles refaites en vrai build détaillé, inspiré de références trouvées en ligne ;
- **de la vie** : des zones juste jolies, pas uniquement fonctionnelles ;
- en autonomie totale, avec des tests intégrés jusqu'au résultat attendu ;
- Duncan n'est prévenu qu'à la toute fin.

Rien n'est poussé sur GitHub et aucune PR n'est ouverte : il faut l'accord de Duncan avant.

## 2. Où est le travail

- **Branche intégrée** : `feature/cite-imperiale`, dans le worktree `side-projects/mc-cite-imperiale`. Dernier commit : `117bcb89` (WIP, voir §5), puis le commit de ce document.
  - Elle part de origin/main `6cd074a`.
  - 83 commits depuis la validation du plan (`179643a`).
- **Les 9 chantiers et les 2 branches de fondation sont déjà fusionnés** dans `feature/cite-imperiale` (fusion `--no-ff`, puis le correctif d'intégration `5500a26`). Leurs branches restent intactes et propres, chacune dans son worktree `side-projects/mc-cite-<slug>`. Ne pas y toucher : c'est l'historique.
- Le checkout principal `Minecraft 2026-2027` est sur `feature/mode-construction`, avec du travail de Duncan non commité. **Interdit d'y toucher.**

| Chantier | Branche | Dernier commit | Doc du chantier (décisions détaillées) |
|---|---|---|---|
| Socle (API de construction + boutiques) | `cite/socle` | `0b9e1b6` | `cite-imperiale-architecture.md` |
| Kit de blocs | `cite/kit` | `0cc45db` | `cite-imperiale-kit.md` |
| Murailles | `cite/murailles` | `23a9c4e` | `cite-imperiale-murailles.md` |
| Rues, canaux, décor, coins jolis | `cite/rues-decor` | `5b700a9` | `cite-imperiale-rues-decor.md` |
| Palais et jardins | `cite/palais` | `83baeeb` | `cite-imperiale-palais.md` |
| Église, clocher, portails, tableau des groupes | `cite/eglise` | `dd8773d` | `cite-imperiale-eglise.md` |
| Centre (banque, Hôtel des Ventes, taverne…) | `cite/centre` | `f2cc1c8` | `cite-imperiale-centre.md` |
| Sud (classes RPG, forge, écuries…) | `cite/sud` | `13cf97f` | `cite-imperiale-sud.md` |
| Catalogues et écran de boutique | `cite/boutiques` | `6bf6a8e` | `cite-imperiale-boutiques.md` |
| Services (HdV, forge payante, écuries, banque) | `cite/services` | `1702ab9` | (dans `cite-imperiale-centre.md` / `-sud.md` et le code `cite/services`) |
| Jeux (casino, stand de tir) | `cite/jeux` | `8738b15` | `cite-imperiale-jeux.md`, `cite-imperiale-stand-de-tir.md` |

Les corrections des tours 1 et 2 de vérification ont été commitées **directement sur `feature/cite-imperiale`**, pas sur les branches de chantier.

## 3. Décisions prises

### Par Duncan (avant le workflow)

- **Plan** : validé après la balade en jeu. Il comprend :
  - deux quartiers résidentiels agrandis (refs 26 et 27, 3 terrasses chacun) ;
  - le marché en croissant « sourire », avec des rues qui continuent jusqu'aux portes ouest et est.
  - Voir `cite-imperiale-plan-chiffre.md`.
- **Les portails** (arènes, donjons) sont dans l'église ou le clocher.
- **La forge** propose une réparation payante, plus des forges en libre-service.
- **Les péages** sont du décor.
- **Je ne pose aucune hutte MineColonies** : seulement des parcelles vides et plates. C'est le cas des quartiers 26/27, de la parcelle de l'hôtel de ville (7) et des parcelles colonie (30).
- **Deux boutiques de classe RPG Series**, distinctes des kits de l'arène :
  - l'Atelier d'armes, côté tangible ;
  - la Tour du mage, violette.
  - Les kits de l'arène sont vendus dans l'arène, par une autre instance : hors périmètre.
- **Les schématiques payantes ne sont jamais achetées.** On construit nos bâtiments dans le même esprit (fiches de style de `cite-imperiale-schematiques.md`). Les 3 gratuites demandent que Duncan se connecte lui-même : ce n'est pas fait.

### Ajoutées par Duncan après la passation (2026-12-02, entre 20 h 45 et 21 h)

- **Outils injoignables** : il faut lui signaler immédiatement tout outil injoignable (Blockbench ou autre), jamais de contournement silencieux. Pourquoi : il a appris trop tard que le kit avait été généré par script.
- **Kit et skins refaits dans Blockbench.** Blockbench répond de nouveau (vérifié à 20 h 50).
- **Casino** : il veut un vrai mod de tables et machines à sous, pas nos écrans maison.
  - Choix : **Kirri's Casino** (Modrinth `CLB8Feil`, NeoForge 1.21.1). Il propose de vrais blocs 3D (4 machines à sous, roulette, blackjack, poker, baccarat…), plusieurs joueurs par table, et une mise réglable sur n'importe quel objet, donc nos Couronnes.
  - Écartés :
    - MineVegas : la devise ne semble pas réglable ;
    - Realm Casino : il demande NeoForge 21.1.256 ou plus, notre version figée est 21.1.216.
  - Nos machine à sous et roulette maison seront retirées. Le croupier devient changeur Wallet ↔ pièces.
- **Devantures** : chaque boutique et service a une devanture imposante, modélisée dans Blockbench, qui illustre son métier et donne envie d'entrer. Exemples : grosse potion pour l'apothicaire, tête de cheval pour les écuries, enclume et marteau pour la forge, chope pour la taverne, dés pour le casino. Elle est posée en façade côté rue, et vérifiée par un test et une capture.
- Duncan a dit de **continuer en autonomie** et de le prévenir s'il manque quelque chose ou quand tout est fini.

### Prises en route (orchestrateur et sous-agents), avec le pourquoi

**Architecture**

- Tout est généré par le mod, en couches : `terrain`, `remparts`, `rues`, `batiments`, `decor`, `pnj`, `tout`.
  - Commande : `/interregne cite generer <couche> 3000 -42 0 sync` sur `Cite_test`.
  - Pourquoi : on peut régénérer, et chaque couche est vérifiable à part.
- Les structures sont dessinées en mémoire (`MemoryCanvas`) puis écrites dans le monde (`WorldCanvas`).
  - Pourquoi : tester sans lancer le jeu (JUnit plus aperçus PNG dans `mod/build/cite-shots/`).
- Les palettes cherchent d'abord `interregne:<nom>` dans le kit, sinon elles prennent le bloc vanilla.
  - Pourquoi : le kit peut grandir sans toucher aux bâtiments.

**Kit et modèles**

- **Le kit (88 blocs) est désormais modélisé et peint dans Blockbench** (branche `cite/blockbench`), les 13 devantures de boutique comprises.
  - Il avait d'abord été généré par script (le serveur MCP de Blockbench était injoignable pendant le workflow), ce qui était un écart à la règle du dépôt, corrigé depuis.
  - Défaut trouvé et corrigé en route : les textures `mat_*`, `tuile_*`, `crepi_*`, `colombage_*`, `pave_*` et `dalle_quai` du premier passage Blockbench avaient été exportées vides (l'image n'était pas encore chargée au moment de l'export) : toitures, façades et pavés auraient été invisibles en jeu. `KitResourcesTest` refuse désormais une texture vide.
- Les 24 skins de PNJ (vendeurs et figurants) sont peints dans Blockbench (format Minecraft Skin) : sources `.bbmodel` et PNG dans `art/cite-vendeurs/`, pinceau `peintre.js` et fiches `vendeurs.js` exécutés dans Blockbench via `risky_eval`, exports dans `assets/interregne/textures/entity/vendeur/`.

**Murailles**

- Inspiration en ligne (Carcassonne, Ávila, Rothenburg, Dubrovnik, Conwy, glossaires de châteaux), notée dans `cite-imperiale-murailles.md`.
- Ajouts : courtines avec contreforts, mâchicoulis, hourds, échauguettes, postes de garde couverts.
- Les creux sont comblés à niveau : la courtine ne s'affaisse plus en V.
- La face côté ville est habillée de fleurs, de lierre et de bannières.

**Boutiques et services**

- **Catalogues** : JSON dans `data/interregne/cite_shops/<vendeur>.json`.
  - Ils sont générés par `mod/tools/gen_boutiques.py`, avec les vrais identifiants des mods du pack.
  - Au-delà de 12 offres, un catalogue doit avoir des catégories.
  - En cas de conflit à l'intégration, ce sont les catalogues du chantier boutiques qui ont été gardés.
- **Forge** : une réparation coûte toujours plus que la valeur de rachat qu'elle rend. Pourquoi : empêcher la boucle réparer-revendre.
- **Banquier** : il sert depuis le guichet `guichet_imperial` le plus proche du joueur, et un test vérifie qu'un guichet est à portée. Pourquoi : la banque n'accepte que des actions faites à un guichet.
- **Casino** : ses jeux sont ceux du mod Kirri's Casino (voir `cite-imperiale-jeux.md`), misés en jetons (`interregne:jeton`) ; le croupier est le changeur, qui vend et rachète les jetons au pair contre des Couronnes. Le casino dormant de `cite/centre` a été supprimé (le seul casino bâti est `cite/jeux/CasinoImperial`).
- **Stand de tir** : quitter la dimension termine la partie, sinon les cibles restent et la piste reste occupée.
- **Ambiance** :
  - un seul casino et un seul stand par parcelle ;
  - une foule de figurants qui flânent : gardes, passants, courtisans, crieur.

**Quartiers résidentiels** (refs 26/27)

- Des maisons à colombages sur environ 76 % des parcelles entières. Environ 18 % des parcelles restent nues pour les huttes de Duncan, le reste est décoratif (étang, verger, pré, potager, enclos).
- Un test borne les toits entre 20 % et 60 % de la surface, pour toujours laisser de la place aux huttes.

**Palais**

- Le mont d'or de la Salle du Trésor suit le Trésor impérial, en 4 paliers (1, 1 000, 10 000 et 100 000 Couronnes).
- Le bloc `tableau_intendants` ouvre le tableau de bord des Intendants.
- La plateforme du palais monte jusqu'au rempart nord, avec une promenade arrière.

**Terrain hors murs**

- Fondu de 140 blocs vers le terrain du monde.
- Le bord est lissé et le fleuve court jusqu'au bord de la zone.
- Le rivage est en plage, sans falaise de plus de 3 blocs (vérifié par test).

## 4. Tests et vérifications

### Ce qui a été vérifié

| Quoi | Comment | Résultat |
|---|---|---|
| Build | `./gradlew build` | Vert au dernier passage complet (commit `8ba968f`, puis `23f09a2` et `8b622e7` avec JUnit) |
| JUnit | `./gradlew test` | 413 tests, 0 échec (à `8ba968f`) ; 48 classes vertes à `8b622e7` |
| GameTests | `./gradlew runGameTestServer` | 117/117 (à `8ba968f`) |
| Rendu en jeu, tour 1 | RouteShot sur `Cite_test` + 3 critiques | Défauts corrigés au tour 1 |
| Rendu en jeu, tour 2 | 172 poses RouteShot + 165 UiShot (`mod/build/cite-shots/captures-t2/`) + 3 critiques | Aucune erreur Interregne dans les logs ; 0 problème de mise en page aux 3 tailles UiShot ; palais, église, fontaine et place jugés très réussis |
| Commit WIP `117bcb8` | `compileJava` | Compile. Tests non lancés |

### Ce qui n'a PAS été vu

- **Aucune des corrections du tour 2 n'a été vue en jeu.** Le tour 3 de captures n'a pas eu lieu. Cela concerne :
  - les quartiers remplis ;
  - le terrain hors murs ;
  - les murailles à niveau et les postes de garde ;
  - l'arrière du palais ;
  - le mont d'or ;
  - le tableau des Intendants ;
  - les nouvelles poses de PNJ ;
  - RouteShot sans TIMEOUT.
- **Les états payables (boutons verts) n'ont jamais été photographiés** : toutes les cibles UiShot `-riche` sont à lancer.
- **L'écran de la banque** (UiShot `block:bank`, `block:bank-empty`) n'a pas été photographié.
- **Aucun vrai joueur n'a cliqué un PNJ dans la cité générée** : ce n'est couvert que par GameTests et UiShot.
- **Le résultat n'a pas été inspecté par Duncan.**
- **`./gradlew checkEnv` n'a pas été lancé.** C'est obligatoire avant de dire « prêt » ou d'ouvrir une PR.

## 5. Fichiers encore ouverts

Il n'y en a plus : tout est commité.

Le dernier morceau, coupé en cours de route, est le commit **`117bcb89` « WIP : UiShot photographie aussi casino et stand de tir avec une bourse pleine »**.

- **Ce qu'il fait** : il ajoute les cibles UiShot `casino-machine-riche`, `casino-roulette-riche` et `tir-libre-riche`, et la ligne correspondante dans `outils-de-test.md`.
- **Ce qui manque** :
  - le build et les tests complets (l'agent a été arrêté pendant ce build, que j'ai tué) ;
  - l'exécution de ces cibles UiShot.

Le workflow a été arrêté pendant l'étape « correction services / UI (vérification incomplète), tour 2 ». C'était la dernière correction du tour 2. Il n'y a plus de build ni de client lancé par le workflow.

## 6. Ce qui reste, dans l'ordre

1. **Build et tests complets** sur `feature/cite-imperiale`. Depuis `mod/`, en Git Bash, client fermé :
   ```
   ./gradlew build --console=plain -q
   ./gradlew runGameTestServer
   ```
   Si c'est vert, renommer le WIP (« WIP : » retiré) dans un commit de suite, sans réécrire l'historique.
2. **Tour 3 de captures** sur `Cite_test` régénérée :
   - lancer `/interregne cite generer tout 3000 -42 0 sync` ;
   - RouteShot avec les poses générées par `CitePoses` et `CiteVendorPoses` :
     - `./gradlew test --tests "*CitePoses*" --tests "*CiteVendorPoses*"`, qui prend de 5 à 10 minutes ;
     - les sorties vont dans `mod/build/cite-poses-*.txt` et `build/cite-shots/coins/` ;
   - UiShot avec toutes les cibles, y compris les `-riche`, `block:bank` et `block:bank-empty`.
   - Vérifier aussi :
     - la ligne `RESULT:` de `done.txt` : il ne doit rester aucun TIMEOUT ;
     - les quartiers 26/27 ;
     - le bord de zone ;
     - l'arrière du palais.
3. **Critiques et corrections** sur ce tour 3 : mêmes trois angles (rendu, fonctionnel, technique). Corriger ce qui bloque.
4. **Blockbench** : le kit et les skins de PNJ sont faits.
   - Démarrer Blockbench avant de lancer le MCP (`127.0.0.1:3000/bb-mcp`).
   - Duncan veut nos propres modèles : c'est l'écart le plus visible par rapport à sa demande.
5. **Fiche de livraison** `mod/docs/cite-imperiale-livraison.md`, avec les meilleures captures dans `mod/docs/img/cite-livraison/`. Ensuite, lancer `./gradlew checkEnv`.
6. **Prévenir Duncan** pour qu'il inspecte en jeu. Lui demander l'accord pour pousser et ouvrir la ou les PR (une PR par sujet : à découper avec lui, la branche est grosse).
7. Après sa validation : nettoyer les worktrees `mc-cite-*` et la note de mémoire `cite-imperiale-plan-de-travail`.

**État à 21 h 02 : un nouveau workflow tourne, `wf_57da867d-adc`** (tâche `w00hjsmyc`). Son script est `workflows/scripts/cite-imperiale-suite-wf_57da867d-adc.js` dans le dossier de la session `ab5edf4d`. Il remplace la reprise de l'ancien workflow décrite ci-dessous.

1. **En parallèle** :
   - Blockbench, en quatre étapes successives dans le worktree `mc-cite-blockbench`, branche `cite/blockbench` : kit 1, kit 2, skins des PNJ, devantures ;
   - le casino Kirri's, dans le worktree `mc-cite-casino-kirri`, branche `cite/casino-kirri`.
2. **Intégration** dans `feature/cite-imperiale`, avec build, tests, GameTests et `checkEnv`.
3. **Tours 3 à 5** : captures, critiques, corrections.
4. **Fiche de livraison.**

Si un outil est injoignable, le workflow s'arrête et rend la liste de ce qui bloque. À 21 h, aucun commit n'avait encore été fait dans ces deux worktrees. Le seul travail en cours était l'ajout du mod au pack, non commité.

Pour le reprendre après un arrêt : `Workflow({scriptPath: <ce script>, resumeFromRunId: "wf_57da867d-adc"})`.

**Reprendre le workflow plutôt que tout refaire** (ancienne consigne, remplacée par le paragraphe ci-dessus) : relancer `Workflow({scriptPath, resumeFromRunId: "wf_1b3e0249-2f9"})`.

- Le script est dans `~/.claude/projects/<projet>/ab5edf4d-…/workflows/scripts/cite-imperiale-complete-wf_1b3e0249-2f9.js`.
- Le cache rejoue tout jusqu'à l'agent interrompu, qui sera relancé, puis enchaîne sur le tour 3 et le rapport.
- Le build et les tests de l'étape 1 sont à faire avant.

## 7. Problèmes connus

- Skins de PNJ : refaits dans Blockbench ; à revoir en jeu (tour de captures).
- **Palettes encore en vanilla**, faute de bloc dans le kit : `tuile_rouge_sombre`, `tuile_brune`, `crepi_blanc`, `crepi_ocre`, `colombage_brun`, `plancher`, `pierre_taillee`, `pierre_chainage`, volets, portes, vitres, rambarde, cheminée, haie, lanterne suspendue.
- **Le toit rouge dominant n'est pas respecté partout** : la banque, le casino et l'Hôtel des Ventes sont en ardoise.
- **Destinations des portails** : `cite_portails.json` est vide (l'église a 10 cadres prêts). L'enchère interactive à l'Hôtel des Ventes n'est pas faite.
- **Hôtel des Ventes** : ses étagères démarrent vides, sans stock initial de l'Empire.
- **Chevaux des écuries** : variantes vanilla, pas de textures maison.
- **Orbe d'Oblivion** : non branchée.
- **Atelier d'armes et écuries** : pas de lucarnes, toits un peu nus.
- **Fusion des catalogues** : les catalogues du sud (armurier, mage…) ont été écrasés par ceux du chantier boutiques. `SudShopsTest` ne contrôle donc plus leur volume sans les mods.
- **Colline striée brun/bois derrière le palais** : c'est le terrain d'origine du monde `Cite_test`, hors de la zone générée. Le générateur ne fait qu'adoucir le raccord. Pour la faire disparaître, il faut un monde de test propre, à publier avec `publishSave`.
- **Disque de relief à bords nets** sur la vue du ciel : on ne sait pas encore si c'est le relief ou la distance de chargement à la capture. À vérifier au tour 3.
- **Les 3 schématiques gratuites** (cathédrale 26269, jardins 31546 et 31535) ne sont pas téléchargées : Duncan doit se connecter lui-même sur minecraft-schematics.com. La cathédrale a été construite par nous de toute façon.
