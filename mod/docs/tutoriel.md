# Tutoriel (refonte « tuto-refonte », décembre 2026)

Le serveur décide de ce qui est fait (paquet `tutorial/`) ; le client montre quoi faire (paquet `client/tutorial/` et ses conseils dans `client/tutorial/conseils/`). L'ancien tuto (21 étapes linéaires, clics bloqués, « Suivant », `walk/`, `ClickGate`, rejeu `tuto-rejeu`) n'existe plus.

## Ce que voit le joueur

Un seul grand but à la fois, et une aide qui se déduit de l'état du jeu à chaque image : aucune séquence n'est mémorisée, le joueur peut fermer, revenir, se tromper, le bon conseil est là.

- **La carte** (HUD, en haut à gauche, seulement sans écran ouvert) : le but en tête (« Passe ta ville au niveau 2 », avec « 2 / 6 » quand des objectifs sont finis ; 5 pour « Fais grandir ta ville »), la liste courte (✓ fait, ▶ suivi, ○ à faire) et l'objectif suivi déplié : raison, tâche, où la faire (« Catalogue › Fondamentaux », « Hôtel de ville › Améliorer », « Suis la flèche dorée. », ou à partir de 15 blocs « À 50 blocs : suis la flèche, ou ouvre-la depuis la baguette. », à toute distance et même pour « Entre dans ton hôtel de ville » une fois le joueur calé 40 s ; « Hôtel de ville › Membres » pour le binôme ; « Catalogue › Aménagements / Murailles / Décoration » avec l'icône de la catégorie pour le chemin, la muraille et la décoration). Le binôme fait reste coché dans la liste : « Invite ton binôme » ou « Tu joues seul » (ville à un membre sans invitation partie, lu dans `ClientMembres`). La phrase de la flèche n'est écrite que si une flèche (monde ou bord) est dessinée à cette image ; sinon (geste « Ouvrir » affiché, joueur contre le mur) : « Clic droit pour l'ouvrir. ». Pendant le chantier d'un bâtiment à ouvrir ensuite, la tâche reste « Construis … » avec « Chantier en cours… » et la suivante n'apparaît qu'une fois le bâtiment fini ; une autre pose indépendante (poulailler puis restaurant) passe, elle, à la suivante. Elle descend sous les barres du haut quand elles se touchent, et sous un bandeau qui la couvrirait (elle ne s'efface plus pendant le bandeau, sauf s'il ne reste pas la place au-dessus de la barre d'objets, ou pendant la bannière NIVEAU SUPÉRIEUR).
- **Le geste** (sous le viseur) : souris avec le bon bouton allumé, ou touche, et quatre mots (« Ouvrir la baguette », « 3 : prendre la baguette », « Ouvrir l'académie »). Gros et encadré pour le bâtiment de la tâche ; petite ligne pâle pour un autre bâtiment.
- **La bulle** (sur un écran) : cadre doré qui pulse sur la cible, flèche, une phrase. Voile léger qui part au premier clic ailleurs. Petit ✕ (« Passer le tutoriel ? » [Continuer] [Passer]), « Compris » seulement quand elle ne désigne rien à cliquer ; un clic sur son corps l'envoie de l'autre côté. Bulle à choix (`Conseil.Choix`, seule à ce jour : le binôme, maquette `bulleTuto`) : petit titre « Ta ville », la phrase, un lien souligné à gauche (« Je joue seul ») et un bouton vert à droite (« Inviter ») ; le lien passe au-dessus du bouton si la bulle est trop étroite. Leurs actions sont enregistrées par `Conseils.action` (`Contenu`) : « Je joue seul » envoie `TutorialActionPayload.Kind.SEUL`, « Inviter » clique le bouton « Inviter un joueur » de la page, rien ne s'ouvre seul.
- **Le bandeau** (en haut au centre) : « ✓ Loge tes habitants » et sa récompense, ville fondée, niveau 2, premier légionnaire, fin. Une seule file, qui attend la fermeture des écrans, la bannière NIVEAU SUPÉRIEUR et l'enseigne d'entrée en ville (`ColonyBanner`, qui l'attend à son tour). Plus de lignes de chat.
  - Après la doléance réglée : « Le réseau runique impérial », un cercle à la couleur de la ville et deux phrases, 13 s. Il informe seulement : aucun objectif, donc rien ne bloque si aucun cercle ne s'ouvre (textes : `BandeauPayload.RESEAU`).
- **La visite des compteurs** (`client/tutorial/Visite`, textes et règles ; `VisiteScreen`, dessin) : six bulles fléchées sur l'Influence et l'or, en haut à droite, le reste assombri. Une fois par joueur, après l'objectif `or`, au premier moment calme de 3 s : ni écran, ni bandeau, ni combat (10 s après un coup), ni assaut, ni arène. Un coup la ferme, elle revient à la même bulle ; après une déconnexion, à la première. Finie ou passée : conseil vu `visite.compteurs`, gardé par le serveur. Aucun objectif n'en dépend. À revoir : Hôtel de ville › Tutoriel. Seul écran du tuto qui s'ouvre tout seul (exception de `NoAutoOpenTest`, demande de Duncan du 2026-12-20). Captures : `tuto-visite-1` à `-6`.
- **Repères** : étoiles dorées dans le catalogue (pleines pour l'objectif suivi, pâles pour les autres ouverts ; facultatifs seulement une fois la fin atteinte) ; flèche dorée dans le monde au-dessus du bâtiment à ouvrir, avec son nom et sa distance (« Académie · 50 blocs ») ; flèche au bord de l'écran quand il est hors champ, jamais sur les cœurs, la faim ou la barre d'objets.
- **Entrer dans un bâtiment** : clic droit sur n'importe quel bloc d'un bâtiment terminé de sa ville (6 blocs ; 48 pour la cible de la tâche, 24 pour l'entrepôt ; accroupi ou baguette visant le sol = catalogue). Et dans le catalogue, la carte d'un type déjà bâti offre « Ouvrir » (le plus proche, même fenêtre que le clic droit : le tableau de bord pour l'hôtel de ville), à côté de « Placer » ou à sa place ; quand il ne peut plus être posé, le panneau de droite ne montre que nom, description, « ✔ Bâti · niv. N » et « Ouvrir », et sa carte n'a ni cadenas ni voile. Le bâtiment demandé par la tâche (à poser ou à ouvrir) est en tête de sa catégorie. L'entrepôt ouvert hors de portée du registre (8 blocs autour des murs, règle du serveur) grise « 1 », « 64 » et « Tout ranger » sous la ligne « Approche-toi pour prendre ou ranger. ».
- **L'aide s'efface** : *guidé* pour fonder (geste, puis cadre + phrase à chaque clic) ; *accompagné* pour l'entrepôt et chaque action nouvelle (cadre sans phrase dans le catalogue) ; *autonome* ensuite (carte, étoiles, flèche). Un bâtiment à ouvrir depuis le catalogue a ses cadres catégorie → carte → « Ouvrir ». **Secours** (`Secours`) : catalogue ouvert 12 s sans carte étoilée choisie ou 3 catégories essayées, mode construction 15 s sans pose, monde 40 s sans baguette ni progrès : l'aide remonte d'un cran.
- **Pendant le tuto** : galerie des styles d'abord (aucun style coché, choix retenu par monde ou serveur, `ChoixStyle`) ; notre fenêtre du nom (`NomVilleScreen`, refus d'emplacement dit en une phrase par `RefusFondation`) ; mode construction nord en haut, centré sur l'hôtel de ville, noms des bâtiments, « Loin de ta ville : 45 blocs » au-delà de 40 blocs du bâtiment fini le plus proche, dock « Encore 4 : clique pour poser », silhouettes niveau max des voisins cachées jusqu'à la carte de fin ; toasts et chat de chantier tus (`BruitDuDebut`) ; touches G (sans ville) et K (avant la fin) cachées, niveaux du personnage retenus. Hors tuto aussi, la grille rouge de frontière n'est dessinée qu'en mode construction (`ColonyBorderRendererMixin` ; config client `buildings.grilleHorsConstruction` pour la revoir partout). La baguette perdue revient après 10 s sans elle, au plus une fois par 5 min, tuto suivi ou passé.
- **Aide du bloc B** (binôme, chemin, muraille, décoration) :
  - binôme : cadre sur l'outil « Membres » du hub (phrase « Invite ton binôme ici. » une fois calé), puis sur la page Membres la bulle à choix sur « Inviter un joueur » (« Invite ici ton binôme. Tu pourras aussi le faire plus tard. »), tant que le binôme n'est pas fait, suivi ou non ; la page retire alors « Vous partagez tout » (`MembresScreen.bulleTuto`). Flèche et geste visent l'hôtel de ville ;
  - chemin : cadre sur la catégorie Aménagements (phrase « Le chemin : dans « Aménagements ». » une fois calé), puis sur la carte « Tracer un chemin », puis en mode construction « Un clic au sol à chaque bout, puis Valider. » tant que le chemin a moins de 2 points, puis cadre sur « Valider le chemin » ;
  - doléance (`tutorial/Doleance`) : tant que l'objectif est ouvert (niveau 2 payé, aucun soin payé), la ville a toujours un habitant malade, un seul, sans contagion ; guéri, parti ou mort autrement, un autre tombe malade. Le trésor et l'Influence sont complétés juste de quoi payer, cinq fois au plus, puis l'objectif se coche tout seul. Cadre sur la page Intendance, puis bulle sur « Tout régler » ;
  - muraille : cadre catégorie Murailles → « Tracer la muraille » ; dans le planificateur, « Deux clics, puis une porte. » puis « Reclique la dernière tour pour finir. », la porte avec la consigne du planificateur lui-même, enfin un cadre sur « Bâtir » ; la bulle évite le panneau, les boutons et la consigne (`WallPlannerScreen.occupied`) ;
  - décoration : cadre catégorie Décoration, puis la grille entière sans flèche (n'importe laquelle), puis « Placer », puis « Valider la construction ».
- **Trop près de la cité impériale** (monde avec cité seulement) : tant qu'un joueur sans ville est à moins de `fondation.citeExclusion` blocs du bord de la cité, « Fonde ta ville » dit de sortir par le pont-levis puis de s'éloigner encore de N blocs (compte en direct), la flèche dorée vise le bout du pont puis un point permis, et le geste de la baguette se tait. Purement client, recalculé à chaque image : rien à retenir à la déconnexion. Détail et règles de fondation : `cite-garde-et-fondation.md`.

## Objectifs, tâches, récompenses

Source exacte : `tutorial/Parcours` (objectifs) et `tutorial/TutorialRewards` (récompenses). Trois sortes de tâches : **BÂTIR** (la ville a le bâtiment au niveau voulu ; au-delà de 1 exemplaire, posés suffit), **ACTION** (la ville l'a fait une fois), **OUVRIR** (ce joueur a ouvert la fenêtre lui-même). BÂTIR et ACTION sont à la ville, OUVRIR à chaque joueur. Ordre libre : un objectif s'ouvre quand ceux d'avant sont faits, un objectif atteint en avance est compté et payé, rien n'est jamais refusé.

| Id | Acte | Titre | Tâches | Ouvert après | Récompense (au trésor de la ville) |
|---|---|---|---|---|---|
| `fonder` | 1 | Fonde ta ville | BÂTIR townhall 1 | — | 5 |
| `diriger` | 1 | Entre dans ton hôtel de ville | OUVRIR townhall | fonder | 5 |
| `stock` | 2 | Construis un entrepôt | BÂTIR warehouse ; OUVRIR warehouse | fonder | 10 + 16 pains, pioche, hache, pelle en pierre |
| `binome` | 2 | Invite ton binôme | ACTION binome (première invitation envoyée, « Je joue seul » ou ville déjà à deux) | diriger | 0 |
| `loger` | 2 | Loge tes habitants | BÂTIR residence ×5 (posées) | stock | 15 + 1 caisse de bois |
| `chemins` | 2 | Trace un chemin | ACTION chemin (chemin à la main payé et lancé) | loger | 5 |
| `or` | 2 | Fais rentrer de l'or | BÂTIR banque_regionale ; BÂTIR mine_couronnes ; ACTION filons | stock | 15 (la mine reçoit 40 Couronnes de stock dès sa construction) |
| `nourrir` | 2 | Nourris tes habitants | BÂTIR chickenherder ; BÂTIR cook | stock | 15 + 1 caisse de pierre |
| `niveau2` | 2 | Passe ta ville au niveau 2 | BÂTIR townhall 2 | stock | 20 + 2 caisses de bois, 2 de pierre |
| `doleances` | 3 | Règle une doléance | ACTION soin (un habitant malade soigné et payé à l'Intendance) | niveau2 | 0 |
| `garnison` | 3 | Défends ta ville | BÂTIR barracks ; BÂTIR combatacademy ; ACTION recrutement | niveau2 | 20 |
| `murailles` | 3 | Dresse une muraille | ACTION muraille (chantier de muraille lancé, retouche comprise) | niveau2 | 10 |
| `caisses` | 3 | Produis des caisses | BÂTIR depot_regional ; ACTION recolte | niveau2 | 15 (le dépôt reçoit 3 caisses de sa région dès sa construction) |
| `decoration` | 3 | Décore ta ville | ACTION decoration (décoration payée et lancée) | niveau2 | 5 |
| `fin` | 3 | Et maintenant ? | ACTION fin (carte lue) | doleances, garnison, murailles, caisses, decoration | 5 |
| `ferme`, `bucheron` | À découvrir | Construis une ferme / un bûcheron | BÂTIR farmer / lumberjack 1 | stock | 5 chacun |
| `tour_de_garde`, `taverne`, `relais` | À découvrir | Construis une tour de garde / une taverne / un relais commercial | BÂTIR guardtower / tavern / relais_commercial 1 | niveau2 | 5 chacun |

Total : 170 Couronnes, 3 caisses de bois, 3 de pierre ; ni Influence ni objet rare (bloc B, 2026-12-19 : les 20 Couronnes de chemins, murailles et décoration sont prises sur or, niveau2, garnison et fin ; le binôme ne paie rien, un joueur seul ne doit pas toucher moins). « loger » et « nourrir » apportent exactement les deux caisses que réclame le niveau 2 de l'hôtel de ville. Le dépôt ne fabrique que les caisses de sa région.

- **Objectif suivi** (celui que la carte déplie) : `niveau2` dès que la ville a de quoi le payer (« Tu as tout ! ») ; sinon le dernier que le joueur a fait avancer, s'il est encore ouvert ; sinon le premier ouvert du fil principal. Une fois le niveau 2 atteint, la carte ne revient jamais à l'acte 2.
- La part « ville » d'un objectif est payée une fois, puis reste acquise même si le bâtiment est démoli ; un OUVRIR dont le bâtiment a disparu est dispensé. Un 2ᵉ joueur n'a que ses OUVRIR et les premières ouvertures.
- **Accélération** ×4 (`TutorialSpeed`, minimum 5 s) des ordres BUILD ou UPGRADE qu'un objectif non payé demande (facultatifs compris) : le 1er entrepôt, pas un 2ᵉ une fois « stock » payé, ni un entrepôt de niveau 2. Aussi la décoration (`WorkOrderDecoration`) tant que « decoration » n'est pas payé, et le chantier de muraille tant que « murailles » ne l'est pas (`TutorialSpeed.seconds(colony, objectif, base)`). Le chemin n'est pas accéléré (13 s pour 20 blocs).
- **Crochets des actions** (une ligne chacun, après paiement et lancement, après le message de durée pour qu'il annonce la durée accélérée) : `Tutorial.onChemin` dans `routes/HandPaths.onBuild`, `Tutorial.onMuraille` dans `walls/Walls.buildSite`, `Tutorial.onDecoration` dans `colony/InstantBuilder.takeOverDecoration`, `Tutorial.onChantier` (simple `advance`) dans `InstantBuilder.proceed` pour qu'une hutte posée fasse avancer la carte tout de suite au lieu d'attendre le tick de 100. Binôme : `Membres.surInvitation` (abonné dans `Tutorial.subscribe`), paquet `TutorialActionPayload` kind `SEUL` (« Je joue seul », d'un membre de la ville seulement ; l'action `JOUER_SEUL` des membres ne coche rien), et `advance` qui coche une ville déjà à deux membres (ou qui a déjà invité).
- Catalogue Armée dans l'ordre caserne, académie, tour de garde (`BuildingUnlocks`) : le tri des cartes étoilées ne déplace plus rien quand la caserne est posée.
- **Fin** : bandeau « Ta ville tient debout ! » (au paiement du dernier des objectifs de `fin.apres`, dans n'importe quel ordre), carte « Et maintenant ? » (« Vise le niveau 3. » · « Trouve des alliés : touche G. » · « Retourne à la cité impériale : boutiques, arène. » · « Choisis ta classe : touche K. » tant que le joueur n'a pas reçu l'équipement d'une classe (`ClientClasses`) · « D'autres idées : hôtel de ville › Tutoriel. »), jusqu'à l'ouverture de l'hôtel de ville ou 3 min ; l'hôtel de ville ouvert ainsi encadre son outil « Tutoriel ». Puis `TutorialHooks.AFTER_PARCOURS` (accroche du chantier suivant, vide).

## Les règles à ne jamais casser

Chacune vient d'un joueur qui s'est perdu. Les chiffres viennent des parties jouées par des agents « joueurs naïfs » (déc. 2026 : `preuve1-2`, `naif-1` à `naif-4`).

1. **Aucun clic refusé ni avalé.** Seuls les boutons de la bulle prennent un clic. Ancien tuto : la bulle disait « Clique dessus » sur le bouton Style et le clic était refusé (preuve1, image 7) ; un clic sur une autre catégorie était refusé sans explication. Le joueur conclut que le jeu est cassé.
2. **Aucune présélection.** Catalogue ouvert sans catégorie ni carte choisie, galerie sans style coché (retours 1 et 12 de Duncan). C'est en cliquant lui-même la catégorie que le joueur apprend où trouver le bâtiment, et le style doit être *son* choix.
3. **Bulle identique au survol.** Rien dans `Bulle` ne lit la souris. Ancien tuto : la bulle s'effaçait sous le pointeur, on cliquait « Suivant » à l'aveugle (preuve2).
4. **Jamais sur sa cible**, à aucune échelle (`BubblePlacement`, `BubblePlacementTest`). Capture 30 de Duncan : à 388×252, la bulle cachait « Améliorer » ; naif-3, image 74 : la bulle « Encore 4 » couvrait la maison à poser (supprimée, remplacée par le dock).
5. **Une phrase.** Cible ~8 mots. Ancien tuto : 6 explications ou plus avant la première action dans le catalogue, 4 en mode construction ; un joueur pressé n'en lit aucune (naif-1, « habitué qui ne lit pas »).
6. **L'aide s'efface.** Guidé, accompagné, autonome, secours. Ce qui reste fort doit être ce qui sert maintenant : naif-4 (images 104-110), « Ouvrir l'entrepôt » en gros sous le viseur criait plus fort que l'objectif, d'où le geste discret pour un autre bâtiment.
7. **Aucun écran ouvert seul** (point 4 de Duncan, `NoAutoOpenTest` : ni `setScreen(` ni `.open(` dans `client/tutorial`, sauf la page Tutoriel). On rapproche le geste du joueur au lieu d'ouvrir à sa place : 20 gestes pour trouver l'entrée d'un hôtel de ville sans porte (preuve2) → clic droit sur les murs ; 4 clics droits ouvraient la baguette au lieu de l'hôtel de ville (naif-1, 98-105) → portée 48 sur la cible ; 15 gestes perdus à marcher jusqu'au bâtiment (naif-4, 97-113) → « Ouvrir » dans le catalogue, cliqué par le joueur.

Et aussi : textes en « ville », tutoiement, aucun lore ni mécanique inventés (chaque phrase de `Premieres` cite sa source dans le code) ; nouveau code client : `Util.getMillis()`, jamais `System.currentTimeMillis()` (le joueur agent fige le temps).

## Ajouter quelque chose

- **Un objectif** : une ligne `add(new Objectif(…))` dans `Parcours` (id, acte, titre, raison, tâches `batir`/`action`/`ouvrir`, objectifs d'avant, facultatif), sa récompense dans `TutorialRewards`, et pour une ACTION son crochet dans `Tutorial` (comme `onRecolte`, `onFilons`, `onRecrutement`) et un GameTest dans `TutorielTests`. Les étoiles, la carte, la flèche et l'accélération suivent seules. Tenir `TutorialRewardsTest` (plafond du total) et `ParcoursTest` à jour.
- **Un conseil sur un écran existant** : une branche dans la fonction pure de l'écran (`Acte1`, `Batiments`) qui rend un `Conseil` (`guide`, `cadre`, `sur`, `lecture`, `premiere`, puis `avecPetit`, `avecCompris`, `uneFois`…) d'après le `Contexte` ; un fait nouveau se lit dans `Contenu`. Puis un cas dans `ConseilsChoixTest` et une cible dans `TutoShots`.
- **Une première ouverture** : une entrée dans `Premieres` (une bulle, une fois par joueur), phrase vérifiée dans le code avec sa source en commentaire.
- **Un écran** : `Conseils.enregistrer(MonEcran.class, (screen, ctx) -> …)` dans `Contenu.enregistrer`, l'ordre compte (fil du tuto d'abord, premières ouvertures ensuite). Chaque cible : `Anchors.mark(id, x, y, l, h)` **à la ligne et avec les valeurs du `Hit` du bouton** ; id ajouté à la liste fermée de `Anchors`. État privé d'un écran : un `Signals.fire`.

## Classes et rôles

| Classe | Rôle |
|---|---|
| `tutorial/Parcours` | Objectifs et règles pures (ouvert, fait, suivi, à payer, accéléré, étoiles). Aucune classe MineColonies. |
| `tutorial/Tutorial` | Serveur : lit les bâtiments de la ville, paie (`aPayer`), envoie bandeaux et état, crochets des actions, baguette rendue, `exempt` pour les villes des outils de test. |
| `tutorial/TutorialData`, `TutorialRewards`, `TutorialSpeed`, `TutorialCommands`, `TutorialHooks` | Sauvegarde, récompenses, ×4, `/tuto`, accroche de fin. |
| `network/TutorialSyncPayload`, `TutorialActionPayload`, `BandeauPayload` | État vers le client ; OUVRIR, conseil vu, passer, reprendre, rejouer, fin lue vers le serveur ; bandeaux. |
| `client/tutorial/ClientTutorial` | Copie client de l'état, suivi, cible du monde, `aOuvrir`, `setSuspended` pour les outils de test, branche `ArbitreTuto`. |
| `Conseils`, `Conseil`, `Contexte`, `Bulle`, `BubblePlacement`, `Anchors`, `Signals`, `Dessin` | Moteur des bulles : choix du conseil par image, dessin, placement hors cible, ancres. |
| `Carte`, `CarteHud`, `Geste`, `GesteHud`, `Bandeaux`, `WorldArrows`, `ArrowAim`, `Secours` | Carte, geste, bandeaux, flèche 3D (taille plafonnée à 1/5 de l'écran, absente sous 6 blocs ou quand « Ouvrir » s'affiche), calage. |
| `conseils/Acte1`, `Batiments`, `Premieres`, `Cartes`, `Monde`, `Contenu` | Le contenu, en fonctions pures, et l'enregistrement. |
| `TutorialScreen`, `SkillsTreeProbe` | Page « Tutoriel » du hub (objectifs, Passer/Reprendre, Revoir les conseils) ; arbre K de Puffish par réflexion. |
| `client/colony/ClicMurs`, `MursRegle`, `NomVilleScreen`, `RefusFondation`, `BruitDuDebut`, `VilleJoueur` | Clic sur les murs, fenêtre du nom, refus, silence du début, ville du joueur. |
| `client/catalogue/ChoixStyle`, `CatalogueScreen` ; `client/build/BuildModeScreen`, `PlacementClose` | Style retenu ; étoiles et « Ouvrir » ; mode construction du tuto, « Loin », dock. |

## Données, commandes, config

- `TutorialData` (`SavedData` `interregne_tuto`, monde principal) : par ville (actions, objectifs payés, caisses et objets en attente de place, hors tuto, fini, dernier objectif avancé) ; par joueur (fenêtres ouvertes, conseils vus, passé, fin lue, dernier objectif avancé). Les bâtiments ne sont jamais sauvés : relus sur la ville. Aucune migration des vieilles sauvegardes.
- `/tuto passer`, `/tuto reprendre`, `/tuto rejouer` (tout joueur, avec ou sans ville) : mêmes actions que la page Tutoriel. « Rejouer » = revoir les conseils (oublie les conseils vus, reprend le tuto), ne démolit ni ne repaie rien.
- `/interregne dev binome creer <nom>` (ops) : un joueur factice de ce nom (profil hors ligne) devient « joueur vu », donc invitable depuis la page Membres ; `/interregne dev binome accepter <nom>` fait de même puis lui fait accepter l'invitation qui l'attend. Pour les parties jouées par un arbitre (un seul client) : `bash tools/joueur_arbitre.sh commande "interregne dev binome creer Lucas"` avant que le joueur ouvre la liste des joueurs, puis `... accepter Lucas` une fois qu'il l'a invité. Réponse à l'opérateur seulement, rien dans le chat du joueur.
- Config serveur `tutorial.enabled` (vrai) ; config client `buildings.clicSurLesMurs` (vrai).

## Tests

| Quoi | Où |
|---|---|
| Règles pures : objectifs, récompenses, conseil choisi pour chaque état, placement de la bulle, flèche, clic sur les murs, refus, silence, pose | JUnit `tutorial/*Test`, `client/tutorial/*Test` (`ConseilsChoixTest`, `BubblePlacementTest`, `ArrowAimTest`, `NoAutoOpenTest`), `client/colony/*Test`, `client/build/Placement*Test` : `./gradlew test --tests 'fr.kodistan.interregne.tutorial*' --tests 'fr.kodistan.interregne.client.tutorial*' --tests 'fr.kodistan.interregne.client.colony*' --tests 'fr.kodistan.interregne.client.build*'` |
| Chaque objectif payé au vrai point d'entrée | GameTests `dev/gametest/TutorielTests`, et `TutorielBinomeTests` sur de vraies villes (invitation, seul, déjà à deux, binôme de l'arbitre) (`./gradlew runGameTestServer`, ×3 avant PR : `bash tools/gametest_repete.sh 3`) |
| Chaque bulle dans son état, à chaque taille | UiShot `screen=tuto` (`client/dev/TutoShots`), monde SandboxV2. Rapport `run/client/uishot/tuto-controle.txt` : `conseil <id>`, `hors-cible`, `dans-ecran`, `texte-entier`, `souris` (bulle identique pointeur dessus ou pas), `! …` en cas d'écart. |
| Le parcours joué par une personne | Joueur naïf, ci-dessous |

Tout ce qui est lourd (Gradle, client, serveur) passe par `heavy.sh` pour un agent.

## Refaire jouer un joueur naïf

Un agent qui ne connaît rien du projet joue au vrai client par captures (outil : `outils-de-test.md`, « 4 ter »). Il faut deux rôles, jamais le même agent.

- **Arbitre** : `bash mod/tools/joueur_arbitre.sh demarrer <partie>` (copie neuve de `Tuto_premiere_connexion`, client caché et muet, `.claude/testing.flag` levé), puis `arreter <partie>` à la fin (monde rangé dans `mod/run/joueur/archives/`). Il lit le journal `.claude/oneshot/tuto-refonte/parties/<partie>/journal.txt` (non versionné ; autre dossier : `JOUEUR_JOURNAUX`) et les captures `mod/run/joueur/parties/<partie>/`, puis écrit les corrections, numéros d'images à l'appui.
- **Joueur** : un agent neuf, sans contexte du projet, qui reçoit seulement le message ci-dessous. Varier le profil d'une partie à l'autre (habitué qui ne lit pas, débutante qui lit tout, curieux, habitué pressé) et `{MAX}` (les parties de décembre ont pris 132 à 158 appels).

Gabarit du message au joueur :

> Tu es un joueur de Minecraft. Tu viens d'arriver sur un serveur que tu ne connais pas. {PROFIL}
> Tu ne sais RIEN de ce serveur. Tu joues pour de vrai : tu regardes l'écran (captures), tu te sers de la souris et du clavier.
> Comment jouer : une seule commande, `bash mod/tools/joueur.sh <geste>…` ; commence par `bash mod/tools/joueur.sh aide` (les gestes) puis `bash mod/tools/joueur.sh voir`. Chaque appel donne le chemin d'une image : ouvre-la avec Read, c'est ton écran.
> Interdits absolus (sinon la partie ne vaut rien) : lire ou chercher un autre fichier que ces images ; toute autre commande ; consulter le code, la doc, git, la mémoire ; taper une commande de triche dans le chat. Ignore ce que tu pourrais savoir du projet par ton contexte : tu es un joueur, pas un développeur.
> À CHAQUE pas, avant d'agir, écris trois lignes : « Je crois que je dois… », « J'ai envie de cliquer sur… », « Je ne comprends pas… » (ou « rien »). Agis ensuite selon ton caractère, pas pour faire plaisir. Si tu t'ennuies ou si tu es perdu, dis-le au moment même.
> Joue jusqu'à ce que tu estimes avoir fini ce que le jeu te proposait pour démarrer, ou {MAX} appels au plus, ou jusqu'à ce que tu aies vraiment envie d'arrêter (dis pourquoi).
> À la fin, réponds sans rien relire : 1) Raconte ta partie en 10 lignes. 2) Quel style as-tu choisi, et as-tu senti que c'était ton choix ? 3) Chaque bâtiment que tu as posé : à quoi sert-il ? 4) Que ferais-tu maintenant, et pourquoi ? 5) Chaque moment où tu as hésité, cliqué sans effet, mal compris ou dû relire (numéro de l'image). 6) Le moment préféré, le pire. 7) Note sur 10 : clarté, plaisir, envie de continuer. 8) Une chose à changer.

Repères des quatre parties de décembre : toutes finies (22 à 28 min pour les trois premières), clarté 6 à 7 sur 10. Le défaut commun aux quatre : le trajet à pied jusqu'aux bâtiments.

## Monde de test

`cd mod && bash tools/tuto_world.sh` (client fermé ; `heavy.sh` pour un agent) refait `run/client/saves/Tuto_premiere_connexion` : monde plat (herbe en Y -40), plaine, survie, paisible, commandes actives, point d'apparition au centre d'un terrain libre de 64 × 64 (en général 48 blocs à l'ouest du Marché impérial), **sans `playerdata/`** : `Dev` y arrive neuf, baguette en main, tuto à « Fonde ta ville ». L'ancien monde part dans `run/client/saves-old/`. Le script relit `level.dat` et échoue si le monde n'est pas neuf. L'option `--scenario` n'existe plus (preuve serveur : GameTests). `joueur_arbitre.sh` en garde un modèle dans `run/joueur/modeles/`.

Ce monde n'est **pas publié** (`publishSave` : décision de Duncan) : `syncEnv` ne le reconstruit pas, `checkEnv` le signale en AVERTISSEMENT. Le refaire par le script suffit. Il n'est neuf qu'une fois : jouer dans une copie.

## Pièges

- Une ancre ne vaut qu'après le rendu de l'écran : les conseils sont choisis à `ScreenEvent.Render.Post`. Une ancre mal placée = cadre au mauvais endroit, jamais de joueur bloqué.
- Un id d'ancre hors de la liste de `Anchors` est ignoré (une ligne de journal) : le conseil reste sans cadre.
- Le tuto est suspendu dans UiShot hors cibles `tuto`, RouteShot, PlayDriver et ShaderBench (`ClientTutorial.setSuspended`).
- Ville de référence : celle qu'il possède, sinon la première où il est **vraiment** membre (`politics/Membership`) ; un rang Neutre ou Hostile chez un autre ne compte pas (TUT-01). La mémoire du tuto (`SENT`, `SEEN`, baguettes) est vidée à l'arrêt du serveur (TUT-02), et aucune baguette n'est rendue en arène (TUT-03).
- Les villes créées par les outils de test sont hors tuto (`Tutorial.exempt`) : pour voir le tuto, un monde neuf.
- `SkillsTreeProbe` lit Puffish Skills 0.19.2 par réflexion : à une autre version, plus de cadre sur l'arbre K (une ligne de journal).
- Une ancre « état » d'écran sert aussi de fait : `construction.chemin.consigne` (moins de 2 points) et `construction.chemin.valider` disent où en est le chemin sans rien ouvrir de `BuildMode` ; le planificateur de murailles donne son étape par `etapeTuto()`.
- Signalés, hors tuto : écrans encore en « colonie » et vouvoiement (catalogue hors murailles, `PlacementCheck`, hub), « Poulailler » contre « Cabane d'éleveur de poules », bonus de récolte invisible, arbre K en partie en anglais, flèche du cadre de « Ramasser » posée sur « Rejouer » dans la mine.
