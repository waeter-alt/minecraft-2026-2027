# [claude-build]
"""arene_pvp_tenebres.py - Les Tenebres reconstruites autour de leur gimmick (chantier arenes-gameplay, conception 4.6).

Base : l'export valide atelier/exports/tenebres.nbt (identique a la structure du mod), jamais le generateur tenebres.py :
on ne perd aucune retouche. Ce que ce script change :
  - plus aucun bloc de commande : les 79 capteurs de sculk restent comme decor et deviennent des points d'ecoute lus
    par le Java (TenebresGimmick, champ gimmick.capteurs) ; les hurleurs ne peuvent plus appeler de Warden ;
  - 4 tribunes fermees (zones sures) aux points cardinaux, pieds en Y98, eclairees de l'interieur (lanternes, vitres
    orange : 4 reperes chauds dans le noir), tremplin au seuil qui lance vers un carre de laine noire (silencieux) ;
  - les tours est et ouest (qui tombaient sous les tribunes) passent a 30 et 210 degres ; portes des tours et des
    ruines elargies a 4 blocs, hautes de 4 ;
  - tapis noirs en reseau : l'anneau et les 4 rayons d'origine, plus 4 rayons diagonaux et un anneau exterieur ;
  - couverture basse (murets de 2) dans la cour, lanternes des ames en plus ;
  - 4 tremplins au pied des tours d'angle vers leur sommet (rapide, mais l'atterrissage fait du bruit) ;
  - ancrages du grappin sous la voute, socles, la Flamme sur l'autel du sanctuaire.
Ecrit atelier/exports/tenebres_pvp.nbt, atelier/exports/tenebres_pvp_positions.json (que arene_pvp_json.py fusionne
dans le fichier d'arene, et que lisent verif_zones_sures.py et verif_ancrages.py) et mod/tools/captures-arenes/tenebres.txt.
Ne lit ni n'ecrit aucune save locale.

  python atelier/scripts/arene_pvp_tenebres.py            (construit, puis lance toutes les verifications)
  python atelier/scripts/arene_pvp_json.py tenebres
Verifications lancees a la fin (--sans-verif pour les sauter) : verif_bruit.py (capteurs, chemin muet, lumiere),
verif_acces.py depuis chaque atterrissage, verif_zones_sures.py, verif_ancrages.py, et les controles propres aux
Tenebres (0 bloc de commande, hurleurs sans Warden, points d'ecoute, chemin muet de chaque atterrissage au sanctuaire).
"""
import json
import math
import random
import subprocess
import sys
import tempfile
from collections import deque
from pathlib import Path

from arene_pvp_commun import (ANCRAGE, BLOCS_COMMANDE, CAPTURES, DEHORS, EXPORTS, GRIMPABLES, TREMPLIN, Origine, Structure, balcon,
                              court, dans_boite, ecrire_json, ecrire_positions, est_support, facing_vers, habiller_zone, palette_balcon, parcours,
                              pose_dedans, theme_zone, zone_json)

ARENE = "tenebres"
BASE = EXPORTS / "tenebres.nbt"
CIBLES_BASE = EXPORTS / "tenebres_cibles.json"
SCRIPTS = Path(__file__).resolve().parent
ORIGINE = Origine(-52, 68, -52)
SOL = 18                                   # sol local (monde 86)
C = 52
CEN = 52.0
RD = 47.5                                  # rayon interieur du rempart
rng = random.Random(6161)

TRIBUNE_SEUIL = 37                         # distance au centre de la case du seuil (cote arene)
TRIBUNE_PIEDS = SOL + 12                   # pieds dans la tribune : monde 98
TRIBUNE_PROF, TRIBUNE_LARG, TRIBUNE_HAUT = 6, 7, 4
TRIBUNE_APOGEE = 1.0
ATTERRISSAGE_D = (24, 25, 26, 23, 27, 22, 28)
COTES_ANGLE = {"est": 0, "sud": 90, "ouest": 180, "nord": 270}
TOURS_RETIREES = (0, 180)
TOURS_NOUVELLES = (30, 210)
TOURS_TREMPLIN = (60, 120, 240, 300)
PALETTE = palette_balcon(sol="polished_deepslate", mur="deepslate_bricks", toit="deepslate_tiles", vitre="orange_stained_glass",
                         comptoir="stripped_dark_oak_wood", lumiere="minecraft:lantern")
# Habillage (arene_pvp_commun.habiller_zone) : tribunes eclairees, repere des 4 coins dans le noir. Le dome cache le ciel
# : vitres de la couleur du cote, montants de champilumiere qui brillent de loin
THEME = theme_zone(lumiere="minecraft:shroomlight", montant="minecraft:shroomlight", comptoir="minecraft:stripped_dark_oak_wood",
                   comptoir_dalle="minecraft:dark_oak_slab", bois="dark_oak", vitre_cote=True,
                   deco=("minecraft:lantern", {"hanging": "false", "waterlogged": "false"}))
FLAMME = (C, SOL + 5, C)                   # pieds sur l'autel du sanctuaire (monde 0 91 0)

S_CAPTEUR = "minecraft:sculk_sensor"
S_TAPIS = "minecraft:black_carpet"
S_LAINE = "minecraft:black_wool"
S_LANT = "minecraft:soul_lantern"
SOLS = {"minecraft:deepslate_tiles", "minecraft:sculk", "minecraft:chiseled_deepslate"}


def dist(x, z):
    return math.hypot(x + .5 - CEN, z + .5 - CEN)


def ang(x, z):
    return math.degrees(math.atan2(z + .5 - CEN, x + .5 - CEN)) % 360


def adiff(a, b):
    return abs((a - b + 180) % 360 - 180)


