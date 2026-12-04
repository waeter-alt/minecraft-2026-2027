# [claude-build]
"""
souffles_etage3.py - l'etage 3 de la Tour des Souffles (version 4) : la galerie qui monte de la porte du Nid, le pont, l'Aire du
Seraphin (salle 9), le couloir et le Sanctuaire du Nid (salle 10) dont la grande fenetre ouvre sur le puits : de la, la paravoile mene a la
plateforme du premier envol (salle 11, le balcon de l'etage 2). D'apres le dossier de conception (§ 6.4, figure 9) ; les ecarts sont dans
atelier/docs/donjon_souffles_plan.md.
Memes coordonnees que souffles_puits.py. Pur calcul : construire(puits_blocs, infos) rend les blocs de l'etage 3, perce la paroi du puits (il
en retire des blocs) et complete `infos["etage3"]`.

Disposition : de la porte du Nid (mur est du Carillon, y 51) une galerie monte d'une demi-marche par colonne vers l'est puis un pont vers le
nord (16 blocs de haut) jusqu'a l'Aire : un cercle de 18 de rayon, a ciel ouvert, ceint de piliers, avec un bassin carre, quatre mats a
ancrage, une entree ouverte entre deux montants et une herse a la sortie, qui se leve a la victoire. Un couloir mene de l'Aire au
Sanctuaire, au-dessus de la salle des soufflets : une chambre calme, un nid, un coffre, et une immense fenetre qui s'ouvre dans la paroi du
puits sur le Balcon 3. Du Balcon 3, la plateforme du premier envol (le balcon de l'etage 2) est 12 blocs plus bas, de l'autre cote.
"""
import math

import souffles_etage2 as e2
import souffles_pied
import souffles_puits as puits
from suspendu_outils import S, h01

