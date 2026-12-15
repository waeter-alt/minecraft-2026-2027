"""Skins de test du géant (pantin de capture, /arene dev geant ... skin=test-large|test-fin).

Chaque partie du skin 64x64 (tête, torse, bras, jambes) a sa teinte, chaque face sa nuance (avant claire, arrière
sombre, côtés, dessus, dessous), un pixel noir dans le coin haut-gauche de chaque face (une face retournée ou en miroir
se voit) et un dégradé du haut vers le bas sur les bras et les jambes (une rangée mal lue se voit). La surcouche
(chapeau, veste, manches, pantalon) est un cadre d'un pixel d'une couleur vive propre à la partie, le centre vide : sur
le modèle on doit voir le cadre ET la couleur de la couche de base dedans.

Deux versions : bras larges (4 px) et bras fins (3 px, comme Alex et les skins « slim » par défaut).

  python -I -X utf8 mod/tools/skins_test_geant.py
"""
import colorsys
import os
import sys

from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "interregne",
                   "textures", "entity", "geant")

# (nom, u, v, largeur, hauteur, profondeur, teinte, u surcouche, v surcouche, teinte de la surcouche)
PARTS = [
    ("tete", 0, 0, 8, 8, 8, 0.08, 32, 0, 0.58),
    ("torse", 16, 16, 8, 12, 4, 0.33, 16, 32, 0.92),
    ("bras_droit", 40, 16, 4, 12, 4, 0.0, 40, 32, 0.5),
    ("bras_gauche", 32, 48, 4, 12, 4, 0.66, 48, 48, 0.15),
    ("jambe_droite", 0, 16, 4, 12, 4, 0.75, 0, 32, 0.25),
    ("jambe_gauche", 16, 48, 4, 12, 4, 0.47, 0, 48, 0.83),
]

# Nuance de chaque face : (saturation, luminosité)
SHADES = {
    "avant": (0.55, 0.85),
    "arriere": (0.9, 0.35),
    "droite": (0.95, 0.6),
    "gauche": (0.35, 0.6),
    "dessus": (0.25, 0.95),
    "dessous": (0.7, 0.2),
}


def faces(u, v, w, h, d):
    """Les six faces d'une boîte au gabarit du skin : nom -> (x, y, largeur, hauteur)."""
    return {
        "dessus": (u + d, v, w, d),
        "dessous": (u + d + w, v, w, d),
        "droite": (u, v + d, d, h),
        "avant": (u + d, v + d, w, h),
        "gauche": (u + d + w, v + d, d, h),
        "arriere": (u + d + w + d, v + d, w, h),
    }


def rgb(hue, sat, light):
    r, g, b = colorsys.hsv_to_rgb(hue % 1.0, sat, light)
    return int(r * 255), int(g * 255), int(b * 255), 255


def skin(slim):
    image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = image.load()
    for name, u, v, w, h, d, hue, ou, ov, ohue in PARTS:
        if slim and name.startswith("bras"):
            w = 3
        limb = name.startswith(("bras", "jambe"))
        for face, (x0, y0, fw, fh) in faces(u, v, w, h, d).items():
            sat, light = SHADES[face]
            for y in range(fh):
                # Bras et jambes : plus sombre vers le bas sur les faces de côté, avant et arrière
                shade = light * (1 - 0.45 * y / max(1, fh - 1)) if limb and face not in ("dessus", "dessous") else light
                for x in range(fw):
                    px[x0 + x, y0 + y] = rgb(hue, sat, max(0.08, shade))
            px[x0, y0] = (0, 0, 0, 255)
        frame = rgb(ohue, 1.0, 1.0)
        for face, (x0, y0, fw, fh) in faces(ou, ov, w, h, d).items():
            for y in range(fh):
                for x in range(fw):
                    if x in (0, fw - 1) or y in (0, fh - 1):
                        px[x0 + x, y0 + y] = frame
    return image


def main():
    os.makedirs(OUT, exist_ok=True)
    for slim, file in ((False, "skin_test_large.png"), (True, "skin_test_fin.png")):
        path = os.path.normpath(os.path.join(OUT, file))
        skin(slim).save(path)
        print("écrit", path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
