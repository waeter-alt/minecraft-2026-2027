"""Dernière passe, après la redécoration serveur : retire hors de la cité les morceaux d'arbres qui ne tiennent à rien.

  python retouche.py --sortie <monde fini> [--travail <sortie>_travail]

- troncs : composante (26-connexité) dont aucun bloc ne touche (6 voisins) un bloc plein qui n'est pas de l'arbre ;
- feuilles naturelles (persistent=false) à plus de 6 pas de feuille d'un tronc restant (elles tomberaient en jeu).
Seulement sur le terrain refait et 10 blocs autour ; les colonnes du masque (bâti et arbres de Duncan) jamais. Chunks réécrits : lumière à refaire
(isLightOn = 0, Heightmaps retirées), le jeu la recalcule au chargement.
"""
from __future__ import annotations

import argparse
import os
import sys
import time

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from anvil_io import Byte, Int, Long, String, read_dat, write_dat  # noqa: E402
from blocs import MIN_Y, Biomes, Classes, Monde, Registre, decode_chunk, encode_sections  # noqa: E402
import arbres  # noqa: E402
from scan import scanner  # noqa: E402


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--sortie', required=True)
    ap.add_argument('--travail')
    a = ap.parse_args()
    t0 = time.time()
    trav = a.travail or a.sortie + '_travail'
    Dz = np.load(os.path.join(trav, 'dessin.npz'))
    x0, x1, z0, z1 = (int(v) for v in Dz['box'])
    m = Dz['masque'].astype(bool)
    from champs import plus_proche
    # zone traitée : terrain refait et ses abords (10 blocs), hors cité ; plus loin les arbres sont ceux du générateur
    zone = (plus_proche(Dz['modif'].astype(bool) & ~m)[0] <= 10) & ~m
    reg, bio = Registre(), Biomes()
    cl = Classes(reg)
    sc, _, _ = scanner(a.sortie, x0, x1, z0, z1, reg, bio, log=False)
    V, k, ty = arbres.extraire(a.sortie, (x0, x1, z0, z1), sc['sol'], reg, bio, print)
    logs, leaves = k[ty == 1], k[ty == 2]
    monde = Monde(a.sortie, ecriture=True, cache=16)
    cache = {}

    def bloc(x, z, y):
        ck = (x >> 4, z >> 4)
        if ck not in cache:
            c = monde.chunk(*ck)
            cache[ck] = None if c is None else decode_chunk(c, reg, bio)[0]
        b = cache[ck]
        return 0 if b is None else int(b[y - MIN_Y, z & 15, x & 15])

    # composantes de troncs
    lab = np.arange(len(logs))
    nb = [arbres._cherche(logs, q) for q in arbres._voisins(logs, V, arbres.OFF26)]
    for _ in range(300):
        old = lab.copy()
        for i, ok in nb:
            lab = np.where(ok, np.minimum(lab, lab[i]), lab)
        lab = lab[lab]
        if np.array_equal(lab, old):
            break
    lx, lz, ly = V.xyz(logs)
    appui = np.zeros(len(logs), bool)
    for n, (x, z, y) in enumerate(zip(lx, lz, ly)):
        for ox, oy, oz in arbres.OFF6:
            b = bloc(int(x + ox), int(z + oz), int(y + oy))
            if not (cl.air[b] or cl.tronc[b] or cl.feuille[b] or cl.decor[b] or cl.fluide[b] or cl.plante[b]):
                appui[n] = True
                break
    tenu = np.zeros(len(logs), bool)
    tenu[np.isin(lab, np.unique(lab[appui]))] = True
    dans_m = m[lz - z0, lx - x0]
    log_out = ~tenu & ~dans_m & zone[lz - z0, lx - x0]
    # feuilles naturelles rattachées (<= 6) aux troncs restants
    fx, fz, fy = V.xyz(leaves)
    nat = np.array([reg.prop(bloc(int(x), int(z), int(y)), 'persistent') != 'true' for x, z, y in zip(fx, fz, fy)], bool)
    vivant = np.zeros(len(leaves), bool)
    front = logs[~log_out]
    for _ in range(6):
        nxt = []
        for q in arbres._voisins(front, V, arbres.OFF6):
            i, ok = arbres._cherche(leaves, q)
            ii = i[ok]
            nxt.append(ii[~vivant[ii]])
        ii = np.unique(np.concatenate(nxt)) if nxt else np.zeros(0, int)
        if len(ii) == 0:
            break
        vivant[ii] = True
        front = leaves[ii]
    leaf_out = nat & ~vivant & zone[fz - z0, fx - x0]
    retire = np.sort(np.concatenate([logs[log_out], leaves[leaf_out]]))
    print(f'troncs détachés retirés : {int(log_out.sum())}, feuilles flottantes retirées : {int(leaf_out.sum())}')
    par = arbres.par_chunk(V, retire)
    for (cx, cz), pos in sorted(par.items()):
        c = monde.chunk(cx, cz)
        B, Bi = decode_chunk(c, reg, bio)
        B[pos[:, 1] - MIN_Y, pos[:, 2] - cz * 16, pos[:, 0] - cx * 16] = 0
        c['sections'] = encode_sections(B, np.where(Bi < 0, 0, Bi).astype(np.int16), reg, bio)
        c.pop('Heightmaps', None)
        c['isLightOn'] = Byte(0)
        monde.poser(cx, cz, c)
    monde.save()
    print(f'{len(par)} chunks réécrits ; fini en {time.time() - t0:.0f} s')
    finir(a.sortie)


def finir(sortie):
    """level.dat de livraison : matin, temps clair, cycles jour/météo remis (les scénarios serveur les coupent),
    aucun joueur enregistré."""
    p = os.path.join(sortie, 'level.dat')
    _, r = read_dat(p)
    d = r['Data']
    d['DayTime'] = Long(1000)
    d['raining'] = Byte(0); d['thundering'] = Byte(0)
    d['rainTime'] = Int(0); d['thunderTime'] = Int(0); d['clearWeatherTime'] = Int(36000)
    gr = d['GameRules']
    for k in ('doDaylightCycle', 'doWeatherCycle', 'doMobSpawning'):
        gr[k] = String('true')
    gr['spawnRadius'] = String('0')
    d.pop('Player', None)
    write_dat(p, r)
    for f in ('level.dat_old', 'session.lock'):
        if os.path.exists(os.path.join(sortie, f)):
            os.remove(os.path.join(sortie, f))
    for sd in ('playerdata', 'advancements', 'stats'):
        dd = os.path.join(sortie, sd)
        if os.path.isdir(dd):
            for f in os.listdir(dd):
                os.remove(os.path.join(dd, f))
    print('level.dat : matin, temps clair, cycles jour et météo actifs, aucun joueur')


if __name__ == '__main__':
    main()
