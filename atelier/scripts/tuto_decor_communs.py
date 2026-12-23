# [claude-build]
"""tuto_decor_communs.py - les lieux communs du Cloitre, ou les trois themes se rejoignent : le Parvis, le Preau, la Cour d'Armes, le Belvedere.
Chaque cote prend le theme de l'aile qu'il touche, et les themes se melangent par plaques la ou ils se rencontrent. Au milieu, trois rubans
(des racines, du cuivre, du bleu ciel) vont des portes a la stele ; une racine, une conduite et une voile s'y rejoignent.
Regles et cases reservees : tuto_decor.py."""
import math

import tuto_decor_racines as R
import tuto_decor_souffles as V
import tuto_decor_station as T
from suspendu_outils import AIR, S, h01
from tuto_decor import ATTACHES, VERS, dalle, degrade, escalier, feuilles, lisse, lumiere

BLONDE, GRES, CALCITE, QUARTZ = V.BLONDE, S("smooth_sandstone"), V.CALCITE, V.QUARTZ
CUIVRE, VERDET, CIEL = T.CUIVRE, T.VERDET, V.CIEL
MARGELLE = S("donjon:margelle_blanche", type="bottom", waterlogged=False)
SOLS = {"racines": [R.MOUSSE, R.PAVE_MOUSSU, R.PAVE_MOUSSU, S("mossy_stone_bricks"), S("stone_bricks"), S("andesite")],
        "station": [T.CARREAUX, T.CARREAUX, S("prismarine_bricks"), T.CARREAUX, QUARTZ, T.CARREAUX],
        "souffles": [QUARTZ, CALCITE, QUARTZ, CIEL, QUARTZ, CALCITE],
        "parvis": [BLONDE, BLONDE, BLONDE, S("cut_sandstone"), BLONDE, BLONDE]}
ROCHES = {"racines": R.ROCHE, "station": [S("bricks"), *T.ARDOISE, S("deepslate"), S("deepslate")], "souffles": V.ROCHE, "parvis": V.ROCHE}
FLEURS = {"racines": [S("fern"), S("short_grass")], "souffles": V.FLEURS, "parvis": [S("short_grass"), S("cornflower"), S("allium"), S("azure_bluet")]}


def theme(x, z, g, flou=0.5, e=3.0):
    """Le theme d'une case autour du Preau : Racines vers -x, Station vers +x, Souffles vers -z, pierre blonde vers le Parvis ; par plaques."""
    m = max(abs(x), abs(z), 1)
    s = {"racines": -x / m, "station": x / m, "souffles": -z / m, "parvis": 0.9 * z / m}
    return max(s, key=lambda k: s[k] + flou * (2 * lisse(x, 0, z, e, g + ord(k[0])) - 1))


def sol(nom, x, y, z, g):
    pal = SOLS[nom]
    if nom == "station":
        return QUARTZ if x % 4 == 0 or z % 4 == 0 else pal[int(h01(x, y, z, g) * 4)]
    if nom == "souffles":
        return CIEL if (x + z) % 4 == 0 and (x - z) % 4 == 0 else [QUARTZ, CALCITE, QUARTZ, QUARTZ, BLONDE, QUARTZ][int(h01(x, y, z, g) * 6)]
    return degrade((x, y, z), pal, 0.5, g, e=2.8, flou=0.7)


# ------------------------------------------------------------------------------------ le Preau
def rubans():
    """Les trois rubans du sol, des portes jusqu'a la tresse qui entoure la fontaine : {(x, z): bloc}."""
    cases = {}
    for x in range(-15, -5):
        zz = round(1.3 * math.sin(x * 0.75))
        cases[(x, zz)] = cases[(x, zz + (1 if x % 3 else -1))] = R.ECORCE
    for x in range(6, 16):
        zz = 0 if x > 12 else 1 if x > 8 else 0
        cases[(x, zz)] = CUIVRE
        cases[(x, zz - 1)] = VERDET if x % 4 else CUIVRE
        if x in (9, 13):
            cases[(x, 1 - zz)] = CUIVRE
    for z in range(-15, -5):
        ecart = 2 if -11 <= z <= -6 else 1
        for s in (-1, 1):
            cases[(s * ecart, z)] = CIEL
        if z == -11:
            cases[(-1, z)] = cases[(1, z)] = CIEL
    for z in range(6, 16):                                                 # de la porte du Parvis, une allee claire
        for x in (-1, 0, 1):
            cases[(x, z)] = (R.ECORCE, CIEL, CUIVRE)[x + 1] if z % 3 == 0 else QUARTZ
    trois = (R.ECORCE, CUIVRE, CIEL)
    for x in range(-6, 7):
        for z in range(-6, 7):
            r = math.hypot(x, z)
            if 4.3 <= r < 6.1:
                k = int((math.degrees(math.atan2(z, x)) % 360) / 40 + (0 if r < 5.2 else 1.0))
                cases[(x, z)] = trois[k % 3] if r < 5.2 or k % 2 else QUARTZ
    return cases


