"""Objets de la table -> site/assets/models/<file>.glb

    blender -b --factory-startup --python build_props.py -- <id|all> [id ...]

Chaque objet est modélisé autour de l'origine (pivot = celui du manifeste), en blocs
biseautés, peint par le shader procédural et cuit dans un atlas (voir common.py).
Racine glTF : '<id>_root' (Empty) ; les nœuds exigés par le manifeste sont ses enfants.
"""
import os
import sys
import math
import subprocess
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
import bmesh
from mathutils import Vector, Matrix
import common as cm
import paint2d as p2
from common import box, cyl, make_part, prim_cyl, prim_box, prim_lathe, prim_grid, prim_ring_profile, prim_extrude, jit

PI = math.pi


def rivet(name, pos, node, r=0.04, h=0.04, paint='gold', axis='y', rot=None):
    prof = [(r, -h / 2), (r, 0.0), (r * 0.62, h * 0.42), (0.0, h / 2)]
    v, f = prim_lathe(prof, 6, close_top=False)
    rot = {'z': (PI / 2, 0, 0), '-z': (-PI / 2, 0, 0), 'x': (0, 0, -PI / 2), '-x': (0, 0, PI / 2), 'y': None,
           '-y': (PI, 0, 0)}[axis] if rot is None else rot
    return make_part(name, (v, f), paint, pos, rot, node, smooth=True)


def coin_geo(name, pos, node, rot=None, paint='gold', r=0.21, t=0.09, crown=True):
    """Couronne : pièce biseautée, listel relevé, couronne frappée sur les deux faces."""
    prof = [(0.0, -t / 2), (r * 0.8, -t / 2), (r * 0.86, -t / 2 - 0.006), (r, -t / 2 + 0.012), (r, t / 2 - 0.012),
            (r * 0.86, t / 2 + 0.006), (r * 0.8, t / 2), (0.0, t / 2)]
    v, f = cm.prim_lathe_closed(prof, 18)
    parts = [make_part(name, (v, f), paint, pos, rot, node, smooth=True)]
    if crown:
        poly = [(-0.11, -0.06), (0.11, -0.06), (0.12, 0.05), (0.06, 0.0), (0.0, 0.07), (-0.06, 0.0), (-0.12, 0.05)]
        R = cm.rot3(rot)
        for s in (-1, 1):
            cv, cf = prim_extrude(poly, 0.024, axis='y')
            off = R @ Vector((0, s * (t / 2 - 0.002), 0))
            p = (pos[0] + off.x, pos[1] + off.y, pos[2] + off.z)
            rr = (rot[0] + (PI if s < 0 else 0), rot[1], rot[2]) if rot else ((PI if s < 0 else 0), 0, 0)
            parts.append(make_part(name + f'_crown{s}', (cv, cf), 'gold', p, rr, node, bevel=0.0, flat=True))
    return parts


def candle_geo(name, pos, h, node, r=0.12):
    """Bougie de cire coulée : fût, coulures, cratère, mèche."""
    x, y, z = pos
    prof = [(r, 0.0), (r * 1.02, h * 0.5), (r, h - 0.03), (r * 0.82, h), (r * 0.55, h - 0.025), (0.0, h - 0.03)]
    v, f = prim_lathe(prof, 10, close_top=False)
    make_part(name, (v, f), 'candle', pos, node=node, smooth=True)
    for i in range(3):
        a = i * 2.1 + 0.4
        L = 0.12 + cm.RNG.random() * 0.25
        box(f'{name}_drip{i}', (0.05, L, 0.07), (x + math.cos(a) * r * 0.93, y + h - L / 2 - 0.01,
                                                 z + math.sin(a) * r * 0.93),
            'candle', node=node, bevel=0.024, rot=(0, -a, 0))
    box(f'{name}_wick', (0.02, 0.08, 0.02), (x, y + h + 0.02, z), 'ink', node=node, bevel=0.0)


def glow_mesh(name, verts_faces, pos, node, paint):
    return make_part(name, verts_faces, paint, pos, node=node, smooth=True)


# =========================================================================== LANTERNE
def build_lantern():
    N = 'lantern_body'
    box('base', (0.95, 0.16, 0.95), (0, 0.08, 0), 'iron_dark', node=N, bevel=0.04)
    box('base2', (0.8, 0.1, 0.8), (0, 0.2, 0), 'iron', node=N, bevel=0.03)
    for sx in (-1, 1):
        for sz in (-1, 1):
            box(f'post_{sx}_{sz}', (0.1, 1.3, 0.1), (sx * 0.36, 0.9, sz * 0.36), 'iron_dark', node=N, bevel=0.02)
            rivet(f'foot_{sx}_{sz}', (sx * 0.4, 0.17, sz * 0.4), N, 0.05, 0.05, 'iron')
    box('top1', (0.9, 0.12, 0.9), (0, 1.6, 0), 'iron', node=N, bevel=0.035)
    make_part('roof', prim_lathe([(0.5, 0.0), (0.36, 0.22), (0.12, 0.4), (0.0, 0.42)], 4, phase=PI / 4), 'iron_dark',
              (0, 1.66, 0), node=N, bevel=0.025, angle=30)
    cyl('chimney', 0.1, 0.16, (0, 2.1, 0), 'iron', segs=8, node=N, bevel=0.02)
    # verre ambré sur trois côtés (le quatrième est la porte)
    for (x, z, ry) in ((-0.36, 0, PI / 2), (0.36, 0, PI / 2), (0, -0.36, 0)):
        box(f'glass_{x}_{z}', (0.64, 1.2, 0.03), (x, 0.88, z), 'glass_amber', rot=(0, ry, 0), node=N, bevel=0.0)
        box(f'bar_{x}_{z}', (0.05, 1.2, 0.05), (x * 1.04, 0.88, z * 1.04), 'iron_dark', rot=(0, ry, 0), node=N,
            bevel=0.0)
    # bougie intérieure
    candle_geo('candle', (0, 0.25, 0), 0.5, N, 0.11)
    # porte : charnière verticale côté -x, à l'avant (+z)
    D = 'door'
    hx, hz = -0.36, 0.38
    box('door_frame_t', (0.68, 0.08, 0.06), (0, 1.46, hz), 'iron', node=D, bevel=0.02)
    box('door_frame_b', (0.68, 0.08, 0.06), (0, 0.3, hz), 'iron', node=D, bevel=0.02)
    box('door_frame_l', (0.08, 1.2, 0.06), (-0.3, 0.88, hz), 'iron', node=D, bevel=0.02)
    box('door_frame_r', (0.08, 1.2, 0.06), (0.3, 0.88, hz), 'iron', node=D, bevel=0.02)
    box('door_glass', (0.56, 1.1, 0.02), (0, 0.88, hz), 'glass_amber', node=D, bevel=0.0)
    box('door_bar', (0.04, 1.1, 0.04), (0, 0.88, hz + 0.02), 'iron_dark', node=D, bevel=0.0)
    box('door_latch', (0.06, 0.14, 0.08), (0.3, 0.88, hz + 0.05), 'gold', node=D, bevel=0.015)
    for y in (0.5, 1.26):
        cyl(f'hinge_{y}', 0.04, 0.16, (hx, y, hz), 'iron_dark', segs=6, node=D, bevel=0.0)
    # anse
    v, f = prim_ring_profile(lambda a: 0.3, 0.24, 16, 0.05)
    make_part('handle_ring', (v, f), 'iron', (0, 2.2, 0), node='handle', bevel=0.012, angle=50)
    layout = [('lantern_root', (0, 0, 0), None, 'empty'),
              ('lantern_body', (0, 0, 0), 'lantern_root', 'mesh'),
              ('door', (hx, 0.88, hz), 'lantern_root', 'empty'),
              ('handle', (0, 2.2, 0), 'lantern_root', 'mesh'),
              ('flame', (0, 0.86, 0), 'lantern_root', 'marker')]
    return dict(layout=layout, atlas=1024, center=(0, 1.1, 0), size=2.4,
                lights=lambda: cm.point_light('_fl', (0, 0.9, 0), '#ffc46b', 25, 0.05))


# =========================================================================== LIVRE
def build_book():
    L, Wd = 2.2, 1.6
    cv = 0.08
    hx = -L / 2 + 0.06
    # plat arrière + dos
    box('back', (L, cv, Wd), (0, cv / 2, 0), 'leather_red', node='cover_back', bevel=0.035)
    make_part('spine', prim_cyl(0.27, Wd, 12, axis='z'), 'leather_red', (-L / 2 + 0.04, 0.27, 0),
              node='cover_back', bevel=0.02, scale=(0.55, 1, 1))
    for z in (-0.5, 0.0, 0.5):
        make_part(f'spine_band_{z}', prim_cyl(0.29, 0.06, 12, axis='z'), 'gold', (-L / 2 + 0.03, 0.27, z),
                  node='cover_back', bevel=0.01, scale=(0.6, 1, 1))
    # pages (bloc crème)
    box('pages', (L - 0.16, 0.38, Wd - 0.1), (0.03, cv + 0.19, 0), 'paper', node='pages', bevel=0.03,
        plank=((0, 1, 0), (1, 0, 0)))
    # plat avant (charnière côté -x, le long de z)
    F = 'cover_front'
    yF = cv + 0.38 + cv / 2
    box('front', (L, cv, Wd), (0, yF, 0), 'leather_red', node=F, bevel=0.035)
    for sx in (-1, 1):
        for sz in (-1, 1):
            if sx < 0:
                continue
            make_part(f'corner_{sz}', prim_extrude([(0, 0), (0.34, 0), (0, 0.34)], cv + 0.03, axis='y'),
                      'gold_chisel', (L / 2 - 0.03, yF, sz * (Wd / 2 - 0.03)),
                      rot=(0, PI if sz < 0 else PI / 2, 0), node=F, bevel=0.015)
    # emblème : losange doré + gemme
    make_part('emblem', prim_extrude([(0.0, -0.42), (0.36, 0.0), (0.0, 0.42), (-0.36, 0.0)], 0.04, axis='y'),
              'gold_chisel', (0.15, yF + cv / 2 + 0.01, 0), node=F, bevel=0.015)
    make_part('emblem_gem', prim_lathe([(0.0, -0.02), (0.12, 0.0), (0.08, 0.06), (0.0, 0.07)], 6), 'gem',
              (0.15, yF + cv / 2 + 0.03, 0), node=F, flat=True)
    for k in range(2):
        box(f'band_{k}', (0.05, 0.02, Wd - 0.2), (-0.55 + k * 1.4, yF + cv / 2 + 0.005, 0), 'gold', node=F, bevel=0.0)
    box('clasp', (0.22, 0.12, 0.3), (L / 2 + 0.04, cv + 0.25, 0), 'gold', node=F, bevel=0.025)
    # page seule (tourne avec la couverture)
    box('page_flip_sheet', (L - 0.2, 0.012, Wd - 0.14), (0.04, cv + 0.383, 0), 'paper', node='page_flip', bevel=0.0)
    # signet
    box('ribbon_tail', (0.1, 0.012, 0.6), (0.4, 0.02, Wd / 2 + 0.22), 'ribbon_red', rot=(0, 0.25, 0), node='ribbon',
        bevel=0.0)
    box('ribbon_top', (0.1, 0.4, 0.012), (0.35, 0.35, Wd / 2 - 0.04), 'ribbon_red', node='ribbon', bevel=0.0)
    layout = [('book_root', (0, 0, 0), None, 'empty'),
              ('cover_back', (0, 0, 0), 'book_root', 'mesh'),
              ('pages', (0, 0, 0), 'book_root', 'mesh'),
              ('cover_front', (hx, yF, 0), 'book_root', 'empty'),
              ('page_flip', (hx, yF, 0), 'book_root', 'empty'),
              ('ribbon', (0.35, 0.3, Wd / 2), 'book_root', 'mesh')]
    return dict(layout=layout, atlas=1024, center=(0, 0.3, 0), size=2.3)


