"""Isometric voxel renders of the Mine à couronnes blueprints (NOT in-game screenshots): whole views, close-ups, cuts.

Run from the repo root:  python -I -X utf8 mod/tools/render_mine.py LEVEL [options]
  --rot K           turn the building K quarter turns clockwise first (the camera always looks from the north-east:
                    rot 0 shows the north and east faces, rot 2 the south and west ones)
  --cut Y           leave out everything from hut-relative height Y up (look into rooms and the adit)
  --keep-x A B      keep only hut-relative x in A..B (a slice: look into the adit from the side)
  --keep-z A B      same along z
  --scale S         pixels per half block (default 22; 44 for close-ups)
  --focus X Y Z W H crop a W x H pixel window centred on the hut-relative block X Y Z
  --fill F          show the stock pile at F (0..1) of the bin
  --name NAME       output file name (screenshots/mine/NAME.png)
  --under           also draw what lies under the ground (the shaft); hidden by default, the lawn stands for it
  --file PATH       render any blueprint instead (e.g. a stock MineColonies hut extracted from the jar, to study its
                    style); Domum blocks take the vanilla textures named by their tile entity, LEVEL is then ignored
Same renderer as the Relais (render_relais.py): it proves shapes and placement, not in-game looks or orientation of
every block (see feedback in procedure-nouvelle-hutte.md: the roof check is check_blueprints.py).
"""
import argparse
import glob
import io
import json
import os
import zipfile
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtlib  # noqa: E402
from PIL import Image  # noqa: E402

import render_relais as RR  # noqa: E402

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources')
SRC = os.path.join(RES, 'blueprints', 'interregne', 'interregne', 'mine')
PILE = os.path.join(RES, 'data', 'interregne', 'mine_pile.json')
RR.OUT = os.path.join(RR.ROOT, 'screenshots', 'mine')
RR.MATERIAL['spruce'] = ('spruce_planks',) * 3
RR.SPECIAL.update({
    'cauldron': ('cauldron_top', 'cauldron_side', 'cauldron_bottom'),
    'anvil': ('anvil_top', 'anvil', 'anvil'),
    'blast_furnace': ('blast_furnace_top', 'blast_furnace_front_on', 'blast_furnace_top'),
    'smoker': ('smoker_top', 'smoker_front', 'smoker_bottom'),
    'ladder': ('ladder',) * 3,
})
TURN = {'north': 'east', 'east': 'south', 'south': 'west', 'west': 'north'}

_face, _boxes = RR.face_textures, RR.boxes


DOMUM = zipfile.ZipFile(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'libs', 'domum-ornamentum-1.0.223-snapshot-main.jar'))
DOMUM_TEX = {os.path.basename(f)[:-4]: f for f in DOMUM.namelist() if '/textures/block/' in f and f.endswith('.png')}
ALIAS = {'spruce_wood': 'spruce_log', 'oak_wood': 'oak_log', 'dark_oak_wood': 'dark_oak_log', 'stripped_spruce_wood': 'stripped_spruce_log',
         'stripped_oak_wood': 'stripped_oak_log', 'stripped_dark_oak_wood': 'stripped_dark_oak_log', 'chest': 'barrel_side'}
CREATE = zipfile.ZipFile(sorted(glob.glob(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'libs', 'create-1.21.1-*.jar')))[-1])  # whichever version libs/ holds
TINY = ('_button', '_sign', 'wall_torch', 'torch', 'potted_', 'redstone_wire', 'tripwire', 'lever')


def tex_of(block):
    """Side texture of a vanilla block id named in a Domum textureData ('minecraft:spruce_log' -> spruce_log)."""
    ns, n = block.split(':')
    if ns == 'domum_ornamentum':
        key = 'domum:' + n
        if key not in RR.T.cache:
            try:
                data = DOMUM.read(DOMUM_TEX[n])
                RR.T.cache[key] = Image.open(io.BytesIO(data)).convert('RGBA').resize((16, 16), Image.NEAREST)
            except KeyError:
                RR.T.cache[key] = RR.T.get(n.replace('_extra', ''))
        return RR.T.cache[key]
    n = ALIAS.get(n, n)
    for c in (n, n + '_side', n + '_top', n.replace('_block', '')):
        try:
            RR.T.zip.getinfo('assets/minecraft/textures/block/%s.png' % c)
            return RR.T.get(c)
        except KeyError:
            pass
    return RR.T.get(n)


