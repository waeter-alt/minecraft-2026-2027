# [claude-build]
"""arene_pvp_piege.py - Le Piege (Laboratoire du Scientifique) reconstruit pour le mode PvP (chantier arenes-gameplay, conception 4.4).

Part de l'export valide atelier/exports/piege.nbt (le generateur d'origine piege.py ne le reproduit plus : correctifs du
lieu de vie, des entites, de la voie de retour), et :
  - retire les 100 blocs de commande, les 17 plaques de pression, l'horloge a repeteurs et le bouton de remise en etat :
    tout passe en Java (ArenaTraps, PiegeGimmick) ;
  - pose 6 pieges a console declares dans gimmick.pieges (un par zone du labo) : la trappe du Noyau (plancher de la
    grande salle), les marteaux des couloirs nord et sud, le gaz des experiences ratees, les flechettes de la
    bibliotheque, le ressort du laboratoire (trappe ouverte dans la verriere) ;
  - le Noyau : disque de grille de cuivre (on voit la lave dessous) au centre de la trappe, coeur lumineux ; le socle du
    tresor est rase jusqu'a la roue, pour que la chute au centre finisse sur la roue et jamais coincee sous le plancher ;
  - couloirs nord et sud : 4 de large, 4 de haut sous les marteaux ; portes des salles relevees a 4 blocs ;
  - galeries d'observation : le toit des couloirs devient une grille de cuivre (on voit et on tire le levier d'en haut) ;
  - 4 cabines d'observation vitrees a Y99 au-dessus de la cour, une par point cardinal : apparition, guichet, sortie
    par un puits ouvert (trappe dans le plancher, colonne libre de 10 blocs, atterrissage amorti dans la cour) ;
  - tremplins de la cour vers les toits, ancrages du grappin partout, socles, objectif, positions du JSON ;
  - retours 1 (mod/docs/arenes-retours-1/4-presses.md) : gimmick.presses (les 6 tetes de laiton relevees dans le build,
    repos Y90, bas Y87, decalees de 20 ticks), gimmick.moteurs (les 2 moteurs des tapis), gimmick.dallesArc (10 dalles
    de cuivre oxyde cire, paratonnerre au plafond au-dessus : les arcs de la Surtension), poses RouteShot piege-presses-*
    et piege-surtension-*. Verification : python verif_presses_piege.py (apres arene_pvp_json.py piege).

Ecrit :
  atelier/exports/piege_pvp.nbt, atelier/exports/piege_pvp_positions.json, mod/tools/captures-arenes/piege.txt
  et, pour les verifications : atelier/exports/piege_pvp_cibles.json (verif_zones_sures, verif_ancrages, verif_acces).
Ne lit ni n'ecrit aucune save locale.

Suite :  python arene_pvp_json.py piege   (fusionne dans le JSON d'arene du mod et copie le .nbt)
         python verif_zones_sures.py ../exports/piege_pvp.nbt ../exports/piege_pvp_cibles.json
         python verif_ancrages.py ../exports/piege_pvp.nbt ../exports/piege_pvp_cibles.json
         python verif_acces.py ../exports/piege_pvp.nbt ../exports/piege_pvp_acces.json
"""
import math
import sys

import nbtlib

from arene_pvp_commun import (ANCRAGE, ARENES_JSON, parcours, CAPTURES, CONSOLE, EXPORTS, GRIMPABLES, TREMPLIN, Origine, Structure, balcon, court,
                              dans_boite, ecrire_json, ecrire_positions, est_passable, est_support, facing_vers, habiller_zone, lire_json, palette_balcon,
                              pose_dedans, retirer_blocs_commande, theme_zone, vol_tremplin, zone_json)

ARENE = "piege"
BASE = EXPORTS / "piege.nbt"
C = 52                       # centre de la structure (x et z)
SOL = 18                     # bloc du sol (Y86) ; les pieds a 19
H_MUR = SOL + 7              # toits des salles (Y93), pieds a 26
CABINE = 31                  # pieds dans les cabines (Y99) : 5 au-dessus des toits, hors de portee du saut de la Rage
ORIGINE = Origine(-52, 68, -52)

s = Structure.charger(BASE)
o = ORIGINE


def dist(x, z):
    return math.hypot(x + .5 - C, z + .5 - C)


def ang(x, z):
    return math.degrees(math.atan2(z + .5 - C, x + .5 - C)) % 360


def adiff(a, b):
    return abs((a - b + 180) % 360 - 180)


def cellule(r, a):
    a = math.radians(a)
    return math.floor(C + r * math.cos(a)), math.floor(C + r * math.sin(a))


def nom(p):
    return court(s.nom(p))


def libre(p):
    return est_passable(s.nom(p))


def appui(p):
    return est_support(s.nom(p))


# L'air explicite de l'export (fosses, tunnels, salle sous le plancher) : le format du .nbt le garde, la bibliotheque commune
# l'oublie. Sous le niveau du sol, une case absente redevient la terre du monde plat a la pose (ArenaImporter) : on le
# reecrit en cave_air, qui est de l'air pour le jeu et pour les verificateurs.
brut = nbtlib.load(str(BASE))
palette = [str(p["Name"]) for p in brut["palette"]]
AIR_EXPLICITE = {tuple(int(v) for v in b["pos"]) for b in brut["blocks"] if palette[int(b["state"])] == "minecraft:air"}
AIR_EXPLICITE = {p for p in AIR_EXPLICITE if p[1] <= SOL}
print(f"base : {BASE.name} {s.taille}, {len(s.blocs)} blocs, {len(AIR_EXPLICITE)} cases d'air explicite sous le sol", flush=True)


def vider(p):
    """Une case videe : sous le sol, de l'air explicite (sinon la pose y remettrait de la terre)."""
    p = tuple(p)
    s.blocs.pop(p, None)
    if p[1] <= SOL:
        AIR_EXPLICITE.add(p)


# =====================================================================================================================
# 1. Mecanismes de l'ancienne version : tout passe en Java
n_cmd = retirer_blocs_commande(s)
plaques = s.chercher("stone_pressure_plate")
for p in plaques:
    vider(p)
horloge = [p for p, b in s.blocs.items() if b.nom in ("minecraft:repeater", "minecraft:stone_button")]
for p in horloge:
    vider(p)
# la pierre d'amorce de l'horloge de remise en etat (au bout de la ligne de repeteurs)
for p in [(C - 14, SOL - 2, C + 22)]:
    if nom(p) == "stone":
        vider(p)
print(f"[1] blocs de commande retires : {n_cmd}, plaques : {len(plaques)}, horloge et bouton : {len(horloge)}", flush=True)

# =====================================================================================================================
# 2. La grande salle : la trappe du Noyau
# Plancher qui s'ouvre : le carre inscrit dans la salle (aucun pilier dedans) ; le bord de la salle reste, sur 1 a 4 blocs.
TRAPPE_DE, TRAPPE_A = (C - 10, SOL, C - 10), (C + 9, SOL, C + 9)
SOCLE = [(x, z) for x in range(C - 3, C + 3) for z in range(C - 3, C + 3) if dist(x, z) < 2.8]
for x, z in SOCLE:
    for y in range(9, SOL + 4):
        vider((x, y, z))
