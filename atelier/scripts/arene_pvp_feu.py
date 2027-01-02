# [claude-build]
"""Arene du Feu reconstruite autour de son gimmick (chantier arenes-gameplay, conception 4.2) : la lave monte, la Forge arme.

Base : atelier/exports/feu2.nbt, l'export valide actuel, souterrain compris (le lac et ses rives viennent du correctif
feu2_souterrain, que feu2.py ne reproduit pas : on part donc de l'export, jamais du generateur, pour ne perdre aucune
retouche). C'est aussi, octet pour octet, la structure que le mod posait jusqu'ici (structure/arene/feu2.nbt).
Ce que ce script change, sans rien lire ni ecrire d'une save locale :
  - la Forge : le brasero du centre devient une enclume geante a gravir (objectif « zone »), le volcan des bombes au-dessus ;
  - 4 loges d'obsidienne en encorbellement sur le rempart (Y100), vitres orangees, sortie par tremplin vers le pont de
    basalte de leur axe ;
  - les ponts des 4 axes en basalte (les atterrissages) ;
  - 4 cheminees : des tubes de basalte qui partent des rives du lac souterrain et soufflent jusqu'a la surface, au pied
    de la Forge ;
  - l'ilot central du lac rehausse d'un bloc ;
  - les lits de lave fermes (rivieres et fosses de surface +1) : calcules ici comme le fait FeuGimmick, et controles
    (aucune case de lave posee ne touche de l'air, donc rien ne coule) ;
  - la boite de la crue (« crue » du JSON) : pendant l'Eruption FeuGimmick y noie le sous-sol couche par couche jusqu'a
    arena.feu.floodTop, ecoulement fige, cheminees au sec ; rien a fermer ni a controler ici ;
  - ancrages du grappin, socles, zones de largage.
Sorties : atelier/exports/feu_pvp.nbt, atelier/exports/feu_pvp_positions.json (monde), mod/tools/captures-arenes/feu.txt
(poses RouteShot). Puis : arene_pvp_json.py feu, et les verifications :
  python arene_pvp_feu.py [--verifier]
"""
import json
import math

import nbtlib
import subprocess
import sys
import tempfile
from collections import deque
from pathlib import Path

from arene_pvp_commun import (ANCRAGE, CAPTURES, EXPORTS, TREMPLIN, Origine, Structure, balcon, dans_boite, ecrire_positions, est_passable,
                              est_support, habiller_zone, palette_balcon, pose_dedans, pose_vue_arene, retirer_blocs_commande, theme_zone,
                              zone_json)

ICI = Path(__file__).resolve().parent
BASE = EXPORTS / "feu2.nbt"
SORTIE = EXPORTS / "feu_pvp.nbt"
O = Origine(-52, 56, -52)
SOL = 30                       # sol de l'arene (structure) : les pieds a SOL + 1, Y87 dans le monde
C = 52
CEN = 51.5                     # le centre de l'arene tombe entre deux blocs (rempart de x 0 a 103)
LAC = 8                        # surface du lac souterrain (structure), Y64
FRICTION = 0.6                 # bloc ordinaire sous un tremplin
L = "minecraft:lava"

erreurs = []


def err(msg):
    erreurs.append(msg)
    print("  ERREUR :", msg)


def dist(x, z):
    return math.hypot(x + .5 - CEN, z + .5 - CEN)


def ang(x, z):
    return math.degrees(math.atan2(z + .5 - CEN, x + .5 - CEN)) % 360


def cellule(r, a):
    a = math.radians(a)
    return math.floor(CEN + r * math.cos(a)), math.floor(CEN + r * math.sin(a))


def w(p):
    return O.monde(p)


s = Structure.charger(BASE)
print(f"base {BASE.name} : taille {s.taille}, {len(s.blocs)} blocs")
# Sous la structure, le mod pose le sol d'Arene Semaine (terre jusqu'a SOL - 1, herbe en SOL : ArenaImporter, "sol") et
# la structure par-dessus : une case ou l'export ne dit rien y est de la terre, pas de l'air. On la remet ici pour que les
# calculs voient le vrai terrain, et l'air sous le sol est ecrit en toutes lettres a la sortie (section 12), sinon les
# cavernes, le lac et les cheminees se rempliraient de terre a la pose.
_brut = nbtlib.load(str(BASE))
_decrites = {tuple(int(v) for v in b["pos"]) for b in _brut["blocks"]}
_terre = 0
_sol_pose = set()
for _x in range(s.taille[0]):
    for _z in range(s.taille[2]):
        for _y in range(SOL + 1):
            if (_x, _y, _z) not in _decrites:
                s.poser((_x, _y, _z), "minecraft:grass_block" if _y == SOL else "minecraft:dirt")
                _sol_pose.add((_x, _y, _z))
                _terre += 1
print(f"[0] sol d'Arene Semaine remis sous la structure : {_terre} cases")
n_cmd = retirer_blocs_commande(s)
print(f"[1] blocs de commande retires : {n_cmd}")


def plein(p):
    """Bloc qui arrete un corps (conservateur : tout ce qui n'est pas passable est un cube plein)."""
    return not est_passable(s.nom(p))


def est_lave(p):
    return s.nom(p) == L


# ====================================================================== 2. la Forge : une enclume geante au centre
# Le brasero bas et ses 4 poteaux partent ; la stele sud-est (acces a la salle cachee 3, echelle) reste.
STELE = ((57, 59), (57, 59))
for x in range(42, 61):
    for z in range(42, 61):
        if STELE[0][0] <= x <= STELE[0][1] and STELE[1][0] <= z <= STELE[1][1]:
            continue
        for y in range(SOL + 2, SOL + 12):
            if dist(x, z) <= 9.5:
                s.poser((x, y, z), "air")
PBB = "minecraft:polished_blackstone_bricks"
PB = "minecraft:polished_blackstone"


def dalle(x0, x1, z0, z1, y, nom):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            s.poser((x, y, z), nom)


Y0 = SOL + 2                                           # 32 : le plateau du centre est en Y31 (pieds a 32)
dalle(47, 56, 48, 55, Y0, PBB)                          # pied
dalle(48, 55, 49, 54, Y0 + 1, PB)
dalle(49, 54, 50, 53, Y0 + 2, "minecraft:polished_basalt")   # taille
dalle(48, 55, 49, 54, Y0 + 3, PB)
dalle(46, 57, 49, 54, Y0 + 4, "minecraft:smooth_basalt")      # table
dalle(44, 45, 50, 53, Y0 + 4, "minecraft:smooth_basalt")      # bigorne
dalle(43, 43, 51, 52, Y0 + 4, "minecraft:smooth_basalt")
dalle(58, 58, 50, 53, Y0 + 4, "minecraft:smooth_basalt")      # talon
dalle(48, 55, 51, 52, Y0 + 4, "minecraft:gilded_blackstone")  # filet d'or sur la table
# Escaliers nord et sud : une marche par bloc, du plateau (pieds 32) a la table (pieds 37)
for k in range(4):
    for x in range(50, 54):
        for y in range(Y0, Y0 + 4 - k):
            s.poser((x, y, 55 + k), PBB)
            s.poser((x, y, 48 - k), PBB)
