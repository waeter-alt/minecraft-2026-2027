"""Generates the five Mine à couronnes blueprints (one pack, shared by every colony style).

Run from the repo root:  python -I -X utf8 mod/tools/gen_mine_blueprints.py
Needs `pip install nbtlib`. `mod/tools/render_mine.py` draws the result as isometric PNGs (whole views, close-ups, cuts).

The five levels go to the shared pack (blueprints/interregne/interregne/mine/), already padded to one footprint
(see procedure-nouvelle-hutte.md, point 1), and the bin slots to data/interregne/mine_pile.json.

Second design (2026-12-02), after Duncan found the first one (an adit in a quarried hill) cramped and odd. It follows the
stock MineColonies medievalspruce huts (altminer, smeltery): a half-timbered house with a stone plinth and a big slate
roof at the back, a working yard in front of it.
  - the miner's house, hut block on the counting-room counter facing the door;
  - a shaft in the west of the yard, lined with stone down to a gold vein, the bucket hanging from a windlass or a
    headframe over it;
  - a short rail from the shaft to the ore bin in the middle of the yard, where the colony's stock piles up (the mod fills
    the bin slots listed in mine_pile.json as the stock grows, like the bank vault).
  1  prospecting: a small cabin, a windlass over the shaft, a planked bin, the spoil heap
  2  working mine: the house (one storey), an open headframe, the rail, a stone bin, lamp posts
  3  the house gets its upper storey (the miner's room), the headframe its roof and wheel housing, a fenced yard
  4  a workshop lean-to against the east gable (anvil, grindstone), a paved yard, a framed bin
  5  a brick smelter and chimney in the workshop, a stone yard wall with gate pillars, the house dressed in gold banners

Same frame as the other huts: x east, y up, z south, hut at the origin (y=1), ground y=0, the house faces north.
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtlib  # noqa: E402
from nbtlib import Compound, List, String, Int, Short, Byte, IntArray  # noqa: E402

import gen_relais_blueprints as R  # noqa: E402
import check_blueprints  # noqa: E402

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources')
OUT = os.path.join(RES, 'blueprints', 'interregne', 'interregne', 'mine')
PILE = os.path.join(RES, 'data', 'interregne', 'mine_pile.json')
HUT = 'interregne:mine_couronnes'

M = 'minecraft:'
D = 'domum_ornamentum:'
LOG = M + 'spruce_log'
STRIPPED = M + 'stripped_spruce_log'
PLANK = M + 'spruce_planks'
STONE = M + 'stone'
ANDESITE = M + 'andesite'
COBBLE = M + 'cobblestone'
MOSSY = M + 'mossy_cobblestone'
TUFF = M + 'tuff'
DIRT = M + 'dirt'
COARSE = M + 'coarse_dirt'
GRASS = M + 'grass_block'
GRAVEL = M + 'gravel'
GOLD_ORE = M + 'gold_ore'
RAW_GOLD = M + 'raw_gold_block'
GOLD = M + 'gold_block'
BRICKS = M + 'bricks'
STONE_BRICKS = M + 'stone_bricks'
CHISELED = M + 'chiseled_stone_bricks'
POLISHED = M + 'polished_andesite'

# Domum Ornamentum timber framing, as in the stock medievalspruce huts: a spruce frame around an infill, both chosen by
# the block's tile entity (written for each one in timber_tile_entities). PLAIN = framed panel, CROSSED = with an X.
PLAIN = D + 'plain'
CROSSED = D + 'double_crossed'
FRAME_WOOD = M + 'spruce_planks'
INFILL = D + 'paper_extra'  # the whitewashed plaster of the stock huts

R.WALL = PLAIN  # gable ends of the roofs: plaster panels like the walls under them
R.FREE_WORDS = R.FREE_WORDS + ('rail',)  # one walks over rails
R.SOLID.update({M + "red_terracotta", LOG, STRIPPED, PLANK, STONE, ANDESITE, COBBLE, MOSSY, TUFF, BRICKS, STONE_BRICKS, CHISELED, POLISHED,
                GOLD_ORE, RAW_GOLD, PLAIN, CROSSED})
R.CONNECT[M + 'spruce_fence'] = 'fence'

ROCKS = (STONE, STONE, ANDESITE, COBBLE, TUFF, STONE, ANDESITE, MOSSY)

SITE = (-16, 10, -11, 8)    # x0, x1, z0, z1: everything the blueprint owns at ground level
HOUSE = (-6, 6, -2, 7)      # walls; inside x -5..5, z -1..6; door in the middle of the north wall
CABIN = (-3, 3, -2, 3)      # level 1 only
FRAME = (-13, -9, -5, -1)   # shaft collar ring and headframe posts, beside the house's west gable, not in front of it
SHAFT = (-12, -10, -4, -2)  # the hole
SX, SZ = -11, -3            # middle of the hole: the bucket hangs there
GATE = (-11, -5)            # in the north side of the railing; the ladder hangs just inside it
DEPTH = 6                   # shaft floor at y = -DEPTH
BIN = (-7, -3, -10, -6)     # rim; inside x -6..-4, z -9..-7; in the yard, west of the track to the door
RAIL = [(-11, -6, 'north_south'), (-11, -7, 'north_south'), (-11, -8, 'south_east'), (-10, -8, 'east_west'),
        (-9, -8, 'east_west'), (-8, -8, 'east_west')]  # from the shaft gate north, then east to the bin's lip
LIP = (-7, -8)
TROUGH = (3, 8, -9, -6)     # level 3+: gold washing trough in the east of the yard; rim, water inside
LEAN = (7, 10, -1, 5)       # workshop: x0 against the house, x1 posts line, z0, z1
CHIMNEY = (8, 9, 6, 7)
# Create machinery (level 1 up): all of it turns on real water, no hidden motor (unlike the Dépôt régional's).
# A mill race runs along the west edge from level 2; one water source at its head, the flowing water drives the wheels
# hanging over it (a source block does not flow: no wheel over it). Every part is a single block a builder can place.
RACE_W = (-15, -10, -3)     # x, z of the source, last z the water still flows to (7 blocks)
RACE_E = (9, -10, -5)       # level 5: second race, along the east edge of the yard, for the coin presses
MILL = (-16, -12, -11, -6)  # level 4+: open shed over the race and the crushers (posts x0, x1, z0, z1)
STAMP = (4, 8, -10, -5)     # level 5: coin-press gantry (posts)
CR = 'create:'
RED_TILE = M + 'red_terracotta'  # level 5 house roof
OPEN = 'open-gable'         # placeholder for roofs without gable walls, removed right after the roof is laid


def h3(x, y, z):
    return ((x * 73856093) ^ (y * 83492791) ^ (z * 19349663)) & 0xffff


class MineGrid(R.Grid):
    def __init__(self):
        super().__init__()
        self.slots = []
        self.tex = {}  # (x, y, z) -> textureData of a timber block, when not the plain plaster one
        self.shingle_tex = {}  # (x, y, z) -> tile block of a shingle, when not the slate of R.ROOF_FULL
        self.open = set()  # (x, z) at ground level that must stay empty: the races' flowing water

    def timber(self, x, y, z, facing, crossed=False, infill=INFILL):
        self.put(x, y, z, CROSSED if crossed else PLAIN, facing=facing)
        if infill != INFILL:
            self.tex[(x, y, z)] = infill

    def rail(self, x, z, shape):
        self.put(x, 1, z, M + 'rail', shape=shape, waterlogged='false')

    def door(self, x, z, facing, mat='spruce'):
        for y, half in ((1, 'lower'), (2, 'upper')):
            self.put(x, y, z, M + mat + '_door', facing=facing, half=half, hinge='left', open='false', powered='false')

    def ladder(self, x, y0, y1, z, facing):
        for y in range(y0, y1 + 1):
            self.put(x, y, z, M + 'ladder', facing=facing, waterlogged='false')

    def roof(self, slope, a0, a1, v0, v1, y, wall=PLAIN, over=1, ridge_over=1):
        R.WALL = wall
        top = self.gable(slope, a0, a1, v0, v1, y, over=over, ridge_over=ridge_over)
        R.WALL = PLAIN
        if wall == OPEN:
            back = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}
            for (x, y, z) in [p for p, e in self.d.items() if e[0] == OPEN]:
                del self.d[(x, y, z)]
                above = self.get(x, y + 1, z)
                if above and above[0] == R.SHINGLE:  # the gable wall stood in for this shingle's filler
                    self.stair(x, y, z, R.ROOF_SUPPORT_STAIR, back[dict(above[1])['facing']], half='top')
                elif above and above[0] == R.ROOF_FULL:  # under the ridge block
                    self.put(x, y, z, R.ROOF_SUPPORT)
        return top

    def kin(self, x, y, z, name, **props):
        self.put(x, y, z, CR + name, **props)

    def shutters(self, x, y, z, face, h=2):
        """Open spruce shutters folded flat on the wall either side of a window at (x, y..y+h-1, z) in a wall facing `face`."""
        dx, dz = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[face]
        sides = ((x - 1, z), (x + 1, z)) if dz else ((x, z - 1), (x, z + 1))
        for sx, sz in sides:
            for k in range(h):
                self.trapdoor(sx + dx, y + k, sz + dz, face, open_=True)


# ---------------------------------------------------------------- the house

def house_walls(g, n):
    """Half-timbered walls: stone plinth row, spruce posts at the corners and bay ends, plaster panels, windows.
    Level 3+ has an upper storey over a beam band at y 5."""
    x0, x1, z0, z1 = HOUSE
    top = 8 if n >= 3 else 4
    band = 5 if n >= 3 else None
    xposts, zposts = (-6, -2, 2, 6), (-2, 2, 7)
    sides = [('north', [(x, z0) for x in range(x0, x1 + 1)], xposts, 'x'),
             ('south', [(x, z1) for x in range(x0, x1 + 1)], xposts, 'x'),
             ('west', [(x0, z) for z in range(z0, z1 + 1)], zposts, 'z'),
             ('east', [(x1, z) for z in range(z0, z1 + 1)], zposts, 'z')]
    for face, cells, posts, axis in sides:
        for x, z in cells:
            along = x if axis == 'x' else z
            for y in range(1, top + 1):
                if along in posts:
                    g.log(x, y, z, 'y', LOG)
                elif y == 1:
                    g.put(x, y, z, STONE_BRICKS if h3(x, y, z) % 4 else COBBLE)
                elif y == band:
                    g.log(x, y, z, axis, LOG)
                elif band is None or y < band:
                    g.timber(x, y, z, face, infill=M + 'cobblestone')  # stone infill downstairs, like the stock mines
                else:
                    g.timber(x, y, z, face)
    # windows: two-high panes in the side bays of each floor
    floors = [2] + ([6] if n >= 3 else [])
    for y in floors:
        for x in (-4, 4):
            g.window(x, y, z0, 2)
            if y == 2:
                g.shutters(x, y, z0, 'north')  # downstairs only: upstairs they filled whole bays with brown
            g.window(x, y, z1, 2)
        g.window(x0, y, 4, 2)  # west wall, back bay
        g.window(x0, y, 0, 2)
        if y == 2:
            g.window(x1, y, 0, 2)  # east wall, ground floor only: the workshop roof covers the upper floor at level 4+
            if n < 4:
                g.shutters(x1, y, 0, 'east')
    if n >= 3:
        g.window(0, 6, z0, 2)  # over the door
        g.window(0, 6, z1, 2)
    # crossed panels flanking the door, as in the stock huts' entrances
    for x in (-1, 1):
        for y in (2, 3, 4):
            g.timber(x, y, z0, 'north', crossed=True)
    g.door(0, z0, 'north')
    # floor, and tie beams across the house that carry the lanterns (and the upper floor at level 3+)
    g.fill(x0 + 1, x1 - 1, 0, 0, z0 + 1, z1 - 1, PLANK)
    if band:
        g.fill(x0 + 1, x1 - 1, band, band, z0 + 1, z1 - 1, PLANK)
    tie = band or 5
    for x in (-2, 2):
        g.fill(x, x, tie, tie, z0 + 1, z1 - 1, LOG, axis='z')
    return top


def house_inside(g, n):
    x0, x1, z0, z1 = HOUSE
    # counting room: the hut block on a counter facing the door, the shelves behind
    for x in (-2, -1, 1, 2):
        g.slab(x, 1, 0, 'spruce', 'top')
    g.put(0, 1, 0, HUT, facing='north')
    g.barrel(-5, 1, 6)
    g.barrel(-4, 1, 6)
    g.barrel(-5, 2, 6)
    g.put(5, 1, 6, M + 'crafting_table')
    g.barrel(5, 1, 5, 'north')
    g.lantern(-2, 4, 2, hanging=True)
    g.lantern(2, 4, 2, hanging=True)
    if n >= 2:
        g.put(4, 1, 6, M + 'smithing_table')
        g.barrel(-5, 1, 2, 'east')
        g.barrel(-5, 1, 3, 'east')
        g.put(-3, 1, 1, M + 'lectern', facing='north', has_book='false', powered='false')  # the ledger, behind the counter
        g.put(1, 2, 0, M + 'heavy_weighted_pressure_plate', power='0')  # gold weighing tray on the counter
        g.put(5, 1, 2, M + 'cartography_table')  # plans of the vein
        g.slab(3, 1, 4, 'spruce', 'top')  # a table and two stools
        g.stair(2, 1, 4, 'spruce', 'west')
        g.stair(4, 1, 4, 'spruce', 'east')
    if n >= 3:
        g.ladder(-5, 1, 5, 5, 'east')  # up to the miner's room, through the floor, against the west wall
        g.put(3, 6, 5, M + 'red_bed', facing='east', part='foot', occupied='false')
        g.put(4, 6, 5, M + 'red_bed', facing='east', part='head', occupied='false')
        g.barrel(5, 6, 1)
        g.barrel(5, 6, 2)
        g.barrel(-4, 6, 6)
        g.put(-3, 6, 6, M + 'crafting_table')
        g.put(3, 6, 4, M + 'red_carpet')
        g.put(4, 6, 4, M + 'red_carpet')
        g.lantern(-2, 8, 3, hanging=True)
        g.lantern(2, 8, 3, hanging=True)
        for x in (-2, 2):
            g.fill(x, x, 9, 9, z0 + 1, z1 - 1, LOG, axis='z')  # upper tie beams, under the roof


def house(g, n):
    x0, x1, z0, z1 = HOUSE
    top = house_walls(g, n)
    house_inside(g, n)
    before = set(g.d)
    g.roof('z', z0, z1, x0, x1, top + 1, wall=CROSSED)  # crossed panels in the gables, as in the stock huts
    if n >= 5:
        # Level 5: the house's roof turns to red tiles (Duncan, 2026-12-02); the outbuildings keep their slate.
        for p in set(g.d) - before:
            if g.d[p][0] == R.SHINGLE:
                g.shingle_tex[p] = RED_TILE
            elif g.d[p][0] == R.ROOF_FULL:
                g.d[p] = (RED_TILE, g.d[p][1])


def cabin(g):
    """Level 1: a plank cabin with a cobble plinth, a small roof, the hut on a counter by the door."""
    x0, x1, z0, z1 = CABIN
    g.fill(x0 + 1, x1 - 1, 0, 0, z0 + 1, z1 - 1, PLANK)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not (x in (x0, x1) or z in (z0, z1)):
                continue
            corner = x in (x0, x1) and z in (z0, z1)
            for y in (1, 2, 3):
                if corner:
                    g.log(x, y, z, 'y', LOG)
                else:
                    g.put(x, y, z, COBBLE if y == 1 else PLANK)
    g.door(0, z0, 'north')
    g.window(-2, 2, z0)
    g.window(2, 2, z0)
    g.window(x0, 2, 1)
    g.window(x1, 2, 1)
    g.fill(0, 0, 4, 4, z0 + 1, z1 - 1, LOG, axis='z')
    g.roof('z', z0, z1, x0, x1, 4, wall=PLANK)
    g.slab(-1, 1, 0, 'spruce', 'top')
    g.slab(1, 1, 0, 'spruce', 'top')
    g.put(0, 1, 0, HUT, facing='north')
    g.barrel(-2, 1, 2)
    g.put(2, 1, 2, M + 'crafting_table')
    g.lantern(0, 3, 1, hanging=True)


# ---------------------------------------------------------------- shaft, headframe, bin, rail

def shaft(g, n):
    """A square shaft lined with rock, a gold vein at the bottom, a ladder down from the gate, lit at the bottom."""
    fx0, fx1, fz0, fz1 = FRAME
    sx0, sx1, sz0, sz1 = SHAFT
    for y in range(-DEPTH, 1):
        for x in range(fx0, fx1 + 1):
            for z in range(fz0, fz1 + 1):
                hole = sx0 <= x <= sx1 and sz0 <= z <= sz1
                h = h3(x, y, z)
                if hole and y > -DEPTH:
                    continue
                if hole:
                    g.put(x, y, z, RAW_GOLD if h % 5 == 0 else GOLD_ORE if h % 3 == 0 else ROCKS[h % len(ROCKS)])
                elif y == 0:
                    g.put(x, y, z, COBBLE if n == 1 else STONE_BRICKS if h % 5 else CHISELED)  # the collar
                elif y <= -DEPTH + 2 and h % 4 == 0:
                    g.put(x, y, z, GOLD_ORE)  # the vein shows in the walls near the bottom
                else:
                    g.put(x, y, z, ROCKS[h % len(ROCKS)])
    g.ladder(GATE[0], -DEPTH + 1, 0, GATE[1] + 1, 'south')  # on the north wall, right under the gate
    g.lantern(sx0, -DEPTH + 1, sz1)
    g.lantern(sx1, -DEPTH + 1, sz1)
    g.lantern(sx0, -DEPTH + 1, sz0)
    g.put(SX, 1, SZ, M + 'cauldron')  # the bucket, hanging over the hole


def windlass(g):
    """Level 1: two posts either side of the hole, a Create shaft across them with a cogwheel as drum and a hand crank
    at the west end: the miner winds the bucket up by hand."""
    for x in (FRAME[0], FRAME[1]):
        g.fill(x, x, 1, 3, SZ, SZ, LOG, axis='y')
    for x in range(FRAME[0], FRAME[1] + 1):
        g.kin(x, 4, SZ, 'shaft', axis='x')
    g.kin(SX, 4, SZ, 'cogwheel', axis='x')
    g.kin(FRAME[0] - 1, 4, SZ, 'hand_crank', facing='west')  # the crank's shaft is on the side opposite to `facing`
    for y in (2, 3):
        g.chain(SX, y, SZ)


def headframe(g, n):
    """Level 2+: four corner posts, two rings of beams, side posts carrying the axle, chain down to the bucket.
    Level 3+: taller, under a small open-gabled slate roof (a roof over a hoist, not a room)."""
    fx0, fx1, fz0, fz1 = FRAME
    top = 9 if n >= 3 else 7
    mid = 5 if n >= 3 else 4
    for x in (fx0, fx1):
        for z in (fz0, fz1):
            g.fill(x, x, 1, top, z, z, LOG, axis='y')
    for y in (mid, top):
        g.fill(fx0 + 1, fx1 - 1, y, y, fz0, fz0, LOG, axis='x')
        g.fill(fx0 + 1, fx1 - 1, y, y, fz1, fz1, LOG, axis='x')
        g.fill(fx0, fx0, y, y, fz0 + 1, fz1 - 1, LOG, axis='z')
        g.fill(fx1, fx1, y, y, fz0 + 1, fz1 - 1, LOG, axis='z')
    g.fill(fx1, fx1, mid + 1, top - 1, SZ, SZ, LOG, axis='y')  # east side post, the drum's axle ends against it
    # Drive from the race's first wheel (west of the frame): a gearbox in the railing turns the drive upright, a shaft
    # climbs the west face (in place of the side post), a second gearbox turns it back across the frame to the drum, a
    # large cogwheel over the hole. Gearbox `axis` is the one side pair it does NOT connect.
    g.kin(fx0 - 1, 1, SZ, 'shaft', axis='x')
    g.kin(fx0, 1, SZ, 'gearbox', axis='z')
    for y in range(2, top - 1):
        g.kin(fx0, y, SZ, 'shaft', axis='y')
    g.kin(fx0, top - 1, SZ, 'gearbox', axis='z')
    for x in range(fx0 + 1, fx1):
        g.kin(x, top - 1, SZ, 'shaft', axis='x')
    g.kin(SX, top - 1, SZ, 'large_cogwheel', axis='x')  # the drum: 3 blocks across, the chain hangs from its bottom
    for y in range(2, top - 2):
        g.chain(SX, y, SZ)
    # railing round the hole, a gate on the north side where the rail starts
    for x in range(fx0 + 1, fx1):
        if x != GATE[0]:
            g.fence(x, 1, fz0, 'spruce')
        g.fence(x, 1, fz1, 'spruce')
    for z in range(fz0 + 1, fz1):
        if z != SZ:
            g.fence(fx0, 1, z, 'spruce')  # the gearbox stands in the middle of the west side
        g.fence(fx1, 1, z, 'spruce')
    g.gate(GATE[0], 1, GATE[1], 'north', 'spruce')
    g.lantern(SX, mid - 1, fz0, hanging=True)  # over the gate
    g.lantern(SX, mid - 1, fz1, hanging=True)
    if n >= 3:
        g.roof('x', fx0, fx1, fz0, fz1, top + 1, wall=OPEN, over=0)  # no eaves: they would touch the house roof


def ore_bin(g, n):
    """The bin where the stock piles up: a one-block rim, filled from the floor to a heap.
    Slots are hut-relative, filled by the mod in list order as the stock grows."""
    x0, x1, z0, z1 = BIN
    rim = PLANK if n == 1 else COBBLE if n <= 3 else STONE_BRICKS
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            corner = x in (x0, x1) and z in (z0, z1)
            g.put(x, 0, z, rim if edge else (COARSE if n == 1 else COBBLE))
            if corner and n >= 4:
                g.fill(x, x, 1, 2, z, z, LOG, axis='y')
                g.lantern(x, 3, z)
            elif corner and n == 1:
                g.log(x, 1, z, 'y', LOG)
            elif edge:
                if (x, z) == LIP and n >= 2:
                    g.slab(x, 1, z, 'cobblestone' if n <= 3 else 'stone_brick')  # the low lip the rail tips over
                else:
                    g.put(x, 1, z, rim)
    cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
    inner = [(x, z) for x in range(x0 + 1, x1) for z in range(z0 + 1, z1)]
    inner.sort(key=lambda p: (abs(p[0] - cx) + abs(p[1] - cz), p))
    for x, z in inner:
        g.slots.append({'x': x, 'y': 1, 'z': z})
    for x, z in inner:
        if abs(x - cx) + abs(z - cz) <= 1:
            g.slots.append({'x': x, 'y': 2, 'z': z})
    g.slots.append({'x': cx, 'y': 3, 'z': cz})


def rail(g):
    for x, z, shape in RAIL:
        g.rail(x, z, shape)
        g.put(x, 0, z, GRAVEL)


def spoil(g):
    """Levels 1-2: the heap of waste rock dug out of the shaft, behind it."""
    for x, z, h in ((-14, 1, 2), (-13, 1, 2), (-14, 2, 2), (-13, 2, 1), (-12, 1, 1), (-12, 2, 1), (-14, 3, 1),
                    (-13, 3, 1), (-14, 0, 1)):
        for y in range(1, h + 1):
            g.put(x, y, z, GRAVEL if h3(x, y, z) % 3 == 0 else COBBLE)


def trough(g, n):
    """Level 3+: the washing trough where the ore is rinsed before it goes to the bin."""
    x0, x1, z0, z1 = TROUGH
    rim = PLANK if n < 5 else STONE_BRICKS
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            g.put(x, 0, z, rim)
            if x in (x0, x1) or z in (z0, z1):
                g.put(x, 1, z, rim)
            else:
                g.water(x, 1, z)
    g.barrel(x1 + 1, 1, z0)
    g.put(x1 + 1, 1, z1, M + 'cauldron')


def woodpile(g, n):
    """Level 2+: pit props stacked by the east fence; level 5 moves them off the coin presses' race."""
    for x in ((4, 5) if n >= 5 else (8, 9)):
        for y in (1, 2):
            g.log(x, y, -4, 'z', LOG)
            g.log(x, y, -3, 'z', LOG)
    g.log(4 if n >= 5 else 8, 3, -4, 'z', LOG)


