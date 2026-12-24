# Éditeur de PNJ de la cité

Pour retoucher la place et l'orientation des PNJ de la cité impériale (vendeurs, figurants, gardes) sans commande ni fichier de config. Réservé aux opérateurs (niveau 2) et aux Intendants (le mode créatif seul ne suffit pas) ; le serveur revérifie à chaque action.

## Utilisation

1. **F7** : entrer dans le mode éditeur (et en sortir). Un panneau s'affiche en haut à gauche : PNJ choisi, écart et orientation en attente, touches utiles, réponse du serveur. Il suit l'échelle de l'interface : l'aide passe sur deux colonnes quand la hauteur manque, et en icônes sous 360 pixels d'interface de large.
2. **Viser** un PNJ (24 blocs au plus) : il est entouré d'un contour blanc, et une étiquette au-dessus de son nom donne sa clé courte, avec « modifié » s'il a déjà été déplacé. Les figurants n'ont pas de nom affiché en jeu, l'éditeur garde le leur dans sa liste.
3. **Clic gauche** : le sélectionner (contour orange). **Inser** ouvre la liste des PNJ à 64 blocs (triée par distance, filtre, pastille « modifié »), sans mettre le jeu en pause ; un clic choisit.
4. Un **fantôme translucide** montre la place et l'orientation en attente, avec ses poignées (flèches rouge X, verte Y, bleue Z, anneau jaune et son cran pour l'orientation). Le vrai PNJ ne bouge qu'à l'enregistrement.