def cellule(r, a):
    a = math.radians(a)
    return math.floor(CEN + r * math.cos(a)), math.floor(CEN + r * math.sin(a))


def h01(x, y, z, g=0):
    h = (int(x) * 374761393 + int(y) * 1442695041 + int(z) * 668265263 + g * 2246822519) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    h ^= h >> 16
    return h / 0xFFFFFFFF


def bruit(x, z, cel, g):
    gx, gz = x / cel, z / cel
    i, j = math.floor(gx), math.floor(gz)
    fx, fz = gx - i, gz - j
    sx, sz = fx * fx * (3 - 2 * fx), fz * fz * (3 - 2 * fz)
    a, b = h01(i, 0, j, g), h01(i + 1, 0, j, g)
    c, d = h01(i, 0, j + 1, g), h01(i + 1, 0, j + 1, g)
    t = a + (b - a) * sx
    return t + ((c + (d - c) * sx) - t) * sz


def w(p):
    return ORIGINE.monde(p)


def l(p):
    return ORIGINE.local(p)


# ---------------------------------------------------------------------------------------------------------------
# LaunchArc (mod/.../arena/LaunchArc.java), recopie pour controler les arcs avant la pose

GRAVITY, DRAG_V, DRAG_AIR, MAX_SPEED, MAX_TICKS, MIN_APEX = 0.08, 0.98, 0.91, 3.9, 400, 0.5
FRICTION = 0.6


def rise(vy):
    y, v, best = 0.0, vy, 0.0
    for _ in range(MAX_TICKS):
        if v <= 0:
            break
        y += v
        v = (v - GRAVITY) * DRAG_V
        best = max(best, y)
    return best


def descent_ticks(vy, drop):
    y, v, peaked = 0.0, vy, vy <= 0
    for tick in range(MAX_TICKS):
        nxt = y + v
        if v <= 0:
            peaked = True
        if peaked and nxt <= drop:
            fall = y - nxt
            return tick + (1 if fall <= 0 else min(1.0, max(0.0, (y - drop) / fall)))
        y = nxt
        v = (v - GRAVITY) * DRAG_V
    return MAX_TICKS


def horizontal_factor(ticks, first):
    whole = int(math.floor(min(ticks, MAX_TICKS)))
    d, v = 0.0, 1.0
    for tick in range(whole):
        d += v
        v *= first if tick == 0 else DRAG_AIR
    return d + v * (min(ticks, MAX_TICKS) - whole)


def solve(st, t, apex, friction=FRICTION):
    peak = max(st[1], t[1]) + max(MIN_APEX, apex)
    lo, hi = 0.0, MAX_SPEED
    for _ in range(60):
        mid = (lo + hi) / 2
        if st[1] + rise(mid) < peak:
            lo = mid
        else:
            hi = mid
    vy = hi
    capped = st[1] + rise(vy) < peak - 1e-6
    ticks = descent_ticks(vy, t[1] - st[1])
    dx, dz = t[0] - st[0], t[2] - st[2]
    d = math.hypot(dx, dz)
    speed = 0 if d < 1e-9 else d / horizontal_factor(ticks, friction * DRAG_AIR)
    vx = 0 if d < 1e-9 else dx / d * speed
    vz = 0 if d < 1e-9 else dz / d * speed
    if abs(vx) > MAX_SPEED or abs(vz) > MAX_SPEED:
        cut = MAX_SPEED / max(abs(vx), abs(vz))
        vx, vz, capped = vx * cut, vz * cut, True
    return (vx, vy, vz, ticks, capped, friction)


def path(st, sol):
    vx, vy, vz, ticks, _, friction = sol
    n = int(math.ceil(min(ticks, MAX_TICKS)))
    x, y, z = st
    pts = [(x, y, z)]
    for tick in range(n):
        x, y, z = x + vx, y + vy, z + vz
        pts.append((x, y, z))
        vy = (vy - GRAVITY) * DRAG_V
        drag = friction * DRAG_AIR if tick == 0 else DRAG_AIR
        vx, vz = vx * drag, vz * drag
    return pts


SANS_COLLISION = {"air", "cave_air", "light", "structure_void", "sculk_vein"}


def libre_vol(s, p):
    return court(s.nom(p)) in SANS_COLLISION if p[1] > SOL else False


def heurte(s, pts):
    """Comme ArenaVerifier.checkPad : la boite du joueur (0,6 x 1,8) libre entre le premier et le dernier point."""
    for (x, y, z) in pts[1:-1]:
        for bx in range(math.floor(x - 0.3), math.floor(x + 0.3 - 1e-9) + 1):
            for bz in range(math.floor(z - 0.3), math.floor(z + 0.3 - 1e-9) + 1):
                for by in range(math.floor(y + 0.01), math.floor(y + 1.8 - 1e-9) + 1):
                    if not libre_vol(s, (bx, by, bz)):
                        return (x, y, z)
    return None


def arc(s, pad, land, apex):
    """L'arc d'un tremplin pose a hauteur des pieds (bloc de 3/16) vers les pieds de l'atterrissage, ou la raison du refus."""
    st = (pad[0] + 0.5, pad[1] + 3 / 16, pad[2] + 0.5)
    sol = solve(st, (land[0] + 0.5, land[1], land[2] + 0.5), apex)
    if sol[4]:
        return None, "plafonne"
    pts = path(st, sol)
    bute = heurte(s, pts)
    return pts, (None if bute is None else f"heurte vers {tuple(round(v, 1) for v in w(bute))}")


def debout(s, p):
    x, y, z = p
    return est_support(s.nom((x, y - 1, z))) and libre_vol(s, p) and libre_vol(s, (x, y + 1, z))