# ---------------------------------------------------------------- races and mills (Create)

def race(g, n, x, z0, z1):
    """A stone channel one block wide, its water at ground level: one source at the north end (z0), flowing south to z1.
    Only the source is in the blueprint; the game makes the flowing water."""
    wall = COBBLE if n < 5 else STONE_BRICKS
    for z in range(z0 - 1, z1 + 2):
        for xx in (x - 1, x + 1):
            g.put(xx, 0, z, wall)
            g.put(xx, -1, z, wall)
        g.put(x, -1, z, wall)
    g.put(x, 0, z0 - 1, wall)
    g.put(x, 0, z1 + 1, wall)
    g.water(x, 0, z0)
    for z in range(z0 + 1, z1 + 1):
        g.open.add((x, z))


def wheel(g, x, z):
    """A small water wheel over the race, its axle across the flow (it turns on the water flowing under it)."""
    g.kin(x, 1, z, 'water_wheel', facing='east')


def west_mill(g, n):
    """Level 2: the race and the headframe's wheel. Levels 3-4: a second wheel turns a millstone (on a gearbox: the only side
    a millstone takes a drive from is its bottom). Level 5: two crushing wheels under an open shed; they must turn
    against each other, so one of them takes its drive through a pair of cogwheels (one mesh = reversed)."""
    x, z0, z1 = RACE_W
    race(g, n, x, z0, z1)
    wheel(g, x, SZ)
    if n in (3, 4):
        wheel(g, x, -8)
        g.kin(x + 1, 1, -8, 'shaft', axis='x')
        g.kin(x + 2, 1, -8, 'gearbox', axis='z')
        g.kin(x + 2, 2, -8, 'millstone')
    if n >= 5:
        wheel(g, x, -9)
        g.kin(x + 1, 1, -9, 'shaft', axis='x')
        g.kin(x + 2, 1, -9, 'crushing_wheel', axis='x')
        wheel(g, x, -6)
        g.kin(x + 1, 1, -6, 'cogwheel', axis='x')
        g.kin(x + 1, 1, -7, 'cogwheel', axis='x')
        g.kin(x + 2, 1, -7, 'crushing_wheel', axis='x')
        g.put(x + 2, 2, -8, M + 'hopper', facing='down', enabled='true')  # ore in, between the wheels
        mx0, mx1, mz0, mz1 = MILL
        for px in (mx0, mx1):
            for pz in (mz0, mz1):
                g.fill(px, px, 1, 3, pz, pz, LOG, axis='y')
        g.fill(mx0 + 1, mx1 - 1, 3, 3, mz0, mz0, LOG, axis='x')
        g.fill(mx0 + 1, mx1 - 1, 3, 3, mz1, mz1, LOG, axis='x')
        g.fill(mx0, mx0, 3, 3, mz0 + 1, mz1 - 1, LOG, axis='z')
        g.fill(mx1, mx1, 3, 3, mz0 + 1, mz1 - 1, LOG, axis='z')
        g.lantern(mx1, 2, -8, hanging=True)
        g.roof('x', mx0, mx1, mz0, mz1, 4, wall=OPEN, ridge_over=0)  # open gables: the wheels show from the yard