| Touches | Action |
|---|---|
| flèches | avancer, reculer, gauche, droite (par rapport à la caméra), au demi-bloc |
| PgHaut / PgBas | monter, descendre |
| molette | tourner de 15° (la barre d'action ne défile pas) |
| Maj + touche ou molette | pas fin : 1/16 de bloc, 1° |
| Fin | placer au réticule |
| Origine | revenir à la place du plan (puis Entrée pour retirer la retouche) |
| Entrée | enregistrer |
| Ctrl+Z | annuler le dernier enregistrement de la session (chacun est annulable) |
| Inser | liste des PNJ |
| clic droit / F7 | lâcher la sélection / quitter le mode |

- Échap garde son rôle (menu pause) ; le mode et la sélection survivent au menu.
- Le clic gauche et le clic droit ne vont jamais au jeu en mode éditeur : aucun coup, aucun bloc cassé, aucune boutique ouverte. Par sécurité, le serveur refuse en plus tout dégât d'un joueur en mode éditeur.
- Toutes ces touches se changent dans Options > Commandes > Interrègne, et n'utilisent aucune touche d'une action vanilla. Seule F7 écoute en permanence ; les autres n'agissent qu'en mode éditeur (contexte de touches propre, `PnjEditorKeys.EDITION`), le reste du temps les flèches et PgHaut/PgBas restent à Shoulder Surfing (caméra d'épaule) et à Structurize. En mode éditeur avec la vue d'épaule de Shoulder Surfing, ses touches de caméra réagissent aussi : rester en vue à la première personne pour éditer.
- Un PNJ ne s'écarte pas de plus de 16 blocs de sa place du plan, sur chaque axe.
- Un PNJ édité garde son orientation : son corps reste tourné comme enregistré, sa tête suit toujours les joueurs. Les PNJ jamais édités gardent exactement leur comportement d'avant.

## Où c'est enregistré

Chaque PNJ de la cité porte la clé de son marqueur (`interregne_cite`). Une retouche est un **écart** (dx, dy, dz au 1/16 de bloc) par rapport à la place que donne le marqueur, plus une orientation. À la génération de la cité (`CiteSpawns.apply`), trois sources sont fusionnées clé par clé, la dernière l'emporte :

1. le fichier livré dans le jar : `mod/src/main/resources/interregne/cite_imperiale/pnj-positions.json` (partagé par git) ;
2. le fichier du serveur : `<dossier du jeu>/interregne/cite-pnj-positions.json` ;
3. les données du monde (SavedData `interregne_cite_pnj_positions`).

Dans une cité déjà générée (donc verrouillée), un PNJ jamais retouché dans ce monde prend la place livrée au chargement, une seule fois (`ShopkeeperEntity.prendrePlaceLivree`) ; une retouche faite en jeu, ou une remise à l'origine, reste prioritaire.

Chaque enregistrement écrit dans le monde et dans le fichier du serveur. **En dev** (client, serveur et GameTests lancés par Gradle), `build.gradle` passe la propriété `interregne.depot` = le dossier `mod/`, et l'enregistrement écrit **aussi directement dans le fichier livré du dépôt**. Le prochain `runServer` (donc une régénération par `tools/cite_test_world.sh`) reprend les retouches sans copie à la main. Pour partager avec Luca : commiter `pnj-positions.json` comme n'importe quel changement. Dans un jar de prod (pas de propriété), rien n'est écrit dans un dépôt.

« Origine » enregistrée (Origine puis Entrée : quand la place et l'orientation en attente sont celles du plan, Entrée envoie une remise à l'origine et non un écart nul ; sur un PNJ jamais édité, elle ne fait rien), ou Ctrl+Z jusqu'à l'état d'avant toute retouche, retire la ligne du fichier livré et laisse dans le monde et le fichier du serveur une marque « origine », pour qu'une ancienne retouche du jar ne revienne pas à la prochaine régénération de ce monde.

Les écarts sont rangés par clé : une clé qui ne correspond plus à aucun marqueur du plan (bâtiment retiré, rue renumérotée) est simplement ignorée. `PnjEcarts.orphelins` les calcule (testé en JUnit) ; le décompte dans le journal à la génération reste à brancher dans `CiteGenerator`.

Après chaque enregistrement, remise à l'origine ou annulation, le serveur publie `PnjPositions.Changed` sur le bus du jeu (NeoForge) : la foule s'y abonne pour recalculer ses zones de sécurité autour des vendeurs.

## Code

- Commun : `cite/editeur/` : `PnjEcarts` (données pures, JSON, fusion), `PnjPositions` (SavedData, fichiers, évènement `Changed`), `PnjEditeur` (serveur : mode, vérifications, déplacement), `PnjEditPayload` (`ENTRER`, `QUITTER`, `SAVE`, `RESET`, `UNDO_TO`), `PnjEditStatePayload` (réponse).
- `ShopkeeperEntity` : clé, place du plan et orientation verrouillée synchronisées au client ; `hurt` refusé pour un joueur en mode éditeur.
- Client : `client/cite/editeur/` : `PnjEditorKeys`, `PnjEditorMode` (état, touches, clics, molette, remise à zéro à la déconnexion), `PnjEditorHud`, `PnjGhostRenderer`, `PnjListScreen`.

## Tests

- JUnit : `./gradlew test --tests '*PnjPositionsTest'` (pas, JSON, fusion des 3 sources, clés orphelines, fichier livré valide).
- GameTest `PnjEditeurTests.deplacerTournerSauverRegenerer` : enregistrement suivi par l'entité, régénération (même place, même orientation, un seul PNJ), corps toujours tourné 300 ticks plus tard avec un joueur à côté, régénération sans les données du monde (le fichier du serveur suffit), annulation jusqu'à l'origine, refus d'un joueur ni opérateur ni Intendant, même en créatif, aucun dégât en mode éditeur. Le test redirige les fichiers vers des fichiers temporaires : il n'écrit jamais dans le dépôt.
- UiShot : `screen=pnj-editeur` (cibles `pnj-editeur-hud` et `pnj-editeur-liste`, données factices, 12 PNJ aux noms longs). Tailles conseillées : `sizes=1553x1011@2,1553x1011@3,1553x1011@4,1024x768@3`.
- En jeu, à la main : la sélection au clic, le fantôme, les poignées et le ressenti des touches (rien de tout ça n'est encore testé par un humain).
