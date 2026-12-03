"""Rendus vus du ciel du plan logique de la cité impériale (chantier A, conception §2 L4 et §7 critères 1 et 2).

python mod/tools/cite_imperiale/render_plan_logique.py
  -> mod/docs/img/cite-plan-logique.png         vue entière numérotée, variante d'eau « rigole » (encart : « suppression »)
  -> mod/docs/img/cite-plan-logique-centre.png  le hub (rue sud, fontaine, place), l'église et l'hôtel de ville, noms écrits
  -> mod/docs/img/cite-plan-logique-palais.png  la zone palais (question 7) : bras, ponts, Bassin haut, avenue, terrasse
  -> mod/docs/img/cite-plan-logique-avant.png   le plan actuel, une croix rouge numérotée par défaut de --avant

Les données passent par check_plan_logique.py (load_sources, Model, run) : le rendu montre exactement ce que le
contrôleur contrôle, déplacements, remplacements et variante d'eau compris. La variante rendue n'est pas un choix :
c'est la question 2 réservée à Duncan.
"""
import math
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import check_plan_logique as cpl  # noqa: E402

OUT = HERE.parents[1] / "docs" / "img"

FULL = (-285, -320, 285, 215)
# Le centre monte jusqu'à l'église, au tableau des groupes et à la parcelle de l'hôtel de ville (questions 12, 13, 15).
CENTRE = (-128, -108, 128, 148)
# La zone palais de la question 7 : bras, ponts sur le Canal du palais, Bassin haut, avenue, terrasse.
# L'îlot résidentiel sud-ouest : maisons ouest, SO et SE, rangée, ruelles et venelles.
LOTS = (-140, 26, -40, 112)
PALAIS = (-70, -262, 70, -96)

# Une couleur par sens, sans deux teintes voisines : les chemins en blanc cerné (rang 2 cerné foncé, rang 3 fin),
# les places en sable, les routes gardées en gris-bleu, les ponts en bois sombre cerné clair, les bâtiments à
# classer en rose. Les bruns proches de l'ancienne palette confondaient maisons, ruelles sans catégorie et ponts.
COL = {
    "dehors": (92, 140, 70), "sol": (184, 180, 166), "mur": (55, 52, 56), "eau": (110, 180, 230), "fleuve": (40, 130, 200),
    "rigole": (20, 90, 190), "place": (236, 208, 140), "pont": (62, 40, 24), "pont_bord": (240, 214, 160),
    "hub": (150, 40, 150),
    "rang1": (226, 170, 30), "rang1_bord": (140, 96, 10), "rang2": (255, 255, 255), "rang2_bord": (60, 60, 60),
    "rang3": (255, 255, 255), "rang3_bord": (130, 130, 130), "route": (160, 176, 198), "route_trait": (70, 84, 110),
    "hachure": (40, 40, 40), "texte": (20, 20, 20), "croix": (220, 20, 20),
}
CAT = {
    "boutique": (232, 122, 40), "service": (120, 70, 175), "maison": (150, 100, 60), "parcelle_hutte": (250, 250, 250),
    "batiment": (240, 140, 200), "porte_ville": (60, 60, 64), "decor": (55, 120, 55), "zone_libre": (226, 226, 204),
    "plateforme": (190, 120, 120), "escalier": (240, 240, 236), "place": COL["place"], "pont": COL["pont"],
    "marche": (232, 160, 100), "palais": (170, 30, 45),
}
CAT_NOM = {"boutique": "boutique", "service": "service", "maison": "maisons", "parcelle_hutte": "parcelle",
           "batiment": "non classé", "porte_ville": "porte", "palais": "palais"}
FOND_KINDS = ("zone_libre", "plateforme", "escalier", "place", "marche", "pont")


