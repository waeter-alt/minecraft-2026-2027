# [claude-build] La cloche de racine du Donjon Suspendu, pour Blockbench : une cloche de fer sombre pendue a une arche de racines,
# sur le socle de pierre gravee du levier de racine ; son battant d'ambre s'allume quand on la sonne. Elle ramene devant les trois
# portes (c'est le datapack qui agit, comme les cloches de rappel de la Tour des Souffles).
# Ecrit atelier/modeles/donjon/cloche_racine.bbmodel, sa texture d'entite, son icone et ses fichiers de bloc. Ensuite :
#   python atelier/scripts/bbmodel_vers_java.py atelier/modeles/donjon/cloche_racine.bbmodel <java> --nom Cloche
# Une fois retouche dans Blockbench, le .bbmodel est la source : ne plus relancer ce script.
#   test-local/venv/Scripts/python.exe -I atelier/scripts/cloche_racine_3d.py
import json
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import donjon_3d  # noqa: E402
from donjon_3d import AMBRE, BOIS, FER, MOUSSE, PIERRE, Modele, bbmodel  # noqa: E402

RACINE = Path(__file__).resolve().parents[2]
SORTIE = RACINE / "atelier/modeles/donjon"
ASSETS = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon"
DATA = RACINE / "atelier/donjon/arene/src/main/resources/data/donjon"
NOM = "cloche_racine"

_peintre_base = donjon_3d.peintre


def peintre(matiere, gemme=None):
    """Les matieres du levier, plus le fer de la cloche : sombre, avec une bande de runes d'ambre gravee."""
    if matiere == "fer_cloche":
        def fer_cloche(x, y, l, h, a, g=None):
            if h >= 4 and y == h // 2 and x % 3 != 2:
                return AMBRE[1]                                                # bande de runes
            if y == 0:
                return FER[2]                                                  # arete eclairee
            return FER[a.choice((1, 0, 0))]
        return fer_cloche
    return _peintre_base(matiere, gemme)


donjon_3d.peintre = peintre


def cloche():
    m = Modele(NOM, 128)
    m.os_("racine", None, (0, 0, 0))
    m.os_("socle", "racine", (0, 0, 0))
    m.os_("cloche", "socle", (0, 21, 0))
    m.os_("battant", "cloche", (0, 16, 0))
    # le socle du levier de racine, plus bas
    m.cube("socle", "base", "pierre", (-7, 0, -6), (7, 3, 6))
    m.cube("socle", "dalle", "pierre_gravee", (-4, 3, -4), (4, 5, 4))
    m.cube("socle", "mousse", "mousse", (-6, 3, 2), (-2, 4, 6))
    for k, (de, a) in enumerate((((-9, 0, -2), (-6, 2, 2)), ((6, 0, -3), (9, 2, 1)), ((-1, 0, 6), (3, 2, 9)))):
        m.cube("socle", f"racine_sol{k}", "racine", de, a)                   # racines qui agrippent le sol
    # l'arche : deux racines montent des coins du socle et se nouent au-dessus de la cloche
    m.cube("socle", "montant_g", "racine", (-7, 3, -1.5), (-4, 19, 1.5))
    m.cube("socle", "montant_d", "racine", (4, 3, -1.5), (7, 19, 1.5))
    m.cube("socle", "noeud_g", "racine", (-7.5, 9, -2), (-3.5, 11, 2))
    m.cube("socle", "noeud_d", "racine", (3.5, 14, -2), (7.5, 16, 2))
    m.cube("socle", "linteau", "racine", (-6, 19, -2), (6, 23, 2))
    m.cube("socle", "crosse_g", "racine", (-9, 18, -1), (-5, 21, 1), ("z", 30))
    m.cube("socle", "crosse_d", "racine", (5, 18, -1), (9, 21, 1), ("z", -30))
    m.cube("socle", "radicelle_g", "racine", (-4, 16, -0.5), (-3, 19, 0.5))
    m.cube("socle", "radicelle_d", "racine", (3, 17, -0.5), (4, 19, 0.5))
    # la cloche, pendue au linteau ; elle se balance d'avant en arriere, entre les deux montants
    m.cube("cloche", "anneau", "fer", (-1, 19, -0.5), (1, 21, 0.5))
    m.cube("cloche", "calotte", "fer", (-2, 17, -2), (2, 19, 2))
    m.cube("cloche", "robe", "fer_cloche", (-3, 12, -3), (3, 17, 3))
    m.cube("cloche", "levre", "fer", (-3.5, 10.5, -3.5), (3.5, 12, 3.5))
    # le battant d'ambre, qui depasse sous la levre
    m.cube("battant", "tige_battant", "fer_sombre", (-0.5, 10, -0.5), (0.5, 16, 0.5))
    m.cube("battant", "lueur_battant", "ambre", (-1, 8, -1), (1, 10, 1))
    Z = (0, 0, 0)
    anim = {
        "sonner": (1.6, "hold", {
            "cloche": {"rotation": [(0, Z), (0.15, (28, 0, 0)), (0.45, (-22, 0, 0)), (0.75, (15, 0, 0)), (1.05, (-8, 0, 0)),
                                    (1.35, (3, 0, 0)), (1.6, Z)]},
            "battant": {"rotation": [(0, Z), (0.15, (-18, 0, 0)), (0.45, (16, 0, 0)), (0.75, (-10, 0, 0)), (1.05, (5, 0, 0)),
                                     (1.6, Z)]},
        }),
    }
    return m, anim


