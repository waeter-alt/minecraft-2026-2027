"""Skins des neuf vendeurs du sud et du quartier des classes (64 x 64, bras larges).

Source de vérité : ce script. `python art/cite-vendeurs-sud/gen_skins.py` écrit les PNG dans
mod/src/main/resources/assets/interregne/textures/entity/vendeur/<id>.png et une planche de contrôle apercu.png ici.
Les skins sont peints par code faute de Blockbench connecté pendant la production : ils sont à reprendre à la main dans
Blockbench (importer le PNG, le retoucher, l'enregistrer au même endroit) quand le temps le permet.
"""
import os
import random
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
OUT = os.path.join(ROOT, 'mod', 'src', 'main', 'resources', 'assets', 'interregne', 'textures', 'entity', 'vendeur')


def rgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def shade(c, d):
    return tuple(max(0, min(255, v + d)) for v in c)


class Skin:
    def __init__(self, seed):
        self.img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
        self.px = self.img.load()
        self.rnd = random.Random(seed)

    def put(self, x, y, c, jitter=5):
        if c is None:
            return
        d = self.rnd.randint(-jitter, jitter)
        self.px[x, y] = shade(c, d) + (255,)

    def rect(self, x, y, w, h, c, jitter=5):
        for j in range(h):
            for i in range(w):
                self.put(x + i, y + j, c, jitter)

    def box(self, ox, oy, w, h, d, top=None, bottom=None, front=None, back=None, side=None, jitter=5):
        """Un pavé aux faces d'un seul ton : top/bottom/front/back/side (None = transparent)."""
        self.rect(ox + d, oy, w, d, top, jitter)
        self.rect(ox + d + w, oy, w, d, bottom, jitter)
        self.rect(ox, oy + d, d, h, side, jitter)
        self.rect(ox + d, oy + d, w, h, front, jitter)
        self.rect(ox + d + w, oy + d, d, h, side, jitter)
        self.rect(ox + 2 * d + w, oy + d, w, h, back, jitter)


