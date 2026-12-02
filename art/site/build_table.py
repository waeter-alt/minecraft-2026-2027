"""Table de taverne -> site/assets/models/table.glb

- table_top : plateau x[-14.4, 14.4] z[-8.4, 7.4], dessus à y=0, texture de planches
  peinte répétable (2048x1024 = 8x4 blocs, 4 planches par bloc), UV planaires (1 UV = motif).
- table_rim : rebord biseauté en noyer (cuit dans un atlas 1024), plateau total x[-15,15] z[-9,8].
- table_decals : décalques peints (ronds de chope, taches, cire, entailles, miettes...)
  posés à y=0.008, atlas RGBA 1024 (4x4 cases).
    blender -b --factory-startup --python build_table.py
"""
import os
import sys
import math
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
import bmesh
from mathutils import Vector, Matrix
import common as cm
import paint2d as p2

cm.reset_scene()
cm.RNG.seed(5)
X0, X1, Z0, Z1 = -15.0, 15.0, -9.0, 8.0
RIM = 0.6
TH = 1.2
TILE = (8.0, 4.0)   # blocs couverts par la texture répétable (x, z)

# ------------------------------------------------------------------ rebord (pipeline peint/cuit)
N = 'table_rim'
ytop = 0.06
h = TH + ytop
for s, z in ((-1, Z0 + RIM / 2), (1, Z1 - RIM / 2)):
    cm.box(f'rim_fb_{s}', (X1 - X0, h, RIM), (0, ytop - h / 2, z), 'wood_walnut', node=N, bevel=0.08,
           plank=((0, 0, 1), (1, 0, 0)))
for s in (-1, 1):
    cm.box(f'rim_side_{s}', (RIM, h, Z1 - Z0 - 2 * RIM), (s * (X1 - RIM / 2), ytop - h / 2, (Z0 + Z1) / 2),
           'wood_walnut', node=N, bevel=0.08, plank=((1, 0, 0), (0, 0, 1)))
# équerres de fer aux quatre coins + clous
for sx in (-1, 1):
    for sz, zc in ((-1, Z0), (1, Z1)):
        cm.box(f'corner_{sx}_{sz}', (1.1, 0.05, 1.1), (sx * (X1 - 0.55), ytop + 0.025, zc - sz * 0.55), 'iron_dark',
               node=N, bevel=0.02)
        for k in range(3):
            cm.cyl(f'corner_nail_{sx}_{sz}_{k}', 0.06, 0.04, (sx * (X1 - 0.25 - k * 0.3), ytop + 0.06,
                                                              zc - sz * (0.25 + (k == 1) * 0.3)), 'iron', segs=6,
                   node=N, bevel=0.01)
# deux pieds visibles à l'arrière (sous le bord du fond)
for sx in (-1, 1):
    cm.box(f'leg_{sx}', (1.0, 3.0, 1.0), (sx * 13.6, -TH - 1.5, Z0 + 1.2), 'wood_dark', node=N, bevel=0.07)


