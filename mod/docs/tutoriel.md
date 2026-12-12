# Tutoriel (chantier tutoriel-1)

Conception complète : `docs/oneshot/tutoriel-1-conception.md`. Le serveur décide de ce qui est fait (paquet `tutorial/`) ; le client montre comment le faire (paquet `client/tutorial/`).

## Client : le moteur

Tout est dans `mod/src/main/java/fr/kodistan/interregne/client/tutorial/`.

| Classe | Rôle |
|---|---|
| `ClientTutorial` | Copie de l'état envoyé par le serveur (`TutorialSyncPayload`, reçu par `clientSink`, branché au `FMLClientSetupEvent`). Étape en cours (`current()`), « Étape n/15 », colonie de référence et ses bâtiments (vue de colonie), envoi des actions (`visit`, `markSeen`, `finLue`, `skip`), sans renvoi à chaque image (5 s au plus tôt). `setSuspended(true)` cache tout pour les outils de test. `isAccelerated(bâtiment, niveau)` sert aux durées affichées. |
| `Anchors` | Registre des cibles par image. Un écran appelle `Anchors.mark(id, x, y, w, h)` **à la même ligne et avec les mêmes valeurs** que le `Hit` du bouton. Dans une zone qui défile : `mark(id, x, y, w, h, hautClip, basClip)`, la cible ne compte comme visible que si elle est entière dans la bande. Vidé à `ScreenEvent.Render.Pre`, lu à `Render.Post`. Ids fermés : constantes et `category(need)`, `card(bâtiment)`, `hubPage(page)` ; un id inconnu est ignoré avec une ligne de journal. |
| `Signals` | Signaux d'une ligne là où l'état d'un écran est privé : `Signals.fire(Signals.HUB_PAGE, page.name())`, `CATALOGUE_CATEGORY` (nom du `Need`), `CATALOGUE_SELECT` (id du bâtiment), `SERVICE_TAB`, `SHOP_CATEGORY`, `SKILLS_CATEGORY`. Un signal appartient à l'écran ouvert quand il est parti : `current(clé)`, `seen(clé, valeur)`. |
| `Guides` | Les sous-étapes. `GuideStep(écran, ancre, texte, fait, lecture)` : la sous-étape montrée est la première qui n'est pas faite **et** dont l'écran est ouvert. « Fait » lit un état réel (écran, signal, `BuildMode.active()`, ancre visible), jamais un bouton « Suivant ». Une sous-étape de **lecture** est faite au survol de sa cible ou au bout de 8 s. Aussi : la carte HUD (`card()`), la cible des flèches dans le monde (`worldTarget()`), la bulle de fin (`finShowing()`). |
| `Overlay` | Dessiné à `ScreenEvent.Render.Post` (priorité la plus basse), en unités GUI : assombrissement autour de la cible, cadre doré pulsé, flèche dorée de 16 unités qui rebondit du côté où il y a le plus de place, bulle parchemin (« Étape n/15 », texte, lien « Passer le tuto »). Sans cible : bulle seule en bas. Cible hors de sa zone de défilement : flèche au bord et « Fais défiler ». Les clics ne sont **jamais** bloqués, sauf sur « Passer le tuto » (`MouseButtonPressed.Pre`, annulé). Appelle `LayoutProbe.layer(2)` : son texte n'est comparé qu'à lui-même dans UiShot. |
| `TutorialHud` | Couche GUI à part (pas dans `InterregneHud`) : carte d'étape à gauche (icône, « Étape n/15 », titre, action, état du chantier, caisses en attente, « Passer : /tuto passer »), flèche au bord de l'écran avec la distance quand la cible est hors champ, bulle de fin. Cachée dès qu'un écran est ouvert, et en mode construction (`hideGui`). |
| `WorldArrows` | Flèche 3D dorée (quads dessinés par code, ni bloc ni entité), pointe en bas, 1,5 bloc, 4 blocs au-dessus du toit le plus haut autour du bâtiment (carte des hauteurs chargée, sinon hutte + 8), tourne et rebondit ; même taille jusqu'à 48 blocs, puis grandit jusqu'à ×3. |

### Les guides du parcours

