"""Dessine la texture des cercles du reseau magique (src/main/resources/assets/interregne/textures/misc/cercle_magique.png).

Notre propre dessin : un anneau grave de runes inventees, une couronne a huit pointes en etoile au milieu (l'embleme de
l'Empire), et les pieces qui vont avec (halo, anneau simple, voile, colonne, etincelle). Une seule image pour tout le rendu.
A lancer depuis mod/ : python tools/gen_cercle_magique.py (Pillow et numpy).
Les places des pieces sont celles de client/warehouse/MagicCircleRenderer.java.
"""
import math
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

SORTIE = "src/main/resources/assets/interregne/textures/misc/cercle_magique.png"
SUR = 4  # surechantillonnage
# Violet des bords, presque blanc au coeur des traits : lisible sur un ciel clair comme dans la nuit
BORD = np.array([112, 48, 255], float)
COEUR = np.array([240, 226, 255], float)


def toile(n):
    im = Image.new("L", (n * SUR, n * SUR), 0)
    return im, ImageDraw.Draw(im)


def cercle(d, n, r, e):
    c = n * SUR / 2
    r, e = r * SUR, e * SUR
    d.ellipse([c - r - e / 2, c - r - e / 2, c + r + e / 2, c + r + e / 2], outline=255, width=max(1, round(e)))


def trait(d, n, pts, e):
    c = n * SUR / 2
    pts = [(c + x * SUR, c + y * SUR) for x, y in pts]
    d.line(pts, fill=255, width=round(e * SUR), joint="curve")
    for x, y in pts:
        q = e * SUR / 2
        d.ellipse([x - q, y - q, x + q, y + q], fill=255)


def polaire(r, a):
    return r * math.cos(a), r * math.sin(a)


def colorer(traits, n, flou, force):
    """Traits nets au coeur clair, entoures d'un halo violet."""
    net = traits.resize((n, n), Image.LANCZOS)
    t = np.asarray(net, float) / 255
    halo = np.asarray(net.filter(ImageFilter.GaussianBlur(flou)), float) / 255
    halo = np.clip(halo * force, 0, 1) * 0.62
    alpha = 1 - (1 - t) * (1 - halo)
    part = (t ** 1.2)[..., None]
    rgb = BORD * (1 - part) + COEUR * part
    return np.dstack([rgb, alpha * 255])


def rune(hasard):
    """Une rune inventee : une hampe et deux ou trois traits, dans un carre de -1 a 1."""
    traits = [[(0, -1), (0, 1)]] if hasard.random() < 0.7 else [[(-0.55, -1), (-0.55, 1)], [(0.55, -1), (0.55, 1)]]
    for _ in range(hasard.choice([2, 2, 3])):
        y = hasard.choice([-1, -0.4, 0.1, 0.6])
        s = hasard.choice([-1, 1])
        forme = hasard.choice("abcd")
        if forme == "a":
            traits.append([(0, y), (0.7 * s, y + 0.5)])
        elif forme == "b":
            traits.append([(-0.6, y), (0.6, y)])
        elif forme == "c":
            traits.append([(0, y), (0.65 * s, y + 0.3), (0, y + 0.6)])
        else:
            traits.append([(-0.55, y + 0.5), (0, y), (0.55, y + 0.5)])
    return traits


def anneau_de_runes():
    n = 512
    im, d = toile(n)
    cercle(d, n, 232, 5)
    cercle(d, n, 222, 1.8)
    cercle(d, n, 184, 3)
    hasard = random.Random(2026)
    nb = 24
    for i in range(nb):
        a = 2 * math.pi * i / nb
        if i % 6 == 0:
            # Quatre losanges aux points cardinaux
            pts = [polaire(203 + dr, a + da) for dr, da in ((-16, 0), (0, 0.075), (16, 0), (0, -0.075), (-16, 0))]
            trait(d, n, pts, 3.4)
            x, y = polaire(203, a)
            trait(d, n, [(x, y), (x, y)], 7)
            continue
        ux, uy = polaire(1, a)
        for t in rune(hasard):
            pts = [((203 - 11.5 * y) * ux - 11 * x * uy, (203 - 11.5 * y) * uy + 11 * x * ux) for x, y in t]
            trait(d, n, pts, 3)
    for i in range(96):
        a = 2 * math.pi * (i + 0.5) / 96
        trait(d, n, [polaire(176, a), polaire(170 if i % 4 else 163, a)], 1.8)
    return colorer(im, n, 7, 1.7)


