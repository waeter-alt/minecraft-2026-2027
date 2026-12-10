# [claude-build]
"""
souffles_pied.py - le pied de la Tour des Souffles (version 1) : le Parvis ou l'on arrive, la gorge (au grappin), la poterne et son bassin,
le pertuis noye sous le chemin de ronde (a la cape lestee), la galerie seche et sa grille, les marches du bassin, le couloir fleuri, la
salle des soufflets (fosses, roues a aubes, soufflets, tuyaux, cloche de rappel, porte d'etain, corniche haute, escalier derriere sa
grille) et la mer de nuages. D'apres le dossier de conception (salles 1 a 3) et les images de reference (references.md).
Memes coordonnees que souffles_puits.py : le centre du puits est la case (0, 0), y 20 le chemin de ronde ; x vers la droite des plans,
z vers le bas (le Parvis est tout en bas des plans). construire(puits_blocs, infos) taille les passages dans le Puits, complete `infos`
et rend (pied, nuages). Chaque ancrage est au-dessus de l'arrivee : le grappin tire tout droit et lache a 1,2 bloc.
"""
import math

import souffles_puits as puits
from suspendu_outils import S, h01

SOL = puits.SOL
ARRIVEE = (0.5, SOL + 1, 62.5, 180)
PARVIS = (-14, 14, 50, 66)                                   # x0, x1, z0, z1 ; son bord sur la gorge est droit
GORGE_Z = (41, 49)
POTERNE = (-8, 8, 28, 40)
ANCRE = (0, 24, 37)                                          # pendu sous l'arche : 3,5 au-dessus de l'arrivee, 3,5 en retrait du bord
FOSSE_POTERNE = (-2, 2, 30, 34)                              # eau de y 13 a 19 ; le pertuis en part
PERTUIS = ((-2, 2), (13, 16), (16, 29))
VITESSE_PERTUIS = 8
LEVIER_PONT = (-6, SOL + 1, 38)
PONT_BAISSE = [(x, SOL, z) for x in (-1, 0, 1) for z in range(GORGE_Z[0], GORGE_Z[1] + 1)]
PONT_LEVE = [(x, y, GORGE_Z[0]) for x in (-1, 0, 1) for y in range(28, 37)]
GRILLE_GALERIE = [(x, y, 25) for x in (5, 6, 7) for y in (SOL + 1, SOL + 2, SOL + 3)]
BOUTON_GALERIE = (4, SOL + 2, 19)
# les sorties du bassin, de trois blocs : aux quatre coins, et de part et d'autre de la bouche du pertuis (hors de l'aplomb des balcons)
MARCHES_BASSIN = (*(((11 * sx, 11 * sz), (10 * sx, 12 * sz), (12 * sx, 10 * sz)) for sx in (1, -1) for sz in (1, -1)),
                  *(((5 * sx, 15), (6 * sx, 14), (7 * sx, 14)) for sx in (1, -1)))
SALLE = (-54, -24, -18, 18)                                  # x0, x1, z0, z1, murs compris
PLAFOND = 41
FOSSES = ((-50, -41, -14, -5), (-50, -41, 5, 14))            # eau de y 15 a 20, fond y 14
ROUES = (((-46, 15, -10), "south"), ((-46, 15, 10), "north"))
# quatre soufflets sur des socles, face a la salle, et derriere eux un orgue sur une tablette
SOUFFLETS = tuple(((-52, SOL + 2, z), "east") for z in (-9, -5, 5, 9))
ORGUE = tuple(((-53, SOL + 4, z), "east") for z in (-11, -7, -3, 3, 7, 11))
TUYAUX = (*ORGUE, *(((x, SOL + 1, -16), "south") for x in (-46, -43, -40)), *(((x, SOL + 1, 16), "north") for x in (-46, -43, -40)))
RAPPEL = (-51, SOL + 2, 15)
COFFRES = ((7, SOL + 1, 34), (-49, 15, -13))
NOYES = ((-43, 15, -7), (-43, 15, 7))
CORNICHE_SOUFFLE = {"boite": (-53, SOL + 1, -2, -51, 38, 2), "temoin": (-50, SOL + 2, 3), "temoin_face": "north"}
ESCALIER = (-33, -27, -18, -12)                              # murs compris ; la colonne au milieu, les marches autour
GRILLE_ESCALIER = [(-30, y, -12) for y in (SOL + 1, SOL + 2, SOL + 3)]


def _boite(b, x0, x1, y0, y1, z0, z1, etat):
    """Remplit la boite ; `etat` None la vide."""
    for p in puits.boite_cases(x0, x1, y0, y1, z0, z1):
        if etat is None:
            b.pop(p, None)
        else:
            b[p] = etat


