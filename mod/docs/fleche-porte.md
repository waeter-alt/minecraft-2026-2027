# Flèche verte de porte (mode construction)

Chantier `tutoriel-1b`, retour 8 de Duncan. Dans le mode construction, le fantôme d'un bâtiment porte au sol une **flèche verte** devant sa porte d'entrée. Elle montre dans quel sens le bâtiment est tourné. Elle vaut pour tous les bâtiments et tous les styles, pendant le tuto comme hors tuto.

## Ce que voit le joueur

- Une flèche plate de 3 blocs, posée au sol juste à l'extérieur de l'empreinte du fantôme, en face de la porte.
- Elle part de la porte et pointe vers l'extérieur : c'est le côté par lequel on entre et sort du bâtiment.
- Elle reste verte quel que soit l'état de l'empreinte (vert, orange ou rouge). Elle est plus franche une fois le fantôme posé.
- Elle tourne et se retourne avec le fantôme (R, miroir, changement de variante).
- Elle se pose sur le sol le plus haut sous elle, pour ne pas disparaître dans une pente.
- Pas de flèche pour le camp ou le navire de départ, une décoration, un chemin tracé à la main, ni pour les plans sans porte détectée.

## Comment le côté est trouvé

- La règle est dans `colony/DoorSide` (porte réelle, sinon passage couvert vers l'extérieur, sinon le sens du bloc de hutte pour les huttes en plein air). Détail des règles dans la javadoc de `DoorSide`.
- En jeu, `client/build/BlueprintGrid` présente le blueprint chargé à `DoorSide`. Dans les tests, c'est `colony/NbtGrid` qui lit le fichier `.blueprint`. Les deux donnent les mêmes noms de blocs et les mêmes propriétés.
- `BuildMode.load()` calcule le côté **sur le blueprint tel que le fichier le donne**, avant `setBlueprint` et `setRotationMirror`. Structurize tourne le blueprint sur place : calculé après, le côté serait tourné deux fois.
- Le résultat est gardé en cache par fichier de variante (`BuildMode.DOORS`), le temps de la session de jeu.
- Au rendu (`BuildMode.doorArrow`), le côté est tourné **une seule fois** par le `RotationMirror` du fantôme (`DoorSide.rotate`). La case de la porte est tournée autour du bloc de hutte (`RotationMirror.applyToPos`), puis placée dans le monde.
- Une erreur de lecture d'un plan ne bloque jamais la pose : le plan est posé sans flèche, et une ligne d'avertissement part dans le journal.

## Preuves

- JUnit : `DoorSideRotationTest` (les 8 `RotationMirror`, et une maison tournée relue par `DoorSide`), `DoorSideCatalogueTest` (tout le catalogue, plans sans porte bornés, désaccords avec la règle de la baie écrits dans `build/doorside-desaccords.txt`).
- Captures UiShot, `screen=tuto:porte` (ou `tuto:porte:<nom>` pour une seule) :
  - `tuto-porte-caledonia`, `tuto-porte-medievaloak`, `tuto-porte-savane` : la hutte du bûcheron dans trois styles ;
  - `tuto-porte-caledonia-r90` : la même hutte qu'en Calédonie, tournée de 90°. La caméra est la même que pour `caledonia` : on doit voir le bâtiment et la flèche tourner ensemble ;
  - `tuto-porte-desaccord-1` à `-5` : 5 plans où `DoorSide` et la règle de la baie seule ne donnent pas le même côté, tirés au hasard parmi des bâtiments différents (graine 20261214). La flèche doit être devant la vraie porte.
- Chaque cible pose le fantôme sur le sol le plus plat à 30 blocs du joueur, caméra à 24 blocs. Les styles sont vus de haut, entre le côté de la porte et ce côté tourné d'un quart (même vue pour `caledonia` et `caledonia-r90`). Les désaccords sont vus bien en face du côté trouvé. Le journal du client écrit une ligne `PorteShots <nom>: … -> door side <côté>` par cible.

## Résultat du contrôle (2026-12-14, monde SandboxV2, `1553x1011@2`)

- Côtés lus en jeu identiques à ceux du test catalogue : Calédonie sud, puis ouest une fois tournée de 90° ; Medieval Oak nord ; Urban Savanna est ; désaccords est, nord, nord, est, sud.
- `caledonia` et `caledonia-r90` : la porte est visible derrière la flèche, et la flèche suit le quart de tour du bâtiment.
- Désaccords :
  - 1, tamiseur de Calédonie : une vraie porte, visible derrière la flèche ;
  - 2, forge inca : une baie ouverte entre deux piliers ;
  - 3, fonderie inca : le bloc de hutte est sur la façade, côté champ ;
  - 4, mécanicien pagode : le bloc de hutte est sous l'avant-toit ouvert ;
  - 5, tour de garde Urban Birch : rien de lisible à cette distance (murs pleins vus d'en haut), le côté n'est ni confirmé ni infirmé.
- Captures : `run/client/uishot/tuto1b-d2/` (non versionnées).
- Ce ne sont pas des captures du tuto : le tuto reste suspendu, comme pour une capture ordinaire.

## Limites connues

- La flèche se pose sur le terrain réel, pas sur le fantôme. Si un arbre ou un bâtiment se trouve devant la porte, elle se pose dessus.
- Vue de très loin, la flèche peut être cachée en partie par le fantôme quand la caméra est du côté opposé à la porte.
- Les plans sans porte détectée (`doorside-sans-porte.txt`) et les plans « en plein air » (règle FACADE, `build/doorside-facade.txt`) sont listés dans le rapport du chantier.