# ------------------------------------------------------------------ plateau à texture répétable
def table_top():
    tile = p2.plank_tile(2048, 1024, 8, 4, 2, seed=3)
    img = p2.to_blender_image('table_planks', tile)
    p2.save_webp(img, os.path.join(cm.PREVIEWS, '_table_planks.webp'), 85)
    bm = bmesh.new()
    xa, xb, za, zb = X0 + RIM - 0.02, X1 - RIM + 0.02, Z0 + RIM - 0.02, Z1 - RIM + 0.02
    res = bmesh.ops.create_cube(bm, size=1.0)
    bmesh.ops.scale(bm, vec=(xb - xa, zb - za, TH), verts=bm.verts)
    bmesh.ops.translate(bm, vec=cm.V((xa + xb) / 2, -TH / 2, (za + zb) / 2), verts=bm.verts)
    uv = bm.loops.layers.uv.new('UVMap')
    for f in bm.faces:
        n = f.normal
        for lp in f.loops:
            p = lp.vert.co          # Blender : x, y=-z3, z=y3
            x3, y3, z3 = p.x, p.z, -p.y
            if abs(n.z) > 0.5:
                lp[uv].uv = (x3 / TILE[0], -z3 / TILE[1])
            elif abs(n.x) > 0.5:
                lp[uv].uv = (z3 / TILE[0], y3 / TILE[1])
            else:
                lp[uv].uv = (x3 / TILE[0], y3 / TILE[1])
    me = bpy.data.meshes.new('table_top')
    bm.to_mesh(me)
    bm.free()
    ob = bpy.data.objects.new('table_top', me)
    bpy.context.scene.collection.objects.link(ob)
    m = bpy.data.materials.new('table_wood')
    try:
        m.use_nodes = True
    except Exception:
        pass
    nt = m.node_tree
    bs = nt.nodes.get('Principled BSDF')
    tx = nt.nodes.new('ShaderNodeTexImage')
    tx.image = img
    tx.extension = 'REPEAT'
    nt.links.new(tx.outputs['Color'], bs.inputs['Base Color'])
    bs.inputs['Roughness'].default_value = 0.75
    bs.inputs['Metallic'].default_value = 0.0
    me.materials.append(m)
    return ob


# ------------------------------------------------------------------ décalques
def cell_noise(seed, beta=2.4):
    return p2.fft_noise(256, 256, beta, seed=seed)


def radial(cy=128, cx=128):
    yy, xx = np.mgrid[0:256, 0:256].astype(np.float32)
    return np.sqrt((yy - cy) ** 2 + (xx - cx) ** 2), np.arctan2(yy - cy, xx - cx)


def d_ring(seed, r0=88, w=7, partial=False):
    r, a = radial()
    n = cell_noise(seed)
    rr = r0 + (n - 0.5) * 10
    prof = np.exp(-((r - rr) / w) ** 2)
    alpha = prof * (0.55 + 0.45 * cell_noise(seed + 1, 1.2))
    alpha += (r < rr) * 0.07
    if partial:
        alpha *= p2.smoothstep(-0.4, 0.6, np.sin(a + 1.0))
    col = np.ones((256, 256, 3)) * p2.hex_rgb('#24110a')
    return col, np.clip(alpha * 0.75, 0, 1)


def d_blob(seed, r0, color, edge_color, alpha_in=0.5, alpha_edge=0.75, rough=26):
    r, a = radial()
    n = cell_noise(seed, 2.6)
    rr = r0 + (n - 0.5) * rough * 2
    inside = p2.smoothstep(2.0, -2.0, r - rr)
    edge = np.exp(-((r - rr + 3) / 4.0) ** 2)
    col = p2.blend(np.ones((256, 256, 3)) * p2.hex_rgb(color), p2.hex_rgb(edge_color), edge)
    alpha = inside * alpha_in + edge * alpha_edge * inside.clip(0.2, 1)
    alpha *= 0.85 + 0.3 * (cell_noise(seed + 3, 1.5) - 0.5)
    return col, np.clip(alpha, 0, 1)


def d_ink(seed):
    col, al = d_blob(seed, 46, '#140a06', '#05030a', 0.9, 0.3, 18)
    rng = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:256, 0:256].astype(np.float32)
    for _ in range(14):
        ang = rng.random() * 6.28
        d = 60 + rng.random() * 55
        cx, cy = 128 + math.cos(ang) * d, 128 + math.sin(ang) * d
        rad = 2 + rng.random() * 6
        al = np.maximum(al, p2.smoothstep(rad + 1, rad - 1, np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2)) * 0.9)
    # petit reflet
    hl = p2.smoothstep(14, 4, np.sqrt((xx - 112) ** 2 + (yy - 110) ** 2))
    col = p2.blend(col, p2.hex_rgb('#5a4a6a'), hl * 0.5)
    return col, al


