# [claude-build]
"""tuto_decor_souffles.py - le decor de l'aile des Souffles : les jardins blancs de la Tour des Souffles, en plein ciel. De la pierre blonde et du
bleu ciel, des parterres et des cerisiers, un coeur bleu qui luit sous chaque ile, et au bout de l'aile un mat et ses deux voiles, qu'on
reconnait de loin. Rien dans les vols, ni sur la face de la tour que longe le courant. Regles et cases reservees : tuto_decor.py."""
import math

from suspendu_outils import AIR, S, h01
from tuto_decor import dalle, degrade, feuilles, lisse, lumiere

BLONDE, CIEL, COLONNE = S("donjon:pierre_blonde"), S("donjon:enduit_ciel"), S("donjon:colonne_blonde", axis="y")
CALCITE, QUARTZ, PILIER = S("calcite"), S("smooth_quartz"), S("quartz_pillar", axis="y")
HERBE, MOUSSE = S("grass_block", snowy=False), S("moss_block")
NUAGE, COEUR = S("donjon:nuage"), S("donjon:coeur_bleu")
PENDANTE, LIERRE, GRAPPE = S("donjon:racines_pendantes"), S("donjon:lierre_rideau"), S("donjon:cerisier_grappe")
FLEURS = [S("donjon:parterre_mauve"), S("donjon:parterre_pastel"), S("donjon:parterre_rose_bleu"), S("donjon:parterre_pastel")]
ROCHE = [BLONDE, BLONDE, CALCITE, S("stone"), S("andesite"), S("stone"), S("tuff")]
DALLES = [QUARTZ, QUARTZ, QUARTZ, BLONDE, QUARTZ, QUARTZ]
TOUR = [BLONDE, BLONDE, BLONDE, CALCITE, CIEL, CIEL, CIEL, CALCITE, QUARTZ]
TOILE, TOILE_BLEUE = S("white_wool"), S("light_blue_wool")
MAT = S("stripped_birch_log", axis="y")


def rect(x0, z0, x1, z1):
    return [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)]


def roche(d, base, sol, profondeur, g, palette=ROCHE, pendants=PENDANTE, coeur=True):
    """La roche sous une ile (`sol` : la hauteur de son sol), un coeur bleu serti dans sa pointe."""
    bas = {}
    for x, z in base:
        y = sol
        while d.nu.get((x, y, z), AIR) != AIR:
            if d.nu[(x, y, z)] == NUAGE:                                   # les nuages colles dessous laissent la place a la roche
                d.poser((x, y, z), degrade((x, y, z), palette, 0.1, g + 7), dessus=True)
            y -= 1
        bas[(x, z)] = y
    fond = d.dessous(base, lambda x, z: bas[(x, z)], profondeur, palette, g, pendants)
    if not coeur:
        return
    cx, cz = sum(p[0] for p in base) / len(base), sum(p[1] for p in base) / len(base)
    x0, z0 = min(fond, key=lambda p: fond[p] + 0.7 * math.hypot(p[0] - cx, p[1] - cz))
    y0 = fond[(x0, z0)]
    for p in d.boite(x0 - 2, y0 - 3, z0 - 2, x0 + 2, y0 + 1, z0 + 2):
        m = math.dist(p, (x0, y0 - 1, z0))
        if m < 1.5:
            d.poser(p, COEUR, dessus=True)
        elif m < 2.3 and p[1] >= y0 - 1 and (p[0] == x0 or p[2] == z0):    # quatre griffes de roche le tiennent
            d.poser(p, palette[-2], dessus=True)


def flancs(d, base, sol, g, pendants=(LIERRE, LIERRE, GRAPPE)):
    """Les flancs d'une ile : la pierre blonde se mele peu a peu a la roche, du lierre et des grappes debordent."""
    base = set(base)
    for x, z in base:
        dehors = [(x + a, z + b) for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)) if (x + a, z + b) not in base]
        if not dehors:
            continue
        for y in range(sol - 1, sol - 10, -1):
            if d.nu.get((x, y, z), AIR) in (BLONDE, CALCITE):
                d.changer((x, y, z), degrade((x, y, z), [BLONDE, BLONDE, BLONDE, S("cut_sandstone"), CALCITE, BLONDE, S("tuff"), CALCITE], (sol - y) / 9, g, e=2.6, flou=0.3))
        for a, b in dehors:
            if h01(a, 0, b, g + 1) < 0.3:
                d.rideau(a, sol - 1, b, 1 + int(h01(a, 1, b, g + 2) * 4), pendants[int(h01(a, 2, b, g + 3) * 3)])


