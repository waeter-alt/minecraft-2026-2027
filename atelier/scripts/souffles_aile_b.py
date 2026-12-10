# [claude-build]
"""
souffles_aile_b.py - l'aile B de la Tour des Souffles (version 5) : par une arche percee dans le mur ouest de la salle des soufflets, au bout
de sa corniche haute, la Fosse aux Rabattants (salle 14 : un vol sous trois courants qui rabattent par a-coups, un perchoir, un bassin) puis,
de l'autre cote d'un vide, la corniche de la Roue Maitresse (salle 15 : une salle noyee dessous, un courant que seul le leste remonte, une
poche d'eau calme, trois freins de bois, la roue, la penne de cuivre). D'apres le dossier de conception (§ 6.5, figure 9) ; les ecarts sont
dans atelier/docs/donjon_souffles_plan.md.
Memes coordonnees que souffles_puits.py (x decroit vers l'ouest). Pur calcul : construire(pied, autres, infos) rend les blocs de l'aile B, retire
de `pied` la peau exterieure du mur ouest de la salle des soufflets (la ou la Fosse la remplace) et complete `infos["aile_b"]` et
`infos["plateformes"]`. `autres` : tous les blocs deja construits (rien de ce qui s'y trouve n'est ecrase).

Disposition (le vol se fait vers l'ouest, a z = 6) : la levre (sol 32) -> 24 blocs de vide sous trois courants descendants -> le perchoir (sol
22, 10 plus bas) -> un bassin de 20 blocs, 6 de fond, dont l'eau affleure 3 blocs sous le perchoir -> un vide de GOUFFRE blocs -> la corniche
(sol 22, 4 au-dessus de l'eau). Le bond de la cape depuis l'eau (8 de haut, 10 de portee) ne suffit pas pour la corniche : il faut ouvrir la
paravoile a son sommet. Sous la corniche, la salle noyee (jamais sous un vide : un joueur qui rate le saut ne peut pas y tomber).
"""
import souffles_aile_a as aa
import souffles_puits as puits
from suspendu_outils import S, h01

