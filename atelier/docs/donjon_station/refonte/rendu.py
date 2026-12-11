"""Aperçus des .bbmodel sans lancer le jeu : lit les fichiers Blockbench eux-mêmes (éléments, rotations, UV, textures)
et les dessine en projection orthographique avec un tampon de profondeur. Demande Pillow.
    python rendu.py                        tous les blocs du catalogue -> apercus/<bloc>.png
Copié du dossier de la Tour des Souffles (atelier/docs/donjon_3/tour_des_souffles/rendu.py), adapté au catalogue de la Station.
"""
import base64
import io
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

sys.dont_write_bytecode = True
ICI = Path(__file__).resolve().parent
CASE, SUR = 300, 2
FOND = (35, 40, 50, 255)
# coins de chaque face dans l'ordre haut-gauche, haut-droite, bas-droite, bas-gauche (vus de l'extérieur) : 0 = from, 1 = to
FACES = {
    "north": [(1, 1, 0), (0, 1, 0), (0, 0, 0), (1, 0, 0)], "south": [(0, 1, 1), (1, 1, 1), (1, 0, 1), (0, 0, 1)],
    "east": [(1, 1, 1), (1, 1, 0), (1, 0, 0), (1, 0, 1)], "west": [(0, 1, 0), (0, 1, 1), (0, 0, 1), (0, 0, 0)],
    "up": [(0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1)], "down": [(0, 0, 1), (1, 0, 1), (1, 0, 0), (0, 0, 0)],
}
NORMALES = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
LUMIERE = {"north": 0.86, "south": 0.8, "east": 0.66, "west": 0.7, "up": 1.0, "down": 0.5}


def tourner(p, rx, ry, rz):
    x, y, z = p
    for axe, ang in (("x", rx), ("y", ry), ("z", rz)):
        if not ang:
            continue
        c, s = math.cos(math.radians(ang)), math.sin(math.radians(ang))
        if axe == "x":
            y, z = y * c - z * s, y * s + z * c
        elif axe == "y":
            x, z = x * c + z * s, -x * s + z * c
        else:
            x, y = x * c - y * s, x * s + y * c
    return [x, y, z]


def vue(p, lacet, tangage):
    x, y, z = tourner(p, 0, 180 + lacet, 0)
    c, s = math.cos(math.radians(tangage)), math.sin(math.radians(tangage))
    return [x, y * c - z * s, y * s + z * c]                 # x à droite, y en haut, z vers l'œil


def sommets(modele, lacet, tangage):
    for e in modele["elements"]:
        de, a, o, r = e["from"], e["to"], e.get("origin", [0, 0, 0]), e.get("rotation", [0, 0, 0])
        for nom, coins in FACES.items():
            face = e["faces"].get(nom)
            if not face or face.get("texture") is None:
                continue
            n = vue(tourner(NORMALES[nom], *r), lacet, tangage)
            if n[2] <= 1e-6:
                continue
            pts = []
            for c in coins:
                p = [de[i] if c[i] == 0 else a[i] for i in range(3)]
                p = tourner([p[i] - o[i] for i in range(3)], *r)
                pts.append(vue([p[0] + o[0] - 8, p[1] + o[1] - 8, p[2] + o[2] - 8], lacet, tangage))
            yield nom, face, pts


