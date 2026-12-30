"""Cherche les morceaux de batiment qui flottent, dans tous les plans que le catalogue propose.

    python -I -X utf8 mod/tools/check_flottants.py                 # tous les plans proposes
    python -I -X utf8 mod/tools/check_flottants.py --casernes      # seulement interregne_caserne (tous les styles)
    python -I -X utf8 mod/tools/check_flottants.py pagoda/ nordic/ # les cles qui commencent ainsi
    ... --tout                                                     # aussi les defauts juges voulus (VOULUS)

Deux defauts, comptes au-dessus du sol reel du plan (plans_joueur.ground) :
- DETACHE : un paquet d'au moins PIECE blocs qui ne touche rien (ni par une face, ni par une arete, ni par un coin) qui
  mene au sol. Un paquet plus petit est du decor (goutte d'eau, lanterne dont la chaine manque) : il n'est pas signale.
- EN SURPLOMB : au moins SURPLOMB blocs pleins voisins, avec VIDE cases vides dessous, a plus de PORTEE cases de
  l'enveloppe de ce qui porte autour (les blocs empiles depuis le sol ou sur un etage porte, a RAYON cases au plus). C'est la caserne
  japonaise du 2026-12-30 : ses tours touchaient le toit d'a cote, donc rien n'etait detache, et pourtant elles
  flottaient. Un porche, un avant-toit, une salle entre quatre murs ne le declenchent pas.
Ne comptent ni comme piece ni comme porteur : l'air, la substitution (le terrain du monde, plein jusqu'au sol seulement).
Le surplomb ne regarde que ce qui a l'air lourd : ni feuilles, ni barrieres, ni lanternes, ni tapis...

Le meme calcul est dans CaserneTest.nothingFloats, en Java, pour les casernes. Sortie : 1 s'il reste un defaut.
"""
import argparse
import collections
import multiprocessing
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import merge_barracks as M  # noqa: E402
import plans_joueur as P  # noqa: E402

PIECE, SURPLOMB, VIDE, PORTEE, RAYON = 8, 8, 3, 2, 6
LEGER = re.compile(r'leaves|fence|_wall$|wall_compat|lantern|chain|torch|banner|carpet|vine|ladder|trapdoor|_pane|panel|glass|rope|flower|grass$|sign|button|'
                   r'lever|rail|candle|cobweb|bars|light|barrier|scaffolding|post|water|mushroom|coral|moss|log_|roots|head|skull|pot')
# cle sans niveau (debut) -> pourquoi le style le veut ainsi
VOULUS = {
    'acacia/craftsmanship/luxury/alchemist': 'cuves en encorbellement sur un tronc',
    'acacia/mystic/enchanter': 'pagode sur un tronc',
    'acacia/infrastructure/cliffclimb/': 'passerelle a flanc de falaise',
    'ancientathens/mystic/mysticalsite': 'avant-toit au-dessus des gradins',
    'caledonia/decorations/supplies/': 'dirigeable au bout de son cable',
    'caledonia/infrastructure/birail/plug_': 'raccord entre deux morceaux de voie suspendue',
    'cavern/military/megahall/': 'salle taillee dans la roche, qui porte tout (style non propose)',
    'colonial/education/unischool': "preau d'un seul tenant",
    'fortress/agriculture/horticulture/plantation': 'bacs en encorbellement sur le mur',
    'fortress/craftsmanship/metallurgy/mechanic': "atelier a grande portee, piliers d'angle",
    'fortress/fundamentals/townhall': 'grandes salles et chemin de ronde',
    'interregne/regions/depot5': 'halle vitree de 13 blocs, piliers de beton',
    'original/decorations/ships/': 'greement',
    'pagoda/education/library4': "avant-toit de l'entree",
    'pagoda/mystic/enchanter': 'flammes magiques au-dessus du toit',
    'sandstone/decorations/quarry/fill': 'bassin a poser dans le trou de la carriere',
    'shire/infrastructure/rails/tunnel/': 'bouche de tunnel dans une colline',
    'truedwarven/military/barracks': 'ponts entre les piliers, plafond de caverne (style non propose)',
}


