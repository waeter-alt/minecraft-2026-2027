"""Plan 80 % de la cité impériale, recalculé à partir du plan 100 % (chantier cite-reduction, conception §2.3-2.4).

python mod/tools/cite_imperiale/reduire_plan.py             réécrit les JSON du plan et le rapport
python mod/tools/cite_imperiale/reduire_plan.py --variantes  chiffre, sans rien écrire, les variantes B (fixe en place) et C
                                                            (enceinte ×0,89, fixe rapproché) : voir la note plus bas
python mod/tools/cite_imperiale/reduire_plan.py --verifier  ne fait que recalculer et comparer : code 1 si un JSON du
                                                            dépôt ou le rapport diffère de ce que le script produirait,
                                                            si le ratio d'aire sort de [0,77 ; 0,83], si une pièce fixe
                                                            a bougé ou si l'instantané 100 % est incomplet

Seule entrée : l'instantané reference_100/ (copie à l'octet du commit 4b118d3e). Le script ne relit jamais le plan 80 %
et n'appelle pas git : il marche depuis un simple clone, et ses sorties sont toujours les mêmes.

Chaque élément reçoit un traitement :
  fixe       rien ne change, au bloc près (tout ce qui n'est pas listé ci-dessous) ;
  mobile     translation seule (péages, groupes de campagne ouest et est, forêt NO, roches NE, maison m3, arbre du
             mage) ; les champs glissent par moitié (ouest et est), les routes de campagne s'arrêtent au bord de la zone ;
  enveloppe  forme recalculée à partir des murs (hexagone, tours, murs intérieurs, quartiers 26/27, plateforme, canal
             du palais, bouts de rues et de routes aux portes et aux poternes, allées des quartiers) ;
  retiré     rangée de boutiques sans vendeur et son parvis.
Les positions tranchées à la main sont toutes dans PLACEMENTS.

EN ATTENTE DE DUNCAN. Le traitement « enveloppe » des quartiers 26/27 (terrasses à 74/57/21 %, parcelles 30 × 22 de 40 à
18 par côté), de la plateforme du palais (93 %) et du canal du palais redessine des pièces que la fiche (point 3) déclare
fixes, et l'hexagone HEX_80 (448 × 450) n'est pas l'« environ 440 × 400, ×0,89 sur chaque côté » qu'il a décidé. Ce plan
est donc une proposition (variante A), pas une décision : --variantes montre que ni B ni C n'atteignent 80 % sans
redessiner une pièce fixe, et le choix entre A, B et C lui revient.

Retouches faites après la réduction (reliquat R14 de cite-retouches-1). Les chantiers B2a (anneau d'étals autour de la
fontaine, parvis de l'HdV et du casino, portes des bâtiments) et cite-retouches-1 (Entrepôts de la Couronne à l'avant du
lot du stand de tir fermé, passage du stand) ont changé plan.json et plan-circulation.json à la main. Ces changements
sont rejoués ici, dans l'ordre, par RETOUCHES, après le calcul du rapport (qui ne porte que sur la réduction) : --verifier
compare donc le dépôt au plan 80 % plus ses retouches. Une nouvelle retouche du plan s'ajoute à la fin de RETOUCHES
(remplace / insere / supprime, chemin = clés de dict ou {"id"|"name": …} pour un élément de liste).
"""
import argparse
import copy
import json
import math
import re
import sys
import unicodedata
from pathlib import Path

HERE = Path(__file__).resolve().parent
REF = HERE / "reference_100"
RES = HERE.parents[1] / "src" / "main" / "resources" / "interregne" / "cite_imperiale"
RAPPORT = HERE.parents[1] / "docs" / "img" / "cite-reduction" / "rapport-reduction.txt"
COMMIT_REF = "4b118d3e"

# Fichiers du plan au commit de référence, avec leur format d'écriture (indentation, saut de ligne final) : les diffs
# restent lisibles. plan-jardins.json n'a rien à recalculer, il n'est que contrôlé (pièces fixes).
FICHIERS = {
    "plan.json": (1, ""),
    "plan-rues.json": (2, ""),
    "plan-palais.json": (1, "\n"),
    "plan-boutiques.json": (2, ""),
    "plan-decor.json": (2, ""),
    "plan-vie.json": (2, ""),
    "plan-jardins.json": (2, ""),
    "plan-circulation.json": (1, "\n"),
}
ECRITS = [f for f in FICHIERS if f != "plan-jardins.json"]

# ---------------------------------------------------------------- l'enceinte

HEX_80 = [(0, -300), (224, -175), (140, 115), (0, 150), (-140, 115), (-224, -175)]
# Ancien coin -> nouveau coin (tours d'angle, rayon inchangé, et ce qui y est ancré).
COINS = {(-245, -175): (-224, -175), (245, -175): (224, -175), (-245, 80): (-140, 115), (245, 80): (140, 115)}
RATIO_MIN, RATIO_MAX = 0.77, 0.83

MARGE_QUARTIERS = 7       # quartiers 26/27 : marge d'aujourd'hui aux murs extérieurs
MARGE_PLATEFORME = 7      # plateforme du palais : marge d'aujourd'hui au rempart nord
DIST_PORTE_QUARTIER = 10  # portes des quartiers rentrées à au moins 10 blocs de l'axe du mur
SEUIL_MUR, SEUIL_TOUR = 6, 24
PARCELLE = (30, 22)       # ZonesLibres.PX, PZ

# Poternes : là où un chemin de la ville franchit le mur SO ou SE (conception §2.4).
POTERNE_SO_100, POTERNE_SE_100 = (-125, 112), (125, 112)
X_POTERNE = 95
# Longueur du dernier tronçon des rues qui finissent à une poterne, pris à angle droit du mur (abord_poterne).
APPROCHE_POTERNE = 7

GROUPE_OUEST = ("Parcelles de la forêt", "Hameau ouest", "Route vers le hameau ouest")
GROUPE_EST = ("Hameau est", "Route vers le hameau est")
# Terrain de campagne rapproché du rempart (demande de Duncan du 2026-12-07) : chaque pièce glisse en x vers la ville
# jusqu'à retrouver sa distance au rempart de 100 %, au bloc entier près (jamais plus près). Les champs, qui bordent les
# deux côtés, glissent par moitié : sommets ouest vers l'est, sommets est vers l'ouest. Le fleuve est fixe (FIXES_EXIGEES).
CAMPAGNE = {"Forêt NO": "ouest", "Zone rocheuse NE": "est", "Champs de l'Empire": "deux"}
PEAGES = {"Péage SO": "Route SO", "Péage SE": "Route SE"}

RANGEE = "rangee_grand_rue_ouest"
PARVIS_RANGEE = "parvis_rangee_grand_rue_ouest"
GROUPE_M3 = "Maisons à colombages (ancienne rangée)"

# ---------------------------------------------------------------- placements tranchés à la main

PLACEMENTS = {
    # Lot m3 des maisons à colombages ouest : à 14,6 blocs du centre de la tour SO, il passe sur l'emprise de la rangée
    # retirée (x -59…-46, z 62…90), au nord. Conception : [-56,62,-46,74] ; posé 3 blocs plus à l'ouest, sur l'ancien
    # front de la rangée, pour que sa porte donne sur diagonale_so comme le faisaient celles de la rangée. À -56, le
    # contrôleur refuse (essayé le 2026-12-07) : C4 « groupe sans chemin de rang 2 ou 3 à ≤ 1 bloc de son bord » et C5
    # « regarde diagonale_so ≠ chemin le plus proche ». Façade ouest (seule rue à cet endroit). Le générateur tourne
    # le terrain vers la façade (Site.of -> Frame.footprint) : la maison d'aujourd'hui, 10 de large sur 12 de profondeur
    # façade au nord, devient un rectangle 12 (x) × 10 (z) façade à l'ouest. Un rectangle 10 × 12 l'aurait rendue
    # 12 de large sur 10 de profondeur, sous MaisonColombages.MIN_D = 12. y = 77, celui de la rangée qu'il remplace sur
    # la même emprise (règle du §2.3).
    "m3": {"rect": [-59, 62, -47, 72], "facade": "ouest", "porte": [-59, 67], "regarde": "diagonale_so", "y": 77},
    # Reste de l'emprise de la rangée (x -59…-46, z 62…90) : place pavée, devant la porte de m3, le long de son flanc
    # est et au sud jusqu'à z 90.
    "place_de_l_ancienne_rangee": {"poly": [[-60, 62], [-59, 62], [-59, 72], [-47, 72], [-47, 62], [-46, 62], [-46, 90],
                                            [-60, 90]]},
    # Arbre du mage (12 × 12) : à 21 blocs du centre de la tour SE. Il va dans le pré au nord du pigeonnier, entre le stand
    # de tir et diagonale_se, sans chemin dessus. y = 76 : celui de l'arbre à 100 % et du stand de tir voisin ; à confirmer
    # par l'export CitePlanExport du premier build 80 % (movedPlotsMeetTheirStreet tranche).
    "arbre_du_mage": {"rect": [57, 61, 69, 73], "y": 76},
    # Contour du groupe des maisons ouest : la boîte de m1 + m2.
    "maisons_a_colombages_ouest": {"poly": [[-124, 77], [-98, 77], [-98, 89], [-124, 89]]},
    # Boucle des colombages : ne dessert plus que m2 ; de la venelle à la diagonale SO sans passer par l'ancien m3.
    "boucle_des_colombages": {"line": [[-96, 90], [-117.5, 90], [-117.5, 100], [-103, 108]]},
}

# ---------------------------------------------------------------- géométrie


def num(v):
    """Arrondi au centième ; un entier reste un entier (224 et non 224.0)."""
    r = round(float(v) + 0.0, 2)
    if r == 0:
        r = 0.0
    return int(r) if r == int(r) else r


def pt(p):
    return [num(p[0]), num(p[1])]


def slug(name):
    """Comme CitePlan.slug : « Banque impériale » -> banque_imperiale."""
    s = unicodedata.normalize("NFD", name)
    s = "".join(c for c in s if unicodedata.category(c) != "Mn").lower()
    return re.sub(r"[^a-z0-9]+", "_", s).strip("_")


def area(poly):
    return abs(sum(poly[i][0] * poly[(i + 1) % len(poly)][1] - poly[(i + 1) % len(poly)][0] * poly[i][1]
                   for i in range(len(poly)))) / 2


def inside_poly(poly, x, z):
    inside = False
    n = len(poly)
    for i in range(n):
        x1, z1 = poly[i]
        x2, z2 = poly[(i + 1) % n]
        if (z1 > z) != (z2 > z) and x < (x2 - x1) * (z - z1) / (z2 - z1) + x1:
            inside = not inside
    return inside


def raster(poly):
    """Cases dont le centre est dans le polygone, comme le contrôleur et le générateur."""
    xs = [p[0] for p in poly]
    zs = [p[1] for p in poly]
    out = 0
    for x in range(int(math.floor(min(xs))) - 1, int(math.ceil(max(xs))) + 1):
        for z in range(int(math.floor(min(zs))) - 1, int(math.ceil(max(zs))) + 1):
            if inside_poly(poly, x + 0.5, z + 0.5):
                out += 1
    return out


def dist_seg(x, z, a, b):
    dx, dz = b[0] - a[0], b[1] - a[1]
    L = dx * dx + dz * dz
    t = 0 if L == 0 else max(0, min(1, ((x - a[0]) * dx + (z - a[1]) * dz) / L))
    return math.hypot(x - a[0] - t * dx, z - a[1] - t * dz)


