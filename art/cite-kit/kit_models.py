"""Catalogue des blocs du kit (identifiants, noms, rôles, propriétés). Les modèles 3D et les textures de tous les blocs sont faits dans Blockbench :
sources .bbmodel dans art/cite-kit/bbmodel, scripts de construction dans art/cite-kit/blockbench-scripts. Ce fichier ne décrit plus aucun cube."""
from kit_textures import SIGNS

ALL_FACES = ("north", "south", "east", "west", "up", "down")


def C(frm, to, tex, rot=None, faces=None, hit=True, name=None):
    """Un cube. rot = (axe, angle, origine). faces = {face: (texture, uv|None)} remplace la texture d'une face."""
    return dict(frm=list(frm), to=list(to), tex=tex, rot=rot, faces=faces or {}, hit=hit, name=name)


BLOCKS = []


def add(id, nom, kind, role, orient="non", cubes=None, tex=None, base=None, light=0, sound="stone", hardness=2.0,
        hitbox=None, cutout=False, parent_full=False, seat=False):
    """seat=True : un clic droit fait asseoir le joueur sur le bloc (KitSeatBlock)."""
    BLOCKS.append(dict(id=id, name=nom, kind=kind, role=role, orient=orient, cubes=cubes, tex=tex, base=base,
                       light=light, sound=sound, hardness=hardness, hitbox=hitbox, cutout=cutout, bb=False, seat=seat))


# 1. Toitures -------------------------------------------------------------
for key, nom, role in (("rouge", "rouge", "Toit dominant de la cité"), ("ardoise", "d'ardoise", "Toit des bâtiments sérieux (banque, caserne, remparts)"),
                       ("violette", "violette", "Toit des lieux magiques et des quartiers de l'arcane")):
    t = "tuile_" + key
    add(t, "Tuiles " + nom, "full", role, tex=t, sound="stone", hardness=1.5)
    add(t + "_escalier", "Escalier de tuiles " + nom, "stairs", role + " (marche : le côté haut regarde le faîtage)", orient="stairs", base=t, tex=t, sound="stone", hardness=1.5)
    add(t + "_dalle", "Dalle de tuiles " + nom, "slab", role + " (bas de pente, égouts)", orient="dalle", base=t, tex=t, sound="stone", hardness=1.5)

# Toitures ajoutées au kit dans Blockbench (rouge sombre, brune)
for key, nom, role in (("rouge_sombre", "rouge sombre", "Toit rouge sombre, pour varier les maisons"), ("brune", "brune", "Toit brun des granges et des maisons modestes")):
    t = "tuile_" + key
    add(t, "Tuiles " + nom, "full", role, tex=t, sound="stone", hardness=1.5)
    add(t + "_escalier", "Escalier de tuiles " + nom, "stairs", role + " (marche : le côté haut regarde le faîtage)", orient="stairs", base=t, tex=t, sound="stone", hardness=1.5)
    add(t + "_dalle", "Dalle de tuiles " + nom, "slab", role + " (bas de pente, égouts)", orient="dalle", base=t, tex=t, sound="stone", hardness=1.5)

# 2. Façades --------------------------------------------------------------
add("crepi_blanc", "Crépi blanc", "full", "Mur plein blanc des bâtiments sérieux", tex="crepi_blanc", hardness=1.5)
add("crepi_ocre", "Crépi ocre", "full", "Mur plein ocre des tavernes et des maisons chaudes", tex="crepi_ocre", hardness=1.5)
add("colombage_brun", "Poutre brune", "pillar", "Poutre de colombage brune, tournée selon son axe (clic sur la face pour la poser dans le sens voulu)", orient="axe", tex="colombage_brun", sound="wood", hardness=1.5)
add("crepi_creme", "Crépi crème", "full", "Mur plein des maisons à colombages", tex="crepi_creme", hardness=1.5)
add("colombage_droit", "Colombage droit", "full", "Mur crème, poutre verticale centrale", tex="colombage_droit", hardness=1.5)
add("colombage_croix", "Colombage en croix", "full", "Mur crème, poutres en croix", tex="colombage_croix", hardness=1.5)
add("colombage_diagonale", "Colombage diagonal", "mirror", "Mur crème, poutre en diagonale (propriété miroir=true pour l'autre sens ; clic main vide pour basculer)", orient="miroir", tex="colombage_diagonale", hardness=1.5)
add("colombage_losange", "Colombage en losange", "full", "Mur crème, poutres en losange", tex="colombage_losange", hardness=1.5)
add("colombage_fenetre", "Colombage à fenêtre", "full", "Mur crème avec fenêtre à petits carreaux", tex="colombage_fenetre", hardness=1.5)
add("soubassement_pierre_moussue", "Soubassement de pierre moussue", "full", "Pied de mur en pierre moussue sous les colombages", tex="soubassement_pierre_moussue", hardness=2.0)

