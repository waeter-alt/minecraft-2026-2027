"""Proofs on the Écurie blueprints, read from the saved files (what the game will pose), not from the generator's grid.

    python -I -X utf8 mod/tools/check_ecurie.py [--src DIR] [--verbose]       exit code 1 if anything fails

For each level:
  support    every block is held: by a chain of blocks down to the ground, and the blocks that hang or stand (lanterns,
             chains, ladders, wall banners, doors, carpets, beds, cauldrons...) by the very block they need
  doors      both halves, a floor under them, nothing in the way on either side; gates the same; beds whole
  windows    every pane or bar joins something on two opposite sides (never a lone cross in the air)
  light      no cell indoors (anything over it) where a monster could spawn at block light 0
  player     reaches the hut's counter, every box, the lofts, the forge, the stable-master's room (walking, stepping up
             one block, dropping three, climbing ladders, opening doors and gates)
  horse      a led horse (1.4 x 1.4 x 1.6 blocks: two cells wide, two high) goes from the street into every box, with
             a place to stand entirely inside it
  rider      a mounted player (two cells wide, four high: the horse plus the rider's head at about 3.2 blocks) rides
             from the street to the counter, and to the yard where there is one
  boxes      as many boxes as Ecuries.places(level): 3, 4, 5, 6, 8
  ancres     data/interregne/ecurie_ancres.json: the ranks in the order of RANGS, each opening at Ecuries.niveauPlace; the
             horse of every rank open at this level (the Belge, the biggest: 1.59 wide, 2.4 long) lies, turned by its yaw,
             entirely on the straw of its own box, clear of the hay, the cauldron, the partitions and the bars, with room
             over it; a rank not open yet has no box
  sortie     the exit point is on the forecourt row, inside the box, on a floor, free two cells high
The boxes, the places to reach and the yard come from gen_ecurie_blueprints.py (the plan); everything they are tested
against comes from the blueprint files.
"""
import argparse
import json
import math
import os
import sys
from collections import deque

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtlib  # noqa: E402

import check_blueprints as CB  # noqa: E402
import gen_ecurie_blueprints as GE  # noqa: E402

PARTIAL = ('_stairs', '_slab', '_fence', '_wall', 'pane', 'iron_bars', '_door', '_trapdoor', 'carpet', 'lantern', 'chain',
           'ladder', 'banner', 'torch', 'cauldron', 'anvil', 'grindstone', 'lectern', '_bed', 'lightning_rod', 'campfire',
           'fence_gate', 'rail', 'pressure_plate', 'flower_pot', 'button', '_sign', 'shingle', 'hopper', 'water', 'glass',
           'interregne:ecurie', 'chest', 'leaves', 'interregne:enseigne_ecurie', 'interregne:girouette_fer_a_cheval')
LIGHT = {'lantern': 15, 'campfire': 15, 'torch': 14, 'blast_furnace': 13, 'furnace': 13, 'smoker': 13, 'glowstone': 15,
         'sea_lantern': 15, 'jack_o_lantern': 15}
SPAWN_TOP = ('_slab', '_stairs')   # partial blocks whose top face is full when upside down
STARTS_MARGIN = 3
HORSE_W, HORSE_L, HORSE_H = 1.59, 2.4, 1.95   # Icy's Better Horses' Belge (ModEntities: 1.59 x 1.95), model ~2.4 long


def load(path):
    root = nbtlib.load(path)
    g = CB.decode(root)
    hx, hy, hz = CB.hut_pos(root)
    rel = {}
    for (x, y, z), (name, props) in g.items():
        if name in CB.EMPTY:
            continue
        rel[(x - hx, y - hy + 1, z - hz)] = (name, props)
    sx, sy, sz = int(root['size_x']), int(root['size_y']), int(root['size_z'])
    bounds = (-hx, sx - 1 - hx, -hy + 1, sy - hy, -hz, sz - 1 - hz)
    return rel, bounds