class Mur:
    """Demi-plan d'un côté de l'enceinte (ou d'un mur intérieur), normale tournée vers `dedans`."""

    def __init__(self, a, b, dedans):
        self.a, self.b = a, b
        dx, dz = b[0] - a[0], b[1] - a[1]
        n = math.hypot(dx, dz)
        self.nx, self.nz = -dz / n, dx / n
        if self.d(dedans) < 0:
            self.nx, self.nz = -self.nx, -self.nz

    def d(self, p):
        return (p[0] - self.a[0]) * self.nx + (p[1] - self.a[1]) * self.nz


def murs(hexa):
    c = (sum(p[0] for p in hexa) / len(hexa), sum(p[1] for p in hexa) / len(hexa))
    return [Mur(hexa[i], hexa[(i + 1) % len(hexa)], c) for i in range(len(hexa))]


def dist_mur(hexa, p):
    """Distance signée à l'axe du rempart (positive dedans), pour un hexagone convexe."""
    return min(m.d(p) for m in murs(hexa))


def clip(poly, mur, marge):
    """Sutherland-Hodgman sur un demi-plan : garde d(p) >= marge. Un sommet gardé reste l'objet d'origine."""
    out = []
    n = len(poly)
    for i in range(n):
        p, q = poly[i], poly[(i + 1) % n]
        dp, dq = mur.d(p) - marge, mur.d(q) - marge
        if dp >= -1e-9:
            out.append(p)
        if (dp >= -1e-9) != (dq >= -1e-9) and abs(dp - dq) > 1e-12:
            t = dp / (dp - dq)
            out.append(pt((p[0] + t * (q[0] - p[0]), p[1] + t * (q[1] - p[1]))))
    # Doublons créés par une coupe au ras d'un sommet.
    res = []
    for p in out:
        if not res or abs(res[-1][0] - p[0]) > 1e-6 or abs(res[-1][1] - p[1]) > 1e-6:
            res.append(p)
    if len(res) > 1 and abs(res[0][0] - res[-1][0]) < 1e-6 and abs(res[0][1] - res[-1][1]) < 1e-6:
        res.pop()
    return res


def clip_hex(poly, hexa, marge):
    for m in murs(hexa):
        poly = clip(poly, m, marge)
    return poly


def inter(a, b, c, d):
    """Intersection des droites (a, b) et (c, d)."""
    x1, z1 = a
    x2, z2 = b
    x3, z3 = c
    x4, z4 = d
    den = (x1 - x2) * (z3 - z4) - (z1 - z2) * (x3 - x4)
    t = ((x1 - x3) * (z3 - z4) - (z1 - z3) * (x3 - x4)) / den
    return (x1 + t * (x2 - x1), z1 + t * (z2 - z1))


def x_mur_lateral(hexa, z, est):
    """x du mur latéral (entre la tour nord et la tour sud du même côté) à la hauteur z."""
    i = 1 if est else 5
    a, b = hexa[i], hexa[2 if est else 4]
    return a[0] + (b[0] - a[0]) * (z - a[1]) / (b[1] - a[1])


def z_mur_sud(hexa, x):
    """z du mur SO ou SE (entre la tour sud et la porte sud) à l'abscisse x."""
    a, b = (hexa[2], hexa[3]) if x > 0 else (hexa[4], hexa[3])
    return a[1] + (b[1] - a[1]) * (x - a[0]) / (b[0] - a[0])


def abord_poterne(hexa, poterne):
    """Point de la rue à APPROCHE_POTERNE blocs de la poterne, sur la normale du mur côté ville : la rue franchit le
    rempart à angle droit. En biais, sa largeur mesurée le long du mur dépassait le passage que Courtines creuse
    (demi-largeur + 2 - 1,5) et le bord de la rue butait sur le jambage (pathsClear, cité 80 %)."""
    a, b = (hexa[2], hexa[3]) if poterne[0] > 0 else (hexa[4], hexa[3])
    dx, dz = b[0] - a[0], b[1] - a[1]
    n = math.hypot(dx, dz)
    nx, nz = -dz / n, dx / n
    if nz > 0:
        nx, nz = -nx, -nz
    return pt((poterne[0] + APPROCHE_POTERNE * nx, poterne[1] + APPROCHE_POTERNE * nz))


def bbox(o):
    """Boîte (x0, z0, x1, z1) d'un objet du plan (rect, circle, arc, poly, line)."""
    if "rect" in o:
        return tuple(o["rect"])
    if "circle" in o:
        x, z, r = o["circle"]
        return x - r, z - r, x + r, z + r
    if "arc" in o:
        x, z, _, r1 = o["arc"][:4]
        return x - r1, z - r1, x + r1, z + r1
    pts = o.get("poly") or o.get("line") or o.get("points")
    h = o.get("largeur", 0) / 2 if "line" in o or "points" in o else 0
    return (min(p[0] for p in pts) - h, min(p[1] for p in pts) - h, max(p[0] for p in pts) + h, max(p[1] for p in pts) + h)


def contour(o):
    """Points qui bornent l'objet, avec le rayon à retrancher : (points, rayon)."""
    if "rect" in o:
        x0, z0, x1, z1 = o["rect"]
        return [(x0, z0), (x1, z0), (x1, z1), (x0, z1)], 0
    if "circle" in o:
        return [tuple(o["circle"][:2])], o["circle"][2]
    if "arc" in o:
        x0, z0, x1, z1 = bbox(o)
        return [(x0, z0), (x1, z0), (x1, z1), (x0, z1)], 0
    pts = o.get("poly") or o.get("line") or o.get("points")
    h = o.get("largeur", 0) / 2 if ("line" in o or "points" in o) else 0
    return [tuple(p) for p in pts], h


def ecart_mur(hexa, o):
    """Distance la plus faible de l'objet à l'axe du rempart (positive dedans, négative dehors)."""
    pts, r = contour(o)
    return min(dist_mur(hexa, p) for p in pts) - r


def ecart_hors(hexa, o):
    """Pour un objet de campagne : distance de son point le plus proche au polygone de l'enceinte."""
    pts, r = contour(o)
    best = math.inf
    for p in pts:
        if inside_poly(hexa, *p):
            return -1.0
        best = min(best, min(dist_seg(p[0], p[1], hexa[i], hexa[(i + 1) % len(hexa)]) for i in range(len(hexa))))
    return best - r


def ecart_tours(tours, o):
    pts, r = contour(o)
    return min(math.hypot(p[0] - t["c"][0], p[1] - t["c"][1]) for p in pts for t in tours) - r


def ecart_polys(a, b):
    """Distance entre deux polygones disjoints : sommets de l'un aux côtés de l'autre, dans les deux sens."""
    best = math.inf
    for p, q in ((a, b), (b, a)):
        for v in p:
            for i in range(len(q)):
                best = min(best, dist_seg(v[0], v[1], q[i], q[(i + 1) % len(q)]))
    return best


def glisser(poly, dx_ouest, dx_est):
    """Les sommets ouest (x < 0) glissent de dx_ouest, les sommets est de dx_est."""
    return [pt((p[0] + (dx_ouest if p[0] < 0 else dx_est), p[1])) for p in poly]


def ecart_cote(poly, hexa, cote):
    """Écart au rempart de la moitié `cote` d'une pièce : ses sommets de ce côté aux murs, et les sommets du rempart de
    ce côté (ou sur l'axe) à ses côtés qui touchent un sommet de ce côté. Pour une pièce d'un seul côté, c'est
    ecart_polys."""
    ouest = cote == "ouest"
    mien = [(p[0] < 0) == ouest for p in poly]
    best = math.inf
    for v, m in zip(poly, mien):
        if m:
            best = min(best, min(dist_seg(v[0], v[1], hexa[i], hexa[(i + 1) % len(hexa)]) for i in range(len(hexa))))
    for h in hexa:
        if h[0] == 0 or (h[0] < 0) == ouest:
            for i in range(len(poly)):
                k = (i + 1) % len(poly)
                if mien[i] or mien[k]:
                    best = min(best, dist_seg(h[0], h[1], poly[i], poly[k]))
    return best


def rapprocher(poly, hex100, hex80, cote, autre=0):
    """Plus grand glissement entier vers la ville qui garde la moitié `cote` de la pièce au moins aussi loin du rempart
    80 % qu'elle l'était du rempart 100 %, sans qu'aucun de ses sommets passe de l'autre côté de l'axe nord-sud.
    `autre` : glissement déjà décidé pour l'autre moitié."""
    pts = [tuple(p) for p in poly]
    cible = ecart_cote(pts, hex100, cote)
    ouest = cote == "ouest"
    sens = 1 if ouest else -1

    def bouge(d):
        return [tuple(p) for p in (glisser(poly, sens * d, autre) if ouest else glisser(poly, autre, sens * d))]

    def ok(d):
        moved = bouge(d)
        cote_ok = all((m[0] < 0) == ouest for p, m in zip(pts, moved) if (p[0] < 0) == ouest)
        return cote_ok and ecart_cote(moved, hex80, cote) >= cible - 1e-9

    d = 0
    while d < 400 and ok(d + 1):
        d += 1
    return sens * d, cible, ecart_cote(bouge(d), hex80, cote)


def centre(o):
    b = bbox(o)
    return (b[0] + b[2]) / 2, (b[1] + b[3]) / 2


def translate(o, dx, dz):
    o = copy.deepcopy(o)
    for k in ("rect",):
        if k in o:
            x0, z0, x1, z1 = o[k]
            o[k] = [num(x0 + dx), num(z0 + dz), num(x1 + dx), num(z1 + dz)]
    for k in ("poly", "line"):
        if k in o:
            o[k] = [pt((p[0] + dx, p[1] + dz)) for p in o[k]]
    if "circle" in o:
        x, z, r = o["circle"]
        o["circle"] = [num(x + dx), num(z + dz), r]
    return o


def cotes_coupes(line, rect):
    """Côtés du rectangle que l'axe de la route traverse (vérification péage / route, §2.4)."""
    x0, z0, x1, z1 = rect
    out = set()
    for i in range(len(line) - 1):
        (ax, az), (bx, bz) = line[i], line[i + 1]
        for nom, (c, d) in {"nord": ((x0, z0), (x1, z0)), "sud": ((x0, z1), (x1, z1)),
                            "ouest": ((x0, z0), (x0, z1)), "est": ((x1, z0), (x1, z1))}.items():
            den = (bx - ax) * (d[1] - c[1]) - (bz - az) * (d[0] - c[0])
            if abs(den) < 1e-12:
                continue
            t = ((c[0] - ax) * (d[1] - c[1]) - (c[1] - az) * (d[0] - c[0])) / den
            u = ((c[0] - ax) * (bz - az) - (c[1] - az) * (bx - ax)) / den
            if 0 <= t <= 1 and 0 <= u <= 1:
                out.add(nom)
    return out


def parcelles(poly):
    """Le plus grand nombre de parcelles PX × PZ (grille de ZonesLibres, meilleur calage) qui tiennent entières."""
    if len(poly) < 3:
        return 0
    px, pz = PARCELLE
    xs = [p[0] for p in poly]
    zs = [p[1] for p in poly]

    def dedans(x, z):
        return inside_poly(poly, x, z) or min(dist_seg(x, z, poly[i], poly[(i + 1) % len(poly)]) for i in range(len(poly))) < 1e-9

    best = 0
    for ox in range(px):
        for oz in range(pz):
            n = 0
            cx = math.floor((min(xs) - ox) / px)
            while ox + cx * px < max(xs):
                cz = math.floor((min(zs) - oz) / pz)
                while oz + cz * pz < max(zs):
                    x0, z0 = ox + cx * px, oz + cz * pz
                    if all(dedans(x, z) for x, z in ((x0, z0), (x0 + px, z0), (x0, z0 + pz), (x0 + px, z0 + pz))):
                        n += 1
                    cz += 1
                cx += 1
            best = max(best, n)
    return best