# ---------------------------------------------------------------------------------------------------------------
# Construction

def nettoyer(s):
    """Blocs de commande retires (le sol perce sous chaque capteur est rebouche) ; hurleurs sans Warden."""
    sol_perce = [p for p, b in s.blocs.items() if b.nom in BLOCS_COMMANDE and p[1] == SOL]
    n = sum(1 for b in s.blocs.values() if b.nom in BLOCS_COMMANDE)
    for p in [p for p, b in s.blocs.items() if b.nom in BLOCS_COMMANDE]:
        del s.blocs[p]
    for p in sol_perce:
        s.poser(p, "deepslate_tiles")
    for p in s.chercher("sculk_shrieker"):
        b = s.get(p)
        s.poser(p, b.nom, dict(b.props, can_summon="false"))
    print(f"[1] blocs de commande retires : {n}, sol rebouche sous {len(sol_perce)} capteurs, hurleurs sans Warden : 4")


def tours_existantes():
    cibles = json.loads(CIBLES_BASE.read_text(encoding="utf-8"))["cibles"]
    tours = {}
    for nom, (x, _, z) in cibles.items():
        if nom.startswith("haut de tour"):
            x0, z0 = x - 1, z
            tours[round(ang(x0, z0) / 60) * 60 % 360] = (x0, z0)
    ruines = [(x, z) for nom, (x, _, z) in cibles.items() if nom.startswith("ruine")]
    return tours, ruines


def vider_cylindre(s, x0, z0, r, y0, y1):
    for x in range(int(x0 - r) - 1, int(x0 + r) + 2):
        for z in range(int(z0 - r) - 1, int(z0 + r) + 2):
            if math.hypot(x + .5 - x0, z + .5 - z0) < r:
                for y in range(y0, y1 + 1):
                    if s.nom((x, y, z)) != S_CAPTEUR:
                        s.blocs.pop((x, y, z), None)


def tour(s, g):
    """Une tour delabree comme celles de tenebres.py (meme forme), porte de 4 de haut tournee vers le centre."""
    x0, z0 = cellule(39, g)
    vider_cylindre(s, x0 + 0.5, z0 + 0.5, 6.0, SOL + 1, SOL + 16)
    vers_centre = (g + 180) % 360
    yt = SOL + 11
    nord = z0 < C
    for x in range(x0 - 5, x0 + 5):
        for z in range(z0 - 5, z0 + 5):
            r_ = math.hypot(x + .5 - x0, z + .5 - z0)
            a = math.degrees(math.atan2(z + .5 - z0, x + .5 - x0)) % 360
            if r_ < 3.4:
                s.poser((x, yt, z), "deepslate_tiles")
            elif r_ < 4.7:
                for y in range(SOL + 1, SOL + 15):
                    porte = adiff(a, vers_centre) < 28 and y <= SOL + 4
                    fente = y in (SOL + 6, SOL + 7, SOL + 13) and any(adiff(a, b) < 8 for b in (g, g + 90, g + 180, g + 270))
                    casse = y >= SOL + 13 and bruit(a, 0, 45, 7) > 0.5
                    if not (porte or fente or casse):
                        s.poser((x, y, z), "polished_deepslate" if y == SOL + 1 else "deepslate_bricks")
    lz, mur, fa = (z0 - 3, z0 - 4, "south") if nord else (z0 + 2, z0 + 3, "north")
    for y in range(SOL + 1, yt + 1):
        assert s.nom((x0, y, mur)) != "minecraft:air", ("echelle sans mur", g, y)
        s.poser((x0, y, lz), "ladder", {"facing": fa, "waterlogged": "false"})
    for x in range(x0 - 3, x0 + 3):
        for z in range(z0 - 3, z0 + 3):
            if math.hypot(x + .5 - x0, z + .5 - z0) < 3.4 and (x, z) != (x0, lz):
                s.poser((x, yt + 1, z), S_TAPIS)
    return x0, z0, yt


def portes_des_tours(s, tours):
    """Porte de chaque tour gardee : 4 blocs de haut (elle en faisait 3)."""
    for g, (x0, z0) in tours.items():
        vers_centre = (g + 180) % 360
        for x in range(x0 - 5, x0 + 5):
            for z in range(z0 - 5, z0 + 5):
                r_ = math.hypot(x + .5 - x0, z + .5 - z0)
                a = math.degrees(math.atan2(z + .5 - z0, x + .5 - x0)) % 360
                if 3.4 <= r_ < 4.7 and adiff(a, vers_centre) < 28:
                    for y in range(SOL + 1, SOL + 5):
                        s.blocs.pop((x, y, z), None)


def ruines_ouvertes(s, ruines):
    """Les ouvertures des ruines passent de 3 a 4 de large et de 3 a 4 de haut."""
    n = 0
    for cx, cz in ruines:
        a = ang(cx, cz)
        hx, hz = (5, 4) if abs(math.cos(math.radians(a))) > abs(math.sin(math.radians(a))) else (4, 5)
        for x in range(cx - hx, cx + hx + 1):
            for z in range(cz - hz, cz + hz + 1):
                bord = x in (cx - hx, cx + hx) or z in (cz - hz, cz + hz)
                coin = x in (cx - hx, cx + hx) and z in (cz - hz, cz + hz)
                if bord and not coin and (-2 <= x - cx <= 1 or -2 <= z - cz <= 1):
                    for y in range(SOL + 1, SOL + 5):
                        if (x, y, z) in s.blocs and s.nom((x, y, z)) in ("minecraft:deepslate_bricks", "minecraft:polished_deepslate"):
                            del s.blocs[(x, y, z)]
                            n += 1
    print(f"[3] ouvertures des ruines elargies : {n} blocs retires")


