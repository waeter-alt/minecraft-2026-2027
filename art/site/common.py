"""Outils communs aux scripts bpy du site (lot A).

Usage : importé par build_chest.py, build_table.py, build_props.py, etc.
Tous les scripts se lancent avec
    blender -b --factory-startup --python <script> -- <args>

Conventions
- On modélise en repère Three.js (Y haut, Z vers la caméra) via les helpers
  ci-dessous ; la conversion vers Blender (Z haut) est faite ici :
  Three (x, y, z) -> Blender (x, -z, y). L'export glTF (export_yup=True)
  refait le chemin inverse.
- Chaque pièce est un objet maillé avec un matériau « peint » (procédural,
  Cycles) et une propriété 'node' : le nœud glTF auquel elle sera fusionnée.
- Pipeline d'un asset : build -> finalize_parts (modificateurs appliqués)
  -> bake_atlas (UV + cuisson Émission) -> swap vers matériaux d'export
  (Principled + atlas) -> join_nodes (un maillage par nœud, pivots en
  Empties) -> export_glb -> render_previews.
"""
import bpy
import bmesh
import math
import os
import sys
import json
import random
import shutil
from mathutils import Vector, Matrix, Euler

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, '..', '..'))
SITE = os.path.join(REPO, 'site')
ASSETS = os.path.join(SITE, 'assets')
MODELS = os.path.join(ASSETS, 'models')
PREVIEWS = os.path.join(HERE, 'previews')
MANIFEST = os.path.join(ASSETS, 'manifest.json')
# Copie optionnelle des aperçus (dossier de captures de la session)
SHOTS = os.environ.get('KODI_SHOTS', '')

for _d in (MODELS, PREVIEWS, os.path.join(ASSETS, 'bg'), os.path.join(ASSETS, 'ui')):
    os.makedirs(_d, exist_ok=True)


def script_args():
    return sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else []


# ---------------------------------------------------------------- palette
PAL = {
    'night':   ['#0d0704', '#140a06', '#1e0f08'],
    'walnut':  ['#2a160b', '#3e2213', '#6b3f22', '#8a5530', '#b9773f'],
    'oak':     ['#4a2812', '#7a4520', '#c07a3a', '#d9964f', '#f0b96e'],
    'gold':    ['#6e430b', '#b97a17', '#f2b636', '#ffd86b', '#fff3c4'],
    'iron':    ['#2b2e34', '#4a4f58', '#8d96a3', '#c9d1da', '#eef3f8'],
    'velvet':  ['#2e0810', '#4d0f18', '#8e1f2a', '#b8343e'],
    'wax':     ['#4e120d', '#7a1c15', '#a3271f', '#c9473c'],
    'parch':   ['#8a5a2b', '#c9a46a', '#e3c58d', '#f1dfb4', '#fbf1d6'],
    'ink':     ['#1f1208', '#3b2412', '#5a3a1c'],
    'inkred':  ['#6c1a14', '#8e2a1d', '#b8452f'],
    'arcane':  ['#3b1670', '#7c3aed', '#b46cf2', '#d9b3ff', '#f3e6ff'],
    'fey':     ['#0e4f4a', '#1f9e90', '#4fe3d0', '#a8fff2'],
    'emerald': ['#0b3a1c', '#17562c', '#2f8f4e', '#5fcf7c', '#c9ffd8'],
    # rampes complémentaires (dérivées des précédentes)
    'leather': ['#24110a', '#3b1d0e', '#5e3018', '#7f4a26', '#a0673a'],
    'darkwood': ['#1a0d06', '#2a160b', '#3e2213', '#5a341b', '#7a4a28'],
    'bone':    ['#6e5a3e', '#a8936d', '#d8cba8', '#efe7d4', '#fffaf0'],
    'pink':    ['#7a3a3a', '#b85f5f', '#e08a84', '#f4b2a8'],
    'clay':    ['#3a1a0c', '#6b3219', '#9c4e2a', '#c06a3c', '#de9461'],
    'candle':  ['#8a6a3c', '#c9ab78', '#ece0bd', '#f8f0da', '#fffbf0'],
    'red':     ['#2e0810', '#5a1218', '#9e2228', '#c8403a', '#e8705a'],
    'blue':    ['#0a1030', '#16224e', '#24387a', '#3a56a8', '#6a88d8'],
    'fur':     ['#4a1e08', '#8a3c12', '#d9823a', '#f0a656', '#ffd59a'],
    'stone':   ['#1c1714', '#2e2621', '#4a3e35', '#6b5c4e', '#8f7d6a'],
    'foam':    ['#b89a6a', '#e0cba0', '#f6ecd2', '#fffaf0', '#ffffff'],
    'potred':  ['#3a0508', '#7a0e14', '#d0242c', '#ff5a4a', '#ffc0a0'],
    'potblue': ['#04143a', '#0c3a8a', '#2a7cf0', '#7ac0ff', '#d8f0ff'],
    'amber':   ['#5a2a06', '#a65a10', '#e89a30', '#ffc46b', '#fff0c0'],
    'glass':   ['#4a5a5a', '#7a9090', '#b8d0cc', '#e0f0ec', '#ffffff'],
    'sand':    ['#7a5428', '#b8863e', '#e0b86a', '#f0d494', '#fff0c8'],
    'plaster': ['#4a3826', '#7a6448', '#a88e68', '#c9b088', '#e2cca2'],
    'copper':  ['#3a160a', '#7a3416', '#b8622e', '#e09058', '#ffc89a'],
    'cheese':  ['#6e4a10', '#b8861e', '#e8b840', '#f6d670', '#fff0b0'],
    'green':   ['#0a1e10', '#163a20', '#2a5e34', '#4a8a50', '#80c080'],
    'bottle':  ['#0a1a10', '#123a22', '#1f6a3a', '#3fa060', '#a0e0b0'],
}


def srgb_to_lin(c):
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def hexc(h, a=1.0):
    h = h.lstrip('#')
    r, g, b = (int(h[i:i + 2], 16) / 255 for i in (0, 2, 4))
    return (srgb_to_lin(r), srgb_to_lin(g), srgb_to_lin(b), a)


# ---------------------------------------------------------------- scène
def reset_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    for c in list(bpy.data.collections):
        bpy.data.collections.remove(c)


def enable_gpu(scene=None):
    scene = scene or bpy.context.scene
    scene.render.engine = 'CYCLES'
    try:
        prefs = bpy.context.preferences.addons['cycles'].preferences
        for t in ('OPTIX', 'CUDA'):
            try:
                prefs.compute_device_type = t
                prefs.get_devices()
                ok = False
                for d in prefs.devices:
                    d.use = d.type == t
                    ok = ok or d.use
                if ok:
                    scene.cycles.device = 'GPU'
                    return t
            except Exception:
                continue
    except Exception:
        pass
    scene.cycles.device = 'CPU'
    return 'CPU'


# ---------------------------------------------------------------- repère
C3 = Matrix(((1, 0, 0), (0, 0, -1), (0, 1, 0)))  # Three -> Blender


def V(x, y, z):
    """Point Three.js -> Blender."""
    return Vector((x, -z, y))


def rot3(r):
    if r is None:
        return Matrix.Identity(3)
    if isinstance(r, Matrix):
        return r
    rx, ry, rz = r
    # ordre : Z puis X puis Y (le Y final = rotation à plat sur la table)
    return Matrix.Rotation(ry, 3, 'Y') @ Matrix.Rotation(rx, 3, 'X') @ Matrix.Rotation(rz, 3, 'Z')


RNG = random.Random(7)


def jit(a):
    return (RNG.random() * 2 - 1) * a