FOND = aa.FOND                                              # le fond de la salle (bloc) : sous le seuil de chute du jeu
Y_LEVRE = 32                                                # la corniche haute de la salle des soufflets est a 32 : meme sol
Y_PERCHOIR = 22                                             # 10 plus bas que la levre
Y_RIVE = 19                                                 # le dessus des rebords du bassin (1 de plus que l'eau)
Y_EAU = 18                                                  # le haut de l'eau du bassin : sa surface est a 19
Y_CORNICHE = 22                                             # 4 au-dessus de la surface du bassin
HAUT = 50                                                   # le plafond de la salle (bloc)
GOUFFRE = 12                                                # blocs de vide entre le rebord du bassin et la corniche
# ------------------------------------------------------------------------------------------------ la Fosse aux Rabattants (14)
ARCHE = (-54, 33, 36, 5, 7)                                 # x du mur, y0, y1, z0, z1 : l'arche dans le mur ouest de la salle des soufflets
LEVRE = (-60, -55, 3, 9)                                    # on s'elance du bord ouest, a z 3..9
PERCHOIR = (-88, -85, 0, 12)
VIDE_VOL = (-84, -61)                                       # les 24 colonnes de vide du premier vol
COLONNES = ((-67, -65), (-73, -71), (-79, -77))             # les trois courants qui rabattent (x0, x1) : sur toute la largeur de la salle
RABAT_Y = (20, 44)
RABAT_Z = (-8, 16)
CYCLE = (60, 80)                                            # ticks : les courants soufflent 3 s, se taisent 4 s (le dossier : 3 s et 3 s)
BASSIN_EAU = (-108, -89, 0, 12)                             # l'eau (y 13 a 18)
RIVE_X = (-110, -109)                                       # le rebord de l'autre bout
RIVE_NORD = (-2, -1)
RIVE_SUD = (13, 14)
# ------------------------------------------------------------------------------------------------ la corniche et la Roue Maitresse (15)
CORNICHE = (-(111 + GOUFFRE) - 19, -(111 + GOUFFRE), 0, 12)      # 20 de long
SALLE_15 = (CORNICHE[0] + 1, CORNICHE[1] - 1, 1, 11)        # l'interieur de la salle noyee (y 13 a 20) : sous le sol de la corniche
POCHE = (SALLE_15[0], SALLE_15[0] + 5)                      # l'eau calme, au pied de la roue
MURET_X = SALLE_15[0] + 6
COURANT_X = (MURET_X + 1, MURET_X + 7)                      # le courant, vers l'est
CALME_X = (COURANT_X[1] + 1, SALLE_15[1])                   # l'eau calme du puits d'entree
PUITS_ENTREE = (CALME_X[0], CALME_X[0] + 2, 5, 7)           # le puits qui descend de la corniche
ROUE = (SALLE_15[0] + 1, 14, 6)
FREINS = (((ROUE[0] + 1, ROUE[1], ROUE[2]), "x"), ((ROUE[0], ROUE[1] + 1, ROUE[2]), "y"), ((ROUE[0], ROUE[1] - 1, ROUE[2]), "y"))
NOYES = ((COURANT_X[0] + 2, 14, 3), (COURANT_X[0] + 2, 14, 9))
PIEDESTAL = (CORNICHE[0] + 8, Y_CORNICHE + 1, 10)
# ------------------------------------------------------------------------------------------------ les cloches, les temoins
RAPPEL_14 = (PERCHOIR[0] + 2, Y_PERCHOIR + 1, 11)
RAPPEL_BASSIN = (-95, Y_RIVE + 1, -1)
RAPPEL_15 = (CORNICHE[1] - 2, Y_CORNICHE + 1, 11)
TEMOINS = (((-57, Y_LEVRE + 1, 3), "south"), ((PERCHOIR[1] - 1, Y_PERCHOIR + 1, 1), "south"))
HALL = (CORNICHE[0], -55, -8, 16)                           # l'interieur de la salle : x de la corniche jusqu'au mur des soufflets
# les eaux de l'aile, vues de dessus (x0, z0, x1, z1) : le rattrapage des chutes les epargne (donjon_souffles.BASSIN)
EAUX = ((BASSIN_EAU[0], BASSIN_EAU[2], BASSIN_EAU[1], BASSIN_EAU[3]), (SALLE_15[0], SALLE_15[2], SALLE_15[1], SALLE_15[3]))


def _masse(b, x0, x1, z0, z1, y0, y1, graine):
    aa._roche_pleine(b, x0, x1, z0, z1, y0, y1, graine)


def _dessus(b, x0, x1, z0, z1, y):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            b[(x, y, z)] = aa._dalle(x, z)


def _retirer_la_peau(pied):
    """La peau exterieure du mur ouest de la salle des soufflets (pilastres, enduit, lierre) tombe la ou la Fosse la remplace."""
    x0, x1, z0, z1 = HALL
    for p in [p for p in pied if x0 <= p[0] <= x1 and z0 <= p[2] <= z1 and FOND < p[1] < HAUT]:
        del pied[p]
    ax, y0, y1, az0, az1 = ARCHE
    for y in range(y0, y1 + 1):
        for z in range(az0, az1 + 1):
            pied.pop((ax, y, z), None)


