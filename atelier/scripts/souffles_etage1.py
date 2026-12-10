# [claude-build]
"""
souffles_etage1.py - l'etage 1 de la Tour des Souffles (version 2) : la Galerie des Girouettes (salle 4), la Salle des Deux Souffles
(salle 5) avec ses deux couloirs, la Chambre des Rotors (salle 6). D'apres le dossier de conception (§ 6.2, figures 5 et 6) ; les ecarts
sont dans atelier/docs/donjon_souffles_plan.md.
Memes coordonnees que souffles_puits.py (le centre du puits est la case (0, 0), x vers l'est, z vers le sud ; le sol de l'etage 1 est
le bloc y 36, on y marche a 37). Pur calcul : construire(pied, infos) rend les blocs de l'etage 1, taille l'arche de sortie dans ceux du
pied de la Tour (il les modifie) et complete `infos["etage1"]`.

Disposition (le nord est vers z negatif) : l'escalier de la salle des soufflets sort au nord, sur la Galerie : quatre plateformes de 21 de
large (x -48 a -28), separees de breches de 7, 8 et 7, un ancrage sous un portique au milieu de chacune (a 3,5 de ses deux bords : il sert
dans les deux sens). La derniere donne, par un petit pont, sur la Salle des Deux Souffles (x -24 a 9, z -72 a -49). A l'est de celle-ci,
deux couloirs : celui du haut (grille levee par l'anneau, breche de 10, Chambre des Rotors) et celui du bas (22 blocs de vide, ferme
jusqu'a la paravoile).
"""
import souffles_pied
import souffles_puits as puits
import souffles_rotors as rot
from suspendu_outils import S, h01

E1 = 36                                                     # le sol de l'etage 1 (bloc) ; on marche dessus (pieds a 37)
PIEDS = E1 + 1
HAUT = 49                                                   # le plafond de la salle 5
# ------------------------------------------------------------------------------------------------ la Galerie
GALERIE_X = (-48, -28)
PLATEFORMES_G = ((-28, -20), (-42, -36), (-57, -51), (-71, -65))       # (z nord, z sud) ; la premiere recoit l'escalier
ZC = (-25, -39, -54, -68)                                   # la ligne de l'ancrage : a 3,5 des bords de chaque plateforme
X_CENTRE = -38                                              # le milieu des plateformes (x -48 a -28)
# la colonne de l'ancrage de chaque plateforme : au milieu, sauf sur les deux ou souffle un courant de travers. Le courant du depart y
# pousse vers le bord proche (5,5 blocs d'un cote, 15,5 de l'autre) : qui s'attarde sous l'ancrage finit dans le vide. Le levier le
# retourne vers le large, et la manche a air le montre d'avance.
XS = (X_CENTRE, X_CENTRE + 5, X_CENTRE - 5, X_CENTRE)
LEVIERS_G = ((-46, PIEDS, -25), (-31, PIEDS, -40))          # le 1 sur la premiere plateforme, le 2 sur la deuxieme
SORTIE = ((-31, -29), (PIEDS, PIEDS + 2))                   # l'arche de sortie de la cage : x, y (dans les murs z -18, -19 et -20)
# deux courants de travers, sur la 2e et la 3e plateformes ; `sens` au depart, `autre` une fois le levier tire
COURANTS_G = (
    {"nom": "travers_1", "boite": (-48, PIEDS, -42, -28, PIEDS + 5, -36), "sens": "east", "autre": "west", "temoin": (-47, PIEDS, -37)},
    {"nom": "travers_2", "boite": (-48, PIEDS, -57, -28, PIEDS + 5, -51), "sens": "west", "autre": "east", "temoin": (-29, PIEDS, -52)},
)
SQUELETTES = ((-38, PIEDS, -40), (-40, PIEDS, -55))
RAPPEL_G = (-45, PIEDS + 1, -69)
# ------------------------------------------------------------------------------------------------ la salle 5 et ses couloirs
SALLE5 = (-24, 9, -72, -49)                                 # murs compris, coins arrondis
RAYON5 = 3
PONT_OUEST = ((-27, -25), (-68, -66))                       # le pont de la Galerie a la porte de l'ouest : x, z
ANNEAU = (4, PIEDS + 3, -71)                                # pend au mur du nord, face au sud
ZC_GAUCHE, ZC_DROITE = -65, -53                             # l'axe des deux couloirs de l'est
GRILLE_ANNEAU = [(10, y, z) for y in (PIEDS, PIEDS + 1, PIEDS + 2) for z in (ZC_GAUCHE - 1, ZC_GAUCHE, ZC_GAUCHE + 1)]
ANCRES_GAUCHE = ((13, PIEDS + 3, ZC_GAUCHE), (30, PIEDS + 3, ZC_GAUCHE))   # sous le toit : a 3,5 des bords de la breche, dans les deux sens
BRECHE_GAUCHE = (17, 26)                                    # 10 blocs de vide
BRECHE_DROITE = (17, 38)                                    # 22 blocs de vide
HAUT_DROITE = PIEDS + 9                                     # le toit du couloir de droite : assez haut pour la rive d'en face
RIVE = (39, 47)                                             # la rive d'en face, 3 blocs plus haut
# le ruban d'air monte aussi dans le vide sous le couloir (10 blocs) : qui s'est lance puis plane plus bas que le sol y est quand meme pris
COURANT_DROITE = {"boite": (25, PIEDS - 10, ZC_DROITE - 1, 29, HAUT_DROITE - 1, ZC_DROITE + 1), "temoin": (14, PIEDS, ZC_DROITE - 1),
                  "temoin_face": "east"}
