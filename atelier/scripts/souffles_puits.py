# [claude-build]
"""
souffles_puits.py - le Puits de la Tour des Souffles (salle 2, « le fond du Puits ») : l'ile et son dessous de roche, le bassin, le chemin de ronde fleuri, la
paroi a arcades de pierre blonde ouverte sur le ciel, le tronc de l'arbre geant (le mat du Grand Souffle) et sa couronne de feuilles, les
balcons de chaque etage (hors d'atteinte sans la paravoile), les courants endormis et leurs manches a air. D'apres le dossier de conception (§ 4.5, 4.6, 6.1, 6.4) et
les images de reference (references.md).
Coordonnees du gabarit : le centre du puits est la case (0, 0) ; y suit le dossier (eau 8 a 19, chemin de ronde 20, etages 36, 54, 68,
84). x vers la droite des plans (est), z vers le bas (sud). Pur calcul : construire() rend (blocs, infos).
Ecarts au dossier : la plateforme de l'etage 2 est a 54 et le balcon de l'etage 3 a 66 (56 et 68 au dossier) : aucun courant ne depasse
24 blocs, le premier envol garde ses 12 blocs de descente, et le troisieme vol du Grand Souffle tient mieux dans la jauge ; le haut de
chaque courant depasse le perchoir vise de 6 blocs (4 au dossier) ; la corniche du levier est sur le cote bas gauche des plans.
"""
import math

from suspendu_outils import AIR, S, h01

SOL = 20                                    # le chemin de ronde (bloc) ; on marche dessus (pieds a 21)
EAU_BAS, EAU_HAUT = 8, 19
R_BASSIN = 16.0
R_PAROI, R_DEHORS = 21.0, 22.3
HAUT_PAROI = 90
R_TRONC = 3
ETAGES = {1: 36, 2: 54, 3: 66, 4: 84}
CORNICHE = 32
MARGE = 6                                   # le haut d'un courant au-dessus des pieds de qui se tient sur le perchoir vise


def r_de(x, z):
    return math.hypot(x, z)


def cercle(rayon):
    n = int(math.ceil(rayon))
    return [(x, z) for x in range(-n, n + 1) for z in range(-n, n + 1) if r_de(x, z) < rayon]


def boite_cases(x0, x1, y0, y1, z0, z1):
    return [(x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)]


def feuilles(nom="oak"):
    return S(f"{nom}_leaves", distance=7, persistent=True, waterlogged=False)


