# Diagnostic des toits (chantier A, critère 5) — notes brutes (L10b)

Tâche lourde : `./gradlew test --tests "fr.kodistan.interregne.cite.build.CiteStructuresTest"` via `heavy.sh`, lancée le 2026-12-03 à 05:08:01Z, terminée à 05:08:30Z, BUILD SUCCESSFUL. Les vues lues ici sont **régénérées par ce passage** : fichiers datés du 2026-12-03 06:08 heure locale (05:08Z), plus récents que le lancement. Ce diagnostic est donc **reconfirmé**, et ne repose pas sur les vues du 2026-12-03 00:56. Aucun fichier Java n'a été modifié.

Les numéros de ligne correspondent au commit `ba499846` de `feature/cite-imperiale`.

## Capture 06 localisée

`retours-duncan/06-defaut-toit-pignon.webp` montre une **maison à colombages** (`maisons/MaisonColombages`) : rez-de-chaussée en pierre, un étage en crépi et colombages, volets verts, jardinières, donc `storeys = 2`, pente à 45° (`pitch = 1`). On la voit côté gouttereau, avec le pignon à droite en perspective. À gauche, on voit le rempart et un bâtiment de porte, des étals (cubes violet et noir, ce sont les blocs sans modèle du chantier B), et au premier plan une haie sur un mur de soutènement.
- **Structure** : une maison d'un groupe `maisons`, très probablement `maisons_a_colombages_sud_est` ou `_sud_ouest`, au bord de l'axe sud près de la porte sud, vu le rempart et les étals. La capture ne permet pas de dire quel lot exactement.
- **Côté** : le pignon, à droite sur la capture.
- **Ce qu'on voit** : le crépi du pignon s'arrête à peu près au niveau de l'avant-toit. Au-dessus, un triangle plein de tuiles rouges d'un bloc d'épaisseur avance d'un bloc devant le mur. C'est à la fois « le pignon coupé » et « l'aile qui dépasse » décrits par Duncan.

Le même défaut se retrouve sur **toutes** les vues de toits à pignon régénérées : maisons, taverne, banque, HdV, rangée et ruelles du sud, péage. C'est cohérent avec « présent sur presque tous les toits ».

## Cause principale : le pignon en tuiles pleines (H5, hors des quatre hypothèses)

Sur un toit à deux pentes, la rangée de colonnes au bout du faîtage (débord côté pignon, ou plan du pignon quand `over = 0`) a un voisin « hors toit ». Le code donne à ce voisin la hauteur `yBase - 1` et remplit la colonne en **blocs pleins depuis `yBase` jusqu'au toit**. Chaque bout de faîtage devient ainsi un triangle massif de tuiles :
- `build/Brush.java:436` : `lowest = … ? yBase - 1 : top[ni][nk]` ;
- `build/Brush.java:441` : `for (int y = Math.max(yBase, lowest + 1); y < t; y++) c.set(…, m.full())` ;
- même logique dans `centre/Toiture.java:194` (`out ? base[i][k] - 1`) et `:199-201`.

Ce que ça produit :
- avec `over = 1` (maisons, taverne, banque, HdV, péage, forge, écuries…), le triangle de tuiles se trouve **un bloc devant** le mur de pignon. Le crépi posé par `Brush.java:469-475` ou `Toiture.fillGables` (`:246-266`) existe bien derrière, mais il est caché, et avec lui les colombages et la fenêtre que posent `MaisonColombages.gables` (`:289-339`) et `Toiture.pignon` (`:273-321`) ;
- avec `over = 0` (rangée `Rangee.java:204` et `:410`, ruelles, `palais/Facades.java:159-160`), le triangle de tuiles **est** le plan du pignon : `setIfAir` (`Brush.java:473`) trouve des tuiles et ne pose aucun crépi.

**Correction pour B** : pour une colonne de bord, n'utiliser `yBase - 1` (`base - 1` dans Toiture) que pour le voisin hors toit situé **dans le sens de la pente**, c'est-à-dire du côté de l'égout. Côté pignon, dans l'axe du faîtage, prendre la hauteur de la colonne elle-même. La rive se réduit alors à une marche plus sa contremarche renversée (`underside`), et le pignon de crépi en retrait devient visible. Quand `over = 0`, remplir le pignon **avant** le toit, ou le remplir en `set` jusqu'à `t - 1`, pour que le crépi occupe le plan. Le contrôle `roofsClosed` prévu en B ajoute une règle : aucune colonne de rive pleine sur plus de 2 blocs de haut.

## Hypothèses H1 à H4

