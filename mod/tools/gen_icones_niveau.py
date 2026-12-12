#!/usr/bin/env python3
"""Icones 9x9 de la montee de niveau, recopiees des SVG de mod/docs/maquette-montee-niveau.html.
Ecrit textures/gui/rpg/etoile_point.png et arbre_9.png. Usage : python mod/tools/gen_icones_niveau.py"""
from pathlib import Path
from PIL import Image

DEST = Path(__file__).resolve().parent.parent / "src/main/resources/assets/interregne/textures/gui/rpg"

ETOILE = [(4, 0, 1, 9, "#ffe38a"), (0, 4, 9, 1, "#ffe38a"), (3, 2, 3, 5, "#f4c24a"), (2, 3, 5, 3, "#f4c24a"),
          (4, 3, 1, 3, "#fff8d6"), (3, 4, 3, 1, "#fff8d6")]
ARBRE = [(4, 5, 1, 4, "#7a4b2a"), (3, 8, 3, 1, "#5a3320"), (2, 1, 5, 4, "#3f8f2f"), (1, 2, 7, 2, "#3f8f2f"),
         (3, 0, 3, 1, "#57b843"), (2, 2, 2, 1, "#7fd65f"), (5, 3, 1, 1, "#f4c24a")]


def ecrire(nom, rects):
    img = Image.new("RGBA", (9, 9), (0, 0, 0, 0))
    for x, y, w, h, c in rects:
        for i in range(x, x + w):
            for j in range(y, y + h):
                img.putpixel((i, j), Image.new("RGB", (1, 1), c).getpixel((0, 0)) + (255,))
    DEST.mkdir(parents=True, exist_ok=True)
    img.save(DEST / nom)
    print("ecrit", DEST / nom)


if __name__ == "__main__":
    ecrire("etoile_point.png", ETOILE)
    ecrire("arbre_9.png", ARBRE)
