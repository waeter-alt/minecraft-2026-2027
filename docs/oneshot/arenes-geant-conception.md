# Conception : la Rage devient un géant jouable (`arenes-geant`)

Référence : `.claude/oneshot/arenes-geant/fiche.md`. Branche `feature/arenes-geant`, base `738af163` (batte finie).
Ce document couvre toute la fiche : architecture, fichiers, points d'extension, risques, preuve de chaque critère de « fini ».

---

## 0. À lire d'abord : ce que la fiche laisse ouvert ou rend contradictoire

Rien n'est impossible. Neuf points ne peuvent pas être lus tels quels : chacun reçoit une valeur par défaut, codée en
constante nommée et remontée dans les questions. Aucun n'est contourné en silence.

1. **« Dégâts de la Rage » pour le balayage, main vide.** La Rage n'est aujourd'hui qu'un multiplicateur
   (`ATTACK_DAMAGE` × (1 + `rageDamageBonus` = 0,2)) appliqué à l'arme du kit. Avec la main vide imposée par le critère 3,
   l'attribut vaut 1 × 1,2, soit 1,2 point de vie : un balayage de géant ferait moins mal qu'un coup de poing nu.
   Défaut proposé : `SWEEP_BASE_DAMAGE = 5` points, × (1 + `rageDamageBonus`), soit 6 points (3 cœurs, comme une épée
   en fer). → question.
2. **« Cône de 30° ».** Ouverture totale de 30° (±15°) ou demi-angle de 30° (±30°, comme la batte écrit son cône) ?
   Défaut : ouverture totale de 30°, soit ±15° (`SLAM_HALF_ANGLE_DEG = 15`). La portée n'est pas chiffrée. Défaut :
   `SLAM_RANGE = 6` blocs, qui fait 3,2 blocs de large au bout. → question.
3. **Charge jaune « ralenti ».** Le blanc est chiffré (×0,3, pas de saut), le jaune non. Défaut : même état que le blanc
   (×0,3, saut impossible), pendant 1,5 à 2 s. → question.
4. **Unités des dégâts du marteau (2 / 2 à 4 / 6).** Lus en points de vie (2 = 1 cœur), comme partout dans le mod.
   → question de confirmation.
5. **Combo à charge blanche.** L'étourdissement blanc (1,0 s) dure exactement autant que le souffle (1 s) : un géant seul
   ne peut pas enchaîner un balayage sur sa propre victime blanche. Le jaune (1,5 à 2 s) et le rouge (3 s) laissent
   0,5 à 2 s de fenêtre. C'est cohérent avec « le combo voulu = rouge », mais c'est à savoir. → signalé dans les questions.
6. **Cape.** Le modèle remplace tout le rendu vanilla du joueur (`RenderPlayerEvent.Pre` annulé) : la cape n'est plus
   dessinée pendant la Rage. La fiche range ce genre de cas parmi les décisions réservées. → question.

