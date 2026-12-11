# Courants d'air : des filets de vent (10/12)

## Demande

Luca : « revoie l'animation des courants d'air, qu'ils soient plus visibles et réalistes ». Approche choisie : A, des filets de vent
(une particule à nous), plutôt que des particules du jeu mieux réglées (B) ou des rubans continus (C, trop lourds pour des courants de
cette taille).

## Aujourd'hui

`CourantAir.animateTick` lance trois étincelles d'End Rod à la file, une colonne sur cinq, une fois sur quatre. Ça brille et ça fait magique ;
c'est clairsemé. Le bloc reste invisible, la poussée ne change pas.

## Ce qui change

- **Le filet** : une particule `donjon:filet_vent`, un trait blanc long (environ 1,5 bloc) et fin, à moitié transparent. Il est tourné le
  long du courant et non vers la caméra, si bien qu'un courant de travers se lit couché et une montée se lit debout. Il apparaît en fondu,
  ondule un peu de côté, puis s'efface au bout d'environ une seconde.
- **La densité suit la force** : force 1 clairsemé et lent, force 3 serré et rapide. On voit enfin la différence entre une montée douce et
  une montée forte. Il y a assez de filets pour qu'un courant se lise comme une forme, et pas comme quelques points isolés.
- **La poussière** : à l'entrée d'un courant (le bloc dont le voisin d'amont n'est pas du courant), quelques grains et brindilles
  (`donjon:poussiere_vent`) sont aspirés et emportés, plus lents que les filets.
- **Rabattants de la Fosse** : rien à faire. Le datapack pose et retire les blocs, et les filets vivent moins d'une seconde : on voit le souffle
  partir et revenir.
- **Inchangés** : la poussée, le son, les manches à air, la portée (les particules naissent dans les 32 blocs autour du joueur, comme
  aujourd'hui).

## Limites

- Les filets sont dessinés par le client. Aucun test automatique ne les voit : il faut un essai en jeu, et des captures demandées à Luca
  avant d'ouvrir une fenêtre.
- Le mod passe en 4.26.0. Il s'installe chez Luca sur son accord, mais il ne part dans le pack qu'avec l'accord de Duncan.
- Les textures (trait et poussière) sont de petites images PNG produites par un script, rangé dans `atelier/scripts/`. Ce ne sont pas des
  modèles, donc Blockbench n'est pas nécessaire.

## Laissé au constructeur

- Le nombre exact de filets par force, leur vitesse et l'amplitude de l'ondulation : réglés pour que la force 2 (la plus courante) reste lisible
  sans saturer l'écran.
- Le monde d'essai `Test vents` (`monde_test_vents.py`) sert à comparer les forces.
