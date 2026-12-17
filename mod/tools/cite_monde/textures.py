"""Couleur moyenne des textures de blocs (jars de ressources) et rampe de couleurs, pour les rendus PNG."""
import hashlib
import io
import json
import os
import sys
import zipfile

import numpy as np
from PIL import Image, ImageDraw

TINT = {'grass_block': (110, 160, 70), 'short_grass': (100, 150, 60), 'tall_grass': (100, 150, 60), 'fern': (90, 140, 60),
        'water': (50, 90, 200), 'water_cauldron': (50, 90, 200), 'lily_pad': (40, 120, 40), 'vine': (60, 120, 40)}
FOLIAGE = (70, 130, 50)


class Textures:
    def __init__(self, sources):
        self.files = {}
        for s in sources:
            if os.path.isdir(s):
                for root, _, fs in os.walk(s):
                    r = root.replace('\\', '/') + '/'
                    if '/textures/block/' not in r or '/assets/' not in r:
                        continue
                    ns = r.split('/assets/')[-1].split('/')[0]
                    for f in fs:
                        if f.endswith('.png'):
                            self.files.setdefault(f'{ns}:{f[:-4]}', ('dir', os.path.join(root, f)))
            elif os.path.isfile(s):
                z = zipfile.ZipFile(s)
                for n in z.namelist():
                    parts = n.split('/')
                    if len(parts) >= 5 and parts[0] == 'assets' and parts[2] == 'textures' and parts[3] == 'block' and n.endswith('.png'):
                        self.files.setdefault(f'{parts[1]}:{parts[-1][:-4]}', (z, n))
        self.cache = {}

    def avg(self, key):
        src = self.files.get(key)
        if not src:
            return None
        kind, path = src
        data = open(path, 'rb').read() if kind == 'dir' else kind.read(path)
        im = Image.open(io.BytesIO(data)).convert('RGBA')
        im = im.crop((0, 0, im.width, min(im.height, im.width)))
        a = np.asarray(im).reshape(-1, 4).astype(float)
        a = a[a[:, 3] > 32]
        if len(a) == 0:
            return None
        return tuple(int(v) for v in a[:, :3].mean(axis=0))

    def color(self, name):
        if name in self.cache:
            return self.cache[name]
        ns, base = name.split(':', 1) if ':' in name else ('minecraft', name)
        c = None
        if base in TINT:
            c = TINT[base]
        elif 'leaves' in base:
            c = FOLIAGE
        else:
            cands = [base, base + '_top', base + '_side', base + '_front', base + '_stage7', base + '_stage3', base + '_0']
            if base == 'water_cauldron':
                cands = ['water_still', 'cauldron_top']
            for suf in ('_escalier', '_dalle', '_droit', '_mur', '_plein', '_seul'):
                if base.endswith(suf):
                    b = base[:-len(suf)]
                    cands += [b, b + '_top', b + '_a', b + '_1']
            for suf in ('_stairs', '_slab', '_wall', '_fence_gate', '_fence', '_pressure_plate', '_button', '_trapdoor', '_door',
                        '_carpet', '_pane', '_wall_hanging_sign', '_hanging_sign', '_wall_sign', '_sign', '_wall_banner', '_banner'):
                if base.endswith(suf):
                    b = base[:-len(suf)]
                    cands += [b, b + 's', b + '_planks', b + '_block', b + '_top', b.replace('brick', 'bricks'), b + '_wool']
            if base.startswith('waxed_'):
                cands.append(base[6:])
            if base.endswith('_log') or base.endswith('_wood'):
                cands += [base.replace('_wood', '_log') + '_top']
            if 'potted' in base or 'flower_pot' in base:
                cands += ['flower_pot']
            if 'lantern' in base:
                cands += ['lantern']
            for k in cands:
                c = self.avg(f'{ns}:{k}') or (self.avg(f'minecraft:{k}') if ns != 'minecraft' else None)
                if c:
                    break
        if c is None:
            h = hashlib.md5(name.encode()).digest()
            c = (90 + h[0] % 120, 90 + h[1] % 120, 90 + h[2] % 120)
        self.cache[name] = c
        return c


def ramp(v, lo, hi):
    t = np.clip((v - lo) / max(1, hi - lo), 0, 1)
    stops = np.array([[20, 40, 120], [40, 120, 200], [60, 170, 90], [200, 200, 80], [200, 120, 50], [160, 60, 60], [250, 250, 250]], float)
    pos = t * (len(stops) - 1)
    i = np.minimum(pos.astype(int), len(stops) - 2)
    f = (pos - i)[..., None]
    return (stops[i] * (1 - f) + stops[i + 1] * f).astype(np.uint8)