def _roche(b, x0, x1, z0, z1, haut, profondeur, graine):
    """Un dessous de roche qui s'effile, sans rien remplacer de ce qui est deja la (eau, murs)."""
    cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
    rx, rz = (x1 - x0) / 2 + 0.5, (z1 - z0) / 2 + 0.5
    for k in range(profondeur):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                d = max(abs((x - cx) / rx), abs((z - cz) / rz))
                if d <= 1.02 - k * (0.85 / profondeur) + 0.22 * (h01(x, k, z, graine) - 0.5):
                    h = h01(x, haut - k, z, graine + 1)
                    nom = "mossy_cobblestone" if k < 2 else "stone" if h < 0.45 else "tuff" if h < 0.75 else "andesite"
                    b.setdefault((x, haut - k, z), S(nom))
                    if k == profondeur - 1 and h01(x, 3, z, graine) < 0.12:
                        b.setdefault((x, haut - k - 1, z), S("donjon:racines_pendantes"))


def _cerisier(b, x, z, sol=SOL):
    for y in range(sol + 1, sol + 5):
        b[(x, y, z)] = S("cherry_log", axis="y")
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            for dy in range(0, 3):
                if abs(dx) + abs(dz) + dy * 1.5 <= 3.5:
                    b.setdefault((x + dx, sol + 4 + dy, z + dz), puits.feuilles("cherry"))
            if abs(dx) + abs(dz) == 2 and h01(x + dx, 0, z + dz, 83) < 0.6:
                b[(x + dx, sol + 3, z + dz)] = S("donjon:cerisier_grappe")


def _lumiere(b, p):
    if p not in b:
        b[p] = S("light", level=15, waterlogged=False)


# ------------------------------------------------------------------------------------------------ 1. le Parvis
def _dans_le_parvis(x, z):
    x0, x1, z0, z1 = PARVIS
    if not (x0 <= x <= x1 and z0 <= z <= z1):
        return False
    if abs(x) > 10 and z > 62 and (abs(x) - 10) ** 2 + (z - 62) ** 2 > 20:          # les coins arrondis, le bord sur la gorge droit
        return False
    return not (abs(x) > 11 and z < 53 and (abs(x) - 11) ** 2 + (53 - z) ** 2 > 9)


def _escalier_en_ruine(b, cx, cz):
    """Image 3 : un escalier blanc en vis, rompu, son garde-corps de verre, sur un champ de tulipes."""
    for y in range(SOL + 1, SOL + 9):
        b[(cx, y, cz)] = S("quartz_pillar", axis="y")
    anneau = [(1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0), (-1, -1), (0, -1), (1, -1)]
    for k in range(11):
        dx, dz = anneau[k % 8]
        y = SOL + 1 + k // 2
        b[(cx + dx, y, cz + dz)] = S("smooth_quartz_slab", type="bottom" if k % 2 == 0 else "top", waterlogged=False)
        ex, ez = cx + 2 * dx, cz + 2 * dz
        if k > 3:
            b[(ex, y, ez)] = S("smooth_quartz_slab", type="top", waterlogged=False)
            b[(ex, y + 1, ez)] = S("donjon:garde_corps", north=dz == 0, south=dz == 0, east=dx == 0, west=dx == 0, waterlogged=False)


def _parvis(b):
    x0, x1, z0, z1 = PARVIS
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not _dans_le_parvis(x, z):
                continue
            allee = abs(x) <= 1 or (z <= z0 + 1 and abs(x) <= 4)
            b[(x, SOL, z)] = (S("smooth_quartz") if (x + z) % 5 else S("donjon:pierre_blonde")) if allee else S("grass_block", snowy=False)
    _roche(b, x0, x1, z0, z1, SOL - 1, 11, 101)
    _escalier_en_ruine(b, 9, 58)
    for x, z, h in ((-4, 52, 4), (4, 52, 2), (-4, 56, 2), (4, 56, 5), (-4, 60, 5), (4, 60, 3), (-8, 51, 3)):      # les colonnes rompues
        for y in range(SOL + 1, SOL + 1 + h):
            b[(x, y, z)] = S("donjon:colonne_blonde", axis="y")
        if h >= 4:
            b[(x, SOL + 1 + h, z)] = S("quartz_slab", type="bottom", waterlogged=False)
    for x, z in ((-9, 61), (-11, 54), (11, 63)):
        _cerisier(b, x, z)
    for x in range(x0, x1 + 1):                                                      # les fleurs, hors de l'allee et de l'arrivee
        for z in range(z0 + 1, z1 + 1):
            if (abs(x) >= 2 and b.get((x, SOL, z), ("",))[0] == "minecraft:grass_block" and (x, SOL + 1, z) not in b
                    and h01(x, 0, z, 85) < 0.42):
                b[(x, SOL + 1, z)] = S("donjon:parterre_rose_bleu") if x > 0 else puits.parterre(x, z, 3)
    # la Couronne, 80 blocs plus haut, cache le ciel a tout le Parvis ; Luca le veut « comme s'il n'y avait pas d'ombre » : une lumiere
    # invisible pleine dans chaque case ou l'on marche, au ras du sol ou juste au-dessus d'une fleur ; le point d'arrivee reste de l'air
    arrivee = (math.floor(ARRIVEE[0]), math.floor(ARRIVEE[2]))
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if _dans_le_parvis(x, z) and (x, z) != arrivee:
                libre = next((y for y in (SOL + 1, SOL + 2) if (x, y, z) not in b), None)
                if libre is not None:
                    _lumiere(b, (x, libre, z))


