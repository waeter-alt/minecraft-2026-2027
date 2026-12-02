"""Définition des blocs du kit : modèles (cubes en coordonnées Minecraft 0-16, face avant vers le nord) et métadonnées."""
from kit_textures import SIGNS

ALL_FACES = ("north", "south", "east", "west", "up", "down")


def C(frm, to, tex, rot=None, faces=None, hit=True, name=None):
    """Un cube. rot = (axe, angle, origine). faces = {face: (texture, uv|None)} remplace la texture d'une face."""
    return dict(frm=list(frm), to=list(to), tex=tex, rot=rot, faces=faces or {}, hit=hit, name=name)


BLOCKS = []


def add(id, nom, kind, role, orient="non", cubes=None, tex=None, base=None, light=0, sound="stone", hardness=2.0,
        hitbox=None, cutout=False, parent_full=False):
    BLOCKS.append(dict(id=id, name=nom, kind=kind, role=role, orient=orient, cubes=cubes, tex=tex, base=base,
                       light=light, sound=sound, hardness=hardness, hitbox=hitbox, cutout=cutout, bb=False))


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
add("lanterne_rue", "Lanterne de rue", "deco", "Lampadaire sur poteau, éclaire la rue (lumière 15)", light=15, sound="lantern", hardness=1.0,
    cubes=[C((5, 0, 5), (11, 2, 11), "kit_pierre"), C((7, 2, 7), (9, 11, 9), "kit_fer"),
           C((5, 10, 7.5), (11, 11, 8.5), "kit_fer", hit=False), C((7.5, 10, 5), (8.5, 11, 11), "kit_fer", hit=False),
           C((5, 11, 5), (11, 14.5, 11), "kit_verre_lanterne"), C((4, 14.5, 4), (12, 15.5, 12), "kit_fer"),
           C((7, 15.5, 7), (9, 16, 9), "kit_fer")],
    hitbox=[(5, 0, 5, 11, 16, 11)])
add("banc", "Banc de rue", "facing", "Banc en bois, dossier côté mur (le devant regarde la direction du bloc)", orient="facing", hardness=1.5, sound="wood",
    cubes=[C((0, 6, 4), (16, 8, 12), "kit_bois_clair"), C((0, 10, 11), (16, 14, 12), "kit_bois_clair"),
           C((1, 8, 11), (3, 15, 12), "kit_bois_sombre"), C((13, 8, 11), (15, 15, 12), "kit_bois_sombre"),
           C((1, 0, 5), (3, 6, 7), "kit_bois_sombre"), C((13, 0, 5), (15, 6, 7), "kit_bois_sombre"),
           C((1, 0, 9), (3, 6, 11), "kit_bois_sombre"), C((13, 0, 9), (15, 6, 11), "kit_bois_sombre")],
    hitbox=[(0, 0, 4, 16, 8, 12), (0, 8, 11, 16, 15, 12)])
add("jardiniere", "Jardinière fleurie", "facing", "Bac de fleurs à poser aux fenêtres et au bord des rues", orient="facing", hardness=1.0, sound="wood",
    cubes=[C((0, 0, 3), (16, 7, 13), "kit_bois_clair"),
           C((1, 7, 4), (15, 9, 12), "kit_feuillage"),
           C((2, 9, 5), (5, 11, 8), "kit_bloom_rouge"), C((6, 9, 6), (10, 12, 10), "kit_bloom_jaune"),
           C((11, 9, 5), (14, 11, 8), "kit_bloom_rose"), C((3, 9, 9), (6, 11, 11), "kit_bloom_violet")],
    hitbox=[(0, 0, 3, 16, 9, 13)])
