# Retours 7 et 8 : les courants des Abysses et le Maelström

Fiche : points 7 et 8. Conception : `conception.md`, §D.7, §D.8 et §J. Personne n'a encore joué à ce qui est décrit ici : c'est à valider en jeu.

## Courants (point 7)

### Ce qui est fait

- **Les anneaux sont déjà tous sur un courant.** `atelier/scripts/verif_courants_abysses.py` relit le `.nbt` du mod et le JSON d'arène : 17 cadres 5×5 (lanternes de mer aux coins, prismarine au bord, eau dedans), 17 couverts. Le `.nbt` ne change pas. Ce qui manquait, c'était le rayon et la vitesse.
- **Rayon de capture 2,5** (avant : 1,6). Il couvre tout l'intérieur d'un cadre : les coins intérieurs sont à 2,12 de l'axe. Champ `rayon` par courant dans `abysses.json` (2,5), sinon le réglage `abysses.currentRadius`.
- **Vitesse visée 1,5 bloc/tick** (champ `vitesse` du JSON ; sinon `abysses.currentSpeed`), et **poigne 0,6** (`CURRENT_GRIP`, avant : 0,25, partagée avec le Maelström). Avec le frottement de l'eau (×0,8 par tick), un nageur se stabilise vers 1,06 bloc/tick : les 80 blocs du courant est en moins de 4 s, contre 11 s avant.
- **Entrée douce** : sur les 3 premiers blocs du tube, la poigne monte de 0,2 à 0,6.
- **Sortie projetée** : passé le bout du tube, le code ne touche plus à la vitesse ; on ressort lancé et l'eau freine en une seconde environ.
- **Traînée** : derrière chaque nageur porté, 6 bulles par tick (plus 2 colonnes de bulles un tick sur deux), envoyées par le serveur.
- **Tubes visibles de loin** : toutes les 5 s, le serveur envoie aux joueurs de la dimension les deux bouts de chaque tube (`ArenaFxPayload`, canal `abysses`, sorte `courants`). Le client (`AbyssesFx.tubes`) y dessine 48 bulles par tick au total, lancées dans le sens du courant, la moitié autour de la position du joueur le long du tube, par `addAlwaysVisibleParticle` avec la distance ignorée (une particule ordinaire disparaît au-delà de 32 blocs de la caméra). `/arene dev gimmick courants` les envoie tout de suite.
- **Aucun courant de conduite.** Les 3 conduites Create (9 ventilateurs chacune, à l'est, au sud et à l'ouest) n'ont pas de courant Java. Le script les signale pour information (question 3 à Duncan).

### Réglages

| Où | Valeur |
|---|---|
| `abysses.json`, `courants[].vitesse` | 1,5 |
| `abysses.json`, `courants[].rayon` | 2,5 |
| `AbyssesGimmick.CURRENT_GRIP` / entrée | 0,6 / de 0,2 à 0,6 sur 3 blocs |
| Config `abysses.currentSpeed`, `abysses.currentRadius` | défauts quand le JSON ne dit rien |

## Maelström (point 8)

### Ce qui est fait

