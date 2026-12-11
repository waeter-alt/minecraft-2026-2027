# Conception du chantier /oneshot `arenes-retours-1` : retours du premier test de Duncan

Référence : fiche `.claude/oneshot/arenes-retours-1/fiche.md`. Ce document dit **quoi**, **comment** (classes, données, builds), **où ça peut casser** et **comment chaque critère de « fini » sera prouvé**. Il finit par le découpage en tâches (12 au plus) et les questions pour Duncan.

Boussole inchangée : intense, nerveux, dopamine. Chaque point a un retour visuel et sonore, et rien ne retire un élément visible du build.

Personne n'a joué à ce qui est décrit ici : tout reste à valider en jeu par Duncan.

**Révision du 2026-12-11 après deux critiques (conformité, robustesse).** Les 33 remarques ont été relues contre le code du worktree (`fa18a9a9`) et les `.nbt`. Le corps du document est corrigé là où il était faux, et le §J dit, critique par critique, ce qui est retenu, comment, et ce qui est écarté. En cas d'écart entre le corps et le §J, le §J fait foi. Le découpage (§H) et les questions (§I) sont refaits.

---

## A. À lire d'abord : points impossibles tels quels, contradictions, préalables

1. **Étape 0 non faite au moment de la conception.** Le worktree est à `fa18a9a9`, avec 158 commits de retard sur `origin/main`. Le merge de `origin/main`, puis build, JUnit, un passage de GameTests et la présence d'`ArrierePlan.java` : tout cela passe **avant** la première tâche (T0 du §H). Ce que le merge apporte et qui compte ici : `Config.java`, `InterregneMod.java`, les fichiers de langue, `interregne.mixins.json`, `mod/build.gradle` et `mod/env/mods.txt`, avec le mod `donjon` passé de 4.10.2 à **4.28.0**. J'ai vérifié sur `origin/main` ce dont ce chantier dépend dans `donjon` 4.28.0 : modificateur `donjon:cape_lestee_lest_gravite`, `getCooldowns().addCooldown` du grappin, jauge de la paravoile portée par les dégâts de l'objet (`CAPACITE = 2000`). Tout y est encore.
2. **« Tapis 3× plus rapides » (point 6) ne se fait pas avec Create seul.** Les tapis des couloirs tournent avec deux moteurs créatifs à 96 tr/min (`piege.py`, `moteur(XB + 1, SOL, Zc(U1), "west", ±96)`), et Create plafonne un moteur à 256 tr/min. Le maximum visible est donc **×2,67**. Proposition retenue : les moteurs passent à 256 tr/min pendant la Surtension, et le code ajoute une poussée Java aux joueurs posés sur un tapis. Les joueurs sont alors transportés au moins 3× plus vite ; à l'œil, les tapis tournent 2,67× plus vite. Remonté dans les questions.
3. **Courants des Abysses (point 7) : les anneaux sont déjà sur les courants.** Relevé fait dans `structure/arene/abysses.nbt` : **17 cadres** 5×5 (briques de prismarine, lanternes de mer aux coins). 8 sont sur l'axe du courant nord (x = 1, y = 89, z de -26 à 30, tous les 8 blocs), 9 sur l'axe du courant est (y = 92, z = 9, x de -38 à 34). Aucun cadre n'est hors courant. Le défaut que Duncan a senti vient du rayon et de la vitesse : rayon de capture 1,6 bloc alors que l'intérieur d'un cadre fait 3×3 (coins à 2,1 de l'axe), et vitesse réelle d'environ 0,35 bloc/tick une fois le frottement de l'eau compté (§D.7). Les **3 conduites Create** (tubes de 9 ventilateurs à l'est, au sud et à l'ouest) n'ont aucun courant Java, mais ce ne sont pas des anneaux : la fiche ne demande rien pour elles. **Révision : pas de courant de conduite dans ce chantier** (hors périmètre tant que Duncan n'a pas répondu, question 3). Le script de vérification les relève et les signale seulement.
4. **Consoles des marteaux (point 4) : « retirées ou réaffectées ».** Retirer les 4 consoles, c'est retirer un élément visible du build, et cette décision revient à Duncan. Je les **réaffecte** : tirer le levier déclenche tout de suite un **coup de presse** sur les 3 têtes du couloir, hors cadence, avec le kill crédité au tireur (§D.4). Si Duncan préfère qu'on les retire, il le dit et on le fera ensuite.
5. **Hors périmètre : « les 4 autres arènes (Croissant, Portes, Ténèbres) ».** La liste n'en nomme que 3. Je lis : Croissant, Portes, Ténèbres, hors socles et jauge. Conséquence directe : les Portes utilisent les mêmes types de pièges (`flechettes`, `ressort`). Les nouveaux dégâts (point 3) sont donc **propres au Piège** (réglages `arena.piege.*`) ; les valeurs par défaut des types, que lisent les Portes, ne bougent pas.
6. **Feu : « on peut traverser les rivières ».** L'immunité seule ne suffit pas. En vanilla, on avance dans la lave à environ 0,04 bloc/tick (0,8 bloc/s). Une rivière de 5 blocs prendrait plus de 6 s : ce n'est pas « traverser ». Je propose un **petit mixin** `ArenaLavaWalkMixin` sur `LivingEntity#canStandOnFluid`, qui renvoie vrai pour la lave quand le joueur porte l'effet `interregne:forge_ardente`. On marche alors **sur** la lave, comme un arpenteur. Les mixins d'arène ont déjà des précédents (`ArenaLavaFluidMixin`, `ArenaFireBlockMixin`), et celui-ci est réversible et ne s'active que sous cet effet. Comme le `CLAUDE.md` demande de signaler tout mixin, il est remonté dans les questions. Repli prévu s'il casse : immunité seule, et on patauge.
7. **GameTests sans le mod `donjon`.** La cible `gametest` ne charge pas `donjon` (doc §0 du chantier précédent). Paravoile, grappin et mode lesté se testent donc avec des objets de remplacement, puisque les identifiants viennent du fichier d'arène (`gimmick.paravoile`, nouveau `gimmick.grappin`), et avec un modificateur d'attribut posé à la main sous l'identifiant `donjon:cape_lestee_lest_gravite`. Ce qui est prouvé : notre code. Ce qui ne l'est pas : la réaction du vrai mod. Le rapport le dira.

---

## B. Vue d'ensemble

| # | Point de la fiche | Où dans le code | Nouveau | Preuve principale |
|---|---|---|---|---|
| 1 | Feu : Forge = Lame + immunité lave/feu | `FeuGimmick`, `FeuParts`, `FeuFx` (client) | effet `forge_ardente`, `ArenaLavaWalkMixin` | GameTest immunité + bombe qui pousse sans blesser |
| 2 | Jungle : Bénédiction du Fromager | `JungleGimmick`, `JungleParts`, `JungleFx` | modificateurs `arene_relique_*`, écouteur de recul | GameTest bonus du porteur, plus de priorité d'Orage |
| 3 | Piège : pièges plus mortels | `ArenaTraps` (crochets), `PiegeParts`, `Config` | réglages `arena.piege.*` | GameTests dégâts fléchettes, gaz, plafond |
| 4 | Piège : les presses reviennent | nouveau `arena/gimmick/PiegePresses`, `arene_pvp_piege.py`, `piege.json` | type de dégâts `interregne:arene_presse` | GameTest mort sous presse + script `.nbt` |
| 5 | Piège : Surcharge du Noyau | `PiegeGimmick`, `ArenaTraps` (immunité, plateforme), `ObjectiveHud` | texte d'effet d'objectif | GameTest capteur debout / ennemi qui tombe |
| 6 | Piège : Surtension refaite | `PiegeGimmick`, `PiegePresses`, `PiegeFx`, `arene_pvp_piege.py` | dalles à arcs, moteurs, alarme | GameTest auto-déclenchement + arc ; RouteShot |
| 7 | Abysses : courants | `AbyssesGimmick`, `arene_pvp_abysses.py`, `abysses.json`, `AbyssesFx` | rayon 2,5, vitesse 1,5 | GameTest vitesse ; script anneaux couverts |
| 8 | Abysses : Maelström | `AbyssesGimmick`, `AbyssesFx` | aspiration sur toute l'arène, résistance lesté/dash | GameTest qui attire même lesté ; RouteShot |
| 9 | Jauge d'Influence | `ArenaHudLayer`, nouveau `client/arena/InfluenceGauge`, `ArenaScoring`, `GimmickFx` (capture calculée chez le client) | `+N` volants, barre de capture | UiShot 3 tailles |
| 10 | Socles 50/50 + 5 objets + 3 effets | `ArenaPickups`, `ArenaBonuses`, nouveaux `ArenaItemParts`, `arena/item/*`, `arena/entity/*` | grenade, fumigène, fiole de foudre, perle de saut, totem ; invisibilité, vampirisme, peau de fer | GameTest 1 000 tirages ; GameTest par objet ; UiShot |

---

## C. Architecture commune

### C.1 Règles d'extension héritées (inchangées)

- Une classe « parts » par fonctionnalité, appelée depuis `ArenaRegistries` (serveur) et `ArenaClientParts` (client). Ce chantier ajoute **une seule** classe parts nouvelle, `arena/ArenaItemParts` (objets et projectiles du point 10), et son pendant client `client/arena/parts/ItemClientParts`. Chacune ne coûte qu'**une ligne** dans `ArenaRegistries` et dans `ArenaClientParts`.
- Règles de dégâts : `ArenaDamageRules.addCancel` / `addScale`, jamais d'édition d'`ArenaCombat`.
- Tout modificateur d'attribut posé par ce chantier a un identifiant `interregne:arene_…`, que `ArenaSessions.removeArenaModifiers` retire à la mort, à la sortie et après un crash.
- Les effets maintenus (immunité, bénédiction) sont **réappliqués chaque seconde** tant qu'ils valent : mort et réapparition font `removeAllEffects`.
- Les entités nouvelles (projectiles, nuage de fumée) ne sont **jamais sauvées** (`shouldBeSaved` faux).
- Les textes : clés `fr_fr.json` et `en_us.json` écrites par une seule tâche (T11, §H). Entre-temps, `translatableWithFallback(clé, texte français)`.
- Les sons nouveaux : événements `arene.*` dans `sounds.json`, chacun avec son sous-titre (`ArenaSoundsSubtitleTest` le vérifie), pointant vers des sons du jeu de base. Liste en C.4.

### C.2 Réseau (deux changements, une seule tâche)

