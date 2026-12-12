"""Texture 64x64 of the arena airdrop crate (T12), painted pixel by pixel (nothing taken from vanilla), on the UV layout
of the vanilla chest model that the provisional renderer reuses: lid box at (0,0) 14x5x14, bottom box at (0,19) 14x10x14,
lock box at (0,0) 2x4x1. Imperial look: crimson-lacquered planks, gold rim and bands, gold lock with a dark keyhole.
Usage: python -I gen_coffre_largage_texture.py <out_png>
"""
import random
import sys

from PIL import Image

rng = random.Random(1212)
img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))

WOOD = [(122, 28, 30), (136, 34, 34), (146, 40, 38), (112, 24, 28)]
SEAM = (70, 14, 18)
GOLD = (232, 184, 62)
GOLD_LIGHT = (252, 222, 120)
GOLD_DARK = (168, 118, 34)
KEYHOLE = (34, 18, 12)


def px(x, y, c):
    img.putpixel((x, y), c + (255,))


def planks(x0, y0, w, h, vertical=False):
    """Lacquered planks, 4 px wide, with a little grain and dark seams between boards."""
    for y in range(h):
        for x in range(w):
            along, across = (y, x) if vertical else (x, y)
            if across % 4 == 3:
                c = SEAM
            else:
                base = WOOD[(across // 4) % len(WOOD)]
                d = rng.randint(-8, 8) + (6 if along % 7 == 0 else 0)
                c = tuple(max(0, min(255, v + d)) for v in base)
            px(x0 + x, y0 + y, c)


def rim(x0, y0, w, h):
    """Gold one-pixel frame, lit on top/left, shaded on bottom/right."""
    for x in range(w):
        px(x0 + x, y0, GOLD_LIGHT)
        px(x0 + x, y0 + h - 1, GOLD_DARK)
    for y in range(h):
        px(x0, y0 + y, GOLD_LIGHT if y < h - 1 else GOLD_DARK)
        px(x0 + w - 1, y0 + y, GOLD_DARK)


def band(x0, y0, w, h, at, vertical=True):
    """Gold strap two pixels wide across the face, at offset `at`."""
    if vertical:
        for y in range(h):
            px(x0 + at, y0 + y, GOLD)
            px(x0 + at + 1, y0 + y, GOLD_DARK)
    else:
        for x in range(w):
            px(x0 + x, y0 + at, GOLD)
            px(x0 + x, y0 + at + 1, GOLD_DARK)


def box(u, v, w, h, d):
    """Paints the six faces of a model box laid out the vanilla way from (u, v)."""
    faces_top = [(u + d, v, w, d), (u + d + w, v, w, d)]
    faces_side = [(u, v + d, d, h), (u + d, v + d, w, h), (u + d + w, v + d, d, h), (u + d + w + d, v + d, w, h)]
    for fx, fy, fw, fh in faces_top:
        planks(fx, fy, fw, fh, vertical=True)
        band(fx, fy, fw, fh, fw // 2 - 1)
        rim(fx, fy, fw, fh)
    for fx, fy, fw, fh in faces_side:
        planks(fx, fy, fw, fh)
        if fw >= 10:
            band(fx, fy, fw, fh, fw // 2 - 1)
        rim(fx, fy, fw, fh)


box(0, 0, 14, 5, 14)
box(0, 19, 14, 10, 14)

# lock (2x4x1 at 0,0): plain gold block, keyhole on its front face (u+d .. +w, v+d .. +h) = (1..3, 1..5)
for y in range(0, 5):
    for x in range(0, 6):
        px(x, y, GOLD if (x + y) % 3 else GOLD_LIGHT)
px(1, 2, KEYHOLE)
px(2, 2, KEYHOLE)
px(1, 3, KEYHOLE)
for x in range(0, 6):
    px(x, 4, GOLD_DARK)

img.save(sys.argv[1])
