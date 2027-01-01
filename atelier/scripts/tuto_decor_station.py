# [claude-build]
"""tuto_decor_station.py - le decor de l'aile de la Station : la vieille piscine du Donjon de la Station (carrelage blanc, frise bleue, hautes
baies, verriere) puis sa station de pompage (cuves cerclees de cuivre, conduites en fonte, chateau d'eau, cheminee). Des toits de cuivre
vert, qu'on reconnait de loin. Le jour entre par les baies, jusque sous l'eau. Regles et cases reservees : tuto_decor.py."""
import math

from suspendu_outils import S, h01
from tuto_decor import VERS, dalle, escalier, lisse, lumiere

BRIQUE, CARREAUX = S("bricks"), S("donjon:carreaux_bassin")
CUIVRE, VERDET = S("waxed_cut_copper"), S("waxed_oxidized_cut_copper")
PATINE = [VERDET, S("waxed_weathered_cut_copper"), VERDET, VERDET, S("waxed_exposed_cut_copper")]
QUARTZ, BLANC, PLINTHE = S("smooth_quartz"), S("white_concrete"), S("quartz_bricks")
BLEU, FOND = S("light_blue_concrete"), S("dark_prismarine")
MER, VERRE, AZUR = S("sea_lantern"), S("glass"), S("light_blue_stained_glass")
ARDOISE = [S("deepslate_tiles"), S("deepslate_tiles"), S("cracked_deepslate_tiles"), S("deepslate_bricks")]
TERRE_CUITE = [BRIQUE, BRIQUE, BRIQUE, S("granite"), BRIQUE, BRIQUE]
TUILES = [CARREAUX, CARREAUX, S("prismarine_bricks"), CARREAUX, S("prismarine")]

BOITES = {"couloir": (15, 0, -3, 21, 6, 3), "garde": (21, -1, -7, 31, 8, 7), "bassin": (31, -12, -6, 40, 9, 6), "siphon": (39, -12, -3, 59, -7, 3),
          "barrage": (59, -12, -6, 67, 9, 6), "passage": (68, -12, -3, 71, -7, 3), "saut": (71, -12, -7, 83, 11, 7)}


def tache(palette, p, e, g):
    return palette[int(lisse(*p, e, g) * 0.999 * len(palette))]


def azulejo(p, face, haut=True):
    """Un carreau a motif de la frise : par paires, ils font une demi-rosace pour qui regarde le mur du cote `face`."""
    a = p[0] if face in ("north", "south") else p[2]
    gauche = (a % 2 == 0) == (face in ("south", "west"))
    vers = {"south": ("east", "north"), "north": ("west", "south"), "west": ("south", "east"), "east": ("north", "west")}[face][0 if gauche else 1]
    return S("light_blue_glazed_terracotta", facing=vers)


def rosace(d, x, y, z):
    for dx, dz, vers in ((0, 0, "south"), (1, 0, "west"), (1, 1, "north"), (0, 1, "east")):
        d.changer((x + dx, y, z + dz), S("light_blue_glazed_terracotta", facing=vers))


def dedans_de(p, boite):
    """Vers ou regarde la face d'un mur qu'on voit de la salle."""
    x0, _, z0, x1, _, z1 = boite
    return "south" if p[2] == z0 else "north" if p[2] == z1 else "east" if p[0] == x0 else "west"


def conduite(forme, vers):
    return S(f"donjon:conduite_{forme}", facing=vers)


def parois(boite):
    x0, y0, z0, x1, y1, z1 = boite
    return [(x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1) if x in (x0, x1) or z in (z0, z1)]


def carreler(d, nom, bas, frise, g):
    """Les murs d'une piscine : une plinthe, du carrelage blanc, une frise bleue, la brique au-dessus."""
    for p in parois(BOITES[nom]):
        x, y, z = p
        if y < bas:
            continue
        etat = (PLINTHE if y == bas else BLANC if lisse(*p, 2.5, g) < 0.35 else QUARTZ) if y < frise else (
            azulejo(p, dedans_de(p, BOITES[nom]))) if y == frise else tache(TERRE_CUITE, p, 2.2, g + 1)
        d.changer(p, etat, {BRIQUE, CARREAUX})


