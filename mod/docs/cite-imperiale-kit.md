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
| `fontaine_bec_seul` | Bec de fontaine sans vasque | Bec de laiton seul dont le filet d'eau tombe d'un bloc : pour verser dans un bassin ou un canal (dos contre le mur) | orientable (facing) |
| `borne` | Borne de pierre | Borne qui protège les coins de rue et les quais | non |
| `lanterne_suspendue` | Lanterne suspendue | Lanterne à chaîne, à suspendre sous une poutre ou un auvent (lumière 15) | non |
| `volet` | Volet bois | Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue) | orientable (facing) |
| `volet_vert` | Volet vert | Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue) | orientable (facing) |
| `volet_rouge` | Volet rouge | Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue) | orientable (facing) |
| `volet_bleu` | Volet bleu | Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue) | orientable (facing) |
| `auvent_raye_rouge` | Auvent rayé rouge | Auvent incliné, premier rang contre le mur (dos contre le mur) ; se prolonge vers la rue par l'auvent droit de même couleur | orientable (facing) |
| `auvent_raye_rouge_droit` | Auvent rayé rouge droit | Auvent droit à lambrequin festonné, posé devant l'auvent incliné de même couleur (le lambrequin regarde la direction du bloc) | orientable (facing) |
| `auvent_raye_bleu` | Auvent rayé bleu | Auvent incliné, premier rang contre le mur (dos contre le mur) ; se prolonge vers la rue par l'auvent droit de même couleur | orientable (facing) |
| `auvent_raye_bleu_droit` | Auvent rayé bleu droit | Auvent droit à lambrequin festonné, posé devant l'auvent incliné de même couleur (le lambrequin regarde la direction du bloc) | orientable (facing) |
| `auvent_raye_vert` | Auvent rayé vert | Auvent incliné, premier rang contre le mur (dos contre le mur) ; se prolonge vers la rue par l'auvent droit de même couleur | orientable (facing) |
| `auvent_raye_vert_droit` | Auvent rayé vert droit | Auvent droit à lambrequin festonné, posé devant l'auvent incliné de même couleur (le lambrequin regarde la direction du bloc) | orientable (facing) |
| `auvent_raye_orange` | Auvent rayé orange | Auvent incliné, premier rang contre le mur (dos contre le mur) ; se prolonge vers la rue par l'auvent droit de même couleur | orientable (facing) |
| `auvent_raye_orange_droit` | Auvent rayé orange droit | Auvent droit à lambrequin festonné, posé devant l'auvent incliné de même couleur (le lambrequin regarde la direction du bloc) | orientable (facing) |
| `auvent_raye_turquoise` | Auvent rayé turquoise | Auvent incliné, premier rang contre le mur (dos contre le mur) ; se prolonge vers la rue par l'auvent droit de même couleur | orientable (facing) |
| `auvent_raye_turquoise_droit` | Auvent rayé turquoise droit | Auvent droit à lambrequin festonné, posé devant l'auvent incliné de même couleur (le lambrequin regarde la direction du bloc) | orientable (facing) |
| `auvent_raye_jaune` | Auvent rayé jaune | Auvent incliné, premier rang contre le mur (dos contre le mur) ; se prolonge vers la rue par l'auvent droit de même couleur | orientable (facing) |
| `auvent_raye_jaune_droit` | Auvent rayé jaune droit | Auvent droit à lambrequin festonné, posé devant l'auvent incliné de même couleur (le lambrequin regarde la direction du bloc) | orientable (facing) |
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
| `enseigne_ecurie` | Enseigne d'écurie | Fer à cheval en volume, ouverture en haut, sur une plaque de bois sombre, pour le pignon de l'écurie (dos contre le mur, le devant regarde la direction du bloc) | orientable (facing) |
| `merlon_cite` | Merlon de la cité | Créneau de rempart avec meurtrière, à alterner avec du vide ; la meurtrière regarde la direction du bloc | orientable (facing) |
| `banniere_imperiale` | Bannière impériale | Bannière murale à la couronne impériale (dos contre le mur) | orientable (facing) |
| `banniere_imperiale_grande` | Grande bannière impériale | Grande bannière murale à la rosace d'or (2 blocs de large, 3 de haut), ancrée sur sa cellule du milieu : la cellule au-dessus, celle en dessous et les côtés restent vides (dos contre le mur) | orientable (facing) |
| `girouette` | Girouette | Girouette dorée pour couronner un toit ou une tour | non |
| `girouette_fer_a_cheval` | Girouette au fer à cheval | Épi de girouette doré surmonté du fer à cheval de l'enseigne d'écurie, pour le lanternon de l'écurie | non |
| `cible_tir` | Cible de tir | Cible d'archerie sur chevalet (la cible regarde la direction du bloc) | orientable (facing) |
| `cible_tir_rouge` | Cible de tir rouge | Cible basculante du jeu de tir, la plus proche, grand disque rouge et blanc (la cible regarde la direction du bloc) | orientable (facing) |
| `cible_tir_bleue` | Cible de tir bleue | Cible basculante du jeu de tir, glissante, disque bleu et blanc (la cible regarde la direction du bloc) | orientable (facing) |
| `cible_tir_or` | Cible de tir d'or | Cible basculante du jeu de tir, la plus lointaine, petit disque d'or (la cible regarde la direction du bloc) | orientable (facing) |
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
| `plancher` | Plancher | Plancher et bardage de planches brunes | non |
| `pierre_taillee` | Pierre taillée | Pierre de taille claire des murs et soubassements | non |
| `pierre_chainage` | Pierre de chaînage | Grosse pierre d'angle claire des chaînages, piles et encadrements | non |
| `brique_cheminee` | Brique de cheminée | Brique rouge des cheminées | non |
| `marbre` | Marbre blanc | Marbre veiné de la banque | non |
| `colonne_fut` | Fût de colonne cannelé | Tronçon de colonne de marbre cannelée, 2,5 blocs de diamètre, centré sur son bloc : les cellules voisines restent libres | orientable (facing) |
| `colonne_chapiteau` | Chapiteau de colonne | Chapiteau à volutes et filets d'or, à poser sur le fût (les volutes regardent la direction du bloc et son opposé) | orientable (facing) |
| `crepi_bleu_nuit` | Crépi bleu nuit | Mur bleu nuit de l'Hôtel des Ventes et de l'enchanteur | non |
| `crepi_noir` | Crépi noir | Mur noir du casino | non |
| `crepi_violet` | Crépi violet | Mur violet du casino et de la tour du mage | non |
| `crepi_sauge` | Crépi vert sauge | Mur vert sauge de l'apothicaire | non |
| `poutre_laiton` | Poutre cerclée de laiton | Poutre sombre cerclée de laiton, tournée selon son axe | propriété axis |
| `neon_cyan` | Néon cyan | Bandeau lumineux à deux tubes cyan du casino (lumière 15) | non |
| `pierre_noire` | Pierre noire | Moellons de pierre noire de la forge | non |
| `brique_sombre` | Brique sombre | Brique sombre et noircie de la cheminée de la forge | non |
| `bardage_clair` | Bardage clair | Planches claires à recouvrement des écuries | non |
| `peau_tendue` | Peau tendue | Panneau de cuir tendu et lacé de l'atelier d'armes | non |
| `cristal_flottant` | Cristal flottant | Cristal arcanique qui flotte dans l'air, autour de la tour du mage (lumière 12) | non |
| `rune_lumineuse` | Rune lumineuse | Plaque de pierre gravée d'une rune lumineuse (dos contre le mur, lumière 9) | orientable (facing) |
| `herbes_sechees` | Herbes séchées | Bottes d'herbes qui sèchent sous une perche, à suspendre sous un auvent ou une poutre | non |
| `ballot` | Ballot de marchandises | Ballot de toile ficelé, surmonté d'un petit ballot rouge, pour le bazar et les quais | non |
| `cadre_dore` | Cadre doré | Moulure dorée des vitrines, tournée selon son axe | propriété axis |
| `fanion` | Fanions | Guirlande de fanions sur une corde, tendue le long de la direction perpendiculaire au bloc | orientable (facing) |
| `dalle_couverture` | Dalles de couverture | Couverture en dalles de pierre claire du temple de la banque | non |
| `dalle_couverture_escalier` | Escalier : dalles de couverture | Couverture en dalles de pierre claire du temple de la banque (marche : le côté haut regarde le faîtage) | orientable (facing, half, shape) |
| `dalle_couverture_dalle` | Dalle : dalles de couverture | Couverture en dalles de pierre claire du temple de la banque (bas de pente, égouts) | type bottom/top/double |
| `chaume` | Chaume | Toit de chaume des écuries | non |
| `chaume_escalier` | Escalier : chaume | Toit de chaume des écuries (marche : le côté haut regarde le faîtage) | orientable (facing, half, shape) |
| `chaume_dalle` | Dalle : chaume | Toit de chaume des écuries (bas de pente, égouts) | type bottom/top/double |
| `tuile_turquoise` | Tuiles turquoise | Toit turquoise du bazar | non |
| `tuile_turquoise_escalier` | Escalier : tuiles turquoise | Toit turquoise du bazar (marche : le côté haut regarde le faîtage) | orientable (facing, half, shape) |
| `tuile_turquoise_dalle` | Dalle : tuiles turquoise | Toit turquoise du bazar (bas de pente, égouts) | type bottom/top/double |
| `tuile_verte` | Tuiles vertes | Toit vert du stand de tir | non |
| `tuile_verte_escalier` | Escalier : tuiles vertes | Toit vert du stand de tir (marche : le côté haut regarde le faîtage) | orientable (facing, half, shape) |
| `tuile_verte_dalle` | Dalle : tuiles vertes | Toit vert du stand de tir (bas de pente, égouts) | type bottom/top/double |
| `toile_tente_orange` | Toile de tente orange | Toile de tente du bazar | non |
| `toile_tente_orange_escalier` | Escalier de toile de tente orange | Pente de toile de tente du bazar (le côté haut regarde le faîte) | orientable (facing, half, shape) |
| `toile_tente_turquoise` | Toile de tente turquoise | Toile de tente du bazar | non |
| `toile_tente_turquoise_escalier` | Escalier de toile de tente turquoise | Pente de toile de tente du bazar (le côté haut regarde le faîte) | orientable (facing, half, shape) |
| `toile_tente_jaune` | Toile de tente jaune | Toile de tente du bazar | non |
| `toile_tente_jaune_escalier` | Escalier de toile de tente jaune | Pente de toile de tente du bazar (le côté haut regarde le faîte) | orientable (facing, half, shape) |
| `vitre_plombee` | Vitre plombée | Vitre à losanges sertis de plomb, se raccorde aux murs et aux vitres voisines comme une vitre | raccords aux voisins (north, east, south, west) |
| `porte_cloutee` | Porte cloutée | Porte de chêne clair à pentures de fer ; fermée, sa face cloutée regarde la rue (Brush.door) | porte (facing, half, hinge, open) |
| `porte_sombre` | Porte sombre | Porte de chêne sombre à pentures de fer ; fermée, sa face cloutée regarde la rue (Brush.door) | porte (facing, half, hinge, open) |
| `rambarde` | Rambarde | Rambarde de bois à main courante, se raccorde comme une barrière (tags fences et wooden_fences) | raccords aux voisins (north, east, south, west) |
| `lanterne` | Lanterne | Lanterne de fer à verre jaune, posée ou suspendue comme la lanterne vanilla (lumière 15) | posée ou suspendue (hanging) |
| `haie` | Haie taillée | Haie de buis taillée, dessinée comme un feuillage (ne pourrit jamais) | non |