7. **Portes, leviers et caisses de largage pendant la Rage.** Le clic droit charge le marteau, il ne peut donc pas
   aussi ouvrir une porte (la première version promettait les deux, c'était contradictoire). Défaut :
   - clic droit en visant une **caisse de largage** (entité `ArenaCrateEntity`) = ouverture normale, jamais de charge ;
   - **accroupi + clic droit** sur un bloc = usage du bloc à main vide (porte, levier), sans charge ;
   - sinon, clic droit = charge du marteau.
   → question.
8. **Sorts pendant la Rage.** Les kits mage (livre de sorts en main gauche) et paladin (sorts dans le plastron) lancent
   par Spell Engine, hors des événements vanilla. Défaut : la main gauche est mise de côté comme la main droite (livre,
   bouclier) et rendue à la fin ; tout lancer est refusé pendant la Rage (et pour une victime couchée) par l'API
   `SpellEvents.CASTING_ATTEMPT.PRE`, que `SpellExecution.performSpell` appelle aussi côté serveur. → question (le
   paladin perd son bouclier pendant la Rage).
9. **Chiffres avant ou après armure ?** Les dégâts (balayage 6, marteau 2 / 2 à 4 / 6) sont ceux passés à `hurt`, donc
   **avant armure**, comme la batte et les armes. Une victime en cuir encaisse un peu moins. → question.

Points tranchés ici parce que la fiche les laisse au concepteur, sans toucher aux chiffres réservés (tous en constantes,
réglables d'une ligne). Ce sont des règles de jeu ajoutées : **chacune est remontée en question avec sa valeur par
défaut** (consigne du projet : pas de spécification inventée en silence) :
- marcher en chargeant le marteau : vitesse normale ;
- une victime étourdie peut encore attaquer ; une victime couchée ne peut rien faire (ni attaque, ni objet, ni sort) ;
- un balayage pousse aussi une victime couchée, sans mettre fin à son étourdissement ;
- une cible en plein saut au-dessus de l'onde (pieds à plus de `SLAM_HEIGHT` = 1,5 bloc des pieds du géant) y échappe :
  c'est la parade ;
- l'onde ne traverse pas les murs (`level.clip`) ;
- recharge du balayage : `SWEEP_COOLDOWN_TICKS = 12` (0,6 s, la longueur de l'animation) ;
- victime couchée : le **regard est bloqué aussi** (la fiche dit « complètement immobilisé » et « aucun mouvement
  possible ») ; la première version laissait le regard libre, c'est corrigé (§4.6) ;
- objet mis de côté qui ne retrouve aucune place à la fin de la Rage : lâché aux pieds du joueur, jamais perdu.

---

## 1. Vue d'ensemble

```
 client du géant                         serveur                                   tous les clients qui le voient
 ───────────────                         ───────                                   ──────────────────────────────
 clic gauche ──► GiantInputPayload(SWEEP) ─► ArenaGiant.sweep  ─► hurt + recul ──► ArenaGiantPayload(SWEEP, côté, variante)
 clic droit ↓ ─► GiantInputPayload(CHARGE)─► ArenaGiant.chargeStart ─────────────► ArenaGiantPayload(CHARGE)   (poings qui brillent)
 clic droit ↑ ─► GiantInputPayload(RELEASE)► ArenaGiant.release ─► hurt + ArenaStun ► ArenaGiantPayload(SLAM, palier, origine, lacet)
                                                               └─► souffle 20 ticks ► ArenaGiantPayload(BREATH)
                                           ArenaStun.apply ──────────────────────────► ArenaStunPayload(entité, ticks, palier, couché)
 Rage : ArenaBonuses.apply/end ─► ArenaGiant.onRageStart/onRageEnd (main vidée / objets rendus)
 « est géant ? » côté client = le modificateur SCALE `interregne:arene_rage_taille` (attribut synchronisé par le jeu)
```

Le serveur décide tout : charge comptée en ticks serveur, cibles, dégâts, étourdissement, souffle, recharges. Le client
ne fait qu'envoyer des intentions et dessiner. Les GameTests appellent les mêmes méthodes serveur que les paquets.

---

## 2. Serveur

### 2.1 Nouvelles classes (paquet `fr.kodistan.interregne.arena`, sous-paquet `giant`)

| Classe | Rôle |
|---|---|
| `arena/giant/GiantNumbers` | **Classe pure** (aucune classe du jeu, testable en JUnit). Toutes les constantes nommées : paliers de charge, dégâts, durées d'étourdissement, ralentissements, souffle, portée et angle du balayage et du marteau, vitesse du recul, recharge du balayage. Fonctions : `tier(charge)`, `slamDamage(charge)`, `stunTicks(charge)`, `slowFactor(tier)`, `lying(tier)`, `inSlamCone(dx, dz, yawDeg)`, `inSweep(dx, dy, dz, yawDeg, victimMinY, victimMaxY, giantFeetY, giantTopY)`, `sweepPush(yawDeg)`, `nextSide(previous)`. La courbe de charge vient de `BatKnockback.charge`, qui n'est pas recopiée. |
| `arena/giant/ArenaGiant` | État par géant (`Map<UUID, Giant>` : côté du dernier balayage, tick du dernier balayage, tick de début de charge ou −1, fin du souffle, objets mis de côté, main droite et main gauche). Filtre de cibles **propre au géant** (`isTarget`, copie des 3 lignes de `ArenaBat.target` : `ArenaBat` n'est pas modifiée). Méthodes `onRageStart`, `onRageEnd(quietly)`, `clear` (crochet de mort et de sortie), `tick(server)`, `sweep`, `chargeStart`, `release`, et les crochets d'événements (§2.3). Accès pour les tests : `chargeForTest(player, ticks)`, `breathLeft(player)`, `lastSweepHits(player)`, `setAside(player)`. |
| `arena/giant/ArenaStun` | Étourdissement de tout `LivingEntity` : `Map<UUID, Stun(tier, until, lying, ResourceKey<Level> level)>`. `tick` retrouve chaque entité par `server.getLevel(clé).getEntity(uuid)` (un Mannequin n'est pas dans la liste des joueurs) et **purge l'entrée** dès que l'entité est nulle, retirée (`isRemoved`, dont le `discard` de fermeture d'arène et le déchargement), morte ou morte d'arène. `apply(victim, tier, ticks)` garde la plus forte (palier max, fin max). Modificateurs `interregne:arene_etourdi_vitesse` (MOVEMENT_SPEED, ADD_MULTIPLIED_TOTAL, −0,7 ou −1 si couché) et `interregne:arene_etourdi_saut` (JUMP_STRENGTH −1). Couché : `Player.setForcedPose(Pose.SWIMMING)` (patch NeoForge, déjà dans 21.1.216) **puis `setPose(SWIMMING)` et `refreshDimensions()`** pour un joueur (la pose forcée n'est lue que dans `Player.tick` ; un joueur factice de GameTest ne tique pas), `stopUsingItem()` (arc bandé, nourriture : coupés), `ArenaMannequin.setLying(true)` pour le Mannequin. `apply` ne fait **rien** si la victime est morte, retirée ou morte d'arène (`!isAlive() || isRemoved() || ArenaDeath.isDead`). Fin (`clear` ou fin du temps) : modificateurs retirés, pose libérée, et `ArenaStunPayload(ticks = 0)` envoyé à la victime et à ceux qui la voient. Accès pour les tests : `tier(entity)`, `ticksLeft(entity)`, `lying(entity)`. |
| `arena/giant/GiantAnimatable` | `GeoReplacedEntity` singleton (classe commune, sans référence au client) : `getReplacingEntityType() = EntityType.PLAYER`, contrôleurs `locomotion` (repos / marche) et `action` (charge, souffle en état ; balayages et frappe en `triggerableAnim`). Le prédicat lit l'état du client par un `Function<Entity, GiantView>` posé par le client, sur le modèle de `ArenaBatItem.setFoil`, pour ne jamais charger une classe client sur un serveur dédié. |
| `arena/giant/ArenaGiantParts` | Enregistrement : écouteurs, crochets `ArenaSessions.addDeathHook` / `addExitHook`, commandes dev `/arene dev geant …` et `/arene dev etourdir …`. Appelé depuis `ArenaRegistries`. |
| `network/ArenaGiantInputPayload` | Client → serveur : `SWEEP`, `CHARGE`, `RELEASE`. |
| `network/ArenaGiantPayload` | Serveur → géant et ceux qui le voient (`sendToPlayersTrackingEntityAndSelf`) : `entityId, kind (SWEEP/CHARGE/CANCEL/SLAM/BREATH), side, variant, tier, charge, x, y, z, yaw`. |
| `network/ArenaStunPayload` | Serveur → victime et ceux qui la voient : `entityId, ticks, tier, lying`. `ticks = 0` = fin anticipée (mort, sortie, déconnexion, `clear`) : le client efface aussitôt flou, halo, pose forcée et blocage des entrées. |
| `network/ArenaGiantDevPayload` | Dev seulement (RouteShot) : pantin client à une position, avec un état (§4.8). |

### 2.2 Classes modifiées

- `ArenaBonuses` : `RAGE_SIZE` passe `public` (le client lit l'id). Dans `apply(RAGE)`, appel de `ArenaGiant.onRageStart`.
  Dans `end(RAGE)`, appel de `ArenaGiant.onRageEnd`. Durée, taille et sons de la Rage : **inchangés**.
  Correctif dans `rage()` : la hauteur de base se lit sur la pose debout
  (`player.getDimensions(Pose.STANDING).height() / getScale()`, idem pour la largeur), et non sur `getBbHeight()`, qui
  dépend de la pose. Sans lui, un géant couché par un autre géant (forme de nage, base 0,6) échappe au plafond de
  `RageScale` et peut rester ×1,5 en rampant sous un plafond bas. L'autre piste (interdire de coucher un géant) est
  écartée : elle ajoute une règle de jeu.
- `gimmick/TenebresParts` : `heard(player, noise)` passe `public`. Le balayage et le marteau ne passent pas par
  `AttackEntityEvent`, donc `ArenaGiant.sweep` et `release` l'appellent eux-mêmes (`Noise.BLOW`) : sans ça, un géant
  frappe en silence dans les Ténèbres.
- `ArenaMannequin` : donnée synchronisée `LYING` (booléen), `getDefaultDimensions(pose)` renvoie 0,9 × 0,6 quand il est
  couché, `refreshDimensions()` au changement, regard figé pendant qu'il est couché. `die` appelle `ArenaStun.clear`.
- `MannequinClientParts.Renderer` : `setupRotations` couche le corps (90° autour de X) quand `LYING` est vrai.
- `ArenaNetwork` : les 4 paquets ci-dessus.
- `ArenaRegistries` / `ArenaClientParts` : `ArenaGiantParts.register` / `GiantClientParts.register`.
- Langues `assets/interregne/lang/fr_fr.json` et `en_us.json` : message de barre d'action quand on tente d'utiliser un
  objet (« Tes mains de géant ne tiennent rien » / « Your giant hands can't hold anything »), sous-titres si des sons
  propres sont ajoutés. Aucun lore.

### 2.3 Règles serveur

**Inventaire (critère 3).**
- `onRageStart` est **idempotent** : `ArenaBonuses.apply` relance une Rage déjà active sans passer par `end(RAGE)`. On
  reprend l'état existant (`computeIfAbsent`, jamais `new Giant()` par-dessus) : les objets déjà mis de côté sont gardés.
  Il coupe aussi un usage en cours (`stopUsingItem()`). GameTest dédié (Rage appliquée deux fois, objet rendu une fois).
- Main droite : si la case sélectionnée n'est pas vide, on cherche une case vide dans la barre (0 à 8), on la
  sélectionne (`inventory.selected` + `ClientboundSetCarriedItemPacket`). S'il n'y en a pas, l'objet est mis de côté sur
  le patron `Carry/setAside` d'`ArenaBat` : liste `(case, pile)` dans l'état du géant, case vidée.
- Main gauche (livre de sorts, bouclier, torche) : toujours mise de côté (`Inventory.SLOT_OFFHAND`), rendue à la fin.
- `tick` : si la main redevient pleine (molette, ramassage, objet reçu), même règle.
- `onRageEnd(quietly = false)` (fin du temps) : chaque objet mis de côté revient dans sa case si elle est vide, sinon
  `inventory.add`, sinon il est **lâché aux pieds du joueur** (`player.drop(pile, false)`) : il n'est jamais perdu.
  Cas visé : une case vidée par le géant, remplie entre-temps par une batte ou un objet ramassé.
- `clear` (mort, sortie) : l'objet mis de côté est oublié avec le reste de l'inventaire d'arène, comme pour la batte.
- Refus serveur pendant la Rage :
  - `PlayerInteractEvent.RightClickItem` et `LivingEntityUseItemEvent.Start` annulés ;
  - `RightClickBlock` en `setUseItem(DENY)` : l'objet ne sert pas ; le bloc reste utilisable, mais côté client seul
    « accroupi + clic droit » l'atteint (§0.7, §4.4) ;
  - `EntityInteract` sur une `ArenaCrateEntity` laissé passer (ouverture de caisse, §0.7) ;
  - `AttackEntityEvent` annulé : le balayage est la seule attaque du géant, et il ne passe pas par `player.attack` ;
  - sorts : `SpellEvents.CASTING_ATTEMPT.PRE` renvoie un échec pour un géant (et pour une victime couchée). Enregistré
    dans `ArenaGiantParts`, dans une classe à part (`arena/giant/GiantSpells`) chargée seulement si `spell_engine` est
    présent (`ModList`), comme les autres ponts du mod. Prouvé par un GameTest qui appelle
    `SpellExecution.performSpell` sur un géant (patron de `SpellCostTests`) : aucun projectile, aucune recharge.
- **La batte pendant la Rage**, cas limite : jamais mise de côté par le géant, sinon elle se battrait avec
  `ArenaBat.keepInSlot`. Elle reste dans sa case, inutilisable, grisée et non dessinée, et son temps s'écoule. Une batte
  reçue **en pleine Rage** (socle doré, largage) arrive par `ArenaBat.give` dans la case sélectionnée, c'est-à-dire la
  case vide du géant : le `tick` suivant sélectionne une autre case vide. S'il n'y en a plus, le géant garde la batte en
  main, inutilisable et invisible : c'est le seul écart au « main vide » du critère 3, dit dans le rapport. La batte
  elle-même reste hors périmètre, aucun changement dans `ArenaBat`.

**Balayage (critère 4).** `sweep(giant)` est refusé si le joueur n'est pas un géant en partie et vivant (`isAlive`,
`!ArenaDeath.isDead`), s'il souffle, s'il est couché, s'il charge, ou si moins de `SWEEP_COOLDOWN_TICKS` se sont écoulés
depuis le dernier.
- Le côté alterne (droit, gauche, droit…) et la variante est tirée au sort parmi 2.
- Cibles : `ArenaGiant.isTarget`, même règle que `ArenaBat.target` (joueur d'arène vivant d'une autre colonie, ou
  Mannequin d'arène), **recopiée** dans `ArenaGiant` : la batte est finie et hors périmètre, on n'y touche pas.
- Zone de frappe (`GiantNumbers.inSweep`) :
  - un arc horizontal devant le géant (lacet seulement : le tangage ne joue pas, la caméra à l'épaule regarde souvent
    vers le bas) ;
  - de rayon `SWEEP_REACH` mesuré au point le plus proche de la boîte de la cible ;
  - de demi-angle `SWEEP_HALF_ANGLE_DEG` ;
  - en hauteur, de `pieds − SWEEP_BELOW` à `sommet de la tête` : **la zone descend jusqu'au sol**, et la boîte
    d'un couché (0,6 de haut, posée au sol) y entre.
- Pour chaque cible :
  - `invulnerableTime = 0`, puis `hurt(playerAttack(géant), SWEEP_BASE_DAMAGE × (1 + rageDamageBonus))`. Toute la
    chaîne de l'arène passe par là : `ArenaCombat` (alliés, protection, zones sûres, règles), `ArenaKillCredit.hit`,
    `ArenaScoring`, mort normale, `ArenaMannequins.onDeath` ;
  - si `hurt` renvoie vrai **et que la victime est encore vivante** (`isAlive() && !isRemoved() &&
    !ArenaDeath.isDead`), la vitesse est **fixée** (pas ajoutée), comme `ArenaBat.tap` : `SWEEP_PUSH_SPEED` le long du
    lacet du géant, `SWEEP_PUSH_LIFT` vers le haut, puis `hurtMarked = hasImpulse = true`. La mort d'arène s'exécute
    **pendant** `hurt` (LivingDeathEvent annulé, `ArenaDeath.die`, téléportation vers la vue de mort, gravité coupée) :
    pousser un mort le ferait dériver hors de sa vue de mort ;
- `TenebresParts.heard(géant, BLOW)` une fois par balayage ;
- `ArenaGiantPayload(SWEEP, côté, variante)` à tous ceux qui voient le géant, et son à `ATTACK_SWEEP`.

**Marteau-pilon (critère 5).**
- `chargeStart` est refusé dans les mêmes cas que le balayage. Il note le tick serveur et envoie `CHARGE`.
- `release` **a ses propres gardes** : il lit puis remet le début à −1 **dans tous les cas**, et ne fait rien
  (`CANCEL`) si le début valait −1 (aucune charge acceptée), si le géant souffle, est couché, mort, mort d'arène ou n'est
  plus géant. Sans elles, un clic droit tenu pendant le souffle (CHARGE refusé, début à −1) enverrait au relâchement
  `charge(maintenant + 1) = 1` : marteau ROUGE gratuit qui contourne le souffle. Même chose pour un client modifié qui
  envoie des RELEASE. Un géant couché pendant sa charge perd sa charge (`ArenaStun.apply` appelle
  `ArenaGiant.cancelCharge`).
- Sinon, `release` calcule `charge = BatKnockback.charge(maintenant − début)`. Sous `BatKnockback.MIN_CHARGE`, rien ne se
  passe (`CANCEL`). Sinon :
  - le palier `GiantNumbers.tier(charge)` vaut BLANC si charge < 0,5, JAUNE si 0,5 ≤ charge < 1, ROUGE si charge = 1 ;
  - les cibles sont celles du même filtre dont le point le plus proche est dans le cône (`inSlamCone`, horizontal, depuis
    les pieds du géant, rayon `SLAM_RANGE`), avec les pieds à moins de `SLAM_HEIGHT` des pieds du géant. Une cible en
    plein saut au-dessus de l'onde y échappe, c'est la parade. La vue doit être dégagée (`level.clip` en collisions de
    blocs, des pieds +0,5 au centre de la cible) : l'onde ne traverse pas les murs ;
  - pour chaque cible : `invulnerableTime = 0`, puis `hurt(playerAttack(géant), slamDamage(charge))` sous un drapeau
    `SLAMMING` qui annule `LivingKnockBackEvent` pour cette victime. **Aucune projection**, pas même le recul vanilla de
    `hurt`. Si `hurt` réussit **et que la victime est encore vivante** (même garde que le balayage),
    `ArenaStun.apply(victime, palier, stunTicks(charge))`. Un marteau mortel n'étourdit donc pas un mort (sinon :
    modificateurs reposés, nage forcée et écran flou sur la vue de mort ; pour un Mannequin déjà `discard`, une entrée
    orpheline). `ArenaStun.apply` porte la même garde, par sûreté ;
  - `TenebresParts.heard(géant, BLOW)` une fois par marteau ;
  - `SLAM` est envoyé à ceux qui voient le géant (origine, lacet, palier), puis `BREATH`.
- Morts et crédit passent par le chemin normal, sans code à part.

**Souffle (critère 8).** Pendant `BREATH_TICKS = 20` après la frappe :
- `sweep` et `chargeStart` sont refusés ;
- le modificateur `interregne:arene_geant_souffle` (MOVEMENT_SPEED × `BREATH_SPEED_FACTOR`) est posé ;
- des particules montent de la tête tous les 4 ticks (`CLOUD` + `POOF`).

Le `tick` les retire à la fin. Tous les ids commencent par `arene_` : `ArenaSessions.removeArenaModifiers` les balaie
aussi à la sortie.

**Étourdissement (critère 5).**
- BLANC : ×0,3 et pas de saut, pendant 1,0 s.
- JAUNE : défaut ×0,3 et pas de saut, pendant 1,5 à 2 s, interpolé selon la charge.
- ROUGE : couché, vitesse ×0 et pas de saut, pendant 3 s.

Couché : forme de nage forcée pour un joueur (boîte de 0,6 de haut, yeux à 0,4 du sol, rendu à plat dans tous les
clients), `LYING` pour le Mannequin. Un couché ne peut ni attaquer ni utiliser d'objet (mêmes événements qu'au §2.3,
étendus à `ArenaStun.lying`). Mort, sortie ou fin du temps : tout est retiré. Si un plafond empêche le joueur de se
relever, le jeu le garde à quatre pattes, c'est sans danger.

**Fin de Rage, mort, sortie.**
- `onRageEnd` annule une charge en cours (`CANCEL`) et retire le souffle.
- Le crochet de mort et le crochet de sortie (`ArenaSessions`) appellent `ArenaGiant.clear` et `ArenaStun.clear`
  (`clear` envoie `ArenaStunPayload(ticks = 0)`).
- `PlayerLoggedOutEvent` : même nettoyage, si le crochet de sortie ne l'a pas déjà fait.
- `ServerStoppedEvent` remet tout à zéro.

---

## 3. Réseau

Tous les paquets passent par `Net.toClient` / `r.playToServer` dans `ArenaNetwork`, comme les autres paquets d'arène.
- Le client du géant n'envoie que des intentions. Le serveur ignore un paquet d'un joueur qui n'est pas un géant.
- Les clients qui voient le géant reçoivent `ArenaGiantPayload` et tiennent un petit état par entité : moment du début de
  charge (heure de jeu du client), fin du souffle, dernier balayage. La charge d'un géant qu'on voit se calcule
  localement avec `BatKnockback.charge(heure du client − début)`.
- « Est géant » ne passe par aucun paquet : `SCALE` est un attribut synchronisé, et son modificateur
  `arene_rage_taille` arrive chez tous ceux qui voient le joueur, y compris un joueur qui entre dans la portée en pleine
  Rage.
- Un joueur qui entre dans la portée pendant une charge ou un étourdissement en cours n'en voit pas le début (au plus
  3 s d'écart visuel). C'est accepté.

---

## 4. Client (paquet `fr.kodistan.interregne.client.arena.giant`)

| Classe | Rôle |
|---|---|
| `GiantClientParts` | Enregistrement et état client par entité (`GiantView` : géant ?, charge, palier, souffle, couché). Pose la fonction lue par `GiantAnimatable`. |
| `GiantRenderer` | `GeoReplacedEntityRenderer<AbstractClientPlayer, GiantAnimatable>`, créé à `EntityRenderersEvent.AddLayers` (son `getContext()`). |
| `GiantModel` | `GeoModel<GiantAnimatable>` : `geo/entity/geant.geo.json`, `animations/entity/geant.animation.json`. La texture est le skin du joueur rendu (`renderer.getCurrentEntity().getSkin().texture()`). Ajoute le regard de la tête comme `TroopModel`. |
| `GiantGlowLayer` | `GeoRenderLayer` : dans `renderForBone`, pour les os `poing_droit` / `poing_gauche`, redessine leurs cubes (`renderCubesOfBone`) un peu agrandis avec `RenderType.entityTranslucentEmissive(lueur.png)`, teinte `BatGauge.color(charge)`. |
| `GiantInput` | Entrées du géant : clics, molette, touches de barre, caméra. |
| `GiantHotbarLayer` | Barre grisée. |
| `GiantWaveFx` + `GiantWave` (pur) | Onde de blocs soulevés. |
| `StunScreen` + shaders | Ce que voit la victime. |
| `GiantPuppet` (dev) | Pantin pour RouteShot. |

### 4.1 Apparence (critère 1)

- `RenderPlayerEvent.Pre` en priorité `HIGH`, quand le joueur est un géant (modificateur `arene_rage_taille` présent) :
  `giantRenderer.render(joueur, lacet, partialTick, pose, buffers, lumière)`, puis `event.setCanceled(true)`.
  `RenderPlayerEvent.Post` est relancé à la main, sinon la couronne du meneur (`CommonClientParts.crown`) disparaîtrait
  d'un géant. Le tremblement de la batte (`BatClientParts.shakeBodyStart`, en `LOWEST` sans `receiveCanceled`) ne
  s'empile pas.
- Taille : `GeoReplacedEntityRenderer` applique déjà `LivingEntity.getScale()`, donc ×1,5 (ou moins sous un plafond,
  `RageScale`) sans code de plus. Il gère aussi la pose `SLEEPING` et l'invisibilité. Un géant couché (forme de nage
  forcée, s'il prend un marteau d'un autre géant) est tourné dans `applyRotations`.
- Texture :
  - modèle en UV par face, `texture_width/height = 64` ;
  - chaque face pointe sur la zone du skin 64×64 de sa partie, étirée (§5.2) ;
  - un seul mapping, celui des bras larges : un skin fin montre une colonne de 1 px de travers, défaut accepté par la
    fiche ;
  - rendu `entityTranslucent(skin)`, comme le joueur vanilla, pour que les calques (chapeau, veste, manches) gardent
    leur transparence.
- Ni armure ni objet : le moteur GeckoLib ne dessine que le modèle, aucun calque d'objet n'est ajouté.
  `RenderHandEvent` est annulé pendant la Rage.
- **Vue 3e personne** : quand le joueur local devient géant, la vue d'avant est retenue. Si elle était à la 1re
  personne, on passe en `THIRD_PERSON_BACK`. Toute tentative de revenir à la 1re personne pendant la Rage est
  ramenée. La vue d'avant est rendue à la fin, seulement si on l'avait changée. Shoulder Surfing travaille déjà en
  `THIRD_PERSON_BACK` : on n'y touche pas.
- Hors Rage, aucun code ne s'exécute (garde sur le modificateur en tête de chaque écouteur).

### 4.2 Animations (critère 2)

| Contrôleur | Animation | Déclenchement |
|---|---|---|
| `locomotion` (transition 4) | `repos` (boucle), `marche` (boucle) | `state.isMoving()` |
| `action` (transition 2) | `charge` (boucle : bras au-dessus de la tête, mains jointes en un poing) | état : charge en cours |
| | `frappe` (une fois, puis tenue jusqu'au souffle) | `triggerableAnim` à la réception de `SLAM` |
| | `souffle` (boucle, 1 s : épaules qui montent et descendent, bras ballants) | état : souffle en cours |
| | `balayage_droit_1`, `balayage_droit_2`, `balayage_gauche_1`, `balayage_gauche_2` (une fois, environ 0,5 s) | `triggerableAnim` à la réception de `SWEEP` (côté, variante tirés par le serveur) |

Les déclenchements sont lancés **côté client**, par `GeoReplacedEntity.triggerAnim(entité, …)` qui joue en local sur un
client. Aucun enregistrement de synchronisation GeckoLib n'est nécessaire, le paquet du mod suffit. Nommage
`animation.geant.<nom>`, sur le modèle d'`EntArcher`.

### 4.3 Poings qui brillent (critère 5)

`GiantGlowLayer` reprend les seuils de `BatGauge.color` : blanc sous 0,5, jaune dès 0,5, rouge à 1.
- Calque émissif GeckoLib sur les os des mains.
- `AutoGlowingGeoLayer` ne convient pas : il dérive un masque `_glowmask` de la texture du modèle, et notre texture est
  le skin du joueur, dynamique.
- La lueur utilise `textures/entity/geant/lueur.png`, un carré blanc fait par nous. Intensité alpha montant avec la
  charge, pulsation au rouge.

### 4.4 Entrées et inventaire grisé (critères 3, 4, 5)

`GiantInput`, seulement quand le joueur local est un géant :
- `InputEvent.InteractionKeyMappingTriggered`, attaque : **toujours annulée en silence** (`setSwingHand(false)`), sans
  rien envoyer. Le `continueAttack` de vanilla la redéclenche à chaque tick tant qu'on vise un bloc (fréquent avec la
  caméra à l'épaule tournée vers le sol) : envoyer là donnerait 20 paquets par seconde et un balayage automatique ;
- `SWEEP` part **à l'appui seulement** : `InputEvent.MouseButton.Pre` / `InputEvent.Key` en action `PRESS` quand
  `keyAttack.isActiveAndMatches(touche)`, aucun écran ouvert. Un clic = un balayage ;
- `InteractionKeyMappingTriggered`, usage : annulé, **sauf** si la cible visée est une `ArenaCrateEntity` (ouverture de
  caisse) ou si le joueur est accroupi et vise un bloc (usage du bloc à main vide) ; dans ces deux cas l'usage vanilla
  part et aucune charge ne démarre (§0.7) ;
- `ClientTickEvent.Pre` : front montant de `keyUse.isDown()` → `CHARGE` (sauf dans les deux cas ci-dessus), front
  descendant → `RELEASE`, **seulement si un CHARGE a été envoyé** (écran ouvert ou fin de Rage pendant la charge :
  `RELEASE` aussi) ;
- molette (`InputEvent.MouseScrollingEvent`) et touches 1 à 9 bloquées : la case vide reste sélectionnée (le serveur la
  remet de toute façon) ;
- victime couchée (`ArenaStunPayload` sur soi) : `MovementInputUpdateEvent` met tout à zéro, comme
  `BatClientParts.holdInputs`, et `CalculatePlayerTurnEvent` met la sensibilité de la souris à zéro (regard bloqué,
  §0). Étourdie non couchée : seulement `jumping = false`. Le serveur applique déjà les attributs, ceci évite le saut
  fantôme côté client. Un `ArenaStunPayload(ticks = 0)` efface tout aussitôt.

`GiantHotbarLayer` : calque `registerAbove(VanillaGuiLayers.HOTBAR)` qui pose un voile gris (`0xA0303030`) sur chaque
case non vide de la barre pendant la Rage, et sur la case de main gauche si elle est affichée. Mêmes coordonnées que la
barre vanilla (`largeur/2 − 91 + 3 + i×20`, `hauteur − 19` ; main gauche à `largeur/2 − 91 − 29`), donc l'échelle de
l'interface est suivie. Gardes en tête, comme la jauge de la batte : rien si `mc.options.hideGui` (F1 : un calque moddé
n'hérite pas de la condition des calques vanilla) ni si le joueur est spectateur (pas de barre).

### 4.5 Onde de blocs (critère 5)

`GiantWave` (pur, JUnit) calcule, à partir de l'origine, du lacet, de `SLAM_RANGE` et de `SLAM_HALF_ANGLE_DEG` :
- les colonnes (x, z) du cône (même fonction que le serveur : `GiantNumbers.inSlamCone`) ;
- pour chacune, le délai `distance / WAVE_SPEED` (0,6 bloc/tick : l'onde traverse 6 blocs en 10 ticks) ;
- la hauteur `sin(π·t)·WAVE_HEIGHT[palier]` sur `WAVE_RISE_TICKS = 6`.

`GiantWaveFx` cherche, pour chaque colonne, le bloc plein le plus haut entre pieds − 2 et pieds, puis le redessine
soulevé :
- `BlockRenderDispatcher.renderSingleBlock` à `RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS` ;
- légèrement réduit (0,98) pour ne pas scintiller avec le vrai bloc ;
- avec une gerbe de particules `BLOCK` du même bloc.

**Rien n'est cassé ni déplacé** : le monde n'est jamais modifié, le rendu disparaît à la fin. Si Iris dessine mal ce
rendu (§7, risque 3), les particules restent seules et suffisent comme repli.

### 4.6 Ce que voit la victime (critère 6)

`StunScreen` est un calque GUI enregistré **sous tous les autres** (`registerBelowAll`). Il applique notre `PostChain`
`interregne:shaders/post/etourdi.json` à l'image du monde, puis rebinde la cible principale. C'est le même moment que le
flou des menus de 1.21 (`GameRenderer.processBlurEffect`) :
- l'image est déjà finie, Iris et Solas compris (le passage final d'Iris a écrit dans la cible principale) ;
- notre effet s'applique **par-dessus**, sans toucher au pipeline du shader ;
- le HUD, dessiné ensuite, reste net.

Passes :
- `interregne:etourdi`, fait par nous (`shaders/program/etourdi.json/.fsh`, sommet vanilla `sobel`) : désaturation
  `Intensity × 0,75`, halo noir (vignette dont le rayon intérieur rétrécit avec `Intensity`, en coordonnées normalisées,
  donc indépendant de la taille de l'écran) ;
- deux passes du `minecraft:blur` vanilla (horizontale puis verticale), `Radius = Intensity × 6 × hauteur/1080`, donc à
  l'échelle de l'écran ;
- `Intensity` : montée en 3 ticks, palier, descente sur les 10 derniers ticks de l'étourdissement ;
- `PostChain.resize` quand la fenêtre change ; aucun appel quand `Intensity = 0`.

Couché : yeux à 0,4 du sol, grâce à la forme de nage forcée côté client (`setForcedPose` reçu par le paquet), entrées
à zéro et regard bloqué (§4.4) : la fiche veut la victime complètement immobile.

**Remise à zéro côté client.** `ClientPlayerNetworkEvent.LoggingOut` efface tout l'état client du géant : `GiantView`,
étourdissements, pantins, et la vue d'avant retenue (rendue si on l'avait changée, sinon oubliée, pour ne pas la
réappliquer à tort à la Rage suivante). La `PostChain` est fermée et recréée au rechargement des ressources
(`RegisterClientReloadListenersEvent`) et à la déconnexion.

### 4.7 Fichiers d'assets (tous dans `mod/src/main/resources/assets/interregne/`)

- `geo/entity/geant.geo.json`, `animations/entity/geant.animation.json` (export Blockbench).
- `textures/entity/geant/lueur.png` (16×16 blanc, fait par nous).
- `shaders/post/etourdi.json`, `shaders/program/etourdi.json`, `shaders/program/etourdi.fsh`.
- `lang/fr_fr.json`, `lang/en_us.json` (quelques clés).
- Source : `art/geant/geant.bbmodel`, plus les rendus de contrôle dans `art/geant/rendus/`.

### 4.8 Pantin de capture (dev, pour RouteShot)

- RouteShot filme avec la caméra du joueur local, qui ne peut pas être lui-même le géant filmé de face.
- `/arene dev geant <x> <y> <z> <lacet> <etat>` (états : `repos`, `marche`, `charge-blanc`, `charge-jaune`,
  `charge-rouge`, `onde`, `balayage`, `souffle`, `retirer`) envoie `ArenaGiantDevPayload` aux joueurs du niveau.
- Le client crée un `GiantPuppet extends RemotePlayer` dans le `ClientLevel`, avec un id négatif, un **UUID neuf**
  (l'`EntityLookup` du niveau refuse un doublon de celui du joueur local) et le modificateur `arene_rage_taille` posé
  localement.
- `GiantPuppet.getSkin()` est surchargé : sans `PlayerInfo`, un `RemotePlayer` rendrait le skin par défaut tiré de son
  UUID (peut-être Alex). Il rend un **skin de contrôle** fait par nous
  (`textures/entity/geant/skin_controle.png`, dev seulement) : chaque zone du 64×64 d'une couleur unie différente, avec
  une lettre (D/G, A/R) et une marque asymétrique. Une face mal mappée, inversée droite/gauche ou retournée se voit
  aussitôt sur les captures de face et de dos, ce qu'un Steve symétrique cacherait. Une option `skin=local` reprend
  le skin du joueur local pour une capture d'ambiance.
- Il est donc dessiné **par le vrai chemin** : `PlayerRenderer` → `RenderPlayerEvent.Pre` → `GiantRenderer`.
- Un second pantin `retirer` puis `normal` (sans le modificateur) sert à montrer que hors Rage, rien ne change.
- `/arene dev etourdir <x y z> <palier>` étourdit les Mannequins à cet endroit (couché au rouge), pour la capture du
  combo.

---

## 5. Modèle Blockbench (MCP)

### 5.1 Squelette et forme

Projet **neuf** dans Blockbench, au format GeckoLib/bedrock, en UV par face, texture 64×64. Les projets ouverts par
d'autres ne sont jamais fermés. Repères (mémoire `blockbench-mcp-setup`) :
- droite du personnage = −x, avant = −z ;
- `risky_eval` sans `//`, `/* */` ni `console.` ;
- rendus en vues hors écran ;
- export par `Codecs.bedrock.compile({raw:true})` et `Animator.buildFile()`.

Forme d'après `reference-silhouette.png` (forme seulement, aucun fichier repris) : brute voûtée, torse massif, petite
tête basse et avancée entre les épaules, bras énormes qui pendent jusqu'au sol, jambes courtes. Hauteur à l'échelle 1 :
environ 1,8 bloc (épaules à 1,7), pour que ×1,5 donne la taille de la boîte de la Rage (2,7). Largeur bras compris
d'environ 2 blocs. Le modèle est donc **plus large que la boîte de collision** (§7, risque 6).

```
root (pivot 0,0,0)
└─ corps (pivot bassin)          torse 20×16×12 environ, penché en avant
   ├─ tete (pivot cou)           8×8×8, bas et devant
   ├─ bras_droit (épaule)        haut de bras
   │  └─ avant_bras_droit (coude)
   │     └─ poing_droit (poignet)  gros poing, os de la lueur
   ├─ bras_gauche … └─ avant_bras_gauche … └─ poing_gauche
   ├─ jambe_droite (hanche)      courte et épaisse
   └─ jambe_gauche (hanche)
   (+ calques : chapeau, veste, manches, pantalon : cubes gonflés de 0,5, mêmes os)
```

### 5.2 Faces → zones du skin 64×64 (bras larges)

Faces : nord = avant, sud = arrière, ouest = côté droit du personnage, est = côté gauche, haut, bas.

| Partie | haut | bas | droite (ouest) | avant (nord) | gauche (est) | arrière (sud) |
|---|---|---|---|---|---|---|
| tête | 8,0 8×8 | 16,0 8×8 | 0,8 8×8 | 8,8 8×8 | 16,8 8×8 | 24,8 8×8 |
| torse | 20,16 8×4 | 28,16 8×4 | 16,20 4×12 | 20,20 8×12 | 28,20 4×12 | 32,20 8×12 |
| bras droit (3 cubes) | 44,16 4×4 | 48,16 4×4 | 40,20 4×12 | 44,20 4×12 | 48,20 4×12 | 52,20 4×12 |
| bras gauche | 36,48 4×4 | 40,48 4×4 | 32,52 4×12 | 36,52 4×12 | 40,52 4×12 | 44,52 4×12 |
| jambe droite | 4,16 4×4 | 8,16 4×4 | 0,20 4×12 | 4,20 4×12 | 8,20 4×12 | 12,20 4×12 |
| jambe gauche | 20,48 4×4 | 24,48 4×4 | 16,52 4×12 | 20,52 4×12 | 24,52 4×12 | 28,52 4×12 |

- Les bras sont en 3 cubes. Les 12 rangées des faces latérales sont partagées : rangées 0 à 4 pour le haut de bras,
  4 à 9 pour l'avant-bras, 9 à 12 pour le poing. Le poing prend aussi la zone `bas` du bras.
- Calques, au même décalage que vanilla : chapeau +32 en x sur la tête ; veste +16 en y sur le torse ; manche droite
  +16 en y ; manche gauche +16 en x ; jambière droite +16 en y ; jambière gauche −16 en x.
- Dans Blockbench, un skin vanilla par défaut sert d'aperçu seulement. Il n'est ni exporté ni versionné : en jeu, la
  texture est toujours le skin du joueur.

### 5.3 Animations

`repos`, `marche`, `balayage_droit_1`, `balayage_droit_2`, `balayage_gauche_1`, `balayage_gauche_2`, `charge`, `frappe`,
`souffle`. Les balayages balancent le bras en arc **jusqu'au ras du sol** : le geste correspond à la zone de frappe.

Preuves : planches de rendus hors écran, 3 à 5 images par animation, dans `art/geant/rendus/`.

**Si Blockbench ne répond pas** : la tâche du modèle s'arrête et c'est dit dans le rapport et les questions. Aucun
modèle n'est écrit par script en repli. Le reste du chantier (serveur, tests, écran de la victime) avance sans lui.

---

## 6. Chiffres (constantes de `GiantNumbers`, premier jet, réservés à Duncan)

| Constante | Valeur | Origine |
|---|---|---|
| `YELLOW_FROM` / plein | 0,5 / 1,0 | fiche (= `BatGauge.YELLOW_FROM`) |
| `CHARGE_SECONDS` | **5 s** pour la charge pleine, montée régulière (blanc de 0,5 à 2,5 s, jaune de 2,5 à 5 s, rouge à 5 s ; réglage `giantSlamChargeSeconds`) | Duncan 2026-12-14 (§12) ; avant : courbe de la batte, pleine en 1 s |
| `MIN_CHARGE` | 0,1 (0,5 s) | sous ce seuil, rien |
| `CHARGE_SPEED_FACTOR` | **×0,1** pendant toute la charge (réglage `giantChargeSpeed`) | Duncan 2026-12-14, « très très ralenti » |
| `SLAM_DAMAGE_WHITE` | 2 | fiche |
| `SLAM_DAMAGE_YELLOW_MIN/MAX` | 2 → 4, linéaire sur 0,5 ≤ c < 1 | fiche |
| `SLAM_DAMAGE_RED` | 6 | fiche |
| `STUN_TICKS_WHITE` | 20 | fiche (1,0 s) |
| `STUN_TICKS_YELLOW_MIN/MAX` | 30 → 40, linéaire | fiche (1,5 à 2 s) |
| `STUN_TICKS_RED` | 60 | fiche (3 s) |
| `SLOW_WHITE` / `SLOW_YELLOW` | ×0,3 / ×0,3 | fiche / **défaut, question** |
| `SLOW_RED` | ×0 (couché) | fiche |
| `SLAM_RANGE` | ~~6 blocs~~ **20 blocs** (réglage `giantSlamRange`) | Duncan 2026-12-14 (§12) |
| `SLAM_HALF_ANGLE_DEG` | ~~15 (cône de 30°)~~ **coin de 1,5 bloc de chaque côté aux pieds, ouvert de 8°** (8,6 blocs de large à 20) | §12 |
| `SLAM_HEIGHT` | 1,5 bloc | **défaut, question** (parade par le saut) |
| `BREATH_TICKS` | 20 | fiche (1 s) |
| `BREATH_SPEED_FACTOR` | ×0,4 | défaut (« lentement ») |
| `SWEEP_BASE_DAMAGE` | 5 (× 1,2 de la Rage = 6) | **défaut, question** (§0.1) |
| `SWEEP_REACH` | ~~4,0~~ **7,0 blocs** (réglage `giantSweepReach`) | Duncan 2026-12-14 (§12) |
| `SWEEP_HALF_ANGLE_DEG` | 70 | défaut |
| `SWEEP_BELOW` | 0,5 bloc sous les pieds | défaut (touche les couchés) |
| `SWEEP_PUSH_SPEED` / `_LIFT` | 0,9 / 0,45 (batte : 0,6 / 0,4) | défaut (« plus fort ») |
| `SWEEP_COOLDOWN_TICKS` | ~~12~~ **14** | longueur de l'animation, 0,7 s (§12) |
| `WAVE_SPEED` / `WAVE_HEIGHT` | ~~0,6~~ **1,2 bloc/tick** (20 blocs en 0,8 s ; le serveur frappe quand l'onde arrive) / 0,5 · 0,8 · 1,2 selon le palier | §12 |

`GiantNumbersTest` (JUnit) vérifie :
- les bornes de chaque palier (0,49 → BLANC, 0,5 → JAUNE, 0,999 → JAUNE, 1 → ROUGE) ;
- l'interpolation des dégâts et des durées ;
- `lying` vrai seulement au rouge ;
- le cône (dedans à 14°, dehors à 16°, dehors au-delà de 6 blocs, rien derrière) ;
- la zone de balayage (une boîte de couché posée au sol est dedans, une cible derrière est dehors) ;
- l'alternance des côtés ;
- la poussée le long du lacet.

`GiantWaveTest` vérifie les colonnes du cône et l'ordre des délais.

---

## 7. Risques

1. **Shoulder Surfing et un modèle plus large que la boîte.** La caméra à l'épaule (environ 0,75 bloc à droite) peut
   tomber dans le bras droit du géant (environ 1,5 bloc de demi-largeur à ×1,5). Shoulder Surfing rend le joueur
   transparent quand la caméra est proche, mais par son propre chemin de rendu, que notre moteur contourne.
   Vérification : RouteShot en vue à l'épaule. Si la vue est bouchée, deux pistes : effacer le modèle quand la caméra est
   à moins de N blocs (alpha dans `getRenderColor`, pour le joueur local seulement), ou écarter la caméra par l'API de
   Shoulder Surfing. → si c'est visible, question pour Duncan (fiche : décision réservée).
2. **Solas et l'écran de la victime.** Le post-effet passe après la composition d'Iris (§4.6), donc il ne doit rien
   casser. C'est à prouver par une capture UiShot avec Iris et Solas actifs (`run/client/config/iris.properties`
   modifié le temps d'un client, puis remis), si le pack est bien installé par `syncEnv` dans le worktree. Sinon, le
   rapport le dit.
3. **Blocs soulevés sous Iris.** Un rendu de bloc dans `RenderLevelStageEvent` peut être éclairé de travers par un shader
   (comme le faisceau de la couronne, qui passe en additif pour cette raison). Le repli est déjà prévu : les particules
   seules. Vérification RouteShot avec le shader si le point 2 le permet.
4. **Forme de nage forcée côté client.** `forcedPose` n'est pas synchronisé, et chaque client recalcule la pose des
   joueurs. D'où le paquet `ArenaStunPayload` pour tous ceux qui voient la victime. Une victime entrée dans la portée en
   cours d'étourdissement est vue debout jusqu'à la fin (3 s au plus). Accepté.
5. **Recul vanilla de `hurt`.** `LivingEntity.hurt` pousse la victime de 0,4. Le marteau l'annule
   (`LivingKnockBackEvent` sous drapeau), le balayage l'écrase en fixant la vitesse ensuite, comme la batte. Le
   GameTest du marteau vérifie que la vitesse horizontale reste presque nulle.
6. **Boîte de collision.** Visuellement le géant fait 3 blocs de large, mais sa boîte reste celle du joueur ×1,5
   (0,9 bloc). Les flèches traversent les bras. C'est le choix de la fiche (taille de la Rage inchangée) ; le rapport le
   signale.
7. **Batte et Rage en même temps.** Traité au §2.3 (la batte reste dans sa case, grisée, sans être mise de côté). Testé
   par un GameTest d'inventaire avec une batte.
8. **Images d'invulnérabilité.** `invulnerableTime = 0` avant chaque coup du géant : un balayage juste après un autre
   coup porte quand même. C'est voulu (le balayage a déjà sa recharge de 12 ticks).
9. **Pantin client (RouteShot).** Une entité ajoutée seulement côté client doit être retirée proprement (au changement
   de niveau, à `retirer`, au départ du monde). Code de dev seulement, jamais appelé hors commande dev.
10. **`playeranimator`** est présent : il agit sur `PlayerModel`, que nous ne dessinons plus pendant la Rage. Aucun
    conflit attendu.
11. **Nom au-dessus de la tête.** `GeoReplacedEntityRenderer` dessine le nom avec ses propres règles. À vérifier sur la
    capture de face, puis aligner sur `PlayerRenderer` s'il manque.

---

## 8. Points d'extension utilisés (aucun nouveau mécanisme global)

- `ArenaSessions.addDeathHook` / `addExitHook` ; `ArenaRegistries` / `ArenaClientParts` ; `ArenaNetwork`.
- `ArenaCommands.addDev` (commandes dev). `ArenaCombat` et `ArenaKillCredit` sont utilisés tels quels, en passant par
  `hurt(playerAttack(…))`.
- Événements NeoForge : `RenderPlayerEvent.Pre/Post`, `RenderHandEvent`, `RenderLevelStageEvent`,
  `RegisterGuiLayersEvent`, `InputEvent.*`, `MovementInputUpdateEvent`, `ClientTickEvent`, `ViewportEvent` (aucun
  besoin a priori), `PlayerInteractEvent.*`, `AttackEntityEvent`, `LivingEntityUseItemEvent.Start`,
  `LivingKnockBackEvent`, `ServerTickEvent.Post`, `ServerStoppedEvent`, `EntityRenderersEvent.AddLayers`.
- UiShot : nouvelle classe `client/dev/arena/GiantShots`, branchée dans `ArenaShots.add(…)` comme `BatShots`.
- RouteShot : nouveau fichier de poses `mod/tools/captures-arenes/piege-geant.txt`, au format `#! passe|…` de
  `piege-objets.txt`, lancé par `atelier/scripts/controle-routeshot.sh` (`ARENES=piege
  POSES_FICHIER=tools/captures-arenes/piege-geant.txt`).

---

## 9. Preuve de chaque critère de « fini »

Toute tâche lourde passe par `heavy.sh`, depuis `<worktree>/mod`. Premier passage : `./gradlew syncEnv`. Clients cachés
et muets (`soundCategory_master:0.0` dans `run/client/options.txt`, valeur remise après). `.claude/testing.flag` est
levé pendant clients et GameTests.

| # | Critère | Preuve | Comment |
|---|---|---|---|
| 1 | Apparence, skin, pas d'objet, 3e personne, rien hors Rage | RouteShot `geant-face`, `geant-dos`, `geant-normal` (pantin sans Rage, rendu vanilla) ; UiShot `arene-geant-vue` (joueur local géant : vue passée en 3e personne, aucune main en 1re) | passes dans `piege-geant.txt` ; `GiantShots` |
| 2 | Modèle et animations | rendus Blockbench hors écran de chaque animation (`art/geant/rendus/`) ; RouteShot `geant-marche`, `geant-balayage` (rafale), `geant-charge-*`, `geant-onde`, `geant-souffle` | MCP Blockbench ; passes RouteShot |
| 3 | Inventaire | GameTest `ArenaGiantTests.rageEmptiesTheHandRefusesItemsAndGivesBack` : case vide choisie ; barre pleine → objet mis de côté, case vide ; main gauche mise de côté ; `useItem` refusé ; `attack` sans dégâts ; fin de Rage (`ArenaBonuses.advanceForTest`) → objets rendus dans leurs cases ; Rage appliquée deux fois → objet rendu une fois, rien de perdu ; case reprise entre-temps → objet ailleurs ou au sol, jamais perdu ; batte déjà en main au début, et batte reçue en pleine Rage (`ArenaBat.give`) → autre case vide sélectionnée. GameTest `aGiantCannotCastSpells` (`SpellExecution.performSpell` : aucun projectile, aucune recharge). UiShot `arene-geant-barre` (barre grisée, aux 3 tailles) | GameTests ; UiShot |
| 4 | Balayage | GameTest `sweepAlternatesHitsInTheArcAndPushesHarderThanTheBat` (côtés D/G, dégâts = `SWEEP_BASE_DAMAGE × 1,2`, vitesse fixée = `SWEEP_PUSH_SPEED`, rien derrière) ; GameTest `sweepReachesADummyLyingOnTheGround` (Mannequin couché d'office, touché) | GameTests |
| 5 | Marteau-pilon | JUnit `GiantNumbersTest` (paliers, dégâts, durées, cône) ; GameTests `slamWhite…`, `slamYellow…`, `slamRed…` sur un joueur victime **sans armure** (armure du kit retirée : les chiffres sont avant armure, §0.9) : dégâts, durée, modificateur de vitesse (×0,3 / ×0,3 / ×0), saut à 0, couché seulement au rouge (lu par `ArenaStun.lying` et `getForcedPose()`, le joueur factice ne tiquant pas), vitesse horizontale presque nulle (aucune projection), crédit (`ArenaKillCredit` dernier coup = le géant), cible hors cône non touchée ; GameTest `aLethalSlamDoesNotStunTheDead` (victime à 1 PV : morte d'arène, aucun modificateur `arene_etourdi_*`, pas de pose forcée, aucune entrée dans `ArenaStun` ; idem sur un Mannequin) ; GameTest `releaseWithoutAcceptedChargeDoesNothing` (RELEASE pendant le souffle et sans CHARGE : aucun coup) ; RouteShot `geant-charge-blanc/jaune/rouge` (poings) et `geant-onde` | JUnit ; GameTests ; RouteShot |
| 6 | Écran de la victime | UiShot `arene-etourdi` (blanc, intensité pleine), `arene-etourdi-fin` (en fondu), `arene-etourdi-couche` (rouge : yeux au sol), aux 3 tailles par défaut, dont `1553x1011@4`. Second passage avec Iris et Solas actifs si le pack est là, sinon le rapport le dit | UiShot (`GiantShots`) |
| 7 | Combo | GameTest `redSlamLaysTheDummyDownThenASweepHitsItOnTheGround` : Mannequin (chunks forcés, `Scaffold.keepTicking`), marteau rouge → `ArenaStun.lying`, boîte basse ; souffle attendu ; balayage → touché, vie en baisse ; RouteShot `geant-combo` | GameTests ; RouteShot |
| 8 | Souffle | GameTest `afterTheSlamTheGiantCatchesItsBreathForOneSecond` : balayage et charge refusés pendant 20 ticks, modificateur `arene_geant_souffle` présent, puis absent et balayage accepté au tick 21 ; RouteShot `geant-souffle` (animation et particules) | GameTests ; RouteShot |
| 9 | Contrôles | `./gradlew build`, `./gradlew test`, `./gradlew runGameTestServer` (un passage pendant le chantier, `tools/gametest_repete.sh 3` au contrôle final), RouteShot complet, UiShot de chaque HUD changé (barre grisée, écran de la victime), `./gradlew checkEnv` sans `PROBLÈME` | `heavy.sh` |

GameTests sur le modèle de `ArenaBatTests` :
- `openPlain`, `fighter`, `faceOff`, `Scaffold` (repris ou partagés) ;
- un lot (`batch`) par test qui frappe, comme pour la batte ;
- tout se passe dans la boîte de l'arène : `ArenaBounds` tuerait le joueur de test ;
- `server.setPvpAllowed(true)` ;
- armure de la victime retirée avant les tests de dégâts exacts ;
- la charge est forcée par `ArenaGiant.chargeForTest(joueur, ticks)` (début reculé de N ticks), puis
  `ArenaGiant.release`, donc par le même chemin que le paquet.

Ce que les preuves ne couvrent pas, et que le rapport dira : le ressenti des clics, de la caméra à l'épaule avec un vrai
joueur et du combo en vrai 1 contre 1 reste à tester à la main par Duncan. « Fini » ne veut pas dire « testé en jeu par
un humain ».

---

## 10. Découpage proposé pour l'implémentation (vagues)

1. **Vague A, en parallèle** :
   - A1 : modèle Blockbench (MCP), export et rendus ;
   - A2 : serveur (`GiantNumbers` + JUnit, `ArenaStun`, `ArenaGiant`, paquets, `ArenaBonuses`, `ArenaMannequin`), puis
     `compileJava` et JUnit ciblé ;
   - A3 : écran de la victime (shaders, `StunScreen`) et barre grisée.
2. **Vague B** :
   - B1 : rendu client (`GiantRenderer`, `GiantModel`, `GiantGlowLayer`, caméra, entrées), une fois l'export A1 fait ;
   - B2 : GameTests (`ArenaGiantTests`), un passage `runGameTestServer`.
3. **Vague C** : onde (`GiantWave` + Fx), pantin dev, `GiantShots`, `piege-geant.txt`, puis un client UiShot et un client
   RouteShot.
4. **Contrôle** : build, test, `gametest_repete.sh 3`, captures, `checkEnv`, rapport.

Fichiers touchés :
- nouveaux : environ 20 classes ou ressources listées aux §2.1, §4 et §4.7 ;
- modifiés : `ArenaBonuses` (appels + hauteur de base), `TenebresParts` (`heard` public), `ArenaMannequin`, `MannequinClientParts`, `ArenaNetwork`, `ArenaRegistries`,
  `ArenaClientParts`, `ArenaShots`, `lang/*.json` ;
- tests : `src/test/java/.../arena/GiantNumbersTest`, `GiantWaveTest`, `dev/gametest/ArenaGiantTests`.

Aucune modification de `neo_version`, de GeckoLib, de la batte (le filtre de cibles est recopié dans `ArenaGiant`), ni
de la durée, de la taille ou des sons de la Rage. Seul changement au calcul de la Rage : la hauteur de base lue sur la
pose debout (§2.2), qui ne change rien hors du cas « géant couché ».

Le découpage en tâches de l'implémentation est celui de la sortie structurée de la phase de conception révisée ; les
vagues ci-dessus en donnent l'esprit.

---

## 11. Révision après critique

Vingt et une critiques reçues. Toutes vérifiées dans le code (sources du mod et de Spell Engine) ; aucune n'est fausse. Deux
sont des doublons (étourdissement après un coup mortel ; clic droit contre usage des blocs). Ce que chacune change :

| # | Critique | Verdict | Où c'est corrigé |
|---|---|---|---|
| 1 | `release` sans garde : marteau rouge gratuit pendant le souffle | juste | §2.3 Marteau, §4.4 (RELEASE seulement après un CHARGE), GameTest `releaseWithoutAcceptedChargeDoesNothing` |
| 2, 13 | Étourdissement et poussée appliqués à un mort (mort d'arène pendant `hurt`) | juste (doublon) | §2.1 `ArenaStun`, §2.3 Balayage et Marteau, GameTest `aLethalSlamDoesNotStunTheDead` |
| 3, 18 | Clic droit : charge contre portes et caisses (les caisses sont des entités) | juste (doublon) | §0.7 (défaut + question), §2.3 refus, §4.4 |
| 4 | Pas de fin anticipée côté client | juste | `ArenaStunPayload(ticks = 0)`, §2.1, §4.4 |
| 5 | `continueAttack` : un SWEEP par tick | juste | §4.4 (SWEEP à l'appui seulement) |
| 6 | Barre grisée visible sous F1 | juste | §4.4 (gardes `hideGui` et spectateur) |
| 7 | Géant couché qui échappe au plafond de la Rage | juste ; correctif « pose debout » retenu, « interdire de coucher un géant » écarté (règle de jeu en plus) | §2.2 `ArenaBonuses` |
| 8 | Rage reprise : objets mis de côté effacés ; rendu dans une case occupée | juste ; objet lâché au sol plutôt que perdu | §2.3 Inventaire, GameTest inventaire |
| 9 | Pas de remise à zéro client à la déconnexion | juste | §4.6 Remise à zéro |
| 10 | Usage d'objet en cours pas coupé | juste | §2.1 `ArenaStun` (`stopUsingItem`), §2.3 `onRageStart` |
| 11 | Cycle de vie de l'étourdissement d'un Mannequin | juste | §2.1 `ArenaStun` (clé du niveau, purge) |
| 12 | Coups du géant silencieux dans les Ténèbres | juste | §2.2 `TenebresParts`, §2.3 |
| 14 | Sorts Spell Engine et main gauche | juste (vérifié : `performSpell` appelle `SpellCasting.attempt`, qui lit `CASTING_ATTEMPT`) | §0.8 (question), §2.3, GameTest `aGiantCannotCastSpells` |
| 15 | Joueurs factices sans tick : pose forcée non appliquée | juste | §2.1 (`setPose` + `refreshDimensions`), §9 |
| 16 | Dégâts exacts contre une armure de cuir | juste | §0.9 (question), §9 (victime sans armure) |
| 17 | Batte reçue en pleine Rage | juste ; écart restant dit (batte en main si aucune case vide) | §2.3 Batte, GameTest inventaire |
| 19 | Règles de jeu ajoutées sans question | juste | §0 (liste des règles ajoutées, toutes en questions), regard bloqué |
| 20 | Pantin : UUID en double, skin par défaut, preuve faible | juste | §4.8 (UUID neuf, skin de contrôle) |
| 21 | Filtre de cibles partagé : touche la batte | juste | §2.3 (filtre recopié), §10 |

---

## 12. Retours de Duncan du 2026-12-14

Quatre retours, puis deux précisions. Son modèle de ressenti est Urgot (League of Legends) : un colosse lourd, des élans
lents mais qui portent loin. Aucune capacité n'a été ajoutée.

| Retour | Ce qui change |
|---|---|
| « bug de texture sur le modèle 3D » | Cause : le modèle n'avait que des bras **larges** (4 px). Le joueur de Duncan a le skin par défaut Efe, qui a des bras **fins** (3 px). Les faces des bras lisaient donc les mauvaises colonnes du skin, et le dos lisait des colonnes transparentes. Le rendu translucide ne cache pas les faces arrière : on voyait l'intérieur des membres à travers ces trous. Correctif : une seconde géométrie `geant_fin.geo.json` (source `art/geant/geant_fin.bbmodel`), choisie par `GiantModel` quand le skin a des bras fins. |
| « 1,5 fois plus grand » | `rageScale` 1,5 → 2,25 → **2,2** (boîte 1,32 × 3,96 : 2,25 et ses 4,05 blocs ne passaient plus les portes de 4 blocs ; Duncan, 2026-12-15 : « Oui, passe-le à 3,96 »). La caméra du géant (`GiantCamera`) suit la taille. Sous un plafond, le géant ne grandit que jusqu'à la hauteur libre (`RageScale`). S'il marche ensuite vers un passage plus bas ou plus étroit que lui, il est **bloqué** : il ne rétrécit pas en y entrant. La mesure arène par arène se lance avec `/arene dev gabarit tout`. |
| « la range et l'animation des balayages doit avoir plus de distance » | Portée 4 → **7 blocs** (`giantSweepReach`). Les 4 animations de balayage ont été refaites dans Blockbench, sur 0,7 s : armé lent jusqu'à 0,28 s, puis le bras s'étire (×1,5), le buste plonge en avant et une jambe avance. Le poing va à environ 7,5 blocs. Un arc de traits suit le coup jusqu'à 7 blocs. |
| « marteau pilon : effet sur au moins 20 blocs devant, très très ralenti pendant le chargement » ; « 5 secondes pour arriver au maximum » | L'onde va à **20 blocs** (`giantSlamRange`), dans un coin qui fait 1,5 bloc de chaque côté aux pieds et s'ouvre de 8°. Elle avance à 1,2 bloc/tick : le serveur frappe chaque cible quand l'onde l'atteint. Lenteur, étourdissement et mise à terre valent sur toute la longueur. Aucun bloc du monde n'est touché. La charge pleine prend **5 s** (`giantSlamChargeSeconds`) : rien avant 0,5 s, blanc jusqu'à 2,5 s, jaune ensuite, rouge à 5 s. Pendant toute la charge, le géant avance à **×0,1** (`giantChargeSpeed`). |

Outils de test :
- **Skins du pantin** : `/arene dev geant <pos> <lacet> <état> [skin]`, avec un skin parmi `test-large`, `test-fin`, `steve-large`, `alex-fin`, `efe-fin`, etc. Les skins de test viennent de `mod/tools/skins_test_geant.py`. Ajouter `-ancien` au nom force les bras larges, pour revoir le défaut d'avant.
- **Poses de capture** : `tools/captures-arenes/piege-geant-skins.txt` et `piege-geant-retours.txt`.
- **GameTests** : `theGiantIsHalfAsTallAgain…`, `theSweepReachesSevenBlocks`, `theHammerWaveGoesTwentyBlocks…`, `whileChargingTheGiantIsVeryVerySlow`.

### Mesure : où le géant à 2,25 ne passe plus (2026-12-14)

Mesuré avec `/arene dev gabarit tout`, dans les 7 arènes posées, avec les vraies formes de collision. La marche part des
apparitions et des socles. Elle fait des pas de 0,6 et des sauts de 1,25, avec une chute de 12 blocs au plus, sur une
grille d'un demi-bloc. On compare la boîte 0,9 × 2,7 (taille 1,5) à la boîte 1,35 × 4,05 (taille 2,25). Le rapport
complet est dans `interregne/gabarit-geant.txt`, avec un CSV par arène.

Quasiment toutes les portes et tous les passages couverts des arènes font **4 blocs de haut** (parfois 3). Le géant à
2,25 mesure 4,05 blocs : il s'arrête devant. À 1,5, il mesurait 2,7 et passait partout.

| Arène | Sol perdu (sur le sol atteint à 1,5) | Où |
|---|---|---|
| Abysses | presque tout depuis les apparitions (249 m² atteints à 2,25, contre 6 956 à 1,5) | les sorties des tours d'apparition (y 117) et les accès aux îlots de cristal ont un plafond de 4,0. Le socle de gros bonus (-1, 88, -50) a 4,0 blocs libres : le géant n'y prend que la taille 2,19 |
| Croissant | 917 m² sur 8 154 | les galeries ouest (x -25 à -15), dont les portes ont un plafond de 3,0. Le socle de gros bonus (20, 88, 21) mesure 0 bloc libre : chiffre à vérifier en jeu |
| Feu | 2 047 sur 8 795 | le sous-sol (y 65 à 76) derrière des portes de 3,0, et un passage de moins de 1,35 bloc de large à l'ouest |
| Jungle | 701 sur 5 048 | des cabanes et des passerelles couvertes à 3,0 |
| Piège | 1 351 sur 9 425 | les quatre salles d'angle (portes de 3,0) et les accès aux terrasses (4,0) |
| Portes | 765 sur 7 207 | les salles couvertes à 4,0 (dont x 15 à 29, z 11 à 23) et les quatre coins |
| Ténèbres | 733 sur 6 175 | les couloirs couverts à 3,5–4,0 |

Sous un plafond bas, la taille que le géant atteint dépend de la hauteur libre au-dessus de lui (`RageScale`), et elle
baisse dès qu'il passe sous un plafond plus bas. En revanche, il ne peut pas **entrer** dans un passage plus bas que lui :
sa tête bute contre le linteau avant d'être dessous, et la collision l'arrête. Il ne rétrécit donc pas pour y entrer.

### Mesure à 2,2 (2026-12-15, après « Oui, passe-le à 3,96 »)

Même mesure, avec une boîte de 1,32 × 3,96. Les portes de 4 blocs passent toutes, et le géant sort des tours
d'apparition des Abysses. Ce qui l'arrête encore : les passages de **3 blocs** de haut (parfois 2,94 ou 3,5), et quelques
passages de **moins de 1,32 bloc** de large.

| Arène | Sol perdu (sur le sol atteint à 1,5) | Où il s'arrête encore |
|---|---|---|
| Abysses | 959 m² sur 6 956 (6 638 à 2,25) | l'allée de la niche du gros bonus (x -2,5 à 2,5, z -48), trop étroite ; des passages de 3 blocs de haut (x -34 à -26, z -30 à -22 ; vers z 7 à 12 sous l'anneau central) |
| Croissant | 843 sur 8 154 | les galeries ouest (x -25 à -15), plafond à 3 ; les escaliers des tours (x -2,5 à 3,5, z -49 à -33, et symétriques), trop étroits |
| Feu | 1 438 sur 8 795 | des passages de 3 blocs vers le sous-sol ; des passages de moins de 1,32 bloc à l'ouest (x -28 à -24, z -6 à 0) et à l'est (x 46 à 47, z 5 à 11) |
| Jungle | 600 sur 5 048 | des cabanes et des passerelles couvertes, plafond à 2,94–3 |
| Piège | 673 sur 9 425 | les portes de 3 blocs des salles en croix (x ±22 à 26, z ±9 à 11 ; x ±10, z ±22 à 25) |
| Portes | 423 sur 7 207 | les quatre réduits des coins (plafond à 3) ; quelques passages de moins de 1,32 bloc |
| Ténèbres | 267 sur 6 175 | les couloirs nord et sud (x -2,5 à 2,5, z ±22 à 33), plafond à 3,5–3,94 |

Le socle du gros bonus du Croissant (20, 88, 21) mesure 0 bloc libre au-dessus : chiffre à vérifier en jeu.
