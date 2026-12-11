# [claude-build]
"""arene_pvp_jungle.py - Jungle suspendue reconstruite autour de son gimmick (chantier arenes-gameplay, conception 4.3).

Base : l'export valide atelier/exports/jungle.nbt (identique a la structure du mod), jamais le generateur jungle.py :
on ne perd aucune retouche. Ce que ce script change :
  - la structure s'agrandit de 16 blocs de chaque cote (x et z) pour accueillir les 4 nids ; l'origine recule d'autant ;
  - 4 nids (zones sures) sur des piliers isoles au-dela des plateformes d'arrivee, Y273 (16 au-dessus des arrivees),
    guichet et apparition dedans, tremplin au seuil qui lance vers la plateforme d'arrivee de son cote ;
  - 6 tremplins entre des arbres que rien ne relie, dont deux par-dessus les ponts casses (Penche -> Fromager,
    Fourche -> Pilier) ; chaque arc est calcule comme LaunchArc (Java) et controle contre le decor ;
  - des ancrages du grappin, au moins 3 par arbre (le Mort et le Rejet compris), puis completes jusqu'a ce que
    presque tout le sol praticable voie un ancrage a 25 blocs ;
  - socles, zones de largage, relique au sommet du Grand Fromager, equipement (grappin, paravoile au dos) ;
  - aucun bloc de commande.
Ecrit atelier/exports/jungle_pvp.nbt, atelier/exports/jungle_pvp_positions.json (que arene_pvp_json.py fusionne dans
le fichier d'arene, et que lisent verif_zones_sures.py et verif_ancrages.py) et mod/tools/captures-arenes/jungle.txt.
Ne lit ni n'ecrit aucune save locale.

  python atelier/scripts/arene_pvp_jungle.py
  python atelier/scripts/arene_pvp_json.py jungle
  python atelier/scripts/verif_zones_sures.py atelier/exports/jungle_pvp.nbt atelier/exports/jungle_pvp_positions.json
  python atelier/scripts/verif_ancrages.py atelier/exports/jungle_pvp.nbt atelier/exports/jungle_pvp_positions.json
"""
import math
import sys
from collections import defaultdict

from arene_pvp_commun import (ANCRAGE, ANGLE_VERS_CENTRE, BLOCS_COMMANDE, CAPTURES, DEHORS, EXPORTS, GRIMPABLES, TREMPLIN, Origine,
                              Structure, balcon, court, est_passable, est_support, habiller_zone, palette_balcon, parcours,
                              ecrire_positions, pose_dedans, theme_zone, zone_json)

ARENE = "jungle"
BASE = EXPORTS / "jungle.nbt"
ANCIENNE_ORIGINE = (-52, 226, -52)
MARGE = 16                                    # blocs ajoutes de chaque cote, en x et en z
ORIGINE = Origine(ANCIENNE_ORIGINE[0] - MARGE, ANCIENNE_ORIGINE[1], ANCIENNE_ORIGINE[2] - MARGE)

# Les 4 plateformes d'arrivee (pieds, monde) : elles deviennent les atterrissages des nids
ARRIVEES = {"est": (45, 257, 0), "sud": (0, 257, 45), "ouest": (-46, 257, 0), "nord": (-1, 257, -46)}
NID_Y = 273                                   # pieds dans le nid (monde) ; plancher en Y272
NID_ECART = 6                                 # du bord exterieur de la plateforme au seuil du nid
NID_PROFONDEUR, NID_LARGEUR, NID_HAUTEUR = 6, 7, 4
NID_APOGEE = 2
PILIER_HAUT = 24                              # hauteur du pilier sous le plancher du nid

# Les 9 arbres (pied du tronc, monde) d'apres atelier/docs/arene_jungle.md
ARBRES = {"Fromager": (3, -3), "Penche": (18, -24), "Bossu": (28, 12), "Pilier": (10, 29), "Fourche": (-20, 25),
          "Vigie": (-11, -34), "Rejet": (35, -12), "Liane": (-38, 11), "Mort": (-22, 5)}
RAYON_ARBRE = 11

# Tremplins voulus : (depart, bande Y des pieds au depart, arrivee, bande Y a l'arrivee), par ordre de preference.
# Les deux premiers remplacent les ponts casses ; les suivants relient des arbres sans pont.
TREMPLINS_VOULUS = [
    ("Penche", (277, 280), "Fromager", (270, 275)),
    ("Fourche", (266, 268), "Pilier", (258, 262)),
    ("Bossu", (271, 273), "Pilier", (258, 262)),
    ("Rejet", (262, 264), "Penche", (250, 253)),
    ("Mort", (267, 269), "Liane", (271, 275)),
    ("Fourche", (248, 250), "Mort", (245, 247)),
    ("Vigie", (276, 278), "Penche", (272, 275)),
    ("Liane", (256, 258), "Mort", (245, 247)),
    ("Pilier", (259, 261), "Bossu", (254, 256)),
    ("Fromager", (257, 259), "Rejet", (262, 264)),
]
NB_TREMPLINS = 6
APOGEES = (2.0, 3.0, 4.0, 5.0)

