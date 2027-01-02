"""Portes de la cité où la foule rentre le soir et d'où elle sort le matin (docs/cite-imperiale-foule.md).

Lit un monde de la cité (LECTURE SEULE) et écrit interregne/cite_imperiale/portes-foule.json : pour chaque vraie porte
qu'un passant peut atteindre à pied depuis une voie de la foule, le chemin de la voie jusqu'à une case derrière la porte.
À relancer dès qu'une porte, un seuil ou les voies de la cité changent :

    python tools/cite_monde/portes_foule.py run/client/saves/Couronne_vacante [--sec]

Coordonnées relatives à la première case de la première voie : le même fichier sert à tout monde où la cité est posée
(Couronne_vacante, Cite_test_80). --sec : n'écrit rien, affiche seulement.
"""
from __future__ import annotations

import heapq
import json
import math
import os
import struct
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import anvil_io as A  # noqa: E402

SORTIE = os.path.join(os.path.dirname(__file__), '../../src/main/resources/interregne/cite_imperiale/portes-foule.json')
LONG_MAX = 32      # blocs de chemin au plus entre la voie et la porte
MARCHE_MAX = 1.0   # comme les voies de la foule (FouleVoies.trace) ; un bloc plein d'un coup coûte cher, on préfère les marches
# Portes de façade de la taverne puis du casino : ceux qui veillent en sortent le soir et restent devant
VEILLEE = ((-128, 1, 19), (-127, 1, 19), (-95, 0, 30), (-94, 0, 30))
LIBRES = ('air', 'grass', 'fern', 'flower', 'tulip', 'poppy', 'dandelion', 'orchid', 'allium', 'bluet', 'daisy', 'cornflower',
          'lily_of', 'petals', 'button', 'torch', 'sign', 'banner', 'tripwire', 'rail', 'vine', 'glow_lichen', 'pressure_plate',
          'lever', 'redstone_wire', 'sapling')
PLATS = ('carpet', 'snow')


def lire_voies(b: bytes):
    p = 0

    def varint():
        nonlocal p
        v = s = 0
        while True:
            c = b[p]; p += 1
            v |= (c & 127) << s
            if c < 128:
                return v
            s += 7
    out = []
    for _ in range(varint()):
        n = varint()
        x, y, z = struct.unpack_from('>iii', b, p); p += 12
        voie = [(x, y, z)]
        for _ in range(n - 1):
            c = b[p]; p += 1
            x += c // 9 - 1; y += c // 3 % 3 - 1; z += c % 3 - 1
            voie.append((x, y, z))
        out.append(voie)
    return out


class Monde:
    def __init__(self, dossier):
        self.dossier, self.regions, self.chunks = dossier, {}, {}

    def etat(self, x, y, z):
        k = (x >> 4, z >> 4)
        if k not in self.chunks:
            r = (k[0] >> 5, k[1] >> 5)
            if r not in self.regions:
                self.regions[r] = A.Region(f'{self.dossier}/region/r.{r[0]}.{r[1]}.mca')
            c = self.regions[r].get(*k)
            self.chunks[k] = {} if c is None else {int(s['Y']): A.section_blocks(s) for s in c['sections']}
        s = self.chunks[k].get(y >> 4)
        return None if s is None else s[0][s[1][((y & 15) * 16 + (z & 15)) * 16 + (x & 15)]]


