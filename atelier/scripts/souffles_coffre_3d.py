# [claude-build] Modele 3D anime du coffre de la Tour des Souffles pour Blockbench (Luca, 16/12 : « revoie l'esthetique des coffres, via
# blockbench modelise des coffres dans la DA de chaque donjon »). Un coffre d'iles celestes : socle et colonnettes de pierre blonde, parois
# de pierre blanche, facade d'email ciel traversee de filets de vent, medaillon de bronze, trois plumes sur chaque flanc ; un couvercle
# bombe (pierre blanche, email ciel, pierre blonde) cercle de deux sangles de bronze, une gemme couleur de vent au faite, et une agrafe
# de bronze qui pend sur la facade. Dedans, un velours bleu nuit. Le couvercle pivote sur sa charniere arriere (animations ouvrir / fermer),
# l'agrafe se balance quand il se leve.
# Ecrit atelier/modeles/souffles/coffre_souffles.bbmodel (format « Modded Entity », box UV, comme casier_3d.py), la texture du modele,
# l'icone de l'objet et la texture de particules du bloc. Ensuite :
#   python atelier/scripts/bbmodel_vers_java.py atelier/modeles/souffles/coffre_souffles.bbmodel atelier/donjon/arene/src/main/java/fr/atelier/grappin --nom CoffreSouffles
# Une fois retouche dans Blockbench, le .bbmodel est la source : ne plus relancer ce script (test_souffles_coffre verifie que les classes
# Java sont a jour du .bbmodel).
import json
import math
import random
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from donjon_3d import Modele, bbmodel  # noqa: E402

RACINE = Path(__file__).resolve().parents[2]
SORTIE = RACINE / "atelier/modeles/souffles"
ASSETS = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/textures"

# Les matieres de la Tour (relevees sur ses textures de bloc), du plus sombre au plus clair.
BLONDE = [(168, 134, 90), (206, 178, 128), (236, 213, 166), (248, 234, 198)]       # pierre_blonde
BLANCHE = [(206, 200, 184), (232, 227, 214), (243, 239, 229), (251, 249, 244)]     # pierre_blanche
CIEL = [(72, 132, 168), (102, 169, 194), (131, 198, 223), (200, 234, 246)]          # enduit_ciel
EMAIL = [(42, 99, 189), (58, 123, 224), (95, 151, 238), (156, 198, 255)]            # email_bleu
BRONZE = [(126, 92, 38), (170, 130, 58), (214, 178, 92), (244, 218, 140)]           # bronze
VELOURS = [(22, 30, 62), (32, 46, 90), (48, 68, 124)]                                # l'interieur
VENT = [(104, 208, 244), (196, 244, 255), (236, 252, 255)]                          # lum_vent, la gemme

# Ordre des faces de ModeleCoffre.texture (celui de faces_box) : nord, sud (+z, l'avant), est, ouest, dessus, dessous
NORD, SUD, EST, OUEST, DESSUS, DESSOUS = range(6)


def melange(c1, c2, k):
    return tuple(int(c1[i] + (c2[i] - c1[i]) * k) for i in range(3))


def bruite(pal, a, clair=2):
    return pal[clair] if a.random() < 0.82 else pal[clair + (1 if a.random() < 0.5 and clair + 1 < len(pal) else -1)]


