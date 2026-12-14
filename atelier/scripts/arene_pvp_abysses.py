# [claude-build]
"""Les Abysses reconstruites pour le mode arene (chantier arenes-gameplay, conception 4.7) : se battre en 3D sous l'eau.

Base : l'export valide atelier/exports/abysses.nbt (la reconstruction part toujours de l'export, conception 7.1 ;
abysses.py n'est pas relance : il ecrirait par-dessus cet export).
Ce que le script change :
  - les 9 blocs de commande du Coeur sont retires (sa mecanique est en Java, AbyssesGimmick) ; le Coeur reste allume ;
  - le portail nord, ouvert sur le vide autour de la dimension, est ferme par une herse (barreaux de fer) ;
  - 4 cloches d'air fermees AU-DESSUS du dome, une par point cardinal : seules places seches de l'arene, zones sures
    avec leur guichet ; on en sort par une trappe dans le plancher, un puits vitre qui traverse le dome et debouche
    dans au moins 3 blocs d'eau (type « chute ») ;
  - 2 nouveaux courants (en Java : AbyssesGimmick les pousse) qui traversent la fosse, l'un vers l'est a Y92, l'autre
    vers le nord a Y89 : tube degage (algues retirees), anneaux de prismarine a lanternes de mer pour les lire de loin ;
  - ancrages du grappin sous le dome et sur les tours, choisis pour qu'un ancrage soit visible a 25 blocs de partout ;
  - socles dans les poches d'air (palais, salle d'entree, cloches noyees) : on plonge pour s'armer ;
  - objectif « coeur » : au fond de la fosse, puis dans les palais.

Sorties (rien n'est lu ni ecrit dans une save locale) :
  atelier/exports/abysses_pvp.nbt, atelier/exports/abysses_pvp_positions.json, mod/tools/captures-arenes/abysses.txt
Puis : arene_pvp_json.py abysses (fusion dans le JSON d'arene du mod, copie du .nbt).

Usage : arene_pvp_abysses.py [--verifier]   (--verifier : relit abysses_pvp.nbt et refait seulement les controles)
Sortie 0 si toutes les verifications passent.
"""
import json
import math
import subprocess
import sys
import tempfile
from collections import deque
from pathlib import Path

from arene_pvp_commun import (ANCRAGE, BLOCS_COMMANDE, CAPTURES, DEHORS, EXPORTS, Origine, Structure, balcon, dans_boite,
                              ecrire_positions, est_passable, est_support, habiller_zone, palette_balcon, parcours, pose_dedans,
                              retirer_blocs_commande, theme_zone,
                              zone_json)

ICI = Path(__file__).resolve().parent
BASE = EXPORTS / "abysses.nbt"
SORTIE = EXPORTS / "abysses_pvp.nbt"
O = Origine(-52, 68, -52)

EAU = "minecraft:water"
EAUX = {EAU, "minecraft:kelp", "minecraft:kelp_plant", "minecraft:seagrass", "minecraft:tall_seagrass", "minecraft:sea_pickle",
        "minecraft:bubble_column", "minecraft:light"}
PLANTES_EAU = {"minecraft:kelp", "minecraft:kelp_plant", "minecraft:seagrass", "minecraft:tall_seagrass", "minecraft:sea_pickle"}
VITRE = "minecraft:light_blue_stained_glass"
SOL_ARENE = 86

# Cloches au-dessus du dome : seuil (case de la trappe, cote centre) en coordonnees monde, et plancher commun
PLANCHER_Y = 116
CLOCHES = {"est": (36, 0), "sud": (0, 36), "ouest": (-36, 0), "nord": (5, -36)}   # nord decale : ligne de lumiere du dome en x=0
PALETTE = palette_balcon(sol="minecraft:dark_prismarine", mur="minecraft:prismarine_bricks", toit="minecraft:dark_prismarine",
                         vitre=VITRE, comptoir="minecraft:polished_deepslate", lumiere="minecraft:soul_lantern")

# Habillage (arene_pvp_commun.habiller_zone) : cloche de plongee, montants et plafond de lanternes aquatiques (la cloche
# se voit de loin sur le dome), comptoir de prismarine, conduit (pas de cornichon de mer : la verification des fuites
# le compte comme de l'eau), balise sur socle de diamant
THEME = theme_zone(lumiere="minecraft:sea_lantern", montant="minecraft:sea_lantern", comptoir="minecraft:prismarine",
                   comptoir_dalle="minecraft:prismarine_slab", bois="mangrove", socle_balise="minecraft:diamond_block",
                   deco=("minecraft:conduit", {"waterlogged": "false"}))

# Courants (monde) : de, a (axe du tube), vitesse visee en blocs par tick, rayon de capture (couvre l'interieur des
# anneaux 5 x 5 : coins a 2,12 de l'axe) ; tube degage de 3 x 3 cases
COURANTS = [
    {"id": "courant_est", "de": [-42, 92, 9], "a": [38, 92, 9], "vitesse": 1.5, "rayon": 2.5},
    {"id": "courant_nord", "de": [1, 89, 34], "a": [1, 89, -42], "vitesse": 1.5, "rayon": 2.5},
]
PAS_ANNEAU = 8