def preau(d):
    d.aile = "tuto_parvis"
    traces = rubans()
    for x in range(-15, 16):
        for z in range(-15, 16):
            m = max(abs(x), abs(z))
            t = theme(x, z, 1000)
            if d.ou.get((x, 0, z)) == "tuto_parvis":
                d.changer((x, 0, z), traces.get((x, z)) or sol(t, x, 0, z, 1010))
            if m == 11:
                colonne(d, x, z, theme(x, z, 1020, 0.3))
            if m >= 12:
                galerie(d, x, z, m, theme(x, z, 1030, 0.3))
            if m == 15:
                mur(d, x, z, theme(x, z, 1040, 0.35))
    for x, z in ((-2, 1), (2, 1), (1, -2), (-1, 2)):                       # la fontaine, eclairee du fond
        d.changer((x, -1, z), T.MER)
    # des plantes dans les coins de la galerie, du cote des racines et des jardins
    for x in range(-14, 15):
        for z in range(-14, 15):
            if min(abs(x), abs(z)) > 8 and max(abs(x), abs(z)) in (13, 14):
                t = theme(x, z, 1000)
                if t in ("racines", "souffles") and h01(x, 1, z, 1050) < 0.45:
                    d.changer((x, 0, z), R.MOUSSE if t == "racines" else V.HERBE)
                    if d.lire((x, 0, z))[0] in ("minecraft:moss_block", "minecraft:grass_block"):
                        d.poser((x, 1, z), FLEURS[t][int(h01(x, 2, z, 1051) * len(FLEURS[t]))])
    rencontre(d)
    for x, z in ((-5, 5), (5, 5), (-6, -2), (6, -2)):                     # le Belvedere fait de l'ombre au milieu de la cour
        d.poser((x, 4, z), lumiere(13))
    dehors_preau(d)


def colonne(d, x, z, t):
    for y in range(1, 6):
        if t == "station":
            etat = VERDET if y in (1, 5) else V.PILIER
        elif t == "racines":
            etat = S("oak_log", axis="y") if y < 5 else S("stripped_oak_log", axis="y")
        else:
            etat = V.COLONNE
        d.changer((x, y, z), etat)
    axe = "x" if abs(z) == 11 else "z"
    d.changer((x, 6, z), {"racines": S("oak_log", axis=axe), "station": VERDET, "souffles": QUARTZ, "parvis": CUIVRE}[t])


def galerie(d, x, z, m, t):
    """Le plafond de la galerie, et le toit qu'on voit d'en haut."""
    long_ = x if abs(z) >= abs(x) else z
    if m < 15:
        poutre = long_ % 4 == 0
        d.changer((x, 6, z), {"racines": S("oak_log", axis="z" if abs(z) >= abs(x) else "x") if poutre else R.PLANCHER[int(h01(x, 0, z, 1060) * 5)],
                              "station": (T.MER if long_ % 8 == 4 and m == 13 else VERDET) if poutre else T.tache(T.ARDOISE, (x, 6, z), 2, 1061),
                              "souffles": S("donjon:dalle_lumineuse") if long_ % 6 == 0 and m == 13 else CIEL if not poutre else QUARTZ,
                              "parvis": S("donjon:dalle_lumineuse") if long_ % 6 == 3 and m == 13 else BLONDE}[t])
        if t in ("racines", "souffles") and h01(x, 5, z, 1062) < 0.14:
            d.rideau(x, 5, z, 1 + int(h01(x, 6, z, 1063) * 2), (R.PENDANTE if h01(x, 7, z, 1064) < 0.6 else R.LIERRE) if t == "racines" else V.GRAPPE)
    vers = VERS[(-1 if x > 0 else 1, 0) if abs(x) > abs(z) else (0, -1 if z > 0 else 1)]
    h = h01(x, 8, z, 1065)
    if m in (12, 13, 14):                                                  # un toit en pente douce, qui monte vers le mur
        haut = {12: 0, 13: 0, 14: 1}[m]
        if t == "racines":
            d.poser((x, 7, z), R.MOUSSE if h < 0.6 else V.HERBE)
            if haut or lisse(x, 1, z, 2.5, 1066) > 0.55:
                d.poser((x, 8, z), V.HERBE if h < 0.7 else S("fern"))
                if h < 0.3:
                    d.poser((x, 9, z), FLEURS[t][int(h01(x, 9, z, 1068) * 2)])
            elif h01(x, 7, z, 1069) < 0.35:
                d.poser((x, 8, z), S("fern") if h < 0.3 else S("short_grass"))
        elif t == "station":
            d.poser((x, 7, z), VERDET if haut else escalier("waxed_oxidized_cut_copper", VERS[(1 if x > 0 else -1, 0) if abs(x) > abs(z) else (0, 1 if z > 0 else -1)])
                    if m == 12 else VERDET)
        elif t == "souffles":
            d.poser((x, 7, z), V.HERBE if m == 13 else QUARTZ)
            if m == 13:
                d.poser((x, 8, z), V.FLEURS[int(lisse(x, 2, z, 2.5, 1067) * 0.999 * 4)] if h < 0.7 else S("short_grass"))
        else:
            d.poser((x, 7, z), GRES if m == 13 else BLONDE if m == 14 else dalle("smooth_sandstone"))
    elif m == 15:
        d.changer((x, 7, z), {"racines": S("mossy_stone_bricks"), "station": VERDET, "souffles": QUARTZ, "parvis": BLONDE}[t])
        if t == "racines" and h < 0.55:
            d.poser((x, 8, z), S("mossy_stone_bricks") if h < 0.25 else dalle("mossy_stone_brick"))
        elif t == "station" and long_ % 2 == 0:
            d.poser((x, 8, z), dalle("waxed_oxidized_cut_copper"))
        elif t in ("souffles", "parvis"):
            d.poser((x, 8, z), QUARTZ if long_ % 4 == 0 else MARGELLE)


