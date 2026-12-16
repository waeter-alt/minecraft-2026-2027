"""Blocs et chunks : registre global d'états (Compound <-> entier), classes de blocs, décodage d'un chunk entier en
tableau numpy (Y, Z, X) et réencodage des sections (blocs + biomes), accès paresseux à un monde (régions en cache).

Utilisé par cite_monde.py, verifier.py et les autres scripts du dossier.
"""
from __future__ import annotations

import os
from collections import OrderedDict

import numpy as np

from anvil_io import Byte, Compound, List, Region, String, pack_indices, unpack_indices, _bits

MIN_Y, H = -64, 384
NSEC = H // 16

# ---------------------------------------------------------------- registre global des états


class Registre:
    """Chaque état de bloc distinct (nom + propriétés) reçoit un entier ; l'air vaut 0."""

    def __init__(self):
        self.cles: list[str] = []
        self.etats: list[Compound] = []
        self.index: dict[str, int] = {}
        self.noms: list[str] = []
        self.id('minecraft:air')

    @staticmethod
    def cle(etat) -> str:
        p = etat.get('Properties')
        if not p:
            return str(etat['Name'])
        return str(etat['Name']) + '[' + ','.join(f'{k}={p[k]}' for k in sorted(p)) + ']'

    def id_etat(self, etat) -> int:
        k = self.cle(etat)
        i = self.index.get(k)
        if i is None:
            i = self.index[k] = len(self.cles)
            self.cles.append(k)
            c = Compound(); c['Name'] = String(str(etat['Name']))
            if etat.get('Properties'):
                pr = Compound()
                for kk in sorted(etat['Properties']):
                    pr[kk] = String(str(etat['Properties'][kk]))
                c['Properties'] = pr
            self.etats.append(c)
            self.noms.append(str(etat['Name']))
        return i

    def id(self, nom: str, **props) -> int:
        c = Compound(); c['Name'] = String(nom if ':' in nom else 'minecraft:' + nom)
        if props:
            pr = Compound()
            for k, v in props.items():
                pr[k] = String(str(v).lower() if isinstance(v, bool) else str(v))
            c['Properties'] = pr
        return self.id_etat(c)

    def prop(self, i: int, k: str):
        p = self.etats[i].get('Properties')
        return None if not p or k not in p else str(p[k])

    def classe(self, pred) -> np.ndarray:
        return np.array([bool(pred(n, e)) for n, e in zip(self.noms, self.etats)], bool)


class Biomes:
    def __init__(self):
        self.noms: list[str] = []
        self.index: dict[str, int] = {}

    def id(self, nom: str) -> int:
        i = self.index.get(nom)
        if i is None:
            i = self.index[nom] = len(self.noms); self.noms.append(nom)
        return i

# ---------------------------------------------------------------- classes de blocs (par nom)


AIRS = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air'}
EAUX = {'minecraft:water', 'minecraft:bubble_column', 'minecraft:kelp', 'minecraft:kelp_plant', 'minecraft:seagrass',
        'minecraft:tall_seagrass'}
TERRAIN_NOMS = {
    'stone', 'granite', 'diorite', 'andesite', 'deepslate', 'tuff', 'calcite', 'dirt', 'coarse_dirt', 'rooted_dirt',
    'grass_block', 'podzol', 'mycelium', 'mud', 'clay', 'sand', 'red_sand', 'gravel', 'sandstone', 'red_sandstone',
    'terracotta', 'snow_block', 'moss_block', 'dirt_path', 'farmland', 'bedrock', 'smooth_basalt', 'dripstone_block',
    'packed_ice', 'blue_ice', 'magma_block', 'obsidian', 'suspicious_sand', 'suspicious_gravel', 'muddy_mangrove_roots',
    'infested_stone', 'infested_deepslate', 'amethyst_block', 'budding_amethyst', 'raw_iron_block', 'raw_copper_block',
    'powder_snow'}
