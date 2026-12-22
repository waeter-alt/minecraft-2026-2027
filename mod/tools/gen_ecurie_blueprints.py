"""Generates the five Écurie blueprints (the city's stables, one pack shared by every colony style).

Run from the repo root:  python -I -X utf8 mod/tools/gen_ecurie_blueprints.py [--out DIR]
Needs `pip install nbtlib`. `mod/tools/render_ecurie.py` draws them (whole views, cuts, slices) and
`mod/tools/check_ecurie.py` proves them (support of every block, player and horse paths, light, boxes per level).

Design (mock-ups of 2026-12-21, to be validated by Duncan before any Java):
  - the barn on the street: a gable front with a 3-wide, 4-high door (a rider goes in mounted), a central aisle open to
    the roof, two boxes on each side of it, the stable-master's counter with the hut block across the end of the aisle,
    the tack room behind it, hay lofts over the boxes and the tack room (a U around the aisle);
  - behind it, a yard reached by a 3-wide lane along the east side, and a row of outdoor boxes with double doors facing
    the yard, with the farrier's forge in the middle of that row.
One box per place of the player's stables (Ecuries.places: 3, 4, 5, 6, 8):
  1  a plank barn: 3 boxes, the 4th bay is the hay and oat store; tack room, no loft
  2  half-timbered on a stone plinth: the store becomes the 4th box, the hay goes up to the lofts (hay doors, hoist
     beams on the front gable), a hitching shelter with a trough along the west wall
  3  the yard and the lane open; the back row starts: the forge (farrier: "ferré de frais") and box 5
  4  box 6 east of the forge, the stable-master's room in the loft over the tack room, the yard paved
  5  boxes 7 and 8 close the back row; a louvred cupola with a weathervane on the barn's ridge, the colony's banners
Same frame as the other huts: x east, y up, z south, hut at the origin (y=1), ground y=0, the stables face north.
"""
import argparse
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtlib  # noqa: E402

import gen_relais_blueprints as R  # noqa: E402
import gen_mine_blueprints as MG  # noqa: E402  (its timber grid, roof and tile entity writers)
import check_blueprints  # noqa: E402

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources')
OUT = os.path.join(RES, 'blueprints', 'interregne', 'interregne', 'ecurie')
HUT = 'interregne:ecurie'
ANCRES = os.path.join(RES, 'data', 'interregne', 'ecurie_ancres.json')
SIGN = 'interregne:enseigne_ecurie'           # the horseshoe on the front gable (cite kit, 'facing')
VANE = 'interregne:girouette_fer_a_cheval'    # the cupola's weathervane topped by the same horseshoe (cite kit, 'deco')

M = 'minecraft:'
LOG = M + 'spruce_log'
STRIPPED = M + 'stripped_spruce_log'
PLANK = M + 'spruce_planks'
DARK = M + 'dark_oak_planks'
COBBLE = M + 'cobblestone'
MOSSY = M + 'mossy_cobblestone'
STONE_BRICKS = M + 'stone_bricks'
POLISHED = M + 'polished_andesite'
BRICKS = M + 'bricks'
GRAVEL = M + 'gravel'
COARSE = M + 'coarse_dirt'
GRASS = M + 'grass_block'
PATH = M + 'dirt_path'
STRAW = M + 'yellow_carpet'  # bedding of the boxes
BARS = M + 'iron_bars'
PLAIN, CROSSED = MG.PLAIN, MG.CROSSED

MG.dug = lambda g: set()   # nothing is dug under the stables
MG.HUT = HUT
R.SOLID.update({LOG, STRIPPED, PLANK, DARK, COBBLE, MOSSY, STONE_BRICKS, POLISHED, BRICKS, PLAIN, CROSSED, M + 'hay_block'})
R.CONNECT[BARS] = 'pane'

