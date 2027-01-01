"""Lit les blocs d'un monde sauvé (contre-visite du lot playtest multi).

  python -I -X utf8 tools/contrevisite/blocs.py compte <monde> <x1> <z1> <x2> <z2> [regex]    nombre par bloc (surface demandée, toute hauteur)
  python -I -X utf8 tools/contrevisite/blocs.py boite  <monde> <x1> <y1> <z1> <x2> <y2> <z2> <sortie.json>   tous les blocs non vides
  python -I -X utf8 tools/contrevisite/blocs.py ecart  <a.json> <b.json> [dx dy dz]             b décalé de d comparé à a
  python -I -X utf8 tools/contrevisite/blocs.py objets <monde> <x1> <z1> <x2> <z2>             objets tombés au sol
Le monde doit être fermé, ou sauvé par « save-all flush ».
"""
import collections, gzip, io, json, os, re, struct, sys, zlib


def nbt(b):
    p = [0]

    def u(f, n):
        v = struct.unpack_from('>' + f, b, p[0])[0]
        p[0] += n
        return v

    def s():
        n = u('H', 2)
        v = b[p[0]:p[0] + n].decode('utf-8', 'replace')
        p[0] += n
        return v

    def val(t):
        if t == 1: return u('b', 1)
        if t == 2: return u('h', 2)
        if t == 3: return u('i', 4)
        if t == 4: return u('q', 8)
        if t == 5: return u('f', 4)
        if t == 6: return u('d', 8)
        if t == 8: return s()
        if t in (7, 11, 12):
            n = u('i', 4)
            f, k = {7: ('b', 1), 11: ('i', 4), 12: ('Q', 8)}[t]
            v = struct.unpack_from('>%d%s' % (n, f), b, p[0])
            p[0] += n * k
            return v
        if t == 9:
            k = u('b', 1)
            return [val(k) for _ in range(u('i', 4))]
        d = {}
        while True:
            k = u('b', 1)
            if k == 0:
                return d
            name = s()
            d[name] = val(k)
    t = u('b', 1)
    s()
    return val(t)


def chunks(monde, x1, z1, x2, z2, dossier='region'):
    reg = os.path.join(monde, dossier)
    for rx in range(x1 >> 9, (x2 >> 9) + 1):
        for rz in range(z1 >> 9, (z2 >> 9) + 1):
            f = os.path.join(reg, 'r.%d.%d.mca' % (rx, rz))
            if not os.path.exists(f):
                continue
            data = open(f, 'rb').read()
            if len(data) < 8192:
                continue
            for i in range(1024):
                cx, cz = rx * 32 + i % 32, rz * 32 + i // 32
                if cx < x1 >> 4 or cx > x2 >> 4 or cz < z1 >> 4 or cz > z2 >> 4:
                    continue
                o = struct.unpack_from('>I', data, i * 4)[0] >> 8
                if not o:
                    continue
                n, c = struct.unpack_from('>IB', data, o * 4096)
                raw = data[o * 4096 + 5:o * 4096 + 4 + n]
                yield cx, cz, nbt(zlib.decompress(raw) if c == 2 else gzip.decompress(raw) if c == 1 else raw)


def blocs(monde, x1, z1, x2, z2, y1=-64, y2=320):
    for cx, cz, c in chunks(monde, x1, z1, x2, z2):
        for sec in c.get('sections', []):
            bs = sec.get('block_states')
            if not bs:
                continue
            pal = bs['palette']
            y0 = sec['Y'] * 16
            if y0 + 15 < y1 or y0 > y2 or len(pal) == 1 and pal[0]['Name'] == 'minecraft:air':
                continue
            noms = [e['Name'] + (str(sorted(e['Properties'].items())) if e.get('Properties') else '') for e in pal]
            bits = max(4, (len(pal) - 1).bit_length())
            par = 64 // bits
            d = bs.get('data')
            for i in range(4096):
                n = noms[(d[i // par] >> (i % par * bits)) & ((1 << bits) - 1)] if d else noms[0]
                if n == 'minecraft:air':
                    continue
                x, y, z = cx * 16 + (i & 15), y0 + (i >> 8), cz * 16 + (i >> 4 & 15)
                if x1 <= x <= x2 and z1 <= z <= z2 and y1 <= y <= y2:
                    yield x, y, z, n


def main():
    a = sys.argv[1:]
    if a[0] == 'compte':
        rx = re.compile(a[6]) if len(a) > 6 else None
        t = collections.Counter()
        ex = {}
        for x, y, z, n in blocs(a[1], *map(int, a[2:6])):
            n = n.split('[')[0]
            if rx is None or rx.search(n):
                t[n] += 1
                ex.setdefault(n, (x, y, z))
        for n, k in t.most_common():
            print(k, n, 'ex.', ex[n])
        print('total', sum(t.values()))
    elif a[0] == 'objets':
        t = collections.Counter()
        ex = {}
        for _, _, c in chunks(a[1], *map(int, a[2:6]), 'entities'):
            for e in c.get('Entities', []):
                if e['id'] == 'minecraft:item':
                    t[e['Item']['id']] += e['Item'].get('count', 1)
                    ex.setdefault(e['Item']['id'], [round(v) for v in e['Pos']])
        for n, k in t.most_common():
            print(k, n, 'ex.', ex[n])
        print('total', sum(t.values()))
    elif a[0] == 'boite':
        x1, y1, z1, x2, y2, z2 = map(int, a[2:8])
        r = {'%d %d %d' % (x, y, z): n for x, y, z, n in blocs(a[1], x1, z1, x2, z2, y1, y2)}
        json.dump(r, open(a[8], 'w'))
        print(len(r), 'blocs')
    else:
        A, B = json.load(open(a[1])), json.load(open(a[2]))
        d = list(map(int, a[3:6])) if len(a) > 3 else [0, 0, 0]
        B = {' '.join(str(int(v) + e) for v, e in zip(k.split(), d)): n for k, n in B.items()}
        plus = [(k, A[k]) for k in A if k not in B]
        moins = [(k, B[k]) for k in B if k not in A]
        autre = [(k, A[k], B[k]) for k in A if k in B and A[k] != B[k]]
        print('en trop dans a :', len(plus), '; manquants dans a :', len(moins), '; différents :', len(autre))
        for l in (plus, moins, autre):
            print(len(l), collections.Counter(tuple(n.split('[')[0] for n in e[1:]) for e in l).most_common(15))
            print('   ', l[:12])


if __name__ == "__main__":
    main()
