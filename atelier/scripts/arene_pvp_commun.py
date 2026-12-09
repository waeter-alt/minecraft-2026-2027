# [claude-build]
"""Bibliotheque commune des generateurs d'arenes PvP reconstruites (arene_pvp_<id>.py), chantier arenes-gameplay.

Ce qu'elle donne :
  - Structure : un .nbt en memoire (blocs par position, entites gardees), lecture et ecriture avec nbtlib ;
  - Origine : passage des coordonnees de la structure a celles de la dimension (l'origine de la couche du JSON d'arene) ;
  - balcon() : une zone sure en hauteur (sol, murs, toit, vitres cote arene, comptoir, renfoncement du guichetier,
    apparition au fond, tremplin ou trappe au seuil) et les positions a mettre dans le JSON ;
  - vol_tremplin() : la trajectoire d'un joueur lance, avec la physique de LivingEntity.travel (comme LaunchArc) ;
  - parcours() : parcours en largeur a pied (mouvements de verif_acces.py, plus les sauts de la Rage et du Bond) ;
  - outils : retirer les blocs de commande, poser des ancrages du grappin, ecrire les positions.

Rien ici ne lit ni n'ecrit une save locale : tout ce qui est produit va dans le depot (lecon de la PR #5).
Coordonnees : (x, y, z) de la structure, sauf mention « monde ».
"""
import json
import math
from collections import deque
from pathlib import Path

import nbtlib
from nbtlib import Compound, Int, List, String

RACINE = Path(__file__).resolve().parent.parent          # atelier/
DEPOT = RACINE.parent
EXPORTS = RACINE / "exports"
MOD = DEPOT / "mod"
ARENES_JSON = MOD / "src/main/resources/data/interregne/arene"
STRUCTURES = MOD / "src/main/resources/data/interregne/structure/arene"
CAPTURES = MOD / "tools/captures-arenes"

TREMPLIN = "interregne:arena_launchpad"
CONSOLE = "interregne:arena_console"
ANCRAGE = "donjon:ancrage"
BLOCS_COMMANDE = {"minecraft:command_block", "minecraft:repeating_command_block", "minecraft:chain_command_block"}
GRIMPABLES = {"minecraft:ladder", "minecraft:vine", "minecraft:scaffolding", "minecraft:twisting_vines", "minecraft:twisting_vines_plant",
              "minecraft:weeping_vines", "minecraft:weeping_vines_plant", "minecraft:cave_vines", "minecraft:cave_vines_plant"}
COTES = ("est", "ouest", "nord", "sud")
# Direction vers l'exterieur de l'arene pour chaque cote (x, z), et l'angle de regard vers le centre (yaw Minecraft)
DEHORS = {"est": (1, 0), "ouest": (-1, 0), "sud": (0, 1), "nord": (0, -1)}
ANGLE_VERS_CENTRE = {"est": 90.0, "ouest": -90.0, "sud": 180.0, "nord": 0.0}


def nom_complet(nom):
    return nom if ":" in nom else "minecraft:" + nom


class Bloc:
    """Un etat de bloc : nom, proprietes, donnees d'entite de bloc eventuelles."""
    __slots__ = ("nom", "props", "nbt")

    def __init__(self, nom, props=None, nbt=None):
        self.nom = nom_complet(nom)
        self.props = dict(props or {})
        self.nbt = nbt

    def cle(self):
        return (self.nom, tuple(sorted(self.props.items())))

    def court(self):
        return self.nom.split(":", 1)[1] if self.nom.startswith("minecraft:") else self.nom

    def __repr__(self):
        p = ",".join(f"{k}={v}" for k, v in sorted(self.props.items()))
        return f"{self.nom}[{p}]" if p else self.nom


AIR = Bloc("air")


