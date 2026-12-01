# [claude-build]
"""
souffles_iles.py - autour du Puits (etape 1), des aides d'essai qui ne font pas partie du donjon fini :
- l'ile d'arrivee, son pupitre (un bouton par perchoir, le levier du Grand Souffle), la vitrine des nouveaux blocs, trois vignettes
  d'apres les images (galerie doree et canal, salle au lierre, escalier blanc sur un champ de tulipes) et le tunnel bleu qui mene au Puits ;
- la mer de nuages autour du Puits ;
- les trois essais des gestes risques : l'ancrage a viser en plein vol, le vide a franchir en lachant le grappin, le bond de la Citerne
  suivi de l'ancrage.
Memes coordonnees que souffles_puits.py. construire(infos) ajoute a `infos` les plateformes, boutons et panneaux, et rend (vitrine, essais).
"""
import math

import souffles_puits as puits
from suspendu_outils import AIR, S, h01

SOL = puits.SOL
ARRIVEE = (9.5, SOL + 1, 42.5, 180)
TUNNEL_X, TUNNEL_Z = 9, (19, 36)
PUPITRE = ((14, 38, "etage1", "Balcon 1"), (16, 38, "etage2", "Balcon 2"), (18, 38, "etage3", "Balcon 3"), (20, 38, "etage4", "Balcon 4"),
           (14, 44, "vol_depart", "Essai ancrage"), (16, 44, "vide_depart", "Essai du vide"), (18, 44, "citerne_depart", "Essai citerne"),
           (22, 38, "jetee", "La jetée"), (24, 38, "quai", "Petit Souffle"))
LEVIER_PUPITRE = (20, SOL + 2, 44)
VITRINE_Z = (53, 59)
VITRINE = (("pierre_blonde", "colonne_blonde", "arc_blond", "margelle_blanche", "carreaux_bassin", "enduit_ciel", "dalle_lumineuse",
            "plafond_lames", "nuage", "coeur_bleu"),
           ("garde_corps", "parterre_mauve", "parterre_rose_bleu", "parterre_pastel", "parterre_flamboyant", "cerisier_grappe",
            "lierre_rideau", "racines_pendantes", "manche_a_air", "levier_girouette"))
NOMS_VITRINE = {"pierre_blonde": ("Pierre", "blonde"), "colonne_blonde": ("Colonne", ""), "arc_blond": ("Arc", ""),
                "margelle_blanche": ("Margelle", ""), "carreaux_bassin": ("Carreaux", "de bassin"), "enduit_ciel": ("Enduit", "bleu ciel"),
                "dalle_lumineuse": ("Dalle", "lumineuse"), "plafond_lames": ("Plafond", "à lames"), "nuage": ("Nuage", ""),
                "coeur_bleu": ("Cœur bleu", ""), "garde_corps": ("Garde-corps", ""), "parterre_mauve": ("Parterre", "mauve"),
                "parterre_rose_bleu": ("Parterre", "rose et bleu"), "parterre_pastel": ("Parterre", "pastel"),
                "parterre_flamboyant": ("Parterre", "flamboyant"), "cerisier_grappe": ("Cerisier", ""), "lierre_rideau": ("Lierre", ""),
                "racines_pendantes": ("Racines", ""), "manche_a_air": ("Manche", "à air"), "levier_girouette": ("Levier-", "girouette")}

# les essais : sol de depart et d'arrivee (x0, x1, z0, z1, y), ancrage
ESSAIS = {
    "vol_depart": ((32, 37, -34, -29), 30), "vol_arrivee": ((66, 72, -34, -29), 36),
    "vide_depart": ((32, 37, -18, -13), 30), "vide_arrivee": ((60, 65, -18, -13), 33),
    "citerne_depart": ((32, 38, 6, 13), 28), "citerne_corniche": ((48, 55, 6, 13), 38),
}
ANCRAGES = {"vol": (57, 42, -32), "vide": (49, 40, -16), "citerne": (50, 41, 10)}
CITERNE_EAU = ((40, 47, 6, 13), (20, 27))                                   # emprise, fond et dernier bloc d'eau