# ---------------------------------------------------------------- lecture


def lire_reference():
    manque = [f for f in FICHIERS if not (REF / f).is_file()]
    plan = json.loads((REF / "plan.json").read_text(encoding="utf-8")) if "plan.json" not in manque else {"annexes": []}
    # Une annexe listée dans plan.json › annexes est soit dans l'instantané, soit absente du commit de référence (le
    # générateur ignore un fichier absent) : FICHIERS est la liste exacte de ce que 4b118d3e contenait.
    connues = set(FICHIERS)
    hors = [a for a in plan.get("annexes", []) if a in connues and a in manque]
    if manque or hors:
        raise SystemExit(f"instantané {REF} incomplet : manque {', '.join(manque)}")
    return {f: json.loads((REF / f).read_text(encoding="utf-8")) for f in FICHIERS}


def texte(nom, data):
    ind, fin = FICHIERS[nom]
    return json.dumps(data, indent=ind, ensure_ascii=False) + fin


# ---------------------------------------------------------------- transformation


class Journal:
    def __init__(self):
        self.mobiles = []      # (libellé, vecteur, note)
        self.enveloppes = []   # (libellé, note)
        self.retires = []      # (libellé, note)
        self.erreurs = []
        self.lignes = []


def element(root, nom):
    for e in root.get("elements", []):
        if e.get("id") == nom or e.get("name") == nom or slug(e.get("name", "")) == nom:
            return e
    raise KeyError(nom)


def route(root, nom):
    for r in root.get("routes", []):
        if r["name"] == nom:
            return r
    raise KeyError(nom)


def chemin(circ, cid):
    for c in circ["chemins"]:
        if c["id"] == cid:
            return c
    raise KeyError(cid)


