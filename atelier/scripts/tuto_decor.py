# [claude-build]
"""tuto_decor.py - le socle de la decoration du Cloitre des Trois Sceaux (Luca, 22/12 : « un peu de decoration, que les trois themes se
demarquent et se melangent bien »). Le decor se pose par-dessus la geometrie de tuto_salles.py, sans changer le plan ni la difficulte :
  - changer() echange un bloc plein de la geometrie contre un autre bloc plein (murs, sols, plafonds) ;
  - poser() ajoute dans une case vide, et refuse d'elle-meme les cases reservees ;
  - creuser() taille une niche dans un mur qu'on a d'abord epaissi vers le dehors.
Les cases reservees sont calculees, pas listees a la main : tout ce que les fonctions du donjon posent, les trajets de tir vers chaque
ancrage, les vols, les endroits ou l'on marche, les cameras des quatre scenes.
Le decor lui-meme : tuto_decor_racines.py, tuto_decor_station.py, tuto_decor_souffles.py, tuto_decor_communs.py."""
import math
import re

import numpy

import tuto_logique
from suspendu_outils import AIR, S, h01

# les blocs qu'un joueur, une fleche ou le crochet du grappin traversent (lus dans le code du mod et de Minecraft). Les lanternes et les
# chaines n'y sont pas : elles arretent le crochet
SANS_COLLISION = {"minecraft:" + n for n in ("air", "water", "light", "short_grass", "fern", "cornflower", "allium", "azure_bluet", "hanging_roots",
                                             "pink_petals")} | \
    {"donjon:" + n for n in ("courant_air", "nuage", "racines_pendantes", "lierre_rideau", "cerisier_grappe", "parterre_mauve", "parterre_rose_bleu",
                             "parterre_pastel", "parterre_flamboyant", "lampe_cage", "cadran", "ligne_eau", "bouee", "chrono_mural", "grille_bonde",
                             "douche", "levier_racine", "cloche_racine", "levier_station", "bouton_carillon")}
# ceux de la geometrie qu'on compte vides : des lanternes et des chaines pendues hors des tirs et des passages
PETITS = ("minecraft:lantern", "minecraft:chain", "minecraft:moss_carpet")
# ceux qui tombent si leur voisin s'en va : la mise a jour d'un monde deja pose les met en dernier (donjon_tuto.py)
ATTACHES = {"minecraft:" + n for n in ("lantern", "short_grass", "fern", "cornflower", "allium", "azure_bluet", "hanging_roots", "pink_petals", "moss_carpet",
                                       "tall_grass", "lever")}
TERRES = {"minecraft:" + n for n in ("grass_block", "dirt", "rooted_dirt", "moss_block", "coarse_dirt", "podzol", "mud")}
ANCRAGES = ("donjon:ancrage", "donjon:anneau_traction")
# ce que le decor ne touche jamais : les mecanismes, l'eau, les reperes lumineux poses pour qu'on voie le passage ou l'ancrage
MECANISMES = ANCRAGES + ("donjon:planche_station", "donjon:courant_air", "donjon:manche_a_air", "minecraft:iron_bars", "minecraft:water",
                         "minecraft:shroomlight", "minecraft:waxed_copper_grate", "minecraft:polished_deepslate")
PORTEE = 30
OEIL = 1.62
# les cameras des scenes (tuto_logique.py) : d'ou elles partent, ou elles vont, ce qu'elles regardent
CAMERAS = (((0.5, 16.0, 46.0), (0.5, 9.5, 23.25), (0.5, 3.0, 0.5)), ((5.0, 4.0, 4.0), (4.0, 3.0, -2.0), (0.5, 3.5, -0.5)),
           ((4.0, 3.0, -2.0), (4.0, 24.0, -4.0), (0.5, 10.0, -7.5)), ((4.5, 3.5, -37.0), (2.3, 3.2, -41.1), (0.5, 2.9, -44.5)),
           ((3.5, 47.0, 1.5), (6.5, 47.5, 5.5), (9.5, 48.0, 9.5)))
