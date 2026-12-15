# [claude-build]
"""Arene Les Portes reconstruite autour de son gimmick (chantier arenes-gameplay, conception 4.5) : ne jamais perdre sa vitesse.

Base : atelier/exports/portes.nbt, l'export valide (portes.py le reproduit a l'identique, verifie par compare_nbt.py).
Ce que ce script change, sans rien lire ni ecrire d'une save locale :
  - les 16 portails passent en Java (PortesGimmick) : la chaine de blocs de commande est decodee (entree, arrivee,
    orientation, cadre) puis retiree ;
  - 4 zones sures en hauteur (Y98), balcons fermes taillees dans le rempart (le nord dans le haut de la porte
    monumentale), sortie par tremplin vers un salon ;
  - 6 cadres de Porte doree (4 dans les salons des diagonales, 2 dans le carrefour), le saut au-dessus du carrefour ;
  - 8 tremplins dans l'arene : 4 dans un portail de salon, 2 dans un portail du carrefour (combo vitesse + portail),
    2 vers le sommet d'une tour ;
  - 2 pieges a console (ressort du carrefour, flechettes de la porte nord) ;
  - les ancrages du grappin, les socles et les zones de largage replaces.
Sorties : atelier/exports/portes_pvp.nbt, atelier/exports/portes_pvp_positions.json (monde), atelier/exports/
portes_pvp_cibles.json (verifications), mod/tools/captures-arenes/portes.txt (poses RouteShot).
Puis : arene_pvp_json.py portes, et les verifications (voir la fin de ce fichier, --verifier).
  python arene_pvp_portes.py [--verifier]
"""
import json
import math
import re
import subprocess
import sys
import tempfile
from pathlib import Path

from arene_pvp_commun import (ANCRAGE, CAPTURES, CONSOLE, EXPORTS, TREMPLIN, Origine, Structure, balcon, ecrire_json, ecrire_positions,
                              est_passable, est_support, habiller_zone, palette_balcon, pose_dedans, retirer_blocs_commande, theme_zone,
                              zone_json)

ICI = Path(__file__).resolve().parent
BASE = EXPORTS / "portes.nbt"
SORTIE = EXPORTS / "portes_pvp.nbt"
# Les fichiers de cibles des verifications se refont a chaque passage : hors du depot
CIBLES = Path(tempfile.gettempdir()) / "arene_portes_pvp_cibles.json"
ACCES = Path(tempfile.gettempdir()) / "arene_portes_pvp_acces.json"
O = Origine(-52, 68, -52)
SOL = 18                      # sol de l'arene (structure) : les pieds a SOL + 1, Y87 dans le monde
C = 52
CEN = 52.0
PORTE_DOREE = "interregne:arena_golden_door"
DORE_FERME = {"ouverte": "false"}
FRICTION = 0.6                # bloc ordinaire sous un tremplin
APOGEE_PORTE = 14              # saut de la Porte doree au-dessus du carrefour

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


DECOR = {"minecraft:polished_blackstone_bricks", "minecraft:oak_leaves", "minecraft:oak_log", "minecraft:bookshelf", "minecraft:amethyst_block",
         "minecraft:bone_block", "minecraft:blue_ice", "minecraft:quartz_block", "minecraft:smooth_sandstone", "minecraft:end_stone"}


def degager(cx, cz, r, h=7, y0=SOL + 1):
    """Retire le decor des salons (cones, amas, arbres, rayons, rochers) autour d'un point : jamais les murs."""
    n = 0
    for x in range(math.floor(cx - r), math.floor(cx + r) + 1):
        for z in range(math.floor(cz - r), math.floor(cz + r) + 1):
            for y in range(y0, y0 + h):
                if s.nom((x, y, z)) in DECOR:
                    s.poser((x, y, z), "air")
                    n += 1
    return n


s = Structure.charger(BASE)
print(f"base {BASE.name} : {len(s.blocs)} blocs, taille {s.taille}")

# ====================================================================== 1. portails : decodes depuis la chaine de commandes
COULEURS = {"red": 0xFF1A1A, "orange": 0xFF8C0D, "yellow": 0xFFE61A, "lime": 0x66FF1A, "cyan": 0x1AE6E6, "blue": 0x264DFF, "purple": 0xA626FF,
            "pink": 0xFF73BF}
TP = re.compile(r"execute positioned ~(-?\d+) ~(-?\d+) ~(-?\d+) align xyz as @a\[dx=(\d),dy=2,dz=(\d),gamemode=!spectator\] positioned "
                r"~(-?[\d.]+) ~(-?\d+) ~(-?[\d.]+) run tp @s ~ ~ ~ (-?\d+) 0")
portails = []
for p, b in s.blocs.items():
    if b.nbt is None or "Command" not in b.nbt:
        continue
    m = TP.match(str(b.nbt["Command"]))
    if not m:
        continue
    g = m.groups()
    o = (p[0] + int(g[0]), p[1] + int(g[1]), p[2] + int(g[2]))
    arr = (o[0] + float(g[5]), o[1] + int(g[6]), o[2] + float(g[7]))
    couleur = s.nom((o[0], o[1] - 1, o[2])).split(":")[1].replace("_concrete", "")
    portails.append({"o": o, "dx": int(g[3]), "dz": int(g[4]), "arrivee": arr, "yaw": int(g[8]), "couleur": couleur})
