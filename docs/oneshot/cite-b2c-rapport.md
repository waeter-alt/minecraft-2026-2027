# Rapport final : cité impériale B2c, « interfaces des boutiques, raretés et jetons », et récapitulatif B2a, B2b, B2c

Chantier lancé le 2026-12-09 à 09:41 UTC depuis `feature/cite-b2b` (`107155a7`), dernier commit à 12:37 UTC (`9b4ca0ff`), sur une échéance de 10 h. Il n'y a pas eu d'arrêt anticipé. Rien n'est poussé et aucune PR n'est ouverte.

**À retenir d'abord :**
- **Personne n'a testé en jeu.** Toutes les preuves viennent de tests automatiques et de captures prises par des robots (UiShot, PlayDriver). Aucun humain n'a encore acheté, vendu, misé ou ouvert un inventaire.
- La dernière vérification complète est postérieure au dernier changement de code (13:29 à 13:37, heure locale) : build vert, **570 JUnit** verts (0 échec, 0 ignoré), **141 GameTests** verts, `checkEnv` sans `PROBLÈME`, **UiShot : 328 captures, `Layout problems: 0`**.
- Les trois chantiers sont **empilés** : B2c contient B2b, qui contient B2a. L'ordre de merge est imposé (voir §1).

---

## 1. Les trois branches et l'ordre de merge

