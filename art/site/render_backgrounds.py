"""Plaques du décor de taverne -> site/assets/bg/taverne_far.webp (opaque) et taverne_mid.webp (alpha)

Scène de taverne en blocs peints (matériaux procéduraux « peints » rendus directement,
Cycles GPU + débruitage), puis flou de profondeur appliqué en post (gaussien, comme un
objectif mis au point sur la table) et étalonnage chaud. 2560x1280, WEBP q82.
Les hotspots (UV [u, v, l, h], origine en bas à gauche) sont recalculés par projection
et écrits dans le manifeste.
    blender -b --factory-startup --python render_backgrounds.py [-- --fast]
"""
import os
import sys
import math
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Vector, Matrix
from bpy_extras.object_utils import world_to_camera_view
import common as cm
import paint2d as p2
from common import box, cyl, make_part, prim_lathe, prim_cyl, prim_grid, jit

FAST = '--fast' in cm.script_args()
cm.reset_scene()
cm.LIT = True
cm.RNG.seed(21)
rng = np.random.default_rng(4)
W, H = (1280, 640) if FAST else (2560, 1280)
ZW = -14.0          # mur du fond
MID = []            # objets de la plaque « mid »
FLAMES = []


def mid(o):
    MID.append(o)
    return o


def emissive_mat(name, color, strength):
    m = bpy.data.materials.get(name)
    if m:
        return m
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    em = nt.nodes.new('ShaderNodeEmission')
    em.inputs['Color'].default_value = cm.hexc(color)
    em.inputs['Strength'].default_value = strength
    out = nt.nodes.new('ShaderNodeOutputMaterial')
    nt.links.new(em.outputs[0], out.inputs['Surface'])
    return m


def image_mat(name, img, emission=0.0, alpha=False, rough=0.9):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    bs = nt.nodes.get('Principled BSDF')
    tx = nt.nodes.new('ShaderNodeTexImage')
    tx.image = img
    nt.links.new(tx.outputs['Color'], bs.inputs['Base Color'])
    bs.inputs['Roughness'].default_value = rough
    if emission:
        nt.links.new(tx.outputs['Color'], bs.inputs['Emission Color'])
        bs.inputs['Emission Strength'].default_value = emission
    if alpha:
        nt.links.new(tx.outputs['Alpha'], bs.inputs['Alpha'])
    return m


def flame(name, pos, s=1.0, color='#ffb35c', strength=3.0):
    """Flamme stylisée (goutte émissive)."""
    prof = [(0.0, 0.0), (0.09 * s, 0.05 * s), (0.11 * s, 0.13 * s), (0.07 * s, 0.25 * s), (0.0, 0.42 * s)]
    v, f = cm.prim_lathe_closed([(0, 0)] + prof[1:-1] + [prof[-1]], 8)
    o = make_part(name, (v, f), 'flame', pos, smooth=True)
    o.data.materials[0] = emissive_mat('flame_' + color, color, strength)
    FLAMES.append(o)
    return o


# ====================================================================== mur du fond
# soubassement de pierre (blocs biseautés, appareillage décalé)
for row in range(3):
    y = 0.45 + row * 0.9
    off = 0.0 if row % 2 == 0 else 0.6
    x = -19.0 + off
    while x < 19:
        w = 1.1 + cm.RNG.random() * 0.4
        if not (-15.3 < x + w / 2 < -8.7):   # place de la cheminée
            box(f'stone_{row}_{x:.1f}', (w - 0.06, 0.84, 0.6), (x + w / 2, y + jit(0.02), ZW + jit(0.04)), 'stone',
                bevel=0.09, rot=(0, 0, jit(0.01)))
        x += w
# enduit + colombages
box('plaster', (40, 10.5, 0.3), (0, 2.7 + 5.25, ZW - 0.2), 'plaster', bevel=0.0)
box('sill_beam', (40, 0.5, 0.55), (0, 2.85, ZW + 0.05), 'wood_dark', bevel=0.07)
box('top_beam', (40, 0.6, 0.6), (0, 10.2, ZW + 0.05), 'wood_dark', bevel=0.08)
for x in (-7.8, -4.6, 5.4, 14.6, 17.6):
    box(f'post_{x}', (0.55, 7.2, 0.5), (x, 6.5, ZW + 0.05), 'wood_dark', bevel=0.07)
for (x0, x1) in ((-4.6, 5.4),):
    pass
# croisillons (dans les panneaux libres)
for (cx, sgn) in ((16.1, 1), (-6.2, -1)):
    box(f'brace_{cx}', (0.4, 7.6, 0.4), (cx, 6.5, ZW + 0.08), 'wood_dark', rot=(0, 0, sgn * 0.42), bevel=0.06)
# plafond : poutres maîtresses et solives
for z in (-13.2, -9.5, -5.5, -1.5):
    box(f'joist_{z}', (40, 0.8, 0.7), (0, 12.4, z), 'wood_dark', bevel=0.09)
for x in (-16, -10, -4, 2, 8, 14):
    box(f'rafter_{x}', (0.6, 0.6, 14), (x + 1, 13.1, -7), 'wood_dark', bevel=0.08)
box('ceiling', (40, 0.3, 16), (0, 13.6, -7), 'wood_walnut', bevel=0.0)
# plancher
box('floor', (40, 0.3, 16), (0, -0.15, -7), 'wood_walnut', bevel=0.0, plank=((0, 0, 1), (1, 0, 0)))