def reduire(ref, j):
    out = copy.deepcopy(ref)
    plan, circ = out["plan.json"], out["plan-circulation.json"]
    hex100 = [tuple(p) for p in plan["enceinte"]["hexagone"]]
    hex80 = HEX_80
    enc = plan["enceinte"]

    # -- enceinte, tours, murs intérieurs
    enc["hexagone"] = [list(p) for p in hex80]
    j.enveloppes.append(("plan.json › enceinte › hexagone", "sommets " + " ".join(f"({p[0]}, {p[1]})" for p in hex80)))
    for t in enc["tours"]:
        old = tuple(t["c"])
        t["c"] = list(COINS[old])
        j.enveloppes.append((f"plan.json › enceinte › tour {old}", f"centre au nouveau coin {COINS[old]}, rayon {t['r']} inchangé"))
    for w in enc["murs_interieurs"]:
        a, b = (tuple(p) for p in w["line"])
        if a in COINS:      # mur du palais : du coin nord (déplacé) au pied du V
            w["line"] = [list(COINS[a]), list(b)]
            note = f"part du nouveau coin {COINS[a]}"
        else:               # V : coupé à sa rencontre avec le mur latéral
            est = b[0] > 0
            i = 1 if est else 5
            c = inter(a, b, hex80[i], hex80[2 if est else 4])
            w["line"] = [list(a), pt(c)]
            note = f"coupé au mur latéral en {tuple(pt(c))}"
        j.enveloppes.append((f"plan.json › enceinte › {w['name']}", note))

    # -- canal du palais : ses bouts suivent leur tour d'angle (même décalage)
    for e in plan["eau"]:
        if e.get("name") != "Canal du palais":
            continue
        new = []
        for p in e["line"]:
            near = min(COINS, key=lambda c: math.hypot(p[0] - c[0], p[1] - c[1]))
            if math.hypot(p[0] - near[0], p[1] - near[1]) < 30:
                d = (COINS[near][0] - near[0], COINS[near][1] - near[1])
                new.append(pt((p[0] + d[0], p[1] + d[1])))
            else:
                new.append(p)
        j.enveloppes.append(("plan.json › eau › Canal du palais", f"bouts {tuple(e['line'][0])} et {tuple(e['line'][-1])} -> "
                                                                    f"{tuple(new[0])} et {tuple(new[-1])}, à 15 blocs du coin comme avant"))
        e["line"] = new

    # -- portes ouest et est : là où les rues du Croissant rencontrent le mur latéral
    portes = {}
    for est in (False, True):
        z = -55
        portes[est] = (num(x_mur_lateral(hex80, z, est)), z)
    for est, nom in ((False, "Rue du Croissant vers la porte ouest"), (True, "Rue du Croissant vers la porte est")):
        r = route(plan, nom)
        porte = portes[est]
        old = r["line"]
        r["line"] = [p for p in old if dist_mur(hex80, p) > 0.5] + [list(porte)]
        j.enveloppes.append((f"plan.json › routes › {nom}", f"finit dans la porte recalculée {porte} (au lieu de {tuple(old[-1])})"))

    # -- campagne : groupes ouest et est, translatés de la plus petite avancée du mur sur leur plage de z
    vecteurs = {}
    for est, groupe in ((False, GROUPE_OUEST), (True, GROUPE_EST)):
        zs = []
        for nom in groupe:
            o = next((e for e in plan["elements"] if e["name"] == nom), None) or route(plan, nom)
            b = bbox(o)
            zs += [b[1], b[3]]
        z0, z1 = min(zs), max(zs)
        avance = min(abs(x_mur_lateral(hex80, z0 + k * 0.5, est) - x_mur_lateral(hex100, z0 + k * 0.5, est))
                     for k in range(int((z1 - z0) * 2) + 1))
        dx = round(avance, 1) * (-1 if est else 1)
        vecteurs[est] = (dx, avance, z0, z1)
        for nom in groupe:
            e = next((e for e in plan["elements"] if e["name"] == nom), None)
            if e is not None:
                new = translate(e, dx, 0)
                e.clear()
                e.update(new)
                j.mobiles.append((f"plan.json › elements › {nom}", (dx, 0), f"groupe {'est' if est else 'ouest'} de la campagne"))
            else:
                r = route(plan, nom)
                moved = translate(r, dx, 0)["line"]
                r["line"] = [list(portes[est])] + moved[1:]
                j.mobiles.append((f"plan.json › routes › {nom}", (dx, 0),
                                  f"groupe {'est' if est else 'ouest'} ; premier point recalé sur la porte {portes[est]}"))

    # -- campagne : forêt NO, roches NE et champs, glissés en x jusqu'à leur distance au rempart de 100 %
    terrain100 = {t["name"]: t for t in ref["plan.json"]["terrain"]}
    for t in plan["terrain"]:
        cote = CAMPAGNE.get(t["name"])
        if cote is None:
            continue
        lib = f"plan.json › terrain › {t['name']}"
        avant = terrain100[t["name"]]["poly"]
        if cote == "deux":
            dxo, co, ao = rapprocher(avant, hex100, hex80, "ouest")
            dxe, ce, ae = rapprocher(avant, hex100, hex80, "est", autre=dxo)
            t["poly"] = glisser(avant, dxo, dxe)
            j.enveloppes.append((lib, f"sommets ouest glissés de x {dxo} (écart au rempart {co:.1f} -> {ao:.1f}), sommets est "
                                      f"de x {dxe} ({ce:.1f} -> {ae:.1f}) : chaque moitié garde sa distance de 100 %"))
        else:
            dx, cible, apres = rapprocher(avant, hex100, hex80, cote)
            t["poly"] = glisser(avant, dx, dx)
            j.mobiles.append((lib, (dx, 0), f"écart au rempart {cible:.1f} -> {apres:.1f} (même distance qu'à 100 %)"))

    # -- poternes SO et SE : péage et premier tronçon de route translatés ensemble
    poternes = {}
    for est, ancienne in ((False, POTERNE_SO_100), (True, POTERNE_SE_100)):
        x = X_POTERNE if est else -X_POTERNE
        neuve = (x, num(z_mur_sud(hex80, x)))
        poternes[est] = neuve
        v = (neuve[0] - ancienne[0], neuve[1] - ancienne[1])
        peage = "Péage SE" if est else "Péage SO"
        r = route(plan, PEAGES[peage])
        avant_line = [list(p) for p in r["line"]]
        e = element(plan, peage)
        avant_rect = list(e["rect"])
        e["rect"] = translate(e, *v)["rect"]
        r["line"] = [pt((p[0] + v[0], p[1] + v[1])) for p in r["line"][:2]] + r["line"][2:]
        j.mobiles.append((f"plan.json › elements › {peage}", v, f"avec sa poterne, de {ancienne} à {neuve}"))
        j.mobiles.append((f"plan.json › routes › {PEAGES[peage]} (premier tronçon)", v, "translaté avec le péage ; la suite est inchangée"))
        c0, c1 = cotes_coupes(avant_line, avant_rect), cotes_coupes(r["line"], e["rect"])
        msg = f"{PEAGES[peage]} coupe le {peage} par {', '.join(sorted(c0)) or 'aucun côté'} avant, {', '.join(sorted(c1)) or 'aucun côté'} après"
        j.lignes.append(("peage", msg + (" : identique" if c0 == c1 else " : DIFFÉRENT")))
        if c0 != c1 or not c1:
            j.erreurs.append(msg)

    # -- plateforme du palais et son sol : coupés par le rempart nord (marge 7) ; le long des murs du palais, la marge
    # d'aujourd'hui est gardée (le nouveau mur, plus au nord à l'ouest, ne l'entame pas : contrôlé)
    palais100 = [w for w in ref["plan.json"]["enceinte"]["murs_interieurs"] if w["name"].startswith("Mur du palais")]
    palais80 = [w for w in enc["murs_interieurs"] if w["name"].startswith("Mur du palais")]
    plat = element(plan, "Plateforme du palais")
    sol = element(out["plan-palais.json"], "Sol de la plateforme")
    for o, lib in ((plat, "plan.json › elements › Plateforme du palais"), (sol, "plan-palais.json › elements › Sol de la plateforme")):
        old = [tuple(p) for p in o["poly"]]
        cen = (0, -200)
        marge_palais = min(Mur(*w["line"], cen).d(p) for w in palais100 for p in old)
        new = clip_hex(o["poly"], hex80, MARGE_PLATEFORME)
        for w in palais80:
            new = clip(new, Mur(*w["line"], cen), marge_palais - 1e-6)
        o["poly"] = new
        j.enveloppes.append((lib, f"{raster(old)} -> {raster(new)} cases ({raster(new) / raster(old):.0%}), marge {MARGE_PLATEFORME} au rempart, "
                                  f"{marge_palais:.1f} aux murs du palais comme aujourd'hui"))

    # -- quartiers 26/27 : découpés par l'enceinte (marge 7), le nouveau mur du palais ne les entame pas
    quartiers = {}
    for e in plan["elements"]:
        if e["kind"] != "zone_libre":
            continue
        old = [tuple(p) for p in e["poly"]]
        new = clip_hex(e["poly"], hex80, MARGE_QUARTIERS)
        for w in palais80:
            if (w["line"][0][0] > 0) == (old[0][0] > 0):  # le mur du palais du même côté seulement
                new = clip(new, Mur(*w["line"], (w["line"][0][0] * 0.6, 0)), 0)
        e["poly"] = new
        quartiers[slug(e["name"])] = (old, new, e)
        j.enveloppes.append((f"plan.json › elements › {e['name']}", f"{raster(old)} -> {raster(new)} cases "
                                                                     f"({raster(new) / raster(old):.0%})"))

    # -- rangée retirée, m3 sur son emprise, contour du groupe ouest réduit à m1 + m2
    bout = out["plan-boutiques.json"]
    bout["elements"] = [e for e in bout["elements"] if e.get("id") != RANGEE]
    j.retires.append(("plan-boutiques.json › elements › " + RANGEE, "rangée sans vendeur (fiche, décision du 2026-12-07)"))
    rangee = circ["batiments"].pop(RANGEE)
    j.retires.append(("plan-circulation.json › batiments › " + RANGEE, f"et ses {len(rangee['lots'])} lots"))
    circ["degages"] = [d for d in circ["degages"] if d["id"] != PARVIS_RANGEE]
    j.retires.append(("plan-circulation.json › degages › " + PARVIS_RANGEE, "parvis de la rangée"))

    ouest = element(plan, "maisons_a_colombages_ouest")
    old_poly = ouest.pop("poly")
    ouest["poly"] = copy.deepcopy(PLACEMENTS["maisons_a_colombages_ouest"]["poly"])
    j.enveloppes.append(("plan.json › elements › Maisons à colombages (ouest)", "contour réduit à la boîte de m1 + m2 "
                                                                               f"(était {len(old_poly)} sommets jusqu'à x -140)"))
    m3 = PLACEMENTS["m3"]
    idx = plan["elements"].index(ouest)
    plan["elements"].insert(idx + 1, {"ref": 29, "name": GROUPE_M3, "kind": "maisons", "y": m3["y"],
                                      "groupe": "Maisons à colombages", "rect": list(m3["rect"])})
    b_ouest = circ["batiments"]["maisons_a_colombages_ouest"]
    lot3 = next(lot for lot in b_ouest["lots"] if lot["id"] == "m3")
    b_ouest["lots"].remove(lot3)
    b_ouest["pourquoi"] = ("reste en place ; une venelle et la boucle le traversent pour que chaque maison ait sa porte sur un "
                           "chemin. Cité 80 % : m3, trop près de la tour SO, passe sur l'emprise de la rangée retirée "
                           "(maisons_a_colombages_ancienne_rangee)")
    batiments = {}
    for k, v in circ["batiments"].items():
        batiments[k] = v
        if k == "maisons_a_colombages_ouest":
            batiments[slug(GROUPE_M3)] = {
                "categorie": "maison", "deplace": None,
                "pourquoi": "cité 80 % : le lot m3 des maisons ouest, à 14,6 blocs du centre de la nouvelle tour SO, passe "
                            "sur l'emprise de la rangée retirée ; même taille, porte à l'ouest sur diagonale_so (seule rue à "
                            "cet endroit), y de la rangée",
                "lots": [{"id": "m3", "rect": list(m3["rect"]), "facade": m3["facade"], "porte": list(m3["porte"]),
                          "regarde": m3["regarde"]}]}
    circ["batiments"] = batiments
    a, b = lot3["rect"], m3["rect"]
    j.mobiles.append(("maison m3 (maisons_a_colombages_ouest.m3 -> maisons_a_colombages_ancienne_rangee.m3)",
                      (b[0] - a[0], b[1] - a[1]), f"{a} -> {b}, façade {lot3['facade']} -> {m3['facade']}, y {ouest['y']} -> {m3['y']}"))
    circ["places"].append({"id": "place_de_l_ancienne_rangee", "poly": copy.deepcopy(PLACEMENTS["place_de_l_ancienne_rangee"]["poly"]),
                           "degagee": True,
                           "pourquoi": "cité 80 % : l'emprise de la rangée retirée (x -59…-46, z 62…90) moins la maison m3, "
                                       "pavée : une respiration sur diagonale_so, et le seuil de la porte de m3"})
    j.enveloppes.append(("plan-circulation.json › places › place_de_l_ancienne_rangee", "nouvelle, sur le reste de l'emprise de la rangée"))

    # -- arbre du mage
    arbre = element(bout, "arbre_du_mage")
    a = arbre["rect"]
    arbre["rect"] = list(PLACEMENTS["arbre_du_mage"]["rect"])
    arbre["y"] = PLACEMENTS["arbre_du_mage"]["y"]
    b = arbre["rect"]
    j.mobiles.append(("plan-boutiques.json › elements › arbre_du_mage", (b[0] - a[0], b[1] - a[1]),
                      f"{a} -> {b} : pré au nord du pigeonnier, sans chemin dessus"))

    # -- chemins qui finissent à une poterne
    so, se = poternes[False], poternes[True]
    d = chemin(circ, "diagonale_so")
    old = d["line"]
    k = next(i for i, p in enumerate(old) if p == [-100, 107])
    d["line"] = old[:k + 1] + [abord_poterne(hex80, so), list(so)]
    d["pourquoi"] = ("part du bord de l'axe sud (croix des échoppes) et rejoint la Route SO : entre les maisons à colombages "
                     f"(ouest) et le rempart, puis le franchit à la poterne SO {fmt(so)} (cité 80 %), où la Route SO commence")
    j.enveloppes.append(("plan-circulation.json › chemins › diagonale_so", f"fin {tuple(old[-1])} -> poterne SO {so}"))
    lse = chemin(circ, "liaison_route_se")
    old = lse["line"]
    fin_se = chemin(circ, "diagonale_se")["line"][-1]
    lse["line"] = [list(fin_se), [100, 118], abord_poterne(hex80, se), list(se)]
    lse["pourquoi"] = ("prolonge la diagonale SE jusqu'à la Route SE et franchit le rempart à la poterne SE "
                       f"{fmt(se)} (cité 80 %) ; l'ancien détour par le nord de la tour du mage et l'est de l'arbre n'a plus d'objet")
    j.enveloppes.append(("plan-circulation.json › chemins › liaison_route_se", f"{len(old)} points -> {lse['line']}"))
    bc = chemin(circ, "boucle_des_colombages")
    bc["line"] = copy.deepcopy(PLACEMENTS["boucle_des_colombages"]["line"])
    bc["pourquoi"] = ("dessert m2 (maison du fond du groupe ouest) puis rejoint la diagonale SO : pas d'impasse ; ne passe plus "
                      "par l'ancien m3 (cité 80 %)")
    j.enveloppes.append(("plan-circulation.json › chemins › boucle_des_colombages", "raccourcie : venelle -> m2 -> diagonale SO"))

    # -- portes et allées des quartiers : rentrées à 10 blocs du mur au moins ; une terrasse qui ne loge plus de parcelle
    # est desservie depuis la terrasse gardée la plus proche
    for c in circ["chemins"]:
        fin = c.get("fin", "")
        if not fin.startswith("entree:quartier_"):
            continue
        qid = fin.split(":", 1)[1]
        b = circ["batiments"][qid]
        door = tuple(b["porte"])
        old_poly, new_poly, _ = quartiers[qid]
        n_par = parcelles(new_poly)
        sign = 1 if door[0] > 0 else -1
        z = door[1]
        note = ""
        cible = new_poly
        if n_par == 0:
            # La terrasse voisine gardée : celle du même quartier qui partage un bord horizontal avec elle.
            voisine = None
            for oid, (_, p2, e2) in quartiers.items():
                if oid != qid and (oid.startswith("quartier_residentiel_est") == (sign > 0)) and parcelles(p2) > 0:
                    zz = set(round(p[1], 3) for p in p2) & set(round(p[1], 3) for p in new_poly)
                    if zz:
                        voisine, z = oid, min(zz, key=lambda v: abs(v - z))
            note = f"terrasse sans parcelle {PARCELLE[0]}×{PARCELLE[1]} : l'allée finit au bord de {voisine}"
            cible = quartiers[voisine][1]

        def ok(x):
            p = (x, z)
            on = inside_poly(cible, *p) or min(dist_seg(x, z, cible[i], cible[(i + 1) % len(cible)]) for i in range(len(cible))) < 1e-6
            return on and dist_mur(hex80, p) >= DIST_PORTE_QUARTIER

        x = door[0]
        if not ok(x):
            x = math.floor(abs(door[0])) * sign
            while not ok(x) and abs(x) > 0:
                x -= sign
        new = (num(x), num(z))
        if new != door:
            b["porte"] = list(new)
            line = c["line"]
            c["line"] = [[new[0], p[1]] for p in line[:-1]] + [list(new)]
            j.enveloppes.append((f"plan-circulation.json › chemins › {c['id']}", f"porte {door} -> {new} "
                                                                                 f"(à {dist_mur(hex80, new):.1f} de l'axe du mur){' ; ' + note if note else ''}"))
            j.enveloppes.append((f"plan-circulation.json › batiments › {qid} › porte", f"{door} -> {new}"))
        else:
            j.lignes.append(("porte", f"{qid} : porte {door} gardée, à {dist_mur(hex80, door):.1f} de l'axe du mur"))

    # -- clés _reduction et bornes
    terrain = plan["terrain"]
    xs = [p[0] for t in terrain for p in t["poly"]]
    zs = [p[1] for t in terrain for p in t["poly"]]
    bornes = {"_doc": "Zone de génération (CiteBounds) : la boîte de la campagne (forêt NO, roches NE, champs), qui contient "
                      "aussi hameaux et parcelles. Recalculée par reduire_plan.py.",
              "min_x": min(xs), "max_x": max(xs), "min_z": min(zs), "max_z": max(zs)}
    # Les routes qui couraient jusqu'au bord de l'ancienne zone s'arrêtent au nouveau bord, sur leur propre tracé.
    for r in plan["routes"]:
        a, b = r["line"][-2], r["line"][-1]
        t = 1.0
        for k, (lo, hi) in ((0, (bornes["min_x"], bornes["max_x"])), (1, (bornes["min_z"], bornes["max_z"]))):
            for lim in (lo, hi):
                if (b[k] < lo and lim == lo) or (b[k] > hi and lim == hi):
                    t = min(t, (lim - a[k]) / (b[k] - a[k]))
        if t < 1.0:
            fin = pt((a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t))
            j.enveloppes.append((f"plan.json › routes › {r['name']}", f"bout {tuple(b)} -> {tuple(fin)}, au bord de la zone de génération"))
            r["line"][-1] = fin
    a100, a80 = raster(hex100), raster(hex80)
    reduction = {
        "_doc": f"Plan 80 % écrit par mod/tools/cite_imperiale/reduire_plan.py à partir de reference_100/ (commit {COMMIT_REF}, "
                "version 100 % gardée pour le comparatif) : ne pas éditer ces JSON à la main, changer le script et le relancer. "
                "Détail des traitements : mod/docs/img/cite-reduction/rapport-reduction.txt",
        "reference": f"mod/tools/cite_imperiale/reference_100 ({COMMIT_REF})",
        "enceinte_100": [list(p) for p in hex100],
        "enceinte_80": [list(p) for p in hex80],
        "aire_100": a100,
        "aire_80": a80,
        "ratio": round(a80 / a100, 3),
        "traitement": {
            "mobile": sorted({lib for lib, _, _ in j.mobiles}),
            "enveloppe": sorted({lib for lib, _ in j.enveloppes}),
            # Sans l'id : plus aucun JSON du plan ne nomme la rangée (preuve du critère 4 par grep).
            "retire": ["la rangée de boutiques sans vendeur de la rue du Sud-Ouest (plan-boutiques, plan-circulation › "
                       "batiments) et son parvis (plan-circulation › degages)"],
            "fixe": "tout le reste, au bloc près",
        },
    }
    neuf = {}
    for k, v in plan.items():
        neuf[k] = v
        if k == "annexes":
            neuf["_reduction"] = reduction
            neuf["bornes"] = bornes
    out["plan.json"] = neuf
    return out, {"a100": a100, "a80": a80, "vecteurs": vecteurs, "portes": portes, "poternes": poternes, "quartiers": quartiers}