add("fontaine_bec", "Bec de fontaine", "facing", "Fontaine murale : un bec verse l'eau dans un petit bassin (dos contre le mur)", orient="facing", hardness=2.0,
    cubes=[C((3, 6, 13), (13, 16, 16), "kit_pierre"), C((5, 14, 12), (11, 16, 13), "kit_pierre_claire"),
           C((6, 8, 10), (10, 12, 13), "kit_bronze"), C((7, 7, 9), (9, 9, 10), "kit_bronze"),
           C((7.2, 3, 9), (8.8, 8, 10), "kit_eau"),
           C((2, 0, 4), (14, 4, 5), "kit_pierre_claire"), C((2, 0, 5), (3, 4, 15), "kit_pierre_claire"),
           C((13, 0, 5), (14, 4, 15), "kit_pierre_claire"), C((2, 0, 14), (14, 4, 15), "kit_pierre_claire"),
           C((3, 0, 5), (13, 3, 14), "kit_eau")],
    hitbox=[(3, 6, 13, 13, 16, 16), (2, 0, 4, 14, 4, 15)])
add("borne", "Borne de pierre", "deco", "Borne qui protège les coins de rue et les quais", hardness=2.0,
    cubes=[C((5, 0, 5), (11, 10, 11), "kit_pierre"), C((4, 10, 4), (12, 12, 12), "kit_pierre_claire"),
           C((4.5, 6, 4.5), (11.5, 7.5, 11.5), "kit_fer", hit=False)],
    hitbox=[(4, 0, 4, 12, 12, 12)])

add("lanterne_suspendue", "Lanterne suspendue", "deco", "Lanterne à chaîne, à suspendre sous une poutre ou un auvent (lumière 15)", light=15, sound="lantern", hardness=1.0)
for key, nom in (("", "bois"), ("_vert", "vert"), ("_rouge", "rouge"), ("_bleu", "bleu")):
    add("volet" + key, "Volet " + nom, "facing", "Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue)", orient="facing", sound="wood", hardness=1.0)

# 5. Commerce -------------------------------------------------------------
for key, nom in (("rouge", "rouge"), ("bleu", "bleu"), ("vert", "vert")):
    tex = "kit_auvent_" + key
    add("auvent_raye_" + key, "Auvent rayé " + nom, "facing", "Auvent de boutique, pente vers l'extérieur (dos contre le mur)", orient="facing", sound="wool", hardness=0.8,
        cubes=[C((0, 11.5, 0), (16, 12.5, 16), tex, rot=("x", -22.5, (8, 12, 8))),
               C((0, 14.2, 14), (16, 16, 16), "kit_bois_sombre"),
               C((0, 7.4, 0.3), (16, 9.4, 1.3), tex),
               C((1, 12, 12), (2, 14.2, 14), "kit_fer", hit=False), C((14, 12, 12), (15, 14.2, 14), "kit_fer", hit=False)],
        hitbox=[(0, 8, 0, 16, 10, 3), (0, 10, 3, 16, 13, 9), (0, 12, 9, 16, 16, 16)])
add("etal_marche", "Étal de marché", "facing", "Comptoir de vente garni de fruits", orient="facing", hardness=1.5, sound="wood",
    cubes=[C((0, 7, 2), (16, 9, 14), "kit_bois_clair"),
           C((0.5, 0, 2.5), (2.5, 7, 4.5), "kit_bois_sombre"), C((13.5, 0, 2.5), (15.5, 7, 4.5), "kit_bois_sombre"),
           C((0.5, 0, 11.5), (2.5, 7, 13.5), "kit_bois_sombre"), C((13.5, 0, 11.5), (15.5, 7, 13.5), "kit_bois_sombre"),
           C((1, 9, 3), (15, 10, 4), "kit_bois_sombre"), C((1, 9, 4), (2, 10, 12), "kit_bois_sombre"),
           C((14, 9, 4), (15, 10, 12), "kit_bois_sombre"), C((1, 9, 12), (15, 12, 13), "kit_bois_sombre"),
           C((2, 9, 4), (14, 10.5, 12), "kit_pommes")],
    hitbox=[(0, 0, 2, 16, 9, 14), (1, 9, 3, 15, 12, 13)])
