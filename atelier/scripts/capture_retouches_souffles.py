# [claude-build]
"""
capture_retouches_souffles.py - garde les retouches faites a la main, en jeu, sur la Tour des Souffles, AVANT de regenerer le monde.
Lit le monde (jeu ferme), compare chaque case de l'emprise a ce que son propre datapack y a pose, et ajoute les differences a
atelier/donjon/souffles_retouches.json ; donjon_souffles.py les repose par-dessus tout.
Ne sont PAS des retouches : les cases que le datapack change (courants, mecanismes, portes, pont), un etat qui bouge seul
(alimente, noye, raccords des garde-corps, distance des feuilles, rotation d'une roue a aubes) et l'eau qui coule.
  test-local/venv/Scripts/python.exe atelier/scripts/capture_retouches_souffles.py [--monde "<dossier du monde>"]
"""
import argparse
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import donjon_souffles as ds  # noqa: E402
import souffles_retouches  # noqa: E402
from lire_monde import Monde  # noqa: E402
from suspendu_outils import AIR, lire_structure  # noqa: E402

SEULS = ("powered", "waterlogged", "distance", "persistent", "open", "lit")
TERRES = ("minecraft:grass_block", "minecraft:dirt")             # le jeu change seul l'une en l'autre (herbe couverte, herbe qui gagne)


def meme(vu, voulu):
    if vu[0] in TERRES and voulu[0] in TERRES:
        return True
    if vu[0] != voulu[0]:
        return False
    if vu[0] == "minecraft:water":
        return True
    a, b = dict(vu[1]), dict(voulu[1])
    for k in b:                                                  # ce que le generateur fixe : le jeu ajoute ses valeurs par defaut
        if k in SEULS or ((vu[0] == "donjon:garde_corps" or vu[0].endswith("_pane")) and k in ("north", "south", "east", "west")):
            continue                                             # les raccords des garde-corps et des vitres : le jeu les calcule
        if vu[0] == "donjon:roue_aubes" and k in ("lancee", "elan", "phase"):
            continue                                             # une roue lancee par la Cape tourne puis s'arrete seule
        if a.get(k) != b[k]:
            return False
    return True


def cases_dynamiques(textes):
    """Les cases que le datapack change lui-meme ({fonction: texte}) : celles que vise un setblock ou un fill, hors le grand effacement
    d'avant la pose. On n'y cherche pas de retouches."""
    cases = set()
    nombre = r"(-?\d+) (-?\d+) (-?\d+)"
    for nom, texte in textes.items():
        if re.fullmatch(r"souffles_roue_clic_\d+", nom):              # un clic ne relance qu'une roue encore la : sa case reste a toi
            continue
        for m in re.finditer(rf"setblock {nombre} ", texte):
            cases.add(tuple(int(v) - ds.ORIGINE[i] for i, v in enumerate(m.groups())))
        if re.fullmatch(r"souffles_pose_(\d+|eau)", nom):             # les grands effacements d'avant la pose (l'eau d'abord, puis par tranches)
            continue
        for m in re.finditer(rf"fill {nombre} {nombre} ", texte):
            a = [int(v) - ds.ORIGINE[i % 3] for i, v in enumerate(m.groups())]
            cases |= {(x, y, z) for x in range(min(a[0], a[3]), max(a[0], a[3]) + 1) for y in range(min(a[1], a[4]), max(a[1], a[4]) + 1)
                      for z in range(min(a[2], a[5]), max(a[2], a[5]) + 1)}
    return cases


def rouvert_depuis_l_installation(save):
    """Vrai si le monde a ete ouvert puis ferme depuis la derniere installation de son datapack (sa derniere sauvegarde, level.dat, est alors
    plus recente que ses fonctions). Sinon ses blocs sont ceux d'une version plus ancienne que le datapack : les comparer prendrait l'ancien
    decor pour des retouches."""
    niveau = Path(save) / "level.dat"
    charger = Path(save) / "datapacks/atelier/data/atelier/function/souffles_charger.mcfunction"
    return niveau.exists() and charger.exists() and niveau.stat().st_mtime >= charger.stat().st_mtime


def differences(bloc, pose, dynamiques, cases):
    """{case: etat vu} pour les cases (hors `dynamiques`) ou le monde, lu par `bloc(case)`, differe de la `pose`."""
    trouve = {}
    for p in cases:
        if p in dynamiques:
            continue
        vu = bloc(p)
        if vu is not None and not meme(vu, pose.get(p, AIR)):
            trouve[p] = vu
    return trouve


def nouvelles_retouches(bloc, pose, gardees, dynamiques, cases):
    """Ce qui n'est ni la pose de ce monde, ni une retouche deja gardee. Un monde pose avant ces retouches a encore les blocs d'avant : ils
    sont a leur place, les garder effacerait les retouches (302 sur 304, a l'essai du 30/12 sur une Tour construite sans elles)."""
    return {p: b for p, b in differences(bloc, pose, dynamiques, cases).items() if p not in gardees or not meme(b, gardees[p])}


def pose_du_monde(save):
    """Ce qui a ete pose DANS CE MONDE : les structures de son datapack, aux places que disent ses fonctions de pose (gabarit)."""
    dp = Path(save) / "datapacks/atelier/data/atelier"
    pose = {}
    fonctions = sorted((dp / "function").glob("souffles_pose_[0-9]*.mcfunction"), key=lambda f: int(f.stem.rsplit("_", 1)[1]))
    for f in fonctions:
        for m in re.finditer(r"place template atelier:([a-z_0-9]+) (-?\d+) (-?\d+) (-?\d+)", f.read_text(encoding="utf-8")):
            coin = tuple(int(v) - ds.ORIGINE[i] for i, v in enumerate(m.groups()[1:]))
            pose.update(lire_structure(dp / "structure" / f"{m.group(1)}.nbt", coin))
    return pose


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--monde", default=str(ds.SAVES / ds.NOM_MONDE))
    args = ap.parse_args()
    if not rouvert_depuis_l_installation(args.monde):
        print("Rien a capturer : ce monde n'a pas ete ouvert depuis la derniere installation de son datapack (ses blocs sont encore ceux de "
              "la version d'avant). Les retouches deja gardees ne changent pas.")
        return
    pose = pose_du_monde(args.monde)
    if not pose:
        sys.exit("Le datapack du monde n'a pas de fonctions de pose : impossible de savoir ce qui y a ete pose.")
    gardees = souffles_retouches.charger()
    # les cases que changent les fonctions DE CE MONDE (pas celles de la version qu'on s'apprete a poser)
    fonctions = Path(args.monde) / "datapacks/atelier/data/atelier/function"
    dynamiques = cases_dynamiques({f.stem: f.read_text(encoding="utf-8") for f in fonctions.glob("souffles_*.mcfunction")})
    monde = Monde(args.monde)
    o = ds.ORIGINE
    (x0, y0, z0), (x1, y1, z1) = ds.BORNES
    cases = ((x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1))
    nouvelles = nouvelles_retouches(lambda p: monde.bloc(p[0] + o[0], p[1] + o[1], p[2] + o[2]), pose, gardees, dynamiques, cases)
    souffles_retouches.enregistrer({**gardees, **nouvelles})
    par_nom = {}
    for b in nouvelles.values():
        par_nom[b[0]] = par_nom.get(b[0], 0) + 1
    print(f"{len(nouvelles)} nouvelle(s) retouche(s) ; {len({**gardees, **nouvelles})} gardee(s) -> {souffles_retouches.FICHIER}")
    print("par bloc :", dict(sorted(par_nom.items(), key=lambda kv: -kv[1])[:15]))


if __name__ == "__main__":
    main()
