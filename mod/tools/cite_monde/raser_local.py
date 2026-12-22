"""Rase une structure du monde neuf (camp barbare…) DIRECTEMENT dans un monde fini, sans rien régénérer autour.

  python raser_local.py raser  --monde <dossier> --camp x0:x1:z0:z1 [--camp …] [--masque <sortie.irmq>]
  python raser_local.py verif  --monde <dossier> --centre 56:1968 --rayon 700 [--id minecolonies:barbarian_camp]
  python raser_local.py rendu  --monde <dossier> --camp x0:x1:z0:z1 --png <fichier>

Le monde de référence (cité retouchée par Duncan, verrou cite_verrouillee.txt) ne se régénère jamais : seule la boîte
du camp (son BB + MARGE) est réécrite. Le sol y est refait depuis un anneau autour (hauteur pondérée par la distance,
même dessus et mêmes couches que l'anneau), tout ce qui est au-dessus est retiré (sauf les feuilles naturelles des arbres
voisins), les blocs-entités et entités de la boîte aussi, le départ de structure et ses références partout. Les chunks
réécrits perdent leur lumière et leurs Heightmaps (le jeu les recalcule). Le masque IRMQ sert ensuite au scénario
cite-monde-vegetation (tools/monde_playtest.sh) pour reposer herbes, fleurs et arbres du biome.
"""
from __future__ import annotations

import argparse
import os
import struct
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from anvil_io import Byte, List, LongArray  # noqa: E402
from blocs import MIN_Y, Biomes, Classes, Monde, Registre, decode_chunk, encode_sections, est_full  # noqa: E402
from scan import scanner  # noqa: E402

MARGE = 4          # boîte réécrite = BB + MARGE
ANNEAU = (7, 14)   # anneau d'où vient le sol : entre BB + 7 et BB + 14
SOUS_BB = 4        # sous le plancher du BB, on ne bouche plus rien (grottes naturelles)


def boite(s):
    x0, x1, z0, z1 = (int(v) for v in s.split(':'))
    return x0, x1, z0, z1


