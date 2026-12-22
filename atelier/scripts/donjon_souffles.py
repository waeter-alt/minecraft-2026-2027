# [claude-build]
"""
donjon_souffles.py - la Tour des Souffles (donjon 3), version 1 : du Parvis a la salle des soufflets, jouee depuis l'entree.
Plan : atelier/docs/donjon_souffles_plan.md ; dossier de conception : atelier/docs/donjon_3/ (hors git).
Ce script cree le monde « Tour des Souffles » s'il n'existe pas (monde vide, les iles dans le ciel), sinon ne met a jour que son
datapack : le monde se repose de lui-meme a la prochaine ouverture quand quelque chose a change, sans aucune commande. Un monde n'est
jamais recree ni renomme ; les retouches faites en jeu se capturent d'abord (capture_retouches_souffles.py, jeu ferme).
  test-local/venv/Scripts/python.exe atelier/scripts/donjon_souffles.py [--monde "Tour des Souffles"] [--saves <dossier>] [--zip]
Remise a zero en jeu : /function atelier:souffles_reset ; reposer : /scoreboard players set #version souffles 0 puis /reload.
"""
import argparse
import json
import math
import sys
import zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import monde_atelier  # noqa: E402
import souffles_aile_a  # noqa: E402
import souffles_aile_b  # noqa: E402
import souffles_aile_c  # noqa: E402
import souffles_couronne  # noqa: E402
import souffles_etage1  # noqa: E402
import souffles_etage2  # noqa: E402
import souffles_etage3  # noqa: E402
import souffles_logique  # noqa: E402
import souffles_pied  # noqa: E402
import souffles_puits as puits  # noqa: E402
import souffles_retouches  # noqa: E402
from suspendu_outils import AIR, ecrire_structure  # noqa: E402

RACINE = Path(__file__).resolve().parent.parent
SAVES = RACINE.parent / "mod/run/client/saves"
NOM_MONDE = "Tour des Souffles"
ORIGINE = (0, 190, 0)                       # monde = gabarit + ORIGINE : les nuages du jeu (y 192) passent sous le bassin
BORNES = ((-144, -26, -84), (100, 122, 96))  # l'emprise videe avant chaque pose (gabarit) ; l'aile A va jusqu'a x 93, l'aile B jusqu'a x -141
STRUCTURES = ("souffles_puits", "souffles_pied", "souffles_etage1", "souffles_etage2", "souffles_etage3", "souffles_aile_a", "souffles_aile_b",
              "souffles_aile_c", "souffles_couronne", "souffles_nuages")
# les eaux sous le seuil de chute, vues de dessus (x0, z0, x1, z1) : le bassin en trois boites, le pertuis et le bassin de la poterne,
# les deux fosses des soufflets, le bassin de la Fosse et la salle noyee de la Roue Maitresse ; le rattrapage les epargne. Aucune colonne
# de vide n'y entre : qui rate le saut au-dessus du gouffre est rattrape, il ne tombe pas dans la salle noyee.
BASSIN = ((-17, -8, 17, 8), (-8, -17, 8, 17), (-12, -12, 12, 12), (-14, -10, 14, 10), (-10, -14, 10, 14), (-3, 15, 3, 35),
          (-51, -15, -40, -4), (-51, 4, -40, 15), *souffles_aile_b.EAUX)
CHUTE = 17                                  # les pieds sous le haut de ce bloc, hors du bassin : on a manque son perchoir
CHUTE_LIBRE = -36                           # mais en plein vol on ne revient que sous la mer de nuages (Luca, 12/12 : une chute plus longue)
PLANTES = ("donjon:parterre", "donjon:cerisier_grappe", "donjon:lierre_rideau", "donjon:racines_pendantes", "minecraft:vine")


def monde(p):
    return tuple(ORIGINE[i] + p[i] for i in range(3))


def txt(p):
    return " ".join(str(v) for v in monde(p))


