"""Contrôle automatique du plan logique de la cité impériale (chantier A, conception §4).

python mod/tools/cite_imperiale/check_plan_logique.py [--avant] [--variante rigole|suppression|actuel|toutes] [--json out.json]

Sans --avant : plan.json, ses annexes chargées, puis plan-circulation.json (déplacements, remplacements, traversables et
variante d'eau appliqués). --variante vaut « toutes » par défaut : sortie 0 seulement si chaque variante passe, sauf
« actuel », témoin qui doit échouer au contrôle 3 sur l'axe sud (rang 1, hors escalier) et le Canal sud (eau des variantes).
--avant : le plan d'aujourd'hui (routes, places existantes, eau telle quelle, portes déduites comme Site.entrance()).

Toute la géométrie est rastérisée au bloc, comme le générateur : une case (x, z) appartient à une forme si son centre
(x + 0,5, z + 0,5) est dedans. Les contrôles case par case (3, 6, 9) ne portent que sur l'intérieur de l'enceinte,
les contrôles 4 et 5 que sur les bâtiments dont le centre y est ; les extrémités hors les murs (routes vers la campagne)
sont admises au contrôle 2.
"""
import argparse
import json
import math
import re
import sys
import unicodedata
from pathlib import Path

HERE = Path(__file__).resolve().parent
RES = HERE.parents[1] / "src" / "main" / "resources" / "interregne" / "cite_imperiale"
CIRCULATION = "plan-circulation.json"

CATEGORIES = ("boutique", "service", "maison", "parcelle_hutte", "porte_ville", "decor")
GAMEPLAY = ("boutique", "service")
# Catégories contrôlées par 4, 5 et 9 ; « batiment » est la catégorie par défaut d'un bâtiment non classé.
BATI = ("boutique", "service", "maison", "parcelle_hutte", "batiment")
# Éléments qui sont un sol, une infrastructure ou une zone, jamais un obstacle au contrôle 6.
INFRA_KINDS = ("place", "plateforme", "escalier", "pont", "porte", "zone_libre")
GROUP_KINDS = ("maisons", "zone_libre")
# Ce qui n'est ni un rectangle ni un cercle (groupe de maisons, arc d'étals) ou qui aligne plusieurs boutiques (rangée)
# est découpé en « lots » (plan-circulation.json › batiments › <id> › lots) : chaque maison, étal ou boutique a sa façade
# et sa porte, contrôlées comme celles d'un bâtiment (4, 5, 9). Le contrôle 8 compte toujours le parent, pas ses lots.
LOT_KINDS = ("lot", "etal")
# « marche » : l'arc des étals du marché, un service posé sur le croissant ; sans lui le contrôle 8 l'ignorait.
HUB_KINDS = ("batiment", "maisons", "parcelle", "zone_libre", "marche")
DIRS = {"nord": (0, -1), "sud": (0, 1), "est": (1, 0), "ouest": (-1, 0),
        "north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
WALL_WIDTH = 4
SEUIL_CENTRE = 0.80

# Contrôle 11 : l'emprise du rempart telle que le générateur la pose, mesures recopiées du Java (à suivre s'il change).
MUR_EPAISSEUR = 6           # CiteWalls.java:20-21 (OUTER_THICKNESS, INNER_THICKNESS) ; cœur -3 ≤ d < 3 (Courtines.java:190-192)
TOUR_BORD = 0.4             # Tour.java:108 : case de tour si hypot(dx, dz) ≤ r + 0,4 (dx, dz entiers depuis le centre)
BASTION_R = 14              # Rempart.java:309 : bastion du sommet nord, centre (int) hexagone[0]
PORTE_TOURS = ((-12, 153, 6), (12, 153, 6))  # Rempart.java:311-312
JONCTION_R = 8              # Rempart.java:338 : bout d'un mur intérieur sans tour à moins de 10
JONCTION_CONNUE = 10        # Rempart.java:331
FLANC_R = 6                 # Rempart.java:374
FLANC_PAS = 52              # Rempart.java:354
FLANC_RECUL = 3             # Rempart.java:359 : c.at(s, 3), 3 blocs vers la campagne
FLANC_ECART_TOUR = 16       # Rempart.java:365
FLANC_ECART_OUVERTURE = 12  # Rempart.java:369
FLANC_ECART_PORTE = 24      # Rempart.java:371
GATE = (-20, 138, 19, 160)  # Rempart.java:28 ; le châtelet dessine lui-même cette boîte (inGate, Rempart.java:452-455)
OUVERTURE_MARGE = 2         # CiteWalls.java:164 : demi-largeur d'un percement = largeur de la rue / 2 + 2
OUVERTURE_BOUT = 5          # CiteWalls.java:180 : une rue qui finit à < 5 du mur le perce aussi (sauf « stopsShort »)
TOUR_PORTE_COTE = 3         # Rempart.GATE_TOWER_SIDE : la tour-porte d'un mur intérieur dépasse le percement de 3 de chaque côté
TOUR_PORTE_SAILLIE = 2      # Rempart.GATE_TOWER_JUT : et sort de 2 de chaque face du mur
TOUR_PORTE_RETRAIT = 0.5     # PortesDeVille.PASSAGE_INSET : le passage voûté va jusqu'à 0,5 du bord du percement
MURS_EXPORT = "murs.json"   # écrit par CitePlanExport : {"rempart": [[x, z]…], "passages": [[x, z]…]}

# Géométrie déjà construite, utilisée par --avant quand plan-circulation.json ne la décrit pas (même id ou même ref).
AVANT_DEFAUT = {
    "chemins": [
        {"id": "volee_ouest", "rang": 1, "line": [[-8.5, -24], [-8.5, -130]], "largeur": 11, "escalier": True, "existant": True},
        {"id": "volee_est", "rang": 1, "line": [[8.5, -24], [8.5, -130]], "largeur": 11, "escalier": True, "existant": True},
    ],
    "places": [
        {"id": "terrasse", "ref": "terrasse_du_grand_escalier", "existant": True},
        {"id": "avenue", "ref": "avenue_du_palais", "existant": True},
    ],
}
# Sols pavés déjà construits que --avant ne compte pas comme obstacles (hors du plan logique, c'est L1 qui les déclare).
AVANT_SOLS = ("sol_de_la_plateforme",)
# Garde-fou du contrôle 7, ajouté à ce que déclare L1 : il ne peut pas être affaibli par l'annexe.
RESERVE_IDS = ("palais_imperial", "plateforme_du_palais")
RESERVE_CLES = ("fleuve", "enceinte")


def slug(name):
    """Comme CitePlan.slug : « Banque impériale » -> banque_imperiale."""
    plain = "".join(c for c in unicodedata.normalize("NFD", name) if not unicodedata.combining(c)).lower()
    return re.sub(r"^_+|_+$", "", re.sub(r"[^a-z0-9]+", "_", plain))


# ---------------------------------------------------------------- géométrie

def dist_seg(x, z, a, b):
    dx, dz = b[0] - a[0], b[1] - a[1]
    l2 = dx * dx + dz * dz
    t = 0 if l2 == 0 else max(0.0, min(1.0, ((x - a[0]) * dx + (z - a[1]) * dz) / l2))
    return math.hypot(x - (a[0] + t * dx), z - (a[1] + t * dz))


def dist_polyline(pts, closed, x, z):
    n = len(pts) if closed else len(pts) - 1
    if len(pts) == 1:
        return math.hypot(x - pts[0][0], z - pts[0][1])
    return min(dist_seg(x, z, pts[i], pts[(i + 1) % len(pts)]) for i in range(n))


def inside_poly(poly, x, z):
    """Port de CitePlan.Geo.inside."""
    inside = False
    j = len(poly) - 1
    for i in range(len(poly)):
        if (poly[i][1] > z) != (poly[j][1] > z) and x < (poly[j][0] - poly[i][0]) * (z - poly[i][1]) / (poly[j][1] - poly[i][1]) + poly[i][0]:
            inside = not inside
        j = i
    return inside


def point_cell_dist(px, pz, cell):
    """Distance d'un point au carré de la case (0 dedans)."""
    x, z = cell
    return math.hypot(max(0.0, x - px, px - (x + 1)), max(0.0, z - pz, pz - (z + 1)))


def near_cells(px, pz, cells, r=1.0):
    """Une case de `cells` est-elle à <= r du point ?"""
    k = int(math.ceil(r)) + 1
    for x in range(int(math.floor(px)) - k, int(math.floor(px)) + k + 1):
        for z in range(int(math.floor(pz)) - k, int(math.floor(pz)) + k + 1):
            if (x, z) in cells and point_cell_dist(px, pz, (x, z)) <= r + 1e-9:
                return True
    return False


def dist_seg_butt(x, z, a, b, cut_a, cut_b):
    """dist_seg, mais infinie au-delà d'un bout coupé net (cut_a : avant a, cut_b : après b)."""
    dx, dz = b[0] - a[0], b[1] - a[1]
    l2 = dx * dx + dz * dz
    if l2 > 0:
        t = ((x - a[0]) * dx + (z - a[1]) * dz) / l2
        if (cut_a and t < -1e-9) or (cut_b and t > 1 + 1e-9):
            return math.inf
    return dist_seg(x, z, a, b)


class Shape:
    """rect, circle, ring, arc (comme CitePlan.Shape), poly, et band (ligne + largeur).

    Une band `butt` (volée d'escalier) s'arrête net à ses deux extrémités : une volée finit à sa dernière marche, elle ne
    déborde pas d'une demi-largeur au-delà comme une rue à bouts ronds.
    """

    def __init__(self, kind, v=None, pts=None, width=0.0, closed=False, butt=False):
        self.kind, self.v, self.pts, self.width, self.closed = kind, v, pts, width, closed
        self.butt = butt and not closed and pts is not None and len(pts) > 1
        self._cells = None

    @staticmethod
    def of(o, extra=0.0):
        for k in ("rect", "circle", "ring", "arc"):
            if k in o:
                return Shape(k, [float(a) for a in o[k]])
        if "poly" in o:
            return Shape("poly", pts=[[float(a), float(b)] for a, b in o["poly"]])
        if "line" in o:
            return Shape("band", pts=[[float(a), float(b)] for a, b in o["line"]], width=float(o.get("largeur", 1)) + 2 * extra,
                         butt=bool(o.get("escalier")))
        return None

    def contains(self, x, z):
        v = self.v
        if self.kind == "rect":
            return v[0] <= x <= v[2] and v[1] <= z <= v[3]
        if self.kind == "circle":
            return math.hypot(x - v[0], z - v[1]) <= v[2]
        if self.kind == "ring":
            return v[2] <= math.hypot(x - v[0], z - v[1]) <= v[3]
        if self.kind == "arc":
            d = math.hypot(x - v[0], z - v[1])
            return v[2] <= d <= v[3] and self._in_angle(x, z)
        if self.kind == "poly":
            return inside_poly(self.pts, x, z)
        return self._band_dist(x, z) <= self.width / 2 + 1e-9

    def _band_dist(self, x, z):
        if not self.butt:
            return dist_polyline(self.pts, self.closed, x, z)
        pts, n = self.pts, len(self.pts) - 1
        return min(dist_seg_butt(x, z, pts[i], pts[i + 1], i == 0, i == n - 1) for i in range(n))

    def _in_angle(self, x, z):
        a = math.degrees(math.atan2(z - self.v[1], x - self.v[0]))
        return self.v[4] <= a <= self.v[5]

    def bounds(self):
        v = self.v
        if self.kind == "rect":
            return v[0], v[1], v[2], v[3]
        if self.kind == "circle":
            return v[0] - v[2], v[1] - v[2], v[0] + v[2], v[1] + v[2]
        if self.kind in ("ring", "arc"):
            return v[0] - v[3], v[1] - v[3], v[0] + v[3], v[1] + v[3]
        h = self.width / 2
        xs = [p[0] for p in self.pts]
        zs = [p[1] for p in self.pts]
        return min(xs) - h, min(zs) - h, max(xs) + h, max(zs) + h

    def outside(self, x, z):
        """Distance au bord quand on est dehors (0 dedans), comme CitePlan.Shape.outside."""
        v = self.v
        if self.kind == "rect":
            return math.hypot(max(0, v[0] - x, x - v[2]), max(0, v[1] - z, z - v[3]))
        if self.kind == "circle":
            return max(0, math.hypot(x - v[0], z - v[1]) - v[2])
        if self.kind == "ring":
            return max(0, math.hypot(x - v[0], z - v[1]) - v[3])
        if self.kind == "arc":
            d = math.hypot(x - v[0], z - v[1])
            if self._in_angle(x, z):
                return max(0, v[2] - d, d - v[3])
            return min(self._end(v[4], x, z), self._end(v[5], x, z))
        if self.kind == "poly":
            return 0 if inside_poly(self.pts, x, z) else dist_polyline(self.pts, True, x, z)
        d = self._band_dist(x, z)
        if d == math.inf:  # au-delà d'un bout coupé : distance au segment, à peine pessimiste près des coins
            d = dist_polyline(self.pts, False, x, z)
        return max(0, d - self.width / 2)

    def _end(self, a, x, z):
        c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
        v = self.v
        return dist_seg(x, z, [v[0] + v[2] * c, v[1] + v[2] * s], [v[0] + v[3] * c, v[1] + v[3] * s])

    def cells(self):
        if self._cells is None and self.kind == "band":
            # Segment par segment : la boîte d'une ligne longue (enceinte, fleuve) serait énorme.
            out, h, pts = set(), self.width / 2, self.pts
            n = len(pts) if self.closed else len(pts) - 1
            for i in range(max(n, 1)):
                a, b = pts[i], pts[(i + 1) % len(pts)] if len(pts) > 1 else pts[i]
                for x in range(int(math.floor(min(a[0], b[0]) - h)) - 1, int(math.ceil(max(a[0], b[0]) + h)) + 1):
                    for z in range(int(math.floor(min(a[1], b[1]) - h)) - 1, int(math.ceil(max(a[1], b[1]) + h)) + 1):
                        cut = self.butt and (i == 0, i == n - 1)
                        dd = dist_seg_butt(x + 0.5, z + 0.5, a, b, *cut) if cut else dist_seg(x + 0.5, z + 0.5, a, b)
                        if dd <= h + 1e-9:
                            out.add((x, z))
            self._cells = frozenset(out)
        if self._cells is None:
            x0, z0, x1, z1 = self.bounds()
            out = set()
            for x in range(int(math.floor(x0)) - 1, int(math.ceil(x1)) + 1):
                for z in range(int(math.floor(z0)) - 1, int(math.ceil(z1)) + 1):
                    if self.contains(x + 0.5, z + 0.5):
                        out.add((x, z))
            self._cells = frozenset(out)
        return self._cells

    def link_cells(self):
        """Cases qui relient la forme à ses voisins (contrôles 1 et 2). Une volée coupée net relie aussi ce qui commence à
        ≤ 1 bloc après sa dernière marche (même tolérance que les contrôles 2 et 4) : dans plan.json, le rect du Grand
        escalier (z ≥ -130) et le polygone de la terrasse (z ≤ -131) laissent une rangée de joint entre eux."""
        if not self.butt:
            return self.cells()
        if getattr(self, "_link", None) is None:
            pts = [list(p) for p in self.pts]
            for end, prev in ((0, 1), (-1, -2)):
                dx, dz = pts[end][0] - pts[prev][0], pts[end][1] - pts[prev][1]
                n = math.hypot(dx, dz) or 1
                pts[end] = [pts[end][0] + 2 * dx / n, pts[end][1] + 2 * dz / n]
            self._link = Shape("band", pts=pts, width=self.width, butt=True).cells() | self.cells()
        return self._link

    def edge(self, px, pz):
        """Distance du point au bord de la forme (dedans ou dehors)."""
        v = self.v
        if self.kind == "rect":
            if self.contains(px, pz):
                return min(px - v[0], v[2] - px, pz - v[1], v[3] - pz)
            return self.outside(px, pz)
        if self.kind == "circle":
            return abs(math.hypot(px - v[0], pz - v[1]) - v[2])
        if self.kind == "poly":
            return dist_polyline(self.pts, True, px, pz)
        return self.outside(px, pz)


def border(cells):
    return [c for c in cells if any((c[0] + dx, c[1] + dz) not in cells for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))]