for key, nom, tex in (("pommes", "de pommes", "kit_pommes"), ("poissons", "de poissons", "kit_poissons"),
                      ("tissus", "de tissus", "kit_tissus"), ("legumes", "de légumes", "kit_legumes")):
    add("caisse_marchandises_" + key, "Caisse " + nom, "deco", "Caisse de marchandises pour garnir les étals et les quais", hardness=1.0, sound="wood",
        cubes=[C((1, 0, 1), (15, 10, 15), "kit_caisse"), C((2, 10, 2), (14, 11.5, 14), tex)],
        hitbox=[(1, 0, 1, 15, 11.5, 15)])
add("tonneau_couche", "Tonneau couché", "facing", "Tonneau posé sur le flanc (axe est-ouest quand il regarde le nord)", orient="facing", hardness=1.5, sound="wood",
    cubes=[C((1, 0, 4), (15, 12, 12), "kit_tonneau", faces={"east": ("kit_tonneau_fond", None), "west": ("kit_tonneau_fond", None)}),
           C((1, 2, 2), (15, 10, 14), "kit_tonneau", faces={"east": ("kit_tonneau_fond", None), "west": ("kit_tonneau_fond", None)}),
           C((1, 1, 3), (15, 11, 13), "kit_tonneau", faces={"east": ("kit_tonneau_fond", None), "west": ("kit_tonneau_fond", None)})],
    hitbox=[(1, 0, 2, 15, 12, 14)])

SIGN_NAMES = {"enclume": "forgeron", "fiole": "apothicaire", "gemme": "joaillier", "livre": "libraire", "chope": "taverne", "epee": "armurier",
              "etoile": "magie", "sac": "marchand", "fer_a_cheval": "maréchal-ferrant", "cible": "archerie", "de": "jeux", "piece": "banque", "cloche": "veilleur"}
for s in SIGNS:
    tex = "enseigne_" + s
    add("enseigne_" + s, "Enseigne : " + SIGN_NAMES[s], "facing", "Enseigne suspendue du métier « " + SIGN_NAMES[s] + " » (dos contre le mur, tourne vers l'extérieur)", orient="facing", hardness=1.0, sound="wood",
        cubes=[C((7.25, 14, 3), (8.75, 15.5, 16), "kit_fer"),
               C((7.6, 11.5, 4.5), (8.4, 14, 5.2), "kit_fer", hit=False), C((7.6, 11.5, 10.8), (8.4, 14, 11.5), "kit_fer", hit=False),
               C((7.25, 3.5, 3.5), (8.75, 11.5, 12), "kit_bois_sombre",
                 faces={"east": (tex, [0, 0, 16, 16]), "west": (tex, [0, 0, 16, 16])})],
        hitbox=[(7, 3, 3, 9, 15.5, 16)])

# 6. Remparts et palais ---------------------------------------------------
add("merlon_cite", "Merlon de la cité", "facing", "Créneau de rempart avec meurtrière, à alterner avec du vide ; la meurtrière regarde la direction du bloc", orient="facing", hardness=2.5,
    cubes=[C((0, 0, 0), (16, 8, 16), "kit_pierre"),
           C((0, 8, 2), (7, 16, 14), "kit_pierre", faces={"up": ("kit_pierre_claire", None)}),
           C((9, 8, 2), (16, 16, 14), "kit_pierre", faces={"up": ("kit_pierre_claire", None)}),
           C((7, 8, 8), (9, 16, 14), "kit_pierre", faces={"north": ("kit_pierre_sombre", None), "up": ("kit_pierre_claire", None)}),
           C((7, 14, 2), (9, 16, 8), "kit_pierre", faces={"up": ("kit_pierre_claire", None)}),
           C((7, 8, 2), (9, 10, 8), "kit_pierre")],
    hitbox=[(0, 0, 0, 16, 8, 16), (0, 8, 2, 16, 16, 14)])
