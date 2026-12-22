# [claude-build] Donjon Suspendu, salle de l'enigme musicale (demande de Luca, 2026-12-12) :
#  - melodie rejouee : une cinematique sans aucun texte montre le coffre de la cle verte qui apparait au fond de la salle
#    (si une autre cinematique tourne deja, le coffre apparait tout de suite, sans texte non plus) ;
#  - a l'arrivee, les monstres ne surgissent plus d'un coup : fumee et ames montent du sol pendant 1,5 s, puis ils sortent dans un nuage.
# Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_salle_musicale.py "<monde>/datapacks/atelier"
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import suspendu_cine as cine  # noqa: E402

ID = 42                                  # numero de la cinematique (40 : coffre du Rodeur, 41 : sortie)
COFFRE = (12.5, 13.5, -35.5)             # le coffre de la cle, au fond de la salle
DEPART = (22.5, 17.5, -28.5)             # en hauteur, du cote de l'entree de la salle
APPARITION = 25                          # tick de la cinematique ou le coffre apparait (comme les autres coffres)
CLES = cine.travelling(COFFRE, DEPART, [(1, 1.0), (35, 0.75), (70, 0.5), (cine.DUREE, 0.35)])
IMAGES = cine.images(*CLES)
SALLE = "15 13 -35"                      # le centre de la salle (celui du declenchement des monstres)
APPARITION_FIN = 30                      # ticks d'animation avant que les monstres sortent
TEXTE = re.compile(r"\b(title|tellraw|say)\b")


def cinematique():
    x, y, z, yaw, pitch = IMAGES[0]
    debut = "\n".join([
        "# [claude-build] Lance la cinematique « musique » (l'enigme est resolue) : la camera, puis les joueurs de la salle (en spectateur).",
        f"scoreboard players set #id cine {ID}",
        "scoreboard players set #t cine 1",
        "scoreboard players set #nb cine 0",
        cine.invocation(cine.PORTE_ARMURE, x, y, z, yaw, pitch),
        f"execute positioned {SALLE} as @a[distance=..30,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur"]) + "\n"
    evenements = {
        APPARITION: ["function atelier:suspendu_mus_coffre",
                     "execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.activate master @s ~ ~ ~ 1 1.2"],
        APPARITION + 9: [cine.son("chime", 0.75)],
        APPARITION + 13: [cine.son("chime", 0.94)],
        APPARITION + 17: [cine.son("chime", 1.12)],
        APPARITION + 22: [cine.son("chime", 1.5)],
    }
    return {"suspendu_cine_debut_musique": debut,
            "suspendu_cine_musique": cine._cadres("musique", CLES, evenements, (0, 0, 0))}


def separer_coffre(fin):
    """Sort de suspendu_mus_fin les lignes du coffre (sauf le texte) ; mus_fin lance a la place la cinematique."""
    lignes = fin.splitlines(keepends=True)
    coffre = [l for l in lignes if "12 13 -36" in l and not TEXTE.search(l)]
    assert any("minecraft:chest" in l for l in coffre), "suspendu_mus_fin ne ressemble pas a ce qu'on attend"
    reste = [l for l in lignes if "12 13 -36" not in l]
    reste += ["scoreboard players operation #libre cine = #t cine\n",
              "execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_musique\n",
              "execute unless score #libre cine matches 0 run function atelier:suspendu_mus_coffre\n"]
    coffre = (["# [claude-build] Le coffre de la cle verte apparait au fond de la salle (pendant la cinematique, ou tout de suite) ; "
               "on repart d'une case vide, setblock viderait un coffre deja la.\n"] + coffre
              + ["execute positioned 12 13 -36 run playsound minecraft:block.chest.open master @a[distance=..40] ~ ~ ~ 2 1\n"])
    return "".join(reste), "".join(coffre)