| Chantier | Branche (worktree `.claude/worktrees/<slug>`) | Tête | Part de | Commits propres |
|---|---|---|---|---|
| B2a, urbanisme et vie de la cité | `feature/cite-b2a` | `f8a98f94` | `a461e537` (= `origin/main`, PR #139) | 36 |
| B2b, des boutiques qui disent ce qu'elles sont | `feature/cite-b2b` | `107155a7` | tête de B2a | 37 |
| B2c, interfaces, raretés et jetons | `feature/cite-b2c` | `9b4ca0ff` | tête de B2b | 15 |

Vérifié avec `git merge-base --is-ancestor` : B2a est dans B2b, et B2b est dans B2c. `origin/main` n'a pas bougé depuis `a461e537` : il n'y a aucun conflit à prévoir avec main.

**Ordre de merge : B2a, puis B2b, puis B2c.**

**Piège des PR empilées** (mémoire `project-alpha-status`, déjà arrivé avec #109 et #111) : si une PR a pour base une branche déjà mergée, son merge atterrit dans cette branche morte, pas dans main. Pour l'éviter :
1. Ouvrir et merger la PR de B2a vers `main`.
2. **Avant** de merger B2b, vérifier que sa PR a bien `main` comme base (la changer si elle pointe sur `feature/cite-b2a`), puis la merger.
3. Faire de même pour B2c.
4. Après chaque merge : `git fetch` puis `git merge-base --is-ancestor <tête> origin/main`. Les têtes à contrôler sont `f8a98f94`, `107155a7` et `9b4ca0ff`.

---

## 2. B2c : chaque critère et sa preuve

| # | Critère | Statut | Preuve (fichier ou journal) |
|---|---|---|---|
| 1 | `ShopScreen`, `ServiceScreen` (HdV), `BankScreen`, `MarketScreen` et `ArcheryScreen` refaits d'après la maquette | Fait | Commits `c57e87c0` (boutiques et HdV sur la nouvelle base `CatalogScreen`, fiche avec l'infobulle réelle, prix dans le bouton commun `PriceButton`), `17335135` (disposition étroite), `c619c933` (banque, marché, tir), `0284b836` (verbes du marché) et `9b4ca0ff` (onglet « Vendre à l'Empire » entier). Captures : `mod/docs/oneshot/cite-b2c/uishot-done.txt` (328 captures à 1553×1011 @2/@3/@4 et 1024×768 @3, `Layout problems: 0`), et 18 planches `planche-*.jpg` dans le même dossier. Côté serveur (lots, Tout vendre, rachat, chevaux un par un) : `b36ec0f2`, avec les GameTests `buyBackFailsWhenTheEmpireResoldIt` et `horsesAreBoughtOneAtATime` (`run/gametest.log` : « All 141 required tests passed »). |
| 2 | Traductions `fr_fr` des mods sans français | Fait | `5c1c6d54` : 36 clés pour Elemental Wizards et le sac en cuivre. Le test `TraductionsBoutiquesTest` est vert (journal, T3 : « 0 objet vendu sans nom français »). |
| 3 | Jetons | Fait, sauf une mise réelle à une table | `e283666c` : `interregne:jeton` modélisé dans Blockbench (le hook a répondu : `art/jeton.bbmodel`, `models/item/jeton.json`). Le croupier vend et rachète au pair. Les trois `kirriscasino.json` (`mod/env/config`, `launcher/pack/config`, `launcher/serveur/config`) sont en jetons, vérifiés par `KirriJetonsConfigTest`. L'HdV refuse les jetons et les sacs à dos. GameTests `dixCouronnesDixJetonsDixCouronnes` et `theEmpireRefusesTokens` verts. Captures : `planche-casino-acheter.jpg`, `planche-casino-encaisser.jpg`, `jeton-en-main-au-sol-machines-a-sous_s4.jpg` et `jeton-dans-l-inventaire_s2.jpg`. |
| 4 | Aucun légendaire en boutique | Fait | `e283666c` : les 25 offres aether et aeternium sont retirées (−21 dans `armurier.json`, −4 dans `mage.json`, rien d'autre ne change). `BoutiquesSansLegendaireTest` est vert, et `grep aether\|aeternium cite_shops/*.json` ne trouve plus rien. |
| 5 | Raretés | Fait ; à relire (table) | Cœur : `6d079700`. Client (nom coloré, ligne « Rareté », cadre dans chaque case) et générateur : `0dbbddff`. Data map générée sur 3 312 objets : `bda10c54`. Tests `RareteReglesTest` (9), `RareteDataMapTest` (2) et `RareteTableTest` (1), tous verts. Table : `mod/docs/raretes/table.tsv` (une ligne par objet) et `mod/docs/raretes/resume.txt`. Captures : `planche-inventaire.jpg` (vanilla), `planche-conteneur.jpg` (sac Sophisticated Backpacks) et `cadre-sous-le-nombre-pile-de-64.png`. Le grappin, le paravoile et la cape lestée sont légendaires (voir `corrections.json` et les captures). |
| 6 | Marché impérial sans bandeau ni ligne de bas de page | Fait (écran) | `c619c933` et `0284b836`. Capture : `planche-block-market.jpg`. L'information « Trésor + bourse » passe dans la ligne des têtes de colonnes. Les deux lignes de chat du crieur ne sont pas touchées (Q5). |
| 7 | Clé « forgeron » enregistrée une seule fois | Fait | Le forgeron était déjà corrigé (`1a9724ba`) et reste gardé par `onlyOneSmith`. B2c a trouvé un autre doublon, **`banquier`**, et l'a retiré (`b36ec0f2`). Le nouveau GameTest `noVendorRegisteredTwice` refuse toute clé enregistrée deux fois. Les deux tests sont verts. |
| 8 | Build, JUnit, GameTests et `checkEnv` au vert | Fait | `9b4ca0ff` et `run/` du worktree : `fix-build.log` (exit 0), `build/test-results/test` (570 tests, 0 échec), `gametest.log` (141 sur 141) et `fix-checkenv.log` (0 ligne `PROBLÈME`). Journal : « correction T8 ». |
| 9 | Rapport des trois chantiers | Fait | Ce document. |

---

## 3. Récapitulatif de ce qui est fait (B2a, B2b, B2c)

**B2a, urbanisme et vie de la cité** (rapport complet : `.claude/oneshot/cite-b2a/rapport.md`) :
- **Remparts** : tours de hauteur doublée, avec escalier à vis et étages éclairés. La sortie sud est refaite et a un vrai revers côté ville.
- **Passages entre quartiers** : tours-portes au V, perron droit, escaliers au Croissant.
- **HdV et casino** : tournés au nord.
- **Place du marché** : 8 étals avec leurs marchands et 7 caisses Blockbench. Un objet se vend toujours plus cher que son prix de rachat.
- **PNJ** : le crieur est sorti de la fontaine, et les positions d'apparition sont vérifiées par un test.
- **Quartiers** : 1 parcelle sur 3 est gardée.
- **Auberge** : uniquement des plats MineColonies.
- **Salle des portails** : 4 portails, dont l'arène du jour. Ce portail ne téléporte pas encore.
- **Bancs et bornes** : on peut s'asseoir sur les bancs, et les bornes éclairent au niveau 9.
- **Onglet créatif** : un seul onglet « Cité impériale ».

**B2b, des boutiques qui disent ce qu'elles sont** (rapport : `.claude/oneshot/cite-b2b/rapport.md`, visite : `mod/docs/passation-cite-b2b.md`) :
- **Les 15 boutiques** sont reconstruites d'après leurs concepts, avec environ 90 pièces Blockbench, dont 19 pièces géantes.
- **Entrées et portes** : plus de double entrée. Les charnières des doubles portes sont corrigées.
- **Façades** : enseignes sur la bonne façade, auvents droits et inclinés, robinet sans vasque.
- **Horloges** : cadrans géants dont les aiguilles suivent l'heure.
- **Bannières** : bannières en tissu au palais, à l'HdV, à la banque et dans la salle du trône.
- **Éclairage** : une passe d'éclairage dans chaque bâtiment.
- **Shader** : Solas est déclaré dans le pack.

**B2c, interfaces, raretés et jetons** (ce rapport) :
- **Écrans** : les cinq écrans sont refaits d'après la maquette, qui est copiée dans `mod/docs/maquette-boutiques.html`.
- **Achat et vente** :
  - lots payés en une fois ;
  - Maj+clic pour acheter ;
  - « Tout vendre », borné et confirmé à l'HdV ;
  - rachat de ses ventes récentes, sans duplication à l'HdV ;
  - chevaux et services achetés un par un.
- **Raretés** : 5 raretés, dans les boutiques et dans tous les inventaires.
- **Casino** : il fonctionne en jetons.
- **Légendaires** : plus aucun en boutique.
- **Traductions** : noms français des objets vendus.
- **Doublon** : `banquier` retiré.
- **Au passage** :
  - la **question 15 de B2a** est réglée : les ~52 offres ajoutées à la main sont maintenant dans `gen_boutiques.py` (dictionnaire `REPRISES`), et relancer le script ne les perd plus ;
  - Small Ships est ajouté au client de dev pour que la table de rareté couvre ses objets (Q8).

---

## 4. Table de rareté (jointe : `mod/docs/raretes/table.tsv`, résumé : `mod/docs/raretes/resume.txt`)

3 312 objets classés. Seuls les 377 objets non communs sont écrits dans la data map : un objet absent vaut commun.

| Mod | Commun | Peu commun | Rare | Épique | Légendaire |
|---|---:|---:|---:|---:|---:|
| **Total** | **2 935** | **146** | **102** | **101** | **28** |
| minecraft | 1 269 | 37 | 13 | 13 | 0 |
| create | 684 | 11 | 0 | 4 | 0 |
| interregne | 218 | 0 | 0 | 0 | 0 |
| minecolonies | 219 | 5 | 2 | 0 | 0 |
| domum_ornamentum | 98 | 0 | 0 | 0 | 0 |
| kirriscasino | 77 | 3 | 1 | 0 | 0 |
| armory_rpgs | 73 | 0 | 0 | 0 | 0 |
| sophisticatedbackpacks | 52 | 5 | 1 | 1 | 0 |
| arsenal | 44 | 0 | 0 | 0 | 0 |
| relics_rpgs | 43 | 0 | 5 | 0 | 0 |
| smallships | 39 | 0 | 0 | 0 | 0 |
| donjon | 27 | 0 | 0 | 0 | 3 |
| jewelry | 25 | 11 | 12 | 12 | 0 |
| elemental_wizards_rpg | 21 | 19 | 2 | 18 | 2 |
| mrpg_lib | 12 | 0 | 0 | 0 | 0 |
| structurize | 9 | 0 | 0 | 0 | 0 |
| archers | 7 | 11 | 9 | 9 | 5 |
| paladins | 6 | 17 | 19 | 14 | 9 |
| rogues | 2 | 17 | 16 | 12 | 8 |
| wizards | 2 | 6 | 19 | 18 | 1 |
| runes | 5 | 3 | 2 | 0 | 0 |
| spell_engine | 2 | 1 | 0 | 0 | 0 |
| sophisticatedcore | 1 | 0 | 0 | 0 | 0 |
| skill_tree_rpgs | 0 | 0 | 1 | 0 | 0 |

- **Les 28 légendaires** : les 3 objets de donjon (grappin, paravoile, cape lestée), plus 25 objets aether ou aeternium des mods RPG (vérifié dans la table : aucun autre légendaire). Aucun de ces 25 n'est vendu : on ne les trouve qu'en butin.
- **43 objets « douteux »** : le mot-clé du matériau s'applique à un objet qui n'est ni un équipement ni le matériau lui-même. Exemples : `minecraft:iron_bars`, `iron_door`, `golden_apple`, `golden_carrot`, les armures de cheval, `diamond_ore`, `create:netherite_backtank`, les fenêtres de fer de Create, les sacs Sophisticated, les pierres `runes:arcane/frost_stone`, et `kirriscasino:gold_mirror` et `slot_machine_ruby`. La liste complète est dans `resume.txt` (Q2).
- **245 objets « à classer avec Duncan »** : tous les objets `interregne` (218) et `donjon` (27, hors les trois légendaires). Ils sont pour l'instant communs (Q1).
- **Mods du pack absents du client de dev**, donc absents de la table : appleskin, bookshelf-lib, collective, coroutil, distanthorizons, enchantment-descriptions, gazebos, jei, lithium, owo-lib, prickle, simple-voice-chat, towntalk, tree-harvester, what-are-they-up-to, worldedit et xaeros-world-map. On suppose qu'ils n'ajoutent aucun objet à vendre ou à porter. **Ce n'est pas vérifié jar par jar**, sauf gazebos.

---

## 5. Ce qui reste ou n'est qu'à moitié fait

**B2c**
- **Doc périmée** : `mod/docs/cite-imperiale-jeux.md` (lignes 10-11) et `passation-cite-imperiale.md` (ligne 107) décrivent encore un casino en Couronnes, avec un changeur qui épargne les pièces simples. Ces fichiers sont hors de la liste de B2c ; c'est à corriger avant la PR.
- **Relectures : petits défauts non corrigés**
  - Un objet dont l'armure vient de ses modificateurs par défaut, et non du composant, n'est pas vu comme un équipement par `estEquipement`. Il peut alors sortir « douteux » à tort.
  - Le total affiché de « Tout vendre » est surestimé si un vendeur a deux lignes de rachat pour le même objet. Le serveur recalcule et refuse un prix différent, donc il n'y a pas de perte, seulement un refus.
  - En disposition moyenne, le rail d'onglets ne montre pas le nombre d'articles.
  - Small Ships est déclaré `client` dans `env/mods.txt`, alors que le pack le déclare `both`. Le serveur de dev ne l'a donc pas.
- **Stocks des boutiques** : les 21 lignes retirées au milieu de `armurier.json` décalent les indices de stock, une seule fois, dans un monde déjà joué (Q6).

**Reliquats de B2a et B2b encore ouverts** (détail dans leurs rapports)
- Le portail d'arène ne téléporte pas.
- `Cite_test_80` n'est pas publié et doit d'abord être régénéré.
- La passation B2b est en partie périmée (horloge nord, éclairage).
- `EgliseBuildTest` n'est pas durci (3 aiguilles acceptées au lieu de 4).
- Environ 117 petites bannières des remparts n'ont pas été agrandies.
- Les étals n'ont que 2 caisses chacun, et un tonneau vanilla vide au milieu.
- Défauts notés dans B2a, non repris depuis : une borne murée en 2794 -13 -165, environ 390 cases à lumière 0 sur les terrasses d'angle, et le chat de la tourelle.
- 266 fichiers de B2a ne diffèrent que par les fins de ligne. Ils n'ont pas été commités.
- `reduire_plan.py --verifier` reste figé sur le plan du 2026-12-07.

---

## 6. Ce qui n'est PAS vérifié

- **Aucun test en jeu par un humain, sur aucun des trois chantiers.** Personne n'a encore :
  - marché dans la cité, ni ouvert une boutique, ni acheté ou vendu à la main ;
  - utilisé « Tout vendre » ou le rachat ;
  - misé un jeton à une table Kirri.

  La capture du casino montre les jetons en main et au sol devant les machines, **pas une partie jouée**. Que Kirri accepte les jetons se déduit de la config (JUnit) et du fait qu'il acceptait déjà une Couronne, qui n'est pas un lingot non plus.
- **Couleurs hors infobulle** : le nom affiché au-dessus de la barre d'action quand on change d'objet, et les noms d'objets dans le chat, gardent la couleur vanilla (Q9).
- **Cadres dans l'écran d'un autre mod** : sur `planche-conteneur.jpg`, l'infobulle du grappin cache la plupart des cases du sac. Le nom coloré et la ligne « Rareté » se voient bien, mais le cadre ne se juge pas clairement à cette taille. Le cadre est net sur `cadre-sous-le-nombre-pile-de-64.png` (barre d'action : bleu pour rare, violet pour épique, nombre lisible par-dessus). Les écrans de mods qui dessinent leurs objets sans `renderItemDecorations` n'auront pas de cadre. Aucun mixin n'a été ajouté.
- **Mods non couverts** : les 17 mods du pack absents du client de dev (§4) ne sont pas vérifiés jar par jar.
- **Pas de multijoueur** : stocks partagés de l'HdV à plusieurs, rachat pendant qu'un autre joueur achète. Seuls les GameTests simulent un second joueur.
- **B2a et B2b** : rien n'a été rejoué dans B2c. Les GameTests et JUnit de B2c tournent sur tout le code empilé et sont verts, mais aucune capture de la cité n'a été refaite.

---

## 7. Questions pour Duncan (sans doublon)

**B2c**
1. **Q1 (réservée)** : le classement des 245 objets propres au projet. Ce sont les objets `interregne` (couronnes, lingots, caisses, blocs de la cité, bannières…) et les objets `donjon` autres que les trois légendaires (ancrage, banc, casier, cadran, bouches, clés, œufs…). Ils sont communs en attendant. Pour corriger : `mod/tools/raretes/corrections.json`, puis relancer le générateur.
2. **Q2 (réservée)** : les 43 objets douteux de `resume.txt`. Faut-il, par exemple, garder les barres de fer et les carottes dorées en peu commun, les sacs à dos en peu commun ou en rare, et le minerai de diamant en rare ?
3. **Q3** : la ligne « Rareté : Commun » s'affiche sur tous les objets communs, comme le demande la spécification. Faut-il la retirer pour alléger les infobulles ?
4. **Q4** : la saisie libre du montant à la banque n'est pas dans la maquette. Elle est gardée sous la grille des montants. On la garde ?
5. **Q5** : le bandeau du marché est retiré. Les deux lignes de chat du crieur (« Pour les grosses cargaisons… », « L'Empire vend cher… ») restent. Faut-il les retirer aussi ?
6. **Q6** : les stocks de l'armurier et du mage sont décalés une fois dans les mondes déjà joués. Proposition : on l'accepte (alpha).
7. **Q7** : le périmètre de « Tout vendre » à l'HdV. Aujourd'hui, seules les 27 cases du sac comptent (ni la barre d'action ni l'objet tenu), et seulement les objets listés ou couverts par un tag de la table de rachat. Il faut confirmer en deux clics, et une vente crée au plus 12 lots. Faut-il élargir ou restreindre ?
8. **Q8** : faut-il garder Small Ships dans le client de dev (`env/mods.txt`) ? Et faut-il le passer en `both`, comme dans le pack ?
9. **Q9** : faut-il un mixin pour colorer aussi le nom au-dessus de la barre d'action et les noms d'objets dans le chat ?

**Merge**

10. Comment ouvrir les PR : trois PR vers `main` mergées dans l'ordre (règle « une PR = un sujet », avec le contrôle du §1), ou une seule PR depuis `feature/cite-b2c` ?

**Encore ouvertes depuis B2a et B2b** (les doublons sont fusionnés ; la question 15 de B2a est réglée par B2c, voir §3)

11. **Arène du jour** : comment les 7 arènes arrivent-elles sur le serveur ? (a) en dimension du mod, (b) sur un serveur à part, (c) portail inactif en attendant. Le jour 1 est-il bien lundi ? À minuit, faut-il vider la file ou garder les inscrits ? *(B2a 1-3)*
12. **Shader** : faut-il activer Solas par défaut dans le client de test et retirer Complementary du pack des joueurs ? Les captures de nuit sous Solas sont à refaire après l'éclairage. *(B2a 4, B2b 12)*
13. **Monde de test** : régénérer `Cite_test_80`, puis le publier sur la release publique ? *(B2b 1)*
14. **Marché** : faut-il garder la disposition 3 + 3 au sud et 1 + 1 au nord ? Garder les arches d'entrée et le texte « MARCHÉ » ? Remplacer le tonneau du milieu des étals (comptoir nu ou troisième caisse) ? Valider les prix, avec la règle « vente toujours plus chère que le rachat », et les noms de rayon ? *(B2a 9, 12, 13, 16 ; B2b 13)*
15. **Remparts et accès** : faut-il doubler toute la tour ou seulement la partie au-dessus du chemin de ronde ? Le ressenti de la sortie sud et des tours-portes à toit rouge vous va-t-il ? Perron du V ou rampe ? Escalier ou rampe au Croissant ? *(B2a 5-8)*
16. **Auberge et bancs** : noms MineColonies ou anciens noms ? Faut-il une catégorie Boissons ? L'icône de la nuitée vous va-t-elle ? Les tabourets doivent-ils devenir des sièges ? *(B2a 10, 14)*
17. **Quartiers** : 11 parcelles gardées sur 31, ou plus ? Comment lire les bords de terrasse ? Que faire de la terrasse est Y78 ? Faut-il trier aussi les maisons à colombages ? Quartiers 26/27 ? *(B2a 17-21)*
18. **Portes et entrées** : quel défaut de porte voyiez-vous ? Garder le portail à 4 battants du palais ? L'arche de la banque se lit-elle comme une double entrée ? Le guichet décalé d'un demi-bloc vous va-t-il ? L'HdV et la forge sans porte ? *(B2b 2, 3, 5, 6)*
19. **Rendu des boutiques** (sur les captures de `mod/docs/img/cite-b2b/`) : faut-il confirmer l'ardoise de l'église et les portes centrées (Q13 et Q14 d'avant) ? Que penser de l'horloge d'environ 11 blocs et du cadran nord plus haut ? Des 11 écarts aux concepts ? De l'apparence de chaque boutique ? Qui domine le sud, la forge ou le stand de tir ? *(B2b 4, 7, 9-11)*
20. **Bannières** : la bannière du palais est posée sur un attique et décalée d'un demi-bloc. La bannière qui ondule sert aussi à l'intérieur. Faut-il agrandir les quelque 117 petites bannières ? *(B2b 8)*
21. **Éclairage et petits choix** :
    - des lanternes partout, combles compris ?
    - la couleur des particules de la banque ?
    - textures en 16× ou 32× ?
    - la vitre plombée ?
    - la lumière de la rosace ?

    *(B2b 14, 15)*
22. **Divers et outils** :
    - le tableau des intendants doit-il rester aussi dans l'onglet « interregne » ?
    - faut-il un objet pour le trésor de la banque ?
    - faut-il geler `reduire_plan.py` ?
    - faut-il normaliser les 266 fins de ligne ?
    - faut-il corriger la borne murée, les terrasses d'angle sombres et le chat de la tourelle ?
    - faut-il `allowCommands=1` dans `cite_test_world.sh` ?
    - validez-vous la mémoire des tests à 4 Go dans `build.gradle` ?
    - faut-il un chantier pour les blocs vanilla qui restent ?

    *(B2a 22-25, B2b 16)*

---

## 8. Processus

Cette tâche T9 n'a lancé aucune commande lourde (ni Gradle, ni client, ni serveur) : elle n'a fait que lire et écrire. Les tâches précédentes passaient toutes par `heavy.sh`.