# ------------------------------------------------------------------------------------------------ 2. la gorge, la poterne, le pertuis
def _poterne(b):
    x0, x1, z0, z1 = POTERNE
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            mur = x in (x0, x1) or z in (z0, z1)
            b[(x, SOL, z)] = S("donjon:pierre_blonde") if (x + z) % 4 else S("smooth_quartz")
            b[(x, SOL + 9, z)] = S("donjon:pierre_blonde")
            if mur:
                coin = x in (x0, x1) and z in (z0, z1, (z0 + z1) // 2)
                for y in range(SOL + 1, SOL + 9):
                    b[(x, y, z)] = S("donjon:colonne_blonde", axis="y") if coin else S("donjon:pierre_blonde")
                if (x + z) % 2 == 0:
                    b[(x, SOL + 10, z)] = S("quartz_slab", type="bottom", waterlogged=False)
    for x in (x0, x1):                                                               # des fenetres sur le ciel
        for z in (31, 32):
            for y in (SOL + 3, SOL + 4):
                b[(x, y, z)] = S("donjon:garde_corps", north=True, south=True, east=False, west=False, waterlogged=False)
    _boite(b, -3, 3, SOL + 1, SOL + 6, z1, z1, None)                                 # l'arche sur la gorge, profonde
    for x in (-3, 3):
        b[(x, SOL + 6, z1)] = S("donjon:pierre_blonde")
    _boite(b, -3, 3, SOL + 7, SOL + 7, 36, 40, S("donjon:pierre_blonde"))
    b[ANCRE] = S("donjon:ancrage")
    for k in (1, 2):
        b[(ANCRE[0], ANCRE[1] + k, ANCRE[2])] = S("chain", axis="y", waterlogged=False)
    for p in PONT_LEVE:                                                              # le pont-levis, releve contre la facade
        b[p] = S("spruce_planks")
    _boite(b, 5, 7, SOL + 1, SOL + 3, z0, z0, None)                                  # la porte de la galerie seche
    # le bassin et sa marche de sortie
    fx0, fx1, fz0, fz1 = FOSSE_POTERNE
    _boite(b, fx0 - 1, fx1 + 1, 12, SOL - 1, fz0, fz1 + 1, S("donjon:carreaux_bassin"))
    _boite(b, fx0 - 1, fx1 + 1, 18, SOL - 1, fz0 - 1, fz0 - 1, S("donjon:carreaux_bassin"))     # au-dessus de la bouche du pertuis
    _boite(b, fx0, fx1, 13, SOL - 1, fz0, fz1, S("water", level=0))
    _boite(b, fx0, fx1, SOL, SOL, fz0, fz1, None)
    for x, z in ((0, 32), (-2, 34), (2, 30)):
        b[(x, 12, z)] = S("sea_lantern")
    b[(fx1, SOL - 1, fz1)] = S("donjon:pierre_blonde")
    b[LEVIER_PONT] = S("donjon:levier_girouette", face="floor", facing="north", powered=False)
    b[COFFRES[0]] = S("chest", facing="west", type="single", waterlogged=False)
    for x, z in ((-6, 30), (6, 30), (-6, 36), (6, 37), (0, 38)):                      # des dalles lumineuses au plafond
        b[(x, SOL + 9, z)] = S("donjon:dalle_lumineuse")
    for x, z in ((-5, 31), (5, 31), (-5, 37), (5, 37), (0, 35), (0, 32)):
        _lumiere(b, (x, SOL + 5, z))
    for x, z in ((-7, 29), (-7, 33), (-3, 29), (3, 29), (-7, 39)):
        b.setdefault((x, SOL + 1, z), S("donjon:parterre_flamboyant"))
    for x in (-7, 7):
        for z in range(z0 + 1, z1):
            if h01(x, 0, z, 111) < 0.45:
                b.setdefault((x, SOL + 8, z), S("donjon:cerisier_grappe") if h01(x, 1, z, 112) < 0.6 else S("donjon:lierre_rideau"))
    _roche(b, x0, x1, z0, z1, SOL - 1, 14, 107)


def _pertuis(b, puits_blocs):
    (x0, x1), (y0, y1), (z0, z1) = PERTUIS
    for x in range(x0 - 1, x1 + 2):
        for y in range(y0 - 1, y1 + 2):
            for z in range(z0, z1 + 1):
                p = (x, y, z)
                puits_blocs.pop(p, None)
                if x0 <= x <= x1 and y0 <= y <= y1:
                    b[p] = S("donjon:courant_pertuis", facing="south", vitesse=VITESSE_PERTUIS, waterlogged=True)
                else:
                    b[p] = S("sea_lantern") if (y == y0 - 1 and x == 0 and z % 4 == 1) or (abs(x) == 3 and y == y0 + 1 and z % 4 == 3) \
                        else S("donjon:carreaux_bassin")


def _galerie_seche(b, puits_blocs):
    """De la poterne au chemin de ronde, au sec, derriere une grille qui ne s'ouvre que du cote du Puits."""
    for p in puits.boite_cases(5, 7, SOL + 1, SOL + 3, 19, 28):
        puits_blocs.pop(p, None)
        b.pop(p, None)
    for z in range(20, 28):
        for x in range(5, 8):
            puits_blocs.pop((x, SOL, z), None)
            b[(x, SOL, z)] = S("donjon:pierre_blonde") if z % 3 else S("smooth_quartz")
    for z in range(21, 28):                                                          # des la paroi du Puits : aucun jour sur le vide
        for x in range(4, 9):
            puits_blocs.pop((x, SOL + 4, z), None)
            b[(x, SOL + 4, z)] = S("donjon:pierre_blonde")
            if x in (4, 8):
                for y in range(SOL, SOL + 4):
                    puits_blocs.pop((x, y, z), None)
                    b[(x, y, z)] = S("donjon:pierre_blonde")
    for p in GRILLE_GALERIE:
        b[p] = S("iron_bars", east=True, west=True, north=False, south=False, waterlogged=False)
    for p in ((6, SOL + 3, 22), (6, SOL + 3, 27)):
        _lumiere(b, p)
    x, y, z = BOUTON_GALERIE
    puits_blocs.pop(BOUTON_GALERIE, None)
    b[(x, y - 1, z)] = S("donjon:pierre_blonde")                                       # un socle plein : sur plus etroit, la cloche tombe
    puits_blocs.pop((x, y - 1, z), None)
    b[BOUTON_GALERIE] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=False)
    _roche(b, 3, 9, 22, 27, SOL - 1, 6, 109)