def nuages(d, points, g):
    """Des nuages qui frolent le flanc d'une ile (on les traverse)."""
    for i, (cx, y, cz, rx, rz) in enumerate(points):
        for x, yy, z in d.boite(math.floor(cx - rx), y, math.floor(cz - rz), math.ceil(cx + rx), y + 1, math.ceil(cz + rz)):
            k = math.hypot((x - cx) / rx, (z - cz) / rz) + 0.55 * (yy - y) + 0.35 * (lisse(x, yy, z, 2, g + i) - 0.5)
            if k < 0.95:
                d.poser((x, yy, z), NUAGE)


def jardin(d, cases, y, allee, g):
    """Le sol d'une ile : une allee claire (`allee(x, z)` : distance au milieu de l'allee, en cases), des parterres de chaque cote."""
    for x, z in cases:
        k = allee(x, z) + 0.9 * (lisse(x, 0, z, 2.5, g) - 0.5)
        if k < 1.7:
            d.changer((x, y, z), DALLES[int(h01(x, y, z, g + 1) * 6)], {BLONDE, CALCITE})
        elif k > 2.3 and d.changer((x, y, z), HERBE if lisse(x, 1, z, 2.2, g + 2) < 0.75 else MOUSSE, {BLONDE}):
            h = h01(x, 2, z, g + 3)
            if h < 0.62 and d.nu.get((x, y + 1, z), AIR) == AIR:
                d.poser((x, y + 1, z), FLEURS[int(lisse(x, 3, z, 2.0, g + 4) * 0.999 * 4)] if h < 0.45 else S("short_grass"))


def cerisier(d, x, y, z, haut, rayon, g):
    """Un cerisier : `y` la premiere case du tronc."""
    dx, dz = (h01(x, 1, z, g) - 0.5) * 3, (h01(x, 2, z, g) - 0.5) * 3
    tronc = S("cherry_wood", axis="y")
    cime = (round(x + dx), y + haut, round(z + dz))
    d.ligne((x, y, z), cime, tronc)
    for i in range(5):
        a = i * 1.26 + h01(x, i, z, g + 1)
        bout = (round(cime[0] + math.cos(a) * rayon * 0.7), cime[1] + 1 + i % 2, round(cime[2] + math.sin(a) * rayon * 0.7))
        d.ligne((cime[0], cime[1] - 1, cime[2]), bout, tronc)
        d.boule((bout[0], bout[1] + 0.6, bout[2]), rayon * 0.62, 1.7, rayon * 0.62, [feuilles("cherry")], g + 2 + i, creux=0.25)
    d.boule((cime[0], cime[1] + 2.2, cime[2]), rayon * 0.8, 2.0, rayon * 0.8, [feuilles("cherry")], g + 9, creux=0.3)
    r = math.ceil(rayon) + 3
    for xx, zz in rect(cime[0] - r, cime[2] - r, cime[0] + r, cime[2] + r):
        for yy in range(cime[1] + 3, y, -1):
            if d.lire((xx, yy, zz)) == feuilles("cherry"):
                if d.lire((xx, yy - 1, zz)) == AIR and h01(xx, yy, zz, g + 12) < 0.3:
                    d.rideau(xx, yy - 1, zz, 1 + int(h01(xx, 5, zz, g + 13) * 2.4), GRAPPE)
                if d.lire((xx, yy - 1, zz)) != feuilles("cherry"):
                    break


def voile(d, x0, x1, y0, y1, z, creux, g):
    """Une voile carree gonflee : `z` le plan du mat, `creux` de combien elle s'en ecarte au milieu."""
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            u, v = (x - x0 + 0.5) / (x1 - x0 + 1), (y - y0 + 0.5) / (y1 - y0 + 1)
            if y == y0 and 0.25 < u < 0.75:                                # le bas est echancre
                continue
            zz = z + round(creux * math.sin(math.pi * u) ** 0.6 * math.sin(math.pi * min(0.85, v * 0.75 + 0.12)))
            d.poser((x, y, zz), TOILE_BLEUE if abs(u - 0.5) > 0.27 and abs(u - 0.5) < 0.4 else TOILE)