def _fosse(b, autres):
    aa._coque(b, autres, HALL, HAUT, 401)
    # la levre : le prolongement de la corniche haute des soufflets, de l'autre cote de l'arche
    aa._plateau(b, LEVRE, Y_LEVRE, 411, 9)
    lx0, lx1, lz0, lz1 = LEVRE
    for x in range(lx0, lx1 + 1):
        for z in (lz0, lz1):
            if h01(x, 0, z, 412) < 0.5:
                b[(x, Y_LEVRE + 1, z)] = puits.parterre(x, z, 32)
    for x in range(lx0 + 1, lx1 + 1, 2):
        aa._lumiere(b, (x, Y_LEVRE + 3, lz0 + 1))
        aa._lumiere(b, (x, Y_LEVRE + 3, lz1 - 1))
    # le perchoir : un pilier de roche du fond jusqu'a son sol
    px0, px1, pz0, pz1 = PERCHOIR
    _masse(b, px0, px1, pz0, pz1, FOND + 1, Y_PERCHOIR - 1, 421)
    _dessus(b, px0, px1, pz0, pz1, Y_PERCHOIR)
    for z in (pz0 + 1, pz1 - 1):
        b[(px0 + 1, Y_PERCHOIR + 1, z)] = puits.parterre(px0 + 1, z, 33)
    aa._lumiere(b, (px0 + 1, Y_PERCHOIR + 3, (pz0 + pz1) // 2))
    aa._lumiere(b, (px1 - 1, Y_PERCHOIR + 3, (pz0 + pz1) // 2))
    aa._socle(b, RAPPEL_14)
    b[RAPPEL_14] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    # le bassin : des rebords de roche sur tout le pourtour (l'eau d'une structure s'echappe vers le vide au premier voisin), l'eau, le fond clair
    ex0, ex1, ez0, ez1 = BASSIN_EAU
    for x in range(ex0, ex1 + 1):
        for z in range(ez0, ez1 + 1):
            for y in range(FOND + 1, Y_EAU + 1):
                b[(x, y, z)] = S("water", level=0)
            if (x + z) % 4 == 0:
                b[(x, FOND, z)] = S("sea_lantern")
    for zs in (RIVE_NORD, RIVE_SUD):
        _masse(b, RIVE_X[0], ex1, zs[0], zs[1], FOND + 1, Y_RIVE - 1, 431)
        _dessus(b, RIVE_X[0], ex1, zs[0], zs[1], Y_RIVE)
    _masse(b, RIVE_X[0], RIVE_X[1], RIVE_NORD[0], RIVE_SUD[1], FOND + 1, Y_RIVE - 1, 432)
    _dessus(b, RIVE_X[0], RIVE_X[1], RIVE_NORD[0], RIVE_SUD[1], Y_RIVE)
    for x in range(RIVE_X[0] + 2, ex1, 5):                              # de la lumiere au-dessus des rebords, ou l'on marche
        aa._lumiere(b, (x, Y_RIVE + 3, RIVE_NORD[1]))
        aa._lumiere(b, (x, Y_RIVE + 3, RIVE_SUD[0]))
    aa._socle(b, RAPPEL_BASSIN)
    b[RAPPEL_BASSIN] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    # les temoins des courants qui rabattent : une manche a air sur la levre, une sur le perchoir (molle quand le courant se tait)
    for (x, y, z), face in TEMOINS:
        b[(x, y - 1, z)] = S("stripped_oak_log", axis="y")
        b[(x, y, z)] = S("donjon:manche_a_air", facing=face, force=0)
    # de la lumiere dans le vide, a hauteur de vol
    aa._eclairage(b, HALL, (28, 36, 44))


def _corniche(b):
    x0, x1, z0, z1 = CORNICHE
    _masse(b, x0, x1, z0, z1, FOND + 1, Y_CORNICHE - 1, 441)
    _dessus(b, x0, x1, z0, z1, Y_CORNICHE)
    # la salle noyee, creusee dans la masse : de l'eau jusqu'au plafond (y 21 reste plein : c'est le sol de la corniche, deux blocs d'epaisseur)
    sx0, sx1, sz0, sz1 = SALLE_15
    for x in range(sx0, sx1 + 1):
        for z in range(sz0, sz1 + 1):
            for y in range(FOND + 1, Y_CORNICHE - 1):
                b[(x, y, z)] = S("water", level=0)
            b[(x, FOND, z)] = S("stone") if (x + z) % 3 else S("sea_lantern")
    # le puits d'entree : un trou dans le sol de la corniche, rempli jusqu'a un bloc sous ses bords
    qx0, qx1, qz0, qz1 = PUITS_ENTREE
    for x in range(qx0, qx1 + 1):
        for z in range(qz0, qz1 + 1):
            b[(x, Y_CORNICHE - 1, z)] = S("water", level=0)
            del b[(x, Y_CORNICHE, z)]
    # le muret qui separe le courant de la poche calme
    for z in range(sz0, sz1 + 1):
        b[(MURET_X, FOND + 1, z)] = S("donjon:pierre_blonde")
    # la roue, ses freins (des planches : le tourbillon les brise), de la lumiere dans la poche
    b[ROUE] = S("donjon:roue_aubes", facing="east", lancee=False, fixee=False, phase=0, elan=0, waterlogged=True)
    for p, axe in FREINS:
        b[p] = S("donjon:planche_station", axis=axe, waterlogged=True)
    for z in (sz0, sz1):
        b[(POCHE[0] + 2, FOND, z)] = S("sea_lantern")
    # le piedestal de la penne (elle-meme est une entite que le datapack pose), la cloche, un peu de verdure
    px, py, pz = PIEDESTAL
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            b[(px + dx, py - 1, pz + dz)] = S("donjon:pierre_blonde")
    b[(px, py, pz)] = S("donjon:colonne_blonde", axis="y")
    aa._lumiere(b, (px, py + 3, pz))
    aa._socle(b, RAPPEL_15)
    b[RAPPEL_15] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    for x in range(x0 + 2, x1, 5):
        for z in (z0 + 1, z1 - 1):
            if h01(x, 0, z, 442) < 0.6 and (x, Y_CORNICHE + 1, z) not in b:
                b[(x, Y_CORNICHE + 1, z)] = puits.parterre(x, z, 34)
    for x in range(x0 + 2, x1, 6):
        for z in ((z0 + z1) // 2, z0 + 2, z1 - 2):
            aa._lumiere(b, (x, Y_CORNICHE + 3, z))


def construire(pied, autres, infos):
    _retirer_la_peau(pied)
    b = {}
    _fosse(b, autres)
    _corniche(b)
    plateforme = puits.plateforme
    nouvelles = {
        "fosse_levre": plateforme("La levre de la Fosse", Y_LEVRE, *LEVRE, (LEVRE[0], 6.0), (LEVRE[1] - 1.5, Y_LEVRE + 1, 6.5, 90), False),
        "fosse_perchoir": plateforme("Le perchoir de la Fosse", Y_PERCHOIR, *PERCHOIR, (PERCHOIR[0], 6.0),
                                     (PERCHOIR[1] - 1.5, Y_PERCHOIR + 1, 6.5, 90), False),
        "fosse_corniche": plateforme("La corniche de la Roue Maitresse", Y_CORNICHE, *CORNICHE, (CORNICHE[0], 6.0),
                                     (CORNICHE[0] + 7.5, Y_CORNICHE + 1, 9.5, 90), False),
    }
    infos["plateformes"] = {**infos["plateformes"], **nouvelles}
    cx0, cx1 = COLONNES[0][0], COLONNES[-1][1]
    infos["aile_b"] = {
        "arche": ARCHE,
        "hall": (HALL[0], FOND + 1, HALL[2], HALL[1], HAUT, HALL[3]),
        "levre": {"zone": (LEVRE[0], Y_LEVRE + 1, LEVRE[2], LEVRE[1], Y_LEVRE + 4, LEVRE[3])},
        "rabats": [{"boite": (min(c), RABAT_Y[0], RABAT_Z[0], max(c), RABAT_Y[1], RABAT_Z[1])} for c in COLONNES],
        "cycle": CYCLE,
        "temoins": [{"pos": p, "face": f} for p, f in TEMOINS],
        "perchoir": {"zone": (PERCHOIR[0], Y_PERCHOIR + 1, PERCHOIR[2], PERCHOIR[1], Y_PERCHOIR + 4, PERCHOIR[3])},
        "corniche": {"zone": (CORNICHE[0], Y_CORNICHE + 1, CORNICHE[2], CORNICHE[1], Y_CORNICHE + 4, CORNICHE[3]), "piedestal": PIEDESTAL},
        "salle": {"zone": (SALLE_15[0], FOND + 1, SALLE_15[2], SALLE_15[1], Y_CORNICHE - 2, SALLE_15[3]), "noyes": NOYES},
        "courant": {"boite": (COURANT_X[0], FOND + 1, SALLE_15[2], COURANT_X[1], Y_CORNICHE - 2, SALLE_15[3]), "vitesse": 8},
        "roue": {"pos": ROUE, "facing": "east"},
        "freins": [{"pos": p, "axe": axe} for p, axe in FREINS],
        "rappels": [RAPPEL_14, RAPPEL_BASSIN, RAPPEL_15],
        "colonnes_x": (cx0, cx1),
    }
    return b