TABLE = Y0 + 5                                          # pieds sur la table : 37, Y93
FORGE = (C, TABLE, C)
VOLCAN = (C, TABLE + 7, C)
print(f"[2] Forge : table de l'enclume en {w(FORGE)}, volcan en {w(VOLCAN)}")

# ====================================================================== 3. l'ilot du lac, rehausse d'un bloc (pieds a LAC + 3)
# L'ilot : la plateforme pleine en Y9 au milieu du lac (ses piliers compris) ; on pose une couche dessus
graine = min(((x, z) for x in range(42, 62) for z in range(42, 62) if plein((x, LAC + 1, z))), key=lambda c: dist(*c))
ilot = set()
pile = deque([graine])
while pile:
    x, z = pile.popleft()
    if (x, z) in ilot or dist(x, z) > 9 or not plein((x, LAC + 1, z)):
        continue
    ilot.add((x, z))
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        pile.append((x + dx, z + dz))
releve = 0
# Le bord reste a sa hauteur : une marche depuis les rives, que la lave noie quand le lac monte ; le coeur reste au sec
coeur = {(x, z) for x, z in ilot if all((x + a, z + b) in ilot for a in (-1, 0, 1) for b in (-1, 0, 1))}
for x, z in coeur:
    if not plein((x, LAC + 2, z)) and not est_lave((x, LAC + 2, z)):
        s.poser((x, LAC + 2, z), PB)
        releve += 1
cx_i, cz_i = min(coeur, key=lambda c: (sum(1 for a in (-1, 0, 1) for b in (-1, 0, 1) if (c[0] + a, c[1] + b) not in coeur),
                                        math.dist(c, (sum(x for x, _ in coeur) / len(coeur), sum(z for _, z in coeur) / len(coeur)))))
ILOT = (cx_i, LAC + 3, cz_i)
for dy in (0, 1):
    s.poser((cx_i, LAC + 3 + dy, cz_i), "air")
print(f"[3] ilot : {len(ilot)} colonnes, {releve} blocs poses, centre {w(ILOT)}")


# ====================================================================== 4. physique d'un tremplin (portage de LaunchArc.java)
G, DV, DA, VMAX = 0.08, 0.98, 0.91, 3.9


def rise(vy):
    y, v, best = 0.0, vy, 0.0
    for _ in range(400):
        if v <= 0:
            break
        y += v
        v = (v - G) * DV
        best = max(best, y)
    return best


def descent(vy, drop):
    y, v, peaked = 0.0, vy, vy <= 0
    for t in range(400):
        nxt = y + v
        if v <= 0:
            peaked = True
        if peaked and nxt <= drop:
            fall = y - nxt
            return t + (1 if fall <= 0 else min(1, max(0, (y - drop) / fall)))
        y = nxt
        v = (v - G) * DV
    return 400


def hfactor(ticks, first):
    whole = int(math.floor(min(ticks, 400)))
    d, v = 0.0, 1.0
    for t in range(whole):
        d += v
        v *= first if t == 0 else DA
    return d + v * (min(ticks, 400) - whole)


def solve(sx, sy, sz, tx, ty, tz, apex, friction=FRICTION):
    peak = max(sy, ty) + max(0.5, apex)
    lo, hi = 0.0, VMAX
    for _ in range(60):
        mid = (lo + hi) / 2
        if sy + rise(mid) < peak:
            lo = mid
        else:
            hi = mid
    vy = hi
    capped = sy + rise(vy) < peak - 1e-6
    ticks = descent(vy, ty - sy)
    dx, dz = tx - sx, tz - sz
    d = math.hypot(dx, dz)
    sp = 0 if d < 1e-9 else d / hfactor(ticks, friction * DA)
    vx, vz = (0, 0) if d < 1e-9 else (dx / d * sp, dz / d * sp)
    if abs(vx) > VMAX or abs(vz) > VMAX:
        cut = VMAX / max(abs(vx), abs(vz))
        vx, vz, capped = vx * cut, vz * cut, True
    return vx, vy, vz, ticks, capped


def path(sx, sy, sz, vx, vy, vz, ticks, friction=FRICTION):
    pts = [(sx, sy, sz)]
    x, y, z = sx, sy, sz
    for t in range(int(math.ceil(min(ticks, 400)))):
        x, y, z = x + vx, y + vy, z + vz
        pts.append((x, y, z))
        vy = (vy - G) * DV
        k = friction * DA if t == 0 else DA
        vx, vz = vx * k, vz * k
    return pts


def heurte(pts):
    """Le premier point (entre le depart et l'arrivee) ou la boite du joueur (0,6 x 1,8) touche un bloc, ou None."""
    for i, (x, y, z) in enumerate(pts[1:-1], start=1):
        for bx in range(math.floor(x - .3), math.floor(x + .3) + 1):
            for bz in range(math.floor(z - .3), math.floor(z + .3) + 1):
                for by in range(math.floor(y + .01), math.floor(y + 1.8) + 1):
                    if plein((bx, by, bz)):
                        return i, (bx, by, bz)
    return None


def pied_tremplin(p):
    """Les pieds sur un tremplin pose a hauteur des pieds (dalle de 3/16)."""
    return (p[0] + .5, p[1] + 3 / 16, p[2] + .5)


def arc(depart, arrivee, apex):
    sx, sy, sz = depart
    tx, ty, tz = arrivee[0] + .5, arrivee[1], arrivee[2] + .5
    vx, vy, vz, ticks, capped = solve(sx, sy, sz, tx, ty, tz, apex)
    pts = path(sx, sy, sz, vx, vy, vz, ticks)
    return (vx, vy, vz, ticks, capped), pts


# ====================================================================== 5. les ponts des 4 axes, en basalte : les atterrissages
AXES = {"est": (1, 0), "ouest": (-1, 0), "sud": (0, 1), "nord": (0, -1)}


def sur_axe(cote, r, lat=0):
    dx, dz = AXES[cote]
    if cote == "est":
        return (C + r, C + lat)
    if cote == "ouest":
        return (C - 1 - r, C - 1 + lat)
    if cote == "sud":
        return (C + lat, C + r)
    return (C - 1 + lat, C - 1 - r)


