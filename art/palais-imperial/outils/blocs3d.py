"""Blocs Minecraft (vanilla + mod) -> maillage texturé pour Blender. Lit blockstates, modèles et textures des vraies ressources."""
import io, json, math, os, zipfile, glob, base64
import numpy as np
from PIL import Image

R = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
JAR = glob.glob(os.path.join(R, 'mod/build/moddev/artifacts/*client-extra*.jar'))[0]
MOD = os.path.join(R, 'mod/src/main/resources/assets')
_zip = zipfile.ZipFile(JAR); _noms = set(_zip.namelist())
DIRS = {'down': (0, -1, 0), 'up': (0, 1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1), 'west': (-1, 0, 0), 'east': (1, 0, 0)}
NOMD = {v: k for k, v in DIRS.items()}
AIR = 'minecraft:air'
VERT = (0.47, 0.70, 0.33); FEUIL = (0.40, 0.62, 0.25)


def lire(ns, chemin):
    p = os.path.join(MOD, ns, chemin)
    if os.path.exists(p):
        return open(p, 'rb').read()
    n = f'assets/{ns}/{chemin}'
    return _zip.read(n) if n in _noms else None


def nsp(s, d='minecraft'):
    return s.split(':', 1) if ':' in s else (d, s)


def parse(cle):
    if '[' not in cle:
        return cle, {}
    n, p = cle[:-1].split('[', 1)
    return n, dict(kv.split('=', 1) for kv in p.split(','))


def etat(nom, **p):
    nom = nom if ':' in nom else 'minecraft:' + nom
    return nom if not p else nom + '[' + ','.join(f'{k}={str(p[k]).lower()}' for k in sorted(p)) + ']'


class Atlas:
    def __init__(self, cote=4096):
        self.im = Image.new('RGBA', (cote, cote), (255, 0, 255, 255)); self.c = cote; self.x = self.y = self.h = 0
        self.t = {}; self.opaque = {}
        self.ajoute('blanc', Image.new('RGBA', (16, 16), (255, 255, 255, 255)))

    def ajoute(self, nom, im):
        if nom in self.t:
            return self.t[nom]
        im = im.convert('RGBA'); w, h = im.size
        # bord de 1 px recopié contre les fuites
        b = Image.new('RGBA', (w + 2, h + 2)); b.paste(im.resize((w + 2, h + 2), Image.NEAREST)); b.paste(im, (1, 1))
        if self.x + w + 2 > self.c:
            self.x = 0; self.y += self.h; self.h = 0
        self.im.paste(b, (self.x, self.y))
        self.t[nom] = (self.x + 1, self.y + 1, w, h); self.x += w + 2; self.h = max(self.h, h + 2)
        self.opaque[nom] = np.asarray(im)[..., 3].min() > 250
        return self.t[nom]

    def bloc(self, ref):
        ns, p = nsp(ref); k = ns + ':' + p
        if k in self.t:
            return k
        d = lire(ns, f'textures/{p}.png')
        if d is None:
            self.ajoute(k, Image.new('RGBA', (16, 16), (130, 130, 130, 255))); return k
        im = Image.open(io.BytesIO(d)).convert('RGBA')
        if lire(ns, f'textures/{p}.png.mcmeta') is not None or im.height > im.width and im.height % im.width == 0 and ns == 'minecraft':
            im = im.crop((0, 0, im.width, im.width))
        self.ajoute(k, im); return k

    def uv(self, k, u, v):  # u,v en 0..1, v vers le bas
        x, y, w, h = self.t[k]
        return (x + u * w) / self.c, 1 - (y + v * h) / self.c


def rotm(axe, deg):
    a = math.radians(deg); c, s = math.cos(a), math.sin(a)
    return np.array({'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]], 'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axe])


def coins(d, f, t):
    x0, y0, z0 = f; x1, y1, z1 = t
    # ordre : haut-gauche, bas-gauche, bas-droite, haut-droite vus de face
    return {'north': [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)],
            'south': [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
            'west': [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)],
            'east': [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)],
            'up': [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)],
            'down': [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)]}[d]


