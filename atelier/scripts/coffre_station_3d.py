# [claude-build] Modele 3D anime du coffre du Donjon de la Station, pour Blockbench (Luca, 16/12 : « revoie l'esthetique des coffres, via
# Blockbench modelise des coffres dans la DA de chaque donjon ») : une caisse de materiel de la station de pompage, tole peinte du bleu
# canard des murs, coins de cuivre, bande de rayures de danger au pied, rivets, moraillon de laiton et petit volant de vanne sur le couvercle.
# Le couvercle pivote sur sa charniere arriere (animations ouvrir / fermer).
# Ecrit atelier/modeles/station/coffre_station.bbmodel (format « Modded Entity », box UV, comme casier_3d.py), sa texture, l'icone de l'objet
# et la texture de particules du bloc. Ensuite :
#   python atelier/scripts/bbmodel_vers_java.py atelier/modeles/station/coffre_station.bbmodel atelier/donjon/arene/src/main/java/fr/atelier/grappin --nom CoffreStation
# Une fois retouche dans Blockbench, le .bbmodel est la source : ne plus relancer ce script.
import json
import random
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from donjon_3d import Modele, bbmodel  # noqa: E402

RACINE = Path(__file__).resolve().parents[2]
SORTIE = RACINE / "atelier/modeles/station"
ASSETS = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/textures"

PEINTURE = [(10, 62, 72), (20, 98, 112), (34, 128, 144), (92, 176, 186)]      # le bleu canard des murs de la station, du sombre au clair
CUIVRE = [(110, 52, 34), (160, 84, 56), (196, 112, 78), (230, 160, 118)]
VERT_DE_GRIS = (88, 160, 132)
LAITON = [(120, 88, 24), (178, 136, 40), (220, 180, 70), (250, 226, 140)]
DANGER = [(232, 186, 30), (26, 26, 28)]
INTERIEUR = [(22, 26, 30), (34, 40, 46)]
VOLANT = [(130, 26, 22), (184, 44, 34), (220, 82, 62)]                         # les volants de vanne de la station sont rouges

DESSUS, AVANT = 4, 1                # ordre des faces de Modele.texture : nord, sud (+z, l'avant), est, ouest, dessus, dessous


def melange(c1, c2, k):
    return tuple(int(c1[i] + (c2[i] - c1[i]) * k) for i in range(3))


