"""Croquis isométriques des concepts de boutiques et services (chantier A).

Lit concepts.json (même dossier), voxelise chaque concept au bloc près et le rend en
isométrie vraie, éclairé par face, avec le sol, l'allée qui part de la porte, un repère
de porte et un personnage de 2 blocs pour l'échelle. À droite, la façade vue de face depuis la rue,
à la même échelle : c'est là que l'enseigne se lit. Tous les croquis partagent la même
échelle et la même taille d'image.

Usage : python croquis_iso.py [--sortie DOSSIER] [--id ID ...]
Par défaut : mod/docs/img/concepts/<id>.png
"""
import argparse
import json
import math
import os
import sys

from PIL import Image, ImageDraw, ImageFont

ICI = os.path.dirname(os.path.abspath(__file__))
MOD = os.path.normpath(os.path.join(ICI, "..", ".."))
SORTIE = os.path.join(MOD, "docs", "img", "concepts")

SOL = "#a9b98c"
ALLEE = "#cbbf9e"
FOND = "#f3f0e8"
MARGE_SOL = 4


def rgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def ombre(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def plage(a, b):
    return range(int(math.floor(a)) - 1, int(math.ceil(b)) + 1)


def decaler(p, k):
    """Copie de la primitive décalée de k fois le pas de 'rep'."""
    dx, dy, dz = p["rep"]["pas"]
    q = {c: v for c, v in p.items() if c != "rep"}
    for cle in ("p", "a", "b"):
        if cle in q:
            q[cle] = [q[cle][0] + k * dx, q[cle][1] + k * dy, q[cle][2] + k * dz]
    return q


def voxels(p):
    """Rend la liste des voxels (x, y, z) d'une primitive, testés en leur centre.
    'rep' = {"n": N, "pas": [dx, dy, dz]} répète la primitive N fois (colonnes, piliers)."""
    if "rep" in p:
        return [v for k in range(p["rep"]["n"]) for v in voxels(decaler(p, k))]
    t = p["t"]
    out = []
    if t == "box":
        (x0, y0, z0), (w, h, d) = p["p"], p["s"]
        for x in plage(x0, x0 + w):
            for y in plage(y0, y0 + h):
                for z in plage(z0, z0 + d):
                    if x0 <= x + .5 < x0 + w and y0 <= y + .5 < y0 + h and z0 <= z + .5 < z0 + d:
                        out.append((x, y, z))
    elif t == "prism":
        (x0, y0, z0), (w, h, d) = p["p"], p["s"]
        for x in plage(x0, x0 + w):
            for y in plage(y0, y0 + h):
                for z in plage(z0, z0 + d):
                    cx, cy, cz = x + .5, y + .5, z + .5
                    if not (x0 <= cx < x0 + w and y0 <= cy < y0 + h and z0 <= cz < z0 + d):
                        continue
                    if p["faitage"] == "x":
                        u = abs(cz - (z0 + d / 2)) / (d / 2)
                    else:
                        u = abs(cx - (x0 + w / 2)) / (w / 2)
                    if cy - y0 <= h * (1 - u) + .25:
                        out.append((x, y, z))
    elif t == "cyl":
        cx, cy, cz = p["p"]
        r, l, axe = p["r"], p["l"], p["axe"]
        inner = p.get("inner", 0)
        garde = p.get("garde")
        lo = {"x": (cx, cy - r, cz - r), "y": (cx - r, cy, cz - r), "z": (cx - r, cy - r, cz)}[axe]
        hi = {"x": (cx + l, cy + r, cz + r), "y": (cx + r, cy + l, cz + r), "z": (cx + r, cy + r, cz + l)}[axe]
        for x in plage(lo[0], hi[0]):
            for y in plage(lo[1], hi[1]):
                for z in plage(lo[2], hi[2]):
                    px, py, pz = x + .5, y + .5, z + .5
                    if axe == "x":
                        a, u, v = px - cx, py - cy, pz - cz
                    elif axe == "y":
                        a, u, v = py - cy, px - cx, pz - cz
                    else:
                        a, u, v = pz - cz, px - cx, py - cy
                    dist = math.hypot(u, v)
                    if not (0 <= a < l and dist <= r and dist >= inner):
                        continue
                    if garde == "haut" and py < cy:
                        continue
                    if garde == "bas" and py > cy:
                        continue
                    if py < p.get("ymin", py):
                        continue
                    out.append((x, y, z))
    elif t == "cone":
        cx, y0, cz = p["p"]
        r, h = p["r"], p["h"]
        for x in plage(cx - r, cx + r):
            for y in plage(y0, y0 + h):
                for z in plage(cz - r, cz + r):
                    t_ = (y + .5 - y0) / h
                    if 0 <= t_ <= 1 and math.hypot(x + .5 - cx, z + .5 - cz) <= r * (1 - t_) + .3:
                        out.append((x, y, z))
    elif t in ("sphere", "octa"):
        cx, cy, cz = p["p"]
        r = p["r"]
        for x in plage(cx - r, cx + r):
            for y in plage(cy - r, cy + r):
                for z in plage(cz - r, cz + r):
                    dx, dy, dz = x + .5 - cx, y + .5 - cy, z + .5 - cz
                    d = math.sqrt(dx * dx + dy * dy + dz * dz) if t == "sphere" else abs(dx) + abs(dy) + abs(dz)
                    if d <= r:
                        out.append((x, y, z))
    elif t == "line":
        a, b, e = p["a"], p["b"], p["e"]
        seg = [b[i] - a[i] for i in range(3)]
        n2 = sum(s * s for s in seg) or 1
        for x in plage(min(a[0], b[0]) - e, max(a[0], b[0]) + e):
            for y in plage(min(a[1], b[1]) - e, max(a[1], b[1]) + e):
                for z in plage(min(a[2], b[2]) - e, max(a[2], b[2]) + e):
                    q = (x + .5 - a[0], y + .5 - a[1], z + .5 - a[2])
                    k = max(0, min(1, sum(q[i] * seg[i] for i in range(3)) / n2))
                    d = math.sqrt(sum((q[i] - k * seg[i]) ** 2 for i in range(3)))
                    if d <= e / 2 + .4:
                        out.append((x, y, z))
    else:
        raise ValueError("primitive inconnue : " + t)
    return out


def couleur(p, v):
    base = p["c"]
    ray = p.get("rayures")
    if ray:
        i = {"x": 0, "y": 1, "z": 2}[ray.get("axe", "x")]
        if (v[i] // ray.get("pas", 1)) % 2:
            base = ray["c"]
    return rgb(base)


def monde(concept):
    """Voxels colorés du concept, plus le sol et l'allée de la porte (y = -1)."""
    vox = {}
    for p in concept["primitives"]:
        for v in voxels(p):
            vox[v] = couleur(p, v)
    w, d = concept["emprise"]
    xs = [v[0] for v in vox] + [0, w - 1]
    zs = [v[2] for v in vox] + [0, d - 1]
    x0, x1 = min(xs) - MARGE_SOL, max(xs) + MARGE_SOL
    z0, z1 = min(zs) - MARGE_SOL, max(zs) + MARGE_SOL
    px, pz = concept["porte"]
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            allee = abs(x + .5 - px) <= 1.6 and z + .5 >= pz - .5
            vox[(x, -1, z)] = rgb(ALLEE if allee else SOL)
    # personnage de 2 blocs, à droite de la porte, sur l'allée
    hx, hz = int(math.floor(px)) + 3, int(math.floor(pz)) + 2
    vox[(hx, 0, hz)] = rgb("#3a5a9a")
    vox[(hx, 1, hz)] = rgb("#e0b890")
    return vox, (hx, hz)


class Projection:
    def __init__(self, s):
        self.a, self.b, self.c = s * math.cos(math.radians(30)), s * .5, s

    def __call__(self, x, y, z):
        return ((x - z) * self.a, (x + z) * self.b - y * self.c)


def emprise_ecran(vox, proj):
    pts = []
    for (x, y, z) in vox:
        for dx in (0, 1):
            for dz in (0, 1):
                for dy in (0, 1):
                    pts.append(proj(x + dx, y + dy, z + dz))
    xs, ys = [p[0] for p in pts], [p[1] for p in pts]
    return min(xs), min(ys), max(xs), max(ys)


def police(taille):
    for nom in ("arial.ttf", "DejaVuSans.ttf", "segoeui.ttf"):
        try:
            return ImageFont.truetype(nom, taille)
        except OSError:
            continue
    return ImageFont.load_default()


def bornes_facade(vox):
    """x min, x max, y max des voxels hors sol : la vue de face."""
    pts = [v for v in vox if v[1] >= 0]
    return min(v[0] for v in pts), max(v[0] for v in pts), max(v[1] for v in pts)


def facade(dr, concept, vox, s, x_img, sol_img):
    """Élévation de la façade, vue de face depuis la rue (+z) : la lecture de l'enseigne.
    Chaque colonne (x, y) montre le voxel le plus proche ; plus il est loin, plus il est sombre."""
    devant = {}
    for (x, y, z), c in vox.items():
        if y >= 0 and ((x, y) not in devant or z > devant[(x, y)][0]):
            devant[(x, y)] = (z, c)
    zs = [z for z, _ in devant.values()]
    zmin, zmax = min(zs), max(zs)
    x0, x1, _ = bornes_facade(vox)
    for (x, y), (z, c) in devant.items():
        f = .55 + .45 * (z - zmin) / max(1, zmax - zmin)
        u, v = x_img + (x - x0) * s, sol_img - (y + 1) * s
        dr.rectangle([u, v, u + s - 1, v + s - 1], fill=ombre(c, f), outline=ombre(c, f * .75))
    dr.line([(x_img - 10, sol_img), (x_img + (x1 - x0 + 1) * s + 10, sol_img)], fill=(110, 110, 100), width=2)
    px = x_img + (concept["porte"][0] - x0) * s
    dr.polygon([(px, sol_img + 4), (px - 8, sol_img + 16), (px + 8, sol_img + 16)], fill=(60, 60, 60))
    f = police(15)
    dr.text((px - 22, sol_img + 18), "entrée", fill=(40, 40, 40), font=f)
    dr.text((x_img, sol_img + 44), "façade vue de face, depuis la rue", fill=(40, 40, 40), font=f)


def rendre(concept, vox, humain, proj, taille, decal, chemin, panneau):
    W, H = taille
    img = Image.new("RGB", (W, H), rgb(FOND))
    dr = ImageDraw.Draw(img)
    ox, oy = decal

    def P(x, y, z):
        u, v = proj(x, y, z)
        return (u + ox, v + oy)

    for (x, y, z) in sorted(vox, key=lambda v: (v[0] + v[1] + v[2], v[1])):
        c = vox[(x, y, z)]
        contour = ombre(c, .72)
        if (x, y + 1, z) not in vox:
            dr.polygon([P(x, y + 1, z), P(x + 1, y + 1, z), P(x + 1, y + 1, z + 1), P(x, y + 1, z + 1)],
                       fill=c, outline=contour)
        if (x + 1, y, z) not in vox:
            dr.polygon([P(x + 1, y, z), P(x + 1, y + 1, z), P(x + 1, y + 1, z + 1), P(x + 1, y, z + 1)],
                       fill=ombre(c, .66), outline=ombre(c, .48))
        if (x, y, z + 1) not in vox:
            dr.polygon([P(x, y, z + 1), P(x + 1, y, z + 1), P(x + 1, y + 1, z + 1), P(x, y + 1, z + 1)],
                       fill=ombre(c, .88), outline=ombre(c, .64))

    for groupe in concept.get("particules", []):
        c = rgb(groupe["c"])
        for (x, y, z) in groupe["pts"]:
            u, v = P(x, y, z)
            dr.ellipse([u - 4, v - 4, u + 4, v + 4], fill=c, outline=ombre(c, .6))

    # repère de porte : flèche blanche qui entre par l'allée
    px, pz = concept["porte"]
    pied = P(px, 0, pz + 3)
    tete = P(px, 0, pz + .2)
    dr.line([pied, tete], fill=(255, 255, 255), width=4)
    ang = math.atan2(tete[1] - pied[1], tete[0] - pied[0])
    for s in (-1, 1):
        dr.line([tete, (tete[0] - 12 * math.cos(ang + s * .5), tete[1] - 12 * math.sin(ang + s * .5))],
                fill=(255, 255, 255), width=4)
    f = police(15)
    dr.text((pied[0] - 62, pied[1] + 4), "entrée", fill=(40, 40, 40), font=f)
    hu = P(humain[0] + 1, 2, humain[1] + 1)
    dr.text((hu[0] + 22, hu[1] - 30), "2 blocs", fill=(40, 40, 40), font=f)

    dr.text((20, 16), concept["nom"], fill=(30, 30, 30), font=police(28))
    dr.text((20, 52), concept["id"], fill=(90, 90, 90), font=police(15))
    dr.text((20, 72), "croquis de volume et de couleur, pas un modèle ; façade à gauche ; échelle commune "
            + str(int(proj.c)) + " px par bloc", fill=(90, 90, 90), font=police(13))
    facade(dr, concept, vox, int(proj.c), *panneau)
    img.save(chemin)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--sortie", default=SORTIE)
    ap.add_argument("--id", nargs="*")
    args = ap.parse_args()
    with open(os.path.join(ICI, "concepts.json"), encoding="utf-8") as fh:
        data = json.load(fh)
    proj = Projection(data.get("echelle_px_par_bloc", 7))
    mondes = [(c, *monde(c)) for c in data["concepts"]]
    boites = [emprise_ecran(v, proj) for (_, v, _) in mondes]
    larg = max(b[2] - b[0] for b in boites)
    haut = max(b[3] - b[1] for b in boites)
    iso_l = max(900, int(larg) + 80)
    s = int(proj.c)
    fac = [bornes_facade(v) for (_, v, _) in mondes]
    fac_l = max(b[1] - b[0] + 1 for b in fac) * s
    fac_h = max(b[2] + 1 for b in fac) * s
    taille = (iso_l + fac_l + 60, max(int(haut) + 140, 110 + fac_h + 80))
    sol_fac = taille[1] - 80
    os.makedirs(args.sortie, exist_ok=True)
    for (c, vox, humain), b in zip(mondes, boites):
        if args.id and c["id"] not in args.id:
            continue
        decal = ((iso_l - (b[2] - b[0])) / 2 - b[0], 110 + (haut - (b[3] - b[1])) - b[1])
        chemin = os.path.join(args.sortie, c["id"] + ".png")
        rendre(c, vox, humain, proj, taille, decal, chemin, (iso_l, sol_fac))
        print("écrit", os.path.relpath(chemin, MOD))
    return 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main())
