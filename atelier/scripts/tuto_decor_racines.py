# [claude-build]
"""tuto_decor_racines.py - le decor de l'aile des Racines : la forteresse du Donjon Suspendu (briques et paves moussus, ogives, poutres,
lanternes), qu'un grand arbre a prise. Il pousse sur le toit du Tirant ; ses racines descendent le long des murs, y ont ouvert des breches
par ou entre le jour, et pendent sous la roche. Regles et cases reservees : tuto_decor.py."""
import math

from suspendu_outils import AIR, S, h01
from tuto_decor import VERS, dalle, degrade, escalier, feuilles, lisse, lumiere

RACINE = S("mangrove_roots", waterlogged=False)
ECORCE = S("spruce_wood", axis="y")
PENDANTE, LIERRE = S("donjon:racines_pendantes"), S("donjon:lierre_rideau")
MOUSSE, PAVE_MOUSSU, TERRE = S("moss_block"), S("mossy_cobblestone"), S("rooted_dirt")
CHAINE, LANTERNE = S("chain", axis="y", waterlogged=False), S("lantern", hanging=True, waterlogged=False)
SCULPTE, ANDESITE = S("chiseled_stone_bricks"), S("polished_andesite")
CHAMPILAMPE = S("shroomlight")
MUR = [S("tuff"), PAVE_MOUSSU, S("mossy_stone_bricks"), S("mossy_stone_bricks"), S("stone_bricks"), S("stone_bricks"), S("cracked_stone_bricks"),
       S("stone_bricks"), S("stone_bricks")]
ROCHE = [PAVE_MOUSSU, S("stone"), S("andesite"), S("stone"), S("tuff"), S("tuff"), S("deepslate", axis="y")]
SOL = [TERRE, MOUSSE, PAVE_MOUSSU, PAVE_MOUSSU, S("cobblestone"), S("stone_bricks"), S("andesite")]
PLANCHER = [S("oak_planks"), S("spruce_planks"), S("spruce_planks"), S("dark_oak_planks"), S("spruce_planks")]
FEUILLAGE = [feuilles("oak"), feuilles("azalea"), feuilles("oak"), feuilles("oak")]
HERBES = [S("short_grass"), S("fern"), S("short_grass"), S("azure_bluet")]

# les salles : boite de la coquille, puis les x des nervures (les memes dedans et dehors)
BOITES = {"couloir": (-21, 0, -3, -15, 6, 3), "garde": (-31, -1, -7, -21, 8, 7), "fosse": (-52, -1, -6, -32, 11, 6),
          "cheminee": (-63, -1, -6, -53, 18, 6), "massif": (-77, 0, -5, -64, 10, 5), "tirant": (-77, 10, -5, -64, 22, 5)}
VIDE_DU_FOSSE = (-44, -37)


def rondin(axe):
    return S("oak_log", axis=axe)


def breche(d, centre, rayon, g):
    """Un mur (ou un toit) que les racines ont ouvert : leur treillis laisse entrer le jour, la mousse gagne autour. Dans un mur, une maille sur
    deux est a jour (une case seule, haut dans le mur : personne n'y passe)."""
    x, y, z = centre
    r = math.ceil(rayon) + 1
    for p in d.boite(x - r, y - r, z - r, x + r, y + r, z + r):
        if d.nu.get(p, AIR) == AIR or sum(p[i] != centre[i] for i in range(3)) > 2:
            continue
        k = math.dist(p, centre) / rayon + 0.5 * (h01(*p, g) - 0.5)
        if k < 0.85:
            plan = (p[0] + p[2] + p[1]) % 2 == 0 and p[1] != y + r
            if d.changer(p, RACINE) and plan and k < 0.62 and d.nu.get((p[0], p[1] + 1, p[2]), AIR) != AIR and d.nu.get((p[0], p[1] - 1, p[2]), AIR) != AIR:
                d.trouer(p, LIERRE if h01(*p, g + 2) < 0.4 else PENDANTE)
        elif k < 1.25:
            d.changer(p, MOUSSE if h01(*p, g + 1) < 0.45 else S("mossy_stone_bricks") if h01(*p, g + 1) < 0.8 else PAVE_MOUSSU)


