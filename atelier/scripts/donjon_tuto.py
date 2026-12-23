# [claude-build]
"""
donjon_tuto.py - le Cloitre des Trois Sceaux, donjon 4 (ancien donjon TUTO : le monde, les fichiers et les fonctions gardent ce nom) : un
mini-donjon final qu'on refait pour son butin, avec le grappin, la cape lestee et la paravoile deja en main. Trois ailes dans l'ordre qu'on
veut (Racines, Station ; les Souffles derriere le Mannequin d'armes, mini-boss de la Cour d'Armes), chacune allume son sceau ; les trois sceaux
font monter le souffle du Preau jusqu'au Belvedere et au Gardien des Sceaux (boss). La cloche de fin remet tout a zero (nouveau tirage du
butin) et ramene au Parvis. Geometrie : tuto_salles.py ; decor : tuto_decor.py ; fonctions : tuto_logique.py ; monstres : mod donjon 4.46.0.
Ce script cree le monde « donjon TUTO » s'il n'existe pas (monde vide, le cloitre dans le ciel), sinon ne met a jour que son datapack : le
monde se met a jour de lui-meme a la prochaine ouverture quand quelque chose a change, sans aucune commande : s'il avait deja ete pose, seuls
les blocs changes sont remplaces et la partie en cours reste (--tout-reposer pour tout reposer). Un monde n'est jamais recree.
  test-local/venv/Scripts/python.exe atelier/scripts/donjon_tuto.py [--monde "donjon TUTO"] [--saves <dossier>]
Remise a zero en jeu : /function atelier:tuto_reset ; reposer : /scoreboard players set #version tuto 0 puis /reload.
"""
import argparse
import json
import re
import zlib
from pathlib import Path

import monde_atelier
import tuto_logique
import tuto_salles
from suspendu_outils import ecrire_structure, lire_structure
from tuto_decor import ATTACHES, tombe

RACINE = Path(__file__).resolve().parent.parent
SAVES = RACINE.parent / "mod/run/client/saves"
NOM_MONDE = "donjon TUTO"
ORIGINE = (0, 200, 0)                     # monde = gabarit + ORIGINE : la mer de nuages du jeu (y 192) passe sous le Preau
MARGE = 2
TRANCHE = 2500                            # blocs retouches d'un coup : plus, le jeu se fige a l'ouverture du monde
ATTENTE = 200                             # ticks avant la retouche : un joueur qui recoit le terrain pendant qu'elle change garde l'ancienne lumiere (salles sombres)
STRUCTURES = ("tuto_parvis", "tuto_racines", "tuto_station", "tuto_armes", "tuto_souffles", "tuto_belvedere")


def construire(decor=True):
    return tuto_salles.construire(decor)


def bornes(parts):
    pts = [p for part in parts.values() for p in part]
    return (tuple(min(p[i] for p in pts) - MARGE for i in range(3)), tuple(max(p[i] for p in pts) + MARGE for i in range(3)))


def places(parts):
    """[(structure, coin dans le gabarit)] dans l'ordre de pose."""
    return [(nom, tuple(min(p[i] for p in parts[nom]) for i in range(3))) for nom in STRUCTURES]


def _fonctions(parts, infos, numero):
    return tuto_logique.fonctions(infos, places(parts), bornes(parts), numero, ORIGINE)


def version(parts, infos):
    """Un numero qui change quand les blocs ou les fonctions changent : le monde se repose alors a la prochaine ouverture."""
    somme = 0
    for nom in sorted(parts):
        somme = zlib.crc32(repr(sorted(parts[nom].items())).encode(), somme)
    for nom, texte in sorted(_fonctions(parts, infos, 0).items()):
        somme = zlib.crc32(f"{nom}\n{texte}".encode(), somme)
    return somme % 2000000000 + 1


def fonctions(parts, infos):
    return _fonctions(parts, infos, version(parts, infos))


OBJET_POSE = re.compile(r"^setblock (-?\d+) (-?\d+) (-?\d+) (donjon:(?:bouton_carillon|coffre_\w+)\S*)$", re.M)


def objets_poses(reset_suite):
    """Les cloches et coffres que la remise a zero pose hors du gabarit : {(x, y, z) du monde: etat a poser}."""
    return {(int(x), int(y), int(z)): etat for x, y, z, etat in OBJET_POSE.findall(reset_suite)}


