# Chantier rpg-sorts-xp-1 : conception

Fiche de référence : `.claude/oneshot/rpg-sorts-xp-1/fiche.md` (validée le 2026-12-11).
Branche `feature/rpg-sorts-xp`, worktree `.claude/worktrees/rpg-sorts-xp`, NeoForge 21.1.216 figé.
Exploration faite en lecture seule le 2026-12-11. Les jars des mods ont été décompilés (Vineflower, dans le scratchpad, rien dans le dépôt) : Spell Engine 1.10.9, Wizards 3.1.3, Puffish Skills 0.19.2, Skill Tree 1.6.1.

**Révision du 2026-12-11** après relecture critique : 22 critiques, toutes vérifiées sur le code (aucune écartée comme fausse ; deux doublons fusionnés). Le détail est au §10. Les sections touchées portent la mention « (révisé) ».

## 0. Points à trancher ou à signaler avant tout

Aucun critère de « fini » n'est impossible. Cinq points s'écartent de la lecture littérale de la fiche ou des consignes. Ils sont repris dans les questions du rapport.

1. **Publication du monde de test (`publishSave`).** La fiche demande un monde « publié via `publishSave` ». Or `publishSave` envoie une archive dans la release GitHub `env-saves`, et les consignes du chantier interdisent tout push et toute publication.
   - Par défaut, le chantier fabrique le monde, le vérifie et le laisse dans `mod/run/client/saves/RPG_sorts_xp`, avec son script de génération.
   - `publishSave` et le commit de `env/saves.json` ne se font que si le manager ou Duncan le confirment. Sinon, Duncan lance la commande lui-même.
2. **Prix dans le bouton contre écran d'origine.** L'écran de la Table de Liaison de Spell Engine est une grille d'icônes de 16 px, de trois rangées sur 108 px de large. Il n'a pas de bouton où mettre un prix.
   - Je propose **notre propre écran pour le même menu**. Le bloc, son menu serveur et son protocole restent ceux de Spell Engine.
   - Ce n'est pas « retirer ou remplacer la Table de Liaison » (décision réservée) : la table reste le bloc de Spell Engine, seul l'habillage client change. La question est tout de même posée par prudence.
   - Repli si Duncan refuse : un mixin dans l'écran d'origine, qui ajoute sous la grille un bouton « Lier » portant le prix du sort survolé.
3. **Livres déjà absents du butin et des recettes.** Dans le pack actuel, aucune table de butin, aucune recette, aucun échange de villageois et aucune config `rpg_series` ne donne de `spell_engine:spell_book`. Seule la table en crée.
   - Le lot 1 coupe la création à la table.
   - Il ajoute une garde (un modificateur global de butin qui retire tout livre de sort) pour qu'un mod ou une config ajoutés plus tard ne les réintroduisent pas.
   - Les tests prouvent l'absence.
4. **Ce que veut dire « emplacement ».** Chaque baguette ou bâton a déjà un sort natif, fixe : Brûlure pour la baguette novice, Trait arcanique pour la baguette arcanique, etc.
   - Je lis « baguette novice 1 » comme **1 sort lié en plus du sort natif**. Sinon la baguette novice ne pourrait rien lier.
   - Concrètement, `max_spell_count` vaut le nombre de sorts natifs plus le nombre d'emplacements.
5. **Parchemins de sort (`spell_engine:spell_scroll`).** Ils sont dans le butin (`config/rpg_series/loot_scrolls_v2.json`) et servent eux aussi à lier un sort à la table (mode « parchemin »). La fiche n'en parle pas.
   - Par défaut, on les garde. Une liaison par parchemin coûte le parchemin et le même prix en Couronnes, sans niveaux, donc aucune liaison n'est gratuite.
   - À confirmer par Duncan.

## 1. Vue d'ensemble

Trois lots indépendants côté code, livrés dans l'ordre de la fiche, chacun avec ses tests :

