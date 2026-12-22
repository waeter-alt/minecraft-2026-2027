# Terraformation v2 — conception

Chantier `terraformation-v2`, branche `feature/terraformation-v2` (partie de `jouer` 545d8ab3). Référence : `.claude/oneshot/terraformation-v2/fiche.md`. Écrit après lecture du code v1 (`terrain/`, `client/build/`), des quatre captures de Duncan, des documents de la v1 et du bytecode de Structurize 1.0.793. Aucune tâche lourde lancée : tout ce qui est dit du rendu en jeu est déduit du code et reste à confirmer par la première capture de la tâche concernée.

`J/` = `mod/src/main/java/fr/kodistan/interregne/`.

## 0. À lire d'abord : points qui ne tiennent pas tels quels

Aucun critère de la fiche n'est impossible. Six points demandent un choix ou une réserve ; le choix sobre est pris et noté « à confirmer ».

1. **Molette.** La fiche veut « taille à la molette ». Dans la vue aérienne la molette zoome déjà (`BuildModeScreen.mouseScrolled`, et la barre d'aide dit « Molette zoomer »). Les deux ne peuvent pas être sur la molette seule. Choix : dans l'outil, molette = taille du pinceau, Ctrl + molette = zoom, touches « + » et « − » pour la taille aussi. À confirmer.
2. **Clic droit.** La fiche veut « clic droit creuse ». Le clic droit de la vue aérienne rouvre aujourd'hui le catalogue (`BuildModeScreen.mouseClicked`, bouton 1). Choix : dans l'outil, le clic droit ne rouvre plus le catalogue (Échap et un bouton de la carte le font) ; il creuse en mode Élever / Creuser et ne fait rien dans les deux autres modes. À confirmer.
3. **Tuto.** La fiche dit « étape juste avant les chemins » (déjà décidé). Le code de `jouer` a l'étape déjà écrite, mais **après** les chemins (`Parcours.java` l. 188-193, commentaire « decision 9.6 »). On suit la fiche : l'étape passe avant. Ce n'est donc pas une création mais un déplacement et une réécriture des conseils.
4. **Annulation exacte.** « Rend exactement les blocs d'avant » est tenu, arbres compris, tant que personne d'autre n'a touché ces blocs entre-temps (un autre joueur, un chantier). Sinon les positions changées depuis sont laissées telles quelles et le reste est rendu. Le GameTest prouve le cas exact.
5. **Shader.** Les captures de Duncan sont prises sous le shader Solas ; le client de test a les shaders coupés (`mod/env/config/iris.properties`, `enableShaders=false`). Les corrections de C1 et A3 reposent sur des types de rendu à nous (profondeur, transparence), qu'Iris peut traiter autrement. Les preuves par défaut seront sans shader ; une capture au moins de C1 et de A3 doit être refaite shaders allumés, sinon le rapport le dit « non vu sous Solas ».
6. **Pentes douces et pose sans refus.** Une pente d'un bloc pour 2,5 colonnes sur 24 blocs de dénivelé demande environ 24 colonnes de talus de chaque côté. Un bâtiment de 20 × 20 posé là remodèle donc un carré d'environ 70 × 70, arbres abattus compris. C'est la conséquence directe de B2 + D1 ; la largeur maximale est une valeur réservée à Duncan (recommandation : 24).

Le fichier `etude-brush.md` n'existe pas dans le dossier du chantier : la synthèse de la fiche fait foi.

## 1. Causes trouvées

### 1.1 Screen 2, la « vieille terre » (B1)

Trois causes, la première explique la capture.

1. **Le sol du plan est fait de blocs de substitution, que Structurize remplace par de la terre.** La couche de sol des plans MineColonies est presque entièrement en `structurize:blocksolidsubstitution` (hôtel de ville Acacia, celui de la capture : 470 cases sur 486 ; Medieval Spruce : 182 par couche sur 4 couches ; mesuré dans le jar). Notre `colony/InstantBuildHandler` étend `CreativeStructureHandler` en pose « fancy » : pour ces cases, `StructurePlacer` appelle `getSolidBlockForPos`, qui appelle `BlockUtils.getSubstitutionBlockAtWorld`. Cette fonction régénère le chunk jusqu'à l'étape SURFACE et rend le bloc que la génération du monde avait mis **à cette position exacte** : de l'herbe seulement si le plateau P tombe pile sur la surface d'origine, de la terre ou de la pierre si P est dessous (déblai), et `DIRT` par défaut si P est au-dessus (remblai). Ce bloc est posé par-dessus la peau d'herbe que `Terrassier` vient de mettre. Indice dans la capture : la limite herbe / terre suit une courbe de niveau, pas le contour du bâtiment.
   À confirmer avant de corriger (tâche T2) par un GameTest : plan à couche de substitution posé sur un déblai de 2 blocs, lire la surface. Si le test montre autre chose (par exemple que `shouldBlocksBeConsideredEqual` herbe = terre empêche l'écriture), la cause 2 devient la principale et le rapport le dit.
2. **`Terrassier.filtre` recopie telle quelle toute peau du tag `DIRT`** : terre nue (sous un tronc, sous un surplomb), terre stérile, terre racinaire, podzol. Et met `STONE` pour toute peau non listée.
3. **Souches.** Un arbre abattu laisse son bloc de terre à nu.

### 1.2 Screen 1, le bâtiment « sous le sol » (C1)

Structurize dessine le fantôme à `AFTER_TRANSLUCENT_BLOCKS` (ou `AFTER_BLOCK_ENTITIES` selon son réglage), avec de vrais types de blocs et un mélange à alpha constant (`BlueprintRenderer.TransparencyHack`) : le fantôme est translucide. Trois défauts s'additionnent :

1. `BuildMode.onRender` pose un voile sur **toute** l'emprise à `P + 1,03`. Tout ce que le plan a à ce niveau ou dessous (dalle, marches, allée) passe sous ce plan vert.
2. `SolApercu` dessine le déblai « à travers le sol » (`Types.travers`, sans test de profondeur) **dans la couleur du fantôme** sous la boîte du bâtiment (`sousFantome`). Le fantôme translucide est mélangé par-dessus : la tache verte se voit à travers le toit (la bosse claire au milieu du toit de la capture).
3. Le vrai terrain en amont, plus haut que P, reste affiché et cache le bas du fantôme. Rien ne montre qu'il sera enlevé, sauf des parois brunes dessinées par-dessus.

À confirmer par trois captures du même angle, chaque couche coupée tour à tour (propriété système de dev, tâche T6), avant d'écrire la correction.

### 1.3 Screen 3, plateforme carrée et gradins

`Sol.plan` : plateforme = `emprise.distance ≤ 1` (rectangle), talus de `MARGE = 9` colonnes à 0,72 bloc par colonne, compté sur un rectangle à coins arrondis de rayon 3. Les lignes de niveau sont des anneaux parallèles au bâtiment, d'où les gradins droits. Au-delà de 6 blocs de relief, le reste part dans un mur de pavé (`Nature.SOUTENEMENT`).

### 1.4 Screen 7, le refus

`Sol.plan` l. 250 (`denivele > murMax`) et l. 439 (`marche > murMax`), `murMax = 10`. Relayé côté serveur par `SolAuto.refus` (`SurvivalHandlerMixin` l. 194) et côté client par `PlacementCheck` (ligne rouge).

### 1.5 Flèche (C2)

`BuildMode.doorArrow` : 3 blocs de long, tige de 0,44 bloc, vert `(0,30 ; 0,85 ; 0,30)` posé sur un voile vert `(0,30 ; 0,80 ; 0,30)`, taille fixe quel que soit le zoom (caméra de 10 à 110 blocs).

## 2. Architecture

Principe gardé : un noyau pur (aucune classe Minecraft) partagé par le client et le serveur ; le serveur fait autorité.

```
terrain/Peau        (pur)   quelle surface poser                          nouveau
terrain/Sol         (pur)   plan du sol sous un bâtiment                  refondu
terrain/Brosse      (pur)   forme du pinceau, état d'un geste, une passe  nouveau, remplace Pinceau
terrain/Terrassier          écrit un plan dans le monde                   peau, escarpement, souches, journal
terrain/Terraformation      outil côté serveur                            réécrit : passes, historique par joueur
terrain/Terra*Payload       réseau                                        remplacés
client/build/TerraTool      outil côté client                             réécrit : geste tenu, contour
client/build/SolApercu      aperçu du sol sous le fantôme                 voile hors emprise, fosse
client/build/BuildMode      fantôme, face avant                           rendu
client/build/FaceAvant      face avant du bâtiment                        nouveau
```

### 2.1 `terrain/Peau` (pur)

`Sol.Colonne` gagne un champ `peau` (octet) lu par `SondeSol` : `HERBE`, `SABLE`, `SABLE_ROUGE`, `NEIGE`, `ROCHE`, `GRAVIER`, `TERRE_CUITE`, `MYCELIUM`, `PODZOL`, `TERRE` (terre nue, stérile, racinaire, boue), `AUTRE`.

`Peau.choisir(peau de la colonne, peaux du voisinage)` :
- une peau « vivante » (herbe, sable, neige, mycélium, podzol, terre cuite) est gardée ;
- `TERRE`, `AUTRE`, `GRAVIER` et `ROCHE` prennent la peau vivante majoritaire des colonnes de la zone travaillée ; s'il n'y en a aucune, `HERBE` ;
- exception : si plus de la moitié de la zone est `ROCHE` (flanc de montagne nu), la roche reste la peau du lieu.

`Terrassier` traduit le code en bloc (`HERBE` → `GRASS_BLOCK`, neige → bloc de neige, etc.) et garde ses trois blocs de dessous (`sous()`). La couche de neige posée dessus est gardée comme en v1.

### 2.2 `terrain/Sol` refondu (retours 2, 3, 6)

Ce qui change dans `Sol.plan`, le reste (drapeaux, digues, rives, hauteur conseillée par médiane et aimant) est gardé.

- **Plus de refus pour le relief** : les deux `refus("Terrain trop raide…")` disparaissent.
- **Marge adaptative.** `besoin` = q95 de `|sol − P|` sur les colonnes libres de l'emprise élargie de 2. `marge = clamp(ceil(besoin / 0,4) + 2, 6, MARGE_MAX)` avec `MARGE_MAX = 24`. `k = clamp(besoin / (marge − 2), 0,4, 1,0)` : la pente vaut un bloc pour 2,5 colonnes tant que la place existe, et se raidit seulement quand la marge plafonne. Exemples : 16 blocs de dénivelé → besoin 8, marge 22, pente 0,4 ; 24 blocs → besoin 12, marge 24, pente 0,55. La carte lue couvre l'emprise + `marge` + 1 ; client et serveur calculent `marge` à partir des mêmes colonnes, donc la même.
- **Plateforme au contour organique.** La zone mise à P = l'emprise (plate, le bâtiment en a besoin) plus un tablier irrégulier : colonnes dont la distance arrondie à l'emprise est ≤ `1 + 2 × bruit(x, z)` (1 à 3 colonnes), `Bruit.lisse` de pas 6.
- **Talus.** Distance comptée sur un rectangle arrondi de rayon `min(8, demi petit côté)` : en s'éloignant, les lignes de niveau deviennent des ovales. Écart permis à la distance d : `e(d) = floor(k × (d − tablier) + bruit)`, bruit à deux octaves (pas 16 et pas 5) dont l'amplitude est réglée sur `1 − k` pour que deux colonnes voisines ne diffèrent jamais de plus d'un bloc. Comme en v1, une colonne n'est touchée que si son sol sort de `[P − e, P + e]` : le relief déjà doux reste intact, le talus « va chercher » le terrain.
- **Escarpement à la place du mur.** `Nature.SOUTENEMENT` devient `Nature.ESCARPEMENT`. Il n'apparaît plus que là où le talus est coupé par un obstacle : colonne intouchable (bâtiment voisin, bord de ville), eau, ravin laissé (`laisse`, gardé de la v1). Ce qui reste du mur : **aucun mur droit en pavé**. Une marche de 2 blocs ou plus contre un obstacle est habillée par `Terrassier` d'un mélange par bruit de position (pierre, andésite, pavé moussu, terre stérile, et de l'herbe sur toute case dont le dessus est à l'air), et son pied est décalé de 0 à 2 colonnes par le bruit pour ne pas dessiner une ligne. Pourquoi il en reste : on ne peut ni écrire chez le voisin ni hors de la ville, la marche est donc forcée à cet endroit.
- **Idempotence.** Rejouer le plan sur un sol déjà terrassé doit rendre `blocs == 0` (le plan est rejoué à chaque niveau du bâtiment). Règle simple qui remplace la recherche du mur `m` de la v1 : si toute la plateforme est déjà à P, le talus n'est pas recalculé.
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

### 2.3 `terrain/Terrassier`, `SolAuto`, `InstantBuildHandler`

- `filtre()` remplacé par `Peau`. Habillage d'escarpement à la place du parement.
- **Souches** : `abattreArbre` pose la peau du lieu sur le bloc de terre laissé sous le tronc s'il est à l'air.
- **Journal d'écriture** : `Terrassier` reçoit un écrivain optionnel `(pos, avant, après)` ; l'abattage y passe aussi (bûches et feuilles). C'est lui qui permet l'annulation exacte de l'outil. Le sol automatique et le territoire passent `null`.
- **Correction de B1** : `InstantBuildHandler.getSolidBlockForPos(pos, virtuel)` redéfini : si le bloc du monde à `pos` est déjà un sol naturel plein, il est gardé (la peau et le sous-sol que `Terrassier` vient de poser) ; sinon la peau du lieu si la case du dessus est de l'air dans le plan, de la terre sinon. Les blocs que le plan nomme lui-même (terre, terre stérile, chemin) ne passent pas par là et restent ceux du plan.
- `SolAuto.etudier` lit la carte à la marge adaptative. `SolAuto.refus` ne rend plus que les refus du tableau.
- `TerritoireLisse` : son algorithme (comblement, flou, `sansMarche`) ne crée déjà aucune marche et n'a pas de bord visible ; il n'est pas réécrit. Il gagne la peau et les souches par `Terrassier`. Si l'inspection APRÈS (T9) montre encore un défaut de forme dans le territoire, il est corrigé là.

### 2.4 `terrain/Brosse` (pur, remplace `Pinceau`)

- **Forme.** `poids(cx, cz, x, z, diametre)` dans [0, 1] : disque de diamètre impair 3 à 21, rayon déformé de ±12 % par `Bruit.lisse(x, z, 5)` ancré sur les coordonnées du monde (le bord ne tremble pas quand le pinceau glisse, deux passes voisines se recouvrent proprement), puis dégradé `smoothstep` sur le dernier tiers du rayon. Diamètre 3 : pas de bruit (trop petit).
- **État d'un geste** (`Brosse.Geste`, pur) : mode, hauteur visée H (Aplanir), et par colonne touchée son sol au début du geste `s0`, le plus grand poids reçu `wMax`, un accumulateur `acc`.
- **Une passe** `passe(carte, cx, cz, diametre, signe, lisser)` rend les colonnes à changer maintenant (`Sol.Cible`) :
  - *Aplanir* : cible de la colonne = `s0 + round((H − s0) × f(wMax))`, f = 1 dans le cœur, dégradé au bord. Le bord se fond donc dans le relief pour de bon, et repasser au même endroit ne change rien. Une colonne avance de 2 blocs par passe au plus : on voit le sol monter.
  - *Élever / Creuser* : `acc += force × poids`, un bloc bouge chaque fois que `|acc| ≥ 1`. Force 1 à la première passe du geste (le clic déplace un bloc au centre, tout de suite), 0,25 ensuite : rester appuyé continue à environ 1,2 bloc par seconde au centre. Jamais de trou d'un seul clic.
  - *Lisser* : moyenne pondérée 3 × 3 (celle de la v1), dosée par le poids, un bloc par passe au plus.
  - Toutes : cible bornée à `origine ± limite` (A7), colonnes intouchables, bâties, de lave, d'eau de plus de 2 blocs laissées ; jamais sous une eau voisine plus haute (règle v1 `eauPlusHaute`).
- **Aucune marche créée** (A5). Deux étages : (1) le talus du geste : autour des colonnes changées, jusqu'à 6 colonnes hors du masque sont ramenées à un bloc d'écart de leur voisine, de proche en proche, là où le geste a créé l'écart ; (2) filet final repris de `Lissage.sansMarche` : toute colonne modifiée dont l'écart avec une voisine dépasse `max(1, écart d'avant)` reprend son sol, jusqu'à stabilité. L'invariant est testé par propriété en JUnit sur des terrains aléatoires.
- **Limite verticale** : `±12` par rapport au sol d'origine (`Faconnage.origine` côté serveur). Recommandation de la fiche gardée, à confirmer. Le pinceau cesse d'agir sans message.

### 2.5 Réseau et serveur (`terrain/Terraformation`)

Paquets (les trois de la v1 sont supprimés) :
- `TerraPassePayload(ville, geste, debut, mode, diametre, bouton, lisser, x, z)` client → serveur : une passe. `geste` = compteur du client ; `debut` = première passe.
- `TerraFinPayload(geste)` client → serveur : relâchement. Sans lui, un geste se ferme seul après 10 ticks sans passe.
- `TerraHistoirePayload(ville, sens)` client → serveur : annuler ou rétablir.
- `TerraEtatPayload(annulables, retablissables, butee)` serveur → ce joueur : compteurs pour les boutons, et un bit « la dernière passe n'a rien pu changer à cause de la limite ».

Serveur :
- **Session par joueur** : geste en cours (`Brosse.Geste` + journal `position → état d'avant`, la première écriture gagne), pile d'annulation (32 gestes, la fiche en veut au moins 20) et pile de rétablissement. Gardées tant que le joueur est connecté, même outil fermé ; vidées à la déconnexion et à l'arrêt. Plafond de 400 000 positions par joueur, les gestes les plus vieux tombent d'abord.
- **Chaque passe est revalidée** (A6) : droit `PLACE_BLOCKS` dans la ville, centre dans la ville et à `PORTEE` du joueur, mode et diamètre dans les bornes, cadence (au plus une passe par tick et par joueur, le surplus est ignoré), carte relue sur le monde du serveur avec `RegleSol.intouchable` (boîtes des bâtiments élargies d'un bloc). H d'Aplanir est lue par le serveur à la première passe, jamais reçue du client.
- **Écriture** par `Terrassier` avec l'écrivain du geste : mêmes drapeaux (`DRAPEAUX`, rien ne tombe ni ne coule), aucun objet lâché, arbres des colonnes modifiées abattus entiers et journalisés, entités vivantes relevées (une seule recherche d'entités par passe, sur la boîte de la passe).
- **Budget** : file de passes par joueur, traitée au tick. Plafond global de 2 000 écritures de blocs et 700 colonnes calculées par tick ; au-delà les passes attendent, et quand plus de trois attendent pour un joueur les passes immobiles intermédiaires sont fondues en une. Le plus gros pinceau fait environ 350 colonnes par passe.
- **Fin de geste** : `Faconnage` mis à jour colonne par colonne (logique `noter` de la v1), entrées d'avant gardées pour l'annulation, geste empilé, pile de rétablissement vidée, `TerraEtatPayload` envoyé. Un geste qui n'a rien changé n'est pas empilé.
- **Annuler** : positions du journal remises dans l'ordre inverse (bûches avant feuilles), seulement celles qui valent encore l'état posé ; journal `Faconnage` rendu ; entités relevées. **Rétablir** : l'inverse. Étalé au même budget.
- **Tuto** : `Tutorial.onTerrassement` à la première passe acceptée, même si elle ne change rien.
- Plus de verrou « un terrassement à la fois par ville » : deux membres peuvent peindre en même temps, chacun son historique.
- Plus aucun message de discussion pour un geste (ni « Terrassement : N blocs », ni refus rouge) : le contour dit tout.

### 2.6 Client : `TerraTool`, carte et entrées (`BuildModeScreen`)

- **Geste.** Clic gauche ou droit tenu hors de l'interface → `TerraTool.appuyer`. À chaque tick client tant que le bouton est tenu : une passe si la souris a bougé d'au moins une colonne, sinon toutes les 4 ticks. Relâchement, Échap, perte de l'écran → `TerraFinPayload`.
- **Curseur stable.** Pendant un geste, le curseur est l'intersection du rayon de la souris (`AerialCamera.ray`) avec le plan horizontal à la hauteur du premier clic, pas le terrain : sinon le sol qui monte sous la souris fait fuir le pinceau vers la caméra.
- **Contour** (A3), avant et pendant le clic : les colonnes réellement touchées (poids > 0 et touchables, lues par `SondeSol` avec la même règle que le serveur), chacune teintée selon son poids, et un trait net sur le bord du masque, plaqué colonne par colonne sur le relief (généralisation de `border` / `outline` de la v1 à un masque quelconque). Trait blanc doublé d'un liseré sombre : lisible de jour comme de nuit, sur herbe comme sur neige. Aplanir : un anneau horizontal à la hauteur visée, dessiné à travers le terrain, et les colonnes au-dessus teintées en brun (à creuser), celles au-dessous en vert (à combler) ; avant le clic la hauteur est celle sous la souris, pendant le geste elle est verrouillée. Colonnes hors ville ou intouchables : pas de teinte, le trait s'interrompt. Bit `butee` reçu : contour gris une demi-seconde.
- **Du jus** : un son court par passe envoyée (4 par seconde au plus, hauteur variée), quelques particules de poussière du bloc de surface sur 6 colonnes du masque. Côté client seulement.
- **Carte de l'outil** (A8), en composants `Ui` : trois modes (mots, icônes à l'échelle 4 comme en v1), une ligne « Taille » avec − / + et la valeur, deux boutons Annuler / Rétablir toujours visibles avec leur compteur (gris à 0), une ligne d'aide d'une phrase. Plus de dock de validation, plus de « Retirer la zone », plus de compteur de blocs.
- **Touches** : Ctrl+Z annuler, Ctrl+Y et Ctrl+Maj+Z rétablir (`toucheZ` existe déjà pour l'AZERTY) ; Maj tenue = Lisser quel que soit le mode (proposition de la fiche, à confirmer) ; 1 / 2 / 3 = modes ; molette et « + » / « − » = taille ; Ctrl + molette = zoom ; Échap = quitter l'outil.
- `ClientTerra` garde les compteurs reçus. `SolApercu` n'est plus utilisé par l'outil.
- `BuildMode.java` n'est pas touché par cette partie : `BuildModeScreen` appelle `TerraTool` directement quand `BuildMode.forTerra()`.

### 2.7 Aperçu de pose : `SolApercu`, `BuildMode`, `FaceAvant` (retours 1 et 5)

C1 :
- Plus aucun voile dans l'emprise du fantôme : ni le remplissage à `P + 1,03`, ni le fond de déblai en couleur du fantôme. Dans l'emprise il ne reste qu'un liseré sur son bord, à P + 1.
- Hors emprise, le sol futur est dessiné comme en v1 (remblai dans la couleur du verdict, déblai en terre), avec la nouvelle forme puisque c'est le même `Sol.plan`.
- **La fosse.** Là où le terrain réel dépasse le sol futur (déblai, dans l'emprise et dans le talus), le sol futur est dessiné avant le fantôme (`AFTER_ENTITIES`) en faces pleines, test de profondeur « toujours » et écriture de profondeur : le relief qui cachait le bas du fantôme est remplacé à l'écran par le fond et les parois de la fosse, et le fantôme, dessiné ensuite, s'y pose normalement. Faces arrière éliminées pour qu'une paroi proche ne recouvre pas le fond. Défaut connu et accepté : un arbre placé entre la caméra et la fosse est recouvert par elle.
- Repli si la fosse ne tient pas sous Iris : fond de fosse en traits seulement, et fantôme inchangé ; le rapport le dit.

C2, `client/build/FaceAvant` (remplace `doorArrow`) :
- **Bande de façade** : 1,5 bloc de large le long de toute la face avant, juste hors de l'emprise, plaquée sur le sol futur.
- **Grande flèche animée** devant la porte : trois chevrons qui glissent vers l'extérieur (période 1,2 s), largeur et longueur multipliées par `clamp(distance de la caméra / 30, 1, 3)` pour garder la même taille à l'écran à tous les zooms.
- **Couleur** : blanc bordé de bleu clair `(0,25 ; 0,75 ; 1,0)`. Ni le vert du voile, ni l'orange et le rouge des verdicts, ni le brun du déblai.
- Dessinée deux fois : normale, et à 35 % à travers le terrain (une face avant tournée vers l'amont reste visible).
- **Mot « Entrée »** : une puce `Ui` dessinée par `BuildModeScreen` à la position écran de la pointe de la flèche (`AerialCamera.ecran`), donc à taille constante et à l'échelle GUI.
- Plan sans porte trouvée (`door == null`) : rien, comme aujourd'hui.

`PlacementCheck` : la ligne « Le sol sera aplani : N blocs » et « Terrain praticable » restent ; aucune ligne d'alerte de volume (D2).

### 2.8 Tuto et texte (E1, F4)

- `tutorial/Parcours.java` : `TERRAFORMATION` demande `LOGER`, `CHEMINS` demande `TERRAFORMATION` ; `AVANT_NIVEAU2` réordonné.
- `client/tutorial/conseils/Acte1.java` (`terra`, textes `TERRA_*`) et `Cartes.java` : conseils réécrits pour le geste tenu (plus de zone ni de dock) : une consigne, « Maintiens le clic et glisse sur le sol ». Le contexte `zones` / `rien` disparaît.
- `client/build/TerraTool.rienPourLeTuto` supprimé (le serveur valide à la première passe).
- `client/catalogue/CatalogueIndex.java` l. 71 : la phrase de la page Aménagements ne dit plus que la terraformation se paie. Proposition : « Chemins, routes, ponts et pièces de mur, payés à la taille. La terraformation est gratuite. » (à ajuster à ce que la page liste vraiment).

### 2.9 Réglages (`Config.java`)

Les clés dont la valeur par défaut change prennent un **nouveau nom** : le fichier local du jeu de Duncan garde les anciennes valeurs sous les anciens noms (déjà arrivé en v1 avec `rase`).

| clé | valeur | remplace |
|---|---|---|
| `brosseMin`, `brosseMax` | 3, 21 | `pinceauPetit/Moyen/Grand` |
| `brosseLimite` | 12 | `limite` (4) |
| `brosseAnnulations` | 32 | — |
| `penteCentiemes` | 40 | `talusMax` |
| `margeMax` | 24 | `murMax` |
| `eauProfondePourCent` | 50 | `eauPourCent` (33) |
| `failleProfondeur`, `faillePourCent` | 32, 25 | `remblaiMax` (16) |

## 3. Fichiers touchés

| zone | fichiers |
|---|---|
| noyau | `J/terrain/Sol.java`, `Peau.java` (nouveau), `Brosse.java` (nouveau), `Bruit.java`, `SondeSol.java`, `RegleSol.java` ; `Pinceau.java` supprimé |
| serveur | `J/terrain/Terrassier.java`, `SolAuto.java`, `Terraformation.java`, `TerritoireLisse.java` (appels seulement), `TerraPassePayload`, `TerraFinPayload`, `TerraHistoirePayload`, `TerraEtatPayload` ; enregistrement des paquets (là où `TerraPayload` est enregistré) ; `J/colony/InstantBuildHandler.java`, `ConstructionSite.java` (appel) ; `J/Config.java` |
| client | `J/client/build/TerraTool.java`, `ClientTerra.java`, `SolApercu.java`, `BuildMode.java`, `FaceAvant.java` (nouveau), `BuildModeScreen.java`, `PlacementCheck.java` |
| tuto, texte | `J/tutorial/Parcours.java`, `J/client/tutorial/conseils/Acte1.java`, `Cartes.java`, `J/client/catalogue/CatalogueIndex.java` |
| tests | `mod/src/test/java/.../terrain/SolTest.java`, `PeauTest.java`, `BrosseTest.java` (remplace `PinceauTest`), `LissageTest.java` ; `J/dev/gametest/SolAutoTests.java`, `TerraformationTests.java`, `TerritoireLisseTests.java`, test du parcours du tuto |
| outils | `J/client/dev/PlayDriver.java` (commandes `glisser`, `maintenir`), `TerraShots.java`, `UiScenarios.java`, `TutoShots.java` ; `J/dev/ControleBati.java` (terre nue en surface), `TerrainAccidente.java`, `TerrainAvant.java` (emplacements de 16 et 24 blocs) ; `mod/tools/monde_accidente.sh` ; `mod/docs/outils-de-test.md` |

Rien dans `neo_version`, rien dans le monde de la cité, rien dans `walls/`, `routes/`, `war/`.

## 4. Découpage (12 tâches, 6 vagues)

| vague | tâche | contenu | dépend de |
|---|---|---|---|
| 1 | T0 base et AVANT | `syncEnv` ; monde `Terrain_accidente` ; emplacements « raide 16 » et « creux 24 » ajoutés au scénario ; mesures et captures RouteShot AVANT sur le code de 545d8ab3 (3 vues au sol, 1 coupe, 1 vue aérienne par bâtiment, dont l'entrepôt sur pente forte du screen 3) ; captures de pose AVANT aux angles du screen 1 ; commandes `glisser` / `maintenir` de PlayDriver | — |
| 1 | T1 noyau du sol | `Peau`, `Sol` refondu, `SondeSol`, réglages, JUnit | — |
| 1 | T3 noyau de la brosse | `Brosse`, JUnit ; `Pinceau` retiré | — |
| 2 | T2 terrassement | `Terrassier`, `SolAuto`, `InstantBuildHandler` (test de la cause B1 d'abord), `ControleBati`, GameTests | T1 |
| 2 | T4 outil serveur | paquets, sessions, historique, budget, GameTests, mesure du temps par tick | T3 |
| 3 | T5 outil client | `TerraTool`, `ClientTerra`, carte et entrées dans `BuildModeScreen` | T4 |
| 3 | T6 aperçu de pose | diagnostic C1 en trois captures, `SolApercu`, `BuildMode`, `FaceAvant`, `PlacementCheck` | T2 |
| 3 | T7 tuto et texte | parcours, conseils, phrase Aménagements, GameTest du parcours | T4 |
| 4 | T8 captures d'interface | cibles UiShot `terra` et `tuto` refaites, 3 échelles, corrections d'interface | T5, T6, T7 |
| 5 | T9 APRÈS | mêmes emplacements que T0, mesures `/controlebati`, captures, corrections de forme | T2, T6 |
| 5 | T10 souris, joueur 1, inspection | l'écran joué à la souris par `joueur.sh` (A9), séquence d'images d'un geste (A1), premier joueur naïf, inspection rapprochée de son monde (F1), corrections | T8 |
| 6 | T11 joueurs 2 et 3, contrôle final | deux joueurs naïfs avec correction entre les deux, puis compile, JUnit, un passage de GameTests, `checkEnv` | T9, T10 |

`BuildModeScreen.java` appartient à T5, `BuildMode.java` à T6 ; T6 ne touche à `BuildModeScreen` que pour la puce « Entrée », après T5 (même vague : T6 la pose en dernier, ou T8 la finit).

## 5. Comment chaque critère est prouvé

| critère | preuve |
|---|---|
| A1 temps réel | GameTest : une passe reçue est écrite dans le monde en 2 ticks au plus ; plus aucun paquet « zones ». Séquence de 6 images prises par `glisser` pendant un geste (T10). |
| A2 modes, pinceau | `BrosseTest` : forme ronde, bord irrégulier et stable, dégradé, tailles 3 à 21, Aplanir à la hauteur du début, clic gauche / droit, force d'un bloc au premier clic. Captures `terra-aplanir`, `-lisser`, `-elever`, `-creuser`, petite et grande taille. |
| A3 contour | Captures `terra-contour-plat`, `-pente`, `-foret`, `-nuit`, `-aplanir-cible` (anneau de hauteur visible) ; une sous shader. |
| A4 annuler, rétablir | GameTest : zone avec arbres, herbes et neige photographiée bloc par bloc, 20 gestes de modes mêlés, 20 annulations → identique ; 20 rétablissements → identique à l'état d'après ; historique présent après « quitter l'outil ». Partie de joueur (T10). |
| A5 surface | `PeauTest`, `BrosseTest` (propriété : aucune marche créée de plus d'un bloc, sur 200 terrains tirés d'une graine) ; GameTest : après un geste, surface en herbe, terre dessous, aucune colonne flottante ; inspection F1. |
| A6 règles | GameTests, un par règle : hors ville, bloc de joueur, eau profonde, emprise d'un bâtiment, aucun objet au sol, `Faconnage.estFaconne` vrai sur un remblai, habitant et joueur relevés. Budget : GameTest « pinceau 21 tenu 30 s » (150 passes), temps maximal d'un tick écrit dans le journal du chantier. |
| A7 limite | GameTest : au-delà de ±12 la colonne ne bouge plus, bit `butee` envoyé, aucun message. Capture `terra-butee`. |
| A8 interface | UiShot `screen=terra` à `1553x1011@2`, `1280x720@3`, `1553x1011@4`, relues une par une. |
| A9 souris | Journal et images de la partie à la souris (T10), avant tout joueur naïf. |
| B1 herbe | GameTest de la cause (avant correction : terre ; après : herbe) ; `/controlebati` : 0 bloc de terre nue en surface sur les six emplacements ; captures APRÈS au pied des bâtiments. |
| B2 forme | `SolTest` : contour de la plateforme non rectangulaire (au moins trois longueurs de bord différentes par côté), pente moyenne ≤ 0,45 quand la marge suffit, aucune marche de plus d'un bloc hors escarpement, idempotence. Captures AVANT / APRÈS, dont l'entrepôt du screen 3. |
| B3 mur | `SolTest` : aucun `ESCARPEMENT` sans obstacle dans la marge ; GameTest : contre un voisin, l'habillage n'est pas d'un seul bloc et son pied n'est pas une ligne droite. Capture APRÈS d'un cas contre un voisin. |
| C1 aperçu | Trois captures de diagnostic, puis AVANT / APRÈS aux angles du screen 1 sur pente, déblai côté caméra et côté opposé. |
| C2 face avant | Captures AVANT / APRÈS à distance 15, 50 et 100, sur herbe et sur pente ; réponse des trois joueurs naïfs à « où est l'entrée ? ». |
| D1 pose | GameTests : pose réussie sur 16 et sur 24 blocs de dénivelé, `ControleBati` sain (0 colonne sans sol) ; un test par refus restant du tableau. Capture AVANT / APRÈS sur l'emplacement « raide 16 ». |
| D2 pas d'alerte | Capture de la plaque sur un gros terrassement : une seule ligne, sans orange. |
| E1 tuto | GameTest du parcours (ordre, validation à la première passe, même sans effet) ; UiShot de l'étape aux 3 échelles. |
| F1 à F4 | tâches T10, T11 ; F4 : capture de la page Aménagements. |

## 6. Risques

1. **Rendu sous Iris** (fosse, contour à travers le terrain) : non garanti, voir 0.5. Repli prévu pour la fosse.
2. **Coût de lecture côté client** : la carte de pose passe de (côté + 20)² à (côté + 50)² colonnes dans le pire cas (environ 8 000 pour un grand bâtiment sur forte pente). Le cache de 600 ms de `SolApercu` existe ; si l'aperçu saccade, lire la marge par anneaux sur plusieurs images.
3. **Volume déplacé** : un bâtiment sur 24 blocs de dénivelé peut déplacer plusieurs dizaines de milliers de blocs. `Terrassier.PAR_TICK = 3000` l'étale ; à mesurer en T2 (temps par tick dans le journal), baisser le plafond si un tick dépasse 50 ms.
4. **Talus large et voisins** : le talus s'arrête aux bâtiments voisins par un escarpement. Dans une ville dense sur pente, les escarpements seront fréquents. À regarder en T9 et chez les joueurs.
5. **Idempotence** : la règle « plateforme déjà à P → talus non recalculé » suppose que le plan est rejoué au même P à chaque niveau ; un test dédié le verrouille.
6. **Correction B1** : `getSolidBlockForPos` est appelé pour toutes les cases de substitution, y compris sous les fondations profondes ; la règle « garder le sol naturel présent » doit rester la première pour ne rien changer là.
7. **Annulation et feuilles** : les feuilles sont remises avec leur état d'origine et sans mise à jour de forme ; à vérifier qu'elles ne dépérissent pas (GameTest : 200 ticks après l'annulation, même compte de feuilles).
8. **Deux peintres sur les mêmes colonnes** : l'annulation de l'un saute les positions que l'autre a changées. Accepté, dit en 0.4.
9. **Conflits de fichiers** entre T5 et T6 sur `client/build/` : propriété des fichiers fixée en section 4.
10. **Client caché partagé** : T0, T8, T9, T10 et T11 ont chacun besoin du client ; ils passent tous par `heavy.sh` et attendent leur tour.
11. **`checkEnv`** signalait en v1 un PROBLÈME étranger au chantier (touches de Xaero's World Map) : à distinguer dans le rapport s'il est toujours là.
