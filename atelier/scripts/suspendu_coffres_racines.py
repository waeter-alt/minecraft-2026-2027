# [claude-build] Donjon Suspendu : le coffre des racines (donjon:coffre_racines, modele atelier/modeles/donjon/coffre_racines.bbmodel) remplace le
# coffre de Minecraft partout dans le donjon (demande de Luca, 2026-12-16 : des coffres dans la DA de chaque donjon).
#  - Les coffres poses par les fonctions (cles, grappin) sont poses en coffre des racines, et les tests « if block ... minecraft:chest » suivent.
#  - Les coffres deja dans le monde (butin des tunnels poses par les structures, coffres vides) deviennent des coffres des racines la premiere fois
#    que leur chunk est charge, avec leur contenu (Items) ou leur butin pas encore tire (LootTable), et dans le meme sens.
# Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_coffres_racines.py "<monde>/datapacks/atelier"
import json
import re
import sys
from pathlib import Path

COFFRE = "donjon:coffre_racines"
# Les coffres releves dans le monde de Luca (2026-12-16) : x, y, z, sens.
COFFRES_DU_MONDE = [(-45, -25, -40, "south"), (-40, -27, -15, "south"), (-32, -24, -46, "south"), (-19, -5, 14, "north"),
                    (-16, -27, -27, "south"), (-10, -30, -1, "south"), (3, 1, -61, "south"), (12, 13, -36, "south"), (0, 30, -32, "south"),
                    (23, 8, -81, "south"), (26, 1, -61, "south"), (21, 13, -35, "south"), (66, -18, -82, "south"), (67, -17, -13, "south"),
                    (95, -17, -60, "south"), (127, -17, 53, "south"), (139, -24, -75, "west"), (188, -24, -82, "south"), (181, -3, -11, "east")]


def _nom(x, y, z):
    return f"suspendu_coffre_racines_{x}_{y}_{z}".replace("-", "m")


def fonctions():
    tick = ["# [claude-build] Chaque tick : un coffre de Minecraft du donjon dont le chunk est charge devient un coffre des racines, avec son contenu",
            "# ou son butin pas encore tire (atelier/scripts/suspendu_coffres_racines.py)."]
    sortie = {}
    for x, y, z, sens in COFFRES_DU_MONDE:
        p = f"{x} {y} {z}"
        tick.append(f"execute if block {p} minecraft:chest run function atelier:{_nom(x, y, z)}")
        sortie[_nom(x, y, z)] = "\n".join([
            f"# [claude-build] Le coffre de Minecraft en {p} devient un coffre des racines, contenu et butin gardes.",
            "data remove storage atelier:coffre_racines c",
            f"data modify storage atelier:coffre_racines c set from block {p}",
            f"setblock {p} {COFFRE}[facing={sens}]",
            f"execute if data storage atelier:coffre_racines c.Items run data modify block {p} Items set from storage atelier:coffre_racines c.Items",
            f"execute if data storage atelier:coffre_racines c.LootTable run data modify block {p} LootTable set from storage atelier:coffre_racines c.LootTable",
            f"execute if data storage atelier:coffre_racines c.LootTableSeed run data modify block {p} LootTableSeed set from storage atelier:coffre_racines c.LootTableSeed",
            "data remove storage atelier:coffre_racines c"]) + "\n"
    sortie["suspendu_coffres_racines"] = "\n".join(tick) + "\n"
    return sortie


def remplacer(texte):
    """Les coffres poses ou testes par les fonctions : setblock ... minecraft:chest[facing=..]{...} et if block ... minecraft:chest."""
    texte = re.sub(r"minecraft:chest\[facing=(\w+)\]", lambda m: f"{COFFRE}[facing={m.group(1)}]", texte)
    return re.sub(r"(if block -?\d+ -?\d+ -?\d+ )minecraft:chest\b", lambda m: m.group(1) + COFFRE, texte)


def main():
    pack = Path(sys.argv[1])
    dossier = pack / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    changes = 0
    for f in sorted(dossier.glob("suspendu*.mcfunction")):
        if f.stem.startswith("suspendu_coffre"):
            continue                                                           # la conversion elle-meme teste minecraft:chest
        t = f.read_text(encoding="utf-8")
        n = remplacer(t)
        if n != t:
            f.write_text(n, encoding="utf-8")
            changes += 1
    for nom, texte in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    tick = pack / "data/minecraft/tags/function/tick.json"
    d = json.loads(tick.read_text(encoding="utf-8"))
    if "atelier:suspendu_coffres_racines" not in d["values"]:
        d["values"].append("atelier:suspendu_coffres_racines")
        tick.write_text(json.dumps(d, indent=2) + "\n", encoding="utf-8")
    print(f"coffres des racines : {changes} fonctions retouchees, {len(COFFRES_DU_MONDE)} coffres du monde a convertir")


if __name__ == "__main__":
    main()
