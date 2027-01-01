# Conception du chantier /oneshot `arenes-gameplay` : gimmicks, 7 arènes reconstruites, zones sûres en hauteur, nouveaux objets

Référence : fiche `.claude/oneshot/arenes-gameplay/fiche.md`. Ce document dit **quoi** (le jeu), **comment** (le code et les builds), **où ça peut casser** et **comment chaque critère de « fini » sera prouvé**. Il se termine par le découpage en tâches (16 au plus, sans fichier commun dans une même vague) et les questions réservées à Duncan.

Boussole appliquée à chaque choix : *est-ce que ça rend la minute de jeu plus intense, plus lisible et plus gratifiante ?* Concrètement : retour visuel et sonore à chaque action, déplacement rapide et vertical, retournements (prime, événements), moments visibles par toute l'arène, jamais de temps mort de plus de 8 s entre l'apparition et le premier contact.

Personne n'a joué à ce qui est décrit ici : tout reste à valider en jeu par Duncan.

**Révision 1 (2026-12-09)**, après les deux critiques (« designer de jeu nerveux » et « faisabilité/technique ») : les corrections sont faites dans le corps du texte et récapitulées au §17, avec les critiques écartées en partie et pourquoi. Le découpage du §15 est celui de cette révision.

---

## Livré (état au 2026-12-10, fin du chantier)

Tout ce document est codé sur `feature/arenes-gameplay` (commits `18fc0c6d` à `b9261924`, puis la vérification finale et ses corrections, `fe69f65b` à `260dad68`, contrôle 2 au commit `260dad68`). **Personne n'a joué** : les preuves sont des GameTests, des vérifications Python sur les `.nbt`, `/arene verifier` et des captures automatiques. Résultats chiffrés du contrôle 2 et ce qui se teste en jeu : [`passation-arenes-pvp.md`](passation-arenes-pvp.md), section 0 (0.3 pour les tests, 0.7 pour le jeu).

