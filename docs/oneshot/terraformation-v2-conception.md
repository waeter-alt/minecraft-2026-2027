# Terraformation v2 — conception (révisée après critique)

Chantier `terraformation-v2`, branche `feature/terraformation-v2` (partie de `jouer` 545d8ab3). Référence : `.claude/oneshot/terraformation-v2/fiche.md`. Écrit après lecture du code v1 (`terrain/`, `client/build/`), des quatre captures de Duncan, des documents de la v1, du bytecode de Structurize 1.0.793 et de `etude-brush.md`. Révisé après deux critiques (30 points, tous relus contre le code : voir la section 7). Aucune tâche lourde lancée : tout ce qui est dit du rendu en jeu est déduit du code et reste à confirmer par la première capture de la tâche concernée.

`J/` = `mod/src/main/java/fr/kodistan/interregne/`, `T/` = `mod/src/test/java/fr/kodistan/interregne/`.

## 0. À lire d'abord : points qui ne tiennent pas tels quels

Aucun critère de la fiche n'est impossible. Les points suivants demandent un choix ou une réserve ; le choix sobre est pris et noté « à confirmer ».

1. **Molette.** La fiche veut « taille à la molette ». Dans la vue aérienne la molette zoome déjà. L'étude (`etude-brush.md`, point 5) dit : taille à la molette **avec modificateur**, sans voler le zoom. Choix : molette seule = zoom, comme partout ailleurs (la barre d'aide reste vraie) ; **Ctrl + molette = taille** ; flèches haut / bas et pavé numérique « + » / « − » = taille aussi. À confirmer.
2. **Clic droit.** La fiche veut « clic droit creuse ». Le clic droit de la vue aérienne rouvre aujourd'hui le catalogue. Choix : dans l'outil, le clic droit ne rouvre plus le catalogue (Échap et un bouton de la carte le font) ; il creuse en mode Élever / Creuser et ne fait rien dans les deux autres modes. À confirmer.
3. **Tuto.** La fiche dit « étape juste avant les chemins ». Le code de `jouer` a l'étape déjà écrite, mais **après** les chemins (`Parcours.java` l. 188-193). On suit la fiche : déplacement et réécriture des conseils, pas une création.
4. **Annulation exacte.** « Rend exactement les blocs d'avant » est tenu, arbres, plantes hautes et nids d'abeilles compris, tant que rien n'a changé sur ces colonnes entre-temps. Sinon l'annulation est **partielle, par colonne entière** (2.5) : une colonne touchée depuis, bâtie depuis ou devenue intouchable est gardée telle quelle, les autres sont rendues. La v1 refusait toute l'annulation dans ce cas. À confirmer.
5. **Shader.** Les captures de Duncan sont prises sous le shader Solas ; le client de test a les shaders coupés. Les preuves par défaut seront sans shader ; une capture de C1 (T6) et une de A3 (T8) sont tentées shaders allumés, sinon le rapport dit « non vu sous Solas ».
6. **Pentes douces et pose sans refus.** Une pente d'un bloc pour 2,5 colonnes sur 24 blocs de dénivelé demande environ 24 colonnes de talus de chaque côté : un bâtiment de 20 × 20 posé là remodèle un carré d'environ 70 × 70, arbres abattus compris. C'est la conséquence directe de B2 + D1 ; la largeur maximale est une valeur réservée à Duncan (recommandation : 24).
7. **Échéance.** Le chemin critique reste long (cinq tâches en série avant les joueurs). L'ordre de repli est écrit en 4.3.

### 0.1 Ce que l'étude apporte (`etude-brush.md`, « Ce qu'on garde », point par point)

| n° | étude | décision |
|---|---|---|
| 1 | annulation par glisser, 20 pas, plantes, eau, blocs accrochés compris | **gardé** : le journal prend toute écriture (plante entière, eau peu profonde comblée, entité de bloc) ; un bloc posé par un joueur n'est jamais touché |
| 2 | cases surlignées, hauteur d'arrivée, +N / −N, cases bloquées en rouge | **gardé** sauf +N / −N par colonne (trop chargé) : colonnes teintées, anneau de hauteur, **colonnes bloquées en rouge léger** (au lieu de « pas de teinte ») |
| 3 | Aplanir : hauteur du premier clic, **affichée en chiffre** ; clic droit = pipette | chiffre **gardé** (ligne d'état de la carte : « Hauteur visée : 71 ») ; pipette **écartée** (un réglage de plus, et la hauteur devrait être gardée par le serveur) : notée pour après |
| 4 | quatre modes dont « pente » en deux points | **écarté** : la fiche fixe trois modes ; noté pour après |
| 5 | taille de 1 à 15, molette avec modificateur | modificateur **gardé** (0.1) ; bornes 3 à 21 de la fiche gardées (valeur réservée à Duncan) |
| 6 | maintien = cadence fixe, clic bref = exactement 1 bloc | **gardé** (2.4) |
| 7 | force en trois crans | **écarté** : la fiche veut très peu de réglages, la force est automatique |
| 8 | bord « doux » ou « net » | **écarté** : toujours doux, A5 interdit la falaise créée |
| 9 | lissage en entiers, raccord hors disque, stable au 2e passage | **gardé** : test « lisser répété converge, jamais d'oscillation » |
| 10 | calque de constructibilité, « montrer la pente avant la pose » (leçon Manor Lords, qui **refuse** bien pour la pente : la synthèse de la fiche se trompait) | le refus de pente disparaît, donc il ne reste qu'à montrer ce qui bloque encore : les colonnes fautives d'un refus restant (eau profonde, lave, faille) sont teintées en rouge dans l'aperçu de pose (T6) |
| 11 | son bref, hauteur selon l'altitude, poussière | **gardé** (hauteur du son selon l'altitude du sol, pas au hasard) |
| 12 | coût et terre affichés | **écarté** : l'outil est gratuit (déjà décidé) |

## 1. Causes trouvées

### 1.1 Screen 2, la « vieille terre » (B1)

Trois causes plausibles, la première est la plus probable.

1. **Le sol du plan est fait de blocs de substitution, que Structurize remplace par de la terre.** La couche de sol des plans MineColonies est presque entièrement en `structurize:blocksolidsubstitution` (hôtel de ville Acacia, celui de la capture : 470 cases sur 486). Notre `colony/InstantBuildHandler` étend `CreativeStructureHandler` en pose « fancy » : pour ces cases, `StructurePlacer` appelle `getSolidBlockForPos`, qui appelle `BlockUtils.getSubstitutionBlockAtWorld`. Cette fonction rend le bloc que la génération du monde avait mis **à cette position exacte** : de l'herbe seulement si le plateau P tombe pile sur la surface d'origine, de la terre ou de la pierre si P est dessous (déblai), et `DIRT` par défaut si P est au-dessus (remblai). Ce bloc est posé par-dessus la peau d'herbe que `Terrassier` vient de mettre. Indice dans la capture (corrigé après critique) : la plaque brune a des **bords droits, parallèles au bâtiment**, en creux d'un bloc : c'est la couche de sol rectangulaire du plan, pas une courbe de niveau.
   À confirmer avant de corriger (tâche T5) par un GameTest : plan à couche de substitution posé sur un déblai de 2 blocs, lire **quel bloc exact** est en surface (terre, terre stérile ou terre racinaire) : de la terre stérile ou racinaire voudrait dire un bloc nommé par le plan lui-même, que la fiche demande de garder ; le rapport le dirait alors.