def d_wax(seed, color, light):
    r, a = radial()
    n = cell_noise(seed, 2.8)
    rr = 70 + (n - 0.5) * 60
    inside = p2.smoothstep(1.5, -1.5, r - rr)
    # coulures en relief peintes : centre clair, bord sombre, ombre portée
    shade = p2.smoothstep(rr, rr * 0.3, r)
    col = p2.ramp(0.35 + shade * 0.55 + (cell_noise(seed + 2, 1.8) - 0.5) * 0.2, [color, light, '#fffbf0'])
    shadow = p2.smoothstep(rr + 8, rr, r) * (1 - inside)
    col = p2.blend(col, p2.hex_rgb('#1a0d06'), shadow)
    alpha = np.maximum(inside, shadow * 0.45)
    return col, alpha


def d_groove(seed, lines, width=7.0):
    """Entailles taillées au couteau : fond sombre, lèvre claire d'un côté."""
    yy, xx = np.mgrid[0:256, 0:256].astype(np.float32)
    col = np.zeros((256, 256, 3), np.float32)
    al = np.zeros((256, 256), np.float32)
    n = cell_noise(seed, 1.6)
    for (x0, y0, x1, y1, wmul) in lines:
        dx, dy = x1 - x0, y1 - y0
        L = math.hypot(dx, dy)
        ux, uy = dx / L, dy / L
        px, py = xx - x0, yy - y0
        t = (px * ux + py * uy) / L
        d = px * -uy + py * ux
        taper = np.clip(np.minimum(t, 1 - t) * 6, 0, 1)
        w = width * wmul * taper * (0.8 + 0.4 * n)
        inside = (np.abs(d) < w) & (t > 0) & (t < 1)
        dark = p2.smoothstep(w * 1.0, 0, np.abs(d)) * inside
        lip = (np.abs(d - w * 1.2) < w * 0.45) & (t > 0.02) & (t < 0.98) & (w > 0.5)
        c = p2.ramp(0.15 + 0.5 * (d / np.maximum(w, 0.01) * 0.5 + 0.5), ['#120804', '#3e2213', '#6b3f22'])
        col = np.where(inside[..., None], c, col)
        col = np.where(lip[..., None] & ~inside[..., None], p2.hex_rgb('#c08a4a'), col)
        al = np.maximum(al, np.maximum(inside * (0.6 + 0.4 * dark), lip * 0.55))
    return col, al


def d_scratches(seed):
    rng = np.random.default_rng(seed)
    lines = []
    for _ in range(7):
        x0, y0 = rng.random() * 120 + 20, rng.random() * 200 + 28
        ang = -0.4 + rng.random() * 0.8
        L = 80 + rng.random() * 120
        lines.append((x0, y0, x0 + math.cos(ang) * L, y0 + math.sin(ang) * L, 0.25 + rng.random() * 0.2))
    return d_groove(seed, lines, 6.0)


def d_crumbs(seed):
    rng = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:256, 0:256].astype(np.float32)
    col = np.zeros((256, 256, 3), np.float32)
    al = np.zeros((256, 256), np.float32)
    n = cell_noise(seed, 1.4)
    for _ in range(22):
        cx, cy = 128 + rng.normal() * 50, 128 + rng.normal() * 40
        rad = 3 + rng.random() ** 2 * 11
        d = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) + (n - 0.5) * rad
        inside = p2.smoothstep(rad, rad - 1.5, d)
        tone = p2.smoothstep(rad, 0, np.sqrt((xx - cx + rad * 0.3) ** 2 + (yy - cy + rad * 0.3) ** 2))
        c = p2.ramp(0.3 + tone * 0.6, ['#6e3a14', '#c08a4a', '#f0c98a'])
        shadow = p2.smoothstep(rad + 3, rad, np.sqrt((xx - cx - 2) ** 2 + (yy - cy - 2) ** 2)) * (1 - inside)
        col = np.where(inside[..., None] > 0.01, p2.blend(col, c, inside), col)
        col = p2.blend(col, p2.hex_rgb('#120804'), shadow * (al < 0.5))
        al = np.maximum(al, np.maximum(inside, shadow * 0.4))
    return col, al


