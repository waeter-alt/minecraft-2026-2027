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

Le rang est celui des tags `rpg_series:loot_tier/tier_N_weapons` des mods d'armes. Les armes de mêlée ne sont pas concernées.

**Code : `rpg/liaison/ArmesLiees`.**

- Une **table statique** liste chaque arme (identifiant, vivier, baguette ou bâton, rang, qualité, sort natif). Elle est statique parce que les tags d'objets ne sont pas encore chargés quand on modifie les composants par défaut. Une arme absente du jeu (mod non installé, armes « aether » sans le mod Aether) est simplement ignorée.
- `emplacements(baton, rang)` donne la règle ci-dessus ; un test vérifie que chaque ligne de la table la respecte.
- `natifs(nbSorts, choix)` compte les sorts qui occupent déjà une place : ceux du conteneur, plus 1 si l'arme porte un **choix de sort** (`SPELL_CHOICE`) pas encore fait. Le sort choisi en main entre plus tard dans le conteneur et prend une place.
- Abonnement à `ModifyDefaultComponentsEvent` en priorité `LOWEST` (après les patches de `rpg_series` et de Spell Engine). Pour chaque arme, le conteneur de sorts par défaut est gardé (accès MAGIC, sort natif) et reçoit :
  - le vivier `interregne:liaison/<vivier>` ;
  - `max_spell_count` = natifs + emplacements ;
  - `extra_tier_binding` = 1 pour les armes à 4 emplacements : les viviers n'ont que trois rangs de sorts (2, 3 et 4), il faut donc pouvoir lier deux sorts d'un même rang pour remplir la quatrième place.
- Repli : si une arme n'a pas de conteneur, il est reconstruit depuis `SpellContainers.forMagicWeapon()` et le sort natif noté dans la table (compté dans le log `armes liables (… conteneurs reconstruits)`).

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
- **Parchemin de sort** : la liaison par parchemin consomme le parchemin **et** coûte le même prix. Aucune liaison n'est gratuite.
- **Créatif** : rien n'est payé (Spell Engine tient déjà toutes les exigences pour remplies en créatif).

**Code.**

- `rpg/liaison/CoutLiaison` : prix par rang, lus dans la config (logique pure, testée en JUnit).
- `mixin/spellengine/SpellBindingOffersMixin` (fin de `SpellBinding.offersFor`) : livre vanilla → aucune offre (plus de création de livres, quelle que soit la config de Spell Engine) ; pour tout autre objet, chaque offre passe à 0 niveau, 0 exigence de niveau, 0 lapis, alimentée sans bibliothèque.
- `mixin/spellengine/SpellBindingClickMixin` (début de `clickMenuButton`) appelle `LiaisonServeur.avantClic` : si Spell Engine va réellement lier (état `APPLICABLE`), on compare la bourse au prix. Bourse trop courte → refus et message « Il manque X couronnes » dans la barre d'action. Sinon, la décision est mémorisée par joueur : menu, sort, prix, et une copie du parchemin s'il y en a un. Elle est prise ici parce que Spell Engine consomme le parchemin pendant la liaison, et que son événement ne dit pas si un parchemin a servi.
- `LiaisonServeur` écoute `SpellBindingEvents.SPELL_BOUND` (après une liaison réussie) et débite le prix mémorisé, sur la même bourse que le contrôle. Si le paiement échoue quand même : le sort est délié, le parchemin rendu, et c'est journalisé. La décision est oubliée après usage, à la fermeture du menu et à la déconnexion.

## Livres hors gameplay

- **Création à la table** : coupée par `SpellBindingOffersMixin` (voir ci-dessus).
- **Butin** : modificateur global de butin `interregne:sans_livres_de_sort` (`rpg/liaison/SansLivresDeSort`, JSON dans `data/interregne/loot_modifiers/` et `data/neoforge/loot_modifiers/global_loot_modifiers.json`). Il retire tout `spell_engine:spell_book` de n'importe quel butin. Aucun butin du pack n'en donne aujourd'hui : c'est une garde contre un mod ou une config ajoutés plus tard. Il est enregistré même sans Spell Engine (comparaison par identifiant).
- **Recettes** : aucune n'en produit ; un GameTest le vérifie.
- **Créatif** : les livres restent dans l'onglet de Spell Engine (le créatif n'est pas du butin).

## Tests

- JUnit `ArmesLieesTest` : règle par qualité, `natifs(0, true) = 1`, `extra_tier_binding`, chaque ligne de la table conforme à sa qualité, armes de mêlée absentes, chaque vivier présent en JSON avec ses écoles et sans `required: true`.
- JUnit `CoutLiaisonTest` : prix des rangs 0 à 5 (et rang négatif), liste courte ou avec espaces, config illisible → valeurs par défaut.
- GameTests `LiaisonTests` (`./gradlew runGameTestServer`, avec Spell Engine et Wizards dans `run/gametest/mods`) :
  - `offres_baguette` : `wizards:wand_arcane` reçoit des offres du vivier arcane, toutes sans niveau, lapis ni bibliothèque ; une épée n'en reçoit aucune ; un livre vanilla non plus ;
  - `emplacements` : baguette novice 1, baguette d'école 2, bâton 3, netherite et cristal 4 ; `staff_wizard` a `max_spell_count` 4, aucune offre avant le choix, puis encore 3 places après le choix simulé ;
  - `paiement_survie` : joueur en **survie** (les joueurs fictifs de GameTest sont en créatif, on ne retire jamais l'exemption créative) avec 1 000 couronnes → sort lié, prix exact débité, niveaux d'XP intacts ;
  - `refus_dix_couronnes` : rien de lié, rien de pris ;
  - `emplacements_pleins` : baguette novice pleine → seconde liaison refusée, rien de débité ;
  - `liaison_par_parchemin` : parchemin consommé, prix débité une seule fois ;
  - `creatif_sans_debit` : la même liaison en créatif ne prend rien ;
  - `livres` : le modificateur global retire le livre, 200 tirages de `wizards:chests/village_wizard` et de deux coffres vanilla sans livre, aucune recette n'en produit, un onglet créatif en propose.