def couloir(d):
    pierres = {BLONDE}
    d.peindre(d.boite(-3, 1, -56, 3, 5, -51), [CALCITE, BLONDE, BLONDE, BLONDE, CIEL], 900, bas=0, haut=6, seulement=pierres, flou=0.25)
    for z in range(-55, -50):
        for x in range(-2, 3):
            d.changer((x, 0, z), CIEL if x == 0 and z % 2 else BLONDE if abs(x) == 2 else QUARTZ)
            d.changer((x, 6, z), S("donjon:dalle_lumineuse") if x == 0 and z == -53 else S("donjon:plafond_lames", axis="x"))
    for x in (-3, 3):                                                      # deux jours sur le ciel de chaque cote
        for z in (-54, -52):
            for y in (2, 3):
                d.changer((x, y, z), S("light_blue_stained_glass"))
            for zz in (z - 1, z + 1):
                for y in range(1, 5):
                    d.changer((x, y, zz), BLONDE if y < 4 else QUARTZ)
    for z in (-56, -50):
        for x in (-2, 2):
            for y in range(1, 5):
                d.changer((x, y, z), PILIER)
        for x in range(-2, 3):
            d.changer((x, 5, z), QUARTZ)
    # la porte sur le ciel : du lierre et des grappes au linteau, un jardin sur le toit
    for x in (-3, 3):                                                      # loin de l'ancrage du retour, qui pend devant la porte
        d.rideau(x, 5, -57, 1 + int(h01(x, 0, 0, 903) * 3), LIERRE)
    for x, z in rect(-3, -56, 3, -51):
        bord = abs(x) == 3 or z in (-56, -51)
        d.poser((x, 7, z), S("donjon:margelle_blanche", type="bottom", waterlogged=False) if bord else HERBE)
        if not bord and h01(x, 0, z, 904) < 0.6:
            d.poser((x, 8, z), FLEURS[int(h01(x, 1, z, 905) * 4)])
    cerisier(d, 1, 8, -54, 4, 2.8, 906)


def iles(d):
    # la premiere : l'allee va du couloir au bord d'ou l'on plane, son lampion pend a la potence
    jardin(d, rect(-4, -61, 4, -57), 0, lambda x, z: abs(x), 910)
    d.changer((0, 0, -62), CIEL)
    for x in (-1, 0, 1):
        d.changer((x, 0, -62), CIEL if x else QUARTZ)
    roche(d, rect(-5, -62, 5, -57), 0, 8, 911)
    flancs(d, rect(-5, -62, 5, -57), 0, 915)
    # le Grand Pas : l'allee file jusqu'au pied de la tour ; rien devant le courant
    jardin(d, rect(-5, -89, 5, -70), -6, lambda x, z: abs(x) - 0.6 * (z < -84) * 3, 920)
    for z in range(-85, -70, 4):                                           # des dalles bleues, comme une piste
        for x in (-1, 0, 1):
            d.changer((x, -6, z), CIEL)
    for x, z in rect(-3, -90, 3, -86):
        d.changer((x, -6, z), CIEL if max(abs(x), abs(z + 88)) in (0, 2) else QUARTZ)
    roche(d, rect(-6, -90, 6, -70) + rect(-5, -98, 5, -91), -6, 11, 921)
    flancs(d, rect(-6, -90, 6, -70), -6, 925)
    # la derniere : un parvis blanc, des parterres, l'allee jusqu'a la cloche
    jardin(d, rect(-5, -133, 5, -118), 15, lambda x, z: abs(x) - 0.8 * (z < -129) * 3, 930)
    for x in (-1, 0, 1):
        d.changer((x, 15, -121), CIEL)
        d.changer((x, 15, -125), CIEL)
    roche(d, rect(-6, -134, 6, -118), 15, 10, 931)
    flancs(d, rect(-6, -134, 6, -118), 15, 935)
    nuages(d, ((-8, -3, -59, 3.2, 2.4), (8.5, -4, -57, 2.6, 2.6), (-9.5, -10, -80, 3, 4), (10, -9, -76, 3.4, 4.2), (9, 10, -128, 2.8, 4), (-9, 9, -123, 3, 3.4)), 940)