def _marches_du_bassin(b, puits_blocs):
    """Des marches a fleur d'eau pour sortir du bassin (le chemin de ronde est trop haut sans elles), sur des pilotis pour qu'on ne coule
    pas dessous ; la margelle s'interrompt devant elles."""
    for x, z in (case for groupe in MARCHES_BASSIN for case in groupe):
        for y in range(puits.EAU_BAS, SOL):
            puits_blocs.pop((x, y, z), None)
            b[(x, y, z)] = S("donjon:pierre_blonde") if y == SOL - 1 else S("donjon:colonne_blonde", axis="y")
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                q = (x + dx, SOL + 1, z + dz)
                if puits_blocs.get(q, ("",))[0] == "donjon:margelle_blanche":
                    del puits_blocs[q]


# ------------------------------------------------------------------------------------------------ 3. la salle des soufflets
def _couloir(b, puits_blocs):
    for p in puits.boite_cases(-24, -19, SOL + 1, SOL + 3, -2, 2):
        puits_blocs.pop(p, None)
    for x in range(-24, -18):
        for z in range(-2, 3):
            puits_blocs.pop((x, SOL, z), None)
            b[(x, SOL, z)] = S("smooth_quartz") if z == 0 else S("moss_block")
    for x in range(-23, -20):
        for z in range(-3, 4):
            puits_blocs.pop((x, SOL + 4, z), None)
            b[(x, SOL + 4, z)] = S("donjon:dalle_lumineuse") if z == 0 else S("donjon:enduit_ciel")
            if abs(z) == 3:
                for y in range(SOL, SOL + 4):
                    puits_blocs.pop((x, y, z), None)
                    b[(x, y, z)] = S("donjon:enduit_ciel")
    for x in (-23, -22, -20):
        for z in (-2, 2):
            b[(x, SOL + 1, z)] = S("donjon:parterre_pastel")
    _roche(b, -25, -22, -3, 3, SOL - 1, 5, 113)