def rendre(chemin, lacet=-32, tangage=24, cadre=None):
    modele = json.loads(Path(chemin).read_text(encoding="utf-8"))
    texs = [Image.open(io.BytesIO(base64.b64decode(t["source"].split(",", 1)[1]))).convert("RGBA") for t in modele["textures"]]
    lumineuses = [t["name"].startswith("lum_") for t in modele["textures"]]
    # les uv sont en unités de la grille de l'éditeur (16 pour un bloc, la résolution du modèle pour une entité)
    res = modele.get("resolution", {"width": 16, "height": 16})
    echelles = [(t.width / t_meta.get("uv_width", res["width"]), t.height / t_meta.get("uv_height", res["height"]))
                for t, t_meta in zip(texs, modele["textures"])]
    quads = list(sommets(modele, lacet, tangage))
    if cadre is None:
        cadre = etendue([chemin], lacet, tangage)
    cx, cy, champ = cadre
    W = CASE * SUR
    k = W / champ
    img = [FOND] * (W * W)
    prof = [-1e9] * (W * W)
    for nom, face, pts in quads:
        tex = texs[face["texture"]]
        px = tex.load()
        eu, ev = echelles[face["texture"]]
        u0, v0, u1, v1 = face["uv"]
        ombre = 1.0 if lumineuses[face["texture"]] else LUMIERE[nom]
        ecran = [((p[0] - cx) * k + W / 2, W / 2 - (p[1] - cy) * k, p[2]) for p in pts]
        uvs = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
        for tri in ((0, 1, 2), (0, 2, 3)):
            (ax, ay, az), (bx, by, bz), (qx, qy, qz) = (ecran[i] for i in tri)
            d = (by - qy) * (ax - qx) + (qx - bx) * (ay - qy)
            if abs(d) < 1e-9:
                continue
            for y in range(max(0, int(min(ay, by, qy))), min(W, int(max(ay, by, qy)) + 1)):
                for x in range(max(0, int(min(ax, bx, qx))), min(W, int(max(ax, bx, qx)) + 1)):
                    l1 = ((by - qy) * (x + .5 - qx) + (qx - bx) * (y + .5 - qy)) / d
                    l2 = ((qy - ay) * (x + .5 - qx) + (ax - qx) * (y + .5 - qy)) / d
                    l3 = 1 - l1 - l2
                    if l1 < -1e-6 or l2 < -1e-6 or l3 < -1e-6:
                        continue
                    z = l1 * az + l2 * bz + l3 * qz
                    i = y * W + x
                    if z <= prof[i]:
                        continue
                    u = l1 * uvs[tri[0]][0] + l2 * uvs[tri[1]][0] + l3 * uvs[tri[2]][0]
                    v = l1 * uvs[tri[0]][1] + l2 * uvs[tri[1]][1] + l3 * uvs[tri[2]][1]
                    r, g, b, al = px[min(tex.width - 1, max(0, int(u * eu))), min(tex.height - 1, max(0, int(v * ev)))]
                    if al < 128:
                        continue
                    prof[i] = z
                    img[i] = (int(r * ombre), int(g * ombre), int(b * ombre), 255)
    sortie = Image.new("RGBA", (W, W))
    sortie.putdata(img)
    return sortie.resize((CASE, CASE), Image.LANCZOS)


def etendue(chemins, lacet=-32, tangage=24):
    """Cadrage commun à plusieurs états d'un même bloc : centre et largeur du champ."""
    xs, ys = [], []
    for c in chemins:
        modele = json.loads(Path(c).read_text(encoding="utf-8"))
        for _, _, pts in sommets(modele, lacet, tangage):
            xs += [p[0] for p in pts]
            ys += [p[1] for p in pts]
    return (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2, max(max(xs) - min(xs), max(ys) - min(ys), 18) * 1.14


def police(taille):
    for p in ("C:/Windows/Fonts/segoeuib.ttf", "DejaVuSans-Bold.ttf"):
        try:
            return ImageFont.truetype(p, taille)
        except OSError:
            pass
    return ImageFont.load_default()


def apercu_entite(chemin, lacet=-32, tangage=18):
    """L'aperçu d'un modèle d'entité Blockbench (format « modded_entity ») dans sa pose de repos."""
    return rendre(chemin, lacet, tangage)


def apercus():
    """Un aperçu par bloc du catalogue (blocs.CATALOGUE) : tous ses états côte à côte, même cadrage."""
    import blocs
    dossier = ICI / "apercus"
    dossier.mkdir(exist_ok=True)
    for b in blocs.CATALOGUE:
        etats = b["etats"] or [""]
        chemins = [blocs.MODELES / (b["id"] + (f"_{e}" if e else "") + ".bbmodel") for e in etats]
        cadre = etendue(chemins)
        planche = Image.new("RGBA", (CASE * len(chemins) + 6 * (len(chemins) - 1), CASE + 40), (255, 255, 255, 255))
        d = ImageDraw.Draw(planche)
        for i, (etat, c) in enumerate(zip(etats, chemins)):
            x = i * (CASE + 6)
            planche.paste(rendre(c, cadre=cadre), (x, 0))
            d.text((x + CASE / 2, CASE + 20), etat.replace("_", " "), fill=(40, 46, 70, 255), font=police(26), anchor="mm")
        planche.convert("RGB").save(dossier / f"{b['id']}.png")
        print("aperçu", b["id"])


if __name__ == "__main__":
    apercus()
