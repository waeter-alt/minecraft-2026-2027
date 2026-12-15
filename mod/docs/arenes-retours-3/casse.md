# Plus de bruit d'objet cassé en arène (critère 3)

## Sources trouvées

| Source | Son | Traitement |
|---|---|---|
| La batte se brise (`ArenaBat.breakBat`) : après un coup porté ou à la fin de son temps | `entity.item.break` | retiré ; le message « La batte s'est brisée » reste |
| Une pièce tombe à son dernier point (`gear/DamagedGear.wearOut`) | `entity.item.break` | muet pour un joueur en partie d'arène ; le message « abîmé » reste |
| Le bouclier bonus cède (`arene.bouclier.brise`) | renvoyait à `item.shield.break` | renvoie à un autre son (fondations) ; son définitif avec les bruitages |
| Le jeu lui-même, côté client : pièce d'arme ou d'armure détruite (événements d'entité 47 à 52) | `entity.item.break`, `item.shield.break` | filtre `client/arena/ArenaBreakSoundFilter` |
| Le jeu lui-même : bouclier désactivé par une hache (événement 30) | `item.shield.break` | même filtre |
| Objets d'autres mods (jauge de la paravoile de `donjon` dans la durabilité, etc.) | les mêmes | même filtre |

Le filtre annule ces deux sons tant que le client est en arène, qu'ils viennent du client ou du serveur ; hors arène, rien ne change.

Pour qu'il n'y ait rien à casser : les kits et l'équipement d'arène étaient déjà incassables ; les récompenses (`ArenaRewards`, socle doré et largages) le sont désormais aussi quand elles ont une durabilité. La batte et la bannière n'en ont pas.

Gardés, ce sont des sons de matière et non d'objet : le sol d'un piège qui s'ouvre (effet de bloc brisé, `ArenaTraps`).

## Preuves

- JUnit `ArenaBreakSoundFilterTest` : les deux sons sont coupés en arène, pas dehors ; les autres passent.
- GameTests `ArenaBreakTests` : aucune récompense, aucun kit, aucun objet d'arène ne s'use (une récompense à durabilité inscrite pour le test sort incassable) ; en partie, ni l'usure d'une épée ni la batte qui se brise ne font jouer `entity.item.break`, alors que la même usure hors arène s'entend.

## Ce qui n'est pas prouvé

Personne n'a écouté en jeu : le filtre client est prouvé par son prédicat, pas par un client qui casse une pièce. Aucune capture (rien de visuel).
