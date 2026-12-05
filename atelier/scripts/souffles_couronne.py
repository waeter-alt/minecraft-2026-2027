# [claude-build]
"""
souffles_couronne.py - la fin de la Tour des Souffles (version 6a) : derriere la Porte des Trois Pennes, un couloir, l'escalier du ciel (32
demi-marches), la passerelle, puis la Couronne (une ile ronde de 44 de large : un bassin et ses deux roues, quatre mats a ancrage et a hune) ou vit le
Seraphin, et en contrebas le lac ou finit le Grand Saut. D'apres le dossier de conception (§ 7) ; les ecarts sont dans
atelier/docs/donjon_souffles_plan.md : la Couronne est une ile a part, au sud (la cime de l'arbre geant occupe le dessus du Puits).
Memes coordonnees que souffles_puits.py. Pur calcul : construire(puits_blocs, infos) rend les blocs, perce la paroi du Puits derriere la porte
et complete `infos["couronne"]`, `infos["plateformes"]` et `infos["ancres"]`.
"""
import math

import souffles_aile_a as aa
import souffles_pied
import souffles_puits as puits
from suspendu_outils import S, h01

Y0 = puits.ETAGES[4]                                        # 84 : le perron
Y1 = Y0 + 16                                                # 100 : le sol de la Couronne (on y marche a 101)
PORTE_Z = (-12, -10)                                        # la largeur de la porte (aile A : FACADE_Z sans les pilastres)
PASSAGE_X = (-23, -17)                                      # le couloir derriere la porte, a travers la paroi
PALIER = (-26, -24, -12, -8)                                # x0, x1, z0, z1 : le pied de l'escalier
ESCALIER_X, ESCALIER_Z0, MARCHES = (-26, -24), -7, 32
PALIER_HAUT = (-26, -24, 25, 31)
PASSERELLE = (PALIER_HAUT, (-23, 1, 29, 31), (-1, 1, 32, 35))
CENTRE, RAYON, RAYON_BASSIN = (0, 58), 22.4, 7.4
MATS = tuple((CENTRE[0] + dx, CENTRE[1] + dz) for dx in (-11, 11) for dz in (-11, 11))
Y_ANCRE = Y1 + 13
Y_HUNE = Y_ANCRE - 3                                        # on s'y tient deux blocs sous l'ancrage, pour frapper le Roc perche
# ronde, de 5 de large : carree, ses coins cacheraient l'ancrage depuis le sol jusqu'a 13,5 blocs du mat en diagonale
HUNE = tuple((i, j) for i in range(-2, 3) for j in range(-2, 3) if 0 < i * i + j * j <= 4)
ROUES = ((-4, Y1 - 5, CENTRE[1]), (4, Y1 - 5, CENTRE[1]))
OUVERTURE_NORD = tuple((x, 36) for x in (-1, 0, 1))
BORD_EST = tuple((22, Y1 + 1, z) for z in range(56, 61))    # le garde-corps qui s'ouvre a la victoire : le Grand Saut
COFFRES = tuple((-18, Y1 + 1, z) for z in (52, 54, 56, 60, 62, 64))
APPARITION = (0.5, 112.0, 69.5)                             # ou le Seraphin apparait, face a qui entre
PERCHE = (0.5, Y1 + 11.0, 58.5)                             # le Siege : 10 au-dessus du sol, au centre ; on l'atteint en plongeant d'un mat
LAC, Y_LAC, R_EAU, R_RIVE = (36, 58), 28, 14.0, 17.4
CLOCHES = ((36, Y_LAC + 1, 43), (51, Y_LAC + 1, 58))
AUTOUR = tuple((dx, dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1) if dx or dz)


def _garde():
    return S("donjon:garde_corps", north=False, south=False, east=False, west=False, waterlogged=False)     # raccorde apres (puits.raccorder)


def _pierre(x, y, z, graine):
    h = h01(x, y, z, graine)
    return S("stone") if h < 0.45 else S("tuff") if h < 0.75 else S("andesite") if h < 0.9 else S("mossy_cobblestone")


def rond(centre, rayon):
    cx, cz = centre
    n = int(rayon) + 1
    return {(x, z) for x in range(cx - n, cx + n + 1) for z in range(cz - n, cz + n + 1) if (x - cx) ** 2 + (z - cz) ** 2 <= rayon * rayon}


