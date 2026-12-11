# Tour des Souffles : comprendre par les cinématiques (fiche de conception, 10/12)

## L'intention

Luca (10/12) : « moins de texte, plus de cinématique qui permet de comprendre quoi faire » ; « objectif, les joueurs comprennent
quoi faire uniquement grâce aux cinématiques ».

**Aujourd'hui :**
- Il y a 17 cinématiques, surtout des survols : elles montrent un lieu, rarement ce qu'il faut y faire.
- Ce qui explique vraiment, c'est le texte :
  - une phrase d'objectif permanente dans la barre d'action : 26 étapes, plus 7 dans la Fosse ;
  - un titre et un sous-titre à chaque lieu.

**Demain :**
- Aucune phrase ne dit quoi faire.
- À chaque étape, une courte cinématique (5 à 8 s) va de la **cause** à la **conséquence**.
  - Exemples : ce que tu viens de faire, puis ce que ça a ouvert ; ce qui bloque, puis ce qui le débloque.
- Un joueur qui ne regarde que les cinématiques sait toujours où aller.

## Les choix

**Décidés par Luca**
- **Plus de texte d'objectif.**
  - La barre d'action reste vide : les 26 + 7 phrases disparaissent.
  - Les sous-titres de lieu disparaissent.
- **Rejouée s'il bloque.**
  - Après 3 minutes sans que l'étape avance, la dernière cinématique se rejoue d'elle-même.
  - Elle se rejoue ensuite toutes les 3 minutes tant que rien n'avance.
  - Maj la coupe, comme toutes les cinématiques.

**Mes choix** (à corriger si besoin)
- **Le nom du lieu reste, seul, en titre doré.**
  - Exemple : « La Galerie des Girouettes ». C'est une ambiance, pas une consigne ; pas de sous-titre.
  - Je le supprime aussi si tu préfères zéro texte.
- **La rediffusion ne surprend personne au mauvais moment.** Elle n'emporte que les joueurs qui sont à la fois :
  - au sol ;
  - hors combat (aucun monstre de la Tour à 16 blocs) ;
  - hors des arènes du Séraphin et du Roc ;
  - et seulement s'il n'y a pas déjà une cinématique en cours.
- **Les commandes d'un objet** (porter la paravoile au dos, Espace en l'air) ne se montrent pas en cinématique.
  - Elles restent dans la description de l'objet, quand on le survole dans l'inventaire.
  - C'est le seul texte qui reste, et il n'est pas à l'écran.
- **Qui regarde la cinématique d'une étape :**
  - les joueurs proches de l'endroit où l'étape a avancé, comme aujourd'hui ;
  - ceux qui étaient ailleurs la verront à la rediffusion s'ils bloquent.

## Les scènes, étape par étape

Légende : **garde** (elle montre déjà quoi faire), **reprise** (le survol existe, il faut finir sur l'objectif), **nouvelle**.

| Étape | Quand | Ce que la caméra montre | |
| --- | --- | --- | --- |
| 0 | Arrivée au Parvis | La Tour vue du ciel, puis descente jusqu'à son entrée | reprise |
| 1 | Fond du Puits | Les soufflets à l'arrêt, puis ce qui les relance (les roues), puis la grille fermée de l'escalier | reprise |
| 2 | Soufflets relancés | La Tour respire, la grille se lève, la caméra monte l'escalier | garde |
| 3 | Galerie des Girouettes | Les quatre plateformes jusqu'au bout de la Galerie | garde |
| 4 | Grille du couloir | La grille fermée, puis ce qui la lève | nouvelle |
| 5 | Chambre des Rotors | Les trois rotors, puis le coffre qu'ils gardent | reprise |
| 6 | Clé d'étain prise | De la clé, la caméra plonge jusqu'à la porte d'étain, en bas aux soufflets | nouvelle |
| 7 | Porte d'étain ouverte | La porte s'ouvre, l'escalier monte vers la Citerne | nouvelle |
| 8 | Citerne Haute | Le bassin jusqu'à la cheminée, la sortie au bout de l'eau | garde |
| 9 | Carillon | Un pilier actionné, un fanion qui se lève, puis le coffre | reprise |
| 10 | Clé du Nid prise | La caméra file jusqu'à la porte scellée du Carillon | nouvelle |
| 11 | Porte du Nid ouverte | La galerie qui monte vers l'Aire | nouvelle |
| 12 | Aire du Séraphin | Le Séraphin, et derrière lui la herse fermée du Sanctuaire | nouvelle |
| 13-14 | Séraphin vaincu | La herse se lève, le coffre du Nid | garde |
| 15 | Paravoile prise | De la grande fenêtre, le vol jusqu'à la plateforme éclairée | nouvelle |
| 16 | Ruban d'air levé | Le ruban au milieu du vide, et l'autre rive | reprise |
| 17 | Porte de cuivre ouverte | Le sol qui manque, le vol jusqu'à l'autre bord | nouvelle |
| 18 | Le Perchoir | Le piédestal et sa penne | nouvelle |
| 19-21 | Une lampe s'allume | La lampe s'allume (garde) ; puis la caméra passe sur les lampes encore éteintes et l'entrée de leur aile | reprise |
| 22 | Trois lampes allumées | La Porte des Trois Pennes s'ouvre, l'escalier vers le ciel | garde |
| 23 | La Couronne | Le Roc fond sur toi | garde |
| 24 | Roc vaincu | Le bord de la Couronne, le Grand Saut, la cloche sur la rive | nouvelle |
| 25 | Tour délivrée | Fin : la Tour qui chante | garde |
| Fosse 1-7 | Dans l'aile B | Chaque perchoir et chaque vide ; la salle noyée sous la corniche ; la roue retenue et ses freins ; la roue qui tourne et la penne de cuivre | 5 nouvelles |

En tout : environ 7 scènes gardées, 7 reprises, 15 nouvelles.

## Ce qui ne change pas

- Le parcours, les énigmes et les monstres.
- La musique, les sons et les barres de vie des boss.
- Le chat reste vide.

## Ce que ça touche

- Les scripts de la Tour : la scène de chaque étape, la rediffusion, et la suppression des phrases.
- Le moteur commun des cinématiques : un ajout pour « rejouer pour ces joueurs-là ».
- Le jar du mod ne change pas.
- **L'installer repose la Tour**, ce qui remet la progression à zéro.
  - Le retrait du kit (déjà commité) partira dans la même livraison.

## Comment on vérifiera

**Par les essais automatiques**
- Plus aucune phrase d'objectif.
- Chaque étape a sa scène.
- Aucune caméra ne traverse un mur.
- La rediffusion se déclenche au bout de 3 minutes, et jamais en combat.

**Par une vidéo de chaque scène**
- Je ferai une capture de chaque scène, si je peux en lancer une sans ouvrir le jeu chez toi.
- Sinon, c'est en jeu qu'on jugera si elles se comprennent sans texte.
