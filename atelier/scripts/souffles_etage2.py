# [claude-build]
"""
souffles_etage2.py - l'etage 2 de la Tour des Souffles (version 3) : la tour de l'escalier qui monte de la salle des soufflets (la porte
d'etain, que la cle ouvre), la Citerne Haute (salle 7), la galerie qui en redescend et le Carillon (salle 8). D'apres le dossier de
conception (§ 6.3, figures 7 et 8) ; les ecarts sont dans atelier/docs/donjon_souffles_plan.md.
Memes coordonnees que souffles_puits.py (x vers l'est, z vers le sud ; le sol de la salle des soufflets est le bloc y 20). Pur calcul :
construire(pied, infos) rend les blocs de l'etage 2, remplace dans ceux du pied la porte d'etain de l'est par celle du sud et complete
`infos["etage2"]`.

Disposition : la porte d'etain est dans le mur sud de la salle des soufflets ; derriere elle une tour a escalier en vis (64 demi-marches)
monte de 32 blocs jusqu'a l'embarcadere de la Citerne Haute, a l'ouest : un bassin sous voute basse (8 de fond, un courant qui repousse
tout nageur sauf le lestee), au bout une cheminee d'eau calme dont la corniche, 11 blocs plus haut, ne s'atteint que par le bond de la
cape puis le grappin. De la corniche, une galerie descend le long du mur sud jusqu'au Carillon : cinq fanions, quatre piliers de 6
portant chacun un bouton-carillon et son ancrage, une alcove haute (pour la paravoile) et la porte du Nid, scellee.
"""
import math

import souffles_pied
import souffles_puits as puits
from suspendu_outils import S, h01

SOL = puits.SOL
# ------------------------------------------------------------------------------------------------ la tour
TOUR = (-33, -27, 21, 27)                                   # x0, x1, z0, z1, murs compris ; la porte est au nord, du cote de la salle
PORTE_SALLE = (-30, SOL + 1, 18)                            # la porte d'etain : dans le mur sud de la salle, entre deux pilastres
PORTE_X = (-31, -29)
PAS = 64                                                    # demi-marches : quatre tours de la cage, 32 blocs
HAUT_TOUR = SOL + 1 + PAS // 2                              # les pieds au sommet : 53
# ------------------------------------------------------------------------------------------------ la Citerne Haute
E2 = HAUT_TOUR - 1                                          # le sol de l'embarcadere (bloc) : 52
PIEDS2 = E2 + 1
FOND = 44                                                   # le sol du bassin (bloc)
EAU = (45, 52)                                              # les blocs d'eau : 8 de fond
VOUTE = 56                                                  # le plafond du bassin (bloc) : trois blocs d'air au-dessus de l'eau
CITERNE = (-77, -34, 21, 50)                                # murs compris
BASSIN_X = (-67, -35)                                       # l'eau sous la voute, courant compris
EMBARCADERE = (-40, -35, 22, 33)                            # x0, x1, z0, z1 : le ponton ou arrive l'escalier
CHEMINEE = (-76, -69, 32, 39)                               # x0, x1, z0, z1 : 8 x 8, eau calme, a ciel ouvert jusqu'a y 74
MUR_CHEMINEE = -68                                          # la paroi percee qui separe le bassin de la cheminee
HAUT_CHEMINEE = 75
CORNICHE = 63                                               # le sol de l'alcove (bloc) : pieds a 64, 11 au-dessus de l'eau (53)
ALCOVE = (-75, -70, 40, 45)                                 # x0, x1, z0, z1 ; la levre de la corniche est le bord de son sol, sur la ligne z0
ANCRE_CITERNE = (-73, CORNICHE + 4, 43)                     # 3,5 au-dessus des pieds de la corniche, a 3,5 de son bord
# le toit de la voute et le dessus de la tour sont hors du parcours : (x0, y0, z0, x1, y1, z1) des pieds qui renvoient au dernier perchoir
HORS_TOIT = ((MUR_CHEMINEE, VOUTE + 2, CITERNE[2], -53, VOUTE + 4, CITERNE[3] - 1),   # la ou le mur de la galerie borde le toit
             (-52, VOUTE + 2, CITERNE[2], CITERNE[1], VOUTE + 4, CITERNE[3]),          # plus a l'est, jusqu'au bord sud
             (TOUR[0], VOUTE + 1, TOUR[2], TOUR[1], VOUTE + 3, TOUR[3]))               # le dessus de la tour, un bloc plus bas
