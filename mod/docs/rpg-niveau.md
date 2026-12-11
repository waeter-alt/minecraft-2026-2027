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

À écrire par la tâche du rendu (HUD, sons, badge, cibles UiShot `niveau*`).