ponts = {}
for cote in AXES:
    cases = []
    for r in range(8, 30):
        x, z = sur_axe(cote, r)
        if plein((x, SOL, z)) and est_lave((x, SOL - 1, z)):
            cases.append(r)
    if not cases:
        err(f"pas de pont sur l'axe {cote}")
        continue
    ponts[cote] = (min(cases), max(cases))
    n = 0
    for r in range(min(cases) - 1, max(cases) + 2):
        for lat in range(-4, 5):
            x, z = sur_axe(cote, r, lat)
            if plein((x, SOL, z)) and est_lave((x, SOL - 1, z)):
                s.poser((x, SOL, z), "minecraft:smooth_basalt" if abs(lat) < 3 else "minecraft:polished_basalt")
                n += 1
    print(f"   pont {cote} : r {min(cases)} a {max(cases)}, {n} blocs en basalte")

# ====================================================================== 6. zones sures : 4 loges d'obsidienne sur le rempart, Y100
PAL = palette_balcon("minecraft:obsidian", "minecraft:obsidian", PBB, "minecraft:orange_stained_glass", PBB, "minecraft:soul_lantern")
# Habillage (arene_pvp_commun.habiller_zone) : loge de forge, plafond de champilumiere, verre clair (le verre orange
# assombrissait la loge et cachait l'arene), montants de blackstone doree, comptoir de blackstone, bougies
THEME = theme_zone(lumiere="minecraft:shroomlight", montant="minecraft:gilded_blackstone", comptoir="minecraft:polished_blackstone",
                   comptoir_dalle="minecraft:polished_blackstone_slab", bois="crimson",
                   vitre="minecraft:glass", deco=("minecraft:orange_candle", {"candles": "3", "lit": "true", "waterlogged": "false"}))
HB = SOL + 15                  # 45 : les pieds dans la loge, Y101 dans le monde (plancher Y100)
SEUILS = {"est": (C + 41, HB, C), "ouest": (C - 1 - 41, HB, C - 1), "sud": (C, HB, C + 41), "nord": (C - 1, HB, C - 1 - 41)}
zones = []
for cote, seuil in SEUILS.items():
    rm = (ponts[cote][0] + ponts[cote][1]) / 2
    ax, az = sur_axe(cote, round(rm))
    att = (ax, SOL + 1, az)
    # L'apogee : le plus bas qui garde la vitesse horizontale loin du plafond de LaunchArc (3,9)
    apex = 2
    for a in (2, 3, 4, 5, 6, 7, 8, 9, 10):
        (vx, vy, vz, ticks, capped), pts = arc(pied_tremplin(seuil), att, a)
        apex = a
        if max(abs(vx), abs(vz)) <= 3.0:
            break
    z = balcon(s, cote, seuil, PAL, largeur=7, profondeur=6, hauteur=4, sortie="tremplin", atterrissage=att, apogee=apex,
               tremplin_niveau="pieds")
    dx, dz = AXES[cote]
    lx, lz = (1, 0) if dx == 0 else (0, 1)
    # L'ouverture sur toute la hauteur : un 1 x 2 couperait l'arc (le saut part de la dalle et monte en franchissant le seuil)
    for haut in range(4):
        s.poser((seuil[0] - dx, HB + haut, seuil[2] - dz), "air")
    # Aretes de la facade en obsidienne pleureuse, le balcon se lit de loin
    for lat in (-4, 4):
        for haut in range(-1, 5):
            s.poser((seuil[0] - dx + lx * lat, HB + haut, seuil[2] - dz + lz * lat), "minecraft:crying_obsidian")
    # Encorbellement : trois consoles en gradins sous le fond de la loge, contre le rempart ; l'avant reste en surplomb
    for marche, (de, a) in enumerate(((4, 6), (5, 6), (6, 6))):
        for avant in range(de, a + 1):
            for lat in range(-4, 5):
                s.poser((seuil[0] + dx * avant + lx * lat, HB - 2 - marche, seuil[2] + dz * avant + lz * lat), PBB)
    habiller_zone(s, z, THEME)
    zones.append(z)
print(f"[6] {len(zones)} loges")

# Sous les flancs des loges, rien ne doit monter a moins de 8 de leur plancher (le saut de la Rage fait 4) : la butte
# de basalte collee au rempart ouest y montait a 3 blocs et laissait sauter dans la loge par en dessous
# (seule la loge ouest est concernee : au nord, la poterne est plus haute mais inaccessible, on ne la touche pas)
rabotes = 0
for z in [q for q in zones if q["cote"] == "ouest"]:
    (x0, y0, z0), (x1, _, z1) = z["de"], z["a"]
    for x in range(min(x0, x1) - 4, max(x0, x1) + 5):
        for zz in range(min(z0, z1) - 4, max(z0, z1) + 5):
            if dans_boite((x, y0, zz), z["de"], z["a"], 0) or x < 4 or zz < 4 or x > 99 or zz > 99:
                continue
            for y in range(HB - 8, HB - 1):
                if plein((x, y, zz)) and s.nom((x, y, zz)) not in ("minecraft:barrier", PBB) and not any(
                        dans_boite((x, y, zz), q["de"], q["a"], 0) for q in zones):
                    s.poser((x, y, zz), "air")
                    rabotes += 1
print(f"   {rabotes} bloc(s) rabote(s) sous les flancs des loges")

# ====================================================================== 7. les cheminees : du lac souterrain a la surface
# Un tube de basalte (4 x 4, vide de 2 x 2) pose sur la rive, ouvert cote lac au ras de la rive, qui monte a travers la
# voute et le vide sous la croute jusqu'a la surface, ou il debouche dans un anneau de champilumiere au pied de la Forge.
# La lave qui monte remplit le bas du tube : on y entre quand meme, le souffle emporte (FeuGimmick).


def surface(x, z):
    for y in (SOL + 1, SOL):
        if plein((x, y, z)) and not est_lave((x, y, z)):
            return y
    return None


def candidat(x, z):
    """Score d'une cheminee dont la colonne vide occupe x..x+1, z..z+1 (plus petit = mieux), ou None."""
    cells = [(x, z), (x + 1, z), (x, z + 1), (x + 1, z + 1)]
    ring = [(x + a, z + b) for a in range(-1, 3) for b in range(-1, 3) if not (0 <= a <= 1 and 0 <= b <= 1)]
    rim = [(x + a, z + b) for a in range(-2, 4) for b in range(-2, 4) if not (-1 <= a <= 2 and -1 <= b <= 2)]
    if any(est_lave((a, y, b)) for a, b in cells + ring for y in range(LAC + 1, SOL + 2)):
        return None                                    # une chute de lave ou une riviere traverse
    tops = {surface(a, b) for a, b in cells + ring}
    if None in tops or len(tops) != 1:
        return None
    t = tops.pop()
    if any(plein((a, t + 1, b)) or plein((a, t + 2, b)) for a, b in cells + ring):
        return None
    if any(surface(a, b) is None for a, b in rim):
        return None
    if any(plein((a, y, b)) for a, b in cells for y in range(LAC + 1, LAC + 4)):
        return None
    sur_lave = sum(1 for a, b in cells if est_lave((a, LAC, b)))
    rive = sum(1 for a, b in cells if est_support(s.nom((a, LAC, b))) and not est_lave((a, LAC, b)))
    if rive + sur_lave < 4:
        return None
    return sur_lave * 2, t


