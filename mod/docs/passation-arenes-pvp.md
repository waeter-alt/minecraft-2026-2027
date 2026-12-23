# Passation : mode PvP (arènes), lots 1 à 8

> **Document historique, à ne pas suivre comme consigne.** Il décrit l'état du projet à sa date. Les règles en vigueur sont dans `CLAUDE.md` (dont la fusion des PR, déléguée à Claude) ; l'état réel se lit dans git.

> **Mise à jour du 2026-12-10 : lots 5 à 8 codés** sur `feature/arenes-gameplay` (worktree `.claude/worktrees/arenes-gameplay`, tirée de `feature/mode-pvp`, `origin/main` mergé). Tout ce qui les concerne est dans la **section 0** ci-dessous. Les sections 1 à 13 décrivent les lots 1 à 4 au 2026-12-03 ; là où les lots 5 à 8 les ont rendues fausses, une note le dit. **Rien n'est poussé, aucune PR n'est ouverte, et personne n'a joué.**

## 0. Lots 5 à 8 (chantier autonome `arenes-gameplay`, 2026-12-09 et 2026-12-10)

Conception et tableau « Livré » : [`arenes-gameplay.md`](arenes-gameplay.md). Fiche de cadrage et journal du chantier : `.claude/oneshot/arenes-gameplay/` (hors git).

### 0.1 Ce qui est fait

- **Les 7 arènes sont actives** et reconstruites autour de leur gimmick par des générateurs Python versionnés (`atelier/scripts/arene_pvp_<id>.py`, bibliothèque `arene_pvp_commun.py`) ; `.nbt` dans `structure/arene/`, aucun bloc de commande dedans : pièges, portails, capteurs et Cœur sont en Java.
- **4 zones sûres en hauteur par arène**, chacune avec son guichet et son guichetier : aucun dégât reçu ni infligé, aucun tir, éjection au bout de 20 s, intrus renvoyés dehors ; sortie par tremplin, ou par une chute amortie (Piège, Abysses).
- **Un gimmick par arène** (règle permanente, événement annoncé, objectif) :

| Arène | Règle | Événement | Objectif |
|---|---|---|---|
| Croissant de glace | recul ×1,8, sprint plus rapide sur la glace bleue | Blizzard (gel loin des 6 braseros) | Feu de la tour : le camp qui le tient n'a pas froid |
| Feu | la lave fait rebondir au lieu de brûler lentement | Éruption (bombes à ombre au sol, lave qui monte) | Forge : Lame en fusion pour le camp |
| Jungle suspendue | vide mortel, paravoile pour tous | Orage (foudre sur le joueur le plus haut) | Relique du Fromager à porter |
| Piège | 6 pièges à console, kill au tireur du levier | Surtension (recharges à 2 s) | Noyau sur la trappe : clé du scientifique |
| Portes | portails qui gardent la vitesse | Brouillage des paires | Porte dorée : projection au-dessus du carrefour |
| Ténèbres | le bruit trahit (ondes visibles des ennemis) | Panne (noir complet) | Flamme : seule lumière, tout le monde la voit |
| Abysses | cape lestée, trident d'Impulsion, courants | Maelström | Cœur : pulsation qui repousse les ennemis |

- **Objets et interactions communs** (9) : tremplins, grappin pour tous et ancrages dans chaque arène, prime sur le leader (couronne), objectifs, récompenses de série (3, 5, 7), éclats de vie, marqueur de touche et son de kill, pièges à console, Frénésie (événement commun).
- **Modèles Blockbench** des 15 objets et blocs (`art/arene/*.bbmodel`), guichetier et coffre de largage en GeckoLib : les modèles provisoires des lots 1 à 4 sont remplacés.
- **Les 6 défauts connus des lots 1 à 4** sont corrigés (`8fb3af62`), et le doublon de kill de piège aussi (`a912eed4`).
- **Textes** : les clés de secours sont rangées dans `fr_fr.json` et `en_us.json` (`fe69f65b`).

