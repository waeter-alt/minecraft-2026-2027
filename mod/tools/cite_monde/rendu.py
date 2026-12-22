"""Rendus PNG : vue du ciel ombrée, carte des hauteurs, coupes verticales le long d'un segment.

Les couleurs viennent des textures du jar de ressources vanilla (neoforge-*-client-extra*.jar, cherché sous
mod/build/moddev/artifacts de ce dépôt ou de ses worktrees voisins) et du jar du mod ; variable CITE_JARS pour
en donner d'autres (séparés par ';').
"""
from __future__ import annotations

import glob
import os

import numpy as np
from PIL import Image, ImageDraw

from blocs import H, MIN_Y, Monde, decode_chunk, est_full
from textures import Textures, ramp

_ICI = os.path.dirname(os.path.abspath(__file__))


def jars():
    if os.environ.get('CITE_JARS'):
        return os.environ['CITE_JARS'].split(';')
    racine = os.path.abspath(os.path.join(_ICI, '..', '..', '..'))
    cands = []
    for base in [racine] + glob.glob(os.path.join(racine, '..', '*')):
        cands += glob.glob(os.path.join(base, 'mod', 'build', 'moddev', 'artifacts', '*client-extra*.jar'))
        cands += glob.glob(os.path.join(base, 'mod', 'build', 'libs', 'interregne-*.jar'))
    out, vus = [], set()
    for c in cands:
        b = os.path.basename(c)
        if b not in vus:
            vus.add(b); out.append(c)
    return out


class Palette:
    def __init__(self, reg):
        self.reg = reg; self.tex = Textures(jars()); self.cache = []

    def table(self):
        while len(self.cache) < len(self.reg.noms):
            n = self.reg.noms[len(self.cache)]
            if n in ('minecraft:air', 'minecraft:cave_air', 'minecraft:void_air'):
                self.cache.append((215, 235, 250))
            else:
                self.cache.append(self.tex.color(n))
        return np.array(self.cache, np.uint8)


def ciel(dessus_id, dessus_y, pal: Palette, present=None):
    rgb = pal.table()[dessus_id].astype(float)
    t = dessus_y.astype(float)
    gy = np.zeros_like(t); gy[1:, 1:] = t[1:, 1:] - t[:-1, :-1]
    rgb = np.clip(rgb * np.clip(1 + 0.08 * gy, 0.6, 1.35)[..., None], 0, 255).astype(np.uint8)
    if present is not None:
        rgb[~present] = 0
    return Image.fromarray(rgb)


def hauteurs(y, present=None, pas=4, lo=None, hi=None):
    lo = int(y[present].min()) if lo is None else lo
    hi = int(y[present].max()) if hi is None else hi
    hm = ramp(y.astype(float), lo, hi)
    band = y // pas
    e = np.zeros(y.shape, bool); e[1:, :] |= band[1:] != band[:-1]; e[:, 1:] |= band[:, 1:] != band[:, :-1]
    hm[e] = (hm[e] * 0.6).astype(np.uint8)
    if present is not None:
        hm[~present] = 0
    im = Image.fromarray(hm); d = ImageDraw.Draw(im)
    d.text((4, 4), f'Y {lo}..{hi}, courbes tous les {pas}', fill=(0, 0, 0))
    return im


def grille(im, x0, z0, pas=100, couleur=(255, 255, 255)):
    d = ImageDraw.Draw(im); w, h = im.size
    for x in range((x0 // pas + 1) * pas, x0 + w, pas):
        d.line([(x - x0, 0), (x - x0, 6)], fill=couleur); d.text((x - x0 + 2, 6), str(x), fill=couleur)
    for z in range((z0 // pas + 1) * pas, z0 + h, pas):
        d.line([(0, z - z0), (6, z - z0)], fill=couleur); d.text((8, z - z0 - 5), str(z), fill=couleur)
    return im


class Lecteur:
    """Lit des colonnes complètes d'un monde (chunks décodés en cache)."""

    def __init__(self, dossier, reg, bio, cache=64):
        self.m = Monde(dossier, cache=4); self.reg = reg; self.bio = bio; self.c = {}; self.ordre = []; self.max = cache

    def chunk(self, cx, cz):
        k = (cx, cz)
        if k not in self.c:
            ch = self.m.chunk(cx, cz)
            self.c[k] = decode_chunk(ch, self.reg, self.bio)[0] if est_full(ch) else None
            self.ordre.append(k)
            if len(self.ordre) > self.max:
                self.c.pop(self.ordre.pop(0), None)
        return self.c[k]

    def colonne(self, x, z):
        b = self.chunk(x >> 4, z >> 4)
        return np.zeros(H, np.int32) if b is None else b[:, z & 15, x & 15]


def coupe(lect: Lecteur, pal: Palette, a, b, ymin, ymax, titre='', marques=()):
    """Coupe verticale de a=(x,z) à b=(x,z), 1 colonne par bloc, 2 px par bloc en hauteur et en largeur."""
    n = int(max(abs(b[0] - a[0]), abs(b[1] - a[1]))) + 1
    xs = np.round(np.linspace(a[0], b[0], n)).astype(int); zs = np.round(np.linspace(a[1], b[1], n)).astype(int)
    cols = np.stack([lect.colonne(x, z) for x, z in zip(xs, zs)], axis=1)  # (H, n)
    sub = cols[ymin - MIN_Y:ymax - MIN_Y + 1][::-1]
    img = pal.table()[sub]
    im = Image.fromarray(img).resize((n * 2, sub.shape[0] * 2), Image.NEAREST)
    d = ImageDraw.Draw(im)
    for y in range((ymin // 10 + 1) * 10, ymax, 10):
        py = (ymax - y) * 2
        d.line([(0, py), (6, py)], fill=(0, 0, 0)); d.text((8, py - 6), str(y), fill=(0, 0, 0))
    for i in range(0, n, 50):
        d.line([(i * 2, im.height - 6), (i * 2, im.height)], fill=(0, 0, 0))
        d.text((i * 2 + 2, im.height - 16), f'{xs[i]},{zs[i]}', fill=(0, 0, 0))
    for i, c in marques:
        d.line([(i * 2, 0), (i * 2, im.height)], fill=c)
    d.text((4, 4), titre + f'  ({a[0]},{a[1]}) -> ({b[0]},{b[1]})', fill=(0, 0, 0))
    return im