cheminees = []
for cible in (22.5, 112.5, 202.5, 292.5):
    best = None
    for x in range(30, 74):
        for z in range(30, 74):
            r = math.hypot(x + 1 - CEN, z + 1 - CEN)
            if not (9.5 <= r <= 13):
                continue
            a = math.degrees(math.atan2(z + 1 - CEN, x + 1 - CEN)) % 360
            da = min(abs(a - cible), 360 - abs(a - cible))
            if da > 35:
                continue
            if any(math.hypot(x - c["x"], z - c["z"]) < 8 for c in cheminees):
                continue
            k = candidat(x, z)
            if k is None:
                continue
            score = k[0] + da / 10 + abs(r - 11)
            if best is None or score < best[0]:
                best = (score, x, z, k[1], r, a)
    if best is None:
        err(f"aucune place pour la cheminee vers {cible} degres")
        continue
    _, x, z, top, r, a = best
    cheminees.append({"x": x, "z": z, "top": top, "r": r, "a": a})

for ch in cheminees:
    x, z, top = ch["x"], ch["z"], ch["top"]
    cells = [(x, z), (x + 1, z), (x, z + 1), (x + 1, z + 1)]
    # Fond plein (sur la rive, ou a la place de la lave)
    for a, b in cells:
        s.poser((a, LAC, b), "minecraft:polished_basalt")
    # Le cote de la bouche : celui qui regarde le centre du lac
    vx, vz = CEN - (x + 1), CEN - (z + 1)
    bouche = (1 if vx > 0 else -1, 0) if abs(vx) >= abs(vz) else (0, 1 if vz > 0 else -1)
    for a in range(-1, 3):
        for b in range(-1, 3):
            if 0 <= a <= 1 and 0 <= b <= 1:
                continue
            for y in range(LAC + 1, top + 1):
                face = (bouche[0] == 1 and a == 2) or (bouche[0] == -1 and a == -1) or (bouche[1] == 1 and b == 2) or (bouche[1] == -1 and b == -1)
                coin = a in (-1, 2) and b in (-1, 2)
                if face and not coin and y <= LAC + 3:
                    s.poser((x + a, y, z + b), "air")             # la bouche, 2 de large, 3 de haut
                elif y >= top:
                    s.poser((x + a, y, z + b), "minecraft:shroomlight")   # l'anneau qui la signale en surface
                else:
                    s.poser((x + a, y, z + b), "minecraft:magma_block" if (y - LAC) % 4 == 0 else "minecraft:polished_basalt")
    for a, b in cells:
        for y in range(LAC + 1, top + 3):
            s.poser((a, y, b), "air")
    ch["volume"] = ((x, LAC + 1, z), (x + 1, top + 3, z + 1))
    ch["bouche"] = (x, LAC + 1, z)                     # dans le tube, au fond
    ch["dir"] = bouche
    ch["sommet"] = (x, top + 1, z)
    print(f"   cheminee r {ch['r']:.1f} a {ch['a']:.0f} : colonne {w((x, LAC + 1, z))} -> {w((x + 1, top + 3, z + 1))}, bouche {bouche}")
print(f"[7] {len(cheminees)} cheminees")


# ====================================================================== 8. les lits de lave (meme calcul que FeuGimmick.plan)
def remplissable(p):
    return s.nom(p) in ("minecraft:air", "minecraft:cave_air", "minecraft:light") or p not in s.blocs


PETITS = {"lantern", "soul_lantern", "chain", "end_rod", "lightning_rod", "torch", "soul_torch", "wall_torch", "soul_wall_torch", "candle",
          "fire", "soul_fire", "light", "air", "cave_air"}


def retient(p):
    """Une case ou la lave posee ne peut pas couler : de la lave, ou un bloc qui arrete le mouvement (blocksMotion)."""
    if est_lave(p):
        return True
    nom = s.nom(p)
    court = nom.split(":", 1)[1] if nom.startswith("minecraft:") else nom
    if court in ("ladder",) or court.endswith("_door") or court.endswith("_sign"):
        return True
    if court in PETITS or est_passable(nom):
        return False
    return True


def plan(lits):
    """Les cases que l'Eruption remplit, lit par lit, couche par couche, et celles ecartees parce qu'elles feraient couler."""
    rempli, ecartees = set(), []
    for (de, a, inonde) in lits:
        dessous = set()
        for y in range(de[1], a[1] + 1):
            dans = lambda p: de[0] <= p[0] <= a[0] and de[2] <= p[2] <= a[2]
            cand = set()
            file = deque()
            for x in range(de[0], a[0] + 1):
                for z in range(de[2], a[2] + 1):
                    p = (x, y, z)
                    q = (x, y - 1, z)
                    if remplissable(p) and (est_lave(q) or q in dessous):
                        cand.add(p)
                        file.append(p)
            if inonde:
                while file:
                    x, _, z = file.popleft()
                    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        p = (x + dx, y, z + dz)
                        q = (x + dx, y - 1, z + dz)
                        if p in cand or not dans(p) or not remplissable(p):
                            continue
                        if est_lave(q) or q in dessous or retient(q):
                            cand.add(p)
                            file.append(p)
            change = True
            while change:
                change = False
                for p in list(cand):
                    x, _, z = p
                    q = (x, y - 1, z)
                    voisins = [(x + 1, y, z), (x - 1, y, z), (x, y, z + 1), (x, y, z - 1)]
                    if not (est_lave(q) or q in dessous or retient(q)) or any(n not in cand and not retient(n) for n in voisins):
                        cand.discard(p)
                        ecartees.append(p)
                        change = True
            rempli |= cand
            dessous = cand
    return rempli, ecartees


LITS = [((0, SOL, 0), (s.taille[0] - 1, SOL, s.taille[2] - 1), False)]                         # rivieres et fosses : +1
# La crue du sous-sol (FeuGimmick.flood) : la boite seulement, monde [-42, 65, -42] a [41, 89, 41] ; elle remplace le lit
# du lac et le balayage de l'ouverture n'y passe jamais (elle contient des lacs d'origine)
CRUE = ((10, LAC + 1, 10), (93, SOL + 3, 93))
# Les rives du lac, ou la lave monte en premier : ancrages et zones de largage les evitent toujours
lac = [p for p in s.blocs if s.blocs[p].nom == L and p[1] == LAC and dist(p[0], p[2]) < 26]
RIVES = ((min(p[0] for p in lac) - 3, LAC + 1, min(p[2] for p in lac) - 3),
         (max(p[0] for p in lac) + 3, LAC + 2, max(p[2] for p in lac) + 3), True)