portails.sort(key=lambda q: (list(COULEURS).index(q["couleur"]), q["o"]))
assert len(portails) == 16, len(portails)
for q in portails:
    ox, oy, oz = q["o"]
    bloc = f"minecraft:{q['couleur']}_concrete"
    q["cadre"] = sorted(p for p in s.chercher(bloc) if abs(p[0] - ox) <= 3 and abs(p[2] - oz) <= 3 and oy - 1 <= p[1] <= oy + 3)
    q["lieu"] = "tour" if oy > SOL + 2 else ("carrefour" if dist(ox, oz) < 16 else "salon")
# Chaque portail recoit l'arrivee de l'autre de sa paire (la commande d'un portail envoie devant son jumeau)
for q in portails:
    autre = next(r for r in portails if r["couleur"] == q["couleur"] and r is not q)
    q["jumeau"] = autre
print(f"[1] {len(portails)} portails decodes, cadres de {min(len(q['cadre']) for q in portails)} a {max(len(q['cadre']) for q in portails)} blocs")
n_cmd = retirer_blocs_commande(s)
print(f"    blocs de commande retires : {n_cmd}")
assert not s.chercher("command_block", "chain_command_block", "repeating_command_block")


def ouverture(q):
    """Les cases de l'ouverture d'un portail (2 de large, 3 de haut)."""
    ox, oy, oz = q["o"]
    return [(ox + i, oy + k, oz + j) for i in range(q["dx"] + 1) for j in range(q["dz"] + 1) for k in range(3)]


def face(q):
    """Le devant d'un portail : d'ou l'on arrive quand on en sort (l'arrivee de son jumeau est devant lui)."""
    ax, _, az = q["jumeau"]["arrivee"]
    ox, _, oz = q["o"]
    if q["dx"]:
        return (0, 1 if az > oz + .5 else -1)
    return (1 if ax > ox + .5 else -1, 0)


def centre_ouverture(q):
    ox, oy, oz = q["o"]
    return (ox + (q["dx"] + 1) / 2, oy, oz + (q["dz"] + 1) / 2)


# ====================================================================== 2. physique d'un tremplin (portage de LaunchArc.java)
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


def plein(p):
    """Bloc qui arrete un corps (conservateur : tout ce qui n'est pas passable est un cube plein)."""
    return not est_passable(s.nom(p))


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


def arc_ok(nom, depart, arrivee, apex, verifier_arrivee=True, ignorer=()):
    sx, sy, sz = depart
    tx, ty, tz = arrivee[0] + .5, arrivee[1], arrivee[2] + .5
    vx, vy, vz, ticks, capped = solve(sx, sy, sz, tx, ty, tz, apex)
    ok = True
    if capped:
        err(f"{nom} : vitesse plafonnee, le saut tombera court")
        ok = False
    pts = path(sx, sy, sz, vx, vy, vz, ticks)
    h = heurte(pts)
    while h and h[1] not in ignorer and s.nom(h[1]) in DECOR:
        # Le decor d'un salon (cone, arbre, amas) sur la trajectoire part : jamais un mur
        s.poser(h[1], "air")
        h = heurte(pts)
    if h and h[1] not in ignorer:
        err(f"{nom} : l'arc heurte {s.nom(h[1])} en {w(h[1])} (tick {h[0]})")
        ok = False
    if verifier_arrivee:
        a = tuple(arrivee)
        degager(a[0] + .5, a[2] + .5, 1.6, h=3)
        if not est_support(s.nom((a[0], a[1] - 1, a[2]))) or plein(a) or plein((a[0], a[1] + 1, a[2])):
            err(f"{nom} : atterrissage {w(a)} sans sol ou bouche ({s.nom((a[0], a[1] - 1, a[2]))}, {s.nom(a)})")
            ok = False
    return ok, (vx, vy, vz, ticks, max(p[1] for p in pts))


# ====================================================================== 3. zones sures : 4 balcons dans le rempart, Y98
PAL = palette_balcon("minecraft:purpur_block", "minecraft:end_stone_bricks", "minecraft:purpur_block", "minecraft:glass",
                     "minecraft:smooth_quartz", "minecraft:lantern")
# Habillage (arene_pvp_commun.habiller_zone) : balcon de l'End, plafond de froglight nacree, montants de purpur, comptoir
# de quartz, amethyste, balise sur socle d'emeraude
THEME = theme_zone(lumiere=("minecraft:pearlescent_froglight", {"axis": "y"}), montant=("minecraft:purpur_pillar", {"axis": "y"}),
                   comptoir="minecraft:smooth_quartz", comptoir_dalle="minecraft:smooth_quartz_slab", bois="warped",
                   socle_balise="minecraft:emerald_block", deco=("minecraft:amethyst_cluster", {"facing": "up", "waterlogged": "false"}))
