# [claude-build]
"""
monde_test_vents.py - essai des courants d'air de la Tour des Souffles (donjon 3) : une montee, un rabattant, deux courants de travers.
Le monde est un zip pret a copier (atelier/mondes/Test vents.zip, a dezipper dans le dossier saves du jeu) ; la pose est automatique a la
premiere ouverture (quelques secondes, ne pas mettre en pause), aucune commande a taper.
  python atelier/scripts/monde_test_vents.py                          ecrit le zip
  python atelier/scripts/monde_test_vents.py --saves mod/run/client/saves   cree aussi le monde dans ce dossier ; un monde du meme nom
                                                                      n'est JAMAIS touche (le supprimer soi-meme pour le refaire)
En jeu : aventure, paisible, pas de degats de chute ; la paravoile (main gauche) et le grappin sont donnes a l'arrivee. Remise a zero des blocs :
/function atelier:vents_pose. Pour entrer dans une colonne montante : marcher sur la grille, sauter, appuyer de nouveau sur ESPACE ;
pour monter jusqu'en haut : reculer (S) et regarder en l'air, sinon la paravoile sort de la colonne avant d'etre montee.
Avec le pack complet (mod de camera Shoulder Surfing), repasser a la premiere personne en vol (F5) : en vue de dos, reculer fait faire
demi-tour au personnage au lieu de freiner.
Les vitesses se reglent sans relancer le jeu dans config/donjon-common.toml (cles courantAir...).

Disposition (sol de la plaine a y -61, premier bloc d'air a -60 ; on arrive en 0 -60 0, face a +z) :
  - au milieu : grilles ascendantes 5 x 5 (z 7..11) sous une colonne de 23 blocs, un palier a 20 de haut (z 14..19) ; du palier, un vol de
    20 blocs jusqu'a un second palier 8 plus bas (z 40..45), coupe par un rabattant sous des hottes (z 27..31) ;
  - de chaque cote (x -20 : vers la droite, x 20 : vers la gauche) : une passerelle de 12 blocs dans un courant de travers (a pied), puis un
    vol de 16 blocs dans le meme courant jusqu'a un palier plus bas, les bouches sur le mur du fond ;
  - une echelle remonte a chaque point de depart.
"""
import argparse
import json
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import monde_atelier

NOM = "Test vents"
RACINE = HERE.parent
SOL = -60                           # premier niveau au dessus de la plaine

DIRECTIONS = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}


def sens_pousse(bouche, facade):
    """Sens (north, south...) dans lequel pousse une bouche murale « droite » ou « gauche » dont la facade regarde `facade` : droite et
    gauche se lisent face a la bouche."""
    fx, fz = DIRECTIONS[facade]
    vx, vz = -fx, -fz                                                   # ce que regarde celui qui est face a la bouche
    d = (-vz, vx) if bouche == "droite" else (vz, -vx)
    return next(nom for nom, pas in DIRECTIONS.items() if pas == d)