def baie(d, axe, cote, a0, a1, y0, y1, cadre, vitre=VERRE):
    """Une fenetre cintree dans un mur qui suit `axe`, a la cote `cote` de l'autre axe."""
    for a in range(a0 - 1, a1 + 2):
        for y in range(y0 - 1, y1 + 2):
            p = (a, y, cote) if axe == "x" else (cote, y, a)
            dans = a0 <= a <= a1 and y0 <= y <= y1
            coin = y == y1 and a in (a0, a1) and a1 - a0 >= 2
            d.changer(p, (AZUR if y == y1 or (y == y1 - 1 and a in (a0, a1)) else vitre) if dans and not coin else cadre)


def porte(d, x):
    """Un passage encadre de cuivre, une veilleuse au-dessus."""
    for z in (-2, 2):
        for y in range(1, 6):
            d.changer((x, y, z), VERDET)
    for z in (-1, 0, 1):
        d.changer((x, 5, z), MER if z == 0 else CUIVRE)


def sols(d):
    # un damier discret, une bordure blanche, une ligne d'eau bleue qui file de porte en porte
    for x in range(16, 21):
        for z in range(-2, 3):
            d.changer((x, 0, z), BLEU if z == 0 else QUARTZ if abs(z) == 2 else CARREAUX)
    for x in range(22, 31):
        for z in range(-6, 7):
            d.changer((x, 0, z), QUARTZ if x in (22, 30) or abs(z) == 6 else CARREAUX)
    for x in (24, 27):
        for z in (-4, 3):
            rosace(d, x, 0, z)
    for x in range(32, 40):
        for z in range(-5, 6):
            puits = 34 <= x <= 39 and abs(z) <= 3
            d.changer((x, 0, z), QUARTZ if puits or abs(z) == 5 else CARREAUX)
    for z in (-4, 3):                                                      # deux rosaces sur la plage du bassin
        rosace(d, 32, 0, z)


def plafonds(d):
    for x in range(16, 21):                                                # le couloir : des lames de cuivre et d'ardoise
        for z in range(-2, 3):
            d.changer((x, 6, z), MER if x == 18 and z == 0 else VERDET if x in (16, 18, 20) else tache(ARDOISE, (x, 6, z), 2, 802))
    for x in range(22, 31):                                                # la garde : des caissons, une lampe au fond d'un sur deux
        for z in range(-6, 7):
            nervure = x in (22, 26, 30) or z in (-6, -2, 2, 6)
            if nervure:
                d.changer((x, 7, z), tache(PATINE, (x, 7, z), 2, 803))
                continue
            fond = MER if x in (24, 28) and z in (-4, 0, 4) else tache(ARDOISE, (x, 8, z), 2, 804)
            d.changer((x, 8, z), fond)
            d.creuser((x, 7, z))
    for x in range(32, 40):                                                # le Bassin : une verriere
        for z in range(-5, 6):
            d.changer((x, 9, z), VERDET if x in (34, 37) or z in (-5, 0, 5) else VERRE)
            if x in (34, 37):
                d.poser((x, 8, z), CUIVRE)
    for x in range(60, 67):                                                # le Barrage
        for z in range(-5, 6):
            d.changer((x, 9, z), VERDET if x in (61, 65) or z in (-4, 4) else tache(ARDOISE, (x, 9, z), 2, 805))
            if x in (61, 65):
                d.poser((x, 8, z), VERDET)
    for x in range(72, 83):                                                # le Saut : rien pres de l'ancrage, qui doit rester seul en l'air
        for z in range(-6, 7):
            d.changer((x, 11, z), VERDET if x in (72, 77, 82) or z in (-6, 6) else MER if (x, z) in ((80, 0), (75, 3)) else tache(ARDOISE, (x, 11, z), 2, 806))
            if x in (77, 82):
                d.poser((x, 10, z), VERDET)


