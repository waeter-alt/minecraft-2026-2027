# Passation : citadelle à 80 %, comparatif avec la version 100 % (2026-12-07)

Pour la visite de Duncan, qui doit choisir entre la version 100 % et la version 80 %. Le détail technique (enceinte, entorses, preuves datées) est au §11 de [`cite-imperiale-plan-logique.md`](cite-imperiale-plan-logique.md#11-réduction-à-80--chantier-cite-reduction). Rien n'est poussé et aucune PR n'est ouverte.

**Rien de ce chantier n'a été testé en jeu par un humain.** Les preuves sont le contrôleur du plan, les tests (JUnit, GameTests) et des captures prises par RouteShot sur des copies jetables des deux mondes.

## 0. À lire avant de comparer : le 80 % livré sort de la fiche sur deux points

`Cite_test_80` est **une proposition (variante A), pas une décision prise à la place de Duncan**. Elle fait deux choses que la fiche lui réservait :

1. **Elle redessine des pièces « fixes » (fiche, point 3).** Les quartiers 26/27, ses terrasses à huttes, perdent plus de la moitié de leurs emplacements : les parcelles de 30 × 22 passent de **40 à 18 par côté** (Y86 : 14 → 9, Y82 : 18 → 8, Y78 : 8 → 1). La plateforme du palais tombe à 93 % (coins nord coupés), le bout du canal du palais suit les coins, et les péages sont déplacés avec leur poterne.
2. **Elle ne suit pas la forme que Duncan avait fixée.** Il avait dit environ 440 × 400, ×0,89 sur chaque côté. On a livré 448 × 450 : le nord-sud ne change pas, les coins sud rentrent de 105 blocs, et la ville finit en pointe vers le sud. Les murs latéraux deviennent obliques, et la marche de la porte sud au palais garde sa longueur.

**Pourquoi.** La fiche demandait trois choses qu'on ne peut pas tenir ensemble : 80 % de la surface, une forme ×0,89, et toutes les pièces fixes gardées telles quelles. Le script le chiffre (`python mod/tools/cite_imperiale/reduire_plan.py --variantes`, qui n'écrit rien) :

| Variante | Enceinte | Surface | Ce qu'elle casse |
|---|---|---|---|
| **A**, le monde `Cite_test_80` | 448 × 450, en pointe vers le sud | 80,2 % | quartiers 26/27 et plateforme redessinés (ci-dessus) |
| **B**, tout le fixe reste à sa place | 490 × 450 | **100 %** | rien, mais **aucune réduction possible** : les quartiers 26/27 vont du V jusqu'à 7 blocs des murs latéraux et sud, et la plateforme touche le rempart nord. Aucun côté de l'hexagone ne peut rentrer d'un seul bloc. |
| **C**, sa forme : ×0,89 autour du centre de l'emprise, le fixe rapproché par homothétie (déplacé, même forme) | 436 × 400 | 79,2 % | les 6 terrasses et la plateforme dépassent le rempart, de 3 à 17 blocs ; la porte sud recule de 29 blocs et vient sur les écuries et les maisons sud-est ; la plateforme glisse sur le grand escalier (450 cases) ; les terrasses chevauchent l'église, l'hôtel de ville, la taverne, la banque et des boutiques des deux côtés. 22 chevauchements en tout. |
| **C'**, comme C, mais toutes les pièces rapprochées, boutiques comprises | 436 × 400 | 79,2 % | même problème aux murs, et 31 chevauchements, dont le croissant sur le casino, l'HdV, la banque et la taverne |

Donc toute version à 80 % oblige à redessiner au moins une pièce fixe. Choisir **laquelle** revient à Duncan : réduire les quartiers 26/27 (A), réduire les quartiers et en plus raccourcir l'axe porte sud → palais (C), ou garder la cité à 100 % (B). Ce sont les questions 2 et 4 du §6. Tant qu'il n'a pas tranché, le point 3 de la fiche n'est pas rempli, et la branche ne doit pas être fusionnée.

## 1. La version 100 % est intacte

- La branche `feature/cite-imperiale` et le worktree `mc-cite-imperiale` n'ont reçu aucun commit.
- Le monde `Cite_test` n'a été ni régénéré ni republié : c'est toujours celui du 2026-12-03 18:46Z (B1). Son entrée dans `mod/env/saves.json` est identique à l'octet près.
- La version 80 % est un **autre monde**, `Cite_test_80`, publié à côté. `saves.json` contient les deux.

## 2. Où entrer

