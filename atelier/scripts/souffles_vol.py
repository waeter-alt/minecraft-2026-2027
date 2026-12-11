# [claude-build]
"""
souffles_vol.py - le vol de la paravoile rejoue bloc par bloc, hors du jeu : le calcul du mod (ParavoileClient.piloter, CourantAirCalcul,
valeurs par defaut de Reglages) puis le deplacement de Minecraft (commande en l'air, collisions). Coordonnees en blocs : la case (x, y, z)
occupe [x, x+1[. Un joueur est une boite de 0,6 x 1,8 posee sur ses pieds.
Les courants de travers (aile A) : la derive rattrape sa cible d'un quart d'ecart par tick et s'ajoute au deplacement (derive_visee).
Les courants qui rabattent (aile B) : force 2, 0,45 bloc par tick vers le bas, ils l'emportent sur ceux qui montent ; `rabat_actif(tick)` dit
quand ils soufflent (le cycle du datapack).
Ce que cela ne rejoue pas : la montee d'une marche, la glisse contre les barreaux, les latences du reseau.
"""
import math

VITESSE, CHUTE = 0.36, 0.09                 # paravoileVitesse, paravoileDescente (blocs par tick)
MONTEE, PRISE, RETENUE = 0.35, 0.25, 0.0    # courantAirMontee, courantAirPrise, courantAirRetenue
DERIVE, PAS_FORCE = 0.25, 0.3               # courantAirTraversVol (b/tick, force 2), courantAirPasForce (ce que chaque cran de force ajoute)
COMMANDE_EN_L_AIR = 0.02 * 0.98             # ce que le jeu ajoute au deplacement quand on tient Avancer en l'air
LARGEUR, HAUTEUR = 0.6, 1.8
ENDURANCE = 200                             # ticks de jauge (10 s)

# ce qu'un joueur traverse (tout le reste arrete la voile)
TRAVERSABLES = {"air", "light", "ladder", "water", "courant_air", "parterre_mauve", "parterre_rose_bleu", "parterre_pastel",
                "parterre_flamboyant", "cerisier_grappe", "lierre_rideau", "racines_pendantes", "nuage", "vine", "stone_button", "lever",
                "levier_girouette", "oak_sign", "pink_petals", "short_grass", "fern", "moss_carpet", "allium", "pink_tulip", "cornflower",
               "courant_pertuis", "bouton_carillon"}
REFERMENT = {"water", "ladder", "vine"}      # la voile se referme (eau, ou bloc ou l'on grimpe)


def nom(bloc):
    return bloc[0].split(":", 1)[1]


RABATTANT = 0.45                            # courantAirRabattant (force 2) : la vitesse a laquelle un courant descendant fait tomber la voile


class Monde:
    def __init__(self, blocs, courants, travers=(), rabats=()):
        """`blocs` : {(x, y, z): (nom, props)} ; `courants` : boites de cases incluses (x0, y0, z0, x1, y1, z1), des courants qui montent ;
        `travers` : [(boite, (dx, dz), force)], les courants de travers (dx, dz : le pas du sens de poussee, un seul des deux non nul ;
        force de 1 a 3) ; `rabats` : [boite], les courants qui rabattent (force 2) quand `vol` dit qu'ils soufflent."""
        self.solides = {p for p, b in blocs.items() if nom(b) not in TRAVERSABLES}
        self.fermants = {p for p, b in blocs.items() if nom(b) in REFERMENT}
        self.courants = [(c[0], c[1], c[2], c[3] + 1, c[4] + 1, c[5] + 1) for c in courants]
        self.travers = [((c[0], c[1], c[2], c[3] + 1, c[4] + 1, c[5] + 1), sens, force) for c, sens, force in travers]
        self.rabats = [(c[0], c[1], c[2], c[3] + 1, c[4] + 1, c[5] + 1) for c in rabats]


def boite(p):
    return (p[0] - LARGEUR / 2, p[1], p[2] - LARGEUR / 2, p[0] + LARGEUR / 2, p[1] + HAUTEUR, p[2] + LARGEUR / 2)


def cases(b):
    return [(x, y, z) for x in range(math.floor(b[0] + 1e-7), math.floor(b[3] - 1e-7) + 1)
            for y in range(math.floor(b[1] + 1e-7), math.floor(b[4] - 1e-7) + 1)
            for z in range(math.floor(b[2] + 1e-7), math.floor(b[5] - 1e-7) + 1)]