def forme(e):
    """(bas, haut, sol) de la collision dans sa case ; None = rien ; sol = hauteur où l'on se tient au milieu de la case."""
    if e is None:
        return None
    n = e['Name'].split(':')[1]
    p = e.get('Properties') or {}
    if 'trapdoor' in n:
        return (0, 1, None) if p.get('open') == 'true' else ((0.8, 1, 1) if p.get('half') == 'top' else (0, 0.19, 0.19))
    if 'shape' in p and p.get('half') in ('top', 'bottom'):
        return (0, 1, 0.75) if p['half'] == 'bottom' else (0, 1, 1)
    if p.get('type') in ('bottom', 'top'):
        return (0, 0.5, 0.5) if p['type'] == 'bottom' else (0.5, 1, 1)
    if any(k in n for k in PLATS) and n != 'snow_block':
        return (0, 0.07, 0.07)
    if n == 'dirt_path':
        return (0, 0.94, 0.94)
    if n.endswith(('_block', '_bricks')):
        return (0, 1, 1)
    if any(k in n for k in ('fence', 'wall', 'pane', 'bars', 'lantern', 'chain', 'water', 'lava', 'leaves', 'potted', 'barrel', 'door', 'porte', 'vitre', 'volet', 'rambarde', 'haie', 'jardiniere', 'banc')):
        return (0, 1.5 if 'fence' in n or 'wall' in n else 1, None)
    if n == 'light' or 'wool' not in n and any(k in n for k in LIBRES):
        return None
    return (0, 1, 1)


