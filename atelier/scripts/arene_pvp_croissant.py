# [claude-build]
"""Croissant de glace reconstruit pour le PvP (chantier arenes-gameplay, conception 4.1) : glisser, pousser, tenir le feu.

Part de l'export valide atelier/exports/croissant.nbt (rempart, porte monumentale, tour, pics du creux) et :
  - retire le labyrinthe de 115 cases (couloirs de 2) et ses pieges de poudreuse ;
  - pose trois pistes de glisse de 5 de large (glace bleue) autour du croissant : la haute (+8) le long du rempart,
    la moyenne (+4) au bord du creux, la basse au sol tout autour de la banquise ; rampes, trous a sauter, tremplins ;
  - fait du creux une banquise (lac gele, eclats de glace pour se couvrir) ;
  - rend la tour praticable : rampe en colimacon exterieure (glace bleue et dalles), breche dans les creneaux,
    4 tremplins depuis la banquise, ancrages sur les creneaux ;
  - creuse des crevasses de poudreuse (anneau au pied de la tour, d'autres le long des pistes), chacune avec ses
    tremplins de sortie au fond ;
  - pose les 6 braseros du Blizzard et le grand feu du sommet (objectif « Le Feu de la tour ») ;
  - construit les 4 bastions (zones sures, Y 102) : sortie par une glissiere de glace bleue qui finit en tremplin
    4 blocs au moins au-dessus de ce qu'elle surplombe (a sens unique) ;
  - ferme la porte monumentale (herse baissee : derriere, c'est le vide) et referme le rempart autour du croissant.

Ecrit : atelier/exports/croissant_pvp.nbt, atelier/exports/croissant_pvp_positions.json (positions du JSON d'arene, en
coordonnees monde, et cibles des verificateurs), mod/tools/captures-arenes/croissant.txt (poses RouteShot).
Avec --json : fusionne dans le JSON d'arene du mod (arene_pvp_json.py) et copie la structure.
Ne lit ni n'ecrit aucune save locale.

Controles :
  python arene_pvp_croissant.py --json
  python verif_zones_sures.py ../exports/croissant_pvp.nbt ../exports/croissant_pvp_positions.json
  python verif_ancrages.py ../exports/croissant_pvp.nbt ../exports/croissant_pvp_positions.json
"""
import math
import re
import subprocess
import sys
from pathlib import Path

from arene_pvp_commun import (ANCRAGE, ARENES_JSON, CAPTURES, EXPORTS, TREMPLIN, Origine, Structure, balcon, ecrire_json, est_passable,
                              est_support, habiller_zone, palette_balcon, pose_dedans, theme_zone, zone_json)

NOM = "croissant"
SOL = 6                                  # dessus du sol (Y86 monde), les pieds a SOL + 1
CEN = 52.0
R_EXT, R_INT, DEC = 52.0, 38.0, 20.0
ICX = CEN + DEC                          # centre du creux et de la tour
H_TOUR = 40
TOP = SOL + H_TOUR                       # dessus de la tour (pieds a TOP + 1)
H_MUR = SOL + 12
ORIGINE = Origine(-52, 80, -52)
BRASERO = "interregne:arena_brazier"

# Pistes : hauteur du dessus (pieds un au-dessus) et etendue en angle autour du centre du cercle exterieur
H_Y, M_Y = SOL + 8, SOL + 4
H_R = (42.5, 47.5)
H_PHI = (70.0, 290.0)
H_RAMPES = ((50.0, 70.0), (310.0, 290.0))        # du sol (premier angle) au haut (second)
H_TROUS = ((118.0, 121.0), (239.0, 242.0))
M_PHI = (125.0, 235.0)
M_RAMPES = ((105.0, 125.0), (255.0, 235.0))
L_RINT = (36.5, 41.5)
L_PHI = (72.0, 288.0)
# Tour : rampe exterieure, anneau de crevasses
RAMPE_RT = (7.5, 10.5)
RAMPE_TOUR = 600.0                       # degres pour monter de 0 a H_TOUR
ANNEAU_RT = (10.5, 14.5)
PONTS = ((-14.0, 14.0), (166.0, 194.0))  # pas de crevasse : depart de la rampe (est) et porte (ouest)
# Bastions
Y_BASTION = SOL + 16                     # pieds dans la zone : Y102 monde

GLACE_BLEUE, GLACE, NEIGE = "blue_ice", "packed_ice", "snow_block"
DALLE = ("smooth_quartz_slab", {"type": "bottom", "waterlogged": "false"})
POUDRE = "powder_snow"
LANTERNE = ("soul_lantern", {"hanging": "false", "waterlogged": "false"})


# ---------------------------------------------------------------------------------------------------------------
# Geometrie

def rext(x, z):
    return math.hypot(x + .5 - CEN, z + .5 - CEN)


def rint_(x, z):
    return math.hypot(x + .5 - ICX, z + .5 - CEN)


def phi(x, z):
    return math.degrees(math.atan2(z + .5 - CEN, x + .5 - CEN)) % 360


def theta(x, z):
    """Angle autour de la tour."""
    return math.degrees(math.atan2(z + .5 - CEN, x + .5 - ICX)) % 360


def r_in(f):
    """Rayon (depuis le centre exterieur) ou la direction f quitte le croissant pour le creux."""
    c = math.cos(math.radians(f))
    return 20 * c + math.sqrt(400 * c * c + 1044)


def dans_creux(x, z):
    return rint_(x, z) < R_INT and rext(x, z) < R_EXT


def dans_croissant(x, z):
    return rext(x, z) < R_EXT and rint_(x, z) >= R_INT


def entre(a, lo, hi):
    return lo <= a <= hi


def ecart_angle(a, b):
    return abs((a - b + 180) % 360 - 180)


def dans_arc(a, de, a_):
    """a dans l'arc [de, a_] parcouru dans le sens croissant."""
    return (a - de) % 360 <= (a_ - de) % 360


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


def polaire(f, r, cx=CEN, cz=CEN):
    """La case a l'angle f (degres) et au rayon r d'un centre."""
    return (math.floor(cx + r * math.cos(math.radians(f))), math.floor(cz + r * math.sin(math.radians(f))))


def facing_vers(de, a):
    """L'orientation (blockstate facing) d'un tremplin qui lance de de vers a."""
    dx, dz = a[0] - de[0], a[2] - de[2]
    if abs(dx) >= abs(dz):
        return "east" if dx > 0 else "west"
    return "south" if dz > 0 else "north"


# ---------------------------------------------------------------------------------------------------------------
# LaunchArc (meme calcul que mod/.../arena/LaunchArc.java) et controle du ciel le long de l'arc

