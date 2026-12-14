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
- UiShot `arene-jauge` (`-capture`, `-annonce`, `-banniere`, `-gain`, `-pire`).

## Ce qui n'est pas prouvé

Pendant le quart de seconde où la jauge glisse, elle peut passer sous le texte d'une annonce déjà à l'écran (le texte est dessiné par-dessus). Personne n'a joué : la gêne éventuelle d'une grande jauge au centre pendant tout un combat reste à juger par Duncan.
