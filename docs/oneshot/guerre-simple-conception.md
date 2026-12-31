# Guerre simple : une bataille, des troupes qui se tiennent — conception

Base : `58e1ca10`. Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`. Version 2, révisée après deux critiques (bilan au §6). Rien n'a été compilé ni joué pour ce document : les constats viennent du code, du bytecode de MineColonies 1.1.1041 et de `serveur-guerre.log`.

## 0. À lire d'abord : tensions et choix par défaut

Aucun critère n'est impossible. Le chantier avance avec la colonne « par défaut » ; tout est « à confirmer » par Duncan.

| # | Tension | Par défaut |
|---|---|---|
| D1 | « Les 3 min de préavis deviennent la marche », alors qu'aujourd'hui la marche attend la fin de la route de guerre. | Arrivée 3 min après « Attaquer », route finie ou non. Seul report possible : 30 s si le terrain n'est pas encore chargé. |
| D2 | « Mêmes PV, armure, dégâts » ne suffit pas : cadence, précision et plafond de dégâts diffèrent. | L'égalité les couvre aussi (§D). |
| D3 | L'égalité appliquée au tuto changerait deux réglages mesurés. | Deux exceptions nommées : l'attaque de la rivale garde ses valeurs faibles, ses 4 défenseurs gardent 40 PV et 0 armure. |
| D4 | La maquette ne montre que « Rompre » pour une alliée ; l'Aide de clan et la route entre alliés sont sur la même page. | Elles restent, en seconde ligne sous la carte de l'alliée. |
| D5 | La page « Pille la ville ennemie ! » va avant « Déclare la guerre », étape qui disparaît. | Avant l'étape « Attaque », qui la remplace. |
| D6 | « Rappeler » et le verrou de 2 h entre deux assauts ne sont pas dans la liste des disparitions. | Les deux disparaissent : le premier est absent de la maquette, le second n'a plus d'objet. |
| D7 | « Se rendre » immédiat permet à deux villes complices de fabriquer de l'Influence ou un bouclier. | Sans coup échangé : aucune Influence pour le vainqueur, et pas de bouclier pour une attaquante perdante. Le tribut reste dû. |
| D8 | Une pause de l'Intendance ou un arrêt du serveur coupe la bataille. | Guerre annulée : sans vainqueur, coût rendu, troupes à la maison. |
| D9 | Un joueur sans ville n'offre aucune ville où se venger. | Il ne peut pas piller. Une ville protégée ou en tuto non plus. |

## 1. Pourquoi c'est cassé aujourd'hui

- **S14.** Calculs séparés : les troupes apparaissent à `rally ?? pickSpawn` (tirage au hasard), l'étendard est cherché ensuite par `SiegeBanners.pickSpot`, et le tuto ajoute `Rivale.ralliementAttaque`.
- **S15, défense.** Les gardes n'ont aucun ordre : l'IA patrouille et réagit à portée. Le ralliement natif ne convient pas (un point par bâtiment, effet lumineux, poursuite mesurée depuis la tour).
- **S15, attaque.** `RaiderMobUtils` fixe PV et dégâts selon la difficulté : le niveau ne change que l'apparence.
- **S20.** Le catalogue et l'« Aide » lisent `assets/interregne/building_info.json`, pas `fr_fr.json`.

### Forces actuelles (lues dans le code)

| | Garde (niv. 1→5) | Troupe d'assaut, tous niveaux |
|---|---|---|
| PV légionnaire | 24, 28, 32, 36, 40 | environ 10 × difficulté |
| PV archère | 20, 22, 26, 30, 34 | idem |
| Armure légionnaire | 4, 8, 12, 16, 20 | celle du raider |
| Armure archère | 2, 4, 6, 8, 12 | celle du raider |
| Dégâts mêlée | 5, 6, 7, 8, 10 | environ 2 |
| Dégâts flèche | 2, 2.5, 3, 3.5, 4 | propres à `AssaultRangedGoal` |
| Cadence mêlée / arc (ticks) | 16 à 32 / 60 | environ 20 / 10 |
| Écart de visée | 15 / (Adaptabilité + 1) | 2,0 |
| Dégâts reçus par coup | au plus 20 % des PV max | sans plafond |

## 2. Architecture

### A. Un seul point de départ (S14)

**`war/PointDeDepart`** : `calculer(...)` rend `record Depart(BlockPos etendard, List<BlockPos> rangs, Direction face)`. C'est la seule fonction qui choisit où commence un assaut.
- Avec route : le point de la route à `SIEGE_BANNER_DISTANCE` avant la ville, étendard au bord. Sans route : la droite de l'attaquante vers la défenseure. Direction nulle (`/war assault`, ville contre elle-même) : nord.
- Sol sec, plat, hors de toute ville. La zone doit être chargée pour le savoir : une ville n'est connue que dans un chunk chargé.
- **Chemin à pied jusqu'au bout.** `Rivale.menePlusPres` ne suffit pas (24 blocs, aucun test d'eau). Nouveau parcours en largeur, de l'étendard jusqu'au mur visé ou au bord de la ville : montée 1, descente 3, eau et lave refusées, étalé sur plusieurs ticks avec un budget de cellules.
- Si rien ne convient : le moins mauvais point du même balayage, commun à l'étendard et aux troupes. Jamais de hasard.
- Troupes en rangs autour de l'étendard, légionnaires devant. `SiegeBanners.plant` reçoit le point ; `pickSpot`, `pickSpawn`, `ralliement` et `ralliementAttaque` disparaissent.
- Journal : `[war] départ de <ville> : étendard x y z, <n> troupes à <d> blocs au plus, route=<oui|non|rivale>`.

**`war/ZoneDeBataille`** : garde chargés l'étendard, le couloir et la ville.
- Tickets de région asynchrones (modèle `Rivale.charge` et `TICKET`), quelques chunks par tick, jamais de `getChunkAt` bloquant. Demandés 90 s avant l'arrivée, tenus toute la bataille.
- Relâchés par **un seul** point de sortie, appelé par toute fin : victoire, défaite, annulation, arrêt du serveur, ville supprimée. Contre la rivale, `Rivale.forcer/relacher` passe par la même classe.
- **Piège MineColonies** (`Colony.updateState`) : une ville n'est active que si un joueur est proche, ou si plus de 40 chunks sont chargés ET qu'un de ses membres importants est connecté. La zone couvre donc plus de 40 chunks de la ville. Ville sans personne connecté ni sur place : vérifier que gardes et troupes se battent (GameTest « ville vide ») ; sinon le dire, sans rustine.
- Zone pas prête à l'heure : arrivée reportée de 30 s au plus, compte à rebours figé à l'écran. Toujours pas prête : guerre annulée et coût rendu. Le chronomètre de bataille n'avance que si la zone est active.

### B. Une guerre = une bataille

Un enregistrement par guerre dans `Wars` : attaquante, défenseure, état `MARCHE` → `BATAILLE`, instant d'arrivée, **Influence réellement payée**, **droit de revanche consommé et temps restant**. L'heure d'arrivée est la seule horloge.

- **Attaquer** : nouveau `AttaquerPayload(ville, cible, légionnaires, archères, influenceVue, routeVue)`. Tous les contrôles d'abord : membre, pause, bouclier, tuto, alliance, guerre déjà en cours entre les deux, cible déjà attaquée, attaquante déjà en attaque, zone sûre, ville sans bâtiment, troupes, Influence, prix de la route. Puis paiement, départ de la garnison et marche d'un bloc : un refus ne coûte rien.
- **Prix vu = prix payé.** `PrixAttaque.pour(attaquante, cible)` est la seule fonction de prix, lue par la synchro et par l'action. Prix réel plus haut que le prix vu : refus et écran rafraîchi.
- **Se rendre** remplace capituler, exiger, abandonner et faire la paix ; les deux camps, en marche comme en bataille.
- **Quatre issues**, le camp perdant est dans le code :

| Issue | Perdant | Tribut (25 % du Trésor, sans réserve) | Influence au vainqueur | Bouclier 2 h |
|---|---|---|---|---|
| `CONQUETE` | défenseure | non (butin) | oui | défenseure |
| `REPOUSSEE` | attaquante | oui | si un coup a été échangé | attaquante, si un coup a été échangé |
| `REDDITION_ATTAQUANTE` | attaquante | oui | si un coup a été échangé | attaquante, si un coup a été échangé |
| `REDDITION_DEFENSEURE` | défenseure | oui | si un coup a été échangé | défenseure |

- « Coup échangé » = `WarAssaults.engaged`, règle GUE-06 étendue à la reddition. `WarRules.defenderWins/shielded`, `WarRecapPayload` et `WarRecapScreen` lisent ces quatre issues ; `CAPITULATION`, `REDDITION` et `ABANDON` disparaissent. Un test par camp.
- `REPOUSSEE` = plus une troupe debout, ou fin du chronomètre (8 min, 12 au plus : inchangé).
- **Annuler** (`Guerres.annuler(guerre, raison)`) : une seule fonction, sans vainqueur ni bouclier ni tribut. Rend l'Influence **réellement payée** ou le droit de revanche, jamais les deux ; renvoie les troupes, relâche la zone, prévient les deux villes. La route payée reste et n'est pas rendue (celle qui ne peut pas se bâtir est déjà remboursée par `WarRoad`). Appelée par :
  - la **pause** : `Pause.recallCampaigns` annule au lieu de rappeler ;
  - le démarrage du serveur, pour toute guerre trouvée dans la sauvegarde ;
  - un refus à l'arrivée (`WarAssaults.launch`, terrain pas prêt) ;
  - la vérification par seconde, pour une guerre sans marche ni bataille. Elle s'arrête pendant la pause ;
  - `/diplomatie paix` et « clore sans vainqueur » de l'Intendance.
- **Glissement pendant la pause** : aucune guerre ne survit à la pause, donc ni arrivée ni départ à décaler. Boucliers : déjà faits. Droit de revanche : `Pause.addSlide`.
- **Alliance** : proposer, accepter ou refuser, rompre.
- **Retirés avec leurs réglages** : `WAR_ASSAULT_LOCK_MINUTES`, `WAR_IDLE_SURRENDER_HOURS`, `locks`, `repelled`, `lastAssaultEnd`, `surrenderWait`, `MAKE_PEACE`, `DEMAND_SURRENDER`, `CAPITULATE`, `RECALL_TROOPS`, `LAUNCH_ASSAULT`, `DECLARE_WAR`. `WAR_NOTICE_SECONDS` devient `WAR_MARCH_SECONDS` (180). `WAR_TREASURY_RESERVE` ne sert plus qu'au butin.
- La colonne visible parcourt la fin de la route, 6 blocs/s au plus, calée sur l'arrivée.
- **Intendance** : « déclarer » devient « attaquer avec la garnison » (gratuit), « ouvrir maintenant » devient « faire arriver ».
- **Commandes** : `/diplomatie guerre` disparaît. `/war assaut-de <a> <b> [lég] [arch] [niveau]` crée la guerre (coût 0) et la bataille en une fois. `/diplomatie paix` annule. Scripts à adapter : `partie_finale/acte5`, `acte6`, `coups_assaut`, `repli/`, `contrevisite/`, `admin_en_jeu.txt`, `capture_caravanes.sh`.
- **Aide de test** `dev/gametest/GuerreEssai.ouvrir(server, a, d)` : guerre en `MARCHE` avec une marche sans arrivée. Les 14 classes de GameTests qui appellent `declare(` et `HersesBanc` passent par elle.

**Tuto.** Attaque gratuite, 0 troupe permise (renforts), la marche attend le joueur à 110 blocs. Un échec ne coûte rien : tribut 0, aucun bouclier, `tributSiPerdu` = 0 et l'écran n'annonce aucune perte.
- Le joueur **attaquant** peut se rendre contre la rivale : sans tribut, soldats rentrés, zone relâchée, retour à l'étape « Attaque ». Sans cela la marche attendrait sans fin.
- Le joueur **défenseur** ne peut pas se rendre à elle, comme aujourd'hui.

### C. La défense automatique (S15)

**`war/DefenseVille`** : un objet par ville attaquée, créé **avant** l'`Assault`, qui reçoit de lui son `Depart` et sa brèche visée. `pickWallBreach` ne dépend pas d'`Assault` : appelé une fois ici, partagé avec l'attaque. Une passe toutes les 20 ticks.

| Cas | Départ calculé, postes donnés, contingents alliés arrivés |
|---|---|
| Guerre normale | 60 s avant l'arrivée |
| Joueur contre la rivale | dès que sa zone est chargée après « Attaquer » ; les gardes sont recrutés là, la marche attend ensuite le joueur |
| Attaque de la rivale, « faire arriver », `/war assaut-de` | à l'apparition des troupes, qui restent 15 s en rangs devant leur étendard ; le chronomètre part après |

`AllyAid.onAssault` passe donc du lancement au rassemblement. `Rivale.garnir` se réduit au recrutement : ni `setGuardPos`, ni tâche `GUARD`, ni téléportation.

**Ordres qui tiennent au combat.** `setNextPatrolTargetAndMove` n'agit que sans cible ; en combat, `AttackMoveAI` poursuit sans regarder le poste. `mixin/GardeEnDefenseMixin` (sur `AbstractEntityAIGuard`) et `mixin/CibleEnDefenseMixin` (sur `TargetAI` / `AttackMoveAI`) font, tant qu'un poste existe :
- **changement de phase** : cible et table de menaces vidées, navigation arrêtée, retour en `NO_TARGET`, puis marche vers le nouveau poste. Pendant 5 s, seule une cible à moins de 3 blocs est acceptée ;
- **cible refusée** hors de la laisse, mesurée depuis le poste : légionnaire 8 blocs en `TENIR`, 12 en `BRECHE`, 16 autour de l'hôtel de ville en `REPLI`. L'archère tire sans quitter son poste (2 blocs) ;
- **mur debout** : un légionnaire n'accepte pas une cible hors de l'enceinte. Nécessaire, car les habitants traversent une herse fermée (`CheminHerseMixin`) et sortiraient un par un ;
- destination remplacée pour **toutes** les tâches : patrouille, `GUARD` (`guardMovement` et `getGuardPos`), suivi, mine ; pas de sommeil ni de fuite.

**Phases** : `RASSEMBLEMENT` → `TENIR` → `BRECHE` → `REPLI` → patrouille rendue.
- Rassemblement : derrière la porte ou le mur visé. Légionnaires sur deux rangs à 4 et 6 blocs, archères à 10-12, espacées de 2. Sans mur : même formation à mi-chemin de l'étendard et de l'hôtel de ville, dans la ville.
- Brèche ouverte : les légionnaires la bouchent, les archères tirent derrière. Sans légionnaire, les archères tiennent leur poste, personne ne bouche.
- Repli, sans retour, si l'une des deux conditions tient 5 s de suite :
  - assaillants à plus de 12 blocs dans l'enceinte ≥ max(3, un quart des attaquants envoyés), et au moins 20 s après l'ouverture de la brèche ;
  - moins d'un tiers debout du groupe de tête : les légionnaires du rassemblement, ou les archères s'il n'y en avait aucun.
- Les troupes remises en place par `debloquer` ne comptent comme « entrées » qu'après 10 s.
- Un poste n'est donné que si le sol porte (`debout`) et si un chemin existe ; sinon la place libre suivante. Un garde immobile 10 s hors poste reçoit un autre poste, puis y est replacé hors de vue d'un joueur.
- Rien n'est sauvegardé. Toute fin vide les postes et rend la patrouille.
- Performance : un calcul de chemin par garde et par phase, 4 par tick.

### D. Même niveau, même force

**`war/Force`** : seule source des chiffres pour les deux camps. T2 la crée avec un seul point d'entrée, `Force.equiper(troupe, défenseure)`, qui reprend le comportement actuel (`RaiderMobUtils` et `Rivale.equiper`) ; T4 la remplit.

| À confirmer sur la table mesurée | Valeur de départ |
|---|---|
| PV, armure, dégâts par niveau | ceux des gardes (§1), aux deux camps |
| Cadence | mêlée 20 ticks, arc 40 ticks |
| Flèche | vitesse 1,6, écart 2,0 |
| Plafond de 20 % des PV par coup | levé quand une troupe d'assaut frappe un garde ; gardé pour les autres habitants et les autres sources |
| Légionnaire niv. 3, coup large | la cible et 2 autres ennemis à 2,5 blocs, 60 % des dégâts aux voisins |
| Légionnaire niv. 5, charge | cible entre 4 et 10 blocs : ruée, recul net, une fois par 10 s ; jamais hors de la laisse |
| Archère niv. 3, longue portée | 16 → 24 blocs |
| Archère niv. 5, flèches enflammées | brûle 5 s, comme la tour niv. 5, jamais les blocs |

- **Plafond** : `EntityCitizen.handleDamagePerformed` fait `min(dégâts, 20 % des PV max)` avant l'armure. Entre légionnaires de même niveau, 10 devient 8 au niveau 5, d'un seul côté. Un tableau d'attributs identiques cacherait l'écart : le test porte sur les **dégâts encaissés dans les deux sens**.
- **Niveau du garde lui-même** : `Force.niveau(citoyen)` rend `guard.level()` pour un contingent allié, l'école de la ville sinon. Les mixins `Knight` et `Ranger` lisent aujourd'hui l'école dans tous les cas. Les bonus 3 et 5 suivent la même fonction.
- **Exceptions nommées dans `Force`** : `ATTAQUE_DE_LA_RIVALE` et `DEFENSE_DE_LA_RIVALE` (40 PV, 0 armure). Les renforts du joueur passent de 2 à 6 de dégâts : T8 rejoue `VengeanceTests` et donne la durée. Cible : bataille gagnée, entre 45 s et 3 min ; sinon on règle `DEFENSE_DE_LA_RIVALE`, et elle seule.
- Coup large et charge passent par le filtre ami/ennemi des coups normaux : jamais un membre, un allié, un habitant de la même ville ni un spectateur. `AssautPermissionsMixin` et `AssautDegatsMixin` (S16) ne changent pas.
- Le rythme contre les bâtiments ne change pas.

### E. Caravanes

- `Contracts.hostile` mélange deux questions, séparées : `peutPiller(joueur, contrat)` et `enGuerre`. `peutPiller` refuse : joueur sans ville, sa ville, une alliée du vendeur ou de l'acheteur, une des villes (la sienne comprise) sous bouclier ou en tuto. Une phrase de refus par cas.
- `EntEscorte` cible aujourd'hui tout « hostile » à vue : étendu sans soin, elle attaquerait chaque passant. Elle vise seulement qui frappe la caravane ou l'escorte, et l'ennemi en guerre.
- `plunder(level, contrat, lieu, villes, @Nullable ServerPlayer pilleur)`, `plunderAchat` de même ; `null` seulement si aucun joueur n'est la cause.
- **Ville pillée = celle qui perd la marchandise** : la vendeuse pour un contrat entre villes et une vente, l'acheteuse au retour d'un achat à l'Empire. **Caravane vide** (retour de vente, aller d'achat) : rien de perdu, donc ni entrée ni revanche.
- **`commerce/Pillages`** (SavedData) : ville pillée, ville et joueur pilleurs, marchandises perdues, instant. C'est la donnée promise à S27 et S36, sans écran. Porte aussi le droit de revanche : 1 h sans Influence, consommé par « Attaquer », rendu par une annulation. La route reste payante si elle manque.
- Relié à `ColonyGone.purge` et `colonyIds` (MineColonies redonne le numéro d'une ville supprimée) et à `Pause.addSlide`.
- Le bouclier du pilleur bloque la revanche pendant qu'il dure.

### F. Tuto et butin de la rivale (S34)

- La rivale reçoit 500 couronnes (300 au-dessus de la réserve de 200) et 6 caisses. Les couronnes tombent par bâtiment (100) ; à la victoire, le reste est versé. Total **exact** : 300 couronnes, 6 caisses, 50 Influence. Le compte de ce qui est déjà pris vit dans `RivaleData` : une seconde tentative ne donne pas plus.
- **« Détruis son dépôt »** : un `depot_regional` rejoint `Rivale.plans`.
  - Chaque `Plan` porte son pack : le dépôt est dans « interregne », tout le reste dans « Nordic Spruce ». Sans cela le plan est introuvable, journalisé, sauté.
  - La position du dépôt est enregistrée dans `RegionData`, sinon sa chute ne pille rien.
  - Production coupée chez une rivale : le pillage prend 100 % du stock en plus du butin déposé, le joueur recevrait plus de 6 caisses.
  - S'il ne tient pas sur le terrain, les caisses viennent à la victoire, avec une ligne `WARN` et une autre phrase sur la page. Ce repli ne doit pas cacher une panne : un GameTest détruit le dépôt et lit 6.
  - Caisses comptées perdues (dépôt du joueur en ruine, entrepôt non chargé) : versées à la victoire.
- Parcours : `GUERRE` et `ASSAUT` fusionnent en `ATTAQUE`, puis `CONQUETE` (« Prends son hôtel de ville »). Un échec ramène à `ATTAQUE`.
- **Guidage** : `Anchors.DIPLO_WAR` et `DIPLO_ASSAULT` deviennent `DIPLO_ATTAQUER` (liste) et `ATTAQUER_VALIDER` (nouvel écran) ; `Batiments` les vise. Les trois consignes de `Cartes` (GUERRE, ASSAUT, relance) deviennent une seule.
- `Explication.BUTIN` (`pause.butin`), conforme à la maquette, avant `ATTAQUE`. `pause.guerre` reste pendant l'assaut.

### G. Écrans (S35)

- `HubDiplomacyPage` réécrite, une carte par ville. Écrans neufs : `client/hut/guerre/AttaquerScreen` et `MarcheScreen` (sert aussi à « X t'attaque ! »). `WarRecapScreen` : quatre issues, bonne phrase et bon bouclier pour chaque camp.
- Prix de la route compris dans « Attaquer » quand elle manque. Bouton grisé et manque en rouge sinon.
- `DiplomacySyncPayload.Entry` : états `NEUTRE, PROPOSEE, RECUE, ALLIEE, PROTEGEE, MARCHE, BATAILLE`, plus `arrivee`, `attaquante`, `troupes`, `revancheSecondes`, `tributSiPerdu`, `prixInfluence`, `prixRoute`. T3 pose **tous** les champs (`revancheSecondes` à 0) ; T6 ne change que le calcul, côté serveur. L'écran n'invente aucun chiffre.
- Captures à `1280x720@3` en plus des tailles habituelles, noms longs compris.

### H. Textes

- `building_info.json` : caserne, tour, Archerie, Académie. D'où viennent les places, qui recrute, que la tour tire seule. Chiffres pris dans `CaserneRules`. Formulation par `textes-interface`.
- `assets/minecolonies/lang/fr_fr.json` aligné. Fiche de la caserne et de la tour (`HutScreen.renderWorkers`) : d'où viennent les places.
- Balayage des anciens mots dans la liste de S35. Chez les autres chantiers (`arena/`, `client/touches/`, `politics/membres/`, `client/hut/membres/`), une ligne de texte au plus, signalée.
- La documentation d'une fonction va avec sa tâche.

## 3. Risques

| Risque | Parade |
|---|---|
| Les mixins de garde cassent la patrouille hors guerre | Sans poste, ils rendent la main à la première ligne ; GameTest « après l'assaut, la patrouille reprend » |
| Un garde n'obéit pas en plein combat | GameTest : un garde au contact obéit au repli |
| Défenseurs coincés derrière mur ou herse | Postes à l'intérieur, chemin vérifié, remplacement après 10 s ; mur de joueur et mur imposé testés |
| Bataille dans une zone endormie | `ZoneDeBataille`, report de 30 s, annulation remboursée, chronomètre suspendu ; GameTest « ville vide » |
| Zone jamais relâchée | Un seul point de sortie ; GameTest : aucun ticket après chaque fin |
| Égalité trop forte ou trop faible | Table mesurée ; tous les chiffres dans `Force` |
| Combats de plus de 8 min | Durée mesurée ; le dire, sans changer la règle |
| Gel au lancement | Départ et chemin étalés ; coût en ticks relevé |
| Influence créée par complicité ou remboursement | Coup échangé exigé ; montant réellement payé enregistré |
| Conflits d'écriture | Un seul écrivain à la fois par fichier (§4) |
| Tests des anciennes règles | Réécrits avec la règle, jamais désactivés ; un test supprimé est cité avec la règle disparue |

## 4. Découpage

Dix tâches. Fusion d'`origin/main`, tests complets, FPS, contre-visite et rapport sont des phases du chantier, pas des tâches.

| Tâche | Contenu | Après | Risque |
|---|---|---|---|
| T1 Outils de preuve | bataille à deux clients sur serveur dédié, mesure des coups, relevé des positions et des ticks | — | normal |
| T2 Départ et zone | §A, et `Force.equiper` à comportement égal | — | fort |
| T3 Une guerre = une bataille | §B, serveur, synchro, bilan, Intendance, commandes, scripts, tests | T1, T2 | fort |
| T4 Force et bonus | §D | T1 (outil de mesure), T2 | fort |
| T5 Défense | §C | T3, T4 | fort |
| T6 Caravanes | §E | T3 | normal |
| T7 Écrans | §G, repères du tuto | T3 | normal |
| T8 Tuto et butin | §F | T5, T7 | normal |
| T9 Textes de l'armée | §H, bâtiments | — | faible |
| T10 Anciens mots | §H, balayage | T3 à T9 | faible |

- **T3 garde tout compilable** : elle adapte chaque appelant des actions et réglages supprimés (`HubDiplomacyPage`, `DiplomacyKey`, `InterregneHud`, `ClientTutorial`, `Rivale`, `AdminSnapshots`…) au plus court. T7 et T8 réécrivent ensuite.
- **Écrivains successifs** : `WarAssaults`, `WarMarches`, `Rivale` : T2 → T3 → T5 → T8. `Diplomacy`, `Config`, `ColonyGone`, `Pause` : T3 → T6. `Force`, `interregne.mixins.json` : T4 → T5. `DiplomacySyncPayload` : T3 seule. `Anchors`, `Batiments`, `UiScenarios`, `TutoShots` : T7 → T8.
- **T3 et T4 en parallèle** : possible parce que T2 a déjà sorti d'`WarAssaults`, `AssaultTroop` et `Rivale` tout ce que T4 doit changer. T4 ne touche ni `WarAssaults`, ni `WarMarches`, ni `Rivale` ; T3 ne touche ni `Force`, ni `AssaultTroop`, ni les mixins.
- Les tâches en parallèle partagent un worktree : si la compilation casse dans un fichier qui n'est pas à toi, attends son auteur, ne le corrige pas.

## 5. Preuve de chaque critère

| « Fini » | Preuve |
|---|---|
| 1. S14 | GameTests : étendard et troupes du même `Depart`, avec route, sans route, terrain en eau, rivière entre l'étendard et le mur, contre la rivale ; toute troupe à 12 blocs au plus. Ligne `[war] départ` et capture contre une ville de joueur et contre la rivale |
| 2. S15 | Serveur dédié, deux clients, au moins 18 attaquants, ville murée. Captures : rassemblement, brèche, repli. Positions relevées chaque seconde : aucune troupe immobile plus de 15 s hors combat ou hors poste, aucune à plus de 48 blocs du front |
| 3. Force | Table niv. 1 à 5, attaque et défense, dégâts **encaissés** dans les deux sens, contingent allié compris. Quatre captures, une par bonus |
| 4. S35 | UiShot de chaque état à côté de la maquette, `1280x720@3` compris ; prix de la route vu quand elle manque ; bilan des quatre issues, vu des deux camps |
| 5. Anciens mots | `grep` des mots et clés retirés sur la liste S35, sortie vide ou reste justifié ; carte du tuto et flèche vers « Attaquer » capturées |
| 6. S34 | Capture de la page ; soldes avant et après : +300, +6, +50 ; GameTests : dépôt détruit, un seul bâtiment détruit, seconde tentative |
| 7. S20, S21 | Captures du catalogue, de l'Aide et de la fiche des quatre bâtiments, en jeu |
| 8. Caravanes | GameTests : non-alliée pillable, alliée non ; protégée ou tuto non ; sans ville non ; vide sans revanche ; escorte qui riposte sans attaquer un passant ; revanche gratuite 1 h puis payante ; pilleur enregistré ; ville supprimée oubliée |
| 9. Aucun gel | Ticks de la bataille (médiane, 99e centile, pire) comparés au même monde sans bataille ; `fps_banc.sh` A B A B contre `58e1ca10`, sans autre Minecraft |
| 10. Final | Agent neuf en contre-visite, 3 à 5 captures, JUnit complet, GameTests ×3, `checkEnv` sans `PROBLÈME` |
| Règle à ne pas casser | GameTest : deux joueurs d'une même ville ne se blessent ni en paix, ni en bataille, ni autour d'une caravane |

Limite connue : FPS et partie à deux clients exigent une machine libre. Sans créneau avant l'échéance, le critère est rendu « non prouvé », pas « fini ».

## 6. Bilan des critiques

**Retenues** (vérifiées dans le code ou le bytecode) : ordres ignorés au combat et sortie par la herse (§C) ; plafond de 20 % et précision des flèches (§D) ; contingents alliés (§D) ; pause (§B) ; chargement de la zone (§A) ; chemin à pied jusqu'au mur (§A) ; cycle de vie de la défense avant l'assaut, contingents, trois cas sans 60 s (§C) ; sortie du joueur contre la rivale et échec sans perte (§B) ; réglages de la rivale (§D) ; Influence et bouclier par complicité (§B) ; montant réellement payé et refus à l'arrivée (§B) ; sens de `REDDITION` et bilan (§B, §G) ; tests, commandes et scripts qui déclarent une guerre seule (§B) ; ville supprimée, deux villes par contrat, caravane vide, joueur sans ville (§E) ; prix vu (§B) ; seuils de repli (§C) ; exactitude des 6 caisses et pack du dépôt (§F) ; guidage du tuto (§F) ; direction nulle (§A) ; même ville (§5).

**Écartées, en tout ou partie** :
- « La fermeture par seconde peut tourner avant le retrait du drapeau de pause » : faux. `Pause.pause` rappelle les campagnes puis lève le drapeau dans la même méthode, sur le fil du serveur ; rien ne passe entre les deux. Le reste de la critique est retenu.
- « Il faut faire glisser l'arrivée et le départ pendant la pause » : sans objet, la pause annule la guerre. Seul le droit de revanche glisse.
- « T3 et T4 ne peuvent pas aller en parallèle » : vrai pour l'ancien découpage. Levé par `Force.equiper`, posé par T2.
- « T7 après T6 » : inutile, T3 pose tous les champs de la synchro et T6 ne touche pas aux écrans.
- « Laisser le joueur se rendre » étendu au joueur attaqué par la rivale : non, son refus est une règle existante du tuto.
