# Monde de test RPG_sorts_xp

Monde prêt à ouvrir pour tester en 10 minutes les trois lots du chantier RPG : sorts liés aux armes, XP de colonie
pour l'arbre K, écran de montée de niveau. Index du chantier : `rpg.md`.

## Fabriquer le monde

Depuis `mod/`, en Git Bash, client Minecraft fermé :

```
bash tools/rpg_test_world.sh RPG_sorts_xp
```

Le script ne suppose rien de déjà en place :

1. s'il manque `run/client/saves/SandboxV2` (monde plat, une colonie, 5 bâtiments), il lance `./gradlew syncEnv` ;
2. il copie SandboxV2 vers `run/server/RPG_sorts_xp` et lance `./gradlew runServer` avec le scénario `rpg`
   (`dev/RpgScenario`) ;
3. il refuse le résultat si `run/server/scenario/done.txt` manque, contient `FAIL` ou `ERROR`, ou n'a pas
   `PASS monde RPG prêt` ;
4. il vérifie que `level.dat` est en paisible (`Difficulty=0`), met `allowCommands=1`, renomme le monde affiché (`LevelName`, sinon la copie s'appelle encore « SandboxV2 » dans la liste), en retire le joueur solo hérité de SandboxV2 (`Data.Player`), retire
   `playerdata` et copie le monde dans `run/client/saves/RPG_sorts_xp`. Le joueur apparaît donc devant la table, en
   survie, inventaire vide.
   L'ancien monde du même nom va dans `run/client/saves-old/RPG_sorts_xp_precedent`.

`server.properties` est rétabli à la fin, même en cas d'échec.

Le monde n'est pas publié (pas de `publishSave`, pas d'entrée dans `env/saves.json`), et c'est voulu : Duncan l'a
jugé inutile le 2026-12-11. Chacun le refait avec le script ci-dessus, qui part de SandboxV2 (récupéré par `syncEnv`).

## Ce que le scénario prépare

Tout est posé sur un terrain libre, le plus près possible de l'hôtel de ville. Le point d'apparition est devant la
table, face au nord.

- **Table de Liaison** de Spell Engine.
- **Six coffres nommés** devant la table, avec un panneau devant chacun :
  - Baguettes novices (1 emplacement) : `wizards:wand_novice`, baguette d'acolyte, baguettes d'algue, d'argile et de plume ;
  - Baguettes d'école (2) : arcanes, feu, givre, baguette sacrée, eau, terre, vent ;
  - Bâtons (3) : `staff_wizard` (sort pas encore choisi), bâtons d'arcanes, de feu, de givre, sacré, élémentaire, d'eau ;
  - Netherite, Cristal (4) : baguettes netherite d'arcanes et de feu, bâton netherite de givre, bâton sacré netherite,
    bâtons de cristal d'arcanes, de rubis, de cristal d'eau ;
  - 5 000 couronnes, en pièces mélangées (sacs, lingots, bourses, couronnes) ;
  - 200 couronnes, pour voir les boutons gris.
- **Quatre coffres d'armes de mêlée**, en deuxième rangée derrière les premiers (leurs panneaux se lisent entre les
  coffres de devant). Une arme par matériau, pour voir 1, 2, 3 puis 4 emplacements :
  - Dagues (liste du voleur) : silex, fer, diamant, netherite ;
  - Haches doubles (liste du guerrier) : pierre, fer, diamant, netherite ;
  - Masses, marteaux (liste du paladin) : grand marteau en bois, masses de fer et de diamant, grand marteau netherite ;
  - Lance (sans liste) : lance de fer d'Archers, qui n'a aucune liste de sorts à la table.
- **Hôtel de ville** laissé un niveau sous son maximum (ramené au niveau 4 s'il était au 5), et **une hutte** que l'on
  peut améliorer d'un niveau. Deux panneaux, de part et d'autre de la table, disent lesquels : à gauche l'hôtel de
  ville (niveau actuel → suivant, coordonnées), à droite la hutte (type, niveaux, coordonnées ; « Hutte, après HdV »
  si elle ne peut monter qu'une fois l'hôtel de ville amélioré). `done.txt` le redit côté serveur.
- **Trésor régional** de la colonie rempli de ce que coûtent ces deux améliorations (prix lus dans la config), et les
  **caisses** nécessaires rangées dans l'entrepôt. Si l'entrepôt est plein, elles sont dans un coffre « Caisses » à
  gauche du point d'apparition : les prendre sur soi.
- **Règles** : midi fixe, pas de météo, commandes autorisées, **difficulté paisible**. Les gamerules seules ne
  suffisaient pas : un slime déjà présent dans SandboxV2 (sauvé dans un chunk non chargé) a tué le joueur au premier
  lancement. En paisible, le jeu retire tout monstre dès que son chunk se charge, la faim ne baisse pas et la vie
  remonte seule. `done.txt` vérifie la difficulté et qu'aucun monstre chargé ne reste ; le script refuse aussi un
  `level.dat` qui ne serait pas en paisible.

Le joueur arrive **en survie**, inventaire vide. C'est voulu : en créatif, la liaison et les constructions sont gratuites
et ne donnent aucune XP. `/gamemode creative` reste possible pour se déplacer, mais il faut repasser en survie avant de
lier un sort ou d'améliorer un bâtiment.

## Parcours de 10 minutes

1. **Lier un sort.** Prendre une baguette d'école et les 5 000 couronnes. La poser sur la table : le prix de chaque sort
   est dans son bouton. Lier un sort, puis un second, et constater « Plus de place ».
2. **Bouton gris.** Ranger les 5 000 couronnes, prendre seulement les 200. Les sorts trop chers ont un bouton gris avec
   « 200/500 » en rouge.
3. **Arme à choix.** Poser le `staff_wizard` : la table demande de choisir d'abord son sort (clic droit en main).
4. **Armes de mêlée.** Poser les dagues de la deuxième rangée l'une après l'autre : 1, 2, 3 puis 4 emplacements, avec
   les sorts du voleur ; une hache double propose ceux du guerrier, une masse ceux du paladin. La lance ne propose
   aucun sort.
5. **XP de colonie.** Améliorer l'hôtel de ville depuis sa fiche : l'XP de colonie arrive, puis l'annonce de montée de
   niveau (son, rayons, bannière « NIVEAU SUPÉRIEUR »), puis le badge à droite de la barre d'action. Ouvrir l'arbre
   avec K.
6. **Hutte.** Améliorer la hutte du panneau de droite (coordonnées dessus) : un gain plus petit, selon le niveau
   atteint.

Pour recommencer de zéro, relancer le script : il refait le monde depuis SandboxV2.
