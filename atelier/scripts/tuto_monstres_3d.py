# [claude-build]
"""tuto_monstres_3d.py - les deux gardiens du donjon TUTO, en modeles Blockbench (box UV) avec leur texture peinte :
  - le Mannequin d'armes (mini-boss de la Cour d'Armes) : un mannequin d'entrainement de paille et de cuir, plante sur un pieu ferre,
    casque de cuivre, epee de bois et targe ; il sautille. Ses yeux de cible luisent.
  - le Precepteur (boss) : un automate de pierre blonde (la Tour), aux bras de cuivre a tuyaux (la Station), aux jambes prises dans les
    racines (le Suspendu), une voile d'azur au dos ; trois yeux, un par lecon (vert, cuivre, azur), et un coeur qui luit.
Sources : art/donjon_tuto/*.bbmodel (retouchables dans Blockbench) ; textures : assets/donjon/textures/entity/. Puis
  python atelier/scripts/bbmodel_vers_java.py art/donjon_tuto/<modele>.bbmodel <java> --nom <Nom>
traduit chaque modele en <Nom>Geometrie / <Nom>Animations / <Nom>Squelette. A ne relancer que pour repartir de zero (ecrase les retouches).
  python atelier/scripts/tuto_monstres_3d.py"""
import base64
import io
import json
import math
import uuid
from pathlib import Path

from PIL import Image

RACINE = Path(__file__).resolve().parents[2]
SORTIE = RACINE / "art/donjon_tuto"
TEXTURES = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/textures/entity"
GRAINE = uuid.UUID("2f6e1c3a-7b4d-4e59-8a10-6c3d9e2b5f47")

# matiere : (couleur des cotes, couleur du dessus, motif)
MATIERES = {
    "paille": ((206, 172, 92), (226, 196, 118), "brins"),
    "paille_sombre": ((168, 134, 64), (186, 152, 80), "brins"),
    "cuir": ((122, 80, 46), (140, 94, 56), "grain"),
    "bois": ((96, 64, 38), (118, 82, 50), "veines"),
    "bois_clair": ((170, 128, 78), (190, 146, 92), "veines"),
    "fer": ((132, 134, 140), (160, 162, 168), "grain"),
    "cuivre": ((186, 112, 58), (212, 140, 80), "vertdegris"),
    "pierre": ((222, 206, 164), (236, 224, 188), "appareil"),
    "pierre_sombre": ((176, 160, 122), (196, 180, 140), "appareil"),
    "racine": ((92, 66, 42), (108, 80, 52), "mousse"),
    "azur": ((86, 156, 214), (120, 182, 232), "toile"),
    "cible_rouge": ((178, 52, 46), (198, 70, 60), "grain"),
    "cible_blanc": ((232, 226, 210), (240, 236, 224), "grain"),
    "lueur_ambre": ((255, 196, 64), (255, 214, 110), "uni"),
    "lueur_vert": ((120, 240, 110), (160, 255, 150), "uni"),
    "lueur_cuivre": ((255, 150, 60), (255, 180, 100), "uni"),
    "lueur_azur": ((110, 210, 255), (160, 230, 255), "uni"),
    "lueur_coeur": ((150, 245, 235), (200, 255, 250), "uni"),
}


def h01(*v):
    h = 0
    for x in v:
        h = (h * 1103515245 + int(x) * 2654435761 + 12345) & 0xFFFFFFFF
    h ^= h >> 13
    h = (h * 1274126177) & 0xFFFFFFFF
    return (h ^ (h >> 16)) / 0xFFFFFFFF


def teinte(c, f):
    return tuple(max(0, min(255, int(round(v * f)))) for v in c) + (255,)