| Lot | Paquet Java (nouveau) | Dépend de |
|---|---|---|
| 1. Sorts sur les armes | `fr.kodistan.interregne.rpg.liaison` (+ `client.rpg.liaison`, mixins `mixin.spellengine`) | Spell Engine (API + mixins) |
| 2. XP de colonie | `fr.kodistan.interregne.rpg.xp` | Puffish Skills (API publique), MineColonies (bus d'événements) |
| 3. Montée de niveau | `fr.kodistan.interregne.rpg.niveau` (serveur) + `client.rpg.niveau` (HUD) | Puffish Skills (`Events.NewPoint`) |

### 1.1 Règle transversale : mods RPG facultatifs au chargement

Spell Engine et Puffish Skills sont dans le pack (`both` dans `env/mods.txt`), mais ils ne sont pas chargés partout.

- **JUnit** (`unitTest` de ModDevGradle) charge le jeu avec les seules dépendances du classpath (MineColonies…), donc sans Spell Engine ni Puffish.
- **GameTests** : `run/gametest/mods` ne contient aujourd'hui que Kirri's Casino.

Il ne faut donc jamais faire planter le mod quand ils manquent.

- **Dépendances de compilation** : `compileOnly` depuis le maven Modrinth, comme Shoulder Surfing dans `build.gradle`.
  - `maven.modrinth:spell-engine:<id de version 1.10.9+1.21.1 neoforge>`, `maven.modrinth:puffish-skills:<id 0.19.2 neoforge>`.
  - Ce sont **les mêmes versions** que le pack, donc la règle de version n'est pas touchée.
  - Si l'id Modrinth est introuvable, repli : `compileOnly files(...)` vers un jar versionné dans `mod/libs/`, comme MineColonies. On ne pointe jamais vers `run/`.
- **`neoforge.mods.toml`** : dépendances `spell_engine` et `puffish_skills` en `type="optional"`, `ordering="AFTER"`, `side="BOTH"`. Même schéma que `create` et `skill_tree_rpgs`.
- **Code qui touche leurs classes** : isolé dans des classes « compat », branchées depuis `InterregneMod` seulement si `ModList.get().isLoaded("spell_engine")` (ou `"puffish_skills"`). Une classe d'abonnement qui contient un type Spell Engine dans une signature ne doit jamais être chargée sans le mod, donc **pas de `@EventBusSubscriber` statique** sur ces classes : enregistrement manuel.
- **Mixins Spell Engine** : config à part `interregne.spellengine.mixins.json`.
  - `"required": false`, plus un `IMixinConfigPlugin` dont `shouldApplyMixin` répond `LoadingModList.get().getModFileById("spell_engine") != null`.
  - Déclarée dans `neoforge.mods.toml` (`[[mixins]]`).
  - La config principale `interregne.mixins.json` est en `required: true` : on n'y met rien qui cible Spell Engine.
- **Logique pure** (tables de prix, emplacements, montants d'XP, regroupement des niveaux, mise en page) : classes sans aucun type Spell Engine ou Puffish, testées en JUnit.

### 1.2 Environnement de GameTest

Ajouter dans `mod/env/mods.txt` des lignes `gametest` (même mécanisme que `gametest kirris-casino`, déjà documenté dans `outils-de-test.md`) pour :

- `spell-engine`, `spell-power`, `cloth-config`, `playeranimator` (dépendances obligatoires de Spell Engine, lues dans son `neoforge.mods.toml`) ;
- `wizards`, `armor-model-api`, `runes`, `structure-pool-api` (dépendances de Wizards), pour avoir de vraies baguettes ;
- `puffish-skills`, `skill-tree`.

`./gradlew syncEnv` les pose dans `run/gametest/mods`. L'implémenteur vérifie au premier `runGameTestServer` que rien ne manque (log `Missing or unsupported mandatory dependencies`) et complète la liste. On ajoute aussi `paladins` ou `elemental-wizards-rpg` seulement si un test en a besoin, ce qui n'est pas prévu.

Risque : des GameTests existants changent de comportement avec ces mods chargés. On les surveille au premier passage complet, voir §6.

## 2. Lot 1 : l'arme porte ses sorts

### 2.1 Ce que fait Spell Engine aujourd'hui (lu dans le code décompilé)

- **`SpellBinding.offersFor(level, creative, mainStack, consumableStack, libraryPower)`** :
  - avec un livre vanilla dans l'emplacement principal : mode `BOOK`, une offre par tag `spell_book/*` si `spell_book_creation_enabled` ;
  - sinon : mode `SPELL`. Si l'objet a un `SPELL_CHOICE` non vide (sort à choisir, ex. `wizards:staff_wizard`), aucune offre. Sinon, offres = sorts du tag `container.pool()`, avec `spell.learn != null && tier > 0`.
  - Coût de chaque offre : niveaux (`tier × level_cost_per_tier`, multiplicateurs de la config serveur), lapis (`cost × spell_binding_lapis_cost_multiplier`), exigence de niveau, et `isPowered` selon les bibliothèques.
- **`SpellBindingScreenHandler`** (menu, 2 emplacements) :
  - emplacement 0 : `Items.BOOK` ou `SpellContainerHelper.hasBindableContainer`, c'est-à-dire un `pool` non vide ;
  - emplacement 1 : lapis ou parchemin `SPELL_BOOK_MERGEABLE`.
  - Les offres sont synchronisées par `DataSlot` : tableaux `spellId`, `spellLevelCost`, `spellLapisCost`… de 32 cases.
  - `clickMenuButton(player, i)` :
    - vérifie `SpellBinding.State.of(...)` : `APPLICABLE` / `ALREADY_APPLIED` / `NO_MORE_SLOT` (`max_spell_count`) / `TIER_CONFLICT` (au plus `extra_tier_binding + 1` sorts par rang) ;
    - si le sort est déjà lié et `spell_binding_allow_unbinding`, il le **délie** ;
    - sinon il lie (`SpellContainerHelper.addSpell`), consomme lapis et niveaux, puis publie **`SpellBindingEvents.SPELL_BOUND`** (API publique, avec le joueur, le sort et l'objet).
- **Baguettes et bâtons** (`net.wizards.item.WizardWeapons` et équivalents) : `Weapons.damageWand(...).spellContainer(SpellContainers.forMagicWeapon().withSpellId(<sort natif>))`, posé en **composant par défaut** `SpellDataComponents.SPELL_CONTAINER` de l'objet. `pool` vide, `max_spell_count` 0, donc la table les refuse aujourd'hui.
  - (révisé) `staff_wizard` et `aether_wizard_staff` sont des **armes à choix** : `SpellContainers.forMagicWeapon().withSpellChoices(...)`, **sans** `withSpellId`. Leur conteneur par défaut n'a **aucun** sort natif ; le vivier du choix est dans le composant `SPELL_CHOICE` (`SpellChoice.pool`), pas dans le conteneur. Quand le joueur choisit, `SpellChoiceScreenHandler` fait `SpellContainerHelper.addSpell` (le sort natif entre alors dans `spell_ids`) puis remet `SPELL_CHOICE` à vide. `staff_elemental` est vérifié à l'implémentation : même règle s'il porte un `SPELL_CHOICE`.
- **Viviers de sorts** existants (tags du registre `minecraft:spell`) :

  | Tag | Sorts |
  |---|---|
  | `wizards:spell_book/arcane`, `fire`, `frost` | 6 sorts chacun, rangs 2 à 4, deux par rang |
  | `elemental_wizards_rpg:spell_book/aqua`, `terra`, `wind` | |
  | `paladins:spell_book/priest` | |

  Les sorts natifs (rang 0 ou 1, groupe `*_weapon`) ne sont pas dans ces viviers : ils ne peuvent donc ni être proposés ni être déliés.
- **Config serveur Spell Engine** (`env/config/spell_engine/server.json5`) : `spell_book_creation_enabled: true`, coûts en niveaux et en lapis à 1. Le serveur de prod ne reçoit pas cette config (`launcher/pack/config` n'en a pas). On ne compte donc **pas** sur la config : tout se règle dans le code.

### 2.2 Les armes concernées et leurs emplacements

Source : les tags `rpg_series:weapon_type/{damage,healing}_{wand,staff}` et `rpg_series:loot_tier/*` des jars installés.

| Qualité (fiche) | Règle | Objets | Emplacements |
|---|---|---|---|
| Baguette novice | baguette de rang 0 | `wizards:wand_novice`, `elemental_wizards_rpg:wand_clay`, `wand_feather`, `wand_kelp`, `paladins:acolyte_wand` | 1 |
| Baguette d'école | baguette de rang 1–2 | `wizards:wand_arcane/fire/frost`, `elemental_wizards_rpg:wand_aqua/terra/wind`, `paladins:holy_wand`, `diamond_holy_wand` | 2 |
| Bâton | bâton de rang 1–2 | `wizards:staff_wizard`, `staff_arcane/fire/frost`, `elemental_wizards_rpg:staff_elemental`, `staff_aqua/terra/wind`, `paladins:holy_staff`, `diamond_holy_staff` | 3 |
| Netherite ou Cristal | toute arme de rang ≥ 3 (netherite = 3 ; cristal, rubis, smaragdant, aeternium, aether et uniques Arsenal = 4 ou 5) | `*_netherite_*`, `staff_crystal_*`, `staff_ruby_*`, `staff_smaragdant_frost`, `staff_aeternium_wind`, `*aether*staff`, `arsenal:unique_staff_*` | 4 |

**Vivier de chaque arme.** C'est un tag à nous, `interregne:liaison/<école>`, déclaré en JSON dans `src/main/resources/data/interregne/tags/spell/liaison/`. Il inclut les `spell_book/*` voulus, avec `"required": false` pour qu'un mod absent ne casse rien.

- Les bâtons multi-écoles (`staff_wizard`, `aether_wizard_staff`, `staff_elemental`, uniques Arsenal) reçoivent un tag qui regroupe leurs écoles. Exemple : `liaison/arcane_fire_frost`.
- Les uniques Arsenal à double école utilisent les tags `arsenal:weapon/staff_*` comme indice des écoles.
- Le vivier reste ainsi réglable par datapack.

**Mise en œuvre : `rpg/liaison/ArmesLiees.java`.**

- **Table statique** objet → `(vivier, emplacements)`, une ligne par objet du tableau ci-dessus. Elle est statique parce que les tags d'objets ne sont pas encore chargés au moment où l'on modifie les composants par défaut.
- **Fonction pure** `emplacements(boolean baton, int rang)` : 1 pour une baguette de rang 0, 2 pour une baguette de rang 1–2, 3 pour un bâton de rang ≤ 2, 4 pour un rang ≥ 3. Testée en JUnit. La table s'en sert et un test vérifie que chaque ligne la respecte.
- **Branchement** (révisé) : abonné à `ModifyDefaultComponentsEvent` en **`EventPriority.LOWEST`** (bus du mod, enregistré seulement si Spell Engine est chargé), comme le demande la javadoc NeoForge de `modifyMatching` pour un abonné qui part des composants courants : on voit ainsi les patches de `rpg_series` et de Spell Engine, et aucun patch posé après ne peut écraser notre vivier ni `max_spell_count`. Pour chaque objet de la table qui existe dans `BuiltInRegistries.ITEM`, on lit le `SpellContainer` par défaut (`item.components().get(SPELL_CONTAINER)`), puis on le remplace par :
  - `withBindingPool(interregne:liaison/…)` ;
  - `withMaxSpellCount(natifs + emplacements)`, où **natifs = `spell_ids.size()` + 1 si l'objet porte un `SPELL_CHOICE` non vide** (le sort choisi sera ajouté plus tard au conteneur et prendra une place). Sans ce +1, `staff_wizard` aurait `max = 0 + 3` et il ne resterait que 2 places une fois le choix fait. La fonction pure `natifs(int spellIds, boolean choix)` est testée en JUnit ;
  - `extra_tier_binding = 1` seulement pour les armes à 4 emplacements. Les viviers n'ont que 3 rangs (2, 3, 4), donc avec un sort par rang on ne pourrait remplir que 3 emplacements.
  - Le reste du conteneur est gardé : `access` MAGIC, sort natif.
  - Hypothèse à confirmer à l'implémentation : en NeoForge 21.1, `item.components()` rend bien la carte d'origine pendant l'événement. Repli si ce n'est pas le cas : reconstruire le conteneur depuis `SpellContainers.forMagicWeapon()`, avec le sort natif noté dans la table.
- **Pourquoi les composants par défaut** :
  - toutes les piles (butin, boutique de la cité, créatif) sont liables sans conversion ;
  - client et serveur voient la même chose, puisque notre mod est des deux côtés ;
  - aucun mixin sur `containerFromItemStack`, qui est appelé à chaque lancer de sort.
- **Armes à choix** (`staff_wizard`…) : leur `SPELL_CHOICE` reste intact. Tant que le joueur n'a pas choisi, Spell Engine ne propose rien. Notre écran l'explique : « Choisis d'abord le sort de ce bâton (clic droit en main) ». (révisé) L'écran détecte ce cas en testant le composant **`SPELL_CHOICE` non vide**, pas le vivier du conteneur.

### 2.3 Le coût en Couronnes

**Côté serveur, trois points d'ancrage :**

1. **Mixin `SpellBindingOffersMixin`** sur `SpellBinding.offersFor`, en `@Inject(at = RETURN, cancellable)` (ou `@ModifyReturnValue` de MixinExtras, livré avec NeoForge) :
   - **mode BOOK** : rend la liste vide. Il n'y a plus de création de livres, quelle que soit la config.
   - (révisé) **mode SPELL, pour tout objet** (arme de la table `ArmesLiees`, ou tout autre objet liable, par exemple un livre de sort pris en créatif, avec ou sans parchemin) : chaque `Offer` est réécrite avec `levelCost = 0`, `levelRequirement = 0`, `lapisCost = 0`, `isPowered = true`. Lapis, niveaux et bibliothèques ne comptent plus, pour aucun objet : il n'existe donc plus d'objet « hors table » qui consommerait du lapis. `readyToApply` repose alors sur l'état seul : place libre, pas de conflit de rang.
2. **Mixin `SpellBindingClickMixin`** sur `SpellBindingScreenHandler.clickMenuButton`, en `@Inject(at = HEAD, cancellable)`. On recalcule l'offre `i` comme le fait la méthode : mode, `spellId[i]`, `State.of(...)`.
   - Si l'état est `APPLICABLE`, prix = `CoutLiaison.prix(rang du sort)` ; le mode (parchemin ou non) est lu ici, **avant** que Spell Engine consomme le parchemin.
   - Si le joueur n'est pas en créatif et que `Wallet.value(new PlayerMainInvWrapper(inv)) < prix` : retour `false` et message système court « Il manque X couronnes » (la barre d'action suffit).
   - (révisé) Sinon, la décision est **mémorisée côté serveur** par joueur : `LiaisonServeur.enAttente(uuid) = (containerId, spellId, prix, parParchemin)`. L'écouteur du point 3 ne recalcule rien : les arguments de `SPELL_BOUND` ne disent pas si la liaison s'est faite par parchemin, et le parchemin est déjà consommé à ce moment-là.
   - Le délier reste gratuit et ne rembourse rien (voir §2.6).
3. **Abonnement à `SpellBindingEvents.SPELL_BOUND`** (API publique, appelée après une liaison réussie) :
   - (révisé) si une décision mémorisée correspond (même joueur, même menu, même sort) et que le joueur n'est pas en créatif : `Wallet.pay(new PlayerMainInvWrapper(inv), prix, rendu -> player.drop(rendu, false))`, comme `ShopBehaviour`. **Même source de bourse** (`PlayerMainInvWrapper`) que le contrôle du point 2, ce qui rend l'échec quasi impossible. La décision est effacée après usage, et aussi à la fermeture du menu.
   - Repli si le paiement échoue quand même : on délie le sort (`SpellContainerHelper.removeSpell`), on **rend le parchemin** si la décision mémorisée dit `parParchemin` (rien d'autre n'est consommé, puisque lapis et niveaux sont à 0 pour tout objet), et on journalise.
   - Le contrôle se fait avant (point 2) et le débit après : seule une liaison réellement faite est payée.
   - **Créatif** : rien n'est payé (Spell Engine considère toutes les exigences remplies en créatif). On ne retire jamais cette exemption, ni pour faire passer un test.

**`rpg/liaison/CoutLiaison.java`** (pur, testé en JUnit) : prix par rang, lus dans `Config`.

- Nouvelle section `[rpg]` de la config SERVER, synchronisée vers le client, donc l'écran connaît les prix : `spellBindingCosts = "80,200,500,1200"`.
- Le premier prix vaut pour les rangs 0 et 1, puis vient un prix par rang jusqu'au 4. Au-delà, on garde le dernier prix.

**Montants proposés et leur logique.** Ils sont calés sur `data/interregne/cite_shops/mage.json` et sur les prix existants. L'implémenteur les reprend dans le rapport.

| Rang du sort | Prix | Repère |
|---|---|---|
| 0–1 | 80 | prix d'une baguette novice (70) |
| 2 | 200 | la moitié d'une baguette d'école (420) |
| 3 | 500 | entre bâton d'école (650) et prix d'une route d'alliance ×2,5 |
| 4 | 1200 | entre bâton de cristal (1500) et banque régionale niveau 2 (1000) |

Un bâton d'école rempli (rangs 2 + 3 + 4) coûte 1 900, soit environ 3 fois le bâton : les sorts sont le vrai investissement du mage. Le facteur est d'environ ×2,5 par rang.

### 2.4 L'écran de la Table de Liaison (client)

**`client/rpg/liaison/TableLiaisonScreen extends AbstractContainerScreen<SpellBindingScreenHandler>`**.

- **Ouverture.** Elle passe par `ScreenEvent.Opening` (bus du jeu, client, enregistré si Spell Engine est chargé) : si le nouvel écran est un `net.spell_engine.spellbinding.SpellBindingScreen`, `event.setNewScreen(new TableLiaisonScreen(menu, inventaire, titre))`.
  - On ne réenregistre pas le `MenuScreens` : le vanilla interdit les doublons.
  - Le menu, ses emplacements et ses `DataSlot` sont ceux de Spell Engine.
  - Un clic envoie `minecraft.gameMode.handleInventoryButtonClick(menu.containerId, i)`, le même paquet que l'écran d'origine.
- **Mise en page** (en unités GUI, style des écrans de la cité : `ShopScreen` / `ServiceScreen`, parchemin, `Ui.*`) :
  - à gauche, le cadre vanilla de 176 px : inventaire, emplacement de l'arme à (15,47), emplacement du parchemin à (35,47), aux positions imposées par le menu ;
  - le lapis n'apparaît nulle part : le fond de l'emplacement 1 montre l'icône parchemin de Spell Engine ;
  - à droite, un panneau de 150–170 px de large :
    - **en-tête** : icône et nom de l'arme, puis une rangée de pastilles d'emplacements (pleines pour les sorts liés, vides pour les places libres) avec « 2/3 ».
    - **liste des sorts du vivier**, défilante (`ScrollGrid`), groupée par rang, une ligne de 20 px par sort : icône 16 px (`SpellRender.iconTexture`), nom, rang (chiffre romain), puis le **bouton prix**.
      - Libellé « Lier », [pièce], prix (`Ui.coin`).
      - Vert si payable.
      - Sinon gris, avec le chiffre manquant en rouge sous la forme « possédé/coût » (`GameScreen` / `ShopScreen` l'écrivent déjà).
      - Au survol, ce qui manque exactement.
    - **état d'une ligne** quand ce n'est pas `APPLICABLE` : une puce à la place du bouton.
      - « Lié », avec un petit bouton « Délier » gratuit si la config Spell Engine permet de délier.
      - « Plus de place ».
      - « Rang déjà pris » (conflit de rang).
    - **infobulle** de chaque sort : `SpellTooltip.spellEntry(...)` de Spell Engine, comme l'écran d'origine.
  - **messages d'état** sans arme : « Posez une baguette ou un bâton ».
    - Pour une arme sans vivier (arme de mêlée) : « Cette arme garde ses compétences fixes ».
    - Pour une arme à choix non fait, voir §2.2.
    - Pour un livre vanilla : « La table ne crée plus de livres ».
- **Valeur de la bourse** : `Wallet.value` de l'inventaire du joueur côté client, synchronisé par le vanilla. Prix : `CoutLiaison` (config SERVER synchronisée).
- **Mode parchemin** (parchemin dans l'emplacement 1) : même liste réduite aux sorts du parchemin, même bouton prix.
- **Responsive** (`feedback-responsive-ui`) : en dessous d'une largeur GUI de 176 + 150 + marges, le panneau passe **sous** l'inventaire. Si la hauteur manque aussi, la liste défile.
  - Cas le plus serré : 388×252 (1553×1011 à l'échelle 4).
  - Il faut au minimum 1 ligne de sort visible plus l'en-tête.
  - Aucun texte tronqué : nom de sort coupé avec « … » et nom complet en infobulle (`Ui.fit`).
- **UiShot** : cible `liaison` dans `UiScenarios`, avec un menu `SpellBindingScreenHandler` construit côté client (constructeur `(syncId, inventaire)`), une vraie baguette posée dans l'emplacement 0 et des offres factices écrites dans les tableaux.
  - Variantes : `liaison` (bourse vide : boutons gris, « 0/200 »), `liaison-riche` (500 000 Couronnes factices : boutons verts), `liaison-pleine` (emplacements pleins), `liaison-conflit`, `liaison-choix` (bâton à choix non fait), `liaison-vide` (sans arme), `liaison-livre`.
  - (révisé) `liaison-hotbar` : **HUD en jeu**, sans écran, avec une baguette à 5 sorts (1 natif + 4 liés) en main. Une baguette pourra porter jusqu'à 5 sorts : la barre de sorts de Spell Engine (`env/config/spell_engine/hud_config.json`, origine `BOTTOM`, décalage x −170, y −11) grandit avec le nombre de sorts et peut empiéter sur la barre d'action vanilla (−91 à +91) ou sur l'emplacement de la main secondaire. Si la capture montre un chevauchement à l'échelle 4, on règle le décalage dans `mod/env/config/spell_engine/hud_config.json` **et** `launcher/pack/config/spell_engine/hud_config.json` (créé s'il manque), puis `launcher/scripts/refresh-index.ps1`.

### 2.5 Livres hors gameplay

- **Création à la table** : coupée par le mixin du §2.3 (mode BOOK sans offre). L'écran l'explique.
- **Butin** : modificateur global de butin `interregne:sans_livres_de_sort`.
  - Code `rpg/liaison/SansLivresDeSort` (un `IGlobalLootModifier` + `DeferredRegister` de son codec, enregistré même sans Spell Engine) : il retire de `generatedLoot` toute pile `spell_engine:spell_book`, comparée par identifiant pour ne pas dépendre de la classe.
  - JSON dans `data/interregne/loot_modifiers/sans_livres_de_sort.json`, puis `data/neoforge/loot_modifiers/global_loot_modifiers.json`.
- **Recettes** : aucune aujourd'hui. Si un mod en ajoute une, un test la détecte (§5).
- **Créatif** : rien à faire. Les livres restent dans l'onglet de Spell Engine, et le modificateur n'agit pas sur le créatif.

### 2.6 Choix par défaut (non réservés, notés au rapport)

- Délier reste gratuit, sans remboursement. Relier coûte de nouveau.
- Les armes du butin peuvent déjà recevoir un sort aléatoire de `#arsenal:spell` (`config/rpg_series/loot_equipment_v2.json`, `spell_bind`). Ce sort occupe une place. On le laisse : c'est un bonus de butin.
- Les armes de mêlée gardent leurs conteneurs : aucun vivier ne leur est ajouté.

## 3. Lot 2 : XP de l'arbre (touche K) par la colonie

### 3.1 Mécanique Puffish

**Catégories** : `skill_tree_rpgs:class_skills` et `skill_tree_rpgs:weapon_skills`. Nos `experience.json` (PR #149) donnent l'XP des créatures tuées **aux deux**, avec `dropped_xp + max_health/40`, soit environ 5,5 pour un zombie.

XP pour passer un niveau (`experience_per_level`, calculé) :

| Niveau | 1 | 3 | 5 | 10 | 20 |
|---|---|---|---|---|---|
| classe | 153 | 409 | 800 | 2 222 | 6 532 |
| arme | 140 | 331 | 623 | 1 685 | 4 904 |

**Ajout d'XP** : `SkillsAPI.getCategory(id).flatMap(Category::getExperience).ifPresent(e -> e.addTotal(player, n))`. Une catégorie verrouillée pour le joueur (`isUnlocked`) est sautée.

**Décision : l'XP de colonie va aux deux catégories, comme l'XP de combat.** C'est le plus lisible : « tout gain d'XP compte pour les deux arbres ».

### 3.2 Sources, points d'ancrage et montants

Montants dans la config SERVER, section `[rpg.xpColonie]`, un `IntValue` par source. Valeurs proposées :

| Source | Point d'ancrage | Montant proposé | Logique |
|---|---|---|---|
| Hôtel de ville atteint le niveau N (N ≥ 2) | bus MineColonies `BuildingConstructionModEvent` : bâtiment = hôtel de ville (`Huts.id`), type `BUILD`/`UPGRADE`, `getTargetLevel()` | `250 × N` (500 au niveau 2, 1 250 au niveau 5) | « gros gain » : à peu près un niveau d'arbre entier au moment où on monte l'hôtel de ville (niveaux 3 à 5 de l'arbre : 400 à 800 XP) |
| Bâtiment construit ou amélioré au niveau N (hutte, hors hôtel de ville) | même événement, types `BUILD`/`UPGRADE` seulement (pas `REPAIR`, pas `REMOVE`) | `30 × N` (30 à 150) | de 6 à 30 zombies : un rattrapage régulier, sans remplacer le combat |
| Route commerciale terminée (révisé) | rappels `onDone` de `AllianceRoad` (route d'alliance, tracée et payée depuis l'onglet Diplomatie, `RouteSite.launch` ligne 176) et `ImperialRoutes` (route impériale, ligne 184) **seulement** | 200 par colonie reliée | une route coûte 200 à 400 Couronnes : récompense comparable à une hutte de niveau 5 |
| Relais commercial terminé (révisé) | `BuildingConstructionModEvent`, bâtiment = `BuildingRelaisCommercial`, niveau 1 | **200 à la place des 30** de la règle « bâtiment », jamais en plus : la règle « bâtiment » exclut explicitement le relais au niveau 1. Ses améliorations (niveau ≥ 2) relèvent de la règle « bâtiment » | même rôle commercial que la route |
| Siège gagné (révisé) | **aux points d'appel**, pas dans `end()` : victoire de l'attaquant (ligne 1566, « l'hôtel de ville est tombé ») et défense réussie (lignes 1575 et 1733, `repelled = true`). Un petit `recompenserSiege(assault, attaquantGagne)` est appelé juste avant ces trois `end(...)` | 400 par participant du camp gagnant | un siège demande une soirée entière : environ un niveau d'arbre en début de partie |

(révisé) **Pourquoi pas dans `end()`** : la victoire de l'attaquant appelle `end(assault, line)` avec `repelled = false`, exactement comme l'arrêt du serveur (ligne 1794), l'arrêt par un intendant (2094) et le rappel des troupes (2115). Un crochet dans `end()` donnerait 400 XP aux attaquants présents à chaque arrêt du serveur.

(révisé) **Ce qui ne donne pas d'XP de route, et pourquoi** :

- `PosteCommercialBlock.build` : c'est l'outil de test du créatif (javadoc de la classe, commentaire lignes 89-90). En survie, le poste ne fait qu'améliorer une route existante. En créatif, le tracé est gratuit et dure 3 à 10 s : y brancher l'XP la rendrait illimitée, et RouteShot en distribuerait.
- `PosteCommercialBlock.makePeace` : atteint seulement depuis le chemin créatif du poste (la survie est renvoyée plus haut, ligne 91). Même raison.
- `AllianceRoad.peace` (une route de guerre devient commerciale à l'alliance) : rien n'est construit, la route existait déjà. Pas d'XP.
- Améliorations de route (`RoadUpgrade`, `PosteCommercialBlock.upgrade`) : ce n'est pas une route **terminée** au sens de la fiche. Pas d'XP par défaut ; question posée à Duncan (§9).

L'événement MineColonies est posté par `InstantBuilder.complete`, donc par tous nos chantiers (`ConstructionSite.finish`). Un abonnement au bus MineColonies, comme `ColonyColors` et `ColonyGone`, couvre tous les chemins.

(révisé) **Constructions gratuites en créatif** : `InstantBuilder` ne fait rien payer à un joueur en créatif (ligne 134, et ligne 302 pour les décorations), mais poste quand même `BuildingConstructionModEvent` (ligne 219). Sans garde, chaque hutte montée gratuitement par un intendant ou un test donnerait l'XP à toute la colonie. Parade : au lancement du chantier, quand le coût est nul parce que le joueur est en créatif ou absent (`player == null`, pas `BuildContext.prepaid()` qui est un vrai paiement), `InstantBuilder` marque l'ordre de travail comme gratuit (`ChantiersGratuits.marquer(colonie, ordre)` : ensemble en mémoire indexé par colonie et position de l'ordre). `XpColonieEvents` consulte et retire la marque : chantier gratuit, pas d'XP. Limite assumée : un redémarrage du serveur en plein chantier gratuit efface la marque (le chantier donnera alors l'XP) ; noté au rapport.

### 3.3 Qui reçoit l'XP

**Action de colonie** (hôtel de ville, bâtiment, route, relais) : **les membres de la colonie connectés** au moment de l'action.

- (révisé) `Permissions.isColonyMember` ne suffit pas : il répond vrai pour tout joueur présent dans la table des permissions, **hostile et neutre compris** (`players.containsKey(uuid)`). Le filtre est donc sur le **rang** : `rang = permissions.getRank(uuid)`, membre réel si `rang != getRankHostile()` et `rang != getRankNeutral()` (propriétaire, officier, ami, et rangs personnalisés non hostiles). Fonction pure `XpColonie.membreReel(estHostile, estNeutre)` testée en JUnit ; même filtre pour les défenseurs et les attaquants d'un siège.
- Ceux qui lisent « Chantier terminé » sont, à ce filtre près, ceux qui gagnent l'XP.
- Un joueur est compté une fois par événement. Une route qui relie deux colonies donne l'XP aux membres de chacune.
- Les absents n'ont rien : c'est simple et ça pousse à jouer ensemble. Pas de file d'attente pour les joueurs déconnectés. Noté au rapport comme limite.

**Siège gagné** : les **participants du camp gagnant**.

- Nouveau champ dans `WarAssaults.Assault` : `Set<UUID> presents`.
- Toutes les 100 ticks pendant l'assaut, on y ajoute tout joueur connecté qui est (révisé) **dans la même dimension** que l'hôtel de ville défenseur, à moins de `AssaultRespawn.ZONE` (192 blocs) de celui-ci, et qui est :
  - côté attaquant : membre réel de la colonie attaquante ;
  - côté défenseur : membre réel de la colonie défenseure ou d'une colonie alliée engagée (`AllyAid.engagedHelpers`).
  - Le contrôle de dimension reprend celui d'`AssaultRespawn` (lignes 91-92) : sans lui, un joueur dans le Nether à des coordonnées proches serait compté.
- (révisé) Le test « présent à l'instant t » est une **fonction pure** `XpColonie.present(dimJoueur, posJoueur, dimHdv, posHdv, zone, camp)` (dimensions comparées par identifiant), testée en JUnit : même dimension et dans la zone → oui ; autre dimension à la même position → non ; hors zone → non ; non-membre → non ; commandant → toujours oui. `WarAssaults` ne fait que l'appeler. `ZONE` passe de privée au paquet à `public` (lecture seule) pour que `XpColonie` la lise ; `WarAssaults.Assault` reste privée.
- Au point d'appel de la victoire : si l'attaquant gagne, ses présents reçoivent l'XP. Si l'assaut est repoussé, ce sont les présents du défenseur et des alliés.
- Le commandant de l'assaut (`commander`) compte toujours, même hors zone.
- Interruption par un intendant, rappel des troupes, arrêt du serveur, colonie disparue : pas de vainqueur, pas d'XP. C'est garanti par la place du crochet (aux trois points d'appel de victoire, §3.2), pas par `end()`.

**Code** :

- `rpg/xp/XpColonie.java` : règles pures, testables sans Puffish, sur le modèle de `InfluenceSources`.
  - `montant(Source, niveau)` ;
  - `destinataires(colonie, joueursConnectés)` (filtre de rang) ;
  - `present(...)` (échantillonnage du siège) ;
  - `siegeGagne(server, Set<UUID> vainqueurs)` : point d'entrée public, appelé par `WarAssaults` et directement par les GameTests.
- `rpg/xp/ChantiersGratuits.java` : marque des chantiers gratuits (créatif), posée par `InstantBuilder`, lue par `XpColonieEvents`.
- `rpg/xp/XpPuffish.java` : adaptateur Puffish, chargé seulement si `puffish_skills` est présent. Il expose `donner(ServerPlayer, int, String raison)`, qui écrit aussi une ligne de journal.
- Les crochets ajoutés dans `WarAssaults`, les routes et l'abonnement MineColonies appellent un point d'entrée `XpColonie.gagner(server, source, niveau, colonies...)`, qui ne fait rien sans Puffish.

## 4. Lot 3 : écran de montée de niveau

Référence : `mod/docs/maquette-montee-niveau.html`, non suivie, déjà copiée dans le worktree, à commiter avec le lot 3.

### 4.1 Détecter la montée (serveur)

(révisé : la voie principale n'est plus l'événement `NewPoint`.)

- **Pourquoi pas `NewPoint` comme source** : Puffish ne le déclenche pas une fois par point. `SkillsMod.watchNewPoints` compare `getPointsLeft` avant et après une opération et appelle `onNewPoint` **une seule fois** si la valeur a augmenté : trois niveaux gagnés d'un coup donneraient « +1 ». Et `watchNewPoints` est aussi appelé par `lockSkill` : rendre une compétence (points remboursés) déclencherait une fausse annonce « NIVEAU SUPÉRIEUR ».
- **Voie principale : cache des niveaux** (`rpg/niveau/MonteeNiveauServeur`). Par joueur (UUID) et par catégorie débloquée, on garde le dernier `getLevel` connu.
  - Le cache est **initialisé à la connexion** (sans annonce) et vidé à la déconnexion.
  - Il est comparé au niveau courant toutes les 20 ticks (le même sondage que la pastille), **et tout de suite** au tick suivant un `NewPoint` reçu : l'événement ne sert plus que de **signal « regarde maintenant »**, il ne porte aucune quantité.
  - Hausse de niveau → annonce, avec `niveauAvant` (lu dans le cache, seule source possible) et `niveauApres`. Pas de hausse (cas de `lockSkill`, ou `NewPoint` sans changement de niveau) → rien. Baisse (commande d'admin) → le cache suit en silence.
  - `pointsGagnes` = hausse de `getPointsLeft` sur la même fenêtre si elle est positive, sinon le nombre de niveaux gagnés (pour qu'un joueur qui dépense un point dans la même seconde voie quand même « +N »).
- **Regroupement** (`rpg/niveau/MonteesEnAttente`, logique pure testée en JUnit) : à partir de (cache, niveaux courants), il produit **une seule annonce par joueur**, qui regroupe toutes les catégories montées dans la même fenêtre (voir « fusion » au §4.2). Plusieurs niveaux d'un coup donnent « +N points ».
- **Paquet S2C `MonteeNiveauPayload`** (`network/`, enregistré par `Net` comme les autres) : liste de `(categorie, niveauAvant, niveauApres)`, `pointsGagnes` (total), `pointsNonDepenses` (`getPointsLeft`, total des catégories débloquées).
- (révisé) **Ligne de chat de Puffish coupée** : la règle de jeu `puffish_skills:announceNewPoints` est vraie par défaut, et le client Puffish écrit alors sa propre ligne de chat « nouveau point… [K] ». Avec la nôtre, chaque montée en produirait deux. Au `ServerStartedEvent`, `MonteeNiveauServeur` met cette règle à `false` (même manière que `WarAssaults.onServerStarted` pour les raids : la règle est lue par sa clé dans `GameRules`, dans la classe compat Puffish). Si la clé est introuvable, un avertissement au journal, pas de plantage.
- **Pastille du badge** : paquet `PointsCompetencePayload(int nonDepenses)`.
  - Envoyé à la connexion, puis toutes les 20 ticks seulement si la valeur a changé. Un cache par UUID est vidé à la déconnexion.
  - Le joueur dépense ses points dans l'écran de Puffish, et on n'a pas d'événement pour ça. Un sondage d'une seconde est le moyen le plus simple et ne coûte presque rien.

### 4.2 Rendu (client) : `client/rpg/niveau/MonteeNiveauHud`

C'est une couche HUD (`RegisterGuiLayersEvent.registerAbove(VanillaGuiLayers.HOTBAR, …)`), **pas un Screen**. Il n'y a donc jamais de pause, la souris reste libre, et elle est masquée avec F1 comme les autres couches.

- **Horloge** (révisé) : `Util.getMillis()` depuis le **démarrage** de l'annonce, pas depuis la réception du paquet. Une annonce reçue attend dans la file tant qu'un écran est ouvert (`minecraft.screen != null` : fenêtre MineColonies à la fin d'un chantier, inventaire, chat) ou que le HUD est masqué (`options.hideGui`, F1). Sinon la couche HUD serait floutée ou cachée et toute l'animation perdue. Le son part au démarrage, pas à la réception.
- **File et fusion** (révisé) : l'XP de colonie va aux deux arbres, donc une action de colonie qui fait monter les deux lancerait deux annonces de 5,3 s et deux lignes de chat. Le serveur envoie **une seule annonce** par fenêtre (§4.1) ; elle couvre les deux catégories :
  - bannière « NIVEAU SUPÉRIEUR » ; sous le filet, une ligne par catégorie montée (« Compétences de classe — Niv. 7 », « Compétences d'arme — Niv. 5 ») au lieu du seul nom d'arbre ; si une seule catégorie monte, c'est exactement la maquette ;
  - plaque « ✦ +N points de compétence │ [K] » avec N total ;
  - une seule ligne de chat : « ✦ Classe niv. 7, arme niv. 5 — 2 points de compétence à dépenser : touche [K] ».
  - La file ne sert plus qu'aux annonces de fenêtres différentes. Fusion choisie par défaut, à confirmer par Duncan (§9).
- **Déconnexion** (révisé) : à `ClientPlayerNetworkEvent.LoggingOut`, on vide la file d'annonces et la pastille du badge. Sinon le compte d'un serveur resterait affiché dans le monde suivant.
- **Unités** : tout est en unités GUI. Dessin sur un `Canvas` comme `client/hut/recolte/Canvas` : quads flottants dans `RenderType.gui()`, rotations par `PoseStack`.
- **Particules** : mélange additif (`RenderSystem.blendFunc(SRC_ALPHA, ONE)`) pour les étincelles, carrées façon Minecraft, comme la maquette.

**Chronologie de la maquette, reprise telle quelle** (temps en secondes) :

| t | Élément | Rendu Java |
|---|---|---|
| 0–0,7 | barre d'XP de l'arbre centrée au-dessus des cœurs et de la faim : icône arbre `hud_skilltree.png` (existe), « Niv. N », remplissage de 82 % à 100 % avec reflet | `fill` + bande de reflet translatée ; position `height - 49 - 10`, décalée vers le haut si la barre d'armure ou l'absorption est affichée |
| 0,7 | éclair doré plein écran (opacité 0,95 puis 0), vignette dorée sur les bords, aura qui monte du bas (colonne en dégradé), rayons tournants | `fillGradient` pour la vignette et l'aura ; rayons = 12 triangles autour du centre (40 % de la hauteur), rotation lente, opacité selon `@keyframes rays` |
| 0,72–3,5 | gerbe de 90 étincelles et 70 braises qui montent | générateur pseudo-aléatoire déterministe (même `rng(7)` que la maquette), d'où des images figées identiques en UiShot |
| 0,7–4,5 | bannière : « NIVEAU SUPÉRIEUR » espacé, « Niv. » en petit et le niveau en or, frappé (échelle 2,4 → 1, flou simulé par halo), filet orné tracé depuis le centre, nom de l'arbre | `pose.scale`, `drawString` ombré ; noms : `Compétences de classe` / `Compétences d'arme` en lang FR, sinon le chemin de l'id |
| ~1,2–5,3 | plaque cuir/or « ✦ +N point(s) de compétence │ [K] Arbre de compétences » | `Ui.plate` + icône étoile 9×9 (nouvelle texture, recopiée du SVG de la maquette) ; touche K lue sur le `KeyMapping` `key.puffish_skills.open`, comme `InterregneHud` |
| 5,3 | la plaque file vers le badge à droite de la barre d'action, puis disparaît ; ligne de chat | interpolation de position et d'échelle ; chat ajouté côté client (`gui.getChat().addMessage`) : « ✦ Niveau 7 (classe) — 1 point de compétence à dépenser : touche [K] » |
| ensuite | **badge** : icône arbre, touche K, pastille rouge avec le nombre de points non dépensés ; pulse (anneau doré, période 1,6 s) tant que des points restent | dessiné par la même couche, **seulement si `nonDepenses > 0`** ; x = `width/2 + 91 + 6`, ou + 29 si la main secondaire est à droite et tient un objet |

(révisé) **Doublon avec l'onglet « Arbre de compétences »** : `InterregneHud.renderKeyHints` (lignes 320-372) dessine déjà en permanence, au bord droit, l'icône `hud_skilltree.png` avec la touche K. Badge + onglet feraient deux rappels de K. Choix par défaut, qui garde la fiche (« badge à droite de la barre d'action ») : le badge n'existe que s'il reste des points, et **tant qu'il est affiché, l'onglet Arbre de `renderKeyHints` est masqué** (une condition qui lit `MonteeNiveauHud.badgeVisible()`). Il n'y a donc jamais deux K à l'écran. Autre option proposée à Duncan (§9) : pas de badge, la pastille posée sur l'onglet existant et la plaque qui file vers lui.

**Barre d'XP « Niv. N »** : seule la montée est connue, l'XP courante n'est pas envoyée. Le remplissage part de 82 % et va à 100 %, comme la maquette. Après l'impact, elle repart à 4 % avec le nouveau niveau, puis disparaît 4 s plus tard.

**Écrans plus étroits que la bannière** : la bannière se réduit (`scale = min(1, largeurDispo / largeurBannière)`) au lieu d'être coupée. Même chose pour la plaque.

**Sons**, des `.ogg` à nous :

- `assets/interregne/sounds/rpg/montee_niveau.ogg` (≈ 4 s : souffle, impact grave, arpège de cloches en do majeur, nappe d'accord), joué à t = 0 par `SimpleSoundInstance.forUI` ;
- `assets/interregne/sounds/rpg/badge.ogg` (deux notes de « clic » de la maquette), joué quand la pastille tombe à 0.

Ils sont générés par un script versionné, `mod/tools/gen_sons_niveau.py` (numpy, synthèse qui reprend nœud par nœud le WebAudio de la maquette, puis WAV, puis `ffmpeg -c:a libvorbis`, ffmpeg étant installé sur la machine). Les événements sont déclarés dans `sounds.json` et enregistrés dans un `DeferredRegister<SoundEvent>` comme `WarSounds`. Crédit dans le fichier existant (révisé) **`mod/docs/credits-sons.md`** (il n'y en a pas à la racine ; ne pas en créer un second) : « synthèse maison, aucune source tierce ».

**Textures** : seulement deux icônes de 9×9 recopiées du SVG de la maquette (étoile de point, et l'arbre s'il diffère de `hud_skilltree.png`), générées par un petit script Python (PIL) comme les autres icônes GUI. Ce sont des icônes 2D de HUD : Blockbench ne sert pas ici.

**UiShot** : cible `niveau` avec une annonce factice injectée (`MonteeNiveauHud.figer(t, categorie, avant, apres, gain, nonDepenses)`, sur le modèle de `DepotBody.freeze`). Variantes figées :

- `niveau-0.4` (barre), `niveau-0.9` (impact, rayons, étincelles), `niveau-1.8` (bannière et plaque), `niveau-3.0`, `niveau-5.6` (badge et ligne de chat) ;
- `niveau-plus3` (+3 points, catégorie arme) ;
- `niveau-double` (révisé : annonce fusionnée, classe et arme montées ensemble) ;
- `niveau-badge` (badge seul, 12 points : pastille à 2 chiffres) ;
- `niveau-gaucher` (main secondaire à droite).

## 5. Comment chaque critère de « fini » sera prouvé

| Critère | Preuve | Où |
|---|---|---|
| Build vert | `./gradlew build --console=plain -q` via `heavy.sh` | vérification de chaque vague |
| JUnit vert ; prix par rang | `CoutLiaisonTest` : rangs 0 à 5, chaîne de config invalide → valeurs par défaut | `src/test/java/.../rpg/` |
| JUnit : emplacements par qualité | `ArmesLieesTest` : `emplacements(baguette/bâton, rang)` pour les 4 qualités, chaque ligne de la table respecte la règle, et `natifs(0, choix = true) = 1` | idem |
| JUnit : montants d'XP et destinataires | `XpColonieTest` : montant par source et niveau ; relais niveau 1 → 200 et **pas** 30 de plus ; membres uniques ; rang hostile ou neutre → exclu ; `present(...)` : même dimension dans la zone → oui, autre dimension → non, hors zone → non, commandant → oui | idem |
| JUnit : plusieurs niveaux → « +N », pas de fausse annonce | `MonteesEnAttenteTest` : cache niv. 4 → niv. 7 = une annonce +3 ; points remboursés sans hausse de niveau → aucune ; deux catégories montées ensemble → une seule annonce fusionnée | idem |
| JUnit : mise en page sans débordement | `MonteeNiveauLayoutTest` : la bannière, la plaque et le badge tiennent dans 388×252 et 427×240 (calcul pur des boîtes, police simulée en largeur fixe pire cas) | idem |
| JUnit sans les mods RPG | toute la suite JUnit existante reste verte : preuve que le mod charge sans Spell Engine ni Puffish | `./gradlew test` |
| GameTests : offres de liaison sur les armes | `LiaisonTests.offres_baguette` : `wizards:wand_arcane` → `offersFor` non vide, toutes les offres à 0 niveau, 0 lapis, `isPowered`, sorts ⊂ `#wizards:spell_book/arcane` ; une arme de mêlée → aucune offre ; un livre vanilla → aucune offre (mode BOOK vide) | `dev/gametest/LiaisonTests.java` |
| GameTests : emplacements par qualité | `LiaisonTests.emplacements` : `wand_novice` 1+1, `wand_fire` 1+2, `staff_frost` 1+3, `wand_netherite_arcane` et `staff_crystal_arcane` 1+4 (`max_spell_count` moins les natifs) ; `extra_tier_binding` à 1 pour 4 emplacements ; (révisé) **`staff_wizard`** : `max_spell_count` = 4, puis choix simulé (`SpellContainerHelper.addSpell` du sort choisi, `SPELL_CHOICE` vidé) → encore **3** places libres | idem |
| GameTests : coût en Couronnes débité | `LiaisonTests.paiement` : table posée, (révisé) **joueur en survie** : `helper.makeMockServerPlayerInLevel()` est toujours en créatif (`isCreative()` rend `true`, `GameTestHelper` lignes 291-305), et en créatif rien n'est payé et Spell Engine tient toutes les exigences pour remplies. On utilise donc un `FakePlayer` NeoForge (`FakePlayerFactory.get`) mis en survie, ou une sous-classe de `ServerPlayer` dont `isCreative()` rend `false`. **Interdit** : retirer l'exemption créative pour faire passer le test. Menu `SpellBindingScreenHandler(id, inv, ContainerLevelAccess.create(level, pos))`, baguette dans l'emplacement 0. Avec 1 000 couronnes : `clickMenuButton` → sort lié, bourse − prix exact, niveaux XP inchangés. Avec 10 couronnes : refus, sort non lié, bourse intacte. Emplacements pleins : refus, rien de débité. Liaison par parchemin : parchemin consommé, prix débité une fois. Contre-épreuve : le même clic par un joueur créatif lie sans rien débiter | idem |
| GameTests : livres hors butin et recettes, présents en créatif | `LiaisonTests.livres` :<br>• le modificateur appliqué à un butin contenant un `spell_book` le retire ;<br>• 200 tirages de `wizards:chests/village_wizard` et des coffres vanilla de donjon : aucun livre ;<br>• aucune recette du `RecipeManager` ne produit `spell_engine:spell_book` ;<br>• `BuiltInRegistries.CREATIVE_MODE_TAB` : un onglet contient un `spell_book` après `buildContents` | idem |
| GameTests : chaque source d'XP | `XpColonieTests` (Puffish réel) :<br>• hôtel de ville niveau 2 → +500 dans les deux catégories pour un membre connecté, 0 pour un non-membre, 0 pour un joueur inscrit **hostile** ;<br>• hutte niveau 3 → +90 ;<br>• hutte niveau 3 marquée gratuite (créatif) → 0 ;<br>• réparation → 0 ;<br>• route d'alliance → +200 aux membres des 2 colonies ;<br>• relais niveau 1 → +200 exactement (pas 230) ;<br>• siège : `siegeGagne` avec les présents du camp gagnant → +400 ; présents du camp perdant 0.<br>Les colonies sont construites comme dans `InfluenceSourcesTests` et `AllyAidTests` : appels directs aux points d'entrée, pas de vrai siège de 10 min. (révisé) L'échantillonnage des présents (dimension, zone, rang, commandant) est prouvé par le test pur `XpColonie.present` en JUnit, pas ici | `dev/gametest/XpColonieTests.java` |
| GameTests : annonce de niveau | `MonteeNiveauTests` : `addTotal` suffisant pour 3 niveaux en un tick → un seul `MonteeNiveauPayload` avec `pointsGagnes = 3` ; (révisé) `lockSkill` d'une compétence débloquée (points remboursés) → aucun paquet ; la règle `puffish_skills:announceNewPoints` vaut `false` après démarrage (envoi capturé par un crochet de test sur `MonteeNiveauServeur`) | idem |
| UiShot de la Table de Liaison, toutes les échelles GUI (révisé) | `screen=liaison,liaison-riche,liaison-pleine,liaison-conflit,liaison-choix,liaison-vide,liaison-livre,liaison-hotbar`, `sizes=1553x1011@4,1553x1011@3,1553x1011@2,854x480@1`. La fiche demande « 3 échelles GUI (dont la plus petite) » ; les tailles par défaut du projet n'avaient que deux échelles distinctes (4 et 2). Avec 4, 3, 2 et 1, les deux lectures de « la plus petite » sont couvertes : la plus petite surface GUI (388×252 à l'échelle 4) et l'échelle 1. Rapport `LayoutProbe` sans débordement ; planches relues à l'œil | un seul lancement client via `heavy.sh` |
| UiShot de l'écran de montée de niveau, mêmes échelles | `screen=niveau-0.4,…,niveau-double,niveau-badge,niveau-gaucher`, mêmes tailles | un lancement client |
| Monde de test prêt à ouvrir | voir §5.1 | |
| `checkEnv` sans PROBLÈME | `./gradlew checkEnv` via `heavy.sh`, après l'ajout des lignes `gametest` | fin de chantier |
| Doc `mod/docs/` à jour | (révisé, pour que les tâches parallèles n'écrivent pas le même fichier) `mod/docs/rpg.md` : index et section « Livré » qui renvoie à `rpg-liaison.md`, `rpg-xp.md`, `rpg-niveau.md`, chacun écrit par la tâche qui code son lot (montants, commandes de test) ; `outils-de-test.md` complété (cibles UiShot `liaison*` et `niveau*`, `gametest spell-engine…`) | |
| Rapport | montants et leur logique (§2.3, §3.2), ce que Duncan teste en 10 min (§5.1), pièges (§6), questions (§0) | |

### 5.1 Monde de test `RPG_sorts_xp`

**Fabrication** : `mod/tools/rpg_test_world.sh <nom>`, sur le modèle de `cite_test_world.sh`. Rien n'est supposé déjà en place, conformément au CLAUDE.md.

- Copie de `run/client/saves/SandboxV2` (monde de test par défaut : plat, une colonie, 5 bâtiments), installé par `syncEnv`, vers `run/server/<nom>`.
- Puis `./gradlew runServer` avec un scénario serveur `rpg` (`dev/RpgScenario`, déclaré dans `ScenarioRunner.SCENARIOS`, `stop=true`) qui :
  - pose une Table de Liaison et, à côté, un coffre étiqueté par qualité avec une arme de chaque ligne du §2.2 (baguette novice, baguettes d'école des 3 écoles, `staff_wizard` non choisi, bâtons d'école, une baguette et un bâton netherite, un bâton de cristal) ;
  - pose un coffre de Couronnes (5 000 en pièces mélangées) et un coffre « 200 couronnes » pour voir le bouton gris ;
  - met l'hôtel de ville à un niveau d'où l'on peut monter, avec le trésor nécessaire à l'amélioration (prix lus dans la config), et une hutte améliorable ;
  - règle le monde : créatif autorisé, commandes activées (`allowCommands`, cf. mémoire `feedback-visit-world-creative-commands`), jour fixe, pas de monstres près du point d'apparition ;
  - écrit `scenario/done.txt` avec PASS/FAIL.
- Le résultat est copié dans `run/client/saves/<nom>`. Le script refuse un `done.txt` qui contient FAIL ou ERROR.

**Parcours de 10 min pour Duncan** (dans le rapport) :

1. Ouvrir le coffre, poser une baguette d'école sur la table, lier un sort (le prix se voit dans le bouton), en lier un second, constater « Plus de place ».
2. Prendre les 200 couronnes seules : boutons gris, « 200/500 ».
3. Améliorer l'hôtel de ville : XP de colonie, puis annonce de montée de niveau (son, rayons, bannière), puis badge, puis touche K.

**Publication** : voir §0.1.

## 6. Risques

| Risque | Parade |
|---|---|
| `item.components()` ne rend pas la carte d'origine pendant `ModifyDefaultComponentsEvent` | repli décrit au §2.2 (reconstruction depuis la table) ; le test GameTest `emplacements` le révèle tout de suite |
| Mixins Spell Engine cassés par une autre version | version figée dans le pack ; config de mixin facultative + plugin : si la cible manque, un log et pas de crash ; les GameTests échouent alors clairement |
| `ScreenEvent.Opening` ne voit pas le `SpellBindingScreen` (ouvert par un autre chemin) | repli : mixin client `MenuScreens.create` sur le type de menu `SpellBindingScreenHandler.HANDLER_TYPE` |
| (révisé) Puffish ne déclenche `NewPoint` qu'une fois par opération, et aussi au remboursement (`lockSkill`) | confirmé au `javap` : ce n'est plus un repli, le cache de `getLevel` est la voie principale (§4.1) ; `NewPoint` n'est qu'un signal |
| (révisé) Constructions gratuites en créatif qui donnent l'XP | marque `ChantiersGratuits` posée par `InstantBuilder` (§3.2) |
| (révisé) Barre de sorts de Spell Engine trop large avec 5 sorts | cible `liaison-hotbar` à l'échelle 4 ; réglage de `hud_config.json` si besoin (§2.4) |
| GameTests plus lents ou cassés par les mods RPG chargés (village de Wizards, monde de GameTest) | premier passage complet tôt dans le lot 1 ; si un test existant casse, on le note et on corrige à part, jamais en désactivant ; `tools/gametest_repete.sh 3` au contrôle final |
| Joueurs fictifs de GameTest refusés par Puffish (pas de données de joueur) | utiliser `helper.makeMockServerPlayerInLevel()` et `category.unlock(player)` ; à défaut, tester l'adaptateur `XpPuffish` sur un faux `Experience` et garder Puffish réel pour une seule source |
| Chevauchement du badge avec la main secondaire, la pile d'aides de touches du bord droit (`InterregneHud.renderKeyHints`) ou les caisses | position calculée ; cibles `niveau-badge` et `niveau-gaucher` ; à l'échelle 4, la pile de droite est sur le bord de l'écran, le badge collé à la barre d'action |
| Barre de l'arbre sur la barre d'armure, l'absorption ou la barre de lancement de sort de Spell Engine (`castbar` à y − 27) | la barre de l'arbre ne s'affiche que 0 à 2 s ; placée au-dessus de la plus haute rangée vanilla affichée, vérifiée en capture |
| Bâtiments construits par un vrai bâtisseur MineColonies (s'il en reste) | l'abonnement au bus MineColonies couvre aussi ce chemin |
| XP donnée deux fois par un `BuildingConstructionModEvent` posté aussi à la démolition (`completeDemolition`) | filtre sur `getWorkOrderType()` ∈ {BUILD, UPGRADE} |
| Paiement après liaison qui échoue | même bourse (`PlayerMainInvWrapper`) au contrôle et au débit ; sinon le sort est délié, le parchemin rendu, l'événement journalisé (§2.3) |
| Écran client et serveur en désaccord sur le prix | même classe `CoutLiaison`, même config synchronisée ; le serveur décide toujours |

## 7. Fichiers touchés

**Nouveaux** (sous `mod/src/main/java/fr/kodistan/interregne/` sauf mention) :

- `rpg/RpgCompat.java` : branchement conditionnel des 3 lots selon `ModList`. (révisé) Il appelle un `register(...)` par lot, dans la classe propre au lot (`ArmesLiees`, `LiaisonServeur`, `SansLivresDeSort`, `XpColonieEvents`, `MonteeNiveauServeur`, `RpgSons`) ; côté client, `client/rpg/RpgClientCompat.java` appelle `TableLiaisonClient.register` et `MonteeNiveauClient.register`. Le socle crée ces points d'entrée vides, chaque lot remplit les siens : deux tâches parallèles ne touchent jamais le même fichier.
- `rpg/RpgSons.java`, `rpg/xp/ChantiersGratuits.java`, `client/rpg/liaison/LiaisonUiShots.java`, `client/rpg/niveau/NiveauUiShots.java` (cibles UiShot de chaque lot, appelées depuis `UiScenarios`).
- `rpg/liaison/ArmesLiees.java`, `CoutLiaison.java`, `LiaisonServeur.java` (contrôle de la bourse, paiement sur `SPELL_BOUND`), `SansLivresDeSort.java` (modificateur de butin + codec).
- `mixin/spellengine/SpellBindingOffersMixin.java`, `SpellBindingClickMixin.java`, `SpellEngineMixinPlugin.java` ; `src/main/resources/interregne.spellengine.mixins.json`.
- `client/rpg/liaison/TableLiaisonScreen.java`.
- `rpg/xp/XpColonie.java`, `XpPuffish.java`, `XpColonieEvents.java` (abonnement au bus MineColonies).
- `rpg/niveau/MonteesEnAttente.java`, `MonteeNiveauServeur.java` ; `network/MonteeNiveauPayload.java`, `PointsCompetencePayload.java`.
- `client/rpg/niveau/MonteeNiveauHud.java` (+ son `Canvas` ou une version commune).
- `dev/RpgScenario.java` ; `dev/gametest/LiaisonTests.java`, `XpColonieTests.java`.
- `src/test/java/.../rpg/CoutLiaisonTest.java`, `ArmesLieesTest.java`, `XpColonieTest.java`, `MonteesEnAttenteTest.java`, `MonteeNiveauLayoutTest.java`.
- Ressources :
  - `data/interregne/tags/spell/liaison/*.json`, `data/interregne/loot_modifiers/sans_livres_de_sort.json` ;
  - `data/neoforge/loot_modifiers/global_loot_modifiers.json` (à fusionner s'il existe) ;
  - `assets/interregne/sounds/rpg/*.ogg`, entrées de `sounds.json`, `textures/gui/rpg/*.png`, clés FR dans `lang/fr_fr.json` (et `en_us.json` si le projet le tient à jour).
- `mod/tools/gen_sons_niveau.py`, `mod/tools/rpg_test_world.sh`, `mod/docs/rpg.md`, `mod/docs/maquette-montee-niveau.html` (le commiter).

**Modifiés** :

- `mod/build.gradle` (deux `compileOnly`, le maven Modrinth existe déjà) ;
- `src/main/templates/META-INF/neoforge.mods.toml` (2 dépendances facultatives, `[[mixins]]` de la nouvelle config) ;
- `InterregneMod.java` (appel à `RpgCompat`, enregistrement des sons et du codec de butin) ;
- `Config.java` (sections `rpg` et `rpg.xpColonie`) ;
- `network/Net.java` (2 paquets) ;
- `war/WarAssaults.java` (champ `presents`, échantillonnage avec dimension, `recompenserSiege` aux lignes 1566, 1575 et 1733) ; `war/AssaultRespawn.java` (`ZONE` publique) ;
- `routes/AllianceRoad.java`, `commerce/ImperialRoutes.java` (une ligne dans chaque `onDone`) ; (révisé) **plus** `routes/PosteCommercialBlock.java` ;
- (révisé) `colony/InstantBuilder.java` (marque des chantiers gratuits) ;
- (révisé) `client/hud/InterregneHud.java` (onglet Arbre masqué quand le badge est affiché) ;
- `client/dev/UiScenarios.java` (délégation vers `LiaisonUiShots` et `NiveauUiShots`), `dev/ScenarioRunner.java` (scénario `rpg`) ;
- `mod/env/mods.txt` (lignes `gametest`), `mod/docs/outils-de-test.md`, (révisé) `mod/docs/credits-sons.md` ;
- éventuellement `mod/env/config/spell_engine/hud_config.json` et sa copie `launcher/pack/config/` (§2.4).

**Pas touchés** : `neo_version`, les versions de Spell Engine et de Puffish, la Table de Liaison (bloc, recette, menu serveur), l'arbre K et les sorts, l'anti-farm (absent), les armes de mêlée.

## 8. Ordre de travail proposé (vagues)

1. **Socle** :
   - dépendances `compileOnly`, mods facultatifs, `RpgCompat`, config de mixin facultative ;
   - lignes `gametest` puis `syncEnv` ;
   - un premier `runGameTestServer` complet pour voir l'effet des mods RPG sur les tests existants.
2. **Lot 1 serveur** : `ArmesLiees`, viviers, mixins d'offres et de clic, paiement, modificateur de butin, tests JUnit et GameTests.
3. **Lot 1 client** : `TableLiaisonScreen`, cibles UiShot.
4. **Lot 2** : `XpColonie` et ses crochets, tests.
5. **Lot 3** : détection, paquets, HUD, sons, textures, cibles UiShot, commit de la maquette.
6. **Fin** :
   - monde de test (scénario `rpg`), un lancement UiShot avec toutes les cibles et relecture des planches ;
   - `checkEnv`, doc `rpg.md` « Livré », rapport.

## 9. Questions pour Duncan (reprises dans le rapport)

1. Le chantier peut-il lancer lui-même `publishSave` (envoi dans la release GitHub `env-saves`), ou Duncan le fait-il après son test ? (§0.1)
2. D'accord pour un écran à nous sur la Table de Liaison (bloc et menu de Spell Engine conservés), afin d'avoir le prix dans le bouton ? Sinon, bouton ajouté sous la grille d'origine. (§0.2)
3. « Emplacements » = sorts liés **en plus** du sort natif de l'arme (baguette novice : son sort + 1) : c'est bien ça ? (§0.4)
4. Parchemins de sort : on les garde (liaison = parchemin + prix en Couronnes), ou on les retire du butin comme les livres ? (§0.5)
5. Délier un sort : gratuit et sans remboursement, ça va ? (§2.6)
6. XP de colonie aux seuls membres **connectés** (les absents ne rattrapent pas) et aux deux arbres (classe et arme), comme l'XP de combat : ça convient ? (§3.3)
7. (révisé) Améliorer une route (poste commercial, `RoadUpgrade`) ne donne pas d'XP, seule une route **neuve** en donne : d'accord ? (§3.2)
8. (révisé) Quand la classe et l'arme montent ensemble (cas courant avec l'XP de colonie), une seule annonce fusionnée au lieu de deux de 5 s : d'accord ? (§4.2)
9. (révisé) Badge à droite de la barre d'action (et l'onglet « Arbre » du bord droit masqué tant qu'il est là), ou plutôt pas de badge et la pastille sur l'onglet existant ? (§4.2)

## 10. Révision après relecture critique (2026-12-11)

Toutes les critiques ont été vérifiées sur le code du worktree ou les décompilés. Aucune n'est fausse ; aucune n'est écartée.

| # | Critique | Suite donnée |
|---|---|---|
| 1 | `NewPoint` une fois par opération, et aussi sur `lockSkill` | acceptée : cache de `getLevel` = voie principale, `NewPoint` = simple signal (§4.1) |
| 2 | Joueur fictif de GameTest toujours en créatif | acceptée : joueur en survie (`FakePlayer` ou sous-classe), exemption créative intouchable (§5) |
| 3 et 14 | Armes à choix : 0 natif dans le conteneur par défaut, une place de moins ; vivier du choix dans `SPELL_CHOICE` | acceptées, fusionnées : +1 natif si `SPELL_CHOICE`, test `staff_wizard`, écran qui teste `SPELL_CHOICE` (§2.1, §2.2, §5) |
| 4 | XP de siège dans `end()` donnée aussi à l'arrêt du serveur | acceptée : crochet aux trois points d'appel de victoire (§3.2, §3.3) |
| 5 et 15 | `PosteCommercialBlock.build` est l'outil créatif ; `makePeace` et améliorations non tranchés | acceptées, fusionnées : seuls `AllianceRoad` et `ImperialRoutes` ; `makePeace` et `AllianceRoad.peace` sans XP ; améliorations sans XP, question 7 (§3.2) |
| 6 | Double ligne de chat avec `announceNewPoints` | acceptée : règle mise à `false` au démarrage (§4.1) |
| 7 | `isColonyMember` compte hostiles et neutres | acceptée : filtre de rang (§3.3) |
| 8 | Constructions gratuites en créatif donnent l'XP | acceptée : `ChantiersGratuits` (§3.2) |
| 9 | Annonce perdue si un écran est ouvert ou F1 ; pastille qui survit à la déconnexion | acceptée : démarrage différé, vidage à la déconnexion (§4.2) |
| 10 | Priorité de `ModifyDefaultComponentsEvent` | acceptée : `EventPriority.LOWEST` (§2.2) |
| 11 | Repli « délier » qui perd le parchemin ou le lapis | acceptée : lapis à 0 pour tout objet, parchemin rendu, même bourse au contrôle et au débit (§2.3) |
| 12 | Échantillonnage sans contrôle de dimension | acceptée (§3.3) |
| 13 | Relais : 200 en plus ou à la place des 30 ? | acceptée : à la place, exclusion explicite et testée (§3.2, §5) |
| 16 | UiShot : seulement deux échelles GUI distinctes | acceptée : échelles 4, 3, 2 et 1 (§5) |
| 17 | Badge en doublon avec l'onglet « Arbre » | acceptée : onglet masqué tant que le badge est là, question 9 (§4.2) |
| 18 | Deux annonces à la suite pour une action de colonie | acceptée : annonce fusionnée, question 8 (§4.2) |
| 19 | Prix recalculé dans `SPELL_BOUND` sans savoir le mode | acceptée : décision mémorisée par joueur au contrôle (§2.3) |
| 20 | Barre de sorts Spell Engine trop large avec 5 sorts | acceptée : cible `liaison-hotbar` (§2.4) |
| 21 | Échantillonnage du siège non testé ; `Assault` privée | acceptée : test pur `XpColonie.present` en JUnit, `siegeGagne` public (§3.3, §5) |
| 22 | Mauvais chemin des crédits sonores | acceptée : `mod/docs/credits-sons.md` (§4.2, §7) |