def _salle(b):
    x0, x1, z0, z1 = SALLE
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            b[(x, SOL, z)] = S("moss_block") if h01(x // 2, 0, z // 2, 121) < 0.45 else S("smooth_quartz")
            b[(x, PLAFOND, z)] = S("donjon:dalle_lumineuse") if x % 4 == 0 and z % 4 == 0 else S("white_concrete")
            if x in (x0, x1) or z in (z0, z1):
                pilier = (x % 6 == 0) if z in (z0, z1) else (z % 6 == 0)
                for y in range(SOL + 1, PLAFOND):
                    if pilier:
                        b[(x, y, z)] = S("quartz_pillar", axis="y")
                    else:
                        b[(x, y, z)] = S("moss_block") if h01(x, y // 3, z + 7, 123) < 0.16 else S("white_concrete")
    _boite(b, x1, x1, SOL + 1, SOL + 3, -2, 2, None)                                 # l'entree, depuis le couloir
    # la porte d'etain, fermee : les salles suivantes sont derriere
    b[(x1, SOL + 1, 11)] = S("iron_door", facing="west", half="lower", hinge="left", open=False, powered=False)
    b[(x1, SOL + 2, 11)] = S("iron_door", facing="west", half="upper", hinge="left", open=False, powered=False)
    for y in (SOL + 1, SOL + 2, SOL + 3):
        for z in (10, 12):
            b[(x1, y, z)] = S("waxed_copper_block")
    b[(x1, SOL + 3, 11)] = S("waxed_chiseled_copper")
    # le lierre le long des murs, deux piliers envahis
    for x in range(x0 + 1, x1):
        for z in range(z0 + 1, z1):
            if min(x - x0, x1 - x, z - z0, z1 - z) == 1 and h01(x, 0, z, 125) < 0.3:
                for k in range(1, 3 + int(h01(x, 1, z, 126) * 9)):
                    b[(x, PLAFOND - k, z)] = S("donjon:lierre_rideau")
    for pz in (-9, 9):
        for y in range(SOL + 1, PLAFOND):
            b[(-37, y, pz)] = S("quartz_pillar", axis="y")
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for y in range(SOL + 4, PLAFOND):
                if h01(-37 + dx, y // 4, pz + dz, 127) < 0.4:
                    b[(-37 + dx, y, pz + dz)] = S("donjon:lierre_rideau")
    for fx0, fx1, fz0, fz1 in FOSSES:
        _boite(b, fx0 - 1, fx1 + 1, 14, SOL - 1, fz0 - 1, fz1 + 1, S("donjon:carreaux_bassin"))
        _boite(b, fx0, fx1, 15, SOL, fz0, fz1, S("water", level=0))
        for x in (fx0 + 1, fx1 - 1):
            for z in (fz0 + 1, fz1 - 1):
                b[(x, 14, z)] = S("sea_lantern")
    for pos, face in ROUES:
        b[pos] = S("donjon:roue_aubes", facing=face, lancee=False, fixee=False, phase=0, elan=0, waterlogged=True)
    for (x, y, z), face in SOUFFLETS:
        b[(x, y - 1, z)] = S("donjon:pierre_blonde")
        b[(x, y, z)] = S("donjon:soufflet", facing=face, pompe=False)
    for z in (*range(-12, -2), *range(3, 13)):                                       # la tablette de l'orgue, ouverte au milieu
        b[(x0 + 1, SOL + 3, z)] = S("quartz_slab", type="top", waterlogged=False)
    for pos, face in TUYAUX:
        b[pos] = S("donjon:tuyau_orgue", facing=face, sonne=False)
    x, y, z = RAPPEL
    b[(x, y - 1, z)] = S("donjon:pierre_blonde")
    b[RAPPEL] = S("donjon:bouton_carillon", face="floor", facing="north", powered=False, rappel=True)
    b[COFFRES[1]] = S("chest", facing="east", type="single", waterlogged=True)
    # la corniche haute et sa manche a air : on y reviendra avec la paravoile
    _boite(b, -53, -51, 32, 32, 4, 8, S("smooth_quartz"))
    for z in (4, 8):
        b[(-51, 33, z)] = S("donjon:garde_corps", north=False, south=False, east=False, west=False, waterlogged=False)
    tx, ty, tz = CORNICHE_SOUFFLE["temoin"]
    b[(tx, ty - 1, tz)] = S("donjon:colonne_blonde", axis="y")
    b[CORNICHE_SOUFFLE["temoin"]] = S("donjon:manche_a_air", facing=CORNICHE_SOUFFLE["temoin_face"], force=0)
    _escalier(b)
    cx0, cy0, cz0, cx1, cy1, cz1 = CORNICHE_SOUFFLE["boite"]                        # la colonne du courant reste libre
    for p in puits.boite_cases(cx0, cx1, cy0, cy1, cz0, cz1):
        b.pop(p, None)
    for x in range(x0 + 4, x1, 6):                                                   # des lumieres a hauteur d'homme (le plafond est loin)
        for z in (-14, -7, 0, 7, 14):
            for y in (SOL + 4, SOL + 13):                                            # et a hauteur de la corniche haute
                _lumiere(b, (x, y, z))
    for x in range(x0 + 2, x1, 6):                                                   # des fleurs au pied des murs
        for z in (z0 + 1, z1 - 1):
            b.setdefault((x, SOL + 1, z), S("donjon:parterre_mauve"))
    _roche(b, x0, x1, z0, z1, SOL - 1, 15, 129)


def tour_de_l_escalier():
    """Les 16 cases d'un tour de la cage, dans l'ordre ou l'escalier les monte (la premiere est au pied de la porte)."""
    x0, x1, z0, z1 = ESCALIER
    cx = (x0 + x1) // 2
    return ([(x, z1 - 1) for x in range(cx, x0, -1)] + [(x0 + 1, z) for z in range(z1 - 2, z0 + 1, -1)]
            + [(x, z0 + 1) for x in range(x0 + 1, x1)] + [(x1 - 1, z) for z in range(z0 + 2, z1)]
            + [(x, z1 - 1) for x in range(x1 - 2, cx, -1)])


def _escalier(b):
    """L'escalier blanc de l'image 3 dans sa cage : 32 demi-marches autour d'une colonne, un palier et une grille fermee en haut."""
    x0, x1, z0, z1 = ESCALIER
    cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(SOL + 1, PLAFOND):
                if x in (x0, x1) or z in (z0, z1):
                    b[(x, y, z)] = S("quartz_block")
                elif abs(x - cx) <= 1 and abs(z - cz) <= 1:
                    b[(x, y, z)] = S("quartz_pillar", axis="y")
                elif y == PLAFOND - 1:
                    b[(x, y, z)] = S("quartz_block")
                else:
                    b.pop((x, y, z), None)
    tour = tour_de_l_escalier()
    for i in range(32):
        x, z = tour[i % len(tour)]
        haut = SOL + 1 + (i + 1) / 2
        y = math.ceil(haut) - 1
        b[(x, y, z)] = S("smooth_quartz_slab", type="bottom" if haut != int(haut) else "top", waterlogged=False)
    for i in (32, 33, 34):                                                           # le palier
        x, z = tour[i % len(tour)]
        b[(x, SOL + 16, z)] = S("smooth_quartz_slab", type="top", waterlogged=False)
    for x in (cx - 1, cx, cx + 1):
        for y in (SOL + 17, SOL + 18, SOL + 19):
            b[(x, y, z1)] = S("iron_bars", east=True, west=True, north=False, south=False, waterlogged=False)
    for y in range(SOL + 4, PLAFOND - 2, 5):
        for x, z in ((x0 + 1, z0 + 1), (x1 - 1, z1 - 1)):
            _lumiere(b, (x, y, z))
    for p in GRILLE_ESCALIER:
        b[p] = S("iron_bars", east=True, west=True, north=False, south=False, waterlogged=False)
    _habiller_la_cage(b)


def _habiller_la_cage(b):
    """Sur la salle : des colonnes aux angles, des bandeaux dores, des fenetres, une arche eclairee sur la porte, du lierre et des fleurs."""
    x0, x1, z0, z1 = ESCALIER
    cx = (x0 + x1) // 2
    verre = S("donjon:garde_corps", north=False, south=False, east=False, west=False, waterlogged=False)
    faces = [(x, z1) for x in range(x0 + 1, x1)] + [(x, z) for x in (x0, x1) for z in range(z0 + 1, z1)]
    for x, z in faces:
        for y in (SOL + 7, SOL + 13, PLAFOND - 1):
            b[(x, y, z)] = S("donjon:pierre_blonde")
    for y in (SOL + 9, SOL + 10, SOL + 15, SOL + 16):                                # les fenetres : face a la salle, sous la grille haute
        for x in (cx - 1, cx + 1):
            b[(x, y, z1)] = verre
    for y in (SOL + 4, SOL + 5, SOL + 9, SOL + 10, SOL + 15, SOL + 16):              # et sur les cotes
        for x in (x0, x1):
            for z in (z0 + 2, z0 + 4):
                b[(x, y, z)] = verre
    for x in (x0, x1):
        for y in range(SOL + 1, PLAFOND):
            b[(x, y, z1)] = S("donjon:colonne_blonde", axis="y")
    for y in (SOL + 1, SOL + 2, SOL + 3):                                            # les jambages, l'arche et ses deux lumieres
        for x in (cx - 1, cx + 1):
            b[(x, y, z1)] = S("donjon:pierre_blonde")
    b[(cx - 1, SOL + 4, z1)] = S("donjon:arc_blond", facing="south", cote="droite")
    b[(cx + 1, SOL + 4, z1)] = S("donjon:arc_blond", facing="south", cote="gauche")
    b[(cx, SOL + 4, z1)] = S("donjon:pierre_blonde")
    for x in (cx - 2, cx + 2):
        b[(x, SOL + 3, z1)] = S("donjon:dalle_lumineuse")
        b[(x, SOL + 1, z1 + 1)] = S("donjon:parterre_pastel")
    for x, bas in ((x0, SOL + 12), (x0 + 1, SOL + 15), (x1 - 1, SOL + 16), (x1, SOL + 13)):    # le lierre qui pend du haut
        for y in range(bas, PLAFOND - 1):
            b[(x, y, z1 + 1)] = S("donjon:lierre_rideau")


def _facades(b):
    """La salle vue de dehors : une peau de pierre blonde a pilastres et ses creneaux (nue, c'etait un cube gris a cote de la Tour)."""
    x0, x1, z0, z1 = SALLE
    peau = [(x0 - 1, z) for z in range(z0 - 1, z1 + 2)] + [(x1 + 1, z) for z in range(z0 - 1, z1 + 2)]
    peau += [(x, z) for x in range(x0, x1 + 1) for z in (z0 - 1, z1 + 1)]
    for x, z in peau:
        couloir = x == x1 + 1 and abs(z) <= 3
        pilastre = (x % 6 == 0) if z in (z0 - 1, z1 + 1) else (z % 6 == 0)
        for y in range(SOL + 5 if couloir else SOL, PLAFOND + 1):
            b[(x, y, z)] = S("donjon:colonne_blonde", axis="y") if pilastre and y > SOL else S("donjon:pierre_blonde")
        if (x + z) % 2 == 0:
            b[(x, PLAFOND + 1, z)] = S("quartz_slab", type="bottom", waterlogged=False)
    _fenetres_aveugles(b)
    _saillies(b)
    _jardin_du_toit(b)


def _fenetres_aveugles(b):
    """Entre les pilastres, de hautes fenetres couleur de ciel (rien ne traverse : la salle reste close)."""
    x0, x1, z0, z1 = SALLE
    vues = [lambda u, y, z=z: (u, y, z) for z in (z0 - 1, z1 + 1)]
    travees = [(vue, c) for vue in vues for c in range(x0 + 3, x1, 6)]
    travees += [(lambda u, y: (x0 - 1, y, u), c) for c in range(-15, 16, 6)]
    travees += [(lambda u, y: (x1 + 1, y, u), c) for c in (-15, -9, 9, 15)]          # du cote du Puits, hors du couloir
    for vue, c in travees:
        for u in (c - 1, c, c + 1):
            b[vue(u, SOL + 4)] = S("donjon:margelle_blanche", type="double", waterlogged=False)
            for y in range(SOL + 5, SOL + 16):
                b[vue(u, y)] = S("donjon:enduit_ciel")
        b[vue(c, SOL + 16)] = S("donjon:enduit_ciel")


def _saillies(b):
    """Les pilastres avancent d'un bloc, une corniche court au sommet, le lierre en tombe."""
    x0, x1, z0, z1 = SALLE
    tour = [(x0 - 2, z) for z in range(z0 - 2, z1 + 3)] + [(x, z) for x in range(x0 - 1, x1 + 1) for z in (z0 - 2, z1 + 2)]
    for x, z in tour:
        pilastre = (x % 6 == 0) if z in (z0 - 2, z1 + 2) else (z % 6 == 0)
        if pilastre:
            for y in range(SOL - 1, PLAFOND - 1):
                b[(x, y, z)] = S("donjon:colonne_blonde", axis="y")
        elif h01(x, 0, z, 141) < 0.3:
            for k in range(2 + int(h01(x, 1, z, 142) * 7)):
                b[(x, PLAFOND - 2 - k, z)] = S("donjon:lierre_rideau")
        b[(x, PLAFOND - 1, z)] = S("quartz_slab", type="top", waterlogged=False)


def _jardin_du_toit(b):
    """Sur le toit : l'herbe, les fleurs, des cerisiers et un kiosque au coeur bleu, comme sur les iles des images."""
    x0, x1, z0, z1 = SALLE
    kx, kz, toit = (x0 + x1) // 2, 0, PLAFOND + 1
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if abs(x - kx) <= 3 and abs(z - kz) <= 3:
                b[(x, toit, z)] = S("smooth_quartz")
                continue
            b[(x, toit, z)] = S("grass_block", snowy=False)
            if h01(x, 2, z, 143) < 0.3:
                b[(x, toit + 1, z)] = puits.parterre(x, z, 7)
    for x, z in ((x0 + 6, -10), (x0 + 7, 10), (x1 - 6, -9), (x1 - 8, 11)):
        b.pop((x, toit + 1, z), None)
        _cerisier(b, x, z, toit)
    for dx in (-3, 3):
        for dz in (-3, 3):
            for y in range(toit + 1, toit + 5):
                b[(kx + dx, y, kz + dz)] = S("donjon:colonne_blonde", axis="y")
    for etage, rayon in enumerate((3, 2, 1)):
        for dx in range(-rayon, rayon + 1):
            for dz in range(-rayon, rayon + 1):
                if etage or max(abs(dx), abs(dz)) == rayon:
                    b[(kx + dx, toit + 5 + etage, kz + dz)] = S("donjon:pierre_blonde")
    b[(kx, toit + 8, kz)] = S("donjon:coeur_bleu")
    b[(kx, toit + 1, kz)] = S("donjon:dalle_lumineuse")


# ------------------------------------------------------------------------------------------------ la mer de nuages
def _nuages(blocs, interdits):
    """Autour des iles, plus basse que le bassin."""
    for k in range(40):
        a = 2 * math.pi * k / 40 + h01(k, 0, 0, 91)
        d = 36 + 30 * h01(k, 1, 0, 92)
        cx, cz, cy = d * math.cos(a), d * math.sin(a), -12 + 12 * h01(k, 2, 0, 93)
        rx, ry = 4 + 6 * h01(k, 3, 0, 94), 1.4 + 1.4 * h01(k, 4, 0, 95)
        for x in range(max(-63, int(cx - rx) - 1), min(79, int(cx + rx) + 2)):
            for z in range(max(-63, int(cz - rx) - 1), min(79, int(cz + rx) + 2)):
                for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
                    e = ((x - cx) / rx) ** 2 + ((z - cz) / rx) ** 2 + ((y - cy) / ry) ** 2
                    if e + 0.3 * (h01(x, y, z, 96) - 0.5) < 1 and (x, y, z) not in interdits and puits.r_de(x, z) > 27:
                        blocs[(x, y, z)] = S("donjon:nuage")


def construire(puits_blocs, infos):
    b = {}
    _parvis(b)
    _poterne(b)
    _pertuis(b, puits_blocs)
    _galerie_seche(b, puits_blocs)
    _marches_du_bassin(b, puits_blocs)
    _couloir(b, puits_blocs)
    _salle(b)
    _facades(b)
    for p in b:                                                  # ce que le pied de la Tour pose remplace ce que le Puits avait la
        puits_blocs.pop(p, None)
    _lumiere(puits_blocs, (0, SOL + 4, 18))                      # le chemin de ronde ou l'on arrive de la galerie et du bassin
    nuages = {}
    _nuages(nuages, set(b) | set(puits_blocs))
    plateforme = puits.plateforme
    infos["plateformes"] = {
        # le chemin de ronde d'abord : un perchoir plus precis (jetee, quai) pris ensuite l'emporte
        "parvis": plateforme("Le Parvis", SOL, *PARVIS, (0.5, 50.5), ARRIVEE, False),
        "puits": plateforme("Le fond du Puits", SOL, -18, 18, -18, 18, (0.5, 17.0), (0.5, SOL + 1, 17.5, 180), False),
        "poterne": plateforme("La poterne", SOL, -7, 7, 35, 39, (0.5, 40.0), (4.5, SOL + 1, 37.5, 180), False),
        "soufflets": plateforme("La salle des soufflets", SOL, -40, -25, -3, 3, (-26.0, 0.5), (-28.5, SOL + 1, 0.5, 90), False),
        **infos["plateformes"],
    }
    infos.update(
        arrivee=ARRIVEE, ancre=ANCRE, pertuis=puits.boite_cases(*PERTUIS[0], *PERTUIS[1], *PERTUIS[2]),
        pont={"levier": LEVIER_PONT, "leve": PONT_LEVE, "baisse": PONT_BAISSE},
        porte={"bouton": BOUTON_GALERIE, "cases": GRILLE_GALERIE},
        marches=[[(x, SOL - 1, z) for x, z in groupe] for groupe in MARCHES_BASSIN],
        roues=[{"pos": p, "facing": f} for p, f in ROUES], soufflets=[{"pos": p, "facing": f} for p, f in SOUFFLETS],
        tuyaux=[{"pos": p, "facing": f} for p, f in TUYAUX], grille=GRILLE_ESCALIER, corniche_souffle=CORNICHE_SOUFFLE,
        rappel=RAPPEL, noyes=list(NOYES), coffres=list(COFFRES),
        zones={"puits": (-17, 19, -17, 17, 30, 20), "soufflets": (-53, 21, -17, -25, 30, 17)},
    )
    return b, nuages
