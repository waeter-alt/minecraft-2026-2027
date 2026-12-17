"""Champs 2D en numpy pur (pas de scipy) : distance euclidienne avec point le plus proche (jump flooding),
flou gaussien séparable, bruit de valeur lisse à plusieurs échelles, étiquetage de composantes connexes."""
from __future__ import annotations

import numpy as np


def plus_proche(graines: np.ndarray):
    """Pour chaque case, la graine (True) la plus proche : -> (distance, iz, ix). Jump flooding + 2 passes de finition
    (erreur typique < 0,5 bloc). Sans graine : distance infinie."""
    Hh, W = graines.shape
    iz = np.where(graines, np.arange(Hh)[:, None], -1).astype(np.int32)
    ix = np.where(graines, np.arange(W)[None, :], -1).astype(np.int32)
    if not graines.any():
        return np.full(graines.shape, np.inf), iz, ix
    Z, X = np.meshgrid(np.arange(Hh, dtype=np.int32), np.arange(W, dtype=np.int32), indexing='ij')

    def d2(a, b):
        return np.where(a >= 0, (a - Z) ** 2 + (b - X) ** 2, np.iinfo(np.int32).max)

    best = d2(iz, ix)
    k = 1 << int(np.ceil(np.log2(max(Hh, W))))
    pas = []
    while k >= 1:
        pas.append(k); k //= 2
    pas += [2, 1]
    for k in pas:
        for dz in (-k, 0, k):
            for dx in (-k, 0, k):
                if dz == 0 and dx == 0:
                    continue
                sz = np.roll(iz, (dz, dx), (0, 1)); sx = np.roll(ix, (dz, dx), (0, 1))
                # annule ce qui a fait le tour du tableau
                if dz > 0: sz[:dz] = -1
                if dz < 0: sz[dz:] = -1
                if dx > 0: sz[:, :dx] = -1
                if dx < 0: sz[:, dx:] = -1
                sx = np.where(sz >= 0, sx, -1)
                dd = d2(sz, sx)
                m = dd < best
                iz = np.where(m, sz, iz); ix = np.where(m, sx, ix); best = np.where(m, dd, best)
    return np.sqrt(best.astype(np.float64)), iz, ix


def flou(a: np.ndarray, sigma: float, masque_poids=None):
    """Flou gaussien séparable ; avec masque_poids, moyenne pondérée (les cases à poids 0 ne comptent pas)."""
    if sigma <= 0:
        return a.astype(float)
    r = int(3 * sigma) + 1
    k = np.exp(-0.5 * (np.arange(-r, r + 1) / sigma) ** 2); k /= k.sum()

    def conv(v):
        v = np.pad(v, ((r, r), (0, 0)), mode='edge')
        out = np.zeros((v.shape[0] - 2 * r, v.shape[1]))
        for i, w in enumerate(k):
            out += w * v[i:i + out.shape[0]]
        v = np.pad(out, ((0, 0), (r, r)), mode='edge')
        out = np.zeros((v.shape[0], v.shape[1] - 2 * r))
        for i, w in enumerate(k):
            out += w * v[:, i:i + out.shape[1]]
        return out

    if masque_poids is None:
        return conv(a.astype(float))
    w = masque_poids.astype(float)
    num = conv(a.astype(float) * w); den = conv(w)
    return np.where(den > 1e-6, num / np.maximum(den, 1e-9), a)