def stamp_mill(g, n):
    """Level 5: the coin presses. A second race along the east edge of the yard, two wheels, each lifting its drive one
    block by a pair of cogwheels into a row of three mechanical presses over depots (a press may not stand on a basin).
    The presses only stamp when something lies on their depot; wheels, cogs and axles turn all the time. An open timber
    gantry, no roof: from the yard and from above the machine is the thing you see."""
    x, z0, z1 = RACE_E
    race(g, n, x, z0, z1)
    for z in (-9, -6):
        wheel(g, x, z)
        g.kin(x - 1, 1, z, 'cogwheel', axis='x')
        g.kin(x - 1, 2, z, 'cogwheel', axis='x')
        for px in (x - 2, x - 3, x - 4):
            g.kin(px, 2, z, 'mechanical_press', facing='east')
            g.kin(px, 1, z, 'depot')
    sx0, sx1, sz0, sz1 = STAMP
    g.fill(sx0, sx1 - 1, 0, 0, sz0, sz1, STONE_BRICKS)
    for px in (sx0, sx1):
        for pz in (sz0, sz1):
            g.fill(px, px, 1, 4, pz, pz, LOG, axis='y')
    g.fill(sx0 + 1, sx1 - 1, 4, 4, sz0, sz0, LOG, axis='x')
    g.fill(sx0 + 1, sx1 - 1, 4, 4, sz1, sz1, LOG, axis='x')
    g.fill(sx0, sx0, 4, 4, sz0 + 1, sz1 - 1, LOG, axis='z')
    g.fill(sx1, sx1, 4, 4, sz0 + 1, sz1 - 1, LOG, axis='z')
    g.fill(sx0 + 1, sx1 - 1, 4, 4, -7, -7, LOG, axis='x')  # tie beam between the two rows, carries the lantern
    g.lantern(6, 3, -7, hanging=True)