def apparition(invocations):
    points = sorted({tuple(l.split()[2:5]) for l in invocations})
    lignes = ["# [claude-build] Les monstres de la salle musicale sortent de terre : fumee et ames montent du sol, puis ils apparaissent dans un nuage.",
              "scoreboard players add #s3a suspendu 1"]
    for x, y, z in points:
        lignes += [f"execute if score #s3a suspendu matches 2 positioned {x} {y} {z} run playsound minecraft:block.sculk_shrieker.shriek hostile @a[distance=..30] ~ ~ ~ 0.6 0.6",
                   f"execute positioned {x} {y} {z} run particle minecraft:large_smoke ~ ~0.2 ~ 0.4 0.1 0.4 0.02 4",
                   f"execute positioned {x} {y} {z} run particle minecraft:soul ~ ~0.3 ~ 0.4 0.5 0.4 0.03 3",
                   f"execute if score #s3a suspendu matches {APPARITION_FIN} positioned {x} {y} {z} run particle minecraft:poof ~ ~1 ~ 0.4 0.8 0.4 0.05 40",
                   f"execute if score #s3a suspendu matches {APPARITION_FIN} positioned {x} {y} {z} run playsound minecraft:entity.evoker.prepare_summon hostile @a[distance=..30] ~ ~ ~ 1 0.8"]
    lignes += [f"execute if score #s3a suspendu matches {APPARITION_FIN} run {l.strip()}" for l in invocations]
    lignes.append(f"execute if score #s3a suspendu matches {APPARITION_FIN}.. run scoreboard players set #s3a suspendu 0")
    return "\n".join(lignes) + "\n"


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    for nom, texte in cinematique().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")

    fin = dossier / "suspendu_mus_fin.mcfunction"
    t = fin.read_text(encoding="utf-8")
    if "suspendu_cine_debut_musique" not in t:
        reste, coffre = separer_coffre(t)
        fin.write_text(reste, encoding="utf-8")
        (dossier / "suspendu_mus_coffre.mcfunction").write_text(coffre, encoding="utf-8")

    cadre = dossier / "suspendu_cine_cadre.mcfunction"
    ligne = f"execute if score #id cine matches {ID} run function atelier:suspendu_cine_musique\n"
    t = cadre.read_text(encoding="utf-8")
    if ligne not in t:
        apres = "execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"
        assert apres in t, "suspendu_cine_cadre ne ressemble pas a ce qu'on attend"
        cadre.write_text(t.replace(apres, apres + ligne, 1), encoding="utf-8")

    debut = dossier / "suspendu_ss1_musicale_debut.mcfunction"
    t = debut.read_text(encoding="utf-8")
    if "#s3a" not in t:
        invocations = [l for l in t.splitlines() if l.startswith("summon ")]
        assert invocations, "suspendu_ss1_musicale_debut ne ressemble pas a ce qu'on attend"
        (dossier / "suspendu_ss1_musicale_apparition.mcfunction").write_text(apparition(invocations), encoding="utf-8")
        debut.write_text("# [claude-build] Un joueur entre dans la salle de l'enigme musicale : ses monstres commencent a sortir de terre (une seule fois).\n"
                         "scoreboard players set #s3 suspendu 1\n"
                         "scoreboard players set #s3a suspendu 1\n", encoding="utf-8")

    tick = dossier / "suspendu_tick.mcfunction"
    ligne = "execute if score #s3a suspendu matches 1.. run function atelier:suspendu_ss1_musicale_apparition\n"
    t = tick.read_text(encoding="utf-8")
    if ligne not in t:
        avant = next(l for l in t.splitlines(keepends=True) if "suspendu_ss1_musicale_debut" in l)
        tick.write_text(t.replace(avant, avant + ligne, 1), encoding="utf-8")

    reset = dossier / "suspendu_reset.mcfunction"
    ligne = "scoreboard players set #s3a suspendu 0\n"
    t = reset.read_text(encoding="utf-8")
    if ligne not in t:
        reset.write_text(t.replace("scoreboard players set #s3 suspendu 0\n", "scoreboard players set #s3 suspendu 0\n" + ligne, 1), encoding="utf-8")
    print("salle musicale : cinematique du coffre sans texte, monstres qui sortent de terre")


if __name__ == "__main__":
    main()