# =========================================================================== BOUGEOIR
def build_candles():
    H = 'holder'
    make_part('foot', prim_lathe([(0.55, 0.0), (0.55, 0.06), (0.42, 0.14), (0.2, 0.2), (0.12, 0.3)], 12,
                                 close_top=False), 'gold', (0, 0, 0), node=H, bevel=0.015, smooth=True)
    make_part('stem', prim_lathe([(0.09, 0.0), (0.12, 0.15), (0.08, 0.35), (0.15, 0.48), (0.07, 0.6), (0.08, 1.0)],
                                 10), 'gold', (0, 0.28, 0), node=H, smooth=True)
    # bras courbes en blocs
    for s in (-1, 1):
        box(f'arm_h_{s}', (0.62, 0.09, 0.09), (s * 0.34, 1.12, 0), 'gold', node=H, bevel=0.025)
        box(f'arm_v_{s}', (0.09, 0.3, 0.09), (s * 0.66, 1.24, 0), 'gold', node=H, bevel=0.025)
        make_part(f'cup_{s}', prim_lathe([(0.05, 0.0), (0.2, 0.06), (0.22, 0.12), (0.15, 0.13)], 10,
                                         close_top=False), 'gold', (s * 0.66, 1.36, 0), node=H, smooth=True)
        rivet(f'arm_gem_{s}', (s * 0.34, 1.17, 0.0), H, 0.05, 0.05, 'gem_red')
    make_part('cup_c', prim_lathe([(0.05, 0.0), (0.22, 0.06), (0.24, 0.12), (0.16, 0.13)], 10, close_top=False),
              'gold', (0, 1.28, 0), node=H, smooth=True)
    # gouttes de cire sur le pied
    for i in range(3):
        cyl(f'wax_drop_{i}', 0.08 + i * 0.02, 0.03, (0.3 * math.cos(i * 2.4), 0.13, 0.3 * math.sin(i * 2.4)), 'candle',
            segs=8, node=H, bevel=0.012)
    hs = (0.62, 0.92, 0.5)
    xs = (-0.66, 0.0, 0.66)
    ys = (1.42, 1.34, 1.42)
    for i in range(3):
        candle_geo(f'candle_{i}_w', (xs[i], ys[i], 0), hs[i], f'candle_{i}', 0.12)
    layout = [('candles_root', (0, 0, 0), None, 'empty'),
              ('holder', (0, 0, 0), 'candles_root', 'mesh')]
    for i in range(3):
        layout.append((f'candle_{i}', (xs[i], ys[i], 0), 'candles_root', 'mesh'))
    for i in range(3):
        layout.append((f'flame_{i}', (xs[i], ys[i] + hs[i] + 0.12, 0), 'candles_root', 'marker'))
    return dict(layout=layout, atlas=1024, center=(0, 1.2, 0), size=2.5)


# =========================================================================== CHOPE
def build_mug():
    N = 'mug_body'
    R, Hh = 0.5, 1.45
    n = 12
    for i in range(n):
        a = i / n * 2 * PI
        w = 2 * R * math.tan(PI / n) + 0.01
        box(f'stave_{i}', (w, Hh + jit(0.03), 0.11), (math.cos(a) * R, Hh / 2, math.sin(a) * R), 'wood_oak',
            rot=(0, -a + PI / 2, 0), node=N, bevel=0.03, plank=((1, 0, 0), (0, 1, 0)))
    cyl('bottom', R - 0.02, 0.12, (0, 0.08, 0), 'wood_oak', segs=12, node=N, bevel=0.02)
    cyl('inside', R - 0.06, 0.05, (0, Hh - 0.2, 0), 'wood_dark', segs=12, node=N, bevel=0.0)
    for y in (0.22, Hh - 0.28):
        make_part(f'hoop_{y}', prim_ring_profile(lambda a: R + 0.1, R + 0.02, 24, 0.12), 'iron', (0, y, 0),
                  rot=(PI / 2, 0, 0), node=N, bevel=0.015, angle=50)
        for k in range(4):
            a = k * PI / 2 + 0.4
            rivet(f'hoop_rv_{y}_{k}', (math.cos(a) * (R + 0.1), y, math.sin(a) * (R + 0.1)), N, 0.03, 0.03, 'iron_dark',
                  rot=(0, -a, -PI / 2))
    # anse en D, côté +x
    box('handle_top', (0.45, 0.14, 0.16), (R + 0.25, 1.1, 0), 'wood_oak', node=N, bevel=0.04)
    box('handle_bot', (0.45, 0.14, 0.16), (R + 0.25, 0.4, 0), 'wood_oak', node=N, bevel=0.04)
    box('handle_side', (0.15, 0.84, 0.16), (R + 0.42, 0.75, 0), 'wood_oak', node=N, bevel=0.04)
    for y in (0.4, 1.1):
        box(f'handle_band_{y}', (0.08, 0.18, 0.2), (R + 0.12, y, 0), 'iron', node=N, bevel=0.015)

    # mousse : dôme irrégulier qui déborde
    def foam_profile():
        return [(0.0, -0.06), (R + 0.03, -0.06), (R + 0.09, 0.03), (R + 0.04, 0.14), (R * 0.75, 0.3),
                (R * 0.42, 0.42), (0.0, 0.46)]
    v, f = cm.prim_lathe_closed(foam_profile(), 18)
    rr = np.random.default_rng(3)
    v2 = []
    for (x, y, z) in v:
        a = math.atan2(z, x)
        bump = 0.05 * math.sin(a * 5 + 1) + 0.03 * math.sin(a * 9) + rr.normal() * 0.012
        k = 1 + bump * (0.6 + y)
        v2.append((x * k, y + bump * 0.3 * max(0.0, y), z * k))
    make_part('foam_dome', (v2, f), 'foam', (0, Hh - 0.02, 0), node='foam', smooth=True)
    for i in range(6):
        a = i * 1.1 + 0.3
        make_part(f'foam_bubble_{i}', cm.prim_icosphere_like(0.06 + rr.random() * 0.05, 5, 10), 'foam',
                  (math.cos(a) * 0.3, Hh + 0.26 + rr.random() * 0.06, math.sin(a) * 0.3), node='foam', smooth=True)
    for i, a in enumerate((0.5, 2.6, 4.2)):
        L = 0.25 + rr.random() * 0.25
        make_part(f'foam_drip_{i}', cm.prim_icosphere_like(0.08, 4, 8), 'foam',
                  (math.cos(a) * (R + 0.06), Hh - L / 2 + 0.04, math.sin(a) * (R + 0.06)), (0, -a + PI / 2, 0),
                  'foam', smooth=True, scale=(1.0, L / 0.16, 0.6))
    layout = [('mug_root', (0, 0, 0), None, 'empty'),
              ('mug_body', (0, 0, 0), 'mug_root', 'mesh'),
              ('foam', (0, Hh - 0.08, 0), 'mug_root', 'mesh')]
    return dict(layout=layout, atlas=1024, center=(0, 1.0, 0), size=2.0)


# =========================================================================== FIOLES
def build_potions():
    N = 'rack'
    box('rack_base', (2.4, 0.14, 0.8), (0, 0.07, 0), 'wood_walnut', node=N, bevel=0.04)
    for s in (-1, 1):
        box(f'rack_side_{s}', (0.14, 0.9, 0.7), (s * 1.12, 0.55, 0), 'wood_walnut', node=N, bevel=0.04)
        rivet(f'rack_rv_{s}', (s * 1.2, 0.8, 0), N, 0.05, 0.04, 'gold', axis='x' if s > 0 else '-x')
    for s in (-1, 1):
        box(f'rack_rail_{s}', (2.2, 0.1, 0.07), (0, 0.85, s * 0.37), 'wood_walnut', node=N, bevel=0.025)
    box('rack_trim', (2.22, 0.04, 0.04), (0, 0.92, 0.37), 'gold', node=N, bevel=0.01)
    specs = [
        ('red', -0.72, [(0.0, 0.0), (0.2, 0.0), (0.33, 0.18), (0.34, 0.4), (0.22, 0.6), (0.1, 0.72), (0.1, 0.95)],
         0.55, 'liquid_red'),
        ('blue', 0.0, [(0.0, 0.0), (0.24, 0.0), (0.26, 0.05), (0.26, 0.85), (0.14, 1.0), (0.09, 1.08), (0.09, 1.28)],
         0.75, 'liquid_blue'),
        ('violet', 0.72, [(0.0, 0.0), (0.36, 0.0), (0.38, 0.05), (0.14, 0.62), (0.1, 0.72), (0.1, 0.92)], 0.42,
         'liquid_violet'),
    ]
    layout = [('potions_root', (0, 0, 0), None, 'empty'), ('rack', (0, 0, 0), 'potions_root', 'mesh')]
    for name, x, prof, lvl, liq in specs:
        node = f'potion_{name}'
        y0 = 0.14
        make_part(f'{node}_glass', prim_lathe(prof, 10, close_top=False), 'glass', (x, y0, 0), node=node, smooth=True)
        top = prof[-1][1]
        cyl(f'{node}_cork', prof[-1][0] + 0.01, 0.18, (x, y0 + top + 0.04, 0), 'wood_oak', segs=8, node=node, bevel=0.02)
        cyl(f'{node}_wax', prof[-1][0] + 0.04, 0.08, (x, y0 + top - 0.04, 0), 'wax', segs=8, node=node, bevel=0.02)
        # étiquette de parchemin
        maxr = max(p[0] for p in prof)
        box(f'{node}_label', (0.3, 0.2, 0.02), (x, y0 + 0.32, maxr * 0.92 + 0.01), 'paper', node=node, bevel=0.0)
        # liquide : même profil, rétréci, coupé au niveau
        lp = [(max(0.0, r - 0.035), min(y, lvl)) for (r, y) in prof if y <= lvl + 1e-3]
        # niveau : interpoler le rayon au niveau du liquide
        for (r0, y0_), (r1, y1_) in zip(prof, prof[1:]):
            if y0_ <= lvl <= y1_ and y1_ > y0_:
                rl = r0 + (r1 - r0) * (lvl - y0_) / (y1_ - y0_)
                lp.append((max(0.0, rl - 0.035), lvl))
                break
        lp = sorted(set(lp), key=lambda p: (p[1], -p[0]))
        lp = [(0.0, 0.02)] + [(r, max(y, 0.02)) for r, y in lp if r > 0] + [(0.0, lvl)]
        make_part(f'liquid_{name}_m', cm.prim_lathe_closed(lp, 10), liq, (x, y0, 0), node=f'liquid_{name}',
                  smooth=True)
        layout.append((node, (x, y0, 0), 'potions_root', 'empty'))
        layout.append((f'liquid_{name}', (x, y0, 0), node, 'mesh'))
    return dict(layout=layout, atlas=1024, center=(0, 0.7, 0), size=2.5)


