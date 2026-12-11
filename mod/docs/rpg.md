# RPG : sorts sur les armes, XP de colonie, écran de montée de niveau

Chantier `rpg-sorts-xp-1` (branche `feature/rpg-sorts-xp`). Trois lots, un document chacun :

| Lot | Ce qu'il fait | Document | Mod requis |
|---|---|---|---|
| 1. Sorts sur les armes | baguettes et bâtons liés à la Table de Liaison, payés en Couronnes, sans livre | [rpg-liaison.md](rpg-liaison.md) | Spell Engine |
| 2. XP de colonie | l'arbre de compétences (touche K) gagne de l'XP par l'hôtel de ville, les bâtiments, les routes, le relais et les sièges | [rpg-xp.md](rpg-xp.md) | Pufferfish's Skills |
| 3. Montée de niveau | annonce façon MMORPG quand un arbre monte de niveau (barre, impact doré, bannière, badge, son) | [rpg-niveau.md](rpg-niveau.md) | Pufferfish's Skills |

Les tests (GameTests, cibles UiShot `liaison*` et `niveau*`) : `outils-de-test.md`, section « RPG ».

## Socle commun

- **Mods facultatifs.** Spell Engine et Pufferfish's Skills sont dans le pack, mais le JUnit et le dossier GameTest de base chargent le mod sans eux. Ils sont donc déclarés `optional` dans `neoforge.mods.toml` et compilés en `compileOnly` (maven Modrinth, mêmes versions que le pack : Spell Engine 1.10.9, Puffish Skills 0.19.2).
- **Point d'entrée unique : `rpg/RpgCompat`.** Appelé par `InterregneMod`, il branche chaque lot seulement si son mod est chargé (`ModList`), et `client/rpg/RpgClientCompat` côté client. Chaque lot remplit ses propres méthodes `register` : `ArmesLiees`, `LiaisonServeur`, `SansLivresDeSort` (lot 1), `XpColonieEvents` (lot 2), `MonteeNiveauServeur`, `RpgSons` (lot 3) ; côté client `TableLiaisonClient` et `MonteeNiveauClient`.
- **Règle d'or.** Une classe qui nomme un type de Spell Engine ou de Puffish n'est jamais chargée sans le mod : pas de `@EventBusSubscriber` statique, enregistrement depuis `RpgCompat` seulement. La logique pure (prix, emplacements, montants, mise en page) vit dans des classes sans aucun de ces types, testées en JUnit.
- **Mixins Spell Engine** : config à part `interregne.spellengine.mixins.json`, facultative (`required: false`), avec le plugin `mixin/spellengine/SpellEngineMixinPlugin` qui ne les applique que si `spell_engine` est chargé. La config principale `interregne.mixins.json` ne cible jamais Spell Engine.
- **Réglages** (config serveur, synchronisée au client) :
  - `[rpg] spellBindingCosts = "80,200,500,1200"` : prix de liaison en Couronnes par rang de sort (rangs 0-1, 2, 3, 4) ;
  - `[rpg.xpColonie]` : `hotelDeVilleParNiveau = 250`, `batimentParNiveau = 30`, `route = 200`, `relais = 200`, `siege = 400`.
- **GameTests** : les mods RPG et leurs dépendances sont posés dans `run/gametest/mods` par `syncEnv` (lignes `gametest` de `env/mods.txt`).

## Livré

À compléter par chaque lot une fois prouvé : ce qui marche, montants retenus, ce que Duncan doit tester en jeu.
