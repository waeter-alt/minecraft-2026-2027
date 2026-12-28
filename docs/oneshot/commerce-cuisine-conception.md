# Chantier « commerce et cuisine » : conception

Référence : la fiche (`.claude/oneshot/commerce-cuisine/fiche.md`) et `maquettes/` à côté (`planche.png` = toutes les vues, `*-code.html` = durées, trajectoires et textes exacts). Maquettes en 1280x720, échelle 3 : **1 pixel d'interface = 3 pixels d'image**. Textes des maquettes repris tels quels, sur les mêmes lignes. Chemins Java relatifs à `mod/src/main/java/fr/kodistan/interregne/`.

## 0. Points à lire d'abord

**Aucun critère de « fini » n'est impossible.** Aucun fichier de `routes/*` n'est à modifier. Quatre points ont un effet pour le joueur et ne sont pas dans la fiche. Le chantier code la proposition ci-dessous, et la question remonte :

| # | Constat | Proposé |
|---|---|---|
| Q1 | Les 15 plats du chef (cuisine niveau 4) arrivent **déjà allumés**, les autres éteints. Appliquer « un plat allumé s'ajoute au menu » à ces 15 remplirait le menu d'un coup, sans choix du joueur. | Dans la cuisine, ils arrivent éteints comme les autres. La cuisson au four reste allumée d'office et ne compte que si le joueur la rallume lui-même. |
| Q2 | Un restaurant niveau 1 n'a que 5 places, et le jeu les remplit seul avec les viandes cuites. Le plat choisi n'y entrerait souvent jamais. | Le plat choisi prend la place d'un plat mis **par le jeu** (jamais d'un plat mis par le joueur), en gardant au moins un de ces plats. |
| Q3 | Quantité de l'offre. | Une seule caisse, au choix parmi les cinq. Tant que l'offre tient, la quantité est bloquée à 1. Bouton « Acheter · Offerte » (sur le modèle de « Bâtir · Offerte »). |
| Q4 | Route impossible (porte trop loin, aucun tracé) : l'étape bloquerait la carte. | La carte passe aux étapes facultatives suivantes ; un nouvel essai réussi rouvre la suite. |

Deux faits à connaître :
- **La cuisine se débloque au niveau 3 de la ville** (`BuildingUnlocks`), alors que le tuto s'arrête au niveau 2. Son écran arrive donc souvent après la carte de fin. Il doit s'ouvrir quand même : `ClientTutorial.actif()` reste vrai après la fin, sauf si le joueur a passé le tuto. Dans ce cas aucune pause ne s'ouvre, comme aujourd'hui.
- Le relais et le commerce sont des étapes facultatives, suivies **après** la carte « Et maintenant ? » (`Parcours.suivi`), sauf si le joueur les commence plus tôt. L'ordre ne change pas.

## 1. Constats dans le code