GRAVITE, TRAINEE_V, TRAINEE_AIR, VMAX, TICKS_MAX, APEX_MIN = 0.08, 0.98, 0.91, 3.9, 400, 0.5
FRICTIONS = {"minecraft:blue_ice": 0.989, "minecraft:packed_ice": 0.98, "minecraft:ice": 0.98, "minecraft:frosted_ice": 0.98,
             "minecraft:slime_block": 0.8}


def montee(vy):
    y, v, best = 0.0, vy, 0.0
    for _ in range(TICKS_MAX):
        if v <= 0:
            break
        y += v
        v = (v - GRAVITE) * TRAINEE_V
        best = max(best, y)
    return best


def ticks_descente(vy, chute):
    y, v, passe = 0.0, vy, vy <= 0
    for t in range(TICKS_MAX):
        n = y + v
        if v <= 0:
            passe = True
        if passe and n <= chute:
            f = y - n
            return t + (1 if f <= 0 else min(1, max(0, (y - chute) / f)))
        y = n
        v = (v - GRAVITE) * TRAINEE_V
    return TICKS_MAX


def facteur_h(ticks, premiere):
    entier = int(math.floor(min(ticks, TICKS_MAX)))
    d, v = 0.0, 1.0
    for t in range(entier):
        d += v
        v *= premiere if t == 0 else TRAINEE_AIR
    return d + v * (min(ticks, TICKS_MAX) - entier)


def resoudre(s, t, apex, friction):
    sommet = max(s[1], t[1]) + max(APEX_MIN, apex)
    lo, hi = 0.0, VMAX
    for _ in range(60):
        mid = (lo + hi) / 2
        if s[1] + montee(mid) < sommet:
            lo = mid
        else:
            hi = mid
    vy = hi
    plafond = s[1] + montee(vy) < sommet - 1e-6
    ticks = ticks_descente(vy, t[1] - s[1])
    dx, dz = t[0] - s[0], t[2] - s[2]
    dist = math.hypot(dx, dz)
    v = 0 if dist < 1e-9 else dist / facteur_h(ticks, friction * TRAINEE_AIR)
    vx = 0 if dist < 1e-9 else dx / dist * v
    vz = 0 if dist < 1e-9 else dz / dist * v
    if abs(vx) > VMAX or abs(vz) > VMAX:
        c = VMAX / max(abs(vx), abs(vz))
        vx, vz, plafond = vx * c, vz * c, True
    return (vx, vy, vz, ticks, plafond, friction)


def chemin(s, sol):
    vx, vy, vz, ticks, _, friction = sol
    n = int(math.ceil(min(ticks, TICKS_MAX)))
    x, y, z = s
    pts = [(x, y, z)]
    for t in range(n):
        x, y, z = x + vx, y + vy, z + vz
        pts.append((x, y, z))
        vy = (vy - GRAVITE) * TRAINEE_V
        d = friction * TRAINEE_AIR if t == 0 else TRAINEE_AIR
        vx, vz = vx * d, vz * d
    return pts


def plein(s, p):
    return not est_passable(s.nom(p))


def corps_libre(s, x, y, z):
    """La boite du joueur (0,6 x 1,8) ne touche aucune case pleine (comme level.noCollision)."""
    for cx in range(math.floor(x - 0.3), math.floor(x + 0.3 - 1e-9) + 1):
        for cz in range(math.floor(z - 0.3), math.floor(z + 0.3 - 1e-9) + 1):
            for cy in range(math.floor(y + 0.01), math.floor(y + 1.8 - 1e-9) + 1):
                if plein(s, (cx, cy, cz)) and y + 0.01 < cy + haut_bloc(s, (cx, cy, cz)):
                    return False
    return True


def haut_bloc(s, p):
    """Hauteur du dessus de la forme de collision du bloc (tremplin 3/16, dalle basse 1/2)."""
    n = s.nom(p)
    if n == TREMPLIN:
        return 3 / 16
    if n.endswith("_slab") and s.get(p).props.get("type") == "bottom":
        return 0.5
    return 0.0 if est_passable(n) else 1.0


def appui_ferme(s, p):
    """Un dessus plein, comme isFaceSturdy(UP) de ArenaVerifier : ni dalle basse, ni marche basse, ni tremplin."""
    n = s.nom(p)
    if not est_support(n) or n == TREMPLIN or n.endswith("_carpet"):
        return False
    props = s.get(p).props
    if n.endswith("_slab") and props.get("type") == "bottom":
        return False
    return not (n.endswith("_stairs") and props.get("half") == "bottom")


def controler_tremplin(s, pad, atterrissage, apogee, quoi, problemes):
    """Le meme controle que ArenaVerifier.checkPad : bloc de tremplin, appui et 2 cases libres a l'arrivee, ciel degage."""
    if s.nom(pad) != TREMPLIN:
        problemes.append(f"{quoi} : pas de tremplin en {pad}")
        return
    if not appui_ferme(s, (atterrissage[0], atterrissage[1] - 1, atterrissage[2])):
        problemes.append(f"{quoi} : rien de plein sous l'atterrissage {atterrissage}")
    if plein(s, atterrissage) or plein(s, (atterrissage[0], atterrissage[1] + 1, atterrissage[2])):
        problemes.append(f"{quoi} : atterrissage {atterrissage} sans 2 cases libres")
    depart = (pad[0] + 0.5, pad[1] + haut_bloc(s, pad), pad[2] + 0.5)
    dessous = (pad[0], math.floor(depart[1] - 0.500001), pad[2])
    friction = FRICTIONS.get(s.nom(dessous), 0.6)
    sol = resoudre(depart, (atterrissage[0] + 0.5, atterrissage[1], atterrissage[2] + 0.5), apogee, friction)
    if sol[4]:
        problemes.append(f"{quoi} : atterrissage {atterrissage} trop loin (vitesse plafonnee)")
    pts = chemin(depart, sol)
    for i, (x, y, z) in enumerate(pts[1:-1], start=1):
        if not corps_libre(s, x, y, z):
            problemes.append(f"{quoi} : l'arc vers {atterrissage} heurte un bloc vers {x:.1f} {y:.1f} {z:.1f} (tick {i})")
            break
    return sol


# ---------------------------------------------------------------------------------------------------------------
# Construction