def font(size, bold=False):
    for name in (("arialbd.ttf" if bold else "arial.ttf"), "DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            pass
    return ImageFont.load_default()


class Vue:
    """Un cadre (x0, z0, x1, z1) en blocs, une échelle en pixels par bloc."""

    def __init__(self, frame, s):
        self.x0, self.z0, self.x1, self.z1 = frame
        self.s = s
        self.w, self.h = int((self.x1 - self.x0) * s), int((self.z1 - self.z0) * s)

    def P(self, x, z):
        return ((x - self.x0) * self.s, (z - self.z0) * self.s)

    def pts(self, pts):
        return [self.P(x, z) for x, z in pts]

    def inside(self, x, z):
        return self.x0 <= x <= self.x1 and self.z0 <= z <= self.z1


def arc_poly(v):
    cx, cz, r1, r2, a0, a1 = v
    steps = [a0 + (a1 - a0) * i / 48 for i in range(49)]
    pt = lambda r, a: [cx + r * math.cos(math.radians(a)), cz + r * math.sin(math.radians(a))]
    return [pt(r2, a) for a in steps] + [pt(r1, a) for a in reversed(steps)]


def band(d, v, pts, width, fill, butt=False, min_px=1):
    w = max(min_px, int(round(width * v.s)))
    xy = v.pts(pts)
    if len(xy) == 1:
        xy = xy * 2
    d.line(xy, fill=fill, width=w, joint="curve")
    if not butt:
        r = w / 2
        for x, y in xy:
            d.ellipse([x - r, y - r, x + r, y + r], fill=fill)


def fill_shape(d, v, shape, fill, outline=None, width=1):
    k, a = shape.kind, shape.v
    if k == "rect":
        d.rectangle([*v.P(a[0], a[1]), *v.P(a[2], a[3])], fill=fill, outline=outline, width=width)
    elif k == "circle":
        d.ellipse([*v.P(a[0] - a[2], a[1] - a[2]), *v.P(a[0] + a[2], a[1] + a[2])], fill=fill, outline=outline, width=width)
    elif k == "ring":
        r = (a[2] + a[3]) / 2
        d.ellipse([*v.P(a[0] - r, a[1] - r), *v.P(a[0] + r, a[1] + r)], outline=fill, width=max(1, int((a[3] - a[2]) * v.s)))
    elif k == "arc":
        d.polygon(v.pts(arc_poly(a)), fill=fill, outline=outline, width=width)
    elif k == "poly":
        d.polygon(v.pts(shape.pts), fill=fill, outline=outline, width=width)
    elif k == "band":
        if outline is not None:
            band(d, v, shape.pts, shape.width + 2 * width / v.s, outline, shape.butt)
        band(d, v, shape.pts, shape.width, fill, shape.butt)


def outline_shape(d, v, shape, color, width=1):
    k, a = shape.kind, shape.v
    if k == "rect":
        d.rectangle([*v.P(a[0], a[1]), *v.P(a[2], a[3])], outline=color, width=width)
    elif k == "circle":
        d.ellipse([*v.P(a[0] - a[2], a[1] - a[2]), *v.P(a[0] + a[2], a[1] + a[2])], outline=color, width=width)
    elif k in ("poly", "arc"):
        pts = v.pts(shape.pts if k == "poly" else arc_poly(a))
        d.line(pts + [pts[0]], fill=color, width=width)


def centre_of(shape):
    if shape.kind in ("rect", "circle", "ring", "arc"):
        if shape.kind == "arc":
            cx, cz, r1, r2, a0, a1 = shape.v
            a = math.radians((a0 + a1) / 2)
            return cx + (r1 + r2) / 2 * math.cos(a), cz + (r1 + r2) / 2 * math.sin(a)
        b = shape.bounds()
        return (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
    pts = shape.pts
    return sum(p[0] for p in pts) / len(pts), sum(p[1] for p in pts) / len(pts)


def hatch(img, v, shapes, color, step=7):
    """Hachures diagonales dans l'union des formes : la zone dégagée, sans obstacle."""
    mask = Image.new("L", img.size, 0)
    md = ImageDraw.Draw(mask)
    for s in shapes:
        fill_shape(md, v, s, 255)
    pat = Image.new("L", img.size, 0)
    pd = ImageDraw.Draw(pat)
    for k in range(-img.size[1], img.size[0], step):
        pd.line([(k, img.size[1]), (k + img.size[1], 0)], fill=200, width=1)
    img.paste(color, mask=ImageChops.multiply(mask, pat))


def arrow(d, v, p, n, length, color, width):
    x0, y0 = v.P(*p)
    x1, y1 = v.P(p[0] + n[0] * length, p[1] + n[1] * length)
    d.line([(x0, y0), (x1, y1)], fill=color, width=width)
    a = math.atan2(y1 - y0, x1 - x0)
    h = max(5, width * 3)
    d.polygon([(x1 + math.cos(a) * h * 0.6, y1 + math.sin(a) * h * 0.6),
               (x1 + math.cos(a + 2.4) * h, y1 + math.sin(a + 2.4) * h),
               (x1 + math.cos(a - 2.4) * h, y1 + math.sin(a - 2.4) * h)], fill=color)


def water_items(sources, avant, variante):
    """L'eau telle que le générateur la poserait, sans le rebord d'un bloc que le contrôleur ajoute."""
    items = []
    for _, root in [("plan.json", sources["plan"])] + list(sources.get("annexes", [])):
        items += [dict(o) for o in root.get("eau", [])]
    if not avant:
        circ = sources.get("circulation") or {}
        for op in circ.get("eaux", {}).get("variantes", {}).get(variante, []):
            target = op.get("remplace") or op.get("supprime")
            if target is not None:
                items = [o for o in items if o.get("name") != target]
            if "supprime" not in op:
                items.append(dict(op))
    return items


# ---------------------------------------------------------------- rendu d'une carte

def render_map(m, sources, v, avant=False, variante="rigole", labels=None, decor=()):
    img = Image.new("RGB", (v.w, v.h), COL["dehors"])
    d = ImageDraw.Draw(img)
    plan = sources["plan"]
    hexa = plan["enceinte"]["hexagone"]
    d.polygon(v.pts(hexa), fill=COL["sol"])

    f = plan.get("fleuve")
    if f:
        band(d, v, f["points"], f["largeur"], COL["fleuve"])

    # Sols et fonds (plateforme, escalier, places, zones libres) sous les chemins.
    # Les sols pavés traversables (terrasse, avenue, sol de la plateforme) sont des fonds, pas des obstacles.
    fonds = [e for e in m.elements.values() if e.kind in FOND_KINDS or e.id in m.traversables]
    fonds.sort(key=lambda e: e.id not in ("plateforme_du_palais", "sol_de_la_plateforme"))
    for e in fonds:
        col = COL["place"] if e.id in m.traversables and e.id != "sol_de_la_plateforme" else CAT.get(e.kind, CAT["zone_libre"])
        fill_shape(d, v, e.shape, col, outline=(150, 140, 120))

    # Enceinte.
    pts = v.pts(hexa)
    d.line(pts + [pts[0]], fill=COL["mur"], width=max(2, int(cpl.WALL_WIDTH * v.s)))
    for t in plan["enceinte"].get("tours", []):
        cx, cz = t["c"]
        r = t["r"] / 2
        d.ellipse([*v.P(cx - r, cz - r), *v.P(cx + r, cz + r)], fill=COL["mur"])
    for w in plan["enceinte"].get("murs_interieurs", []):
        band(d, v, w["line"], 3, COL["mur"])

    # Places, puis chemins par rang décroissant (le rang 1 passe par-dessus tout).
    places = [n for n in m.nodes if n.kind == "place"]
    for n in places:
        fill_shape(d, v, n.shape, COL["place"], outline=(170, 150, 110))
    chemins = [n for n in m.nodes if n.kind == "chemin"]
    # Chaque rang : un liseré d'abord, puis la bande. Rang 2 cerné foncé et épais, rang 3 cerné gris et fin, route
    # gardée en gris-bleu avec un trait central tireté.
    casing = {None: (COL["route_trait"], 1), 3: (COL["rang3_bord"], 1), 2: (COL["rang2_bord"], 2)}
    for rang in (None, 3, 2):
        col_b, px = casing[rang]
        for n in chemins:
            if n.rang == rang:
                band(d, v, n.shape.pts, n.shape.width + 2 * px / v.s, col_b, n.shape.butt)
        fill_c = {None: COL["route"], 3: COL["rang3"], 2: COL["rang2"]}[rang]
        for n in chemins:
            if n.rang == rang:
                band(d, v, n.shape.pts, n.shape.width, fill_c, n.shape.butt)
    for n in chemins:
        if n.rang is None:
            pts = v.pts(n.shape.pts)
            for a, b in zip(pts, pts[1:]):
                dash(d, a, b, COL["route_trait"], 1, 5, 4)
    for n in chemins:
        if n.rang == 1:
            band(d, v, n.shape.pts, n.shape.width + 2 / v.s * 2, COL["rang1_bord"], n.shape.butt)
    for n in chemins:
        if n.rang == 1:
            band(d, v, n.shape.pts, n.shape.width, COL["rang1"], n.shape.butt)
    # L'eau après les sols, places et chemins : peinte dessous, elle disparaissait sous la Grand-rue, l'escalier et les
    # places, et ni les ponts ni les défauts C3 « coupe l'eau sans pont » ne se lisaient. Les ponts passent par-dessus.
    for o in water_items(sources, avant, variante):
        s = cpl.Shape.of(o)
        if s is None:
            continue
        if o.get("nature") == "rigole":
            band(d, v, s.pts, s.width, COL["rigole"], min_px=3)  # trait plein, même à petite échelle
        else:
            fill_shape(d, v, s, COL["eau"])
    for n in m.nodes:
        if n.kind == "pont":
            fill_shape(d, v, n.shape, COL["pont"], outline=COL["pont_bord"], width=2)
    # Places que l'axe de rang 1 traverse (fontaine, terrasse, avenue) : liseré doré, le parcours reste lisible d'un bout
    # à l'autre. La place du Croissant, immense, n'en reçoit pas : l'axe ne fait que la couper.
    r1 = set()
    for n in chemins:
        if n.rang == 1:
            r1 |= n.shape.link_cells()
    for n in places:
        c = n.shape.cells()
        if not avant and not n.degagee and len(c) < 5000 and c & r1:
            outline_shape(d, v, n.shape, COL["rang1_bord"], max(3, int(v.s * 0.8)))

    # Zones dégagées : parvis, places dégagées, volées d'escalier.
    clear = [n.shape for n in m.degages] + [n.shape for n in places if n.degagee]
    clear += [n.shape for n in chemins if n.data.get("escalier")]
    hatch(img, v, clear, COL["hachure"], step=max(5, int(v.s * 2.2)))
    d = ImageDraw.Draw(img)
    for s in clear:
        outline_shape(d, v, s, (60, 60, 60))

    # Centre-ville.
    if not avant and m.circ.get("hub"):
        hp = v.pts(m.circ["hub"])
        for i in range(len(hp)):
            a, b = hp[i], hp[(i + 1) % len(hp)]
            dash(d, a, b, COL["hub"], 2)

    # Ancienne emprise des bâtiments déplacés.
    if not avant:
        for i, e in m.elements.items():
            if m.original[i] is not e.shape:
                outline_shape(d, v, m.original[i], (110, 110, 110), 1)

    # Décor d'abord, bâtiments ensuite : le parvis de l'église recouvrait le tableau des groupes.
    for i, e in sorted(m.elements.items(), key=lambda t: m.categories.get(t[0], "decor") != "decor"):
        if e.kind in FOND_KINDS or e.id in m.traversables or i in m.place_refs:
            continue
        cat = m.categories.get(i, "decor")
        col = CAT["palais"] if i == "palais_imperial" else CAT.get(cat, CAT["batiment"])
        if i in m.lots:  # un groupe loti n'est que son contour : ses venelles le traversent, ses lots sont pleins
            outline_shape(d, v, e.shape, col, 3)
            continue
        fill_shape(d, v, e.shape, col, outline=(30, 30, 30))

    # Portes et façades.
    dot = max(2.5, v.s * 0.9)
    for i, door in m.portes.items():
        e = m.elements.get(i)
        if e is None:
            continue
        n = m.normal(e, door) or cpl.DIRS.get(door.get("facade") or "", None)
        px, pz = door["porte"]
        if n:
            arrow(d, v, (px, pz), n, 7 if v.s < 4 else 5, (20, 20, 20) if not door["deduite"] else (90, 90, 90),
                  max(2, int(v.s * 0.5)))
        x, y = v.P(px, pz)
        if door["deduite"]:
            d.ellipse([x - dot, y - dot, x + dot, y + dot], fill=(255, 255, 255), outline=(60, 60, 60), width=2)
        else:
            d.ellipse([x - dot, y - dot, x + dot, y + dot], fill=(255, 230, 40), outline=(20, 20, 20), width=2)

    if labels == "numeros":
        fn = font(max(11, int(v.s * 4.6)), bold=True)
        r = max(9, int(v.s * 3.8))
        for k, (i, e, cx, cz) in enumerate(batiments_nommes(m, v), 1):
            x, y = v.P(cx, cz)
            d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255), outline=(20, 20, 20), width=2)
            d.text((x, y), str(k), font=fn, fill=COL["texte"], anchor="mm")
    elif labels == "noms":
        fl = font(max(11, int(v.s * 2.1)), bold=True)
        for i, e, cx, cz in batiments_nommes(m, v, decor):
            if i in PETITS:
                rappels(d, v, [(e.name, (cx, cz), PETITS[i])], fl)
                continue
            x, y = v.P(cx, cz)
            d.multiline_text((x, y), wrap(e.name, 16), font=fl, fill=COL["texte"], anchor="mm", align="center",
                             stroke_width=2, stroke_fill=(255, 255, 255))
    return img


