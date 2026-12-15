"""Coffre emblème -> site/assets/models/chest.glb

Même silhouette, mêmes dimensions et mêmes nœuds que le coffre construit en code
(CH = { w: 5, h: 2.2, d: 3.4, t: 0.25, lidH: 0.9 }), voir DESIGN.md §4.5.
    blender -b --factory-startup --python build_chest.py
"""
import os
import sys
import math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common as cm
from common import box, cyl, make_part, prim_cyl, prim_box, prim_lathe, prim_grid, prim_ring_profile, jit

W, H, D, T, LH = 5.0, 2.2, 3.4, 0.25, 0.9
SEAL_Y = H + LH + 0.06  # 3.16

cm.reset_scene()
cm.RNG.seed(11)

ALONG_X = ((0, 1, 0), (1, 0, 0))   # planches horizontales le long de x
ALONG_Z = ((0, 1, 0), (0, 0, 1))
TOP_X = ((0, 0, 1), (1, 0, 0))     # dessus : planches le long de x


def rivet(name, pos, axis, node, r=0.045, paint='iron_dark', h=0.05):
    prof = [(r, -h / 2), (r, 0.0), (r * 0.62, h * 0.42), (0.0, h / 2)]
    v, f = prim_lathe(prof, 6, close_top=False)
    rot = {'z': (math.pi / 2, 0, 0), '-z': (-math.pi / 2, 0, 0), 'x': (0, 0, -math.pi / 2),
           '-x': (0, 0, math.pi / 2), 'y': None}[axis]
    return make_part(name, (v, f), paint, pos, rot, node, bevel=0.0, smooth=True)


# ============================================================ caisse (body)
N = 'body'
box('bottom', (W - 0.04, T, D - 0.04), (0, T / 2, 0), 'wood_oak_in', node=N, plank=TOP_X, bevel=0.04)
ph = H / 4
for k in range(4):
    y = ph / 2 + k * ph
    for s in (-1, 1):
        box(f'wall_fb_{k}_{s}', (W, ph - 0.014, T), (jit(0.006), y, s * (D / 2 - T / 2) + jit(0.006)), 'wood_oak',
            rot=(0, 0, jit(0.004)), node=N, plank=ALONG_X, bevel=0.045)
        box(f'wall_side_{k}_{s}', (T, ph - 0.014, D - 2 * T), (s * (W / 2 - T / 2) + jit(0.006), y, jit(0.006)),
            'wood_oak', rot=(jit(0.004), 0, 0), node=N, plank=ALONG_Z, bevel=0.045)

# velours plissé du fond (coussin)
vw, vd = W - 2 * T - 0.02, D - 2 * T - 0.02


def cushion(u, v):
    base = math.sin(math.pi * u) ** 0.6 * math.sin(math.pi * v) ** 0.6 * 0.07
    folds = 0.022 * math.sin(u * 17 + math.sin(v * 6.0) * 2.2) * math.sin(math.pi * v)
    return base + folds


make_part('velvet_bottom', prim_grid(vw, vd, 22, 14, cushion), 'velvet', (0, T + 0.015, 0), node=N, smooth=True,
          recalc=False)
# rebord de velours (bourrelet) le long des parois
for s in (-1, 1):
    cyl(f'velvet_roll_fb_{s}', 0.07, vw, (0, T + 0.05, s * (vd / 2 - 0.04)), 'velvet', segs=8, axis='x', node=N,
        bevel=0.0)
    cyl(f'velvet_roll_side_{s}', 0.07, vd - 0.1, (s * (vw / 2 - 0.04), T + 0.05, 0), 'velvet', segs=8, axis='z',
        node=N, bevel=0.0)

# cerclage de fer en haut de la caisse
o = 0.05
for s in (-1, 1):
    box(f'band_top_fb_{s}', (W + 2 * o, 0.22, 0.08), (0, H - 0.2, s * (D / 2 + 0.02)), 'iron', node=N, bevel=0.025)
    box(f'band_top_side_{s}', (0.08, 0.22, D + 2 * o), (s * (W / 2 + 0.02), H - 0.2, 0), 'iron', node=N, bevel=0.025)
    box(f'band_bot_fb_{s}', (W + 2 * o, 0.16, 0.08), (0, 0.32, s * (D / 2 + 0.02)), 'iron', node=N, bevel=0.022)
    box(f'band_bot_side_{s}', (0.08, 0.16, D + 2 * o), (s * (W / 2 + 0.02), 0.32, 0), 'iron', node=N, bevel=0.022)