# ---------------------------------------------------------------- primitives (repère local Three)
def prim_box(sx, sy, sz):
    x, y, z = sx / 2, sy / 2, sz / 2
    v = [(-x, -y, -z), (x, -y, -z), (x, y, -z), (-x, y, -z),
         (-x, -y, z), (x, -y, z), (x, y, z), (-x, y, z)]
    f = [(0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (2, 3, 7, 6), (1, 2, 6, 5), (0, 4, 7, 3)]
    return v, f


def prim_cyl(r, h, segs=12, r2=None, axis='y', cap=True, phase=None):
    """Cylindre (ou tronc de cône si r2) centré, axe Y local par défaut."""
    r2 = r if r2 is None else r2
    phase = (math.pi / segs) if phase is None else phase
    v, f = [], []
    for i in range(segs):
        a = phase + i / segs * math.tau
        v.append((math.cos(a) * r, -h / 2, math.sin(a) * r))
    for i in range(segs):
        a = phase + i / segs * math.tau
        v.append((math.cos(a) * r2, h / 2, math.sin(a) * r2))
    for i in range(segs):
        j = (i + 1) % segs
        f.append((i, j, segs + j, segs + i))
    if cap:
        f.append(tuple(range(segs)))
        f.append(tuple(range(2 * segs - 1, segs - 1, -1)))
    return _axis(v, axis), f


def prim_lathe(profile, segs=12, phase=None, close_bottom=True, close_top=True):
    """Révolution autour de Y d'un profil [(r, y), ...] du bas vers le haut."""
    phase = (math.pi / segs) if phase is None else phase
    v, f = [], []
    n = len(profile)
    for (r, y) in profile:
        for i in range(segs):
            a = phase + i / segs * math.tau
            v.append((math.cos(a) * r, y, math.sin(a) * r))
    for k in range(n - 1):
        for i in range(segs):
            j = (i + 1) % segs
            a, b = k * segs + i, k * segs + j
            f.append((a, b, b + segs, a + segs))
    if close_bottom and profile[0][0] > 1e-5:
        f.append(tuple(range(segs)))
    if close_top and profile[-1][0] > 1e-5:
        f.append(tuple(range(n * segs - 1, (n - 1) * segs - 1, -1)))
    return v, f


def _axis(v, axis):
    if axis == 'y':
        return v
    if axis == 'x':
        return [(y, -x, z) for (x, y, z) in v]
    if axis == 'z':
        return [(x, z, -y) for (x, y, z) in v]
    return v


def prim_extrude(poly, depth, axis='z'):
    """Prisme d'un polygone 2D (x, y) extrudé sur 'depth' le long de Z local."""
    n = len(poly)
    v = [(x, y, -depth / 2) for x, y in poly] + [(x, y, depth / 2) for x, y in poly]
    f = [tuple(range(n - 1, -1, -1)), tuple(range(n, 2 * n))]
    for i in range(n):
        j = (i + 1) % n
        f.append((i, j, n + j, n + i))
    if axis == 'y':
        v = [(x, z, -y) for (x, y, z) in v]
    elif axis == 'x':
        v = [(z, y, -x) for (x, y, z) in v]
    return v, f


def prim_ring_profile(outer_fn, r_in, samples, thick):
    """Anneau plat (plan XY, épaisseur selon Z) : contour extérieur r=outer_fn(a), trou r_in."""
    v, f = [], []
    n = samples
    # indices : o_back i, o_front n+i, i_back 2n+i, i_front 3n+i
    for zz in (-thick / 2, thick / 2):
        for i in range(n):
            a = i / n * math.tau
            ro = outer_fn(a)
            v.append((math.cos(a) * ro, math.sin(a) * ro, zz))
    for zz in (-thick / 2, thick / 2):
        for i in range(n):
            a = i / n * math.tau
            v.append((math.cos(a) * r_in, math.sin(a) * r_in, zz))
    for i in range(n):
        j = (i + 1) % n
        ob, of, ib, inf = i, n + i, 2 * n + i, 3 * n + i
        obj, ofj, ibj, infj = j, n + j, 2 * n + j, 3 * n + j
        f.append((of, ofj, infj, inf))      # face avant
        f.append((ob, ib, ibj, obj))        # face arrière
        f.append((ob, obj, ofj, of))        # flanc extérieur
        f.append((ib, inf, infj, ibj))      # flanc intérieur
    return v, f


def prim_grid(sx, sz, nx, nz, hfn=None):
    """Grille horizontale (plan XZ, normale +Y), hauteur hfn(u, v) en option (u, v dans [0,1])."""
    v, f = [], []
    for j in range(nz + 1):
        for i in range(nx + 1):
            u, w = i / nx, j / nz
            y = hfn(u, w) if hfn else 0.0
            v.append(((u - 0.5) * sx, y, (w - 0.5) * sz))
    for j in range(nz):
        for i in range(nx):
            a = j * (nx + 1) + i
            f.append((a, a + nx + 1, a + nx + 2, a + 1))
    return v, f


def prim_icosphere_like(r, rings=4, segs=8):
    prof = []
    for k in range(rings + 1):
        t = -math.pi / 2 + k / rings * math.pi
        prof.append((max(math.cos(t) * r, 0.0), math.sin(t) * r))
    prof[0] = (0.0, -r)
    prof[-1] = (0.0, r)
    return prim_lathe_closed(prof, segs)


def prim_lathe_closed(profile, segs):
    """Révolution avec pôles (r=0 aux extrémités)."""
    inner = profile[1:-1]
    v, f = [], []
    phase = math.pi / segs
    for (r, y) in inner:
        for i in range(segs):
            a = phase + i / segs * math.tau
            v.append((math.cos(a) * r, y, math.sin(a) * r))
    n = len(inner)
    for k in range(n - 1):
        for i in range(segs):
            j = (i + 1) % segs
            a, b = k * segs + i, k * segs + j
            f.append((a, b, b + segs, a + segs))
    bot = len(v)
    v.append((0, profile[0][1], 0))
    top = len(v)
    v.append((0, profile[-1][1], 0))
    for i in range(segs):
        j = (i + 1) % segs
        f.append((bot, j, i))
        f.append((top, (n - 1) * segs + i, (n - 1) * segs + j))
    return v, f


# ---------------------------------------------------------------- objets
PARTS = []


def make_part(name, vf, paint, pos=(0, 0, 0), rot=None, node='root', bevel=0.0, seg=2,
              smooth=None, angle=40, plank=None, props=None, scale=None, flat=False, recalc=True):
    """Crée une pièce. vf = (verts, faces) en repère local Three.
    plank = (axe_travers, axe_long) en repère local Three (vecteurs) pour le bois peint.
    """
    verts, faces = vf
    R = rot3(rot)
    S = Matrix.Diagonal(Vector(scale)) if scale else Matrix.Identity(3)
    M = C3 @ R @ S
    me = bpy.data.meshes.new(name)
    me.from_pydata([M @ Vector(p) for p in verts], [], faces)
    me.validate(clean_customdata=False)
    bm = bmesh.new()
    bm.from_mesh(me)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-5)
    bmesh.ops.dissolve_degenerate(bm, dist=1e-6, edges=bm.edges)
    if recalc:
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(me)
    bm.free()
    ob = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(ob)
    ob.location = V(*pos)
    ob['node'] = node
    ob['rnd'] = RNG.random()
    ob['paint'] = paint
    mat = get_paint(paint)
    me.materials.append(mat)
    # sens des planches / fibres
    if plank:
        a, l = plank
    else:
        # par défaut : fibres le long de la plus grande dimension
        xs = [p[0] for p in verts]; ys = [p[1] for p in verts]; zs = [p[2] for p in verts]
        ext = [max(xs) - min(xs), max(ys) - min(ys), max(zs) - min(zs)]
        order = sorted(range(3), key=lambda i: -ext[i])
        axes = [(1, 0, 0), (0, 1, 0), (0, 0, 1)]
        l = axes[order[0]]
        a = axes[order[1]]
    aw = (C3 @ R @ Vector(a)).normalized()
    lw = (C3 @ R @ Vector(l)).normalized()
    # décalage : les planches partent du bord de la pièce
    pa = [Vector(p).dot(Vector(a).normalized()) for p in verts]
    span = max(pa) - min(pa)
    n = max(1, round(span * 4))
    ob['pk_a'] = list(aw)
    ob['pk_l'] = list(lw)
    ob['pk_o'] = -min(pa)
    ob['pk_d'] = n / span if span > 1e-4 else 4.0
    if props:
        for k, v in props.items():
            ob[k] = v
    if smooth is None:
        smooth = bevel > 0
    if smooth:
        for p in me.polygons:
            p.use_smooth = True
    if bevel > 0:
        md = ob.modifiers.new('bevel', 'BEVEL')
        md.width = bevel
        md.segments = seg
        md.limit_method = 'ANGLE'
        md.angle_limit = math.radians(angle)
        md.use_clamp_overlap = True
        md.harden_normals = True
        md.miter_outer = 'MITER_ARC'
    elif flat:
        for p in me.polygons:
            p.use_smooth = False
    PARTS.append(ob)
    return ob