def boite(blocs, x0, x1, y0, y1, z0, z1, etat):
    for p in puits.boite_cases(x0, x1, y0, y1, z0, z1):
        if etat is None:
            blocs.pop(p, None)
        else:
            blocs[p] = etat


def ilot(blocs, x0, x1, z0, z1, y, dessus, profondeur=5, graine=0):
    """Une petite ile : un dessus plat arrondi aux coins, un dessous de roche qui s'effile, quelques racines."""
    cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
    rx, rz = (x1 - x0) / 2 + 0.6, (z1 - z0) / 2 + 0.6
    for k in range(profondeur):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                d = abs((x - cx) / rx) ** 4 + abs((z - cz) / rz) ** 4
                if d <= 1.25 - k * (1.2 / profondeur) + 0.3 * (h01(x, k, z, graine) - 0.5):
                    blocs[(x, y - k, z)] = dessus if k == 0 else S("mossy_cobblestone" if k == 1 else "tuff" if h01(x, k, z, 3) < 0.5 else "stone")
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            colonne = [y - k for k in range(profondeur) if (x, y - k, z) in blocs]
            if colonne and h01(x, 9, z, graine + 1) < 0.09:
                for k in range(1, 2 + int(h01(x, 8, z, graine) * 3)):
                    blocs[(x, min(colonne) - k, z)] = S("donjon:racines_pendantes")


def panneau(infos, pos, lignes, rotation=0):
    infos["panneaux"].append({"pos": pos, "rotation": rotation, "lignes": [l for l in lignes]})


def bouton(blocs, infos, x, y, z, vers, texte, face_panneau=None):
    """Un bouton sur son socle blanc ; son panneau derriere lui (ou a cote)."""
    blocs[(x, y, z)] = S("quartz_block")
    blocs[(x, y + 1, z)] = S("stone_button", face="floor", facing="north", powered=False)
    infos["boutons"].append({"pos": (x, y + 1, z), "vers": vers})
    px, pz = face_panneau if face_panneau else (x, z - 1)
    blocs[(px, y, pz)] = S("quartz_block")
    panneau(infos, (px, y + 1, pz), texte.split("|"))


def _tunnel(blocs):
    """Le tunnel rond bleu ciel, ouvert aux deux bouts, avec son allee d'herbe et ses fleurs en boules (image 5)."""
    for z in range(TUNNEL_Z[0], TUNNEL_Z[1] + 1):
        for x in range(TUNNEL_X - 6, TUNNEL_X + 7):
            for y in range(SOL - 1, SOL + 8):
                d = math.hypot(x - TUNNEL_X, y - (SOL + 2.2))
                if y == SOL - 1 and abs(x - TUNNEL_X) <= 4:
                    blocs[(x, y, z)] = S("stone")
                elif y == SOL and abs(x - TUNNEL_X) <= 4:
                    blocs[(x, y, z)] = S("grass_block", snowy=False)
                elif y > SOL and 3.4 <= d < 4.7 and z >= 21:
                    blocs[(x, y, z)] = S("sea_lantern") if (x == TUNNEL_X and d >= 3.4 and z % 5 == 3) else S("donjon:enduit_ciel")
                elif y > SOL and d < 3.4:
                    blocs[(x, y, z)] = AIR
        for dx in (-3, -2, 2, 3):
            if (abs(dx) == 3 or h01(dx, 0, z, 61) < 0.5) and z >= 20:
                blocs[(TUNNEL_X + dx, SOL + 1, z)] = S("donjon:parterre_pastel")