def free_x(x):
    """Pas de rivet sous les engrenages, les bandes verticales ni la serrure."""
    for gx in (-1.05, 1.05):
        if abs(x - gx) < 0.42:
            return False
    for bx in (-1.85, 1.85):
        if abs(x - bx) < 0.24:
            return False
    return True


xs = [-2.15 + i * 0.3 for i in range(15)]
for s in (-1, 1):
    for i, x in enumerate(xs):
        if free_x(x):
            rivet(f'rv_top_{s}_{i}', (x, H - 0.2, s * (D / 2 + 0.065)), 'z' if s > 0 else '-z', N)
        if free_x(x) and abs(x) > 0.5:
            rivet(f'rv_bot_{s}_{i}', (x, 0.32, s * (D / 2 + 0.065)), 'z' if s > 0 else '-z', N)
    for i, z in enumerate([-1.3 + k * 0.325 for k in range(9)]):
        if abs(z) > 0.25:
            rivet(f'rv_side_{s}_{i}', (s * (W / 2 + 0.065), H - 0.2, z), 'x' if s > 0 else '-x', N)

# bandes verticales (avant/arrière) + bande centrale sur les flancs
for x in (-1.85, 1.85):
    for s in (-1, 1):
        box(f'vband_{x}_{s}', (0.32, H, 0.07), (x, H / 2, s * (D / 2 + 0.03)), 'iron', node=N, bevel=0.02)
        for y in (0.62, 1.05, 1.48):
            rivet(f'rv_vb_{x}_{s}_{y}', (x, y, s * (D / 2 + 0.07)), 'z' if s > 0 else '-z', N, r=0.05)
for s in (-1, 1):
    box(f'vband_side_{s}', (0.07, H, 0.32), (s * (W / 2 + 0.03), H / 2, 0), 'iron', node=N, bevel=0.02)
    # poignée latérale : platine + anneau rabattu
    box(f'handle_plate_{s}', (0.05, 0.3, 0.42), (s * (W / 2 + 0.085), 1.45, 0), 'iron_dark', node=N, bevel=0.015)
    v, f = prim_ring_profile(lambda a: 0.2, 0.14, 16, 0.05)
    make_part(f'handle_ring_{s}', (v, f), 'iron', (s * (W / 2 + 0.1), 1.25, 0), rot=(0, math.pi / 2, 0), node=N,
              bevel=0.012, angle=50)
    rivet(f'handle_rv_{s}', (s * (W / 2 + 0.11), 1.45, 0), 'x' if s > 0 else '-x', N, r=0.06, paint='gold')

# coins dorés ciselés (bas et haut) + bossettes
for sx in (-1, 1):
    for sz in (-1, 1):
        cx, cz = sx * (W / 2 - 0.12), sz * (D / 2 - 0.12)
        box(f'corner_b_{sx}_{sz}', (0.42, 0.42, 0.42), (cx, 0.2, cz), 'gold_chisel', node=N, bevel=0.07, seg=2)
        box(f'corner_t_{sx}_{sz}', (0.42, 0.32, 0.42), (cx, H - 0.15, cz), 'gold_chisel', node=N, bevel=0.07, seg=2)
        rivet(f'corner_bs_{sx}_{sz}', (cx, 0.2, sz * (D / 2 + 0.1)), 'z' if sz > 0 else '-z', N, r=0.07,
              paint='gold', h=0.07)
        rivet(f'corner_bx_{sx}_{sz}', (sx * (W / 2 + 0.1), 0.2, cz), 'x' if sx > 0 else '-x', N, r=0.07,
              paint='gold', h=0.07)
        # pieds
        box(f'foot_{sx}_{sz}', (0.56, 0.13, 0.56), (sx * (W / 2 - 0.25), 0.065, sz * (D / 2 - 0.25)), 'iron_dark',
            node=N, bevel=0.035)

