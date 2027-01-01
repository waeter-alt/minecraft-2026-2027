"""Recalcule la hauteur du sol des plans qui l'annoncent mal (interregne/ancres_sol.txt).

Structurize pose un plan d'apres son repere « groundlevel » ; sans repere, il suppose le sol un bloc sous la hutte. Des
plans de MineColonies n'ont pas de repere alors que leur hutte est sur un perron : poses sur du plat, ils creusaient un
fosse d'un ou deux blocs tout autour d'eux (l'hotel de ville Medieval Spruce, l'hopital, la scierie).

Pour chaque batiment, on lit le contour a tous ses niveaux et on garde la hauteur qui fait le moins de marches
avec le terrain plat autour. Une seule valeur par batiment : elle ne doit pas changer quand on l'ameliore.

Usage, depuis mod/ : python -X utf8 tools/ancres_sol.py      (a relancer si le jar de MineColonies ou nos plans changent)
"""
import collections
import glob
import gzip
import io
import json
import re
import zipfile
from multiprocessing import Pool
from pathlib import Path

import nbtlib
import numpy as np

JAR = glob.glob("libs/minecolonies-*.jar")[0]
RES = Path("src/main/resources")
SORTIE = RES / "interregne" / "ancres_sol.txt"
SOL = {"grass_block", "dirt", "coarse_dirt", "podzol", "rooted_dirt", "dirt_path", "sand", "gravel", "farmland", "red_sand",
       "mycelium", "clay", "snow_block", "moss_block", "blocksolidsubstitution"}
DECOR = ("grass", "fern", "flower", "torch", "snow", "poppy", "dandelion", "tulip", "fence", "lantern", "leaves", "bush",
         "rose", "lily", "peony", "lilac", "vine", "sapling")
AIR, TEL_QUEL, TERRE, BATI, EAU = range(5)


def genre(nom):
    if nom in ("air", "cave_air"):
        return AIR
    if nom == "water":
        return EAU
    if nom == "blocksubstitution":
        return TEL_QUEL
    if nom in SOL:
        return TERRE
    return AIR if any(d in nom for d in DECOR) else BATI


def lire(source):
    if source.startswith("jar:"):
        with zipfile.ZipFile(JAR) as z:
            brut = z.read(source[4:])
    else:
        brut = Path(source).read_bytes()
    r = nbtlib.File.parse(io.BytesIO(gzip.decompress(brut)))
    sx, sy, sz = (int(r["size_" + a]) for a in "xyz")
    a = np.asarray(r["blocks"], dtype=np.int64) & 0xFFFFFFFF
    b = np.empty(len(a) * 2, np.int64)
    b[0::2], b[1::2] = a >> 16, a & 0xFFFF
    b = b[: sx * sy * sz].reshape(sy, sz, sx)
    hutte = r.get("optional_data", {}).get("structurize", {}).get("primary_offset")
    if not hutte:
        return None
    hy = int(hutte["y"])
    repere = None
    for te in r["tile_entities"]:
        for t in te.get("blueprintDataProvider", {}).get("posTagMap", []):
            if repere is None and any(str(n.get("tagName")) == "groundlevel" for n in t["tagNameList"]):
                repere = -int(t["tagPos"]["y"])
    g = np.array([genre(str(p["Name"]).split(":")[1]) for p in r["palette"]])[b]
    # Le contour : les cases que le plan change vraiment, vues du dehors. Une colonne « tel quel » jusqu'a la hutte garde
    # le terrain du monde : on la traverse
    haut = min(hy, sy - 1)
    intacte = (g[: haut + 1] == TEL_QUEL).all(axis=0)
    file = [(z, x) for z in range(sz) for x in range(sx) if z in (0, sz - 1) or x in (0, sx - 1)]
    vues = set(file)
    tour = []
    while file:
        z, x = file.pop()
        if intacte[z, x]:
            for c in ((z + 1, x), (z - 1, x), (z, x + 1), (z, x - 1)):
                if 0 <= c[0] < sz and 0 <= c[1] < sx and c not in vues:
                    vues.add(c)
                    file.append(c)
            continue
        y = 0
        while y < sy and g[y, z, x] != AIR:
            y += 1
        tour.append((int(g[y - 1, z, x]) if y else AIR, hy - (y - 1)))
    return source, repere, tour


def cout(tour, ancre):
    """Marches entre un terrain plat, ancre blocs sous la hutte, et le bord du plan."""
    n = 0
    for quoi, bas in tour:
        if bas > ancre:
            n += min(bas - ancre, 4)
        elif bas < ancre and quoi == TERRE:
            n += min(ancre - bas, 4)
    return n


