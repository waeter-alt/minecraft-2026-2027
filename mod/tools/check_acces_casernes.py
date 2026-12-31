"""Les lits des casernes fondues (interregne_caserne) sont-ils atteignables a pied ? Une chambre muree ou une echelle bouchee
par merge_barracks.py passe les autres controles (rien ne flotte, rien ne manque) et ne se voit qu'en montant.

Parcours en largeur depuis le bord du plan : marche, saut d'un bloc, chute de 3 blocs, echelles, portes ouvertes. Dalles et escaliers
comptent pleins : le calcul se trompe donc parfois dans les styles qui montent par des dalles (medievaux, Athenes 4-5), jamais
dans l'autre sens. On compare deux listes, avant et apres une retouche du script :

    python -I -X utf8 mod/tools/check_acces_casernes.py [style] > apres.txt        (3 minutes pour tous les styles)
    python -I -X utf8 mod/tools/check_acces_casernes.py --ref <commit> [style] > avant.txt
"""
import collections
import glob
import gzip
import io
import os
import re
import subprocess
import sys

import nbtlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import merge_barracks as m

OUVERT = re.compile(r'(air$|panel$|_door|trapdoor|torch|lantern|carpet|sign|banner|ladder|fence_gate|pressure|button|grass$|flower|dandelion|poppy|rail|vine|lever|rack|water|fern|blocksubstitution)')


def blocs(path, ref):
    if ref:
        rel = os.path.relpath(path, m.ROOT).replace(os.sep, '/')
        data = subprocess.run(['git', '-C', m.ROOT, 'show', ref + ':' + rel], capture_output=True, check=True).stdout
    else:
        with open(path, 'rb') as f:
            data = f.read()
    root = nbtlib.File.parse(io.BytesIO(gzip.decompress(data)))
    flat, (sx, sy, sz) = m.decode(root)
    ox, oy, oz = m.offset(root)
    return {(i % sx - ox, i // (sx * sz) - oy, (i // sx) % sz - oz): str(root['palette'][p]['Name']).split(':')[1] for i, p in enumerate(flat)}


def lits_isoles(noms):
    xs, ys, zs = zip(*noms)
    bas, bx, bz = min(ys), (min(xs), max(xs)), (min(zs), max(zs))

    def plein(p):
        return p in noms and not OUVERT.search(noms[p])

    def echelle(p):
        return 'ladder' in noms.get(p, '')

    def tient(p):
        x, y, z = p
        dessous = (x, y - 1, z)
        return not plein(p) and not plein((x, y + 1, z)) and (plein(dessous) or echelle(p) or echelle(dessous))

    vus = {p for p in noms if (p[0] in bx or p[2] in bz) and bas < p[1] < 6 and tient(p)}
    file = collections.deque(vus)
    while file:
        x, y, z = p = file.popleft()
        suite = [(x, y + 1, z)] if echelle(p) else []
        if echelle((x, y - 1, z)):
            suite.append((x, y - 1, z))
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (1, 0, -1, -2, -3):
                if dy == 1 and plein((x, y + 2, z)) or dy < 0 and any(plein((x + dx, k, z + dz)) for k in range(y + dy, y + 2)):
                    continue
                suite.append((x + dx, y + dy, z + dz))
        for q in suite:
            if q not in vus and bx[0] - 1 <= q[0] <= bx[1] + 1 and bz[0] - 1 <= q[2] <= bz[1] + 1 and q[1] >= bas and tient(q):
                vus.add(q)
                file.append(q)
    autour = [(a, b, c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1)]
    return sorted(p for p, nom in noms.items() if nom.endswith('_bed') and not any((p[0] + a, p[1] + b, p[2] + c) in vus for a, b, c in autour))


if __name__ == '__main__':
    args = sys.argv[1:]
    ref = args.pop(0) and args.pop(0) if args[:1] == ['--ref'] else None
    for path in sorted(glob.glob(os.path.join(m.OUT, args[0] if args else '', '**', '*.blueprint'), recursive=True)):
        isoles = lits_isoles(blocs(path, ref))
        if isoles:
            print(os.path.relpath(path, m.OUT).replace(os.sep, '/'), isoles)
