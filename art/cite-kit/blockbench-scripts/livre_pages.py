"""Peint les pages du livre géant de l'Enchanteur (mat_livre_geant_pages.png, 512 x 288).

Page gauche : « Enchan- » (initiale dorée) puis « tements », sur deux lignes comme la page
droite et à la même hauteur d'x au moins : sur une seule ligne, le mot de 13 lettres restait
aussi petit qu'avant (retour de Duncan, capture 1). Plus de filet ni de cercle de runes.
Page droite : « de qualité » puis « supérieure ».

Les glyphes sont tracés ici à la plume large (pas de police externe), en coordonnées où
la hauteur d'x vaut 1, la ligne de base est à 0 et l'axe y monte.

La reliure n'est pas plane (dos visible entre les pages, segments page_*_4 en retrait,
signet devant) : ces zones sont lues dans le .bbmodel et le script échoue si un pixel
d'encre y tombe. Il affiche aussi la taille des lettres en blocs.

Usage : python livre_pages.py [--sortie chemin.png]
La texture est ensuite appliquée au .bbmodel et exportée par Blockbench.
"""
import argparse
import json
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

RACINE = Path(__file__).resolve().parents[3]
BBMODEL = RACINE / "art/cite-kit/bbmodel/livre_geant.bbmodel"
SORTIE = RACINE / "mod/src/main/resources/assets/interregne/textures/block/mat_livre_geant_pages.png"
NOM_TEXTURE = "mat_livre_geant_pages.png"

W, H = 512, 288
SS = 4  # suréchantillonnage du tracé

ENCRE = (42, 24, 14)
OR = (214, 160, 48)
OR_CLAIR = (246, 210, 110)
OR_SOMBRE = (112, 68, 18)
BLEU = (58, 78, 168)
BLEU_CLAIR = (128, 150, 222)
PARCHEMIN = (228, 212, 172)
CADRE = (172, 140, 96)

NIB_ANGLE = math.radians(38)

