# [claude-build]
"""
souffles_aile_a.py - l'aile A de la Tour des Souffles (version 5) : au bout du couloir de droite de la salle des Deux Souffles, la porte de
cuivre, la Salle des Travers (salle 12 : deux vols au-dessus du vide, un courant de travers que le levier-girouette retourne) et le Perchoir
(salle 13 : la penne d'azur, un coffre, un passage a sens unique vers le chemin de ronde du Puits), plus la facade du perron de l'etage 4
(la Porte des Trois Pennes) avec sa premiere lampe. D'apres le dossier de conception (§ 6.5, figure 10) ; les ecarts sont dans
atelier/docs/donjon_souffles_plan.md.
Memes coordonnees que souffles_puits.py. Pur calcul : construire(puits_blocs, autres, infos) rend les blocs de l'aile A, retire quelques
blocs du Puits (les garde-corps de l'arcade ou le passage rejoint le chemin de ronde) et complete `infos["aile_a"]` et `infos["plateformes"]`.
`autres` : tous les blocs deja construits (rien de ce qui s'y trouve n'est ecrase).

Disposition : la porte de cuivre (x 48, au bout du couloir) ouvre sur une levre de 4 blocs, puis 30 blocs de vide : le premier vol (chute de
10) vers le Perchoir de la salle, a 29 ; un mur de roche barre le chemin tout droit, un courant de travers pousse vers le sud et le contourne.
Du bord sud de ce perchoir, le second vol (28 blocs, chute de 9) descend vers le Perchoir (20) : le courant y pousse d'abord vers l'est, vers la
roche ; le levier-girouette le retourne vers l'ouest, vers le Perchoir. Une salle close sous un plafond (un fantome y vole : le soleil le
bruleraient a ciel ouvert).
"""
import math

import souffles_etage1 as e1
import souffles_pied
import souffles_puits as puits
from suspendu_outils import AIR, S, h01

Y_LEVRE = e1.E1 + 3                                         # le sol de la rive et de la levre (bloc) : on y marche a 40
Y12 = 29                                                    # le sol du perchoir de la salle 12 : 10 blocs plus bas
Y13 = 20                                                    # le sol du Perchoir (salle 13) : le chemin de ronde, 9 blocs plus bas
FOND = 12                                                   # le fond des salles, sous le seuil de chute du jeu : on n'y arrive jamais
PORTE = (e1.RIVE[1] + 1, e1.E1 + 4, e1.ZC_DROITE)           # la porte scellee du couloir (la moitie basse)
# ------------------------------------------------------------------------------------------------ la salle des Travers (12)
HALL_A = (49, 92, -56, -29)                                 # l'interieur : 44 x 28
HALL_B = (73, 92, -28, -1)                                  # le second vol : 20 x 28
HAUT_A, HAUT_B = 60, 52                                     # les plafonds (bloc)
LEVRE = (49, 52, -56, -50)                                  # la levre devant la porte : on s'elance d'ici
VIDE_1 = (53, 82)                                           # 30 blocs de vide
PERCHOIR_12 = (83, 92, -56, -29)
MUR_1 = (70, 71, -56, -46)                                  # le mur de roche, du mur du nord jusqu'a 11 blocs
COURANT_1 = {"nom": "travers_a", "boite": (54, 31, -56, 68, 50, -29), "sens": "south", "temoin": (52, Y_LEVRE + 1, -51), "temoin_face": "south"}
COURANT_2 = {"nom": "travers_b", "boite": (73, 22, -26, 92, 40, -15), "sens": "east", "autre": "west", "temoin": (88, Y12 + 1, -31),
             "temoin_face": "east"}