def ctex(n):
    """A Create block texture (first frame of an animated one)."""
    key = 'create:' + n
    if key not in RR.T.cache:
        img = Image.open(io.BytesIO(CREATE.read('assets/create/textures/block/%s.png' % n))).convert('RGBA')
        RR.T.cache[key] = img.crop((0, 0, img.width, img.width)).resize((16, 16), Image.NEAREST)
    return RR.T.cache[key]


def disc(axis, r, lo, hi, step=2):
    """A wheel as stacked boxes (1/16 block): radius r around the block centre, lo..hi along its axis. Create's wheels
    are bigger than their block (water wheel 2 blocks across, large cogwheel 1.9, crushing wheel 2.1)."""
    out = []
    for a in range(-r, r, step):
        m = max(abs(a), abs(a + step))
        if m > r:
            continue
        h = int(round((r * r - min(abs(a), abs(a + step)) ** 2) ** 0.5))
        u0, u1, v0, v1 = 8 + a, 8 + a + step, 8 - h, 8 + h
        out.append({'x': (lo, v0, u0, hi, v1, u1), 'y': (u0, lo, v0, u1, hi, v1), 'z': (u0, v0, lo, u1, v1, hi)}[axis])
    return out


AXLE = {'x': (0, 6, 6, 16, 10, 10), 'y': (6, 0, 6, 10, 16, 10), 'z': (6, 6, 0, 10, 10, 16)}


def framed(frame, infill, cross):
    """Timber-frame face: infill with a 2 px border of the frame wood, plus an X for double_crossed."""
    img = infill.copy()
    fp = frame.load()
    px = img.load()
    for i in range(16):
        for j in range(16):
            edge = i < 2 or j < 2 or i > 13 or j > 13
            diag = cross and (abs(i - j) <= 1 or abs(i + j - 15) <= 1)
            if edge or diag:
                px[i, j] = fp[i, j]
    return img


def face_textures(name, props):
    ns, n = name.split(':')
    tex = dict(props.get('_tex', ()))
    if ns == 'domum_ornamentum' and tex:
        wood = tex.get('oak_planks') or next(iter(tex.values()))
        if n.startswith('shingle'):
            return (tex_of(tex.get('clay') or tex.get('dark_oak_planks') or wood),) * 3
        infill = tex.get('dark_oak_planks') or wood
        if n in ('plain', 'framed', 'double_crossed', 'one_crossed_lr', 'one_crossed_rl', 'side_framed', 'up_gated', 'down_gated',
                 'horizontal_plain', 'vertical_plain', 'side_framed_horizontal', 'four_panel', 'framed_light'):
            img = framed(tex_of(wood), tex_of(infill), n in ('double_crossed', 'one_crossed_lr', 'one_crossed_rl'))
            return (img,) * 3
        return (tex_of(infill),) * 3
    if ns == 'create':
        c = {'shaft': ('axis_top', 'axis', 'axis_top'), 'cogwheel': ('cogwheel', 'cogwheel', 'cogwheel'),
             'large_cogwheel': ('large_cogwheel', 'large_cogwheel', 'large_cogwheel'), 'gearbox': ('andesite_casing', 'gearbox', 'andesite_casing'),
             'millstone': ('millstone', 'millstone', 'gearbox'), 'crushing_wheel': ('crushing_wheel_plates',) * 3,
             'mechanical_press': ('mechanical_press_top', 'mechanical_press_side', 'mechanical_press_bottom'),
             'depot': ('depot_top', 'depot_side', 'andesite_casing'), 'hand_crank': ('axis_top', 'axis', 'axis')}.get(n)
        if n == 'water_wheel':
            return RR.T.get('spruce_planks'), RR.T.get('spruce_planks'), RR.T.get('stripped_spruce_log')
        if c:
            return tuple(ctex(t) for t in c)
    if ns == 'minecolonies':
        if 'rack' in n:
            return RR.T.get('barrel_top'), RR.T.get('barrel_side'), RR.T.get('barrel_top')
        return RR.T.get('chiseled_stone_bricks'), RR.T.get('chiseled_stone_bricks'), RR.T.get('stone')
    if n.endswith('_door'):
        return (RR.T.get(n + ('_top' if props.get('half') == 'upper' else '_bottom')),) * 3
    if n == 'hopper':
        return RR.T.get('hopper_top'), RR.T.get('hopper_outside'), RR.T.get('hopper_outside')
    if n == 'smithing_table':
        return RR.T.get('smithing_table_top'), RR.T.get('smithing_table_front'), RR.T.get('smithing_table_bottom')
    if n in ALIAS:
        return (tex_of('minecraft:' + n),) * 3
    if n == 'blocksolidsubstitution':
        return RR.T.get('dirt'), RR.T.get('dirt'), RR.T.get('dirt')
    if n == 'mine_couronnes':
        return RR.T.get('raw_gold_block'), RR.T.get('chiseled_stone_bricks'), RR.T.get('stone')
    if n == 'pile' or n == 'heavy_weighted_pressure_plate':
        return (RR.T.get('gold_block'),) * 3
    if n == 'rail':
        img = RR.T.get('rail')
        if props.get('shape') == 'east_west':
            img = img.rotate(90)
        return (img,) * 3
    return _face(name, props)