# serrure avant ouvragée
ZF = D / 2
box('lock_plate', (0.72, 0.95, 0.1), (0, 1.3, ZF + 0.06), 'gold_chisel', node=N, bevel=0.04, seg=3)
box('lock_inset', (0.5, 0.66, 0.04), (0, 1.3, ZF + 0.12), 'iron_dark', node=N, bevel=0.015)
cyl('keyhole_top', 0.075, 0.05, (0, 1.4, ZF + 0.135), 'ink', segs=10, axis='z', node=N, bevel=0.0)
box('keyhole_slot', (0.075, 0.22, 0.05), (0, 1.27, ZF + 0.135), 'ink', node=N, bevel=0.0)
v, f = prim_cyl(0.2, 0.1, 12, axis='z')
make_part('lock_crest', (v, f), 'gold_chisel', (0, 1.78, ZF + 0.06), node=N, bevel=0.025)
make_part('lock_jewel', prim_lathe([(0.0, -0.05), (0.09, -0.01), (0.07, 0.04), (0.0, 0.05)], 8), 'gem_green',
          (0, 1.8, ZF + 0.13), rot=(math.pi / 2, 0, 0), node=N, bevel=0.0, smooth=False, flat=True)
for x in (-0.27, 0.27):
    for y in (0.9, 1.7):
        rivet(f'lock_rv_{x}_{y}', (x, y, ZF + 0.115), 'z', N, r=0.04, paint='gold')
# platines d'axe derrière les engrenages
for (x, y, r) in ((-1.0, 1.05, 0.2), (1.0, 1.05, 0.2), (-1.05, 1.75, 0.12), (1.05, 1.75, 0.12)):
    cyl(f'axle_plate_{x}_{y}', r, 0.04, (x, y, ZF + 0.02), 'iron_dark', segs=12, axis='z', node=N, bevel=0.012)

# trésor au fond : pièces et émeraudes
coin_spots = [(-1.7, -0.9), (1.6, 0.9), (1.9, -0.7), (-1.5, 1.0), (-1.9, 0.6), (1.75, -0.95), (-1.65, -0.75)]
for i, (x, z) in enumerate(coin_spots):
    cyl(f'coin_in_{i}', 0.21, 0.06, (x, T + 0.1 + (0.05 if i > 4 else 0), z), 'gold', segs=14,
        rot=(jit(0.25), cm.RNG.random() * 3, jit(0.25)), node=N, bevel=0.015)
for i, (x, z) in enumerate([(1.95, 0.75), (-1.95, -1.05)]):
    make_part(f'emerald_in_{i}', prim_lathe([(0.0, -0.12), (0.13, 0.0), (0.09, 0.08), (0.0, 0.09)], 6),
              'gem_green', (x, T + 0.16, z), rot=(0.4, i, 0.2), node=N, flat=True)