# La trappe est mortelle : sous le plancher, rien jusqu'a la lave. La roue Create (y8, caissons sur ±12), son pilier, son
# moteur et son roulement retenaient la chute 10 blocs plus bas (7 PV) et menaient au tunnel de y8 : on les retire, et le
# pilier, dans la lave, redevient de la lave. mortSous est releve au-dessus de la lave (MORT_SOUS) : la chute tue net.
LAVE_HAUT = 3                # la lave de la fosse : y2-3 (Y70-71)
MORT_SOUS = 72               # Y : entrer dans la lave de la fosse, c'est mourir (et la mort est creditee au tireur)
n_roue = 0
for x in range(C - 13, C + 13):
    for z in range(C - 13, C + 13):
        if "casing" in nom((x, 8, z)):
            vider((x, 8, z))
            n_roue += 1
for x in range(TRAPPE_DE[0], TRAPPE_A[0] + 1):
    for z in range(TRAPPE_DE[2], TRAPPE_A[2] + 1):
        for y in range(LAVE_HAUT - 1, SOL):
            if y <= LAVE_HAUT:
                if nom((x, y, z)) != "lava":
                    s.poser((x, y, z), "minecraft:lava")
            elif not libre((x, y, z)) or s.nom((x, y, z)) is not None:
                vider((x, y, z))
print(f"[2] roue retiree : {n_roue} caissons ; sous la trappe, air jusqu'a la lave (y{LAVE_HAUT})", flush=True)
for x in range(TRAPPE_DE[0], TRAPPE_A[0] + 1):
    for z in range(TRAPPE_DE[2], TRAPPE_A[2] + 1):
        d = dist(x, z)
        assert d < 15, (x, z)
        if d < 1.5:
            bloc = "minecraft:sea_lantern"                 # le coeur
        elif d < 4.6:
            bloc = "minecraft:waxed_copper_grate"          # le Noyau : on voit la lave sous ses pieds
        elif d < 5.6:
            bloc = "minecraft:waxed_cut_copper"            # le bord du Noyau, lisible de loin
        else:
            bloc = "minecraft:polished_andesite"
        s.poser((x, SOL, z), bloc)
        # rien ne reste pose sur le plancher qui s'ouvre (decor des anciennes dalles)
        for y in (SOL + 1, SOL + 2):
            if not libre((x, y, z)) and nom((x, y, z)) not in ("light",):
                vider((x, y, z))
# la chaine et la lanterne du centre, sous la passerelle : gardees (au-dessus du volume)
print("[2] grande salle : trappe", TRAPPE_DE, TRAPPE_A, flush=True)

# =====================================================================================================================
# 3. Couloirs nord et sud (marteaux) : 4 de haut sous les marteaux ; toit en grille de cuivre (galerie d'observation)
XA, XB = C - 2, C + 1
U0, U1 = 16, 33
COULOIRS = {}
for sens, cote in ((-1, "nord"), (1, "sud")):
    zs = [C - 1 - u if sens < 0 else C + u for u in range(U0, U1 + 1)]
    z0, z1 = min(zs), max(zs)
    COULOIRS[cote] = (z0, z1)
    for z in range(z0, z1 + 1):
        for x in range(XA, XB + 1):
            if nom((x, SOL + 4, z)) == "brass_casing":       # la tete basse des marteaux : 4 blocs libres dessous
                vider((x, SOL + 4, z))
            if nom((x, H_MUR, z)) in ("stone_bricks", "andesite", "smooth_stone", "cracked_stone_bricks"):
                s.poser((x, H_MUR, z), "minecraft:waxed_copper_grate")
print("[3] couloirs :", COULOIRS, flush=True)

# =====================================================================================================================
# 3b. Les presses (retours 1, point 4) : les tetes de laiton au-dessus des tapis, relevees dans le build tel qu'il est.
# Dessous de la tete au repos a SOL+4 (Y90), couches SOL+1..SOL+3 libres (Y87-89), tapis Create a SOL (Y86). Le Java les
# fait tomber en continu (PiegePresses) ; aucun bloc n'est ajoute pour elles.
REPOS = SOL + 4
PRESSES = []
for cote in ("nord", "sud"):
    z0, z1 = COULOIRS[cote]
    tetes = [z for z in range(z0, z1 + 1) if all(s.nom((x, REPOS, z)) == "create:brass_casing" for x in range(XA, XB + 1))]
    groupes = []
    for z in tetes:
        if groupes and z == groupes[-1][-1] + 1:
            groupes[-1].append(z)
        else:
            groupes.append([z])
    assert len(groupes) == 3 and all(len(g) == 2 for g in groupes), (cote, "tetes de presse attendues : 3 de 2 blocs", groupes)
    # de la grande salle vers le rempart : la vague des coups suit le sens des tapis
    groupes.sort(key=lambda g: abs(g[0] + .5 - C))
    for k, g in enumerate(groupes):
        for x in range(XA, XB + 1):
            for z in g:
                for y in range(SOL + 1, REPOS):
                    assert libre((x, y, z)), (cote, "colonne de presse bouchee", (x, y, z), nom((x, y, z)))
                assert s.nom((x, SOL, z)) == "create:belt", (cote, "pas de tapis sous la presse", (x, SOL, z), nom((x, SOL, z)))
        PRESSES.append({"id": f"presse_{cote}_{k + 1}", "couloir": cote, "de": (XA, REPOS, g[0]), "a": (XB, REPOS, g[-1])})
for i, p_ in enumerate(PRESSES):
    p_["decalage"] = i * 20
# les moteurs creatifs des tapis des couloirs (la Surtension les accelere)
MOTEURS = [p_ for p_ in s.chercher("create:creative_motor")
           if p_[1] == SOL and p_[0] == XB + 1 and any(z0 <= p_[2] <= z1 for z0, z1 in COULOIRS.values())]
assert len(MOTEURS) == 2, ("moteurs des tapis", MOTEURS)
print("[3b] presses :", [(p_["id"], p_["de"], p_["a"], p_["decalage"]) for p_ in PRESSES], "moteurs :", MOTEURS, flush=True)

# =====================================================================================================================
# 4. Portes des salles : 4 blocs de haut (la Rage y passe), 5 de large ; pas celles des couloirs (leurs murs sont la)
MURS = {"stone_bricks", "andesite", "smooth_stone", "cracked_stone_bricks", "chiseled_stone_bricks", "polished_andesite"}
portes = 0
for x in range(s.taille[0]):
    for z in range(s.taille[2]):
        d, a = dist(x, z), ang(x, z)
        ext = 34 <= d < 36 and any(adiff(a, 45 * k) * math.pi / 180 * d < 2.5 for k in range(8))
        inte = 15 <= d < 16.5 and any(adiff(a, 90 * k) * math.pi / 180 * d < 2.5 for k in range(4))
        if not (ext or inte):
            continue
        couloir = adiff(a, 90) < 12 or adiff(a, 270) < 12
        haut = SOL + 4
        for y in range(SOL + 1, haut + 1):
            if couloir and not (XA <= x <= XB):
                continue
            if nom((x, y, z)) in MURS:
                vider((x, y, z))
                portes += 1
print("[4] portes relevees et elargies :", portes, "blocs", flush=True)

# =====================================================================================================================
# 4b. La porte nord du rempart est fermee par une herse : l'arene ne sort plus sur les champs autour du rempart
for x in range(C - 5, C + 5):
    for y in range(SOL + 1, SOL + 10):
        p = (x, y, 2)
        if libre(p):
            s.poser(p, "minecraft:iron_bars")

