"""Texture 16x16 of the arena baseball bat (T10), painted pixel by pixel (nothing taken from vanilla). Provisional
flat item drawn on the diagonal like vanilla tools (handle bottom-left, barrel top-right), until the Blockbench model
of lot 7. Light ash wood with a darker grain, black grip tape with a red stripe, a knob at the end of the handle.
Usage: python -I gen_batte_texture.py <out_png>
"""
import sys

from PIL import Image

img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))

OUTLINE = (58, 36, 20)
WOOD = (214, 172, 112)
WOOD_LIGHT = (238, 204, 148)
WOOD_DARK = (170, 124, 70)
TAPE = (34, 30, 32)
TAPE_LIGHT = (70, 64, 66)
STRIPE = (178, 34, 38)
KNOB = (120, 78, 42)


def px(x, y, c):
    img.putpixel((x, 15 - y), c + (255,))


# Each pixel is placed by where it falls along the diagonal (0 = knob, bottom-left, 15 = barrel end, top-right) and
# how far across it, in pixels; the bat's half-width grows from the handle to the barrel.
def half_width(along):
    if along < 1.5:
        return 1.3    # knob
    if along < 6.5:
        return 0.75   # thin taped handle
    if along < 9.5:
        return 0.75 + (along - 6.5) * 0.3
    return 1.75


for y in range(16):
    for x in range(16):
        along = (x + y) / 2
        across = (x - y) / 2
        if along > 14.6:
            continue
        hw = half_width(along)
        if abs(across) > hw + 0.75:
            continue
        if abs(across) > hw or along > 14.0:
            c = OUTLINE
        elif along < 1.5:
            c = KNOB
        elif along < 6.5:
            c = STRIPE if 3.5 <= along < 4.5 else (TAPE_LIGHT if across < 0 else TAPE)
        else:
            c = WOOD_LIGHT if across < -0.6 else (WOOD_DARK if across > 0.6 else WOOD)
            if 11.5 <= along < 12.0 and abs(across) < 0.6:
                c = WOOD_DARK
        px(x, y, c)

img.save(sys.argv[1])