add("banniere_imperiale", "Bannière impériale", "facing", "Bannière murale à la couronne impériale (dos contre le mur)", orient="facing", sound="wool", hardness=0.8, cutout=True,
    cubes=[C((1, 14, 14), (15, 16, 16), "kit_bois_sombre"), C((0, 14.5, 14.5), (1, 15.5, 15.5), "kit_or"), C((15, 14.5, 14.5), (16, 15.5, 15.5), "kit_or"),
           C((3, 0, 14.2), (13, 14.5, 14.8), "kit_bois_sombre",
             faces={"north": ("kit_banniere", [3, 0, 13, 14.5]), "south": ("kit_banniere", [3, 0, 13, 14.5])}, hit=False)],
    hitbox=[(0, 0, 14, 16, 16, 16)])
add("girouette", "Girouette", "deco", "Girouette dorée pour couronner un toit ou une tour", sound="metal", hardness=1.0, cutout=True,
    cubes=[C((7.5, 0, 7.5), (8.5, 13, 8.5), "kit_fer"), C((7, 8.5, 7), (9, 9.5, 9), "kit_or"),
           C((2, 9.5, 7.75), (14, 10.5, 8.25), "kit_fer", hit=False), C((7.75, 9.5, 2), (8.25, 10.5, 14), "kit_fer", hit=False),
           C((2, 10.5, 7.75), (14, 15.5, 8.25), "kit_fer",
             faces={"north": ("kit_girouette", [2, 1, 14, 6]), "south": ("kit_girouette", [2, 1, 14, 6])}, hit=False),
           C((7, 13, 7), (9, 14, 9), "kit_or")],
    hitbox=[(6, 0, 6, 10, 15, 10)])

# 7. Ambiance -------------------------------------------------------------
add("cible_tir", "Cible de tir", "facing", "Cible d'archerie sur chevalet (la cible regarde la direction du bloc)", orient="facing", hardness=1.0, sound="wood",
    cubes=[C((2, 4, 7), (14, 16, 9), "kit_paille", faces={"north": ("kit_cible", [0, 0, 16, 16])}),
           C((3, 0, 8), (5, 4, 10), "kit_bois_sombre"), C((11, 0, 8), (13, 4, 10), "kit_bois_sombre"),
           C((1, 0, 5), (15, 1.5, 11), "kit_bois_sombre"), C((3, 0.5, 9.5), (13, 3, 10.5), "kit_bois_sombre", hit=False)],
    hitbox=[(1, 0, 5, 15, 16, 11)])
add("mannequin_armure", "Mannequin d'armure", "facing", "Armure de parade sur socle, pour les armureries et le palais", orient="facing", hardness=1.5, sound="metal",
    cubes=[C((3, 0, 3), (13, 1, 13), "kit_bois_sombre"), C((7.25, 1, 7.25), (8.75, 6, 8.75), "kit_fer"),
           C((5, 4, 6), (11, 7, 10), "kit_armure"), C((4, 7, 6), (12, 13, 10), "kit_armure"),
           C((2, 11, 6), (4, 14, 10), "kit_armure"), C((12, 11, 6), (14, 14, 10), "kit_armure"),
           C((2, 6, 7), (4, 11, 9), "kit_armure"), C((12, 6, 7), (14, 11, 9), "kit_armure"),
           C((5, 13, 5.5), (11, 15.5, 10.5), "kit_armure", faces={"north": ("kit_casque_face", None)}),
           C((7, 15.5, 6.5), (9, 16, 9.5), "kit_cuir_rouge")],
    hitbox=[(2, 0, 3, 14, 16, 13)])
add("pot_geant", "Pot géant d'apothicaire", "facing", "Enseigne décorative : énorme pot d'apothicaire à étiquette (l'étiquette regarde la direction du bloc)", orient="facing", hardness=1.5, sound="glass",
    cubes=[C((3, 0, 3), (13, 10, 13), "kit_ceramique"), C((4, 10, 4), (12, 12, 12), "kit_ceramique"),
           C((5, 12, 5), (11, 14, 11), "kit_ceramique"), C((4, 14, 4), (12, 16, 12), "kit_bois_clair"),
           C((5, 3, 2.9), (11, 8, 3), "kit_etiquette")],
    hitbox=[(3, 0, 3, 13, 16, 13)])
