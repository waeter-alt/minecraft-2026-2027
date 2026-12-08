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
add("borne", "Borne de pierre", "deco", "Borne qui protège les coins de rue et les quais", light=9, hardness=2.0)

add("lanterne_suspendue", "Lanterne suspendue", "deco", "Lanterne à chaîne, à suspendre sous une poutre ou un auvent (lumière 15)", light=15, sound="lantern", hardness=1.0)
for key, nom in (("", "bois"), ("_vert", "vert"), ("_rouge", "rouge"), ("_bleu", "bleu")):
    add("volet" + key, "Volet " + nom, "facing", "Volet à lames posé à plat contre le mur, à côté d'une fenêtre (dos contre le mur, le devant regarde la rue)", orient="facing", sound="wood", hardness=1.0)

# 5. Commerce -------------------------------------------------------------
for key, nom in (("rouge", "rouge"), ("bleu", "bleu"), ("vert", "vert")):
    tex = "kit_auvent_" + key
    add("auvent_raye_" + key, "Auvent rayé " + nom, "facing", "Auvent de boutique, pente vers l'extérieur (dos contre le mur)", orient="facing", sound="wool", hardness=0.8)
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

# 6. Remparts et palais ---------------------------------------------------
add("merlon_cite", "Merlon de la cité", "facing", "Créneau de rempart avec meurtrière, à alterner avec du vide ; la meurtrière regarde la direction du bloc", orient="facing", hardness=2.5)
add("banniere_imperiale", "Bannière impériale", "facing", "Bannière murale à la couronne impériale (dos contre le mur)", orient="facing", sound="wool", hardness=0.8, cutout=True)
add("girouette", "Girouette", "deco", "Girouette dorée pour couronner un toit ou une tour", sound="metal", hardness=1.0, cutout=True)

# 7. Ambiance -------------------------------------------------------------
add("cible_tir", "Cible de tir", "facing", "Cible d'archerie sur chevalet (la cible regarde la direction du bloc)", orient="facing", hardness=1.0, sound="wood")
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