# ====================================================================== cheminée (gauche)
HX = -12.0
for s in (-1, 1):
    for k in range(4):
        box(f'hearth_pillar_{s}_{k}', (1.1, 0.88, 1.3), (HX + s * 2.6, 0.45 + k * 0.9, ZW + 0.7), 'stone', bevel=0.09,
            rot=(0, jit(0.03), 0))
box('hearth_floor', (6.6, 0.25, 2.2), (HX, 0.12, ZW + 1.0), 'stone', bevel=0.06)
box('hearth_back', (4.2, 3.6, 0.4), (HX, 1.8, ZW + 0.05), 'iron_dark', bevel=0.0)  # fond noirci
box('mantel', (6.8, 0.55, 1.6), (HX, 3.85, ZW + 0.85), 'wood_dark', bevel=0.09)
make_part('hood', cm.prim_extrude([(-3.2, 0.0), (3.2, 0.0), (3.2, 0.5), (1.5, 4.6), (1.5, 6.0), (-1.5, 6.0),
                                    (-1.5, 4.6), (-3.2, 0.5)], 1.1), 'stone', (HX, 4.1, ZW + 0.55), bevel=0.1)
box('hood_band', (6.6, 0.35, 1.25), (HX, 4.35, ZW + 0.6), 'stone', bevel=0.08)
box('chimney', (3.3, 3.6, 1.0), (HX, 11.9, ZW + 0.5), 'stone', bevel=0.1)
# écu générique accroché à la hotte
make_part('hood_shield', cm.prim_cyl(0.95, 0.12, 16, axis='z'), 'cloth_red', (HX, 7.0, ZW + 1.15), bevel=0.03)
make_part('hood_shield_rim', cm.prim_ring_profile(lambda a: 1.05, 0.9, 24, 0.16), 'gold', (HX, 7.0, ZW + 1.15),
          bevel=0.02, angle=50)
cyl('hood_shield_boss', 0.25, 0.2, (HX, 7.0, ZW + 1.25), 'gold', segs=12, axis='z', bevel=0.05)
for i, a in enumerate((0.7, -0.7)):
    box(f'hood_sword_{i}', (0.12, 3.4, 0.08), (HX, 7.0, ZW + 1.05), 'steel', rot=(0, 0, a), bevel=0.02)
    box(f'hood_guard_{i}', (0.7, 0.12, 0.12), (HX - math.sin(a) * -1.4, 7.0 - math.cos(a) * 1.4, ZW + 1.05), 'gold',
        rot=(0, 0, a), bevel=0.03)
# bûches et braises
for i, (x, rz, ry) in enumerate(((-0.6, 0.0, 0.3), (0.5, 0.0, -0.4), (0.0, 0.2, 1.4))):
    cyl(f'log_{i}', 0.25, 2.2, (HX + x, 0.5 + (i == 2) * 0.35, ZW + 0.9), 'wood_dark', segs=8, axis='x',
        rot=(0, ry, rz), bevel=0.05)
for i in range(14):
    o = box(f'ember_{i}', (0.18, 0.12, 0.18), (HX + jit(1.2), 0.32, ZW + 0.9 + jit(0.4)), 'ember', bevel=0.03,
            rot=(0, cm.RNG.random() * 3, 0))
for i in range(9):
    flame(f'fire_{i}', (HX + jit(1.0), 0.5, ZW + 0.95 + jit(0.3)), 1.8 + cm.RNG.random() * 1.8,
          ('#ff4a12', '#ff7a2e', '#ffa257')[i % 3], 1.6 if i % 3 else 1.2)
# crémaillère + chaudron
box('trammel', (0.08, 1.6, 0.08), (HX + 0.3, 2.7, ZW + 0.9), 'iron_dark', bevel=0.0)
make_part('cauldron', prim_lathe([(0.0, -0.5), (0.45, -0.42), (0.62, -0.1), (0.6, 0.25), (0.5, 0.32), (0.55, 0.36),
                                  (0.47, 0.38)], 14, close_top=False), 'iron_dark', (HX + 0.3, 1.75, ZW + 0.9),
          smooth=True)
# sur le manteau : bougies, pots, assiettes
for i, x in enumerate((-2.8, 2.7)):
    cyl(f'mantel_candle_{i}', 0.1, 0.5, (HX + x, 4.37, ZW + 0.9), 'candle', segs=8, bevel=0.02)
    flame(f'mantel_flame_{i}', (HX + x, 4.62, ZW + 0.9), 0.8)
make_part('mantel_pot', prim_lathe([(0.0, 0.0), (0.3, 0.02), (0.36, 0.3), (0.24, 0.55), (0.28, 0.62)], 10,
                                   close_top=False), 'clay', (HX - 1.2, 4.12, ZW + 0.9), smooth=True)
cyl('mantel_plate', 0.42, 0.05, (HX + 1.2, 4.55, ZW + 0.3), 'copper', segs=16, axis='z', rot=(0.15, 0, 0), bevel=0.02)
# casseroles de cuivre accrochées
for i, x in enumerate((-15.9, -16.8)):
    cyl(f'pan_{i}', 0.38, 0.12, (x, 5.2 - i * 0.4, ZW + 0.3), 'copper', segs=14, axis='z', bevel=0.03)
    box(f'pan_handle_{i}', (0.08, 0.7, 0.06), (x, 5.75 - i * 0.4, ZW + 0.3), 'copper', bevel=0.0)