# Repères de lecture : (texte, point visé, position du texte), en blocs. Les bras et leurs ponts se chevauchent sur
# quelques blocs : une étiquette posée dessus les masquerait, d'où la ligne de rappel.
RAPPELS_PALAIS = [
    ("Bras ouest (rang 1)", (-7, -154), (-42, -170)),
    ("Pont du bras ouest", (-12, -143), (-45, -120)),
    ("Bras est (rang 1)", (7, -154), (42, -170)),
    ("Pont du bras est", (12, -143), (45, -120)),
    ("Bassin haut", (0, -140), (0, -108)),
    ("Canal du palais", (-50, -146), (-50, -146)),
    ("Canal du palais", (50, -146), (50, -146)),
    ("Avenue du palais (traversable)", (0, -172), (0, -172)),
    ("Terrasse (traversable)", (-32, -138), (-52, -134)),
]
# Bâtiments plus petits que leur nom : étiquette déportée, sinon le nom les recouvre.
PETITS = {"tableau_des_groupes": (-88, -56)}
DECOR_PALAIS = {"labyrinthe_ouest", "verger_est", "belvedere_ouest",
                "belvedere_est", "statue_de_l_empereur", "belvedere_nord_est"}


def rappels(d, v, items, f):
    for text, (ax, az), (tx, tz) in items:
        A, T = v.P(ax, az), v.P(tx, tz)
        if (ax, az) != (tx, tz):
            d.line([A, T], fill=(20, 20, 20), width=2)
            d.ellipse([A[0] - 3, A[1] - 3, A[0] + 3, A[1] + 3], fill=(20, 20, 20))
        d.text(T, text, font=f, fill=COL["texte"], anchor="mm", stroke_width=3, stroke_fill=(255, 255, 255))


