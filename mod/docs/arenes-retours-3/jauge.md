# La jauge d'Influence pendant une capture (critère 14)

## Ce qui est codé

- Une capture en cours lance le même trajet qu'un gain : la jauge glisse au centre haut, au-dessus du viseur, et s'étend. Elle y reste tant que la capture dure, puis revient 0,6 s après la fin (un pas sur le bord de la colline ne la fait pas faire l'aller-retour).
- Sortie pour une capture, elle montre : la barre sur toute sa largeur, le pourcentage en or, le nom de la colline dessous. Un gain pendant la capture s'affiche 1,6 s (« +5 », sa source), puis le pourcentage revient.
- Ordre de haut en bas : bandeaux et barre de l'objectif, annonce de série, jauge, viseur. L'annonce monte (ou rétrécit, jusqu'à 60 %) pour rester au-dessus de la jauge, et ne redescend pas quand la jauge repart.
- Sans place (l'annonce ne tiendrait plus, même à 60 %, sous la pile du haut) : la jauge grandit sur place, en haut à gauche, à côté de l'annonce. Elle réessaie le centre toutes les 0,5 s tant que la capture dure.
- La hauteur de la colline vient désormais du serveur (`hauteur`) : la colline des Abysses fait 6 blocs, la jauge n'en comptait que 4.

Fichiers : `client/arena/InfluenceGauge`, `InfluenceSpotlight`, `ArenaHudLayer`, `client/dev/arena/GaugeShots`.

## Preuves

- JUnit `InfluenceSpotlightTest` : trajet d'une capture (départ, maintien au-delà de la durée d'un gain, retour), gain pendant la capture, place partagée avec l'annonce aux 4 tailles, écran court sans place pour les deux, hauteur de colline.
- JUnit `ArenaFeedLayoutTest` : l'annonce au-dessus de la jauge, rétrécie quand la place manque, inchangée quand elle n'y tient pas du tout.
- UiShot `arene-jauge` (`-capture`, `-annonce`, `-banniere`, `-gain`, `-pire`) à 854x480@2, 1553x1011@2 et @4 : aucun chevauchement signalé sur ces 15 images.
- Vraie capture au PlayDriver (La Forge, combattant en survie) : jauge au centre à 24 % puis 63 %, revenue en haut à gauche une fois la colline quittée.

Sur quelles tailles la jauge reste en haut à gauche : à 854x480@2 seulement, quand un bandeau d'événement s'ajoute à la barre de l'objectif (environ 2,5 à 3,5 fois sa largeur au repos, moins de 2 fois quand cinq bonus la font descendre au niveau du viseur, ou à sa taille de repos sous un grand titre du jeu).

## Ce qui n'est pas prouvé

La première passe de captures a montré un chevauchement dans l'ancienne cible `arene-hud-influence-vedette-pire` à 854x480 (titre « SURCHARGE » : la jauge restait sous l'annonce) et, dans `arene-jauge-pire`, la jauge grandie sur place qui touchait la bannière de prime. Les deux sont corrigés et couverts par `InfluenceSpotlightTest`, mais **pas rephotographiés** : la seconde passe a rendu le code 75 (verrou machine occupé 2 h).

Pendant le quart de seconde où la jauge glisse, elle peut passer sous le texte d'une annonce déjà à l'écran (le texte est dessiné par-dessus). Personne n'a joué : la gêne éventuelle d'une grande jauge au centre pendant tout un combat reste à juger par Duncan.