def construire():
    """({structure: {(x, y, z): etat}}, infos) en coordonnees du gabarit."""
    blocs, infos = puits.construire()
    pied, nuages = souffles_pied.construire(blocs, infos)
    etage1 = souffles_etage1.construire(pied, infos)
    etage2 = souffles_etage2.construire(pied, infos)
    etage3 = souffles_etage3.construire(blocs, infos)
    aile_a = souffles_aile_a.construire(blocs, tout({"p": blocs, "d": pied, "1": etage1, "2": etage2, "3": etage3, "n": nuages}), infos)
    aile_b = souffles_aile_b.construire(pied, tout({"p": blocs, "d": pied, "1": etage1, "2": etage2, "3": etage3, "a": aile_a, "n": nuages}), infos)
    aile_c = souffles_aile_c.construire(blocs, tout({"p": blocs, "d": pied, "1": etage1, "2": etage2, "3": etage3, "a": aile_a, "b": aile_b,
                                                     "n": nuages}), infos)
    couronne = souffles_couronne.construire(blocs, infos)
    infos.update(bassin=BASSIN, chute=CHUTE, chute_libre=CHUTE_LIBRE)
    parts = {"souffles_puits": blocs, "souffles_pied": pied, "souffles_etage1": etage1, "souffles_etage2": etage2, "souffles_etage3": etage3,
             "souffles_aile_a": aile_a, "souffles_aile_b": aile_b,
             "souffles_aile_c": aile_c, "souffles_couronne": couronne, "souffles_nuages": nuages}
    # les points ou l'on arrive restent degages : on y ote les plantes
    for x, y, z, _ in [infos["arrivee"]] + [p["perche"] for p in infos["plateformes"].values()]:
        for part in parts.values():
            for dy in (0, 1):
                p = (math.floor(x), math.floor(y) + dy, math.floor(z))
                if part.get(p, AIR)[0].startswith(PLANTES):
                    del part[p]
    retouches = souffles_retouches.charger()                  # les retouches faites en jeu : posees en dernier, par-dessus tout
    if retouches:
        parts["souffles_retouches"] = retouches
    fusion = tout(parts)                                       # les garde-corps se joignent d'une structure a l'autre
    puits.raccorder(fusion)
    for part in parts.values():
        for p in part:
            if part[p][0] == "donjon:garde_corps":
                part[p] = fusion[p]
    return parts, infos


def tout(parts):
    blocs = {}
    for part in parts.values():
        blocs.update(part)
    return blocs


def places(parts):
    """[(structure, coin dans le gabarit)] dans l'ordre de pose."""
    return [(nom, tuple(min(p[i] for p in parts[nom]) for i in range(3))) for nom in (*STRUCTURES, "souffles_retouches") if nom in parts]


def _fonctions(parts, infos, numero):
    return souffles_logique.fonctions(infos, places(parts), BORNES, numero, txt, monde)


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


def ecrire(save, parts, infos, exports=RACINE / "exports"):
    dp = monde_atelier.datapack(save)
    structures = dp / "data/atelier/structure"
    for nom, coin in places(parts):
        assert ecrire_structure(parts[nom], exports / f"{nom}.nbt") == coin
        (structures / f"{nom}.nbt").write_bytes((exports / f"{nom}.nbt").read_bytes())
    fn = dp / "data/atelier/function"
    for ancien in fn.glob("souffles_*.mcfunction"):           # le menage d'abord : Windows ignore la casse
        ancien.unlink()
    textes = fonctions(parts, infos)
    for nom, texte in textes.items():
        (fn / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    perte = dp / "data/minecraft/loot_table/entities/breeze.json"            # la Brise de la salle des Deux Souffles ne laisse aucune tige
    perte.parent.mkdir(parents=True, exist_ok=True)
    perte.write_text(json.dumps({"type": "minecraft:entity", "pools": []}, indent=2), encoding="utf-8")
    for etiquette, valeur in (("minecraft/tags/function/tick", "atelier:souffles_tick"), ("minecraft/tags/function/load", "atelier:souffles_charger"),
                             ("donjon/tags/function/seraphin_mort", "atelier:souffles_seraphin_mort"),     # le mod les appelle a leur mort
                             ("donjon/tags/function/roc_mort", "atelier:souffles_roc_mort")):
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
            "apparition": tuple(int(v) for v in monde((int(x), int(y), int(z))))}


def verifier_avant_repose(save, capturees):
    """Un monde deja ouvert peut porter des retouches faites en jeu, qu'une nouvelle pose effacerait : on les capture d'abord."""
    if (Path(save) / "region").exists() and not capturees:
        sys.exit("Ce monde a deja ete ouvert. Jeu ferme, garde d'abord les retouches faites en jeu :\n"
                 f'  capture_retouches_souffles.py --monde "{save}"\npuis relance avec --retouches-capturees.')


def main():
    ap = argparse.ArgumentParser(description="La Tour des Souffles, version 1.")
    ap.add_argument("--monde", default=NOM_MONDE)
    ap.add_argument("--saves", default=str(SAVES))
    ap.add_argument("--zip", action="store_true")
    ap.add_argument("--retouches-capturees", action="store_true", help="les retouches du monde deja ouvert ont ete capturees")
    args = ap.parse_args()
    save = monde_atelier.dossier_du_monde(args.monde, args.saves)
    existait = (save / "level.dat").exists()
    verifier_avant_repose(save, args.retouches_capturees)
    parts, infos = construire()                              # apres la capture : les retouches gardees en font partie
    save = monde_atelier.trouver_ou_creer_monde(args.monde, args.saves, **options(infos))
    textes = ecrire(save, parts, infos)
    print(f"{'Monde mis a jour' if existait else 'Monde cree'} : {save}")
    print(f"{sum(len(p) for p in parts.values())} blocs, {len(textes)} fonctions, version {version(parts, infos)}")
    if args.zip:
        monde_atelier.zipper_monde(save, args.monde, RACINE / "mondes", **options(infos))


if __name__ == "__main__":
    main()