2. **`Terrassier.filtre` recopie telle quelle toute peau du tag `DIRT`** : terre nue (sous un tronc, sous un surplomb), terre stérile, terre racinaire, podzol. Et met `STONE` pour toute peau non listée.
3. **Souches.** Un arbre abattu laisse son bloc de terre à nu.

### 1.2 Screen 1, le bâtiment « sous le sol » (C1)

Structurize dessine le fantôme translucide à `AFTER_TRANSLUCENT_BLOCKS` (ou `AFTER_BLOCK_ENTITIES`). Trois défauts s'additionnent :

1. `BuildMode.onRender` pose un voile sur **toute** l'emprise à `P + 1,03`. Tout ce que le plan a à ce niveau ou dessous passe sous ce plan vert.
2. `SolApercu` dessine le déblai « à travers le sol » **dans la couleur du fantôme** sous la boîte du bâtiment. Le fantôme translucide est mélangé par-dessus : la tache verte se voit à travers le toit.
3. Le vrai terrain en amont, plus haut que P, reste affiché et cache le bas du fantôme.

À confirmer par trois captures du même angle, chaque couche coupée tour à tour (propriété système de dev, tâche T6), avant d'écrire la correction.

### 1.3 Screen 3, plateforme carrée et gradins

`Sol.plan` : plateforme = `emprise.distance ≤ 1` (rectangle), talus de `MARGE = 9` colonnes à 0,72 bloc par colonne, compté sur un rectangle à coins arrondis de rayon 3 : lignes de niveau parallèles au bâtiment, d'où les gradins droits. Au-delà de 6 blocs de relief, le reste part dans un mur de pavé (`Nature.SOUTENEMENT`).

### 1.4 Screen 7, le refus

`Sol.plan` l. 250 (`denivele > murMax`) et l. 439 (`marche > murMax`), `murMax = 10`. Relayé côté serveur par `SolAuto.refus` (`SurvivalHandlerMixin` l. 194) et côté client par `PlacementCheck`.

### 1.5 Flèche (C2)

`BuildMode.doorArrow` : 3 blocs de long, tige de 0,44 bloc, vert sur voile vert, taille fixe quel que soit le zoom (caméra de 10 à 110 blocs). Rien si le plan n'a pas de porte trouvée.

## 2. Architecture

Principe gardé : un noyau pur (aucune classe Minecraft) partagé par le client et le serveur ; le serveur fait autorité.

```
terrain/Sol         (pur)   plan du sol sous un bâtiment                  refondu
terrain/Brosse      (pur)   forme du pinceau, état d'un geste, une passe  nouveau, remplace Pinceau
terrain/Peau        (pur)   quelle surface poser                          nouveau
terrain/Terrassier          écrit dans le monde                           peau, dessous, plantes, escarpement, journal, étalement
terrain/Terraformation      outil côté serveur                            réécrit : passes, historique par joueur
terrain/Terra*Payload       réseau                                        remplacés
client/build/TerraTool      outil côté client                             réécrit : geste tenu, contour
client/build/SolApercu      aperçu du sol sous le fantôme                 voile hors emprise, fosse
client/build/FaceAvant      face avant du bâtiment                        nouveau
```

**Règle de transition (réponse au point bloquant de compilation).** Les tâches tournent en même temps dans le même worktree et chacune doit compiler seule. Donc : une ancienne API reste en place jusqu'à la tâche qui migre son **dernier** appelant, et c'est cette tâche qui la supprime. Concrètement :

| ancienne API | gardée par | supprimée par |
|---|---|---|
| `Sol.Nature.SOUTENEMENT` | le nom **reste** (renommage en `ESCARPEMENT` écarté : cosmétique, il cassait quatre fichiers de trois tâches) ; son commentaire dit « escarpement » | personne |
| `Sol.MARGE` (= 9), `Sol.Reglages.config()`, `Reglages.DEFAUT`, signatures de `Sol.plan`, `Sol.Carte`, `Colonne`, `Cible`, `Emprise`, `SondeSol.lire`, `RegleSol.intouchable` | T1 | `Sol.MARGE` par T9, le reste ne disparaît pas |
| anciennes clés de config du sol (`talusMax`, `murMax`, `eauPourCent`, `remblaiMax`) | T1 | T9 |
| signatures publiques de `Terrassier` (`appliquer`, `abattre`, `relever`, `blocs`, `filtre`, `Travail`) | T2 | personne (`WallBlocks` appelle `filtre`) |
| `Pinceau`, `PinceauTest`, `TerraPayload`, `TerraAnnulerPayload` (fichiers), constantes `Terraformation.RIEN` et `HORS_VILLE`, accesseurs de `ClientTerra` lus par `TerraTool` | T4 (qui cesse seulement de les utiliser et de les enregistrer) | T8 |
| `TerraTool.zones()`, `blocs()` lus par `Contenu.java` | — | T7 retire les lectures, T8 les méthodes |
| anciennes clés du pinceau (`pinceauPetit/Moyen/Grand`, `limite`) | T1 | T10 |

