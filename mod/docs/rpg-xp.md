# XP de l'arbre de compétences (touche K) par la colonie

Lot 2 du chantier RPG (`rpg-sorts-xp-1`). Avant lui, seul tuer une créature donnait de l'XP à l'arbre (Puffish Skills / Skill Tree RPG Series, PR #149). La colonie en donne maintenant aussi, pour que ceux qui jouent surtout la colonie rattrapent ceux qui chassent. Farmer reste permis.

## Montants

Réglables dans la config serveur, section `[rpg.xpColonie]` (`interregne-server.toml`).

| Source | Clé | Par défaut | Exemple |
|---|---|---|---|
| Hôtel de ville atteint le niveau N (N ≥ 2) | `hotelDeVilleParNiveau` | 250 × N | 500 au niveau 2, 1 250 au niveau 5 |
| Autre bâtiment construit ou amélioré au niveau N | `batimentParNiveau` | 30 × N | 30 au niveau 1, 150 au niveau 5 |
| Relais commercial construit (niveau 1) | `relais` | 200 | **à la place** des 30 du bâtiment, jamais en plus ; ses améliorations comptent comme un bâtiment |
| Nouvelle route commerciale terminée (alliance ou impériale) | `route` | 200 | à chaque colonie reliée |
| Siège gagné, attaque ou défense | `siege` | 400 | à chaque présent du camp gagnant |

### Logique des montants

Repères : un zombie rapporte environ 5,5 XP. Passer un niveau d'arbre coûte 153 XP au niveau 1, 409 au niveau 3, 800 au niveau 5 (classe ; un peu moins pour l'arme).

- **Hôtel de ville** : le « gros gain » de la fiche. Il vaut à peu près un niveau entier d'arbre au moment où on monte l'hôtel de ville. Le niveau 1 ne donne rien : c'est la fondation, pas une montée.
- **Bâtiment** : de 6 à 30 zombies. C'est un rattrapage régulier, qui ne remplace pas le combat.
- **Route et relais** : une route coûte 200 à 400 Couronnes. La récompense est comparable à une hutte de niveau 5.
- **Siège** : il demande une soirée entière. Il vaut environ un niveau d'arbre en début de partie.

Chaque gain va **aux deux arbres** (classe et arme), comme l'XP de combat. Un arbre que le joueur n'a pas débloqué est sauté.

## Qui reçoit l'XP

**Action de colonie** (hôtel de ville, bâtiment, relais, route) : les **membres de la colonie connectés** à ce moment-là.

- Membre veut dire tout rang **sauf hostile et neutre** : propriétaire, officier, ami, rangs personnalisés. `isColonyMember` de MineColonies ne suffit pas, il compte aussi les joueurs inscrits comme hostiles.
- Un joueur gagne une seule fois par action, même si l'action touche deux de ses colonies. Une route qui relie deux colonies donne l'XP aux membres de chacune.
- Les absents n'ont rien, et il n'y a pas de file d'attente pour eux. C'est simple, et ça pousse à jouer ensemble.

**Siège gagné** : les **présents du camp gagnant**.

- Pendant l'assaut, on relève régulièrement qui est présent. Un joueur est présent s'il est un membre réel d'un camp (attaquant, ou défenseur et alliés engagés), **dans la même dimension** que l'hôtel de ville défenseur et à moins de 192 blocs de lui.
- Le commandant de l'assaut compte toujours, où qu'il soit.
- L'XP n'est donnée qu'à une vraie victoire : hôtel de ville tombé, ou assaut repoussé. Un arrêt du serveur, un intendant qui interrompt, ou un rappel des troupes ne donnent rien.

## Ce qui ne donne pas d'XP

- **Constructions gratuites** : une hutte montée par un joueur en créatif, ou sans joueur (intendant, test). Le chantier est marqué gratuit à son lancement, et la marque est lue puis effacée à la fin. Limite : un redémarrage du serveur en plein chantier gratuit efface la marque, et ce chantier donnera alors l'XP.
- Réparation et démolition d'un bâtiment.
- Poste commercial en créatif (outil de test), une route de guerre qui devient commerciale à l'alliance, et l'amélioration d'une route existante.

## Code

Dans `fr.kodistan.interregne.rpg.xp` :

- `XpColonie` : les règles, sans aucun type Puffish.
  - `montant(source, niveau)` ;
  - `sourceChantier(hôtel de ville ?, relais ?)` : une seule source par chantier, ce qui garantit le « jamais en plus » du relais ;
  - `membreReel`, `destinataires` : le filtre de rang ;
  - `present(...)` et `camp(...)` : le relevé du siège ;
  - points d'entrée `gagner(server, source, niveau, colonies...)` et `siegeGagne(server, vainqueurs)`. Les deux ne font rien sans Puffish et rendent le nombre de joueurs servis.
- `XpPuffish` : le seul endroit qui touche Puffish (`addTotal` sur les deux catégories débloquées, une ligne de journal par gain). Il n'est chargé que si le mod est là.
- `ChantiersGratuits` : la marque en mémoire des chantiers gratuits (`marquer`, `consommer`, `vider`).

Tests : `XpColonieTest` en JUnit (montants, relais exclusif, rangs hostile et neutre exclus, présence au siège : dimension, zone, commandant), et `XpColonieTests` en GameTest avec Puffish réel.
