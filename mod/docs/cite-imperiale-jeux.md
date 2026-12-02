# Cité impériale : les jeux (casino n° 24, stand de tir n° 25)

Code : `fr.kodistan.interregne.cite.jeux` (logique et bâtiments), `client.cite.CasinoScreen` / `ArcheryScreen` (écrans). Branché par une ligne dans `CiteChantiers` et une dans `InterregneMod.registerPayloads`.

## Casino (vendeur `croupier`)
Clic droit sur le croupier : fenêtre à deux onglets. Tout est tiré et payé **côté serveur** (`CasinoService`) : la mise est prise par le Wallet, le gain rendu dans le même tour, l'écran ne fait que rejouer l'animation. Mises : 5, 25, 100, 500 Couronnes. Délai de 30 ticks entre deux parties, distance 6 blocs vérifiée.

- **Machine à sous** (`Slots`) : 3 rouleaux, trois symboles identiques paient ×5 (cerise), ×10 (pomme), ×18 (cloche), ×30 (épée), ×60 (couronne), ×25 (gemme) ; deux cerises ×2. Retour moyen 88,9 % ; **trois gemmes = gros lot** (environ 1 partie sur 1 950) : un objet unique en plus du ×25.
- **Roulette** (`Roulette`) : 37 cases, un pari par lancer : rouge/noir/pair/impair/1-18/19-36 (×2), douzaines (×3), numéro plein (×36). Retour 36/37 pour tous les paris (le zéro est à la maison).
- **Gros lots** : `data/interregne/casino/gros_lots.json`, rechargé par `/reload`. Objets uniques `arsenal:unique_*` et `jewelry:unique_*` avec un poids ; un objet absent du jeu est ignoré avec un avertissement, et si rien ne reste, `repli` est payé. Ajouter un lot = ajouter une ligne.
- Aucun mod de casino n'est ajouté au pack. Candidats NeoForge 1.21.1 repérés (à vérifier avant tout usage) : MineBET (machine à sous + roulette multijoueur, alpha), Jackpot, Renri's Slot, Cobblemon Casino. Nos jeux suffisent et sont branchés sur le Wallet.

## Stand de tir (vendeur `maitre_archer`)
Clic droit : fenêtre (bouton « Jouer » avec le prix dedans, équipement, tableau des 10 meilleurs). Partie : 25 Couronnes, 3 s de préparation puis 60 s, 4 cibles (`BlockDisplay` du bloc de kit `cible_tir`, taille ×2) qui glissent en travers de la piste à 27-30 blocs du `pas_de_tir`.

- Les cibles n'ont pas de hitbox : le jeu suit chaque flèche du joueur à chaque tick (segment précédent -> actuel) et la teste contre le plan de chaque cible (`ArcheryGame.judge`). Anneaux : 10 (mouche), 7, 5, 3 ; +1 point par touche déjà dans la série (plafond 5), une flèche qui rate casse la série. Quitter le pas de tir (4,5 blocs), mourir ou se déconnecter annule la partie sans score ni remboursement.
- Tableau : `ArcheryScores` (données du monde, meilleur score par joueur). **Prime de record** : 20 Couronnes par point d'avance sur l'ancien record (jamais plus, donc la somme totale possible est bornée par le score maximal). Le tableau s'affiche sur place : un `text_display` posé par la couche `pnj` (marqueur `tableau`) devant 3 × 3 blocs `tableau_scores`, réécrit au chargement et après chaque partie.
- **Contrat avec le chantier sud** : le stand occupe tout son terrain (45 × 20, dessiné dans un repère où la piste va vers +x ; si la parcelle est tournée il se dessine dans un lot tourné). Le bloc `pas_de_tir` (marqueur `counter`) est posé à 13 blocs du bord du pavillon, `facing` = direction du tir ; les cibles occupent les 4 plans x = pas + 27…30 et ±7 blocs en travers, le talus de foin est derrière. Ne rien construire dans cette zone.

## Blocs de kit ajoutés (`art/cite-kit`, régénérés par `gen_kit.py`)
`machine_a_sous`, `table_jeu`, `roue_roulette`, `lustre_dore`, `pas_de_tir`, `tableau_scores`. `gen_kit.py` réécrit toutes les `.bbmodel` (identifiants au hasard, fins de ligne) : ne committer que les nouveaux fichiers et `kit.json`/`fr_fr.json`/doc du kit.

## Tests
- JUnit `JeuxTest` : cotes, tableau de lots, géométrie des cibles, prime. `CiteStructuresTest` dessine les deux bâtiments (sur leur vraie parcelle et en échantillons, les deux orientations pour le casino).
- GameTests `JeuxTests` (8) : aucune Couronne créée ni perdue sur 400 parties, paiements de la table, gros lot donné une fois, refus (bourse courte, hors de portée, paris impossibles), partie de tir (frais, occupé, score, flèches d'autrui, prime, nettoyage), tableau.
- UiShot : `screen=casino`, `screen=tir`.

## Reste à vérifier en jeu (non fait ici)
Rendu des `BlockDisplay` qui glissent (interpolation côté client), position verticale du texte du tableau (`ArcheryBoard`, décalage à ajuster), jouer une vraie partie à l'arc, modèles des 6 blocs en main/au sol, skins des vendeurs (`croupier`, `maitre_archer` : skins par défaut pour l'instant), bâtiments sur le monde Cite_test.
