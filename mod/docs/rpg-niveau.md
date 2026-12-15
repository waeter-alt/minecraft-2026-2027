# RPG, lot 3 : écran de montée de niveau

Quand l'arbre de compétences (touche K, Pufferfish's Skills / Skill Tree RPG) monte de niveau, le joueur voit une annonce façon MMORPG : barre qui se remplit, impact doré, bannière « NIVEAU SUPÉRIEUR », plaque « +N points | [K] », badge à droite de la barre d'action, une ligne de chat. Référence visuelle : `maquette-montee-niveau.html`. Index du chantier : [rpg.md](rpg.md).

Ce lot n'existe que si Pufferfish's Skills est chargé (`RpgCompat`).

## Partie serveur : détecter la montée

### Pourquoi pas l'événement `NewPoint` de Puffish

Puffish le déclenche **une seule fois par opération**, quel que soit le nombre de points gagnés : trois niveaux d'un coup donneraient « +1 ». Il le déclenche aussi quand une compétence est rendue (`lockSkill` rembourse ses points), ce qui ferait une fausse annonce « NIVEAU SUPÉRIEUR ». Il ne sert donc que de **signal « regarde maintenant »**.

### Le cache des niveaux

`rpg/niveau/MonteeNiveauServeur` garde, par joueur, le dernier niveau connu de chaque catégorie débloquée qui a de l'expérience, et le total des points non dépensés.

- **Connexion** : le cache est rempli sans annonce (on n'annonce jamais les niveaux déjà acquis) et la pastille du badge reçoit son compte.
- **Déconnexion** : le cache du joueur est vidé.
- **Comparaison** : toutes les 20 ticks pour tous les joueurs connectés, et à la fin de tout tick où Puffish a envoyé `NewPoint` pour un joueur. Un joueur inconnu du cache (cas des joueurs fictifs) est seulement enregistré.
- **Décision** (`rpg/niveau/MonteesEnAttente`, logique pure, testée en JUnit) :
  - un niveau plus haut qu'en cache → **une seule annonce par joueur**, qui regroupe toutes les catégories montées (classe et arme ensemble, cas courant avec l'XP de colonie), triées par identifiant ;
  - `pointsGagnes` = hausse des points non dépensés sur la fenêtre si elle est positive, sinon le nombre de niveaux gagnés (un joueur qui dépense un point dans la même seconde voit quand même « +N ») ;
  - points remboursés sans hausse de niveau, point dépensé, catégorie tout juste débloquée → rien ;
  - niveau baissé (commande d'admin) → le cache suit, en silence.

### Les paquets (serveur vers client)

| Paquet | Contenu | Quand |
|---|---|---|
| `network/MonteeNiveauPayload` | liste de `Montee(categorie, avant, apres)` (id Puffish, ex. `skill_tree_rpgs:class_skills`), `pointsGagnes` (le « +N » de la plaque), `pointsNonDepenses` (toutes catégories débloquées) | à chaque montée détectée |
| `network/PointsCompetencePayload` | `nonDepenses` | à la connexion, puis seulement quand la valeur change (contrôlée chaque seconde : Puffish n'a pas d'événement quand on dépense un point dans son écran) |

**Côté client**, les deux paquets sont enregistrés par `Net.toClientDelegated` : le serveur ne nomme jamais de classe client. `MonteeNiveauClient.register` donne leur traitement avec `Net.onClient(MonteeNiveauPayload.TYPE, …)` et `Net.onClient(PointsCompetencePayload.TYPE, …)`. Un paquet reçu avant cet enregistrement est ignoré. Les traitements tournent sur le fil principal du client.

### La ligne de chat de Puffish coupée

La règle de jeu `puffish_skills:announceNewPoints` est vraie par défaut : le client de Puffish écrit alors sa propre ligne « nouveau point… [K] », en double avec la nôtre. Au démarrage du serveur (`ServerStartedEvent`), `MonteeNiveauServeur` la met à `false`. Puffish garde sa clé dans une classe interne : on la retrouve par son nom (`GameRules.visitGameRuleTypes`). Si elle a disparu (autre version de Puffish), un avertissement au journal, pas de plantage.

Un admin peut la remettre à `true` par `/gamerule` ; elle repasse à `false` au prochain démarrage.

### Tests

- JUnit : `MonteesEnAttenteTest` (`./gradlew test --tests 'fr.kodistan.interregne.rpg.MonteesEnAttenteTest'`) : 3 niveaux → une annonce +3 ; remboursement → rien, et pas compté dans le « +N » suivant ; baisse suivie en silence ; deux arbres → une annonce fusionnée ; point dépensé dans la même fenêtre ; joueur ou catégorie inconnus → enregistrés sans annonce.
- GameTests : `MonteeNiveauTests` (`./gradlew runGameTestServer`, Puffish et Skill Tree réels, joueurs fictifs) :
  - `troisNiveauxDUnCoupUneSeuleAnnonce` : `addTotal` pour 3 niveaux en un appel → exactement un `MonteeNiveauPayload`, `+3`, détecté par le signal (les joueurs fictifs ne sont pas dans la liste des joueurs, le sondage de 20 ticks ne les voit pas) ;
  - `competenceRendueAucuneAnnonce` : une compétence débloquée puis rendue (`lock`) → Puffish envoie bien `NewPoint`, mais aucune annonce ;
  - `regleAnnoncePuffishCoupee` : la règle vaut `false` après le démarrage.
- Crochet de test : `MonteeNiveauServeur.envoiPourTest` voit tout ce que la classe envoie et garde ce qu'il accepte ; `MonteeNiveauServeur.SIGNAUX` compte les `NewPoint` reçus.

## Partie client

`client/rpg/niveau/MonteeNiveauHud` : une **couche HUD** au-dessus de la barre d'action (`RegisterGuiLayersEvent.registerAbove(HOTBAR)`), jamais un écran. Le jeu continue, la souris reste libre, F1 la masque. `MonteeNiveauClient.register` (appelé par `RpgClientCompat` si Puffish est chargé) branche la couche, les deux paquets (`Net.onClient`), l'horloge (`ClientTickEvent.Post`) et la déconnexion.

### Déroulé (repris seconde par seconde de la maquette)

| t (s) | Ce qu'on voit |
|---|---|
| 0 – 0,7 | barre de l'arbre au-dessus des cœurs et de la faim (icône arbre, « Niv. 6 », remplissage de 82 % à 100 %, reflet qui la traverse) ; le son `rpg.montee_niveau` part à 0 |
| 0,7 | éclair blanc doré, vignette dorée sur les bords, aura qui monte du bas, 20 rayons qui tournent (un tour en 14 s) |
| 0,72 – 6 | 90 étincelles en gerbe et 70 braises qui montent, carrées, en mélange additif, tirées du même `rng(7)` que la maquette : une image figée est toujours la même |
| 0,78 – 5,4 | bannière : « Niv. 7 » frappé (×2,4 et éclatant, puis or), « NIVEAU SUPÉRIEUR » espacé au-dessus dès que le chiffre est posé (vers 1 s), filet orné tracé depuis le centre, « Ton personnage : » et le nom de l'arbre en italique |
| 1,7 – 5,6 | plaque cuir et or « ★ +N point(s) de compétence │ [K] Arbre de compétences » ; à 4,7 s elle file vers le badge en rapetissant |
| 2,2 | la barre de l'arbre affiche le nouveau niveau et repart presque vide (4 %) |
| 5,3 | badge à droite de la barre d'action (pastille rouge = points non dépensés), ligne de chat unique ; la barre de l'arbre s'efface |
| ensuite | le badge pulse (anneau doré, période 2,4 s) tant qu'il reste des points ; quand ils tombent à 0, il gonfle, s'efface, et le son `rpg.badge` joue |

Tout est en unités GUI. Les formes (dégradés, anneaux radiaux, rayons, étincelles) partent directement au GPU en triangles position-couleur, sans test de profondeur, additifs quand la maquette l'est (`lighter`, `screen`) ; le texte est celui de Minecraft (le « 7 » à l'échelle 4, contour brun et ombre portée).

