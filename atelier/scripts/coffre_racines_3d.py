# [claude-build] Le coffre des racines du Donjon Suspendu, pour Blockbench (demande de Luca, 2026-12-16 : des coffres dans la DA de chaque
# donjon). Une caisse de planches de vieux bois sombre cerclee de fer, posee sur un socle de pierre que des racines agrippent ; le
# couvercle bombe d'ecorce porte de la mousse, et son moraillon de fer tient un cristal d'ambre qui luit, comme le levier et la cloche.
# Couvercle ouvert : on voit le fond, et une lueur d'ambre au fond du coffre. Charniere a l'arriere (animations ouvrir / fermer).
# Ecrit atelier/modeles/donjon/coffre_racines.bbmodel, sa texture d'entite, son icone et ses fichiers de bloc. Ensuite :
#   python atelier/scripts/bbmodel_vers_java.py atelier/modeles/donjon/coffre_racines.bbmodel atelier/donjon/arene/src/main/java/fr/atelier/grappin --nom CoffreRacines
# Une fois retouche dans Blockbench, le .bbmodel est la source : ne plus relancer ce script.
#   test-local/venv/Scripts/python.exe -I atelier/scripts/coffre_racines_3d.py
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
NOM = "coffre_racines"

PLANCHE = [(40, 26, 16), (58, 38, 22), (74, 50, 30), (92, 64, 38)]
_peintre_base = donjon_3d.peintre