HB = SOL + 12                  # 30 : les pieds dans le balcon, Y98 dans le monde
# cote : (seuil, atterrissage visé dans le salon devant, apogee)
BALCONS = {
    "est": ((C + 43, HB, C), (C + 32, SOL + 1, C), 2),
    "ouest": ((C - 1 - 43, HB, C), (C - 1 - 32, SOL + 1, C), 2),
    "sud": ((C, HB, C + 43), (C, SOL + 1, C + 32), 2),
    "nord": ((C - 1, HB, C - 1 - 43), (C - 1, SOL + 1, C - 1 - 32), 2),
}
zones = []
for cote, (seuil, att, apex) in BALCONS.items():
    z = balcon(s, cote, seuil, PAL, largeur=7, profondeur=6, hauteur=4, sortie="tremplin", atterrissage=att, apogee=apex,
               tremplin_niveau="pieds")
    # L'ouverture sur toute la hauteur : un 1 x 2 couperait l'arc (le saut part de la dalle et monte en franchissant le seuil)
    dx, dz = {"est": (1, 0), "ouest": (-1, 0), "sud": (0, 1), "nord": (0, -1)}[cote]
    for haut in range(4):
        s.poser((seuil[0] - dx, HB + haut, seuil[2] - dz), "air")
    habiller_zone(s, z, THEME)
    zones.append(z)
print(f"[3] {len(zones)} balcons")

# ====================================================================== 4. Portes dorees : 4 salons des diagonales, 2 dans le carrefour
# (r, angle) du passage ; l'axe lateral du cadre est tangent au cercle : on la franchit en allant vers le centre ou en en sortant
PORTES_DOREES = [(27, 45), (27, 135), (27, 225), (27, 315), (12.5, 0), (12.5, 180)]
portes = []
for r, a in PORTES_DOREES:
    x, z = cellule(r, a)
    p = (x, SOL + 1, z)
    degager(x + .5, z + .5, 4.5, h=9)
    # Tangente au cercle, arrondie a un axe : un cadre droit
    t = (-math.sin(math.radians(a)), math.cos(math.radians(a)))
    lat = (1, 0) if abs(t[0]) >= abs(t[1]) else (0, 1)
    rad = (lat[1], lat[0])
    cadre = []
    for l in range(-2, 3):
        for h in range(0, 5):
            q = (x + lat[0] * l, SOL + 1 + h, z + lat[1] * l)
            if abs(l) == 2 or h == 4:
                s.poser(q, PORTE_DOREE, DORE_FERME)
                cadre.append(q)
            else:
                s.poser(q, "air")
        for k in (-1, 1):                              # devant et derriere le cadre, le passage reste libre
            for h in range(0, 4):
                q = (x + lat[0] * l + rad[0] * k, SOL + 1 + h, z + lat[1] * l + rad[1] * k)
                if not s.nom(q).endswith("_concrete"):
                    s.poser(q, "air")
    # Sol plein sous le passage
    for l in range(-2, 3):
        for k in (-1, 0, 1):
            q = (x + lat[0] * l + rad[0] * k, SOL, z + lat[1] * l + rad[1] * k)
            if not est_support(s.nom(q)):
                s.poser(q, "minecraft:smooth_quartz")
    # Le saut : au-dessus du carrefour (du cote de la porte pour un salon, de l'autre cote pour le carrefour)
    if r > 16:
        cible = cellule(7, a)
    else:
        cible = cellule(7, a + 180)
    portes.append({"pos": p, "angle": a, "cadre": cadre, "saut": (cible[0], SOL + 1, cible[1])})
print(f"[4] {len(portes)} Portes dorees")

# ====================================================================== 5. tremplins dans l'arene
tremplins = []


def poser_tremplin(p, arrivee, apex, nom):
    degager(p[0] + .5, p[2] + .5, 2.2, h=4)
    s.poser(p, TREMPLIN)
    s.poser((p[0], p[1] + 1, p[2]), "air")
    s.poser((p[0], p[1] + 2, p[2]), "air")
    if not est_support(s.nom((p[0], p[1] - 1, p[2]))):
        s.poser((p[0], p[1] - 1, p[2]), "minecraft:purpur_block")
    tremplins.append({"pos": p, "atterrissage": arrivee, "apogee": apex, "nom": nom})


def combo(q, recul, avance, apex, nom):
    """Un tremplin derriere un portail (cote oppose a son devant), qui lance a travers l'ouverture : on y entre lance."""
    fx, fz = face(q)
    cx, cy, cz = centre_ouverture(q)
    # La case de l'ouverture la plus proche du centre de l'ouverture
    ox, oy, oz = q["o"]
    px, pz = (ox, oz) if True else None
    pad = (math.floor(cx - fx * recul - (0.5 if q["dx"] else 0)), SOL + 1, math.floor(cz - fz * recul - (0.5 if q["dz"] else 0)))
    arrivee = (math.floor(cx + fx * avance - (0.5 if q["dx"] else 0)), SOL + 1, math.floor(cz + fz * avance - (0.5 if q["dz"] else 0)))
    poser_tremplin(pad, arrivee, apex, nom)


par_lieu = {}
for q in portails:
    par_lieu.setdefault((q["couleur"], q["lieu"]), []).append(q)


def salon_de(q):
    return round(ang(*[q["o"][0], q["o"][2]]) / 45) % 8


# 4 combos de salon (une couleur chacun) : Forge (rouge), Bibliotheque (jaune), Glacier (orange), Desert (vert)
for couleur, salon in (("red", 0), ("yellow", 2), ("orange", 5), ("lime", 7)):
    q = next(q for q in portails if q["couleur"] == couleur and q["lieu"] == "salon" and salon_de(q) == salon)
    combo(q, 6, 2, 0.6, f"combo {couleur}")
