"""Vérifie les livrables du lot A contre site/assets/manifest.json (Python pur, sans Blender).

    python check_assets.py

Pour chaque modèle 'done' : fichier présent, GLB valide, nœuds exigés présents, triangles et poids
dans le budget (DESIGN.md §4.7), boîte englobante comparée à l'empreinte (écart > 35 % signalé).
Puis plaques de fond, UI, poids total de site/. Code de sortie 1 s'il y a un PROBLÈME.
"""
import json
import os
import struct
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
SITE = os.path.join(REPO, 'site')
ASSETS = os.path.join(SITE, 'assets')

BUDGET = {'chest': (2.5e6, 25000), 'table': (1.0e6, 25000), 'map': (600e3, 4000)}
DEFAULT_BUDGET = (350e3, 4000)
PLATES_MAX = 1.4e6
UI_MAX = 0.6e6
SITE_TARGET, SITE_CAP = 12e6, 25e6
SCENE_TRIS = 150000

problems, warnings = [], []


def read_glb(path):
    with open(path, 'rb') as f:
        data = f.read()
    magic, ver, length = struct.unpack_from('<4sII', data, 0)
    if magic != b'glTF' or ver != 2:
        raise ValueError('en-tête GLB invalide')
    off = 12
    js, binc = None, None
    while off < len(data):
        clen, ctype = struct.unpack_from('<I4s', data, off)
        chunk = data[off + 8: off + 8 + clen]
        if ctype == b'JSON':
            js = json.loads(chunk.decode('utf-8'))
        elif ctype == b'BIN\x00':
            binc = chunk
        off += 8 + clen
    return js, binc


def mat_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)] for i in range(4)]


def node_matrix(n):
    if 'matrix' in n:
        m = n['matrix']
        return [[m[c * 4 + r] for c in range(4)] for r in range(4)]
    tx, ty, tz = n.get('translation', [0, 0, 0])
    qx, qy, qz, qw = n.get('rotation', [0, 0, 0, 1])
    sx, sy, sz = n.get('scale', [1, 1, 1])
    R = [[1 - 2 * (qy * qy + qz * qz), 2 * (qx * qy - qz * qw), 2 * (qx * qz + qy * qw)],
         [2 * (qx * qy + qz * qw), 1 - 2 * (qx * qx + qz * qz), 2 * (qy * qz - qx * qw)],
         [2 * (qx * qz - qy * qw), 2 * (qy * qz + qx * qw), 1 - 2 * (qx * qx + qy * qy)]]
    return [[R[0][0] * sx, R[0][1] * sy, R[0][2] * sz, tx],
            [R[1][0] * sx, R[1][1] * sy, R[1][2] * sz, ty],
            [R[2][0] * sx, R[2][1] * sy, R[2][2] * sz, tz],
            [0, 0, 0, 1]]


def analyse(js):
    names = [n.get('name', '') for n in js.get('nodes', [])]
    tris = 0
    mesh_tris = {}
    for mi, m in enumerate(js.get('meshes', [])):
        t = 0
        for p in m['primitives']:
            if 'indices' in p:
                t += js['accessors'][p['indices']]['count'] // 3
            else:
                t += js['accessors'][p['attributes']['POSITION']]['count'] // 3
        mesh_tris[mi] = t
    mn, mx = [1e9] * 3, [-1e9] * 3
    ident = [[1 if i == j else 0 for j in range(4)] for i in range(4)]

    def walk(ni, M):
        nonlocal tris
        n = js['nodes'][ni]
        W = mat_mul(M, node_matrix(n))
        if 'mesh' in n:
            tris += mesh_tris[n['mesh']]
            for p in js['meshes'][n['mesh']]['primitives']:
                acc = js['accessors'][p['attributes']['POSITION']]
                lo, hi = acc.get('min'), acc.get('max')
                if not lo:
                    continue
                for cx in (lo[0], hi[0]):
                    for cy in (lo[1], hi[1]):
                        for cz in (lo[2], hi[2]):
                            v = [W[r][0] * cx + W[r][1] * cy + W[r][2] * cz + W[r][3] for r in range(3)]
                            for i in range(3):
                                mn[i] = min(mn[i], v[i])
                                mx[i] = max(mx[i], v[i])
        for c in n.get('children', []):
            walk(c, W)
    for sc in js.get('scenes', []):
        for r in sc.get('nodes', []):
            walk(r, ident)
    return names, tris, mn, mx