- Pauses : `Explication` (énumération, `due`, `ECART` 60 s, `retenue`, `abandonnee`), `ExplicationScreen` (page dessinée, croix, bouton, `parent`), `Visite`/`VisiteScreen` (moment calme, abandon à l'acte GUERRE), « Revoir … » dans `TutorialScreen`. `ExplicationScreen.page()` et les hauteurs sont écrites en dur pour le dépôt et la guerre.
- `NoAutoOpenTest` interdit `setScreen(`, `openOn(` et `.open(` dans `client/tutorial`, sauf dans quatre écrans dont `ExplicationScreen` et `VisiteScreen`.
- `ImperialRoutes.open` (à nous) appelle `RouteSite.launch(level, new RouteBuilder(level, plan), seconds, …)`. `launch` accepte tout `RouteWork` et pose `ceil(cells*age/durée)` cellules par `slice(i)`. La durée vient de `Config.IMPERIAL_ROAD_SECONDS`.
- `Contracts` : `buyImperial` → `commanderImperial` → `orderImperial` ; `sellImperial` → `dispatchImperial` ; `sellHotelVentes` → `dispatchHotelVentes`. `occupied()` compare à `capacity = niveau*2`. `abortAchat` et `plunderAchat` (à l'aller) **rendent les caisses au stock de l'Empire**.
- `Kitchen.autoMenu` ne remplit le menu **que s'il est vide**. `RestaurantMenuModule.addMenuItem` refuse en silence au-delà de `niveau*5`.
- `GesteHud`/`Monde` : le relais n'est aujourd'hui pas une cible de la flèche du monde (cas particulier `routeImperiale`). `Acte1.route` n'encadre que `Anchors.RELAIS_ROUTE`. `Anchors.PREFIX_RELAIS` accepte tout identifiant `relais.*`.

## 2. Architecture

### 2.1 Chiffres du chantier de route (critère 2)
- `commerce/ChantierRoute` (nouveau) : un `RouteWork` qui enveloppe le `RouteBuilder` et compte les `slice` faits. État statique par clé (ville, porte) : `total`, `poses`, `secondes`, retiré à la fin, à l'échec et à l'arrêt du serveur.
- **Unité du compteur** : la maquette dit « blocs ». Compter les blocs réellement posés si `slice(i)` les donne par sa taille ; sinon les cellules, soit `plan.length()`, le nombre déjà annoncé dans le tchat (« Chantier de la route impériale : N blocs »). L'implémenteur vérifie lequel des deux et le note ; le total et les posés sont toujours dans la même unité.
- Temps restant = `ceil((1 - poses/total) * secondes)`, calculé par le serveur.
- `RelaisStatePayload.Dock` gagne `poses`, `total`, `secondesRestantes` (codec écrit à la main : lecture et écriture dans le même ordre). Le relais interroge déjà toutes les 10 ticks ; le client interpole entre deux réponses, sans jamais dépasser le dernier `total` ni reculer.
- Pendant l'étude (`STUDYING`, pas encore de plan) : `total = 0`, scène et ouvriers sans compteur ni barre, avec la phrase existante « La route impériale est en chantier. ».

### 2.2 Page de chantier et « Route ouverte ! »
- `client/hut/PageRoute` (nouveau), appelée par `RelaisBody.empire()` quand l'état est BUILDING, ou OPEN et pas encore vu. Tout vient de `relais-code.html` : images fixes sol et route, blocs révélés en quadrilatères projetés dans un ordre pseudo-aléatoire, chute de 18 px et éclair jaune, deux ouvriers, poussière, compteur « N / TOTAL blocs », barre verte, « Encore X s ».
- La part de route visible suit `poses/total`, pas une durée à part.
- Fin : lumière le long de la route (1,1 s), « Route ouverte ! », confettis, fanfare, bouton « Envoyer une caravane » qui mène au comptoir. **Aucune caravane sur le décor.** Coups de pioche pendant le chantier. Sons vanilla, au volume normal du jeu.
- Vue une fois par joueur et par ville : identifiant `relais.ouverte.<ville>` dans `vus`. S'affiche donc aussi à la reconnexion et si la route a fini sans lui. Le clic sur le bouton **ou** la fermeture la marque vue. L'implémenteur vérifie que `vus` s'enregistre aussi quand le tuto est passé ou coupé ; sinon la page reste vue pour la session.
- Coût : aucune allocation par image pour les blocs déjà posés ; confettis bornés à 150.

### 2.3 Pauses (critères 1, 5, 6)
`Explication` gagne trois valeurs, d'une page chacune :

| Pause | Due | Ouverture |
|---|---|---|
| `RELAIS` | `niveau("relais_commercial") >= 1` | prochain moment calme |
| `CARAVANES` | action de ville `caravane` faite | tout de suite, par-dessus la fenêtre du relais, pour celui qui l'envoie ; prochain moment calme pour les autres membres |
| `CUISINE` | `niveau("kitchen") >= 1` | prochain moment calme |

- Ces trois pauses **ignorent l'écart de 60 s**, ne sont **jamais abandonnées** par la guerre et s'ouvrent pendant l'acte GUERRE dès qu'il n'y a ni assaut, ni combat. La vue de construction les retient jusqu'à sa fermeture. L'état dû se déduit de la ville (niveau, action), donc rien ne se perd à la reconnexion.
- Vues une fois par joueur (`pause.relais`, `pause.caravanes`, `pause.cuisine`), relisibles dans la page « Tutoriel ». Relais démoli puis reconstruit : l'écran ne revient pas. Deux pauses dues ensemble : l'une après l'autre, au moment calme suivant, dans l'ordre RELAIS, CARAVANES, CUISINE.
- `RELAIS`, route déjà ouverte : la ligne « Commence par ouvrir la route impériale. » et son filet sautent, la page rétrécit.
- Textes (à la ligne près, `**gras**`) :
  - Le relais : « Ton relais envoie / des caravanes ! » ; « **Échange** tes caisses / avec les villes alliées. » ; « **Achète et vends** à l'Empire, / même loin de la cité. » ; « Commence par ouvrir / la route impériale. » ; « Compris ».
  - Les caravanes : « Ta caravane est en route ! » ; « Si tu es en guerre contre un joueur, / il peut la **piller**. » ; « **Accompagne-la** pour la défendre. » ; « **Pille** aussi les siennes ! » ; « Compris ».
  - La cuisine : « Ta cuisine prépare de vrais plats ! » ; « **Choisis** les plats à cuisiner / avec les réserves de l'entrepôt. » ; « Ils s'ajoutent **tout seuls** / au menu du restaurant. » ; « Des repas **variés** rendent / tes habitants plus heureux. » ; « Choisir un plat ».
- « Choisir un plat » ouvre `ArtisanRecipesScreen` (module `crafting`) de la cuisine la plus récente. Un cadre fléché montre un plat éteint disponible, puis « Activer », jusqu'au premier plat allumé (action `plat`). La croix et Échap ferment sans ouvrir. Si la vue de la cuisine n'est pas encore chargée, le bouton ferme simplement et la flèche du monde ne ment pas.
- `ExplicationScreen` : la page devient un choix par valeur (hauteur, dessin), sans second système. L'ouverture par-dessus le relais passe par `ExplicationScreen.montrer` avec `parent` = la fenêtre du relais, appelée quand l'action `caravane` arrive au client ; `NoAutoOpenTest` reste vert.

### 2.4 Étapes du tuto (critère 3)
Dans `Parcours`, facultatives, après `ROUTE_IMPERIALE`, chacune après la précédente :

| Objectif | Titre | Raison | Où |
|---|---|---|---|
| `achat_caisse` | Achète une caisse | L'Empire t'offre la première. | Relais commercial › Empire |
| `vente_caisse` | Vends une caisse | (aucune) | Relais commercial › Empire |
| `vente_objet` | Vends un objet | Choisis dans ton entrepôt. | Relais commercial › Ventes |

- Pied « Facultatif », icône du relais. Récompense 0 : les prix sont hors périmètre. Une étape faite d'avance compte.
- `Tutorial.onCaravane(colony, player, action)`, appelé une fois le contrat créé, à la fin de `commanderImperial` (et de l'offre), `sellImperial`, `sellHotelVentes`. Il note l'action et `caravane`. Un échange accepté entre villes note seulement `caravane`. Un crochet qui échoue ne doit jamais annuler une caravane (même `try` que `onRoute`).
- L'action est celle de **la ville** : reconnexion et second membre n'ont rien à refaire. Une caravane pillée ou perdue ne défait pas l'étape.

### 2.5 Caisse offerte
- Drapeau par ville dans `Contracts` (même fichier sauvé que le contrat). Tout se joue sur le fil du serveur : vérifier, marquer, créer le contrat, d'un trait. Le second membre qui clique au même moment reçoit un refus et le prix normal rafraîchi ; il n'est **jamais débité** pour ce clic, car le paquet dit s'il demandait l'offre.
- `Contract.offerte` (sauvé) : prix 0, hors de `occupied()` et du compte affiché au client, **jamais prélevée sur le stock de l'Empire ni rendue à ce stock** par `abortAchat` et `plunderAchat`. Messages sans « 0 Couronne rendue ».
- Conditions gardées : membre, relais construit, route ouverte, entrepôt construit. Sans entrepôt, bouton grisé avec la raison existante, et l'offre n'est pas consommée.
- Une fois partie, l'offre est consommée, même si la caravane est pillée. Le drapeau survit à la démolition du relais. L'offre vaut pour toute ville, tuto passé compris ; pas si le tuto est coupé dans la config.

### 2.6 Flèches (critère 4)
Le relais devient une cible normale de la flèche du monde pour `route`, `achat_caisse`, `vente_caisse`, `vente_objet` (`GesteHud.cibleType`, à la place du cas `routeImperiale`). Puis, dans la fenêtre, un seul cadre à la fois :

| Étape | Clics |
|---|---|
| Route | onglet Empire → « Ouvrir la route » |
| Achète une caisse | onglet Empire → (« Envoyer une caravane » si la page de fin est là) → volet « Acheter » → une caisse → « Acheter · Offerte » |
| Vends une caisse | onglet Empire → volet « Vendre » → une caisse que la ville possède → bouton d'envoi |
| Vends un objet | onglet Ventes → un objet → « Vendre la cargaison » |

- Un clic déjà fait est sauté (l'onglet est déjà ouvert, la caisse déjà choisie). Ancres nouvelles `relais.onglet.empire`, `relais.onglet.ventes`, `relais.volet.acheter`, `relais.volet.vendre`, `relais.caisse`, `relais.envoyer`, `relais.objet`, `relais.cargaison`. Les onglets se dessinent dans `HutScreen` (navigation de gauche) : poser l'ancre là, une seule ligne par onglet du corps.
- Bouton d'envoi grisé : pas de flèche dessus ; la raison existante est déjà affichée.
- Une ancre hors de la zone défilée : le cadre suit la règle existante d'`Anchors` (zone de découpe).

### 2.7 Plat allumé → menu du restaurant (critère 6)
`production/MenuCuisine` (règles pures, testables sans jeu) et son état sauvé par ville :
- `allumes` par cuisine : plats allumés **par le joueur** (action ON ajoute, OFF retire). `ajoutes` et `auto` par restaurant : mis par la cuisine, mis par `autoMenu`. `refuses` : retirés du menu à la main.
- Réconciliation à chaque ON/OFF, à chaque changement de menu et dans `Kitchen.tick` :

| Cas | Effet |
|---|---|
| Plat allumé, place libre | ajouté, noté « à nous » |
| Déjà au menu | rien, il reste au joueur |
| Pas de restaurant | en attente, ajouté dès que le restaurant existe |
| Menu plein | remplace un plat `auto` (il en reste au moins un) ; sinon en attente, ajouté dès qu'une place se libère |
| Plat éteint, ou cuisine démolie | retiré seulement si la cuisine l'avait ajouté et si aucune autre cuisine ne l'allume |
| Retiré à la main au restaurant | ne revient pas tant que le joueur ne l'éteint puis le rallume pas |
| Restaurant démoli puis reconstruit | menu rempli de nouveau |
| Plusieurs restaurants | chacun suit la règle |

- Seuls les produits mangeables comptent (même filtre que la liste de `MenuScreen`) : la pâte ou le beurre ne vont pas au menu si le menu les refuse à la main.
- `autoMenu` continue tant que le menu ne contient que des plats `ajoutes` : sinon un seul plat de cuisine, sans ingrédients, affamerait la ville.
- Écran des recettes : menu plein et plat en attente → « Menu du restaurant complet : retire un plat d'abord. » dans la carte du plat. Sans restaurant : rien de plus, la ville le demande déjà.

### 2.8 Cas à couvrir

| Cas | Comportement |
|---|---|
| Pas de route possible | Q4 ; message d'échec existant dans l'onglet Empire |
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
| Tuto passé ou coupé | ni pause, ni carte ; page de chantier et lien cuisine → menu marchent |

## 3. Découpage : un seul propriétaire par fichier

| Lot | Contenu | Possède | Dépend de |
|---|---|---|---|
| **1. Serveur du commerce** | 2.1, 2.5, crochets de 2.4 | `commerce/ImperialRoutes`, `ChantierRoute`, `Contract`, `Contracts`, `RelaisDesk`, `Relais*Payload` ; GameTests nouveaux `CaisseOfferteTests`, `ChantierRouteTests` | 2 (signature `onCaravane`) |
| **2. Règles du tuto** | table 2.4, actions, route impossible | `tutorial/*` ; `ParcoursTest`, `TutorialRewardsTest`, `TutorielTests`, `TutorielBinomeTests` ; tableau des objectifs de `mod/docs/tutoriel.md` | rien |
| **3. Fenêtre du relais** | 2.2, ancres, bouton de l'offre | `client/hut/RelaisBody`, `PageRoute`, `HutScreen` (ancres d'onglet seulement), `client/tutorial/Anchors`, textures `gui/relais/*` | 1 |
| **4. Pauses** | 2.3 | `client/tutorial/Explication*`, `Visite*`, `TutorialScreen`, `ClientTutorial` ; `ExplicationTest`, `NoAutoOpenTest` ; textures `gui/tutoriel/*` ; section des pauses : note rendue au lot 2 | 2 |
| **5. Cartes et flèches** | 2.6, repli sans caisse | `client/tutorial/conseils/*`, `GesteHud` ; `ConseilsChoixTest`, `CartesConsigneTest` | 2, 3 |
| **6. Cuisine et restaurant** | 2.7, cadre sur le plat | `production/Kitchen`, `MenuCuisine`, `ArtisanRecipes`, `ArtisanNetwork`, `HutProduction`, `client/hut/ArtisanRecipesScreen`, `MenuScreen`, `dev/RestaurantScenario` ; `MenuCuisineTest`, GameTest `MenuCuisineTests` | rien |
| **7. Captures** | cibles UiShot, vraie image des caravanes et sa recette | `client/dev/TutoShots`, `UiScenarios`, `mod/docs/outils-de-test*.md`, la texture `caravanes` | 3, 4, 5, 6 |

- Lots 2 et 6 d'abord, en parallèle ; puis 1 et 4 ; puis 3 ; puis 5 ; puis 7. Le lot 4 pose une image provisoire que le lot 7 remplace : **la provisoire livrée = critère 5 raté**.
- Besoin d'un fichier d'un autre lot : l'écrire dans « reste », ne pas l'éditer.
- Interdits à tous : `routes/*`, `walls/*`, `war/*`, `client/commerce/KingdomMapScreen`, `MapKey`, `colony/RouteSite`, donjons, `neo_version`.

**Vraie image des caravanes** : monde de test avec route impériale ouverte, client caché et muet par `heavy.sh`, PlayDriver à côté de la route, interface masquée, de jour ; mule, conducteur et chargement bien visibles, cadrage de `caravanes-4.png`. Recadrée à la taille de la maquette, versionnée. La recette (monde, commandes, position, découpe) va dans `outils-de-test.md`.

## 4. Risques

1. **Menu gelé** : `autoMenu` arrêté par un plat de cuisine affame la ville. Test dédié, à écrire avant le code.
2. **Stock de l'Empire gonflé** par une caisse offerte rendue (`abortAchat`, `plunderAchat`). Test sur les deux chemins.
3. **Plats du chef éteints d'office (Q1)** : MineColonies les ajoute lui-même, à un moment qui n'est pas celui de `ArtisanRecipes.sync`. Il faut mémoriser ceux déjà traités, sinon le jeu rééteint ce que le joueur a allumé.
4. **Codec du relais** : un champ lu dans le mauvais ordre casse toute la fenêtre. Test aller-retour du paquet.
5. **Pause par-dessus le relais** : l'action arrive par le réseau après le clic ; le joueur a pu fermer entre-temps. Alors la règle du moment calme la reprend.
6. **`suivi()`** : un repli « Récolte les caisses » ne doit pas changer l'objectif suivi, seulement la consigne affichée, sinon la carte oscille.
7. **Serveur arrêté pendant le chantier** : `RouteSite` finit ou rembourse déjà ; l'état statique se vide aussi, sinon un monde rouvert montre un vieux compteur.
8. **Petit écran** (427x240) : cadre qui sort de la fenêtre, texte qui passe à la ligne. Chaque cible UiShot existe aussi en `1280x720@3`.
9. **FPS** : la page de chantier et les confettis ne tournent que fenêtre ouverte.

## 5. Preuve de chaque critère

| Critère | Preuve |
|---|---|
| 1. Écran du relais | JUnit `ExplicationTest` : dû au niveau 1, une fois, sans l'écart, pendant l'acte de guerre, pas pendant l'assaut, retenu puis rendu après la vue de construction, reconnexion. Capture à côté de `relais-A.png` ; variante route ouverte |
| 2. Route en chantier | GameTest : `poses` croît, finit à `total`, secondes cohérentes. Suite de captures étude, 10 %, 50 %, 90 %, « Route ouverte ! », prise sur un **vrai chantier** : les chiffres de l'image comparés à ceux écrits au même instant dans le journal du serveur |
| 3. Étapes | JUnit : ordre, facultatif, déjà fait. GameTests : départ = réussite pour les trois ; offre une fois par ville, contrats pleins, deux membres, sans entrepôt, annulation et pillage sans toucher au stock, relais démoli puis reconstruit ; sauvegarde et relecture des données |
| 4. Flèches | JUnit : pour chaque étape et chaque état de fenêtre, un seul cadre et le bon. Une capture par clic du tableau 2.6, en 1920x1080 et `1280x720@3` |
| 5. Les caravanes | JUnit : due à la première action `caravane`, une fois. Test du texte exact. Capture avec la vraie image, à côté de `caravanes-4.png` |
| 6. Cuisine | `MenuCuisineTest` : chaque ligne du tableau 2.7, deux ordres de construction. GameTest avec de vrais bâtiments si la ville de test le permet, sinon le dire. Captures : écran à côté de `cuisine-f.png`, flèche sur un plat, puis sur « Activer », menu du restaurant avec le plat |
| 7. Tuto entier | Partie d'un joueur naïf menée après ce workflow par la session qui pilote (pas une tâche). Ici : JUnit qui déroule `Parcours` de la première étape à la dernière, commerce compris et route impossible comprise, sans objectif bloqué |

## 6. Pas vérifié à ce stade

- Rien n'a été compilé ni lancé : cette conception vient de la lecture du code.
- L'unité rendue par `RouteBuilder.slice` (blocs ou cellules) et l'enregistrement de `vus` quand le tuto est passé.
- MineColonies ne fournit un plan de cuisine que dans 4 styles (ancientathens, caledonia, fortress, pagoda) : comment le catalogue la propose dans les autres n'a pas été contrôlé en jeu.
