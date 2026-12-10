# [claude-build] Roc des Souffles : ecrit atelier/modeles/roc/roc.bbmodel (le boss decoupe en os pour Blockbench, avec ses animations
# de depart) et sa texture assets/donjon/textures/entity/roc.png, peinte ici. Allure A « trois pennes », choisie par Luca le 5/12 :
# atelier/docs/souffles_roc_conception.md.
# Echelle : 1 unite = 1/8 de bloc (dessine a demi-taille, RocRendu le rend x 2) : 18 blocs d'envergure = 144 unites, 10 de long = 80.
# Repere de Blockbench : y vers le haut, les pieds en 0, l'avant du Roc vers -z, sa gauche vers -x.
# Une fois que Luca a retouche le fichier dans Blockbench, c'est lui la source : ne plus relancer ce script (il l'ecraserait).
#   test-local/venv/Scripts/python.exe atelier/scripts/roc_vers_bbmodel.py
# Ensuite : atelier/scripts/bbmodel_vers_java.py atelier/modeles/roc/roc.bbmodel <dossier java> --nom Roc
import base64
import io
import json
import uuid
from pathlib import Path

from PIL import Image

RACINE = Path(__file__).resolve().parents[2]
SORTIE = RACINE / "atelier/modeles/roc/roc.bbmodel"
TEXTURE = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/textures/entity/roc.png"
TAILLE = 256
GRAINE = uuid.UUID("7c1d5e2a-3b84-4f19-a6d2-5e0c00000000")

# ------------------------------------------------------------------------------------------------ la palette de l'allure A
ARDOISE, ARDOISE_SOMBRE, TETE = "#5b6b80", "#46546a", "#6c7c92"
VENTRE, VENTRE_RAYE, DESSOUS_AILE = "#9aa8b8", "#8796a8", "#7d8b9d"
COUV, SECOND, SECOND2 = "#56667c", "#3b4658", "#333d4e"
BORD, BORD_GRIS = "#e9eef3", "#d3dbe4"
PENNES = {"azur": "#5ab4ea", "cuivre": "#d9813e", "orage": "#8f5bc9"}
OR, OR_OMBRE, OR_SOMBRE = "#e8b93a", "#c99a2e", "#9a7420"
CYAN = "#7ff3ff"

# os : nom -> (parent, pivot en unites)
OS = {
    "corps": (None, (0, 12, 0)),
    "cou": ("corps", (0, 15, -13)),
    "tete": ("cou", (0, 17, -21)),
    "bec": ("tete", (0, 17, -31)),
    "crete": ("tete", (0, 23.5, -27)),
    "queue": ("corps", (0, 12, 18)),
    "patte_g": ("corps", (-4, 6, 2)),
    "patte_d": ("corps", (4, 6, 2)),
}
COTES = (("g", -1), ("d", 1))                 # sa gauche vers -x
for _c, _s in COTES:
    OS[f"aile_{_c}_bras"] = ("corps", (8 * _s, 13.5, -2))
    OS[f"aile_{_c}_avant"] = (f"aile_{_c}_bras", (28 * _s, 13.5, -2))
    OS[f"aile_{_c}_main"] = (f"aile_{_c}_avant", (46 * _s, 13.5, -2))

# les six grandes plumes de chaque main, d'avant en arriere (dossier : deux azur, deux cuivre, deux orage)
REMIGES = ["azur", "azur", "cuivre", "cuivre", "orage", "orage"]
LONGUEURS_REMIGES = (20, 21, 22, 21, 19, 17)


def cote_x(a, b, s):
    """De a a b unites du milieu, du cote s (-1 : sa gauche)."""
    return tuple(sorted((a * s, b * s)))


class Modele:
    def __init__(self):
        self.cubes = {nom: [] for nom in OS}

    def cube(self, os, nom, style, x, y, z, rot=(0, 0, 0), origine=None):
        de, a = [x[0], y[0], z[0]], [x[1], y[1], z[1]]
        tailles = [a[i] - de[i] for i in range(3)]
        assert all(t >= 1 and abs(t - round(t)) < 1e-9 for t in tailles), (os, nom, tailles)       # box UV : tailles entieres
        self.cubes[os].append({"name": nom, "style": style, "from": de, "to": a, "rotation": list(rot),
                               "origin": list(origine) if origine else [(de[i] + a[i]) / 2 for i in range(3)]})