- **Code** : worktree `.claude/worktrees/cite-reduction` du dépôt, branche `feature/cite-reduction`, tirée de `feature/cite-imperiale` au commit `4b118d3e` (la référence 100 %).
- **Les deux mondes** : `./gradlew syncEnv` depuis `mod/`, client fermé. Il installe `Cite_test` et `Cite_test_80` dans `mod/run/client/saves/`.
- **Lancer** : `./gradlew runClient` depuis `mod/` du worktree, en Git Bash, puis ouvrir l'un des deux mondes, faire le tour, quitter, ouvrir l'autre. Dans les deux, on apparaît en créatif devant la porte sud (`3000 -32 138`), à midi fixe, sans météo ni monstres.
- **Coordonnées** : la fontaine est en `3000 0`. Un point (x, z) du plan est en jeu en `3000 + x`, z.
- **Repartir d'une copie propre** : ouvrir un monde le modifie (`level.dat`, joueur). `./gradlew syncEnv -PresetSave="Cite_test_80"` (ou `"Cite_test"`) remet la version publiée ; l'ancienne copie part dans `run/client/saves-old/`.

**Ce que le client ne permet pas de comparer.** Le client du worktree porte le code de la version 80 %. Deux choses viennent du mod et non du monde, et sont donc les mêmes dans les deux :
- l'étoile de la devanture de l'enchanteur a **8 branches** dans les deux mondes ;
- un seul vendeur de chevaux répond, celui de `SudShops`, dans les deux mondes.

Une différence vient du monde et pas de la réduction : la **borne de quai au pied du grand escalier**, retirée après la publication de `Cite_test`, n'existe que dans le 100 %.

## 3. Ce qui a changé dans la version 80 %

- **L'enceinte** passe de 172 725 à 138 460 blocs² : **80,2 %**. Elle mesure 448 × 450 blocs (au lieu de 490 × 450). Le sommet nord et la porte sud ne bougent pas. Les coins nord rentrent de 21 blocs, les portes ouest et est de 56, et les coins sud de 105 : la ville finit plus en pointe vers le sud.
- **Ce qui ne bouge pas** : la porte sud et la barbacane, l'axe, la place et la fontaine, le croissant et les étals, le grand escalier, le Bassin haut, l'avenue, le palais et ses jardins, et toutes les boutiques et services, à leur taille et à leur place. **La marche de la porte sud au palais garde donc sa longueur** : la surface retirée est prise sur les quartiers 26/27 et sur les côtés (voir §0).
- **Ce qui rétrécit, hors fiche (voir §0)** : les quartiers 26/27 (les terrasses à huttes, environ 55 % de leur surface : parcelles de 30 × 22 par côté, 14 → 9 sur Y86, 18 → 8 sur Y82, 8 → 1 sur Y78), la plateforme du palais (93 %, coins NE et NO coupés).
- **Ce qui a bougé, sans changer de taille** :
  - la **rangée sans vendeur** du sud-ouest est retirée. Sa place reçoit la maison à colombages `m3`, porte à l'ouest sur la diagonale SO, et un petit dégagé pavé ;
  - les **poternes SO et SE**, avec leurs péages et le premier tronçon de leur route, se sont rapprochées de la porte sud d'environ 33 blocs ;
  - l'**arbre du mage** est dans le pré au nord du pigeonnier ;
  - les **hameaux** ouest et est, les parcelles de la forêt et leurs routes se sont rapprochés du mur (de 33 à 40 blocs) ;
  - le **kiosque** du fond des jardins du palais, qui n'était jamais posé dans le 100 % (sa place tombait dans le bastion), est posé au premier endroit libre plus au sud.
- **Les hourds** restent sur les deux murs latéraux, devenus obliques : ils y sont posés en escalier.

## 4. Le trajet de la visite

Les mêmes points dans les deux mondes, de préférence à pied (`/gamemode survival`), pour sentir les distances. Les coordonnées sont celles des captures du comparatif.