# 3. Sol ------------------------------------------------------------------
add("pave_cite_a", "Pavé de la cité (A)", "full", "Rues, première variante", tex="pave_cite_a", hardness=1.5)
add("pave_cite_b", "Pavé de la cité (B)", "full", "Rues, seconde variante à mélanger avec A", tex="pave_cite_b", hardness=1.5)
add("pave_place", "Pavé de place", "full", "Places et parvis, motif en losanges", tex="pave_place", hardness=1.5)
add("dalle_quai", "Dalle de quai", "full", "Quais du fleuve et des canaux", tex="dalle_quai", hardness=1.5)

# 4. Mobilier urbain ------------------------------------------------------
add("lanterne_rue", "Lanterne de rue", "deco", "Lampadaire sur poteau, éclaire la rue (lumière 15)", light=15, sound="lantern", hardness=1.0)
add("banc", "Banc de rue", "facing", "Banc en bois, dossier côté mur (le devant regarde la direction du bloc)", orient="facing", hardness=1.5, sound="wood", seat=True)
add("jardiniere", "Jardinière fleurie", "facing", "Bac de fleurs à poser aux fenêtres et au bord des rues", orient="facing", hardness=1.0, sound="wood")
add("fontaine_bec", "Bec de fontaine", "facing", "Fontaine murale : un bec verse l'eau dans un petit bassin (dos contre le mur)", orient="facing", hardness=2.0)
add("fontaine_bec_seul", "Bec de fontaine sans vasque", "facing", "Bec de laiton seul dont le filet d'eau tombe d'un bloc : pour verser dans un bassin ou un canal (dos contre le mur)", orient="facing", hardness=2.0)
add("borne", "Borne de pierre", "deco", "Borne qui protège les coins de rue et les quais", light=9, hardness=2.0)

add("lanterne_suspendue", "Lanterne suspendue", "deco", "Lanterne à chaîne, à suspendre sous une poutre ou un auvent (lumière 15)", light=15, sound="lantern", hardness=1.0)
for key, nom in (("", "bois"), ("_vert", "vert"), ("_rouge", "rouge"), ("_bleu", "bleu")):
    add("volet" + key, "Volet " + nom, "facing", "Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue)", orient="facing", sound="wood", hardness=1.0)

# 5. Commerce -------------------------------------------------------------
# Auvents (B2b) : deux modèles par couleur, à combiner (Auvent.pose) : l'incliné contre le mur, puis les droits devant lui, le dernier montrant son lambrequin.
for key, nom in (("rouge", "rouge"), ("bleu", "bleu"), ("vert", "vert"), ("orange", "orange"), ("turquoise", "turquoise"), ("jaune", "jaune")):
    add("auvent_raye_" + key, "Auvent rayé " + nom, "facing", "Auvent incliné, premier rang contre le mur (dos contre le mur) ; se prolonge vers la rue par l'auvent droit de même couleur", orient="facing", sound="wool", hardness=0.8)
    add("auvent_raye_" + key + "_droit", "Auvent rayé " + nom + " droit", "facing", "Auvent droit à lambrequin festonné, posé devant l'auvent incliné de même couleur (le lambrequin regarde la direction du bloc)", orient="facing", sound="wool", hardness=0.8)
add("etal_marche", "Étal de marché", "facing", "Comptoir de vente garni de fruits", orient="facing", hardness=1.5, sound="wood")
for key, nom, tex in (("pommes", "de pommes", "kit_pommes"), ("poissons", "de poissons", "kit_poissons"),
                      ("tissus", "de tissus", "kit_tissus"), ("legumes", "de légumes", "kit_legumes")):
    add("caisse_marchandises_" + key, "Caisse " + nom, "deco", "Caisse de marchandises pour garnir les étals et les quais", hardness=1.0, sound="wood")
