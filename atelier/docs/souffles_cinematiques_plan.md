# Cinématiques sans texte : plan de construction (10/12)

Fiche : `souffles_cinematiques_conception.md`, approuvée par Luca le 10/12 (« Oui, construis »).

## Contraintes

- La caméra ne tourne jamais pendant une scène : c'est un travelling droit vers une cible fixe. Les tests le vérifient :
  - un seul lacet et un seul tangage ;
  - |lacet| < 170 ;
  - tangage > -80 ;
  - aucun mur traversé.
- Une scène qui passe d'une cause à une conséquence part du lieu de la cause et file vers la conséquence, en la regardant.
- Pour deux plans, on enchaîne deux scènes avec `schedule`, comme le fait déjà `souffles_escalier`.
- Toute la mécanique de rediffusion vit dans la Tour (`souffles_logique._cinematiques` et `souffles_logique.fonctions`).
  - On ne touche pas à `station_cine` ni à `suspendu_cine` : ils servent aussi la Station et le Suspendu.
- Une scène nouvelle ne change jamais le monde : le déclencheur fait le changement, la scène le montre.
  - Les anciennes scènes qui changent le monde (`escalier`, `seraphin`, `penne_*`, `envol`, `pennes`) gardent leurs événements.
  - En rediffusion (`#rejoue cine` à 1), seuls les sons et les particules jouent.
- Un vrai déclencheur coupe une rediffusion en cours avant de lancer sa scène.

## Rediffusion

- `#etape_vu` et `#progb_vu` détectent un changement d'étape.
  - Au changement : `#derniere` reçoit l'étape (ou 100 + l'avancement de la Fosse), et `#bloque` repart de 0.
- `#bloque` compte les ticks où quelqu'un est dans la Tour et où aucune cinématique ne joue.
  - À 3600, `souffles_rejoue` part, puis `#bloque` revient à 0.
- `souffles_rejoue` marque les joueurs `cine_invite`. Il faut qu'ils soient tous à la fois :
  - dans la Tour, hors spectateur ;
  - au sol ou dans l'eau ;
  - sans monstre de la Tour à 16 blocs ;
  - sans Séraphin ni Roc à 48 blocs.
  
  Il lance ensuite `souffles_cine_rejoue_<scène de #derniere>`.
- `souffles_cine_rejoue_<nom>` fait la même chose que `debut`, sauf que :
  - `#rejoue` est à 1 ;
  - les spectateurs sont `@a[tag=cine_invite]`.
- `debut_*` et `cine_fin` remettent `#rejoue` à 0.
- Aucune rediffusion à l'étape 25 (la Tour est délivrée).

## Étape → scène