# --- Glyphes : (avance, [traits]), un trait = liste de points (x, y) lissés en Catmull-Rom.
ARCHE = [(0.16, 0.62), (0.36, 0.95), (0.55, 1.0), (0.66, 0.86), (0.65, 0.12), (0.74, 0.0), (0.84, 0.07)]
JAMBAGE_X = [(0.03, 0.84), (0.15, 1.0), (0.16, 0.0)]
PANSE = [(0.60, 0.86), (0.44, 1.0), (0.20, 0.92), (0.06, 0.52), (0.10, 0.12), (0.26, 0.0), (0.46, 0.14), (0.61, 0.62)]
GLYPHES = {
    "n": (0.86, [JAMBAGE_X, ARCHE]),
    "h": (0.86, [[(0.04, 1.55), (0.17, 1.72), (0.16, 0.0)], ARCHE]),
    "m": (1.26, [JAMBAGE_X,
                 [(0.16, 0.62), (0.32, 0.95), (0.47, 1.0), (0.57, 0.86), (0.57, 0.0)],
                 [(0.57, 0.62), (0.75, 0.95), (0.90, 1.0), (1.0, 0.86), (0.99, 0.12), (1.08, 0.0), (1.18, 0.07)]]),
    "a": (0.86, [PANSE, [(0.63, 1.0), (0.61, 0.12), (0.70, 0.0), (0.82, 0.07)]]),
    "d": (0.86, [PANSE, [(0.56, 1.62), (0.66, 1.72), (0.61, 0.12), (0.70, 0.0), (0.82, 0.07)]]),
    "q": (0.80, [PANSE, [(0.63, 1.0), (0.62, -0.66)], [(0.50, -0.66), (0.76, -0.62)]]),
    "c": (0.66, [[(0.58, 0.84), (0.44, 1.0), (0.20, 0.92), (0.06, 0.52), (0.11, 0.12), (0.30, 0.0), (0.56, 0.12)]]),
    "e": (0.68, [[(0.10, 0.44), (0.40, 0.58), (0.58, 0.80), (0.44, 1.0), (0.20, 0.92), (0.06, 0.52), (0.11, 0.12),
                  (0.30, 0.0), (0.58, 0.14)]]),
    "s": (0.62, [[(0.54, 0.88), (0.38, 1.0), (0.16, 0.92), (0.13, 0.68), (0.44, 0.42), (0.50, 0.14), (0.30, 0.0),
                  (0.04, 0.10)]]),
    "t": (0.54, [[(0.20, 1.40), (0.18, 0.12), (0.29, 0.0), (0.46, 0.10)], [(0.0, 0.94), (0.46, 0.96)]]),
    "u": (0.86, [[(0.03, 0.84), (0.15, 1.0), (0.15, 0.22), (0.28, 0.0), (0.48, 0.08), (0.62, 0.42)],
                 [(0.63, 1.0), (0.62, 0.12), (0.71, 0.0), (0.83, 0.07)]]),
    "i": (0.44, [[(0.02, 0.84), (0.14, 1.0), (0.14, 0.12), (0.24, 0.0), (0.36, 0.07)],
                 [(0.12, 1.34), (0.20, 1.42)]]),
    "l": (0.44, [[(0.03, 1.55), (0.17, 1.72), (0.14, 0.12), (0.24, 0.0), (0.36, 0.07)]]),
    "p": (0.80, [[(0.03, 0.84), (0.15, 1.0), (0.15, -0.66)], [(-0.02, -0.66), (0.30, -0.62)],
                 [(0.15, 0.58), (0.38, 0.98), (0.58, 0.88), (0.68, 0.50), (0.56, 0.10), (0.34, 0.0), (0.15, 0.14)]]),
    "r": (0.62, [JAMBAGE_X, [(0.16, 0.62), (0.34, 0.94), (0.52, 1.0), (0.62, 0.88)]]),
    " ": (0.42, []),
    "-": (0.46, [[(0.06, 0.44), (0.40, 0.50)]]),
    # Capitale dorée, tracée en hauteur 1 puis mise à l'échelle par le paramètre `cap`.
    "E": (0.78, [[(0.30, 0.96), (0.20, 0.5), (0.22, 0.03)],
                 [(0.06, 0.92), (0.30, 1.0), (0.60, 0.97), (0.74, 1.02)],
                 [(0.22, 0.52), (0.52, 0.54)],
                 [(0.02, 0.06), (0.24, 0.0), (0.56, 0.04), (0.78, 0.10)]]),
}
ACCENT = [(0.30, 1.20), (0.52, 1.46)]
PENTE = 0.16  # italique


def catmull(points, pas=24):
    if len(points) < 3:
        out = []
        for (x0, y0), (x1, y1) in zip(points, points[1:]):
            out += [(x0 + (x1 - x0) * t / pas, y0 + (y1 - y0) * t / pas) for t in range(pas)]
        return out + [points[-1]]
    p = [points[0]] + list(points) + [points[-1]]
    out = []
    for i in range(1, len(p) - 2):
        p0, p1, p2, p3 = p[i - 1], p[i], p[i + 1], p[i + 2]
        for k in range(pas):
            t = k / pas
            t2, t3 = t * t, t * t * t
            out.append(tuple(0.5 * (2 * p1[j] + (-p0[j] + p2[j]) * t + (2 * p0[j] - 5 * p1[j] + 4 * p2[j] - p3[j]) * t2
                                    + (-p0[j] + 3 * p1[j] - 3 * p2[j] + p3[j]) * t3) for j in range(2)))
    return out + [points[-1]]


def tracer(draw, traits, ox, base, echelle, plume, fin, serre=1.0):
    """Plume large : un segment de largeur `plume` incliné de NIB_ANGLE, balayé le long du trait."""
    nx, ny = math.cos(NIB_ANGLE) * plume / 2, -math.sin(NIB_ANGLE) * plume / 2
    for trait in traits:
        pts = [((ox + (x * serre + PENTE * y) * echelle) * SS, (base - y * echelle) * SS) for x, y in catmull(trait)]
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            draw.polygon([(x0 - nx * SS, y0 - ny * SS), (x0 + nx * SS, y0 + ny * SS),
                          (x1 + nx * SS, y1 + ny * SS), (x1 - nx * SS, y1 - ny * SS)], fill=255)
            draw.line([(x0, y0), (x1, y1)], fill=255, width=max(1, int(fin * SS)))