def wrap(text, n):
    lines, cur = [], ""
    for w in text.split():
        if cur and len(cur) + 1 + len(w) > n:
            lines.append(cur)
            cur = w
        else:
            cur = f"{cur} {w}".strip()
    return "\n".join(lines + [cur])


def batiments_nommes(m, v, decor=()):
    """Les bâtiments à repérer dans la vue (tout sauf sols et décor), dans l'ordre nord → sud puis ouest → est."""
    out = []
    for i, e in m.elements.items():
        if e.kind in FOND_KINDS or e.id in m.traversables:
            continue
        if getattr(e, "parent", None) is not None or i in m.place_refs:
            continue  # lots (repérés par leur parent) et ruelles (dessinées comme chemins)
        cat = m.categories.get(i, "decor")
        if cat == "decor" and i not in decor:
            continue
        cx, cz = centre_of(e.shape)
        if v.inside(cx, cz):
            out.append((i, e, cx, cz))
    out.sort(key=lambda t: (round(t[3] / 12), t[2]))
    return out


def dash(d, a, b, col, w, on=8, off=6):
    L = math.hypot(b[0] - a[0], b[1] - a[1]) or 1
    t = 0.0
    while t < L:
        t1 = min(L, t + on)
        d.line([(a[0] + (b[0] - a[0]) * t / L, a[1] + (b[1] - a[1]) * t / L),
                (a[0] + (b[0] - a[0]) * t1 / L, a[1] + (b[1] - a[1]) * t1 / L)], fill=col, width=w)
        t += on + off


