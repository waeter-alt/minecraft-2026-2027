# [claude-build] Les monstres du Donjon Suspendu pour Blockbench (demande de Luca, 2026-12-10 : « que ca colle avec la DA du donjon »).
# Ils remplacent le zombie et le squelette, avec le meme combat :
#   - la sentinelle de racines : un corps de racines tressees autour d'un coeur de pierre gravee qui luit d'ambre, une tete de souche
#     moussue, deux yeux d'ambre ;
#   - l'archer d'ecorce : une silhouette maigre d'ecorce seche, capuche de racines, arc de racine, deux yeux d'ambre.
# Memes matieres que le levier et la porte (atelier/scripts/donjon_3d.py). Ecrit atelier/modeles/donjon/{sentinelle_racines,archer_ecorce}.bbmodel
# et leurs textures d'entite. Ensuite : python atelier/scripts/bbmodel_vers_java.py <bbmodel> <java> --nom Sentinelle (ou Archer).
# Une fois retouches dans Blockbench, les .bbmodel sont la source : ne plus relancer ce script.
#   test-local/venv/Scripts/python.exe -I atelier/scripts/monstres_donjon1_3d.py
# Reperes Blockbench : y vers le haut, pieds en 0, l'avant vers -z ; une rotation x positive leve un bras vers l'avant.
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from donjon_3d import Modele, bbmodel  # noqa: E402

RACINE = Path(__file__).resolve().parents[2]
SORTIE = RACINE / "atelier/modeles/donjon"
TEXTURES = RACINE / "atelier/donjon/arene/src/main/resources/assets/donjon/textures/entity"
Z = (0, 0, 0)


def squelette_humain(m, epaule, hanche_x):
    m.os_("racine", None, (0, 0, 0))
    m.os_("corps", "racine", (0, 12, 0))
    m.os_("tete", "corps", (0, 24, 0))
    m.os_("bras_g", "corps", (-epaule, 22, 0))
    m.os_("bras_d", "corps", (epaule, 22, 0))
    m.os_("jambe_g", "racine", (-hanche_x, 12, 0))
    m.os_("jambe_d", "racine", (hanche_x, 12, 0))


def marche(amplitude):
    a, b = amplitude, amplitude * 0.8
    return {"jambe_g": {"rotation": [(0, (a, 0, 0)), (0.5, (-a, 0, 0)), (1.0, (a, 0, 0))]},
            "jambe_d": {"rotation": [(0, (-a, 0, 0)), (0.5, (a, 0, 0)), (1.0, (-a, 0, 0))]},
            "bras_g": {"rotation": [(0, (-b, 0, 0)), (0.5, (b, 0, 0)), (1.0, (-b, 0, 0))]},
            "bras_d": {"rotation": [(0, (b, 0, 0)), (0.5, (-b, 0, 0)), (1.0, (b, 0, 0))]},
            "corps": {"rotation": [(0, (0, 4, 0)), (0.5, (0, -4, 0)), (1.0, (0, 4, 0))]}}


# ------------------------------------------------------------------------------------------------ la sentinelle de racines
def sentinelle():
    m = Modele("sentinelle_racines", 128)
    squelette_humain(m, 5, 2)
    for cote, s in (("g", -1), ("d", 1)):
        x0, x1 = sorted((s * 0.25, s * 4))
        os = f"jambe_{cote}"
        m.cube(os, f"jambe_{cote}", "racine", (x0, 0, -2), (x1, 12, 2))
        m.cube(os, f"griffe_pied_{cote}", "racine", (x0 - 0.5, 0, -3.5), (x1 + 0.5, 2, -1.5))
        m.cube(os, f"radicelle_jambe_{cote}", "racine", (s * 2 - 0.5, 4, 1.5), (s * 2 + 0.5, 10, 2.5), ("x", 15))
    # le torse : racines tressees, le coeur de pierre gravee qui luit
    m.cube("corps", "torse", "racine", (-4, 12, -2.5), (4, 24, 2.5))
    m.cube("corps", "tresse_g", "racine", (-4.5, 13, -3), (-2, 23, -2), ("z", 12))
    m.cube("corps", "tresse_d", "racine", (2, 13, -3), (4.5, 23, -2), ("z", -12))
    m.cube("corps", "coeur", "pierre_gravee", (-2.5, 15, -3.5), (2.5, 20, -2.5))
    m.cube("corps", "lueur_coeur", "ambre", (-1, 16.5, -4), (1, 18.5, -3.5))
    m.cube("corps", "dos_moussu", "mousse", (-4, 16, 2.5), (4, 23, 3.5))
    m.cube("corps", "epaule_g", "mousse", (-6, 22, -3), (-3, 25, 3))
    m.cube("corps", "epaule_d", "mousse", (3, 22, -3), (6, 25, 3))
    for cote, s in (("g", -1), ("d", 1)):
        x0, x1 = sorted((s * 4, s * 7))
        os = f"bras_{cote}"
        m.cube(os, f"bras_{cote}", "racine", (x0, 10, -1.5), (x1, 23, 1.5))
        m.cube(os, f"noeud_bras_{cote}", "racine", (x0 - 0.5, 15, -2), (x1 + 0.5, 17, 2))
        m.cube(os, f"griffe_{cote}", "racine", (x0 - 0.5, 8, -2.5), (x1 + 0.5, 10, 1.5))
    # la tete de souche, moussue, deux yeux d'ambre
    m.cube("tete", "souche", "racine", (-4, 24, -4), (4, 31, 4))
    m.cube("tete", "mousse_tete", "mousse", (-4.5, 30, -4.5), (4.5, 32, 4.5))
    m.cube("tete", "machoire", "pierre", (-3, 24, -4.5), (3, 25.5, -4))
    m.cube("tete", "lueur_oeil_g", "ambre", (-3, 27, -4.5), (-1, 28.5, -4))
    m.cube("tete", "lueur_oeil_d", "ambre", (1, 27, -4.5), (3, 28.5, -4))
    m.cube("tete", "rameau", "racine", (2, 29, -1), (3, 32, 0), ("z", -20))
    anim = {
        "marcher": (1.0, "loop", marche(22)),
        "frapper": (0.5, "once", {
            "bras_g": {"rotation": [(0, Z), (0.15, (115, 0, 0)), (0.3, (35, 0, 0)), (0.5, Z)]},
            "bras_d": {"rotation": [(0, Z), (0.15, (115, 0, 0)), (0.3, (35, 0, 0)), (0.5, Z)]},
            "corps": {"rotation": [(0, Z), (0.15, (-6, 0, 0)), (0.3, (12, 0, 0)), (0.5, Z)]},
        }),
    }
    return m, anim


