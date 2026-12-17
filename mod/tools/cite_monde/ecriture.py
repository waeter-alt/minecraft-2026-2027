"""Écriture du monde fini à partir du dessin : copie du monde neuf, puis chunk par chunk (blocs, biomes, block
entities, ticks, lumière, heightmaps, POI), structures, entités, data/*.dat de la cité, verrou et level.dat."""
from __future__ import annotations

import json
import math
import os
import re
import shutil
import struct
import time

import numpy as np

import arbres
from anvil_io import (Byte, ByteArray, Compound, Double, Float, Int, IntArray, List, LongArray, String, read_dat,
                      write_dat)
from blocs import H, MIN_Y, Classes, Monde, decode_chunk, encode_sections, est_full
from champs import plus_proche

BON_DESSUS = {'minecraft:grass_block', 'minecraft:podzol', 'minecraft:mycelium', 'minecraft:dirt', 'minecraft:coarse_dirt',
              'minecraft:rooted_dirt', 'minecraft:sand', 'minecraft:red_sand', 'minecraft:moss_block', 'minecraft:snow_block',
              'minecraft:mud'}
HERBEUX = {'minecraft:grass_block', 'minecraft:podzol', 'minecraft:mycelium', 'minecraft:moss_block'}
SANS_ENTITE = {'minecraft:item', 'minecraft:falling_block', 'minecraft:experience_orb'}
BIOMES_EAU = ('river', 'ocean', 'beach')
SANS_COLLISION = ('short_grass', 'tall_grass', 'fern', 'flower', 'tulip', 'poppy', 'dandelion', 'sapling', 'torch',
                  'button', 'pressure_plate', 'rail', 'sign', 'banner', 'vine', 'lily', 'lantern', 'bush', 'rose',
                  'orchid', 'allium', 'bluet', 'daisy', 'cornflower', 'lilac', 'peony', 'petals', 'mushroom', 'candle',
                  'campfire', 'fire', 'cobweb', 'snow')


def _log(*a):
    print(*a, flush=True)


# ------------------------------------------------------------------ profils de sol

def profils(D, br, reg):
    """Profil (8 blocs du dessus vers le bas) de chaque colonne refaite : celui de la colonne du monde neuf si sa
    surface est une terre herbeuse, sinon le profil herbeux le plus courant de son biome (jamais un bout de plage
    ou de lit de lac étiré sur la terre ferme)."""
    cl = Classes(reg)
    prof = br['profil'].copy()
    noms = np.array(reg.noms)
    herbe = np.isin(noms[prof[0]], list(HERBEUX)) & ~(br['eau'] > br['sol']) & br['present']
    defaut = {}
    tout = prof[:, herbe]
    def plus_courant(cols):
        if cols.shape[1] == 0:
            return None
        u, c = np.unique(cols.T, axis=0, return_counts=True)
        return u[c.argmax()]
    glob = plus_courant(tout[:, ::7])
    if glob is None:
        glob = np.array([reg.id('grass_block', snowy='false')] + [reg.id('dirt')] * 3 + [reg.id('stone')] * 4)
    bio = br['biome']
    for b_ in np.unique(bio):
        sel = herbe & (bio == b_)
        p = plus_courant(prof[:, sel][:, ::3]) if sel.sum() > 30 else None
        defaut[int(b_)] = glob if p is None else p
    out = np.where(herbe[None], prof, 0)
    for b_, p in defaut.items():
        sel = ~herbe & (bio == b_)
        out[:, sel] = p[:, None]
    prof = out
    dirt, stone = reg.id('dirt'), reg.id('stone')
    table = np.arange(len(reg.cles), dtype=np.int32)
    for i, k in enumerate(list(reg.cles)):
        if 'snowy=true' in k:
            table[i] = reg.id(reg.noms[i], snowy='false')
    prof = table[prof]
    solide = cl.terrain[prof]
    for k in range(prof.shape[0]):
        prof[k] = np.where(solide[k], prof[k], dirt if k < 4 else stone)
    return prof


# ------------------------------------------------------------------ décalages NBT

