"""Deux trônes (cubes + texture 2 px par unité) -> JSON lus par Blockbench, qui construit et enregistre les .bbmodel. 16 unités = 1 bloc, avant = nord (-z)."""
import json, math, os, random, sys
from PIL import Image
S = os.path.abspath(sys.argv[1]); random.seed(7)
C = 256
im = Image.new('RGBA', (C, C), (0, 0, 0, 255)); px = im.load()


def zone(x0, y0, w, h, f):
    for y in range(h):
        for x in range(w): px[x0 + x, y0 + y] = tuple(int(max(0, min(255, c))) for c in f(x, y)) + (255,)


def n(): return random.random() - .5
veines = [(random.randint(0, 95), random.uniform(-.5, .5)) for _ in range(5)]
def pierre(x, y):
    b = 40 + 16 * (1 - y / 192) + 7 * n()
    for a, p in veines:
        if abs((a + p * y) % 96 - x) < .6: b += 20
    if x % 32 == 0 or y % 48 == 0: b -= 12
    if x % 32 == 1 or y % 48 == 1: b += 9
    return b, b * .97, b * 1.14
def orx(x, y):
    k = 1 - .30 * (y / 192) + .10 * n() + (.16 if x % 16 in (1, 2) else 0) - (.18 if x % 16 == 15 else 0)
    return 233 * k, 180 * k, 76 * k
def velours(x, y):
    d = (x + y) % 16 in (0,) or (x - y) % 16 in (0,)
    k = .92 + .12 * n() - (.22 if d else 0) + (.55 if (x % 16 == 8 and y % 16 == 8) else 0)
    return 150 * k, 28 * k, 44 * k