def cross(d, v, x, z, num, f):
    X, Y = v.P(x, z)
    r = 7
    d.line([(X - r, Y - r), (X + r, Y + r)], fill=(255, 255, 255), width=6)
    d.line([(X - r, Y + r), (X + r, Y - r)], fill=(255, 255, 255), width=6)
    d.line([(X - r, Y - r), (X + r, Y + r)], fill=COL["croix"], width=3)
    d.line([(X - r, Y + r), (X + r, Y - r)], fill=COL["croix"], width=3)
    d.text((X + r + 1, Y - r - 2), str(num), font=f, fill=COL["croix"], stroke_width=2, stroke_fill=(255, 255, 255))


# ---------------------------------------------------------------- légende et assemblages

def legend(d, x, y, f, fb, avant=False):
    d.text((x, y), "Légende", font=fb, fill=COL["texte"])
    y += 28
    rows = []
    if not avant:
        rows += [("band", COL["rang1"], "Rang 1 : porte sud > fontaine > place > escalier > palais"),
                 ("band2", COL["rang2"], "Rang 2 : rues secondaires"),
                 ("band3", COL["rang3"], "Rang 3 : allées (portes, sentiers)")]
    rows += [("band0", COL["route"], "Route existante" + ("" if avant else " gardée telle quelle")),
             ("box", COL["place"], "Place"),
             ("pont", COL["pont"], "Pont" + ("" if avant else " (déclaré)")),
             ("hatch", None, "Zone sans obstacle (volées, paliers, parvis)" if not avant else "Volées de l'escalier"),
             ("box", COL["eau"], "Eau (canaux, bassins)")]
    if not avant:
        rows += [("rigole", COL["rigole"], "Rigole sud (variante « rigole », trait plein)"),
                 ("frame", None, "Cadre d'une vue zoomée"),
                 ("hub", COL["hub"], "Limite du centre-ville (hub)"),
                 ("ghost", None, "Ancienne emprise d'un bâtiment déplacé")]
    if not avant:
        rows.insert(1, ("gold", None, "Place traversée par l'axe de rang 1 (liseré doré)"))
    rows += [("box", CAT["palais"], "Palais impérial"), ("box", CAT["boutique"], "Boutique"), ("box", CAT["service"], "Service"),
             ("box", CAT["maison"], "Maisons"), ("box", CAT["parcelle_hutte"], "Parcelle de huttes"),
             ("box", CAT["batiment"], "Bâtiment sans catégorie (rangée, ruelle, péage)"), ("box", CAT["decor"], "Décor (kiosque, puits, jardin…)")]
    rows += [("door", None, "Porte déduite (Site.entrance) et façade" if avant else "Porte et flèche de façade")]
    if avant:
        rows += [("cross", None, "Défaut trouvé par --avant (numéro : liste)")]
    for kind, col, text in rows:
        if kind.startswith("band"):
            w = {"band": 10, "band2": 8, "band3": 5, "band0": 6}[kind]
            bord = {"band": (COL["rang1_bord"], 4), "band2": (COL["rang2_bord"], 4), "band3": (COL["rang3_bord"], 2),
                    "band0": (COL["route_trait"], 2)}[kind]
            d.line([(x, y + 8), (x + 34, y + 8)], fill=bord[0], width=w + bord[1])
            d.line([(x, y + 8), (x + 34, y + 8)], fill=col, width=w)
            if kind == "band0":
                dash(d, (x, y + 8), (x + 34, y + 8), COL["route_trait"], 1, 5, 4)
        elif kind == "box":
            d.rectangle([x, y, x + 34, y + 16], fill=col, outline=(40, 40, 40))
        elif kind == "pont":
            d.rectangle([x, y, x + 34, y + 16], fill=col, outline=COL["pont_bord"], width=2)
        elif kind == "hatch":
            d.rectangle([x, y, x + 34, y + 16], fill=COL["sol"], outline=(40, 40, 40))
            for k in range(-16, 34, 6):
                d.line([(max(x, x + k), min(y + 16, y + 16 - max(0, -k))), (min(x + 34, x + k + 16), max(y, y + 16 - min(16, 34 - k)))],
                       fill=COL["hachure"], width=1)
        elif kind == "gold":
            d.rectangle([x, y, x + 34, y + 16], fill=COL["place"], outline=COL["rang1_bord"], width=3)
        elif kind == "rigole":
            d.line([(x, y + 8), (x + 34, y + 8)], fill=col, width=3)
        elif kind == "hub":
            dash(d, (x, y + 8), (x + 34, y + 8), col, 2, 6, 4)
        elif kind == "frame":
            d.rectangle([x, y, x + 34, y + 16], outline=(20, 20, 20), width=3)
        elif kind == "ghost":
            d.rectangle([x, y, x + 34, y + 16], outline=(110, 110, 110))
        elif kind == "door":
            d.line([(x + 6, y + 8), (x + 30, y + 8)], fill=(20, 20, 20), width=2)
            d.polygon([(x + 34, y + 8), (x + 27, y + 3), (x + 27, y + 13)], fill=(20, 20, 20))
            fillc = (255, 255, 255) if avant else (255, 230, 40)
            d.ellipse([x + 1, y + 3, x + 11, y + 13], fill=fillc, outline=(20, 20, 20), width=2)
        elif kind == "cross":
            d.line([(x + 10, y), (x + 26, y + 16)], fill=COL["croix"], width=3)
            d.line([(x + 10, y + 16), (x + 26, y)], fill=COL["croix"], width=3)
        d.text((x + 44, y + 1), text, font=f, fill=COL["texte"])
        y += 24
    return y