def uvdef(d, f, t):
    return {'north': (16 - t[0], 16 - t[1], 16 - f[0], 16 - f[1]), 'south': (f[0], 16 - t[1], t[0], 16 - f[1]),
            'west': (f[2], 16 - t[1], t[2], 16 - f[1]), 'east': (16 - t[2], 16 - t[1], 16 - f[2], 16 - f[1]),
            'up': (f[0], f[2], t[0], t[2]), 'down': (f[0], 16 - t[2], t[0], 16 - f[2])}[d]


LUMI = {'lantern': 6, 'soul_lantern': 6, 'glowstone': 6, 'sea_lantern': 6, 'shroomlight': 6, 'campfire': 4, 'lava': 6, 'candle': 4,
        'lanterne': 6, 'lanterne_suspendue': 6, 'lanterne_rue': 6, 'lustre_dore': 5, 'ochre_froglight': 6, 'magma_block': 2.0,
        'rune_lumineuse': 5, 'cristal_flottant': 4, 'soul_campfire': 4, 'soul_fire': 6, 'fire': 6}


class Modeles:
    def __init__(self, atlas):
        self.a = atlas; self.m = {}; self.q = {}; self.vides = set()

    def modele(self, ref):
        ns, p = nsp(ref); k = ns + ':' + p
        if k in self.m:
            return self.m[k]
        d = lire(ns, f'models/{p}.json')
        if d is None:
            r = {'textures': {}, 'elements': None}
        else:
            j = json.loads(d); par = self.modele(j['parent']) if 'parent' in j else {'textures': {}, 'elements': None}
            r = {'textures': {**par['textures'], **j.get('textures', {})}, 'elements': j.get('elements', par['elements'])}
        self.m[k] = r
        return r

    def tex(self, m, ref):
        n = 0
        while ref.startswith('#') and n < 10:
            ref = m['textures'].get(ref[1:], 'minecraft:block/stone'); n += 1
            if isinstance(ref, dict):
                ref = ref.get('sprite', 'minecraft:block/stone')
        return self.a.bloc(ref)

    def etat(self, cle):
        """-> (quads [pos4x3, uv4x2, cull|None, teinte, emission], plein?)"""
        if cle in self.q:
            return self.q[cle]
        nom, pr = parse(cle); ns, base = nsp(nom); quads = []; plein = False
        if nom in (AIR, 'minecraft:cave_air', 'minecraft:void_air', 'minecraft:light', 'minecraft:barrier', 'minecraft:structure_void'):
            self.q[cle] = ([], False); return self.q[cle]
        em = LUMI.get(base, 4 if base.endswith('candle') and pr.get('lit') == 'true' else 0)
        if base.endswith('candle') and pr.get('lit') != 'true': em = 0
        if base.endswith('campfire') and pr.get('lit') == 'false': em = 0
        if base in ('water', 'seagrass', 'tall_seagrass', 'kelp', 'kelp_plant', 'bubble_column'):
            k = self.a.bloc('minecraft:block/water_still'); h = 14 / 16
            quads.append((np.array(coins('up', (0, 0, 0), (1, h, 1)), float), [self.a.uv(k, *p) for p in ((0, 0), (0, 1), (1, 1), (1, 0))], 'up', (0.16, 0.42, 0.62), -1))
            self.q[cle] = (quads, False); return self.q[cle]
        bs = lire(ns, f'blockstates/{base}.json'); parts = []
        if bs is not None:
            bs = json.loads(bs)
            if 'variants' in bs:
                for cond, v in bs['variants'].items():
                    if cond == '' or all(pr.get(c.split('=')[0], c.split('=')[1]) == c.split('=')[1] for c in cond.split(',')):
                        parts.append(v[0] if isinstance(v, list) else v); break
            else:
                def ok(w):
                    if 'OR' in w: return any(ok(x) for x in w['OR'])
                    if 'AND' in w: return all(ok(x) for x in w['AND'])
                    return all(pr.get(k, 'false') in str(v).lower().split('|') for k, v in w.items())
                for p in bs['multipart']:
                    if 'when' not in p or ok(p['when']):
                        parts.append(p['apply'][0] if isinstance(p['apply'], list) else p['apply'])
        for v in parts:
            m = self.modele(v['model'])
            RX = rotm('y', -v.get('y', 0)) @ rotm('x', -v.get('x', 0))
            for e in m['elements'] or []:
                f, t = e['from'], e['to']
                for d, fa in e.get('faces', {}).items():
                    k = self.tex(m, fa['texture'])
                    P = np.array(coins(d, f, t), float)
                    if 'rotation' in e:
                        r = e['rotation']; o = np.array(r['origin'], float)
                        Q = P - o
                        if r.get('rescale'):
                            s = 1 / math.cos(math.radians(r['angle'])); S = np.array([s, s, s]); S['xyz'.index(r['axis'])] = 1; Q = Q * S
                        P = Q @ rotm(r['axis'], r['angle']).T + o
                    P = (P - 8) @ RX.T / 16 + 0.5
                    u0, v0, u1, v1 = fa.get('uv', uvdef(d, f, t))
                    UV = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
                    n = fa.get('rotation', 0) // 90; UV = UV[n:] + UV[:n]
                    UV = [self.a.uv(k, a / 16, b / 16) for a, b in UV]
                    cull = None
                    if 'cullface' in fa:
                        cd = fa['cullface']; cd = 'down' if cd == 'bottom' else 'up' if cd == 'top' else cd
                        cull = NOMD[tuple(int(round(c)) for c in RX @ np.array(DIRS[cd]))]
                    tint = (1, 1, 1)
                    if 'tintindex' in fa:
                        tint = FEUIL if 'leaves' in base or 'vine' in base else VERT
                    quads.append((P, UV, cull, tint, em))
                if len(m['elements']) == 1 and list(f) == [0, 0, 0] and list(t) == [16, 16, 16] and len(e['faces']) == 6:
                    plein = all(self.a.opaque[self.tex(m, fa['texture'])] for fa in e['faces'].values())
        if base == 'grass_block': plein = True
        if not quads: self.vides.add(cle)
        self.q[cle] = (quads, plein); return self.q[cle]


