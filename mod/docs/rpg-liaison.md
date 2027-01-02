# RPG, lot 1 : sorts sur les armes (Table de Liaison)

Vue d'ensemble du chantier : [rpg.md](rpg.md). Ce lot ne s'active que si Spell Engine est chargé.

## Emplacements

Une baguette ou un bâton se pose dans la Table de Liaison de Spell Engine et reçoit des sorts en plus de son sort natif (Brûlure pour la baguette novice, Trait arcanique pour la baguette arcanique, etc.). Le nombre de sorts liables dépend de la qualité de l'arme :

| Qualité | Règle | Emplacements |
|---|---|---|
| Baguette novice | baguette de rang 0 | 1 |
| Baguette d'école | baguette de rang 1 ou 2 | 2 |
| Bâton | bâton de rang 1 ou 2 | 3 |
| Netherite ou Cristal | toute arme de rang 3 ou plus (netherite, cristal, rubis, smaragdant, aeternium, aether, uniques) | 4 |

Le rang est celui des tags `rpg_series:loot_tier/tier_N_weapons` des mods d'armes.

### Armes de mêlée (décision de Duncan, 2026-12-11)

Les armes de voleur, de guerrier et de paladin se lient aussi, aux mêmes règles que les baguettes et bâtons : la table leur propose directement la liste des sorts de leur classe, sans parchemin, au prix du rang du sort, et délier est gratuit. Leur **compétence fixe** (`fan_of_knives` de la dague, `whirlwind` de la double hache…) reste et ne compte pas dans les emplacements.