def d_burn(seed):
    r, a = radial()
    n = cell_noise(seed, 2.2)
    rr = 80 + (n - 0.5) * 60
    t = np.clip(1 - r / rr, 0, 1)
    col = p2.ramp(t, ['#3e2213', '#1a0b04', '#0a0402'])
    al = p2.smoothstep(0, 0.5, t) * 0.8
    return col, al


def d_tally(seed):
    lines = [(70 + i * 26, 60, 72 + i * 26, 196, 0.55) for i in range(4)]
    lines.append((50, 170, 180, 80, 0.5))
    return d_groove(seed, lines, 7.0)


def build_decal_atlas():
    cells = [
        d_ring(11), d_ring(12, 80, 6, True), d_blob(13, 64, '#4a0e14', '#2a0508', 0.45, 0.6),
        d_ink(14), d_wax(15, '#8a6a3c', '#c9ab78'), d_wax(16, '#7a1c15', '#c9473c'),
        d_groove(17, [(30, 150, 226, 100, 1.0)], 8.0), d_scratches(18),
        d_crumbs(19), d_burn(20), d_tally(21), d_ring(22, 60, 5),
    ]
    S = 1024
    rgb = np.zeros((S, S, 3), np.float32)
    al = np.zeros((S, S), np.float32)
    for i, (c, a) in enumerate(cells):
        cx, cy = i % 4, i // 4
        rgb[cy * 256:(cy + 1) * 256, cx * 256:(cx + 1) * 256] = c
        al[cy * 256:(cy + 1) * 256, cx * 256:(cx + 1) * 256] = a
    # marges transparentes entre les cases
    for k in range(5):
        al[max(0, k * 256 - 2):k * 256 + 2, :] = 0
        al[:, max(0, k * 256 - 2):k * 256 + 2] = 0
    img = p2.to_blender_image('table_decals', rgb, al)
    p2.save_webp(img, os.path.join(cm.PREVIEWS, '_table_decals.webp'), 88)
    return img


# (case, x, z, taille, rotation) en repère Three
DECALS = [
    (0, 6.0, -0.2, 1.3, 0.3), (1, 8.7, -2.9, 1.2, 1.9), (11, 9.4, 1.8, 0.9, 0.0), (0, -6.6, 4.8, 1.2, 2.4),
    (2, 2.9, -6.7, 1.7, 0.7), (3, -2.9, -6.3, 1.3, 0.2), (4, 3.6, -3.7, 0.8, 0.0), (5, 5.7, -3.9, 0.6, 1.0),
    (6, -1.4, 6.8, 2.2, 0.15), (6, 11.8, 5.6, 1.6, -0.5), (7, -10.6, 6.2, 2.0, 0.2), (7, 3.4, 2.2, 1.6, 2.6),
    (8, 8.9, 0.4, 1.2, 0.0), (8, -12.0, 0.6, 0.9, 1.0), (9, -10.4, -4.0, 1.4, 0.0), (10, 12.6, 3.3, 1.2, 0.4),
    (2, -12.2, 4.6, 1.1, 2.0), (6, 12.9, -8.0, 1.4, 0.1), (4, -8.2, -3.2, 0.5, 0.6), (3, 11.2, -4.0, 0.7, 1.4),
]