def paint(spec, seed):
    s = Skin(seed)
    skin = rgb(spec['peau'])
    hair = rgb(spec['cheveux'])
    tunic = rgb(spec['tunique'])
    trim = rgb(spec['liseré'])
    legs = rgb(spec['jambes'])
    boots = rgb(spec['bottes'])
    sleeve = rgb(spec.get('manches', spec['tunique']))
    hands = skin if not spec.get('gants') else rgb(spec['gants'])

    # Head: skin everywhere, hair on top, back and sides; the face on the front
    s.box(0, 0, 8, 8, 8, top=hair, bottom=skin, front=skin, back=hair, side=skin)
    s.rect(0, 8, 8, 3, hair)        # right side hair
    s.rect(16, 8, 8, 3, hair)       # left side hair
    s.rect(8, 8, 8, 2, hair)        # fringe
    s.rect(24, 8, 8, 8, hair)       # back of the head
    # Eyes and mouth on the front
    for ex in (9, 13):
        s.put(ex, 12, (255, 255, 255), 0)
        s.put(ex + 1, 12, rgb(spec.get('yeux', '#3a4f9c')), 0)
    s.rect(11, 14, 2, 1, shade(skin, -35), 0)
    if spec.get('barbe'):
        beard = rgb(spec['barbe'])
        s.rect(8, 14, 8, 2, beard, 3)
        s.rect(9, 13, 2, 1, beard, 3)
        s.rect(13, 13, 2, 1, beard, 3)
        s.rect(0, 13, 8, 3, beard, 3)
        s.rect(16, 13, 8, 3, beard, 3)
    if spec.get('lunettes'):
        g = rgb(spec['lunettes'])
        s.rect(8, 12, 8, 1, g, 0)
        s.put(9, 12, (255, 255, 255), 0)
        s.put(10, 12, rgb(spec.get('yeux', '#3a4f9c')), 0)
        s.put(13, 12, (255, 255, 255), 0)
        s.put(14, 12, rgb(spec.get('yeux', '#3a4f9c')), 0)

    # Hat layer: hood, cap, brim ... (second layer of the head at x + 32)
    chap = spec.get('chapeau')
    if chap:
        c = rgb(chap['couleur'])
        kind = chap['forme']
        if kind == 'capuche':
            s.box(32, 0, 8, 8, 8, top=c, bottom=None, front=None, back=c, side=c)
            s.rect(40, 8, 8, 3, c)     # forehead band of the hood
            s.rect(32, 8, 8, 8, c)
            s.rect(48, 8, 8, 8, c)
            s.rect(56, 8, 8, 8, c)
        elif kind == 'bonnet':
            s.rect(40, 0, 8, 8, c)
            s.rect(32, 8, 8, 3, c)
            s.rect(40, 8, 8, 3, c)
            s.rect(48, 8, 8, 3, c)
            s.rect(56, 8, 8, 3, c)
        elif kind == 'paille':
            s.rect(40, 0, 8, 8, c)
            s.rect(32, 8, 8, 2, c)
            s.rect(40, 8, 8, 2, c)
            s.rect(48, 8, 8, 2, c)
            s.rect(56, 8, 8, 2, c)
        elif kind == 'serre-tete':
            s.rect(40, 8, 8, 1, c, 2)
            s.rect(32, 8, 8, 1, c, 2)
            s.rect(48, 8, 8, 1, c, 2)
            s.rect(56, 8, 8, 1, c, 2)

    # Body: tunic with trim down the middle and at the hem, belt; apron on top when there is one
    s.box(16, 16, 8, 12, 4, top=tunic, bottom=legs, front=tunic, back=tunic, side=tunic)
    s.rect(20, 27, 8, 1, trim, 2)
    s.rect(32, 27, 8, 1, trim, 2)
    s.rect(23, 20, 2, 12, trim, 2) if spec.get('liseré_central') else None
    belt = rgb(spec.get('ceinture', spec['liseré']))
    s.rect(20, 25, 8, 1, belt, 2)
    s.rect(32, 25, 8, 1, belt, 2)
    s.rect(16, 25, 4, 1, belt, 2)
    s.rect(28, 25, 4, 1, belt, 2)
    # Collar
    s.rect(22, 20, 4, 1, trim, 2)
    if spec.get('tablier'):
        a = rgb(spec['tablier'])
        s.rect(21, 21, 6, 11, a, 4)
        s.rect(21, 21, 6, 1, shade(a, -20), 2)
        s.rect(23, 23, 2, 2, shade(a, 22), 3)
    if spec.get('boutons'):
        b = rgb(spec['boutons'])
        for y in (22, 24, 26):
            s.put(23, y, b, 0)
            s.put(24, y, b, 0)
    if spec.get('rayures'):
        r = rgb(spec['rayures'])
        for x in range(20, 28, 2):
            s.rect(x, 20, 1, 12, r, 2)
        for x in range(32, 40, 2):
            s.rect(x, 20, 1, 12, r, 2)
    # Jacket layer for robes: a long skirt over the legs is drawn on the leg layers below
    # Arms and legs
    for (ox, oy) in ((40, 16), (32, 48)):
        s.box(ox, oy, 4, 12, 4, top=sleeve, bottom=hands, front=sleeve, back=sleeve, side=sleeve)
        # bare forearms or gloves below the sleeve
        s.rect(ox + 4, oy + 4 + 8, 4, 4, hands, 3)
        s.rect(ox, oy + 4 + 8, 4, 4, hands, 3)
        s.rect(ox + 8, oy + 4 + 8, 4, 4, hands, 3)
        s.rect(ox + 12, oy + 4 + 8, 4, 4, hands, 3)
    for (ox, oy) in ((0, 16), (16, 48)):
        s.box(ox, oy, 4, 12, 4, top=legs, bottom=boots, front=legs, back=legs, side=legs)
        s.rect(ox, oy + 4 + 9, 16, 3, boots, 3)
    if spec.get('robe'):
        # A robe: the second layers of the body, arms and legs in the robe's colour, down to the feet
        r = rgb(spec['robe'])
        rt = rgb(spec['liseré'])
        s.box(16, 32, 8, 12, 4, top=r, bottom=None, front=r, back=r, side=r)
        s.rect(20, 43, 8, 1, rt, 2)
        s.rect(32, 43, 8, 1, rt, 2)
        s.rect(23, 36, 2, 8, rt, 2)
        for (ox, oy) in ((0, 32), (0, 48)):
            s.box(ox, oy, 4, 12, 4, top=r, bottom=None, front=r, back=r, side=r)
            s.rect(ox, oy + 4 + 10, 16, 2, rt, 2)
        s.box(40, 32, 4, 12, 4, top=r, bottom=None, front=r, back=r, side=r)
        s.box(48, 48, 4, 12, 4, top=r, bottom=None, front=r, back=r, side=r)
    if spec.get('gants'):
        pass
    return s.img