## Devantures de boutique

Chaque boutique porte un grand panneau de devanture, un bloc `devanture_<métier>` modélisé dans Blockbench (une très grosse fiole pour l'apothicaire, une tête de cheval pour les écuries...). C'est la « publicité » de la boutique : il doit donner envie d'entrer.
- Le modèle dépasse volontairement de son bloc (limite du jeu : de -16 à 32) : environ 1,75 bloc de large et 2 de haut. Les cellules voisines (une de chaque côté, une au-dessus, une en dessous) doivent rester vides, et le mur auquel il s'accroche est juste derrière (`facing` = côté de la rue).
- Deux familles : suspendu (fiole, bouclier et épées, bague, grimoire, sac, pièce, cible : potence en fer forgé, chaînes ou corde) et sur console (enclume, chapeau de mage, tête de cheval, chope, marteau de commissaire-priseur, dés : planche et équerres de fer au pied de l'objet).
- Les poser par `Devanture.put(canvas, x, y, z, direction, "<métier>")` (package `cite.build`), jamais à la main : le test `ShopFrontSignsTest` vérifie que chaque boutique en a une, accrochée à un mur, avec la place autour.
- Métiers : apothicaire, armurier, banque, bazar, casino, ecuries, enchanteur, forgeron, hotel_des_ventes, joaillier, mage, stand_de_tir, taverne.

## Genres vanilla, blocs en Java et pièces géantes

- **Portes** (`door`) : 8 modèles par porte (`<id>_bas|haut_gauche|droite[_ouverte]`), même table de blockstate que les portes vanilla, icône d'item plate (`textures/item/<id>.png`), butin seulement sur la moitié basse. Fermée, la face cloutée (face ouest du modèle sans rotation) regarde le côté d'où l'on pose la porte, la rue quand `Brush.door` la pose.
- **Vitre** (`pane`) et **rambarde** (`fence`) : un modèle par jeu de raccords (`<id>_seul`, `<id>_n`, `<id>_ne`…, lettres n, e, s, w), exporté du même `.bbmodel` par `KB.saveSet`.
- **Lanterne** (`lantern`) : `<id>` posée, `<id>_pendue` suspendue. **Haie** (`leaves`) : un modèle, non occultant comme un feuillage.
- **Blocs en Java** (hors `kit.json`) : `ampoule_casino`, `foyer_effets`, `horloge_clocher`, `horloge_lanternon`, `banniere_imperiale_tissu`. Les aiguilles des horloges et la bannière en tissu sont des modèles GeckoLib (`geo/block`, `animations/block`, sources `bbmodel/<id>_geo.bbmodel`) ; leur modèle de bloc ne sert qu'à l'item et aux particules.
- **Pièces géantes** (`geants.json`) : modélisées entières dans Blockbench puis découpées en tuiles par `KB.saveGeant("<id>")`, qui écrit les modèles `<id>_t<part>`, le modèle réduit d'item `<id>_objet` et les cellules occupées dans `geants_cellules.json` (cellule occupée si les cubes en couvrent au moins un quart). Toujours posées par `Geant.put`. Le blockstate couvre les 64 parts × 4 orientations ; les parts sans tuile pointent vers `geant_vide`.


## Ajouter ou retoucher un bloc

1. Modéliser et peindre le bloc dans Blockbench (format Java Block/Item, devant vers le nord, dos contre le mur) : un script par bloc dans `art/cite-kit/blockbench-scripts/build*.js`, exécuté dans Blockbench par `KB.make("<id>")`, qui exporte le modèle JSON, les textures `mat_*` et le `.bbmodel` source.
2. Déclarer le bloc (identifiant, nom, rôle, propriétés) dans `art/cite-kit/kit_models.py` ; ses hitbox sont écrites par le script Blockbench dans `bb_hitboxes.json`.
3. `python art/cite-kit/gen_kit.py` régénère blockstates, loot, traductions, catalogue et ce fichier. Il ne touche ni aux modèles ni aux textures des blocs.
4. Le test `KitResourcesTest` vérifie que chaque bloc a blockstate, modèle, textures, loot et traduction.