# ====================================================================== étagères (centre)
SX0, SX1 = -3.9, 4.9
for k, y in enumerate((1.3, 3.2, 5.1, 7.0)):
    box(f'shelf_{k}', (SX1 - SX0 + 0.4, 0.16, 1.1), ((SX0 + SX1) / 2, y, ZW + 0.6), 'wood_walnut', bevel=0.04,
        plank=((0, 0, 1), (1, 0, 0)))
for x in (SX0, SX1, (SX0 + SX1) / 2):
    box(f'shelf_side_{x}', (0.18, 6.4, 1.1), (x, 4.0, ZW + 0.6), 'wood_walnut', bevel=0.04)
box('shelf_back', (SX1 - SX0, 6.4, 0.1), ((SX0 + SX1) / 2, 4.0, ZW + 0.05), 'wood_dark', bevel=0.0)


def fill_shelf(y, x0, x1):
    x = x0 + 0.25
    while x < x1 - 0.3:
        r = cm.RNG.random()
        z = ZW + 0.55 + jit(0.15)
        if r < 0.22:      # bocal
            h = 0.6 + cm.RNG.random() * 0.4
            rad = 0.22 + cm.RNG.random() * 0.1
            cyl(f'jar_{y}_{x:.2f}', rad, h, (x + rad, y + 0.08 + h / 2, z),
                cm.RNG.choice(['glass_amber', 'bottle', 'glass']), segs=10, bevel=0.03)
            cyl(f'jar_lid_{y}_{x:.2f}', rad * 0.8, 0.1, (x + rad, y + 0.13 + h, z), 'cloth_red', segs=10, bevel=0.02)
            x += rad * 2 + 0.12
        elif r < 0.42:    # bouteille
            hb = 0.5 + cm.RNG.random() * 0.2
            make_part(f'bottle_{y}_{x:.2f}', prim_lathe([(0.0, 0.0), (0.16, 0.0), (0.17, hb), (0.07, hb + 0.18),
                                                          (0.06, hb + 0.38), (0.0, hb + 0.4)], 10), 'bottle',
                      (x + 0.17, y + 0.08, z), smooth=True)
            x += 0.42
        elif r < 0.68:    # livres
            n = 3 + int(cm.RNG.random() * 4)
            for i in range(n):
                hb = 0.55 + cm.RNG.random() * 0.35
                box(f'book_{y}_{x:.2f}_{i}', (0.16, hb, 0.55), (x + 0.08, y + 0.08 + hb / 2, z),
                    cm.RNG.choice(['leather', 'leather_red', 'book_green', 'cloth_blue']),
                    rot=(0, 0, jit(0.08) if i < n - 1 else -0.35), bevel=0.025)
                x += 0.18
            x += 0.15
        elif r < 0.8:     # meule de fromage
            cyl(f'cheese_{y}_{x:.2f}', 0.38, 0.3, (x + 0.38, y + 0.23, z), 'cheese', segs=14, bevel=0.06)
            x += 0.86
        elif r < 0.92:    # tonnelet
            make_part(f'keg_{y}_{x:.2f}', prim_lathe([(0.3, 0.0), (0.36, 0.3), (0.3, 0.6)], 12, close_top=True),
                      'wood_oak', (x + 0.36, y + 0.4, z), rot=(0, 0, math.pi / 2), smooth=True)
            x += 0.85
        else:             # pot de terre
            make_part(f'pot_{y}_{x:.2f}', prim_lathe([(0.0, 0.0), (0.22, 0.02), (0.3, 0.25), (0.18, 0.5),
                                                      (0.22, 0.56)], 10, close_top=False), 'clay',
                      (x + 0.3, y + 0.08, z), smooth=True)
            x += 0.65


for y in (1.3, 3.2, 5.1, 7.0):
    fill_shelf(y + 0.08, SX0, (SX0 + SX1) / 2)
    fill_shelf(y + 0.08, (SX0 + SX1) / 2, SX1)
# herbes séchées pendues à la poutre haute
for i in range(9):
    x = -3.5 + i * 1.05 + jit(0.2)
    box(f'herb_string_{i}', (0.03, 0.6, 0.03), (x, 9.6, ZW + 0.4), 'ink', bevel=0.0)
    make_part(f'herb_{i}', prim_lathe([(0.0, 0.0), (0.22, 0.25), (0.16, 0.7), (0.05, 0.85)], 7), 'book_green',
              (x, 8.45, ZW + 0.4), smooth=True)
# tonneaux sur cales (sous les étagères, à droite)
for i, (x, y, zz) in enumerate(((6.3, 0.0, 1.3), (7.75, 0.0, 1.1), (7.0, 1.62, 1.2))):
    make_part(f'barrel_wall_{i}', prim_lathe([(0.6, 0.0), (0.72, 0.8), (0.6, 1.6)], 14, close_top=True), 'wood_oak',
              (x, y, ZW + zz), smooth=True)
    for hy in (0.18, 1.42):
        cyl(f'barrel_hoop_{i}_{hy}', 0.66, 0.1, (x, y + hy, ZW + zz), 'iron_dark', segs=14, bevel=0.0)