def grid(key, root):
    flat, (sx, sy, sz) = M.decode(root)
    names = [str(p['Name']) for p in root['palette']]
    ground = P.ground(key, root)
    solid, heavy = set(), set()
    for i, p in enumerate(flat):
        name = names[p]
        if name in M.AIRS or name == M.SUBSTITUTION or name == 'minecraft:structure_void':
            continue
        pos = (i % sx, i // (sx * sz), (i // sx) % sz)
        solid.add(pos)
        if not LEGER.search(name):
            heavy.add(pos)
    return solid, heavy, ground, (sx, sy, sz)


def detached(solid, ground):
    left = set(solid)
    found = []
    while left:
        start = left.pop()
        part, todo = [start], [start]
        while todo:
            x, y, z = todo.pop()
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    for dz in (-1, 0, 1):
                        c = (x + dx, y + dy, z + dz)
                        if c in left:
                            left.remove(c)
                            part.append(c)
                            todo.append(c)
        if len(part) >= PIECE and min(c[1] for c in part) > ground + 1:
            found.append(part)
    return found


def hull_distance(points, x, z):
    """Distance from (x, z) to the convex hull of points (0 inside)."""
    points = sorted(set(points))
    if not points:
        return 99.0

    def half(ps):
        out = []
        for p in ps:
            while len(out) > 1 and (out[-1][0] - out[-2][0]) * (p[1] - out[-2][1]) - (out[-1][1] - out[-2][1]) * (p[0] - out[-2][0]) <= 0:
                out.pop()
            out.append(p)
        return out[:-1]
    ring = half(points) + half(points[::-1]) if len(points) > 1 else points
    best, inside = 99.0, len(ring) > 2
    for i, (ax, az) in enumerate(ring):
        bx, bz = ring[(i + 1) % len(ring)]
        ux, uz = bx - ax, bz - az
        if ux * (z - az) - uz * (x - ax) < 0:
            inside = False
        n = ux * ux + uz * uz
        t = max(0.0, min(1.0, ((x - ax) * ux + (z - az) * uz) / n)) if n else 0.0
        best = min(best, ((ax + t * ux - x) ** 2 + (az + t * uz - z) ** 2) ** 0.5)
    return 0.0 if inside else best


def overhangs(solid, heavy, ground, size):
    layers = collections.defaultdict(set)
    for x, y, z in solid:
        layers[y].add((x, z))
    # Ce qui porte, etage par etage : une case posee sur une case portee, puis ses voisines a portee de l'enveloppe
    held = {(x, z) for x in range(-1, size[0] + 1) for z in range(-1, size[2] + 1)}
    far = set()
    for y in range(ground + 1, size[1]):
        stands = layers[y] & held
        under = stands | layers[y - 1] & held if y > ground + 1 else held
        now = set(stands)
        for x, z in layers[y] - stands:
            near = [c for c in under if abs(c[0] - x) <= RAYON and abs(c[1] - z) <= RAYON]
            if hull_distance(near, x, z) <= PORTEE:
                now.add((x, z))
            elif (x, y, z) in heavy and y > ground + VIDE and all((x, y - d, z) not in solid for d in range(1, VIDE + 1)):
                far.add((x, y, z))
        held = now
    found = []
    while far:
        start = far.pop()
        part, todo = [start], [start]
        while todo:
            x, y, z = todo.pop()
            for c in [c for c in far if abs(c[0] - x) <= 1 and abs(c[2] - z) <= 1 and abs(c[1] - y) <= 2]:
                far.remove(c)
                part.append(c)
                todo.append(c)
        if len(part) >= SURPLOMB:
            found.append(part)
    return found


def check(key):
    root = P.load(key)
    if P.scarecrow(root) and not P.replaced(key):
        return key, []
    solid, heavy, ground, size = grid(key, root)
    ox, oy, oz = M.offset(root)
    out = []
    for kind, parts in (('DETACHE', detached(solid, ground)), ('EN SURPLOMB', overhangs(solid, heavy, ground, size))):
        for part in parts:
            lo = [min(c[i] for c in part) for i in range(3)]
            hi = [max(c[i] for c in part) for i in range(3)]
            rel = ['%d..%d' % (lo[i] - o, hi[i] - o) for i, o in enumerate((ox, oy, oz))]
            out.append('%s %d blocs, x %s y %s z %s depuis la hutte (sol a y %d)' % (kind, len(part), *rel, ground - oy))
    return key, out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('debuts', nargs='*')
    ap.add_argument('--casernes', action='store_true')
    ap.add_argument('--tout', action='store_true')
    args = ap.parse_args()
    if args.casernes:
        with open(os.path.join(M.OUT, 'index.txt'), encoding='utf8') as f:
            keys = [v + str(n) for v in f.read().split() for n in range(1, 6)]
    else:
        keys = P.keys(offered=not args.debuts)
    keys = [k for k in keys if not args.debuts or k.startswith(tuple(args.debuts))]
    bad, wanted = collections.Counter(), collections.Counter()
    with multiprocessing.Pool(min(8, os.cpu_count() or 1)) as pool:
        for key, lines in pool.imap(check, keys, 8):
            why = next((w for start, w in VOULUS.items() if key.startswith(start)), None)
            (wanted if why else bad)[key] += len(lines)
            if lines and (why is None or args.tout):
                print(key + (' [voulu : %s]' % why if why else ''))
                for line in lines:
                    print('   ' + line)
    left = sum(1 for n in bad.values() if n)
    print('%d plans, %d avec un defaut, %d ecarts voulus' % (len(keys), left, sum(1 for n in wanted.values() if n)))
    return 1 if left else 0


if __name__ == '__main__':
    sys.exit(main())