add("gemme_geante", "Gemme géante", "deco", "Gemme géante sur piédestal, scintillante (lumière 10)", light=10, sound="glass", hardness=1.5,
    cubes=[C((3, 0, 3), (13, 3, 13), "kit_pierre_claire"), C((4, 3, 4), (12, 4, 12), "kit_pierre"),
           C((5.5, 5, 5.5), (10.5, 13, 10.5), "kit_gemme", rot=("y", 45, (8, 9, 8))),
           C((6.5, 13, 6.5), (9.5, 15.5, 9.5), "kit_gemme", rot=("y", 45, (8, 9, 8))),
           C((6.5, 4, 6.5), (9.5, 5, 9.5), "kit_gemme", rot=("y", 45, (8, 9, 8)))],
    hitbox=[(3, 0, 3, 13, 15.5, 13)])
add("livre_flottant", "Livre flottant", "deco", "Grimoire ouvert qui lévite, aux pages lumineuses (lumière 8)", light=8, sound="wood", hardness=1.0,
    cubes=[C((7.5, 5, 7.5), (8.5, 6, 8.5), "kit_or", hit=False),
           C((2, 6, 4), (14, 7, 12), "kit_cuir_rouge"),
           C((2.5, 7, 5), (8, 8, 11), "kit_livre_pages", rot=("z", -22.5, (8, 7, 8))),
           C((8, 7, 5), (13.5, 8, 11), "kit_livre_pages", rot=("z", 22.5, (8, 7, 8))),
           C((3, 11, 3), (4, 12, 4), "kit_or", hit=False), C((12, 12, 11), (13, 13, 12), "kit_or", hit=False), C((7.5, 13, 6), (8.5, 14, 7), "kit_or", hit=False)],
    hitbox=[(2, 5, 4, 14, 11, 12)])

# 8. Jeux : casino et stand de tir ------------------------------------------
add("machine_a_sous", "Machine à sous", "facing", "Machine à sous du casino, rouleaux et levier (le devant regarde la direction du bloc)", orient="facing", hardness=2.0, sound="metal",
    cubes=[C((2, 0, 3), (14, 4, 13), "kit_machine_corps"),
           C((3, 4, 4), (13, 14, 12), "kit_machine_corps", faces={"north": ("kit_machine_ecran", [0, 0, 16, 16])}),
           C((2, 14, 3), (14, 16, 13), "kit_or"),
           C((4, 2, 1), (12, 4, 4), "kit_bronze"),
           C((13, 5, 7.5), (14.5, 12, 8.5), "kit_fer", hit=False), C((13, 12, 7), (15, 14, 9), "kit_cuir_rouge", hit=False)],
    hitbox=[(2, 0, 1, 15, 16, 13)])
add("table_jeu", "Table de jeu", "deco", "Table de jeu du casino : tapis vert, bords de bois sombre", hardness=1.5, sound="wood",
    cubes=[C((0, 11, 0), (16, 14, 16), "kit_bois_sombre", faces={"up": ("kit_tapis_vert", [0, 0, 16, 16])}),
           C((1, 0, 1), (3.5, 11, 3.5), "kit_bois_sombre"), C((12.5, 0, 1), (15, 11, 3.5), "kit_bois_sombre"),
           C((1, 0, 12.5), (3.5, 11, 15), "kit_bois_sombre"), C((12.5, 0, 12.5), (15, 11, 15), "kit_bois_sombre"),
           C((3.5, 7, 3.5), (12.5, 9, 12.5), "kit_bois_sombre", hit=False)],
    hitbox=[(0, 0, 0, 16, 14, 16)])