def largeur(texte, cap=None, serre=1.0):
    return sum(GLYPHES[c][0] * (cap if (c.isupper() and cap) else serre) for c in texte.replace("é", "e")) \
        + 0.04 * (len(texte) - 1)


def ecrire(texte, x, base, xh, plume, fin, cap=None, serre=1.0):
    """Rend chaque lettre dans son propre masque (pour mesurer), renvoie [(lettre, masque)]."""
    lettres = []
    for c in texte:
        cle = "e" if c == "é" else c
        av, traits = GLYPHES[cle]
        m = Image.new("L", (W * SS, H * SS), 0)
        d = ImageDraw.Draw(m)
        if c.isupper() and cap:
            tracer(d, traits, x, base, xh * cap, plume * 1.25, fin)
            av *= cap
        else:
            tracer(d, traits, x, base, xh, plume, fin, serre)
            av *= serre
            if c == "é":
                tracer(d, [ACCENT], x, base, xh, plume * 0.8, fin, serre)
        lettres.append((c, m))
        x += (av + 0.04) * xh
    return lettres


def reduire(m):
    """Masque suréchantillonné -> couverture 512 x 288 en 3 niveaux (bords nets à la manière du pixel art)."""
    m = m.resize((W, H), Image.BOX)
    return m.point(lambda v: 0 if v < 70 else (150 if v < 150 else 255))


def boite(m):
    b = reduire(m).getbbox()
    return b


def zone_interdite():
    """Rectangles (x0, y0, x1, y1) en pixels de texture : segments page_*_4, dos et signet projetés sur les pages."""
    modele = json.loads(BBMODEL.read_text(encoding="utf-8"))
    idx = next(i for i, t in enumerate(modele["textures"]) if t["name"] == NOM_TEXTURE)
    uw = modele["textures"][idx].get("uv_width", 16)
    vh = modele["textures"][idx].get("uv_height", 16)
    pages = {e["name"].lstrip("#"): e for e in modele["elements"] if e["faces"].get("north", {}).get("texture") == idx}
    # Projection modèle -> texture, tirée des faces nord des pages (affine en x et en y).
    xs, us, ys, vs = [], [], [], []
    for e in pages.values():
        u0, v0, u1, v1 = e["faces"]["north"]["uv"]
        xs += [e["to"][0], e["from"][0]]
        us += [u0, u1]
        ys += [e["to"][1], e["from"][1]]
        vs += [v0, v1]
    ax = (us[1] - us[0]) / (xs[1] - xs[0])
    bx = us[0] - ax * xs[0]
    ay = (vs[1] - vs[0]) / (ys[1] - ys[0])
    by = vs[0] - ay * ys[0]

    def px(x0, y0, x1, y1):
        ua, ub = sorted((ax * x0 + bx, ax * x1 + bx))
        va, vb = sorted((ay * y0 + by, ay * y1 + by))
        return (max(0, math.floor(ua * W / uw)), max(0, math.floor(va * H / vh)),
                min(W, math.ceil(ub * W / uw)), min(H, math.ceil(vb * H / vh)))

    rects = {}
    for e in modele["elements"]:
        n = e["name"].lstrip("#")
        if n in ("page_g_4", "page_d_4", "dos", "signet", "signet_bout"):
            rects[n] = px(e["from"][0], e["from"][1], e["to"][0], e["to"][1])
    px_bloc_x = 16 * abs(ax) * W / uw  # 16 unités de modèle = 1 bloc
    px_bloc_y = 16 * abs(ay) * H / vh
    return rects, px_bloc_x, px_bloc_y


