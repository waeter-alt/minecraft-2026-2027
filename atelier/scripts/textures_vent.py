# [claude-build]
"""
textures_vent.py - les images des particules des courants d'air (mod donjon) : quatre filets de vent (8 x 64, un trait blanc fin, un peu
ondule, qui s'efface sur ses bords et a ses deux bouts) et trois grains de poussiere (4 x 4 : gris, beige, brindille).
  python atelier/scripts/textures_vent.py        reecrit assets/donjon/textures/particle/ et assets/donjon/particles/
Ce sont des images, pas des modeles : Blockbench n'y sert pas. La couleur se regle aussi dans FiletVent (blanc bleute).
"""
import json
import math
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "donjon" / "arene" / "src" / "main" / "resources" / "assets" / "donjon"
L, H = 8, 64


def filet(k):
    """Un trait vertical : opaque au milieu, nul sur les deux colonnes du bord et aux deux bouts ; chaque variante ondule autrement."""
    image = Image.new("RGBA", (L, H), (0, 0, 0, 0))
    for y in range(1, H - 1):
        t = y / (H - 1)
        bouts = math.sin(math.pi * t) ** 0.8                                  # s'efface aux deux bouts
        centre = 3.5 + 1.1 * math.sin(2 * math.pi * (t * (0.8 + 0.3 * k) + 0.25 * k))
        for x in range(1, L - 1):
            d = abs(x - centre)
            a = max(0.0, 1 - d / 1.6) * bouts
            if a > 0:
                image.putpixel((x, y), (255, 255, 255, round(255 * a)))
    return image


def grain(couleur, forme):
    image = Image.new("RGBA", (4, 4), (0, 0, 0, 0))
    for x, y in forme:
        image.putpixel((x, y), couleur)
    return image


def main():
    dossier = ASSETS / "textures" / "particle"
    dossier.mkdir(parents=True, exist_ok=True)
    filets = [f"filet_vent_{k}" for k in range(4)]
    for k, nom in enumerate(filets):
        filet(k).save(dossier / f"{nom}.png")
    grains = {
        "poussiere_vent_0": grain((200, 200, 195, 230), [(1, 1), (2, 1), (1, 2), (2, 2)]),
        "poussiere_vent_1": grain((214, 190, 150, 230), [(1, 1), (2, 2), (2, 1)]),
        "poussiere_vent_2": grain((120, 92, 60, 240), [(0, 3), (1, 2), (2, 1), (3, 0)]),     # une brindille, en biais
    }
    for nom, image in grains.items():
        image.save(dossier / f"{nom}.png")
    particules = ASSETS / "particles"
    particules.mkdir(exist_ok=True)
    for nom, textures in (("filet_vent", filets), ("poussiere_vent", list(grains))):
        (particules / f"{nom}.json").write_text(json.dumps({"textures": [f"donjon:{t}" for t in textures]}, indent=2) + "\n", encoding="utf-8")
    print(f"{len(filets)} filets, {len(grains)} grains -> {dossier}")


if __name__ == "__main__":
    main()