| Étape | Scène | Lancée par | État |
| --- | --- | --- | --- |
| 0 | parvis | arrivée (inchangé) | reprise : finit sur l'ancre du grappin |
| 1 | puits | souffles_puits_atteint | reprise : finit sur les roues et les soufflets |
| 2 | escalier | souffles_escalier | garde |
| 3 | galerie | souffles_galerie_atteinte | garde |
| 4 | anneau | souffles_salle5_atteinte | nouvelle : de la grille vers l'anneau |
| 5 | chambre | souffles_chambre_atteinte | nouvelle : les rotors |
| 6 | cle_etain | après rotors (schedule) | nouvelle : vers la porte d'étain |
| 7 | porte_etain | souffles_porte_etain | nouvelle : l'escalier qui monte |
| 8 | citerne | souffles_citerne_atteinte | garde |
| 9 | fanions | souffles_carillon_atteint | nouvelle : piliers et fanions |
| 10 | porte_nid | après carillon (schedule) | nouvelle : vers la porte du Nid |
| 11, 12 | galerie_nid | souffles_porte_nid | nouvelle : la galerie vers l'Aire. Pas de scène à l'entrée de l'Aire (Luca, 4/12) |
| 13, 14 | seraphin | inchangé | garde |
| 15 | fenetre | souffles_paravoile_prise | nouvelle : de la fenêtre à la plateforme 11 |
| 16 | ruban | après envol (schedule) | nouvelle : le ruban d'air de l'aile A |
| 17 | vide_cuivre | souffles_porte_cuivre | nouvelle : le vide et l'autre bord |
| 18 | perchoir | souffles_perchoir13 | nouvelle : le piédestal |
| 19, 20 | lampes | rediffusion seulement (penne_a, penne_b et penne_c jouent d'abord) | nouvelle : les trois lampes |
| 21, 22 | pennes | inchangé | garde |
| 23 | roc | inchangé | garde |
| 24 | grand_saut | souffles_roc_mort | nouvelle : le bord et la cloche |
| Fosse 1 | fosse_perchoir | souffles_fosse_atteinte | nouvelle |
| Fosse 2 | fosse_corniche | souffles_perchoir_fosse_atteint | nouvelle |
| Fosse 3, 4, 5 | fosse_roue | souffles_corniche_roue (avancement 3) | nouvelle |
| Fosse 6 | fosse_penne | souffles_roue_lancee (avancement 6) | nouvelle |
| Fosse 7 | lampes | — | — |

## Texte retiré

- Les phrases d'objectif `ETAPES` et `ETAPES_B`.
- `souffles_objectif`, `#parmsg`, et l'avancement de la Fosse en barre d'action.
- « La roue ne bouge pas : quelque chose la retient ».
- Les sous-titres de lieu : seul le titre reste.

## Texte gardé

- Les messages de pose, dans le chat.
- « Tu reviens au… » des cloches de rappel : il dit où l'on arrive, pas quoi faire.
- Les descriptions des clés et de la paravoile.
- Le sous-titre de la trombe du Roc : il est dans le jar, qui ne change pas.

## Journal

- 10/12 : plan écrit.
- 10/12 : construit. Les 17 scènes nouvelles sont dans `scripts/souffles_scenes.py`, et le Parvis et le Puits sont refaits (l'ancre du grappin, puis
  une roue dans sa fosse). Les départs de caméra ont été cherchés bloc par bloc, avec une marge de 0,2 bloc : un départ qui frôlait un coin
  de pierre blonde dans la Chambre a été déplacé. Les scènes enchaînées partent 5 ticks après la fin de celle de la cause : rotors et
  Carillon à 125 ticks (120 de scène), envol à 165 (160).
- 10/12 : installé dans le monde de Luca (« Oui, installe », jeu fermé vérifié), avec le retrait du kit de départ. Datapack version 931061466,
  la même que la pose à froid sur copie (0 écart). Sauvegarde : `mod/run/client/sauvegardes/Tour des Souffles - avant cinematiques sans
  texte - 2026-12-10`. Le jar ne change pas (4.25.0). Pas encore joué.
- 10/12 après-midi : Luca, dans la Fosse aux Rabattants : « les cinématiques de cette salle tu peux les enlever c'est juste un couloir ».
  Retirées : `fosse_perchoir` (en entrant) et `fosse_corniche` (au perchoir). Gardées : `fosse_roue` (la roue cachée sous la corniche,
  dans une autre salle) et `fosse_penne`. Les étapes 1 et 2 de la Fosse ne rejouent plus rien.
- 10/12 après-midi, deux retours de Luca hors cinématiques, faits dans la même passe :
  - « le roc des souffles il y a un bassin d'eau avec 2 roues elles ne servent à rien » : les deux roues à aubes du bassin de la
    Couronne sont retirées (`ROUES` supprimé de `souffles_couronne.py`), le bassin garde son eau.
  - « quand on l'ouvre ça casse la porte et on récupère l'item porte en fer » : les portes d'étain, du Nid et de cuivre (ouverture et
    remise à zéro) retiraient le haut d'abord ; le bas, privé de son haut, se cassait et lâchait l'objet. On retire maintenant le bas
    d'abord : seul le haut tombe, et le haut ne lâche rien. Vu sur le serveur d'essai : 1 porte au sol avec l'ancien ordre, 0 avec le
    nouveau, la porte s'ouvre et se referme.