def parchemin(rects):
    random.seed(7)
    im = Image.new("RGB", (W, H), PARCHEMIN)
    px = im.load()
    gx0 = min(r[0] for r in rects.values())
    gx1 = max(r[2] for r in rects.values())
    milieu = (gx0 + gx1) / 2
    for y in range(H):
        for x in range(W):
            r, g, b = PARCHEMIN
            n = random.randint(-7, 7)
            if random.random() < 0.03:
                n -= 14
            d = abs(x - milieu)
            if d < 60:  # ombre de la reliure
                n -= int(30 * (1 - d / 60) ** 2)
            bord = min(x, W - 1 - x, y, H - 1 - y)
            if bord < 6:
                n -= (6 - bord) * 4
            px[x, y] = (r + n, g + n, b + n - 3)
    d = ImageDraw.Draw(im)
    for x0, x1 in ((6, gx0 - 6), (gx1 + 6, W - 7)):
        d.rectangle([x0, 6, x1, H - 7], outline=CADRE, width=2)
        d.rectangle([x0 + 4, 10, x1 - 4, H - 11], outline=(196, 170, 124), width=1)
    return im, gx0, gx1


def poser(im, masque, couleur):
    cov = reduire(masque)
    calque = Image.new("RGB", (W, H), couleur)
    im.paste(calque, (0, 0), cov)
    return cov


def runes(cx, cy, r):
    m_trait = Image.new("L", (W * SS, H * SS), 0)
    m_clair = Image.new("L", (W * SS, H * SS), 0)
    d, dc = ImageDraw.Draw(m_trait), ImageDraw.Draw(m_clair)
    s = SS
    d.ellipse([(cx - r) * s, (cy - r) * s, (cx + r) * s, (cy + r) * s], outline=255, width=3 * s)
    d.ellipse([(cx - r + 6) * s, (cy - r + 6) * s, (cx + r - 6) * s, (cy + r - 6) * s], outline=255, width=1 * s + 2)
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        x0, y0 = cx + math.cos(a) * (r - 4.5), cy + math.sin(a) * (r - 4.5)
        x1, y1 = cx + math.cos(a + 0.18) * (r - 2), cy + math.sin(a + 0.18) * (r - 2)
        dc.line([(x0 * s, y0 * s), (x1 * s, y1 * s)], fill=255, width=2 * s)
    e = r - 9
    etoile = []
    for k in range(8):
        a = k * math.pi / 4 - math.pi / 2
        rr = e if k % 2 == 0 else e * 0.28
        etoile.append(((cx + math.cos(a) * rr) * s, (cy + math.sin(a) * rr) * s))
    d.polygon(etoile, fill=255)
    dc.ellipse([(cx - 2) * s, (cy - 2) * s, (cx + 2) * s, (cy + 2) * s], fill=255)
    return m_trait, m_clair


