# [claude-build] Jeune rodeur (meute du Rodeur des Racines, vagues du sous-sol 1 du Donjon Suspendu, demande de Luca 2026-12-11) :
# meme modele que le Rodeur (atelier/modeles/rodeur/rodeur.bbmodel), rendu plus petit en jeu, avec sa propre texture : ecorce plus
# claire et plus jeune, mousse plus verte, yeux vert pale au lieu d'ambre, pour qu'on reconnaisse le chef au premier coup d'oeil.
# Ecrit textures/entity/jeune_rodeur.png et atelier/modeles/donjon/jeune_rodeur.bbmodel (copie du Rodeur avec cette texture).
# Une fois retouche par Luca dans Blockbench, le .bbmodel est la source : ne plus relancer ce script.
import base64
import colorsys
import io
import json
from pathlib import Path

from PIL import Image

RACINE = Path(__file__).resolve().parents[2]
SOURCE = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/textures/entity/golem.png"
TEXTURE = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/textures/entity/jeune_rodeur.png"
MODELE_RODEUR = RACINE / "atelier/modeles/rodeur/rodeur.bbmodel"
MODELE = RACINE / "atelier/modeles/donjon/jeune_rodeur.bbmodel"


def recolorer(r, g, b):
    h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
    if s > 0.55 and v > 0.6 and 0.02 < h < 0.17:            # ambre et orange vifs (yeux, braises) -> vert pale lumineux
        h, s, v = 0.30, 0.45, min(1.0, v * 1.1)
    elif 0.17 <= h < 0.45:                                   # mousse : plus verte et plus vive
        h, s, v = min(0.36, h + 0.04), min(1.0, s * 1.15), min(1.0, v * 1.15)
    else:                                                    # ecorce : plus claire, moins saturee (bois jeune)
        s, v = s * 0.75, min(1.0, v * 1.3 + 0.04)
    return tuple(round(c * 255) for c in colorsys.hsv_to_rgb(h, s, v))


def main():
    img = Image.open(SOURCE).convert("RGBA")
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a:
                px[x, y] = (*recolorer(r, g, b), a)
    img.save(TEXTURE)
    modele = json.loads(MODELE_RODEUR.read_text(encoding="utf-8"))
    tampon = io.BytesIO()
    img.save(tampon, format="PNG")
    for t in modele["textures"]:
        t["name"] = "jeune_rodeur.png"
        t["source"] = "data:image/png;base64," + base64.b64encode(tampon.getvalue()).decode()
        t["relative_path"] = t["path"] = ""
    modele["name"] = "jeune_rodeur"
    MODELE.write_text(json.dumps(modele, ensure_ascii=False), encoding="utf-8")
    print(TEXTURE, MODELE)


if __name__ == "__main__":
    main()
