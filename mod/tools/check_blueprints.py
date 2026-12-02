"""Sanity checks on blueprints, run by every gen_*_blueprints.py before it saves (a failing check writes nothing).

Standalone:  python -I -X utf8 mod/tools/check_blueprints.py [files or folders...]
With no argument, checks every blueprint under mod/src/main/resources/blueprints. Exit code 1 if anything is wrong.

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
import os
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


def check(root, label):
    """Returns the list of problems (empty = fine)."""
    g = decode(root)
    problems = ['%s: %s' % (label, p) for p in entrance(root, g)[2]]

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
            problems.append('%s: %s at %s faces %s but the roof rises the other way (upside-down roof)'
                            % (label, name, (x, y, z), pr['facing']))
        if name == SHINGLE:
            # the shingle model is thin: with nothing under it or right behind it (ridge side) the roof shows a hole
            for what, p in (('under', (x, y - 1, z)), ('behind (ridge side)', (x + dx, y, z + dz))):
                if not solid(p):
                    problems.append('%s: shingle at %s has nothing %s it (hole in the roof, add a filler)'
                                    % (label, (x, y, z), what))

    shingles = {p for p, b in g.items() if b[0] == SHINGLE}
    with_te = {(int(t['x']), int(t['y']), int(t['z'])) for t in root.get('tile_entities', [])
               if str(t.get('id', '')) == 'domum_ornamentum:materially_retexturable'}
    for p in sorted(shingles - with_te):
        problems.append('%s: shingle at %s has no tile entity (untextured in game)' % (label, p))

    huts = [int(t['y']) for t in root.get('tile_entities', []) if str(t.get('id', '')) == HUT]
    if huts:
        # cave_air is dug on purpose (the Mine à couronnes' shaft, its races' water): plain air there is a mistake
        dug = sorted(p for p, b in g.items() if p[1] < huts[0] and b[0] in AIR and b[0] != DUG)
        if dug:
            problems.append('%s: %d air block(s) under the hut level y=%d, e.g. %s: they dig the terrain when posed, '
                            'use structurize:blocksubstitution' % (label, len(dug), huts[0], dug[:3]))
    return problems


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


if __name__ == '__main__':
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
