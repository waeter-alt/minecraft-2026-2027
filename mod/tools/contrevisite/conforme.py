"""Le bâtiment posé est-il celui du plan ? Torches, portes, échelles, lits, lanternes… du plan absents du monde ou changés, et ceux du
monde sans support (ils flottent).
  python -I -X utf8 tools/contrevisite/conforme.py <monde> <style/chemin niveau> <x> <y> <z de la hutte>     depuis mod/, jeu fermé ou « save-all flush »
Plan non tourné (la pose par défaut du mode construction). Le plan est lu dans interregne_caserne."""
import collections, gzip, io, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, 'tools')
import blocs as B
import merge_barracks as M
import nbtlib

monde, chemin = sys.argv[1:3]
H = tuple(map(int, sys.argv[3:6]))
r = nbtlib.File.parse(io.BytesIO(gzip.decompress(open('src/main/resources/interregne_caserne/%s.blueprint' % chemin, 'rb').read())))
r = r if 'palette' in r else r['']
flat, (sx, sy, sz) = M.decode(r)
ox, oy, oz = M.offset(r)
pal = [(str(p['Name']), {k: str(v) for k, v in p.get('Properties', {}).items()}) for p in r['palette']]
plan = {(H[0] + i % sx - ox, H[1] + i // (sx * sz) - oy, H[2] + i // sx % sz - oz): pal[p] for i, p in enumerate(flat)}
xs, ys, zs = zip(*plan)
monde_ = {}
for x, y, z, n in B.blocs(monde, min(xs) - 1, min(zs) - 1, max(xs) + 1, max(zs) + 1, min(ys) - 1, max(ys) + 1):
    nom, _, reste = n.partition('[')
    monde_[x, y, z] = nom, dict(re.findall(r"\('(\w+)', '([^']*)'\)", reste))
AIR = ('minecraft:air', {})
ACCROCHE = re.compile(r'(torch|lantern|_door|ladder|_bed|banner|carpet|sign|button|lever|hook|rail|pressure|flower_pot|candle)')
IGNORE = {'open', 'powered', 'occupied', 'waterlogged', 'lit', 'attached', 'disarmed'}
DIR = dict(north=(0, 0, -1), south=(0, 0, 1), west=(-1, 0, 0), east=(1, 0, 0))
vus, absents, changes, flottent = collections.Counter(), [], [], []
for p, (n, e) in plan.items():
    if not ACCROCHE.search(n) or n.startswith('structurize'):
        continue
    vus[n] += 1
    m, f = monde_.get(p, AIR)
    if m != n:
        absents.append((p, n, 'dans le monde : ' + m))
    elif any(f.get(k) != v for k, v in e.items() if k not in IGNORE):
        changes.append((p, n, e, f))
for p, (n, e) in monde_.items():
    if p not in plan or not ACCROCHE.search(n) or 'trapdoor' in n:
        continue
    d = (0, -1, 0)
    if 'wall_' in n and re.search('torch|banner|sign', n) or 'ladder' in n or 'hook' in n:
        d = tuple(-c for c in DIR[e['facing']])
    elif e.get('hanging') == 'true':
        d = (0, 1, 0)
    elif e.get('half') == 'upper' or 'hanging_sign' in n:
        d = (0, -1, 0) if e.get('half') == 'upper' else (0, 1, 0)
    elif e.get('face') in ('wall', 'ceiling'):
        d = (0, 1, 0) if e['face'] == 'ceiling' else tuple(-c for c in DIR[e['facing']])
    s = monde_.get(tuple(a + b for a, b in zip(p, d)), AIR)[0]
    if s in ('minecraft:air', 'minecraft:cave_air', 'minecraft:water') and '_bed' not in n:
        flottent.append((p, n))
    if '_bed' in n:
        q = tuple(a + b * (1 if e['part'] == 'foot' else -1) for a, b in zip(p, DIR[e['facing']]))
        if monde_.get(q, AIR)[0] != n:
            flottent.append((p, n, 'demi-lit'))
    if e.get('half') == 'lower' and '_door' in n and monde_.get((p[0], p[1] + 1, p[2]), AIR)[0] != n:
        flottent.append((p, n, 'demi-porte'))
print('au plan :', dict(vus))
for titre, l in (('absents', absents), ('orientation ou état changés', changes), ('sans support', flottent)):
    print('%s : %d' % (titre, len(l)))
    for x in l:
        print('  ', *x)
