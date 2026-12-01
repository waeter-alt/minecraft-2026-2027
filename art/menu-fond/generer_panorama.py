"""Panorama de l'écran titre : un lac au crépuscule, des crêtes qui se perdent dans la brume, un château
minuscule au loin, quelques étoiles. Aucune source externe : tout est calculé ici (numpy + Pillow).

FancyMenu fait tourner le cube très lentement (voir properties.txt) ; le rendu est donc un panorama
cubique (panorama_0..5.png) et non une vidéo : poids faible, boucle sans couture par construction,
pas de mod vidéo (Watermedia) nécessaire.

Usage (depuis art/menu-fond) :
    python generer_panorama.py                    # écrit dans mod/env/config/fancymenu/panoramas/crepuscule/panorama
                                                   # et launcher/pack/config/fancymenu/panoramas/crepuscule/panorama
    python generer_panorama.py --apercu apercu.png # + une vue équirectangulaire pour juger l'ensemble

Orientation des faces (celle du rendu de FancyMenu/vanilla) : 0 devant, 1 droite, 2 derrière, 3 gauche,
4 dessus (bord haut = derrière), 5 dessous (bord haut = devant).
"""
import argparse
import os

import numpy as np
from PIL import Image

TAU = 2 * np.pi
RACINE = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
SORTIES = [
    os.path.join(RACINE, 'mod', 'env', 'config', 'fancymenu', 'panoramas', 'crepuscule', 'panorama'),
    os.path.join(RACINE, 'launcher', 'pack', 'config', 'fancymenu', 'panoramas', 'crepuscule', 'panorama'),
]


def hexa(h):
    h = h.lstrip('#')
    return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)])