# ============================================================ battants (lid_L, lid_R)
for side, nm in ((-1, 'lid_L'), (1, 'lid_R')):
    hw = W / 2
    cxw = side * hw / 2
    ytop = H + LH
    for k, z in enumerate((-D / 3, 0, D / 3)):
        box(f'{nm}_top_{k}', (hw, T, D / 3 - 0.014), (cxw + jit(0.005), ytop - T / 2 + jit(0.004), z), 'wood_oak',
            node=nm, plank=TOP_X, bevel=0.045)
    for s in (-1, 1):
        box(f'{nm}_fb_{s}', (hw, LH - T, T), (cxw, H + (LH - T) / 2, s * (D / 2 - T / 2)), 'wood_oak', node=nm,
            plank=ALONG_X, bevel=0.045)
    box(f'{nm}_outer', (T, LH - T, D - 2 * T), (side * (hw - T / 2), H + (LH - T) / 2, 0), 'wood_oak', node=nm,
        plank=ALONG_Z, bevel=0.045)
    box(f'{nm}_inner', (T, LH - T, D - 2 * T), (side * T / 2, H + (LH - T) / 2, 0), 'wood_oak', node=nm,
        plank=ALONG_Z, bevel=0.045)
    # doublure de velours capitonnée + liseré doré
    lw, ld = hw - 2 * T - 0.02, D - 2 * T - 0.02
    box(f'{nm}_lining', (lw, 0.07, ld), (cxw, ytop - T - 0.035, 0), 'velvet', node=nm, bevel=0.03)
    for i in range(3):
        for j in range(2):
            px = cxw + (i - 1) * lw / 3.2
            pz = (j - 0.5) * ld / 2.0
            rivet(f'{nm}_tuft_{i}_{j}', (px, ytop - T - 0.075, pz), 'y', nm, r=0.04, paint='gold', h=0.03)
    for s in (-1, 1):
        box(f'{nm}_trim_fb_{s}', (lw + 0.06, 0.04, 0.05), (cxw, ytop - T - 0.06, s * (ld / 2 + 0.01)), 'gold', node=nm,
            bevel=0.012)
        box(f'{nm}_trim_side_{s}', (0.05, 0.04, ld + 0.06), (cxw + s * (lw / 2 + 0.01), ytop - T - 0.06, 0), 'gold',
            node=nm, bevel=0.012)
    # ferrures du dessus + rivets
    for z in (-1.1, 1.1):
        box(f'{nm}_strap_{z}', (hw + 0.04, 0.07, 0.32), (cxw, ytop + 0.03, z), 'iron', node=nm, bevel=0.022)
        for k in range(4):
            x = side * (0.35 + k * 0.6)
            rivet(f'{nm}_strap_rv_{z}_{k}', (x, ytop + 0.07, z), 'y', nm, r=0.045)
    for s in (-1, 1):
        box(f'{nm}_band_{s}', (hw + 0.04, 0.2, 0.07), (cxw, H + 0.12, s * (D / 2 + 0.03)), 'iron', node=nm, bevel=0.02)
        for k in range(4):
            x = side * (0.3 + k * 0.6)
            rivet(f'{nm}_band_rv_{s}_{k}', (x, H + 0.12, s * (D / 2 + 0.07)), 'z' if s > 0 else '-z', nm)
    # liseré doré le long de la jointure
    box(f'{nm}_seam', (0.14, 0.08, D + 0.04), (side * 0.07, ytop + 0.03, 0), 'gold', node=nm, bevel=0.025)
    # gâches des loquets (restent sur le battant)
    for z in (-0.42, 0.42):
        box(f'{nm}_catch_{z}', (0.14, 0.06, 0.34), (side * 1.92, ytop + 0.03, z), 'iron_dark', node=nm, bevel=0.015)
    # coins dorés
    for sz in (-1, 1):
        box(f'{nm}_corner_{sz}', (0.42, 0.42, 0.42), (side * (hw - 0.12), ytop - 0.15, sz * (D / 2 - 0.12)),
            'gold_chisel', node=nm, bevel=0.07, seg=2)
        box(f'{nm}_corner_in_{sz}', (0.3, 0.3, 0.3), (side * 0.15, ytop - 0.11, sz * (D / 2 - 0.1)), 'gold_chisel',
            node=nm, bevel=0.05, seg=2)
    # charnières
    for z in (-1.1, 1.1):
        cyl(f'{nm}_hinge_{z}', 0.12, 0.5, (side * (hw + 0.03), H + 0.05, z), 'iron_dark', segs=10, axis='z',
            node=nm, bevel=0.02)
        box(f'{nm}_hinge_leaf_{z}', (0.05, 0.36, 0.4), (side * (hw + 0.04), H + 0.3, z), 'iron', node=nm, bevel=0.015)
        cyl(f'{nm}_hinge_cap_{z}', 0.07, 0.6, (side * (hw + 0.03), H + 0.05, z), 'gold', segs=8, axis='z', node=nm,
            bevel=0.015)

# ============================================================ sceau
Y = SEAL_Y
make_part('seal_disc', prim_cyl(0.82, 0.14, 20), 'gold_chisel', (0, Y, 0), node='seal_spin', bevel=0.035, seg=3)
make_part('seal_rim', prim_ring_profile(lambda a: 0.84, 0.74, 24, 0.06), 'gold', (0, Y + 0.06, 0),
          rot=(math.pi / 2, 0, 0), node='seal_spin', bevel=0.012, angle=50)