def main():
    monde_dir = sys.argv[1]
    data = A.read_dat(monde_dir + '/data/interregne_cite_foule.dat')[1]['data']
    voies = lire_voies(bytes(data['voies']))
    ox, oy, oz = voies[0][0]
    m = Monde(monde_dir)
    memo = {}

    def pose(x, z, y):
        """Hauteurs où un corps tient debout dans la colonne, pieds entre y-1 et y+1,99."""
        out = []
        for by in range(y - 2, y + 2):
            k = (x, by, z)
            if k not in memo:
                memo[k] = forme(m.etat(*k))
            f = memo[k]
            if f is None or f[2] is None:
                continue
            h = by + f[2]
            ok = True
            for cy in range(by + 1, by + 4):
                kk = (x, cy, z)
                if kk not in memo:
                    memo[kk] = forme(m.etat(*kk))
                g = memo[kk]
                if g is not None and cy + g[0] < h + 1.85 and cy + g[1] > h + 0.1:
                    ok = False
                # un tapis posé sur ce sol : on se tient dessus, compté à son propre tour
                if g is not None and g[2] is not None and g[1] < 0.3 and cy == by + 1:
                    ok = False
            if ok:
                out.append(h)
        return out

    # ---- cases de voie enregistrées à côté du sol (pavé relevé ou abaissé après leur tracé) : un passant y marcherait
    # enfoncé d'un bloc ou en l'air ; le mod les remet au sol
    sols = []
    for i, v in enumerate(voies):
        for j, (x, y, z) in enumerate(v):
            hs = pose(x, z, y) + pose(x, z, y - 2)
            h = min(hs, key=lambda q: abs(q - y)) if hs else y
            if abs(h - y) >= 0.9:
                sol = math.ceil(h - 0.1)
                sols.append([i, j, sol - y])
                v[j] = (x, sol, z)
    print(len(sols), 'cases de voie remises au sol')

    # ---- portes du monde
    x0, z0, x1, z1 = data['bornes']
    portes = []
    for cx in range((x0 - 24) >> 4, ((x1 + 24) >> 4) + 1):
        for cz in range((z0 - 24) >> 4, ((z1 + 24) >> 4) + 1):
            m.etat(cx * 16, 64, cz * 16)
            for sy, s in m.chunks[(cx, cz)].items():
                if s is None:
                    continue
                for i, e in enumerate(s[0]):
                    n = e['Name'].split(':')[1]
                    p = e.get('Properties') or {}
                    if p.get('half') == 'lower' and 'hinge' in p and n != 'iron_door':
                        for j in np.nonzero(s[1] == i)[0]:
                            j = int(j)
                            portes.append((cx * 16 + j % 16, sy * 16 + j // 256, cz * 16 + j // 16 % 16, n, p['facing'], p['open']))

    # ---- de toutes les voies vers les portes, à pied
    dist, avant = {}, {}
    tas = []
    for v in voies:
        for x, y, z in v:
            n = (x, z, float(y))
            dist[n] = 0.0
            heapq.heappush(tas, (0.0, n))
    while tas:
        d, n = heapq.heappop(tas)
        if d > dist[n] or d > LONG_MAX:
            continue
        x, z, h = n
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if not dx and not dz:
                    continue
                for g in pose(x + dx, z + dz, math.floor(h)):
                    if abs(g - h) > MARCHE_MAX:
                        continue
                    if dx and dz and (abs(g - h) > 0.1 or not any(abs(q - h) < 0.1 for q in pose(x + dx, z, math.floor(h)))
                                      or not any(abs(q - h) < 0.1 for q in pose(x, z + dz, math.floor(h)))):
                        continue
                    c = math.hypot(dx, dz) + abs(g - h) * 0.5
                    if abs(g - h) > 0.8 and not any(abs(q % 1 - 0.75) < 0.01 for q in (g, h)):
                        c += 4
                    # on passe plutôt à un bloc des murs
                    c += 0.3 * sum(not pose(x + dx + ax, z + dz + az, math.floor(g)) for ax, az in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                    nn = (x + dx, z + dz, g)
                    if d + c < dist.get(nn, 1e9):
                        dist[nn] = d + c
                        avant[nn] = n
                        heapq.heappush(tas, (d + c, nn))

    res, rate = [], []
    for x, y, z, nom, face, ouverte in portes:
        ax, az = (0, 1) if face in ('north', 'south') else (1, 0)
        mieux = None
        for s in (1, -1):
            dehors = [(x + ax * s, z + az * s, h) for h in pose(x + ax * s, z + az * s, y) if abs(h - y) <= MARCHE_MAX]
            dedans = [h for h in pose(x - ax * s, z - az * s, y) if abs(h - y) <= MARCHE_MAX]
            for n in dehors:
                if n in dist and dedans and (mieux is None or dist[n] < dist[mieux[0]]):
                    mieux = (n, (x - ax * s, z - az * s, dedans[0]))
        if mieux is None:
            rate.append((x, y, z))
            continue
        n, fond = mieux
        chemin = [n]
        while chemin[-1] in avant:
            chemin.append(avant[chemin[-1]])
        chemin.reverse()
        chemin += [(x, z, float(y)), fond]
        rel = (x - ox, y - oy, z - oz)
        res.append({'porte': list(rel), 'veillee': rel in VEILLEE,
                    'chemin': [[c[0] - ox, round(c[2] - oy, 2), c[1] - oz] for c in chemin]})
    res.sort(key=lambda r: r['porte'])
    if sum(r['veillee'] for r in res) != len(VEILLEE):
        sys.exit('Une porte de la taverne ou du casino a changé de place : corriger VEILLEE')
    for r in res:
        px, py, pz = r['porte']
        print(f"porte {px + ox} {py + oy} {pz + oz} : {len(r['chemin'])} cases, voie {r['chemin'][0][0] + ox} {r['chemin'][0][2] + oz}, "
              f"hauteurs {sorted(set(round(c[1] % 1, 2) for c in r['chemin']))}")
    print(len(res), 'portes retenues ;', len(rate), 'sans accès à pied :', rate)
    if '--sec' not in sys.argv:
        with open(SORTIE, 'w', encoding='utf-8', newline='\n') as f:
            f.write('{\n  "_doc": "Écrit par tools/cite_monde/portes_foule.py, ne pas modifier à la main. Cases relatives à la première case de la première voie.",\n')
            f.write(f'  "voies": {len(voies)},\n  "cases": {sum(map(len, voies))},\n  "sols": {json.dumps(sols, separators=(",", ":"))},\n  "portes": [\n')
            f.write(',\n'.join('    ' + json.dumps(r, separators=(',', ':')) for r in res))
            f.write('\n  ]\n}\n')


main()
