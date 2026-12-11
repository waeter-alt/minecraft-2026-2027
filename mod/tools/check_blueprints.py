"""Sanity checks on blueprints, run by every gen_*_blueprints.py before it saves (a failing check writes nothing).

Standalone:  python -I -X utf8 mod/tools/check_blueprints.py [files or folders...]
With no argument, checks every blueprint under mod/src/main/resources/blueprints. Exit code 1 if anything is wrong.
Rewritten stock farms:  python -I -X utf8 mod/tools/check_blueprints.py --baseline [folder]  (default interregne_fermes):
no problem added compared with the same MineColonies plan, in the hut's frame (see baseline()).

Checks:
- roof blocks (Domum Ornamentum shingles and vanilla stairs used as roof) face the way the roof RISES. Ground truth: in the
  stock MineColonies huts, 3513 shingles have the next roof row up in their facing direction, 16 the other way. An upside-down
  roof (the bug of 2026-11-26 on the Relais/Banque/Dépôt) shows as rows rising against their facing.
- every shingle has a block under it and right behind it on the ridge side. The stock huts put an upside-down stair there
  (2434 of 5851 shingles, most of the rest a log or planks); without it the roof shows holes between rows (2026-11-26).
- every shingle has its tile entity, otherwise it shows untextured in game.
- no air under the hut's level (the floor layer and below): the placer sets air as air, so it dug the terrain all around
  the Relais/Banque/Dépôt when posed (playtest 2026-11-29, the second time). Empty cells there must be
  structurize:blocksubstitution, which leaves the terrain as it is. Air above the hut's level is fine (it clears trees).
- the door is on the edge of the box (playtest 2026-11-29, point 5b: the door sat in the middle of the level-5 box, no
  road could be lined up with it and every upgrade moved it). Walking out of the hut the way it faces, the door bay
  (`entrance()`) must be at most ENTRANCE_DEPTH blocks from the front edge, with a floor (the forecourt) up to the edge;
  and, across the levels of one building, at the same place (`same_entrance()`, also run by the generators).
"""
import json
import os
import re
import sys

import nbtlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
DEFAULT = os.path.join(ROOT, 'mod', 'src', 'main', 'resources', 'blueprints')
SHINGLE = 'domum_ornamentum:shingle'
DIRS = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}
EMPTY = {'minecraft:air', 'structurize:blocksubstitution', 'minecraft:cave_air'}
AIR = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air'}
DUG = 'minecraft:cave_air'  # under the hut level: a hole the building digs on purpose (a shaft), not a forgotten cell
HUT = 'minecolonies:colonybuilding'


def decode(root):
    sx, sy, sz = int(root['size_x']), int(root['size_y']), int(root['size_z'])
    pal = [(str(e['Name']), {k: str(v) for k, v in e.get('Properties', {}).items()}) for e in root['palette']]
    raw = []
    for v in root['blocks']:
        v = int(v) & 0xffffffff
        raw += [(v >> 16) & 0xffff, v & 0xffff]
    g, i = {}, 0
    for y in range(sy):
        for z in range(sz):
            for x in range(sx):
                g[(x, y, z)] = pal[raw[i]]
                i += 1
    return g


def is_roof(block):
    """A roof surface block. Upside-down stairs are fillers under a roof, not part of its slope."""
    return (block is not None and (block[0] == SHINGLE or block[0].endswith('_stairs'))
            and block[1].get('half', 'bottom') == 'bottom')


FREE_WORDS = ('_door', 'fence_gate', 'ladder', 'banner', 'carpet', 'button', 'pressure_plate', '_sign', 'torch')
ENTRANCE_DEPTH = 2  # most blocks between the door bay and the front edge of the box (the bay itself not counted)
FLANK = 3           # a door bay has a wall or a pillar within this many blocks on each side


def passable(block):
    """A body can stand in it: empty, or a carpet, door, gate, banner... (an open trapdoor too)."""
    if block is None or block[0] in EMPTY:
        return True
    if block[0].endswith('_trapdoor'):
        return block[1].get('open') == 'true'
    return any(w in block[0] for w in FREE_WORDS)