def bbox(cells):
    xs = [c[0] for c in cells]
    zs = [c[1] for c in cells]
    return min(xs), min(zs), max(xs), max(zs)


def cells_distance(a, b):
    """Plus petite distance entre centres de cases de deux ensembles (0 s'ils se coupent)."""
    if not a or not b:
        return math.inf
    small, big = (a, b) if len(a) <= len(b) else (b, a)
    if any(c in big for c in small):
        return 0.0
    ba, bb = border(a), border(b)
    ax0, az0, ax1, az1 = bbox(ba)
    best = math.inf
    for c in bb:
        lb = math.hypot(max(0, ax0 - c[0], c[0] - ax1), max(0, az0 - c[1], c[1] - az1))
        if lb >= best:
            continue
        for d in ba:
            e = math.hypot(c[0] - d[0], c[1] - d[1])
            if e < best:
                best = e
    return best


def fmt(x, z):
    def n(v):
        return str(int(v)) if float(v).is_integer() else f"{v:.1f}"
    return f"({n(x)}, {n(z)})"


# ---------------------------------------------------------------- données

def read_json(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def load_sources(res=RES):
    """plan.json, ses annexes existantes (dans l'ordre de plan.json › annexes), et plan-circulation.json s'il existe."""
    res = Path(res)
    plan = read_json(res / "plan.json")
    annexes = []
    for name in plan.get("annexes", []):
        if name != CIRCULATION and (res / name).exists():
            annexes.append((name, read_json(res / name)))
    circ = read_json(res / CIRCULATION) if (res / CIRCULATION).exists() else None
    murs = read_json(res / MURS_EXPORT) if (res / MURS_EXPORT).exists() else None
    return {"plan": plan, "annexes": annexes, "circulation": circ, "murs": murs}


class Element:
    def __init__(self, o, source, parent=None):
        self.data = o
        self.name = o["name"]
        self.id = o.get("id") or slug(self.name)
        self.kind = o.get("kind", "")
        self.y = o.get("y")
        self.shape = Shape.of(o)
        self.source = source
        self.parent = parent


class Node:
    """Un nœud du graphe : chemin, place, pont ou porte de ville."""

    def __init__(self, nid, kind, shape, data=None, name=None):
        self.id, self.kind, self.shape = nid, kind, shape
        self.data = data or {}
        self.name = name or nid
        self.rang = self.data.get("rang")
        self.existant = bool(self.data.get("existant"))
        self.degagee = bool(self.data.get("degagee"))
        self.fins = self.data.get("fin")
        if isinstance(self.fins, str):
            self.fins = [self.fins]
        self.fins = self.fins or []
        self.l1 = False

    def endpoints(self):
        if self.shape.kind != "band":
            return []
        return [self.shape.pts[0], self.shape.pts[-1]]


class Defect:
    def __init__(self, ctrl, ident, msg, where=None, key=None):
        self.ctrl, self.id, self.msg, self.where = ctrl, ident, msg, where
        self.key = key or (ctrl, ident, msg)
        self.preexistant = False

    def line(self):
        w = f" {fmt(*self.where)}" if self.where else ""
        return f"[C{self.ctrl}] {self.id} : {self.msg}{w}"

    def as_dict(self):
        return {"controle": self.ctrl, "id": self.id, "message": self.msg,
                "position": list(self.where) if self.where else None, "preexistant": self.preexistant}


class Report:
    def __init__(self, title):
        self.title = title
        self.errors, self.warnings, self.a_valider, self.infos = [], [], [], []
        self.centre = None

    def err(self, *a, **k):
        self.errors.append(Defect(*a, **k))

    def warn(self, *a, **k):
        self.warnings.append(Defect(*a, **k))

    def ctrl(self, n):
        return [d for d in self.errors if d.ctrl == n]

    @property
    def ok(self):
        return not self.errors

    def text(self):
        out = [f"=== {self.title} ==="]
        own = [d for d in self.errors if not d.preexistant]
        pre = [d for d in self.errors if d.preexistant]
        out.append(f"ERREURS ({len(self.errors)})")
        out += ["  " + d.line() for d in sorted(own, key=lambda d: (d.ctrl, d.id))] or ["  aucune"]
        if self.warnings:
            out.append(f"AVERTISSEMENTS ({len(self.warnings)})")
            out += ["  " + d.line() for d in self.warnings]
        out.append(f"À VALIDER PAR DUNCAN ({len(self.a_valider)})")
        out += ["  " + d.line() for d in self.a_valider] or ["  rien"]
        out.append(f"Préexistant ({len(pre)}) : défauts déjà présents dans --avant et toujours là (bloquants)")
        out += ["  " + d.line() for d in sorted(pre, key=lambda d: (d.ctrl, d.id))] or ["  rien"]
        if self.centre:
            out.append("Centre-ville (contrôle 8)")
            out += ["  " + s for s in self.centre["lignes"]]
        out += ["  " + s for s in self.infos]
        out.append("RÉSULTAT : " + ("OK" if self.ok else f"ÉCHEC ({len(self.errors)} erreur(s))"))
        return "\n".join(out)

    def as_dict(self):
        return {"titre": self.title, "ok": self.ok, "erreurs": [d.as_dict() for d in self.errors],
                "avertissements": [d.as_dict() for d in self.warnings], "a_valider": [d.as_dict() for d in self.a_valider],
                "centre": self.centre, "infos": self.infos}


# ---------------------------------------------------------------- modèle

class Model:
    def __init__(self, sources, avant, variante, rep):
        self.avant = avant
        self.rep = rep
        plan = sources["plan"]
        circ = sources.get("circulation") or {}
        self.circ = {} if avant else circ
        files = [("plan.json", plan)] + list(sources.get("annexes", []))

        self.elements = {}
        self.routes = []
        self.waters = []
        for src, root in files:
            for o in root.get("elements", []):
                e = Element(o, src)
                if e.id in self.elements:
                    rep.err(0, e.id, f"id en double ({self.elements[e.id].source} et {src})")
                    continue
                if e.shape is None:
                    rep.err(0, e.id, "élément sans forme")
                    continue
                self.elements[e.id] = e
            for o in root.get("routes", []):
                self.routes.append(o)
            for o in root.get("eau", []):
                self.waters.append(o)
        self.enceinte = plan.get("enceinte", {})
        self.hexagon = self.enceinte.get("hexagone")
        self.murs = sources.get("murs")
        self.batiments = self.circ.get("batiments", {})

        # Réservé (contrôle 7) : garde-fou du code + ce que déclare L1.
        npt = circ.get("ne_pas_toucher", {})
        self.reserve_ids = set(RESERVE_IDS) | set(npt.get("ids", []))
        self.reserve_ids |= {e.id for e in self.elements.values() if e.kind == "zone_libre" or e.source == "plan-palais.json"}
        self.reserve_cles = set(RESERVE_CLES) | set(npt.get("cles", []))

        self.original = {i: e.shape for i, e in self.elements.items()}
        self.lots = {}  # parent -> ids de ses lots
        if not avant:
            self._apply_moves()
            self._build_lots()
        self._build_water(plan, variante, circ)
        self._build_nodes(circ)
        self.categories = {i: self._category(e) for i, e in self.elements.items()}
        self.traversables = set(AVANT_SOLS) if avant else {t["id"] if isinstance(t, dict) else t for t in self.circ.get("traversables", [])}
        for t in self.traversables:
            if t not in self.elements:
                rep.err(0, t, "traversable inconnu")
        self.path_cells = set()
        for n in self.nodes:
            self.path_cells |= n.shape.cells()
        self.portes = {}
        self._doors()

    # -- construction

    def _apply_moves(self):
        for i, b in self.batiments.items():
            if i not in self.elements:
                self.rep.err(0, i, "batiments : id inconnu")
                continue
            d = b.get("deplace")
            if d:
                s = Shape.of(d)
                if s is None:
                    self.rep.err(0, i, "deplace sans forme")
                else:
                    self.elements[i].shape = s

    def _build_lots(self):
        """Chaque lot devient l'élément « <parent>.<id> », qui doit tenir dans l'emprise (déplacée) de son parent."""
        for pid, b in self.batiments.items():
            lots = b.get("lots")
            if not lots or pid not in self.elements:
                continue
            parent = self.elements[pid]
            pcells = parent.shape.cells()
            kind = "etal" if parent.kind == "marche" else "lot"
            self.lots[pid] = []
            for lot in lots:
                lid = f"{pid}.{lot.get('id', '?')}"
                e = Element(dict(lot, name=lid, id=lid, kind=kind), CIRCULATION, parent=pid)
                if e.shape is None or lid in self.elements:
                    self.rep.err(0, lid, "lot sans forme ou en double")
                    continue
                out = e.shape.cells() - pcells
                if out:
                    c = min(out)
                    self.rep.err(4, lid, f"lot hors de l'emprise de « {pid} » ({len(out)} cases)", (c[0], c[1]))
                self.elements[lid] = e
                self.original[lid] = e.shape
                self.lots[pid].append(lid)

    def _build_water(self, plan, variante, circ):
        self.water = []  # (id, nom, Shape)
        items = [dict(o) for o in self.waters]
        if not self.avant:
            var = circ.get("eaux", {}).get("variantes", {})
            if variante not in var:
                self.rep.err(0, "eaux", f"variante « {variante} » absente de plan-circulation.json")
            for op in var.get(variante, []):
                target = op.get("remplace") or op.get("supprime")
                if target is not None:
                    names = [o["name"] for o in items]
                    if target not in names:
                        self.rep.err(0, "eaux", f"variante {variante} : « {target} » ne correspond à aucune eau (nom exact)")
                    items = [o for o in items if o["name"] != target]
                if "supprime" not in op:
                    new = dict(op)
                    new.setdefault("name", op.get("id") or f"{variante}:{target}")
                    items.append(new)
        for o in items:
            s = Shape.of(o, extra=1.0)
            if s is not None:
                self.water.append((slug(o["name"]), o["name"], s))
        f = plan.get("fleuve")
        if f:
            self.water.append(("fleuve", "fleuve", Shape("band", pts=f["points"], width=float(f["largeur"]))))
        self.water_cells = set()
        for _, _, s in self.water:
            self.water_cells |= s.cells()

    def _build_nodes(self, circ):
        rep = self.rep
        self.nodes = []
        replaced = set()
        l1_chemins = list(self.circ.get("chemins", []))
        l1_places = list(self.circ.get("places", []))
        l1_ponts = list(self.circ.get("ponts", []))
        if self.avant:
            l1_chemins = [c for c in circ.get("chemins", []) if c.get("existant")]
            l1_places = [p for p in circ.get("places", []) if p.get("existant")]
            l1_ponts = [p for p in circ.get("ponts", []) if p.get("existant")]
            have = {c.get("id") for c in l1_chemins} | {p.get("id") for p in l1_places} | {p.get("ref") for p in l1_places}
            l1_chemins += [c for c in AVANT_DEFAUT["chemins"] if c["id"] not in have]
            l1_places += [p for p in AVANT_DEFAUT["places"] if p["id"] not in have and p["ref"] not in have and p["ref"] in self.elements]
        route_names = [r["name"] for r in self.routes]
        for c in l1_chemins:
            r = c.get("remplace")
            if r and not self.avant:
                if r not in route_names:
                    rep.err(0, c.get("id", "?"), f"remplace « {r} » : aucune route de ce nom exact")
                replaced.add(r)
        for r in self.routes:
            if r["name"] in replaced:
                continue
            self.nodes.append(Node(slug(r["name"]), "chemin", Shape.of(r), {"rang": None}, r["name"]))
        self.place_refs = {}
        for c in l1_chemins:
            s = Shape.of(c)
            if s is None:
                rep.err(0, c.get("id", "?"), "chemin sans forme")
                continue
            ref = c.get("ref")
            if ref:
                # Une ruelle (sud/Ruelle.java) est un passage pavé, pas un bâtiment : son élément devient ce chemin, qui
                # passe les contrôles 1 et 2 comme les autres (relié des deux bouts, ou « fin » justifiée).
                if ref in self.elements:
                    self.place_refs[ref] = c["id"]
                else:
                    rep.err(0, c["id"], f"chemin : ref « {ref} » inconnue")
            n = Node(c["id"], "chemin", s, c)
            n.l1 = True
            self.nodes.append(n)
        by_ref = {p.get("ref"): p for p in l1_places if p.get("ref")}
        for e in self.elements.values():
            if e.kind == "place" and e.id not in by_ref:
                self.nodes.append(Node(e.id, "place", e.shape, {"existant": True}, e.name))
                self.place_refs[e.id] = e.id
        for p in l1_places:
            ref = p.get("ref")
            if ref:
                if ref not in self.elements:
                    rep.err(0, p.get("id", "?"), f"place : ref « {ref} » inconnue")
                    continue
                s = self.elements[ref].shape
                self.place_refs[ref] = p["id"]
            else:
                s = Shape.of(p)
            if s is None:
                rep.err(0, p.get("id", "?"), "place sans forme")
                continue
            n = Node(p["id"], "place", s, p)
            n.l1 = True
            self.nodes.append(n)
        for e in self.elements.values():
            if e.kind == "pont":
                self.nodes.append(Node(e.id, "pont", e.shape, {"existant": True}, e.name))
        for p in l1_ponts:
            s = Shape.of(p)
            if s is None:
                rep.err(0, p.get("id", "?"), "pont sans forme")
                continue
            n = Node(p["id"], "pont", s, p)
            n.l1 = True
            self.nodes.append(n)
        for e in self.elements.values():
            cat = (self.batiments.get(e.id) or {}).get("categorie")
            if e.kind == "porte" or cat == "porte_ville":
                self.nodes.append(Node(e.id, "porte", e.shape, {"existant": True}, e.name))
        self.degages = []
        for d in self.circ.get("degages", []):
            s = Shape.of(d)
            if s is None:
                rep.err(0, d.get("id", "?"), "dégagé sans forme")
            else:
                n = Node(d["id"], "degage", s, d)
                n.l1 = True
                self.degages.append(n)
        self.pont_cells = set()
        for n in self.nodes:
            if n.kind == "pont":
                self.pont_cells |= n.shape.cells()

    def _category(self, e):
        if e.id in self.place_refs and e.kind != "place":
            return "sol"
        if e.parent is not None:
            pb = self.batiments.get(e.parent) or {}
            return pb["categorie"] if "categorie" in pb else self._category(self.elements[e.parent])
        b = self.batiments.get(e.id)
        if b and "categorie" in b:
            return b["categorie"]
        if e.kind == "batiment":
            return "batiment"
        if e.kind == "maisons":
            return "maison"
        if e.kind == "parcelle":
            return "decor" if self.is_coin(e) else "parcelle_hutte"
        if e.kind == "porte":
            return "porte_ville"
        if e.kind in ("zone_libre",) + INFRA_KINDS:
            return e.kind
        return "decor"

    @staticmethod
    def is_coin(e):
        """Parcelle bâtie par le générateur (coin joli, parvis…), pas une parcelle de huttes posées par un joueur."""
        return e.kind == "parcelle" and bool(e.data.get("coin") or e.data.get("structure"))

    def inside_walls(self, x, z):
        return self.hexagon is None or inside_poly(self.hexagon, x, z)

    def inner(self, cells):
        """Les cases dans l'enceinte : le plan logique ne contrôle pas les routes de campagne ni le fleuve hors les murs."""
        return {c for c in cells if self.inside_walls(c[0] + 0.5, c[1] + 0.5)}

    # -- portes

    def deduce(self, e, routes):
        """Port de Site.entrance() : (direction, porte au milieu de ce côté ou point donné)."""
        b = e.shape.bounds()
        cx, cz = (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
        ent = e.data.get("entree")
        if isinstance(ent, str):
            d = ent.lower()
            if d not in DIRS:
                return None
            d = {"north": "nord", "south": "sud", "east": "est", "west": "ouest"}.get(d, d)
            return d, self._side_mid(b, d)
        if isinstance(ent, list):
            dx, dz = ent[0] - cx, ent[1] - cz
            d = ("est" if dx > 0 else "ouest") if abs(dx) > abs(dz) else ("sud" if dz > 0 else "nord")
            return d, (float(ent[0]), float(ent[1]))
        best, best_d = "sud", math.inf
        for side in ("sud", "nord", "est", "ouest"):
            sx, sz = self._side_mid(b, side)
            dist = min((dist_polyline(r["line"], False, sx, sz) - r["largeur"] / 2 for r in routes), default=math.inf)
            if dist < best_d - 0.5:
                best_d, best = dist, side
        return best, self._side_mid(b, best)

    @staticmethod
    def _side_mid(b, side):
        cx, cz = (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
        return {"sud": (cx, b[3]), "nord": (cx, b[1]), "est": (b[2], cz), "ouest": (b[0], cz)}[side]

    def _doors(self):
        for i, e in self.elements.items():
            if self.avant:
                if self.categories[i] not in BATI or e.kind in GROUP_KINDS:
                    continue
                if not _centre_inside(self, e):
                    continue
                d = self.deduce(e, self.routes)
                if d:
                    self.portes[i] = {"porte": d[1], "facade": d[0], "deduite": True}
            else:
                b = e.data if e.parent is not None else self.batiments.get(i)
                if b and b.get("porte") is not None:
                    self.portes[i] = {"porte": (float(b["porte"][0]), float(b["porte"][1])), "facade": b.get("facade"),
                                      "deduite": False, "regarde": b.get("regarde"), "decentree": b.get("porte_decentree"),
                                      "batiment": b.get("porte_batiment"), "ouverte": b.get("entree_ouverte")}

    def normal(self, e, door):
        px, pz = door["porte"]
        if e.shape.kind == "circle":
            v = e.shape.v
            dx, dz = px - v[0], pz - v[1]
            n = math.hypot(dx, dz) or 1
            return dx / n, dz / n
        f = door.get("facade")
        if isinstance(f, str) and f.lower() in DIRS:
            return DIRS[f.lower()]
        if e.shape.kind == "poly":
            pts = e.shape.pts
            k = min(range(len(pts)), key=lambda i: dist_seg(px, pz, pts[i], pts[(i + 1) % len(pts)]))
            a, b = pts[k], pts[(k + 1) % len(pts)]
            nx, nz = b[1] - a[1], -(b[0] - a[0])
            n = math.hypot(nx, nz) or 1
            nx, nz = nx / n, nz / n
            if e.shape.contains(px + nx, pz + nz):
                nx, nz = -nx, -nz
            return nx, nz
        return None


# ---------------------------------------------------------------- contrôles

def ctrl1_graph(m, rep):
    nodes = m.nodes
    parent = list(range(len(nodes)))

    def find(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i

    boxes = [n.shape.bounds() for n in nodes]
    for i in range(len(nodes)):
        for j in range(i + 1, len(nodes)):
            a, b = boxes[i], boxes[j]
            if a[0] > b[2] + 1 or b[0] > a[2] + 1 or a[1] > b[3] + 1 or b[1] > a[3] + 1:
                continue
            ci, cj = nodes[i].shape.link_cells(), nodes[j].shape.link_cells()
            small, big = (ci, cj) if len(ci) < len(cj) else (cj, ci)
            if any(c in big for c in small):
                parent[find(i)] = find(j)
    comps = {}
    for i in range(len(nodes)):
        comps.setdefault(find(i), []).append(i)
    if not comps:
        return
    portes = [i for i, n in enumerate(nodes) if n.kind == "porte"]
    main_root = find(portes[0]) if portes else max(comps, key=lambda r: len(comps[r]))
    for r, members in comps.items():
        if r == main_root:
            continue
        ids = sorted(nodes[i].id for i in members)
        p = nodes[members[0]].shape
        b = p.bounds()
        rep.err(1, ids[0], "non relié au réseau principal (composante isolée : " + ", ".join(ids) + ")",
                ((b[0] + b[2]) / 2, (b[1] + b[3]) / 2), key=(1, tuple(ids)))
    rep.infos.append(f"Contrôle 1 : {len(comps)} composante(s) pour {len(nodes)} nœuds")


def _touches(m, node, p):
    w = node.shape.width / 2 + 1
    end = {c for c in node.shape.link_cells() if math.hypot(c[0] + 0.5 - p[0], c[1] + 0.5 - p[1]) <= w}
    for o in m.nodes:
        if o is node:
            continue
        if end & o.shape.link_cells():
            return True
    return False


def _fin_ok(m, fin, p):
    """Une extrémité p est-elle justifiée par ce `fin` ? Renvoie (ok, id visé)."""
    if ":" not in fin:
        return False, None
    kind, ident = fin.split(":", 1)
    e = m.elements.get(ident)
    if e is None:
        return False, ident
    if kind == "entree":
        d = m.portes.get(ident)
        return bool(d) and math.hypot(d["porte"][0] - p[0], d["porte"][1] - p[1]) <= 1 + 1e-9, ident
    if kind == "porte_ville":
        return m.categories[ident] == "porte_ville" and e.shape.outside(*p) <= 1 + 1e-9, ident
    if kind == "coin":
        return m.categories[ident] == "decor" and near_cells(p[0], p[1], e.shape.cells(), 1.0), ident
    return False, ident


def fin_targets(node):
    return [f.split(":", 1)[1] for f in node.fins if ":" in f]


def ctrl2_dead_ends(m, rep):
    for n in m.nodes:
        if n.kind != "chemin":
            continue
        for p in n.endpoints():
            if _touches(m, n, p):
                continue
            if not m.inside_walls(*p):
                rep.infos.append(f"Contrôle 2 : extrémité de {n.id} hors les murs {fmt(*p)}, admise (vers la campagne)")
                continue
            if not n.fins:
                rep.err(2, n.id, "impasse sans « fin »", tuple(p))
                continue
            results = [_fin_ok(m, f, p) for f in n.fins]
            if not any(ok for ok, _ in results):
                rep.err(2, n.id, "impasse : « fin » " + ", ".join(n.fins) + " ne justifie pas cette extrémité (cible absente ou à plus d'1 bloc)", tuple(p))


def ctrl3_water(m, rep):
    for n in m.nodes:
        if n.kind == "pont" or n.kind == "porte":
            continue
        if n.kind == "place" and not n.degagee:
            continue
        cells = n.shape.cells()
        for wid, wname, ws in m.water:
            hit = m.inner((cells & ws.cells()) - m.pont_cells)
            if hit:
                c = min(hit)
                rep.err(3, n.id, f"coupe l'eau « {wname} » sans pont déclaré ({len(hit)} cases)", (c[0], c[1]), key=(3, n.id, wid))
    # Un bâtiment ou un lot posé sur l'eau hors pont déclaré : son plancher et ses poteaux tomberaient dans le canal.
    for i, e in m.elements.items():
        if m.categories[i] not in BATI or i in m.lots or not _centre_inside(m, e):
            continue  # un groupe loti est contrôlé lot par lot
        hit = m.inner((emprise_posee(e) & m.water_cells) - m.pont_cells)
        if hit:
            c = min(hit)
            rep.err(3, i, f"posé sur l'eau ({len(hit)} cases)", (c[0], c[1]), key=(3, i, "sur l'eau"))


def emprise_posee(e):
    """Les cases que le générateur bâtit pour `e` : sa forme, plus, pour un lot en cercle qui déclare sa porte (étal),
    le carré de côté 2 r tourné vers cette porte, dont les coins dépassent le cercle (Marche.stall : iu, iv de 0 à 4)."""
    cells = e.shape.cells()
    d = e.data
    if e.parent is None or e.shape.kind != "circle" or not d.get("porte"):
        return cells
    cx, cz, r = e.shape.v[:3]
    ux, uz = d["porte"][0] - cx, d["porte"][1] - cz
    n = math.hypot(ux, uz)
    if n < 1e-9:
        return cells
    ux, uz = ux / n, uz / n
    out = set(cells)
    for x in range(math.floor(cx - 2 * r), math.ceil(cx + 2 * r) + 1):
        for z in range(math.floor(cz - 2 * r), math.ceil(cz + 2 * r) + 1):
            dx, dz = x + 0.5 - cx, z + 0.5 - cz
            if max(abs(dx * ux + dz * uz), abs(dz * ux - dx * uz)) <= r + 1e-9:
                out.add((x, z))
    return out


def _centre_inside(m, e):
    b = e.shape.bounds()
    return m.inside_walls((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)


def _targets_4(m):
    """Bâtiments contrôlés par 4 et 5 : dans l'enceinte seulement, en --avant comme en mode normal (péages, faubourgs,
    hameaux, moulin… sont hors du plan logique du hub)."""
    for i, e in m.elements.items():
        if i in m.lots:
            continue  # contrôlé lot par lot
        if m.categories[i] in BATI and e.kind not in GROUP_KINDS and e.shape.kind in ("rect", "circle") and _centre_inside(m, e):
            yield i, e


def ctrl4_doors(m, rep):
    for i, e in _targets_4(m):
        if m.avant and i not in m.portes:
            continue
        d = m.portes.get(i)
        if d is None:
            rep.err(4, i, "pas de « porte » déclarée")
            continue
        px, pz = d["porte"]
        tag = "porte déduite" if d["deduite"] else "porte"
        if e.shape.edge(px, pz) > 0.5 + 1e-9:
            rep.err(4, i, f"{tag} hors du bord de l'emprise", (px, pz))
            continue
        if e.shape.kind == "rect":
            f = (d.get("facade") or "").lower()
            v = e.shape.v
            if f not in DIRS:
                rep.err(4, i, f"façade « {d.get('facade')} » invalide")
                continue
            f = {"north": "nord", "south": "sud", "east": "est", "west": "ouest"}.get(f, f)
            side = {"nord": v[1], "sud": v[3], "ouest": v[0], "est": v[2]}[f]
            on = abs((pz if f in ("nord", "sud") else px) - side) <= 0.5 + 1e-9
            if not on:
                rep.err(4, i, f"{tag} pas sur la façade {f}", (px, pz))
                continue
            lo, hi = (v[0], v[2]) if f in ("nord", "sud") else (v[1], v[3])
            along = px if f in ("nord", "sud") else pz
            width = hi - lo
            if abs(along - (lo + hi) / 2) > max(1.0, 0.25 * width) + 1e-9 and not d.get("decentree"):
                rep.err(4, i, f"{tag} décentrée sur la façade {f} (largeur {width:g}) sans « porte_decentree »", (px, pz))
        if not near_cells(px, pz, m.path_cells, 1.0):
            what = f"{tag} côté {d.get('facade')}" if d["deduite"] else tag
            rep.err(4, i, f"{what} : aucun chemin ni place à ≤ 1 bloc", (px, pz), key=(4, i, "sans chemin"))
        porte_batiment(m, rep, i, e, d)
    # Ce qui ne peut pas porter une porte unique (groupe de maisons, arc) doit être découpé en lots qui ont la leur.
    if not m.avant:
        for i, e in m.elements.items():
            if m.categories[i] not in BATI or e.parent is not None or i in m.lots or not _centre_inside(m, e):
                continue
            if e.kind == "zone_libre" or (e.shape.kind in ("rect", "circle") and e.kind not in GROUP_KINDS):
                continue
            rep.err(4, i, f"{e.kind} ({e.shape.kind}) sans « lots » : aucune façade ni porte pour ce qu'il contient",
                    key=(4, i, "lots"))
        if m.lots:
            rep.infos.append(f"Contrôle 4 : {sum(len(v) for v in m.lots.values())} lots contrôlés un par un (porte, façade, "
                             "recouvrement) : " + ", ".join(f"{p} {len(v)}" for p, v in sorted(m.lots.items())))
        for i in sorted(i for i, e in m.elements.items() if e.kind == "zone_libre" and _centre_inside(m, e)):
            rep.a_valider.append(Defect(4, i, "zone réservée : les maisons que ZonesLibres y pose ne sont pas déclarées lot "
                                              "par lot (question 11)"))
    # Groupes (maisons en polygone, zones libres) : un bord à <= 1 bloc d'un chemin de rang 2 ou 3.
    for i, e in m.elements.items():
        if e.kind not in GROUP_KINDS:
            continue
        if not _centre_inside(m, e):
            continue
        cells = set()
        for n in m.nodes:
            if n.kind == "chemin" and (m.avant or n.rang is None or n.rang >= 2):
                cells |= n.shape.cells()
        if cells_distance(e.shape.cells(), cells) > 2 + 1e-9:
            rep.err(4, i, "groupe sans chemin de rang 2 ou 3 à ≤ 1 bloc de son bord", key=(4, i, "groupe"))


def porte_batiment(m, rep, i, e, d):
    """La porte du bâtiment déclarée à part de l'entrée de la parcelle (conception B2b §8.1) : dans l'emprise, et du côté
    de la façade, à moins de la moitié de la profondeur de son bord. « entree_ouverte » : un booléen."""
    ouverte = d.get("ouverte")
    if ouverte is not None and not isinstance(ouverte, bool):
        rep.err(4, i, f"« entree_ouverte » doit valoir true ou false, pas « {ouverte} »")
    pb = d.get("batiment")
    if pb is None:
        return
    if not (isinstance(pb, (list, tuple)) and len(pb) == 2 and all(isinstance(v, (int, float)) for v in pb)):
        rep.err(4, i, f"« porte_batiment » invalide : {pb}")
        return
    bx, bz = float(pb[0]), float(pb[1])
    if not e.shape.contains(bx, bz) and e.shape.edge(bx, bz) > 0.5 + 1e-9:
        rep.err(4, i, "porte du bâtiment hors de l'emprise", (bx, bz))
        return
    nrm = m.normal(e, d)
    if nrm is None:
        rep.err(4, i, f"porte du bâtiment : façade « {d.get('facade')} » invalide", (bx, bz))
        return
    px, pz = d["porte"]
    inward = (px - bx) * nrm[0] + (pz - bz) * nrm[1]
    if e.shape.kind == "circle":
        depth = 2 * e.shape.v[2]
    else:
        b = e.shape.bounds()
        depth = (b[2] - b[0]) * abs(nrm[0]) + (b[3] - b[1]) * abs(nrm[1])
    if inward < -0.5 - 1e-9 or inward > depth / 2 + 1e-9:
        rep.err(4, i, f"porte du bâtiment à {inward:g} blocs du bord de la façade {d.get('facade')} (profondeur {depth:g}) : "
                      "pas du côté de la façade", (bx, bz))


def _targets_5(m):
    return [n for n in m.nodes if n.kind in ("chemin", "place")]


def ctrl5_facade(m, rep):
    targets = _targets_5(m)
    for i, e in _targets_4(m):
        d = m.portes.get(i)
        if d is None:
            continue
        own = {n.id for n in targets if i in fin_targets(n)}
        cand = [n for n in targets if n.id not in own]
        cells = e.shape.cells()
        dists = []
        eb = e.shape.bounds()
        for n in cand:
            nb = n.shape.bounds()
            lb = math.hypot(max(0, nb[0] - eb[2], eb[0] - nb[2]), max(0, nb[1] - eb[3], eb[1] - nb[3]))
            dists.append((lb, n))
        dists.sort(key=lambda t: t[0])
        best, exact = math.inf, []
        for lb, n in dists:
            if lb > best + 4:
                break
            dd = cells_distance(cells, n.shape.cells())
            exact.append((dd, n))
            best = min(best, dd)
        admitted = [n for dd, n in exact if dd <= best + 2 + 1e-9]
        if not admitted:
            rep.err(5, i, "aucun chemin ni place")
            continue
        nrm = m.normal(e, d)
        if nrm is None:
            rep.err(5, i, f"façade « {d.get('facade')} » invalide")
            continue
        px, pz = d["porte"][0] + 3 * nrm[0], d["porte"][1] + 3 * nrm[1]
        ids = sorted(n.id for n in admitted)
        if not any(near_cells(px, pz, n.shape.cells(), 1.0) for n in admitted):
            rep.err(5, i, f"la façade {d.get('facade')} ne regarde pas le chemin le plus proche ({', '.join(ids)})",
                    (px, pz), key=(5, i))
        if not m.avant:
            r = d.get("regarde")
            if r not in ids:
                rep.err(5, i, f"regarde « {r} » ≠ chemin le plus proche ({', '.join(ids)})", key=(5, i, "regarde"))


def _checked_nodes(m):
    return [n for n in m.nodes if n.kind in ("chemin", "pont") or (n.kind == "place" and n.degagee)] + m.degages


def _tolerance(m, e_id, nodes):
    """Cases de chemin pardonnées à `e_id` : bout d'une allée dont un « fin » vise cet élément (contrôle 6 b)."""
    out = set()
    e = m.elements[e_id]
    for n in nodes:
        if e_id not in fin_targets(n) or not n.endpoints():
            continue
        p = min(n.endpoints(), key=lambda q: e.shape.outside(*q))
        r = n.shape.width / 2 + 1
        out |= {c for c in n.shape.cells() if math.hypot(c[0] + 0.5 - p[0], c[1] + 0.5 - p[1]) <= r}
    return out


def _obstacles(m):
    for i, e in m.elements.items():
        if e.kind in INFRA_KINDS or i in m.place_refs or i in m.traversables:
            continue
        yield i, e


def ctrl6_clear(m, rep):
    nodes = _checked_nodes(m)
    for i, e in _obstacles(m):
        if m.categories[i] in BATI:
            continue  # bâtiments : contrôle 9
        cells = e.shape.cells()
        tol = _tolerance(m, i, nodes)
        for n in nodes:
            hit = m.inner((cells & n.shape.cells()) - tol)
            if hit:
                c = min(hit)
                rep.err(6, i, f"posé sur {n.kind} « {n.id} » ({len(hit)} cases)", (c[0], c[1]), key=(6, i, n.id))
    for t in sorted(m.traversables):
        rep.infos.append(f"Contrôle 6 : « {t} » déclaré traversable")


def ctrl7_reserved(m, rep):
    if m.avant:
        return
    for i, b in m.batiments.items():
        if b.get("deplace") and i in m.reserve_ids:
            rep.err(7, i, "deplace sur un élément réservé à Duncan")
    for c in m.circ.get("chemins", []):
        r = c.get("remplace")
        if r and (slug(r) in m.reserve_ids or slug(r) in m.reserve_cles):
            rep.err(7, c.get("id", "?"), f"remplace un élément réservé « {r} »")
    for name, ops in m.circ.get("eaux", {}).get("variantes", {}).items():
        for op in ops:
            t = op.get("remplace") or op.get("supprime")
            if t and (slug(t) in m.reserve_ids or slug(t) in m.reserve_cles):
                rep.err(7, "eaux", f"variante {name} : touche l'eau réservée « {t} »")
    for t in sorted(m.traversables):
        if t in m.reserve_ids:
            rep.a_valider.append(Defect(7, t, "déclaré traversable, élément réservé"))
    zones = []
    for i in sorted(m.reserve_ids):
        if i in m.original:
            zones.append((i, m.original[i].cells()))
    if "fleuve" in m.reserve_cles:
        zones.append(("fleuve", next((s.cells() for wid, _, s in m.water if wid == "fleuve"), frozenset())))
    if "enceinte" in m.reserve_cles:
        zones.append(("enceinte", m.wall_cells()))
    geo = [(n.id, n.kind, n.shape) for n in m.nodes + m.degages if n.l1 and not n.existant]
    # Les nouvelles emprises des bâtiments déplacés aussi (conception §5.3 : jamais dans les quartiers 26/27 sans Duncan).
    geo += [(i, "deplace", m.elements[i].shape) for i, b in sorted(m.batiments.items())
            if b.get("deplace") and i in m.elements and i not in m.reserve_ids]
    for gid, kind, shape in geo:
        cells = shape.cells()
        for zid, zc in zones:
            if zid == gid:
                continue
            hit = cells & zc
            if hit:
                c = min(hit)
                rep.a_valider.append(Defect(7, gid, f"{kind} sur la zone réservée « {zid} » ({len(hit)} cases)", (c[0], c[1])))


def _wall_cells(self):
    if getattr(self, "_walls", None) is None:
        out = set()
        enc = self.enceinte
        if enc.get("hexagone"):
            out |= Shape("band", pts=enc["hexagone"], width=WALL_WIDTH, closed=True).cells()
        for t in enc.get("tours", []):
            out |= Shape("circle", [t["c"][0], t["c"][1], t["r"]]).cells()
        for w in enc.get("murs_interieurs", []):
            out |= Shape("band", pts=w["line"], width=WALL_WIDTH).cells()
        self._walls = out
    return self._walls


Model.wall_cells = _wall_cells


def ctrl8_centre(m, rep):
    if m.avant:
        rep.infos.append("Contrôle 8 : non applicable à --avant (aucune catégorie déclarée aujourd'hui)")
        return
    hub = m.circ.get("hub")
    if not hub:
        rep.err(8, "hub", "polygone « hub » absent")
        return
    hub_cells = Shape("poly", pts=hub).cells()
    inside, counts = [], {}
    for i, e in m.elements.items():
        if e.kind not in HUB_KINDS or not (e.shape.cells() & hub_cells):
            continue
        b = m.batiments.get(i)
        if not b or "categorie" not in b:
            rep.err(8, i, "dans le hub mais absent de « batiments » (catégorie obligatoire)")
            continue
        cat = b["categorie"]
        inside.append((i, cat))
        counts[cat] = counts.get(cat, 0) + 1
    for i, b in m.batiments.items():
        cat = b.get("categorie")
        if cat is None:
            continue
        if cat not in CATEGORIES:
            rep.err(8, i, f"catégorie inconnue « {cat} »")
            continue
        e = m.elements.get(i)
        if cat == "decor" and e is not None:
            if e.kind in HUB_KINDS and not m.is_coin(e):
                rep.err(8, i, f"« decor » refusé pour un élément de kind {e.kind}")
            if not b.get("pourquoi"):
                rep.err(8, i, "« decor » sans « pourquoi »")
    g = sum(counts.get(c, 0) for c in GAMEPLAY)
    den = g + counts.get("maison", 0) + counts.get("parcelle_hutte", 0)
    pct = g / den if den else 1.0
    lignes = [f"{i} : {c}" for i, c in sorted(inside)]
    lignes.append(f"gameplay = {g}/{den} = {pct:.0%} (seuil {SEUIL_CENTRE:.0%})")
    for h in m.circ.get("hors_centre", []):
        lignes.append(f"hors centre : {h.get('id')} → {h.get('vers')} ({h.get('pourquoi')})")
    # Marge : combien de maisons ou parcelles de plus le hub supporte avant de passer sous le seuil. Un 83 % à marge 0
    # tombe au premier bâtiment ordinaire ajouté : le pourcentage seul ne dit pas si la preuve est solide.
    marge = max(0, math.floor(g / SEUIL_CENTRE - den + 1e-9))
    lignes.append(f"marge = {marge} maison(s) ou parcelle(s) de plus avant de passer sous le seuil")
    sans = sorted(i for i, b in m.batiments.items() if "categorie" not in b)
    if sans:
        lignes.append("sans catégorie (hors du hub, sinon erreur) : " + ", ".join(sans))
    rep.centre = {"pourcentage": pct, "gameplay": g, "denominateur": den, "marge": marge, "lignes": lignes}
    for i, cat in inside:
        if cat == "maison":
            rep.err(8, i, "maisons ordinaires dans le hub : elles vont aux bords ou dans une zone résidentielle")
    if pct < SEUIL_CENTRE:
        rep.err(8, "hub", f"centre-ville à {pct:.0%} de boutiques et services (< {SEUIL_CENTRE:.0%})")
    axe = set()
    for n in m.nodes:
        if n.kind == "chemin" and n.rang == 1:
            axe |= n.shape.cells() & hub_cells
    for i, cat in inside:
        if cat in ("maison", "parcelle_hutte") and cells_distance(m.elements[i].shape.cells(), axe) <= 3 + 1e-9:
            rep.err(8, i, f"{cat} à ≤ 3 blocs de l'axe de rang 1")


def ctrl9_overlaps(m, rep):
    group = [(i, e) for i, e in m.elements.items() if m.categories[i] in BATI]
    portes = [(i, e) for i, e in m.elements.items() if m.categories[i] == "porte_ville"]
    pairs = []
    for a in range(len(group)):
        for b in range(a + 1, len(group)):
            pairs.append((group[a], group[b]))
        for p in portes:
            pairs.append((group[a], p))
    for (i, e), (j, f) in pairs:
        if e.parent == j or f.parent == i:
            continue  # un lot est dans son parent par construction
        eb, fb = e.shape.bounds(), f.shape.bounds()
        if eb[0] > fb[2] + 1 or fb[0] > eb[2] + 1 or eb[1] > fb[3] + 1 or fb[1] > eb[3] + 1:
            continue
        hit = m.inner(e.shape.cells() & f.shape.cells())
        if hit:
            c = min(hit)
            rep.err(9, i, f"recouvre « {j} » ({len(hit)} cases)", (c[0], c[1]), key=(9, i, j))
    nodes = _checked_nodes(m)
    for i, e in group:
        # Un groupe loti est un îlot que ses venelles traversent : ce sont ses lots qui ne doivent rien recouvrir.
        if e.kind == "zone_libre" or i in m.traversables or i in m.lots:
            continue
        cells = e.shape.cells()
        tol = _tolerance(m, i, nodes)
        for n in nodes:
            hit = m.inner((cells & n.shape.cells()) - tol)
            if hit:
                c = min(hit)
                rep.err(9, i, f"empiète sur {n.kind} « {n.id} » ({len(hit)} cases)", (c[0], c[1]), key=(9, i, n.id))


def ctrl10_rotation(m, rep):
    if m.avant:
        return
    for i, b in m.batiments.items():
        e = m.elements.get(i)
        f = (b.get("facade") or "")
        if e is None or e.shape.kind != "rect" or not isinstance(f, str) or f.lower() not in DIRS:
            continue
        before = m.deduce(Element(e.data, e.source), m.routes)
        if before is None:
            continue
        axis = lambda d: "ns" if d in ("nord", "sud", "north", "south") else "eo"
        if axis(before[0]) != axis(f.lower()):
            v = e.shape.v
            w_ns, w_eo = v[2] - v[0], v[3] - v[1]
            x, y = (w_ns, w_eo) if axis(before[0]) == "ns" else (w_eo, w_ns)
            rep.warn(10, i, f"rotation 90° ({before[0]} → {f}) : largeur de façade {x:g} → {y:g}, structure à reprendre en B")


# ---------------------------------------------------------------- contrôle 11 : l'enceinte réelle

def jround(v):
    """Math.round du Java (demi vers +∞), pas l'arrondi bancaire de Python."""
    return int(math.floor(v + 0.5))


def _crosses(p1, p2, q1, q2):
    """Port de CitePlan.Geo.crosses."""
    def cross(a, b, c):
        return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
    d1, d2, d3, d4 = cross(q1, q2, p1), cross(q1, q2, p2), cross(p1, p2, q1), cross(p1, p2, q2)
    return (d1 > 0) != (d2 > 0) and (d3 > 0) != (d4 > 0)


def _intersection(p1, p2, q1, q2):
    rx, rz, sx, sz = p2[0] - p1[0], p2[1] - p1[1], q2[0] - q1[0], q2[1] - q1[1]
    t = ((q1[0] - p1[0]) * sz - (q1[1] - p1[1]) * sx) / (rx * sz - rz * sx)
    return p1[0] + t * rx, p1[1] + t * rz


class Rempart:
    """Reconstruction de l'emprise au sol du rempart (CiteWalls + Rempart + Courtines + Tour) : côtés de l'hexagone et
    murs intérieurs dans leur épaisseur, tours d'angle, bastion nord, tours de la porte sud, jonctions et flancs, et les
    percements que le générateur ouvre là où une rue franchit un mur (portes ouest et est, poternes)."""

    def __init__(self, m):
        enc = m.enceinte
        hexa = [[float(a), float(b)] for a, b in (enc.get("hexagone") or [])]
        self.cotes = []
        if hexa:
            cx = sum(p[0] for p in hexa) / len(hexa)
            cz = sum(p[1] for p in hexa) / len(hexa)
            for i in range(len(hexa)):
                self.cotes.append(self._cote(f"mur {i}", hexa[i], hexa[(i + 1) % len(hexa)], True, cx, cz))
        for k, w in enumerate(enc.get("murs_interieurs", [])):
            a, b = w["line"][0], w["line"][1]
            self.cotes.append(self._cote(w.get("name", f"mur intérieur {k}"), [float(a[0]), float(a[1])],
                                         [float(b[0]), float(b[1])], False, 0, 0))
        roads = self._roads(m)
        for c in self.cotes:
            for name, pts, width, short in roads:
                self._openings(c, name, pts, width, short)
        # Rempart.corners() puis junctions() puis flanks() : l'ordre compte, un flanc évite les tours déjà posées.
        self.rounds = []
        for t in enc.get("tours", []):
            self.rounds.append(("tour d'angle", jround(t["c"][0]), jround(t["c"][1]), jround(t["r"])))
        if hexa:
            self.rounds.append(("bastion nord", int(hexa[0][0]), int(hexa[0][1]), BASTION_R))
        for x, z, r in PORTE_TOURS:
            self.rounds.append(("tour de la porte sud", x, z, r))
        for c in self.cotes:
            if c["outer"]:
                continue
            for end in (c["a"], c["b"]):
                x, z = jround(end[0]), jround(end[1])
                if not any(math.hypot(rx - x, rz - z) < JONCTION_CONNUE for _, rx, rz, _ in self.rounds):
                    self.rounds.append(("jonction", x, z, JONCTION_R))
        for c in self.cotes:
            if not c["outer"]:
                continue
            count = max(1, jround(c["len"] / FLANC_PAS))
            for k in range(count):
                s = c["len"] * (k + 0.5) / count
                px = c["a"][0] + c["tx"] * s + c["nx"] * FLANC_RECUL
                pz = c["a"][1] + c["tz"] * s + c["nz"] * FLANC_RECUL
                x, z = jround(px - 0.5), jround(pz - 0.5)
                ok = all(math.hypot(rx - x, rz - z) > r + FLANC_ECART_TOUR for _, rx, rz, r in self.rounds)
                ok = ok and all(abs(s - o[0]) > o[1] + FLANC_ECART_OUVERTURE for o in c["openings"])
                ok = ok and not in_gate(x, z, FLANC_ECART_PORTE)
                if ok:
                    self.rounds.append(("tour de flanc", x, z, FLANC_R))
        self.cells = {}      # case -> ce qui l'occupe
        self.passages = set()
        self._rasterize()
        # Rempart.cityGates() : une tour-porte carrée à cheval sur chaque percement d'un mur intérieur (PortesDeVille).
        # Elle sort de l'épaisseur du mur, donc de l'emprise exportée : gardée à part, ajoutée par emprise_rempart.
        self.tours_portes = {}
        self.tours_portes_passages = set()
        self._city_gates()

    @staticmethod
    def _cote(name, a, b, outer, cx, cz):
        length = math.hypot(b[0] - a[0], b[1] - a[1]) or 1.0
        tx, tz = (b[0] - a[0]) / length, (b[1] - a[1]) / length
        nx, nz = -tz, tx
        if outer and (a[0] - cx) * nx + (a[1] - cz) * nz < 0:
            nx, nz = -nx, -nz
        return {"name": name, "a": a, "b": b, "outer": outer, "len": length, "tx": tx, "tz": tz, "nx": nx, "nz": nz,
                "openings": []}

    @staticmethod
    def _roads(m):
        """CitePlan.roads après le plan logique (CiteCirculation.apply, étape 4) : les routes non remplacées, puis chaque
        chemin pavé (ni volée, ni ruelle). « short » : CiteWalls.stopsShort (rang ≥ 3 ou « fin » simple)."""
        chemins = m.circ.get("chemins", []) if not m.avant else []
        replaced = {c.get("remplace") for c in chemins if c.get("remplace")}
        paths = {c["id"]: c for c in chemins if "id" in c}
        out = []

        def short(name):
            p = paths.get(name)
            return p is not None and (p.get("rang", 3) >= 3 or isinstance(p.get("fin"), str))
        for r in m.routes:
            if r["name"] not in replaced:
                out.append((r["name"], r["line"], float(r["largeur"]), short(r["name"])))
        for c in chemins:
            if c.get("escalier") or c.get("ref") or "line" not in c:
                continue
            out.append((c["id"], c["line"], float(c["largeur"]), short(c["id"])))
        return out

    @staticmethod
    def _openings(c, name, pts, width, short):
        """Port de CiteWalls.openings : (s, demi-largeur, rue)."""
        half = width / 2 + OUVERTURE_MARGE
        a, b = c["a"], c["b"]

        def along(x, z):
            return (x - a[0]) * c["tx"] + (z - a[1]) * c["tz"]
        for i in range(len(pts) - 1):
            if _crosses(pts[i], pts[i + 1], a, b):
                c["openings"].append((along(*_intersection(pts[i], pts[i + 1], a, b)), half, name))
        if short:
            return
        for end in (pts[0], pts[-1]):
            if dist_seg(end[0], end[1], a, b) < OUVERTURE_BOUT:
                c["openings"].append((max(0.0, min(c["len"], along(end[0], end[1]))), half, name))

    def _rasterize(self):
        for label, rx, rz, r in self.rounds:
            k = r + 1
            for dx in range(-k, k + 1):
                for dz in range(-k, k + 1):
                    if math.hypot(dx, dz) <= r + TOUR_BORD:
                        self.cells.setdefault((rx + dx, rz + dz), f"{label} ({rx}, {rz}) r{r}")
        h = MUR_EPAISSEUR / 2
        for c in self.cotes:
            a, b = c["a"], c["b"]
            x0, x1 = int(math.floor(min(a[0], b[0]) - h)) - 1, int(math.ceil(max(a[0], b[0]) + h)) + 1
            z0, z1 = int(math.floor(min(a[1], b[1]) - h)) - 1, int(math.ceil(max(a[1], b[1]) + h)) + 1
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    px, pz = x + 0.5 - a[0], z + 0.5 - a[1]
                    s = px * c["tx"] + pz * c["tz"]
                    d = px * c["nx"] + pz * c["nz"]
                    if s < 0 or s > c["len"] or not (-h <= d < h):
                        continue
                    # Une tour n'est jamais percée (Courtines.draw saute les cases d'une tour) : seule la courtine l'est.
                    if self.cells.setdefault((x, z), c["name"]) == c["name"] and \
                            any(abs(s - o[0]) <= o[1] for o in c["openings"]):
                        self.passages.add((x, z))

    def openings(self):
        return [(c["name"], o) for c in self.cotes for o in c["openings"]]

    def _city_gates(self):
        """Port de Rempart.cityGates() et de PortesDeVille.inPassage : la boîte s0..s1 × d0..d1 de chaque tour-porte, et le
        passage voûté (|s - o| ≤ demi-largeur - 0,5) où une rue la traverse."""
        h = MUR_EPAISSEUR / 2
        for c in self.cotes:
            if c["outer"]:
                continue
            for o in c["openings"]:
                mx, mz = c["a"][0] + c["tx"] * o[0], c["a"][1] + c["tz"] * o[0]
                if any(math.hypot(mx - rx, mz - rz) <= r + o[1] + TOUR_PORTE_COTE for _, rx, rz, r in self.rounds):
                    continue
                s0, s1 = o[0] - o[1] - TOUR_PORTE_COTE, o[0] + o[1] + TOUR_PORTE_COTE
                d0, d1 = -h - TOUR_PORTE_SAILLIE, h + TOUR_PORTE_SAILLIE
                label = f"tour-porte de {c['name']} ({jround(mx)}, {jround(mz)})"
                reach = max(abs(s0), abs(s1)) + abs(d0) + 2
                for x in range(int(math.floor(mx - reach)), int(math.ceil(mx + reach)) + 1):
                    for z in range(int(math.floor(mz - reach)), int(math.ceil(mz + reach)) + 1):
                        px, pz = x + 0.5 - c["a"][0], z + 0.5 - c["a"][1]
                        s = px * c["tx"] + pz * c["tz"]
                        d = px * c["nx"] + pz * c["nz"]
                        if s0 <= s <= s1 and d0 <= d < d1:
                            self.tours_portes.setdefault((x, z), label)
                            if abs(s - o[0]) <= o[1] - TOUR_PORTE_RETRAIT:
                                self.tours_portes_passages.add((x, z))


def in_gate(x, z, margin):
    """Rempart.inGate : la boîte du châtelet de la porte sud, sans borne au sud."""
    return GATE[0] - margin <= x <= GATE[2] + margin and z >= GATE[1] - margin


def emprise_rempart(m, rempart=None):
    """(cases du rempart -> ce qui l'occupe, cases de passage) : murs.json de l'export s'il est là, sinon la reconstruction."""
    r = rempart or Rempart(m)
    if m.murs:
        cells = {(int(x), int(z)): "rempart (murs.json)" for x, z in m.murs.get("rempart", [])}
        passages = {(int(x), int(z)) for x, z in m.murs.get("passages", [])}
    else:
        cells, passages = dict(r.cells), set(r.passages)
    # Les tours-portes des murs intérieurs : tout leur pied est rempart, leur passage voûté est un percement
    for c, label in r.tours_portes.items():
        cells.setdefault(c, label)
    piles = set(r.tours_portes) - r.tours_portes_passages
    return cells, (passages - piles) | r.tours_portes_passages


def ecart_emprises(m):
    """Cases de murs.json sans case reconstruite à ≤ 1 case (Chebyshev), et l'inverse : la preuve que la reconstruction
    du contrôleur est bien le mur du générateur. None sans murs.json."""
    if not m.murs:
        return None
    exp = {(int(x), int(z)) for x, z in m.murs.get("rempart", [])}
    rec = set(Rempart(m).cells)

    def loin(src, ref):
        return sorted(c for c in src if not any((c[0] + dx, c[1] + dz) in ref for dx in (-1, 0, 1) for dz in (-1, 0, 1)))
    return {"export_seul": loin(exp, rec), "reconstruction_seule": loin(rec, exp)}


def ctrl11_enceinte(m, rep):
    """Aucun bâtiment, lot, place, dégagé ou chemin de l'intérieur sur l'emprise réelle du rempart, sauf la porte sud et
    sa barbacane (boîte du châtelet, catégorie porte_ville), les percements que le générateur ouvre pour une rue (portes
    ouest et est, poternes : un chemin y passe, un bâtiment jamais) et les ponts. Aucun élément dont le centre est dans
    l'enceinte ne déborde de l'hexagone.

    Une poterne est déclarée par la rue qui franchit le mur : c'est elle qui fait percer CiteWalls. La clé facultative
    plan-circulation.json › poternes ([{"id", "c": [x, z]}]) nomme une poterne voulue ; elle est refusée si aucune rue ne
    perce le mur à cet endroit.

    Sols et zones bornés par les murs par nature (plateforme, escalier, quartiers 26/27) ne sont pas contrôlés sur le
    rempart. Les pièces réservées à Duncan (contrôle 7) et le décor vont « à valider » au lieu d'être des erreurs :
    les redessiner est une décision réservée (fiche, point 3)."""
    if m.avant or not m.hexagon:
        return
    r = None if m.murs else Rempart(m)
    walls, passages = emprise_rempart(m, r)
    if r is not None:
        ouv = sorted({o[2] for _, o in r.openings()})
        rep.infos.append(f"Contrôle 11 : rempart reconstruit ({len(r.rounds)} tours, {len(walls)} cases), percements : "
                         + (", ".join(ouv) or "aucun"))
        for p in m.circ.get("poternes", []):
            c = p.get("c") or [0, 0]
            if not any(math.hypot(c[0] - (cot["a"][0] + cot["tx"] * o[0]), c[1] - (cot["a"][1] + cot["tz"] * o[0])) <= o[1]
                       for cot in r.cotes for o in cot["openings"]):
                rep.err(11, p.get("id", "poterne"), "poterne déclarée sans rue qui perce le mur à cet endroit",
                        (c[0], c[1]), key=(11, p.get("id"), "poterne"))
    else:
        rep.infos.append(f"Contrôle 11 : rempart lu dans {MURS_EXPORT} ({len(walls)} cases, {len(passages)} de passage)")
    gate = {c for c in walls if in_gate(c[0], c[1], 0)}

    def report(ident, msg, cell, key, souple):
        if souple:
            rep.a_valider.append(Defect(11, ident, msg + " (pièce réservée ou décor)", cell, key=key))
        else:
            rep.err(11, ident, msg, cell, key=key)

    def check(ident, cells, chemin, souple):
        hit = (cells & walls.keys()) - gate - (passages if chemin else set())
        if hit:
            parts = sorted({walls[h] for h in hit})
            report(ident, f"posé sur le rempart ({len(hit)} cases : {', '.join(parts[:3])}" + (", …" if len(parts) > 3 else "")
                   + ")", min(hit), (11, ident, "rempart"), souple)

    for i, e in m.elements.items():
        if m.categories[i] == "porte_ville" or e.kind in ("pont", "porte") or i in m.place_refs or not _centre_inside(m, e):
            continue
        souple = i in m.reserve_ids or m.categories[i] == "decor"
        cells = e.shape.cells()
        if e.kind not in INFRA_KINDS:
            check(i, cells, False, souple)
        out = {c for c in cells if not m.inside_walls(c[0] + 0.5, c[1] + 0.5)} - gate
        if out:
            report(i, f"déborde hors de l'enceinte ({len(out)} cases)", min(out), (11, i, "hors"), souple)
    refs = {v: k for k, v in m.place_refs.items()}
    for n in m.nodes + m.degages:
        if n.kind in ("pont", "porte"):
            continue
        cells = n.shape.cells()
        if not m.inner(cells):
            continue  # route de campagne : hors du plan logique
        check(n.id, cells, n.kind == "chemin", refs.get(n.id) in m.reserve_ids)


CONTROLES = (ctrl1_graph, ctrl2_dead_ends, ctrl3_water, ctrl4_doors, ctrl5_facade, ctrl6_clear, ctrl7_reserved,
             ctrl8_centre, ctrl9_overlaps, ctrl10_rotation, ctrl11_enceinte)


def run(sources, avant=False, variante="rigole"):
    """Un passage complet ; renvoie un Report."""
    rep = Report("Plan actuel (--avant)" if avant else f"Plan logique — variante {variante}")
    if not avant and not sources.get("circulation"):
        rep.err(0, CIRCULATION, "absent : rien à contrôler sans le plan logique (seul --avant est possible)")
        return rep
    m = Model(sources, avant, variante, rep)
    for c in CONTROLES:
        c(m, rep)
    if not avant:
        before = {d.key for d in run(sources, avant=True).errors}
        for d in rep.errors:
            d.preexistant = d.key in before
    return rep


def run_variantes(sources, variante="toutes"):
    """Renvoie (reports, ok). « actuel » est un témoin : il doit échouer au contrôle 3 sur un chemin de rang 1 hors
    escalier (l'axe sud), et sur une eau que les autres variantes remplacent ou suppriment (le Canal sud)."""
    circ = sources.get("circulation") or {}
    if not circ:
        return [run(sources)], False
    names = list(circ.get("eaux", {}).get("variantes", {}).keys()) if variante == "toutes" else [variante]
    if not names:
        names = ["actuel"]
    reports, ok = [], True
    rang1 = {c["id"] for c in circ.get("chemins", []) if c.get("rang") == 1 and not c.get("escalier")}
    # Les eaux que les autres variantes modifient (le Canal sud) : c'est sur elles que le témoin doit échouer.
    eaux_en_jeu = {slug(op.get("remplace") or op.get("supprime")) for ops in circ.get("eaux", {}).get("variantes", {}).values()
                   for op in ops if op.get("remplace") or op.get("supprime")}
    for v in names:
        r = run(sources, variante=v)
        reports.append(r)
        if v == "actuel" and variante == "toutes":
            temoin = any(d.id in rang1 and d.key[-1] in eaux_en_jeu for d in r.ctrl(3))
            r.infos.append("Témoin « actuel » : " + ("échoue bien au contrôle 3 sur l'axe de rang 1, sur l'eau que les variantes changent"
                                                       if temoin else "NE détecte PAS l'eau des variantes sur l'axe de rang 1 "
                                                       "(hors escalier) : le contrôle 3 ne prouve rien"))
            ok = ok and temoin
        else:
            ok = ok and r.ok
    if variante == "toutes" and "actuel" not in names:
        ok = False
    return reports, ok


def main(argv=None):
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--avant", action="store_true", help="contrôle le plan actuel")
    ap.add_argument("--variante", default="toutes", help="rigole | suppression | actuel | toutes")
    ap.add_argument("--json", help="écrit le rapport en JSON dans ce fichier")
    ap.add_argument("--res", default=str(RES), help=argparse.SUPPRESS)
    a = ap.parse_args(argv)
    sources = load_sources(a.res)
    if a.avant:
        reports = [run(sources, avant=True)]
        ok = reports[0].ok
    else:
        reports, ok = run_variantes(sources, a.variante)
        if a.variante == "toutes" and "actuel" not in [r.title.rsplit(" ", 1)[-1] for r in reports]:
            print("Variante témoin « actuel » absente de plan-circulation.json › eaux.variantes")
    for r in reports:
        print(r.text())
        print()
    print("SORTIE :", 0 if ok else 1)
    if a.json:
        with open(a.json, "w", encoding="utf-8") as f:
            json.dump({"ok": ok, "rapports": [r.as_dict() for r in reports]}, f, ensure_ascii=False, indent=2)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