def main():
    s = Structure.charger(EXPORTS / "croissant.nbt")
    X, Y, Z = s.taille
    assert (X, Y, Z) == (104, 54, 104), s.taille

    # 0. Barrieres (retirees a la pose de toute facon) et lumieres invisibles du labyrinthe
    for p in [p for p, b in s.blocs.items() if b.court() == "barrier"]:
        del s.blocs[p]

    # 1. Le labyrinthe disparait : tout le croissant est vide au-dessus d'un sol de neige, rien dessous
    for x in range(X):
        for z in range(Z):
            if not dans_croissant(x, z):
                continue
            for y in range(Y):
                s.blocs.pop((x, y, z), None)
            s.poser((x, SOL, z), NEIGE)
    # Les anciens pieges de poudreuse du creux (pied de la tour) aussi
    for p in [p for p, b in s.blocs.items() if b.court() == "powder_snow"]:
        del s.blocs[p]
        if p[1] == SOL:
            s.poser(p, NEIGE)
    for p in [p for p in s.blocs if p[1] < SOL]:
        del s.blocs[p]

    # 2. Rempart refait autour du croissant (le labyrinthe le fermait), meme style que celui du creux
    def colonne_rempart(x, z):
        a_ = math.degrees(math.atan2(z + .5 - CEN, x + .5 - CEN)) % 360
        for y in range(SOL + 1, H_MUR + 1):
            s.poser((x, y, z), NEIGE if y <= SOL + 2 + int(2 * bruit(a_, 0, 25, 6)) else GLACE_BLEUE if bruit(a_, y, 14, 7) > 0.55 else GLACE)
        s.poser((x, H_MUR + 1, z), NEIGE)
        if rext(x, z) >= 50.5 and int(a_ * 1.5) % 2 == 0:
            s.poser((x, H_MUR + 2, z), "polished_diorite")
            s.poser((x, H_MUR + 3, z), NEIGE)

    for x in range(X):
        for z in range(Z):
            if H_R[1] <= rext(x, z) < R_EXT and dans_croissant(x, z):
                colonne_rempart(x, z)
            elif 48 <= rext(x, z) < R_EXT and s.nom((x, SOL + 1, z)) == "minecraft:air" and not (abs(z + .5 - CEN) <= 5 and x > CEN):
                colonne_rempart(x, z)

    # 3. Porte monumentale fermee : herse baissee (derriere, le vide)
    for z in range(47, 57):
        for y in range(SOL + 1, SOL + 10):
            s.poser((99, y, z), "iron_bars", {"east": "false", "west": "false", "north": "true", "south": "true", "waterlogged": "false"})

    # 4. Banquise : le creux devient un lac gele (glace compacte, plaques de glace bleue), eclats de glace pour se couvrir
    for x in range(X):
        for z in range(Z):
            if dans_creux(x, z) and rint_(x, z) > 8 and s.nom((x, SOL, z)) in ("minecraft:snow_block", "minecraft:packed_ice", "minecraft:blue_ice",
                                                                                   "minecraft:air"):
                n = bruit(x, z, 9, 11)
                s.poser((x, SOL, z), GLACE_BLEUE if n > 0.68 else GLACE if n > 0.3 else NEIGE)
    eclats = []
    for i, (t, r) in enumerate(((20, 26), (75, 30), (110, 24), (160, 28), (200, 25), (250, 29), (290, 24), (330, 27), (140, 33), (220, 33))):
        cx, cz = polaire(t, r, ICX, CEN)
        if not dans_creux(cx, cz) or rext(cx, cz) > 45:
            continue
        # un eclat : lame de glace de 3 de large, 3 de haut, inclinee d'un cran
        ux, uz = (1, 0) if i % 2 else (0, 1)
        for k in (-1, 0, 1):
            for y in range(SOL + 1, SOL + 4 - (1 if k else 0)):
                s.poser((cx + ux * k, y, cz + uz * k), GLACE_BLEUE if (y + k) % 3 == 0 else GLACE)
        s.poser((cx, SOL + 4, cz), GLACE_BLEUE)
        eclats.append((cx, cz))

    # 5. Pistes
    pistes = {"haute": set(), "moyenne": set(), "basse": set()}

    def surface(p, y, haut_demi=None):
        """Dessus de piste en (x, z) a la hauteur y (bloc plein), ou une demi-marche avec haut_demi (en demi-blocs)."""
        x, z = p
        if haut_demi is not None:
            pleins = haut_demi // 2
            for yy in range(SOL + 1, SOL + pleins + 1):
                s.poser((x, yy, z), GLACE if yy < SOL + pleins else GLACE_BLEUE)
            if haut_demi % 2:
                s.poser((x, SOL + pleins + 1, z), *DALLE)
            return
        s.poser((x, y, z), GLACE_BLEUE)

    for x in range(X):
        for z in range(Z):
            r, f = rext(x, z), phi(x, z)
            if r >= 48:
                continue
            # Haute, le long du rempart, avec deux trous a sauter
            if H_R[0] <= r < H_R[1]:
                if dans_arc(f, *H_PHI) and not any(entre(f, a, b) for a, b in H_TROUS):
                    s.poser((x, H_Y, z), GLACE_BLEUE)
                    pistes["haute"].add((x, z))
                else:
                    for bas, haut in H_RAMPES:
                        lo, hi = min(bas, haut), max(bas, haut)
                        if entre(f, lo, hi):
                            part = (f - bas) / (haut - bas)
                            surface((x, z), None, max(0, min(16, round(part * 16))))
                            pistes["haute"].add((x, z))
            # Moyenne, au bord du creux
            ri = r_in(f)
            if dans_croissant(x, z) and ri + 2.5 <= r < ri + 7.5 and r < H_R[0] - 1:
                if dans_arc(f, *M_PHI):
                    s.poser((x, M_Y, z), GLACE_BLEUE)
                    pistes["moyenne"].add((x, z))
                else:
                    for bas, haut in M_RAMPES:
                        lo, hi = min(bas, haut), max(bas, haut)
                        if entre(f, lo, hi):
                            part = (f - bas) / (haut - bas)
                            surface((x, z), None, max(0, min(8, round(part * 8))))
                            pistes["moyenne"].add((x, z))
    # Basse : un anneau de glace bleue au sol, tout autour de la banquise
    for x in range(X):
        for z in range(Z):
            if entre(rint_(x, z), *L_RINT) and rext(x, z) < 47 and dans_arc(phi(x, z), *L_PHI) and s.nom((x, SOL + 1, z)) == "minecraft:air":
                s.poser((x, SOL, z), GLACE_BLEUE)
                pistes["basse"].add((x, z))
    # Piliers de la haute et de la moyenne (couverture au sol), lanternes des ames dessus
    for f in range(75, 290, 15):
        x, z = polaire(f, 43.4)
        for dx in (0, 1):
            for dz in (0, 1):
                for y in range(SOL + 1, H_Y):
                    s.poser((x + dx, y, z + dz), GLACE if y % 4 else GLACE_BLEUE)
    for f in range(130, 235, 20):
        x, z = polaire(f, r_in(f) + 3.0)
        for y in range(SOL + 1, M_Y):
            s.poser((x, y, z), GLACE)
    for f in range(80, 290, 30):
        x, z = polaire(f, 46.6)
        if (x, z) in pistes["haute"] and s.nom((x, H_Y + 1, z)) == "minecraft:air":
            s.poser((x, H_Y + 1, z), *LANTERNE)

    # 6. Tour praticable : rampe en colimacon exterieure (glace bleue et dalles de quartz)
    rampe = {}
    for x in range(int(ICX) - 12, int(ICX) + 13):
        for z in range(int(CEN) - 12, int(CEN) + 13):
            rt = rint_(x, z)
            if not (RAMPE_RT[0] < rt <= RAMPE_RT[1]):
                continue
            t0 = theta(x, z)
            for tour in (0, 1):
                tu = t0 + 360 * tour
                if tu > RAMPE_TOUR:
                    continue
                demi = int(tu / RAMPE_TOUR * 2 * H_TOUR)
                pleins = demi // 2
                if pleins >= 1:
                    s.poser((x, SOL + pleins, z), GLACE_BLEUE)
                    if tour == 0 and pleins > 1:
                        s.poser((x, SOL + pleins - 1, z), GLACE)
                if demi % 2:
                    s.poser((x, SOL + pleins + 1, z), *DALLE)
                for k in range(2, 5):
                    yy = SOL + pleins + k
                    if s.nom((x, yy, z)) != "minecraft:air" and yy <= TOP + 3 and not (tour == 0 and tu + 360 <= RAMPE_TOUR):
                        s.poser((x, yy, z), "air")
                rampe[(x, z, tour)] = demi
    # Breche dans les creneaux a l'arrivee de la rampe (240 degres)
    for x in range(int(ICX) - 9, int(ICX) + 10):
        for z in range(int(CEN) - 9, int(CEN) + 10):
            if 6.0 < rint_(x, z) <= 8.5 and ecart_angle(theta(x, z), 240) <= 11:
                for y in range(TOP + 1, TOP + 4):
                    s.poser((x, y, z), "air")
    # Ancrages sur 4 merlons
    ancrages = []
    for t in (30, 120, 210, 300):
        x, z = polaire(t, 6.9, ICX, CEN)
        s.poser((x, TOP + 1, z), GLACE_BLEUE)
        s.poser((x, TOP + 2, z), GLACE_BLEUE)
        s.poser((x, TOP + 3, z), ANCRAGE)
        ancrages.append((x, TOP + 3, z))
    # Grand feu du sommet, eteint au repos
    feu = (int(ICX), TOP + 1, int(CEN))
    s.poser((feu[0], TOP, feu[2]), "polished_diorite")
    s.poser(feu, BRASERO, {"lit": "false"})

    # 7. Crevasses de poudreuse : fond a SOL-4, poudreuse a SOL-3, trois cases vides au-dessus, parois de glace.
    #    On y tombe sans degat de chute (la poudreuse l'annule), on s'y enfonce, ralenti et gele ; on en sort par les
    #    tremplins du fond, poses plus bas (section 12).
    crevasses = []
    tremplins = []
    voulus = []            # tremplins a poser : (cases de depart possibles, y des pieds, cibles d'arrivee, apogees, quoi)

    def creuser(cases):
        cases = set(cases)
        for (x, z) in cases:
            for y in range(SOL - 3, SOL + 7):
                s.poser((x, y, z), "air")
            s.poser((x, SOL - 3, z), POUDRE)
            s.poser((x, SOL - 4, z), GLACE)
        for (x, z) in cases:
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    q = (x + dx, z + dz)
                    if q in cases:
                        continue
                    for y in range(SOL - 4, SOL):
                        if s.nom((q[0], y, q[1])) == "minecraft:air":
                            s.poser((q[0], y, q[1]), GLACE)
        crevasses.append(sorted(cases))
        return cases

    anneau = creuser([(x, z) for x in range(int(ICX) - 16, int(ICX) + 17) for z in range(int(CEN) - 16, int(CEN) + 17)
                      if ANNEAU_RT[0] < rint_(x, z) <= ANNEAU_RT[1] and not any(dans_arc(theta(x, z), a % 360, b % 360) for a, b in PONTS)])
    for t in range(25, 360, 30):
        if any(dans_arc(t, a % 360, b % 360) for a, b in PONTS):
            continue
        departs = [c for c in (polaire(t, r, ICX, CEN) for r in (12.4, 12.9, 11.9, 13.4)) if c in anneau]
        arrivees_ = [polaire(t + dt, r, ICX, CEN) for r in (16.5, 17.5, 18.5, 19.5) for dt in (0, 6, -6, 12, -12)]
        voulus.append((departs, SOL - 3, [(a[0], SOL + 1, a[1]) for a in arrivees_], (6.0, 8.0, 10.0), "crevasse de la tour"))
    for f, r in ((100, None), (160, None), (200, None), (260, None), (140, 36.5), (220, 36.5)):
        cx, cz = polaire(f, r_in(f) - 0.5) if r is None else polaire(f, r)
        fosse = creuser([(cx + dx, cz + dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1)])
        sens = 1 if f < 180 else -1
        arrivees_ = [polaire(f + sens * k, (r_in(f + sens * k) - 0.5) if r is None else r) for k in (6, 8, 10, 12)]
        voulus.append(([(cx, cz)] + sorted(fosse), SOL - 3, [(a[0], SOL + 1, a[1]) for a in arrivees_], (6.0, 8.0), "crevasse de piste"))

    # 8. Bastions (zones sures) et glissieres
    pal = palette_balcon("polished_diorite", GLACE, NEIGE, "light_blue_stained_glass", "smooth_quartz", "soul_lantern")
    # Habillage (arene_pvp_commun.habiller_zone) : bastion de glace, plafond de lanternes aquatiques, montants de glace bleue,
    # comptoir de quartz, balise sur socle de diamant
    THEME_BASTION = theme_zone(lumiere="minecraft:sea_lantern", montant="minecraft:blue_ice", comptoir="minecraft:smooth_quartz",
                               comptoir_dalle="minecraft:smooth_quartz_slab", bois="spruce", socle_balise="minecraft:diamond_block",
                               deco=("minecraft:soul_lantern", {"hanging": "false", "waterlogged": "false"}))
    bastions = {}
    glissieres = {}
    seuils = {"ouest": (6, Y_BASTION, 52), "nord": (52, Y_BASTION, 6), "sud": (52, Y_BASTION, 97), "est": (95, Y_BASTION, 52)}
    vers = {"ouest": (1, 0), "nord": (0, 1), "sud": (0, -1), "est": (-1, 0)}      # vers l'arene

    # Hauteur du bloc de glissiere a la distance d du seuil : plate au-dessus de la haute et a 2 cases d'elle (le saut
    # de 4 de la Rage n'y monte pas), puis une marche par case ; le dernier bloc porte les tremplins de bout, 5 cases
    # au moins au-dessus du sol qu'il surplombe
    def y_glissiere(d):
        if d <= 3:
            return Y_BASTION - 2
        if d <= 5:
            return Y_BASTION - 3
        return Y_BASTION - 3 - (d - 5)

    BOUT = 12
    # Ou l'on veut arriver au bout de chaque glissiere (le premier point qui passe les controles est pris)
    arrivees = {"ouest": [(29, M_Y + 1, 52), (28, M_Y + 1, 52), (30, M_Y + 1, 52)],
                "nord": [(52, SOL + 1, 30), (50, SOL + 1, 31), (54, SOL + 1, 31), (52, SOL + 1, 28)],
                "sud": [(52, SOL + 1, 73), (50, SOL + 1, 72), (54, SOL + 1, 72), (52, SOL + 1, 75)],
                "est": [(84, SOL + 1, 72), (82, SOL + 1, 73), (86, SOL + 1, 71), (84, SOL + 1, 32), (82, SOL + 1, 31)]}
    for cote, seuil in seuils.items():
        vx, vz = vers[cote]
        lx, lz = (0, 1) if vx else (1, 0)
        cases_g = []
        for d in range(2, BOUT + 1):
            for k in (-1, 0, 1):
                x, z = seuil[0] + vx * d + lx * k, seuil[2] + vz * d + lz * k
                y = y_glissiere(d)
                s.poser((x, y, z), GLACE_BLEUE)
                for h in range(1, 4):
                    s.poser((x, y + h, z), "air")
                cases_g.append((x, y, z))
        # Bords bas de la glissiere : on reste dessus en glissant
        for d in range(2, BOUT):
            for k in (-2, 2):
                x, z = seuil[0] + vx * d + lx * k, seuil[2] + vz * d + lz * k
                s.poser((x, y_glissiere(d) + 1, z), "packed_ice")
                if d > 3:
                    cases_g.append((x, y_glissiere(d) + 1, z))
        glissieres[cote] = cases_g
        haut = (seuil[0] + vx * 3, y_glissiere(3) + 1, seuil[2] + vz * 3)
        z_ = balcon(s, cote, seuil, pal, largeur=7, profondeur=5, hauteur=4, sortie="tremplin", atterrissage=haut, apogee=0.6,
                    tremplin_niveau="pieds")
        s.poser(z_["tremplin"], TREMPLIN, {"facing": facing_vers(z_["tremplin"], haut)})
        # Ouverture de 3 de haut : le saut vers la glissiere passe la tete
        s.poser((seuil[0] + vx, seuil[1] + 2, seuil[2] + vz), "air")
        habiller_zone(s, z_, THEME_BASTION)
        bastions[cote] = z_
        bout_y = y_glissiere(BOUT) + 1
        if cote == "est":
            # Entre les deux grands pics de l'entree : le bout de la glissiere lance sur la rampe basse de la tour
            arrivees[cote] = [(x, SOL + demi // 2 + 1 + (demi % 2), z) for (x, z, tour), demi in
                              sorted(rampe.items(), key=lambda e: abs(theta(e[0][0], e[0][1]) - 75) + abs(rint_(e[0][0], e[0][1]) - 9.5))
                              if tour == 0 and 30 <= theta(x, z) <= 120 and demi % 2 == 0][:30]
        for k in (-1, 0, 1):
            pos = (seuil[0] + vx * BOUT + lx * k, bout_y, seuil[2] + vz * BOUT + lz * k)
            decal = (lx * k, lz * k) if cote != "est" else (0, 0)
            voulus.append(([(pos[0], pos[2])], bout_y, [(a[0] + decal[0], a[1], a[2] + decal[1]) for a in arrivees[cote]], (2.0, 3.0, 4.0),
                           f"bout de glissiere {cote}"))

    # 9. Braseros (rayon 5 de chaleur pendant le Blizzard)
    braseros = []
    for f, r, y in ((150, 34.0, SOL + 1), (210, 34.0, SOL + 1), (135, 46.8, H_Y + 1), (225, 46.8, H_Y + 1)):
        x, z = polaire(f, r)
        braseros.append((x, y, z))
    x, z = polaire(150, 20.5, ICX, CEN)
    braseros.append((x, SOL + 1, z))
    # Le dernier sur la rampe de la tour, a mi-hauteur : un point chaud sur le chemin du sommet
    (x, z, _), demi = min(((k, d) for k, d in rampe.items() if k[2] == 0 and d % 2 == 0 and 9.6 < rint_(k[0], k[1]) <= 10.5),
                          key=lambda e: ecart_angle(theta(e[0][0], e[0][1]), 300))
    braseros.append((x, SOL + demi // 2 + 1, z))
    for p in braseros:
        if s.nom((p[0], p[1] - 1, p[2])) != "minecraft:blue_ice":
            s.poser((p[0], p[1] - 1, p[2]), "polished_diorite")
        s.poser(p, BRASERO, {"lit": "true"})
        for h in (1, 2):
            s.poser((p[0], p[1] + h, p[2]), "air")

    # 10. Ancrages du grappin : aiguilles de glace dans le croissant et sur la banquise, pointe d'ancrage
    def aiguille(x, z, h):
        for k in range(h + 1):
            r_ = 1.6 * (1 - k / h) ** 0.8
            for dx in range(-2, 3):
                for dz in range(-2, 3):
                    if math.hypot(dx, dz) <= r_ + 0.3:
                        s.poser((x + dx, SOL + 1 + k, z + dz), GLACE_BLEUE if (k + dx) % 3 else GLACE)
        s.poser((x, SOL + 2 + h, z), ANCRAGE)
        ancrages.append((x, SOL + 2 + h, z))

    for f, r, h in ((112, 38.5, 13), (150, 39.5, 14), (157, 28.0, 14), (203, 28.0, 14), (210, 39.5, 14), (248, 38.5, 13), (125, 31.0, 12),
                    (235, 31.0, 12), (135, 37.0, 12), (225, 37.0, 12)):
        x, z = polaire(f, r)
        aiguille(x, z, h)
    for f, r, h in ((80, 26.0, 12), (280, 26.0, 12), (160, 15.0, 10), (200, 15.0, 10)):
        x, z = polaire(f, r)
        aiguille(x, z, h)
    for t, r, h in ((60, 25.0, 16), (300, 25.0, 16), (180, 27.0, 14), (110, 28.0, 12), (250, 28.0, 12), (330, 26.0, 10), (30, 26.0, 10)):
        x, z = polaire(t, r, ICX, CEN)
        aiguille(x, z, h)
    # Au bord interieur de la haute et de la moyenne : on s'y hisse depuis le sol au grappin
    zones_box = []
    for z_ in bastions.values():
        zones_box.append((z_["de"], z_["a"]))
    for cases_g in glissieres.values():
        for (x, y, z) in cases_g:
            zones_box.append(((x, y + 1, z), (x, y + 2, z)))

    def loin_des_zones(p):
        return not any(all(min(de[i], a[i]) - 7 <= p[i] <= max(de[i], a[i]) + 7 for i in range(3)) for de, a in zones_box)

    for f in range(78, 290, 12):
        x, z = polaire(f, H_R[0] + 0.3)
        if (x, z) in pistes["haute"] and s.nom((x, H_Y, z)) == "minecraft:blue_ice" and loin_des_zones((x, H_Y, z)):
            s.poser((x, H_Y, z), ANCRAGE)
            ancrages.append((x, H_Y, z))
    for f in range(130, 235, 15):
        x, z = polaire(f, r_in(f) + 2.8)
        if (x, z) in pistes["moyenne"] and s.nom((x, M_Y, z)) == "minecraft:blue_ice" and loin_des_zones((x, M_Y, z)):
            s.poser((x, M_Y, z), ANCRAGE)
            ancrages.append((x, M_Y, z))
    # Pointes des grands pics du creux (ceux de l'arene d'origine)
    for (x, z) in ((82, 36), (82, 68), (76, 28), (74, 76)):
        haut_ = max((y for y in range(SOL + 1, Y) if s.nom((x, y, z)) != "minecraft:air"), default=None)
        if haut_ is not None and haut_ + 1 < Y:
            s.poser((x, haut_ + 1, z), ANCRAGE)
            ancrages.append((x, haut_ + 1, z))
    # Dans le mur de la tour, entre deux tours de rampe : on s'y accroche en montant
    for t, h in ((45, 15), (90, 18), (180, 24), (270, 30)):
        x, z = polaire(t, 7.2, ICX, CEN)
        s.poser((x, SOL + h, z), ANCRAGE)
        ancrages.append((x, SOL + h, z))

    # 11. Tremplins entre les pistes et vers la rampe de la tour
    def milieu(nom_piste, f):
        r = {"haute": sum(H_R) / 2, "moyenne": r_in(f) + 5.0}[nom_piste]
        return polaire(f, r)

    for f_de, f_a in ((145, 158), (215, 202)):
        de = [polaire(f_de, r_in(f_de) + dr) for dr in (0.5, 1.5, -0.5)]
        voulus.append((de, SOL + 1, [(a[0], M_Y + 1, a[1]) for a in (milieu("moyenne", f_a + k) for k in (0, 3, -3))], (2.0, 3.0),
                       "basse vers moyenne"))
    for f_de, f_a in ((132, 128), (228, 232)):
        de = [milieu("moyenne", f_de + k) for k in (0, 2, -2)]
        voulus.append((de, M_Y + 1, [(a[0], H_Y + 1, a[1]) for a in (milieu("haute", f_a + k) for k in (0, -3, 3))], (2.0, 3.0),
                       "moyenne vers haute"))
    for f_de, f_a in ((168, 172), (192, 188)):
        de = [polaire(f_de, r) for r in (36.0, 35.0, 37.0)]
        voulus.append((de, SOL + 1, [(a[0], H_Y + 1, a[1]) for a in (milieu("haute", f_a + k) for k in (0, -3, 3))], (2.0, 3.0),
                       "sol vers haute"))
    # Banquise -> rampe de la tour : on arrive sur la rampe a mi-hauteur ou plus haut
    cases_rampe = {}
    for (x, z, tour), demi in rampe.items():
        if 8.5 < rint_(x, z) <= 9.6:
            cases_rampe.setdefault(tour, []).append((theta(x, z), x, z, demi))
    for t in (45, 135, 225, 315):
        de = [polaire(t + dt, r, ICX, CEN) for r in (17.5, 18.5, 16.5, 19.5) for dt in (0, 5, -5)]
        cibles_ = []
        for tour in (1, 0):
            for (th, x, z, demi) in sorted(cases_rampe.get(tour, []), key=lambda c: ecart_angle(c[0], t)):
                if ecart_angle(th, t) <= 25 and demi >= 24:
                    cibles_.append((x, SOL + demi // 2 + 1 + (demi % 2), z))
        voulus.append((de, SOL + 1, cibles_, (2.0, 3.0, 4.5), "banquise vers rampe"))

    # 12. Pose des tremplins : pour chacun, la premiere case de depart et la premiere arrivee qui passent les controles
    #     (bloc, appui et deux cases libres a l'arrivee, ciel degage le long de l'arc calcule comme LaunchArc)
    manques = []
    for departs, y, cibles_, apogees, quoi in voulus:
        pose = None
        for (x, z) in departs:
            pos = (x, y, z)
            if y < SOL:
                pass
            elif plein(s, pos) or not est_support(s.nom((x, y - 1, z))):
                continue
            avant = s.get(pos)
            for a in cibles_:
                for ap in apogees:
                    s.poser(pos, TREMPLIN, {"facing": facing_vers(pos, a)})
                    essais = []
                    controler_tremplin(s, pos, a, ap, quoi, essais)
                    if not essais:
                        pose = {"pos": pos, "atterrissage": a, "apogee": ap, "quoi": quoi}
                        break
                if pose:
                    break
            if pose:
                break
            if avant.nom == "minecraft:air":
                s.blocs.pop(pos, None)
            else:
                s.blocs[pos] = avant
        if pose:
            tremplins.append(pose)
        else:
            manques.append(quoi + " " + str(departs[:1]))

    # 13. Controles propres a ce build
    problemes = [f"tremplin impossible a poser : {m}" for m in manques]
    for t in tremplins:
        t["sol"] = controler_tremplin(s, t["pos"], t["atterrissage"], t["apogee"], f"tremplin {t['quoi']} {t['pos']}", problemes)
    for cote, z_ in bastions.items():
        controler_tremplin(s, z_["tremplin"], z_["atterrissage"], z_["apogee"], f"zone sure {cote}", problemes)
        # A sens unique : chaque case de glissiere est a 5 cases au moins au-dessus de ce qu'elle surplombe
        for (x, y, z) in glissieres[cote]:
            yy = y - 1
            while yy >= 0 and s.nom((x, yy, z)) == "minecraft:air":
                yy -= 1
            if y - yy - 1 < 4:
                problemes.append(f"glissiere {cote} : {(x, y, z)} seulement {y - yy - 1} case(s) au-dessus de {(x, yy, z)}")
                break
    nb_commande = sum(1 for b in s.blocs.values() if "command_block" in b.nom)
    if nb_commande:
        problemes.append(f"{nb_commande} blocs de commande")

    # 14. Positions (monde)
    o = ORIGINE
    M = o.monde
    apparitions, guichets, zones = [], [], []
    for cote in ("est", "sud", "ouest", "nord"):
        z_ = bastions[cote]
        apparitions.append({"cote": cote, "pos": M(z_["apparition"]), "angle": z_["angle"]})
        guichets.append({"cote": cote, "pos": M(z_["guichet"]), "angle": z_["angle"]})
        zones.append(zone_json(z_, o))
    socles = []

    def socle(p, t):
        socles.append({"pos": M(p), "type": t})

    pads = [tp["pos"] for tp in tremplins] + [z_["tremplin"] for z_ in bastions.values()]
    pris = []

    def libre_sol(p, ciel=False):
        if not appui_ferme(s, (p[0], p[1] - 1, p[2])) or plein(s, p) or plein(s, (p[0], p[1] + 1, p[2])):
            return False
        if s.nom((p[0], p[1] - 1, p[2])) in (TREMPLIN, BRASERO) or any(math.dist(p, q) < 3 for q in pads + pris):
            return False
        if any(math.dist(p, q) < 2 for q in braseros):
            return False
        return not ciel or not any(plein(s, (p[0], yy, p[2])) for yy in range(p[1], Y))

    def chercher(x, y, z, ciel=False):
        for r in range(0, 7):
            for dx in range(-r, r + 1):
                for dz in range(-r, r + 1):
                    if max(abs(dx), abs(dz)) != r:
                        continue
                    for dy in (0, 1, -1):
                        q = (x + dx, y + dy, z + dz)
                        if libre_sol(q, ciel):
                            pris.append(q)
                            # le socle se pose dans une case d'air (une couche de neige l'en empeche)
                            if s.nom(q) != "minecraft:air":
                                s.poser(q, "air")
                            return q
        raise SystemExit(f"aucune case libre pres de {(x, y, z)}")

    for (cx, cz), y, typ in ((polaire(90, 21.0, ICX, CEN), SOL + 1, "bonus_gros"), (polaire(172, 45.0), H_Y + 1, "cristal_gros"),
                             (polaire(186, r_in(186) + 5.0), M_Y + 1, "cristal_petit"), (polaire(270, 34.5), SOL + 1, "cristal_petit"),
                             (polaire(90, 34.5), SOL + 1, "cristal_petit"), (polaire(30, 22.0, ICX, CEN), SOL + 1, "cristal_gros"),
                             (polaire(240, 23.0, ICX, CEN), SOL + 1, "bonus_petit"), (polaire(120, 23.0, ICX, CEN), SOL + 1, "cristal_petit")):
        socle(chercher(cx, y, cz), typ)
    largage = [M(chercher(*polaire(200, 25.0, ICX, CEN)[:1], SOL + 1, polaire(200, 25.0, ICX, CEN)[1], ciel=True)),
               M(chercher(*polaire(20, 22.0, ICX, CEN)[:1], SOL + 1, polaire(20, 22.0, ICX, CEN)[1], ciel=True))]
    # Socles et largages : sur un appui, deux cases libres, a 3 blocs au moins d'un tremplin, ciel degage pour un largage
    for e in socles:
        p = o.local(e["pos"])
        if not est_support(s.nom((p[0], p[1] - 1, p[2]))) or plein(s, p) or plein(s, (p[0], p[1] + 1, p[2])):
            problemes.append(f"socle {e['type']} {e['pos']} : pas d'appui ou pas 2 cases libres")
        if any(math.dist(p, q) < 3 for q in pads):
            problemes.append(f"socle {e['type']} {e['pos']} : a moins de 3 blocs d'un tremplin")
    for w in largage:
        p = o.local(w)
        if any(plein(s, (p[0], y, p[2])) for y in range(p[1], Y)):
            problemes.append(f"largage {w} : ciel bouche")
        if not est_support(s.nom((p[0], p[1] - 1, p[2]))):
            problemes.append(f"largage {w} : rien dessous")

    feu_m = M(feu)
    objectifs = [{"id": "feu_tour", "type": "zone", "positions": [M((feu[0], TOP + 1, feu[2])), M((88, SOL + 1, 52)), M((50, SOL + 1, 52))],
                  "rayon": 4, "hauteur": 4, "points": 0}]
    for p in objectifs[0]["positions"]:
        q = o.local(p)
        if not est_support(s.nom((q[0], q[1] - 1, q[2]))):
            problemes.append(f"objectif feu_tour {p} : rien dessous")
    gimmick = {"type": "glace", "braseros": [M(p) for p in braseros], "feu": [feu_m], "objectif": "feu_tour", "rayon": 5}
    # Zones des verificateurs : les bastions et leurs glissieres (on ne doit jamais y monter depuis l'arene)
    zones_verif = [{"de": z["de"], "a": z["a"]} for z in zones]
    for cote, cases_g in glissieres.items():
        for (x, y, z) in cases_g:
            zones_verif.append({"de": M((x, y + 1, z)), "a": M((x, y + 2, z))})
    atterrissages = [M(bastions[c]["atterrissage"]) for c in bastions]
    bouts = [list(t["atterrissage"]) for t in tremplins if t["quoi"].startswith("bout")]
    cibles = {"sommet": M((feu[0] + 2, TOP + 1, feu[2])), "porte": M((88, SOL + 1, 52)), "banquise": M((50, SOL + 1, 52))}
    for i, e in enumerate(socles):
        cibles[f"socle{i}_{e['type']}"] = e["pos"]
    for i, p in enumerate(braseros):
        pres = [(p[0] + dx, p[1] + dy, p[2] + dz) for dy in (0, 1, -1) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))]
        cibles[f"brasero{i}"] = M(next(q for q in pres if est_support(s.nom((q[0], q[1] - 1, q[2]))) and not plein(s, q)
                                       and not plein(s, (q[0], q[1] + 1, q[2]))))

    data = {
        "origine": list(o.o),
        "apparitions": apparitions,
        "guichets": guichets,
        "zonesSures": zones,
        "tremplins": [dict({"pos": M(t["pos"]), "atterrissage": M(t["atterrissage"]), "apogee": t["apogee"]}) for t in tremplins],
        "socles": socles,
        "zonesLargage": largage,
        "equipement": [{"case": "barre:7", "pile": {"id": "donjon:grappin"}}],
        "gimmick": gimmick,
        "objectifs": objectifs,
        "ancrages": [M(p) for p in ancrages],
        "vueMort": [0, 150, 0],
        "mortSous": 72,
        # cibles des verificateurs (verif_zones_sures.py, verif_ancrages.py), ignorees par arene_pvp_json.py
        "zones": zones_verif,
        "saut": 4,
        "marge": 6,
        "departs": [M(tuple(tp["atterrissage"])) for tp in tremplins] + objectifs[0]["positions"],
        "atterrissages": [M(tuple(b)) for b in bouts],
        "cibles": cibles,
        "minimum": 12,
        "portee": 25,
        "couverture": 0.85,
    }

    # 15. Sorties
    s.sauver(EXPORTS / "croissant_pvp.nbt")
    ecrire_json(EXPORTS / "croissant_pvp_positions.json", dict(data, _marque="[claude-build]"))
    ecrire_poses(bastions, braseros, feu, tremplins)
    print(f"blocs : {len(s.blocs)}, tremplins : {len(tremplins)}, crevasses : {len(crevasses)}, ancrages : {len(ancrages)}, "
          f"braseros : {len(braseros)}, pistes : { {k: len(v) for k, v in pistes.items()} }, eclats : {len(eclats)}, blocs de commande : {nb_commande}")
    for p in problemes:
        print("  PROBLEME :", p)
    if not problemes:
        print("controles du build : aucun probleme")
    return problemes


def ecrire_poses(bastions, braseros, feu, tremplins):
    """Poses RouteShot « nom x y z yaw pitch [heure] », coordonnees monde de la camera, et passes des gimmicks."""
    o = ORIGINE
    w = lambda p: o.monde(p)   # noqa: E731
    lignes = ["# [claude-build] Croissant de glace (arene_pvp_croissant.py) : vue d'ensemble, zones sures, glissieres, pistes,",
              "# tour, crevasses, braseros. RouteShot : dimension=interregne:arene_croissant, en premiere personne :",
              "# .claude/oneshot/arenes-gameplay/controle-routeshot.sh. Poses croissant_zone_*_dedans : dans la zone, oeil a sol + 1,5",
              "# (pieds sous le sol de la zone, sinon la zone repousse le spectateur qui a rejoint l'arene), face au guichetier."]

    def pose(nom, p, yaw, pitch, heure=None):
        lignes.append(f"{nom} {p[0]:.1f} {p[1]:.1f} {p[2]:.1f} {yaw:.0f} {pitch:.0f}" + (f" {heure}" if heure is not None else ""))

    pose("croissant_ensemble_sud", (0.5, 150, 95), 180, 50, 6000)
    pose("croissant_ensemble_ouest", (-95, 140, 0.5), -90, 40)
    pose("croissant_ensemble_haut", (0.5, 200, 0.5), 0, 90)
    for cote in ("est", "sud", "ouest", "nord"):
        lignes.append(pose_dedans(bastions[cote], o, f"croissant_zone_{cote}_dedans"))
    # Poses retouchees au controle 2 (804fe1e5) et gardees telles quelles
    lignes.append("croissant_zone_ouest_vue_arene -10.2 96.15 7.3 110 -15")
    pose("croissant_glissiere_ouest", (-22.5, 104, 8.5), -150, 30)
    pose("croissant_glissiere_nord_profil", (8.5, 96, -32.5), 90, 10)
    pose("croissant_zone_est_porte", (16.5, 92, -12.5), -50, -10)
    pose("croissant_piste_haute", (-30.5, 96.6, 34.5), -140, 5)
    pose("croissant_piste_moyenne", (-25.0, 93.2, -13.5), -10, 5)
    pose("croissant_piste_basse", (-13.3, 89.2, 30.8), -160, 0)
    pose("croissant_tour_rampe", (40.5, 100, 16.5), 120, 15)
    t = w((feu[0] + 3, feu[1] + 1, feu[2] + 3))
    pose("croissant_tour_sommet", (t[0] + 0.5, t[1] + 0.6, t[2] + 0.5), 135, 25)
    pose("croissant_crevasse_tour", (2.5, 92, 14.5), -170, 45)
    p = w(braseros[0])
    pose("croissant_brasero", (p[0] + 3.5, p[1] + 1.6, p[2] + 3.5), 135, 20)
    # Passes des gimmicks (controle-routeshot.sh) : poses qui commencent par le prefixe, commandes passees apres l'ouverture
    lignes += ["# Blizzard tenu actif (10 min) et grand feu de la tour allume par la commande de dev",
               "#! passe|blizzard|croissant_g_blizzard_|oui|blizzardDuration=600|arene dev evenement blizzard actif;arene dev gimmick feu||"]
    pose("croissant_g_blizzard_brasero", (p[0] + 3.5, p[1] + 1.6, p[2] + 3.5), 135, 20, 6000)
    lignes.append("croissant_g_blizzard_banquise -2.5 88.62 0.5 -90 0")
    q = w(braseros[5])
    lignes.append(f"croissant_g_blizzard_brasero_rampe {q[0] + 5.6:.1f} {q[1] + 1.75:.2f} {q[2] + 5.6:.1f} 135 25")
    lignes += ["# Grand feu de la tour sans Blizzard", "#! passe|feu|croissant_g_feu_|oui||arene dev gimmick feu||"]
    t = w(feu)
    pose("croissant_g_feu_tour_proche", (t[0] + 6.5, t[1] + 3.0, t[2] + 6.5), 135, 20, 6000)
    pose("croissant_g_feu_tour_loin", (t[0] - 30.0, t[1] - 12.0, t[2] + 30.0), -135, -16)
    lignes.append("")
    CAPTURES.mkdir(parents=True, exist_ok=True)
    with open(CAPTURES / "croissant.txt", "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lignes))


def fusionner_json():
    """arene_pvp_json.py, puis le champ « sol » retire : sous l'arene, le vide (le sol de prairie ferait un tapis vert
    autour du rempart, vu depuis les bastions)."""
    ici = Path(__file__).resolve().parent
    r = subprocess.run([sys.executable, str(ici / "arene_pvp_json.py"), NOM], cwd=str(ici))
    chemin = ARENES_JSON / f"{NOM}.json"
    texte = chemin.read_text(encoding="utf-8")
    texte = re.sub(r',\n  "sol": \d+\n', "\n", texte)
    texte = re.sub(r'  "sol": \d+,\n', "", texte)
    with open(chemin, "w", encoding="utf-8", newline="\n") as f:
        f.write(texte)
    return r.returncode


if __name__ == "__main__":
    pb = main()
    code = 1 if pb else 0
    if "--json" in sys.argv:
        code |= fusionner_json()
    sys.exit(code)