# =========================================================================== COURONNE (pièce)
def build_coin():
    coin_geo('coin_m', (0, 0, 0), 'coin', rot=(0, 0, 0))
    layout = [('coins_root', (0, 0, 0), None, 'empty'), ('coin', (0, 0, 0), 'coins_root', 'mesh')]
    return dict(layout=layout, atlas=512, center=(0, 0, 0), size=0.5, ground_off=True)


# =========================================================================== DÉS
PIPS = {1: [(0, 0)], 2: [(-1, -1), (1, 1)], 3: [(-1, -1), (0, 0), (1, 1)], 4: [(-1, -1), (1, -1), (-1, 1), (1, 1)],
        5: [(-1, -1), (1, -1), (0, 0), (-1, 1), (1, 1)], 6: [(-1, -1), (-1, 0), (-1, 1), (1, -1), (1, 0), (1, 1)]}
FACES = {1: ((0, 1, 0), (1, 0, 0), (0, 0, 1)), 6: ((0, -1, 0), (1, 0, 0), (0, 0, 1)),
         2: ((0, 0, 1), (1, 0, 0), (0, 1, 0)), 5: ((0, 0, -1), (1, 0, 0), (0, 1, 0)),
         3: ((1, 0, 0), (0, 0, 1), (0, 1, 0)), 4: ((-1, 0, 0), (0, 0, 1), (0, 1, 0))}


def die(node, c):
    s = 0.5
    box(f'{node}_cube', (s, s, s), c, 'bone', node=node, bevel=0.08, seg=2)
    for val, (n, u, v) in FACES.items():
        for (a, b) in PIPS[val]:
            off = 0.11
            p = [c[i] + n[i] * (s / 2 + 0.001) + u[i] * a * off + v[i] * b * off for i in range(3)]
            if n[1] != 0:
                rot = None if n[1] > 0 else (PI, 0, 0)
            elif n[2] != 0:
                rot = (PI / 2 * n[2], 0, 0)
            else:
                rot = (0, 0, -PI / 2 * n[0])
            r = 0.055 if val == 1 else 0.042
            col = 'wax' if val == 1 else 'ink'
            make_part(f'{node}_pip_{val}_{a}_{b}', prim_cyl(r, 0.012, 8), col, tuple(p), rot, node, bevel=0.0,
                      smooth=False, flat=True)


def build_dice():
    base = (5.1, 0.0, 3.0)
    lay = {'die_a': (4.8, 2.8), 'die_b': (5.4, 3.4), 'cup': (6.2, 2.0)}
    ca = (lay['die_a'][0] - base[0], 0.25, lay['die_a'][1] - base[2])
    cb = (lay['die_b'][0] - base[0], 0.25, lay['die_b'][1] - base[2])
    die('die_a', ca)
    die('die_b', cb)
    # gobelet de cuir couché, ouverture vers -x
    cx, cz = lay['cup'][0] - base[0], lay['cup'][1] - base[2]
    R0, R1, L = 0.42, 0.34, 1.0
    prof = [(0.0, 0.0), (R1, 0.0), (R1 + 0.01, 0.05), (R0, L - 0.06), (R0 + 0.05, L - 0.04), (R0 + 0.05, L),
            (R0 - 0.04, L), (R1 - 0.05, 0.08), (0.0, 0.08)]
    cy = R0 + 0.04
    rot = (0, 0, PI / 2)   # axe Y -> -X : l'ouverture regarde vers -x
    make_part('cup_shell', prim_lathe(prof, 14, close_top=False), 'leather', (cx + L / 2, cy, cz), rot, 'cup',
              smooth=True, recalc=False)
    for t in (0.25, 0.7):
        rr = R1 + (R0 - R1) * t
        make_part(f'cup_band_{t}', prim_ring_profile(lambda a, rr=rr: rr + 0.035, rr - 0.01, 20, 0.06), 'gold',
                  (cx + L / 2 - t * L, cy, cz), (0, PI / 2, 0), 'cup', bevel=0.01, angle=50)
    layout = [('dice_root', (0, 0, 0), None, 'empty'),
              ('die_a', ca, 'dice_root', 'mesh'),
              ('die_b', cb, 'dice_root', 'mesh'),
              ('cup', (cx - L / 2, cy, cz), 'dice_root', 'mesh')]
    return dict(layout=layout, atlas=512, center=(0.3, 0.3, -0.3), size=2.2)


# =========================================================================== FIGURINES
def map_local(u, v):
    return ((u - 0.5) * 6.0, (0.5 - v) * 4.4)


def build_pawns():
    lay = {'pawn_knight': map_local(0.25, 0.42), 'pawn_tower': map_local(0.52, 0.50),
           'pawn_banner_red': map_local(0.78, 0.55), 'pawn_banner_blue': map_local(0.70, 0.62)}

    def base(node, x, z, paint):
        make_part(f'{node}_base', prim_lathe([(0.24, 0.0), (0.24, 0.06), (0.19, 0.1), (0.13, 0.13)], 10,
                                             close_top=True), paint, (x, 0, z), node=node, bevel=0.0, smooth=True)
    x, z = lay['pawn_knight']
    base('pawn_knight', x, z, 'gold')
    box('kn_body', (0.22, 0.3, 0.2), (x, 0.28, z), 'cloth_red', node='pawn_knight', bevel=0.04)
    box('kn_neck', (0.16, 0.3, 0.18), (x + 0.04, 0.5, z), 'cloth_red', rot=(0, 0, -0.35), node='pawn_knight', bevel=0.04)
    box('kn_head', (0.3, 0.14, 0.17), (x + 0.12, 0.66, z), 'cloth_red', rot=(0, 0, -0.25), node='pawn_knight',
        bevel=0.04)
    box('kn_mane', (0.06, 0.32, 0.08), (x - 0.06, 0.55, z), 'gold', rot=(0, 0, -0.35), node='pawn_knight', bevel=0.02)
    box('kn_ear', (0.06, 0.08, 0.06), (x + 0.02, 0.76, z), 'cloth_red', node='pawn_knight', bevel=0.02)
    x, z = lay['pawn_tower']
    base('pawn_tower', x, z, 'gold')
    box('tw_body', (0.28, 0.46, 0.28), (x, 0.36, z), 'stone', node='pawn_tower', bevel=0.04)
    box('tw_top', (0.36, 0.1, 0.36), (x, 0.64, z), 'stone', node='pawn_tower', bevel=0.03)
    for sx in (-1, 1):
        for sz in (-1, 1):
            box(f'tw_crn_{sx}_{sz}', (0.1, 0.1, 0.1), (x + sx * 0.13, 0.74, z + sz * 0.13), 'stone', node='pawn_tower',
                bevel=0.02)
    box('tw_door', (0.08, 0.12, 0.02), (x, 0.22, z + 0.145), 'ink', node='pawn_tower', bevel=0.0)
    box('tw_flag_pole', (0.025, 0.3, 0.025), (x, 0.92, z), 'iron_dark', node='pawn_tower', bevel=0.0)
    box('tw_flag', (0.16, 0.1, 0.015), (x + 0.09, 1.0, z), 'cloth_red', node='pawn_tower', bevel=0.0)
    for node, cloth, metal in (('pawn_banner_red', 'cloth_red', 'gold'), ('pawn_banner_blue', 'cloth_blue', 'steel')):
        x, z = lay[node]
        base(node, x, z, metal)
        box(f'{node}_pole', (0.04, 0.72, 0.04), (x - 0.08, 0.45, z), 'wood_dark', node=node, bevel=0.0)
        box(f'{node}_finial', (0.07, 0.07, 0.07), (x - 0.08, 0.83, z), metal, node=node, bevel=0.015)
        make_part(f'{node}_cloth', prim_extrude([(0, 0), (0.3, 0), (0.3, -0.26), (0.15, -0.2), (0, -0.26)], 0.02),
                  cloth, (x - 0.06, 0.78, z), node=node, bevel=0.0)
        box(f'{node}_trim', (0.3, 0.03, 0.03), (x + 0.09, 0.785, z), metal, node=node, bevel=0.0)
    layout = [('pawns_root', (0, 0, 0), None, 'empty')]
    for k, (x, z) in lay.items():
        layout.append((k, (x, 0, z), 'pawns_root', 'mesh'))
    return dict(layout=layout, atlas=512, center=(0, 0.4, 0), size=4.0)


# =========================================================================== BOUSSOLE
def build_compass():
    N = 'compass_body'
    make_part('case', prim_lathe([(0.0, 0.0), (0.46, 0.0), (0.5, 0.05), (0.5, 0.17), (0.46, 0.2), (0.4, 0.2),
                                  (0.4, 0.13), (0.0, 0.13)], 20), 'gold', (0, 0, 0), node=N, smooth=True, recalc=False)
    make_part('ring', prim_ring_profile(lambda a: 0.48, 0.41, 24, 0.04), 'gold_chisel', (0, 0.21, 0),
              rot=(PI / 2, 0, 0), node=N, bevel=0.01, angle=50)
    cyl('dial', 0.4, 0.01, (0, 0.135, 0), 'paper', segs=20, node=N, bevel=0.0)
    # rose des vents : étoile à 8 branches
    star = []
    for i in range(16):
        a = i / 16 * 2 * PI - PI / 2
        r = 0.34 if i % 4 == 0 else (0.18 if i % 2 == 0 else 0.07)
        star.append((math.cos(a) * r, math.sin(a) * r))
    make_part('rose', prim_extrude(star, 0.008, axis='y'), 'ribbon_red', (0, 0.145, 0), node=N, bevel=0.0, flat=True)
    for i in range(4):
        a = i * PI / 2
        box(f'tick_{i}', (0.03, 0.01, 0.06), (math.cos(a) * 0.37, 0.146, math.sin(a) * 0.37), 'ink',
            rot=(0, -a, 0), node=N, bevel=0.0)
    make_part('bow', prim_ring_profile(lambda a: 0.12, 0.07, 12, 0.05), 'gold', (0, 0.11, -0.56), node=N,
              bevel=0.01, angle=50)
    cyl('glass_top', 0.41, 0.015, (0, 0.2, 0), 'glass', segs=20, node=N, bevel=0.0)
    # aiguille : pointe rouge vers -z
    make_part('needle_n', prim_extrude([(-0.045, 0.0), (0.0, -0.3), (0.045, 0.0)], 0.02, axis='y'), 'wax',
              (0, 0.16, 0), node='needle', bevel=0.0, flat=True)
    make_part('needle_s', prim_extrude([(-0.045, 0.0), (0.045, 0.0), (0.0, 0.24)], 0.02, axis='y'), 'steel',
              (0, 0.16, 0), node='needle', bevel=0.0, flat=True)
    cyl('needle_hub', 0.035, 0.04, (0, 0.17, 0), 'gold', segs=8, node='needle', bevel=0.0)
    layout = [('compass_root', (0, 0, 0), None, 'empty'), ('compass_body', (0, 0, 0), 'compass_root', 'mesh'),
              ('needle', (0, 0.16, 0), 'compass_root', 'mesh')]
    return dict(layout=layout, atlas=512, center=(0, 0.15, 0), size=1.2)