def _vitrine(blocs, infos):
    for rang, z in zip(VITRINE, VITRINE_Z):
        for i, n in enumerate(rang):
            x = -7 + 3 * i
            herbe = n.startswith("parterre")
            blocs[(x, SOL + 1, z)] = S("grass_block", snowy=False) if herbe else S("quartz_block")
            y = SOL + 2
            if n == "colonne_blonde":
                blocs[(x, y, z)] = blocs[(x, y + 1, z)] = S("donjon:colonne_blonde", axis="y")
            elif n == "arc_blond":
                blocs[(x, y, z)] = S("donjon:arc_blond", facing="south", cote="droite")
                blocs[(x + 1, y, z)] = S("donjon:arc_blond", facing="south", cote="gauche")
            elif n == "margelle_blanche":
                blocs[(x, y, z)] = S("donjon:margelle_blanche", type="bottom", waterlogged=False)
            elif n == "plafond_lames":
                blocs[(x, y, z)] = S("donjon:plafond_lames", axis="x")
            elif n == "garde_corps":
                blocs[(x, y, z)] = S("donjon:garde_corps", north=False, south=False, east=True, west=True, waterlogged=False)
            elif n in ("cerisier_grappe", "lierre_rideau", "racines_pendantes"):
                blocs[(x, y, z)] = S(f"donjon:{n}")
                blocs[(x, y + 1, z)] = puits.feuilles("cherry" if n == "cerisier_grappe" else "oak" if n == "lierre_rideau" else "azalea")
            elif n == "manche_a_air":
                blocs[(x, y, z)] = S("donjon:manche_a_air", facing="east", force=2)
            elif n == "levier_girouette":
                blocs[(x, y, z)] = S("donjon:levier_girouette", face="floor", facing="north", powered=False)
            else:
                blocs[(x, y, z)] = S(f"donjon:{n}")
            blocs[(x, SOL + 1, z + 1)] = S("quartz_slab", type="bottom", waterlogged=False)
            panneau(infos, (x, SOL + 2, z + 1), NOMS_VITRINE[n])


def _vignette_galerie(blocs):
    """Image 1 : un canal clair borde de blanc, des colonnes dorees et leurs arcs, des cerisiers, des massifs flamboyants."""
    for z in range(37, 50):
        for x in (-5, -4):
            blocs[(x, SOL - 1, z)] = S("donjon:carreaux_bassin")
            blocs[(x, SOL, z)] = S("water", level=0)
        for x in (-6, -3):
            blocs[(x, SOL, z)] = S("donjon:margelle_blanche", type="double", waterlogged=False)
    for z in (36, 50):
        for x in range(-6, -2):
            blocs[(x, SOL, z)] = S("donjon:margelle_blanche", type="double", waterlogged=False)
    for z in range(37, 50, 4):
        for y in range(SOL + 1, SOL + 7):
            blocs[(-9, y, z)] = S("donjon:colonne_blonde", axis="y")
    for z0 in range(37, 46, 4):
        for k, cote in ((1, "gauche"), (3, "droite")):
            blocs[(-9, SOL + 6, z0 + k)] = S("donjon:arc_blond", facing="east", cote=cote)
        blocs[(-9, SOL + 6, z0 + 2)] = S("donjon:pierre_blonde")
    for z in range(36, 50):
        for y in (SOL + 7, SOL + 8):
            blocs[(-9, y, z)] = S("donjon:pierre_blonde")
        for x in (-8, -7):
            if h01(x, 0, z, 63) < 0.8:
                blocs[(x, SOL + 1, z)] = S("donjon:parterre_flamboyant")
            if h01(x, 1, z, 65) < 0.55:
                blocs[(x, SOL + 7, z)] = puits.feuilles("cherry")
                if h01(x, 2, z, 67) < 0.75:
                    blocs[(x, SOL + 6, z)] = S("donjon:cerisier_grappe")
        if h01(-2, 0, z, 69) < 0.7:
            blocs[(-2, SOL + 1, z)] = S("donjon:parterre_flamboyant")


def _vignette_lierre(blocs):
    """Image 2 : des piliers clairs envahis, un sol de mousse, un plafond a dalles lumineuses."""
    for x in range(21, 28):
        for z in range(47, 52):
            blocs[(x, SOL, z)] = S("moss_block")
            blocs[(x, SOL + 6, z)] = S("donjon:dalle_lumineuse") if x % 3 == 0 and z % 2 else S("white_concrete")
    for x in (21, 24, 27):
        for z in (47, 51):
            for y in range(SOL + 1, SOL + 6):
                blocs[(x, y, z)] = S("white_concrete")
    for x in range(21, 28):
        for z in (48, 50):
            if h01(x, 0, z, 71) < 0.6:
                for k in range(1, 2 + int(h01(x, 1, z, 73) * 4)):
                    blocs[(x, SOL + 6 - k, z)] = S("donjon:lierre_rideau")
        if h01(x, 2, 49, 75) < 0.3:
            blocs[(x, SOL + 1, 49)] = S("flowering_azalea")


