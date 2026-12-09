"""Textures pixel-art 16x16 du kit de la cité impériale. Chaque fonction renvoie une image PIL (ou une liste d'images pour une texture animée)."""
import math
from PIL import Image


def hexc(h):
    h = h.lstrip('#')
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def new(c=None):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    if c:
        rect(im, 0, 0, 16, 16, c)
    return im


def rect(im, x, y, w, h, c):
    for yy in range(y, y + h):
        for xx in range(x, x + w):
            if 0 <= xx < im.width and 0 <= yy < im.height:
                im.putpixel((xx, yy), c)


def px(im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height:
        im.putpixel((x, y), c)


def shade(c, k):
    return (max(0, min(255, int(c[0] * k))), max(0, min(255, int(c[1] * k))), max(0, min(255, int(c[2] * k))), c[3])


# palette
CREAM = hexc('ecdeba'); CREAM_D = hexc('e2ceaa'); CREAM_L = hexc('f4e8ca')
BEAM = hexc('563826'); BEAM_L = hexc('70492f')
WOOD = hexc('b08454'); WOOD_D = hexc('82603a'); WOOD_L = hexc('c89c68')
DWOOD = hexc('60402a'); DWOOD_D = hexc('46301e'); DWOOD_L = hexc('785238')
STONE = hexc('96948e'); STONE_D = hexc('7c7a76'); STONE_L = hexc('aeaca4'); MORTAR = hexc('605f5c')
IRON = hexc('4a4c54'); IRON_L = hexc('6a6c76'); IRON_D = hexc('34363c')
GOLD = hexc('e8b838'); GOLD_D = hexc('b8902a'); GOLD_L = hexc('fadc6e')
RED = hexc('b83a2c'); RED_L = hexc('d05438'); RED_D = hexc('8c2820'); RED_G = hexc('701e1c')
SLATE = hexc('586270'); SLATE_L = hexc('717d8e'); SLATE_D = hexc('414a58'); SLATE_G = hexc('343c48')
VIOLET = hexc('70468a'); VIOLET_L = hexc('8c60a8'); VIOLET_D = hexc('5a3870'); VIOLET_G = hexc('402850')
LEAF = hexc('468236'); LEAF_D = hexc('366a2c'); LEAF_L = hexc('609c46')
MOSS = hexc('547838'); MOSS_L = hexc('6c9448')


def tuile(base, hi, sh, gap, alt):
    im = new()
    for r in range(4):
        y0 = r * 4
        off = 0 if r % 2 == 0 else 4
        for i, sx in enumerate((off - 8, off, off + 8)):
            col = base if (i + r) % 2 == 0 else alt
            for yy in range(4):
                c = hi if yy == 0 else (sh if yy == 3 else col)
                for xx in range(8):
                    x = sx + xx
                    if 0 <= x < 16:
                        px(im, x, y0 + yy, gap if xx == 0 else c)
    return im


def crepi_base():
    im = new(CREAM)
    for y in range(16):
        for x in range(16):
            if (x * 7 + y * 13) % 11 == 0:
                px(im, x, y, CREAM_D)
            elif (x * 5 + y * 3) % 17 == 0:
                px(im, x, y, CREAM_L)
    return im


def beam_h(im, y, w=2):
    rect(im, 0, y, 16, w, BEAM)
    rect(im, 0, y, 16, 1, BEAM_L)


def beam_v(im, x, w=2):
    rect(im, x, 0, w, 16, BEAM)
    rect(im, x, 0, 1, 16, BEAM_L)


def colombage_droit():
    im = crepi_base(); beam_v(im, 7); return im


def colombage_croix():
    im = crepi_base(); beam_v(im, 7); beam_h(im, 7); return im


def colombage_diag(mirror):
    """Diagonale montante (bas gauche vers haut droite) ou son miroir."""
    im = crepi_base()
    for i in range(16):
        x = i if mirror else 15 - i
        px(im, x, i, BEAM_L)
        px(im, x + 1 if mirror else x - 1, i, BEAM)
    return im


def colombage_losange():
    im = crepi_base()
    for i in range(8):
        for (x, y) in ((8 + i, i), (7 - i, i), (8 + i, 15 - i), (7 - i, 15 - i)):
            px(im, x, y, BEAM)
            px(im, x - 1 if x >= 8 else x + 1, y, BEAM)
        px(im, 8 + i, i, BEAM_L); px(im, 7 - i, i, BEAM_L)
    return im


def colombage_fenetre():
    im = crepi_base()
    rect(im, 1, 1, 14, 14, BEAM)
    glass = hexc('93bccf'); glass_l = hexc('d2eaf4'); glass_d = hexc('6e98b0')
    for (gx, gy) in ((2, 2), (9, 2), (2, 9), (9, 9)):
        rect(im, gx, gy, 5, 5, glass)
        px(im, gx, gy, glass_l); px(im, gx + 1, gy + 1, glass_l); px(im, gx + 4, gy + 4, glass_d)
    rect(im, 1, 1, 14, 1, BEAM_L)
    return im


def pierre_bricks(base, light, dark, mortar):
    im = new(mortar)
    for r in range(4):
        y0 = r * 4
        off = 0 if r % 2 == 0 else 4
        for i, sx in enumerate((off - 8, off, off + 8)):
            col = (base, light, dark)[(i + r * 2) % 3]
            for yy in range(3):
                for xx in range(1, 8):
                    px(im, sx + xx, y0 + yy, col)
    return im


def soubassement():
    im = pierre_bricks(STONE, STONE_L, STONE_D, MORTAR)
    blobs = [(0, 11, 5, 5), (3, 14, 5, 2), (9, 0, 4, 2), (6, 7, 3, 2), (12, 12, 4, 4), (13, 5, 2, 2)]
    for (bx, by, bw, bh) in blobs:
        for yy in range(bh):
            for xx in range(bw):
                if (xx + yy) % 4 != 3:
                    px(im, bx + xx, by + yy, MOSS if (xx + yy) % 2 == 0 else MOSS_L)
    return im


def cobbles(layout, tones, gap):
    im = new(gap)
    for i, (x, y, w, h) in enumerate(layout):
        col = tones[i % len(tones)]
        rect(im, x, y, w, h, col)
        px(im, x, y, shade(col, 1.12))
    return im


def _trim(lay):
    return [(x, y, w - 1 if x + w < 16 else w, h - 1 if y + h < 16 else h) for (x, y, w, h) in lay]


def pave_a():
    lay = [(0, 0, 5, 4), (5, 0, 6, 3), (11, 0, 5, 4), (0, 4, 4, 5), (4, 3, 5, 5), (9, 3, 7, 4),
           (0, 9, 6, 3), (4, 8, 4, 4), (8, 7, 4, 5), (12, 7, 4, 5), (0, 12, 5, 4), (5, 12, 6, 4), (11, 12, 5, 4)]
    return cobbles(_trim(lay), [hexc('a39e92'), hexc('8f8a7e'), hexc('b0aa9a'), hexc('9a9486')], hexc('6c685e'))


def pave_b():
    lay = [(0, 0, 8, 5), (8, 0, 8, 4), (0, 5, 6, 5), (6, 4, 5, 5), (11, 4, 5, 6),
           (0, 10, 5, 6), (5, 9, 7, 3), (12, 10, 4, 6), (5, 12, 7, 4)]
    return cobbles(_trim(lay), [hexc('9d988c'), hexc('b3ad9c'), hexc('8a857a')], hexc('6c685e'))


def pave_place():
    im = new(hexc('8a8478'))
    for ty in range(2):
        for tx in range(2):
            base = hexc('b8b09c') if (tx + ty) % 2 == 0 else hexc('a29a88')
            hi = hexc('d2c9b0') if (tx + ty) % 2 == 0 else hexc('beb59c')
            rect(im, tx * 8 + 1, ty * 8 + 1, 7, 7, base)
            cx, cy = tx * 8 + 4, ty * 8 + 4
            for d in range(0, 3):
                px(im, cx - d, cy - 2 + d, hi); px(im, cx + d, cy - 2 + d, hi)
                px(im, cx - d, cy + 2 - d, hi); px(im, cx + d, cy + 2 - d, hi)
    return im


def dalle_quai():
    im = new(hexc('5c6674'))
    tones = [hexc('7d8898'), hexc('717c8c'), hexc('8892a2')]
    seams = [(0, 0, 16, 7), (0, 8, 7, 8), (8, 8, 8, 8)]
    for i, (x, y, w, h) in enumerate(seams):
        rect(im, x, y, w - 1 if x + w < 16 else w, h - 1, tones[i % 3])
    for (x, y) in ((3, 2), (11, 4), (2, 12), (12, 13)):
        px(im, x, y, hexc('99a4b4'))
    return im


# matériaux partagés par les modèles
def planks(base, line, light):
    im = new(base)
    for r in range(4):
        rect(im, 0, r * 4 + 3, 16, 1, line)
        rect(im, 0, r * 4, 16, 1, light)
        jx = (r * 5 + 3) % 16
        px(im, jx, r * 4 + 1, line); px(im, jx, r * 4 + 2, line)
    return im


def kit_bois_clair(): return planks(WOOD, WOOD_D, WOOD_L)
def kit_bois_sombre(): return planks(DWOOD, DWOOD_D, DWOOD_L)
def kit_pierre(): return pierre_bricks(STONE, STONE_L, STONE_D, MORTAR)


def kit_pierre_claire():
    im = new(hexc('beb8a8'))
    c = hexc('a09a8a')
    rect(im, 0, 7, 16, 1, c); rect(im, 7, 0, 1, 7, c); rect(im, 3, 8, 1, 8, c); rect(im, 12, 8, 1, 8, c)
    rect(im, 0, 0, 16, 1, hexc('d0cab8'))
    return im


def kit_pierre_sombre():
    return pierre_bricks(hexc('5a5a5c'), hexc('686868'), hexc('4c4c50'), hexc('36363a'))


def kit_fer():
    im = new(IRON)
    rect(im, 0, 0, 16, 1, IRON_L); rect(im, 0, 15, 16, 1, IRON_D)
    for (x, y) in ((2, 4), (13, 4), (2, 11), (13, 11)):
        px(im, x, y, IRON_L)
    return im


def kit_bronze():
    im = new(hexc('96682c'))
    rect(im, 0, 0, 16, 2, hexc('b88438')); rect(im, 0, 14, 16, 2, hexc('6c4a20'))
    return im


def kit_or():
    im = new(GOLD); rect(im, 0, 0, 16, 2, GOLD_L); rect(im, 0, 13, 16, 3, GOLD_D); return im


def kit_feuillage():
    im = new(LEAF)
    for y in range(16):
        for x in range(16):
            v = (x * 3 + y * 5) % 7
            if v == 0: px(im, x, y, LEAF_D)
            elif v == 3: px(im, x, y, LEAF_L)
    return im


def kit_terre():
    im = new(hexc('6a4a30'))
    for y in range(16):
        for x in range(16):
            if (x * 5 + y * 7) % 9 == 0: px(im, x, y, hexc('54381f'))
            elif (x * 3 + y * 11) % 13 == 0: px(im, x, y, hexc('7e5c3c'))
    return im


def kit_verre_lanterne():
    im = new(hexc('ffd470'))
    c = hexc('c88a2c')
    rect(im, 0, 0, 16, 2, c); rect(im, 0, 14, 16, 2, c); rect(im, 0, 0, 2, 16, c); rect(im, 14, 0, 2, 16, c)
    rect(im, 5, 4, 6, 8, hexc('fff2b8'))
    return im


def kit_eau():
    im = new(hexc('3e7cc4'))
    for y in range(0, 16, 4):
        for x in range(16):
            if (x + y) % 5 < 2: px(im, x, y, hexc('7ab0e8'))
    return im


def kit_paille():
    im = new(hexc('d6b85c'))
    for x in range(16):
        for y in range(16):
            if (x * 3 + y) % 6 == 0: px(im, x, y, hexc('b8963c'))
            elif (x + y * 2) % 7 == 0: px(im, x, y, hexc('ecd488'))
    return im


def kit_cuir_rouge():
    im = new(hexc('7e2224')); rect(im, 0, 0, 16, 1, hexc('a2363a')); rect(im, 0, 15, 16, 1, hexc('5a1618'))
    rect(im, 2, 2, 12, 12, hexc('8c2a2c'))
    rect(im, 2, 2, 12, 1, GOLD_D); rect(im, 2, 13, 12, 1, GOLD_D); rect(im, 2, 2, 1, 12, GOLD_D); rect(im, 13, 2, 1, 12, GOLD_D)
    return im


def kit_armure():
    im = new(hexc('a2a8b4'))
    rect(im, 0, 0, 16, 2, hexc('c4cad4')); rect(im, 0, 14, 16, 2, hexc('7c828e'))
    for (x, y) in ((2, 4), (13, 4), (2, 11), (13, 11), (8, 8)):
        px(im, x, y, hexc('d8dce4')); px(im, x + 1, y + 1, hexc('646a76'))
    rect(im, 7, 2, 2, 12, hexc('8c929e'))
    return im


def kit_casque_face():
    im = new(hexc('a2a8b4'))
    rect(im, 0, 0, 16, 2, hexc('c4cad4'))
    rect(im, 3, 6, 10, 2, IRON_D)
    rect(im, 7, 8, 2, 7, hexc('8c929e'))
    for x in range(4, 12, 2):
        px(im, x, 10, IRON_D); px(im, x, 12, IRON_D)
    return im


def kit_tonneau():
    im = new(hexc('a67a46'))
    for r in range(4):
        rect(im, 0, r * 4, 16, 1, hexc('c29058')); rect(im, 0, r * 4 + 3, 16, 1, hexc('7e5a30'))
    rect(im, 2, 0, 2, 16, IRON); rect(im, 12, 0, 2, 16, IRON)
    rect(im, 2, 0, 1, 16, IRON_L); rect(im, 12, 0, 1, 16, IRON_L)
    return im


def kit_tonneau_fond():
    im = new(hexc('b08650'))
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d > 6.5: px(im, x, y, IRON)
            elif int(d) % 2 == 1: px(im, x, y, hexc('94693a'))
    return im


def kit_caisse():
    im = new(hexc('a8804c'))
    for r in range(3):
        rect(im, 0, r * 5 + 4, 16, 1, hexc('6c4c28')); rect(im, 0, r * 5, 16, 1, hexc('c29a62'))
    rect(im, 0, 0, 2, 16, hexc('7a5832')); rect(im, 14, 0, 2, 16, hexc('7a5832'))
    return im


def kit_pommes():
    im = new(hexc('cfae5c'))
    for (x, y) in [(2, 2), (7, 1), (11, 3), (4, 7), (9, 7), (13, 9), (2, 12), (7, 12), (11, 13)]:
        rect(im, x, y, 3, 3, hexc('c43030')); px(im, x, y, hexc('ea6a5c')); px(im, x + 2, y + 2, hexc('8a1c1c')); px(im, x + 1, y - 1, hexc('3c7a30'))
    return im


def kit_poissons():
    im = new(hexc('7fa8c4'))
    for (x, y) in ((1, 2), (8, 1), (3, 7), (9, 6), (1, 12), (8, 11)):
        rect(im, x, y, 6, 3, hexc('c4cdd6')); rect(im, x, y + 2, 6, 1, hexc('8c98a8'))
        px(im, x + 1, y, hexc('1c1c24'))
        for dy in (0, 1, 2): px(im, x + 6, y + dy, hexc('a0aab8'))
    return im


def kit_tissus():
    im = new(hexc('b0463c'))
    cols = [hexc('b0463c'), hexc('3c64a8'), hexc('e0c25a'), hexc('4c8c54')]
    for r in range(4):
        rect(im, 0, r * 4, 16, 3, cols[r]); rect(im, 0, r * 4 + 3, 16, 1, shade(cols[r], 0.7))
    for x in range(0, 16, 4):
        px(im, x, 1, shade(cols[0], 1.25)); px(im, x + 2, 5, shade(cols[1], 1.25))
    return im


def kit_legumes():
    im = new(hexc('4e7c3a'))
    for (x, y) in ((1, 2), (8, 2), (4, 8), (11, 8), (1, 13)):
        rect(im, x, y, 4, 3, hexc('e0782c')); px(im, x, y, hexc('f4a24c')); px(im, x + 3, y + 2, hexc('b45418'))
    for (x, y) in ((7, 11), (12, 12)):
        rect(im, x, y, 3, 3, hexc('7cb04c')); px(im, x, y, hexc('b4d880'))
    return im


def bloom(c1, c2):
    im = kit_feuillage()
    for (x, y) in ((2, 2), (9, 1), (13, 5), (5, 6), (10, 9), (2, 11), (7, 13), (13, 13)):
        px(im, x, y, c1); px(im, x + 1, y, c1); px(im, x, y + 1, c1); px(im, x + 1, y + 1, c2)
    return im


def kit_bloom_rouge(): return bloom(hexc('d8343c'), hexc('f4d040'))
def kit_bloom_jaune(): return bloom(hexc('f0cc34'), hexc('d8802c'))
def kit_bloom_rose(): return bloom(hexc('e87cae'), hexc('f4e8f0'))
def kit_bloom_violet(): return bloom(hexc('8c5cc8'), hexc('f4e8f0'))


def auvent(c):
    im = new()
    for x in range(16):
        rect(im, x, 0, 1, 16, c if (x // 2) % 2 == 0 else hexc('f0e8d0'))
    for y in range(4, 16, 5):
        for x in range(16):
            px(im, x, y, shade(im.getpixel((x, y)), 0.86))
    return im


def kit_auvent_rouge(): return auvent(hexc('b8302c'))
def kit_auvent_bleu(): return auvent(hexc('2c58a8'))
def kit_auvent_vert(): return auvent(hexc('3c8048'))


def kit_ceramique():
    im = new(hexc('e8e4d8'))
    rect(im, 0, 3, 16, 2, hexc('2c5ca0')); rect(im, 0, 11, 16, 2, hexc('2c5ca0'))
    for x in range(0, 16, 4):
        px(im, x + 1, 7, hexc('4478bc')); px(im, x + 2, 8, hexc('4478bc'))
    rect(im, 0, 0, 2, 16, hexc('f6f2e8')); rect(im, 14, 0, 2, 16, hexc('c4bea8'))
    return im


def kit_etiquette():
    im = new(hexc('dcc896'))
    c = hexc('8c6c3c')
    rect(im, 0, 0, 16, 1, c); rect(im, 0, 15, 16, 1, c); rect(im, 0, 0, 1, 16, c); rect(im, 15, 0, 1, 16, c)
    rect(im, 7, 3, 2, 10, hexc('b02c2c')); rect(im, 4, 6, 8, 2, hexc('b02c2c'))
    return im


def gemme_frames():
    frames = []
    for f in range(4):
        im = new(hexc('3cc8d8'))
        for y in range(16):
            for x in range(16):
                d = (x + y) % 8
                if d == 0: px(im, x, y, hexc('7ce4ee'))
                elif d == 4: px(im, x, y, hexc('2a9cb4'))
        sx = (f * 4) % 16
        for k in range(10):
            xx = (sx + k) % 16; yy = 15 - k
            px(im, xx, yy, hexc('e8fcff')); px(im, (xx + 1) % 16, yy, hexc('b4f0f8'))
        frames.append(im)
    return frames


def livre_pages_frames():
    frames = []
    for f in range(4):
        im = new(hexc('ece0bc'))
        for r in range(3):
            rect(im, 2, 3 + r * 4, 12, 1, hexc('a89868'))
        px(im, 3 + f * 3, 3, hexc('7ee8ff')); px(im, 4 + f * 3, 7, hexc('7ee8ff')); px(im, 12 - f * 3, 11, hexc('ffe27a'))
        rect(im, 0, 0, 16, 1, hexc('c8b888'))
        frames.append(im)
    return frames


def kit_banniere():
    im = new()
    rect(im, 3, 0, 10, 15, hexc('96202c'))
    rect(im, 3, 0, 10, 1, GOLD); rect(im, 3, 0, 1, 15, GOLD_D); rect(im, 12, 0, 1, 15, GOLD_D)
    crown = ["y..yy..y", "yy.yy.yy", "yyyyyyyy", "yYyYYyYy", "yyyyyyyy"]
    cols = {'y': GOLD, 'Y': GOLD_D}
    for j, row in enumerate(crown):
        for i, ch in enumerate(row):
            if ch in cols: px(im, 4 + i, 3 + j, cols[ch])
    for i in range(4, 12): px(im, i, 9, GOLD_D)
    for (x, y) in ((8, 11), (7, 12), (8, 12), (9, 12)):
        px(im, x, y, GOLD)
    for (x, y) in ((7, 14), (8, 14), (8, 13), (7, 13)):
        px(im, x, y, (0, 0, 0, 0))
    px(im, 6, 14, hexc('701820')); px(im, 9, 14, hexc('701820'))
    return im


def kit_cible():
    im = kit_paille()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d < 1.8: c = hexc('d4262c')
            elif d < 3.2: c = hexc('f2ecdc')
            elif d < 4.6: c = hexc('2c58a8')
            elif d < 6.0: c = hexc('f2ecdc')
            elif d < 7.4: c = hexc('d4262c')
            elif d < 7.9: c = hexc('48381c')
            else: continue
            px(im, x, y, c)
    return im


def kit_girouette():
    im = new()
    arrow = ["Yy.....y....", ".yyyyyyyyy..", "yyyyyyyyyyyy", ".yyyyyyyyy..", "Yy.....y...."]
    cols = {'y': GOLD, 'Y': GOLD_D}
    for j, row in enumerate(arrow):
        for i, ch in enumerate(row):
            if ch in cols: px(im, 2 + i, 1 + j, cols[ch])
    return im


# --- enseignes ---------------------------------------------------------
ICON_COLORS = {
    'k': hexc('2a1e1c'), 'g': hexc('c4c4cc'), 'G': hexc('7e7e8a'), 'r': hexc('c83030'), 'b': hexc('3c68c0'),
    'c': hexc('7ad8e8'), 'y': GOLD, 'Y': GOLD_D, 'w': hexc('f8f4e8'), 'n': hexc('8c5c30'), 'a': hexc('e0a028'),
}

ICONS = {
    'enclume': [".kkkkkkkkkk.", "kggggggggGGk", ".kkkggggGGk.", "....kggGGk..", "....kggGGk..", "....kggGGk..", "...kkggGGkk.", "..kggggGGGGk", "..kkkkkkkkkk"],
    'fiole': ["....kkkk....", "....kwwk....", "....kggk....", "....kggk....", "...kggggk...", "..kgbbbbgk..", ".kgbbbbbbgk.", ".kgbcbbbbgk.", ".kgbbbbbbgk.", "..kgbbbbgk..", "...kkkkkk..."],
    'gemme': ["..kkkkkkkk..", ".kcwwcccbbk.", "kccwcccbbbbk", "kkkkkkkkkkkk", ".kcccccbbbk.", "..kcccbbbk..", "...kcccbk...", "....kcbk....", ".....kk....."],
    'livre': [".kkkkkkkkkk.", "krrrrrrrrrrk", "krYYYYYYYYrk", "krYrrrrrrYrk", "krYryyyyrYrk", "krYryyyyrYrk", "krYrrrrrrYrk", "krYYYYYYYYrk", "krrrrrrrrrrk", "kwwwwwwwwwwk", ".kkkkkkkkkk."],
    'chope': [".wwwwwwww...", "kwwwwwwwwk..", "kaaaaaaaakkk", "kaaaaaaaak.k", "kaaaaaaaak.k", "kaaaaaaaakkk", "kaaaaaaaak..", "kaaaaaaaak..", ".kkkkkkkk..."],
    'epee': [".....kk.....", "....kggk....", "....kgGk....", "....kgGk....", "....kgGk....", "....kgGk....", "....kgGk....", ".kkkkkkkkkk.", ".kYYYYYYYYk.", ".kkkkkkkkkk.", "....knnk....", "....knnk...."],
    'etoile': [".....kk.....", "....kyyk....", "....kyyk....", "kkkkkyykkkkk", "kyyyyyyyyyyk", ".kyyyywyyyk.", "..kyyyyyyk..", "..kyyyyyyk..", ".kyyykkyyyk.", ".kyykk.kkyyk", "..kk.....kk."],
    'sac': ["....kkkk....", "...kn..nk...", "....kYYk....", "...knnnnk...", "..knnnnnnk..", ".knnnnyynnk.", ".knnnyyyynk.", ".knnnnyynnk.", ".knnnnnnnnk.", "..kknnnnkk..", "....kkkk...."],
    'fer_a_cheval': ["..kkkkkkkk..", ".kggggggggk.", "kgggkkkkgggk", "kggk....kggk", "kggk....kggk", "kgGk....kGgk", "kgGk....kGgk", "kggk....kggk", "kkgk....kgkk", ".kkk....kkk."],
    'de': [".kkkkkkkkkk.", "kwwwwwwwwwwk", "kwkkwwwwkkwk", "kwkkwwwwkkwk", "kwwwwwwwwwwk", "kwwwwkkwwwwk", "kwwwwkkwwwwk", "kwwwwwwwwwwk", "kwkkwwwwkkwk", "kwkkwwwwkkwk", "kwwwwwwwwwwk", ".kkkkkkkkkk."],
    'cloche': [".....kk.....", "....kYYk....", "...kyyyyk...", "..kyywyyyk..", "..kyywyyyk..", ".kyyywyyyyk.", ".kyyyyyyyyk.", ".kyyyyyyyyk.", "kyyyyyyyyyyk", "kkkkkkkkkkkk", "....kYYk....", ".....kk....."],
}


def _round_icon(classify):
    rows = []
    for y in range(12):
        rows.append("".join(classify(x, y, math.hypot(x - 5.5, y - 5.5)) for x in range(12)))
    return rows


def _cible(x, y, d):
    if d < 1.5: return 'r'
    if d < 2.8: return 'w'
    if d < 4.0: return 'r'
    if d < 5.0: return 'w'
    if d < 6.0: return 'k'
    return '.'


def _piece(x, y, d):
    if d < 4.6:
        if x in (5, 6) and 3 <= y <= 8: return 'Y'
        if (x, y) in ((3, 5), (8, 5), (3, 6), (8, 6)): return 'Y'
        if (x, y) in ((3, 3), (4, 2)): return 'w'
        return 'y'
    if d < 5.8: return 'k'
    return '.'


ICONS['cible'] = _round_icon(_cible)
ICONS['piece'] = _round_icon(_piece)
SIGNS = list(ICONS.keys())


def enseigne(name):
    im = new(DWOOD)
    rect(im, 1, 1, 14, 14, hexc('8c6038'))
    rect(im, 2, 2, 12, 12, hexc('ead8a6'))
    rows = ICONS[name]
    oy = 2 + (12 - len(rows)) // 2
    for j, row in enumerate(rows):
        assert len(row) == 12, (name, j, row)
        for i, ch in enumerate(row):
            if ch in ICON_COLORS:
                px(im, 2 + i, oy + j, ICON_COLORS[ch])
    return im


# --- Jeux : casino et stand de tir (chantier « jeux ») -------------------------------------------------------
def kit_machine_corps():
    im = new(hexc('a02a2c'))
    rect(im, 0, 0, 16, 1, hexc('d04a3c')); rect(im, 0, 15, 16, 1, hexc('701c20'))
    for x in range(0, 16, 4):
        rect(im, x, 3, 1, 10, hexc('8c2226'))
    rect(im, 0, 2, 16, 1, GOLD); rect(im, 0, 13, 16, 1, GOLD_D)
    for x in (1, 14):
        px(im, x, 7, GOLD_L); px(im, x, 8, GOLD)
    return im


def kit_machine_ecran():
    im = new(hexc('a02a2c'))
    rect(im, 0, 0, 16, 16, hexc('a02a2c'))
    rect(im, 0, 0, 16, 2, GOLD); rect(im, 0, 0, 16, 1, GOLD_L)
    for (x, y) in ((2, 0), (5, 0), (8, 0), (11, 0), (14, 0)):
        px(im, x, y, hexc('fff4b0'))
    rect(im, 1, 3, 14, 8, IRON_D)          # écran noir
    rect(im, 2, 4, 12, 6, hexc('f4ecd4'))  # fenêtre claire des rouleaux
    for i, x0 in enumerate((2, 6, 10)):
        rect(im, x0 + 3, 4, 1, 6, IRON_L)  # séparation
    # symboles : cerise, couronne, cloche
    rect(im, 3, 7, 2, 2, hexc('d4262c')); px(im, 4, 6, hexc('3c8048')); px(im, 3, 6, hexc('3c8048'))
    rect(im, 7, 7, 3, 2, GOLD); px(im, 7, 6, GOLD); px(im, 9, 6, GOLD); px(im, 8, 5, GOLD_L)
    rect(im, 11, 6, 2, 3, GOLD_D); rect(im, 10, 8, 4, 1, GOLD); px(im, 12, 9, IRON)
    rect(im, 4, 12, 8, 2, GOLD_D); rect(im, 5, 12, 6, 1, GOLD_L)  # fente à jetons
    rect(im, 1, 14, 14, 2, hexc('701c20'))
    return im


def kit_tapis_vert():
    im = new(hexc('1f6a3a'))
    for y in range(16):
        for x in range(16):
            if (x * 7 + y * 3) % 11 == 0:
                px(im, x, y, hexc('2a7c46'))
            elif (x * 5 + y * 9) % 13 == 0:
                px(im, x, y, hexc('185a30'))
    c = hexc('e8e0c0')
    rect(im, 1, 1, 14, 1, GOLD); rect(im, 1, 14, 14, 1, GOLD); rect(im, 1, 1, 1, 14, GOLD); rect(im, 14, 1, 1, 14, GOLD)
    rect(im, 5, 3, 6, 1, c); rect(im, 5, 12, 6, 1, c); rect(im, 5, 3, 1, 10, c); rect(im, 10, 3, 1, 10, c)
    rect(im, 5, 7, 6, 1, c)
    return im


def kit_roue():
    im = new()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d > 7.9:
                continue
            ang = math.atan2(y - 7.5, x - 7.5)
            seg = int((ang + math.pi) / (2 * math.pi) * 12) % 12
            if d > 7.0:
                c = DWOOD_L
            elif d > 6.0:
                c = GOLD
            elif d > 2.6:
                c = hexc('c42c30') if seg % 2 == 0 else hexc('24242a')
            elif d > 1.6:
                c = GOLD_D
            else:
                c = GOLD_L
            px(im, x, y, c)
    return im


def kit_scores():
    im = new(DWOOD)
    rect(im, 0, 0, 16, 1, DWOOD_L); rect(im, 0, 15, 16, 1, DWOOD_D)
    rect(im, 1, 1, 14, 14, hexc('8c6038'))
    rect(im, 2, 2, 12, 12, hexc('ead8a6'))
    for y in range(2, 14):
        for x in range(2, 14):
            if (x * 5 + y * 3) % 17 == 0:
                px(im, x, y, hexc('dcc890'))
    rect(im, 2, 2, 12, 1, hexc('d6bf86'))
    return im


def all_textures():
    """nom de fichier (sans .png) -> image, ou liste d'images pour une texture animée."""
    t = {}
    t['tuile_rouge'] = tuile(RED, RED_L, RED_D, RED_G, hexc('b0422e'))
    t['tuile_ardoise'] = tuile(SLATE, SLATE_L, SLATE_D, SLATE_G, hexc('4e5866'))
    t['tuile_violette'] = tuile(VIOLET, VIOLET_L, VIOLET_D, VIOLET_G, hexc('663e80'))
    t['crepi_creme'] = crepi_base()
    t['colombage_droit'] = colombage_droit()
    t['colombage_croix'] = colombage_croix()
    t['colombage_diagonale'] = colombage_diag(False)
    t['colombage_diagonale_miroir'] = colombage_diag(True)
    t['colombage_losange'] = colombage_losange()
    t['colombage_fenetre'] = colombage_fenetre()
    t['soubassement_pierre_moussue'] = soubassement()
    t['pave_cite_a'] = pave_a(); t['pave_cite_b'] = pave_b()
    t['pave_place'] = pave_place(); t['dalle_quai'] = dalle_quai()
    for n, f in list(globals().items()):
        if n.startswith('kit_') and callable(f):
            t[n] = f()
    t['kit_gemme'] = gemme_frames()
    t['kit_livre_pages'] = livre_pages_frames()
    for s in SIGNS:
        t['enseigne_' + s] = enseigne(s)
    return t