for tour in range(6):
    rempli, ecartees = plan(LITS)
    fuites = set()
    for p in ecartees:
        x, y, z = p
        for n in ((x + 1, y, z), (x - 1, y, z), (x, y, z + 1), (x, y, z - 1)):
            if not retient(n) and n not in rempli and not any(de[0] <= n[0] <= a[0] and de[1] <= n[1] <= a[1] and de[2] <= n[2] <= a[2]
                                                               and remplissable(n) for de, a, _ in LITS[1:]):
                fuites.add(n)
    if not ecartees:
        break
    # Un bord trop bas laisserait couler : on le ferme d'un bloc de berge (sur la surface, pas dans le lac)
    for n in fuites:
        s.poser(n, "minecraft:blackstone")
    print(f"   lits, passe {tour + 1} : {len(ecartees)} case(s) ecartee(s), {len(fuites)} bord(s) ferme(s)")
rempli, ecartees = plan(LITS)
print(f"[8] lits : {len(rempli)} cases de surface remplies par l'Eruption, {len(ecartees)} ecartee(s)")
if ecartees:
    err(f"{len(ecartees)} case(s) de lit ouvertes (la lave coulerait) : {[w(p) for p in ecartees[:5]]}")
sources_repos = [p for de, a, _ in LITS for p in [(x, y, z) for x in range(de[0], a[0] + 1) for y in range(de[1], a[1] + 1)
                                                for z in range(de[2], a[2] + 1)] if est_lave(p) and s.get(p).props.get("level", "0") == "0"]
if sources_repos:
    err(f"{len(sources_repos)} source(s) de lave dans les lits au repos (le repos les retirerait) : {[w(p) for p in sources_repos[:5]]}")
rempli |= plan([RIVES])[0]

# ====================================================================== 9. ancrages du grappin
ancrages = []


def ancrer(p):
    s.poser(p, ANCRAGE)
    ancrages.append(p)


def zone_proche(p, marge=7):
    return any(z["de"][0] - marge <= p[0] <= z["a"][0] + marge and z["de"][1] - marge <= p[1] <= z["a"][1] + marge
               and z["de"][2] - marge <= p[2] <= z["a"][2] + marge for z in zones)


# Les sommets praticables des 6 tours (pieds, structure), releves par feu2.py dans atelier/exports/feu2_cibles.json
sommets = {"tour de garde": (86, 55, 62), "tour en ruine": (58, 49, 86), "fleche de basalte": (31, 65, 73),
           "tour de nether bricks": (23, 59, 45), "poste de guet": (41, 46, 23), "tour d'obsidienne": (78, 62, 26)}
for nom, (x, y, z) in sommets.items():
    # Un ancrage au parapet du sommet, sur la face tournee vers le centre : le crochet lance d'en bas l'atteint
    best = None
    for a in range(x - 4, x + 5):
        for b in range(z - 4, z + 5):
            for yy in range(y, y + 4):
                p = (a, yy, b)
                if not plein(p) or s.nom(p) == "minecraft:barrier":
                    continue
                vx, vz = CEN - a, CEN - b
                devant = (a + (1 if vx > 0 else -1), yy, b) if abs(vx) >= abs(vz) else (a, yy, b + (1 if vz > 0 else -1))
                if plein(devant):
                    continue
                d = math.dist((a, b), (CEN, CEN)) - yy * 0.2
                if best is None or d < best[0]:
                    best = (d, p)
    p = best[1] if best else (x, y + 3, z)
    if not zone_proche(p):
        ancrer(p)
# Dans la face interieure du rempart, a mi-hauteur, hors des loges
for a in range(15, 360, 30):
    x, z = cellule(48.3, a)
    for k in range(6):
        q = (x + round(math.cos(math.radians(a)) * k), SOL + 9, z + round(math.sin(math.radians(a)) * k))
        if plein(q):
            if not zone_proche(q):
                ancrer(q)
            break
# A la voute de la caverne, au-dessus des rives
for a in (67.5, 157.5, 247.5, 337.5):
    x, z = cellule(17, a)
    for y in range(LAC + 4, SOL):
        if plein((x, y, z)):
            ancrer((x, y, z))
            break
# Au-dessus des grands passages de l'anneau de lave, sur le talon et la bigorne de l'enclume (on s'y hisse a la Forge)
ancrer((58, Y0 + 4, 51))
ancrer((43, Y0 + 4, 51))
print(f"[9] {len(ancrages)} ancrages")


# ====================================================================== 10. socles et zones de largage
def libre2(p):
    return not plein(p) and not plein((p[0], p[1] + 1, p[2])) and not est_lave(p) and not est_lave((p[0], p[1] + 1, p[2]))


def appui(p):
    q = (p[0], p[1] - 1, p[2])
    return est_support(s.nom(q)) and not est_lave(q)


def place_libre(p, rayon=4, eviter=()):
    obst = [z["tremplin"] for z in zones] + [c["sommet"] for c in cheminees] + list(eviter)
    best = None
    for dx_ in range(-rayon, rayon + 1):
        for dz_ in range(-rayon, rayon + 1):
            for dy in (0, 1, -1, 2, -2):
                q = (p[0] + dx_, p[1] + dy, p[2] + dz_)
                if not (libre2(q) and appui(q)):
                    continue
                if q in rempli or (q[0], q[1] - 1, q[2]) in rempli:
                    continue
                if any(math.dist(q, b) < 3.2 for b in obst):
                    continue
                d = abs(dx_) + abs(dz_) + abs(dy)
                if best is None or d < best[0]:
                    best = (d, q)
                break
    if best is None:
        err(f"aucune place libre pres de {w(p)}")
        return p
    return best[1]


socles = []
for a in (45, 135, 225, 315):                           # sur les chemins, entre l'anneau de lave et les tours
    x, z = cellule(28, a)
    socles.append(("cristal_petit", place_libre((x, SOL + 1, z))))
for a in (90, 270):                                     # sur la corniche du souterrain
    x, z = cellule(21, a)
    socles.append(("cristal_gros", place_libre((x, LAC + 11, z), 5)))
for nom in ("tour en ruine", "fleche de basalte"):     # au sommet de deux tours
    socles.append(("bonus_petit", place_libre(sommets[nom], 2)))