def mur(d, x, z, t):
    """Le mur du Preau : la meme matiere dedans et dehors, plus sombre en bas."""
    for y in range(1, 7):
        p = (x, y, z)
        if d.ou.get(p) != "tuto_parvis":                                   # un couloir a pris la place
            continue
        if t == "racines":
            etat = degrade(p, R.MUR, 0.15 + 0.12 * y, 1070)
        elif t == "station":
            etat = T.PLINTHE if y == 1 else QUARTZ if y == 2 else T.azulejo(p, T.dedans_de(p, (-15, 0, -15, 15, 0, 15))) if y == 3 else T.tache(T.TERRE_CUITE, p, 2.2, 1071)
        else:
            long_ = x if abs(z) == 15 else z
            etat = QUARTZ if y in (1, 6) else CIEL if t == "souffles" and long_ % 4 in (1, 2) and 2 < y < 6 else degrade(p, [CALCITE, BLONDE, BLONDE, BLONDE, GRES], 0.5, 1072)
        d.changer(p, etat)


def racine(d, points, epais):
    """Une racine continue, le long d'une courbe de Bezier : ses blocs se touchent par les faces, elle est double jusqu'a `epais` (0 a 1)."""
    avant = None
    for i in range(61):
        s = i / 60
        c = [sum(k * (1 - s) ** (3 - j) * s ** j * q[a] for j, (k, q) in enumerate(zip((1, 3, 3, 1), points))) for a in range(3)]
        p = tuple(round(v) for v in c)
        if avant:
            q = list(avant)
            for a in (1, 0, 2):                                            # d'un bloc au suivant, un pas a la fois
                while q[a] != p[a]:
                    q[a] += 1 if p[a] > q[a] else -1
                    d.poser(tuple(q), R.ECORCE)
        d.poser(p, R.ECORCE)
        if s < epais:
            d.poser((p[0], p[1] - 1, p[2]), R.ECORCE)
        avant = p


def rencontre(d):
    """Au-dessus de la stele, une racine venue de la gauche, une conduite venue de la droite et deux voiles tombees du Belvedere se rejoignent
    autour d'un coeur bleu."""
    racine(d, ((-12, 7, 3), (-9, 15, 3), (-2, 12, 0), (-1, 6, 0)), 0.45)
    racine(d, ((-13, 7, -4), (-11, 11, -4), (-8, 10, 0), (-6, 11, 1)), 0.2)
    d.boule((-10, 12.6, 2), 2.7, 1.5, 2.5, [feuilles("oak"), feuilles("azalea")], 1080, creux=0.3)
    d.boule((-5.5, 13, 1), 2.2, 1.3, 1.9, [feuilles("oak"), feuilles("azalea")], 1081, creux=0.3)
    for x, z, n in ((-10, 3, 2), (-8, 2, 3), (-6, 2, 2), (-5, 1, 3), (-4, 1, 2), (-9, -2, 2)):
        bas = [y for y in range(7, 16) if d.lire((x, y, z)) == R.ECORCE]
        if bas:
            d.rideau(x, bas[0] - 1, z, n, R.PENDANTE if x % 2 else R.LIERRE)
    for y in range(7, 10):
        d.poser((12, y, 0), S("waxed_copper_block"))
    d.poser((12, 10, 0), S("waxed_chiseled_copper"))
    for x in range(2, 12):
        d.poser((x, 10, 0), T.conduite("bride" if x % 4 == 0 else "droit", "east"))
    d.poser((1, 10, 0), S("waxed_chiseled_copper"))
    for y in (9, 8, 7, 6):
        d.poser((1, y, 0), S("waxed_copper_block"))
    d.poser((0, 6, 0), V.COEUR)
    d.poser((0, 7, 0), V.TOILE_BLEUE)
    for i in range(2 * 12):                                                # les deux voiles tournent l'une autour de l'autre, comme prises dans un souffle
        y, tour = 19.4 - i / 2, i * 0.36
        ecart = 0.55 + 0.75 * min(1, (y - 6.5) / 6)
        for s, toile in ((0, V.TOILE), (math.pi, V.TOILE_BLEUE)):
            d.poser((round(ecart * math.cos(tour + s)), int(y), round(ecart * math.sin(tour + s))), toile)