make_part('seal_ring', prim_cyl(0.58, 0.18, 20), 'iron_dark', (0, Y, 0), node='seal_spin', bevel=0.03)
make_part('seal_ring_top', prim_ring_profile(lambda a: 0.5, 0.36, 20, 0.04), 'gold', (0, Y + 0.1, 0),
          rot=(math.pi / 2, 0, 0), node='seal_spin', bevel=0.01, angle=50)
for i in range(4):
    a = i / 4 * math.tau + math.pi / 4
    box(f'seal_stud_{i}', (0.16, 0.2, 0.16), (math.cos(a) * 0.7, Y + 0.05, math.sin(a) * 0.7), 'gold',
        rot=(0, -a, 0), node='seal_spin', bevel=0.04, seg=2)
    rivet(f'seal_stud_top_{i}', (math.cos(a) * 0.7, Y + 0.16, math.sin(a) * 0.7), 'y', 'seal_spin', r=0.05,
          paint='gem', h=0.04)
# griffes de la gemme
for i in range(4):
    a = i / 4 * math.tau
    box(f'prong_{i}', (0.06, 0.2, 0.06), (math.cos(a) * 0.27, Y + 0.2, math.sin(a) * 0.27), 'gold',
        rot=(0, -a, math.copysign(0.0, 1)), node='seal_spin', bevel=0.015)
# gemme taillée (brillant à 8 pans)
GY = Y + 0.2
make_part('gem_cut', prim_lathe([(0.0, -0.24), (0.3, 0.0), (0.3, 0.035), (0.17, 0.15), (0.0, 0.15)], 8, phase=0.0),
          'gem', (0, GY, 0), node='gem', bevel=0.0, smooth=False, flat=True)

# runes gravées sur le disque (4 arcs de 3 glyphes)
GLYPHS = [
    [(-0.4, -0.5, -0.4, 0.5), (-0.4, 0.1, 0.4, 0.5), (-0.4, -0.2, 0.3, 0.15)],
    [(0.0, -0.5, 0.0, 0.5), (-0.4, 0.5, 0.0, 0.1), (0.4, 0.5, 0.0, 0.1)],
    [(-0.35, -0.5, -0.35, 0.5), (-0.35, 0.5, 0.35, 0.0), (0.35, 0.0, -0.35, -0.5)],
    [(-0.4, -0.5, 0.4, 0.5), (0.4, -0.5, -0.4, 0.5)],
    [(0.0, -0.5, 0.0, 0.5), (0.0, 0.3, 0.4, 0.0), (0.0, -0.1, 0.4, -0.4)],
    [(-0.3, 0.5, 0.3, 0.5), (0.0, 0.5, 0.0, -0.5), (-0.3, -0.5, 0.3, -0.5)],
]
gi = 0
for arc in range(4):
    for k in range(3):
        a = arc * math.pi / 2 + (k - 1) * 0.36
        cx, cz = math.cos(a) * 0.66, math.sin(a) * 0.66
        # repère du glyphe : x = tangente, y = radial
        tx, tz = -math.sin(a), math.cos(a)
        rx, rz = math.cos(a), math.sin(a)
        for si, (x0, y0, x1, y1) in enumerate(GLYPHS[gi % len(GLYPHS)]):
            sz = 0.15
            px0, pz0 = cx + (tx * x0 + rx * y0) * sz, cz + (tz * x0 + rz * y0) * sz
            px1, pz1 = cx + (tx * x1 + rx * y1) * sz, cz + (tz * x1 + rz * y1) * sz
            L = math.hypot(px1 - px0, pz1 - pz0)
            ang = math.atan2(pz1 - pz0, px1 - px0)
            box(f'rune_{gi}_{si}', (L + 0.022, 0.03, 0.026), ((px0 + px1) / 2, Y + 0.075, (pz0 + pz1) / 2),
                'seal_runes', rot=(0, -ang, 0), node='seal_runes', bevel=0.0)
        gi += 1