def fmt(p):
    return "(" + ", ".join(f"{num(v)}".replace(".", ",") for v in p) + ")"


# ---------------------------------------------------------------- pièces et rapport

NON_FORME = {"pourquoi", "pourquoi_porte", "note", "_doc"}


def pieces(data):
    """Toutes les pièces du plan : (fichier, section, id) -> objet comparé sans ses textes."""
    out = {}

    def put(f, sec, ident, o):
        out[(f, sec, ident)] = {k: v for k, v in o.items() if k not in NON_FORME} if isinstance(o, dict) else o

    for f, root in data.items():
        for sec in ("elements", "routes", "eau", "terrain"):
            for o in root.get(sec, []):
                put(f, sec, o.get("id") or o.get("name"), o)
        if f == "plan.json":
            put(f, "fleuve", "fleuve", root["fleuve"])
            put(f, "enceinte", "hexagone", root["enceinte"]["hexagone"])
            for t in root["enceinte"]["tours"]:
                put(f, "enceinte", f"tour {t['c']}", t)
            for w in root["enceinte"]["murs_interieurs"]:
                put(f, "enceinte", w["name"], w)
        if f == "plan-circulation.json":
            put(f, "hub", "hub", root["hub"])
            for sec in ("chemins", "places", "ponts", "degages"):
                for o in root[sec]:
                    put(f, sec, o["id"], o)
            for k, v in root["batiments"].items():
                put(f, "batiments", k, v)
            put(f, "eaux", "eaux", root["eaux"])
            put(f, "traversables", "traversables", root["traversables"])
    return out


# Pièces que la fiche (point 3) et la conception (§2.1) déclarent fixes : le script échoue si l'une a bougé.
FIXES_EXIGEES = [
    ("plan.json", "elements", "Palais impérial"), ("plan.json", "elements", "Grand escalier"),
    ("plan.json", "elements", "Porte principale et barbacane-pont"), ("plan.json", "elements", "Pont de la porte"),
    ("plan.json", "elements", "Place du Croissant (marché)"), ("plan.json", "elements", "Place de la fontaine"),
    ("plan.json", "elements", "Étals du marché"), ("plan.json", "eau", "Bassin haut"),
    ("plan.json", "eau", "Canal de l'escalier"), ("plan.json", "eau", "Canal du Croissant"), ("plan.json", "fleuve", "fleuve"),
    ("plan-palais.json", "elements", "Avenue du palais"), ("plan-palais.json", "elements", "Parterres d'honneur ouest"),
    ("plan-palais.json", "elements", "Parterres d'honneur est"), ("plan-palais.json", "elements", "Labyrinthe ouest"),
    ("plan-palais.json", "elements", "Verger est"), ("plan-palais.json", "elements", "Belvédère ouest"),
    ("plan-palais.json", "elements", "Belvédère est"), ("plan-palais.json", "elements", "Jardin secret du palais"),
    ("plan-palais.json", "elements", "Terrasse du grand escalier"),
]


def rapport(ref, out, info, j):
    L = []
    w = L.append
    a100, a80 = info["a100"], info["a80"]
    ratio = a80 / a100
    w("Cité impériale à 80 % : rapport de reduire_plan.py (ne pas éditer : le script le réécrit)")
    w(f"Référence 100 % : mod/tools/cite_imperiale/reference_100/ (commit {COMMIT_REF}).")
    w("")
    w("== Aire de l'enceinte (cases dont le centre est dans l'hexagone, comme le contrôleur)")
    w(f"  100 % : {a100} blocs²  hexagone " + " ".join(f"({p[0]}, {p[1]})" for p in ref["plan.json"]["enceinte"]["hexagone"]))
    w(f"   80 % : {a80} blocs²  hexagone " + " ".join(f"({p[0]}, {p[1]})" for p in HEX_80))
    w(f"  ratio : {ratio:.4f} (attendu entre {RATIO_MIN} et {RATIO_MAX}) : {'OK' if RATIO_MIN <= ratio <= RATIO_MAX else 'HORS BORNES'}")
    xs = [p[0] for p in HEX_80]
    zs = [p[1] for p in HEX_80]
    w(f"  emprise 80 % : {max(xs) - min(xs)} × {max(zs) - min(zs)} blocs (polygone exact : {area(HEX_80):.0f} blocs²)")
    w(f"  portes ouest et est : {info['portes'][False]} et {info['portes'][True]} ; poternes SO et SE : "
      f"{info['poternes'][False]} et {info['poternes'][True]}")
    w("")
    w("== Retiré")
    for lib, note in j.retires:
        w(f"  {lib} : {note}")
    w("")
    w("== Mobile (translation seule, même forme)")
    for lib, v, note in j.mobiles:
        w(f"  {lib} : translation ({num(v[0])}, {num(v[1])}) ; {note}")
    for est, (dx, av, z0, z1) in sorted(info["vecteurs"].items()):
        w(f"  groupe {'est' if est else 'ouest'} : plus petite avancée du mur sur z {num(z0)}…{num(z1)} = {av:.3f}, translation x {dx}")
    w("")
    w("== Enveloppe (forme recalculée à partir des murs)")
    for lib, note in j.enveloppes:
        w(f"  {lib} : {note}")
    w("")
    w("== Vérifications des poternes et des portes")
    for _, msg in j.lignes:
        w(f"  {msg}")
    w("")
    w(f"== Quartiers 26/27 : parcelles {PARCELLE[0]} × {PARCELLE[1]} (grille de ZonesLibres, meilleur calage) avant -> après")
    vides = []
    for qid, (old, new, _) in info["quartiers"].items():
        n0, n1 = parcelles(old), parcelles(new)
        w(f"  {qid} : {n0} -> {n1}")
        if n1 == 0:
            vides.append(qid)
    w(f"  terrasses sans parcelle {PARCELLE[0]} × {PARCELLE[1]} : {len(vides)}" + (f" ({', '.join(vides)})" if vides else ""))
    w("")
    p_ref, p_out = pieces(ref), pieces(out)
    hex80 = HEX_80
    tours = out["plan.json"]["enceinte"]["tours"]
    w("== Campagne : écart au mur (distance au polygone de l'enceinte) avant -> après")
    hex100 = [tuple(p) for p in ref["plan.json"]["enceinte"]["hexagone"]]
    for (f, sec, ident), o in sorted(p_ref.items(), key=lambda kv: str(kv[0])):
        if f != "plan.json" or sec not in ("elements", "routes", "terrain") or not isinstance(o, dict):
            continue
        if inside_poly(hex100, *centre(o)):
            continue
        o2 = p_out.get((f, sec, ident))
        if o2 is None:
            continue
        e0, e1 = ecart_hors(hex100, o), ecart_hors(hex80, o2)
        s0 = "touche le mur" if e0 < 0 else f"{e0:.1f}"
        s1 = "touche le mur" if e1 < 0 else f"{e1:.1f}"
        w(f"  {sec} › {ident} : {s0} -> {s1}")
    w("")
    deplaces = {k: v["deplace"] for k, v in out["plan-circulation.json"]["batiments"].items()
                if isinstance(v.get("deplace"), dict)}
    w("== Ville : bâtiments déplacés par plan-circulation, à leur position du jeu (80 %)")
    for k, d in sorted(deplaces.items()):
        if any(x in d for x in ("rect", "circle", "poly")) and inside_poly(hex80, *centre(d)):
            w(f"  {k} : {ecart_mur(hex80, d):.1f} du mur, {ecart_tours(tours, d):.1f} du centre d'une tour")
    w("")
    w(f"== Ville : éléments à moins de {SEUIL_MUR} blocs de l'axe du mur ou de {SEUIL_TOUR} du centre d'une tour (80 %)")
    proches = 0
    for (f, sec, ident), o in sorted(p_out.items(), key=lambda kv: str(kv[0])):
        if not isinstance(o, dict) or sec in ("enceinte", "fleuve", "hub", "eaux", "traversables", "terrain"):
            continue
        o = o.get("deplace") if isinstance(o.get("deplace"), dict) else o
        note = ""
        if f == "plan.json" and sec == "elements" and slug(str(ident)) in deplaces:
            # Le générateur pose l'élément là où plan-circulation le déplace (CiteCirculation.apply, étape 2).
            o, note = deplaces[slug(str(ident))], " (position déplacée par plan-circulation, celle du jeu)"
        if not any(k in o for k in ("rect", "circle", "poly", "line", "arc")) or not inside_poly(hex80, *centre(o)):
            continue
        dm, dt = ecart_mur(hex80, o), ecart_tours(tours, o)
        if dm < SEUIL_MUR or dt < SEUIL_TOUR:
            proches += 1
            w(f"  {f} › {sec} › {ident} : {dm:.1f} du mur, {dt:.1f} du centre d'une tour{note}")
    w(f"  ({proches} ; les rues, routes et chemins qui finissent à une porte ou à une poterne y sont attendus)")
    w("")
    fixes = []
    changes = []
    for key in sorted(p_ref, key=str):
        if key in p_out and p_ref[key] == p_out[key]:
            fixes.append(key)
        else:
            changes.append(key)
    for key in FIXES_EXIGEES:
        if key not in p_ref:
            j.erreurs.append(f"pièce fixe exigée introuvable dans la référence : {key}")
        elif key not in fixes:
            j.erreurs.append(f"pièce fixe modifiée : {' › '.join(key)}")
    w(f"== Fixe : {len(fixes)} pièces de la référence, forme identique au bloc près")
    for f, sec, ident in fixes:
        w(f"  {f} › {sec} › {ident} : forme identique, translation (0, 0)")
    w("")
    w(f"== Pièces de la référence changées ou retirées : {len(changes)} (chacune figure plus haut)")
    for f, sec, ident in changes:
        w(f"  {f} › {sec} › {ident}")
    ajouts = [k for k in p_out if k not in p_ref]
    w(f"== Pièces ajoutées : {len(ajouts)}")
    for f, sec, ident in sorted(ajouts, key=str):
        w(f"  {f} › {sec} › {ident}")
    w("")
    w("== Erreurs : " + (str(len(j.erreurs)) if j.erreurs else "aucune"))
    for e in j.erreurs:
        w(f"  {e}")
    return "\n".join(L) + "\n", ratio


# ---------------------------------------------------------------- variantes (--variantes)
#
# Le plan 80 % écrit par ce script RÉDUIT les quartiers 26/27 et la plateforme du palais, et son enceinte (448 × 450) n'est
# pas l'hexagone « environ 440 × 400, ×0,89 sur chaque côté » décidé par Duncan. Ces deux points sont des décisions qui
# lui reviennent (fiche, point 3). --variantes chiffre les deux autres façons de faire, sans rien écrire, pour qu'il
# tranche sur pièces : A = ce plan ; B = tout le fixe à sa place ; C = enceinte ×0,89, le fixe rapproché par homothétie.