SPECS = {
    # id: look
    'armurier': dict(peau='#c8906a', cheveux='#3b2a1d', tunique='#6b6f78', liseré='#2b2d33', jambes='#3d3a38', bottes='#2a211a', tablier='#5b3a22', barbe='#3b2a1d',
                     ceinture='#2a211a', gants='#3a2a1d', manches='#6b6f78', yeux='#3a4f9c'),
    'mage': dict(peau='#e0b490', cheveux='#cfcfe8', tunique='#4a2a78', liseré='#d6b24a', jambes='#33204f', bottes='#241830', robe='#5b33a0',
                 chapeau=dict(forme='capuche', couleur='#4a2a78'), barbe='#e6e6f2', yeux='#7a3fd0', ceinture='#d6b24a', liseré_central=True),
    'enchanteur': dict(peau='#d9a982', cheveux='#e8e8ee', tunique='#1f3f8f', liseré='#e0c050', jambes='#16296a', bottes='#241830', robe='#2a4fb0',
                       barbe='#f0f0f4', yeux='#40b0d0', ceinture='#e0c050', liseré_central=True, chapeau=dict(forme='serre-tete', couleur='#e0c050')),
    'apothicaire': dict(peau='#d6a07a', cheveux='#9a9a8a', tunique='#3f7a3a', liseré='#2a4f26', jambes='#4a3a2a', bottes='#33261a', tablier='#d8d2bc',
                        lunettes='#2a2a2a', manches='#3f7a3a', gants='#8a6a4a', yeux='#3a6a4f'),
    'marchand_bazar': dict(peau='#c98a62', cheveux='#5a3216', tunique='#d0842a', liseré='#7a1f1f', jambes='#4a3a6a', bottes='#3a2a1a', rayures='#a8561a',
                           chapeau=dict(forme='bonnet', couleur='#b02a2a'), ceinture='#7a1f1f', barbe='#5a3216', yeux='#7a4a1a'),
    'joaillier': dict(peau='#e2b894', cheveux='#1f1a18', tunique='#1c1c24', liseré='#d6b24a', jambes='#1c1c24', bottes='#0f0f14', boutons='#e8c860',
                      lunettes='#c0a040', manches='#1c1c24', gants='#f0f0f0', yeux='#2a2a2a', ceinture='#d6b24a'),
    'forgeron': dict(peau='#b87a58', cheveux='#2a1810', tunique='#30302e', liseré='#1a1a18', jambes='#3a2e26', bottes='#1f1a14', tablier='#2a2724', barbe='#2a1810',
                     chapeau=dict(forme='serre-tete', couleur='#a02a2a'), manches='#b87a58', gants='#2a2724', yeux='#5a3a1a', ceinture='#5b3a22'),
    'palefrenier': dict(peau='#d09a72', cheveux='#6a4a22', tunique='#4a6a3a', liseré='#5b3a22', jambes='#6a5238', bottes='#3a2412', tablier='#7a5232',
                        chapeau=dict(forme='paille', couleur='#d8c070'), yeux='#4a6a3a', ceinture='#5b3a22'),
    'maitre_archer': dict(peau='#d8a880', cheveux='#8a5a2a', tunique='#2f5a34', liseré='#6a4a22', jambes='#4a3a22', bottes='#3a2a16', chapeau=dict(forme='capuche', couleur='#2f5a34'),
                          manches='#2f5a34', gants='#6a4a22', yeux='#3a6a4f', ceinture='#6a4a22'),
    'croupier': dict(peau='#e0b490', cheveux='#15110f', tunique='#7a1020', liseré='#e0c050', jambes='#15110f', bottes='#0c0a09', boutons='#e0c050',
                     manches='#f0ecdc', gants='#f4f4f4', yeux='#2a2a2a', ceinture='#15110f', liseré_central=True),
    'commissaire_priseur': dict(peau='#d6a47e', cheveux='#8a8a90', tunique='#3a2a4a', liseré='#d6b24a', jambes='#2a2030', bottes='#1c1420', boutons='#d6b24a',
                                lunettes='#c0a040', manches='#3a2a4a', yeux='#4a4a6a', ceinture='#d6b24a', barbe='#8a8a90'),
    'garde_imperial': dict(peau='#cf9870', cheveux='#2a1c12', tunique='#a01c1c', liseré='#d6b24a', jambes='#4a4a52', bottes='#25252a', manches='#8c929c', gants='#5a5f68',
                           chapeau=dict(forme='capuche', couleur='#8c929c'), yeux='#3a3a3a', ceinture='#25252a', liseré_central=True),
    'passant': dict(peau='#d2a078', cheveux='#4a3220', tunique='#7a6a4a', liseré='#4a3a22', jambes='#5a4a36', bottes='#3a2a1a', yeux='#3a5a8a', ceinture='#4a3a22'),
    'passante': dict(peau='#e2b894', cheveux='#8a4a22', tunique='#b0486a', liseré='#f0e4d0', jambes='#7a2a44', bottes='#3a2a1a', robe='#c45a7a', yeux='#3a7a5a',
                     ceinture='#f0e4d0', chapeau=dict(forme='serre-tete', couleur='#f0e4d0')),
    'bourgeois': dict(peau='#d9a982', cheveux='#2a2622', tunique='#2a4a7a', liseré='#d6b24a', jambes='#22222a', bottes='#14141a', boutons='#d6b24a', manches='#2a4a7a',
                      chapeau=dict(forme='bonnet', couleur='#2a4a7a'), yeux='#4a3a2a', ceinture='#d6b24a', barbe='#2a2622'),
    'ouvrier': dict(peau='#c48e66', cheveux='#5a4a3a', tunique='#8a7a5a', liseré='#5a4a30', jambes='#4a4238', bottes='#2a2218', tablier='#6a5a40', manches='#c48e66',
                    chapeau=dict(forme='paille', couleur='#c8b068'), yeux='#4a3a2a', ceinture='#3a2a1a', gants='#4a3a2a'),
    'courtisan': dict(peau='#e8c4a0', cheveux='#d8d0c0', tunique='#5a1a6a', liseré='#e8c860', jambes='#2a1a3a', bottes='#14101c', boutons='#e8c860', manches='#5a1a6a',
                      yeux='#6a3a9a', ceinture='#e8c860', liseré_central=True, gants='#f4f4f4'),
    'menestrel': dict(peau='#dcb08a', cheveux='#7a3a1a', tunique='#2a7a6a', liseré='#e0b040', jambes='#a03a2a', bottes='#3a2412', rayures='#1f5a4a', manches='#2a7a6a',
                      chapeau=dict(forme='bonnet', couleur='#a03a2a'), yeux='#3a5a3a', ceinture='#e0b040'),
    'pretre': dict(peau='#e0b898', cheveux='#9a9a9a', tunique='#e8e4d8', liseré='#c8a040', jambes='#d8d4c8', bottes='#6a5a4a', robe='#f0ece0', yeux='#4a6a9a',
                   ceinture='#c8a040', liseré_central=True),
}