def dedans(d):
    carreler(d, "couloir", 1, 3, 810)
    carreler(d, "garde", 1, 4, 812)
    carreler(d, "bassin", 1, 2, 814)
    for x in (21, 31):
        porte(d, x)
    # les baies : deux grandes fenetres cintrees de chaque cote du Bassin, une au fond ; de plus petites dans la salle de garde
    for z in (-6, 6):
        baie(d, "x", z, 33, 35, 3, 7, VERDET)
        baie(d, "x", z, 37, 39, 3, 7, VERDET)
    baie(d, "z", 40, -2, 2, 3, 7, VERDET)
    baie(d, "x", 7, 24, 25, 2, 5, QUARTZ, AZUR)
    baie(d, "x", 7, 27, 28, 2, 5, QUARTZ, AZUR)
    baie(d, "x", -7, 25, 27, 4, 6, QUARTZ, AZUR)
    # les conduites en fonte, sous les plafonds
    for x in range(23, 30):
        for z in (-6, 6):
            d.poser((x, 6, z), conduite("bride" if x == 26 else "droit", "east"))
    for z in range(-5, 6):
        for x in (22, 30):
            d.poser((x, 6, z), conduite("bride" if z % 5 == 0 else "droit", "north"))
    for x in range(32, 40):
        for z in (-5, 5):
            d.poser((x, 8, z), conduite("bride" if x in (33, 38) else "droit", "east"), dessus=True)
    for x in range(60, 67):
        for z in (-5, 5):
            d.poser((x, 7, z), conduite("bride" if x == 63 else "droit", "east"))
    # le puits et le siphon : des nervures de cuivre, des vitres sur le ciel
    for y in range(-10, 0):
        for x, z in [(x, z) for x in range(34, 40) for z in range(-3, 4) if x in (34, 39) or abs(z) == 3]:
            coin = x in (34, 39) and abs(z) == 3
            d.changer((x, y, z), QUARTZ if coin else MER if y in (-3, -7) and (x in (34, 39)) == (z == 0) and (z == 0 or x == 36) else
                      azulejo((x, y, z), "south" if z == -3 else "north" if z == 3 else "east" if x == 34 else "west") if y == -1 else
                      tache(TUILES, (x, y, z), 2.4, 820), {CARREAUX, BRIQUE})
    for x in range(41, 58):
        for y, z in [(-11, z) for z in (-1, 0, 1)] + [(-8, -1), (-8, 0), (-8, 1)] + [(y, z) for y in (-10, -9) for z in (-2, 2)]:
            d.changer((x, y, z), VERDET if x % 4 == 1 else VERRE if x % 4 == 3 and abs(z) == 2 else tache(TUILES, (x, y, z), 2.4, 821), {CARREAUX})
        if x % 4 == 3:
            for y in (-10, -9):
                for z in (-3, 3):
                    d.changer((x, y, z), VERRE)
    cuves(d)
    for x, y, z, n in ((18, 4, 0, 11), (24, 5, 3, 11), (28, 5, -3, 11), (28, 5, 3, 9), (24, 5, -3, 9), (36, 6, 0, 9), (62, 4, 0, 11), (65, 4, 0, 9), (74, 5, 2, 11),
                       (80, 7, 0, 12), (76, 8, -2, 9)):
        d.poser((x, y, z), lumiere(n))


