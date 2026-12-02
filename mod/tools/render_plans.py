"""Top-down plans of the five levels of a building, street at the bottom: where the door is in the shared box.

Run from the repo root:  python -I -X utf8 mod/tools/render_plans.py <folder> <stem> <out.png> [blueprint dir]
e.g.  python -I -X utf8 mod/tools/render_plans.py commerce relais mod/docs/blueprints-entree-bord/relais_plans.png
Needs `pip install nbtlib pillow numpy` and the vanilla client jar (see render_relais.py). The optional last argument
reads the blueprints from another folder (an old version extracted with git show, for a before/after sheet).

Each cell is the colour of the highest block of its column, darker when lower. Frame: the shared box. Red: the hut.
Yellow: the door bay found by check_blueprints.entrance(), the line below the frame is the front edge (the street).
The isometric renders (render_*.py) show the street front only; this shows what grows behind and to the sides.
"""
import contextlib
import io
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtlib  # noqa: E402
import numpy as np  # noqa: E402
from PIL import Image, ImageDraw, ImageFont  # noqa: E402

import check_blueprints as C  # noqa: E402
import render_relais as RR  # noqa: E402

CELL = 14
HUT = 'minecolonies:colonybuilding'


def colour(name, props, cache={}):
    if name not in cache:
        with contextlib.redirect_stdout(io.StringIO()):
            try:
                img = RR.face_textures(name, props)[0]
                rgba = np.array(img.convert('RGBA')).reshape(-1, 4)
                rgba = rgba[rgba[:, 3] > 0]
                c = tuple(int(v) for v in rgba[:, :3].mean(axis=0)) if len(rgba) else None
            except Exception:  # noqa: BLE001 - any block the renderer does not know
                c = None
        if c is None or c == (255, 0, 255):
            h = hash(name) & 0xffffff
            c = (90 + (h & 0x7f), 90 + ((h >> 8) & 0x7f), 90 + ((h >> 16) & 0x7f))
        cache[name] = c
    return cache[name]


def plan(path, title):
    root = nbtlib.load(path)
    g = C.decode(root)
    sx, sy, sz = int(root['size_x']), int(root['size_y']), int(root['size_z'])
    hut = [t for t in root['tile_entities'] if str(t.get('id', '')) == HUT][0]
    hx, hz = int(hut['x']), int(hut['z'])
    bay, gap, problems = C.entrance(root, g)
    pad, head = 12, 30
    w, h = sx * CELL + 2 * pad, sz * CELL + 2 * pad + head + 26
    img = Image.new('RGB', (w, h), (236, 240, 245))
    d = ImageDraw.Draw(img)
    font = ImageFont.load_default()

    def at(x, z):  # north (the street, z=0 of the box) at the bottom
        return pad + x * CELL, head + pad + (sz - 1 - z) * CELL

    for x in range(sx):
        for z in range(sz):
            for y in range(sy - 1, -1, -1):
                b = g[(x, y, z)]
                if b[0] not in C.EMPTY:
                    r, gg, bb = colour(*b)
                    k = 0.55 + 0.45 * y / max(1, sy - 1)
                    px, pz = at(x, z)
                    d.rectangle([px, pz, px + CELL - 1, pz + CELL - 1], fill=(int(r * k), int(gg * k), int(bb * k)))
                    break
    x0, z0 = at(0, sz - 1)
    d.rectangle([x0 - 1, z0 - 1, x0 + sx * CELL, z0 + sz * CELL], outline=(40, 40, 40), width=2)
    px, pz = at(hx, hz)
    d.rectangle([px + 2, pz + 2, px + CELL - 3, pz + CELL - 3], fill=(220, 30, 30))
    if bay:
        px, pz = at(bay[0], bay[2])
        d.rectangle([px, pz, px + CELL - 1, pz + CELL - 1], outline=(255, 210, 0), width=3)
    sy0 = head + pad + sz * CELL + 4
    d.text((pad, sy0), 'rue (bord avant de l\'emprise)', fill=(60, 60, 60), font=font)
    d.text((pad, 8), title, fill=(20, 20, 20), font=font)
    d.text((pad, 18), ('porte a %d bloc(s) du bord' % gap) if bay else 'porte introuvable', fill=(20, 20, 20) if bay and not problems else (200, 0, 0), font=font)
    return img


def main():
    if len(sys.argv) < 4:
        raise SystemExit(__doc__)
    folder, stem, out = sys.argv[1:4]
    src = sys.argv[4] if len(sys.argv) > 4 else os.path.join(RR.ROOT, 'mod', 'src', 'main', 'resources', 'blueprints', 'interregne', 'interregne', folder)
    RR.T = RR.Textures()
    imgs = [plan(os.path.join(src, '%s%d.blueprint' % (stem, n)), '%s niveau %d' % (stem, n)) for n in range(1, 6)]
    sheet = Image.new('RGB', (sum(i.width for i in imgs) + 10 * 4, max(i.height for i in imgs)), (255, 255, 255))
    x = 0
    for i in imgs:
        sheet.paste(i, (x, 0))
        x += i.width + 10
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    sheet.save(out, optimize=True)
    print('wrote', out, sheet.size)


if __name__ == '__main__':
    main()