# Socles : (arbre, bande Y des pieds, type)
SOCLES = [("Fromager", (257, 259), "bonus_gros"), ("Pilier", (259, 261), "cristal_gros"), ("Fourche", (266, 268), "cristal_gros"),
          ("Bossu", (254, 256), "bonus_petit"), ("Penche", (250, 252), "cristal_petit"), ("Vigie", (253, 255), "cristal_petit"),
          ("Liane", (256, 258), "cristal_petit"), ("Rejet", (262, 264), "bonus_petit")]

RELIQUE = (4, 313, -3)                         # pieds au sommet du Grand Fromager (cible « sommet » de jungle_cibles.json)
ANCRAGES_PAR_ARBRE = 3
ANCRAGES_MAX = 90
PORTEE = 25
COUVERTURE_VISEE = 0.97
COUVERTURE_EXIGEE = 0.92                       # ce que verif_ancrages.py exige ; les cimes au-dessus de tout restent sans ancrage

PALETTE = palette_balcon(sol="jungle_planks", mur="jungle_wood", toit="moss_block", vitre="glass", comptoir="stripped_jungle_wood")
# Habillage (arene_pvp_commun.habiller_zone) : nid de bois, plafond de froglight ocre, montants de rondins ecorces, comptoir
# de bois de jungle, azalee en pot, balise sur socle d'emeraude
THEME = theme_zone(lumiere=("minecraft:ochre_froglight", {"axis": "y"}), montant=("minecraft:stripped_jungle_log", {"axis": "y"}),
                   comptoir=("minecraft:stripped_jungle_wood", {"axis": "y"}), comptoir_dalle="minecraft:jungle_slab", bois="jungle",
                   socle_balise="minecraft:emerald_block", deco=("minecraft:potted_flowering_azalea_bush", {}))


def w(p):
    return tuple(ORIGINE.monde(p))


def l(p):
    return ORIGINE.local(p)


# ---------------------------------------------------------------------------------------------------------------
# LaunchArc (mod/.../arena/LaunchArc.java), recopie a l'identique pour controler les arcs avant la pose

GRAVITY, DRAG_V, DRAG_AIR, MAX_SPEED, MAX_TICKS, MIN_APEX = 0.08, 0.98, 0.91, 3.9, 400, 0.5
FRICTION = 0.6                                 # planches, mousse, feuilles, bois : le frottement ordinaire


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


def solve(s, t, apex, friction=FRICTION):
    peak = max(s[1], t[1]) + max(MIN_APEX, apex)
    lo, hi = 0.0, MAX_SPEED
    for _ in range(60):
        mid = (lo + hi) / 2
        if s[1] + rise(mid) < peak:
            lo = mid
        else:
            hi = mid
    vy = hi
    capped = s[1] + rise(vy) < peak - 1e-6
    ticks = descent_ticks(vy, t[1] - s[1])
    dx, dz = t[0] - s[0], t[2] - s[2]
    dist = math.hypot(dx, dz)
    speed = 0 if dist < 1e-9 else dist / horizontal_factor(ticks, friction * DRAG_AIR)
    vx = 0 if dist < 1e-9 else dx / dist * speed
    vz = 0 if dist < 1e-9 else dz / dist * speed
    if abs(vx) > MAX_SPEED or abs(vz) > MAX_SPEED:
        cut = MAX_SPEED / max(abs(vx), abs(vz))
        vx, vz, capped = vx * cut, vz * cut, True
    return (vx, vy, vz, ticks, capped, friction)


def path(s, sol):
    vx, vy, vz, ticks, _, friction = sol
    n = int(math.ceil(min(ticks, MAX_TICKS)))
    x, y, z = s
    pts = [(x, y, z)]
    for tick in range(n):
        x, y, z = x + vx, y + vy, z + vz
        pts.append((x, y, z))
        vy = (vy - GRAVITY) * DRAG_V
        drag = friction * DRAG_AIR if tick == 0 else DRAG_AIR
        vx, vz = vx * drag, vz * drag
    return pts


SANS_COLLISION = {"air", "cave_air", "light", "structure_void", "vine", "cave_vines", "cave_vines_plant", "twisting_vines",
                  "twisting_vines_plant", "weeping_vines", "weeping_vines_plant", "short_grass", "fern", "tall_grass", "large_fern",
                  "spore_blossom", "hanging_roots", "glow_lichen", "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet",
                  "oxeye_daisy", "cornflower", "lily_of_the_valley"}


def libre_vol(s, p):
    return court(s.nom(p)) in SANS_COLLISION