# 2 combos du carrefour : cyan (tour sud-est), violet (tour nord-ouest)
for couleur in ("cyan", "purple"):
    q = next(q for q in portails if q["couleur"] == couleur and q["lieu"] == "carrefour")
    combo(q, 4, 2, 0.6, f"combo {couleur}")


# 2 tremplins de l'anneau vers le sommet d'une tour : sud-est (22,5) et nord-ouest (202,5)
def sommet_tour(g):
    x0, z0 = cellule(39, g)
    return x0, z0, SOL + 13


def essai_arc(depart, arrivee, apex):
    """Sans rien changer : l'arc passe-t-il (decor compris comme obstacle) ?"""
    sx, sy, sz = depart
    vx, vy, vz, ticks, capped = solve(sx, sy, sz, arrivee[0] + .5, arrivee[1], arrivee[2] + .5, apex)
    if capped:
        return False
    h = heurte(path(sx, sy, sz, vx, vy, vz, ticks))
    return h is None or s.nom(h[1]) in DECOR


for g in (22.5, 202.5):
    x0, z0, yt = sommet_tour(g)
    # L'atterrissage au centre du sommet ; le tremplin dans l'anneau, le plus pres possible qui passe au-dessus du mur
    arrivee = (x0, yt + 1, z0)
    trouve = None
    for r_ in (45, 46, 44):
        for da in (16, -16, 18, -18, 20, -20, 22, -22, 24, -24):
            pr = cellule(r_, g + da)
            pad = (pr[0], SOL + 1, pr[1])
            if s.nom(pad) != "minecraft:air" or not est_support(s.nom((pad[0], SOL, pad[2]))):
                continue
            for apex in (5, 6, 7, 8):
                if essai_arc(pied_tremplin(pad), arrivee, apex):
                    trouve = (pad, apex)
                    break
            if trouve:
                break
        if trouve:
            break
    if not trouve:
        err(f"aucun tremplin vers la tour {g}")
        continue
    poser_tremplin(trouve[0], arrivee, trouve[1], f"tour {g}")
print(f"[5] {len(tremplins)} tremplins dans l'arene")

# ====================================================================== 6. pieges a console
pieges = []


def console(p, regard):
    s.poser(p, CONSOLE, {"facing": regard, "pret": "true"})
    s.poser((p[0], p[1] + 1, p[2]), "air")
    if not est_support(s.nom((p[0], p[1] - 1, p[2]))):
        s.poser((p[0], p[1] - 1, p[2]), "minecraft:purpur_block")
    return p


# Ressort du carrefour : tout ce qui se tient autour du monument est jete en l'air (tout le monde, tireur compris)
r_cons = [console((C + 13, SOL + 1, C + 4), "west"), console((C - 14, SOL + 1, C - 5), "east")]
pieges.append({"id": "ressort_carrefour", "type": "ressort", "consoles": r_cons,
               "volume": {"de": (C - 6, SOL + 1, C - 6), "a": (C + 5, SOL + 2, C + 5)}})
# Flechettes dans le passage de la porte nord (qui ouvre sur le vide) : consoles de part et d'autre, dans l'anneau
f_cons = [console((C - 12, SOL + 1, C - 42), "north"), console((C + 11, SOL + 1, C - 42), "north")]
pieges.append({"id": "flechettes_porte_nord", "type": "flechettes", "consoles": f_cons,
               "volume": {"de": (C - 5, SOL + 1, 0), "a": (C + 4, SOL + 3, 7)}})
print(f"[6] {len(pieges)} pieges, {sum(len(p['consoles']) for p in pieges)} consoles")

# ====================================================================== 7. ancrages du grappin
ancrages = []


def ancrer(p, socle=False):
    """Un ancrage ; sur le haut d'un mur, monte sur un pilier d'un bloc : vu d'en bas, le bord du mur le cacherait."""
    if socle:
        s.poser(p, "minecraft:purpur_pillar", {"axis": "y"})
        p = (p[0], p[1] + 1, p[2])
    s.poser(p, ANCRAGE)
    ancrages.append(p)


MURS = SOL + 7
for k in range(8):                                     # sommets des cloisons entre salons, a mi-profondeur
    x, z = cellule(29, 22.5 + 45 * k)
    for dx_ in (0, 1, -1):
        for dz_ in (0, 1, -1):
            if s.nom((x + dx_, MURS, z + dz_)) == "minecraft:purpur_block":
                ancrer((x + dx_, MURS + 1, z + dz_), socle=True)
                break
        else:
            continue
        break
for a in (0, 90, 180, 270):                            # au-dessus des portes de l'anneau interieur
    x, z = cellule(17, a)
    ancrer((x, MURS + 1, z), socle=True)
for g in (22.5, 112.5, 202.5, 292.5):                  # sur le mur du sommet de chaque tour, cote centre
    x0, z0, yt = sommet_tour(g)
    x, z = cellule(39 - 4.1, g)
    ancrer((x, yt + 4, z))
ancrer((C, SOL + 10, C))                               # sur le monument du carrefour


def pres_zone(p, marge=6.5):
    for z in zones:
        de, a = z["de"], z["a"]
        d = math.dist(p, tuple(min(max(p[i], min(de[i], a[i])), max(de[i], a[i])) for i in range(3)))
        if d < marge:
            return True
    return False