add("roue_roulette", "Roue de roulette", "facing", "Roue de roulette sur sa table, rouge et noire", orient="facing", hardness=1.5, sound="wood",
    cubes=[C((0, 11, 0), (16, 14, 16), "kit_bois_sombre"),
           C((1, 0, 1), (3.5, 11, 3.5), "kit_bois_sombre"), C((12.5, 0, 1), (15, 11, 3.5), "kit_bois_sombre"),
           C((1, 0, 12.5), (3.5, 11, 15), "kit_bois_sombre"), C((12.5, 0, 12.5), (15, 11, 15), "kit_bois_sombre"),
           C((2, 14, 2), (14, 15, 14), "kit_bois_clair", faces={"up": ("kit_roue", [0, 0, 16, 16])}),
           C((7, 15, 7), (9, 18 - 2, 9), "kit_or"), C((6.5, 15.5, 6.5), (9.5, 16, 9.5), "kit_or", hit=False)],
    hitbox=[(0, 0, 0, 16, 16, 16)])
add("lustre_dore", "Lustre doré", "deco", "Lustre de cristal et d'or, à suspendre au plafond (lumière 15)", light=15, sound="lantern", hardness=1.0,
    cubes=[C((7.5, 9, 7.5), (8.5, 16, 8.5), "kit_fer"),
           C((2, 7, 2), (14, 8.5, 3.5), "kit_or"), C((2, 7, 12.5), (14, 8.5, 14), "kit_or"),
           C((2, 7, 3.5), (3.5, 8.5, 12.5), "kit_or"), C((12.5, 7, 3.5), (14, 8.5, 12.5), "kit_or"),
           C((6.5, 8, 6.5), (9.5, 10, 9.5), "kit_or"),
           C((2, 8.5, 2), (4, 12, 4), "kit_verre_lanterne"), C((12, 8.5, 2), (14, 12, 4), "kit_verre_lanterne"),
           C((2, 8.5, 12), (4, 12, 14), "kit_verre_lanterne"), C((12, 8.5, 12), (14, 12, 14), "kit_verre_lanterne"),
           C((6, 5, 6), (10, 7, 10), "kit_verre_lanterne")],
    hitbox=[(2, 5, 2, 14, 16, 14)])
add("pas_de_tir", "Pas de tir", "facing", "Planche de tir du stand d'archerie : la ligne dorée regarde les cibles (le devant regarde la direction du bloc)", orient="facing", hardness=1.5, sound="wood",
    cubes=[C((0, 0, 0), (16, 2, 16), "kit_bois_clair"), C((0, 2, 0), (16, 2.4, 1.5), "kit_or", hit=False),
           C((1, 2, 12), (2.5, 11, 13.5), "kit_bois_sombre"), C((13.5, 2, 12), (15, 11, 13.5), "kit_bois_sombre"),
           C((1, 9, 12), (15, 10.5, 13.5), "kit_bois_sombre"), C((3, 4, 12.2), (13, 5.2, 13.2), "kit_cuir_rouge", hit=False)],
    hitbox=[(0, 0, 0, 16, 2, 16), (1, 2, 12, 15, 11, 13.5)])
add("tableau_scores", "Tableau des scores", "facing", "Tableau de parchemin des meilleurs tireurs (dos contre le mur, le devant regarde la direction du bloc)", orient="facing", hardness=1.5, sound="wood",
    cubes=[C((0, 0, 14), (16, 16, 16), "kit_bois_sombre", faces={"north": ("kit_scores", [0, 0, 16, 16])})],
    hitbox=[(0, 0, 13, 16, 16, 16)])


# Blocs modélisés et peints dans Blockbench : leurs modèles, textures et .bbmodel ne sont plus générés ici,
# seuls blockstates, loot, traductions et catalogue le sont. Les hitbox viennent de bb_hitboxes.json (écrit par la session Blockbench).
import json as _json
import os as _os

BB_PREFIXES = ("tuile_", "crepi_", "colombage_", "soubassement_", "pave_", "dalle_quai", "volet", "lanterne_", "banc", "jardiniere", "fontaine_bec", "borne")
_HB = _os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "bb_hitboxes.json")
_HITS = _json.load(open(_HB, encoding="utf-8")) if _os.path.exists(_HB) else {}
for _b in BLOCKS:
    if _b["id"].startswith(BB_PREFIXES):
        _b["bb"] = True
        _b["cubes"] = None
        _b["hitbox"] = _HITS.get(_b["id"]) or None
