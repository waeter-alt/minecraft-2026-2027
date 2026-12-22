# [claude-build]
"""
souffles_aile_c.py - l'aile C de la Tour des Souffles (version 5) : au nord du perron de l'etage 4, la Voliere (salle 16 : une cage, un vide,
un second perchoir plus haut que le premier ; on plane, on se tire au grappin en plein vol, la voile se rouvre), la passerelle haute et le
Paratonnerre (salle 17 : un anneau qui leve un courant au-dessus du gouffre, une tour et la penne d'orage). D'apres le dossier de conception
(§ 6.5, figure 11) ; les ecarts sont dans atelier/docs/donjon_souffles_plan.md.
Memes coordonnees que souffles_puits.py. Pur calcul : construire(puits_blocs, autres, infos) rend les blocs de l'aile C, perce la paroi du
Puits au nord du perron, et complete `infos["aile_c"]`, `infos["plateformes"]` et `infos["ancres"]`.

Disposition : un couloir de 3 sort du perron vers le nord et entre dans la cage (x -52..-4). Du sol d'entree (84), 21 blocs de vide jusqu'au
second perchoir (90). Un pan de pierre pend au-dessus du vide : de l'entree on ne voit pas l'ancrage ; il faut s'elancer, passer dessous en
planant, puis tirer. L'ancrage est haut (104) : tire jusqu'a lui, il reste environ 0,6 s pour rouvrir la voile. Le second perchoir touche la
paroi ouest : qui vole trop loin bute et s'y pose. De la, la passerelle (90) rejoint le depart du Paratonnerre ; au-dela du gouffre, la tour (96).
"""
import souffles_aile_a as aa
import souffles_pied
import souffles_puits as puits
from suspendu_outils import AIR, S, h01

Y0 = puits.ETAGES[4]                                        # 84 : le perron, le couloir et le sol d'entree (bloc) : on y marche a 85
Y16 = Y0 + 6                                                # le second perchoir, la passerelle, le depart du Paratonnerre
Y17 = Y16 + 6                                               # le sol de la tour
# ------------------------------------------------------------------------------------------------ le couloir depuis le perron
COULOIR = (-13, -11, -23, -17)                              # x0, x1, z0, z1 : 3 de large, a travers la paroi du Puits
# ------------------------------------------------------------------------------------------------ la Voliere (salle 16)
CAGE = (-52, -4, -50, -23)                                  # parois comprises
BAS_CAGE, HAUT_CAGE = 78, 106                               # le bas des parois (au-dessus du rattrapage), le plafond
ENTREE_16 = (-14, -5, -33, -24)                             # le sol d'entree
VOILE_X = (-20, -19)                                        # le pan de pierre qui pend : de l'entree, l'ancrage est cache
VOILE_BAS = 87                                              # on passe dessous en planant
ANCRE_16 = (-28, Y0 + 20, -33)
PERCHOIR_16 = (-51, -36, -45, -34)
REPERE_BAS = Y0 + 1                                         # la lanterne qui pend sous l'ancrage, visible de l'entree sous le pan
COFFRE_16 = (-49, Y16 + 1, -43)
RAPPEL_16 = (-49, Y16 + 1, -36)
FANTOMES = ((-20.5, 97.0, -44.5), (-34.5, 96.0, -27.5), (-45.5, 98.0, -28.5))
# ------------------------------------------------------------------------------------------------ la passerelle
PASSERELLE = ((-48, -46, -56, -46), (-48, 11, -56, -54), (9, 11, -53, -51))        # trois segments (x0, x1, z0, z1), 3 de large
# ------------------------------------------------------------------------------------------------ le Paratonnerre (salle 17)
DEPART_17 = (6, 16, -50, -40)
ANNEAU = (34, Y16 + 5, -47)                                 # l'anneau de traction, scelle au mat qui est derriere lui (au nord)
COURANT_17 = {"nom": "paratonnerre", "boite": (29, Y16 - 4, -40, 33, Y16 + 18, -36), "temoin": (14, Y16 + 1, -41), "temoin_face": "east"}
TOUR = (48, 57, -42, -28)
PIEDESTAL = (53, Y17 + 1, -33)
RAPPEL_17 = (9, Y16 + 1, -47)
RAPPEL_TOUR = (50, Y17 + 1, -40)
TIGE = (56, -30)                                            # la tige de cuivre, au coin de la tour
# ------------------------------------------------------------------------------------------------ le rattrapage : qui a foule l'aile C en dernier
# revient a sa plateforme quand ses pieds passent sous `sous` (ou qu'ils soient : on plane loin, de la), ou dans une de ces boites
# (x0, y0, z0, x1, y1, z1) au-dessus du Puits, son faite et ses rebords. Le couloir et le perron (pieds a 85) restent hors des boites.
RATTRAPAGE = {"sous": Y0 - 8, "boites": [(-8, Y0 + 3, -22, 23, Y0 + 46, 23), (-23, Y0 + 8, -22, -9, Y0 + 46, 23)]}