def main():
    os.makedirs(OUT, exist_ok=True)
    sheet = Image.new('RGBA', (len(SPECS) * 72, 150), (232, 238, 244, 255))
    for i, (vid, spec) in enumerate(SPECS.items()):
        img = paint(spec, sum(ord(ch) * (k + 1) for k, ch in enumerate(vid)))
        img.save(os.path.join(OUT, vid + '.png'))
        # Front view for the contact sheet: head, body, arms, legs assembled
        front = Image.new('RGBA', (16, 32), (0, 0, 0, 0))
        for layer in (0, 1):
            dx = 32 if layer else 0
            def paste(src, dst):
                box = img.crop(src)
                front.alpha_composite(box, dst)
            head = img.crop((8 + dx, 8, 16 + dx, 16))
            front.alpha_composite(head, (4, 0))
            body_y = 20 + (12 if layer else 0)
            front.alpha_composite(img.crop((20, body_y, 28, body_y + 12)), (4, 8))
            front.alpha_composite(img.crop((44, 20 + (12 if layer else 0), 48, 32 + (12 if layer else 0))), (0, 8))
            front.alpha_composite(img.crop((36 + (12 if layer else 0), 52, 40 + (12 if layer else 0), 64)), (12, 8))
            front.alpha_composite(img.crop((4, 20 + (12 if layer else 0), 8, 32 + (12 if layer else 0))), (4, 20))
            front.alpha_composite(img.crop((20, 52 + (0 if layer == 0 else 0), 24, 64)), (8, 20)) if layer == 0 else None
        big = front.resize((64, 128), Image.NEAREST)
        sheet.alpha_composite(big, (i * 72 + 4, 10))
    sheet.save(os.path.join(HERE, 'apercu.png'))
    print('ok', len(SPECS), 'skins ->', OUT)


if __name__ == '__main__':
    sys.exit(main())