class World:
    """The blueprint posed on flat ground: under y 1 outside the box is solid, above it empty."""

    def __init__(self, blocks, bounds):
        self.b = blocks
        self.x0, self.x1, self.y0, self.y1, self.z0, self.z1 = bounds

    def inside(self, x, z):
        return self.x0 <= x <= self.x1 and self.z0 <= z <= self.z1

    def get(self, p):
        e = self.b.get(p)
        if e is None and not self.inside(p[0], p[2]) and p[1] <= 0:
            return ('minecraft:dirt', {})
        return e

    def free(self, p):
        return CB.passable(self.get(p))

    def solid_under(self, p):
        return not self.free((p[0], p[1] - 1, p[2]))


def opaque(e):
    return e is not None and not any(k in e[0] for k in PARTIAL)


# ---------------------------------------------------------------- support

HANG = {'north': (0, 0, 1), 'south': (0, 0, -1), 'east': (-1, 0, 0), 'west': (1, 0, 0)}   # wall block behind a thing facing ...


def support(w):
    problems = []
    blocks = w.b
    anchored = deque(p for p in blocks if p[1] <= 0)
    seen = set(anchored)
    while anchored:
        x, y, z = anchored.popleft()
        for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            q = (x + d[0], y + d[1], z + d[2])
            if q in blocks and q not in seen:
                seen.add(q)
                anchored.append(q)
    loose = sorted(p for p in blocks if p not in seen)
    if loose:
        problems.append('%d block(s) held by nothing, e.g. %s' % (len(loose), [(p, blocks[p][0]) for p in loose[:4]]))

    def has(p):
        e = w.get(p)
        return e is not None and e[0] not in CB.EMPTY

    def full_below(p):
        e = w.get((p[0], p[1] - 1, p[2]))
        return e is not None and (opaque(e) or (any(k in e[0] for k in SPAWN_TOP) and e[1].get('half', e[1].get('type')) in ('top', 'double'))
                                  or e[0].endswith('_fence') or e[0].endswith('_wall') or 'shingle' in e[0] or e[0].endswith('_slab'))
    for p, (name, props) in sorted(blocks.items()):
        x, y, z = p
        n = name.split(':')[1]
        bad = None
        if n == 'lantern':
            if props.get('hanging') == 'true':
                bad = None if has((x, y + 1, z)) else 'hangs from nothing'
            else:
                bad = None if has((x, y - 1, z)) else 'stands on nothing'
        elif n == 'chain':
            bad = None if has((x, y + 1, z)) else 'chain hangs from nothing'
        elif n == 'ladder' or n.endswith('wall_banner') or n == 'wall_torch' or n == 'enseigne_ecurie':
            d = HANG[props['facing']]
            bad = None if opaque(w.get((x + d[0], y, z + d[2]))) else 'not against a wall'
        elif n.endswith('_door'):
            if props['half'] == 'lower':
                up = w.get((x, y + 1, z))
                if not up or not up[0] == name or up[1].get('half') != 'upper':
                    bad = 'door without its upper half'
                elif not full_below(p):
                    bad = 'door on nothing'
            else:
                lo = w.get((x, y - 1, z))
                if not lo or lo[0] != name or lo[1].get('half') != 'lower':
                    bad = 'upper half of a door alone'
        elif n.endswith('_bed'):
            d = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[props['facing']]
            s = 1 if props['part'] == 'foot' else -1
            o = w.get((x + s * d[0], y, z + s * d[1]))
            if not o or o[0] != name or o[1].get('part') == props['part']:
                bad = 'half a bed'
            elif not full_below(p):
                bad = 'bed on nothing'
        elif n.endswith('carpet') or n in ('cauldron', 'water_cauldron', 'anvil', 'lectern', 'campfire', 'lightning_rod',
                                           'flower_pot', 'torch', 'smithing_table', 'grindstone', 'crafting_table', 'loom',
                                           'barrel', 'hay_block', 'blast_furnace', 'girouette_fer_a_cheval'):
            bad = None if full_below(p) else 'stands on nothing'
        if bad:
            problems.append('%s at %s: %s' % (name, p, bad))
    return problems


# ---------------------------------------------------------------- doors, gates, panes

AXIS = {'north': (0, 1), 'south': (0, 1), 'east': (1, 0), 'west': (1, 0)}