RAPPEL_5 = (6, PIEDS + 1, -51)
BRISE = (-8, 40, -60)
# ------------------------------------------------------------------------------------------------ la chambre des rotors
CHAMBRE = (36, 60, -77, -58)                                # murs compris
GX0, GZ0 = 40, -74                                          # le coin nord-ouest de la grille ; case (c, r) : x GX0 + 2c, z GZ0 + 2r
HAUT_DES_MURS = 3                                           # les murs de la grille ont 3 de haut
COFFRE_CLE = (37, PIEDS, -70)                               # sur la ligne 2 de la grille, qui n'a ni mur ni deflecteur : la camera y passe
LEVIER_REMISE = (37, PIEDS, -61)
RAPPEL_6 = (37, PIEDS + 1, -63)


def case(c, r):
    """Le bloc d'echantillonnage de la case (c, r) de la grille (son coin nord-ouest), a la hauteur des pieds."""
    return (GX0 + 2 * c, PIEDS, GZ0 + 2 * r)


def _lumiere(b, p):
    if p not in b:
        b[p] = S("light", level=15, waterlogged=False)


def _socle(b, p):
    """Sous un bouton ou une cloche posee au sol : un bloc plein, sinon elle tombe a la pose."""
    b[(p[0], p[1] - 1, p[2])] = S("donjon:pierre_blonde")


def _dalle(b, x, y, z):
    b[(x, y, z)] = S("smooth_quartz") if (x + z) % 4 else S("donjon:pierre_blonde")


