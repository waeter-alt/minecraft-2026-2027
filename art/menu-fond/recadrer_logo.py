"""Logo de l'écran titre : recadre le rendu transparent de art/menu-titre/rendu.html?logo (frames/logo/0000.png)
et l'écrit dans les assets FancyMenu (env de dev + pack des joueurs).

Usage (depuis art/menu-fond), après avoir rendu le logo (voir README.md) :
    python recadrer_logo.py
"""
import os

import numpy as np
from PIL import Image

ICI = os.path.dirname(os.path.abspath(__file__))
RACINE = os.path.abspath(os.path.join(ICI, '..', '..'))
SOURCE = os.path.join(ICI, '..', 'menu-titre', 'frames', 'logo', '0000.png')
SORTIES = [
    os.path.join(RACINE, 'mod', 'env', 'config', 'fancymenu', 'assets', 'kodistan', 'logo.png'),
    os.path.join(RACINE, 'launcher', 'pack', 'config', 'fancymenu', 'assets', 'kodistan', 'logo.png'),
]
LARGEUR = 1000  # px ; le logo s'affiche à ~240 unités d'interface, soit 960 px à l'échelle 4

img = Image.open(SOURCE).convert('RGBA')
alpha = np.asarray(img)[:, :, 3]
ys, xs = np.where(alpha > 6)
marge = 8
box = (max(xs.min() - marge, 0), max(ys.min() - marge, 0), min(xs.max() + marge, img.width), min(ys.max() + marge, img.height))
img = img.crop(box)
img = img.resize((LARGEUR, round(img.height * LARGEUR / img.width)), Image.LANCZOS)
for p in SORTIES:
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p, optimize=True)
print('logo', img.size, os.path.getsize(SORTIES[0]) // 1024, 'Ko')