def box(name, size, pos, paint, rot=None, node='root', bevel=0.05, seg=None, plank=None, props=None):
    if seg is None:
        seg = 2 if bevel >= 0.04 else 1   # petites pièces : un chanfrein suffit
    return make_part(name, prim_box(*size), paint, pos, rot, node, bevel, seg, plank=plank, props=props)


def cyl(name, r, h, pos, paint, segs=12, axis='y', rot=None, node='root', bevel=0.03, seg=1, r2=None,
        props=None, angle=40):
    return make_part(name, prim_cyl(r, h, segs, r2=r2, axis=axis), paint, pos, rot, node, bevel, seg,
                     props=props, angle=angle)


# ---------------------------------------------------------------- matériaux peints (cuisson)
class NB:
    """Petit constructeur de graphes de nœuds."""

    def __init__(self, mat):
        self.nt = mat.node_tree
        self.nt.nodes.clear()

    def n(self, t, inputs=None, **props):
        node = self.nt.nodes.new(t)
        for k, v in props.items():
            setattr(node, k, v)
        for k, v in (inputs or {}).items():
            self.set(node.inputs[k], v)
        return node

    def set(self, sock, v):
        if isinstance(v, bpy.types.NodeSocket):
            self.nt.links.new(v, sock)
        elif isinstance(v, (tuple, list)) and len(v) == 3 and sock.type == 'RGBA':
            sock.default_value = (*v, 1.0)
        else:
            sock.default_value = v

    def math(self, op, a, b=0.0, c=None, clamp=False):
        nd = self.n('ShaderNodeMath', operation=op, use_clamp=clamp)
        self.set(nd.inputs[0], a)
        self.set(nd.inputs[1], b)
        if c is not None:
            self.set(nd.inputs[2], c)
        return nd.outputs[0]

    def vmath(self, op, a, b=None, s=None):
        nd = self.n('ShaderNodeVectorMath', operation=op)
        self.set(nd.inputs[0], a)
        if b is not None:
            self.set(nd.inputs[1], b)
        if s is not None:
            self.set(nd.inputs['Scale'], s)
        return nd.outputs['Value'] if op in ('DOT_PRODUCT', 'LENGTH', 'DISTANCE') else nd.outputs['Vector']

    def mix(self, fac, a, b, blend='MIX', clamp=True):
        nd = self.n('ShaderNodeMixRGB', blend_type=blend, use_clamp=clamp)
        self.set(nd.inputs['Fac'], fac)
        self.set(nd.inputs['Color1'], a)
        self.set(nd.inputs['Color2'], b)
        return nd.outputs['Color']

    def ramp(self, fac, stops, interp='LINEAR'):
        nd = self.n('ShaderNodeValToRGB')
        cr = nd.color_ramp
        cr.interpolation = interp
        while len(cr.elements) > 1:
            cr.elements.remove(cr.elements[-1])
        for i, (p, c) in enumerate(stops):
            e = cr.elements[0] if i == 0 else cr.elements.new(p)
            e.position = p
            e.color = hexc(c) if isinstance(c, str) else c
        self.set(nd.inputs['Fac'], fac)
        return nd.outputs['Color']

    def maprange(self, v, a, b, c=0.0, d=1.0, clamp=True):
        nd = self.n('ShaderNodeMapRange', clamp=clamp)
        self.set(nd.inputs['Value'], v)
        nd.inputs['From Min'].default_value = a
        nd.inputs['From Max'].default_value = b
        nd.inputs['To Min'].default_value = c
        nd.inputs['To Max'].default_value = d
        return nd.outputs['Result']

    def noise(self, vec, scale, detail=2.0, rough=0.55, dist=0.0, dims='3D'):
        nd = self.n('ShaderNodeTexNoise', noise_dimensions=dims)
        if vec is not None:
            self.set(nd.inputs['Vector'], vec)
        nd.inputs['Scale'].default_value = scale
        nd.inputs['Detail'].default_value = detail
        nd.inputs['Roughness'].default_value = rough
        nd.inputs['Distortion'].default_value = dist
        return nd.outputs['Fac']

    def white(self, v, dims='1D'):
        nd = self.n('ShaderNodeTexWhiteNoise', noise_dimensions=dims)
        self.set(nd.inputs['W' if dims == '1D' else 'Vector'], v)
        return nd.outputs['Value']

    def wave(self, vec, scale, dist, detail=2.0, kind='BANDS', direction='X', profile='SIN', dscale=1.0):
        nd = self.n('ShaderNodeTexWave', wave_type=kind, wave_profile=profile)
        if kind == 'BANDS':
            nd.bands_direction = direction
        else:
            nd.rings_direction = direction if direction in ('X', 'Y', 'Z') else 'SPHERICAL'
        self.set(nd.inputs['Vector'], vec)
        nd.inputs['Scale'].default_value = scale
        nd.inputs['Distortion'].default_value = dist
        nd.inputs['Detail'].default_value = detail
        nd.inputs['Detail Scale'].default_value = dscale
        return nd.outputs['Fac']

    def attr(self, name, out='Fac'):
        # attributs écrits sur le maillage (cuisson sur une copie fusionnée de toutes les pièces)
        nd = self.n('ShaderNodeAttribute', attribute_type='GEOMETRY', attribute_name=name)
        return nd.outputs[out]

    def combine(self, x, y, z):
        nd = self.n('ShaderNodeCombineXYZ')
        self.set(nd.inputs[0], x)
        self.set(nd.inputs[1], y)
        self.set(nd.inputs[2], z)
        return nd.outputs[0]

    def sep(self, v):
        nd = self.n('ShaderNodeSeparateXYZ')
        self.set(nd.inputs[0], v)
        return nd.outputs

    def gray(self, v):
        return self.combine(v, v, v)

    def scale_col(self, col, s):
        return self.vmath('SCALE', col, s=s)


def palette_stops(name, lo=0.0, hi=1.0):
    p = PAL[name]
    n = len(p)
    return [(lo + (hi - lo) * i / (n - 1), c) for i, c in enumerate(p)]