class Structure:
    """Un .nbt de structure en memoire. Les cases absentes sont de l'air (le format omet l'air)."""

    def __init__(self, taille, data_version=3955):
        self.taille = tuple(int(v) for v in taille)
        self.blocs = {}
        self.entites = []
        self.data_version = data_version

    @classmethod
    def charger(cls, chemin):
        f = nbtlib.load(str(chemin))
        s = cls([int(v) for v in f["size"]], int(f.get("DataVersion", 3955)))
        palette = []
        for p in f["palette"]:
            props = {str(k): str(v) for k, v in p.get("Properties", {}).items()}
            palette.append((str(p["Name"]), props))
        for b in f["blocks"]:
            nom, props = palette[int(b["state"])]
            if nom in ("minecraft:air", "minecraft:structure_void"):
                continue
            pos = tuple(int(v) for v in b["pos"])
            s.blocs[pos] = Bloc(nom, props, b.get("nbt"))
        s.entites = list(f.get("entities", []))
        return s

    def sauver(self, chemin):
        palette, index, blocs = [], {}, []
        for pos in sorted(self.blocs, key=lambda p: (p[1], p[2], p[0])):
            b = self.blocs[pos]
            if b.nom == "minecraft:air":
                continue
            cle = b.cle()
            if cle not in index:
                index[cle] = len(palette)
                entree = Compound({"Name": String(b.nom)})
                if b.props:
                    entree["Properties"] = Compound({k: String(v) for k, v in sorted(b.props.items())})
                palette.append(entree)
            c = Compound({"pos": List[Int]([Int(v) for v in pos]), "state": Int(index[cle])})
            if b.nbt is not None:
                c["nbt"] = b.nbt
            blocs.append(c)
        racine = Compound({
            "DataVersion": Int(self.data_version),
            "size": List[Int]([Int(v) for v in self.taille]),
            "palette": List[Compound](palette),
            "blocks": List[Compound](blocs),
            "entities": List[Compound](self.entites),
        })
        Path(chemin).parent.mkdir(parents=True, exist_ok=True)
        nbtlib.File(racine, gzipped=True).save(str(chemin))

    def dedans(self, p):
        return all(0 <= p[i] < self.taille[i] for i in range(3))

    def get(self, p):
        return self.blocs.get(tuple(p), AIR)

    def nom(self, p):
        return self.get(p).nom

    def poser(self, p, nom, props=None, nbt=None):
        p = tuple(int(v) for v in p)
        if not self.dedans(p):
            self.agrandir_pour(p)
        if nom_complet(nom) == "minecraft:air":
            self.blocs.pop(p, None)
        else:
            self.blocs[p] = Bloc(nom, props, nbt)

    def vider(self, de, a):
        for p in boite_cases(de, a):
            self.blocs.pop(p, None)

    def remplir(self, de, a, nom, props=None):
        for p in boite_cases(de, a):
            self.poser(p, nom, props)

    def agrandir_pour(self, p):
        """Une case hors de la structure : refuse (le decalage changerait toutes les positions du JSON)."""
        raise ValueError(f"case {p} hors de la structure {self.taille} : agrandir avec decaler()")

    def decaler(self, dx, dy, dz, nouvelle_taille):
        """Deplace tout le contenu (structure agrandie) ; l'origine de la couche doit reculer d'autant."""
        self.blocs = {(x + dx, y + dy, z + dz): b for (x, y, z), b in self.blocs.items()}
        for e in self.entites:
            if "pos" in e:
                e["pos"] = List[nbtlib.Double]([nbtlib.Double(float(e["pos"][0]) + dx), nbtlib.Double(float(e["pos"][1]) + dy),
                                                nbtlib.Double(float(e["pos"][2]) + dz)])
            if "blockPos" in e:
                e["blockPos"] = List[Int]([Int(int(e["blockPos"][0]) + dx), Int(int(e["blockPos"][1]) + dy), Int(int(e["blockPos"][2]) + dz)])
        self.taille = tuple(int(v) for v in nouvelle_taille)

    def chercher(self, *noms):
        noms = {nom_complet(n) for n in noms}
        return sorted(p for p, b in self.blocs.items() if b.nom in noms)

    def compter(self):
        d = {}
        for b in self.blocs.values():
            d[b.nom] = d.get(b.nom, 0) + 1
        return d