# Pièces de la liste « fixe » de la fiche (point 3), telles que nommées dans plan.json.
FIXE_POINT3 = ("Palais impérial", "Plateforme du palais", "Grand escalier", "Porte principale et barbacane-pont",
               "Pont de la porte", "Péage SO", "Péage SE", "Bassin haut", "Canal du palais", "Canal de l'escalier",
               "Canal sud", "Canal du Croissant")
QUARTIERS = "Quartier résidentiel"
K_HOMOTHETIE = 0.89
CENTRE_HOMOTHETIE = (0, -75)   # centre de l'emprise 100 % (x -245…245, z -300…150)
# Marges au rempart d'aujourd'hui (100 %) : quartiers et plateforme à 7 de l'axe du mur.
MARGES = {"Plateforme du palais": MARGE_PLATEFORME}
# Accrochées au mur (portes, péages hors les murs) : elles suivent le mur, on ne contrôle pas leur marge.
ACCROCHEES = ("Porte principale et barbacane-pont", "Péage SO", "Péage SE")


def _shape(o):
    from check_plan_logique import Shape  # même tramage que le contrôleur
    return Shape.of(o)


def _pieces_ville(plan, hexa):
    """Éléments et eaux de plan.json dans l'enceinte (ou accrochés au mur), avec leurs cases."""
    out = []
    for sec in ("elements", "eau"):
        for o in plan[sec]:
            if ecart_hors(hexa, o) >= 0 and o.get("name") not in ACCROCHEES:
                continue
            s = _shape(o)
            if s is not None:
                out.append((o["name"], o, s.cells()))
    return out


def _translate(o, dx, dz):
    o = translate(o, dx, dz)
    if "arc" in o:
        o["arc"] = [num(o["arc"][0] + dx), num(o["arc"][1] + dz)] + o["arc"][2:]
    return o


def _ecart(m_ou_hexa, cells):
    """Distance la plus faible des cases à l'axe d'un mur (Mur) ou du rempart (hexagone), bord de case compris."""
    if isinstance(m_ou_hexa, Mur):
        return min(m_ou_hexa.d((x + 0.5, z + 0.5)) for x, z in cells) - 0.5
    ms = murs(m_ou_hexa)
    return min(m.d((x + 0.5, z + 0.5)) for m in ms for x, z in cells) - 0.5


def _marge(nom):
    return MARGES.get(nom, MARGE_QUARTIERS if nom.startswith(QUARTIERS) else 0)