ICONE = [
    "................",
    "....rrrrrrrr....",
    "...rRrrRRrrRr...",
    "...r...ff...r...",
    "...r..FffF..r...",
    "...R.FfaafF.R...",
    "...r.FffffF.r...",
    "...r.fFffFf.r...",
    "...rFffffffFr...",
    "...rFFFFFFFFr...",
    "...r...AA...r...",
    "...R...aa...R...",
    "..pPSSSSSSSSPp..",
    ".rSPSSPSSSPSSSr.",
    "rr.SSSSSSSSSS.rr",
    "................",
]


def icone():
    pal = {"a": AMBRE[1], "A": AMBRE[2], "r": BOIS[1], "R": BOIS[2], "S": PIERRE[1], "P": PIERRE[3], "p": MOUSSE[1],
           "f": FER[0], "F": FER[2]}
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    q = img.load()
    for y, ligne in enumerate(ICONE):
        assert len(ligne) == 16, y
        for x, c in enumerate(ligne):
            if c != ".":
                q[x, y] = pal[c] + (255,)
    return img


def ecrire(chemin, donnees):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(json.dumps(donnees, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def etats():
    """Comme un bouton : face x facing x powered, tous dessines par le code (modele de bloc vide, sauf la particule)."""
    v = {}
    for face in ("floor", "wall", "ceiling"):
        for facing in ("north", "east", "south", "west"):
            for powered in ("false", "true"):
                v[f"face={face},facing={facing},powered={powered}"] = {"model": f"donjon:block/{NOM}"}
    return {"variants": v}


def main():
    m, anim = cloche()
    places = m.ranger()
    tex = m.texture(places)
    tex.save(ASSETS / f"textures/entity/{NOM}.png")
    (SORTIE / f"{NOM}.bbmodel").write_text(json.dumps(bbmodel(m, places, tex, anim), indent=1) + "\n", encoding="utf-8")
    icone().save(ASSETS / f"textures/item/{NOM}.png")
    ecrire(ASSETS / f"models/block/{NOM}.json", {"textures": {"particle": "donjon:block/levier_socle"}})
    ecrire(ASSETS / f"models/item/{NOM}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"donjon:item/{NOM}"}})
    ecrire(ASSETS / f"blockstates/{NOM}.json", etats())
    ecrire(DATA / f"loot_table/blocks/{NOM}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": f"donjon:{NOM}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    print(f"{NOM} ecrit")


if __name__ == "__main__":
    main()