COEUR = [0, 78, 0]
MAELSTROM = [0, 96, 0]
RAYON_MAELSTROM = 50   # toute l'arene : sert a doser l'aspiration (closeness), plus a la couper

# Socles : (poche d'air reperee par une case monde dedans, type)
SOCLES = [
    ((0, 92, -40), "bonus_gros"),        # salle d'entree (le trou du plancher y mene)
    ((-28, 93, -13), "cristal_gros"),    # palais nord-ouest
    ((26, 93, -13), "bonus_petit"),      # palais nord-est
    ((-26, 93, 18), "bonus_petit"),      # palais sud-ouest
    ((14, 93, 26), "cristal_gros"),      # palais sud-est
    ((36, 92, 0), "cristal_petit"),      # cloche noyee est
    ((-37, 93, -2), "cristal_petit"),    # cloche noyee ouest
    ((8, 93, 37), "cristal_petit"),      # cloche noyee sud
]
# Places de l'objectif Coeur apres le fond de la fosse : les palais (poches d'air)
PALAIS = [(-28, 93, -13), (26, 93, -13), (-26, 93, 18), (14, 93, 26)]


def loc(p):
    return O.local(p)


def mon(p):
    return O.monde(p)


# ---------------------------------------------------------------------------------------------------------------
# Construction

def fermer_portail(s):
    """Le portail nord donne sur le vide autour de la dimension : une herse de barreaux dans l'arc (couche z = -52)."""
    n = 0
    for x in range(-12, 12):
        for y in range(86, 108):
            p = loc((x, y, -52))
            if s.dedans(p) and s.nom(p) == "minecraft:air":
                # seulement l'ouverture de l'arc : un bloc plein a gauche et a droite sur la meme ligne
                gauche = any(s.nom(loc((xx, y, -52))) not in ("minecraft:air",) for xx in range(x - 12, x))
                droite = any(s.nom(loc((xx, y, -52))) not in ("minecraft:air",) for xx in range(x + 1, x + 13))
                dessus = any(s.nom(loc((x, yy, -52))) not in ("minecraft:air",) for yy in range(y + 1, 108))
                if gauche and droite and dessus:
                    s.poser(p, "minecraft:iron_bars")
                    n += 1
    return n


def dome_haut(s, x, z):
    """Le plus haut bloc non-air de la colonne (monde), le dessus du dome."""
    for y in range(O.o[1] + s.taille[1] - 1, O.o[1] - 1, -1):
        if s.nom(loc((x, y, z))) != "minecraft:air":
            return y
    return None


def cloche(s, cote, seuil_xz):
    """Une zone sure au-dessus du dome, ouverte seulement par la trappe ; le puits vitre jusqu'a l'eau. Renvoie la zone."""
    dx, dz = DEHORS[cote]
    seuil = loc((seuil_xz[0], PLANCHER_Y + 1, seuil_xz[1]))
    z = balcon(s, cote, seuil, PALETTE, largeur=7, profondeur=6, hauteur=4, sortie="chute")
    # Fermer l'ouverture cote arene : la seule sortie est la trappe (sinon on marcherait sur le dome)
    sx, sy, sz = seuil
    for h in (0, 1):
        s.poser((sx - dx, sy + h, sz - dz), PALETTE["vitre"])
    # Hublots dans le plancher, de part et d'autre de la trappe (on voit l'arene sous ses pieds)
    lx, lz = (1, 0) if dx == 0 else (0, 1)
    for k in (-2, 2):
        s.poser((sx + dx * 2 + lx * k, sy - 1, sz + dz * 2 + lz * k), PALETTE["vitre"])
    habiller_zone(s, z, THEME)
    # Puits : de la trappe vers le bas, a travers l'air puis la coque du dome, jusqu'a la premiere eau
    x, y, zz = sx, sy - 2, sz
    puits = []
    while y > 0:
        p = (x, y, zz)
        if s.nom(p) in EAUX:
            break
        s.poser(p, "minecraft:air")
        puits.append(p)
        # Gaine pleine de 5 x 5 : on ne sort du puits ni par cote ni d'un saut depuis l'eau (Rage, Bond)
        for ox in range(-2, 3):
            for oz in range(-2, 3):
                q = (x + ox, y, zz + oz)
                if (ox or oz) and (s.nom(q) == "minecraft:air" or s.nom(q) in EAUX):
                    s.poser(q, VITRE)
        y -= 1
    atterrissage = (x, y, zz)
    # Pieds de la cloche : deux piliers de prismarine sombre sous les coins exterieurs, jusqu'au dome
    for k in (-4, 4):
        px, pz = sx + dx * 6 + lx * k, sz + dz * 6 + lz * k
        yy = sy - 2
        while yy > 0 and s.nom((px, yy, pz)) == "minecraft:air":
            s.poser((px, yy, pz), "minecraft:dark_prismarine")
            yy -= 1
    # Sortie d'un intrus : dans l'eau, 3 blocs sous l'atterrissage et 3 vers le centre
    sortie = None
    for down in range(3, 8):
        for inward in range(3, 8):
            q = (x - dx * inward, y - down, zz - dz * inward)
            if s.nom(q) == EAU and s.nom((q[0], q[1] + 1, q[2])) in EAUX:
                sortie = q
                break
        if sortie:
            break
    assert sortie, f"pas d'eau pour la sortie de la cloche {cote}"
    z["atterrissage"] = atterrissage
    z["sortie"] = sortie
    z["puits"] = puits
    return z