E3 = 66                                                     # le sol de l'Aire, du couloir et du Sanctuaire (bloc) : on y marche a 67
PIEDS3 = E3 + 1
# ------------------------------------------------------------------------------------------------ la galerie du Nid et le pont
GAL_Z = (68, 70)                                            # la galerie longe la face est du Carillon, puis court vers l'est
GAL_X0 = e2.PORTE_NID[0] + 1                                # la premiere colonne, derrouee de la porte : x -35
GAL_PLAT = 2                                                # colonnes plates devant la porte
GAL_COLONNES = 26                                           # puis une demi-marche par colonne : 13 blocs
PONT_X = (-9, -7)
PONT_Z0 = GAL_Z[0] - 1                                      # le pont part du coin de la galerie vers le nord
PONT_Z1 = 59                                                # et finit sur le bord de l'Aire (son dernier rang est dans l'Aire)
# ------------------------------------------------------------------------------------------------ l'Aire du Seraphin (salle 9)
AIRE_C = (-16, 44)                                          # assez a l'est pour ne pas toucher le toit du Carillon
AIRE_R = 18
BASSIN = (-22, -11, 38, 49)                                 # x0, x1, z0, z1 : 12 x 12, eau de y 62 a 66
BASSIN_FOND = 61
MATS = ((-25, 35), (-7, 35), (-25, 53), (-7, 53))
HAUT_MAT = 12                                               # un mat de 12 : son ancrage, pose par le combat, est au-dessus ; on en plonge
PERCHE_SERAPHIN = (AIRE_C[0] + 0.5, PIEDS3 + 10, AIRE_C[1] + 0.5)         # ou il se tient oeil ouvert : 10 au-dessus du sol, au centre
APPARITION_SERAPHIN = (AIRE_C[0] + 0.5, PIEDS3 + 11, AIRE_C[1] - 8.5)
# le cylindre d'ou il ne sort pas (centre x, centre z, rayon, plafond de ses pieds) : il tient dans la ceinture, et sa boite (3 de haut)
# reste sous le dessous de roche de la Couronne, qui commence a y 88 au-dessus de l'est de l'Aire
ARENE_SERAPHIN = (AIRE_C[0] + 0.5, AIRE_C[1] + 0.5, 13, PIEDS3 + 17)         # a 14, la bouche du couloir (a 15,3 du centre) le touchait
COFFRE_VOILE = (-13, PIEDS3, 57)                            # le coffre de la paravoile, pres de l'entree, avant la ligne ou le combat commence
ENTREE = (PONT_X[0], PONT_X[1])                             # la herse d'entree, sur l'axe du pont
SORTIE_X = (-27, -25)                                       # le couloir du Sanctuaire
COULOIR_Z = (14, 26)
# ------------------------------------------------------------------------------------------------ le Sanctuaire du Nid (salle 10)
SANCTUAIRE = (-54, -24, -14, 13)                            # murs compris : 31 x 28
FENETRE = (-6, 6)                                           # z : l'immense fenetre, dans le mur est
HAUT_SANCT = 80
COFFRE_NID_SALLE = (-45, PIEDS3, 0)
PLATEFORME_11 = (11, 21, -3, 5)                             # le balcon de l'etage 2 (y 54) : on y atterrit 12 blocs plus bas
ESCALE = (-20, 56, 0)                                       # les lanternes de la plateforme du premier envol
PERCHE_NID = (-34.5, PIEDS3, 0.5, 270)
NID = "donjon:nid_brindilles"                               # le bloc du nid (mod 4.15.0)
NID_CENTRE = ((SANCTUAIRE[0] + SANCTUAIRE[1]) // 2 - 3, 0)  # le nid du Sanctuaire : au milieu de la salle, un peu vers l'ouest ; le coffre est a son bord ouest


def _lumiere(b, p):
    if p not in b:
        b[p] = S("light", level=15, waterlogged=False)


def _dalle(x, z):
    return S("smooth_quartz") if (x + z) % 4 else S("donjon:pierre_blonde")


def _dans_l_aire(x, z, marge=0.0):
    return (x - AIRE_C[0]) ** 2 + (z - AIRE_C[1]) ** 2 < (AIRE_R + marge) ** 2


# ------------------------------------------------------------------------------------------------ la galerie du Nid et le pont
def _colonne(b, x, z0, z1, surface, nord=True, sud=True):
    """Une colonne de la galerie (le long de x) : une dalle a `surface` (pieds), son soutien, et un garde-corps a chaque bord sauf s'il est
    retire (le pont part du bord nord)."""
    y = math.ceil(surface) - 1
    for k in range(z0, z1 + 1):
        b[(x, y, k)] = S("smooth_quartz_slab", type="bottom" if surface != int(surface) else "top", waterlogged=False)
        for dy in range(1, 4):
            b[(x, y - dy, k)] = S("donjon:pierre_blonde") if dy < 3 else S("stone")
    for k, present in ((z0 - 1, nord), (z1 + 1, sud)):
        if present:
            b[(x, y + 1, k)] = S("donjon:garde_corps", north=False, south=False, east=True, west=True, waterlogged=False)


def _galerie(b):
    z0, z1 = GAL_Z
    surface = float(e2.PIEDS_C)
    colonnes = []
    for j in range(GAL_PLAT + GAL_COLONNES):
        if j >= GAL_PLAT:
            surface += 0.5
        colonnes.append((GAL_X0 + j, surface))
    for x, s in colonnes:
        _colonne(b, x, z0, z1, s, nord=not PONT_X[0] <= x <= PONT_X[1])
        if x % 5 == 0:
            _lumiere(b, (x, math.ceil(s) + 2, z0 + 1))
    xf, sf = colonnes[-1]
    for x in range(xf + 1, PONT_X[1] + 1):                                              # le coin : un palier a la fin de la galerie
        for z in range(z0, z1 + 1):
            b[(x, math.ceil(sf) - 1, z)] = S("smooth_quartz_slab", type="top", waterlogged=False)
            for dy in range(1, 4):
                b[(x, math.ceil(sf) - 1 - dy, z)] = S("donjon:pierre_blonde") if dy < 3 else S("stone")
    surface = sf
    for i, z in enumerate(range(PONT_Z0, PONT_Z1 - 1, -1)):                              # le pont : vers le nord, encore une demi-marche par colonne
        if surface < PIEDS3:
            surface += 0.5
        for x in range(PONT_X[0], PONT_X[1] + 1):
            y = math.ceil(surface) - 1
            b[(x, y, z)] = S("smooth_quartz_slab", type="bottom" if surface != int(surface) else "top", waterlogged=False)
            for dy in range(1, 4):
                b[(x, y - dy, z)] = S("donjon:pierre_blonde") if dy < 3 else S("stone")
        for x in (PONT_X[0] - 1, PONT_X[1] + 1):
            b[(x, math.ceil(surface), z)] = S("donjon:garde_corps", north=True, south=True, east=False, west=False, waterlogged=False)
        if z % 4 == 0:
            _lumiere(b, (PONT_X[0] + 1, math.ceil(surface) + 2, z))
    return surface


# ------------------------------------------------------------------------------------------------ l'Aire
def _aire(b):
    cx, cz = AIRE_C
    n = AIRE_R + 2
    for x in range(cx - n, cx + n + 1):
        for z in range(cz - n, cz + n + 1):
            if not _dans_l_aire(x, z):
                continue
            b[(x, E3, z)] = _dalle(x, z)
    # le dessous de roche, en cone (8 de profondeur : il reste au-dessus de la voute de la Citerne, a 57)
    for k in range(1, 9):
        rayon = AIRE_R * (1.0 - 0.085 * k)
        for x in range(cx - n, cx + n + 1):
            for z in range(cz - n, cz + n + 1):
                if (x - cx) ** 2 + (z - cz) ** 2 < rayon ** 2 + 6 * (h01(x, k, z, 401) - 0.5):
                    nom_ = "mossy_cobblestone" if k < 2 else "stone" if h01(x, k, z, 402) < 0.5 else "tuff"
                    b.setdefault((x, E3 - k, z), S(nom_))
    bx0, bx1, bz0, bz1 = BASSIN                                                         # le bassin carre : 5 de fond, eau a fleur de sol
    for x in range(bx0, bx1 + 1):
        for z in range(bz0, bz1 + 1):
            for y in range(BASSIN_FOND + 1, E3 + 1):
                b[(x, y, z)] = S("water", level=0)
            b[(x, BASSIN_FOND, z)] = S("donjon:carreaux_bassin")
            for y in (E3 + 1, E3 + 2):
                b.pop((x, y, z), None)
    for x, z in ((bx0 + 2, bz0 + 2), (bx1 - 2, bz0 + 2), (bx0 + 2, bz1 - 2), (bx1 - 2, bz1 - 2)):
        b[(x, BASSIN_FOND, z)] = S("sea_lantern")
    # la ceinture : des piliers de pierre blonde tous les 20 degres, un garde-corps entre eux, une poutre au sommet
    for k in range(18):
        a = 2 * math.pi * k / 18
        px, pz = round(cx + (AIRE_R - 1) * math.cos(a)), round(cz + (AIRE_R - 1) * math.sin(a))
        for y in range(E3 + 1, E3 + 8):
            b[(px, y, pz)] = S("donjon:colonne_blonde", axis="y")
        b[(px, E3 + 8, pz)] = S("donjon:pierre_blonde")
        _lumiere(b, (px, E3 + 5, pz))
    for deg in range(0, 360):
        a = math.radians(deg)
        x, z = round(cx + (AIRE_R - 1) * math.cos(a)), round(cz + (AIRE_R - 1) * math.sin(a))
        if (x, E3 + 1, z) not in b:
            b[(x, E3 + 1, z)] = S("donjon:garde_corps", north=True, south=True, east=True, west=True, waterlogged=False)
    # les quatre mats : un tronc de 12, un ancrage au sommet, une manche a air
    for mx, mz in MATS:
        for y in range(E3 + 1, E3 + 1 + HAUT_MAT):
            b[(mx, y, mz)] = S("stripped_oak_log", axis="y")
        b[(mx, E3 + 1 + HAUT_MAT, mz)] = S("lightning_rod", facing="up", powered=False, waterlogged=False)   # l'ancrage vient avec le combat
        _lumiere(b, (mx + 1, E3 + HAUT_MAT - 1, mz))                                    # (le nid au pied du mat : _habiller_l_aire)
    for x in range(cx - 14, cx + 15, 6):                                                # des fleurs, des lumieres a hauteur d'homme
        for z in range(cz - 14, cz + 15, 6):
            if _dans_l_aire(x, z, -3) and not (bx0 - 1 <= x <= bx1 + 1 and bz0 - 1 <= z <= bz1 + 1):
                b.setdefault((x, E3 + 1, z), puits.parterre(x, z, 15))
                _lumiere(b, (x, E3 + 3, z))


def _portes_de_l_aire(b):
    """Les deux ouvertures de la ceinture, 3 de large, 4 de haut, droites (un seul z) d'un montant plein a l'autre : l'entree (au bout du
    pont), toujours ouverte, et la sortie (le couloir), fermee par une herse. A suivre l'arrondi de la ceinture, on se faufilait en biais
    entre les barreaux."""
    cx, cz = AIRE_C
    hauteurs = range(E3 + 1, E3 + 5)
    # l'entree : au bout du pont, entre deux montants ; les garde-corps et le pilier de la ceinture sortent du passage (chapeau compris)
    z_entree = PONT_Z1
    for x in range(ENTREE[0], ENTREE[1] + 1):
        for z in (z_entree - 1, z_entree, z_entree + 1):
            for y in range(E3 + 1, E3 + 9):
                if b.get((x, y, z), ("",))[0] in ("donjon:garde_corps", "donjon:colonne_blonde", "donjon:pierre_blonde"):
                    del b[(x, y, z)]
    for x in (ENTREE[0] - 1, ENTREE[1] + 1):
        for y in hauteurs:
            b[(x, y, z_entree)] = S("donjon:pierre_blonde")
    entree = [(x, y, z_entree) for x in range(ENTREE[0], ENTREE[1] + 1) for y in hauteurs]
    # la sortie : a la bouche du couloir, dont les murs et le plafond la ferment
    arc = {x: round(cz - math.sqrt(max(0.0, (AIRE_R - 1) ** 2 - (x - cx) ** 2))) for x in range(SORTIE_X[0] - 1, SORTIE_X[1] + 2)}
    for x, z in arc.items():
        for y in range(E3 + 1, E3 + 8):
            b.pop((x, y, z), None)
    z_sortie = max(arc[x] for x in range(SORTIE_X[0], SORTIE_X[1] + 1))
    sortie = [(x, y, z_sortie) for x in range(SORTIE_X[0], SORTIE_X[1] + 1) for y in hauteurs]
    barreaux = S("iron_bars", north=False, south=False, east=True, west=True, waterlogged=False)
    for p in sortie:
        b[p] = barreaux                                                                  # la sortie est fermee jusqu'a la victoire
    return entree, sortie


def _habiller_l_aire(b, entree, sortie):
    """Les nids de l'Aire : un nid au pied de chaque mat, des tas de brindilles au pied de la ceinture, un petit nid au sommet d'un pilier sur
    trois. Rien a moins de 5 cases du centre d'une herse (on y passe, on s'y bat), ni dans le bassin, ni sur un ancrage."""
    cx, cz = AIRE_C
    portes = [(sum(c[0] for c in h) / len(h), sum(c[2] for c in h) / len(h)) for h in (entree, sortie)]

    def loin_des_portes(x, z):
        return all(max(abs(x - hx), abs(z - hz)) >= 5 for hx, hz in portes)

    for mx, mz in MATS:                                                                 # au pied du mat : huit cases autour, certaines a deux de haut
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            b[(mx + dx, E3 + 1, mz + dz)] = S(NID)
            if h01(mx + dx, 0, mz + dz, 434) < 0.5:
                b[(mx + dx, E3 + 2, mz + dz)] = S(NID)
        for dx, dz in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
            b[(mx + dx, E3 + 1, mz + dz)] = S(NID)
    for k in range(72):                                                                 # au pied de la ceinture : des tas d'un bloc
        a = 2 * math.pi * k / 72
        x, z = round(cx + (AIRE_R - 2.2) * math.cos(a)), round(cz + (AIRE_R - 2.2) * math.sin(a))
        if loin_des_portes(x, z) and h01(x, k, z, 435) < 0.55 and (x, E3 + 1, z) not in b:
            b[(x, E3 + 1, z)] = S(NID)
    piliers = []                                                                        # les piliers que les herses n'ont pas retires
    for k in range(18):
        a = 2 * math.pi * k / 18
        px, pz = round(cx + (AIRE_R - 1) * math.cos(a)), round(cz + (AIRE_R - 1) * math.sin(a))
        if loin_des_portes(px, pz) and b.get((px, E3 + 8, pz), ("",))[0] == "donjon:pierre_blonde":
            piliers.append((px, pz))
    for px, pz in piliers[::3]:                                                         # la couronne : huit blocs autour du chapeau, un dessus
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if (dx, dz) != (0, 0):
                    b[(px + dx, E3 + 8, pz + dz)] = S(NID)
        b[(px, E3 + 9, pz)] = S(NID)


def _coffre_de_la_voile(b):
    """Le Seraphin ne se touche qu'en plongeant : un coffre, a droite de l'entree, tient la paravoile."""
    x, y, z = COFFRE_VOILE
    b[COFFRE_VOILE] = S("chest", facing="east", type="single", waterlogged=False)
    b.pop((x, y + 1, z), None)
    _lumiere(b, (x, y + 2, z))


def _couloir(b, sortie):
    z0, z1 = COULOIR_Z
    z_porte = sortie[0][2]
    for z in range(z0, z_porte + 1):
        for x in range(SORTIE_X[0] - 1, SORTIE_X[1] + 2):
            mur = x in (SORTIE_X[0] - 1, SORTIE_X[1] + 1)
            b[(x, E3, z)] = _dalle(x, z)
            for y in range(E3 + 1, E3 + 5):
                if mur:
                    b[(x, y, z)] = S("donjon:pierre_blonde")
                elif z < z_porte:
                    b.pop((x, y, z), None)                      # les restes de la ceinture dans le couloir (a z_porte, la herse reste)
            b[(x, E3 + 5, z)] = S("donjon:pierre_blonde")
        if z % 4 == 0:
            _lumiere(b, (SORTIE_X[0] + 1, E3 + 3, z))
    souffles_pied._roche(b, SORTIE_X[0] - 1, SORTIE_X[1] + 1, z0, z_porte, E3 - 1, 7, 411)


# ------------------------------------------------------------------------------------------------ le Sanctuaire
def _hauteur_du_bord(x, z, cx, cz):
    """La hauteur (0 a 3) du bord du nid en (x, z). Du cote de l'arrivee (l'est, a 40 degres pres : en face du coffre) il ne monte qu'a 1 bloc :
    on y saute, on entre. Ailleurs il monte vers l'exterieur, a hauteur tiree au hasard (le meme tirage a chaque generation). Il n'atteint 3
    que derriere le coffre (a l'ouest) : la camera de la cinematique de la paravoile part du coffre vers l'est-sud-est, a 69 de haut, et
    ne doit traverser aucun bloc."""
    r = math.hypot(x - cx, z - cz)
    if not 3.5 <= r <= 5.2:
        return 0
    angle = abs(math.degrees(math.atan2(z - cz, x - cx)))
    if angle <= 40:
        return 1
    haut = (2 if r > 4.4 else 1) + (h01(x, 0, z, 432) < 0.4)
    return min(haut, 3 if angle > 100 else 2)


def _nid_du_sanctuaire(b, cx, cz):
    """Une cuvette de brindilles autour d'un lit de laine ; quelques tas isolés autour, jamais du cote de l'arrivee."""
    for x in range(cx - 7, cx + 8):
        for z in range(cz - 7, cz + 8):
            r = math.hypot(x - cx, z - cz)
            if r < 3.5:
                b[(x, E3, z)] = S("white_wool")
                if h01(x, 0, z, 431) < 0.35:
                    b[(x, E3 + 1, z)] = S("white_carpet")
                continue
            for k in range(_hauteur_du_bord(x, z, cx, cz)):
                b[(x, E3 + 1 + k, z)] = S(NID)
            if 5.2 < r <= 6.4 and abs(math.degrees(math.atan2(z - cz, x - cx))) > 50 and h01(x, 1, z, 433) < 0.1:
                b[(x, E3 + 1, z)] = S(NID)


def _sanctuaire(b, puits_blocs):
    x0, x1, z0, z1 = SANCTUAIRE
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            mur = x in (x0, x1) or z in (z0, z1)
            b[(x, E3, z)] = _dalle(x, z)
            b[(x, HAUT_SANCT, z)] = S("donjon:dalle_lumineuse") if x % 6 == 0 and z % 6 == 0 else S("donjon:plafond_lames", axis="x")
            if mur:
                for y in range(E3 + 1, HAUT_SANCT):
                    b[(x, y, z)] = S("donjon:colonne_blonde", axis="y") if (x + z) % 6 == 0 else S("donjon:pierre_blonde")
    souffles_pied._roche(b, x0, x1, z0, z1, E3 - 1, 12, 421)
    for y in range(E3 + 1, E3 + 5):                                                      # la porte du couloir, dans le mur sud
        for x in range(SORTIE_X[0], SORTIE_X[1] + 1):
            b.pop((x, y, z1), None)
    f0, f1 = FENETRE                                                                     # l'immense fenetre : dans le mur est, puis dans la paroi du puits
    for z in range(f0, f1 + 1):
        for y in range(E3 + 1, E3 + 12):
            for x in range(x1 - 1, x1 + 1):
                b.pop((x, y, z), None)
    for x in range(x1 - 1, -19):                                                         # la paroi du puits : on en retire les piliers de la fenetre
        for z in range(f0, f1 + 1):
            for y in range(E3 + 1, E3 + 12):
                puits_blocs.pop((x, y, z), None)
    for x in range(x1 - 1, -21):                                                         # le sol de la fenetre rejoint le Balcon 3 (qui commence a x -21)
        for z in range(f0, f1 + 1):
            b[(x, E3, z)] = _dalle(x, z)
            puits_blocs.pop((x, E3, z), None)
    for z in (f0 - 1, f1 + 1):                                                           # les montants de la fenetre
        for y in range(E3 + 1, E3 + 12):
            b[(x1, y, z)] = S("donjon:colonne_blonde", axis="y")
    for x in range(x1 - 1, x1 + 1):
        for z in range(f0 - 1, f1 + 2):
            b[(x, E3 + 12, z)] = S("donjon:pierre_blonde")                              # le linteau
    cx, cz = NID_CENTRE
    _nid_du_sanctuaire(b, cx, cz)                                                        # le nid : des brindilles, un lit de laine, un coffre
    for k, (dx, dz) in enumerate(((-5, -6), (5, -6), (-5, 6), (5, 6), (0, -8), (0, 8))):    # des toiles aux angles
        b[(cx + dx, E3 + 1 + k % 2, cz + dz)] = S("cobweb")
    b[COFFRE_NID_SALLE] = S("chest", facing="east", type="single", waterlogged=False)
    for x, z in ((x0 + 4, z0 + 4), (x0 + 4, z1 - 4), (cx, z0 + 3), (cx, z1 - 3), (x1 - 6, 0), (cx - 6, 0)):
        _lumiere(b, (x, E3 + 3, z))
        _lumiere(b, (x, E3 + 9, z))
    for x in range(x0 + 3, x1 - 3, 5):                                                   # du lierre au plafond
        for z in (z0 + 1, z1 - 1):
            for k in range(1, 3 + int(h01(x, 1, z, 441) * 6)):
                b.setdefault((x, HAUT_SANCT - k, z), S("donjon:lierre_rideau"))


def _plateforme_11(b):
    """La plateforme du premier envol (le balcon de l'etage 2) : eclairee, pour qu'on la voie de la fenetre."""
    x0, x1, z0, z1 = PLATEFORME_11
    for x, z in ((x0 + 1, z0 + 1), (x1 - 1, z0 + 1), (x0 + 1, z1 - 1), (x1 - 1, z1 - 1)):
        b[(x, puits.ETAGES[2] + 1, z)] = S("donjon:colonne_blonde", axis="y")
        b[(x, puits.ETAGES[2] + 2, z)] = S("sea_lantern")
        _lumiere(b, (x, puits.ETAGES[2] + 3, z))


# ------------------------------------------------------------------------------------------------ l'ensemble
def construire(puits_blocs, infos):
    b = {}
    sf = _galerie(b)
    _aire(b)
    entree, sortie = _portes_de_l_aire(b)
    _habiller_l_aire(b, entree, sortie)
    _coffre_de_la_voile(b)
    _couloir(b, sortie)
    _sanctuaire(b, puits_blocs)
    _plateforme_11(b)
    plateforme = puits.plateforme
    cx, cz = AIRE_C
    nouvelles = {
        "galerie_nid": plateforme("La galerie du Nid", e2.SOL_C, GAL_X0, GAL_X0 + GAL_PLAT - 1, GAL_Z[0], GAL_Z[1], (0.0, 0.0),
                                  (GAL_X0 + 0.5, e2.PIEDS_C, GAL_Z[0] + 1.5, 270), False),
        "aire": plateforme("L'Aire du Séraphin", E3, cx - 4, cx + 4, cz + 12, cz + 15, (0.0, 0.0), (-14.5, PIEDS3, 56.5, 180), False),   # dans l'arene, pas dans la herse d'entree (x -9..-7, z 58..59)
        "sanctuaire": plateforme("Le Sanctuaire du Nid", E3, -52, -26, -12, 12, (0.0, 0.0), PERCHE_NID, False),
    }
    infos["plateformes"] = {**infos["plateformes"], **nouvelles}
    # les ancrages des mats ne sont pas dans la structure : le combat les pose (sinon, du pont de la tour ou de la Citerne, a moins de 30 blocs,
    # on les tirerait sans la cle)
    infos["etage3"] = {
        "porte_nid": {"cases": [(e2.PORTE_NID[0], e2.PORTE_NID[1], e2.PORTE_NID[2]), (e2.PORTE_NID[0], e2.PORTE_NID[1] + 1, e2.PORTE_NID[2])],
                      "pos": e2.PORTE_NID, "zone": (e2.PORTE_NID[0] - 4, e2.PIEDS_C, e2.PORTE_NID[2] - 3, e2.PORTE_NID[0] + 1, e2.PIEDS_C + 2,
                                                    e2.PORTE_NID[2] + 3)},
        "galerie": {"x0": GAL_X0, "colonnes": GAL_COLONNES, "z": GAL_Z, "pont_x": PONT_X, "pont_z": (PONT_Z1, PONT_Z0), "haut": sf},
        "aire": {"centre": AIRE_C, "rayon": AIRE_R, "bassin": BASSIN, "mats": list(MATS), "haut_mat": HAUT_MAT, "entree": entree, "sortie": sortie,
                 "ancres_mats": [(mx, E3 + 1 + HAUT_MAT, mz) for mx, mz in MATS],
                 "perche": PERCHE_SERAPHIN, "apparition": APPARITION_SERAPHIN, "arene": ARENE_SERAPHIN, "coffre_voile": COFFRE_VOILE,
                 # le combat commence bien apres la porte (z cz + 15) et ne s'arrete que parti pour de bon : du fond du bassin au-dessus des
                 # mats, seuil compris. Une seule boite au ras du sol le relancait au grappin, a la nage ou d'un pas en arriere.
                 "declenche": (cx - 11, PIEDS3, cz - 11, cx + 11, PIEDS3 + 4, cz + 11),
                 "zone": (cx - AIRE_R, BASSIN_FOND, cz - AIRE_R, cx + AIRE_R, PIEDS3 + 24, cz + AIRE_R + 1), "squelettes": [],
                 "bassin_eau": [(BASSIN[0], BASSIN_FOND + 1, BASSIN[2]), (BASSIN[1], E3, BASSIN[3])]},
        "couloir": {"z": COULOIR_Z, "x": SORTIE_X},
        "sanctuaire": {"boite": SANCTUAIRE, "fenetre": FENETRE, "coffre": COFFRE_NID_SALLE, "perche": PERCHE_NID,
                       "zone": (SANCTUAIRE[0] + 1, PIEDS3, SANCTUAIRE[2] + 1, SANCTUAIRE[1] - 1, PIEDS3 + 3, SANCTUAIRE[3] - 1),
                       "terrasse": (-21, -12, -4, 4), "bord": (-22, PIEDS3, 0.5)},
        "plateforme_11": {"boite": PLATEFORME_11, "zone": (PLATEFORME_11[0], puits.ETAGES[2] + 1, PLATEFORME_11[2], PLATEFORME_11[1],
                                                           puits.ETAGES[2] + 3, PLATEFORME_11[3])},
    }
    return b
