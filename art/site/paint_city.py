"""Plan peint de la Cité impériale (texture de la carte posée sur la table).

Numpy pur (pas de bpy) : se lance aussi hors Blender pour itérer vite :

    python art/site/paint_city.py            # écrit previews/_city_plan.png (PIL requis)
    python art/site/paint_city.py manifest   # recopie les hotspots_uv dans site/assets/manifest.json

Géométrie recopiée du plan chiffré validé par Duncan (worktree mc-cite-imperiale) :
mod/src/main/resources/interregne/cite_imperiale/plan.json (+ plan-palais, plan-boutiques, plan-decor,
plan-jardins, plan-vie). Origine = fontaine, x vers l'est, z vers le sud, en blocs. Si le plan bouge,
recopier ici les coordonnées : rien n'est inventé, seuls l'habillage peint et le découpage des toits
le sont.
"""
import math
import os
import sys
import json
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import paint2d as p2

# Cadrage : la cité et ses abords proches, nord en haut, rapport 4:3 (texture 2048 x 1536).
X0, X1, Z0, Z1 = -400.0, 400.0, -318.0, 282.0

# ------------------------------------------------------------------ lieux cliquables (sceaux HTML)
# (x, z) en blocs, pris au centre du bâtiment dans plan.json.
PLACES = {
    'palais': (0, -220),             # Palais impérial, rect [-50,-250,50,-190]
    'place': (0, -2),                # Place de la fontaine, cercle (0,0) r30, au creux du croissant
    'etals': (54.9, -4.2),           # Étals du marché : arc (0,-140) r144-149, pris à 68°
    'hotel_de_ville': (33.5, -72),   # Parcelle hôtel de ville [17,-92,50,-52]
    'eglise': (-32, -78),            # Église et clocher [-46,-100,-18,-56]
    'banque': (78.5, 12.5),          # [65,0,92,25]
    'hotel_ventes': (44.5, 27),      # [28,12,61,42]
    'taverne': (-78.5, 12.5),        # [-92,0,-65,25]
    'forge': (-85.5, 64.5),          # [-98,55,-73,74]
    'ecuries': (-32, 112),           # [-50,100,-14,124]
    'atelier_armes': (79, 103.5),    # [64,92,94,115]
    'tour_mage': (122, 88),          # cercle (122,88) r10
    'enchanteur': (101, 41),         # [94,32,108,50]
    'apothicaire': (109, 64),        # [100,55,118,73]
    'bazar': (-92.5, 40),            # [-105,30,-80,50]
    'bijouterie': (-110.5, 62.5),    # [-118,55,-103,70]
    'casino': (-45.5, 27),           # [-63,12,-28,42]
    'stand_tir': (48.5, 76),         # [26,66,71,86]
    'porte_sud': (0, 165),           # porte et barbacane [-20,138,20,246]
}


def uv_of(x, z):
    return [round((x - X0) / (X1 - X0), 4), round(1 - (z - Z0) / (Z1 - Z0), 4)]


def hotspots_uv():
    out = {'_note': "u vers la droite, v vers le haut, origine en bas à gauche de la carte vue de dessus "
                    "(haut de la carte = nord = -z). Calculés depuis plan.json par art/site/paint_city.py"}
    out.update({k: uv_of(*v) for k, v in PLACES.items()})
    return out


# ------------------------------------------------------------------ géométrie (plan.json)
HEX = [(0, -300), (245, -175), (245, 80), (0, 150), (-245, 80), (-245, -175)]
TOWERS = [(-245, -175), (245, -175), (-245, 80), (245, 80)]
INNER_WALLS = [[(-40, -125), (-150, 107)], [(40, -125), (150, 107)],
               [(-245, -175), (-40, -125)], [(245, -175), (40, -125)]]
PLATFORM = [(0, -293), (212, -185), (205, -178), (40, -130), (-40, -130), (-205, -178), (-212, -185)]
FOREST = [(-520, -440), (-180, -440), (-200, -330), (-280, -250), (-300, -150), (-380, -90), (-520, -80)]
ROCK = [(120, -440), (560, -440), (530, -260), (440, -180), (330, -160), (300, -230), (200, -330)]
FIELDS = [(-520, 215), (-300, 215), (-150, 290), (-60, 330), (60, 340), (160, 290), (300, 230), (440, 160),
          (560, 60), (560, 470), (-520, 470)]
RIVER = [(-560, 128), (-406, 120), (-262, 155), (-190, 175), (-118, 222), (-46, 255), (26, 270), (98, 238),
         (170, 200), (242, 183), (314, 155), (386, 125), (458, 80), (530, 2), (580, -100)]
RIVER_W = 90
CANALS = [([(-230, -168), (0, -140), (230, -168)], 5), ([(0, -128), (0, -24)], 3), ([(0, 30), (0, 140)], 3)]
BASIN = (0, -140, 12)
ROADS_OUT = [([(0, 246), (0, 470)], 9), ([(-245, -55), (-520, -60)], 7), ([(245, -55), (390, -75)], 7),
             ([(-125, 112), (-140, 135), (-185, 250), (-300, 330), (-520, 350)], 7),
             ([(125, 112), (140, 135), (185, 255), (300, 330), (560, 350)], 7)]
STREETS = [([(-101.5, -54.8), (-120, -60), (-150, -60), (-200, -56), (-250, -55)], 8),
           ([(101.5, -54.8), (120, -60), (150, -60), (200, -56), (250, -55)], 8),
           ([(0, 14), (0, 150)], 10),
           ([(-22, 48), (-62, 56), (-64, 92), (-100, 116)], 7),
           ([(22, 48), (80, 56), (98, 80), (104, 114)], 7),
           ([(-64, 92), (-61, 101)], 3), ([(98, 80), (88, 82)], 3),
           ([(-62, -31), (-57, -48)], 3), ([(60, -31), (58, -47)], 3)]
CRESCENT = (0, -140, 115, 150, 55, 125)
STALLS = (0, -140, 144, 149, 60, 120)
FOUNTAIN_PLACE = (0, 0, 30)
STAIR = (-15, -130, 15, -24)
TERRACES = [
    [(-238, -168), (-47, -121), (-67.5, -75), (-238, -75)], [(-67.5, -75), (-109.9, 20), (-238, 20), (-238, -75)],
    [(-109.9, 20), (-146, 101), (-238, 84), (-238, 20)],
    [(238, -168), (47, -121), (67.5, -75), (238, -75)], [(67.5, -75), (109.9, 20), (238, 20), (238, -75)],
    [(109.9, 20), (146, 101), (238, 84), (238, 20)]]
HOUSE_ZONES = [[(-9, 128), (-9, 141), (-30, 135), (-48, 130), (-48, 128)],
               [(-71, 78), (-128, 106), (-140, 103), (-126, 76), (-100, 77)],
               [(10, 92), (10, 118), (60, 118), (60, 95), (40, 90)],
               [(-45, 62), (-20, 62), (-20, 87), (-45, 87)],          # parcelle maisons colonie A
               [(20, 120), (45, 120), (45, 131), (20, 131)]]          # parcelle maisons colonie B
# jardins de la plateforme (plan-palais.json)
PARTERRES = [[(-128, -190), (-11, -190), (-11, -147), (-128, -162)], [(11, -190), (128, -190), (128, -162), (11, -147)]]
LABYRINTH = [(-54, -252), (-128, -215), (-128, -192), (-54, -192)]
ORCHARD = [(54, -252), (128, -215), (128, -192), (54, -192)]
BELVEDERES = [[(-130, -214), (-200, -178), (-176, -172), (-130, -191)], [(130, -214), (200, -178), (176, -172), (130, -191)]]
SECRET = [(-52, -251), (52, -251), (0, -277)]
TERRACE_STAIR = [(-40, -131), (40, -131), (40, -145), (11, -146), (-11, -146), (-40, -145)]