# Caisses des marchands de la place (B2a) : même caisse de bois 14 × 11,5 × 14 que celle des pommes, d'où la même hitbox.
for key, nom in (("viande", "de viande"), ("fromages", "de fromages"), ("pains", "de pains"), ("grain", "de grain"),
                 ("oeufs", "d'œufs"), ("epices", "d'épices"), ("baies", "de baies")):
    add("caisse_marchandises_" + key, "Caisse " + nom, "deco", "Caisse de marchandises pour garnir les étals et les quais", hardness=1.0, sound="wood",
        hitbox=[[1, 0, 1, 15, 11.5, 15]])
add("tonneau_couche", "Tonneau couché", "facing", "Tonneau posé sur le flanc (axe est-ouest quand il regarde le nord)", orient="facing", hardness=1.5, sound="wood")

# Devantures : grands panneaux de boutique, un par métier (modèles Blockbench dépassant du bloc : environ 2 blocs de haut, un demi-bloc de chaque côté)
DEVANTURES = (
    ("apothicaire", "apothicaire", "Une fiole verte géante suspendue par une corde, étiquette à croix rouge"),
    ("forgeron", "forgeron", "Une enclume géante sur une console, avec son marteau et une barre incandescente"),
    ("armurier", "armurier", "Un grand bouclier rouge et or devant deux épées croisées, suspendu à une traverse"),
    ("joaillier", "joaillier", "Une bague d'or géante sertie d'un saphir taillé"),
    ("enchanteur", "enchanteur", "Un grimoire ouvert géant surmonté d'une étoile d'or, suspendu à une traverse"),
    ("mage", "mage", "Un chapeau de mage géant, pointu et étoilé, posé sur une console"),
    ("ecuries", "écuries", "Une tête de cheval sculptée, bridée, sur une console"),
    ("taverne", "taverne", "Une chope de bière géante à la mousse débordante, sur une console"),
    ("bazar", "bazar", "Un sac de toile bourré de pièces d'or, suspendu par sa corde"),
    ("banque", "banque", "Une pièce de Couronne géante, couronne d'or au sommet, suspendue à sa chaîne"),
    ("hotel_des_ventes", "Hôtel des Ventes", "Un marteau de commissaire-priseur géant sur son billot, sur une console"),
    ("casino", "casino", "Deux dés géants, des cartes et des jetons, sur une console"),
    ("stand_de_tir", "stand de tir", "Une cible géante criblée de flèches, suspendue à une traverse"),
)
for key, nom, what in DEVANTURES:
    add("devanture_" + key, "Devanture : " + nom, "facing", "Panneau de devanture de la boutique « " + nom + " » : " + what.lower()[0:1] + what[1:] + ". Dos contre le mur, tourne vers la rue ; se pose au-dessus de la porte", orient="facing", hardness=1.5, sound="wood")

SIGN_NAMES = {"enclume": "forgeron", "fiole": "apothicaire", "gemme": "joaillier", "livre": "libraire", "chope": "taverne", "epee": "armurier",
              "etoile": "magie", "sac": "marchand", "fer_a_cheval": "maréchal-ferrant", "cible": "archerie", "de": "jeux", "piece": "banque", "cloche": "veilleur"}
for s in SIGNS:
    tex = "enseigne_" + s
    add("enseigne_" + s, "Enseigne : " + SIGN_NAMES[s], "facing", "Enseigne suspendue du métier « " + SIGN_NAMES[s] + " » (dos contre le mur, tourne vers l'extérieur)", orient="facing", hardness=1.0, sound="wood")
# Hutte Écurie (build8.js) : un fer à cheval en volume, à plat sur une plaque de bois sombre, collé au mur derrière lui.
add("enseigne_ecurie", "Enseigne d'écurie", "facing", "Fer à cheval en volume, ouverture en haut, sur une plaque de bois sombre, pour le pignon de l'écurie (dos contre le mur, le devant regarde la direction du bloc)", orient="facing", hardness=1.0, sound="metal")

