"""Conception 2D (colonne par colonne) du monde fini, en coordonnées du monde cible :
masque de la cité (étendu aux arbres de Duncan qui le traversent), tracé des douves (ligne médiane + rayon),
hauteur du sol de chaque colonne générée, eau, matériaux, chemin du sud, roseaux et nénuphars.

Tout est déterministe (graine fixe). Les tableaux rendus sont indexés [z - z0, x - x0] de la boîte de travail.
"""
from __future__ import annotations

import json
import math
import os

import numpy as np

from champs import fermeture, bruit_multi, bruit_1d, composantes, flou, plus_proche
from geom import inside_poly, segdist

ICI = os.path.dirname(os.path.abspath(__file__))
PLAN = os.path.join(ICI, '..', '..', 'src', 'main', 'resources', 'interregne', 'cite_imperiale', 'plan.json')


def smooth(t):
    t = np.clip(t, 0, 1)
    return t * t * (3 - 2 * t)


class Grille:
    def __init__(self, x0, x1, z0, z1):
        self.x0, self.x1, self.z0, self.z1 = x0, x1, z0, z1
        self.W, self.D = x1 - x0 + 1, z1 - z0 + 1
        self.X, self.Z = np.meshgrid(np.arange(x0, x1 + 1), np.arange(z0, z1 + 1))

    def vers(self, src_arr, src_box, dx, dz, defaut):
        """Rééchantillonne un tableau de scan source (boîte source) sur la grille cible (décalage dx, dz)."""
        sx0, sx1, sz0, sz1 = (int(v) for v in src_box)
        out = np.full((self.D, self.W) + src_arr.shape[:-2] if src_arr.ndim == 3 else (self.D, self.W), defaut,
                      dtype=src_arr.dtype)
        if src_arr.ndim == 3:
            out = np.full((src_arr.shape[0], self.D, self.W), defaut, dtype=src_arr.dtype)
        ax0, ax1 = max(self.x0, sx0 + dx), min(self.x1, sx1 + dx)
        az0, az1 = max(self.z0, sz0 + dz), min(self.z1, sz1 + dz)
        if ax0 > ax1 or az0 > az1:
            return out
        dst = (slice(az0 - self.z0, az1 - self.z0 + 1), slice(ax0 - self.x0, ax1 - self.x0 + 1))
        srs = (slice(az0 - dz - sz0, az1 - dz - sz0 + 1), slice(ax0 - dx - sx0, ax1 - dx - sx0 + 1))
        if src_arr.ndim == 3:
            out[(slice(None),) + dst] = src_arr[(slice(None),) + srs]
        else:
            out[dst] = src_arr[srs]
        return out


def masque_plan(plan, X, Z, FX, FZ, R, eau_src, sol_src):
    """Masque de découpe en coordonnées SOURCE (X, Z = grilles source) : hexagone + anneau R, tours, barbacane, pont,
    tronçon de fleuve entre les tours sud (rive sud + 8). Même règle que masque_cite.py de l'exploration."""
    hexa = np.array([[FX + p[0], FZ + p[1]] for p in plan['enceinte']['hexagone']], float)
    dist = np.min([segdist(X + .5, Z + .5, hexa[i], hexa[(i + 1) % 6]) for i in range(6)], axis=0)
    m = inside_poly(hexa, X + .5, Z + .5) | (dist <= R)
    for t in plan['enceinte']['tours']:
        m |= np.hypot(X + .5 - FX - t['c'][0], Z + .5 - FZ - t['c'][1]) <= t['r'] + R
    m |= (np.abs(X - FX) <= 26) & (Z >= FZ + 130) & (Z <= FZ + 250)
    m |= (np.abs(X - FX) <= 14) & (Z >= FZ + 246) & (Z <= FZ + 338)
    river = (eau_src > sol_src) & (eau_src > -60) & (Z > FZ + 60)
    southmost = np.where(river, Z, -10 ** 6).max(axis=0)
    sx = (X >= FX - 140) & (X <= FX + 140)
    m |= sx & (Z > FZ + 60) & (Z <= southmost[None, :] + 8) & (southmost[None, :] > -10 ** 6)
    return m


