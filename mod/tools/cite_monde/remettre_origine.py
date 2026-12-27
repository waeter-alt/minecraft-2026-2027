"""Efface une ancienne ville d'un monde fini : ses chunks sont recopiés tels quels depuis une copie jamais jouée du même
monde, et les restes de l'ancien joueur sont retirés. Rien n'est généré ; le reste du monde n'est pas touché.

  python remettre_origine.py remettre --monde <monde> --origine <copie jamais jouée> --chunks x0:x1:z0:z1
  python remettre_origine.py joueurs  --monde <monde>
  python remettre_origine.py lod-vider  --monde <monde> --chunks x0:x1:z0:z1
  python remettre_origine.py lod-greffer --monde <monde> --depuis <monde préchargé> --chunks x0:x1:z0:z1
  python remettre_origine.py comparer --monde <monde> --publie <monde de départ> --origine <copie> --chunks x0:x1:z0:z1

Distant Horizons garde l'image lointaine de l'ancienne ville dans data/DistantHorizons.sqlite : lod-vider retire ses
tuiles, un préchargement (tools/dh_precharge.sh, sur une COPIE du monde) les refait, lod-greffer ne reprend de cette copie
que les tuiles de la zone et celles, plus grossières, qui la couvrent. Le serveur du préchargement fait vivre ses chunks :
sa copie ne se publie jamais.
"""
from __future__ import annotations

import argparse
import hashlib
import os
import sqlite3
import sys
from multiprocessing import Pool

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from anvil_io import Compound, Region, read_dat, write_dat  # noqa: E402

GENRES = ('region', 'entities', 'poi')
# Données qui n'appartiennent qu'aux anciens joueurs : le jeu les recrée vides.
A_JETER = ('icys-better-horses_horse_tracker.dat', 'interregne_classes.dat', 'interregne_ecurie.dat', 'interregne_styles.dat',
           'modonomicon_book_states.dat', 'puffish_skills.dat', 'idcounts.dat')


def boite(s):
    x0, x1, z0, z1 = (int(v) for v in s.split(':'))
    return x0, x1, z0, z1


def regions(b):
    return sorted({(cx >> 5, cz >> 5) for cx in range(b[0], b[1] + 1) for cz in range(b[2], b[3] + 1)})


def remettre(monde, origine, b):
    for genre in GENRES:
        poses = retires = 0
        for rx, rz in regions(b):
            nom = f'r.{rx}.{rz}.mca'
            cible = os.path.join(monde, genre, nom)
            r, o = Region(cible), Region(os.path.join(origine, genre, nom))
            for cx in range(max(b[0], rx * 32), min(b[1], rx * 32 + 31) + 1):
                for cz in range(max(b[2], rz * 32), min(b[3], rz * 32 + 31) + 1):
                    brut = o.raw(cx, cz)
                    if brut is None and genre == 'region':
                        raise SystemExit(f'chunk {cx},{cz} absent de la copie d\'origine')
                    if genre == 'region' and str(o.get(cx, cz)['Status']) != 'minecraft:full':
                        raise SystemExit(f'chunk {cx},{cz} pas fini dans la copie d\'origine')
                    if brut is None:
                        retires += r.raw(cx, cz) is not None
                        r.put(cx, cz, None)
                    else:
                        poses += 1
                        r.put(cx, cz, brut, o.stamps[(cx & 31) + 32 * (cz & 31)])
            r.save(cible)
        print(f'{genre} : {poses} chunks repris de l\'origine, {retires} retirés')


def joueurs(monde):
    data = os.path.join(monde, 'data')
    for f in sorted(os.listdir(data)):
        # map_N.dat : les tuiles de la carte de l'ancienne ville (ColonyMaps)
        if f in A_JETER or (f.startswith('map_') and f.endswith('.dat')):
            os.remove(os.path.join(data, f)); print(f'retiré : data/{f}')
    p = os.path.join(data, 'interregne_empire.dat')
    nom, racine = read_dat(p)
    if racine['data'].get('presenceToday'):
        racine['data']['presenceToday'] = Compound()
        write_dat(p, racine, nom); print('vidé : présences du jour (interregne_empire.dat)')
    # Le numéro de carte de Xaero : gardé, il ferait ressortir chez Duncan la carte où l'ancienne ville est dessinée
    x = os.path.join(monde, 'xaeromap.txt')
    if os.path.exists(x):
        os.remove(x); print('retiré : xaeromap.txt')
    for d in ('playerdata', 'stats', 'advancements'):
        for f in os.listdir(os.path.join(monde, d)) if os.path.isdir(os.path.join(monde, d)) else []:
            raise SystemExit(f'joueur encore présent : {d}/{f}')


def base(monde, lecture=False):
    p = os.path.abspath(os.path.join(monde, 'data', 'DistantHorizons.sqlite')).replace('\\', '/')
    return sqlite3.connect(f'file:{p}' + ('?mode=ro' if lecture else ''), uri=True)