# 6. Remparts et palais ---------------------------------------------------
add("merlon_cite", "Merlon de la cité", "facing", "Créneau de rempart avec meurtrière, à alterner avec du vide ; la meurtrière regarde la direction du bloc", orient="facing", hardness=2.5)
add("banniere_imperiale", "Bannière impériale", "facing", "Bannière murale à la couronne impériale (dos contre le mur)", orient="facing", sound="wool", hardness=0.8, cutout=True)
add("banniere_imperiale_grande", "Grande bannière impériale", "facing", "Grande bannière murale à la rosace d'or (2 blocs de large, 3 de haut), ancrée sur sa cellule du milieu : la cellule au-dessus, celle en dessous et les côtés restent vides (dos contre le mur)", orient="facing", sound="wool", hardness=0.8, cutout=True)
add("girouette", "Girouette", "deco", "Girouette dorée pour couronner un toit ou une tour", sound="metal", hardness=1.0, cutout=True)
add("girouette_fer_a_cheval", "Girouette au fer à cheval", "deco", "Épi de girouette doré surmonté du fer à cheval de l'enseigne d'écurie, pour le lanternon de l'écurie", sound="metal", hardness=1.0, cutout=True)

# 7. Ambiance -------------------------------------------------------------
add("cible_tir", "Cible de tir", "facing", "Cible d'archerie sur chevalet (la cible regarde la direction du bloc)", orient="facing", hardness=1.0, sound="wood")
# Cibles du mini-jeu du stand fermé (cite-retouches-1) : la couleur dit la valeur ; disque centré à 1,25 bloc du sol (ArcheryRange.CENTRE_HEIGHT),
# basculé par le jeu autour de son arête basse (BlockDisplay). Rayon du disque : 0,60 (rouge), 0,50 (bleue), 0,35 (or).
for key, nom, what in (("rouge", "rouge", "la plus proche, grand disque rouge et blanc"), ("bleue", "bleue", "glissante, disque bleu et blanc"),
                       ("or", "d'or", "la plus lointaine, petit disque d'or")):
    add("cible_tir_" + key, "Cible de tir " + nom, "facing", "Cible basculante du jeu de tir, " + what + " (la cible regarde la direction du bloc)", orient="facing", hardness=1.0, sound="wood")
add("mannequin_armure", "Mannequin d'armure", "facing", "Armure de parade sur socle, pour les armureries et le palais", orient="facing", hardness=1.5, sound="metal")
add("pot_geant", "Pot géant d'apothicaire", "facing", "Enseigne décorative : énorme pot d'apothicaire à étiquette (l'étiquette regarde la direction du bloc)", orient="facing", hardness=1.5, sound="glass")
add("gemme_geante", "Gemme géante", "deco", "Gemme géante sur piédestal, scintillante (lumière 10)", light=10, sound="glass", hardness=1.5)
add("livre_flottant", "Livre flottant", "deco", "Grimoire ouvert qui lévite, aux pages lumineuses (lumière 8)", light=8, sound="wood", hardness=1.0)

# 8. Jeux : casino et stand de tir ------------------------------------------
add("machine_a_sous", "Machine à sous", "facing", "Machine à sous du casino, rouleaux et levier (le devant regarde la direction du bloc)", orient="facing", hardness=2.0, sound="metal")
add("table_jeu", "Table de jeu", "deco", "Table de jeu du casino : tapis vert, bords de bois sombre", hardness=1.5, sound="wood")
add("roue_roulette", "Roue de roulette", "facing", "Roue de roulette sur sa table, rouge et noire", orient="facing", hardness=1.5, sound="wood")
add("lustre_dore", "Lustre doré", "deco", "Lustre de cristal et d'or, à suspendre au plafond (lumière 15)", light=15, sound="lantern", hardness=1.0)
add("pas_de_tir", "Pas de tir", "facing", "Planche de tir du stand d'archerie : la ligne dorée regarde les cibles (le devant regarde la direction du bloc)", orient="facing", hardness=1.5, sound="wood")
add("tableau_scores", "Tableau des scores", "facing", "Tableau de parchemin des meilleurs tireurs (dos contre le mur, le devant regarde la direction du bloc)", orient="facing", hardness=1.5, sound="wood")