def murs(d):
    pierres = {S("mossy_stone_bricks"), PAVE_MOUSSU, S("stone_bricks")}
    for i, (nom, (x0, y0, z0, x1, y1, z1)) in enumerate(BOITES.items()):
        peau = [p for p in d.boite(x0, y0, z0, x1, y1, z1) if p[0] in (x0, x1) or p[2] in (z0, z1) or p[1] == y1 or nom == "massif"]
        d.peindre(peau, ROCHE[::-1] if nom == "massif" else MUR, 610 + i, seulement=pierres)
    # la face de la mezzanine de la Cheminee et le contrefort du Tirant : des assises de pierre, pas un seul pave
    d.peindre(d.boite(-62, 1, -5, -59, 9, 5), MUR, 618, seulement=pierres)
    d.peindre(d.boite(-71, 11, -4, -71, 21, 4), MUR, 619, seulement=pierres)
    d.peindre(d.boite(-76, 11, -4, -75, 15, -2), MUR, 620, seulement=pierres)
    # sous le Fosse, les murs pendent en s'effritant
    d.peindre(d.boite(-44, -4, -6, -37, -2, 6), MUR[:4], 621, seulement=pierres)
    # les sols : terre, mousse et paves par plaques ; les planchers en deux bois
    for x0, x1, z in ((-21, -15, 2), (-30, -22, 6), (-36, -33, 5), (-51, -45, 5), (-62, -53, 5)):
        for p in d.boite(x0, 0, -z, x1, 0, z):
            bord = min(1.0, max(0.0, (abs(p[2]) - 1.2) / (z - 1.2)))          # un chemin de pierre au milieu, la mousse et la terre au pied des murs
            d.changer(p, degrade(p, SOL, 0.78 - 0.66 * bord, 625, e=2.6, flou=0.42), {PAVE_MOUSSU, MOUSSE, TERRE, S("stone_bricks")})
    noir = {S("dark_oak_planks")}
    for p in d.boite(-76, 10, -4, -65, 10, 4) + d.boite(-62, 10, -5, -59, 10, 5) + d.boite(-20, 6, -2, -16, 6, 2):
        d.changer(p, rondin("z") if p[0] % 5 == 3 else degrade(p, PLANCHER, 0.5, 626, e=2.5, flou=0.8), noir)
    for p in d.boite(-76, 16, -4, -75, 16, -2) + d.boite(-58, 6, 3, -55, 6, 5) + d.boite(-27, 1, -6, -25, 1, -6):
        d.changer(p, S("spruce_planks"), noir)


def portes(d):
    """Chaque passage est tenu par un cadre de rondins, comme une galerie."""
    for x, y in ((-21, 1), (-31, 1), (-32, 1), (-53, 1), (-52, 1), (-64, 11), (-63, 11), (-71, 11)):
        haut = 4 if y == 1 else 3
        for z in (-2, 2):
            for k in range(haut):
                d.changer((x, y + k, z), rondin("y"))
        for z in range(-2, 3):
            d.changer((x, y + haut, z), rondin("z"))


def nervures(d):
    # la salle de garde : des fermes de bois sur les poteaux
    for x in (-29, -23):
        for z in (-6, 6):
            for y in range(1, 8):
                d.changer((x, y, z), rondin("y"))
        for z in range(-5, 6):
            d.poser((x, 7, z), rondin("z"), dessus=True)
        for z, vers in ((-5, "north"), (5, "south")):
            d.poser((x, 6, z), escalier("oak", vers, haut=True))
    # le Fosse : des ogives de pierre, une lanterne pendue de chaque cote
    for x in (-51, -45, -39, -33):
        for z in (-6, 6):
            for y in range(1, 11):
                d.changer((x, y, z), SCULPTE if y == 7 else ANDESITE)
            s, vers = (-1, "north") if z < 0 else (1, "south")
            d.poser((x, 8, z - s), escalier("polished_andesite", vers, haut=True))
            d.poser((x, 9, z - s), ANDESITE)
            d.poser((x, 9, z - 2 * s), escalier("polished_andesite", vers, haut=True))
            if x in (-45, -39):
                d.poser((x, 9, z - 3 * s), CHAINE)
                d.poser((x, 8, z - 3 * s), LANTERNE)
        for z in range(-5, 6):
            d.poser((x, 10, z), ANDESITE, dessus=True)
    # la Cheminee et le Tirant : des poutres sous le toit (les chaines des lanternes du Tirant s'y accrochent enfin)
    for x, y, demi in ((-61, 17, 5), (-57, 17, 5), (-67, 21, 4), (-74, 21, 4)):
        for z in range(-demi, demi + 1):
            d.poser((x, y, z), rondin("z"), dessus=True)
        for z, vers in ((-demi, "north"), (demi, "south")):
            d.poser((x, y - 1, z), escalier("oak", vers, haut=True))
    for z in (-4, 4):                                                     # le mur de la herse, entre deux montants
        for y in range(11, 22):
            d.changer((-71, y, z), rondin("y"))
    for z in range(-3, 4):
        d.changer((-71, 19, z), rondin("z"))