def _vignette_escalier(blocs):
    """Image 3 : un escalier blanc en vis, son garde-corps de verre, un champ de tulipes roses et d'etoiles bleues."""
    cx, cz = 25, 60
    for x in range(cx - 4, cx + 4):
        for z in range(cz - 5, cz + 5):
            blocs.setdefault((x, SOL, z), S("grass_block", snowy=False))
            if blocs[(x, SOL, z)][0] == "minecraft:grass_block" and math.hypot(x - cx, z - cz) > 2.6:
                blocs[(x, SOL + 1, z)] = S("donjon:parterre_rose_bleu")
    for y in range(SOL + 1, SOL + 11):
        blocs[(cx, y, cz)] = S("quartz_pillar", axis="y")
    anneau = [(1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0), (-1, -1), (0, -1), (1, -1)]
    for k in range(16):
        dx, dz = anneau[k % 8]
        y = SOL + 1 + k // 2
        blocs[(cx + dx, y, cz + dz)] = S("smooth_quartz_slab", type="bottom" if k % 2 == 0 else "top", waterlogged=False)
        ex, ez = cx + 2 * dx, cz + 2 * dz
        if abs(dx) + abs(dz) and k > 1:
            blocs[(ex, y, ez)] = S("smooth_quartz_slab", type="top", waterlogged=False)
            blocs[(ex, y + 1, ez)] = S("donjon:garde_corps", north=dz == 0, south=dz == 0, east=dx == 0, west=dx == 0, waterlogged=False)


def _arrivee(blocs, infos):
    ilot(blocs, -11, 29, 35, 65, SOL, S("grass_block", snowy=False), 7, 81)
    for x in range(TUNNEL_X - 1, TUNNEL_X + 2):                               # l'allee, du tunnel a la vitrine
        for z in range(35, 52):
            blocs[(x, SOL, z)] = S("smooth_quartz")
    for x in range(-8, 22):
        blocs[(x, SOL, 51)] = blocs[(x, SOL, 56)] = S("smooth_quartz")
    for x, z, vers, texte in PUPITRE:
        bouton(blocs, infos, x, SOL + 1, z, vers, texte)
    x, y, z = LEVIER_PUPITRE
    blocs[(x, y - 1, z)] = S("quartz_block")
    blocs[(x, y, z)] = S("donjon:levier_girouette", face="floor", facing="north", powered=False)
    blocs[(x, y - 1, z - 1)] = S("quartz_block")
    panneau(infos, (x, y, z - 1), ("Grand", "Souffle"))
    infos["leviers_grand"].append(LEVIER_PUPITRE)
    _vitrine(blocs, infos)
    _vignette_galerie(blocs)
    _vignette_lierre(blocs)
    _vignette_escalier(blocs)
    for x, z in ((-8, 63), (0, 64), (14, 64), (1, 38), (28, 54)):                    # quelques cerisiers
        for y in range(SOL + 1, SOL + 5):
            blocs[(x, y, z)] = S("cherry_log", axis="y")
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                for dy in range(0, 3):
                    if abs(dx) + abs(dz) + dy * 1.5 <= 3.5:
                        blocs.setdefault((x + dx, SOL + 4 + dy, z + dz), puits.feuilles("cherry"))
                if abs(dx) + abs(dz) == 2 and h01(x + dx, 0, z + dz, 83) < 0.6:
                    blocs.setdefault((x + dx, SOL + 3, z + dz), S("donjon:cerisier_grappe"))
    for x in range(-10, 29):                                                    # des fleurs sur l'herbe libre
        for z in range(36, 65):
            if (blocs.get((x, SOL, z), AIR)[0] == "minecraft:grass_block" and (x, SOL + 1, z) not in blocs and h01(x, 0, z, 85) < 0.2
                    and not (6 <= x <= 25 and 36 <= z <= 46)):
                blocs[(x, SOL + 1, z)] = puits.parterre(x, z, 3)
    for dx in (-1, 0, 1):                                                       # l'arrivee reste degagee
        for dz in (-1, 0, 1):
            for dy in (1, 2, 3):
                blocs.pop((int(ARRIVEE[0]) + dx, SOL + dy, int(ARRIVEE[2]) + dz), None)
    infos["plateformes"]["arrivee"] = puits.plateforme("L'île d'arrivée", SOL, -11, 29, 35, 65, (9.5, 37.0), ARRIVEE, False)