def tube(c):
    """Les cases (monde) d'un courant : axe de `de` a `a`, plus une case de chaque cote (3 x 3)."""
    de, a = c["de"], c["a"]
    axe = 0 if de[0] != a[0] else 2
    pas = 1 if a[axe] >= de[axe] else -1
    cases = []
    for t in range(de[axe], a[axe] + pas, pas):
        for u in (-1, 0, 1):
            for v in (-1, 0, 1):
                p = list(de)
                p[axe] = t
                p[1] += u
                p[2 if axe == 0 else 0] += v
                cases.append(tuple(p))
    return cases, axe, pas


def courant(s, c, autres=frozenset()):
    """Degage le tube (les algues passent en eau) et pose des anneaux de lecture tous les PAS_ANNEAU blocs, jamais dans
    le tube d'un autre courant (`autres`, cases monde)."""
    cases, axe, pas = tube(c)
    for p in cases:
        if s.nom(loc(p)) in PLANTES_EAU:
            s.poser(loc(p), EAU)
    anneaux = 0
    de, a = c["de"], c["a"]
    autre = 2 if axe == 0 else 0
    for t in range(de[axe] + pas * 4, a[axe] - pas * 3, pas * PAS_ANNEAU):
        cadre = []
        for u in range(-2, 3):
            for v in range(-2, 3):
                if max(abs(u), abs(v)) != 2:
                    continue
                p = list(de)
                p[axe] = t
                p[1] += u
                p[autre] += v
                cadre.append((tuple(p), abs(u) == 2 and abs(v) == 2))
        if all(s.nom(loc(p)) in EAUX and not any(math.dist(p, q) < 2 for q in autres) for p, _ in cadre):
            for p, coin in cadre:
                s.poser(loc(p), "minecraft:sea_lantern" if coin else "minecraft:prismarine_bricks")
            anneaux += 1
    return anneaux


def poche(s, dedans):
    """La poche d'air (structure) qui contient la case monde `dedans`."""
    p0 = loc(dedans)
    if s.nom(p0) != "minecraft:air":
        # la case donnee peut tomber sur un meuble : chercher l'air le plus proche
        for r in range(1, 4):
            for d in [(i, j, k) for i in range(-r, r + 1) for j in range(-r, r + 1) for k in range(-r, r + 1)]:
                q = (p0[0] + d[0], p0[1] + d[1], p0[2] + d[2])
                if s.nom(q) == "minecraft:air":
                    p0 = q
                    break
            if s.nom(p0) == "minecraft:air":
                break
    vus, f = {p0}, deque([p0])
    while f and len(vus) < 5000:
        x, y, z = f.popleft()
        for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            q = (x + d[0], y + d[1], z + d[2])
            if q not in vus and s.dedans(q) and s.nom(q) == "minecraft:air":
                vus.add(q)
                f.append(q)
    return vus


def sols_poche(s, cases):
    return [p for p in cases if est_support(s.nom((p[0], p[1] - 1, p[2]))) and (p[0], p[1] + 1, p[2]) in cases]


def socle(s, dedans, deja):
    """Une case de sol de la poche, pres de son centre, a 3 blocs au moins d'un autre socle."""
    cases = poche(s, dedans)
    sols = sols_poche(s, cases)
    assert sols, f"poche sans sol en {dedans}"
    cx = sum(p[0] for p in cases) / len(cases)
    cz = sum(p[2] for p in cases) / len(cases)
    sols.sort(key=lambda p: (p[1], (p[0] - cx) ** 2 + (p[2] - cz) ** 2))
    for p in sols:
        if all(math.dist(p, q) >= 3 for q in deja):
            return p
    return sols[0]


# ---------------------------------------------------------------------------------------------------------------
# Ancrages (sous le dome et sur les tours), choisis pour couvrir tout ce qu'on atteint

def visible(s, oeil, cible):
    ox, oy, oz = oeil
    cx, cy, cz = cible[0] + 0.5, cible[1] + 0.5, cible[2] + 0.5
    d = math.dist(oeil, (cx, cy, cz))
    n = max(1, int(d * 3))
    for k in range(1, n):
        t = k / n
        p = (math.floor(ox + (cx - ox) * t), math.floor(oy + (cy - oy) * t), math.floor(oz + (cz - oz) * t))
        if p != tuple(cible) and not est_passable(s.nom(p)):
            return False
    return True