def heurte(s, pts):
    """Comme ArenaVerifier.checkPad : la boite du joueur (0,6 x 1,8) libre entre le premier et le dernier point."""
    for (x, y, z) in pts[1:-1]:
        for bx in range(math.floor(x - 0.3), math.floor(x + 0.3 - 1e-9) + 1):
            for bz in range(math.floor(z - 0.3), math.floor(z + 0.3 - 1e-9) + 1):
                for by in range(math.floor(y + 0.01), math.floor(y + 1.8 - 1e-9) + 1):
                    if not libre_vol(s, (bx, by, bz)):
                        return (x, y, z)
                # une barriere ou un muret depasse d'un demi-bloc au-dessus de sa case
                dessous = (bx, math.floor(y + 0.01) - 1, bz)
                c = court(s.nom(dessous))
                if (c.endswith("_fence") or c.endswith("_wall")) and y + 0.01 < dessous[1] + 1.5:
                    return (x, y, z)
    return None


def depart_pad(pad_local, sur_le_sol):
    """Ou se tiennent les pieds (local) : sur le bloc de tremplin (3/16) pose a hauteur des pieds."""
    return (pad_local[0] + 0.5, pad_local[1] + 3 / 16, pad_local[2] + 0.5)


def vise(land_local):
    return (land_local[0] + 0.5, land_local[1], land_local[2] + 0.5)


# ---------------------------------------------------------------------------------------------------------------
# Construction

def debout(s, p):
    """Une case (pieds) ou l'on tient : appui plein dessous, deux cases libres."""
    x, y, z = p
    return est_support(s.nom((x, y - 1, z))) and libre_vol(s, p) and libre_vol(s, (x, y + 1, z))


def dessus_plein(s, p):
    """Le bloc sous ces pieds a une face du dessus pleine, comme le demande /arene verifier (isFaceSturdy UP) : ni
    feuilles, ni dalle ou escalier du bas, ni tapis."""
    b = s.get((p[0], p[1] - 1, p[2]))
    c = b.court()
    if not est_support(b.nom) or c.endswith("_leaves") or c.endswith("_carpet") or c.endswith("_trapdoor"):
        return False
    if c.endswith("_slab"):
        return str(b.props.get("type", "bottom")) in ("top", "double")
    if c.endswith("_stairs"):
        return str(b.props.get("half", "bottom")) == "top"
    return True


def large(s, p, r=1):
    """La case et ses voisines a r blocs tiennent debout : un atterrissage pardonne ±1 bloc."""
    return all(debout(s, (p[0] + dx, p[1], p[2] + dz)) for dx in range(-r, r + 1) for dz in range(-r, r + 1))


def arbre_de(pm):
    best = min(ARBRES, key=lambda k: math.hypot(pm[0] - ARBRES[k][0], pm[2] - ARBRES[k][1]))
    return best if math.hypot(pm[0] - ARBRES[best][0], pm[2] - ARBRES[best][1]) <= RAYON_ARBRE else None


