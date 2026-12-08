# Kit de blocs de la cité impériale

Blocs décoratifs et de construction de la cité, tous dans l'onglet créatif « Cité impériale ». Package Java : `fr.kodistan.interregne.cite.kit`.
Source de vérité : `art/cite-kit/kit_models.py` pour le catalogue ; les modèles 3D et les textures de **tous** les blocs sont faits dans Blockbench (sources `art/cite-kit/bbmodel/*.bbmodel`, scripts de construction `art/cite-kit/blockbench-scripts/`), jamais générés par script. Ne pas retoucher à la main les fichiers générés (`assets/interregne/blockstates|models|textures`, `data/interregne/loot_table/blocks`, `data/interregne/cite_kit/kit.json`).

## Comment s'en servir dans un chantier de construction

- Identifiant à utiliser dans le code : `interregne:<id>` (ou `KitBlocks.get("<id>")` côté Java).
- **orientable** (propriété `facing`) : le devant du bloc regarde la direction `facing`. Pour un objet fixé à un mur (enseigne, bannière, auvent, bec de fontaine), le dos est contre le mur : `facing` = direction qui s'éloigne du mur, vers la rue.
- **escaliers de toit** : `facing` désigne la direction vers laquelle monte l'escalier, donc le côté haut regarde le faîtage. Mettre `half=bottom` pour un toit normal.
- **dalles** : propriété `type` (bottom, top, double), comme les dalles vanilla.
- **miroir** (colombage diagonal) : propriété booléenne `miroir`.
- Aucun bloc n'exige d'outil ; ils tombent toujours en se cassant (loot table à soi-même).

