"""Arbres du monde neuf à retirer en entier : tout arbre dont un tronc ou une feuille tombe dans une colonne modifiée
(ou dans le masque de la cité) part avec tous ses troncs, puis les feuilles qui n'ont plus de tronc à 6 blocs (la
règle de Minecraft pour la chute des feuilles), puis lianes, cacao, ruches et neige posés dessus.

Ensemble creux de voxels : clés int64 triées, voisinages par searchsorted (pas de tableau 3D de la zone).
"""
from __future__ import annotations

import time

import numpy as np

from blocs import H, MIN_Y, Classes, Monde, decode_chunk, est_full

Y_BITS = 9


class Voxels:
    def __init__(self, x0, z0, W, D):
        self.x0, self.z0, self.W, self.D = x0, z0, W, D

    def cle(self, x, z, y):
        return ((np.asarray(x, np.int64) - self.x0) * self.D + (np.asarray(z, np.int64) - self.z0)) * (1 << Y_BITS) + (np.asarray(y, np.int64) - MIN_Y)

    def xyz(self, k):
        y = (k & ((1 << Y_BITS) - 1)) + MIN_Y
        c = k >> Y_BITS
        return c // self.D + self.x0, c % self.D + self.z0, y


def _voisins(keys, V: Voxels, offs):
    x, z, y = V.xyz(keys)
    out = []
    for ox, oy, oz in offs:
        xx, zz, yy = x + ox, z + oz, y + oy
        ok = (xx >= V.x0) & (xx < V.x0 + V.W) & (zz >= V.z0) & (zz < V.z0 + V.D) & (yy >= MIN_Y) & (yy < MIN_Y + H)
        out.append(np.where(ok, V.cle(xx, zz, yy), -1))
    return out


OFF6 = [(1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)]
OFF26 = [(a, b, c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1) if (a, b, c) != (0, 0, 0)]


def _cherche(sorted_keys, q):
    i = np.searchsorted(sorted_keys, q)
    i = np.minimum(i, len(sorted_keys) - 1)
    ok = sorted_keys[i] == q
    return i, ok


def extraire(dossier, box, sol, reg, bio, log=print):
    """Troncs, feuilles et décors d'arbres au-dessus du sol (scan) dans la boîte -> (Voxels, clés, types)."""
    x0, x1, z0, z1 = box
    cl = Classes(reg)
    m = Monde(dossier, cache=4)
    V = Voxels(x0, z0, x1 - x0 + 1, z1 - z0 + 1)
    ks, ts = [], []
    t = time.time()
    ys = np.arange(H)[:, None, None]
    for cx in range(x0 >> 4, (x1 >> 4) + 1):
        for cz in range(z0 >> 4, (z1 >> 4) + 1):
            c = m.chunk(cx, cz)
            if not est_full(c):
                continue
            b, _ = decode_chunk(c, reg, bio)
            bx, bz = cx * 16, cz * 16
            zs = np.clip(np.arange(bz, bz + 16) - z0, 0, sol.shape[0] - 1)
            xs = np.clip(np.arange(bx, bx + 16) - x0, 0, sol.shape[1] - 1)
            s = sol[zs][:, xs] - MIN_Y
            dessus = ys >= (s[None] - 1)
            typ = np.zeros(b.shape, np.int8)
            typ[cl.tronc[b]] = 1; typ[cl.feuille[b]] = 2; typ[cl.decor[b]] = 3
            typ[~dessus] = 0
            yy, zz, xx = np.nonzero(typ)
            gx, gz = xx + bx, zz + bz
            ok = (gx >= x0) & (gx <= x1) & (gz >= z0) & (gz <= z1)
            ks.append(V.cle(gx[ok], gz[ok], yy[ok] + MIN_Y)); ts.append(typ[yy, zz, xx][ok])
    k = np.concatenate(ks) if ks else np.zeros(0, np.int64)
    ty = np.concatenate(ts) if ts else np.zeros(0, np.int8)
    o = np.argsort(k); k, ty = k[o], ty[o]
    log(f'arbres : {int((ty == 1).sum())} troncs, {int((ty == 2).sum())} feuilles, {int((ty == 3).sum())} décors '
        f'lus en {time.time() - t:.0f} s')
    return V, k, ty