# ce a quoi un barreau se raccorde (constate a la pose) : un barreau, un garde-corps, un bloc plein. Ni le vide ni la colonne de 12 pixels.
RACCORDS = ("minecraft:iron_bars", "donjon:garde_corps", "donjon:pierre_blonde", "minecraft:smooth_quartz", "minecraft:quartz_pillar",
            "minecraft:mossy_cobblestone", "minecraft:stone", "minecraft:tuff")


def _bloc(nom, **props):
    return S(nom, **props)


def _raccorder(b, autres):
    """Le jeu recalcule les raccords des barreaux a la pose : on les ecrit tels qu'il les rendra (sinon la capture les prend pour des
    retouches de la main du joueur)."""
    for (x, y, z), bloc in list(b.items()):
        if bloc[0] != "minecraft:iron_bars":
            continue
        r = {cote: (b.get((x + dx, y, z + dz)) or autres.get((x + dx, y, z + dz)) or ("minecraft:air",))[0] in RACCORDS
             for cote, dx, dz in (("north", 0, -1), ("south", 0, 1), ("east", 1, 0), ("west", -1, 0))}
        b[(x, y, z)] = S("iron_bars", waterlogged=False, **r)


def _dessous(b, x0, x1, z0, z1, y, profondeur, graine):
    souffles_pied._roche(b, x0, x1, z0, z1, y, profondeur, graine)


# ------------------------------------------------------------------------------------------------ le couloir
def _couloir(b, puits_blocs):
    x0, x1, z0, z1 = COULOIR
    for z in range(z0, z1 + 1):
        for x in range(x0 - 1, x1 + 2):
            mur = x in (x0 - 1, x1 + 1)
            b[(x, Y0, z)] = aa._dalle(x, z)
            puits_blocs.pop((x, Y0, z), None)
            for y in range(Y0 + 1, Y0 + 5):
                puits_blocs.pop((x, y, z), None)
                if mur:
                    b[(x, y, z)] = S("donjon:pierre_blonde")
            puits_blocs.pop((x, Y0 + 5, z), None)
            b[(x, Y0 + 5, z)] = S("donjon:pierre_blonde")
        if z % 3 == 0:
            aa._lumiere(b, (x0 + 1, Y0 + 3, z))


# ------------------------------------------------------------------------------------------------ la Voliere
def _cage(b):
    x0, x1, z0, z1 = CAGE
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            b[(x, HAUT_CAGE, z)] = S("donjon:dalle_lumineuse") if x % 6 == 0 and z % 6 == 0 else S("donjon:plafond_lames", axis="x")
            bord_x, bord_z = x in (x0, x1), z in (z0, z1)
            if not (bord_x or bord_z):
                continue
            pilier = (bord_x and bord_z) or (x if bord_z else z) % 6 == 0
            for y in range(BAS_CAGE, HAUT_CAGE):
                if pilier:
                    b[(x, y, z)] = S("quartz_pillar", axis="y")      # un montant plein : les barreaux s'y raccordent
                elif y in (BAS_CAGE, Y17 + 4):                                              # deux ceintures
                    b[(x, y, z)] = S("donjon:pierre_blonde")
                else:
                    b[(x, y, z)] = S("iron_bars")                            # raccordes a la fin (_raccorder)
    # la porte du couloir (mur sud) et celle de la passerelle (mur nord)
    for x in range(COULOIR[0], COULOIR[1] + 1):
        for y in range(Y0 + 1, Y0 + 5):
            b.pop((x, y, z1), None)
        b[(x, Y0, z1)] = aa._dalle(x, z1)
    px0, px1 = PASSERELLE[0][0], PASSERELLE[0][1]
    for x in range(px0, px1 + 1):
        for y in range(Y16 + 1, Y16 + 5):
            b.pop((x, y, z0), None)
        b[(x, Y16, z0)] = aa._dalle(x, z0)                                                  # le seuil : un vrai sol, pas des barreaux
    # le pan de pierre qui pend du plafond, sur toute la largeur
    for x in range(VOILE_X[0], VOILE_X[1] + 1):
        for z in range(z0 + 1, z1):
            for y in range(VOILE_BAS, HAUT_CAGE):
                b[(x, y, z)] = S("donjon:colonne_blonde", axis="y") if z % 6 == 0 else S("donjon:pierre_blonde")


