"""Planches isometriques de plans, deux angles opposes, pour REGARDER un batiment (rendus voxel, pas des captures du jeu).

    python -I -X utf8 mod/tools/planches_plans.py <dossier de sortie> [cle...]

Une cle est un chemin de pack sans le niveau, tel que le jeu le lit : `pagoda/military/barracks`. Sans cle : toutes les
casernes de interregne_caserne/index.txt. Une planche par cle, les niveaux de gauche a droite :
rangee 1 vue du nord-est, rangee 2 vue du sud-ouest, rangee 3 (casernes et fermes) le plan du jar MineColonies.
Les blocs Domum prennent la matiere ecrite dans leur entite ; un bloc sans texture vanilla est gris.
"""
import contextlib
import io
import multiprocessing
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from PIL import Image, ImageDraw  # noqa: E402

import merge_barracks as M  # noqa: E402
import plans_joueur as P  # noqa: E402
import render_relais as RR  # noqa: E402

WIDTH = 500
_face, _boxes = RR.face_textures, RR.boxes


def face_textures(name, props):
    if name.startswith('minecolonies:blockhut'):
        return (RR.T.solid((200, 40, 40, 255)),) * 3
    if name.startswith('minecolonies:') or name.startswith('structurize:'):
        return (RR.T.solid((150, 110, 70, 255)),) * 3
    with contextlib.redirect_stdout(io.StringIO()):
        for candidate in (name, name.replace('_stairs', '_planks'), name.replace('_slab', '_planks'), name.replace('_fence', '_planks'),
                          name.replace('_slab', 's').replace('_stairs', 's').replace('_wall', 's'), name.replace('_wood', '_log')):
            faces = _face(candidate, props)
            if faces[1].getpixel((0, 0)) != (255, 0, 255, 255):
                return tuple(f if f.getpixel((0, 0)) != (255, 0, 255, 255) else faces[1] for f in faces)
    return (RR.T.solid((140, 140, 140, 255)),) * 3


def boxes(name, props):
    try:
        return _boxes(name, props)
    except KeyError:
        return [(0, 0, 0, 16, 16, 16)]


class Everywhere:
    def __contains__(self, _):
        return True


# scene() pose le terrain elle-meme, a sa vraie hauteur
RR.face_textures, RR.boxes, RR.NO_LAWN = face_textures, boxes, Everywhere()


def scene(root, turns, ground):
    flat, (sx, sy, sz) = M.decode(root)
    material = {}
    for t in root['tile_entities']:
        data = t.get('textureData')
        if data:
            material[(int(t['x']), int(t['y']), int(t['z']))] = str(next(iter(data.values())))
    palette = [M.rotate_state(e, turns) for e in root['palette']]
    blocks = {}
    for i, p in enumerate(flat):
        name = str(palette[p]['Name'])
        if name in M.AIRS or name.startswith('structurize:block') and 'substitution' in name or name == 'minecraft:barrier':
            continue
        x, z, y = i % sx, (i // sx) % sz, i // (sx * sz)
        props = {str(k): str(v) for k, v in palette[p].get('Properties', {}).items()}
        if name.startswith('domum_ornamentum:'):
            base = material.get((x, y, z), 'minecraft:spruce_planks')
            stairs = 'shingle' in name and 'slab' not in name and 'facing' in props
            name = base + '_stairs' if stairs else base
        rx, rz = (x, z) if turns == 0 else (sx - 1 - x, sz - 1 - z)
        blocks[(rx + 2, y, rz + 2)] = (name, props)
    # Le terrain a sa vraie hauteur : ce que le plan enterre ne se voit pas, ce qui flotte se voit
    for x in range(sx + 4):
        for z in range(sz + 4):
            rx, rz = (x - 2, z - 2) if turns == 0 else (sx + 1 - x, sz + 1 - z)
            inside = 0 <= rx < sx and 0 <= rz < sz
            if not inside or 0 <= ground < sy and 'substitution' in str(palette[flat[(ground * sz + rz) * sx + rx]]['Name']):
                blocks[(x, ground, z)] = ('minecraft:grass_block', {})
    return {p: b for p, b in blocks.items() if p[1] >= ground - 1}, (sx + 4, sy, sz + 4), M.offset(root)


def picture(key, root, turns, title):
    if root is None:
        return Image.new('RGB', (WIDTH, 60), (200, 200, 200))
    RR.load = lambda _level: scene(root, turns, P.ground(key, root))
    img = RR.finish(RR.render_level(1, margin=0)[0])
    img = img.resize((WIDTH, max(1, img.height * WIDTH // img.width)), Image.LANCZOS)
    ImageDraw.Draw(img).text((6, 4), title, fill=(20, 20, 20))
    return img


def sheet(job):
    out, key = job
    RR.T = RR.T or RR.Textures()
    RR.S, RR.H = 8, 12.8
    # Un decor n'a pas de niveau
    levels = [n for n in range(1, 6) if P.exists(key + str(n))] or ['']
    rows = [[picture(key + str(n), P.load(key + str(n)), t, '%s%s %s' % (key, n, 'nord-est' if t == 0 else 'sud-ouest')) for n in levels] for t in (0, 2)]
    if P.replaced(key + str(levels[0])):
        rows += [[picture(key + str(n), P.load_stock(key + str(n)), 0, 'jar %s%s' % (key, n)) for n in levels]]
    heights = [max(i.height for i in row) for row in rows]
    page = Image.new('RGB', (len(levels) * (WIDTH + 6), sum(heights) + 6 * len(rows)), (255, 255, 255))
    y = 0
    for row, h in zip(rows, heights):
        for n, img in enumerate(row):
            page.paste(img, (n * (WIDTH + 6), y + h - img.height))
        y += h + 6
    path = os.path.join(out, key.replace('/', '_') + '.png')
    page.save(path)
    return path


def main():
    out, keys = sys.argv[1], sys.argv[2:]
    os.makedirs(out, exist_ok=True)
    if not keys:
        with open(os.path.join(M.OUT, 'index.txt'), encoding='utf8') as f:
            keys = f.read().split()
    with multiprocessing.Pool(min(8, os.cpu_count() or 1)) as pool:
        for path in pool.imap_unordered(sheet, [(out, k) for k in keys]):
            print(path)


if __name__ == '__main__':
    main()
