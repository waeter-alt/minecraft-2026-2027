# Tour des Souffles, donjon 4.25.0 : Parvis éclairé, Séraphin « école du plongeon », trombe du Roc

## Pourquoi

Luca a fini la Tour le 8/12 et a fait trois retours :

1. La zone d'apparition est « sacrément assombrie ».
2. Le combat du Roc est « impeccable », mais le mini-boss paraît plus compliqué que le boss final : il faut revoir sa mécanique.
3. Le Roc devrait avoir une attaque qui projette en l'air et oblige à ouvrir la paravoile pour survivre à la chute, comme l'Ender
   Dragon.

**Choix de Luca :**
- Séraphin : « Plongeon d'abord ».
- La projection **remplace** l'enlèvement prévu pour l'étape 2 du Roc.
- L'éclairage part avec le reste : la Tour n'est reconstruite qu'une fois.

**Pourquoi le Séraphin est plus dur que le Roc :**
- Ailes fermées, il n'encaisse que 30 % des coups.
- Il attaque toutes les 2 s (rayon 14, coup d'aile 10, plumes 7).
- La seule vraie fenêtre de frappe dure 3,5 s, quand il rate un plongeon.
- Le Roc, lui, prend pleins dégâts, attaque toutes les 3,5 s et se pose 8 s sur un mât.

## 1. Le Parvis éclairé, « comme s'il n'y avait pas d'ombre » (fait)

- **Cause :** la Couronne, 80 blocs plus haut, cache le ciel à tout le Parvis. Aucune colonne ne voit le ciel.
- **Solution :** un bloc de lumière invisible (`minecraft:light`, niveau 15) dans chacune des 464 cases où l'on marche, sauf la case
  d'arrivée, au ras du sol ou juste au-dessus d'une fleur.
- **Résultat :** 15 de lumière partout où l'on marche, 14 là où pousse une fleur. Rien de visible ne change, et aucune collision n'est
  ajoutée.
- **Le Parvis est aussi le point de départ :** on y apparaît à l'entrée dans la Tour et après la délivrance.
- **Commits :** `8dd5390` (au moins 12 partout), puis `ad19a4e` (lumière pleine, seconde demande de Luca).

## 2. Le Séraphin, école du plongeon

Il apprend au joueur à lire le cercle de son plongeon, la même lecture que l'ombre du piqué du Roc.

**Changements, dans la Tour seulement** (avec une `Perche`) :

| | Avant | Après |
| --- | --- | --- |
| Phase 1 (plus de la moitié de sa vie) | rayon, plumes, plongeons, coup d'aile | **plumes, plongeons, coup d'aile** : plus de rayon |
| Phase 2 | deux rayons | **un seul rayon** |
| Dégâts reçus ailes fermées | 30 % | **100 %** : tout le touche pleinement, comme le Roc |
| Points de vie | 150 | **120** |
| Au sol quand il rate son plongeon | 3,5 s | **5 s** |

**Ce qui ne change pas :**
- Le plongeon : le cercle de 3 blocs suit sa cible, puis se fige en rouge.
- Le coup d'aile annoncé, la cadence, les dégâts de chaque attaque.
- La paravoile au coffre du Nid après sa mort.
- Le Séraphin d'ailleurs (sans `Perche`) ne change pas.

## 3. La trombe du Roc (remplace l'enlèvement)

Une quatrième attaque, tirée au sort avec les autres.

**Le tirage :**
- Les chances : piqué 35 %, rafale 25 %, plumes 20 %, trombe 20 %.
- Jamais deux rafales de suite, jamais deux trombes de suite.

**L'annonce, 1,5 s en tout :**
- Un cercle de vent tourbillonnant de 3,5 blocs de rayon se dessine au sol, sous sa cible.
- Il suit sa cible 0,5 s, puis se fige.
- Le Roc s'arrête en l'air, ailes levées (l'animation de la rafale), avec un son de charge de Brise.

**La projection :**
- Tout joueur dans le cercle (pieds à moins de 3 blocs du sol) est lancé tout droit vers le haut, à 2,4 blocs par tick.
- Il monte d'environ 27 blocs et reste 2,5 s en l'air.
- La trombe elle-même ne fait pas de dégâts.

**La chute :**
- Paravoile ouverte (Espace en l'air) : aucun dégât, comme partout dans la Tour.
- Sans paravoile : environ 24 dégâts de chute. C'est mortel sans armure enchantée Protection ; on réapparaît alors au perchoir de la
  Couronne, et le combat continue.
- **Choix de Claude :** la première fois, un sous-titre « Ouvre ta paravoile ! (Espace) » s'affiche, comme les conseils du Séraphin.
- **Trouvé en construisant (9/12) :** la Tour coupe toutes les chutes (`gamerule fallDamage false`). La trombe compte donc la sienne
  elle-même :
  - le joueur projeté est marqué, et le mod lui inflige à l'atterrissage les dégâts d'une vraie chute ;
  - comme une chute, ils ignorent l'armure et Protection les réduit ;
  - Chute amortie ne les réduit pas *(choix de Claude)* ;
  - la paravoile ouverte en route compte la chute à partir du moment où on la referme.
  - Toutes les autres chutes de la Tour restent sans dégâts.

**Pendant le vol du joueur :**
- Au-dessus du plafond de la Couronne, le Roc ne le vise plus. Il prend une autre cible, ou se pose en l'attendant.
- Il le vise de nouveau dès que le joueur redescend.

**Ce qui est abandonné :** l'enlèvement de l'ancienne étape 2 (le passager, la laisse élargie, le lâcher au-dessus du vide).

## Livraison

- **`donjon` 4.25.0 :**
  - le Séraphin (phase 1 sans rayon, un seul rayon en phase 2, pleins dégâts, le tout avec une `Perche`) ;
  - la trombe du Roc ;
  - le temps sonné devient le réglage `seraphinSonneDuree`, à 100 par défaut : NeoForge l'écrit tout seul dans chaque config, y compris
    celle de Luca, qui gardait 70 sous l'ancien nom.
- **Datapack :**
  - Séraphin à 120 PV ;
  - lumières du Parvis.
- **Conséquence :** la Tour se reconstruit à l'ouverture, et la progression repart de zéro.

**Tests :**
- **GameTests :**
  - la trombe : elle lance seulement ceux qui sont dans le cercle, rien une fois sorti du cercle figé ;
  - le Séraphin : pas de rayon en phase 1 avec une `Perche`, un seul en phase 2, pleins dégâts ailes fermées.
- **JUnit :** le tirage des attaques (jamais deux trombes de suite).
- **Python :** 120 PV dans l'invocation.

**Pas vérifiable sans jouer :**
- si l'on lit la trombe à temps ;
- le geste d'ouvrir la paravoile dans la montée ;
- la difficulté nouvelle du Séraphin ;
- le refus de vol du serveur (`allow-flight=false`) : la montée dure environ 25 ticks, sous les 80 qui déclenchent l'expulsion. Le vol plané
  est déjà géré par la paravoile.