# ---------------------------------------------------------------- workshop, smelter

def workshop(g, n):
    """Level 4+: a lean-to against the house's east gable, open to the north and east, roof falling to the east."""
    x0, x1, z0, z1 = LEAN
    g.fill(x0, x1, 0, 0, z0, z1, COBBLE)
    for z in (z0, 2, z1):
        g.fill(x1, x1, 1, 3, z, z, LOG, axis='y')
    g.fill(x1, x1, 3, 3, z0 + 1, z1 - 1, LOG, axis='z')
    for z in (z0, z1):
        g.fill(x0, x1 - 1, 3, 3, z, z, LOG, axis='x')  # end beams from the house wall to the posts
    # roof: rows rising westward to the house wall, each on an upside-down filler like the stock roofs
    for k, x in enumerate(range(x1 + 1, x0 - 1, -1)):
        y = 3 + k
        for z in range(z0, z1 + 1):
            g.shingle(x, y, z, 'west')
            if g.get(x, y - 1, z) is None:
                g.stair(x, y - 1, z, R.ROOF_SUPPORT_STAIR, 'east', half='top')
    g.put(9, 1, 0, M + 'anvil', facing='north')
    g.put(9, 1, 3, M + 'grindstone', face='floor', facing='north')
    g.barrel(7, 1, z1)
    g.barrel(7, 2, z1)
    g.barrel(7, 1, z1 - 1)
    g.lantern(9, 2, 2, hanging=True)
    if n >= 5:
        cx0, cx1, cz0, cz1 = CHIMNEY
        g.fill(cx0, cx1, 0, 0, cz0, cz1, STONE_BRICKS)
        g.fill(cx0, cx1, 1, 11, cz0, cz1, BRICKS)
        g.fill(cx0, cx1, 1, 1, cz0, cz1, STONE_BRICKS)
        for x in (cx0, cx1):
            g.wall(x, 12, cz0)
            g.wall(x, 12, cz1)
        g.put(8, 1, z1, M + 'blast_furnace', facing='north', lit='true')
        g.put(9, 1, z1, M + 'blast_furnace', facing='north', lit='true')
        g.air(7, 2, z1)
        g.barrel(7, 1, z1 - 2)


