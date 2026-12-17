"""Géométrie plane commune : point dans polygone (vectorisé), distance à un segment."""
import numpy as np


def inside_poly(poly, px, pz):
    res = np.zeros(np.shape(px), bool); n = len(poly)
    for i in range(n):
        ax, az = poly[i]; bx, bz = poly[(i + 1) % n]
        res ^= ((az > pz) != (bz > pz)) & (px < (bx - ax) * (pz - az) / (bz - az + 1e-12) + ax)
    return res


def segdist(px, pz, a, b):
    ab = b - a; t = np.clip(((px - a[0]) * ab[0] + (pz - a[1]) * ab[1]) / (ab @ ab), 0, 1)
    return np.hypot(px - (a[0] + t * ab[0]), pz - (a[1] + t * ab[1]))
