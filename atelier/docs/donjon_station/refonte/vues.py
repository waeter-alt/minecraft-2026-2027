"""Vues de dessus du Donjon de la Station tel qu'il est aujourd'hui, zone par zone, pour le dossier de la refonte.

    python vues.py        (demande nbtlib et Pillow)
Écrit vues/actuel_<zone>_y<y>.png. Une vue « coupe » le donjon à la hauteur y : pour chaque colonne, on voit le premier bloc
qui n'est pas de l'air à cette hauteur ou en dessous, plus sombre s'il est plus bas. Les blocs viennent du générateur actuel
(station_acte1, station_secteurs) en coordonnées du gabarit, avec les retouches de Luca par-dessus : c'est ce que contient
son monde (vérifié identique le 10/12). Rien n'est écrit dans le jeu.
"""
import hashlib
import sys
from pathlib import Path

from PIL import Image

sys.dont_write_bytecode = True
ICI = Path(__file__).resolve().parent
RACINE = ICI.parents[3]
sys.path.insert(0, str(RACINE / "atelier" / "scripts"))
SORTIE = ICI / "vues"

# zone -> structure du dépôt, titre, milieu (sec : on y marche ; noye : on y nage ; mixte : les deux)
ZONES = {
    "hall": {"nbt": "station_hall.nbt", "titre": "Le Hall des Bassins et le Vestiaire", "milieu": "sec"},
    "cuve": {"nbt": "station_cuve.nbt", "titre": "La Grande Cuve et le Drain", "milieu": "mixte"},
    "a": {"nbt": "station_a.nbt", "titre": "Secteur A, la Filtration", "milieu": "noye"},
    "b": {"nbt": "station_b.nbt", "titre": "Secteur B, la Chaufferie", "milieu": "mixte"},
    "c": {"nbt": "station_c.nbt", "titre": "Secteur C, les Turbines", "milieu": "mixte"},
    "cheminee": {"nbt": "station_cheminee.nbt", "titre": "La Cheminée et le Poste", "milieu": "mixte"},
    "reservoir": {"nbt": "station_reservoir.nbt", "titre": "Le Réservoir et l'Exutoire", "milieu": "noye"},
}

VIDES = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air", "minecraft:light", "minecraft:barrier", "minecraft:structure_void"}

COULEURS = {
    "water": (48, 96, 200), "white_concrete": (225, 228, 230), "smooth_quartz": (236, 230, 220), "quartz_bricks": (230, 224, 214),
    "quartz_stairs": (230, 224, 214), "quartz_slab": (230, 224, 214), "quartz_pillar": (232, 226, 216),
    "deepslate_tiles": (55, 55, 62), "cracked_deepslate_tiles": (60, 60, 66), "cracked_deepslate_bricks": (70, 70, 76),
    "polished_deepslate": (72, 72, 78), "waxed_weathered_copper": (108, 160, 120), "waxed_copper_grate": (192, 110, 80),
    "waxed_cut_copper": (196, 112, 82), "waxed_copper_block": (192, 108, 80), "waxed_cut_copper_stairs": (196, 112, 82),
    "smooth_sandstone": (216, 204, 156), "sandstone": (210, 198, 150), "sand": (220, 210, 160), "gravel": (130, 124, 120),
    "prismarine_bricks": (100, 170, 150), "dark_prismarine": (52, 92, 76), "bricks": (150, 82, 66), "brick_stairs": (150, 82, 66),
    "tuff_bricks": (98, 102, 92), "tuff_brick_slab": (98, 102, 92), "polished_tuff": (104, 108, 100),
    "light_blue_concrete": (60, 170, 215), "cyan_concrete": (22, 120, 135), "blue_concrete": (45, 48, 140), "black_concrete": (12, 14, 18),
    "cyan_terracotta": (86, 92, 92), "light_blue_terracotta": (114, 108, 138), "mossy_stone_bricks": (110, 120, 96),
    "sea_lantern": (240, 250, 245), "ochre_froglight": (246, 230, 160), "verdant_froglight": (220, 244, 200),
    "blast_furnace": (90, 90, 94), "coal_block": (20, 20, 22), "iron_block": (210, 210, 210), "iron_bars": (150, 150, 150),
    "chain": (60, 64, 76), "ladder": (160, 120, 70), "jungle_leaves": (60, 130, 40), "jungle_log": (90, 70, 40),
    "birch_slab": (196, 180, 124), "birch_fence": (196, 180, 124), "white_wool": (240, 240, 240), "diorite_wall": (200, 200, 200),
    "white_stained_glass": (240, 240, 245), "light_blue_stained_glass": (120, 170, 220), "light_blue_stained_glass_pane": (120, 170, 220),
    "copper_casing": (170, 110, 70), "fluid_pipe": (190, 120, 80), "framed_glass": (200, 220, 225), "copper_tiles": (196, 116, 84),
    "shaft": (120, 120, 120), "cogwheel": (140, 110, 70), "large_cogwheel": (140, 110, 70),
    "courant_station": (80, 130, 220), "vanne_station": (90, 96, 104), "planche_station": (190, 150, 100), "echelle_station": (120, 124, 130),
    "casier": (60, 110, 160), "banc": (170, 130, 90), "cadran": (220, 220, 200), "ancrage": (255, 210, 40),
}