# ---------------------------------------------------------------- yard

def edge(n, x, z):
    """True where the yard's fence/wall may stand: not on a race (its stone channel is the edge there, and a wall would
    hide the wheels from the yard)."""
    if n >= 2 and x <= RACE_W[0] + 1 and z <= RACE_W[2] + 1:
        return False
    return not (n >= 5 and x >= RACE_E[0] - 1 and z <= RACE_E[2] + 1)


def yard(g, n):
    if n in (3, 4):
        for x in range(SITE[0], SITE[1] + 1):
            if abs(x) > 1 and edge(n, x, SITE[2]):
                g.fence(x, 1, SITE[2], 'spruce')
        for z in range(SITE[2] + 1, -2):
            for x in (SITE[0], SITE[1]):
                if edge(n, x, z):
                    g.fence(x, 1, z, 'spruce')
    if n >= 5:
        for x in range(SITE[0], SITE[1] + 1):
            if abs(x) > 2 and edge(n, x, SITE[2]):
                g.put(x, 1, SITE[2], STONE_BRICKS)
                g.slab(x, 2, SITE[2], 'stone_brick')
        for z in range(SITE[2] + 1, -2):
            for x in (SITE[0], SITE[1]):
                if not edge(n, x, z):
                    continue
                g.put(x, 1, z, STONE_BRICKS)
                g.slab(x, 2, z, 'stone_brick')
        for x in (-2, 2):  # gate pillars where the lamp posts stood
            g.fill(x, x, 1, 2, SITE[2], SITE[2], STONE_BRICKS)
            g.put(x, 3, SITE[2], CHISELED)
            g.lantern(x, 4, SITE[2])
        for x in (-2, 2):
            g.banner(x, 4, HOUSE[2] - 1, 'north', 'yellow')  # on the posts either side of the door
        g.put(0, 3, HOUSE[2], GOLD)  # gilded lintel over the door
    gateway(g, n)