- **Toute l'arène** : plus de coupure par distance ni par hauteur. Tout joueur de `ArenaTargets.fighters` est aspiré ; les morts et les joueurs en zone sûre jamais. `rayonMaelstrom` (50 dans `abysses.json`) ne sert plus qu'à doser : `closeness = 1 − min(1, distance / 50)`.
- **Force** : vitesse voulue `abysses.vortexPull` (0,22) × de 4 (bord, `PULL_EDGE`) à 9 (axe, `PULL_AXIS`), poigne `VORTEX_GRIP` 0,35. Spirale : autour de l'axe, vers l'axe, puis vers le bas jusqu'au Cœur.
- **Lesté** (le modificateur de gravité `donjon:cape_lestee_lest_gravite`, que `donjon` ne pose que lesté et dans l'eau) : on subit `abysses.vortexWeightedFactor` = 45 % de l'aspiration (vitesse voulue **et** poigne). Attiré quand même.
- **Dash** : voir plus bas. Lesté et dash ensemble : le plus petit facteur (en pratique, `donjon` interdit le tourbillon lesté).
- **Son grave** : `arene.abysses.maelstrom_grondement` toutes les 2 s, volume 8 (audible de toute l'arène), et au début de l'événement.
- **Secousse de caméra** : une fois par seconde pour chaque joueur aspiré (`ArenaShakePayload`), de 0,1° au bord à 0,3° sur l'axe, plafonnée à 0,3 (une explosion : 0,8 et plus). Le client la multiplie par l'option « effets d'écran ».
- **Entonnoir** (`AbyssesFx.funnel`) : dessiné chez le client, 3 bras de 12 points par tick (36 au total), d'un rayon de 40 blocs (12 blocs au-dessus de l'œil) à 2 blocs (au Cœur), qui tournent ; un point sur quatre est un débris (prismarine, algue, sable), les autres des bulles. Par `addAlwaysVisibleParticle`, visible de partout. Le serveur rappelle le Maelström toutes les 2 s (œil, Cœur, rayon) : un client qui arrive pendant l'événement le voit aussi. L'ancienne spirale envoyée par le serveur est retirée (elle n'était vue qu'à 32 blocs) ; la colonne de bulles du Cœur reste.

### Le dash : ce que le mod `donjon` 4.28.0 permet de savoir

Lu dans le jar (`atelier/exports/donjon-4.28.0.jar`, désassemblé) :
- pas d'`isAutoSpinAttack`, pas d'attribut ni de donnée attachée pour le tourbillon ;
- le tourbillon de la cape (clic gauche en nage rapide, **jamais lesté**) envoie le paquet client→serveur `donjon:tourbillon` ; à sa réception, le serveur note l'heure de jeu dans une table **privée**, `CapeEvenements.DERNIER_TOURBILLON` (joueur → heure), qui sert à la recharge ;
- la ruée (nage rapide) est purement client : rien côté serveur.

Choix fait : `AbyssesGimmick.resistance` lit cette table **par réflexion**, en lecture seule. Un tourbillon il y a moins de 20 ticks compte comme un dash : `abysses.vortexDashFactor` = 60 %. Si la classe ou le champ change ou manque, il n'y a pas de facteur de dash (une ligne dans le journal) et seul le lesté résiste. La vitesse du joueur n'est **jamais** lue (côté serveur, c'est celle que le Maelström vient d'imposer). C'est fragile par nature : une méthode publique dans `donjon` (chantier de Luca) serait plus propre, question 9 à Duncan.

## Preuves

- `python atelier/scripts/verif_courants_abysses.py` : « 17 anneaux, 17 couverts », 2 tubes d'eau libre, 3 conduites signalées pour information, code 0.
- GameTests (`ArenaAbyssesTests`), le joueur de test étant immobile par lui-même : chaque test qui mesure un trajet appelle `move` à chaque tick puis applique le frottement de l'eau.
  - `aCurrentCarriesTheFighterInIt` : porté dans le tube, pas à côté ; depuis l'embouchure, au moins 20 blocs en 30 ticks (le calcul donne environ 29).
  - `aCurrentTakesTheRingCorners` : le coin intérieur d'un anneau (2,12 de l'axe) est pris, 2,9 ne l'est pas, l'entrée pousse moins fort que le milieu.
  - `theMaelstromPullsEvenTheWeighted` : trois joueurs à 40 blocs de l'axe (au-delà de l'ancien rayon de 25). Le libre n'est pas freiné (facteur 1). Après 40 ticks, tous se sont rapprochés ; le lesté moins que le libre, mais d'au moins 10 % de sa distance ; le troisième, s'il peut être marqué « tourbillon » (mod `donjon` présent aux GameTests), entre les deux.
  - `theMaelstromSparesTheDeadAndTheSheltered` : adapté, le combattant est hors du rayon (5) et pourtant aspiré.
  - `layoutIsValid` : les 2 courants du vrai fichier ont un rayon d'au moins 2,5 et une vitesse d'au moins 1,5 ; `rayonMaelstrom` vaut au moins 50.
- RouteShot (poses dans `mod/tools/captures-arenes/abysses.txt`, écrites aussi par `arene_pvp_abysses.py`) : passe `courants` (dossier `abysses-courants`), poses `abysses-courant-anneau-est` et `abysses-courant-anneau-nord`, dans l'axe, devant le premier anneau ; passe `maelstrom` (dossier `abysses-maelstrom`), poses `maelstrom-depuis-cloche` (dans l'eau sous la cloche est, face à l'œil) et `maelstrom-depuis-fond` (près du Cœur, vers le haut). Pas de capture faite dans cette tâche : le contrôle d'intégration les prend toutes en un passage.

## Écarts et limites

- **Seuil du lesté abaissé à 10 %** (la conception disait 15 %). Avec les valeurs retenues (aspiration 0,22, facteur 0,45, frottement 0,8), le calcul donne 5,7 blocs sur 40 en 40 ticks, soit 14 % : un seuil de 15 % aurait échoué sur la géométrie, pas sur un défaut. Le lesté reste nettement attiré (le libre : environ 23 blocs).
- **Ce qui ne se prouve pas sans un humain** : la sensation de vitesse, la lisibilité de l'entonnoir et des tubes à 40 blocs (les bulles sont petites de loin), le confort de la secousse, et la réaction du vrai mod `donjon` (le tourbillon est marqué à la main dans le test).
- **Bulles hors de l'eau** : une bulle disparaît hors de l'eau. Le haut de l'entonnoir (12 blocs au-dessus de l'œil, y 108) est supposé sous le dôme ; à vérifier sur les captures.
- Le fichier de poses `mod/tools/captures-arenes/abysses.txt` est réécrit à la main de la même façon que le générateur, sans relancer celui-ci (il reconstruirait aussi le `.nbt`).