def tour(d):
    """La tour : la face du courant passe de la pierre blonde au bleu du ciel ; les autres ont des arcades et du lierre."""
    melange = {BLONDE, CIEL, CALCITE}
    for p in d.boite(-5, -5, -91, 5, 13, -91):
        x, y, z = p
        d.changer(p, PILIER if abs(x) == 5 else QUARTZ if abs(x) == 4 and y % 4 == 0 else degrade(p, TOUR, (y + 5) / 19, 950, e=3.0, flou=0.16, grain=0.03), melange)
    for x, z in rect(-5, -98, 5, -91):
        d.changer((x, 14, z), QUARTZ if abs(x) in (4, 5) or z in (-98, -91) else CIEL if (abs(x), abs(z + 94.5)) in ((0, 0.5), (1, 1.5), (2, 0.5)) else
                  DALLES[int(h01(x, 14, z, 951) * 6)])
    # les trois autres faces : des arcades aveugles, taillees dans la masse (rien ne depasse : on ne s'y rattrape pas en tombant)
    pierre = [BLONDE, BLONDE, BLONDE, CALCITE, BLONDE]
    for y in range(-9, 14):
        for z in range(-98, -90):
            for s in (-1, 1):
                d.changer((5 * s, y, z), QUARTZ if y in (0, 11) or z in (-98, -91) and y > 0 else degrade((5 * s, y, z), pierre, 0.5, 952), melange)
        for x in range(-4, 5):
            d.changer((x, y, -98), QUARTZ if y in (0, 11) else degrade((x, y, -98), pierre, 0.5, 953), melange)
    for y in range(1, 11):
        for s in (-1, 1):
            for z in (-97, -96, -94, -93, -92):
                if y == 10 and z in (-97, -94, -92):
                    continue
                d.changer((4 * s, y, z), CIEL)
                d.creuser((5 * s, y, z), LIERRE if y > 7 - 4 * h01(s, z, 0, 954) and h01(z, s, 1, 955) < 0.6 else AIR, dehors=True)
        for x in (-4, -3, -1, 0, 1, 3, 4):
            if y == 10 and x in (-4, -1, 1, 4):
                continue
            d.changer((x, y, -97), CIEL)
            if abs(x) != 4:
                d.creuser((x, y, -98), LIERRE if y > 7 - 4 * h01(x, 0, 0, 956) and h01(x, 1, 1, 957) < 0.6 else AIR, dehors=True)


def bouquet(d):
    """Sur l'ilot du Relais, un petit cerisier : on voit de loin ou s'accrocher. Dessous, rien que l'ancrage et ses lanternes."""
    for x, z in rect(-3, -115, 3, -109):
        for y in (30, 29):
            if d.plein((x, y, z)) and not d.plein((x, y + 1, z)):
                d.changer((x, y, z), HERBE)
                if h01(x, 0, z, 970) < 0.5 and (x, z) != (1, -113):
                    d.poser((x, y + 1, z), FLEURS[int(h01(x, 1, z, 971) * 4)])
                break
    cerisier(d, 1, 31, -113, 3, 3, 972)


def voilier(d):
    """Derriere la derniere ile, au-dela d'un vide, un rocher trop haut pour s'y poser : deux cerisiers, un mat et ses voiles."""
    base = [(x, z) for x, z in rect(-9, -148, 9, -138) if math.hypot(x / 8.8, (z + 143) / 5.3) < 0.92 + 0.2 * (lisse(x, 0, z, 2.5, 980) - 0.5)]
    for x, z in base:
        h = 19 + int(2.2 * lisse(x, 1, z, 3.5, 981) * (1 - math.hypot(x / 9, (z + 143) / 5.5)) * 2)
        for y in range(12, h + 1):
            d.poser((x, y, z), HERBE if y == h else ROCHE[int(lisse(x, y, z, 2.5, 982) * 0.999 * 7)])
        if h01(x, 2, z, 983) < 0.5:
            d.poser((x, h + 1, z), FLEURS[int(lisse(x, 3, z, 2, 984) * 0.999 * 4)])
    d.dessous(base, 11, 8, ROCHE, 985, PENDANTE)
    for x, z in base:                                                      # le lierre deborde du rocher
        if (x, z + 1) not in base and h01(x, 4, 0, 986) < 0.6:
            d.rideau(x, 19, z + 1, 2 + int(h01(x, 5, 0, 987) * 5), LIERRE)
    for y in range(19, 38):                                                # pas plus haut : de la corniche, l'ancrage du Relais se detache sur le ciel
        d.poser((0, y, -143), MAT, dessus=True)
    for y, demi in ((23, 5), (31, 6), (36, 4)):
        for x in range(-demi, demi + 1):
            d.poser((x, y, -143), S("stripped_birch_log", axis="x"), dessus=True)
    voile(d, -5, 5, 24, 30, -142, 2, 990)
    voile(d, -3, 3, 32, 35, -142, 1, 991)
    for x, y in ((1, 37), (2, 37), (3, 37)):                               # la flamme
        d.poser((x, y, -143), TOILE_BLEUE)
    d.poser((0, 38, -143), S("lantern", hanging=False, waterlogged=False))
    cerisier(d, -6, 20, -143, 4, 4, 992)
    cerisier(d, 6, 20, -142, 3, 4, 994)


def decorer(d):
    d.aile = "tuto_souffles"
    couloir(d)
    iles(d)
    tour(d)
    bouquet(d)
    voilier(d)
    for x, y, z, n in ((0, 4, -53, 10),):
        d.poser((x, y, z), lumiere(n))