class Origine:
    """L'origine de la couche dans la dimension (« origine » du JSON d'arene) : structure <-> monde."""

    def __init__(self, ox, oy, oz):
        self.o = (int(ox), int(oy), int(oz))

    def monde(self, p):
        return [int(p[i]) + self.o[i] for i in range(3)]

    def local(self, p):
        return tuple(int(p[i]) - self.o[i] for i in range(3))


def boite_cases(de, a):
    x0, x1 = sorted((de[0], a[0]))
    y0, y1 = sorted((de[1], a[1]))
    z0, z1 = sorted((de[2], a[2]))
    for y in range(y0, y1 + 1):
        for z in range(z0, z1 + 1):
            for x in range(x0, x1 + 1):
                yield (x, y, z)


def dans_boite(p, de, a, marge=0):
    return all(min(de[i], a[i]) - marge <= p[i] <= max(de[i], a[i]) + marge for i in range(3))


# ---------------------------------------------------------------------------------------------------------------
# Nettoyage

def retirer_blocs_commande(s):
    """Retire tous les blocs de commande : toute mecanique passe en Java (plus besoin d'enable-command-block)."""
    cases = [p for p, b in s.blocs.items() if b.nom in BLOCS_COMMANDE]
    for p in cases:
        del s.blocs[p]
    return len(cases)


def poser_ancrages(s, positions):
    """Un bloc d'ancrage du grappin (mod donjon) a chaque position ; renvoie la liste posee."""
    for p in positions:
        s.poser(p, ANCRAGE)
    return [list(p) for p in positions]


# ---------------------------------------------------------------------------------------------------------------
# Zones sures

def palette_balcon(sol, mur, toit, vitre, comptoir, lumiere="minecraft:lantern"):
    return {"sol": sol, "mur": mur, "toit": toit, "vitre": vitre, "comptoir": comptoir, "lumiere": lumiere}