def dehors_preau(d):
    vers = {(1, 0): "west", (-1, 0): "east", (0, 1): "north", (0, -1): "south"}
    for x in range(-17, 18):
        for z in range(-17, 18):
            m = max(abs(x), abs(z))
            if m not in (16, 17):
                continue
            t = theme(x, z, 1040, 0.35)
            a, b = (1 if x > 0 else -1, 0) if abs(x) > abs(z) else (0, 1 if z > 0 else -1)
            long_ = z if a else x
            if m == 16:                                                    # la corniche
                d.poser((x, 7, z), {"racines": escalier("mossy_stone_brick", vers[(a, b)], haut=True), "station": escalier("waxed_oxidized_cut_copper", vers[(a, b)], haut=True),
                                    "souffles": escalier("smooth_quartz", vers[(a, b)], haut=True), "parvis": escalier("smooth_quartz", vers[(a, b)], haut=True)}[t])
                if abs(long_) in (5, 10, 15):                              # des contreforts
                    for y in range(-2, 6):
                        d.poser((x, y, z), {"racines": degrade((x, y, z), R.MUR, 0.1 * y + 0.25, 1090), "station": T.tache(T.PATINE, (x, y, z), 2, 1091),
                                            "souffles": QUARTZ if y in (-2, 5) else BLONDE, "parvis": QUARTZ if y in (-2, 5) else BLONDE}[t])
                    d.poser((x, 6, z), escalier({"racines": "mossy_stone_brick", "station": "waxed_oxidized_cut_copper"}.get(t, "smooth_quartz"), vers[(a, b)]))
                elif t == "racines" and h01(x, 0, z, 1092) < 0.5:
                    d.rideau(x, 6, z, 2 + int(h01(x, 1, z, 1093) * 6), R.LIERRE if h01(x, 2, z, 1094) < 0.7 else R.PENDANTE)
                elif t in ("souffles", "parvis") and h01(x, 0, z, 1092) < 0.22:
                    d.rideau(x, 6, z, 1 + int(h01(x, 1, z, 1093) * 3), R.LIERRE if t == "parvis" else V.GRAPPE)
    for x in range(-15, 16):                                               # la masse du dessous, puis la roche des trois themes
        for z in range(-15, 16):
            if max(abs(x), abs(z)) == 15:
                t = theme(x, z, 1040, 0.35)
                for y in (-1, -2, 0):
                    if d.ou.get((x, y, z)) == "tuto_parvis" and (y < 0 or d.nu.get((x, 1, z), AIR) != AIR):
                        d.changer((x, y, z), {"racines": R.PAVE_MOUSSU if y else S("mossy_stone_bricks"), "station": S("deepslate_tiles") if y else S("bricks")}.get(t, CALCITE if y else BLONDE))
    fond = roche_melee(d, [(x, z) for x in range(-15, 16) for z in range(-15, 16)], lambda x, z: -3, 15, 1100)
    x0, z0 = min(fond, key=lambda p: fond[p] + 0.5 * math.hypot(*p))
    for p in d.boite(x0 - 2, fond[(x0, z0)] - 3, z0 - 2, x0 + 2, fond[(x0, z0)] + 1, z0 + 2):
        k = math.dist(p, (x0, fond[(x0, z0)] - 1, z0))
        if k < 1.6:
            d.poser(p, V.COEUR, dessus=True)
        elif k < 2.4 and p[1] >= fond[(x0, z0)] - 1 and (p[0] == x0 or p[2] == z0):
            d.poser(p, R.ECORCE if p[0] < x0 else CUIVRE if p[0] > x0 else BLONDE, dessus=True)


