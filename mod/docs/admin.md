# /admin : l'Intendance du serveur

`/admin` (opérateurs, niveau 2) ouvre l'écran de l'Intendance : tests, villes, joueurs, arène, guerres, donjons, journal, serveur.

## Règles communes

- Le serveur revérifie à chaque paquet que le joueur est opérateur. Sinon : refus « Réservé aux opérateurs. », une ligne WARN au log, rien ne change.
- Huit actions par seconde au plus par admin. Chaque nombre est borné côté serveur (dons, durée de bouclier…).
- Chaque action réussie s'écrit au journal (type « Admin »), avec le nom de l'admin.
- Code : `admin/` (serveur), `admin/net/` (paquets), `client/admin/` (écran).

## Points à connaître

- **Finir un chantier** : bâtiments, démolitions et murailles. Les routes sont exclues, parce qu'une route appartient à deux villes ou au calendrier d'une guerre. Refusé si la ville subit un assaut en cours.
- **Fin de guerre forcée** : marches et assauts rappelés, retours d'assaut oubliés. « Sans vainqueur » ne verse rien. Avec un vainqueur, c'est le règlement normal : bouclier au perdant, Influence au vainqueur, tribut nul.
- **Dons** : couronnes plafonnées à la capacité du trésor ; caisses déposées à l'entrepôt (pas d'entrepôt, pas de don) ; Influence directe.
- **Téléports** : refusés en partie d'arène (« Quitte d'abord la partie ») et sur l'écran de mort. Un admin monté descend de sa monture. Vers l'arène, il arrive en spectateur.
- **Joueur de test** : l'admin quitte l'Intendance, passe en survie et peut fonder une seconde ville, qui devient sa ville de référence. « Redevenir Intendant » rend tout.

## Pause

- Les échéances persistées glissent de la durée de la pause, une fois par seconde : préavis de guerre, boucliers, verrous d'assaut, dîme (en temps réel), alliances, marchés et boutiques de la cité. Ce qui reste d'une échéance ne bouge pas pendant la pause et ne recule jamais, quel que soit le nombre de pauses. Une guerre s'ouvre donc toujours, juste plus tard.
- À l'activation : assauts et marches rappelés. Pendant la pause, pas de déclaration de guerre, de marche, d'assaut, de nouvelle partie de mini-jeu, d'immigration, de production ni de gain d'Influence ; les chantiers et les files des portails attendent.
- Deux pauses de suite : la seconde est refusée (« déjà en pause »). Les paquets sont traités un par un sur le fil du serveur : deux admins ne peuvent rien casser.
- La pause survit à un redémarrage ; le temps serveur éteint pendant la pause est rattrapé pour la dîme.
- **Ne gèle pas** : l'arène (calendrier réel, mais sans gain d'Influence en pause ; pour l'arrêter, la fermer) et MineColonies (faim, maladie, naissances). C'est écrit dans l'écran.

## Tests

- JUnit `mod/src/test/java/fr/kodistan/interregne/admin/` : journal (borne, sauvegarde, regroupement par heure, pages), glissement de la pause, ids figés des actions, paquets à leur taille maximale.
- GameTests `dev/gametest/AdminTests.java` : chaque action refusée à un non-opérateur sans rien changer, chaque action acceptée pour un opérateur avec son effet, chantier fini une seule fois, fin de guerre en plein assaut, pause, joueur de test, journal, arène.

## Limites connues

- Les compteurs affichés par le client peuvent dériver d'une seconde ou deux pendant la pause.
- Les noms de bâtiments viennent du serveur : sur un serveur dédié, ils peuvent sortir en anglais.
- Une file de portail ne vieillit pas pendant la pause, mais le temps d'attente affiché inclut la pause.