socles.append(("bonus_gros", place_libre((ILOT[0] + 2, ILOT[1], ILOT[2]), 3, eviter=[ILOT])))   # l'ilot qui reste au sec
largage = []
for a in (0, 120, 240):
    x, z = cellule(33, a + 60)
    q = place_libre((x, SOL + 1, z), 5)
    for y in range(q[1], s.taille[1]):
        if plein((q[0], y, q[2])):
            err(f"zone de largage {w(q)} : ciel bouche en {w((q[0], y, q[2]))}")
            break
    largage.append(q)
objectifs_pos = [FORGE, ILOT, sommets["tour d'obsidienne"]]


# Rattrapage des ancrages sur la grille du verificateur (toutes les cases atteintes a pied depuis les atterrissages, une
# sur 2 en x et z) : tant qu'une case n'en voit aucun a 25 blocs, on pose celui qui couvre le plus de cases encore sans
PORTEE, COUVERTURE = 25, 0.92


def visible(oeil, cible):
    cx, cy, cz = cible[0] + .5, cible[1] + .5, cible[2] + .5
    d = math.dist(oeil, (cx, cy, cz))
    n = max(1, int(d * 3))
    for k in range(1, n):
        f = k / n
        q = (math.floor(oeil[0] + (cx - oeil[0]) * f), math.floor(oeil[1] + (cy - oeil[1]) * f), math.floor(oeil[2] + (cz - oeil[2]) * f))
        if q != tuple(cible) and plein(q):
            return False
    return True


from arene_pvp_commun import parcours  # noqa: E402

boites_z = [(z["de"], z["a"]) for z in zones]
grille = [p for p in parcours(s, [z["atterrissage"] for z in zones], saut_haut=1)
          if not any(dans_boite(p, de, a) for de, a in boites_z) and p[0] % 2 == 0 and p[2] % 2 == 0]
yeux = [(p[0] + .5, p[1] + 1.6, p[2] + .5) for p in grille]
reserve = {(p[0], p[1] - 1, p[2]) for _, p in socles} | {(p[0], p[1] - 1, p[2]) for p in objectifs_pos + largage}
for z in zones:
    a = z["atterrissage"]
    reserve |= {(a[0] + i, y, a[2] + k) for i in (-1, 0, 1) for k in (-1, 0, 1) for y in range(a[1] - 1, s.taille[1])}
for c in cheminees:
    (x0, _, z0), (x1, _, z1) = c["volume"]
    reserve |= {(x, y, z) for x in range(x0 - 1, x1 + 2) for z in range(z0 - 1, z1 + 2) for y in range(s.taille[1])}
FACES = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))


def accrochable(c):
    nom = s.nom(c)
    if c in reserve or nom in ("minecraft:barrier", L, ANCRAGE, TREMPLIN, "minecraft:magma_block", "minecraft:shroomlight") or not est_support(nom):
        return False
    if any(dans_boite(c, de, a, 7) for de, a in boites_z) or c in rempli:
        return False
    return any(not plein((c[0] + d[0], c[1] + d[1], c[2] + d[2])) and not est_lave((c[0] + d[0], c[1] + d[1], c[2] + d[2])) for d in FACES)


def couvert(e):
    return any(math.dist(e, (a[0] + .5, a[1] + .5, a[2] + .5)) <= PORTEE and visible(e, a) for a in ancrages)


sans = [e for e in yeux if not couvert(e)]
tours = 0
while len(sans) > (1 - COUVERTURE) * len(yeux) * 0.5 and tours < 150:
    tours += 1
    e0 = sans[0]
    bx, by, bz = (math.floor(v) for v in e0)
    proches = []
    for r in (12, 20):
        proches = sorted((math.dist(e0, (x + .5, y + .5, z + .5)), (x, y, z)) for x in range(bx - r, bx + r + 1)
                         for y in range(max(0, by - 6), min(s.taille[1], by + r)) for z in range(bz - r, bz + r + 1)
                         if s.dedans((x, y, z)) and math.dist(e0, (x + .5, y + .5, z + .5)) <= r and accrochable((x, y, z)))
        # Les plus hauts d'abord : un ancrage au-dessus des tetes se voit de loin et fait voler
        proches = [c for _, c in proches[:400] if visible(e0, c)]
        proches = sorted(proches, key=lambda c: -c[1])[:30]
        if proches:
            break
    if not proches:
        sans.pop(0)
        continue
    pres = [e for e in sans if abs(e[0] - e0[0]) <= 2 * PORTEE and abs(e[2] - e0[2]) <= 2 * PORTEE]
    best = max(proches, key=lambda c: sum(1 for e in pres if math.dist(e, (c[0] + .5, c[1] + .5, c[2] + .5)) <= PORTEE and visible(e, c)))
    ancrer(best)
    sans = [e for e in sans if not couvert(e)]
print(f"[10] ancrages : {len(ancrages)} en tout, {len(yeux) - len(sans)}/{len(yeux)} cases couvertes "
      f"({1 - len(sans) / max(1, len(yeux)):.0%}, exige {COUVERTURE:.0%})")
if len(sans) > (1 - COUVERTURE) * len(yeux):
    err(f"ancrages : {len(sans)} cases sans ancrage visible")

# ====================================================================== 11. controles
print("[11] controles")
for z in zones:
    t = z["tremplin"]
    (vx, vy, vz, ticks, capped), pts = arc(pied_tremplin(t), z["atterrissage"], z["apogee"])
    h = heurte(pts)
    print(f"   loge {z['cote']} : apparition {w(z['apparition'])}, tremplin {w(t)} -> {w(z['atterrissage'])}, apogee {z['apogee']}, "
          f"vitesse {vx:.2f} {vy:.2f} {vz:.2f}, {ticks:.0f} ticks, sommet Y{max(p[1] for p in pts) + O.o[1]:.1f}")
    if capped:
        err(f"loge {z['cote']} : vitesse plafonnee, le saut tombera court")
    if h:
        err(f"loge {z['cote']} : l'arc heurte {s.nom(h[1])} en {w(h[1])} (tick {h[0]})")
    a = z["atterrissage"]
    if not (appui(a) and libre2(a)):
        err(f"loge {z['cote']} : atterrissage {w(a)} sans sol ou bouche")
    for cle in ("apparition", "guichet"):
        if not (appui(z[cle]) and libre2(z[cle])):
            err(f"loge {z['cote']} : {cle} {w(z[cle])} mal pose")
for nom, p in (("forge", FORGE), ("ilot", ILOT), ("tour", sommets["tour d'obsidienne"])):
    if not (appui(p) and libre2(p)):
        err(f"objectif {nom} {w(p)} sans sol ou bouche")