# 9. Cité B2b : palettes et matériaux des boutiques ------------------------------------
add("plancher", "Plancher", "full", "Plancher et bardage de planches brunes", tex="plancher", sound="wood", hardness=1.5)
add("pierre_taillee", "Pierre taillée", "full", "Pierre de taille claire des murs et soubassements", tex="pierre_taillee", hardness=2.0)
add("pierre_chainage", "Pierre de chaînage", "full", "Grosse pierre d'angle claire des chaînages, piles et encadrements", tex="pierre_chainage", hardness=2.0)
add("brique_cheminee", "Brique de cheminée", "full", "Brique rouge des cheminées", tex="brique_cheminee", hardness=2.0)
add("marbre", "Marbre blanc", "full", "Marbre veiné de la banque", tex="marbre", hardness=2.0)
add("colonne_fut", "Fût de colonne cannelé", "facing", "Tronçon de colonne de marbre cannelée, 2,5 blocs de diamètre, centré sur son bloc : les cellules voisines restent libres", orient="facing", hardness=2.0)
add("colonne_chapiteau", "Chapiteau de colonne", "facing", "Chapiteau à volutes et filets d'or, à poser sur le fût (les volutes regardent la direction du bloc et son opposé)", orient="facing", hardness=2.0)
add("crepi_bleu_nuit", "Crépi bleu nuit", "full", "Mur bleu nuit de l'Hôtel des Ventes et de l'enchanteur", tex="crepi_bleu_nuit", hardness=1.5)
add("crepi_noir", "Crépi noir", "full", "Mur noir du casino", tex="crepi_noir", hardness=1.5)
add("crepi_violet", "Crépi violet", "full", "Mur violet du casino et de la tour du mage", tex="crepi_violet", hardness=1.5)
add("crepi_sauge", "Crépi vert sauge", "full", "Mur vert sauge de l'apothicaire", tex="crepi_sauge", hardness=1.5)
add("poutre_laiton", "Poutre cerclée de laiton", "pillar", "Poutre sombre cerclée de laiton, tournée selon son axe", orient="axe", tex="poutre_laiton", sound="wood", hardness=1.5)
add("neon_cyan", "Néon cyan", "full", "Bandeau lumineux à deux tubes cyan du casino (lumière 15)", tex="neon_cyan", light=15, sound="glass", hardness=1.0)
add("pierre_noire", "Pierre noire", "full", "Moellons de pierre noire de la forge", tex="pierre_noire", hardness=2.5)
add("brique_sombre", "Brique sombre", "full", "Brique sombre et noircie de la cheminée de la forge", tex="brique_sombre", hardness=2.0)
add("bardage_clair", "Bardage clair", "full", "Planches claires à recouvrement des écuries", tex="bardage_clair", sound="wood", hardness=1.5)
add("peau_tendue", "Peau tendue", "full", "Panneau de cuir tendu et lacé de l'atelier d'armes", tex="peau_tendue", sound="wool", hardness=1.0)
add("cristal_flottant", "Cristal flottant", "deco", "Cristal arcanique qui flotte dans l'air, autour de la tour du mage (lumière 12)", light=12, sound="glass", hardness=1.0)
add("rune_lumineuse", "Rune lumineuse", "facing", "Plaque de pierre gravée d'une rune lumineuse (dos contre le mur, lumière 9)", orient="facing", light=9, hardness=1.5)
add("herbes_sechees", "Herbes séchées", "deco", "Bottes d'herbes qui sèchent sous une perche, à suspendre sous un auvent ou une poutre", sound="grass", hardness=0.5, cutout=True)
add("ballot", "Ballot de marchandises", "deco", "Ballot de toile ficelé, surmonté d'un petit ballot rouge, pour le bazar et les quais", sound="wool", hardness=1.0)
add("cadre_dore", "Cadre doré", "pillar", "Moulure dorée des vitrines, tournée selon son axe", orient="axe", tex="cadre_dore", sound="metal", hardness=1.5)
add("fanion", "Fanions", "facing", "Guirlande de fanions sur une corde, tendue le long de la direction perpendiculaire au bloc", orient="facing", sound="wool", hardness=0.5, cutout=True)
for key, nom, role, sound in (("dalle_couverture", "Dalles de couverture", "Couverture en dalles de pierre claire du temple de la banque", "stone"),
                              ("chaume", "Chaume", "Toit de chaume des écuries", "grass"),
                              ("tuile_turquoise", "Tuiles turquoise", "Toit turquoise du bazar", "stone"),
                              ("tuile_verte", "Tuiles vertes", "Toit vert du stand de tir", "stone")):
    add(key, nom, "full", role, tex=key, sound=sound, hardness=1.5)
    add(key + "_escalier", "Escalier : " + nom.lower(), "stairs", role + " (marche : le côté haut regarde le faîtage)", orient="stairs", base=key, tex=key, sound=sound, hardness=1.5)
    add(key + "_dalle", "Dalle : " + nom.lower(), "slab", role + " (bas de pente, égouts)", orient="dalle", base=key, tex=key, sound=sound, hardness=1.5)