for k in range(24):                                    # sur le haut du mur de l'anneau, tout autour (hors abords des balcons)
    x, z = cellule(39, 7.5 + 15 * k)
    p = (x, MURS + 1, z)
    if s.nom((x, MURS, z)) == "minecraft:purpur_block" and s.nom(p) == "minecraft:air" and not pres_zone(p)             and all(math.dist(p, q) >= 8 for q in ancrages):
        ancrer(p, socle=True)
for q in portails:                                     # au-dessus de chaque portail de salon : on s'y pend, on se laisse tomber dedans
    if q["lieu"] == "salon":
        ox, oy, oz = q["o"]
        p = (ox - (1 if q["dx"] else 0), oy + 4, oz - (1 if q["dz"] else 0))
        if s.nom(p) == "minecraft:air":
            ancrer(p)
for k in range(24):                                    # dans la face du rempart, tout autour (hors abords des balcons)
    a = 15 * k
    x, z = cellule(48.3, a)
    p = (x, SOL + 11, z)
    if s.nom(p) == "minecraft:end_stone_bricks" and not pres_zone(p) and all(math.dist(p, q) >= 8 for q in ancrages):
        ancrer(p)
print(f"[7] {len(ancrages)} ancrages")

# ====================================================================== 8. socles et zones de largage
SOCLES = [("bonus_gros", (C + 2, SOL + 1, C + 3)),
          ("cristal_petit", cellule(30, 340)), ("cristal_petit", cellule(30, 160)), ("cristal_petit", cellule(30, 250)),
          ("cristal_gros", cellule(30, 70)), ("bonus_petit", cellule(22, 290)), ("cristal_petit", cellule(44, 110)),
          ("cristal_petit", cellule(44, 290))]
def place_libre(p, rayon=4):
    """La case la plus proche ou poser un socle : de l'air sur un sol plein, a 3 blocs de tout tremplin, console, portail."""
    obst = [t["pos"] for t in tremplins] + [z["tremplin"] for z in zones] + [c for pg in pieges for c in pg["consoles"]] +            [c for q in portails for c in ouverture(q)] + [c for d in portes for c in d["cadre"]]
    best = None
    for dx_ in range(-rayon, rayon + 1):
        for dz_ in range(-rayon, rayon + 1):
            q = (p[0] + dx_, p[1], p[2] + dz_)
            if plein(q) or plein((q[0], q[1] + 1, q[2])) or not est_support(s.nom((q[0], q[1] - 1, q[2]))):
                continue
            if any(math.dist((q[0], q[1], q[2]), b) < 3.2 for b in obst):
                continue
            d = abs(dx_) + abs(dz_)
            if best is None or d < best[0]:
                best = (d, q)
    if best is None:
        err(f"aucune place pour un socle pres de {w(p)}")
        return p
    return best[1]


socles = []
for typ, p in SOCLES:
    if len(p) == 2:
        p = (p[0], SOL + 1, p[1])
    socles.append((typ, place_libre(p)))
# Sommets des deux tours sans tremplin : un petit bonus pour qui y monte par le portail ou le grappin
for g in (112.5, 292.5):
    x0, z0, yt = sommet_tour(g)
    socles.append(("bonus_petit", place_libre((x0, yt + 1, z0), 2)))
largage = [(C - 30 - 1, SOL + 1, C + 2), (C + 31, SOL + 1, C - 3), (C + 1, SOL + 1, C - 27)]

# ====================================================================== 9. controles
print("[9] controles")


def libre2(p):
    return not plein(p) and not plein((p[0], p[1] + 1, p[2]))


def appui(p):
    return est_support(s.nom((p[0], p[1] - 1, p[2])))


# Arcs des balcons
for z in zones:
    t = z["tremplin"]
    ok, info = arc_ok(f"balcon {z['cote']}", pied_tremplin(t), z["atterrissage"], z["apogee"])
    print(f"   balcon {z['cote']} : apparition {w(z['apparition'])}, tremplin {w(t)} -> {w(z['atterrissage'])}, "
          f"vitesse {info[0]:.2f} {info[1]:.2f} {info[2]:.2f}, sommet Y{info[4] + O.o[1]:.1f}")
    for cle in ("apparition", "guichet"):
        if not (appui(z[cle]) and libre2(z[cle])):
            err(f"balcon {z['cote']} : {cle} {w(z[cle])} mal pose")
# Arcs des tremplins (ceux d'un combo passent par l'ouverture du portail : elle est libre)
for t in tremplins:
    ok, info = arc_ok(t["nom"], pied_tremplin(t["pos"]), t["atterrissage"], t["apogee"])
    print(f"   {t['nom']} : {w(t['pos'])} -> {w(t['atterrissage'])}, vitesse {math.hypot(info[0], info[2]):.2f}, sommet Y{info[4] + O.o[1]:.1f}")
# Le saut de chaque Porte doree, depuis le passage
for d in portes:
    ok, info = arc_ok(f"Porte doree {d['angle']}", (d["pos"][0] + .5, d["pos"][1], d["pos"][2] + .5), d["saut"], APOGEE_PORTE,
                      ignorer=set(d["cadre"]))
    print(f"   Porte doree {d['angle']} {w(d['pos'])} -> {w(d['saut'])}, vitesse {math.hypot(info[0], info[2]):.2f}, sommet Y{info[4] + O.o[1]:.1f}")