def candidats_ancrages(s, zones):
    """Sous la coque du dome (case d'eau collee dessous, sur une grille) et au sommet des tours et des palais."""
    out = []
    X, Y, Z = s.taille
    for x in range(1, X - 1, 3):
        for z in range(1, Z - 1, 3):
            haut = None
            for y in range(Y - 1, -1, -1):
                if s.nom((x, y, z)) != "minecraft:air":
                    haut = y
                    break
            if haut is None:
                continue
            # descendre a travers la coque jusqu'a l'eau
            y = haut
            while y > 0 and s.nom((x, y, z)) not in EAUX:
                y -= 1
            if y > 0 and s.nom((x, y, z)) == EAU and mon((x, y, z))[1] > 96:
                out.append(("dome", (x, y, z)))
            # sommet d'une structure sous l'eau : le premier bloc plein en descendant, eau au-dessus
            while y > 0 and s.nom((x, y, z)) in EAUX:
                y -= 1
            if y > 0 and mon((x, y, z))[1] >= 90 and s.nom((x, y + 1, z)) == EAU:
                out.append(("tour", (x, y + 1, z)))
    tubes = {p for c in COURANTS for p in tube(c)[0]}
    loin = []
    for nom, p in out:
        m = tuple(mon(p))
        pres_tube = any((m[0] + i, m[1] + j, m[2] + k) in tubes for i in (-1, 0, 1) for j in (-1, 0, 1) for k in (-1, 0, 1))
        if not pres_tube and not any(dans_boite(p, loc(zz["de"]), loc(zz["a"]), 7) for zz in zones):
            loin.append((nom, p))
    return loin


def rattraper(s, zones, pris, grille, portee=25):
    """Rattrapage sur la grille du verificateur (toutes les cases atteintes, une sur 2 en x et z) : un ancrage de plus
    pour chaque case encore sans ancrage visible, le candidat qui en couvre le plus. Renvoie les cases restees sans."""
    def manque(oeil):
        return not any(math.dist(oeil, (a[0] + 0.5, a[1] + 0.5, a[2] + 0.5)) <= portee and visible(s, oeil, a) for a in pris)
    fins = [(p[0] + 0.5, p[1] + 1.6, p[2] + 0.5) for p in grille]
    sans = [e for e in fins if manque(e)]
    tubes = {p for c in COURANTS for p in tube(c)[0]}
    interdits = {"minecraft:sea_lantern", "minecraft:ochre_froglight", "minecraft:iron_bars",
                 "create:encased_fan", "create:creative_motor", "minecraft:soul_sand", "minecraft:magma_block", ANCRAGE}
    tour = 0
    while sans and tour < 120:
        tour += 1
        e0 = sans[0]
        # Candidats autour de cette case : un bloc plein touchant l'eau, vu d'elle, a 14 blocs au plus (24 s'il n'y en a pas)
        proches = []
        bx, by, bz = (math.floor(v) for v in e0)
        for r in (14, 24):
            proches = []
            for x in range(bx - r, bx + r + 1):
                for y in range(by - r, by + r + 1):
                    for z in range(bz - r, bz + r + 1):
                        c = (x, y, z)
                        if not s.dedans(c):
                            continue
                        nom = s.nom(c)
                        if nom in interdits or est_passable(nom) or not est_support(nom) or "tuff" in nom:
                            continue
                        if not any(s.nom((x + d[0], y + d[1], z + d[2])) == EAU for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))):
                            continue
                        cc = (x + 0.5, y + 0.5, z + 0.5)
                        if math.dist(e0, cc) > r or any(dans_boite(c, loc(zz["de"]), loc(zz["a"]), 7) for zz in zones):
                            continue
                        m = tuple(mon(c))
                        if any((m[0] + i, m[1] + j, m[2] + k) in tubes for i in (-1, 0, 1) for j in (-1, 0, 1) for k in (-1, 0, 1)):
                            continue
                        proches.append((math.dist(e0, cc), c))
            proches.sort()
            proches = [c for _, c in proches[:300] if visible(s, e0, c)][:25]
            if proches:
                break
        if not proches:
            sans.pop(0)
            continue
        best = max(proches, key=lambda c: sum(1 for e in sans if math.dist(e, (c[0] + 0.5, c[1] + 0.5, c[2] + 0.5)) <= portee and visible(s, e, c)))
        pris.append(best)
        sans = [e for e in sans if manque(e)]
    return sans


def choisir_ancrages(s, zones, sols, grille, portee=25, minimum=14):
    cands = candidats_ancrages(s, zones)
    yeux = [(p[0] + 0.5, p[1] + 1.6, p[2] + 0.5) for p in sols]
    couvre = {}
    for i, (_, c) in enumerate(cands):
        cc = (c[0] + 0.5, c[1] + 0.5, c[2] + 0.5)
        couvre[i] = {j for j, e in enumerate(yeux) if abs(e[0] - cc[0]) <= portee and abs(e[2] - cc[2]) <= portee
                     and math.dist(e, cc) <= portee and visible(s, e, c)}
    reste = set(range(len(yeux)))
    pris = []
    while reste and couvre:
        i = max(couvre, key=lambda k: len(couvre[k] & reste))
        gain = couvre[i] & reste
        if not gain:
            break
        pris.append(cands[i][1])
        reste -= gain
        del couvre[i]
    sans = rattraper(s, zones, pris, grille, portee)
    reste = set(range(len(sans)))
    # au moins `minimum`, et quelques-uns de plus sous le dome pour s'y balancer
    for nom, c in cands:
        if len(pris) >= minimum:
            break
        if c not in pris and nom == "dome" and all(math.dist(c, q) >= 10 for q in pris):
            pris.append(c)
    return pris, len(reste), len(yeux)