def roche_melee(d, base, haut, profondeur, g, centre=(0, 0)):
    """Le dessous d'un lieu commun : la roche de chaque theme de son cote, des racines, du cuivre et des grappes qui en pendent."""
    parts = {}
    fond = d.dessous(base, haut, profondeur, [S("stone")], g)
    for (x, z), f in fond.items():
        t = parts.setdefault((x, z), theme(x - centre[0], z - centre[1], g + 3, 0.6, 4.0))
        for y in range(f, haut(x, z) + 1):
            if d.lire((x, y, z)) == S("stone"):
                d.poser((x, y, z), degrade((x, y, z), ROCHES[t], (haut(x, z) - y) / profondeur, g + 5), dessus=True)
        h = h01(x, 9, z, g + 6)
        if h < 0.2:
            n = 1 + int(h01(x, 8, z, g + 7) * 3)
            if t == "station":
                if h < 0.06:
                    for k in range(n + 1):
                        d.poser((x, f - 1 - k, z), S("chain", axis="y", waterlogged=False))
                    d.poser((x, f - 2 - n, z), S("lantern", hanging=True, waterlogged=False))
            else:
                d.rideau(x, f - 1, z, n, R.PENDANTE if t == "racines" or h < 0.1 else V.GRAPPE if t == "souffles" else R.LIERRE)
    return fond


# ------------------------------------------------------------------------------------ le Parvis
def parvis(d):
    """L'ile d'arrivee : trois massifs, un par donjon, et un chemin de pierre ou courent les trois rubans jusqu'aux bornes."""
    d.aile = "tuto_parvis"
    base = [(x, z) for x in range(-9, 10) for z in range(16, 35) if d.nu.get((x, -1, z), AIR)[0] == "minecraft:dirt"]
    traits = {}
    for i, (bloc, x1) in enumerate(((R.ECORCE, -4), (CIEL, 0), (CUIVRE, 4))):     # les trois rubans, vers les trois bornes
        for z in range(21, 29):
            u = (28 - z) / 7
            traits[(round((x1 + 0.01) * u ** 1.4 + (i - 1) * (1 - u)), 0, z)] = bloc
    for x, z in base:
        milieu = 0.9 * math.sin((z - 18) * 0.35)
        k = abs(x - milieu) + 0.8 * (lisse(x, 0, z, 2.2, 1200) - 0.5)
        t = "racines" if x < 0 else "station"
        if z > 28.5 + 1.8 * (lisse(x, 1, z, 3, 1201) - 0.5) * 2:
            t = "souffles"
        p, dessus = (x, 0, z), (x, 1, z)
        if k < 1.6 or p in traits:                                         # le chemin : une fleur de la geometrie n'y tiendrait plus
            d.changer(p, traits.get(p) or [BLONDE, S("cut_sandstone"), BLONDE, BLONDE, BLONDE][int(h01(x, 3, z, 1202) * 5)])
            d.poser(dessus, AIR, dessus=True)
            continue
        bord = k < 2.5
        h = h01(x, 4, z, 1203)
        if t == "racines":
            if bord:
                d.poser(dessus, AIR, dessus=True)
            d.changer(p, R.PAVE_MOUSSU if bord else [R.MOUSSE, R.MOUSSE, S("grass_block", snowy=False), R.TERRE][int(lisse(x, 5, z, 2, 1204) * 0.999 * 4)])
            if not bord and d.nu.get(dessus, AIR) == AIR and h < 0.45:
                d.poser(dessus, S("fern") if h < 0.28 else S("short_grass"))
        elif t == "station":
            tuile = lisse(x, 5, z, 2.4, 1205)
            if bord or (x > 3 and tuile > 0.62):
                d.changer(p, T.CARREAUX if (x + z) % 2 else S("prismarine_bricks"))
                d.poser(dessus, AIR, dessus=True)
            elif d.nu.get(dessus, AIR) == AIR and h < 0.2:
                d.poser(dessus, S("cornflower") if h < 0.1 else S("short_grass"))
        elif d.nu.get(dessus, AIR) == AIR and h < 0.55 and not bord:
            d.poser(dessus, V.FLEURS[int(lisse(x, 6, z, 2.2, 1206) * 0.999 * 4)])
    for x in (-2, -1, 0, 1, 2):
        for z in (16, 17, 18):
            if d.nu.get((x, 1, z), AIR)[0] in ATTACHES:
                d.poser((x, 1, z), AIR, dessus=True)
            d.changer((x, 0, z), R.ECORCE if x == -1 and z != 17 else CUIVRE if x == 1 and z != 17 else CIEL if x == 0 else QUARTZ)
    V.roche(d, base, 0, 10, 1210)
    V.flancs(d, base, 0, 1215, (R.LIERRE, R.PENDANTE, V.GRAPPE))
    V.nuages(d, ((-8, -4, 30, 3, 3.4), (8.5, -5, 24, 3.2, 3), (5, -6, 34, 3, 2.4)), 1212)