cyl('barrel_tap', 0.06, 0.3, (7.0, 2.0, ZW + 1.95), 'copper', segs=8, axis='z', bevel=0.0)
# tableau d'affichage avec avis (à droite de la fenêtre)
box('board', (2.4, 2.8, 0.15), (16.1, 6.3, ZW + 0.15), 'wood_walnut', bevel=0.05)
for i, (dx, dy, w_, h_, r) in enumerate(((-0.5, 0.5, 0.9, 1.2, 0.05), (0.5, 0.7, 0.8, 1.0, -0.08),
                                          (-0.3, -0.7, 1.0, 0.8, 0.06), (0.6, -0.6, 0.7, 0.9, -0.04))):
    box(f'notice_{i}', (w_, h_, 0.03), (16.1 + dx, 6.3 + dy, ZW + 0.25), 'paper', rot=(0, 0, r), bevel=0.0)
    cyl(f'notice_pin_{i}', 0.05, 0.05, (16.1 + dx, 6.3 + dy + h_ / 2 - 0.1, ZW + 0.29), 'wax', segs=6, axis='z',
        bevel=0.0)

# ====================================================================== fenêtre à meneaux (droite)
WX, WY, WW, WH = 10.0, 6.1, 5.0, 5.6
for s in (-1, 1):
    box(f'win_jamb_{s}', (0.6, WH + 1.0, 0.9), (WX + s * (WW / 2 + 0.3), WY, ZW + 0.1), 'stone', bevel=0.08)
box('win_sill', (WW + 1.8, 0.45, 1.3), (WX, WY - WH / 2 - 0.25, ZW + 0.3), 'stone', bevel=0.08)
box('win_lintel', (WW + 1.6, 0.7, 0.9), (WX, WY + WH / 2 + 0.35, ZW + 0.1), 'stone', bevel=0.08)
box('win_mullion', (0.28, WH, 0.4), (WX, WY, ZW + 0.05), 'stone', bevel=0.05)
box('win_transom', (WW, 0.28, 0.4), (WX, WY + WH * 0.18, ZW + 0.05), 'stone', bevel=0.05)
# pot de fleurs et bougie sur l'appui
make_part('win_pot', prim_lathe([(0.0, 0.0), (0.25, 0.02), (0.32, 0.4), (0.36, 0.45)], 10, close_top=False), 'clay',
          (WX - 1.6, WY - WH / 2, ZW + 0.5), smooth=True)
for i in range(5):
    make_part(f'win_leaf_{i}', cm.prim_icosphere_like(0.2, 3, 6), 'book_green',
              (WX - 1.6 + jit(0.22), WY - WH / 2 + 0.55 + cm.RNG.random() * 0.25, ZW + 0.5 + jit(0.15)), smooth=True)
cyl('win_candle', 0.1, 0.45, (WX + 1.7, WY - WH / 2 + 0.22, ZW + 0.5), 'candle', segs=8, bevel=0.02)
flame('win_flame', (WX + 1.7, WY - WH / 2 + 0.45, ZW + 0.5), 0.8)


def night_sky(w=1024, h=1152):
    """Ciel nocturne vu par la fenêtre : dégradé, étoiles, pleine lune, collines, donjon lointain, résille de plomb."""
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    v = yy / h
    sky = p2.ramp(v, ['#0a1030', '#16224e', '#2a3f86', '#5a6fb8'], [0, 0.45, 0.8, 1.0])
    mx, my, mr = w * 0.62, h * 0.24, w * 0.11
    d = np.sqrt((xx - mx) ** 2 + (yy - my) ** 2)
    halo = np.exp(-((d - mr) / (w * 0.18)).clip(0) ** 2 * 1.0) * (d > mr)
    sky = p2.blend(sky, p2.hex_rgb('#7f9fff'), halo * 0.55)
    n = p2.fft_noise(h, w, 2.6, seed=9)
    moon = p2.ramp(0.75 + (n - 0.5) * 0.5 - (d / mr) * 0.15, ['#9fb4e8', '#d8e2ff', '#f4f7ff'])
    sky = p2.blend(sky, moon, p2.smoothstep(mr + 1.5, mr - 1.5, d))
    rs = np.random.default_rng(3)
    for _ in range(140):
        sx, sy = rs.random() * w, rs.random() * h * 0.7
        if np.hypot(sx - mx, sy - my) < mr * 1.6:
            continue
        r = 0.8 + rs.random() ** 3 * 2.4
        ys, xs = slice(max(0, int(sy) - 6), int(sy) + 7), slice(max(0, int(sx) - 6), int(sx) + 7)
        dd = np.sqrt((xx[ys, xs] - sx) ** 2 + (yy[ys, xs] - sy) ** 2)
        sky[ys, xs] = p2.blend(sky[ys, xs], p2.hex_rgb('#eef3ff'), p2.smoothstep(r + 1, r - 0.5, dd))
    # collines en deux plans
    x = np.arange(w) / w
    hill1 = h * (0.72 + 0.05 * np.sin(x * 5.0 + 1.0) + 0.03 * np.sin(x * 13 + 2))
    hill2 = h * (0.80 + 0.04 * np.sin(x * 7.0 + 3.0) + 0.02 * np.sin(x * 21))
    sky = np.where((yy > hill1[None, :])[..., None], p2.hex_rgb('#1a2552'), sky)
    # donjon lointain sur la première colline
    kx = int(w * 0.26)
    base = int(hill1[kx])
    keep = np.zeros((h, w), bool)
    keep[base - 170:base, kx - 40:kx + 40] = True
    keep[base - 230:base - 170, kx - 22:kx + 22] = True
    for i in range(-40, 41, 20):
        keep[base - 186:base - 170, kx + i - 6:kx + i + 6] = True
    for i in range(-22, 23, 14):
        keep[base - 244:base - 230, kx + i - 5:kx + i + 5] = True
    keep[base - 120:base, kx - 80:kx - 40] = True
    keep[base - 134:base - 120, kx - 80:kx - 72] = True
    keep[base - 134:base - 120, kx - 56:kx - 48] = True
    sky = np.where(keep[..., None], p2.hex_rgb('#141c40'), sky)
    sky[base - 150:base - 136, kx - 6:kx + 6] = p2.hex_rgb('#ffb35c')
    sky = np.where((yy > hill2[None, :])[..., None], p2.hex_rgb('#0d1430'), sky)
    # résille de plomb en losanges
    u = (xx / w) * 6
    vv = (yy / h) * 7
    lat = np.minimum(np.abs(((u + vv) % 1) - 0.5), np.abs(((u - vv) % 1) - 0.5))
    lead = p2.smoothstep(0.47, 0.49, 0.5 - lat + 0.0)
    sky = p2.blend(sky, p2.hex_rgb('#14100c'), p2.smoothstep(0.035, 0.015, lat) * 0.9)
    # reflet léger sur le verre
    sky = sky + p2.smoothstep(0.0, 1.0, 1 - np.abs(xx / w - yy / h - 0.1) * 4).clip(0, 1)[..., None] * 0.04
    return np.clip(sky, 0, 1)