def _voliere(b):
    _cage(b)
    ex0, ex1, ez0, ez1 = ENTREE_16
    for x in range(ex0, ex1 + 1):
        for z in range(ez0, ez1 + 1):
            b[(x, Y0, z)] = aa._dalle(x, z)
    _dessous(b, ex0, ex1, ez0, ez1, Y0 - 1, 4, 501)
    for z in (ez0, ez0 + 1):                                                                # un peu de verdure au fond du sol d'entree
        for x in range(ex0 + 2, ex1, 3):
            b[(x, Y0 + 1, z)] = puits.parterre(x, z, 51)
    px0, px1, pz0, pz1 = PERCHOIR_16
    aa._plateau(b, PERCHOIR_16, Y16, 502, 6)
    ax, ay, az = ANCRE_16
    b[ANCRE_16] = S("donjon:ancrage")
    for y in range(ay + 1, HAUT_CAGE):
        b[(ax, y, az)] = S("chain", axis="y", waterlogged=False)
    aa._lumiere(b, (ax, ay - 2, az))
    b[COFFRE_16] = S("donjon:coffre_souffles", facing="east", open=False, waterlogged=False)
    aa._socle(b, RAPPEL_16)
    b[RAPPEL_16] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    for x in range(CAGE[0] + 4, CAGE[1], 8):                                                # la lumiere, a trois hauteurs
        for z in range(CAGE[2] + 4, CAGE[3], 8):
            for y in (Y0 - 2, Y0 + 5, Y17 + 2):
                aa._lumiere(b, (x, y, z))
    for x in range(ex0 + 1, ex1, 3):
        for z in range(ez0 + 1, ez1, 3):
            aa._lumiere(b, (x, Y0 + 3, z))
    for x in range(px0 + 1, px1, 3):
        for z in range(pz0 + 1, pz1, 3):
            aa._lumiere(b, (x, Y16 + 3, z))