# =========================================================================== ÉCU
def blazon_atlas(S=1024):
    """4 blasons génériques (2x2), dans le contour d'écu ; fond hors écu = or."""
    img = np.zeros((S, S, 3), np.float32)
    h = S // 2
    yy, xx = np.mgrid[0:h, 0:h].astype(np.float32) / h
    n = p2.fft_noise(h, h, 2.2, seed=12)
    outline = shield_mask(xx, yy)

    def paint(field, motif_mask, motif_col, dark):
        col = np.ones((h, h, 3)) * p2.hex_rgb(field)
        col = p2.blend(col, p2.hex_rgb(dark), (1 - yy) * 0.0 + p2.smoothstep(0.2, 1.0, yy) * 0.35)
        col *= (0.9 + 0.2 * n)[..., None]
        col = p2.blend(col, p2.hex_rgb(motif_col), motif_mask)
        # liseré peint + lumière du haut
        col *= (1.12 - 0.25 * yy)[..., None]
        return col
    # 1 : gueules, chevron d'or, trois besants
    ch = np.abs((yy - 0.34) - np.abs(xx - 0.5) * 0.8) < 0.07
    bes = np.zeros_like(xx)
    for bx, by in ((0.25, 0.27), (0.75, 0.27), (0.5, 0.76)):
        bes = np.maximum(bes, p2.smoothstep(0.085, 0.075, np.sqrt((xx - bx) ** 2 + (yy - by) ** 2)))
    c1 = paint('#b8343e', np.maximum(ch * 1.0, bes), '#f2b636', '#5a1218')
    # 2 : azur, tour d'argent
    tw = ((np.abs(xx - 0.5) < 0.14) & (yy > 0.35) & (yy < 0.78)) | \
         ((np.abs(xx - 0.5) < 0.2) & (yy > 0.27) & (yy < 0.36) & ((((xx - 0.3) * 12.5).astype(int) % 2) == 0))
    tw &= ~((np.abs(xx - 0.5) < 0.05) & (yy > 0.64) & (yy < 0.78))
    c2 = paint('#3a56a8', tw * 1.0, '#eef3f8', '#16224e')
    # 3 : parti or et sinople, étoile
    star = np.zeros_like(xx)
    ang = np.arctan2(yy - 0.48, xx - 0.5)
    rad = np.sqrt((xx - 0.5) ** 2 + (yy - 0.48) ** 2)
    rlim = 0.11 + 0.08 * (0.5 + 0.5 * np.cos(ang * 5 + PI / 2))
    star = (rad < rlim) * 1.0
    c3 = np.where((xx < 0.5)[..., None], paint('#2f8f4e', 0 * xx, '#000000', '#0b3a1c'),
                  paint('#f2b636', 0 * xx, '#000000', '#b97a17'))
    c3 = p2.blend(c3, p2.hex_rgb('#fbf1d6'), star)
    # 4 : pourpre, clé d'or
    key = (np.abs(xx - 0.5) < 0.035) & (yy > 0.3) & (yy < 0.78)
    key |= (np.sqrt((xx - 0.5) ** 2 + (yy - 0.25) ** 2) < 0.1) & (np.sqrt((xx - 0.5) ** 2 + (yy - 0.25) ** 2) > 0.05)
    key |= (xx > 0.5) & (xx < 0.62) & (yy > 0.66) & (yy < 0.7)
    key |= (xx > 0.5) & (xx < 0.6) & (yy > 0.73) & (yy < 0.77)
    c4 = paint('#7c3aed', key * 1.0, '#ffd86b', '#3b1670')
    for i, c in enumerate((c1, c2, c3, c4)):
        c = p2.blend(c, p2.hex_rgb('#f2b636'), 1 - outline)
        # bord intérieur sombre (ombre du listel)
        c = p2.blend(c, p2.hex_rgb('#2a160b'), (outline - shield_mask(xx, yy, 0.035)).clip(0, 1) * 0.6)
        r, q = divmod(i, 2)
        img[r * h:(r + 1) * h, q * h:(q + 1) * h] = c
    return img


def shield_mask(x, y, inset=0.0):
    """Contour d'écu (haut droit, pointe en bas), x, y dans [0,1], y vers le bas."""
    m = (x > 0.06 + inset) & (x < 0.94 - inset) & (y > 0.05 + inset)
    bottom = 0.58 + 0.38 * np.sqrt(np.clip(1 - ((x - 0.5) / (0.44 - inset)) ** 2, 0, 1)) - inset
    return (m & (y < bottom)).astype(np.float32)


def shield_outline(n=24):
    pts = [(-0.44, 0.45), (0.44, 0.45)]
    for i in range(n + 1):
        t = i / n
        x = 0.44 - 0.88 * t
        y = -(0.08 + 0.38 * math.sqrt(max(0.0, 1 - (x / 0.44) ** 2)))
        pts.append((x, y))
    return pts


def build_shield():
    S = 'shield_stand'
    box('stand_base', (1.5, 0.16, 0.6), (0, 0.08, 0), 'wood_walnut', node=S, bevel=0.05)
    for s in (-1, 1):
        box(f'stand_prong_{s}', (0.12, 0.55, 0.14), (s * 0.48, 0.4, -0.12), 'wood_walnut', rot=(0.25, 0, 0), node=S,
            bevel=0.03)
        box(f'stand_hook_{s}', (0.14, 0.08, 0.2), (s * 0.48, 0.24, 0.12), 'iron', node=S, bevel=0.02)
    box('stand_back', (0.16, 1.4, 0.12), (0, 0.85, -0.22), 'wood_walnut', rot=(0.18, 0, 0), node=S, bevel=0.035)
    # écu : pivot vertical au centre, face vers +z
    cy = 1.25
    sc = 1.9
    outline = [(x * sc, y * sc) for (x, y) in shield_outline()]
    make_part('shield_body', prim_extrude(outline, 0.14), 'wood_dark', (0, cy, 0), node='shield', bevel=0.03)
    # listel d'or : segments biseautés le long du contour, plus épais que l'écu pour encadrer les faces
    ring = outline + [outline[0]]
    for i, ((x0, y0), (x1, y1)) in enumerate(zip(ring, ring[1:])):
        L = math.hypot(x1 - x0, y1 - y0)
        if L < 1e-4:
            continue
        ang = math.atan2(y1 - y0, x1 - x0)
        box(f'shield_rim_{i}', (L + 0.1, 0.12, 0.22), ((x0 + x1) / 2, cy + (y0 + y1) / 2, 0), 'gold_chisel',
            rot=(0, 0, ang), node='shield', bevel=0.03)
    layout = [('shield_root', (0, 0, 0), None, 'empty'), ('shield_stand', (0, 0, 0), 'shield_root', 'mesh'),
              ('shield', (0, cy, 0), 'shield_root', 'empty')]

    def extra(built):
        # faces peintes : UV dans la case haut-gauche de l'atlas 2x2 ; le code décale l'offset (0,5 ; 0,5)
        img = p2.to_blender_image('blazons', blazon_atlas())
        p2.save_webp(img, os.path.join(cm.PREVIEWS, '_blazons.webp'), 85)
        verts, faces, uvs = [], [], []
        for side, zoff in ((1, 0.072), (-1, -0.072)):
            base = len(verts)
            for (x, y) in outline:
                verts.append(cm.V(x * 0.97, cy + y * 0.97, zoff))
                u = (x / sc + 0.5) * 0.5
                v = 0.75 + y / sc * 0.5
                uu = u if side > 0 else 0.5 - u
                uvs.append((uu, v))
            idx = list(range(base, base + len(outline)))
            faces.append(tuple(reversed(idx)) if side > 0 else tuple(idx))
        me = bpy.data.meshes.new('shield_faces')
        me.from_pydata(verts, [], faces)
        uvl = me.uv_layers.new()
        for p in me.polygons:
            for li in p.loop_indices:
                uvl.data[li].uv = uvs[me.loops[li].vertex_index]
        ob = bpy.data.objects.new('shield_faces', me)
        bpy.context.scene.collection.objects.link(ob)
        m = bpy.data.materials.new('shield_faces')
        m.use_nodes = True
        bs = m.node_tree.nodes['Principled BSDF']
        tx = m.node_tree.nodes.new('ShaderNodeTexImage')
        tx.image = img
        m.node_tree.links.new(tx.outputs['Color'], bs.inputs['Base Color'])
        bs.inputs['Roughness'].default_value = 0.6
        me.materials.append(m)
        cm.place_under(ob, built['shield'], (0, cy, 0))
    return dict(layout=layout, atlas=512, center=(0, 1.2, 0), size=2.6, extra=extra)


# =========================================================================== PARCHEMINS
def build_scrolls():
    specs = [('scroll_1', (-0.1, 0.2, 0.25), 1.9, 0.2, 0.05), ('scroll_2', (0.15, 0.2, -0.22), 1.6, 0.19, -0.1),
             ('scroll_3', (0.0, 0.53, 0.02), 1.75, 0.17, 0.12)]
    layout = [('scrolls_root', (0, 0, 0), None, 'empty')]
    for node, c, L, r, ry in specs:
        make_part(f'{node}_roll', prim_cyl(r, L, 12, axis='x'), 'paper', c, (0, ry, 0), node=node, bevel=0.025)
        for s in (-1, 1):
            # spirale peinte en relief : anneau intérieur plus sombre
            cs, sn = math.cos(ry), math.sin(ry)
            ex = s * (L / 2 + 0.005)
            p = (c[0] + ex * cs, c[1], c[2] - ex * sn)
            make_part(f'{node}_end_{s}', prim_ring_profile(lambda a: r * 0.55, r * 0.15, 12, 0.02), 'leather', p, (0, ry + PI / 2, 0), node=node, bevel=0.0)
        layout.append((node, c, 'scrolls_root', 'mesh'))
    # ruban rouge qui lie la botte + sceau
    make_part('ribbon_band', prim_ring_profile(lambda a: 0.48, 0.42, 20, 0.12), 'ribbon_red', (0.02, 0.34, 0.0),
              rot=(0, PI / 2, 0), node='ribbon', bevel=0.0, scale=(1, 0.85, 1))
    make_part('ribbon_seal', prim_lathe([(0.12, -0.03), (0.13, 0.0), (0.1, 0.03), (0.0, 0.035)], 10), 'wax',
              (0.02, 0.4, 0.43), rot=(PI / 2, 0, 0), node='ribbon', smooth=True)
    for i, a in enumerate((-0.3, 0.25)):
        box(f'ribbon_tail_{i}', (0.08, 0.35, 0.02), (0.02 + a * 0.4, 0.2, 0.47), 'ribbon_red', rot=(0, 0, a),
            node='ribbon', bevel=0.0)
    layout.append(('ribbon', (0.02, 0.34, 0), 'scrolls_root', 'mesh'))
    return dict(layout=layout, atlas=512, center=(0, 0.3, 0), size=2.3)