Commits, du plus ancien au plus récent : `8beef944`, `fdf29427` (conception, puis révision après deux critiques) ; merge d'`origin/main` ; `18fc0c6d`, `58177e78` (fondations) ; `f4e93589`, `da851f02` (pièges à console) ; `c28105e3`, `173b8214` (objectifs) ; `8fb3af62` (défauts des lots 1 à 4) ; `dcb12729`, `408bd255` (zones sûres et tremplins) ; `f891b5d2`, `894b69e4` (prime, séries, éclats, Frénésie, marqueur) ; `31342138`, `d5e43c07`, `4ac12fb4`, `b23c8662`, `3188c5fd` (Croissant) ; `a02b7bbc`, `40b3d9c3`, `f6777750`, `d56d1c5e` (Piège) ; `3ebcb821`, `4b7268bb` (Ténèbres) ; `621fa79a` (Abysses) ; `5fba4c93`, `4f855f50` (Feu) ; `92d94ffc`, `dabc0fc5`, `e4864ecb` (Jungle) ; `0786a61f`, `e79dfe38` (Portes) ; `b517266e`, `b9261924` (modèles Blockbench) ; `fe69f65b`, `27260ff4`, `9b10a549` (vérification finale, passation) ; `af7b64cc`, `d2802159` (tests remis à jour), `a912eed4` (doublon de kill de piège, fil des kills et sous-titres, cible `arene-hud-complet`), `d152ec64` (cibles de vérification du Piège), `29c867eb` (« +PV » d'un éclat à côté du viseur), `7cc958a1`, `c79cf269`, `ad5de083`, `237e9dea` (passation après le contrôle 1) ; `f6fcf20f` (RouteShot ne compte plus que les chunks que le serveur envoie : fin des `TIMEOUT`), `804fe1e5` (poses de capture en première personne, dans les zones sûres face au guichetier, et passes de gimmick déclenché), `260dad68` (HUD d'arène sans chevauchement sur petit écran) ; contrôle 2 sur `260dad68` ; puis `bb0f693a` (merge d'`origin/main`, PR #140 à #142, pour que la branche redevienne mergeable), `1de6755b` (Porte dorée : `goldenDoorSeconds` enfin lu), `2f871ec2` (compteur « Cascades » masqué) et la mise à jour de cette section.

### 0.2 Décisions prises pendant le chantier (à valider par Duncan)

- **Zones sûres** : on n'y entre qu'en y apparaissant, même un allié ; éjection au bout de 20 s (`safeZoneSeconds`), 10 s de plus une fois si le menu des kits est ouvert. Le guichet s'ouvre tant qu'on est dans sa zone (la fenêtre de 15 s des lots 1 à 4 n'existe plus). La protection d'apparition de 3 s part à la sortie de la zone.
- **Objectifs** : payés au montant existant `influenceObjectiveDefault` (5), seulement s'il y a un adversaire actif dans l'arène ; la prime et les récompenses de série ne paient aucune Influence en plus (le « shutdown » existant suffit).
- **Rareté** : batte et renforts restent rares (socle doré, largages) ; les récompenses de série ne donnent jamais un gros bonus.
- **Pièges hors du Piège** : seules les Portes en ont (2 consoles par piège) ; ni le Croissant ni le Feu.
- **Croissant sans sol posé dessous** (`"sol"` absent de `croissant.json`) : son propre sol de neige porte des crevasses qui doivent rester ouvertes jusqu'à la hauteur de mort ; la caméra de mort suit le dernier sol foulé, comme dans la Jungle.
- **Anciens tests des lots 1 à 4** : ils ouvrent les Portes sans les champs des lots 5 à 8 (`ArenaSessionTests.openPlain` : ni zone sûre, ni tremplin, ni gimmick), ce qui garde intact ce qu'ils prouvent ; les zones sûres ont leurs propres tests (`ArenaSafeZoneTests`).
- Tous les réglages nouveaux sont dans la section `arena` de la config serveur (périodes et durées des événements, recul, vitesse, dégâts, rayon du bruit, force du Maelström, délais des zones, des objectifs et des pièges, Frénésie). Valeurs provisoires.

### 0.3 État des tests (contrôle 2 du 2026-12-10)

Contrôle 2 du 2026-12-10, d'environ 05 h 05 à 05 h 58 (UTC), depuis `mod/` du worktree, par le verrou machine, au commit `260dad68`. Client de test caché, sans focus ni souris. Sorties : `.claude/oneshot/arenes-gameplay/verif-controle2/` (scripts `controle-verif2.sh`, `controle-routeshot.sh`). Il remplace le contrôle 1 au commit `c79cf269` (`verif-controle/`), qui avait les mêmes résultats de tests mais 11 chevauchements dans `arene-hud-complet`, des poses RouteShot toutes en `TIMEOUT` et aucun gimmick déclenché au Feu, aux Portes, aux Ténèbres ni aux Abysses.

**Ce que le contrôle 2 ne couvre pas** : pendant les GameTests, un fichier suivi était modifié sans être commité (`PortesGimmick.java`, correctif de la Porte dorée en cours) ; le merge `bb0f693a` (env et mods du pack serveur, rien dans `mod/src` ni `atelier`) est venu après, comme `1de6755b` (Porte dorée) et `2f871ec2` (compteur « Cascades » de Particular masqué sur le client de dev), et tout commit plus récent.

| Contrôle | Résultat |
|---|---|
| `./gradlew build` | **vert** |
| JUnit | **630 tests, 0 échec, 0 erreur** |
| `./tools/gametest_repete.sh 3` | **vert 3/3** : 276 GameTests à chaque passage, 0 échec (bilan lié au commit `260dad68`, 1 fichier suivi modifié) |
| `./gradlew checkEnv` | **0 `PROBLÈME`**, 3 lignes `AVERTISSEMENT` : configs du client de test réécrites à son lancement (7 modifiées, 27 absentes de `env/config` : mods RPG, FancyMenu, MineColonies) ; aucun réglage d'arène à capturer |
| UiShot `arene-objets` (modèles Blockbench) | 75 captures aux 3 tailles, **0 ligne `!`** |
| UiShot de toutes les cibles HUD d'arène, avec `arene-hud-complet` | 120 captures aux 3 tailles, joueur vivant ; **0 ligne `!`**, cible combinée comprise. `arene-hud-complet` à `854x480@2`, regardé : dense mais rien ne se superpose |
| RouteShot des 7 arènes (`tools/captures-arenes/<id>.txt`) | **159 captures, 0 `TIMEOUT`**. Au repos : Croissant 18, Feu 20, Jungle 24, Piège 13, Portes 24, Ténèbres 15, Abysses 13. Gimmick déclenché par `/arene dev` : Blizzard 3 et grand feu 2 (Croissant), Éruption et Forge 5, Surtension et trappe 3, Brouillage et Porte dorée 8, Panne et Flamme 4, courants 2, Maelström et Cœur 5 |
| Vérifications Python des 7 `.nbt` | pas relancées : aucun `.nbt` ni générateur n'a changé depuis le contrôle 1, où elles étaient vertes |

**Ce qui a remis les tests au vert** (`af7b64cc`, `d2802159`) :
- Les tests des lots 1 à 4 ouvrent les Portes sans les champs des lots 5 à 8 (`ArenaSessionTests.openPlain`) : leurs joueurs apparaissaient dans les balcons, où aucun coup ne porte. Les contrôles de pose (`ArenaLayoutCheck`, `lesPortesIsPlacedAndChecked`) relisent la disposition du fichier avant de vérifier.
- `lesPortesIsPlacedAndChecked` et `lesTenebresLoseTheirGlowing` vérifient maintenant qu'il n'y a plus aucun bloc de commande, et que chaque apparition des Portes est en hauteur, sur un sol.
- `ArenaDataTest` : les 7 arènes s'ouvrent, 4 guichets chacune ; pas de sol posé sous la Jungle ni sous le Croissant (décision en 0.2).
- Sort de zone et soldats : testés au-dessus du balcon (le toit gardait les soldats largués), invulnérabilité d'arrivée levée pour les joueurs factices montés en l'air ; la colline commence sans joueur oublié par un test raté plus tôt.
- `theContractsOfADeletedColonyAreRefunded` (« getPermissions ») : la colonie factice répond quand un remboursement prévient ses membres, ce qui arrive dès qu'un joueur d'un autre test est connecté.

### 0.4 Ce qui reste ou n'est pas prouvé

1. **Captures RouteShot presque complètes** :
   - **intérieur des zones sûres** : vu du dedans, face au guichetier, au Croissant, au Feu, aux Portes, aux Ténèbres et aux Abysses ; **encore de l'extérieur, à travers la vitre, à la Jungle (`nid_*_interieur`) et au Piège (`cabine-interieur`)** ;
   - les 4 zones sûres sont **la même pièce** dans chaque arène (guichetier entre deux blocs, lanterne, tremplin, vitre) : seuls les matériaux changent ;
   - **Orage** de la Jungle : capturé actif en T9, mais pas redéclenché au contrôle 2 ;
   - **Maelström** : capturé (Cœur, anneaux de bulles) mais sans le HUD d'arène à l'écran, donc sans bannière d'événement ;
   - un compteur « Cascades: 0 » (mod Particular) apparaît sur toutes les captures RouteShot ; masqué depuis sur le client de dev (`2f871ec2`), sans recapture ;
   - toutes les captures sont **sans shader** (aucun pack posé dans le client du worktree).
2. **Correctif de la Porte dorée** : non commité au contrôle 2, commité ensuite (`1de6755b` : `goldenDoorSeconds` fixe enfin l'attente entre deux ouvertures, avec un GameTest), sans contrôle complet depuis.
3. **Défauts relevés à la relecture et non repris** : Jungle, relique qui peut tomber au-dessus du vide et lucioles absentes ; Feu, sons de cheminée répétés ; Abysses, second emplacement du Cœur sans pulsation à partir de 12 joueurs ; Piège, protection d'apparition gardée en tirant un levier et fléchettes sans vrai projectile ; modèles, brasero éteint qui brille et levier hors de la zone de clic.
4. **Mesure réelle de l'arc d'un tremplin** en jeu, jamais faite.
5. **Test en jeu par un humain** : rien n'a été joué (0.7).

### 0.5 Questions pour Duncan

1. **Cadence de l'Influence des objectifs** : 5 par capture, par tenue de relique de 30 s et par Porte dorée, seulement face à un adversaire actif ; prime et séries sans Influence en plus. D'accord ?
2. **Rythme du jour** (changement d'arène avec des joueurs dedans) : toujours réservé.
3. **Zones sûres** : kit libre tant qu'on est dans sa zone, protection qui part à la sortie, personne ne rentre (même un allié). D'accord ?
4. **Équipement du mod `donjon`** (grappin partout, paravoile en Jungle, cape et trident aux Abysses) et **sorts de feu sous l'eau** inopérants aux Abysses : on garde ainsi ?
5. **Croissant sans labyrinthe** (pistes de glisse) et **Ténèbres éclaircies** : à valider à l'œil.
6. **Porte dorée sans objet rare**, et **pièges seulement aux Portes** hors du Piège : d'accord ?
7. **Shader** : ajouter Solas à l'environnement dans un chantier à part ?
8. **Prix des kits** (30 et 60 Influence) : toujours à valider.
9. **Croissant sans sol posé dessous** (ses crevasses restent ouvertes jusqu'à la hauteur de mort) : d'accord, ou faut-il un fond aux crevasses ?
10. **Zones sûres habillées par arène** : aujourd'hui ce sont 4 pièces identiques d'une arène à l'autre (seuls les matériaux changent). Faut-il les décorer selon le thème de chaque arène, ici ou dans un autre chantier ?

### 0.6 Commandes de développement ajoutées

En plus de la section 9 (permission 2, chaque usage journalisé) : `/arene dev evenement <id> [preavis|actif|fin]`, `/arene dev objectif <id> [capturer]`, `/arene dev gimmick <quoi>` (déclencheurs propres à chaque arène, par exemple `feu` au Croissant ou `porte` aux Portes), `/arene dev piege <id>`, `/arene dev tremplin <n>`, `/arene dev prime`, `/arene dev serie <n>`, `/arene dev eclat`, `/arene dev donner_cristal`. `/arene ouvrir <id>` marche maintenant pour les 7 arènes, et `/arene verifier <id>` contrôle aussi les zones sûres, les tremplins et les pièges.

### 0.7 Ce qui se teste en jeu (en plus de la section 11)

Dans chaque arène (`/arene ouvrir <id>`, `/arene rejoindre`) :
1. **Zone sûre** : on apparaît au balcon, le guichet s'ouvre, on ne peut ni frapper ni tirer ; au bout de 20 s, éjection ; la sortie (tremplin ou chute) est grisante et sans dégât de chute ; impossible d'y remonter au grappin.
2. **Gimmick** : `/arene dev evenement <id> actif` pour voir l'événement (Blizzard, Éruption, Orage, Surtension, Brouillage, Panne, Maelström) ; prendre l'objectif à deux comptes.
3. **Ressenti** : boucle de 30 s décrite pour chaque arène dans `arenes-gameplay.md` §4, rythme à 3 joueurs et à 10.
4. **Modèles** : chaque objet en main, au sol, dans l'inventaire.
5. **Grappin et paravoile** (mod `donjon`, absent des GameTests) : ancrages à portée, grappin sous l'eau aux Abysses.

---

Écrit le 2026-12-02 à la demande de Duncan, **mis à jour le 2026-12-03** à la fin du chantier autonome `mode-pvp` (lots 1 à 4 terminés côté code). Branche `feature/mode-pvp`, worktree `.claude/worktrees/mode-pvp`, tirée de `origin/main` (6cd074a, PR #134). **Rien n'est poussé, aucune PR n'est ouverte** : le merge reste la décision de Duncan.

La spécification est dans [`mode-pvp.md`](mode-pvp.md) (chaque partie codée y porte un paragraphe « Livré »). La conception du chantier du 2026-12-03 est dans `docs/oneshot/mode-pvp-conception.md`. Ce document-ci dit où on en est, comment tester, et ce qui reste.

## 1. Objectif

Faire du PvP un **mode de jeu à part**, avec ses propres objectifs, et le moyen principal de gagner de l'Influence. Le combat doit être rapide et nerveux, dans 7 arènes (Croissant de glace, Feu, Jungle suspendue, Piège/Laboratoire, Abysses, Ténèbres, Portes), avec une arène ouverte par jour.

Le chantier est découpé en 8 lots. **Duncan a choisi de faire les lots 1 à 4 d'abord**, testables dans une seule arène, puis de les tester lui-même avant les lots 5 à 8 :

| Lot | Contenu | État |
|---|---|---|
| 1 | Socle : dimensions, pose des arènes, rotation, entrée/sortie sans perte, mort et réapparition, camps, score et Influence | **codé** (T1 à T4) |
| 2 | Guichet tenu par un PNJ et kits en données | **codé** (T7) |
| 3 | Objets communs : socles, munitions, bonus, batte, renforts, socle doré, largages | **codé** (T8 à T12) |
| 4 | HUD PvP et son : annonces, fil des kills, annonceuse privée, foule, musique | **codé** (T5, T6) ; sons libres pas encore téléchargés |
| 5-8 | Gimmick propre à chaque arène, refonte des 7 builds avec guichets et cibles de grappin, modèles Blockbench, vérification finale | hors de cette passation |

« Codé » veut dire : le code existe, le build et les JUnit sont verts, les GameTests sont verts sur **3 passages sur 3 (151/151 à chaque fois)** au commit `f93e5c2e`, les captures sont regardées (détail en section 5). **Personne n'a encore joué ces lots avec un vrai client** : c'est l'étape suivante, et la branche est prête pour elle (section 11, test à deux comptes).

## 2. Ce qui est fait (commits, du plus ancien au plus récent)

### Avant le 2026-12-03 (lot 1)

| Commit | Tâche | Contenu |
|---|---|---|
| `b67deac` | Conception | Document de conception des lots 1 à 4 |
| `bfd0c4f` | Conception | Conception corrigée après une relecture adversariale (24 problèmes relevés, dont 4 bloquants) |
| `419d5d9` | T1 | Les 7 arènes dans leurs dimensions, posées et gardées |
| `77af4ac` | T1 | Les blocs de commande gardés n'écrivent plus aux ops |
| `0996227` | T1 | Un échec de pose ne ferme plus l'arène les semaines suivantes |
| `d6b8201` | T2 | Entrer et sortir de l'arène sans rien perdre ni dupliquer |
| `a38a38c` | T2 | Aucune perte d'inventaire sur erreur d'entrée, mort, solo ou mauvais rang |
| `9071280` | T2 | Une sauvegarde illisible ou un nettoyage en panne ne coûte plus l'inventaire |
| `18f990a` | T3 | Mort sans Spectateur, réapparition au choix, camps par colonie |
| `e83f94c` | T3 | Les morts n'arrêtent plus les tirs, un joueur sorti ne tue plus personne |
| `8f316e5` | T3 | La caméra de mort montre le lieu de la chute, le choix du point est vraiment testé |
| `efeedde` | T4 | Score, séries et gains d'Influence, avec les trois gardes contre le farm |
| `a802c6f` | T4 | Le recul ne rend plus la victime active, un tunnel ne bloque plus tout gain |
| `fd6c207b` | T4 | L'activité vient des entrées du joueur (saut, coups, objets), plus de la caméra (annexe A, 1) |
| `bd88a74e` | T4 | Une poussée n'est plus une activité ; retrait de `HURT_UNTIL` (annexe A, 2 et 4) |
| `c31fabd1` | T4 | Test : une victime immobile poussée ne rapporte rien (annexe A, 2) |
| `5e61c7a4` | T4 | Le changement de jour remet la première goutte à zéro (annexe A, 3) |
| `19936303` | T4 | Les IPv6 privées (`fc00::/7`) ne comptent pas comme une adresse publique (annexe A, 7, partiel) |
| `b12c4bc9` | T4 | Le fil des kills indique si le kill a payé et garde la vraie série (annexe A, 6) |

### Chantier autonome du 2026-12-03 (clore T4, puis T5 à T12)

| Commit | Tâche | Contenu |
|---|---|---|
| `6ae99161`, `0afb2c57` | Conception | Conception du chantier, puis révision après deux relectures (24 remarques) |
| `434295a0` | T4 | L'inactivité ne se lit plus dans la rotation vue par le serveur |
| `fb477e00` | T4 | Le paquet d'activité est ignoré 2 s après une réapparition |
| `dc5ba914` | T6 | Annonceuse privée, sons d'arène, musique d'arène |
| `e2391bc5` | T6 | Liste des sons libres proposés (rien téléchargé, en attente de l'accord de Duncan) |
| `395be561` | Fondations | Config, textes, paquets, crochets mort/sortie, ouverture unique, `/arene dev` |
| `1c1ad036` | T5 | HUD PvP, annonces, foule, musique d'arène |
| `8260ee5e` | T7 | Kits achetés au guichetier ou à la réapparition |
| `e9874106` | T7 | Les kits RPG portent les sorts de leur grimoire de classe |
| `dc3f031f` | T10 | Batte de baseball |
| `ea59b97e` | T12 | Largages de coffres dans les arènes ouvertes |
| `9f97079f` | T11 | Bannière de renforts et soldats d'arène à nous |
| `6190d556` | T10 | Le cercle de la batte suit vraiment le viseur en vue épaule |
| `aa0a9c70` | T8-T9 | Socles, cristaux, Hâte, Bond, Rage, Bouclier, socle doré |
| `bad81d39` | T12 | Le coffre de largage porte une texture à nous |
| `5c2e14fb` | T11 | Les soldats frappent encore pendant la mort du propriétaire ; rendu d'objet de la bannière |
| `c46f3299` | Vérification | Spécification et passation à jour après la vérification complète |
| `897403cc` | T10, T7 | Batte avec un rendu d'objet, menu des kits entier à toutes les tailles |
| `7289514a` | Outils | `tools/gametest_repete.sh` : bilan des GameTests sur plusieurs passages, lié au commit |
| `82f11bcd` | T6 | Script qui pose un son libre téléchargé (ogg, `sounds.json`, crédits) en une commande |
| `769504cb` | Passation | État réel des GameTests, serveur à deux comptes préparé par `serveurArene` |
| `7cd1e146` | T10 | « HOME RUN » en grand chez le frappeur et la victime ; GameTest de la batte qui ne dépend plus du tick |
| `7d627c9b` | T10 | GameTests de la batte : un échec ne laisse plus de joueurs dans l'arène, chaque coup a son lot |
| `c086713c` | T11 | GameTest `renforts_camps` : une seule échéance pour ses deux vérifications (les deux tombaient au même tick, d'où l'échec) |
| `f93e5c2e` | T11 | Une bannière sans soldats ou un soldat disparu laisse une trace dans le journal du serveur |
| (ce commit) | Passation | Passation alignée sur le bilan vert du 2026-12-03 |

Le code est dans `mod/src/main/java/fr/kodistan/interregne/arena/` (serveur, logique, entités, objets, bloc du socle) et `client/arena/` (HUD, annonceuse, écrans, rendus), plus quelques mixins dans `mixin/`. Les données sont dans `mod/src/main/resources/data/interregne/` : `dimension_type/`, `dimension/`, `worldgen/biome/`, `structure/arene/`, `arene/<id>.json`, `arene_kit/<id>.json`.

## 3. Décisions prises, avec le pourquoi

### Décidées par Duncan (conversations du 2026-12-02 et du 2026-12-03)

- **Le PvP est un mode à part**, principal moyen de gagner de l'Influence, **sans quota**.
- **Influence = gain fixe** par kill, série, shutdown et objectif, réglable dans la config, aux montants de la section 8 de la spéc (kill 5, première goutte 5, double/triple/quadra/penta 3/6/10/20, série 2, shutdown 8, renfort 2, objectif 5).
- **Les arènes vivent dans des dimensions dédiées**, pas dans l'overworld.
- **4 points d'apparition** aux points cardinaux de chaque arène, sans lien avec les colonies. **Mêlée générale** : les joueurs d'une même colonie ne se blessent pas, les alliés d'autres colonies si.
- **Guichet tenu par un PNJ vendeur de kits**, à chacun des 4 spawns. Un kit de base gratuit, plus des builds payants. **Kit acheté pour la session.**
- **Objets communs** : munitions façon Quake, Hâte, Bond, Rage, Bouclier (Rage et Bouclier reviennent 3 min après le ramassage, sans annonce), batte de baseball, bannière de 3 renforts. Batte et renforts sont rares : socle doré dans les arènes fermées, largages dans les ouvertes. **Répartition fermées (Piège, Ténèbres, Abysses) / ouvertes (Croissant, Feu, Jungle, Portes) confirmée.**
- **Cristal pour les kits de mêlée** (voleur, guerrier) : il raccourcit les temps de recharge, petit et gros cristal en proportion.
- **Penta kill** : annonce écrite seule, avec un point de branchement pour un futur enregistrement « penta » (pas « sextuplé »).
- **Entrée dans une arène** : pas de voix pour l'instant ; le nom de l'arène s'affiche en grand, avec un point de branchement par arène pour des enregistrements futurs.
- **Sons** de foule, de batte et « HOME RUN » pris dans des banques libres, source notée.
- **Points de compétence de survie** actifs dans l'arène.
- **Annonceuse** : pack privé construit depuis `atelier/arenePVP/sorted/`, jamais commité ; la tâche trouve seule l'instance du launcher ; tout marche sans.
- **Jamais de refus d'entrée par IP.** La garde « même IP » sur les gains reste.
- Arènes posées depuis les `.nbt` d'`atelier/exports/`.
- **Gimmicks des arènes** (lots 5 et plus) : arrêtés dans la mémoire du projet. **Cibles d'accroche de grappin** à disséminer (lot 6).
- **Rejeté** : la « bourse d'arène » à encaisser.

### Prises pendant la conception et l'implémentation (à valider par Duncan)

- **7 dimensions, une par arène** (l'heure se fixe par type de dimension ; `/time set` changerait l'heure des colonies).
- **Gardes par dimension** plutôt que des gamerules globales : pas de monstres, pas de propagation du feu, pas de pluie. Les blocs de commande sont filtrés à la pose (liste blanche : pièges, portails ; choix technique laissé à l'agent) et n'écrivent plus aux ops.
- **Seules les Portes sont actives** (positions provisoires). Les 6 autres arènes ont `active:false` jusqu'à la refonte des builds. *(Dépassé le 2026-12-10 : les 7 arènes sont actives, section 0.)*
- **Sauvegarde de l'inventaire à états** (`en_attente` → `validee` → `rendue`), écrite de façon atomique, réconciliée à la connexion et au démarrage ; une sauvegarde illisible n'est jamais traitée comme absente.
- **Mort d'arène sans mode Spectateur** (Aventure, invisible, immobile, au point de vue des morts) ; réapparition automatique à 4 s au point choisi, protection 3 s.
- **Camps** : une équipe vanilla par colonie, contour à la couleur de sa colonie à travers les murs.
- **Kill crédité au dernier frappeur** pendant 10 s.
- **Anti-farm sans plafond** : rien pour une même victime retuée avant 2 min, pour une victime inactive depuis 30 s (seules ses **vraies entrées** comptent : paquet client, saut, changement d'emplacement, objet utilisé, coup donné ; ni la rotation vue par le serveur, ni une poussée, ni le recul), ni entre deux comptes de même IP publique.
- **Prix des kits** : 30 Influence pour les kits « moyens », 60 pour l'élémentaliste. De la donnée (`data/interregne/arene_kit/*.json`), à équilibrer.
- **Fenêtre du guichet** : le clic sur le guichetier pendant la protection d'apparition ouvre une fenêtre de 15 s pour choisir (la protection ne dure que 3 s) ; la protection n'est pas prolongée. *(Remplacé le 2026-12-10 : le guichet s'ouvre tant qu'on est dans sa zone sûre, section 0.2.)*
- **Kits RPG absents du serveur de GameTests** : les GameTests injectent des kits de test en objets vanilla ; les vrais kits ne se vérifient qu'en jeu.
- **Guichetiers, socles et soldats non persistants**, reposés par `ensureFixtures` (à l'entrée d'un joueur puis toutes les 100 ticks) plutôt que de forcer le chargement des chunks.
- Les modèles du guichetier, du socle, du cristal, de la bannière, du coffre et de la batte sont **provisoires** (JSON simples ou modèle vanilla, textures à nous). Blockbench MCP ne répondait pas pendant le chantier ; les modèles définitifs sont au lot 7. La batte est un objet plat tenu comme un outil, texture 16×16 peinte par `mod/tools/gen_batte_texture.py`.
- **Menu des kits** : un nom de kit passe sur autant de lignes qu'il faut, jamais coupé. Quand la grille complète cacherait une rangée, les cartes passent en compact (sans l'icône de classe, marges et bouton plus bas).

## 4. Ce qui reste, dans l'ordre

1. ~~Corriger deux défauts trouvés par la vérification finale~~ : **corrigés** après la vérification. La batte a un rendu d'objet provisoire à nous (`models/item/arena_bat.json`, `textures/item/arena_bat.png`, cible UiShot `arene-batte-objet`) ; le menu des kits ne coupe plus aucun nom et montre ses trois rangées à `854x480@2` (cartes compactes). Voir 5.
2. ~~Remettre les GameTests au vert~~ : **fait**. `threeSoldiersSpareTheOwnersColonyAndStrikeAnEnemy` (renforts) échouait parce que ses deux vérifications avaient la même échéance (`c086713c`) ; `aVictimGoneDuringTheFreezeIsNotThrown` (batte) dépendait du tick d'un joueur factice (`7cd1e146`, `7d627c9b`). Bilan de `tools/gametest_repete.sh 3` au commit `f93e5c2e` : 3 passages sur 3 à 151/151 (section 5).
3. **Test humain à deux comptes** (section 11), puis décision de Duncan sur la PR.
4. **Télécharger les sons libres** (foule, batte, « HOME RUN ») une fois la liste de `mod/docs/credits-sons.md`, section « Arène », validée par Duncan ; aujourd'hui ce sont des sons vanilla.
5. Remarques mineures de relecture encore ouvertes (« HOME RUN » est réglé : il s'écrit en grand au-dessus du viseur chez le frappeur et la victime, `7cd1e146`, UiShot `arene-hud-homerun`) : un socle qui devient doré perd son contenu normal ; un cristal ramassé par un kit de mêlée sans recharge en cours est consommé pour rien ; l'ancien coffre de largage disparaît dès l'annonce du suivant ; couleur de camp dans le fil et icône de la série à revoir en jeu ; les sons `arene.*` de `sounds.json` n'ont pas de champ `subtitle` (les sous-titres existent dans les fichiers de langue mais ne sont pas reliés).
6. Après ce chantier (fiche) : retrouver l'enregistrement « penta kill » ; Duncan enregistre les voix d'entrée des arènes. Pour les brancher : déposer `atelier/arenePVP/sorted/penta/*.wav` ou `sorted/entree_<id>/*.wav`, puis `./gradlew annonceusePrivee`. Aucun code à changer.
7. Lots 5 à 8.

## 5. État des tests (vérification complète du 2026-12-03, au commit `f93e5c2e`)

Toutes ces commandes ont été lancées depuis `mod/` du worktree, par le verrou machine, une à la fois.

| Contrôle | Résultat |
|---|---|
| `./gradlew build --console=plain -q` | réussi |
| `./gradlew test` (JUnit) | 289 tests dans 42 classes, 0 échec, 0 erreur, 0 ignoré |
| `./tools/gametest_repete.sh 3` (GameTests, 3 passages) | **vert** : `run/gametest-repete/bilan.txt` donne le commit `f93e5c2e`, 0 fichier suivi modifié, « verts : 3/3 » ; chaque passage : « All 151 required tests passed » (151 GameTests, dont 104 d'arène). Les deux tests rouges de la vérification précédente (renforts `threeSoldiersSpareTheOwnersColonyAndStrikeAnEnemy`, batte `aVictimGoneDuringTheFreezeIsNotThrown`) passent aux trois passages |
| UiShot, 20 cibles d'arène × 3 tailles (`1553x1011@4`, `1553x1011@2`, `854x480@2`) | 60 captures (`run/client/uishot/out/`), **`Layout problems: 0`**, aucune ligne `!` ; captures du menu des kits et de la batte regardées. Le journal du client ne contient plus `Unable to load model` pour un objet `interregne` |
| `./gradlew checkEnv` | aucun `PROBLÈME` ; 3 lignes `AVERTISSEMENT` (voir ci-dessous) |
| `./gradlew annonceusePrivee` (réel) | 28 phrases ; pack écrit dans `mod/run/client/interregne/annonceuse/` ; instances retenues : `C:\Interregne\PrismLauncher\…\Interregne` et `Y:\Games\Interregne\…\Interregne` ; `C:\Interregne\zip-build\PrismLauncher` **écarté** (pack public) ; aucun clip suivi par git |
| Client UiShot avec le pack | journal : « Pack « Interrègne : annonceuse » actif » ; aucune erreur d'arène |

Cibles UiShot : `arene-respawn`, `arene-respawn-chute`, `arene-respawn-nom-long`, `arene-hud`, `arene-hud-annonce`, `arene-hud-entree`, `arene-guichet`, `arene-guichet-pauvre`, `arene-guichet-reapparition`, `arene-hud-bonus`, `arene-socle`, `arene-hud-batte`, `arene-hud-batte-epaule`, `arene-hud-batte-rouge`, `arene-hud-annonce-largage`, `arene-coffre-largage`, `arene-renforts`, `arene-renforts-objet`, `arene-batte-objet`, `arene-hud-homerun` (20 cibles, 60 captures). Pour les relancer, `screen=` ne prend que les 15 noms de base : `arene-respawn,arene-hud,arene-hud-annonce,arene-hud-entree,arene-guichet,arene-guichet-pauvre,arene-guichet-reapparition,arene-hud-bonus,arene-socle,arene-hud-batte,arene-hud-annonce-largage,arene-coffre-largage,arene-renforts,arene-renforts-objet,arene-batte-objet`. `arene-respawn` produit aussi `-chute` et `-nom-long` (les demander à part fait refuser la liste : nom inconnu) ; `arene-hud-batte` produit aussi `-epaule`, `-rouge` et `-homerun` (les demander à part les capture deux fois). Le fichier est `run/client/uishot/request.properties`, monde `SandboxV2` (mode d'emploi dans `outils-de-test.md`, section 3). Ce qu'on voit : HUD compact à la même taille qu'à l'échelle 2 (comme le HUD du mod), fil des kills sous les deux rangées d'effets, aucun chevauchement ; annonces et nom d'arène centrés et entiers ; cercle de la batte orange puis rouge, décalé sur le viseur en vue épaule ; « HOME RUN » en grandes lettres dorées au-dessus du viseur, entier aux trois tailles ; soldats GeckoLib et bannière rendus ; coffre de largage à notre texture ; menu des kits entier à toutes les tailles (nom long de démonstration sur deux lignes, trois rangées visibles à `854x480@2`) ; batte rendue dans l'inventaire et au sol (en main, la vue de face de la capture la montre par la tranche, comme toute arme tenue). Un compteur « Cascades: 0 » d'un autre mod apparaît en haut à gauche aux échelles 4 et `854x480@2` : il ne vient pas du HUD d'arène.

**Avertissements de `checkEnv`, justifiés** : 67 configs modifiées par rapport à `env/config` et 18 fichiers de config locaux absents de `env/config` (mods RPG et FancyMenu qui réécrivent leurs fichiers au lancement du client de test). Aucun réglage d'arène n'est dans ces fichiers : rien à capturer pour ce chantier.

**Pas vérifié :**
- **Rien n'a été testé avec un vrai client en partie réelle.**
- Le chemin réel du paquet d'activité (`ArenaActivitySender` → `ArenaNetwork` → `onClientActivity`) : les joueurs factices des GameTests ne peuvent pas envoyer de paquet. Les tests appellent `ArenaScoring.clientActivity` directement.
- Les vrais kits RPG (mods absents du serveur de GameTests) : couverts par le JUnit de lecture des fichiers et par le test en jeu.
- Arrêt brutal du serveur en pleine partie, puis reconnexion : seulement simulé.
- Caméra de mort, ressenti du combat, Rage (tremblement, couloirs), batte (arrêt sur image, éjection, vibration), renforts, largage, sons et annonces, positions provisoires des Portes.
- Le serveur de test à deux comptes préparé par `./gradlew serveurArene` : la tâche a été lancée (fichiers écrits, arrêt sur l'EULA comme prévu), mais le serveur n'a pas démarré, faute d'EULA acceptée (décision de Duncan).
- Garde « même IP » : seulement en JUnit.

## 6. Problèmes connus

- **Tests instables préexistants, sans lien avec les arènes** : `ColonyGoneTests.theContractsOfADeletedColonyAreRefunded` (« getPermissions ») et `CommerceTests` (escorte). Ils sont passés aux trois passages du bilan. C'est pour eux qu'on ne cite que le bilan de `tools/gametest_repete.sh`, jamais un passage seul.
- **Une sauvegarde mise de côté** (`.a_verifier`) n'a pas d'outil de restitution en jeu : un admin doit la traiter à la main. Ce cas ne devrait plus se produire.
- **Si un autre mod casse la gestion des effets**, les effets d'arène peuvent rester sur le joueur à sa sortie. Seuls les objets sont garantis. Les modificateurs `interregne:arene_*` (bonus, Rage) sont retirés par leur identifiant.
- **Changement de jour avec des joueurs dans l'arène** : `ArenaRuntime.close()` ne fait que journaliser. Pas de sortie forcée tant que Duncan n'a pas décidé du rythme des journées.
- **Deux clients sur la même machine** arrivent de `127.0.0.1` : cette adresse ne compte jamais comme « même IP », donc leurs kills l'un sur l'autre **paient** (c'est ce qui permet le test à deux comptes).
- **Derrière playit.gg, la garde « même IP » ne protège de rien** : toutes les connexions arrivent d'une adresse locale, ignorée. La réparer demanderait le PROXY protocol (playit l'envoie, Minecraft/NeoForge ne le lit pas sans mod) : hors périmètre, à décider si le serveur de Luca passe par le tunnel en production. Jamais de refus d'entrée par IP. Détail dans `mode-pvp.md` 3.8.
- **Le chemin réel du paquet d'activité n'est pas couvert par GameTest** (voir 5). Cas connu et corrigé côté serveur : à la réapparition, la caméra remise en place par le jeu fait envoyer un paquet par le client ; le serveur ignore le paquet 40 ticks après une réapparition. **À vérifier en jeu** (section 11, test 3).
- **Loup ou invocation Spell Engine** : un kill fait par eux est un kill normal de leur propriétaire (plein tarif). Seuls nos soldats de renfort paient le tarif réduit (réglé en T11).
- **La musique de l'arène reste muette** tant que la branche locale `claude/musiques-morceaux-223591` (pool `arene`) n'est pas poussée et mergée. Elle n'est **pas** mergée dans `feature/mode-pvp`, exprès.
- La batte et les autres objets d'arène n'ont qu'un **rendu provisoire** (lot 7 pour les modèles Blockbench). *(Dépassé le 2026-12-10 : modèles Blockbench livrés, section 0.)*

## 7. Questions ouvertes pour Duncan

### Réponses de Duncan (2026-12-03), appliquées

- **1 : oui**, `.nbt` d'`atelier/exports/`. **2 : portail** dans le bâtiment des portails de la cité impériale (pas encore sur `main` : `/arene rejoindre|quitter` reste l'entrée de développement). **3 : kit acheté pour la session.** **4 :** montants du §8 de la spéc, réglables. **5 :** choix technique laissé à l'agent (liste blanche gardée). **6 :** le cristal recharge les compétences des kits de mêlée. **7 :** penta = texte seul, branchement prêt. **8 : rythme du jour pas décidé**, pas de sortie forcée. **9 : sons pris sur le web** (banques libres). **10 : oui**, points de compétence actifs. **11 :** pas de voix d'entrée pour l'instant, branchement par arène prêt. **12 : oui**, fermées/ouvertes. **13 : l'annonceuse se débrouille seule.** **14 : non, surtout pas** de refus d'entrée par IP.

### Questions nouvelles, issues du chantier

1. **Sons libres** : valider la liste de `credits-sons.md` (section « Arène ») avant téléchargement. La source du « HOME RUN » (pack de voix d'annonceur sportif) n'a pas été écoutée : sa licence et la présence de la phrase sont à confirmer.
2. **Modèles provisoires** de la batte (objet plat 16×16, ajouté après la vérification), du socle, du cristal, du coffre, de la bannière, du guichetier : les garder jusqu'au lot 7, ou relancer Blockbench pour des provisoires ?
3. **Prix des kits** : 30 (moyen) et 60 (élémentaliste) Influence, base gratuite. À valider.
4. **Proportion du cristal des kits de mêlée** : petit = 25 % de la recharge restante, gros = 100 %. À valider en jeu.
5. **Menu des kits pendant le compte à rebours de réapparition** (4 s, automatique) : aujourd'hui le compte continue. Faut-il le geler tant que le menu est ouvert (avec un plafond) ?
6. **Fenêtre du guichet** : 15 s après le clic, protection non prolongée. Ressenti à valider en jeu.
7. Le champ `bienvenue` des fichiers d'arène pointait vers un clip LoL ; il n'est plus utilisé. Le retirer, ou le garder pour plus tard ?
8. Rythme des journées et sort des joueurs dans l'arène au changement de jour (réservé).
9. Positions des Portes, caméra de mort, ressenti : à valider en jeu (réservé).
10. **Colonie commune toute prête pour le test des alliés** (11.8) : aujourd'hui, Duncan fonde une colonie en jeu et y ajoute Luca. Pour l'éviter, il faudrait soit un monde serveur publié avec une colonie à Duncan et Luca, soit une commande de développement qui crée une colonie de test. Les deux touchent aux données de MineColonies : à décider avant de le coder.

## 8. Fichiers encore ouverts

Aucun : le worktree est propre, tout est commité. Aucun serveur ni client de test ne tourne, `.claude/testing.flag` n'est pas levé, et `run/client/uishot/request.properties` a été supprimé après les captures. Les socles et soldats posés par les captures `arene-socle` et `arene-renforts` restent dans le monde `SandboxV2` **du worktree** (pas celui de Duncan).

## 9. Commandes

Depuis `mod/`, en Git Bash, client Minecraft fermé pour les commandes Gradle :

| Commande | Rôle |
|---|---|
| `./gradlew build --console=plain -q` | compiler |
| `./gradlew test --console=plain` | JUnit |
| `./gradlew runGameTestServer > run/gametest.log 2>&1` | GameTests, un passage ; la fin du journal doit dire « All N required tests passed » |
| `./tools/gametest_repete.sh 3` | GameTests trois fois, bilan lié au commit dans `run/gametest-repete/bilan.txt` : seul ce bilan permet de dire « GameTests verts » |
| `./gradlew runClient` | client de test (compte « Dev », monde `SandboxV2`) |
| `./gradlew runServer` | serveur de test du worktree (`run/server/`) |
| `./gradlew serveurArene runServer` | prépare `run/server/` pour le test à deux comptes (hors ligne, blocs de commande, Duncan et Luca ops, `sameVictimSeconds = 0`), puis le lance ; s'arrête avant si l'EULA n'est pas acceptée |
| `./gradlew runPilote1`, `./gradlew runPilote2` | clients « Duncan » (`run/client1`) et « Luca » (`run/client2`), recopiés depuis `run/client` à chaque lancement |
| `./gradlew annonceusePrivee` | construit le pack privé de l'annonceuse depuis `atelier/arenePVP/sorted/` et le copie dans le client de dev, `run/client2` et les instances du launcher qui ont déjà joué. Options : `-Psource=<dossier>`, `-Pcible=<dossier .minecraft>`, `-Pffmpeg=<exe>` |
| `./gradlew checkEnv` | aucun `PROBLÈME` avant de dire « prêt » |

En jeu (opérateur, ou monde solo avec les commandes autorisées) :

| Commande | Rôle |
|---|---|
| `/arene rejoindre`, `/arene quitter` | entrer dans l'arène du jour, en sortir (refusé moins de 10 s après un coup reçu) |
| `/arene ouvrir portes` | forcer l'ouverture des Portes (seule arène active) jusqu'au prochain `/arene auto` |
| `/arene fermer`, `/arene auto` | tout fermer ; revenir à la rotation |
| `/arene importer portes` | reposer l'arène |
| `/arene verifier portes` | téléporte et contrôle chaque position du fichier d'arène |
| `/arene dev` | liste les commandes de développement (permission 2, chaque usage journalisé) |
| `/arene dev socledore` | force un socle doré, **même dans une arène ouverte** (les Portes n'en ont jamais sinon) |
| `/arene dev largage` / `/arene dev largage ici` | largage immédiat à une des zones / le coffre au sol à côté de soi |
| `/arene dev donner batte`, `donner banniere`, `donner cristal_petit`, `donner cristal_gros` | objets rares et cristaux tout de suite |
| `/arene dev bonus hate\|bond\|rage\|bouclier` | applique un bonus |
| `/arene dev guichet` | ouvre la fenêtre du guichet sans la condition de protection |

Réglages utiles pour le test (section `arena` de la config serveur : `mod/run/client/config/interregne-server.toml` pour le client de test en solo, `mod/run/server/config/interregne-server.toml` pour le serveur à deux comptes ; jeu fermé ; rien à changer pour la section 11) : `sameVictimSeconds` (mis à 0 par `serveurArene` sur le serveur à deux comptes), `afkSeconds`, `respawnSeconds`, `airdropMinutes`, `goldPedestalMinutes`, et les montants d'Influence.

## 10. Monde de test

- **Un compte** : monde `SandboxV2` du client de test (installé par `./gradlew syncEnv`, aucune préparation à la main). `/arene ouvrir portes` puis `/arene rejoindre`.
- **Deux comptes** : le serveur de test du worktree, comme pour le pré-playtest.
  1. `./gradlew serveurArene runServer` (Git Bash, depuis `mod/`). La tâche `serveurArene` prépare `run/server/` toute seule : `online-mode=false` (les clients de dev n'ont pas de compte Mojang), `enable-command-block=true` (pièges), Duncan et Luca opérateurs, `sameVictimSeconds = 0` dans la config d'arène du serveur (retuer la même victime paie). Elle se relance sans danger avant chaque partie.
     **Seule étape à la main, une fois, et réservée à Duncan** : la première fois, la tâche s'arrête et demande d'accepter l'EULA de Minecraft, en mettant `eula=true` dans `mod/run/server/eula.txt` (le fichier est déjà créé). Relancer ensuite la même commande.
  2. `./gradlew runPilote1` (compte « Duncan », `run/client1`) et `./gradlew runPilote2` (compte « Luca », `run/client2`) : Multijoueur, connexion directe à `localhost`. Les deux clients et le serveur ensemble demandent beaucoup de mémoire : fermer tout le reste.
  Le journal des kills est `run/server/logs/latest.log`. L'arène des Portes se pose toute seule au premier `/arene ouvrir portes` (compter une minute).
  Le partage en réseau local depuis un monde solo n'est pas conseillé : un monde solo partagé vérifie les comptes auprès de Mojang, ce que les comptes de dev ne passent pas (non essayé).
- Sur ce serveur neuf, les deux comptes n'ont pas de colonie : chacun est dans son camp, ils peuvent se blesser. C'est ce qu'il faut pour les tests 2 à 7 et 9 à 17. Seul le test 8 (alliés) a besoin d'une colonie commune : il se joue en partie, comme un joueur le ferait (voir test 8). Aucun outil ne prépare encore une colonie commune toute faite (question 7.10).

## 11. Ce qui se teste à deux comptes (Duncan et Luca)

Préparation : serveur et clients lancés comme en section 10 (`sameVictimSeconds` y est déjà à 0, rien à éditer), puis les deux comptes dans les Portes (`/arene ouvrir portes`, puis `/arene rejoindre` sur chaque client). Le journal du serveur (`mod/run/server/logs/latest.log`) dit pour chaque kill « +N » ou « sans gain (raison) ».

1. **Entrée et sortie** : le nom « Les Portes » s'affiche en grand ; le HUD du mod et le bandeau de colonie disparaissent, le HUD PvP apparaît ; à `/arene quitter`, l'inventaire de survie revient à l'identique, avec le récapitulatif violet dans le chat.
2. **Kill payé** : Duncan tue Luca. Fil des kills en haut à droite, annonce « PREMIER SANG » au centre, clameur de la foule, Influence de la session qui monte en haut à gauche, journal « +10 » (kill + première goutte).
3. **Joueur immobile en vue épaule (annexe A, point 1)** : Luca passe en vue épaule (Shoulder Surfing), ne touche ni au clavier ni aux boutons pendant plus de 30 s, et **ne fait que bouger la souris** pour regarder autour de lui. Duncan le tue : le kill doit **payer** (pas « sans gain (IDLE_VICTIM) »). Témoin : Luca ne touche plus à rien du tout pendant 35 s, ni souris ni clavier ; le kill suivant doit dire « sans gain (IDLE_VICTIM) ».
4. **Réapparition d'une victime inactive** : Luca reste inactif 30 s, Duncan le tue ; Luca réapparaît **sans toucher à rien** ; Duncan le retue dans les 30 s : « sans gain (IDLE_VICTIM) » (le virage de caméra imposé par la réapparition ne doit pas compter comme une activité).
5. **Poussée** : Luca inactif ; Duncan le pousse en marchant contre lui, puis le tue : « sans gain (IDLE_VICTIM) ».
6. **Multi-kill et série** : enchaîner des kills (avec un troisième compte si possible, le multi-kill ne compte que des victimes distinctes) ; annonces DOUBLÉ… et SÉRIE MEURTRIÈRE…, PENTAKILL en texte seul ; une série de 3 interrompue donne INTERRUPTION.
7. **Mort et réapparition** : écran « Éliminé », mini-carte des 4 points, choix d'un point, réapparition à 4 s, protection 3 s qui saute au premier coup donné ; caméra de mort au-dessus de l'arène, et sur le dernier sol après une chute.
8. **Contour des alliés** (le seul test qui demande une colonie commune : Duncan fonde une colonie en jeu et ajoute Luca comme membre depuis l'hôtel de ville, comme le ferait un joueur ; les deux quittent puis rejoignent l'arène) : même colonie → contour à sa couleur à travers les murs ; autre colonie → aucun ; allié mort → contour coupé ; après la sortie → plus rien. Même colonie → aucun dégât entre eux.
9. **Guichet et kits** : clic droit sur le guichetier juste après la réapparition → menu des kits, prix dans le bouton ; achat avec assez d'Influence, refus sans assez ; le kit acheté revient gratuitement à chaque réapparition, et disparaît à la sortie ; changement depuis l'écran de réapparition (« Changer de kit ») ; vérifier que les vrais kits RPG (sorts, grimoire, runes) marchent, ce que les GameTests ne peuvent pas faire.
10. **Socles et munitions** : ramasser en passant, rayon de couleur, anneau de retour ; munitions en bas à droite, rouges sous 20 % ; cristaux lâchés à la mort de l'autre ; cristal sur voleur ou guerrier : recharges raccourcies.
11. **Bonus** : `/arene dev bonus rage` dans un couloir bas des Portes (taille plafonnée, pas d'étouffement, tremblement chez l'autre joueur), `bouclier` (absorbe puis se brise), `hate`, `bond`.
12. **Batte** : `/arene dev donner batte` ; charge (vibre, brille), coup sur l'autre : arrêt sur image puis éjection ; cercle orange puis rouge autour du viseur, aussi en vue épaule ; « HOME RUN » en grand au-dessus du viseur, sur les deux écrans, au moment du coup ; batte cassée après un coup ou 30 s, l'objet d'avant revient. Rendu provisoire : batte plate à notre texture.
13. **Renforts** : `/arene dev donner banniere`, la planter : 3 soldats qui attaquent l'autre compte (s'il est d'une autre colonie), pas le propriétaire ; disparus après 30 s ; kill payé au tarif réduit (« +2 »).
14. **Largage** : `/arene dev largage` : annonce LARGAGE, colonne de lumière, coffre qui descend ; ouverture 3 s de clic droit maintenu, interrompue si l'autre compte frappe ; contient la batte ou la bannière.
15. **Socle doré** : `/arene dev socledore` : un socle devient doré et porte la batte ou la bannière.
16. **Annonceuse** : après `./gradlew annonceusePrivee`, les voix jouent sur les annonces ; sans le pack, tout s'affiche en texte seul, sans erreur.
17. **Arrêt brutal** : tuer le serveur en pleine partie (fermer sa fenêtre), le relancer, se reconnecter : l'inventaire de survie revient. Tester aussi un piège à bloc de commande sur ce serveur dédié (`enable-command-block=true` est déjà mis par `serveurArene`).

## 12. Comparaison point par point avec la spécification

Légende : **fait** (codé et prouvé par test ou capture) ; **écart** (fait autrement, ou pas fait) ; **en jeu** (codé, à valider par un humain).

### §3 Lot 1 : le socle

| Point de la spéc | État | Preuve ou écart |
|---|---|---|
| 3.1 Arènes depuis les `.nbt` d'`atelier/exports/` | fait | `ArenaImportTests` |
| 3.2 Une dimension par arène, gardes (monstres, feu, explosions, météo) | fait | `theArenaDimensionsExist`, `ArenaWorldGuardTests` |
| 3.3 Pose : vider puis reposer, blocs de commande filtrés, Surbrillance des Ténèbres retirée | fait | `lesPortesIsPlacedAndChecked`, `aSecondPlacementDuplicatesNoEntity`, `lesTenebresLoseTheirGlowing`, `aKeptCommandBlockStaysSilent` |
| 3.4 Rotation, forçage `/arene ouvrir|fermer|auto`, arène inactive sautée | fait | JUnit `ArenaRotationTest` |
| 3.4 Changement de jour avec des joueurs dedans (annonce 60 s, sortie) | écart | non codé : décision réservée à Duncan |
| 3.5 Entrée/sortie sans perte ni duplication, sauvegarde à états, plantages | fait | 30 GameTests `ArenaSessionTests`, JUnit `ArenaStashStateTest` |
| 3.6 Mort sans Spectateur, réapparition au choix, protection | fait, en jeu | `ArenaCombatTests` ; caméra de mort à valider en jeu |
| 3.7 Camps par colonie, contour | fait, en jeu | `theColonyColorStaysInTheArena`, JUnit `ArenaOutlineTest` ; rendu du contour en jeu |
| 3.8 Crédit du kill (10 s), déconnexion créditée | fait | `theVoidFiveSecondsAfterAHitIsCredited`, `aLogoutFiveSecondsAfterAHitIsCredited`, `anAttackerWhoLeftKillsNobody` |
| 3.8 Score, multi-kill sur victimes distinctes, séries, shutdown, renfort | fait | JUnit `ArenaScoreTest`, GameTest `aKillPaysTheKillerTheConfiguredInfluence` |
| 3.8 Anti-farm : même victime, inactivité par vraies entrées, même IP | fait, en jeu | `ArenaIdleTests` (4 cas, avec témoins), JUnit `ArenaScoringActivityTest` ; chemin réel du paquet en jeu (11.3, 11.4) |
| 3.8 Jamais de refus d'entrée par IP | fait | aucune condition d'adresse dans l'entrée (`ArenaSessions`) |
| 3.9 Données par arène, `/arene verifier` | fait | `lesPortesIsPlacedAndChecked`, JUnit `ArenaDataTest` ; positions des Portes provisoires, en jeu |

### §4 Lot 2 : guichet et kits

| Point de la spéc | État | Preuve ou écart |
|---|---|---|
| 4.1 Guichetier à nous, immobile, invulnérable, non persistant, posé et retiré | fait | `theClerksArePutBackAndTakenAwayAtTheClosing` (posé, reposé sans doublon, retiré) |
| 4.1 Modèle provisoire, rendu séparé | fait | `VendorRenderer`, texture à nous ; modèle Blockbench au lot 7 |
| 4.2 Grille de cartes, prix dans le bouton, vert/gris, « avoir/coût » en rouge | fait | UiShot `arene-guichet*`, zéro `!` ; cartes compactes à `854x480@2` |
| 4.2 Kit donné à l'entrée et à la réapparition | fait | `aBoughtKitComesBackAfterADeathWithoutPayingAgain` |
| 4.2 Changement depuis l'écran de réapparition | fait | `aRespawnChoiceWhileAliveIsRefused`, UiShot `arene-guichet-reapparition` |
| 4.2 Changement au guichet seulement pendant la protection, délai 30 s | fait, écart voulu | fenêtre de 15 s ouverte par le clic pendant la protection (`theCounterWindowOutlivesTheProtectionAndTheCooldownHolds`) ; question 7.6 |
| 4.2 Munitions conservées et plafonnées au changement | fait | `theCounterSwapsTheKitAndKeepsTheAmmunition` |
| 4.2 Acheté pour la session, `Influence.tryRemove` | fait | `notEnoughInfluenceIsRefused`, `theExitForgetsTheKitsAndLosesNothing`, JUnit `InfluenceTryRemoveTest` |
| 4.3 Kits en données, objet inconnu → kit désactivé, incassable | fait | JUnit `ArenaKitTest` ; 8 kits actifs |
| 4.3 Kits RPG avec leurs sorts | fait, en jeu | `theKitsCarryTheirClassSpells` (avec kits de test) ; vrais kits en jeu |
| 4.3 Munition des kits voleur/guerrier | fait | mode « recharge » (décision de Duncan) |

### §5 Lot 3 : objets communs

| Point de la spéc | État | Preuve ou écart |
|---|---|---|
| 5.1 Socle posé aux positions du fichier, ramassage au passage, rayon, anneau | fait, en jeu | `aCrystalIsPickedUpInPassingAndComesBack`, UiShot `arene-socle` ; bloc provisoire |
| 5.2 Cristaux +5/+20 plafonnés, en vraies runes ou flèches | fait | `ArenaPickupTests`, JUnit `AmmoTest` |
| 5.2 Moitié des munitions lâchée à la mort en cristaux | fait | `aVictimsCrystalsTurnIntoTheTouchersAmmunition` |
| 5.2 Flèches tirées non ramassables | fait | `arrowsShotInTheArenaCannotBePickedUp` |
| (fiche) Cristal des kits de mêlée = recharge | fait | `aMeleeKitsCrystalShortensItsCooldowns` ; proportion en jeu ; un cristal ramassé sans recharge en cours est consommé pour rien (4.5) |
| 5.3 Hâte +40 %, Bond ×2 sans dégâts de chute, modificateurs à identifiant fixe | fait | `everyModifierGoesAtTheEndAtDeathAndAtTheExit` |
| 5.4 Rage : taille ×1,5 plafonnée par la hauteur libre, recul, dégâts, étouffement annulé | fait | `theRageInACorridorOfTwoBlocksNeverChokes`, JUnit `RageScaleTest` |
| 5.4 Rage : tremblement de caméra des joueurs proches, pop final | fait, en jeu | `ArenaShakePayload` ; ressenti en jeu |
| 5.4 Bouclier : absorption, disparaît vide ou à la fin | fait | `theShieldGoesOnceEmpty` |
| 5.4 Retour 3 min après ramassage, sans annonce ; aura et HUD | fait | UiShot `arene-hud-bonus` |
| 5.5 Batte : remplace l'objet en main, rendu après, ni lâchée ni rangée | fait | `theBatSetsTheHandAsideStaysInItsSlotAndGivesItBack`, `anExitWithTheBatLosesNothing` |
| 5.5 Charge comme un arc, vibre et brille | fait, en jeu | `ArenaBatItem` (`isFoil`), `BatClientParts` |
| 5.5 Recul selon la vie manquante, arrêt sur image 4 ticks, éjection | fait, en jeu | JUnit `BatTest`, `aVictimGoneDuringTheFreezeIsNotThrown`, `aFallUnderTheArenaAfterABatThrowIsTheBattersKill` |
| 5.5 Casse après un coup ou à 30 s | fait | `ArenaBatTests` (durée vérifiée) |
| 5.5 Cercle du viseur, vue épaule | fait | UiShot `arene-hud-batte`, `-epaule`, `-rouge` |
| 5.5 Son batte + foule + « HOME RUN » | fait pour le texte, écart pour le son | « HOME RUN » en grand chez le frappeur et la victime (`7cd1e146`, UiShot `arene-hud-homerun`) ; sons vanilla en attendant les sons libres |
| 5.5 Modèle de l'objet | fait, provisoire | objet plat à texture à nous, UiShot `arene-batte-objet` ; Blockbench au lot 7 |
| 5.6 Bannière objet → entité, 3 soldats (2 légionnaires, 1 archère) | fait | GameTest `threeSoldiersSpareTheOwnersColonyAndStrikeAnEnemy`, vert aux 3 passages du bilan ; UiShot `arene-renforts` |
| 5.6 Entités à nous, aucune classe MineColonies | fait | `noMineColoniesInTheSoldiersHierarchy` |
| 5.6 `OwnableEntity` + `isAlliedTo`, aucune équipe | fait | `noMineColoniesInTheSoldiersHierarchy`, `threeSoldiersSpareTheOwnersColonyAndStrikeAnEnemy` (colonie du propriétaire épargnée, ennemi frappé) |
| 5.6 30 s, sortie du propriétaire, fermeture | fait | `soldiersOutliveTheOwnersDeathAndGoAfterTheirTime`, `soldiersGoAtTheOwnersExit` |
| 5.6 Kills au tarif réduit | fait | `aSoldiersKillPaysTheReducedRate` |
| 5.7 Socle doré dans les arènes fermées seulement, 5 ± 1 min | fait | `aGoldenPedestalOnlyInAClosedArena` ; perte du contenu normal (4.4) |
| 5.7 Largage dans les ouvertes : annonce, colonne 10 s, descente, 3 s maintenu, interrompu par un coup | fait | `ArenaAirdropTests` (4 tests), UiShot `arene-hud-annonce-largage`, `arene-coffre-largage` |
| 5.7 Coffre provisoire à nous | fait | texture à nous (`bad81d39`) ; modèle Blockbench au lot 7 |

### §6 Lot 4 : HUD et son

| Point de la spéc | État | Preuve ou écart |
|---|---|---|
| 6.1 HUD du mod et bandeau masqués, HUD vanilla gardé | fait | `InterregneHud`, `ColonyBanner` ; captures |
| 6.1 Munitions bas droit, rouge sous 20 %, série au-dessus | fait | UiShot `arene-hud` |
| 6.1 Annonces au centre, file | fait | UiShot `arene-hud-annonce` ; JUnit `ArenaFeedLayoutTest` |
| 6.1 Fil des kills sous les effets vanilla, 5 lignes, 6 s, couleurs | fait | UiShot `arene-hud` (6 effets), JUnit `ArenaFeedLayoutTest` |
| 6.1 Bonus et Influence de la session en haut à gauche | fait | UiShot `arene-hud-bonus` |
| 6.1 Cercle de la batte au viseur Shoulder Surfing | fait | UiShot `arene-hud-batte-epaule` |
| 6.1 Réapparition : compte à rebours, mini-carte, « Changer de kit » | fait | UiShot `arene-respawn*` |
| 6.1 Aucune troncature à aucune échelle | fait | UiShot 60 captures (20 cibles × 3 tailles), `Layout problems: 0`, zéro `!` |
| 6.2 `.gitignore`, pack privé, conversion ffmpeg, accents retirés | fait | exécution réelle de `annonceusePrivee` (5) ; aucun clip suivi |
| 6.2 Le mod active le pack seul ; texte seul sans pack | fait | journal du client ; JUnit `AnnouncerKeysTest` |
| 6.2 Instance du launcher trouvée seule, jamais le zip public | fait | `zip-build` écarté à l'exécution réelle |
| 6.2 Correspondance événement → clip, variante « ennemi » | fait | `AnnouncerKeysTest` |
| 6.2 Penta | fait (décision) | texte seul, clés `penta`/`penta_ennemi` prêtes, jamais `sextuplé` |
| 6.2 Entrée : bienvenue | écart voulu (décision) | pas de voix, nom en grand, clé `entree_<id>` prête |
| 6.3 Foule à chaque kill, plus forte sur multi-kill et shutdown | fait, en jeu | `Announcer` ; sons vanilla |
| 6.3 Sons des objets | fait | événements `arene.*` en tête de `sounds.json`, sons vanilla |
| 6.3 Sons libres foule, batte, « HOME RUN » | écart | liste prête, pas téléchargés (accord de Duncan) |
| 6.4 Musique : source Arène la plus forte, pool vide sans la branche | fait | JUnit `ZoneTrackerTest` |

### §7 Formats de données

| Point de la spéc | État | Preuve ou écart |
|---|---|---|
| 7.1 Fichier d'arène (guichets, socles, zones de largage, type, `bienvenue`) | fait | `ArenaDefinition`, `ArenaDataTest` ; `bienvenue` lu sans effet |
| 7.2 Fichier de kit (nom, icône, prix, ordre, munition, cases) | fait, ajout | `munition: {"recharge": true}` ajouté pour les kits de mêlée ; `ArenaKitTest` |

### §8 Réglages

| Point de la spéc | État | Preuve ou écart |
|---|---|---|
| Tous les réglages et leurs valeurs par défaut | fait | relus dans `Config.java` le 2026-12-03 : identiques au tableau du §8 (le JUnit `ArenaConfigDefaultsTest` prévu par la conception n'a pas été écrit : la preuve est cette relecture) ; `crystalRespawnSeconds` est en deux réglages (`crystalRespawnSmallSeconds` 20, `crystalRespawnLargeSeconds` 45) |
| Réglages ajoutés (pas des prix ni des gains) | ajout | `crystalCooldownSmall` 0,25, `crystalCooldownLarge` 1,0 |

### §10 Plan de test

| Point du plan | État |
|---|---|
| JUnit `ArenaRotationTest`, `ArenaScoreTest`, `ArenaStashStateTest`, `ArenaDataTest`, `AmmoTest`, `BatTest`, `RageScaleTest`, `ZoneTrackerTest`, `AnnouncerKeysTest`, `ArenaDeathFocusTest`, `ArenaOutlineTest` | fait, tous verts (289 tests JUnit en tout) |
| GameTests : pose, entrée/sortie, grille et curseur, plantages, vraie mort, colonie, mort d'arène, chute, changement de dimension, tir ami, sorts de zone, crédit, déconnexion, gardes | fait (`ArenaImportTests`, `ArenaSessionTests`, `ArenaCombatTests`, `ArenaWorldGuardTests`) |
| GameTests guichet (achat, refus, hors protection, munitions) | fait (`ArenaKitTests`, 8 tests) |
| GameTests socles (ramassage, minuteur, plafond) | fait (`ArenaPickupTests`) |
| GameTests Rage et Bouclier (retrait fin/mort/sortie, couloir de 2 blocs) | fait (`ArenaBonusTests`) |
| GameTests batte (mise de côté, casse après un coup, à 30 s) | fait (`ArenaBatTests`, 7 tests), verts aux 3 passages du bilan |
| GameTests renforts (3 soldats, colonie épargnée, 30 s, tarif réduit, aucune équipe) | fait (`ArenaReinforcementTests`, 6 tests), verts aux 3 passages du bilan |
| GameTest largage interrompu par un coup | fait (`anEnemyBlowStopsTheOpeningButACancelledAllyBlowDoesNot`) |
| UiShot des cibles de 6.1 aux 3 tailles, zéro `!` | fait : 60 captures, `Layout problems: 0` |
| En jeu à deux comptes | à faire (section 11) : rien ne le bloque, les GameTests sont verts |
| Blocs de commande sur le serveur dédié (`enable-command-block`) | à faire avec `serveurArene runServer` |

## 13. Journal des GameTests : chaque erreur classée

Bilan du 2026-12-03 au commit `f93e5c2e` (`run/gametest-repete/passage-1.log` à `passage-3.log`, 69 lignes `ERROR` par passage, toutes attendues ou sans lien ; les numéros `arene_N` des joueurs factices changent d'un passage à l'autre) :

| Erreur | Nombre | Classement |
|---|---|---|
| `Missing translations: effect.spell_power.*`, `attribute.name.spell_power.*`, `attribute.name.spell_engine.*` | 26 | **sans lien, bruit** : le serveur de GameTests charge Spell Power et Spell Engine sans leurs fichiers de langue client. Rien à corriger chez nous. |
| `Block-attached entity at invalid position: BlockPos{x=0, y=0, z=0}` | 16 | **bruit vanilla** à la pose du Piège : les entités accrochées (cadres, tableaux) de la structure sont lues avant d'avoir leur position. Le même message sort au chargement des mondes du client. `aSecondPlacementDuplicatesNoEntity` est vert. À regarder en jeu : que les cadres du Piège soient bien là. |
| `Exception caught during firing event: écouteur d'effets d'un autre mod en panne (simulé)` | 5 | **attendue par un test** : `aBrokenEffectListenerStillGivesEverythingBackAtTheEntry`, `aBrokenEffectListenerDoesNotBreakTheLogout` simulent un mod qui casse les effets. |
| `Arène : étape « effets rendus » / « effets d'arène » impossible pour arene_27, arene_31, on continue` | 4 | **attendue** : mêmes tests, la sortie continue malgré la panne. |
| `Failed to create block entity domum_ornamentum:materially_retexturable` | 4 | **sans lien** : blocs Domum Ornamentum d'une structure de colonie de test, mod absent du serveur de GameTests. Préexistant. |
| `Arène : sauvegarde de arene_17 illisible`, `sortie de arene_17 suspendue, rien n'a bougé` | 3 + 3 | **attendue** : `anUnreadableStashHoldsTheExitUntilItReads` (sauvegarde illisible : la sortie attend, rien ne bouge). |
| `Arène : passage à « rendue » de la sauvegarde de arene_35 impossible`, `sortie de arene_35 suspendue` | 1 + 1 | **attendue** : `aStashThatCannotBeMarkedHoldsTheExit`. |
| `Arène : sauvegarde de l'inventaire de arene_34 impossible, entrée annulée` | 1 | **attendue** : `anEntryThatBreaksBeforeTheStashMovesNothing`. |
| `Arène : entrée de arene_18 / arene_31 / arene_38 interrompue, tout lui est rendu` | 3 | **attendue** : tests d'entrée qui cassent pendant le vidage ou dans l'arène. |
| `Arène : étape « crochet de sortie » impossible pour arene_101, on continue` (`crochet cassé exprès`) | 1 | **attendue** : `ArenaHooksTests.aBrokenExitHookDoesNotStopTheExit`. |

**À corriger : aucune.** Le client UiShot ne signale plus de modèle d'objet introuvable pour le mod.

## Annexe A : relecture n°2 de T4 (close)

État au 2026-12-03, fin du chantier : **toutes les remarques sont traitées**, sauf la partie PROXY protocol du point 7, documentée et hors périmètre.

1. **Activité faussée par Shoulder Surfing** : traité (`fd6c207b`, `434295a0`, `fb477e00`). L'activité vient des vraies entrées : paquet client (y compris la rotation de la caméra), saut (ignoré 20 ticks après un coup reçu), changement d'emplacement, objet utilisé, coup donné. La rotation vue par le serveur ne compte plus. GameTests `aStillVictimWhoLooksAroundPays`, `aStillVictimWhoJumpsPays` (avec témoins). Reste à vérifier en jeu (11.3).
2. **Contournement par collision** : traité (`bd88a74e`, `c31fabd1`) : un déplacement subi n'est jamais une activité. GameTest `aVictimWhoStandsStillAndIsPushedPaysNothing`.
3. **Première goutte au changement de jour** : traité (`5e61c7a4`).
4. **`HURT_UNTIL`** : retiré (`bd88a74e`).
5. **Tout `OwnableEntity` = renfort** : traité en T11, seuls nos soldats paient le tarif réduit.
6. **Paiement et série dans le paquet, vidage client** : traité (`b12c4bc9`).
7. **PROXY protocol, ULA** : ULA traité (`19936303`) ; PROXY protocol documenté (section 6 et `mode-pvp.md` 3.8), hors périmètre.