# =====================================================================================================================
# 5. Zones des pieges (coordonnees de la structure)
# Le gaz des experiences ratees, les flechettes de la bibliotheque, le ressort du laboratoire.
GAZ_DE, GAZ_A = (63, SOL + 1, 63), (75, SOL + 4, 75)
FLECHE_DE, FLECHE_A = (19, SOL + 1, 45), (33, SOL + 3, 58)
# Le ressort : sous une trappe ouverte dans la verriere du laboratoire, il lance sur les toits (ou dans le vide de la cour)
LABO = cellule(25, 0)
RESSORT_DE, RESSORT_A = (LABO[0] - 1, SOL + 1, LABO[1] - 1), (LABO[0] + 1, SOL + 2, LABO[1] + 1)
for x in range(LABO[0] - 1, LABO[0] + 2):
    for z in range(LABO[1] - 1, LABO[1] + 2):
        for y in range(SOL + 1, H_MUR + 1):
            if not libre((x, y, z)):
                vider((x, y, z))
        s.poser((x, SOL, z), "minecraft:waxed_copper_block")
s.poser((LABO[0], SOL, LABO[1]), "minecraft:slime_block")  # le ressort, lisible : on sait ce qui va se passer
# bord de la trappe de verriere : du cuivre, pour qu'on la voie depuis le toit
for x in range(LABO[0] - 2, LABO[0] + 3):
    for z in range(LABO[1] - 2, LABO[1] + 3):
        if max(abs(x - LABO[0]), abs(z - LABO[1])) == 2 and "glass" in nom((x, H_MUR, z)):
            s.poser((x, H_MUR, z), "minecraft:waxed_cut_copper")


def console(p, face):
    s.poser(p, CONSOLE, {"facing": face, "pret": "true"})
    sous = (p[0], p[1] - 1, p[2])
    if not appui(sous):
        s.poser(sous, "minecraft:waxed_cut_copper")
    return p




# Consoles : en hauteur (galeries, passerelle, toits) ou a l'entree, toujours en vue de la zone piegee.
zn0, zn1 = COULOIRS["nord"]
zs0, zs1 = COULOIRS["sud"]
oc45 = cellule(25, 45)
oc180 = cellule(25, 180)
CONSOLES = {
    # la passerelle au-dessus du Noyau : deux pupitres sur ses bords, a la place des barreaux
    "trappe_noyau": [((C - 12, H_MUR + 1, C - 2), "south"), ((C + 11, H_MUR + 1, C + 1), "north")],
    # galeries au-dessus des couloirs : un pupitre de chaque cote, sur le toit, contre la grille
    "marteaux_nord": [((XA - 3, H_MUR + 1, zn0 + 3), "east"), ((XB + 3, H_MUR + 1, zn1 - 3), "west")],
    "marteaux_sud": [((XA - 3, H_MUR + 1, zs1 - 3), "east"), ((XB + 3, H_MUR + 1, zs0 + 3), "west")],
    # experiences ratees : sur le toit au bord de l'oculus, et dans la cour devant la porte de la salle
    "gaz_experiences": [((oc45[0] + 4, H_MUR + 1, oc45[1] - 2), "west"), (cellule(38.5, 45) + (None,), "west")],
    # bibliotheque : sur le toit au bord de l'oculus, et pres de la porte de la grande salle
    "flechettes_bibliotheque": [((oc180[0] + 2, H_MUR + 1, oc180[1] - 4), "south"), ((C - 18, SOL + 1, C - 5), "east")],
    # laboratoire : sur le toit, au bord de la trappe de verriere
    "ressort_labo": [((LABO[0] - 3, H_MUR + 1, LABO[1] + 3), "east")],
}
for trap, liste in CONSOLES.items():
    propres = []
    for pos, face in liste:
        if pos[2] is None:                                  # une case de la cour : (x, z) -> au sol
            pos = (pos[0], SOL + 1, pos[1])
        propres.append(console(pos, face))
    CONSOLES[trap] = propres
print("[5] consoles :", {k: v for k, v in CONSOLES.items()}, flush=True)

PIEGES = [
    {"id": "trappe_noyau", "type": "trappe", "volume": (TRAPPE_DE, (TRAPPE_A[0], SOL + 3, TRAPPE_A[2])), "plancher": (TRAPPE_DE, TRAPPE_A)},
    {"id": "marteaux_nord", "type": "marteaux", "volume": ((XA, SOL + 1, zn0), (XB, SOL + 3, zn1))},
    {"id": "marteaux_sud", "type": "marteaux", "volume": ((XA, SOL + 1, zs0), (XB, SOL + 3, zs1))},
    {"id": "gaz_experiences", "type": "gaz", "volume": (GAZ_DE, GAZ_A)},
    {"id": "flechettes_bibliotheque", "type": "flechettes", "volume": (FLECHE_DE, FLECHE_A)},
    {"id": "ressort_labo", "type": "ressort", "volume": (RESSORT_DE, RESSORT_A)},
]

# =====================================================================================================================
# 6. Cabines d'observation (zones sures), une par point cardinal, au-dessus de la cour, sortie par un puits ouvert
PAL = palette_balcon(sol="minecraft:waxed_copper_block", mur="minecraft:waxed_cut_copper", toit="create:brass_casing",
                     vitre="minecraft:glass", comptoir="minecraft:polished_andesite")
# Habillage (arene_pvp_commun.habiller_zone) : cabine d'atelier, plafond de froglight verte (pas d'ampoule de cuivre : la
# Surtension et la vue des lampes les comptent), montants de cuivre oxyde, paratonnerre
THEME = theme_zone(lumiere=("minecraft:verdant_froglight", {"axis": "y"}), montant="minecraft:waxed_oxidized_copper",
                   comptoir="minecraft:polished_andesite", comptoir_dalle="minecraft:polished_andesite_slab", bois="oak",
                   deco=("minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"}))
SEUILS = {"est": (C + 36, CABINE, C), "ouest": (C - 37, CABINE, C), "sud": (C, CABINE, C + 36), "nord": (C, CABINE, C - 37)}
ZONES = []
for cote, seuil in SEUILS.items():
    assert 36 <= dist(seuil[0], seuil[2]) < 37.5, (cote, dist(seuil[0], seuil[2]))
    sx, _, sz = seuil
    # le puits : colonne libre du plancher de la cabine jusqu'au sol de la cour
    for y in range(SOL + 1, CABINE):
        assert libre((sx, y, sz)), (cote, (sx, y, sz), nom((sx, y, sz)))
    assert appui((sx, SOL, sz)), (cote, "atterrissage sans sol")
    z = balcon(s, cote, seuil, PAL, largeur=7, profondeur=5, hauteur=4, sortie="chute", atterrissage=(sx, SOL + 1, sz))
    # barreaux de part et d'autre de la trappe (on voit ou l'on tombe), rien de grimpable
    dx, dz = {"est": (1, 0), "ouest": (-1, 0), "sud": (0, 1), "nord": (0, -1)}[cote]
    lx, lz = (1, 0) if dx == 0 else (0, 1)
    for k in (-1, 1):
        s.poser((sx + lx * k, CABINE, sz + lz * k), "minecraft:iron_bars")
    habiller_zone(s, z, THEME)
    ZONES.append(z)