# =========================================================================== SABLIER (centré à l'origine)
def build_hourglass():
    F = 'frame'
    for s in (-1, 1):
        cyl(f'plate_{s}', 0.45, 0.14, (0, s * 0.83, 0), 'wood_oak', segs=8, node=F, bevel=0.04)
        cyl(f'plate_trim_{s}', 0.47, 0.04, (0, s * 0.75, 0), 'gold', segs=8, node=F, bevel=0.01)
    for i in range(3):
        a = i / 3 * 2 * PI + 0.3
        make_part(f'post_{i}', prim_lathe([(0.05, -0.76), (0.07, -0.6), (0.045, -0.3), (0.07, 0.0), (0.045, 0.3),
                                           (0.07, 0.6), (0.05, 0.76)], 6), 'wood_dark',
                  (math.cos(a) * 0.36, 0, math.sin(a) * 0.36), node=F, smooth=True)
    prof = [(0.05, -0.74), (0.26, -0.66), (0.3, -0.45), (0.2, -0.2), (0.045, -0.04), (0.045, 0.04), (0.2, 0.2),
            (0.3, 0.45), (0.26, 0.66), (0.05, 0.74)]
    make_part('glass_m', prim_lathe(prof, 12, close_top=True), 'glass', (0, 0, 0), node='glass', smooth=True)
    # sable du haut : cône inversé, pivot au col
    make_part('sand_top_m', cm.prim_lathe_closed([(0.0, 0.04), (0.08, 0.08), (0.2, 0.22), (0.24, 0.38), (0.0, 0.4)],
                                                 10), 'sand', (0, 0, 0), node='sand_top', smooth=True)
    make_part('sand_bot_m', cm.prim_lathe_closed([(0.0, -0.72), (0.24, -0.66), (0.26, -0.5), (0.12, -0.42),
                                                  (0.0, -0.38)], 10), 'sand', (0, 0, 0), node='sand_bottom',
              smooth=True)
    cyl('stream', 0.012, 0.42, (0, -0.2, 0), 'sand', segs=6, node='sand_stream', bevel=0.0)
    layout = [('hourglass_root', (0, 0, 0), None, 'empty'), ('frame', (0, 0, 0), 'hourglass_root', 'mesh'),
              ('glass', (0, 0, 0), 'hourglass_root', 'mesh'),
              ('sand_top', (0, 0.04, 0), 'hourglass_root', 'mesh'),
              ('sand_bottom', (0, -0.72, 0), 'hourglass_root', 'mesh'),
              ('sand_stream', (0, -0.2, 0), 'hourglass_root', 'mesh')]
    return dict(layout=layout, atlas=512, center=(0, 0, 0), size=1.9, ground_y=-0.9)


# =========================================================================== CHAMPIGNONS
def build_mushrooms():
    make_part('pot_m', prim_lathe([(0.0, 0.0), (0.38, 0.0), (0.5, 0.3), (0.52, 0.5), (0.6, 0.52), (0.6, 0.62),
                                   (0.52, 0.62)], 12, close_top=False), 'clay', (0, 0, 0), node='pot', smooth=True,
              recalc=False)
    cyl('soil', 0.5, 0.06, (0, 0.55, 0), 'leather', segs=12, node='pot', bevel=0.0)
    for i in range(5):
        a = i * 1.3
        box(f'moss_{i}', (0.18, 0.06, 0.14), (math.cos(a) * 0.38, 0.6, math.sin(a) * 0.38), 'book_green',
            rot=(0, a, 0), node='pot', bevel=0.025)
    specs = [('mushroom_0', (-0.12, 0.58, 0.05), 0.75, 0.42, 'cap_cyan'),
             ('mushroom_1', (0.22, 0.58, -0.12), 0.55, 0.32, 'cap_violet'),
             ('mushroom_2', (0.08, 0.58, 0.28), 0.32, 0.2, 'cap_cyan')]
    layout = [('mushrooms_root', (0, 0, 0), None, 'empty'), ('pot', (0, 0, 0), 'mushrooms_root', 'mesh')]
    for node, (x, y, z), h, r, cap in specs:
        make_part(f'{node}_stem', prim_lathe([(r * 0.32, 0.0), (r * 0.26, h * 0.5), (r * 0.22, h)], 8,
                                             close_top=False), 'bone', (x, y, z), node=node, smooth=True)
        make_part(f'{node}_cap', cm.prim_lathe_closed([(0.0, 0.0), (r * 0.25, 0.0), (r, 0.03), (r * 1.02, 0.1),
                                                       (r * 0.8, 0.22), (r * 0.4, 0.3), (0.0, 0.32)], 10), cap,
                  (x, y + h - 0.04, z), node=node, smooth=True, scale=(1, r / 0.42 * 0.9 + 0.1, 1))
        for k in range(4 if r > 0.3 else 2):
            a = k * 1.7 + r * 5
            rad = r * (0.35 + 0.3 * (k % 2))
            hy = 0.3 - (rad / r) ** 2 * 0.22
            make_part(f'{node}_spot_{k}', prim_cyl(r * 0.13, 0.03, 8), 'foam',
                      (x + math.cos(a) * rad, y + h - 0.04 + hy * (r / 0.42 * 0.9 + 0.1), z + math.sin(a) * rad),
                      (math.sin(a) * rad / r * 0.6, 0, -math.cos(a) * rad / r * 0.6), node, bevel=0.0, smooth=False)
        layout.append((node, (x, y, z), 'mushrooms_root', 'mesh'))
    layout.append(('glow', (0, 1.4, 0), 'mushrooms_root', 'marker'))
    return dict(layout=layout, atlas=512, center=(0, 0.75, 0), size=1.7,
                lights=lambda: cm.point_light('_m', (0, 1.6, 0.4), '#4fe3d0', 15, 0.1))


# =========================================================================== BOURSE
def build_purse():
    prof = [(0.0, 0.0), (0.3, 0.02), (0.5, 0.18), (0.52, 0.38), (0.4, 0.58), (0.18, 0.7), (0.15, 0.76), (0.24, 0.86),
            (0.3, 0.96), (0.22, 0.98), (0.12, 0.84), (0.0, 0.82)]
    v, f = cm.prim_lathe_closed(prof, 12)
    rr = np.random.default_rng(5)
    v = [(x * (1 + 0.06 * math.sin(math.atan2(z, x) * 4 + 1) * (1 if y < 0.75 else 2)), y, z * (1 + 0.04 * rr.normal()))
         for (x, y, z) in v]
    make_part('bag', (v, f), 'leather', (0, 0, 0), node='purse_body', smooth=True)
    spill = [((0.62, 0.045, 0.3), (0, 0.4, 0)), ((1.02, 0.045, 0.02), (0, 1.3, 0)),
             ((0.8, 0.12, 0.17), (0.22, 0.7, 0.12)), ((0.66, 0.045, -0.4), (0, 0.9, 0))]
    for i, (pos, rot) in enumerate(spill):
        coin_geo(f'spill_{i}', pos, 'purse_body', rot=rot)
    make_part('tie', prim_ring_profile(lambda a: 0.2, 0.15, 16, 0.07), 'ribbon_red', (0, 0.74, 0), rot=(PI / 2, 0, 0),
              node='purse_tie', bevel=0.0)
    for i, a in enumerate((-0.3, 0.35)):
        box(f'tie_end_{i}', (0.04, 0.35, 0.04), (0.2 + i * 0.07, 0.6, 0.12), 'ribbon_red', rot=(0, 0, a),
            node='purse_tie', bevel=0.0)
        make_part(f'tassel_{i}', prim_lathe([(0.0, 0.0), (0.06, 0.03), (0.03, 0.12)], 6), 'gold',
                  (0.2 + i * 0.07 + math.sin(a) * 0.17, 0.4, 0.12), node='purse_tie', smooth=True)
    layout = [('purse_root', (0, 0, 0), None, 'empty'), ('purse_body', (0, 0, 0), 'purse_root', 'mesh'),
              ('purse_tie', (0, 0.74, 0), 'purse_root', 'mesh')]
    return dict(layout=layout, atlas=512, center=(0.1, 0.45, 0), size=1.4)


# =========================================================================== DAGUE
def blade(node, x0, L, w, t, paint='steel'):
    poly = [(x0, -w / 2), (x0 + L * 0.82, -w / 2), (x0 + L, 0.0), (x0 + L * 0.82, w / 2), (x0, w / 2)]
    make_part(f'{node}_blade', prim_extrude(poly, t, axis='y'), paint, (0, 0, 0), node=node, bevel=t * 0.45, seg=1,
              angle=20)
    box(f'{node}_fuller', (L * 0.6, t * 0.2 + 0.004, w * 0.18), (x0 + L * 0.35, 0, 0), 'iron_dark', node=node,
        bevel=0.0)


def build_dagger():
    y = 0.1
    N = 'dagger'
    blade(N, 0.08, 1.3, 0.24, 0.06)
    for p in cm.PARTS[-2:]:
        p.location.z += y
    box('guard', (0.12, 0.12, 0.6), (0, y, 0), 'gold_chisel', node=N, bevel=0.03)
    for s in (-1, 1):
        rivet(f'guard_end_{s}', (0, y, s * 0.32), N, 0.06, 0.06, 'gold', axis='z' if s > 0 else '-z')
    cyl('grip', 0.06, 0.5, (-0.3, y, 0), 'leather', segs=8, axis='x', node=N, bevel=0.015)
    for k in range(4):
        cyl(f'grip_wrap_{k}', 0.068, 0.03, (-0.14 - k * 0.11, y, 0), 'gold', segs=8, axis='x', node=N, bevel=0.0)
    make_part('pommel', prim_lathe([(0.0, -0.1), (0.1, -0.05), (0.1, 0.05), (0.0, 0.1)], 8), 'gold', (-0.6, y, 0),
              rot=(0, 0, PI / 2), node=N, smooth=True)
    make_part('pommel_gem', prim_lathe([(0.0, -0.03), (0.07, 0.0), (0.05, 0.04), (0.0, 0.05)], 6), 'gem_red',
              (-0.6, y + 0.08, 0), node=N, flat=True)
    layout = [('dagger_root', (0, 0, 0), None, 'empty'), ('dagger', (0, 0, 0), 'dagger_root', 'mesh'),
              ('tip', (1.38, y, 0), 'dagger_root', 'marker')]
    return dict(layout=layout, atlas=512, center=(0.3, 0.1, 0), size=2.2)


# =========================================================================== CLÉ
def build_key():
    N = 'key'
    y = 0.07
    make_part('bow', prim_ring_profile(lambda a: 0.22 + 0.03 * math.cos(a * 4), 0.12, 24, 0.1), 'gold', (0, y, 0),
              rot=(PI / 2, 0, 0), node=N, bevel=0.02, angle=50)
    rivet('bow_gem', (0, y + 0.05, 0.0), N, 0.05, 0.05, 'gem')
    cyl('shaft', 0.045, 0.95, (0.7, y, 0), 'gold', segs=8, axis='x', node=N, bevel=0.012)
    cyl('collar', 0.07, 0.08, (0.26, y, 0), 'gold_chisel', segs=8, axis='x', node=N, bevel=0.015)
    cyl('collar2', 0.06, 0.06, (0.5, y, 0), 'gold_chisel', segs=8, axis='x', node=N, bevel=0.012)
    box('bit_1', (0.08, 0.05, 0.22), (1.08, y, 0.12), 'gold', node=N, bevel=0.01)
    box('bit_2', (0.06, 0.05, 0.14), (0.98, y, 0.09), 'gold', node=N, bevel=0.01)
    box('bit_3', (0.24, 0.05, 0.06), (1.06, y, 0.2), 'gold', node=N, bevel=0.01)
    layout = [('key_root', (0, 0, 0), None, 'empty'), ('key', (0, 0, 0), 'key_root', 'mesh'),
              ('bit', (1.12, y, 0.2), 'key_root', 'marker')]
    return dict(layout=layout, atlas=512, center=(0.5, 0.05, 0), size=1.5)