Un agent dont la compilation casse dans un fichier qui n'est pas le sien n'y touche pas : il attend une minute et relance (un autre agent est en train d'écrire).

### 2.1 `terrain/Peau` (pur) — tâche T2

Changement après critique : `Sol.Colonne` **ne gagne pas** de champ `peau`. La peau ne sert qu'à l'écriture, que seul le serveur fait : `Terrassier` la lit lui-même dans le monde. `Sol` et `SondeSol` n'en ont pas besoin, ce qui laisse T1 et T2 travailler en même temps.

Codes : `HERBE`, `SABLE`, `SABLE_ROUGE`, `NEIGE`, `ROCHE`, `GRAVIER`, `TERRE_CUITE`, `MYCELIUM`, `PODZOL`, `TERRE` (terre nue, stérile, racinaire, boue), `AUTRE`. `Terrassier` traduit bloc ↔ code.

`Peau.choisir(peau de la colonne, peaux du voisinage)` :
- une peau « vivante » (herbe, sable, neige, mycélium, podzol, terre cuite) est gardée ;
- `TERRE`, `AUTRE`, `GRAVIER` et `ROCHE` prennent la peau vivante majoritaire des colonnes voisines (rayon 4) ; s'il n'y en a aucune, `HERBE` ;
- exception : si plus de la moitié du voisinage est `ROCHE` (flanc de montagne nu), la roche reste la peau du lieu.

### 2.2 `terrain/Sol` refondu (retours 2, 3, 6) — tâche T1

Ce qui change dans `Sol.plan`, le reste (drapeaux, digues, rives, hauteur conseillée par médiane et aimant) est gardé.

- **Plus de refus pour le relief** : les deux `refus("Terrain trop raide…")` disparaissent.
- **Plateforme au contour organique.** La zone mise à P = l'emprise (plate, le bâtiment en a besoin) plus un tablier irrégulier : colonnes dont la distance arrondie à l'emprise est ≤ `1 + 2 × bruit(x, z)` (1 à 3 colonnes), `Bruit.lisse` de pas 6.
- **Talus.** Distance `d` comptée sur un rectangle arrondi de rayon `min(8, demi petit côté)` : en s'éloignant, les lignes de niveau deviennent des ovales. Écart permis : `e(d) = floor(k × (d − tablier) + bruit)`, bruit à deux octaves (pas 16 et pas 5) dont l'amplitude est réglée sur `1 − k` pour que deux colonnes voisines ne diffèrent jamais de plus d'un bloc. Une colonne n'est touchée que si son sol sort de `[P − e, P + e]` : le relief déjà doux reste intact.
- **Marge et pente, calculées sur le relief de la marge et pas de l'emprise** (corrigé après critique : un replat au pied d'une falaise avait « besoin = 0 »). Une colonne libre est « au repos » si `|sol − P| ≤ e(d)`. La marge grandit par paliers de 6 (6, 12, 18, `MARGE_MAX = 24`) : on prend le plus petit palier dont **l'anneau extérieur** (ses deux dernières colonnes) est au repos à 95 % avec `k = 0,4`. Si aucun palier ne suffit : marge = 24 et `k = clamp(q95 de |sol − P| / (d − tablier) sur l'anneau extérieur, 0,4, 1,0)`. La lecture de la carte suit les mêmes paliers (on ne lit le palier suivant que si le précédent ne suffit pas) : une pose sur du plat ne lit que l'emprise + 7. Client et serveur partent des mêmes colonnes, donc trouvent la même marge.
- **Ce qui dépasse encore au bord extérieur** (les 5 % hors q95, ou `k` plafonné à 1,0, soit plus d'environ 22 blocs d'écart à 24 colonnes) : ces colonnes sont **laissées** (`laisse`, règle v1 gardée) et le talus se termine contre elles en escarpement habillé. Une falaise hors d'atteinte reste une falaise ; elle n'est ni refusée ni rabotée à moitié. Le seuil de `laisse` côté remblai (un ravin ou un puits qu'on ne comble pas dans la marge) perd `talusMax` et prend la clé `ravinProfondeur` (12, à confirmer).
- **Escarpement à la place du mur** (nature `SOUTENEMENT`, nom gardé). Il n'apparaît que là où le talus est coupé : colonne intouchable (bâtiment voisin, bord de ville), **colonne `BATI`** (chemin, mur, bloc de joueur : ajouté après critique), eau, colonne laissée, colonne inconnue. **Aucun mur droit en pavé.** Une marche de 2 blocs ou plus à cet endroit est habillée par `Terrassier` d'un mélange par bruit de position (pierre, andésite, pavé moussu, terre stérile, et de l'herbe sur toute case dont le dessus est à l'air), et son pied est décalé de 0 à 2 colonnes par le bruit pour ne pas dessiner une ligne. Pourquoi il en reste : on ne peut écrire ni chez le voisin, ni hors de la ville, ni sous un chemin.
- **Idempotence** (règle changée après critique : « plateforme déjà à P → pas de talus » était fragile et sautait le talus d'un replat naturel). `Sol.plan` reçoit un mode. `POSE` (première pose) : plateforme + talus. `ENTRETIEN` (amélioration, reconstruction : un bâtiment existe déjà à cet endroit) : seules les colonnes libres de l'emprise et du tablier qui ne sont plus à P y sont remises ; **le talus n'est jamais recalculé**. Les colonnes `BATI` et fixes sont ignorées dans les deux modes. `SolAuto` choisit le mode (bâtiment de niveau ≥ 1 à cette position). Rejouer `POSE` sur son propre résultat doit aussi rendre `blocs == 0` (test), mais plus rien n'en dépend en jeu.
- **Carte partielle** (client seulement : le serveur charge les chunks). Si une colonne de la marge utile est `INCONNU`, le plan le dit (`partiel`) ; `SolApercu` ne dessine pas d'escarpement contre une colonne inconnue et la plaque dit « au moins N blocs ». Dans l'emprise + 6, l'attente orange « Terrain non chargé » reste.
- **Refus qui restent** (D1), tous à confirmer :

| refus | seuil v1 | seuil v2 | pourquoi il reste |
|---|---|---|---|
| chevauche un autre bâtiment (`PlacementOverlap`) | inchangé | inchangé | deux bâtiments ne peuvent pas occuper la même case |
| hors de la ville, déborde de la ville | inchangé | inchangé | règle du jeu, pas du terrain |
| trop d'eau | 33 % de l'emprise en eau | 50 % de l'emprise en eau de plus de 2 blocs de fond ; l'eau peu profonde est comblée | pilotis et bâtiments sur l'eau sont hors périmètre |
| lave sous le bâtiment | inchangé | inchangé | rare, et dangereux à combler |
| faille | 5 % des colonnes à plus de 16 sous P | 25 % des colonnes à plus de 32 sous P | île flottante ou gouffre : pas de sol à aller chercher |
| hauteur trop loin de la conseillée | ±2 | ±2 | garde-fou contre un paquet trafiqué, jamais vu par un joueur normal |
| unique, quota, niveau d'hôtel de ville | inchangé | inchangé | hors périmètre |

  « Terrain non chargé » reste une attente (orange), pas un refus.

### 2.3 `terrain/Terrassier` (T2), puis `SolAuto`, `InstantBuildHandler` (T5)

`Terrassier` (T2), signatures publiques gardées :
- `filtre()` passe par `Peau`. Habillage d'escarpement à la place du parement.
- **Dessous en déblai aussi** (critique : `sous()` ne servait qu'en remblai). Sous la peau posée, les 3 blocs passent en `sous(peau)` quand ils sont naturels, en déblai comme en remblai, et sont journalisés.
- **Plante entière.** Au-dessus d'une colonne modifiée, tout ce qui est dégageable est retiré jusqu'en haut de la plante (bambou, canne, cactus, lianes : 16 blocs au plus), plus seulement 2 cases.
- **Souches** : l'abattage pose la peau du lieu sur le bloc de terre laissé sous le tronc s'il est à l'air.
- **Journal d'écriture** : écrivain optionnel `(pos, avant, après, entité de bloc d'avant ou null)` ; tout y passe, bûches, feuilles, plantes et dessous compris. Le sol automatique et le territoire passent `null`.
- **Abattage compté et étalable** : l'abattage d'un arbre devient un travail qu'on avance de N blocs et qui rend le nombre de blocs écrits. `TerritoireLisse` remplace son `COUT_ARBRE = 100` forfaitaire par ce vrai compte.
- **`Travail` paresseux** : le constructeur ne calcule plus toutes les colonnes ni n'abat tous les arbres dans le tick ; `avancer(max)` calcule, abat et écrit au fil des ticks, le tout compté dans `max`.
- **Colonnes occupées** : `Terrassier.occupe(level, x, z)` dit si une colonne appartient à un `Travail` en cours (registre tenu par `Travail`). La brush et l'annulation les traitent comme intouchables.
- `TerritoireLisse` : algorithme non réécrit (il ne crée déjà aucune marche). Il gagne la peau, les souches et le vrai compte par `Terrassier`. `MARGE_BATI` passe de 10 à `MARGE_MAX + 1` pour ne pas écrire la bande du talus des bâtiments. Sa forme est **mesurée** AVANT et APRÈS (T0, T9), plus seulement supposée.

Pose (T5) :
- **Correction de B1** : `InstantBuildHandler.getSolidBlockForPos(pos, virtuel)` redéfini : si le bloc du monde à `pos` est déjà un sol naturel plein, il est gardé (la peau et le dessous que `Terrassier` vient de poser) ; sinon la peau du lieu si la case du dessus est de l'air dans le plan, de la terre sinon. Les blocs que le plan nomme lui-même ne passent pas par là et restent ceux du plan.
- `SolAuto.etudier` lit par paliers (2.2) et choisit le mode. `SolAuto.refus` ne rend plus que les refus du tableau. **Une seule lecture par pose** : l'étude faite pour le refus (`SurvivalHandlerMixin`) est gardée quelques ticks et reprise par `ConstructionSite.preparerSol` (même position, même plan, même rotation). Le temps du tick de pose (lecture + création du `Travail`) est mesuré sur « creux 24 » boisé et écrit dans le journal.
- `PlacementOverlap` l. 174 : portée des voisins portée à `MARGE_MAX`.

### 2.4 `terrain/Brosse` (pur, remplace `Pinceau`) — tâche T3

- **Forme.** `poids(cx, cz, x, z, diametre)` dans [0, 1] : disque de diamètre impair 3 à 21, rayon déformé de ±12 % par un bruit ancré sur les coordonnées du monde (le bord ne tremble pas quand le pinceau glisse), puis dégradé `smoothstep` sur le dernier tiers du rayon. Diamètre 3 : pas de bruit.
- **État d'un geste** (`Brosse.Geste`, pur) : mode, hauteur visée H (Aplanir), **sa propre carte des hauteurs** (une colonne est lue une fois, à son entrée dans la zone, puis tenue à jour par les écritures du geste : la carte grandit à la demande, elle n'est jamais relue), et par colonne touchée `s0` (sol au début du geste), `wMax`, `acc`.
- **Une passe** rend les colonnes à changer maintenant (`Sol.Cible`) et les colonnes bloquées :
  - *Aplanir* : cible = `s0 + round((H − s0) × f(wMax))`, f = 1 dans le cœur, dégradé au bord. Repasser au même endroit ne change rien. 2 blocs par passe au plus.
  - *Élever / Creuser* : `acc += force × poids`, un bloc bouge chaque fois que `|acc| ≥ 1`. Force 1 à la première passe (un clic bref = exactement un bloc au centre), 0,25 ensuite : environ 1,2 bloc par seconde au centre.
  - *Lisser* : moyenne pondérée 3 × 3, dosée par le poids, un bloc par passe au plus ; converge.
  - Toutes : cible bornée à `origine ± limite` (A7), colonnes intouchables, bâties, occupées, de lave, d'eau de plus de 2 blocs laissées ; jamais sous une eau voisine plus haute.