def ancienne_pose(dp):
    """La pose que le monde a deja recue : (version, {case du gabarit: etat}, {objet de la remise a zero: etat}) lues dans son datapack,
    ou None (monde neuf)."""
    fn, st = dp / "data/atelier/function", dp / "data/atelier/structure"
    charger = fn / "tuto_charger.mcfunction"
    if not charger.exists():
        return None
    v = re.search(r"#version tuto matches (\d+) run function atelier:tuto_preparer", charger.read_text(encoding="utf-8"))
    coins = {}
    for f in fn.glob("tuto_pose*.mcfunction"):
        for nom, x, y, z in re.findall(r"place template atelier:(tuto_\w+) (-?\d+) (-?\d+) (-?\d+)", f.read_text(encoding="utf-8")):
            coins[nom] = (int(x) - ORIGINE[0], int(y) - ORIGINE[1], int(z) - ORIGINE[2])
    if not v or set(coins) != set(STRUCTURES) or not all((st / f"{n}.nbt").exists() for n in STRUCTURES):
        return None
    blocs = {}
    for nom in STRUCTURES:
        blocs.update(lire_structure(st / f"{nom}.nbt", coins[nom]))
    reset = fn / "tuto_reset_suite.mcfunction"
    return int(v.group(1)), blocs, objets_poses(reset.read_text(encoding="utf-8") if reset.exists() else "")


def etat_cmd(e):
    return e[0] + ("[" + ",".join(f"{k}={v}" for k, v in e[1]) + "]" if e[1] else "")


def garde(e):
    """Ce que la case doit encore contenir pour qu'on la retouche. Marches, feuilles et barreaux se raccordent d'eux-memes a leurs voisins :
    pour les blocs de Minecraft, on compare le nom seul ; pour ceux du mod (levier tire, anneau tire), l'etat entier. L'herbe sous un bloc
    devient de la terre toute seule, et la terre a l'air libre de l'herbe : l'une vaut l'autre."""
    if e[0] in ("minecraft:grass_block", "minecraft:dirt"):
        return "#minecraft:dirt"
    return e[0] if e[0].startswith("minecraft:") or e[0] == "donjon:garde_corps" else etat_cmd(e)


def retouches(ancienne, parts, infos, numero, reset_suite=""):
    """Passer d'une pose deja faite a celle-ci sans tout reposer : seuls les blocs du gabarit qui ont change sont remplaces, la partie
    en cours reste (objets, ailes finies, perchoirs, coffres ouverts). Sans cela, la moindre correction ramene le joueur au Parvis et lui
    reprend ses objets (Luca, 20/12, en plein dans l'aile des Racines). {nom: texte}, plus la ligne a mettre en tete de tuto_charger."""
    vieille, avant, objets_avant = ancienne
    avant = {p: e for p, e in avant.items() if not tombe(avant, p)}       # ceux-la ne sont jamais restes dans le monde : leur case est vide
    # une cloche ou un coffre de la remise a zero qui change de place (l'ile du Relais descendue, 21/12) : on l'enleve de l'ancienne et on
    # le pose a la nouvelle, sinon il flotte et l'aile ne se finit plus avant la prochaine remise a zero
    objets_apres = objets_poses(reset_suite)
    deplaces = [f"execute if block {x} {y} {z} {re.split(r'[\[{]', etat)[0]} run setblock {x} {y} {z} minecraft:air"
                for (x, y, z), etat in sorted(objets_avant.items()) if (x, y, z) not in objets_apres]
    deplaces += [c for (x, y, z), etat in sorted(objets_apres.items()) if (x, y, z) not in objets_avant
                 for c in (f"setblock {x} {y} {z} minecraft:air", f"setblock {x} {y} {z} {etat}")]
    apres = {}
    for nom in STRUCTURES:
        apres.update(parts[nom])
    air = ("minecraft:air", ())
    changes = [p for p in set(avant) | set(apres) if avant.get(p, air) != apres.get(p, air)]

    def rang(p):
        """D'abord ce qui pendait et s'en va, puis les blocs pleins de bas en haut, enfin ce qui s'accroche a eux, de haut en bas."""
        if apres.get(p, air)[0] in ATTACHES:
            return 2, -p[1], p
        return (0, -p[1], p) if avant.get(p, air)[0] in ATTACHES else (1, p[1], p)

    ox, oy, oz = ORIGINE
    (x0, _, z0), (x1, _, z1) = bornes(parts)
    coins = f"{x0 + ox} {z0 + oz} {x1 + ox} {z1 + oz}"
    # seulement si le bloc est encore celui de l'ancienne pose : une planche deja brisee, un levier tire ne reviennent pas
    poses = [f"execute if block {p[0] + ox} {p[1] + oy} {p[2] + oz} {garde(avant.get(p, air))} "
             f"run setblock {p[0] + ox} {p[1] + oy} {p[2] + oz} {etat_cmd(apres.get(p, air))}" for p in sorted(changes, key=rang)]
    tranches = [poses[i:i + TRANCHE] for i in range(0, len(poses), TRANCHE)] or [[]]
    textes = {
        "tuto_retouche": tuto_logique._fichier(
            f"Le monde avait la pose {vieille} : on passe a {numero} sans tout reposer (la partie en cours reste).",
            f"scoreboard players set #version tuto {numero}", f"forceload add {coins}", f"schedule function atelier:tuto_retouche_2 {ATTENTE}t")}
    for i, tranche in enumerate(tranches):
        suite = [f"schedule function atelier:tuto_retouche_{i + 3} 2t"] if i + 1 < len(tranches) else [*deplaces, f"forceload remove {coins}"]
        textes[f"tuto_retouche_{i + 2}"] = tuto_logique._fichier(
            f"Les {len(changes)} blocs du gabarit qui ont change, tranche {i + 1} sur {len(tranches)}.", *tranche, *suite)
    return textes, f"execute if score #version tuto matches {vieille} run function atelier:tuto_retouche", len(changes)


