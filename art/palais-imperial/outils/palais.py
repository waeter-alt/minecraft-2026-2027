"""Le palais en blocs : trois silhouettes (lame, couronne, porte) et un seul intérieur. Repère local x 0..99, z 0..59 (sud = 59), y absolu."""
import math, numpy as np
from blocs3d import etat, parse, AIR

Y0, H = 84, 200
I = 'interregne:'
MIR = {'east': 'west', 'west': 'east', 'left': 'right', 'right': 'left', 'inner_left': 'inner_right', 'inner_right': 'inner_left', 'outer_left': 'outer_right', 'outer_right': 'outer_left'}


def bruit(x, y, z, s=0):
    n = (x * 73856093 ^ y * 19349663 ^ z * 83492791 ^ s * 2654435761) & 0xffffffff
    for _ in range(2): n = ((n ^ (n >> 16)) * 0x45d9f3b) & 0xffffffff
    return ((n ^ (n >> 16)) & 0xffff) / 65535


def melange(*parts):
    def f(x, y, z):
        r = bruit(min(x, 99 - x), y, z)
        for p, m in parts:
            if r < p: return m
            r -= p
        return parts[0][1]
    return f


MUR = melange((.80, 'minecraft:deepslate_bricks'), (.08, 'minecraft:cracked_deepslate_bricks'), (.12, 'minecraft:polished_deepslate'))
PIED = melange((.6, 'minecraft:polished_blackstone_bricks'), (.25, I + 'pierre_noire'), (.15, 'minecraft:cracked_polished_blackstone_bricks'))
NERV = melange((.8, 'minecraft:tuff_bricks'), (.2, 'minecraft:polished_tuff'))
NOIR = melange((1, 'minecraft:polished_blackstone'))
TOIT = melange((1, I + 'tuile_ardoise'))
FIN = melange((1, 'minecraft:deepslate_tiles'))
OR = 'minecraft:gold_block'
ROUGE = I + 'vitrail_rouge'; VOR = I + 'vitrail_or'
MURET = etat('deepslate_brick_wall', up='true', north='none', south='none', east='none', west='none', waterlogged='false')
POINTE = etat('lightning_rod', facing='up', powered='false', waterlogged='false')


def esc(b, f, haut=False, s='straight'):
    return etat(b, facing=f, half='top' if haut else 'bottom', shape=s, waterlogged='false')


def dalle(b, haut=False):
    return etat(b, type='top' if haut else 'bottom', waterlogged='false')


