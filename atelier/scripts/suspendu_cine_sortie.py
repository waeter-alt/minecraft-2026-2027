# [claude-build] Donjon Suspendu : quand le Gardien des Racines meurt, une cinematique montre ou est la sortie (demande de Luca, 2026-12-12).
# La camera part du milieu de la caverne du boss et avance vers la grille du mur est (233 4..7 -29..-27) ; la grille s'ouvre pendant le plan.
# Pas de texte, des sons seulement. Si une autre cinematique tourne deja, la grille s'ouvre tout de suite, comme avant.
# Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_cine_sortie.py "<monde>/datapacks/atelier"
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import suspendu_cine as cine  # noqa: E402

ID = 41                                  # numero de la cinematique (40 : le coffre du Rodeur)
GRILLE = (233.5, 5.5, -27.5)             # le milieu de la sortie
DEPART = (213.5, 12.5, -25.5)            # au milieu de la caverne, un peu en hauteur et de cote
OUVERTURE = 35                           # tick ou la grille s'en va
CLES = cine.travelling(GRILLE, DEPART, [(1, 1.0), (35, 0.75), (70, 0.5), (cine.DUREE, 0.35)])
IMAGES = cine.images(*CLES)
SALLE = "205 -58 -20"                    # la caverne du boss (meme centre que ses titres)


def fonctions():
    x, y, z, yaw, pitch = IMAGES[0]
    debut = "\n".join([
        "# [claude-build] Lance la cinematique « sortie » (le Gardien est vaincu) : la camera, puis les joueurs de la caverne (en spectateur).",
        f"scoreboard players set #id cine {ID}",
        "scoreboard players set #t cine 1",
        "scoreboard players set #nb cine 0",
        cine.invocation(cine.PORTE_ARMURE, x, y, z, yaw, pitch),
        f"execute positioned {SALLE} as @a[distance=..90,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur"]) + "\n"
    evenements = {
        2: ["execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.deactivate master @s ~ ~ ~ 1 0.8"],
        OUVERTURE: ["function atelier:suspendu_ss3_ouvrir_sortie",
                    "execute positioned 233 5 -28 run particle minecraft:happy_villager ~0.5 ~1 ~0.5 0.4 1.2 1.2 0.1 40",
                    cine.son("chime", 0.75)],
        OUVERTURE + 5: [cine.son("chime", 0.94)],
        OUVERTURE + 10: [cine.son("chime", 1.12)],
        OUVERTURE + 15: [cine.son("chime", 1.5), "execute as @a[tag=cine] at @s run playsound minecraft:entity.player.levelup master @s ~ ~ ~ 0.6 1"],
        cine.DUREE - 1: ["function atelier:suspendu_ss3_ouvrir_sortie"],     # au cas ou : la grille est ouverte a la fin, quoi qu'il arrive
    }
    return {"suspendu_cine_debut_sortie": debut,
            "suspendu_cine_sortie": cine._cadres("sortie", CLES, evenements, (0, 0, 0))}


VAINCU_AVANT = "function atelier:suspendu_ss3_ouvrir_sortie\n"
VAINCU_APRES = ("scoreboard players operation #libre cine = #t cine\n"
                "execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_sortie\n"
                "execute unless score #libre cine matches 0 run function atelier:suspendu_ss3_ouvrir_sortie\n")
CADRE = f"execute if score #id cine matches {ID} run function atelier:suspendu_cine_sortie\n"
CADRE_APRES = "execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    for nom, texte in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    vaincu = dossier / "suspendu_ss3_vaincu.mcfunction"
    t = vaincu.read_text(encoding="utf-8")
    if "suspendu_cine_debut_sortie" not in t:
        assert VAINCU_AVANT in t, "suspendu_ss3_vaincu ne ressemble pas a ce qu'on attend"
        vaincu.write_text(t.replace(VAINCU_AVANT, VAINCU_APRES, 1), encoding="utf-8")
    cadre = dossier / "suspendu_cine_cadre.mcfunction"
    t = cadre.read_text(encoding="utf-8")
    if CADRE not in t:
        assert CADRE_APRES in t, "suspendu_cine_cadre ne ressemble pas a ce qu'on attend"
        cadre.write_text(t.replace(CADRE_APRES, CADRE_APRES + CADRE, 1), encoding="utf-8")
    print("cinematique de la sortie apres le Gardien ajoutee")


if __name__ == "__main__":
    main()