# ------------------------------------------------------------------ rastérisation numpy
class Canvas:
    def __init__(self, W, H):
        self.W, self.H = W, H
        self.k = W / (X1 - X0)
        self.col = None

    def P(self, x, z):
        return ((x - X0) * self.k, (z - Z0) * self.k)

    def pts(self, poly):
        return [self.P(x, z) for x, z in poly]

    def box(self, pts, pad):
        xs = [p[0] for p in pts]
        ys = [p[1] for p in pts]
        x0, x1 = max(0, int(min(xs) - pad)), min(self.W, int(max(xs) + pad) + 1)
        y0, y1 = max(0, int(min(ys) - pad)), min(self.H, int(max(ys) + pad) + 1)
        if x1 <= x0 or y1 <= y0:
            return None
        yy, xx = np.mgrid[y0:y1, x0:x1].astype(np.float32) + 0.5
        return (y0, y1, x0, x1), xx, yy

    @staticmethod
    def seg_dist(xx, yy, pts, closed):
        """Distance au tracé + abscisse curviligne du point le plus proche."""
        n = len(pts)
        segs = list(zip(pts, pts[1:] + pts[:1])) if closed else list(zip(pts, pts[1:]))
        best = np.full(xx.shape, 1e9, np.float32)
        s_at = np.zeros(xx.shape, np.float32)
        acc = 0.0
        for (ax, ay), (bx, by) in segs:
            dx, dy = bx - ax, by - ay
            L2 = dx * dx + dy * dy or 1e-6
            t = np.clip(((xx - ax) * dx + (yy - ay) * dy) / L2, 0, 1)
            d = np.hypot(xx - (ax + t * dx), yy - (ay + t * dy))
            m = d < best
            best = np.where(m, d, best)
            s_at = np.where(m, acc + t * math.sqrt(L2), s_at)
            acc += math.sqrt(L2)
        return best, s_at

    @staticmethod
    def inside(xx, yy, pts):
        ins = np.zeros(xx.shape, bool)
        n = len(pts)
        for i in range(n):
            (ax, ay), (bx, by) = pts[i], pts[(i + 1) % n]
            if ay == by:
                continue
            c = ((ay > yy) != (by > yy)) & (xx < (bx - ax) * (yy - ay) / (by - ay) + ax)
            ins ^= c
        return ins

    def poly_alpha(self, pts, pad=2, grow=0.0):
        r = self.box(pts, pad + abs(grow))
        if r is None:
            return None, None
        b, xx, yy = r
        d, _ = self.seg_dist(xx, yy, pts, True)
        sd = np.where(self.inside(xx, yy, pts), d, -d) + grow
        return b, np.clip(sd + 0.5, 0, 1)

    def apply(self, b, a, color, alpha=1.0):
        y0, y1, x0, x1 = b
        sl = self.col[y0:y1, x0:x1]
        sl[:] = p2.blend(sl, p2.hex_rgb(color) if isinstance(color, str) else color, a * alpha)

    def fill(self, poly, color, alpha=1.0, world=True, grow=0.0):
        pts = self.pts(poly) if world else poly
        b, a = self.poly_alpha(pts, grow=grow)
        if b is not None:
            self.apply(b, a, color, alpha)
        return b, a

    def outline(self, poly, color, width=1.6, alpha=1.0, world=True, closed=True):
        pts = self.pts(poly) if world else poly
        r = self.box(pts, width + 2)
        if r is None:
            return
        b, xx, yy = r
        d, _ = self.seg_dist(xx, yy, pts, closed)
        self.apply(b, np.clip(width / 2 - d + 0.5, 0, 1), color, alpha)

    def stroke(self, line, width, color, alpha=1.0, world=True, edge=None, edge_w=1.4):
        pts = self.pts(line) if world else line
        w = width * self.k if world else width
        r = self.box(pts, w / 2 + edge_w + 2)
        if r is None:
            return
        b, xx, yy = r
        d, s = self.seg_dist(xx, yy, pts, False)
        if edge:
            self.apply(b, np.clip(w / 2 + edge_w - d + 0.5, 0, 1), edge, alpha * 0.9)
        self.apply(b, np.clip(w / 2 - d + 0.5, 0, 1), color, alpha)
        return b, d, s

    def circle(self, cx, cz, r, color, alpha=1.0, world=True):
        x, y = self.P(cx, cz) if world else (cx, cz)
        rp = r * self.k if world else r
        rr = self.box([(x - rp, y - rp), (x + rp, y + rp)], 2)
        if rr is None:
            return
        b, xx, yy = rr
        d = np.hypot(xx - x, yy - y)
        self.apply(b, np.clip(rp - d + 0.5, 0, 1), color, alpha)
        return b, xx - x, yy - y, d, rp


def chaikin(pts, n=3):
    for _ in range(n):
        out = [pts[0]]
        for a, b in zip(pts, pts[1:]):
            out += [(a[0] * 0.75 + b[0] * 0.25, a[1] * 0.75 + b[1] * 0.25),
                    (a[0] * 0.25 + b[0] * 0.75, a[1] * 0.25 + b[1] * 0.75)]
        out.append(pts[-1])
        pts = out
    return pts


def arc_poly(cx, cz, r1, r2, a0, a1, n=48):
    st = [a0 + (a1 - a0) * i / n for i in range(n + 1)]
    pt = lambda r, a: (cx + r * math.cos(math.radians(a)), cz + r * math.sin(math.radians(a)))
    return [pt(r2, a) for a in st] + [pt(r1, a) for a in reversed(st)]


def rect(x0, z0, x1, z1):
    return [(x0, z0), (x1, z0), (x1, z1), (x0, z1)]


# ------------------------------------------------------------------ couleurs
INK = '#3b2412'
ROOF_RED = ['#7e1f18', '#a3271f', '#c8452f', '#e0704a']
ROOF_SLATE = ['#2c3340', '#46505f', '#6b7688', '#93a0b0']
ROOF_VIOLET = ['#36204e', '#563479', '#7a52a3', '#a884cc']
ROOF_OCHRE = ['#6b3f22', '#8a5530', '#b9773f', '#d9a060']
LIGHT = np.array([-0.62, -0.78])   # lumière venue du nord-ouest (haut-gauche)