def a_retirer(V, k, ty, modif2d, log=print):
    """Clés à remplacer par de l'air. modif2d : colonnes modifiées (grille de la boîte, [z, x])."""
    t = time.time()
    if len(k) == 0:
        return k
    logs = k[ty == 1]; leaves = k[ty == 2]; decor = k[ty == 3]
    # 1. composantes de troncs (26-connexité) par propagation du plus petit indice
    lab = np.arange(len(logs))
    if len(logs):
        nb = [_cherche(logs, q) for q in _voisins(logs, V, OFF26)]
        for _ in range(200):
            old = lab.copy()
            for i, ok in nb:
                lab = np.where(ok, np.minimum(lab, lab[i]), lab)
            lab = lab[lab]
            if np.array_equal(lab, old):
                break
    # 2. propriétaire de chaque feuille : tronc le plus proche par chemin de feuilles (<= 6)
    own = np.full(len(leaves), -1, np.int64)
    if len(leaves) and len(logs):
        front_keys = logs; front_lab = lab
        for dist in range(1, 7):
            nk, nl = [], []
            for q in _voisins(front_keys, V, OFF6):
                i, ok = _cherche(leaves, q)
                ii = i[ok]
                sel = own[ii] < 0
                nk.append(ii[sel]); nl.append(front_lab[ok][sel])
            ii = np.concatenate(nk); ll = np.concatenate(nl)
            if len(ii) == 0:
                break
            o = np.lexsort((ll, ii)); ii, ll = ii[o], ll[o]
            first = np.ones(len(ii), bool); first[1:] = ii[1:] != ii[:-1]
            ii, ll = ii[first], ll[first]
            own[ii] = ll
            front_keys = leaves[ii]; front_lab = ll

    def colonne(keys):
        x, z, _ = V.xyz(keys)
        return modif2d[z - V.z0, x - V.x0]

    morts = set(np.unique(lab[colonne(logs)]).tolist()) if len(logs) else set()
    lv_in = colonne(leaves) if len(leaves) else np.zeros(0, bool)
    morts |= set(np.unique(own[lv_in & (own >= 0)]).tolist())
    morts = np.array(sorted(morts), np.int64)
    log_mort = np.isin(lab, morts) if len(logs) else np.zeros(0, bool)
    # 3. feuilles qui restent rattachées à un tronc vivant (<= 6)
    vivant = np.zeros(len(leaves), bool)
    if len(leaves) and (~log_mort).any():
        front = logs[~log_mort]
        for dist in range(1, 7):
            nxt = []
            for q in _voisins(front, V, OFF6):
                i, ok = _cherche(leaves, q)
                ii = i[ok]; ii = ii[~vivant[ii] & ~lv_in[ii]]    # les feuilles qui partent ne servent pas de chemin
                nxt.append(ii)
            ii = np.unique(np.concatenate(nxt))
            if len(ii) == 0:
                break
            vivant[ii] = True
            front = leaves[ii]
    # feuilles orphelines hors zone : on les laisse (déjà ainsi dans le monde neuf) ; dans la zone : retirées
    feuilles_mortes = ~vivant & ((own >= 0) | lv_in)
    retire = np.concatenate([logs[log_mort], leaves[feuilles_mortes]])
    retire.sort()
    # 4. décors accrochés à ce qui part (et chaînes de lianes)
    dec_mort = np.zeros(len(decor), bool)
    if len(decor) and len(retire):
        front = retire
        for _ in range(40):
            hit = np.zeros(len(decor), bool)
            for q in _voisins(front, V, OFF26):
                i, ok = _cherche(decor, q)
                hit[i[ok]] = True
            new = hit & ~dec_mort
            if not new.any():
                break
            dec_mort |= new
            front = decor[new]
        dec_mort |= colonne(decor)
    retire = np.unique(np.concatenate([retire, decor[dec_mort]]))
    restant_zone = int((vivant & lv_in).sum())
    log(f'arbres : {len(morts)} arbres retirés ({int(log_mort.sum())} troncs, {int(feuilles_mortes.sum())} feuilles, '
        f'{int(dec_mort.sum())} décors) ; feuilles d\'arbres gardés encore dans la zone : {restant_zone} ; {time.time() - t:.0f} s')
    return retire


def par_chunk(V, keys):
    """-> dict (cx, cz) -> tableau (n, 3) de (x, y, z)."""
    x, z, y = V.xyz(keys)
    ck = (x >> 4).astype(np.int64) * 100003 + (z >> 4)
    o = np.argsort(ck, kind='stable')
    out = {}
    if len(o) == 0:
        return out
    ck, x, y, z = ck[o], x[o], y[o], z[o]
    cuts = np.nonzero(np.diff(ck))[0] + 1
    for a, b in zip(np.r_[0, cuts], np.r_[cuts, len(ck)]):
        out[(int(x[a]) >> 4, int(z[a]) >> 4)] = np.stack([x[a:b], y[a:b], z[a:b]], 1)
    return out