for a in ancrages:
    for z in zones:
        t = z["atterrissage"]
        if abs(a[0] - t[0]) <= 1 and abs(a[2] - t[2]) <= 1 and a[1] > t[1]:
            err(f"ancrage {w(a)} au-dessus de l'atterrissage {w(t)}")
# Les bombes de l'Eruption (FeuGimmick.clearFlight) : un arc qui touche un bloc n'est jamais tire. Il faut donc que
# l'ilot sous la Forge soit hors d'atteinte (sinon la bombe traverserait l'enclume) et que la surface reste bombardee.
def vol_libre(dep, arr):
    hz = math.hypot(arr[0] - dep[0], arr[2] - dep[2])
    montee = 6 + hz * 0.15
    longueur = hz + abs(arr[1] - dep[1]) + 2 * montee
    n = max(8, math.ceil(longueur * 2))
    for i in range(1, n):
        t = i / n
        q = (dep[0] + (arr[0] - dep[0]) * t, dep[1] + (arr[1] - dep[1]) * t + 4 * montee * t * (1 - t), dep[2] + (arr[2] - dep[2]) * t)
        if sum((q[k] - arr[k]) ** 2 for k in range(3)) < 0.36 or sum((q[k] - dep[k]) ** 2 for k in range(3)) < 1:
            continue
        if plein((math.floor(q[0]), math.floor(q[1]), math.floor(q[2]))):
            return False
    return True


BOUCHE = (VOLCAN[0] + .5, VOLCAN[1] + 1.5, VOLCAN[2] + .5)
if vol_libre(BOUCHE, (ILOT[0] + .5, ILOT[1], ILOT[2] + .5)):
    err(f"une bombe atteint l'ilot {w(ILOT)} sous la Forge")
_bombardes = _surface = 0
for _x in range(0, 2 * C):
    for _z in range(0, 2 * C):
        if dist(_x, _z) > 46:
            continue
        _y = next((y for y in range(VOLCAN[1] + 10, SOL - 2, -1) if plein((_x, y, _z))), None)
        if _y is None or est_lave((_x, _y, _z)):
            continue
        _surface += 1
        _bombardes += vol_libre(BOUCHE, (_x + .5, _y + 1, _z + .5))
print(f"   bombes : ilot hors d'atteinte, {_bombardes}/{_surface} cases de surface atteignables depuis le volcan")
if _bombardes < 0.6 * _surface:
    err(f"bombes : seulement {_bombardes}/{_surface} cases de surface atteignables")
restants = sum(1 for b in s.blocs.values() if "command_block" in b.nom)
if restants:
    err(f"{restants} bloc(s) de commande restant(s)")
print(f"   erreurs : {len(erreurs)}")

# ====================================================================== 12. sorties
# Le fichier complet (terre comprise) pour les verificateurs, qui lisent l'absence comme de l'air ; celui du mod sans la
# terre de remplissage, que la pose remet d'elle-meme
# 4 bords des rives du lac, poses du temps ou l'Eruption y montait de 2 (avant « crue ») : l'arene en jeu les a gardes, on
# les garde aussi pour qu'une regeneration rende exactement la meme arene
for p in ((53, 10, 69), (54, 9, 69), (54, 10, 69), (55, 10, 37)):
    s.poser(p, "minecraft:blackstone")
COMPLET = Path(tempfile.gettempdir()) / "feu_pvp_complet.nbt"
s.sauver(COMPLET)
_terre_restee = {p: s.blocs.pop(p) for p in [q for q in _sol_pose if q in s.blocs
                                              and s.blocs[q].nom == ("minecraft:grass_block" if q[1] == SOL else "minecraft:dirt")]}
s.sauver(SORTIE)


def air_sous_le_sol(chemin):
    """L'air sous le sol en toutes lettres : sans lui, la pose y mettrait de la terre (voir section 1)."""
    f = nbtlib.load(str(chemin))
    pal = f["palette"]
    idx = next((i for i, e in enumerate(pal) if str(e["Name"]) == "minecraft:air"), None)
    if idx is None:
        pal.append(nbtlib.Compound({"Name": nbtlib.String("minecraft:air")}))
        idx = len(pal) - 1
    n = 0
    for x in range(s.taille[0]):
        for z in range(s.taille[2]):
            for y in range(SOL + 1):
                if (x, y, z) not in s.blocs and (x, y, z) not in _terre_restee:
                    f["blocks"].append(nbtlib.Compound({"pos": nbtlib.List[nbtlib.Int]([nbtlib.Int(x), nbtlib.Int(y), nbtlib.Int(z)]),
                                                        "state": nbtlib.Int(idx)}))
                    n += 1
    f.save(str(chemin), gzipped=True)
    return n


n_air = air_sous_le_sol(SORTIE)
print(f"ecrit {SORTIE} : {len(s.blocs)} blocs, plus {n_air} cases d'air sous le sol ({len(_terre_restee)} cases de terre laissees a la pose)")
s.blocs.update(_terre_restee)


def boite_json(de, a):
    return {"de": w(de), "a": w(a)}


positions = {
    "origine": list(O.o),
    "apparitions": [{"cote": z["cote"], "pos": w(z["apparition"]), "angle": z["angle"]} for z in zones],
    "guichets": [{"cote": z["cote"], "pos": w(z["guichet"]), "angle": (z["angle"] + 180) % 360 - 180} for z in zones],
    "zonesSures": [zone_json(z, O) for z in zones],
    "tremplins": [],
    "socles": [{"pos": w(p), "type": typ} for typ, p in socles],
    "zonesLargage": [w(p) for p in largage],
    "equipement": [{"case": "barre:7", "pile": {"id": "donjon:grappin"}}],
    "gimmick": {
        "type": "feu",
        "forge": "forge",
        "volcan": w(VOLCAN),
        "lits": [dict(boite_json(de, a), inonde=inonde) for de, a, inonde in LITS],
        "crue": boite_json(*CRUE),
        "cheminees": [boite_json(*c["volume"]) for c in cheminees],
    },
    "objectifs": [{"id": "forge", "type": "zone", "positions": [w(p) for p in objectifs_pos], "rayon": 4, "hauteur": 4, "points": 0}],
    "ancrages": [w(a) for a in ancrages],
    "vueMort": [0, 145, 0],
    "mortSous": 48,
    "sol": 86,
}
# Le guichetier regarde l'interieur de sa loge (il est contre une paroi laterale)
for g, z in zip(positions["guichets"], zones):
    dx, dz = AXES[z["cote"]]
    lx, lz = (1, 0) if dx == 0 else (0, 1)
    g["angle"] = round(math.degrees(math.atan2(lx, -lz)) if (lx, lz) != (0, 0) else z["angle"], 1)
ecrire_positions("feu", positions)

