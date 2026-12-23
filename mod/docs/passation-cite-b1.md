# Passation : citadelle, chantier B1 « une ville lisible » (2026-12-03)

> **Document historique, à ne pas suivre comme consigne.** Il décrit l'état du projet à sa date. Les règles en vigueur sont dans `CLAUDE.md` (dont la fusion des PR, déléguée à Claude) ; l'état réel se lit dans git.

Pour la visite de Duncan. Le détail de ce qui est fait, des écarts et de ce qui reste pour B2 est au §10 de [`cite-imperiale-plan-logique.md`](cite-imperiale-plan-logique.md#10-appliqué-en-b1). Rien n'est poussé et aucune PR n'est ouverte.

## 1. Où entrer

- **Code** : worktree `side-projects/mc-cite-imperiale`, branche `feature/cite-imperiale`.
- **Monde** : `Cite_test` (dans `mod/run/client/saves/`, publié dans `mod/env/saves.json`, donc récupérable par `./gradlew syncEnv`). Il a été régénéré et republié après les correctifs du tour 1 (commit `83c84787`, 2026-12-03 18:46Z) : rampe de l'axe sud, chemins nivelés, portails, pied d'escalier dégagé, robes des chevaux. Faire `./gradlew syncEnv` avant la visite pour l'avoir. Pour le refaire de rien : `bash tools/cite_test_world.sh` depuis `mod/`, client fermé.
- **Lancer** : `./gradlew runClient` depuis `mod/`, en Git Bash, puis ouvrir `Cite_test`. On apparaît en créatif devant la porte sud (`3000 -32 138`). Midi fixe, sans météo ni monstres.
- Coordonnées : la fontaine est en `3000 0`. Un point (x, z) du plan se trouve en jeu en `3000 + x`, z.

## 2. Quoi regarder : le trajet de la porte sud au palais

À pied, en survie si possible (`/gamemode survival`), pour sentir les obstacles :

1. **Porte sud** (`3000 -32 138`) : on remonte l'axe vers le nord. La chaussée (x 2994…3005) est libre de la porte jusqu'à la place, et la rigole longe le côté est. Les boutiques bordent l'axe : la forge, l'apothicaire et les écuries à l'ouest, le stand de tir, la bijouterie et le bazar à l'est. Chacune a sa porte sur l'axe.
2. **Croix des échoppes** (z ≈ 48) : les diagonales SO et SE partent du bord de l'axe, pavées.
3. **Entrée de la place de la fontaine** (z ≈ 30) : la place est 2 blocs plus haute que l'axe (Y -26 contre Y -28). Le muret qui barrait la chaussée a disparu : l'axe monte sur toute sa largeur, d'un bloc tous les 4 blocs (avant `muret_avant_z34`, après `muret_apres_z40` et `axe_sud_6_z34`). À vérifier en survie : on doit monter sans sauter.
4. **Place et fontaine** : faire le tour. La taverne (ouest) et la banque (est) ouvrent au nord, sur l'anneau de la fontaine, par un portail à deux battants posé au bord de leur cour. L'HdV et le casino ont chacun leur parvis ; à l'HdV, le portail du bord rejoint la porte de la halle par un porche couvert. L'apparence de ces portails est provisoire (reprise en B2) : dire s'ils gênent.
5. **Croissant et étals** : les étals sont posés lot par lot, avec leur modèle (plus de cube violet et noir, voir §5).
6. **Grand escalier** (pied en `2991 -25 -22`, volées en x 2991 et 3009) : les paliers A à D doivent être vides. Plus de pavillons, d'orangers ni de jardinières. Au pied, le grand arbre penche à l'ouest et le saule est passé à l'est du bassin : aucune couronne au-dessus des piliers. L'allée de l'hôtel de ville part du palier C, de plain-pied, et longe le flanc de l'escalier jusqu'à la parcelle.
7. **Haut de l'escalier** : les bras ouest et est contournent le Bassin haut par son rebord et passent le canal du palais sur des ponts. Vérifier les bornes de pierre sur le bras ouest (`escalier_7_bras_ouest`).
8. **Avenue et terrasse du palais** (z ≈ -186) : le portail à quatre battants est devant l'arc de la muraille. Se retourner pour la vue sur la ville (`terrasse_palais_haut`).
9. **Toits**, de près et de dos : maisons à colombages SE (`2907 … 43`) et SO (`2914 … 66`), taverne, banque, rangée du sud-ouest (`2948 … 76`, retirée le 2026-12-07 : dans `Cite_test_80`, la maison `m3` et un dégagé pavé la remplacent), péage SO (`2858 … 124`). Le pignon doit être en crépi jusqu'au toit, sans triangle de tuiles qui dépasse.
10. **Tour du mage** (`3104 … 88`) et **banque** (parvis nord) : les deux anomalies « porte sans chemin » de la première visite.
11. **Écuries** : les 5 chevaux portent chacun leur robe (roncin, alezan, palefroi, destrier, cheval de parade), dans les box, dans les prés et une fois achetés.
12. **Les 15 blocs du kit** : bannières sur les murs, devantures des six boutiques, caisses du péage, cible du stand de tir, étals, livre de l'enchanteur, mannequin de l'armurier, table du casino. Tous ont leur modèle.

## 3. Avant / après des anomalies 01 à 08

Les captures « avant » sont celles de Duncan. Les « après » sont prises au même endroit, d'une pose déduite de l'image et du §4 du plan. Pour 06 et 07, le lieu est probable, pas certain.

**Limite** : ces huit « après » ont été refaites à 19:30Z sur le `Cite_test` régénéré (commit `6a54642a`), sans cube violet. Seule la borne de quai du pied d'escalier, retirée ensuite (`7c90fa74`), y est encore visible.

| | Avant | Après | Ce qui a changé |
|---|---|---|---|
| **01** Arbres sur la chaussée de l'axe sud | ![](img/retours-duncan/01-arbres-sur-chemins-canal.webp) | ![](img/cite-b1/apres_01_axe_sud.jpg) | Le canal ne coupe plus le milieu de l'axe (rigole sur le côté est), et il n'y a plus d'arbre sur le pavé. |
| **02** Obstacles sur l'escalier | ![](img/retours-duncan/02-escalier-palais-obstacles.webp) | ![](img/cite-b1/apres_02_escalier.jpg) | Les pavillons, orangers et piliers-portail ont quitté les marches. Deux piliers à pommeau restent au pied, sur les têtes de parapet. |
| **03** Jardinières sur un palier | ![](img/retours-duncan/03-jardinieres-sur-escalier.webp) | ![](img/cite-b1/apres_03_paliers.jpg) | Les paliers sont vides, d'un parapet à l'autre. |
| **04** Haut de l'escalier non relié au palais | ![](img/retours-duncan/04-fontaine-palais-chemins-a-relier.webp) | ![](img/cite-b1/apres_04_bassin_haut.jpg) | Des bras pavés font le tour du Bassin haut et rejoignent l'avenue. |
| **05** Tour du mage sans accès | ![](img/retours-duncan/05-tour-mage-sans-acces.webp) | ![](img/cite-b1/apres_05_tour_du_mage.jpg) | La tour est décalée de 8 blocs vers l'ouest. Sa porte donne sur la diagonale SE, avec un parvis pavé. |
| **06** Pignon coupé, toit qui dépasse | ![](img/retours-duncan/06-defaut-toit-pignon.webp) | ![](img/cite-b1/apres_06_pignon_maison.jpg) · ![](img/cite-b1/toit_maisons_SO_face.jpg) | Les pignons sont en crépi jusqu'au toit, et la rive n'a plus qu'une marche. |
| **07** Porte de la banque sur du pré | ![](img/retours-duncan/07-entree-sans-chemin.webp) | ![](img/cite-b1/apres_07_banque.jpg) | Un parvis pavé relie la porte nord à l'anneau de la fontaine. |
| **08** Allées coupées par le canal | ![](img/retours-duncan/08-allees-coupees-canal.webp) | ![](img/cite-b1/apres_08_diagonales.jpg) | Les diagonales partent du bord de l'axe, sans canal ni herbe entre les deux. |

## 4. Les autres captures (`img/cite-b1/`)

Toutes sont prises avec RouteShot sur une copie jetable de `Cite_test`, à hauteur d'yeux sauf les vues d'ensemble. Les poses sont dans `mod/docs/oneshot/cite-b1-poses.txt`.

| Lot | Fichiers |
|---|---|
| Axe sud, de la porte à la fontaine (6) | `axe_sud_1_z128` … `axe_sud_6_z34`, plus `porte_sud_depuis_barbacane` ; `muret_avant_z34` et `muret_apres_z40` pour l'entrée de la place |
| Place et fontaine, 4 côtés | `place_sud`, `place_nord`, `place_est`, `place_ouest` |
| Montée de l'escalier (7) | `escalier_1_pied`, `escalier_2_palier_D` … `escalier_6_haut`, `escalier_7_bras_ouest` |
| Palais | `terrasse_palais_vers_sud`, `terrasse_palais_haut` |
| Vue du ciel | `ciel_vertical` (voilée par le brouillard, à comparer avec `img/cite-plan-logique.png`) |
| Bords de zone | `bord_ouest_sortie_fleuve`, `bord_est_sortie_fleuve` : aucune eau répandue |
| Toits (18) | `toit_<maisons_SE, maisons_SO, taverne, banque, rangee_sud, peage>_<face, dos, pres>` (la rangée est retirée le 2026-12-07, ses captures restent pour le 100 %) |
| 15 blocs du kit | `bloc_01_banniere_imperiale` … `bloc_15_table_jeu`, `blocs_rangee`, `blocs_rangee_dos` : réparés, repris le 2026-12-03 à 18:10Z (commit `21437a29`) |
| 15 blocs en ville, après réparation | `blocs_repares_axe_sud_1_z128`, `blocs_repares_place_sud`, `blocs_repares_escalier_1_pied`, `blocs_repares_terrasse_palais_vers_sud` |
| Chevaux | `chevaux_robes_rang`, `chevaux_robes_pres`, `chevaux_robes_dos` |
| Blocs en situation | `situ_forge`, `situ_bijouterie`, `situ_casino`, `situ_hotel_des_ventes`, `situ_enchanteur`, `situ_atelier_d_armes`, `situ_etals`, `situ_peage_caisses` |

Limites des captures :
- Les 48 captures prises à 17:03Z (commit `ff3ccae2` : axe sud 1 à 4, porte sud, place, escalier, palais, ciel, bords, toits, « après » 01 à 08, et `muret_avant_z34`, l'ancienne `axe_sud_6`) précèdent les correctifs du tour 1 ; seules les lignes « 15 blocs », « Chevaux », `axe_sud_5`, `axe_sud_6` et `muret_apres_z40` sont postérieures.
- Toutes les poses ont attendu leur délai maximal (35 s) sans que le rendu se déclare stable. Quelques tronçons lointains peuvent manquer, mais aucune vue citée n'en souffre.
- `toit_peage_dos` est prise du haut du rempart : le dos du péage, collé au mur, se lit mal.

## 5. État au moment de la visite, et ce qui n'est pas fini

Fait et prouvé (preuves datées au §10.2 et §10.3 du plan) :
- **Les 15 blocs du kit sont réparés** (commit `9b167a1a`). La cause était la cible d'export de Blockbench (angles libres, que 1.21.1 refuse) : les projets sont repassés en cible 1.21.1 et réexportés depuis Blockbench. Le test `kitModelsLoadIn1211` ne tolère plus aucun modèle, et le `latest.log` du client de captures ne contient plus aucun « Failed to load model ». Une capture en jeu de chacun : `bloc_01` à `bloc_15` (commit `21437a29`).
- **Les 5 robes des chevaux sont faites** (commit `79f11000`), sans nouvelle entité : une couche de rendu peint la robe par-dessus le cheval vanilla, sur les chevaux achetés et sur ceux des box et des prés. Les textures ont été générées par un script sur le patron du modèle vanilla, pas peintes à la main ; leur source à retoucher est `art/cite-ecuries/chevaux.bbmodel`. Test `RobesTest`.
- **Le contrôleur est à 0 erreur**, sur le JSON du plan comme sur le plan réellement généré.
- **JUnit et GameTests verts** : voir le §10.2 du plan pour le décompte et l'heure du dernier passage.
- **`checkEnv`** (2026-12-03 17:07Z) : aucun `PROBLÈME`, deux avertissements de configs écrites par les clients de test dans `run/`, non recapturées volontairement (détail au §10.3 du plan).

Pas fini :
- **Les captures de marche** (axe sud 1 à 4, place, escalier, palais, toits, « après » 01 à 08) sont refaites sur le monde régénéré (`6a54642a`) ; les vues du pied d'escalier montrent encore la borne retirée en `7c90fa74`, comme le `Cite_test` publié.
- **Rien de tout cela n'a été testé en jeu par un humain.** Les preuves sont les captures, le contrôleur et les tests.

## 6. Questions ouvertes pour Duncan

1. **Chevaux** : les robes passent par une couche de rendu sur le cheval vanilla, pas par une entité `cheval_imperial`. Rien de neuf dans la sauvegarde, en dehors d'une chaîne dans les données du cheval. Les robes te conviennent-elles telles quelles, ou veux-tu les repeindre dans Blockbench ?
2. **Questions du §9 du plan appliquées telles qu'écrites** (Q3, Q4, Q8, Q10, Q11, Q12, Q15) : à confirmer en marchant. Q9 (couleur des particules de la banque), Q13 (ardoise de l'église) et Q14 (portes décentrées) restent ouvertes.
3. **À juger en jeu** : la largeur de l'axe et des diagonales, la hauteur des ponts sur la rigole et sur le canal du palais, les bornes du bras ouest, l'allure des portails posés au bord des cours (banque, taverne, palais, église, HdV) et du porche de l'HdV.