**Écarts assumés avec la maquette** :

- la barre de l'arbre s'efface à 5,3 s au lieu de rester 4 s à 4 %. Le chat de Minecraft occupe la même rangée (au-dessus de la barre d'armure) et la ligne de chat arrive à 5,3 s : les deux se seraient chevauchées ;
- « NIVEAU SUPÉRIEUR » attend que le chiffre frappé soit redescendu sous lui (environ 0,2 s de plus que la maquette), pour que le « 7 » encore géant ne passe pas sur les lettres.

### Règles

- **Démarrage** : une annonce reçue attend dans la file tant qu'un écran est ouvert (fenêtre de fin de chantier MineColonies, inventaire, chat) ou que le HUD est masqué (F1). L'horloge part au démarrage, pas à la réception, et le son avec.
- **Annonce fusionnée** : le serveur envoie une seule annonce par fenêtre. Si plusieurs arbres montent, la bannière garde le niveau du premier (classe avant arme) en grand et liste sous le filet « Ton personnage », puis une ligne par arbre (« Compétences de classe — Niv. 7 », « Compétences d'arme — Niv. 5 »). « Ton personnage » est là parce que l'XP de colonie nourrit ces arbres : sans lui, « Niv. 2 » passait pour le niveau de la colonie (voir `docs/oneshot/tutoriel-1b-niveau-superieur.md` sur `feature/tutoriel-1b`). La suite de l'annonce : la plaque donne le total (« +2 points ») ; une seule ligne de chat (« ✦ Classe niv. 7, arme niv. 5 — 2 points de compétence à dépenser : touche [K] »). Une seule catégorie : exactement la maquette (« ✦ Niveau 7 (classe) — 1 point de compétence à dépenser : touche [K] »). Points déjà dépensés : « ✦ Niveau 7 (classe) » seul.
- **File** : une annonce d'une autre fenêtre attend la fin de la plaque de la précédente (6 s).
- **Badge** : seulement s'il reste des points (`pointsNonDepenses` / `PointsCompetencePayload`). Pendant une annonce, il garde le compte d'avant jusqu'à ce que la plaque tombe dedans (5,3 s). Position : `largeur/2 + 91 + 6`, et 29 de plus quand la main secondaire est dessinée à droite (joueur gaucher qui tient quelque chose).
- **Onglet « Arbre de compétences » du bord droit** (`InterregneHud.renderKeyHints`) : masqué tant que le badge est affiché (`MonteeNiveauHud.badgeVisible()`), pour ne jamais montrer K deux fois.
- **Déconnexion** (`ClientPlayerNetworkEvent.LoggingOut`) : file, annonce en cours et pastille vidées.
- **Touche** : lue sur la `KeyMapping` `key.puffish_skills.open` du joueur (une touche changée suit), « K » si Puffish n'en déclare pas.
- **Ligne de chat Puffish** : coupée côté serveur (règle `announceNewPoints`, voir plus haut), il n'en reste qu'une, la nôtre.

### Mise en page

`MonteeNiveauHud.Mise.calculer` (logique pure) place la barre de l'arbre (3 px au-dessus de la plus haute rangée vanilla : cœurs, absorption, armure, air, cœurs de la monture, qui prennent la place de la faim et s'empilent par 10, même en créatif), la bannière centrée à 40 % de la hauteur, la plaque 40 px plus bas (ou sous la bannière si elle est plus haute), le badge et sa pastille. Bannière et plaque rétrécissent au lieu d'être coupées sur un écran trop étroit.

JUnit `MonteeNiveauLayoutTest` (`./gradlew test --tests 'fr.kodistan.interregne.rpg.MonteeNiveauLayoutTest'`) : sur 388×252 et 427×240, avec une police simulée en largeur fixe pire cas (6 par caractère), une ou deux catégories, niveaux à trois chiffres, +12 points, touche longue, 100 points, gaucher ou non, cœurs sur une ou deux rangées avec armure : tout tient à l'écran sans rétrécir, et rien ne se chevauche (bannière, plaque, barre, rangées vanilla, barre d'action, main secondaire, badge). Il vérifie aussi les lignes de la bannière et du chat.