sky_img = p2.to_blender_image('night_sky', night_sky())
me = bpy.data.meshes.new('sky')
x0, x1, y0, y1 = WX - WW / 2 - 0.1, WX + WW / 2 + 0.1, WY - WH / 2 - 0.1, WY + WH / 2 + 0.1
me.from_pydata([cm.V(x0, y0, ZW - 0.3), cm.V(x1, y0, ZW - 0.3), cm.V(x1, y1, ZW - 0.3), cm.V(x0, y1, ZW - 0.3)], [],
               [(0, 1, 2, 3)])
uvl = me.uv_layers.new()
for i, uv in enumerate(((0, 0), (1, 0), (1, 1), (0, 1))):
    uvl.data[i].uv = uv
sky = bpy.data.objects.new('sky', me)
bpy.context.scene.collection.objects.link(sky)
sky.data.materials.append(image_mat('sky_mat', sky_img, emission=1.6))
# découpe de l'enduit pour la fenêtre : enduit en 4 morceaux autour
bpy.data.objects.remove(bpy.data.objects['plaster'])
cm.PARTS[:] = [o for o in cm.PARTS if cm.alive(o)]
for name, (xa, xb, ya, yb) in {
        'plaster_l': (-20, x0, 2.7, 13.2), 'plaster_r': (x1, 20, 2.7, 13.2),
        'plaster_b': (x0, x1, 2.7, y0), 'plaster_t': (x0, x1, y1, 13.2)}.items():
    box(name, (xb - xa, yb - ya, 0.3), ((xa + xb) / 2, (ya + yb) / 2, ZW - 0.2), 'plaster', bevel=0.0)

# ====================================================================== lustre (haut, au centre, plus proche)
CHX, CHY, CHZ = 0.5, 10.6, -7.5
make_part('chand_ring', cm.prim_ring_profile(lambda a: 1.9, 1.65, 32, 0.22), 'wood_dark', (CHX, CHY, CHZ),
          rot=(math.pi / 2, 0, 0), bevel=0.04)
for i in range(8):
    a = i / 8 * math.tau
    px, pz = CHX + math.cos(a) * 1.77, CHZ + math.sin(a) * 1.77
    cyl(f'chand_cup_{i}', 0.16, 0.12, (px, CHY + 0.16, pz), 'iron_dark', segs=8, bevel=0.02)
    cyl(f'chand_candle_{i}', 0.09, 0.42, (px, CHY + 0.43, pz), 'candle', segs=8, bevel=0.02)
    flame(f'chand_flame_{i}', (px, CHY + 0.65, pz), 0.8)
for i in range(3):
    a = i / 3 * math.tau
    box(f'chand_chain_{i}', (0.05, 2.2, 0.05), (CHX + math.cos(a) * 0.9, CHY + 1.1, CHZ + math.sin(a) * 0.9), 'iron_dark',
        rot=(math.sin(a) * 0.4, 0, -math.cos(a) * 0.4), bevel=0.0)

# ====================================================================== plaque MID (plus proche, alpha)
ZM = -9.0
# poteau à gauche
mid(box('mid_post', (0.9, 13.0, 0.9), (-6.6, 6.4, ZM), 'wood_dark', bevel=0.1))
for y in (1.2, 9.5):
    mid(box(f'mid_post_band_{y}', (0.98, 0.18, 0.98), (-6.6, y, ZM), 'iron_dark', bevel=0.03))
mid(box('mid_post_brace', (0.45, 3.0, 0.45), (-5.6, 11.0, ZM), 'wood_dark', rot=(0, 0, 0.75), bevel=0.06))
# lanterne pendue au poteau
mid(box('mid_lantern_arm', (1.2, 0.1, 0.1), (-5.6, 8.0, ZM), 'iron_dark', bevel=0.0))
mid(cyl('mid_lantern', 0.28, 0.6, (-5.1, 7.55, ZM), 'glass_amber', segs=6, bevel=0.03))
mid(cyl('mid_lantern_cap', 0.34, 0.12, (-5.1, 7.92, ZM), 'iron_dark', segs=6, bevel=0.02))
mid(flame('mid_lantern_flame', (-5.1, 7.4, ZM), 0.7))
# poutre porteuse des bannières
mid(box('mid_beam', (36, 0.7, 0.7), (0, 12.2, ZM), 'wood_dark', bevel=0.09))