# ---------------------------------------------------------------------------------------------------------------
# Verifications

def verifier(s, zones, ancrages, socles):
    ok = True

    def dire(cond, texte):
        nonlocal ok
        print(("  ok   " if cond else "  PROBLEME ") + texte)
        ok &= bool(cond)

    print("Verifications :")
    cmd = sum(1 for b in s.blocs.values() if b.nom in BLOCS_COMMANDE)
    dire(cmd == 0, f"blocs de commande : {cmd}")
    fans = len(s.chercher("create:encased_fan"))
    moteurs = len(s.chercher("create:creative_motor"))
    dire(fans == 27 and moteurs == 27, f"conduites Create gardees : {fans} ventilateurs, {moteurs} moteurs (27 et 27)")
    # Aucune fuite : une case d'air n'a jamais d'eau a cote ni au-dessus (l'eau y coulerait)
    fuites = []
    for p, b in s.blocs.items():
        if b.nom not in EAUX:
            continue
        for d in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
            q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if s.dedans(q) and s.nom(q) == "minecraft:air":
                fuites.append(mon(q))
    base = Structure.charger(BASE)
    fuites_base = set()
    for p, b in base.blocs.items():
        if b.nom not in EAUX:
            continue
        for d in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
            q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if base.dedans(q) and base.nom(q) == "minecraft:air":
                fuites_base.add(tuple(mon(q)))
    nouvelles = sorted({tuple(f) for f in fuites} - fuites_base)
    dire(not nouvelles, f"fuites d'eau nouvelles : {len(nouvelles)} {nouvelles[:5]}")
    # Eau en bord de structure (elle coulerait dans le vide)
    X, Y, Z = s.taille
    bord = [p for p, b in s.blocs.items() if b.nom in EAUX and (p[0] in (0, X - 1) or p[2] in (0, Z - 1) or p[1] == Y - 1)]
    dire(not bord, f"eau au bord de la structure : {len(bord)}")
    # Cloches : trappe et puits libres jusqu'a 3 blocs d'eau, atterrissage hors zone
    for zz in zones:
        t = loc(zz["tremplin"])
        att = loc(zz["atterrissage"])
        libre = all(s.nom((t[0], y, t[2])) == "minecraft:air" for y in range(att[1] + 1, t[1] + 1))
        profond = all(s.nom((att[0], att[1] - k, att[2])) == EAU for k in range(3))
        dire(libre and profond, f"cloche {zz['cote']} : chute libre de Y{zz['tremplin'][1]} a Y{zz['atterrissage'][1]}, "
             f"{'3 blocs d eau' if profond else 'EAU TROP PEU PROFONDE'} a l'arrivee")
        so = loc(zz["sortie"])
        dire(s.nom(so) == EAU and not dans_boite(so, loc(zz["de"]), loc(zz["a"])), f"cloche {zz['cote']} : sortie d'intrus {zz['sortie']} dans l'eau")
        # la cloche est fermee : aucune case d'air de la boite ne touche l'exterieur, sauf par la trappe
        de, a = loc(zz["de"]), loc(zz["a"])
        trous = []
        for x in range(min(de[0], a[0]), max(de[0], a[0]) + 1):
            for y in range(min(de[1], a[1]), max(de[1], a[1]) + 1):
                for z in range(min(de[2], a[2]), max(de[2], a[2]) + 1):
                    if s.nom((x, y, z)) != "minecraft:air":
                        continue
                    for d in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, 1, 0)):
                        q = (x + d[0], y + d[1], z + d[2])
                        if not dans_boite(q, de, a) and s.nom(q) == "minecraft:air":
                            trous.append(mon(q))
        dire(not trous, f"cloche {zz['cote']} : fermee (ouvertures hors trappe : {trous[:3]})")
    # Courants : tube d'eau libre de bout en bout, dans le dome, assez long, sans algue
    for c in COURANTS:
        cases, _, _ = tube(c)
        bouche = [p for p in cases if s.nom(loc(p)) != EAU]
        long = math.dist(c["de"], c["a"])
        dire(not bouche and long >= 30, f"courant {c['id']} : {long:.0f} blocs, cases non libres {len(bouche)} {bouche[:3]}")
    # Socles : air, sol plein dessous
    for p, typ in socles:
        q = loc(p)
        dire(s.nom(q) == "minecraft:air" and est_support(s.nom((q[0], q[1] - 1, q[2]))), f"socle {typ} {p} : air et sol plein")
    dire(len(ancrages) >= 12, f"ancrages : {len(ancrages)} (12 au moins)")
    return ok


