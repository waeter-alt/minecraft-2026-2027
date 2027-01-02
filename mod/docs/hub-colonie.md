# Hub de la colonie (hôtel de ville) : checklist de couverture

Fenêtres d'origine : `core/client/gui/townhall/` (`WindowMainPage`, `WindowInfoPage`, `WindowCitizenPage`, `WindowStatsPage`, `WindowSettings`, `WindowPermissionsPage`, `WindowAlliancePage`). La nouvelle fenêtre est `client/hut/ColonyHubScreen`. `BOWindowMixin` l'ouvre à la place de `WindowMainPage`.

## Ce que l'hôtel de ville permet aujourd'hui

| # | Fonction | Origine | Dans le hub (v1) |
|---|---|---|---|
| 1 | Renommer la colonie | `RenommerScreen` | ✎ dans l'en-tête |
| 2 | Style de construction, textures, style des noms, couleur d'équipe, bannière | `WindowMainPage` | Outil « Apparence » : ouvre l'ancienne page |
| 3 | Mercenaires | `WindowTownHallMercenary` | **À décider** : payés en émeraudes, hors de notre économie. En attendant, on garde l'accès par « Apparence » |
| 4 | Carte de la colonie | `WindowColonyMap` | Outil « Carte », débloqué au niveau 2 : ouvre la carte du royaume sur la ville (`docs/carte-relief.md`). Au niveau 1, un message dit d'améliorer l'hôtel de ville |
| 5 | Patreon, changement de spécialisation (bouton vide) | `WindowMainPage` | **Retirés** : publicité et bouton mort |
| 6 | Ordres de travail des bâtisseurs (priorité, suppression) | `WindowInfoPage` | **Retiré** : nos chantiers sont payés et chronométrés, il n'y a plus de file de bâtisseurs |
| 7 | Liste des citoyens, rappeler un citoyen | `WindowCitizenPage` | Page Citoyens ; un clic ouvre la fiche citoyen (qui a déjà le bouton Rappeler de sa hutte) |
| 8 | Statistiques | `WindowStatsPage` | Outil « Statistiques » : ancienne page, à refaire en phase 3 |
| 9 | Réglages de la colonie | `WindowSettings` | Outil « Réglages » : ancienne page |
| 10 | Permissions et rangs | `WindowPermissionsPage` | Outil « Permissions » : ancienne page |
| 11 | Alliances et téléportation | `WindowAlliancePage` | Page Diplomatie |

## Style

La clarté d'abord : la même page parchemin que les huttes (menu à gauche, cartes, tuiles). Seul l'en-tête marque le siège de la colonie : un bandeau de cuir, des filets dorés, la bannière de la colonie, son nom en doré, et le niveau de l'hôtel de ville en médaillon de sa couleur (un clic ouvre l'hôtel de ville). Deux pistes ont été essayées puis écartées : le velours bleu et or (texte agrandi, contraste étrange) et le livre ouvert (moins clair).

## Ce que le hub ajoute

- **Vue d'ensemble** : l'état de la colonie en une ligne (vert, ambre ou rouge), puis la carte d'amélioration de l'hôtel de ville (sur trois colonnes, ou empilée quand c'est étroit), puis des tuiles : citoyens, bonheur moyen, doléances (ouvre les citoyens), Intendance (ce qu'elle réglerait), bâtiments, chantiers, mercenaires.
- **Bâtiments** : chaque bâtiment avec son icône, son niveau en couleurs et son état. Les problèmes sont en tête ; un clic ouvre sa fiche.
- **Citoyens** : chaque citoyen avec son visage, son métier et ses pastilles. Les problèmes sont en tête ; un clic ouvre sa fiche.
- **Intendance** (remplace « Demandes », 2026-11-04) :
  - Deux cartes : Doléances (soigner les malades, nourrir les affamés) et Fournitures des travailleurs (ce que personne dans la colonie ne fournit).
  - Chaque carte a un bouton « Tout régler » avec son prix en pièces et en Influence, et « Voir la liste » pour régler ligne par ligne.
  - Le prix est payé par le trésor de la colonie puis la bourse du joueur, plus l'Influence de la colonie (tout membre peut régler). C'est volontairement plus cher que de construire le bon bâtiment (`colony/IntendanceDesk`).
  - Le serveur envoie exactement les lignes qu'il réglera. L'achat automatique d'origine est désactivé par défaut.
- **Murailles** : onglet réservé, en préparation.
- **Diplomatie** : une carte par ville (bannière, nom, état), ce qui presse en tête : guerre, proposition reçue, ville à attaquer, autres, alliées, protégées.
  - Boutons selon l'état : Accepter / Refuser, S'allier et Attaquer, Rompre (deux clics), Voir la guerre. Sous une alliée : le contingent de l'Aide de clan et la route.
  - **Attaquer** (`client/hut/guerre/AttaquerScreen`) : troupes envoyées, « Si tu gagnes », « Si tu perds », et un seul bouton avec tout le prix (Influence, plus la route si elle manque). Ce qui manque est en rouge dans le bouton grisé. Après un pillage : gratuit, avec le temps qui reste.
  - **Marche et bataille** (`MarcheScreen`) : le même écran pour les deux camps, l'attaquante à gauche. À 0:00 le compte à rebours reste figé tant que le terrain se charge. « Se rendre » dit ce qu'on perd avant de confirmer ; contre la rivale du tuto, on ne perd rien.
  - La touche de la ville (G) ouvre directement la guerre quand il n'y en a qu'une ; le temps avant l'arrivée s'affiche sous la touche, au bord de l'écran.
  - Aucun chiffre n'est inventé ici : tout vient de `DiplomacySyncPayload` et de la config du serveur.
  - La bannière d'une ville que le client n'a jamais vue (trop loin) est blanche : la synchro ne la porte pas encore.
  - Captures : `screen=hub:diplomacy,war`, et les cibles `tuto-diplo-*`, `tuto-attaquer-valider`, `tuto-marche-*` de `screen=tuto`.
- **Colonne de gauche** : les pages en haut, les outils (Carte, Statistiques, Réglages, Permissions, Alliances, Apparence) en bas. Les outils passent en grille d'icônes quand la hauteur manque, puis la colonne défile à la molette.
- Depuis le hub, Échap dans une fiche revient au hub, et la fiche affiche « Colonie › » devant son titre.
