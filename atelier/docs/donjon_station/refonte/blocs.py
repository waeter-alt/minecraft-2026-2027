"""Les nouveaux blocs proposés pour la refonte du Donjon de la Station : modèles Blockbench (« Java Block ») et textures 16 x 16.

    python blocs.py          (demande Pillow)
Écrit modeles/<bloc>[_<état>].bbmodel (textures incluses) et modeles/textures/*.png. Les aperçus : python rendu.py.
Une fois retouchés dans Blockbench, les .bbmodel sont la source : ne plus relancer ce script sans le vouloir.
Rien n'est écrit dans le mod. Repères Minecraft : l'avant d'un bloc regarde le nord (z = 0), un bloc mural s'adosse en z = 16.
La classe Modele vient du dossier de la Tour des Souffles (atelier/docs/donjon_3/tour_des_souffles/blocs.py).
"""
import base64
import io
import json
import math
import random
import sys
import uuid
from pathlib import Path

from PIL import Image

sys.dont_write_bytecode = True
ICI = Path(__file__).resolve().parent
MODELES, TEXTURES = ICI / "modeles", ICI / "modeles" / "textures"
GRAINE = uuid.UUID("70022026-1210-4c1e-9a11-0000005a7a10")

# ------------------------------------------------------------------------------------------------ catalogue
# id, nom, zones (clés de vues.ZONES), états, collision, rôle (ce qu'il raconte du lieu)
CATALOGUE = [
    {"id": "plongeoir", "nom": "Plongeoir", "zones": ["hall"], "etats": ["planche", "pied"], "collision": "partielle",
     "role": "La planche de plongeoir et son pied : le grand bain redevient un bassin de compétition."},
    {"id": "ligne_eau", "nom": "Ligne de nage", "zones": ["hall"], "etats": [], "collision": "aucune",
     "role": "Les flotteurs rouges et blancs qui séparent les couloirs du bassin de 50 m."},
    {"id": "echelle_bassin", "nom": "Échelle de bassin", "zones": ["hall"], "etats": [], "collision": "partielle",
     "role": "L'échelle en inox aux rampes courbes, celle de toutes les piscines."},
    {"id": "bouee", "nom": "Bouée de sauvetage", "zones": ["hall", "cuve"], "etats": [], "collision": "aucune",
     "role": "La bouée accrochée au mur, près du poste du maître-nageur et sur la Coursive."},
    {"id": "transat", "nom": "Transat", "zones": ["hall"], "etats": ["tete", "pied"], "collision": "partielle",
     "role": "La chaise longue à toile rayée des plages du Hall."},
    {"id": "chrono_mural", "nom": "Horloge de bassin", "zones": ["hall"], "etats": [], "collision": "aucune",
     "role": "La grande horloge à trotteuse rouge des bassins de compétition, sans chiffres à lire."},
    {"id": "grille_bonde", "nom": "Grille d'évacuation", "zones": ["hall", "cuve"], "etats": [], "collision": "aucune",
     "role": "La grille au sol des plages et du fond de la Cuve : l'eau s'en va par là."},
    {"id": "cabine", "nom": "Porte de cabine", "zones": ["hall"], "etats": ["libre", "occupe"], "collision": "partielle",
     "role": "La porte de cabine de change du Vestiaire, avec son voyant vert ou rouge."},
    {"id": "conduite", "nom": "Conduite en fonte", "zones": ["cuve", "a", "b", "c"], "etats": ["droit", "coude", "jonction", "bride"],
     "collision": "pleine", "role": "Les grosses conduites qui relient la Cuve aux secteurs : droites, coudées, en T, ou serrées d'une bride boulonnée."},
    {"id": "filtre_sable", "nom": "Filtre à sable", "zones": ["a"], "etats": [], "collision": "pleine",
     "role": "La cuve de filtration vitrée de la Filtration : on voit les couches de gravier, de sable et d'anthracite."},
    {"id": "armoire_elec", "nom": "Armoire électrique", "zones": ["b", "c", "cheminee"], "etats": ["eteinte", "allumee"],
     "collision": "partielle", "role": "L'armoire de commande d'une machine ; ses voyants s'allument quand la pompe repart."},
    {"id": "caillebotis", "nom": "Caillebotis", "zones": ["b", "c", "cheminee"], "etats": [], "collision": "partielle",
     "role": "Le sol de passerelle en grille : on voit l'eau ou le vide en dessous."},
    {"id": "lampe_cage", "nom": "Lampe de service", "zones": ["hall", "cuve", "a", "b", "c", "cheminee", "reservoir"],
     "etats": ["allumee", "eteinte"], "collision": "aucune", "role": "La lampe grillagée des locaux techniques, allumée ou morte."},
    {"id": "hublot", "nom": "Hublot", "zones": ["b", "c", "reservoir"], "etats": [], "collision": "pleine",
     "role": "Le hublot riveté des parois de la station : on voit l'eau de l'autre côté."},
    {"id": "rotor_turbine", "nom": "Rotor de turbine", "zones": ["c", "cheminee"], "etats": ["repos", "marche"], "collision": "partielle",
     "role": "Le rotor à pales des Turbines, arrêté puis lancé."},
]


