# Passation : cité impériale, B2a « urbanisme et vie de la cité » (2026-12-08)

Chantier autonome lancé pendant l'absence de Duncan, premier des trois chantiers B2. Branche `feature/cite-b2a` du worktree `.claude/worktrees/cite-b2a`, tirée de `origin/main` (`a461e537`). **Rien n'est poussé, aucune PR n'est ouverte.** B2b part de cette branche.

**Rien de ce chantier n'a été testé en jeu par un humain.** Les preuves sont le contrôleur du plan, les tests (518 JUnit, 125 GameTests, tous verts) et 70 captures RouteShot prises sur une copie jetable du monde `Cite_b2a`, régénéré mais **pas publié** (c'est B2b qui publie). Le détail technique et les preuves datées sont au §12 de [`cite-imperiale-plan-logique.md`](cite-imperiale-plan-logique.md#12-b2a--urbanisme-et-vie-de-la-cité-chantier-cite-b2a).

## 1. Ce qui a changé

- **Remparts** : toutes les tours font le double de leur hauteur (du pied au deck), avec étages, vis ou échelles à paliers, mâchicoulis ; courtines plus travaillées (merlons hauts, contreforts à ressauts, arcades aveugles, chemin de ronde couvert par endroits). Détail : [`cite-imperiale-murailles.md`](cite-imperiale-murailles.md), section B2a.
- **Sortie sud** : deux tours à bec devant, corps central en 3 plans, salle de garde, blason, revers côté ville, abords pavés, plus de marche entre le pont-levis et le pont.
- **Transitions entre quartiers** : une tour-porte carrée à chaque passage du V, et un escalier large à la place de la grande marche de terre (capture 09).
- **Hôtel des Ventes et casino** : façade au nord, vers la fontaine, comme la banque et l'auberge.
- **Marché** : 8 étals autour de la fontaine, chacun avec son marchand (fruitier, poissonnier, boucher, fromager, boulanger, maraîcher, volailler, épicier), ses 2 caisses de marchandise et son catalogue. Le crieur est sorti de la fontaine. Détail : [`cite-imperiale-boutiques.md`](cite-imperiale-boutiques.md).
- **Quartiers résidentiels** : 1 parcelle de maisons sur 3 gardée ; les autres sont des parcelles de hutte, herbe à plat.
- **Auberge** : plus aucun objet vanilla, plats et boissons MineColonies avec les mêmes effets.
- **Salle des portails** : 4 portails (l'arène du jour, 3 donjons). Détail : [`cite-imperiale-eglise.md`](cite-imperiale-eglise.md).
- **Bancs** : clic droit pour s'asseoir, Maj pour se relever. **Bornes** : lumière 9. **Onglet créatif** : un seul onglet « Cité impériale ».
- **Shader de test** : `./gradlew syncEnv` installe Complementary Unbound (le shaderpack déclaré dans `launcher/pack/shaderpacks/`) et l'active dans le client de test.

## 2. Où entrer

- `./gradlew syncEnv` puis `bash tools/cite_test_world.sh Cite_b2a` depuis `mod/` du worktree, client fermé : environ 2 minutes, monde jetable dans `run/client/saves/Cite_b2a`.
- `./gradlew runClient -PquickPlay="Cite_b2a"` l'ouvre directement. On apparaît en créatif devant la porte sud (`3000 -32 138`), à midi fixe.
- Coordonnées : la fontaine est en `3000 0` ; un point (x, z) du plan est en jeu en `3000 + x`, z.

## 3. Le trajet de la visite (à pied, `/gamemode survival`)

1. **Sortie sud** : depuis le pont (`/tp @s 3000 -34 240 180 0`), en marchant jusqu'à la porte, puis la vue de dos depuis l'axe (`3000 -33 128`, regard sud).
2. **Une tour de flanc** du mur ouest (plan (-178, -5)) et la **tour d'angle nord-ouest** (plan (-224, -175)) : monter jusqu'au deck par l'échelle puis la vis.
3. **Porte de ville du V ouest** : depuis la place (`2930 -26 -30`, regard vers l'ouest-nord-ouest), passer la porte et monter sur la terrasse.
4. **Place** : les 8 étals, cliquer sur chaque marchand ; le crieur en `3004 -26 16` ; les façades de l'Hôtel des Ventes et du casino depuis l'anneau.
5. **Auberge** : acheter et manger un plat, vérifier ses effets ; prendre une nuitée.
6. **Rue des terrasses** (`2905 -22 -60`, regard ouest) : les parcelles libres pour les huttes.
7. **Salle des portails**, sous l'église (`2966 -28 -89`) : le portail d'arène (nom « Arène du jour : … ») et les 3 donjons.
8. **Un banc** (dans la salle des portails, sur la place) : s'asseoir, se relever.
9. **La nuit** (`/time set midnight`) : l'axe sud, la diagonale SO et le croissant, sous le shader.
10. **L'onglet créatif** « Cité impériale ».

## 4. Les images

Dans `mod/docs/img/cite-b2a/` (JPG qualité 88, 960 × 540) ; les poses et ce que chacune prouve sont dans `mod/docs/oneshot/cite-b2a-poses.txt`.
- `Cite_b2a/` : 35 vues de jour et les mêmes `_nuit` (minuit, sous Complementary Unbound).
- `Cite_test_80/` : les « avant » au même endroit, dans le monde publié de la réduction (copie jetable).
- `murailles/` : vues et coupes hors jeu de `MurailleVueTest` (couleurs approchées, pas le rendu du jeu).
- `uishot/` : l'écran de vente de l'aubergiste et la fenêtre des portails, aux échelles GUI 2, 3 et 4.

## 5. Ce qui reste douteux (à regarder d'abord)

- **Le seuil du V vu depuis la place** (`porte_ville_ouest_place`) : sur un mur en biais, l'escalier large tramé en diagonale donne un amas de marches irrégulier, moins net qu'un escalier droit. La grande marche de terre a disparu, mais le résultat est à juger.
- **La vue de dos de la porte sud** (`porte_sud_dos`) : le revers garde un grand pan de mur, coupé par les deux escaliers en diagonale vers le chemin de ronde.
- **Les toits des tours-portes du V** n'ont pas d'avant-toit (correction d'intégration, voir murailles) ; ceux d'un mur droit en ont un.
- **Les caisses des étals** : sur les vues des marchands, prises à 4 ou 5 blocs, les caisses se lisent mal (des fruits et légumes rouges et verts sur presque tous les étals). Le test vérifie que ce sont les bonnes caisses ; leur lisibilité en jeu est à regarder de près.
- **Le catalogue de l'aubergiste** : les boissons (thé et soupes) sont rangées sous l'onglet « Plats », il n'y a pas d'onglet « Boissons » (capture `uishot/boutique-aubergiste-categorie_*`).
- **L'escalier à vis** : la vue d'en bas (`vis_dessous`) est presque noire, la tour n'a pas assez de lumière à cet étage pour une capture.
- **Les lampadaires de la capture 06 éclairent** : lumière de bloc relevée dans la save, **14 à côté de chacune des 20 `lanterne_rue` relevées** (déjà 14 dans `Cite_test_80`), et 9 sur chaque `borne` (8 à côté). Le calcul de la lumière n'était donc pas en défaut : si les rues paraissent noires la nuit, c'est le rendu sous le shader de Duncan. Les vues `_nuit` montrent ce que donne Complementary Unbound.
- **Une borne emmurée** en `2794 -13 -165` (entourée de briques de deepslate, sous un soubassement) : elle éclaire mais personne ne la voit. Elle l'était déjà dans `Cite_test_80`. À retirer ou déplacer dans B2b.
- **Pas de capture** de l'onglet créatif (UiShot ne sait pas ouvrir l'inventaire créatif vanilla) ni d'un joueur assis (RouteShot ne fait que la vue du joueur) : les preuves sont les GameTests `citeTabHoldsEveryCiteItem` et `sitOnBenchThenStandUp`.
- RouteShot a noté « TIMEOUT : 128 chunks missing » sur chaque pose : la distance de rendu demandée (20 tronçons) dépasse ce que le serveur intégré envoie. Les images ont été regardées une à une : la ville est entière dans le cadre.

## 6. Questions pour Duncan

1. **« Doubler la hauteur » des tours** : retenu du pied au deck (flanc ≈ 20 → 40, angle ≈ 23 → 46). L'autre lecture (doubler ce qui dépasse la courtine) tient en une ligne de `Tour.deck`.
2. **Le ressenti** des remparts, de la sortie sud et des portes de ville carrées (modèle Rothenburg), sur les captures.
3. **Marché** : 8 étals, 3 + 3 au sud et 1 + 1 au nord (la Rue du Croissant et le canal ne laissent qu'un étal par arc au nord), comptoirs tournés vers la fontaine ; le croissant garde son décor sans étal. Est-ce la lecture du cercle de la capture 10 ?
4. **Prix du marché** et la règle « vente > tout rachat » ajoutée contre les boucles d'argent.
5. **Auberge** : les plats gardent leur nom MineColonies (« Ragoût d'agneau »…) ; les anciens noms (« Potée du Croissant », « Hydromel »…) disparaissent. Les garder en nom personnalisé ? Les 4 boissons sont devenues un thé et trois soupes, MineColonies n'ayant aucune boisson alcoolisée. Tous les plats se mangent (GameTest `everyInnDishIsEdible`) : aucun n'a dû être remplacé.
6. **Nuitée** : son icône est l'enseigne de la taverne. La viande et le poisson crus se revendent au boucher, au poissonnier et au volailler, plus à l'aubergiste.
7. **Maisons à colombages du centre-sud** : non réduites (seules les terrasses le sont). Faut-il aussi y appliquer 1 sur 3 ?
8. **Arène du jour** : jour 1 = lundi est une hypothèse. Les destinations sont vides (les arènes vivent dans le monde `Arene Semaine`), donc le portail inscrit dans sa file sans téléporter. Comment les arènes arrivent-elles sur le serveur de la cité ? La file de l'arène est vidée à minuit, sans téléportation.
9. **Quartiers 26/27** : lus comme « leurs emprises ne bougent pas » ; on a changé ce qui est posé dans les parcelles et les bords de terrasse au droit des portes.
10. **Shader** : les captures sont sous Complementary Unbound, le seul shaderpack du dépôt. Faut-il passer à Solas (fichier `.pw.toml`, version) ?
11. **Onglet** : le guichet impérial, le trône et le tableau des intendants sont passés dans « Cité impériale ». Le tableau doit-il rester visible dans « interregne » pour les intendants ?
12. **`reduire_plan.py --verifier`** ne vérifie plus le plan courant (figé à la réduction du 2026-12-07).

## 7. Et après

- B2b part de `feature/cite-b2a` : concepts de boutiques, doubles entrées, enseignes, auvents, robinets, horloge, bannières, puis publication du monde.
- Les peaux des 8 marchands et les 7 caisses ont été faites dans Blockbench : aucun alias de peau n'a été nécessaire dans `Vendors`.