def suspendus(noms):
    """Decors et champs dont la rangee du bas est toute « tel quel » : leur sol est cette rangee. Sans ca, le jeu prend celle
    d'en dessous et le decor flotte un bloc au-dessus de l'herbe (marche, mausolee et champs de Fortress)."""
    lignes = []
    with zipfile.ZipFile(JAR) as z:
        for n in sorted(z.namelist()):
            m = re.fullmatch(r"blueprints/minecolonies/([^/]+)/((?:decorations|infrastructure)/.+?)[1-5]?\.blueprint", n)
            if not m or m[1] not in noms:
                continue
            r = nbtlib.File.parse(io.BytesIO(gzip.decompress(z.read(n))))
            sx, sy, sz = (int(r["size_" + a]) for a in "xyz")
            a = np.asarray(r["blocks"], dtype=np.int64) & 0xFFFFFFFF
            b = np.stack((a >> 16, a & 0xFFFF), 1).ravel()[: sx * sy * sz].reshape(sy, sz, sx)
            g = np.array([genre(str(p["Name"]).split(":")[1]) for p in r["palette"]])[b]
            bas = int(r["optional_data"]["structurize"]["primary_offset"]["y"])
            if bas == 0 and sy > 1 and (g[0] == TEL_QUEL).all() and np.isin(g[1], (TERRE, BATI)).mean() > 0.5:
                lignes.append("%s|%s\t0" % (noms[m[1]], "/".join(m[2].split("/")[-2:])))
                print(lignes[-1], "(suspendu)")
    return lignes


def main():
    sources = {}
    with zipfile.ZipFile(JAR) as z:
        noms = {n.split("/")[2]: json.loads(z.read(n))["name"] for n in z.namelist() if re.fullmatch(r"blueprints/minecolonies/[^/]+/pack.json", n)}
        for n in z.namelist():
            m = re.fullmatch(r"blueprints/minecolonies/([^/]+)/(.+?)([1-5])\.blueprint", n)
            if m and m[1] in noms and not re.search(r"(^|/)(walls|decorations|infrastructure)/", m[2]):
                sources[noms[m[1]], m[2], m[3]] = "jar:" + n
    for f in RES.glob("interregne_*/**/*.blueprint"):
        p = f.relative_to(RES).as_posix().split("/", 2)
        m = re.fullmatch(r"(.+?)([1-5])\.blueprint", p[2])
        if m and p[1] in noms:
            sources[noms[p[1]], m[1], m[2]] = f.as_posix()
    base = RES / "blueprints/interregne/interregne"
    for f in base.glob("**/*.blueprint"):
        m = re.fullmatch(r"(.+?)([1-5])\.blueprint", f.relative_to(base).as_posix())
        if m:
            sources[json.loads((base / "pack.json").read_text("utf8"))["name"], m[1], m[2]] = f.as_posix()

    with Pool(6) as p:
        plans = {r[0]: r for r in p.imap_unordered(lire, sources.values(), 16) if r}
    batiments = collections.defaultdict(dict)
    for (pack, chemin, niveau), s in sources.items():
        if s in plans:
            # Le jeu ne connait que le nom du plan et son dossier : voir AncreSol.cle
            batiments[pack + "|" + "/".join(chemin.split("/")[-2:])][niveau] = plans[s]
    lignes = []
    for cle, niveaux in sorted(batiments.items()):
        actuel = next((r[1] for r in niveaux.values() if r[1] is not None), 1)
        tours = [r[2] for r in niveaux.values()]
        if any(q == EAU for t in tours for q, _ in t):
            continue
        choix = {a: sum(cout(t, a) for t in tours) for a in range(0, 13)}
        avant = sum(cout(t, actuel) for t in tours)
        mieux = min(choix, key=lambda a: (choix[a], abs(a - actuel)))
        cases = max(1, sum(map(len, tours)))
        if mieux != actuel and avant - choix[mieux] >= 0.35 * cases and choix[mieux] <= 0.35 * cases:
            lignes.append("%s\t%d" % (cle, mieux))
            print(cle, actuel, "->", mieux, "marches par case %.2f -> %.2f" % (avant / cases, choix[mieux] / cases))
    lignes += suspendus(noms)
    lignes.sort()
    SORTIE.parent.mkdir(parents=True, exist_ok=True)
    SORTIE.write_text("\n".join(lignes) + "\n", "utf8", newline="\n")
    print(len(batiments), "batiments,", len(lignes), "corriges")


if __name__ == "__main__":
    main()