GRAVITE = {'sand', 'red_sand', 'gravel', 'suspicious_sand', 'suspicious_gravel', 'anvil', 'chipped_anvil',
           'damaged_anvil', 'dragon_egg'}
DECOR_ARBRE = {'vine', 'cocoa', 'bee_nest', 'snow', 'mangrove_propagule', 'weeping_vines', 'weeping_vines_plant',
               'glow_lichen', 'hanging_roots'}


def court(n: str) -> str:
    return n.split(':', 1)[1] if n.startswith('minecraft:') else n


def est_terrain(n: str, e=None) -> bool:
    c = court(n)
    if not n.startswith('minecraft:'):
        return False
    return c in TERRAIN_NOMS or c.endswith('_ore') or c.endswith('terracotta') or c.endswith('_concrete_powder')


def est_tronc(n: str, e=None) -> bool:
    c = court(n)
    return n.startswith('minecraft:') and (c.endswith('_log') or c.endswith('_wood') or c in ('mushroom_stem', 'mangrove_roots'))


def est_feuille(n: str, e=None) -> bool:
    c = court(n)
    return n.startswith('minecraft:') and (c.endswith('_leaves') or c in ('red_mushroom_block', 'brown_mushroom_block'))


def est_feuille_naturelle(n: str, e=None) -> bool:
    if not est_feuille(n):
        return False
    p = e.get('Properties') if e is not None else None
    return not (p and str(p.get('persistent', 'false')) == 'true')


def est_eau(n: str, e=None) -> bool:
    if n in EAUX:
        return True
    p = e.get('Properties') if e is not None else None
    return bool(p and str(p.get('waterlogged', 'false')) == 'true')


def est_air(n: str, e=None) -> bool:
    return n in AIRS


def est_gravite(n: str, e=None) -> bool:
    c = court(n)
    return n.startswith('minecraft:') and (c in GRAVITE or c.endswith('_concrete_powder'))


def est_decor_arbre(n: str, e=None) -> bool:
    return n.startswith('minecraft:') and court(n) in DECOR_ARBRE


def est_fluide_libre(n: str, e=None) -> bool:
    """Eau ou lave (pas les blocs gorgés d'eau) : ce qui coule si un voisin s'ouvre."""
    return n in ('minecraft:water', 'minecraft:lava', 'minecraft:bubble_column')


def est_plante(n: str, e=None) -> bool:
    """Tout ce qui n'est ni air, ni eau, ni terrain, ni arbre (fleurs, herbes, champignons, constructions…)."""
    return not (est_air(n) or est_terrain(n) or est_tronc(n) or est_feuille(n) or n in EAUX
                or n in ('minecraft:lava',))


class Classes:
    """Tables booléennes par id, recalculées quand le registre a grandi."""
    PREDS = dict(terrain=est_terrain, tronc=est_tronc, feuille=est_feuille, feuille_nat=est_feuille_naturelle,
                 eau=est_eau, air=est_air, gravite=est_gravite, decor=est_decor_arbre, fluide=est_fluide_libre,
                 plante=est_plante)

    def __init__(self, reg: Registre):
        self.reg = reg; self.n = -1; self._t = {}

    def __getattr__(self, k):
        if k in Classes.PREDS:
            if self.n != len(self.reg.cles):
                self._t = {kk: self.reg.classe(p) for kk, p in Classes.PREDS.items()}
                self.n = len(self.reg.cles)
            return self._t[k]
        raise AttributeError(k)

# ---------------------------------------------------------------- chunk <-> tableaux