def entrance(root, g=None):
    """Finds the door bay of a hut blueprint: walking out of the hut the way it faces, at its level, the last cell
    that has something over it and a wall or pillar on both sides (a door in a wall, or the opening of a portico or
    a stall). Returns (bay, gap, problems): bay in box coordinates, gap = blocks between the bay and the front edge
    of the box. Rule of 2026-12-01 (playtest Ariuk, point 5b): the door is on the edge of the shared box, at the same
    place on every level, so a road can be lined up with it and upgrading never moves it."""
    g = g if g is not None else decode(root)
    hut = [t for t in root.get('tile_entities', []) if str(t.get('id', '')) == HUT]
    if not hut:
        return None, None, []
    hx, hy, hz = int(hut[0]['x']), int(hut[0]['y']), int(hut[0]['z'])
    facing = g.get((hx, hy, hz), ('', {}))[1].get('facing')
    if facing not in DIRS:
        return None, None, ['hut at %s has no horizontal facing' % ((hx, hy, hz),)]
    dx, dz = DIRS[facing]
    sx, sy, sz = int(root['size_x']), int(root['size_y']), int(root['size_z'])
    path = []
    x, z = hx + dx, hz + dz
    while 0 <= x < sx and 0 <= z < sz:
        path.append((x, z))
        x, z = x + dx, z + dz
    if not path:
        return None, None, ['the hut is on the edge of the box, facing out']

    def solid(p):
        return not passable(g.get(p))

    def bay_at(x, z):
        covered = any(g.get((x, y, z), ('minecraft:air', {}))[0] not in EMPTY for y in range(hy + 2, sy))
        sides = []
        for s in (1, -1):
            sides.append(any(solid((x + s * dz * k, y, z + s * dx * k)) for k in range(1, FLANK + 1) for y in (hy, hy + 1)))
        return covered and all(sides)

    problems = []
    blocked = [(x, hy, z) for x, z in path if not (passable(g.get((x, hy, z))) and passable(g.get((x, hy + 1, z))))]
    if blocked:
        problems.append('the way out of the hut toward its front is blocked at %s' % blocked[:3])
    bays = [i for i, (x, z) in enumerate(path) if bay_at(x, z)]
    if not bays:
        return None, None, problems + ['no door bay on the way out of the hut toward its front']
    i = bays[-1]
    bay = (path[i][0], hy, path[i][1])
    gap = len(path) - 1 - i
    if gap > ENTRANCE_DEPTH:
        problems.append('the door bay %s is %d blocks from the front edge of the box (at most %d): a road cannot reach it'
                        % (bay, gap, ENTRANCE_DEPTH))
    bare = [(x, hy - 1, z) for x, z in path[i:] if g.get((x, hy - 1, z), ('minecraft:air', {}))[0] in EMPTY]
    if bare:
        problems.append('no forecourt between the door and the edge: nothing to walk on at %s' % bare[:3])
    return bay, gap, problems


def same_entrance(roots):
    """{label: root} of the levels of one building: the door bay must be at the same place in all of them, relative
    to the hut and to the front edge of the box (the generators check it before padding, pad_blueprints keeps it)."""
    seen = {}
    for label, root in roots.items():
        bay, gap, _ = entrance(root)
        hut = [t for t in root['tile_entities'] if str(t.get('id', '')) == HUT][0]
        if bay is not None:
            seen[label] = (bay[0] - int(hut['x']), bay[2] - int(hut['z']), gap)
    if len(set(seen.values())) > 1:
        return ['door bay not at the same place on every level (x, z from the hut, blocks to the front edge): %s'
                % ', '.join('%s %s' % kv for kv in sorted(seen.items()))]
    return []