# Les portails comme les relisait verif_portes.py (qui ne lit que la chaine de blocs de commande, retiree ici) :
# 8 couleurs de 2, chaque arrivee devant le jumeau (5,5 blocs au plus), jamais sur une ouverture
paires = {}
for q in portails:
    paires[q["couleur"]] = paires.get(q["couleur"], 0) + 1
if len(paires) != 8 or set(paires.values()) != {2}:
    err(f"portails mal apparies : {paires}")
for q in portails:
    j = q["jumeau"]
    if math.dist(q["arrivee"], j["o"]) > 5.5:
        err(f"{q['couleur']} : l'arrivee {q['arrivee']} n'est pas devant le jumeau {j['o']}")
    a = q["arrivee"]
    for r in portails:
        ox, oy, oz = r["o"]
        if ox - .5 <= a[0] <= ox + r["dx"] + 1.5 and oz - .5 <= a[2] <= oz + r["dz"] + 1.5 and oy - 1 <= a[1] <= oy + 2:
            err(f"arrivee {a} sur le portail {r['couleur']} {r['o']}")
# Arrivees des portails : libres, sur un sol
for q in portails:
    ax, ay, az = q["arrivee"]
    for p in {(math.floor(ax - .3), ay, math.floor(az - .3)), (math.floor(ax + .29), ay, math.floor(az + .29))}:
        if not libre2(p) or not appui(p):
            err(f"arrivee du portail {q['couleur']} {q['lieu']} {w(p)} bouchee ou sans sol")
    for c in ouverture(q):
        if plein(c):
            err(f"ouverture {q['couleur']} {w(c)} bouchee par {s.nom(c)}")


# Distances : socles a 3 blocs au moins d'un tremplin, d'une console, d'un portail, d'une Porte doree
def d3(a, b):
    return math.dist((a[0] + .5, a[1], a[2] + .5), (b[0] + .5, b[1], b[2] + .5))


obstacles = [("tremplin", t["pos"]) for t in tremplins] + [("tremplin", z["tremplin"]) for z in zones] + \
            [("console", c) for p in pieges for c in p["consoles"]] + [("portail", c) for q in portails for c in ouverture(q)] + \
            [("porte doree", c) for d in portes for c in d["cadre"]]
for typ, p in socles:
    if plein(p) or not appui(p):
        err(f"socle {typ} {w(p)} : pas d'air ou rien dessous ({s.nom(p)}, {s.nom((p[0], p[1] - 1, p[2]))})")
    for quoi, b in obstacles:
        if d3(p, b) < 3:
            err(f"socle {typ} {w(p)} a {d3(p, b):.1f} d'un {quoi} {w(b)}")
            break
for p in largage:
    for y in range(p[1], s.taille[1]):
        if plein((p[0], y, p[2])):
            err(f"zone de largage {w(p)} : ciel bouche en {w((p[0], y, p[2]))}")
            break
# Ancrages : jamais au-dessus d'un atterrissage de tremplin, jamais a 6 blocs d'une zone (verif_zones_sures le refait)
atterrissages = [z["atterrissage"] for z in zones] + [t["atterrissage"] for t in tremplins] + [d["saut"] for d in portes]
for a in ancrages:
    for t in atterrissages:
        if abs(a[0] - t[0]) <= 1 and abs(a[2] - t[2]) <= 1 and a[1] > t[1]:
            err(f"ancrage {w(a)} au-dessus de l'atterrissage {w(t)}")
print(f"   erreurs : {len(erreurs)}")

# ====================================================================== 10. sorties
s.sauver(SORTIE)
print(f"ecrit {SORTIE} : {len(s.blocs)} blocs")


def boite_json(b):
    return {"de": w(b["de"]), "a": w(b["a"])}


NOMS = {"red": "rouge", "orange": "orange", "yellow": "jaune", "lime": "vert", "cyan": "cyan", "blue": "bleu", "purple": "violet", "pink": "rose"}
LIEUX = ["Forge", "Serre", "Bibliothèque", "Cristaux", "Ossuaire", "Glacier", "Hall", "Désert"]
TOURS = {22.5: "Tour sud-est", 112.5: "Tour sud-ouest", 202.5: "Tour nord-ouest", 292.5: "Tour nord-est"}


def lieu(q):
    ox, oy, oz = q["o"]
    if q["lieu"] == "salon":
        return LIEUX[salon_de(q)]
    if q["lieu"] == "carrefour":
        return "Carrefour"
    return min(TOURS.items(), key=lambda kv: math.dist(cellule(39, kv[0]), (ox, oz)))[1]


gimmick_portails = []
for q in portails:
    ox, oy, oz = q["o"]
    ax, ay, az = q["arrivee"]
    gimmick_portails.append({
        "couleur": q["couleur"], "lieu": lieu(q),
        "de": w(q["o"]), "a": w((ox + q["dx"], oy + 2, oz + q["dz"])),
        # Ou l'on ressort quand on entre ici : devant le jumeau, tourne vers son devant
        "arrivee": [round(ax + O.o[0], 2), ay + O.o[1], round(az + O.o[2], 2)], "angle": q["yaw"],
        "cadre": [w(p) for p in q["cadre"]],
    })