def gateway(g, n):
    """The way into the yard, on the front edge of the box at every level (procedure-nouvelle-hutte.md, point 1: the
    door bay a road lines up with is on the edge, at the same place on every level; the house door is 9 blocks back,
    behind the yard). Levels 1-4: a timber mine gate, two posts and a beam, lanterns hanging from it (they replace the
    lamp posts of the first design); level 5: a stone lintel across the gate pillars of the yard wall."""
    z = SITE[2]
    if n >= 5:
        for x in (-1, 0, 1):
            g.slab(x, 3, z, 'stone_brick', kind='top')
        return
    for x in (-2, 2):
        g.fill(x, x, 1, 3, z, z, LOG, axis='y')
    g.fill(-2, 2, 4, 4, z, z, STRIPPED, axis='x')
    for x in (-1, 1):
        g.lantern(x, 3, z, hanging=True)


def rect_dist(x, z, r):
    dx = max(r[0] - x, 0, x - r[1])
    dz = max(r[2] - z, 0, z - r[3])
    return (dx * dx + dz * dz) ** 0.5


def ground(g, n):
    """Grass outside the yard; in it gravel tracks, worn dirt around the shaft and the bin; paved from level 4."""
    x0, x1, z0, z1 = SITE
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if g.get(x, 0, z) is not None or (x, z) in g.open or (SHAFT[0] <= x <= SHAFT[1] and SHAFT[2] <= z <= SHAFT[3]):
                continue  # the shaft's mouth stays open (it was paved over until 2026-12-02)
            h = h3(x, 0, z) % 10
            in_yard = z <= HOUSE[2] - 1 and x > SITE[0] or (n >= 4 and LEAN[0] <= x <= LEAN[1] and z <= LEAN[3])
            track = abs(x) <= 1 and z < HOUSE[2]
            near = min(rect_dist(x, z, FRAME), rect_dist(x, z, BIN)) <= 1.6 + (0.9 if h % 3 == 0 else 0)
            if n >= 4 and in_yard:
                g.put(x, 0, z, STONE_BRICKS if h < 4 else POLISHED if h < 6 else COBBLE if h < 8 else GRAVEL)
            elif track:
                g.put(x, 0, z, GRAVEL if h < 8 else COARSE)
            elif near:
                g.put(x, 0, z, COARSE if h < 8 else GRAVEL)
            else:
                g.put(x, 0, z, GRASS)