POS_INCONNUES = re.compile(r'(^|_)(position|home|anchor|tile|leash|target|sleeping|bound|patrol|hive|flower|wander)', re.I)


def decale_entite(e, dx, dy, dz, inconnues):
    p = e.get('Pos')
    if p is not None:
        e['Pos'] = List([Double(float(p[0]) + dx), Double(float(p[1]) + dy), Double(float(p[2]) + dz)], elem=6)
    b = e.get('NeoForgeData', {}).get('interregne_cite_base') if isinstance(e.get('NeoForgeData'), dict) else None
    for base in (e.get('interregne_cite_base'), b):
        if isinstance(base, dict):
            for k, d in (('x', dx), ('y', dy), ('z', dz)):
                if k in base:
                    base[k] = type(base[k])(base[k] + d)
    for k in ('Home', 'home_pos', 'hive_pos', 'flower_pos', 'wander_target', 'PatrolTarget', 'sleeping_pos'):
        v = e.get(k)
        if isinstance(v, IntArray) and len(v) == 3:
            e[k] = IntArray([v[0] + dx, v[1] + dy, v[2] + dz])
    for a, b, c in (('TileX', 'TileY', 'TileZ'), ('SleepingX', 'SleepingY', 'SleepingZ'), ('BoundX', 'BoundY', 'BoundZ')):
        if a in e:
            e[a] = type(e[a])(e[a] + dx); e[b] = type(e[b])(e[b] + dy); e[c] = type(e[c])(e[c] + dz)
    le = e.get('leash')
    if isinstance(le, IntArray) and len(le) == 3:
        e['leash'] = IntArray([le[0] + dx, le[1] + dy, le[2] + dz])
    br = e.get('Brain', {}).get('memories') if isinstance(e.get('Brain'), dict) else None
    if br:
        for k, v in br.items():
            val = v.get('value') if isinstance(v, dict) else None
            if isinstance(val, dict) and isinstance(val.get('pos'), IntArray):
                q = val['pos']; val['pos'] = IntArray([q[0] + dx, q[1] + dy, q[2] + dz])
    for k in e:
        if POS_INCONNUES.search(k) and k not in ('Home', 'home_pos', 'hive_pos', 'flower_pos', 'wander_target',
                                                  'PatrolTarget', 'sleeping_pos', 'leash'):
            inconnues.add(f"{e.get('id')}:{k}")
    for pas in e.get('Passengers', []):
        decale_entite(pas, dx, dy, dz, inconnues)


# ------------------------------------------------------------------ écriture principale