def _nuages(blocs, interdits):
    """La mer de nuages autour de l'ile, plus basse que le bassin."""
    for k in range(34):
        a = 2 * math.pi * k / 34 + h01(k, 0, 0, 91)
        d = 34 + 30 * h01(k, 1, 0, 92)
        cx, cz, cy = d * math.cos(a), d * math.sin(a), -10 + 12 * h01(k, 2, 0, 93)
        rx, ry = 4 + 6 * h01(k, 3, 0, 94), 1.4 + 1.4 * h01(k, 4, 0, 95)
        for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
            for z in range(int(cz - rx) - 1, int(cz + rx) + 2):
                for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
                    e = ((x - cx) / rx) ** 2 + ((z - cz) / rx) ** 2 + ((y - cy) / ry) ** 2
                    if e + 0.3 * (h01(x, y, z, 96) - 0.5) < 1 and (x, y, z) not in interdits and puits.r_de(x, z) > 27:
                        blocs[(x, y, z)] = S("donjon:nuage")


def _essais(blocs, infos):
    for cle, ((x0, x1, z0, z1), y) in ESSAIS.items():
        nom = {"vol_depart": "Essai ancrage", "vol_arrivee": "Essai ancrage", "vide_depart": "Essai du vide",
               "vide_arrivee": "Essai du vide", "citerne_depart": "Essai citerne", "citerne_corniche": "La corniche"}[cle]
        if cle == "citerne_corniche":
            continue
        ilot(blocs, x0, x1, z0, z1, y, S("smooth_quartz"), 5, len(cle) * 7)
    for cle, ((x0, x1, z0, z1), y) in ESSAIS.items():
        mx, mz = (x0 + x1) / 2 + 0.5, (z0 + z1) / 2 + 0.5
        perche = (x0 + 2.5, y + 1, mz, -90) if cle != "citerne_corniche" else (x1 - 2.5, y + 1, mz, 90)
        infos["plateformes"][cle] = puits.plateforme(cle, y, x0, x1, z0, z1, (x1 + 1.0, mz), perche, False)
    # 1. l'ancrage a viser en plein vol : 28 blocs de vide, l'arrivee 6 plus haut
    ax, ay, az = ANCRAGES["vol"]
    # 2. le vide a franchir : 22 blocs, l'arrivee 3 plus haut, un ancrage au-dessus du milieu
    vx, vy, vz = ANCRAGES["vide"]
    for x, y, z in ((ax, ay, az), (vx, vy, vz)):
        blocs[(x, y, z)] = S("donjon:ancrage")
        for k in range(1, 5):
            blocs[(x, y + k, z)] = S("chain", axis="y", waterlogged=False)
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                if abs(dx) + abs(dz) < 4:
                    blocs[(x + dx, y + 5, z + dz)] = puits.feuilles("azalea")
    # 3. la citerne : un bassin de 8 sur 8, une corniche 11 blocs au-dessus de l'eau, l'ancrage cache 2 blocs en retrait de sa levre
    (x0, x1, z0, z1), (bas, haut) = CITERNE_EAU
    cx0, cx1, _, _ = ESSAIS["citerne_corniche"][0]
    niveau = ESSAIS["citerne_corniche"][1]
    ilot(blocs, x0 - 1, cx1, z0 - 1, z1 + 1, bas - 1, S("donjon:carreaux_bassin"), 5, 87)
    boite(blocs, x0 - 1, cx0, bas - 1, haut + 1, z0 - 1, z1 + 1, S("donjon:carreaux_bassin"))
    boite(blocs, x0, x1, bas, haut, z0, z1, S("water", level=0))
    boite(blocs, x0, x1, haut + 1, niveau + 4, z0, z1, None)
    boite(blocs, x0 - 1, x0 - 1, haut + 1, haut + 1, z0, z1, S("donjon:margelle_blanche", type="bottom", waterlogged=False))
    sol = ESSAIS["citerne_depart"][1]
    boite(blocs, ESSAIS["citerne_depart"][0][0], x0 + 1, sol + 3, sol + 3, z0 - 1, z1 + 1, S("donjon:carreaux_bassin"))    # la voute basse :
    for z in (z0 - 1, z1 + 1):                                                                        # du depart, on ne voit pas la corniche
        boite(blocs, ESSAIS["citerne_depart"][0][0], ESSAIS["citerne_depart"][0][0], sol + 1, sol + 2, z, z, S("donjon:colonne_blonde", axis="y"))
    boite(blocs, cx0, cx0 + 1, bas, niveau, z0 - 1, z1 + 1, S("donjon:pierre_blonde"))               # la falaise, sous la levre
    boite(blocs, cx0, cx1, niveau, niveau, z0 - 1, z1 + 1, S("smooth_quartz"))
    boite(blocs, cx1, cx1, bas, niveau - 1, z0 - 1, z1 + 1, S("donjon:pierre_blonde"))
    kx, ky, kz = ANCRAGES["citerne"]
    infos["citerne"] = {"eau": CITERNE_EAU, "ancrage": ANCRAGES["citerne"]}
    blocs[(kx, ky, kz)] = S("donjon:ancrage")
    for k in range(1, 4):
        blocs[(kx, ky + k, kz)] = S("chain", axis="y", waterlogged=False)
    blocs[(kx, ky + 4, kz)] = puits.feuilles("azalea")
    for x in range(x0, x1 + 1, 3):                                                                    # de la lumiere au fond
        blocs[(x, bas - 1, z0 + 3)] = S("sea_lantern")
    for cle, (bx, bz) in (("vol_depart", (33, -33)), ("vol_arrivee", (71, -30)), ("vide_depart", (33, -17)), ("vide_arrivee", (64, -14)),
                          ("citerne_depart", (33, 7)), ("citerne_corniche", (54, 12))):
        y = infos["plateformes"][cle]["y"]
        bouton(blocs, infos, bx, y + 1, bz, "arrivee", "Retour", (bx + 1, bz))