positions = {
    "origine": list(O.o),
    "apparitions": [{"cote": z["cote"], "pos": w(z["apparition"]), "angle": z["angle"]} for z in zones],
    "guichets": [{"cote": z["cote"], "pos": w(z["guichet"]), "angle": z["angle"]} for z in zones],
    "zonesSures": [zone_json(z, O) for z in zones],
    "tremplins": [{"pos": w(t["pos"]), "atterrissage": w(t["atterrissage"]), "apogee": t["apogee"]} for t in tremplins],
    "socles": [{"pos": w(p), "type": typ} for typ, p in socles],
    "zonesLargage": [w(p) for p in largage],
    "equipement": [{"case": "barre:7", "pile": {"id": "donjon:grappin"}}],
    "gimmick": {
        "type": "portes",
        "portails": gimmick_portails,
        "portesDorees": [{"pos": w(d["pos"]), "saut": w(d["saut"]), "cadre": [w(p) for p in d["cadre"]]} for d in portes],
        "apogeePorte": APOGEE_PORTE,
        "pieges": [{"id": p["id"], "type": p["type"], "consoles": [w(c) for c in p["consoles"]], "volume": boite_json(p["volume"])} for p in pieges],
    },
    "objectifs": [{"id": "porte_doree", "type": "porte", "positions": [w(d["pos"]) for d in portes], "rayon": 1.5, "hauteur": 3,
                   "intervalle": 60, "duree": 30, "premiere": 15, "points": 0}],
    "ancrages": [w(a) for a in ancrages],
    "vueMort": [0, 125, 0],
    "mortSous": 60,
    "sol": 86,
}
ecrire_positions("portes", positions)

# Cibles des verifications (coordonnees monde, origine donnee)
departs = [w(z["atterrissage"]) for z in zones]
cibles = {"carrefour": w((C + 13, SOL + 1, C))}
for k, nom in enumerate(LIEUX):
    x, z = cellule(21, 45 * k)
    cibles[f"salon {nom}"] = w((x, SOL + 1, z))
for typ, p in socles:
    if p[1] == SOL + 1:
        cibles[f"socle {typ} {w(p)}"] = w(p)
for i, d in enumerate(portes):
    cibles[f"porte doree {i}"] = w(d["pos"])
for p in pieges:
    for c in p["consoles"]:
        cibles[f"console {p['id']} {w(c)}"] = w((c[0] + (1 if c[0] < C else -1), c[1], c[2]))
for t in tremplins:
    cibles[f"tremplin {t['nom']}"] = w((t["pos"][0], t["pos"][1] + 1, t["pos"][2]))
ecrire_json(CIBLES, {"_marque": "[claude-build]", "origine": list(O.o), "zones": [boite_json(z) for z in zones],
                     "atterrissages": departs, "cibles": cibles, "departs": departs, "saut": 4, "marge": 6, "minimum": 12, "portee": 25,
                     "pas": 2, "couverture": 0.92})
# verif_acces.py (coordonnees de la structure) : depuis l'atterrissage du balcon est, a pied, tout est atteint (sommets
# des tours par leur echelle compris). Les cases sans ancrage visible (8 %) sont sous les balcons et dans le passage de
# la porte nord, la ou la regle des 6 blocs autour d'une zone sure interdit tout ancrage.
acces = {"_marque": "[claude-build]", "sol": SOL, "depart": list(zones[0]["atterrissage"]),
         "cibles": {n: list(O.local(c)) for n, c in cibles.items()}}
for g, nom in TOURS.items():
    x0, z0, yt = sommet_tour(g)
    acces["cibles"][f"sommet {nom}"] = [x0 + (1 if x0 < C else -1), yt + 1, z0]
for z in zones[1:]:
    acces["cibles"][f"atterrissage {z['cote']}"] = list(z["atterrissage"])
ecrire_json(ACCES, acces)

# Poses RouteShot (camera : nom x y z yaw pitch [heure])
poses = ["# [claude-build] arene_pvp_portes.py : poses RouteShot de l'arene Les Portes (dimension interregne:arene_portes)",
         "# Prises en premiere personne par .claude/oneshot/arenes-gameplay/controle-routeshot.sh. Poses zone_*_dedans : dans la",
         "# zone, oeil a sol + 1,5 (pieds sous le sol de la zone, sinon la zone repousse le spectateur), face au guichetier.",
         "vue_ensemble 0 150 70 180 50 6000", "vue_ensemble_nord 0 140 -75 0 40"]
for z in zones:
    t = w(z["tremplin"])
    dx, dz = {"est": (1, 0), "ouest": (-1, 0), "sud": (0, 1), "nord": (0, -1)}[z["cote"]]
    yaw = {"est": 90, "ouest": -90, "sud": 180, "nord": 0}[z["cote"]]
    # Dedans : oeil bas (les pieds sous le sol de la zone, la zone ne chasse pas le spectateur) ; l'arene depuis deux
    # blocs devant le tremplin, comme le joueur juste apres le saut
    poses.append(pose_dedans(z, O, f"zone_{z['cote']}_dedans"))
    poses.append(f"zone_{z['cote']}_vue_arene {t[0] - dx * 2 + .5} {t[1] + 1.5} {t[2] - dz * 2 + .5} {yaw} 22")
    if z["cote"] == "est":
        # pose retouchee au controle 2 (804fe1e5) et gardee telle quelle : 18,4 blocs devant, oeil 0,15 plus haut
        poses.append(f"zone_est_depuis_arene {t[0] - 18.4 + .5:.1f} {t[1] - 5.85:.2f} {t[2] + .5} {yaw + 180} -15")
    else:
        poses.append(f"zone_{z['cote']}_depuis_arene {t[0] - dx * 16 + .5} {t[1] - 6} {t[2] - dz * 16 + .5} {yaw + 180} -15")