def panel_suppression(sources, frame, s, f, fb):
    rep = cpl.Report("suppression")
    m = cpl.Model(sources, False, "suppression", rep)
    v = Vue(frame, s)
    img = render_map(m, sources, v, variante="suppression")
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, v.w - 1, v.h - 1], outline=(20, 20, 20), width=2)
    return img


def compose(main, title, subtitle, sources, inset_frame, inset_s, avant=False, index=None):
    """Carte + panneau : titre, légende, encart éventuel, et la liste des numéros de la carte (index) en 2e colonne."""
    f, fb, ft, fs = font(15), font(19, bold=True), font(26, bold=True), font(14)
    PW = 470
    IW = 450 if index else 0
    out = Image.new("RGB", (main.width + PW + IW, max(main.height, 1000)), (250, 248, 242))
    out.paste(main, (0, 0))
    d = ImageDraw.Draw(out)
    x = main.width + 20
    d.text((x, 16), title, font=ft, fill=COL["texte"])
    y = 52
    for line in subtitle:
        d.text((x, y), line, font=f, fill=(70, 70, 70))
        y += 20
    y = legend(d, x, y + 14, f, fb, avant) + 14
    if inset_frame:
        d.text((x, y), "Encart : variante « suppression »", font=fb, fill=COL["texte"])
        d.text((x, y + 24), "(Canal sud supprimé ; question 2 réservée à Duncan)", font=f, fill=(70, 70, 70))
        ins = panel_suppression(sources, inset_frame, inset_s, f, fb)
        out.paste(ins, (x, y + 50))
    if index:
        x = main.width + PW
        d.text((x, 16), "Bâtiments numérotés", font=fb, fill=COL["texte"])
        y = 46
        step = min(22, (out.height - y - 10) // len(index))
        for k, (i, e, cat) in enumerate(index, 1):
            d.ellipse([x, y, x + 18, y + 18], fill=CAT["palais"] if i == "palais_imperial" else CAT.get(cat, CAT["batiment"]),
                      outline=(20, 20, 20))
            txt = f"{k}. {e.name} ({CAT_NOM.get(cat, cat)})"
            while d.textlength(txt, font=fs) > IW - 40:
                txt = txt[:-2] + "…"
            d.text((x + 26, y + 1), txt, font=fs, fill=COL["texte"])
            y += step
    return out


def north(d, x, y):
    d.polygon([(x, y), (x - 9, y + 24), (x, y + 18), (x + 9, y + 24)], fill=(20, 20, 20))
    d.text((x, y + 36), "N", font=font(16, bold=True), fill=(20, 20, 20), anchor="mm")


def scale_bar(d, v, x, y, blocks=50):
    L = blocks * v.s
    d.rectangle([x, y, x + L, y + 6], fill=(20, 20, 20))
    d.rectangle([x + L / 2, y + 1, x + L - 1, y + 5], fill=(255, 255, 255))
    d.text((x, y + 10), f"{blocks} blocs", font=font(13), fill=(20, 20, 20))


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    sources = cpl.load_sources()
    if not sources.get("circulation"):
        print("plan-circulation.json absent : rien à rendre")
        return 1
    OUT.mkdir(parents=True, exist_ok=True)
    defaut = sources["circulation"].get("eaux", {}).get("defaut", "rigole")
    rep = cpl.Report("rendu")
    m = cpl.Model(sources, False, defaut, rep)
    sub = [f"Variante d'eau rendue : « {defaut} » (non décidée)", "Origine : centre de la fontaine ; x vers l'est, z vers le sud"]

    v = Vue(FULL, 2.4)
    img = render_map(m, sources, v, variante=defaut, labels="numeros")
    d = ImageDraw.Draw(img)
    fz = font(14, bold=True)
    for frame, nom in ((CENTRE, "zoom : cite-plan-logique-centre.png"), (PALAIS, "zoom : cite-plan-logique-palais.png")):
        a, b = v.P(frame[0], frame[1]), v.P(frame[2], frame[3])
        d.rectangle([a, b], outline=(20, 20, 20), width=3)
        d.text((a[0] + 4, a[1] + 3), nom, font=fz, fill=COL["texte"], stroke_width=3, stroke_fill=(255, 255, 255))
    north(d, 40, 20)
    scale_bar(d, v, 20, v.h - 40)
    index = [(i, e, "palais" if i == "palais_imperial" else m.categories.get(i, "batiment")) for i, e, _, _ in batiments_nommes(m, v)]
    out = compose(img, "Cité impériale : plan logique", sub, sources, (-32, 18, 32, 152), 2.6, index=index)
    out.save(OUT / "cite-plan-logique.png")

    v = Vue(CENTRE, 6.0)
    img = render_map(m, sources, v, variante=defaut, labels="noms")
    d = ImageDraw.Draw(img)
    north(d, 40, 20)
    scale_bar(d, v, 20, v.h - 40, 20)
    out = compose(img, "Plan logique : le centre-ville", sub, sources, (-32, 18, 32, 152), 2.6)
    out.save(OUT / "cite-plan-logique-centre.png")

    v = Vue(PALAIS, 6.5)
    img = render_map(m, sources, v, variante=defaut, labels="noms", decor=DECOR_PALAIS)
    d = ImageDraw.Draw(img)
    rappels(d, v, RAPPELS_PALAIS, font(15, bold=True))
    north(d, 40, 20)
    scale_bar(d, v, 20, v.h - 40, 20)
    sub_p = sub + ["Question 7 : bras, ponts sur le Canal du palais, avenue,", "terrasse et plateforme traversables"]
    out = compose(img, "Plan logique : la zone palais", sub_p, sources, None, None)
    out.save(OUT / "cite-plan-logique-palais.png")

    # Chaque maison des groupes ouest, SO et SE, chaque boutique de la rangée : sa façade et sa porte (lots).
    v = Vue(LOTS, 7.0)
    img = render_map(m, sources, v, variante=defaut, labels="noms")
    d = ImageDraw.Draw(img)
    north(d, 40, 20)
    scale_bar(d, v, 20, v.h - 40, 20)
    sub_l = sub + ["Une flèche et un point par maison ou boutique (« lots ») ;", "ruelles et venelles dessinées comme chemins"]
    out = compose(img, "Plan logique : îlot sud-ouest", sub_l, sources, None, None)
    out.save(OUT / "cite-plan-logique-lots.png")

    render_avant(sources)
    for name in ("cite-plan-logique.png", "cite-plan-logique-centre.png", "cite-plan-logique-palais.png",
                 "cite-plan-logique-lots.png", "cite-plan-logique-avant.png"):
        p = OUT / name
        with Image.open(p) as im:
            print(f"{p} : {im.width} x {im.height}")
    return 0


def render_avant(sources):
    rep = cpl.Report("avant")
    m = cpl.Model(sources, True, "actuel", rep)
    errors = cpl.run(sources, avant=True).errors
    marks = []
    for k, e in enumerate(errors, 1):
        if e.where:
            pos = e.where
        elif e.id in m.elements:
            pos = centre_of(m.elements[e.id].shape)
        else:
            pos = None
        marks.append((k, e, pos))

    fn = font(12, bold=True)
    v = Vue(FULL, 2.4)
    img = render_map(m, sources, v, avant=True)
    d = ImageDraw.Draw(img)
    for k, e, pos in marks:
        if pos and v.inside(*pos):
            cross(d, v, pos[0], pos[1], k, fn)
    north(d, 40, 20)
    scale_bar(d, v, 20, v.h - 40)

    vz = Vue((-128, -60, 128, 150), 3.5)
    zoom = render_map(m, sources, vz, avant=True)
    dz = ImageDraw.Draw(zoom)
    for k, e, pos in marks:
        if pos and vz.inside(*pos):
            cross(dz, vz, pos[0], pos[1], k, fn)
    dz.rectangle([0, 0, vz.w - 1, vz.h - 1], outline=(20, 20, 20), width=2)
    # Le cadre du zoom, reporté sur la vue entière.
    d.rectangle([*v.P(vz.x0, vz.z0), *v.P(vz.x1, vz.z1)], outline=COL["croix"], width=2)

    f, fb, ft, fs = font(15), font(19, bold=True), font(26, bold=True), font(11)
    LEG = 440
    PW = zoom.width + LEG + 40
    ncol = 3
    col_w = (PW - 40) // ncol
    per_col = (len(marks) + ncol - 1) // ncol
    y0 = 76 + zoom.height + 14
    out = Image.new("RGB", (img.width + PW, max(img.height, y0 + per_col * 14 + 20)), (250, 248, 242))
    out.paste(img, (0, 0))
    d = ImageDraw.Draw(out)
    x = img.width + 20
    d.text((x, 14), f"Plan actuel (--avant) : {len(errors)} défauts", font=ft, fill=COL["texte"])
    d.text((x, 48), "Croix rouge = défaut du contrôleur (portes déduites comme Site.entrance()). Cadre rouge = zoom ci-dessous.",
           font=f, fill=(70, 70, 70))
    out.paste(zoom, (x, 76))
    legend(d, x + zoom.width + 20, 76, font(14), fb, avant=True)
    for idx, (k, e, pos) in enumerate(marks):
        cx = x + (idx // per_col) * col_w
        cy = y0 + (idx % per_col) * 14
        txt = f"{k}. C{e.ctrl} {e.id} : {e.msg}"
        cut = False
        while d.textlength(txt, font=fs) > col_w - 10 and len(txt) > 10:
            txt = txt[:-2]
            cut = True
        if cut:
            txt = txt.rstrip() + "…"
        d.text((cx, cy), txt, font=fs, fill=COL["croix"] if pos else (90, 90, 90))
    out.save(OUT / "cite-plan-logique-avant.png")


if __name__ == "__main__":
    sys.exit(main())
