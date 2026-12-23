# La jauge d'Influence pendant une capture (critère 14)

## Ce qui est codé

- Une capture en cours lance le même trajet qu'un gain : la jauge glisse au centre haut, au-dessus du viseur, et s'étend. Elle y reste tant que la capture dure, puis revient 0,6 s après la fin (un pas sur le bord de la colline ne la fait pas faire l'aller-retour).
- Sortie pour une capture, elle montre : la barre sur toute sa largeur, le pourcentage en or, le nom de la colline dessous. Un gain pendant la capture s'affiche 1,6 s (« +5 », sa source), puis le pourcentage revient.
- Ordre de haut en bas : bandeaux et barre de l'objectif, annonce de série, jauge, viseur. L'annonce monte (ou rétrécit, jusqu'à 60 %) pour rester au-dessus de la jauge, et ne redescend pas quand la jauge repart. Si la jauge était déjà sortie quand l'annonce arrive, elle descend pour lui faire place, et l'annonce se règle sur la nouvelle place (`ArenaHudLayer.Layout.gaugeKept`) : garder l'ancienne, plus haute, la laissait dessinée par-dessus la jauge pendant toute sa durée.
- Sans place (l'annonce ne tiendrait plus, même à 60 %, sous la pile du haut) : la jauge grandit sur place, en haut à gauche, à côté de l'annonce. Elle réessaie le centre toutes les 0,5 s tant que la capture dure.
- La hauteur de la colline vient désormais du serveur (`hauteur`) : la colline des Abysses fait 6 blocs, la jauge n'en comptait que 4.

Fichiers : `client/arena/InfluenceGauge`, `InfluenceSpotlight`, `ArenaHudLayer`, `client/dev/arena/GaugeShots`.

## Preuves

- JUnit `InfluenceSpotlightTest` : trajet d'une capture (départ, maintien au-delà de la durée d'un gain, retour), gain pendant la capture, place partagée avec l'annonce aux 4 tailles, écran court sans place pour les deux, hauteur de colline.
- JUnit `ArenaFeedLayoutTest` : l'annonce au-dessus de la jauge, rétrécie quand la place manque, inchangée quand elle n'y tient pas du tout ; annonce arrivant sur une capture, image par image, pour toutes les hauteurs de pile à 5 tailles.
- UiShot `arene-jauge` (`-capture`, `-annonce`, `-banniere`, `-gain`, `-pire`, `-arrivee`) et `arene-hud-influence` à 854x480@2, 1553x1011@2 et @4 : aucun problème de mise en page signalé. `-arrivee` est la seule dont l'horloge tourne : à 854x480@2 la jauge descend d'une rangée quand l'annonce arrive.
- Vraie capture au PlayDriver (La Forge, combattant en survie, fenêtre 854x480) : jauge au centre à 63 %, puis trois mannequins éliminés ; « CARNAGE » et la bannière de prime arrivent, la jauge passe en haut à gauche, rien ne reste recouvert.

Sur quelles tailles la jauge reste en haut à gauche : à 854x480@2 seulement, quand un bandeau d'événement ou de prime s'ajoute à la barre de l'objectif (environ 2,5 à 3,5 fois sa largeur au repos, moins de 2 fois quand cinq bonus la font descendre au niveau du viseur, ou à sa taille de repos sous un grand titre du jeu).

## Ce qui n'est pas prouvé

Pendant le quart de seconde où la jauge glisse, elle peut passer sous le texte d'une annonce ou d'une bannière déjà à l'écran (vu en vraie capture avec la bannière de prime). Personne n'a joué : la gêne éventuelle d'une grande jauge au centre pendant tout un combat reste à juger par Duncan.