# =========================================================================== LETTRE
def build_letter():
    N = 'letter_body'
    box('sheet', (1.8, 0.035, 1.2), (0, 0.018, 0), 'paper', node=N, bevel=0.01)
    make_part('flap', prim_extrude([(-0.9, 0.6), (0.9, 0.6), (0.0, -0.05)], 0.02, axis='y'), 'paper',
              (0, 0.046, 0), node=N, bevel=0.006, flat=True)
    for s in (-1, 1):
        make_part(f'side_{s}', prim_extrude([(s * 0.9, 0.6), (s * 0.9, -0.6), (s * 0.15, 0.02)], 0.015, axis='y'),
                  'paper', (0, 0.04, 0), node=N, bevel=0.0, flat=True)
    box('string', (1.82, 0.02, 0.05), (0, 0.06, 0.0), 'ribbon_red', node=N, bevel=0.0)
    make_part('wax_disc', prim_lathe([(0.0, 0.0), (0.2, 0.0), (0.24, 0.025), (0.21, 0.05), (0.15, 0.055),
                                      (0.0, 0.06)], 12), 'wax', (0, 0.05, 0.02), node='wax_seal', smooth=True)
    for i in range(5):
        a = i * 2 * PI / 5
        box(f'wax_blob_{i}', (0.08, 0.03, 0.06), (math.cos(a) * 0.22, 0.06, 0.02 + math.sin(a) * 0.22), 'wax',
            rot=(0, -a, 0), node='wax_seal', bevel=0.012)
    make_part('wax_stamp', prim_extrude([(-0.08, -0.05), (0.08, -0.05), (0.09, 0.04), (0.045, 0.0), (0.0, 0.06),
                                         (-0.045, 0.0), (-0.09, 0.04)], 0.012, axis='y'), 'wax', (0, 0.112, 0.02),
              node='wax_seal', bevel=0.0, flat=True)
    layout = [('letter_root', (0, 0, 0), None, 'empty'), ('letter_body', (0, 0, 0), 'letter_root', 'mesh'),
              ('wax_seal', (0, 0.05, 0.02), 'letter_root', 'mesh')]
    return dict(layout=layout, atlas=512, center=(0, 0.05, 0), size=1.9)


# =========================================================================== ÉPÉE
def build_sword():
    N = 'sword'
    y = 0.14
    blade(N, 0.12, 2.3, 0.3, 0.07)
    for p in cm.PARTS[-2:]:
        p.location.z += y
    box('guard', (0.16, 0.14, 0.8), (0, y, 0), 'gold_chisel', node=N, bevel=0.035)
    for s in (-1, 1):
        box(f'guard_tip_{s}', (0.2, 0.16, 0.12), (0.05, y, s * 0.42), 'gold', rot=(0, -s * 0.5, 0), node=N, bevel=0.035)
    rivet('guard_gem', (0, y + 0.07, 0), N, 0.06, 0.05, 'gem')
    cyl('grip', 0.07, 0.6, (-0.38, y, 0), 'leather', segs=8, axis='x', node=N, bevel=0.02)
    for k in range(5):
        cyl(f'grip_wrap_{k}', 0.076, 0.03, (-0.14 - k * 0.11, y, 0), 'iron', segs=8, axis='x', node=N, bevel=0.0)
    make_part('pommel', prim_lathe([(0.0, -0.13), (0.13, -0.06), (0.13, 0.06), (0.0, 0.13)], 8), 'gold_chisel',
              (-0.78, y, 0), rot=(0, 0, PI / 2), node=N, smooth=True)
    layout = [('sword_root', (0, 0, 0), None, 'empty'), ('sword', (0, 0, 0), 'sword_root', 'mesh')]
    return dict(layout=layout, atlas=512, center=(0.7, 0.1, 0), size=3.4)


# =========================================================================== CHAT (bonus)
def build_cat():
    B = 'cat_body'
    box('torso', (1.3, 0.62, 0.8), (0.0, 0.33, 0), 'fur', node=B, bevel=0.12, seg=2)
    box('haunch', (0.7, 0.7, 0.85), (-0.5, 0.36, -0.05), 'fur', node=B, bevel=0.14, seg=2)
    box('chest', (0.55, 0.5, 0.7), (0.5, 0.28, 0.12), 'fur_white', node=B, bevel=0.12, seg=2)
    for i, (x, z) in enumerate(((0.62, 0.42), (0.35, 0.48), (-0.55, 0.45))):
        box(f'paw_{i}', (0.32, 0.16, 0.2), (x, 0.08, z), 'fur_white', node=B, bevel=0.06)
    # tête (pivot au cou), posée sur les pattes, yeux fermés
    H = 'cat_head'
    hx, hy, hz = 0.72, 0.42, 0.18
    box('head', (0.56, 0.48, 0.56), (hx + 0.12, hy + 0.04, hz + 0.05), 'fur', node=H, bevel=0.12, seg=2)
    box('muzzle', (0.2, 0.16, 0.28), (hx + 0.42, hy - 0.06, hz + 0.05), 'fur_white', node=H, bevel=0.06)
    box('nose', (0.05, 0.05, 0.08), (hx + 0.52, hy, hz + 0.05), 'wax', node=H, bevel=0.015)
    for s in (-1, 1):
        box(f'eye_{s}', (0.03, 0.025, 0.12), (hx + 0.405, hy + 0.1, hz + 0.05 + s * 0.13), 'ink', node=H, bevel=0.0)
    for nm, s in (('ear_L', -1), ('ear_R', 1)):
        make_part(f'{nm}_m', prim_lathe([(0.12, 0.0), (0.0, 0.2)], 4, phase=PI / 4), 'fur',
                  (hx + 0.12, hy + 0.28, hz + 0.05 + s * 0.17), node=nm, bevel=0.0, flat=True)
        make_part(f'{nm}_in', prim_lathe([(0.07, 0.0), (0.0, 0.13)], 4, phase=PI / 4), 'wax',
                  (hx + 0.17, hy + 0.29, hz + 0.05 + s * 0.17), node=nm, bevel=0.0, flat=True)
    # queue enroulée autour du corps (segments), pivot à la base
    T = 'cat_tail'
    tx, ty, tz = -0.85, 0.2, 0.0
    pts = [(-0.85, 0.2, 0.0), (-0.85, 0.14, 0.35), (-0.55, 0.1, 0.55), (-0.1, 0.09, 0.6), (0.3, 0.09, 0.62)]
    for i in range(len(pts) - 1):
        a, b = Vector(pts[i]), Vector(pts[i + 1])
        c = (a + b) / 2
        d = b - a
        ry = -math.atan2(d.z, d.x)
        box(f'tail_{i}', (d.length + 0.12, 0.17, 0.17), tuple(c), 'fur' if i < 3 else 'fur_white', rot=(0, ry, 0),
            node=T, bevel=0.06)
    layout = [('cat_root', (0, 0, 0), None, 'empty'), ('cat_body', (0, 0, 0), 'cat_root', 'mesh'),
              ('cat_head', (hx, hy, hz), 'cat_root', 'mesh'), ('cat_tail', (tx, ty, tz), 'cat_root', 'mesh')]
    layout += [('ear_L', (hx + 0.12, hy + 0.28, hz - 0.12), 'cat_head', 'mesh'),
               ('ear_R', (hx + 0.12, hy + 0.28, hz + 0.22), 'cat_head', 'mesh')]
    return dict(layout=layout, atlas=1024, center=(0, 0.4, 0.1), size=2.0)


