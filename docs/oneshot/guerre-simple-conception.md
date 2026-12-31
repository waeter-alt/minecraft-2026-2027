# Guerre simple : une bataille, des troupes qui se tiennent — conception

Base : `58e1ca10`. Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`. Rien n'a été compilé ni joué pour ce document : les constats viennent de la lecture du code, de MineColonies décompilé et de `serveur-guerre.log`.

## 0. À lire d'abord : tensions et choix par défaut

Aucun critère n'est impossible. Six points se frottent à la fiche ou à une décision passée. Le chantier avance avec la colonne « par défaut ».

| # | Tension | Par défaut (à confirmer) |
|---|---|---|
| T1 | « Le préavis de 3 min devient le temps de marche » contre la règle actuelle : la marche attend la fin de la route de guerre (étude, puis 60 s de chantier, puis marche à 3 blocs/s, donc bien plus de 3 min entre villes éloignées). | L'arrivée est fixée à 3 min après « Attaquer », quoi qu'il arrive. La route se bâtit pendant ce temps ; pas prête ou impossible, les troupes arrivent quand même. |
| T2 | « Même niveau = mêmes PV, armure, dégâts » ne suffit pas : l'archère qui attaque tire toutes les 10 ticks, celle qui défend toutes les 60. | L'égalité couvre aussi cadence, portée et vitesse de flèche. |
| T3 | L'égalité appliquée à la première attaque de la rivale (3 légionnaires niv. 1 contre un joueur débutant) durcirait le tuto. | Seule exception : cette attaque garde ses valeurs faibles. L'attaque du joueur contre la rivale est à égalité. |
| T4 | La maquette montre l'alliée avec « Rompre » seul ; la page porte aussi l'Aide de clan et la route entre alliés, hors sujet mais vivantes. | Elles restent, en seconde ligne sous la carte de l'alliée. |
| T5 | La fiche place la page « La guerre / Pille la ville ennemie ! » avant « Déclare la guerre », étape qui disparaît. | Elle s'ouvre avant l'étape « Attaque », qui la remplace. |
| T6 | La liste des disparitions ne parle ni du bouton « Rappeler » ni du verrou de 2 h entre deux assauts. | Les deux disparaissent : le premier n'est pas sur la maquette, le second n'a plus d'objet (une guerre = une bataille, puis bouclier). |

## 1. Pourquoi c'est cassé aujourd'hui

- **S14.** Deux calculs séparés. Les troupes apparaissent à `rally ?? pickSpawn` (`WarAssaults.launch`), et `pickSpawn` tire au hasard dans un anneau ; l'étendard est cherché ensuite par `SiegeBanners.pickSpot` (bord de la route moins 40 blocs, décalé de 11, ou ligne droite, recul jusqu'à 128). Sans route, `rally` est nul : tirage au hasard. Le tuto en ajoute un troisième (`Rivale.ralliementAttaque`).
- **S15, défense.** Les gardes n'ont aucun ordre : l'IA MineColonies patrouille et réagit à portée. D'où l'engagement un par un du journal. Le ralliement natif ne convient pas : un point par bâtiment (±3 blocs), effet lumineux, distance de poursuite mesurée depuis la tour et non depuis le point.
- **S15, attaque.** `AssaultTroop.registerWithColony` laisse `RaiderMobUtils` fixer PV et dégâts selon la difficulté : le niveau ne change que l'apparence.
- **S20.** Le texte affiché n'est **pas** celui de `fr_fr.json` : le catalogue et la page « Aide » lisent `assets/interregne/building_info.json` (`desc`, puis `aide.role/besoin/niveau`), via `CatalogueIndex.buildingDesc`. Corriger seulement `assets/minecolonies/lang/fr_fr.json` ne changerait rien à ces écrans.

### Forces actuelles

| | Garde (niv. 1→5) | Troupe d'assaut, tous niveaux |
|---|---|---|
| PV légionnaire | 24, 28, 32, 36, 40 | environ 10 × difficulté |
| PV archère | 20, 22, 26, 30, 34 | idem |
| Armure légionnaire | 4, 8, 12, 16, 20 | celle du raider |
| Armure archère | 2, 4, 6, 8, 12 | celle du raider |
| Dégâts mêlée | 5, 6, 7, 8, 10 | environ 2 |
| Dégâts flèche | 2, 2.5, 3, 3.5, 4 | propres à `AssaultRangedGoal` |
| Cadence mêlée | 16 à 32 ticks selon Adaptabilité | environ 20 |
| Cadence arc | 60 ticks | 10 |

Valeurs lues dans le code. T1 (§4) les remplace par des mesures en jeu, avant et après.

## 2. Architecture

### A. Un seul point de départ (S14)
Nouvelle classe `war/PointDeDepart`.
- `calculer(level, attaquante, défenseure, route)` rend un `record Depart(BlockPos etendard, List<BlockPos> rangs, Direction face)`. C'est la seule fonction du mod qui choisit où commence un assaut.
- Avec route : point de la route à `SIEGE_BANNER_DISTANCE` avant la ville, étendard au bord. Sans route : ligne droite de l'attaquante vers la défenseure. Le sol doit être sec, plat, hors de toute ville, et permettre d'aller à pied jusqu'à la ville (`Rivale.menePlusPres`, sorti de `Rivale` pour servir à tous).
- Repli si rien ne convient : le moins mauvais point du même balayage, encore commun aux deux. Jamais de tirage au hasard.
- Les troupes apparaissent en rangs autour de l'étendard, légionnaires devant. `SiegeBanners.plant` **reçoit** le point ; `pickSpot`, `pickSpawn` et `ralliementAttaque` disparaissent. La brèche visée et la défense partent du même `Depart`.
- Il est figé au rassemblement (60 s avant l'arrivée) et gardé dans la guerre.
- Journal : `[war] départ de <ville> : étendard x y z, <n> troupes à <d> blocs au plus, route=<oui|non|rivale>`.

### B. Une guerre = une bataille
Une machine à états sur `Wars` : `MARCHE` (arrivée = déclaration + 180 s) → `BATAILLE` → fin. Pas d'état « guerre ouverte sans assaut ».
- **ATTAQUER(cible, légionnaires, archères)** remplace déclarer, lancer et la demande de reddition. Tous les contrôles d'abord (membre, bouclier, tuto, ville déjà attaquée ou déjà en attaque, troupes disponibles, Influence, route), puis paiement, départ de la garnison et marche d'un bloc : un refus ne coûte rien.
- **SE_RENDRE** remplace capituler, abandonner et faire la paix. Un seul code, pour les deux camps, en marche comme en bataille.
- Fins : `CONQUETE` (l'attaquante gagne : butin et Influence, comme aujourd'hui), `REPOUSSEE` (l'attaquante perd), `REDDITION` (celui qui se rend perd). Perdre par `REPOUSSEE` ou `REDDITION` coûte 25 % du Trésor, **sans réserve** (429 → 107, comme la maquette). Le perdant reçoit toujours le bouclier de 2 h.
- `REPOUSSEE` = plus une troupe debout, ou fin du chronomètre de bataille (8 min, 12 au plus : inchangé).
- Alliance : proposer, accepter ou refuser, rompre. Une alliée ne peut pas être attaquée.
- Retirés avec leurs réglages : `WAR_ASSAULT_LOCK_MINUTES`, `WAR_IDLE_SURRENDER_HOURS`, `locks`, `repelled`, `lastAssaultEnd`, `surrenderWait`, `MAKE_PEACE`, `DEMAND_SURRENDER`, `CAPITULATE`, `RECALL_TROOPS`, `LAUNCH_ASSAULT`. `WAR_NOTICE_SECONDS` devient `WAR_MARCH_SECONDS` (180) ; `WAR_TREASURY_RESERVE` ne sert plus qu'au butin.
- Arrêt du serveur pendant une guerre : au redémarrage, la guerre est close sans vainqueur, Influence rendue, troupes à la maison (`bringBackStranded` existe). Une vérification par seconde ferme toute guerre sans marche ni bataille : pas de guerre fantôme.
- La colonne visible parcourt la fin de la route, à 6 blocs/s au plus, calée pour arriver à l'heure dite.
- Admin : « déclarer » devient « attaquer avec la garnison » ; « ouvrir maintenant » devient « faire arriver ».
- Tuto : gratuit, 0 troupe permise (renforts), la marche attend le joueur à 110 blocs, la rivale refuse la reddition du joueur, comme aujourd'hui.

### C. La défense automatique (S15)
Nouveau `war/DefenseVille`, un par assaut, une passe toutes les 20 ticks, et `mixin/GardeEnDefenseMixin` sur `AbstractEntityAIGuard`.
- Chaque garde (contingents alliés compris) reçoit **son** poste. Le mixin remplace, tant qu'un poste existe, la destination de patrouille, le point de référence de poursuite et sa distance, et interdit le sommeil. Il réutilise `setNextPatrolTargetAndMove` ; ciblage et coups restent ceux de MineColonies.
- Phases : `RASSEMBLEMENT` (60 s avant l'arrivée) → `TENIR` → `BRECHE` → `REPLI` → rendu à la patrouille.
  - Rassemblement : derrière la porte ou le mur visé (`planWallBreach` + `Herses.viser`, appelés une fois et partagés avec l'attaque). Légionnaires sur deux rangs à 4 et 6 blocs, archères à 10-12 blocs, espacées de 2.
  - Brèche ouverte : les légionnaires montent la boucher, les archères tirent derrière eux.
  - Repli à l'hôtel de ville : 3 assaillants à plus de 12 blocs dans l'enceinte, ou moins d'un tiers des légionnaires debout. Sans retour en arrière.
  - Ville sans mur : même formation, à mi-chemin entre l'étendard et l'hôtel de ville, dans la ville.
- Un poste n'est donné que si le sol porte (`WarAssaults.debout`) et si un chemin existe ; sinon la place libre suivante. Un garde qui n'avance plus pendant 10 s reçoit un autre poste, puis y est replacé hors de vue d'un joueur.
- Rien n'est sauvegardé : fin d'assaut, arrêt ou erreur vident les postes, et la patrouille reprend.
- Performance : un calcul de chemin par garde et par changement de phase, étalé à 4 par tick.

### D. Même niveau, même force
Nouvelle classe `war/Force`, seule source des chiffres pour les deux camps : elle reprend les tables de `Garrison` et ajoute cadence, portée et bonus. Lue par `AssaultTroop`, `EntLegionnaire`, `EntArcher`, `AssaultRangedGoal`, `GarrisonStats`, `KnightCombatAIMixin` et `RangerCombatAIMixin`.

| À confirmer par Duncan sur la table mesurée | Valeur de départ |
|---|---|
| PV, armure, dégâts par niveau | ceux des gardes (tableau §1), aux deux camps |
| Cadence | mêlée 20 ticks, arc 40 ticks |
| Vitesse de flèche | 1,6 |
| Légionnaire niv. 3, coup large | la cible et 2 autres ennemis à 2,5 blocs, 60 % des dégâts aux voisins |
| Légionnaire niv. 5, charge | cible entre 4 et 10 blocs : ruée, recul net, une fois par 10 s |
| Archère niv. 3, longue portée | 16 → 24 blocs |
| Archère niv. 5, flèches enflammées | brûle 5 s, comme la tour niv. 5, jamais les blocs |

Le rythme contre les bâtiments ne change pas : la durée d'un siège n'est pas le sujet. Coup large et charge passent par le même filtre ami/ennemi que les coups normaux : jamais un membre, un allié, un habitant de la même ville ni un spectateur. `AssautPermissionsMixin` et `AssautDegatsMixin` (S16) ne sont pas modifiés.

### E. Caravanes
- `Contracts.hostile` mélange deux questions, séparées ici : `peutPiller(joueur, contrat)` (ni sa ville, ni une alliée du vendeur ou de l'acheteur, aucune des villes sous bouclier ou en tuto) et `enGuerre`.
- **Point d'attention** : `EntEscorte` cible aujourd'hui tout « hostile » à vue. Étendre `hostile` sans plus ferait attaquer chaque passant. L'escorte vise seulement qui frappe la caravane ou l'escorte, et l'ennemi en guerre.
- `plunder(level, contrat, lieu, villes, @Nullable ServerPlayer pilleur)` ; `null` seulement quand aucun joueur n'est la cause. `plunderAchat` suit.
- Nouveau `commerce/Pillages` (SavedData) : ville pillée, ville et joueur pilleurs, marchandises perdues, instant. C'est la donnée promise à S27 et S36, sans écran. Il porte aussi le droit de revanche : 1 h sans Influence contre la ville pilleuse, consommé par « Attaquer ». La route de guerre reste payante si elle manque.
- Par défaut, une ville protégée ou en tuto ne pille pas non plus, et le bouclier du pilleur bloque la revanche pendant qu'il dure.

### F. Tuto et butin de la rivale (S34)
- Constat : la rivale n'a ni Trésor ni dépôt, elle ne donne que l'Influence. Elle reçoit 500 couronnes (300 à prendre au-dessus de la réserve de 200) et 6 caisses.
- Les couronnes tombent par bâtiment détruit (100). À la victoire, le reste est versé : le joueur a **exactement** 300 couronnes, 6 caisses et 50 Influence, quel que soit le nombre de bâtiments tombés. Une seule fois.
- « Détruis son dépôt » doit être vrai chez elle : un bâtiment `depot_regional` rejoint `Rivale.plans`. S'il ne tient pas sur le terrain, les caisses viennent à la victoire et le fait est signalé.
- Parcours : `GUERRE` et `ASSAUT` fusionnent en `ATTAQUE` (« Attaque »), puis `CONQUETE` (« Prends son hôtel de ville »). Un échec ramène à `ATTAQUE`.
- `Explication.BUTIN` (`pause.butin`), conforme à `maquette-butin-de-guerre.html`, avant `ATTAQUE`. La page existante `pause.guerre` reste pendant l'assaut.

### G. Écrans (S35)
- `HubDiplomacyPage` réécrite : une carte par ville, états de la maquette. Deux écrans neufs, `client/hut/guerre/AttaquerScreen` et `MarcheScreen` (qui sert aussi à « X t'attaque ! »).
- Prix de la route : compris dans « Attaquer » quand elle manque, jamais ailleurs. Bouton grisé et manque en rouge sinon.
- `DiplomacySyncPayload.Entry` : états `NEUTRE, PROPOSEE, RECUE, ALLIEE, PROTEGEE, MARCHE, BATAILLE`, plus `arrivee`, `attaquante`, `troupes`, `revancheSecondes`, `tributSiPerdu`, `prixRoute`. Le serveur calcule tout ; l'écran n'invente aucun chiffre.
- Captures à `1280x720@3` en plus des tailles habituelles, noms longs compris.

### H. Textes
- `building_info.json` (l. 49-53) : caserne, tour, Archerie, Académie. Intention : la caserne loge 8 troupes par niveau, qu'on recrute à l'Académie et à l'Archerie ; la tour en loge une par niveau et tire seule. Formulation finale par `textes-interface`.
- `assets/minecolonies/lang/fr_fr.json` : `*.desc` et les textes d'avancement ou de quête encore visibles, alignés pour ne pas contredire.
- Fiche de la caserne et de la tour (`HutScreen.renderWorkers`) : d'où viennent les places. `GarrisonBody` : la phrase « Plus de place… » est déjà juste.
- Balayage final des anciens mots dans la liste de S35 (Config, `admin/`, `client/admin/`, `membres/`, `arena/`…). Chez les autres chantiers, une ligne de texte au plus, signalée.
- `mod/docs/assaut.md`, `mod/docs/outils-de-test.md` et `docs/tutoriel.md` à jour.

## 3. Risques

| Risque | Parade |
|---|---|
| Le mixin de garde casse la patrouille hors guerre | Sans poste, il rend la main à la première ligne ; GameTest « après l'assaut, la patrouille reprend » |
| Défenseurs coincés derrière leur mur ou la herse | Postes à l'intérieur, chemin vérifié, remplacement après 10 s ; mur de joueur et mur imposé testés |
| L'égalité rend l'attaque trop forte ou trop faible | Table mesurée et trois batailles jouées à effectif égal, rendues à Duncan ; tous les chiffres dans `Force` |
| Combats plus longs que les 8 min | Durée mesurée ; si une bataille normale touche la limite, le dire, sans changer la règle |
| Gel au lancement (terrain, chemins) | `Depart` cherché pendant la marche, étalé ; chunks non chargés jamais forcés dans le tick |
| Guerre fantôme après un plantage | Fermeture au démarrage et vérification par seconde, testées |
| Conflits de fusion dans `WarAssaults` (3068 lignes), `Diplomacy`, `fr_fr.json`, `Config` | Une tâche à la fois sur chacun ; le neuf va dans des classes neuves |
| Tests écrits pour les anciennes règles | Réécrits avec la règle, jamais désactivés ; un test supprimé est cité avec la règle disparue |

## 4. Découpage

| Tâche | Contenu | Dépend de | Force |
|---|---|---|---|
| T1 Outils de preuve | scénario deux clients sur serveur dédié (`tools/guerre_simple.sh`, déroulé `partie_finale/`), `/war mesure` (PV, armure, dégâts, cadence réels), tick par `ReleveTicks`, relevé « avant » | — | Opus |
| T2 Point de départ | §A | T1 | Opus |
| T3 Une guerre = une bataille | §B, serveur, sync, admin, tests | T2 | Opus |
| T4 Force et bonus | §D | T2 | Opus |
| T5 Défense | §C | T2, T4 | Opus |
| T6 Caravanes | §E | T3 | Opus |
| T7 Écrans | §G | T3 (`revancheSecondes` branché par T6) | Opus |
| T8 Tuto et butin | §F | T3, T7 | Opus |
| T9 Textes de l'armée | §H, bâtiments | — | Sonnet |
| T10 Anciens mots, docs | §H, balayage | toutes | Sonnet |
| T11 Preuves finales | fusion `origin/main`, bataille, FPS, tests complets | toutes | Opus |

Fichiers à écrivain unique à un instant donné : `WarAssaults` (T2 → T4 → T5), `Diplomacy` et `Config` (T3 → T6), `HubDiplomacyPage` (T7), `Rivale` (T2 → T8), `fr_fr.json` (T9 → T10). T3 et T4 peuvent aller en parallèle si T3 ne touche `WarAssaults` que par sa fin d'assaut.

## 5. Preuve de chaque critère

| « Fini » | Preuve |
|---|---|
| 1. S14 | GameTests : étendard et troupes issus du même `Depart`, avec route, sans route, terrain en eau, contre la rivale ; toute troupe à 12 blocs au plus. Ligne `[war] départ` relevée et capture contre une ville de joueur et contre la rivale |
| 2. S15 | Serveur dédié, deux clients, au moins 18 attaquants, ville murée. Captures : rassemblement, brèche, repli. Position de chaque troupe relevée chaque seconde : aucune immobile plus de 15 s hors combat ou hors poste, aucune à plus de 48 blocs du front |
| 3. Force | `/war mesure` : table niv. 1 à 5, attaque et défense, coups réels sur cible témoin. GameTest d'égalité. Quatre captures, une par bonus |
| 4. S35 | UiShot de chaque état à côté de la maquette, `1280x720@3` compris ; prix de la route vu quand elle manque |
| 5. Anciens mots | `grep` des mots et des clés retirées sur la liste S35, sortie vide ou reste justifié ; tuto joué : attaque, puis prends l'hôtel de ville |
| 6. S34 | Capture de la page ; soldes lus avant et après : +300, +6, +50 ; GameTest avec un seul bâtiment détruit |
| 7. S20, S21 | Captures du catalogue, de l'Aide et de la fiche des quatre bâtiments, en jeu |
| 8. Caravanes | GameTests : non-alliée pillable, alliée non ; protégée ou tuto non ; escorte qui riposte sans attaquer un passant ; revanche gratuite 1 h puis payante ; pilleur enregistré |
| 9. Aucun gel | Ticks de la bataille (médiane, 99e centile, pire) comparés au même monde sans bataille ; `fps_banc.sh` A B A B contre `58e1ca10`, sans autre Minecraft |
| 10. Final | Agent neuf en contre-visite, 3 à 5 captures, JUnit complet, GameTests ×3, `checkEnv` sans `PROBLÈME` |

Limite connue : la mesure de FPS et la partie à deux clients exigent une machine libre (11 Go de RAM, Duncan ne joue pas). Si le créneau n'arrive pas avant l'échéance, le critère est rendu « non prouvé », pas « fini ».