def banner_tex(kind, w=512, h=1024):
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    u, v = xx / w, yy / h
    n = p2.fft_noise(h, w, 2.0, seed=31 if kind == 'red' else 32)
    if kind == 'red':
        base, dark, trim, motif = '#b8343e', '#7a1c15', '#ffd86b', '#ffd86b'
    else:
        base, dark, trim, motif = '#3a56a8', '#24387a', '#dfe6ee', '#eef3f8'
    col = p2.ramp(0.5 + (n - 0.5) * 0.4, [dark, base, base])
    # plis verticaux peints
    col *= (0.86 + 0.14 * np.sin(u * np.pi * 6))[..., None]
    # pointe en queue d'aronde, bordure, galon
    bottom = 0.82 + 0.16 * np.abs(u - 0.5) * 2
    alpha = (v < bottom).astype(np.float32)
    bd = np.minimum(np.minimum(u, 1 - u), np.abs(bottom - v) * 0.6)
    col = p2.blend(col, p2.hex_rgb(trim), p2.smoothstep(0.05, 0.035, bd))
    col = p2.blend(col, p2.hex_rgb(dark), p2.smoothstep(0.08, 0.06, bd) * (bd > 0.05))
    col = p2.blend(col, p2.hex_rgb(trim), (v < 0.07) * 1.0)
    cx, cy = 0.5, 0.42
    if kind == 'red':
        # chevron + trois besants (motif générique)
        dch = np.abs((v - cy) + np.abs(u - cx) * 0.9 - 0.02)
        col = p2.blend(col, p2.hex_rgb(motif), p2.smoothstep(0.045, 0.035, dch) * (np.abs(u - cx) < 0.34))
        for (bx, by) in ((0.3, 0.27), (0.7, 0.27), (0.5, 0.58)):
            dd = np.sqrt(((u - bx) * w) ** 2 + ((v - by) * h) ** 2)
            col = p2.blend(col, p2.hex_rgb(motif), p2.smoothstep(42, 38, dd))
            col = p2.blend(col, p2.hex_rgb('#b97a17'), p2.smoothstep(42, 38, dd) * p2.smoothstep(20, 40, dd) * 0.5)
    else:
        # tour crénelée + croissant (motif générique)
        tower = (np.abs(u - cx) < 0.16) & (v > 0.34) & (v < 0.62)
        tower |= (np.abs(u - cx) < 0.2) & (v > 0.3) & (v < 0.36) & (((u - cx + 0.2) * 10).astype(int) % 2 == 0)
        door = (np.abs(u - cx) < 0.05) & (v > 0.52) & (v < 0.62)
        col = p2.blend(col, p2.hex_rgb(motif), (tower & ~door) * 1.0)
        dd1 = np.sqrt(((u - 0.5) * w) ** 2 + ((v - 0.2) * h) ** 2)
        dd2 = np.sqrt(((u - 0.54) * w) ** 2 + ((v - 0.19) * h) ** 2)
        cres = (dd1 < 60) & (dd2 > 52)
        col = p2.blend(col, p2.hex_rgb(motif), cres * 1.0)
    col *= (0.75 + 0.25 * (1 - v))[..., None] ** 0.5
    return np.clip(col, 0, 1), alpha


def banner(name, x, kind, width=2.4, height=5.6):
    rgb, al = banner_tex(kind)
    img = p2.to_blender_image(f'banner_{kind}', rgb, al)
    nx, ny = 8, 16
    verts, faces, uvs = [], [], []
    for j in range(ny + 1):
        for i in range(nx + 1):
            u, v = i / nx, j / ny
            dz = 0.12 * math.sin(u * math.pi * 3 + j * 0.3) * v + 0.25 * v * v
            verts.append(cm.V(x + (u - 0.5) * width, 11.9 - v * height, ZM + 0.5 + dz))
            uvs.append((u, 1 - v))
    for j in range(ny):
        for i in range(nx):
            a = j * (nx + 1) + i
            faces.append((a, a + 1, a + nx + 2, a + nx + 1))
    me = bpy.data.meshes.new(name)
    me.from_pydata(verts, [], faces)
    uvl = me.uv_layers.new()
    for p in me.polygons:
        p.use_smooth = True
        for li in p.loop_indices:
            uvl.data[li].uv = uvs[me.loops[li].vertex_index]
    ob = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(ob)
    m = image_mat(f'{name}_mat', img, emission=0.22, alpha=True, rough=0.85)
    me.materials.append(m)
    mid(ob)
    mid(box(f'{name}_rod', (width + 0.5, 0.12, 0.12), (x, 11.95, ZM + 0.5), 'iron_dark', bevel=0.0))
    for s in (-1, 1):
        mid(box(f'{name}_rod_cap_{s}', (0.18, 0.18, 0.18), (x + s * (width / 2 + 0.25), 11.95, ZM + 0.5), 'gold',
                bevel=0.04))
    return ob


B1X, B2X = -3.0, 4.6
banner('banner_1', B1X, 'red')
banner('banner_2', B2X, 'blue')
# tonneau et banc dans l'ombre
mid(make_part('mid_barrel', prim_lathe([(0.75, 0.0), (0.9, 0.75), (0.75, 1.5)], 16, close_top=True), 'wood_oak',
              (12.6, 0.0, ZM + 1.0), smooth=True))