def raser(monde_dir, camps, masque_path):
    reg, bio = Registre(), Biomes()
    cl = Classes(reg)
    monde = Monde(monde_dir, ecriture=True, cache=16)
    zones = []
    for (bx0, bx1, bz0, bz1) in camps:
        # départ de structure : celui dont un enfant chevauche la boîte
        ymin, ymax, retire = structures(monde, bx0, bx1, bz0, bz1)
        x0, x1, z0, z1 = bx0 - ANNEAU[1], bx1 + ANNEAU[1], bz0 - ANNEAU[1], bz1 + ANNEAU[1]
        sc, _, _ = scanner(monde_dir, x0, x1, z0, z1, reg, bio, log=False)
        X, Z = np.meshgrid(np.arange(x0, x1 + 1), np.arange(z0, z1 + 1))
        dbox = np.maximum(np.maximum(bx0 - X, X - bx1), np.maximum(bz0 - Z, Z - bz1))  # >0 hors BB (Chebyshev)
        # l'eau naturelle (un lac au bord du camp) n'est ni touchée ni prise pour du sol
        eau = sc['eau'] > sc['sol']
        zone = (dbox <= MARGE) & ~(eau & (dbox > 0))
        anneau = (dbox >= ANNEAU[0]) & (dbox <= ANNEAU[1]) & sc['present'] & ~eau
        if anneau.sum() < 100:
            raise SystemExit(f'camp {bx0}:{bx1}:{bz0}:{bz1} : anneau de sol trop petit ({int(anneau.sum())} colonnes)')
        # hauteur : moyenne pondérée (1/d²) des colonnes de l'anneau
        az, ax = np.nonzero(anneau)
        hs = sc['sol'][az, ax].astype(float)
        zz, xx = np.nonzero(zone)
        d2 = (zz[:, None] - az[None]) ** 2 + (xx[:, None] - ax[None]) ** 2
        w = 1.0 / np.maximum(d2, 1) ** 1.5
        Hn = (w * hs[None]).sum(1) / w.sum(1)
        # raccord : sur les 3 dernières colonnes de la boîte, la hauteur rejoint celle des voisines juste dehors
        bord = (dbox >= MARGE + 1) & (dbox <= MARGE + 2) & sc['present'] & ~eau
        bz_, bx_ = np.nonzero(bord)
        hb = sc['sol'][bz_, bx_].astype(float)
        d2b = (zz[:, None] - bz_[None]) ** 2 + (xx[:, None] - bx_[None]) ** 2
        wb = 1.0 / np.maximum(d2b, 1) ** 3
        Ob = (wb * hb[None]).sum(1) / wb.sum(1)
        t = np.clip((dbox[zz, xx] - (MARGE - 3)) / 3.0, 0, 1)
        Hn = np.round(Hn + (Ob - Hn) * t).astype(int)
        Hz = np.full(zone.shape, -999, int); Hz[zz, xx] = Hn
        # couches : dessus et 3 sous-couches les plus fréquents de l'anneau, puis pierre
        prof = sc['profil'][:, az, ax]
        couches = [int(np.bincount(prof[k]).argmax()) for k in range(4)]
        pierre = reg.id('minecraft:stone')
        air = reg.id('minecraft:air')
        print(f'camp {bx0}:{bx1}:{bz0}:{bz1} : structure {retire}, Y {ymin}..{ymax}, sol anneau {int(hs.min())}..{int(hs.max())} '
              f'(moy {hs.mean():.1f}), couches {[reg.noms[c] for c in couches]}, {len(zz)} colonnes')
        haut = max(ymax + 4, int(sc['dessus'][zone].max()) + 1)
        n_be = n_bloc = 0
        for cx in range((bx0 - MARGE) >> 4, ((bx1 + MARGE) >> 4) + 1):
            for cz in range((bz0 - MARGE) >> 4, ((bz1 + MARGE) >> 4) + 1):
                c = monde.chunk(cx, cz)
                if not est_full(c):
                    continue
                B, Bi = decode_chunk(c, reg, bio)
                avant = B.copy()
                for lz in range(16):
                    for lx in range(16):
                        x, z = cx * 16 + lx, cz * 16 + lz
                        jz, jx = z - z0, x - x0
                        if not (0 <= jz < zone.shape[0] and 0 <= jx < zone.shape[1]) or not zone[jz, jx]:
                            continue
                        h = Hz[jz, jx]
                        col = B[:, lz, lx]
                        # au-dessus du sol : vide, sauf les feuilles naturelles des arbres voisins
                        for y in range(h + 1, haut + 1):
                            i = y - MIN_Y
                            if not cl.feuille_nat[col[i]]:
                                col[i] = air
                        for k, b in enumerate(couches):
                            col[h - k - MIN_Y] = b
                        # sous les couches : ce qui n'est pas du terrain (bois, laine, coffres…) devient pierre
                        for y in range(max(ymin - SOUS_BB, h - 40), h - 3):
                            i = y - MIN_Y
                            b = col[i]
                            if not (cl.terrain[b] or cl.eau[b] or cl.fluide[b] or (cl.air[b] and y < ymin)):
                                col[i] = pierre
                ch = int((avant != B).sum())
                if ch == 0:
                    continue
                n_bloc += ch
                c['sections'] = encode_sections(B, np.where(Bi < 0, 0, Bi).astype(np.int16), reg, bio)
                garde = List(elem=10)
                for be in c.get('block_entities', []):
                    x, y, z = int(be['x']), int(be['y']), int(be['z'])
                    # seulement ceux dont le bloc a changé (une mine ou des ruines dessous gardent les leurs)
                    if x >> 4 == cx and z >> 4 == cz and avant[y - MIN_Y, z & 15, x & 15] != B[y - MIN_Y, z & 15, x & 15]:
                        n_be += 1
                        continue
                    garde.append(be)
                c['block_entities'] = garde
                c.pop('Heightmaps', None)
                c['isLightOn'] = Byte(0)
                if 'PostProcessing' in c:
                    c['PostProcessing'] = List([List(elem=2) for _ in c['PostProcessing']], elem=9)
                monde.poser(cx, cz, c)
        n_ent = entites(monde, zone, x0, z0, bx0, bx1, bz0, bz1, ymin - SOUS_BB)
        print(f'  {n_bloc} blocs changés, {n_be} blocs-entités et {n_ent} entités retirés')
        zones.append((x0, z0, zone))
    monde.save()
    if masque_path:
        ecrire_masque(masque_path, zones)