for key, nom in (("orange", "orange"), ("turquoise", "turquoise"), ("jaune", "jaune")):
    t = "toile_tente_" + key
    add(t, "Toile de tente " + nom, "full", "Toile de tente du bazar", tex=t, sound="wool", hardness=0.8)
    add(t + "_escalier", "Escalier de toile de tente " + nom, "stairs", "Pente de toile de tente du bazar (le côté haut regarde le faîte)", orient="stairs", base=t, tex=t, sound="wool", hardness=0.8)


# 10. Cité B2b : genres vanilla (portes, vitre, rambarde, lanterne, haie) -----------------------
# Leurs formes sont celles des blocs vanilla : aucune hitbox à déclarer. Modèles faits dans Blockbench (une variante par état, kb.js KB.saveSet).
add("vitre_plombee", "Vitre plombée", "pane", "Vitre à losanges sertis de plomb, se raccorde aux murs et aux vitres voisines comme une vitre", orient="connexions", sound="glass", hardness=0.5)
add("porte_cloutee", "Porte cloutée", "door", "Porte de chêne clair à pentures de fer ; fermée, sa face cloutée regarde la rue (Brush.door)", orient="porte", sound="wood", hardness=3.0)
add("porte_sombre", "Porte sombre", "door", "Porte de chêne sombre à pentures de fer ; fermée, sa face cloutée regarde la rue (Brush.door)", orient="porte", sound="wood", hardness=3.0)
add("rambarde", "Rambarde", "fence", "Rambarde de bois à main courante, se raccorde comme une barrière (tags fences et wooden_fences)", orient="connexions", sound="wood", hardness=2.0)
add("lanterne", "Lanterne", "lantern", "Lanterne de fer à verre jaune, posée ou suspendue comme la lanterne vanilla (lumière 15)", orient="lanterne", light=15, sound="lantern", hardness=1.0)
add("haie", "Haie taillée", "leaves", "Haie de buis taillée, dessinée comme un feuillage (ne pourrit jamais)", sound="grass", hardness=0.2)

# Blocs écrits en Java (block entities, bloc invisible) : ils ne vont pas dans kit.json (KitBlocks les enregistre lui-même),
# gen_kit.py n'écrit que leurs blockstates, modèles d'item, butins et noms. state : "facing" (4 orientations) ou "seul" ;
# item : modèle de bloc montré en main (par défaut le modèle du bloc ; l'ampoule montre son globe, que le renderer seul dessine en jeu).
JAVA_BLOCKS = (
    dict(id="ampoule_casino", name="Ampoule du casino", state="facing", loot=True, item="ampoule_casino_objet"),
    dict(id="foyer_effets", name="Foyer d'effets", state="seul", loot=False),
    dict(id="horloge_clocher", name="Aiguilles de l'horloge du clocher", state="facing", loot=True),
    dict(id="horloge_lanternon", name="Horloge du lanternon", state="facing", loot=True),
    dict(id="banniere_imperiale_tissu", name="Bannière impériale en tissu", state="facing", loot=True),
)

# Les modèles et textures viennent tous de Blockbench : seuls blockstates, loot, traductions et catalogue sont générés ici.
# Les hitbox viennent de bb_hitboxes.json (écrit par les scripts Blockbench).
import json as _json
import os as _os

_HB = _os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "bb_hitboxes.json")
_HITS = _json.load(open(_HB, encoding="utf-8")) if _os.path.exists(_HB) else {}
for _b in BLOCKS:
    _b["bb"] = True
    _b["cubes"] = None
    _b["hitbox"] = _HITS.get(_b["id"]) or _b["hitbox"] or None