for y in (0.15, 1.35):
    mid(cyl(f'mid_barrel_hoop_{y}', 0.8 + (0.06 if y > 1 else 0.02), 0.1, (12.6, y, ZM + 1.0), 'iron_dark', segs=16,
            bevel=0.0))
mid(cyl('mid_barrel_hoop_mid', 0.92, 0.1, (12.6, 0.75, ZM + 1.0), 'iron_dark', segs=16, bevel=0.0))
mid(box('mid_bench_top', (5.0, 0.25, 0.9), (1.0, 1.4, ZM + 1.2), 'wood_walnut', bevel=0.06,
        plank=((0, 0, 1), (1, 0, 0))))
for s in (-1, 1):
    mid(box(f'mid_bench_leg_{s}', (0.3, 1.3, 0.8), (1.0 + s * 2.0, 0.65, ZM + 1.2), 'wood_walnut', bevel=0.05))

# ====================================================================== lumières + caméra
cm.point_light('L_hearth', (HX, 1.4, ZW + 1.8), '#ff7a2e', 2600, 0.8)
cm.point_light('L_hearth2', (HX, 0.8, ZW + 3.5), '#ffa257', 900, 1.2)
cm.point_light('L_chand', (CHX, CHY + 0.6, CHZ), '#ffb35c', 1400, 1.5)
cm.point_light('L_shelf', (0.5, 6.0, -10.5), '#ffb35c', 380, 2.0)
cm.point_light('L_board', (15.5, 8.5, -11.5), '#ffb35c', 120, 1.0)
cm.point_light('L_mantel', (HX, 4.9, ZW + 1.5), '#ffb35c', 120, 0.3)
cm.point_light('L_lantern', (-5.1, 7.4, ZM + 0.3), '#ffc46b', 160, 0.3)
cm.point_light('L_wincandle', (WX + 1.7, WY - WH / 2 + 0.7, ZW + 1.0), '#ffb35c', 90, 0.2)
moon = bpy.data.lights.new('L_moon', 'AREA')
moon.color = cm.hexc('#7f9fff')[:3]
moon.energy = 900
moon.size = 4.5
mo = bpy.data.objects.new('L_moon', moon)
bpy.context.scene.collection.objects.link(mo)
mo.location = cm.V(WX, WY, ZW - 1.0)
mo.rotation_euler = (cm.V(WX - 3, 2.0, ZW + 6) - mo.location).to_track_quat('-Z', 'Y').to_euler()
sc = bpy.context.scene
w = bpy.data.worlds.new('w')
sc.world = w
w.use_nodes = True
w.node_tree.nodes['Background'].inputs[0].default_value = cm.hexc('#1e0f08')
w.node_tree.nodes['Background'].inputs[1].default_value = 0.18

CAM_EYE, CAM_TGT, HFOV = (0.0, 6.2, 13.0), (0.0, 5.9, -14.0), 64
cam = cm.camera_look('cam', CAM_EYE, CAM_TGT, HFOV, vertical=False)
sc.camera = cam

# attributs de peinture (bois) : géométrie en coordonnées monde
cm.PARTS[:] = [o for o in cm.PARTS if cm.alive(o)]
bpy.context.view_layer.update()
for o in cm.PARTS:
    if o.type == 'MESH':
        if o.data.users > 1:
            o.data = o.data.copy()
        o.data.transform(o.matrix_world)
        o.matrix_world = Matrix.Identity(4)
        cm.write_attrs(o)

cm.enable_gpu()
sc.cycles.samples = 48 if FAST else 160
sc.cycles.use_denoising = True
try:
    sc.cycles.denoiser = 'OPTIX'
except Exception:
    pass
sc.cycles.max_bounces = 6
try:
    sc.view_settings.view_transform = 'Khronos PBR Neutral'
except Exception:
    sc.view_settings.view_transform = 'Standard'
sc.render.resolution_x, sc.render.resolution_y = W, H
sc.render.image_settings.file_format = 'PNG'
sc.render.image_settings.color_mode = 'RGBA'
sc.render.image_settings.color_depth = '8'


def render(path, transparent):
    sc.render.film_transparent = transparent
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)
    img = bpy.data.images.load(path)
    px = np.array(img.pixels[:], np.float32).reshape(img.size[1], img.size[0], 4)[::-1]
    bpy.data.images.remove(img)
    return px


TMP = os.path.join(cm.PREVIEWS, '_bg_tmp')
os.makedirs(TMP, exist_ok=True)
mid_names = {o.name for o in MID if cm.alive(o)}
far_objs = [o for o in sc.objects if o.type == 'MESH' and o.name not in mid_names]

# passe FAR : plaque mid invisible pour la caméra (ombres et lumière conservées)
for o in MID:
    o.visible_camera = False
far = render(os.path.join(TMP, 'far.png'), False)
# passe MID : seulement la plaque mid
for o in MID:
    o.visible_camera = True
for o in far_objs:
    o.visible_camera = False
midpx = render(os.path.join(TMP, 'mid.png'), True)
for o in far_objs:
    o.visible_camera = True


def dof_blur(rgb, sigma):
    pad = int(sigma * 4)
    p = np.pad(rgb, ((pad, pad), (pad, pad), (0, 0)), mode='reflect')
    b = p2.blur(p, sigma)
    return b[pad:-pad, pad:-pad]