# ------------------------------------------------------------------------------------------------ la Galerie
def _plateforme(b, zn, zs, zc, xa):
    gx0, gx1 = GALERIE_X
    for x in range(gx0, gx1 + 1):
        for z in range(zn, zs + 1):
            bord = x in (gx0, gx1) or z in (zn, zs)
            b[(x, E1, z)] = S("donjon:pierre_blonde") if bord or (x * 3 + z) % 7 == 0 else S("smooth_quartz")
    souffles_pied._roche(b, gx0, gx1, zn, zs, E1 - 1, 13, 200 + zn)
    for x in (gx0 + 1, gx1 - 1):                                                  # des parterres le long des cotes
        for z in range(zn + 1, zs):
            if h01(x, 0, z, 211) < 0.5:
                b[(x, PIEDS, z)] = puits.parterre(x, z, 9)
    for px in (xa - 2, xa + 2):                                                   # le portique : deux colonnes, un linteau, une chaine
        for y in range(PIEDS, PIEDS + 5):
            b[(px, y, zc)] = S("donjon:colonne_blonde", axis="y")
    for x in range(xa - 2, xa + 3):
        b[(x, PIEDS + 5, zc)] = S("donjon:pierre_blonde")
    b[(xa, PIEDS + 4, zc)] = S("chain", axis="y", waterlogged=False)
    b[(xa, PIEDS + 3, zc)] = S("donjon:ancrage")                                  # 3,5 au-dessus des pieds : meme regle que la poterne
    for dx, dz in ((0, 2), (-6, 0), (6, 0)):
        _lumiere(b, (xa + dx, PIEDS + 3, zc + dz))


def _escalier_vers_la_galerie(pied):
    """La cage de l'escalier sort au nord : une passerelle au sommet prolonge le palier jusqu'a l'arche (qui perce le mur et sa peau)."""
    tour = souffles_pied.tour_de_l_escalier()
    for x, z in tour[3:10]:
        pied[(x, E1, z)] = S("smooth_quartz_slab", type="top", waterlogged=False)
    (x0, x1), (y0, y1) = SORTIE
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            for z in (-18, -19, -20):
                pied.pop((x, y, z), None)
    for z in (-19, -20):                                                          # les jambages de l'arche
        for y in range(y0, y1 + 1):
            for x in (x0 - 1, x1 + 1):
                pied.setdefault((x, y, z), S("donjon:pierre_blonde"))
    for x in (x0 - 1, x1 + 1):                                                    # une lumiere de part et d'autre, dans le mur
        pied[(x, y1, -18)] = S("donjon:dalle_lumineuse")


def _galerie(b, pied):
    for (zn, zs), zc, xa in zip(PLATEFORMES_G, ZC, XS):
        _plateforme(b, zn, zs, zc, xa)
    for p in LEVIERS_G:
        _socle(b, p)
        b[p] = S("donjon:levier_girouette", face="floor", facing="north", powered=False)
    for c in COURANTS_G:
        _socle(b, c["temoin"])
        b[c["temoin"]] = S("donjon:manche_a_air", facing=c["sens"], force=2)
    _socle(b, RAPPEL_G)
    b[RAPPEL_G] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    _escalier_vers_la_galerie(pied)
    for p in [p for p in b if p[2] == -20 and p[1] == E1 and p in pied and pied[p][0] == "donjon:colonne_blonde"]:
        del b[p]                                                                   # les pilastres de la salle gardent leur fut jusqu'au bout


# ------------------------------------------------------------------------------------------------ la salle 5
def dans_la_salle5(x, z):
    x0, x1, z0, z1 = SALLE5
    if not (x0 <= x <= x1 and z0 <= z <= z1):
        return False
    cx, cz = min(max(x, x0 + RAYON5), x1 - RAYON5), min(max(z, z0 + RAYON5), z1 - RAYON5)
    return (x - cx) ** 2 + (z - cz) ** 2 <= RAYON5 ** 2