def construire(infos, deja):
    """Ajoute l'ile d'arrivee, les nuages et les essais. `deja` : les blocs du Puits (le tunnel y perce la paroi). Rend (vitrine, essais, puits)."""
    infos.setdefault("boutons", [])
    vitrine, essais = {}, {}
    _arrivee(vitrine, infos)
    tunnel = {}
    _tunnel(tunnel)
    for p, etat in tunnel.items():                                              # le tunnel traverse la paroi : il remplace ce qui s'y trouve
        if etat == AIR:
            deja.pop(p, None)
            vitrine.pop(p, None)
        else:
            deja.pop(p, None)
            vitrine[p] = etat
    _essais(essais, infos)
    # les boutons « Retour » sur les perchoirs du Puits : contre le fond du balcon, hors des abords du bord
    for cle, (x, z), voisin in (("jetee", (16, -9), (15, -9)), ("etage1", (3, -19), (2, -19)), ("etage2", (19, -2), (20, -2)),
                                ("etage3", (-19, -3), (-18, -3)), ("etage4", (-3, 19), (-2, 19)), ("perron", (-14, -11), (-13, -11)),
                                ("corniche", (-11, 18), (-11, 17))):
        y = infos["plateformes"][cle]["y"]
        bouton(deja, infos, x, y + 1, z, "arrivee", "Retour", voisin)
    nuages = {}
    _nuages(nuages, set(deja) | set(vitrine) | set(essais))
    vitrine.update(nuages)
    return vitrine, essais