def construire():
    s = Structure.charger(BASE)
    assert s.taille == (104, 90, 104), s.taille
    commandes = len(s.chercher(*BLOCS_COMMANDE))
    for p in s.chercher(*BLOCS_COMMANDE):
        del s.blocs[p]
    s.decaler(MARGE, 0, MARGE, (s.taille[0] + 2 * MARGE, s.taille[1], s.taille[2] + 2 * MARGE))
    print(f"base {BASE.name} : {len(s.blocs)} blocs, {commandes} bloc(s) de commande retire(s), structure {s.taille}, origine {ORIGINE.o}")

    # --- Les nids ---
    zones = []
    for cote, arr in ARRIVEES.items():
        dx, dz = DEHORS[cote]
        a = l(arr)
        # Le bord exterieur de la plateforme, le long de l'axe du cote, a la hauteur de son plancher
        k = 0
        while any(est_support(s.nom((a[0] + dx * (k + j), a[1] - 1, a[2] + dz * (k + j)))) for j in range(1, 4)):
            k += 1
        bord = (a[0] + dx * k, a[1] - 1, a[2] + dz * k)
        # L'atterrissage : la case large la plus proche de l'arrivee, du cote du nid
        candidats = [(abs(q[0] - a[0]) + abs(q[2] - a[2]), q) for q in
                     ((a[0] + i, a[1], a[2] + j) for i in range(-6, 7) for j in range(-6, 7)) if large(s, q)]
        candidats.sort(key=lambda c: (c[0] - 0.3 * ((c[1][0] - a[0]) * dx + (c[1][2] - a[2]) * dz), c[1]))
        atterrissage = candidats[0][1]
        lateral = atterrissage[2] if dx != 0 else atterrissage[0]
        seuil = ((bord[0] + dx * NID_ECART) if dx else lateral, l((0, NID_Y, 0))[1], (bord[2] + dz * NID_ECART) if dz else lateral)
        z = balcon(s, cote, seuil, PALETTE, largeur=NID_LARGEUR, profondeur=NID_PROFONDEUR, hauteur=NID_HAUTEUR, sortie="tremplin",
                   atterrissage=atterrissage, apogee=NID_APOGEE, tremplin_niveau="pieds")
        # Ouverture sur toute la hauteur au droit du tremplin : l'arc ne bute pas sur le linteau
        lx, lz = (1, 0) if dx == 0 else (0, 1)
        for haut in range(NID_HAUTEUR):
            s.poser((seuil[0] - dx, seuil[1] + haut, seuil[2] - dz), "air")
        # Pilier isole sous l'arriere du nid (le nid deborde de 3 blocs a l'avant, 1 sur les cotes)
        for avant in range(3, NID_PROFONDEUR):
            for lat in (-1, 0, 1):
                for haut in range(2, PILIER_HAUT):
                    rond = abs(lat) == 1 and avant in (3, NID_PROFONDEUR - 1)
                    nom = "jungle_wood" if rond else "jungle_log"
                    if haut > PILIER_HAUT - 4 and rond:
                        continue
                    s.poser((seuil[0] + dx * avant + lx * lat, seuil[1] - haut, seuil[2] + dz * avant + lz * lat), nom,
                            {"axis": "y"})
            # racines qui pendent sous le pilier, rien qui s'escalade
        for lat in (-1, 1):
            s.poser((seuil[0] + dx * 4 + lx * lat, seuil[1] - PILIER_HAUT, seuil[2] + dz * 4 + lz * lat), "mangrove_roots",
                    {"waterlogged": "false"})
        # Mousse et feuillage sur le toit (repere visuel des 4 coins, sans rien de grimpable)
        for avant in range(-1, NID_PROFONDEUR + 1):
            for lat in range(-(NID_LARGEUR // 2) - 1, NID_LARGEUR // 2 + 2):
                if (avant + lat) % 3 == 0:
                    s.poser((seuil[0] + dx * avant + lx * lat, seuil[1] + NID_HAUTEUR + 1, seuil[2] + dz * avant + lz * lat),
                            "flowering_azalea_leaves", {"distance": "1", "persistent": "true", "waterlogged": "false"})
        # Le guichetier regarde l'interieur du nid (axe lateral, vers le cote oppose a son renfoncement)
        z["angle_guichet"] = 180.0 if dx != 0 else 90.0
        habiller_zone(s, z, THEME)
        zones.append(z)
        print(f"  nid {cote} : seuil {w(seuil)}, apparition {w(z['apparition'])}, guichet {w(z['guichet'])}, atterrissage {w(atterrissage)}")
    return s, zones


def controler_arc(s, pad, land, apex):
    st = depart_pad(pad, True)
    sol = solve(st, vise(land), apex)
    if sol[4]:
        return None, "plafonne"
    pts = path(st, sol)
    bute = heurte(s, pts)
    return (sol, pts), (None if bute is None else f"heurte vers {tuple(round(v, 1) for v in w(bute))}")


def choisir_tremplins(s, sols, zones, interdits):
    tremplins, pris = [], []
    par_arbre = defaultdict(list)
    for p in sols:
        a = arbre_de(w(p))
        if a:
            par_arbre[a].append(p)
    for dep, bande_d, arr, bande_a in TREMPLINS_VOULUS:
        if len(tremplins) >= NB_TREMPLINS:
            break
        cible_arbre = l((ARBRES[arr][0], 0, ARBRES[arr][1]))
        source_arbre = l((ARBRES[dep][0], 0, ARBRES[dep][1]))
        departs = [p for p in par_arbre[dep] if bande_d[0] <= w(p)[1] <= bande_d[1] and debout(s, p)
                   and s.nom(p) == "minecraft:air" and all(math.dist(p, q) >= 4 for q in pris + interdits)]
        departs.sort(key=lambda p: math.hypot(p[0] - cible_arbre[0], p[2] - cible_arbre[2]))
        arrivees = [p for p in par_arbre[arr] if bande_a[0] <= w(p)[1] <= bande_a[1] and large(s, p) and dessus_plein(s, p)
                    and all(math.dist(p, q) >= 4 for q in pris + interdits)]
        trouve = None
        for pad in departs[:25]:
            arrivees.sort(key=lambda q: abs(math.hypot(q[0] - pad[0], q[2] - pad[2]) - 9))
            for land in arrivees[:40]:
                horizontale = math.hypot(land[0] - pad[0], land[2] - pad[2])
                if horizontale < 5:
                    continue
                # vers l'arbre d'arrivee, pas en arriere
                if math.hypot(land[0] - source_arbre[0], land[2] - source_arbre[2]) < math.hypot(pad[0] - source_arbre[0], pad[2] - source_arbre[2]):
                    continue
                for apex in APOGEES:
                    res, souci = controler_arc(s, pad, land, apex)
                    if res and not souci:
                        trouve = (pad, land, apex, res)
                        break
                if trouve:
                    break
            if trouve:
                break
        if not trouve:
            print(f"  tremplin {dep} -> {arr} : aucun arc libre trouve, saute")
            continue
        pad, land, apex, (sol, pts) = trouve
        s.poser(pad, TREMPLIN)
        pris += [pad, land]
        tremplins.append({"de": dep, "vers": arr, "pos": pad, "atterrissage": land, "apogee": apex, "ticks": sol[3]})
        print(f"  tremplin {dep} -> {arr} : {w(pad)} -> {w(land)}, apogee {apex}, {sol[3]:.1f} ticks, {math.dist(pad, land):.1f} blocs")
    return tremplins


def visible(s, oeil, cible):
    cx, cy, cz = cible[0] + 0.5, cible[1] + 0.5, cible[2] + 0.5
    d = math.dist(oeil, (cx, cy, cz))
    n = max(1, int(d * 3))
    for k in range(1, n):
        t = k / n
        p = (math.floor(oeil[0] + (cx - oeil[0]) * t), math.floor(oeil[1] + (cy - oeil[1]) * t), math.floor(oeil[2] + (cz - oeil[2]) * t))
        if p != tuple(cible) and not est_passable(s.nom(p)):
            return False
    return True


BOIS = {"jungle_wood", "jungle_log", "stripped_jungle_wood", "mangrove_log", "jungle_leaves", "azalea_leaves", "flowering_azalea_leaves",
        "jungle_planks", "moss_block"}


def choisir_ancrages(s, sols, zones, atterrissages):
    """Au moins 3 par arbre (sur le bois ou sous le feuillage, face ouverte), puis la couverture du sol."""
    echantillon = [p for p in sols if p[0] % 2 == 0 and p[2] % 2 == 0]
    yeux = [(p[0] + 0.5, p[1] + 1.6, p[2] + 0.5) for p in echantillon]

    def loin_des_zones(p):
        return all(not (z["de"][0] - 7 <= p[0] <= z["a"][0] + 7 and z["de"][1] - 7 <= p[1] <= z["a"][1] + 7
                        and z["de"][2] - 7 <= p[2] <= z["a"][2] + 7) for z in zones)

    def pas_sur_atterrissage(p):
        return all(not (abs(p[0] - q[0]) <= 2 and abs(p[2] - q[2]) <= 2 and p[1] >= q[1]) for q in atterrissages)

    candidats = []
    for p, b in s.blocs.items():
        if court(b.nom) not in BOIS:
            continue
        # une face ouverte : 3 cases d'air dans une direction horizontale, ou dessous
        for d in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
            if all(s.nom((p[0] + d[0] * k, p[1] + d[1] * k, p[2] + d[2] * k)) == "minecraft:air" for k in (1, 2, 3)):
                break
        else:
            continue
        if not loin_des_zones(p) or not pas_sur_atterrissage(p):
            continue
        candidats.append((arbre_de(w(p)), p))
    # Un candidat sur 3 suffit pour la recherche (il y en a des milliers)
    candidats = [c for i, c in enumerate(sorted(candidats, key=lambda c: c[1])) if i % 3 == 0]
    print(f"  ancrages : {len(candidats)} emplacements candidats, {len(echantillon)} cases de sol echantillonnees")

    vus = {}

    def couvre(p):
        if p not in vus:
            c = set()
            centre = (p[0] + 0.5, p[1] + 0.5, p[2] + 0.5)
            for i, oeil in enumerate(yeux):
                if math.dist(oeil, centre) <= PORTEE and visible(s, oeil, p):
                    c.add(i)
            vus[p] = c
        return vus[p]

    choisis = []
    couverts = set()

    def ecart_ok(p):
        return all(math.dist(p, q) >= 6 for q in choisis)

    for arbre in ARBRES:
        siens = [p for a, p in candidats if a == arbre]
        # trois hauteurs du tronc a l'houppier, puis la meilleure couverture dans chaque tiers
        if not siens:
            print(f"    {arbre} : aucun emplacement candidat")
            continue
        ys = sorted(p[1] for p in siens)
        tiers = [ys[0] + (ys[-1] - ys[0]) * f for f in (0.15, 0.5, 0.85)]
        for cible_y in tiers:
            proches = sorted(siens, key=lambda p: abs(p[1] - cible_y))[:120]
            meilleur = max((p for p in proches if ecart_ok(p)), key=lambda p: len(couvre(p) - couverts), default=None)
            if meilleur is not None:
                choisis.append(meilleur)
                couverts |= couvre(meilleur)
        print(f"    {arbre} : {sum(1 for p in choisis if arbre_de(w(p)) == arbre)} ancrage(s)")
    while len(choisis) < ANCRAGES_MAX and len(couverts) < COUVERTURE_VISEE * len(yeux):
        manque = set(range(len(yeux))) - couverts
        # les candidats proches d'une case non couverte
        cible = min(manque)
        oeil = yeux[cible]
        proches = sorted((p for _, p in candidats if ecart_ok(p)), key=lambda p: math.dist(oeil, p))[:150]
        meilleur = max(proches, key=lambda p: len(couvre(p) - couverts), default=None)
        if meilleur is None or not (couvre(meilleur) - couverts):
            couverts.add(cible)                       # case impossible a couvrir : on la laisse
            continue
        choisis.append(meilleur)
        couverts |= couvre(meilleur)
    for p in choisis:
        s.poser(p, ANCRAGE)
    vraie = sum(1 for i in range(len(yeux)) if any(i in couvre(p) for p in choisis)) / len(yeux)
    print(f"  ancrages poses : {len(choisis)}, sol couvert : {vraie:.1%}")
    return choisis, vraie


def choisir_socles(s, sols, interdits):
    out = []
    par_arbre = defaultdict(list)
    for p in sols:
        a = arbre_de(w(p))
        if a:
            par_arbre[a].append(p)
    for arbre, bande, typ in SOCLES:
        siens = [p for p in par_arbre[arbre] if bande[0] <= w(p)[1] <= bande[1] and large(s, p) and dessus_plein(s, p)
                 and s.nom(p) == "minecraft:air" and all(math.dist(p, q) >= 3.5 for q in interdits + [o["pos"] for o in out])]
        if not siens:
            print(f"  socle {typ} sur {arbre} : aucune case, saute")
            continue
        cx = sum(p[0] for p in siens) / len(siens)
        cz = sum(p[2] for p in siens) / len(siens)
        p = min(siens, key=lambda q: (q[0] - cx) ** 2 + (q[2] - cz) ** 2)
        out.append({"pos": p, "type": typ})
    return out


def ciel_libre(s, p):
    return all(libre_vol(s, (p[0], y, p[2])) for y in range(p[1], s.taille[1]))


def choisir_largages(s, sols, interdits):
    libres = [p for p in sols if large(s, p) and ciel_libre(s, p) and all(math.dist(p, q) >= 4 for q in interdits)]
    libres.sort(key=lambda p: (-p[1], p))
    out = []
    for p in libres:
        if all(math.hypot(p[0] - q[0], p[2] - q[2]) >= 30 for q in out):
            out.append(p)
        if len(out) == 3:
            break
    return out


def main():
    s, zones = construire()
    atterrissages_nids = [z["atterrissage"] for z in zones]

    # Le sol qu'on atteint a pied depuis les 4 atterrissages (avant les tremplins : ils ne changent pas le sol)
    sols = sorted(p for p in parcours(s, atterrissages_nids, saut_haut=1) if p[1] > 3)
    print(f"sol praticable atteint depuis les atterrissages : {len(sols)} cases")

    # Les arcs des nids, controles comme ceux des tremplins
    for z in zones:
        res, souci = controler_arc(s, z["tremplin"], z["atterrissage"], z["apogee"])
        if res is None or souci:
            sys.exit(f"nid {z['cote']} : arc du tremplin {souci or 'plafonne'}")
        print(f"  arc du nid {z['cote']} : {res[0][3]:.1f} ticks, libre")

    tremplins = choisir_tremplins(s, sols, zones, atterrissages_nids)
    if len(tremplins) < NB_TREMPLINS:
        sys.exit(f"seulement {len(tremplins)} tremplins sur {NB_TREMPLINS}")
    pads = [t["pos"] for t in tremplins]
    landings = [t["atterrissage"] for t in tremplins] + atterrissages_nids

    socles = choisir_socles(s, sols, pads + landings)
    largages = choisir_largages(s, sols, pads + landings + [o["pos"] for o in socles])
    ancrages, couverture = choisir_ancrages(s, sols, zones, landings)

    relique = l(RELIQUE)
    if not debout(s, relique) or not dessus_plein(s, relique):
        sys.exit(f"relique {RELIQUE} : on n'y tient pas debout ({s.nom((relique[0], relique[1] - 1, relique[2]))} dessous)")

    # Controles de la structure finale
    assert not s.chercher(*BLOCS_COMMANDE)
    grimpables_proches = [p for p, b in s.blocs.items() if b.nom in GRIMPABLES and any(
        z["de"][0] - 6 <= p[0] <= z["a"][0] + 6 and z["de"][1] - 6 <= p[1] <= z["a"][1] + 6 and z["de"][2] - 6 <= p[2] <= z["a"][2] + 6
        for z in zones)]
    if grimpables_proches:
        sys.exit(f"blocs grimpables pres des nids : {[w(p) for p in grimpables_proches[:5]]}")
    for t in tremplins:
        res, souci = controler_arc(s, t["pos"], t["atterrissage"], t["apogee"])
        if res is None or souci:
            sys.exit(f"tremplin {w(t['pos'])} : arc {souci} apres la pose des ancrages")
    # Ce que /arene verifier exige sous un socle et sous l'atterrissage d'un tremplin : un bloc a face pleine
    for quoi, p in [(f"socle {o['type']}", o["pos"]) for o in socles] + [("atterrissage", q) for q in landings]:
        if not dessus_plein(s, p):
            sys.exit(f"{quoi} {w(p)} : {s.get((p[0], p[1] - 1, p[2]))} dessous, pas une face pleine")

    chemin_nbt = EXPORTS / f"{ARENE}_pvp.nbt"
    s.sauver(chemin_nbt)
    print("ecrit", chemin_nbt, s.taille, len(s.blocs), "blocs")

    cibles = {"relique (sommet du Grand Fromager)": list(RELIQUE)}
    for o in socles:
        cibles[f"socle {o['type']} {w(o['pos'])}"] = list(w(o["pos"]))
    for t in tremplins:
        # le bloc du tremplin compte comme un appui pour le parcours : on se tient sur lui
        dessus = (t["pos"][0], t["pos"][1] + 1, t["pos"][2])
        cibles[f"tremplin {t['de']} -> {t['vers']}"] = list(w(dessus))
    for cote, arr in ARRIVEES.items():
        cibles[f"arrivee {cote}"] = list(w(next(z["atterrissage"] for z in zones if z["cote"] == cote)))

    data = {
        "origine": list(ORIGINE.o),
        "apparitions": [{"cote": z["cote"], "pos": list(w(z["apparition"])), "angle": ANGLE_VERS_CENTRE[z["cote"]]} for z in zones],
        "guichets": [{"cote": z["cote"], "pos": list(w(z["guichet"])), "angle": z["angle_guichet"]} for z in zones],
        "zonesSures": [zone_json(z, ORIGINE) for z in zones],
        "tremplins": [{"pos": list(w(t["pos"])), "atterrissage": list(w(t["atterrissage"])), "apogee": t["apogee"]} for t in tremplins],
        "socles": [{"pos": list(w(o["pos"])), "type": o["type"]} for o in socles],
        "zonesLargage": [list(w(p)) for p in largages],
        "equipement": [
            {"case": "barre:7", "pile": {"id": "donjon:grappin"}},
            {"case": "accessoire:back", "pile": {"id": "donjon:paravoile"}},
        ],
        "gimmick": {"type": "jungle", "relique": "relique", "paravoile": "donjon:paravoile"},
        "objectifs": [{"id": "relique", "type": "porteur", "positions": [list(RELIQUE)], "objet": "interregne:arena_relic", "points": 0}],
        "ancrages": [list(w(p)) for p in sorted(ancrages)],
        "mortSous": 218,
        # Les morts attendent au-dessus des cimes, hors de la boite : on voit toute la jungle et aucun tir ne les atteint
        "vueMort": [0, 330, 0],
        # Pour verif_zones_sures.py et verif_ancrages.py (arene_pvp_json.py ne recopie que ses champs)
        "zones": [{"de": list(w(z["de"])), "a": list(w(z["a"])), "cote": z["cote"]} for z in zones],
        "atterrissages": [list(w(p)) for p in atterrissages_nids],
        "departs": [list(w(p)) for p in atterrissages_nids],
        "cibles": cibles,
        "saut": 4,
        "minimum": 12,
        "portee": PORTEE,
        "couverture": COUVERTURE_EXIGEE,
        "_couverture_mesuree": round(couverture, 3),
        "_tremplins": [{"de": t["de"], "vers": t["vers"], "ticks": round(t["ticks"], 1)} for t in tremplins],
    }
    print("ecrit", ecrire_positions(ARENE, data))
    ecrire_captures(zones, tremplins)


def ecrire_captures(zones, tremplins):
    """Les poses RouteShot (camera, monde) : vue d'ensemble, interieur d'un nid, nid vu de l'arene, relique, tremplins, et
    les passes Orage et Porteur (controle-routeshot.sh)."""
    lignes = ["# [claude-build] poses RouteShot de la Jungle suspendue (arene_pvp_jungle.py) : nom x y z yaw pitch [heure]",
              "# dimension=interregne:arene_jungle. Prises en premiere personne par atelier/scripts/controle-routeshot.sh",
              "# Poses nid_*_interieur : dans le nid, oeil a sol + 1,5 (pieds sous le sol de la zone, sinon la zone repousse le",
              "# spectateur qui a rejoint l'arene), face au guichet et a son guichetier.",
              "ensemble_sud 0 318 92 180 28 6000",
              "ensemble_est 96 304 10 90 20",
              "ensemble_haut 0 360 1 180 89"]
    for z in zones:
        cote = z["cote"]
        dx, dz = DEHORS[cote]
        # Dedans : oeil bas (les pieds sous le sol de la zone, la zone ne chasse pas le spectateur) ; l'arene depuis le
        # seuil, comme le joueur avant de sauter
        seuil = w(z["tremplin"])
        yaw_vers_nid = {"est": -90, "ouest": 90, "sud": 0, "nord": 180}[cote]
        lignes.append(pose_dedans(z, ORIGINE, f"nid_{cote}_interieur"))
        lignes.append(f"nid_{cote}_vue_arene {seuil[0] - dx * 2 + 0.5} {seuil[1] + 1.6} {seuil[2] - dz * 2 + 0.5} {ANGLE_VERS_CENTRE[cote]} 22")
        att = w(z["atterrissage"])
        lignes.append(f"nid_{cote}_depuis_arene {att[0] - dx * 4 + 0.5} {att[1] + 1.6} {att[2] - dz * 4 + 0.5} {yaw_vers_nid} -28")
    r = RELIQUE
    lignes.append(f"relique_sommet {r[0] + 6.5} {r[1] + 3} {r[2] + 6.5} 135 25")
    lignes.append(f"fromager_pied {r[0] + 14.5} 262 {r[2] + 0.5} 90 -20")
    for i, t in enumerate(tremplins[:3]):
        p = w(t["pos"])
        q = w(t["atterrissage"])
        yaw = math.degrees(math.atan2(-(q[0] - p[0]), q[2] - p[2]))
        lignes.append(f"tremplin_{i}_{t['de'].lower()} {p[0] + 0.5 - 3 * math.sin(math.radians(-yaw))} {p[1] + 2.2} "
                      f"{p[2] + 0.5 - 3 * math.cos(math.radians(-yaw))} {yaw:.0f} 5")
    # Passes des gimmicks (controle-routeshot.sh) : poses qui commencent par le prefixe, cadrees vers le haut pour l'Orage
    # (ciel noir) ; commandes passees apres l'ouverture de l'arene
    lignes += ["# Orage tenu actif (10 min), un eclair de plus toutes les 2 s en plus de ceux de l'Orage (sur le plus haut, sinon sur",
               "# un ancrage des cimes), relique apparue a son socle au sommet du fromager",
               "#! passe|orage|orage_|oui|stormDuration=600|arene dev evenement orage actif;arene dev objectif relique|"
               "arene dev gimmick eclair|40",
               "orage_vue 30 300 40 160 8 6000",
               f"orage_cimes {r[0] + 6.5} {r[1] + 3} {r[2] + 6.5} 135 -5 6000",
               f"orage_fromager {r[0] + 14.5} 262 {r[2] + 0.5} 90 -35 6000",
               "orage_ensemble 0 318 92 180 6 6000",
               f"orage_relique_socle {r[0] + 6.5} {r[1] + 3} {r[2] + 6.5} 135 25",
               "# Relique portee par le spectateur, sans Orage (un eclair la lui ferait lacher) : la premiere pose est sur son socle,",
               "# au sommet du fromager, ou il la ramasse (hors zone sure, sinon elle tombe aussitot), tenue 10 min sans compter de prise",
               "#! passe|porteur|porteur_|oui|carrierHoldSeconds=600|arene dev objectif relique||",
               f"porteur_socle {r[0] + 0.5} {r[1] + 1.5} {r[2] + 0.5} 180 30 6000",
               f"porteur_sommet {r[0] + 0.5} {r[1] + 3} {r[2] + 4.5} 180 30",
               f"porteur_vue_fromager {r[0] + 14.5} 300 {r[2] + 0.5} 90 10",
               # Benediction du Fromager (retours 1, point 2) : meme mise en place que le porteur (relique prise sur son socle,
               # tenue 10 min), poses qui montrent l'aura doree et le porteur en plane depuis le sommet et depuis le vide
               "# Benediction du Fromager : le porteur beni, aura doree visible de partout, plane sans jauge",
               "#! passe|benediction|benediction_|oui|carrierHoldSeconds=600|arene dev objectif relique||",
               f"benediction_socle {r[0] + 0.5} {r[1] + 1.5} {r[2] + 0.5} 180 30 6000",
               f"benediction_aura {r[0] + 0.5} {r[1] + 3} {r[2] + 4.5} 180 5",
               f"benediction_vue_fromager {r[0] + 14.5} 285 {r[2] + 0.5} 90 -10",
               "benediction_ensemble 0 318 92 180 6"]
    chemin = CAPTURES / f"{ARENE}.txt"
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text("\n".join(lignes) + "\n", encoding="utf-8", newline="\n")
    print("ecrit", chemin)


if __name__ == "__main__":
    main()
