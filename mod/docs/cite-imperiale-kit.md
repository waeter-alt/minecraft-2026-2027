# Kit de blocs de la cité impériale

Blocs décoratifs et de construction de la cité, tous dans l'onglet créatif « Cité impériale ». Package Java : `fr.kodistan.interregne.cite.kit`.
Source de vérité : `art/cite-kit/kit_models.py` pour le catalogue ; les modèles et textures des blocs marqués « Blockbench » (toitures, façades, sol, mobilier urbain, volets, lanternes) sont faits dans Blockbench (`art/cite-kit/bbmodel/`), pas générés. Ne pas retoucher à la main les fichiers générés (`assets/interregne/blockstates|models|textures`, `data/interregne/loot_table/blocks`, `data/interregne/cite_kit/kit.json`).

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
| `tonneau_couche` | Tonneau couché | Tonneau posé sur le flanc (axe est-ouest quand il regarde le nord) | orientable (facing) |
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

## Ajouter ou retoucher un bloc

1. Décrire le bloc dans `art/cite-kit/kit_models.py` (cubes en coordonnées 0 à 16, devant vers le nord) et, si besoin, sa texture dans `kit_textures.py`.
2. `python art/cite-kit/gen_kit.py` régénère textures, modèles, blockstates, loot, traductions, ce fichier et les sources `art/cite-kit/bbmodel/*.bbmodel` (ouvrables dans Blockbench en Java Block/Item).
3. `python art/cite-kit/gen_kit.py --preview` écrit `art/cite-kit/apercu.png` (planche de contrôle de tous les modèles).
4. Le test `KitResourcesTest` vérifie que chaque bloc a blockstate, modèle, textures, loot et traduction.
