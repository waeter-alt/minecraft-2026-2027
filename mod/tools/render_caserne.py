"""Isometric voxel renders of the merged barracks (merge_barracks.py) of one style (NOT in-game screenshots).

Run from the repo root:  python -I -X utf8 mod/tools/render_caserne.py medievalspruce [alt] [levels...]
                    or:  python -I -X utf8 mod/tools/render_caserne.py cavern/military/megahall/barracks [levels...]
(a line of interregne_caserne/index.txt)
Same renderer as the Relais (render_relais.py); textures come from the vanilla client jar, so MineColonies/Domum blocks
are drawn with a stand-in texture: the picture is for the shape (towers, walls, roofs), not the materials.
Writes screenshots/caserne/<style>[_<subfolder>]_<prefix>barracks_niveau1..5.png and ..._planche.png.
"""
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtlib  # noqa: E402

import render_relais as RR  # noqa: E402

ROOT = RR.ROOT
RR.OUT = os.path.join(ROOT, 'screenshots', 'caserne')
AIR = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air', 'structurize:blocksubstitution', 'structurize:blocksolidsubstitution'}
KEY = 'medievalspruce/military/barracks'

_face = RR.face_textures


def face_textures(name, props):
    n = name.split(':')[1]
    if name.startswith('minecolonies:blockhut'):
        return (RR.T.solid((200, 40, 40, 255)),) * 3
    if name.startswith('domum_ornamentum:') or name.startswith('structurize:') or name.startswith('minecolonies:'):
        return (RR.T.get('spruce_planks'),) * 3 if n != 'shingle' else (RR.T.get('deepslate_tiles'),) * 3
    return _face(name, props)


RR.face_textures = face_textures


def load(level):
    path = os.path.join(ROOT, 'mod', 'src', 'main', 'resources', 'interregne_caserne', *(KEY + '%d.blueprint' % level).split('/'))
    root = nbtlib.load(path)
    sx, sy, sz = int(root['size_x']), int(root['size_y']), int(root['size_z'])
    palette = []
    for e in root['palette']:
        props = {str(k): str(v) for k, v in e['Properties'].items()} if 'Properties' in e else {}
        palette.append((str(e['Name']), props))
    idx = []
    for v in root['blocks']:
        v = int(v) & 0xffffffff
        idx.append(v >> 16)
        idx.append(v & 0xffff)
    off = root['optional_data']['structurize']['primary_offset']
    blocks = {}
    for y in range(sy):
        for z in range(sz):
            for x in range(sx):
                entry = palette[idx[(y * sz + z) * sx + x]]
                if entry[0] not in AIR:
                    blocks[(x, y, z)] = entry
    return blocks, (sx, sy, sz), (int(off['x']), int(off['y']), int(off['z']))


RR.load = load

if __name__ == '__main__':
    args = sys.argv[1:]
    if args and '/' in args[0]:
        KEY = args.pop(0)
    elif args:
        style = args.pop(0)
        prefix = args.pop(0) if args and not args[0].isdigit() else ''
        KEY = '%s/military/%sbarracks' % (style, prefix)
    NAME = KEY.replace('/military/', '_').replace('/', '_')
    RR.TITLES = {lvl: 'Caserne %s - niveau %d' % (KEY.replace('/military/', ' '), lvl) for lvl in range(1, 6)}
    sys.argv = [sys.argv[0]] + args
    RR.main()
    for f in os.listdir(RR.OUT):
        if f.startswith('relais_'):
            target = os.path.join(RR.OUT, '%s_%s' % (NAME, f[len('relais_'):]))
            if os.path.exists(target):
                os.remove(target)
            shutil.move(os.path.join(RR.OUT, f), target)