# ---------------------------------------------------------------- the plan (see the module docstring)
SITE = (-11, 11, -9, 15)      # x0, x1, z0, z1 of the ground the blueprint owns
FRONT = -9                    # forecourt row, the front edge of the box at every level
BARN = (-7, 7, -8, 4)         # outer walls of the barn; door x -1..1 in the north wall
AISLE = (-1, 1, -7, -1)       # x0, x1, z0, z1
WALL_TOP = 6                  # last wall row of the barn; loft floor at y 5, first roof row at y 7
LOFT = 5
# barn boxes: (name, side, z0, z1) inside x 3..6 (east) or -6..-3 (west), front on x = +-2, gates on the two cells
# nearest the door for A, nearest the counter for B
BARN_BOXES = [('A_ouest', -1, -7, -5), ('A_est', 1, -7, -5), ('B_ouest', -1, -3, -1), ('B_est', 1, -3, -1)]
TACK = (-6, 6, 1, 3)          # tack room, behind the counter (z 0)
LANE = (8, 10)                # x of the lane to the yard, z -8..4 (level 3+)
YARD = (5, 9)                 # z of the yard (level 3+)
ROW = (10, 15)                # back row: front wall z 10, boxes inside z 11..14, back wall z 15
ROW_TOP = 5                   # its last wall row: the eaves over the yard are at y 6, a rider passes under them
# back row bays, west to east: (name, x0, x1 inside, level it appears at); walls between them
ROW_BAYS = [('B7', -10, -8, 5), ('B5', -6, -4, 3), ('forge', -2, 2, 3), ('B6', 4, 6, 4), ('B8', 8, 10, 5)]
BOXES_BY_LEVEL = {1: 3, 2: 4, 3: 5, 4: 6, 5: 8}   # Ecuries.places(level)
# The ranks of the places (index of EcurieData's horses, BoxScreen's places), written out and NOT derived from ROW_BAYS
# (west to east): rank r is the box that opens with the place r. NIVEAU_PLACE is Ecuries.PLACE copied by hand.
RANGS = ['A_ouest', 'A_est', 'B_ouest', 'B_est', 'B5', 'B6', 'B7', 'B8']
NIVEAU_PLACE = [0, 0, 0, 2, 3, 4, 5, 5]
SIGN_AT = (0, 8, FRONT)       # on the front gable, over the beam band and under the gable window; back on the wall z -8
EXIT = (0.5, 0, FRONT + 0.5)  # where a horse is let out (Partir en selle from the city's stables): middle of the forecourt


def h3(x, y, z):
    return MG.h3(x, y, z)


class Grid(MG.MineGrid):
    def __init__(self):
        super().__init__()
        self.boxes = []      # (name, cells at y 1) of every box, for check_ecurie.py
        self.must = []       # cells a player must reach (hut, loft, room...)

    def door2(self, x, z, facing, mat='spruce', hinge='left'):
        for y, half in ((1, 'lower'), (2, 'upper')):
            self.put(x, y, z, M + mat + '_door', facing=facing, half=half, hinge=hinge, open='false', powered='false')

    def lean_to(self, x_wall, x_out, z0, z1, y_top, rise='east'):
        """Shed roof against a wall: shingles rising toward the wall (x_wall), one row per block outward and down, with
        the upside-down filler stair under each one, as Grid.gable does."""
        step = 1 if x_out > x_wall else -1
        out = 'west' if rise == 'east' else 'east'
        x, y = x_wall + step, y_top
        while True:
            for z in range(z0 - 1, z1 + 2):
                self.shingle(x, y, z, rise)
                if self.get(x, y - 1, z) is None:
                    self.stair(x, y - 1, z, R.ROOF_SUPPORT_STAIR, out, half='top')
            if x == x_out:
                return
            x, y = x + step, y - 1


def plinth(g, x, z, n):
    g.put(x, 1, z, (COBBLE if n == 1 else STONE_BRICKS if h3(x, 1, z) % 4 else MOSSY))


# ---------------------------------------------------------------- the barn

def barn_walls(g, n):
    """Level 1: plank walls on a cobble plinth, log corners and bay posts. Level 2+: timber frame on a stone plinth."""
    x0, x1, z0, z1 = BARN
    xposts = (x0, -2, 2, x1)
    zposts = (z0, -4, 0, z1)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if x not in (x0, x1) and z not in (z0, z1):
                continue
            along = x if z in (z0, z1) else z
            posts = xposts if z in (z0, z1) else zposts
            face = 'north' if z == z0 else 'south' if z == z1 else 'west' if x == x0 else 'east'
            for y in range(1, WALL_TOP + 1):
                if along in posts:
                    g.log(x, y, z, 'y', LOG)
                elif y == 1:
                    plinth(g, x, z, n)
                elif y == LOFT:
                    g.log(x, y, z, 'x' if z in (z0, z1) else 'z', LOG)  # beam band at the loft floor
                elif n == 1:
                    g.put(x, y, z, PLANK)
                else:
                    g.timber(x, y, z, face, crossed=(y == WALL_TOP and along % 2 == 0))
    # front door: 3 wide, 4 high, lintel at y 5 is the beam band; open barn-door leaves folded against the facade
    g.carve(-1, 1, 1, 4, z0, z0)
    for x in (-2, 2):
        for y in (1, 2, 3, 4):
            g.log(x, y, z0, 'y', LOG)
    for y in (1, 2, 3, 4):
        g.trapdoor(-3, y, z0 - 1, 'north', open_=True)   # the left leaf, flat on the wall
        g.trapdoor(3, y, z0 - 1, 'north', open_=True)
    # windows of the barn boxes: on the long walls (middle of each box) and on the front (boxes A)
    for side in (-1, 1):
        for zc in (-6, -2):
            g.window(side * x1, 2, zc, 2)
            g.shutters(side * x1, 2, zc, 'east' if side > 0 else 'west')
        g.window(side * 4, 2, z0, 2)
        g.window(side * 5, 2, z0, 2)
    # tack room windows (long walls) and back door to the yard
    for side in (-1, 1):
        g.window(side * x1, 2, 2, 2)
    g.window(-4, 2, z1, 2)
    g.window(4, 2, z1, 2)
    g.carve(0, 0, 1, 2, z1, z1)
    g.door2(0, z1, 'south')