class Palais:
    def __init__(self):
        self.cles = [AIR]; self.ix = {AIR: 0}; self.A = np.zeros((H, 60, 100), np.int32); self.sym = True; self.tissus = []

    def id(self, s):
        if s not in self.ix: self.ix[s] = len(self.cles); self.cles.append(s)
        return self.ix[s]

    def miroir(self, s):
        n, p = parse(s)
        if not p: return s
        q = {k: MIR.get(v, v) for k, v in p.items()}
        if 'east' in p and 'west' in p: q['east'], q['west'] = p['west'], p['east']
        return etat(n, **q)

    def put(self, x, y, z, s, vide=False):
        if callable(s): s = s(x, y, z)
        for xx, ss in ((x, s), (99 - x, self.miroir(s))) if self.sym else ((x, s),):
            if 0 <= xx < 100 and 0 <= z < 60 and 0 <= y - Y0 < H and not (vide and self.A[y - Y0, z, xx]): self.A[y - Y0, z, xx] = self.id(ss)

    def get(self, x, y, z):
        return self.cles[self.A[y - Y0, z, x]] if 0 <= x < 100 and 0 <= z < 60 and 0 <= y - Y0 < H else AIR

    def box(self, x0, x1, y0, y1, z0, z1, s, vide=False):
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1): self.put(x, y, z, s, vide)

    def tour(self, x0, x1, z0, z1, y0, y1, retrait=lambda y: 0, mat=MUR, nerv=0, coin=0, pointe=None, ep=2, saillie=1, dessus=True, nm=NERV):
        """Tour carrée effilée : retrait(y) de chaque côté ; nerv = pas des nervures saillantes ; coin = angles abattus."""
        prec = None
        for y in range(y0, y1 + 1):
            r = retrait(y); a, b, c, d = x0 + r, x1 - r, z0 + r, z1 - r
            if a > b or c > d: break
            suiv = retrait(y + 1) if y < y1 else 99
            for z in range(c, d + 1):
                for x in range(a, b + 1):
                    m = min(x - a, b - x) + min(z - c, d - z)
                    if m < coin: continue
                    bord = min(x - a, b - x, z - c, d - z)
                    if bord < max(ep, suiv - r + 1) or m < coin + ep: self.put(x, y, z, mat)
            if nerv and b - a > 2:
                for t, (lo, hi) in (('x', (a, b)), ('z', (c, d))):
                    L = hi - lo; mil = (lo + hi) / 2
                    for k in range(lo, hi + 1):
                        dm = abs(k - mil); e = min(k - lo, hi - k)
                        if e < coin and coin: continue
                        if not (e == 0 or (int(dm) % nerv == (nerv // 2))): continue
                        for s in range(1, saillie + 1):
                            fin = suiv > r or y == y1
                            bl = MURET if fin else nm
                            if t == 'x':
                                for zz in (c - s, d + s): self.put(k, y, zz, bl, True)
                            else:
                                for xx in (a - s, b + s): self.put(xx, y, k, bl, True)
            prec = r

    def fleche(self, x0, x1, z0, z1, y0, y1, mat=TOIT, or_=True, exp=1.0):
        n = min(x1 - x0, z1 - z0) / 2
        self.tour(x0, x1, z0, z1, y0, y1, lambda y: int(min(n, (n + .99) * ((y - y0) / (y1 - y0)) ** exp)), mat, ep=2)
        cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
        for x in {cx, x0 + x1 - cx}:
            for z in {cz, z0 + z1 - cz}:
                self.put(x, y1 + 1, z, MURET)
                self.put(x, y1 + 2, z, OR if or_ else MURET); self.put(x, y1 + 3, z, POINTE)

    def pinacle(self, x, z, y0, h, mat=NERV):
        self.put(x, y0, z, mat)
        for y in range(y0 + 1, y0 + h): self.put(x, y, z, mat if y < y0 + h // 2 else MURET)
        self.put(x, y0 + h, z, POINTE)

    def fente_s(self, x0, x1, y0, y1, z, verre=ROUGE, prof=1, pointe=True, cadre=NERV, recul=1, dirz=1):
        """Baie verticale percée dans un mur nord/sud (z = face extérieure, dirz = +1 si elle regarde le sud)."""
        l = x1 - x0 + 1
        for x in range(x0 - 1, x1 + 2):
            for y in range(y0 - 1, y1 + 1 + (l + 1) // 2 + 1):
                e = min(x - x0, x1 - x)
                top = y1 + (min(e, 9) if pointe else 0)
                dedans = 0 <= e and y0 <= y <= top
                if dedans:
                    for k in range(recul): self.put(x, y, z - k * dirz, AIR)
                    v = verre(x, y) if callable(verre) else verre
                    self.put(x, y, z - recul * dirz, v)
                    for k in range(recul + 1, prof + 1): self.put(x, y, z - k * dirz, AIR)
                elif cadre and y <= top + 1 + (1 if e < 0 else 0): self.put(x, y, z, cadre)

    def fente_x(self, z0, z1, y0, y1, x, verre=ROUGE, prof=1, cadre=NERV, recul=1):
        """Baie dans un mur ouest (x = face extérieure) ; l'est suit par symétrie."""
        for z in range(z0 - 1, z1 + 2):
            for y in range(y0 - 1, y1 + 4):
                e = min(z - z0, z1 - z); top = y1 + e
                if e >= 0 and y0 <= y <= top:
                    for k in range(recul): self.put(x + k, y, z, AIR)
                    self.put(x + recul, y, z, verre)
                    for k in range(recul + 1, prof + 1): self.put(x + k, y, z, AIR)
                elif cadre and y <= top + 1 + (1 if e < 0 else 0): self.put(x, y, z, cadre)

    # ------------------------------------------------------------- commun

    def sol(self):
        for x in range(50):
            for z in range(60):
                self.put(x, 99, z, 'minecraft:deepslate_bricks')
                bord = min(x, z, 59 - z)
                axe = 44 <= x
                m = I + 'pierre_noire' if bord == 0 or (axe and x == 44) else 'minecraft:polished_deepslate' if axe else ('minecraft:deepslate_tiles' if (x // 3 + z // 3) % 2 else 'minecraft:deepslate_bricks')
                self.put(x, 100, z, m)

    def brasero(self, x, z, y=101, h=3):
        for k in range(h): self.put(x, y + k, z, 'minecraft:polished_blackstone' if k == 0 else MURET)
        self.put(x, y + h, z, 'minecraft:chiseled_polished_blackstone')
        self.put(x, y + h + 1, z, etat('campfire', facing='north', lit='true', signal_fire='false', waterlogged='false'))

    def corps(self, haut=146, avant=130, nerv=4):
        """Le volume qui contient les cinq salles : x 28..71 ; nef z 10..46 (haut) ; avant-corps z 45..58 ; chevet z 0..11."""
        def mat(x, y, z): return PIED(x, y, z) if y < 110 else MUR(x, y, z)
        self.tour(28, 71, 10, 46, 101, haut, mat=mat, nerv=nerv)
        self.tour(28, 71, 45, 58, 101, avant, mat=mat, nerv=0)
        self.tour(36, 63, 1, 11, 101, 116, mat=mat, nerv=nerv)
        self.box(28, 49, haut, haut, 10, 46, FIN); self.box(28, 49, avant, avant, 45, 58, FIN); self.box(36, 49, 116, 116, 1, 11, FIN)

    def avant_corps(self, y1, pas=4, z=58):
        """Contreforts en ressauts sur le mur bas de la façade, de part et d'autre du portail."""
        for x in range(28, 42, pas):
            for y in range(101, y1 + 1):
                self.put(x, y, z + 1, PIED if y < 108 else NERV, True)
            self.put(x, y1 + 1, z + 1, esc('deepslate_brick_stairs', 'north'))
        for x in range(28, 50): self.put(x, y1 - 1, z, 'minecraft:chiseled_deepslate')
        for x in range(28, 50):
            if x % 2: self.put(x, y1 + 1, z, MUR); self.put(x, y1 + 2, z, dalle('deepslate_brick_slab'))

    def portail(self, z=58, h=11, demi=4):
        """Porte en ogive, 2 × demi de large, sur l'axe."""
        for x in range(50 - demi - 2, 50):
            for y in range(101, 103 + h + demi + 3):
                e = x - (50 - demi); top = 102 + h + e
                if e >= 0 and y <= top:
                    for zz in range(z - 3, 60): self.put(x, y, zz, AIR)
                elif y <= top + 2 + (2 if e < 0 else 0):
                    self.put(x, y, z, NERV if e < -1 or y > top + 1 else 'minecraft:chiseled_deepslate')
                    if e == -1 or y == top + 1: self.put(x, y, z + 1, NERV)
        for x in range(50 - demi, 50):
            self.put(x, 101, z + 1, esc('polished_blackstone_stairs', 'north')); self.put(x, 101, z, 'minecraft:polished_blackstone')
            self.put(x, 102, z, esc('polished_blackstone_stairs', 'north'))
            for zz in (z - 1,): self.put(x, 101, zz, 'minecraft:polished_blackstone'); self.put(x, 102, zz, 'minecraft:polished_blackstone')

    # ------------------------------------------------------------- intérieur

    def interieur(self, vitraux=True, verriere=True, gradin=False):
        F, a = 102, 103
        dal = lambda x, y, z: 'minecraft:polished_deepslate' if (min(x, 99 - x) + z) % 2 else 'minecraft:deepslate_tiles'
        mi = lambda x, y, z: PIED(x, y, z) if y < 108 else MUR(x, y, z)
        # masses pleines puis évidées
        self.box(28, 49, 84, F, 1, 58, MUR, True)
        # --- salle du trône x30..69 z12..44, voûte
        self.box(28, 49, F, 146, 10, 44, mi, True); self.box(30, 49, F, 146, 45, 46, mi); self.box(36, 49, F, 116, 1, 11, mi, True); self.box(30, 49, F, 146, 10, 11, mi)
        for z in range(12, 45):
            for x in range(30, 50):
                h = 128 + int(14 * math.sqrt(max(0, 1 - ((49.5 - x) / 20.5) ** 2)))
                for y in range(a, h + 1): self.put(x, y, z, AIR)
                nervure = z in (16, 24, 32, 40)
                if nervure: self.put(x, h, z, NERV); self.put(x, h - 1, z, NERV) if x < 44 else None
                self.put(x, F, z, dal)
        for z in (16, 24, 32, 40):
            for y in range(a, 129): self.put(30, y, z, NERV)
            self.put(30, a, z + 1, NERV); self.put(30, a, z - 1, NERV); self.put(31, a, z, NERV)
        # tapis et estrade
        for z in range(19, 45):
            for x in (47, 48, 49): self.put(x, a, z, etat(('yellow' if x == 47 else 'red') + '_carpet'))
        for k, (x0, z1) in enumerate(((40, 18), (43, 16), (47, 15))):
            self.box(x0, 49, a + k, a + k, 12, z1, 'minecraft:polished_blackstone' if k < 2 else 'minecraft:chiseled_polished_blackstone')
            for x in range(x0, 50): self.put(x, a + k, z1, esc('polished_blackstone_stairs', 'north'))
            for z in range(12, z1): self.put(x0, a + k, z, esc('polished_blackstone_stairs', 'east'))
        for z in range(12, 19):
            for x in (48, 49):
                y = a + (3 if z < 15 else 2 if z < 16 else 1)
                if z not in (15, 16, 18): self.put(x, y, z, 'minecraft:red_carpet')
        if gradin:   # le degré des stèles, de part et d'autre du trône
            self.box(32, 46, a, a + 1, 12, 14, 'minecraft:polished_blackstone'); self.box(32, 46, a + 2, a + 4, 12, 14, AIR)
            for x in range(32, 47): self.put(x, a + 1, 14, esc('polished_blackstone_stairs', 'north'))
        # anneau : huit piliers, trois hauteurs
        for px, pz, h in ((36, 41, 14), (33, 35, 17), (33, 27, 20), (36, 21, 23)):
            for x in range(px - 1, px + 2):
                for z in range(pz - 1, pz + 2):
                    c = x != px and z != pz
                    for y in range(a, a + h): self.put(x, y, z, (NOIR if c else 'minecraft:chiseled_deepslate' if (y - a) % 6 == 5 else NERV))
                    self.put(x, a + h, z, 'minecraft:polished_blackstone' if not c else MURET)
            for d, (dx, dz) in {'west': (2, 0), 'east': (-2, 0), 'north': (0, 2), 'south': (0, -2)}.items():
                for t in (-1, 0, 1):
                    x, z = px + dx + (t if dx == 0 else 0), pz + dz + (t if dz == 0 else 0)
                    self.put(x, a, z, esc('polished_blackstone_stairs', d))
                    self.put(x, a + h, z, esc('polished_blackstone_stairs', d, True))
            self.put(px, a + h + 1, pz, dalle('polished_blackstone_slab'))
            for dx, dz in ((1, 1), (1, -1), (-1, 1), (-1, -1)): self.put(px + dx, a + h + 1, pz + dz, MURET); self.put(px + dx, a + h + 2, pz + dz, etat('lightning_rod', facing='up', powered='false', waterlogged='false'))
        # baies latérales, étroites et hautes ; grande verrière au-dessus du trône
        if vitraux:
            for z in (20, 28, 36):
                for y in range(110, 127):
                    for zz in (z - 1, z, z + 1):
                        if y > 124 and zz != z: continue
                        self.put(30, y, zz, AIR); self.put(29, y, zz, ROUGE if zz != z else VOR); self.put(28, y, zz, AIR); self.put(27, y, zz, AIR)
        for x in range(44 if verriere else 50, 50):
            top = 131 + (x - 44)
            for y in range(118, top + 1):
                self.put(x, y, 11, AIR); self.put(x, y, 10, (NERV if x == 46 or y in (124, 130) else VOR if x == 49 else ROUGE)); self.put(x, y, 9, AIR)
        # lanternes suspendues, braseros
        for x, z in ((42, 24), (42, 31), (42, 38)):
            self.put(x, 129 if False else 118, z, etat('soul_lantern' if False else 'lantern', hanging='true', waterlogged='false'))
            for y in range(119, 142):
                if self.get(x, y, z) == AIR: self.put(x, y, z, etat('chain', axis='y', waterlogged='false'))
        for x, z in ((41, 20), (32, 43)): self.brasero(x, z, a, 2)
        # --- hall x30..69 z47..56, porte vers la salle du trône
        self.box(30, 49, a, 114, 47, 55, AIR); self.box(30, 49, F, F, 47, 56, dal)
        for x in range(45, 50):
            for z in (45, 46):
                for y in range(a, a + 8 + (x - 45)): self.put(x, y, z, AIR)
            for z in range(45, 57):
                if x >= 47: self.put(x, a, z, etat(('yellow' if x == 47 else 'red') + '_carpet'))
        for x in (31, 38):
            self.put(x, 113, 53, etat('lantern', hanging='true', waterlogged='false')); self.put(x, 114, 53, etat('chain', axis='y', waterlogged='false'))
        for x in (36, 43):
            for y in range(a, 115): self.put(x, y, 55, NERV)
        # --- salle des Intendants au-dessus du hall
        pl = 'minecraft:dark_oak_planks'
        self.box(30, 49, 115, 116, 47, 55, pl); self.box(30, 49, 117, 127, 47, 55, AIR)
        for x in range(30, 50, 5): self.box(x, x, 127, 127, 47, 55, etat('stripped_dark_oak_log', axis='z'))
        for x in range(41, 50):  # loge sur la salle du trône
            for z in (45, 46):
                for y in range(117, 123 + min(3, x - 41)): self.put(x, y, z, AIR)
            self.put(x, 116, 45, 'minecraft:polished_blackstone'); self.put(x, 116, 46, pl)
            self.put(x, 117, 45, etat('polished_blackstone_wall', up='true' if x % 3 == 0 else 'false', east='low', west='low', north='none', south='none', waterlogged='false'))
        for x in range(43, 50):  # table de cartes 14 x 4
            for z in range(51, 55):
                self.put(x, 117, z, 'minecraft:dark_oak_planks')
                c = bruit(x // 2, 0, z // 2, 5)
                self.put(x, 118, z, etat(('blue' if c < .3 else 'lime' if c < .6 else 'green' if c < .85 else 'brown') + '_carpet'))
        self.box(30, 30, 117, 120, 51, 54, 'minecraft:bookshelf')
        for x in (36, 41): self.put(x, 125, 52, etat('lantern', hanging='true', waterlogged='false')); self.put(x, 126, 52, etat('chain', axis='y', waterlogged='false'))
        # --- Trésor sous la salle du trône : x38..61 z20..41, sol 89
        self.box(38, 49, 90, 99, 20, 41, AIR); self.box(38, 49, 89, 89, 20, 41, 'minecraft:polished_blackstone_bricks')
        for x in (38, 45):
            for z in (20, 27, 34, 41):
                if x == 38 or z in (20, 41): self.box(x, x, 90, 99, z, z, NERV)
        for x in range(43, 50):
            for z in range(24, 38):
                n = min(x - 43, z - 24, 37 - z)
                hh = 1 if n < 2 else 2 if n < 4 else 3
                for y in range(90, 90 + hh): self.put(x, y, z, OR if (y < 89 + hh or n % 2 == 0) else 'minecraft:raw_gold_block')
        for x, z in ((40, 23), (40, 38), (40, 31)): self.put(x, 98, z, etat('lantern', hanging='true', waterlogged='false')); self.put(x, 99, z, etat('chain', axis='y', waterlogged='false'))
        # --- chambre secrète x40..59 z2..9
        self.box(40, 49, a, 111, 2, 9, AIR); self.box(40, 49, F, F, 2, 9, 'minecraft:dark_oak_planks')
        self.box(43, 49, a, a, 3, 8, 'minecraft:red_carpet')
        for x in (48, 49):
            for z in (2, 3, 4): self.put(x, a, z, 'minecraft:red_wool' if z > 2 else 'minecraft:white_wool')
            for y in range(a, a + 5): self.put(x, y, 1, 'minecraft:dark_oak_planks')
            for z in (2, 3, 4): self.put(x, a + 5, z, 'minecraft:red_wool')
        for z in (2, 4):
            for y in range(a, a + 5): self.put(47, y, z, etat('dark_oak_fence', north='false', south='false', east='false', west='false', waterlogged='false'))
            self.put(47, a + 5, z, 'minecraft:red_wool')
        self.put(47, a + 5, 3, 'minecraft:red_wool'); self.put(41, a, 3, 'minecraft:bookshelf'); self.put(41, a + 1, 3, etat('lantern', hanging='false', waterlogged='false'))
        # asymétries : les deux escaliers, le passage, la porte à sens unique
        self.sym = False
        for k in range(13):
            x = 33 + k                                   # monte vers l'est jusqu'à l'axe : Intendants
            for z in (47, 48, 49):
                for y in range(a, a + k): self.put(x, y, z, NERV if z == 49 and y == a + k - 1 else MUR)
                self.put(x, a + k, z, esc('polished_blackstone_stairs', 'east'))
                for y in range(a + k + 1, min(a + k + 5, 118)): self.put(x, y, z, AIR)
            x = 66 - k                                   # descend vers l'ouest jusqu'à l'axe : Trésor
            for z in (47, 48, 49):
                self.put(x, F - k, z, esc('polished_blackstone_stairs', 'east'))
                for y in range(F - k + 1, F - k + 5):
                    if y <= F: self.put(x, y, z, AIR)
            if k < 6: self.put(x, a, 50, etat('polished_blackstone_wall', up='true' if k % 5 == 0 else 'false', east='low', west='low', north='none', south='none', waterlogged='false'))
        for z in (47, 48, 49): self.put(60, a, z, etat('polished_blackstone_wall', up='true' if z == 48 else 'false', east='none', west='none', north='low', south='low', waterlogged='false'))
        for x in range(39, 45): self.put(x, 117, 50, etat('dark_oak_fence', east='true', west='true', north='false', south='false', waterlogged='false'))
        self.box(48, 53, 90, 94, 42, 49, AIR); self.box(48, 53, 89, 89, 42, 49, 'minecraft:polished_blackstone_bricks')
        self.put(48, 93, 45, etat('lantern', hanging='true', waterlogged='false')); self.put(48, 94, 45, etat('chain', axis='y', waterlogged='false'))
        for k in range(13):                              # passage secret : du Trésor à la chambre
            z = 18 - k
            for x in (42, 43):
                self.put(x, 90 + k, z, esc('deepslate_brick_stairs', 'north'))
                for y in range(91 + k, 95 + k): self.put(x, y, z, AIR)
        for x in (42, 43):
            for y in (90, 91, 92): self.put(x, y, 19, AIR)
        for y in (a, a + 1, a + 2):
            self.put(57, y, 10, AIR); self.put(56, y, 10, AIR)
        self.sym = True

    def coffre(self): return (57.5, 103, 4.5)


# =================================================================== les trois silhouettes

def lame():
    """A. Une seule lame : le donjon monte par retraits jusqu'à une aiguille ; arcs-boutants et contreforts en pointes."""
    p = Palais(); p.sol(); p.corps(146, 132)
    # façade : deux tours-contreforts qui encadrent une fente haute
    p.tour(30, 39, 48, 57, 101, 164, lambda y: 0 if y < 132 else 1 if y < 150 else 2, nerv=4)
    p.fleche(32, 37, 50, 55, 165, 192)
    p.tour(40, 59, 47, 57, 101, 156, lambda y: 0, nerv=0)
    for k, y in enumerate(range(157, 171)):
        for x in range(40 + k * 10 // 14, 50): p.box(x, x, y, y, 48, 56, TOIT)
    # donjon
    p.tour(32, 67, 12, 44, 146, 176, lambda y: 0 if y < 172 else 1, nerv=5)
    p.tour(36, 63, 15, 41, 176, 200, lambda y: 0 if y < 196 else 1, nerv=5)
    p.tour(40, 59, 19, 37, 200, 220, lambda y: 0 if y < 217 else 1, nerv=4)
    p.fleche(42, 57, 21, 35, 221, 270, exp=.8)
    for (x, z, y, h) in ((32, 12, 176, 15), (32, 44, 176, 15), (36, 15, 200, 13), (36, 41, 200, 13), (40, 19, 220, 10), (40, 37, 220, 10)):
        p.tour(x - 1, x + 1, z - 1, z + 1, y - 14, y + h // 2); p.fleche(x - 1, x + 1, z - 1, z + 1, y + h // 2 + 1, y + h)
    # contreforts isolés et arcs-boutants
    for z in (14, 28, 42):
        p.tour(10, 15, z - 2, z + 3, 101, 134, lambda y: 0 if y < 112 else 1 if y < 126 else 1, nerv=3)
        p.fleche(11, 14, z - 1, z + 2, 135, 154)
        for x in range(15, 29):
            y = 124 + int(18 * ((x - 15) / 13) ** .8)
            for zz in (z, z + 1): p.box(x, x, y - 1, y + 1, zz, zz, NERV)
        for x in range(4, 11):
            y = 104 + int(20 * ((x - 4) / 6) ** .9)
            for zz in (z, z + 1): p.box(x, x, 101, y, zz, zz, MUR); p.put(x, y + 1, zz, dalle('deepslate_brick_slab'))
    # chevet
    for x, z in ((37, 1), (44, 1)):
        p.tour(x - 1, x + 1, z, z + 2, 101, 124); p.fleche(x - 1, x + 1, z, z + 2, 125, 136)
    # baies
    p.fente_s(46, 53, 118, 144, 57, lambda x, y: NERV(x, y, 0) if y % 7 == 0 else (VOR if abs(x - 49.5) < 1 else ROUGE), prof=1)
    for z in (20, 28, 36): p.fente_x(z - 1, z + 1, 112, 126, 28, prof=1)
    for y0, z in ((181, 41), (152, 44)):
        for x in ((41, 45) if y0 == 181 else (37, 43)): p.fente_s(x, x, y0, y0 + 12, z)
        for x in ((41, 45) if y0 == 181 else (37, 43)): p.fente_s(x, x, y0, y0 + 12, 15 if y0 == 181 else 12, dirz=-1)
    for z in (22, 28, 34): p.fente_x(z, z, 152, 166, 32); p.fente_x(z, z, 181, 192, 36)
    p.fente_s(48, 51, 204, 212, 37); p.fente_s(48, 51, 204, 212, 19, dirz=-1)
    p.avant_corps(132); p.portail()
    p.brasero(42, 59); p.tissus += [(35.5, 129, 58.6, 4, 16), (64.5, 129, 58.6, 4, 16)]
    p.haut = 273; return p


def couronne():
    """B. Une couronne : huit lames de même hauteur autour d'un centre laissé vide."""
    p = Palais(); p.sol(); p.corps(146, 130, nerv=5)
    # le fût : enceinte haute entre les lames, plus basse que leurs pointes
    for z in range(6, 56):
        pass
    for x in range(24, 50):   # créneaux
        pass
    # les lames : base large, effilées, penchées vers l'extérieur
    def lame_(cx, cz, dx, dz, larg, y1, base=101, penche=5):
        for y in range(base, y1 + 1):
            t = (y - base) / (y1 - base)
            w = larg * (1 - t ** 1.7)
            ox, oz = dx * penche * max(0, t - .45) * 1.8, dz * penche * max(0, t - .45) * 1.8
            x0, z0 = cx + ox, cz + oz; r = max(.5, w / 2)
            for x in range(int(x0 - r - 2), int(x0 + r + 3)):
                for z in range(int(z0 - r - 2), int(z0 + r + 3)):
                    u, v = abs(x - x0), abs(z - z0)
                    if u + v <= r * 1.42:     # section en losange : une arête face au visiteur
                        arete = u + v > r * 1.42 - 1.05 and (u < .75 or v < .75)
                        p.put(x, y, z, NERV if arete and y < y1 - 8 else OR if y > y1 - 3 else MUR if y < y1 - 26 else FIN)
        X, Z = round(cx + dx * penche * .99), round(cz + dz * penche * .99); p.put(X, y1 + 1, Z, MURET); p.put(X, y1 + 2, Z, POINTE)
    lame_(37, 52, -.35, 1, 13, 206, penche=2)
    lame_(17, 44, -.9, .5, 16, 206, penche=6)
    lame_(17, 17, -.9, -.5, 16, 206, penche=6)
    lame_(37, 8, -.35, -1, 13, 206, penche=2)
    # l'anneau : un mur continu d'une lame à l'autre, bandeau d'or, petites pointes entre les grandes
    pts = [(50, 54), (38, 54), (18, 45), (16, 17), (37, 6), (50, 6)]
    for (x0, z0), (x1, z1) in zip(pts, pts[1:]):
        n = max(abs(x1 - x0), abs(z1 - z0)) * 2; L = math.hypot(x1 - x0, z1 - z0)
        for i in range(n + 1):
            t = i / n; x, z = x0 + (x1 - x0) * t, z0 + (z1 - z0) * t; d = t * L
            nx, nz = (z1 - z0) / L, -(x1 - x0) / L
            if nx * (x - 49.5) + nz * (z - 30) < 0: nx, nz = -nx, -nz
            for e in (0, -1, -2):
                X, Z = round(x + nx * e), round(z + nz * e)
                for y in range(101, 149):
                    m = PIED if y < 108 else 'minecraft:chiseled_deepslate' if y in (139, 146) else OR if 140 <= y <= 141 and e == 0 else NERV if 142 <= y <= 145 and e == 0 and int(d) % 3 == 0 else MUR
                    p.put(X, y, Z, m, True)
                k = int(d) % 8
                if e > -2: p.box(X, X, 149, 150 + (4 - abs(k - 4)) * 2, Z, Z, MUR)
            X, Z = round(x + nx), round(z + nz)
            if int(d) % 4 == 0:
                for y in range(101, 139): p.put(X, y, Z, NERV if y < 137 else MURET, True)
    p.box(43, 49, 117, 138, 2, 9, AIR); p.box(42, 42, 116, 139, 2, 7, NERV); p.box(42, 49, 139, 139, 2, 7, NERV)   # la verrière du trône reste à l'air libre
    # entre-deux des lames de façade : le grand mur du portail
    p.tour(40, 59, 48, 57, 101, 152, lambda y: 0 if y < 146 else 1, nerv=0)
    for x in range(40, 50):
        if x % 3 == 1: p.box(x, x, 153, 155, 56, 57, MUR); p.put(x, 156, 57, MURET)
    # au centre : une flamme basse, pas de tour
    p.tour(40, 59, 20, 39, 147, 158, lambda y: 0 if y < 156 else 1, nerv=4, coin=3)
    p.box(42, 49, 158, 158, 22, 37, 'minecraft:magma_block'); p.box(44, 49, 159, 159, 24, 35, 'minecraft:shroomlight')
    # baies
    p.fente_s(47, 52, 119, 143, 57, lambda x, y: NERV(x, y, 0) if y % 6 == 0 else (VOR if abs(x - 49.5) < 1 else ROUGE))
    p.box(40, 45, 140, 141, 57, 57, OR); p.avant_corps(130); p.portail(); p.tissus += [(43.5, 138, 58.3, 3, 12), (56.5, 138, 58.3, 3, 12)]
    p.brasero(42, 59)
    p.haut = 210; return p


def porte():
    """C. Deux dalles : deux monolithes lisses, taillés en biseau, et le vide entre eux dans l'axe."""
    p = Palais(); p.sol(); p.corps(146, 130, nerv=0)
    def dalle_(x0, x1, z0, z1, y1, biseau, sens):
        l = x1 - x0
        for y in range(101, y1 + 1):
            for x in range(x0, x1 + 1):
                e = (x - x0) if sens > 0 else (x1 - x)   # biseau : l'arête extérieure monte plus haut
                if y > y1 - biseau * (e / l): continue
                rz = int((y - 101) / 34)
                for z in range(z0 + rz, z1 - rz + 1):
                    b = min(x - x0, x1 - x, z - z0 - rz, z1 - rz - z)
                    if b > 1 and y < y1 - biseau * (e / l) - 5: continue
                    joint = (y - 101) % 17 == 16
                    p.put(x, y, z, NOIR if joint and b == 0 else PIED if y < 112 else FIN if False else MUR)
                for zz in (z0 + rz, z1 - rz):
                    if x in (x0, x1): p.put(x, y, zz, NERV)
    dalle_(14, 38, 10, 57, 222, 62, 1)
    # retours : contre-dalles plus basses vers l'extérieur
    dalle_(4, 13, 18, 49, 158, 34, -1)
    # le corps entre les dalles, et la façade en retrait
    p.tour(39, 60, 46, 55, 101, 154, nerv=0); p.box(39, 49, 154, 154, 12, 55, FIN)
    p.tour(39, 60, 8, 46, 146, 154, nerv=0)
    for x in range(39, 50, 3): p.box(x, x, 101, 160, 56, 56, NERV); p.put(x, 161, 56, MURET); p.put(x, 162, 56, POINTE)
    # le pont, au milieu du vide
    for z in range(29, 39):
        for x in range(33, 50):
            y = 170 + int(4 * (1 - ((49.5 - x) / 17) ** 2)); p.box(x, x, y - 2, y, z, z, NERV if z in (29, 38) else MUR)
            if z in (29, 38): p.put(x, y + 1, z, MURET)
    # une seule fente par dalle, de haut en bas
    p.fente_s(25, 26, 120, 178, 57, lambda x, y: NERV(x, y, 0) if y % 13 == 0 else ROUGE, prof=1, cadre=NERV)
    for y in range(120, 178):
        for x in (25, 26):
            r = int((y - 101) / 34)
            if r: p.put(x, y, 56, MUR(x, y, 56)); p.put(x, y, 57, AIR); p.put(x, y, 57 - r, ROUGE if y % 13 else NERV); [p.put(xx, y, 57 - r, NERV) for xx in (24, 27)]; [p.put(xx, y, 57, AIR) for xx in (24, 27)]
    for y in range(125, 172):
        r = int((y - 101) / 34)
        for x in (25, 26): p.put(x, y, 10 + r, ROUGE if y % 13 else NERV); p.put(x, y, 9 + r, AIR)
    p.fente_s(47, 52, 119, 142, 55, lambda x, y: NERV(x, y, 0) if y % 6 == 0 else (VOR if abs(x - 49.5) < 1 else ROUGE))
    p.avant_corps(130); p.portail(z=58); p.box(42, 49, 101, 102, 56, 56, 'minecraft:polished_blackstone')
    for x in (43,): p.brasero(x, 59)
    p.haut = 222; return p


TOUTES = {'lame': lame, 'couronne': couronne, 'porte': porte}