# ------------------------------------------------------------------------------------------------ l'archer d'ecorce
def archer():
    m = Modele("archer_ecorce", 128)
    squelette_humain(m, 4.5, 1.75)
    m.os_("arc", "bras_g", (-4.5, 11, -2.5))
    for cote, s in (("g", -1), ("d", 1)):
        x0, x1 = sorted((s * 0.5, s * 3))
        m.cube(f"jambe_{cote}", f"jambe_{cote}", "racine", (x0, 0, -1.25), (x1, 12, 1.25))
        m.cube(f"jambe_{cote}", f"ecorce_jambe_{cote}", "racine", (x0 - 0.25, 5, -1.5), (x1 + 0.25, 7, 1.5))
    m.cube("corps", "torse", "racine", (-3.5, 12, -1.5), (3.5, 24, 1.5))
    m.cube("corps", "cotes", "pierre", (-3, 16, -2), (3, 21, -1.5))
    m.cube("corps", "ceinture", "mousse", (-3.75, 12, -1.75), (3.75, 14, 1.75))
    m.cube("corps", "cape", "racine", (-4, 13, 1.5), (4, 24, 2.5))
    m.cube("corps", "carquois", "racine", (1, 16, 2.5), (3, 25, 4.5), ("z", -15))
    for cote, s in (("g", -1), ("d", 1)):
        x0, x1 = sorted((s * 3.5, s * 5.5))
        m.cube(f"bras_{cote}", f"bras_{cote}", "racine", (x0, 11, -1), (x1, 24, 1))
        m.cube(f"bras_{cote}", f"poignet_{cote}", "mousse", (x0 - 0.25, 12, -1.25), (x1 + 0.25, 13.5, 1.25))
    # la tete et sa capuche de racines
    m.cube("tete", "crane", "racine", (-3, 24, -3), (3, 30, 3))
    m.cube("tete", "capuche_haut", "racine", (-3.5, 30, -3.5), (3.5, 31.5, 3.5))
    m.cube("tete", "capuche_dos", "racine", (-3.5, 25, 3), (3.5, 30, 4))
    m.cube("tete", "capuche_g", "racine", (-4, 25, -3.5), (-3, 30.5, 3.5))
    m.cube("tete", "capuche_d", "racine", (3, 25, -3.5), (4, 30.5, 3.5))
    m.cube("tete", "lueur_oeil_g", "ambre", (-2.5, 27, -3.5), (-0.5, 28, -3))
    m.cube("tete", "lueur_oeil_d", "ambre", (0.5, 27, -3.5), (2.5, 28, -3))
    # l'arc de racine, tenu dans la main gauche, la corde vers l'archer
    m.cube("arc", "arc_poignee", "racine", (-5, 9.5, -3), (-4, 12.5, -2))
    m.cube("arc", "arc_haut", "racine", (-5, 12.5, -3.5), (-4, 18.5, -2.5), ("x", -18))
    m.cube("arc", "arc_bas", "racine", (-5, 3.5, -3.5), (-4, 9.5, -2.5), ("x", 18))
    m.cube("arc", "lueur_arc", "ambre", (-5.25, 10.5, -3.25), (-3.75, 11.5, -1.75))
    m.cube("arc", "corde", "fer", (-4.75, 4.5, -1.5), (-4.25, 17.5, -1))
    anim = {
        "marcher": (1.0, "loop", marche(18)),
        "tirer": (1.0, "hold", {
            "bras_g": {"rotation": [(0, Z), (0.25, (90, -10, 0)), (1.0, (90, -10, 0))]},
            "bras_d": {"rotation": [(0, Z), (0.25, (90, 25, 0)), (0.8, (85, 40, 0)), (1.0, (85, 40, 0))]},
            "corps": {"rotation": [(0, Z), (0.25, (0, -10, 0)), (1.0, (0, -10, 0))]},
        }),
    }
    return m, anim


def main():
    SORTIE.mkdir(parents=True, exist_ok=True)
    for fabrique in (sentinelle, archer):
        m, anim = fabrique()
        places = m.ranger()
        tex = m.texture(places)
        tex.save(TEXTURES / f"{m.nom}.png")
        (SORTIE / f"{m.nom}.bbmodel").write_text(json.dumps(bbmodel(m, places, tex, anim), indent=1) + "\n", encoding="utf-8")
        print(f"{m.nom} ecrit")


if __name__ == "__main__":
    main()
