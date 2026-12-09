# Conception du chantier /oneshot `arenes-gameplay` : gimmicks, 7 arènes reconstruites, zones sûres en hauteur, nouveaux objets

Référence : fiche `.claude/oneshot/arenes-gameplay/fiche.md`. Ce document dit **quoi** (le jeu), **comment** (le code et les builds), **où ça peut casser** et **comment chaque critère de « fini » sera prouvé**. Il se termine par le découpage en tâches (16 au plus, sans fichier commun dans une même vague) et les questions réservées à Duncan.

Boussole appliquée à chaque choix : *est-ce que ça rend la minute de jeu plus intense, plus lisible et plus gratifiante ?* Concrètement : retour visuel et sonore à chaque action, déplacement rapide et vertical, retournements (prime, événements), moments visibles par toute l'arène, jamais de temps mort de plus de 8 s entre l'apparition et le premier contact.

Personne n'a joué à ce qui est décrit ici : tout reste à valider en jeu par Duncan.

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
| **Zones sûres en hauteur** (4 par arène) | balcon fermé en surplomb, guichet et guichetier dedans, aucun dégât ni tir, sortie par tremplin, éjection au bout de 20 s, impossible d'y remonter | `arena/ArenaSafeZones`, `arena/ArenaLaunch` |
| **Tremplins** | dalle qui projette sur une trajectoire calculée vers un point d'atterrissage, atterrissage sans dégât de chute | `arena/ArenaLaunch`, bloc `interregne:arena_launchpad` |
| **Grappin partout** | chaque joueur a le grappin du mod `donjon`, points d'ancrage répartis dans les 7 arènes | `arena/ArenaEquipment`, champ `equipement` |
| **Objectifs** | « roi de la colline » (zone à tenir), relique à porter, porte à franchir : flèche au bord de l'écran, barre de capture, annonce à toute l'arène | `arena/objective/` |
| **Prime sur le leader** | le joueur en série de 5 ou plus porte une couronne visible de partout ; l'abattre paie un objectif et l'annonce à tous | `arena/ArenaBounty` |
| **Récompenses de série** | à 3, 5 et 7 kills d'affilée, un bonus immédiat (Hâte, cristal plein, Bouclier) | `arena/ArenaStreakRewards` |
| **Éclats de vie** | chaque victime lâche un éclat qui rend 4 points de vie au premier qui passe dessus | `arena/ArenaLifeShards`, entité `arena_life_shard` |
| **Marqueur de touche et son de kill** | croix sur le viseur à chaque coup porté, son « ding » distinct au kill | `network/ArenaHitPayload`, `client/arena/parts/HitMarkerParts` |
| **Pièges activables** | consoles à levier qui déclenchent un piège à distance (trappe, marteau, fléchettes, gaz, ressort), avec 1 s de signal rouge avant l'effet ; kill crédité à qui a tiré le levier | `arena/ArenaTraps`, bloc `interregne:arena_console` |
| **Frénésie** | événement commun annoncé : 15 s de munitions pleines et recharges à zéro | `arena/gimmick/ArenaFrenzy` |
| **7 gimmicks** | une règle permanente, un événement périodique annoncé, un objectif par arène (§4) | `arena/gimmick/<Id>Gimmick`, `client/arena/gimmick/<Id>Fx` |
| **7 builds reconstruits** | générateurs Python versionnés, `.nbt` dans le mod, `arene/<id>.json` complets et actifs | `atelier/scripts/arene_pvp_<id>.py` |
| **Modèles Blockbench** | batte, socle, cristaux, coffre, bannière, guichetier, tremplin, console, relique, éclat de vie, couronne, bombe de lave | `art/arene/*.bbmodel`, `assets/interregne/…` |
| **Défauts des lots 1 à 4** | les 6 de la fiche | classes existantes concernées (§8) |