def structures(monde, bx0, bx1, bz0, bz1):
    """Retire les départs de structure qui chevauchent la boîte, et leurs références. -> (ymin, ymax, noms)."""
    retirees = {}
    ymin, ymax = 10_000, -10_000
    for cx in range((bx0 >> 4) - 8, (bx1 >> 4) + 9):
        for cz in range((bz0 >> 4) - 8, (bz1 >> 4) + 9):
            c = monde.chunk(cx, cz)
            if c is None:
                continue
            st = c.get('structures', {}).get('starts', {})
            for nom, s in list(st.items()):
                if str(s.get('id', '')) == 'INVALID' or not nom.endswith('barbarian_camp'):
                    continue
                bbs = [ch['BB'] for ch in s.get('Children', []) if 'BB' in ch]
                if not any(b[0] <= bx1 and b[3] >= bx0 and b[2] <= bz1 and b[5] >= bz0 for b in bbs):
                    continue
                ymin = min([ymin] + [b[1] for b in bbs]); ymax = max([ymax] + [b[4] for b in bbs])
                retirees[(nom, cx, cz)] = (min(b[0] for b in bbs) >> 4, max(b[3] for b in bbs) >> 4,
                                           min(b[2] for b in bbs) >> 4, max(b[5] for b in bbs) >> 4)
                del st[nom]
                c.pop('Heightmaps', None)
                monde.poser(cx, cz, c)
    if not retirees:
        raise SystemExit(f'aucun camp barbare dans {bx0}:{bx1}:{bz0}:{bz1}')
    n_ref = 0
    for (nom, scx, scz), (a, b, c0, c1) in retirees.items():
        cible = (scx & 0xFFFFFFFF) | ((scz & 0xFFFFFFFF) << 32)
        for cx in range(a - 1, b + 2):
            for cz in range(c0 - 1, c1 + 2):
                c = monde.chunk(cx, cz)
                if c is None:
                    continue
                refs = c.get('structures', {}).get('References', {})
                if nom in refs:
                    v = [r for r in refs[nom] if (int(r) & 0xFFFFFFFFFFFFFFFF) != cible]
                    if len(v) != len(refs[nom]):
                        n_ref += len(refs[nom]) - len(v)
                        if v:
                            refs[nom] = LongArray(v)
                        else:
                            del refs[nom]
                        monde.poser(cx, cz, c)
    return ymin, ymax, f'{sorted({k[0] for k in retirees})} ({len(retirees)} départ(s), {n_ref} référence(s))'


def entites(monde, zone, x0, z0, bx0, bx1, bz0, bz1, plancher):
    n = 0
    for cx in range((bx0 - MARGE) >> 4, ((bx1 + MARGE) >> 4) + 1):
        for cz in range((bz0 - MARGE) >> 4, ((bz1 + MARGE) >> 4) + 1):
            e = monde.chunk(cx, cz, 'entities')
            if e is None:
                continue
            garde = List(elem=10)
            for ent in e.get('Entities', []):
                p = ent['Pos']
                jz, jx = int(np.floor(p[2])) - z0, int(np.floor(p[0])) - x0
                if 0 <= jz < zone.shape[0] and 0 <= jx < zone.shape[1] and zone[jz, jx] and p[1] >= plancher:
                    n += 1
                    continue
                garde.append(ent)
            if len(garde) != len(e.get('Entities', [])):
                e['Entities'] = garde
                monde.poser(cx, cz, e, 'entities')
    return n