# les volumes ou l'on joue (pieds et tete) : on y ajoute seulement des plantes ou de la lumiere, jamais un bloc qui arrete
SALLES = {
    "parvis": (-9, 1, 16, 9, 6, 34), "preau": (-14, 1, -14, 14, 4, 14),
    "r_couloir": (-21, 1, -2, -15, 4, 2), "r_garde": (-30, 1, -6, -22, 5, 6), "r_fosse": (-51, 1, -5, -33, 6, 5), "r_cheminee": (-62, 1, -5, -54, 15, 5),
    "r_tirant": (-70, 11, -4, -65, 14, 4), "r_butin": (-76, 11, -4, -72, 20, 4),
    "s_couloir": (15, 1, -2, 21, 4, 2), "s_garde": (22, 1, -6, 30, 4, 6), "s_bassin": (32, 1, -5, 39, 4, 5), "s_barrage": (60, 1, -5, 66, 4, 5),
    "s_saut": (72, 1, -6, 82, 9, 6),
    "a_couloir": (-2, 1, -22, 2, 4, -15), "a_cour": (-13, 1, -49, 13, 13, -23),
    "v_couloir": (-2, 1, -56, 2, 4, -50), "v_depart": (-5, 1, -62, 5, 8, -57),
}
# les vols : le vide entre les iles, le dessus des iles, la colonne d'air devant la tour, celle du Preau et le tour du Belvedere
VOLS = ((-8, -14, -69, 8, 14, -63), (-7, -5, -90, 7, 30, -70), (-6, 15, -98, 6, 30, -91), (-9, 0, -117, 9, 27, -99), (-6, 16, -134, 6, 30, -118),
        (-4, 1, -12, 4, 31, -4), (-3, 31, -11, 3, 40, -5))
RAYON_BELVEDERE = 16.2


def tombe(blocs, p):
    """Vrai si le jeu ne garde pas le bloc de `p` : une lanterne pendue a un nuage, une fleur posee sur de la pierre."""
    e = blocs[p]
    if e[0] not in ATTACHES or e[0] == "minecraft:lever":
        return False
    pend = dict(e[1]).get("hanging") == "true" or e[0] == "minecraft:hanging_roots"
    support = blocs.get((p[0], p[1] + (1 if pend else -1), p[2]), AIR)[0]
    return support in SANS_COLLISION or not (pend or e[0] in PETITS or support in TERRES)


def lisse(x, y, z, e, g):
    """Un bruit doux entre 0 et 1, par taches d'environ `e` blocs : les materiaux se melangent par plaques, pas en poivre et sel."""
    x, y, z = x / e, y / e, z / e
    x0, y0, z0 = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = (v * v * (3 - 2 * v) for v in (x - x0, y - y0, z - z0))
    s = 0.0
    for i in (0, 1):
        for j in (0, 1):
            for k in (0, 1):
                s += h01(x0 + i, y0 + j, z0 + k, g) * (fx if i else 1 - fx) * (fy if j else 1 - fy) * (fz if k else 1 - fz)
    return s


def degrade(p, palette, t, g, e=3.5, flou=0.5, grain=0.12):
    """Le bloc de `palette` (rangee du premier au dernier) a la hauteur `t` (0 a 1), brouille par plaques."""
    v = t + (lisse(*p, e, g) - 0.5) * 2 * flou + (h01(*p, g + 1) - 0.5) * 2 * grain
    return palette[max(0, min(len(palette) - 1, int(v * len(palette))))]


def escalier(nom, regarde, haut=False):
    """Une marche dont le cote plein est vers `regarde` (north, south, east, west) ; `haut` : retournee, sous une poutre ou une corniche."""
    return S(f"{nom}_stairs", facing=regarde, half="top" if haut else "bottom", shape="straight", waterlogged=False)


def dalle(nom, type_="bottom"):
    return S(f"{nom}_slab", type=type_, waterlogged=False)


def feuilles(nom):
    return S(f"{nom}_leaves", distance=7, persistent=True, waterlogged=False)


def lumiere(niveau):
    return S("light", level=niveau, waterlogged=False)


VERS = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}