def findings(root, g=None):
    """The problems of a blueprint as (kind, cells, message): cells in box coordinates (None for a door problem, whose
    message carries its own positions). check() prints the messages; problems_relative() compares the cells."""
    g = g if g is not None else decode(root)
    out = [('entrance', None, p) for p in entrance(root, g)[2]]

    def solid(p):
        b = g.get(p)
        return b is not None and b[0] not in EMPTY

    for (x, y, z), (name, pr) in sorted(g.items()):
        if not is_roof((name, pr)) or pr.get('half') != 'bottom' or pr.get('facing') not in DIRS:
            continue
        dx, dz = DIRS[pr['facing']]
        behind_up, front_up = (x + dx, y + 1, z + dz), (x - dx, y + 1, z - dz)
        # a roof row continues upward in the facing direction; an inverted one continues upward on the other side.
        # Stairs are only judged when they sit in a roof (another roof block continues them), not as steps or benches.
        if name != SHINGLE and not (is_roof(g.get(behind_up)) or is_roof(g.get(front_up))):
            continue
        if solid(front_up) and not solid(behind_up) and is_roof(g.get(front_up)):
            out.append(('upside-down', [(x, y, z)], '%s at %s faces %s but the roof rises the other way (upside-down roof)'
                        % (name, (x, y, z), pr['facing'])))
        if name == SHINGLE:
            # the shingle model is thin: with nothing under it or right behind it (ridge side) the roof shows a hole
            for what, p in (('under', (x, y - 1, z)), ('behind (ridge side)', (x + dx, y, z + dz))):
                if not solid(p):
                    out.append(('shingle ' + what, [(x, y, z)], 'shingle at %s has nothing %s it (hole in the roof, add a filler)'
                                % ((x, y, z), what)))

    shingles = {p for p, b in g.items() if b[0] == SHINGLE}
    with_te = {(int(t['x']), int(t['y']), int(t['z'])) for t in root.get('tile_entities', [])
               if str(t.get('id', '')) == 'domum_ornamentum:materially_retexturable'}
    for p in sorted(shingles - with_te):
        out.append(('shingle te', [p], 'shingle at %s has no tile entity (untextured in game)' % (p,)))

    huts = [int(t['y']) for t in root.get('tile_entities', []) if str(t.get('id', '')) == HUT]
    if huts:
        # cave_air is dug on purpose (the Mine à couronnes' shaft, its races' water): plain air there is a mistake
        dug = sorted(p for p, b in g.items() if p[1] < huts[0] and b[0] in AIR and b[0] != DUG)
        if dug:
            out.append(('dug', dug, '%d air block(s) under the hut level y=%d, e.g. %s: they dig the terrain when posed, '
                        'use structurize:blocksubstitution' % (len(dug), huts[0], dug[:3])))
    return out


def check(root, label):
    """Returns the list of problems (empty = fine)."""
    return ['%s: %s' % (label, message) for _, _, message in findings(root)]


def hut_pos(root):
    hut = [t for t in root.get('tile_entities', []) if str(t.get('id', '')) == HUT]
    return (int(hut[0]['x']), int(hut[0]['y']), int(hut[0]['z'])) if hut else None


def problems_relative(root):
    """The problems of a blueprint, one per cell, with positions relative to its hut: {(kind, position or message)}.
    Two plans of the same building whose boxes differ (one grown, or lowered by a layer) compare cell by cell: what is
    in the grown plan and not in the other is a problem the growing added."""
    hut = hut_pos(root) or (0, 0, 0)

    def rel(p):
        return tuple(p[i] - hut[i] for i in range(3))

    def rel_text(message):
        # door problems carry their positions in their text: make them relative to the hut too
        return re.sub(r'\((-?\d+), (-?\d+), (-?\d+)\)',
                      lambda m: str(rel(tuple(int(m.group(i)) for i in (1, 2, 3)))), message)

    out = set()
    for kind, cells, message in findings(root):
        if cells is None:
            # a blocked way out counts once: its message lists only the first cells, which shift when one is cleared
            out.add((kind, message.split(' at ')[0] if ' is blocked at ' in message else rel_text(message)))
        else:
            out |= {(kind, rel(p)) for p in cells}
    return out


def require_ok(root, label):
    """For the generators: abort before anything is written."""
    problems = check(root, label)
    if problems:
        for p in problems[:30]:
            print('PROBLEME', p)
        sys.exit('%s: %d problem(s), nothing written' % (label, len(problems)))


def files(args):
    for a in args or [DEFAULT]:
        if os.path.isdir(a):
            for d, _, names in os.walk(a):
                for n in sorted(names):
                    if n.endswith('.blueprint'):
                        yield os.path.join(d, n)
        else:
            yield a