def nage_libre(s, zones):
    """Depuis l'eau sous les cloches, tout ce qu'on atteint en nageant dans les 6 directions a travers ce qui ne bloque
    pas (eau, air, plantes), en ne montant dans l'air que depuis l'eau ou un appui : ni la coque exterieure du dome ni
    une zone sure ne doivent etre atteintes. Renvoie (zone atteinte, exterieur atteint)."""
    X, Y, Z = s.taille
    departs = [loc(zz["atterrissage"]) for zz in zones]
    vus, f = set(departs), deque(departs)
    boites = [(loc(zz["de"]), loc(zz["a"])) for zz in zones]
    zone, dehors = [], []
    while f:
        p = f.popleft()
        if any(dans_boite(p, de, a) for de, a in boites):
            zone.append(mon(p))
            continue
        if s.nom(p) == "minecraft:air" and all(s.nom((p[0], yy, p[2])) == "minecraft:air" for yy in range(p[1] + 1, Y)):
            dehors.append(mon(p))
            continue
        for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if q in vus or not s.dedans(q) or not est_passable(s.nom(q)):
                continue
            if d[1] == 1 and s.nom(p) == "minecraft:air" and not est_support(s.nom((p[0], p[1] - 1, p[2]))):
                continue
            vus.add(q)
            f.append(q)
    return zone, dehors


def verifier_externes(zones, ancrages, socles):
    """Les verificateurs communs : zones sures inaccessibles (verif_zones_sures.py) et ancrages (verif_ancrages.py)."""
    departs = [zz["atterrissage"] for zz in zones]
    cibles = {f"socle {i}": list(p) for i, (p, _) in enumerate(socles)}
    cibles["coeur"] = COEUR
    # Sous l'eau on nage (verif_zones_sures fait de l'eau une echelle) : les sauts de 4 de la Rage et du Bond n'y changent
    # rien, et sur la coque en gradins du dome le modele de saut traverserait le verre ; la nage libre est controlee
    # a part par nage_libre(). Saut 1 ici.
    conf = {"origine": list(O.o), "zones": [{"de": zz["de"], "a": zz["a"]} for zz in zones], "departs": departs, "saut": 1,
            "atterrissages": departs, "cibles": cibles}
    conf_a = {"origine": list(O.o), "zones": [{"de": zz["de"], "a": zz["a"]} for zz in zones], "departs": departs, "minimum": 12,
              "portee": 25, "pas": 2, "couverture": 1.0}
    ok = True
    s = Structure.charger(SORTIE)
    zone, dehors = nage_libre(s, zones)
    print(f"--- nage libre depuis l'eau : cases de zone sure atteintes {len(zone)}, dessus du dome atteint {len(dehors)} {dehors[:3]}")
    ok &= not zone and not dehors
    with tempfile.TemporaryDirectory() as d:
        for nom, script, data in (("zones", "verif_zones_sures.py", conf), ("ancrages", "verif_ancrages.py", conf_a)):
            f = Path(d) / f"{nom}.json"
            f.write_text(json.dumps(data), encoding="utf-8")
            r = subprocess.run([sys.executable, str(ICI / script), str(SORTIE), str(f)], capture_output=True, text=True, cwd=ICI)
            print(f"--- {script}\n{r.stdout.strip()}")
            if r.returncode != 0:
                print(r.stderr.strip())
            ok &= r.returncode == 0
    return ok


# ---------------------------------------------------------------------------------------------------------------

def construire():
    s = Structure.charger(BASE)
    print(f"base {BASE.name} : {s.taille}, {len(s.blocs)} blocs")
    n = retirer_blocs_commande(s)
    print(f"blocs de commande retires : {n}")
    for x in (-1, 0):
        for y in (76, 77):
            for z in (-1, 0):
                s.poser(loc((x, y, z)), "minecraft:sea_lantern")
    print(f"herse du portail nord : {fermer_portail(s)} barreaux")
    zones = []
    for cote, xz in CLOCHES.items():
        z = cloche(s, cote, xz)
        zones.append(z)
    zones_m = []
    for z in zones:
        e = zone_json(z, O)
        e["apparition"] = O.monde(z["apparition"])
        e["guichet"] = O.monde(z["guichet"])
        e["angle"] = z["angle"]
        e["_zone"] = z                    # pour les poses (coordonnees de la structure) ; jamais ecrit
        zones_m.append(e)
        print(f"cloche {z['cote']} : apparition {e['apparition']}, trappe {e['tremplin']}, atterrissage {e['atterrissage']}, "
              f"puits de {len(z['puits'])} cases")
    for c in COURANTS:
        autres = frozenset(p for d in COURANTS if d is not c for p in tube(d)[0])
        print(f"{c['id']} : {courant(s, c, autres)} anneaux")
    # Socles
    socles, deja = [], []
    for dedans, typ in SOCLES:
        p = socle(s, dedans, deja)
        deja.append(p)
        socles.append((tuple(mon(p)), typ))
    # Places de l'objectif dans les palais : une case de sol de la poche, a 3 blocs d'un socle
    places = [COEUR]
    for dedans in PALAIS:
        cases = poche(s, dedans)
        sols = sols_poche(s, cases)
        cx = sum(p[0] for p in cases) / len(cases)
        cz = sum(p[2] for p in cases) / len(cases)
        sols.sort(key=lambda p: (p[1], (p[0] - cx) ** 2 + (p[2] - cz) ** 2))
        p = next((q for q in sols if all(math.dist(q, loc(r)) >= 3 for r, _ in socles)), sols[0])
        places.append(mon(p))
    # Ancrages : couvrir tout ce qu'on atteint depuis les atterrissages
    atteint = parcours(s, [loc(z["atterrissage"]) for z in zones_m], saut_haut=1)
    sols = [p for p in atteint if p[0] % 4 == 0 and p[2] % 4 == 0 and est_support(s.nom((p[0], p[1] - 1, p[2])))
            and not any(dans_boite(p, loc(z["de"]), loc(z["a"])) for z in zones_m)]
    grille = [p for p in atteint if p[0] % 2 == 0 and p[2] % 2 == 0 and not any(dans_boite(p, loc(z["de"]), loc(z["a"])) for z in zones_m)]
    ancrages, manquent, total = choisir_ancrages(s, zones_m, sols, grille)
    for p in ancrages:
        s.poser(p, ANCRAGE)
    # Les ancrages poses changent ce qu'on atteint et ce qu'on voit : un second passage sur la grille refaite
    atteint = parcours(s, [loc(z["atterrissage"]) for z in zones_m], saut_haut=1)
    grille = [p for p in atteint if p[0] % 2 == 0 and p[2] % 2 == 0 and not any(dans_boite(p, loc(z["de"]), loc(z["a"])) for z in zones_m)]
    avant = len(ancrages)
    manquent = len(rattraper(s, zones_m, ancrages, grille))
    for p in ancrages[avant:]:
        s.poser(p, ANCRAGE)
    print(f"ancrages : {len(ancrages)} poses, {manquent} cases de la grille encore sans ancrage visible a 25 blocs")
    s.sauver(SORTIE)
    print("ecrit", SORTIE)
    return s, zones_m, [mon(p) for p in ancrages], socles, places