# ------------------------------------------------------------------------------------------------ la passerelle
def _passerelle(b):
    sol = set()
    for x0, x1, z0, z1 in PASSERELLE:
        sol |= {(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}
    for x, z in sol:
        if b.get((x, Y16, z), AIR) == AIR:
            b[(x, Y16, z)] = aa._dalle(x, z)
        b.setdefault((x, Y16 - 1, z), S("stone") if h01(x, 0, z, 511) < 0.5 else S("tuff"))
    ouverts = {(x, z) for x0, x1, z0, z1 in (PERCHOIR_16, DEPART_17) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}
    for x, z in sol:                                                                        # un garde-corps tout autour, sauf aux deux bouts
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            v = (x + dx, z + dz)
            if v not in sol and v not in ouverts:
                p = (v[0], Y16 + 1, v[1])
                b.setdefault((v[0], Y16, v[1]), S("donjon:pierre_blonde"))
                b.setdefault(p, S("donjon:garde_corps", north=dz == 0, south=dz == 0, east=dx == 0, west=dx == 0, waterlogged=False))
        if (x + z) % 5 == 0:
            aa._lumiere(b, (x, Y16 + 3, z))


# ------------------------------------------------------------------------------------------------ le Paratonnerre
def _paratonnerre(b):
    dx0, dx1, dz0, dz1 = DEPART_17
    aa._plateau(b, DEPART_17, Y16, 521, 8)
    tx0, tx1, tz0, tz1 = TOUR
    aa._plateau(b, TOUR, Y17, 522, 12)
    # le mat de l'anneau : derriere lui (au nord), du dessous du gouffre jusqu'au-dessus
    ax, ay, az = ANNEAU
    for y in range(Y16 - 8, ay + 5):
        b[(ax, y, az - 1)] = S("donjon:colonne_blonde", axis="y")
    b[(ax, ay + 5, az - 1)] = S("donjon:pierre_blonde")
    b[ANNEAU] = S("donjon:anneau_traction", facing="south", tire=False)
    aa._lumiere(b, (ax, ay + 1, az + 1))
    # la manche a air du depart : elle se tend quand le courant se leve
    x, y, z = COURANT_17["temoin"]
    b[(x, y - 1, z)] = S("stripped_oak_log", axis="y")
    b[(x, y, z)] = S("donjon:manche_a_air", facing=COURANT_17["temoin_face"], force=0)
    # la tour : sa tige de cuivre, le socle de la penne
    gx, gz = TIGE
    for y in range(Y17 + 1, Y17 + 9):
        b[(gx, y, gz)] = S("waxed_copper_block") if y < Y17 + 3 else S("lightning_rod", facing="up", powered=False, waterlogged=False)
    px, py, pz = PIEDESTAL
    for ddx in range(-1, 2):
        for ddz in range(-1, 2):
            b[(px + ddx, py - 1, pz + ddz)] = S("donjon:pierre_blonde")
    b[PIEDESTAL] = S("donjon:colonne_blonde", axis="y")
    aa._lumiere(b, (px, py + 3, pz))
    for p in (RAPPEL_17, RAPPEL_TOUR):
        aa._socle(b, p)
        b[p] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    for x0, x1, z0, z1, y_ in ((*DEPART_17, Y16), (*TOUR, Y17)):
        for x in range(x0 + 2, x1, 4):
            for z in range(z0 + 2, z1, 4):
                aa._lumiere(b, (x, y_ + 3, z))
    for x in range(DEPART_17[1] + 4, TOUR[0], 6):                                           # des lumieres dans le gouffre, a hauteur de vol
        for z in (-44, -34):
            aa._lumiere(b, (x, Y16 + 6, z))
    x0, y0, z0, x1, y1, z1 = COURANT_17["boite"]
    for p in ((x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)):
        b.pop(p, None)                                                                      # les cases du courant : le datapack les remplit


# ------------------------------------------------------------------------------------------------ l'ensemble
def construire(puits_blocs, autres, infos):
    b = {}
    _couloir(b, puits_blocs)
    _voliere(b)
    _passerelle(b)
    _paratonnerre(b)
    plateforme = puits.plateforme
    ex0, ex1, ez0, ez1 = ENTREE_16
    nouvelles = {
        "voliere": plateforme("La Voliere", Y0, ex0, ex1, ez0, ez1, (0.0, 0.0), (-11.5, Y0 + 1, -26.5, 90), False),
        "perchoir_16": plateforme("Le second perchoir de la Voliere", Y16, *PERCHOIR_16, (0.0, 0.0), (-45.5, Y16 + 1, -39.5, 180), False),
        "depart_17": plateforme("Le Paratonnerre", Y16, *DEPART_17, (0.0, 0.0), (11.5, Y16 + 1, -45.5, 270), False),
        "tour_17": plateforme("La tour du Paratonnerre", Y17, *TOUR, (0.0, 0.0), (52.5, Y17 + 1, -38.5, 0), False),
    }
    infos["plateformes"] = {**infos["plateformes"], **nouvelles}
    infos["ancres"] = list(infos["ancres"]) + [ANCRE_16, ANNEAU]
    infos["aile_c"] = {
        "voliere": {"zone": (CAGE[0] + 1, Y0 - 4, CAGE[2] + 1, CAGE[1] - 1, HAUT_CAGE - 1, CAGE[3] - 1), "fantomes": [list(p) for p in FANTOMES],
                    "repere": {"lanterne": (ANCRE_16[0], REPERE_BAS, ANCRE_16[2]),
                               "chaine": [(ANCRE_16[0], y, ANCRE_16[2]) for y in range(REPERE_BAS + 1, ANCRE_16[1])]}},
        "perchoir16": {"zone": (PERCHOIR_16[0], Y16 + 1, PERCHOIR_16[2], PERCHOIR_16[1], Y16 + 4, PERCHOIR_16[3])},
        "anneau": {"pos": ANNEAU},
        "courant": COURANT_17,
        "tour": {"zone": (TOUR[0], Y17 + 1, TOUR[2], TOUR[1], Y17 + 4, TOUR[3]), "piedestal": PIEDESTAL, "tige": TIGE, "haut": Y17},
        "orage": {"zone": (DEPART_17[0], Y16 - 2, TOUR[2] - 18, TOUR[1], Y17 + 12, TOUR[3])},
        "rattrapage": RATTRAPAGE,
        "rappels": [RAPPEL_16, RAPPEL_17, RAPPEL_TOUR],
    }
    _raccorder(b, autres)
    return b