# Recettes : kind + réglages de finition.
#   ao   : force de l'assombrissement des creux (AO 0,2)
#   edge : (couleur, force, distance) éclaircissement des arêtes
#   top  : éclaircissement des faces tournées vers le haut
PAINTS = {
    'wood_oak':     dict(kind='wood', ramp='oak', ao=0.55, edge=('#f0b96e', 0.7, 0.05), top=0.14, grain=0.30),
    'wood_oak_in':  dict(kind='wood', ramp='oak', ao=0.65, edge=('#d9964f', 0.35, 0.05), top=0.08, grain=0.25, dark=0.78),
    'wood_walnut':  dict(kind='wood', ramp='walnut', ao=0.55, edge=('#b9773f', 0.55, 0.05), top=0.12, grain=0.32),
    'wood_dark':    dict(kind='wood', ramp='darkwood', ao=0.5, edge=('#8a5530', 0.55, 0.05), top=0.12, grain=0.3),
    'gold':         dict(kind='metal', ramp='gold', ao=0.6, edge=('#fff3c4', 0.95, 0.035), top=0.15, chisel=0.0),
    'gold_chisel':  dict(kind='metal', ramp='gold', ao=0.6, edge=('#fff3c4', 0.95, 0.035), top=0.15, chisel=0.55),
    'iron':         dict(kind='metal', ramp='iron', ao=0.6, edge=('#c9d1da', 0.75, 0.03), top=0.12, shift=-0.22, scratch=0.5),
    'iron_dark':    dict(kind='metal', ramp='iron', ao=0.6, edge=('#8d96a3', 0.7, 0.03), top=0.10, shift=-0.38, scratch=0.35),
    'steel':        dict(kind='metal', ramp='iron', ao=0.4, edge=('#eef3f8', 0.9, 0.03), top=0.18, shift=0.05, scratch=0.6),
    'velvet':       dict(kind='cloth', ramp='velvet', ao=0.75, edge=('#b8343e', 0.45, 0.06), top=0.10, folds=1.0),
    'wax':          dict(kind='plain', ramp='wax', ao=0.5, edge=('#c9473c', 0.6, 0.03), top=0.15, nscale=5),
    'paper':        dict(kind='paper', ramp='parch', ao=0.5, edge=('#8a5a2b', 0.55, 0.05), top=0.08),
    'leather':      dict(kind='plain', ramp='leather', ao=0.6, edge=('#a0673a', 0.6, 0.04), top=0.12, nscale=9, crack=0.5),
    'leather_red':  dict(kind='plain', ramp='red', ao=0.6, edge=('#e8705a', 0.5, 0.04), top=0.12, nscale=9, crack=0.4, shift=-0.12),
    'bone':         dict(kind='plain', ramp='bone', ao=0.55, edge=('#fffaf0', 0.6, 0.03), top=0.12, nscale=6),
    'clay':         dict(kind='plain', ramp='clay', ao=0.6, edge=('#de9461', 0.55, 0.04), top=0.12, nscale=7),
    'candle':       dict(kind='plain', ramp='candle', ao=0.45, edge=('#fffbf0', 0.4, 0.03), top=0.12, nscale=4, drip=1.0),
    'ribbon_red':   dict(kind='cloth', ramp='red', ao=0.6, edge=('#e8705a', 0.5, 0.03), top=0.12, folds=0.5),
    'cloth_red':    dict(kind='cloth', ramp='red', ao=0.6, edge=('#e8705a', 0.4, 0.04), top=0.10, folds=0.6),
    'cloth_blue':   dict(kind='cloth', ramp='blue', ao=0.6, edge=('#6a88d8', 0.4, 0.04), top=0.10, folds=0.6),
    'foam':         dict(kind='plain', ramp='foam', ao=0.45, edge=('#ffffff', 0.5, 0.05), top=0.12, nscale=14),
    'fur':          dict(kind='fur', ramp='fur', ao=0.55, edge=('#ffd59a', 0.45, 0.04), top=0.14),
    'cat_pink':     dict(kind='plain', ramp='pink', ao=0.5, edge=('#f4b2a8', 0.4, 0.02), top=0.14, nscale=6),
    'fur_white':    dict(kind='plain', ramp='bone', ao=0.5, edge=('#ffffff', 0.4, 0.04), top=0.14, nscale=12, shift=0.1),
    'stone':        dict(kind='plain', ramp='stone', ao=0.6, edge=('#8f7d6a', 0.5, 0.05), top=0.1, nscale=6),
    'ink':          dict(kind='plain', ramp='ink', ao=0.4, edge=('#5a3a1c', 0.4, 0.02), top=0.15, nscale=6),
    'sand':         dict(kind='plain', ramp='sand', ao=0.4, edge=('#fff0c8', 0.3, 0.03), top=0.15, nscale=30),
    # émissifs (gemmes, runes, liquides, champignons)
    'gem':          dict(kind='glow', ramp='arcane', ao=0.2, edge=('#f3e6ff', 0.45, 0.03), top=0.12, facet=1.0, shift=-0.16),
    'seal_runes':   dict(kind='glow', ramp='arcane', ao=0.0, edge=('#d9b3ff', 0.2, 0.01), top=0.05, shift=-0.12),
    'gem_green':    dict(kind='glow', ramp='emerald', ao=0.2, edge=('#c9ffd8', 0.7, 0.03), top=0.2, facet=1.0),
    'gem_red':      dict(kind='glow', ramp='potred', ao=0.2, edge=('#ffc0a0', 0.7, 0.03), top=0.2, facet=1.0),
    'liquid_red':   dict(kind='glow', ramp='potred', ao=0.1, edge=('#ffc0a0', 0.4, 0.03), top=0.25),
    'liquid_blue':  dict(kind='glow', ramp='potblue', ao=0.1, edge=('#d8f0ff', 0.4, 0.03), top=0.25),
    'liquid_violet': dict(kind='glow', ramp='arcane', ao=0.1, edge=('#f3e6ff', 0.4, 0.03), top=0.25),
    'cap_cyan':     dict(kind='glow', ramp='fey', ao=0.3, edge=('#a8fff2', 0.6, 0.04), top=0.25, spots=1.0),
    'cap_violet':   dict(kind='glow', ramp='arcane', ao=0.3, edge=('#f3e6ff', 0.6, 0.04), top=0.25, spots=1.0),
    'glass_amber':  dict(kind='glow', ramp='amber', ao=0.1, edge=('#fff0c0', 0.6, 0.03), top=0.2),
    'glass':        dict(kind='plain', ramp='glass', ao=0.1, edge=('#ffffff', 0.7, 0.03), top=0.2, nscale=3),
    'plaster':      dict(kind='plain', ramp='plaster', ao=0.6, edge=('#e2cca2', 0.3, 0.05), top=0.05, nscale=3),
    'copper':       dict(kind='metal', ramp='copper', ao=0.6, edge=('#ffc89a', 0.8, 0.03), top=0.15),
    'cheese':       dict(kind='plain', ramp='cheese', ao=0.5, edge=('#fff0b0', 0.5, 0.04), top=0.15, nscale=8),
    'book_green':   dict(kind='plain', ramp='green', ao=0.6, edge=('#c9a46a', 0.6, 0.03), top=0.1, nscale=9),
    'bottle':       dict(kind='glow', ramp='bottle', ao=0.3, edge=('#a0e0b0', 0.6, 0.03), top=0.2, facet=0.6, shift=-0.2),
    'ember':        dict(kind='glow', ramp='amber', ao=0.0, edge=('#fff0c0', 0.3, 0.03), top=0.0, shift=-0.1),
    'flame':        dict(kind='glow', ramp='amber', ao=0.0, edge=('#fff0c0', 0.2, 0.02), top=0.0, shift=0.25),
}

# Matériaux d'export : (rugosité, métal, émissif)
#   émissif : None, 'atlas:<force>' (atlas comme couleur émise), ou ('#hex', force)
EXPORT = {
    'wood': (0.75, 0.0, None),
    'metal_gold': (0.32, 0.85, ('#3a2400', 0.3)),
    'metal_iron': (0.45, 0.7, None),
    'metal_steel': (0.3, 0.8, None),
    'cloth': (0.95, 0.0, None),
    'paper': (0.9, 0.0, None),
    'wax': (0.45, 0.0, None),
    'plain': (0.7, 0.0, None),
    'bone': (0.55, 0.0, None),
    'glow': (0.2, 0.0, 'atlas:2.0'),
    'glass': (0.1, 0.0, None),
}

EXPORT_OF = {
    'gold': 'metal_gold', 'gold_chisel': 'metal_gold', 'iron': 'metal_iron', 'iron_dark': 'metal_iron',
    'steel': 'metal_steel', 'copper': 'metal_gold', 'plaster': 'plain', 'cheese': 'plain', 'velvet': 'cloth', 'ribbon_red': 'cloth', 'cloth_red': 'cloth', 'cloth_blue': 'cloth',
    'paper': 'paper', 'wax': 'wax', 'candle': 'wax', 'bone': 'bone', 'fur': 'cloth', 'fur_white': 'cloth',
    'glass_amber': 'glass', 'glass': 'glass', 'foam': 'plain',
}
GLOW_STRENGTH = {'bottle': 0.25, 'ember': 4.0, 'gem': 2.0, 'seal_runes': 1.8, 'gem_green': 2.0, 'gem_red': 2.0, 'liquid_red': 1.6, 'liquid_blue': 1.6,
                 'liquid_violet': 1.8, 'cap_cyan': 2.0, 'cap_violet': 2.0, 'flame': 3.0}
ALPHA = {'glass_amber': 0.42, 'glass': 0.3}


def export_class(paint):
    if paint in EXPORT_OF:
        return EXPORT_OF[paint]
    k = PAINTS[paint]['kind']
    return {'wood': 'wood', 'metal': 'metal_iron', 'cloth': 'cloth', 'paper': 'paper', 'glow': 'glow',
            'plain': 'plain', 'fur': 'cloth'}[k]