def peintre(matiere, gemme=None):
    """Les matieres du levier, plus les planches du coffre (fil horizontal, joints sombres tous les 4 texels, quelques noeuds) et
    l'interieur, dans l'ombre."""
    if matiere == "planche":
        def planche(x, y, l, h, a, g=None):
            if h > 3 and y % 4 == 3:
                return PLANCHE[0]                                              # joint entre deux planches
            if a.random() < 0.04:
                return PLANCHE[0]                                              # noeud du bois
            return PLANCHE[1] if (x + 3 * (y // 4)) % 7 == 0 else PLANCHE[a.choice((2, 2, 1, 3))]
        return planche
    if matiere == "interieur":
        def interieur(x, y, l, h, a, g=None):
            return (24, 16, 10) if a.random() < 0.85 else PLANCHE[0]
        return interieur
    if matiere == "ecorce":
        def ecorce(x, y, l, h, a, g=None):
            if x % 4 == 0 or (x + y) % 9 == 0:
                return BOIS[0]                                                 # crevasses de l'ecorce
            return BOIS[a.choice((1, 1, 2, 3))]
        return ecorce
    return _peintre_base(matiere, gemme)


donjon_3d.peintre = peintre


def coffre():
    m = Modele(NOM, 128)
    m.os_("racine", None, (0, 0, 0))
    m.os_("caisse", "racine", (0, 0, 0))
    m.os_("couvercle", "caisse", (0, 10, -7))                                  # charniere : arete arriere du haut de la caisse
    # le socle de pierre et les racines qui l'agrippent
    m.cube("caisse", "socle", "pierre", (-7.5, 0, -7.5), (7.5, 1.5, 7.5))
    for k, (de, a, rot) in enumerate((((-8.5, 0, -6), (-6.5, 1.5, -2), None), ((6.5, 0, 2), (8.5, 1.5, 6), None),
                                      ((-3, 0, 6.5), (1, 1.5, 8.5), None), ((3, 0, -8.5), (6, 1.5, -6.5), None))):
        m.cube("caisse", f"racine_sol{k}", "racine", de, a, rot)
    m.cube("caisse", "racine_flanc_g", "racine", (-8, 1.5, -1), (-7, 8.5, 1), ("z", -12))   # une racine grimpe sur chaque flanc
    m.cube("caisse", "racine_flanc_d", "racine", (7, 1.5, 2), (8, 7, 4), ("z", 15))
    # la caisse : quatre parois et un fond, pour voir l'interieur couvercle ouvert
    m.cube("caisse", "avant", "planche", (-7, 1.5, 6), (7, 10, 7))
    m.cube("caisse", "arriere", "planche", (-7, 1.5, -7), (7, 10, -6))
    m.cube("caisse", "flanc_g", "planche", (-7, 1.5, -6), (-6, 10, 6))
    m.cube("caisse", "flanc_d", "planche", (6, 1.5, -6), (7, 10, 6))
    m.cube("caisse", "fond", "interieur", (-6, 1.5, -6), (6, 2.5, 6))
    m.cube("caisse", "lueur_tresor", "ambre", (-3, 2.5, -3), (2, 3.5, 1))       # l'ambre au fond du coffre
    # les cerclages de fer, aux quatre coins
    for k, (x, z) in enumerate(((-7, -7), (6, -7), (-7, 6), (6, 6))):
        m.cube("caisse", f"coin{k}", "fer", (x - 0.25, 1.5, z - 0.25), (x + 1.25, 10, z + 1.25))
    m.cube("caisse", "gache", "fer_sombre", (-1.5, 7, 7), (1.5, 8.5, 7.5))      # la gache ou s'accroche le moraillon
    # le couvercle bombe : planches, ecorce dessus, mousse, bande de fer et moraillon au cristal d'ambre
    m.cube("couvercle", "couvercle", "planche", (-7, 10, -7), (7, 13, 7))
    m.cube("couvercle", "bosse", "ecorce", (-6.5, 13, -6), (6.5, 14.5, 6))
    m.cube("couvercle", "faite", "ecorce", (-5.5, 14.5, -4.5), (5.5, 15, 4.5))
    m.cube("couvercle", "mousse0", "mousse", (-6, 14.5, -5.5), (-2, 15, -1.5))
    m.cube("couvercle", "mousse1", "mousse", (2, 15, 1), (5, 15.5, 4))
    m.cube("couvercle", "bande", "fer", (-7.5, 10, 6.5), (7.5, 11, 7.5))
    m.cube("couvercle", "bande_g", "fer", (-7.5, 10, -7.5), (-6.5, 13.5, 7.5))
    m.cube("couvercle", "bande_d", "fer", (6.5, 10, -7.5), (7.5, 13.5, 7.5))
    m.cube("couvercle", "moraillon", "fer", (-1.5, 8, 7.5), (1.5, 12, 8.5))
    m.cube("couvercle", "lueur_serrure", "ambre", (-1, 9.5, 8.5), (1, 11.5, 9))
    Z = (0, 0, 0)
    anim = {
        "ouvrir": (0.5, "hold", {"couvercle": {"rotation": [(0, Z), (0.28, (-104, 0, 0)), (0.4, (-92, 0, 0)), (0.5, (-96, 0, 0))]}}),
        "fermer": (0.5, "hold", {"couvercle": {"rotation": [(0, (-96, 0, 0)), (0.3, (3, 0, 0)), (0.4, (-2, 0, 0)), (0.5, Z)]}}),
    }
    return m, anim


ICONE = [
    "................",
    "................",
    "...eeeeeeeeee...",
    "..ePPePPePPePe..",
    "..FPPPPPPPPPPF..",
    "..FFFFFaaFFFFF..",
    "..FpppppAApppF..",
    "..FPPPPPffPPPF..",
    "..FpppppppppppF.",
    "..FPPPPPPPPPPF..",
    "..FpppppppppppF.",
    "..FPPPPPPPPPPF..",
    ".rSSSSSSSSSSSSr.",
    "rr.SSSSSSSSSS.rr",
    "................",
    "................",
]


def icone():
    pal = {"a": AMBRE[1], "A": AMBRE[2], "P": PLANCHE[2], "p": PLANCHE[1], "e": BOIS[1], "r": BOIS[2], "S": PIERRE[2],
           "f": FER[0], "F": FER[2], "m": MOUSSE[1]}
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    q = img.load()
    for y, ligne in enumerate(ICONE):
        assert len(ligne) == 16, y
        for x, c in enumerate(ligne):
            if c != ".":
                q[x, y] = pal[c] + (255,)
    return img


def particules():
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), (PLANCHE[0] if y % 4 == 3 else PLANCHE[2 if (x + y) % 5 else 1]) + (255,))
    return img


def ecrire(chemin, donnees):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(json.dumps(donnees, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def main():
    m, anim = coffre()
    places = m.ranger()
    tex = m.texture(places)
    tex.save(ASSETS / f"textures/entity/{NOM}.png")
    (SORTIE / f"{NOM}.bbmodel").write_text(json.dumps(bbmodel(m, places, tex, anim), indent=1) + "\n", encoding="utf-8")
    icone().save(ASSETS / f"textures/item/{NOM}.png")
    particules().save(ASSETS / f"textures/block/{NOM}.png")
    ecrire(ASSETS / f"models/block/{NOM}.json", {"textures": {"particle": f"donjon:block/{NOM}"}})
    ecrire(ASSETS / f"models/item/{NOM}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"donjon:item/{NOM}"}})
    ecrire(ASSETS / f"blockstates/{NOM}.json",
           {"variants": {f"facing={f},open={o}": {"model": f"donjon:block/{NOM}"} for f in ("north", "east", "south", "west") for o in ("false", "true")}})
    ecrire(DATA / f"loot_table/blocks/{NOM}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": f"donjon:{NOM}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    print(f"{NOM} ecrit")


if __name__ == "__main__":
    main()