### Cibles UiShot `niveau*`

Chaque cible fige la couche à un instant avec une annonce factice (`MonteeNiveauHud.figer`, rien n'est envoyé au serveur). Le gel se défait seul après la capture qui suit (au premier rendu après l'arrêt de la sonde de mise en page), en rendant la main, le bras et le chat tels qu'ils étaient.

| Cible | Ce qu'elle montre |
|---|---|
| `niveau` | les cinq instants ci-dessous |
| `niveau-0.4` | la barre de l'arbre qui se remplit |
| `niveau-0.9` | l'impact : éclair, vignette, aura, rayons, étincelles, « 7 » en cours de frappe |
| `niveau-1.8` | bannière complète et plaque |
| `niveau-3.0` | bannière, plaque, rayons qui s'éteignent |
| `niveau-5.6` | badge et ligne de chat |
| `niveau-<s>` | n'importe quel autre instant |
| `niveau-plus3` | arbre d'arme 4 → 7, « +3 points », à 1,8 s |
| `niveau-double` | classe et arme ensemble, annonce fusionnée, à 1,8 s |
| `niveau-badge` | le badge seul, 12 points (pastille à deux chiffres), au sommet de son pouls doré |
| `niveau-gaucher` | joueur gaucher avec un bouclier : main secondaire à droite, badge décalé, à 5,6 s |
| `niveau-all` | toutes les cibles |

Lancement : `screen=niveau,niveau-plus3,niveau-double,niveau-badge,niveau-gaucher` et `sizes=1553x1011@4,1553x1011@3,1553x1011@2,854x480@1`.

### À tester en jeu (ce que les captures ne montrent pas)

- le mouvement et le rythme (les captures sont figées), le son et sa synchronisation avec l'impact ;
- une vraie montée (`/puffish_skills experience add @s skill_tree_rpgs:class_skills <n>`, ou l'XP de colonie) : annonce, puis badge, puis touche K, puis dépense des points : le badge s'efface avec son petit son ;
- une montée pendant qu'un écran est ouvert : l'annonce attend sa fermeture ;
- deux arbres à la fois (amélioration de l'hôtel de ville) : une seule annonce ;
- changer de serveur avec des points non dépensés : pas de badge fantôme.