def peintre(matiere):
    """f(face, x, y, l, h, alea) -> couleur d'un texel (x, y depuis le coin haut gauche de la face, vue de dehors)."""
    def socle(face, x, y, l, h, a):
        if face == DESSUS:
            return bruite(BLONDE, a, 2)
        if y == 0:
            return BLONDE[3]                                                  # l'arete du socle accroche la lumiere
        return BLONDE[1] if a.random() < 0.85 else BLONDE[0]

    def blanche(face, x, y, l, h, a):
        if face in (DESSUS, DESSOUS):
            return bruite(BLANCHE, a, 2)
        if x in (0, l - 1) and l > 3:
            return BLANCHE[1]
        return bruite(BLANCHE, a, 2)

    def facade(face, x, y, l, h, a):
        if face == NORD:
            return velours(face, x, y, l, h, a)                               # vue du dedans, couvercle leve
        if face != SUD:
            return blanche(face, x, y, l, h, a)
        if x in (0, l - 1) or y in (0, h - 1):
            return BLANCHE[2]                                                 # le cadre de pierre blanche
        if x in (1, l - 2) or y in (1, h - 2):
            return BRONZE[2] if (x + y) % 2 == 0 else BRONZE[1]               # un filet de bronze
        # trois filets de vent qui traversent l'email et s'enroulent au bout
        for rang, (y0, bout) in enumerate(((3, l - 4), (5, l - 3), (7, l - 5))):
            if y == y0 and 2 <= x <= bout - 1 and not (rang == 1 and 4 <= x <= l - 6):
                return CIEL[3]
            if y == y0 - 1 and x == bout:
                return CIEL[3]
        return CIEL[2] if a.random() < 0.86 else CIEL[1]

    def dos(face, x, y, l, h, a):
        return velours(face, x, y, l, h, a) if face == SUD else blanche(face, x, y, l, h, a)

    def colonne(face, x, y, l, h, a):
        if face in (DESSUS, DESSOUS):
            return BLONDE[3]
        if y in (0, h - 1):
            return BLONDE[3]                                                  # base et astragale
        return BLONDE[1] if x % 2 == 0 else BLONDE[2]                        # les cannelures

    def velours(face, x, y, l, h, a):
        if (x + 2 * y) % 5 == 0 and a.random() < 0.7:
            return VELOURS[2]                                                 # un semis d'etoiles a peine plus clair
        return VELOURS[1] if a.random() < 0.85 else VELOURS[0]

    def fond(face, x, y, l, h, a):
        return velours(face, x, y, l, h, a)

    def medaillon(face, x, y, l, h, a):
        if face != SUD:
            return BRONZE[1]
        if x in (0, l - 1) or y in (0, h - 1):
            return BRONZE[3] if (x, y) in ((0, 0), (1, 0), (0, 1)) else BRONZE[2]
        return EMAIL[3] if (x, y) == (1, 1) else EMAIL[1]

    def plume(face, x, y, l, h, a):
        if face in (EST, OUEST):
            pointe = x < 3 if face == EST else x > l - 4                         # la pointe, vers l'arriere (-z)
            if pointe:
                return EMAIL[2] if y == 0 else CIEL[2]
            return BLANCHE[1] if y == h - 1 else BLANCHE[3]                    # le bord du dessous, a l'ombre
        return CIEL[2] if face == NORD else BLANCHE[2]

    def plateau(face, x, y, l, h, a):
        if face == DESSOUS:
            return velours(face, x, y, l, h, a)
        if face == DESSUS:
            if x in (0, l - 1) or y in (0, l - 1):
                return BLANCHE[2]
            if x in (1, l - 2) or y in (1, h - 2):
                return BRONZE[2]
            return bruite(BLANCHE, a, 2)
        return BRONZE[2] if y == h - 1 else bruite(BLANCHE, a, 2)

    def ciel(face, x, y, l, h, a):
        if face == DESSUS and y % 3 == 1 and (x + y) % 5 != 0:
            return CIEL[3]                                                    # des filets de vent sur le dome
        return CIEL[2] if a.random() < 0.86 else CIEL[1]

    def blonde(face, x, y, l, h, a):
        return bruite(BLONDE, a, 2)

    def bronze(face, x, y, l, h, a):
        if face == DESSUS or y == 0:
            return BRONZE[3]
        return BRONZE[2] if a.random() < 0.75 else BRONZE[1]

    def email(face, x, y, l, h, a):
        return EMAIL[3] if face == DESSUS or (x, y) == (0, 0) else EMAIL[2]

    def lueur(face, x, y, l, h, a):
        return VENT[2] if face == DESSUS else VENT[1] if (x + y) % 2 == 0 else VENT[0]

    return {"socle": socle, "blanche": blanche, "facade": facade, "dos": dos, "colonne": colonne, "fond": fond, "medaillon": medaillon,
            "plume": plume, "plateau": plateau, "ciel": ciel, "blonde": blonde, "bronze": bronze, "email": email, "lueur": lueur}[matiere]