def boxes(name, props):
    ns, n = name.split(':')
    if ns == 'create':
        a = props.get('axis') or {'east': 'x', 'west': 'x', 'north': 'z', 'south': 'z'}.get(props.get('facing'), 'y')
        if n == 'shaft':
            return [AXLE[a]]
        if n == 'cogwheel':
            return [AXLE[a]] + disc(a, 9, 5, 11)
        if n == 'large_cogwheel':
            return [AXLE[a]] + disc(a, 15, 5, 11)
        if n == 'water_wheel':
            return [AXLE[a]] + disc(a, 16, 2, 14)
        if n == 'crushing_wheel':
            return disc(a, 17, 0, 16)
        if n == 'mechanical_press':
            return [(0, 2, 0, 16, 16, 16)]
        if n == 'depot':
            return [(0, 0, 0, 16, 13, 16)]
        if n == 'millstone':
            return [(0, 0, 0, 16, 10, 16), (-1, 10, -1, 17, 16, 17)]
        if n == 'hand_crank':
            f = props.get('facing', 'up')
            stub = {'west': (0, 6, 6, 5, 10, 10), 'east': (11, 6, 6, 16, 10, 10), 'north': (6, 6, 0, 10, 10, 5), 'south': (6, 6, 11, 10, 10, 16)}.get(f, (6, 0, 6, 10, 5, 10))
            arm = {'west': (1, 2, 7, 3, 14, 9), 'east': (13, 2, 7, 15, 14, 9), 'north': (7, 2, 1, 9, 14, 3), 'south': (7, 2, 13, 9, 14, 15)}.get(f, (2, 1, 7, 14, 3, 9))
            return [stub, arm]
        return [(0, 0, 0, 16, 16, 16)]
    if n == 'water' and props.get('level', '0') != '0':
        return [(0, 0, 0, 16, max(2, round((8 - int(props['level'])) * 16 / 9)), 16)]
    if n == 'rail':
        return [(0, 0, 0, 16, 1, 16)]
    if n == 'vanilla_stairs_compat':
        return _boxes('minecraft:x_stairs', props)
    if n.endswith('_door'):
        return [{'north': (0, 0, 13, 16, 16, 16), 'south': (0, 0, 0, 16, 16, 3), 'east': (0, 0, 0, 3, 16, 16),
                 'west': (13, 0, 0, 16, 16, 16)}[props.get('facing', 'north')]]
    if n == 'pile':
        return [(1, 0, 1, 15, 11, 15)]
    if n.endswith('pressure_plate'):
        return [(1, 0, 1, 15, 1, 15)]
    if n == 'hopper':
        return [(0, 10, 0, 16, 16, 16), (4, 4, 4, 12, 10, 12), (6, 0, 6, 10, 4, 10)]
    if n == 'anvil':
        return [(2, 0, 2, 14, 4, 14), (4, 4, 4, 12, 10, 12), (0, 10, 3, 16, 16, 13)]
    if n == 'grindstone':
        return [(4, 0, 2, 12, 12, 14)]
    if n in ('cauldron', 'water_cauldron'):
        return [(0, 3, 0, 16, 16, 16)]
    return _boxes(name, props)