LEVIER = (90, Y12 + 1, -54)                                 # le levier-girouette du perchoir 12
RAPPEL_12 = (84, Y12 + 1, -54)
FANTOME = (68.5, 44.0, -40.5)
# ------------------------------------------------------------------------------------------------ le Perchoir (13)
PERCHOIR_13 = (73, 86, 0, 14)
ROCHE_SE = (87, 92, 0, 14)                                  # la roche a l'est du Perchoir : on ne s'y pose pas
PIEDESTAL = (79, Y13 + 1, 8)
COFFRE_13 = (81, Y13 + 1, 13)
RAPPEL_13 = (84, Y13 + 1, 2)
TUNNEL_Z = (5, 7)                                           # le passage de retour : 3 de large, 4 de haut, du Perchoir au Puits
TUNNEL_X = (23, 72)
PORTE_RETOUR = ((22, Y13 + 1, 6), (22, Y13 + 2, 6))         # une porte de fer : sans plaque de ce cote, elle ne s'ouvre que depuis le tunnel
PLAQUE = (23, Y13 + 1, 6)
# ------------------------------------------------------------------------------------------------ la facade du perron (etage 4)
FACADE_X = -16
FACADE_Z = (-13, -9)                                        # dans l'enceinte du Puits (la paroi et sa margelle, a y 90, commencent plus au nord)
HAUT_FACADE = 92
LAMPE_Y = 90
LAMPES = {"azur": -12, "cuivre": -11, "orage": -10}        # z de chaque lampe sur la facade
VERRES = {"azur": "light_blue_stained_glass", "cuivre": "orange_stained_glass", "orage": "purple_stained_glass"}


def _lumiere(b, p):
    if p not in b:
        b[p] = S("light", level=15, waterlogged=False)


def _dalle(x, z):
    return S("smooth_quartz") if (x + z) % 4 else S("donjon:pierre_blonde")


def _libre(b, autres, p):
    """Peut-on poser ici ? Pas sur un bloc d'une autre partie de la Tour (la porte, les murs du couloir)."""
    return p not in autres or autres[p] == AIR


def _coque(b, autres, boite, haut, graine, trous=(), sans=()):
    """Une grande salle close : un fond de roche, des murs de pierre blonde (pilastres tous les 6, fenetres de ciel), un plafond a lames.
    `trous` : [(x0, x1, z0, z1, y_max)], des colonnes de mur ouvertes jusqu'a y_max ; `sans` : {"nord", "sud"}, une rangee a ne pas faire."""
    x0, x1, z0, z1 = boite
    ignorees = {z0 - 1 if "nord" in sans else None, z1 + 1 if "sud" in sans else None}
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            if z in ignorees:
                continue
            mur = x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1)
            nom = "stone" if h01(x, 0, z, graine) < 0.5 else "tuff"
            b[(x, FOND, z)] = S(nom) if h01(x, 1, z, graine) > 0.25 else S("mossy_cobblestone")
            b[(x, haut, z)] = S("donjon:dalle_lumineuse") if (x % 6 == 0 and z % 6 == 0) else S("donjon:plafond_lames", axis="x")
            if not mur:
                continue
            ouvert = max([t[4] for t in trous if t[0] <= x <= t[1] and t[2] <= z <= t[3]], default=FOND)
            for y in range(max(FOND + 1, ouvert + 1), haut):
                if not _libre(b, autres, (x, y, z)):
                    continue
                pilastre = (x + z) % 6 == 0
                fenetre = (not pilastre) and 40 <= y <= 54 and (x + z) % 6 in (2, 3, 4) and y < haut - 2
                b[(x, y, z)] = (S("donjon:colonne_blonde", axis="y") if pilastre
                                else S("light_blue_stained_glass_pane", north=False, south=False, east=False, west=False, waterlogged=False)
                                if fenetre else S("donjon:pierre_blonde"))


def _eclairage(b, boite, ys):
    x0, x1, z0, z1 = boite
    for x in range(x0 + 3, x1, 9):
        for z in range(z0 + 3, z1, 9):
            for y in ys:
                _lumiere(b, (x, y, z))


def _plateau(b, boite, y, graine, profondeur=10):
    """Un sol de dalles avec un dessous de roche qui s'effile."""
    x0, x1, z0, z1 = boite
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            b[(x, y, z)] = _dalle(x, z) if x in (x0, x1) or z in (z0, z1) or (x * 3 + z) % 7 else S("donjon:pierre_blonde")
    souffles_pied._roche(b, x0, x1, z0, z1, y - 1, profondeur, graine)


def _socle(b, p):
    b[(p[0], p[1] - 1, p[2])] = S("donjon:pierre_blonde")


def _roche_pleine(b, x0, x1, z0, z1, y0, y1, graine):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(y0, y1 + 1):
                h = h01(x, y, z, graine)
                b[(x, y, z)] = S("mossy_cobblestone") if h < 0.12 else S("stone") if h < 0.55 else S("tuff") if h < 0.85 else S("andesite")


