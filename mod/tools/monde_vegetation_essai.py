"""Essai du scénario cite-monde-vegetation sur une COPIE d'un monde (chantier pretest-complet, lot M1).

  python tools/monde_vegetation_essai.py preparer <monde> <cx> <cz> <masque.bin>
  python tools/monde_vegetation_essai.py verifier <monde> <cx> <cz>

preparer : dans le carré de 192 x 192 centré sur (cx, cz), retire toute la végétation (troncs, feuilles, herbes,
fleurs), comme un terrain remodelé ; pose deux mottes de terre flottantes (3 x 3 x 2, 8 blocs au-dessus du sol),
l'une dans la zone à décorer, l'autre au centre ; efface les heightmaps et éteint la lumière des chunks touchés
(comme le fera le transplant) ; écrit le masque IRMQ : 1 sur le carré, 0 sur le carré central de 48 x 48 (la « cité »).
verifier : compte la végétation dans la zone 1 et dans la zone 0, et regarde les deux mottes.
"""
from __future__ import annotations

import os
import struct
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'cite_monde'))
import anvil_io as A  # noqa: E402

R = 96
CENTRE = 24
PLANTES = {'short_grass', 'tall_grass', 'fern', 'large_fern', 'dandelion', 'poppy', 'blue_orchid', 'allium', 'azure_bluet',
           'red_tulip', 'orange_tulip', 'white_tulip', 'pink_tulip', 'oxeye_daisy', 'cornflower', 'lily_of_the_valley',
           'sunflower', 'lilac', 'rose_bush', 'peony', 'sweet_berry_bush', 'pumpkin', 'bee_nest', 'dead_bush', 'pink_petals',
           'torchflower', 'brown_mushroom', 'red_mushroom', 'vine', 'cocoa', 'melon', 'moss_carpet', 'leaf_litter', 'bush',
           'firefly_bush', 'wildflowers', 'short_dry_grass', 'tall_dry_grass'}


def vegetal(name: str) -> bool:
    n = name.split(':', 1)[1]
    return n in PLANTES or n.endswith('_leaves') or n.endswith('_log') or n.endswith('_wood') or n.endswith('_sapling')


def chunks(cx, cz):
    for x in range((cx - R) >> 4, ((cx + R) >> 4) + 1):
        for z in range((cz - R) >> 4, ((cz + R) >> 4) + 1):
            yield x, z


def ouvrir(monde, cache, x, z):
    key = (x >> 5, z >> 5)
    if key not in cache:
        cache[key] = A.Region(os.path.join(monde, 'region', f'r.{key[0]}.{key[1]}.mca'))
    return cache[key]


def zone(cx, cz, x, z):
    """2 = centre (masque 0), 1 = à décorer, 0 = dehors."""
    if abs(x - cx) <= CENTRE and abs(z - cz) <= CENTRE:
        return 2
    if abs(x - cx) <= R and abs(z - cz) <= R:
        return 1
    return 0


def sol(blocks_by_y, lx, lz):
    """Y du bloc de sol (plus haut bloc ni air ni eau ni végétal), dans une colonne {y_section: (pal, idx)}."""
    for sy in sorted(blocks_by_y, reverse=True):
        pal, idx = blocks_by_y[sy]
        for y in range(15, -1, -1):
            n = A.block_name(pal[idx[(y * 16 + lz) * 16 + lx]])
            if n in ('minecraft:air', 'minecraft:cave_air', 'minecraft:water') or vegetal(n):
                continue
            return sy * 16 + y
    return None