def bezier(p0, p1, p2, p3, n):
    t = np.linspace(0, 1, n)[:, None]
    return ((1 - t) ** 3) * p0 + 3 * ((1 - t) ** 2) * t * p1 + 3 * (1 - t) * t * t * p2 + t ** 3 * p3


def concevoir(P, src, sreg, brut, breg, log=print):
    """P : paramètres (dict). src / brut : scans (scan.py) de la cité source et du monde neuf (boîte de travail)."""
    plan = json.load(open(PLAN, encoding='utf-8'))
    dx, dy, dz = P['dx'], P['dy'], P['dz']
    FX, FZ = P['fx'], P['fz']
    FXt, FZt = FX + dx, FZ + dz
    L = P['niveau_eau']
    g = Grille(*(int(v) for v in brut['box']))
    X, Z = g.X, g.Z
    rs = P['graine']
    out = {}

    # ------------------------------------------------ données source sur la grille cible
    s_sol = g.vers(src['sol'], src['box'], dx, dz, -999).astype(np.int32)
    s_eau = g.vers(src['eau'], src['box'], dx, dz, -999).astype(np.int32)
    s_pres = g.vers(src['present'], src['box'], dx, dz, False)
    s_veg = g.vers(src['vegetal'], src['box'], dx, dz, False)
    Xs, Zs = X - dx, Z - dz
    m0 = masque_plan(plan, Xs, Zs, FX, FZ, P['anneau'], s_eau, s_sol) & s_pres

    # ------------------------------------------------ extension : arbres de Duncan qui traversent le bord du masque
    d_m0, _, _ = plus_proche(m0)
    bande = (d_m0 <= 14) & s_pres
    bord_in = m0 & ~(np.roll(m0, 1, 0) & np.roll(m0, -1, 0) & np.roll(m0, 1, 1) & np.roll(m0, -1, 1))
    proche_bord = plus_proche(bord_in)[0] <= 14
    veg = s_veg & (bande | (m0 & proche_bord))
    lab = composantes(veg)
    touche = np.unique(lab[veg & m0 & proche_bord]); touche = touche[touche > 0]
    ext = np.isin(lab, touche) & ~m0 & bande
    ext = plus_proche(ext)[0] <= 1.5
    m = (m0 | ext) & s_pres
    # bouche les petits creux du bord (fermeture de rayon 3)
    m = ~(plus_proche(~(plus_proche(m)[0] <= 3))[0] <= 3) | m
    m &= s_pres
    log(f'masque : {m0.sum()} colonnes du plan + {int((m & ~m0).sum())} pour les arbres et creux du bord')
    out['masque'] = m

    # ------------------------------------------------ bord du masque : hauteur, eau, partie sud
    eau_m = m & (s_eau > s_sol) & (s_eau > -60)
    sol_t = np.where(eau_m, L, s_sol + dy)                      # hauteur du « sol » copié (eau = niveau)
    lit_t = s_sol + dy                                          # lit (eau) ou sol
    bord = m & ~(np.roll(m, 1, 0) & np.roll(m, -1, 0) & np.roll(m, 1, 1) & np.roll(m, -1, 1))
    tours = [(FXt + t['c'][0], FZt + t['c'][1], t['r'] + P['anneau']) for t in plan['enceinte']['tours']]
    pres_tour = np.zeros_like(m)
    for tx, tz, r in tours:
        pres_tour |= np.hypot(X - tx, Z - tz) <= r + 2
    sud = m & (Z > FZt + 125) & ~pres_tour
    d_m, iz_m, ix_m = plus_proche(bord)
    dehors = ~m & brut['present']
    E_brut = sol_t[iz_m, ix_m].astype(float)
    E = flou(E_brut, 4)
    d_sud, iz_s, ix_s = plus_proche(bord & sud)
    E_sud = flou(sol_t[iz_s, ix_s].astype(float), 4)
    out['d_m'] = d_m

    # ------------------------------------------------ douves : ligne médiane
    douves = P['douves']
    N = brut['sol'].astype(float)
    n_eau = (brut['eau'] > brut['sol']) & brut['present']
    centre = []
    if douves:
        nth = 1440
        th = np.arange(nth) * 2 * np.pi / nth
        bmin, bmax = P['berge_int']
        n1 = bruit_1d(nth, [1 / 3, 1 / 5, 1 / 9, 1 / 17], rs + 1)
        n2 = bruit_1d(nth, [1 / 4, 1 / 7, 1 / 13, 1 / 23], rs + 2)
        n3 = bruit_1d(nth, [1 / 5, 1 / 11, 1 / 19], rs + 3)
        rr = np.arange(0, 900, 0.5)
        Rm = np.zeros(nth); Esm = np.zeros(nth); sud_hit = np.zeros(nth, bool); ok = np.zeros(nth, bool)
        for i, a in enumerate(th):
            px = FXt + rr * math.cos(a); pz = FZt + rr * math.sin(a)
            jx = np.round(px).astype(int) - g.x0; jz = np.round(pz).astype(int) - g.z0
            v = (jx >= 0) & (jx < g.W) & (jz >= 0) & (jz < g.D)
            inm = np.zeros(len(rr), bool); inm[v] = m[jz[v], jx[v]]
            if not inm.any():
                continue
            k = np.nonzero(inm)[0].max(); Rm[i] = rr[k]; ok[i] = True
            Esm[i] = E[jz[k], jx[k]]; sud_hit[i] = sud[jz[k], jx[k]]
        # E lissé le long du pourtour
        Ec = np.convolve(np.concatenate([Esm[-40:], Esm, Esm[:40]]), np.ones(41) / 41, 'same')[40:-40]
        larg = P['largeur_douve']
        w = (larg[0] + larg[1]) / 2 + (larg[1] - larg[0]) / 2 * n2
        b = np.clip(P['k_berge'] * (Ec - L), bmin, bmax) * (1 + 0.22 * n1) + 2
        n4 = bruit_1d(nth, [1 / 6, 1 / 10, 1 / 15], rs + 4)
        c = b + w / 2 + P['meandre'] * (n4 + 1) / 2
        rho = np.zeros(nth)
        for i, a in enumerate(th):
            if not ok[i]:
                continue
            r = np.arange(Rm[i], Rm[i] + 400, 0.5)
            px = FXt + r * math.cos(a); pz = FZt + r * math.sin(a)
            jx = np.clip(np.round(px).astype(int) - g.x0, 0, g.W - 1); jz = np.clip(np.round(pz).astype(int) - g.z0, 0, g.D - 1)
            dd = d_m[jz, jx]
            k = np.nonzero(dd >= c[i])[0]
            rho[i] = r[k[0]] if len(k) else r[-1]
        # lissage circulaire du rayon (évite les angles aux coins rentrants)
        rho_s = np.convolve(np.concatenate([rho[-30:], rho, rho[:30]]), np.ones(21) / 21, 'same')[30:-30]
        # secteur sud : rayons qui tombent sur le fleuve / la barbacane
        deg = np.degrees(th)
        # bornes de la boucle : premier angle « non sud » de part et d'autre du sud (90°)
        i90 = int(round(90 / 360 * nth))
        iw = i90
        while sud_hit[iw % nth] or not ok[iw % nth]:
            iw += 1
        ie = i90
        while sud_hit[ie % nth] or not ok[ie % nth]:
            ie -= 1
        marge = int(P['raccord_taper_deg'] / 360 * nth)
        i_deb, i_fin = iw + marge, ie + nth - marge            # boucle de l'ouest (i_deb) par le nord jusqu'à l'est
        loop_i = np.arange(i_deb, i_fin + 1) % nth
        loop = np.stack([FXt + rho_s[loop_i] * np.cos(th[loop_i]), FZt + rho_s[loop_i] * np.sin(th[loop_i])], 1)
        loop_r = w[loop_i] / 2
        loop_p = (P['prof_douve'][0] + P['prof_douve'][1]) / 2 + (P['prof_douve'][1] - P['prof_douve'][0]) / 2 * n3[loop_i]
        log(f'douves : boucle de {deg[iw % nth]:.0f}° à {deg[ie % nth]:.0f}° (par le nord), berge intérieure '
            f'{b[loop_i].min():.0f}..{b[loop_i].max():.0f}, largeur {2 * loop_r.min():.0f}..{2 * loop_r.max():.0f}')
        # raccords en entonnoir vers les deux tranches du fleuve copié
        fl = np.array([[FXt + p[0], FZt + p[1]] for p in plan['fleuve']['points']], float)
        tranches = []
        for cote in (-1, 1):
            xc = FXt + cote * 140
            col = (np.abs(X - xc) <= 0) & eau_m & (Z > FZt + 60)
            zs = Z[col]
            z_n, z_s = zs.min(), zs.max()
            # axe du fleuve à cette abscisse et sa direction (vers l'extérieur de la cité)
            j = np.searchsorted(fl[:, 0], xc)
            a_, b_ = fl[j - 1], fl[j]
            dirv = (b_ - a_) / np.linalg.norm(b_ - a_)
            if cote < 0:
                dirv = -dirv
            # deux berges explicites : nord (côté cité) et sud, de la tranche jusqu'aux bords de la boucle
            if cote < 0:
                lp = loop[0]; t3 = loop[0] - loop[min(8, len(loop) - 1)]; r_end = loop_r[0]; pr_end = loop_p[0]
            else:
                lp = loop[-1]; t3 = loop[-1] - loop[-1 - min(8, len(loop) - 1)]; r_end = loop_r[-1]; pr_end = loop_p[-1]
            t3 = t3 / np.linalg.norm(t3)
            nrm = (lp - np.array([FXt, FZt])); nrm /= np.linalg.norm(nrm)
            pn = np.array([xc + cote * 6.0, z_n - 2.0]); ps = np.array([xc + cote * 6.0, z_s + 2.0])
            li = lp - nrm * r_end; lo = lp + nrm * r_end
            dist = np.linalg.norm(lp - (pn + ps) / 2)
            n = int(dist * 2.2) + 20
            bi = bezier(pn, pn + dirv * dist * 0.35, li + t3 * dist * 0.45, li, n)
            bo = bezier(ps, ps + dirv * dist * 0.55, lo + t3 * dist * 0.55, lo, n)
            pts = (bi + bo) / 2
            rad = np.linalg.norm(bo - bi, axis=1) / 2 + 0.7
            tt = np.linspace(0, 1, n)
            prof = pr_end + (7 - pr_end) * (1 - smooth(tt * 1.3))
            tranches.append((pts, rad, prof))
            log(f'tranche du fleuve x={xc} : eau z {z_n}..{z_s}, entonnoir de {dist:.0f} blocs')
        centre_pts = np.concatenate([tranches[0][0][::-1], loop, tranches[1][0]])
        centre_r = np.concatenate([tranches[0][1][::-1], loop_r, tranches[1][1]])
        centre_p = np.concatenate([tranches[0][2][::-1], loop_p, tranches[1][2]])
        centre = (centre_pts, centre_r, centre_p)
    else:
        log('sans douves : les tranches du fleuve se ferment en berges')

    # ------------------------------------------------ eau des douves : union de disques
    val = np.full((g.D, g.W), np.inf)
    kmin = np.full((g.D, g.W), -1, np.int32)
    dc = np.full((g.D, g.W), np.inf)
    if douves:
        pts, rad, prof = centre
        for k, ((px, pz), r) in enumerate(zip(pts, rad)):
            R = int(r + 3)
            ix0, ix1 = int(px) - R - g.x0, int(px) + R + 1 - g.x0
            iz0, iz1 = int(pz) - R - g.z0, int(pz) + R + 1 - g.z0
            ix0, iz0 = max(ix0, 0), max(iz0, 0); ix1, iz1 = min(ix1, g.W), min(iz1, g.D)
            if ix0 >= ix1 or iz0 >= iz1:
                continue
            dd = np.hypot(X[iz0:iz1, ix0:ix1] + .5 - px, Z[iz0:iz1, ix0:ix1] + .5 - pz)
            v = dd - r
            sub = val[iz0:iz1, ix0:ix1]
            mm = v < sub
            sub[mm] = v[mm]; kmin[iz0:iz1, ix0:ix1][mm] = k; dc[iz0:iz1, ix0:ix1][mm] = (dd / r)[mm]
    W = (val < 0) & dehors
    # berge intérieure minimale selon la hauteur du bord (sauf face au fleuve copié, où l'eau doit toucher)
    b_req = np.clip(P['k_berge'] * (E - L), P['berge_int'][0], P['berge_int'][1]) * 0.75
    b_req = np.where(eau_m[iz_m, ix_m], 0, b_req)
    W &= d_m >= b_req
    if douves:
        # jonctions fleuve / douves : fermeture morphologique de l'eau (pas d'encoche anguleuse)
        U = W | eau_m
        Uc = plus_proche(~(plus_proche(U)[0] <= P['rayon_jonction']))[0] > P['rayon_jonction']
        ajout = Uc & ~U & dehors
        W |= ajout
        log(f'jonctions arrondies : {int(ajout.sum())} colonnes d eau ajoutées')
    out['centre'] = centre

    # ------------------------------------------------ hauteurs
    # terrain naturel : eau naturelle -> niveau de l'eau (on ne creuse jamais un lit à sec)
    Nn = np.where(n_eau, brut['eau'], brut['sol']).astype(float)
    dW, _, _ = plus_proche(W | eau_m) if (W | eau_m).any() else (np.full(W.shape, np.inf), None, None)
    # structures du monde neuf à raser (ex. camp barbare trop proche) : terrain refait depuis le pourtour
    rase = np.zeros_like(W)
    for (rx0, rx1, rz0, rz1) in P.get('raser', []):
        rase |= (X >= rx0 - 8) & (X <= rx1 + 8) & (Z >= rz0 - 8) & (Z <= rz1 + 8)
    rase &= dehors
    if rase.any():
        _, iz_r, ix_r = plus_proche(~rase & brut['present'])
        Nn = np.where(rase, flou(np.where(rase, Nn[iz_r, ix_r], Nn), 4.0), Nn)
        log(f'zones rasées : {len(P["raser"])} ({int(rase.sum())} colonnes)')
    # ravins près des douves et du chemin sud : rebouchés (fermeture des hauteurs), plus loin ils restent
    Nc = fermeture(Nn, P['ravin_r'])
    ravin = (Nc - Nn > 3) & (dW <= P['ravin_dist']) & ~n_eau & dehors
    if ravin.any():
        Nn = np.where(ravin, flou(np.where(ravin, Nc, Nn), 2.0), Nn)
        log(f'ravins rebouchés près des douves : {int(ravin.sum())} colonnes')
    # intérieur : entre le masque et l'eau des douves
    if douves:
        d_k = np.full(W.shape, np.inf)
        dmc = np.array([d_m[int(np.clip(round(pz) - g.z0, 0, g.D - 1)), int(np.clip(round(px) - g.x0, 0, g.W - 1))]
                        for px, pz in centre[0]])
        d_k = np.where(kmin >= 0, dmc[np.maximum(kmin, 0)], np.inf)
        inner = dehors & ~W & (d_m < d_k) & (kmin >= 0) & (val < 80)
    else:
        inner = np.zeros_like(W)
    gi = smooth(d_m / np.maximum(d_m + dW, 1e-6))              # 0 au masque, 1 à l'eau
    u = 1 - gi
    prof_berge = 0.55 * u + 0.45 * smooth(u)
    H_in = L + np.maximum(E - L, 0) * prof_berge + 0.4
    # extérieur
    n_warp = bruit_multi(W.shape, [110, 45, 18], rs + 10, (g.z0, g.x0))
    n_h = bruit_multi(W.shape, [55, 22, 9], rs + 11, (g.z0, g.x0))
    n_r1 = bruit_multi(W.shape, [70, 30], rs + 12, (g.z0, g.x0))
    hb = (L + 0.5 + P['berge_ext_haut'] * smooth(dW / P['berge_ext_larg'])
          + P['ondulation'] * (n_r1 + 0.6) * smooth((dW - P['berge_ext_larg']) / 25))
    w1 = 1 / (dW + 2) ** 2
    w2 = 1 / (d_sud + 2) ** 2
    if douves:
        B = (w1 * hb + w2 * E_sud) / (w1 + w2)
        delta = np.minimum(dW, d_sud)
    else:
        # sans douves : le raccord part du pied du talus tout autour (berge naturelle là où l'eau du fleuve s'arrête)
        B = np.where(eau_m[iz_m, ix_m], L + 0.5 + P['berge_ext_haut'] * smooth(d_m / P['berge_ext_larg']), E)
        delta = d_m
    Ns = flou(Nn, 24)
    Lr = np.clip(P['k_raccord'] * np.abs(Ns - flou(B, 24)) + 50, P['raccord'][0], P['raccord'][1])
    a0 = P['berge_ext_larg'] * 0.6
    s = smooth((delta - a0 + 16 * n_warp) / Lr)
    s = np.where(delta < a0, 0, s)
    H_out = (1 - s) * B + s * Nn + 1.3 * n_h * 4 * s * (1 - s)
    # ------------------------------------------------ eau naturelle : petits plans d'eau coupés, gros gardés
    garde_eau = n_eau & (s >= 0.97) & dehors
    lab = composantes(n_eau & dehors, connex8=False)
    zone = dehors & (s < 0.97)
    coupe = np.zeros_like(W)
    if lab.max():
        ids, cnt = np.unique(lab[lab > 0], return_counts=True)
        dans = np.bincount(lab[zone & (lab > 0)], minlength=lab.max() + 1)
        bordure = np.zeros(lab.max() + 1, bool)
        for e in (lab[0], lab[-1], lab[:, 0], lab[:, -1]):
            bordure[e] = True
        for i, n in zip(ids, cnt):
            if dans[i] == 0 or bordure[i]:
                continue
            if n < P['petit_lac'] or dans[i] > 0.5 * n:
                coupe |= lab == i
    garde_eau &= ~coupe
    # plans d'eau coupés : le terrain naturel y est reconstruit depuis leurs rives (pas de cuvette ni de plat)
    if coupe.any():
        terre = brut['present'] & ~n_eau
        d_t, iz_t, ix_t = plus_proche(terre)
        rive_h = flou(brut['sol'][iz_t, ix_t].astype(float), 8)
        Nn = np.where(coupe, rive_h + 2.0 * n_r1 * smooth(d_t / 14), Nn)
        H_out = (1 - s) * B + s * Nn + 1.3 * n_h * 4 * s * (1 - s)
    Hf = np.where(inner, H_in, H_out)
    # lissage d'ensemble (masque et eau comme valeurs fixes)
    fixe = m | W
    ref = np.where(m, sol_t, np.where(W, L, Hf))
    for _ in range(2):
        Hs = flou(np.where(fixe, ref, Hf), 2.0)
        Hf = np.where(fixe, ref, np.where(s > 0.97, Hf, Hs))
    G = np.round(Hf).astype(np.int32)
    # au bord de l'eau : jamais sous le niveau (pas d'eau qui coule)
    eau_tout = W | eau_m
    voisin_eau = np.zeros_like(W)
    for sh in ((1, 0), (-1, 0), (1, 1), (-1, 1)):
        voisin_eau |= np.roll(eau_tout, sh[0], sh[1])
    voisin_eau &= dehors & ~W
    G = np.where(voisin_eau, np.maximum(G, L), G)
    out['s'] = s; out['inner'] = inner

    # ------------------------------------------------ lit des douves
    lit = np.full(W.shape, -999, np.int32)
    if douves:
        prof = centre[2][np.maximum(kmin, 0)]
        dpt = 1 + (prof - 1) * np.clip(1 - dc ** 2, 0, 1) ** 0.75
        lit_d = L - dpt
        # raccord au lit copié près des tranches
        d_em, iz_e, ix_e = plus_proche(eau_m & bord) if (eau_m & bord).any() else (np.full(W.shape, np.inf), None, None)
        if iz_e is not None:
            lit_c = lit_t[iz_e, ix_e].astype(float)
            f = smooth(d_em / 14)
            lit_d = (1 - f) * lit_c + f * lit_d
        lit = np.where(W, np.minimum(np.round(lit_d), L - 1), -999).astype(np.int32)
        # pas de marche sous l'eau : on adoucit un peu
        for _ in range(2):
            lm = flou(np.where(W, lit, L - 1).astype(float), 1.2)
            lit = np.where(W, np.minimum(np.round(lm), L - 1), -999).astype(np.int32)
    out['W'] = W; out['lit'] = lit; out['G'] = np.where(W, lit, G)

    out['eau_nat_gardee'] = garde_eau
    # une colonne refaite qui touche de l'eau naturelle gardée ne descend pas sous cette eau
    lw = np.where(garde_eau, brut['eau'], -999)
    lim = np.full(W.shape, -999)
    for sh in ((1, 0), (-1, 0), (1, 1), (-1, 1)):
        lim = np.maximum(lim, np.roll(lw, sh[0], sh[1]))
    G2 = out['G']
    G2 = np.where(dehors & ~W & ~garde_eau & (lim > -999), np.maximum(G2, lim), G2)
    out['G'] = G2

    # ------------------------------------------------ colonnes modifiées
    Gb = brut['sol'].astype(np.int32)
    G2 = np.where(garde_eau, Gb, G2)
    out['G'] = G2
    modif = dehors & ~garde_eau & (W | (G2 != Gb) | n_eau | inner)
    modif |= dehors & (s < 0.5)
    modif |= rase
    out['modif'] = modif | m
    log(f'colonnes modifiées hors masque : {int(modif.sum())}, eau des douves : {int(W.sum())}')

    # ------------------------------------------------ chemin du sud
    chemin = np.zeros(W.shape, np.int8)   # 0 rien, 1 dirt_path, 2 gravel, 3 coarse_dirt
    if P['chemin']:
        n_c = bruit_multi(W.shape, [7, 3], rs + 20, (g.z0, g.x0))
        z_start = FZt + 338
        long_ = P['chemin_long']
        zz = np.arange(z_start - 2, z_start + long_)
        off = 7 * np.sin((zz - z_start) / 37.0 + 0.6) + 4 * np.sin((zz - z_start) / 13.0)
        off *= smooth((zz - z_start) / 30)
        for z_, o in zip(zz, off):
            t = (z_ - z_start) / long_
            if not (g.z0 <= z_ < g.z1):
                continue
            larg = 5 if t < 0.45 else 3
            larg = larg + (0.9 if t < 0.45 else 0.6) * math.sin(z_ * 1.7)
            xc = FXt + o
            for x_ in range(int(xc - larg / 2 - 2), int(xc + larg / 2 + 3)):
                jz, jx = z_ - g.z0, x_ - g.x0
                if not (0 <= jx < g.W) or m[jz, jx] or W[jz, jx]:
                    continue
                e = abs(x_ + .5 - xc) - larg / 2 + 0.8 * n_c[jz, jx]
                fade = smooth((t - 0.7) / 0.3)
                if e < 0 and n_c[jz, jx] * 0.5 + 0.5 > fade * 1.05:
                    r_ = ((jx * 73856093) ^ (jz * 19349663) ^ rs) % 1000 / 1000.0
                    # terre battue ; bord grignoté de terre grossière, quelques graviers épars (pas de plaques)
                    chemin[jz, jx] = 3 if (e > -0.9 and r_ < 0.55) else (2 if r_ < 0.06 else 1)
        out['modif'] |= chemin > 0
    out['chemin'] = chemin

    # ------------------------------------------------ passerelles des portes ouest et est (proposition, interrupteur)
    passerelle = np.zeros(W.shape, np.int8)    # 1 tablier, 2 bordure, 3 tablier sur pile
    if P['passerelles'] and douves:
        n_p = bruit_multi(W.shape, [9, 4], rs + 40, (g.z0, g.x0))
        for cote in (-1, 1):
            porte = np.array([FXt + cote * 189.24, FZt - 55.0])
            dirv = np.array([cote * (487.4 - 189.24), -5.0]); dirv /= np.linalg.norm(dirv)
            perp = np.array([-dirv[1], dirv[0]])
            vu_eau = False; fin = None; t_ = 0.0; k_pile = 0
            while t_ < 700:
                p = porte + t_ * dirv
                jz, jx = int(round(p[1])) - g.z0, int(round(p[0])) - g.x0
                if not (0 <= jz < g.D and 0 <= jx < g.W):
                    break
                dans_eau = W[jz, jx]
                if dans_eau:
                    vu_eau = True
                if vu_eau and not dans_eau and fin is None:
                    fin = t_
                if fin is not None and t_ > fin + 45:
                    break
                for o in np.arange(-3.0, 3.01, 0.5):
                    q = p + o * perp
                    iz, ix = int(round(q[1])) - g.z0, int(round(q[0])) - g.x0
                    if not (0 <= iz < g.D and 0 <= ix < g.W) or m[iz, ix]:
                        continue
                    if W[iz, ix]:
                        if abs(o) <= 2.5:
                            passerelle[iz, ix] = max(passerelle[iz, ix], 2 if abs(o) > 1.5 else 1)
                            if k_pile % 12 == 0 and abs(o) <= 2.5:
                                passerelle[iz, ix] = 3 if abs(o) <= 1.5 else 2
                    elif abs(o) <= 1.3 + 1.1 * n_p[iz, ix]:
                        fade = 0 if fin is None else smooth((t_ - fin - 20) / 25)
                        if n_p[iz, ix] * 0.5 + 0.5 > fade:
                            r_ = ((ix * 73856093) ^ (iz * 19349663) ^ rs) % 1000 / 1000.0
                            bord = abs(o) > 0.6 + 0.9 * n_p[iz, ix]
                            chemin[iz, ix] = 3 if (bord and r_ < 0.6) else (2 if r_ < 0.05 else 1)
                t_ += 0.5; k_pile += 1
            log(f'passerelle {"ouest" if cote < 0 else "est"} : {"posée" if vu_eau else "pas d eau sur l axe"}')
        out['modif'] |= chemin > 0
    out['passerelle'] = passerelle

    # ------------------------------------------------ roseaux, nénuphars, sable de berge
    n_s = bruit_multi(W.shape, [14, 5], rs + 30, (g.z0, g.x0))
    n_r = bruit_multi(W.shape, [9, 3], rs + 31, (g.z0, g.x0))
    rng = np.random.default_rng(rs + 32)
    alea = rng.random(W.shape)
    rive = voisin_eau & (G2 == L) & (chemin == 0)
    # près du fleuve copié, la plage de Duncan continue puis s'amincit et se défait en taches sur ~70 blocs
    d_fl = plus_proche(eau_m)[0] if eau_m.any() else np.full(W.shape, np.inf)
    t_fl = smooth(d_fl / 70.0)
    larg_s = (1 - t_fl) * (3.0 + 1.0 * n_s) + t_fl * (2.0 + 3.0 * n_s)
    seuil_s = (1 - t_fl) * -1.0 + t_fl * 0.2
    out['sable'] = dehors & ~W & (dW <= larg_s) & (n_s > seuil_s) & (G2 <= L + 1)
    roseau = rive & ~out['sable'] & (n_r > 0.25) & (alea < 0.55)
    roseau |= rive & out['sable'] & (n_r > 0.45) & (alea < 0.3)
    out['roseau_h'] = np.where(roseau, 1 + (rng.random(W.shape) * 3).astype(int), 0)
    nen = W & (G2 <= L - 2) & (n_r < -0.35) & (alea < 0.10)
    if douves:
        nen &= dc < 0.85
    out['nenuphar'] = nen & (passerelle == 0)
    out['lit_mat'] = np.where(n_s > 0.25, 2, np.where(n_s < -0.3, 3, 1))   # 1 sable, 2 gravier, 3 argile

    # ------------------------------------------------ clairières (laissées hors de la revégétalisation)
    n_c = bruit_multi(W.shape, [70, 28, 9], rs + 50, (g.z0, g.x0))
    cl_ = (n_c > P['clairiere_seuil'])
    ch = out['chemin'] > 0
    if ch.any():
        d_ch = plus_proche(ch)[0]
        d_pont = np.hypot(X - FXt, Z - (FZt + 338))          # bout du pont de pierre
        cl_ |= (d_ch <= 5 + 6 * (n_c + 1)) & (d_pont <= 90 + 20 * n_c)
    out['clairiere'] = cl_ & out['modif'] & ~m & ~W & ~ch & ~out['sable']
    log(f'clairières : {int(out["clairiere"].sum())} colonnes '
        f'({100 * out["clairiere"].sum() / max(1, (out["modif"] & ~m & ~W).sum()):.0f} % du terrain refait)')
    out['grille'] = g
    out['E'] = E; out['dW'] = dW
    return out