def bruit(shape, echelle: float, graine: int, origine=(0, 0)):
    """Bruit de valeur lisse (interpolation cubique d'une grille aléatoire), valeurs ~[-1, 1]. Stable par coordonnées
    absolues : origine = (z0, x0) de la grille."""
    rng = np.random.default_rng(graine)
    Hh, W = shape
    z = (np.arange(Hh) + origine[0]) / echelle; x = (np.arange(W) + origine[1]) / echelle
    gz0, gx0 = int(np.floor(z.min())) - 1, int(np.floor(x.min())) - 1
    gz1, gx1 = int(np.floor(z.max())) + 3, int(np.floor(x.max())) + 3
    # grille déterministe : hash des coordonnées entières
    GZ, GX = np.meshgrid(np.arange(gz0, gz1), np.arange(gx0, gx1), indexing='ij')
    h = (GZ.astype(np.int64) * 73856093) ^ (GX.astype(np.int64) * 19349663) ^ (graine * 83492791)
    h = (h * 2654435761) & 0xFFFFFFFF
    g = (h / 0xFFFFFFFF) * 2 - 1
    del rng
    fz = z - np.floor(z); fx = x - np.floor(x)
    iz = np.floor(z).astype(int) - gz0; ix = np.floor(x).astype(int) - gx0

    def cub(t):
        return t * t * (3 - 2 * t)

    wz = cub(fz)[:, None]; wx = cub(fx)[None, :]
    a = g[iz][:, ix]; b = g[iz][:, ix + 1]; c = g[iz + 1][:, ix]; d = g[iz + 1][:, ix + 1]
    return (a * (1 - wx) + b * wx) * (1 - wz) + (c * (1 - wx) + d * wx) * wz


def bruit_multi(shape, echelles, graine, origine=(0, 0)):
    """Somme normalisée de bruits à plusieurs échelles (poids proportionnels à l'échelle)."""
    tot = np.zeros(shape); pt = 0
    for i, e in enumerate(echelles):
        w = e ** 0.7
        tot += w * bruit(shape, e, graine * 31 + i, origine); pt += w
    return tot / pt


def bruit_1d(n: int, periodes, graine: int, periodique=True):
    """Bruit lisse sur un paramètre 0..n-1 (somme de sinus à phases aléatoires), ~[-1, 1]."""
    rng = np.random.default_rng(graine)
    t = np.arange(n) / n
    v = np.zeros(n)
    for p in periodes:
        k = max(1, round(1 / p)) if periodique else 1 / p
        v += (p ** 0.6) * np.sin(2 * np.pi * k * t + rng.uniform(0, 2 * np.pi))
    return v / (np.abs(v).max() + 1e-9)


def composantes(m: np.ndarray, connex8=True):
    """Étiquettes (0 = fond) des composantes connexes d'un masque booléen (union-find en Python sur les cases vraies)."""
    lab = np.zeros(m.shape, np.int32)
    zs, xs = np.nonzero(m)
    idx = -np.ones(m.shape, np.int64); idx[zs, xs] = np.arange(len(zs))
    parent = np.arange(len(zs))

    def find(a):
        while parent[a] != a:
            parent[a] = parent[parent[a]]; a = parent[a]
        return a

    voisins = [(-1, 0), (0, -1)] + ([(-1, -1), (-1, 1)] if connex8 else [])
    for dz, dx in voisins:
        z2, x2 = zs + dz, xs + dx
        ok = (z2 >= 0) & (x2 >= 0) & (x2 < m.shape[1])
        a = np.nonzero(ok)[0]
        j = idx[z2[a], x2[a]]
        good = j >= 0
        for u, v in zip(a[good], j[good]):
            ru, rv = find(u), find(v)
            if ru != rv:
                parent[max(ru, rv)] = min(ru, rv)
    roots = np.array([find(i) for i in range(len(zs))])
    _, lab_vals = np.unique(roots, return_inverse=True)
    lab[zs, xs] = lab_vals + 1
    return lab


def dilate(m: np.ndarray, r: int):
    d, _, _ = plus_proche(m)
    return d <= r


def _filtre(a, r, op):
    from numpy.lib.stride_tricks import sliding_window_view as sw
    for ax in (0, 1):
        pad = [(0, 0), (0, 0)]; pad[ax] = (r, r)
        p = np.pad(a, pad, mode='edge')
        a = op(sw(p, 2 * r + 1, axis=ax), axis=-1)
    return a


def fermeture(h, r):
    """Fermeture en niveaux de gris (max puis min, fenêtre carrée 2r+1) : bouche les creux étroits."""
    return _filtre(_filtre(h, r, np.max), r, np.min)
