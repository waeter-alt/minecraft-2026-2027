"""Balayage d'une boîte de colonnes d'un monde : par colonne, hauteur du sol (plus haut bloc de terrain), plus haut
bloc d'eau libre au-dessus du sol, plus haut bloc non-air, biome au sol, profil des 8 blocs sous la surface, et
présence d'arbres (troncs / feuilles naturelles) au-dessus du sol.

  python scan.py <monde> <xmin> <xmax> <zmin> <zmax> <sortie.npz>
"""
from __future__ import annotations

import sys
import time

import numpy as np

from blocs import H, MIN_Y, Biomes, Classes, Monde, Registre, decode_chunk, est_full

PROF = 8


def scanner(dossier, x0, x1, z0, z1, reg=None, bio=None, log=True):
    reg = reg or Registre(); bio = bio or Biomes(); cl = Classes(reg)
    m = Monde(dossier)
    W, D = x1 - x0 + 1, z1 - z0 + 1
    sol = np.full((D, W), MIN_Y - 1, np.int16)
    eau = np.full((D, W), MIN_Y - 1, np.int16)
    dessus = np.full((D, W), MIN_Y - 1, np.int16)
    present = np.zeros((D, W), bool)
    biome = np.full((D, W), -1, np.int16)
    profil = np.zeros((PROF, D, W), np.int32)
    arbre = np.zeros((D, W), bool)
    vegetal = np.zeros((D, W), bool)
    dessus_id = np.zeros((D, W), np.int32)
    t = time.time(); n = 0
    ys = np.arange(H)[:, None, None]
    for cx in range(x0 >> 4, (x1 >> 4) + 1):
        for cz in range(z0 >> 4, (z1 >> 4) + 1):
            c = m.chunk(cx, cz)
            if not est_full(c):
                continue
            b, bi = decode_chunk(c, reg, bio); n += 1
            terr = cl.terrain[b]
            s = np.where(terr, ys, -1).max(axis=0)
            nonair = ~cl.air[b]
            dy = np.where(nonair, ys, -1).max(axis=0)
            w = np.where(cl.fluide[b] | cl.eau[b], ys, -1)
            w = np.where(ys > s[None], w, -1).max(axis=0)
            tr = (cl.tronc[b] | cl.feuille_nat[b]) & (ys > s[None])
            bx, bz = cx * 16, cz * 16
            ax0, ax1, az0, az1 = max(bx, x0), min(bx + 15, x1), max(bz, z0), min(bz + 15, z1)
            sx, sz = slice(ax0 - bx, ax1 - bx + 1), slice(az0 - bz, az1 - bz + 1)
            dxs, dzs = slice(ax0 - x0, ax1 - x0 + 1), slice(az0 - z0, az1 - z0 + 1)
            sol[dzs, dxs] = s[sz, sx] + MIN_Y
            dessus[dzs, dxs] = dy[sz, sx] + MIN_Y
            eau[dzs, dxs] = np.where(w[sz, sx] >= 0, w[sz, sx] + MIN_Y, MIN_Y - 1)
            present[dzs, dxs] = True
            arbre[dzs, dxs] = tr.any(axis=0)[sz, sx]
            vegetal[dzs, dxs] = ((cl.tronc[b] | cl.feuille[b]) & (ys > s[None])).any(axis=0)[sz, sx]
            zz, xx = np.meshgrid(np.arange(16), np.arange(16), indexing='ij')
            ss = np.maximum(s, 0)
            for k in range(PROF):
                profil[k, dzs, dxs] = b[np.maximum(ss - k, 0), zz, xx][sz, sx]
            dessus_id[dzs, dxs] = b[np.maximum(dy, 0), zz, xx][sz, sx]
            bb = bi[np.clip(ss // 4, 0, H // 4 - 1), zz // 4, xx // 4]
            biome[dzs, dxs] = bb[sz, sx]
    if log:
        print(f'scan {dossier[-40:]} : {n} chunks en {time.time() - t:.0f} s')
    return dict(sol=sol, eau=eau, dessus=dessus, present=present, biome=biome, profil=profil, arbre=arbre, vegetal=vegetal,
                dessus_id=dessus_id, box=np.array([x0, x1, z0, z1])), reg, bio


def sauver(path, d, reg, bio):
    np.savez_compressed(path, **d, cles=np.array(reg.cles), biomes=np.array(bio.noms))


if __name__ == '__main__':
    x0, x1, z0, z1 = map(int, sys.argv[2:6])
    d, reg, bio = scanner(sys.argv[1], x0, x1, z0, z1)
    sauver(sys.argv[6], d, reg, bio)