def _dessous(b, centre, rayon, haut, couches, pente, graine, sauf=lambda x, y, z: False):
    """Un cone de roche sous une ile ronde, sans rien remplacer ni deborder de son disque."""
    dans = rond(centre, rayon)
    for k in range(couches):
        y, r = haut - k, rayon - k * pente
        for x, z in dans:
            if not sauf(x, y, z) and math.hypot(x - centre[0], z - centre[1]) < r + 1.6 * (h01(x, y // 2, z, graine) - 0.5):
                b.setdefault((x, y, z), _pierre(x, y, z, graine + 1))


# ------------------------------------------------------------------------------------------------ du perron au pied de l'escalier
def _passage(b, puits_blocs):
    z0, z1 = PORTE_Z
    for x in range(PASSAGE_X[0], PASSAGE_X[1] + 1):
        for z in range(z0 - 1, z1 + 2):
            for y in range(Y0, Y0 + 6):
                puits_blocs.pop((x, y, z), None)
            b[(x, Y0, z)] = aa._dalle(x, z)
            b[(x, Y0 + 5, z)] = S("donjon:pierre_blonde")
            if z in (z0 - 1, z1 + 1):
                for y in range(Y0 + 1, Y0 + 5):
                    b[(x, y, z)] = S("donjon:pierre_blonde")
        if x % 3 == 0:
            aa._lumiere(b, (x, Y0 + 3, z0 + 1))


def _palier(b):
    x0, x1, z0, z1 = PALIER
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            b[(x, Y0, z)] = aa._dalle(x, z)
    for x, z in [(x0 - 1, z) for z in range(z0 - 1, z1 + 1)] + [(x, z0 - 1) for x in range(x0, x1 + 1)] + [(x1 + 1, z1)]:
        b[(x, Y0, z)] = S("donjon:pierre_blonde")
        b[(x, Y0 + 1, z)] = _garde()
    souffles_pied._roche(b, x0, x1, z0, z1, Y0 - 1, 2, 601)                 # mince : le toit du Sanctuaire est juste dessous
    aa._lumiere(b, (x0 + 1, Y0 + 4, z0 + 2))


# ------------------------------------------------------------------------------------------------ l'escalier du ciel et la passerelle
def _escalier(b):
    x0, x1 = ESCALIER_X
    for k in range(MARCHES):
        z, y = ESCALIER_Z0 + k, Y0 + 1 + k // 2
        for x in range(x0, x1 + 1):
            b[(x, y, z)] = S("smooth_quartz_slab", type="bottom", waterlogged=False) if k % 2 == 0 else aa._dalle(x, z)
            for d in range(1, 2 + int(h01(x, 0, z, 602) * 2.5)):
                b.setdefault((x, y - d, z), _pierre(x, y - d, z, 603))
        for x in (x0 - 1, x1 + 1):
            b[(x, y, z)] = S("donjon:pierre_blonde")
            b[(x, y + 1, z)] = _garde()
        if k % 5 == 0:
            aa._lumiere(b, (x0 + 1, y + 4, z))


def _passerelle(b):
    sol = set()
    for x0, x1, z0, z1 in PASSERELLE:
        sol |= {(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}
    for x, z in sol:
        b[(x, Y1, z)] = aa._dalle(x, z)
        b.setdefault((x, Y1 - 1, z), _pierre(x, Y1 - 1, z, 604))
        if (x + z) % 5 == 0:
            aa._lumiere(b, (x, Y1 + 3, z))
    ouverts = {(x, ESCALIER_Z0 + MARCHES - 1) for x in range(ESCALIER_X[0], ESCALIER_X[1] + 1)} | rond(CENTRE, RAYON)
    for x, z in sol:                                                                        # un garde-corps tout autour, coins compris
        for dx, dz in AUTOUR:
            v = (x + dx, z + dz)
            if v not in sol and v not in ouverts:
                b[(v[0], Y1, v[1])] = S("donjon:pierre_blonde")
                b[(v[0], Y1 + 1, v[1])] = _garde()


# ------------------------------------------------------------------------------------------------ la Couronne
def _couronne(b):
    cx, cz = CENTRE
    disque, creux = rond(CENTRE, RAYON), rond(CENTRE, RAYON_BASSIN)
    for x, z in disque:
        d = math.hypot(x - cx, z - cz)
        if (x, z) in creux:
            b[(x, Y1 - 6, z)] = S("donjon:dalle_lumineuse") if x % 4 == 0 and (z - cz) % 4 == 0 else S("donjon:carreaux_bassin")
            for y in range(Y1 - 5, Y1 + 1):
                b[(x, y, z)] = S("water", level=0)
            continue
        if d <= 9.4:                                                                        # la cuve : l'eau ne s'echappe pas
            for y in range(Y1 - 6, Y1):
                b[(x, y, z)] = S("donjon:carreaux_bassin")
        if d >= 20.5:
            b[(x, Y1, z)] = S("donjon:pierre_blonde")
        else:
            b[(x, Y1, z)] = S("donjon:dalle_lumineuse") if x % 6 == 0 and (z - cz) % 6 == 0 else aa._dalle(x, z)
    _dessous(b, CENTRE, RAYON, Y1 - 1, 14, 1.45, 611, sauf=lambda x, y, z: (x, z) in creux and y >= Y1 - 6)
    for p in ROUES:
        b[p] = S("donjon:roue_aubes", facing="east", lancee=False, fixee=False, phase=0, elan=0, waterlogged=True)
    for x, z in MATS:
        for y in range(Y1 + 1, Y_ANCRE):
            b[(x, y, z)] = S("quartz_pillar", axis="y")
        b[(x, Y_ANCRE, z)] = S("donjon:ancrage")
        for i, j in HUNE:
            b[(x + i, Y_HUNE, z + j)] = S("smooth_quartz")
        for dx in (-2, 2):
            aa._lumiere(b, (x + dx, Y1 + 5, z))
    for x, z in disque:                                                                     # le garde-corps du tour
        if all((x + dx, z + dz) in disque for dx, dz in AUTOUR):
            continue
        b[(x, Y1, z)] = S("donjon:pierre_blonde")
        if (x, z) not in OUVERTURE_NORD:
            b[(x, Y1 + 1, z)] = _garde()
    for x in range(cx - 18, cx + 19, 6):
        for z in range(cz - 18, cz + 19, 6):
            if (x, z) in disque:
                aa._lumiere(b, (x, Y1 + 3, z))


# ------------------------------------------------------------------------------------------------ le lac du Grand Saut
def _lac(b):
    cx, cz = LAC
    eau = rond(LAC, R_EAU)
    for x, z in eau:
        b[(x, Y_LAC - 4, z)] = S("donjon:dalle_lumineuse") if x % 5 == 0 and z % 5 == 0 else S("donjon:carreaux_bassin")
        for y in range(Y_LAC - 3, Y_LAC + 1):
            b[(x, y, z)] = S("water", level=0)
    for x, z in rond(LAC, R_RIVE) - eau:
        for y in range(Y_LAC - 4, Y_LAC):
            b[(x, y, z)] = _pierre(x, y, z, 621)
        b[(x, Y_LAC, z)] = S("moss_block")                                                  # pas de terre : l'ile se voit aussi d'en dessous
        if h01(x, 0, z, 622) < 0.22 and math.hypot(x - cx, z - cz) > R_EAU + 1:
            b[(x, Y_LAC + 1, z)] = puits.parterre(x, z, 62)
    _dessous(b, LAC, R_RIVE, Y_LAC - 5, 12, 1.4, 623)
    for x, y, z in CLOCHES:
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if (x + dx, z + dz) not in eau:
                    b[(x + dx, y - 1, z + dz)] = S("donjon:pierre_blonde")
                    b.pop((x + dx, y, z + dz), None)
        b[(x, y, z)] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
        aa._lumiere(b, (x, y + 3, z))
    for x, z in rond(LAC, R_RIVE):
        if x % 7 == 0 and z % 7 == 0:
            aa._lumiere(b, (x, Y_LAC + 4, z))


# ------------------------------------------------------------------------------------------------ l'ensemble
def construire(puits_blocs, infos):
    b = {}
    _passage(b, puits_blocs)
    _palier(b)
    _escalier(b)
    _passerelle(b)
    _couronne(b)
    _lac(b)
    plateforme = puits.plateforme
    cx, cz = CENTRE
    nouvelles = {
        "pied_escalier": plateforme("Le pied de l'escalier du ciel", Y0, *PALIER, (0.0, 0.0), (-24.5, Y0 + 1, -10.5, 0), False),
        "haut_escalier": plateforme("Le haut de l'escalier du ciel", Y1, *PALIER_HAUT, (0.0, 0.0), (-24.5, Y1 + 1, 27.5, 270), False),
        "couronne": plateforme("La Couronne", Y1, -15, 15, 43, 73, (0.0, 0.0), (0.5, Y1 + 1, 44.5, 0), False),
        "lac": plateforme("Le lac du Grand Saut", Y_LAC, LAC[0] - 17, LAC[0] + 17, LAC[1] - 17, LAC[1] + 17, (0.0, 0.0),
                          (34.5, Y_LAC + 1, 43.5, 270), False),
    }
    infos["plateformes"] = {**infos["plateformes"], **nouvelles}
    infos["ancres"] = list(infos["ancres"]) + [(x, Y_ANCRE, z) for x, z in MATS]
    porte = [(aa.FACADE_X, y, z) for z in range(PORTE_Z[0], PORTE_Z[1] + 1) for y in range(Y0 + 1, Y0 + 5)]
    infos["couronne"] = {
        "porte": porte,
        "centre": (cx, Y1 + 1, cz),
        "entree": (cx - 15, Y1 + 1, cz - 18, cx + 15, Y1 + 12, cz + 18),                    # le combat commence quand on y entre
        "zone": (cx - 22, Y1 - 6, cz - 22, cx + 22, Y1 + 26, cz + 22),                      # personne dedans : le combat recommence
        "bord_est": list(BORD_EST),
        "coffres": list(COFFRES),
        "apparition": APPARITION,
        "perche": PERCHE,
        "cloches": list(CLOCHES),
        "arene": (cx + 0.5, cz + 0.5, RAYON, Y1 + 16),                                     # la laisse du Roc : centre, rayon, plafond
        "mats": [(x, Y_ANCRE, z) for x, z in MATS],
        "hunes": [(x, Y_HUNE, z) for x, z in MATS],
    }
    return b