def couleur(nom_bloc):
    """La couleur d'un bloc en vue de dessus : celle de la table, sinon une couleur fixe tirée du nom."""
    court = nom_bloc.split(":")[-1]
    if court in COULEURS:
        return COULEURS[court]
    h = hashlib.md5(nom_bloc.encode()).digest()
    return (60 + h[0] % 160, 60 + h[1] % 160, 60 + h[2] % 160)


def plan_coupe(blocs, y, echelle=3):
    """Vue de dessus des blocs {(x, y, z): (nom, props)} coupés à la hauteur y (x vers la droite, z vers le bas)."""
    xs = [p[0] for p in blocs]
    zs = [p[2] for p in blocs]
    x0, z0 = min(xs), min(zs)
    haut, fond, eau = {}, {}, {}
    for (x, by, z), (nom, _) in blocs.items():
        if by > y or nom in VIDES:
            continue
        if nom == "minecraft:water":                             # l'eau se dessine par-dessus le fond, en transparence
            if by > eau.get((x, z), -10 ** 9):
                eau[(x, z)] = by
        elif by > fond.get((x, z), (-10 ** 9, None))[0]:
            fond[(x, z)] = (by, nom)
    for c in set(fond) | set(eau):
        haut[c] = (fond.get(c, (None, None)), eau.get(c))
    img = Image.new("RGB", (max(xs) - x0 + 1, max(zs) - z0 + 1), (16, 16, 20))
    eau_c = couleur("minecraft:water")
    for (x, z), ((by, nom), ey) in haut.items():
        if nom is None or (ey is not None and ey - by > 14):     # que de l'eau, ou un fond trop profond pour se voir
            r, g, b = eau_c
        else:
            f = max(0.35, 1 - max(0, y - by - 1) * 0.04)
            r, g, b = (int(v * f) for v in couleur(nom))
            if ey is not None and ey > by:
                r, g, b = (int(v * 0.45 + w * 0.55) for v, w in zip((r, g, b), eau_c))
        img.putpixel((x - x0, z - z0), (r, g, b))
    return img.resize((img.width * echelle, img.height * echelle), Image.NEAREST) if echelle != 1 else img


def _sources():
    import donjon_station as ds
    import station_acte1 as a1
    import station_retouches
    import station_secteurs as s2
    blocs, _ = a1.construire()
    parts, _ = s2.construire()
    zones = {"cuve": {p: s for p, s in blocs.items() if p[2] < ds.Z_COUPURE},
             "hall": {p: s for p, s in blocs.items() if p[2] >= ds.Z_COUPURE}}
    for cle in ("a", "b", "c", "cheminee", "reservoir"):
        zones[cle] = dict(parts[f"station_{cle}"])
    for p, s in station_retouches.charger().items():          # les retouches de Luca, là où elles tombent
        for z in zones.values():
            if p in z:
                z[p] = s
    return zones


_CACHE = {}


def blocs_zone(cle):
    if not _CACHE:
        _CACHE.update(_sources())
    return _CACHE[cle]


def coupes(blocs, nombre=3, ecart=8):
    """Les hauteurs de coupe d'une zone : 2 au-dessus de ses plus grands sols (un bloc plein avec 2 d'air au-dessus)."""
    plein = {p for p, (nom, _) in blocs.items() if nom not in VIDES and nom != "minecraft:water"}   # on marche au fond de l'eau aussi
    compte = {}
    for (x, y, z) in plein:
        if (x, y + 1, z) not in plein and (x, y + 2, z) not in plein and (x, y + 1, z) in blocs:
            compte[y] = compte.get(y, 0) + 1
    choisis = []
    for y, n in sorted(compte.items(), key=lambda t: -t[1]):
        if n < max(compte.values()) * 0.15 or len(choisis) == nombre:
            break
        if all(abs(y - c) >= ecart for c in choisis):
            choisis.append(y)
    return sorted(c + 2 for c in choisis)


def main():
    SORTIE.mkdir(exist_ok=True)
    ecrites = []
    for cle in ZONES:
        blocs = blocs_zone(cle)
        for y in coupes(blocs):
            chemin = SORTIE / f"actuel_{cle}_y{y}.png"
            plan_coupe(blocs, y).save(chemin)
            ecrites.append(chemin)
    return ecrites


if __name__ == "__main__":
    for c in main():
        print(c.relative_to(ICI))