def level(n):
    def f(g):
        shaft(g, n)
        ore_bin(g, n)
        if n == 1:
            cabin(g)
            windlass(g)
        else:
            house(g, n)
            headframe(g, n)
            rail(g)
        if n <= 2:
            spoil(g)
        if n >= 2:
            woodpile(g, n)
        if n in (3, 4):
            trough(g, n)
        yard(g, n)
        if n >= 2:
            west_mill(g, n)
        if n >= 5:
            stamp_mill(g, n)
        if n >= 4:
            workshop(g, n)
        ground(g, n)
    return f


LEVELS = {n: level(n) for n in range(1, 6)}
MUST = [(LIP[0] - 1, 1, LIP[1]), (GATE[0], 1, GATE[1])]


def build_grid(n):
    g = MineGrid()
    LEVELS[n](g)
    R.connect(g)
    R.assert_access(g, 'mine%d' % n, MUST if n >= 2 else MUST[:1])
    return g


def shingle_tile_entities(g, x0, y0, z0):
    """As R.shingle_tile_entities, with the tile block per shingle (the level 5 house roof is red)."""
    return [Compound({
        'id': String('domum_ornamentum:materially_retexturable'),
        'x': Short(x - x0), 'y': Short(y - y0), 'z': Short(z - z0),
        'textureData': Compound({'minecraft:block/clay': String(g.shingle_tex.get((x, y, z), R.ROOF_FULL)),
                                 'minecraft:block/oak_planks': String(R.ROOF_SUPPORT)}),
    }) for (x, y, z), (name, _) in sorted(g.d.items()) if name == R.SHINGLE]