print("[6] cabines :", [(z["cote"], z["apparition"], z["guichet"], z["tremplin"]) for z in ZONES], flush=True)

# =====================================================================================================================
# 7. Tremplins de la cour vers les toits (verticalite : galeries, consoles, passerelle)
TREMPLINS = []


def arc_libre(pad, landing):
    """La trajectoire (meme physique que LaunchArc) ne heurte rien : le corps du joueur (0,6 x 1,8) le long de l'arc."""
    depart = (pad[0] + .5, pad[1] + 3 / 16, pad[2] + .5)
    arrivee = (landing[0] + .5, landing[1], landing[2] + .5)
    _, traj = vol_tremplin(depart, arrivee, 3)
    for (x, y, zz) in traj[1:-2]:
        for u in (-0.3, 0.3):
            for w in (-0.3, 0.3):
                for h in (0.05, 0.9, 1.75):
                    if not libre((math.floor(x + u), math.floor(y + h), math.floor(zz + w))):
                        return False
    return True


def pad_ok(p):
    return libre(p) and libre((p[0], p[1] + 1, p[2])) and libre((p[0], p[1] + 2, p[2])) and appui((p[0], p[1] - 1, p[2]))         and not any(math.dist(p, q) < 3 for liste in CONSOLES.values() for q in liste)


for a in (45 + 90 * k for k in range(4)):
    choix = None
    for r_pad in (40.5, 39.5, 41.5, 38.5):
        for da in (0, 3, -3, 6, -6, 9, -9):
            px, pz = cellule(r_pad, a + da)
            pad = (px, SOL + 1, pz)
            if not pad_ok(pad):
                continue
            for r_l in (29.5, 30.5, 28.5, 31.5):
                lx_, lz_ = cellule(r_l, a + da)
                landing = (lx_, H_MUR + 1, lz_)
                if not (appui((lx_, H_MUR, lz_)) and libre(landing) and libre((lx_, H_MUR + 2, lz_))):
                    continue
                if arc_libre(pad, landing):
                    choix = (pad, landing)
                    break
            if choix:
                break
        if choix:
            break
    assert choix, ("aucun tremplin vers les toits a", a)
    s.poser(choix[0], TREMPLIN, {"facing": facing_vers(*choix)})
    TREMPLINS.append({"pos": choix[0], "atterrissage": choix[1], "apogee": 3})
print("[7] tremplins :", [(t["pos"], t["atterrissage"]) for t in TREMPLINS], flush=True)

# =====================================================================================================================
# 8. Socles (6 a 10), a 3 blocs au moins d'un tremplin, d'une console, d'un atterrissage


def hors_trappe(p):
    return p[1] > SOL + 3 or not (TRAPPE_DE[0] <= p[0] <= TRAPPE_A[0] and TRAPPE_DE[2] <= p[2] <= TRAPPE_A[2])


EVITER = [p for liste in CONSOLES.values() for p in liste] + [t["pos"] for t in TREMPLINS] + [z["atterrissage"] for z in ZONES] \
         + [t["atterrissage"] for t in TREMPLINS]


def case_socle(cible, rayon=5):
    """La case la plus proche de la cible ou un socle tient : air, appui plein dessous, 2 blocs libres, loin du reste."""
    best = None
    cx, cy, cz = cible
    for x in range(cx - rayon, cx + rayon + 1):
        for z in range(cz - rayon, cz + rayon + 1):
            p = (x, cy, z)
            if not (s.nom(p) == "minecraft:air" and libre((x, cy + 1, z)) and appui((x, cy - 1, z)) and nom((x, cy - 1, z)) != "slime_block"):
                continue
            if not hors_trappe(p) or any(math.dist(p, q) < 3 for q in EVITER):
                continue
            if any(dans_boite(p, z_["de"], z_["a"], 2) for z_ in ZONES):
                continue
            dd = math.dist(p, cible)
            if best is None or dd < best[0]:
                best = (dd, p)
    assert best, ("pas de case pour un socle pres de", cible)
    return best[1]


SOCLES = [
    ("bonus_gros", (C, H_MUR + 1, C - 1)),                     # sur la passerelle, au-dessus du Noyau
    ("cristal_gros", (C - 13, SOL + 1, C)),                    # bord ouest de la grande salle (hors trappe)
    ("cristal_gros", (C + 12, SOL + 1, C)),                    # bord est
    ("bonus_petit", cellule(41, 315) + (None,)),               # cour nord-est
    ("bonus_petit", cellule(41, 135) + (None,)),               # cour sud-ouest
    ("cristal_petit", cellule(25, 225) + (None,)),             # quartiers de vie
    ("cristal_petit", cellule(25, 315) + (None,)),             # serre
    ("cristal_petit", (C - 12, H_MUR + 1, C - 20)),            # toit nord-ouest (on y monte par les tremplins)
    ("cristal_petit", (C + 12, H_MUR + 1, C + 20)),            # toit sud-est
]
POSES = []
for type_, cible in SOCLES:
    if cible[2] is None:
        cible = (cible[0], SOL + 1, cible[1])
    p = case_socle(cible)
    POSES.append((type_, p))
    EVITER.append(p)
print("[8] socles :", POSES, flush=True)

# =====================================================================================================================
# 9. Le Noyau : la zone a tenir, au centre de la trappe ; ailleurs, l'atelier et la reserve


def case_sol(cible, rayon=4):
    best = None
    for x in range(cible[0] - rayon, cible[0] + rayon + 1):
        for z in range(cible[2] - rayon, cible[2] + rayon + 1):
            p = (x, cible[1], z)
            if libre(p) and libre((x, p[1] + 1, z)) and appui((x, p[1] - 1, z)):
                dd = math.dist(p, cible)
                if best is None or dd < best[0]:
                    best = (dd, p)
    assert best, cible
    return best[1]


NOYAU = [(C, SOL + 1, C), case_sol(cellule(25, 100) + (None,) and (cellule(25, 100)[0], SOL + 1, cellule(25, 100)[1])),
         case_sol((cellule(25, 135)[0], SOL + 1, cellule(25, 135)[1]))]
print("[9] Noyau :", NOYAU, flush=True)

# =====================================================================================================================
# 10. Ancrages du grappin : salles, cour, grande salle, couloirs, toits ; jamais a moins de 6 blocs d'une cabine


def pres_zone(p, m=7):
    """A moins de m blocs d'une cabine sur chaque axe (le verificateur balaie la boite elargie de 6 sur chaque axe)."""
    return any(dans_boite(p, z_["de"], z_["a"], m) for z_ in ZONES)


def au_dessus_atterrissage(p):
    return any(abs(p[0] - q[0]) <= 1 and abs(p[2] - q[2]) <= 1 and p[1] > q[1] for q in
               [t["atterrissage"] for t in TREMPLINS] + [z_["atterrissage"] for z_ in ZONES])


def ancrage_plafond(x, z, y_max=H_MUR - 1, y_min=SOL + 3):
    """Sous un plafond : la premiere case libre sous un bloc plein, en descendant depuis y_max."""
    for y in range(y_max, y_min - 1, -1):
        if libre((x, y, z)) and not libre((x, y + 1, z)) and nom((x, y + 1, z)) not in ("iron_bars",):
            return (x, y, z)
    return None


ANCRAGES = []