def _salle5(b):
    x0, x1, z0, z1 = SALLE5
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not dans_la_salle5(x, z):
                continue
            mur = any(not dans_la_salle5(x + dx, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            b[(x, E1, z)] = S("moss_block") if h01(x // 2, 0, z // 2, 221) < 0.35 and not mur else S("smooth_quartz")
            b[(x, HAUT, z)] = S("donjon:dalle_lumineuse") if x % 4 == 0 and z % 4 == 0 else S("donjon:plafond_lames", axis="x")
            if mur:
                for y in range(PIEDS, HAUT):
                    b[(x, y, z)] = S("donjon:colonne_blonde", axis="y") if (x + z) % 6 == 0 else S("donjon:pierre_blonde")
    souffles_pied._roche(b, x0, x1, z0, z1, E1 - 1, 16, 227)
    for x, z in ((-14, -66), (-14, -55), (-4, -61), (2, -66), (-19, -61), (4, -56), (-9, -69)):          # des carillons au plafond
        b[(x, HAUT - 1, z)] = S("bell", attachment="ceiling", facing="north", powered=False)
    for x in range(x0 + 4, x1 - 2, 6):
        for z in (-67, -60, -54):
            if dans_la_salle5(x, z):
                _lumiere(b, (x, 44, z))
                _lumiere(b, (x, PIEDS + 2, z))
    for x, z in ((-16, -69), (-16, -52), (-2, -69), (-4, -52), (7, -62), (-21, -62), (3, -52), (-9, -52)):    # des fleurs au pied des murs
        if dans_la_salle5(x, z) and (x, PIEDS, z) not in b:
            b[(x, PIEDS, z)] = puits.parterre(x, z, 11)
    for x in range(x0 + 4, x1 - 3, 5):                                                                     # des lierres qui pendent
        for z in (z0 + 1, z1 - 1):
            for k in range(1, 3 + int(h01(x, 1, z, 231) * 6)):
                b.setdefault((x, HAUT - 1 - k, z), S("donjon:lierre_rideau"))
    for z in range(-68, -65):                                                                              # la porte de l'ouest
        for y in range(PIEDS, PIEDS + 4):
            b.pop((x0, y, z), None)
    for zc in (ZC_GAUCHE, ZC_DROITE):                                                                      # et les deux de l'est
        for z in range(zc - 1, zc + 2):
            for y in range(PIEDS, PIEDS + 4):
                b.pop((x1, y, z), None)
    (bx0, bx1), (bz0, bz1) = PONT_OUEST                                                                    # le pont de la Galerie
    for x in range(bx0, bx1 + 1):
        for z in range(bz0, bz1 + 1):
            b[(x, E1, z)] = S("donjon:pierre_blonde")
        for z in (bz0 - 1, bz1 + 1):
            b[(x, PIEDS, z)] = S("donjon:garde_corps", north=False, south=False, east=True, west=True, waterlogged=False)
    b[ANNEAU] = S("donjon:anneau_traction", facing="south", tire=False)
    _socle(b, RAPPEL_5)
    b[RAPPEL_5] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    for p in GRILLE_ANNEAU:                                                                                # le couloir de gauche, grille baissee
        b[p] = S("iron_bars", north=True, south=True, east=False, west=False, waterlogged=False)


# ------------------------------------------------------------------------------------------------ les deux couloirs de l'est
def _tunnel(b, zc, x0, x1, haut, trou=None, seed=233):
    """Un couloir de 3 de large le long de x : sol (sauf le trou), murs et toit a la hauteur `haut`, une dalle lumineuse tous les 6."""
    for x in range(x0, x1 + 1):
        vide = trou is not None and trou[0] <= x <= trou[1]
        for z in range(zc - 2, zc + 3):
            if not vide:
                _dalle(b, x, E1, z)
            if z in (zc - 2, zc + 2):
                for y in range(PIEDS, haut):
                    b[(x, y, z)] = S("donjon:pierre_blonde")
            b[(x, haut, z)] = S("donjon:pierre_blonde")
        if x % 6 == 0:
            b[(x, haut, zc)] = S("donjon:dalle_lumineuse")
            _lumiere(b, (x, haut - 1, zc))
        if haut > PIEDS + 4 and x % 3 == 0:                                           # un haut toit n'eclaire pas le sol : des lanternes dans les murs
            for z in (zc - 2, zc + 2):
                b[(x, PIEDS + 2, z)] = S("sea_lantern")
    morceaux = [(x0, x1)] if trou is None else [(x0, trou[0] - 1), (trou[1] + 1, x1)]
    for t0, t1 in morceaux:
        if t0 <= t1:
            souffles_pied._roche(b, t0, t1, zc - 2, zc + 2, E1 - 1, 9, seed + t0)


def _couloir_gauche(b):
    _tunnel(b, ZC_GAUCHE, 10, CHAMBRE[0] - 1, PIEDS + 4, trou=BRECHE_GAUCHE)
    for ancre in ANCRES_GAUCHE:
        b[ancre] = S("donjon:ancrage")


def _couloir_droite(b):
    zc = ZC_DROITE
    r0, r1 = RIVE
    _tunnel(b, zc, 10, r1, HAUT_DROITE, trou=BRECHE_DROITE, seed=239)
    for x in range(r0, r1 + 1):                                                                             # la rive : trois blocs plus haut
        for z in range(zc - 1, zc + 2):
            for y in range(E1, E1 + 3):
                b[(x, y, z)] = S("donjon:carreaux_bassin")
            _dalle(b, x, E1 + 3, z)
    for y in range(E1, HAUT_DROITE + 1):                                                                    # le fond du couloir, la porte scellee
        for z in range(zc - 2, zc + 3):
            b[(r1 + 1, y, z)] = S("donjon:pierre_blonde")
    for y in (E1 + 4, E1 + 5, E1 + 6):
        for z in (zc - 1, zc + 1):
            b[(r1 + 1, y, z)] = S("waxed_copper_block")
    b[(r1 + 1, E1 + 6, zc)] = S("waxed_chiseled_copper")
    b[(r1 + 1, E1 + 4, zc)] = S("iron_door", facing="west", half="lower", hinge="left", open=False, powered=False)
    b[(r1 + 1, E1 + 5, zc)] = S("iron_door", facing="west", half="upper", hinge="left", open=False, powered=False)
    _socle(b, COURANT_DROITE["temoin"])
    b[COURANT_DROITE["temoin"]] = S("donjon:manche_a_air", facing=COURANT_DROITE["temoin_face"], force=0)


# ------------------------------------------------------------------------------------------------ la chambre des rotors
def _chambre(b):
    x0, x1, z0, z1 = CHAMBRE
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            mur = x in (x0, x1) or z in (z0, z1)
            b[(x, E1, z)] = S("donjon:pierre_blonde") if mur else S("moss_block") if (x < GX0 and h01(x, 0, z, 245) < 0.3) else S("smooth_quartz")
            b[(x, E1 + 5, z)] = S("donjon:dalle_lumineuse") if x % 4 == 0 and z % 4 == 0 else S("donjon:plafond_lames", axis="z")
            if mur:
                for y in range(PIEDS, E1 + 5):
                    b[(x, y, z)] = S("donjon:colonne_blonde", axis="y") if (x + z) % 6 == 0 else S("donjon:pierre_blonde")
    for z in range(ZC_GAUCHE - 1, ZC_GAUCHE + 2):                                                           # l'entree : le couloir
        for y in range(PIEDS, PIEDS + 4):
            b.pop((x0, y, z), None)
    nc, nr = rot.TAILLE
    for c in range(nc):                                                                                      # le sol de la grille, case par case
        for r in range(nr):
            for dx in (0, 1):
                for dz in (0, 1):
                    b[(GX0 + 2 * c + dx, E1, GZ0 + 2 * r + dz)] = S("smooth_quartz") if (c + r) % 2 == 0 else S("donjon:pierre_blonde")
    for c, r in rot.MURS:                                                                                    # les murs : 2 x 2, 3 de haut
        for dx in (0, 1):
            for dz in (0, 1):
                for h in range(HAUT_DES_MURS):
                    b[(GX0 + 2 * c + dx, PIEDS + h, GZ0 + 2 * r + dz)] = S("donjon:pierre_blonde")
    for (c, r), depart in zip(rot.DEFLECTEURS, rot.DEPART):
        b[case(c, r)] = S("donjon:deflecteur", facing=rot.FACINGS[depart])
    for c, r in rot.ROTORS:
        b[case(c, r)] = S("donjon:rotor_vent", facing="north", tourne=False, phase=0)
    _socle(b, LEVIER_REMISE)
    b[LEVIER_REMISE] = S("donjon:levier_girouette", face="floor", facing="north", powered=False)
    _socle(b, RAPPEL_6)
    b[RAPPEL_6] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    for x in range(x0 + 3, x1 - 2, 6):
        for z in range(z0 + 3, z1 - 1, 5):
            _lumiere(b, (x, PIEDS + 3, z))
    souffles_pied._roche(b, x0, x1, z0, z1, E1 - 1, 12, 241)


# ------------------------------------------------------------------------------------------------ l'ensemble
def construire(pied, infos):
    b = {}
    _galerie(b, pied)
    _salle5(b)
    _couloir_gauche(b)
    _couloir_droite(b)
    _chambre(b)
    plateforme = puits.plateforme
    nouvelles = {f"galerie{k + 1}": plateforme(f"La Galerie ({k + 1})", E1, *GALERIE_X, *PLATEFORMES_G[k], (0.0, 0.0),
                                                (X_CENTRE + 0.5, PIEDS, ZC[k] + 2.5, 180), False) for k in range(4)}
    nouvelles["salle5"] = plateforme("Les Deux Souffles", E1, -23, 8, -71, -50, (0.0, 0.0), (-17.5, PIEDS, -60.5, 270), False)
    nouvelles["couloir_haut"] = plateforme("Le couloir du haut", E1, 10, 16, ZC_GAUCHE - 1, ZC_GAUCHE + 1, (0.0, 0.0),
                                           (12.5, PIEDS, ZC_GAUCHE + 0.5, 270), False)
    nouvelles["couloir_haut2"] = plateforme("Apres la breche", E1, 27, 35, ZC_GAUCHE - 1, ZC_GAUCHE + 1, (0.0, 0.0),
                                            (31.5, PIEDS, ZC_GAUCHE + 0.5, 270), False)
    nouvelles["couloir_droit"] = plateforme("Le couloir du bas", E1, 10, 16, ZC_DROITE - 1, ZC_DROITE + 1, (0.0, 0.0),
                                            (12.5, PIEDS, ZC_DROITE + 0.5, 270), False)
    nouvelles["chambre"] = plateforme("La chambre des rotors", E1, 37, 59, -76, -59, (0.0, 0.0), (38.5, PIEDS, ZC_GAUCHE + 0.5, 270), False)
    infos["plateformes"] = {**infos["plateformes"], **nouvelles}
    infos["ancres"] = [infos["ancre"], *[(xa, PIEDS + 3, zc) for xa, zc in zip(XS, ZC)], *ANCRES_GAUCHE, ANNEAU]
    infos["etage1"] = {
        "galerie": {"x": GALERIE_X, "plateformes": PLATEFORMES_G, "zc": ZC, "leviers": list(LEVIERS_G), "courants": list(COURANTS_G),
                    "squelettes": list(SQUELETTES), "sortie": SORTIE, "zone": (-48, PIEDS, -71, -28, PIEDS + 3, -20)},
        "salle5": {"zone": (-23, PIEDS, -71, 8, PIEDS + 4, -50), "brise": BRISE, "rappel": RAPPEL_5},
        "anneau": {"pos": ANNEAU, "grille": GRILLE_ANNEAU},
        "droite": COURANT_DROITE,
        "rotors": {"deflecteurs": [case(c, r) for c, r in rot.DEFLECTEURS], "depart": [rot.FACINGS[d] for d in rot.DEPART],
                   "rotors": [case(c, r) for c, r in rot.ROTORS], "murs": list(rot.MURS), "grille": (GX0, GZ0), "taille": rot.TAILLE,
                   "source": rot.SOURCE, "levier": LEVIER_REMISE, "coffre": COFFRE_CLE, "rappel": RAPPEL_6,
                   "zone": (37, PIEDS, -76, 59, PIEDS + 3, -59)},
        "rappels": [RAPPEL_G, RAPPEL_5, RAPPEL_6],
    }
    return b