- **Constructions** (hôtel de ville, Entrepôt, Dépôt, Banque, Mine, Résidence, Restaurant, Ferme, Bûcheron, Poulailler) : catalogue → catégorie du bâtiment (`BuildingUnlocks.groupOf`, puis `CatalogueIndex.Need.of`) → carte → Placer → mode construction : poser au sol (faite quand l'ancre `construction.valider` est visible) → Valider. Ferme : en plus, la première culture de `CropChoiceScreen`.
- **Chantier en cours** : lu dans la vue de colonie (bâtiment du type voulu en chantier, ou posé au niveau 0 pour une étape de niveau 1, ou déjà au niveau visé), jamais déduit du clic sur Valider : le serveur peut refuser la pose par le seul chat. Si rien n'apparaît 3 s après la sortie du mode construction, la carte dit « La pose n'a pas été acceptée : le message est dans le chat. Réessaie » (8 s) et le guide repart du catalogue.
- **Hub** (étape 2) : Bâtiments puis Intendance, puis la visite part. Actif dès que l'hôtel de ville existe dans la vue de colonie, pendant son chantier (le hub s'ouvre tout seul à la fondation).
- **Récolte** (étape 5) : éclaire `depot.recolter`, la bulle explique Récolter et Encaisser. Pour un joueur dont la colonie a déjà encaissé : lecture, puis visite.
- **Filons** (étape 8) : deux sous-étapes, `mine.jouer` puis `mine.encaisser`. Un « Retour » sur l'écran de résultat fait disparaître `mine.encaisser` et ramène le guide à `mine.jouer`. Même règle de lecture pour un 2ᵉ joueur.
- **Hôtel de ville niveau 2** (étape 14) : bulle seule dans le hub (pas d'ancre sur le bouton d'amélioration pour l'instant).
- **Fin** (étape 15) : bulle en haut de l'écran 10 s, non cliquable, fermée plus tôt par l'ouverture d'un écran ; dans les deux cas `FIN_LUE` part. Direction de la cité : un des 8 points cardinaux depuis la zone musicale de la cité (`ClientMusic.cityZone()`, lue par réflexion), sans distance ; omise si la zone n'est pas définie. **La phrase sur la cité est un brouillon** (texte réservé à Duncan).
- **Flèches dans le monde** : au-dessus de l'hôtel de ville (pose les bâtiments près de lui), du chantier en cours, du Dépôt (étape 5), de la Mine (étape 8). Aucune à l'étape 1 sans colonie, ni à la fin.

### Tutos de première ouverture

Le moteur les fait tourner, ils sont déclarés ailleurs : `Guides.registerFirstOpen(id, titre, déclencheur, sous-étapes, maintien)`. Un tuto démarre quand un écran qui correspond à son déclencheur s'ouvre, que l'id n'est pas vu et que le parcours n'a pas de guide sur cet écran (le parcours passe toujours avant). Il est marqué vu (`SEEN`) quand ses sous-étapes sont faites, ou quand le joueur quitte ses écrans (le `maintien` le garde en vie hors écran, par exemple pendant le mode construction pour le catalogue). Quand le parcours guide le catalogue, le mode construction ou le hub, il marque lui-même `catalogue` ou `hub` comme vus.

### Ajouter une étape ou un tuto

1. Étape du parcours : l'ajouter dans `tutorial/Parcours` (serveur), puis son guide dans `Guides.courseGuide()` (un cas de plus, ou rien si c'est une construction : le guide générique la prend).
2. Nouvelle cible : une constante dans `Anchors` (ou un préfixe), puis `Anchors.mark` dans l'écran, à la ligne de son `Hit`.
3. État privé d'un écran à suivre : une constante dans `Signals`, puis `Signals.fire` à la ligne où le champ change.

### Pièges connus

- L'état d'un écran détecté par une ancre (`Anchors.present(Anchors.DEPOT_HARVEST)` = fenêtre du Dépôt ouverte) ne vaut qu'après le rendu de l'écran : c'est pour ça que les guides sont lus à `Render.Post`.
- Sans `CityZone` définie sur le monde (`/interregne musique cite definir`), la bulle de fin ne donne aucune direction.
- Le texte de l'XP de l'arbre et la phrase de la cité seront à revoir (RPG pas sur `main`, texte d'ambiance réservé).