| | Verdict | Preuve |
|---|---|---|
| **H1** — débord d'une aile basse hors des murs d'une aile haute | **Infirmée telle que formulée, variante confirmée.** Aucune aile basse ne déborde au ras d'un pignon sur les vues. L'inverse existe en revanche sur la banque : les ailes en croix `westGable`/`eastGable` (pente 2) et le pavillon (`Banque.java:81-83`) sont plus raides que le corps principal (pente 1, `:80`). Leur rangée de débord arrière (z = `zf - 1`) tombe **dans** les murs du corps, au-dessus de son toit : `insideWalls` ne l'écarte que si `h < o.yBase()` (`Toiture.java:238`). La colonne est gagnée par l'aile haute (`:170-174`) puis remplie en plein (H5), ce qui forme des « dents » en escalier qui sortent de la pente principale. | `banque-iso.png` ; `Toiture.java:165`, `:238`, `:199` |
| **H2** — pignon arrêté à la hauteur d'une aile plus basse | **Non observée, possible en code.** `fillGables` travaille aile par aile jusqu'à `a.height` en `setIfAir` (`Toiture.java:261-263`). Sur la taverne, la banque et l'HdV, aucune aile basse ne coupe le plan de pignon d'une aile haute : les ailes en croix aboutissent sur des murs gouttereaux (`Taverne.java:73-75`, `HotelDesVentes.java:72-75`). Seul l'angle `x0`/`zf` partagé par la salle et la tour de l'HdV peut le montrer, et il est masqué par H5. Ce n'est pas la cause de la capture 06. | `taverne-est.png` ; `Toiture.java:246-266` |
| **H3** — maisons : encorbellement `j` hors du pignon | **Infirmée.** Le toit (`MaisonColombages.java:203`) et `gables()` (`:204`) reçoivent la même boîte `zb - j … zf + j`, qui est aussi celle des murs à colombages des étages (`:133-138`). Le crépi de pignon est posé, mais caché par H5. Vérifié sur `haute` (pente 2), `balcon`, `profonde`, et sur les maisons de `zone_libre_verte` (posées par `ZonesLibres` via `MaisonColombages`, `ZonesLibres.java:42`) : toutes ont un pignon en tuiles pleines, aucune n'a de crépi décalé. | `maison-haute-iso.png`, `maisons-sud-est-iso.png` |
| **H4** — `Brush.roof` sur boîtes accolées de hauteurs différentes | **Confirmée pour la rangée, à la marge.** `sud_rangee` pose une maison par boîte avec `over = 0` (`Rangee.java:204`). Entre deux maisons de hauteurs différentes, le pignon de la plus haute qui dépasse du toit voisin est en tuiles pleines (H5), sans crépi. Péage (`Peage.java:125`), ruelles (`Rangee.java:410`, arche) et église (`Cathedrale.java:319`, nef contre la tour) : un seul appel `roof` par volume, donc pas de H1/H2, mais H5 partout sur la rive libre (bout de la nef côté chevet, pignon est du péage, arche des ruelles). | `sud-rangee-iso.png`, `peage-iso.png` ; vues `sud_ruelle/ruelle-iso`, `cathedrale/eglise_et_clocher_portails-iso` (non copiées) |

## Corrections décrites pour B (aucune écrite en A)

1. **H5 (prioritaire, corrige la capture 06 et presque tous les toits)** : rive côté pignon réduite à une marche et sa contremarche dans `Brush.roof` (`:431-442`), `Toiture.build` (`:189-202`) et, si le même cas s'y présente, `Brush` `:552-561` (cône). Pignon en crépi visible, donc colombages et fenêtre visibles.
2. **Variante H1** : dans `Toiture.build`, ignorer le débord arrière (rangée hors des murs propres de l'aile) d'une aile en croix là où il tombe dans les murs d'une autre aile, **quelle que soit sa hauteur** (étendre `insideWalls`, `:234-244`, au débord). Sinon, prolonger l'aile en croix jusqu'à sa rencontre avec la pente principale (vraie noue). Le choix de faîtage reste celui de la conception : le faîtage d'une aile basse s'arrête au plan du mur de l'aile haute.
3. **H2** : remplir les pignons après la fusion, sur la carte `top` finale (`Toiture.java:220-226`), par précaution. Bas coût, aucun cas visible aujourd'hui.
4. **H3** : rien à corriger.
5. **H4** : la correction H5 suffit pour `Rangee`. Pas de factorisation nécessaire.
6. **Contrôle `roofsClosed`** (conception §5.4), avec en plus : aucune colonne de rive pleine sur plus de 2 blocs.

## Vues copiées dans `mod/docs/img/cite-toits/`

Toutes générées le 2026-12-03 à 06:08 heure locale (05:08Z) par le passage ci-dessus.

| Fichier | Source `mod/build/cite-shots/` | Ce qu'elle montre |
|---|---|---|
| `maison-haute-iso.png` | `maison_colombages/haute-iso.png` (06:08:14) | pente 2 : pignon entièrement en tuiles pleines (H5, H3 infirmée) |
| `maisons-sud-est-iso.png` | `quartier_maisons/maisons_a_colombages_sud_est-iso.png` (06:08:19) | le groupe de la capture 06 probable : tous les pignons en tuiles pleines |
| `taverne-est.png` | `taverne/taverne_auberge-est.png` (06:08:18) | pignon est de l'auberge : triangle de tuiles, aucun crépi (H5 via Toiture) |
| `banque-iso.png` | `banque/banque_imperiale-iso.png` (06:08:18) | ailes en croix qui sortent de la pente principale (variante H1) |
| `sud-rangee-iso.png` | `sud_rangee/rangee-iso.png` (06:08:15) | `over = 0` : pignons en tuiles, ressauts entre maisons (H4 + H5) |
| `peage-iso.png` | `peage/peage-iso.png` (06:08:15) | `Brush.roof` simple : rive en tuiles pleines (H5) |

Limite : ce sont des rendus de test, pas le jeu. La correction se vérifie en B par `roofsClosed` et par des captures en jeu.