def ancrer(p):
    if p is None or pres_zone(p) or au_dessus_atterrissage(p) or not libre(p):
        return False
    if any(math.dist(p, q) < 4 for q in ANCRAGES):
        return False
    s.poser(p, ANCRAGE)
    ANCRAGES.append(p)
    return True


# Choix glouton : des emplacements accroches (sous un plafond, contre le rempart, sous la galerie du cloitre, sur
# l'anneau de la grande salle), retenus un par un tant qu'ils couvrent des cases de sol sans ancrage visible a 25 blocs
# (meme regle que verif_ancrages.py), depuis les sols ou l'on va vraiment (atteints depuis les atterrissages).
PORTEE = 25


def voit(oeil, cible):
    ox, oy, oz = oeil
    cx, cy, cz = cible[0] + 0.5, cible[1] + 0.5, cible[2] + 0.5
    d = math.dist(oeil, (cx, cy, cz))
    n = max(1, int(d * 3))
    for k in range(1, n):
        t_ = k / n
        q = (math.floor(ox + (cx - ox) * t_), math.floor(oy + (cy - oy) * t_), math.floor(oz + (cz - oz) * t_))
        if q != tuple(cible) and not libre(q):
            return False
    return True


def candidats():
    out = set()
    for x in range(2, s.taille[0] - 2):
        for z in range(2, s.taille[2] - 2):
            d = dist(x, z)
            if d >= 48:
                continue
            # sous un plafond plein (salles, couloirs, galerie du cloitre), un sur deux
            if (x + z) % 2 == 0:
                for y in range(SOL + 6, SOL + 2, -1):
                    if libre((x, y, z)) and not libre((x, y + 1, z)) and nom((x, y + 1, z)) not in ("iron_bars", "glass", "waxed_copper_grate")                        and libre((x, y - 1, z)) and libre((x, y - 2, z)):
                        out.add((x, y, z))
                        break
            # contre la face interieure du rempart, au-dessus du cloitre
            if 46 <= d < 47.5 and (x + z) % 2 == 0:
                for y in (SOL + 10, SOL + 12):
                    if libre((x, y, z)) and any(not libre((x + u, y, z + w)) for u, w in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                        out.add((x, y, z))
            # sur l'anneau de la grande salle et sur les toits des salles (piliers)
            if 12.5 <= d < 15 and (x + z) % 3 == 0 and libre((x, H_MUR + 3, z)) and not libre((x, H_MUR + 2, z)):
                out.add((x, H_MUR + 3, z))
    return [p for p in out if not pres_zone(p) and not au_dessus_atterrissage(p)
            and not any(dans_boite(p, t["volume"][0], (t["volume"][1][0], t["volume"][1][1] + 1, t["volume"][1][2])) for t in PIEGES)]


sols_jeu = parcours(s, [z_["atterrissage"] for z_ in ZONES], saut_haut=1, sol_y=SOL)
echantillon = [p for p in sols_jeu if p[0] % 2 == 0 and p[2] % 2 == 0 and not any(dans_boite(p, z_["de"], z_["a"]) for z_ in ZONES)]
yeux = {p: (p[0] + 0.5, p[1] + 1.6, p[2] + 0.5) for p in echantillon}
cands = candidats()
print(f"[10] ancrages : {len(echantillon)} cases de sol, {len(cands)} emplacements possibles", flush=True)
reste = set(echantillon)
cache = {}


def couvre(c):
    if c not in cache:
        cache[c] = {p for p in echantillon if math.dist(yeux[p], (c[0] + .5, c[1] + .5, c[2] + .5)) <= PORTEE and voit(yeux[p], c)}
    return cache[c]


while reste and len(ANCRAGES) < 60:
    best, gain = None, 0
    for c in cands:
        if any(math.dist(c, q) < 5 for q in ANCRAGES):
            continue
        g = len(couvre(c) & reste)
        if g > gain:
            best, gain = c, g
    if best is None or gain < 4:
        break
    s.poser(best, ANCRAGE)
    ANCRAGES.append(best)
    reste -= cache[best]
print(f"    {len(ANCRAGES)} ancrages, {len(reste)} cases sans ancrage visible ({1 - len(reste) / len(echantillon):.0%} couvertes)", flush=True)
print("[10] ancrages :", len(ANCRAGES), flush=True)

# =====================================================================================================================
# 10b. Dalles a arcs de la Surtension (retours 1, point 6) : 10 dalles de cuivre oxyde cire au sol, chacune sous un
# paratonnerre pendu au plafond. Jamais sur les tapis (remplacer un bloc casserait la chaine), ni sur la trappe, ni pres
# d'une zone sure, d'une console, d'un tremplin, d'un socle ou du Noyau : 2 au bord de la grande salle, 8 dans les ailes.
DALLE = "minecraft:waxed_oxidized_cut_copper"
SOLS_DALLE = {"stone_bricks", "smooth_stone", "polished_andesite", "chiseled_stone_bricks", "cracked_stone_bricks", "blackstone"}
PLAFONDS_EXCLUS = ("create:", "iron_bars", "cobweb", "lantern", "ancrage", "chain", "lightning_rod")
LOIN_DE = [q for liste in CONSOLES.values() for q in liste] + [t["pos"] for t in TREMPLINS] + [t["atterrissage"] for t in TREMPLINS] \
          + [z_["atterrissage"] for z_ in ZONES] + [q for _, q in POSES] + list(NOYAU)


def dalle_possible(x, z):
    """(y du plafond) si une dalle a arc tient en (x, SOL, z), None sinon."""
    if TRAPPE_DE[0] <= x <= TRAPPE_A[0] and TRAPPE_DE[2] <= z <= TRAPPE_A[2]:
        return None
    if XA <= x <= XB and any(z0 <= z <= z1 for z0, z1 in COULOIRS.values()):
        return None
    if nom((x, SOL, z)) not in SOLS_DALLE or not all(libre((x, y, z)) for y in range(SOL + 1, SOL + 4)):
        return None
    if any(dans_boite((x, SOL + 1, z), t["volume"][0], t["volume"][1], 1) for t in PIEGES if t["type"] in ("trappe", "ressort")):
        return None
    if any(dans_boite((x, SOL + 1, z), z_["de"], z_["a"], 6) for z_ in ZONES) or any(math.dist((x, SOL + 1, z), q) < 3 for q in LOIN_DE):
        return None
    for y in range(SOL + 4, SOL + 14):
        if not libre((x, y, z)):
            haut = s.nom((x, y, z))
            if y < SOL + 5 or not appui((x, y, z)) or any(e in haut for e in PLAFONDS_EXCLUS):
                return None
            return y
    return None


cands_salle, cands_ailes = [], []
for x in range(s.taille[0]):
    for z in range(s.taille[2]):
        d = dist(x, z)
        if not (10 <= d < 15 or 16 <= d < 34):
            continue
        plafond = dalle_possible(x, z)
        if plafond is not None:
            (cands_salle if d < 15 else cands_ailes).append((x, z, plafond))


def eparpiller(cands, n, deja):
    """n cases tirees loin les unes des autres (et des dalles deja retenues), de facon deterministe."""
    pris = []
    cands = sorted(cands)
    while len(pris) < n and cands:
        tous = deja + pris
        best = max(cands, key=lambda c: (min((math.dist(c[:2], q[:2]) for q in tous), default=1e9), -c[0], -c[1]))
        pris.append(best)
        cands = [c for c in cands if math.dist(c[:2], best[:2]) >= 4]
    assert len(pris) == n, ("pas assez de cases pour les dalles a arcs", len(pris), n)
    return pris


DALLES = eparpiller(cands_salle, 2, [])
DALLES += eparpiller(cands_ailes, 8, DALLES)
for x, z, plafond in DALLES:
    s.poser((x, SOL, z), DALLE)
    s.poser((x, plafond - 1, z), "minecraft:lightning_rod", {"facing": "down", "powered": "false", "waterlogged": "false"})
print("[10b] dalles a arcs :", [(o.monde((x, SOL, z)), plafond - SOL) for x, z, plafond in DALLES], flush=True)

# =====================================================================================================================
# 11. Controles locaux (le juge reste /arene verifier en jeu)
problemes = []
cmd = [p for p, b in s.blocs.items() if b.nom in ("minecraft:command_block", "minecraft:chain_command_block", "minecraft:repeating_command_block")]
if cmd:
    problemes.append(f"{len(cmd)} blocs de commande restants")
for z_ in ZONES:
    de, a = z_["de"], z_["a"]
    for p, b in s.blocs.items():
        if (b.nom in GRIMPABLES or b.nom == ANCRAGE) and not dans_boite(p, de, a) and dans_boite(p, de, a, 6):
            problemes.append(f"zone {z_['cote']} : {b.nom} en {o.monde(p)} a moins de 6 blocs")
    # puits : colonne libre de la trappe a l'atterrissage
    tx, ty, tz = z_["tremplin"]
    for y in range(ty, z_["atterrissage"][1], -1):
        if not libre((tx, y, tz)):
            problemes.append(f"zone {z_['cote']} : puits bouche en {o.monde((tx, y, tz))} ({nom((tx, y, tz))})")
for trap, liste in CONSOLES.items():
    for p in liste:
        if nom(p) != "interregne:arena_console".split(":")[1] and s.nom(p) != CONSOLE:
            problemes.append(f"console {trap} absente en {p}")
for p in problemes:
    print("  PROBLEME :", p)

# =====================================================================================================================
# 12. Ecriture : structure, positions (monde), cibles des verifications, poses des captures
for p in AIR_EXPLICITE:
    if p not in s.blocs:
        s.poser(p, "minecraft:cave_air")
# Deux retouches decidees apres coup, posees en dernier pour ne deplacer aucun des choix faits plus haut.
# Le plafond du ressort : il ecrase ses victimes contre le toit au lieu de les jeter dehors (Duncan, 2026-12-11).
for x in range(RESSORT_DE[0], RESSORT_A[0] + 1):
    for z in range(RESSORT_DE[2], RESSORT_A[2] + 1):
        s.poser((x, H_MUR, z), "minecraft:waxed_cut_copper")
# Les consoles des pieges du toit (toit_*, ecrits a la main dans piege.json), tournees comme par mod/tools/piege_toit.py.
for piege in lire_json(ARENES_JSON / f"{ARENE}.json")["gimmick"]["pieges"]:
    if piege["id"].startswith("toit_"):
        milieu = [(u + v) / 2 for u, v in zip(piege["volume"]["de"], piege["volume"]["a"])]
        for c in piege["consoles"]:
            s.poser(o.local(c), CONSOLE, {"facing": facing_vers(milieu, c), "pret": "true"})
s.sauver(EXPORTS / "piege_pvp.nbt")
print("ecrit", EXPORTS / "piege_pvp.nbt", len(s.blocs), "blocs", flush=True)


def m(p):
    return o.monde(p)


def boite(de, a):
    return {"de": m(de), "a": m(a)}


def devant(p):
    """La case ou l'on se tient pour tirer le levier : a cote de la console, au meme niveau."""
    for u, w in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        q = (p[0] + u, p[1], p[2] + w)
        if libre(q) and libre((q[0], q[1] + 1, q[2])) and appui((q[0], q[1] - 1, q[2])):
            return q
    raise AssertionError(f"console {p} : nulle part ou se tenir")


# la trappe tue : de chaque case du Noyau principal, colonne libre du plancher jusque sous mortSous ; aucun sol de jeu sous mortSous
for x in range(C - 4, C + 5):
    for z in range(C - 4, C + 5):
        if dist(x, z) >= 4.6:
            continue
        for y in range(SOL - 1, MORT_SOUS - o.o[1] - 2, -1):
            if not (libre((x, y, z)) or nom((x, y, z)) == "lava"):
                problemes.append(f"sous le Noyau, la chute s'arrete en {m((x, y, z))} ({nom((x, y, z))})")
                break
bas = [p for p in sols_jeu if p[1] + o.o[1] < MORT_SOUS]
if bas:
    problemes.append(f"{len(bas)} cases de sol de jeu sous mortSous ({MORT_SOUS}), ex. {m(bas[0])}")

hors = [p for p in sols_jeu if dist(p[0], p[2]) > 50]
if hors:
    print("  PROBLEME : porte ouverte ?")
    problemes.append(f"{len(hors)} cases de sol hors du rempart atteintes depuis les atterrissages (porte ouverte ?), ex. {m(hors[0])}")

ANGLE = {"est": 90, "ouest": -90, "sud": 180, "nord": 0}
# Coffres surgis du sol (arene fermee, retours 3), coordonnees monde : sol plein 3x3, hors pieges ; controles
# par /arene verifier.
ZONES_LARGAGE = [[-40, 87, -12], [9, 87, 41], [32, 87, -27]]
positions = {
    "apparitions": [{"cote": z_["cote"], "pos": m(z_["apparition"]), "angle": ANGLE[z_["cote"]]} for z_ in ZONES],
    "guichets": [{"cote": z_["cote"], "pos": m(z_["guichet"]), "angle": ANGLE[z_["cote"]]} for z_ in ZONES],
    "zonesSures": [zone_json(z_, o) for z_ in ZONES],
    "tremplins": [{"pos": m(t["pos"]), "atterrissage": m(t["atterrissage"]), "apogee": t["apogee"]} for t in TREMPLINS],
    "socles": [{"pos": m(p), "type": t} for t, p in POSES],
    "zonesLargage": ZONES_LARGAGE,
    "equipement": [{"case": "barre:7", "pile": {"id": "donjon:grappin"}}],
    "gimmick": {
        "type": "piege",
        "pieges": [dict({"id": t["id"], "type": t["type"], "consoles": [m(p) for p in CONSOLES[t["id"]]], "volume": boite(*t["volume"])},
                        **({"plancher": boite(*t["plancher"])} if "plancher" in t else {})) for t in PIEGES],
        # les lampes du labo, qui clignotent pendant la Surtension (lampes de redstone et ampoules de cuivre de la build)
        "lampes": [m(p) for p in s.chercher("redstone_lamp", "waxed_copper_bulb")],
        # les presses des couloirs (PiegePresses) : emprise de la tete, dessous au repos, plus bas atteint, decalage en ticks
        "presses": [{"id": p_["id"], "couloir": p_["couloir"], "de": m(p_["de"]), "a": m(p_["a"]), "repos": REPOS + o.o[1], "bas": SOL + 1 + o.o[1],
                     "decalage": p_["decalage"]} for p_ in PRESSES],
        # les moteurs creatifs des tapis des couloirs (Surtension)
        "moteurs": [m(p_) for p_ in MOTEURS],
        # les dalles a arcs (bloc de sol ; le paratonnerre est le premier bloc au-dessus)
        "dallesArc": [m((x, SOL, z)) for x, z, _ in DALLES],
    },
    "objectifs": [{"id": "noyau", "type": "zone", "positions": [m(p) for p in NOYAU], "rayon": 4, "hauteur": 4, "points": 0}],
    "ancrages": [m(p) for p in ANCRAGES],
    "vueMort": [0, 112, 0],
    "mortSous": MORT_SOUS,
    "sol": 86,
}
chemin = ecrire_positions(ARENE, positions)
print("ecrit", chemin, flush=True)

cibles = {
    "origine": list(o.o),
    "sol": 86,
    "zones": [{"de": m(z_["de"]), "a": m(z_["a"])} for z_ in ZONES],
    "saut": 4,
    "marge": 6,
    "atterrissages": [m(z_["atterrissage"]) for z_ in ZONES],
    "departs": [m(z_["atterrissage"]) for z_ in ZONES],
    "cibles": dict({f"socle {i} {t}": m(p) for i, (t, p) in enumerate(POSES)},
                   **{f"console {k} {i}": m(q) for k, liste in CONSOLES.items() for i, q in enumerate(map(devant, liste))},
                   **{f"tremplin {i}": m((t["pos"][0], t["pos"][1] + 1, t["pos"][2])) for i, t in enumerate(TREMPLINS)},
                   **{f"noyau {i}": m(p) for i, p in enumerate(NOYAU)},
                   **{f"atterrissage {z_['cote']}": m(z_["atterrissage"]) for z_ in ZONES}),
    "ancrages": [m(p) for p in ANCRAGES],
    "minimum": 12,
    "portee": 25,
    "pas": 2,
    "couverture": 0.95,
}
ecrire_json(EXPORTS / "piege_pvp_cibles.json", dict(cibles, _marque="[claude-build]"))

# Captures RouteShot : vue d'ensemble, interieur d'une cabine, cabine vue de la cour, Noyau, couloir, details
VUES = [
    ("ensemble", (C + 0.5, 64, C + 60.5), 180, 35),
    ("ensemble-haut", (C + 0.5, 90, C + 0.5), 0, 90),
    # la cabine est vue de devant son ouverture, dehors : une camera dans la zone sure en est chassee (zone.ejection), la
    # seconde passe filmait le mur depuis le cote ; on voit la trappe du puits, le guichet et le fond par l'ouverture
    ("cabine-interieur", (ZONES[0]["sortie"][0] - 1.5, ZONES[0]["sortie"][1] + 2.5, ZONES[0]["sortie"][2] - 3.5), -51, 16),
    # depuis la cour, sous la cabine est (le puits ouvert au-dessus)
    ("cabine-vue-cour", (C + 42.5, SOL + 2.6, C + 9.5), 155, -48),
    ("noyau", (C + 0.5, H_MUR + 2.6, C - 6.5), 0, 55),
    ("couloir-nord", (C + 0.5, SOL + 2.6, zn1 + 2.5), 180, 5),
    ("galerie-nord", (XA - 2.5, H_MUR + 2.6, (zn0 + zn1) / 2), -90, 50),
    # depuis le toit, par la trappe de la verriere : le bloc de slime du ressort en bas
    ("ressort-labo", (LABO[0] + 0.5, H_MUR + 3.6, LABO[1] + 4.5), 180, 65),
    ("hauteur-joueur", (C - 30.5, SOL + 2.6, C + 0.5), -90, 0),
]
# Gimmick en action (seconde passe, HUD visible) : Surtension, puis Surcharge du Noyau (tous les pieges, trappe comprise)
GIMMICK_COMMANDES = "arene dev evenement surtension actif;arene dev gimmick surcharge"


def vue_lampes():
    """Une camera libre a 4-7 blocs d'une lampe du labo, qui voit le plus de lampes (Surtension : elles clignotent)."""
    lampes = s.chercher("redstone_lamp", "waxed_copper_bulb")
    best = None
    for lx, ly, lz in lampes:
        for dx in range(-7, 8):
            for dz in range(-7, 8):
                if not 4 <= math.hypot(dx, dz) <= 7:
                    continue
                cam = (lx + dx, SOL + 2, lz + dz)
                if not (libre(cam) and libre((cam[0], cam[1] - 1, cam[2])) and appui((cam[0], SOL, cam[2]))):
                    continue
                oeil = (cam[0] + .5, cam[1] + .6, cam[2] + .5)
                vues = [q for q in lampes if math.dist(oeil, q) < 12 and voit(oeil, q)]
                if best is None or len(vues) > best[0]:
                    best = (len(vues), oeil, (lx, ly, lz))
    n, oeil, cible = best
    ddx, ddz = cible[0] + .5 - oeil[0], cible[2] + .5 - oeil[2]
    yaw = round(math.degrees(math.atan2(-ddx, ddz)))
    pitch = round(-math.degrees(math.atan2(cible[1] + .5 - oeil[1], math.hypot(ddx, ddz))))
    print(f"    vue des lampes : {n} lampes en vue depuis {m(tuple(math.floor(v) for v in oeil))}", flush=True)
    return oeil, yaw, pitch


lampes_oeil, lampes_yaw, lampes_pitch = vue_lampes()
VUES_GIMMICK = [
    # depuis la passerelle, sur la trappe ouverte : la fosse de lave sous le Noyau, la Surtension et la cle dans le HUD
    ("gimmick-trappe", (C + 0.5, H_MUR + 2.6, C - 6.5), 0, 55, 6000),
    # depuis le haut de la grande salle, en biais (sud-est) : le trou et la lave au fond, sans la passerelle devant
    ("gimmick-trappe-bord", (C + 7.5, H_MUR - 1.4, C + 7.5), 135, 38, None),
    ("gimmick-surtension-lampes", lampes_oeil, lampes_yaw, lampes_pitch, None),
]


def vue_dalle(dalle):
    """Une camera a 4-6 blocs d'une dalle a arc, a hauteur d'yeux, qui voit la dalle et son paratonnerre."""
    x, z, plafond = dalle
    best = None
    for dx in range(-6, 7):
        for dz in range(-6, 7):
            if not 4 <= math.hypot(dx, dz) <= 6:
                continue
            cam = (x + dx, SOL + 1, z + dz)
            if not (libre(cam) and libre((cam[0], SOL + 2, cam[2])) and appui((cam[0], SOL, cam[2]))):
                continue
            oeil = (cam[0] + .5, SOL + 2.6, cam[2] + .5)
            if voit(oeil, (x, SOL + 1, z)) and voit(oeil, (x, plafond - 2, z)):
                best = best or (oeil, dx, dz)
    assert best, ("aucune vue sur la dalle", dalle)
    oeil, dx, dz = best
    yaw = round(math.degrees(math.atan2(dx, -dz)))
    pitch = round(math.degrees(math.atan2(oeil[1] - (SOL + 1.5), math.hypot(dx, dz))))
    return oeil, yaw, pitch


VUES_PRESSES = [
    # dans l'entree du couloir nord, face au rempart : les tetes tombent sur les tapis, l'une apres l'autre
    ("piege-presses-couloir-nord", (C + 0.0, SOL + 2.6, zn1 + 1.5), 180, 10),
    # depuis la galerie au-dessus du couloir sud, a travers la grille : les tetes et leurs ombres
    ("piege-presses-galerie-sud", (XB + 3.5, H_MUR + 2.6, (zs0 + zs1) / 2 + 0.5), 90, 55),
]
def vue_arcs():
    """La camera (debout au sol ou sur un toit) qui voit le plus de dalles a arcs dans un meme cadre (entre 6 et 22 blocs,
    a +-38 degres de l'axe), puis le plus de volumes de pieges (leur signal rouge) : une rafale de captures depuis la
    finit toujours par tomber sur un arc ou un preavis (2 dalles sur 10 toutes les 1,5 s)."""
    cibles_d = [(x, SOL + 1, z) for x, z, _ in DALLES]
    cibles_p = [((t["volume"][0][0] + t["volume"][1][0]) // 2, t["volume"][0][1], (t["volume"][0][2] + t["volume"][1][2]) // 2) for t in PIEGES]
    best = None
    for x in range(s.taille[0]):
        for z in range(s.taille[2]):
            if not any(math.dist((x, z), (q[0], q[2])) < 22 for q in cibles_d):
                continue
            for pied in (SOL + 1, H_MUR + 1):
                cam = (x, pied, z)
                if not (libre(cam) and libre((x, pied + 1, z)) and appui((x, pied - 1, z))):
                    continue
                if any(dans_boite(cam, z_["de"], z_["a"], 2) for z_ in ZONES):
                    continue
                oeil = (x + .5, pied + 1.6, z + .5)
                vues_d = [q for q in cibles_d if 6 <= math.dist(oeil, q) < 22 and voit(oeil, q)]
                if len(vues_d) < 2:
                    continue
                vues_p = [q for q in cibles_p if math.dist(oeil, q) < 26 and voit(oeil, q)]

                def cap(q):
                    return math.degrees(math.atan2(-(q[0] + .5 - oeil[0]), q[2] + .5 - oeil[2]))
                for yaw in range(-180, 180, 5):
                    nd = [q for q in vues_d if adiff(cap(q), yaw) <= 38]
                    np_ = [q for q in vues_p if adiff(cap(q), yaw) <= 38]
                    cle = (len(nd), len(np_), -sum(math.dist(oeil, q) for q in nd))
                    if best is None or cle > best[0]:
                        best = (cle, oeil, yaw, nd)
    cle, oeil, yaw, nd = best
    # le regard plonge vers les dalles en vue
    moy = sum(math.hypot(q[0] + .5 - oeil[0], q[2] + .5 - oeil[2]) for q in nd) / len(nd)
    pitch = round(math.degrees(math.atan2(oeil[1] - (SOL + 1), moy)))
    print(f"    vue des arcs : {cle[0]} dalles et {cle[1]} pieges en vue depuis {m(tuple(math.floor(v) for v in oeil))}, yaw {yaw}", flush=True)
    return oeil, yaw, pitch


dalle_oeil, dalle_yaw, dalle_pitch = vue_dalle(DALLES[2])
arcs_oeil, arcs_yaw, arcs_pitch = vue_arcs()
# Un arc ne dure qu'une seconde sur une dalle tiree au hasard : une pose figee le rate presque toujours (retours 1,
# controle du tour 1). Rafales : chaque pose attend "settle" ticks (3 s), donc 6 captures de la vue aux arcs couvrent
# 18 s, soit 12 vagues de 2 dalles ; la dalle de pres est prise 3 fois.
RAFALE_ARCS = 6
RAFALE_DALLE = 3
VUES_SURTENSION = [("piege-surtension-couloir-sud", (C + 0.0, SOL + 2.6, zs0 - 1.5), 0, 10)] \
    + [(f"piege-surtension-arcs-{k + 1}", arcs_oeil, arcs_yaw, arcs_pitch) for k in range(RAFALE_ARCS)] \
    + [("piege-surtension-dalle" + (f"-{k + 1}" if k else ""), dalle_oeil, dalle_yaw, dalle_pitch) for k in range(RAFALE_DALLE)]
CAPTURES.mkdir(parents=True, exist_ok=True)
with open(CAPTURES / "piege.txt", "w", encoding="utf-8", newline="\n") as f:
    f.write("# [claude-build] poses RouteShot du Piege (arene_pvp_piege.py) : nom x y z yaw pitch [heure]\n")
    f.write("# dimension=interregne:arene_piege, en premiere personne : atelier/scripts/controle-routeshot.sh\n")
    f.write("# Poses zone-*-dedans : dans la zone, oeil a sol + 1,5 (pieds sous le sol de la zone, sinon la zone repousse le\n")
    f.write("# spectateur qui a rejoint l'arene), face au guichetier.\n")
    for i, (nom_, (x, y, z), yaw, pitch) in enumerate(VUES):
        wx, wy, wz = x + o.o[0], y + o.o[1], z + o.o[2]
        f.write(f"{nom_} {wx:.1f} {wy:.1f} {wz:.1f} {yaw} {pitch}" + (" 6000" if i == 0 else "") + "\n")
        if nom_ == "ensemble-haut":
            for cote in ("est", "sud", "ouest", "nord"):
                f.write(pose_dedans(next(q for q in ZONES if q["cote"] == cote), o, f"zone-{cote}-dedans") + "\n")
    # Retours 1 : les presses en cadence (il faut un joueur dans l'arene pour que l'horloge tourne), puis la Surtension
    # refaite (presses a double cadence, dalles a arcs, lampes)
    f.write("# Presses des couloirs en cadence (retours 1, point 4)\n")
    f.write("#! passe|presses|piege-presses|oui||||\n")
    for nom_, (x, y, z), yaw, pitch in VUES_PRESSES:
        wx, wy, wz = x + o.o[0], y + o.o[1], z + o.o[2]
        f.write(f"{nom_} {wx:.1f} {wy:.1f} {wz:.1f} {yaw} {pitch}\n")
    f.write("# Surtension refaite tenue active (10 min) : presses a double cadence, dalles a arcs, lampes (retours 1, point 6) ;\n")
    f.write("# rafales piege-surtension-arcs-* et -dalle* : un arc dure 1 s sur 2 dalles tirees parmi 10, une pose seule le rate\n")
    f.write("#! passe|surtension-refaite|piege-surtension|oui|surgeDuration=600|arene dev evenement surtension actif||\n")
    for nom_, (x, y, z), yaw, pitch in VUES_SURTENSION:
        wx, wy, wz = x + o.o[0], y + o.o[1], z + o.o[2]
        f.write(f"{nom_} {wx:.1f} {wy:.1f} {wz:.1f} {yaw} {pitch}\n")
    # Passe du gimmick declenche (controle-routeshot.sh) : poses gimmick-*, commandes passees apres l'ouverture de l'arene
    f.write("# Surtension tenue active (10 min), Surcharge du Noyau declenchee (trappe comprise)\n")
    f.write("#! passe|surtension|gimmick-|oui|surgeDuration=600|" + GIMMICK_COMMANDES + "||\n")
    for nom_, (x, y, z), yaw, pitch, heure in VUES_GIMMICK:
        wx, wy, wz = x + o.o[0], y + o.o[1], z + o.o[2]
        f.write(f"{nom_} {wx:.1f} {wy:.1f} {wz:.1f} {yaw} {pitch}" + (f" {heure}" if heure else "") + "\n")
print("ecrit", CAPTURES / "piege.txt", flush=True)
sys.exit(1 if problemes else 0)
