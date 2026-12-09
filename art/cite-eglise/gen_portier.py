"""Skin du portier des portails : 64 x 64, bras larges. Robe violette à liseré d'or, capuche, longue barbe blanche.
Usage : python art/cite-eglise/gen_portier.py   (écrit le skin dans art/cite-eglise/ et dans les assets du mod ; à ouvrir dans Blockbench pour retoucher)"""
import os
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "mod", "src", "main", "resources", "assets", "interregne", "textures", "entity", "vendeur")


def c(h):
    h = h.lstrip('#')
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


ROBE, ROBE_D, ROBE_L = c('5a3a8c'), c('46296f'), c('7650a8')
GOLD, GOLD_D = c('e8b838'), c('b8902a')
SKIN, SKIN_D = c('e0b890'), c('c89c74')
BEARD, BEARD_D = c('f2f0ea'), c('cfcbc0')
EYE = c('2a3a68')
CLEAR = (0, 0, 0, 0)

im = Image.new("RGBA", (64, 64), CLEAR)


def rect(x, y, w, h, col):
    for yy in range(y, y + h):
        for xx in range(x, x + w):
            im.putpixel((xx, yy), col)


# Body parts in robe cloth: torso, both arms, both legs (base layer)
for (x, y, w, h) in ((16, 16, 24, 16), (40, 16, 16, 16), (32, 48, 16, 16), (0, 16, 16, 16), (16, 48, 16, 16)):
    rect(x, y, w, h, ROBE)
# a little shading on the sides and a gold belt and hem
for (x0, w) in ((16, 4), (28, 4)):
    rect(x0, 20, w, 12, ROBE_D)
rect(16, 29, 24, 1, GOLD)
rect(16, 30, 24, 1, GOLD_D)
rect(20, 20, 8, 1, GOLD)          # collar (front)
rect(32, 20, 8, 1, GOLD)          # collar (back)
rect(26, 21, 2, 8, GOLD_D)        # the stole down the front
# Hands are bare
rect(44, 28, 4, 4, SKIN)
rect(36, 60, 4, 4, SKIN)
rect(48, 28, 4, 4, SKIN_D)
rect(40, 60, 4, 4, SKIN_D)
# Sleeves' gold cuffs
rect(44, 27, 4, 1, GOLD)
rect(36, 59, 4, 1, GOLD)
# Legs: the robe hangs to the boots
rect(4, 28, 4, 4, ROBE_D)
rect(20, 60, 4, 4, ROBE_D)

# Head: skin on every face, hood over it
rect(0, 0, 32, 16, SKIN)
rect(8, 8, 8, 8, SKIN)
# Face: eyes, brows, nose
im.putpixel((9, 11), EYE); im.putpixel((10, 11), EYE)
im.putpixel((13, 11), EYE); im.putpixel((14, 11), EYE)
rect(9, 10, 2, 1, BEARD_D); rect(13, 10, 2, 1, BEARD_D)
im.putpixel((11, 12), SKIN_D); im.putpixel((12, 12), SKIN_D)
# Beard and moustache
rect(8, 13, 8, 3, BEARD)
rect(10, 12, 4, 1, BEARD)
rect(9, 15, 6, 1, BEARD_D)
# Hood layer (second layer of the head): every face but the opening of the front one
rect(32, 0, 32, 16, ROBE)
rect(40, 8, 8, 8, CLEAR)
rect(40, 8, 8, 1, ROBE_L)         # hood's rim above the brow
rect(40, 8, 1, 8, ROBE)           # and down both cheeks
rect(47, 8, 1, 8, ROBE)
rect(40, 0, 8, 8, ROBE_L)         # top of the hood
rect(32, 8, 8, 8, ROBE_D)         # sides
rect(48, 8, 8, 8, ROBE_D)
rect(40, 15, 8, 1, CLEAR)
# Gold trim along the hood's front edge
rect(41, 8, 6, 1, GOLD)
# Beard hanging over the robe: second layer of the body
rect(20, 36, 8, 5, BEARD)
rect(21, 41, 6, 2, BEARD_D)

os.makedirs(OUT, exist_ok=True)
im.save(os.path.join(HERE, "portier_portails.png"))
im.save(os.path.join(OUT, "portier_portails.png"))
print("portier_portails.png")