| Brique | Livré | Écart avec le texte ci-dessous, ou non prouvé |
|---|---|---|
| Fondations (§2) | `ArenaLayout`, `Gimmicks`, `ArenaEvents` (calendrier préavis/actif/repos), `ArenaDamageRules`, `ArenaTargets.fighters`, crochet d'apparition, 3 charges utiles réseau, `GimmickHudLayer` et ses `HudPart`, sons et sous-titres, config `arena` | aucun |
| Zones sûres et tremplins (§3) | 4 zones par arène, chacune avec guichet et guichetier ; dégâts bloqués dans les deux sens, tirs retirés, intrus renvoyé au point `sortie` ; `LaunchArc` (frottement du bloc sous la dalle pris en compte, `408bd255`) ; `/arene verifier` contrôle les zones et les pièges | sorties en `chute` pour le Piège et les Abysses ; la mesure réelle de l'arc en jeu (§3.3, preuve 2) n'est pas faite |
| Objectifs (§2.4) | `zone`, `porteur`, `porte`, avec gardes anti-farm et « pas d'adversaire : aucun gain » ; le gagnant d'une relique ne la reprend pas tout de suite (`173b8214`) | aucun |
| Objets communs (§5) | les 9 : tremplins, grappin et ancrages (28 à 122 par arène), prime, objectifs, récompenses de série (une seule fois par palier, `894b69e4`), éclats de vie, marqueur de touche, pièges à console, Frénésie | pièges hors du Piège : seules les Portes en ont (2) ; ni le Croissant ni le Feu |
| Croissant de glace (§4.1) | pistes de glisse, banquise, tour praticable, crevasses, 6 braseros, bastions à glissière ; recul ×1,8, vitesse au sprint sur la glace bleue, Blizzard, Feu de la tour qui garde son camp au chaud | captures du Blizzard et du grand feu regardées ; zones sûres capturées du dedans, face au guichetier (contrôle 2) |
| Feu (§4.2) | lave qui fait rebondir, Éruption (bombes visées seulement à découvert, `4f855f50`, et lave qui monte), cheminées, Forge qui donne la Lame en fusion | sorties de zone par tremplin déclaré dans la zone même ; Éruption et Forge capturées actives au contrôle 2 (bannière, objectif, Lame en fusion ; des flammes au premier plan masquent une partie de la vue), loges capturées du dedans ; sons de cheminée répétés (relecture) |
| Jungle suspendue (§4.3) | 4 nids sur piliers, 6 tremplins entre arbres, 90 ancrages, paravoile pour tous, Orage qui frappe le plus haut, Relique du Fromager | captures de l'Orage actif regardées (T9, pas redéclenché au contrôle 2) ; intérieur des nids encore capturé de l'extérieur, à travers la vitre ; relique qui peut être lâchée au-dessus du vide et lucioles absentes (relecture) |
| Piège (§4.4) | 6 pièges à console (11 consoles), Noyau sur la trappe, qui tue vraiment (`f6777750`), Surtension, clé du scientifique, cabines à sortie en chute | protection d'apparition gardée en tirant un levier et fléchettes sans vrai projectile (relecture de T5, non reprises) ; Surtension et trappe capturées actives, cabine encore capturée de l'extérieur, à travers la vitre |
| Portes (§4.5) | portails en Java qui gardent la vitesse (plafonnée, atterrissage amorti), Brouillage, Porte dorée qui projette au-dessus du carrefour, 4 balcons, 2 pièges à console | Brouillage et Porte dorée capturés actifs au contrôle 2, balcons capturés du dedans ; un réglage de la Porte dorée relevé comme sans effet (relecture de T6), corrigé après le contrôle 2 (`1de6755b`, GameTest compris) |
| Ténèbres (§4.6) | capteurs en Java, ondes de bruit (tout dégât fait par un joueur en émet une, `4b7268bb`), Panne, Flamme | Panne et Flamme capturées actives au contrôle 2 (écran noir, seule la Flamme visible), zones capturées du dedans |
| Abysses (§4.7) | cloches d'air au-dessus du dôme (sortie en chute), cape, trident d'Impulsion et grappin, courants, Maelström, Cœur qui pulse | à partir de 12 joueurs, le second emplacement actif du Cœur ne pulse pas (relecture) ; Maelström et Cœur capturés au contrôle 2, mais sans le HUD d'arène à l'écran (pas de bannière d'événement visible) ; zones capturées du dedans |
| Builds (§7) | 7 générateurs `atelier/scripts/arene_pvp_<id>.py`, `.nbt` dans `structure/arene/`, 7 fichiers `arene/<id>.json` complets et `"active": true` ; **0 bloc de commande** dans les 7 `.nbt` | captures sans shader : Iris est actif mais aucun pack n'est posé dans le client du worktree (Solas et Complementary absents, §16 question 10) |
| Modèles Blockbench (§11) | 15 `.bbmodel` dans `art/arene/`, exports dans `assets/interregne/` ; guichetier et coffre de largage en GeckoLib ; bannière branchée et voyants de console teintés (`b9261924`) | brasero éteint qui brille encore et levier hors de la zone de clic (relecture de T13, non repris) |
| Défauts des lots 1 à 4 (§8) | les 6 corrigés (`8fb3af62`) ; le kill de piège affiché et annoncé deux fois, corrigé ensuite (`a912eed4` : le fil garde la ligne à l'engrenage, l'annonceuse ne parle qu'une fois) | aucun |
| Interfaces (§12) | cibles UiShot de chaque élément, aux 3 tailles, et cible combinée `arene-hud-complet` ; contrôle 2 du 2026-12-10 (commit `260dad68`) : 120 captures, 0 ligne `!`, cible combinée comprise ; fil des kills au-dessus des sous-titres, kill de piège sur une ligne (`a912eed4`, `29c867eb`), pile du haut arrêtée au-dessus du viseur (`260dad68`) | aucun ; à `854x480@2`, `arene-hud-complet` reste dense |
| Tests (critère 10) | build, 630 JUnit et 276 GameTests verts, 3 passages sur 3 au commit `260dad68` (avec `PortesGimmick.java` modifié et non commité) ; `checkEnv` sans `PROBLÈME` | le merge `bb0f693a` et les commits suivants n'ont pas eu de contrôle complet ; les anciens tests des lots 1 à 4 jouent dans des Portes sans zones sûres (`openPlain`, passation 0.2) |
| Textes | les clés de secours (`translatableWithFallback`) sont rangées dans `fr_fr.json` et `en_us.json` | aucun |

---

## Retours 1 (2026-12-11) : suite au premier test de Duncan

Chantier `arenes-retours-1`, sur la même branche. Conception : `mod/docs/arenes-retours-1/conception.md` ; une page par zone dans `mod/docs/arenes-retours-1/`. **Personne n'a joué** : tout est à valider en jeu par Duncan. Les captures se prennent avec `atelier/scripts/controle-routeshot.sh` (copie versionnée du script, lancée depuis `mod/` sous `heavy.sh`).

| Point | Livré | Page |
|---|---|---|
| 1. Feu : Forge ardente | la Forge donne, avec la Lame en fusion, l'immunité à la lave et au feu, la marche sur la lave et des bombes qui poussent sans brûler ; effet `forge_ardente`, aura de braises ; passe RouteShot `forge-ardente` | `1-forge.md` |
| 2. Jungle : Bénédiction du Fromager | plus de punition pour le porteur : vitesse, saut, plané sans jauge, régénération, recul ×1,5, grappin sans recharge ; passe RouteShot `benediction` | `2-relique.md` |
| 3. Piège : pièges plus mortels | dégâts revus à la hausse, réglés dans la config | `3-pieges.md` |
| 4. Piège : presses | les marteaux des couloirs retombent en continu et tuent ; consoles réaffectées ; passe `piege-presses` | `4-presses.md` |
| 5 et 6. Piège : Noyau et Surtension | Surcharge du Noyau à la place de la clé, plateforme sous le capteur ; Surtension refaite (pièges automatiques, arcs, lampes, tapis) ; passes `piege-surtension` et `surtension` | `5-6-noyau-surtension.md` |
| 7 et 8. Abysses | courants sur les anneaux du build, Maelström sur toute l'arène ; passes `courants` et `maelstrom` | `7-8-abysses.md` |
| 9. Jauge d'Influence | jauge à l'écran, capture calculée côté client, « +N » volants vers le compteur ; UiShot aux 3 tailles | `9-jauge.md` |
| 10. Socles 50/50 et objets | une fois sur deux des munitions, sinon un objet ou un effet (5 objets, 3 effets) ; modèles Blockbench | `10-socles-objets.md`, `modeles-objets.md` |
| Textes | clés `fr_fr.json` et `en_us.json` de toutes les `translatableWithFallback` du chantier, onglet « Arène », effets, objets, textes d'effet des objectifs (Noyau, Forge, Relique) | cette section |

Écarts connus : `ItemClientParts.bonusEffect` ne connaît pas encore le type `forge_ardente` (icône par défaut au HUD) ; `mod/tools/captures-arenes/{feu,jungle,piege}.txt` se régénèrent avec les trois générateurs (`atelier/scripts/arene_pvp_<arene>.py`) pour porter les passes nouvelles et la commande `gimmick surcharge`.

---

## Arriver et revenir (2026-12-31) : règles changées

Décisions de Duncan, chantier `arenes-arrivee`. **Elles remplacent ce que disent les sections plus bas.**

| Sujet | Règle |
|---|---|
| **Salle de départ** | On y reste le temps qu'on veut : plus d'éjection, plus de compte à rebours, plus de tic-tac. Le HUD dit seulement « Zone sûre ». Les réglages `safeZoneSeconds` et `safeZoneMenuExtraSeconds` n'existent plus ; un ancien fichier de config qui les contient est nettoyé tout seul au démarrage. |
| **Faim** | Supprimée en arène : barre cachée, jamais de perte, rien à manger (les baies de la Jungle ne se cueillent pas). La faim d'avant est rendue à la sortie. Code : `arena/ArenaFaim`, `client/arena/FaimCachee`. |
| **Soin naturel** | Un demi-cœur par seconde après 8 s sans prendre ni donner de coup. Tout dégât reçu compte (chute, feu, lave, poison) ; un coup donné compte aussi par un projectile, un sort ou un soldat à soi. |
| **Cœurs** | Ils ne donnent plus ni faim ni saturation ; leurs orbes filent toutes vers la barre de vie. |
| **Réapparition** | 5 s (`reapparitionSeconds`), avec le build qu'on portait. |
| **Guichet** | Le guichetier de sa salle ouvre les seize builds, tant qu'on est dans la salle et près de lui : on en équipe autant qu'on veut, sans délai. Les deux builds de sa classe sont donnés. Les autres se débloquent **une fois pour toutes** avec l'Influence de la ville (`arena.buildUnlockPrice`, 50). Chaque build s'**améliore une fois** (niveau 2, `arena.buildUpgradePrice`, 100), ceux de sa classe aussi. Règles : `docs/mode-pvp.md`, §4. |
| **« Mon équipement »** | Sans build, on se bat avec une **copie** incassable de ce qu'on portait en entrant ; les vraies affaires restent à l'abri. Armure sans arme : l'épée et l'arc du kit de base en plus. Ni arme ni armure : le kit de base entier. « Reprendre mon équipement » (bouton de l'inventaire) marche partout dans l'arène, combat compris ; remettre un build demande le guichetier. |
| **Le mot à l'écran** | Le joueur ne lit que « kit ». « Build » reste dans le code, les fichiers, les commandes `/arene dev` et ces documents. |
| **« Changer de kit »** | Dessiné sur le HUD au-dessus du guichetier (`client/arena/EtiquetteGuichet`), dans sa salle et à moins de 12 blocs : l'étal ne le grise plus, le bord de l'écran ne le coupe plus, une flèche dit de quel côté se tourner. |
| **Repères des salles** | Un drapeau à la couleur de la salle remplace la balise du toit (Ténèbres : bannière sous le balcon ; Abysses : drapeau et bannière sous la salle). |

## L'écran de match (2027-01-01) : règles changées

Conception : `docs/oneshot/arenes-combat-conception.md`, §8. **Elle remplace ce que disent les sections plus bas.** Les durées actives et les règles des événements ne changent pas.

| Sujet | Règle |
|---|---|
| **Préavis** | 10 s pour tous les événements, Ténèbres et Frénésie comprises (`arena.eventNoticeSeconds`). Le repos commence toujours à la fin de l'événement : le cycle s'allonge d'autant. Le Feu ne descend jamais sous 8 s. |
| **Son du préavis** | Un seul par événement : le sien, ou `arene.evenement.preavis` s'il n'en a pas (Brouillage). Puis un tic par seconde (`arene.evenement.tic`), joué par l'écran du joueur avec le chiffre affiché. |
| **Prochain événement** | Toujours connu du joueur, sauf pendant un événement actif. Celui qui tombe en premier ; à égalité, le premier déclaré. |
| **Coffre** | Le joueur reçoit sa place et l'heure où il s'ouvrira dès l'annonce : 10 s de lumière puis environ 9 s de chute, ou 10 s de fissures puis 1 s de sortie dans les arènes fermées. Ouvert, il est encore signalé 3 s. |
| **Textes retirés** | Le grand titre « SURCHARGE » (l'annonce de capture dira à chaque camp ce que le Noyau change), et les lignes de la barre d'action qui répétaient une plaque de bonus ou l'annonce de capture : Lame en fusion, Faveur du Cœur, Feu de la tour. Les consignes de froid du Croissant restent. |

**Ce que le serveur envoie.** `arena/match/ArenaMatchInfo` remplit `extra` d'`ArenaGimmickPayload` avec les clés de `arena/match/MatchKeys` : `prochain`, `preavis`, `coffres`, `gainObjectif`, `gainKill`, `dedans`. Les heures sont des heures de jeu (`gameTime`), jamais un temps restant. `ArenaEvents.push` ne renvoie pas un état où seuls les comptes à rebours ont avancé : au repos, rien ne part. Un état part aussitôt quand un événement change de phase, quand un coffre est annoncé, atterrit ou s'ouvre, et quand un camp entre dans un cercle ou en sort. Pendant une capture, une relique portée ou une porte ouverte, il en part au plus un par seconde.

**Essayer.** `/arene dev match <état>` : `repos`, `preavis`, `actif`, `libre`, `moi`, `ennemi`, `pris`, `largage`, `coffre`, et `etat` qui écrit ce que le joueur reçoit. Tout se passe pour de vrai ; « contesté » demande deux joueurs.

Preuves : `ArenaMatchInfoTest`, `ArenaEventClockTest`, GameTests `ArenaMatchTests` (lisent les paquets reçus par le joueur).

## Retours 3 (2026-12-14) : règles changées

Décisions des retours de Duncan, fiche `.claude/oneshot/arenes-retours-3/fiche.md`, comment les coder : `docs/oneshot/arenes-retours-3-conception.md`. **Elles remplacent ce que disent les sections plus bas.** Ce qui est réellement codé et prouvé se lit dans les pages de [`arenes-retours-3/`](arenes-retours-3/index.md). Personne n'a joué.

| Sujet | Règle |
|---|---|
| **Un seul bonus de soin : les cœurs** | Cœur rouge : 3 cœurs, Vitesse I 4 s, recharges réduites de moitié. Cœur doré, plus rare : 6 cœurs, absorption 10 s, Vitesse II 4 s, recharges à zéro. **Toujours ramassés**, même à pleine vie. Ils remplacent les éclats de vie des socles, la ration, le pain des kits et les cristaux de recharge (leur effet Boost est passé sur les cœurs). Petit socle : cœur 75 % (dont doré `hearts.goldPercentSmall`), objet 25 % ; gros socle : cœur 60 % (dont doré `hearts.goldPercentLarge`), objet 40 % ; socles de bonus inchangés ; Frénésie et socles `fixe` de cristal : cœur rouge. |
| **Éclats des morts** | Même entité, dessinée en cœur rouge, avec l'effet du cœur rouge, ramassée même à plein. Le réglage `lifeShardHealth` (4) disparaît ; `lifeShardSeconds` reste. |
| **Ramasser** | Flash coloré au bord de l'écran, icône et nom sous le viseur, son de la famille ; pour un cœur, des orbes filent du socle vers la barre de vie, qui grossit un instant. |
| **Feu : la lave inonde le sous-sol** | Pendant l'Éruption, la lave monte couche par couche dans le sous-sol (boîte `gimmick.crue`, y 65 à 89) jusqu'à `feu.floodTop` (78 ; le sol de jeu est à 86), une couche toutes les `feu.floodLayerTicks` (moins si l'événement est court), puis redescend ; montée et descente finissent avec l'événement. La lave posée ne coule pas, les cheminées restent sèches. Un joueur sous la lave ou sans rive prend au plus un rebond, puis l'évent le plus proche le recrache en surface. Le monde est remis tel quel à la fin, à la fermeture et à l'arrêt. |
| **Arènes fermées : le coffre surgit du sol** | Abysses, Piège, Ténèbres : mêmes rythme, contenu et annonces que les largages (et `/essai largage`). Le sol se fend, fumée épaisse et colonne de lumière 10 s, puis le coffre sort ; même ouverture qu'un largage. Aucun bloc changé. Il n'y a plus de socle doré (retiré le 2026-12-15). |
| **Ténèbres : la Panne** | Presque aveugle, avec ou sans shader : noir progressif de 2 à 3,5 blocs. Près de la Flamme ou avec sa vue : 16 blocs, teinte chaude. Les ondes de bruit se voient par-dessus le noir. Le clignotement de préavis reste, le brouillard et le voile de la Panne sont retirés. |
| **Zones à capturer** | Sol teinté qui suit le relief, paroi lumineuse translucide, liseré, colonne centrale coupée au premier plafond, teinte au bord de l'écran quand on est dedans. Or pâle : libre ; vert : à moi ; rouge : à l'ennemi ; orange clignotant : contestée. Les volutes disparaissent. Une zone n'est jamais posée sur une case noyée par la lave, et une zone que la lave recouvre se déplace aussitôt. |
| **Faisceaux** | Un faisceau de socle ou de zone s'arrête sous le premier bloc plein au-dessus (barrières et blocs de lumière ignorés, eau et lave traversées). |
| **Jauge d'Influence** | Pendant une capture, elle glisse au centre haut, au-dessus du viseur, s'étend, puis revient ; elle ne recouvre ni l'annonce de série ni la barre de capture. |
| **Multi-éliminations** | 4 : « QUADRUPLÉ » ; 5 : « QUINTUPLÉ » ; 6 et plus : « SEXTUPLÉ » (voix de l'annonceuse assortie, variantes ennemies). Les montants d'Influence ne changent pas (6 et plus paient comme un quintuplé). |
| **Sons** | Aucun bruit d'objet cassé en arène. Les annonces, événements, objectifs, primes, séries, kills, largages et ramassages ont des bruitages à nous ; les sons de matière (pas, pistons, enclumes des pièges, objets lancés) restent ceux du jeu. Aucun son de ces clés n'est joué à une hauteur hors de 0,8 à 1,25. |
| **Réglages nouveaux** | `arena.hearts.goldPercentSmall` 8, `goldPercentLarge` 25 ; `arena.feu.floodTop` 78, `floodLayerTicks` 40 ; `arena.abysses.capeSwimFactor` 1.5 (la Faveur du Cœur accélère aussi la nage de la cape lestée). |

---

## 0. État de départ (constaté dans le code, worktree `feature/arenes-gameplay`)

- La branche part de `feature/mode-pvp` (dernier commit `a8e6d83a`). **`origin/main` n'y est pas encore mergé** (200 commits de retard) : c'est la tâche T0. Les conflits attendus sont ceux de la fiche (`CLAUDE.md`, `mod/env.gradle`, `mod/env/mods.txt`, `InterregneMod.java`) ; `git diff` signale aussi `cite/eglise/PortalConfig.java`, présent seulement sur `main` (pas de conflit, juste à compiler).
- Code d'arène : `mod/src/main/java/fr/kodistan/interregne/arena/` (46 classes, ~10 800 lignes) et `client/arena/`. Points d'extension existants, à réutiliser tels quels :
  - `ArenaRuntime` : crochets d'ouverture, de fermeture, installations (`ensureFixtures`, idempotent, ne charge aucun tronçon) et minuteries (ne tournent que si quelqu'un joue) ;
  - `ArenaRegistries` : une classe « parts » par fonctionnalité, chacune avec ses `DeferredRegister` (règle du chantier `mode-pvp` : deux tâches parallèles ne touchent jamais le même fichier) ;
  - `ArenaCommands` : sous-commandes `/arene dev …` inscrites depuis les parts (`DEV`) ;
  - `ArenaScoring.objective(joueur, id, points)` : point d'entrée des objectifs, prévu pour ce chantier, jamais appelé ;
  - `ArenaHud` (fournisseurs d'état), `ArenaEventPayload` (fil et annonces), `ArenaSounds` (événements `arene.*` sans registre partagé) ;
  - `ArenaCombat.onIncomingDamage` (garde de dégâts, priorité la plus haute) et `ArenaCombat.author` (remonte au joueur derrière un projectile, un sort, un soldat) ;
  - `ArenaVerifier` (`/arene verifier`), `ArenaImporter` (pose à chaque ouverture, filtre de blocs de commande), `Arenas` (lecture des fichiers d'arène).
- Données : `data/interregne/arene/<id>.json`. Seules les Portes sont `"active": true` ; les 6 autres n'ont que couches, apparitions de fiche et `mortSous`. Le champ `objectifs` est lu comme une liste JSON brute, sans usage.
- `ArenaDefinition` est un **record** construit directement par les GameTests (`ArenaPickupTests.arena(...)`, etc.) : lui ajouter un champ casserait tous ces appels. D'où le record séparé `ArenaLayout` (§2.1).
- Grappin, cape lestée et paravoile sont dans le mod `donjon` (jar `atelier/exports/donjon-4.10.2.jar`, déclaré `both` dans `mods.txt`, **absent de la cible `gametest`**). Le crochet ne tient qu'aux blocs du tag `donjon:ancrages` (bloc `donjon:ancrage`), portée 30 blocs. La cape est un **accessoire** (`AccessoryItem`, Accessories), pas une pièce d'armure : elle ne prend pas la place du plastron du kit.
- Générateurs `atelier/scripts/{croissant,feu2,jungle,piege,portes,tenebres,abysses}.py` : autonomes (aucune lecture de monde), écrivent `atelier/exports/<nom>.nbt` et, seulement si la save locale existe, une copie dans son datapack. Vérificateurs existants : `verif_acces.py` (parcours en largeur à pied, échelles, lianes, colonnes de bulles), `verif_air.py`, `verif_bruit.py`, `verif_portes.py`, `verif_grappin.py`.
- Les arènes posées aujourd'hui reposent sur des **blocs de commande** (portails des Portes, pièges du Piège, capteurs des Ténèbres, Cœur des Abysses), filtrés par `ArenaCommandFilter` et inactifs sur un serveur dédié sans `enable-command-block=true`.
- `sounds.json` : 6 sous-titres pour 25 événements `arene.*` (défaut connu n° 6).
- Dimension `arene_nuit` (`ambient_light` 0) : utilisée par les seules Ténèbres.

---

## 1. Ce qu'on livre, en une page

| Brique | En jeu | Où dans le code |
|---|---|---|
| **Zones sûres en hauteur** (4 par arène) | balcon fermé en surplomb, guichet et guichetier dedans, aucun dégât ni tir, sortie par tremplin quand on veut, impossible d'y remonter | `arena/ArenaSafeZones`, `arena/ArenaLaunch` |
| **Tremplins** | dalle qui projette sur une trajectoire calculée vers un point d'atterrissage, atterrissage sans dégât de chute | `arena/ArenaLaunch`, bloc `interregne:arena_launchpad` |
| **Grappin partout** | chaque joueur a le grappin du mod `donjon`, points d'ancrage répartis dans les 7 arènes | `arena/ArenaEquipment`, champ `equipement` |
| **Objectifs** | « roi de la colline » (zone à tenir), relique à porter, porte à franchir : flèche au bord de l'écran, barre de capture, annonce à toute l'arène | `arena/objective/` |
| **Prime sur le leader** | le joueur en série de 5 ou plus porte une couronne visible de partout ; l'abattre déclenche une annonce à toute l'arène et un soin complet pour le tueur (l'Influence reste celle du « shutdown » existant, aucun montant en plus) | `arena/ArenaBounty` |
| **Récompenses de série** | à 3, 5 et 7 kills d'affilée, un bonus immédiat (Hâte, munitions pleines, soin complet), jamais un gros bonus | `arena/ArenaStreakRewards` |
| **Éclats de vie** | chaque victime lâche un éclat qui rend 4 points de vie au premier qui passe dessus (retours 3 : un cœur rouge, voir en tête) | `arena/ArenaLifeShards`, entité `arena_life_shard` |
| **Marqueur de touche et son de kill** | croix sur le viseur à chaque coup porté, son « ding » distinct au kill | `network/ArenaHitPayload`, `client/arena/parts/HitMarkerParts` |
| **Pièges activables** | consoles à levier qui déclenchent un piège à distance (trappe, marteau, fléchettes, gaz, ressort), avec 1 s de signal rouge avant l'effet ; kill crédité à qui a tiré le levier | `arena/ArenaTraps`, bloc `interregne:arena_console` |
| **Frénésie** | événement commun annoncé : 15 s de munitions pleines et recharges à zéro, cristaux des socles rechargés (pas les bonus) | `arena/gimmick/ArenaFrenzy` |
| **7 gimmicks** | une règle permanente, un événement périodique annoncé, un objectif par arène (§4) | `arena/gimmick/<Id>Gimmick`, `client/arena/gimmick/<Id>Fx` |
| **7 builds reconstruits** | générateurs Python versionnés, `.nbt` dans le mod, `arene/<id>.json` complets et actifs | `atelier/scripts/arene_pvp_<id>.py` |
| **Modèles Blockbench** | batte, socle, cristaux, coffre, bannière, guichetier, tremplin, console, relique, Flamme, éclat de vie, couronne, bombe de lave, cadre de la Porte dorée, brasero | `art/arene/*.bbmodel`, `assets/interregne/…` |
| **Défauts des lots 1 à 4** | les 6 de la fiche | classes existantes concernées (§8) |

Aucun **montant d'Influence** nouveau : les objectifs paient le montant existant `influenceObjectiveDefault` par l'entrée déjà prévue `ArenaScoring.objective`, avec des gardes anti-farm (§2.4) ; la prime ne paie rien de plus que le « shutdown » existant. La **cadence** des objectifs (une capture, une tenue de relique de 30 s) est une décision de Duncan (§16, question 1).

---

## 2. Architecture

### 2.1 Données d'arène : `ArenaLayout`, à côté d'`ArenaDefinition`

`ArenaDefinition` ne change pas (les GameTests le construisent à la main). Un second record, **`arena/ArenaLayout`**, est lu dans le même fichier JSON par `Arenas` (même passage de rechargement), rangé dans une table `ArenaLayouts.get(id)`, avec `ArenaLayouts.override(id, layout)` pour les GameTests. Un fichier sans ces champs donne un `ArenaLayout.EMPTY` : les Portes actuelles et les tests existants continuent de marcher.

Champs nouveaux (format complet en §9) : `zonesSures`, `tremplins`, `equipement`, `gimmick` (type + positions propres à l'arène), `objectifs` (déjà présent, désormais typé), `ancrages` (liste informative, contrôlée par `/arene verifier`).

`ArenaDefinition.openable()` reste la règle de la rotation ; `ArenaVerifier` ajoute les contrôles des zones sûres (§3.6). Une arène `active` sans ses 4 zones sûres est refusée par `/arene verifier` (pas par la rotation : on ne veut pas qu'une erreur de donnée ferme l'arène du jour sans bruit, le journal le dit à l'ouverture).

### 2.2 Gimmicks : une interface, un fichier par arène

```java
public interface ArenaGimmick {
    default void onOpen(ServerLevel level, ArenaDefinition arena, ArenaLayout layout) {}
    default void onClose(ServerLevel level, ArenaDefinition arena, ArenaLayout layout) {}   // remet les blocs changés
    default void tick(ServerLevel level, ArenaDefinition arena, ArenaLayout layout, List<ServerPlayer> fighters) {} // ArenaTargets.fighters
    List<ArenaEventSpec> events();                          // événements périodiques (id, période, préavis, durée)
    default void onEventPhase(ServerLevel level, ArenaDefinition arena, ArenaLayout layout, String event, Phase phase) {}
    default void devTrigger(ServerLevel level, ArenaDefinition arena, ArenaLayout layout, String what) {} // /arene dev evenement
}
```

- `arena/gimmick/Gimmicks` : table `type → instance`, écrite **une fois** par la tâche Fondations avec les 7 types (`glace`, `feu`, `jungle`, `piege`, `portes`, `tenebres`, `abysses`) pointant sur des classes **vides** que chaque tâche d'arène remplit. Branchée sur `ArenaRuntime` (crochets d'ouverture/fermeture, minuterie) par Fondations ; les tâches d'arène n'éditent que leurs fichiers.
- **Un fichier « parts » par arène**, créé vide par Fondations et déjà appelé depuis `ArenaRegistries` et `ArenaClientParts` : `arena/gimmick/<Id>Parts` (ses `DeferredRegister` : entité bombe de lave, objets relique et Flamme, bloc brasero, cadre de la Porte dorée… ; ses sous-commandes `/arene dev` ; ses écouteurs) et `client/arena/gimmick/<Id>ClientParts` (rendus, gestionnaire d'effets). Aucune tâche d'arène n'édite donc un registre commun.
- **Règle de ciblage commune** : `ArenaTargets.fighters(level, arena)` (Fondations) = joueurs en session, **vivants** (pas `ArenaDeath.isDead`), **hors zone sûre** (prédicat inscrit par la tâche zones sûres, faux par défaut) et **dans la boîte**. C'est la liste passée à `tick` et la seule qu'un gimmick utilise pour viser, aspirer ou frapper (foudre de la Jungle, Maelström, bombes). Les morts (caméra immobile à `vueMort`) et les joueurs en zone ne sont jamais déplacés ni visés.
- `arena/gimmick/ArenaEvents` : l'ordonnanceur commun. Pour l'arène ouverte, il tient un calendrier : **préavis** (10 s, annonce + compte à rebours + un son, puis un tic par seconde), **actif** (durée), **repos** (période ± 20 %, tirée au hasard). Deux événements ne se chevauchent jamais (l'événement d'arène et la Frénésie commune passent l'un après l'autre). Il pousse l'état au HUD et appelle `onEventPhase`. Logique pure (`ArenaEventClock`) testée en JUnit.
- Ce que les gimmicks touchent dans le monde (lave qui monte, planchers de trappe) est **noté et remis** dans `onClose`. Fondations appelle `onClose` aussi depuis **`ServerStoppingEvent`** (avant la sauvegarde des niveaux), pas seulement depuis `ServerStoppedEvent` (après la sauvegarde, trop tard). Et chaque gimmick remet l'**état de repos** dans `onOpen` (lits de lave à leur niveau bas, planchers fermés), de façon idempotente : l'état est propre même si `ARENA_AUTO_IMPORT` est coupé et que l'arène n'est pas reposée. Aucun gimmick ne pose de bloc hors de volumes déclarés dans le JSON (la Flamme n'utilise plus de blocs de lumière, §4.6).
- Toute entité nouvelle (éclat de vie, bombe de lave, relique et Flamme au sol) est **jamais sauvée** (`shouldBeSaved` faux), comme le coffre et les soldats. Tout modificateur d'attribut posé par un gimmick porte un id `interregne:arene_…`, pour que `ArenaSessions.removeArenaModifiers` le retire à la mort, à la sortie et après un crash. Les effets de gimmick (Darkness de la Panne, Respiration aquatique des Abysses) sont **réappliqués chaque seconde** tant qu'ils valent, puisque mort et réapparition font `removeAllEffects`.
- Écouteurs propres à un gimmick (recul de la Glace, contact de la lave…) : `@EventBusSubscriber` dans la classe du gimmick elle-même, avec une garde « l'arène ouverte est la mienne et la victime est en partie ». Aucun fichier partagé à éditer.

### 2.3 Règles de dégâts : un point d'accroche dans `ArenaCombat`

Fondations ajoute à `ArenaCombat.onIncomingDamage`, après les gardes existantes, un appel à **`ArenaDamageRules.cancel(victim, source)`** : une liste de prédicats inscrits par les fonctionnalités (zones sûres, pièges, gimmicks). Le prédicat reçoit la source entière ; c'est lui qui choisit entre l'auteur **direct** (`source.getDirectEntity()`) et l'auteur remonté (`ArenaCombat.author`, qui passe d'un soldat à son maître) : les zones sûres ne regardent que l'auteur direct (§3.2). Ainsi la tâche « zones sûres » n'édite pas `ArenaCombat`. Même principe pour un multiplicateur de dégâts (`ArenaDamageRules.scale`) utilisé par la Forge du Feu.

### 2.4 Objectifs : `arena/objective/`

- `ArenaObjectives` lit `layout.objectifs()` et gère les objectifs **actifs** de l'arène ouverte. Trois types, assez pour les 7 arènes :
  - **`zone`** (roi de la colline) : cylindre (centre, rayon, hauteur). Un seul camp dedans : la barre monte (`captureSeconds`, adapté au nombre de joueurs, §6) ; deux camps : **contestée**, la barre gèle et clignote ; personne : elle redescend lentement. Capture : annonce à toute l'arène (« Le Brasier est à Duncan »), paiement (ci-dessous) pour chaque joueur du camp présent, effet propre à l'arène (§4), puis la zone se déplace vers un autre emplacement de la liste après `respawnSeconds`. Une zone non prise en 45 s se déplace aussi.
  - **`porteur`** (relique) : un objet qu'on ramasse en passant dessus ; le porteur est visible de tous (effet propre à l'arène) et chaque **tenue de 30 s** (`carrierHoldSeconds`) compte comme une capture (annonce, paiement, puis la relique repart à sa base : on la reprend, on ne la garde pas indéfiniment). Il lâche la relique à sa mort (elle reste 10 s au sol puis revient à sa base). **À la sortie de l'arène** (déconnexion, commande, fermeture), un crochet `ArenaSessions.addExitHook` posé par `ArenaObjectives` la renvoie aussitôt à sa base : jamais de porteur absent.
  - **`porte`** (passage unique) : un volume qui s'ouvre à un des emplacements, le premier qui le traverse gagne (paiement + récompense) puis il se referme.
- **Paiement et gardes anti-farm.** Un objectif paie par `ArenaScoring.objective(joueur, id, points)`, au montant existant `influenceObjectiveDefault` (rien de nouveau dans `Config`). Fondations ajoute à `ArenaScore.objective` les gardes qui manquent aujourd'hui et qui existent pour les kills : joueur non inactif, et **au moins un joueur actif d'un autre camp dans l'arène** au moment de la capture. Sans adversaire, la capture se joue (barre, annonce, effet) mais ne paie rien, et le HUD le dit (« pas d'adversaire : aucun gain »). Débit maximal par joueur, au défaut : une capture de zone toutes les ~26 s au mieux (capture 6 s + déplacement 20 s), une tenue de relique toutes les 30 s : du même ordre qu'un kill toutes les 30 s. La cadence reste une question pour Duncan (§16, 1).
- Les objectifs se déclarent avec `id`, `type`, `positions` (une liste : l'objectif tourne entre elles), `points` (0 = `influenceObjectiveDefault`), et des options par type. Les gimmicks peuvent modifier un objectif en cours (ex. l'Orage de la Jungle frappe le porteur).
- `/arene dev objectif <id> [capturer]` fait apparaître ou capture tout de suite.

### 2.5 Réseau et HUD

- **`network/ArenaGimmickPayload`** (serveur → joueurs de la dimension), envoyé à chaque changement et au plus une fois par seconde pendant une capture (un compte à rebours qui avance n'est pas un changement) : événement (id, phase, ticks restants, durée), objectifs (id, type, position, progression 0-1, camp qui tient, contestée, « sans gain »), prime (UUID, nom, série), à l'abri dans sa salle ou non. Les comptes à rebours sont interpolés côté client.
- **`network/ArenaFxPayload`** (serveur → un joueur ou toute la dimension), générique, pour que les arènes n'aient jamais à inscrire de charge utile : `(arène, sorte, points: List<Vec3>, couleur, ticks, force)`. Côté client, `GimmickFx.handle` aiguille vers le gestionnaire inscrit par `<Id>ClientParts` pour cette arène. Exemples : ondes de bruit des Ténèbres (envoyées **par joueur**, aux seuls ennemis à portée), ombres d'impact des bombes, traînées de portail, éclair de la pulsation.
- **`network/ArenaHitPayload`** (serveur → frappeur) : coup porté (normal, critique, kill), pour le marqueur de touche.
- `ArenaEventPayload.Kind` gagne `OBJECTIVE`, `BOUNTY`, `EVENT`, `TRAP_KILL` (fil des kills et annonces). L'énumération est sérialisée par son rang : on **ajoute à la fin** pour ne rien décaler.
- Client : une couche **`client/arena/GimmickHudLayer`** (créée par Fondations, au-dessus de `arena_hud`) qui dessine une liste de **`HudPart`** inscrites par chaque fonctionnalité dans **son propre fichier** : `SafeZoneHud`, `ObjectiveHud`, `EventBannerHud`, `BountyHud`, `HitMarkerHud`. Toutes les charges utiles de ce chantier (`ArenaGimmickPayload`, `ArenaHitPayload`, `ArenaFxPayload`) sont inscrites par Fondations dans `ArenaNetwork` ; aucune autre tâche ne l'édite. `ArenaHudLayer` (lots 1 à 4) n'est édité que par la tâche des défauts.
- Effets visuels propres à une arène (brouillard du Blizzard, clignotement des Ténèbres, teinte de l'Éruption) : `client/arena/gimmick/<Id>Fx`, abonnés aux événements client de NeoForge (`ViewportEvent.RenderFog`, `ComputeFogColor`, `ClientTickEvent`) avec la garde « dans l'arène `<id>` ». Un fichier par arène.

### 2.6 Sons

Tous les événements nouveaux (`arene.tremplin`, `arene.zone.repousse`, `arene.objectif.capture`, `arene.objectif.conteste`, `arene.prime`, `arene.serie.recompense`, `arene.eclat`, `arene.touche`, `arene.kill`, `arene.piege.signal`, `arene.piege.<type>`, `arene.evenement.preavis`, `arene.frenesie`, puis par arène : `arene.glace.blizzard`, `arene.feu.eruption`, `arene.feu.lave`, `arene.jungle.orage`, `arene.portes.passage`, `arene.portes.brouillage`, `arene.tenebres.panne`, `arene.tenebres.bruit`, `arene.abysses.maelstrom`, `arene.abysses.pulsation`) sont écrits **en une fois** par Fondations en tête de `sounds.json`, avec **un sous-titre chacun** (et ceux des 25 existants : défaut n° 6), pointant vers des sons du jeu de base. Rien n'est téléchargé (hors périmètre). Une tâche d'arène n'ajoute **aucun** événement sonore : elle prend dans cette liste.

**Textes.** Fondations écrit en une fois toutes les clés de langue prévues ici (fr et en). Si une tâche a besoin d'un texte de plus, elle utilise `Component.translatableWithFallback(clé, texte français)` : jamais de clé brute dans une capture, et T15 range ces clés dans les fichiers de langue. Les clés de l'annonceuse `evenement_<id>`, `objectif_<id>`, `prime` sont réservées : texte seul tant que Duncan n'a pas de clip.

### 2.7 Commandes de développement

Chaque fonctionnalité inscrit ses sous-commandes dans `ArenaCommands.DEV` depuis ses parts : `/arene dev evenement <id> [preavis|actif|fin]`, `/arene dev objectif <id> [capturer]`, `/arene dev prime`, `/arene dev serie <n>`, `/arene dev piege <id>`, `/arene dev tremplin <n>`, `/arene dev frenesie`, `/arene dev eclat`. C'est ce qui permet les captures « gimmick en action » sans personne au clavier (RouteShot `commands=`).

---

## 3. Zones sûres en hauteur

### 3.1 En jeu

À chaque point cardinal, un **balcon fermé** en surplomb de l'arène, 10 à 16 blocs au-dessus du sol de jeu : toit, vitres sur l'arène (on voit tout, on prépare son plan), le comptoir du guichet avec son guichetier, le point d'apparition au fond. Une seule ouverture, côté arène, avec un **tremplin** (ou une **chute** : trappe verticale, §3.3) au seuil. On apparaît, on choisit son kit, on saute : 2 s de vol, atterrissage au cœur de l'action, sans dégât de chute.

- **Aucun dégât, dans les deux sens** : un joueur dans la zone n'en reçoit aucun (mêlée, flèche, sort, zone d'effet, chute, piège, bombe, lave) et n'en inflige aucun.
- **Pas de tir depuis la zone** : tout projectile lancé par un joueur qui s'y trouve est retiré à sa création (flèche, trident, boule de sort, crochet du grappin) ; une utilisation d'objet d'arme est refusée (clic droit d'arc, bâton, batte, bannière) ; seul le guichetier reste utilisable.
- **On y reste le temps qu'on veut** : aucune éjection (décision de Duncan du 2026-12-31 ; avant, le tremplin éjectait au bout du délai).
- **Personne n'y monte depuis l'arène** : on n'entre dans une zone **qu'en y apparaissant** (première entrée dans l'arène comprise). Un joueur qui y pénètre autrement (grappin, Rage, batte, tremplin mal visé, allié compris) est **expulsé par téléportation** au point `sortie` de la zone (juste dehors, devant l'ouverture, au-dessus du vide ou de la glissière), puis reçoit une petite poussée vers l'arène ; particules de champ de force, son « bzzt », message une fois. La téléportation ne bute pas contre les murs d'un balcon fermé, contrairement à une vitesse imposée, et elle se vérifie en GameTest. Un intrus n'est **pas** protégé (seuls les joueurs `allowed` le sont). Un crochet de grappin ou un projectile venu de dehors qui entre dans la zone disparaît.
- **Protection d'apparition** : les 3 s de protection (lot 1) partent **à la sortie de la zone**, plus à l'apparition. On atterrit protégé, et la protection saute toujours au premier coup donné.
- **Changement de kit au guichet** : permis **tant qu'on est dans la zone en joueur `allowed`**, sans délai entre deux changements. `ArenaLoadout.setCounterRule` porte la règle (défaut : `justAppeared`, pour une arène sans zone sûre) ; les zones sûres y inscrivent « `allowed` et dans la zone » depuis leurs parts.

### 3.2 Comment

- `arena/ArenaSafeZones` : pour l'arène ouverte, les 4 volumes `zonesSures` (boîtes alignées sur les blocs). État par joueur dans la session : `inZone` (côté) et `allowed` (vrai à l'apparition, faux dès qu'il sort ; jamais remis à vrai autrement). Une minuterie par tick (4 boîtes, coût négligeable) : repousse les intrus, retire les entités étrangères (crochet, projectile) dont la boîte touche la zone.
- Dégâts : un prédicat dans `ArenaDamageRules` annule si **la victime est un joueur `allowed` dans sa zone**, ou si **l'auteur direct** (`source.getDirectEntity()`, donc le joueur qui frappe en mêlée) est un joueur dans une zone ; quelle que soit la source sauf `BYPASSES_INVULNERABILITY` (le vide, inaccessible depuis une zone fermée). On ne remonte **pas** au maître d'un soldat ni au lanceur d'un projectile ou d'un nuage : les renforts continuent de se battre pendant que leur maître est au balcon, et une flèche ou un piège lancé juste avant la mort de son auteur fait ses dégâts normalement (les tirs depuis la zone sont de toute façon impossibles, ci-dessous). Les effets nocifs appliqués à un joueur `allowed` en zone sont refusés (`MobEffectEvent.Applicable`), sauf ceux d'un gimmick qui touchent toute l'arène par conception (Darkness de la panne des Ténèbres, §4.6), pour que personne ne profite de la zone pour s'y soustraire.
- Projectiles : `EntityJoinLevelEvent` sur tout `Projectile` (et le crochet du mod `donjon`, reconnu par son type `donjon:crochet` sans dépendance de compilation) dont le propriétaire est en zone : annulé. Spell Engine : ses sorts passent par des projectiles ou des dégâts attribués au lanceur ; les deux chemins sont couverts. Les utilisations d'objet sont refusées par `PlayerInteractEvent.RightClickItem` et `LivingEntityUseItemEvent.Start` (sauf nourriture).
- **Apparition** : Fondations ajoute **un seul crochet d'apparition**, `ArenaSessions.addAppearHook`, appelé aux deux endroits où un joueur est posé à un point d'apparition : **`ArenaSessions.enter`** (première entrée : juste après `teleportTo`, avant `giveBaseKit`) et **`ArenaDeath.respawn`**. `ArenaSafeZones` s'y inscrit pour poser `allowed` ; `ArenaEquipment` aussi, pour donner l'équipement d'arène. La protection d'apparition : Fondations rend public `ArenaDeath.startProtection(joueur)` ; `ArenaSafeZones` l'appelle quand le joueur sort de sa zone.
- Le grappin : à la mort et à la sortie, un crochet (`addDeathHook`, posé par `ArenaEquipment`) retire les entités `donjon:crochet` dont le propriétaire est ce joueur, pour qu'un mort accroché ne soit pas tiré hors de sa caméra.

### 3.3 Tremplins : `arena/ArenaLaunch`

- Bloc `interregne:arena_launchpad` (dalle basse, flèche lumineuse, modèle Blockbench) posé par le **build** (il fait partie du `.nbt`), et entrée `tremplins` du JSON qui donne, pour chaque position, le **point d'atterrissage** et l'**apogée** (hauteur au-dessus du plus haut des deux points). Le bloc seul ne fait rien : sans entrée JSON, c'est une dalle.
- Au contact (joueur au sol sur la dalle, une fois par seconde au plus), le serveur calcule la vitesse initiale qui mène au point d'atterrissage avec la physique d'un joueur **en l'air** telle que l'écrit `LivingEntity.travel` en 1.21.1 : par tick, `vy = (vy - 0,08) × 0,98` à la verticale et `vx, vz × 0,91` à l'horizontale (frottement de l'air 0,91 hors du sol, pas 0,98 : avec 0,98 le joueur retomberait à ~40 % de la distance visée). L'élan du joueur qui appuie sur avancer en l'air (0,02 par tick) est négligé : il ne fait que rallonger un peu, et l'atterrissage visé est une zone de ±1,5 bloc. Le serveur impose la vitesse (`setDeltaMovement` + `hurtMarked`), joue le son et une traînée de particules. Calcul pur dans `LaunchArc`, constantes nommées d'après `LivingEntity.travel`.
- Preuves de l'arc, sans le vérifier contre lui-même : (1) JUnit `LaunchArcTest` avec une **simulation indépendante** écrite d'après le code vanilla (ordre des opérations : déplacement, puis gravité, puis frottements), plus un cas chiffré à la main (vitesse horizontale 1,0 : distance limite 1/(1-0,91) ≈ 11,1 blocs) ; (2) **mesure réelle** : `/arene dev tremplin <n>` lancé par RouteShot dans le client du worktree journalise côté serveur la position de départ et la position du premier contact au sol ; l'écart à la cible est lu dans le journal (≤ 1,5 bloc) et cité dans le rapport. Un écart plus grand se corrige par un facteur dans `LaunchArc`, mesuré, pas deviné.
- **Chute** (variante sans arc) : pour une sortie verticale (trappe du Piège, cloches des Abysses), l'entrée `tremplins` a `"type": "chute"` : pas d'impulsion, juste le drapeau d'atterrissage amorti à la sortie de la zone.
- Atterrissage amorti : drapeau « en vol de tremplin » jusqu'au premier contact avec le sol ou l'eau, ou 6 s (il ne se pose qu'à un départ de tremplin ou de chute, jamais par un autre chemin) ; pendant ce temps `LivingFallEvent` est annulé. Un coup reçu en vol ne retire pas le drapeau (on veut pouvoir abattre quelqu'un en plein vol, pas le faire mourir de la chute ensuite… sauf s'il tombe dans le vide, qui reste mortel).
- Les tremplins servent aussi **dans** les arènes (traversées, raccourcis vers un objectif) : c'est l'objet commun n° 1.

### 3.4 Dans les builds

- Bibliothèque commune `atelier/scripts/arene_pvp_commun.py` : `balcon(cote, centre, hauteur, palette)` construit la zone (sol plein, murs, toit, vitres côté arène, comptoir, renfoncement du guichetier, point d'apparition au fond, tremplin au seuil), dans la palette de l'arène ; renvoie les positions (apparition, guichet, boîte, tremplin, atterrissage proposé) pour le JSON.
- Règles de construction vérifiées par le script : aucun bloc grimpable (échelle, liane, échafaudage) ni point d'ancrage à moins de 6 blocs de la boîte de zone ; dessous en surplomb (le balcon dépasse de son support d'au moins 2 blocs) ; aucun chemin à pied de l'arène vers la zone (§3.6). Une sortie qui descend (glissière, rampe) se termine **au moins 4 blocs au-dessus** de ce qui est en dessous, en surplomb : à sens unique, on la descend, on ne la remonte pas (même avec le saut de 4 de la Rage ou du Bond, qui demande d'arriver d'un bloc d'appui).
- Hauteur de la zone par arène et forme : §4.

### 3.5 Pourquoi ces choix

- Zone d'apparition **fermée et repoussante** plutôt qu'une simple invulnérabilité : sans ça, la zone devient un nid de tireur ou un refuge contre la mort, ce qui tue le rythme.
- **Pas d'éjection** : le joueur prend le temps qu'il lui faut (Duncan, 2026-12-31). Rien à y gagner en restant : on n'y frappe pas, on n'y tire pas, et on n'y revient qu'en mourant.
- **Personne ne rentre, même un allié** : règle simple à lire et à coder ; un joueur qui veut changer de kit le fait au guichet, à sa prochaine apparition.

### 3.6 Preuves (critère 3)

- GameTests `ArenaSafeZoneTests` (arène de test construite dans le niveau du test, `ArenaLayouts.override`). Un faux joueur ne bouge pas sous `setDeltaMovement` (son mouvement vient du client) : les tests vérifient donc des **positions après téléportation** ou des **vitesses imposées**, jamais un déplacement libre. Cas : **première entrée** par `ArenaSessions.enter` → `allowed` vrai, pas expulsé, guichet ouvert ; réapparition → idem ; mêlée de dehors vers dedans et de dedans vers dehors annulées (avec témoins hors zone qui, eux, prennent les coups) ; flèche tirée de dedans retirée à sa création ; flèche tirée de dehors vers dedans sans dégât ; flèche tirée dehors par un joueur qui réapparaît ensuite en zone : dégâts normaux ; soldat dont le maître est en zone : dégâts normaux ; nuage d'effet persistant posé dans la zone sans effet ; chute dans la zone sans dégât ; joueur dehors téléporté dans la zone : au tick suivant, sa position est au point `sortie` et il n'est pas protégé ; crochet `donjon:crochet` (ou, si le mod n'est pas chargé en GameTest, un projectile témoin) entrant dans la zone retiré ; personne n'est éjecté en restant ; protection qui démarre à la sortie.
- `ArenaVerifier` : 4 zones, une par côté ; apparition, guichet et point `sortie` cohérents (les deux premiers **dans** leur zone, `sortie` dehors) ; tremplin dans la zone et atterrissage dans la boîte de l'arène, sur un bloc plein **ou dans une eau d'au moins 3 de profondeur**, ciel dégagé le long de l'arc simulé (pour une `chute` : colonne libre jusqu'à l'atterrissage) ; aucun bloc grimpable ni ancrage à moins de 6 blocs.
- Python `atelier/scripts/verif_zones_sures.py <nbt> <cibles>` : parcours en largeur depuis tous les sols de l'arène (avec les mouvements de `verif_acces.py`, plus sauts de 4 blocs pour la Rage et le Bond) ; aucune case des zones n'est atteinte. Et l'inverse avec `verif_acces.py` : depuis chaque point d'atterrissage, tous les objectifs, socles et autres zones d'atterrissage sont atteignables.
- Une capture RouteShot par arène, vue depuis l'intérieur d'une zone vers l'arène et vue de l'arène vers la zone.

---

## 4. Les 7 arènes : gimmicks et reconstruction

Pour chaque arène : règle permanente, événement périodique annoncé, objectif à tenir, ambiance, plan, boucle de 30 s, 4 zones sûres, et ce que le générateur change. Les périodes et durées sont des réglages (§10). Les positions exactes sortent du générateur (§7), jamais d'une saisie à la main.

Principe de reconstruction commun : on **garde l'identité visuelle** de chaque build (palette, monuments, ce que Duncan a déjà validé) et on **ouvre le jeu** : couloirs de 2 blocs élargis à 4 ou 5 (les combats de mêlée et la Rage y étouffent), lignes de vue longues coupées par des couvertures à hauteur d'épaule, trois niveaux de hauteur reliés par tremplins et ancrages, un centre fort (l'objectif) et quatre approches. Les blocs de commande disparaissent : toute mécanique passe en Java (plus besoin d'`enable-command-block` sur le serveur de Luca).

### 4.1 Croissant de glace — *glisser, pousser, tenir le feu*

- **Règle permanente — Élan et recul.** Le recul reçu est multiplié par 1,8 (`LivingKnockBackEvent`) ; sur la glace bleue des pistes, +35 % de vitesse au sprint (modificateur d'attribut `interregne:arene_glace_vitesse`, posé et retiré selon le bloc sous les pieds, retiré aussi à la mort et à la sortie par le préfixe `arene_`). On se bat en glissant, et chaque coup peut envoyer l'adversaire dans une crevasse.
- **Crevasses.** Fosses de poudreuse (existantes au pied de la tour, et nouvelles le long des pistes) : on s'y enfonce, ralenti et gelé (le gel vanilla fait des dégâts), avec un tremplin de sortie au fond. Kill crédité au dernier frappeur (règle des 10 s existante).
- **Événement — Blizzard** (toutes les 120 s ± 20 %, préavis 10 s, 20 s). Brouillard blanc à 14 blocs (client), neige qui fouette, gel progressif hors de portée des **braseros** (6 braseros répartis, rayon 5 ; bloc `interregne:arena_brazier` à nous, modèle Blockbench, pas un feu de camp vanilla) : lenteur I puis gel vanilla au bout de 6 s dehors. Près d'un brasero : régénération légère. Les braseros deviennent des points chauds disputés, et le brouillard permet les embuscades.
- **Objectif — Le Feu de la tour** (`zone`). Au sommet de la tour (40 blocs, rendue praticable : rampe en colimaçon extérieure en glace bleue + 4 tremplins depuis le creux + ancrages sur les créneaux). Capturer allume le grand feu au sommet, visible de toute l'arène, et pendant 30 s **le camp qui tient n'a pas froid** pendant le Blizzard (immunité au gel). Deux emplacements secondaires au sol (devant la porte monumentale, au centre de la banquise) pour la rotation.
- **Ambiance.** Plein jour, ciel froid (biome `arene_croissant` : flocons en particules d'ambiance, brouillard bleuté), lanternes des âmes, glace qui brille.
- **Plan.** Le labyrinthe de 115 cases (couloirs de 2) est **remplacé** par trois **pistes de glisse** de 5 de large qui font le tour du croissant à des hauteurs différentes, avec virages relevés et sauts entre elles ; le creux devient une **banquise** (lac gelé, couvertures en éclats de glace) ; la tour reste au centre de gravité du croissant. Lignes de vue : longues sur la banquise, coupées par les éclats ; courtes sur les pistes (virages).
- **Boucle de 30 s.** Saut du balcon sur une piste, glisse vers la tour en ramassant un cristal, accrochage aux créneaux, bagarre au sommet, un coup de batte ou un recul doublé envoie l'autre dans le vide de la tour (il retombe dans une crevasse), le Blizzard tombe, tout le monde court vers les braseros.
- **Zones sûres.** 4 bastions de glace sur le rempart (Y ≈ 100, 14 au-dessus du sol), aux points cardinaux ; sortie par une **glissière de glace** (rampe de glace bleue en pente, précédée d'un tremplin) qui se termine en **tremplin de bout de glissière, 4 blocs au-dessus de la piste**, en surplomb : on s'envole au bout, on atterrit sur la piste lancé. À sens unique : depuis la piste, rien ne rejoint la glissière (§3.4, vérifié par `verif_zones_sures.py`, qui compte la glissière comme partie de la zone). La descente la plus grisante des 7 arènes.

### 4.2 Feu — *la lave monte, la Forge arme*

- **Règle permanente — Lave rebondissante.** Toucher la lave ne tue pas lentement : 5 dégâts, projection vers le haut, en feu 3 s (`ArenaDamageRules` + impulsion). On peut pousser quelqu'un dans une rivière de lave et le finir au rebond ; la mort reste créditée au dernier frappeur.
- **Événement — Éruption** (toutes les 150 s ± 20 %, préavis 10 s avec grondement et tremblement de caméra, 15 s). Le volcan central crache des **bombes de lave** (entité à nous, jamais sauvée, inscrite dans `FeuParts`, modèle Blockbench, aucune pose de bloc, cibles tirées parmi `ArenaTargets.fighters` et des points au hasard) qui retombent au hasard avec une ombre au sol 1 s avant l'impact (lisible, esquivable) : 6 dégâts et recul en zone de 2,5. En même temps, **les rivières et fosses de lave montent d'un bloc** (sources posées par le gimmick dans des lits fermés déclarés dans le JSON, retirées à la fin, à `onClose` et remises à leur niveau bas à `onOpen`), et le lac souterrain monte de 2 : il faut sortir de la caverne par les **cheminées** (colonnes d'air chaud qui propulsent vers la surface, nouvelles).
- **Objectif — La Forge** (`zone`, au centre, sur le brasero en 0 88 0 agrandi en enclume géante). La capture donne au camp présent la **Lame en fusion** pendant 25 s : coups qui enflamment et +25 % de dégâts (`ArenaDamageRules.scale`), aura de flammes visible de loin. Emplacements secondaires : l'îlot central du lac souterrain, le sommet de la tour d'obsidienne.
- **Ambiance.** Jour rougeoyant (brouillard orangé du biome, particules de cendre), braises, lave qui éclaire tout.
- **Plan.** Surface accidentée gardée, 3 rivières de lave et 5 fosses avec ponts gardés (ce sont les « lignes de poussée »). Les 6 tours deviennent des postes de tir reliés par ancrages. Le souterrain et son lac deviennent le **deuxième niveau** : 4 descentes existantes + 4 cheminées de remontée rapide. Le centre est dégagé autour de la Forge (cercle de feu gardé, coupé de 4 brèches).
- **Boucle de 30 s.** Saut sur un pont, duel au-dessus de la lave, le perdant rebondit hors de la rivière en feu, on fonce à la Forge, l'Éruption gronde, on lève les yeux pour lire les ombres, la caverne se remplit, on remonte par une cheminée en plein milieu d'un combat.
- **Zones sûres.** 4 loges d'obsidienne en encorbellement sur le rempart (Y ≈ 100), fenêtres de verre teinté, tremplin vers un pont de basalte.

### 4.3 Jungle suspendue — *le vide, les lianes, la foudre*

- **Règle permanente — Le vide et l'air.** Tomber tue (déjà, par `mortSous`) et rapporte le kill au dernier frappeur : chaque coup près d'un bord compte. Tout le monde reçoit la **paravoile** (mod `donjon`, jauge de 10 s qui se recharge au sol) en plus du grappin : on plane d'un arbre à l'autre, on rattrape une chute. Ancrages sous les canopées et au bout des ponts.
- **Événement — Orage** (toutes les 120 s ± 20 %, préavis 10 s, 20 s). Ciel noir (client), toutes les 3 s un **éclair frappe le joueur le plus haut** parmi `ArenaTargets.fighters` (vivants, hors zone sûre : les nids, plus hauts que les ponts, ne comptent jamais) (éclair visuel vanilla, dégâts à nous : 6 et recul, et la paravoile de la cible se referme). Annonce « La foudre frappe le plus haut à découvert ». Les sommets deviennent dangereux, les combats redescendent.
- **Objectif — La Relique du Fromager** (`porteur`). Une relique (modèle Blockbench) au sommet du Grand Fromager (3 312 -3). Le porteur gagne des points toutes les 5 s, **ne peut pas ouvrir sa paravoile** et brille d'une aura dorée ; pendant l'Orage, il est frappé en priorité s'il est dans les 3 plus hauts. Chaque tenue de 30 s paie et renvoie la relique au sommet (§2.4). Retour à la base 10 s après une chute dans le vide, et tout de suite si le porteur quitte l'arène.
- **Ambiance.** Jour, lumière verte, spores flottantes (biome), lucioles autour des lanternes.
- **Plan.** Arbres, ponts et sommets gardés (le build est récent et asymétrique). Ajouts : ancrages répartis (au moins 3 par arbre), 6 tremplins entre arbres non reliés par un pont, deux ponts « casse » remplacés par des sauts au tremplin. Le Mort et le Rejet, sans voie, reçoivent des ancrages.
- **Boucle de 30 s.** Saut du nid, plané vers le Bossu, grappin sur le Fromager, on vole la relique, on est poursuivi sur un pont, coup de batte, l'adversaire part dans le vide, l'Orage tombe et frappe celui qui s'est réfugié tout en haut.
- **Zones sûres.** 4 **nids** sur des piliers isolés au-delà des plateformes d'arrivée (Y ≈ 272, plus haut que les ponts d'arrivée en Y256), sans liane ni ancrage à portée ; sortie par tremplin vers la plateforme d'arrivée de son côté, atterrissage amorti. La boîte de l'arène s'élargit si besoin (`boite`).

### 4.4 Piège (Laboratoire) — *tirer le levier au bon moment*

- **Règle permanente — Les consoles.** Les pièges ne se déclenchent plus par plaques de pression : chaque piège a **une ou deux consoles** (bloc `arena_console`, levier sur pupitre, modèle Blockbench) visibles depuis la zone piégée. Clic droit : 1 s de signal (zone qui clignote en rouge, sirène), puis l'effet ; recharge 12 s par piège (affichée sur la console : voyant rouge/vert). Le kill est **crédité à qui a tiré le levier** : au déclenchement puis à chaque tick de l'effet, `ArenaTraps` enregistre `ArenaKillCredit.hit(victime, tireur)` sur chaque **ennemi** dans le volume du piège ; une mort par chute ou par lave (dégâts sans auteur) retombe donc sur le tireur par la règle des 10 s existante (`TRAP_KILL` dans le fil, icône d'engrenage). Les pièges à dégâts directs (marteaux, fléchettes, gaz) épargnent les alliés du tireur ; la trappe et le ressort, qui bougent le décor, touchent tout le monde, alliés et tireur compris (et ne créditent rien sur un allié). Types (moteur commun `ArenaTraps`, §5.6) : **trappe** (le plancher de la grande salle s'ouvre 3 s, chute vers la fosse de lave, mortelle), **marteaux** (les 3 marteaux-pilons d'un couloir frappent, 12 dégâts et recul latéral), **fléchettes** (volée de flèches le long d'un couloir), **gaz** (nuage : lenteur et nausée 4 s), **ressort** (plaque qui projette en l'air, pour se sauver ou pour envoyer quelqu'un contre le plafond).
- **Événement — Surtension** (toutes les 120 s ± 20 %, préavis 10 s, 15 s). Toutes les recharges tombent à 2 s, les lampes du labo clignotent, les machines Create accélèrent (visuel). Chaos voulu.
- **Objectif — Le Noyau** (`zone`, sur la plateforme tournante au-dessus de la fosse, entourée des 5 dalles de la trappe). Tenir la zone, c'est se tenir exactement sur le piège le plus mortel : un ennemi à la console voisine peut tout faire tomber. Capture : le camp présent reçoit la **clé du scientifique** 30 s (ses leviers n'ont plus de recharge). Emplacements secondaires : l'atelier, la réserve.
- **Ambiance.** Fermée (socle doré), lumière froide de laboratoire, vapeur, cuivre, cuves éclairées.
- **Plan.** Couloirs nord et sud élargis à 4, refuges latéraux gardés ; les 12 plaques d'effet deviennent 6 pièges à console bien placés (un par zone du labo) ; la grande salle reste le centre ; galeries d'observation en hauteur (passerelles grillagées, ancrages) au-dessus des couloirs pour voir et actionner. Les blocs de commande des pièges sont retirés du build.
- **Boucle de 30 s.** Saut de la galerie, sprint dans le couloir, un ennemi passe sous les marteaux, on tire le levier, kill, on court au Noyau, quelqu'un tient la console de la trappe, duel de nerfs.
- **Zones sûres.** 4 **cabines d'observation** vitrées sous la voûte (Y ≈ 98) au-dessus des quatre ailes ; sortie par une **chute** (`type: chute`) : trappe ouverte dans le plancher de la cabine, puits **ouvert** de 10 blocs (barreaux de fer en bordure, pas de tube fermé, rien de grimpable), atterrissage amorti dans l'aile. Le puits est une colonne libre, contrôlée par `ArenaVerifier`.

### 4.5 Portes — *ne jamais perdre sa vitesse*

- **Règle permanente — Vitesse conservée.** Les 8 paires de portails passent en Java : on ressort avec **sa vitesse**, tournée dans l'axe de la sortie, plus une poussée de 20 %, **plafonnée** à `portes.maxSpeed` (1,6 bloc par tick à l'horizontale ; au-delà, la poussée ne s'ajoute plus). La téléportation (`teleportTo`) remet la vitesse du client à zéro : on impose donc la vitesse **après** la téléportation (`setDeltaMovement` + `hurtMarked`, qui envoie le paquet de mouvement au joueur) ; le drapeau d'atterrissage amorti est posé à chaque passage (pas de mort de chute bête après un combo). Les projectiles passent aussi (une flèche tirée dans un portail sort de l'autre). Particules de la couleur de la paire, son de passage. Recharge de 1 s par joueur et par portail.
- **Événement — Brouillage** (toutes les 120 s ± 20 %, préavis 10 s, 25 s). Les paires sont mélangées au hasard (aucune ne retombe sur elle-même), les cadres grésillent et changent de couleur ; on ne sait plus où l'on sort. Annonce « Les portails mènent ailleurs ».
- **Objectif — La Porte dorée** (`porte`). Toutes les 60 s, une porte dorée (cadre à nous, modèle Blockbench) s'ouvre à un des 6 emplacements (annonce + flèche à l'écran). Le premier qui la franchit est **projeté en l'air au-dessus du carrefour central** (gerbe d'étincelles dorées visible de toute l'arène, atterrissage amorti), avec le paiement d'objectif, munitions pleines et Hâte 8 s. Pas d'objet rare (batte et renforts restent RARES : socle doré et largage toutes les 5 min, décision de Duncan) et pas de salle du trésor (une pièce scellée aurait été un refuge).
- **Ambiance.** Plein jour, couleurs vives, traînées de couleur derrière chaque joueur qui vient de passer un portail (2 s).
- **Plan.** Les 8 lieux (Forge, Ossuaire, Serre, Glacier, Bibliothèque, Hall, Cristaux, Désert) gardés ; le carrefour central dégagé. Les 4 tours (Y100) restent des nids de tir reliés par les portails Cyan/Bleu/Violet/Rose : elles **ne sont pas** des zones sûres. Ajout de tremplins qui projettent **dans** un portail (combo vitesse + portail).
- **Boucle de 30 s.** Saut du balcon, tremplin, portail en pleine vitesse, on sort derrière un ennemi, coup, la Porte dorée s'ouvre de l'autre côté, course à travers deux portails, le Brouillage tombe en plein trajet.
- **Zones sûres.** 4 balcons sur le rempart aux points cardinaux (Y ≈ 99), indépendants des tours ; sortie par tremplin.

### 4.6 Ténèbres — *voir un peu, entendre tout, puis plus rien*

Décision de Duncan respectée : on y voit, un peu sombre ; de temps en temps la lumière clignote puis s'éteint complètement.

- **Règle permanente — Le bruit.** Les 79 capteurs deviennent des points d'écoute en Java (plus de blocs de commande ni de Surbrillance). Sprinter, sauter, frapper, tirer ou atterrir à moins de 8 blocs d'un capteur émet une **onde** : anneau de particules visible à travers le décor pour les ennemis à moins de 24 blocs (1,5 s), battement de cœur audible à 28 blocs. Accroupi ou sur les tapis noirs : silence. Le bruit trahit, le silence est lent : un vrai choix.
- **Lumière de base.** `arene_nuit` passe d'un `ambient_light` 0 à 0,15 et l'éclairage du build est relevé (lanternes des âmes) : on voit à ~20 blocs.
- **Événement — Panne** (toutes les 100 à 160 s, préavis 10 s, où la lumière vacille avec un grésillement ; puis 15 s de noir). Pendant le noir : effet Darkness sur tous les joueurs vivants de l'arène, **réappliqué chaque seconde** (la réapparition l'efface), brouillard noir à 6 blocs (client), et les **ondes de bruit sont deux fois plus grandes**. Les ondes passent par `ArenaFxPayload`, envoyée à chaque ennemi à portée seulement, et sont dessinées par `TenebresClientParts` (particules rendues sans test de profondeur, donc visibles à travers le décor). Seules lumières : les ondes, les armes enchantées, la Flamme.
- **Objectif — La Flamme** (`porteur`). Une lanterne qui apparaît au sanctuaire (4 hurleurs au centre) au début de chaque Panne et y reste après. Le porteur **éclaire 6 blocs autour de lui pour tout le monde**, sans poser de bloc : pendant la Panne, la Darkness n'est pas réappliquée aux joueurs à moins de 6 blocs de lui, et côté client le brouillard noir s'ouvre autour de lui (`TenebresFx`, distance au porteur connue par `ArenaGimmickPayload`). Il porte l'effet Surbrillance (contour visible à travers les murs) : tout le monde le voit. Chaque tenue de 30 s paie (§2.4). Pendant la Panne, il est le seul à y voir, mais tout le monde le voit.
- **Ambiance.** Minuit, sculk, brume violette, hurleurs du sanctuaire qui crient quand on fait du bruit au centre (son, sans Warden).
- **Plan.** Build gardé dans l'esprit ; couloirs élargis à 4 ; plus de couverture basse (on se cache dans le noir) ; tapis noirs en réseau qui relient les zones (les « chemins du silence ») ; ancrages en hauteur pour les chemins rapides mais bruyants (l'atterrissage fait du bruit).
- **Boucle de 30 s.** Saut, on avance accroupi sur les tapis, une onde trahit un ennemi à gauche, embuscade, la lumière vacille, noir total, quelqu'un a pris la Flamme : tout le monde converge sur la seule lumière.
- **Zones sûres.** 4 **tribunes** fermées sur le rempart (Y ≈ 98), éclairées de l'intérieur (lumière chaude : repère visuel des 4 coins), tremplin vers un tapis noir (atterrissage silencieux).

### 4.7 Abysses — *se battre en trois dimensions sous l'eau*

Décision de Duncan respectée : tout le monde a la cape lestée (respiration illimitée, nage rapide, dash, mode lesté) ; les poches d'air ne servent plus ; le gimmick est le combat sous-marin.

- **Règle permanente — Combat en 3D.** Équipement d'arène : cape lestée (emplacement Accessories `back`) et un **trident d'Impulsion** (Riptide II, incassable) en plus du kit : propulsion explosive dans l'eau, coups de trident en passant. Le **mode lesté** (couler, marcher au fond) devient la posture défensive ; le dash, l'offensive. Les **courants** (conduites aux ventilateurs Create, gardées) et les **geysers** deviennent des autoroutes. Les sorts de feu ne marchent pas sous l'eau en vanilla : kits inchangés, c'est accepté (questions). **Filet** : la Respiration aquatique est réappliquée chaque seconde à tout joueur vivant des Abysses (invisible, sans particules), pour que l'arène reste jouable si la cape manque (mod `donjon` absent, emplacement pris) ; et l'ouverture des Abysses sans `donjon:cape_lestee` connue écrit une erreur au journal et prévient les admins en jeu (`warnAdmins`).
- **Événement — Maelström** (toutes les 120 s ± 20 %, préavis 10 s, 20 s). Un tourbillon au-dessus de la fosse aspire en spirale vers le Cœur tous les `ArenaTargets.fighters` à moins de 25 blocs (jamais les morts ni les joueurs en zone) (vitesse imposée par tick, plus forte près de l'axe), particules de bulles, son grave. On résiste au dash, on se laisse emporter pour attaquer le Cœur, ou on reste lesté au fond.
- **Objectif — Le Cœur** (`zone`, au fond de la fosse, 0 77 0). Tenir la zone **charge une pulsation** : à la capture, onde de choc qui repousse violemment tous les ennemis à 10 blocs (et un éclair de lumière visible de toute l'arène), puis la zone se déplace vers une cloche ou un palais.
- **Ambiance.** Bleu profond, lichens et froglights, bulles, lumière qui tombe du dôme.
- **Plan.** Fosse, dôme, cloches, palais, tours gardés (build validé). Les poches d'air des cloches restent (décor), les blocs de commande du Cœur sont retirés (mécanique en Java). Ajouts : ancrages sous le dôme et sur les tours (le grappin marche sous l'eau : à vérifier en jeu, questions), deux nouveaux courants qui traversent la fosse.
- **Boucle de 30 s.** Plongeon depuis la cloche, Impulsion vers un palais, combat au trident dans un courant, le Maelström aspire tout le monde vers le Cœur, mêlée en spirale, quelqu'un capture : onde de choc, tout le monde valdingue.
- **Zones sûres.** 4 **cloches d'air** fermées au-dessus du dôme (Y ≈ 112), seule place sèche de l'arène ; sortie par une **chute** (`type: chute`) : trappe dans le plancher, colonne libre qui débouche dans l'eau du dôme (au moins 3 de profondeur à l'arrivée, accepté par `ArenaVerifier`). Aucune physique d'arc dans l'eau à calculer. La boîte de l'arène monte en conséquence.

---

## 5. Objets et interactions communs (critère 6 : 9 éléments, il en faut 6)

Chaque élément : lisible (forme, couleur, particules), sonore (son propre), GameTest et capture.

1. **Tremplins** (§3.3). Partout, pas seulement à la sortie des zones.
2. **Grappin et points d'ancrage partout.** `arena/ArenaEquipment` donne, par le crochet d'apparition (première entrée et réapparition, §3.2), les piles du champ `equipement` de l'arène (grappin dans les 7, paravoile dans la Jungle, cape et trident dans les Abysses), dans des cases réservées (`barre:7`, accessoire). Le mod `donjon` n'est **pas** une dépendance de compilation : objets cherchés par identifiant ; un identifiant inconnu est sauté avec une erreur au journal **et un message aux admins en jeu** (l'arène s'ouvre quand même ; pour les Abysses, le filet de Respiration aquatique du §4.7 la garde jouable). Le crochet du grappin d'un mort est retiré (§3.2). Objets vidés à la sortie comme le reste de l'inventaire d'arène.
3. **Prime sur le leader** (`ArenaBounty`). Le joueur qui atteint une série de 5 (réglable) porte une **couronne** flottante (rendu Blockbench) et une colonne de lumière dorée visible à travers le décor par tous ; flèche au bord de l'écran des ennemis. Le tuer : annonce « PRIME ! » à toute l'arène, **soin complet** pour le tueur, son de caisse enregistreuse. **Aucune Influence en plus** : ce kill paie déjà le bonus « shutdown » existant (8, série ≥ 3), un second paiement ferait doublon (§16, question 1). Une seule prime à la fois (la série la plus haute). La prime est levée à la mort du leader **et à sa sortie** de l'arène (crochet `addExitHook`), sans rien payer à personne.
4. **Objectifs « roi de la colline » et reliques** (§2.4) : communs à toutes les arènes, déclinés par gimmick.
5. **Récompenses de série** (`ArenaStreakRewards`). Série de 3 : Hâte 8 s. Série de 5 : munitions pleines (ou recharges à zéro) + prime. Série de 7 : soin complet et munitions pleines. Jamais un gros bonus (Rage, Bouclier) : ceux-là reviennent toutes les 3 min sans annonce, décision de Duncan. Annonce au joueur seul (petite bannière + son montant). Aucune Influence en plus (pas de nouvelle économie).
6. **Éclats de vie** (`ArenaLifeShards`). Chaque victime lâche un éclat (entité jamais sauvée, qui flotte et tourne, rouge, modèle Blockbench) : 4 points de vie au premier qui passe dessus, 20 s de durée. Pousse à l'agressivité : on gagne la vie de celui qu'on tue. (Depuis : un cœur rouge, 6 points de vie, ramassé même à plein.)
7. **Marqueur de touche et son de kill.** Croix blanche sur le viseur à chaque coup porté (rouge pour un coup qui tue), son « tac » court au toucher et « ding » au kill, chez le frappeur seulement. Suit le viseur de Shoulder Surfing comme le cercle de la batte.
8. **Pièges activables** (`ArenaTraps` + console) : moteur commun (types et règle de crédit §4.4), utilisé surtout par le Piège, et par une console dans chacune des autres arènes où ça a du sens (Feu : vanne de lave d'un pont ; Croissant : herse de la porte monumentale qui tombe ; Portes : verrou d'une paire 10 s). À trancher par les tâches d'arène, un au plus par arène hors Piège ; un piège se déclare dans le JSON (`gimmick.pieges`), il ne demande aucune édition de `ArenaTraps`.
9. **Frénésie** (`ArenaFrenzy`, événement commun de l'ordonnanceur, toutes les 6 min, préavis 10 s, 15 s) : munitions pleines en continu et recharges à zéro pour tous, **cristaux** des socles rechargés d'un coup (`ArenaPickups.refillCrystals`, écrite par Fondations ; les socles de bonus ne bougent pas, les gros bonus gardent leurs 3 min sans annonce), corne de raid du jeu de base à l'annonce (pas de musique : hors périmètre). Jamais en même temps que l'événement de l'arène.

---

## 6. Rythme pour 10 joueurs, jouable de 3 à 15

Dimensionnement de référence : 10 joueurs dans une arène de ~104 blocs de diamètre.

| Battement | Cadence (10 joueurs) | Rôle |
|---|---|---|
| Apparition → premier contact | ≤ 8 s (tremplin + 1 traversée) | jamais de temps mort |
| Cristaux | 20 s / 45 s | carburant |
| Petits bonus | 45 s | coups de pouce |
| Objectif | toujours un actif ; capture 10 s ; se déplace après capture (20 s) ou à 45 s | point de rencontre, pas de campement |
| Événement de l'arène | 100 à 150 s, 15 à 25 s | retournement, moment « wow » |
| Gros bonus | 3 min | |
| Largage / coffre qui sort du sol | 5 min | objet rare |
| Frénésie | 6 min | pic collectif |
| Prime | dès une série de 5 | tout le monde chasse le leader (annonce + soin, pas d'Influence en plus) |

Adaptation au nombre de joueurs (`ArenaPace`, logique pure, JUnit), pour que l'arène reste vivante à 3 et lisible à 15 :
- temps de capture = `clamp(4 + n, 6, 14)` s (seul à 3 joueurs, on capture vite ; à 15, une capture se mérite) ;
- retour des socles × `clamp(10 / n, 0,7, 1,5)` (plus de joueurs, plus d'objets) ;
- à 4 joueurs ou moins, l'objectif ne tourne qu'entre ses 2 emplacements les plus centraux (l'arène se resserre) ;
- à 12 ou plus, l'objectif de type `zone` a 2 emplacements actifs à la fois ;
- les événements gardent leur période (c'est l'identité de l'arène).

---

## 7. Reconstruire les builds (critère 4)

### 7.1 Chaîne

1. **Référence d'abord.** Le générateur d'origine est relancé tel quel et son `.nbt` comparé à `atelier/exports/<nom>.nbt` (outil `atelier/scripts/compare_nbt.py`, nouveau : nombre de blocs différents par type). Si l'export actuel n'est pas reproduit (correctifs passés à la main, `feu2_souterrain`…), la nouvelle version part **de l'export actuel** (chargé par `nbtlib`) et non du générateur : on ne perd jamais une retouche validée.
2. **Nouveau générateur** `atelier/scripts/arene_pvp_<id>.py` : charge la base, applique les transformations du §4 (avec les fonctions du générateur d'origine importées quand elles servent : palettes, bruit, formes), pose zones sûres, tremplins, consoles, ancrages, retire les blocs de commande, et écrit :
   - `atelier/exports/<id>_pvp.nbt` ;
   - `atelier/exports/<id>_pvp_positions.json` : apparitions, guichets, zones sûres, tremplins (avec atterrissage et apogée), socles, zones de largage, objectifs, positions propres au gimmick, ancrages, cibles de vérification ;
   - `mod/tools/captures-arenes/<id>.txt` : les poses RouteShot (vue d'ensemble, intérieur d'une zone, zone vue de l'arène, objectif, détails à hauteur de joueur).
   Il ne lit ni n'écrit aucune save locale (leçon de la PR #5) : tout ce qu'il produit est dans le dépôt.
3. `atelier/scripts/arene_pvp_json.py <id>` fusionne `<id>_pvp_positions.json` dans `mod/src/main/resources/data/interregne/arene/<id>.json` (garde les champs écrits à la main : nom, dimension, type, `mortSous`…, passe `active` à `true`, ajuste `boite` à l'emprise réelle + 4) et copie le `.nbt` dans `structure/arene/<id>.nbt` (nom aligné sur l'id ; `feu.json` passe de `arene/feu2` à `arene/feu`).
4. Vérifications Python (légères, sans verrou) : `verif_acces.py` (tout atteignable depuis chaque atterrissage), `verif_zones_sures.py` (zones inatteignables), `verif_ancrages.py` (nouveau : au moins un ancrage visible à moins de 25 blocs de chaque case de sol praticable, aucun à moins de 6 blocs d'une zone), plus les vérificateurs existants propres à l'arène (`verif_air.py` n'a plus de sens pour les Abysses : remplacé par la vérification des courants ; `verif_bruit.py` adapté aux capteurs Java).
5. En jeu (lourd) : `/arene importer <id>` puis `/arene verifier <id>` (GameTest `Arena<Id>Tests.layoutIsValid`, **dans la classe de tests de l'arène**, qui appelle l'aide commune `ArenaLayoutCheck.importAndVerify(helper, id)` écrite par Fondations : pose l'arène dans sa dimension et lance le vérificateur), puis captures RouteShot. **Shader** : la fiche demande Solas, mais **aucun fichier de `main` ne fournit Solas à l'environnement** (`mods.txt` n'a que Sodium et Iris ; le pack du lanceur ne déclare que `complementary-unbound`) et rien ne se télécharge dans ce chantier. Les captures se font donc avec le shader que `syncEnv` installe effectivement (Complementary Unbound s'il est posé dans le dossier de shaders du client, sans shader sinon) ; le rapport dit lequel, et Solas est une question pour Duncan (§16).

### 7.2 Règles de build communes

- `ArenaCommandFilter` reste en place, mais les builds reconstruits **n'ont plus de bloc de commande** : le rapport de pose doit afficher 0 gardé, 0 retiré pour les 7.
- Couloirs de combat ≥ 4 blocs de large et ≥ 4 de haut (la Rage plafonnée à la hauteur libre reste un filet).
- Ancrages : bloc `donjon:ancrage`, au moins 12 par arène, jamais à moins de 6 blocs d'une zone sûre, jamais au-dessus d'une zone d'atterrissage de tremplin (on ne veut pas de collision de trajectoires).
- Socles : 6 à 10 par arène, à 3 blocs au moins d'un tremplin, d'une console ou d'un portail.
- Zones de largage (arènes ouvertes) : 2 à 3, ciel dégagé, hors des zones sûres.
- Point de vue des morts (`vueMort`) hors de la boîte.

---

## 8. Défauts connus des lots 1 à 4 (critère 8)

| Défaut | Correction | Preuve |
|---|---|---|
| Cristal consommé sans recharge en cours (kit de mêlée) | `ArenaPickups`/`ArenaCooldowns` : le cristal n'est pas ramassé (il reste sur le socle) si le kit est en mode recharge et qu'aucune recharge ne court | GameTest `crystalStaysWithoutCooldown` |
| L'ancien coffre disparaît trop tôt | `ArenaAirdrops` : l'ancien coffre non ouvert part à l'**atterrissage** du nouveau, plus à son annonce | GameTest `ArenaAirdropTests.oldCrateStaysUntilTheNewOneLands` |
| Couleur du camp et icône de série dans le fil | `ArenaHudLayer` : couleur de colonie lisible (contour sombre si la couleur est trop claire sur le fond), icône de série dessinée (flamme) au lieu du texte | UiShot `arene-hud-fil-camps` aux 3 tailles |
| Icône des kills de renforts | `ArenaHudLayer` : icône de bannière entre tueur et victime pour un kill par renfort, engrenage pour un kill de piège | UiShot `arene-hud-fil-renforts` |
| Sous-titres des sons d'arène | `sounds.json` (Fondations) : un `subtitle` par événement `arene.*`, clé de langue fr/en | JUnit `ArenaSoundsSubtitleTest` (lit `sounds.json` et les deux fichiers de langue) + UiShot `arene-sous-titres` |

---

## 9. Formats de données (ajouts au §7.1 de `mode-pvp.md`)

```json
{
  "active": true,
  "zonesSures": [
    { "cote": "est", "de": [44, 99, -4], "a": [52, 104, 4],
      "tremplin": [44, 99, 0], "atterrissage": [30, 87, 0], "apogee": 4, "sortie": [43, 99, 0] }
  ],
  "tremplins": [
    { "pos": [10, 87, 30], "atterrissage": [3, 110, 0], "apogee": 3 },
    { "pos": [0, 98, 40], "type": "chute", "atterrissage": [0, 88, 40] }
  ],
  "equipement": [
    { "case": "barre:7", "pile": { "id": "donjon:grappin" } },
    { "case": "accessoire:back", "pile": { "id": "donjon:cape_lestee" } }
  ],
  "gimmick": {
    "type": "feu",
    "lits": [ { "de": [..], "a": [..] } ],
    "volcan": [0, 95, 0],
    "cheminees": [ { "de": [..], "a": [..] } ],
    "pieges": [ { "id": "vanne_pont", "type": "trappe", "consoles": [[..]], "volume": { "de": [..], "a": [..] } } ]
  },
  "objectifs": [
    { "id": "forge", "type": "zone", "positions": [[0, 88, 0], [2, 66, -1]], "rayon": 4, "hauteur": 4, "points": 0 },
    { "id": "relique", "type": "porteur", "positions": [[3, 312, -3]], "points": 0 },
    { "id": "porte_doree", "type": "porte", "positions": [[..]], "tresor": [0, 130, 0], "points": 0 }
  ],
  "ancrages": [[..], [..]]
}
```

- Apparitions et guichets doivent être **dans** la boîte de leur zone (`ArenaVerifier`).
- `gimmick` : champs libres par type, lus et validés par la classe du gimmick (une erreur désactive l'arène avec le nom du champ, comme aujourd'hui).
- Emplacements Accessories relevés dans le jar `donjon-4.10.2.jar` (`data/accessories/tags/item/`) : la **cape lestée** est taguée `back`, la **paravoile** `cape`. Les deux ne se gênent pas. À revérifier au moment de coder si le jar change.
- `sortie` d'une zone sûre : point juste dehors, devant l'ouverture, où un intrus est téléporté (§3.1).

---

## 10. Réglages (`Config`, section `arena`, tous écrits par Fondations)

| Réglage | Défaut | Rôle |
|---|---|---|
| `launchFallImmunitySeconds` | 6 | |
| `objectiveCaptureMin` / `Max` | 6 / 14 | `ArenaPace` |
| `objectiveMoveSeconds` / `objectiveTimeoutSeconds` | 20 / 45 | |
| `carrierHoldSeconds` | 30 | une tenue de relique = une capture (§2.4) |
| `objectiveNeedsOpponent` | vrai | pas de paiement sans adversaire actif |
| `bountyStreak` | 5 | prime (aucun montant d'Influence nouveau) |
| `streakRewards` | `3:hate,5:plein,7:soin` | |
| `lifeShardSeconds` | 20 | durée d'un éclat au sol (`lifeShardHealth` retiré aux retours 3) |
| `trapSignalTicks` / `trapCooldownSeconds` | 20 / 12 | |
| `frenzyMinutes` / `frenzySeconds` | 6 / 15 | |
| `eventNoticeSeconds` / `eventJitter` | 10 / 0.2 | |
| par arène : `glace.knockback` 1.8, `glace.iceSpeed` 0.35, `glace.blizzardPeriod`/`Duration` 120/20 ; `feu.lavaBounce` 5, `feu.eruptionPeriod`/`Duration` 150/15, `feu.forgeDamage` 0.25 ; `jungle.stormPeriod`/`Duration` 120/20, `jungle.boltDamage` 6 ; `piege.surgePeriod`/`Duration` 120/15 ; `portes.boost` 0.2, `portes.maxSpeed` 1.6, `portes.scramblePeriod`/`Duration` 120/25, `portes.goldenDoorSeconds` 60 ; `tenebres.blackoutMin`/`Max`/`Duration` 100/160/15, `tenebres.noiseRadius` 8 ; `abysses.vortexPeriod`/`Duration` 120/20, `abysses.vortexStrength` 0.08 | | |

Les montants d'Influence existants (`influenceObjectiveDefault` 5, `influenceShutdown` 8…) ne changent pas, et aucun nouveau n'est créé. Une tâche d'arène n'ajoute aucun réglage : s'il en manque un, elle met une constante nommée dans sa classe et le signale dans son rapport.

---

## 11. Modèles Blockbench (critère 7)

| Modèle | Remplace / nouveau | Format | Source | Export |
|---|---|---|---|---|
| Batte | objet plat 16×16 | Java Item | `art/arene/batte.bbmodel` | `models/item/arena_bat.json` + texture |
| Socle | bloc JSON simple | Java Block | `art/arene/socle.bbmodel` | `models/block/arena_pedestal.json` |
| Cristaux petit / gros | provisoires | Java Item | `art/arene/cristal_*.bbmodel` | `models/item/…` |
| Coffre de largage | coffre vanilla agrandi | GeckoLib entité | `art/arene/coffre_largage.bbmodel` | `geo/entity/arena_crate.geo.json` |
| Bannière de renforts | provisoire | Item + entité | `art/arene/banniere.bbmodel` | |
| Guichetier | humanoïde vanilla | GeckoLib (+ animation de repos) | `art/guichetier/guichetier.bbmodel` (place prévue au lot 2) | `geo/entity/guichetier.geo.json`, `animations/…` |
| Tremplin, console | nouveaux | Java Block | `art/arene/tremplin.bbmodel`, `console.bbmodel` | |
| Relique (Fromager), Flamme (Ténèbres) | nouveaux | Item | `art/arene/relique.bbmodel`, `flamme.bbmodel` | |
| Éclat de vie, couronne de prime, bombe de lave | nouveaux | Item rendu en entité | `art/arene/*.bbmodel` | |
| Cadre de la Porte dorée, brasero du Croissant | nouveaux | Java Block | `art/arene/porte_doree.bbmodel`, `brasero.bbmodel` | |

Chaque tâche qui crée un bloc ou un objet visible lui donne d'abord un modèle JSON provisoire **au chemin définitif** ; la tâche Modèles remplace les fichiers de modèle et de texture au même chemin, et les rendus GeckoLib (guichetier, coffre) remplacent `VendorRenderer` et le rendu du coffre. Si Blockbench (MCP) ne répond pas : arrêt de la tâche, question à Duncan, aucun repli silencieux.

Preuve : `.bbmodel` dans `art/`, exports dans `assets/`, UiShot `arene-objets-<nom>` (inventaire, en main) et capture RouteShot au sol / posé.

---

## 12. Interfaces (critère 9)

Nouvelles cibles UiShot (fichiers de captures par fonctionnalité dans `client/dev/arena/`, inscrits par Fondations), toutes aux 3 tailles (`1553x1011@4`, `1553x1011@2`, `854x480@2`), 0 ligne `!` :
`arene-zone-sure` (« Zone sûre »), `arene-objectif-zone` (flèche au bord, barre, contestée), `arene-objectif-porteur`, `arene-evenement-preavis`, `arene-evenement-actif`, `arene-prime` (flèche + nom long), `arene-touche` (marqueur, en vue épaule aussi), `arene-serie-recompense`, `arene-frenesie`, `arene-hud-complet` (tout à la fois + 6 effets vanilla : aucun chevauchement entre fil des kills, bannière d'événement, objectif et bonus), plus les deux cibles des défauts. Disposition : bannière d'événement en haut au centre, objectif sous elle (icône + barre compacte), flèches d'objectif et de prime au bord de l'écran, « Zone sûre » au-dessus de la barre d'action.

---

## 13. Risques

| Risque | Gravité | Parade |
|---|---|---|
| Reconstruire perd une retouche validée par Duncan (le générateur ne reproduit pas l'export) | haute | §7.1 étape 1 : comparaison, base = export actuel si écart |
| 7 builds + code : dépassement des 20 h | haute | une arène = une tâche complète (build + gimmick + tests + captures) ; ordre : Portes, Feu, Croissant, Jungle, Ténèbres, Piège, Abysses (du plus simple au plus risqué) ; une arène non finie reste `active: false` et le rapport le dit, les autres partent |
| Zones sûres contournées (grappin, Rage, batte, perles) | haute | règle « on n'entre qu'en apparaissant » appliquée en code, pas seulement en géométrie ; GameTests d'intrusion |
| Mod `donjon` absent du serveur de GameTest | moyenne | ajouter `gametest local:atelier/exports/donjon-4.10.2.jar` à `mods.txt` (Fondations) ; s'il ne charge pas seul (dépendances GeckoLib, Accessories), les tests d'équipement passent par des objets vanilla de substitution et le vrai grappin se vérifie par capture |
| Grappin sous l'eau, paravoile et Orage, cape + armure de kit : comportements du mod `donjon` non vus en arène | moyenne | captures en jeu par tâche d'arène ; questions à Duncan |
| Trajectoires de tremplin fausses (physique mal modélisée, ou client qui prédit autrement) | haute | frottements de `LivingEntity.travel` (0,91 à l'horizontale en l'air), JUnit contre une simulation indépendante, **mesure d'un saut réel** journalisée (§3.3) |
| Vitesse des Portes sans plafond (« moved too quickly », chutes mortelles) | moyenne | plafond `portes.maxSpeed`, atterrissage amorti à chaque passage |
| État de gimmick laissé dans la save ou sur le joueur | moyenne | `onClose` aussi à `ServerStoppingEvent`, état de repos remis à `onOpen`, entités jamais sauvées, modificateurs `arene_…`, effets réappliqués (§2.2) |
| Farm d'Influence par les objectifs (seul dans l'arène, la nuit) | haute | garde « adversaire actif » + inactivité dans `ArenaScore.objective` (§2.4) |
| Lave posée par le gimmick qui coule hors de son lit | moyenne | lits fermés vérifiés par le générateur, sources retirées à la fin de l'événement et à la fermeture, arène reposée à chaque ouverture |
| Lumière de la Flamme laissée derrière | — | supprimé : la Flamme n'utilise plus de blocs de lumière (§4.6) |
| Ordre de l'énumération `ArenaEventPayload.Kind` | basse | ajout à la fin seulement |
| `ArenaDefinition` modifié par erreur (casse 15 GameTests) | moyenne | record séparé `ArenaLayout` (§2.1) |
| Pose d'une arène plus grande (Jungle, Abysses : boîte agrandie) qui fige le serveur | basse | pose déjà étalée sur plusieurs ticks ; mesurée dans le rapport de pose |
| Trop d'information à l'écran à 15 joueurs | moyenne | UiShot `arene-hud-complet`, une seule bannière à la fois, file d'annonces existante |
| Création de lumière / brouillard côté client lourde sous shader | basse | effets client simples (brouillard, teinte), aucun shader à nous |

---

## 14. Comment chaque critère de « fini » sera prouvé

| Critère | Preuve | Tâche |
|---|---|---|
| 1. Branche à jour | merge de `origin/main`, conflits gardant les deux côtés, puis build + JUnit + GameTests verts (`gametest_repete.sh 1` au moins, bilan cité) | T0 |
| 2. Conception écrite avant le code | ce document, relu par les deux critiques (designer nerveux, faisabilité), révisé (§17), **recopié en entier dans `mod/docs/arenes-gameplay.md` dès cette révision** (l'emplacement que demande la fiche ; la copie de `docs/oneshot/` reste la référence du workflow, T15 remet `mod/docs` à jour à la fin) ; découpage §15 | conception, T15 |
| 3. Zones sûres | `ArenaSafeZoneTests` (§3.6), `/arene verifier` des 7 (GameTest `Arena<Id>Tests.layoutIsValid`), `verif_zones_sures.py`, 1 capture de zone par arène | T2, T6 à T12 |
| 4. 7 arènes reconstruites | 7 générateurs `arene_pvp_<id>.py`, `.nbt` dans le mod, JSON complets `active: true`, `verif_acces.py` + `verif_zones_sures.py` + `verif_ancrages.py` verts, `/arene verifier` vert, captures RouteShot regardées (shader : §7.1 étape 5) (vue d'ensemble, zone, gimmick en action, hauteur de joueur) | T6 à T12 |
| 5. Gimmicks codés | ≥ 1 GameTest par gimmick (règle, événement, objectif), annonce HUD + son, réglages `Config`, capture du gimmick déclenché par `/arene dev evenement` | T6 à T12 |
| 6. ≥ 6 objets/interactions | 9 éléments (§5), un GameTest et une capture chacun | T2, T3, T4, T5 |
| 7. Modèles Blockbench | `.bbmodel` dans `art/`, exports, UiShot/RouteShot en main, au sol, inventaire | T13 |
| 8. Défauts lots 1 à 4 | tableau §8 | T14 (+ T1 pour les sous-titres dans `sounds.json`) |
| 9. Interfaces | cibles §12, 3 tailles, 0 `!`, captures regardées | chaque tâche pour ses cibles, T15 pour l'ensemble |
| 10. Contrôle final | build, JUnit, `gametest_repete.sh 3` (bilan lié au commit), `checkEnv` sans `PROBLÈME`, rapport qui dit que personne n'a joué ; requêtes RouteShot/UiShot en attente supprimées | T15 |

GameTests d'arène : comme les tests existants, une arène de test construite à partir de la définition des Portes (`ArenaSessionTests.open`) et d'un `ArenaLayout` posé par `ArenaLayouts.override` avec des positions relatives au test ; les tests de gimmick appellent la classe du gimmick directement (ouverture, phases d'événement) et vérifient l'état du monde et des joueurs. Les tests « arène posée » (`Arena<Id>Tests.layoutIsValid`, un par classe d'arène, sur l'aide commune `ArenaLayoutCheck` de Fondations) importent la vraie arène dans sa dimension : 7 imports, dans un même lot de GameTests (`batch = "arene_pose"`) pour borner la durée.

---

## 15. Découpage (16 tâches)

Règle : deux tâches sans lien de dépendance ne touchent **jamais** le même fichier (elles tournent en même temps dans le même worktree). Fondations écrit une fois pour toutes les fichiers partagés et les points d'accroche ; ensuite chaque tâche ne remplit que ses fichiers. Corrections de la révision (§17) : crochet d'apparition commun, règle du guichet par prédicat, `ArenaFxPayload` générique, un fichier « parts » par arène, `ArenaPickups.refillCrystals`, tests « arène posée » dans la classe de chaque arène, textes de secours par `translatableWithFallback`.

**Fondations (T1) écrit** :
- Java partagé : `Config.java` (tout le §10) ; `ArenaRegistries` et `client/arena/parts/ArenaClientParts` (appels de **toutes** les parts) ; parts vides `ArenaSafeZoneParts`, `ArenaObjectiveParts`, `ArenaCommonParts`, `ArenaTrapParts`, `gimmick/<Id>Parts` ×7 et leurs côtés client (`SafeZoneClientParts`, `ObjectiveClientParts`, `CommonClientParts`, `TrapClientParts`, `client/arena/gimmick/<Id>ClientParts` ×7) ; `ArenaNetwork` + `ArenaGimmickPayload`, `ArenaHitPayload`, `ArenaFxPayload`, nouveaux `Kind` de `ArenaEventPayload` (à la fin) ; `ArenaLayout`, `ArenaLayouts`, lecture dans `Arenas` ; `ArenaDamageRules` et son appel dans `ArenaCombat` ; `ArenaTargets` ; crochet d'apparition `ArenaSessions.addAppearHook` appelé dans `ArenaSessions.enter` et `ArenaDeath.respawn`, `ArenaDeath.startProtection` public ; `ArenaLoadout.setCounterRule` ; `ArenaScoring.addKillListener` ; gardes de `ArenaScore.objective` ; `ArenaPickups.refillCrystals` ; appel des `onClose` de gimmick à `ServerStoppingEvent` dans `ArenaRuntime` ; `gimmick/ArenaGimmick`, `Gimmicks`, 7 classes `<Id>Gimmick` vides, `ArenaEvents`, `ArenaEventClock`, `ArenaPace` ; client `GimmickHudLayer`, `HudPart`, `GimmickFx` ; fichiers de captures UiShot vides dans `client/dev/arena/` (`SafeZoneShots`, `ObjectiveShots`, `CommonShots`, `TrapShots`, `HudShots`, `ModelShots`) et leur inscription ; aide de GameTest `dev/gametest/ArenaLayoutCheck`.
- Ressources : `lang/fr_fr.json` et `en_us.json` (toutes les clés prévues : objets, blocs, entités, annonces, sous-titres, commandes de dev, messages) ; `sounds.json` (§2.6, sous-titres des 25 existants compris).
- Tests : JUnit `ArenaLayoutTest`, `ArenaEventClockTest`, `ArenaPaceTest`, `ArenaScoreObjectiveGuardTest`.
- Environnement et Python : ligne `gametest` du mod `donjon` dans `mod/env/mods.txt` ; `atelier/scripts/arene_pvp_commun.py`, `arene_pvp_json.py`, `compare_nbt.py`, `verif_zones_sures.py`, `verif_ancrages.py`.

| id | Tâche | Après | Fichiers propres |
|---|---|---|---|
| T0 | Merge `origin/main` + vérification | — | conflits (`CLAUDE.md`, `mod/env.gradle`, `mod/env/mods.txt`, `InterregneMod.java`) |
| T1 | Fondations | T0 | liste ci-dessus |
| T2 | Zones sûres + tremplins + chutes | T1 | `ArenaSafeZones`, `ArenaLaunch`, `LaunchArc` (+ JUnit `LaunchArcTest`), bloc `arena_launchpad` (classe, blockstate, modèle provisoire, modèle d'objet), `ArenaSafeZoneParts`, `SafeZoneClientParts`, `SafeZoneHud`, `SafeZoneShots`, `ArenaVerifier`, GameTests `ArenaSafeZoneTests`, `ArenaLaunchTests` |
| T3 | Objectifs | T1 | `arena/objective/*`, `ArenaObjectiveParts`, `ObjectiveClientParts`, `ObjectiveHud`, `ObjectiveShots`, `ArenaObjectiveTests` |
| T4 | Communs : équipement, prime, séries, éclats, marqueur, Frénésie | T1 | `ArenaEquipment`, `ArenaBounty`, `ArenaStreakRewards`, `ArenaLifeShards`, entité `ArenaLifeShard`, `gimmick/ArenaFrenzy`, `ArenaCommonParts`, `CommonClientParts` (marqueur, couronne, éclat), `BountyHud`, `HitMarkerHud`, `EventBannerHud`, `CommonShots`, modèles provisoires éclat/couronne, `ArenaCommonTests` |
| T5 | Pièges et console | T1 | `ArenaTraps`, bloc `arena_console` (classe, blockstate, modèles provisoires), `ArenaTrapParts`, `TrapClientParts`, `TrapShots`, `ArenaTrapTests` |
| T14 | Défauts des lots 1 à 4 | T1 | `ArenaPickups`, `ArenaCooldowns`, `ArenaAirdrops`, `ArenaLoadout` (`applyCrystal`), `ArenaHudLayer`, `Announcer`, méthodes ajoutées à `ArenaPickupTests` et `ArenaAirdropTests`, JUnit `ArenaSoundsSubtitleTest`, `HudShots` |
| T6 | Portes (build + gimmick) | T2, T3, T4, T5 | `atelier/scripts/arene_pvp_portes.py`, `atelier/exports/portes_pvp*`, `structure/arene/portes.nbt`, `arene/portes.json`, `dimension/arene_portes.json`, `worldgen/biome/arene_portes.json`, `gimmick/PortesGimmick`, `gimmick/PortesParts`, `client/arena/gimmick/PortesClientParts`, `PortesFx`, bloc cadre de Porte dorée (modèle provisoire), `dev/gametest/ArenaPortesTests` (dont `layoutIsValid`), `mod/tools/captures-arenes/portes.txt` |
| T7 | Feu | idem | mêmes familles pour `feu` + entité `ArenaLavaBomb` (dans `FeuParts`) ; renommage `structure/arene/feu2.nbt` → `feu.nbt` |
| T8 | Croissant de glace | idem | mêmes familles pour `croissant` + bloc `arena_brazier` |
| T9 | Jungle | idem | mêmes familles pour `jungle` + objet relique |
| T10 | Ténèbres | idem | mêmes familles pour `tenebres` + objet Flamme + `dimension_type/arene_nuit.json` |
| T11 | Piège | idem | mêmes familles pour `piege` |
| T12 | Abysses | idem | mêmes familles pour `abysses` |
| T13 | Modèles Blockbench | T2, T4, T5, T6 à T12 | `art/arene/*`, `art/guichetier/*`, modèles et textures aux chemins déjà posés (lots 1 à 4 et provisoires des tâches), `VendorRenderer`, `ArenaClientParts` (inscription du rendu GeckoLib du guichetier), `AirdropClientParts` (rendu du coffre), `PedestalRenderer`, `ModelShots` |
| T15 | Vérification finale, passation, rapport | toutes | clés de secours rangées dans `lang/*.json`, `mod/docs/mode-pvp.md` (renvoi), `mod/docs/passation-arenes-pvp.md`, `mod/docs/arenes-gameplay.md` (« Livré »), rapport ; build, JUnit, GameTests ×3, UiShot complet, `checkEnv`, requêtes RouteShot/UiShot en attente supprimées |

Vagues : {T0} → {T1} → {T2, T3, T4, T5, T14} → {T6 … T12} (code en parallèle, tâches lourdes en file par le verrou) → {T13} → {T15}. T13 est la seule tâche qui utilise Blockbench (une seule instance) ; elle part après les arènes parce qu'elle remplace les modèles provisoires qu'elles posent.

Chaque tâche : `compileJava` léger pendant le travail, et l'arbre reste **compilable à chaque sauvegarde** (squelettes d'abord : les tâches parallèles compilent le même worktree) ; puis **un** build + ses tests via `heavy.sh`, ses captures, commit de ses seuls fichiers (message en français qui dit le pourquoi). Si un build échoue sur un fichier d'une autre tâche, on attend la fin de cette tâche et on relance une seule fois. Une correction par zone et par tour. Une tâche qui manque d'un point d'accroche ne l'ajoute pas dans un fichier qui n'est pas à elle : elle le note dans son rapport.

---

## 16. Questions pour Duncan (à ne pas trancher)

1. **Influence des objectifs et de la prime** : aucun montant nouveau. Les objectifs paient le montant existant (5) à chaque capture de zone, chaque tenue de relique de 30 s et chaque Porte dorée, seulement s'il y a un adversaire actif. Débit maximal ≈ un objectif toutes les 26 à 30 s par joueur, du même ordre qu'un kill. La prime sur le leader ne paie rien de plus que le « shutdown » existant (8). D'accord avec cette cadence, ou faut-il moins (plafond par joueur, montant plus bas) ou une Influence propre à la prime ?
2. **Rythme du jour** (changement d'arène avec des joueurs dedans) : toujours réservé, rien n'est codé de plus.
3. **Changement de kit** : il devient « libre tant qu'on est dans la zone sûre » (au lieu de 15 s après la protection d'apparition). La protection de 3 s part à la sortie de la zone. D'accord ?
4. **Un allié ne peut pas non plus rentrer dans une zone sûre** (règle « on n'y entre qu'en apparaissant ») : d'accord ?
5. **Équipement d'arène du mod `donjon`** : grappin dans les 7 arènes, paravoile dans la Jungle, cape lestée + trident d'Impulsion dans les Abysses. La paravoile peut sauver d'une chute dans le vide de la Jungle : on la garde (la foudre et la relique la limitent) ?
6. **Sorts de feu sous l'eau** (Abysses) : ils ne marchent pas en vanilla ; on accepte que les mages de feu y soient faibles, ou on prévoit des kits par arène (hors périmètre de ce chantier) ?
7. **Reconstruction du Croissant** : le labyrinthe de 115 cases disparaît au profit de pistes de glisse larges (les couloirs de 2 blocs étouffent le combat). C'est le plus gros changement visuel des 7 : d'accord ?
8. **Ténèbres** : lumière de base relevée (`ambient_light` 0,15 et plus de lanternes) pour « on y voit, un peu sombre » ; à valider à l'œil en jeu.
9. Le grappin du mod `donjon` sous l'eau et la cape lestée avec une armure de kit n'ont jamais été vus en arène : à tester en jeu.
10. **Shader des captures** : la fiche demande Solas, mais Solas n'est fourni par aucun fichier de `main` (ni `mods.txt` ni le pack du lanceur, qui ne déclare que Complementary Unbound), et rien ne se télécharge dans ce chantier. Les captures se feront avec le shader que `syncEnv` installe (Complementary s'il est là, sinon sans shader). Veux-tu ajouter Solas à l'environnement (pack du lanceur + `syncEnv`) dans un chantier à part ?
11. **Porte dorée** : elle ne donne plus d'objet rare (batte et renforts restent au socle doré et au largage, toutes les 5 min) mais des points d'objectif, munitions pleines, Hâte et un saut spectaculaire. D'accord, ou préfères-tu qu'elle donne parfois un objet rare (ce qui contredirait « batte et renforts RARES ») ?

---

## 17. Révision 1 : critiques reçues et suite donnée

Les deux critiques (designer de jeu nerveux, faisabilité/technique) ont relevé 23 points ; plusieurs se recoupent. Toutes ont été vérifiées dans le code ; aucune n'est fausse, deux sont écartées **en partie**.

| Critique | Suite | Où |
|---|---|---|
| Première entrée sans `allowed` (bloquant, relevé deux fois) : `ArenaSessions.enter` ne passe pas par `ArenaDeath.respawn` | **Acceptée.** Crochet d'apparition unique `ArenaSessions.addAppearHook`, appelé à l'entrée et à la réapparition ; GameTest « première entrée » | §3.2, §3.6, §15 |
| Guichet refusé (« refused.protection ») : la règle vit dans `ArenaLoadout.justAppeared`, pas dans `ArenaKitParts` (bloquant) | **Acceptée.** Prédicat `ArenaLoadout.setCounterRule` posé par Fondations, rempli par les zones sûres depuis leurs parts | §3.1, §15 |
| `LaunchArc` avec 0,98 à l'horizontale (vanilla : 0,91 en l'air) ; JUnit qui se vérifie lui-même | **Acceptée.** Constantes de `LivingEntity.travel`, simulation indépendante + cas chiffré à la main, mesure d'un saut réel journalisée | §3.3, §13 |
| Objectifs sans garde, relique toutes les 5 s = 60 Influence/min, farm seul la nuit | **Acceptée pour les gardes et la cadence** (adversaire actif, inactivité ; relique = une tenue de 30 s). **Écartée en partie** sur « nouvelle économie » : la décision écrite de Duncan prévoit déjà l'Influence « par objectif » au montant existant (`ArenaScoring.objective` était prévu pour ce chantier) ; seule la cadence est une décision réservée, posée en question 1 | §2.4, §10, §16 |
| Fichiers communs dans une vague (charges utiles dans `ArenaNetwork`, une seule `ArenaGimmickParts`, Frénésie qui a besoin d'`ArenaPickups`, guichet dans `ArenaLoadout`, `ArenaLayoutTests` sans propriétaire, `applyCrystal` hors de T14) — relevé deux fois | **Acceptée.** `ArenaFxPayload` générique ; un `<Id>Parts` et un `<Id>ClientParts` par arène ; `refillCrystals` écrit par Fondations ; `layoutIsValid` dans la classe de tests de chaque arène ; `ArenaLoadout` ajouté à T14 | §2.2, §2.5, §15 |
| Gimmicks qui visent morts et joueurs en zone (foudre sur les nids, Maelström qui déplace la caméra de mort) — relevé deux fois | **Acceptée.** `ArenaTargets.fighters` : vivant, hors zone, dans la boîte | §2.2, §4.3, §4.7 |
| Zone sûre qui neutralise les renforts (auteur remonté au maître), effets posthumes annulés, intrus invulnérable | **Acceptée.** Auteur direct seulement ; seuls les `allowed` sont protégés | §2.3, §3.2 |
| Relique / Flamme / prime perdues à la déconnexion | **Acceptée.** Crochets `addExitHook` : relique renvoyée, prime levée | §2.4, §5 |
| Portes : vitesse remise à zéro par `teleportTo`, pas de plafond, salle du trésor refuge | **Acceptée.** Vitesse imposée après la téléportation, plafond `portes.maxSpeed`, salle du trésor supprimée | §4.5, §10 |
| Kill de piège crédité au dernier frappeur ; « alliés épargnés » impossible pour une trappe | **Acceptée.** `ArenaKillCredit.hit` sur chaque ennemi du volume ; alliés épargnés seulement pour les pièges à dégâts directs | §4.4 |
| Abysses injouables sans cape ; crochet du grappin d'un mort | **Acceptée.** Respiration aquatique réappliquée + alerte admins ; crochet retiré à la mort | §3.2, §4.7, §5 |
| GameTests qui supposent un faux joueur qui bouge | **Acceptée.** Expulsion par téléportation au point `sortie` ; assertions sur positions après téléportation ou vitesses | §3.1, §3.6, §9 |
| États qui survivent (modificateur de glace, `onClose` après la sauvegarde, Darkness effacée, entités sauvées) | **Acceptée.** Id `arene_…`, `ServerStoppingEvent` + état de repos à `onOpen`, effets réappliqués, entités jamais sauvées ; la Flamme n'utilise plus de blocs de lumière | §2.2, §4.1, §4.6 |
| Porte dorée (objet rare toutes les 60 s), série de 7 (Bouclier), Frénésie (tous les socles) contredisent « batte et renforts RARES » et « gros bonus toutes les 3 min sans annonce » | **Acceptée.** Porte dorée sans objet rare (question 11), série de 7 = soin + munitions, Frénésie = cristaux seulement | §4.5, §5 |
| Prime en doublon avec le « shutdown » existant | **Acceptée.** La prime ne paie aucune Influence en plus ; question 1 | §5, §16 |
| Solas absent de `main` | **Acceptée.** Captures avec le shader réellement installé, question 10 | §7.1, §16 |
| Sorties de zone qui contredisent le vérificateur (glissière remontable, tube vitré, trappe dans l'eau, arc dans l'eau) | **Acceptée.** Glissière qui finit 4 blocs au-dessus de la piste en surplomb ; `type: chute` (puits ouvert, colonne libre) ; atterrissage dans l'eau ≥ 3 accepté | §3.3, §3.4, §3.6, §4.1, §4.4, §4.7 |
| Jungle : l'Orage frappe surtout les nids | **Acceptée** (même correction que le ciblage) | §4.3 |
| Conception attendue dans `mod/docs/arenes-gameplay.md` | **Acceptée.** Recopiée en entier à cette révision ; T15 la met à jour | §14 |
| Exemple `accessoire:cape` pour la cape lestée (c'est `back` ; la paravoile est `cape`) | **Acceptée.** Exemple corrigé, emplacements relevés dans le jar | §4.7, §9 |
| Musique de foule hors périmètre ; Porte dorée et braseros sans modèle ; clés de langue brutes avant T15 | **Acceptée.** Corne du jeu de base ; cadre de Porte dorée et brasero au §11 ; `translatableWithFallback` | §2.6, §5, §11 |
| « Écarter les critiques fausses » | **Écartée en partie** : le point « montée de vitesse sans plafond donne des recalages moved too quickly » vaut surtout pour une vitesse lancée par le client ; une vitesse imposée par le serveur avec `hurtMarked` n'est pas recalée. Le plafond est gardé quand même, pour la lisibilité et les chutes | §4.5 |
