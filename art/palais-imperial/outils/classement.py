"""Les trois classements des villes, posés dans la salle du trône. Noms et chiffres d'exemple."""
import json, math, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from blocs3d import *
from PIL import ImageDraw, ImageFilter
import random

COL = dict(white=(249, 255, 254), orange=(249, 128, 29), yellow=(254, 216, 61), lime=(128, 199, 31), light_blue=(58, 179, 218), blue=(60, 68, 170), purple=(137, 50, 184),
           red=(176, 46, 38), green=(94, 124, 22), black=(29, 29, 33), cyan=(22, 156, 156), brown=(131, 84, 50), pink=(243, 139, 170), gray=(71, 79, 82))
V = [('Valmont', 'blue', [('stripe_center', 'white'), ('flower', 'yellow'), ('border', 'yellow')]),
     ('Rochenoire', 'black', [('half_horizontal', 'red'), ('skull', 'white'), ('triangles_bottom', 'white')]),
     ('Aubépine', 'green', [('gradient_up', 'lime'), ('creeper', 'white'), ('border', 'white')]),
     ('Port-Cendré', 'gray', [('stripe_bottom', 'light_blue'), ('circle', 'orange'), ('triangles_bottom', 'light_blue')]),
     ('Hautbois', 'brown', [('stripe_left', 'yellow'), ('stripe_right', 'yellow'), ('cross', 'yellow')]),
     ('Clairlac', 'light_blue', [('half_horizontal_bottom', 'white'), ('rhombus', 'blue')]),
     ('Fort-Saint-Rémi', 'red', [('straight_cross', 'white'), ('border', 'white')]),
     ('Brumeval', 'white', [('gradient', 'purple'), ('circle', 'purple')]),
     ('Orval', 'orange', [('stripe_downright', 'black'), ('stripe_downleft', 'black')]),
     ('Les Marais', 'cyan', [('triangle_bottom', 'green'), ('stripe_top', 'yellow')])]
CAS = {'2_serre': [1240, 1215], '2_enorme': [1240, 90], '10_serre': [1240, 1225, 1190, 1180, 1150, 1120, 1100, 1075, 1060, 1040], '10_enorme': [2400, 900, 610, 420, 260, 140, 90, 45, 20, 5]}

# ------------------------------------------------------------- police du jeu
_G = {}
def _police():
    for p in json.loads(lire('minecraft', 'font/include/default.json'))['providers']:
        if p['type'] != 'bitmap': continue
        ns, f = nsp(p['file']); im = Image.open(io.BytesIO(lire(ns, 'textures/' + f))).convert('RGBA'); R_ = p['chars']; w = im.width // len(R_[0]); h = im.height // len(R_)
        for j, l in enumerate(R_):
            for i, c in enumerate(l):
                if c in ('\0', ' ') or c in _G: continue
                g = im.crop((i * w, j * h, i * w + w, j * h + h)); b = g.getchannel('A').getbbox()
                if b: _G[c] = (g.crop((0, 0, b[2], h)).getchannel('A'), p['ascent'])
_police()


def larg(t): return sum(4 if c == ' ' else _G[c][0].width + 1 for c in t) - 1


def texte(im, x, y, t, coul, k=1, ombre=None, centre=False):
    """y = haut des capitales ; k = échelle."""
    if centre: x = x - larg(t) * k // 2
    for c in t:
        if c == ' ': x += 4 * k; continue
        g, asc = _G[c]; gg = g.resize((g.width * k, g.height * k), 0); yy = y + (7 - asc) * k
        if ombre: im.paste(Image.new('RGBA', gg.size, ombre + (255,)), (x + k, yy + k), gg)
        im.paste(Image.new('RGBA', gg.size, coul + (255,)), (x, yy), gg); x += (g.width + 1) * k


def banniere(v, px=1):
    """Le tissu d'une bannière du jeu, 20 x 40."""
    base = np.asarray(Image.open(io.BytesIO(lire('minecraft', 'textures/entity/banner_base.png'))).convert('RGBA').crop((1, 1, 21, 41))).astype(float)[..., :3] / 255
    gris = base.mean(2, keepdims=True); gris = gris / gris.max(); out = np.ones((40, 20, 3)) * COL[v[1]] * gris
    for p, c in v[2]:
        m = np.asarray(Image.open(io.BytesIO(lire('minecraft', f'textures/entity/banner/{p}.png'))).convert('RGBA').crop((1, 1, 21, 41))).astype(float)
        a = m[..., 3:] / 255; out = out * (1 - a) + np.array(COL[c]) * (m[..., :3] / 255) * a
    im = Image.fromarray(np.clip(out, 0, 255).astype(np.uint8)).convert('RGBA'); return im


PIER = (44, 42, 50); ORC = (236, 186, 84); ORF = (120, 82, 26); CREME = (255, 241, 208)