RR.face_textures, RR.boxes = face_textures, boxes
RR.FULL_OPAQUE_SKIP = RR.FULL_OPAQUE_SKIP + ('shaft', 'cogwheel', 'water_wheel', 'crushing_wheel', 'depot', 'millstone', 'hand_crank', 'mechanical_press', 'hopper', 'rail', 'pile', 'anvil', 'grindstone', '_door', 'stairs_compat', 'pressure_plate')  # not full cubes: never hide what is under them


def turn_props(props, k):
    p = dict(props)
    for _ in range(k):
        q = dict(p)
        if p.get('facing') in TURN:
            q['facing'] = TURN[p['facing']]
        if p.get('axis') in ('x', 'z'):
            q['axis'] = 'z' if p['axis'] == 'x' else 'x'
        if p.get('shape') in ('north_south', 'east_west'):
            q['shape'] = 'east_west' if p['shape'] == 'north_south' else 'north_south'
        for d in TURN:
            if d in p and d not in ('facing',) and isinstance(p[d], str):
                q[TURN[d]] = p[d]
        p = q
    return p


def scene(level, a):
    root = nbtlib.load(a.file or os.path.join(SRC, 'mine%d.blueprint' % level))
    tes = {}
    for te in root.get('tile_entities', []):
        if 'textureData' in te:
            tes[(int(te['x']), int(te['y']), int(te['z']))] = tuple(sorted((str(k).split('/')[-1], str(v)) for k, v in te['textureData'].items()))
    sx, sy, sz = int(root['size_x']), int(root['size_y']), int(root['size_z'])
    pal = [(str(e['Name']), {str(k): str(v) for k, v in e['Properties'].items()} if 'Properties' in e else {}) for e in root['palette']]
    idx = []
    for v in root['blocks']:
        v = int(v) & 0xffffffff
        idx += [v >> 16, v & 0xffff]
    off = root['optional_data']['structurize']['primary_offset']
    hx, hy, hz = int(off['x']), int(off['y']), int(off['z'])
    rel = {}
    for y in range(sy):
        for z in range(sz):
            for x in range(sx):
                i = idx[(y * sz + z) * sx + x]
                if not i or pal[i][0] in ('minecraft:air', 'minecraft:cave_air', 'structurize:blocksubstitution'):
                    continue
                name, props = pal[i]
                if a.file and (y - hy + 1 < 0 and not a.under or any(t in name for t in TINY)):
                    continue  # stock huts: hide what is underground (the miner's shaft) and wall bits too small to matter
                if (x, y, z) in tes:
                    props = dict(props, _tex=tes[(x, y, z)])
                rel[(x - hx, y - hy + 1, z - hz)] = (name, props)
    if not a.file:
        # The races: the blueprint holds only their source; the game spreads it (7 blocks on a solid bed). Drawn here so
        # the picture shows where the wheels dip.
        todo = [(p, 0) for p, e in rel.items() if p[1] == 0 and e[0] == 'minecraft:water']
        while todo:
            (x, y, z), d = todo.pop(0)
            if d >= 7:
                continue
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                q = (x + dx, y, z + dz)
                if q not in rel and (q[0], y - 1, q[2]) in rel:
                    rel[q] = ('minecraft:water', {'level': str(d + 1)})
                    todo.append((q, d + 1))
    if a.fill > 0 and not a.file:
        with open(PILE, encoding='utf8') as f:
            slots = json.load(f)[str(level)]
        for s in slots[:max(1, round(a.fill * len(slots)))]:
            rel[(s[0], s[1] + 1, s[2])] = ('interregne:pile', {})
    keep = {}
    for (x, y, z), e in rel.items():
        if a.cut is not None and y >= a.cut:
            continue
        if a.keep_x and not a.keep_x[0] <= x <= a.keep_x[1]:
            continue
        if a.keep_z and not a.keep_z[0] <= z <= a.keep_z[1]:
            continue
        keep[(x, y, z)] = e
    # quarter turns clockwise seen from above: north goes east, (x, z) -> (-z, x)
    out = {}
    for (x, y, z), (name, props) in keep.items():
        for _ in range(a.rot % 4):
            x, z = -z, x
        out[(x, y, z)] = (name, turn_props(props, a.rot % 4))
    return out