# Coffres surgis du sol (arene fermee, retours 3), coordonnees monde : sol plein 3x3, hors pieges ; controles
# par /arene verifier.
ZONES_LARGAGE = [[-38, 87, 14], [29, 87, 30], [8, 87, -41]]


def positions(zones, ancrages, socles, places):
    ordre = ("est", "sud", "ouest", "nord")
    zones = sorted(zones, key=lambda z: ordre.index(z["cote"]))
    haut = max(z["a"][1] for z in zones) + 2
    data = {
        "origine": list(O.o),
        "boite": {"de": [-56, 64, -56], "a": [55, max(127, haut + 4), 55]},
        "apparitions": [{"cote": z["cote"], "pos": z["apparition"], "angle": z["angle"]} for z in zones],
        "guichets": [{"cote": z["cote"], "pos": z["guichet"], "angle": z["angle"]} for z in zones],
        "zonesSures": [{k: z[k] for k in ("cote", "de", "a", "type", "tremplin", "atterrissage", "sortie")} for z in zones],
        "socles": [{"pos": list(p), "type": t} for p, t in socles],
        "zonesLargage": ZONES_LARGAGE,
        "equipement": [
            {"case": "barre:7", "pile": {"id": "donjon:grappin"}},
            {"case": "barre:6", "pile": {"id": "minecraft:trident", "components": {"minecraft:enchantments": {"levels": {"minecraft:riptide": 2}}}}},
            {"case": "accessoire:back", "pile": {"id": "donjon:cape_lestee"}},
        ],
        "gimmick": {
            "type": "abysses",
            "maelstrom": MAELSTROM,
            "rayonMaelstrom": RAYON_MAELSTROM,
            "coeur": COEUR,
            "courants": [{"de": c["de"], "a": c["a"], "vitesse": c["vitesse"], "rayon": c["rayon"]} for c in COURANTS],
        },
        "objectifs": [{"id": "coeur", "type": "zone", "positions": places, "rayon": 5, "hauteur": 6, "points": 0}],
        "ancrages": ancrages,
        "vueMort": [0, max(127, haut + 4) + 6, 0],
        "mortSous": 60,
        "sol": SOL_ARENE,
    }
    return data