# ------------------------------------------------------------------------------------------------ la salle des Travers
def _salle_12(b, autres):
    ax0, ax1, az0, az1 = HALL_A
    bx0, bx1, bz0, bz1 = HALL_B
    # la salle A, puis la salle B : le mur sud de A est ouvert sous le plafond de B, et B n'a ni mur nord (c'est l'interieur de A) ni mur sud
    # (c'est le Perchoir)
    _coque(b, autres, HALL_A, HAUT_A, 301, trous=[(bx0, bx1, az1 + 1, az1 + 1, HAUT_B - 1)])
    _coque(b, autres, HALL_B, HAUT_B, 311, sans=("nord", "sud"))
    # la levre devant la porte et les deux perchoirs
    lx0, lx1, lz0, lz1 = LEVRE
    _plateau(b, LEVRE, Y_LEVRE, 321, 9)
    _plateau(b, PERCHOIR_12, Y12, 322, 10)
    for x in range(lx0, lx1 + 1):                                                          # la levre est un balcon : un peu de verdure
        for z in (lz0, lz1):
            if h01(x, 0, z, 323) < 0.6:
                b[(x, Y_LEVRE + 1, z)] = puits.parterre(x, z, 31)
    # le mur de roche, du fond au plafond
    mx0, mx1, mz0, mz1 = MUR_1
    _roche_pleine(b, mx0, mx1, mz0, mz1, FOND + 1, HAUT_A - 1, 331)
    # l'eclairage : des lumieres invisibles dans le vide, a hauteur de vol
    _eclairage(b, HALL_A, (34, 46, 54))
    _eclairage(b, HALL_B, (26, 38, 46))
    for x in range(lx0 + 1, lx1 + 1, 2):
        _lumiere(b, (x, Y_LEVRE + 3, lz0 + 1))
        _lumiere(b, (x, Y_LEVRE + 3, lz1 - 1))
    # le perchoir 12 : le levier-girouette, sa manche a air, la cloche de rappel
    _socle(b, LEVIER)
    b[LEVIER] = S("donjon:levier_girouette", face="floor", facing="north", powered=False)
    _socle(b, RAPPEL_12)
    b[RAPPEL_12] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    for c in (COURANT_1, COURANT_2):
        x, y, z = c["temoin"]
        b[(x, y - 1, z)] = S("stripped_oak_log", axis="y")
        b[(x, y, z)] = S("donjon:manche_a_air", facing=c["temoin_face"], force=0)
        for dy in (1, 2):
            b.pop((x, y + dy, z), None)
    for x in range(PERCHOIR_12[0] + 1, PERCHOIR_12[1], 3):                                 # de la lumiere sur le perchoir, pour qu'on le voie de loin
        for z in (PERCHOIR_12[2] + 2, (PERCHOIR_12[2] + PERCHOIR_12[3]) // 2, PERCHOIR_12[3] - 2):
            _lumiere(b, (x, Y12 + 4, z))
    # les courants : leurs cases restent vides, le datapack les remplit
    for c in (COURANT_1, COURANT_2):
        x0, y0, z0, x1, y1, z1 = c["boite"]
        for p in ((x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)):
            if b.get(p, AIR)[0] == "minecraft:light":
                del b[p]


# ------------------------------------------------------------------------------------------------ le Perchoir
def _perchoir_13(b, autres, puits_blocs):
    x0, x1, z0, z1 = PERCHOIR_13
    _plateau(b, PERCHOIR_13, Y13, 341, 8)
    _roche_pleine(b, *ROCHE_SE[:2], *ROCHE_SE[2:], Y13, HAUT_B - 1, 342)                    # le mur de roche a l'est : du sol au plafond
    # la salle close (sud et ouest du perchoir) : murs jusqu'au plafond de B
    for x in range(x0 - 1, HALL_B[1] + 2):
        for z in range(z0, z1 + 2):
            mur = x in (x0 - 1, HALL_B[1] + 1) or z == z1 + 1
            if mur:
                for y in range(FOND + 1, HAUT_B):
                    pilastre = (x + z) % 6 == 0
                    b.setdefault((x, y, z), S("donjon:colonne_blonde", axis="y") if pilastre else S("donjon:pierre_blonde"))
            b[(x, HAUT_B, z)] = S("donjon:dalle_lumineuse") if (x % 6 == 0 and z % 6 == 0) else S("donjon:plafond_lames", axis="x")
    for x in range(x0 - 1, HALL_B[1] + 2):                                                  # le fond, sous le Perchoir
        for z in range(z0, z1 + 2):
            b.setdefault((x, FOND, z), S("stone"))
    for y in range(Y13 + 1, Y13 + 5):                                                       # l'ouverture du passage de retour (mur ouest)
        for z in range(TUNNEL_Z[0], TUNNEL_Z[1] + 1):
            b.pop((x0 - 1, y, z), None)
    for x in range(x0 + 1, x1 + 1, 4):
        for z in (z0 + 2, z1 - 1):
            _lumiere(b, (x, Y13 + 3, z))
    for x, z in ((x0 + 2, z0 + 2), (x1 - 2, z0 + 2), (x0 + 2, z1 - 2), (x1 - 2, z1 - 2)):
        _lumiere(b, (x, Y13 + 5, z))
    # le socle de la penne (la penne, elle, est une entite que le datapack pose), le coffre, la cloche
    px, py, pz = PIEDESTAL
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            b[(px + dx, py - 1, pz + dz)] = S("donjon:pierre_blonde")
    b[(px, py, pz)] = S("donjon:colonne_blonde", axis="y")
    b[COFFRE_13] = S("donjon:coffre_souffles", facing="north", open=False, waterlogged=False)
    _socle(b, RAPPEL_13)
    b[RAPPEL_13] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    _lumiere(b, (px, py + 3, pz))
    # le passage de retour : du Perchoir (mur ouest) jusqu'a l'arcade du Puits
    tx0, tx1 = TUNNEL_X
    tz0, tz1 = TUNNEL_Z
    for x in range(tx0, tx1 + 1):
        for z in range(tz0 - 1, tz1 + 2):
            mur = z in (tz0 - 1, tz1 + 1)
            b[(x, Y13, z)] = _dalle(x, z)
            for dy in (1, 2):
                if _libre(b, autres, (x, Y13 - dy, z)):                                     # sous le sol : pas sur la roche de l'ile
                    b[(x, Y13 - dy, z)] = S("donjon:pierre_blonde") if dy < 2 else S("stone")
            for y in range(Y13 + 1, Y13 + 5):
                if mur:
                    b[(x, y, z)] = S("donjon:pierre_blonde")
            b[(x, Y13 + 5, z)] = S("donjon:pierre_blonde")
        if x % 5 == 0:
            b[(x, Y13 + 3, tz0 - 1)] = S("sea_lantern")
            b[(x, Y13 + 3, tz1 + 1)] = S("sea_lantern")
    # le bout du passage : la porte de fer (un seul battant, sur l'axe) entre deux montants, une plaque devant
    for y in range(Y13 + 1, Y13 + 5):
        for z in range(tz0, tz1 + 1):
            b[(tx0 - 1, y, z)] = S("donjon:pierre_blonde")
    for z in range(tz0, tz1 + 1):                                                           # le seuil : une porte ne tient pas sur du vide
        if _libre(b, autres, (tx0 - 1, Y13, z)):
            b[(tx0 - 1, Y13, z)] = _dalle(tx0 - 1, z)
    (bas, haut) = PORTE_RETOUR
    b[bas] = S("iron_door", facing="west", half="lower", hinge="left", open=False, powered=False)
    b[haut] = S("iron_door", facing="west", half="upper", hinge="left", open=False, powered=False)
    b[PLAQUE] = S("stone_pressure_plate", powered=False)
    for x in range(tx0 - 4, tx0):                                                           # les garde-corps de l'arcade du Puits, devant la porte
        for z in range(tz0, tz1 + 1):
            if puits_blocs.get((x, Y13 + 1, z), AIR)[0] == "donjon:garde_corps":
                del puits_blocs[(x, Y13 + 1, z)]


# ------------------------------------------------------------------------------------------------ la facade du perron
def _facade(b, puits_blocs):
    """La Porte des Trois Pennes, vue du perron : un mur de pierre blonde, une porte de cuivre scellee, trois niches ou des lampes de penne
    s'allument (des verres colores devant un bloc de lumiere : ici, des blocs de Minecraft, pas un bloc du mod)."""
    y0 = puits.ETAGES[4] + 1
    z0, z1 = FACADE_Z
    for z in range(z0, z1 + 1):
        for y in range(y0, HAUT_FACADE + 1):
            b[(FACADE_X, y, z)] = S("donjon:pierre_blonde")
    for z in (z0, z1):                                                                    # deux pilastres
        for y in range(y0, HAUT_FACADE + 1):
            b[(FACADE_X + 1, y, z)] = S("donjon:colonne_blonde", axis="y")
    for z in range(z0 + 1, z1):                                                           # le linteau
        b[(FACADE_X + 1, HAUT_FACADE, z)] = S("donjon:pierre_blonde")
    for z in range(z0 + 1, z1):                                                           # la porte scellee : du cuivre cire, 3 x 4
        for y in range(y0, y0 + 4):
            b[(FACADE_X, y, z)] = S("waxed_copper_block") if y < y0 + 3 else S("waxed_chiseled_copper")
    for nom, z in LAMPES.items():
        b[(FACADE_X, LAMPE_Y, z)] = S("black_concrete")                                   # le fond (éteint) ; allumé : un bloc de lumière
        b[(FACADE_X + 1, LAMPE_Y, z)] = S("gray_stained_glass")                           # le verre (éteint)
    for z in range(z0 + 1, z1):
        b[(FACADE_X + 1, LAMPE_Y - 1, z)] = S("donjon:pierre_blonde")                     # la tablette sous les lampes


# ------------------------------------------------------------------------------------------------ l'ensemble
def construire(puits_blocs, autres, infos):
    b = {}
    _salle_12(b, autres)
    _perchoir_13(b, autres, puits_blocs)
    _facade(b, puits_blocs)
    plateforme = puits.plateforme
    nouvelles = {
        "travers_levre": plateforme("La levre de la salle des Travers", Y_LEVRE, LEVRE[0], LEVRE[1], LEVRE[2], LEVRE[3], (0.0, 0.0),
                                    (LEVRE[0] + 0.5, Y_LEVRE + 1, e1.ZC_DROITE + 0.5, 270), False),
        "perchoir_12": plateforme("Le perchoir de la salle des Travers", Y12, *PERCHOIR_12, (0.0, 0.0),
                                  (PERCHOIR_12[0] + 1.5, Y12 + 1, PERCHOIR_12[2] + 3.5, 180), False),
        "perchoir_13": plateforme("Le Perchoir", Y13, *PERCHOIR_13, (0.0, 0.0), (PERCHOIR_13[0] + 3.5, Y13 + 1, 6.5, 270), False),
    }
    infos["plateformes"] = {**infos["plateformes"], **nouvelles}
    z0, z1 = FACADE_Z
    infos["aile_a"] = {
        "porte": {"cases": [PORTE, (PORTE[0], PORTE[1] + 1, PORTE[2])], "rive": (e1.RIVE[0], Y_LEVRE + 1, e1.ZC_DROITE - 1,
                                                                                  e1.RIVE[1], Y_LEVRE + 4, e1.ZC_DROITE + 1)},
        "couloir": {"zone": (10, e1.PIEDS, e1.ZC_DROITE - 1, 16, e1.PIEDS + 3, e1.ZC_DROITE + 1), "courant": e1.COURANT_DROITE},
        "salle12": {"zone": (HALL_A[0], 31, HALL_A[2], HALL_A[1], 58, HALL_A[3]), "fantome": FANTOME, "mur": MUR_1},
        "courants": [COURANT_1, COURANT_2],
        "levier": LEVIER,
        "perchoir12": {"zone": (PERCHOIR_12[0], Y12 + 1, PERCHOIR_12[2], PERCHOIR_12[1], Y12 + 4, PERCHOIR_12[3]), "bord_sud": PERCHOIR_12[3]},
        "perchoir13": {"zone": (PERCHOIR_13[0], Y13 + 1, PERCHOIR_13[2], PERCHOIR_13[1], Y13 + 4, PERCHOIR_13[3]), "piedestal": PIEDESTAL,
                       "coffre": COFFRE_13, "boite": PERCHOIR_13},
        "retour": {"porte": list(PORTE_RETOUR), "plaque": PLAQUE},
        "lampes": {nom: {"fond": (FACADE_X, LAMPE_Y, z), "verre": (FACADE_X + 1, LAMPE_Y, z), "teinte": VERRES[nom]} for nom, z in LAMPES.items()},
        "facade": {"x": FACADE_X, "z": FACADE_Z, "haut": HAUT_FACADE},
        "rappels": [RAPPEL_12, RAPPEL_13],
    }
    return b