LIT = False   # True : matériaux peints rendus directement (décor), sans cuisson


def get_paint(key):
    name = ('lit_' if LIT else 'paint_') + key
    m = bpy.data.materials.get(name)
    if m:
        return m
    m = bpy.data.materials.new(name)
    try:
        m.use_nodes = True
    except Exception:
        pass
    build_paint(m, PAINTS[key], LIT, key)
    return m


def build_paint(mat, P, lit=False, key=None):
    g = NB(mat)
    tc = g.n('ShaderNodeTexCoord')
    geo = g.n('ShaderNodeNewGeometry')
    Pv = tc.outputs['Object']
    rnd = g.attr('rnd')
    kind = P['kind']
    shift = P.get('shift', 0.0)
    ramp = palette_stops(P['ramp'])
    Nz = g.sep(geo.outputs['Normal'])[2]
    up = g.math('MAXIMUM', Nz, 0.0)

    if kind == 'wood':
        a_vec = g.attr('pk_a', 'Vector')
        l_vec = g.attr('pk_l', 'Vector')
        a = g.math('ADD', g.vmath('DOT_PRODUCT', Pv, a_vec), g.attr('pk_o'))
        c = g.math('MULTIPLY', a, g.attr('pk_d'))
        i = g.math('FLOOR', c)
        f = g.math('FRACT', c)
        l = g.vmath('DOT_PRODUCT', Pv, l_vec)
        r1 = g.white(g.math('ADD', i, g.math('MULTIPLY', rnd, 37.0)))
        segc = g.math('DIVIDE', g.math('ADD', l, g.math('MULTIPLY', r1, 3.1)), 1.7)
        segi = g.math('FLOOR', segc)
        segf = g.math('FRACT', segc)
        r2 = g.white(g.math('ADD', g.math('MULTIPLY', i, 13.7), g.math('MULTIPLY', segi, 5.3)))
        pr = g.math('ADD', g.math('MULTIPLY', r1, 0.6), g.math('MULTIPLY', r2, 0.4))
        gv = g.combine(g.math('MULTIPLY', a, 1.0), g.math('MULTIPLY', l, 0.12), g.math('MULTIPLY', pr, 7.0))
        grain = g.wave(gv, 11.0, 7.0, detail=3.0, direction='X', dscale=1.2)
        fine = g.noise(g.combine(g.math('MULTIPLY', a, 40.0), g.math('MULTIPLY', l, 2.0), pr), 1.0, 3.0, 0.6)
        mott = g.noise(Pv, 2.5, 2.0, 0.5)
        t = g.math('ADD', 0.47 + shift, g.math('MULTIPLY', g.math('SUBTRACT', pr, 0.5), 0.42))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', grain, 0.5), P.get('grain', 0.3)))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', fine, 0.5), 0.18))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', mott, 0.5), 0.16))
        col = g.ramp(t, ramp)
        # creux entre planches + biseau peint de chaque planche
        gap = g.math('MAXIMUM', g.maprange(f, 0.0, 0.07, 1.0, 0.0), g.maprange(f, 0.95, 1.0, 0.0, 1.0))
        endj = g.maprange(segf, 0.0, 0.018, 1.0, 0.0)
        endj = g.math('MULTIPLY', endj, g.maprange(l, -99, 99, 1, 1))
        gapall = g.math('MAXIMUM', gap, endj)
        hl = g.math('MULTIPLY', g.maprange(f, 0.07, 0.2, 1.0, 0.0), 0.12)
        col = g.scale_col(col, g.math('ADD', 1.0, hl))
        col = g.mix(g.math('MULTIPLY', gapall, 0.72), col, PAL_lin('darkwood', 0) if P['ramp'] != 'oak' else hexc('#2a160b'))
        # nœuds du bois, rares
        vor = g.n('ShaderNodeTexVoronoi', feature='F1')
        g.set(vor.inputs['Vector'], g.combine(g.math('MULTIPLY', l, 0.5), g.math('MULTIPLY', a, 2.2), g.math('MULTIPLY', rnd, 9.0)))
        vor.inputs['Scale'].default_value = 1.3
        knot = g.maprange(vor.outputs['Distance'], 0.03, 0.09, 1.0, 0.0)
        ring = g.math('MULTIPLY', g.maprange(vor.outputs['Distance'], 0.09, 0.16, 1.0, 0.0), 0.35)
        col = g.mix(g.math('MULTIPLY', g.math('MAXIMUM', knot, ring), 0.6), col, hexc(PAL[P['ramp']][0]))
        if P.get('dark'):
            col = g.scale_col(col, P['dark'])
    elif kind == 'metal':
        n1 = g.noise(Pv, 5.0, 3.0, 0.6)
        n2 = g.noise(g.vmath('MULTIPLY', Pv, (1.0, 1.0, 9.0)), 6.0, 2.0, 0.5)
        t = g.math('ADD', 0.52 + shift, g.math('MULTIPLY', g.math('SUBTRACT', n1, 0.5), 0.35))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', n2, 0.5), 0.12))
        t = g.math('ADD', t, g.math('MULTIPLY', up, 0.14))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', rnd, 0.5), 0.08))
        col = g.ramp(t, ramp)
        if P.get('chisel'):
            w = g.wave(Pv, 7.0, 3.0, detail=1.0, kind='RINGS', direction='SPHERICAL', profile='SIN')
            lines = g.maprange(w, 0.0, 0.18, 1.0, 0.0)
            col = g.mix(g.math('MULTIPLY', lines, P['chisel']), col, hexc(PAL['gold'][1]))
            dots = g.n('ShaderNodeTexVoronoi', feature='F1')
            g.set(dots.inputs['Vector'], Pv)
            dots.inputs['Scale'].default_value = 14.0
            sp = g.maprange(dots.outputs['Distance'], 0.05, 0.12, 1.0, 0.0)
            col = g.mix(g.math('MULTIPLY', sp, 0.45 * P['chisel']), col, hexc(PAL['gold'][4]))
        if P.get('scratch'):
            sw = g.wave(g.vmath('MULTIPLY', Pv, (3.0, 1.0, 1.0)), 14.0, 12.0, detail=2.0, direction='Y')
            sc = g.maprange(sw, 0.94, 1.0, 0.0, 1.0)
            col = g.mix(g.math('MULTIPLY', sc, P['scratch']), col, hexc(PAL[P['ramp']][3]))
    elif kind == 'cloth':
        n1 = g.noise(Pv, 3.0, 2.0, 0.5)
        fold = g.wave(g.vmath('MULTIPLY', Pv, (1.0, 1.6, 1.0)), 2.2, 5.0, detail=2.0, direction='X', profile='SIN')
        t = g.math('ADD', 0.30 + shift, g.math('MULTIPLY', fold, 0.42 * P.get('folds', 1.0)))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', n1, 0.5), 0.25))
        t = g.math('ADD', t, g.math('MULTIPLY', up, 0.12))
        col = g.ramp(t, ramp, 'EASE')
        fib = g.noise(Pv, 60.0, 2.0, 0.7)
        col = g.scale_col(col, g.maprange(fib, 0.3, 0.7, 0.9, 1.08))
    elif kind == 'paper':
        n1 = g.noise(Pv, 3.0, 4.0, 0.6)
        n2 = g.noise(Pv, 14.0, 3.0, 0.6)
        fib = g.noise(g.vmath('MULTIPLY', Pv, (1.0, 12.0, 1.0)), 9.0, 3.0, 0.7)
        t = g.math('ADD', 0.62 + shift, g.math('MULTIPLY', g.math('SUBTRACT', n1, 0.5), 0.35))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', n2, 0.5), 0.15))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', fib, 0.5), 0.12))
        col = g.ramp(t, ramp)
        stain = g.maprange(g.noise(Pv, 1.6, 2.0, 0.5), 0.6, 0.75, 0.0, 0.35)
        col = g.mix(stain, col, hexc('#b08850'))
    elif kind == 'fur':
        # Fourrure peinte : quelques larges bandes tigrées fondues (pas de rayures fines en
        # escalier), dégradé clair sur le dessus, grain de poil très léger.
        n1 = g.noise(Pv, 3.0, 3.0, 0.55)
        stripes = g.wave(Pv, 1.7, 2.2, detail=1.0, direction='X', profile='SIN')
        st = g.maprange(stripes, 0.45, 1.0, 0.0, 1.0)
        t = g.math('ADD', 0.56, g.math('MULTIPLY', g.math('SUBTRACT', n1, 0.5), 0.22))
        t = g.math('SUBTRACT', t, g.math('MULTIPLY', st, 0.17))
        t = g.math('ADD', t, g.math('MULTIPLY', up, 0.2))
        col = g.ramp(t, ramp, 'EASE')
        strand = g.noise(g.vmath('MULTIPLY', Pv, (1.0, 1.0, 1.0)), 70.0, 2.0, 0.6)
        col = g.scale_col(col, g.maprange(strand, 0.3, 0.7, 0.96, 1.04))
    elif kind == 'glow':
        n1 = g.noise(Pv, 4.0, 3.0, 0.6)
        Ld = g.vmath('NORMALIZE', g.n('ShaderNodeCombineXYZ', inputs={0: 0.4, 1: -0.5, 2: 0.9}).outputs[0])
        lam = g.vmath('DOT_PRODUCT', geo.outputs['Normal'], Ld)
        facet = g.math('MULTIPLY', g.math('SUBTRACT', lam, 0.2), 0.35 * P.get('facet', 0.4))
        t = g.math('ADD', 0.55 + shift, g.math('MULTIPLY', g.math('SUBTRACT', n1, 0.5), 0.25))
        t = g.math('ADD', t, facet)
        t = g.math('ADD', t, g.math('MULTIPLY', up, 0.18))
        col = g.ramp(t, ramp, 'EASE')
        if P.get('spots'):
            vor = g.n('ShaderNodeTexVoronoi', feature='F1')
            g.set(vor.inputs['Vector'], Pv)
            vor.inputs['Scale'].default_value = 9.0
            sp = g.maprange(vor.outputs['Distance'], 0.08, 0.16, 1.0, 0.0)
            col = g.mix(g.math('MULTIPLY', sp, 0.8), col, hexc(PAL[P['ramp']][-1]))
    else:  # plain
        ns = P.get('nscale', 6)
        n1 = g.noise(Pv, ns, 3.0, 0.6)
        n2 = g.noise(Pv, ns * 4, 2.0, 0.6)
        t = g.math('ADD', 0.52 + shift, g.math('MULTIPLY', g.math('SUBTRACT', n1, 0.5), 0.35))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', n2, 0.5), 0.15))
        t = g.math('ADD', t, g.math('MULTIPLY', up, 0.12))
        t = g.math('ADD', t, g.math('MULTIPLY', g.math('SUBTRACT', rnd, 0.5), 0.1))
        col = g.ramp(t, ramp)
        if P.get('crack'):
            vor = g.n('ShaderNodeTexVoronoi', feature='DISTANCE_TO_EDGE')
            g.set(vor.inputs['Vector'], Pv)
            vor.inputs['Scale'].default_value = 7.0
            cr = g.maprange(vor.outputs['Distance'], 0.0, 0.04, 1.0, 0.0)
            col = g.mix(g.math('MULTIPLY', cr, P['crack']), col, hexc(PAL[P['ramp']][0]))
        if P.get('drip'):
            dv = g.sep(Pv)
            dr = g.wave(g.combine(dv[0], dv[1], dv[2]), 3.0, 6.0, detail=1.0, direction='Z')
            col = g.mix(g.math('MULTIPLY', g.maprange(dr, 0.6, 0.9, 0.0, 1.0), 0.35), col, hexc(PAL[P['ramp']][4]))

    # ---- finition commune
    ao_amt = P.get('ao', 0.5)
    if ao_amt > 0:
        ao = g.n('ShaderNodeAmbientOcclusion', samples=16, inside=False, only_local=False)
        ao.inputs['Distance'].default_value = 0.2
        aom = g.maprange(ao.outputs['AO'], 0.0, 1.0, 1.0 - ao_amt, 1.0)
        col = g.scale_col(col, aom)
        deep = hexc(PAL[P['ramp']][0])
        col = g.mix(g.math('MULTIPLY', g.math('SUBTRACT', 1.0, ao.outputs['AO']), ao_amt * 0.5), col, deep)
    ecol, eamt, edist = P.get('edge', ('#ffffff', 0.0, 0.04))
    if eamt > 0:
        ai = g.n('ShaderNodeAmbientOcclusion', samples=16, inside=True, only_local=True)
        ai.inputs['Distance'].default_value = edist
        edge = g.maprange(ai.outputs['AO'], 0.92, 0.55, 0.0, 1.0)
        wear = g.maprange(g.noise(Pv, 9.0, 3.0, 0.6), 0.3, 0.62, 0.45, 1.0)
        col = g.mix(g.math('MULTIPLY', g.math('MULTIPLY', edge, wear), eamt), col, hexc(ecol))
    top = P.get('top', 0.12)
    if top:
        col = g.scale_col(col, g.math('ADD', 1.0, g.math('MULTIPLY', up, top)))
    out = g.n('ShaderNodeOutputMaterial')
    if lit:
        cls = export_class(key)
        rough, metal, _ = EXPORT[cls]
        bs = g.n('ShaderNodeBsdfPrincipled')
        g.set(bs.inputs['Base Color'], col)
        bs.inputs['Roughness'].default_value = rough
        bs.inputs['Metallic'].default_value = metal
        if cls == 'glow':
            g.set(bs.inputs['Emission Color'], col)
            bs.inputs['Emission Strength'].default_value = GLOW_STRENGTH.get(key, 2.0)
        g.set(out.inputs['Surface'], bs.outputs[0])
        return
    em = g.n('ShaderNodeEmission')
    g.set(em.inputs['Color'], col)
    em.inputs['Strength'].default_value = 1.0
    g.set(out.inputs['Surface'], em.outputs[0])