# loquets : la géométrie part du pivot vers l'extérieur sur 1,4
for sx, sn in ((-1, 'L'), (1, 'R')):
    for zz, zn in ((0.42, 'front'), (-0.42, 'back')):
        nm = f'latch_{sn}_{zn}'
        py = Y - 0.02
        box(f'{nm}_bar', (1.3, 0.1, 0.22), (sx * (0.6 + 0.65), py, zz), 'iron', node=nm, bevel=0.025)
        box(f'{nm}_tip', (0.2, 0.16, 0.3), (sx * (0.6 + 1.3), py, zz), 'iron_dark', node=nm, bevel=0.03)
        box(f'{nm}_tipcap', (0.12, 0.05, 0.22), (sx * (0.6 + 1.3), py + 0.1, zz), 'gold', node=nm, bevel=0.015)
        for k in range(2):
            rivet(f'{nm}_rv_{k}', (sx * (0.85 + k * 0.5), py + 0.05, zz), 'y', nm, r=0.04, paint='gold', h=0.03)


# ============================================================ engrenages
def gear_parts(nm, cx, cy, r, teeth, spokes):
    z = ZF + 0.1
    r_root, r_tip = r - 0.03, r + 0.09

    def outer(a):
        p = (a * teeth / math.tau) % 1.0
        if p < 0.12 or p > 0.88:
            k = 0.0
        elif p < 0.28:
            k = (p - 0.12) / 0.16
        elif p < 0.62:
            k = 1.0
        elif p < 0.78:
            k = 1.0 - (p - 0.62) / 0.16
        else:
            k = 0.0
        return r_root + (r_tip - r_root) * k

    r_in = r * 0.7 if spokes else 0.09
    v, f = prim_ring_profile(outer, r_in, teeth * 8, 0.12)
    make_part(f'{nm}_rim', (v, f), 'gold_chisel', (cx, cy, z), node=nm, bevel=0.016, seg=1, angle=35)
    if spokes:
        for i in range(spokes):
            a = i / spokes * math.tau + 0.3
            rm = (0.12 + r_in) / 2
            box(f'{nm}_spoke_{i}', (r_in - 0.08, 0.08, 0.09), (cx + math.cos(a) * rm, cy + math.sin(a) * rm, z),
                'gold', rot=(0, 0, a), node=nm, bevel=0.018)
    cyl(f'{nm}_hub', 0.14 if spokes else 0.09, 0.18, (cx, cy, z), 'iron_dark', segs=10, axis='z', node=nm, bevel=0.025)
    cyl(f'{nm}_cap', 0.07 if spokes else 0.045, 0.22, (cx, cy, z), 'gold', segs=8, axis='z', node=nm, bevel=0.018)


gear_parts('gear_L_big', -1.0, 1.05, 0.48, 10, 4)
gear_parts('gear_R_big', 1.0, 1.05, 0.48, 10, 4)
gear_parts('gear_L_small', -1.05, 1.75, 0.22, 6, 0)
gear_parts('gear_R_small', 1.05, 1.75, 0.22, 6, 0)

# ============================================================ parchemin roulé à l'intérieur
SR = (0.0, 0.67, 0.1)
RY = 0.12


def at_roll(dx, dy=0.0, dz=0.0):
    c, s = math.cos(RY), math.sin(RY)
    # rotation Y (Three) : x' = x cos + z sin ; z' = -x sin + z cos
    return (SR[0] + dx * c + dz * s, SR[1] + dy, SR[2] - dx * s + dz * c)


make_part('roll_paper', prim_cyl(0.32, 3.0, 14, axis='x'), 'paper', at_roll(0), rot=(0, RY, 0), node='scroll_roll',
          bevel=0.03)
for s in (-1, 1):
    make_part(f'roll_cap_{s}', prim_cyl(0.4, 0.16, 14, axis='x'), 'gold_chisel', at_roll(s * 1.56), rot=(0, RY, 0),
              node='scroll_roll', bevel=0.03)
    kv, kf = prim_lathe([(0.13, -0.1), (0.15, -0.02), (0.11, 0.05), (0.06, 0.1), (0.0, 0.11)], 10)
    make_part(f'roll_knob_{s}', (kv, kf), 'gold', at_roll(s * 1.72), rot=(0, RY, -s * math.pi / 2), node='scroll_roll',
              smooth=True)