def poses(zones, places):
    """Les poses RouteShot (nom x y z yaw pitch [heure]) : vue d'ensemble, cloches dedans, cloche vue de l'eau, Coeur,
    palais, et les passes Courants et Maelstrom (controle-routeshot.sh)."""
    lignes = ["# [claude-build] poses RouteShot des Abysses (arene_pvp_abysses.py) : nom x y z yaw pitch [heure]",
              "# dimension=interregne:arene_abysses, en premiere personne : .claude/oneshot/arenes-gameplay/controle-routeshot.sh",
              "# Poses abysses-zone-*-dedans : dans la cloche, oeil a sol + 1,5 (pieds sous le sol de la zone, sinon la zone repousse",
              "# le spectateur qui a rejoint l'arene), face au guichetier."]
    lignes.append("abysses-ensemble 0.5 140 -70 0 35 6000")
    lignes.append("abysses-ensemble-est 75 132 0.5 90 30")
    for z in zones:
        lignes.append(pose_dedans(z["_zone"], O, f"abysses-zone-{z['cote']}-dedans"))
    est = next(z for z in zones if z["cote"] == "est")
    a = est["apparition"]
    lignes.append(f"abysses-cloche-interieur {a[0] + 0.8} {a[1] + 1.5} {a[2] + 0.5} 90 10")
    t = est["atterrissage"]
    # depuis l'eau du dome, en biais : la ligne de vue jusqu'a la sortie du puits est degagee (verifie sur le .nbt)
    lignes.append(f"abysses-cloche-depuis-eau {t[0] - 6.5} {t[1] - 2.5} {t[2] + 6.5} -131 -33")
    lignes.append(f"abysses-trappe {est['tremplin'][0] + 2.5} {est['tremplin'][1] + 1.5} {est['tremplin'][2] + 0.5} 90 70")
    lignes.append(f"abysses-coeur {COEUR[0] + 8.5} {COEUR[1] + 5} {COEUR[2] + 8.5} 135 25")
    lignes.append("abysses-fosse 0.5 100 -22 0 40")
    p = places[1]
    lignes.append(f"abysses-palais {p[0] + 0.5} {p[1] + 1.6} {p[2] + 3.5} 180 10")
    lignes.append("abysses-dome-dessous 0.5 112 20.5 180 -40")
    # Passes de capture des gimmicks declenches : les poses qui commencent par le prefixe
    lignes += ["# Dans les courants : sans rejoindre l'arene, sinon le courant emporte le spectateur pendant la pose",
               "#! passe|courants|abysses-courant-|non||arene dev gimmick courants|arene dev gimmick courants|40"]
    c = COURANTS[0]
    lignes.append(f"abysses-courant-est {c['de'][0] + 4.5} {c['de'][1] + 1} {c['de'][2] + 0.5} -90 5 6000")
    c = COURANTS[1]
    lignes.append(f"abysses-courant-nord {c['de'][0] + 0.5} {c['de'][1] + 1} {c['de'][2] - 3.5} 180 5")
    # Dans l'axe, juste avant le premier anneau : les anneaux en enfilade et le tube de bulles qui file dans le sens du courant
    c = COURANTS[0]
    lignes.append(f"abysses-courant-anneau-est {c['de'][0] + 1.5} {c['de'][1] + 0.6} {c['de'][2] + 0.5} -90 0")
    c = COURANTS[1]
    lignes.append(f"abysses-courant-anneau-nord {c['de'][0] + 0.5} {c['de'][1] + 0.6} {c['de'][2] - 0.5} 180 0")
    lignes += ["# Maelstrom tenu actif (10 min), pulsation du Coeur et courants relances toutes les 2 s, Coeur apparu. En rejoignant",
               "# l'arene : bandeau MAELSTROM, jauge d'Influence et secousse ne sont rendus qu'aux joueurs en partie. Aspiration a 0",
               "# le temps de la passe (vortexPull=0) : le Maelstrom tient le spectateur immobile au lieu de l'emporter pendant la pose ;",
               "# entonnoir, secousse et HUD ne dependent pas de cette force. Aucune pose n'est dans un courant.",
               "#! passe|maelstrom|maelstrom-|oui|vortexDuration=600,vortexPull=0|arene dev evenement maelstrom actif;arene dev objectif coeur|"
               "arene dev gimmick pulsation;arene dev gimmick courants|40",
               "maelstrom-ensemble 0.5 140 -70 0 35 6000",
               "maelstrom-vortex 22.5 102 -22.5 45 20.7",
               "maelstrom-vortex-ouest -20.5 100 20.5 -135 27.4",
               f"maelstrom-coeur {COEUR[0] + 8.5} {COEUR[1] + 5} {COEUR[2] + 8.5} 135 25",
               "maelstrom-fosse 0.5 100 -22 0 40",
               # vu en sortant de la cloche est (dans l'eau sous son puits), face a l'oeil du Maelstrom ; puis vu du fond, vers le haut
               "maelstrom-depuis-cloche 29.5 107.5 6.5 102.4 20.8",
               f"maelstrom-depuis-fond {COEUR[0] + 6.5} {COEUR[1] + 2} {COEUR[2] + 6.5} 135 -60"]
    return lignes


def main():
    if "--verifier" in sys.argv:
        s = Structure.charger(SORTIE)
        data = json.loads((EXPORTS / "abysses_pvp_positions.json").read_text(encoding="utf-8"))
        zones = []
        for z in data["zonesSures"]:
            zones.append(dict(z))
        socles = [(tuple(e["pos"]), e["type"]) for e in data["socles"]]
        ok = verifier(s, zones, data["ancrages"], socles)
        ok &= verifier_externes(zones, data["ancrages"], socles)
        print("RESULTAT :", "Abysses conformes" if ok else "PROBLEME")
        sys.exit(0 if ok else 1)
    s, zones, ancrages, socles, places = construire()
    data = positions(zones, ancrages, socles, places)
    print("ecrit", ecrire_positions("abysses", data))
    CAPTURES.mkdir(parents=True, exist_ok=True)
    (CAPTURES / "abysses.txt").write_text("\n".join(poses(zones, places)) + "\n", encoding="utf-8", newline="\n")
    print("ecrit", CAPTURES / "abysses.txt")
    ok = verifier(s, data["zonesSures"], ancrages, socles)
    ok &= verifier_externes(data["zonesSures"], ancrages, socles)
    print("RESULTAT :", "Abysses conformes" if ok else "PROBLEME")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