def timber_tile_entities(g, x0, y0, z0):
    """One Domum tile entity per timber panel (frame wood + infill), like the shingles: no texture in game without it."""
    out = []
    for (x, y, z), (name, _) in sorted(g.d.items()):
        if name in (PLAIN, CROSSED):
            out.append(Compound({
                'id': String('domum_ornamentum:materially_retexturable'),
                'x': Short(x - x0), 'y': Short(y - y0), 'z': Short(z - z0),
                'textureData': Compound({'minecraft:block/dark_oak_planks': String(g.tex.get((x, y, z), INFILL)),
                                         'minecraft:block/oak_planks': String(FRAME_WOOD)}),
            }))
    return out


def dug(g):
    """Cells under the ground that must be emptied when the mine is posed: the shaft down to its floor, and the races'
    channels at ground level where the water flows."""
    sx0, sx1, sz0, sz1 = SHAFT
    cells = {(x, y, z) for x in range(sx0, sx1 + 1) for z in range(sz0, sz1 + 1) for y in range(-DEPTH + 1, 1)}
    cells |= {(x, 0, z) for (x, z) in g.open}
    return cells


def to_root(g, n, box):
    x0, x1, y0, y1, z0, z1 = box
    sx, sy, sz = x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1
    hx, hy, hz = -x0, -y0 + 1, -z0
    pal = R.Palette()
    # nothing set: structurize:blocksubstitution under the hut level (the terrain stays), air above it
    structure = R.empty_cells(pal, sx, sy, sz, hy)
    for (x, y, z), (name, props) in g.d.items():
        structure[((y - y0) * sz + (z - z0)) * sx + (x - x0)] = pal.get(name, props)
    # dug on purpose under the hut level: the shaft and the races' flowing water (check_blueprints.py accepts cave_air
    # there, and only there would plain air be refused)
    for (x, y, z) in dug(g):
        if (x, y, z) not in g.d:
            structure[((y - y0) * sz + (z - z0)) * sx + (x - x0)] = pal.get(M + 'cave_air', ())
    packed = []
    for i in range(0, len(structure), 2):
        hi = structure[i]
        lo = structure[i + 1] if i + 1 < len(structure) else 0
        value = (hi << 16) | lo
        if value >= 1 << 31:
            value -= 1 << 32
        packed.append(value)
    name = 'mine%d' % n
    te = Compound({
        'mirror': Byte(0), 'inWarehouse': Byte(0), 'colony': Int(0), 'main': Byte(0),
        'inventory': List[Compound]([Compound({'empty': Byte(1)}) for _ in range(27)]),
        'type': String(HUT), 'version': Int(0), 'tagSIze': Int(0), 'Item': String(''),
        'blueprintDataProvider': Compound({
            'corner1': Compound({'x': Int(-hx), 'y': Int(-hy), 'z': Int(-hz)}),
            'corner2': Compound({'x': Int(sx - 1 - hx), 'y': Int(sy - 1 - hy), 'z': Int(sz - 1 - hz)}),
            'schematicName': String(name), 'posTagMap': List[Compound]([])}),
        'pos': Compound({'x': Int(0), 'y': Int(0), 'z': Int(0)}),
        'x': Short(hx), 'y': Short(hy), 'z': Short(hz), 'style': String(''), 'id': String('minecolonies:colonybuilding')})
    return Compound({
        'size_x': Short(sx), 'size_y': Short(sy), 'size_z': Short(sz),
        'required_mods': List[String]([String('minecolonies'), String('domum_ornamentum'), String('create'), String('interregne')]),
        'entities': List[Compound]([]),
        'blocks': IntArray(packed),
        'tile_entities': List[Compound]([te] + shingle_tile_entities(g, x0, y0, z0) + timber_tile_entities(g, x0, y0, z0)),
        'name': String(name), 'palette': List[Compound](pal.entries),
        'version': Byte(1), 'mcversion': Int(2730),
        'optional_data': Compound({'structurize': Compound({'primary_offset': Compound({'x': Int(hx), 'y': Int(hy), 'z': Int(hz)})})}),
    })


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    grids = {n: build_grid(n) for n in LEVELS}
    keys = [k for g in grids.values() for k in g.d]
    box = (min(k[0] for k in keys), max(k[0] for k in keys), min(k[1] for k in keys), max(k[1] for k in keys),
           min(k[2] for k in keys), max(k[2] for k in keys))
    pile = {}
    for n, g in grids.items():
        root = to_root(g, n, box)
        check_blueprints.require_ok(root, 'mine%d' % n)
        nbtlib.File(root, gzipped=True).save(os.path.join(OUT, 'mine%d.blueprint' % n))
        pile[str(n)] = [[s['x'], s['y'] - 1, s['z']] for s in g.slots]
        print('wrote mine%d' % n, (box[1] - box[0] + 1, box[3] - box[2] + 1, box[5] - box[4] + 1), len(g.d), 'blocks')
    check_blueprints.require_same_entrance({'mine%d' % n: to_root(g, n, box) for n, g in grids.items()}, 'mine')
    os.makedirs(os.path.dirname(PILE), exist_ok=True)
    with open(PILE, 'w', encoding='utf8') as f:
        json.dump(pile, f, indent=1)