def render(level, a):
    blocks = scene(level, a)
    xs, ys, zs = [p[0] for p in blocks], [p[1] for p in blocks], [p[2] for p in blocks]
    x0, y0, z0 = min(xs), min(ys), min(zs)
    RR.NO_LAWN = set()
    if not a.file and not a.under:
        # Our blueprints carry their own ground at y 0: put the renderer's lawn level with it (instead of under the
        # deepest block) and leave the shaft's mouth open, so the hole reads as a hole.
        # Our blueprints carry their own ground at y 0: it lands on the lawn row (y -1 after the shift). What lies
        # underground would show under the thin lawn, so it is left out (--under, with a slice, shows the shaft) and
        # the shaft's mouth is drawn as a black pit one block deep.
        mouth = {(x, z) for (x, y, z) in blocks if y < 0 and (x, 0, z) not in blocks}
        blocks = {p: e for p, e in blocks.items() if p[1] >= 0}
        for x, z in mouth:
            blocks[(x, -1, z)] = ('minecraft:black_concrete', {})
        x0, y0, z0 = min(p[0] for p in blocks), 1, min(p[2] for p in blocks)
        RR.NO_LAWN = {(x - x0, -1, z - z0) for x, z in mouth}
    shifted = {(x - x0, y - y0, z - z0): e for (x, y, z), e in blocks.items()}
    xs, ys, zs = [p[0] for p in blocks], [p[1] for p in blocks], [p[2] for p in blocks]
    size = (max(xs) - x0 + 1, max(ys) - y0 + 1, max(zs) - z0 + 1)
    RR.load = lambda _lvl: (shifted, size, (0, 0, 0))
    os.environ.pop('CUT', None)
    canvas, _ = RR.render_level(level)
    if a.focus:
        fx, fy, fz, w, h = a.focus
        for _ in range(a.rot % 4):
            fx, fz = -fz, fx
        # same origin as render_level: margin 3, canvas offset from the projected corners
        margin, (sx, sy, sz) = 3, size
        corners = [RR.project(x, y, z) for x in (-margin, sx + margin) for z in (-margin, sz + margin) for y in (-1, sy + 3)]
        ox, oy = -min(c[0] for c in corners) + 20, -min(c[1] for c in corners) + 20
        px, py = RR.project(fx - x0 + 0.5, fy - y0 + 0.5, fz - z0 + 0.5)
        cx, cy = int(px + ox), int(py + oy)
        crop = canvas.crop((cx - w // 2, cy - h // 2, cx + w // 2, cy + h // 2))
        bg = Image.new('RGBA', crop.size, (150, 190, 235, 255))
        bg.alpha_composite(crop)
        return bg.convert('RGB')
    return RR.finish(canvas)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('level', type=int)
    ap.add_argument('--rot', type=int, default=0)
    ap.add_argument('--cut', type=int)
    ap.add_argument('--keep-x', type=int, nargs=2)
    ap.add_argument('--keep-z', type=int, nargs=2)
    ap.add_argument('--scale', type=float, default=22)
    ap.add_argument('--focus', type=int, nargs=5)
    ap.add_argument('--fill', type=float, default=0.0)
    ap.add_argument('--name')
    ap.add_argument('--file')
    ap.add_argument('--under', action='store_true', help='also draw what is underground (the shaft)')
    a = ap.parse_args()
    RR.S, RR.H = a.scale, a.scale * 1.6
    RR.T = RR.Textures()
    os.makedirs(RR.OUT, exist_ok=True)
    img = render(a.level, a)
    name = a.name or 'mine%d' % a.level
    path = os.path.join(RR.OUT, name + '.png')
    img.save(path)
    print(os.path.abspath(path), img.size)


if __name__ == '__main__':
    main()