def decode_chunk(c, reg: Registre, bio: Biomes):
    """-> (blocs int32 (384,16,16) ordre y,z,x ; biomes int16 (96,4,4) ordre y,z,x, -1 si absent)."""
    blocs = np.zeros((H, 16, 16), np.int32)
    biomes = np.full((H // 4, 4, 4), -1, np.int16)
    for s in c.get('sections', []):
        sy = int(s['Y'])
        if sy < MIN_Y >> 4 or sy >= (MIN_Y + H) >> 4:
            continue
        y0 = sy * 16 - MIN_Y
        bs = s.get('block_states')
        if bs is not None:
            pal = bs['palette']
            g = np.array([reg.id_etat(e) for e in pal], np.int32)
            idx = unpack_indices(bs.get('data'), 4096, _bits(len(pal), 4))
            blocs[y0:y0 + 16] = g[idx].reshape(16, 16, 16)
        b = s.get('biomes')
        if b is not None:
            pal = b['palette']
            g = np.array([bio.id(str(n)) for n in pal], np.int16)
            nb = (len(pal) - 1).bit_length() if len(pal) > 1 else 0
            idx = unpack_indices(b.get('data'), 64, nb)
            biomes[y0 // 4:y0 // 4 + 4] = g[idx].reshape(4, 4, 4)
    return blocs, biomes


def encode_sections(blocs: np.ndarray, biomes: np.ndarray, reg: Registre, bio: Biomes) -> List:
    """Sections -4..19 (blocs + biomes), sans lumière (le serveur la recalcule : isLightOn = 0)."""
    out = List(elem=10)
    for si in range(NSEC):
        sy = si + (MIN_Y >> 4)
        sec = Compound(); sec['Y'] = Byte(sy)
        a = blocs[si * 16:(si + 1) * 16].reshape(-1)
        used, inv = np.unique(a, return_inverse=True)
        bs = Compound(); bs['palette'] = List([reg.etats[int(i)] for i in used], elem=10)
        if len(used) > 1:
            bs['data'] = pack_indices(inv.astype(np.int64), _bits(len(used), 4))
        sec['block_states'] = bs
        b = biomes[si * 4:(si + 1) * 4].reshape(-1)
        bu, binv = np.unique(b, return_inverse=True)
        bc = Compound(); bc['palette'] = List([String(bio.noms[int(i)]) for i in bu], elem=8)
        if len(bu) > 1:
            bc['data'] = pack_indices(binv.astype(np.int64), (len(bu) - 1).bit_length())
        sec['biomes'] = bc
        out.append(sec)
    return out

# ---------------------------------------------------------------- monde


class Monde:
    """Accès paresseux aux régions d'une dimension (region/, entities/, poi/) ; au plus `cache` régions en mémoire,
    les régions modifiées sont écrites quand elles sortent du cache ou à save()."""

    def __init__(self, dossier: str, ecriture: bool = False, cache: int = 8):
        self.dossier = dossier; self.ecriture = ecriture; self.cache_max = cache
        self.regions: OrderedDict = OrderedDict()
        self.sales: set = set()

    def _region(self, kind, rx, rz, creer=False):
        k = (kind, rx, rz)
        r = self.regions.get(k)
        if r is not None:
            self.regions.move_to_end(k)
            return r
        p = os.path.join(self.dossier, kind, f'r.{rx}.{rz}.mca')
        if not os.path.exists(p) and not creer:
            return None
        r = Region(p); r.path = p
        self.regions[k] = r
        while len(self.regions) > self.cache_max:
            kk, rr = next(iter(self.regions.items()))
            self._ecrire(kk, rr)
            del self.regions[kk]
        return r

    def _ecrire(self, k, r):
        if k in self.sales:
            if not self.ecriture:
                raise RuntimeError('monde en lecture seule')
            os.makedirs(os.path.dirname(r.path), exist_ok=True)
            r.save(r.path)
            self.sales.discard(k)

    def chunk(self, cx, cz, kind='region'):
        r = self._region(kind, cx >> 5, cz >> 5)
        return None if r is None else r.get(cx & 31, cz & 31)

    def poser(self, cx, cz, c, kind='region'):
        r = self._region(kind, cx >> 5, cz >> 5, creer=True)
        r.put(cx & 31, cz & 31, c)
        self.sales.add((kind, cx >> 5, cz >> 5))

    def save(self):
        for k, r in list(self.regions.items()):
            self._ecrire(k, r)


def est_full(c) -> bool:
    return c is not None and str(c.get('Status', '')) in ('minecraft:full', 'full')
