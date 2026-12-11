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

## Tests

- JUnit `ArmesLieesTest` : règle par qualité, `natifs(0, true) = 1`, `extra_tier_binding`, chaque ligne de la table conforme à sa qualité, armes de mêlée absentes, chaque vivier présent en JSON avec ses écoles et sans `required: true`.
