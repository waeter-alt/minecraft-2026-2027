# Passation : citadelle, chantier B1 « une ville lisible » (2026-12-03)

Pour la visite de Duncan. Le détail de ce qui est fait, des écarts et de ce qui reste pour B2 est au §10 de [`cite-imperiale-plan-logique.md`](cite-imperiale-plan-logique.md#10-appliqué-en-b1). Rien n'est poussé et aucune PR n'est ouverte.

## 1. Où entrer

- **Code** : worktree `side-projects/mc-cite-imperiale`, branche `feature/cite-imperiale`.
- **Monde** : `Cite_test` (dans `mod/run/client/saves/`, publié dans `mod/env/saves.json`, donc récupérable par `./gradlew syncEnv`). Pour le refaire de rien : `bash tools/cite_test_world.sh` depuis `mod/`, client fermé.
- **Lancer** : `./gradlew runClient` depuis `mod/`, en Git Bash, puis ouvrir `Cite_test`. On apparaît en créatif devant la porte sud (`3000 -32 138`). Midi fixe, sans météo ni monstres.
- Coordonnées : la fontaine est en `3000 0`. Un point (x, z) du plan se trouve en jeu en `3000 + x`, z.

## 2. Quoi regarder : le trajet de la porte sud au palais

À pied, en survie si possible (`/gamemode survival`), pour sentir les obstacles :

1. **Porte sud** (`3000 -32 138`) : on remonte l'axe vers le nord. La chaussée (x 2994…3005) est libre de la porte jusqu'à la croix des échoppes, et la rigole longe le côté est. Elle **ne l'est plus à l'entrée de la place** (point 3). Les boutiques bordent l'axe : la forge, l'apothicaire et les écuries à l'ouest, le stand de tir, la bijouterie et le bazar à l'est. Chacune a sa porte sur l'axe.
2. **Croix des échoppes** (z ≈ 48) : les diagonales SO et SE partent du bord de l'axe, pavées.
3. **Entrée de la place de la fontaine** (z ≈ 30) : **défaut, pas encore corrigé**. Un muret de pierre de 2 blocs barre toute la largeur de la chaussée, et les marches ne sont que côté est (captures `axe_sud_5_z48` et `axe_sud_6_z34`). La place est 2 blocs plus haute que l'axe (Y -26 contre Y -28). C'est contraire à l'objectif de B1, « marcher de la porte sud au palais sans obstacle » : la montée doit se faire sur toute la largeur de l'axe.
4. **Place et fontaine** : faire le tour. La taverne (ouest) et la banque (est) ouvrent au nord, sur l'anneau de la fontaine. L'HdV et le casino ont chacun leur parvis.
5. **Croissant et étals** : les étals sont posés lot par lot, mais leur bloc s'affiche encore en cube violet et noir.
6. **Grand escalier** (pied en `2991 -25 -22`, volées en x 2991 et 3009) : les paliers A à D doivent être vides. Plus de pavillons, d'orangers ni de jardinières.
7. **Haut de l'escalier** : les bras ouest et est contournent le Bassin haut par son rebord et passent le canal du palais sur des ponts. Vérifier les bornes de pierre sur le bras ouest (`escalier_7_bras_ouest`).
8. **Avenue et terrasse du palais** (z ≈ -186) : se retourner pour la vue sur la ville (`terrasse_palais_haut`).
9. **Toits**, de près et de dos : maisons à colombages SE (`2907 … 43`) et SO (`2914 … 66`), taverne, banque, rangée du sud-ouest (`2948 … 76`), péage SO (`2858 … 124`). Le pignon doit être en crépi jusqu'au toit, sans triangle de tuiles qui dépasse.
10. **Tour du mage** (`3104 … 88`) et **banque** (parvis nord) : les deux anomalies « porte sans chemin » de la première visite.

## 3. Avant / après des anomalies 01 à 08

Les captures « avant » sont celles de Duncan. Les « après » sont prises au même endroit, d'une pose déduite de l'image et du §4 du plan. Pour 06 et 07, le lieu est probable, pas certain.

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
| Axe sud, de la porte à la fontaine (6) | `axe_sud_1_z128` … `axe_sud_6_z34`, plus `porte_sud_depuis_barbacane` |
| Place et fontaine, 4 côtés | `place_sud`, `place_nord`, `place_est`, `place_ouest` |
| Montée de l'escalier (7) | `escalier_1_pied`, `escalier_2_palier_D` … `escalier_6_haut`, `escalier_7_bras_ouest` |
| Palais | `terrasse_palais_vers_sud`, `terrasse_palais_haut` |
| Vue du ciel | `ciel_vertical` (voilée par le brouillard, à comparer avec `img/cite-plan-logique.png`) |
| Bords de zone | `bord_ouest_sortie_fleuve`, `bord_est_sortie_fleuve` : aucune eau répandue |
| Toits (18) | `toit_<maisons_SE, maisons_SO, taverne, banque, rangee_sud, peage>_<face, dos, pres>` |
| 15 blocs sans modèle | `bloc_01_banniere_imperiale` … `bloc_15_table_jeu`, `blocs_rangee`, `blocs_rangee_dos` : **encore cassés** |
| Blocs en situation | `situ_forge`, `situ_bijouterie`, `situ_casino`, `situ_hotel_des_ventes`, `situ_enchanteur`, `situ_atelier_d_armes`, `situ_etals`, `situ_peage_caisses` |

Limites des captures :
- Toutes les poses ont attendu leur délai maximal (35 s) sans que le rendu se déclare stable. Quelques tronçons lointains peuvent manquer, mais aucune vue citée n'en souffre.
- `toit_peage_dos` est prise du haut du rempart : le dos du péage, collé au mur, se lit mal.

## 5. Ce qui n'est pas fini

- **Les 15 blocs sans modèle : bloquant de B1, pas encore levé.** Duncan a décidé (fiche, critère 4, ajout du 2026-12-03) que la réparation se fait dans ce chantier. Tant qu'elle n'est pas faite, avec une capture de chaque bloc et un `latest.log` sans « Failed to load model interregne: », B1 n'est pas fini. La cause est connue (rotations 1.21.1) et le test `kitModelsLoadIn1211` liste les 15. Le `latest.log` du client de captures (16:51Z) contient encore l'erreur pour les 15. La réparation passe par Blockbench, et elle ne relève pas de la tâche des captures.
- **Le muret à l'entrée de la place** (§2, point 3) : défaut à corriger dans B1, puisqu'il bloque le trajet de la porte sud au palais.
- **`checkEnv`** (2026-12-03 17:07Z, worktree `mc-cite-imperiale`) : aucun `PROBLÈME`, mods conformes à `env/mods.txt`. Deux avertissements : 7 configs de `run/` modifiées par rapport à `env/config`, et 27 fichiers de config locaux absents de `env/config` (FancyMenu surtout). Ce sont des réglages écrits par les clients et serveurs de test du chantier dans le dossier `run/` du worktree. Ils ne sont pas recapturés : `captureConfig` publierait ces réglages de test dans l'environnement partagé.
- **Le contrôleur sur le plan généré** : 8 erreurs. Le générateur ne trouve pas la porte de 6 grandes structures ou huttes, et la porte de la taverne est décalée de 2 blocs. Le plan JSON, lui, est à 0 erreur (détail au §10.2 du plan).
- **JUnit** : 6 tests rouges au dernier passage, plus 2 GameTests d'après le journal (§10.3 du plan).
- **Textures des chevaux** : faites, sans nouvelle entité. Les 5 robes (roncin, alezan, palefroi, destrier, cheval de parade) sont peintes par-dessus le cheval vanilla, sur les chevaux achetés et sur ceux des box et des prés. Elles ont été générées par un script sur le patron du modèle vanilla, pas peintes à la main. Leur source à retoucher dans Blockbench : `art/cite-ecuries/chevaux.bbmodel`.
- **Rien de tout cela n'a été testé en jeu par un humain.** Les preuves sont les captures, le contrôleur et les tests.

## 6. Questions ouvertes pour Duncan

Le muret de l'entrée de la place et les 15 blocs ne sont pas des questions : ce sont deux défauts à corriger dans B1 (§5).

1. **Chevaux** : les robes passent par une couche de rendu sur le cheval vanilla, pas par une entité `cheval_imperial`. Rien de neuf dans la sauvegarde, en dehors d'une chaîne dans les données du cheval. Les robes te conviennent-elles telles quelles, ou veux-tu les repeindre dans Blockbench ?
2. **Questions du §9 du plan appliquées telles qu'écrites** (Q3, Q4, Q8, Q10, Q11, Q12, Q15) : à confirmer en marchant. Q9 (couleur des particules de la banque), Q13 (ardoise de l'église) et Q14 (portes décentrées) restent ouvertes.
3. **À juger en jeu** : la largeur de l'axe et des diagonales, la hauteur des ponts sur la rigole et sur le canal du palais, les bornes du bras ouest.