def bouge(m, p, d):
    """Deplacement avec collisions, un axe apres l'autre (vertical d'abord, puis le plus grand des deux autres). Rend la position,
    « bute a l'horizontale », « bute a la verticale », « pose sur un sol »."""
    p = list(p)
    fait = [0.0, 0.0, 0.0]
    for axe in ([1, 2, 0] if abs(d[0]) < abs(d[2]) else [1, 0, 2]):
        v = d[axe]
        if v == 0:
            continue
        b = list(boite(p))
        balaye = list(b)
        if v > 0:
            balaye[axe + 3] += v
        else:
            balaye[axe] += v
        for c in cases(balaye):
            if c not in m.solides:
                continue
            if v > 0 and b[axe + 3] <= c[axe] + 1e-7:
                v = min(v, c[axe] - b[axe + 3])
            elif v < 0 and b[axe] >= c[axe] + 1 - 1e-7:
                v = max(v, c[axe] + 1 - b[axe])
        p[axe] += v
        fait[axe] = v
    bute_h = abs(fait[0] - d[0]) > 1e-7 or abs(fait[2] - d[2]) > 1e-7
    bute_v = abs(fait[1] - d[1]) > 1e-7
    return p, bute_h, bute_v, bute_v and d[1] < 0


def _recouvre(b, c):
    return all(b[i] < c[i + 3] - 1e-7 and c[i] < b[i + 3] - 1e-7 for i in range(3))


def dans_un_courant(m, p):
    b = boite(p)
    return any(_recouvre(b, c) for c in m.courants)


def _facteur(force):
    return 0.0 if force == 0 else 1 + (force - 2) * PAS_FORCE


def derive_visee(m, p):
    """La poussee de travers que visent les courants touches (x, z) : la plus forte de chaque sens, deux sens opposes se retranchent
    (CourantAirCalcul.travers)."""
    b = boite(p)
    forces = {(1, 0): 0, (-1, 0): 0, (0, 1): 0, (0, -1): 0}
    for c, sens, force in m.travers:
        if _recouvre(b, c):
            forces[sens] = max(forces[sens], force)
    return (DERIVE * (_facteur(forces[(1, 0)]) - _facteur(forces[(-1, 0)])),
            DERIVE * (_facteur(forces[(0, 1)]) - _facteur(forces[(0, -1)])))


def dans_un_rabat(m, p):
    b = boite(p)
    return any(_recouvre(b, c) for c in m.rabats)


def vol(m, depart, vitesse, pilote, ticks=ENDURANCE, rabat_actif=None):
    """Vole depuis `depart` (pieds) avec la vitesse initiale `vitesse`. `pilote(tick, position, monte)` rend (lacet en degres, tangage,
    avancer : -1, 0 ou 1). `rabat_actif(tick)` dit si les courants qui rabattent soufflent a ce tick (toujours, s'il manque). Rend (fin, trace)
    ou fin vaut « pose », « referme » (eau, echelle) ou « epuise ». Un courant qui rabat l'emporte sur celui qui monte, comme dans le mod
    (CourantAirCalcul.vitesseVerticale) ; la retenue ne joue que sans rabat."""
    p = list(depart)
    vx, vy, vz = vitesse
    bute_h = bute_v = False
    der_x = der_z = 0.0                         # la derive des courants de travers, a part de la vitesse de vol (elle ne change pas le cap)
    trace = []
    for t in range(ticks):
        rabat = dans_un_rabat(m, p) and (rabat_actif is None or rabat_actif(t))
        monte = dans_un_courant(m, p) and not rabat
        lacet, tangage, avant = pilote(t, p, monte)
        plongeon = max(-1.0, min(1.0, tangage / 60.0))
        allure = 1 + 0.5 * plongeon if plongeon > 0 else 1 + 0.4 * plongeon
        chute = CHUTE + 0.22 * plongeon if plongeon > 0 else CHUTE * (1 + 0.3 * plongeon)
        poussee = 1.0 if avant > 0 else (0.35 if avant < 0 else 0.75)
        if monte and avant <= 0:
            poussee *= RETENUE
        a = math.radians(lacet)
        cx, cz = -math.sin(a) * VITESSE * allure * poussee, math.cos(a) * VITESSE * allure * poussee
        cible = -RABATTANT if rabat else MONTEE if monte else -chute
        vise_x, vise_z = derive_visee(m, p)
        der_x += (vise_x - der_x) * PRISE
        der_z += (vise_z - der_z) * PRISE
        if bute_h and abs(der_x) + abs(der_z) < 0.05:           # un mur arrete la glisse, sauf si un courant nous plaque contre lui
            vx *= 0.3
            vz *= 0.3
        vx += (cx - vx) * 0.1
        vz += (cz - vz) * 0.1
        vy += (cible - vy) * (PRISE if monte or rabat else 0.25)
        if bute_v and vy > 0:
            vy = min(cible, 0)
        d = (vx + der_x - math.sin(a) * COMMANDE_EN_L_AIR * avant, vy, vz + der_z + math.cos(a) * COMMANDE_EN_L_AIR * avant)
        p, bute_h, bute_v, sol = bouge(m, p, d)
        trace.append((t, tuple(p), monte))
        if any(c in m.fermants for c in cases(boite(p))):
            return "referme", trace
        if sol:
            return "pose", trace
    return "epuise", trace


def lacet_vers(p, cible):
    return math.degrees(math.atan2(-(cible[0] - p[0]), cible[1] - p[2]))