def pierre(w, h, base=PIER, graine=1, joints=True):
    rnd = np.random.default_rng(graine); a = np.ones((h, w, 3)) * base; b = rnd.normal(0, 1, (h // 2 + 1, w // 2 + 1)).repeat(2, 0).repeat(2, 1)[:h, :w]
    a += b[..., None] * 3.2 + (np.linspace(6, -4, h))[:, None, None]
    im = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).convert('RGBA'); return im


def cadre(im, x0, y0, x1, y1, coul=ORC, e=2):
    d = ImageDraw.Draw(im); d.rectangle((x0, y0, x1, y1), outline=coul, width=e); d.line((x0, y1, x1, y1), fill=ORF, width=max(1, e // 2)); d.line((x1, y0, x1, y1), fill=ORF, width=max(1, e // 2))


def face(m, nom, im, x0, x1, y0, y1, z, em=0):
    """Panneau vertical tourné vers le sud."""
    m.a.ajoute(nom, im); m.quads([[(x0, y1, z), (x0, y0, z), (x1, y0, z), (x1, y1, z)]], [m.a.uv(nom, *p) for p in ((0, 0), (0, 1), (1, 1), (1, 0))], em=em)


def couronne(m, x, y, z, r=.62, h=.75):
    k = m.a.bloc('interregne:block/mat_or_poli'); g = m.a.bloc('interregne:block/mat_rubis')
    n = 8
    for i in range(n):
        a = math.radians(i * 360 / n); M = rotm('y', math.degrees(a)); o = (x, y, z); l = r * math.tan(math.pi / n) + .03
        m.boite((x - l, y, z + r - .06), (x + l, y + h * .38, z + r + .06), k, M=M, o=o, em=.25)
        haut = h if i % 2 == 0 else h * .7
        m.boite((x - .09, y + h * .3, z + r - .05), (x + .09, y + haut, z + r + .05), k, M=M, o=o, em=.25)
        if i % 2 == 0: m.boite((x - .1, y + h * .08, z + r + .03), (x + .1, y + h * .3, z + r + .1), g, M=M, o=o, em=.6)


def fmt(n): return f'{n:,}'.replace(',', ' ')


def place(i):
    """1re à gauche du trône, 2e à droite, puis en s'éloignant."""
    return (-1 if i % 2 == 0 else 1) * (3.95 + 2.12 * (i // 2))


def steles(m, vals, y0=105.0, z=-236.9):
    for i, val in enumerate(vals):
        v = V[i]; h = 3.7 + 6.0 * val / vals[0]; x = place(i); W, D = 1.62, .8; P = 40; pre = i == 0
        k = f'st{i}'; H = round((h - .35) * P); w = round(W * P); im = pierre(w, H, (54, 51, 62) if not pre else (62, 56, 62), i + 3)
        cadre(im, 0, 0, w - 1, H - 1, ORC if i < 3 else (128, 122, 132), 2)
        # de bas en haut : nom et influence, rang, bannière
        d = ImageDraw.Draw(im); yb = H - 40
        d.rectangle((3, yb, w - 4, H - 4), fill=(26, 24, 31, 255))
        mots = v[0].split('-') if larg(v[0]) > w - 10 else [v[0]]
        if len(mots) > 1:
            l = ['']
            for q in mots: l = l[:-1] + [l[-1] + ('-' if l[-1] else '') + q] if larg(l[-1] + '-' + q) <= w - 10 else l + [q]
            l = [q + ('-' if j < len(l) - 1 else '') for j, q in enumerate(l)]
        else: l = mots
        for j, q in enumerate(l): texte(im, w // 2, yb + (6 if len(l) == 1 else 3) + j * 10, q, CREME, 1, (0, 0, 0), True)
        texte(im, w // 2, H - 15, fmt(val), ORC, 1, (0, 0, 0), True)
        n = str(i + 1); kk = 3; texte(im, w // 2, yb - 29, n, ORC if i < 3 else (214, 208, 216), kk, (14, 12, 18), True)
        by1 = yb - 35; by0 = 8; lb = min(w - 12, (by1 - by0) // 2); hb = lb * 2; by0 = 8
        im.paste(banniere(v).resize((lb, hb), 0), ((w - lb) // 2, by0)); d.rectangle(((w - lb) // 2 - 2, by0 - 3, (w + lb) // 2 + 1, by0 - 1), fill=ORC + (255,))
        face(m, k, im, x - W / 2, x + W / 2, y0 + .35, y0 + h, z + D / 2 + .001)
        c = m.a.ajoute('st_cote', pierre(32, 128, (46, 44, 53), 9)) and 'st_cote'
        m.boite((x - W / 2, y0 + .35, z - D / 2), (x + W / 2, y0 + h, z + D / 2), c)
        m.boite((x - W / 2 - .14, y0, z - D / 2 - .14), (x + W / 2 + .14, y0 + .35, z + D / 2 + .14), c)
        or_ = m.a.bloc('interregne:block/mat_or_poli')
        if pre:
            m.boite((x - W / 2 - .06, y0 + h, z - D / 2 - .06), (x + W / 2 + .06, y0 + h + .14, z + D / 2 + .06), or_, em=.2); couronne(m, x, y0 + h + .2, z, .66, 1.0)
        else:
            for t, e in ((0, 0), (1, .22), (2, .44), (3, .62)): m.boite((x - W / 2 + e, y0 + h + t * .14, z - D / 2 + e * .5), (x + W / 2 - e, y0 + h + t * .14 + .14, z + D / 2 - e * .5), c if t < 3 or i > 2 else or_)


def tableau(m, vals, cx=0.0, y0=115.2, z=-237.95):
    L, P = 20.0, 32; n = len(vals); hl = 1.5 if n > 5 else 2.4; hp = 2.0 if n > 5 else 3.0; Ht = hp + hl * (n - 1) + .9
    y0 = y0 + (15.4 - Ht) * (.0 if n > 5 else .25); w, h = int(L * P), int(Ht * P); im = pierre(w, h, (38, 36, 45), 21); d = ImageDraw.Draw(im)
    cadre(im, 0, 0, w - 1, h - 1, ORC, 6); Y = .45; or_ = m.a.bloc('interregne:block/mat_or_poli')
    for i, val in enumerate(vals):
        hh = hp if i == 0 else hl; a, b = int(Y * P), int((Y + hh) * P); k = 5 if hh >= 2.9 else 4 if hh >= 2 else 3
        d.rectangle((12, a + 2, w - 13, b - 2), fill=(66, 34, 40, 255) if i == 0 else (50, 47, 58, 255) if i % 2 else (43, 41, 51, 255))
        yc = (a + b) // 2; texte(im, 40, yc - 7 * k // 2, str(i + 1), ORC if i < 3 else (205, 200, 208), k, (12, 10, 16), True)
        hb = (b - a) - 10; lb = hb // 2; im.paste(banniere(V[i]).resize((lb, hb), 0), (72, a + 5))
        tx = 72 + int((hp - .3) * P / 2) + 12; texte(im, tx, yc - 7 * k // 2, V[i][0], CREME, k if larg(V[i][0]) * k < 260 else k - 1, (12, 10, 16))
        X0 = cx - L / 2 + 13.0; X1 = cx + L / 2 - .7; yy = y0 + Ht - Y - hh / 2; e = hh * .2
        d.rectangle((int(13.0 * P), int((Y + hh / 2 - .2 * hh) * P), int((L - .7) * P), int((Y + hh / 2 + .2 * hh) * P)), fill=(20, 18, 24, 255))
        m.boite((X0, yy - e, z), (X0 + max(.12, (X1 - X0) * val / vals[0]), yy + e, z + .32), or_, em=.15)
        Y += hh
    face(m, 'tableau', im, cx - L / 2, cx + L / 2, y0, y0 + Ht, z + .12)
    c = m.a.ajoute('st_cote', pierre(32, 128, (46, 44, 53), 9)) and 'st_cote'
    m.boite((cx - L / 2, y0, z - .1), (cx + L / 2, y0 + Ht, z + .11), c)
    couronne(m, cx, y0 + Ht + .1, z + .9, .9, 1.3)


def grande_banniere(m, v, y1=133.5, l=6.2, h=17.5, z=-236.6):
    """La bannière de la première, immense, suspendue au-dessus du trône."""
    or_ = m.a.bloc('interregne:block/mat_or_poli'); im = banniere(v).resize((160, 320), 0); H = h
    a = np.asarray(im).copy(); N = 8     # bas en pointes
    for x in range(160):
        t = abs((x % 40) - 20) / 20; a[int(320 - 26 * t):, x, 3] = 0
    im = Image.fromarray(a); m.a.ajoute('grande', im); n = 14
    for i in range(n):      # plis
        x0, x1 = -l / 2 + l * i / n, -l / 2 + l * (i + 1) / n; z0, z1 = z + .16 * math.sin(i * 1.25), z + .16 * math.sin((i + 1) * 1.25)
        P = [(x0, y1, z0), (x0, y1 - H, z0), (x1, y1 - H, z1), (x1, y1, z1)]
        m.quads([P], [m.a.uv('grande', *p) for p in ((i / n, 0), (i / n, 1), ((i + 1) / n, 1), ((i + 1) / n, 0))])
    m.boite((-l / 2 - .4, y1, z - .2), (l / 2 + .4, y1 + .4, z + .2), or_)
    ch = m.a.bloc('minecraft:block/iron_block')
    for s in (-1, 1): m.boite((s * l / 2 - .06, y1 + .4, z - .06), (s * l / 2 + .06, y1 + 7, z + .06), ch, teinte=(.35, .35, .38))
