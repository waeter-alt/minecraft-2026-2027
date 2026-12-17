"""Contrôles automatiques du monde fini (hors jeu) et rendus PNG.

  python verifier.py --cite <copie de Cite_ref> --sortie <monde fini> [--travail <dossier _travail de cite_monde>]

Lit params.json et dessin.npz écrits par cite_monde.py dans le dossier de travail (par défaut <sortie>_travail).
Contrôles : cité identique bloc à bloc (au-dessus du plancher), block entities et entités en même nombre, eau sans air
en face ni dessous, eau qui coule, pentes du raccord (histogramme, pires), troncs et feuilles flottants, blocs de
gravité suspendus, continuité des biomes. Rendus : ciel ombré (entier + 4 zooms), hauteurs, 8 coupes, vues obliques.
Écrit <travail>/verification.json et les PNG dans <travail>/verif/.
"""
from __future__ import annotations

import argparse
import json
import math
import os
import sys
import time
from collections import Counter

import numpy as np
from PIL import Image, ImageDraw

ICI = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, ICI)

import arbres  # noqa: E402
import rendu  # noqa: E402
from blocs import H, MIN_Y, Biomes, Classes, Monde, Registre, decode_chunk, est_full  # noqa: E402
from scan import scanner  # noqa: E402

COULE_DANS = ('short_grass', 'tall_grass', 'fern', 'flower', 'tulip', 'poppy', 'dandelion', 'sapling', 'torch',
              'snow', 'bush', 'rose', 'orchid', 'allium', 'bluet', 'daisy', 'cornflower', 'lilac', 'peony', 'petals',
              'mushroom', 'sugar_cane', 'carpet')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--cite', required=True); ap.add_argument('--sortie', required=True)
    ap.add_argument('--travail', default=None)
    ap.add_argument('--rapide', action='store_true', help='sans rendus')
    ap.add_argument('--brut', default=None, help='monde neuf : mêmes contrôles d\'arbres pour comparaison')
    a = ap.parse_args()
    trav = a.travail or a.sortie + '_travail'
    P = json.load(open(os.path.join(trav, 'params.json')))
    Dz = np.load(os.path.join(trav, 'dessin.npz'))
    x0, x1, z0, z1 = (int(v) for v in Dz['box'])
    m, modif, Wd = Dz['masque'], Dz['modif'], Dz['W']
    dx, dy, dz = P['dx'], P['dy'], P['dz']
    L = P['niveau_eau']
    P_t = P['plancher_src'] + dy
    gen = modif & ~m
    reg, bio = Registre(), Biomes()
    cl = Classes(reg)
    res = {}
    t0 = time.time()
    out = Monde(a.sortie, cache=4); src = Monde(a.cite, cache=4)
    Dd, Ww = z1 - z0 + 1, x1 - x0 + 1

    # ---------------------------------------------------------- passe 1 : chunk par chunk
    diff_cite = 0; diff_ex = Counter(); be_src = be_out = 0
    eau_air_lat = []; eau_air_dessous = []; eau_coule = []; grav = Counter(); grav_ex = []
    hauteur = np.full((Dd, Ww), -999, np.int32)
    restes = Counter(); restes_ex = []; grav_tous = []
    nonsol = None
    for cx in range(x0 >> 4, (x1 >> 4) + 1):
        for cz in range(z0 >> 4, (z1 >> 4) + 1):
            bx, bz = cx * 16, cz * 16
            jz0, jx0 = bz - z0, bx - x0
            if jz0 < 0 or jx0 < 0 or jz0 + 16 > Dd or jx0 + 16 > Ww:
                continue
            sl = (slice(jz0, jz0 + 16), slice(jx0, jx0 + 16))
            zone = modif[sl]
            if not zone.any():
                continue
            c = out.chunk(cx, cz)
            B, _ = decode_chunk(c, reg, bio)
            mm = m[sl]
            if mm.any():
                sc = src.chunk(cx - dx // 16, cz - dz // 16)
                S, _ = decode_chunk(sc, reg, bio)
                zs, xs = np.nonzero(mm)
                a0 = P_t - MIN_Y
                d = B[a0:, zs, xs] != S[a0 - dy:H - dy, zs, xs]
                n = int(d.sum()); diff_cite += n
                if n:
                    yy, kk = np.nonzero(d)
                    for y_, k_ in list(zip(yy, kk))[:5]:
                        diff_ex[(int(xs[k_] + bx), int(y_ + P_t), int(zs[k_] + bz),
                                 reg.cles[B[a0 + y_, zs[k_], xs[k_]]], reg.cles[S[a0 - dy + y_, zs[k_], xs[k_]]])] += 1
                for be in sc.get('block_entities', []):
                    x, y, z = int(be['x']) + dx, int(be['y']) + dy, int(be['z']) + dz
                    if mm[z - bz, x - bx] and y >= P_t:
                        be_src += 1
                for be in c.get('block_entities', []):
                    x, y, z = int(be['x']), int(be['y']), int(be['z'])
                    if mm[z - bz, x - bx] and y >= P_t:
                        be_out += 1
            # eau : faces latérales et dessous (dans les colonnes modifiées et leurs voisines)
            eau = (B == reg.id('water', level='0'))
            fl = cl.fluide[B] & ~eau & np.isin(np.array(reg.noms)[B], ['minecraft:water'])
            vide = cl.air[B] | np.array([any(w in n for w in COULE_DANS) and n != 'minecraft:grass_block'
                                        for n in reg.noms])[B]
            zon = np.zeros((16, 16), bool); zon |= zone
            zon3 = np.broadcast_to(zon[None], B.shape)
            ys_ = np.arange(H)[:, None, None]
            surf = np.where(cl.terrain[B], ys_, -1).max(axis=0)
            haut = (ys_ >= surf[None] - 1) & (ys_ + MIN_Y >= L - 10)
            ey, ez, ex = np.nonzero(eau & zon3 & haut)
            if len(ey):
                below = vide[np.maximum(ey - 1, 0), ez, ex]
                for y_, z_, x_ in zip(ey[below], ez[below], ex[below]):
                    eau_air_dessous.append((int(x_ + bx), int(y_ + MIN_Y), int(z_ + bz)))
                for ox, oz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, nz = ex + ox, ez + oz
                    inn = (nx >= 0) & (nx < 16) & (nz >= 0) & (nz < 16)
                    v = np.zeros(len(ey), bool)
                    v[inn] = vide[ey[inn], nz[inn], nx[inn]]
                    for y_, z_, x_ in zip(ey[v], ez[v], ex[v]):
                        eau_air_lat.append((int(x_ + bx), int(y_ + MIN_Y), int(z_ + bz)))
            fy, fz_, fx = np.nonzero(fl & zon3 & haut)
            for y_, z_, x_ in list(zip(fy, fz_, fx))[:2000]:
                eau_coule.append((int(x_ + bx), int(y_ + MIN_Y), int(z_ + bz)))
            # gravité
            gv = cl.gravite[B]
            gy, gz, gx = np.nonzero(gv[1:] & vide[:-1] | gv[1:] & (cl.eau[B[:-1]] & ~cl.terrain[B[:-1]]))
            for y_, z_, x_ in zip(gy + 1, gz, gx):
                if not zon[z_, x_] or y_ < surf[z_, x_] - 12:
                    continue
                k = 'cite' if mm[z_, x_] else 'genere'
                grav[k] += 1
                grav_tous.append((k, int(x_ + bx), int(y_ + MIN_Y), int(z_ + bz)))
                if len(grav_ex) < 20:
                    grav_ex.append((k, int(x_ + bx), int(y_ + MIN_Y), int(z_ + bz), reg.noms[B[y_, z_, x_]]))
            # restes posés au-dessus du sol refait (ni arbre, ni plante basse, ni eau)
            gz_ = gen[sl]
            if gz_.any():
                reste = ~cl.air[B] & ~cl.tronc[B] & ~cl.feuille[B] & ~cl.eau[B] & ~cl.terrain[B] & ~cl.decor[B]
                ry, rz, rx = np.nonzero(reste & (ys_ > surf[None] + 1) & (gz_ & (Dz['passerelle'][sl] == 0) if 'passerelle' in Dz else gz_)[None])
                for y_, z_, x_ in zip(ry, rz, rx):
                    if reg.noms[B[y_, z_, x_]] in ('minecraft:sugar_cane', 'minecraft:lily_pad') \
                            or reg.prop(int(B[y_, z_, x_]), 'half') == 'upper':
                        continue
                    restes[reg.noms[B[y_, z_, x_]]] += 1
                    if len(restes_ex) < 15:
                        restes_ex.append((int(x_ + bx), int(y_ + MIN_Y), int(z_ + bz), reg.noms[B[y_, z_, x_]]))
            # hauteur du sol (terrain) pour les pentes
            ys = np.arange(H)[:, None, None]
            hh = np.where(cl.terrain[B] | (cl.tronc[B] & False), ys, -1).max(axis=0) + MIN_Y
            hauteur[sl] = hh
    # les tranches d'eau gelées hors colonnes modifiées (voisins) : on regarde la face qui donne sur une colonne modifiée
    res['cite_blocs_differents'] = diff_cite
    res['cite_exemples'] = [list(k) for k in list(diff_ex)[:10]]
    res['block_entities_cite_source'] = be_src
    res['block_entities_cite_posees'] = be_out
    res['eau_air_lateral'] = len(eau_air_lat)
    res['eau_air_dessous'] = len(eau_air_dessous)
    res['eau_exemples'] = (eau_air_lat[:10], eau_air_dessous[:10])
    res['eau_qui_coule'] = len(eau_coule)
    res['eau_qui_coule_ex'] = eau_coule[:10]
    res['gravite_suspendue'] = dict(grav)
    res['gravite_ex'] = grav_ex
    res['restes_sur_sol_refait'] = dict(restes.most_common(15)); res['restes_ex'] = restes_ex
    print(f'passe blocs : {time.time() - t0:.0f} s')

    # ---------------------------------------------------------- entités
    n_src = Counter(); n_out = Counter()
    for cx in range(x0 >> 4, (x1 >> 4) + 1):
        for cz in range(z0 >> 4, (z1 >> 4) + 1):
            bx, bz = cx * 16, cz * 16
            sl = (slice(bz - z0, bz - z0 + 16), slice(bx - x0, bx - x0 + 16))
            if bz - z0 < 0 or bx - x0 < 0 or bz - z0 + 16 > Dd or bx - x0 + 16 > Ww or not m[sl].any():
                continue
            se = src.chunk(cx - dx // 16, cz - dz // 16, 'entities')
            for e in (se.get('Entities', []) if se else []):
                if str(e['id']) in ('minecraft:item', 'minecraft:falling_block', 'minecraft:experience_orb'):
                    continue
                x, z = int(math.floor(e['Pos'][0])) + dx, int(math.floor(e['Pos'][2])) + dz
                if 0 <= z - z0 < Dd and 0 <= x - x0 < Ww and m[z - z0, x - x0]:
                    n_src[str(e['id'])] += 1
            oe = out.chunk(cx, cz, 'entities')
            for e in (oe.get('Entities', []) if oe else []):
                x, z = int(math.floor(e['Pos'][0])), int(math.floor(e['Pos'][2]))
                if m[z - z0, x - x0]:
                    n_out[str(e['id'])] += 1
    res['entites_source'] = sum(n_src.values()); res['entites_posees'] = sum(n_out.values())
    res['entites_ecarts'] = {k: (n_src[k], n_out[k]) for k in set(n_src) | set(n_out) if n_src[k] != n_out[k]}

    # ---------------------------------------------------------- pentes du raccord
    hz = hauteur
    sv = Dz['s']
    pent = []
    for ax in (0, 1):
        a_ = np.diff(hz, axis=ax)
        ok = np.diff(gen.astype(int), axis=ax) == 0
        both = (gen[1:, :] & gen[:-1, :]) if ax == 0 else (gen[:, 1:] & gen[:, :-1])
        noeau = (~Wd[1:, :] & ~Wd[:-1, :]) if ax == 0 else (~Wd[:, 1:] & ~Wd[:, :-1])
        lu = (hz[1:, :] > -999) & (hz[:-1, :] > -999) if ax == 0 else (hz[:, 1:] > -999) & (hz[:, :-1] > -999)
        sd = (sv[1:, :] < 0.85) & (sv[:-1, :] < 0.85) if ax == 0 else (sv[:, 1:] < 0.85) & (sv[:, :-1] < 0.85)
        sel = both & noeau & ok & lu & sd
        pent.append((np.abs(a_)[sel], np.argwhere(sel), ax, np.abs(a_)))
    allp = np.concatenate([p[0] for p in pent])
    res['pentes_histogramme'] = {int(k): int(v) for k, v in zip(*np.unique(allp, return_counts=True))}
    pires = []
    for p, idx, ax, full in pent:
        o = np.argsort(-p)[:15]
        for i in o:
            jz, jx = idx[i]
            pires.append((int(p[i]), int(jx + x0), int(jz + z0), 'z' if ax == 0 else 'x'))
    res['pentes_pires'] = sorted(pires, reverse=True)[:15]
    # pente moyenne sur 5 blocs (dénivelé / 5) : les marches isolées d'un bloc ne comptent pas
    p5 = []
    for ax in (0, 1):
        a_ = np.abs(np.roll(hz, -5, axis=ax) - hz) / 5.0
        sel = (gen & np.roll(gen, -5, axis=ax) & ~Wd & ~np.roll(Wd, -5, axis=ax) & (hz > -999)
               & (np.roll(hz, -5, axis=ax) > -999) & (sv < 0.85) & (np.roll(sv, -5, axis=ax) < 0.85))
        p5.append(a_[sel])
    p5 = np.concatenate(p5)
    # carte : pente sur 5 blocs (max des deux axes)
    pm = np.zeros(hz.shape)
    for ax in (0, 1):
        pm = np.maximum(pm, np.abs(np.roll(hz, -5, axis=ax) - hz) / 5.0)
    img = np.full(hz.shape + (3,), 235, np.uint8)
    img[gen] = (200, 230, 200)
    img[gen & (pm > 0.25)] = (150, 200, 120)
    img[gen & (pm > 0.4)] = (240, 190, 50)
    img[gen & (pm > 0.6)] = (220, 50, 40)
    img[m] = (70, 70, 70); img[Wd] = (40, 80, 200)
    img[sv >= 0.85] = (img[sv >= 0.85] * 0.8).astype(np.uint8)
    os.makedirs(os.path.join(trav, 'verif'), exist_ok=True)
    rendu.grille(Image.fromarray(img), x0, z0, couleur=(0, 0, 0)).save(os.path.join(trav, 'verif', 'pentes_5blocs.png'))
    res['pente_sur_5_blocs'] = dict(zone='raccord dessiné (s < 0,85), hors eau', max=float(p5.max()), p99=float(np.percentile(p5, 99)),
                                    au_dela_0_4=int((p5 > 0.4).sum()), total=int(len(p5)))

    # ---------------------------------------------------------- arbres flottants
    sc_out, _, _ = scanner(a.sortie, x0, x1, z0, z1, reg, bio, log=False)
    zone = plus_large(modif, 8)
    V, k, ty = arbres.extraire(a.sortie, (x0, x1, z0, z1), sc_out['sol'], reg, bio, lambda *x: None)
    fo = flottants(V, k, ty, zone, m, a.sortie, reg, bio)
    if a.brut:
        sc_b, _, _ = scanner(a.brut, x0, x1, z0, z1, reg, bio, log=False)
        Vb, kb, tyb = arbres.extraire(a.brut, (x0, x1, z0, z1), sc_b['sol'], reg, bio, lambda *x: None)
        rb = flottants(Vb, kb, tyb, zone, np.zeros_like(m), a.brut, reg, bio)
        res['reference_monde_neuf'] = {k: v for k, v in rb.items() if not k.endswith('_ex') and not k.startswith('_')}
        def hors_cite(keys):
            x_, z_, _ = V.xyz(keys)
            return keys[~m[z_ - V.z0, x_ - V.x0]]
        nf = hors_cite(np.setdiff1d(fo['_fl'], rb['_fl'])); nt = hors_cite(np.setdiff1d(fo['_tr'], rb['_tr']))
        res['feuilles_flottantes_nouvelles'] = int(len(nf))
        res['feuilles_flottantes_nouvelles_ex'] = [tuple(int(v) for v in np.array(V.xyz(q))[[0, 2, 1]]) for q in nf[:12]]
        res['troncs_sans_appui_nouveaux'] = int(len(nt))
        res['troncs_sans_appui_nouveaux_ex'] = [tuple(int(v) for v in np.array(V.xyz(q))[[0, 2, 1]]) for q in nt[:12]]
        # gravité et eau qui coule : déjà là dans le monde neuf ?
        lb = rendu.Lecteur(a.brut, reg, bio, cache=64)
        def deja(p):
            cb = lb.colonne(p[0], p[2]); co = lect_o.colonne(p[0], p[2])
            return cb[p[1] - MIN_Y] == co[p[1] - MIN_Y] and cb[p[1] - MIN_Y - 1] == co[p[1] - MIN_Y - 1]
        lect_o = rendu.Lecteur(a.sortie, reg, bio, cache=64)
        res['gravite_nouvelle'] = sum(1 for e in grav_tous if not deja(e[1:4]))
        nouv = [e for e in eau_coule if not m[e[2] - z0, e[0] - x0] and not deja(e)]
        res['eau_qui_coule_nouvelle'] = len(nouv); res['eau_qui_coule_nouvelle_ex'] = nouv[:10]
        res['eau_qui_coule_dans_cite'] = sum(1 for e in eau_coule if m[e[2] - z0, e[0] - x0])
    res.update({k: v for k, v in fo.items() if not k.startswith('_')})

    # ---------------------------------------------------------- biomes
    bm = sc_out['biome']
    noms = np.array(bio.noms)
    res['biomes_cite'] = {str(noms[i]): int(n) for i, n in zip(*np.unique(bm[m], return_counts=True))}
    res['biomes_raccord'] = {str(noms[i]): int(n) for i, n in zip(*np.unique(bm[gen], return_counts=True))}
    paires = Counter()
    for ax in (0, 1):
        a_, b_ = (bm[1:], bm[:-1]) if ax == 0 else (bm[:, 1:], bm[:, :-1])
        z_ = (modif[1:] | modif[:-1]) if ax == 0 else (modif[:, 1:] | modif[:, :-1])
        dd = (a_ != b_) & z_
        for u, v in zip(a_[dd], b_[dd]):
            paires[tuple(sorted((str(noms[u]), str(noms[v]))))] += 1
    res['biomes_frontieres'] = {' / '.join(k): v for k, v in paires.most_common(12)}
    print(f'contrôles : {time.time() - t0:.0f} s')
    json.dump(res, open(os.path.join(trav, 'verification.json'), 'w', encoding='utf-8'), indent=1, ensure_ascii=False,
              default=str)
    resume(res)
    if not a.rapide:
        rendus(a, P, sc_out, reg, bio, Dz, os.path.join(trav, 'verif'))
    print(f'fini en {time.time() - t0:.0f} s')


def plus_large(mk, r):
    from champs import plus_proche
    return plus_proche(mk)[0] <= r


def flottants(V, k, ty, zone, m, sortie, reg, bio):
    """Troncs sans appui et feuilles naturelles à plus de 6 d'un tronc, dans la zone."""
    cl = Classes(reg)
    logs = k[ty == 1]; leaves = k[ty == 2]
    # feuilles naturelles seulement (les persistantes de Duncan tiennent seules)
    x, z, y = V.xyz(leaves)
    lect = rendu.Lecteur(sortie, reg, bio, cache=256)
    nat = np.zeros(len(leaves), bool)
    inz = zone[z - V.z0, x - V.x0]
    for i in np.nonzero(inz)[0]:
        b = lect.chunk(int(x[i]) >> 4, int(z[i]) >> 4)
        st = b[int(y[i]) - MIN_Y, int(z[i]) & 15, int(x[i]) & 15]
        nat[i] = reg.prop(int(st), 'persistent') != 'true'
    attache = np.zeros(len(leaves), bool)
    front = logs
    for _ in range(6):
        nxt = []
        for q in arbres._voisins(front, V, arbres.OFF6):
            i, ok = arbres._cherche(leaves, q)
            ii = i[ok]; ii = ii[~attache[ii]]
            nxt.append(ii)
        ii = np.unique(np.concatenate(nxt)) if nxt else np.zeros(0, int)
        if len(ii) == 0:
            break
        attache[ii] = True; front = leaves[ii]
    fl = nat & ~attache & inz
    fx, fz, fy = x[fl], z[fl], y[fl]
    dans_cite = m[fz - V.z0, fx - V.x0]
    # troncs : composante sans aucun bloc posé sur du solide (terrain ou autre bloc non arbre)
    lx, lz, ly = V.xyz(logs)
    lab = np.arange(len(logs))
    nb = [arbres._cherche(logs, q) for q in arbres._voisins(logs, V, arbres.OFF26)]
    for _ in range(100):
        old = lab.copy()
        for i, ok in nb:
            lab = np.where(ok, np.minimum(lab, lab[i]), lab)
        lab = lab[lab]
        if np.array_equal(lab, old):
            break
    appui = np.zeros(len(logs), bool)
    linz = zone[lz - V.z0, lx - V.x0]
    for i in np.nonzero(linz)[0]:
        b = lect.chunk(int(lx[i]) >> 4, int(lz[i]) >> 4)
        st = b[int(ly[i]) - MIN_Y - 1, int(lz[i]) & 15, int(lx[i]) & 15]
        appui[i] = not (cl.air[st] or cl.feuille[st] or cl.eau[st] or cl.tronc[st])
        # appui latéral (troncs couchés, racines) : un voisin plein hors arbre suffit aussi
    ok_lab = np.unique(lab[appui])
    sans = linz & ~np.isin(lab, ok_lab)
    comp = np.unique(lab[sans])
    return dict(_fl=leaves[fl], _tr=logs[sans], feuilles_flottantes=int(fl.sum()), feuilles_flottantes_dans_cite=int(dans_cite.sum()),
                feuilles_flottantes_ex=[(int(a), int(b), int(c)) for a, b, c in zip(fx[~dans_cite][:10], fy[~dans_cite][:10], fz[~dans_cite][:10])],
                troncs_sans_appui=int(len(comp)),
                troncs_sans_appui_ex=[(int(lx[i]), int(ly[i]), int(lz[i])) for i in np.nonzero(sans)[0][:10]])


def resume(res):
    print('--- contrôles')
    for k in ('cite_blocs_differents', 'block_entities_cite_source', 'block_entities_cite_posees', 'entites_source',
              'entites_posees', 'eau_air_lateral', 'eau_air_dessous', 'eau_qui_coule', 'gravite_suspendue',
              'pentes_histogramme', 'pente_sur_5_blocs', 'feuilles_flottantes', 'feuilles_flottantes_dans_cite',
              'troncs_sans_appui', 'reference_monde_neuf', 'feuilles_flottantes_nouvelles', 'troncs_sans_appui_nouveaux', 'gravite_nouvelle', 'eau_qui_coule_nouvelle', 'eau_qui_coule_dans_cite', 'restes_sur_sol_refait', 'biomes_cite', 'biomes_frontieres'):
        print(f'{k}: {res.get(k)}')
    if res.get('entites_ecarts'):
        print('entites_ecarts', res['entites_ecarts'])
    print('pentes_pires', res['pentes_pires'][:8])
    print('eau_exemples', res['eau_exemples'])
    print('gravite_ex', res['gravite_ex'][:6])
    print('feuilles nouvelles', res.get('feuilles_flottantes_nouvelles_ex'), 'troncs nouveaux', res.get('troncs_sans_appui_nouveaux_ex'))
    print('eau_qui_coule_nouvelle_ex', res.get('eau_qui_coule_nouvelle_ex'))


def rendus(a, P, sc, reg, bio, Dz, d):
    os.makedirs(d, exist_ok=True)
    x0, x1, z0, z1 = (int(v) for v in Dz['box'])
    pal = rendu.Palette(reg)
    ciel = rendu.ciel(sc['dessus_id'], sc['dessus'], pal, sc['present'])
    rendu.grille(ciel.copy(), x0, z0).save(os.path.join(d, 'ciel.png'))
    rendu.hauteurs(sc['sol'], sc['present'], 2).save(os.path.join(d, 'hauteurs.png'))
    fx, fz = P['fx'] + P['dx'], P['fz'] + P['dz']
    # zooms x2 sur les quatre côtés
    for nom, (cx_, cz_) in dict(nord=(fx, fz - 330), sud=(fx, fz + 300), ouest=(fx - 260, fz + 20),
                                est=(fx + 260, fz + 20), sud_ouest=(fx - 170, fz + 220), sud_est=(fx + 170, fz + 220)).items():
        r = 150
        c = ciel.crop((cx_ - x0 - r, cz_ - z0 - r, cx_ - x0 + r, cz_ - z0 + r)).resize((600, 600), Image.NEAREST)
        c.save(os.path.join(d, f'zoom_{nom}.png'))
    # coupes : 8 rayons depuis la fontaine, du dedans des murs jusqu'au terrain naturel
    lect = rendu.Lecteur(a.sortie, reg, bio, cache=128)
    m = Dz['masque']
    for ang in range(0, 360, 45):
        th = math.radians(ang)
        r_m = 0
        for r in range(0, 700):
            x, z = int(round(fx + r * math.cos(th))), int(round(fz + r * math.sin(th)))
            if 0 <= z - z0 < m.shape[0] and 0 <= x - x0 < m.shape[1] and m[z - z0, x - x0]:
                r_m = r
        a_ = (int(fx + (r_m - 60) * math.cos(th)), int(fz + (r_m - 60) * math.sin(th)))
        b_ = (int(fx + (r_m + 300) * math.cos(th)), int(fz + (r_m + 300) * math.sin(th)))
        im = rendu.coupe(lect, pal, a_, b_, P['niveau_eau'] - 25, P['niveau_eau'] + 70, f'coupe {ang}°',
                         marques=[(60, (255, 0, 255))])
        im.save(os.path.join(d, f'coupe_{ang:03d}.png'))
    oblique(sc, pal, Dz, P, d)


def oblique(sc, pal, Dz, P, d):
    """Vues obliques (2,5D) depuis les quatre points cardinaux : chaque colonne est un trait vertical."""
    x0, x1, z0, z1 = (int(v) for v in Dz['box'])
    col = pal.table()[sc['dessus_id']].astype(float)
    hy = sc['dessus'].astype(float)
    pr = sc['present'] & (hy > -60)
    hy = np.where(pr, hy, np.median(hy[pr]))
    col = np.where(pr[..., None], col, (190, 215, 240))
    gy = np.zeros_like(hy); gy[1:, 1:] = hy[1:, 1:] - hy[:-1, :-1]
    col = np.clip(col * np.clip(1 + 0.08 * gy, 0.6, 1.35)[..., None], 0, 255)
    for nom, rot in (('depuis_sud', 0), ('depuis_ouest', 1), ('depuis_nord', 2), ('depuis_est', 3)):
        c = np.rot90(col, rot); h = np.rot90(hy, rot)
        # rot 0 : regard vers le nord, la ligne du bas (z max) est devant
        D, Wd = h.shape
        k = 0.6; hk = 1.4
        Himg = int(D * k + (h.max() - h.min()) * hk) + 20
        img = np.zeros((Himg, Wd, 3), np.uint8); img[:] = (190, 215, 240)
        top = np.full(Wd, Himg, int)
        base = h.min()
        for r in range(D - 1, -1, -1):
            sy = (r * k + (h.max() - h[r]) * hk).astype(int) + 10
            for xx in range(Wd):
                y0 = sy[xx]
                if y0 < top[xx]:
                    img[y0:top[xx], xx] = c[r, xx]
                    top[xx] = y0
        Image.fromarray(img).save(os.path.join(d, f'oblique_{nom}.png'))


if __name__ == '__main__':
    main()
