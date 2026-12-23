# [claude-build] Donjon Suspendu, caverne du Gardien des Racines : en arrivant sur la plateforme de depart, une cinematique montre le Gardien qui sort de la lave
# (demande de Luca, 2026-12-12), a la place du titre « Le Gardien se reveille... » : plus aucun texte. Le Gardien fait 45 blocs de haut et la caverne
# 27 de rayon : on ne peut pas le cadrer en entier d'un seul plan. Premier plan au ras de la lave (on le voit en sortir), puis un plan large, du meme cote,
# qui recule en montrant sa taille ; la camera ne tourne jamais dans un plan (voir suspendu_cine.travelling). Il fait face a l'entree : la camera aussi.
# Les emplacements ont ete verifies dans le monde de Luca (camera dans l'air, vue degagee sur le Gardien). Si une autre cinematique tourne deja,
# il apparait au bout de 5 s comme avant. Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_cine_gardien.py "<monde>/datapacks/atelier"
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import suspendu_cine as cine  # noqa: E402

ID = 44
DUREE = 160                              # 8 s : la sortie de la lave dure 100 ticks (Golem.DUREE_EMERGENCE)
INVOCATION = 8
COUPE = 55                               # dernier tick du premier plan
CENTRE = (205.5, -19.5)                  # la ou il surgit (suspendu_ss3_invoque)
DIRECTION = 200.0                        # depuis le centre vers la camera (degres, 0 = sud) : du cote de l'entree, un peu de biais
SALLE = "205 -40 -20"


def plan(distance, y_camera, y_vise, s0, s1, n):
    a = math.radians(DIRECTION)
    vise = (CENTRE[0], y_vise, CENTRE[1])
    depart = (CENTRE[0] + distance * math.sin(a), y_camera, CENTRE[1] + distance * math.cos(a))
    cam = [(1, tuple(vise[i] + (depart[i] - vise[i]) * s0 for i in range(3))), (n, tuple(vise[i] + (depart[i] - vise[i]) * s1 for i in range(3)))]
    return cine.images(cam, [(1, vise), (n, vise)], n)


def images():
    return plan(22, -46.0, -46.0, 0.95, 0.8, COUPE) + plan(27, -29.0, -27.0, 0.88, 1.0, DUREE - COUPE)


def fonctions():
    ims = images()
    debut = "\n".join([
        "# [claude-build] Lance la cinematique « gardien » : la camera, puis les joueurs de la caverne (en spectateur).",
        f"scoreboard players set #id cine {ID}",
        "scoreboard players set #t cine 1",
        "scoreboard players set #nb cine 0",
        cine.invocation(cine.PORTE_ARMURE, *ims[0]),
        f"execute positioned {SALLE} as @a[distance=..70,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur"]) + "\n"
    lignes = ["# [claude-build] Cinematique « gardien » : une image par tick (la camera, en deux plans), et ses evenements (sons)."]
    for t, (x, y, z, yaw, pitch) in enumerate(ims, start=1):
        lignes.append(f"execute if score #t cine matches {t} run tp {cine.CAMERA} {cine._f(x)} {cine._f(y)} {cine._f(z)} {cine._f(yaw)} {cine._f(pitch)}")
    evenements = {
        2: ["execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.power_select master @s ~ ~ ~ 1 0.6"],
        INVOCATION: ["function atelier:suspendu_ss3_invoque",
                     "execute as @a[tag=cine] at @s run playsound minecraft:block.lava.extinguish master @s ~ ~ ~ 1 0.5"],
        COUPE + 1: ["execute as @a[tag=cine] at @s run playsound minecraft:entity.warden.emerge master @s ~ ~ ~ 1 0.6"],
        INVOCATION + 100: ["execute as @a[tag=cine] at @s run playsound minecraft:entity.ender_dragon.growl master @s ~ ~ ~ 1 0.5"],
    }
    for t in sorted(evenements):
        lignes += [f"execute if score #t cine matches {t} run {c}" for c in evenements[t]]
    return {"suspendu_cine_debut_gardien": debut, "suspendu_cine_gardien": "\n".join(lignes) + "\n"}


ANNONCE = ("# [claude-build] Un joueur est arrive sur la plateforme de depart de la salle du boss : une cinematique montre le Gardien des Racines qui sort de la lave "
           "(ou il apparait apres 5 s si une autre cinematique est en cours). Une seule fois, sans texte.\n"
           "scoreboard players set #boss suspendu 1\n"
           "scoreboard players operation #libre cine = #t cine\n"
           "execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_gardien\n"
           "execute unless score #libre cine matches 0 run schedule function atelier:suspendu_ss3_invoque 100t\n")


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    for nom, texte in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    annonce = dossier / "suspendu_ss3_annonce.mcfunction"
    assert "#boss suspendu 1" in annonce.read_text(encoding="utf-8"), "suspendu_ss3_annonce ne ressemble pas a ce qu'on attend"
    annonce.write_text(ANNONCE, encoding="utf-8")

    cadre = dossier / "suspendu_cine_cadre.mcfunction"
    t = cadre.read_text(encoding="utf-8")
    ligne = f"execute if score #id cine matches {ID} run function atelier:suspendu_cine_gardien\n"
    if ligne not in t:
        apres = "execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"
        assert apres in t, "suspendu_cine_cadre ne ressemble pas a ce qu'on attend"
        t = t.replace(apres, apres + ligne, 1)
    exclure = f"unless score #id cine matches {ID} if score #t cine matches 112.."
    if exclure not in t:
        assert " if score #t cine matches 112.. run function atelier:suspendu_cine_fin" in t
        t = t.replace("unless score #id cine matches 64 if score #t cine matches 112..", f"unless score #id cine matches 64 {exclure}", 1)
        assert exclure in t, "la fin generale des cinematiques ne ressemble pas a ce qu'on attend"
        t += f"execute if score #id cine matches {ID} if score #t cine matches {DUREE + 2}.. run function atelier:suspendu_cine_fin\n"
    cadre.write_text(t, encoding="utf-8")
    print("caverne du Gardien : cinematique d'apparition sans texte")


if __name__ == "__main__":
    main()