def ecrire_masque(path, zones):
    gx0 = min(x0 for x0, _, _ in zones); gz0 = min(z0 for _, z0, _ in zones)
    gx1 = max(x0 + z.shape[1] - 1 for x0, _, z in zones); gz1 = max(z0 + z.shape[0] - 1 for _, z0, z in zones)
    m = np.zeros((gz1 - gz0 + 1, gx1 - gx0 + 1), np.uint8)
    for x0, z0, z in zones:
        m[z0 - gz0:z0 - gz0 + z.shape[0], x0 - gx0:x0 - gx0 + z.shape[1]] |= z.astype(np.uint8)
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    with open(path, 'wb') as f:
        f.write(b'IRMQ' + struct.pack('>iiii', gx0, gz0, m.shape[1], m.shape[0]) + m.tobytes())
    print(f'masque {path} : x0={gx0} z0={gz0} {m.shape[1]}x{m.shape[0]}, {int(m.sum())} colonnes')


def verif(monde_dir, centre, rayon, ident):
    """Départs de structure `ident` dont le centre est à moins de `rayon` blocs de `centre`. Sortie 1 s'il en reste."""
    from anvil_io import Region, region_files
    cx0, cz0 = centre
    trouves = []
    for f in region_files(monde_dir):
        rx, rz = Region.coords(f)
        if rx * 512 > cx0 + rayon or rx * 512 + 511 < cx0 - rayon or rz * 512 > cz0 + rayon or rz * 512 + 511 < cz0 - rayon:
            continue
        r = Region(f)
        for lx, lz in r.indices():
            c = r.get(lx, lz)
            for nom, s in c.get('structures', {}).get('starts', {}).items():
                if str(s.get('id', '')) != ident:
                    continue
                bbs = [ch['BB'] for ch in s.get('Children', []) if 'BB' in ch]
                mx = (min(b[0] for b in bbs) + max(b[3] for b in bbs)) / 2
                mz = (min(b[2] for b in bbs) + max(b[5] for b in bbs)) / 2
                d = ((mx - cx0) ** 2 + (mz - cz0) ** 2) ** 0.5
                if d <= rayon:
                    trouves.append((round(mx), round(mz), round(d)))
    print(f'{ident} à moins de {rayon} blocs de {centre} : {trouves if trouves else "aucun"}')
    return 1 if trouves else 0


def rendu(monde_dir, camp, png):
    import rendu as R
    from PIL import Image
    bx0, bx1, bz0, bz1 = camp
    x0, x1, z0, z1 = bx0 - 32, bx1 + 32, bz0 - 32, bz1 + 32
    sc, reg, _ = scanner(monde_dir, x0, x1, z0, z1, log=False)
    im = R.ciel(sc['dessus_id'], sc['dessus'], R.Palette(reg), sc['present'])
    im.resize((im.width * 6, im.height * 6), Image.NEAREST).save(png)
    print(f'rendu {png}')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('action', choices=['raser', 'verif', 'rendu'])
    ap.add_argument('--monde', required=True)
    ap.add_argument('--camp', action='append', default=[], type=boite)
    ap.add_argument('--masque')
    ap.add_argument('--png')
    ap.add_argument('--centre', default='56:1968')
    ap.add_argument('--rayon', type=int, default=700)
    ap.add_argument('--id', default='minecolonies:barbarian_camp')
    a = ap.parse_args()
    if not os.path.isfile(os.path.join(a.monde, 'level.dat')):
        raise SystemExit(f'pas un monde : {a.monde}')
    if a.action == 'raser':
        raser(a.monde, a.camp, a.masque)
    elif a.action == 'verif':
        cx, cz = (int(v) for v in a.centre.split(':'))
        sys.exit(verif(a.monde, (cx, cz), a.rayon, a.id))
    else:
        rendu(a.monde, a.camp[0], a.png)


if __name__ == '__main__':
    main()