def preparer(monde, cx, cz, masque):
    cache = {}
    mottes = [(cx + 48, cz + 48), (cx, cz)]
    retires = 0
    for x, z in chunks(cx, cz):
        reg = ouvrir(monde, cache, x, z)
        ch = reg.get(x, z)
        if ch is None:
            raise SystemExit(f'chunk {x},{z} absent : prégénérer d abord')
        secs = {int(s['Y']): s for s in ch['sections']}
        dec = {}
        for sy, s in secs.items():
            b = A.section_blocks(s)
            if b is not None:
                dec[sy] = (list(b[0]), b[1].copy())
        air = None
        for sy, (pal, idx) in dec.items():
            names = [A.block_name(p) for p in pal]
            veg = np.array([vegetal(n) for n in names])
            if not veg.any():
                continue
            if air is None:
                air = A.Compound(); air['Name'] = A.String('minecraft:air')
            if 'minecraft:air' not in names:
                pal.append(air); names.append('minecraft:air')
            ai = names.index('minecraft:air')
            for lz in range(16):
                for lx in range(16):
                    if zone(cx, cz, x * 16 + lx, z * 16 + lz) == 0:
                        continue
                    for y in range(16):
                        i = (y * 16 + lz) * 16 + lx
                        if veg[idx[i]]:
                            idx[i] = ai
                            retires += 1
        for mx, mz in mottes:
            if mx >> 4 == x and mz >> 4 == z:
                g = sol(dec, mx & 15, mz & 15)
                for sy, (pal, idx) in dec.items():
                    names = [A.block_name(p) for p in pal]
                    for dx in (-1, 0, 1):
                        for dz in (-1, 0, 1):
                            for dy in (8, 9):
                                yy = g + dy
                                if yy >> 4 != sy:
                                    continue
                                if 'minecraft:dirt' not in names:
                                    d = A.Compound(); d['Name'] = A.String('minecraft:dirt'); pal.append(d); names.append('minecraft:dirt')
                                idx[((yy & 15) * 16 + ((mz + dz) & 15)) * 16 + ((mx + dx) & 15)] = names.index('minecraft:dirt')
                print(f'motte de terre en ({mx}, {g + 8}..{g + 9}, {mz}), sol Y {g}')
        for sy, (pal, idx) in dec.items():
            s = secs[sy]
            s['block_states'] = A.pack_states(pal, idx)
            s.pop('SkyLight', None); s.pop('BlockLight', None)
        ch.pop('Heightmaps', None)
        ch['isLightOn'] = A.Byte(0)
        reg.put(x, z, ch)
    for reg in cache.values():
        reg.save()
    x0, z0 = cx - R, cz - R
    w = h = 2 * R + 1
    vals = np.zeros((h, w), dtype=np.uint8)
    for j in range(h):
        for i in range(w):
            vals[j, i] = 0 if zone(cx, cz, x0 + i, z0 + j) == 2 else 1
    with open(masque, 'wb') as f:
        f.write(b'IRMQ' + struct.pack('>iiii', x0, z0, w, h) + vals.tobytes())
    print(f'{retires} blocs de végétation retirés ; masque {w} x {h} depuis ({x0}, {z0}) écrit dans {masque}')


def verifier(monde, cx, cz):
    cache = {}
    compte = {1: {}, 2: {}}
    mottes = {}
    for x, z in chunks(cx, cz):
        ch = ouvrir(monde, cache, x, z).get(x, z)
        for s in ch['sections']:
            b = A.section_blocks(s)
            if b is None:
                continue
            pal, idx = b
            names = [A.block_name(p) for p in pal]
            for lz in range(16):
                for lx in range(16):
                    zn = zone(cx, cz, x * 16 + lx, z * 16 + lz)
                    if zn == 0:
                        continue
                    for y in range(16):
                        n = names[idx[(y * 16 + lz) * 16 + lx]]
                        if vegetal(n):
                            k = 'tronc' if n.endswith('_log') else 'feuilles' if n.endswith('_leaves') else 'plante'
                            compte[zn][k] = compte[zn].get(k, 0) + 1
                        if n == 'minecraft:dirt':
                            for mx, mz in ((cx + 48, cz + 48), (cx, cz)):
                                if abs(x * 16 + lx - mx) <= 1 and abs(z * 16 + lz - mz) <= 1:
                                    yy = int(s['Y']) * 16 + y
                                    mottes.setdefault((mx, mz), []).append(yy)
    print('zone à décorer :', compte[1])
    print('centre (masque 0) :', compte[2])
    for (mx, mz) in ((cx + 48, cz + 48), (cx, cz)):
        ys = mottes.get((mx, mz), [])
        hauts = [y for y in ys if y >= max(ys) - 1] if ys else []
        print(f'motte ({mx}, {mz}) : {len(ys)} blocs de terre dans les 3 x 3 colonnes (Y max {max(ys) if ys else "-"}, {len(hauts)} sur les deux couches du haut)')


if __name__ == '__main__':
    cmd, monde, cx, cz = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
    if cmd == 'preparer':
        preparer(monde, cx, cz, sys.argv[5])
    else:
        verifier(monde, cx, cz)
