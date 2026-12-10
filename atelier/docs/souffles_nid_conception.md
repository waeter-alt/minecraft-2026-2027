# Un vrai nid pour la Tour des Souffles — dossier de conception (2/12/2026)

Petit chantier : un bloc, deux salles. Dossier court, à valider avant de construire.

## Pourquoi

Le « nid » du Sanctuaire (salle 10) est un anneau de balles de foin autour d'un lit de laine : on dirait un tas de foin. L'Aire de la
Bourrasque (salle 9) — une aire, c'est un nid de rapace — n'a aucun nid. On veut que les deux salles se lisent tout de suite comme le
domaine d'un grand oiseau.

## Ce qu'on fait

1. **Un nouveau bloc, `donjon:nid_brindilles` (« Nid de brindilles »).** Un cœur plein de brindilles brunes tressées, avec de petits
   bouts de branches qui dépassent du cube de 1 à 3 pixels. Plusieurs variantes tirées au hasard à la pose (deux modèles × quatre
   rotations, comme les parterres), pour que le tressage ne se répète pas. Collision et contour de cube plein : ça se marche, ça se
   saute, ça ne change rien au calcul des parcours. Se casse à la main (comme du foin), donne son propre objet (loot), nom en français et en
   anglais.
2. **Le Sanctuaire.** Le foin disparaît. Le nid devient une cuvette de brindilles : un bord irrégulier de 1 à 3 blocs (tiré au hasard,
   pas un cercle parfait), un lit de laine et de tapis blancs au centre (comme aujourd'hui), le coffre à sa place, les toiles d'araignée
   gardées. **Un côté du bord, tourné vers l'arrivée du couloir, ne fait qu'un bloc de haut** : on y monte d'un saut et on descend dans le
   nid.
3. **L'Aire.** Même bloc, aucun changement de forme de la salle : un nid au pied de chacun des 4 mâts (à la place des 4 pierres
   blondes), quelques tas de brindilles au pied de la ceinture de piliers, un petit nid au sommet d'un pilier sur trois.

## Ce qu'on ne fait pas

- Pas de second bloc (pas de « lit de plumes ») : la laine et les tapis vanille suffisent.
- On ne touche ni au combat de la Bourrasque, ni aux ancrages, ni au bassin, ni aux herses, ni à la route du joueur, ni au don de la
  paravoile.
- Pas de bloc qui s'ouvre, pas de lumière nouvelle.

## À ne pas rater (contraintes)

- **Le nid doit s'atteindre à pied.** Mesuré sur le monde actuel : sans grappin, on n'arrive pas plus près du coffre qu'à 2,8 blocs, et le
  jeu donne la paravoile à 2,5 blocs. Le rebord de 2 blocs du foin ferme l'entrée à qui ne fait pas voler (testé en créatif seulement).
  Le côté bas règle ça ; un test de parcours à pied le garde : *on arrive à moins de 2 blocs du coffre en marchant, marches de 1 bloc
  au plus*.
- **L'eau de la pose.** Rien ne monte au-dessus du haut de l'emprise de la tour et la pose en deux temps (l'eau d'abord) ne change pas :
  on le revérifie par la pose à froid d'une copie du monde (0 différence).
- **Nouvelle version du mod : `donjon` 4.15.0** (jar construit dans `atelier/exports/`, `mods.txt` inchangé jusqu'à l'installation : sinon le
  lanceur de Luca ajouterait le jar à côté de l'ancien et le jeu planterait). Il faut l'accord de Duncan avant que le jar parte dans le pack (`mods.txt`,
  `atelier/exports/`). Le bloc de la lampe de l'aile C passe alors en 4.16.0.
- **Rien chez Luca sans son feu vert, jeu fermé** (sauvegarde, jar, puis datapack, comme pour l'aile B). Au moment de l'installation : vérifier les processus `java`/`javaw` et la date de `level.dat`
  (le drapeau `.claude/testing.flag` est celui du lanceur de Luca, il ne prouve rien).

## Approches envisagées

- A. Cube plat de brindilles, la forme vient de la disposition seule : peu de travail, mais un panier carré.
- **B. Cube + bouts de branches + variantes au hasard (choisie)** : silhouette hérissée, un vrai nid. On fait A d'abord, puis
  on ajoute les branches : si les branches ne rendent pas bien en jeu, on garde A.

## Comment on le fait (mes choix de réalisation)

- Texture, modèle et fichier Blockbench (`.bbmodel` dans `atelier/modeles/souffles/`) produits par `souffles_blocs.py`, comme les
  autres blocs de l'île ; blockstate, noms, loot et pioche dans `souffles_ressources.py` ; enregistrement dans `IlesBlocs.java`.
- Le dessin du nid (rayon, hauteur du bord, côté bas, tas de l'Aire) reste dans `souffles_etage3.py`, avec le même bruit déterministe
  (`h01`) que le reste : mêmes blocs à chaque génération.
- Tests : le nid contient du `donjon:nid_brindilles` et plus de foin ; le parcours à pied ci-dessus ; la liste des blocs et ressources du
  mod reste complète ; les 457 tests actuels restent verts (celui qui cherche du foin près du coffre est réécrit).
- Vérifications sur le serveur d'essai : `ident.py` (monde = plan, 0 différence), pose à froid d'une copie du monde de Luca, planche de
  textures envoyée pour regard avant installation.

## Ce que je ne pourrai pas dire

Le bloc n'est « fini » qu'une fois vu en jeu (en main, au sol, dans le nid), comme le veut le CLAUDE.md du dépôt : je ne le verrai pas
moi-même, c'est Luca qui regardera après l'installation. Je le dirai tel quel dans le rapport.

## Laissé au constructeur

Les pixels exacts de la texture, le nombre de variantes de branches, la hauteur du bord tirée au hasard, le nombre de tas dans l'Aire.