for i, d in enumerate(portes[:3]):
    p = w(d["pos"])
    a = math.radians(d["angle"])
    cx, cz = p[0] + .5 + 7 * math.cos(a), p[2] + .5 + 7 * math.sin(a)
    yaw = math.degrees(math.atan2(-(p[0] + .5 - cx), p[2] + .5 - cz))
    poses.append(f"porte_doree_{i} {cx:.1f} {p[1] + 2.6:.1f} {cz:.1f} {yaw:.0f} 10")
for t in tremplins[:2]:
    p = w(t["pos"])
    q = w(t["atterrissage"])
    yaw = math.degrees(math.atan2(-(q[0] - p[0]), q[2] - p[2]))
    # 6,5 blocs derriere le tremplin, oeil a 1,75 : le tremplin et son arrivee dans le cadre (retouche du controle 2)
    poses.append(f"tremplin_{t['nom'].replace(' ', '_')} {p[0] + .5 - 6.5 * math.sin(math.radians(-yaw)):.1f} {p[1] + 1.75:.2f} "
                 f"{p[2] + .5 - 6.5 * math.cos(math.radians(-yaw)):.1f} {yaw:.0f} 5")
for k, q in enumerate(portails[:2] + [next(q for q in portails if q["lieu"] == "carrefour")]):
    cx, cy, cz = centre_ouverture(q)
    fx, fz = face(q)
    recul, oeil = (8.4, 2.22) if k == 0 else (6, 1.62)     # le premier : retouche du controle 2, plus loin et plus haut
    px, pz = cx + fx * recul, cz + fz * recul
    yaw = math.degrees(math.atan2(fx, -fz)) if fz else (90 if fx > 0 else -90)
    yaw = {(0, 1): 180, (0, -1): 0, (1, 0): 90, (-1, 0): -90}[(fx, fz)]
    m = w((0, 0, 0))
    poses.append(f"portail_{k}_{q['couleur']}_{q['lieu']} {px + m[0]:.1f} {cy + m[1] + oeil:.1f} {pz + m[2]:.1f} {yaw} 5")
poses.append("carrefour_hauteur_joueur 0.5 88.6 14.5 180 5")
poses.append("salon_forge_hauteur_joueur 34.6 89.2 -5.7 60 5")
# Passe de capture du gimmick declenche (controle-routeshot.sh) : les poses qui commencent par le prefixe
poses += ["# Brouillage tenu actif (10 min), cadres qui clignotent toutes les 4 s, Porte doree ouverte (un des 6 emplacements)",
          "#! passe|brouillage|brouillage_|oui|scrambleDuration=600|arene dev evenement brouillage actif;arene dev gimmick porte|"
          "arene dev gimmick cadres|80",
          "brouillage_vue_ensemble 0 150 70 180 50 6000",
          "brouillage_porte_doree_0 24.4 89.6 24.4 135 10",
          "brouillage_porte_doree_1 -24.4 89.6 24.4 -135 10",
          "brouillage_porte_doree_2 -24.4 89.6 -24.4 -45 10",
          "brouillage_porte_doree_3 24.4 89.6 -24.4 45 10",
          "brouillage_portail_0_red_salon -20.1 89.2 -6.0 90 5",
          "brouillage_portail_2_cyan_carrefour 8.0 88.6 1.5 0 5",
          "brouillage_carrefour_hauteur_joueur 0.5 88.6 14.5 180 5"]
CAPTURES.mkdir(parents=True, exist_ok=True)
(CAPTURES / "portes.txt").write_text("\n".join(poses) + "\n", encoding="utf-8", newline="\n")
print(f"poses : {len([q for q in poses if not q.startswith('#')])} dans {CAPTURES / 'portes.txt'}")

if erreurs:
    print(f"RESULTAT : {len(erreurs)} ERREUR(S)")
    sys.exit(1)
print("RESULTAT : construction sans erreur")

if "--verifier" in sys.argv:
    # verif_portes.py relit la chaine de commandes de la base, d'ou viennent les 16 portails ; les 3 autres, la reconstruction
    py = sys.executable
    sys.stdout.flush()
    codes = []
    for cmd in ([py, "verif_portes.py", str(BASE)], [py, "verif_acces.py", str(SORTIE), str(ACCES)],
                [py, "verif_zones_sures.py", str(SORTIE), str(CIBLES)], [py, "verif_ancrages.py", str(SORTIE), str(CIBLES)]):
        print("\n$", " ".join(Path(c).name for c in cmd), flush=True)
        codes.append(subprocess.run(cmd, cwd=ICI).returncode)
    print("\nVERIFICATIONS :", "toutes vertes" if not any(codes) else f"{sum(1 for c in codes if c)} en echec")
    sys.exit(1 if any(codes) else 0)