# ------------------------------------------------------------------------------------ la Cour d'Armes
CX, CZ = 0, -36
COULEURS = {"racines": S("mossy_stone_bricks"), "station": VERDET, "souffles": QUARTZ}
TENTURES = {"racines": (S("green_wool"), S("moss_block")), "station": (S("orange_terracotta"), CUIVRE), "souffles": (S("light_blue_wool"), S("white_wool"))}
# les douze tentures de la cour, une tous les 30 degres : la Station a droite, les Racines a gauche, les Souffles au-dessus des deux portes
COUR = ("station", "racines", "station", "souffles", "racines", "station", "racines", "souffles", "racines", "souffles", "station", "souffles")
CONTREFORTS = (20.5, 69.5, 110.5, 159.5, 200.5, 249.5, 290.5, 339.5)       # la ou le mur rond n'a qu'un bloc d'epaisseur


def ecart(a, b):
    return abs((a - b + 180) % 360 - 180)


def armes(d):
    d.aile = "tuto_armes"
    pierres = {BLONDE, S("mossy_stone_bricks")}
    mur = [R.PAVE_MOUSSU, S("mossy_stone_bricks"), BLONDE, BLONDE, BLONDE, GRES, BLONDE, BLONDE, CALCITE]
    for x in range(-17, 18):
        for z in range(CZ - 17, CZ + 18):
            r = math.hypot(x - CX, z - CZ)
            a = math.degrees(math.atan2(z - CZ, x - CX)) % 360
            if 14 <= r <= 15.5:
                autour = [math.hypot(x + i - CX, z + j - CZ) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))]
                dedans, dehors = min(autour) < 14, max(autour) > 15.5
                t = COUR[int((a + 15) // 30) % 12]
                pas = abs((a + 15) % 30 - 15) * math.pi / 180 * r           # l'ecart a l'axe de la tenture la plus proche
                autre = next((s for s, b in (("station", 0), ("station", 45), ("racines", 135), ("racines", 180), ("souffles", 225), ("souffles", 315))
                              if ecart(a, b) * math.pi / 180 * r < 1.4), None)
                for y in range(1, 14):
                    p = (x, y, z)
                    if d.ou.get(p) != "tuto_armes" or d.nu[p] not in pierres:
                        continue
                    etat = degrade(p, mur, y / 13, 1300, flou=0.13)
                    if dedans and 8 + (pas > 0.6) <= y <= 12 and pas < 1.7:
                        etat = TENTURES[t][1 if pas < 0.6 and y in (10, 11) else 0]
                    elif dedans and abs(pas - 3.8) < 0.55 and y < 13:
                        etat = QUARTZ if y in (1, 2, 12) else V.PILIER
                    elif dehors and not dedans and autre and 6 <= y <= 12:
                        etat = TENTURES[autre][1 if y in (9, 10) else 0]
                    d.changer(p, etat)
                d.changer((x, 14, z), COULEURS[t], {CUIVRE})
                if int(a / 6) % 2 and r < 15.2:
                    d.poser((x, 15, z), COULEURS[t])
            elif 15.5 < r < 16.4 and min(ecart(a, c) for c in CONTREFORTS) < 7.5:
                t = "station" if x > 0 and z > CZ - 9 else "racines" if x < 0 and z > CZ - 9 else "souffles"
                for y in range(-1, 13):
                    d.poser((x, y, z), {"racines": degrade((x, y, z), R.MUR, y / 12, 1330), "station": T.tache(T.PATINE, (x, y, z), 2, 1331)}.get(t, QUARTZ if y in (-1, 12) else BLONDE))
                d.poser((x, 13, z), dalle({"racines": "mossy_stone_brick", "station": "waxed_oxidized_cut_copper"}.get(t, "smooth_quartz")))
            elif 5.3 < r < 13 and d.nu.get((x, 0, z), AIR)[0] in ("minecraft:sand", "minecraft:smooth_sandstone"):
                if 11.5 <= r < 12.5:                                       # l'anneau du sol, un joyau de chaque theme tour a tour
                    joyau = abs((a + 7.5) % 15 - 7.5) * math.pi / 180 * r < 0.5
                    d.changer((x, 0, z), (R.MOUSSE, CUIVRE, CIEL)[int((a + 7.5) // 15) % 3] if joyau else QUARTZ)
                elif 7 <= r:
                    d.changer((x, 0, z), degrade((x, 0, z), [S("cut_sandstone"), GRES, GRES, S("sand"), GRES], 0.5, 1301, flou=0.6))
    for (px, pz), t in zip(((8, -28), (-8, -28), (8, -44), (-8, -44)), ("station", "racines", "souffles", "melange")):
        perchoir(d, px, pz, t)
    couloir_armes(d)
    dehors_armes(d)


def etage(t, p, y, hauteur, boite_, g):
    """La case `p` d'un massif carre, a l'etage `t` : `y` compte depuis le bas de l'etage, haut de `hauteur`."""
    x, _, z = p
    x0, _, z0, x1, _, z1 = boite_
    coin = x in (x0, x1) and z in (z0, z1)
    long_ = x if z in (z0, z1) else z
    if t == "racines":
        if y == hauteur - 1 and hauteur > 2 and not coin:
            return S("oak_log", axis="x" if z in (z0, z1) else "z")
        return S("oak_log", axis="y") if coin else degrade(p, R.MUR, 0.15 + 0.6 * y / hauteur, g)
    if t == "station":
        if coin or y == hauteur - 1:
            return VERDET
        face = "north" if z == z0 else "south" if z == z1 else "west" if x == x0 else "east"
        return (T.PLINTHE, QUARTZ, T.azulejo(p, face))[y] if y < 3 and hauteur > 4 else T.azulejo(p, face) if hauteur <= 4 and y == 1 else \
            QUARTZ if hauteur <= 4 and y == 0 else T.tache(T.TERRE_CUITE, p, 2, g)
    if coin or y == hauteur - 1:
        return V.PILIER if coin else QUARTZ
    return CIEL if (long_ - (x0 if z in (z0, z1) else z0)) % 2 == 0 and (y > 0 or hauteur < 4) else BLONDE if hauteur > 4 else CALCITE


def perchoir(d, px, pz, t):
    """Les quatre perchoirs : un par theme, le dernier les empile tous les trois. Memes blocs pleins, meme potence, meme ancrage."""
    bois = {S("dark_oak_log", axis="y"), S("dark_oak_planks")}
    cadre = (px - 2, 1, pz - 2, px + 2, 8, pz + 2)
    for x, y, z in d.boite(*cadre):
        k = max(abs(x - px), abs(z - pz))
        if y == 8:
            etat = {"racines": R.PLANCHER[int(h01(x, y, z, 1310) * 5)], "station": VERDET if k == 2 else CUIVRE, "souffles": QUARTZ if k else CIEL,
                    "melange": (CIEL, R.PLANCHER[1], VERDET)[k]}[t]
        elif t == "melange":
            n, bas, hauteur = (("racines", 1, 3), ("station", 4, 3), ("souffles", 7, 1))[(y - 1) // 3]
            etat = etage(n, (x, y, z), y - bas, hauteur, cadre, 1311) if n != "souffles" else V.PILIER if k == 2 and abs(x - px) == abs(z - pz) else CIEL
        else:
            etat = etage(t, (x, y, z), y - 1, 7, cadre, 1312)
        d.changer((x, y, z), etat)
    poteau, traverse = {"racines": (S("oak_log", axis="y"), S("oak_planks")), "station": (VERDET, CUIVRE)}.get(t, (S("stripped_birch_log", axis="y"), S("birch_planks")))
    for x, y, z in d.boite(px - 2, 9, pz - 2, px + 2, 13, pz + 2):
        e = d.nu.get((x, y, z), AIR)
        if e in bois:
            d.changer((x, y, z), poteau if y < 13 else traverse)


def couloir_armes(d):
    for p in d.boite(-3, 1, -21, 3, 5, -16):
        x, y, z = p
        if abs(x) == 3:
            d.changer(p, {0: V.PILIER}.get(z % 3) if y < 5 and z % 3 == 0 else QUARTZ if y in (1, 5) else CIEL if y == 3 else BLONDE)
    for x in range(-2, 3):
        for z in range(-21, -15):
            d.changer((x, 0, z), R.ECORCE if x == -1 and z % 2 else CUIVRE if x == 1 and z % 2 else CIEL if x == 0 else QUARTZ)
            d.changer((x, 6, z), S("donjon:dalle_lumineuse") if x == 0 and z == -19 else S("donjon:plafond_lames", axis="x"))
    for x in range(-3, 4):
        for z in range(-21, -15):
            d.poser((x, 7, z), QUARTZ if abs(x) == 3 else V.HERBE)
            if abs(x) < 3 and h01(x, 0, z, 1320) < 0.6:
                d.poser((x, 8, z), V.FLEURS[int(h01(x, 1, z, 1321) * 4)])


def dehors_armes(d):
    base = [(x, z) for x in range(-16, 17) for z in range(CZ - 16, CZ + 17) if math.hypot(x - CX, z - CZ) <= 15.5 and d.nu.get((x, -1, z), AIR) != AIR]

    def haut(x, z):
        y = -2
        while d.nu.get((x, y, z), AIR) != AIR:
            y -= 1
        return y
    hauts = {p: haut(*p) for p in base}
    roche_melee(d, base, lambda x, z: hauts[(x, z)], 12, 1340, (CX, CZ))


# ------------------------------------------------------------------------------------ le Belvedere
def belvedere(d):
    d.aile = "tuto_belvedere"
    y = 32
    for x in range(-17, 18):
        for z in range(-17, 18):
            r = math.hypot(x, z)
            if r > 16.5:
                continue
            t = theme(x, z, 1400, 0.4, 4.0)
            h = h01(x, 5, z, 1404)
            if r < 5.6 or r >= 13.5:
                etat = BLONDE if r >= 15.5 else S("quartz_bricks") if h < 0.12 else QUARTZ
            elif 6.6 <= r < 7.6 or 12.5 <= r:                              # deux filets de la couleur du theme
                etat = {"racines": S("mossy_stone_bricks"), "station": VERDET, "souffles": CIEL, "parvis": S("cut_sandstone")}[t]
            elif t == "racines":
                etat = degrade((x, y, z), SOLS[t], 0.45, 1401, e=3.2, flou=0.6, grain=0.04)
            else:
                etat = {"station": QUARTZ if x % 4 == 0 or z % 4 == 0 else T.CARREAUX, "souffles": S("quartz_bricks") if (x + z) % 4 == 0 else QUARTZ, "parvis": BLONDE}[t]
            d.changer((x, y, z), etat, None)
            if 13.5 <= r < 15.5 and t in ("racines", "souffles") and lisse(x, 6, z, 2.4, 1405) > 0.5:     # des massifs contre la margelle
                if d.changer((x, y, z), R.MOUSSE if t == "racines" else V.HERBE) and h01(x, 0, z, 1402) < 0.75:
                    d.poser((x, y + 1, z), FLEURS[t][int(h01(x, 1, z, 1403) * len(FLEURS[t]))])
            # le dessous, ce qu'on voit le premier en arrivant : une corolle qui descend vers la cuve
            cote = theme(x, z, 1410, 0.4, 4.0)
            nervure = abs(((math.degrees(math.atan2(z, x)) + 11.25) % 22.5) - 11.25) * math.pi / 180 * r < 0.6
            pal = {"racines": R.MUR[:6], "station": T.PATINE, "souffles": [CIEL, CALCITE, CIEL], "parvis": [BLONDE, CALCITE, BLONDE]}[cote]
            corps = QUARTZ if nervure else pal[int(lisse(x, 1, z, 2.2, 1411) * 0.999 * len(pal))]
            d.changer((x, y - 1, z), corps)
            if d.nu.get((x, y - 2, z)) == V.NUAGE:                         # la frange de nuages gris laisse la place a la corolle
                d.poser((x, y - 2, z), AIR, dessus=True)
            for k, (r0, r1) in enumerate(((5.0, 13.6), (4.8, 11.0), (4.6, 8.6), (4.6, 6.8))):
                if r0 < r <= r1:
                    d.poser((x, y - 2 - k, z), corps, dessus=True)
            if r > 6 and h01(x, 2, z, 1412) < 0.13:
                bas = next(yy for yy in range(y - 6, y) if d.plein((x, yy, z)))
                if cote != "station":
                    d.rideau(x, bas - 1, z, 1 + int(h01(x, 3, z, 1413) * 4), {"racines": R.PENDANTE, "souffles": V.GRAPPE}.get(cote, R.LIERRE))
                elif h01(x, 4, z, 1414) < 0.35:
                    d.poser((x, bas - 1, z), S("chain", axis="y", waterlogged=False))
                    d.poser((x, bas - 2, z), S("lantern", hanging=True, waterlogged=False))
    for p in d.boite(-5, 20, -5, 5, 32, 5):                                # la cuve : des cercles de cuivre vert, des montants
        if d.nu.get(p) == CUIVRE:
            d.changer(p, VERDET if p[1] % 3 == 0 else CUIVRE)
    for a in range(0, 360, 45):
        x, z = round(14 * math.cos(math.radians(a + 22.5))), round(14 * math.sin(math.radians(a + 22.5)))
        t = theme(x, z, 1400, 0.0)
        for yy in range(y + 1, y + 5):
            d.changer((x, yy, z), {"racines": S("oak_log", axis="y"), "station": VERDET if yy in (y + 1, y + 4) else V.PILIER}.get(t, V.COLONNE))
    cadre = (6, 33, 6, 12, 44, 12)                                         # le pilier du Gardien : un etage par donjon
    for p in d.boite(*cadre):
        n, bas, hauteur = ("racines", 33, 4) if p[1] < 37 else ("station", 37, 4) if p[1] < 41 else ("souffles", 41, 4)
        coin = p[0] in (6, 12) and p[2] in (6, 12)
        d.changer(p, etage(n, p, p[1] - bas, hauteur, cadre, 1420) if p[1] < 44 else VERDET if coin else QUARTZ)


def decorer(d):
    parvis(d)
    preau(d)
    armes(d)
    belvedere(d)