def PAL_lin(name, i):
    return hexc(PAL[name][i])


# ---------------------------------------------------------------- finalisation, UV, cuisson
def select_only(objs, active=None):
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    for o in objs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = active or (objs[0] if objs else None)


def finalize_parts(parts=None):
    """Applique les modificateurs (biseaux) : les UV seront dépliées sur la géométrie finale."""
    parts = parts or PARTS
    dg = bpy.context.evaluated_depsgraph_get()
    for o in parts:
        if o.type != 'MESH' or not o.modifiers:
            continue
        ev = o.evaluated_get(dg)
        me = bpy.data.meshes.new_from_object(ev, preserve_all_data_layers=True, depsgraph=dg)
        old = o.data
        o.modifiers.clear()
        o.data = me
        me.name = o.name
        if old.users == 0:
            bpy.data.meshes.remove(old)


def unwrap(objs, margin=0.004, angle=60):
    select_only(objs)
    bpy.ops.object.mode_set(mode='EDIT')
    bpy.ops.mesh.select_all(action='SELECT')
    bpy.ops.uv.smart_project(angle_limit=math.radians(angle), island_margin=margin, area_weight=0.0,
                             correct_aspect=True, scale_to_bounds=False)
    try:
        bpy.ops.uv.pack_islands(rotate=True, margin=margin, shape_method='CONCAVE')
    except Exception:
        bpy.ops.uv.pack_islands(rotate=True, margin=margin)
    bpy.ops.object.mode_set(mode='OBJECT')