| Arme | Classe (vivier) |
|---|---|
| dagues, faucilles (Rogues & Warriors, uniques d'Arsenal) | voleur (`rogue`) |
| doubles haches, glaives (Rogues & Warriors, uniques d'Arsenal) | guerrier (`warrior`) |
| épées de Minecraft et épée longue, claymores, grands marteaux, masses (Paladins, uniques d'Arsenal) | paladin (`paladin`) |

Même échelle 1/2/3/4 que les baguettes et bâtons, par matériau :

| Matériau | Rang | Emplacements |
|---|---|---|
| silex, pierre, bois | 0 | 1 |
| fer, or (l'or n'a pas de rang de butin : compté comme le fer) | 1 | 2 |
| diamant | 2 | 3 |
| netherite, rubis, aeternium, aether, uniques d'Arsenal | 3 et plus | 4 |

Les **épées** (six de Minecraft, épée longue d'Arsenal, cimeterre et épée de chef de MineColonies, épée en carton de Create) prennent les sorts du **paladin** (Duncan, 2026-12-31) ; leur compétence reste au clic droit, hors des places. L'épée longue, comme les autres armes uniques « sw », fait d'abord choisir son sort propre en main.

Les lances, haches ordinaires, arcs, arbalètes et boucliers ne prennent aucun sort de classe.

**Code : `rpg/liaison/ArmesLiees`.**

- Une **table statique** liste chaque arme (identifiant, vivier, baguette ou bâton, rang, qualité, sort natif, mêlée). Les armes de mêlée y sont produites par matériau et par type (`meleeMateriaux`, `meleeUniques`), avec `rangMateriau` et `emplacementsMelee(rang)`. Elle est statique parce que les tags d'objets ne sont pas encore chargés quand on modifie les composants par défaut. Une arme absente du jeu (mod non installé, armes « aether » sans le mod Aether) est simplement ignorée.
- `emplacements(baton, rang)` donne la règle ci-dessus ; un test vérifie que chaque ligne de la table la respecte.
- `natifs(nbSorts, choix)` compte les sorts qui occupent déjà une place : ceux du conteneur, plus 1 si l'arme porte un **choix de sort** (`SPELL_CHOICE`) pas encore fait. Le sort choisi en main entre plus tard dans le conteneur et prend une place.
- Abonnement à `ModifyDefaultComponentsEvent` en priorité `LOWEST` (après les patches de `rpg_series` et de Spell Engine). Pour chaque arme, le conteneur de sorts par défaut est gardé (accès MAGIC, sort natif) et reçoit :
  - le vivier `interregne:liaison/<vivier>` ;
  - `max_spell_count` = natifs + emplacements ;
  - `extra_tier_binding` = 1 pour les armes à 4 emplacements : les viviers n'ont que trois rangs de sorts (2, 3 et 4), il faut donc pouvoir lier deux sorts d'un même rang pour remplir la quatrième place.
- Repli : si une arme n'a pas de conteneur, il est reconstruit depuis `SpellContainers.forMagicWeapon()` (`forMeleeWeapon()` pour la mêlée, sans compétence fixe) et le sort natif noté dans la table (compté dans le log `armes liables (… conteneurs reconstruits)`).

Comme ce sont des composants **par défaut**, toutes les piles (butin, boutique, créatif) sont liables sans conversion, et client et serveur voient la même chose.

**Armes à choix de sort.** `wizards:staff_wizard`, `wizards:aether_wizard_staff`, `elemental_wizards_rpg:staff_elemental` (vérifié : il porte un choix, `elemental_wizards_rpg:weapon/elemental_staff`), `elemental_wizards_rpg:staff_aether`, `elemental_wizards_rpg:unique_staff_1` et les bâtons uniques d'Arsenal (sauf `unique_staff_heal_2` et `unique_staff_heal_sw`, qui ont Choc sacré en natif). Tant que le joueur n'a pas choisi le sort en main (clic droit), la table ne propose rien.

## Viviers

Tags du registre des sorts, dans `src/main/resources/data/interregne/tags/spell/liaison/`. Chaque entrée renvoie à un tag `spell_book/*` d'un mod d'armes, avec `"required": false` pour qu'un mod absent ne casse rien. Ils se règlent donc par datapack.

| Vivier | Contenu | Armes |
|---|---|---|
| `arcane`, `fire`, `frost` | livres de Wizards | baguettes et bâtons de l'école |
| `aqua`, `terra`, `wind` | livres d'Elemental Wizards | baguettes et bâtons de l'élément |
| `priest` | livre de prêtre de Paladins | baguettes et bâtons sacrés, `unique_staff_heal_2`, `unique_staff_heal_sw` |
| `arcane_fire_frost` | les trois écoles de Wizards | `staff_wizard`, `aether_wizard_staff`, `unique_staff_damage_sw` |
| `aqua_terra_wind` | les trois éléments | `staff_elemental`, `staff_aether`, `unique_staff_1` |
| `arcane_fire`, `arcane_frost`, `fire_frost`, `arcane_priest` | deux écoles | bâtons uniques d'Arsenal, d'après leur choix `arsenal:weapon/staff_*` |
| `rogue` | `#rogues:spell_book/rogue` : `slice_and_dice`, `shock_powder`, `shadow_step`, `vanish`, `bear_trap`, `mutilate` | dagues et faucilles |
| `warrior` | `#rogues:spell_book/warrior` : `throw`, `throw_net`, `charge`, `shout`, `last_stand`, `mortal_strike` | doubles haches et glaives |
| `paladin` | `#paladins:spell_book/paladin` : `flash_heal`, `blessed_strikes`, `divine_protection`, `judgement`, `battle_banner`, `immolation` | claymores, grands marteaux, masses |

Comme les viviers d'école, ceux de classe ont deux sorts de chaque rang 2, 3 et 4 : ce sont les sorts du livre de la classe.

La baguette novice de Wizards (sort natif de feu) prend le vivier `fire`.

## Prix

La Table de Liaison ne prend plus ni niveaux d'XP, ni lapis, ni bibliothèques : lier un sort coûte des **Couronnes**, prises dans l'inventaire principal du joueur (comme les boutiques de la cité), selon le **rang du sort**.

| Rang du sort | Prix | Repère dans l'économie actuelle |
|---|---|---|
| 0 et 1 | 80 | une baguette novice coûte 70 chez le mage de la cité |
| 2 | 200 | la moitié d'une baguette d'école (420) |
| 3 | 500 | un peu moins qu'un bâton d'école (650) |
| 4 | 1 200 | entre un bâton de cristal (1 500) et une banque régionale niveau 2 (1 000) |

Au-delà du rang 4, on paie le dernier prix. Le facteur est d'environ ×2,5 par rang : plus le sort est puissant, plus il coûte. Un bâton d'école rempli (un sort de rang 2, 3 et 4) revient à 1 900 couronnes, environ trois fois le bâton : les sorts sont le vrai investissement du mage, l'arme n'est que le support.

- Réglage : `spellBindingCosts = "80,200,500,1200"` dans la section `[rpg]` de la config serveur (`serverconfig/interregne-server.toml` du monde), synchronisée vers le client. Une liste illisible (vide, mot, prix négatif) retombe sur ces valeurs, pour qu'une faute de frappe ne rende jamais la liaison gratuite.
- **Délier** reste gratuit et ne rembourse rien. Relier coûte de nouveau.
- **Parchemins** : il n'y en a plus dans le jeu (décision de Duncan, 2026-12-11). L'emplacement « parchemin » de la table est fermé : `mixin/spellengine/SpellBindingSansParcheminMixin` remplace, à la construction du menu, le 2e emplacement par un emplacement qui n'accepte rien et n'est ni dessiné ni cliquable. Il reste dans le menu pour que les numéros d'emplacements ne bougent pas entre le client et le serveur.
- **Créatif** : rien n'est payé (Spell Engine tient déjà toutes les exigences pour remplies en créatif).

**Code.**

- `rpg/liaison/CoutLiaison` : prix par rang, lus dans la config (logique pure, testée en JUnit).
- `mixin/spellengine/SpellBindingOffersMixin` (fin de `SpellBinding.offersFor`) : livre vanilla → aucune offre (plus de création de livres, quelle que soit la config de Spell Engine) ; pour tout autre objet, chaque offre passe à 0 niveau, 0 exigence de niveau, 0 lapis, alimentée sans bibliothèque.
- `mixin/spellengine/SpellBindingClickMixin` (début de `clickMenuButton`) appelle `LiaisonServeur.avantClic` : si Spell Engine va réellement lier (état `APPLICABLE`), on compare au prix l'or porté et la Banque impériale, frais compris (`CitePurse`). Pas assez → refus et message « Il te manque X Couronnes » dans la barre d'action. Sinon, la décision est mémorisée par joueur : menu, sort, prix, et une copie du parchemin s'il y en a un (garde restée de la version avec parchemins : l'emplacement est fermé).
- `LiaisonServeur` écoute `SpellBindingEvents.SPELL_BOUND` (après une liaison réussie) et débite le prix mémorisé, par `CitePayment`, la même règle que le contrôle. Si le paiement échoue quand même : le sort est délié, le parchemin rendu, et c'est journalisé. La décision est oubliée après usage, à la fermeture du menu et à la déconnexion.

## Pas de sort porté (Curios)

Dans le jeu de base, Spell Engine ajoute aux sorts de l'arme en main ceux de **tout objet porté en Curios** : un parchemin ou un livre posé dans l'emplacement « livre de sorts » donnait donc son sort gratuitement, sans table ni Couronnes, pour n'importe quelle classe. Cette voie est fermée pour tous, mages compris : un sort se lie à une arme, à la table, contre des Couronnes. Le parchemin reste un objet de butin à lier.

- `mixin/spellengine/CuriosSortsPortesMixin` (fin de `CuriosCompat.getEquippedStacks`, la source « curios » de Spell Engine) retire de la liste les parchemins et les livres de sorts (`rpg/liaison/SortsPortes`).
- Un parchemin ou un livre pris en créatif peut encore se poser dans l'emplacement Curios, mais il n'y donne rien. Les bijoux et reliques (anneaux, colliers, `spell_trinket`) gardent leurs sorts.

## Livres et parchemins hors gameplay

- **Création à la table** : coupée par `SpellBindingOffersMixin` (voir ci-dessus).
- **Butin** : modificateur global de butin `interregne:sans_livres_de_sort` (`rpg/liaison/SansLivresDeSort`, JSON dans `data/interregne/loot_modifiers/` et `data/neoforge/loot_modifiers/global_loot_modifiers.json`). Il retire tout `spell_engine:spell_book` et tout `spell_engine:spell_scroll` de n'importe quel butin. Les parchemins arrivent dans les coffres par l'injection de butin de RPG Series ; aucun butin du pack ne donne de livre aujourd'hui (garde contre un mod ou une config ajoutés plus tard). Il est enregistré même sans Spell Engine (comparaison par identifiant).
- **Recettes** : aucune n'en produit ; un GameTest le vérifie.
- **Créatif** : livres et parchemins restent dans l'onglet de Spell Engine (le créatif n'est pas du butin).

## Écran de la table

Adaptation fidèle de l'écran d'origine de Spell Engine (retours de visite de Duncan, 2026-12-12 et 2026-12-15 : même disposition, même matière de pierre, peu de texte). La table garde son bloc, son menu serveur et son protocole ; seul l'écran change (`client/rpg/liaison/TableLiaisonScreen`), et il dessine la texture même de Spell Engine (`spell_engine:textures/gui/spell_binding.png`).

- **Ouverture** : `TableLiaisonClient` écoute `ScreenEvent.Opening` et remplace le `SpellBindingScreen` de Spell Engine par le nôtre, sur le même menu. Réenregistrer l'écran du type de menu est interdit par le vanilla (doublon). Comme l'écran d'origine, il envoie à l'ouverture le bouton 14999, qui dit au serveur si le joueur est en créatif. Un clic envoie le même numéro de bouton que l'écran d'origine ; le serveur contrôle la bourse et débite (voir « Prix »).
- **Cadre** : celui de l'original, 176 × 184 (bandeau du titre au-dessus), centré. À gauche : de quoi payer, or porté et Banque impériale ensemble (pièce + montant, en milliers « 500 k » quand le chiffre ne tient pas ; le montant exact au survol), l'emplacement de l'arme (une baguette estompée tant qu'il est vide). Le carré de l'ancien emplacement de parchemin (fermé) montre les **emplacements de l'arme** : jusqu'à 4 pastilles, dorées si prises (infobulle « Emplacements : 1/2 »).
- **Rangées** : les trois rangées sombres de l'original, une par rang de sort, vides tant qu'aucune arme n'est posée (le cadre se remplit quand on la pose). Comme dans l'original, les **icônes sont les boutons** ; aucun nom de sort à l'écran. Au bout droit de chaque rangée, le **prix du rang** (pièce + chiffre) : vert si l'or porté et la Banque impériale suffisent (la part prise à la banque et ses frais s'écrivent alors dessous, avec l'icône de la banque), « possédé/coût » en rouge sinon (le coût seul si la place manque), gris si rien n'est à lier dans la rangée. Une icône qu'on ne peut pas lier est estompée ; un sort lié est encadré d'or (le cadre de l'original).
- **Clic** : sur une icône liable et payable, lie le sort ; sur un sort lié (si la config de Spell Engine permet de délier), une confirmation « Délier … ? » rappelle que relier coûtera de nouveau le prix.
- **Infobulle d'une icône** : l'état (« Cliquer pour lier : 200 couronnes », « Il manque 150 couronnes », « Lié : cliquer pour délier », « Plus d'emplacement libre », « Rang II déjà pris »), puis la fiche de Spell Engine (`SpellTooltip.spellEntry`).
- **Plus de trois rangées** : un rang de plus de 3 sorts (bâtons à plusieurs écoles) prend deux rangées ; au-delà de trois rangées, on pagine à la molette ou par les petites flèches de l'original.
- **Arme à choix** (composant `SPELL_CHOICE` non vide, ex. `wizards:staff_wizard`) : une ligne dans la première rangée, « Clic droit en main : choisir son sort. »
- **Créatif** : rien n'est payé, les prix sont verts.
- **Responsive** : le cadre fait 176 × 184 unités GUI, il tient tel quel dans la plus petite fenêtre que donne l'échelle automatique (320 × 240).
- **Prix affichés** : `CoutLiaison.prix(rang)`, lu dans la config serveur synchronisée : le serveur et l'écran ont le même chiffre.

**Barre de sorts en jeu** (Duncan, 2026-12-31 : toujours visible arme en main, même vide, pour donner envie de la remplir). C'est la nôtre, `client/rpg/barre/BarreSorts` : celle de Spell Engine ne montrait que les sorts déjà là. Toute arme en main affiche ses quatre places **A E R F**, avec la vraie touche du joueur, plus la case du sort propre à gauche si l'arme en a un. Trois états : le sort lié ; un cadre doré vide (place libre) ; un cadenas dans une case sombre (l'arme n'a pas la place). Aucun texte.

- **Ce qui compte comme arme** (`rpg/liaison/PlacesArme`) : baguettes, bâtons, mêlée de classe, épées, lances, masse, trident, arcs et arbalètes. Pas les outils ni les blocs ; une hache ordinaire reste un outil et ne montre que sa compétence, au clic droit.
- **Le nombre de places est lu sur l'arme** (`max_spell_count` moins ses sorts propres), jamais recopié. Un sort choisi en main (bâton de sorcier, armes uniques « sw ») est un sort propre.
- **Place fixe** : les quatre cases ne bougent pas quand on lie un sort ou change d'arme. Les sorts venus d'ailleurs (plastron des kits d'arène, relique) prennent les places que l'arme laisse libres, puis s'ajoutent à droite.
- Réglage de place : `hotbar` à `x 0, y -84` dans `config/spell_engine/hud_config.json` (copie dans `mod/env/config/` et `launcher/pack/config/`), au-dessus des cœurs, de l'armure, du nom de l'objet et hors de la colonne du chat ; le message d'erreur de Spell Engine est à `y -114`. `BoiteSorts.lire()` donne le rectangle occupé à `ZonesReservees`, `GesteHud`, au HUD d'arène et au rappel de l'arbre. Quand les rangées de cœurs font monter la barre d'action ou le nom de l'objet jusqu'à elle, ils passent au-dessus (`BarreSorts.LignesDuJeu`).
- Dans une arène, la barre descend d'environ 20 pixels d'interface : 4 au-dessus de la rangée la plus haute (cœurs, armure, air), jamais sur l'icône du sort en incantation (`BoiteSorts.basArene`). À -84 elle couvrait le combat aux échelles 3 et 4. Le nom de l'objet et la barre d'action s'écrivent alors au-dessus d'elle. Une place choisie par le joueur est gardée.
- Pas de barre au stand de tir de la cité : l'arc y est prêté, et le score s'écrit à cet endroit.

**Touches de la barre de sorts** (Duncan, 2026-12-31 ; avant : 1 à 4). Une touche suit le **rôle** du sort, jamais son rang dans la liste (`BarreSorts.ranger`, à la place de `SpellHotbar.update` par `BarreSortsTouchesMixin`) :

| Sort | Touche |
|---|---|
| les quatre sorts liés | **A, E, R, F** en AZERTY (`spell_hotbar_1` à `_4`), quoi qu'on tienne dans l'autre main |
| le sort propre de l'arme | **clic droit** ; **clic molette** (`spell_hotbar_6`) quand un objet en main se sert du clic droit : bouclier, nourriture, arc |
| les sorts d'objets portés ou d'un grimoire en main gauche | les touches A E R F restées libres, puis « < » (`spell_hotbar_5`) et N (`_7`) : les six sorts d'un kit d'arène ont chacun la leur ; `_8` et `_9` sans touche par défaut |

**1 à 9 choisissent toujours l'objet**, même arme en main (`spell_hotbar_N_defer` est ignoré). Appuyer sur une case vide ou verrouillée ne fait rien. Le clic droit appartient toujours au bouclier : l'icône du sort propre reste à sa place, seule sa touche change, et le bouclier se voit dans sa case habituelle à côté de la barre d'action. Clic molette et choix de bloc : en survie, le sort passe et l'épée reste en main ; en créatif, viser un bloc le choisit toujours. À cheval ou en navire, R ouvre le menu du cheval ou les voiles : le 3e sort attend qu'on descende. Touches posées par `client/touches/ReglesTouches`, étiquettes par `BarreSortsNomsMixin`.

**Roulade** (Combat Roll, 2026-12-31) : **Alt gauche**, **dès l'appui** (Alt+Tab fait donc rouler aussi : voulu par Duncan, comme dans beaucoup de jeux), réglages d'origine du mod (recharge 4 s, 3 blocs environ, 0,1 de faim, refusée à 3 cuisses ou moins, en l'air, en selle, en navire, écran ouvert, et donc en mode construction). Les bonus de roulade de l'arbre l'écoutent. Son icône est à droite, au-dessus de la barre d'action et du badge de niveau (`config/combat_roll/hud_config.json`, dans `mod/env/config/` et `launcher/pack/config/`) ; `mixin/combatroll/RouladeToucheMixin` y écrit la vraie touche, `RouladeIconeMixin` la cache en selle, en navire ou assis. **F au canon posé au sol** : assis dessus, F charge le joueur dans le canon, et le 4e sort attend qu'il en descende.

**UiShot** (`client/rpg/liaison/LiaisonUiShots`, menu construit côté client avec des offres factices, rien n'est envoyé au serveur) :

```properties
screen=liaison,liaison-riche,liaison-pleine,liaison-conflit,liaison-choix,liaison-melee,liaison-vide,liaison-livre,liaison-hotbar,liaison-hotbar-lance,liaison-hotbar-moitie,liaison-hotbar-epee,liaison-hotbar-bouclier,liaison-hotbar-arc,liaison-hotbar-hache,liaison-origine,liaison-origine-vide
sizes=1553x1011@4,1553x1011@3,1553x1011@2,854x480@1,1280x960@4
```

`1280x960@4` (320×240 en unités GUI) est la plus petite fenêtre.

| Cible | Ce qu'elle montre |
|---|---|
| `liaison-banque` | 60 Couronnes portées et 1 000 en banque : rangées complétées par la banque, rangées trop chères |
| `liaison` | baguette arcanique, bourse vide : prix rouges « 0/200 », icônes estompées |
| `liaison-riche` | la même avec 500 000 couronnes : prix verts |
| `liaison-pleine` | ses deux emplacements pris : sorts liés encadrés d'or, les autres estompés |
| `liaison-conflit` | bâton arcanique avec un sort de rang II, 600 couronnes : rang II pris, rang III payable, rang IV en rouge (« 1 200 » : « 600/1 200 » ne tient pas) |
| `liaison-choix` | `wizards:staff_wizard` dont le sort n'est pas encore choisi |
| `liaison-melee` | `rogues:iron_dagger` (vivier voleur), un sort de rang 2 déjà lié, 500 couronnes : rang 3 payable, rang 4 gris |
| `liaison-vide`, `liaison-livre` | sans arme ; livre vanilla |
| `liaison-hotbar` | pas d'écran : le HUD avec une baguette arcanique en netherite à 5 sorts en main (clic droit, A, E, R, F) |
| `liaison-hotbar-lance`, `-moitie`, `-epee` | aucune place ; bâton à 2 sorts sur 3 ; épée de fer sans sort |
| `liaison-hotbar-bouclier`, `-arc`, `-hache` | épée en netherite pleine et bouclier ; arc ; hache ordinaire (sa seule compétence) |
| `liaison-origine`, `liaison-origine-vide` | l'écran d'origine de Spell Engine, avec et sans arme : le modèle à suivre |

`liaison:all` les prend toutes. Le survol, les clics, la pagination et la confirmation de « Délier » se testent à la main.

## Tests

- JUnit `ArmesLieesTest` : règle par qualité, `natifs(0, true) = 1`, `extra_tier_binding`, chaque ligne de la table conforme à sa qualité, armes de mêlée rangées dans leur classe avec 1/2/3/4 emplacements par matériau (épées comprises, au paladin ; lances, haches, arcs et boucliers absents), chaque vivier présent en JSON avec ses écoles et sans `required: true`.
- JUnit `CoutLiaisonTest` : prix des rangs 0 à 5 (et rang négatif), liste courte ou avec espaces, config illisible → valeurs par défaut.
- GameTests `LiaisonTests` (`./gradlew runGameTestServer`, avec Spell Engine et Wizards dans `run/gametest/mods`) :
  - `offres_baguette` : `wizards:wand_arcane` reçoit des offres du vivier arcane, toutes sans niveau, lapis ni bibliothèque ; une hache n'en reçoit aucune ; un livre vanilla non plus ;
  - `emplacements` : baguette novice 1, baguette d'école 2, bâton 3, netherite et cristal 4 ; `staff_wizard` a `max_spell_count` 4, aucune offre avant le choix, puis encore 3 places après le choix simulé ;
  - `paiement_survie` : joueur en **survie** (les joueurs fictifs de GameTest sont en créatif, on ne retire jamais l'exemption créative) avec 1 000 couronnes → sort lié, prix exact débité, niveaux d'XP intacts ;
  - `refus_dix_couronnes` : rien de lié, rien de pris ;
  - `emplacements_pleins` : baguette novice pleine → seconde liaison refusée, rien de débité ;
  - `creatif_sans_debit` : la même liaison en créatif ne prend rien ;
  - `parchemins` : comme `livres` pour `spell_engine:spell_scroll` (coffres vanilla où RPG Series injecte des parchemins compris : désert, cité antique) ;
  - `livres` : le modificateur global retire le livre, 200 tirages de `wizards:chests/village_wizard` et de deux coffres vanilla sans livre, aucune recette n'en produit, un onglet créatif en propose.
- GameTests `LiaisonMeleeTests` (avec Rogues & Warriors, Paladins et Curios dans `run/gametest/mods`) :
  - `melee_voleur`, `melee_guerrier`, `melee_paladin` : dague de fer, double hache de fer, claymore de fer → offres du seul vivier de la classe ; l'emplacement parchemin refuse un parchemin ; un sort du vivier se lie sans parchemin, le prix est débité, la compétence fixe reste, et le sort figure parmi les sorts lançables de Spell Engine avec l'arme en main ;
  - `melee_epee` : épée de fer et épée longue (son sort propre choisi avant), comme les trois précédents ;
  - `places_de_la_barre` : aucune épée du pack sans classe (lances exceptées), places lues par la barre, outils et blocs exclus, tout sort de vivier lançable ;
  - `places_sort_choisi` : quel que soit le sort choisi en main et le sort lié ensuite, la barre ne les confond pas ;
  - `melee_emplacements` : silex 1, fer 2, diamant 3, netherite 4, compétence fixe en plus ;
  - `melee_limite` : dague de silex pleine → seconde liaison refusée, seule la première est payée ;
  - `curios_sans_sort_gratuit` : un parchemin de voleur puis un parchemin de mage posés pour de vrai dans l'emplacement Curios « livre de sorts » ne donnent aucun sort lançable, dague ou baguette en main.
