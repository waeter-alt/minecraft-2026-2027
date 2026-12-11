# [claude-build] Cle verte et porte verte du Donjon Suspendu (4e porte, salle des vagues ; demande de Luca, 2026-12-11) : les textures de la
# cle bleue et de la porte bleue, dont le bleu est tourne vers le vert (le reste, pierre et metal, ne change pas), et les modeles de la cle
# bleue recopies pour la verte. Le relancer reecrit les memes fichiers.
import colorsys
import json
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[1] / "donjon/arene/src/main/resources/assets/donjon"
IMAGES = (("textures/item/cle_bleue.png", "textures/item/cle_verte.png"),
          ("textures/item/cle_bleue_modele.png", "textures/item/cle_verte_modele.png"),
          ("textures/entity/porte_donjon_bleue.png", "textures/entity/porte_donjon_verte.png"))
MODELES = ("cle_bleue", "cle_bleue_icone", "cle_bleue_main")


def vers_vert(r, g, b):
    h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
    if s > 0.15 and 0.45 < h < 0.75:                          # bleus et cyans -> verts
        h = h - 0.25
    return tuple(round(c * 255) for c in colorsys.hsv_to_rgb(h, s, v))


def main():
    for source, cible in IMAGES:
        img = Image.open(ASSETS / source).convert("RGBA")
        px = img.load()
        for y in range(img.height):
            for x in range(img.width):
                r, g, b, a = px[x, y]
                if a:
                    px[x, y] = (*vers_vert(r, g, b), a)
        img.save(ASSETS / cible)
    for nom in MODELES:
        texte = (ASSETS / f"models/item/{nom}.json").read_text(encoding="utf-8")
        (ASSETS / f"models/item/{nom.replace('bleue', 'verte')}.json").write_text(texte.replace("cle_bleue", "cle_verte"), encoding="utf-8")
    for langue, nom in (("fr_fr", "Clé verte"), ("en_us", "Green Key")):
        chemin = ASSETS / f"lang/{langue}.json"
        lang = json.loads(chemin.read_text(encoding="utf-8"))
        if "item.donjon.cle_verte" not in lang:
            texte = chemin.read_text(encoding="utf-8")
            ancre = '  "item.donjon.cle_bleue":'
            texte = texte.replace(ancre, f'  "item.donjon.cle_verte": "{nom}",\n{ancre}', 1)
            chemin.write_text(texte, encoding="utf-8")
    print("cle et porte vertes ecrites")


if __name__ == "__main__":
    main()