# Poses RouteShot (camera : nom x y z yaw pitch [heure])
poses = ["# [claude-build] arene_pvp_feu.py : poses RouteShot de l'arene du Feu : nom x y z yaw pitch [heure]",
         "# dimension=interregne:arene_feu. Prises en premiere personne par atelier/scripts/controle-routeshot.sh",
         "# Poses *_dedans : dans la loge, oeil a sol + 1,5 (pieds sous le sol de la zone, sinon la zone repousse le spectateur",
         "# qui a rejoint l'arene), face au guichet et a son guichetier. *_vue_arene : depuis l'apparition, vers la sortie.",
         "vue_ensemble_sud 0 150 75 180 50 6000", "vue_ensemble_est 80 130 10 90 35", "vue_haut 0 175 1 180 89"]
YAW = {"est": 90, "ouest": -90, "sud": 180, "nord": 0}
for z in zones:
    a = w(z["apparition"])
    t = w(z["tremplin"])
    dx, dz = AXES[z["cote"]]
    poses.append(pose_dedans(z, O, f"loge_{z['cote']}_dedans"))
    poses.append(pose_vue_arene(z, O, f"loge_{z['cote']}_vue_arene"))
    poses.append(f"loge_{z['cote']}_depuis_arene {t[0] - dx * 18 + .5} {t[1] - 8} {t[2] - dz * 18 + .5} {YAW[z['cote']] + 180} -20")
f = w(FORGE)
poses.append(f"forge_enclume {f[0] + .5} {f[1] + 4} {f[2] + 14.5} 180 15")
poses.append(f"forge_table_hauteur_joueur {f[0] + 3.5} {f[1] + 1.62} {f[2] + .5} 90 0")
for c in cheminees[:2]:
    b = w(c["bouche"])
    som = w(c["sommet"])
    yaw = math.degrees(math.atan2(-(CEN - c["x"] - 1), CEN - c["z"] - 1))
    poses.append(f"cheminee_{round(c['a'])}_bouche {b[0] + .5 + 4 * math.sin(math.radians(yaw)):.1f} {b[1] + 1.6} "
                 f"{b[2] + .5 - 4 * math.cos(math.radians(yaw)):.1f} {yaw + 180:.0f} 10")
    poses.append(f"cheminee_{round(c['a'])}_sortie {som[0] + 6.5} {som[1] + 4} {som[2] + 1} 90 30")
i = w(ILOT)
poses.append(f"lac_ilot {i[0] + 12.5} {i[1] + 5} {i[2] + .5} 90 18")
for cote in ("est", "sud"):
    a = w(next(z for z in zones if z["cote"] == cote)["atterrissage"])
    dx, dz = AXES[cote]
    # 3,6 blocs avant l'atterrissage, oeil a 1,77 : le pont entier dans le cadre, a hauteur de joueur
    poses.append(f"pont_{cote}_hauteur_joueur {a[0] + .5 + dx * 3.6:g} {a[1] + 1.77:g} {a[2] + .5 + dz * 3.6:g} {YAW[cote] + 180} 5")
# Passe de capture du gimmick declenche (controle-routeshot.sh) : les poses qui commencent par le prefixe
poses += ["# Eruption tenue active (10 min), lave montee d'un coup, bombes relancees toutes les 3 s, Forge capturee par le spectateur",
          "#! passe|eruption|eruption_|oui|eruptionDuration=600|arene dev evenement eruption actif;arene dev gimmick montee;"
          "execute as @a run arene dev objectif forge capturer|arene dev gimmick bombe|60",
          "eruption_ensemble_sud 0 150 75 180 50 6000",
          "eruption_vue 30 125 45 145 35",
          "eruption_forge 20.5 95 20.5 135 4",
          "eruption_pont_est 22.1 90.5 0.5 270 10",
          "eruption_lac 11.5 72 -0.5 90 18",
          # Forge ardente (retours 1, point 1) : Forge capturee par le spectateur et recapturee toutes les 100 ticks (elle dure 25 s,
          # quatre poses de 60 ticks y tiennent a peine), lave montee d'un coup : aura de braises, lave qui fume, pont et lac
          "# Forge ardente : camp de la Forge insensible a la lave, braises et fumee (retours 1, point 1)",
          "#! passe|forge-ardente|forge-ardente-|oui|eruptionDuration=600|arene dev evenement eruption actif;arene dev gimmick montee;"
          "execute as @a run arene dev objectif forge capturer|execute as @a run arene dev objectif forge capturer|100",
          "forge-ardente-forge 20.5 95 20.5 135 4",
          "forge-ardente-lac 11.5 72 -0.5 90 18",
          "forge-ardente-lave_dessus 11.5 78 -0.5 90 60",
          "forge-ardente-pont_est 22.1 90.5 0.5 270 10"]
CAPTURES.mkdir(parents=True, exist_ok=True)
(CAPTURES / "feu.txt").write_text("\n".join(poses) + "\n", encoding="utf-8", newline="\n")
print(f"poses : {len([q for q in poses if not q.startswith('#')])} dans {CAPTURES / 'feu.txt'}")

# ====================================================================== 13. verifications (--verifier)
if "--verifier" in sys.argv:
    departs = [w(z["atterrissage"]) for z in zones]
    cibles = {"forge": w(FORGE), "ilot": w(ILOT)}
    for typ, p in socles:
        cibles[f"socle {typ} {w(p)}"] = w(p)
    for c in cheminees:
        cibles[f"bouche de cheminee {round(c['a'])}"] = w(c["bouche"])
    for k, z in enumerate(zones):
        cibles[f"atterrissage {z['cote']}"] = w(z["atterrissage"])
    conf = {"_marque": "[claude-build]", "origine": list(O.o),
            "zones": [{"de": w(z["de"]), "a": w(z["a"])} for z in zones], "atterrissages": departs, "cibles": cibles,
            "departs": departs, "saut": 4, "marge": 6, "minimum": 12, "portee": PORTEE, "pas": 2, "couverture": COUVERTURE}
    with tempfile.TemporaryDirectory() as tmp:
        chemin = Path(sys.argv[sys.argv.index("--cibles") + 1]) if "--cibles" in sys.argv else Path(tmp) / "feu_pvp_cibles.json"
        sys.stdout.flush()
        chemin.write_text(json.dumps(conf, ensure_ascii=False, indent=1), encoding="utf-8")
        codes = []
        for script in ("verif_zones_sures.py", "verif_ancrages.py"):
            print(f"--- {script}", flush=True)
            codes.append(subprocess.call([sys.executable, str(ICI / script), str(COMPLET), str(chemin)]))
    print("verifications :", "vertes" if not any(codes) and not erreurs else f"PROBLEME (codes {codes}, {len(erreurs)} erreur(s))")
    sys.exit(1 if any(codes) or erreurs else 0)
sys.exit(1 if erreurs else 0)