def cristal(x, y):
    k = .8 + .35 * (((x * 3 + y) // 9) % 3) / 2 + .15 * n()
    return 226 * k, 52 * k, 50 * k
def sombre(x, y):
    b = 24 + 5 * n() + (7 if y % 24 == 1 else 0); return b * 1.05, b * .95, b * 1.15
Z = {'pierre': (0, 0, 96, 192), 'or': (96, 0, 48, 192), 'velours': (144, 0, 64, 96), 'sombre': (144, 96, 64, 96), 'cristal': (144, 192, 64, 64)}
F = {'pierre': pierre, 'or': orx, 'velours': velours, 'sombre': sombre, 'cristal': cristal}
for k, (x, y, w, h) in Z.items(): zone(x, y, w, h, F[k])
im.save(f'{S}/trone_materiaux.png')


class T:
    def __init__(self, nom): self.nom = nom; self.c = []
    def cube(self, g, nom, f, t, mat, rot=(0, 0, 0), o=None, mir=False):
        for s in ((1, -1) if mir else (1,)):
            F_, T_ = list(f), list(t); R = list(rot); O = list(o or (0, 0, 0))
            if s < 0: F_[0], T_[0] = -t[0], -f[0]; R[1] *= -1; R[2] *= -1; O[0] *= -1
            d = [T_[i] - F_[i] for i in range(3)]; uv = {}
            for face, (a, b) in {'north': (0, 1), 'south': (0, 1), 'east': (2, 1), 'west': (2, 1), 'up': (0, 2), 'down': (0, 2)}.items():
                x, y, w, h = Z[mat]; w, h = w / 2 - .25, h / 2 - .25
                fw, fh = min(d[a], w), min(d[b], h)
                ox = round((len(self.c) * 7) % max(1, w - fw + .01)); oy = 0 if b == 1 else 4 % max(1, h - fh + .01)
                uv[face] = [x / 2 + ox, y / 2 + oy, x / 2 + ox + fw, y / 2 + oy + fh]
            self.c.append(dict(g=g, n=nom + ('' if not mir else '_g' if s > 0 else '_d'), f=F_, t=T_, r=R, o=O, uv=uv))

    def lame(self, g, nom, pied, ang, L, w, d, z, mir=False, bord=True):
        """Lame plate à pointe : corps, trois ressauts, arête d'or au milieu."""
        x, y = pied; o = (x, y, z); r = (0, 0, -ang)
        for i, (k0, k1, kw) in enumerate(((0, .70, 1), (.70, .84, .72), (.84, .94, .44))):
            W = w * kw; self.cube(g, f'{nom}_{i}', (x - W / 2, y + L * k0, z - d / 2 * (1 - .12 * i)), (x + W / 2, y + L * k1, z + d / 2 * (1 - .12 * i)), 'pierre', r, o, mir)
            # épaule en biais : carré tourné de 45°
            s = W / math.sqrt(2) / 2; a = math.radians(ang); cx, cy = x + math.sin(a) * L * k1, y + math.cos(a) * L * k1
            self.cube(g, f'{nom}_biais_{i}', (cx - s, cy - s, z - d / 2 * (.97 - .12 * i)), (cx + s, cy + s, z + d / 2 * (.97 - .12 * i)), 'pierre' if i < 2 else 'or', (0, 0, -ang + 45), (cx, cy, z), mir)
        if bord:
            self.cube(g, nom + '_arete', (x - .9, y, z - d / 2 - .8), (x + .9, y + L * .93, z + d / 2 + .8), 'or', r, o, mir)
    def ecrit(self):
        json.dump(dict(nom=self.nom, cubes=self.c), open(f'{S}/{self.nom}.json', 'w')); print(self.nom, len(self.c), 'cubes')


# ---------------------------------------------------------------- 1. Les lames
t = T('trone_lames')
for i, (hx, z0, z1, y0, y1) in enumerate(((30, -30, 20, 0, 4), (25, -22, 19, 4, 8))):
    t.cube('socle', f'degre_{i}', (-hx, y0, z0), (hx, y1, z1), 'pierre'); t.cube('socle', f'filet_{i}', (-hx - .4, y1 - 1.7, z0 - .4), (hx + .4, y1 - .5, z1 + .4), 'or')
t.cube('assise', 'bloc', (-15, 8, -10), (15, 21, 13), 'pierre'); t.cube('assise', 'plinthe', (-16, 8, -11), (16, 10.5, 14), 'or')
t.cube('assise', 'coussin', (-11, 21, -9), (11, 24, 8), 'velours')
s = 9
t.cube('assise', 'losange_or', (-s / 2, 14.5 - s / 2, -11.2), (s / 2, 14.5 + s / 2, -9), 'or', (0, 0, 45), (0, 14.5, -10)); t.cube('assise', 'losange', (-2.6, 11.9, -12), (2.6, 17.1, -10), 'cristal', (0, 0, 45), (0, 14.5, -10))
# accoudoirs : deux proues
t.cube('accoudoirs', 'montant', (13, 8, -12), (20, 31, 12), 'pierre', mir=True)
t.cube('accoudoirs', 'proue', (16.5 - 3.5, 8, -12 - 3.5), (16.5 + 3.5, 31, -12 + 3.5), 'pierre', (0, 45, 0), (16.5, 8, -12), mir=True)
t.cube('accoudoirs', 'dessus', (12.2, 31, -13), (20.8, 33.5, 12), 'or', mir=True)
t.cube('accoudoirs', 'dessus_proue', (16.5 - 4.2, 31.02, -13 - 4.2), (16.5 + 4.2, 33.48, -13 + 4.2), 'or', (0, 45, 0), (16.5, 31, -13), mir=True)
t.lame('accoudoirs', 'eperon', (19, 9), 14, 34, 7, 4, -2, mir=True)
# dossier : sept lames en éventail
t.cube('dossier', 'noyau', (-13, 20, 8), (13, 54, 14), 'pierre'); t.cube('dossier', 'velours', (-9, 24, 7), (9, 50, 9), 'velours')
t.cube('dossier', 'velours_biais', (-6.36, 50 - 6.36, 7.05), (6.36, 50 + 6.36, 8.9), 'velours', (0, 0, 45), (0, 50, 8))
t.lame('dossier', 'lame_0', (0, 30), 0, 92, 12, 6, 12.5)
t.lame('dossier', 'lame_1', (6, 28), 10, 78, 11, 5, 13.5, mir=True)
t.lame('dossier', 'lame_2', (10, 25), 22, 64, 10, 4.5, 14.5, mir=True)
t.lame('dossier', 'lame_3', (13, 21), 36, 48, 9, 4, 15.5, mir=True)
t.cube('dossier', 'joyau_or', (-6.2, 66 - 6.2, 8), (6.2, 66 + 6.2, 17), 'or', (0, 0, 45), (0, 66, 12)); t.cube('dossier', 'joyau', (-4, 62, 7), (4, 70, 18), 'cristal', (0, 0, 45), (0, 66, 12))
# dos : contrefort et nervures
t.cube('dos', 'contrefort', (-6, 8, 14), (6, 52, 19), 'pierre'); t.cube('dos', 'contrefort_or', (-1.2, 8, 18.8), (1.2, 52, 19.8), 'or')
t.cube('dos', 'contrefort_biais', (-4.24, 52 - 4.24, 14.1), (4.24, 52 + 4.24, 18.9), 'pierre', (0, 0, 45), (0, 52, 16))
t.cube('dos', 'ceinture', (-17, 26, 13), (17, 30, 18.5), 'or')
t.ecrit()

# ---------------------------------------------------------------- 2. La faille
t = T('trone_faille')
t.cube('socle', 'degre_0', (-32, 0, -28), (32, 5, 20), 'pierre'); t.cube('socle', 'degre_1', (-26, 5, -20), (26, 9, 19), 'sombre')
for dz in (-28,): t.cube('socle', 'nez', (-22.6, .02, dz - 22.6 + 14), (22.6, 4.98, dz + 22.6 + 14), 'pierre', (0, 45, 0), (0, 0, dz + 14))
t.cube('assise', 'bloc', (-14, 9, -11), (14, 22, 10), 'sombre'); t.cube('assise', 'nez', (-14, 19, -12.5), (14, 22.2, -10), 'or'); t.cube('assise', 'coussin', (-11, 22, -10), (11, 24.5, 8), 'velours')
for k, (h, z0) in enumerate(((36, -14), (30, -20))):
    t.cube('accoudoirs', f'dalle_{k}', (14 + k * 5, 9 if k == 0 else 5, z0), (19 + k * 5, h, 12), 'pierre' if k == 0 else 'sombre', mir=True)
    w = 5 / math.sqrt(2) / 2; t.cube('accoudoirs', f'tranchant_{k}', (16.5 + k * 5 - w, 9 if k == 0 else 5, z0 - w), (16.5 + k * 5 + w, h - .05, z0 + w), 'or' if k == 0 else 'pierre', (0, 45, 0), (16.5 + k * 5, 0, z0), mir=True)
    t.cube('accoudoirs', f'chant_{k}', (13.8 + k * 5, h, z0 + 1), (19.2 + k * 5, h + 1.4, 12), 'or', mir=True)
# dossier : deux dalles taillées en biseau, une faille lumineuse
def dalle(g, x0, x1, y0, y1, z0, z1, biseau, mat, k=0):
    t.cube(g, f'dalle{k}', (x0, y0, z0), (x1, y1, z1), mat, mir=True)
    L = x1 - x0; N = 6
    for i in range(N):   # biseau en gradins fins : la pointe est du côté extérieur
        a = x0 + L * i / N; t.cube(g, f'biseau{k}_{i}', (a, y1 + biseau * i / N, z0), (x1, y1 + biseau * (i + 1) / N, z1), mat, mir=True)
    # la taille : une arête continue, en biais, qui couvre les gradins
    LL = math.hypot(L, biseau); ang = math.degrees(math.atan2(biseau, L)); mx, my = (x0 + x1) / 2, y1 + biseau / 2 + biseau / N / 2
    t.cube(g, f'taille{k}', (mx - LL / 2 - 1.5, my - 2.5, z0 + .05), (mx + LL / 2 + 1, my, z1 - .05), mat, (0, 0, ang), (mx, my, 0), True)
    t.cube(g, f'chant{k}', (mx - LL / 2 - 2, my, z0 - .5), (mx + LL / 2 + 1.6, my + 1.7, z1 + .5), 'or', (0, 0, ang), (mx, my, 0), True)
dalle('dossier', 3.2, 17, 9, 74, 8, 15, 40, 'pierre', 0)
dalle('dossier', 17, 27, 5, 46, 10, 16, 24, 'sombre', 1)
t.cube('dossier', 'faille', (-2.1, 24, 10), (2.1, 72, 13), 'cristal'); t.cube('dossier', 'faille_pointe', (-1.5, 72 - 1.5, 10.2), (1.5, 72 + 1.5, 12.8), 'cristal', (0, 0, 45), (0, 72, 11.5))
t.cube('dossier', 'levre', (2.1, 9, 7.4), (3.4, 74.5, 15.6), 'or', mir=True)
t.cube('dossier', 'velours', (3.4, 25, 6.6), (11, 50, 8.4), 'velours', mir=True)
# la rosace de l'Empire (étoile à huit branches dans un anneau), devant la faille
cy = 62
for i in range(16):
    a = i * 22.5; r = 10.2; x, y = math.sin(math.radians(a)) * r, cy + math.cos(math.radians(a)) * r
    t.cube('rosace', f'anneau_{i}', (x - 2.2, y - 1, 5.2), (x + 2.2, y + 1, 7.9), 'or', (0, 0, -a), (x, y, 6))
for i in range(4): t.cube('rosace', f'branche_{i}', (-1.1, cy - 8.8, 5.6), (1.1, cy + 8.8, 7.4 + i * .04), 'or', (0, 0, i * 45), (0, cy, 6))
t.cube('rosace', 'coeur', (-2.4, cy - 2.4, 4.6), (2.4, cy + 2.4, 7.6), 'cristal', (0, 0, 45), (0, cy, 6))
t.cube('dos', 'pilier', (4, 5, 15), (9, 66, 19), 'sombre', mir=True); t.cube('dos', 'pilier_or', (3.6, 66, 14.9), (9.4, 67.5, 19.4), 'or', mir=True)
for y in (20, 42, 64): t.cube('dos', f'agrafe_{y}', (-10, y, 14.5), (10, y + 3, 19.6), 'or')
t.ecrit()