def balcon(s, cote, seuil, palette, largeur=7, profondeur=6, hauteur=4, sortie="tremplin", atterrissage=None, apogee=3,
           tremplin_niveau="sol"):
    """Construit une zone sure fermee, en surplomb, ouverte d'une seule case cote arene.

    seuil : la case du sol ou se trouve le tremplin (ou la trappe), sur le bord cote arene ; le balcon s'etend vers
            l'exterieur (DEHORS[cote]) sur `profondeur` cases et de part et d'autre sur `largeur` cases.
    sortie : "tremplin" (arc vers `atterrissage`) ou "chute" (trappe dans le plancher, colonne libre jusqu'a `atterrissage`).
    tremplin_niveau : "sol" (le bloc tremplin remplace le plancher, le joueur se tient dessus, dans la zone) ou "pieds"
                      (un bloc bas pose sur le plancher, a hauteur des pieds).
    Renvoie les positions (structure) : apparition, guichet, boite (de, a), tremplin (le bloc ; pour une chute, la case
    au-dessus du trou), sortie (juste dehors, devant l'ouverture), atterrissage, apogee, type.
    """
    assert cote in COTES, cote
    assert largeur % 2 == 1 and largeur >= 5 and profondeur >= 4 and hauteur >= 3
    dx, dz = DEHORS[cote]
    # Axe lateral, perpendiculaire a la direction exterieure : x pour nord et sud, z pour est et ouest
    lx, lz = (1, 0) if dx == 0 else (0, 1)
    demi = largeur // 2
    sx, sy, sz = seuil

    def case(avant, lateral, haut):
        """avant : 0 au seuil, croit vers l'exterieur ; lateral : -demi..demi ; haut : 0 = sol."""
        return (sx + dx * avant + lx * lateral, sy + haut, sz + dz * avant + lz * lateral)

    cases = []
    for avant in range(-1, profondeur + 1):
        for lateral in range(-demi - 1, demi + 2):
            for haut in range(-1, hauteur + 1):
                p = case(avant, lateral, haut)
                bord = avant in (-1, profondeur) or abs(lateral) == demi + 1
                if haut == -1:
                    s.poser(p, palette["sol"])
                elif haut == hauteur:
                    s.poser(p, palette["toit"])
                elif bord:
                    # cote arene (avant = -1) : vitres, sauf l'ouverture de 1 x 2 au droit du seuil
                    if avant == -1:
                        if lateral == 0 and haut in (0, 1):
                            s.poser(p, "air")
                        else:
                            s.poser(p, palette["vitre"])
                    else:
                        s.poser(p, palette["mur"])
                else:
                    s.poser(p, "air")
                cases.append(p)
    # Sol interieur plein (le tremplin le remplace au seuil), lumieres au plafond
    for lateral in (-demi + 1, demi - 1):
        s.poser(case(profondeur - 1, lateral, hauteur - 1), palette["lumiere"], {"hanging": "true"})
    # Comptoir du guichet sur le cote, guichetier derriere (renfoncement contre le mur)
    guichet = case(profondeur // 2, demi, 0)
    for k in (-1, 1):
        s.poser(case(profondeur // 2 + k, demi - 1, 0), palette["comptoir"])
    apparition = case(profondeur - 1, 0, 0)
    if sortie == "chute":
        # Trappe ouverte dans le plancher, au seuil : on tombe dans la colonne libre
        s.poser(case(0, 0, -1), "air")
        tremplin = case(0, 0, 0)
    elif tremplin_niveau == "pieds":
        tremplin = case(0, 0, 0)
        s.poser(tremplin, TREMPLIN)
    else:
        tremplin = case(0, 0, -1)
        s.poser(tremplin, TREMPLIN)
    # Juste dehors, devant l'ouverture (le mur vitre est a avant = -1 et fait partie de la zone)
    sortie_pos = case(-2, 0, 0)
    xs = [p[0] for p in cases]
    ys = [p[1] for p in cases]
    zs = [p[2] for p in cases]
    # La boite de zone : l'interieur, murs compris (un intrus colle au mur y est), sans le sol
    de = (min(xs), sy, min(zs))
    a = (max(xs), sy + hauteur - 1, max(zs))
    if atterrissage is None:
        atterrissage = case(-max(8, profondeur + 6), 0, -6)
    return {
        "cote": cote,
        "apparition": apparition,
        "angle": ANGLE_VERS_CENTRE[cote],
        "guichet": guichet,
        "de": de,
        "a": a,
        "tremplin": tremplin,
        "sortie": sortie_pos,
        "atterrissage": tuple(atterrissage),
        "apogee": apogee,
        "type": sortie,
    }


def zone_json(z, origine):
    """L'entree « zonesSures » du JSON d'arene (coordonnees monde)."""
    e = {"cote": z["cote"], "de": origine.monde(z["de"]), "a": origine.monde(z["a"]), "tremplin": origine.monde(z["tremplin"]),
         "atterrissage": origine.monde(z["atterrissage"]), "sortie": origine.monde(z["sortie"])}
    if z["type"] == "chute":
        e["type"] = "chute"
    else:
        e["apogee"] = z["apogee"]
    return e


# ---------------------------------------------------------------------------------------------------------------
# Trajectoire d'un tremplin (meme physique que LaunchArc, d'apres LivingEntity.travel en 1.21.1)

GRAVITE = 0.08
FROTTEMENT_VERTICAL = 0.98
FROTTEMENT_HORIZONTAL_AIR = 0.91


def simuler(depart, vitesse, ticks_max=200, sol_y=None):
    """Positions tick par tick (deplacement, puis gravite, puis frottements) jusqu'a redescendre sous sol_y."""
    x, y, z = depart
    vx, vy, vz = vitesse
    points = [(x, y, z)]
    for _ in range(ticks_max):
        x, y, z = x + vx, y + vy, z + vz
        points.append((x, y, z))
        vy = (vy - GRAVITE) * FROTTEMENT_VERTICAL
        vx *= FROTTEMENT_HORIZONTAL_AIR
        vz *= FROTTEMENT_HORIZONTAL_AIR
        if sol_y is not None and vy < 0 and y <= sol_y:
            break
    return points


def vol_tremplin(depart, arrivee, apogee):
    """La vitesse qui mene de depart a arrivee en culminant `apogee` au-dessus du plus haut des deux, et la trajectoire.

    Recherche numerique (meme modele que LaunchArc) : vy pour l'apogee, puis la vitesse horizontale qui fait toucher
    l'arrivee au tick ou l'on redescend a sa hauteur.
    """
    sommet = max(depart[1], arrivee[1]) + apogee
    vy = 0.0
    for _ in range(60):                                 # vy minimal qui atteint le sommet
        y, v = depart[1], vy
        haut = y
        for _ in range(200):
            y += v
            haut = max(haut, y)
            v = (v - GRAVITE) * FROTTEMENT_VERTICAL
            if v < 0:
                break
        if haut >= sommet:
            break
        vy += 0.05
    # Ticks jusqu'a redescendre a la hauteur d'arrivee
    y, v, n = depart[1], vy, 0
    while n < 400:
        y += v
        v = (v - GRAVITE) * FROTTEMENT_VERTICAL
        n += 1
        if v < 0 and y <= arrivee[1]:
            break
    dist = math.hypot(arrivee[0] - depart[0], arrivee[2] - depart[2])
    somme = sum(FROTTEMENT_HORIZONTAL_AIR ** k for k in range(n))
    vh = dist / somme if somme else 0.0
    ang = math.atan2(arrivee[2] - depart[2], arrivee[0] - depart[0])
    vitesse = (vh * math.cos(ang), vy, vh * math.sin(ang))
    return vitesse, simuler(depart, vitesse, ticks_max=n)


def ciel_degage(s, trajectoire, passable):
    """Les cases traversees par le corps (2 de haut) le long de la trajectoire sont toutes passables."""
    gene = []
    for (x, y, z) in trajectoire[1:]:
        for h in (0, 1):
            p = (math.floor(x), math.floor(y) + h, math.floor(z))
            if s.dedans(p) and not passable(s.nom(p)):
                gene.append(p)
    return gene


# ---------------------------------------------------------------------------------------------------------------
# Parcours a pied (les mouvements de verif_acces.py, plus sauts hauts pour la Rage et le Bond)

LIANES = {"twisting_vines", "twisting_vines_plant", "vine", "cave_vines", "cave_vines_plant", "kelp", "kelp_plant", "weeping_vines",
          "weeping_vines_plant"}
PLANTES = {"short_grass", "fern", "tall_grass", "large_fern", "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "oxeye_daisy",
           "cornflower", "lily_of_the_valley", "rose_bush", "peony", "lilac", "red_mushroom", "brown_mushroom", "moss_carpet", "glow_lichen",
           "hanging_roots", "spore_blossom", "seagrass", "tall_seagrass", "small_dripleaf", "snow", "sculk_vein"}
PASSABLES = {"air", "cave_air", "ladder", "bubble_column", "pink_petals", "light", "powder_snow", "water", "stone_pressure_plate",
             "stone_button", "black_carpet", "black_candle", "rail", "torch", "wall_torch", "soul_torch", "soul_wall_torch",
             "redstone_wire", "tripwire", "structure_void"} | LIANES | PLANTES
NON_SUPPORT = {"air", "cave_air", "ladder", "bubble_column", "lantern", "soul_lantern", "lightning_rod", "light", "chain", "iron_bars",
               "lava", "fire", "soul_fire", "water", "structure_void"} | LIANES | PLANTES


def court(nom):
    return nom.split(":", 1)[1] if nom.startswith("minecraft:") else nom


def est_passable(nom):
    c = court(nom)
    return (c in PASSABLES or c.endswith("_banner") or c.endswith("_door") or c.endswith("_trapdoor") or c.endswith("_carpet")
            or c.endswith("_pressure_plate") or c.endswith("_button") or c.endswith("_sign") or c.endswith("_candle"))


def est_support(nom):
    c = court(nom)
    if c in NON_SUPPORT or c.endswith("_fence") or c.endswith("_wall") or c.endswith("_pane") or c.endswith("_banner"):
        return False
    return not est_passable(nom) or c.endswith("_carpet")


# Sauts de verif_acces.py : (dx, dz, hauteurs d'arrivee essayees dans l'ordre)
SAUTS = ((2, 0, (1, 0, -1, -2)), (-2, 0, (1, 0, -1, -2)), (0, 2, (1, 0, -1, -2)), (0, -2, (1, 0, -1, -2)),
         (2, 1, (1, 0, -1)), (2, -1, (1, 0, -1)), (-2, 1, (1, 0, -1)), (-2, -1, (1, 0, -1)),
         (1, 2, (1, 0, -1)), (-1, 2, (1, 0, -1)), (1, -2, (1, 0, -1)), (-1, -2, (1, 0, -1)),
         (3, 0, (0, -1)), (-3, 0, (0, -1)), (0, 3, (0, -1)), (0, -3, (0, -1)),
         (3, 1, (0, -1)), (3, -1, (0, -1)), (-3, 1, (0, -1)), (-3, -1, (0, -1)),
         (1, 3, (0, -1)), (-1, 3, (0, -1)), (1, -3, (0, -1)), (-1, -3, (0, -1)),
         (2, 2, (1, 0, -1)), (2, -2, (1, 0, -1)), (-2, 2, (1, 0, -1)), (-2, -2, (1, 0, -1)))


def parcours(s, departs, saut_haut=1, sol_y=None, bloquees=frozenset(), limite=3_000_000):
    """Toutes les cases (pieds) atteignables a pied depuis `departs`.

    saut_haut : hauteur montee d'un saut depuis un appui (1 en vanilla, 4 avec la Rage ou le Bond), vers une case voisine
                ou par un saut de 2 blocs.
    sol_y : a cette hauteur et dessous, une case absente est pleine (le sol du monde sous la structure) ; None = vide.
    bloquees : cases comptees pleines (une zone sure qu'on veut sceller dans la verification).
    Les grilles sont calculees une fois avec numpy (une case de marge autour de la structure, 8 au-dessus).
    """
    import numpy as np
    X, Y, Z = s.taille
    NX, NY, NZ = X + 2, Y + 10, Z + 2
    passable = np.ones((NX, NY, NZ), dtype=bool)
    solide = np.zeros((NX, NY, NZ), dtype=bool)
    grimpe = np.zeros((NX, NY, NZ), dtype=bool)
    if sol_y is not None and sol_y >= 0:
        passable[:, :min(NY, sol_y + 1), :] = False
        solide[:, :min(NY, sol_y + 1), :] = True
    cache = {}
    for (x, y, z), b in s.blocs.items():
        if not (0 <= y < NY):
            continue
        v = cache.get(b.nom)
        if v is None:
            c = court(b.nom)
            v = cache[b.nom] = (est_passable(b.nom), est_support(b.nom), c in ("ladder", "bubble_column", "water") or c in LIANES)
        passable[x + 1, y, z + 1], solide[x + 1, y, z + 1], grimpe[x + 1, y, z + 1] = v
    for (x, y, z) in bloquees:
        if -1 <= x <= X and 0 <= y < NY and -1 <= z <= Z:
            passable[x + 1, y, z + 1], solide[x + 1, y, z + 1], grimpe[x + 1, y, z + 1] = False, True, False
    haut = np.zeros_like(passable)
    haut[:, :-1, :] = passable[:, 1:, :]
    haut2 = np.zeros_like(passable)
    haut2[:, :-2, :] = passable[:, 2:, :]
    dessous = np.zeros_like(passable)
    dessous[:, 1:, :] = solide[:, :-1, :]
    if sol_y is not None and sol_y >= -1:
        dessous[:, 0, :] = True
    debout_g = (passable & haut).tobytes()
    appui_g = ((dessous | grimpe) & passable & haut).tobytes()
    libre3_g = (passable & haut & haut2).tobytes()
    passable_g = passable.tobytes()
    grimpe_g = grimpe.tobytes()
    echelle = np.zeros_like(passable)
    for (x, y, z), b in s.blocs.items():
        if 0 <= y < NY and court(b.nom) == "ladder":
            echelle[x + 1, y, z + 1] = True
    echelle_g = echelle.tobytes()

    def i(p):
        x, y, z = p
        if not (-1 <= x <= X and 0 <= y < NY and -1 <= z <= Z):
            return -1
        return ((x + 1) * NY + y) * NZ + z + 1

    def lit(g, p, defaut=0):
        k = i(p)
        return g[k] if k >= 0 else defaut

    def tomber(p):
        x, y, z = p
        for yy in range(y, -1, -1):
            q = (x, yy, z)
            if not lit(debout_g, q):
                return None
            if lit(appui_g, q):
                return q
        return None

    sauts = SAUTS
    if saut_haut > 1:
        sauts = tuple((dx, dz, tuple(range(saut_haut, 1, -1)) + dys if abs(dx) + abs(dz) == 2 else dys) for dx, dz, dys in SAUTS)
    vus = set()
    file = deque()
    for d in departs:
        d = tuple(d)
        if lit(debout_g, d):
            vus.add(d)
            file.append(d)
    while file and len(vus) < limite:
        x, y, z = p = file.popleft()
        voisins = []
        sur_appui = lit(appui_g, p)
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q = (x + dx, y, z + dz)
            if lit(debout_g, q):
                t = q if lit(appui_g, q) else tomber(q)
                if t:
                    voisins.append(t)
            elif sur_appui:
                for h in range(1, saut_haut + 1):
                    if not lit(passable_g, (x, y + h + 1, z)):
                        break
                    q2 = (x + dx, y + h, z + dz)
                    if lit(appui_g, q2):
                        voisins.append(q2)
                        break
        if sur_appui and lit(passable_g, (x, y + 2, z)):
            for dx, dz, dys in sauts:
                inter = {(x + round(dx * k), z + round(dz * k)) for k in (1 / 3, 1 / 2, 2 / 3)} - {(x, z), (x + dx, z + dz)}
                if not all(lit(libre3_g, (ix, y, iz)) for ix, iz in inter):
                    continue
                for dy in dys:
                    if dy > 1 and not all(lit(passable_g, (x, y + k, z)) for k in range(3, dy + 2)):
                        continue
                    t = (x + dx, y + dy, z + dz)
                    if lit(appui_g, t):
                        voisins.append(t)
                        break
        if lit(grimpe_g, p) or lit(echelle_g, (x, y - 1, z)):
            for dy in (1, -1):
                q = (x, y + dy, z)
                if lit(debout_g, q) or (dy == -1 and lit(passable_g, q)):
                    voisins.append(q)
        for q in voisins:
            if q not in vus:
                vus.add(q)
                file.append(q)
    return vus


def sols_praticables(s, sol_y=None):
    """Cases (pieds) ou l'on tient debout : un bloc d'appui dessous, deux cases libres."""
    out = []
    for (x, y, z), b in s.blocs.items():
        if not est_support(b.nom):
            continue
        p = (x, y + 1, z)
        if est_passable(s.nom(p)) and est_passable(s.nom((x, y + 2, z))):
            out.append(p)
    return out


# ---------------------------------------------------------------------------------------------------------------
# Sorties

def lire_json(chemin):
    with open(chemin, encoding="utf-8") as f:
        return json.load(f)


def ecrire_json(chemin, data):
    Path(chemin).parent.mkdir(parents=True, exist_ok=True)
    with open(chemin, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")


def ecrire_positions(arene, data):
    """atelier/exports/<arene>_pvp_positions.json : ce que arene_pvp_json.py fusionne dans le JSON d'arene (monde)."""
    chemin = EXPORTS / f"{arene}_pvp_positions.json"
    ecrire_json(chemin, dict(data, _marque="[claude-build]"))
    return chemin


def origine_json(arene):
    """L'origine de la premiere couche du JSON d'arene actuel."""
    data = lire_json(ARENES_JSON / f"{arene}.json")
    return Origine(*data["couches"][0]["origine"])