def breches(d):
    for i, (c, r) in enumerate((((-26, 5, -7), 1.9), ((-28, 5, 7), 1.7), ((-42, 7, -6), 2.4), ((-36, 7, 6), 1.8), ((-48, 7, 6), 2.0), ((-41, 11, 1), 2.6),
                                ((-59, 12, -6), 2.4), ((-57, 18, -1), 2.7), ((-53, 13, 2), 1.9), ((-67, 18, 5), 1.9), ((-77, 16, 2), 2.0), ((-73, 22, 0), 2.4),
                                ((-67, 22, -1), 1.8), ((-68, 15, -5), 1.6))):
        breche(d, c, r, 640 + 3 * i)


def veine(d, depart, dedans, g, longueur=4):
    """Une racine qui descend a plat dans un mur, jette une radicelle de temps en temps, puis court sur le sol vers le milieu de la salle, un
    peu de mousse autour. Elle prend la place de la pierre : rien ne depasse, ni appui ni obstacle."""
    x, y, z = depart
    a, b = dedans
    pierre, sols = {*MUR, *ROCHE, MOUSSE, S("cobblestone")}, {*SOL}

    def grave(p, etat, parmi):
        return d.lire(p) in parmi and d.changer(p, etat)

    s, droit, coudes = (-1 if h01(x, y, z, g) < 0.5 else 1), 0, 0
    while y >= 1:
        grave((x, y, z), ECORCE, pierre)
        droit += 1
        if droit >= 2 and h01(x, y, z, g + 1) < 0.5:                       # elle descend toujours du meme cote, par longs pas : une racine, pas un labyrinthe
            if not coudes or h01(x, y, z, g + 2) < 0.45:                   # une radicelle part de l'autre cote et s'arrete vite : le jour passe au travers
                for n in range(1, 2 + int(h01(x, y, z, g + 3) * 2)):
                    grave((x - s * n * abs(b), y - n // 2, z - s * n * abs(a)), RACINE, pierre)
            coudes += 1
            x, z, droit = x + s * abs(b), z + s * abs(a), 0
            grave((x, y, z), ECORCE, pierre)
        y -= 1
    for n in range(1, longueur + int(h01(x, 0, z, g + 4) * 3)):
        x, z = x + a, z + b
        k = h01(x, 0, z, g + 5)
        if k < 0.3 or k > 0.75:
            s = -1 if k < 0.3 else 1
            grave((x, 0, z), ECORCE, sols)
            x, z = x + s * abs(b), z + s * abs(a)
        grave((x, 0, z), ECORCE if n < longueur else RACINE, sols)
        for u, v in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if h01(x + u, 0, z + v, g + 6) < 0.6:
                grave((x + u, 0, z + v), MOUSSE if h01(x + u, 1, z + v, g + 7) < 0.75 else TERRE, sols)


def veines(d):
    for i, (p, dedans, n) in enumerate((((-17, 5, -3), (0, 1), 0), ((-20, 5, 3), (0, -1), 1),
                                        ((-27, 6, -7), (0, 1), 5), ((-24, 7, -7), (0, 1), 3), ((-29, 6, 7), (0, -1), 4), ((-26, 7, 7), (0, -1), 3), ((-22, 7, 7), (0, -1), 4),
                                        ((-43, 9, -6), (0, 1), 0), ((-36, 9, 6), (0, -1), 3), ((-35, 7, -6), (0, 1), 4), ((-47, 8, 6), (0, -1), 3),
                                        ((-49, 9, 6), (0, -1), 3), ((-50, 8, -6), (0, 1), 4), ((-59, 11, -6), (0, 1), 0), ((-57, 16, -6), (0, 1), 4), ((-53, 13, 1), (-1, 0), 3),
                                        ((-53, 15, -3), (-1, 0), 3), ((-58, 16, 6), (0, -1), 0))):
        veine(d, p, dedans, 680 + 9 * i, n)


def niches(d):
    """Des niches eclairees, dans un mur epaissi vers le dehors."""
    for x, y, z in ((-25, 3, 7), (-34, 6, -6), (-48, 6, -6), (-42, 6, 6)):
        s = 1 if z > 0 else -1
        for p in d.boite(x - 2, y - 1, z + s, x + 2, y + 3, z + s):
            d.poser(p, degrade(p, MUR, 0.55, 660))
        d.ecrire((x, y + 1, z + s), CHAMPILAMPE)
        # dehors, une petite echauguette : un fond, une console, un toit
        for a in (-1, 0, 1):
            for b in (0, 1, 2):
                d.poser((x + a, y + b, z + 2 * s), degrade((x + a, y + b, z), MUR, 0.5, 661))
            d.poser((x + a, y - 1, z + 2 * s), escalier("stone_brick", VERS[(0, -s)], haut=True))
            d.poser((x + a, y + 3, z + 2 * s), escalier("spruce", VERS[(0, -s)]))
        for a in range(-2, 3):
            d.poser((x + a, y - 2, z + s), escalier("mossy_stone_brick", VERS[(0, -s)], haut=True))
            d.poser((x + a, y + 4, z + s), escalier("spruce", VERS[(0, -s)]))
        for p in d.boite(x - 1, y, z, x + 1, y + 2, z):
            coin = p[0] != x and p[1] == y + 2
            if coin:
                continue
            d.creuser(p, PENDANTE if p[1] == y + 2 else AIR)
        for a, vers in ((-1, "west"), (1, "east")):                       # l'arc du haut
            d.changer((x + a, y + 2, z), SCULPTE)
        for a in (-1, 0, 1):
            d.changer((x + a, y - 1, z), ANDESITE)


def dedans(d):
    # les rideaux de racines et de lierre, contre les murs et sous les breches des toits
    for x, y, z, n, e in ((-30, 7, -5, 3, PENDANTE), (-22, 7, 4, 4, PENDANTE), (-30, 7, 3, 2, LIERRE), (-24, 7, -6, 3, LIERRE), (-28, 7, 6, 2, LIERRE),
                          (-41, 10, 1, 4, PENDANTE), (-42, 10, 0, 2, PENDANTE), (-40, 10, 2, 3, LIERRE), (-42, 10, -5, 5, LIERRE), (-41, 10, -5, 3, PENDANTE),
                          (-47, 10, 5, 4, LIERRE), (-48, 10, 5, 2, PENDANTE), (-36, 10, 5, 4, PENDANTE), (-37, 10, 5, 6, LIERRE), (-35, 10, -5, 3, LIERRE),
                          (-54, 17, 3, 6, LIERRE), (-54, 17, 1, 4, PENDANTE), (-59, 17, -5, 7, LIERRE), (-60, 17, -5, 4, PENDANTE), (-56, 17, -5, 5, LIERRE),
                          (-58, 17, -1, 3, PENDANTE), (-56, 17, -2, 2, PENDANTE), (-62, 17, -2, 3, LIERRE),
                          (-66, 21, 4, 5, LIERRE), (-68, 21, 4, 3, PENDANTE), (-66, 21, -1, 2, PENDANTE), (-69, 21, -4, 5, LIERRE), (-65, 21, 2, 3, LIERRE),
                          (-76, 21, 3, 5, PENDANTE), (-76, 21, 4, 7, LIERRE), (-73, 21, 1, 3, PENDANTE), (-72, 21, 2, 2, LIERRE), (-72, 21, -4, 3, LIERRE)):
        d.rideau(x, y, z, n, e)
    # des fougeres au pied des murs, la ou le sol est de mousse ou de terre, jamais au bord du vide
    for x0, x1, m in ((-30, -22, 6), (-35, -33, 5), (-51, -47, 5), (-58, -54, 5)):
        for x in range(x0, x1 + 1):
            for z in range(-m, m + 1):
                if abs(z) >= 3 and d.lire((x, 0, z)) in (MOUSSE, TERRE) and h01(x, 1, z, 671) < 0.32:
                    d.poser((x, 1, z), HERBES[int(h01(x, 2, z, 672) * 3)])
    # un fond de lumiere : la salle reste sombre, mais on lit les murs
    for x, y, z, n in ((-17, 4, 0, 14), (-28, 4, 4, 14), (-24, 4, 3, 14), (-28, 4, -3, 14), (-24, 5, -4, 14), (-34, 7, 3, 13), (-41, 6, -3, 13), (-41, 6, 3, 13), (-47, 7, 0, 13), (-56, 9, 0, 13),
                       (-60, 14, 0, 13), (-56, 3, -3, 12), (-67, 16, 0, 14), (-67, 13, -2, 13), (-74, 14, 2, 14)):
        d.poser((x, y, z), lumiere(n))


def contrefort(d, x, z, s, y0, y1, g):
    """Un contrefort a deux ressauts contre une face z ; `s` : le dehors."""
    vers = VERS[(0, -s)]
    milieu = y0 + (y1 - y0) * 6 // 10
    for y in range(y0, y1):
        d.poser((x, y, z + s), degrade((x, y, z), MUR, 0.75 * (y - y0) / (y1 - y0) + 0.05, g))
    d.poser((x, y1, z + s), escalier("stone_brick", vers))
    for y in range(y0, milieu):
        d.poser((x, y, z + 2 * s), degrade((x, y, z), MUR, 0.6 * (y - y0) / (y1 - y0), g + 1))
    d.poser((x, milieu, z + 2 * s), escalier("mossy_stone_brick", vers))


def dehors(d):
    d.aile = "tuto_racines"
    for nom, xs in (("garde", (-29, -23)), ("fosse", (-51, -45, -39, -33)), ("cheminee", (-61, -55)), ("tirant", (-76, -71, -66))):
        x0, y0, z0, x1, y1, z1 = BOITES[nom]
        y0 = 0 if nom == "tirant" else y0
        for x in xs:
            for z, s in ((z0, -1), (z1, 1)):
                contrefort(d, x, z, s, y0, y1 - 2, 680 + abs(x))
    for z in (-4, 0, 4):                                                  # le bout de l'aile
        for y in range(0, 20):
            d.poser((-78, y, z), degrade((-78, y, z), MUR, 0.04 * y, 690))
        d.poser((-78, 20, z), escalier("stone_brick", "east"))
        for y in range(0, 11):
            d.poser((-79, y, z), degrade((-79, y, z), MUR, 0.05 * y, 691))
        d.poser((-79, 11, z), escalier("mossy_stone_brick", "east"))
    # la corniche et le parapet, ebreches
    for i, nom in enumerate(("couloir", "garde", "fosse", "cheminee", "tirant")):
        x0, _, z0, x1, y1, z1 = BOITES[nom]
        for x in range(x0 - 1, x1 + 2):
            for z in range(z0 - 1, z1 + 2):
                a = -1 if x < x0 else 1 if x > x1 else 0
                b = -1 if z < z0 else 1 if z > z1 else 0
                if (a != 0) == (b != 0) or lisse(x, y1, z, 2.6, 700 + i) < 0.27:
                    continue
                d.poser((x, y1, z), escalier("mossy_stone_brick" if h01(x, 0, z, 701) < 0.5 else "stone_brick", VERS[(-a, -b)], haut=True))
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if (x in (x0, x1) or z in (z0, z1)) and (x + z) % 3 and lisse(x, y1, z, 3.0, 705 + i) > 0.4:
                    d.poser((x, y1 + 1, z), S("mossy_stone_bricks") if (x + z) % 3 == 1 else dalle("mossy_stone_brick"))


def toits(d):
    """La foret a pris les toits : de petites buttes de terre et de mousse, des herbes, du lierre qui deborde."""
    for i, nom in enumerate(("garde", "fosse", "cheminee", "tirant")):
        x0, _, z0, x1, y1, z1 = BOITES[nom]
        for x in range(x0 + 1, x1):
            for z in range(z0 + 1, z1):
                bord = min(x - x0, x1 - x, z - z0, z1 - z)
                n = int(min(bord, 3) * 1.1 * lisse(x, 0, z, 4.0, 720 + i) + 0.35 * h01(x, 1, z, 721))
                if d.lire((x, y1, z)) == RACINE:                          # la breche reste ouverte sur le ciel
                    continue
                for k in range(1, n + 1):
                    d.poser((x, y1 + k, z), (MOUSSE if lisse(x, 2, z, 3, 722) > 0.5 else S("grass_block", snowy=False)) if k == n else S("dirt"))
                if n and d.lire((x, y1 + n, z))[0] in ("minecraft:moss_block", "minecraft:grass_block") and h01(x, 3, z, 723) < 0.4:
                    d.poser((x, y1 + n + 1, z), HERBES[int(h01(x, 4, z, 724) * 4)])
        for x in range(x0 - 1, x1 + 2):
            for z in (z0 - 1, z1 + 1):
                if d.lire((x, y1 - 1, z)) == AIR and lisse(x, 5, z, 2.2, 725 + i) > 0.55:
                    d.rideau(x, y1 - 1, z, 2 + int(h01(x, 6, z, 726) * 6), LIERRE)


def arbre(d):
    """Le grand arbre, sur le toit du Tirant : on reconnait l'aile de loin."""
    tronc = [(-69.0, 23, 0.0), (-68.6, 26, 0.6), (-67.6, 29, 0.4), (-67.0, 32, -0.4)]
    for (ax, ay, az), (bx, by, bz) in zip(tronc, tronc[1:]):
        for y in range(ay, by + 1):
            k = (y - ay) / (by - ay)
            cx, cz = ax + (bx - ax) * k, az + (bz - az) * k
            r = 2.3 - 0.11 * (y - 23) + (0.9 if y < 25 else 0)
            for x in range(-73, -62):
                for z in range(-5, 6):
                    if math.hypot(x - cx, z - cz) < r + 0.3 * (h01(x, y, z, 740) - 0.5):
                        d.poser((x, y, z), ECORCE, dessus=True)
    cime = (-67, 31, 0)
    masses = (((-67, 37, 0), 6.5, 3.6, 6.0), ((-74, 34, 4), 4.6, 2.8, 4.2), ((-60, 34, -4), 5.0, 3.0, 4.2), ((-64, 34, 6), 4.0, 2.6, 3.8), ((-71, 35, -6), 4.4, 2.8, 3.8))
    for c, rx, ry, rz in masses:
        d.ligne(cime, (c[0], c[1] - 1, c[2]), ECORCE)
        d.ligne((cime[0], cime[1] - 1, cime[2]), (c[0], c[1] - 2, c[2]), ECORCE)
    for i, (c, rx, ry, rz) in enumerate(masses):
        d.boule(c, rx, ry, rz, FEUILLAGE, 750 + i, creux=0.45)
    # les grosses racines : elles debordent du toit et descendent les murs
    for chemin in (((-70, 23, 3), (-71, 23, 6), (-72, 18, 6), (-69, 12, 6), (-72, 6, 6), (-70, -2, 6)), ((-69, 12, 6), (-65, 7, 6), (-65, 1, 6)),
                   ((-66, 23, 2), (-63, 23, 3), (-63, 19, 4), (-59, 19, 7), (-58, 13, 7), (-60, 6, 7), (-57, -1, 7)),
                   ((-70, 23, -3), (-69, 23, -6), (-68, 17, -6), (-71, 11, -6), (-68, 4, -6), (-69, -3, -6)), ((-68, 17, -6), (-64, 14, -7), (-63, 8, -7), (-65, 2, -7)),
                   ((-72, 23, 0), (-78, 23, 2), (-78, 15, 2), (-78, 8, 1), (-78, 1, 2))):
        for a, b in zip(chemin, chemin[1:]):
            for p in d.ligne(a, b, ECORCE, dessus=True):
                if h01(*p, 760) < 0.4:
                    d.poser((p[0] + (1 if h01(*p, 761) < 0.5 else -1), p[1], p[2]), RACINE)


def dessous(d):
    def pave(x0, x1, z):
        return [(x, k) for x in range(x0, x1 + 1) for k in range(-z, z + 1)]
    # la roche s'arrete a trois blocs du vide du Fosse : du bord, on doit voir le ciel dessous
    d.dessous(pave(-33, -21, 6) + [(x, z) for x in range(-31, -20) for z in (-7, 7)], -2, 9, ROCHE, 770, PENDANTE)
    d.dessous(pave(-77, -48, 6), -2, 13, ROCHE, 773, PENDANTE)
    d.dessous(pave(-20, -16, 3), -1, 3, ROCHE, 776, PENDANTE)
    for x in range(VIDE_DU_FOSSE[0], VIDE_DU_FOSSE[1] + 1):               # au ras des murs, hors du vide ou l'on tombe
        for z in (-6, 6):
            if h01(x, 0, z, 779) < 0.6:
                d.rideau(x, -6, z, 1 + int(h01(x, 1, z, 780) * 4), PENDANTE)


def decorer(d):
    d.aile = "tuto_racines"
    murs(d)
    portes(d)
    nervures(d)
    niches(d)
    breches(d)
    veines(d)
    dedans(d)
    dessous(d)
    dehors(d)
    arbre(d)
    toits(d)
