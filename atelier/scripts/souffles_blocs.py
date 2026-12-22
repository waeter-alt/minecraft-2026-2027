# [claude-build]
"""
souffles_blocs.py - les blocs des iles de la Tour des Souffles (decor et mecanismes de l'etape 1) : leurs textures 16 x 16 et leurs modeles
Blockbench « Java Block », d'apres les images de reference de Luca (atelier/docs/donjon_souffles/references.md).
    python atelier/scripts/souffles_blocs.py [--refaire]        (Pillow)
Ecrit atelier/modeles/souffles/<modele>.bbmodel (textures incluses). Un .bbmodel qui existe n'est PAS reecrit (une retouche dans
Blockbench serait perdue) ; --refaire les reecrit tous. Les fichiers du mod s'en tirent ensuite par atelier/scripts/souffles_modeles.sh.
Geometrie de la manche a air et du levier-girouette : reprise du dossier de conception (blocs.py), en tons clairs.
Reperes Minecraft : l'avant d'un bloc regarde le nord (z = 0).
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

RACINE = Path(__file__).resolve().parents[1]
MODELES = RACINE / "modeles" / "souffles"
TEXTURES_MOD = RACINE / "donjon/arene/src/main/resources/assets/donjon/textures/block/souffles"
GRAINE = uuid.UUID("70012026-1201-4c1e-9a11-00000000a1a5")
VIDE = (0, 0, 0, 0)


def rgb(h, a=255):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (a,)


def image(fond=VIDE):
    return Image.new("RGBA", (16, 16), fond)


def bruit(couleurs, poids, graine, a=255):
    r = random.Random(graine)
    img = image()
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), rgb(r.choices(couleurs, poids)[0], a))
    return img


def point(img, x, y, couleur):
    if 0 <= x < 16 and 0 <= y < 16:
        img.putpixel((x, y), couleur)


# ------------------------------------------------------------------------------------------------ les matieres (blocs pleins)
def pierre_blonde():
    img = bruit(["#ecd5a6", "#f1dcae", "#e4c993", "#dcc08c"], [6, 5, 3, 1], 101)
    for x in range(16):
        for y in (7, 15):
            point(img, x, y, rgb("#b89a6a" if x % 5 else "#a8865a"))
        for y in (0, 8):
            point(img, x, y, rgb("#f8eac6"))
    for y in range(16):
        x = 4 if y < 8 else 12
        point(img, x, y, rgb("#b89a6a"))
        point(img, (x + 1) % 16, y, rgb("#f6e6bf"))
    return img


def colonne_cote():
    img = image()
    tons = ["#b99b69", "#dcc08c", "#f3e0b4", "#ead29f"]          # une cannelure tous les 4 pixels
    r = random.Random(102)
    for y in range(16):
        for x in range(16):
            c = rgb(tons[x % 4])
            if r.random() < 0.08:
                c = rgb("#e4c993")
            point(img, x, y, c)
    return img


def colonne_bout():
    img = bruit(["#ecd5a6", "#f1dcae"], [3, 2], 103)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if 5.2 < d < 6.4:
                point(img, x, y, rgb("#b89a6a"))
            elif d < 2.2:
                point(img, x, y, rgb("#f8eac6"))
    return img


def pierre_blanche():
    img = bruit(["#f2eee3", "#ede8dc", "#f7f4ec"], [6, 3, 2], 104)
    for x in range(16):
        point(img, x, 3, rgb("#d8d2c2"))
        point(img, x, 4, rgb("#fbf9f4"))
    return img


def carreaux_bassin():
    r = random.Random(105)
    img = image()
    for ty in range(4):
        for tx in range(4):
            c = r.choices(["#8fc6d6", "#7fbacd", "#a6d6e2", "#6fb0c6"], [5, 4, 3, 2])[0]
            for y in range(4):
                for x in range(4):
                    point(img, tx * 4 + x, ty * 4 + y, rgb("#d8eef2") if x == 0 or y == 0 else rgb(c))
            point(img, tx * 4 + 1, ty * 4 + 1, rgb("#c4e8ef"))
    return img


def enduit_ciel():
    r = random.Random(106)
    base = rgb("#76b9d2")
    img = image()
    for y in range(16):
        for x in range(16):
            v = 9 * math.sin(2 * math.pi * (x + y) / 16) + 5 * math.sin(2 * math.pi * (2 * x - y) / 16) + r.uniform(-2, 2)
            point(img, x, y, tuple(max(0, min(255, int(base[i] + v))) for i in range(3)) + (255,))
    return img


def dalle_lumineuse():
    img = image(rgb("#ffffff"))
    for y in range(16):
        for x in range(16):
            bord = min(x, y, 15 - x, 15 - y)
            point(img, x, y, rgb({0: "#c3c6bc", 1: "#e4e8da", 2: "#f1f5e6"}.get(bord, "#fbfff4")))
    return img


def plafond_lames():
    img = bruit(["#bbbeb8", "#b4b7b1", "#c0c3bd"], [5, 4, 2], 108)
    for x in range(16):
        for y in range(0, 16, 4):
            point(img, x, y, rgb("#8d918c"))
            point(img, x, y + 1, rgb("#d6d9d3"))
    return img


def nuage():
    r = random.Random(109)
    img = image()
    for y in range(16):
        for x in range(16):
            v = math.sin(2 * math.pi * x / 16) * math.sin(2 * math.pi * y / 16) + math.sin(2 * math.pi * (x + 2 * y) / 16) * 0.6
            c = "#ffffff" if v > 0.4 else ("#f3f6fa" if v > -0.5 else "#e3eaf3")
            point(img, x, y, rgb(c, int(185 + 25 * v + r.uniform(-6, 6))))
    return img


def lum_coeur():
    r = random.Random(110)
    img = image()
    for y in range(16):
        for x in range(16):
            d = abs(x - 7.5) + abs(y - 7.5)
            c = "#f2ffff" if d < 3 else "#b4f1ff" if d < 6 else "#6fe0ff" if d < 9 else "#4fd8ff" if d < 12 else "#2aa9d8"
            if r.random() < 0.1:
                c = "#d8fbff"
            point(img, x, y, rgb(c))
    for k in range(16):                                                      # les aretes des facettes
        point(img, k, k, rgb("#e6fdff"))
        point(img, 15 - k, k, rgb("#8ae8ff"))
    return img


def verre():
    """Le panneau du garde-corps : presque rien, deux reflets en biais et un lisere."""
    img = image(rgb("#cfe4ea", 46))
    for k in range(16):
        point(img, k, (14 - k) % 16, rgb("#f2fbfd", 120))
        point(img, k, (9 - k) % 16, rgb("#f2fbfd", 80))
        point(img, 0, k, rgb("#b8d2da", 150))
        point(img, 15, k, rgb("#b8d2da", 150))
    return img


def main_courante():
    img = bruit(["#f6f5f1", "#eeece6"], [4, 2], 112)
    for x in range(16):
        for y in (1, 15):
            point(img, x, y, rgb("#c9c9c6"))
    return img


def toile(base, ombre, clair, graine):
    img = bruit([base, ombre], [5, 2], graine)
    for x in range(16):
        point(img, x, 5, rgb(clair))
        point(img, x, 12, rgb(clair))
    return img


COULEURS_PETALES = (("#e5322d", "#c4221f"), ("#f28a1e", "#d8700e"), ("#f7d21e", "#e2b70c"), ("#3cb54a", "#2c9a3a"),
                    ("#2ea6e6", "#1d8cc9"), ("#2c4fc2", "#213ea3"), ("#7b3fc4", "#6430a6"), ("#d8329a", "#ba2181"))


def petale(base, ombre, graine):
    """Un petale de plastique brillant : la couleur, ses ombres, quelques reflets."""
    img = bruit([base, ombre], [6, 2], graine)
    r = random.Random(graine)
    reflet = tuple(min(255, c + 45) for c in rgb(base)[:3]) + (255,)
    for _ in range(6):
        point(img, r.randrange(16), r.randrange(16), reflet)
    return img


def bois():
    img = bruit(["#7a5c3c", "#866746", "#6a4e32"], [5, 4, 3], 115)
    for x in range(16):
        for y in (3, 7, 11, 15):
            point(img, x, y, rgb("#4f3924"))
    return img


# ------------------------------------------------------------------------------------------------ les plantes (a trous)
def feuillage(img, r, verts, bas=15, haut=8, tiges=14):
    """Une touffe d'herbes et de feuilles qui monte du bas de la texture."""
    for _ in range(tiges):
        x = r.randrange(0, 16)
        h = r.randrange(haut, bas)
        pente = r.choice([-1, 0, 0, 1])
        c = rgb(r.choice(verts))
        for k in range(bas - h + 1):
            point(img, x + (pente if k > (bas - h) // 2 else 0), bas - k, c)
        if r.random() < 0.7:
            fy = r.randrange(h, bas + 1)
            for dx in (-1, 1):
                point(img, x + dx, fy, rgb(r.choice(verts)))
    for x in range(16):                                                      # le pied de la touffe est dense
        for y in (15, 14, 13):
            if r.random() < (0.9 if y == 15 else 0.6 if y == 14 else 0.35):
                point(img, x, y, rgb(r.choice(verts)))


def fleur_de_cote(img, x, y, forme, petale, clair, coeur):
    c, k = rgb(petale), rgb(clair)
    if forme == "aster":                                                     # une marguerite vue de trois quarts
        for dx in (-2, -1, 1, 2):
            point(img, x + dx, y, c)
        for dx in (-1, 1):
            point(img, x + dx, y - 1, k)
            point(img, x + dx, y + 1, c)
        point(img, x, y - 1, k)
        point(img, x, y, rgb(coeur))
    elif forme == "tulipe":
        for dx in (-1, 0, 1):
            point(img, x + dx, y, c)
            point(img, x + dx, y + 1, c)
        point(img, x - 1, y - 1, k)
        point(img, x + 1, y - 1, k)
        point(img, x, y + 2, rgb(coeur))
    elif forme == "etoile":
        for dx, dy in ((0, -1), (-1, 0), (1, 0), (0, 1)):
            point(img, x + dx, y + dy, c)
        point(img, x, y, rgb(coeur))
        point(img, x, y - 2, k)
    else:                                                                    # pompon
        for dy in range(-2, 3):
            for dx in range(-2, 3):
                if abs(dx) + abs(dy) <= 3:
                    point(img, x + dx, y + dy, k if dx + dy < 0 else c)
        point(img, x, y, rgb(coeur))


def tete(img, ox, oy, forme, petale, clair, coeur):
    """Une corolle vue de dessus, dans une case de 8 x 8 pixels."""
    c, k, m = rgb(petale), rgb(clair), rgb(coeur)
    for y in range(8):
        for x in range(8):
            dx, dy = x - 3.5, y - 3.5
            d = math.hypot(dx, dy)
            if forme == "aster":
                a = math.atan2(dy, dx)
                dedans = d < 3.9 and (d < 2.2 or abs(math.cos(4 * a)) > 0.45)
            elif forme == "etoile":
                dedans = abs(dx) < 1 and d < 3.9 or abs(dy) < 1 and d < 3.9 or abs(abs(dx) - abs(dy)) < 0.6 and d < 3
            elif forme == "tulipe":
                dedans = d < 3.2
            else:
                dedans = d < 3.6
            if dedans:
                point(img, ox + x, oy + y, m if d < 1.1 else (k if (dx + dy) < -1 else c))


def massif(graine, verts, fleurs, nombre):
    r = random.Random(graine)
    img = image()
    feuillage(img, r, verts)
    for i in range(nombre):
        forme, petale, clair, coeur = fleurs[i % len(fleurs)]
        x = 1 + (i * 14 // max(1, nombre - 1)) + r.choice([-1, 0, 1])
        y = r.randrange(3, 10)
        for k in range(y + 2, 15):
            point(img, x, k, rgb(verts[0]))
        fleur_de_cote(img, max(2, min(13, x)), y, forme, petale, clair, coeur)
    return img


def corolles(fleurs):
    img = image()
    for i, (ox, oy) in enumerate(((0, 0), (8, 0), (0, 8), (8, 8))):
        tete(img, ox, oy, *fleurs[i % len(fleurs)])
    return img


PARTERRES = {
    "mauve": (["#3d6126", "#5a8036", "#4c7230"],                              # le couloir courbe : asters violets a coeur jaune
              [("aster", "#8a76c9", "#a995dd", "#e8c84a"), ("aster", "#9c84d6", "#c3b3ec", "#f0d65c"), ("aster", "#7a66b8", "#a995dd", "#e8c84a")]),
    "rose_bleu": (["#2f4a2c", "#426338", "#36542f"],                          # l'escalier blanc : tulipes roses et etoiles bleu-violet
                  [("tulipe", "#d4527e", "#e77a9c", "#a83a62"), ("etoile", "#6f78c9", "#98a0e4", "#e8d88a"), ("tulipe", "#c4406e", "#e06a90", "#8f2e54"),
                   ("etoile", "#5f68b8", "#8890d8", "#d8c878")]),
    "pastel": (["#5c7f2c", "#7a9a39", "#6a8c32"],                             # le tunnel bleu : fleurs en boules pastel
               [("pompon", "#efe3a6", "#faf3cc", "#c9b86a"), ("pompon", "#e8a98c", "#f6c7ae", "#c07a60"), ("pompon", "#9a6f9c", "#bd95be", "#704a74"),
                ("pompon", "#d98aa4", "#eeb0c4", "#ac5e7a")]),
    "flamboyant": (["#37591f", "#527a2c", "#456b25"],                         # la galerie doree : dahlias, tulipes, oranges
                   [("pompon", "#b060a8", "#d08ac8", "#7a3474"), ("tulipe", "#c2314f", "#d9486b", "#8c1e36"), ("aster", "#e8792b", "#f5a458", "#8a3c12"),
                    ("tulipe", "#d9486b", "#ee7a92", "#9c2844")]),
}


def bouquet(img, cx, cy, rayon, r):
    """Une boule de fleurs : claire en haut a gauche, plus rose sur son pourtour, un coeur ou deux."""
    for dy in range(-rayon, rayon + 1):
        for dx in range(-rayon, rayon + 1):
            d = math.hypot(dx, dy)
            if d <= rayon + 0.3:
                c = "#ffeee6" if dx + dy < -1 else "#f9cfd0" if d < rayon - 0.4 else "#efaab8" if dx + dy > 0 else "#f7c6c6"
                point(img, cx + dx, cy + dy, rgb(c))
    for _ in range(rayon):
        point(img, cx + r.randrange(-1, 2), cy + r.randrange(-1, 2), rgb("#d8647c"))


def cerisier():
    """Trois guirlandes qui pendent : des boules de fleurs qui s'amincissent, quelques feuilles, du vide entre elles."""
    r = random.Random(130)
    img = image()
    for x0, longueur in ((3, 14), (12, 15), (8, 9)):
        for y in range(longueur):
            point(img, x0, y, rgb("#6b4a38"))
        y = 1
        while y < longueur:
            rayon = 3 if y < 4 else 2 if y < longueur - 3 else 1
            bouquet(img, x0 + r.choice([-1, 0, 1]), y, rayon, r)
            y += rayon + 2
        point(img, x0 + r.choice([-2, 2]), r.randrange(3, longueur), rgb("#8fae42"))
    return img


def lierre():
    r = random.Random(131)
    img = image()
    for x0 in range(1, 16, 3):                                               # des brins de longueurs differentes
        x, longueur = x0, r.randrange(8, 17)
        for y in range(longueur):
            point(img, x, y, rgb("#5a7a28"))
            if y % 2 == r.randrange(2):
                dx = r.choice([-1, 1])
                c = r.choice(["#7a9a36", "#8fae42", "#6c8a2e", "#9db441"])
                point(img, x + dx, y, rgb(c))
                point(img, x + dx, y + 1, rgb(c))
                point(img, x + 2 * dx, y + 1, rgb(c))
            if r.random() < 0.18:
                x += r.choice([-1, 1])
    return img


def racines():
    r = random.Random(132)
    img = image()
    for x0, longueur in ((2, 16), (5, 10), (8, 16), (11, 13), (14, 8), (7, 6)):
        x = x0
        for y in range(longueur):
            c = r.choice(["#5a4632", "#4a3a2a", "#3b3a3d", "#6a543c"])
            point(img, x, y, rgb(c))
            if y < longueur * 0.45:
                point(img, x + 1, y, rgb("#3b3029"))
            if r.random() < 0.3:
                x += r.choice([-1, 1])
            if r.random() < 0.12:
                point(img, x + r.choice([-2, 2]), y, rgb("#4a3a2a"))
    return img


def cuir():
    img = bruit(["#8a5636", "#9a6240", "#764729"], [5, 4, 2], 116)
    for x in range(16):
        for y in (1, 14):
            point(img, x, y, rgb("#c08a60"))
    return img


def email_bleu():
    """L'email bleu de tout ce qui accroche le grappin."""
    img = bruit(["#2f6fd0", "#3a7be0", "#2a63bd"], [5, 4, 2], 118)
    for x in range(16):
        point(img, x, 2, rgb("#9cc6ff"))
        point(img, x, 3, rgb("#5f97ee"))
    return img


def tige_de_paille(img, x, y, angle, longueur, corps, ombre, noeud, r):
    """Un brin de paille d'un pixel, son ombre juste dessous (a cote s'il est debout), un noeud plus sombre ca et la. Se raccorde d'un bord
    a l'autre."""
    debout = abs(math.sin(angle)) > abs(math.cos(angle))
    vus = set()
    for k in range(longueur * 2):
        t = k / 2
        px, py = round(x + t * math.cos(angle)) % 16, round(y + t * math.sin(angle)) % 16
        if (px, py) in vus:
            continue
        vus.add((px, py))
        img.putpixel(((px + 1) % 16, py) if debout else (px, (py + 1) % 16), rgb(ombre))
        img.putpixel((px, py), rgb(noeud if r.random() < 0.08 else corps))


def nid_brindilles():
    """De la paille doree (Luca, 5/12 : « que ca fasse plus paille », piste A) : vingt-six brins longs, presque tous couches un peu de
    travers, quelques-uns en biais, sur un fond de paille dans l'ombre. Remplace l'osier brun de la 4.15.0."""
    r = random.Random(201)
    img = image(rgb("#6e5222"))
    tons = (("#f0d77e", "#a8822f", "#c9a043"), ("#e2c262", "#97722a", "#b88f36"), ("#d7b250", "#8a6523", "#ad8530"),
            ("#f6e49c", "#b48e3c", "#d6b25a"))                                                  # le brin, son ombre, ses noeuds
    for _ in range(26):
        x, y = r.uniform(0, 16), r.uniform(0, 16)
        if r.random() < 0.85:
            angle = math.radians(r.choice((-1, 1)) * r.uniform(6, 22))
        else:
            angle = math.radians(r.choice((-1, 1)) * r.uniform(35, 55))
        corps, ombre, noeud = r.choice(tons)
        tige_de_paille(img, x, y, angle, r.randint(11, 16), corps, ombre, noeud, r)
    return img


def nid_branche():
    """Les brins qui depassent du nid : un pixel de large, ils ne montrent qu'une ligne de cette texture ; donc une paille presque unie (des
    rayures y feraient scintiller un brin couche), avec quelques noeuds. Sert aussi aux eclats quand on casse le bloc."""
    r = random.Random(211)
    img = image()
    for y in range(16):
        for x in range(16):
            point(img, x, y, rgb(r.choices(["#f0d77e", "#e2c262", "#d7b250", "#c9a043"], [5, 4, 2, 1])[0]))
    return img


def textures():
    t = {"pierre_blonde": pierre_blonde(), "colonne_cote": colonne_cote(), "colonne_bout": colonne_bout(), "pierre_blanche": pierre_blanche(),
         "carreaux_bassin": carreaux_bassin(), "enduit_ciel": enduit_ciel(), "lum_dalle": dalle_lumineuse(), "plafond_lames": plafond_lames(),
         "nuage": nuage(), "lum_coeur": lum_coeur(), "verre_corps": verre(), "main_courante": main_courante(),
         "toile_corail": toile("#e8798c", "#d4637a", "#f6a4b2", 113), "toile_blanche": toile("#f6f1e8", "#e6dfd2", "#d8cfbe", 114),
         "bois": bois(), **{n: petale(c, o, 140 + i) for i, (n, (c, o)) in enumerate(zip(PETALES, COULEURS_PETALES))}, "cerisier": cerisier(), "lierre": lierre(), "racines": racines(), "cuir": cuir(),
         "toile_bleue": toile("#3468aa", "#2a5692", "#78b4e6", 117), "email_bleu": email_bleu(),
         "nid_brindilles": nid_brindilles(), "nid_branche": nid_branche()}
    for i, (nom, (verts, fleurs)) in enumerate(PARTERRES.items()):
        t[f"massif_{nom}"] = massif(120 + i, verts, fleurs, 5)
        t[f"corolles_{nom}"] = corolles(fleurs)
    # les textures des bouches a vent, deja dans le mod : memes octets
    for nom in ("bronze", "cuivre", "fer", "vertdegris", "ombre", "lum_vent"):
        t[nom] = (TEXTURES_MOD / f"{nom}.png").read_bytes()
    return t


# ------------------------------------------------------------------------------------------------ les modeles
FACES = {"north": (0, 1, True), "south": (0, 1, False), "east": (2, 1, True), "west": (2, 1, False), "up": (0, 2, False), "down": (0, 2, False)}


class Modele:
    def __init__(self, nom):
        self.nom, self.cubes = nom, []

    def cube(self, nom, de, a, tex, axe=None, angle=0, origine=None, faces=None, etire=False):
        """`faces` : {face: (texture, uv) ou texture} ; sans lui, les six faces prennent `tex`, decoupee a la taille du cube."""
        assert all(-16 <= v <= 32 for v in (*de, *a)), (self.nom, nom, de, a)
        assert all(de[i] <= a[i] for i in range(3)), (self.nom, nom, de, a)
        assert angle in (-45, -22.5, 0, 22.5, 45), (self.nom, nom, angle)
        rot = [0, 0, 0]
        if axe:
            rot["xyz".index(axe)] = angle
        complet = {}
        for face, spec in (faces or {f: tex for f in FACES}).items():
            t, uv = spec if isinstance(spec, tuple) else (spec, None)
            if uv is None:
                iu, iv, miroir = FACES[face]
                lu, lv = min(16, a[iu] - de[iu]), min(16, a[iv] - de[iv])
                u = (16 - a[iu]) if miroir else de[iu]
                v = (16 - a[iv]) if iv == 1 else de[iv]
                u, v = min(max(u, 0), 16 - lu), min(max(v, 0), 16 - lv)
                uv = [u, v, u + lu, v + lv]
            complet[face] = (t, list(uv))
        self.cubes.append({"nom": nom, "de": list(de), "a": list(a), "faces": complet, "rot": rot, "etire": etire,
                           "orig": list(origine) if origine else [(de[i] + a[i]) / 2 for i in range(3)]})
        return self

    def plan_croise(self, tex, haut=16):
        """Deux plans en croix (comme une fleur de Minecraft)."""
        for nom, angle in (("croix_a", 45), ("croix_b", -45)):
            self.cube(nom, (0.8, 0, 8), (15.2, haut, 8), tex, "y", angle, (8, 8, 8),
                      faces={f: (tex, [0, 16 - haut, 16, 16]) for f in ("north", "south")}, etire=True)
        return self

    def donnees(self, tex):
        noms = []
        for c in self.cubes:
            for t, _ in c["faces"].values():
                if t not in noms:
                    noms.append(t)
        elements = []
        for i, c in enumerate(self.cubes):
            elements.append({"name": c["nom"], "box_uv": False, "rescale": c["etire"], "locked": False, "from": c["de"], "to": c["a"], "autouv": 0,
                             "color": i % 8, "origin": c["orig"], "rotation": c["rot"],
                             "faces": {f: {"uv": uv, "texture": noms.index(t)} for f, (t, uv) in c["faces"].items()}, "type": "cube",
                             "uuid": str(uuid.uuid5(GRAINE, f"{self.nom}/{i}/{c['nom']}"))})
        images = []
        for i, n in enumerate(noms):
            octets = tex[n]
            if not isinstance(octets, bytes):
                b = io.BytesIO()
                octets.save(b, "PNG")
                octets = b.getvalue()
            images.append({"path": "", "name": n + ".png", "folder": "block/souffles", "namespace": "donjon", "id": str(i), "width": 16, "height": 16,
                           "uv_width": 16, "uv_height": 16, "particle": i == 0, "render_mode": "emissive" if n.startswith("lum_") else "default",
                           "visible": True, "internal": True, "saved": True, "uuid": str(uuid.uuid5(GRAINE, f"{self.nom}/tex/{n}")),
                           "source": "data:image/png;base64," + base64.b64encode(octets).decode()})
        return {"meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False}, "name": self.nom, "parent": "",
                "ambientocclusion": True, "front_gui_light": False, "visible_box": [1, 1, 0], "resolution": {"width": 16, "height": 16},
                "elements": elements, "outliner": [e["uuid"] for e in elements], "textures": images}


def plein(nom, tex):
    return Modele(nom).cube("bloc", (0, 0, 0), (16, 16, 16), tex)


def colonne():
    cote, bout = "colonne_cote", "colonne_bout"
    return Modele("colonne_blonde").cube("fut", (2, 0, 2), (14, 16, 14), cote,
                                         faces={"north": cote, "south": cote, "east": cote, "west": cote, "up": bout, "down": bout})


def arc(cote):
    """Une moitie d'arc en ogive : la retombee d'un cote, la courbe qui monte vers l'autre."""
    m = Modele(f"arc_blond_{cote}")
    marches = [(0, 3, 0), (3, 5, 5), (5, 8, 8.5), (8, 11, 11), (11, 16, 13)]          # (x0, x1, dessous de la courbe)
    for i, (x0, x1, bas) in enumerate(marches):
        if cote == "droite":
            x0, x1 = 16 - x1, 16 - x0
        m.cube(f"claveau{i}", (x0, bas, 4), (x1, 16, 12), "pierre_blonde")
        m.cube(f"nervure{i}", (x0, bas, 3), (x1, min(16, bas + 1.5), 13), "colonne_cote")
    return m


def dalle():
    return Modele("margelle_blanche").cube("margelle", (0, 0, 0), (16, 8, 16), "pierre_blanche")


def garde_poteau():
    return (Modele("garde_corps_poteau").cube("montant", (7, 0, 7), (9, 14, 9), "main_courante")
            .cube("pomme", (6.5, 14, 6.5), (9.5, 16, 9.5), "main_courante"))


def garde_pan(nom="garde_corps_pan", jusqua=7):
    return (Modele(nom).cube("vitre", (7.5, 1.5, 0), (8.5, 14, jusqua), "verre_corps", faces={"east": "verre_corps", "west": "verre_corps"})
            .cube("socle", (7, 0, 0), (9, 1.5, jusqua), "main_courante").cube("lisse", (6.75, 14, 0), (9.25, 15.5, jusqua), "main_courante"))


def garde_objet():
    return garde_pan("garde_corps_objet", 16)


def parterre(couleur, version):
    """Une touffe : deux plans en croix et des corolles a plat a differentes hauteurs."""
    r = random.Random(f"{couleur}{version}")
    m = Modele(f"parterre_{couleur}_{version}").plan_croise(f"massif_{couleur}", 13 if version == "a" else 11)
    cases = [(0, 0), (8, 0), (0, 8), (8, 8)]
    places = [(0.5, 1), (8.5, 0.5), (4.5, 5.5), (0, 9.5), (9, 8.5), (5, 10.5)]
    for i, (x, z) in enumerate(places):
        h = r.choice([5, 6.5, 8, 9.5]) + (0 if version == "a" else -1.5) + i * 0.05
        u, v = cases[(i + (version == "b")) % 4]
        m.cube(f"corolle{i}", (x, h, z), (x + 5.5, h, z + 5.5), f"corolles_{couleur}",
               faces={f: (f"corolles_{couleur}", [u, v, u + 8, v + 8]) for f in ("up", "down")})
        m.cube(f"tige{i}", (x + 2.75, 0, z + 2.75), (x + 2.75, h, z + 2.75), f"massif_{couleur}", faces={})
    m.cubes = [c for c in m.cubes if c["faces"]]
    return m


def pendant(nom, tex):
    return Modele(nom).plan_croise(tex, 16)


def manche_a_air(force):
    m = Modele(f"manche_a_air_{force}")
    m.cube("pied", (5, 0, 5), (11, 1.5, 11), "pierre_blanche").cube("mat", (7.2, 1.5, 7.2), (8.8, 22, 8.8), "fer")
    m.cube("cerceau", (8.8, 15.5, 5), (9.8, 22.5, 11), "bronze")
    couleurs = ["toile_corail", "toile_blanche", "toile_corail", "toile_blanche"]
    if force == "molle":
        for k, c in enumerate(couleurs):
            r = 3 - k * 0.5
            m.cube(f"pan{k}", (10 - r * 0.4, 15.5 - 4 * (k + 1), 8 - r), (10 + r * 0.9, 15.5 - 4 * k, 8 + r), c)
        m.cube("col", (9.2, 15.5, 5), (13, 21.5, 11), "toile_corail")
    else:
        angle = 0 if force == "tendue" else -22.5
        for k, c in enumerate(couleurs):
            r = 3.2 - k * 0.55
            m.cube(f"pan{k}", (9.8 + k * 5.4, 19 - r, 8 - r), (9.8 + (k + 1) * 5.4, 19 + r, 8 + r), c, "z", angle, (9.3, 19, 8))
    return m


def miroir_x(m, nom):
    r = Modele(nom)
    for c in m.cubes:
        faces = {{"east": "west", "west": "east"}.get(f, f): v for f, v in c["faces"].items()}
        r.cubes.append(dict(c, de=[16 - c["a"][0], c["de"][1], c["de"][2]], a=[16 - c["de"][0], c["a"][1], c["a"][2]], faces=faces,
                            rot=[c["rot"][0], -c["rot"][1], -c["rot"][2]], orig=[16 - c["orig"][0], c["orig"][1], c["orig"][2]]))
    return r


def levier_girouette(cote):
    m = Modele(f"levier_girouette_{cote}")
    m.cube("socle", (2, 0, 2), (14, 2, 14), "pierre_blanche").cube("platine", (4, 2, 4), (12, 3, 12), "vertdegris")
    m.cube("mat", (7, 3, 7), (9, 8, 9), "fer").cube("pivot", (6, 8, 6), (10, 10.5, 10), "bronze")
    m.cube("manche", (7.25, 10, 7.25), (8.75, 19, 8.75), "bois", "z", 45, (8, 9.5, 8))
    m.cube("pommeau", (6.5, 18, 6.5), (9.5, 21, 9.5), "toile_corail", "z", 45, (8, 9.5, 8))
    m.cube("fleche", (-1, 8.8, 5), (18, 9.8, 6), "cuivre")
    m.cube("pointe_h", (13.8, 8.8, 4.9), (18.2, 10, 6.1), "cuivre", "z", -45, (18, 9.3, 5.5))
    m.cube("pointe_b", (13.8, 8.6, 4.95), (18.2, 9.8, 6.05), "cuivre", "z", 45, (18, 9.3, 5.5))
    m.cube("empennage", (-3, 6.8, 5.2), (1.5, 11.8, 5.8), "toile_blanche")
    return m if cote == "gauche" else miroir_x(m, f"levier_girouette_{cote}")


def bouton_carillon(etat):
    m = Modele(f"bouton_carillon_{etat}")
    bas = 1.6 if etat == "enfonce" else 0
    m.cube("dalle_a", (2, 0, 4), (14, 2, 12), "pierre_blanche").cube("dalle_b", (4, 0, 2), (12, 2, 14), "pierre_blanche")
    m.cube("collier", (4.5, 2, 4.5), (11.5, 3, 11.5), "lum_coeur" if etat == "enfonce" else "fer")
    metal = "vertdegris" if etat == "rappel" else "bronze"
    m.cube("jupe", (4, 4 - bas, 4), (12, 5.5 - bas, 12), metal).cube("cloche", (5, 5.5 - bas, 5), (11, 9 - bas, 11), metal)
    m.cube("calotte", (6, 9 - bas, 6), (10, 10.5 - bas, 10), metal).cube("anse", (7, 10.5 - bas, 7), (9, 12.5 - bas, 9), "fer")
    m.cube("tige", (7, 2.5, 7), (9, 4.5 - bas, 9), "fer")
    if etat == "rappel":
        m.cube("ruban", (4.8, 6.2, 4.8), (11.2, 7.4, 11.2), "toile_bleue").cube("pan", (7, 1, 3.4), (9, 7, 3.9), "toile_bleue")
    return m


def roue_aubes(etat):
    """`arret`, puis `a` et `b` : les deux images de la rotation. L'axe est a 18 pixels du sol, la roue deborde du bloc."""
    m = Modele(f"roue_aubes_{etat}")
    centre = (8, 18, 8)
    m.cube("socle", (-2, 0, 12), (18, 2, 16), "pierre_blanche").cube("chevalet", (5.5, 2, 13), (10.5, 19, 16), "bois")
    m.cube("essieu", (6.5, 16.5, 3), (9.5, 19.5, 14), "fer").cube("moyeu", (5, 15, 4), (11, 21, 11), "bronze")
    bouts = "cuivre" if etat == "arret" else "lum_vent"
    for angle, jeu in zip((22.5, -22.5) if etat == "a" else (0, 45), "xy"):
        for nom, de, a in (("rayon_h", (7.2, 21, 6), (8.8, 30, 8)), ("rayon_b", (7.2, 6, 6), (8.8, 15, 8)),
                           ("rayon_g", (-4, 17.2, 6), (5, 18.8, 8)), ("rayon_d", (11, 17.2, 6), (20, 18.8, 8))):
            m.cube(f"{nom}{jeu}", de, a, "bois", "z", angle, centre)
        for nom, de, a in (("aube_h", (4.5, 29, 3.5), (11.5, 31.5, 10.5)), ("aube_b", (4.5, 4.5, 3.5), (11.5, 7, 10.5)),
                           ("aube_g", (-5.5, 14.5, 3.5), (-3, 21.5, 10.5)), ("aube_d", (19, 14.5, 3.5), (21.5, 21.5, 10.5))):
            m.cube(f"{nom}{jeu}", de, a, bouts, "z", angle, centre)
    return m


def soufflet(etat):
    """Le grand soufflet : la geometrie du dossier, agrandie d'une fois et demie."""
    m = Modele(f"soufflet_{etat}")

    def cube(nom, de, a, tex):
        grand = lambda p: tuple(round(c + (p[i] - c) * 1.55, 2) for i, c in enumerate((8, 0, 8)))
        m.cube(nom, grand(de), grand(a), tex)

    plis = 6 if etat == "gonfle" else 2
    cube("semelle", (0, 0, 1), (16, 2, 15), "bois")
    for k in range(plis):
        r = 1 if k % 2 == 0 else 2.6
        cube(f"pli{k}", (r, 2 + 2 * k, r + 1), (16 - r, 4 + 2 * k, 15 - r), "cuir")
    y = 2 + 2 * plis
    cube("plateau", (0, y, 1), (16, y + 2, 15), "bois")
    cube("fer_a", (0, y + 2, 4), (16, y + 2.6, 5.5), "fer")
    cube("fer_b", (0, y + 2, 10.5), (16, y + 2.6, 12), "fer")
    cube("poignee_g", (5, y + 2, 7), (6, y + 5, 9), "bronze")
    cube("poignee_d", (10, y + 2, 7), (11, y + 5, 9), "bronze")
    cube("poignee", (5, y + 5, 7), (11, y + 6.2, 9), "bronze")
    cube("buse", (6, 1.5, -5), (10, 5, 2), "cuivre")
    cube("bague", (5.4, 1, -6), (10.6, 5.5, -5), "bronze")
    return m


def tuyau_orgue(etat):
    m = Modele(f"tuyau_orgue_{etat}")
    m.cube("sommier", (1, 0, 3), (15, 3, 13), "pierre_blanche").cube("rampe", (1.5, 3, 4), (14.5, 4.2, 12), "bois")
    for k, (x, z, haut, tex) in enumerate(((2, 5, 24, "cuivre"), (6.4, 6.4, 29, "vertdegris"), (11, 5.5, 18, "cuivre"))):
        m.cube(f"tube{k}", (x, 4, z), (x + 3.4, haut, z + 3.4), tex)
        m.cube(f"bouche{k}", (x + 0.6, 7, z - 0.2), (x + 2.8, 8.4, z), "ombre").cube(f"levre{k}", (x + 0.2, 8.4, z - 0.5), (x + 3.2, 9.2, z), "bronze")
        m.cube(f"bague{k}", (x - 0.3, haut - 1.6, z - 0.3), (x + 3.7, haut - 0.4, z + 3.7), "bronze")
        m.cube(f"trou{k}", (x + 0.8, haut - 0.1, z + 0.8), (x + 2.6, haut, z + 2.6), "ombre")
        if etat == "sonne":
            m.cube(f"lueur_souffle{k}", (x + 1.1, haut, z + 1.1), (x + 2.3, haut + 3, z + 2.3), "lum_vent")
    return m


def anneau_traction(etat):
    """Geometrie du dossier : un anneau d'email bleu au bout d'une chaine scellee au mur (au sud du bloc) ; tire, il est sorti vers l'avant."""
    m = Modele(f"anneau_traction_{etat}")
    z = 0.5 if etat == "tire" else 7
    m.cube("scellement", (1, 1, 13), (15, 15, 16), "pierre_blanche").cube("bride", (4, 4, 11.5), (12, 12, 13), "vertdegris")
    n, p = 0, z + 1.5
    while p < 11.5:                                                    # la chaine : maillons croises
        q = min(p + 2, 11.5)
        m.cube(f"maillon{n}", (7, 7.5, p) if n % 2 else (7.5, 7, p), (9, 8.5, q) if n % 2 else (8.5, 9, q), "fer")
        p, n = q, n + 1
    m.cube("haut", (4.5, 7, z), (11.5, 9.5, z + 1.5), "email_bleu").cube("bas", (4.5, -3, z), (11.5, -0.5, z + 1.5), "email_bleu")
    m.cube("gauche", (1.5, 0, z), (4, 6.5, z + 1.5), "email_bleu").cube("droite", (12, 0, z), (14.5, 6.5, z + 1.5), "email_bleu")
    for k, (x, y) in enumerate([(2.2, 5.4), (10.8, 5.4), (2.2, -2.2), (10.8, -2.2)]):
        m.cube(f"coin{k}", (x, y, z + 0.05), (x + 3, y + 3.2, z + 1.45), "bronze")
    m.cube("manchon", (6.5, 6.5, z - 0.1), (9.5, 10, z + 1.6), "bronze")
    return m


def deflecteur():
    """Un panneau de cuivre sur pivot ; la fleche lumineuse montre le sens qu'il donne au souffle (vers +x : le blockstate la tourne)."""
    m = Modele("deflecteur")
    ang, o = 45, (8, 10, 8)
    m.cube("socle", (3, 0, 3), (13, 2, 13), "pierre_blanche").cube("couronne", (5, 2, 5), (11, 3, 11), "bronze").cube("pivot", (7, 3, 7), (9, 5, 9), "fer")
    m.cube("panneau", (0, 5, 7.2), (16, 16, 8.8), "cuivre", "y", ang, o)
    m.cube("liston_h", (-0.5, 16, 7), (16.5, 17.4, 9), "bronze", "y", ang, o).cube("liston_b", (-0.5, 4, 7), (16.5, 5.4, 9), "bronze", "y", ang, o)
    m.cube("nervure_a", (3, 5, 6.7), (4.2, 16, 9.3), "fer", "y", ang, o).cube("nervure_b", (11.8, 5, 6.7), (13, 16, 9.3), "fer", "y", ang, o)
    m.cube("axe_fleche", (7.4, 17.4, 7.4), (8.6, 19, 8.6), "fer").cube("fleche", (1, 19, 7.2), (16, 20.2, 8.8), "lum_vent")
    m.cube("barbe_a", (10, 19.05, 7.2), (16, 20.15, 8.8), "lum_vent", "y", 45, (16, 19.6, 8))
    m.cube("barbe_b", (10, 19.1, 7.2), (16, 20.1, 8.8), "lum_vent", "y", -45, (16, 19.6, 8))
    return m


# Le moulinet de la chambre des rotors (Luca, 12/12, d'apres la photo d'un moulinet d'enfant) : huit petales aux couleurs de l'arc-en-ciel,
# chacun rabattu au bout, sur un baton de bois. Le bloc ne porte que le baton et la tete d'epingle ; l'helice est un modele a part que
# RotorVentRendu fait tourner autour du moyeu (en pixels du modele nord : l'helice regarde le nord, z = 0).
MOYEU = (8, 15, 6.5)
PETALES = ("petale_rouge", "petale_orange", "petale_jaune", "petale_vert", "petale_ciel", "petale_bleu", "petale_violet", "petale_magenta")


def _petales(m):
    """Petale k a 45 k degres (de +x vers +y) ; les petales impairs sont dessines a 45 k - 45 puis tournes de 45 degres autour du moyeu
    (Minecraft ne tourne un element que de 0, 22,5 ou 45 degres)."""
    ox, oy, oz = MOYEU
    for k, tex in enumerate(PETALES):
        base = 45 * k - (45 if k % 2 else 0)
        ux, uy = round(math.cos(math.radians(base))), round(math.sin(math.radians(base)))
        vx, vy = -uy, ux

        def boite(r0, r1, p0, p1):
            xs = [ox + r * ux + q * vx for r in (r0, r1) for q in (p0, p1)]
            ys = [oy + r * uy + q * vy for r in (r0, r1) for q in (p0, p1)]
            return (min(xs), min(ys)), (max(xs), max(ys))

        angle = 45 if k % 2 else 0
        (x0, y0), (x1, y1) = boite(1, 7, -1.75, 1.75)
        m.cube(f"petale{k}_corps", (x0, y0, oz - 0.5), (x1, y1, oz), tex, "z", angle, MOYEU)
        (x0, y0), (x1, y1) = boite(4.5, 10, 0.75, 3.75)                                    # le bout rabattu, un peu en avant
        m.cube(f"petale{k}_bout", (x0, y0, oz - 0.9), (x1, y1, oz - 0.4), tex, "z", angle, MOYEU)
    return m


def _baton(m, tete):
    m.cube("pied", (4.5, 0, 4.5), (11.5, 1.5, 11.5), "pierre_blanche")
    m.cube("baton", (7.25, 1.5, MOYEU[2]), (8.75, 16, MOYEU[2] + 1.5), "bois")
    m.cube("tete", (7, MOYEU[1] - 1, MOYEU[2] - 2), (9, MOYEU[1] + 1, MOYEU[2] - 0.9), tete)
    return m


def rotor_vent(etat):
    """Le bloc : le baton et la tete d'epingle, allumee quand le souffle le fait tourner (`marche`)."""
    return _baton(Modele(f"rotor_vent_{etat}"), "lum_vent" if etat == "marche" else "bois")


def rotor_vent_helice():
    return _petales(Modele("rotor_vent_helice"))


def rotor_vent_entier():
    """Le moulinet entier, pour l'objet en main."""
    return _petales(_baton(Modele("rotor_vent"), "bois"))


def nid(version):
    """Le nid de brindilles : un cube plein et des bouts de branches qui en depassent de 1 a 3 px. `a` et `b` n'ont pas les memes branches
    (tirees une fois, a la generation) ; le jeu prend l'une des deux au hasard et la tourne. La collision et le contour restent ceux d'un cube."""
    r = random.Random(f"nid{version}")
    m = Modele(f"nid_brindilles_{version}").cube("coeur", (0, 0, 0), (16, 16, 16), "nid_brindilles")
    for i in range(7 if version == "a" else 9):
        lieu, long = ("up", "east", "west", "north", "south")[i % 5], r.choice((1.5, 2, 2.5, 3))
        u, v = r.randint(1, 14), r.randint(2, 13)
        de, a = {"up": ((u, 15, v), (u + 1, 16 + long, v + 1)), "east": ((15, v, u), (16 + long, v + 1, u + 1)),
                 "west": ((-long, v, u), (1, v + 1, u + 1)), "north": ((u, v, -long), (u + 1, v + 1, 1)),
                 "south": ((u, v, 15), (u + 1, v + 1, 16 + long))}[lieu]
        if lieu == "up" and r.random() < 0.5:                                                    # une branche penchee, plantee dans le dessus
            m.cube(f"branche{i}", de, a, "nid_branche", r.choice("xz"), r.choice((-22.5, 22.5)), (u + 0.5, 15, v + 0.5))
        else:
            m.cube(f"branche{i}", de, a, "nid_branche")
    return m


def modeles():
    liste = [plein("pierre_blonde", "pierre_blonde"), plein("enduit_ciel", "enduit_ciel"), plein("carreaux_bassin", "carreaux_bassin"),
             plein("dalle_lumineuse", "lum_dalle"), plein("plafond_lames", "plafond_lames"), plein("nuage", "nuage"), plein("coeur_bleu", "lum_coeur"),
             colonne(), arc("gauche"), arc("droite"), dalle(), garde_poteau(), garde_pan(), garde_objet(),
             *[parterre(c, v) for c in PARTERRES for v in "ab"],
             pendant("cerisier_grappe", "cerisier"), pendant("lierre_rideau", "lierre"), pendant("racines_pendantes", "racines"),
             *[manche_a_air(f) for f in ("molle", "demi", "tendue")], levier_girouette("gauche"), levier_girouette("droite"),
             *[bouton_carillon(e) for e in ("repos", "enfonce", "rappel")], *[roue_aubes(e) for e in ("arret", "a", "b")],
             soufflet("gonfle"), soufflet("comprime"), tuyau_orgue("muet"), tuyau_orgue("sonne"),
             anneau_traction("repos"), anneau_traction("tire"), deflecteur(), *[rotor_vent(e) for e in ("arret", "marche")], rotor_vent_helice(), rotor_vent_entier(),
             nid("a"), nid("b")]
    return {m.nom: m for m in liste}


def main():
    refaire = "--refaire" in sys.argv[1:]
    MODELES.mkdir(parents=True, exist_ok=True)
    tex = textures()
    ecrits = gardes = 0
    for nom, m in modeles().items():
        chemin = MODELES / f"{nom}.bbmodel"
        if chemin.exists() and not refaire:
            gardes += 1
            continue
        chemin.write_text(json.dumps(m.donnees(tex), indent=1), encoding="utf-8")
        ecrits += 1
    print(f"{ecrits} modele(s) ecrit(s), {gardes} garde(s) tel(s) quel(s) dans {MODELES}")


if __name__ == "__main__":
    main()