1. **Porte sud** (`3000 -31 200`, regard nord) puis l'**axe** jusqu'à la fontaine (z 128 → 34) : quasi identiques, c'est attendu.
2. **Place** : depuis le côté est (`3027 -23 0`, regard ouest) et depuis le côté ouest (`2973 -23 0`, regard est). Le rempart est plus proche en 80 %.
3. **Montée au palais** : pied de l'escalier (`2991 -23 -20`), palier C, haut des volées. Seule la borne du pied diffère.
4. **Quartier 26** depuis le palier B (`2991 -13 -76`, regard ouest, et `2991 2 -76` pour voir par-dessus le V) : c'est là que la réduction se voit le plus.
5. **Emplacement de la rangée** (`2934 -27 76`, regard est) : la rangée en 100 %, la maison `m3` et le dégagé en 80 %.
6. **Écuries** (`3002 -29 112`, regard ouest) : acheter un cheval pour vérifier le vendeur unique.
7. **Coin sud-ouest** (poterne et péage : en 100 % vers `2875 112`, en 80 % vers `2905 126`) et **coin sud-est** (atelier d'armes et poterne : `3125 112` contre `3095 126`).
8. **Hourds du mur ouest**, de près : en 100 % vers `2770 -8 -120` (regard ouest, face au mur), en 80 % vers `2806 -8 -124` (regard vers le mur oblique).
9. **Devanture de l'enchanteur** (`3085 -24 41`, regard ouest) : l'étoile à 8 branches, la même dans les deux mondes (voir §2).
10. **Jardins du palais** : les belvédères sont plus près du mur en 80 % (25,7 blocs du centre de la tour d'angle, au lieu de 46,6).

## 5. Les images

Dans `mod/docs/img/cite-reduction/` :
- **`planche.png`** : les 20 vues côte à côte (100 % à gauche, 80 % à droite, légendées), puis les deux vues du ciel au même cadre et à la même échelle, avec une barre de 50 blocs et le contour de l'enceinte 100 % en pointillé rouge sur la carte 80 %. C'est l'image à regarder pour choisir.
- `captures_100/` et `captures_80/` : les mêmes vues en grand. Poses dans `mod/docs/oneshot/cite-reduction-poses.txt`.
- `ciel_Cite_test.png` et `ciel_Cite_test_80.png` : les cartes du ciel seules, 1 pixel par bloc, lues dans les mondes eux-mêmes (scénario `citemap`).
- `enchanteur_80/` : l'étoile à 8 branches de près, dans `Cite_test_80`.
- `rapport-reduction.txt` : le rapport chiffré du script `reduire_plan.py` (aire, chaque pièce et son traitement).

## 6. Questions ouvertes pour Duncan

Aucune n'est tranchée. La version 100 % intacte sert justement à les juger.

1. **100 % ou 80 % ?** C'est la question du chantier.
2. **Quelle pièce fixe redessiner, s'il en faut une (§0) ?** A : réduire les quartiers 26/27 (40 → 18 parcelles par côté), la plateforme (93 %), le canal du palais, et déplacer les péages, c'est-à-dire `Cite_test_80`. C : sa forme 440 × 400. Même rapprochés, les quartiers dépassent encore le rempart, donc il faut les redessiner aussi, et en plus raccourcir l'axe porte sud → palais (palais, plateforme, escalier ou porte sud). B : ne rien réduire. Aucune de ces trois options n'est prise à sa place.
3. **La marche porte sud → palais garde sa longueur.** Veut-il en plus un axe plus court (porte reculée), ou un croissant et un escalier resserrés ? Ce sont des pièces réservées.
4. **La forme** : Duncan avait décidé environ 440 × 400 (×0,89). `Cite_test_80` fait 448 × 450, en pointe vers le sud, avec des murs latéraux obliques d'environ 16°. C'est un écart à sa décision, pas un point ouvert. S'il tient au 440 × 400, c'est la variante C (§0) : il faut redessiner l'axe du palais en plus des quartiers. Si l'écu en pointe lui va, on garde A.
5. **« Deux rangées »** : les données n'en contenaient qu'une (`rangee_grand_rue_ouest`, « rue du Sud-Ouest »), sous deux noms. Seule celle-là est retirée ; les trois ruelles pavées restent. Pensait-il aussi à elles ?
6. **`m3`** a changé de place et de façade (nord → ouest), à taille égale. L'arbre du mage, les poternes et le kiosque ont bougé (§3). À valider en jeu.
7. **La borne du pied d'escalier** : republier `Cite_test` plus tard, une fois le choix fait ?
8. **Chevaux** : ce que faisait le palefrenier retiré (apparition sur une case libre, armure d'or de l'étalon, nom « <cheval> de <joueur> », refus « trop loin ») est porté dans `SudShops`. Le refus « le prix vient de changer » de l'ancien palefrenier, lui, n'est pas porté. Les robes sont associées par rang (« Pie » porte la robe grise pommelée, l'« Étalon de parade » la robe blanche caparaçonnée) : on garde, ou il faut renommer ou repeindre ?
9. **Bornes de génération** : la forêt NO, les roches NE et les champs n'ont pas bougé, si bien que la vue du ciel garde le même cadre. Les rapprocher aussi ?
10. **Hourds en escalier** sur les murs obliques : les garder, les retirer, ou les mettre ailleurs ?
11. **La clé `forgeron`** est enregistrée deux fois (`Services.Forge` et `SudShops.Smith`), le dernier gagne. À traiter dans B2 ?
12. **Toujours ouvertes depuis B1** : l'allée de l'hôtel de ville depuis le palier C, le prix des armures en diamant, la marge du joaillier, Q9 (particules de la banque), Q13 (ardoise de l'église), Q14 (portes décentrées).

## 7. Et après

- **Avant toute fusion** : Duncan choisit A, B ou C (§0). Si c'est C, il faut un nouveau plan et un nouveau monde : `Cite_test_80` ne correspond qu'à A.
- Si le 80 % de la variante A est retenu : fusionner `feature/cite-reduction` dans `feature/cite-imperiale`, puis décider du sort de `Cite_test` (le remplacer par `Cite_test_80`, ou le republier régénéré).
- Si le 100 % est retenu : il suffit de ne pas fusionner la branche. Les correctifs indépendants de la taille (étoile à 8 branches, vendeur de chevaux unique, hourds par rôle, kiosque posé, chemins de ronde accessibles) peuvent être repris à part.
- Ensuite, B2 : les boutiques selon leurs concepts.
