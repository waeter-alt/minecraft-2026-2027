# Chantier « commerce et cuisine » : conception

Référence : la fiche (`.claude/oneshot/commerce-cuisine/fiche.md`) et `maquettes/` à côté (`planche.png` = toutes les vues, `*-code.html` = durées, trajectoires et textes exacts). Maquettes en 1280x720, échelle 3 : **1 pixel d'interface = 3 pixels d'image**. Textes des maquettes repris tels quels, sur les mêmes lignes. Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`.

## 0. Points à lire d'abord

**Aucun critère de « fini » n'est impossible.** Aucun fichier de `routes/*` n'est à modifier. Quatre points ont un effet pour le joueur et ne sont pas dans la fiche. Le chantier code la proposition ci-dessous, et la question remonte :

| # | Constat | Proposé |
|---|---|---|
| Q1 | Les 15 plats du chef (cuisine niveau 4) arrivent **déjà allumés**. | Rien ne change dans la production : ils restent allumés. Comme tout plat allumé, ils rejoignent le menu, mais **après** les plats choisis par le joueur et seulement s'il reste de la place. Ils ne remplacent rien. |
| Q2 | Un restaurant niveau 1 n'a que 5 places, et le jeu les remplit seul avec les viandes cuites. Le plat choisi n'y entrerait souvent jamais. | Le plat choisi prend la place d'un plat mis **par le jeu** (jamais d'un plat mis par le joueur), en gardant au moins un de ces plats. Isolé dans une seule méthode, `MenuCuisine.placer`, facile à retirer. |
| Q3 | Quantité de l'offre. | Une seule caisse, au choix parmi les cinq. Tant que l'offre tient, la quantité est bloquée à 1. Bouton « Acheter · Offerte » (sur le modèle de « Bâtir · Offerte »). |
| Q4 | Route impossible (porte trop loin, aucun tracé) : l'étape bloquerait la carte. | La carte passe aux étapes facultatives suivantes ; un nouvel essai rouvre l'étape. Mécanisme : 2.4. |

Q2 change ce que mangent les habitants : le rapport final le signale comme changement de comportement.

Deux faits à connaître :
- **La cuisine se débloque au niveau 3 de la ville** (`BuildingUnlocks`), alors que le tuto s'arrête au niveau 2. Son écran arrive donc souvent après la carte de fin. Il doit s'ouvrir quand même : `ClientTutorial.actif()` reste vrai après la fin, sauf si le joueur a passé le tuto. Dans ce cas aucune pause ne s'ouvre, comme aujourd'hui.
- Le relais et le commerce sont des étapes facultatives, suivies **après** la carte « Et maintenant ? » (`Parcours.suivi`), sauf si le joueur les commence plus tôt. L'ordre ne change pas.

## 1. Constats dans le code

- Pauses : `Explication` (énumération, `due`, `ECART` 60 s, `retenue`, `abandonnee`), `ExplicationScreen` (page dessinée, croix, bouton, `parent`), `Visite`/`VisiteScreen` (moment calme, abandon à l'acte GUERRE), « Revoir … » dans `TutorialScreen`. `ExplicationScreen.page()` et les hauteurs sont écrites en dur pour le dépôt et la guerre.
- `NoAutoOpenTest` interdit `setScreen(`, `openOn(` et `.open(` dans `client/tutorial`, sauf dans quatre écrans dont `ExplicationScreen` et `VisiteScreen`.
- `ImperialRoutes.open` (à nous) appelle `RouteSite.launch(level, new RouteBuilder(level, plan), seconds, …)`. `launch` accepte tout `RouteWork` et pose `ceil(cells*age/durée)` cellules par `slice(i)`. La durée vient de `Config.IMPERIAL_ROAD_SECONDS`.
- `Contracts` : `buyImperial` → `commanderImperial` → `orderImperial` ; `sellImperial` → `dispatchImperial` ; `sellHotelVentes` → `dispatchHotelVentes`. `occupied()` compare à `capacity = niveau*2`. `abortAchat` et `plunderAchat` (à l'aller) **rendent les caisses au stock de l'Empire**.
- `Kitchen.autoMenu` ne remplit le menu **que s'il est vide**. `RestaurantMenuModule.addMenuItem` refuse en silence au-delà de `niveau*5`.
- `Kitchen.cookSurplus` ne cuit rien tant qu'**un seul** plat du menu manque de stock (`stocked`).
- `HutProduction.onServerTick` saute un bâtiment sans employé ou dont la zone n'est pas chargée : `Kitchen.tick` ne voit pas ces restaurants.
- Le serveur n'accepte un « vu » que s'il respecte `[a-z0-9_.:-]{1,64}` (`Tutorial.TIP_ID`) et refuse le reste **sans message**. Le cas `SEEN` n'a pas d'autre condition : il marche tuto passé ou coupé.
- MineColonies redonne le numéro d'une ville supprimée à la suivante. `ColonyGone.forgetOwnData` est l'endroit où nos données par ville s'oublient ; `endRelations` et `Contracts.cancelOf` servent **aussi** à une ville abandonnée, qui garde ses routes.
- `GesteHud`/`Monde` : le relais n'est aujourd'hui pas une cible de la flèche du monde (cas particulier `routeImperiale`). `Acte1.route` n'encadre que `Anchors.RELAIS_ROUTE`. `Anchors.PREFIX_RELAIS` accepte tout identifiant `relais.*`.

## 2. Architecture

### 2.1 Chiffres du chantier de route (critère 2)
- `commerce/ChantierRoute` (nouveau) : un `RouteWork` qui enveloppe le `RouteBuilder` et compte les `slice` faits. État statique par clé (ville, porte) : `total`, `poses`, `secondes`, retiré à la fin, à l'échec, à l'arrêt du serveur et dans `ImperialRoutes.forget` (ville disparue).
- **Unité du compteur : les cellules du tracé**, `total = plan.length()`, `poses` = nombre de `slice` faits. C'est le nombre que le tchat annonce déjà (« Chantier de la route impériale : N blocs »). Le total des blocs posés n'est pas connaissable au départ : `RouteSite` ne calcule une tranche qu'à son tour.
- Temps restant = `ceil((1 - poses/total) * secondes)`, calculé par le serveur.
- Le relais interroge déjà toutes les 10 ticks ; le client interpole entre deux réponses, sans jamais dépasser le dernier `total` ni reculer.
- **Contrat réseau, posé en entier par le lot 1** (codec à la main : écriture et lecture dans le même ordre, test aller-retour) :

| Paquet | Champs nouveaux | Pour |
|---|---|---|
| `RelaisStatePayload.Dock` | `poses`, `total`, `secondesRestantes` | page de chantier |
| `RelaisStatePayload.Imperial` | `offre` (booléen : première caisse encore offerte) | bouton « Acheter · Offerte », quantité bloquée à 1 |
| `RelaisStatePayload.Row` | `offerte` | `enCours()` et `complet()` l'ignorent ; prix affiché « Offerte », jamais « 1 » |
| `RelaisActionPayload` | `offre` (le joueur a cliqué sur l'offre) | refus sans débit si elle vient d'être prise |

  Chaque record garde un **constructeur de compatibilité** à l'ancienne signature (valeurs 0 et faux) : `UiScenarios`, `AchatPrixClientTest` et `RelaisDesk` compilent sans être touchés.
- Pendant l'étude (`STUDYING`, pas encore de plan) : `total = 0`, scène et ouvriers sans compteur ni barre, avec la phrase existante « La route impériale est en chantier. ».

### 2.2 Page de chantier et « Route ouverte ! »
- `client/hut/PageRoute` (nouveau), appelée par `RelaisBody.empire()` quand l'état est BUILDING, ou OPEN et pas encore vu. Tout vient de `relais-code.html` : images fixes sol et route, blocs révélés en quadrilatères projetés dans un ordre pseudo-aléatoire, chute de 18 px et éclair jaune, deux ouvriers, poussière, compteur « N / TOTAL blocs », barre verte, « Encore X s ».
- La part de route visible suit `poses/total`, pas une durée à part.
- Fin : lumière le long de la route (1,1 s), « Route ouverte ! », confettis, fanfare, bouton « Envoyer une caravane » qui mène au comptoir. **Aucune caravane sur le décor.** Coups de pioche pendant le chantier. Sons vanilla, au volume normal du jeu.
- Vue une fois par joueur et par ville : identifiant `relais.ouverte.<numéro>.<x>_<y>_<z>` dans `vus` (numéro et centre de la ville, lus sur la vue de colonie), construit par une seule fonction pure, `PageRoute.vuId`. Il ne contient ni `|` (la clé `RegionalTreasury.keyOf` serait refusée en silence), ni nom de ville. Le centre distingue une ville refondée sous le même numéro. S'affiche donc aussi à la reconnexion et si la route a fini sans lui. Le clic sur le bouton **ou** la fermeture la marque vue. Test : l'identifiant passe `TIP_ID`, coordonnées négatives comprises, et il est relu après sauvegarde.
- Coût : aucune allocation par image pour les blocs déjà posés ; confettis bornés à 150.

### 2.3 Pauses (critères 1, 5, 6)
`Explication` gagne trois valeurs, d'une page chacune :

| Pause | Due | Ouverture |
|---|---|---|
| `RELAIS` | `niveau("relais_commercial") >= 1` | prochain moment calme |
| `CARAVANES` | action de ville `caravane` faite | chez celui qui vient de cliquer, hors danger : tout de suite, par-dessus le relais ; sinon prochain moment calme |
| `CUISINE` | `niveau("kitchen") >= 1` | prochain moment calme |

- Ces trois pauses **ignorent l'écart de 60 s**, ne sont **jamais abandonnées** par la guerre et s'ouvrent pendant l'acte GUERRE dès qu'il n'y a ni assaut, ni combat. La vue de construction les retient jusqu'à sa fermeture. L'état dû se déduit de la ville (niveau, action), donc rien ne se perd à la reconnexion.
- Vues une fois par joueur (`pause.relais`, `pause.caravanes`, `pause.cuisine`), relisibles dans la page « Tutoriel ». Relais démoli puis reconstruit : l'écran ne revient pas. Deux pauses dues ensemble : l'une après l'autre, au moment calme suivant, dans l'ordre RELAIS, CARAVANES, CUISINE.
- `RELAIS`, route déjà ouverte : la ligne « Commence par ouvrir la route impériale. » et son filet sautent, la page rétrécit.
- Textes (à la ligne près, `**gras**`) :
  - Le relais : « Ton relais envoie / des caravanes ! » ; « **Échange** tes caisses / avec les villes alliées. » ; « **Achète et vends** à l'Empire, / même loin de la cité. » ; « Commence par ouvrir / la route impériale. » ; « Compris ».
  - Les caravanes : « Ta caravane est en route ! » ; « Si tu es en guerre contre un joueur, / il peut la **piller**. » ; « **Accompagne-la** pour la défendre. » ; « **Pille** aussi les siennes ! » ; « Compris ».
  - La cuisine : « Ta cuisine prépare de vrais plats ! » ; « **Choisis** les plats à cuisiner / avec les réserves de l'entrepôt. » ; « Ils s'ajoutent **tout seuls** / au menu du restaurant. » ; « Des repas **variés** rendent / tes habitants plus heureux. » ; « Choisir un plat ».
- « Choisir un plat » ouvre `ArtisanRecipesScreen` (module `crafting`) de la cuisine la plus récente. Un cadre fléché montre un plat, puis « Activer », jusqu'au premier plat allumé (action `plat`). Le plat visé est éteint, à son niveau, **accepté par le menu du restaurant** (`getEdibles`, au niveau du restaurant de la ville, niveau 1 sans restaurant), de préférence faisable avec l'entrepôt. Le serveur le calcule et l'envoie dans l'état de la page (`vise`, clé de recette). Aucun plat dans ce cas : pas de flèche, la page s'ouvre simplement. La croix et Échap ferment sans ouvrir. Si la vue de la cuisine n'est pas encore chargée, le bouton ferme simplement et la flèche du monde ne ment pas.
- `ExplicationScreen` : la page devient un choix par valeur (hauteur, dessin), sans second système.
- **Ouverture par-dessus le relais** : l'action `caravane` part à tous les membres sans dire qui a envoyé. `RelaisBody` appelle donc `ClientTutorial.caravaneEnvoyee()` au clic d'envoi (achat, vente de caisse, vente d'objets). L'écran s'ouvre par-dessus si l'action arrive dans les 5 s, que la fenêtre du relais est encore ouverte et que `Moment.danger()` est faux. Sinon : règle du moment calme. L'entrée est une méthode à part (`ExplicationScreen.parDessus`), pas `montrer`, réservée à UiShot (parent nul, animation finie). Fermé par le bouton, la croix ou un danger : retour au relais (`parent`), pas au jeu ; coupé par un danger, il n'est pas « vu » et revient au calme.
- **Dessins animés, à ne pas oublier** : `relais-A.png` et `cuisine-f.png` montrent un bandeau **vide** parce que l'animation est dessinée par-dessus. Un bandeau marron vide en jeu = critère raté.
  - Relais (`relais-code.html`, fonction `relais`) : la charrette va du relais (à gauche) à la cité (à droite) le long des pointillés, tour de 5 s et courte pause (`s/5 % 1.12`), léger cahot, fondu aux deux bouts. L'interdiction de l'icône de caravane ne vise **que** la page « Route ouverte ! ».
  - Cuisine (`cuisine-code.html`, fonction `tour`) : tapis ; ingrédients `c0`-`c5` qui entrent à gauche, un toutes les 1,5 s ; four au centre qui gonfle à chaque passage, trois fumées ; plats `p0`-`p5` qui sortent à droite ; deux habitants `h0`, `h1` qui sautent ; cœurs qui montent.
  - Mêmes trajectoires et durées que le HTML, tout découpé au bandeau. Preuve par une suite de 4 images prises à des instants différents.

### 2.4 Étapes du tuto (critère 3)
Dans `Parcours`, facultatives, après `ROUTE_IMPERIALE`, chacune après la précédente :

| Objectif | Titre | Raison | Où |
|---|---|---|---|
| `achat_caisse` | Achète une caisse | L'Empire t'offre la première. | Relais commercial › Empire |
| `vente_caisse` | Vends une caisse | (aucune) | Relais commercial › Empire |
| `vente_objet` | Vends un objet | Choisis dans ton entrepôt. | Relais commercial › Ventes |

- Pied « Facultatif », icône du relais. Récompense 0 : les prix sont hors périmètre. Une étape faite d'avance compte.
- `Tutorial.onCaravane(colony, player, action)`, appelé une fois le contrat créé, à la fin de `commanderImperial` (et de l'offre), `sellImperial`, `sellHotelVentes`. Il note l'action et `caravane`. Un échange accepté entre villes note seulement `caravane`, **pour la ville vendeuse** (c'est sa caravane qui part, même si l'acheteur a cliqué) : l'écran s'ouvre au prochain moment calme de ses membres, jamais chez l'acheteur. Un crochet qui échoue ne doit jamais annuler une caravane (même `try` que `onRoute`).
- L'action est celle de **la ville** : reconnexion et second membre n'ont rien à refaire. Une caravane pillée ou perdue ne défait pas l'étape.

- **Route impossible (Q4)** : action de ville `route.impossible`, sauvée et synchronisée comme `AMELIORATION_LACHEE`, hors des objectifs. `Parcours.ouvert` répond faux pour `ROUTE_IMPERIALE` tant qu'elle est là : `suivi` saute l'étape (même si elle était la dernière avancée) et montre ferme, bûcheron, tour, taverne. Les étapes de commerce restent fermées, elles viennent après la route.
  - Posée par `Tutorial.onRouteImpossible(colony, true)` : dans `ImperialRoutes.fail` (aucun tracé), et dans `RelaisDesk` quand il envoie l'état d'une ville sans route dont **aucune** destination n'est possible (liste vide, ou toutes `TOO_FAR` ou `FAILED`). Une porte trop loin n'a pas de bouton, donc `open` ne sera jamais appelé : c'est l'ouverture du relais qui la constate, et le joueur y lit la raison.
  - Retirée par `onRouteImpossible(colony, false)` quand un essai est payé et que l'étude démarre, et par `onRoute`. Jamais retirée parce que `FAILED` est vide : il n'est pas sauvé, un redémarrage rouvrirait l'étape.
  - Tests : les trois causes, le redémarrage, le nouvel essai.

### 2.5 Caisse offerte
- Drapeau par ville dans `Contracts` (même fichier sauvé que le contrat). Tout se joue sur le fil du serveur : vérifier, marquer, créer le contrat, d'un trait. Le second membre qui clique au même moment reçoit un refus et le prix normal rafraîchi ; il n'est **jamais débité** pour ce clic, car le paquet dit s'il demandait l'offre.
- `Contract.offerte` (sauvé) : prix **et prix unitaire** 0 (`orderImperial` met 1 au minimum, à contourner : `total()` afficherait 1 Couronne), hors de `occupied()` et du compte affiché au client, **jamais prélevée sur le stock de l'Empire ni rendue à ce stock** par `abortAchat` et `plunderAchat`. Messages sans « 0 Couronne rendue ».
- Caisse épuisée à l'Empire : tant que l'offre tient, les cinq tuiles restent cliquables et le stock n'est pas vérifié.
- **Oubli** : `Contracts.oublierOffre(colony)` appelé par `ColonyGone.forgetOwnData`, et les numéros d'offre prise ajoutés à `ColonyGone.hasOwnData`. **Pas dans `cancelOf`** : une ville abandonnée puis reprise regagnerait une caisse. Test « ville supprimée puis refondée sous le même numéro » et test « ville abandonnée ».
- Conditions gardées : membre, relais construit, route ouverte, entrepôt construit. Sans entrepôt, bouton grisé avec la raison existante, et l'offre n'est pas consommée.
- Une fois partie, l'offre est consommée, même si la caravane est pillée. Le drapeau survit à la démolition du relais. L'offre vaut pour toute ville, tuto passé compris ; pas si le tuto est coupé dans la config.

### 2.6 Flèches (critère 4)
Le relais devient une cible normale de la flèche du monde pour `route`, `achat_caisse`, `vente_caisse`, `vente_objet` (`GesteHud.cibleType`, à la place du cas `routeImperiale` ; `CarteHud` lit la même fonction pour la flèche de bord, son libellé et le texte de la carte : les relire ensemble). Puis, dans la fenêtre, un seul cadre à la fois :

| Étape | Clics |
|---|---|
| Route | onglet Empire → « Ouvrir la route » |
| Achète une caisse | onglet Empire → (« Envoyer une caravane » si la page de fin est là) → volet « Acheter » → une caisse → « Acheter · Offerte » |
| Vends une caisse | onglet Empire → volet « Vendre » → une caisse que la ville possède → bouton d'envoi |
| Vends un objet | onglet Ventes → un objet → « Vendre la cargaison » |
| Cuisine (sans carte, après l'écran) | le plat visé → « Activer » |

- Un clic déjà fait est sauté (l'onglet est déjà ouvert, la caisse déjà choisie). Ancres nouvelles `relais.onglet.empire`, `relais.onglet.ventes`, `relais.volet.acheter`, `relais.volet.vendre`, `relais.caisse`, `relais.envoyer`, `relais.objet`, `relais.cargaison`, `cuisine.plat`, `cuisine.activer`. `Anchors` **jette tout identifiant inconnu** : le lot 1 pose les constantes et le préfixe `cuisine.` avant tout le monde. `ArtisanRecipesScreen` doit aussi être enregistré dans `Contenu` (lot 7). Les onglets se dessinent dans `HutScreen` (navigation de gauche) : poser l'ancre là, une seule ligne par onglet du corps.
- Bouton d'envoi grisé : pas de flèche dessus ; la raison existante est déjà affichée.
- Une ancre hors de la zone défilée : le cadre suit la règle existante d'`Anchors` (zone de découpe).

### 2.7 Plat allumé → menu du restaurant (critère 6)
`production/MenuCuisine` (règles pures, testables sans jeu) et son état sauvé par ville :
- `allumes` par cuisine : plats allumés **par le joueur** (action ON ajoute, OFF retire). Un plat du chef allumé d'office compte aussi, en second rang (Q1). La cuisson au four allumée d'office ne compte pas : `autoMenu` met déjà ces plats quand la viande existe. `ajoutes` et `auto` par restaurant : mis par la cuisine, mis par `autoMenu`. `refuses` : retirés du menu à la main.
- **Le retrait à la main n'est jamais deviné.** `MenuScreen`, seule page de menu du jeu, n'envoie plus `AlterRestaurantMenuItemMessage` mais une action à nous dans `ArtisanNetwork` (ajouter, retirer), avec le même contrôle de membre. Le serveur appelle `addMenuItem`/`removeMenuItem` et note le refus. Pas de mixin. Un plat à nous absent du menu **sans** ce geste (restaurant reconstruit, arrêt brutal entre deux sauvegardes) est simplement remis.
- Réconciliation : à chaque ON/OFF, à chaque geste du menu, et toutes les 100 ticks par `MenuCuisine.tick(colony)`, appelé **par ville, hors de la boucle des bâtiments** de `HutProduction` : un restaurant sans cuisinier ou loin des joueurs est traité aussi. Elle oublie l'état d'un restaurant ou d'une cuisine qui n'existe plus. « Dès que » veut donc dire 5 s au plus.
- Une place reste réservée à un plat que la cuisine n'a pas mis, tant que le joueur n'a rien refusé dans ce restaurant : un menu tout entier de plats sans ingrédients affamerait la ville.
- `MenuCuisine.forget(colony)` dans `ColonyGone.forgetOwnData`, ses numéros dans `hasOwnData`.

| Cas | Effet |
|---|---|
| Plat allumé, place libre | ajouté, noté « à nous » |
| Déjà au menu | rien, il reste au joueur |
| Pas de restaurant | en attente, ajouté dès que le restaurant existe |
| Menu plein, plat choisi par le joueur | remplace un plat `auto` (il en reste au moins un) ; sinon en attente, ajouté dès qu'une place se libère |
| Plat éteint, ou cuisine démolie | retiré seulement si la cuisine l'avait ajouté et si aucune autre cuisine ne l'allume |
| Menu plein, plat du chef allumé d'office | en attente, ne remplace rien |
| Plat `auto` retiré à la main | ne revient pas tant que le menu garde au moins un plat |
| Menu entièrement vidé à la main | rempli comme aujourd'hui (le jeu ne laisse pas un menu vide) |
| Plat de cuisine retiré à la main au restaurant | ne revient pas tant que le joueur ne l'éteint puis le rallume pas |
| Restaurant démoli puis reconstruit, même endroit | menu rempli de nouveau |
| Restaurant sans cuisinier, ou zone non chargée | même règle |
| Ville supprimée puis refondée au même numéro | aucun état hérité |
| Plusieurs restaurants | chacun suit la règle |

- Seuls les produits mangeables comptent (même filtre que la liste de `MenuScreen`) : la pâte ou le beurre ne vont pas au menu si le menu les refuse à la main.
- `autoMenu` continue tant que le menu ne contient que des plats `ajoutes`, **en sautant les `refuses`** : sinon, viandes retirées et ramen gardé, les viandes reviendraient toutes les 5 s. Un menu vide se remplit comme aujourd'hui, refus compris : c'est le filet contre la famine.
- `Kitchen.stocked` **ignore les plats `ajoutes`** : un seul ramen jamais fabriqué arrêterait sinon, sans message, la cuisson du surplus de viande pour les joueurs.
- Écran des recettes : menu plein et plat en attente → « Menu du restaurant complet : retire un plat d'abord. » dans la carte du plat. Sans restaurant : rien de plus, la ville le demande déjà.

### 2.8 Cas à couvrir

| Cas | Comportement |
|---|---|
| Pas de route possible (trop loin, aucune destination, aucun tracé) | Q4 et 2.4 ; message d'échec existant dans l'onglet Empire |
| Route déjà ouverte avant l'étape | étape Route déjà faite ; écran du relais sans sa dernière ligne ; « Route ouverte ! » une fois si jamais vue |
| Aucune caisse à vendre | la carte montre l'étape existante « Récolte les caisses » (flèche vers le dépôt) ou « Construis le dépôt » ; la caisse achetée compte aussi une fois livrée |
| Entrepôt vide | message existant « Rien à l'entrepôt que l'Empire rachète. » ; pas de flèche sur un objet absent |
| Entrepôt absent | flèche vers sa construction par la consigne existante ; l'offre n'est pas perdue |
| Contrats au maximum | l'offre part quand même ; pour une vente, raison existante et bouton grisé |
| Caravane pillée ou perdue | étape acquise, offre consommée |
| Deux clics sur l'offre | un seul contrat, aucun débit pour l'autre |
| Relais démoli puis reconstruit | la carte redemande un relais si une étape reste ; offre, actions et pauses vues gardées |
| Relais construit pendant la guerre | écran au premier calme, pendant l'acte |
| Restaurant puis cuisine, ou l'inverse | même menu à la fin |
| Échange avec un allié | écran « Les caravanes » pour la ville vendeuse, au calme |
| Autre membre dans son relais au même moment | rien ne surgit, écran au calme |
| Ville supprimée puis refondée | offre, page « Route ouverte ! » et état du menu neufs |
| Tuto passé ou coupé | ni pause, ni carte ; page de chantier et lien cuisine → menu marchent |

## 3. Découpage : un seul propriétaire par fichier

| Lot | Contenu | Possède | Dépend de |
|---|---|---|---|
| **1. Socle** | règles du tuto (2.4, route impossible), signatures `onCaravane`, `onRouteImpossible`, `onPlat`, `ClientTutorial.caravaneEnvoyee`, contrat réseau 2.1, ancres 2.6 | `tutorial/*`, `client/tutorial/Anchors`, `commerce/Relais*Payload` ; `ParcoursTest`, `TutorialRewardsTest`, `RelaisPayloadTest`, `TutorielTests`, `TutorielBinomeTests` ; objectifs dans `mod/docs/tutoriel.md` | rien |
| **2. Image des caravanes** | vraie capture et sa recette | texture `gui/tutoriel/caravanes.png`, `mod/docs/outils-de-test.md`, un script neuf dans `mod/tools` | rien |
| **3. Serveur du commerce** | 2.1, 2.5, appels des crochets | `commerce/*` sauf les paquets, `politics/ColonyGone` ; `CaisseOfferteTests`, `ChantierRouteTests`, `ColonyGoneTests` | 1 |
| **4. Fenêtre du relais** | 2.2, bouton de l'offre, ancres du relais | `client/hut/RelaisBody`, `PageRoute`, `HutScreen`, textures `gui/relais/*`, `client/dev/UiScenarios` ; `PageRouteTest` | 1 |
| **5. Pauses** | 2.3 | `client/tutorial/Explication*`, `Visite*`, `TutorialScreen`, `ClientTutorial`, `client/dev/TutoShots`, textures `gui/tutoriel/*` ; `ExplicationTest`, `VisiteTest`, `NoAutoOpenTest` | 1, 2 |
| **6. Cuisine et restaurant** | 2.7, plat visé, ancres de la page | `production/*`, `client/hut/ArtisanRecipesScreen`, `MenuScreen`, `dev/RestaurantScenario`, `politics/ColonyGone` (après le lot 3) ; `MenuCuisineTest`, `MenuCuisineTests` | 1, 3 |
| **7. Cartes et flèches** | 2.6, repli sans caisse | `client/tutorial/conseils/*`, `GesteHud`, `CarteHud`, `consigne/*` ; `ConseilsChoixTest`, tests de `consigne` ; cibles ajoutées à `TutoShots` et `UiScenarios` ; pauses et flèches dans `mod/docs/tutoriel.md` | 4, 5, 6 |

- Lots 1 et 2 d'abord, en parallèle ; puis 3, 4 et 5 ; 6 dès que 3 est fini ; 7 à la fin. La méthode `ClientTutorial.caravaneEnvoyee` (elle note l'heure du clic) est posée par le lot 1 ; le lot 5 reprend ensuite le fichier.
- Le lot 5 attend l'image du lot 2 : il n'y a jamais d'image provisoire.
- Besoin d'un fichier d'un autre lot : l'écrire dans « reste », ne pas l'éditer.
- Interdits à tous : `routes/*`, `walls/*`, `war/*`, `client/commerce/KingdomMapScreen`, `MapKey`, `colony/RouteSite`, donjons, `neo_version`.

**Vraie image des caravanes** (cadrage de `caravanes-4.png`) :
- **Un cheval de trait attelé à la grande charrette**, son conducteur, et un **joueur ennemi, épée levée, cerné de rouge** : c'est lui qui montre le pillage. La mule n'est que le repli sans Icy's Better Horses (`Contracts.freshAnimal`) : une image avec une mule = Icy's absent du client, à corriger.
- Monde de test avec route impériale ouverte (`/commerce empire 1 route` puis une vente), de jour, sur la route, Solas allumé, interface masquée, client caché et muet par `heavy.sh`.
- L'ennemi : un second client de test (2 au plus) ou un joueur factice à apparence de joueur, bras levé. Son contour rouge vient du vrai rendu des ennemis en jeu s'il s'affiche dans cette scène ; sinon il est tracé sur sa silhouette à la découpe, et la recette le dit.
- Recadrée à la taille de la maquette, versionnée. La recette (monde, commandes, position, découpe) va dans `outils-de-test.md`.

## 4. Risques

1. **Menu gelé** : `autoMenu` arrêté par un plat de cuisine affame la ville. Test dédié, à écrire avant le code.
2. **Stock de l'Empire gonflé** par une caisse offerte rendue (`abortAchat`, `plunderAchat`). Test sur les deux chemins.
3. **Refus oubliés ou inventés** : viandes retirées qui reviennent, ou plat refusé pour toujours après une reconstruction. Un test pour chacun.
4. **Codec du relais** : un champ lu dans le mauvais ordre casse toute la fenêtre. Test aller-retour des deux paquets.
5. **Pause par-dessus le relais** : l'action arrive par le réseau après le clic ; le joueur a pu fermer entre-temps. Alors la règle du moment calme la reprend.
6. **`suivi()`** : un repli « Récolte les caisses » ne doit pas changer l'objectif suivi, seulement la consigne affichée, sinon la carte oscille.
7. **Serveur arrêté pendant le chantier** : `RouteSite` finit ou rembourse déjà ; l'état statique se vide aussi, sinon un monde rouvert montre un vieux compteur.
8. **Petit écran** (427x240) : cadre qui sort de la fenêtre, texte qui passe à la ligne. Chaque cible UiShot existe aussi en `1280x720@3`.
9. **Identifiant refusé en silence** : tout nouvel identifiant « vu » passe un test contre `TIP_ID`.
10. **Données héritées** par une ville refondée sous le même numéro : tests de 2.5 et 2.7.
11. **FPS** : la page de chantier et les confettis ne tournent que fenêtre ouverte.

## 5. Preuve de chaque critère

| Critère | Preuve |
|---|---|
| 1. Écran du relais | JUnit `ExplicationTest` : dû au niveau 1, une fois, sans l'écart, pendant l'acte de guerre, pas pendant l'assaut, retenu puis rendu après la vue de construction, reconnexion. Suite de 4 captures où la charrette avance, à côté de `relais-A.png` et de `relais-code.html` ; variante route ouverte |
| 2. Route en chantier | GameTest : `poses` croît, finit à `total`, secondes cohérentes. Suite de captures étude, 10 %, 50 %, 90 %, « Route ouverte ! », prise sur un **vrai chantier** : les chiffres de l'image comparés à ceux écrits au même instant dans le journal du serveur |
| 3. Étapes | JUnit : ordre, facultatif, déjà fait. GameTests : départ = réussite pour les trois ; offre une fois par ville, contrats pleins, deux membres, sans entrepôt, annulation et pillage sans toucher au stock, relais démoli puis reconstruit ; sauvegarde et relecture des données |
| 4. Flèches | JUnit : pour chaque étape et chaque état de fenêtre, un seul cadre et le bon. Une capture par clic du tableau 2.6, en 1920x1080 et `1280x720@3` |
| 5. Les caravanes | JUnit : due à la première action `caravane`, une fois ; par-dessus le relais seulement chez l'envoyeur et hors danger. Test du texte exact. Capture avec la vraie image, à côté de `caravanes-4.png` |
| 6. Cuisine | `MenuCuisineTest` : chaque ligne du tableau 2.7, deux ordres de construction. GameTest avec de vrais bâtiments si la ville de test le permet, sinon le dire. Captures : suite de 4 images de l'écran animé (tapis, four, plats, habitants, cœurs) à côté de `cuisine-f.png` et de `cuisine-code.html`, flèche sur un plat, puis sur « Activer », menu du restaurant avec le plat |
| 7. Tuto entier | Partie d'un joueur naïf menée après ce workflow par la session qui pilote (pas une tâche). Ici : JUnit qui déroule `Parcours` de la première étape à la dernière, commerce compris, et une seconde fois route impossible, sans objectif bloqué |

## 6. Pas vérifié à ce stade

- Rien n'a été compilé ni lancé : cette conception vient de la lecture du code.
- La liste réelle des plats d'une cuisine de niveau 1 acceptés par un menu de niveau 1. Le lot 6 l'écrit dans son compte rendu ; si elle est vide, c'est une question pour Duncan (l'écran promet un choix).
- Si le contour rouge des ennemis s'affiche hors d'un assaut, pour l'image des caravanes.
- MineColonies ne fournit un plan de cuisine que dans 4 styles (ancientathens, caledonia, fortress, pagoda) : comment le catalogue la propose dans les autres n'a pas été contrôlé en jeu.

## 7. Critiques reçues : ce qui a été retenu

Les critiques ont été comparées au code. Aucune n'a été trouvée fausse. Quatre remèdes diffèrent de celui proposé :

| Critique | Choix fait | Pourquoi |
|---|---|---|
| Refus d'un plat `auto` : garder un filet « menu sans plat servable » | le filet ne joue que sur un menu **vide** | avec « servable », les viandes reviendraient dès que le ramen manque, soit le défaut signalé |
| Retrait à la main : mixin ou message à nous | message à nous | pas de mixin, et `MenuScreen` est la seule page de menu |
| Route impossible déduite par le serveur | constatée à l'échec et à l'ouverture du relais | le joueur lit la raison avant que la carte change, et rien à calculer en boucle |
| Q1 et Q2 codées avant réponse | Q1 ne change plus la production ; Q2 isolée dans une méthode | au plus près de la décision « un plat allumé s'ajoute tout seul » |