def bake_atlas(objs, name, w, h=None, samples=24, margin=8, do_unwrap=True, uv_margin=0.004, alpha=False):
    h = h or w
    t0 = __import__('time').time()
    enable_gpu()
    sc = bpy.context.scene
    sc.cycles.samples = samples
    sc.render.bake.margin = margin
    sc.render.bake.use_clear = True
    try:
        sc.render.bake.target = 'IMAGE_TEXTURES'
    except Exception:
        pass
    if do_unwrap:
        unwrap(objs, uv_margin)
    img = bpy.data.images.new(name, w, h, alpha=alpha)
    img.colorspace_settings.name = 'sRGB'
    mats = set()
    for o in objs:
        for sl in o.material_slots:
            if sl.material:
                mats.add(sl.material)
    for m in mats:
        nt = m.node_tree
        for nd in nt.nodes:
            nd.select = False
        tn = nt.nodes.new('ShaderNodeTexImage')
        tn.name = '_bake'
        tn.image = img
        tn.select = True
        nt.nodes.active = tn
    # une seule copie fusionnée : Cycles cuit objet par objet, 300 objets = 300 passes
    for o in objs:
        write_attrs(o)
    copies = []
    for o in objs:
        c = o.copy()
        c.data = o.data.copy()
        bpy.context.scene.collection.objects.link(c)
        copies.append(c)
    for o in objs:
        o.hide_render = True
    bk = join_into(copies, '_bake')
    select_only([bk])
    bpy.ops.object.bake(type='EMIT', margin=margin, use_clear=True)
    me = bk.data
    bpy.data.objects.remove(bk)
    bpy.data.meshes.remove(me)
    for o in objs:
        o.hide_render = False
    print(f'[bake] {name} {w}x{h} {len(objs)} objets en {__import__("time").time() - t0:.1f}s')
    return img


def write_attrs(o):
    """Copie les réglages de peinture de l'objet en attributs de maillage (repère monde)."""
    me = o.data
    n = len(me.vertices)
    if n == 0:
        return
    M = o.matrix_world
    a = Vector(o.get('pk_a', (1, 0, 0)))
    l = Vector(o.get('pk_l', (0, 1, 0)))
    pa = [(M @ v.co).dot(a) for v in me.vertices]
    off = -min(pa)
    vals = {'pk_a': ('FLOAT_VECTOR', list(a)), 'pk_l': ('FLOAT_VECTOR', list(l)), 'pk_o': ('FLOAT', off),
            'pk_d': ('FLOAT', float(o.get('pk_d', 4.0))), 'rnd': ('FLOAT', float(o.get('rnd', 0.5)))}
    for k, (t, v) in vals.items():
        if k in me.attributes:
            me.attributes.remove(me.attributes[k])
        at = me.attributes.new(k, t, 'POINT')
        if t == 'FLOAT_VECTOR':
            at.data.foreach_set('vector', v * n)
        else:
            at.data.foreach_set('value', [v] * n)


def save_image(img, path, quality=88):
    img.filepath_raw = path
    img.file_format = 'WEBP' if path.endswith('.webp') else 'PNG'
    img.save(filepath=path, quality=quality)


# ---------------------------------------------------------------- matériaux d'export
def export_material(paint, atlas, prefix=''):
    name = prefix + paint
    m = bpy.data.materials.get(name)
    if m:
        return m
    m = bpy.data.materials.new(name)
    try:
        m.use_nodes = True
    except Exception:
        pass
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new('ShaderNodeOutputMaterial')
    bs = nt.nodes.new('ShaderNodeBsdfPrincipled')
    nt.links.new(bs.outputs[0], out.inputs['Surface'])
    tex = nt.nodes.new('ShaderNodeTexImage')
    tex.image = atlas
    nt.links.new(tex.outputs['Color'], bs.inputs['Base Color'])
    cls = export_class(paint)
    rough, metal, emis = EXPORT[cls]
    bs.inputs['Roughness'].default_value = rough
    bs.inputs['Metallic'].default_value = metal
    if cls == 'glow':
        nt.links.new(tex.outputs['Color'], bs.inputs['Emission Color'])
        bs.inputs['Emission Strength'].default_value = GLOW_STRENGTH.get(paint, 2.0)
    elif emis:
        bs.inputs['Emission Color'].default_value = hexc(emis[0])
        bs.inputs['Emission Strength'].default_value = emis[1]
    if paint in ALPHA:
        bs.inputs['Alpha'].default_value = ALPHA[paint]
        try:
            m.surface_render_method = 'BLENDED'
        except Exception:
            pass
        try:
            m.blend_method = 'BLEND'
        except Exception:
            pass
    return m


def swap_to_export(objs, atlas, prefix=''):
    for o in objs:
        if o.type != 'MESH':
            continue
        for s in o.material_slots:
            m = s.material
            if m and m.name.startswith('paint_'):
                s.material = export_material(m.name[6:], atlas, prefix)


# ---------------------------------------------------------------- nœuds
def join_into(objs, name):
    """Fusionne objs en un seul objet nommé name (géométrie en coordonnées monde)."""
    objs = [o for o in objs if o.type == 'MESH']
    if not objs:
        return None
    bpy.context.view_layer.update()
    for o in objs:
        o.data = o.data.copy() if o.data.users > 1 else o.data
        o.data.transform(o.matrix_world)
        o.matrix_world = Matrix.Identity(4)
    target = objs[0]
    if len(objs) > 1:
        with bpy.context.temp_override(active_object=target, selected_editable_objects=objs,
                                       selected_objects=objs, object=target):
            bpy.ops.object.join()
    target.name = name
    target.data.name = name
    return target


def place_under(obj, parent, pivot_three):
    """Place obj (géométrie en coordonnées monde Blender) sous parent, origine au pivot."""
    pw = V(*pivot_three)
    obj.data.transform(Matrix.Translation(-pw))
    obj.matrix_world = Matrix.Translation(pw)
    if parent is not None:
        mw = obj.matrix_world.copy()
        obj.parent = parent
        obj.matrix_parent_inverse = Matrix.Identity(4)
        obj.matrix_world = mw


def make_empty(name, pivot_three, parent=None):
    e = bpy.data.objects.new(name, None)
    e.empty_display_size = 0.15
    bpy.context.scene.collection.objects.link(e)
    e.matrix_world = Matrix.Translation(V(*pivot_three))
    if parent is not None:
        mw = e.matrix_world.copy()
        e.parent = parent
        e.matrix_parent_inverse = Matrix.Identity(4)
        e.matrix_world = mw
    return e


def alive(o):
    try:
        o.name
        return True
    except ReferenceError:
        return False


def parts_of(node):
    return [o for o in PARTS if alive(o) and o.get('node') == node]


def tri_count(objs):
    n = 0
    for o in objs:
        if o.type == 'MESH':
            for p in o.data.polygons:
                n += len(p.vertices) - 2
    return n


# ---------------------------------------------------------------- export
def export_glb(path, objs, quality=82):
    select_only(objs)
    props = bpy.ops.export_scene.gltf.get_rna_type().properties.keys()
    kw = dict(filepath=path, export_format='GLB', use_selection=True, export_yup=True, export_apply=True,
              export_image_format='WEBP', export_image_quality=quality, export_animations=False,
              export_draco_mesh_compression_enable=False, export_materials='EXPORT', export_texcoords=True,
              export_normals=True, export_extras=False, export_cameras=False, export_lights=False,
              export_tangents=False, export_attributes=False, export_skins=False, export_morph=False)
    kw = {k: v for k, v in kw.items() if k == 'filepath' or k in props}
    bpy.ops.export_scene.gltf(**kw)
    print(f'[export] {path} {os.path.getsize(path) / 1024:.0f} Ko')


def all_descendants(root):
    out = [root]
    for c in root.children:
        out += all_descendants(c)
    return out


# ---------------------------------------------------------------- aperçus (EEVEE)
def setup_preview_scene(ground='#3e2213', world='#140a06', world_strength=0.55):
    sc = bpy.context.scene
    sc.render.engine = 'BLENDER_EEVEE'
    try:
        sc.eevee.taa_render_samples = 48
        sc.eevee.use_raytracing = True
        sc.eevee.use_shadows = True
    except Exception:
        pass
    try:
        sc.view_settings.view_transform = 'Khronos PBR Neutral'
    except Exception:
        sc.view_settings.view_transform = 'Standard'
    w = bpy.data.worlds.new('w')
    sc.world = w
    try:
        w.use_nodes = True
    except Exception:
        pass
    bg = w.node_tree.nodes.get('Background')
    bg.inputs[0].default_value = hexc(world)
    bg.inputs[1].default_value = world_strength
    # sol : bois sombre simple
    if ground:
        me = bpy.data.meshes.new('ground')
        s = 40
        me.from_pydata([(-s, -s, 0), (s, -s, 0), (s, s, 0), (-s, s, 0)], [], [(0, 1, 2, 3)])
        g = bpy.data.objects.new('_ground', me)
        sc.collection.objects.link(g)
        m = bpy.data.materials.new('_ground')
        try:
            m.use_nodes = True
        except Exception:
            pass
        b = m.node_tree.nodes.get('Principled BSDF')
        b.inputs['Base Color'].default_value = hexc(ground)
        b.inputs['Roughness'].default_value = 0.8
        me.materials.append(m)
    _light('SUN', '_key', '#ffd6a0', 3.2, direction=V(4, -16, -9), angle=4)
    _light('SUN', '_rim', '#7f9fff', 1.6, direction=V(-12, -9, 16), angle=3)
    _light('SUN', '_fill', '#ffb35c', 0.6, direction=V(6, -6, -10), angle=20, shadow=False)