Les **montants d'Influence** nouveaux (prime, objectifs) sont des valeurs provisoires dans `Config` (§10), à valider par Duncan.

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
    default void tick(ServerLevel level, ArenaDefinition arena, ArenaLayout layout, List<ServerPlayer> players) {}
    List<ArenaEventSpec> events();                          // événements périodiques (id, période, préavis, durée)
    default void onEventPhase(ServerLevel level, ArenaDefinition arena, ArenaLayout layout, String event, Phase phase) {}
    default void devTrigger(ServerLevel level, ArenaDefinition arena, ArenaLayout layout, String what) {} // /arene dev evenement
}
```

- `arena/gimmick/Gimmicks` : table `type → instance`, écrite **une fois** par la tâche Fondations avec les 7 types (`glace`, `feu`, `jungle`, `piege`, `portes`, `tenebres`, `abysses`) pointant sur des classes **vides** que chaque tâche d'arène remplit. Branchée sur `ArenaRuntime` (crochets d'ouverture/fermeture, minuterie) par Fondations ; les tâches d'arène n'éditent que leur classe.
- `arena/gimmick/ArenaEvents` : l'ordonnanceur commun. Pour l'arène ouverte, il tient un calendrier : **préavis** (5 s, annonce + compte à rebours + son grave), **actif** (durée), **repos** (période ± 20 %, tirée au hasard). Deux événements ne se chevauchent jamais (l'événement d'arène et la Frénésie commune passent l'un après l'autre). Il pousse l'état au HUD et appelle `onEventPhase`. Logique pure (`ArenaEventClock`) testée en JUnit.
- Ce que les gimmicks touchent dans le monde (lave qui monte, planchers de trappe, lumière) est **noté et remis** dans `onClose` ; l'arène est de toute façon reposée à chaque ouverture (filet de sécurité existant).
- Écouteurs propres à un gimmick (recul de la Glace, contact de la lave…) : `@EventBusSubscriber` dans la classe du gimmick elle-même, avec une garde « l'arène ouverte est la mienne et la victime est en partie ». Aucun fichier partagé à éditer.

### 2.3 Règles de dégâts : un point d'accroche dans `ArenaCombat`

Fondations ajoute à `ArenaCombat.onIncomingDamage`, après les gardes existantes, un appel à **`ArenaDamageRules.cancel(victim, author, source)`** : une liste de prédicats inscrits par les fonctionnalités (zones sûres, pièges, gimmicks). Ainsi la tâche « zones sûres » n'édite pas `ArenaCombat`. Même principe pour un multiplicateur de dégâts (`ArenaDamageRules.scale`) utilisé par la Forge du Feu.

### 2.4 Objectifs : `arena/objective/`

- `ArenaObjectives` lit `layout.objectifs()` et gère les objectifs **actifs** de l'arène ouverte. Trois types, assez pour les 7 arènes :
  - **`zone`** (roi de la colline) : cylindre (centre, rayon, hauteur). Un seul camp dedans : la barre monte (`captureSeconds`, adapté au nombre de joueurs, §6) ; deux camps : **contestée**, la barre gèle et clignote ; personne : elle redescend lentement. Capture : annonce à toute l'arène (« Le Brasier est à Duncan »), `ArenaScoring.objective(joueur, id, points)` pour chaque joueur du camp présent, effet propre à l'arène (§4), puis la zone se déplace vers un autre emplacement de la liste après `respawnSeconds`. Une zone non prise en 45 s se déplace aussi.
  - **`porteur`** (relique) : un objet qu'on ramasse en passant dessus ; le porteur gagne des points toutes les 5 s tenues, il est visible de tous (effet propre à l'arène), lâche la relique à sa mort (elle reste 10 s au sol puis revient à sa base).
  - **`porte`** (passage unique) : un volume qui s'ouvre à un des emplacements, le premier qui le traverse gagne (objectif + récompense) puis il se referme.
- Les objectifs se déclarent avec `id`, `type`, `positions` (une liste : l'objectif tourne entre elles), `points` (0 = `influenceObjectiveDefault`), et des options par type. Les gimmicks peuvent modifier un objectif en cours (ex. l'Orage de la Jungle frappe le porteur).
- `/arene dev objectif <id> [capturer]` fait apparaître ou capture tout de suite.

### 2.5 Réseau et HUD

- **`network/ArenaGimmickPayload`** (serveur → joueurs de la dimension), envoyé à chaque changement et au plus une fois par seconde pendant une capture : événement (id, phase, ticks restants, durée), objectifs (id, type, position, progression 0-1, camp qui tient, contestée), prime (UUID, nom, série), zone sûre du joueur (ticks avant éjection, ou -1). Les comptes à rebours sont interpolés côté client.
- **`network/ArenaHitPayload`** (serveur → frappeur) : coup porté (normal, critique, kill), pour le marqueur de touche.
- `ArenaEventPayload.Kind` gagne `OBJECTIVE`, `BOUNTY`, `EVENT`, `TRAP_KILL` (fil des kills et annonces). L'énumération est sérialisée par son rang : on **ajoute à la fin** pour ne rien décaler.
- Client : une couche **`client/arena/GimmickHudLayer`** (créée par Fondations, au-dessus de `arena_hud`) qui dessine une liste de **`HudPart`** inscrites par chaque fonctionnalité dans **son propre fichier** : `SafeZoneHud`, `ObjectiveHud`, `EventBannerHud`, `BountyHud`, `HitMarkerHud`. `ArenaHudLayer` (lots 1 à 4) n'est édité que par la tâche des défauts.
- Effets visuels propres à une arène (brouillard du Blizzard, clignotement des Ténèbres, teinte de l'Éruption) : `client/arena/gimmick/<Id>Fx`, abonnés aux événements client de NeoForge (`ViewportEvent.RenderFog`, `ComputeFogColor`, `ClientTickEvent`) avec la garde « dans l'arène `<id>` ». Un fichier par arène.

### 2.6 Sons

Tous les événements nouveaux (`arene.tremplin`, `arene.zone.repousse`, `arene.zone.ejection`, `arene.objectif.capture`, `arene.objectif.conteste`, `arene.prime`, `arene.serie.recompense`, `arene.eclat`, `arene.touche`, `arene.kill`, `arene.piege.signal`, `arene.piege.<type>`, `arene.evenement.preavis`, `arene.frenesie`, puis par arène : `arene.glace.blizzard`, `arene.feu.eruption`, `arene.feu.lave`, `arene.jungle.orage`, `arene.portes.passage`, `arene.portes.brouillage`, `arene.tenebres.panne`, `arene.tenebres.bruit`, `arene.abysses.maelstrom`, `arene.abysses.pulsation`) sont écrits **en une fois** par Fondations en tête de `sounds.json`, avec **un sous-titre chacun** (et ceux des 25 existants : défaut n° 6), pointant vers des sons du jeu de base. Rien n'est téléchargé (hors périmètre). Les clés de l'annonceuse `evenement_<id>`, `objectif_<id>`, `prime` sont réservées : texte seul tant que Duncan n'a pas de clip.

### 2.7 Commandes de développement

Chaque fonctionnalité inscrit ses sous-commandes dans `ArenaCommands.DEV` depuis ses parts : `/arene dev evenement <id> [preavis|actif|fin]`, `/arene dev objectif <id> [capturer]`, `/arene dev prime`, `/arene dev serie <n>`, `/arene dev piege <id>`, `/arene dev tremplin <n>`, `/arene dev frenesie`, `/arene dev eclat`. C'est ce qui permet les captures « gimmick en action » sans personne au clavier (RouteShot `commands=`).

---

## 3. Zones sûres en hauteur

### 3.1 En jeu

À chaque point cardinal, un **balcon fermé** en surplomb de l'arène, 10 à 16 blocs au-dessus du sol de jeu : toit, vitres sur l'arène (on voit tout, on prépare son plan), le comptoir du guichet avec son guichetier, le point d'apparition au fond. Une seule ouverture, côté arène, avec un **tremplin** au seuil. On apparaît, on choisit son kit, on saute : 2 s de vol, atterrissage au cœur de l'action, sans dégât de chute.

- **Aucun dégât, dans les deux sens** : un joueur dans la zone n'en reçoit aucun (mêlée, flèche, sort, zone d'effet, chute, piège, bombe, lave) et n'en inflige aucun.
- **Pas de tir depuis la zone** : tout projectile lancé par un joueur qui s'y trouve est retiré à sa création (flèche, trident, boule de sort, crochet du grappin) ; une utilisation d'objet d'arme est refusée (clic droit d'arc, bâton, batte, bannière) ; seuls le guichetier et la nourriture restent utilisables.
- **On n'y reste pas** : 20 s après l'arrivée (réglable), le tremplin éjecte le joueur (barre qui se vide au-dessus de la barre d'action, tic-tac les 3 dernières secondes). Le menu des kits ouvert retarde l'éjection de 10 s au plus, une fois.
- **Personne n'y monte depuis l'arène** : on n'entre dans une zone **qu'en y apparaissant**. Un joueur qui y pénètre autrement (grappin, Rage, batte, tremplin mal visé, allié compris) est **repoussé** vers l'extérieur (vitesse imposée, particules de champ de force, son « bzzt », message une fois) ; un crochet de grappin ou un projectile venu de dehors qui entre dans la zone disparaît.
- **Protection d'apparition** : les 3 s de protection (lot 1) partent **à la sortie de la zone**, plus à l'apparition. On atterrit protégé, et la protection saute toujours au premier coup donné.
- **Changement de kit au guichet** : permis **tant qu'on est dans la zone** (remplace la fenêtre de 15 s après la protection, devenue inutile puisque la zone protège), délai de 30 s entre deux changements gardé, munitions toujours converties et plafonnées.

### 3.2 Comment

- `arena/ArenaSafeZones` : pour l'arène ouverte, les 4 volumes `zonesSures` (boîtes alignées sur les blocs). État par joueur dans la session : `inZone` (côté) et `allowed` (vrai à l'apparition, faux dès qu'il sort ; jamais remis à vrai autrement). Une minuterie par tick (4 boîtes, coût négligeable) : repousse les intrus, retire les entités étrangères (crochet, projectile) dont la boîte touche la zone, décompte l'éjection.
- Dégâts : un prédicat dans `ArenaDamageRules` annule si la victime **ou** l'auteur (`ArenaCombat.author`) est dans une zone, quelle que soit la source sauf `BYPASSES_INVULNERABILITY` (le vide, inaccessible depuis une zone fermée). Les effets nocifs appliqués à un joueur en zone sont refusés (`MobEffectEvent.Applicable`), sauf ceux d'un gimmick qui touchent toute l'arène par conception (Darkness de la panne des Ténèbres, §4.6), pour que personne ne profite de la zone pour s'y soustraire.
- Projectiles : `EntityJoinLevelEvent` sur tout `Projectile` (et le crochet du mod `donjon`, reconnu par son type `donjon:crochet` sans dépendance de compilation) dont le propriétaire est en zone : annulé. Spell Engine : ses sorts passent par des projectiles ou des dégâts attribués au lanceur ; les deux chemins sont couverts. Les utilisations d'objet sont refusées par `PlayerInteractEvent.RightClickItem` et `LivingEntityUseItemEvent.Start` (sauf nourriture).
- Réapparition : `ArenaDeath` choisit déjà le point (le joueur choisit parmi 4) ; Fondations y ajoute un crochet « après réapparition » que `ArenaSafeZones` utilise pour poser `allowed`. La protection d'apparition : `ArenaDeath` démarre la protection quand `ArenaSafeZones` signale la sortie (crochet « sortie de zone » posé par Fondations, la tâche zones sûres ne fait que l'appeler).

### 3.3 Tremplins : `arena/ArenaLaunch`

- Bloc `interregne:arena_launchpad` (dalle basse, flèche lumineuse, modèle Blockbench) posé par le **build** (il fait partie du `.nbt`), et entrée `tremplins` du JSON qui donne, pour chaque position, le **point d'atterrissage** et l'**apogée** (hauteur au-dessus du plus haut des deux points). Le bloc seul ne fait rien : sans entrée JSON, c'est une dalle.
- Au contact (joueur au sol sur la dalle, une fois par seconde au plus), le serveur calcule la vitesse initiale qui mène au point d'atterrissage avec la physique d'un joueur (gravité 0,08, frottement de l'air 0,98 par tick), l'impose (`setDeltaMovement` + `hurtMarked`), joue le son et une traînée de particules. Calcul pur dans `LaunchArc` (JUnit : l'arc simulé tombe à moins d'un bloc de la cible pour une vingtaine de cas).
- Atterrissage amorti : drapeau « en vol de tremplin » jusqu'au premier contact avec le sol ou l'eau, ou 6 s ; pendant ce temps `LivingFallEvent` est annulé. Un coup reçu en vol ne retire pas le drapeau (on veut pouvoir abattre quelqu'un en plein vol, pas le faire mourir de la chute ensuite… sauf s'il tombe dans le vide, qui reste mortel).
- Les tremplins servent aussi **dans** les arènes (traversées, raccourcis vers un objectif) : c'est l'objet commun n° 1.

### 3.4 Dans les builds

- Bibliothèque commune `atelier/scripts/arene_pvp_commun.py` : `balcon(cote, centre, hauteur, palette)` construit la zone (sol plein, murs, toit, vitres côté arène, comptoir, renfoncement du guichetier, point d'apparition au fond, tremplin au seuil), dans la palette de l'arène ; renvoie les positions (apparition, guichet, boîte, tremplin, atterrissage proposé) pour le JSON.
- Règles de construction vérifiées par le script : aucun bloc grimpable (échelle, liane, échafaudage) ni point d'ancrage à moins de 6 blocs de la boîte de zone ; dessous en surplomb (le balcon dépasse de son support d'au moins 2 blocs) ; aucun chemin à pied de l'arène vers la zone (§3.6).
- Hauteur de la zone par arène et forme : §4.

### 3.5 Pourquoi ces choix

- Zone d'apparition **fermée et repoussante** plutôt qu'une simple invulnérabilité : sans ça, la zone devient un nid de tireur ou un refuge contre la mort, ce qui tue le rythme.
- **Éjection** plutôt que des dégâts : on ne punit pas l'hésitation, on la raccourcit, et le tremplin est en soi un moment grisant.
- **Personne ne rentre, même un allié** : règle simple à lire et à coder ; un joueur qui veut changer de kit le fait à sa prochaine apparition ou depuis l'écran de réapparition.

### 3.6 Preuves (critère 3)

- GameTests `ArenaSafeZoneTests` (arène de test construite dans le niveau du test, `ArenaLayouts.override`) : mêlée de dehors vers dedans et de dedans vers dehors annulées (avec témoins hors zone qui, eux, prennent les coups) ; flèche tirée de dedans retirée à sa création ; flèche tirée de dehors vers dedans sans dégât ; dégât « magique » attribué à un lanceur en zone (source `indirectMagic`) annulé ; nuage d'effet persistant posé dans la zone sans effet ; chute dans la zone sans dégât ; joueur dehors téléporté dans la zone puis repoussé hors de la boîte en moins de 10 ticks ; crochet `donjon:crochet` (ou, si le mod n'est pas chargé en GameTest, un projectile témoin) entrant dans la zone retiré ; éjection au bout du délai ; protection qui démarre à la sortie.
- `ArenaVerifier` : 4 zones, une par côté ; apparition et guichet **dans** leur zone ; tremplin dans la zone et atterrissage dans la boîte de l'arène, sur un bloc plein, ciel dégagé le long de l'arc simulé ; aucun bloc grimpable ni ancrage à moins de 6 blocs.
- Python `atelier/scripts/verif_zones_sures.py <nbt> <cibles>` : parcours en largeur depuis tous les sols de l'arène (avec les mouvements de `verif_acces.py`, plus sauts de 4 blocs pour la Rage et le Bond) ; aucune case des zones n'est atteinte. Et l'inverse avec `verif_acces.py` : depuis chaque point d'atterrissage, tous les objectifs, socles et autres zones d'atterrissage sont atteignables.
- Une capture RouteShot par arène, vue depuis l'intérieur d'une zone vers l'arène et vue de l'arène vers la zone.

---

## 4. Les 7 arènes : gimmicks et reconstruction

Pour chaque arène : règle permanente, événement périodique annoncé, objectif à tenir, ambiance, plan, boucle de 30 s, 4 zones sûres, et ce que le générateur change. Les périodes et durées sont des réglages (§10). Les positions exactes sortent du générateur (§7), jamais d'une saisie à la main.

Principe de reconstruction commun : on **garde l'identité visuelle** de chaque build (palette, monuments, ce que Duncan a déjà validé) et on **ouvre le jeu** : couloirs de 2 blocs élargis à 4 ou 5 (les combats de mêlée et la Rage y étouffent), lignes de vue longues coupées par des couvertures à hauteur d'épaule, trois niveaux de hauteur reliés par tremplins et ancrages, un centre fort (l'objectif) et quatre approches. Les blocs de commande disparaissent : toute mécanique passe en Java (plus besoin d'`enable-command-block` sur le serveur de Luca).

### 4.1 Croissant de glace — *glisser, pousser, tenir le feu*

- **Règle permanente — Élan et recul.** Le recul reçu est multiplié par 1,8 (`LivingKnockBackEvent`) ; sur la glace bleue des pistes, +35 % de vitesse au sprint (modificateur d'attribut posé et retiré selon le bloc sous les pieds). On se bat en glissant, et chaque coup peut envoyer l'adversaire dans une crevasse.
- **Crevasses.** Fosses de poudreuse (existantes au pied de la tour, et nouvelles le long des pistes) : on s'y enfonce, ralenti et gelé (le gel vanilla fait des dégâts), avec un tremplin de sortie au fond. Kill crédité au dernier frappeur (règle des 10 s existante).
- **Événement — Blizzard** (toutes les 120 s ± 20 %, préavis 5 s, 20 s). Brouillard blanc à 14 blocs (client), neige qui fouette, gel progressif hors de portée des **braseros** (6 braseros répartis, rayon 5) : lenteur I puis gel vanilla au bout de 6 s dehors. Près d'un brasero : régénération légère. Les braseros deviennent des points chauds disputés, et le brouillard permet les embuscades.
- **Objectif — Le Feu de la tour** (`zone`). Au sommet de la tour (40 blocs, rendue praticable : rampe en colimaçon extérieure en glace bleue + 4 tremplins depuis le creux + ancrages sur les créneaux). Capturer allume le grand feu au sommet, visible de toute l'arène, et pendant 30 s **le camp qui tient n'a pas froid** pendant le Blizzard (immunité au gel). Deux emplacements secondaires au sol (devant la porte monumentale, au centre de la banquise) pour la rotation.
- **Ambiance.** Plein jour, ciel froid (biome `arene_croissant` : flocons en particules d'ambiance, brouillard bleuté), lanternes des âmes, glace qui brille.
- **Plan.** Le labyrinthe de 115 cases (couloirs de 2) est **remplacé** par trois **pistes de glisse** de 5 de large qui font le tour du croissant à des hauteurs différentes, avec virages relevés et sauts entre elles ; le creux devient une **banquise** (lac gelé, couvertures en éclats de glace) ; la tour reste au centre de gravité du croissant. Lignes de vue : longues sur la banquise, coupées par les éclats ; courtes sur les pistes (virages).
- **Boucle de 30 s.** Saut du balcon sur une piste, glisse vers la tour en ramassant un cristal, accrochage aux créneaux, bagarre au sommet, un coup de batte ou un recul doublé envoie l'autre dans le vide de la tour (il retombe dans une crevasse), le Blizzard tombe, tout le monde court vers les braseros.
- **Zones sûres.** 4 bastions de glace sur le rempart (Y ≈ 100, 14 au-dessus du sol), aux points cardinaux ; sortie par une **glissière de glace** (rampe de glace bleue en pente qui débouche sur une piste) précédée d'un tremplin : la descente la plus grisante des 7 arènes.

### 4.2 Feu — *la lave monte, la Forge arme*

- **Règle permanente — Lave rebondissante.** Toucher la lave ne tue pas lentement : 5 dégâts, projection vers le haut, en feu 3 s (`ArenaDamageRules` + impulsion). On peut pousser quelqu'un dans une rivière de lave et le finir au rebond ; la mort reste créditée au dernier frappeur.
- **Événement — Éruption** (toutes les 150 s ± 20 %, préavis 8 s avec grondement et tremblement de caméra, 15 s). Le volcan central crache des **bombes de lave** (entité à nous, modèle Blockbench, aucune pose de bloc) qui retombent au hasard avec une ombre au sol 1 s avant l'impact (lisible, esquivable) : 6 dégâts et recul en zone de 2,5. En même temps, **les rivières et fosses de lave montent d'un bloc** (sources posées par le gimmick dans des lits fermés, retirées à la fin), et le lac souterrain monte de 2 : il faut sortir de la caverne par les **cheminées** (colonnes d'air chaud qui propulsent vers la surface, nouvelles).
- **Objectif — La Forge** (`zone`, au centre, sur le brasero en 0 88 0 agrandi en enclume géante). La capture donne au camp présent la **Lame en fusion** pendant 25 s : coups qui enflamment et +25 % de dégâts (`ArenaDamageRules.scale`), aura de flammes visible de loin. Emplacements secondaires : l'îlot central du lac souterrain, le sommet de la tour d'obsidienne.
- **Ambiance.** Jour rougeoyant (brouillard orangé du biome, particules de cendre), braises, lave qui éclaire tout.
- **Plan.** Surface accidentée gardée, 3 rivières de lave et 5 fosses avec ponts gardés (ce sont les « lignes de poussée »). Les 6 tours deviennent des postes de tir reliés par ancrages. Le souterrain et son lac deviennent le **deuxième niveau** : 4 descentes existantes + 4 cheminées de remontée rapide. Le centre est dégagé autour de la Forge (cercle de feu gardé, coupé de 4 brèches).
- **Boucle de 30 s.** Saut sur un pont, duel au-dessus de la lave, le perdant rebondit hors de la rivière en feu, on fonce à la Forge, l'Éruption gronde, on lève les yeux pour lire les ombres, la caverne se remplit, on remonte par une cheminée en plein milieu d'un combat.
- **Zones sûres.** 4 loges d'obsidienne en encorbellement sur le rempart (Y ≈ 100), fenêtres de verre teinté, tremplin vers un pont de basalte.

### 4.3 Jungle suspendue — *le vide, les lianes, la foudre*

- **Règle permanente — Le vide et l'air.** Tomber tue (déjà, par `mortSous`) et rapporte le kill au dernier frappeur : chaque coup près d'un bord compte. Tout le monde reçoit la **paravoile** (mod `donjon`, jauge de 10 s qui se recharge au sol) en plus du grappin : on plane d'un arbre à l'autre, on rattrape une chute. Ancrages sous les canopées et au bout des ponts.
- **Événement — Orage** (toutes les 120 s ± 20 %, préavis 5 s, 20 s). Ciel noir (client), toutes les 3 s un **éclair frappe le joueur le plus haut** de l'arène (éclair visuel vanilla, dégâts à nous : 6 et recul, et la paravoile de la cible se referme). Annonce « L'orage cherche le plus haut ». Les sommets deviennent dangereux, les combats redescendent.
- **Objectif — La Relique du Fromager** (`porteur`). Une relique (modèle Blockbench) au sommet du Grand Fromager (3 312 -3). Le porteur gagne des points toutes les 5 s, **ne peut pas ouvrir sa paravoile** et brille d'une aura dorée ; pendant l'Orage, il est frappé en priorité s'il est dans les 3 plus hauts. Retour à la base 10 s après une chute dans le vide.
- **Ambiance.** Jour, lumière verte, spores flottantes (biome), lucioles autour des lanternes.
- **Plan.** Arbres, ponts et sommets gardés (le build est récent et asymétrique). Ajouts : ancrages répartis (au moins 3 par arbre), 6 tremplins entre arbres non reliés par un pont, deux ponts « casse » remplacés par des sauts au tremplin. Le Mort et le Rejet, sans voie, reçoivent des ancrages.
- **Boucle de 30 s.** Saut du nid, plané vers le Bossu, grappin sur le Fromager, on vole la relique, on est poursuivi sur un pont, coup de batte, l'adversaire part dans le vide, l'Orage tombe et frappe celui qui s'est réfugié tout en haut.
- **Zones sûres.** 4 **nids** sur des piliers isolés au-delà des plateformes d'arrivée (Y ≈ 272, plus haut que les ponts d'arrivée en Y256), sans liane ni ancrage à portée ; sortie par tremplin vers la plateforme d'arrivée de son côté, atterrissage amorti. La boîte de l'arène s'élargit si besoin (`boite`).

### 4.4 Piège (Laboratoire) — *tirer le levier au bon moment*

- **Règle permanente — Les consoles.** Les pièges ne se déclenchent plus par plaques de pression : chaque piège a **une ou deux consoles** (bloc `arena_console`, levier sur pupitre, modèle Blockbench) visibles depuis la zone piégée. Clic droit : 1 s de signal (zone qui clignote en rouge, sirène), puis l'effet ; recharge 12 s par piège (affichée sur la console : voyant rouge/vert). Le kill est **crédité à qui a tiré le levier** (`TRAP_KILL` dans le fil, icône d'engrenage). Les alliés du tireur sont épargnés. Types (moteur commun `ArenaTraps`, §5.6) : **trappe** (le plancher de la grande salle s'ouvre 3 s, chute vers la fosse de lave, mortelle), **marteaux** (les 3 marteaux-pilons d'un couloir frappent, 12 dégâts et recul latéral), **fléchettes** (volée de flèches le long d'un couloir), **gaz** (nuage : lenteur et nausée 4 s), **ressort** (plaque qui projette en l'air, pour se sauver ou pour envoyer quelqu'un contre le plafond).
- **Événement — Surtension** (toutes les 120 s ± 20 %, préavis 5 s, 15 s). Toutes les recharges tombent à 2 s, les lampes du labo clignotent, les machines Create accélèrent (visuel). Chaos voulu.
- **Objectif — Le Noyau** (`zone`, sur la plateforme tournante au-dessus de la fosse, entourée des 5 dalles de la trappe). Tenir la zone, c'est se tenir exactement sur le piège le plus mortel : un ennemi à la console voisine peut tout faire tomber. Capture : le camp présent reçoit la **clé du scientifique** 30 s (ses leviers n'ont plus de recharge). Emplacements secondaires : l'atelier, la réserve.
- **Ambiance.** Fermée (socle doré), lumière froide de laboratoire, vapeur, cuivre, cuves éclairées.
- **Plan.** Couloirs nord et sud élargis à 4, refuges latéraux gardés ; les 12 plaques d'effet deviennent 6 pièges à console bien placés (un par zone du labo) ; la grande salle reste le centre ; galeries d'observation en hauteur (passerelles grillagées, ancrages) au-dessus des couloirs pour voir et actionner. Les blocs de commande des pièges sont retirés du build.
- **Boucle de 30 s.** Saut de la galerie, sprint dans le couloir, un ennemi passe sous les marteaux, on tire le levier, kill, on court au Noyau, quelqu'un tient la console de la trappe, duel de nerfs.
- **Zones sûres.** 4 **cabines d'observation** vitrées sous la voûte (Y ≈ 98) au-dessus des quatre ailes ; sortie par un tremplin dans une trappe ouverte (descente en tube vitré, atterrissage dans l'aile).

### 4.5 Portes — *ne jamais perdre sa vitesse*

- **Règle permanente — Vitesse conservée.** Les 8 paires de portails passent en Java : on ressort avec **sa vitesse**, tournée dans l'axe de la sortie, plus une poussée de 20 %. Les projectiles et les bombes passent aussi (une flèche tirée dans un portail sort de l'autre). Particules de la couleur de la paire, son de passage. Recharge de 1 s par joueur et par portail pour éviter les allers-retours infinis.
- **Événement — Brouillage** (toutes les 120 s ± 20 %, préavis 5 s, 25 s). Les paires sont mélangées au hasard (aucune ne retombe sur elle-même), les cadres grésillent et changent de couleur ; on ne sait plus où l'on sort. Annonce « Les portes se brouillent ».
- **Objectif — La Porte dorée** (`porte`). Toutes les 60 s, une porte dorée s'ouvre à un des 6 emplacements (annonce + flèche à l'écran). Le premier qui la franchit est envoyé dans la **salle du trésor** (pièce scellée hors du jeu, en hauteur) où l'attend un objet rare (batte ou bannière, tirés par `ArenaRewards`) et les points d'objectif, puis un tremplin le renvoie au centre.
- **Ambiance.** Plein jour, couleurs vives, traînées de couleur derrière chaque joueur qui vient de passer un portail (2 s).
- **Plan.** Les 8 lieux (Forge, Ossuaire, Serre, Glacier, Bibliothèque, Hall, Cristaux, Désert) gardés ; le carrefour central dégagé. Les 4 tours (Y100) restent des nids de tir reliés par les portails Cyan/Bleu/Violet/Rose : elles **ne sont pas** des zones sûres. Ajout de tremplins qui projettent **dans** un portail (combo vitesse + portail).
- **Boucle de 30 s.** Saut du balcon, tremplin, portail en pleine vitesse, on sort derrière un ennemi, coup, la Porte dorée s'ouvre de l'autre côté, course à travers deux portails, le Brouillage tombe en plein trajet.
- **Zones sûres.** 4 balcons sur le rempart aux points cardinaux (Y ≈ 99), indépendants des tours ; sortie par tremplin.

### 4.6 Ténèbres — *voir un peu, entendre tout, puis plus rien*

Décision de Duncan respectée : on y voit, un peu sombre ; de temps en temps la lumière clignote puis s'éteint complètement.

- **Règle permanente — Le bruit.** Les 79 capteurs deviennent des points d'écoute en Java (plus de blocs de commande ni de Surbrillance). Sprinter, sauter, frapper, tirer ou atterrir à moins de 8 blocs d'un capteur émet une **onde** : anneau de particules visible à travers le décor pour les ennemis à moins de 24 blocs (1,5 s), battement de cœur audible à 28 blocs. Accroupi ou sur les tapis noirs : silence. Le bruit trahit, le silence est lent : un vrai choix.
- **Lumière de base.** `arene_nuit` passe d'un `ambient_light` 0 à 0,15 et l'éclairage du build est relevé (lanternes des âmes) : on voit à ~20 blocs.
- **Événement — Panne** (toutes les 100 à 160 s, préavis = le **clignotement** lui-même : 3 s où la lumière vacille, avec un grésillement ; puis 15 s de noir). Pendant le noir : effet Darkness sur tous les joueurs de l'arène, brouillard noir à 6 blocs (client), et les **ondes de bruit sont deux fois plus grandes**. Seules lumières : les ondes, les armes enchantées, la Flamme.
- **Objectif — La Flamme** (`porteur`). Une lanterne qui apparaît au sanctuaire (4 hurleurs au centre) au début de chaque Panne et y reste après. Le porteur **éclaire 6 blocs autour de lui pour tout le monde** (blocs de lumière invisibles qui le suivent, posés et retirés par le serveur), gagne des points toutes les 5 s, et devient la cible évidente. Pendant la Panne, il est le seul à y voir, mais tout le monde le voit.
- **Ambiance.** Minuit, sculk, brume violette, hurleurs du sanctuaire qui crient quand on fait du bruit au centre (son, sans Warden).
- **Plan.** Build gardé dans l'esprit ; couloirs élargis à 4 ; plus de couverture basse (on se cache dans le noir) ; tapis noirs en réseau qui relient les zones (les « chemins du silence ») ; ancrages en hauteur pour les chemins rapides mais bruyants (l'atterrissage fait du bruit).
- **Boucle de 30 s.** Saut, on avance accroupi sur les tapis, une onde trahit un ennemi à gauche, embuscade, la lumière vacille, noir total, quelqu'un a pris la Flamme : tout le monde converge sur la seule lumière.
- **Zones sûres.** 4 **tribunes** fermées sur le rempart (Y ≈ 98), éclairées de l'intérieur (lumière chaude : repère visuel des 4 coins), tremplin vers un tapis noir (atterrissage silencieux).

### 4.7 Abysses — *se battre en trois dimensions sous l'eau*

Décision de Duncan respectée : tout le monde a la cape lestée (respiration illimitée, nage rapide, dash, mode lesté) ; les poches d'air ne servent plus ; le gimmick est le combat sous-marin.

- **Règle permanente — Combat en 3D.** Équipement d'arène : cape lestée (emplacement Accessories) et un **trident d'Impulsion** (Riptide II, incassable) en plus du kit : propulsion explosive dans l'eau, coups de trident en passant. Le **mode lesté** (couler, marcher au fond) devient la posture défensive ; le dash, l'offensive. Les **courants** (conduites aux ventilateurs Create, gardées) et les **geysers** deviennent des autoroutes. Les sorts de feu ne marchent pas sous l'eau en vanilla : kits inchangés, c'est accepté (questions).
- **Événement — Maelström** (toutes les 120 s ± 20 %, préavis 5 s, 20 s). Un tourbillon au-dessus de la fosse aspire en spirale vers le Cœur tous ceux à moins de 25 blocs (vitesse imposée par tick, plus forte près de l'axe), particules de bulles, son grave. On résiste au dash, on se laisse emporter pour attaquer le Cœur, ou on reste lesté au fond.
- **Objectif — Le Cœur** (`zone`, au fond de la fosse, 0 77 0). Tenir la zone **charge une pulsation** : à la capture, onde de choc qui repousse violemment tous les ennemis à 10 blocs (et un éclair de lumière visible de toute l'arène), puis la zone se déplace vers une cloche ou un palais.
- **Ambiance.** Bleu profond, lichens et froglights, bulles, lumière qui tombe du dôme.
- **Plan.** Fosse, dôme, cloches, palais, tours gardés (build validé). Les poches d'air des cloches restent (décor), les blocs de commande du Cœur sont retirés (mécanique en Java). Ajouts : ancrages sous le dôme et sur les tours (le grappin marche sous l'eau : à vérifier en jeu, questions), deux nouveaux courants qui traversent la fosse.
- **Boucle de 30 s.** Plongeon depuis la cloche, Impulsion vers un palais, combat au trident dans un courant, le Maelström aspire tout le monde vers le Cœur, mêlée en spirale, quelqu'un capture : onde de choc, tout le monde valdingue.
- **Zones sûres.** 4 **cloches d'air** fermées au-dessus du dôme (Y ≈ 112), seule place sèche de l'arène ; sortie par une trappe-tremplin qui plonge droit dans l'eau. La boîte de l'arène monte en conséquence.

---

## 5. Objets et interactions communs (critère 6 : 9 éléments, il en faut 6)

Chaque élément : lisible (forme, couleur, particules), sonore (son propre), GameTest et capture.

1. **Tremplins** (§3.3). Partout, pas seulement à la sortie des zones.
2. **Grappin et points d'ancrage partout.** `arena/ArenaEquipment` donne à chaque réapparition les piles du champ `equipement` de l'arène (grappin dans les 7, paravoile dans la Jungle, cape et trident dans les Abysses), dans des cases réservées (`barre:7`, accessoire). Le mod `donjon` n'est **pas** une dépendance de compilation : objets cherchés par identifiant ; un identifiant inconnu est sauté avec un avertissement (l'arène s'ouvre quand même). Objets vidés à la sortie comme le reste de l'inventaire d'arène.
3. **Prime sur le leader** (`ArenaBounty`). Le joueur qui atteint une série de 5 (réglable) porte une **couronne** flottante (rendu Blockbench) et une colonne de lumière dorée visible à travers le décor par tous ; flèche au bord de l'écran des ennemis. Le tuer : annonce « PRIME ! » à toute l'arène, points d'objectif `prime` (montant provisoire), son de caisse enregistreuse. Une seule prime à la fois (la série la plus haute).
4. **Objectifs « roi de la colline » et reliques** (§2.4) : communs à toutes les arènes, déclinés par gimmick.
5. **Récompenses de série** (`ArenaStreakRewards`). Série de 3 : Hâte 8 s. Série de 5 : munitions pleines (ou recharges à zéro) + prime. Série de 7 : Bouclier. Annonce au joueur seul (petite bannière + son montant). Aucune Influence en plus (pas de nouvelle économie).
6. **Éclats de vie** (`ArenaLifeShards`). Chaque victime lâche un éclat (entité qui flotte et tourne, rouge, modèle Blockbench) : 4 points de vie au premier qui passe dessus, 20 s de durée. Pousse à l'agressivité : on gagne la vie de celui qu'on tue.
7. **Marqueur de touche et son de kill.** Croix blanche sur le viseur à chaque coup porté (rouge pour un coup qui tue), son « tac » court au toucher et « ding » au kill, chez le frappeur seulement. Suit le viseur de Shoulder Surfing comme le cercle de la batte.
8. **Pièges activables** (`ArenaTraps` + console) : moteur commun (types §4.4), utilisé surtout par le Piège, et par une console dans chacune des autres arènes ouvertes où ça a du sens (Feu : vanne de lave d'un pont ; Croissant : herse de la porte monumentale qui tombe ; Portes : verrou d'une paire 10 s). À trancher par les tâches d'arène, un au plus par arène hors Piège.
9. **Frénésie** (`ArenaFrenzy`, événement commun de l'ordonnanceur, toutes les 6 min, préavis 5 s, 15 s) : munitions pleines en continu et recharges à zéro pour tous, socles rechargés d'un coup, musique de foule. Jamais en même temps que l'événement de l'arène.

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
| Socle doré / largage | 5 min | objet rare |
| Frénésie | 6 min | pic collectif |
| Prime | dès une série de 5 | tout le monde chasse le leader |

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
5. En jeu (lourd) : `/arene importer <id>` puis `/arene verifier <id>` (GameTest `ArenaLayoutTests.<id>IsValid` qui pose l'arène dans sa dimension et lance le vérificateur), captures RouteShot sous Solas (Iris + pack de shaders installés par `syncEnv` depuis `main`).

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
| Le socle doré perd son contenu | `ArenaPickups` : le contenu normal reste dans l'emplacement pendant qu'il est doré et réapparaît une fois l'objet rare ramassé | GameTest `ArenaPickupTests.goldenPedestalKeepsItsContent` |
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
      "tremplin": [44, 99, 0], "atterrissage": [30, 87, 0], "apogee": 4 }
  ],
  "tremplins": [
    { "pos": [10, 87, 30], "atterrissage": [3, 110, 0], "apogee": 3 }
  ],
  "equipement": [
    { "case": "barre:7", "pile": { "id": "donjon:grappin" } },
    { "case": "accessoire:cape", "pile": { "id": "donjon:cape_lestee" } }
  ],
  "gimmick": {
    "type": "feu",
    "lits": [ { "de": [..], "a": [..] } ],
    "volcan": [0, 95, 0],
    "cheminees": [ { "de": [..], "a": [..] } ]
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
- L'emplacement Accessories de la cape (`cape` ci-dessus) est à relever dans le jar du mod `donjon` / Accessories au moment de coder, jamais deviné.

---

## 10. Réglages (`Config`, section `arena`, tous écrits par Fondations)

| Réglage | Défaut | Rôle |
|---|---|---|
| `safeZoneSeconds` / `safeZoneMenuExtraSeconds` | 20 / 10 | éjection |
| `launchFallImmunitySeconds` | 6 | |
| `objectiveCaptureMin` / `Max` | 6 / 14 | `ArenaPace` |
| `objectiveMoveSeconds` / `objectiveTimeoutSeconds` | 20 / 45 | |
| `carrierPointsSeconds` | 5 | reliques |
| `bountyStreak` / `influenceBounty` | 5 / 8 (**provisoire**) | prime |
| `streakRewards` | `3:hate,5:plein,7:bouclier` | |
| `lifeShardHealth` / `lifeShardSeconds` | 4 / 20 | |
| `trapSignalTicks` / `trapCooldownSeconds` | 20 / 12 | |
| `frenzyMinutes` / `frenzySeconds` | 6 / 15 | |
| `eventWarningSeconds` / `eventJitter` | 5 / 0.2 | |
| par arène : `glace.knockback` 1.8, `glace.iceSpeed` 0.35, `glace.blizzardPeriod`/`Duration` 120/20 ; `feu.lavaBounce` 5, `feu.eruptionPeriod`/`Duration` 150/15, `feu.forgeDamage` 0.25 ; `jungle.stormPeriod`/`Duration` 120/20, `jungle.boltDamage` 6 ; `piege.surgePeriod`/`Duration` 120/15 ; `portes.boost` 0.2, `portes.scramblePeriod`/`Duration` 120/25, `portes.goldenDoorSeconds` 60 ; `tenebres.blackoutMin`/`Max`/`Duration` 100/160/15, `tenebres.noiseRadius` 8 ; `abysses.vortexPeriod`/`Duration` 120/20, `abysses.vortexStrength` 0.08 | | |

Les montants d'Influence existants (`influenceObjectiveDefault` 5…) ne changent pas.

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

Chaque tâche qui crée un bloc ou un objet visible lui donne d'abord un modèle JSON provisoire **au chemin définitif** ; la tâche Modèles remplace les fichiers de modèle et de texture au même chemin, et les rendus GeckoLib (guichetier, coffre) remplacent `VendorRenderer` et le rendu du coffre. Si Blockbench (MCP) ne répond pas : arrêt de la tâche, question à Duncan, aucun repli silencieux.

Preuve : `.bbmodel` dans `art/`, exports dans `assets/`, UiShot `arene-objets-<nom>` (inventaire, en main) et capture RouteShot au sol / posé.

---

## 12. Interfaces (critère 9)

Nouvelles cibles UiShot (fichiers de captures par fonctionnalité dans `client/dev/arena/`, inscrits par Fondations), toutes aux 3 tailles (`1553x1011@4`, `1553x1011@2`, `854x480@2`), 0 ligne `!` :
`arene-zone-sure` (barre d'éjection), `arene-objectif-zone` (flèche au bord, barre, contestée), `arene-objectif-porteur`, `arene-evenement-preavis`, `arene-evenement-actif`, `arene-prime` (flèche + nom long), `arene-touche` (marqueur, en vue épaule aussi), `arene-serie-recompense`, `arene-frenesie`, `arene-hud-complet` (tout à la fois + 6 effets vanilla : aucun chevauchement entre fil des kills, bannière d'événement, objectif et bonus), plus les deux cibles des défauts. Disposition : bannière d'événement en haut au centre, objectif sous elle (icône + barre compacte), flèches d'objectif et de prime au bord de l'écran, barre de zone au-dessus de la barre d'action.

---

## 13. Risques

| Risque | Gravité | Parade |
|---|---|---|
| Reconstruire perd une retouche validée par Duncan (le générateur ne reproduit pas l'export) | haute | §7.1 étape 1 : comparaison, base = export actuel si écart |
| 7 builds + code : dépassement des 20 h | haute | une arène = une tâche complète (build + gimmick + tests + captures) ; ordre : Portes, Feu, Croissant, Jungle, Ténèbres, Piège, Abysses (du plus simple au plus risqué) ; une arène non finie reste `active: false` et le rapport le dit, les autres partent |
| Zones sûres contournées (grappin, Rage, batte, perles) | haute | règle « on n'entre qu'en apparaissant » appliquée en code, pas seulement en géométrie ; GameTests d'intrusion |
| Mod `donjon` absent du serveur de GameTest | moyenne | ajouter `gametest local:atelier/exports/donjon-4.10.2.jar` à `mods.txt` (Fondations) ; s'il ne charge pas seul (dépendances GeckoLib, Accessories), les tests d'équipement passent par des objets vanilla de substitution et le vrai grappin se vérifie par capture |
| Grappin sous l'eau, paravoile et Orage, cape + armure de kit : comportements du mod `donjon` non vus en arène | moyenne | captures en jeu par tâche d'arène ; questions à Duncan |
| Trajectoires de tremplin fausses côté client (le serveur impose, le client prédit) | moyenne | vitesse imposée avec `hurtMarked` (paquet de mouvement), calcul vérifié en JUnit, capture d'un saut réel en jeu |
| Lave posée par le gimmick qui coule hors de son lit | moyenne | lits fermés vérifiés par le générateur, sources retirées à la fin de l'événement et à la fermeture, arène reposée à chaque ouverture |
| Blocs de lumière de la Flamme laissés derrière | basse | liste des positions posées, retirées à chaque tick et à la fermeture ; ils ne survivent pas à la repose |
| Ordre de l'énumération `ArenaEventPayload.Kind` | basse | ajout à la fin seulement |
| `ArenaDefinition` modifié par erreur (casse 15 GameTests) | moyenne | record séparé `ArenaLayout` (§2.1) |
| Pose d'une arène plus grande (Jungle, Abysses : boîte agrandie) qui fige le serveur | basse | pose déjà étalée sur plusieurs ticks ; mesurée dans le rapport de pose |
| Trop d'information à l'écran à 15 joueurs | moyenne | UiShot `arene-hud-complet`, une seule bannière à la fois, file d'annonces existante |
| Création de lumière / brouillard côté client lourde sous Solas | basse | effets client simples (brouillard, teinte), aucun shader à nous |

---

## 14. Comment chaque critère de « fini » sera prouvé

| Critère | Preuve | Tâche |
|---|---|---|
| 1. Branche à jour | merge de `origin/main`, conflits gardant les deux côtés, puis build + JUnit + GameTests verts (`gametest_repete.sh 1` au moins, bilan cité) | T0 |
| 2. Conception écrite avant le code | ce document, relu par les deux critiques (designer nerveux, faisabilité), révisé ; ses §3 à §6 recopiés pour les joueurs et Duncan dans `mod/docs/arenes-gameplay.md` par Fondations ; découpage §15 | conception, T1 |
| 3. Zones sûres | `ArenaSafeZoneTests` (§3.6), `/arene verifier` des 7 (GameTest `ArenaLayoutTests`), `verif_zones_sures.py`, 1 capture de zone par arène | T2, T6 à T12 |
| 4. 7 arènes reconstruites | 7 générateurs `arene_pvp_<id>.py`, `.nbt` dans le mod, JSON complets `active: true`, `verif_acces.py` + `verif_zones_sures.py` + `verif_ancrages.py` verts, `/arene verifier` vert, captures RouteShot sous Solas regardées (vue d'ensemble, zone, gimmick en action, hauteur de joueur) | T6 à T12 |
| 5. Gimmicks codés | ≥ 1 GameTest par gimmick (règle, événement, objectif), annonce HUD + son, réglages `Config`, capture du gimmick déclenché par `/arene dev evenement` | T6 à T12 |
| 6. ≥ 6 objets/interactions | 9 éléments (§5), un GameTest et une capture chacun | T2, T3, T4, T5 |
| 7. Modèles Blockbench | `.bbmodel` dans `art/`, exports, UiShot/RouteShot en main, au sol, inventaire | T13 |
| 8. Défauts lots 1 à 4 | tableau §8 | T14 (+ T1 pour les sous-titres) |
| 9. Interfaces | cibles §12, 3 tailles, 0 `!`, captures regardées | chaque tâche pour ses cibles, T15 pour l'ensemble |
| 10. Contrôle final | build, JUnit, `gametest_repete.sh 3` (bilan lié au commit), `checkEnv` sans `PROBLÈME`, rapport qui dit que personne n'a joué ; requêtes RouteShot/UiShot en attente supprimées | T15 |

GameTests d'arène : comme les tests existants, une arène de test construite à partir de la définition des Portes (`ArenaSessionTests.open`) et d'un `ArenaLayout` posé par `ArenaLayouts.override` avec des positions relatives au test ; les tests de gimmick appellent la classe du gimmick directement (ouverture, phases d'événement) et vérifient l'état du monde et des joueurs. Les tests « arène posée » (`ArenaLayoutTests`) importent la vraie arène dans sa dimension : 7 imports, à regrouper dans un seul lot de tests pour borner la durée.

---

## 15. Découpage (16 tâches)

Règle héritée de `mode-pvp` : deux tâches d'une même vague ne touchent **jamais** le même fichier. Fondations écrit une fois pour toutes les fichiers partagés ; chaque tâche ne remplit que ses fichiers.

**Fondations écrit** : `Config.java` (tout le §10) ; `lang/fr_fr.json` et `en_us.json` (toutes les clés : objets, blocs, entités, annonces, sous-titres, commandes de dev, messages) ; `sounds.json` (§2.6, sous-titres compris) ; `ArenaRegistries` + parts vides (`ArenaSafeZoneParts`, `ArenaObjectiveParts`, `ArenaCommonParts`, `ArenaTrapParts`, `ArenaGimmickParts`) et leurs côtés client ; `ArenaNetwork` + `ArenaGimmickPayload`, `ArenaHitPayload`, nouveaux `Kind` ; `ArenaLayout`, `ArenaLayouts`, lecture dans `Arenas` (+ JUnit `ArenaLayoutTest`) ; `ArenaDamageRules` et son appel dans `ArenaCombat` ; crochets « après réapparition » et « sortie de zone » dans `ArenaDeath` ; crochet d'équipement dans `ArenaLoadout` ; écouteur de kill dans `ArenaScoring` (`addKillListener`) ; `gimmick/ArenaGimmick`, `Gimmicks` (7 classes vides), `ArenaEvents` + `ArenaEventClock` (+ JUnit), `ArenaPace` (+ JUnit) ; `client/arena/GimmickHudLayer` + interface `HudPart` ; fichiers de captures vides dans `client/dev/arena/` ; `mods.txt` (ligne `gametest` du mod `donjon`) ; Python `arene_pvp_commun.py`, `arene_pvp_json.py`, `compare_nbt.py`, `verif_zones_sures.py`, `verif_ancrages.py` ; `mod/docs/arenes-gameplay.md`.

| id | Tâche | Après | Fichiers propres |
|---|---|---|---|
| T0 | Merge `origin/main` + vérification | — | conflits (`CLAUDE.md`, `env.gradle`, `mods.txt`, `InterregneMod.java`) |
| T1 | Fondations (Java, données, Python, doc joueurs) | T0 | liste ci-dessus |
| T2 | Zones sûres + tremplins | T1 | `ArenaSafeZones`, `ArenaLaunch`, `LaunchArc` (+ JUnit), bloc `arena_launchpad` (+ modèle provisoire), `ArenaSafeZoneParts` + client, `SafeZoneHud`, `client/dev/arena/SafeZoneShots`, `ArenaSafeZoneTests`, `ArenaLaunchTests`, `ArenaKitParts` (changement de kit en zone, seule édition) |
| T3 | Objectifs | T1 | `arena/objective/*`, `ArenaObjectiveParts` + client, `ObjectiveHud`, `ObjectiveShots`, `ArenaObjectiveTests` |
| T4 | Communs : équipement, prime, séries, éclats, marqueur, Frénésie | T1 | `ArenaEquipment`, `ArenaBounty`, `ArenaStreakRewards`, `ArenaLifeShards`, entité `ArenaLifeShard`, `gimmick/ArenaFrenzy`, `ArenaCommonParts` + client (`HitMarkerParts`, couronne), `BountyHud`, `HitMarkerHud`, `EventBannerHud`, `CommonShots`, `ArenaCommonTests` |
| T5 | Pièges et console | T1 | `ArenaTraps`, bloc `arena_console`, `ArenaTrapParts` + client, `TrapShots`, `ArenaTrapTests` |
| T14 | Défauts des lots 1 à 4 | T1 | `ArenaPickups`, `ArenaCooldowns`, `ArenaAirdrops`, `ArenaHudLayer`, `Announcer`, leurs GameTests (méthodes ajoutées aux classes de tests existantes `ArenaPickupTests`, `ArenaAirdropTests`), `ArenaSoundsSubtitleTest`, `HudShots` |
| T6 | Portes (build + gimmick) | T2, T3, T4, T5 | `arene_pvp_portes.py`, `portes_pvp.*` dans `atelier/exports/`, `structure/arene/portes.nbt`, `arene/portes.json`, `gimmick/PortesGimmick`, `client/arena/gimmick/PortesFx`, biome `arene_portes`, `ArenaPortesTests`, `captures-arenes/portes.txt` |
| T7 | Feu (+ entité bombe de lave) | idem | mêmes familles pour `feu` (+ `entity/ArenaLavaBomb`, renommage `feu2` → `feu`) |
| T8 | Croissant de glace | idem | mêmes familles pour `croissant` |
| T9 | Jungle | idem | mêmes familles pour `jungle` |
| T10 | Ténèbres | idem | mêmes familles pour `tenebres` + `dimension_type/arene_nuit.json` |
| T11 | Piège | idem | mêmes familles pour `piege` |
| T12 | Abysses | idem | mêmes familles pour `abysses` |
| T13 | Modèles Blockbench | T2, T4, T5, T7, T9, T10 (chemins des nouveaux objets) | `art/arene/*`, `art/guichetier/*`, modèles et textures aux chemins existants, `VendorRenderer`, rendu du coffre (`AirdropClientParts`), `ModelShots` |
| T15 | Vérification finale, passation, rapport | toutes | clés de langue oubliées, `mode-pvp.md` (renvoi), `passation-arenes-pvp.md`, `mod/docs/arenes-gameplay.md` (« Livré »), rapport ; build, JUnit, GameTests ×3, UiShot complet, `checkEnv` |

Vagues : {T0} → {T1} → {T2, T3, T4, T5, T14} → {T6 … T12} (code en parallèle, tâches lourdes en file par le verrou) → {T13} → {T15}. T13 peut démarrer en même temps que les arènes pour les modèles des lots 1 à 4 (batte, socle, cristaux, coffre, bannière, guichetier : aucun fichier commun avec les arènes), puis finir les nouveaux objets une fois leurs chemins posés.

Chaque tâche : `compileJava` léger pendant le travail, puis **un** build + ses tests via `heavy.sh`, ses captures, commit de ses seuls fichiers (message en français qui dit le pourquoi). Une correction par zone et par tour.

---

## 16. Questions pour Duncan (à ne pas trancher)

1. **Montants d'Influence nouveaux** : prime sur le leader (8 proposé) et objectifs (montant par défaut existant, 5) : à valider. Aucun autre montant ne bouge.
2. **Rythme du jour** (changement d'arène avec des joueurs dedans) : toujours réservé, rien n'est codé de plus.
3. **Changement de kit** : il devient « libre tant qu'on est dans la zone sûre » (au lieu de 15 s après la protection d'apparition). La protection de 3 s part à la sortie de la zone. D'accord ?
4. **Un allié ne peut pas non plus rentrer dans une zone sûre** (règle « on n'y entre qu'en apparaissant ») : d'accord ?
5. **Équipement d'arène du mod `donjon`** : grappin dans les 7 arènes, paravoile dans la Jungle, cape lestée + trident d'Impulsion dans les Abysses. La paravoile peut sauver d'une chute dans le vide de la Jungle : on la garde (la foudre et la relique la limitent) ?
6. **Sorts de feu sous l'eau** (Abysses) : ils ne marchent pas en vanilla ; on accepte que les mages de feu y soient faibles, ou on prévoit des kits par arène (hors périmètre de ce chantier) ?
7. **Reconstruction du Croissant** : le labyrinthe de 115 cases disparaît au profit de pistes de glisse larges (les couloirs de 2 blocs étouffent le combat). C'est le plus gros changement visuel des 7 : d'accord ?
8. **Ténèbres** : lumière de base relevée (`ambient_light` 0,15 et plus de lanternes) pour « on y voit, un peu sombre » ; à valider à l'œil en jeu.
9. Le grappin du mod `donjon` sous l'eau et la cape lestée avec une armure de kit n'ont jamais été vus en arène : à tester en jeu.