def filet(x0, x1, y):
    m = Image.new("L", (W * SS, H * SS), 0)
    d = ImageDraw.Draw(m)
    c = (x0 + x1) / 2
    d.line([(x0 * SS, y * SS), ((c - 6) * SS, y * SS)], fill=255, width=2 * SS)
    d.line([((c + 6) * SS, y * SS), (x1 * SS, y * SS)], fill=255, width=2 * SS)
    d.polygon([((c - 4) * SS, y * SS), (c * SS, (y - 4) * SS), ((c + 4) * SS, y * SS), (c * SS, (y + 4) * SS)], fill=255)
    return m


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser()
    ap.add_argument("--sortie", default=str(SORTIE))
    args = ap.parse_args()

    rects, px_bloc_x, px_bloc_y = zone_interdite()
    im, gx0, gx1 = parchemin(rects)
    marge = 16
    g0, g1 = 6 + marge, gx0 - 6 - marge          # page gauche, zone d'écriture
    d0, d1 = gx1 + 6 + marge, W - 7 - marge      # page droite
    plume_k, fin_k = 0.25, 0.045

    encre = []      # (étiquette, [(lettre, masque)])
    BASES = (106, 212)
    # Page droite : deux lignes, même hauteur d'x, réglée sur la plus longue.
    l1, l2 = "de qualité", "supérieure"
    xh_d = (d1 - d0) / (max(largeur(l1), largeur(l2)) + PENTE * 1.7)
    # Page gauche : « Enchan- » / « tements », initiale dorée, même hauteur d'x que la page
    # droite au moins, réglée sur la plus longue des deux lignes.
    CAP = 1.75
    g1_, g2_ = "Enchan-", "tements"
    xh_g = (g1 - g0) / (max(largeur(g1_, CAP), largeur(g2_)) + PENTE * CAP)
    lettres_g = []
    lignes_g = []
    for texte, base in ((g1_, BASES[0]), (g2_, BASES[1])):
        lx = g0 + ((g1 - g0) - (largeur(texte, CAP) + PENTE) * xh_g) / 2
        lettres = ecrire(texte, lx, base, xh_g, 0.27 * xh_g, fin_k * xh_g, cap=CAP)
        lignes_g.append((texte, lettres))
        lettres_g += lettres
    encre += lignes_g
    base_g = BASES[0]
    lignes_d = []
    for texte, base in ((l1, BASES[0]), (l2, BASES[1])):
        lx = d0 + ((d1 - d0) - (largeur(texte) + PENTE) * xh_d) / 2
        lignes_d.append((texte, ecrire(texte, lx, base, xh_d, plume_k * xh_d, fin_k * xh_d)))
    encre += lignes_d

    couverture = Image.new("L", (W, H), 0)
    for etiquette, lettres in encre:
        for c, m in lettres:
            if c.isupper():
                halo = m.filter(ImageFilter.MaxFilter(2 * SS + 1))
                poser(im, halo, OR_SOMBRE)
                cov = poser(im, m, OR)
                reflet = Image.new("L", m.size, 0)
                reflet.paste(m.crop((0, 0, m.size[0], int((base_g - xh_g * CAP * 0.55) * SS))), (0, 0))
                poser(im, reflet, OR_CLAIR)
                cov = reduire(halo)
            else:
                cov = poser(im, m, ENCRE)
            couverture.paste(255, (0, 0), cov)

    # --- Contrôles
    ok = True
    print("Zone interdite (pixels de texture, lue dans le .bbmodel) :")
    total = 0
    cpx = couverture.load()
    for n, (x0, y0, x1, y1) in sorted(rects.items()):
        k = sum(1 for y in range(y0, y1) for x in range(x0, x1) if cpx[x, y] > 0)
        total += k
        print(f"  {n:12s} x {x0}-{x1}  y {y0}-{y1} : {k} pixel(s) d'encre")
    print(f"  total : {total} pixel(s) d'encre en zone interdite")
    if total:
        ok = False
    print(f"Échelle : {px_bloc_x:.2f} px/bloc en largeur, {px_bloc_y:.2f} px/bloc en hauteur")

    def hauteur(lettres, c):
        b = boite(dict(lettres)[c])
        return (b[3] - b[1]) / px_bloc_y

    cap = hauteur(lettres_g, "E")
    xg = hauteur(lettres_g, "n")
    asc = hauteur(lettres_g, "h")
    print(f"« Enchan-/tements » : capitale E {cap:.2f} bloc, hampe h {asc:.2f} bloc, hauteur d'x {xg:.2f} bloc")
    if cap < 0.95:
        ok = False
        print("  ÉCHEC : capitale < 0,95 bloc")
    xd_ref = hauteur(lignes_d[1][1], "u")
    if xg < xd_ref - 0.02:
        ok = False
        print(f"  ÉCHEC : hauteur d'x à gauche ({xg:.2f}) plus petite qu'à droite ({xd_ref:.2f})")
    for texte, lettres in lignes_d:
        xd = hauteur(lettres, "u")
        print(f"« {texte} » : hauteur d'x {xd:.2f} bloc (lettre u)")
        if xd < 0.65:
            ok = False
            print("  ÉCHEC : hauteur d'x < 0,65 bloc")
    for etiquette, lettres in encre:
        b = None
        for _, m in lettres:
            bb = boite(m)
            if bb is None:
                continue
            b = bb if b is None else (min(b[0], bb[0]), min(b[1], bb[1]), max(b[2], bb[2]), max(b[3], bb[3]))
        print(f"  {etiquette:15s} occupe x {b[0]}-{b[2]}  y {b[1]}-{b[3]}  "
              f"({(b[2] - b[0]) / px_bloc_x:.2f} x {(b[3] - b[1]) / px_bloc_y:.2f} blocs)")
    if not ok:
        print("ÉCHEC : texture non écrite")
        sys.exit(1)
    Path(args.sortie).parent.mkdir(parents=True, exist_ok=True)
    im.save(args.sortie)
    print(f"Écrit : {args.sortie} ({W} x {H})")


if __name__ == "__main__":
    main()
