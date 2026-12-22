# [claude-build] Donjon Suspendu, salle verte : apres les 3 vagues, une cinematique sans aucun texte montre le coffre de la cle jaune qui apparait au centre
# (demande de Luca, 2026-12-12). Le titre « La meute est vaincue » s'en va ; si une autre cinematique tourne deja, le coffre apparait tout de suite.
# La camera part du cote de la porte, en hauteur entre les piliers, et descend vers le coffre (trajet verifie dans l'air du monde de Luca).
# Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_cine_coffre_verte.py "<monde>/datapacks/atelier"
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import suspendu_cine as cine  # noqa: E402

ID = 43                                  # 40 : coffre du Rodeur, 41 : sortie, 42 : coffre de la salle musicale
COFFRE = (-29.5, 30.5, 3.5)
DEPART = (-22.5, 37.5, -4.5)             # du cote de la porte, sous le toit
APPARITION = 25
CLES = cine.travelling(COFFRE, DEPART, [(1, 1.0), (35, 0.75), (70, 0.5), (cine.DUREE, 0.35)])
IMAGES = cine.images(*CLES)
SALLE = "-30 30 3"
POS = "-30 30 3"
TEXTE = re.compile(r"\b(title|tellraw|say)\b")


def cinematique():
    x, y, z, yaw, pitch = IMAGES[0]
    debut = "\n".join([
        "# [claude-build] Lance la cinematique « verte » (les 3 vagues sont vaincues) : la camera, puis les joueurs de la salle (en spectateur).",
        f"scoreboard players set #id cine {ID}",
        "scoreboard players set #t cine 1",
        "scoreboard players set #nb cine 0",
        cine.invocation(cine.PORTE_ARMURE, x, y, z, yaw, pitch),
        f"execute positioned {SALLE} as @a[distance=..26,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur"]) + "\n"
    evenements = {
        APPARITION: ["function atelier:suspendu_sv_coffre",
                     "execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.activate master @s ~ ~ ~ 1 1.2"],
        APPARITION + 9: [cine.son("chime", 0.75)],
        APPARITION + 13: [cine.son("chime", 0.94)],
        APPARITION + 17: [cine.son("chime", 1.12)],
        APPARITION + 22: [cine.son("chime", 1.5)],
    }
    return {"suspendu_cine_debut_verte": debut,
            "suspendu_cine_verte": cine._cadres("verte", CLES, evenements, (0, 0, 0))}


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    for nom, texte in cinematique().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")

    fin = dossier / "suspendu_sv_fin.mcfunction"
    t = fin.read_text(encoding="utf-8")
    if "suspendu_cine_debut_verte" not in t:
        lignes = t.splitlines(keepends=True)
        coffre = [l for l in lignes if POS in l and not TEXTE.search(l)]
        assert any("minecraft:chest" in l for l in coffre), "suspendu_sv_fin ne ressemble pas a ce qu'on attend"
        reste = [l for l in lignes if POS not in l]
        reste += ["scoreboard players operation #libre cine = #t cine\n",
                  "execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_verte\n",
                  "execute unless score #libre cine matches 0 run function atelier:suspendu_sv_coffre\n"]
        fin.write_text("".join(reste), encoding="utf-8")
        (dossier / "suspendu_sv_coffre.mcfunction").write_text(
            "# [claude-build] Le coffre de la cle jaune apparait au centre de la salle verte (pendant la cinematique, ou tout de suite) ; on repart d'une case vide.\n"
            + "".join(coffre), encoding="utf-8")

    cadre = dossier / "suspendu_cine_cadre.mcfunction"
    ligne = f"execute if score #id cine matches {ID} run function atelier:suspendu_cine_verte\n"
    t = cadre.read_text(encoding="utf-8")
    if ligne not in t:
        apres = "execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"
        assert apres in t, "suspendu_cine_cadre ne ressemble pas a ce qu'on attend"
        cadre.write_text(t.replace(apres, apres + ligne, 1), encoding="utf-8")
    print("salle verte : cinematique du coffre sans texte")


if __name__ == "__main__":
    main()