def barn_floor(g, n):
    x0, x1, z0, z1 = BARN
    for x in range(x0 + 1, x1):
        for z in range(z0 + 1, z1):
            if AISLE[0] <= x <= AISLE[1] and z <= 0:
                g.put(x, 0, z, COBBLE if h3(x, 0, z) % 3 else STONE_BRICKS)     # the aisle's paving
            elif z <= -1:
                g.put(x, 0, z, COARSE)                                            # boxes, under the straw
            else:
                g.put(x, 0, z, PLANK)
    g.put(0, 0, z0, STONE_BRICKS)   # door sill
    g.put(-1, 0, z0, STONE_BRICKS)
    g.put(1, 0, z0, STONE_BRICKS)


def barn_boxes(g, n):
    """Box fronts on the aisle (posts, a planked and barred cell, a double gate), partitions, and the furnishing."""
    for name, side, bz0, bz1 in BARN_BOXES:
        fx = 2 * side
        inner = range(3, 7) if side > 0 else range(-6, -2)
        gates = (bz0, bz0 + 1) if name.startswith('A') else (bz1 - 1, bz1)
        solid_z = [z for z in range(bz0, bz1 + 1) if z not in gates]
        store = n == 1 and name == 'B_est'
        # planks to y 2, a grille of bars over the whole front (post to post) at y 3..4: a horse (1.6 high) and a
        # player (1.8) go under it through the double gate
        for z in solid_z:
            g.put(fx, 1, z, PLANK)
            g.put(fx, 2, z, PLANK)
        for z in range(bz0, bz1 + 1):
            g.put(fx, 3, z, BARS)
            g.put(fx, 4, z, BARS)
        for z in gates:
            g.gate(fx, 1, z, 'west' if side > 0 else 'east', 'spruce')
        g.fill(fx, fx, LOFT, LOFT, bz0, bz1, LOG, axis='z')   # lintel over the front
        # partition toward the next box / the tack room / the front wall is shared with the walls
        cells = [(x, z) for x in inner for z in range(bz0, bz1 + 1)]
        back = 6 * side
        if store:
            # level 1: the 4th bay is the store: hay bales and oat barrels against the walls, the middle kept clear
            for z in range(bz0, bz1 + 1):
                g.hay(back, 1, z)
                g.hay(back, 2, z)
            g.hay(back - side, 1, bz0)
            g.barrel(back - side, 1, bz1)
            g.barrel(back - 2 * side, 1, bz1)
            g.lantern(4 * side, 4, (bz0 + bz1) // 2, hanging=True)
            g.fill(3 * side, 6 * side, LOFT, LOFT, (bz0 + bz1) // 2, (bz0 + bz1) // 2, LOG, axis='x')
            continue
        # manger (hay) and water in the two back corners, straw everywhere else
        g.hay(back, 1, bz0)
        g.put(back, 1, bz1, M + 'water_cauldron', level='3')
        for x, z in cells:
            if g.get(x, 1, z) is None:
                g.put(x, 1, z, STRAW)
        # ceiling beam across the box carrying its lantern (the loft floor at level 2+ rests on it too)
        zc = (bz0 + bz1) // 2
        g.fill(3 * side, 6 * side, LOFT, LOFT, zc, zc, LOG, axis='x')
        g.lantern(4 * side, 4, zc, hanging=True)
        g.boxes.append((name, cells))
    # partitions between boxes A and B (z -4) up to the loft, posts on the aisle
    for side in (-1, 1):
        for x in range(3, 7):
            for y in (1, 2, 3):
                g.put(side * x, y, -4, PLANK)
            g.put(side * x, 4, -4, M + 'spruce_fence')
        g.fill(2 * side, 2 * side, 1, WALL_TOP, -4, -4, LOG, axis='y')
        g.fill(2 * side, 2 * side, 1, WALL_TOP, 0, 0, LOG, axis='y')
        g.log(2 * side, LOFT, -8, 'y', LOG)
    # tack room's north wall (z 0) behind boxes B
    for side in (-1, 1):
        for x in range(3, 7):
            for y in range(1, LOFT):
                g.put(side * x, y, 0, PLANK)
            g.log(side * x, LOFT, 0, 'x', LOG)
    # tie beams over the aisle at y 6 (a rider passes under y 5), lanterns hanging from them
    for z in (-6, -2):
        g.fill(-1, 1, WALL_TOP, WALL_TOP, z, z, LOG, axis='x')
        for side in (-1, 1):
            g.log(2 * side, WALL_TOP, z, 'y', LOG)
            g.log(2 * side, LOFT, z, 'y', LOG)
        g.lantern(0, WALL_TOP - 1, z, hanging=True)
    g.fill(-1, 1, WALL_TOP, WALL_TOP, -4, -4, LOG, axis='x')


def counter(g):
    """The stable-master's counter across the end of the aisle: a top slab, the hut block, a gate into the tack room."""
    g.slab(-1, 1, 0, 'spruce', 'top')
    g.put(0, 1, 0, HUT, facing='north')
    g.gate(1, 1, 0, 'north', 'spruce')
    g.fill(-1, 1, LOFT, LOFT, 0, 0, LOG, axis='x')
    g.lantern(-1, 2, 0)   # a lantern on the counter


def tack_room(g, n):
    x0, x1, z0, z1 = TACK
    # west: saddles on racks (trapdoors flat on the wall with a stair as the saddle tree), the ladder up (level 2+)
    for x in (-6, -5):
        g.stair(x, 2, z1, 'spruce', 'south', half='top')
    g.put(-6, 1, z1, M + 'loom')                      # saddle cloths
    g.barrel(-6, 1, 1, 'east')
    g.barrel(-6, 1, 2, 'east')
    g.barrel(-6, 2, 1)
    g.barrel(-4, 1, z1)
    if n >= 2:
        g.ladder(-2, 1, LOFT + 1, z1, 'north')   # on the post of the back wall, through the loft floor and one rung above it
    # east: the ledger, a desk and a stool, the grain bin
    g.put(4, 1, z1, M + 'lectern', facing='north', has_book='false', powered='false')
    g.put(6, 1, z1, M + 'crafting_table')
    g.barrel(6, 1, 1, 'west')
    g.barrel(6, 1, 2, 'west')
    g.slab(3, 1, 1, 'spruce', 'top')
    g.stair(3, 1, 2, 'spruce', 'south')   # a stool: its back away from the desk
    # lanterns under the loft / the beams
    g.fill(x0, x1, LOFT, LOFT, 2, 2, LOG, axis='x')
    for x in (-3, 3):
        g.lantern(x, LOFT - 1, 2, hanging=True)
    g.must.append((-2, 1, 2))


def lofts(g, n):
    """Level 2+: plank floors at y 5 over the boxes (x 2..6 each side) and over the tack room, railings on the aisle,
    hay bales stacked along the outer walls, hay doors in the front gable."""
    x0, x1, z0, z1 = BARN
    for side in (-1, 1):
        for x in range(2, 7):
            for z in range(-7, 0):
                if g.get(side * x, LOFT, z) is None:
                    g.put(side * x, LOFT, z, PLANK)
        for z in range(-7, 0):
            if z not in (-6, -4, -2):
                g.fence(2 * side, LOFT + 1, z, 'spruce')
        # hay along the walls, two high, leaving a walk along the railing
        for z in (-7, -6, -5, -3, -2):
            g.hay(side * 6, LOFT + 1, z)
            if z != -5:
                g.hay(side * 6, LOFT + 2, z)
            if z in (-7, -3):
                g.hay(side * 5, LOFT + 1, z, 'z')
        g.lantern(side * 4, LOFT + 1, -4)
    for x in range(x0 + 1, x1):
        for z in range(0, z1):
            if g.get(x, LOFT, z) is None:
                g.put(x, LOFT, z, PLANK)
    g.must.append((-3, LOFT + 1, 2))
    g.must.append((5, LOFT + 1, -5))


def stable_master_room(g):
    """Level 4+: the stable-master's room in the loft over the tack room (bed, chest, a small table)."""
    g.put(3, LOFT + 1, 3, M + 'red_bed', facing='west', part='head', occupied='false')
    g.put(4, LOFT + 1, 3, M + 'red_bed', facing='west', part='foot', occupied='false')
    g.barrel(5, LOFT + 1, 3)
    g.barrel(6, LOFT + 1, 3)
    g.slab(5, LOFT + 1, 1, 'spruce', 'top')
    g.stair(4, LOFT + 1, 1, 'spruce', 'west')
    g.put(3, LOFT + 1, 2, M + 'red_carpet')
    g.lantern(5, LOFT + 2, 1)
    g.must.append((3, LOFT + 1, 1))


def barn_roof(g, n):
    x0, x1, z0, z1 = BARN
    top = g.roof('x', x0, x1, z0, z1, WALL_TOP + 1, wall=PLANK if n == 1 else PLAIN)
    # a tall window in each gable, over the door and over the back door
    for z in (z0, z1):
        g.carve(0, 0, 9, 10, z, z)
        g.window(0, 9, z, 2)
    if n >= 2:
        # hay doors at x +-4 in the front gable (after the roof, which fills the gable), a hoist beam over each
        for side in (-1, 1):
            x = 4 * side
            for y, half in ((LOFT + 1, 'lower'), (LOFT + 2, 'upper')):
                g.put(x, y, z0, M + 'spruce_door', facing='north', half=half, hinge='left' if side < 0 else 'right',
                      open='false', powered='false')
            g.log(x, LOFT + 4, z0 - 1, 'z', LOG)
            g.chain(x, LOFT + 3, z0 - 1)
    return top


def cupola(g):
    """Level 5: a louvred cupola on the ridge, its own little roof and a weathervane."""
    ridge = 7 + 8
    for x in (-1, 0, 1):
        for z in (-3, -2, -1):
            g.put(x, ridge, z, PLANK)
    for x in (-1, 1):
        for z in (-3, -1):
            g.fill(x, x, ridge + 1, ridge + 2, z, z, LOG, axis='y')
    # louvres: open trapdoors standing on the outer face of each side (an open trapdoor lies against the side
    # opposite to its facing)
    for x, z, f in ((0, -3, 'south'), (0, -1, 'north'), (-1, -2, 'east'), (1, -2, 'west')):
        g.trapdoor(x, ridge + 1, z, f, open_=True)
        g.trapdoor(x, ridge + 2, z, f, open_=True)
    g.fill(-1, 1, ridge + 3, ridge + 3, -3, -1, PLANK)
    g.lantern(0, ridge + 1, -2)   # the cupola glows at night (and no monster spawns in it)
    g.roof('x', -1, 1, -3, -1, ridge + 4, wall=PLANK)
    # At the front end of the ridge (z -4, the roof's overhang): in the middle of it, the ridge in front hid the whole
    # vane (1.2 blocks) from the forecourt and the street.
    g.put(0, ridge + 7, -4, VANE)


# ---------------------------------------------------------------- outside

def hitching(g, n):
    """Level 2+: a shelter along the west wall: posts, a shed roof, a hitching rail and a stone trough."""
    xw, xo = BARN[0], -10
    z0, z1 = -7, -1
    for z in (z0, (z0 + z1) // 2, z1):
        g.fill(xo, xo, 1, 3, z, z, LOG, axis='y')
    g.lean_to(xw, xo, z0, z1, WALL_TOP)   # shingles x -8 y 6, x -9 y 5, x -10 y 4
    for z in range(z0 + 1, z1):
        if z != (z0 + z1) // 2:
            g.fence(xo, 1, z, 'spruce')   # the hitching rail between the posts
    # the trough: three water cauldrons between two stone ends, against the wall
    for z in range(-6, -1):
        g.put(-8, 0, z, COBBLE)
        g.put(-8, 1, z, STONE_BRICKS if z in (-6, -2) else M + 'water_cauldron', **({} if z in (-6, -2) else {'level': '3'}))
    g.lantern(-9, 4, -4, hanging=True)


def lane(g, n):
    """Level 3+: the lane to the yard along the east side, a fence on its outer edge, lamp posts at its mouth."""
    lx0, lx1 = LANE
    for x in range(lx0, lx1 + 1):
        for z in range(BARN[2], YARD[1] + 1):
            g.put(x, 0, z, (GRAVEL if h3(x, 0, z) % 4 else COARSE) if n < 4 else (COBBLE if h3(x, 0, z) % 3 else STONE_BRICKS))
    for z in range(BARN[2] + 1, YARD[1] + 1):
        g.fence(11, 1, z, 'spruce')
    g.fill(11, 11, 1, 2, BARN[2], BARN[2], LOG, axis='y')
    g.lantern(11, 3, BARN[2])


def yard(g, n):
    z0, z1 = YARD
    for x in range(SITE[0], SITE[1] + 1):
        for z in range(z0, z1 + 1):
            if g.get(x, 0, z) is None:
                if n >= 4:
                    g.put(x, 0, z, COBBLE if h3(x, 0, z) % 3 else STONE_BRICKS)
                else:
                    g.put(x, 0, z, GRAVEL if h3(x, 0, z) % 5 else COARSE)
    # trough against the barn's back wall, east of the door
    for x in (3, 4, 5, 6):
        g.put(x, 0, z0, COBBLE)
        g.put(x, 1, z0, STONE_BRICKS if x in (3, 6) else M + 'water_cauldron', **({} if x in (3, 6) else {'level': '3'}))
    # the west end of the yard is closed by a fence (no way round behind the hitching shelter)
    for z in range(z0, z1 + 1):
        g.fence(SITE[0], 1, z, 'spruce')
    for x in range(SITE[0], BARN[0]):
        g.fence(x, 1, BARN[3], 'spruce')
    # lamp posts in the corners by the barn, out of the way from the lane to the boxes
    g.lamp_post(-6, YARD[0], 2)
    g.lamp_post(7, YARD[0], 2)


def back_row(g, n):
    """The outdoor boxes facing the yard, the forge in the middle; built bay by bay (level 3: B5 + forge, 4: + B6,
    5: + B7, B8), always one closed building with its own gable roof."""
    z0, z1 = ROW
    bays = [b for b in ROW_BAYS if b[3] <= n]
    xa, xb = bays[0][1] - 1, bays[-1][2] + 1        # outer walls
    walls = {xa, xb} | {b[1] - 1 for b in bays} | {b[2] + 1 for b in bays}
    for x in range(xa, xb + 1):
        for z in range(z0, z1 + 1):
            edge = z in (z0, z1) or x in (xa, xb)
            if x in walls and z in (z0, z1):
                g.fill(x, x, 1, ROW_TOP, z, z, LOG, axis='y')
            elif edge:
                for y in range(1, ROW_TOP + 1):
                    if y == 1:
                        plinth(g, x, z, n)
                    elif y == ROW_TOP:
                        g.log(x, y, z, 'x' if z in (z0, z1) else 'z', LOG)
                    else:
                        g.timber(x, y, z, 'north' if z == z0 else 'south' if z == z1 else 'west' if x == xa else 'east')
            elif x in walls:
                for y in (1, 2, 3, 4):
                    g.put(x, y, z, PLANK)
                g.put(x, ROW_TOP, z, M + 'spruce_fence')
            g.put(x, 0, z, COARSE if not edge and x not in walls else STONE_BRICKS)
    for name, bx0, bx1, _lvl in bays:
        cells = [(x, z) for x in range(bx0, bx1 + 1) for z in range(z0 + 1, z1)]
        if name == 'forge':
            forge(g, bx0, bx1)
            continue
        west = bx0 < 0
        dx = (bx0, bx0 + 1) if west else (bx1 - 1, bx1)
        for i, x in enumerate(dx):
            g.carve(x, x, 1, 2, z0, z0)
            g.door2(x, z0, 'north', hinge='left' if i == 0 else 'right')
        g.window((bx0 + bx1) // 2, 2, z1, 1)
        back = z1 - 1
        g.hay(bx0 if west else bx1, 1, back)
        g.put(bx1 if west else bx0, 1, back, M + 'water_cauldron', level='3')
        for x, z in cells:
            if g.get(x, 1, z) is None:
                g.put(x, 1, z, STRAW)
        g.fill(bx0, bx1, ROW_TOP, ROW_TOP, z0 + 2, z0 + 2, LOG, axis='x')
        g.lantern((bx0 + bx1) // 2, ROW_TOP - 1, z0 + 2, hanging=True)
        g.boxes.append((name, cells))
    g.roof('z', z0, z1, xa, xb, ROW_TOP + 1, wall=CROSSED)
    # the forge's chimney, laid after the roof so that it goes through it
    for y in range(1, 13):
        g.put(0, y, z1, BRICKS)
    g.put(0, 13, z1, M + 'campfire', lit='true', signal_fire='false', facing='north', waterlogged='false')


def forge(g, bx0, bx1):
    """The farrier's forge: an open front, anvil, grindstone, a lit blast furnace under a brick hood and chimney,
    a quenching cauldron, the shoeing floor in the middle for the horse."""
    z0, z1 = ROW
    g.carve(-1, 1, 1, 3, z0, z0)
    for x in (-1, 0, 1):
        g.put(x, 0, z0, STONE_BRICKS)
    g.fill(-1, 1, 4, 4, z0, z0, LOG, axis='x')
    for x in range(bx0, bx1 + 1):
        for z in range(z0 + 1, z1):
            g.put(x, 0, z, STONE_BRICKS if h3(x, 0, z) % 3 else POLISHED)
    g.put(-2, 1, z0 + 2, M + 'anvil', facing='east')
    g.put(-2, 1, z0 + 4, M + 'smithing_table')
    g.put(2, 1, z0 + 2, M + 'grindstone', face='floor', facing='west')
    g.put(2, 1, z0 + 4, M + 'cauldron')
    # hearth against the back wall: bricks, the blast furnace in the middle, the chimney up through the roof
    for x in (-1, 1):
        g.put(x, 1, z1 - 1, BRICKS)
        g.put(x, 2, z1 - 1, BRICKS)
    g.put(0, 1, z1 - 1, M + 'blast_furnace', facing='north', lit='true')
    g.put(0, 2, z1 - 1, BRICKS)
    for x in (-1, 0, 1):
        g.put(x, 3, z1 - 1, BRICKS)
    g.fill(bx0, bx1, ROW_TOP, ROW_TOP, z0 + 2, z0 + 2, LOG, axis='x')
    g.lantern(-1, ROW_TOP - 1, z0 + 2, hanging=True)
    g.lantern(1, ROW_TOP - 1, z0 + 2, hanging=True)
    g.must.append((0, 1, z0 + 2))


def sign(g):
    """Every level: the horseshoe, flat on the front gable, its back against the wall, the opening up."""
    g.put(*SIGN_AT, SIGN, facing='north')


def banners(g):
    """Level 5: the colony's banners either side of the door and on the back row."""
    for x in (-2, 2):
        g.put(x, 6, BARN[2] - 1, 'minecolonies:colony_wall_banner', facing='north')


def ground(g, n):
    x0, x1, z0, z1 = SITE
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if g.get(x, 0, z) is not None:
                continue
            h = h3(x, 0, z) % 10
            if z == FRONT:
                g.put(x, 0, z, POLISHED if abs(x) <= 1 else STONE_BRICKS)
            elif abs(x) <= 1 and z < BARN[2]:
                g.put(x, 0, z, GRAVEL)
            elif BARN[0] - 1 <= x <= BARN[1] + 1 and BARN[2] - 1 <= z <= BARN[3] + 1:
                g.put(x, 0, z, PATH if h < 8 else GRAVEL)   # trodden round the barn
            else:
                g.put(x, 0, z, GRASS)


def level(n):
    def f(g):
        barn_floor(g, n)
        barn_walls(g, n)
        barn_boxes(g, n)
        counter(g)
        tack_room(g, n)
        if n >= 2:
            lofts(g, n)
            hitching(g, n)
        if n >= 3:
            lane(g, n)
            yard(g, n)
            back_row(g, n)
        if n >= 4:
            stable_master_room(g)
        barn_roof(g, n)
        sign(g)
        if n >= 5:
            cupola(g)
            banners(g)
        ground(g, n)
    return f


LEVELS = {n: level(n) for n in range(1, 6)}


def build_grid(n):
    g = Grid()
    LEVELS[n](g)
    R.assert_front(g, FRONT, 'ecurie%d' % n)
    R.connect(g)
    R.assert_access(g, 'ecurie%d' % n, g.must)
    if len(g.boxes) != BOXES_BY_LEVEL[n]:
        raise SystemExit('ecurie%d: %d boxes, %d expected' % (n, len(g.boxes), BOXES_BY_LEVEL[n]))
    return g


# ---------------------------------------------------------------- where the horses of the player stand (ecurie_ancres.json)

def anchor(name, cells):
    """The horse of a box: lying along the box's depth, its head toward the aisle (barn) or the yard (back row), its rump
    in front of the column of hay and water at the back. Returns (x, z, yaw) in blocks from the hut block's corner."""
    xs = sorted({x for x, _ in cells})
    zs = sorted({z for _, z in cells})
    if name in dict((b[0], b) for b in BARN_BOXES):
        side = dict((b[0], b[1]) for b in BARN_BOXES)[name]
        free_x = [x for x in xs if x != 6 * side]          # the back column holds the hay and the cauldron
        x = (min(free_x) + max(free_x) + 1) / 2
        z = (zs[0] + zs[-1] + 1) / 2
        yaw = 90 if side > 0 else -90                         # east box looks west, west box looks east (MC yaw)
        free = [(a, b) for a in free_x for b in zs]
    else:
        free_z = [z for z in zs if z != ROW[1] - 1]           # the back row of the box holds the hay and the cauldron
        x = (xs[0] + xs[-1] + 1) / 2
        z = (min(free_z) + max(free_z) + 1) / 2
        yaw = 180                                             # toward the doors and the yard (north)
        free = [(a, b) for a in xs for b in free_z]
    return x, z, yaw, free


def anchors(gs):
    """One anchor per rank, checked against the plans: the rank's box appears at the level of its place, the straw lies
    under the whole free part of it."""
    first = {}
    for n in sorted(gs):
        for name, _cells in gs[n].boxes:
            first.setdefault(name, n)
    assert sorted(first) == sorted(RANGS), 'boxes %s, ranks %s' % (sorted(first), RANGS)
    row_level = {b[0]: b[3] for b in ROW_BAYS}
    out = []
    for rang, name in enumerate(RANGS):
        level = max(1, NIVEAU_PLACE[rang])
        assert first[name] == level, '%s (rank %d) appears at level %d, its place opens at %d' % (name, rang, first[name], level)
        assert name not in row_level or row_level[name] == level, '%s: ROW_BAYS says level %d' % (name, row_level[name])
        g = gs[level]
        cells = dict(g.boxes)[name]
        x, z, yaw, free = anchor(name, cells)
        for c in free:
            got = g.get(c[0], 1, c[1])
            assert got and got[0] == STRAW, '%s: no straw at %s (%s)' % (name, c, got)
        out.append({'rang': rang, 'box': name, 'niveau': level, 'x': x, 'y': 1 / 16, 'z': z, 'lacet': yaw})
    return {'rangs': out, 'sortie': {'x': EXIT[0], 'y': EXIT[1], 'z': EXIT[2], 'lacet': 180}}


def to_root(g, n, box):
    root = MG.to_root(g, n, box)
    name = 'ecurie%d' % n
    root['name'] = nbtlib.String(name)
    te = root['tile_entities'][0]
    te['type'] = nbtlib.String(HUT)
    te['blueprintDataProvider']['schematicName'] = nbtlib.String(name)
    root['required_mods'] = nbtlib.List[nbtlib.String]([nbtlib.String('minecolonies'), nbtlib.String('domum_ornamentum'), nbtlib.String('interregne')])
    return root


def grids():
    return {n: build_grid(n) for n in LEVELS}


def common_box(gs):
    keys = [k for g in gs.values() for k in g.d]
    return (min(k[0] for k in keys), max(k[0] for k in keys), min(k[1] for k in keys), max(k[1] for k in keys),
            min(k[2] for k in keys), max(k[2] for k in keys))


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--out', default=OUT)
    ap.add_argument('--ancres', default=ANCRES, help='where to write the anchors of the horses (json)')
    a = ap.parse_args()
    MG.dug = lambda g: set()   # nothing dug under the stables
    MG.HUT = HUT
    os.makedirs(a.out, exist_ok=True)
    gs = grids()
    box = common_box(gs)
    roots = {}
    for n, g in gs.items():
        root = to_root(g, n, box)
        check_blueprints.require_ok(root, 'ecurie%d' % n)
        roots['ecurie%d' % n] = root
    check_blueprints.require_same_entrance(roots, 'ecurie')
    for name, root in roots.items():
        nbtlib.File(root, gzipped=True).save(os.path.join(a.out, name + '.blueprint'))
        print('wrote', name, (box[1] - box[0] + 1, box[3] - box[2] + 1, box[5] - box[4] + 1),
              len(gs[int(name[-1])].d), 'blocks,', len(gs[int(name[-1])].boxes), 'boxes')
    os.makedirs(os.path.dirname(a.ancres), exist_ok=True)
    with open(a.ancres, 'w', encoding='utf8', newline='\n') as f:
        json.dump(anchors(gs), f, indent=1)
        f.write('\n')
    print('wrote', a.ancres)