class Decor:
    def __init__(self, parts, infos):
        self.parts, self.infos = parts, infos
        self.nu, self.ou = {}, {}                                    # la geometrie sans decor, et la derniere structure qui pose chaque case
        for nom, part in parts.items():
            self.nu.update(part)
            self.ou.update(dict.fromkeys(part, nom))
        self.b = dict(self.nu)
        self.aile = "tuto_parvis"                                    # la structure des cases nouvelles
        self.creuse, self.trous = set(), set()
        self.interdit, self.degage = self._reserves()

    # ------------------------------------------------------------------------------------ les cases reservees
    def _reserves(self):
        interdit, degage = set(), set()
        nu = self.nu
        for p, e in nu.items():
            if e[0] in MECANISMES:
                interdit.add(p)
            if e[0] == "minecraft:water":                             # rien au bord de l'eau : elle coulerait dans une plante ou une lumiere
                interdit.update((p[0] + a, p[1] + b, p[2] + c) for a, b, c in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0))
                                if nu.get((p[0] + a, p[1] + b, p[2] + c), AIR)[0] in SANS_COLLISION)
        # tout ce que les fonctions du donjon posent (coffres, herses, courants, cloches, sceaux) et la case au-dessus
        for p in cases_des_fonctions(self.infos):
            interdit.add(p)
            interdit.add((p[0], p[1] + 1, p[2]))
        for cam0, cam1, but in CAMERAS:
            for k in range(41):
                c = [cam0[i] + (cam1[i] - cam0[i]) * k / 40 for i in range(3)]
                for dx in (-1, 0, 1):
                    for dy in (-1, 0, 1):
                        for dz in (-1, 0, 1):
                            interdit.add((math.floor(c[0]) + dx, math.floor(c[1]) + dy, math.floor(c[2]) + dz))
                n = int(math.dist(c, but) * 4)
                for j in range(n):
                    interdit.add(tuple(math.floor(c[i] + (but[i] - c[i]) * j / n) for i in range(3)))
        for x0, y0, z0, x1, y1, z1 in list(SALLES.values()) + list(VOLS):
            degage.update((x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)
                          if (x0, z0) != SALLES["a_cour"][::2][:2] or math.hypot(x, z + 36) < 14)          # la Cour d'Armes est ronde
        for x in range(-17, 18):
            for z in range(-17, 18):
                if math.hypot(x, z) < RAYON_BELVEDERE:
                    degage.update((x, y, z) for y in range(33, 56))
        degage |= self._tirs()
        # les cases de la geometrie que la camera traverse deja (un mur, une colonne) peuvent changer de materiau
        interdit -= {p for p in interdit if p in nu and nu[p][0] not in SANS_COLLISION and nu[p][0] not in MECANISMES}
        return interdit, degage

    def _tirs(self):
        """Les cases que traverse un tir de grappin possible : de chaque endroit ou l'on se tient vers chaque ancrage a portee."""
        nu = self.nu
        coins = [min(p[i] for p in nu) - 2 for i in range(3)], [max(p[i] for p in nu) + 4 for i in range(3)]
        dur = numpy.zeros([coins[1][i] - coins[0][i] + 1 for i in range(3)], dtype=bool)
        for p, e in nu.items():
            if e[0] not in SANS_COLLISION and e[0] not in PETITS:
                dur[p[0] - coins[0][0], p[1] - coins[0][1], p[2] - coins[0][2]] = True
        tenir = dur[:, :-3, :] & ~dur[:, 1:-2, :] & ~dur[:, 2:-1, :]              # un bloc plein, deux cases libres au-dessus
        pieds = numpy.argwhere(tenir) + numpy.array(coins[0]) + numpy.array([0, 1, 0])
        origine, taille = numpy.array(coins[0]), numpy.array(dur.shape)
        pas = numpy.linspace(0, 1, PORTEE * 5)
        cases = set()
        for a in [p for p, e in nu.items() if e[0] in ANCRAGES]:
            ancre = numpy.array(a) + 0.5
            proches = pieds[numpy.linalg.norm(pieds + (0.5, OEIL, 0.5) - ancre, axis=1) < PORTEE]
            tirs = [(proches + numpy.array([dx, OEIL, dz]), ancre) for dx, dz in ((0.5, 0.5), (0.2, 0.2), (0.2, 0.8), (0.8, 0.2), (0.8, 0.8))]
            tirs += [(tirs[0][0], ancre + d) for d in ((0, 0.4, 0), (0, -0.4, 0), (0.4, 0, 0), (-0.4, 0, 0), (0, 0, 0.4), (0, 0, -0.4))]
            yeux = numpy.concatenate([o for o, _ in tirs])
            sens = numpy.concatenate([but - o for o, but in tirs])
            for t in pas[::-1]:                                        # on remonte tous les tirs depuis l'ancrage : ceux qu'un mur arrete sont oublies
                points = numpy.floor(yeux + sens * t).astype(int)
                i = points - origine
                dedans = ((i >= 0) & (i < taille)).all(axis=1)
                j = numpy.where(dedans[:, None], i, 0)
                passe = ~(dur[j[:, 0], j[:, 1], j[:, 2]] & dedans) | (points == numpy.array(a)).all(axis=1)
                yeux, sens = yeux[passe], sens[passe]
            if len(yeux):
                points = numpy.floor(yeux[:, None, :] + sens[:, None, :] * pas[None, :, None]).astype(int) + 512
                codes = numpy.unique(points[..., 0] << 20 | points[..., 1] << 10 | points[..., 2])
                cases.update(((c >> 20) - 512, (c >> 10 & 1023) - 512, (c & 1023) - 512) for c in codes.tolist())
        return cases

    # ------------------------------------------------------------------------------------ les gestes
    def lire(self, p):
        return self.b.get(p, AIR)

    def plein(self, p):
        return self.lire(p)[0] not in SANS_COLLISION

    def ecrire(self, p, etat):
        nom = self.ou.setdefault(p, self.aile)
        self.parts[nom][p] = etat
        self.b[p] = etat

    def changer(self, p, etat, seulement=None):
        """Un bloc plein de la geometrie devient un autre bloc plein."""
        e = self.nu.get(p, AIR)
        if p in self.interdit or p in self.creuse or e[0] in SANS_COLLISION or e[0] in PETITS or (seulement and e not in seulement):
            return False
        self.ecrire(p, etat)
        return True

    def poser(self, p, etat, dessus=False):
        """Du decor dans une case vide ; `dessus` : peut remplacer un decor deja pose."""
        e = self.nu.get(p, AIR)
        if p in self.interdit or (e[0] not in SANS_COLLISION and p not in self.creuse) or e[0] in ("minecraft:water", "donjon:courant_air"):
            return False
        if p in self.degage and etat[0] not in SANS_COLLISION:
            return False
        if not dessus and self.lire(p) != AIR:
            return False
        self.ecrire(p, etat)
        return True

    def creuser(self, p, etat=AIR, dehors=False):
        """Une case de mur devient une niche : tous ses voisins doivent etre pleins, ou deja vides cote salle (`dehors` : dans une masse pleine,
        depuis l'exterieur)."""
        if p in self.interdit or self.nu.get(p, AIR)[0] in SANS_COLLISION:
            return False
        for a, b, c in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            q = (p[0] + a, p[1] + b, p[2] + c)
            if (q not in self.b and not dehors) or self.lire(q)[0] == "minecraft:water":    # dehors, ou de l'eau : ce mur-la ferme quelque chose
                return False
        self.creuse.add(p)
        self.ecrire(p, etat)
        return True

    def trouer(self, p, etat):
        """Un jour d'une seule case a travers un mur : ses quatre voisins dans le mur restent pleins, un joueur n'y passe pas."""
        if any(q in self.trous for q in ((p[0] + a, p[1] + b, p[2] + c) for a, b, c in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)))):
            return
        self.trous.add(p)
        self.creuse.add(p)
        self.ecrire(p, etat)

    # ------------------------------------------------------------------------------------ les formes
    def boite(self, x0, y0, z0, x1, y1, z1):
        return [(x, y, z) for x in range(min(x0, x1), max(x0, x1) + 1) for y in range(min(y0, y1), max(y0, y1) + 1) for z in range(min(z0, z1), max(z0, z1) + 1)]

    def peindre(self, cases, palette, g, bas=None, haut=None, seulement=None, **options):
        """Les blocs pleins de `cases` prennent la palette, du bas vers le haut."""
        cases = [p for p in cases if self.nu.get(p, AIR)[0] not in SANS_COLLISION]
        if not cases:
            return
        bas = min(p[1] for p in cases) if bas is None else bas
        haut = max(p[1] for p in cases) if haut is None else haut
        for p in cases:
            self.changer(p, degrade(p, palette, (p[1] - bas + 0.5) / (haut - bas + 1), g, **options), seulement)

    def dessous(self, base, y, profondeur, palette, g, pendants=None, tenue=0.7, chance=0.2):
        """La roche qui s'effile sous une ile ou une salle : `base` les cases (x, z) du dessous, `y` la premiere rangee (ou une fonction de x, z).
        Rend la case la plus basse de chaque colonne."""
        base = set(base)
        loin = {}
        bord = [p for p in base if any((p[0] + a, p[1] + b) not in base for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
        file, loin = list(bord), dict.fromkeys(bord, 1)
        for p in file:
            for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                q = (p[0] + a, p[1] + b)
                if q in base and q not in loin:
                    loin[q] = loin[p] + 1
                    file.append(q)
        large = max(loin.values())
        haut = y if callable(y) else lambda x, z: y
        fond = {}
        for (x, z), k in loin.items():
            h = profondeur * ((k - 0.5) / large) ** tenue * (0.72 + 0.56 * lisse(x, 0, z, 4.5, g))
            fond[(x, z)] = haut(x, z) + 1 - int(h + 0.7 * h01(x, 1, z, g))
        for (x, z), f in fond.items():
            # seule la peau se voit : une case cachee de tous cotes ne se pose pas
            autour = max(fond.get((x + a, z + b), haut(x, z) + 1) for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            for yy in range(f, min(haut(x, z) + 1, max(f + 1, autour + 1))):
                self.poser((x, yy, z), degrade((x, yy, z), palette, (haut(x, z) - yy) / max(profondeur, 1), g + 2))
            if pendants and h01(x, 2, z, g) < chance:
                self.rideau(x, f - 1, z, 1 + int(h01(x, 3, z, g) * 3), pendants)
        return fond

    def rideau(self, x, y, z, longueur, etat):
        """Une plante qui pend de (x, y, z) sur `longueur` cases, tant que la place est vide."""
        for k in range(longueur):
            if not self.poser((x, y - k, z), etat):
                break

    def ligne(self, a, b, etat, **o):
        """Un trait de blocs de a a b (branches, racines, haubans)."""
        n = max(1, int(max(abs(b[i] - a[i]) for i in range(3)) * 1.5))
        faits = []
        for k in range(n + 1):
            p = tuple(round(a[i] + (b[i] - a[i]) * k / n) for i in range(3))
            if p not in faits:
                faits.append(p)
                self.poser(p, etat, **o)
        return faits

    def boule(self, c, rx, ry, rz, etats, g, creux=0.0):
        """Une masse de feuillage irreguliere."""
        for x in range(math.floor(c[0] - rx) - 1, math.ceil(c[0] + rx) + 2):
            for y in range(math.floor(c[1] - ry) - 1, math.ceil(c[1] + ry) + 2):
                for z in range(math.floor(c[2] - rz) - 1, math.ceil(c[2] + rz) + 2):
                    d = math.sqrt(((x - c[0]) / rx) ** 2 + ((y - c[1]) / ry) ** 2 + ((z - c[2]) / rz) ** 2)
                    if creux <= d <= 1.05 - 0.45 * h01(x, y, z, g) * (d > 0.6):
                        self.poser((x, y, z), etats[int(lisse(x, y, z, 2.5, g + 1) * 0.999 * len(etats))])


def cases_des_fonctions(infos):
    """Toutes les cases (du gabarit) que les fonctions du donjon ecrivent, ou elles font apparaitre un monstre ou reviennent un joueur."""
    textes = tuto_logique.fonctions(infos, [], ((0, 0, 0), (0, 0, 0)), 0, (0, 0, 0))
    n = r"(-?\d+(?:\.\d+)?)"
    cases = set()
    for nom, texte in textes.items():
        if nom.startswith(("tuto_pose", "tuto_preparer")):
            continue
        for x, y, z in re.findall(rf"setblock {n} {n} {n} ", texte):
            cases.add((int(x), int(y), int(z)))
        for b in re.findall(rf"fill {n} {n} {n} {n} {n} {n} ", texte):
            x0, y0, z0, x1, y1, z1 = map(int, b)
            cases.update((x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1))
        for x, y, z in re.findall(rf"(?:summon \S+|tp @s) {n} {n} {n}", texte):
            c = [math.floor(float(v)) for v in (x, y, z)]
            cases.update((c[0], c[1] + k, c[2]) for k in range(3))
    return cases


def decorer(parts, infos):
    """Pose tout le decor dans `parts` ; `infos` ne change pas."""
    import tuto_decor_communs
    import tuto_decor_racines
    import tuto_decor_souffles
    import tuto_decor_station
    d = Decor(parts, infos)
    for theme in (tuto_decor_racines, tuto_decor_station, tuto_decor_souffles, tuto_decor_communs):
        theme.decorer(d)
    return d