# ------------------------------------------------------------------ peinture
def paint(W=2048, H=1536, seed=8):
    rng = np.random.default_rng(seed)
    C = Canvas(W, H)
    k = C.k
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    U, Vv = xx / W, 1 - yy / H
    n1 = p2.fft_noise(H, W, 3.0, seed=seed)
    n2 = p2.fft_noise(H, W, 1.6, seed=seed + 1)
    n3 = p2.fft_noise(H, W, 1.1, seed=seed + 2)
    C.col = p2.ramp(0.55 + (n1 - 0.5) * 0.35 + (n2 - 0.5) * 0.15, ['#c9a46a', '#e3c58d', '#f1dfb4'])

    def wash(mask_poly, color, alpha, grain=0.35):
        b, a = C.fill(mask_poly, color, 0)
        if b is None:
            return
        y0, y1, x0, x1 = b
        g = 1 - grain + grain * n3[y0:y1, x0:x1] * 1.6
        C.apply(b, a * np.clip(g, 0, 1), color, alpha)

    # --- campagne : prairie, forêt NO, rochers NE, champs du sud
    C.col = p2.blend(C.col, p2.hex_rgb('#9fb06a'), (0.5 + (n2 - 0.5) * 0.3)[..., None])
    wash(FOREST, '#4f7a3c', 0.55)
    wash(ROCK, '#9a9384', 0.6)
    wash(FIELDS, '#d8b860', 0.35)
    # parcellaire des champs : bandes labourées orientées au hasard
    fb, fa = C.fill(FIELDS, '#000000', 0)
    if fb is not None:
        y0, y1, x0, x1 = fb
        sub_x, sub_y = xx[y0:y1, x0:x1], yy[y0:y1, x0:x1]
        cell = 46 * k / 2.56 * 1.0
        for gy in range(int(y0 // cell), int(y1 // cell) + 1):
            for gx in range(int(x0 // cell) - 1, int(x1 // cell) + 1):
                ox = gx * cell + (gy % 2) * cell * 0.5 + rng.normal() * 6
                oy = gy * cell + rng.normal() * 4
                m = (sub_x >= ox) & (sub_x < ox + cell * (1.2 + rng.random() * 0.5)) & (sub_y >= oy) & (sub_y < oy + cell * 0.9)
                if not m.any():
                    continue
                c = rng.choice(['#d8b860', '#c8c070', '#a8b860', '#c9a45a', '#e0c878'])
                ang = rng.random() * math.pi
                fur = (np.sin((sub_x * math.cos(ang) + sub_y * math.sin(ang)) * 1.1) > 0.55) & m
                C.apply(fb, fa * m, c, 0.55)
                C.apply(fb, fa * fur, '#8a6a3a', 0.25)
                C.apply(fb, fa * (m & ((np.abs(sub_x - ox) < 1.2) | (np.abs(sub_y - oy) < 1.2))), INK, 0.35)

    def tree(x, y, r, col='#4a7a3a', hi='#7aa850', dark='#24401c', ink_a=0.7):
        rr = C.circle(x + r * 0.35, y + r * 0.35, r * 1.05, '#1e2a12', 0.28, world=False)   # ombre
        rr = C.circle(x, y, r, col, 0.95, world=False)
        if rr is None:
            return
        b, lx, ly, d, rp = rr
        C.apply(b, np.clip(rp * 0.62 - np.hypot(lx + rp * 0.3, ly + rp * 0.3) + 0.5, 0, 1), hi, 0.8)
        C.apply(b, np.clip(1.2 - np.abs(d - rp) + 0.2, 0, 1) * (d <= rp + 1), dark, ink_a)

    forest_px = C.pts(FOREST)
    for _ in range(900):
        x, y = rng.random() * W * 0.45, rng.random() * H * 0.6
        if Canvas.inside(np.array([[x]]), np.array([[y]]), forest_px)[0, 0]:
            tree(x, y, 7 + rng.random() * 6, col=rng.choice(['#3f6e32', '#4a7a3a', '#557f3a']))
    rock_px = C.pts(ROCK)
    for _ in range(140):
        x, y = W * 0.5 + rng.random() * W * 0.5, rng.random() * H * 0.45
        if not Canvas.inside(np.array([[x]]), np.array([[y]]), rock_px)[0, 0]:
            continue
        s = 6 + rng.random() * 12
        poly = [(x + math.cos(a) * s * (0.7 + rng.random() * 0.5), y + math.sin(a) * s * (0.6 + rng.random() * 0.4))
                for a in np.linspace(0, 2 * math.pi, 7)[:-1]]
        C.fill([(px + s * 0.3, py + s * 0.3) for px, py in poly], '#4a4038', 0.3, world=False)
        b, a = C.fill(poly, '#b3ab98', 0.95, world=False)
        if b is not None:
            y0, y1, x0, x1 = b
            lit = (xx[y0:y1, x0:x1] - x) + (yy[y0:y1, x0:x1] - y) > 0
            C.apply(b, a * lit, '#7d7466', 0.6)
        C.outline(poly, INK, 1.3, 0.75, world=False)
    for _ in range(60):
        x, y = W * 0.55 + rng.random() * W * 0.45, rng.random() * H * 0.4
        if Canvas.inside(np.array([[x]]), np.array([[y]]), rock_px)[0, 0]:
            tree(x, y, 5 + rng.random() * 3, col='#3a5a34', hi='#5f8a4a')
    # arbres épars dans la prairie
    hex_px = C.pts(HEX)
    for _ in range(120):
        x, y = rng.random() * W, rng.random() * H
        X, Z = x / k + X0, y / k + Z0
        if (Canvas.inside(np.array([[x]]), np.array([[y]]), hex_px)[0, 0] or
                Canvas.inside(np.array([[x]]), np.array([[y]]), forest_px)[0, 0] or Z > 150 or abs(X) < 280):
            continue
        tree(x, y, 5 + rng.random() * 4)

    # --- fleuve (lissé), rives encrées, reflets
    river = chaikin(RIVER, 4)
    rp = C.pts(river)
    r = C.box(rp, RIVER_W * k / 2 + 8)
    b, rx, ry = r
    d, s = Canvas.seg_dist(rx, ry, rp, False)
    half = RIVER_W * k / 2
    y0, y1, x0, x1 = b
    water = np.clip(half - d + 0.5, 0, 1)
    deep = np.clip(1 - d / half, 0, 1)
    wc = p2.ramp(0.35 + deep * 0.55 + (n2[y0:y1, x0:x1] - 0.5) * 0.3, ['#9cc3c0', '#6fa3ad', '#4f8597'])
    C.col[y0:y1, x0:x1] = p2.blend(C.col[y0:y1, x0:x1], wc, water[..., None] * 0.92)
    C.apply(b, np.clip(2.2 - np.abs(d - half) + 0.5, 0, 1), INK, 0.85)
    C.apply(b, np.clip(1.4 - np.abs(d - half + 7) + 0.3, 0, 1) * water, '#d8ecea', 0.45)
    rip = (np.sin(s * 0.11 + np.sin(d * 0.15) * 1.5) > 0.93) & (d < half - 12) & (((d // 9) % 3) == 1)
    C.apply(b, rip.astype(np.float32), '#e6f2ee', 0.55)

    # --- routes hors les murs
    for line, w in ROADS_OUT:
        C.stroke(line, w, '#d6b47a', 0.95, edge='#8a6a3a', edge_w=1.2)
    # ponts des routes SO/SE sur le fleuve
    for line, _w in ROADS_OUT[3:]:
        lp = C.pts(line)
        rr = C.box(lp, 8)
        if rr is None:
            continue
        b2, bx, by = rr
        dl, _ = Canvas.seg_dist(bx, by, lp, False)
        dr, _ = Canvas.seg_dist(bx, by, rp, False)
        m = (dl < 9 * k / 2 + 2) & (dr < half + 6)
        C.apply(b2, m.astype(np.float32), '#9a6a3c', 0.95)
        C.apply(b2, (m & (np.abs(dl - 9 * k / 2 - 1) < 1.6)).astype(np.float32), INK, 0.9)

    # --- intérieur de l'enceinte : pavé clair, terrasses vertes, plateforme du palais
    b, a = C.fill(HEX, '#d9cdb0', 0.97)
    y0, y1, x0, x1 = b
    cob = (np.sin(xx[y0:y1, x0:x1] * 0.9 + n1[y0:y1, x0:x1] * 9) * np.sin(yy[y0:y1, x0:x1] * 0.9) > 0.6)
    C.apply(b, a * cob, '#b8a888', 0.25)
    for t in TERRACES:
        wash(t, '#a9bd78', 0.75, grain=0.25)
        C.outline(t, '#5b6a36', 1.4, 0.55)
    for t in TERRACES:
        tp = C.pts(t)
        cx = sum(p[0] for p in tp) / len(tp)
        cy = sum(p[1] for p in tp) / len(tp)
        for _ in range(10):
            x, y = cx + rng.normal() * 40, cy + rng.normal() * 24
            if Canvas.inside(np.array([[x]]), np.array([[y]]), tp)[0, 0]:
                tree(x, y, 5 + rng.random() * 3)
    b, a = C.fill(PLATFORM, '#b5735c', 0.95)
    y0, y1, x0, x1 = b
    grid = ((np.abs(((xx[y0:y1, x0:x1]) % (6 * k)) - 1) < 0.9) | (np.abs(((yy[y0:y1, x0:x1]) % (6 * k)) - 1) < 0.9))
    C.apply(b, a * grid, '#8e4f3e', 0.35)
    for poly in PARTERRES:
        b, a = C.fill(poly, '#5f8f45', 0.95)
        y0, y1, x0, x1 = b
        pat = (np.abs(np.sin(xx[y0:y1, x0:x1] * 0.32) * np.sin(yy[y0:y1, x0:x1] * 0.32)) > 0.55)
        C.apply(b, a * pat, '#a6c46a', 0.7)
        C.outline(poly, '#2c4a1e', 1.6, 0.8)
    b, a = C.fill(LABYRINTH, '#4a7a3a', 0.95)
    y0, y1, x0, x1 = b
    lab = ((xx[y0:y1, x0:x1] // 5 + yy[y0:y1, x0:x1] // 5) % 3 == 0) | ((yy[y0:y1, x0:x1] // 5) % 4 == 0)
    C.apply(b, a * lab, '#d9c7a0', 0.8)
    b, a = C.fill(ORCHARD, '#8fb060', 0.9)
    op = C.pts(ORCHARD)
    for gx in range(55, 128, 9):
        for gz in range(-246, -192, 9):
            x, y = C.P(gx, gz)
            if Canvas.inside(np.array([[x]]), np.array([[y]]), op)[0, 0]:
                tree(x, y, 6, col='#5a8a3a', hi='#93c060')
                C.circle(x + 1.5, y - 1, 1.4, '#c8452f', 0.9, world=False)
    for poly in BELVEDERES:
        C.fill(poly, '#efe6d0', 0.95)
        C.outline(poly, INK, 1.4, 0.7)
    C.fill(SECRET, '#6f9e4c', 0.9)
    C.outline(SECRET, '#2c4a1e', 1.4, 0.7)
    C.fill(TERRACE_STAIR, '#f3ecdb', 0.97)
    C.fill(rect(-10, -190, 10, -153), '#efe6d0', 0.95)

    # --- rues de la ville
    for line, w in STREETS:
        C.stroke(line, w, '#ece2c8', 0.95, edge='#9a8a6a', edge_w=1.0)
    # --- place du Croissant : pavé en éventail
    cres = arc_poly(*CRESCENT)
    b, a = C.fill(cres, '#efe3c2', 0.97)
    y0, y1, x0, x1 = b
    cxp, cyp = C.P(0, -140)
    ang = np.arctan2(yy[y0:y1, x0:x1] - cyp, xx[y0:y1, x0:x1] - cxp)
    rad = np.hypot(yy[y0:y1, x0:x1] - cyp, xx[y0:y1, x0:x1] - cxp)
    fan = (np.sin(rad * 0.55) > 0.75) | (np.sin(ang * 260 + (rad // 4) * 1.7) > 0.88)
    C.apply(b, a * fan, '#b9a57a', 0.35)
    C.outline(cres, '#8a7550', 1.4, 0.75)
    b, a = C.fill([(x, z) for x, z in arc_poly(0, 0, 0, 30, 0, 360, 64)[:65]], '#efe3c2', 0.97)
    rr = C.box(C.pts([(-31, -31), (31, 31)]), 2)
    b, cx_, cy_ = rr
    fx, fy = C.P(0, 0)
    dd = np.hypot(cx_ - fx, cy_ - fy)
    C.apply(b, (np.sin(dd * 0.6) > 0.7) * (dd < 30 * k), '#b9a57a', 0.3)
    C.apply(b, np.clip(1.3 - np.abs(dd - 30 * k) + 0.3, 0, 1), '#8a7550', 0.75)
    # canaux, bassin haut, fontaine à étages
    for line, w in CANALS:
        C.stroke(line, w + 1.2, '#6fa3ad', 0.95, edge='#efe6d0', edge_w=2.2)
    C.stroke([(x, z) for x, z in arc_poly(0, -140, 119, 119, 55, 125, 30)[:31]], 3.2, '#6fa3ad', 0.95,
             edge='#efe6d0', edge_w=1.6)
    for rr_, col_ in ((BASIN[2] + 2.5, '#efe6d0'), (BASIN[2], '#5f97a3'), (BASIN[2] - 4, '#7fb4bb')):
        C.circle(BASIN[0], BASIN[1], rr_, col_)
    C.outline(C.pts(arc_poly(BASIN[0], BASIN[1], BASIN[2] + 2.5, BASIN[2] + 2.5, 0, 360, 40)[:41]), INK, 1.2, 0.7,
              world=False)

    # --- grand escalier blanc : paliers et marches
    sx0, sz0, sx1, sz1 = STAIR
    b, a = C.fill(rect(sx0, sz0, sx1, sz1), '#f6f0e2', 1.0)
    y0, y1, x0, x1 = b
    zz = yy[y0:y1, x0:x1] / k + Z0
    step = (np.abs(((zz - sz0) % 3.0) - 0.2) < 0.35 * 2.56 / k)
    land = (np.abs(((zz - sz0) % 21.2) - 10.6) < 3.2)
    C.apply(b, a * step * ~land, '#b8ab90', 0.6)
    C.apply(b, a * land, '#e8dfca', 0.9)
    C.outline(rect(sx0, sz0, sx1, sz1), INK, 1.4, 0.8)
    for xb in (sx0 + 1.2, sx1 - 1.2):
        C.stroke([(xb, sz0), (xb, sz1)], 1.4, '#ffffff', 0.9, edge='#9a8a6a', edge_w=0.8)
    C.stroke([(0, -128), (0, -24)], 3.4, '#6fa3ad', 0.95, edge='#d8ccb0', edge_w=1.0)
    for zc in np.arange(-128 + 10.6, -24, 21.2):
        C.circle(0, zc, 3.6, '#5f97a3')
        C.circle(0, zc, 2.2, '#8fc0c6')

    # ==================================================== volumes (ombres d'abord, puis toits)
    vols = []   # (kind, data, hauteur en blocs)

    def bld(poly, roof='red', style='gable', h=12, axis=None, ridge=True, chimney=False):
        vols.append(('poly', dict(poly=poly, roof=roof, style=style, axis=axis, ridge=ridge, chimney=chimney), h))

    def rnd(cx, cz, r, roof='red', h=16, crenel=False):
        vols.append(('round', dict(c=(cx, cz), r=r, roof=roof, crenel=crenel), h))

    def wall(line, w, h=14, closed=False):
        vols.append(('wall', dict(line=line, w=w, closed=closed), h))

    # enceinte et murailles intérieures
    wall(HEX, 8, 18, closed=True)
    for wl in INNER_WALLS:
        wall(wl, 5, 12)
    for t in TOWERS:
        rnd(t[0], t[1], 22, roof='tower', h=24, crenel=True)
    # porte principale et barbacane
    wall([(-20, 138), (-20, 246)], 7, 14)
    wall([(20, 138), (20, 246)], 7, 14)
    for zt in (146, 238):
        for xt in (-20, 20):
            rnd(xt, zt, 7, roof='slate', h=22)
    # palais impérial (plan-palais : x local 0..99 depuis l'ouest, z local 0..59 depuis le nord)
    px0, pz0 = -50, -250
    L = lambda x, z: (px0 + x, pz0 + z)
    bld([L(0, 12), L(23, 12), L(23, 57), L(0, 57)], 'red', 'gable', 22, axis='z')
    bld([L(76, 12), L(99, 12), L(99, 57), L(76, 57)], 'red', 'gable', 22, axis='z')
    bld([L(24, 12), L(33, 12), L(33, 35), L(24, 35)], 'green', 'flat', 14)
    bld([L(66, 12), L(75, 12), L(75, 35), L(66, 35)], 'green', 'flat', 14)
    bld([L(34, 2), L(65, 2), L(65, 39), L(34, 39)], 'red', 'hip', 34)
    for cx_, cz_ in ((L(0, 12)), L(23, 12), L(0, 57), L(23, 57), L(76, 12), L(99, 12), L(76, 57), L(99, 57)):
        rnd(cx_, cz_, 4.5, 'red', 28)
    for cx_, cz_ in (L(34, 2), L(65, 2), L(34, 39), L(65, 39)):
        rnd(cx_, cz_, 3.2, 'slate', 40)
    bld([L(24, 56), L(75, 56), L(75, 59), L(24, 59)], 'stone', 'flat', 10)
    rnd(*L(36, 57.5), 3.5, 'slate', 18)
    rnd(*L(63, 57.5), 3.5, 'slate', 18)
    # église et clocher (28 x 44, entrée au sud)
    bld(rect(-44, -94, -39.5, -68), 'slate', 'shed', 9)
    bld(rect(-24.5, -94, -20, -68), 'slate', 'shed', 9)
    bld(rect(-39.5, -94, -24.5, -68), 'slate', 'gable', 18, axis='z')
    rnd(-32, -94, 7.5, 'slate', 16)
    bld(rect(-39, -69, -25, -56), 'slate', 'hip', 60, ridge=False)
    # hôtel de ville (parcelle 33 x 40 : bâtiment, beffroi et cour)
    bld(rect(20, -88, 47, -70), 'red', 'gable', 14, axis='x')
    bld(rect(29, -70, 38, -60), 'slate', 'hip', 26)
    # boutiques et services
    bld(rect(65, 0, 92, 25), 'slate', 'hip', 14)                    # banque
    bld(rect(28, 12, 61, 42), 'red', 'hip', 14)                     # hôtel des ventes
    bld(rect(-92, 0, -65, 25), 'red', 'gable', 16, axis='x', chimney=True)   # taverne
    bld(rect(-63, 12, -28, 42), 'violet', 'hip', 14)               # casino
    bld(rect(94, 32, 108, 50), 'slate', 'gable', 12, axis='z')     # enchanteur
    bld(rect(100, 55, 118, 73), 'red', 'gable', 11, axis='x')      # apothicaire
    rnd(122, 88, 10, 'violet', 45)                                  # tour du mage
    bld(rect(64, 92, 94, 104), 'red', 'gable', 11, axis='x', chimney=True)   # atelier d'armes
    bld(rect(64, 104, 79, 115), 'ochre', 'shed', 8)
    bld(rect(-105, 30, -80, 50), 'red', 'gable', 11, axis='x')     # bazar
    bld(rect(-118, 55, -103, 70), 'slate', 'hip', 10)              # bijouterie
    bld(rect(-98, 55, -73, 66), 'red', 'gable', 11, axis='x', chimney=True)  # forge
    bld(rect(-50, 100, -14, 109), 'ochre', 'gable', 9, axis='x')   # écuries
    bld(rect(26, 66, 36, 86), 'red', 'gable', 8, axis='z')         # pavillon du stand de tir
    bld(rect(-150, 118, -135, 130), 'red', 'gable', 8, axis='x')   # péage SO
    bld(rect(135, 118, 150, 130), 'red', 'gable', 8, axis='x')     # péage SE
    for zr in range(62, 90, 7):                                      # rangée de boutiques
        bld(rect(-59, zr, -46, min(zr + 7, 90)), 'red', 'gable', 10, axis='x')
    # maisons à colombages : petits toits serrés dans les îlots
    for poly in HOUSE_ZONES:
        zp = C.pts(poly)
        xs = [p[0] for p in poly]
        zs = [p[1] for p in poly]
        tries = 0
        placed = []
        while tries < 260:
            tries += 1
            w_, d_ = 9 + rng.random() * 6, 9 + rng.random() * 5
            x = min(xs) + rng.random() * (max(xs) - min(xs))
            z = min(zs) + rng.random() * (max(zs) - min(zs))
            cand = rect(x - w_ / 2, z - d_ / 2, x + w_ / 2, z + d_ / 2)
            ok = all(Canvas.inside(np.array([[C.P(*c)[0]]]), np.array([[C.P(*c)[1]]]), zp)[0, 0] for c in cand)
            if not ok or any(abs(x - q[0]) < (w_ + q[2]) / 2 + 0.6 and abs(z - q[1]) < (d_ + q[3]) / 2 + 0.6
                             for q in placed):
                continue
            placed.append((x, z, w_, d_))
            bld(cand, rng.choice(['red', 'red', 'red', 'ochre', 'slate']), 'gable', 10 + rng.random() * 4,
                axis='x' if w_ > d_ else 'z', chimney=rng.random() < 0.3)

    # ombres portées (sud-est), floutées une seule fois
    shadow = np.zeros((H, W), np.float32)
    for kind, dt, h in vols:
        full = (min(h, 30) * 0.34 * k * 0.62, min(h, 30) * 0.34 * k * 0.78)
        for f in (0.25, 0.5, 0.75, 1.0):   # extrusion : l'ombre part du pied du volume
            off = (full[0] * f, full[1] * f)
            if kind == 'poly':
                pts = [(x + off[0], y + off[1]) for x, y in C.pts(dt['poly'])]
                b, a = C.poly_alpha(pts)
            elif kind == 'round':
                x, y = C.P(*dt['c'])
                r_ = dt['r'] * k
                rr = C.box([(x - r_ + off[0], y - r_ + off[1]), (x + r_ + off[0], y + r_ + off[1])], 2)
                if rr is None:
                    continue
                b, bx, by = rr
                a = np.clip(r_ - np.hypot(bx - x - off[0], by - y - off[1]) + 0.5, 0, 1)
            else:
                pts = [(x + off[0] * 0.6, y + off[1] * 0.6) for x, y in C.pts(dt['line'])]
                rr = C.box(pts, dt['w'] * k)
                b, bx, by = rr
                d, _ = Canvas.seg_dist(bx, by, pts, dt['closed'])
                a = np.clip(dt['w'] * k / 2 - d + 0.5, 0, 1)
            if b is None:
                continue
            y0, y1, x0, x1 = b
            shadow[y0:y1, x0:x1] = np.maximum(shadow[y0:y1, x0:x1], a)
    shadow = np.clip(p2.blur(shadow, 2.2), 0, 1)
    C.col = p2.blend(C.col, p2.hex_rgb('#2a1a10'), (shadow * 0.42)[..., None])

    # écuries : enclos (sol battu, clôture) ; stand de tir : piste et cibles
    b, a = C.fill(rect(-50, 110, -14, 124), '#c9a46a', 0.95)
    C.outline(rect(-49.5, 110.5, -14.5, 123.5), '#6b3f22', 1.4, 0.95)
    for xf in np.arange(-49.5, -14, 3.5):
        for zf in (110.5, 123.5):
            C.circle(xf, zf, 0.7, INK, 0.9)
    C.fill(rect(36, 68, 71, 84), '#8fb060', 0.95)
    C.outline(rect(36, 68, 71, 84), '#5b6a36', 1.2, 0.8)
    C.fill(rect(67, 68, 71, 84), '#d8b860', 0.95)       # talus de foin
    for zt in (70.5, 74.5, 78.5, 82.5):
        x_, y_ = C.P(64.5, zt)
        for rr_, cc in ((1.9, '#f1dfb4'), (1.35, '#a3271f'), (0.8, '#f1dfb4'), (0.35, '#a3271f')):
            C.circle(x_, y_, rr_ * k, cc, world=False)
    # jardins et décor de la ville (plan-jardins, plan-decor, plan-boutiques, plan-vie)
    b, a = C.fill(rect(63, 27, 84, 48), '#6f9e4c', 0.95)     # jardin à la française
    y0, y1, x0, x1 = b
    hed = ((np.abs((xx[y0:y1, x0:x1] - C.P(63, 0)[0]) % (7 * k) - 3.5 * k) < 0.7 * k) |
           (np.abs((yy[y0:y1, x0:x1] - C.P(0, 27)[1]) % (7 * k) - 3.5 * k) < 0.7 * k))
    C.apply(b, a * hed, '#efe3c2', 0.85)
    C.outline(rect(63, 27, 84, 48), '#2c4a1e', 1.4, 0.8)
    for gx in (12, 17, 22):                                    # verger
        for gz in (69, 74, 79):
            tree(*C.P(gx, gz), 5.5, col='#5a8a3a', hi='#93c060')
    C.fill(rect(18, -49, 33, -34), '#5f97a3', 0.95)           # bassin aux nénuphars
    C.outline(rect(18, -49, 33, -34), '#efe6d0', 2.2, 0.9)
    for _ in range(9):
        C.circle(18 + rng.random() * 15, -49 + rng.random() * 15, 1.2, '#7aa850', 0.95)
    tree(*C.P(-25.5, -38.5), 14, col='#557f3a', hi='#8fbf5a')  # grand arbre à lanternes
    for a_ in np.linspace(0, 2 * math.pi, 9)[:-1]:
        C.circle(-25.5 + math.cos(a_) * 3.5, -38.5 + math.sin(a_) * 3.5, 0.9, '#ffd86b', 0.95)
    tree(*C.P(114, 105), 11, col='#6a4a9a', hi='#b08ad8', dark='#2c1a44')   # arbre du mage
    for (x_, z_) in ((-56.5, -55.5), (57.5, -54.5)):          # tonnelles fleuries
        C.circle(x_, z_, 5.5, '#c86a8a', 0.85)
        C.circle(x_, z_, 3.0, '#f1b8c8', 0.9)
    C.circle(-25.5, -111.5, 4.0, '#efe6d0')                   # statue de l'Empereur (socle)
    C.circle(-25.5, -111.5, 1.8, '#d9a03a')
    C.circle(25.5, -107.5, 5.5, '#efe6d0')                    # belvédère
    C.outline(C.pts(arc_poly(25.5, -107.5, 5.5, 5.5, 0, 360, 24)[:25]), INK, 1.2, 0.7, world=False)
    for x_, z_ in ((-19.5, 35.5), (-113, 72.5)):              # puits
        C.circle(x_, z_, 3.0, '#9a9384')
        C.circle(x_, z_, 1.6, '#3f5f6a')
    C.fill(rect(-57, -76, -48, -67), '#7f9a5a', 0.9)          # cimetière du clocher
    for gx in (-55, -52, -49.5):
        for gz in (-74, -71, -68.5):
            C.fill(rect(gx - 0.6, gz - 0.9, gx + 0.6, gz + 0.9), '#d8d0c0', 0.95)

    # ---------------------------------------------------- murailles, tours, toits
    def roof_poly(poly, palette, style, axis, ridge, chimney):
        pts = C.pts(poly)
        b, a = C.poly_alpha(pts)
        if b is None:
            return
        y0, y1, x0, x1 = b
        X, Y = xx[y0:y1, x0:x1] + 0.5, yy[y0:y1, x0:x1] + 0.5
        cx = sum(p[0] for p in pts) / len(pts)
        cy = sum(p[1] for p in pts) / len(pts)
        hw = (max(p[0] for p in pts) - min(p[0] for p in pts)) / 2
        hh = (max(p[1] for p in pts) - min(p[1] for p in pts)) / 2
        lx, ly = X - cx, Y - cy
        if axis is None:
            axis = 'x' if hw >= hh else 'z'
        if style == 'flat':
            base = p2.hex_rgb(palette[1])
            sl = C.col[y0:y1, x0:x1]
            sl[:] = p2.blend(sl, base, a)
            C.outline(pts, INK, 1.2, 0.8, world=False)
            return
        if style == 'gable':
            n = np.stack([np.zeros_like(lx), np.sign(ly)], -1) if axis == 'x' else \
                np.stack([np.sign(lx), np.zeros_like(lx)], -1)
        elif style == 'shed':
            # pente unique tournée vers l'extérieur du bâtiment principal : simple dégradé
            n = np.stack([np.full_like(lx, 0.3), np.full_like(lx, 0.3)], -1)
        else:   # hip : quatre pans
            side = (hh - np.abs(ly)) < (hw - np.abs(lx)) if True else None
            n = np.where(side[..., None], np.stack([np.zeros_like(lx), np.sign(ly)], -1),
                         np.stack([np.sign(lx), np.zeros_like(lx)], -1))
        lit = n[..., 0] * LIGHT[0] + n[..., 1] * LIGHT[1]
        t = 0.55 + lit * 0.38 + (n3[y0:y1, x0:x1] - 0.5) * 0.18
        rc = p2.ramp(t, palette)
        # rangées de tuiles parallèles au faîtage
        rows = (np.abs(ly) if (style != 'hip' and axis == 'x') else np.abs(lx)) if style != 'hip' else \
            np.where(side, np.abs(ly), np.abs(lx))
        tile = (np.abs((rows % 4.2) - 2.1) < 0.55)
        rc = p2.blend(rc, p2.hex_rgb(palette[0]), (tile * 0.28)[..., None])
        sl = C.col[y0:y1, x0:x1]
        sl[:] = p2.blend(sl, rc, a)
        if ridge and style in ('gable', 'hip'):
            if style == 'gable':
                rl = np.abs(ly) if axis == 'x' else np.abs(lx)
                rm = rl < 0.9
            else:
                rm = (np.abs(np.abs(hh - np.abs(ly)) - np.abs(hw - np.abs(lx))) < 0.9) | \
                     ((np.abs(ly) < 0.9) & (np.abs(lx) < hw - hh + 0.5)) | ((np.abs(lx) < 0.9) & (np.abs(ly) < hh - hw + 0.5))
            C.apply(b, a * rm, palette[3], 0.75)
        C.outline(pts, INK, 1.5, 0.9, world=False)
        if chimney:
            ox, oy = cx + hw * 0.45, cy - hh * 0.25
            C.fill([(ox - 2.2, oy - 2.2), (ox + 2.2, oy - 2.2), (ox + 2.2, oy + 2.2), (ox - 2.2, oy + 2.2)],
                   '#7d6a5a', 1.0, world=False)
            C.outline([(ox - 2.2, oy - 2.2), (ox + 2.2, oy - 2.2), (ox + 2.2, oy + 2.2), (ox - 2.2, oy + 2.2)],
                      INK, 1.0, 0.9, world=False)

    def roof_round(c, r, palette, crenel):
        x, y = C.P(*c)
        rp_ = r * k
        rr = C.box([(x - rp_, y - rp_), (x + rp_, y + rp_)], 3)
        if rr is None:
            return
        b, bx, by = rr
        lx, ly = bx - x, by - y
        d = np.hypot(lx, ly)
        a = np.clip(rp_ - d + 0.5, 0, 1)
        ang = np.arctan2(ly, lx)
        if crenel:
            # plateforme crénelée : anneau de merlons, sol de pierre, petite tourelle d'ardoise au centre
            sl = C.col[b[0]:b[1], b[2]:b[3]]
            sl[:] = p2.blend(sl, p2.hex_rgb('#8f877a'), a)
            ring = (d > rp_ - 5.5) & (d < rp_)
            merl = ring & (np.sin(ang * 22) > -0.1)
            C.apply(b, ring.astype(np.float32) * a, '#b7ae9e', 0.95)
            C.apply(b, merl.astype(np.float32) * a, '#d6cdbb', 0.95)
            C.apply(b, (np.clip(1.3 - np.abs(d - (rp_ - 5.5)), 0, 1)), INK, 0.6)
            cone = np.clip(rp_ * 0.42 - d + 0.5, 0, 1)
            lit = np.cos(ang - math.atan2(LIGHT[1], LIGHT[0]))
            cc = p2.ramp(0.5 + lit * 0.4, ROOF_SLATE)
            sl[:] = p2.blend(sl, cc, cone[..., None])
            C.apply(b, np.clip(1.2 - np.abs(d - rp_ * 0.42) + 0.3, 0, 1), INK, 0.8)
        else:
            lit = np.cos(ang - math.atan2(LIGHT[1], LIGHT[0])) * np.clip(d / max(rp_, 1), 0, 1)
            cc = p2.ramp(0.52 + lit * 0.42, palette)
            cc = p2.blend(cc, p2.hex_rgb(palette[0]), ((np.sin(ang * 14) > 0.7) * 0.25)[..., None])
            sl = C.col[b[0]:b[1], b[2]:b[3]]
            sl[:] = p2.blend(sl, cc, a[..., None])
            C.apply(b, np.clip(1.1 - d, 0, 1), '#f2b636', 1.0)
        C.apply(b, np.clip(1.6 - np.abs(d - rp_) + 0.3, 0, 1), INK, 0.9)

    def paint_wall(line, w, closed):
        pts = C.pts(line)
        wp = w * k
        rr = C.box(pts, wp)
        b, bx, by = rr
        d, s = Canvas.seg_dist(bx, by, pts, closed)
        body = np.clip(wp / 2 - d + 0.5, 0, 1)
        stone = p2.ramp(0.5 + (n3[b[0]:b[1], b[2]:b[3]] - 0.5) * 0.5, ['#8f877a', '#b3aa98', '#cfc6b2'])
        sl = C.col[b[0]:b[1], b[2]:b[3]]
        sl[:] = p2.blend(sl, stone, body[..., None])
        # chemin de ronde au centre, merlons sur les deux bords
        C.apply(b, (d < wp / 2 - 3.2).astype(np.float32) * body, '#a39a88', 0.7)
        merl = (d > wp / 2 - 3.0) & (np.sin(s / (2.2 * 2.56 / 2.56) * 1.6) > -0.15)
        C.apply(b, merl.astype(np.float32) * body, '#ddd4c2', 0.95)
        C.apply(b, np.clip(1.4 - np.abs(d - wp / 2) + 0.3, 0, 1), INK, 0.9)

    for kind, dt, h in vols:
        if kind == 'wall':
            paint_wall(dt['line'], dt['w'], dt['closed'])
    # passage de la porte et pont
    C.fill(rect(-16.5, 132, 16.5, 246), '#cfc3a8', 1.0)
    b, a = C.fill(rect(-16.5, 132, 16.5, 246), '#000000', 0)
    y0, y1, x0, x1 = b
    C.apply(b, a * (np.abs(((yy[y0:y1, x0:x1] / k) % 5) - 2.5) < 0.3), '#9a8a6a', 0.5)
    C.stroke([(0, 140), (0, 246)], 9, '#e6dcc4', 0.9)
    b, a = C.fill(rect(-8, 246, 8, 330), '#8a5530', 1.0)
    y0, y1, x0, x1 = b
    C.apply(b, a * (np.abs(((yy[y0:y1, x0:x1] / k) % 2.2) - 1.1) < 0.25), '#5a3a1c', 0.7)
    C.outline(rect(-8, 246, 8, 330), INK, 1.5, 0.9)
    C.fill(rect(-6, 140, 6, 152), '#4a3020', 0.9)              # herse
    for kind, dt, h in vols:
        if kind == 'poly':
            pal = {'red': ROOF_RED, 'slate': ROOF_SLATE, 'violet': ROOF_VIOLET, 'ochre': ROOF_OCHRE,
                   'green': ['#3f6e32', '#5f8f45', '#8fb060', '#b9d08a'],
                   'stone': ['#8f877a', '#cfc6b2', '#ddd4c2', '#efe6d0']}[dt['roof']]
            roof_poly(dt['poly'], pal, dt['style'], dt['axis'], dt['ridge'], dt['chimney'])
        elif kind == 'round':
            pal = {'red': ROOF_RED, 'slate': ROOF_SLATE, 'violet': ROOF_VIOLET, 'tower': ROOF_SLATE}[dt['roof']]
            roof_round(dt['c'], dt['r'], pal, dt['crenel'])
    # cour d'honneur du palais : pavé et deux fontaines
    C.fill([L(24, 36), L(75, 36), L(75, 55), L(24, 55)], '#efe6d0', 0.97)
    C.outline([L(24, 36), L(75, 36), L(75, 55), L(24, 55)], INK, 1.2, 0.7)
    for fx_ in (36, 63):
        C.circle(*L(fx_, 45.5), 3.4, '#efe6d0')
        C.circle(*L(fx_, 45.5), 2.4, '#5f97a3')
    C.circle(*L(49.5, 20.5), 2.2, '#f2b636')                     # girouette d'or du donjon
    C.circle(-32, -62.5, 1.4, '#f2b636')                          # croix du clocher
    # fontaine à étages de la place
    for rr_, cc in ((13, '#efe6d0'), (11.5, '#5f97a3'), (7.5, '#efe6d0'), (6.2, '#7fb4bb'), (2.8, '#efe6d0'),
                    (1.5, '#bfe2e6')):
        C.circle(0, 0, rr_, cc)
    for rr_ in (13, 7.5):
        C.outline(C.pts(arc_poly(0, 0, rr_, rr_, 0, 360, 40)[:41]), INK, 1.2, 0.75, world=False)
    # étals du marché : auvents rayés le long du bord extérieur du croissant
    cx0, cz0, r1, r2, a0, a1 = STALLS
    for i in range(18):
        aa = a0 + (a1 - a0) * (i + 0.5) / 18
        if abs(aa - 90) < 11:      # la fontaine coupe la rangée
            continue
        poly = arc_poly(cx0, cz0, r1 - 1.5, r2 + 1.0, aa - 1.25, aa + 1.25, 4)
        b, a = C.fill(poly, '#f1dfb4', 1.0)
        if b is None:
            continue
        y0, y1, x0, x1 = b
        ang = np.degrees(np.arctan2(yy[y0:y1, x0:x1] - C.P(cx0, cz0)[1], xx[y0:y1, x0:x1] - C.P(cx0, cz0)[0]))
        strip = (np.floor((ang - aa) * 2.4) % 2 == 0)
        C.apply(b, a * strip, ['#a3271f', '#2f5f8a', '#c88a2a'][i % 3], 0.95)
        C.outline(poly, INK, 1.2, 0.85, world=False)
    # pot géant de l'apothicaire, enclume de la forge
    C.circle(109, 74.5, 2.6, '#6a4a9a')
    C.circle(109, 74.5, 1.4, '#b08ad8')
    # fumée de forge, de taverne et d'atelier (volutes légères)
    for (sx, sz) in ((-80, 58), (-70, 4), (88, 95)):
        for j in range(5):
            C.circle(sx + 2 + j * 2.4, sz - 2 - j * 2.2, 2.2 + j * 0.6, '#f6f0e2', 0.35 - j * 0.05)

    # ==================================================== habillage : cartouche, rose, cadre, usure
    paint_rose(C, xx, yy, W * 0.085, H * 0.86, 104)
    paint_cartouche(C, xx, yy, W * 0.735, H * 0.915, 'CITE IMPERIALE')
    col = C.col
    m = 26
    frame = ((xx < m) | (xx > W - m) | (yy < m) | (yy > H - m))
    inner = ((np.abs(xx - m) < 3) | (np.abs(xx - (W - m)) < 3) | (np.abs(yy - m) < 3) | (np.abs(yy - (H - m)) < 3))
    red = ((np.abs(xx - m - 12) < 2.5) | (np.abs(xx - (W - m - 12)) < 2.5) | (np.abs(yy - m - 12) < 2.5) |
           (np.abs(yy - (H - m - 12)) < 2.5)) & ~frame
    col = p2.blend(col, p2.hex_rgb('#d9b98a'), frame * 0.85)
    col = p2.blend(col, p2.hex_rgb(INK), inner * 0.95)
    col = p2.blend(col, p2.hex_rgb('#8e2a1d'), red * 0.9)
    for (qx, qy) in ((m + 40, m + 40), (W - m - 40, m + 40), (m + 40, H - m - 40), (W - m - 40, H - m - 40)):
        d = np.sqrt((xx - qx) ** 2 + (yy - qy) ** 2)
        col = p2.blend(col, p2.hex_rgb('#f2b636'), (d < 14) * 1.0)
        col = p2.blend(col, p2.hex_rgb(INK), ((d > 14) & (d < 18)) * 0.9)
    stain = p2.smoothstep(0.62, 0.8, p2.fft_noise(H, W, 2.8, seed=seed + 9))
    col = p2.blend(col, p2.hex_rgb('#b08850'), stain * 0.22)
    # léger grain d'aquarelle sur tout le dessin
    col = col * (0.95 + 0.1 * n3[..., None])
    edge = np.minimum(np.minimum(U, 1 - U) * W / H, np.minimum(Vv, 1 - Vv))
    burn = p2.smoothstep(0.05, 0.0, edge + (n2 - 0.5) * 0.04)
    col = p2.blend(col, p2.hex_rgb('#8a5a2b'), burn * 0.8)
    return np.clip(col, 0, 1)


# ------------------------------------------------------------------ rose des vents et cartouche
FONT = {   # police en blocs 5 x 7 (clin d'œil Minecraft), '#' = bloc
    'C': ['.###.', '#...#', '#....', '#....', '#....', '#...#', '.###.'],
    'I': ['#####', '..#..', '..#..', '..#..', '..#..', '..#..', '#####'],
    'T': ['#####', '..#..', '..#..', '..#..', '..#..', '..#..', '..#..'],
    'E': ['#####', '#....', '#....', '####.', '#....', '#....', '#####'],
    'M': ['#...#', '##.##', '#.#.#', '#.#.#', '#...#', '#...#', '#...#'],
    'P': ['####.', '#...#', '#...#', '####.', '#....', '#....', '#....'],
    'R': ['####.', '#...#', '#...#', '####.', '#.#..', '#..#.', '#...#'],
    'A': ['.###.', '#...#', '#...#', '#####', '#...#', '#...#', '#...#'],
    'L': ['#....', '#....', '#....', '#....', '#....', '#....', '#####'],
    'N': ['#...#', '##..#', '#.#.#', '#..##', '#...#', '#...#', '#...#'],
    ' ': ['.....'] * 7,
}


def block_text(C, xx, yy, text, cx, cy, px, accents=()):
    """Texte en blocs biseautés, centré sur (cx, cy). accents = index des lettres qui portent un accent aigu."""
    n = len(text)
    tw = (n * 6 - 1) * px
    x0, y0 = cx - tw / 2, cy - 3.0 * px
    for i, ch in enumerate(text):
        g = FONT[ch]
        cells = [(c, r) for r in range(7) for c in range(5) if g[r][c] == '#']
        if i in accents:
            cells += [(3, -3), (2, -2)]
        for c, r in cells:
            bx, by = x0 + (i * 6 + c) * px, y0 + r * px
            q = [(bx + 0.3, by + 0.3), (bx + px - 0.3, by + 0.3), (bx + px - 0.3, by + px - 0.3), (bx + 0.3, by + px - 0.3)]
            C.fill([(x + px * 0.18, y + px * 0.22) for x, y in q], '#3b2412', 0.35, world=False)
            b, a = C.fill(q, '#9e2a1e', 1.0, world=False)
            if b is None:
                continue
            y0_, y1_, x0_, x1_ = b
            lx, ly = xx[y0_:y1_, x0_:x1_] - bx, yy[y0_:y1_, x0_:x1_] - by
            C.apply(b, a * ((lx < px * 0.2) | (ly < px * 0.2)), '#e0704a', 0.85)
            C.apply(b, a * ((lx > px * 0.8) | (ly > px * 0.8)), '#5a140e', 0.85)


def paint_cartouche(C, xx, yy, cx, cy, text):
    px = 7.5
    tw = (len(text) * 6 - 1) * px
    w, h = tw / 2 + 46, 44
    ribbon = [(cx - w, cy - h), (cx + w, cy - h), (cx + w + 26, cy - h * 0.2), (cx + w, cy + h * 0.6),
              (cx + w, cy + h), (cx - w, cy + h), (cx - w, cy + h * 0.6), (cx - w - 26, cy - h * 0.2)]
    C.fill([(x + 6, y + 8) for x, y in ribbon], '#2a1a10', 0.35, world=False)
    b, a = C.fill(ribbon, '#f4e6c4', 1.0, world=False)
    y0, y1, x0, x1 = b
    C.apply(b, a * (yy[y0:y1, x0:x1] > cy + h * 0.55), '#e3c58d', 0.8)
    C.outline(ribbon, '#3b2412', 2.4, 0.95, world=False)
    inner = [(cx - w + 10, cy - h + 9), (cx + w - 10, cy - h + 9), (cx + w - 10, cy + h - 9), (cx - w + 10, cy + h - 9)]
    C.outline(inner, '#8e2a1d', 2.0, 0.9, world=False)
    for sx in (-1, 1):
        C.circle(cx + sx * (w - 22), cy, 6, '#f2b636', world=False)
        C.circle(cx + sx * (w - 22), cy, 2.4, '#8e2a1d', world=False)
    acc = [i for i, ch in enumerate(text) if ch == 'E' and i in (3, 8)]   # CITÉ, IMPÉRIALE
    block_text(C, xx, yy, text, cx, cy + 4, px, accents=acc)


def paint_rose(C, xx, yy, cx, cy, R):
    rr = C.box([(cx - R * 1.2, cy - R * 1.35), (cx + R * 1.2, cy + R * 1.2)], 2)
    b, bx, by = rr
    lx, ly = (bx - cx) / R, (by - cy) / R
    a = np.arctan2(ly, lx)
    r = np.hypot(lx, ly)
    disc = np.clip((1.08 - r) * R + 0.5, 0, 1)
    C.apply(b, disc, '#f1dfb4', 0.85)
    lim = 0.25 + 0.75 * np.abs(np.cos(a * 2)) ** 8 + 0.35 * np.abs(np.cos(a * 2 + math.pi / 2)) ** 8
    st = r < lim * 0.95
    half = (np.sin(a * 8) > 0) & st
    C.apply(b, st.astype(np.float32), '#8e2a1d', 0.85)
    C.apply(b, half.astype(np.float32), '#f1dfb4', 0.8)
    C.apply(b, ((r > 0.98) & (r < 1.03)).astype(np.float32), '#3b2412', 0.9)
    C.apply(b, ((r > 1.06) & (r < 1.09)).astype(np.float32), '#3b2412', 0.7)
    C.apply(b, (r < 0.08).astype(np.float32), '#f2b636', 1.0)
    block_text(C, xx, yy, 'N', cx, cy - R * 1.22, 4.2)


if __name__ == '__main__':
    here = os.path.dirname(os.path.abspath(__file__))
    if sys.argv[1:] == ['manifest']:
        mf = os.path.join(here, '..', '..', 'site', 'assets', 'manifest.json')
        with open(mf, encoding='utf-8') as f:
            m = json.load(f)
        for e in m['models']:
            if e['id'] == 'map':
                e['hotspots_uv'] = hotspots_uv()
        with open(mf, 'w', encoding='utf-8') as f:
            json.dump(m, f, ensure_ascii=False, indent=2)
            f.write('\n')
        print('hotspots_uv écrits')
    else:
        from PIL import Image
        img = paint()
        out = os.path.join(here, 'previews', '_city_plan.png')
        os.makedirs(os.path.dirname(out), exist_ok=True)
        Image.fromarray((img * 255).astype(np.uint8)).save(out)
        print('->', out)