def axe(cote):
    """Pour un cote : direction vers l'exterieur et case du seuil de la tribune."""
    dx, dz = DEHORS[cote]
    d = TRIBUNE_SEUIL
    if dx > 0:
        return (C + d, TRIBUNE_PIEDS, C)
    if dx < 0:
        return (C - 1 - d, TRIBUNE_PIEDS, C)
    if dz > 0:
        return (C, TRIBUNE_PIEDS, C + d)
    return (C, TRIBUNE_PIEDS, C - 1 - d)


def patch_laine(s, centre):
    """Un carre de 3 x 3 de laine noire a fleur du sol, ciel libre au-dessus : on y atterrit sans bruit."""
    x, _, z = centre
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            q = (x + dx, SOL, z + dz)
            if s.nom(q) in SOLS or s.nom(q) == S_LAINE:
                s.poser(q, S_LAINE)
            for y in range(SOL + 1, SOL + 4):
                if s.nom((x + dx, y, z + dz)) == S_TAPIS:
                    s.blocs.pop((x + dx, y, z + dz), None)
            # Le tapis continue autour de la case d'arrivee (qui reste nue : 2 cases libres pour le verificateur)
            if (dx, dz) != (0, 0) and s.nom(q) == S_LAINE:
                s.poser((x + dx, SOL + 1, z + dz), S_TAPIS)


