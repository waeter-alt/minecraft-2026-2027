# [claude-build] Les coffres vides du Donjon Suspendu donnent le butin Wizard RPG (mod donjon, Butin) : chaque joueur y tire un objet au hasard,
# une fois par tour du donjon. Ce script, idempotent, retouche le datapack du monde :
#  - suspendu_butin (tick) : un coffre vide du donjon dont le chunk est charge recoit la marque NeoForgeData{butin:"suspendu"} ;
#  - suspendu_butin_charger (load) : l'objectif « butin » que le mod lit ;
#  - suspendu_reset : « scoreboard players add suspendu butin 1 », le nouveau tour qui regarnit tous les coffres, meme ceux d'un chunk decharge.
# Les coffres de quete (cles, grappin) ne sont jamais marques : leur trouvaille passe d'ailleurs avant le butin dans le mod.
# Les 4 coffres de vivres du tunnel (LootTable atelier:suspendu_tunnel) gardent leurs vivres : au premier clic la roue, ensuite le coffre.
#   python atelier/scripts/suspendu_butin.py "<monde>/datapacks/atelier"
import json
import sys
from pathlib import Path

from suspendu_coffres_racines import COFFRES_DU_MONDE

COFFRE = "donjon:coffre_racines"
GROUPE = "suspendu"
QUETE = {(-19, -5, 14), (0, 30, -32), (12, 13, -36), (-30, 30, 3), (153, -17, 100)}   # grappin, cles bleue, verte, jaune, rouge
COFFRES_VIDES = [(x, y, z) for x, y, z, _ in COFFRES_DU_MONDE if (x, y, z) not in QUETE]
NOUVEAU_TOUR = f"scoreboard players add {GROUPE} butin 1"


def fonctions():
    tick = ["# [claude-build] Chaque tick : un coffre vide du donjon, chunk charge, recoit la marque du butin (atelier/scripts/suspendu_butin.py)."]
    for x, y, z in COFFRES_VIDES:
        p = f"{x} {y} {z}"
        tick.append(f"execute if loaded {p} if block {p} {COFFRE} unless data block {p} NeoForgeData.butin "
                    f"run data merge block {p} {{NeoForgeData:{{butin:\"{GROUPE}\"}}}}")
    charger = ["# [claude-build] L'objectif du butin : le score « suspendu » compte les tours du donjon (atelier/scripts/suspendu_butin.py).",
               "scoreboard objectives add butin dummy"]
    return {"suspendu_butin": "\n".join(tick) + "\n", "suspendu_butin_charger": "\n".join(charger) + "\n"}


def ajouter_tag(pack, tag, valeur):
    f = pack / f"data/minecraft/tags/function/{tag}.json"
    d = json.loads(f.read_text(encoding="utf-8"))
    if valeur not in d["values"]:
        d["values"].append(valeur)
        f.write_text(json.dumps(d, indent=2) + "\n", encoding="utf-8")


def main():
    pack = Path(sys.argv[1])
    dossier = pack / "data/atelier/function"
    reset = dossier / "suspendu_reset.mcfunction"
    assert reset.exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    for nom, texte in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    t = reset.read_text(encoding="utf-8")
    if NOUVEAU_TOUR not in t:
        reset.write_text(t.rstrip("\n") + "\n# [claude-build] Nouveau tour du donjon : chaque coffre vide redonne un objet a chaque joueur.\n"
                         + "scoreboard objectives add butin dummy\n" + NOUVEAU_TOUR + "\n", encoding="utf-8")
    ajouter_tag(pack, "tick", "atelier:suspendu_butin")
    ajouter_tag(pack, "load", "atelier:suspendu_butin_charger")
    print(f"butin : {len(COFFRES_VIDES)} coffres vides marques, remise a zero branchee")


if __name__ == "__main__":
    main()