- **Aucune marche créée** (A5), règles réécrites après critique (elles se contredisaient) :
  1. *Talus du geste* : autour des colonnes changées, les voisines sont ramenées à un bloc d'écart, de proche en proche, **jusqu'à 12 colonnes hors du masque** (= la limite verticale, et non plus 6 : un petit pinceau tenu fait une colline, pas une tour, et peut atteindre la limite).
  2. *Filet* : il agit sur **les changements de la passe en cours**, jamais sur le passé. Un changement qui créerait un écart de plus de `max(1, écart d'avant)` avec une voisine est retiré de la passe : la colonne garde sa valeur **d'avant la passe**. Une colonne ne recule donc jamais pendant un geste.
  3. Quand la limite ou le filet bloque une colonne, son `acc` est remis à 0 (rien ne s'accumule en cachette) et elle est rendue comme **bloquée**.
  - Propriétés testées en JUnit sur 200 terrains tirés d'une graine : aucune marche créée de plus d'un bloc ; aucune colonne ne recule entre deux passes d'un geste.
- **Aperçu** : `Brosse.apercu(carte, …)` simule la prochaine passe et rend le masque **et la frange de talus** qu'elle toucherait : c'est ce que le contour dessine (A3 : colonnes réellement touchées).
- **Limite verticale** : `±12` par rapport au sol d'origine (`Faconnage.origine` côté serveur). Recommandation de la fiche, à confirmer.

### 2.5 Réseau et serveur (`terrain/Terraformation`) — tâche T4

Paquets (enregistrés dans `J/routes/RoutesNetwork.java`, l. 12-14) :
- `TerraPassePayload(ville, geste, debut, mode, diametre, bouton, lisser, x, z)` client → serveur.
- `TerraFinPayload(geste)` client → serveur. Sans lui, un geste se ferme seul après 10 ticks sans passe.
- `TerraHistoirePayload(ville, sens)` client → serveur : annuler ou rétablir.
- `TerraEtatPayload(annulables, retablissables, bloque, occupe, gardees)` serveur → ce joueur : compteurs des boutons ; `bloque` = la dernière passe n'a rien pu changer (limite ou filet) ; `occupe` = une annulation est en cours ; `gardees` = colonnes non rendues par la dernière annulation.

Serveur :
- **Session par joueur** : geste en cours (`Brosse.Geste` + journal), pile d'annulation (32 gestes) et pile de rétablissement. Gardées tant que le joueur est connecté, même outil fermé.
- **Journal compact** : clé `long`, états par indice de palette, tableaux primitifs ; l'entité de bloc (nid d'abeilles) gardée à part. Groupé **par colonne**, un arbre abattu est rattaché à la colonne de son pied. Plafonds : 600 000 positions par joueur, 3 000 000 pour le serveur ; au-delà les gestes les plus vieux tombent (ceux du joueur d'abord, puis les plus vieux du serveur). Les compteurs des boutons disent toujours ce qui est vraiment annulable. Un GameTest fait 20 gros gestes (pinceau 21, en forêt) et vérifie que les 20 restent annulables.
- **Chaque passe est revalidée** (A6) : droit `PLACE_BLOCKS`, ville existante, dimension du joueur, centre dans la ville et à `PORTEE`, mode et diamètre dans les bornes. H d'Aplanir est lue par le serveur à la première passe. **Boîtes des bâtiments calculées une fois par geste** (et une fois par annulation), pas à chaque passe : `PlacementOverlap.existingBox` relit un plan sans cache.
- **File et interpolation** (critique « trait à trous ») : les passes reçues sont mises en file par joueur (8 au plus), jamais jetées ; au-delà, les passes immobiles sont fondues en une. Entre deux passes d'un même geste distantes de plus d'un demi-diamètre, le serveur insère des centres intermédiaires (6 au plus). Une passe `debut = false` pour un geste fermé ou inconnu est ignorée : elle ne rouvre rien.
- **Budget par tick, global** (chiffres refaits après critique : la plus grosse passe couvre le masque 21 + la frange, jusqu'à 45 × 45 colonnes, pas 350) : **400 colonnes lues** (seules les colonnes qui entrent dans la carte du geste sont lues : toute la zone à la première passe, une bande ensuite), **2 000 blocs écrits, arbres compris** (abattage avancé par le même compteur). Ce qui dépasse attend le tick suivant, à tour de rôle entre joueurs. Conséquence assumée : la première passe du plus gros pinceau peut attendre 3 à 5 ticks. Les deux plafonds sont réglés sur mesure en T4 (cible : pas plus de 15 ms ajoutées à un tick).
- **Écriture** par `Terrassier` avec l'écrivain du geste : mêmes drapeaux (rien ne tombe ni ne coule), aucun objet lâché, entités vivantes relevées (une recherche par passe).
- **`Faconnage` écrit à chaque passe**, colonne par colonne, à la première écriture de la colonne dans le geste (et non plus en fin de geste) : un geste coupé laisse des remblais marqués, et la limite ±12 ne se contourne pas en se déconnectant.
- **Fin de geste** : geste empilé, pile de rétablissement vidée, état envoyé. Un geste qui n'a rien changé n'est pas empilé.
- **Annuler / rétablir, revalidés** (critique majeure : aucune règle A6 n'était recontrôlée). Mêmes contrôles qu'une passe, sauf la portée (droit, ville, dimension). L'intouchable est recalculé (bâtiments, hors ville, colonnes occupées). Traitement **par colonne entière** : une colonne est sautée en entier si une seule de ses positions ne vaut plus l'état posé, si elle est aujourd'hui intouchable, bâtie ou occupée, ou si elle porte un bloc non naturel ; un arbre n'est remis que si sa colonne est rendue et toutes ses cases libres. L'entrée `Faconnage` n'est rendue que pour les colonnes vraiment rendues. Le geste part dans l'autre pile avec ses seules colonnes rendues ; `gardees` dit combien sont restées. Étalé au même budget. Une seule opération d'historique à la fois par joueur : pendant ce temps ses passes et ses Ctrl+Z sont ignorés et les boutons sont gris (`occupe`).
- **Déconnexion, changement de dimension, arrêt du serveur** (`PlayerLoggedOutEvent`, `PlayerChangedDimensionEvent`, `ServerStoppingEvent` ; aucun gestionnaire aujourd'hui) : la file de passes est jetée, les écritures et l'annulation en cours sont **finies d'un coup**, le geste est fermé, puis les piles sont vidées.
- **Tuto** : `Tutorial.onTerrassement` à la première passe acceptée, même si elle ne change rien.
- Plus de verrou « un terrassement à la fois par ville » : deux membres peuvent peindre en même temps. Les colonnes d'un `Travail` en cours (chantier, territoire) sont intouchables pour eux.
- Plus aucun message de discussion pour un geste.

### 2.6 Client : `TerraTool`, carte et entrées (`BuildModeScreen`) — tâche T8

- **Geste.** Clic gauche ou droit tenu hors de l'interface → `TerraTool.appuyer`. À chaque tick client tant que le bouton est tenu : une passe si la souris a bougé d'au moins une colonne, sinon toutes les 4 ticks. Relâchement, Échap, perte de l'écran → `TerraFinPayload`.
- **Curseur stable.** Pendant un geste, le curseur est l'intersection du rayon de la souris avec le plan horizontal à la hauteur du premier clic.
- **Contour** (A3), avant et pendant le clic, calculé par `Brosse.apercu` sur la carte lue par le client : colonnes du masque teintées selon leur poids, **frange de talus en teinte plus légère**, trait net plaqué colonne par colonne sur le bord du masque (blanc doublé d'un liseré sombre : lisible de jour comme de nuit). Aplanir : anneau horizontal à la hauteur visée, colonnes au-dessus en brun, au-dessous en vert, et le chiffre dans la carte. **Colonnes bloquées** (hors ville, bâties, eau profonde) : rouge léger. Bit `bloque` reçu : contour rouge une demi-seconde, sans message.
- **Du jus** : un son court par passe envoyée (4 par seconde au plus, hauteur selon l'altitude), quelques particules de poussière. Côté client seulement.
- **Carte de l'outil** (A8), en composants `Ui` : trois modes, une ligne « Taille » avec − / + et la valeur, deux boutons Annuler / Rétablir toujours visibles avec leur compteur (gris à 0 ou pendant `occupe`), une ligne d'état d'une phrase (aide, « Hauteur visée : N », ou « N colonnes gardées : on a construit dessus »). Plus de dock de validation, plus de « Retirer la zone », plus de compteur de blocs.
- **Touches** (revues pour l'AZERTY) : Ctrl+Z annuler, Ctrl+Y et Ctrl+Maj+Z rétablir ; **Maj = Lisser, lue à l'appui du clic seulement** et gardée tout le geste ; 1 / 2 / 3 = modes ; Ctrl + molette, flèches haut / bas, pavé « + » / « − » = taille ; molette seule = zoom ; Échap = quitter. **Tant que Ctrl est tenu dans l'outil, `steer` ne déplace pas la caméra** (sur AZERTY, Z est « avancer » et Ctrl « courir » : chaque Ctrl+Z faisait avancer la vue). À confirmer.
- `BuildMode.java` : les clics, la validation et les lignes de plaque de l'outil n'y passent plus (`TerraTool.add`, `send`, `checks` retirés) ; il ne garde que `reset`, `hasCursor`, `aim`, `render`. T8 le modifie, **après T6**.
- `PlayDriver` gagne `glisser` et `maintenir` (pour la partie à la souris et la séquence d'images de A1). `TerraShots` : scènes de l'outil refaites.

### 2.7 Aperçu de pose : `SolApercu`, `BuildMode`, `FaceAvant` (retours 1 et 5) — tâche T6

C1 :
- Plus aucun voile dans l'emprise du fantôme. Il n'y reste qu'un liseré sur son bord, à P + 1.
- Hors emprise, le sol futur est dessiné comme en v1, avec la nouvelle forme (même `Sol.plan`, lecture par paliers).
- **La fosse.** Là où le terrain réel dépasse le sol futur, le sol futur est dessiné avant le fantôme en faces pleines, test de profondeur « toujours » et écriture de profondeur : le relief qui cachait le bas du fantôme est remplacé à l'écran par le fond et les parois de la fosse. Défaut accepté : un arbre placé entre la caméra et la fosse est recouvert.
- Repli si la fosse ne tient pas sous Iris : fond de fosse en traits seulement ; le rapport le dit.
- Colonnes fautives d'un refus restant teintées en rouge (0.1, point 10). Carte partielle : voir 2.2.

C2, `client/build/FaceAvant` (remplace `doorArrow`) :
- **Bande de façade** : 1,5 bloc de large le long de toute la face avant, juste hors de l'emprise, plaquée sur le sol futur.
- **Grande flèche animée** devant la porte : trois chevrons qui glissent vers l'extérieur (période 1,2 s), taille multipliée par `clamp(distance de la caméra / 30, 1, 3)`.
- **Couleur** : blanc bordé de bleu clair `(0,25 ; 0,75 ; 1,0)`. Dessinée deux fois : normale, et à 35 % à travers le terrain.
- **Mot « Entrée »** : une puce `Ui` à la position écran de la pointe de la flèche ; un seul appel ajouté dans `BuildModeScreen` (T6 le pose, T8 passe après).
- **Plan sans porte trouvée** (repli ajouté après critique) : la face avant est celle vers laquelle le bloc de hutte est tourné ; bande et flèche au milieu de cette façade. T6 compte les plans du catalogue sans porte détectée et le rapport dit lesquels.

`PlacementCheck` : la ligne « Le sol sera aplani : N blocs » et « Terrain praticable » restent ; aucune ligne d'alerte de volume (D2). `TerraShots` : les scènes de pose passent de carrés de 37 × 37 à la taille d'un talus de 24 (T6).

### 2.8 Tuto et texte (E1, F4) — tâche T7

- `tutorial/Parcours.java` : `TERRAFORMATION` demande `LOGER`, `CHEMINS` demande `TERRAFORMATION` ; `AVANT_NIVEAU2` réordonné.
- `client/tutorial/conseils/Acte1.java`, `Cartes.java`, **`Contenu.java`** (l. 143-144 : les faits `zones` et `rien`, qui lisent `TerraTool.zones()` et `blocs()`, disparaissent) : conseils réécrits pour le geste tenu : une consigne, « Maintiens le clic et glisse sur le sol ».
- `client/catalogue/CatalogueIndex.java` l. 71, corrigé après critique (la liste de la page est gardée telle quelle) : « Routes, voies ferrées, ponts, pièces de mur et canaux, payés à la taille. La terraformation est gratuite. »

### 2.9 Réglages (`Config.java`) — tâche T1 (ajouts), T9 et T10 (retraits)

Les clés dont la valeur par défaut change prennent un **nouveau nom** : le fichier local du jeu de Duncan garde les anciennes valeurs sous les anciens noms.

| clé | valeur | remplace |
|---|---|---|
| `brosseMin`, `brosseMax` | 3, 21 | `pinceauPetit/Moyen/Grand` |
| `brosseLimite` | 12 | `limite` (4) |
| `brosseAnnulations` | 32 | — |
| `penteCentiemes` | 40 | `talusMax` (pente) |
| `ravinProfondeur` | 12 | `talusMax` (colonne laissée) |
| `margeMax` | 24 | `murMax` |
| `eauProfondePourCent` | 50 | `eauPourCent` (33) |
| `failleProfondeur`, `faillePourCent` | 32, 25 | `remblaiMax` (16) |

## 3. Fichiers touchés

Voir la colonne « fichiers » du découpage (4.1) : chaque fichier y a un propriétaire à chaque instant. Rien dans `neo_version`, rien dans le monde de la cité, rien dans `walls/` ni `war/`. Dans `routes/`, seul `RoutesNetwork.java` (enregistrement des paquets) est touché, par T4.

## 4. Découpage

Il n'y a pas de vagues : une tâche part dès que celles de sa colonne « après » sont finies. Deux tâches qui peuvent tourner en même temps n'ont aucun fichier en commun.

### 4.1 Les 12 tâches

| id | tâche | fichiers | après |
|---|---|---|---|
| T0 | Base, mesures et captures AVANT : `syncEnv`, monde `Terrain_accidente`, emplacements « raide 16 » et « creux 24 », mesure « terre nue en surface » (bâtiments et territoire lissé), mesures et captures AVANT sur le code de 545d8ab3 | `J/dev/TerrainAccidente.java`, `TerrainAvant.java`, `ControleBati.java`, `TerritoireMesure.java`, `mod/tools/monde_accidente.sh`, `mod/docs/outils-de-test.md` | — |
| T3 | Noyau de la brosse (2.4) : deux fichiers **nouveaux**, rien d'autre | `J/terrain/Brosse.java`, `T/terrain/BrosseTest.java` | — |
| T1 | Noyau du sol (2.2) et réglages (2.9) | `J/terrain/Sol.java`, `SondeSol.java`, `Bruit.java`, `J/Config.java`, `T/terrain/SolTest.java` | T0 |
| T2 | Terrassier (2.1, 2.3) | `J/terrain/Terrassier.java`, `Peau.java`, `TerritoireLisse.java`, `T/terrain/PeauTest.java`, `J/dev/gametest/TerrassierTests.java` (nouveau), `TerritoireLisseTests.java` | T0 |
| T7 | Tuto et textes (2.8) | `J/tutorial/Parcours.java`, `J/client/tutorial/conseils/Acte1.java`, `Cartes.java`, `Contenu.java`, `J/client/catalogue/CatalogueIndex.java`, `J/dev/gametest/TutorielTests.java`, `T/client/tutorial/ConseilsChoixTest.java`, `J/client/dev/TutoShots.java` | T0 |
| T4 | Outil serveur (2.5) | `J/terrain/Terraformation.java`, `TerraPassePayload.java`, `TerraFinPayload.java`, `TerraHistoirePayload.java`, `TerraEtatPayload.java`, `Faconnage.java`, `RegleSol.java`, `J/routes/RoutesNetwork.java`, `J/client/build/ClientTerra.java`, `J/dev/gametest/TerraformationTests.java` | T1, T2, T3 |
| T5 | Pose permissive et cause de la terre (2.3, D1, B1) | `J/terrain/SolAuto.java`, `J/colony/InstantBuildHandler.java`, `ConstructionSite.java`, `PlacementOverlap.java`, `J/mixin/SurvivalHandlerMixin.java`, `J/dev/gametest/SolAutoTests.java` | T1, T2 |
| T6 | Aperçu de pose et face avant (2.7) | `J/client/build/SolApercu.java`, `BuildMode.java`, `FaceAvant.java`, `PlacementCheck.java`, `BuildModeScreen.java` (l'appel de la puce seulement), `J/client/dev/TerraShots.java` (scènes de pose), `mod/docs/outils-de-test.md` | T1 |
| T8 | Outil client (2.6) | `J/client/build/TerraTool.java`, `BuildModeScreen.java`, `BuildMode.java` (appels de l'outil), `J/client/dev/TerraShots.java` (scènes de l'outil), `PlayDriver.java`, `UiScenarios.java`, `mod/docs/outils-de-test.md` ; supprime `J/terrain/Pinceau.java`, `TerraPayload.java`, `TerraAnnulerPayload.java`, `T/terrain/PinceauTest.java`, et les constantes mortes de `Terraformation.java` | T4, T6, T7 |
| T9 | Forme sur le monde accidenté : mesures APRÈS, réglage, ménage du sol | `J/terrain/Sol.java`, `Terrassier.java`, `SolAuto.java`, `TerritoireLisse.java`, `J/dev/ControleBati.java`, `TerritoireMesure.java`, `J/client/build/SolApercu.java`, `J/Config.java` (anciennes clés du sol), `T/terrain/SolTest.java` | T5, T6 |
| T10 | Partie à la souris, joueur naïf 1, inspection de son monde, corrections | tous les fichiers du chantier (elle tourne seule) | T8, T9 |
| T11 | Joueurs naïfs 2 et 3, correction après chacun | tous les fichiers du chantier (elle tourne seule) | T10 |

Pourquoi ces dépendances :
- **T1, T2, T7 après T0** : l'AVANT doit être pris sur le code de 545d8ab3, et `mod/run/` n'existe qu'après `syncEnv`. T3 n'ajoute que deux fichiers nouveaux et ne prouve que par JUnit : elle peut partir tout de suite ; elle écrit son fichier d'un coup et ne laisse jamais sur le disque un `Brosse.java` qui ne compile pas. Si une compilation de T0 casse sur ce fichier, T0 attend une minute et relance.
- **T1 et T2 en même temps** : possible parce que la peau ne passe plus par `Sol.Colonne` (2.1) et que le nom `SOUTENEMENT` reste.
- **T8 après T6** : les deux touchent `BuildMode.java`, `BuildModeScreen.java` et `TerraShots.java`. T6 part plus tôt (après T1 seulement) et finit vers le moment où T4 finit.
- **T9 après T6** : T9 retire `Sol.MARGE`, que `SolApercu` lit jusqu'à T6.
- T4 n'a pas besoin de T5, ni T6 de T5.

Aucune tâche de contrôle complet, de captures d'ensemble ou de rapport : ces phases existent déjà. Le contrôle (compile, JUnit, GameTests, `checkEnv`) que la première version donnait à la dernière tâche est retiré.

### 4.2 Preuve ciblée de chaque tâche

Voir le tableau 5 ; chaque tâche ne lance que sa zone (`--tests`), un passage de GameTests si elle en écrit, et au plus un lancement client si sa preuve est visuelle (T0, T6, T8, T9, T10, T11).

### 4.3 Ordre de repli si le temps manque

Échéance 2026-12-23T06:18:47Z, fin des corrections 05:33:47Z. Ce qui saute, dans l'ordre :
1. le joueur naïf 3 (T11 ne le lance pas après 04:30Z) ;
2. le joueur naïf 2 (T11 ne lance aucun joueur après 04:00Z) ;
3. les captures sous shader (T6, T8) ;
4. le réglage fin de la forme (T9 se limite aux mesures APRÈS après 03:30Z) ;
5. le joueur naïf 1 (T10 ne garde que la partie à la souris, A9, après 03:45Z).

Ne sautent jamais : la brush en temps réel et son annulation (A1 à A6), la pose sans refus (D1), l'herbe (B1), la partie à la souris (A9). Tout ce qui a sauté est écrit dans le rapport.

## 5. Comment chaque critère est prouvé

| critère | preuve | tâche |
|---|---|---|
| A1 temps réel | GameTest : une passe reçue est écrite dans le monde en 2 ticks au plus (pinceau ≤ 9), 5 au plus (pinceau 21) ; plus aucun paquet « zones ». Séquence de 6 images prises par `glisser` pendant un geste. | T4, T10 |
| A2 modes, pinceau | `BrosseTest` : forme ronde, bord irrégulier et stable, dégradé, tailles 3 à 21, Aplanir à la hauteur du début, clic gauche / droit, un bloc au premier clic, lissage qui converge. Captures `terra-aplanir`, `-lisser`, `-elever`, `-creuser`, petite et grande taille. | T3, T8 |
| A3 contour | Captures `terra-contour-plat`, `-pente`, `-foret`, `-nuit`, `-aplanir-cible`, `-bloque` (frange de talus et colonnes rouges visibles) ; une sous shader. | T8 |
| A4 annuler, rétablir | GameTests : zone avec arbres, herbes, neige, bambou de 5 et nid d'abeilles, 20 gestes de modes mêlés, 20 annulations → identique bloc pour bloc ; 20 rétablissements → identique à l'état d'après ; historique présent après « quitter l'outil » ; 20 gros gestes en forêt restent annulables ; **annulation après pose d'un bâtiment, d'un chemin et d'un bloc de joueur : ces colonnes ne bougent pas, rien ne flotte** ; feuilles : même compte 200 ticks après. | T4 |
| A5 surface | `PeauTest`, `BrosseTest` (propriétés : aucune marche créée, aucune colonne qui recule) ; GameTests : après un geste, surface en herbe, **terre dessous en remblai et en déblai de 6**, aucune colonne flottante, plante haute retirée entière. | T2, T3, T4 |
| A6 règles | GameTests, un par règle : hors ville, bloc de joueur, eau profonde, emprise d'un bâtiment, colonne d'un chantier en cours, aucun objet au sol, `Faconnage.estFaconne` vrai sur un remblai **même si le geste est coupé par une déconnexion**, limite non contournée après déconnexion, habitant et joueur relevés, annulation étalée finie d'un coup à la déconnexion. Budget : « pinceau 21 tenu 30 s », **deux joueurs, sur herbe puis en forêt** ; temps maximal d'un tick écrit dans le journal du chantier. | T4 |
| A7 limite | GameTest : au-delà de ±12 la colonne ne bouge plus, bit `bloque` envoyé, aucun message ; un pinceau 3 tenu atteint bien +12. Capture `terra-bloque`. | T4, T8 |
| A8 interface | UiShot `screen=terra` à `1553x1011@2`, `1280x720@3`, `1553x1011@4`, relues une par une. | T8 |
| A9 souris | Journal et images de la partie à la souris, avant tout joueur naïf. | T10 |
| B1 herbe | GameTest de la cause (bloc exact lu avant correction, herbe après) ; `/controlebati` : 0 bloc de terre nue en surface sur les emplacements ; **compte de terre nue en surface sur tout le territoire lissé d'une ville fondée sur `Terrain_accidente`, AVANT et APRÈS, et une vue aérienne** (le lissage est coupé sous GameTestServer : mesure en scénario). | T5, T0, T9 |
| B2 forme | `SolTest` : contour de la plateforme non rectangulaire, pente moyenne ≤ 0,45 quand la marge suffit, aucune marche de plus d'un bloc hors escarpement, **replat au pied d'une falaise (marge et pente tirées de la marge), dénivelés de 16, 24 et 48**, `POSE` rejoué = 0 bloc, **`ENTRETIEN` après un bloc creusé dans le tablier = cette seule colonne, talus intact**. Captures AVANT / APRÈS, dont l'entrepôt du screen 3. | T1, T0, T9 |
| B3 mur | `SolTest` : aucun escarpement sans obstacle ni relief hors d'atteinte ; un chemin (`BATI`) qui traverse le talus est traité en obstacle. GameTest : contre un voisin, l'habillage n'est pas d'un seul bloc et son pied n'est pas une ligne droite. Capture APRÈS d'un cas contre un voisin. | T1, T2, T9 |
| C1 aperçu | Trois captures de diagnostic, puis AVANT / APRÈS aux angles du screen 1 sur pente, déblai côté caméra et côté opposé. | T0, T6 |
| C2 face avant | Captures AVANT / APRÈS à distance 15, 50 et 100, sur herbe et sur pente ; un plan sans porte ; réponse des joueurs naïfs à « où est l'entrée ? ». | T6, T10, T11 |
| D1 pose | GameTests : pose réussie sur 16 et sur 24 blocs de dénivelé, `ControleBati` sain ; un test par refus restant ; temps du tick de pose sur « creux 24 » boisé dans le journal. Capture AVANT / APRÈS sur « raide 16 ». | T5, T9 |
| D2 pas d'alerte | Capture de la plaque sur un gros terrassement : une seule ligne, sans orange. | T6 |
| E1 tuto | GameTest du parcours (ordre) ; GameTest « validé à la première passe, même sans effet » ; UiShot de l'étape aux 3 échelles (cibles listées, prises au contrôle d'intégration). | T7, T4 |
| F1, F2 | T10, T11. | |
| F3 | Phase d'intégration du workflow, pas une tâche. | |
| F4 | Capture de la page Aménagements (cible listée par T7). | T7 |

## 6. Risques

1. **Rendu sous Iris** (fosse, contour à travers le terrain) : non garanti, voir 0.5. Repli prévu pour la fosse.
2. **Coût de lecture.** Client : la carte de pose va jusqu'à (côté + 50)² colonnes sur forte pente ; la lecture par paliers et le cache de 600 ms de `SolApercu` la bornent ; si l'aperçu saccade, un palier par image. Serveur : `TerritoireLisse` a mesuré jusqu'à 89 ms pour 1 024 colonnes ; d'où une seule lecture par pose (T5), 400 colonnes par tick pour la brush (T4), et la mesure des deux dans le journal.
3. **Volume déplacé** : plusieurs dizaines de milliers de blocs sur 24 de dénivelé. `Travail` paresseux l'étale, arbres compris ; baisser `PAR_TICK` si un tick dépasse 50 ms.
4. **Talus large et obstacles** : dans une ville dense sur pente, le talus bute souvent sur un voisin ou un chemin, donc des escarpements fréquents, et un chemin peut rester en crête ou en tranchée. À regarder en T9 et chez les joueurs.
5. **Mode `ENTRETIEN`** : il suppose que `SolAuto` reconnaît bien « un bâtiment existe déjà ici » (amélioration, reconstruction après une guerre). Test dédié en T5.
6. **Correction B1** : `getSolidBlockForPos` est appelé pour toutes les cases de substitution, y compris sous les fondations profondes ; « garder le sol naturel présent » doit rester la première règle.
7. **Annulation et feuilles** : remises sans mise à jour de forme ; test des 200 ticks.
8. **Deux peintres sur les mêmes colonnes** : l'annulation de l'un saute, colonne entière, celles que l'autre a changées. Il peut rester une marche entre une colonne rendue et une colonne gardée : c'est le prix de l'annulation partielle (0.4).
9. **Agents simultanés** : la compilation d'un agent peut échouer sur le fichier en cours d'écriture d'un autre. Règle : attendre et relancer, ne jamais toucher au fichier d'un autre (2, règle de transition).
10. **Client caché partagé** : T0, T6, T8, T9, T10 et T11 en ont besoin ; ils passent par `heavy.sh` et attendent leur tour.
11. **`checkEnv`** signalait en v1 un PROBLÈME étranger au chantier (touches de Xaero's World Map) : à distinguer dans le rapport s'il est toujours là.
12. **Première passe retardée** du plus gros pinceau (3 à 5 ticks) : si elle se sent à la souris (T10), lire la zone dès le survol.

## 7. Critiques reçues : ce qui est retenu, ce qui est écarté

Les 30 points des deux critiques ont été relus contre le code. **Aucun n'est faux sur les faits.** Trois sont retenus sur le fond mais pas sur le remède proposé ; c'est dit ci-dessous.

| critique | suite |
|---|---|
| Annulation sans revalidation A6 (deux fois) | retenue : 2.5, par colonne entière, intouchable recalculé, droits recontrôlés, GameTest |
| Déconnexion, arrêt, geste coupé | retenue : 2.5, `Faconnage` à chaque passe, fin d'un coup, une opération à la fois |
| Idempotence fragile | retenue : mode `ENTRETIEN`, règle « plateforme déjà à P » supprimée |
| Bord du talus, `BATI`, seuil de `laisse` (deux fois) | retenue : marge tirée de l'anneau extérieur, colonnes laissées + escarpement, `BATI` obstacle, `ravinProfondeur`, tests à 48 |
| Budget de la brush faux | retenue : 2.5, carte du geste, boîtes par geste, plafonds refaits, test à deux joueurs |
| Coût serveur à la pose | retenue : une lecture par pose, `Travail` paresseux, mesure |
| Abattage hors budget | retenue : abattage compté et étalé, test en forêt |
| Peau en déblai | retenue : 2.3 |
| Brosse : limite, recul, contour (deux fois) | retenue : 2.4, talus jusqu'à 12, filet sur la passe en cours, `acc` remis à 0, bit `bloque`, frange dans le contour |
| Trait à trous, surplus jeté | retenue : file et interpolation |
| Écritures concurrentes | retenue : `Terrassier.occupe`, `Faconnage` par colonne rendue, `MARGE_BATI` |
| Plantes hautes, nid d'abeilles | retenue : plante entière, entité de bloc journalisée |
| Mémoire de l'historique | retenue : journal compact, plafond global, test de 20 gros gestes |
| Touches AZERTY (deux fois) | retenue : Maj lue au clic, taille sans Maj, `steer` gelé sous Ctrl |
| Aperçu et chunks non chargés | retenue : plan `partiel`, « au moins N blocs » |
| Compilation cassée entre tâches (bloquant) | retenue : règle de transition (2), propriété des fichiers (4.1) |
| AVANT pollué, `mod/run/` absent (bloquant) | retenue : T1, T2, T7 après T0 |
| `BuildMode.java`, `Contenu.java` | retenue : T8 après T6, `Contenu.java` à T7 |
| `etude-brush.md` existe | retenue : lu, tableau 0.1 |
| Lissage du territoire sans preuve | retenue : mesure de terre nue sur le territoire, AVANT et APRÈS |
| Échéance | retenue : contrôle retiré de la dernière tâche, ordre de repli 4.3. **Remède écarté en partie** : le joueur 1 ne dépend pas seulement de l'outil client et de l'aperçu, il attend aussi T9, parce que T10 corrige dans tous les fichiers et ne peut pas tourner en même temps que T9. La tâche « captures d'interface » est supprimée : ses captures vont à T8. |
| `RoutesNetwork.java` | retenue : nommé, à T4 |
| Plan sans porte | retenue : repli sur la face du bloc de hutte, compte des plans |
| `TerraShots` trop petit | retenue : scènes de pose à T6, scènes de l'outil à T8 |
| Phrase Aménagements, indice de B1 | retenue : liste gardée ; indice corrigé (bords droits), bloc exact lu par le GameTest |
| Renommer `SOUTENEMENT` avec ses appelants | **remède écarté** : le nom reste, plus rien à migrer |
| Champ `peau` dans `Sol.Colonne` lu par `SondeSol` (première version) | **abandonné** : inutile hors de `Terrassier`, et il liait T1 à T2 |