def lisse(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def melange(a, b, k):
    return a + (b - a) * k[..., None]


# ---------- bruits périodiques en azimut (le tour complet se referme tout seul) ----------
def bruit1(az, K, graine):
    r = np.random.default_rng(graine).random(K)
    t = (az / TAU % 1.0) * K
    i0 = np.floor(t).astype(int) % K
    f = t - np.floor(t)
    f = f * f * (3 - 2 * f)
    return r[i0] * (1 - f) + r[(i0 + 1) % K] * f


def fbm1(az, K, octaves, graine, gain=0.5):
    tot, amp, norm = 0.0, 1.0, 0.0
    for o in range(octaves):
        tot = tot + amp * bruit1(az, K * 2 ** o, graine + 101 * o)
        norm += amp
        amp *= gain
    return tot / norm


def bruit2(az, y, KX, KY, graine):
    r = np.random.default_rng(graine).random((KY + 2, KX))
    tx = (az / TAU % 1.0) * KX
    ix = np.floor(tx).astype(int)
    fx = tx - np.floor(tx)
    ty = np.clip(y, 0, KY - 1e-6)
    iy = np.floor(ty).astype(int)
    fy = ty - np.floor(ty)
    fx = fx * fx * (3 - 2 * fx)
    fy = fy * fy * (3 - 2 * fy)
    a = r[iy, ix % KX] * (1 - fx) + r[iy, (ix + 1) % KX] * fx
    b = r[iy + 1, ix % KX] * (1 - fx) + r[iy + 1, (ix + 1) % KX] * fx
    return a * (1 - fy) + b * fy


def ecart_az(az, ref):
    return (az - ref + np.pi) % TAU - np.pi


# ---------- le décor ----------
AZ_SOLEIL = np.radians(25)
EL_SOLEIL = np.radians(-2.5)

# dégradés du ciel : (élévation en degrés, couleur), côté soleil couchant et côté opposé
CIEL_SOLEIL = [(0, '#e89a62'), (4, '#cf6e5c'), (10, '#8f476c'), (20, '#52346a'), (40, '#1d2147'), (70, '#0d1230'), (90, '#070b1c')]
CIEL_OPPOSE = [(0, '#4b3c6c'), (8, '#3a3263'), (20, '#25204c'), (40, '#151b3b'), (70, '#0a1029'), (90, '#070b1c')]


def degrade(stops, el_deg):
    xs = [s[0] for s in stops]
    cols = np.array([hexa(s[1]) for s in stops])
    return np.stack([np.interp(el_deg, xs, cols[:, c]) for c in range(3)], axis=-1)


ECHELLE_CHATEAU = 1.7


def castel(az_deg, centre):
    """Profil (en degrés au-dessus de la crête) d'un petit château : mur, donjon, deux tours à toit pointu."""
    d = ecart_az(np.radians(az_deg), np.radians(centre)) * 180 / np.pi / ECHELLE_CHATEAU
    h = np.where(np.abs(d) < 1.7, 0.9, 0.0)
    h = np.maximum(h, np.where(np.abs(d) < 0.42, 2.3, 0.0))
    h = np.maximum(h, np.where(np.abs(d) < 0.42, 2.3 + 0.9 * np.clip(1 - np.abs(d) / 0.42, 0, 1) * 1.6, 0.0))
    for c in (-1.35, 1.2):
        dc = np.abs(d - c)
        h = np.maximum(h, np.where(dc < 0.22, 3.1, 0.0))
        h = np.maximum(h, np.where(dc < 0.3, 3.1 + 1.5 * np.clip(1 - dc / 0.3, 0, 1), 0.0))
    return h * ECHELLE_CHATEAU


def etoiles(dx, dy, dz, el_deg):
    """Points lumineux : une étoile possible par cellule 3D, tirée de façon déterministe."""
    S = 70.0
    cx, cy, cz = np.floor(dx * S), np.floor(dy * S), np.floor(dz * S)
    h = (cx * 73856093 + cy * 19349663 + cz * 83492791).astype(np.int64) & 0x7FFFFFFF
    h = (h * 1103515245 + 12345) & 0x7FFFFFFF
    present = (h % 1000) < 11
    h2 = (h * 69069 + 1) & 0x7FFFFFFF
    ox = 0.2 + 0.6 * ((h2 % 997) / 997)
    h3 = (h2 * 69069 + 1) & 0x7FFFFFFF
    oy = 0.2 + 0.6 * ((h3 % 991) / 991)
    h4 = (h3 * 69069 + 1) & 0x7FFFFFFF
    oz = 0.2 + 0.6 * ((h4 % 983) / 983)
    h5 = (h4 * 69069 + 1) & 0x7FFFFFFF
    b = 0.25 + 0.75 * ((h5 % 1009) / 1009) ** 3
    sx, sy, sz = (cx + ox) / S, (cy + oy) / S, (cz + oz) / S
    n = np.sqrt(sx * sx + sy * sy + sz * sz)
    cosang = np.clip((dx * sx + dy * sy + dz * sz) / n, -1, 1)
    ang = np.degrees(np.arccos(cosang))
    v = np.exp(-(ang / 0.11) ** 2) * b
    return np.where(present, v, 0.0) * lisse(5, 22, el_deg)


def decor(az, el):
    """Couleur (RGB 0..1) du décor pour el >= 0 : ciel, étoiles, lune, nuages, trois crêtes, brume."""
    eld = np.degrees(el)
    dx, dy, dz = np.sin(az) * np.cos(el), np.sin(el), -np.cos(az) * np.cos(el)

    # ciel : crépuscule chaud côté soleil, violet profond de l'autre côté
    w = np.exp(-(ecart_az(az, AZ_SOLEIL) / np.radians(75)) ** 2)
    ciel = melange(degrade(CIEL_OPPOSE, eld), degrade(CIEL_SOLEIL, eld), w)
    # lueur du soleil couché, sous l'horizon
    sx, sy, sz = np.sin(AZ_SOLEIL) * np.cos(EL_SOLEIL), np.sin(EL_SOLEIL), -np.cos(AZ_SOLEIL) * np.cos(EL_SOLEIL)
    dist = np.degrees(np.arccos(np.clip(dx * sx + dy * sy + dz * sz, -1, 1)))
    lueur = 0.50 * np.exp(-(dist / 13) ** 2) + 0.38 * np.exp(-(dist / 4.2) ** 2)
    ciel = ciel + lueur[..., None] * hexa('#ffb56e')
    # étoiles, effacées par la lueur
    ciel = ciel + (etoiles(dx, dy, dz, eld) * (1 - np.clip(lueur * 2.2, 0, 1)))[..., None] * hexa('#dfe6ff') * 0.85
    # lune, à l'opposé du soleil
    lx, ly, lz = (np.sin(np.radians(-150)) * np.cos(np.radians(33)), np.sin(np.radians(33)), -np.cos(np.radians(-150)) * np.cos(np.radians(33)))
    dl = np.degrees(np.arccos(np.clip(dx * lx + dy * ly + dz * lz, -1, 1)))
    ciel = ciel + (0.10 * np.exp(-(dl / 7) ** 2))[..., None] * hexa('#b9c4ff')
    ciel = melange(ciel, hexa('#e9e4d4'), lisse(1.9, 1.5, dl) * 0.75)
    # nuages : bandes étirées en longueur, éclairées par en dessous du côté du soleil
    nuage = bruit2(az, eld / 4.2 + 3, 9, 12, 41) * 0.6 + bruit2(az, eld / 2.1 + 5, 20, 24, 59) * 0.4
    masque = lisse(0.52, 0.74, nuage) * lisse(2.5, 9, eld) * lisse(52, 24, eld) * 0.5
    chaud = np.clip(w * 1.2, 0, 1) * lisse(34, 3, eld)
    col_nuage = melange(np.broadcast_to(hexa('#201c42'), ciel.shape), np.broadcast_to(hexa('#d98262'), ciel.shape), chaud * 0.85)
    ciel = melange(ciel, col_nuage, masque)

    # crêtes, de la plus lointaine à la plus proche
    couches = [
        # (base, amplitude, K, octaves, graine, brume 0..1, couleur au premier plan)
        (11.0, 8.0, 4, 5, 11, 0.68, '#232352'),
        (6.2, 4.6, 6, 5, 23, 0.48, '#171a40'),
        (3.0, 2.4, 9, 5, 37, 0.22, '#0e1233'),
    ]
    px = 90.0 / TAILLE  # largeur d'un pixel en degrés (au centre d'une face)
    col = ciel
    for i, (h0, amp, K, octv, graine, brume, c) in enumerate(couches):
        haut = h0 + amp * np.clip((fbm1(az, K, octv, graine) - 0.5) * 3.4, -1, 1)
        if i == 1:
            az_c = np.radians(-38)
            haut_c = h0 + amp * np.clip((fbm1(np.array(az_c), K, octv, graine) - 0.5) * 3.4, -1, 1) + 0.25
            profil = castel(np.degrees(az), -38)
            haut = np.maximum(haut, np.where(profil > 0, haut_c + profil, 0))
        couv = np.clip((haut - eld) / px + 0.5, 0, 1)
        brume_loc = brume + (1 - brume) * 0.5 * np.exp(-eld / 2.8)  # vallées noyées
        haze = ciel * 1.04 + 0.012
        pierre = melange(np.broadcast_to(hexa(c), ciel.shape), haze, np.clip(brume_loc, 0, 1))
        # contre-jour doré sur le haut des crêtes, côté soleil
        pierre = pierre + (w * lisse(haut - 1.6, haut, eld) * (0.18 if i < 2 else 0.1))[..., None] * hexa('#ff9a5c')
        col = melange(col, pierre, couv)
    # brume basse sur l'eau, plus chaude du côté du soleil
    mist = np.exp(-(eld / 1.4) ** 2) * (0.10 + 0.20 * w)
    col = col + mist[..., None] * hexa('#f3a371')
    return col


def scene(az, el):
    """Panorama complet : décor au-dessus de l'horizon, son reflet dans le lac en dessous, lisière de forêt devant."""
    eld = np.degrees(el)
    bas = eld < 0
    ond = np.radians(0.11) * np.sin(np.abs(eld) * 38 + az * 55) * bas
    ref = decor(az + ond, np.abs(el))
    # eau : reflet sombre, plus net près de l'horizon
    prof = np.clip(np.abs(eld) / 24, 0, 1)
    eau = melange(np.broadcast_to(hexa('#080d26'), ref.shape), ref * 0.80, 0.78 - 0.5 * prof)
    eau = eau * (1 + 0.05 * np.sin(np.abs(eld) * 95 + bruit1(az, 60, 77) * 9))[..., None]
    col = np.where(bas[..., None], eau, ref)
    # lisière de sapins au premier plan
    nd = 150
    t = (np.degrees(az) % 360) / 360 * nd
    i = np.floor(t).astype(np.int64)
    f = t - np.floor(t)
    r = ((i * 2654435761) & 0xFFFF) / 65535.0
    sapin = (0.3 + 0.7 * r ** 2) * 6.0 * (1 - np.abs(2 * f - 1)) ** 1.25
    t2 = ((np.degrees(az) + 1.1) % 360) / 360 * (nd * 1.7)
    i2 = np.floor(t2).astype(np.int64)
    f2 = t2 - np.floor(t2)
    r2 = ((i2 * 40503 + 977) & 0xFFFF) / 65535.0
    sapin2 = (0.2 + 0.5 * r2) * 4.0 * (1 - np.abs(2 * f2 - 1)) ** 1.25
    haut_f = -19.0 + 3.2 * (2 * fbm1(az, 7, 4, 91) - 1) + np.maximum(sapin, sapin2)
    px = 90.0 / TAILLE
    couv = np.clip((haut_f - eld) / px + 0.5, 0, 1)
    sombre = melange(np.broadcast_to(hexa('#03050d'), col.shape), np.broadcast_to(hexa('#0a1022'), col.shape), lisse(-19, -8, eld))
    col = melange(col, sombre, couv)
    return col


TAILLE = 1024


def directions(face, n):
    u = (np.arange(n) + 0.5) / n
    uu, vv = np.meshgrid(u, u)
    if face == 0:
        x, y, z = 2 * uu - 1, 1 - 2 * vv, -np.ones_like(uu)
    elif face == 1:
        x, y, z = np.ones_like(uu), 1 - 2 * vv, -1 + 2 * uu
    elif face == 2:
        x, y, z = 1 - 2 * uu, 1 - 2 * vv, np.ones_like(uu)
    elif face == 3:
        x, y, z = -np.ones_like(uu), 1 - 2 * vv, 1 - 2 * uu
    elif face == 4:
        x, y, z = 2 * uu - 1, np.ones_like(uu), 1 - 2 * vv
    else:
        x, y, z = 2 * uu - 1, -np.ones_like(uu), -1 + 2 * vv
    return x, y, z


def vers_png(col, graine):
    r = np.random.default_rng(graine)
    bruit = (r.random(col.shape[:2] + (1,)) + r.random(col.shape[:2] + (1,)) - 1.0) / 255.0  # tramage triangulaire d'un niveau
    out = np.clip(col * 0.94 + bruit, 0, 1)
    return Image.fromarray((out * 255 + 0.5).astype(np.uint8), 'RGB')


def main():
    global TAILLE
    ap = argparse.ArgumentParser()
    ap.add_argument('--taille', type=int, default=1024, help="côté d'une face, en pixels")
    ap.add_argument('--apercu', help='écrit aussi une vue équirectangulaire 2048x1024 à ce chemin')
    ap.add_argument('--sortie', action='append', help="dossier de sortie (répétable) ; par défaut les deux dossiers du repo")
    a = ap.parse_args()
    TAILLE = a.taille
    sorties = a.sortie or SORTIES
    for f in range(6):
        x, y, z = directions(f, TAILLE)
        az = np.arctan2(x, -z)
        el = np.arctan2(y, np.hypot(x, z))
        img = vers_png(scene(az, el), f)
        for d in sorties:
            os.makedirs(d, exist_ok=True)
            p = os.path.join(d, f'panorama_{f}.png')
            img.save(p, optimize=True, compress_level=9)
        print('face', f, os.path.getsize(os.path.join(sorties[0], f'panorama_{f}.png')) // 1024, 'Ko')
    if a.apercu:
        W, H = 2048, 1024
        az = ((np.arange(W) + 0.5) / W * TAU - np.pi)[None, :] * np.ones((H, 1))
        el = (np.pi / 2 - (np.arange(H) + 0.5) / H * np.pi)[:, None] * np.ones((1, W))
        vers_png(scene(az, el), 99).save(a.apercu)


if __name__ == '__main__':
    main()