def main():
    with open(os.path.join(ASSETS, 'manifest.json'), encoding='utf-8') as f:
        man = json.load(f)
    scene_tris = 0
    print(f'{"id":<11}{"état":<7}{"Ko":>7}{"tris":>8}  bbox (x y z)            empreinte')
    for m in man['models']:
        path = os.path.join(ASSETS, m['file'])
        if m.get('status') != 'done':
            if os.path.exists(path):
                warnings.append(f"{m['id']} : fichier présent mais statut '{m.get('status')}'")
            print(f"{m['id']:<11}{m.get('status', '?'):<7}")
            continue
        if not os.path.exists(path):
            problems.append(f"{m['id']} : {m['file']} absent")
            continue
        size = os.path.getsize(path)
        try:
            js, _ = read_glb(path)
        except Exception as e:
            problems.append(f"{m['id']} : GLB illisible ({e})")
            continue
        names, tris, mn, mx = analyse(js)
        missing = [n for n in m.get('nodes', []) if n not in names]
        if missing:
            problems.append(f"{m['id']} : nœuds manquants {missing}")
        bmax, tmax = BUDGET.get(m['id'], DEFAULT_BUDGET)
        if size > bmax:
            problems.append(f"{m['id']} : {size / 1024:.0f} Ko > budget {bmax / 1024:.0f} Ko")
        if tris > tmax:
            problems.append(f"{m['id']} : {tris} triangles > budget {tmax}")
        if js.get('extensionsUsed') and 'KHR_draco_mesh_compression' in js['extensionsUsed']:
            problems.append(f"{m['id']} : Draco interdit")
        if js.get('animations'):
            problems.append(f"{m['id']} : animations présentes")
        dims = [mx[i] - mn[i] for i in range(3)]
        fp = m.get('footprint')
        if fp:
            for i, axis in enumerate('xyz'):
                if fp[i] > 0.05 and abs(dims[i] - fp[i]) / fp[i] > 0.35:
                    warnings.append(f"{m['id']} : {axis} = {dims[i]:.2f} pour une empreinte {fp[i]}")
        n_inst = 1
        if m['id'] == 'coins':
            n_inst = sum(s['count'] for s in m.get('stacks', [])) + len(m.get('loose', []))
        scene_tris += tris * n_inst
        print(f"{m['id']:<11}{'ok':<7}{size / 1024:>7.0f}{tris:>8}  "
              f"{dims[0]:5.2f} {dims[1]:5.2f} {dims[2]:5.2f}        {fp}")
    plates = 0
    for b in man.get('backgrounds', []):
        p = os.path.join(ASSETS, b['file'])
        if b.get('status') == 'done':
            if not os.path.exists(p):
                problems.append(f"{b['id']} : {b['file']} absent")
            else:
                plates += os.path.getsize(p)
    if plates > PLATES_MAX:
        problems.append(f'plaques de fond : {plates / 1024:.0f} Ko > {PLATES_MAX / 1024:.0f} Ko')
    ui = 0
    for u in man.get('ui', []):
        p = os.path.join(ASSETS, u['file'])
        if u.get('status') == 'done':
            if not os.path.exists(p):
                problems.append(f"{u['id']} : {u['file']} absent")
            else:
                ui += os.path.getsize(p)
    if ui > UI_MAX:
        problems.append(f'UI : {ui / 1024:.0f} Ko > {UI_MAX / 1024:.0f} Ko')
    total = 0
    for root, _, files in os.walk(SITE):
        for fn in files:
            total += os.path.getsize(os.path.join(root, fn))
    if total > SITE_CAP:
        problems.append(f'site/ : {total / 1e6:.1f} Mo > plafond {SITE_CAP / 1e6:.0f} Mo')
    elif total > SITE_TARGET:
        warnings.append(f'site/ : {total / 1e6:.1f} Mo > cible {SITE_TARGET / 1e6:.0f} Mo')
    if scene_tris > SCENE_TRIS:
        problems.append(f'scène : {scene_tris} triangles > {SCENE_TRIS}')
    print(f'\nplaques {plates / 1024:.0f} Ko | ui {ui / 1024:.0f} Ko | site/ {total / 1e6:.2f} Mo | '
          f'scène ~{scene_tris} triangles (pièces instanciées comprises)')
    for w in warnings:
        print('AVERTISSEMENT', w)
    for p in problems:
        print('PROBLÈME', p)
    if not problems:
        print('OK : aucun problème')
    return 1 if problems else 0


if __name__ == '__main__':
    sys.exit(main())