def _light(kind, name, color, energy, direction=None, angle=5, shadow=True, pos=None):
    ld = bpy.data.lights.new(name, kind)
    ld.color = hexc(color)[:3]
    ld.energy = energy
    if kind == 'SUN':
        ld.angle = math.radians(angle)
    try:
        ld.use_shadow = shadow
    except Exception:
        pass
    ob = bpy.data.objects.new(name, ld)
    bpy.context.scene.collection.objects.link(ob)
    if direction is not None:
        ob.rotation_euler = Vector(direction).to_track_quat('-Z', 'Y').to_euler()
    if pos is not None:
        ob.location = pos
    return ob


def point_light(name, pos_three, color, watts, radius=0.05):
    ld = bpy.data.lights.new(name, 'POINT')
    ld.color = hexc(color)[:3]
    ld.energy = watts
    ld.shadow_soft_size = radius
    ob = bpy.data.objects.new(name, ld)
    bpy.context.scene.collection.objects.link(ob)
    ob.location = V(*pos_three)
    return ob


def camera_look(name, eye_three, target_three, fov_deg=35, vertical=True):
    cd = bpy.data.cameras.new(name)
    cd.sensor_fit = 'VERTICAL' if vertical else 'HORIZONTAL'
    cd.angle = math.radians(fov_deg)
    cd.clip_start = 0.05
    cd.clip_end = 500
    ob = bpy.data.objects.new(name, cd)
    bpy.context.scene.collection.objects.link(ob)
    eye, tgt = V(*eye_three), V(*target_three)
    ob.location = eye
    ob.rotation_euler = (tgt - eye).to_track_quat('-Z', 'Y').to_euler()
    return ob


def render_to(cam, path, w=1200, h=800, transparent=False):
    sc = bpy.context.scene
    sc.camera = cam
    sc.render.resolution_x = w
    sc.render.resolution_y = h
    sc.render.resolution_percentage = 100
    sc.render.film_transparent = transparent
    sc.render.image_settings.file_format = 'PNG'
    sc.render.image_settings.color_mode = 'RGBA' if transparent else 'RGB'
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)
    if SHOTS:
        os.makedirs(SHOTS, exist_ok=True)
        shutil.copy(path, os.path.join(SHOTS, os.path.basename(path)))
    print('[preview]', path)


def render_previews(asset_id, center_three, size, site_target=None, extra_lights=None, w=1100, h=760, ground='#3e2213'):
    """Aperçu 3/4 + aperçu à l'angle de la caméra du site (élévation 42°, FOV ajusté)."""
    setup_preview_scene(ground=ground)
    if extra_lights:
        extra_lights()
    cx, cy, cz = center_three
    # 3/4 avant-droit
    d = size * 1.9 + 0.6
    el, az = math.radians(30), math.radians(35)
    eye = (cx + math.sin(az) * math.cos(el) * d, cy + math.sin(el) * d, cz + math.cos(az) * math.cos(el) * d)
    cam = camera_look('_cam34', eye, center_three, fov_deg=32)
    render_to(cam, os.path.join(PREVIEWS, f'{asset_id}_34.png'), w, h)
    # caméra du site : même angle, distance 21, champ resserré
    el = math.radians(42)
    tgt = site_target or center_three
    eye = (tgt[0], tgt[1] + math.sin(el) * 21, tgt[2] + math.cos(el) * 21)
    fov = max(2.0, math.degrees(2 * math.atan(size * 0.75 / 21)))
    cam2 = camera_look('_camsite', eye, tgt, fov_deg=fov)
    render_to(cam2, os.path.join(PREVIEWS, f'{asset_id}_site.png'), w, int(w * 9 / 16))


# ---------------------------------------------------------------- manifeste
def manifest_load():
    with open(MANIFEST, encoding='utf-8') as f:
        return json.load(f)


def manifest_update(section, asset_id, **fields):
    m = manifest_load()
    for e in m[section]:
        if e['id'] == asset_id:
            e.update(fields)
    with open(MANIFEST, 'w', encoding='utf-8') as f:
        json.dump(m, f, ensure_ascii=False, indent=2)
        f.write('\n')


def world_bbox_three(objs):
    """Boîte englobante en repère Three de la géométrie des objets."""
    mn = [1e9] * 3
    mx = [-1e9] * 3
    for o in objs:
        if o.type != 'MESH':
            continue
        M = o.matrix_world
        for v in o.data.vertices:
            p = M @ v.co
            t = (p.x, p.z, -p.y)
            for i in range(3):
                mn[i] = min(mn[i], t[i])
                mx[i] = max(mx[i], t[i])
    return mn, mx


# ---------------------------------------------------------------- pipeline standard
def build_asset(asset_id, node_layout, atlas_size, out_file, preview_center, preview_size, samples=24,
                quality=82, root_name=None, extra_lights=None, site_target=None, uv_margin=0.004, extra=None,
                ground='#3e2213'):
    """node_layout : liste de (nom_noeud, pivot_three, nom_parent | None, kind) où kind vaut
    'mesh' (le maillage porte le nom du nœud) ou 'empty' (Empty + maillage enfant '<nom>_geo').
    Les pièces de PARTS sont regroupées par leur propriété 'node'."""
    finalize_parts()
    meshes = [o for o in PARTS if o.type == 'MESH']
    w, h = atlas_size if isinstance(atlas_size, tuple) else (atlas_size, atlas_size)
    atlas = bake_atlas(meshes, f'{asset_id}_atlas', w, h, samples=samples, uv_margin=uv_margin)
    save_image(atlas, os.path.join(PREVIEWS, f'_atlas_{asset_id}.webp'), 85)
    atlas.filepath_raw = os.path.join(PREVIEWS, f'_atlas_{asset_id}.webp')
    atlas.file_format = 'WEBP'
    swap_to_export(meshes, atlas)
    built = {}
    for name, pivot, parent, kind in node_layout:
        par = built.get(parent) if parent else None
        if kind == 'empty':
            e = make_empty(name, pivot, par)
            built[name] = e
            geo = join_into(parts_of(name), name + '_geo')
            if geo:
                place_under(geo, e, pivot)
        elif kind == 'mesh':
            geo = join_into(parts_of(name), name)
            if geo is None:
                geo = make_empty(name, pivot, par)
            else:
                place_under(geo, par, pivot)
            built[name] = geo
        elif kind == 'marker':
            built[name] = make_empty(name, pivot, par)
    leftovers = [o for o in PARTS if alive(o) and o.type == 'MESH' and not o.parent and o.get('node') not in built]
    if leftovers:
        print('[warn] pièces sans nœud :', [o.name for o in leftovers][:10])
    if extra:
        extra(built)
    root = built[node_layout[0][0]]
    objs = all_descendants(root)
    tris = tri_count(objs)
    mn, mx = world_bbox_three(objs)
    export_glb(out_file, objs, quality)
    print(f'[stats] {asset_id}: {tris} triangles, bbox {[round(a, 2) for a in mn]} -> {[round(a, 2) for a in mx]}')
    render_previews(asset_id, preview_center, preview_size, site_target=site_target, extra_lights=extra_lights,
                    ground=ground)
    return dict(tris=tris, bbox=(mn, mx), size=os.path.getsize(out_file), objs=objs, built=built)