# =========================================================================== CARTE
def map_texture(W=2048, H=1536, seed=8):
    """Carte peinte : parchemin, mer, côte en blocs, relief, forêts, lieux aux hotspots du manifeste."""
    rng = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    U, Vv = xx / W, 1 - yy / H
    n1 = p2.fft_noise(H, W, 3.0, seed=seed)
    n2 = p2.fft_noise(H, W, 1.6, seed=seed + 1)
    col = p2.ramp(0.55 + (n1 - 0.5) * 0.35 + (n2 - 0.5) * 0.15, p2.np.array(['#c9a46a', '#e3c58d', '#f1dfb4'])
                  .tolist())
    hs = cm.manifest_load()['models']
    hsd = [m for m in hs if m['id'] == 'map'][0]['hotspots_uv']
    P = {k: v for k, v in hsd.items() if not k.startswith('_')}

    def near(k, r):
        u, v = P[k]
        return np.sqrt(((U - u) * W / H) ** 2 + (Vv - v) ** 2) < r

    # terres : hauteur = bruit + bosse centrale ; la mer au sud-est
    land_h = (n1 - 0.5) * 0.5 + 0.55 - np.clip((0.35 - Vv) * 1.4, 0, 1) - np.clip((U - 0.85) * 1.5, 0, 1) * 0.6
    land_h += near('arene', 0.08) * 0.6
    for k in ('cite_imperiale', 'terres_libres', 'marches', 'profondeurs', 'brumes'):
        land_h += near(k, 0.14) * 0.5
    blk = 24   # côte « en blocs »
    lh_b = land_h[::blk, ::blk]
    land = np.repeat(np.repeat(lh_b > 0.32, blk, 0), blk, 1)[:H, :W]
    land &= (U > 0.035) & (U < 0.965) & (Vv > 0.05) & (Vv < 0.95)
    sea = ~land
    sea_col = p2.ramp(0.5 + (n2 - 0.5) * 0.6, ['#6f9a96', '#8fb5aa', '#a9c6b4'])
    col = np.where(sea[..., None], p2.blend(col, sea_col, 0.75), col)
    # trait de côte encré + hachures d'eau parallèles
    lf = land.astype(np.float32)
    edge = (p2.blur(lf, 1.2) - lf)
    coast = np.abs(edge) > 0.08
    halo = p2.blur(lf, 10) * sea
    col = p2.blend(col, p2.hex_rgb('#5a7a76'), np.clip(halo * 1.6, 0, 1) * 0.35)
    ripple = (np.sin(p2.blur(lf, 14) * 60) > 0.85) & sea & (p2.blur(lf, 14) > 0.08)
    col = p2.blend(col, p2.hex_rgb('#4a6a66'), ripple * 0.45)
    col = p2.blend(col, p2.hex_rgb('#3b2412'), coast * 0.95)
    # petites vagues dans la mer
    for _ in range(40):
        cx, cy = rng.random() * W, rng.random() * H
        if not sea[int(cy), int(cx)]:
            continue
        d = np.sqrt((xx[int(cy) - 14:int(cy) + 14, int(cx) - 24:int(cx) + 24] - cx) ** 2 +
                    ((yy[int(cy) - 14:int(cy) + 14, int(cx) - 24:int(cx) + 24] - cy) * 1.6) ** 2)
        if d.size == 0:
            continue
        arc = (np.abs(d - 16) < 2.2) & (yy[int(cy) - 14:int(cy) + 14, int(cx) - 24:int(cx) + 24] < cy)
        sl = col[int(cy) - 14:int(cy) + 14, int(cx) - 24:int(cx) + 24]
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b5a56'), arc * 0.6)

    def stamp(cx, cy, fn, size):
        x0, x1 = max(0, int(cx - size)), min(W, int(cx + size))
        y0, y1 = max(0, int(cy - size)), min(H, int(cy + size))
        lx = (xx[y0:y1, x0:x1] - cx) / size
        ly = (yy[y0:y1, x0:x1] - cy) / size
        sl = col[y0:y1, x0:x1]
        fn(sl, lx, ly)

    def mountain(sl, lx, ly):
        body = (ly > -0.9 + np.abs(lx) * 1.6) & (ly < 0.6)
        lit = body & (lx < 0.05)
        snow = body & (ly < -0.45 + np.abs(lx) * 1.2)
        sl[:] = p2.blend(sl, p2.hex_rgb('#8a6a4a'), body * 0.85)
        sl[:] = p2.blend(sl, p2.hex_rgb('#b89a72'), lit * 0.8)
        sl[:] = p2.blend(sl, p2.hex_rgb('#fbf1d6'), snow * 0.9)
        out = body ^ ((ly > -0.82 + np.abs(lx) * 1.6) & (ly < 0.55))
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), out * 0.9)

    def tree(sl, lx, ly):
        r = np.sqrt(lx ** 2 + (ly + 0.2) ** 2)
        crown = r < 0.55
        sl[:] = p2.blend(sl, p2.hex_rgb('#4a7a3a'), crown * 0.85)
        sl[:] = p2.blend(sl, p2.hex_rgb('#6f9e4c'), (crown & (lx + ly < -0.4)) * 0.8)
        sl[:] = p2.blend(sl, p2.hex_rgb('#2a3a1a'), ((r > 0.5) & (r < 0.6)) * 0.8)
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), ((np.abs(lx) < 0.08) & (ly > 0.3) & (ly < 0.8)) * 0.9)

    def house(sl, lx, ly):
        wall = (np.abs(lx) < 0.45) & (ly > -0.05) & (ly < 0.55)
        roof = (ly > -0.6 + np.abs(lx) * 1.1) & (ly <= -0.05) & (np.abs(lx) < 0.6)
        sl[:] = p2.blend(sl, p2.hex_rgb('#f1dfb4'), wall * 0.95)
        sl[:] = p2.blend(sl, p2.hex_rgb('#a3271f'), roof * 0.9)
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), ((np.abs(lx) < 0.1) & (ly > 0.25) & (ly < 0.55)) * 0.9)

    # forêts
    for _ in range(70):
        u = rng.random() * 0.9 + 0.05
        v = rng.random() * 0.75 + 0.12
        if not land[int((1 - v) * H) - 1, int(u * W)]:
            continue
        if any(np.hypot((u - pu) * W / H, v - pv) < 0.1 for pu, pv in P.values()):
            continue
        if v > 0.7 and 0.25 < u < 0.7:
            continue
        for k in range(3):
            stamp(u * W + rng.normal() * 30, (1 - v) * H + rng.normal() * 20, tree, 22 + rng.random() * 8)
    # montagnes des Profondeurs (bande haute)
    pu, pv = P['profondeurs']
    for _ in range(16):
        u = pu + rng.normal() * 0.11
        v = pv + rng.normal() * 0.05
        stamp(u * W, (1 - v) * H, mountain, 44 + rng.random() * 30)
    # grotte : bouche sombre
    stamp(pu * W, (1 - pv) * H + 30, lambda sl, lx, ly: sl.__setitem__(slice(None), p2.blend(
        sl, p2.hex_rgb('#1f1208'), ((lx ** 2 + (ly - 0.2) ** 2 < 0.25) & (ly > -0.2)) * 0.95)), 30)
    # Terres libres : champs en damier + maisons
    tu, tv = P['terres_libres']
    for _ in range(14):
        cx, cy = (tu + rng.normal() * 0.06) * W, (1 - tv + rng.normal() * 0.05) * H
        w_, h_ = 40 + rng.random() * 40, 24 + rng.random() * 26
        m = (np.abs(xx - cx) < w_) & (np.abs(yy - cy) < h_) & land
        col = p2.blend(col, p2.hex_rgb(rng.choice(['#c8c070', '#a8b860', '#d8b860'])), m * 0.45)
    for _ in range(6):
        stamp((tu + rng.normal() * 0.04) * W, (1 - tv + rng.normal() * 0.04) * H, house, 18)
    # Cité impériale : enceinte ronde, tours, toits rouges, donjon
    cu, cv = P['cite_imperiale']
    cx, cy = cu * W, (1 - cv) * H

    def city(sl, lx, ly):
        r = np.sqrt(lx ** 2 + ly ** 2)
        sl[:] = p2.blend(sl, p2.hex_rgb('#d8c49a'), (r < 0.8) * 0.9)
        sl[:] = p2.blend(sl, p2.hex_rgb('#6b5c4e'), ((r > 0.78) & (r < 0.9)) * 0.95)
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), ((r > 0.9) & (r < 0.95)) * 0.9)
        for k in range(8):
            a = k * PI / 4
            tr = np.sqrt((lx - math.cos(a) * 0.84) ** 2 + (ly - math.sin(a) * 0.84) ** 2)
            sl[:] = p2.blend(sl, p2.hex_rgb('#8f7d6a'), (tr < 0.12) * 0.95)
            sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), ((tr > 0.11) & (tr < 0.14)) * 0.9)
        for k in range(14):
            a = k * 2.4
            rr_ = 0.25 + (k % 4) * 0.12
            hx_, hy_ = math.cos(a) * rr_, math.sin(a) * rr_
            m = (np.abs(lx - hx_) < 0.07) & (np.abs(ly - hy_) < 0.05)
            sl[:] = p2.blend(sl, p2.hex_rgb('#a3271f'), m * 0.9)
        keep = (np.abs(lx) < 0.16) & (np.abs(ly) < 0.16)
        sl[:] = p2.blend(sl, p2.hex_rgb('#f2b636'), keep * 0.95)
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), (keep ^ ((np.abs(lx) < 0.13) & (np.abs(ly) < 0.13))) * 0.9)
    stamp(cx, cy, city, 120)
    # Marches : forts + frontière en pointillé rouge
    mu, mv = P['marches']

    def fort(sl, lx, ly):
        b = (np.abs(lx) < 0.5) & (ly > -0.3) & (ly < 0.6)
        t = (np.abs(lx) < 0.6) & (ly > -0.45) & (ly < -0.3) & ((((lx + 0.6) * 5).astype(int) % 2) == 0)
        sl[:] = p2.blend(sl, p2.hex_rgb('#8f7d6a'), (b | t) * 0.95)
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), ((np.abs(lx) < 0.12) & (ly > 0.25) & (ly < 0.6)) * 0.9)
        sl[:] = p2.blend(sl, p2.hex_rgb('#a3271f'), ((lx > 0.0) & (lx < 0.35) & (ly > -0.9) & (ly < -0.65)) * 0.9)
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), ((np.abs(lx) < 0.03) & (ly > -0.95) & (ly < -0.3)) * 0.9)
    for (du, dv) in ((0, 0), (0.05, -0.1), (-0.03, 0.12)):
        stamp((mu + du) * W, (1 - mv - dv) * H, fort, 34)
    bx = (0.69 + 0.025 * np.sin(Vv * 14)) * W
    dash = (np.abs(xx - bx) < 3.5) & ((yy // 18) % 2 == 0) & land
    col = p2.blend(col, p2.hex_rgb('#8e2a1d'), dash * 0.85)
    # Arène : ovale de pierre au bord de la mer
    au, av = P['arene']

    def arena(sl, lx, ly):
        r = np.sqrt(lx ** 2 + (ly * 1.5) ** 2)
        sl[:] = p2.blend(sl, p2.hex_rgb('#c9a46a'), (r < 0.6) * 0.95)
        sl[:] = p2.blend(sl, p2.hex_rgb('#e3c58d'), (r < 0.42) * 0.95)
        sl[:] = p2.blend(sl, p2.hex_rgb('#8f7d6a'), ((r > 0.6) & (r < 0.85)) * 0.95)
        arches = ((r > 0.64) & (r < 0.8) & (np.sin(np.arctan2(ly * 1.5, lx) * 14) > 0.4))
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), arches * 0.7)
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), ((r > 0.85) & (r < 0.9)) * 0.9)
    stamp(au * W, (1 - av) * H, arena, 80)
    # routes en pointillé encré depuis la Cité
    for k in ('terres_libres', 'marches', 'profondeurs', 'arene'):
        u2, v2 = P[k]
        x0, y0, x1, y1 = cx, cy, u2 * W, (1 - v2) * H
        L = int(np.hypot(x1 - x0, y1 - y0))
        for i in range(0, L, 22):
            t = i / L
            if t < 0.12 or t > 0.85:
                continue
            px = x0 + (x1 - x0) * t + math.sin(t * 9) * 20
            py = y0 + (y1 - y0) * t + math.cos(t * 7) * 14
            ys_, xs_ = slice(int(py) - 4, int(py) + 5), slice(int(px) - 4, int(px) + 5)
            d = np.sqrt((xx[ys_, xs_] - px) ** 2 + (yy[ys_, xs_] - py) ** 2)
            col[ys_, xs_] = p2.blend(col[ys_, xs_], p2.hex_rgb('#5a3a1c'), p2.smoothstep(4, 2.5, d))
    # rivière : des montagnes à la mer
    pts = [(pu + 0.05, pv - 0.06), (0.58, 0.6), (0.62, 0.45), (0.7, 0.33), (0.78, 0.22), (0.86, 0.12)]
    for (a, b) in zip(pts, pts[1:]):
        for t in np.linspace(0, 1, 60):
            px = (a[0] + (b[0] - a[0]) * t) * W
            py = (1 - (a[1] + (b[1] - a[1]) * t)) * H
            ys_, xs_ = slice(int(py) - 6, int(py) + 7), slice(int(px) - 6, int(px) + 7)
            d = np.sqrt((xx[ys_, xs_] - px) ** 2 + (yy[ys_, xs_] - py) ** 2)
            col[ys_, xs_] = p2.blend(col[ys_, xs_], p2.hex_rgb('#6f9a96'), p2.smoothstep(5, 3.5, d) * 0.9)
    # Brumes : voile blanc qui efface le nord-ouest
    bu, bv = P['brumes']
    fog = np.clip(1 - np.sqrt(((U - bu) * 1.5) ** 2 + (Vv - bv) ** 2) / 0.32, 0, 1)
    fog = fog * (0.7 + 0.3 * p2.fft_noise(H, W, 2.6, seed=seed + 5))
    col = p2.blend(col, p2.hex_rgb('#f6ecd8'), np.clip(fog * 1.4, 0, 0.92))
    wisp = p2.smoothstep(0.9, 0.99, np.sin(U * 70 + np.sin(Vv * 24) * 2.5 + n2 * 6)) * p2.smoothstep(0.25, 0.6, fog)
    col = p2.blend(col, p2.hex_rgb('#fffaf0'), wisp * 0.6)

    # rose des vents (bas-gauche)
    def rose(sl, lx, ly):
        a = np.arctan2(ly, lx)
        r = np.sqrt(lx ** 2 + ly ** 2)
        lim = 0.25 + 0.75 * np.abs(np.cos(a * 2)) ** 8 + 0.35 * np.abs(np.cos(a * 2 + PI / 2)) ** 8
        st = r < lim * 0.95
        half = ((np.sin(a * 8) > 0) & st)
        sl[:] = p2.blend(sl, p2.hex_rgb('#8e2a1d'), st * 0.85)
        sl[:] = p2.blend(sl, p2.hex_rgb('#f1dfb4'), half * 0.8)
        sl[:] = p2.blend(sl, p2.hex_rgb('#3b2412'), ((r > 0.98) & (r < 1.03)) * 0.9)
        sl[:] = p2.blend(sl, p2.hex_rgb('#f2b636'), (r < 0.08) * 1.0)
    stamp(0.11 * W, (1 - 0.2) * H, rose, 110)
    # cadre : double filet encré + filet rouge, coins ornés
    m = 26
    frame = ((xx < m) | (xx > W - m) | (yy < m) | (yy > H - m))
    inner = ((np.abs(xx - m) < 3) | (np.abs(xx - (W - m)) < 3) | (np.abs(yy - m) < 3) | (np.abs(yy - (H - m)) < 3))
    red = ((np.abs(xx - m - 12) < 2.5) | (np.abs(xx - (W - m - 12)) < 2.5) | (np.abs(yy - m - 12) < 2.5) |
           (np.abs(yy - (H - m - 12)) < 2.5)) & ~frame
    col = p2.blend(col, p2.hex_rgb('#c9a46a'), frame * 0.6)
    col = p2.blend(col, p2.hex_rgb('#3b2412'), inner * 0.95)
    col = p2.blend(col, p2.hex_rgb('#8e2a1d'), red * 0.9)
    for (qx, qy) in ((m + 40, m + 40), (W - m - 40, m + 40), (m + 40, H - m - 40), (W - m - 40, H - m - 40)):
        d = np.sqrt((xx - qx) ** 2 + (yy - qy) ** 2)
        col = p2.blend(col, p2.hex_rgb('#f2b636'), (d < 14) * 1.0)
        col = p2.blend(col, p2.hex_rgb('#3b2412'), ((d > 14) & (d < 18)) * 0.9)
    # vieillissement : taches, bords brûlés
    stain = p2.smoothstep(0.62, 0.8, p2.fft_noise(H, W, 2.8, seed=seed + 9))
    col = p2.blend(col, p2.hex_rgb('#b08850'), stain * 0.25)
    edge = np.minimum(np.minimum(U, 1 - U) * W / H, np.minimum(Vv, 1 - Vv))
    burn = p2.smoothstep(0.05, 0.0, edge + (n2 - 0.5) * 0.04)
    col = p2.blend(col, p2.hex_rgb('#8a5a2b'), burn * 0.8)
    return np.clip(col, 0, 1)


