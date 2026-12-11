# [claude-build] Donjon Suspendu : retours devant les trois portes (demande de Luca, 2026-12-10).
#  - Reapparition : chaque joueur qui arrive recoit son point de reapparition devant les trois portes (avant, mourir renvoyait au
#    point d'apparition du monde, dehors devant l'entree, a 10 blocs pres). Comme la Tour des Souffles : `spawnpoint` par joueur.
#  - Cloches de racine (donjon:cloche_racine, mod donjon 4.27.0) aux fonds de branche : on la sonne, on revient devant les portes.
#    Chaque cloche n'apparait qu'une fois sa salle resolue (demande de Luca, 2026-12-11), des que son endroit est charge et vide,
#    et disparait quand la salle redevient non resolue (remise a zero). A cote d'un coffre de cle, la salle est resolue quand la cle
#    a ete prise dans le coffre (demande de Luca apres essai, 2026-12-11) ; si on l'y remet, la cloche repart.
#  - Monstres (mod donjon 4.28.0) : les zombies et squelettes du donjon deviennent sentinelles de racines et archers d'ecorce.
# Ajoute ses fonctions et ses lignes au datapack d'un monde deja pose ; le relancer ne double rien.
#   python atelier/scripts/suspendu_retours.py "<monde>/datapacks/atelier"
import sys
from pathlib import Path

MARQUE = "# [claude-build] retours"
DEVANT_PORTES = (0, 30, -36)            # face aux trois portes, au milieu de la salle 1
REGARD = 180                            # vers les portes
# nom : (x, y, z, orientation du bouton, endroit, condition de salle resolue)
CLOCHES = {
    "jaune": (12, 13, -38, "north", "salle de l'enigme musicale, a cote du coffre de la cle jaune", "#prise_jaune suspendu matches 1"),
    "rouge": (153, -17, 98, "north", "ile de la cle rouge, a cote de son coffre", "#prise_rouge suspendu matches 1"),
    "boss": (239, 4, -28, "west", "petite salle derriere la sortie du boss", "#boss suspendu matches 3"),
}
# nom : (coffre de la cle, cle) ; #prise_<nom> vaut 1 quand le coffre est la et que la cle n'y est plus
COFFRES = {"jaune": ((12, 13, -36), "donjon:cle_verte"),          # l enigme musicale donne la cle verte (salle des vagues)
           "rouge": ((153, -17, 100), "donjon:cle_rouge")}


def fonctions():
    x, y, z = DEVANT_PORTES
    f = {}
    f["suspendu_arrivee"] = "\n".join([
        "# [claude-build] Un joueur arrive dans le donjon : sa reapparition est devant les trois portes (une seule fois par joueur).",
        "tag @s add suspendu_ici",
        f"spawnpoint @s {x} {y} {z} {REGARD}"]) + "\n"
    f["suspendu_retour"] = "\n".join([
        "# [claude-build] Une cloche de racine a ete sonnee : elle tinte a sa place, le grappin se decroche et on revient devant les trois portes.",
        "playsound minecraft:block.bell.use block @a ~ ~ ~ 2 0.8",
        "data modify storage atelier:suspendu chute.uuid set from entity @s UUID",
        "function atelier:suspendu_ss3_decrocher with storage atelier:suspendu chute",
        "effect give @s minecraft:resistance 3 4 true",
        f"tp @s {x + 0.5} {y} {z + 0.5} {REGARD} 0",
        f"spawnpoint @s {x} {y} {z} {REGARD}",
        'title @s actionbar {"text":"Tu reviens devant les trois portes","color":"gold"}',
        "execute at @s run playsound minecraft:block.bell.resonate player @s ~ ~ ~ 1 1.2"]) + "\n"
    for nom, (cx, cy, cz, sens, endroit, _) in CLOCHES.items():
        f[f"suspendu_cloche_{nom}"] = "\n".join([
            f"# [claude-build] Sa salle est resolue : la cloche de racine apparait ({endroit}).",
            f"scoreboard players set #cloche_{nom} suspendu 1",
            f"setblock {cx} {cy} {cz} donjon:cloche_racine[face=floor,facing={sens},powered=false]",
            f"execute positioned {cx} {cy} {cz} run particle minecraft:happy_villager ~0.5 ~0.5 ~0.5 0.3 0.3 0.3 0.1 15"]) + "\n"
        f[f"suspendu_cloche_{nom}_retire"] = "\n".join([
            f"# [claude-build] Sa salle n'est plus resolue (remise a zero) : la cloche de racine disparait ({endroit}).",
            f"scoreboard players set #cloche_{nom} suspendu 0",
            f"execute if block {cx} {cy} {cz} donjon:cloche_racine run setblock {cx} {cy} {cz} minecraft:air"]) + "\n"
    return f