def _homothetie(pieces, qui):
    """Translate chaque pièce retenue par `qui` : le centre de son groupe (champ « groupe », sinon elle-même) va à
    son image par l'homothétie ; les terrasses d'un même quartier bougent donc ensemble."""
    cx, cz = CENTRE_HOMOTHETIE
    boites = {}
    for nom, o, _ in pieces:
        g = o.get("groupe", nom)
        b = bbox(o)
        if g in boites:
            a = boites[g]
            b = (min(a[0], b[0]), min(a[1], b[1]), max(a[2], b[2]), max(a[3], b[3]))
        boites[g] = b
    out, vecteurs = [], {}
    for nom, o, cells in pieces:
        if not qui(nom):
            out.append((nom, o, cells))
            continue
        g = o.get("groupe", nom)
        b = boites[g]
        x, z = (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
        dx, dz = round((K_HOMOTHETIE - 1) * (x - cx)), round((K_HOMOTHETIE - 1) * (z - cz))
        vecteurs[g] = (dx, dz)
        o2 = _translate(o, dx, dz)
        out.append((nom, o2, _shape(o2).cells()))
    return out, vecteurs


def _fixe(nom):
    return nom in FIXE_POINT3 or nom.startswith(QUARTIERS)


def _chevauchements(avant, apres):
    """Paires de pièces qui se chevauchent après et ne se chevauchaient pas avant : {(a, b): cases}."""
    base = set()
    for i in range(len(avant)):
        for k in range(i + 1, len(avant)):
            if avant[i][2] & avant[k][2]:
                base.add((avant[i][0], avant[k][0]))
    out = {}
    for i in range(len(apres)):
        for k in range(i + 1, len(apres)):
            n = len(apres[i][2] & apres[k][2])
            if n and (apres[i][0], apres[k][0]) not in base:
                out[(apres[i][0], apres[k][0])] = n
    return out


def _hors_mur(hexa, pieces):
    out = []
    for nom, o, cells in pieces:
        if nom in ACCROCHEES:
            continue
        marge = _marge(nom)
        e = _ecart(hexa, cells)
        if e < marge - 1e-6:
            out.append((nom, e, marge))
    return out


def variantes(ref):
    plan = ref["plan.json"]
    hex100 = [tuple(p) for p in plan["enceinte"]["hexagone"]]
    a100 = raster(hex100)
    L = []
    w = L.append
    base = _pieces_ville(plan, hex100)

    # B : tout le fixe à sa place. Chaque côté de l'hexagone ne peut rentrer que de la plus petite marge libre des pièces
    # fixes (moins la marge exigée) ; aucun bâtiment non fixe ne bouge non plus.
    w("== Variante B : tout le fixe à sa place (quartiers 26/27, plateforme, canal, péages, porte sud)")
    ms = murs(hex100)
    reculs = []
    for i, m in enumerate(ms):
        a, b = hex100[i], hex100[(i + 1) % len(hex100)]
        best, qui = math.inf, None
        for nom, o, cells in base:
            if nom in ACCROCHEES:
                continue
            d = _ecart(m, cells) - _marge(nom)
            if d < best:
                best, qui = d, nom
        reculs.append(max(0.0, best))
        w(f"  côté {fmt(a)}-{fmt(b)} : peut rentrer de {num(max(0.0, best))} blocs au plus (bloqué par {qui})")
    # Hexagone B : chaque côté décalé vers l'intérieur de son recul, sommets = intersections des côtés voisins.
    dec = []
    for m, rcl in zip(ms, reculs):
        dec.append(((m.a[0] + rcl * m.nx, m.a[1] + rcl * m.nz), (m.b[0] + rcl * m.nx, m.b[1] + rcl * m.nz)))
    hexb = [inter(*dec[i - 1], *dec[i]) for i in range(len(dec))]
    ab = raster(hexb)
    w(f"  aire au mieux : {ab} blocs², soit {ab / a100:.1%} du 100 % (cible 80 % ± 3) : la cible est hors d'atteinte")
    w("  sans redessiner au moins une pièce fixe. Les quartiers 26/27 vont du V jusqu'à 7 blocs des murs latéraux et")
    w("  sud : ils remplissent tout l'espace entre la ville et le rempart, c'est là que se prendrait la surface.")
    w("")

    # C : enceinte ×0,89 autour du centre de l'emprise ; le fixe est rapproché par homothétie (son centre suit, sa forme
    # ne change pas) ; le reste (boutiques, maisons, places) reste à sa place, comme le demande la fiche.
    cx, cz = CENTRE_HOMOTHETIE
    hexc = [(cx + K_HOMOTHETIE * (x - cx), cz + K_HOMOTHETIE * (z - cz)) for x, z in hex100]
    ac = raster(hexc)
    xs = [p[0] for p in hexc]
    zs = [p[1] for p in hexc]
    w(f"== Variante C : enceinte ×{str(K_HOMOTHETIE).replace('.', ',')} autour de {fmt(CENTRE_HOMOTHETIE)}, fixe rapproché par homothétie, forme gardée")
    w(f"  hexagone {' '.join(fmt(p) for p in hexc)}")
    w(f"  emprise {num(max(xs) - min(xs))} × {num(max(zs) - min(zs))} blocs ; aire {ac} blocs², soit {ac / a100:.1%} du 100 %")
    apres, deplace = _homothetie(base, _fixe)
    w("  pièces fixes rapprochées (translation, forme identique) :")
    for nom, (dx, dz) in deplace.items():
        w(f"    {nom} : translation {fmt((dx, dz))}")
    hors = _hors_mur(hexc, apres)
    w(f"  pièces qui sortent du nouveau rempart ou passent sous leur marge : {len(hors)}")
    for nom, e, marge in hors:
        w(f"    {nom} : à {num(e)} de l'axe du mur (marge exigée {marge})")
    ch = _chevauchements(base, apres)
    w(f"  chevauchements nouveaux entre pièces : {len(ch)}")
    for (a, b), n in sorted(ch.items(), key=lambda kv: -kv[1]):
        w(f"    {a} / {b} : {n} cases")
    w("  Un seul de ces défauts suffit à dire qu'il faudrait redessiner une pièce fixe ou déplacer des boutiques.")
    w("")

    # C' : homothétie de tout le plan (centres de toutes les pièces ×0,89, formes gardées).
    w("== Variante C' : même enceinte, TOUTES les pièces rapprochées par homothétie (boutiques comprises), formes gardées")
    tout, _ = _homothetie(base, lambda nom: True)
    hors = _hors_mur(hexc, tout)
    ch = _chevauchements(base, tout)
    w(f"  pièces hors du rempart ou sous leur marge : {len(hors)} ; chevauchements nouveaux : {len(ch)}")
    for nom, e, marge in hors:
        w(f"    hors mur : {nom} à {num(e)} (marge {marge})")
    for (a, b), n in sorted(ch.items(), key=lambda kv: -kv[1]):
        w(f"    {a} / {b} : {n} cases")
    return "\n".join(L) + "\n"


# ---------------------------------------------------------------- programme


# ---------------------------------------------------------------- retouches après la réduction (R14)

# Chaque retouche : {"fichier", "op" : remplace | insere | supprime, "chemin" : liste de clés de dict ou de
# {"id"|"name": …} pour un élément de liste, "valeur", et pour insere : "apres" (clé ou {"id"|"name": …} qui précède,
# null = en tête) et "cle" (dans un dict)}. Ordre : celui où elles ont été faites (B2a, puis cite-retouches-1).
RETOUCHES = json.loads(r"""[
  {"fichier": "plan.json", "op": "insere", "chemin": ["elements"], "apres": {"name": "Étals du marché"}, "valeur": {"ref": 10, "name": "Étals de la fontaine", "kind": "marche", "y": 78, "ring": [0, 0, 18, 25]}},
  {"fichier": "plan.json", "op": "insere", "chemin": ["elements"], "apres": {"name": "Stand de tir à l'arc"}, "valeur": {"ref": 10, "name": "Entrepôts de la Couronne", "kind": "batiment", "y": 76, "rect": [9, 61, 27, 77]}},
  {"fichier": "plan.json", "op": "remplace", "chemin": ["elements", {"name": "Étals du marché"}], "valeur": {"ref": 10, "name": "Étals du marché", "kind": "place", "y": 78, "arc": [0, -140, 144, 149, 60, 120]}},
  {"fichier": "plan-circulation.json", "op": "supprime", "chemin": ["chemins", {"id": "allee_stand_de_tir_a_l_arc"}]},
  {"fichier": "plan-circulation.json", "op": "insere", "chemin": ["chemins"], "apres": {"id": "acces_quartier_est_bas"}, "valeur": {"id": "allee_entrepots_de_la_couronne", "rang": 3, "line": [[5, 69], [9, 69]], "largeur": 3, "fin": "entree:entrepots_de_la_couronne", "pourquoi": "de la chaussée à la porte charretière des Entrepôts, par-dessus la rigole"}},
  {"fichier": "plan-circulation.json", "op": "insere", "chemin": ["chemins"], "apres": {"id": "allee_entrepots_de_la_couronne"}, "valeur": {"id": "passage_du_stand_de_tir", "rang": 3, "line": [[5, 58.5], [52.5, 58.5], [55.5, 55.5]], "largeur": 3, "pourquoi": "cite-retouches-1 : passage de 3 blocs le long du bord nord du lot partagé (z 57…59), de l'axe sud à la diagonale SE, devant la porte du stand de tir fermé ; une rangée (z 60) le sépare des Entrepôts, pour que ceux-ci regardent l'axe sud"}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["chemins", {"id": "anneau_fontaine"}], "valeur": {"id": "anneau_fontaine", "rang": 2, "line": [[-82, -16], [-84, -2], [-63, -2], [-56, 5], [-34, 8.5], [-26, 9.5], [-24, 27], [24, 27], [26, 9.5], [34, 8.5], [56, 5], [63, -2], [84, -2], [82, -16]], "largeur": 4, "pourquoi": "fer à cheval au sud de la fontaine, entre les étals et les quatre grands bâtiments ; il ouvre devant la taverne et la banque et rejoint le croissant à ses deux pointes ; B2a : le bas du fer à cheval passe de z 19 à z 27, sur les anciens parvis de l'HdV et du casino, pour laisser la place aux étals de la fontaine"}},
  {"fichier": "plan-circulation.json", "op": "insere", "chemin": ["places"], "apres": {"id": "parvis_casino"}, "valeur": {"id": "abords_sud_fontaine", "poly": [[-27.75, 14.0], [-19.97, 14.0], [-19.91, 14.44], [-19.81, 14.87], [-19.65, 15.28], [-19.44, 15.67], [-19.18, 16.03], [-18.88, 16.36], [-18.54, 16.64], [-18.17, 16.88], [-17.77, 17.07], [-17.35, 17.21], [-16.91, 17.29], [-16.47, 17.32], [-16.03, 17.29], [-15.59, 17.21], [-15.17, 17.07], [-14.77, 16.88], [-14.4, 16.64], [-14.06, 16.36], [-13.76, 16.03], [-13.5, 15.67], [-13.29, 15.28], [-13.13, 14.87], [-13.03, 14.44], [-12.97, 14.0], [-10.09, 14.0], [-10.09, 15.48], [-9.18, 15.6], [-8.34, 15.95], [-7.62, 16.51], [-7.06, 17.23], [-6.71, 18.07], [-6.59, 18.98], [-6.71, 19.89], [-7.06, 20.73], [-7.62, 21.45], [-8.34, 22.01], [-9.18, 22.36], [-10.09, 22.48], [-11.0, 22.36], [-11.84, 22.01], [-12.56, 21.45], [-13.12, 20.73], [-13.47, 19.89], [-13.59, 18.98], [-13.47, 18.07], [-13.12, 17.23], [-12.56, 16.51], [-11.84, 15.95], [-11.0, 15.6], [-10.09, 15.48], [-10.09, 14.0], [10.09, 14.0], [10.09, 15.48], [11.0, 15.6], [11.84, 15.95], [12.56, 16.51], [13.12, 17.23], [13.47, 18.07], [13.59, 18.98], [13.47, 19.89], [13.12, 20.73], [12.56, 21.45], [11.84, 22.01], [11.0, 22.36], [10.09, 22.48], [9.18, 22.36], [8.34, 22.01], [7.62, 21.45], [7.06, 20.73], [6.71, 19.89], [6.59, 18.98], [6.71, 18.07], [7.06, 17.23], [7.62, 16.51], [8.34, 15.95], [9.18, 15.6], [10.09, 15.48], [10.09, 14.0], [12.97, 14.0], [13.03, 14.44], [13.13, 14.87], [13.29, 15.28], [13.5, 15.67], [13.76, 16.03], [14.06, 16.36], [14.4, 16.64], [14.77, 16.88], [15.17, 17.07], [15.59, 17.21], [16.03, 17.29], [16.47, 17.32], [16.91, 17.29], [17.35, 17.21], [17.77, 17.07], [18.17, 16.88], [18.54, 16.64], [18.88, 16.36], [19.18, 16.03], [19.44, 15.67], [19.65, 15.28], [19.81, 14.87], [19.91, 14.44], [19.97, 14.0], [27.75, 14.0], [27.75, 30.0], [-13, 30.0], [-13, 29], [-26, 29], [-26, 30.0], [-27.75, 30.0]], "degagee": true, "pourquoi": "B2a : anciennes emprises des parvis de l'HdV et du casino, place pavée au sud de la fontaine (x -27,5…27,5, z 14…30), moins les étals du sud et un bloc autour, et le bord du puits ; le bas d'anneau_fontaine passe dessus"}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["places", {"id": "parvis_hdv"}], "valeur": {"id": "parvis_hdv", "rect": [36, 8, 53, 12], "degagee": true, "pourquoi": "devant la façade nord de l'Hôtel des Ventes, entre anneau_fontaine et la porte (B2a)"}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["places", {"id": "parvis_casino"}], "valeur": {"id": "parvis_casino", "rect": [-53, 8, -36, 12], "degagee": true, "pourquoi": "devant la façade nord du casino, entre anneau_fontaine et la porte (B2a)"}},
  {"fichier": "plan-circulation.json", "op": "supprime", "chemin": ["ponts", {"id": "dalle_stand_de_tir_a_l_arc"}]},
  {"fichier": "plan-circulation.json", "op": "insere", "chemin": ["ponts"], "apres": null, "valeur": {"id": "dalle_entrepots_de_la_couronne", "rect": [6, 67, 9, 71], "pourquoi": "pont-dalle sur la rigole (variante rigole)"}},
  {"fichier": "plan-circulation.json", "op": "insere", "chemin": ["ponts"], "apres": {"id": "dalle_entrepots_de_la_couronne"}, "valeur": {"id": "dalle_passage_du_stand_de_tir", "rect": [6, 57, 9, 60], "pourquoi": "pont-dalle sur la rigole (variante rigole), à l'entrée du passage du stand de tir"}},
  {"fichier": "plan-circulation.json", "op": "supprime", "chemin": ["degages", {"id": "parvis_stand_de_tir_a_l_arc"}]},
  {"fichier": "plan-circulation.json", "op": "insere", "chemin": ["degages"], "apres": null, "valeur": {"id": "parvis_entrepots_de_la_couronne", "rect": [5, 67, 9, 71]}},
  {"fichier": "plan-circulation.json", "op": "insere", "chemin": ["batiments"], "apres": "etals_du_marche", "cle": "etals_de_la_fontaine", "valeur": {"categorie": "service", "deplace": null, "pourquoi": "anneau d'étals autour de la fontaine (B2a, capture 10) : 8 étals de 5 blocs, trois par arc au sud (18°, 40°, 62° et symétriques), un par arc au nord (231°, 309°, rapprochés à r 20,6 pour que leur 5 × 5 tourné reste hors du Canal du Croissant), entre Rue du Croissant et canal, comptoir tourné vers la fontaine ; les allées N, S, E et O restent libres", "lots": [{"id": "etal_fruits", "circle": [20.45, 6.64, 2.5], "porte": [18.07, 5.87], "facade": "vers la fontaine", "regarde": "fontaine"}, {"id": "etal_legumes", "circle": [16.47, 13.82, 2.5], "porte": [14.55, 12.21], "facade": "vers la fontaine", "regarde": "fontaine"}, {"id": "etal_fromages", "circle": [10.09, 18.98, 2.5], "porte": [8.92, 16.78], "facade": "vers la fontaine", "regarde": "fontaine"}, {"id": "etal_viande", "circle": [-10.09, 18.98, 2.5], "porte": [-8.92, 16.78], "facade": "vers la fontaine", "regarde": "fontaine"}, {"id": "etal_volaille", "circle": [-16.47, 13.82, 2.5], "porte": [-14.55, 12.21], "facade": "vers la fontaine", "regarde": "fontaine"}, {"id": "etal_poissons", "circle": [-20.45, 6.64, 2.5], "porte": [-18.07, 5.87], "facade": "vers la fontaine", "regarde": "fontaine"}, {"id": "etal_epices", "circle": [-12.96, -16.01, 2.5], "porte": [-11.39, -14.07], "facade": "vers la fontaine", "regarde": "fontaine"}, {"id": "etal_pain", "circle": [12.96, -16.01, 2.5], "porte": [11.39, -14.07], "facade": "vers la fontaine", "regarde": "fontaine"}]}},
  {"fichier": "plan-circulation.json", "op": "insere", "chemin": ["batiments"], "apres": "stand_de_tir_a_l_arc", "cle": "entrepots_de_la_couronne", "valeur": {"categorie": "service", "porte": [9, 69], "facade": "ouest", "regarde": "axe_sud", "porte_batiment": [11, 69], "pourquoi_porte_batiment": "porte charretière dans le mur de façade, deux blocs en retrait du bord : les caisses empilées et l'enseigne sont devant (cite-retouches-1, T6)", "deplace": null, "pourquoi": "cite-retouches-1 : bâtiment des caisses (ex-Marché impérial), à l'avant du lot du stand de tir, porte charretière sur l'axe sud"}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "palais_imperial"], "valeur": {"porte": [0, -190], "facade": "sud", "regarde": "avenue", "porte_batiment": [0, -211], "pourquoi_porte_batiment": "porte du palais au fond de la cour d'honneur ; le portail de la cour reste, zone réservée (relevée sur la ville générée)", "deplace": null, "pourquoi_porte": "porte d'honneur sur l'avenue, inchangée", "pourquoi_categorie": "sans catégorie : élément réservé (zone palais), hors du hub et sans fiche concept"}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "banque_imperiale"], "valeur": {"categorie": "service", "porte": [78.5, 0], "facade": "nord", "regarde": "anneau_fontaine", "porte_batiment": [78.5, 4], "pourquoi_porte_batiment": "au fond du portique, en haut des marches du podium (concept 1 : 4 blocs de retrait)", "deplace": null}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "hotel_des_ventes"], "valeur": {"categorie": "service", "porte": [44.5, 12], "facade": "nord", "regarde": "parvis_hdv", "entree_ouverte": true, "pourquoi_entree_ouverte": "l'arche de la halle ouverte, sans porte (concept 2)", "deplace": null}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "etals_du_marche"], "valeur": {"deplace": null, "pourquoi": "arc du croissant (place/Marche.java) : il ne porte plus d'étals (B2a), seulement le décor du croissant (promenade, bannières, îlots, lampadaires) ; les étals sont autour de la fontaine (etals_de_la_fontaine)", "lots": []}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "casino"], "valeur": {"categorie": "service", "porte": [-45.5, 12], "facade": "nord", "regarde": "parvis_casino", "porte_batiment": [-45.5, 16], "pourquoi_porte_batiment": "sous le dais, entre les deux dés (concept 3 : 4 blocs de retrait)", "deplace": null}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "taverne_auberge"], "valeur": {"categorie": "service", "porte": [-78.5, 0], "facade": "nord", "regarde": "anneau_fontaine", "porte_batiment": [-78.5, 4], "pourquoi_porte_batiment": "au fond du tonneau-porche, la porte de la salle (relevée sur la ville générée : 4 blocs de retrait)", "deplace": null}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "eglise_et_clocher_portails"], "valeur": {"categorie": "service", "porte": [-32, -56], "facade": "sud", "regarde": "parvis_eglise", "porte_batiment": [-31.5, -60], "pourquoi_porte_batiment": "le portail de la façade, en haut du perron (4 blocs de retrait) : le battant intérieur est du portail à quatre battants (x -32), dans l'axe de l'entrée de la parcelle et de la descente du perron", "deplace": null}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "enchanteur"], "valeur": {"categorie": "boutique", "porte": [94, 41], "facade": "ouest", "regarde": "rue_des_jardins", "porte_batiment": [98, 41], "pourquoi_porte_batiment": "porte centrée sous le livre (concept 9 : 4 blocs de retrait)", "deplace": null}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "tour_du_mage"], "valeur": {"categorie": "boutique", "porte": [104, 88], "facade": "ouest", "regarde": "diagonale_se", "porte_batiment": [106, 88], "pourquoi_porte_batiment": "porte en ogive au pied de la tour, face à l'allée (concept 8 : 2 blocs de retrait)", "deplace": {"circle": [114, 88, 10], "y": 74}}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "atelier_d_armes"], "valeur": {"categorie": "boutique", "porte": [96, 103.5], "facade": "est", "regarde": "diagonale_se", "porte_batiment": [91, 103.5], "pourquoi_porte_batiment": "porte centrée, vitrine des deux côtés (Q14, concept 7 : 5 blocs de retrait)", "deplace": {"rect": [66, 92, 96, 115], "y": 73}}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "maisons_a_colombages_sud_ouest"], "valeur": {"categorie": "maison", "deplace": {"poly": [[-98, 57], [-73, 57], [-73, 73], [-98, 73]], "y": 78}, "pourquoi": "quitte la porte sud (recouvrement avec la barbacane) pour l'ancienne place de la forge", "lots": [{"id": "m1", "rect": [-98, 59, -86, 73], "facade": "sud", "porte": [-92, 73], "regarde": "allee_puits_des_voeux", "porte_batiment": [-92.5, 72], "pourquoi_porte_batiment": "porte de la maison au fond de sa cour, derrière l'ouverture de la clôture (relevée sur la ville générée)"}, {"id": "m2", "rect": [-86, 59, -74, 73], "facade": "sud", "porte": [-80, 73], "regarde": "allee_puits_des_voeux", "porte_batiment": [-80.5, 71], "pourquoi_porte_batiment": "porte de la maison au fond de sa cour, derrière l'ouverture de la clôture (relevée sur la ville générée)"}]}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "maisons_a_colombages_sud_est"], "valeur": {"categorie": "maison", "deplace": {"poly": [[-105, 30], [-80, 30], [-80, 50], [-105, 50]], "y": 80}, "pourquoi": "quitte l'axe sud pour l'ancienne place du bazar", "lots": [{"id": "m1", "rect": [-105, 36, -93, 50], "facade": "sud", "porte": [-99, 50], "regarde": "ruelle_bazar", "porte_batiment": [-99.5, 49], "pourquoi_porte_batiment": "porte de la maison au fond de sa cour, derrière l'ouverture de la clôture (relevée sur la ville générée)"}, {"id": "m2", "rect": [-93, 36, -81, 50], "facade": "sud", "porte": [-87, 50], "regarde": "ruelle_bazar", "porte_batiment": [-87.5, 48], "pourquoi_porte_batiment": "porte de la maison au fond de sa cour, derrière l'ouverture de la clôture (relevée sur la ville générée)"}]}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "maisons_a_colombages_ouest"], "valeur": {"categorie": "maison", "deplace": null, "pourquoi": "reste en place ; une venelle et la boucle le traversent pour que chaque maison ait sa porte sur un chemin. Cité 80 % : m3, trop près de la tour SO, passe sur l'emprise de la rangée retirée (maisons_a_colombages_ancienne_rangee)", "lots": [{"id": "m1", "rect": [-111, 77, -98, 89], "facade": "est", "porte": [-98, 83], "regarde": "venelle_des_colombages", "porte_batiment": [-100, 83.5], "pourquoi_porte_batiment": "porte de la maison au fond de sa cour, derrière l'ouverture de la clôture (relevée sur la ville générée)"}, {"id": "m2", "rect": [-124, 77, -111, 89], "facade": "sud", "porte": [-117.5, 89], "regarde": "boucle_des_colombages", "porte_batiment": [-117.5, 87], "pourquoi_porte_batiment": "porte de la maison au fond de sa cour, derrière l'ouverture de la clôture (relevée sur la ville générée)"}]}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "maisons_a_colombages_ancienne_rangee"], "valeur": {"categorie": "maison", "deplace": null, "pourquoi": "cité 80 % : le lot m3 des maisons ouest, à 14,6 blocs du centre de la nouvelle tour SO, passe sur l'emprise de la rangée retirée ; même taille, porte à l'ouest sur diagonale_so (seule rue à cet endroit), y de la rangée", "lots": [{"id": "m3", "rect": [-59, 62, -47, 72], "facade": "ouest", "porte": [-59, 67], "regarde": "diagonale_so", "porte_batiment": [-57, 66.5], "pourquoi_porte_batiment": "porte de la maison au fond de sa cour, derrière l'ouverture de la clôture (relevée sur la ville générée)"}]}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "forge"], "valeur": {"categorie": "boutique", "porte": [-7, 66.5], "facade": "est", "regarde": "axe_sud", "entree_ouverte": true, "pourquoi_entree_ouverte": "la baie ouverte sur la forge, sans porte (concept 5)", "deplace": {"rect": [-32, 57, -7, 76], "y": 75}}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "apothicaire"], "valeur": {"categorie": "boutique", "porte": [-7, 87.0], "facade": "est", "regarde": "axe_sud", "porte_batiment": [-11, 87], "pourquoi_porte_batiment": "porte centrée, vitrine des deux côtés (Q14, concept 10 : 4 blocs de retrait)", "deplace": {"rect": [-25, 78, -7, 96], "y": 74}}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "ecuries"], "valeur": {"categorie": "service", "porte": [-7, 112.0], "facade": "est", "regarde": "axe_sud", "porte_batiment": [-17, 112], "pourquoi_porte_batiment": "la porte charretière, derrière l'enclos côté rue (concept 6 : 10 blocs de retrait)", "deplace": {"rect": [-43, 100, -7, 124], "y": 72}}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "stand_de_tir_a_l_arc"], "valeur": {"categorie": "service", "porte": [50.5, 60], "facade": "nord", "regarde": "passage_du_stand_de_tir", "porte_decentree": true, "pourquoi_porte": "le hall du stand fermé est au bout est, la piste de tir occupe le reste ; la porte donne sur le passage le long du bord nord", "porte_batiment": [50.5, 61], "pourquoi_porte_batiment": "porte du hall, un bloc en retrait du bord du lot (cite-retouches-1, T6)", "deplace": {"rect": [27, 60, 54, 77], "y": 76}, "pourquoi": "cite-retouches-1 : le stand devient un bâtiment fermé (plus de champ de 30 blocs en plein air) ; il garde l'arrière du lot [9,57,54,77], les Entrepôts de la Couronne prennent l'avant sur l'axe sud, un passage de 3 blocs longe le bord nord"}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "bijouterie"], "valeur": {"categorie": "boutique", "porte": [9, 90.5], "facade": "ouest", "regarde": "axe_sud", "porte_batiment": [11, 90.5], "pourquoi_porte_batiment": "porte centrée de la façade vitrée (concept 12 : 2 blocs de retrait)", "deplace": {"rect": [9, 83, 24, 98], "y": 74}}},
  {"fichier": "plan-circulation.json", "op": "remplace", "chemin": ["batiments", "bazar"], "valeur": {"categorie": "boutique", "porte": [9, 109.0], "facade": "ouest", "regarde": "axe_sud", "porte_batiment": [16, 109], "pourquoi_porte_batiment": "sous la tente centrale, contre le bâtiment en retrait (concept 11 : tentes de 7 en saillie)", "deplace": {"rect": [9, 99, 34, 119], "y": 74}}}
]""")


def _trouve(lst, cle):
    k, v = next(iter(cle.items()))
    for n, o in enumerate(lst):
        if isinstance(o, dict) and o.get(k) == v:
            return n
    raise KeyError(f"retouche : {k} = {v!r} absent")


def _suivre(data, chemin):
    for pas in chemin:
        data = data[_trouve(data, pas)] if isinstance(pas, dict) else data[pas]
    return data


def retoucher(out):
    """Rejoue RETOUCHES sur les JSON calculés (en place)."""
    for r in RETOUCHES:
        doc = out[r["fichier"]]
        op, chemin = r["op"], r["chemin"]
        if op == "insere":
            cible = _suivre(doc, chemin)
            apres = r.get("apres")
            if isinstance(cible, list):
                cible.insert(0 if apres is None else _trouve(cible, apres) + 1, copy.deepcopy(r["valeur"]))
            else:
                items = list(cible.items())
                at = 0 if apres is None else [k for k, _ in items].index(apres) + 1
                items.insert(at, (r["cle"], copy.deepcopy(r["valeur"])))
                cible.clear()
                cible.update(items)
            continue
        parent, last = _suivre(doc, chemin[:-1]), chemin[-1]
        index = _trouve(parent, last) if isinstance(last, dict) else last
        if op == "remplace":
            parent[index] = copy.deepcopy(r["valeur"])
        elif op == "supprime":
            del parent[index]
        else:
            raise ValueError(f"retouche inconnue : {op}")


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--verifier", action="store_true", help="recalcule et compare, n'écrit rien")
    ap.add_argument("--variantes", action="store_true",
                    help="chiffre les variantes B (fixe en place) et C (×0,89, fixe rapproché), n'écrit rien")
    args = ap.parse_args(argv)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")

    ref = lire_reference()
    if args.variantes:
        sys.path.insert(0, str(HERE))
        print(variantes(ref), end="")
        return 0
    j = Journal()
    out, info = reduire(ref, j)
    rap, ratio = rapport(ref, out, info, j)
    retoucher(out)
    for nom in ECRITS:
        texte(nom, out[nom])  # sérialisable
    if any(RANGEE in texte(n, out[n]) for n in ECRITS):
        j.erreurs.append(f"{RANGEE} encore présent dans un JSON")
    attendus = {RES / n: texte(n, out[n]) for n in ECRITS}
    attendus[RAPPORT] = rap

    print(f"aire 100 % : {info['a100']} blocs² ; aire 80 % : {info['a80']} blocs² ; ratio {ratio:.4f}")
    code = 0
    if not (RATIO_MIN <= ratio <= RATIO_MAX):
        print(f"ÉCHEC : ratio hors de [{RATIO_MIN} ; {RATIO_MAX}]")
        code = 1
    for e in j.erreurs:
        print(f"ÉCHEC : {e}")
        code = 1
    if args.verifier:
        for path, txt in attendus.items():
            cur = path.read_text(encoding="utf-8").replace("\r\n", "\n") if path.is_file() else None
            if cur != txt:
                print(f"DIFFÉRENT : {path.relative_to(HERE.parents[2])} n'est pas ce que le script produit")
                code = 1
        print("VÉRIFICATION : " + ("OK, les JSON et le rapport du dépôt sont ceux du script" if code == 0 else "ÉCHEC"))
        return code
    for path, txt in attendus.items():
        cur = path.read_text(encoding="utf-8").replace("\r\n", "\n") if path.is_file() else None
        if cur != txt:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(txt, encoding="utf-8", newline="\n")
            print(f"écrit : {path.relative_to(HERE.parents[2])}")
    return code


if __name__ == "__main__":
    sys.exit(main())