class Maillage:
    def __init__(self):
        self.a = Atlas(); self.mod = Modeles(self.a); self.P, self.U, self.C = [], [], []

    def quads(self, P, U, teinte=(1, 1, 1), em=0):
        P = np.asarray(P, np.float32).reshape(-1, 4, 3); n = len(P)
        self.P.append(P); self.U.append(np.broadcast_to(np.asarray(U, np.float32).reshape(-1, 4, 2), (n, 4, 2)))
        self.C.append(np.broadcast_to(np.array([*teinte, em], np.float32), (n, 4)))

    def blocs(self, A, cles, origine, garde=None):
        """A[y,z,x] indices -> cles. garde : masque booléen (coupe) ; hors du masque = air."""
        if garde is not None:
            A = np.where(garde, A, cles.index(AIR))
        used = np.unique(A); plein = np.zeros(len(cles), bool); Q = {}
        for i in used:
            Q[i], plein[i] = self.mod.etat(cles[i])
        op = np.pad(plein[A], 1, constant_values=False)
        ox, oy, oz = origine[0], origine[1], origine[2]
        H, D, W = A.shape; cache = {}
        eau = np.pad(np.isin(A, [i for i in used if 'water' in cles[i]]), 1)
        for n, (dx, dy, dz) in DIRS.items():
            cache[n] = ~op[1 + dy:1 + dy + H, 1 + dz:1 + dz + D, 1 + dx:1 + dx + W]
        cache['eau'] = ~eau[2:2 + H, 1:1 + D, 1:1 + W]
        tout = np.zeros_like(cache['up'])
        for n in DIRS: tout |= cache[n]
        idx = np.argsort(A.ravel(), kind='stable'); vals = A.ravel()[idx]
        bornes = np.searchsorted(vals, used, 'left'), np.searchsorted(vals, used, 'right')
        for i, a, b in zip(used, *bornes):
            if not Q[i]: continue
            f = idx[a:b]; f = f[tout.ravel()[f]]
            for P, U, cull, t, em in Q[i]:
                g = f if cull is None else f[cache[cull].ravel()[f]]
                if em == -1: g = g[cache['eau'].ravel()[g]]
                if not len(g): continue
                y, z, x = np.unravel_index(g, A.shape)
                base = np.stack([x + ox, y + oy, z + oz], 1).astype(np.float32)[:, None]
                self.quads(P.astype(np.float32)[None] + base, U, t, em)

    def boite(self, f, t, tex='blanc', uv=None, teinte=(1, 1, 1), em=0, M=None, o=(0, 0, 0)):
        """Boîte en blocs ; uv : dict face -> (u0,v0,u1,v1) en 0..1 ; M rotation 3x3 autour de o."""
        for d in DIRS:
            P = np.array(coins(d, f, t), float)
            if M is not None: P = (P - o) @ np.asarray(M).T + o
            u0, v0, u1, v1 = (uv or {}).get(d, (0, 0, 1, 1))
            self.quads(P, [self.a.uv(tex, *p) for p in ((u0, v0), (u0, v1), (u1, v1), (u1, v0))], teinte, em)

    def bbmodel(self, chemin, pos, rot=0, ech=1.0, lumi=()):
        """Pose un .bbmodel (cubes) ; pos = centre bas en blocs ; rot degrés autour de Y ; lumi = noms de cubes lumineux."""
        j = json.load(open(chemin, encoding='utf8')); T = []
        for i, t in enumerate(j['textures']):
            im = Image.open(io.BytesIO(base64.b64decode(t['source'].split(',', 1)[1]))); k = f'{os.path.basename(chemin)}#{i}'
            self.a.ajoute(k, im); T.append((k, t.get('uv_width') or j['resolution']['width'], t.get('uv_height') or j['resolution']['height'], t['name'].split('.')[0]))
        RY = rotm('y', rot)
        java = j['meta']['model_format'] == 'java_block'
        for e in j['elements']:
            if e.get('type', 'cube') != 'cube' or e.get('visibility') is False: continue
            inf = e.get('inflate', 0); f = [c - inf for c in e['from']]; t = [c + inf for c in e['to']]
            r = e.get('rotation', [0, 0, 0]); o = np.array(e.get('origin', [0, 0, 0]), float)
            M = rotm('z', r[2]) @ rotm('y', r[1]) @ rotm('x', r[0])
            for d, fa in e['faces'].items():
                if fa.get('texture') is None: continue
                k, tw, th, nomt = T[fa['texture']]
                P = (np.array(coins(d, f, t), float) - o) @ M.T + o
                if java: P = P - np.array([8, 0, 8])
                P = P / 16 * ech @ RY.T + np.array(pos)
                u0, v0, u1, v1 = fa['uv']; UV = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
                n = int(fa.get('rotation', 0)) // 90; UV = UV[n:] + UV[:n]
                self.quads(P, [self.a.uv(k, a / tw, b / th) for a, b in UV], em=.9 if any(l in e.get('name', '') for l in lumi) and '_or' not in e['name'] else 0)

    def skin(self, pos, rot=180, ref='minecraft:entity/player/wide/steve', ech=0.9375):
        """Un joueur debout (1,8 bloc) ; rot 0 = regarde le sud (+z)."""
        k = self.a.bloc(ref); RY = rotm('y', rot)
        def b(x, y, z, w, h, l, u, v):
            fa = {'east': (u, v + l, u + l, v + l + h), 'south': (u + l, v + l, u + l + w, v + l + h), 'west': (u + l + w, v + l, u + 2 * l + w, v + l + h),
                  'north': (u + 2 * l + w, v + l, u + 2 * l + 2 * w, v + l + h), 'up': (u + l, v, u + l + w, v + l), 'down': (u + l + w, v, u + l + 2 * w, v + l)}
            for d, q in fa.items():
                P = np.array(coins(d, (x, y, z), (x + w, y + h, z + l)), float) / 16 * ech @ RY.T + np.array(pos)
                u0, v0, u1, v1 = (c / 64 for c in q)
                self.quads(P, [self.a.uv(k, *p) for p in ((u0, v0), (u0, v1), (u1, v1), (u1, v0))])
        b(-4, 24, -4, 8, 8, 8, 0, 0); b(-4, 12, -2, 8, 12, 4, 16, 16); b(-8, 12, -2, 4, 12, 4, 40, 16); b(4, 12, -2, 4, 12, 4, 32, 48)
        b(-4, 0, -2, 4, 12, 4, 0, 16); b(0, 0, -2, 4, 12, 4, 16, 48)

    def ecrit(self, base):
        P = np.concatenate(self.P); U = np.concatenate(self.U); C = np.concatenate(self.C)
        np.savez(base + '.npz', P=P, U=U, C=C); h = 1
        while h < self.a.y + self.a.h: h *= 2
        im = self.a.im
        im.save(base + '.png'); print(os.path.basename(base), len(P), 'faces ; sans modèle :', sorted({parse(c)[0] for c in self.mod.vides}))