def require_same_entrance(roots, label):
    """For the generators: abort before anything is written when the levels' doors do not line up."""
    problems = same_entrance(roots)
    if problems:
        for p in problems:
            print('PROBLEME', label, p)
        sys.exit('%s: nothing written' % label)


def baseline(folder):
    """--baseline: each blueprint written by merge_farms.py (index.txt, fields.json) against the same level of the stock
    MineColonies farm in the jar, in the hut's frame. Counts the problems the rewrite added, and those in the cells it
    added (outside the stock box, read in fields.json). The stock farms already fail check() (roofs, doors on the edge):
    the rule for them is no new problem (conception fermes-champ, Q2)."""
    import glob
    import gzip
    import io
    import zipfile
    jars = glob.glob(os.path.join(ROOT, 'mod', 'libs', 'minecolonies-*.jar'))
    if not jars:
        sys.exit('jar MineColonies introuvable dans mod/libs')
    z = zipfile.ZipFile(jars[0])
    with open(os.path.join(folder, 'fields.json'), encoding='utf8') as f:
        fields = json.load(f)
    totals = {'stock': 0, 'rewritten': 0, 'new': 0, 'added zone': 0}
    for variant, info in sorted(fields.items()):
        lo, hi = info['box']['lo'], info['box']['hi']
        news, stocks = {}, {}
        for n in range(1, 6):
            new = nbtlib.load(os.path.join(folder, variant + '%d.blueprint' % n))
            with z.open('blueprints/minecolonies/%s%d.blueprint' % (variant, n)) as f:
                stock = nbtlib.File.parse(io.BytesIO(gzip.decompress(f.read())))
            news[n], stocks[n] = new, stock
            new_p, stock_p = problems_relative(new), problems_relative(stock)
            added = new_p - stock_p
            zone = {p for p in added if isinstance(p[1], tuple) and any(not lo[i] <= p[1][i] <= hi[i] for i in range(3))}
            totals['stock'] += len(stock_p)
            totals['rewritten'] += len(new_p)
            totals['new'] += len(added)
            totals['added zone'] += len(zone)
            for kind, where in sorted(added, key=str)[:10]:
                print('PROBLEME NOUVEAU %s%d: %s %s%s' % (variant, n, kind, where, ' (zone ajoutee)' if (kind, where) in zone else ''))
        if same_entrance(news) and not same_entrance(stocks):
            totals['new'] += 1
            print('PROBLEME NOUVEAU %s: porte pas au meme endroit sur les 5 niveaux' % variant)
    print('%d variante(s) : %d probleme(s) dans les plans du jar, %d dans les plans reecrits, %d nouveau(x), %d dans la zone ajoutee'
          % (len(fields), totals['stock'], totals['rewritten'], totals['new'], totals['added zone']))
    print('OK' if not totals['new'] else 'ECHEC')
    return totals['new']


if __name__ == '__main__':
    if sys.argv[1:2] == ['--baseline']:
        sys.exit(1 if baseline(sys.argv[2] if len(sys.argv) > 2 else
                               os.path.join(ROOT, 'mod', 'src', 'main', 'resources', 'interregne_fermes')) else 0)
    total = 0
    buildings = {}
    for f in files(sys.argv[1:]):
        root = nbtlib.load(f)
        problems = check(root, os.path.relpath(f, ROOT))
        for p in problems[:10]:
            print('PROBLEME', p)
        if len(problems) > 10:
            print('  ... and %d more in %s' % (len(problems) - 10, f))
        total += len(problems)
        # levels of one building: relais1..5.blueprint in one folder
        buildings.setdefault(os.path.join(os.path.dirname(f), os.path.basename(f)[:-len('.blueprint')].rstrip('0123456789')), {})[
            os.path.relpath(f, ROOT)] = root
    for stem, roots in sorted(buildings.items()):
        for p in same_entrance(roots) if len(roots) > 1 else ():
            print('PROBLEME', os.path.relpath(stem, ROOT), p)
            total += 1
    print('OK' if not total else '%d problem(s)' % total)
    sys.exit(1 if total else 0)