def geometrie():
    m = Modele()
    m.cube("corps", "dos", "dos", (-9, 9), (6, 19), (-12, 18))
    m.cube("corps", "poitrine", "poitrine", (-10, 10), (4, 17), (-16, 2))
    m.cube("corps", "croupion", "croupion", (-7, 7), (8, 17), (18, 24))
    m.cube("cou", "cou", "cou", (-6.5, 6.5), (10, 21), (-22, -11))
    m.cube("tete", "crane", "tete", (-6, 6), (12, 23), (-31, -20))
    m.cube("tete", "sourcil", "sourcil", (-6.5, 6.5), (21, 24), (-31.5, -26.5))
    m.cube("tete", "lueur_oeil_g", "oeil_g", (-7, -6), (17, 20), (-30, -27))
    m.cube("tete", "lueur_oeil_d", "oeil_d", (6, 7), (17, 20), (-30, -27))
    m.cube("bec", "bec", "bec", (-3, 3), (14, 20), (-35, -30))
    m.cube("bec", "bec_pointe", "bec", (-2, 2), (13, 18), (-37, -35))
    m.cube("bec", "crochet", "crochet", (-1.5, 1.5), (10, 15), (-39, -37))
    m.cube("bec", "machoire", "machoire", (-2.5, 2.5), (12, 14), (-34, -30))

    # la crete : trois longues plumes couchees vers l'arriere (cuivre a sa gauche, azur au milieu, orage a sa droite)
    for penne, x0, rx, ry, longueur, haut in (("cuivre", -3, -18, -12, 14, 23.5), ("azur", -1, -24, 0, 16, 24),
                                               ("orage", 1, -18, 12, 14, 23.5)):
        m.cube("crete", "plume", f"crete_{penne}", (x0, x0 + 2), (haut - 1, haut), (-27, -27 + longueur),
               rot=(rx, ry, 0), origine=(x0 + 1, haut - 0.5, -27))

    for c, s in COTES:
        bras, avant, main = (f"aile_{c}_{p}" for p in ("bras", "avant", "main"))
        m.cube(bras, "aile", f"membrane_{c}", cote_x(8, 28, s), (12, 15), (-6, 14))
        m.cube(bras, "bord", "bord", cote_x(8, 28, s), (11.5, 15.5), (-9, -6))
        for k in range(3):
            m.cube(bras, "secondaire", "secondaire", cote_x(10 + 6 * k, 14 + 6 * k, s), (12.5, 14.5), (14, 17))
        m.cube(avant, "aile", f"membrane_{c}", cote_x(28, 46, s), (12, 15), (-5, 13))
        m.cube(avant, "bord", "bord", cote_x(28, 46, s), (11.5, 15.5), (-8, -5))
        for k in range(3):
            m.cube(avant, "secondaire", "secondaire", cote_x(29 + 6 * k, 33 + 6 * k, s), (12.5, 14.5), (13, 16))
        m.cube(main, "paume", "paume", cote_x(46, 56, s), (12.5, 14.5), (-4, 10))
        m.cube(main, "bord", "bord", cote_x(46, 56, s), (12, 15), (-7, -4))
        # les remiges partent de la paume en eventail vers l'arriere ; chacune un peu plus bas que celle de devant (pas de faces confondues)
        for n, penne in enumerate(REMIGES):
            zc, longueur, haut, angle = -5.5 + 2.6 * n, LONGUEURS_REMIGES[n], 14 - 0.4 * n, 4 + 9.5 * n
            m.cube(main, "remige", f"remige_{penne}_{c}", cote_x(52, 52 + longueur, s), (haut - 1, haut), (zc - 1.5, zc + 1.5),
                   rot=(0, -s * angle, 0), origine=(52 * s, haut - 0.5, zc))

    # la queue : sept plumes en eventail, le bout blanc ; celles du bord un peu plus bas
    for n in range(7):
        longueur, haut, angle = 23 - abs(n - 3), 13.5 - 0.5 * abs(n - 3), -27 + 9 * n
        for nom, style, z in (("rectrice", "queue", (18, 18 + longueur - 4)), ("rectrice_bout", "queue_bout", (18 + longueur - 4, 18 + longueur))):
            m.cube("queue", nom, style, (-2, 2), (haut - 1, haut), z, rot=(0, angle, 0), origine=(0, haut - 0.5, 18))

    for c, s in COTES:
        p = f"patte_{c}"
        m.cube(p, "cuisse", "cuisse", cote_x(2, 6, s), (3, 8), (0, 4))
        m.cube(p, "tarse", "or", cote_x(3, 5, s), (1, 3), (1, 3))
        m.cube(p, "serres", "or", cote_x(2, 6, s), (0, 1), (-2, 4))
        m.cube(p, "griffes", "crochet", cote_x(2, 6, s), (0, 1), (-3, -2))
    return m