def etoile_couronne():
    n = 512
    im, d = toile(n)
    cercle(d, n, 234, 4)
    cercle(d, n, 96, 4)
    cercle(d, n, 86, 1.8)
    # Deux carres croises dans le cercle : huit pointes
    for k in range(2):
        pts = [polaire(232, math.pi / 4 * k + math.pi / 2 * i) for i in range(5)]
        trait(d, n, pts, 4)
    for i in range(8):
        a = math.pi / 4 * i
        x, y = polaire(150 if i % 2 else 164, a + math.pi / 8)
        for r, e in ((13, 3), (4, 5)):
            c = n * SUR / 2
            d.ellipse([c + (x - r) * SUR, c + (y - r) * SUR, c + (x + r) * SUR, c + (y + r) * SUR], outline=255, width=e * SUR)
        trait(d, n, [polaire(96, a), polaire(122, a)], 3)
    # La couronne au centre
    base, haut = 34, -38
    trait(d, n, [(-48, base), (-56, haut + 18), (-28, 2), (0, haut - 8), (28, 2), (56, haut + 18), (48, base), (-48, base)], 5)
    trait(d, n, [(-46, base + 13), (46, base + 13)], 4)
    for x, y in ((-56, haut + 8), (0, haut - 19), (56, haut + 8)):
        trait(d, n, [(x, y), (x, y)], 11)
    return colorer(im, n, 8, 1.7)


def cercle_gras():
    """Le meme cercle pour le voir de loin : peu de traits, epais."""
    n = 256
    im, d = toile(n)
    cercle(d, n, 108, 15)
    cercle(d, n, 66, 7)
    for k in range(2):
        trait(d, n, [polaire(100, math.pi / 4 * k + math.pi / 2 * i) for i in range(5)], 6)
    return colorer(im, n, 7, 1.6)


def radial(n):
    y, x = np.mgrid[0:n, 0:n]
    return np.hypot(x - (n - 1) / 2, y - (n - 1) / 2) / (n / 2)


def uni(alpha, clair):
    part = np.clip(clair, 0, 1)[..., None]
    return np.dstack([BORD * (1 - part) + COEUR * part, np.clip(alpha, 0, 1) * 255])


def lisse(t):
    t = np.clip(t, 0, 1)
    return t * t * (3 - 2 * t)


def halo():
    r = radial(256)
    return uni(0.55 * lisse(1 - r) ** 1.3, 0.35 * lisse(1 - r * 1.6))


def onde():
    r = radial(256)
    b = np.exp(-((r - 0.82) / 0.045) ** 2)
    return uni(0.9 * b + 0.35 * np.exp(-((r - 0.74) / 0.12) ** 2) * (r < 0.95), b * 0.8)


def etincelle():
    n = 128
    r = radial(n)
    y, x = np.mgrid[0:n, 0:n]
    x = np.abs(x - (n - 1) / 2) / (n / 2)
    y = np.abs(y - (n - 1) / 2) / (n / 2)
    croix = np.exp(-x / 0.05) * lisse(1 - y * 1.15) + np.exp(-y / 0.05) * lisse(1 - x * 1.15)
    a = np.exp(-(r / 0.2) ** 2) + 0.8 * croix + 0.35 * lisse(1 - r * 1.1) ** 2
    return uni(a, np.exp(-(r / 0.28) ** 2) + 0.6 * croix)


def fond():
    """Disque plein aux bords fondus : de jour, il assombrit le ciel derriere les traits. La couleur vient du rendu."""
    r = radial(256)
    return np.dstack([np.full((256, 256, 3), 255.0), 255 * lisse((1 - r) / 0.14)])


def voile():
    """Bas en bas de l'image : plein sur le bord du cercle, rien en haut."""
    h, l = 256, 128
    t = np.linspace(1, 0, h)[:, None] * np.ones((1, l))  # 1 en haut
    t = np.clip((t - 16 / h) / (1 - 32 / h), 0, 1)
    return uni(0.62 * (1 - t) ** 2.2, 0.75 * (1 - t) ** 8)


def colonne():
    h, l = 256, 128
    y = np.linspace(0, 1, h)[:, None]  # 0 en haut
    x = np.linspace(-1, 1, l)[None, :]
    travers = np.exp(-(x / 0.38) ** 2) * lisse((1 - np.abs(x)) * 4)
    haut = lisse(y / 0.75) ** 1.3 * lisse((1 - y) / 0.06)
    return uni(0.96 * travers * haut, 0.75 * np.exp(-(x / 0.16) ** 2) * haut)


def main():
    image = np.zeros((1024, 1024, 4), float)
    image[..., :3] = BORD  # le vide garde la couleur : pas de lisere sombre quand la carte graphique reduit l'image
    for x, y, piece in ((0, 0, anneau_de_runes()), (512, 0, etoile_couronne()), (0, 512, cercle_gras()), (256, 512, halo()),
                        (512, 512, onde()), (768, 512, etincelle()), (0, 768, voile()), (128, 768, colonne()),
                        (256, 768, fond())):
        h, l = piece.shape[:2]
        image[y:y + h, x:x + l] = piece
    Image.fromarray(np.clip(image + 0.5, 0, 255).astype(np.uint8), "RGBA").save(SORTIE, optimize=True)


if __name__ == "__main__":
    main()