def cuves(d):
    """Le Barrage et le Saut : deux cuves de carreaux bleus cerclees de cuivre, des hublots de verre sous l'eau, la brique au-dessus."""
    for nom in ("barrage", "saut"):
        x0, _, z0, x1, y1, z1 = BOITES[nom]
        for p in parois((x0, -11, z0, x1, y1 - 1, z1)):
            x, y, z = p
            sec = nom == "saut" and x >= 78                                # sur la corniche, le carrelage part du sol sec
            bas = 4 if sec else 1
            if y >= bas:
                etat = (BLANC if lisse(*p, 2.5, 829) < 0.35 else QUARTZ) if y < bas + 2 else azulejo(p, dedans_de(p, BOITES[nom])) if y == bas + 2 else \
                    tache(TERRE_CUITE, p, 2.2, 830)
            else:
                etat = VERDET if y in (-11, -5, 0) else tache(TUILES, p, 2.6, 831)
            d.changer(p, etat, {BRIQUE})
        for x in ((60, 63, 66) if nom == "barrage" else (74, 80)):
            for z in (z0, z1):
                for y in range(-11, y1):
                    if d.nu.get((x, y, z)) == BRIQUE and (y < 1 or nom == "barrage" or x == 80):
                        d.changer((x, y, z), VERDET if y != 0 else CUIVRE)
    for z in (-6, 6):                                                      # le jour, sous l'eau
        baie(d, "x", z, 61, 62, -9, -2, VERDET)
        baie(d, "x", z, 64, 65, -9, -2, VERDET)
    for z in (-7, 7):
        baie(d, "x", z, 72, 73, -9, -2, VERDET)
        baie(d, "x", z, 75, 76, -9, -2, VERDET)
        baie(d, "x", z, 79, 81, 5, 7, VERDET, AZUR)
    for z in (-5, 5):
        d.changer((59, -6, z // 5 * 3), MER)
    for x in range(60, 67):                                                # les fonds : un dallage, des lampes
        for z in range(-5, 6):
            d.changer((x, -12, z), MER if (x, abs(z)) in ((61, 3), (65, 3)) else FOND if abs(z) == 5 or x in (60, 66) else tache(TUILES, (x, -12, z), 2.4, 833))
    for x in range(72, 78):
        for z in range(-6, 7):
            d.changer((x, -12, z), MER if (x, abs(z)) == (75, 4) else FOND if abs(z) == 6 or x in (72, 77) else tache(TUILES, (x, -12, z), 2.4, 834))
    for z in range(-6, 7):                                                 # la face de la corniche, puis son dessus
        for y in range(-11, 3):
            d.changer((78, y, z), MER if y in (-2, -7) and abs(z) in (0, 4) else QUARTZ if y == 2 else azulejo((78, y, z), "west") if y == 1 else VERDET if abs(z) in (2, 6) else tache(TUILES, (78, y, z), 2.4, 835))
        for x in range(78, 83):
            d.changer((x, 3, z), CUIVRE if x == 78 else VERDET if x == 82 or abs(z) == 6 else S("waxed_cut_copper") if (x + z) % 2 else S("waxed_exposed_cut_copper"))
    for y in range(4, 8):                                                  # le tableau du levier
        for z in (-1, 0, 1):
            d.changer((83, y, z), S("waxed_chiseled_copper") if z == 0 and y > 4 else S("waxed_copper_block"))


def corniche(d, boite, y, bloc="waxed_oxidized_cut_copper"):
    x0, _, z0, x1, _, z1 = boite
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            a, b = -1 if x < x0 else 1 if x > x1 else 0, -1 if z < z0 else 1 if z > z1 else 0
            if a or b:
                d.poser((x, y, z), escalier(bloc, VERS[(-a, 0) if a else (0, -b)], haut=True))


def croupe(d, x0, z0, x1, z1, y, n, dessus):
    """Un toit a quatre pentes en cuivre vert, tronque au bout de `n` rangs."""
    for k in range(n):
        for x in range(x0 + k, x1 - k + 1):
            for z in range(z0 + k, z1 - k + 1):
                a = 1 if x == x0 + k else -1 if x == x1 - k else 0
                b = 1 if z == z0 + k else -1 if z == z1 - k else 0
                if a or b:
                    d.poser((x, y + k, z), escalier("waxed_weathered_cut_copper" if h01(x, k, z, 840) < 0.12 else "waxed_oxidized_cut_copper", VERS[(a, 0) if a else (0, b)]))
    for x in range(x0 + n, x1 - n + 1):
        for z in range(z0 + n, z1 - n + 1):
            d.poser((x, y + n - 1, z), dessus)


def gradins(d, x0, z0, x1, z1, y, n, g):
    """Le dessous d'une masse : des gradins retournes qui rentrent d'un bloc a chaque rang."""
    for k in range(n):
        a0, b0, a1, b1 = x0 + k, z0 + k, x1 - k, z1 - k
        if a1 - a0 < 1 or b1 - b0 < 1:
            break
        for x in range(a0, a1 + 1):
            for z in range(b0, b1 + 1):
                a = 1 if x == a0 else -1 if x == a1 else 0
                b = 1 if z == b0 else -1 if z == b1 else 0
                if a or b:
                    d.poser((x, y - k, z), escalier("waxed_oxidized_cut_copper" if k == 0 else "deepslate_tile", VERS[(a, 0) if a else (0, b)], haut=True))
                else:
                    d.poser((x, y - k, z), tache(ARDOISE, (x, y - k, z), 2, g))


def pilastre(d, x, z, y0, y1, vers):
    for y in range(y0, y1):
        d.poser((x, y, z), CUIVRE if y in (y0, 0) else tache(PATINE, (x, y, z), 1.8, 845))
    d.poser((x, y1, z), escalier("waxed_oxidized_cut_copper", vers))


def dehors(d):
    d.aile = "tuto_station"
    for nom, xs in (("garde", (21, 26, 31)), ("bassin", (32, 36, 40)), ("barrage", (59, 63, 67)), ("saut", (71, 74, 78, 83))):
        x0, y0, z0, x1, y1, z1 = BOITES[nom]
        for x in xs:
            pilastre(d, x, z0 - 1, y0, y1 - 1, "south")
            pilastre(d, x, z1 + 1, y0, y1 - 1, "north")
        corniche(d, BOITES[nom], y1)
    for z in (-7, -3, 3, 7):                                               # le bout de l'aile
        pilastre(d, 84, z, -12, 10, "west")
    for z in range(-3, 4):                                                 # le couloir, sous son toit
        for x in range(16, 21):
            k = 3 - abs(z)
            d.poser((x, 7 + k, z), escalier("waxed_oxidized_cut_copper", "south" if z < 0 else "north") if z else dalle("waxed_oxidized_cut_copper"))
            for j in range(k):
                d.poser((x, 7 + j, z), BRIQUE)
    croupe(d, 21, -7, 31, 7, 9, 3, VERDET)
    for x in range(24, 29):                                                # le lanterneau
        for z in range(-3, 4):
            coin = x in (24, 28) and abs(z) in (3, 0)
            if x in (24, 28) or abs(z) == 3:
                d.poser((x, 12, z), VERDET if coin else AZUR)
                d.poser((x, 13, z), VERDET if coin else AZUR)
    croupe(d, 24, -3, 28, 3, 14, 2, VERDET)
    d.poser((26, 16, 0), S("lightning_rod", facing="up", powered=False, waterlogged=False))
    for x in (31, 34, 37, 40):                                             # les nervures de la verriere
        for z in range(-6, 7):
            d.poser((x, 10, z), dalle("waxed_oxidized_cut_copper") if abs(z) > 3 else VERDET)
    for x in range(31, 41):
        d.poser((x, 11 if x in (31, 34, 37, 40) else 10, 0), dalle("waxed_oxidized_cut_copper"))
    # le siphon : des cercles de cuivre, une conduite sur le dos
    for x in (41, 45, 49, 53, 57):
        for y in range(-13, -5):
            for z in range(-4, 5):
                if (y in (-13, -6) or abs(z) == 4) and not (y in (-13, -6) and abs(z) == 4):
                    d.poser((x, y, z), CUIVRE if abs(z) in (0, 4) and y in (-13, -6, -9, -10) else VERDET)
    for x in range(41, 59):
        d.poser((x, -6, 0), conduite("droit" if x % 4 != 3 else "bride", "east"))
    # le Barrage : un toit bas et sa cheminee ; le Saut : le chateau d'eau
    croupe(d, 59, -6, 67, 6, 10, 2, VERDET)
    for y in range(11, 22):
        r = 1 if y < 21 else 2
        for x in range(63 - r, 64 + r):
            for z in range(-r, r + 1):
                if (x, z) == (63, 0) and y < 21 or max(abs(x - 63), abs(z)) < r and y == 21:
                    continue
                if y == 21 and max(abs(x - 63), abs(z)) == 2:
                    a = 1 if x == 61 else -1 if x == 65 else 0
                    d.poser((x, 20, z), escalier("brick", VERS[(a, 0) if a else (0, 1 if z < 0 else -1)], haut=True))
                    continue
                d.poser((x, y, z), CUIVRE if y in (13, 18) else tache(TERRE_CUITE, (x, y, z), 2, 850))
    croupe(d, 71, -7, 83, 7, 12, 1, tache(ARDOISE, (0, 0, 0), 2, 851))
    chateau(d, 77, 0, 13)
    # dessous
    gradins(d, 21, -7, 30, 7, -2, 5, 855)
    gradins(d, 31, -6, 40, 6, -13, 5, 856)
    gradins(d, 59, -6, 67, 6, -13, 5, 857)
    gradins(d, 71, -7, 83, 7, -13, 6, 858)
    gradins(d, 16, -3, 20, 3, -1, 2, 859)


def chateau(d, cx, cz, y0):
    """Le chateau d'eau de la station, au bout de l'aile."""
    for dx in (-3, 3):
        for dz in (-3, 3):
            for y in range(y0, y0 + 5):
                d.poser((cx + dx, y, cz + dz), CUIVRE if y == y0 else VERDET)
            d.poser((cx + dx - dx // 3, y0 + 4, cz + dz), escalier("waxed_oxidized_cut_copper", VERS[(1 if dx > 0 else -1, 0)], haut=True))
            d.poser((cx + dx, y0 + 4, cz + dz - dz // 3), escalier("waxed_oxidized_cut_copper", VERS[(0, 1 if dz > 0 else -1)], haut=True))
    for y in range(y0, y0 + 5):
        d.poser((cx, y, cz), S("waxed_copper_block"))
    for x in range(cx - 4, cx + 5):                                        # la passerelle
        for z in range(cz - 4, cz + 5):
            d.poser((x, y0 + 5, z), VERDET if max(abs(x - cx), abs(z - cz)) < 4 else dalle("waxed_oxidized_cut_copper", "top"))
    for y in range(y0 + 6, y0 + 13):
        k = y - y0 - 6
        for x in range(cx - 4, cx + 5):
            for z in range(cz - 4, cz + 5):
                m = math.hypot(x - cx, z - cz)
                if 2.4 < m <= 3.7 or (m <= 3.7 and k == 6):
                    d.poser((x, y, z), CUIVRE if k in (1, 4) else QUARTZ if k in (2, 3) else tache(PATINE, (x, y, z), 2, 860))
    for k, r in enumerate((4.4, 3.2, 2.0, 0.8)):
        for x in range(cx - 5, cx + 6):
            for z in range(cz - 5, cz + 6):
                m = math.hypot(x - cx, z - cz)
                if m <= r:
                    bord = m > r - 1.2 and k < 3
                    a, b = cx - x, cz - z
                    d.poser((x, y0 + 13 + k, z), escalier("waxed_oxidized_cut_copper", VERS[(1 if a > 0 else -1, 0) if abs(a) >= abs(b) else (0, 1 if b > 0 else -1)])
                            if bord else VERDET)
    d.poser((cx, y0 + 17, cz), S("lightning_rod", facing="up", powered=False, waterlogged=False))


def decorer(d):
    d.aile = "tuto_station"
    dedans(d)
    sols(d)
    plafonds(d)
    dehors(d)