def lignes_tick():
    out = [MARQUE, "execute as @a[tag=!suspendu_ici] run function atelier:suspendu_arrivee"]
    for nom, ((kx, ky, kz), cle) in COFFRES.items():
        out.append(f"scoreboard players set #prise_{nom} suspendu 0")
        out.append(f"execute if block {kx} {ky} {kz} minecraft:chest unless data block {kx} {ky} {kz} Items[{{id:\"{cle}\"}}] "
                   f"run scoreboard players set #prise_{nom} suspendu 1")
    for nom, (cx, cy, cz, _, _, resolue) in CLOCHES.items():
        out.append(f"execute if score {resolue} unless score #cloche_{nom} suspendu matches 1 if loaded {cx} {cy} {cz} "
                   f"if block {cx} {cy} {cz} minecraft:air run function atelier:suspendu_cloche_{nom}")
        out.append(f"execute unless score {resolue} if score #cloche_{nom} suspendu matches 1 if loaded {cx} {cy} {cz} "
                   f"run function atelier:suspendu_cloche_{nom}_retire")
        out.append(f"execute if block {cx} {cy} {cz} donjon:cloche_racine[powered=true] positioned {cx} {cy} {cz} "
                   f"as @a[distance=..4,gamemode=!spectator] run function atelier:suspendu_retour")
    return out


def lignes_charger():
    return [MARQUE, "gamerule spawnRadius 0"]


def ajouter(chemin, lignes):
    texte = chemin.read_text(encoding="utf-8")
    if MARQUE in texte:
        texte = texte[:texte.index(MARQUE)].rstrip("\n") + "\n"            # on remplace notre bloc, sans le doubler
    chemin.write_text(texte.rstrip("\n") + "\n" + "\n".join(lignes) + "\n", encoding="utf-8")


MONSTRES = (("minecraft:zombie", "donjon:sentinelle_racines"),       # memes combats, apparence du donjon (mod donjon 4.28.0)
            ("minecraft:skeleton", "donjon:archer_ecorce"),
            ("Vainquez les 3 zombies", "Vainquez les 3 sentinelles"))


def remplacer_monstres(dossier):
    """Les zombies et squelettes du donjon deviennent sentinelles de racines et archers d'ecorce. Renvoie le nombre de fichiers changes."""
    changes = 0
    for f in sorted(dossier.glob("suspendu_*.mcfunction")):
        avant = f.read_text(encoding="utf-8")
        texte = avant
        for ancien, nouveau in MONSTRES:
            texte = texte.replace(ancien, nouveau)
        if texte != avant:
            f.write_text(texte, encoding="utf-8")
            changes += 1
    return changes


def main():
    pack = Path(sys.argv[1])
    dossier = pack / "data/atelier/function"
    assert (dossier / "suspendu_tick.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {pack}"
    assert (dossier / "suspendu_ss3_decrocher.mcfunction").exists()
    print(f"monstres du donjon : {remplacer_monstres(dossier)} fichiers changes")
    for nom, texte in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    ajouter(dossier / "suspendu_tick.mcfunction", lignes_tick())
    ajouter(dossier / "suspendu_charger.mcfunction", lignes_charger())
    print(f"retours ajoutes : reapparition en {DEVANT_PORTES}, {len(CLOCHES)} cloches")


if __name__ == "__main__":
    main()