class ModeleCoffre(Modele):
    """Comme Modele, mais le pinceau sait quelle face il peint (l'email de la facade, le velours du dedans)."""

    def texture(self, places, gemme=None):
        img = Image.new("RGBA", (self.taille, self.taille), (0, 0, 0, 0))
        p = img.load()
        for k, ((_, _, mat, de, a, _), (u, v)) in enumerate(zip(self.cubes, places)):
            w, h, d = (math.ceil(a[i] - de[i]) for i in range(3))
            f = peintre(mat)
            alea = random.Random(k * 7919)
            faces = ((u + d, v + d, w, h), (u + 2 * d + w, v + d, w, h), (u, v + d, d, h), (u + d + w, v + d, d, h),
                     (u + d, v, w, d), (u + d + w, v, w, d))
            for face, (fu, fv, fl, fh) in enumerate(faces):
                for yy in range(fh):
                    for xx in range(fl):
                        p[fu + xx, fv + yy] = f(face, xx, yy, fl, fh, alea) + (255,)
        return img


def coffre():
    m = ModeleCoffre("coffre_souffles", 128)
    m.os_("racine", None, (0, 0, 0))
    m.os_("caisse", "racine", (0, 0, 0))
    m.os_("couvercle", "racine", (0, 10, -7.5))                              # la charniere : l'arete arriere du haut de la caisse
    m.os_("fermoir", "couvercle", (0, 11.5, 7.5))                            # l'agrafe pend de l'arete avant du couvercle
    # La caisse : socle, parois creuses (on voit le velours couvercle leve), quatre colonnettes cannelees aux angles.
    m.cube("caisse", "socle", "socle", (-7.5, 0, -7.5), (7.5, 1.5, 7.5))
    m.cube("caisse", "facade", "facade", (-5.5, 1.5, 6), (5.5, 10, 7))
    m.cube("caisse", "dos", "dos", (-5.5, 1.5, -7), (5.5, 10, -6))
    m.cube("caisse", "flanc_g", "blanche", (-7, 1.5, -5.5), (-6, 10, 5.5))
    m.cube("caisse", "flanc_d", "blanche", (6, 1.5, -5.5), (7, 10, 5.5))
    m.cube("caisse", "fond", "fond", (-6, 1.5, -6), (6, 2.5, 6))
    for nom, (x, z) in (("colonne_av_g", (-7.5, 5.5)), ("colonne_av_d", (5.5, 5.5)), ("colonne_ar_g", (-7.5, -7.5)), ("colonne_ar_d", (5.5, -7.5))):
        m.cube("caisse", nom, "colonne", (x, 1.5, z), (x + 2, 10, z + 2))
    m.cube("caisse", "medaillon", "medaillon", (-2, 4.5, 7), (2, 8.5, 7.5))
    for cote, x0 in (("g", -7.75), ("d", 7)):                                   # une aile de trois plumes sur chaque flanc, relevee vers l'arriere
        for k, (y, z0, z1) in enumerate(((7.25, -5, 4), (5.75, -4, 3), (4.25, -3, 2))):
            m.cube("caisse", f"plume_{cote}{k}", "plume", (x0, y, z0), (x0 + 0.75, y + 1.25, z1), ("x", 22.5))
    # Le couvercle bombe, ses deux sangles de bronze et la gemme du faite (lueur_ : dessinee sans ombre par CoffreSoufflesRendu).
    m.cube("couvercle", "plateau", "plateau", (-7.5, 10, -7.5), (7.5, 11.5, 7.5))
    m.cube("couvercle", "dome", "ciel", (-6.5, 11.5, -6.5), (6.5, 12.5, 6.5))
    m.cube("couvercle", "faite", "blonde", (-5, 12.5, -5), (5, 13.5, 5))
    for nom, x in (("sangle_g", -4.5), ("sangle_d", 3.5)):
        m.cube("couvercle", nom, "bronze", (x, 11.5, -7.5), (x + 1, 12.75, 7.5))
    m.cube("couvercle", "lueur_gemme", "lueur", (-1, 13.5, -1), (1, 14.5, 1))
    m.cube("fermoir", "agrafe", "bronze", (-1.5, 8.5, 7.5), (1.5, 11.5, 8.25))
    m.cube("fermoir", "bouton", "email", (-0.5, 9.25, 8.25), (0.5, 10.25, 8.75))
    anim = {
        # le couvercle se leve vite, passe un peu la verticale et revient s'y tenir (a 90, comme un coffre : contre un mur, il ne le
        # traverse pas) ; l'agrafe ballotte au bout
        "ouvrir": (0.5, "hold", {"couvercle": {"rotation": [(0, (0, 0, 0)), (0.28, (-98, 0, 0)), (0.4, (-86, 0, 0)), (0.5, (-90, 0, 0))]},
                                 "fermoir": {"rotation": [(0, (0, 0, 0)), (0.28, (-30, 0, 0)), (0.4, (12, 0, 0)), (0.5, (0, 0, 0))]}}),
        # il retombe, rebondit a peine sur la caisse et se pose
        "fermer": (0.5, "hold", {"couvercle": {"rotation": [(0, (-90, 0, 0)), (0.3, (0, 0, 0)), (0.4, (-4, 0, 0)), (0.5, (0, 0, 0))]},
                                 "fermoir": {"rotation": [(0, (0, 0, 0)), (0.3, (0, 0, 0)), (0.4, (14, 0, 0)), (0.5, (0, 0, 0))]}}),
    }
    return m, anim