def tribunes(s):
    """Les 4 zones sures : tribunes fermees sur le rempart, tremplin vers un carre de laine noire sur le rayon de tapis."""
    zones = []
    for cote, g in COTES_ANGLE.items():
        seuil = axe(cote)
        dx, dz = DEHORS[cote]
        lx, lz = (1, 0) if dx == 0 else (0, 1)
        # Place nette autour de la tribune (stalactites, voute), murs compris
        for avant in range(-2, TRIBUNE_PROF + 1):
            for lat in range(-(TRIBUNE_LARG // 2) - 1, TRIBUNE_LARG // 2 + 2):
                for haut in range(-1, TRIBUNE_HAUT + 2):
                    p = (seuil[0] + dx * avant + lx * lat, seuil[1] + haut, seuil[2] + dz * avant + lz * lat)
                    if avant >= -1 or haut >= 0:
                        s.blocs.pop(p, None)
        # Atterrissage : sur le rayon de tapis vers le centre, ou l'arc passe
        choix = None
        for d in ATTERRISSAGE_D:
            cx, cz = cellule(d + 0.5, g)
            land = (cx, SOL + 1, cz)
            if any(s.nom((cx + u, SOL + 1, cz + v)) == S_CAPTEUR for u in (-1, 0, 1) for v in (-1, 0, 1)):
                continue
            if not all(s.nom((cx + u, SOL, cz + v)) in SOLS | {S_LAINE} for u in (-1, 0, 1) for v in (-1, 0, 1)):
                continue
            if not all(s.nom((cx + u, y, cz + v)) in ("minecraft:air", S_TAPIS) for u in (-1, 0, 1) for v in (-1, 0, 1)
                       for y in range(SOL + 1, SOL + 4)):
                continue
            choix = land
            break
        assert choix is not None, f"tribune {cote} : aucun atterrissage libre sur son rayon"
        patch_laine(s, choix)
        z = balcon(s, cote, seuil, PALETTE, largeur=TRIBUNE_LARG, profondeur=TRIBUNE_PROF, hauteur=TRIBUNE_HAUT, sortie="tremplin",
                   atterrissage=choix, apogee=TRIBUNE_APOGEE, tremplin_niveau="pieds")
        # Ouverture elargie a 3 x 4 : l'arc du tremplin y passe sans toucher le linteau
        for lat in (-1, 0, 1):
            for haut in range(TRIBUNE_HAUT):
                s.blocs.pop((seuil[0] - dx + lx * lat, seuil[1] + haut, seuil[2] - dz + lz * lat), None)
        pts, err = arc(s, z["tremplin"], choix, TRIBUNE_APOGEE)
        assert pts is not None and err is None, f"tribune {cote} : arc {err}"
        z["angle_guichet"] = 180.0 if dx != 0 else 90.0
        habiller_zone(s, z, THEME)
        z["vol"] = len(pts)
        zones.append(z)
        print(f"  tribune {cote} : seuil {w(seuil)}, apparition {w(z['apparition'])}, guichet {w(z['guichet'])},"
              f" atterrissage {w(choix)}, vol {len(pts)} ticks")
    return zones


def tapis_reseau(s, zones):
    """L'anneau et les rayons d'origine (refaits la ou les tours ont bouge), 4 rayons diagonaux, un anneau exterieur."""
    interdit = set()
    for z in zones:
        for p in [(x, y, zz) for x in range(z["de"][0] - 1, z["a"][0] + 2) for y in range(SOL + 1, SOL + 2)
                  for zz in range(z["de"][2] - 1, z["a"][2] + 2)]:
            interdit.add((p[0], p[2]))
    n = 0
    for x in range(104):
        for z in range(104):
            d, a = dist(x, z), ang(x, z)
            anneau = 17 <= d < 19
            exterieur = 35 <= d < 36.6 and not any(adiff(a, g) < 9 for g in TOURS_NOUVELLES + TOURS_TREMPLIN)
            rayon = 16 <= d < 46 and any(adiff(a, 90 * k) * math.pi / 180 * d < 1 for k in range(4))
            diagonale = 19 <= d < 36 and any(adiff(a, 45 + 90 * k) * math.pi / 180 * d < 1 for k in range(4))
            if not (anneau or exterieur or rayon or diagonale):
                continue
            if s.nom((x, SOL + 1, z)) == "minecraft:air" and s.nom((x, SOL + 2, z)) == "minecraft:air" and s.nom((x, SOL, z)) in SOLS:
                s.poser((x, SOL + 1, z), S_TAPIS)
                n += 1
    print(f"[5] tapis noirs ajoutes : {n} (total {len(s.chercher(S_TAPIS))})")


def proche(p, liste, r):
    return any(math.hypot(p[0] - q[0], p[2] - q[2]) <= r for q in liste)


def couverture(s, zones, reserves):
    """Murets de 2 blocs dans la cour : on s'y cache dans le noir. Une lanterne des ames sur un muret sur deux."""
    capteurs = s.chercher(S_CAPTEUR)
    poses, essais = [], 0
    while len(poses) < 28 and essais < 4000:
        essais += 1
        r_, a = rng.uniform(21, 44), rng.uniform(0, 360)
        x, z = cellule(r_, a)
        long_ = rng.choice((3, 4, 4, 5))
        tangente = math.radians(a + 90)
        tx, tz = round(math.cos(tangente)), round(math.sin(tangente))
        if tx == 0 and tz == 0:
            continue
        if tx != 0 and tz != 0:
            tz = 0
        cases = [(x + tx * k, z + tz * k) for k in range(long_)]
        ok = True
        for cx, cz in cases:
            if dist(cx, cz) >= 45.5 or dist(cx, cz) < 20:
                ok = False
                break
            for u in (-1, 0, 1):
                for v in (-1, 0, 1):
                    q = (cx + u, cz + v)
                    if s.nom((q[0], SOL, q[1])) not in SOLS or any(s.nom((q[0], y, q[1])) != "minecraft:air" for y in range(SOL + 1, SOL + 4)):
                        ok = False
            if proche((cx, 0, cz), [(p[0], 0, p[2]) for p in capteurs], 1.5) or proche((cx, 0, cz), reserves, 4):
                ok = False
            if any(dans_boite((cx, TRIBUNE_PIEDS, cz), zz["de"], zz["a"], 7) for zz in zones):
                ok = False
            if proche((cx, 0, cz), [(p[0], 0, p[1]) for p in poses for _ in [0]], 0):
                ok = False
        if not ok or any(math.hypot(cx - px, cz - pz) < 5 for cx, cz in cases for px, pz in poses):
            continue
        for k, (cx, cz) in enumerate(cases):
            s.poser((cx, SOL + 1, cz), "cobbled_deepslate")
            s.poser((cx, SOL + 2, cz), "deepslate_bricks" if k % 2 else "polished_deepslate")
        if len(poses) % 2 == 0:
            mx, mz = cases[len(cases) // 2]
            s.poser((mx, SOL + 3, mz), S_LANT, {"hanging": "false", "waterlogged": "false"})
        poses.extend(cases)
    print(f"[6] couverture basse : {len(poses)} cases de muret")
    return poses


def lanternes_ruines(s, ruines):
    """Une lanterne des ames sur un coin de chaque ruine : on voit les maisons de loin."""
    n = 0
    for cx, cz in ruines:
        a = ang(cx, cz)
        hx, hz = (5, 4) if abs(math.cos(math.radians(a))) > abs(math.sin(math.radians(a))) else (4, 5)
        for x, z in ((cx - hx, cz - hz), (cx + hx, cz + hz)):
            top = max((y for y in range(SOL + 1, SOL + 10) if s.nom((x, y, z)) != "minecraft:air"), default=None)
            if top is not None and s.nom((x, top + 1, z)) == "minecraft:air":
                s.poser((x, top + 1, z), S_LANT, {"hanging": "false", "waterlogged": "false"})
                n += 1
    print(f"[6] lanternes sur les ruines : {n}")


def voute(s, x, z):
    """La case d'air juste sous la voute (le plafond), None si la colonne n'a pas de voute."""
    for y in range(SOL + 13, 46):
        if s.nom((x, y, z)) != "minecraft:air":
            return y - 1 if s.nom((x, y - 1, z)) == "minecraft:air" else None
    return None


def ancrages(s, zones, atterrissages):
    """Ancrages du grappin pendus a la voute par une chaine, a 14 blocs du sol : assez bas pour etre a portee de
    partout (le crochet porte a 30), assez haut pour les chemins rapides (et bruyants : on retombe)."""
    poses = []
    hauteur = SOL + 15
    anneaux = [(9, [45 + 90 * k for k in range(4)]), (20, [22.5 + 45 * k for k in range(8)]), (29, [45 * k for k in range(8)]),
               (40, [22.5 + 45 * k for k in range(8)])]
    for r_, angles in anneaux:
        for a in angles:
            x, z = cellule(r_, a)
            for dx, dz in ((0, 0), (1, 0), (0, 1), (-1, 0), (0, -1), (1, 1), (-1, -1)):
                plafond = voute(s, x + dx, z + dz)
                if plafond is None or plafond < hauteur:
                    continue
                p = (x + dx, hauteur, z + dz)
                if not all(s.nom((p[0], y, p[2])) == "minecraft:air" for y in range(hauteur - 3, plafond + 1)):
                    continue
                if any(dans_boite(p, zz["de"], zz["a"], 7) for zz in zones) or proche(p, atterrissages, 2.5):
                    continue
                s.poser(p, ANCRAGE)
                for y in range(hauteur + 1, plafond + 1):
                    s.poser((p[0], y, p[2]), "chain", {"axis": "y", "waterlogged": "false"})
                poses.append(p)
                break
    print(f"[7] ancrages pendus a la voute : {len(poses)}")
    return poses


def tremplins_tours(s, tours):
    """Dans chaque tour d'angle, un tremplin au pied qui jette par un trou du plancher du sommet : on monte en 1 s,
    mais on arrive sur la dalle, pas sur le tapis (ca s'entend). Le trou reste : on peut aussi redescendre en tombant."""
    pads = []
    for g in TOURS_TREMPLIN:
        x0, z0 = tours[g]
        yt = SOL + 11
        trouve = None
        sens = [(1, 0), (-1, 0), (0, 1), (0, -1)]
        for ux, uz in sens:
            for depart in (1, 0):
                pad = (x0 - ux * depart, SOL + 1, z0 - uz * depart)
                land = (x0 + ux * 2, yt + 1, z0 + uz * 2)
                if math.hypot(land[0] + .5 - x0, land[2] + .5 - z0) >= 3.2:
                    continue
                if s.nom((pad[0], SOL, pad[2])) not in SOLS or s.nom(pad) != "minecraft:air":
                    continue
                if s.nom((land[0], yt, land[2])) != "minecraft:deepslate_tiles" or court(s.nom(land)) not in ("air", "black_carpet"):
                    continue
                for apex in (1.0, 1.5, 2.0):
                    st = (pad[0] + 0.5, pad[1] + 3 / 16, pad[2] + 0.5)
                    sol = solve(st, (land[0] + 0.5, land[1], land[2] + 0.5), apex)
                    if sol[4]:
                        continue
                    pts = path(st, sol)
                    # Les cases du plancher et du tapis que le corps traverse forment le trou
                    trou = set()
                    for (x, y, z) in pts[1:-1]:
                        for bx in range(math.floor(x - 0.3), math.floor(x + 0.3 - 1e-9) + 1):
                            for bz in range(math.floor(z - 0.3), math.floor(z + 0.3 - 1e-9) + 1):
                                for by in range(math.floor(y + 0.01), math.floor(y + 1.8 - 1e-9) + 1):
                                    if by in (yt, yt + 1):
                                        trou.add((bx, by, bz))
                    if (land[0], yt, land[2]) in trou or len({(x, z) for x, _, z in trou}) > 6:
                        continue
                    if any(court(s.nom(q)) not in ("deepslate_tiles", "black_carpet", "air") for q in trou):
                        continue
                    gardes = {q: s.blocs.get(q) for q in trou}
                    for q in trou:
                        s.blocs.pop(q, None)
                    s.blocs.pop(land, None)
                    s.poser(pad, TREMPLIN, {"facing": facing_vers(pad, land)})
                    if heurte(s, pts) is None:
                        trouve = (pad, land, apex, len(pts), len({(x, z) for x, _, z in trou}))
                        break
                    s.blocs.pop(pad, None)
                    for q, b in gardes.items():
                        if b is not None:
                            s.blocs[q] = b
                if trouve:
                    break
            if trouve:
                break
        if trouve:
            pads.append(trouve[:4])
            print(f"  tremplin de la tour {g} : {w(trouve[0])} -> {w(trouve[1])}, apogee {trouve[2]}, vol {trouve[3]} ticks, trou de {trouve[4]} cases")
        else:
            print(f"  tour {g} : aucun tremplin ne passe, la tour garde son echelle seule")
    return pads


def socles(s, interdits):
    voulus = [(11, 0, "bonus_gros"), (24, 22.5, "cristal_petit"), (24, 112.5, "cristal_petit"), (24, 202.5, "cristal_petit"),
              (24, 292.5, "cristal_petit"), (38, 45, "cristal_gros"), (38, 225, "cristal_gros"), (38, 135, "bonus_petit"),
              (38, 315, "bonus_petit")]
    out = []
    for r_, a, typ in voulus:
        x, z = cellule(r_, a)
        pris = None
        for u, v in sorted(((u, v) for u in range(-4, 5) for v in range(-4, 5)), key=lambda t: abs(t[0]) + abs(t[1])):
            for y in (SOL + 1, SOL + 2):
                p = (x + u, y, z + v)
                sous = s.nom((p[0], y - 1, p[2]))
                if sous not in SOLS | {"minecraft:polished_deepslate", "minecraft:deepslate_bricks", "minecraft:deepslate_tiles"}:
                    continue
                if not all(s.nom((p[0], yy, p[2])) == "minecraft:air" for yy in range(y, y + 3)):
                    continue
                if proche(p, interdits, 3) or proche(p, [q for q in out], 6):
                    continue
                pris = p
                break
            if pris:
                break
        assert pris, f"socle {typ} : pas de place pres de {(x, z)}"
        out.append(pris)
        yield {"pos": w(pris), "type": typ}


def construire():
    s = Structure.charger(BASE)
    nettoyer(s)
    tours, ruines = tours_existantes()
    for g in TOURS_RETIREES:
        x0, z0 = tours.pop(g)
        vider_cylindre(s, x0 + 0.5, z0 + 0.5, 5.2, SOL + 1, SOL + 16)
    for g in TOURS_NOUVELLES:
        x0, z0, _ = tour(s, g)
        tours[g] = (x0, z0)
    portes_des_tours(s, tours)
    # La porte nord donnait sur le vide (on n'entre plus par la, on apparait dans les tribunes) : muree, le couloir
    # devient un cul-de-sac sombre ou se cacher
    for x in range(C - 2, C + 2):
        for z in range(0, 5):
            if dist(x, z) < 52:
                for y in range(SOL + 1, SOL + 5):
                    s.poser((x, y, z), "deepslate_bricks")
    print(f"[2] tours : {sorted(tours)}")
    ruines_ouvertes(s, ruines)
    zones = tribunes(s)
    tapis_reseau(s, zones)
    # La Flamme : l'autel du sanctuaire, sans la lanterne qui y etait (la Flamme est la lumiere)
    s.blocs.pop(FLAMME, None)
    pads = tremplins_tours(s, tours)
    reserves = [z["atterrissage"] for z in zones] + [p[0] for p in pads] + [FLAMME]
    murets = couverture(s, zones, reserves)
    lanternes_ruines(s, ruines)
    ancres = ancrages(s, zones, [z["atterrissage"] for z in zones] + [p[1] for p in pads])
    les_socles = list(socles(s, [p[0] for p in pads] + [z["atterrissage"] for z in zones] + [FLAMME]))
    return s, zones, pads, ancres, les_socles, tours, ruines


# ---------------------------------------------------------------------------------------------------------------
# Controles propres aux Tenebres (verif_bruit.py adapte : capteurs Java, laine, atterrissages)

def controles(s, zones, pads):
    err = []
    cmd = sum(1 for b in s.blocs.values() if b.nom in BLOCS_COMMANDE)
    print(f"[controle] blocs de commande : {cmd}")
    if cmd:
        err.append(f"{cmd} blocs de commande")
    for p in s.chercher("sculk_shrieker"):
        if s.get(p).props.get("can_summon") != "false":
            err.append(f"hurleur qui appelle le Warden {w(p)}")
    capteurs = s.chercher(S_CAPTEUR)
    print(f"[controle] points d'ecoute (capteurs) : {len(capteurs)}")
    if len(capteurs) < 79:
        err.append(f"seulement {len(capteurs)} capteurs")
    muet = {(x, z) for (x, y, z), b in s.blocs.items() if (b.nom == S_TAPIS and y == SOL + 1) or (b.nom == S_LAINE and y == SOL)}
    autour = {(x, z) for x in range(C - 21, C + 21) for z in range(C - 21, C + 21) if 16 <= dist(x, z) < 20}
    for z in zones:
        dep = (z["atterrissage"][0], z["atterrissage"][2])
        vus, file = {dep}, deque([dep])
        while file:
            x, zz = file.popleft()
            for q in ((x + 1, zz), (x - 1, zz), (x, zz + 1), (x, zz - 1), (x + 1, zz + 1), (x - 1, zz - 1), (x + 1, zz - 1), (x - 1, zz + 1)):
                if q in muet and q not in vus:
                    vus.add(q)
                    file.append(q)
        arrive = bool(vus & autour)
        print(f"[controle] chemin muet de l'atterrissage {z['cote']} au sanctuaire : {'oui' if arrive else 'NON'} ({len(vus)} cases)")
        if not arrive:
            err.append(f"atterrissage {z['cote']} sans chemin muet")
    lumieres = len(s.chercher(S_LANT, "lantern"))
    print(f"[controle] lanternes : {lumieres}")
    if lumieres < 30:
        err.append("trop peu de lanternes")
    return err


def lancer(*args):
    print("\n$ python " + " ".join(str(a) for a in args), flush=True)
    r = subprocess.run([sys.executable, *[str(a) for a in args]], cwd=SCRIPTS)
    return r.returncode


def verifier(nbt, positions, zones, pads, les_socles):
    codes = {}
    # verif_bruit.py lit toute donnee de bloc comme celle d'un bloc de commande : les panneaux et bannieres des tribunes
    # (habiller_zone) la font tomber. Elle relit donc une copie ou seules les donnees de blocs de commande restent.
    with tempfile.TemporaryDirectory() as tmp:
        copie = Structure.charger(nbt)
        for b in copie.blocs.values():
            if b.nbt is not None and b.nom not in BLOCS_COMMANDE:
                b.nbt = None
        copie.sauver(Path(tmp) / "bruit.nbt")
        codes["bruit"] = lancer(SCRIPTS / "verif_bruit.py", Path(tmp) / "bruit.nbt", SOL)
    # verif_acces depuis chaque atterrissage : sanctuaire, Flamme, socles, autres atterrissages, sommets des tours a tremplin
    cibles = {"Flamme": list(FLAMME), "sanctuaire": [C + 3, SOL + 3, C + 3]}
    for i, z in enumerate(zones):
        cibles[f"atterrissage {z['cote']}"] = list(z["atterrissage"])
    for i, so in enumerate(les_socles):
        cibles[f"socle {i + 1} {so['type']}"] = list(l(so["pos"]))
    for i, p in enumerate(pads):
        cibles[f"sommet de tour {i + 1}"] = list(p[1])
    with tempfile.TemporaryDirectory() as tmp:
        for z in zones:
            conf = Path(tmp) / f"acces_{z['cote']}.json"
            conf.write_text(json.dumps({"sol": SOL, "depart": list(z["atterrissage"]), "cibles": cibles}), encoding="utf-8")
            codes[f"acces {z['cote']}"] = lancer(SCRIPTS / "verif_acces.py", nbt, conf)
        # Zones sures : depuis tout sol praticable (toits du rempart compris), pas seulement depuis les atterrissages
        conf = json.loads(Path(positions).read_text(encoding="utf-8"))
        conf.pop("departs", None)
        large = Path(tmp) / "zones_sures.json"
        large.write_text(json.dumps(conf), encoding="utf-8")
        codes["zones sures"] = lancer(SCRIPTS / "verif_zones_sures.py", nbt, large)
    codes["ancrages"] = lancer(SCRIPTS / "verif_ancrages.py", nbt, positions)
    return codes


# ---------------------------------------------------------------------------------------------------------------
# Sorties

def ecrire_captures(zones):
    """Les poses RouteShot (monde) : vue d'ensemble sous le dome, tribune vue de dedans et de l'arene, sanctuaire, hauteur
    de joueur, et la passe Panne (controle-routeshot.sh)."""
    lignes = ["# [claude-build] poses RouteShot des Tenebres (arene_pvp_tenebres.py) : nom x y z yaw pitch [heure]",
              "# a prendre avec dimension=interregne:arene_tenebres, en premiere personne : .claude/oneshot/arenes-gameplay/controle-routeshot.sh",
              "# Le dome est ferme : les vues d'ensemble sont prises dedans, sous la voute (plafond vers y 106-109).",
              "# Poses zone-*-dedans : dans la zone, oeil a sol + 1,5 (pieds sous le sol de la zone, sinon la zone repousse le",
              "# spectateur), face au guichetier.",
              "ensemble-interieur -35.5 104.5 0.5 -90.8 24.9 18000",
              "ensemble-interieur-sud-ouest -25.5 105.5 15.5 -121.3 30.4",
              "ensemble-sud 0 104 38 180 30"]
    for z in zones:
        lignes.append(pose_dedans(z, ORIGINE, f"zone-{z['cote']}-dedans"))
        lnd = w(z["atterrissage"])
        lignes.append(f"zone-{z['cote']}-vue-arene {lnd[0] + 0.5} {lnd[1] + 1.6} {lnd[2] + 0.5} {(z['angle'] + 180 + 180) % 360 - 180} -25")
    lignes += ["sanctuaire-flamme 0 93.6 -9 0 15", "joueur-cour 18 88.7 18 135 0", "joueur-ruines -20 88.6 10 -60 0",
               "joueur-tour 23 88.6 -30 -150 -10"]
    # Passe de capture du gimmick declenche : les poses qui commencent par le prefixe
    lignes += ["# Panne tenue active (10 min) : lumieres coupees, Obscurite sur le spectateur qui a rejoint, flamme apparue au sanctuaire,",
               "# ondes de bruit relancees toutes les 20 s devant le spectateur",
               "#! passe|panne|panne-|oui|blackoutDuration=600|arene dev evenement panne actif;arene dev gimmick flamme;"
               "arene dev gimmick onde|arene dev gimmick onde|400",
               "panne-joueur-cour 18 88.7 18 135 0 18000",
               "panne-joueur-ruines -20 88.6 10 -60 0",
               "panne-sanctuaire-flamme 0 93.6 -9 0 15",
               "panne-ensemble-interieur -35.5 104.5 0.5 -90.8 24.9"]
    CAPTURES.mkdir(parents=True, exist_ok=True)
    (CAPTURES / f"{ARENE}.txt").write_text("\n".join(lignes) + "\n", encoding="utf-8", newline="\n")


# Coffres surgis du sol (arene fermee, retours 3), coordonnees monde : sol plein 3x3, hors pieges ; controles
# par /arene verifier.
ZONES_LARGAGE = [[-41, 87, -5], [15, 87, 39], [25, 87, -32]]


def main():
    s, zones, pads, ancres, les_socles, tours, ruines = construire()
    err = controles(s, zones, pads)
    nbt = EXPORTS / f"{ARENE}_pvp.nbt"
    s.sauver(nbt)
    capteurs = s.chercher(S_CAPTEUR)
    zones_json = [zone_json(z, ORIGINE) for z in zones]
    positions = {
        "origine": list(ORIGINE.o),
        "apparitions": [{"cote": z["cote"], "pos": w(z["apparition"]), "angle": z["angle"]} for z in zones],
        "guichets": [{"cote": z["cote"], "pos": w(z["guichet"]), "angle": z["angle_guichet"]} for z in zones],
        "zonesSures": zones_json,
        "tremplins": [{"pos": w(p), "atterrissage": w(t), "apogee": a} for p, t, a, _ in pads],
        "socles": les_socles,
        "zonesLargage": ZONES_LARGAGE,
        "equipement": [{"case": "barre:7", "pile": {"id": "donjon:grappin"}}],
        "gimmick": {"type": "tenebres", "capteurs": [w(p) for p in capteurs], "sanctuaire": w((C, SOL + 3, C))},
        "objectifs": [{"id": "flamme", "type": "porteur", "positions": [w(FLAMME)], "objet": "interregne:arena_flame",
                       "auDepart": False, "points": 0}],
        "ancrages": [w(p) for p in ancres],
        "vueMort": [0, 124, 0],
        "mortSous": 60,
        "sol": 86,
        # Pour verif_zones_sures.py et verif_ancrages.py (arene_pvp_json.py ne recopie que ses champs)
        "zones": [{"de": z["de"], "a": z["a"]} for z in zones_json],
        "saut": 4,
        "marge": 6,
        "minimum": 12,
        "portee": 25,
        "couverture": 0.85,
        "atterrissages": [w(z["atterrissage"]) for z in zones],
        "departs": [w(z["atterrissage"]) for z in zones],
        "cibles": {"Flamme": w(FLAMME), **{f"socle {i + 1}": so["pos"] for i, so in enumerate(les_socles)}},
    }
    chemin = ecrire_positions(ARENE, positions)
    ecrire_captures(zones)
    print(f"\necrit {nbt} ({len(s.blocs)} blocs), {chemin}, {CAPTURES / (ARENE + '.txt')}")
    print(f"zones {len(zones)}, tremplins de tour {len(pads)}, socles {len(les_socles)}, ancrages {len(ancres)}, points d'ecoute {len(capteurs)}")
    if "--sans-verif" in sys.argv:
        sys.exit(1 if err else 0)
    codes = verifier(nbt, chemin, zones, pads, les_socles)
    print("\n=== BILAN ===")
    for e in err:
        print("  PROBLEME :", e)
    for nom, code in codes.items():
        print(f"  {nom} : {'vert' if code == 0 else 'ROUGE'}")
    ok = not err and all(c == 0 for c in codes.values())
    print("RESULTAT :", "Tenebres pretes" if ok else "A CORRIGER")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
