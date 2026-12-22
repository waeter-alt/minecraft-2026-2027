"""Aperçus PNG du dessin (avant écriture) : hauteurs, pente, vue schématique."""
from __future__ import annotations

import os

import numpy as np
from PIL import Image, ImageDraw

import rendu


def pente(G):
    gz = np.abs(np.diff(G.astype(float), axis=0, append=G[-1:]))
    gx = np.abs(np.diff(G.astype(float), axis=1, append=G[:, -1:]))
    return np.maximum(gz, gx)


def dessin(D, br, breg, dossier, P):
    g = D['grille']; m = D['masque']; W = D['W']
    G = D['G'].astype(float)
    Hc = np.where(m, np.nan, G)
    Hc = np.where(np.isnan(Hc), np.nanmedian(Hc), Hc)
    im = rendu.hauteurs(np.round(Hc).astype(int), None, 2)
    a = np.asarray(im).copy()
    a[m] = (a[m] * 0.4).astype(np.uint8)
    a[W] = (40, 80, 200)
    a[D['eau_nat_gardee']] = (90, 140, 230)
    a[D['chemin'] > 0] = (150, 110, 60)
    rendu.grille(Image.fromarray(a), g.x0, g.z0, couleur=(0, 0, 0)).save(os.path.join(dossier, 'dessin_hauteurs.png'))
    p = pente(np.where(m, np.nan, G))
    p = np.nan_to_num(p, nan=0)
    pc = np.zeros(p.shape + (3,), np.uint8)
    pc[...] = (230, 230, 230)
    pc[p == 1] = (170, 210, 150); pc[p == 2] = (240, 200, 60); pc[p >= 3] = (220, 40, 40)
    pc[m] = (60, 60, 60); pc[W] = (40, 80, 200)
    pc[D['modif'] & ~m & ~W & (p == 0)] = (200, 230, 200)
    rendu.grille(Image.fromarray(pc), g.x0, g.z0, couleur=(0, 0, 0)).save(os.path.join(dossier, 'dessin_pentes.png'))
    # vue schématique : la cité à partir du scan brut n'existe pas encore ; on montre le terrain naturel autour
    pal = rendu.Palette(breg)
    ciel = np.asarray(rendu.ciel(br['dessus_id'], br['dessus'], pal)).copy()
    mod = D['modif'] & ~m
    vert = np.array([110, 160, 70], np.uint8)
    sh = np.clip(1 + 0.08 * np.diff(G, axis=0, prepend=G[:1]), 0.6, 1.35)[..., None]
    ciel[mod] = np.clip(vert * sh, 0, 255).astype(np.uint8)[mod]
    ciel[mod & D['sable']] = (219, 207, 163)
    ciel[W] = (50, 90, 200)
    ciel[D['roseau_h'] > 0] = (120, 180, 90)
    ciel[D['nenuphar']] = (30, 110, 30)
    ciel[D['chemin'] == 1] = (150, 120, 70); ciel[D['chemin'] == 2] = (130, 125, 120); ciel[D['chemin'] == 3] = (110, 80, 55)
    ciel[m] = (ciel[m] * 0.3).astype(np.uint8)
    rendu.grille(Image.fromarray(ciel), g.x0, g.z0).save(os.path.join(dossier, 'dessin_ciel.png'))
    fx, fz = P['fx'] + P['dx'], P['fz'] + P['dz']
    im = Image.fromarray(ciel)
    for nom, (cx_, cz_) in dict(so=(fx - 180, fz + 200), se=(fx + 180, fz + 200)).items():
        r = 130
        im.crop((cx_ - g.x0 - r, cz_ - g.z0 - r, cx_ - g.x0 + r, cz_ - g.z0 + r)).resize((520, 520), Image.NEAREST).save(
            os.path.join(dossier, f'dessin_zoom_{nom}.png'))