def tuiles(b, niveau):
    """Tuiles DH (64 blocs au niveau 0, le double à chaque niveau) qui touchent la zone."""
    c = 4 << niveau  # côté d'une tuile, en chunks
    return [(niveau, x, z) for x in range(b[0] // c, b[1] // c + 1) for z in range(b[2] // c, b[3] // c + 1)]


def lod_vider(monde, b):
    db = base(monde)
    fin = tuiles(b, 0)
    n = sum(db.execute('delete from FullData where DetailLevel=? and PosX=? and PosZ=?', t).rowcount for t in fin)
    xs, zs = [t[1] * 4 for t in fin], [t[2] * 4 for t in fin]
    h = db.execute('delete from ChunkHash where ChunkPosX between ? and ? and ChunkPosZ between ? and ?',
                   (min(xs), max(xs) + 3, min(zs), max(zs) + 3)).rowcount
    db.commit(); fermer(db, monde)
    print(f'{n} tuiles fines et {h} empreintes de chunk retirées')


def lod_greffer(monde, depuis, b):
    db, src = base(monde), base(depuis, True)
    en_attente = src.execute('select count(*) from FullData where ApplyToParent=1 or ApplyToChildren=1').fetchone()[0]
    if en_attente:
        raise SystemExit(f'{en_attente} tuiles pas encore reportées aux niveaux supérieurs dans {depuis}')
    niveaux = [r[0] for r in src.execute('select distinct DetailLevel from FullData order by 1')]
    cols = [r[1] for r in src.execute('pragma table_info(FullData)')]
    for n in niveaux:
        change = 0
        for t in tuiles(b, n):
            q = f'select {",".join(cols)} from FullData where DetailLevel=? and PosX=? and PosZ=?'
            neuf, vieux = src.execute(q, t).fetchone(), db.execute(q, t).fetchone()
            if neuf is None:
                raise SystemExit(f'tuile {t} absente de {depuis}')
            change += neuf != vieux
            db.execute(f'insert or replace into FullData ({",".join(cols)}) values ({",".join("?" * len(cols))})', neuf)
        print(f'niveau {n} : {len(tuiles(b, n))} tuiles, {change} changées')
    xs, zs = [t[1] * 4 for t in tuiles(b, 0)], [t[2] * 4 for t in tuiles(b, 0)]
    lignes = src.execute('select * from ChunkHash where ChunkPosX between ? and ? and ChunkPosZ between ? and ?',
                         (min(xs), max(xs) + 3, min(zs), max(zs) + 3)).fetchall()
    db.executemany('insert or replace into ChunkHash values (?,?,?,?,?)', lignes)
    db.commit()
    print('intégrité :', db.execute('pragma quick_check').fetchone()[0], f'; {len(lignes)} empreintes de chunk')
    fermer(db, monde); src.close()


def fermer(db, monde):
    db.execute('pragma wal_checkpoint(truncate)'); db.close()
    for s in ('-wal', '-shm'):
        p = os.path.join(monde, 'data', 'DistantHorizons.sqlite' + s)
        if os.path.exists(p) and (s == '-shm' or os.path.getsize(p) == 0):
            os.remove(p)


def _region(a):
    monde, publie, origine, b, genre, nom = a
    r, p, o = (Region(os.path.join(m, genre, nom)) for m in (monde, publie, origine))
    rx, rz = Region.coords(nom)
    zone = dehors = 0; ecarts = []
    for i in sorted(set(r.chunks) | set(p.chunks)):
        cx, cz = rx * 32 + (i & 31), rz * 32 + (i >> 5)
        dedans = b[0] <= cx <= b[1] and b[2] <= cz <= b[3]
        zone += dedans; dehors += not dedans
        if r.chunks.get(i) != (o if dedans else p).chunks.get(i):
            ecarts.append((genre, cx, cz))
    return zone, dehors, ecarts


def comparer(monde, publie, origine, b):
    """Dans la zone : octet pour octet l'origine ; dehors : octet pour octet le monde publié. Sortie 1 sinon."""
    taches = [(monde, publie, origine, b, g, f) for g in GENRES
              for f in sorted(set(os.listdir(os.path.join(publie, g))) | set(os.listdir(os.path.join(monde, g))))
              if f.endswith('.mca')]
    with Pool(8) as pool:
        res = pool.map(_region, taches, 4)
    ecarts = [e for r in res for e in r[2]]
    print(f'zone : {sum(r[0] for r in res)} chunks (blocs, entités, points d\'intérêt), dehors : {sum(r[1] for r in res)}, écarts : {len(ecarts)} {ecarts[:5]}')

    def fichiers(m):
        out = {}
        for d, _, fs in os.walk(m):
            for f in fs:
                rel = os.path.relpath(os.path.join(d, f), m).replace('\\', '/')
                if rel.split('/')[0] not in GENRES:
                    out[rel] = hashlib.sha256(open(os.path.join(d, f), 'rb').read()).hexdigest()
        return out
    a, c = fichiers(publie), fichiers(monde)
    print('autres fichiers retirés :', sorted(set(a) - set(c)))
    print('autres fichiers ajoutés :', sorted(set(c) - set(a)))
    print('autres fichiers changés :', sorted(k for k in a if k in c and a[k] != c[k]))
    sys.exit(1 if ecarts else 0)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('action', choices=['remettre', 'joueurs', 'lod-vider', 'lod-greffer', 'comparer'])
    ap.add_argument('--monde', required=True)
    ap.add_argument('--origine'); ap.add_argument('--publie'); ap.add_argument('--depuis')
    ap.add_argument('--chunks', type=boite)
    a = ap.parse_args()
    if not os.path.isfile(os.path.join(a.monde, 'level.dat')):
        raise SystemExit(f'pas un monde : {a.monde}')
    if a.action == 'remettre':
        remettre(a.monde, a.origine, a.chunks)
    elif a.action == 'joueurs':
        joueurs(a.monde)
    elif a.action == 'lod-vider':
        lod_vider(a.monde, a.chunks)
    elif a.action == 'lod-greffer':
        lod_greffer(a.monde, a.depuis, a.chunks)
    else:
        comparer(a.monde, a.publie, a.origine, a.chunks)


if __name__ == '__main__':
    main()