def texel(matiere, x, y, dessus):
    cote, haut, motif = MATIERES[matiere]
    base = haut if dessus else cote
    n = h01(x, y, len(matiere))
    f = 0.92 + 0.16 * n
    if motif == "brins" and (x + int(3 * h01(y // 3, 7))) % 3 == 0:
        f *= 0.82
    elif motif == "veines" and (y + int(4 * h01(x, 3))) % 5 == 0:
        f *= 0.8
    elif motif == "appareil" and (y % 6 == 0 or (x + 4 * ((y // 6) % 2)) % 8 == 0):
        f *= 0.78
    elif motif == "toile" and y % 4 == 0:
        f *= 1.12
    elif motif == "uni":
        f = 1.0
    c = teinte(base, f)
    if motif == "vertdegris" and h01(x // 2, y // 2, 99) > 0.8:
        c = teinte((84, 152, 122), 0.95 + 0.1 * n)
    if motif == "mousse" and h01(x // 2, y // 2, 42) > 0.72:
        c = teinte((88, 128, 58), 0.9 + 0.2 * n)
    return c


class Modele:
    def __init__(self, nom, largeur, hauteur):
        self.nom, self.largeur, self.hauteur = nom, largeur, hauteur
        self.elements, self.racines = [], []
        self.os_ = {}
        self.img = Image.new("RGBA", (largeur, hauteur), (0, 0, 0, 0))
        self.curseur = [0, 0, 0]            # x, y de l'etagere, hauteur de l'etagere

    def uid(self, *parts):
        return str(uuid.uuid5(GRAINE, "/".join(str(p) for p in (self.nom, *parts))))

    def os(self, nom, origine, parent=None):
        g = {"name": nom, "origin": list(origine), "rotation": [0, 0, 0], "color": 0, "uuid": self.uid("os", nom), "export": True,
             "isOpen": True, "locked": False, "visibility": True, "autouv": 0, "children": []}
        self.os_[nom] = g
        (self.os_[parent]["children"] if parent else self.racines).append(g)
        return g

    def _place(self, l, h):
        x, y, hl = self.curseur
        if x + l > self.largeur:
            x, y, hl = 0, y + hl, 0
        assert y + h <= self.hauteur, f"{self.nom} : texture pleine"
        self.curseur = [x + l, y, max(hl, h)]
        return x, y

    def cube(self, os_, nom, de, a, matiere, rotation=(0, 0, 0), origine=None):
        dx, dy, dz = (int(round(a[i] - de[i])) for i in range(3))
        assert min(dx, dy, dz) >= 1 and all(abs(a[i] - de[i] - round(a[i] - de[i])) < 1e-9 for i in range(3)), (nom, de, a)
        u, v = self._place(2 * (dx + dz), dz + dy)
        for x in range(2 * (dx + dz)):
            for y in range(dz + dy):
                dans_haut = y < dz and dz <= x < dz + 2 * dx
                dans_cote = y >= dz
                if dans_haut or dans_cote:
                    self.img.putpixel((u + x, v + y), texel(matiere, u + x, v + y, dans_haut))
        faces = {"north": [u + dz, v + dz, u + dz + dx, v + dz + dy], "east": [u, v + dz, u + dz, v + dz + dy],
                 "south": [u + 2 * dz + dx, v + dz, u + 2 * dz + 2 * dx, v + dz + dy], "west": [u + dz + dx, v + dz, u + 2 * dz + dx, v + dz + dy],
                 "up": [u + dz + dx, v + dz, u + dz, v], "down": [u + 2 * dx + dz, v, u + dz + dx, v + dz]}
        e = {"name": nom, "box_uv": True, "rescale": False, "locked": False, "from": list(de), "to": list(a), "autouv": 0, "color": 0,
             "origin": list(origine or self.os_[os_]["origin"]), "rotation": list(rotation), "uv_offset": [u, v], "type": "cube",
             "faces": {k: {"uv": f, "texture": 0} for k, f in faces.items()}, "uuid": self.uid("el", nom)}
        self.elements.append(e)
        self.os_[os_]["children"].append(e["uuid"])
        return e

    def animation(self, nom, duree, boucle, os_cles):
        animateurs = {}
        for o, cles in os_cles.items():
            kf = [{"channel": "rotation", "data_points": [{"x": str(round(r[0], 3)), "y": str(round(r[1], 3)), "z": str(round(r[2], 3))}],
                   "uuid": self.uid(nom, o, i), "time": round(t, 4), "color": -1, "interpolation": "catmullrom"} for i, (t, r) in enumerate(cles)]
            animateurs[self.os_[o]["uuid"]] = {"name": o, "type": "bone", "keyframes": kf}
        return {"uuid": self.uid("anim", nom), "name": nom, "loop": "loop" if boucle else "once", "override": False, "length": duree, "snapping": 20,
                "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": animateurs}

    def ecrire(self, animations, texture):
        b = io.BytesIO()
        self.img.save(b, format="PNG")
        d = {"meta": {"format_version": "4.10", "model_format": "modded_entity", "box_uv": True}, "name": self.nom, "model_identifier": self.nom,
             "modded_entity_version": "1.17", "modded_entity_flip_y": True, "visible_box": [2, 3, 0],
             "resolution": {"width": self.largeur, "height": self.hauteur}, "elements": self.elements, "outliner": self.racines,
             "textures": [{"path": "", "name": f"{self.nom}.png", "folder": "entity", "namespace": "donjon", "id": "0", "width": self.largeur,
                           "height": self.hauteur, "uv_width": self.largeur, "uv_height": self.hauteur, "particle": False, "render_mode": "default",
                           "visible": True, "internal": True, "saved": True, "uuid": self.uid("texture"),
                           "source": "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()}],
             "animations": animations}
        SORTIE.mkdir(parents=True, exist_ok=True)
        (SORTIE / f"{self.nom}.bbmodel").write_text(json.dumps(d, indent=1), encoding="utf-8")
        TEXTURES.mkdir(parents=True, exist_ok=True)
        self.img.save(TEXTURES / texture)
        return d


def onde(amplitude, axe, duree, pas=8, phase=0.0):
    cles = []
    for i in range(pas + 1):
        r = [0.0, 0.0, 0.0]
        r[axe] = amplitude * math.sin(2 * math.pi * i / pas + phase)
        cles.append((duree * i / pas, tuple(r)))
    return cles


def mannequin():
    m = Modele("mannequin_armes", 128, 64)
    m.os("racine", (0, 0, 0))
    m.os("pieu", (0, 0, 0), "racine")
    m.cube("pieu", "pieu", (-1, 2, -1), (1, 14, 1), "bois")
    m.cube("pieu", "sabot", (-2, 0, -2), (2, 2, 2), "fer")
    m.os("corps", (0, 14, 0), "racine")
    m.cube("corps", "torse", (-5, 14, -3), (5, 26, 3), "paille")
    m.cube("corps", "dossiere", (-4, 17, 3), (4, 25, 4), "cuivre")
    m.cube("corps", "ceinture", (-5.5 + 0.5, 14, -3.5 + 0.5), (5, 16, 3), "cuir")
    m.cube("corps", "cible_ext", (-3, 19, -4), (3, 25, -3), "cible_rouge")
    m.cube("corps", "cible_int", (-1, 21, -5), (1, 23, -4), "cible_blanc")
    m.os("tete", (0, 26, 0), "corps")
    m.cube("tete", "sac", (-4, 26, -4), (4, 34, 4), "paille_sombre")
    m.cube("tete", "casque", (-5, 32, -5), (5, 35, 5), "cuivre")
    m.cube("tete", "cimier", (-1, 35, -4), (1, 37, 4), "cuir")
    m.cube("tete", "lueur_oeil_g", (1, 29, -5), (3, 31, -4), "lueur_ambre")
    m.cube("tete", "lueur_oeil_d", (-3, 29, -5), (-1, 31, -4), "lueur_ambre")
    m.cube("tete", "couture", (-3, 27, -5), (3, 28, -4), "cuir")
    m.os("bras_g", (6, 25, 0), "corps")
    m.cube("bras_g", "bras_g", (5, 15, -1.5 + 0.5), (8, 25, 2), "paille")
    m.cube("bras_g", "epaule_g", (5, 23, -2), (9, 26, 2), "cuir")
    m.os("epee", (6.5, 16, -1), "bras_g")
    m.cube("epee", "garde", (5, 15, -3), (8, 16, 1), "bois")
    m.cube("epee", "lame", (6, 15, -17), (7, 17, -3), "bois_clair")
    m.os("bras_d", (-6, 25, 0), "corps")
    m.cube("bras_d", "bras_d", (-8, 15, -1), (-5, 25, 2), "paille")
    m.cube("bras_d", "epaule_d", (-9, 23, -2), (-5, 26, 2), "cuir")
    m.cube("bras_d", "targe", (-10, 13, -5), (-9, 23, 5), "bois")
    m.cube("bras_d", "umbo", (-11, 16, -2), (-10, 20, 2), "cuivre")
    tout = {}
    anims = [
        # il sautille sur son pieu : le corps plonge et se redresse, les bras battent
        m.animation("marcher", 0.5, True, {"corps": [(0, (0, 0, 0)), (0.12, (10, 0, 0)), (0.25, (-4, 0, 0)), (0.5, (0, 0, 0))],
                                             "bras_g": onde(14, 0, 0.5), "bras_d": onde(-14, 0, 0.5),
                                             "tete": [(0, (0, 0, 0)), (0.12, (-6, 0, 0)), (0.5, (0, 0, 0))]}),
        m.animation("repos", 2.0, True, {"corps": onde(3, 2, 2.0), "tete": onde(4, 1, 2.0, phase=1.0), "bras_g": onde(4, 0, 2.0),
                                           "bras_d": onde(-4, 0, 2.0)}),
        # le coup d'epee : levee, puis abattue en travers
        m.animation("frapper", 0.6, False, {"bras_g": [(0, (0, 0, 0)), (0.2, (-110, 0, -20)), (0.35, (30, 0, 10)), (0.6, (0, 0, 0))],
                                              "epee": [(0, (0, 0, 0)), (0.2, (-20, 0, 0)), (0.35, (20, 0, 0)), (0.6, (0, 0, 0))],
                                              "corps": [(0, (0, 0, 0)), (0.2, (0, 20, 0)), (0.35, (8, -25, 0)), (0.6, (0, 0, 0))]}),
        # le bond vers un perchoir : il se ramasse puis se detend
        m.animation("bondir", 0.8, False, {"corps": [(0, (0, 0, 0)), (0.3, (25, 0, 0)), (0.45, (-20, 0, 0)), (0.8, (0, 0, 0))],
                                             "bras_g": [(0, (0, 0, 0)), (0.3, (40, 0, 0)), (0.45, (-150, 0, 0)), (0.8, (0, 0, 0))],
                                             "bras_d": [(0, (0, 0, 0)), (0.3, (40, 0, 0)), (0.45, (-150, 0, 0)), (0.8, (0, 0, 0))]}),
    ]
    del tout
    return m.ecrire(anims, "mannequin_armes.png")


def precepteur():
    m = Modele("precepteur", 256, 128)
    m.os("racine", (0, 0, 0))
    for c, s in (("g", 1), ("d", -1)):
        x0, x1 = (2, 8) if s > 0 else (-8, -2)
        m.os(f"jambe_{c}", (5 * s, 24, 0), "racine")
        m.cube(f"jambe_{c}", f"cuisse_{c}", (x0, 12, -3), (x1, 24, 3), "pierre")
        m.cube(f"jambe_{c}", f"tibia_{c}", (x0 + 0.5 - 0.5, 3, -3), (x1, 12, 3), "pierre_sombre")
        m.cube(f"jambe_{c}", f"pied_{c}", (x0 - 1 if s > 0 else x0, 0, -6), (x1 + 1 if s < 0 else x1 + 0, 3, 3), "pierre")
        m.cube(f"jambe_{c}", f"racine_{c}1", (x0 - 1 if s > 0 else x0 - 1, 8, -4), (x1 + 1, 10, 4), "racine")
        m.cube(f"jambe_{c}", f"racine_{c}2", (x0 - 1, 16, -4), (x1 + 1, 18, 4), "racine")
        m.cube(f"jambe_{c}", f"genou_{c}", (x0 + 1, 11, -4), (x1 - 1, 14, -3), "cuivre")
    m.os("corps", (0, 26, 0), "racine")
    m.cube("corps", "bassin", (-7, 24, -4), (7, 30, 4), "pierre_sombre")
    m.cube("corps", "torse", (-9, 30, -5), (9, 46, 5), "pierre")
    m.cube("corps", "plastron", (-7, 33, -6), (7, 44, -5), "cuivre")
    m.cube("corps", "lueur_coeur", (-2, 37, -7), (2, 41, -6), "lueur_coeur")
    m.cube("corps", "racines_ventre", (-8, 28, -5), (8, 30, 5), "racine")
    m.cube("corps", "cheminee_g", (4, 44, 5), (6, 52, 7), "cuivre")
    m.cube("corps", "cheminee_d", (-6, 44, 5), (-4, 50, 7), "cuivre")
    m.os("voile", (0, 44, 6), "corps")
    m.cube("voile", "mat", (-1, 30, 6), (1, 54, 7), "bois")
    m.cube("voile", "toile_g", (1, 32, 7), (13, 52, 8), "azur")
    m.cube("voile", "toile_d", (-13, 32, 7), (-1, 52, 8), "azur")
    m.cube("voile", "vergue", (-14, 52, 6), (14, 53, 8), "bois")
    m.os("tete", (0, 46, 0), "corps")
    m.cube("tete", "crane", (-5, 46, -5), (5, 56, 5), "pierre")
    m.cube("tete", "visiere", (-6, 50, -6), (6, 52, -5), "cuivre")
    m.cube("tete", "lueur_oeil_v", (-4, 52, -6), (-2, 54, -5), "lueur_vert")
    m.cube("tete", "lueur_oeil_c", (-1, 53, -6), (1, 55, -5), "lueur_cuivre")
    m.cube("tete", "lueur_oeil_a", (2, 52, -6), (4, 54, -5), "lueur_azur")
    m.cube("tete", "couronne_racines", (-6, 56, -6), (6, 58, 6), "racine")
    m.cube("tete", "machoire", (-4, 46, -6), (4, 49, -5), "pierre_sombre")
    for c, s in (("g", 1), ("d", -1)):
        x0, x1 = (9, 15) if s > 0 else (-15, -9)
        m.os(f"bras_{c}", (12 * s, 44, 0), "corps")
        m.cube(f"bras_{c}", f"epaule_{c}", (x0, 40, -4), (x1, 47, 4), "cuivre")
        m.cube(f"bras_{c}", f"bras_{c}", (x0 + 1, 26, -2), (x1 - 1, 40, 2), "fer")
        m.cube(f"bras_{c}", f"tuyau_{c}", ((x1 - 1) if s > 0 else (x0 - 1), 28, -1), (x1 if s > 0 else x0, 42, 1), "cuivre")
        m.cube(f"bras_{c}", f"poing_{c}", (x0, 20, -3), (x1, 26, 3), "pierre_sombre")
        m.cube(f"bras_{c}", f"bague_{c}", (x0, 25, -3), (x1, 27, 3) if False else (x1, 27, 3), "cuivre")
    anims = [
        m.animation("marcher", 1.2, True, {"jambe_g": onde(18, 0, 1.2), "jambe_d": onde(-18, 0, 1.2), "bras_g": onde(-10, 0, 1.2),
                                             "bras_d": onde(10, 0, 1.2), "corps": onde(2, 2, 0.6)}),
        m.animation("repos", 3.0, True, {"voile": onde(6, 0, 3.0), "tete": onde(5, 1, 3.0, phase=0.8), "bras_g": onde(3, 2, 3.0),
                                           "bras_d": onde(-3, 2, 3.0), "corps": onde(1.5, 0, 3.0)}),
        # les deux poings levés puis abattus : les racines sortent du sol
        m.animation("frapper", 1.0, False, {"bras_g": [(0, (0, 0, 0)), (0.4, (-160, 0, 15)), (0.55, (20, 0, 0)), (1.0, (0, 0, 0))],
                                              "bras_d": [(0, (0, 0, 0)), (0.4, (-160, 0, -15)), (0.55, (20, 0, 0)), (1.0, (0, 0, 0))],
                                              "corps": [(0, (0, 0, 0)), (0.4, (-12, 0, 0)), (0.55, (18, 0, 0)), (1.0, (0, 0, 0))]}),
        # un bras tendu : il lance une rafale
        m.animation("lancer", 0.8, False, {"bras_g": [(0, (0, 0, 0)), (0.3, (-60, -30, 0)), (0.45, (-95, 10, 0)), (0.8, (0, 0, 0))],
                                             "voile": [(0, (0, 0, 0)), (0.3, (-20, 0, 0)), (0.45, (25, 0, 0)), (0.8, (0, 0, 0))],
                                             "tete": [(0, (0, 0, 0)), (0.45, (-10, 0, 0)), (0.8, (0, 0, 0))]}),
        # le reveil de la presentation : il se redresse, la voile s'ouvre, les yeux s'allument
        m.animation("reveil", 3.0, False, {"corps": [(0, (40, 0, 0)), (1.2, (35, 0, 0)), (2.0, (-10, 0, 0)), (3.0, (0, 0, 0))],
                                             "tete": [(0, (30, 0, 0)), (1.6, (25, 0, 0)), (2.2, (-20, 0, 0)), (3.0, (0, 0, 0))],
                                             "voile": [(0, (50, 0, 0)), (1.8, (50, 0, 0)), (2.4, (-15, 0, 0)), (3.0, (0, 0, 0))],
                                             "bras_g": [(0, (20, 0, 0)), (2.0, (-120, 0, 20)), (3.0, (0, 0, 0))],
                                             "bras_d": [(0, (20, 0, 0)), (2.0, (-120, 0, -20)), (3.0, (0, 0, 0))]}),
    ]
    return m.ecrire(anims, "precepteur.png")


if __name__ == "__main__":
    mannequin()
    precepteur()
    print("ecrit", SORTIE / "mannequin_armes.bbmodel", SORTIE / "precepteur.bbmodel")