def peintre(matiere):
    """f(face, x, y, l, h, alea) -> couleur d'un texel."""
    def tole(face, x, y, l, h, a, rivets=True):
        bord = l > 3 and h > 3 and (x in (0, l - 1) or y in (0, h - 1))
        if bord:
            return PEINTURE[1]
        if rivets and l > 5 and h > 4 and x in (1, l - 2) and y % 3 == 1:
            return PEINTURE[3]                                                  # un rang de rivets le long des bords
        if a.random() < 0.06:
            return melange(PEINTURE[2], CUIVRE[1], 0.35)                        # une trace de rouille
        return PEINTURE[2] if a.random() < 0.88 else melange(PEINTURE[2], PEINTURE[1], 0.4)

    def caisse(face, x, y, l, h, a):
        if face == DESSUS:
            return INTERIEUR[0] if 0 < x < l - 1 and 0 < y < h - 1 else PEINTURE[1]     # l'interieur, vu couvercle ouvert
        return tole(face, x, y, l, h, a)

    def couvercle(face, x, y, l, h, a):
        if face == DESSUS and 2 <= x <= l - 3 and 2 <= y <= h - 3 and (x in (2, l - 3) or y in (2, h - 3)):
            return PEINTURE[1]                                                  # le panneau embouti du couvercle
        if face == 5:
            return INTERIEUR[1]
        return tole(face, x, y, l, h, a)

    def cuivre(face, x, y, l, h, a):
        if a.random() < 0.12:
            return VERT_DE_GRIS
        return CUIVRE[3] if (face == DESSUS or (x + y) % 5 == 0) else CUIVRE[a.choice((1, 2, 2))]

    def danger(face, x, y, l, h, a):
        return DANGER[((x + y) // 2) % 2] if face != DESSUS else DANGER[1]

    def laiton(face, x, y, l, h, a):
        if face == AVANT and l >= 3 and h >= 3 and x == l // 2 and y == h // 2:
            return (20, 18, 14)                                                 # le trou du moraillon
        return LAITON[3] if face == DESSUS else LAITON[a.choice((1, 2, 2, 3))]

    def volant(face, x, y, l, h, a):
        return VOLANT[2] if face == DESSUS else VOLANT[a.choice((0, 1, 1))]

    return {"caisse": caisse, "couvercle": couvercle, "cuivre": cuivre, "danger": danger, "laiton": laiton, "volant": volant}[matiere]


class ModeleCoffre(Modele):
    """Comme Modele, mais le pinceau sait quelle face il peint (comme le casier)."""

    def texture(self, places, _=None):
        img = Image.new("RGBA", (self.taille, self.taille), (0, 0, 0, 0))
        p = img.load()
        for k, ((_, _, mat, de, a, _), (u, v)) in enumerate(zip(self.cubes, places)):
            w, h, d = (int(-(-(a[i] - de[i]) // 1)) for i in range(3))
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
    m = ModeleCoffre("coffre_station", 128)
    m.os_("racine", None, (0, 0, 0))
    m.os_("caisse", "racine", (0, 0, 0))
    m.os_("couvercle", "caisse", (0, 10, -7))                                    # charniere : arete haute de l'arriere
    # La caisse : tole peinte, bande de danger au pied, quatre coins de cuivre, anneau du moraillon a l'avant.
    m.cube("caisse", "corps", "caisse", (-7, 1, -7), (7, 10, 7))
    m.cube("caisse", "pied", "danger", (-7, 0, -7), (7, 1, 7))
    for nom, (x, z) in {"coin_no": (-7.5, -7.5), "coin_ne": (5.5, -7.5), "coin_so": (-7.5, 5.5), "coin_se": (5.5, 5.5)}.items():
        m.cube("caisse", nom, "cuivre", (x, 0, z), (x + 2, 10, z + 2))
    m.cube("caisse", "anneau", "laiton", (-1, 6, 7), (1, 8, 7.5))
    # Le couvercle : tole et panneau embouti, coins de cuivre, moraillon de laiton qui retombe sur l'avant, petit volant de vanne rouge.
    m.cube("couvercle", "plaque", "couvercle", (-7, 10, -7), (7, 14, 7))
    for nom, (x, z) in {"chape_no": (-7.5, -7.5), "chape_ne": (5.5, -7.5), "chape_so": (-7.5, 5.5), "chape_se": (5.5, 5.5)}.items():
        m.cube("couvercle", nom, "cuivre", (x, 10, z), (x + 2, 14.5, z + 2))
    m.cube("couvercle", "moraillon", "laiton", (-1.5, 7.5, 7), (1.5, 12, 8))
    m.cube("couvercle", "moyeu", "laiton", (-1, 14, -1), (1, 15.5, 1))
    m.cube("couvercle", "rayon_x", "volant", (-3, 14.5, -0.5), (3, 15, 0.5))
    m.cube("couvercle", "rayon_z", "volant", (-0.5, 14.5, -3), (0.5, 15, 3))
    m.cube("couvercle", "jante_n", "volant", (-3, 14.5, -3.5), (3, 15.5, -2.5))
    m.cube("couvercle", "jante_s", "volant", (-3, 14.5, 2.5), (3, 15.5, 3.5))
    m.cube("couvercle", "jante_e", "volant", (2.5, 14.5, -2.5), (3.5, 15.5, 2.5))
    m.cube("couvercle", "jante_o", "volant", (-3.5, 14.5, -2.5), (-2.5, 15.5, 2.5))
    anim = {
        "ouvrir": (0.5, "hold", {"couvercle": {"rotation": [(0, (0, 0, 0)), (0.3, (-100, 0, 0)), (0.42, (-88, 0, 0)), (0.5, (-92, 0, 0))]}}),
        "fermer": (0.4, "hold", {"couvercle": {"rotation": [(0, (-92, 0, 0)), (0.28, (3, 0, 0)), (0.34, (-2, 0, 0)), (0.4, (0, 0, 0))]}}),
    }
    return m, anim


def icone():
    """Icone 16 x 16 de l'objet : la caisse vue de face, coins de cuivre, pied raye, moraillon, volant rouge au-dessus."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = img.load()
    for y in range(4, 16):
        for x in range(1, 15):
            p[x, y] = PEINTURE[2] + (255,)
    for x in range(1, 15):
        p[x, 8] = PEINTURE[1] + (255,)                                       # la jointure du couvercle
        p[x, 15] = DANGER[((x // 2) % 2)] + (255,)
    for y in range(4, 16):
        for x in (1, 2, 13, 14):
            p[x, y] = CUIVRE[2 if x in (1, 14) else 1] + (255,)
    for y in range(7, 11):
        for x in (7, 8):
            p[x, y] = LAITON[2] + (255,)
    for x in range(5, 11):
        p[x, 2] = VOLANT[1] + (255,)
    for x in (7, 8):
        p[x, 3] = LAITON[2] + (255,)
    p[5, 3], p[10, 3] = VOLANT[0] + (255,), VOLANT[0] + (255,)
    return img


def particules():
    img = Image.new("RGBA", (16, 16))
    alea = random.Random(7)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), (PEINTURE[2] if alea.random() < 0.75 else alea.choice((PEINTURE[1], CUIVRE[2]))) + (255,))
    return img


def main():
    SORTIE.mkdir(parents=True, exist_ok=True)
    for d in ("entity", "item", "block"):
        (ASSETS / d).mkdir(parents=True, exist_ok=True)
    m, anim = coffre()
    places = m.ranger()
    tex = m.texture(places)
    tex.save(ASSETS / "entity" / "coffre_station.png")
    (SORTIE / "coffre_station.bbmodel").write_text(json.dumps(bbmodel(m, places, tex, anim), indent=1) + "\n", encoding="utf-8")
    icone().save(ASSETS / "item" / "coffre_station.png")
    particules().save(ASSETS / "block" / "coffre_station.png")
    print("coffre_station.bbmodel, texture, icone et particules ecrits")


if __name__ == "__main__":
    main()