def ecrire(P, D, brut_dir, cite_dir, sortie, scans_src, scans_brut, cache):
    t0 = time.time()
    src, sreg, sbio = scans_src
    br, reg, bio = scans_brut
    g = D['grille']
    dx, dy, dz = P['dx'], P['dy'], P['dz']
    L = P['niveau_eau']
    if os.path.exists(sortie):
        raise SystemExit(f'{sortie} existe déjà : choisir un autre dossier ou le supprimer à la main')
    _log('copie du monde neuf…')
    shutil.copytree(brut_dir, sortie, ignore=shutil.ignore_patterns('session.lock'))
    cl = Classes(reg)
    m = D['masque']; modif = D['modif']; W = D['W']
    G = D['G'].astype(np.int32); N = br['sol'].astype(np.int32)
    P_t = P['plancher_src'] + dy

    # --- arbres à retirer
    V, k, ty = arbres.extraire(sortie, (g.x0, g.x1, g.z0, g.z1), br['sol'], reg, bio, _log)
    retire = arbres.a_retirer(V, k, ty, modif, _log)
    par_ck = arbres.par_chunk(V, retire)
    # empreinte au sol des arbres retirés (colonnes à revégétaliser même si leur sol ne change pas)
    empreinte = np.zeros(modif.shape, bool)
    if len(retire):
        rx_, rz_, _ = V.xyz(retire)
        empreinte[rz_ - g.z0, rx_ - g.x0] = True
    D['empreinte'] = empreinte

    # --- profils, biome de la cité, bande de comblement autour des colonnes refaites
    prof = profils(D, br, reg)
    bm = br['biome'][m]
    noms_b = np.array(bio.noms)
    ok_b = np.array([not any(w in n for w in BIOMES_EAU) for n in bio.noms])
    vals, cnt = np.unique(bm[ok_b[bm]], return_counts=True)
    dom = int(vals[cnt.argmax()])
    autres = int((bm != dom).sum())
    biome_cite = dom if autres > 0.002 * len(bm) else None
    _log(f'biomes dans la cité : {dict(zip(noms_b[np.unique(bm)], np.bincount(bm)[np.unique(bm)].tolist()))} -> '
         f'{"uniformisé en " + bio.noms[dom] if biome_cite is not None else "gardés"}')
    gen = modif & ~m
    INF = 10 ** 6
    lo_nb = np.full(G.shape, INF)
    Gm = np.where(gen, G, INF)
    for ox in range(-2, 3):
        for oz in range(-2, 3):
            lo_nb = np.minimum(lo_nb, np.roll(np.roll(Gm, oz, 0), ox, 1))
    bande = ~modif & br['present'] & (lo_nb < INF) & (lo_nb - 3 < N)

    ids = dict(air=0, stone=reg.id('stone'), dirt=reg.id('dirt'), water=reg.id('water', level='0'),
               sand=reg.id('sand'), sandstone=reg.id('sandstone'), gravel=reg.id('gravel'), clay=reg.id('clay'),
               herbe=reg.id('short_grass'), hh_bas=reg.id('tall_grass', half='lower'),
               hh_haut=reg.id('tall_grass', half='upper'),
               fleurs=[reg.id(f) for f in ('dandelion', 'poppy', 'oxeye_daisy', 'cornflower', 'azure_bluet', 'dandelion')],
               cane=reg.id('sugar_cane', age='0'), lily=reg.id('lily_pad'), path=reg.id('dirt_path'),
               coarse=reg.id('coarse_dirt'), pave=reg.id('interregne:pave_cite_a'),
               pave_b=reg.id('interregne:pave_cite_b'), chainage=reg.id('interregne:pierre_chainage'),
               taillee=reg.id('interregne:pierre_taillee'))
    lit_ids = np.array([ids['sand'], ids['sand'], ids['gravel'], ids['clay']])
    chem_ids = np.array([0, ids['path'], ids['gravel'], ids['coarse']])

    out = Monde(sortie, ecriture=True, cache=6)
    srcw = Monde(cite_dir, cache=6)
    touches = set()
    stats = dict(chunks=0, be_src=0, be_brut_retirees=0, ticks_src=0)
    cx0, cx1, cz0, cz1 = g.x0 >> 4, g.x1 >> 4, g.z0 >> 4, g.z1 >> 4
    besoin = modif | bande
    t = time.time()
    for cx in range(cx0, cx1 + 1):
        for cz in range(cz0, cz1 + 1):
            bx, bz = cx * 16, cz * 16
            jz0, jx0 = bz - g.z0, bx - g.x0
            if jz0 < 0 or jx0 < 0 or jz0 + 16 > g.D or jx0 + 16 > g.W:
                continue
            sl = (slice(jz0, jz0 + 16), slice(jx0, jx0 + 16))
            if not besoin[sl].any() and (cx, cz) not in par_ck:
                continue
            c = out.chunk(cx, cz)
            if not est_full(c):
                raise SystemExit(f'chunk {cx},{cz} du monde neuf pas « full »')
            B, Bi = decode_chunk(c, reg, bio)
            orig = B.copy()
            # 1. arbres retirés
            pos = par_ck.get((cx, cz))
            if pos is not None:
                B[pos[:, 1] - MIN_Y, pos[:, 2] - bz, pos[:, 0] - bx] = 0
            # 2. cité
            mm = m[sl]
            S = None
            if mm.any():
                sc = srcw.chunk(cx - dx // 16, cz - dz // 16)
                if not est_full(sc):
                    raise SystemExit(f'chunk source {cx - dx // 16},{cz - dz // 16} absent')
                S, _ = decode_chunk(sc, reg, bio)
                zs, xs = np.nonzero(mm)
                a = P_t - MIN_Y
                B[a:, zs, xs] = S[a - dy:H - dy, zs, xs]
                lo = a - P['comble']
                seg = B[lo:a, zs, xs]
                vide = cl.air[seg] | cl.fluide[seg] | cl.eau[seg]
                B[lo:a, zs, xs] = np.where(vide, ids['stone'], seg)
                if biome_cite is not None:
                    bzs, bxs = np.nonzero(mm.reshape(4, 4, 4, 4).sum(axis=(1, 3)) >= 8)
                    Bi[(P_t - MIN_Y) // 4:, bzs, bxs] = biome_cite
            # 3. colonnes générées
            gm = gen[sl]
            for z_, x_ in zip(*np.nonzero(gm)):
                jz, jx = jz0 + z_, jx0 + x_
                col = B[:, z_, x_]
                gy, ny = int(G[jz, jx]), int(N[jz, jx])
                eau = bool(W[jz, jx])
                lo = min(gy, ny) - 12
                yi = gy - MIN_Y
                # au-dessus du sol refait : air. Les arbres qui touchaient ces colonnes sont déjà retirés entiers ;
                # ce qui reste ici (feuilles sous un surplomb, feuilles orphelines) flotterait.
                col[yi + 1:] = 0
                if eau:
                    col[yi + 1:L - MIN_Y + 1] = ids['water']
                # sous la couche refaite : combler les vides et ce qui dépassait l'ancien sol
                for y in range(lo, gy - 7):
                    v = col[y - MIN_Y]
                    if y > ny or not cl.terrain[v]:
                        col[y - MIN_Y] = ids['stone']
                pr = prof[:, jz, jx]
                for kk in range(8):
                    col[yi - kk] = pr[kk]
                if eau:
                    col[yi] = lit_ids[D['lit_mat'][jz, jx]]
                    col[yi - 1] = ids['sand']; col[yi - 2] = ids['sand']
                elif D['sable'][jz, jx]:
                    col[yi] = ids['sand']; col[yi - 1] = ids['sand']; col[yi - 2] = ids['sandstone']
                ch = D['chemin'][jz, jx]
                if ch and not eau:
                    col[yi] = chem_ids[ch]
                    if ch == 2:
                        col[yi - 1] = ids['dirt']
                rh = D['roseau_h'][jz, jx]
                if rh and not eau:
                    col[yi + 1:yi + 1 + rh] = ids['cane']
                if D['clairiere'][jz, jx] and not eau and not ch and not rh and reg.noms[col[yi]] == 'minecraft:grass_block':
                    h = ((jx * 73856093) ^ (jz * 19349663) ^ P['graine']) & 0xFFFF
                    r_ = h / 65536.0
                    if r_ < 0.30:
                        col[yi + 1] = ids['herbe']
                    elif r_ < 0.36:
                        col[yi + 1] = ids['hh_bas']; col[yi + 2] = ids['hh_haut']
                    elif r_ < 0.40:
                        col[yi + 1] = ids['fleurs'][h % len(ids['fleurs'])]
                pa = D['passerelle'][jz, jx]
                if eau and D['nenuphar'][jz, jx] and not pa:
                    col[L - MIN_Y + 1] = ids['lily']
                if eau and pa:
                    col[L - MIN_Y + 1] = ids['chainage'] if pa == 2 else (ids['pave'] if (jx + jz) % 3 else ids['pave_b'])
                    if pa == 3:
                        col[yi + 1:L - MIN_Y + 1] = ids['taillee']
            # 4. bande de comblement (colonnes gardées voisines des colonnes refaites)
            bd = bande[sl]
            for z_, x_ in zip(*np.nonzero(bd)):
                jz, jx = jz0 + z_, jx0 + x_
                a, b = int(lo_nb[jz, jx]) - 3 - MIN_Y, int(N[jz, jx]) - MIN_Y
                seg = B[a:b, z_, x_]
                vide = cl.air[seg] | cl.fluide[seg]
                B[a:b, z_, x_] = np.where(vide, ids['stone'], seg)
            # 5. encodage et métadonnées
            change = B != orig
            c['sections'] = encode_sections(B, np.where(Bi < 0, 0, Bi).astype(np.int16), reg, bio)
            c.pop('Heightmaps', None)
            c['isLightOn'] = Byte(0)
            if 'PostProcessing' in c:
                c['PostProcessing'] = List([List(elem=2) for _ in c['PostProcessing']], elem=9)
            bes = List(elem=10)
            for be in c.get('block_entities', []):
                x, y, z = int(be['x']), int(be['y']), int(be['z'])
                if mm[z - bz, x - bx] and y >= P_t:
                    stats['be_brut_retirees'] += 1; continue
                if change[y - MIN_Y, z - bz, x - bx]:
                    stats['be_brut_retirees'] += 1; continue
                bes.append(be)
            for kind in ('block_ticks', 'fluid_ticks'):
                keep = List(elem=10)
                for tk in c.get(kind, []):
                    x, y, z = int(tk['x']), int(tk['y']), int(tk['z'])
                    if (mm[z - bz, x - bx] and y >= P_t) or change[y - MIN_Y, z - bz, x - bx]:
                        continue
                    keep.append(tk)
                c[kind] = keep
            if S is not None:
                for be in sc.get('block_entities', []):
                    x, y, z = int(be['x']) + dx, int(be['y']) + dy, int(be['z']) + dz
                    if mm[z - bz, x - bx] and y >= P_t:
                        be['x'], be['y'], be['z'] = Int(x), Int(y), Int(z)
                        bes.append(be); stats['be_src'] += 1
                for kind in ('block_ticks', 'fluid_ticks'):
                    for tk in sc.get(kind, []):
                        x, y, z = int(tk['x']) + dx, int(tk['y']) + dy, int(tk['z']) + dz
                        if mm[z - bz, x - bx] and y >= P_t:
                            tk['x'], tk['y'], tk['z'] = Int(x), Int(y), Int(z)
                            c[kind].append(tk); stats['ticks_src'] += 1
            c['block_entities'] = bes
            out.poser(cx, cz, c)
            touches.add((cx, cz))
            stats['chunks'] += 1
            if stats['chunks'] % 500 == 0:
                _log(f'  {stats["chunks"]} chunks écrits ({time.time() - t:.0f} s)')
    # lumière : anneau autour des chunks touchés
    for cx, cz in sorted({(a + i, b + j) for a, b in touches for i in (-1, 0, 1) for j in (-1, 0, 1)} - touches):
        c = out.chunk(cx, cz)
        if c is not None:
            c['isLightOn'] = Byte(0)
            out.poser(cx, cz, c)
    # POI des chunks touchés : le jeu les reconstruit depuis les blocs
    for cx, cz in sorted(touches):
        if out.chunk(cx, cz, 'poi') is not None:
            out.poser(cx, cz, None, 'poi')
    out.save()
    _log(f'blocs : {stats["chunks"]} chunks réécrits en {time.time() - t:.0f} s ; block entities cité {stats["be_src"]}, '
         f'brutes retirées {stats["be_brut_retirees"]} ; ticks cité {stats["ticks_src"]}')

    plancher = np.where(m, P_t - P['comble'], np.where(gen, np.minimum(G, N) - 12, 10 ** 6))
    structures(out, D, g, plancher, _log)
    entites(out, srcw, D, g, P, touches, _log)
    donnees(sortie, cite_dir, P, _log)
    level(sortie, cite_dir, P, out, reg, bio, _log)
    vegetation(sortie, D, g, P, _log)
    _log(f'écriture finie en {time.time() - t0:.0f} s')


# ------------------------------------------------------------------ structures

def structures(out, D, g, plancher, log):
    """Retire les structures du monde neuf dont une pièce entre dans le volume réécrit (au-dessus du plancher)."""
    retirees = {}
    for cx in range(g.x0 >> 4, (g.x1 >> 4) + 1):
        for cz in range(g.z0 >> 4, (g.z1 >> 4) + 1):
            c = out.chunk(cx, cz)
            if c is None:
                continue
            st = c.get('structures', {}).get('starts', {})
            for nom, s in list(st.items()):
                if str(s.get('id', '')) == 'INVALID':
                    continue
                touche = False
                for ch in s.get('Children', []):
                    bb = ch.get('BB')
                    if bb is None:
                        continue
                    x0, x1 = max(bb[0], g.x0), min(bb[3], g.x1)
                    z0, z1 = max(bb[2], g.z0), min(bb[5], g.z1)
                    if x0 <= x1 and z0 <= z1 and (plancher[z0 - g.z0:z1 - g.z0 + 1, x0 - g.x0:x1 - g.x0 + 1] <= bb[4]).any():
                        touche = True; break
                if touche:
                    bbs = [ch['BB'] for ch in s.get('Children', []) if 'BB' in ch]
                    retirees[(nom, cx, cz)] = (min(b[0] for b in bbs) >> 4, max(b[3] for b in bbs) >> 4,
                                               min(b[2] for b in bbs) >> 4, max(b[5] for b in bbs) >> 4)
                    del st[nom]
                    out.poser(cx, cz, c)
    n_ref = 0
    for (nom, scx, scz), (a, b, c0, c1) in retirees.items():
        cible = (scx & 0xFFFFFFFF) | ((scz & 0xFFFFFFFF) << 32)
        for cx in range(a - 1, b + 2):
            for cz in range(c0 - 1, c1 + 2):
                c = out.chunk(cx, cz)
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
                        out.poser(cx, cz, c)
    out.save()
    log(f'structures retirées : {sorted({k[0] for k in retirees})} ({len(retirees)} départs, {n_ref} références)')


# ------------------------------------------------------------------ entités

def entites(out, srcw, D, g, P, touches, log):
    dx, dy, dz = P['dx'], P['dy'], P['dz']
    m, modif = D['masque'], D['modif']
    inconnues = set(); n_src = 0; n_ret = 0; par_type = {}
    chunks = set(touches)
    for cx, cz in sorted(chunks):
        bx, bz = cx * 16, cz * 16
        e = out.chunk(cx, cz, 'entities')
        garde = List(elem=10)
        if e is not None:
            for ent in e.get('Entities', []):
                p = ent['Pos']; x, z = int(math.floor(p[0])), int(math.floor(p[2]))
                jz, jx = z - g.z0, x - g.x0
                if 0 <= jz < g.D and 0 <= jx < g.W and modif[jz, jx]:
                    n_ret += 1; continue
                garde.append(ent)
        sl = (slice(bz - g.z0, bz - g.z0 + 16), slice(bx - g.x0, bx - g.x0 + 16))
        if m[sl].any():
            se = srcw.chunk(cx - dx // 16, cz - dz // 16, 'entities')
            for ent in (se.get('Entities', []) if se is not None else []):
                if str(ent['id']) in SANS_ENTITE:
                    continue
                p = ent['Pos']; x, z = int(math.floor(p[0])) + dx, int(math.floor(p[2])) + dz
                if not (0 <= z - g.z0 < g.D and 0 <= x - g.x0 < g.W) or not m[z - g.z0, x - g.x0]:
                    continue
                decale_entite(ent, dx, dy, dz, inconnues)
                garde.append(ent); n_src += 1
                par_type[str(ent['id'])] = par_type.get(str(ent['id']), 0) + 1
        if e is None and not garde:
            continue
        ne = Compound()
        ne['DataVersion'] = Int(int(e['DataVersion']) if e is not None else 3955)
        ne['Position'] = IntArray([cx, cz])
        ne['Entities'] = garde
        out.poser(cx, cz, ne, 'entities')
    out.save()
    log(f'entités : {n_src} copiées de la cité {dict(sorted(par_type.items(), key=lambda kv: -kv[1]))}, '
        f'{n_ret} du monde neuf retirées des colonnes refaites')
    if inconnues:
        log(f'  clés de position non décalées à vérifier : {sorted(inconnues)}')


# ------------------------------------------------------------------ data/*.dat

def _varint_lire(b, i):
    v = 0; s = 0
    while True:
        c = b[i]; i += 1
        v |= (c & 0x7F) << s
        if not c & 0x80:
            return v, i
        s += 7


def decale_voies(octets, dx, dy, dz):
    b = bytearray(octets)
    n, i = _varint_lire(b, 0)
    for _ in range(n):
        size, i = _varint_lire(b, i)
        if size == 0:
            continue
        x, y, z = struct.unpack_from('>iii', b, i)
        struct.pack_into('>iii', b, i, x + dx, y + dy, z + dz)
        i += 12 + (size - 1)
    if i != len(b):
        raise ValueError(f'voies de la foule : {len(b) - i} octets en trop')
    return ByteArray(b)


def donnees(sortie, cite_dir, P, log):
    dx, dy, dz = P['dx'], P['dy'], P['dz']
    sd, dd = os.path.join(cite_dir, 'data'), os.path.join(sortie, 'data')
    os.makedirs(dd, exist_ok=True)
    # empire : seulement la zone de la cité
    _, r = read_dat(os.path.join(sd, 'interregne_empire.dat'))
    cz = r['data']['cityZone']
    for w in cz['walls']:
        w['v0'] = Double(w['v0'] + dx); w['v1'] = Double(w['v1'] + dz)
    for t in cz['towers']:
        t['v0'] = Double(t['v0'] + dx); t['v1'] = Double(t['v1'] + dz)
    for b in cz['boxes']:
        b['v0'] = Double(b['v0'] + dx); b['v1'] = Double(b['v1'] + dz); b['v2'] = Double(b['v2'] + dx); b['v3'] = Double(b['v3'] + dz)
    cz['dimension'] = String('minecraft:overworld')
    ne = Compound(); ne['data'] = Compound(); ne['data']['cityZone'] = cz; ne['DataVersion'] = r['DataVersion']
    write_dat(os.path.join(dd, 'interregne_empire.dat'), ne)
    # foule
    _, r = read_dat(os.path.join(sd, 'interregne_cite_foule.dat'))
    d = r['data']
    d['voies'] = decale_voies(d['voies'], dx, dy, dz)
    for rp in d['reperes']:
        rp['x'] = Int(rp['x'] + dx); rp['y'] = Int(rp['y'] + dy); rp['z'] = Int(rp['z'] + dz)
    bo = list(d['bornes'])
    d['bornes'] = IntArray([bo[0] + dx, bo[1] + dz, bo[2] + dx, bo[3] + dz])
    write_dat(os.path.join(dd, 'interregne_cite_foule.dat'), r)
    # trésor impérial
    _, r = read_dat(os.path.join(sd, 'interregne_imperial_hoard.dat'))
    for dim, lst in r['data']['anchors'].items():
        for a in lst:
            p = a['pos']; a['pos'] = IntArray([p[0] + dx, p[1] + dy, p[2] + dz])
    write_dat(os.path.join(dd, 'interregne_imperial_hoard.dat'), r)
    # marchés : déjà « semés », aucun site (sinon un marché impérial surgit près du spawn, donc dans la cité)
    _, r = read_dat(os.path.join(sd, 'interregne_market_sites.dat'))
    r['data']['seeded'] = Byte(1); r['data']['sites'] = LongArray()
    write_dat(os.path.join(dd, 'interregne_market_sites.dat'), r)
    for f in ('interregne_cite_spawns.dat', 'interregne_cite_pnj_positions.dat'):
        if os.path.exists(os.path.join(sd, f)):
            shutil.copy2(os.path.join(sd, f), os.path.join(dd, f))
    shutil.copy2(os.path.join(cite_dir, 'cite_verrouillee.txt'), os.path.join(sortie, 'cite_verrouillee.txt'))
    log('data : cityZone, foule, trésor décalés ; marchés semés sans site ; spawns et retouches de PNJ copiés ; verrou copié')


# ------------------------------------------------------------------ level.dat

def spawn_sur(out, reg, bio, P, log):
    """Case sûre de la place de la fontaine : sol plein, deux cases d'air, la plus proche de la fontaine à >= 6 blocs."""
    cl = Classes(reg)
    fx, fz = P['fx'] + P['dx'], P['fz'] + P['dz']
    y_place = -25 + P['dy']                    # pieds sur le pavé de la place (Y -26 dans Cite_test_80)
    best = None
    for r in range(11, 30):
        for a in np.linspace(0, 2 * np.pi, 8 * r, endpoint=False):
            x, z = int(round(fx + r * math.sin(a))), int(round(fz + r * math.cos(a)))
            c = out.chunk(x >> 4, z >> 4)
            b, _ = decode_chunk(c, reg, bio)
            col = b[:, z & 15, x & 15]
            for y in (y_place,):
                i = y - MIN_Y
                sous, a1, a2 = col[i - 1], col[i], col[i + 1]
                n = reg.noms[sous]
                plein = not (cl.air[sous] or cl.eau[sous] or cl.fluide[sous]) and not any(
                    w in n for w in SANS_COLLISION + ('slab', 'stairs', 'banc', 'fence', 'wall'))
                if plein and cl.air[a1] and cl.air[a2]:
                    best = (x, y, z, reg.noms[sous]); break
            if best:
                break
        if best:
            break
    log(f'spawn : {best}')
    return best


def level(sortie, cite_dir, P, out, reg, bio, log):
    p = os.path.join(sortie, 'level.dat')
    _, r = read_dat(p)
    d = r['Data']
    sp = spawn_sur(out, reg, bio, P, log)
    d['LevelName'] = String('La Couronne vacante')
    d['GameType'] = Int(1)
    d['allowCommands'] = Byte(1)
    if sp:
        d['SpawnX'], d['SpawnY'], d['SpawnZ'] = Int(sp[0]), Int(sp[1]), Int(sp[2])
        d['SpawnAngle'] = Float(180.0)
    gr = d.get('GameRules')
    if gr is None:
        gr = d['GameRules'] = Compound()
    gr['spawnRadius'] = String('0')
    d.pop('Player', None)
    write_dat(p, r)
    if os.path.exists(p + '_old'):
        os.remove(p + '_old')
    log('level.dat : « La Couronne vacante », créatif, commandes permises, spawnRadius 0')


# ------------------------------------------------------------------ masque de végétation pour l'outil serveur

def vegetation(sortie, D, g, P, log):
    from PIL import Image
    m = D['masque']; W = D['W']
    veg = (D['modif'] | D['empreinte']) & ~m & ~W & (D['chemin'] == 0) & (D['roseau_h'] == 0)
    veg &= ~D['clairiere']
    d = os.path.join(sortie, 'interregne', 'cite_monde')
    os.makedirs(d, exist_ok=True)
    rle = []
    for jz in range(g.D):
        row = veg[jz]
        if not row.any():
            continue
        xs = np.nonzero(np.diff(np.r_[0, row.astype(np.int8), 0]))[0]
        for a, b in zip(xs[::2], xs[1::2]):
            rle.append([int(g.z0 + jz), int(g.x0 + a), int(g.x0 + b - 1)])
    json.dump(dict(doc="Colonnes à revégétaliser : [z, x_min, x_max] inclus. Sol refait, arbres et plantes retirés. "
                       "Hors masque de la cité, hors eau des douves, hors chemin et roseaux.",
                   boite=[g.x0, g.x1, g.z0, g.z1], colonnes=int(veg.sum()), plages=rle,
                   niveau_eau=P['niveau_eau']),
              open(os.path.join(d, 'vegetation.json'), 'w', encoding='utf-8'))
    Image.fromarray((veg * 255).astype(np.uint8)).save(os.path.join(d, 'vegetation.png'))
    # format binaire lu par dev/CiteMondeVegetation : "IRMQ", x0, z0, largeur, hauteur (int32 BE), un octet par colonne
    with open(os.path.join(d, 'vegetation.irmq'), 'wb') as f:
        f.write(b'IRMQ' + struct.pack('>iiii', g.x0, g.z0, g.W, g.D) + veg.astype(np.uint8).tobytes())
    log(f'végétation à reposer : {int(veg.sum())} colonnes -> {d} (vegetation.irmq, ou vegetation.png avec x0={g.x0} z0={g.z0})')