# qui touche aussi la cheminee n'est pas sur le toit (colle a sa paroi, l'arrondi du jeu deborde d'un cheveu)
SAUF_CHEMINEE = (CHEMINEE[0], VOUTE, CHEMINEE[2], CHEMINEE[1], HAUT_CHEMINEE - 1, CHEMINEE[3])
VITESSE_COURANT = 8
NICHE = (-50, 45, 21)                                       # le coffre immerge, dans le mur nord du bassin
NOYES = ((-60, 45, 30), (-52, 45, 40), (-45, 45, 28))
# ------------------------------------------------------------------------------------------------ la galerie et le Carillon
GALERIE_Z = (51, 53)
PALIER_G = (-74, -72)                                       # le palier plat a la sortie du couloir de l'alcove, a 64 de haut
GALERIE_X0 = -72                                            # puis une demi-marche par colonne, jusqu'a x -46 : 51 de haut
GALERIE_COLONNES = 27
CARILLON = (-77, -36, 55, 83)                               # murs compris
SOL_C = 50                                                  # le sol du Carillon (bloc) : pieds a 51
PIEDS_C = SOL_C + 1
TOIT_C = 66
PORTE_C = (-46, -44)                                        # la porte du nord, par ou arrive la galerie
PILIERS = ((-67, 64), (-47, 64), (-67, 74), (-47, 74))      # A a D : centres de piliers de 5 x 5
HAUT_PILIER = 6
FANIONS_X = (-70, -63, -56, -49, -42)
FANIONS_Z = 80
COFFRE_NID = (-56, PIEDS_C, 77)
PORTE_NID = (-36, PIEDS_C, 69)
ALCOVE_HAUTE = (-76, -73, 66, 72)                           # x0, x1, z0, z1 : sol a 60 (bloc), hors de portee sans la paravoile
COFFRE_HAUT = (ALCOVE_HAUTE[0] + 1, 61, (ALCOVE_HAUTE[2] + ALCOVE_HAUTE[3]) // 2)   # le coffre de l'alcove haute (butin, souffles_butin.py)
SQUELETTES = ((-60, PIEDS_C, 62), (-52, PIEDS_C, 76))
BRISE = (-56, 55, 70)
RAPPELS = ((-50, PIEDS_C + 1, 58),)


def _lumiere(b, p):
    if p not in b:
        b[p] = S("light", level=15, waterlogged=False)


def _dalle(x, z):
    return S("smooth_quartz") if (x + z) % 4 else S("donjon:pierre_blonde")


def _mur(x, z):
    return S("donjon:colonne_blonde", axis="y") if (x + z) % 6 == 0 else S("donjon:pierre_blonde")


def _dans(x, z, boite):
    x0, x1, z0, z1 = boite
    return x0 <= x <= x1 and z0 <= z <= z1


def tour_de_la_vis():
    """Les 16 cases d'un tour de la cage, dans l'ordre ou l'escalier les monte : la premiere est au pied de la porte (au nord), on tourne
    vers l'ouest, puis le sud, l'est et le nord."""
    x0, x1, z0, z1 = TOUR
    cx = (x0 + x1) // 2
    return ([(x, z0 + 1) for x in range(cx, x0, -1)] + [(x0 + 1, z) for z in range(z0 + 2, z1 - 1)]
            + [(x, z1 - 1) for x in range(x0 + 1, x1)] + [(x1 - 1, z) for z in range(z1 - 2, z0, -1)]
            + [(x, z0 + 1) for x in range(x1 - 2, cx, -1)])


# ------------------------------------------------------------------------------------------------ la porte d'etain et la tour
def _porte(pied):
    """L'ancienne porte d'etain (mur est) devient un mur ; la nouvelle est au sud : un cadre de cuivre, la porte fermee."""
    x1 = souffles_pied.SALLE[1]
    for y in (SOL + 1, SOL + 2, SOL + 3):
        for z in (10, 11, 12):
            pied[(x1, y, z)] = S("quartz_pillar", axis="y") if z == 12 else S("white_concrete")
    z1 = souffles_pied.SALLE[3]
    for x in range(PORTE_X[0], PORTE_X[1] + 1):
        for y in range(SOL + 1, SOL + 4):
            for z in (z1, z1 + 1, z1 + 2):
                pied.pop((x, y, z), None)
    x, y, z = PORTE_SALLE
    for dx in (-1, 1):
        for dy in (0, 1, 2):
            pied[(x + dx, y + dy, z)] = S("waxed_copper_block")
    pied[(x, y + 2, z)] = S("waxed_chiseled_copper")
    pied[(x, y, z)] = S("iron_door", facing="north", half="lower", hinge="left", open=False, powered=False)
    pied[(x, y + 1, z)] = S("iron_door", facing="north", half="upper", hinge="left", open=False, powered=False)


def _tour(b):
    x0, x1, z0, z1 = TOUR
    cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            b[(x, SOL, z)] = S("smooth_quartz")
            b[(x, HAUT_TOUR + 3, z)] = S("quartz_block")
            for y in range(SOL + 1, HAUT_TOUR + 3):
                if x in (x0, x1) or z in (z0, z1):
                    b[(x, y, z)] = S("donjon:colonne_blonde", axis="y") if (x in (x0, x1) and z in (z0, z1)) else S("quartz_block")
                elif abs(x - cx) <= 1 and abs(z - cz) <= 1:
                    b[(x, y, z)] = S("quartz_pillar", axis="y")
    zs = souffles_pied.SALLE[3]
    for z in range(zs + 1, z0 + 1):                                                      # le passage de la porte a la cage : sol, murs, toit
        for x in range(PORTE_X[0] - 1, PORTE_X[1] + 2):
            dedans = PORTE_X[0] <= x <= PORTE_X[1]
            b[(x, SOL, z)] = S("smooth_quartz")
            for y in range(SOL + 1, SOL + 4):
                if dedans:
                    b.pop((x, y, z), None)
                else:
                    b[(x, y, z)] = S("donjon:pierre_blonde")
            b[(x, SOL + 4, z)] = S("donjon:pierre_blonde")
    _lumiere(b, (-30, SOL + 3, zs + 2))
    tour = tour_de_la_vis()
    for i in range(PAS):
        x, z = tour[i % 16]
        haut = SOL + 1 + (i + 1) / 2
        b[(x, math.ceil(haut) - 1, z)] = S("smooth_quartz_slab", type="bottom" if haut != int(haut) else "top", waterlogged=False)
    for i in (PAS, PAS + 1, PAS + 2):                                                    # le palier, vers l'ouest : la sortie
        x, z = tour[i % 16]
        b[(x, E2, z)] = S("smooth_quartz_slab", type="top", waterlogged=False)
    for y in range(HAUT_TOUR, HAUT_TOUR + 3):                                            # la sortie, dans le mur de la tour
        b.pop((x0, y, z0 + 1), None)
    for y in range(SOL + 4, HAUT_TOUR + 3, 5):
        for x, z in ((x0 + 1, z0 + 1), (x1 - 1, z1 - 1)):
            _lumiere(b, (x, y, z))
    for y in (SOL + 9, SOL + 10, SOL + 19, SOL + 20, SOL + 29, SOL + 30):                # des fenetres de verre sur les cotes
        for z in (z0 + 2, z0 + 4):
            b[(x1, y, z)] = S("donjon:garde_corps", north=False, south=False, east=False, west=False, waterlogged=False)
    for x in range(x0 + 1, x1):                                                          # de la verdure au pied
        if h01(x, 0, z1, 301) < 0.5:
            b.setdefault((x, SOL + 1, z1 - 1), puits.parterre(x, z1, 13))
    souffles_pied._roche(b, x0, x1, zs + 1, z1, SOL - 1, 16, 307)


# ------------------------------------------------------------------------------------------------ la Citerne Haute
def _est_vide(x, y, z):
    """Les cases d'air (ou d'eau) de la Citerne : le bassin sous sa voute, l'ouverture de la paroi, la cheminee."""
    x0, x1, z0, z1 = CITERNE
    if x > MUR_CHEMINEE:
        return x0 < x < x1 and z0 < z < z1 and FOND < y < VOUTE
    if x == MUR_CHEMINEE:
        return CHEMINEE[2] <= z <= CHEMINEE[3] and FOND < y < VOUTE
    return _dans(x, z, CHEMINEE) and FOND < y < HAUT_CHEMINEE


def _citerne(b):
    x0, x1, z0, z1 = CITERNE
    cx0, cx1, cz0, cz1 = CHEMINEE
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            # la paroi est de la cheminee monte aussi haut que les trois autres : sinon on passe de la sur le toit de la voute
            haut = HAUT_CHEMINEE if x < MUR_CHEMINEE or (x == MUR_CHEMINEE and cz0 <= z <= cz1) else VOUTE + 1
            mur = x in (x0, x1) or z in (z0, z1)
            for y in range(FOND, haut + 1):
                if _est_vide(x, y, z):
                    continue
                if y == FOND:
                    b[(x, y, z)] = S("sea_lantern") if x % 8 == 0 and z % 8 == 0 and not mur else S("donjon:carreaux_bassin")
                elif y == VOUTE and MUR_CHEMINEE < x < x1:
                    b[(x, y, z)] = S("donjon:dalle_lumineuse") if x % 6 == 0 and z % 6 == 0 else S("donjon:plafond_lames", axis="x")
                elif mur or y >= VOUTE or (x < MUR_CHEMINEE and y > EAU[1]):
                    b[(x, y, z)] = _mur(x, z)
                else:
                    b[(x, y, z)] = S("donjon:pierre_blonde") if x >= MUR_CHEMINEE else S("stone")
    for x in range(BASSIN_X[0], BASSIN_X[1] + 1):                                       # le bassin : courant vers l'est sous toute la voute
        for z in range(z0 + 1, z1):
            for y in range(EAU[0], EAU[1] + 1):
                b[(x, y, z)] = S("donjon:courant_pertuis", facing="east", vitesse=VITESSE_COURANT, waterlogged=True)
    for x in range(cx0, MUR_CHEMINEE + 1):                                              # la cheminee et l'ouverture de sa paroi : eau calme
        for z in range(cz0, cz1 + 1):
            for y in range(EAU[0], EAU[1] + 1):
                b[(x, y, z)] = S("water", level=0)
    ex0, ex1, ez0, ez1 = EMBARCADERE                                                    # le ponton : plein, au niveau de l'eau
    for x in range(ex0, ex1 + 1):
        for z in range(ez0, ez1 + 1):
            for y in range(FOND + 1, E2):
                b[(x, y, z)] = S("donjon:pierre_blonde")
            b[(x, E2, z)] = _dalle(x, z)
    for y in range(PIEDS2, PIEDS2 + 3):                                                 # la sortie de l'escalier, dans le mur est du bassin
        b.pop((x1, y, ez0), None)
    for x in range(BASSIN_X[0] + 3, BASSIN_X[1], 6):                                    # de la lumiere sous la voute
        for z in (26, 34, 42, 47):
            _lumiere(b, (x, PIEDS2 + 1, z))
    for x, z in ((-38, 24), (-38, 31), (-36, 28)):
        _lumiere(b, (x, PIEDS2 + 1, z))
    for y in (PIEDS2 + 6, PIEDS2 + 12, PIEDS2 + 18):                                    # et dans la cheminee
        for x, z in ((cx0 + 1, cz0 + 1), (cx1 - 1, cz1 - 1), (cx0 + 1, cz1 - 1), (cx1 - 1, cz0 + 1)):
            _lumiere(b, (x, y, z))
    souffles_pied._roche(b, x0, x1, z0, z1, FOND - 1, 18, 311)
    nx, ny, nz = NICHE                                                                  # le coffre immerge : une niche dans le mur nord
    b[NICHE] = S("donjon:coffre_souffles", facing="south", open=False, waterlogged=True)
    b[(nx, ny + 1, nz)] = S("water", level=0)                                          # sous un bloc plein, le coffre ne s'ouvre pas
    for dy in (0, 1):
        b[(nx, ny + dy, nz - 1)] = S("donjon:pierre_blonde")                           # son dos : l'eau ne doit pas fuir dehors
    b[(nx + 1, ny, nz)] = S("sea_lantern")


# ------------------------------------------------------------------------------------------------ la corniche, l'alcove, la galerie
def _alcove(b):
    ax0, ax1, az0, az1 = ALCOVE
    for x in range(ax0, ax1 + 1):
        for z in range(az0, az1 + 1):
            b[(x, CORNICHE, z)] = _dalle(x, z)
            for y in range(CORNICHE + 1, CORNICHE + 8):
                b.pop((x, y, z), None)
            b[(x, CORNICHE + 8, z)] = S("donjon:pierre_blonde")
    ax, ay, az = ANCRE_CITERNE
    for y in range(ay + 1, CORNICHE + 8):
        b[(ax, y, az)] = S("chain", axis="y", waterlogged=False)
    b[ANCRE_CITERNE] = S("donjon:ancrage")
    for p in ((ax0 + 1, CORNICHE + 5, az1), (ax1 - 1, CORNICHE + 5, az1)):
        _lumiere(b, p)
    for z in range(az1 + 1, CITERNE[3] + 1):                                            # le couloir qui mene de l'alcove a la galerie
        for x in range(PALIER_G[0], PALIER_G[1] + 1):
            b[(x, CORNICHE, z)] = _dalle(x, z)
            for y in range(CORNICHE + 1, CORNICHE + 5):
                b.pop((x, y, z), None)
    _lumiere(b, (-73, CORNICHE + 3, 48))


def _galerie(b):
    z0, z1 = GALERIE_Z
    colonnes = [(x, CORNICHE + 1.0) for x in range(PALIER_G[0], PALIER_G[1] + 1)]
    colonnes += [(GALERIE_X0 + i, CORNICHE + 1 - i / 2) for i in range(1, GALERIE_COLONNES)]
    for x, surface in colonnes:
        y = math.ceil(surface) - 1
        for z in range(z0, z1 + 1):
            b[(x, y, z)] = S("smooth_quartz_slab", type="bottom" if surface != int(surface) else "top", waterlogged=False)
            for dy in range(1, 4):
                b[(x, y - dy, z)] = S("donjon:pierre_blonde") if dy < 3 else S("stone")
        if x < GALERIE_X0 + GALERIE_COLONNES - 1:                                       # un garde-corps au sud, sauf devant la porte du Carillon
            b[(x, y + 1, z1 + 1)] = S("donjon:garde_corps", north=False, south=False, east=True, west=True, waterlogged=False)
        if x >= MUR_CHEMINEE:
            # au nord, le toit de la Citerne : un vrai mur (un garde-corps d'un bloc se saute), avec des jours a hauteur d'yeux
            for dy in range(VOUTE + 2 - y, 5):
                jour = dy == 2 and x % 3
                b[(x, y + dy, z0 - 1)] = (S("donjon:garde_corps", north=False, south=False, east=True, west=True, waterlogged=False)
                                          if jour else _mur(x, z0 - 1))
        if x % 5 == 0:
            _lumiere(b, (x, y + 3, z0 + 1))
    xf = GALERIE_X0 + GALERIE_COLONNES - 1
    for x in range(xf, PORTE_C[1] + 2):                                                 # le palier d'arrivee, au niveau du sol du Carillon
        for z in range(z0, CARILLON[2] + 1):
            b[(x, SOL_C, z)] = _dalle(x, z)
            for dy in range(1, 4):
                b[(x, SOL_C - dy, z)] = S("donjon:pierre_blonde")
    for z in range(z0, CARILLON[2]):                                                    # et un garde-corps a l'est du palier
        b[(PORTE_C[1] + 2, PIEDS_C, z)] = S("donjon:garde_corps", north=True, south=True, east=False, west=False, waterlogged=False)


# ------------------------------------------------------------------------------------------------ le Carillon
def _carillon(b):
    x0, x1, z0, z1 = CARILLON
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            mur = x in (x0, x1) or z in (z0, z1)
            b[(x, SOL_C, z)] = _dalle(x, z)
            b[(x, TOIT_C, z)] = S("donjon:dalle_lumineuse") if x % 6 == 0 and z % 6 == 0 else S("donjon:plafond_lames", axis="z")
            if mur:
                for y in range(PIEDS_C, TOIT_C):
                    b[(x, y, z)] = _mur(x, z)
    for x in range(PORTE_C[0], PORTE_C[1] + 1):                                         # la porte du nord, ouverte sur la galerie
        for y in range(PIEDS_C, PIEDS_C + 3):
            b.pop((x, y, z0), None)
    for cx, cz in PILIERS:                                                              # quatre piliers de 6 : un bouton, et son ancrage au-dessus
        sommet = PIEDS_C + HAUT_PILIER
        for x in range(cx - 2, cx + 3):
            for z in range(cz - 2, cz + 3):
                for y in range(PIEDS_C, sommet):
                    bord = abs(x - cx) == 2 or abs(z - cz) == 2
                    b[(x, y, z)] = S("donjon:pierre_blonde") if bord or y == sommet - 1 else S("donjon:colonne_blonde", axis="y")
        b[(cx, sommet, cz + 1)] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=False)
        for y in range(sommet + 4, TOIT_C):
            b[(cx, y, cz)] = S("chain", axis="y", waterlogged=False)
        b[(cx, sommet + 3, cz)] = S("donjon:ancrage")
        for dx, dz in ((-1, -1), (1, -1)):
            _lumiere(b, (cx + dx, sommet + 2, cz + dz))
    for x in FANIONS_X:                                                                  # cinq fanions au fond, sur des mats
        for y in range(PIEDS_C, PIEDS_C + 3):
            b[(x, y, FANIONS_Z)] = S("stripped_oak_log", axis="y")
        b[(x, PIEDS_C + 3, FANIONS_Z)] = S("donjon:manche_a_air", facing="east", force=0)
    for x in range(x0 + 4, x1 - 2, 8):                                                   # des lumieres a hauteur d'homme et sous la voute
        for z in (60, 68, 76, 81):
            _lumiere(b, (x, PIEDS_C + 3, z))
            _lumiere(b, (x, TOIT_C - 2, z))
    for x in range(x0 + 3, x1 - 2, 5):                                                   # du lierre au plafond
        for z in (z0 + 1, z1 - 1):
            for k in range(1, 3 + int(h01(x, 1, z, 321) * 5)):
                b.setdefault((x, TOIT_C - k, z), S("donjon:lierre_rideau"))
    ax0, ax1, az0, az1 = ALCOVE_HAUTE                                                    # l'alcove haute, sous la voute, a l'ecart des piliers
    for x in range(ax0, ax1 + 1):
        for z in range(az0, az1 + 1):
            for y in range(PIEDS_C, 60):
                b[(x, y, z)] = S("donjon:pierre_blonde")
            b[(x, 60, z)] = _dalle(x, z)
    b[COFFRE_HAUT] = S("donjon:coffre_souffles", facing="east", open=False, waterlogged=False)
    _lumiere(b, (ax0 + 2, 63, (az0 + az1) // 2))
    nx, ny, nz = PORTE_NID                                                               # la porte du Nid, scellee jusqu'a la version suivante
    for dz in (-1, 1):
        for dy in (0, 1, 2):
            b[(nx, ny + dy, nz + dz)] = S("waxed_copper_block")
    b[(nx, ny + 2, nz)] = S("waxed_chiseled_copper")
    b[(nx, ny, nz)] = S("iron_door", facing="west", half="lower", hinge="left", open=False, powered=False)
    b[(nx, ny + 1, nz)] = S("iron_door", facing="west", half="upper", hinge="left", open=False, powered=False)
    rx, ry, rz = RAPPELS[0]
    b[(rx, ry - 1, rz)] = S("donjon:pierre_blonde")
    b[RAPPELS[0]] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    souffles_pied._roche(b, x0, x1, z0, z1, SOL_C - 1, 14, 331)


# ------------------------------------------------------------------------------------------------ l'ensemble
def construire(pied, infos):
    b = {}
    _porte(pied)
    _tour(b)
    _citerne(b)
    _alcove(b)
    _galerie(b)
    _carillon(b)
    plateforme = puits.plateforme
    ex0, ex1, ez0, ez1 = EMBARCADERE
    ax0, ax1, az0, az1 = ALCOVE
    nouvelles = {
        "embarcadere": plateforme("L'embarcadere", E2, ex0, ex1, ez0, ez1, (0.0, 0.0), (-37.5, PIEDS2, 27.5, 90), False),
        "corniche_citerne": plateforme("La corniche de la Citerne", CORNICHE, ax0, ax1, az0 + 1, az1, (0.0, 0.0),
                                       (-72.5, CORNICHE + 1, 43.5, 0), False),
        "carillon": plateforme("Le Carillon", SOL_C, CARILLON[0] + 1, CARILLON[1] - 1, CARILLON[2] + 1, CARILLON[3] - 1, (0.0, 0.0),
                               (-45.5, PIEDS_C, 57.5, 0), False),
    }
    infos["plateformes"] = {**infos["plateformes"], **nouvelles}
    infos["ancres"] = [*infos["ancres"], ANCRE_CITERNE, *[(cx, PIEDS_C + HAUT_PILIER + 3, cz) for cx, cz in PILIERS]]
    zs = souffles_pied.SALLE[3]
    infos["etage2"] = {
        "porte": {"pos": PORTE_SALLE, "cases": [(PORTE_SALLE[0], PORTE_SALLE[1], zs), (PORTE_SALLE[0], PORTE_SALLE[1] + 1, zs)],
                  "zone": (PORTE_X[0] - 2, SOL + 1, zs - 5, PORTE_X[1] + 2, SOL + 3, zs)},
        "tour": {"pas": PAS},
        "citerne": {"zone": (ex0, PIEDS2, ez0, ex1, PIEDS2 + 2, ez1), "noyes": list(NOYES), "niche": NICHE, "alcove": ALCOVE,
                    "ancre": ANCRE_CITERNE, "cheminee": CHEMINEE},
        "carillon": {"zone": (CARILLON[0] + 1, PIEDS_C, CARILLON[2] + 1, CARILLON[1] - 1, TOIT_C - 1, CARILLON[3] - 1),
                     "boutons": [(cx, PIEDS_C + HAUT_PILIER, cz + 1) for cx, cz in PILIERS],
                     "fanions": [(x, PIEDS_C + 3, FANIONS_Z) for x in FANIONS_X], "coffre": COFFRE_NID, "porte_nid": PORTE_NID,
                     "squelettes": list(SQUELETTES), "brise": BRISE, "rappels": list(RAPPELS), "alcove_haute": ALCOVE_HAUTE},
        "rappels": list(RAPPELS),
        "toit": {"boites": list(HORS_TOIT), "sauf": SAUF_CHEMINEE},
    }
    return b