def openings(w):
    problems = []
    for p, (name, props) in sorted(w.b.items()):
        x, y, z = p
        if name.endswith('_door') and props.get('half') == 'lower' or name.endswith('_fence_gate'):
            dx, dz = AXIS[props['facing']]
            for s in (1, -1):
                for yy in ((y, y + 1) if name.endswith('_door') else (y, y + 1)):
                    q = (x + s * dx, yy, z + s * dz)
                    if not w.free(q):
                        problems.append('%s at %s opens onto %s at %s' % (name.split(':')[1], p, w.get(q)[0], q))
                        break
        if name.endswith('glass_pane') or name.endswith('iron_bars'):
            joins = lambda q: (w.get(q) is not None and w.get(q)[0] not in CB.EMPTY and not CB.passable(w.get(q)))
            ew = joins((x + 1, y, z)) and joins((x - 1, y, z))
            ns = joins((x, y, z + 1)) and joins((x, y, z - 1))
            if not (ew or ns):
                problems.append('%s at %s does not sit in a wall (no blocks on two opposite sides)' % (name, p))
    return problems


# ---------------------------------------------------------------- light

def light(w):
    level = {}
    q = deque()
    for p, (name, props) in w.b.items():
        n = name.split(':')[1]
        v = LIGHT.get(n, 0)
        if n in ('campfire', 'blast_furnace', 'furnace', 'smoker') and props.get('lit') != 'true':
            v = 0
        if v:
            level[p] = v
            q.append(p)
    while q:
        x, y, z = q.popleft()
        v = level[(x, y, z)] - 1
        if v <= 0:
            continue
        for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            r = (x + d[0], y + d[1], z + d[2])
            if not (w.x0 - 2 <= r[0] <= w.x1 + 2 and w.y0 <= r[1] <= w.y1 + 2 and w.z0 - 2 <= r[2] <= w.z1 + 2):
                continue
            if opaque(w.get(r)) or level.get(r, 0) >= v:
                continue
            level[r] = v
            q.append(r)
    dark, eaves = [], []

    def covered(x, y, z):
        return any(w.get((x, yy, z)) for yy in range(y + 2, w.y1 + 1))
    for x in range(w.x0, w.x1 + 1):
        for z in range(w.z0, w.z1 + 1):
            for y in range(1, w.y1 + 1):
                p = (x, y, z)
                e = w.get(p)
                if not (e is None or e[0].endswith('carpet')):
                    continue
                if not w.free((x, y + 1, z)):
                    continue
                below = w.get((x, y - 1, z))
                if not (opaque(below) or (below and any(k in below[0] for k in SPAWN_TOP)
                                          and below[1].get('half', below[1].get('type')) in ('top', 'double'))):
                    continue
                if not covered(x, y, z):
                    continue   # open sky: outdoors
                if level.get(p, 0) == 0:
                    # under the eaves (a neighbour is under the open sky) it is outdoors all the same: counted apart
                    eave = any(w.free((x + dx, y, z + dz)) and not covered(x + dx, y, z + dz)
                               for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                    (eaves if eave else dark).append(p)
    out = ['%d indoor cell(s) where a monster can spawn (block light 0), e.g. %s' % (len(dark), dark[:6])] if dark else []
    return out, level, eaves


# ---------------------------------------------------------------- walking

def player_reach(w):
    """Standing cells a player reaches from outside the box (gen_relais_blueprints.reachable, on the posed world)."""
    def free(x, y, z):
        return w.free((x, y, z))

    def ladder(x, y, z):
        e = w.get((x, y, z))
        return bool(e) and e[0].endswith('ladder')

    def stands(x, y, z):
        if not (w.x0 - STARTS_MARGIN <= x <= w.x1 + STARTS_MARGIN and w.z0 - STARTS_MARGIN <= z <= w.z1 + STARTS_MARGIN and 1 <= y <= w.y1 + 1):
            return False
        return free(x, y, z) and free(x, y + 1, z) and (not free(x, y - 1, z) or ladder(x, y, z))

    start = [(x, 1, w.z0 - STARTS_MARGIN) for x in range(w.x0, w.x1 + 1)]
    seen = set(c for c in start if stands(*c))
    stack = list(seen)
    while stack:
        x, y, z = stack.pop()
        nxt = []
        if ladder(x, y, z) or ladder(x, y + 1, z):
            nxt.append((x, y + 1, z))
        if ladder(x, y - 1, z) or ladder(x, y, z):
            nxt.append((x, y - 1, z))
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, nz = x + dx, z + dz
            nxt.append((nx, y, nz))
            tall = w.get((nx, y, nz))
            if free(x, y + 2, z) and not (tall and any(k in tall[0] for k in ('_fence', '_wall', 'iron_bars', 'pane'))):
                nxt.append((nx, y + 1, nz))
            for drop in (1, 2, 3):
                if all(free(nx, y - k, nz) for k in range(0, drop)):
                    nxt.append((nx, y - drop, nz))
        for c in nxt:
            if c not in seen and stands(*c):
                seen.add(c)
                stack.append(c)
    return seen


def body_reach(w, height, start_cells):
    """2 x 2 footprint (x..x+1, z..z+1), `height` cells high, all four on a floor at the same level; steps up or down
    one block; never through a 1-wide gap. Returns the set of (x, y, z) footprint corners reached."""
    def fits(x, y, z):
        for dx in (0, 1):
            for dz in (0, 1):
                c = (x + dx, y, z + dz)
                if not (w.x0 - STARTS_MARGIN <= c[0] <= w.x1 + STARTS_MARGIN and w.z0 - STARTS_MARGIN <= c[2] <= w.z1 + STARTS_MARGIN):
                    return False
                if not all(w.free((c[0], y + k, c[2])) for k in range(height)):
                    return False
                if not w.solid_under(c):
                    return False
        return True
    seen = set(c for c in start_cells if fits(*c))
    q = deque(seen)
    while q:
        x, y, z = q.popleft()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                c = (x + dx, y + dy, z + dz)
                if c in seen:
                    continue
                if dy == 1 and not all(w.free((x + a, y + height, z + b)) for a in (0, 1) for b in (0, 1)):
                    continue
                if fits(*c):
                    seen.add(c)
                    q.append(c)
                    break
    return seen


def covers(corners, cell):
    x, y, z = cell
    return any((x - a, y, z - b) in corners for a in (0, 1) for b in (0, 1))


# ---------------------------------------------------------------- the horses of the player (ecurie_ancres.json)

def footprint(a):
    """Floor cells (x, z) under a horse standing at the anchor, HORSE_L along its yaw and HORSE_W across."""
    yaw = math.radians(a['lacet'])
    fx, fz = -math.sin(yaw), math.cos(yaw)          # where the head points (MC: yaw 0 = south, 90 = west)
    along_x = abs(fx) > abs(fz)
    hx = (HORSE_L if along_x else HORSE_W) / 2
    hz = (HORSE_W if along_x else HORSE_L) / 2
    eps = 1e-6
    xs = range(math.floor(a['x'] - hx + eps), math.floor(a['x'] + hx - eps) + 1)
    zs = range(math.floor(a['z'] - hz + eps), math.floor(a['z'] + hz - eps) + 1)
    return [(x, z) for x in xs for z in zs]


def ancres(w, n, g, data):
    pr = []
    rangs = data.get('rangs', [])
    if [r['box'] for r in rangs] != GE.RANGS or [r['rang'] for r in rangs] != list(range(len(GE.RANGS))):
        pr.append('ranks %s, expected %s' % ([r['box'] for r in rangs], GE.RANGS))
        return pr
    boxes = dict(g.boxes)
    for r in rangs:
        opens = max(1, GE.NIVEAU_PLACE[r['rang']])
        if r.get('niveau') != opens:
            pr.append('rank %d (%s): written for level %s, Ecuries.niveauPlace gives %d' % (r['rang'], r['box'], r.get('niveau'), opens))
        if n < opens:
            if r['box'] in boxes:
                pr.append('rank %d (%s): the box exists at level %d, its place opens at %d' % (r['rang'], r['box'], n, opens))
            continue
        if r['box'] not in boxes:
            pr.append('rank %d (%s): no such box at level %d' % (r['rang'], r['box'], n))
            continue
        own = set(boxes[r['box']])
        y = math.floor(r['y']) + 1    # json: from the hut block's corner; the blueprint here: hut at y 1
        for c in footprint(r):
            e = w.get((c[0], y, c[1]))
            if c not in own:
                pr.append('rank %d (%s): the horse reaches out of its box at %s (%s)' % (r['rang'], r['box'], c, e and e[0]))
            elif not e or e[0] != GE.STRAW:
                pr.append('rank %d (%s): no straw under the horse at %s (%s)' % (r['rang'], r['box'], c, e and e[0]))
            for k in range(1, math.ceil(r['y'] - math.floor(r['y']) + HORSE_H)):
                if not w.free((c[0], y + k, c[1])):
                    pr.append('rank %d (%s): %s over the horse at %s' % (r['rang'], r['box'], w.get((c[0], y + k, c[1]))[0], (c[0], y + k, c[1])))
    return pr


def sortie(w, data):
    s = data.get('sortie')
    if not s:
        return ['no exit point']
    x, y, z = math.floor(s['x']), math.floor(s['y']) + 1, math.floor(s['z'])
    pr = []
    if z != GE.FRONT or not w.inside(x, z):
        pr.append('the exit %s is not on the forecourt row inside the box' % ((x, y, z),))
    if not (w.free((x, y, z)) and w.free((x, y + 1, z))):
        pr.append('the exit %s is not free two cells high' % ((x, y, z),))
    if not w.solid_under((x, y, z)):
        pr.append('the exit %s has no floor' % ((x, y, z),))
    return pr


# ---------------------------------------------------------------- main

def check_level(n, src, verbose=False, data=None):
    rel, bounds = load(os.path.join(src, 'ecurie%d.blueprint' % n))
    w = World(rel, bounds)
    g = GE.build_grid(n)   # the plan: boxes, places to reach
    out = {}
    out['support'] = support(w)
    out['doors'] = openings(w)
    out['light'], level, eaves = light(w)
    walk = player_reach(w)
    pr = []
    hut_ok = any((dx, 1, dz) in walk for dx, dz in ((0, -1),))
    if not hut_ok:
        pr.append('the counter (in front of the hut, (0, 1, -1)) cannot be reached')
    for c in g.must:
        if c not in walk:
            pr.append('%s cannot be reached on foot' % (c,))
    for name, cells in g.boxes:
        if not any((x, 1, z) in walk for x, z in cells):
            pr.append('box %s cannot be reached on foot' % name)
    out['player'] = pr
    starts = [(x, 1, w.z0 - STARTS_MARGIN) for x in range(w.x0, w.x1)]
    horse = body_reach(w, 2, starts)
    hp = []
    for name, cells in g.boxes:
        inside = set(cells)
        ok = [c for c in horse if all((c[0] + a, c[2] + b) in inside for a in (0, 1) for b in (0, 1))]
        if not ok:
            hp.append('box %s: no place for a horse inside it can be reached from the street' % name)
    out['horse'] = hp
    rider = body_reach(w, 4, starts)
    rp = []
    if not covers(rider, (0, 1, -1)):
        rp.append('a rider cannot reach the counter from the street')
    if n >= 3 and not covers(rider, (0, 1, GE.YARD[0] + 2)):
        rp.append('a rider cannot reach the yard from the street')
    out['rider'] = rp
    out['boxes'] = [] if len(g.boxes) == GE.BOXES_BY_LEVEL[n] else ['%d boxes, %d places at this level' % (len(g.boxes), GE.BOXES_BY_LEVEL[n])]
    out['ancres'] = ancres(w, n, g, data)
    out['sortie'] = sortie(w, data)
    stats = {'horse places': len(horse), 'rider places': len(rider), 'cells on foot': len(walk),
             'dark cells under the eaves, outdoors': len(eaves), 'boxes': ', '.join(b[0] for b in g.boxes)}
    return out, stats


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--src', default=GE.OUT)
    ap.add_argument('--ancres', default=GE.ANCRES)
    ap.add_argument('--verbose', action='store_true')
    a = ap.parse_args()
    with open(a.ancres, encoding='utf8') as f:
        data = json.load(f)
    failed = 0
    for n in range(1, 6):
        out, stats = check_level(n, a.src, a.verbose, data)
        bad = sum(len(v) for v in out.values())
        failed += bad
        print('ecurie%d  %s   (%s)' % (n, 'OK' if not bad else '%d PROBLEME(S)' % bad,
                                        ', '.join('%s: %s' % kv for kv in stats.items())))
        for k, v in out.items():
            print('   %-8s %s' % (k, 'ok' if not v else ''))
            for line in v:
                print('      - ' + line)
    sys.exit(1 if failed else 0)


if __name__ == '__main__':
    main()