def parterre(x, z, g=0):
    c = ("mauve", "rose_bleu", "pastel", "flamboyant")[int(h01(x // 3, g, z // 3, 17) * 3.999)]
    return S(f"donjon:parterre_{c}")


# ------------------------------------------------------------------------------------------------ les plateformes
def plateforme(nom, y, x0, x1, z0, z1, saut, perche, au_dessus=True):
    """`saut` : le point du bord d'ou l'on s'elance (x, z) ; `perche` : (x, y, z, lacet) ou l'on est renvoye apres une chute."""
    return {"nom": nom, "y": y, "boite": (x0, x1, z0, z1), "saut": saut, "perche": perche, "au_dessus_du_bassin": au_dessus}


PLATEFORMES = {
    # le lancer : une jetee de pierre au-dessus de l'eau, deux marches depuis le chemin de ronde
    "jetee": plateforme("La jetée", 22, 11, 16, -9, -5, (11.0, -6.0), (14.5, 23, -6.5, 100), False),
    "etage1": plateforme("Balcon 1", ETAGES[1], -4, 4, -21, -11, (0.5, -10.0), (0.5, ETAGES[1] + 1, -15.5, 0)),
    "etage2": plateforme("Balcon 2", ETAGES[2], 11, 21, -3, 5, (11.0, 0.5), (15.5, ETAGES[2] + 1, 0.5, 90)),
    "etage3": plateforme("Balcon 3", ETAGES[3], -21, -11, -4, 4, (-10.0, 0.5), (-14.5, ETAGES[3] + 1, 0.5, -90)),
    "etage4": plateforme("Balcon 4", ETAGES[4], -4, 4, 11, 21, (0.5, 11.0), (0.5, ETAGES[4] + 1, 16.5, 180)),
    "perron": plateforme("Perron", ETAGES[4], -16, -9, -16, -9, (-9.0, -9.0), (-12.5, ETAGES[4] + 1, -12.5, -45)),
    "quai": plateforme("Chemin de ronde", SOL, -15, -9, 9, 15, (-12.5, 12.5), (-9.5, SOL + 1, 17.5, 135), False),
    "corniche": plateforme("La corniche du levier", CORNICHE, -18, -11, 15, 19, (-13.5, 16.0), (-12.5, CORNICHE + 1, 15.5, 45), False),
}

# les courants : (nom, groupe, cases en x et z, depart, arrivee, temoin, cote ou part sa toile)
COURANTS = [
    ("petit", "petit", (-15, -11, 10, 14), "quai", "corniche", (-9, SOL + 2, 15), "north"),
    ("grand_1", "grand", (4, 7, -2, 2), "jetee", "etage1", (4, 23, -4), "east"),
    ("grand_2", "grand", (-2, 2, -7, -4), "etage1", "etage2", (3, 37, -4), "north"),
    ("grand_3", "grand", (-2, 2, 4, 9), "etage2", "etage3", (3, 55, 4), "east"),          # plus profond : on l'aborde de biais
    ("grand_4", "grand", (-7, -4, -2, 2), "etage3", "etage4", (-4, 69, 3), "west"),
]
LEVIER_CORNICHE = (-13, CORNICHE + 1, 17)


def contreforts():
    """Les cases des deux grosses racines qui bordent un courant que l'on aborde de biais : qui garde Avancer bute dessus au lieu de
    ressortir. Elles s'arretent sous le haut du courant : arrive la, on passe par-dessus."""
    cases = {}
    haut = ETAGES[1] + 5                                    # premier courant (aborde depuis la jetee) : son cote bas des plans
    for x in range(4, 8):
        for y in range(EAU_HAUT + 1 + (x - 4), haut - max(0, x - 5) + 1):
            cases[(x, y, 3)] = "x"
    haut = ETAGES[3] + 5                                    # troisieme courant (aborde depuis l'etage 2) : son cote gauche
    for z in range(4, 11):
        for y in range(47 + min(z - 4, 3) * 2, haut - max(0, min(z - 5, 2)) + 1):
            cases[(-3, y, z)] = "z"
    for x in range(-2, 2):                                  # et son fond : qui arrive de biais y finit dans l'angle
        for y in range(53, haut - 2 + 1):
            cases[(x, y, 10)] = "x"
    return cases


def boites_courants():
    liste = []
    for nom, groupe, (x0, x1, z0, z1), depart, arrivee, temoin, face in COURANTS:
        haut = PLATEFORMES[arrivee]["y"] + 1 + MARGE - 1                # le dernier bloc : sa face haute depasse les pieds de MARGE
        pied = SOL + 1 if nom == "petit" else max(EAU_HAUT + 1, haut - 23)
        liste.append({"nom": nom, "groupe": groupe, "sens": "up", "force": 2, "boite": (x0, pied, z0, x1, haut, z1), "depart": depart,
                      "arrivee": arrivee, "temoin": temoin, "temoin_face": face})
    return liste


# ------------------------------------------------------------------------------------------------ la construction
def construire():
    b = {}
    _roche(b)
    _bassin_et_chemin(b)
    _paroi(b)
    _tronc(b)
    infos = {"courants": boites_courants(), "plateformes": {k: dict(v) for k, v in PLATEFORMES.items()}, "leviers_grand": [LEVIER_CORNICHE],
             }
    _plateformes(b, infos)
    _couronne(b)
    _lumieres(b)
    # les courants : leurs cases restent vides, le datapack les remplit ; puis les temoins et leurs supports
    for c in infos["courants"]:
        for p in boite_cases(c["boite"][0], c["boite"][3], c["boite"][1], c["boite"][4], c["boite"][2], c["boite"][5]):
            b.pop(p, None)
    for c in infos["courants"]:
        x, y, z = c["temoin"]
        if c["nom"] == "petit":
            b[(x, y - 1, z)] = S("donjon:colonne_blonde", axis="y")
        else:
            b[(x, y - 1, z)] = S("stripped_oak_log", axis="x" if abs(x) > abs(z) else "z")
        b[(x, y, z)] = S("donjon:manche_a_air", facing=c["temoin_face"], force=0)
        for dy in (1, 2):
            b.pop((x, y + dy, z), None)
    return b, infos


def _roche(b):
    """Le dessous de l'ile : un cone de roche effile, des racines pendantes et le coeur bleu a sa pointe."""
    for y in range(-16, SOL):
        rayon = 23.0 - max(0, 7 - y) * 0.86
        for x, z in cercle(rayon + 1.5):
            r = r_de(x, z)
            if r >= rayon + 2.4 * (h01(x, y // 2, z, 3) - 0.5):
                continue
            if y >= EAU_BAS - 1 and r < R_BASSIN + 1:
                continue                                                    # le fond du Puits et son ancienne cuve
            h = h01(x, y, z, 5)
            if y < -6:
                nom = "deepslate" if h < 0.6 else "tuff"
            elif y > 16 and r > R_PAROI:
                nom = "mossy_cobblestone" if h < 0.55 else "moss_block"
            else:
                nom = "stone" if h < 0.45 else "tuff" if h < 0.7 else "andesite" if h < 0.9 else "mossy_cobblestone"
            b[(x, y, z)] = S(nom)
    for x, z in cercle(24):                                                 # les racines sous le bord de la roche
        dessous = [y for y in range(-17, SOL) if (x, y, z) in b]
        if dessous and h01(x, 0, z, 7) < 0.16:
            bas = min(dessous)
            for k in range(1, 2 + int(h01(x, 1, z, 8) * 5)):
                b[(x, bas - k, z)] = S("donjon:racines_pendantes")
    for x, y, z in boite_cases(-4, 4, -22, -15, -4, 4):
        d = abs(x) + abs(z) + abs(y + 18) * 1.1
        if d < 5.5:
            b[(x, y, z)] = S("donjon:coeur_bleu")


def _bassin_et_chemin(b):
    """Le fond du Puits : un sol au pied de l'arbre, une demi-marche sous le chemin de ronde (Luca, 12/12 : « enlever l'eau au pied de
    l'arbre central », tout le bassin). La cuve d'autrefois est comblee ; seul le puisard du pertuis garde son eau (souffles_pied)."""
    for x, z in cercle(R_DEHORS):
        r = r_de(x, z)
        if r < R_BASSIN:
            for y in range(EAU_BAS - 1, EAU_HAUT):
                b[(x, y, z)] = S("donjon:carreaux_bassin")
            if r >= R_BASSIN - 1:
                b[(x, EAU_HAUT, z)] = S("donjon:pierre_blonde")
                b[(x, SOL, z)] = S("donjon:margelle_blanche", type="bottom", waterlogged=False)
            elif x % 6 == 0 and z % 6 == 0:
                b[(x, EAU_HAUT, z)] = S("donjon:dalle_lumineuse")
            elif r < R_TRONC + 4.5:
                b[(x, EAU_HAUT, z)] = S("moss_block") if h01(x, 2, z, 41) < 0.7 else S("grass_block", snowy=False)
            else:
                b[(x, EAU_HAUT, z)] = S("smooth_quartz") if (x + z) % 7 else S("donjon:pierre_blonde")
        else:
            if r < R_BASSIN + 1:
                for y in range(EAU_BAS - 1, SOL):
                    b[(x, y, z)] = S("donjon:carreaux_bassin")
                b[(x, SOL, z)] = S("donjon:pierre_blonde")
                continue
            if r < 18.6:
                b[(x, SOL, z)] = S("smooth_quartz") if (x + z) % 7 else S("donjon:pierre_blonde")
            else:
                b[(x, SOL, z)] = S("grass_block", snowy=False)
                if r < R_PAROI and h01(x, 0, z, 11) < 0.62:
                    b[(x, SOL + 1, z)] = parterre(x, z)


def _angle_de_colonne(x, z):
    """Distance (en blocs, le long de la paroi) a la plus proche des seize colonnes."""
    a = math.degrees(math.atan2(z, x)) % 22.5
    return math.radians(min(a, 22.5 - a)) * r_de(x, z)


def _paroi(b):
    corniches = (SOL, ETAGES[1], 52, ETAGES[3], ETAGES[4], HAUT_PAROI)
    anneau = [(x, z) for x, z in cercle(R_DEHORS) if r_de(x, z) >= R_PAROI]
    for x, z in anneau:
        d = _angle_de_colonne(x, z)
        for bas, haut in zip(corniches, corniches[1:]):
            for y in range(bas + 1, haut):
                if d < 0.75:
                    b[(x, y, z)] = S("donjon:colonne_blonde", axis="y")
                elif y >= haut - max(0.0, 6.2 - (d - 0.75) * 2.4):          # l'arc en ogive entre deux colonnes
                    b[(x, y, z)] = S("donjon:pierre_blonde")
                elif y == bas + 1:
                    b[(x, y, z)] = S("donjon:garde_corps", north=False, south=False, east=False, west=False, waterlogged=False)
                elif y == haut - int(max(0.0, 6.2 - (d - 0.75) * 2.4)) - 1 and h01(x, y, z, 13) < 0.28:
                    b[(x, y, z)] = S("donjon:cerisier_grappe") if h01(x, 0, z, 14) < 0.5 else S("donjon:lierre_rideau")
        for c in corniches[1:]:
            b[(x, c, z)] = S("donjon:margelle_blanche", type="double", waterlogged=False) if c == HAUT_PAROI else S("donjon:pierre_blonde")
        b.setdefault((x, SOL, z), S("donjon:pierre_blonde"))


def _tronc(b):
    for y in range(EAU_BAS - 1, 97):
        for x in range(-R_TRONC, R_TRONC + 1):
            for z in range(-R_TRONC, R_TRONC + 1):
                if abs(x) == R_TRONC and abs(z) == R_TRONC:
                    continue
                h = h01(x, y // 3, z, 19)
                b[(x, y, z)] = S("stripped_oak_log", axis="y") if h < 0.18 else S("oak_log", axis="y")
    for sx, sz in ((1, 1), (1, -1), (-1, 1), (-1, -1)):                    # les racines, en biais, qui plongent dans le sol du Puits
        for k in range(1, 8):
            x, z = sx * (2 + k), sz * (2 + k)
            for y in range(EAU_HAUT, EAU_HAUT + max(1, 4 - k)):
                for dx in (0, -sx):
                    b[(x + dx, y, z)] = S("oak_wood", axis="y")
    for y in range(SOL + 1, 90):                                            # du lierre sur le tronc
        for x, z in ((R_TRONC + 1, 3), (-3, -R_TRONC - 1), (-R_TRONC - 1, -3), (3, R_TRONC + 1)):
            if h01(x, y // 4, z, 23) < 0.45:
                b[(x, y, z)] = S("donjon:lierre_rideau")
    for p, axe in contreforts().items():
        b[p] = S("oak_log", axis=axe)


def _plateformes(b, infos):
    for cle, p in infos["plateformes"].items():
        if cle == "quai":
            continue
        y = p["y"]
        x0, x1, z0, z1 = p["boite"]
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if r_de(x, z) >= R_DEHORS:
                    continue
                bord = x in (x0, x1) or z in (z0, z1)
                b[(x, y, z)] = S("smooth_quartz") if bord or cle in ("jetee",) else S("moss_block")     # vert aussi dessous
                if cle == "corniche":                                        # une niche haute, taillee dans la paroi
                    for dy in range(1, 9):
                        b.pop((x, y + dy, z), None)
                else:
                    for dy in (1, 2, 3):
                        if r_de(x, z) < R_PAROI:
                            b.pop((x, y + dy, z), None)
                if not bord and cle != "jetee" and h01(x, y, z, 29) < 0.35:
                    b[(x, y + 1, z)] = parterre(x, z, y)
                if cle != "jetee" and h01(x, y, z, 31) < 0.12 and r_de(x, z) < R_PAROI:
                    for k in range(1, 2 + int(h01(x, 0, z, 33) * 2)):
                        b.setdefault((x, y - k, z), S("donjon:cerisier_grappe") if h01(x, 1, z, 35) < 0.5 else S("donjon:racines_pendantes"))
        if cle in ("etage1", "etage2", "etage3", "etage4"):
            _garde_corps_du_balcon(b, p, cle)
            for x, z in ((x0 + 1, z0 + 1), (x1 - 1, z1 - 1)):                # deux dalles lumineuses incrustees
                if r_de(x, z) < R_PAROI:
                    b[(x, y, z)] = S("donjon:dalle_lumineuse")
    j = infos["plateformes"]["jetee"]                                        # ses deux marches, et ses pieds dans l'eau
    for z in range(j["boite"][2], j["boite"][3] + 1):
        b[(18, SOL + 1, z)] = S("quartz_stairs", facing="west", half="bottom", shape="straight", waterlogged=False)
        b[(17, SOL + 1, z)] = S("smooth_quartz")
        b[(17, SOL + 2, z)] = S("quartz_stairs", facing="west", half="bottom", shape="straight", waterlogged=False)
        for dy in (3, 4):
            b.pop((17, SOL + dy, z), None)
            b.pop((18, SOL + dy, z), None)
    for x, z in ((11, -9), (11, -5), (14, -9), (14, -5)):
        for y in range(EAU_BAS, j["y"]):
            b[(x, y, z)] = S("donjon:colonne_blonde", axis="y")
    for x in range(PLATEFORMES["corniche"]["boite"][0], PLATEFORMES["corniche"]["boite"][1] + 1):    # le socle du levier
        for z in range(15, 20):
            if r_de(x, z) < R_DEHORS and (x, CORNICHE, z) in b:
                b[(x, CORNICHE - 1, z)] = S("donjon:pierre_blonde")
    lx, ly, lz = LEVIER_CORNICHE
    b[(lx, ly - 1, lz)] = S("donjon:pierre_blonde")
    b[(lx, ly, lz)] = S("donjon:levier_girouette", face="floor", facing="north", powered=False)


def _garde_corps_du_balcon(b, p, cle):
    """Un garde-corps de verre tout autour, ouvert au milieu du bord qui donne sur le tronc ; double pres de la paroi."""
    y = p["y"] + 1
    x0, x1, z0, z1 = p["boite"]
    sx, sz = p["saut"]
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not (x in (x0, x1) or z in (z0, z1)) or r_de(x, z) >= R_PAROI:
                continue
            if cle in ("etage1", "etage4") and abs(x) <= 2 and z == (z1 if cle == "etage1" else z0):
                continue
            if cle in ("etage2", "etage3") and abs(z) <= 2 and x == (x0 if cle == "etage2" else x1):
                continue
            hauteurs = (0, 1) if r_de(x, z) >= 17 else (0,)
            for dy in hauteurs:
                b[(x, y + dy, z)] = S("donjon:garde_corps", north=False, south=False, east=False, west=False, waterlogged=False)


def _lumieres(b):
    """Des lumieres invisibles autour du tronc et au-dessus du chemin de ronde : sous la couronne, le ciel n'eclaire presque plus."""
    colonnes = [(x, z, range(SOL + 2, 93, 5)) for x in (-5, 5) for z in (-5, 5)]
    colonnes += [(x, z, (SOL + 4,)) for x, z in ((13, 13), (-13, -13), (13, -13), (-8, 18), (19, 7), (-19, -7), (7, -19), (-7, 19))]
    colonnes += [(-12, -12, (ETAGES[4] + 4,)), (-14, 16, (CORNICHE + 4,))]                      # le perron et la corniche
    for x, z, hauteurs in colonnes:
        for y in hauteurs:
            if (x, y, z) not in b or b[(x, y, z)][0] in ("donjon:lierre_rideau", "donjon:cerisier_grappe"):
                b[(x, y, z)] = S("light", level=15, waterlogged=False)


def _couronne(b):
    """La couronne de l'arbre : des feuilles tout en haut, des branches, des grappes qui pendent. Elle reste plus etroite que le puits,
    pour que le jour y descende."""
    for x, z in cercle(15):
        for y in range(94, 110):
            d = (r_de(x, z) / 13.0) ** 2 + ((y - 101) / 7.5) ** 2 + 0.35 * (h01(x // 3, y // 2, z // 3, 41) - 0.5)
            if d >= 1 or (d < 0.55 and h01(x, y, z, 43) < 0.8) or (x, y, z) in b:
                continue
            h = h01(x // 2, y // 2, z // 2, 47)
            b[(x, y, z)] = feuilles("oak" if h < 0.66 else "azalea" if h < 0.78 else "flowering_azalea" if h < 0.9 else "cherry")
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1)):
        for k in range(3, 10):
            p = (dx * k, 94 + k // 3, dz * k)
            b[p] = S("oak_wood", axis="y")
    for x, z in cercle(14):                                                 # sous les feuilles, des grappes
        bas = next((y for y in range(93, 106) if (x, y, z) in b and "leaves" in b[(x, y, z)][0]), None)
        if bas and h01(x, 2, z, 51) < 0.22:
            for k in range(1, 2 + int(h01(x, 3, z, 53) * 2)):
                if bas - k >= 93 and (x, bas - k, z) not in b:
                    b[(x, bas - k, z)] = S("donjon:cerisier_grappe") if h01(x, 4, z, 55) < 0.6 else S("donjon:lierre_rideau")


def raccorder(blocs):
    """Les garde-corps se joignent a leurs voisins (un autre garde-corps ou un bloc plein), comme des vitres posees a la main."""
    pleins = {"donjon:pierre_blonde", "minecraft:smooth_quartz", "minecraft:quartz_block", "donjon:garde_corps", "donjon:enduit_ciel"}
    for p, (nom, props) in list(blocs.items()):
        if nom != "donjon:garde_corps":
            continue
        x, y, z = p
        voisins = {}
        for f, (dx, dz) in (("north", (0, -1)), ("south", (0, 1)), ("east", (1, 0)), ("west", (-1, 0))):
            voisin, etat = blocs.get((x + dx, y, z + dz), AIR)
            voisins[f] = voisin in pleins or dict(etat).get("type") == "double"        # une dalle double (le faite de la paroi) est pleine
        blocs[p] = S(nom, **dict(dict(props), **voisins))