def build_map():
    # poids sur deux coins : petites piles de Couronnes
    for i, (x, z) in enumerate(((2.65, 1.85), (-2.65, -1.85))):
        for k in range(3 - i):
            coin_geo(f'w{i}_{k}', (x + jit(0.02), 0.06 + k * 0.09, z + jit(0.02)), 'map_weights',
                     rot=(0, cm.RNG.random() * 3, 0))
    layout = [('map_root', (0, 0, 0), None, 'empty'), ('map_weights', (0, 0, 0), 'map_root', 'mesh')]

    def extra(built):
        tex = map_texture()
        img = p2.to_blender_image('map_tex', tex)
        p2.save_webp(img, os.path.join(cm.PREVIEWS, '_map_tex.webp'), 85)
        nx, nz = 26, 18
        SW, SD = 6.0, 4.4
        verts, faces, uvs = [], [], []
        for j in range(nz + 1):
            for i in range(nx + 1):
                u, v = i / nx, j / nz
                x, z = (u - 0.5) * SW, (v - 0.5) * SD
                y = 0.012
                # coins roulés (deux coins libres : avant-gauche et arrière-droit)
                for (cu, cv) in ((0.0, 1.0), (1.0, 0.0)):
                    d = math.hypot((u - cu) * SW, (v - cv) * SD)
                    if d < 1.0:
                        y += (1.0 - d) ** 2 * 0.28
                # ondulations du papier
                y += 0.025 * math.sin(u * 7.0 + v * 3.0) * math.sin(v * 5.0)
                y = max(y, 0.008)
                verts.append(cm.V(x, y, z))
                uvs.append((u, 1 - v))   # haut de la carte vers -z
        for j in range(nz):
            for i in range(nx):
                a = j * (nx + 1) + i
                faces.append((a, a + nx + 1, a + nx + 2, a + 1))
        me = bpy.data.meshes.new('map_sheet')
        me.from_pydata(verts, [], faces)
        uvl = me.uv_layers.new()
        for p in me.polygons:
            p.use_smooth = True
            for li in p.loop_indices:
                uvl.data[li].uv = uvs[me.loops[li].vertex_index]
        ob = bpy.data.objects.new('map_sheet', me)
        bpy.context.scene.collection.objects.link(ob)
        # épaisseur légère pour que le dessous ne soit pas vide en vue rasante
        sol = ob.modifiers.new('sol', 'SOLIDIFY')
        sol.thickness = 0.012
        sol.offset = -1
        m = bpy.data.materials.new('map_sheet')
        m.use_nodes = True
        bs = m.node_tree.nodes['Principled BSDF']
        tx = m.node_tree.nodes.new('ShaderNodeTexImage')
        tx.image = img
        m.node_tree.links.new(tx.outputs['Color'], bs.inputs['Base Color'])
        bs.inputs['Roughness'].default_value = 0.9
        me.materials.append(m)
        cm.place_under(ob, built['map_root'], (0, 0, 0))
    return dict(layout=layout, atlas=256, center=(0, 0.1, 0), size=6.4, extra=extra, quality=80)


# =========================================================================== ENCRIER + PLUME (bonus, décor)
def build_inkwell():
    make_part('well', prim_lathe([(0.0, 0.0), (0.3, 0.0), (0.34, 0.08), (0.3, 0.3), (0.16, 0.4), (0.14, 0.48),
                                  (0.18, 0.5), (0.12, 0.5)], 10, close_top=False), 'glass', (0, 0, 0),
              node='inkwell', smooth=True, recalc=False)
    cyl('ink_in', 0.27, 0.22, (0, 0.13, 0), 'ink', segs=10, node='inkwell', bevel=0.0)
    cyl('well_base', 0.36, 0.06, (0, 0.03, 0), 'gold', segs=10, node='inkwell', bevel=0.015)
    # plume : rachis + barbes en blocs
    vane = [(0.0, 0.38), (0.07, 0.5), (0.13, 0.78), (0.12, 1.02), (0.05, 1.2), (0.0, 1.26), (-0.04, 1.12),
            (-0.07, 0.86), (-0.05, 0.55)]
    make_part('vane', prim_extrude(vane, 0.025), 'foam', (0.0, 0.3, 0.0), (0, 0.5, -0.22), 'quill', bevel=0.01,
              flat=True)
    for k, (y, d) in enumerate(((0.62, 1), (0.9, -1))):
        make_part(f'notch_{k}', prim_extrude([(0, 0), (0.09 * d, 0.05), (0.09 * d, -0.01)], 0.03), 'leather',
                  (0.0, 0.3, 0.0), (0, 0.5, -0.22), 'quill', bevel=0.0, flat=True)
        cm.PARTS[-1].location = cm.V(*(cm.rot3((0, 0.5, -0.22)) @ Vector((d * 0.07, y, 0)) + Vector((0, 0.3, 0))))
    make_part('shaft', prim_cyl(0.014, 1.3, 6), 'bone', (0.0, 0.3, 0.0), (0, 0.5, -0.22), 'quill', bevel=0.0)
    cm.PARTS[-1].location = cm.V(*(cm.rot3((0, 0.5, -0.22)) @ Vector((0, 0.6, 0)) + Vector((0, 0.3, 0))))
    layout = [('inkwell_root', (0, 0, 0), None, 'empty'), ('inkwell', (0, 0, 0), 'inkwell_root', 'mesh'),
              ('quill', (0, 0.4, 0), 'inkwell_root', 'mesh')]
    return dict(layout=layout, atlas=256, center=(0, 0.6, 0), size=1.6)


BUILDERS = {
    'lantern': build_lantern, 'book': build_book, 'candles': build_candles, 'mug': build_mug,
    'potions': build_potions, 'coins': build_coin, 'dice': build_dice, 'pawns': build_pawns,
    'compass': build_compass, 'shield': build_shield, 'scrolls': build_scrolls, 'hourglass': build_hourglass,
    'mushrooms': build_mushrooms, 'purse': build_purse, 'dagger': build_dagger, 'key': build_key,
    'letter': build_letter, 'sword': build_sword, 'cat': build_cat, 'map': build_map, 'inkwell': build_inkwell,
}
FILES = {'coins': 'coin.glb'}


def build_one(pid):
    cm.reset_scene()
    cm.PARTS.clear()
    cm.RNG.seed(hash(pid) % 1000)
    spec = BUILDERS[pid]()
    out = os.path.join(cm.MODELS, FILES.get(pid, pid + '.glb'))
    res = cm.build_asset(pid, spec['layout'], spec['atlas'], out, spec['center'], spec['size'],
                         samples=24, quality=spec.get('quality', 82), extra_lights=spec.get('lights'),
                         extra=spec.get('extra'), uv_margin=0.006,
                         ground=None if (spec.get('ground_off') or 'ground_y' in spec) else '#3e2213')
    mn, mx = res['bbox']
    fp = [round(mx[0] - mn[0], 2), round(mx[1] - mn[1], 2), round(mx[2] - mn[2], 2)]
    cm.manifest_update('models', pid, status='done', tris=res['tris'], bytes=res['size'], bbox=[
        [round(a, 3) for a in mn], [round(a, 3) for a in mx]])
    print(f'OK {pid} {res["tris"]} tris {res["size"] / 1024:.0f} Ko bbox {fp}')


if __name__ == '__main__':
    ids = cm.script_args() or ['all']
    if ids == ['all']:
        # un processus Blender par objet (scène propre, échec isolé)
        exe = bpy.app.binary_path
        for pid in BUILDERS:
            r = subprocess.run([exe, '-b', '--factory-startup', '--python', os.path.abspath(__file__), '--', pid],
                               capture_output=True, text=True, encoding='utf-8', errors='replace')
            lines = [l for l in r.stdout.splitlines() if l.startswith(('OK', '[stats', '[warn')) or 'Error' in l]
            print(pid, '->', ' | '.join(lines) if lines else r.stdout[-800:] + r.stderr[-800:])
    else:
        for pid in ids:
            build_one(pid)