- **Révision : `ArenaStatePayload` ne change pas.** Il n'est envoyé qu'à chaque changement, jamais pendant une capture : une barre portée par lui resterait figée, et ajouter un champ au record casserait 7 appelants (`AirdropShots`, `BatShots`, `CommonShots`, `HudShots`, `ObjectiveShots`, `PickupShots`, `SafeZoneShots`). La progression de capture est **calculée chez le client** à partir de ce qu'il reçoit déjà : `ArenaGimmickPayload.objectives` (envoyé à chaque changement **et au plus une fois par seconde pendant une capture**) porte `pos`, `progress`, `contested` et `holderName` ; le détail de chaque colline porte `rayon` (`ArenaObjectives`, l. 1097). Le joueur capture si sa position est dans le rayon d'une colline non contestée que son camp ne tient pas encore (`ObjectiveHud.ownSide`). Entre deux paquets, la barre est lissée et extrapolée à partir des deux dernières valeurs (même principe qu'`ObjectiveHud.smooth`). Aucun changement réseau, aucun changement d'`ArenaObjectives`.
- **Gains d'Influence : rien de nouveau à enregistrer.** On réutilise `ArenaFxPayload` (canal `influence`, sorte = `kill` | `prime` | `serie` | `objectif`, `force` = montant), envoyé au seul joueur payé, depuis `ArenaScoring` : au kill (sorte tirée de `Result` : `shutdown` → `prime`, `inStreak()` → `serie`, sinon `kill`) et à l'objectif (`objectif`). `GimmickFx.handle` aiguille le canal `influence` vers `InfluenceGauge`. Les montants ne changent pas (décision réservée) : on **montre** ce qui est déjà payé, rien de plus.

### C.3 Configuration (`Config`, section `arena`, écrite en une fois par T1)

| Clé | Défaut | Point |
|---|---|---|
| `piege.dartDamage` | 8 | 3 (fléchettes, par volée, Piège seul) |
| `piege.gasDamage` | 2 | 3 (toutes les 10 ticks dans le nuage) |
| `piege.gasPoisonLevel` | 1 | 3 (Poison II, 4 s, renouvelé) |
| `piege.springCeilingDamage` | 10 | 3 (choc contre le plafond, ou à l'atterrissage, voir §J) |
| `piege.pressPeriodTicks` | 120 | 4 (cadence d'une presse, 6 s comme l'horloge d'origine) |
| `piege.pressOffsetTicks` | 20 | 4 (décalage entre deux presses) |
| `piege.overloadImmunitySeconds` | 15 | 5 |
| `piege.surgeAutoFireTicks` | 40 | 6 (un piège toutes les 2 s) |
| `piege.arcDamage` | 6 | 6 |
| `piege.surgeMotorRpm` | 256 | 6 (plafond Create) |
| `abysses.currentSpeed` | 1,5 | 7 (bloc/tick visé, voir §D.7) |
| `abysses.currentRadius` | 2,5 | 7 |
| `abysses.vortexWeightedFactor` | 0,45 | 8 (part de l'aspiration subie lesté) |
| `abysses.vortexDashFactor` | 0,6 | 8 |
| `jungle.blessingKnockback` | 1,5 | 2 |
| `pickups.itemShare` | 0,5 | 10 (part des tirages « objet ou effet ») |
| `piege.strobeTicks` | 5 | 6 (bascule des lampes : 2 éclairs/s, sous le seuil de 3) |
| `abysses.vortexPull` | 0,22 | 8 (remplace `vortexStrength`, voir ci-dessous) |
| `bonuses.invisibilitySeconds` | 8 | 10 |
| `bonuses.vampirismSeconds` | 15 | 10 |
| `bonuses.vampirismShare` | 0,3 | 10 (part des dégâts rendue en soin) |
| `bonuses.ironSkinSeconds` | 12 | 10 |

**Règle (révision) : on ne change jamais le défaut d'une clé existante.** NeoForge garde la valeur déjà écrite dans un `interregne-server.toml` existant (`mod/run/client/config` et `mod/run/gametest/config` contiennent `vortexStrength = 0.08`) : un défaut relevé n'aurait aucun effet chez Duncan, en RouteShot ni en GameTest. Une valeur qui change prend donc une **clé nouvelle** : `abysses.vortexPull` (0,22) remplace `abysses.vortexStrength`, retirée par T1 avec la ligne qui la lit dans `AbyssesGimmick`. Les valeurs propres à une arène vont dans son JSON (versionné et relu à chaque import) : `rayonMaelstrom` passe à 50 **dans `abysses.json`** (T8), pas dans le code. Les fichiers `interregne-server.toml` versionnés (`mod/env/config`, `launcher/serveur/config`) n'ont pas de section `arena` : rien à y changer. Les périodes et durées d'événements gardent leurs clés et leurs défauts.

### C.4 Sons nouveaux (tous des sons du jeu de base, avec sous-titres)

`arene.presse.monte` (piston rentrant), `arene.presse.frappe` (enclume, grave), `arene.piege.alarme` (cloche de note « bit », boucle de 1 s), `arene.piege.arc` (étincelle de foudre, aiguë), `arene.noyau.surcharge` (balise activée + tonnerre), `arene.feu.forge_ardente` (cœur de feu), `arene.jungle.benediction` (carillon d'améthyste), `arene.abysses.maelstrom_grondement` (grondement de warden, très grave), `arene.influence.gain` (orbe d'expérience, tonalité selon le montant), `arene.objet.grenade`, `arene.objet.fumigene`, `arene.objet.foudre`, `arene.objet.perle`, `arene.objet.totem`.

---

## D. Point par point

### D.1 Feu : la Forge donne aussi l'immunité à la lave et au feu

**En jeu.** La capture de la Forge donne au camp présent, pour 25 s (`MOLTEN_SECONDS`, déjà là) : la Lame en fusion (inchangée) **et** la *Forge ardente*. Avec elle : aucun dégât de lave, de feu ni de sol brûlant, pas de rebond, on **marche sur la lave** (rivières, fosses, lac montant de l'Éruption), les bombes de l'Éruption ne blessent plus et n'enflamment plus, mais leur impact **pousse toujours**. Visuel : aura de braises autour du joueur (particules `small_flame` + `lava`, visibles de loin via `forced`), et sous ses pieds la lave « fume » (`large_smoke` + `campfire_signal_smoke` à chaque pas sur la lave). Le HUD montre l'effet dans la liste des bonus : cette liste vient d'`ArenaHud.State.bonuses` (fournisseurs), pas des `MobEffect` actifs, donc `FeuParts` inscrit un **fournisseur `ArenaHud`** qui ajoute « Forge ardente » et son temps restant pour un joueur `isMolten`, et `giveMolten` / la fin de l'effet appellent `ArenaHud.push` (révision). La marche sur la lave ne vaut que sur les **blocs source** (le moteur ne donne une surface qu'à une lave de niveau 0) : les 88 blocs de lave qui coule (cascades) avalent toujours, mais l'immunité tient. C'est accepté et écrit dans la doc.

**Code.**
- `FeuParts` : enregistre le `MobEffect` `interregne:forge_ardente` (bénéfique, couleur orange, icône pixel art 18×18 dans `textures/mob_effect/forge_ardente.png`). Il sert de drapeau partagé client/serveur : les effets sont synchronisés vers le client du joueur, et c'est ce que lit le mixin.
- `FeuGimmick.giveMolten` : pose aussi l'effet, sans particules vanilla ; `moltenTick` le réapplique chaque seconde tant que `isMolten` (la réapparition l'efface) et retire le feu (`clearFire`). **Révision : la durée posée est toujours le temps restant de `isMolten`** (tick de fin − tick courant), jamais 25 s fixes : sinon l'effet survivrait à la Forge, le mixin (qui lit l'effet) ferait marcher sur la lave un joueur que l'annulation (qui lit `isMolten`) ne protège plus. À la fin de `isMolten`, l'effet est retiré explicitement.
- `FeuGimmick.tick` : `touchesLava` puis `bounce` seulement si **pas** `isMolten` ; sinon, fumée sous les pieds toutes les 4 ticks.
- Règle d'annulation (`ArenaDamageRules.addCancel`, dans `FeuParts`) : dégâts `IS_FIRE` (tag : lave, feu, en feu, magma) annulés pour un joueur `isMolten`.
- `FeuGimmick.impact` : pour un joueur `isMolten`, on garde la poussée, mais ni `hurt` ni `igniteForSeconds`.
- Mixin `ArenaLavaWalkMixin` (commun, `interregne.mixins.json`) : `@Inject` en tête de `LivingEntity#canStandOnFluid(FluidState)`, qui renvoie vrai si le fluide est de la lave et que l'entité a `forge_ardente`. Le client (prédiction du mouvement) et le serveur (contrôle du mouvement) voient le même effet : pas de saccade.
- À la fin de l'effet, le joueur posé sur la lave y retombe. Pour qu'il ne meure pas bêtement, le rebond reprend (comportement normal du Feu).

**Risques.** (a) Le mixin touche une méthode appelée pour toutes les entités vivantes : test d'effet en premier, coût négligeable. (b) Retour du rebond à la fin de l'effet : voulu, mais annoncé 3 s avant par la barre d'action (« La forge refroidit : 3 s »). (c) `mortSous` du Feu est à 48, sous le lac : marcher dessus ne change rien.

**GameTests (dans `ArenaFeuTests`).** `theForgeMakesItsCampImmuneToLava` : un joueur `giveMolten` dans de la lave posée par le test ne perd aucun PV sur 60 ticks, n'est pas projeté, n'est pas en feu, et `canStandOnFluid(lave)` renvoie vrai ; le même joueur sans l'effet est projeté. `aBombPushesButSparesTheForgeCamp` : impact à 1 bloc de deux joueurs, l'un sous la Forge (PV intacts, vitesse horizontale > 0,3), l'autre non (PV en baisse). Le test existant `theForgeGivesTheMoltenBladeAndTheChimneyLifts` vérifie aussi que l'effet est posé.

### D.2 Jungle : la Bénédiction du Fromager

**En jeu.** Le porteur de la relique n'a plus aucune punition. Il **garde sa paravoile** et l'Orage ne le vise plus en priorité (il est frappé comme n'importe qui s'il est le plus haut). Il reçoit la *Bénédiction du Fromager* tant qu'il porte la relique :
- vitesse +25 % et saut +1 (modificateurs `interregne:arene_relique_vitesse`, `interregne:arene_relique_saut`, plus `arene_relique_chute` pour ne pas mourir de ses propres sauts, comme le Bond) ;
- paravoile **sans jauge** : la jauge reste pleine (dégâts de l'objet remis à 0 à chaque tick serveur, pour toutes les paravoiles du joueur, mains, sac et dos) ;
- Régénération I (réappliquée chaque seconde, 3 s, particules masquées) ;
- recul donné ×1,5 (`jungle.blessingKnockback`) ;
- grappin sans recharge : à chaque tick, `if (getCooldowns().isOnCooldown(grappin)) removeCooldown(grappin)` (révision : `removeCooldown` envoie un paquet à chaque appel, on teste d'abord) ; l'objet est lu dans `gimmick.grappin` (défaut `donjon:grappin`).

Il reste visible de partout : aura dorée (déjà là), et la flèche de bord d'écran d'`ObjectiveHud.Arrows` pour l'objectif porté (déjà là, à vérifier en capture). Influence inchangée à chaque tenue de 30 s. Un carillon et un mot dans la barre d'action à la prise (« Bénédiction du Fromager »).

**Code (`JungleGimmick`, `JungleParts`).**
- Retirer `hold.add(carrier)`. `holdShut` / `release` restent pour l'étourdissement de l'éclair (règle de l'Orage, inchangée pour les non-porteurs). **Révision : le porteur béni est exclu explicitement** à trois endroits : il n'entre pas dans `stunned` quand l'éclair le frappe, `strike` n'appelle pas `holdShut` sur lui (l. 314), et la construction de `hold` (l. 212-229, qui inclut `stunned.keySet()`) le saute. Sinon `holdShut` mettrait sa jauge au maximum pendant que `bless` la remet à 0 le même tick, et `release` restaurerait ensuite une valeur prise au mauvais moment. Un joueur déjà étourdi qui ramasse la relique est retiré de `stunned` sans `release` (la bénédiction remet sa jauge à 0).
- `target(fighters, carrier, …)` : appelé avec `carrier = null`. La constante `CARRIER_PRIORITY` et sa branche disparaissent.
- Nouveau `bless(player, layout)` / `unbless(player)` dans `tick` : comparaison avec le porteur courant (`ArenaObjectives.carrier(relic)`) ; un ancien porteur perd tout le même tick. `forget` (mort, sortie) appelle `unbless`.
- Recul : écouteur `LivingKnockBackEvent` dans `JungleParts`. L'auteur est lu sur `victim.getLastDamageSource()` (le recul suit le coup dans le même tick) via `ArenaCombat.author` ; si c'est le porteur béni, `setStrength(×1,5)`. Garde : arène Jungle ouverte, victime en partie.

**Risques.** (a) `getLastDamageSource` peut être celui d'un coup précédent si le recul vient d'ailleurs (poussée d'un piège) : on vérifie aussi `victim.getLastHurtByMobTimestamp() == victim.tickCount`. (b) La jauge est lue côté client depuis les dégâts de l'objet synchronisés : remis à 0 chaque tick, elle reste pleine à l'écran ; un léger tremblement est possible au pire, sans effet de jeu. (c) Le joueur non porteur frappé par l'éclair garde l'étourdissement (règle de l'Orage, hors retour).

**GameTests (`ArenaJungleTests`).** `theRelicCarrierCannotGlideAndIsStruckFirst` est **remplacé** par `theRelicCarrierIsBlessedNotPunished`. Avec un layout de test dont `paravoile` = `minecraft:elytra` et `grappin` = `minecraft:ender_pearl` (objets de remplacement à durabilité ou à recharge), on vérifie : la jauge reste à 0 dégât sur 40 ticks même avec des dégâts injectés, les modificateurs de vitesse et de saut sont présents, Régénération est active, la recharge de l'objet grappin est retirée, et `target` choisit le plus haut même quand le porteur est 2e. Puis le porteur meurt ou lâche la relique : tout est retiré le tick suivant. `theBlessedCarrierHitsHarder` : recul mesuré (vitesse de la victime) ≥ 1,4× celui d'un coup témoin.

### D.3 Piège : des pièges plus mortels

**En jeu.** Fléchettes 4 → **8** par volée (3 volées : 24 en tout si l'on reste dedans). Le gaz empoisonne (Poison II, 4 s) **et** blesse (2 toutes les 10 ticks, soit 16 sur les 4 s du piège), en plus de la lenteur et de la nausée. Le Poison vanilla ne tue pas : ce sont les dégâts directs qui peuvent tuer, et ils sont crédités au tireur. Le ressort projette et **écrase contre le plafond** : un joueur projeté dont la tête touche un bloc solide en montant prend 10 de choc (épargne le camp du tireur, comme les pièges à dégâts directs ; la projection, elle, prend toujours tout le monde). La trappe reste mortelle.

**Code.**
- `ArenaTraps` reçoit un **crochet de valeurs par arène** : `ArenaTraps.setTuning(String gimmickType, Tuning)`, où `Tuning` donne `damage(Type, défaut)`, `gasDamage`, `gasPoison`, `ceilingDamage`. `PiegeParts` inscrit celui du Piège, qui lit `Config.arena.piege.*`. Le défaut (aucune inscription) garde les valeurs actuelles : les Portes ne changent pas. Priorité : `degats` du JSON s'il est écrit, sinon le réglage, sinon le défaut du type.
- Gaz : dans `effect(GAZ)`, ajout du Poison et d'un `hurt(level, run, victim, gasDamage)` toutes les 10 ticks.
- Ressort : `launch` mémorise les joueurs projetés (`Running.launched`, UUID → y du tick précédent) pendant 30 ticks. À chaque tick d'effet : si le joueur montait (Δy > 0,15 au tick précédent), ne monte plus (Δy ≤ 0,02) et qu'un bloc à collision est juste au-dessus de sa tête, alors choc une seule fois, `hurt` crédité, particules `crit` + son d'enclume. L'`effectTicks` du ressort passe de 10 à 30 pour couvrir la montée.

**Révision : le vrai ressort n'a pas de plafond.** Dans `piege.nbt`, le plafond du labo (y = 93 dans x 20..30, z -4..4) est percé d'un trou 3×3 juste au-dessus du ressort (x 24..26, z -1..1), vide de y = 87 à 105. Le choc au plafond reste codé (générique, il servira dès qu'un plafond existe), mais **dans le build actuel, le ressort blesse à l'atterrissage** : un joueur projeté par le ressort du Piège, quand il retouche le sol dans les 60 ticks, prend `springCeilingDamage` (10) d'un coup, crédité au tireur, avec le même son et les mêmes particules. Ce sont des dégâts calculés par notre code à l'atterrissage, pas les dégâts de chute vanilla ; un joueur qui atterrit dans l'eau ou sous l'effet du Bond les prend quand même (la projection est voulue). La fenêtre d'effet du ressort passe à 60 ticks. Fermer le puits pour obtenir le vrai écrasement toucherait le build : c'est la question 8 pour Duncan, rien n'est changé d'ici là.

**Risques.** Le mouvement du joueur fait foi côté client, et la position serveur arrive par paquets : la détection géométrique (positions successives + bloc au-dessus) évite de dépendre de `verticalCollision` côté serveur. Un tick de position manqué reste possible, mais la fenêtre de 30 ticks laisse la marge.

**GameTests (`ArenaTrapTests`, layout de test avec `gimmick.type = piege`).** `piegeDartsHitForEight` : une volée retire 8 PV (armure retirée). `piegeGasPoisonsAndHurts` : Poison présent et PV en baisse après 20 ticks. `theSpringCrushesAgainstTheCeiling` : plafond posé 3 blocs au-dessus du ressort, PV −10, crédit au tireur. `theSpringHurtsOnLanding` : sans plafond, PV −10 à l'atterrissage, une seule fois. Révision : le joueur simulé (`makeMockServerPlayerInLevel`) ne bouge pas seul avec sa vitesse ; ces deux tests appellent eux-mêmes `player.move(MoverType.SELF, player.getDeltaMovement())` et appliquent la gravité à chaque tick, sinon ils ne prouvent rien. Garde de non-régression : `portesKeepTheirTrapValues` (même volée dans un layout `portes` : 4).

### D.4 Piège : les presses reviennent

**Ce que dit le build.** Dans le générateur d'origine (`piege.py`, §4c), chaque couloir (nord et sud, x de -2 à 1, tapis Create à `SOL` = y 86) a 3 marteaux en `u` = 19, 24 et 31. Chacun est un caisson de laiton de 4 de large × 2 de profondeur. L'horloge en blocs de commande les faisait descendre en remplissant de laiton les couches `SOL+3`, puis `SOL+2`, puis `SOL+1`, sur un cycle de 120 ticks, décalé de 20 ticks d'un marteau à l'autre ; la remontée se faisait couche par couche (+20, +30, +40 ticks). **Révision, relevé de `piege.nbt`** (origine (-52,68,-52)) : tapis à y = 86 (`SOL`) de z = -34 à -17 au nord et de 16 à 33 au sud ; le **dessous de la tête au repos est à y = 90** (`SOL+4`), le laiton occupe 90, 91 et 92 aux z -33/-32, -26/-25, -21/-20 (et 19/20, 24/25, 31/32 au sud) ; seules les couches **87 à 89** sont libres, soit **3 blocs** (c'est aussi le volume `marteaux_*` de `piege.json`, y 87..89). La première version de ce document se trompait (repos à `SOL+5`, 4 blocs libres) : corrigé partout ci-dessous.

**En jeu.** Les 6 presses tombent **en continu toute la partie**, en cadence, décalées. Une frappe se joue ainsi :
- 20 ticks avant : son de piston qui monte (`arene.presse.monte`), et une ombre au sol sous la tête (`ArenaFxPayload` canal `piege_labo`, sorte `ombre`, un rectangle sombre dessiné au sol par `PiegeFx`, qui grossit) ;
- descente de y = 89 à y = 87 (`SOL+3` à `SOL+1`) en 6 ticks (une couche toutes les 2 ticks) ;
- coup : `arene.presse.frappe`, particules d'explosion et de fumée ;
- remontée couche par couche en 30 ticks.

Un joueur dont le corps est dans la colonne au moment où la tête atteint sa hauteur **meurt**. Le kill va au dernier frappeur (règle des 10 s d'`ArenaKillCredit`, déjà là), sinon c'est une mort sans auteur. Les tapis continuent de porter vers l'extérieur : on traverse en rythme.

**Code : nouveau `arena/gimmick/PiegePresses`** (un seul fichier, appelé par `PiegeGimmick.tick`, `onOpen` et `onClose`).
- Données : `gimmick.presses` dans `piege.json`, écrit par le générateur. Chaque presse a `id`, `couloir`, `de`/`a` (emprise x-z de la tête), `repos` (y du dessous de la tête au repos : 90), `bas` (y le plus bas atteint : 87), `decalage` (ticks). Validation dans `PiegeGimmick.validate`.
- État : une horloge par arène (tick du gimmick), une phase par presse calculée par `phase(t, période, décalage)`. Cette fonction **pure** est testée en JUnit (`PiegePressesTest`).
- Blocs : pose de `create:brass_casing` (identifiant lu, repli `minecraft:copper_block` si Create est absent, avec une erreur au journal) avec `UPDATE_CLIENTS`. Toute case changée est notée et remise à l'air dans `onClose`, `onOpen` et à la fermeture du serveur (`ServerStoppingEvent`, crochet existant). Aucune pose hors des emprises déclarées.
- Mise à mort : à chaque tick de descente, pour chaque joueur de `ArenaTargets.fighters` dont la boîte croise la couche posée, `hurt` avec le **type de dégâts `interregne:arene_presse`** (data pack `data/interregne/damage_type/arene_presse.json`, tags `bypasses_invulnerability`, `bypasses_armor`, `bypasses_shield`, `no_knockback`). On contourne la protection d'apparition : être écrasé tue toujours. Montant `Float.MAX_VALUE / 2`. `ArenaCombat.author` ne trouve pas d'auteur, et `ArenaDeath.die` applique la règle du dernier frappeur.
- Le totem de dernière chance (point 10) sauve : le joueur est alors replacé à son **point d'apparition** (révision : pas à `LAST_GROUND`, qui est privé et, sous une presse, vaut le tapis de la colonne écrasée, §J).
- Les morts et les joueurs en zone sûre ne sont jamais touchés (filtre `fighters`).
- **Révision, joueur épargné dans la colonne** (immunité de Surcharge, ou tout joueur que la règle épargne) : la presse **ne pose pas** la couche qui croiserait sa boîte. La tête s'arrête au-dessus de lui pour ce coup (son de piston bloqué, étincelles), les ennemis présents dans la même colonne meurent quand même (la mise à mort ne dépend pas de la pose), et la remontée se fait normalement. Jamais de joueur muré dans le laiton.
- Pendant la Surtension, la période passe à `pressPeriodTicks / 2`. L'horloge est recalée pour qu'aucune presse ne saute un coup en cours.

**Consoles réaffectées.** Les pièges `marteaux_nord` et `marteaux_sud` gardent leurs consoles et leur type `marteaux` dans le JSON. Dans `ArenaTraps`, le type `MARTEAUX` délègue son effet à un **gestionnaire inscrit par arène** (`ArenaTraps.setHammerHandler(type, handler)`, même mécanique que `setTuning`) : pour le Piège, `PiegePresses.slam(couloir, tireur)` fait tomber les 3 têtes du couloir tout de suite (signal habituel d'1 s, puis descente), et chaque joueur écrasé reçoit d'abord `ArenaKillCredit.hit(victime, tireur)` s'il est ennemi. Une presse déjà en train de frapper finit son coup. Sans gestionnaire, l'effet actuel (segments abstraits) reste, ce qui ne sert qu'aux tests.

**Générateur et build.** `arene_pvp_piege.py` écrit `gimmick.presses` (emprises calculées depuis `MARTEAUX`, comme `piege.py`) et vérifie que les cases de `bas` (87) à `repos - 1` (89) sont libres, que `repos` (90) est du laiton sur toute l'emprise, et que `SOL` (86) est un `create:belt`. Le `.nbt` n'a besoin d'aucun bloc de plus pour les presses. Le générateur se relance de toute façon pour les dalles à arcs du point 6.

**Script de vérification `atelier/scripts/verif_presses_piege.py`** (nbtlib, lit `structure/arene/piege.nbt` et `arene/piege.json`) : pour chaque presse, la tête au repos existe (laiton sur toute l'emprise à `repos`), la colonne `bas..repos-1` est de l'air, **chaque case sous l'emprise à `SOL` est un tapis Create**, l'emprise est dans le volume de son couloir, et les 6 décalages sont distincts. Sortie : une ligne `OK`/`PROBLÈME` par presse, code de retour non nul s'il y a un problème.

**GameTests (`ArenaPiegeTests`).** `aPlayerCrushedUnderAPressDies` : presse de test dans un layout `piege` (emprise 2×2, sol de pierre), un joueur dessous, un frappeur ennemi qui l'a touché 2 s avant. Après la descente, le joueur est mort (`ArenaDeath.isDead`) et le kill est crédité au frappeur. Un second joueur à côté de l'emprise est intact. `aPressSparesTheShelteredAndTheDead`. `pressBlocksAreGivenBackOnClose` : `onClose` en pleine descente, aucune case de laiton ne reste sous `repos`. `aPressStopsAboveASparedPlayer` (révision) : joueur sous immunité dans la colonne, aucune case posée qui croise sa boîte, PV intacts, pas d'étouffement sur 40 ticks. `theHammerConsoleSlamsTheCorridor` : tirer la console donne la mort et le crédit au tireur. JUnit `PiegePressesTest` : phases, décalages, double cadence.

### D.5 Piège : la Surcharge du Noyau

**En jeu.** La clé du scientifique disparaît. À la capture du Noyau :
- annonce « SURCHARGE DU NOYAU » à toute l'arène, `arene.noyau.surcharge`, éclair bleu au-dessus du Noyau, secousse de caméra (`ArenaShakePayload`, déjà là) ;
- **tous les pièges du labo se déclenchent d'un coup** (les 6, le signal d'1 s compris), **contre le camp adverse** ;
- le camp qui capture est **insensible aux pièges pendant 15 s** : pièges à console, presses, arcs de la Surtension, et ressort compris (il n'est pas projeté). Révision : l'immunité va à **tout le camp** présent dans l'arène (même colonie que le capteur, comme la règle `spared`), pas seulement aux joueurs dans le cercle ;
- **la trappe s'ouvre aussi sous le Noyau, mais une plateforme reste sous le cercle de capture** : les cases du plancher dont le centre est à moins de `rayon + 0,5` (4,5 blocs) du centre de la zone ne s'ouvrent pas. Cela correspond, dans le build, au cœur en lanterne de mer, à la grille et au bord de cuivre (rayons 1,5, 4,6 et 5,6). Le capteur, sur le cercle, ne tombe pas ; tout ennemi autour, si.
- Un allié du capteur qui se tient **hors** du cercle sur le plancher ne doit pas mourir de la Surcharge de son propre camp. S'il passe sous `y = plancher - 1` pendant la Surcharge, il est **replacé sur la plateforme** (téléportation, chute amortie, particules). Seul cas où il bouge.
- Quand le Noyau est sur un emplacement secondaire (`[-5,87,24]`, `[-18,87,17]`), tout se déclenche pareil, et la trappe s'ouvre en entier : personne ne capture dessus, les alliés y sont replacés sur le bord de la salle (sortie la plus proche hors du plancher, calculée une fois à l'ouverture).

**Texte au-dessus de la barre de capture.** `ObjectiveHud` affiche, au-dessus de la ligne d'un objectif **pas encore pris** (et tant que le joueur n'est pas en train de le capturer), une ligne courte et grise venue de la clé `interregne.arena.objective.<id>.effect`, si elle existe. Aucun changement réseau : l'identifiant de l'objectif est déjà envoyé. Textes : Noyau « Surcharge : tous les pièges contre l'ennemi », Forge « Lame en fusion et marche sur la lave », Relique « Bénédiction : vitesse, plané infini, régénération ». Pas de texte pour les autres arènes (hors périmètre ; une clé absente n'affiche rien).

**Code.**
- `PiegeGimmick.onCapture` : remplace `giveKey` par `overload(level, arena, layout, objective, where, winners)`.
- `ArenaTraps` : `fire(…)` gagne une surcharge `fire(level, arena, trap, puller, ignoreCooldown, FireOptions)` où `FireOptions` = `Set<UUID> spared` (le camp épargné, valable aussi pour la trappe et le ressort), `@Nullable Predicate<BlockPos> keepFloor` (la plateforme) et `@Nullable Consumer<ServerPlayer> rescue`. `enemy(run, victim)` tient compte de `spared` et de la **table d'immunité** `ArenaTraps.IMMUNE` (UUID → tick de fin), remplie par `grantTrapImmunity(player, ticks)`. `launch` et `openFloor` passent aussi par ces gardes. La clé (`KEYS`, `grantKey`, `hasKey`) est supprimée, ainsi que la sous-commande `cle` ; elle est remplacée par `/arene dev gimmick surcharge`.
- Crédit des kills (révision) : `Running` n'a qu'un `puller` par piège, et `credit()` / `hurt()` le lisent ; le crédit « au plus proche de chaque victime » demanderait de changer cette structure pour rien. Chaque piège tiré par la Surcharge a pour tireur **le capteur le plus proche du centre du volume de ce piège**. La règle des 10 s d'`ArenaKillCredit` fait le reste.
- Pièges déjà en cours (révision) : `fire` renvoie `BUSY` pour un piège qui tourne (auto-tir de Surtension sans tireur, tir ennemi), qui garderait alors son ancien tireur et frapperait tout le monde. `FireOptions` gagne `force` : la Surcharge **arrête** le passage en cours (même remise en ordre que la fin normale : plancher refermé, blocs rendus) puis tire le piège avec ses propres options. Seule la Surcharge utilise `force`.
- `PiegePresses` et les arcs (point 6) consultent `ArenaTraps.trapImmune(player)`.
- `ObjectiveHud` : la ligne d'effet (hauteur d'une ligne de police, comprise dans le calcul de `cover` pour que marqueurs et flèches l'évitent).

**Risques.** (a) Tirer les 6 pièges d'un coup déclenche aussi les 2 coups de presse forcés, soit beaucoup de blocs posés en un tick : 2 × 3 têtes × 8 cases, c'est négligeable. (b) Un ennemi déjà dans la zone de capture empêche la capture (zone contestée) : la plateforme n'abrite donc que le camp du capteur. (c) La trappe de la Surcharge et la trappe à console partagent la même clé `RUNNING` : avec `force`, la Surcharge referme la trappe en cours et la rouvre aussitôt avec la plateforme (révision : plus d'attente).

**GameTests (`ArenaPiegeTests`).** `scientistKeyNoRecharge` est **supprimé**. `noyauOverloadKeepsTheCapturerUp` (la preuve demandée par la fiche) : plancher de test 9×9 au-dessus du vide, cercle de rayon 2, capteur au centre, ennemi à 3,5 blocs, allié du capteur à 3,5 blocs de l'autre côté. Après `overload`, le capteur est encore sur un bloc (y inchangé à 0,1 près, sur 40 ticks), l'ennemi est sous le plancher, et l'allié est replacé sur la plateforme. `overloadFiresEveryTrapAtTheEnemy` : les 6 pièges `running`, le camp du capteur intact, un ennemi dans le volume des fléchettes touché. `overloadImmunityLastsFifteenSeconds` : un piège tiré par un ennemi au tick 200 ne blesse pas le capteur ; au tick 320, si. Non-régression : `noyauTrapdoorOpensUnderTheCore` (trappe à console : tout le plancher s'ouvre, pas de plateforme).

### D.6 Piège : la Surtension refaite

**En jeu (15 s, préavis 5 s inchangés).**
- Presses à **double cadence** (point 4).
- Tapis : moteurs créatifs des 2 couloirs à **256 tr/min** (Create plafonne, voir A.2), plus une poussée Java de 0,12 bloc/tick dans le sens du tapis pour tout joueur posé sur un `create:belt` des couloirs. Retour à 96 tr/min à la fin.
- **Pièges qui se déclenchent seuls**, à tour de rôle, un toutes les 2 s (`surgeAutoFireTicks`), dans un ordre mélangé à chaque Surtension. C'est un tir ordinaire, signal rouge d'1 s compris, sans tireur (`puller = null` : touche tout le monde, ne crédite personne, la règle des 10 s fait le reste). Un piège déjà en train de tourner est sauté. Les consoles restent utilisables avec la recharge de 2 s (déjà là).
- **Arcs électriques** : 2 dalles marquées au hasard toutes les 30 ticks. Révision : les dalles ne sont **jamais sur les tapis** (le sol des couloirs, x -2..1 à y 86, est entièrement en `create:belt` ; remplacer un bloc casserait la chaîne du tapis), seulement dans les ailes et la grande salle. Préavis 1 s (étincelles sur la dalle, grésillement aigu, la dalle s'allume côté client), puis l'arc : ligne de particules `electric_spark` + `end_rod` de la tige au plafond à la dalle, éclat blanc, `arene.piege.arc`, **6 dégâts** à tout joueur dont les pieds sont à moins de 1,2 bloc du centre de la dalle (au-dessus d'elle). Sans auteur, et jamais un joueur sous immunité de Surcharge.
- **Lampes stroboscopiques** : toutes les lampes `gimmick.lampes` basculent **ensemble** toutes les `piege.strobeTicks` = 5 ticks (au lieu d'un tiers au hasard). Révision : basculer toutes les 3 ticks donnait 3,3 éclairs/s, au-dessus du seuil de 3 éclairs/s des recommandations sur la photosensibilité ; à 5 ticks, c'est 2 éclairs/s. Cela réduit aussi les recalculs de lumière des 32 lampes (un tous les 5 ticks au lieu de 3).
- **Écran qui grésille** (client, `PiegeFx`) : pendant la phase active, voile de lignes horizontales qui défilent, quelques pixels de bruit, teinte cyan à 12 % d'opacité, petits sauts d'image (décalage de 1 px) toutes les 0,5 à 1,5 s. Rien ne couvre le viseur ni le HUD d'arène : le voile est dessiné **sous** `GimmickHudLayer`.
- **Alarme continue** : `arene.piege.alarme` jouée chez chaque joueur toutes les 20 ticks, à volume constant.

**Code.**
- `PiegeGimmick` : `startSurge` / `endSurge` / `tick` gagnent ces éléments. Ordre des auto-tirs : `List<Trap>` mélangée avec `level.random`.
- Données nouvelles dans `piege.json` (écrites par le générateur) : `gimmick.dallesArc` (10 positions au sol, dans les ailes, les couloirs et la grande salle, jamais dans une zone sûre ni sur la trappe) et `gimmick.moteurs` (positions des 2 moteurs des tapis).
- Générateur : chaque dalle à arc = un bloc de sol `minecraft:waxed_oxidized_cut_copper` (bleu-vert, lisible), un paratonnerre (`lightning_rod`) au plafond au-dessus. Pas de bloc retiré, sauf le bloc de sol remplacé. `verif_presses_piege.py` contrôle aussi les dalles (sol remplacé, tige au plafond, ligne libre entre les deux).
- Moteurs : Create n'est pas une dépendance de compilation (`localRuntime`). Changement de vitesse **sans son API** : on relit le bloc du moteur, on lit sa sauvegarde (`saveWithFullMetadata`), on y change `ScrollValue`, on retire le bloc puis on le repose avec l'entité rechargée (`BlockEntity.loadStatic`). Create recalcule son réseau cinétique à la pose. À la fin, même opération avec 96 (ou -96, le signe de départ est gardé). Révision : le retour à la vitesse d'origine se fait aussi dans `onClose` et à l'arrêt du serveur (`ServerStoppingEvent`) si une Surtension est en cours, pour ne jamais laisser un moteur à 256 dans la sauvegarde. Si l'entité ne porte pas `ScrollValue` (Create absent ou format changé), on n'y touche pas et on l'écrit une fois au journal : la poussée Java reste.

**Risques.** (a) Remplacer un moteur casse brièvement le réseau : les tapis s'arrêtent un tick, invisible. (b) Si Create change le nom de son champ, le tapis ne s'accélère pas, mais rien ne casse. Le GameTest le détecte quand Create est chargé dans la cible `gametest` (`localRuntime` l'y met normalement ; si ce n'est pas le cas, le test l'écrit et passe la vérification de vitesse, et le rapport le dit). (c) Le stroboscope est désagréable pour les personnes photosensibles : 2 éclairs/s au plus (voir plus haut), jamais plus vite.

**GameTests (`ArenaPiegeTests`).** `surgeFiresTrapsByItself` : Surtension active, sans aucun tir à la console ; en 130 ticks, au moins 3 pièges différents sont passés par `running`. `anArcHurtsOnItsSlab` : dalle de test, joueur dessus, −6 PV après le préavis ; joueur à 3 blocs intact. `surgeDoublesThePressCadence` (phase calculée). `surgeSpeedsTheBelts` : si Create est chargé, la `ScrollValue` du moteur de test vaut 256 pendant la Surtension et revient à 96 après ; un joueur sur un tapis de test reçoit la poussée. Les tests existants `surgeLowersRecharges` et `surgeStillWaitsTwoSeconds` restent.

### D.7 Abysses : des courants qu'on sent

**En jeu.** On entre dans un anneau et on est **emporté** : l'arène se traverse en 3 à 4 s. Traînée de bulles bien visible : colonne de `bubble` + `bubble_column_up` le long du tube, et derrière chaque joueur porté, une traînée dense (6 particules par tick). Côté client (`AbyssesFx`), le tube est rendu par des particules ambiantes : des bulles qui défilent dans le sens du courant, en permanence, visibles à 48 blocs, pour lire le courant avant d'y entrer.

**Code (`AbyssesGimmick`).**
- Rayon de capture du tube : `abysses.currentRadius` = 2,5 (contre 1,6). Il couvre tout l'intérieur des cadres 5×5 : les coins intérieurs sont à 2,12 de l'axe, le cadre lui-même commence à 2,5. Un champ `rayon` par courant dans le JSON peut le remplacer.
- `GRIP` des courants séparé de celui du Maelström : `CURRENT_GRIP = 0,6`.
- Vitesse visée : `abysses.currentSpeed` = 1,5 bloc/tick. Le champ `vitesse` du JSON passe à 1,5. **Calcul** : le frottement de l'eau multiplie la vitesse par 0,8 après chaque tick, d'où un équilibre à `v = 0,8·g·w / (1 − 0,8·(1 − g))`. Avec g = 0,25 et w = 0,7 (aujourd'hui) : v ≈ 0,35 bloc/tick, soit 7 blocs/s et 11 s pour les 80 blocs du courant est. Avec g = 0,6 et w = 1,5 : v ≈ 1,06 bloc/tick, soit 21 blocs/s et **moins de 4 s**.
- Entrée douce : les 3 premiers blocs du tube montent la poigne de 0,2 à 0,6, pour ne pas donner un à-coup brutal.
- Sortie : à la sortie du tube, la vitesse est gardée (le frottement la ramène en 1 s), et l'on ressort projeté.
- ~~3 courants de conduite~~ : **retiré à la révision** (hors périmètre, A.3 et question 3). Les courants restent les 2 du JSON.
- Particules côté client (révision) : `ClientLevel.addParticle` rejette toute particule à plus de 32 blocs de la caméra. Les tubes de bulles utilisent `addAlwaysVisibleParticle`, avec un plafond de **48 particules par tick** pour l'ensemble des tubes (points répartis au hasard le long des axes, densité plus forte près du joueur).

**Script `atelier/scripts/verif_courants_abysses.py`** (nbtlib) : relève dans `structure/arene/abysses.nbt` tous les cadres 5×5 (lanternes de mer aux 4 coins, briques de prismarine au bord, eau dedans) et toutes les conduites (groupes de `create:encased_fan` alignés). Il vérifie que chaque cadre a son centre à moins du rayon du courant d'un axe déclaré, entre ses deux bouts, et que chaque conduite a un courant qui part à moins de 3 blocs de ses ventilateurs. Il vérifie enfin que chaque tube est de l'eau libre de bout en bout (repris de `arene_pvp_abysses.py`). Sortie attendue : « 17 anneaux, 17 couverts », plus une ligne d'information « 3 conduites sans courant (hors périmètre, question 3) » qui ne compte pas comme un problème.

**GameTests (`ArenaAbyssesTests`).** `aCurrentCarriesTheFighterInIt` est **renforcé** : bassin d'eau de test de 30 blocs, joueur au début du tube. Après 30 ticks de `carry` + physique, il a avancé d'au moins 20 blocs (≥ 0,66 bloc/tick moyen), et le test le mesure. `aCurrentTakesTheRingCorners` : joueur à 2,1 de l'axe (coin intérieur d'un cadre), il est porté. Le test `layoutIsValid` vérifie les 2 courants et leur nouveau rayon.

**Risque.** Le joueur simulé des GameTests (`makeMockServerPlayerInLevel`) ne fait pas tourner le déplacement client. On mesure donc soit la vitesse imposée et l'intégration de `travel()` appelée par le test (comme le test actuel), soit un `move` explicite. La vraie sensation reste une capture RouteShot et le test de Duncan.

### D.8 Abysses : un Maelström qui emporte toute l'arène

**En jeu (20 s, préavis 5 s).** Le tourbillon agit sur **toute l'arène** : tout joueur de `ArenaTargets.fighters`, quelle que soit sa distance, est aspiré en spirale vers le Cœur. L'aspiration est forte au bord (on y glisse) et violente près de l'axe. **Lesté**, on résiste en partie (45 % de l'aspiration subie) mais on est quand même attiré ; **en dash**, 60 %. Un joueur qui ne fait rien traverse l'arène vers le centre en 6 à 8 s.

Le spectacle : un gros entonnoir de particules visible de partout, débris qui tournent (particules de blocs de prismarine, d'algues et de sable), son grave continu (`arene.abysses.maelstrom_grondement` toutes les 40 ticks, volume 8, donc audible à 128 blocs), secousse de caméra continue légère, plus forte près de l'axe (`ArenaShakePayload` une fois par seconde, intensité selon la distance). Côté client, `AbyssesFx` dessine l'entonnoir avec des particules **générées chez le client**, par `addAlwaysVisibleParticle` (révision : `addParticle` coupe tout au-delà de 32 blocs de la caméra), 3 bras, **12 points par bras et par tick** (36 au total, contre 120 prévus d'abord), rayon de 40 à 2 blocs, du haut du dôme au Cœur. Aucune charge réseau.

**Code (`AbyssesGimmick.pull`).**
- Plus de coupure par rayon : `radius` ne sert plus qu'au calcul de `closeness = 1 − min(1, distance / rayonMaelstrom)`, et `rayonMaelstrom` passe à 50 **dans `abysses.json`** (qui écrit 25 explicitement ; changer le défaut du code n'y ferait rien). La coupure verticale est remplacée par la boîte de l'arène (`ArenaTargets.fighters` filtre déjà).
- `PULL_EDGE` = 4, `PULL_AXIS` = 9, force lue dans la **nouvelle clé `abysses.vortexPull`** = 0,22 bloc/tick (§C.3 : un défaut relevé sur `vortexStrength` resterait sans effet là où le fichier existe) ; poigne du Maelström `VORTEX_GRIP` = 0,35.
- Résistance : facteur appliqué à la vitesse voulue **et** à la poigne. Lesté = l'attribut `GRAVITY` porte le modificateur `donjon:cape_lestee_lest_gravite` (posé par `donjon` seulement si lesté **et** dans l'eau). **Dash, révision** : la mesure de vitesse prévue d'abord est fausse. Côté serveur en 1.21.1, `deltaMovement` d'un joueur n'est pas sa vraie vitesse (le client fait foi, et `getKnownMovement` n'existe qu'à partir de 1.21.2), et c'est justement la vitesse que `steer()` vient d'imposer (environ 0,88 au bord, jusqu'à 2 près de l'axe, 1,06 dans un courant) : tout le monde aurait été pris pour un dasheur. Le dash est le tourbillon de la cape lestée (mod `donjon`, clic gauche en nage rapide). T8 lit d'abord le jar `donjon` 4.28.0 pour trouver un **marqueur serveur** de ce tourbillon, dans cet ordre : `player.isAutoSpinAttack()` (si `donjon` passe par l'attaque tournoyante vanilla), un modificateur d'attribut ou une donnée attachée, un paquet client→serveur. Si un marqueur existe, il sert. **Sinon, pas de facteur de dash** : seul le lesté résiste, c'est écrit dans la doc et remonté à Duncan (question 9). On n'invente pas de paquet maison. Un joueur à la fois lesté et en dash prend le plus petit facteur.
- La règle « jamais les morts ni les joueurs en zone sûre » reste (`isFighter`).

**Risques.** (a) Une aspiration qui touche toute l'arène vide les cloches et les palais pendant 20 s. C'est voulu (« toute l'arène ») ; les zones sûres restent à l'abri. (b) La secousse de caméra continue peut fatiguer : intensité plafonnée à 0,3 (contre 0,8 pour une explosion). (c) Le Cœur au centre devient la mêlée : la pulsation du Cœur (déjà là) devient plus forte en contexte, sans changement de code.

**GameTests (`ArenaAbyssesTests`).** `theMaelstromPullsEvenTheWeighted` : 3 joueurs à 40 blocs de l'axe (au-delà de l'ancien rayon de 25), dont un avec le modificateur `donjon:cape_lestee_lest_gravite` posé par le test. Après 40 ticks de `pull`, les trois se sont rapprochés de l'axe ; le lesté s'est rapproché **moins** que le libre, mais d'au moins 15 % de sa distance. Révision : le joueur simulé ne bouge pas seul ; le test appelle `player.move(MoverType.SELF, player.getDeltaMovement())` à chaque tick après `pull` (et applique le frottement de l'eau), sinon la distance ne change jamais. Le libre ne doit pas être freiné (facteur 1 mesuré) : c'est le contrôle que la détection du dash ne prend pas l'aspiration pour un dash. `theMaelstromSparesTheDeadAndTheSheltered` : gardé, à adapter (plus de « hors rayon »).

### D.9 L'Influence visible partout : la jauge

**En jeu.** En haut à gauche, à la place de la plaque « +N » actuelle (sous la liste des bonus, même place) : une **jauge d'Influence** compacte (velours violet, étoile d'Influence, chiffre). Sous le chiffre, une fine barre de 2 px :
- **pendant une capture** que fait le joueur (calculée chez le client, §C.2 révisé), la barre se remplit avec la progression, la plaque **tremble** (±1 px, de plus en plus vite), et le chiffre clignote doré ;
- **à chaque gain** (kill, prime, série, objectif) : un « +N » de la couleur de la source (blanc pour un kill, doré pour une prime, orange pour une série, vert pour un objectif) apparaît près du viseur, puis **vole vers la jauge** en 0,8 s (courbe ease-in, rétrécit en approchant). À l'arrivée : éclat (halo blanc qui s'efface en 300 ms), son `arene.influence.gain` (plus aigu pour un gros montant), et le chiffre **défile** de l'ancienne à la nouvelle valeur en 0,6 s ;
- plusieurs gains à la suite : les « +N » partent à 120 ms d'écart, jamais plus de 4 à l'écran (les suivants s'additionnent).

**Règle HUD.** Compact, suit l'échelle GUI (même règle que le HUD PvP : plus petit à partir de l'échelle 3), icône plutôt que texte, aucun chevauchement : `GimmickHudLayer.cover` reçoit le rectangle de la jauge **et** la trajectoire des « +N » n'entre jamais dans la colonne des bonus (départ à droite du viseur, arrivée par la droite de la jauge).

**Code.**
- Nouveau `client/arena/InfluenceGauge` : état client (valeur affichée, valeur cible, liste des « +N » en vol, dernier éclat), `draw(graphics, …)` appelé par `ArenaHudLayer.topLeft` à la place des 4 lignes actuelles, et `onGain(source, amount)` appelé par le gestionnaire du canal `influence` (`GimmickFx`).
- `ArenaHudLayer` : `topLeft` délègue la plaque d'Influence à `InfluenceGauge` (seule édition de ce fichier).
- Serveur : `ArenaScoring.onDeath` et `ArenaScoring.objective` envoient l'`ArenaFxPayload` (C.2) **après** `Influence.add`, seulement si le montant est > 0. Révision : plus de fournisseur `capture` ni de champ dans `ArenaStatePayload` ; `InfluenceGauge.captureProgress()` lit l'état d'objectifs déjà reçu par le client (`ClientArena`), en lecture seule.
- UiShot : nouvelle cible `arene-hud-influence` dans `HudShots` (3 états figés : repos, capture à 60 % en tremblement, deux « +N » en vol et un éclat), et la cible combinée `arene-hud-complet` l'inclut.

**Risques.** La pile du haut à gauche s'allonge avec les bonus (jusqu'à 5 avec les nouveaux effets) : la jauge reste **sous** les bonus. À `854x480@2`, la cible combinée doit montrer 5 bonus + jauge sans toucher le fil des kills : vérifié dans la capture.

### D.10 Socles : une fois sur deux un objet ou un effet

**Règle.** Les socles `cristal_petit`, `cristal_gros` et `bonus_petit` tirent leur contenu **à chaque réapparition** : une fois sur deux (`pickups.itemShare`) des munitions (le cristal de leur taille ; un `bonus_petit` donne alors un petit cristal), une fois sur deux un **objet ou un effet**, tiré à poids égaux parmi les 10 :
- objets : grenade, fumigène, fiole de foudre, perle de saut, totem de dernière chance ;
- effets : invisibilité (8 s), vampirisme (15 s : chaque coup porté soigne 30 % des dégâts faits), peau de fer (12 s : Résistance II, soit −40 %), Hâte et Bond (inchangés).

Les `bonus_gros` (Rage et Bouclier, 3 min) et le socle doré (batte, bannière, rares) **ne changent pas** : décision de Duncan. La couleur du faisceau suit le contenu (munitions : rareté du type ; objet ou effet : « rare », bleu).

**Les objets** (piles de 1, rangés dans une case libre de la barre, jamais en `barre:7` ; inventaire plein = l'objet reste sur le socle, comme le socle doré). Ce sont des objets d'arène, **vidés à la sortie** avec le reste de l'inventaire (`ArenaStash`, rien à ajouter). Révision : **il n'existe pas encore d'onglet créatif d'arène** (aucun `CreativeModeTab` sous `arena/`, ni sur HEAD ni sur `origin/main`). `ArenaItemParts` le crée (`DeferredRegister<CreativeModeTab>`, comme `Commerce.TAB` ou `Crates.TAB`), titre « Arène », icône la grenade, et y met les 5 objets.

**Révision, socles qui doivent rester des munitions.** La Frénésie (`ArenaFrenzy` → `ArenaPickups.refillCrystals`) promet « socles à cristaux pleins » : `refillCrystals` remplit **toujours avec des munitions**, sans tirage (sinon une Frénésie ferait pleuvoir grenades et totems d'un coup). Un socle peut aussi porter `"fixe": true` dans le JSON d'arène : son contenu n'est jamais tiré. Les GameTests existants qui attendent `CRYSTAL_SMALL` (`ArenaPickupTests` l. 171, 176, 198, 208, 275) posent leurs socles avec `fixe` et restent déterministes ; pas de réglage global modifié pendant un test (les GameTests tournent en parallèle).
- **Grenade** : se lance (clic droit, recharge 1 s), explose à l'impact ou après 2 s : `level.explode(…, ExplosionInteraction.NONE)`, aucun bloc cassé, puissance 2,5, kills crédités au lanceur par `owner` (`ArenaCombat.author` remonte déjà d'un projectile à son tireur). Le camp du lanceur est épargné par la garde « même colonie » existante. **Révision : le lanceur lui-même ne l'est pas** (cette garde exige `author != victim`, `ArenaCombat` l. 73) ; `ArenaItemParts` inscrit donc une règle `ArenaDamageRules.addCancel` : dégâts d'explosion dont l'entité directe est une grenade d'arène et dont l'auteur est la victime → annulés. La poussée reste (on peut s'en servir pour sauter). **Révision, décor-entité** : `ArenaWorldGuard` ne vide que la liste des blocs d'une explosion ; or `piege.nbt` contient 7 cadres, 1 tableau et 2 porte-armures, qu'une grenade casserait en faisant tomber des objets ramassables. Dans une arène, `ArenaWorldGuard` filtre aussi `getAffectedEntities` : ne restent que les joueurs et les créatures vivantes (pas les porte-armures, cadres, tableaux, objets au sol).
- **Fumigène** : se lance, pose un nuage (entité à nous, jamais sauvée, 8 s, rayon 4) de grosse fumée grise opaque. Les **ennemis** du lanceur dedans reçoivent Cécité (réappliquée chaque seconde, 2 s). Le nuage cache tout le monde à l'œil.
- **Fiole de foudre** : se lance, éclair **visuel** (`LightningBolt.setVisualOnly`, pas de feu, pas de bloc), 7 dégâts et recul aux ennemis à 2,5 blocs, crédités au lanceur.
- **Perle de saut** : se lance (portée de 16 blocs au plus : la perle s'arrête là), téléportation au point d'impact, **sans dégâts**. Refusée (la perle éclate sans rien faire) si le point d'arrivée est dans une zone sûre, hors de la boîte de l'arène ou sous `mortSous`. **Révision, le lanceur aussi est vérifié** à l'impact : il doit être vivant (`!ArenaDeath.isDead`), en partie, et dans la **même arène** que la perle (`ArenaSessions.arenaOf`). Sinon (mort pendant le vol, `/arene quitter`, déconnexion), la perle éclate sans rien faire : un mort ne ressort pas de son point de vue, un joueur sorti n'est pas ramené avec son inventaire de survie. **Nettoyage** : à la fermeture d'une arène, `ArenaItemParts` retire tous ses projectiles et nuages en vol dans la dimension (même principe que `FeuGimmick.removeBombs`), par le crochet de fermeture existant s'il y en a un, sinon une ligne dans `ArenaSessions`.
- **Totem de dernière chance** : passif, il suffit de l'avoir sur soi. Au premier coup mortel (`ArenaDeath.die`, appel en tête), il est consommé, le joueur reste en vie à **1 cœur** (2 PV), les effets négatifs sont retirés, l'animation est jouée et un son. **Révision, animation** : pas d'`broadcastEntityEvent(player, 35)`, qui fait afficher au client le totem **vanilla** (contraire à la règle « nos propres modèles ») ; le serveur envoie un `ArenaFxPayload` (canal `objet`, sorte `totem`) au joueur sauvé, et le client appelle `GameRenderer.displayItemActivation` avec **notre** objet (modèle Blockbench), plus les particules de totem chez tous les joueurs proches. **Révision, replacement** : si la mort venait d'une chute sous `mortSous`, d'une presse ou d'un plancher de trappe, le joueur est replacé à son **point d'apparition** (celui de sa prochaine réapparition, lu dans `ArenaSessions`), pas à `ArenaDeath.LAST_GROUND` : ce champ est privé, et il est mis à jour à chaque tick depuis le bloc sous les pieds, donc il vaut le tapis sous la presse ou la dalle qui vient de s'ouvrir, et le joueur remourrait aussitôt. Pour une mort par coup, il reste sur place. Personne ne gagne le kill, puisqu'il n'y a pas de mort.

**Les effets.** `ArenaBonuses` gagne `invisibilite`, `vampirisme`, `peau_de_fer` (durées et part de soin lues dans les clés `bonuses.*` écrites par T1, §C.3 révisé ; mêmes règles de retrait que Hâte et Bond). L'invisibilité vanilla laisse l'armure visible : accepté, et c'est lisible. Le vampirisme est un `MobEffect` à nous, `interregne:vampirisme`, avec une icône pixel art 18×18 : le HUD des bonus et le socle (`PedestalRenderer.icon`) dessinent déjà l'icône de l'effet. Le soin passe par un écouteur `LivingDamageEvent.Post` dans `ArenaItemParts` : auteur via `ArenaCombat.author`, soin de 30 % des dégâts réellement faits. La peau de fer utilise `MobEffects.DAMAGE_RESISTANCE` niveau II.

**Code.**
- `ArenaPickups.fill` : délègue à la fonction **pure** `ArenaPickups.draw(String type, RandomSource random, double itemShare)`. Le contenu peut être `cristal_*`, un type de bonus, ou `objet:<id>`. `display` renvoie l'identifiant de l'objet pour `objet:*`, et le rendu du socle sait déjà dessiner un objet. `take` gagne la branche `objet:` (ajout à l'inventaire, `false` si plein).
- Nouveau `arena/ArenaItemParts` : `DeferredRegister` des 5 objets (`arena/item/ArenaGrenadeItem`, `ArenaSmokeItem`, `ArenaLightningFlaskItem`, `ArenaJumpPearlItem`, `ArenaTotemItem`), des 3 projectiles (`arena/entity/ArenaThrownItem`, une seule classe avec un `kind`) et du nuage (`arena/entity/ArenaSmokeCloud`), de l'effet `vampirisme`, et des écouteurs (vampirisme, totem). Une ligne dans `ArenaRegistries`.
- `ArenaDeath.die` : une ligne en tête, `if (ArenaItemParts.lastChance(player, source)) return;`.
- Client : `client/arena/parts/ItemClientParts` (rendu des projectiles par `ThrownItemRenderer`, rendu du nuage par particules seulement). Une ligne dans `ArenaClientParts`.
- **Modèles Blockbench** : 5 `.bbmodel` dans `art/arene/` (`grenade`, `fumigene`, `fiole_foudre`, `perle_saut`, `totem_derniere_chance`), exports « Java Item » dans `assets/interregne/models/item/` et leurs textures. Si Blockbench (MCP) ne répond pas, on le **dit tout de suite** dans les questions, sans repli silencieux.

**Risques.** (a) `level.explode` avec `ExplosionInteraction.NONE` ne casse rien, mais pousse les entités : le coffre de largage et les soldats aussi, ce qui est acceptable. (b) La perle et la garde des zones sûres : la vérification se fait au point d'impact, et l'intrus éventuel serait de toute façon renvoyé par la règle existante. (c) Totem et `ArenaDeath.die` : `die` est aussi appelé pour la chute sous `mortSous`. Le replacement au point d'apparition (révisé) évite de remourir au tick suivant. (d) Avec 10 contenus au lieu de 2, l'effet de chaque socle est moins prévisible : c'est voulu (« dopamine »).

**GameTests.** `ArenaPickupTests.pedestalsDrawHalfItemsOnAThousandDraws` : `draw` appelé 1 000 fois par type avec une **graine fixe** (`RandomSource.create(20261211)`, révision : `level.random` rendait le test aléatoire), part « objet ou effet » entre 440 et 560, **chacun des 10 contenus tiré au moins 25 fois** (révision : « au moins 50 » exigeait d'être au-dessus de la moyenne, 500 × 1/10 = 50, et échouait environ une fois sur deux par contenu), `bonus_gros` toujours Rage ou Bouclier. `frenzyRefillsWithAmmoOnly` : après `refillCrystals`, tous les socles à cristaux portent des munitions. `aFixedPedestalNeverDraws`. Les tests existants à `CRYSTAL_SMALL` passent par `fixe` (voir plus haut). Un JUnit jumeau (`ArenaPickupDrawTest`, graine fixe) pour la logique pure. Puis un test par objet (`ArenaItemTests`, nouveau fichier) : `aGrenadeHurtsWithoutBreakingBlocks` (bloc de verre à côté intact, ennemi blessé et kill crédité), `aSmokeCloudBlindsEnemiesOnly`, `aLightningFlaskHurtsAroundItsImpact`, `aGrenadeSparesItsThrower`, `aGrenadeLeavesTheDecorEntities` (porte-armure et cadre à côté de l'explosion, toujours là, aucun objet au sol), `aJumpPearlTeleportsWithoutDamage` (et refusée vers une zone sûre de test), `aJumpPearlIgnoresADeadThrower` (lanceur mort pendant le vol : il reste à son point de vue), `theLastChanceTotemSavesOnce`, `theTotemTakesYouOutOfThePress` (sauvé sous une presse : replacé à son point d'apparition, vivant 40 ticks plus tard) (un coup mortel laisse 2 PV et consomme le totem, le second tue), `vampirismHealsTheHitter`, `ironSkinReducesDamage`, `aFullBagLeavesTheItemOnItsPedestal`.

UiShot : nouvelle cible `arene-objets` (barre d'action avec les 5 objets, infobulle de chacun, et les 3 nouvelles icônes d'effet dans la pile des bonus), aux 3 tailles. Rendu des socles en jeu : capture RouteShot d'un socle par objet (`/arene dev socle <pos> <contenu>`, nouvelle sous-commande inscrite par `ArenaItemParts`).

---

## E. Fichiers touchés (récapitulatif, révisé)

**Serveur (`mod/src/main/java/fr/kodistan/interregne/`)**
- `Config.java` : toutes les clés du §C.3, dont `abysses.vortexPull` (qui remplace `vortexStrength`) et les clés `bonuses.*` (T1). `arena/gimmick/AbyssesGimmick.java` : la seule ligne qui lisait `vortexStrength` (T1), puis le reste (T8).
- `arena/ArenaTraps.java` : `Tuning`, gestionnaire de marteaux, `FireOptions` (`spared`, `keepFloor`, `rescue`, `force`), immunité de camp, retrait de la clé, ressort (plafond et atterrissage), gaz (T3).
- `arena/gimmick/PiegePresses.java` (nouveau), et dans `PiegeGimmick.java` / `PiegeParts.java` les crochets des presses, l'inscription du `Tuning` du Piège et du gestionnaire de marteaux (T4) ; puis Surcharge et Surtension dans ces deux fichiers (T5).
- `arena/gimmick/FeuGimmick.java`, `FeuParts.java` (dont le fournisseur `ArenaHud` de la Forge) ; `mixin/ArenaLavaWalkMixin.java` (nouveau) ; `resources/interregne.mixins.json` (T6).
- `arena/gimmick/JungleGimmick.java`, `JungleParts.java` (T7).
- `arena/ArenaPickups.java`, `arena/ArenaBonuses.java`, `arena/ArenaItemParts.java` (nouveau, avec l'onglet créatif « Arène »), `arena/item/*` (5 nouveaux), `arena/entity/ArenaThrownItem.java`, `ArenaSmokeCloud.java` (nouveaux), `arena/ArenaRegistries.java` (1 ligne), `arena/ArenaDeath.java` (1 ligne), `arena/ArenaWorldGuard.java` (entités épargnées par les explosions), `arena/ArenaSessions.java` (seulement s'il n'existe pas de crochet de fermeture d'arène) (T9).
- `arena/ArenaScoring.java` (envoi des gains) (T2). **Révision : `ArenaHud.java`, `network/ArenaStatePayload.java` et `ArenaObjectiveParts.java` ne sont plus touchés.**

**Client (`mod/src/main/java/fr/kodistan/interregne/client/`)**
- `arena/InfluenceGauge.java` (nouveau, progression de capture calculée chez le client), `arena/ArenaHudLayer.java`, `arena/GimmickFx.java` (aiguillage du canal `influence`), `dev/arena/HudShots.java` (T2).
- `arena/gimmick/PiegeFx.java`, `PiegeClientParts.java` : ombre des presses (T4), puis grésillement et dalles (T5). `arena/ObjectiveHud.java` (ligne d'effet) (T5).
- `arena/gimmick/FeuFx.java` (T6), `JungleFx.java` (T7), `AbyssesFx.java`, `AbyssesClientParts.java` (T8).
- `arena/parts/ItemClientParts.java` (nouveau, dont l'animation du totem avec notre objet), `arena/parts/ArenaClientParts.java` (1 ligne), `PedestalRenderer.java`, `dev/arena/PickupShots.java` (T9).

**Données et ressources**
- `data/interregne/arene/piege.json` (`presses` avec `repos` 90 et `bas` 87, `dallesArc` hors tapis, `moteurs`) ; `structure/arene/piege.nbt` (dalles et tiges) ; `atelier/scripts/arene_pvp_piege.py` ; `atelier/scripts/verif_presses_piege.py` (nouveau) (T4).
- `data/interregne/arene/abysses.json` (2 courants, vitesse, rayon, `rayonMaelstrom` 50) ; `atelier/scripts/arene_pvp_abysses.py` ; `atelier/scripts/verif_courants_abysses.py` (nouveau). Le `.nbt` des Abysses ne change pas (T8).
- `data/interregne/arene/jungle.json` (`grappin`), `data/interregne/damage_type/arene_presse.json`, `data/interregne/tags/damage_type/*.json` (T1).
- `assets/interregne/sounds.json` et les **sous-titres** de ces sons dans `lang/fr_fr.json` / `lang/en_us.json` (T1 : `ArenaSoundsSubtitleTest` les exige dès que les sons existent) ; tous les autres textes dans ces deux fichiers (T11). `textures/mob_effect/{forge_ardente,vampirisme}.png` (T6, T9), modèles et textures d'objets (T10), `art/arene/*.bbmodel` (T10).
- **Documentation** (révision : elle va avec la tâche qui code) : chaque tâche écrit sa page dans `mod/docs/arenes-retours-1/` (`3-pieges.md`, `4-presses.md`, `5-6-noyau-surtension.md`, `1-forge.md`, `2-relique.md`, `7-8-abysses.md`, `9-jauge.md`, `10-socles-objets.md`, `modeles-objets.md`) : ce qui est fait, réglages, écarts, ce qui n'est pas prouvé. T11 ajoute dans `mod/docs/arenes-gameplay.md` la section « Retours 1 (2026-12-11) » qui renvoie à ces pages, et complète « Livré ».
- `atelier/scripts/controle-routeshot.sh` : **copie** versionnée du script de l'ancien chantier (révision : l'original est dans le checkout principal, `.claude/oneshot/arenes-gameplay/`, où ce chantier n'a pas le droit d'écrire), avec les passes nouvelles ; le renvoi de `arene_pvp_piege.py` l. 700 est mis à jour (T11).

**Tests (`dev/gametest/` et `src/test/java/…/arena/`)** : `ArenaFeuTests`, `ArenaJungleTests`, `ArenaTrapTests`, `ArenaPiegeTests`, `ArenaAbyssesTests`, `ArenaPickupTests`, `ArenaItemTests` (nouveau), `ArenaInfluenceGainTests` (nouveau, pour `aKillSendsTheInfluenceGain`) ; JUnit `PiegePressesTest`, `ArenaPickupDrawTest` (nouveaux). Chaque test va avec la tâche de sa zone.

---

## F. Risques transverses

1. **Le merge de main (T0)** change `Config`, la langue, les mixins et le jar `donjon`. Tout ce document suppose qu'il est fait et vert. S'il n'est pas vert, rien ne démarre.
2. **Trop de particules.** Maelström, courants, Surtension, presses, aura de braises : les particules lourdes sont générées **chez le client** avec `addAlwaysVisibleParticle` (seule façon de les voir au-delà de 32 blocs) et un plafond par tick (36 pour l'entonnoir, 48 pour les tubes) ; le serveur n'envoie que des points (`ArenaFxPayload`).
3. **Blocs posés par le code** (presses, moteurs, plancher de trappe) : tout est noté et remis à la fermeture, dans `ServerStoppingEvent` et à l'ouverture suivante ; les moteurs reprennent leur vitesse d'origine aux mêmes moments. `ArenaImporter` repose de toute façon le build à chaque ouverture. Le `.nbt` du Piège change (dalles, tiges) : `/arene verifier` et `layoutIsValid` le revérifient.
4. **Le Piège devient très mortel** : presses, pièges ×2, Surtension qui tire seule, arcs. C'est la demande. Les valeurs sont en config, et Duncan les règlera au test.
5. **Réglages existants** : aucune clé existante ne change de défaut (§C.3). Toute valeur nouvelle a une clé nouvelle ou vit dans le JSON d'arène.
6. **Joueur simulé des GameTests** : il ne bouge pas avec sa vitesse. Tout test qui mesure un déplacement (courants, Maelström, ressort) appelle lui-même `move` à chaque tick.
7. **Ce qui ne se prouve pas sans un humain** : la sensation de vitesse des courants, la lisibilité du rythme des presses, le confort du stroboscope et de la secousse, l'équilibre du totem, la réaction du vrai mod `donjon` (absent des GameTests). Le rapport le dira.

---

## G. Comment chaque critère de « fini » sera prouvé

| Critère de la fiche | Preuve | Où |
|---|---|---|
| Les 10 points codés, chacun avec un GameTest | Forge : `theForgeMakesItsCampImmuneToLava`, `aBombPushesButSparesTheForgeCamp`. Jungle : `theRelicCarrierIsBlessedNotPunished` (dont le porteur frappé par l'Orage qui garde sa voile), `theBlessedCarrierHitsHarder`. Dégâts : `piegeDartsHitForEight`, `piegeGasPoisonsAndHurts`, `theSpringCrushesAgainstTheCeiling`, `theSpringHurtsOnLanding`, `portesKeepTheirTrapValues`. Mort sous presse : `aPlayerCrushedUnderAPressDies`, `aPressStopsAboveASparedPlayer`, `theHammerConsoleSlamsTheCorridor`. Surcharge : `noyauOverloadKeepsTheCapturerUp`, `overloadFiresEveryTrapAtTheEnemy` (y compris un piège déjà en cours), `overloadImmunityLastsFifteenSeconds` (allié hors du cercle compris). Surtension : `surgeFiresTrapsByItself`, `anArcHurtsOnItsSlab`, `surgeSpeedsTheBelts`, `theMotorsAreResetOnClose`. Courant qui porte : `aCurrentCarriesTheFighterInIt`, `aCurrentTakesTheRingCorners`. Maelström qui attire même lesté : `theMaelstromPullsEvenTheWeighted`. Jauge : `aKillSendsTheInfluenceGain`, plus l'UiShot. Tirage 50/50 sur 1 000 : `pedestalsDrawHalfItemsOnAThousandDraws` (graine fixe, seuil 25), `frenzyRefillsWithAmmoOnly`, `aFixedPedestalNeverDraws`. Objets et effets : `ArenaItemTests` (12 tests) | `run/gametest.log`, compte des tests et 0 échec |
| Presses et courants vérifiés dans le `.nbt` par script | `verif_presses_piege.py` (6 presses : laiton à y 90, colonne 87..89 libre, tapis à 86, décalages distincts ; 10 dalles à arcs hors tapis, tige au plafond) ; `verif_courants_abysses.py` (17 anneaux couverts, tubes libres ; conduites signalées pour information) | sorties jointes au rapport, code de retour 0 |
| Captures RouteShot en client arrière-plan | Passes RouteShot : `piege-presses` (couloir nord, presse en descente puis tête au sol), `piege-surtension` (arc, lampes, grésillement), `abysses-maelstrom` (vu d'une cloche et vu du fond), `abysses-courants` (joueur dans un anneau, traînée), `feu-forge-ardente` (joueur debout sur la lave), `jungle-benediction` (porteur en plané). Les poses du Piège et des Abysses sont écrites par leurs générateurs (T4, T8), celles du Feu et de la Jungle par T11, le tout lancé par `atelier/scripts/controle-routeshot.sh` (copie versionnée, T11). Le verrou force `INTERREGNE_ARRIERE_PLAN=1` | dossier de captures du chantier, regardées une à une |
| UiShot de la jauge et des nouveaux objets aux 3 tailles, 0 défaut | `arene-hud-influence`, `arene-objets`, `arene-hud-complet` (avec 5 bonus + jauge) aux 3 tailles ; 0 ligne `!` dans le rapport UiShot | idem |
| Build, JUnit et GameTests verts 3 fois sur 3 sur le HEAD final, `checkEnv` sans `PROBLÈME` | `tools/gametest_repete.sh 3` au contrôle final, `./gradlew build`, `./gradlew test`, `./gradlew checkEnv` | journaux du contrôle |
| Doc `arenes-gameplay.md` à jour | Une page par zone dans `mod/docs/arenes-retours-1/`, écrite par la tâche qui code ; section « Retours 1 (2026-12-11) » et « Livré » dans `arenes-gameplay.md` (T11) | relecture |

---

## H. Découpage (12 tâches, révisé)

Règle : deux tâches sans lien de dépendance ne touchent jamais le même fichier. T1 écrit d'un coup tout ce qui est partagé (réglages, sons et leurs sous-titres, type de dégâts, données de la Jungle). Les autres textes vont à la fin (T11) ; entre-temps, `translatableWithFallback`.

| Id | Titre | Fichiers | Après | Risque |
|---|---|---|---|---|
| T0 | Merge de `origin/main` et remise au vert (étape 0 de la fiche) | conflits du merge | — | fort |
| T1 | Fondations : `Config` (§C.3 révisé, `vortexPull` remplace `vortexStrength`), sons + sous-titres, type de dégâts `arene_presse`, `jungle.json` | `Config.java`, `AbyssesGimmick.java` (1 ligne), `sounds.json`, `lang/*` (sous-titres), `damage_type/`, `tags/damage_type/`, `arene/jungle.json` | T0 | faible |
| T2 | Jauge d'Influence (capture calculée chez le client, gains envoyés) | `ArenaScoring`, `InfluenceGauge`, `ArenaHudLayer`, `GimmickFx`, `HudShots`, `ArenaInfluenceGainTests`, doc `9-jauge.md` | T1 | normal |
| T3 | Moteur de pièges (réglages, marteaux, `FireOptions` avec `force`, immunité de camp, clé retirée, gaz, ressort) | `ArenaTraps`, `ArenaTrapTests`, doc `3-pieges.md` | T1 | normal |
| T4 | Presses (géométrie 90/87, joueur épargné), données et générateur du Piège, script `.nbt` | `PiegePresses`, `PiegeGimmick`, `PiegeParts`, `PiegeFx`, `PiegeClientParts`, `arene_pvp_piege.py`, `piege.json`, `piege.nbt`, `verif_presses_piege.py`, `PiegePressesTest`, `ArenaPiegeTests`, doc `4-presses.md` | T3 | normal |
| T5 | Surcharge du Noyau et Surtension refaite, texte d'effet des objectifs | `PiegeGimmick`, `PiegeParts`, `PiegeFx`, `PiegeClientParts`, `ObjectiveHud`, `ArenaPiegeTests`, doc `5-6-noyau-surtension.md` | T4 | normal |
| T6 | Feu : Forge ardente | `FeuGimmick`, `FeuParts`, `FeuFx`, `ArenaLavaWalkMixin`, `interregne.mixins.json`, `forge_ardente.png`, `ArenaFeuTests`, doc `1-forge.md` | T1 | fort |
| T7 | Jungle : Bénédiction du Fromager | `JungleGimmick`, `JungleParts`, `JungleFx`, `ArenaJungleTests`, doc `2-relique.md` | T1 | normal |
| T8 | Abysses : courants et Maelström | `AbyssesGimmick`, `AbyssesFx`, `AbyssesClientParts`, `arene_pvp_abysses.py`, `abysses.json`, `verif_courants_abysses.py`, `ArenaAbyssesTests`, doc `7-8-abysses.md` | T1 | normal |
| T9 | Socles 50/50, 5 objets, 3 effets, onglet créatif | `ArenaPickups`, `ArenaBonuses`, `ArenaItemParts`, `arena/item/*`, `arena/entity/*`, `ArenaRegistries`, `ArenaDeath`, `ArenaWorldGuard`, `ArenaSessions` (si besoin), `ItemClientParts`, `ArenaClientParts`, `PedestalRenderer`, `PickupShots`, tests, `vampirisme.png`, doc `10-socles-objets.md` | T1 | normal |
| T10 | Modèles Blockbench des 5 objets | `art/arene/*.bbmodel`, `models/item/`, `textures/item/`, doc `modeles-objets.md` | T9 | faible |
| T11 | Textes fr/en, script RouteShot copié et passes Feu/Jungle, liens dans la doc | `lang/fr_fr.json`, `lang/en_us.json`, `atelier/scripts/controle-routeshot.sh`, `arene_pvp_piege.py` (renvoi l. 700), générateurs Feu et Jungle (poses), `mod/docs/arenes-gameplay.md` | T2, T4 à T10 | faible |

Parallélisme : après T1, T2, T3, T6, T7, T8 et T9 tournent ensemble, sans fichier commun (T2 lit `ObjectiveHud` et `ClientArena` sans les modifier ; `ArenaStatePayload` n'est plus touché, donc `PickupShots` reste à T9 seul). T4 suit T3, T5 suit T4 (ils partagent les fichiers du Piège). T10 suit T9. T11 suit tout le reste, sauf T3 qu'il n'a pas à attendre directement (T4 l'attend déjà).

---

## I. Questions pour Duncan (à ne pas trancher ici)

1. Consoles des marteaux : je les ai **réaffectées** (le levier fait tomber tout de suite les 3 presses du couloir, kill au tireur) plutôt que **retirées**, puisque retirer un élément visible du build te revient. Tu préfères qu'on les retire ?
2. « Tapis 3× plus rapides » : Create plafonne à 256 tr/min (×2,67 depuis 96). Je complète par une poussée Java pour que les joueurs aillent au moins 3× plus vite. Ça te va, ou tu veux que la poussée aille plus loin ?
3. Courants des Abysses : les 17 anneaux du build sont déjà tous sur les 2 courants ; c'est le rayon (1,6) et la vitesse qui manquaient, et je corrige ça. Les 3 conduites Create (tubes de ventilateurs) n'ont aucun courant : je n'en ajoute **pas** dans ce chantier. Tu veux qu'elles en aient un ?
4. Forge : pour qu'on puisse vraiment traverser les rivières, je fais **marcher sur la lave** (petit mixin activé seulement par l'effet de la Forge). Ça ne marche que sur la lave immobile : les cascades de lave avalent toujours (mais ne brûlent pas). D'accord pour le mixin ?
5. Socles 50/50 : je l'applique aux socles de cristaux (petits et gros) et aux petits bonus. Les gros bonus (Rage et Bouclier, 3 min) et le socle doré ne bougent pas, et la Frénésie remplit toujours avec des munitions. C'est bien le partage que tu veux ?
6. Totem de dernière chance : il sauve aussi d'une chute dans le vide, d'une trappe ou d'une presse, en renvoyant le joueur à son point d'apparition. Ou bien seulement des coups ?
7. Presses : être écrasé tue même un joueur encore protégé après sa réapparition (les apparitions sont loin des couloirs). D'accord ?
8. Ressort du labo : dans le build, un puits 3×3 s'ouvre au-dessus du ressort jusqu'en haut de la structure, donc personne ne peut s'écraser contre le plafond. En attendant ta réponse, le ressort blesse à l'**atterrissage** (10 dégâts). Tu veux qu'on ferme ce puits (plafond plein au-dessus du ressort) pour avoir le vrai écrasement ?
9. Maelström et dash : si le mod `donjon` ne donne au serveur aucun moyen de savoir qu'un joueur fait son tourbillon, seul le mode lesté résistera à l'aspiration. Ça te va, ou il faut ajouter ce signal dans `donjon` (chantier de Luca) ?

---

## J. Révision après critiques (2026-12-11)

Deux relectures (conformité, robustesse) ont remonté 33 remarques, dont plusieurs en double. Toutes ont été vérifiées dans le code du worktree et dans les `.nbt`. **Aucune n'est fausse** ; pour deux d'entre elles, la solution proposée par la critique est remplacée par une autre (signalé ci-dessous).

| Critique (zone) | Verdict | Ce qui change | Où |
|---|---|---|---|
| Barre de capture figée : `ArenaStatePayload` n'est envoyé qu'au changement ; `hill.side` privé (2 critiques) | Retenue | Pas de champ réseau : progression calculée chez le client depuis `ArenaGimmickPayload` (envoyé ≤ 1 fois/s pendant une capture, avec `progress`, `pos`, `contested`, `holderName` et `rayon` dans le détail), lissée entre deux paquets. La piste « envoi à 4 Hz + API publique dans `ArenaObjectives` » est écartée : plus lourde, et elle touchait un fichier hors tâche | §C.2, §D.9, T2 |
| Champ ajouté au record : 7 appelants cassés, `PickupShots` partagé T2/T9 | Retenue | Résolue par la ligne précédente : `ArenaStatePayload` n'est plus modifié | §C.2, §E, §H |
| Dash détecté par la vitesse serveur, faux en 1.21.1 (2 critiques) | Retenue | Marqueur serveur réel cherché dans `donjon` 4.28.0 ; sinon pas de facteur de dash, question 9 | §D.8, T8 |
| Défaut de `vortexStrength` relevé sans effet ; `rayonMaelstrom` fixé à 25 dans le JSON (2 critiques) | Retenue | Règle « jamais de défaut changé sur une clé existante » : nouvelle clé `abysses.vortexPull` ; `rayonMaelstrom` = 50 dans `abysses.json` | §C.3, §D.8, T1, T8 |
| Grenade : le lanceur se blesse lui-même (2 critiques) | Retenue | Règle `ArenaDamageRules.addCancel` dédiée | §D.10, T9 |
| Grenade : cadres, tableau, porte-armures du Piège détruits | Retenue | `ArenaWorldGuard` filtre aussi les entités touchées par une explosion d'arène | §D.10, T9 |
| Perle : lanceur mort ou sorti quand même téléporté ; projectiles laissés à la fermeture | Retenue | Lanceur vivant, en partie, même arène ; nettoyage à la fermeture | §D.10, T9 |
| Totem : « dernier sol » = sous la presse ou au-dessus du trou ; `LAST_GROUND` privé (2 critiques) | Retenue | Replacement au point d'apparition, et seulement pour chute, trappe ou presse | §D.4, §D.10, T9 |
| Presse qui mure un joueur épargné | Retenue | La couche qui croiserait un joueur épargné n'est pas posée ; la tête s'arrête au-dessus | §D.4, T4 |
| Tirage 1 000 fois : seuil 50 = moyenne (2 critiques) | Retenue | Graine fixe, seuil 25 par contenu, part entre 440 et 560 | §D.10, T9 |
| GameTests de socles existants rendus aléatoires | Retenue | Option `"fixe": true` par socle, utilisée par les tests existants ; aucun réglage global changé en test | §D.10, T9 |
| Porteur de la relique encore étourdi par l'Orage | Retenue | Porteur exclu de `stunned`, de `holdShut` (l. 314) et de `hold` | §D.2, T7 |
| Marche sur la lave seulement sur les blocs source ; effet qui survit à la Forge | Retenue | Cascades : accepté et documenté, question 4. Durée de l'effet = temps restant de `isMolten`, retrait explicite à la fin | §D.1, T6 |
| Particules client coupées à 32 blocs ; 120 particules/tick | Retenue | `addAlwaysVisibleParticle`, plafonds 36 (entonnoir) et 48 (tubes) | §D.7, §D.8, §F, T8 |
| Frénésie : `refillCrystals` tirerait des objets | Retenue | La Frénésie remplit toujours avec des munitions ; test `frenzyRefillsWithAmmoOnly` | §D.10, T9 |
| Surcharge : pièges `BUSY` gardent leur ancien tireur ; un seul `puller` ; immunité seulement dans le cercle | Retenue | `FireOptions.force` arrête et relance ; tireur = capteur le plus proche du **piège** (le « plus proche de chaque victime » est abandonné, la structure ne le permet pas sans refonte) ; immunité à tout le camp | §D.5, T3, T5 |
| Stroboscope à 3,3 éclairs/s et coût de lumière | Retenue | Bascule toutes les 5 ticks (2 éclairs/s), réglage `piege.strobeTicks` | §D.6, T1, T5 |
| Joueur simulé immobile : tests du ressort et du Maelström sans preuve | Retenue | `move` explicite à chaque tick dans ces tests | §D.3, §D.8, §F |
| Durées des nouveaux effets absentes de `Config` ; `Config` édité par T8/T9 en parallèle (2 critiques) | Retenue | Clés `bonuses.*` et `vortexPull` écrites par T1 ; `Config` n'est plus touché après T1 | §C.3, §H |
| Moteurs Create laissés à 256 si l'arène ferme en pleine Surtension | Retenue | Remise à la vitesse d'origine aussi dans `onClose` et à l'arrêt du serveur ; test `theMotorsAreResetOnClose` | §D.6, T5 |
| Totem affiché en vanilla (événement 35) ; `removeCooldown` à chaque tick | Retenue | Animation par `displayItemActivation` avec notre objet ; `isOnCooldown` testé avant | §D.10, §D.2, T9, T7 |
| Géométrie des presses fausse (repos 90, couches libres 87..89) | Retenue | Corrigée dans le texte, le générateur et le script de vérification | §D.4, T4 |
| Ressort sans plafond dans le vrai build | Retenue | Choc au plafond gardé (générique) + dégâts à l'atterrissage dans le Piège ; fermer le puits = question 8 (toucherait le build) | §D.3, T3 |
| Aucun onglet créatif d'arène | Retenue | `ArenaItemParts` crée l'onglet « Arène » | §D.10, T9 |
| `controle-routeshot.sh` hors du worktree | Retenue | Copie versionnée dans `atelier/scripts/`, renvoi du générateur mis à jour | §E, §G, T11 |
| Dalles à arcs sur les tapis | Retenue | Dalles seulement dans les ailes et la grande salle ; le script le vérifie | §D.6, T4 |
| Forge absente de la liste des bonus (fournisseurs, pas `MobEffect`) | Retenue | Fournisseur `ArenaHud` inscrit par `FeuParts`, `push` au début et à la fin | §D.1, T6 |
| 3 courants de conduite ajoutés hors périmètre | Retenue | Retirés ; question 3 reformulée | §A.3, §D.7, T8 |
| Doc écrite à la fin par une seule tâche (règle : la doc va avec le code) | Retenue (constat du découpage) | Une page par zone écrite par la tâche qui code ; T11 ne fait que relier | §E, §H |