def grade(rgb, vign=0.0):
    # relèvement chaud des ombres, saturation douce, vignette légère
    if vign:
        h_, w_ = rgb.shape[:2]
        yy, xx = np.mgrid[0:h_, 0:w_].astype(np.float32)
        d = np.sqrt(((xx / w_ - 0.5) * 1.6) ** 2 + ((yy / h_ - 0.45) * 1.2) ** 2)
        rgb = rgb * (1 - vign * p2.smoothstep(0.45, 1.0, d))[..., None]
    lum = rgb.mean(-1, keepdims=True)
    rgb = rgb + (1 - lum) ** 3 * np.array([0.035, 0.016, 0.004]) * 0.8
    rgb = lum + (rgb - lum) * 1.08
    return np.clip(rgb, 0, 1)


k = W / 2560
far_rgb = dof_blur(far[..., :3], 5.5 * k)
# léger halo des sources (bloom cuit) pour le feu, la lune et les bougies
bright = np.clip(far_rgb - 0.75, 0, 1)
far_rgb = far_rgb + dof_blur(bright, 22 * k) * 0.9
far_rgb = grade(far_rgb, 0.45)
a = midpx[..., 3:4]
pm = dof_blur(np.concatenate([midpx[..., :3] * a, a], -1), 3.2 * k)
mid_a = np.clip(pm[..., 3], 0, 1)
mid_rgb = np.where(pm[..., 3:4] > 1e-4, pm[..., :3] / np.maximum(pm[..., 3:4], 1e-4), 0)
mid_rgb = grade(mid_rgb)

out_far = os.path.join(cm.ASSETS, 'bg', 'taverne_far.webp')
out_mid = os.path.join(cm.ASSETS, 'bg', 'taverne_mid.webp')
img = p2.to_blender_image('bg_far', far_rgb)
p2.save_webp(img, out_far, 82)
img = p2.to_blender_image('bg_mid', mid_rgb, mid_a)
p2.save_webp(img, out_mid, 82)
# aperçu composé (far + mid) pour contrôle
comp = far_rgb * (1 - mid_a[..., None]) + mid_rgb * mid_a[..., None]
p2.save_webp(p2.to_blender_image('bg_comp', comp), os.path.join(cm.PREVIEWS, 'bg_composite.webp'), 80)
p2.save_webp(p2.to_blender_image('bg_comp_png', comp[::2, ::2]), os.path.join(cm.PREVIEWS, 'bg_composite_small.webp'), 80)


# ====================================================================== hotspots
def uv_rect(points):
    us, vs = [], []
    for p in points:
        c = world_to_camera_view(sc, cam, cm.V(*p))
        us.append(c.x)
        vs.append(c.y)
    u0, u1, v0, v1 = min(us), max(us), min(vs), max(vs)
    return [round(u0, 3), round(v0, 3), round(u1 - u0, 3), round(v1 - v0, 3)]


def box_pts(x0, x1, y0, y1, z):
    return [(x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z)]


hs_far = {
    '_note': "[u, v, largeur, hauteur], origine en bas à gauche de l'image",
    'hearth': uv_rect(box_pts(HX - 2.1, HX + 2.1, 0.0, 3.6, ZW + 0.9)),
    'window': uv_rect(box_pts(WX - WW / 2, WX + WW / 2, WY - WH / 2, WY + WH / 2, ZW - 0.3)),
    'moon': uv_rect(box_pts(x0 + (x1 - x0) * 0.51, x0 + (x1 - x0) * 0.73, y1 - (y1 - y0) * 0.35,
                            y1 - (y1 - y0) * 0.13, ZW - 0.3)),
    'chandelier': uv_rect([(CHX - 1.95, CHY, CHZ - 1.9), (CHX + 1.95, CHY, CHZ + 1.9), (CHX - 1.95, CHY + 0.9, CHZ + 1.9),
                           (CHX + 1.95, CHY + 0.9, CHZ - 1.9)]),
    'shelves': uv_rect(box_pts(SX0, SX1, 0.8, 7.9, ZW + 1.1)),
    'mantel': uv_rect(box_pts(HX - 3.4, HX + 3.4, 3.6, 4.9, ZW + 1.6)),
}
hs_mid = {
    '_note': "[u, v, largeur, hauteur], origine en bas à gauche de l'image",
    'banner_1': uv_rect(box_pts(B1X - 1.2, B1X + 1.2, 11.9 - 5.6, 11.9, ZM + 0.5)),
    'banner_2': uv_rect(box_pts(B2X - 1.2, B2X + 1.2, 11.9 - 5.6, 11.9, ZM + 0.5)),
    'post': uv_rect(box_pts(-7.05, -6.15, 0, 12.9, ZM + 0.45)),
    'lantern': uv_rect(box_pts(-5.45, -4.75, 7.2, 8.0, ZM)),
}
print('HOTSPOTS far', hs_far)
print('HOTSPOTS mid', hs_mid)
if not FAST:
    cm.manifest_update('backgrounds', 'bg_far', status='done', hotspots_uv=hs_far,
                       bytes=os.path.getsize(out_far),
                       camera={'eye': CAM_EYE, 'target': CAM_TGT, 'hfov_deg': HFOV, 'wall_z': ZW,
                               '_note': "caméra de rendu de la scène Blender (repère de la scène de décor, pas celui du site)"})
    cm.manifest_update('backgrounds', 'bg_mid', status='done', hotspots_uv=hs_mid, bytes=os.path.getsize(out_mid))
print('OK backgrounds', os.path.getsize(out_far), os.path.getsize(out_mid))