| Identifiant | Nom | Rôle | Orientation |
|---|---|---|---|
| `tuile_rouge` | Tuiles rouge | Toit dominant de la cité | non |
| `tuile_rouge_escalier` | Escalier de tuiles rouge | Toit dominant de la cité (marche : le côté haut regarde le faîtage) | orientable (facing, half, shape) |
| `tuile_rouge_dalle` | Dalle de tuiles rouge | Toit dominant de la cité (bas de pente, égouts) | type bottom/top/double |
| `tuile_ardoise` | Tuiles d'ardoise | Toit des bâtiments sérieux (banque, caserne, remparts) | non |
| `tuile_ardoise_escalier` | Escalier de tuiles d'ardoise | Toit des bâtiments sérieux (banque, caserne, remparts) (marche : le côté haut regarde le faîtage) | orientable (facing, half, shape) |
| `tuile_ardoise_dalle` | Dalle de tuiles d'ardoise | Toit des bâtiments sérieux (banque, caserne, remparts) (bas de pente, égouts) | type bottom/top/double |
| `tuile_violette` | Tuiles violette | Toit des lieux magiques et des quartiers de l'arcane | non |
| `tuile_violette_escalier` | Escalier de tuiles violette | Toit des lieux magiques et des quartiers de l'arcane (marche : le côté haut regarde le faîtage) | orientable (facing, half, shape) |
| `tuile_violette_dalle` | Dalle de tuiles violette | Toit des lieux magiques et des quartiers de l'arcane (bas de pente, égouts) | type bottom/top/double |
| `tuile_rouge_sombre` | Tuiles rouge sombre | Toit rouge sombre, pour varier les maisons | non |
| `tuile_rouge_sombre_escalier` | Escalier de tuiles rouge sombre | Toit rouge sombre, pour varier les maisons (marche : le côté haut regarde le faîtage) | orientable (facing, half, shape) |
| `tuile_rouge_sombre_dalle` | Dalle de tuiles rouge sombre | Toit rouge sombre, pour varier les maisons (bas de pente, égouts) | type bottom/top/double |
| `tuile_brune` | Tuiles brune | Toit brun des granges et des maisons modestes | non |
| `tuile_brune_escalier` | Escalier de tuiles brune | Toit brun des granges et des maisons modestes (marche : le côté haut regarde le faîtage) | orientable (facing, half, shape) |
| `tuile_brune_dalle` | Dalle de tuiles brune | Toit brun des granges et des maisons modestes (bas de pente, égouts) | type bottom/top/double |
| `crepi_blanc` | Crépi blanc | Mur plein blanc des bâtiments sérieux | non |
| `crepi_ocre` | Crépi ocre | Mur plein ocre des tavernes et des maisons chaudes | non |
| `colombage_brun` | Poutre brune | Poutre de colombage brune, tournée selon son axe (clic sur la face pour la poser dans le sens voulu) | propriété axis |
| `crepi_creme` | Crépi crème | Mur plein des maisons à colombages | non |
| `colombage_droit` | Colombage droit | Mur crème, poutre verticale centrale | non |
| `colombage_croix` | Colombage en croix | Mur crème, poutres en croix | non |
| `colombage_diagonale` | Colombage diagonal | Mur crème, poutre en diagonale (propriété miroir=true pour l'autre sens ; clic main vide pour basculer) | propriété miroir |
| `colombage_losange` | Colombage en losange | Mur crème, poutres en losange | non |
| `colombage_fenetre` | Colombage à fenêtre | Mur crème avec fenêtre à petits carreaux | non |
| `soubassement_pierre_moussue` | Soubassement de pierre moussue | Pied de mur en pierre moussue sous les colombages | non |
| `pave_cite_a` | Pavé de la cité (A) | Rues, première variante | non |
| `pave_cite_b` | Pavé de la cité (B) | Rues, seconde variante à mélanger avec A | non |
| `pave_place` | Pavé de place | Places et parvis, motif en losanges | non |
| `dalle_quai` | Dalle de quai | Quais du fleuve et des canaux | non |
| `lanterne_rue` | Lanterne de rue | Lampadaire sur poteau, éclaire la rue (lumière 15) | non |
| `banc` | Banc de rue | Banc en bois, dossier côté mur (le devant regarde la direction du bloc) | orientable (facing) |
| `jardiniere` | Jardinière fleurie | Bac de fleurs à poser aux fenêtres et au bord des rues | orientable (facing) |
| `fontaine_bec` | Bec de fontaine | Fontaine murale : un bec verse l'eau dans un petit bassin (dos contre le mur) | orientable (facing) |
| `borne` | Borne de pierre | Borne qui protège les coins de rue et les quais | non |
| `lanterne_suspendue` | Lanterne suspendue | Lanterne à chaîne, à suspendre sous une poutre ou un auvent (lumière 15) | non |
| `volet` | Volet bois | Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue) | orientable (facing) |
| `volet_vert` | Volet vert | Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue) | orientable (facing) |
| `volet_rouge` | Volet rouge | Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue) | orientable (facing) |
| `volet_bleu` | Volet bleu | Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue) | orientable (facing) |
| `auvent_raye_rouge` | Auvent rayé rouge | Auvent de boutique, pente vers l'extérieur (dos contre le mur) | orientable (facing) |
| `auvent_raye_bleu` | Auvent rayé bleu | Auvent de boutique, pente vers l'extérieur (dos contre le mur) | orientable (facing) |
| `auvent_raye_vert` | Auvent rayé vert | Auvent de boutique, pente vers l'extérieur (dos contre le mur) | orientable (facing) |
| `etal_marche` | Étal de marché | Comptoir de vente garni de fruits | orientable (facing) |
| `caisse_marchandises_pommes` | Caisse de pommes | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_poissons` | Caisse de poissons | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_tissus` | Caisse de tissus | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_legumes` | Caisse de légumes | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_viande` | Caisse de viande | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_fromages` | Caisse de fromages | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_pains` | Caisse de pains | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_grain` | Caisse de grain | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_oeufs` | Caisse d'œufs | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_epices` | Caisse d'épices | Caisse de marchandises pour garnir les étals et les quais | non |
| `caisse_marchandises_baies` | Caisse de baies | Caisse de marchandises pour garnir les étals et les quais | non |
| `tonneau_couche` | Tonneau couché | Tonneau posé sur le flanc (axe est-ouest quand il regarde le nord) | orientable (facing) |
| `devanture_apothicaire` | Devanture : apothicaire | Panneau de devanture de la boutique « apothicaire » : une fiole verte géante suspendue par une corde, étiquette à croix rouge. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_forgeron` | Devanture : forgeron | Panneau de devanture de la boutique « forgeron » : une enclume géante sur une console, avec son marteau et une barre incandescente. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_armurier` | Devanture : armurier | Panneau de devanture de la boutique « armurier » : un grand bouclier rouge et or devant deux épées croisées, suspendu à une traverse. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_joaillier` | Devanture : joaillier | Panneau de devanture de la boutique « joaillier » : une bague d'or géante sertie d'un saphir taillé. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_enchanteur` | Devanture : enchanteur | Panneau de devanture de la boutique « enchanteur » : un grimoire ouvert géant surmonté d'une étoile d'or, suspendu à une traverse. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_mage` | Devanture : mage | Panneau de devanture de la boutique « mage » : un chapeau de mage géant, pointu et étoilé, posé sur une console. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_ecuries` | Devanture : écuries | Panneau de devanture de la boutique « écuries » : une tête de cheval sculptée, bridée, sur une console. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_taverne` | Devanture : taverne | Panneau de devanture de la boutique « taverne » : une chope de bière géante à la mousse débordante, sur une console. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_bazar` | Devanture : bazar | Panneau de devanture de la boutique « bazar » : un sac de toile bourré de pièces d'or, suspendu par sa corde. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_banque` | Devanture : banque | Panneau de devanture de la boutique « banque » : une pièce de Couronne géante, couronne d'or au sommet, suspendue à sa chaîne. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_hotel_des_ventes` | Devanture : Hôtel des Ventes | Panneau de devanture de la boutique « Hôtel des Ventes » : un marteau de commissaire-priseur géant sur son billot, sur une console. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_casino` | Devanture : casino | Panneau de devanture de la boutique « casino » : deux dés géants, des cartes et des jetons, sur une console. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `devanture_stand_de_tir` | Devanture : stand de tir | Panneau de devanture de la boutique « stand de tir » : une cible géante criblée de flèches, suspendue à une traverse. Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte | orientable (facing) |
| `enseigne_enclume` | Enseigne : forgeron | Enseigne suspendue du métier « forgeron » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_fiole` | Enseigne : apothicaire | Enseigne suspendue du métier « apothicaire » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_gemme` | Enseigne : joaillier | Enseigne suspendue du métier « joaillier » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_livre` | Enseigne : libraire | Enseigne suspendue du métier « libraire » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_chope` | Enseigne : taverne | Enseigne suspendue du métier « taverne » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_epee` | Enseigne : armurier | Enseigne suspendue du métier « armurier » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_etoile` | Enseigne : magie | Enseigne suspendue du métier « magie » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_sac` | Enseigne : marchand | Enseigne suspendue du métier « marchand » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_fer_a_cheval` | Enseigne : maréchal-ferrant | Enseigne suspendue du métier « maréchal-ferrant » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_de` | Enseigne : jeux | Enseigne suspendue du métier « jeux » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_cloche` | Enseigne : veilleur | Enseigne suspendue du métier « veilleur » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_cible` | Enseigne : archerie | Enseigne suspendue du métier « archerie » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `enseigne_piece` | Enseigne : banque | Enseigne suspendue du métier « banque » (dos contre le mur, tourne vers l'extérieur) | orientable (facing) |
| `merlon_cite` | Merlon de la cité | Créneau de rempart avec meurtrière, à alterner avec du vide ; la meurtrière regarde la direction du bloc | orientable (facing) |
| `banniere_imperiale` | Bannière impériale | Bannière murale à la couronne impériale (dos contre le mur) | orientable (facing) |
| `girouette` | Girouette | Girouette dorée pour couronner un toit ou une tour | non |
| `cible_tir` | Cible de tir | Cible d'archerie sur chevalet (la cible regarde la direction du bloc) | orientable (facing) |
| `mannequin_armure` | Mannequin d'armure | Armure de parade sur socle, pour les armureries et le palais | orientable (facing) |
| `pot_geant` | Pot géant d'apothicaire | Enseigne décorative : énorme pot d'apothicaire à étiquette (l'étiquette regarde la direction du bloc) | orientable (facing) |
| `gemme_geante` | Gemme géante | Gemme géante sur piédestal, scintillante (lumière 10) | non |
| `livre_flottant` | Livre flottant | Grimoire ouvert qui lévite, aux pages lumineuses (lumière 8) | non |
| `machine_a_sous` | Machine à sous | Machine à sous du casino, rouleaux et levier (le devant regarde la direction du bloc) | orientable (facing) |
| `table_jeu` | Table de jeu | Table de jeu du casino : tapis vert, bords de bois sombre | non |
| `roue_roulette` | Roue de roulette | Roue de roulette sur sa table, rouge et noire | orientable (facing) |
| `lustre_dore` | Lustre doré | Lustre de cristal et d'or, à suspendre au plafond (lumière 15) | non |
| `pas_de_tir` | Pas de tir | Planche de tir du stand d'archerie : la ligne dorée regarde les cibles (le devant regarde la direction du bloc) | orientable (facing) |
| `tableau_scores` | Tableau des scores | Tableau de parchemin des meilleurs tireurs (dos contre le mur, le devant regarde la direction du bloc) | orientable (facing) |

## Devantures de boutique

Chaque boutique porte un grand panneau de devanture, un bloc `devanture_<métier>` modélisé dans Blockbench (une très grosse fiole pour l'apothicaire, une tête de cheval pour les écuries...). C'est la « publicité » de la boutique : il doit donner envie d'entrer.
- Le modèle dépasse volontairement de son bloc (limite du jeu : de -16 à 32) : environ 1,75 bloc de large et 2 de haut. Les cellules voisines (une de chaque côté, une au-dessus, une en dessous) doivent rester vides, et le mur auquel il s'accroche est juste derrière (`facing` = côté de la rue).
- Deux familles : suspendu (fiole, bouclier et épées, bague, grimoire, sac, pièce, cible : potence en fer forgé, chaînes ou corde) et sur console (enclume, chapeau de mage, tête de cheval, chope, marteau de commissaire-priseur, dés : planche et équerres de fer au pied de l'objet).
- Les poser par `Devanture.put(canvas, x, y, z, direction, "<métier>")` (package `cite.build`), jamais à la main : le test `ShopFrontSignsTest` vérifie que chaque boutique en a une, accrochée à un mur, avec la place autour.
- Métiers : apothicaire, armurier, banque, bazar, casino, ecuries, enchanteur, forgeron, hotel_des_ventes, joaillier, mage, stand_de_tir, taverne.

## Ajouter ou retoucher un bloc

1. Modéliser et peindre le bloc dans Blockbench (format Java Block/Item, devant vers le nord, dos contre le mur) : un script par bloc dans `art/cite-kit/blockbench-scripts/build*.js`, exécuté dans Blockbench par `KB.make("<id>")`, qui exporte le modèle JSON, les textures `mat_*` et le `.bbmodel` source.
2. Déclarer le bloc (identifiant, nom, rôle, propriétés) dans `art/cite-kit/kit_models.py` ; ses hitbox sont écrites par le script Blockbench dans `bb_hitboxes.json`.
3. `python art/cite-kit/gen_kit.py` régénère blockstates, loot, traductions, catalogue et ce fichier. Il ne touche ni aux modèles ni aux textures des blocs.
4. Le test `KitResourcesTest` vérifie que chaque bloc a blockstate, modèle, textures, loot et traduction.