# ------------------------------------------------------------------------------------------------ textures
def bruit(pal, poids, graine):
    a = random.Random(graine)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), tuple(pal[a.choices(range(len(pal)), poids)[0]]) + (255,))
    return img


def lignes(img, ys, couleur):
    for y in ys:
        for x in range(16):
            img.putpixel((x, y), couleur + (255,))
    return img


def colonnes(img, xs, couleur):
    for x in xs:
        for y in range(16):
            img.putpixel((x, y), couleur + (255,))
    return img


def cadre(img, couleur):
    for i in range(16):
        for p in ((i, 0), (i, 15), (0, i), (15, i)):
            img.putpixel(p, couleur + (255,))
    return img


def disque(img, cx, cy, r, couleur, plein=True, epaisseur=1.0):
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if (d <= r) if plein else (r - epaisseur <= d <= r):
                img.putpixel((x, y), couleur + (255,))
    return img


def textures():
    t = {}
    joint = (170, 178, 184)
    t["carreau_blanc"] = colonnes(lignes(bruit([(236, 240, 242), (228, 232, 236), (244, 246, 248)], [5, 3, 2], 1), (0, 8), joint), (0, 8), joint)
    t["carreau_bleu"] = colonnes(lignes(bruit([(40, 120, 200), (52, 136, 214), (34, 104, 180)], [5, 4, 2], 2), (0, 8), (200, 220, 236)), (0, 8), (200, 220, 236))
    inox = bruit([(196, 202, 208), (208, 214, 220), (184, 190, 196), (222, 228, 232)], [5, 4, 3, 1], 3)
    t["inox"] = lignes(inox, (2, 9), (230, 236, 240))
    t["fonte"] = bruit([(78, 84, 94), (90, 96, 106), (68, 72, 82), (110, 84, 64)], [5, 4, 3, 1], 4)
    fb = t["fonte"].copy()
    for x in (2, 6, 10, 14):
        for y in (2, 13):
            fb.putpixel((x, y), (120, 116, 108, 255))
    t["fonte_boulons"] = lignes(fb, (0, 15), (30, 30, 34))
    t["rouille"] = bruit([(140, 72, 40), (160, 88, 48), (120, 60, 34), (90, 50, 30)], [5, 4, 3, 1], 22)
    t["cuivre"] = lignes(bruit([(176, 104, 66), (194, 118, 76), (214, 138, 92), (150, 86, 56)], [5, 6, 2, 2], 5), (3, 11), (232, 164, 110))
    t["vertdegris"] = bruit([(86, 152, 132), (102, 170, 146), (72, 128, 116), (150, 100, 70)], [5, 5, 3, 0.4], 6)
    t["rouge"] = bruit([(206, 40, 36), (220, 56, 48), (184, 30, 30)], [5, 4, 2], 7)
    t["blanc"] = bruit([(240, 240, 236), (250, 250, 246), (226, 226, 222)], [5, 4, 2], 8)
    t["plastique_bleu"] = lignes(bruit([(30, 110, 190), (42, 124, 206), (24, 96, 170)], [5, 4, 2], 9), (1, 14), (90, 160, 230))
    t["planche"] = lignes(bruit([(232, 228, 214), (242, 238, 226), (220, 214, 198)], [5, 4, 2], 10), (0,), (40, 120, 200))
    t["toile_rayee"] = bruit([(0, 0, 0)], [1], 11)
    for y in range(16):
        for x in range(16):
            t["toile_rayee"].putpixel((x, y), ((236, 236, 230, 255) if (x // 3) % 2 else (36, 110, 190, 255)))
    t["beton"] = bruit([(128, 126, 118), (140, 138, 130), (114, 112, 104), (96, 104, 84)], [5, 4, 3, 1], 12)
    t["verre"] = bruit([(150, 200, 214), (170, 214, 226), (132, 186, 202)], [5, 4, 2], 13)
    couches = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            r = random.Random(y * 16 + x).random()
            if y < 4:
                c = (70, 130, 190) if r < 0.8 else (110, 170, 220)
            elif y < 7:
                c = (30, 30, 34) if r < 0.7 else (60, 60, 66)
            elif y < 12:
                c = (222, 206, 150) if r < 0.6 else (200, 186, 130)
            else:
                c = (120, 116, 112) if r < 0.5 else (150, 146, 140)
            couches.putpixel((x, y), c + (255,))
    t["couches"] = cadre(couches, (176, 104, 66))
    grille = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            if x % 3 == 0 or y % 3 == 0 or x == 15 or y == 15:
                grille.putpixel((x, y), (92, 96, 104, 255))
    t["grille"] = grille
    t["grille_bonde"] = cadre(colonnes(Image.new("RGBA", (16, 16), (0, 0, 0, 0)), (1, 3, 5, 7, 9, 11, 13), (176, 182, 188)), (196, 202, 208))
    cad = disque(Image.new("RGBA", (16, 16), (0, 0, 0, 0)), 8, 8, 8, (40, 44, 52))
    disque(cad, 8, 8, 7, (246, 246, 240))
    for k in range(12):                                                           # les traits des cinq secondes, pas de chiffres
        a = k / 12 * 2 * math.pi
        cad.putpixel((int(8 + 6 * math.sin(a)), int(8 - 6 * math.cos(a))), (30, 30, 34, 255))
    t["cadran"] = cad
    t["noir"] = bruit([(24, 24, 28), (32, 32, 36)], [5, 3], 14)
    hub = disque(bruit([(44, 46, 52), (54, 56, 62)], [5, 4], 16), 8, 8, 5.2, (170, 200, 214))
    disque(hub, 8, 8, 5.2, (60, 62, 70), plein=False, epaisseur=1.2)
    for a in range(0, 360, 45):
        hub.putpixel((int(8 + 6.6 * math.cos(math.radians(a))), int(8 + 6.6 * math.sin(math.radians(a)))), (150, 140, 120, 255))
    t["hublot"] = cadre(hub, (30, 30, 34))
    t["lum_lampe"] = bruit([(255, 226, 150), (255, 240, 190), (250, 204, 110)], [5, 4, 3], 17)
    t["lum_vert"] = bruit([(90, 240, 120), (140, 255, 160)], [5, 3], 18)
    t["lum_rouge"] = bruit([(250, 70, 60), (255, 120, 100)], [5, 3], 19)
    t["verre_eteint"] = bruit([(120, 116, 100), (136, 132, 116)], [5, 3], 20)
    t["voyant_eteint"] = bruit([(60, 64, 60), (72, 76, 72)], [5, 3], 21)
    return t


# ------------------------------------------------------------------------------------------------ modèle
class Modele:
    def __init__(self, nom):
        self.nom, self.cubes = nom, []

    def cube(self, nom, de, a, tex, axe=None, angle=0, origine=None):
        assert all(-16 <= v <= 32 for v in (*de, *a)), (self.nom, nom, de, a)
        assert all(de[i] < a[i] for i in range(3)), (self.nom, nom, de, a)
        assert angle in (-45, -22.5, 0, 22.5, 45), (self.nom, nom, angle)
        rot = [0, 0, 0]
        if axe:
            rot["xyz".index(axe)] = angle
        self.cubes.append({"nom": nom, "de": list(de), "a": list(a), "tex": tex, "rot": rot,
                           "orig": list(origine) if origine else [(de[i] + a[i]) / 2 for i in range(3)]})
        return self

    def ecrire(self, tex):
        noms = []
        for c in self.cubes:
            if c["tex"] not in noms:
                noms.append(c["tex"])
        elements = []
        for i, c in enumerate(self.cubes):
            de, a = c["de"], c["a"]
            faces = {}
            for face, (iu, iv, miroir) in {"north": (0, 1, True), "south": (0, 1, False), "east": (2, 1, True), "west": (2, 1, False),
                                           "up": (0, 2, False), "down": (0, 2, False)}.items():
                lu, lv = min(16, a[iu] - de[iu]), min(16, a[iv] - de[iv])
                u = (16 - a[iu]) if miroir else de[iu]
                v = (16 - a[iv]) if iv == 1 else de[iv]
                u, v = min(max(u, 0), 16 - lu), min(max(v, 0), 16 - lv)
                faces[face] = {"uv": [u, v, u + lu, v + lv], "texture": noms.index(c["tex"])}
            elements.append({"name": c["nom"], "box_uv": False, "rescale": False, "locked": False, "from": de, "to": a, "autouv": 0,
                             "color": i % 8, "origin": c["orig"], "rotation": c["rot"], "faces": faces, "type": "cube",
                             "uuid": str(uuid.uuid5(GRAINE, f"{self.nom}/{i}/{c['nom']}"))})
        texs = []
        for i, n in enumerate(noms):
            b = io.BytesIO()
            tex[n].save(b, "PNG")
            texs.append({"path": "", "name": n + ".png", "folder": "block/station", "namespace": "donjon", "id": str(i), "width": 16,
                         "height": 16, "uv_width": 16, "uv_height": 16, "particle": i == 0, "render_mode": "emissive" if n.startswith("lum_") else "default",
                         "visible": True, "internal": True, "saved": True, "uuid": str(uuid.uuid5(GRAINE, f"{self.nom}/tex/{n}")),
                         "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()})
        modele = {"meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False}, "name": self.nom, "parent": "",
                  "ambientocclusion": True, "front_gui_light": False, "visible_box": [1, 1, 0], "resolution": {"width": 16, "height": 16},
                  "elements": elements, "outliner": [e["uuid"] for e in elements], "textures": texs}
        (MODELES / f"{self.nom}.bbmodel").write_text(json.dumps(modele, indent=1), encoding="utf-8")


# ------------------------------------------------------------------------------------------------ les blocs
def plongeoir(etat):
    m = Modele(f"plongeoir_{etat}")
    if etat == "planche":                                    # la planche dépasse vers l'avant (nord), bord arrondi en deux marches
        m.cube("planche", (2, 12, 0), (14, 14, 16), "planche")
        m.cube("nez", (3, 12, -2), (13, 13.5, 0), "planche")
        m.cube("antiderapant", (3, 14, 1), (13, 14.2, 15), "beton")
    else:                                                    # le pied : socle, colonne, rouleau qui porte la planche
        m.cube("socle", (2, 0, 2), (14, 2, 14), "inox")
        m.cube("colonne", (5, 2, 5), (11, 10, 11), "inox")
        m.cube("rouleau", (1, 10, 6), (15, 12, 10), "blanc")
        m.cube("planche", (2, 12, 0), (14, 14, 16), "planche")
    return m


def ligne_eau(_=None):
    m = Modele("ligne_eau")
    m.cube("filin", (0, 8, 7.5), (16, 9, 8.5), "noir")
    for k in range(4):
        x = k * 4
        m.cube(f"flotteur_{k}", (x + 0.5, 6.5, 6), (x + 3.5, 10.5, 10), "rouge" if k % 2 == 0 else "blanc")
    return m


def echelle_bassin(_=None):
    m = Modele("echelle_bassin")
    for nom, x in (("rampe_g", 2), ("rampe_d", 12.5)):
        m.cube(f"{nom}_montant", (x, 0, 13), (x + 1.5, 18, 14.5), "inox")
        m.cube(f"{nom}_courbe", (x, 18, 9), (x + 1.5, 19.5, 14.5), "inox")
        m.cube(f"{nom}_descente", (x, 14, 8), (x + 1.5, 19.5, 9.5), "inox")
    for k, y in enumerate((2, 7, 12)):
        m.cube(f"marche_{k}", (3.5, y, 12), (12.5, y + 1, 15), "inox")
    return m


def bouee(_=None):
    m = Modele("bouee")
    r, e = 5.5, 2.2
    for k in range(8):                                       # un anneau de huit segments, rouge et blanc
        a = k / 8 * 2 * math.pi
        cx, cy = 8 + r * math.cos(a), 8 + r * math.sin(a)
        horizontal = k % 4 in (1, 3)
        dx, dy = (2.9, e / 2) if horizontal else (e / 2, 2.9)
        m.cube(f"segment_{k}", (cx - dx, cy - dy, 13), (cx + dx, cy + dy, 15.5), "rouge" if k % 2 == 0 else "blanc")
    m.cube("crochet", (7, 13.5, 15), (9, 15, 16), "inox")
    return m


def transat(etat):
    m = Modele(f"transat_{etat}")
    for x in (1, 14):
        m.cube(f"pied_{x}", (x, 0, 2), (x + 1, 5, 3), "inox")
        m.cube(f"pied2_{x}", (x, 0, 13), (x + 1, 5, 14), "inox")
        m.cube(f"longeron_{x}", (x, 5, 0), (x + 1, 6, 16), "inox")
    m.cube("toile", (2, 5.5, 0), (14, 6.5, 16), "toile_rayee")
    if etat == "tete":                                       # le dossier relevé
        m.cube("dossier", (2, 6, 9), (14, 7, 23), "toile_rayee", axe="x", angle=-45, origine=(8, 6, 9))
    return m


def chrono_mural(_=None):
    m = Modele("chrono_mural")
    m.cube("boitier", (1, 1, 14), (15, 15, 16), "noir")
    m.cube("cadran", (1.5, 1.5, 13.8), (14.5, 14.5, 14), "cadran")
    m.cube("aiguille", (7.5, 8, 13.4), (8.5, 13, 13.8), "noir")
    m.cube("trotteuse", (7.7, 3, 13.2), (8.3, 8.5, 13.4), "rouge", axe="z", angle=45, origine=(8, 8, 13.3))
    return m


def grille_bonde(_=None):
    m = Modele("grille_bonde")
    m.cube("grille", (0, 0, 0), (16, 1, 16), "grille_bonde")
    return m


def cabine(etat):
    m = Modele(f"cabine_{etat}")
    m.cube("porte", (0, 2, 0), (16, 16, 1.5), "plastique_bleu")
    m.cube("poignee", (12, 8, -0.8), (14, 9, 0), "inox")
    m.cube("voyant", (11.5, 10, -0.4), (14.5, 11.5, 0), "lum_vert" if etat == "libre" else "lum_rouge")
    for x in (0, 15):
        m.cube(f"charniere_{x}", (x, 4, 0.2), (x + 1, 6, 1.3), "inox")
    return m


def conduite(etat):
    m = Modele(f"conduite_{etat}")
    m.cube("tube_nord_sud", (4, 4, 0), (12, 12, 16 if etat != "coude" else 12), "fonte")
    if etat in ("coude", "jonction"):
        m.cube("tube_est", (12, 4, 4), (16, 12, 12), "fonte")
        m.cube("bord_est", (14.5, 3, 3), (16, 13, 13), "rouille")
    if etat == "bride":
        m.cube("bride", (2, 2, 6), (14, 14, 10), "rouille")
    m.cube("bord_nord", (3, 3, 0), (13, 13, 1.5), "rouille")
    if etat != "coude":
        m.cube("bord_sud", (3, 3, 14.5), (13, 13, 16), "rouille")
    return m


def filtre_sable(_=None):
    m = Modele("filtre_sable")
    m.cube("cuve", (0, 0, 0), (16, 16, 16), "couches")
    m.cube("couvercle", (1, 16, 1), (15, 17, 15), "grille")
    return m


def armoire_elec(etat):
    m = Modele(f"armoire_elec_{etat}")
    m.cube("caisson", (1, 0, 8), (15, 16, 16), "beton")
    m.cube("porte", (1.5, 0.5, 7.5), (14.5, 15.5, 8), "inox")
    m.cube("poignee", (12, 7, 7), (13, 10, 7.5), "noir")
    for k, x in enumerate((3, 6, 9)):
        tex = ("lum_vert" if k < 2 else "lum_rouge") if etat == "allumee" else "voyant_eteint"
        m.cube(f"voyant_{k}", (x, 12, 7.2), (x + 2, 14, 7.5), tex)
    return m


def caillebotis(_=None):
    m = Modele("caillebotis")
    m.cube("grille", (0, 13, 0), (16, 16, 16), "grille")
    m.cube("cornier_n", (0, 12, 0), (16, 16, 1), "fonte")
    m.cube("cornier_s", (0, 12, 15), (16, 16, 16), "fonte")
    return m


def lampe_cage(etat):
    m = Modele(f"lampe_cage_{etat}")
    m.cube("platine", (5, 15, 5), (11, 16, 11), "fonte")
    m.cube("ampoule", (6.5, 8, 6.5), (9.5, 14, 9.5), "lum_lampe" if etat == "allumee" else "verre_eteint")
    for k, (x, z) in enumerate(((5, 5), (10, 5), (5, 10), (10, 10))):
        m.cube(f"barreau_{k}", (x, 7, z), (x + 1, 15, z + 1), "fonte")
    m.cube("fond", (5, 6.5, 5), (11, 7.5, 11), "fonte")
    return m


def hublot(_=None):
    m = Modele("hublot")
    m.cube("paroi", (0, 0, 0), (16, 16, 16), "hublot")
    return m


def rotor_turbine(etat):
    m = Modele(f"rotor_turbine_{etat}")
    m.cube("moyeu", (5, 5, 6), (11, 11, 10), "cuivre")
    angle = 0 if etat == "repos" else 22.5
    m.cube("pale_verticale", (7, 0, 7), (9, 16, 9), "vertdegris", axe="z", angle=angle, origine=(8, 8, 8))
    m.cube("pale_horizontale", (0, 7, 7), (16, 9, 9), "vertdegris", axe="z", angle=angle, origine=(8, 8, 8))
    m.cube("arbre", (7, 7, 0), (9, 9, 16), "fonte")
    return m


FABRIQUES = {"plongeoir": plongeoir, "ligne_eau": ligne_eau, "echelle_bassin": echelle_bassin, "bouee": bouee, "transat": transat,
             "chrono_mural": chrono_mural, "grille_bonde": grille_bonde, "cabine": cabine, "conduite": conduite, "filtre_sable": filtre_sable,
             "armoire_elec": armoire_elec, "caillebotis": caillebotis, "lampe_cage": lampe_cage, "hublot": hublot,
             "rotor_turbine": rotor_turbine}


def ecrire():
    MODELES.mkdir(parents=True, exist_ok=True)
    TEXTURES.mkdir(parents=True, exist_ok=True)
    tex = textures()
    for nom, img in tex.items():
        img.save(TEXTURES / f"{nom}.png")
    for b in CATALOGUE:
        for e in b["etats"] or [None]:
            FABRIQUES[b["id"]](e).ecrire(tex)


if __name__ == "__main__":
    ecrire()
    print(f"{len(CATALOGUE)} blocs écrits dans {MODELES}")