def ecrire(save, parts, infos, exports=RACINE / "exports", garder_partie=True):
    dp = monde_atelier.datapack(save)
    ancienne = ancienne_pose(dp) if garder_partie else None
    structures = dp / "data/atelier/structure"
    structures.mkdir(parents=True, exist_ok=True)
    for nom, coin in places(parts):
        assert ecrire_structure(parts[nom], exports / f"{nom}.nbt") == coin
        (structures / f"{nom}.nbt").write_bytes((exports / f"{nom}.nbt").read_bytes())
    fn = dp / "data/atelier/function"
    fn.mkdir(parents=True, exist_ok=True)
    for ancien in fn.glob("tuto_*.mcfunction"):
        ancien.unlink()
    textes = fonctions(parts, infos)
    numero = version(parts, infos)
    if ancienne and ancienne[0] != numero:
        en_plus, ligne, n = retouches(ancienne, parts, infos, numero, textes["tuto_reset_suite"])
        textes.update(en_plus)
        lignes = textes["tuto_charger"].rstrip("\n").split("\n")
        lignes.insert(len(lignes) - 1, ligne)                           # avant le test qui repose tout
        textes["tuto_charger"] = "\n".join(lignes) + "\n"
        print(f"Retouche de la partie en cours : {n} blocs (pose {ancienne[0]} -> {numero})")
    for nom, texte in textes.items():
        (fn / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    for etiquette, valeur in (("minecraft/tags/function/tick", "atelier:tuto_tick"), ("minecraft/tags/function/load", "atelier:tuto_charger"),
                             ("donjon/tags/function/precepteur_mort", "atelier:tuto_boss_vaincu")):       # le mod l'appelle a sa mort
        chemin = dp / f"data/{etiquette}.json"
        chemin.parent.mkdir(parents=True, exist_ok=True)
        existantes = json.loads(chemin.read_text(encoding="utf-8"))["values"] if chemin.exists() else []
        chemin.write_text(json.dumps({"values": existantes + [v for v in (valeur,) if v not in existantes]}, indent=2), encoding="utf-8")
    return textes


def _sans_dispersion(data):
    data["GameRules"]["spawnRadius"] = type(data["GameRules"]["spawnRadius"])("0")


def options(infos):
    x, y, z, _ = infos["arrivee"]
    return {"couches": [("minecraft:air", 1)], "difficulte": 2, "mode_jeu": 3, "retoucher": _sans_dispersion,
            "apparition": (int(x) + ORIGINE[0], int(y) + ORIGINE[1], int(z) + ORIGINE[2])}


def main():
    ap = argparse.ArgumentParser(description="Le Cloitre des Trois Sceaux (donjon 4).")
    ap.add_argument("--monde", default=NOM_MONDE)
    ap.add_argument("--saves", default=str(SAVES))
    ap.add_argument("--tout-reposer", action="store_true", help="reposer tout le donjon (remise a zero) au lieu de retoucher la partie en cours")
    args = ap.parse_args()
    parts, infos = construire()
    save = monde_atelier.dossier_du_monde(args.monde, args.saves)
    existait = (save / "level.dat").exists()
    save = monde_atelier.trouver_ou_creer_monde(args.monde, args.saves, **options(infos))
    textes = ecrire(save, parts, infos, garder_partie=not args.tout_reposer)
    print(f"{'Monde mis a jour' if existait else 'Monde cree'} : {save}")
    print(f"{sum(len(p) for p in parts.values())} blocs, {len(textes)} fonctions, version {version(parts, infos)}")


if __name__ == "__main__":
    main()