def icone():
    """Icone 16 x 16 de l'objet : le coffre vu de face, colonnettes, email aux filets de vent, couvercle blanc, agrafe, gemme."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = img.load()

    def r(x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                p[x, y] = c + (255,)
    r(0, 14, 15, 15, BLONDE[1])                                               # le socle
    r(0, 14, 15, 14, BLONDE[3])
    r(1, 8, 14, 13, BLANCHE[2])                                               # la caisse
    r(3, 9, 12, 13, CIEL[2])
    for x in range(4, 11):
        p[x, 10] = CIEL[3] + (255,)
    for x in range(5, 12):
        p[x, 12] = CIEL[3] + (255,)
    for x0 in (0, 14):                                                        # les colonnettes
        r(x0, 7, x0 + 1, 13, BLONDE[2])
        r(x0, 7, x0, 13, BLONDE[1])
    r(0, 5, 15, 6, BLANCHE[2])                                                # le couvercle
    r(0, 6, 15, 6, BRONZE[2])
    r(1, 3, 14, 4, CIEL[2])
    r(3, 2, 12, 2, BLONDE[2])
    r(7, 1, 8, 1, VENT[1])                                                    # la gemme
    p[7, 0], p[8, 0] = VENT[2] + (255,), VENT[0] + (255,)
    r(6, 6, 9, 8, BRONZE[2])                                                  # l'agrafe
    r(7, 7, 8, 7, EMAIL[2])
    r(3, 3, 3, 6, BRONZE[1])
    r(12, 3, 12, 6, BRONZE[1])
    return img


def particules():
    img = Image.new("RGBA", (16, 16))
    alea = random.Random(11)
    for y in range(16):
        for x in range(16):
            c = BLANCHE[2] if alea.random() < 0.6 else CIEL[2] if alea.random() < 0.7 else BRONZE[2]
            img.putpixel((x, y), c + (255,))
    return img


def main():
    SORTIE.mkdir(parents=True, exist_ok=True)
    for d in ("entity", "block/souffles"):
        (ASSETS / d).mkdir(parents=True, exist_ok=True)
    m, anim = coffre()
    places = m.ranger()
    texture = m.texture(places)
    texture.save(ASSETS / "entity" / "coffre_souffles.png")
    (SORTIE / "coffre_souffles.bbmodel").write_text(json.dumps(bbmodel(m, places, texture, anim), indent=1) + "\n", encoding="utf-8")
    icone().save(ASSETS / "block" / "souffles" / "coffre_souffles_objet.png")         # toutes les textures de la Tour sont sous block/souffles
    particules().save(ASSETS / "block" / "souffles" / "coffre_souffles.png")
    print("coffre_souffles.bbmodel, sa texture, son icone et ses particules ecrits")


if __name__ == "__main__":
    main()