def decal_mesh(img):
    verts, faces, uvs = [], [], []
    for (c, x, z, s, r) in DECALS:
        cx, cy = c % 4, c // 4
        u0, u1 = cx / 4 + 0.003, (cx + 1) / 4 - 0.003
        v0, v1 = 1 - (cy + 1) / 4 + 0.003, 1 - cy / 4 - 0.003
        cs, sn = math.cos(r), math.sin(r)
        base = len(verts)
        # coins (dx, dz) et UV : haut de la case vers -z
        for (dx, dz, u, v) in ((-1, 1, u0, v0), (1, 1, u1, v0), (1, -1, u1, v1), (-1, -1, u0, v1)):
            px, pz = dx * s / 2, dz * s / 2
            wx, wz = x + px * cs + pz * sn, z - px * sn + pz * cs
            verts.append(cm.V(wx, 0.008, wz))
            uvs.append((u, v))
        faces.append((base, base + 1, base + 2, base + 3))
    me = bpy.data.meshes.new('table_decals')
    me.from_pydata(verts, [], faces)
    uvl = me.uv_layers.new(name='UVMap')
    for p in me.polygons:
        for li in p.loop_indices:
            uvl.data[li].uv = uvs[me.loops[li].vertex_index]
    # normale vers le haut
    me.validate()
    for p in me.polygons:
        if p.normal.z < 0:
            p.flip()
    ob = bpy.data.objects.new('table_decals', me)
    bpy.context.scene.collection.objects.link(ob)
    m = bpy.data.materials.new('table_decals')
    try:
        m.use_nodes = True
    except Exception:
        pass
    nt = m.node_tree
    bs = nt.nodes.get('Principled BSDF')
    tx = nt.nodes.new('ShaderNodeTexImage')
    tx.image = img
    tx.extension = 'CLIP'
    nt.links.new(tx.outputs['Color'], bs.inputs['Base Color'])
    nt.links.new(tx.outputs['Alpha'], bs.inputs['Alpha'])
    bs.inputs['Roughness'].default_value = 0.6
    try:
        m.surface_render_method = 'BLENDED'
    except Exception:
        pass
    me.materials.append(m)
    return ob


# ------------------------------------------------------------------ assemblage
cm.finalize_parts()
rim_parts = [o for o in cm.PARTS]
atlas = cm.bake_atlas(rim_parts, 'table_rim_atlas', 1024, samples=24)
cm.swap_to_export(rim_parts, atlas, prefix='table_')
root = cm.make_empty('table', (0, 0, 0))
rim = cm.join_into(rim_parts, 'table_rim')
cm.place_under(rim, root, (0, 0, 0))
top = table_top()
cm.place_under(top, root, (0, 0, 0))
dec = decal_mesh(build_decal_atlas())
cm.place_under(dec, root, (0, 0, 0))
objs = cm.all_descendants(root)
out = os.path.join(cm.MODELS, 'table.glb')
cm.export_glb(out, objs, 80)
tris = cm.tri_count(objs)
print(f'[stats] table: {tris} triangles, {os.path.getsize(out) / 1024:.0f} Ko')


def lights():
    cm.point_light('_candle', (4.6, 2.5, -4.8), '#ffb35c', 600, 0.2)


cm.render_previews('table', (0, 0, 0), 9.0, extra_lights=lights, ground=None)
# vue d'ensemble à la vraie caméra du site
el = math.radians(42)
cam = cm.camera_look('_camfull', (0, 0.5 + math.sin(el) * 21, 0.8 + math.cos(el) * 21), (0, 0.5, 0.8), 35)
cm.render_to(cam, os.path.join(cm.PREVIEWS, 'table_full.png'), 1600, 900)
cm.manifest_update('models', 'table', status='done', tris=tris, bytes=os.path.getsize(out),
                   nodes={'table_top': "plateau (dessus à y=0), texture de planches répétable (8x4 blocs, UV planaires)",
                          'table_rim': "rebord biseauté en noyer + équerres de fer + 2 pieds à l'arrière",
                          'table_decals': "décalques peints (ronds de chope, taches, cire, entailles, miettes, brûlure), alpha blend à y=0.008"})
print('OK table')