# ------------------------------------------------------------------------------------------------ la texture
def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def melange(a, b, f):
    a, b = rgb(a), rgb(b)
    return "#" + "".join(f"{round(a[i] + (b[i] - a[i]) * f):02x}" for i in range(3))


def tailles(c):
    return tuple(round(c["to"][i] - c["from"][i]) for i in range(3))


def couleur(style, face, nx, ny, nz, t):
    """La couleur d'un point de la face d'un cube ; nx, ny, nz dans [0, 1] le long de ses aretes (repere de Blockbench : nz = 0 devant)."""
    w, h, d = t
    px, py, pz = nx * w, ny * h, nz * d
    ecaille = (int(pz) + 2 * ((int(px) // 3) % 2)) % 4 == 0                 # le bord des plumes du dos, en quinconce
    raye = int(pz) % 3 == 0
    if style in ("dos", "poitrine", "croupion", "cou", "tete"):
        clair = {"dos": 0.4, "poitrine": 0.45, "croupion": 0.4, "cou": 0.4, "tete": 0.25}[style]
        if face == "north" and style in ("poitrine", "cou"):
            clair = 0.7                                                     # la poitrine et la gorge claires
        if face == "down" or (face != "up" and ny < clair):
            return VENTRE_RAYE if raye else VENTRE
        if style in ("cou", "tete"):
            return melange(TETE, ARDOISE, 0.4) if ecaille and style == "cou" else TETE
        base = ARDOISE_SOMBRE if style == "croupion" or (style == "dos" and nz > 0.6) else ARDOISE
        return (SECOND if base == ARDOISE_SOMBRE else ARDOISE_SOMBRE) if ecaille else base
    if style == "sourcil":
        return ARDOISE_SOMBRE
    if style.startswith("oeil"):
        return CYAN
    if style == "bec":
        return OR_OMBRE if face != "up" and ny < 0.2 else OR
    if style == "machoire":
        return OR_OMBRE
    if style == "crochet":
        return OR_SOMBRE
    if style == "or":
        return OR
    if style.startswith("crete_"):
        p = PENNES[style[6:]]
        return {"up": p, "down": melange(p, "#000000", 0.25)}.get(face, melange(p, "#000000", 0.12))
    if style.startswith("membrane_"):
        devant = nz < 0.45                                                  # les couvertures, derriere le bord blanc
        if face == "up":
            return (ARDOISE_SOMBRE if ecaille else COUV) if devant else (SECOND if (int(px) // 3) % 2 else SECOND2)
        if face == "down":
            return DESSOUS_AILE if devant else SECOND
        return SECOND
    if style == "bord":
        return BORD_GRIS if (int(px) * 7 + int(py) * 3 + int(pz) * 5) % 9 == 0 else BORD
    if style == "secondaire":
        return SECOND2
    if style == "paume":
        return COUV if face == "up" else SECOND
    if style.startswith("remige_"):
        _, penne, c = style.split("_")
        p = PENNES[penne]
        long_ = 1 - nx if c == "g" else nx                                  # 0 a la base (cote du corps), 1 au bout
        if long_ < 0.18:
            return melange(p, SECOND, 0.55)
        if long_ > 0.93:
            return melange(p, "#000000", 0.2)
        return melange(p, "#000000", 0.08) if face == "up" and abs(nz - 0.5) < 0.2 else p     # la tige
    if style == "queue":
        return ARDOISE if face == "up" and 0.3 < nx < 0.7 else ARDOISE_SOMBRE
    if style == "queue_bout":
        return BORD
    if style == "cuisse":
        return VENTRE_RAYE if int(py) % 2 == 0 else VENTRE
    raise ValueError(style)


def faces_texture(u, v, w, h, d):
    """Les six faces d'un cube en box UV, comme Minecraft les lit (ModelPart.Cube) :
    {face: (u0, v0, colonnes, lignes, f(colonne, ligne) -> (nx, ny, nz))}, nx/ny/nz dans le repere de Blockbench."""
    return {
        "up": (u + d, v, w, d, lambda c, r: (1 - (c + .5) / w, 1, 1 - (r + .5) / d)),
        "down": (u + d + w, v, w, d, lambda c, r: (1 - (c + .5) / w, 0, 1 - (r + .5) / d)),
        "east": (u, v + d, d, h, lambda c, r: (1, 1 - (r + .5) / h, 1 - (c + .5) / d)),
        "north": (u + d, v + d, w, h, lambda c, r: (1 - (c + .5) / w, 1 - (r + .5) / h, 0)),
        "west": (u + d + w, v + d, d, h, lambda c, r: (0, 1 - (r + .5) / h, (c + .5) / d)),
        "south": (u + 2 * d + w, v + d, w, h, lambda c, r: ((c + .5) / w, 1 - (r + .5) / h, 1)),
    }


def disposer(m):
    """Range les zones de box UV dans la texture : {(style, w, h, d): (u, v)}. Deux cubes de meme style et de memes tailles partagent leur zone."""
    zones = {}
    for cubes in m.cubes.values():
        for c in cubes:
            w, h, d = tailles(c)
            zones.setdefault((c["style"],) + tailles(c), (2 * (w + d), d + h))
    places, x, y, ligne = {}, 0, 0, 0
    for cle in sorted(zones, key=lambda k: (-zones[k][1], -zones[k][0], k)):
        largeur, hauteur = zones[cle]
        if x + largeur > TAILLE:
            x, y, ligne = 0, y + ligne, 0
        places[cle] = (x, y)
        x += largeur
        ligne = max(ligne, hauteur)
    assert y + ligne <= TAILLE, f"texture trop petite : {y + ligne} lignes"
    return places


def peindre(m, places):
    img = Image.new("RGBA", (TAILLE, TAILLE), (0, 0, 0, 0))
    for (style, w, h, d), (u, v) in places.items():
        for face, (u0, v0, colonnes, lignes, n) in faces_texture(u, v, w, h, d).items():
            for c in range(colonnes):
                for r in range(lignes):
                    col = rgb(couleur(style, face, *n(c, r), (w, h, d)))
                    bruit = ((u0 + c) * 73 + (v0 + r) * 151) % 7 - 3              # un grain discret, toujours le meme
                    img.putpixel((u0 + c, v0 + r), tuple(max(0, min(255, k + bruit)) for k in col) + (255,))
    return img


# ------------------------------------------------------------------------------------------------ le fichier Blockbench
def faces_box_uv(zone, de, a):
    """Faces en « box UV » (disposition de Blockbench et des modeles d'entite de Minecraft)."""
    u, v = zone
    w, h, d = (a[i] - de[i] for i in range(3))
    return {
        "north": {"uv": [u + d, v + d, u + d + w, v + d + h], "texture": 0},
        "east": {"uv": [u, v + d, u + d, v + d + h], "texture": 0},
        "south": {"uv": [u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h], "texture": 0},
        "west": {"uv": [u + d + w, v + d, u + 2 * d + w, v + d + h], "texture": 0},
        "up": {"uv": [u + d + w, v + d, u + d, v], "texture": 0},
        "down": {"uv": [u + d + 2 * w, v, u + d + w, v + d], "texture": 0},
    }


def ident(*parties):
    return str(uuid.uuid5(GRAINE, "/".join(str(p) for p in parties)))


def construire(m, places, png, animations):
    elements = []
    enfants = {nom: [] for nom in OS}
    for os, cubes in m.cubes.items():
        for n, c in enumerate(cubes):
            zone = places[(c["style"],) + tailles(c)]
            e = {
                "name": c["name"], "box_uv": True, "rescale": False, "locked": False, "render_order": "default",
                "allow_mirror_modeling": True, "from": c["from"], "to": c["to"], "autouv": 0, "color": n % 8,
                "origin": c["origin"], "rotation": c["rotation"], "uv_offset": list(zone),
                "faces": faces_box_uv(zone, c["from"], c["to"]), "type": "cube", "uuid": ident(os, n, c["name"]),
            }
            elements.append(e)
            enfants[os].append(e["uuid"])

    def groupe(nom):
        return {"name": nom, "origin": list(OS[nom][1]), "color": 0, "uuid": ident("os", nom), "export": True,
                "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True, "autouv": 0,
                "children": enfants[nom] + [groupe(f) for f, (p, _) in OS.items() if p == nom]}

    return {
        "meta": {"format_version": "4.10", "model_format": "modded_entity", "box_uv": True},
        "name": "roc", "model_identifier": "roc", "modded_entity_entity_class": "Roc",
        "modded_entity_version": "Mojang", "modded_entity_flip_y": True,
        "visible_box": [18, 4, 0], "variable_placeholders": "", "variable_placeholder_buttons": [],
        "timeline_setups": [], "unhandled_root_fields": {},
        "resolution": {"width": TAILLE, "height": TAILLE},
        "elements": elements,
        "outliner": [groupe("corps")],
        "textures": [{
            "path": "", "name": "roc.png", "folder": "entity", "namespace": "donjon", "id": "0",
            "width": TAILLE, "height": TAILLE, "uv_width": TAILLE, "uv_height": TAILLE, "particle": False, "use_as_default": True,
            "layers_enabled": False, "render_mode": "default", "render_sides": "auto", "frame_time": 1,
            "frame_order_type": "loop", "frame_order": "", "frame_interpolate": False, "visible": True,
            "internal": True, "saved": True, "uuid": ident("texture"), "relative_path": "",
            "source": "data:image/png;base64," + base64.b64encode(png).decode(),
        }],
        "animations": animations,
    }


# ------------------------------------------------ animations de depart (a retoucher dans Blockbench, onglet Animer)
# Rotations en degres dans le repere de Blockbench. Pour une aile, aile(cote, ...) traduit trois gestes en rotation :
#   leve > 0 leve le bout de l'aile ; rabat > 0 la ramene vers l'arriere ; roule > 0 releve son bord d'attaque (le bord blanc).
# corps : x > 0 releve le bec ; patte : x < 0 replie les serres vers l'arriere, x > 0 les tend vers l'avant.
Z = (0, 0, 0)


def aile(cote, leve=0, rabat=0, roule=0):
    s = -1 if cote == "g" else 1
    return (roule, -s * rabat, s * leve)


def ailes(segment, images, positions=None):
    """Les images d'un segment des deux ailes : images = [(t, {leve, rabat, roule})] ; positions = [(t, (x, y, z))] donnees pour
    l'aile gauche, dans le repere de l'os parent (l'aile droite en est le reflet : x change de signe)."""
    resultat = {}
    for c, s in COTES:
        canaux = {"rotation": [(t, aile(c, **g)) for t, g in images]}
        if positions:
            canaux["position"] = [(t, (-s * x, y, z)) for t, (x, y, z) in positions]
        resultat[f"aile_{c}_{segment}"] = canaux
    return resultat


def pattes(images):
    return {f"patte_{c}": {"rotation": [(t, (x, 0, 0)) for t, x in images]} for c, _ in COTES}


REPLIEES = -88                                     # les serres sous le ventre en vol


def animations_depart():
    return {
        # vol battu : abaissee de 0 a 0,6 s, le bout de l'aile en retard ; remontee aile un peu rabattue
        "vol": (1.2, "loop", {
            **ailes("bras", [(0, dict(leve=35)), (0.3, dict(leve=5)), (0.6, dict(leve=-25)), (0.9, dict(leve=0, rabat=8)), (1.2, dict(leve=35))]),
            **ailes("avant", [(0, dict(leve=10)), (0.3, dict(leve=15)), (0.6, dict(leve=-10)), (0.9, dict(leve=-15, rabat=15)), (1.2, dict(leve=10))]),
            **ailes("main", [(0, dict(leve=5)), (0.3, dict(leve=10)), (0.6, dict(leve=-10)), (0.9, dict(leve=-5, rabat=10)), (1.2, dict(leve=5))]),
            "corps": {"position": [(0, (0, -1, 0)), (0.6, (0, 1, 0)), (1.2, (0, -1, 0))]},
            "cou": {"rotation": [(0, (2, 0, 0)), (0.6, (-2, 0, 0)), (1.2, (2, 0, 0))]},
            "queue": {"rotation": [(0, Z), (0.6, (4, 0, 0)), (1.2, Z)]},
            **pattes([(0, REPLIEES), (1.2, REPLIEES)]),
        }),
        # vol plane : ailes etendues en V leger, il se balance et regarde autour
        "plane": (4.0, "loop", {
            **ailes("bras", [(0, dict(leve=6)), (2, dict(leve=9)), (4, dict(leve=6))]),
            **ailes("avant", [(0, dict(leve=-2)), (2, dict(leve=-4)), (4, dict(leve=-2))]),
            **ailes("main", [(0, dict(leve=4)), (2, dict(leve=7)), (4, dict(leve=4))]),
            "corps": {"rotation": [(0, Z), (1, (0, 0, 3)), (3, (0, 0, -3)), (4, Z)]},
            "queue": {"rotation": [(0, Z), (1, (0, 5, 0)), (3, (0, -5, 0)), (4, Z)]},
            "cou": {"rotation": [(0, Z), (1.5, (0, 10, 0)), (2.5, (0, -10, 0)), (4, Z)]},
            **pattes([(0, REPLIEES), (4, REPLIEES)]),
        }),
        # pique : il rabat les ailes contre lui et tend les serres ; la pose se tient jusqu'a la fin du pique
        "pique": (0.5, "hold", {
            **ailes("bras", [(0, {}), (0.35, dict(leve=12, rabat=45))]),
            **ailes("avant", [(0, {}), (0.35, dict(rabat=40))]),
            **ailes("main", [(0, {}), (0.35, dict(rabat=15))]),
            "cou": {"rotation": [(0, Z), (0.35, (-8, 0, 0))]},
            "queue": {"rotation": [(0, Z), (0.35, (6, 0, 0))]},
            **pattes([(0, REPLIEES), (0.35, 30)]),
        }),
        # rafale (coup d'ailes) : il se cabre, ailes levees bien haut, puis les rabat d'un coup vers l'avant
        "rafale": (1.3, "once", {
            **ailes("bras", [(0, {}), (0.5, dict(leve=70, rabat=-10)), (0.75, dict(leve=-35, rabat=-20)), (1.0, dict(leve=-20)), (1.3, {})]),
            **ailes("avant", [(0, {}), (0.5, dict(leve=20)), (0.75, dict(leve=-15)), (1.0, dict(leve=-10)), (1.3, {})]),
            **ailes("main", [(0, {}), (0.5, dict(leve=10)), (0.75, dict(leve=-15)), (1.3, {})]),
            "corps": {"rotation": [(0, Z), (0.5, (15, 0, 0)), (0.75, (-5, 0, 0)), (1.3, Z)]},
            "tete": {"rotation": [(0, Z), (0.5, (15, 0, 0)), (0.75, (-5, 0, 0)), (1.3, Z)]},
            "queue": {"rotation": [(0, Z), (0.5, (-10, 0, 0)), (0.75, (8, 0, 0)), (1.3, Z)]},
            **pattes([(0, REPLIEES), (1.3, REPLIEES)]),
        }),
        # perche : ailes repliees contre les flancs en trois couches : le bras vers l'arriere, l'avant-bras retourne vers l'avant
        # par-dessus, la main retournee vers l'arriere au-dessus (un demi-tour autour de la corde ne la fait pas deborder sur le cote),
        # les bouts croises sur la queue ; il respire et tourne la tete. Les couches sont ecartees de 3,25 : pas de faces confondues.
        "perche": (4.0, "loop", {
            **ailes("bras", [(0, dict(roule=-20, rabat=80)), (4, dict(roule=-20, rabat=80))], [(0, (0, -2, 0)), (4, (0, -2, 0))]),
            **ailes("avant", [(0, dict(leve=180)), (4, dict(leve=180))], [(0, (0, 3.25, 0)), (4, (0, 3.25, 0))]),
            **ailes("main", [(0, dict(leve=180, rabat=12)), (4, dict(leve=180, rabat=12))], [(0, (0, -3.25, 0)), (4, (0, -3.25, 0))]),
            "corps": {"rotation": [(0, (12, 0, 0)), (4, (12, 0, 0))], "position": [(0, Z), (2, (0, 0.4, 0)), (4, Z)]},
            "tete": {"rotation": [(0, Z), (1, (0, 25, 0)), (2, (0, 25, 0)), (3, (0, -20, 0)), (4, Z)]},
            "crete": {"rotation": [(0, Z), (2, (-6, 0, 0)), (4, Z)]},
            "queue": {"rotation": [(0, (-12, 0, 0)), (4, (-12, 0, 0))]},
            **pattes([(0, -12), (4, -12)]),
        }),
        # battement : un seul grand coup d'ailes (envol, sursaut)
        "battement": (0.6, "once", {
            **ailes("bras", [(0, {}), (0.2, dict(leve=45)), (0.4, dict(leve=-30)), (0.6, {})]),
            **ailes("avant", [(0, {}), (0.2, dict(leve=15)), (0.4, dict(leve=-15)), (0.6, {})]),
            "corps": {"position": [(0, Z), (0.4, (0, 1.5, 0)), (0.6, Z)]},
            **pattes([(0, REPLIEES), (0.6, REPLIEES)]),
        }),
    }


def animations_bbmodel(animations):
    resultat = []
    for nom, (duree, boucle, os_anims) in animations.items():
        animateurs = {}
        for os, canaux in os_anims.items():
            assert os in OS, os
            keyframes = []
            for canal, images in canaux.items():
                for t, (x, y, z) in images:
                    keyframes.append({"channel": canal, "data_points": [{"x": str(x), "y": str(y), "z": str(z)}],
                                      "uuid": ident("anim", nom, os, canal, t), "time": t, "color": -1, "interpolation": "catmullrom"})
            animateurs[ident("os", os)] = {"name": os, "type": "bone", "keyframes": keyframes}
        resultat.append({"uuid": ident("anim", nom), "name": nom, "loop": boucle, "override": False, "length": duree,
                         "snapping": 20, "selected": False, "anim_time_update": "", "blend_weight": "", "start_delay": "",
                         "loop_delay": "", "animators": animateurs})
    return resultat


def main():
    m = geometrie()
    places = disposer(m)
    tampon = io.BytesIO()
    peindre(m, places).save(tampon, "PNG")
    png = tampon.getvalue()
    TEXTURE.parent.mkdir(parents=True, exist_ok=True)
    TEXTURE.write_bytes(png)
    SORTIE.parent.mkdir(parents=True, exist_ok=True)
    modele = construire(m, places, png, animations_bbmodel(animations_depart()))
    SORTIE.write_text(json.dumps(modele, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"roc.bbmodel ecrit : {len(modele['elements'])} cubes, {len(places)} zones de texture ; roc.png ecrite")


if __name__ == "__main__":
    main()