make_part('roll_ribbon', prim_cyl(0.335, 0.22, 14, axis='x'), 'ribbon_red', at_roll(0), rot=(0, RY, 0),
          node='scroll_roll', bevel=0.02)
make_part('roll_wax', prim_lathe([(0.2, -0.04), (0.21, 0.0), (0.17, 0.04), (0.0, 0.045)], 12), 'wax',
          at_roll(0, 0, 0.35), rot=(math.pi / 2, RY, 0), node='scroll_roll', smooth=True)

# ============================================================ assemblage + export
layout = [
    ('chest_root', (0, 0, 0), None, 'empty'),
    ('body', (0, 0, 0), 'chest_root', 'mesh'),
    ('lid_L', (-2.5, 2.2, 0), 'chest_root', 'empty'),
    ('lid_R', (2.5, 2.2, 0), 'chest_root', 'empty'),
    ('seal', (0, SEAL_Y, 0), 'chest_root', 'empty'),
    ('seal_spin', (0, SEAL_Y, 0), 'seal', 'empty'),
    ('seal_runes', (0, SEAL_Y, 0), 'seal_spin', 'mesh'),
    ('gem', (0, SEAL_Y + 0.2, 0), 'seal_spin', 'mesh'),
    ('latch_L_front', (-0.6, SEAL_Y - 0.02, 0.42), 'seal', 'empty'),
    ('latch_L_back', (-0.6, SEAL_Y - 0.02, -0.42), 'seal', 'empty'),
    ('latch_R_front', (0.6, SEAL_Y - 0.02, 0.42), 'seal', 'empty'),
    ('latch_R_back', (0.6, SEAL_Y - 0.02, -0.42), 'seal', 'empty'),
    ('gear_L_big', (-1.0, 1.05, 1.8), 'chest_root', 'empty'),
    ('gear_R_big', (1.0, 1.05, 1.8), 'chest_root', 'empty'),
    ('gear_L_small', (-1.05, 1.75, 1.8), 'chest_root', 'empty'),
    ('gear_R_small', (1.05, 1.75, 1.8), 'chest_root', 'empty'),
    ('scroll_roll', SR, 'chest_root', 'mesh'),
    ('inner_light', (0, 1.4, 0), 'chest_root', 'marker'),
    ('keyhole', (0, 1.35, 1.82), 'chest_root', 'marker'),
]


def chest_lights():
    cm.point_light('_inner', (0, 1.6, 0.4), '#ffc46b', 30, 0.3)


res = cm.build_asset('chest', layout, 2048, os.path.join(cm.MODELS, 'chest.glb'), (0, 1.5, 0), 5.6,
                     samples=32, quality=84, extra_lights=chest_lights, uv_margin=0.003)

# aperçu ouvert : vérifie les pivots (battants, sceau, loquets)
b = res['built']
b['lid_L'].rotation_euler[1] = -2.05   # Three rotation.z = +open
b['lid_R'].rotation_euler[1] = 2.05
b['seal'].location.z += 0.9
b['seal_spin'].scale = (0.5, 0.5, 0.5)
for n in ('latch_L_front', 'latch_L_back', 'latch_R_front', 'latch_R_back'):
    b[n].scale[0] = 0.3
b['gear_L_big'].rotation_euler[1] = 0.6
cam = cm.camera_look('_camopen', (3.5, 9.5, 9.5), (0, 1.2, 0), 34)
cm.render_to(cam, os.path.join(cm.PREVIEWS, 'chest_open.png'), 1100, 760)

mn, mx = res['bbox']
cm.manifest_update('models', 'chest', status='done',
                   footprint=[round(mx[0] - mn[0], 2), round(mx[1] - mn[1], 2), round(mx[2] - mn[2], 2)],
                   tris=res['tris'], bytes=res['size'])
print('OK chest', res['tris'], res['size'])