def commandes():
    """Les commandes de pose, dans l'ordre."""
    cmds = []

    def fill(x0, y0, z0, x1, y1, z1, bloc, mode=""):
        cmds.append(f"fill {x0} {y0} {z0} {x1} {y1} {z1} {bloc} {mode}".rstrip())

    cmds.append("forceload add -32 -16 31 63")
    for y in range(SOL, SOL + 40, 10):                                  # nettoyage (permet de reposer) : une commande fill est limitee a 32768 blocs
        fill(-28, y, -4, 28, y + 9, 50, "air")

    # 1. La montee : 5 x 5 grilles au sol (en 3 x 3, la paravoile traverse la colonne avant d etre montee), la colonne au-dessus (24 blocs
    #    avec les grilles), un palier ou se poser
    fill(-2, SOL, 7, 2, SOL, 11, "donjon:bouche_ascendante[actif=true,force=2]")
    fill(-2, SOL + 1, 7, 2, SOL + 23, 11, "donjon:courant_air[facing=up,force=2]")
    palier = SOL + 19
    fill(-3, palier, 14, 3, palier, 19, "stone_bricks")
    fill(-1, SOL, 19, 1, palier - 1, 19, "stone_bricks")
    fill(0, SOL, 20, 0, palier, 20, "ladder[facing=south]")

    # 2. Le rabattant : des hottes sous une poutre, au milieu du vol vers le second palier
    bas = palier - 8
    fill(-6, SOL + 29, 27, 6, SOL + 29, 31, "dark_oak_planks")
    for x in (-6, 6):
        fill(x, SOL, 29, x, SOL + 28, 29, "stripped_dark_oak_log")
    fill(-4, SOL + 28, 27, 4, SOL + 28, 31, "donjon:bouche_descendante[actif=true,force=2]")
    fill(-4, SOL, 27, 4, SOL + 27, 31, "donjon:courant_air[facing=down,force=2]")
    fill(-3, bas, 40, 3, bas, 45, "stone_bricks")
    fill(-1, SOL, 45, 1, bas - 1, 45, "stone_bricks")
    fill(0, SOL, 46, 0, bas, 46, "ladder[facing=south]")

    # 3. Les courants de travers : passerelle (a pied) puis vol, bouches sur le mur du fond, tournees vers le depart
    depart, arrivee = SOL + 11, SOL + 5
    for x, bouche in ((-20, "droite"), (20, "gauche")):
        fill(x - 2, depart, 6, x + 2, depart, 10, "stone_bricks")
        fill(x, SOL, 6, x, depart - 1, 6, "stone_bricks")
        fill(x, SOL, 5, x, depart, 5, "ladder[facing=north]")
        fill(x - 1, depart, 11, x + 1, depart, 22, "smooth_stone")
        fill(x - 3, arrivee, 39, x + 3, arrivee, 44, "stone_bricks")
        fill(x - 3, arrivee, 45, x + 3, arrivee + 9, 45, "stone_bricks")
        fill(x - 1, SOL, 45, x + 1, arrivee - 1, 45, "stone_bricks")
        fill(x - 2, arrivee + 4, 44, x + 2, arrivee + 5, 44, f"donjon:bouche_{bouche}[facing=north,actif=true,force=2]")
        sens = sens_pousse(bouche, "north")
        fill(x - 5, arrivee, 11, x + 5, depart + 4, 38, f"donjon:courant_air[facing={sens},force=2]", "replace air")

    # 4. Quelques reperes et les regles du monde
    for x, y, z in ((-3, palier + 1, 14), (3, palier + 1, 14), (-3, bas + 1, 45), (3, bas + 1, 45), (-22, depart + 1, 6), (22, depart + 1, 6)):
        cmds.append(f"setblock {x} {y} {z} lantern")
    cmds.extend(["gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                 "gamerule keepInventory true", "gamerule fallDamage false", "gamerule commandBlockOutput false",
                 "time set day", "weather clear", "forceload remove all",
                 'tellraw @a {"text":"Essai des courants d\'air prêt.","color":"green"}'])
    return cmds


# La paravoile en main gauche : elle sert quelle que soit la case choisie (le pack complet donne deja un outil dans la premiere).
KIT = ["item replace entity @s weapon.offhand with donjon:paravoile", "give @s donjon:grappin", "tag @s add vents_kit"]


def ecrire(save):
    """Ecrit les fonctions de l'essai dans le datapack du monde `save`, et leur declenchement automatique."""
    dp = monde_atelier.datapack(save)
    fonctions = dp / "data/atelier/function"
    for nom, lignes in (("vents_pose", commandes()), ("vents_kit", KIT),
                        ("vents_tick", ["execute as @a[tag=!vents_kit] run function atelier:vents_kit"])):
        (fonctions / f"{nom}.mcfunction").write_text("# [claude-build] essai des courants d'air\n" + "\n".join(lignes) + "\n", encoding="utf-8")
    tick = dp / "data/minecraft/tags/function/tick.json"
    tick.parent.mkdir(parents=True, exist_ok=True)
    tick.write_text(json.dumps({"values": ["atelier:vents_tick"]}, indent=2), encoding="utf-8")
    monde_atelier.installer_pose_auto(save, "vents_pose", "vents")


def _sans_dispersion(data):
    data["GameRules"]["spawnRadius"] = type(data["GameRules"]["spawnRadius"])("0")


OPTIONS = {"mode_jeu": 2, "apparition": (0, SOL, 0), "retoucher": _sans_dispersion}


def installer(saves):
    """Cree le monde dans `saves` s'il n'y est pas ; rend False sans rien ecrire s'il existe deja."""
    if (monde_atelier.dossier_du_monde(NOM, saves) / "level.dat").exists():
        return False
    ecrire(monde_atelier.trouver_ou_creer_monde(NOM, saves, **OPTIONS))
    return True


def fabriquer_zip(dossier):
    with tempfile.TemporaryDirectory() as tmp:
        save = monde_atelier.trouver_ou_creer_monde(NOM, tmp, **OPTIONS)
        ecrire(save)
        return monde_atelier.zipper_monde(save, NOM, dossier, **OPTIONS)


if __name__ == "__main__":
    arguments = argparse.ArgumentParser(description="Monde d'essai des courants d'air de la Tour des Souffles.")
    arguments.add_argument("--saves", help="dossier saves ou creer aussi le monde (jamais par-dessus un monde existant)")
    a = arguments.parse_args()
    fabriquer_zip(RACINE / "mondes")
    if a.saves:
        print(f"Monde « {NOM} » cree." if installer(a.saves) else f"Un monde « {NOM} » existe deja dans {a.saves} : rien n'a ete touche.")
