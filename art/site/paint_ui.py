"""Textures d'interface -> site/assets/ui/

    blender -b --factory-startup --python paint_ui.py

parchment.webp : parchemin peint 1024x1024, répétable (bruit FFT torique), fibres,
taches, mouchetures ; ton crème chaud de la palette parchemin (DESIGN.md §1.2).
"""
import os
import sys
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common as cm
import paint2d as p2

UI = os.path.join(cm.ASSETS, 'ui')


def parchment(S=1024, seed=21):
    rng = np.random.default_rng(seed)
    big = p2.fft_noise(S, S, 3.4, seed=seed)                 # nuages de teinte
    mid = p2.fft_noise(S, S, 2.2, seed=seed + 1)
    fib = p2.fft_noise(S, S, 1.4, ax=14, ay=0.7, seed=seed + 2)   # fibres horizontales
    fib2 = p2.fft_noise(S, S, 1.4, ax=0.8, ay=10, seed=seed + 3)  # trame verticale plus discrète
    t = 0.58 + (big - 0.5) * 0.5 + (mid - 0.5) * 0.22
    col = p2.ramp(t, ['#c9a46a', '#e3c58d', '#f1dfb4', '#f8ecd0'], [0.0, 0.42, 0.78, 1.0])
    col *= (1 + (fib - 0.5) * 0.16 + (fib2 - 0.5) * 0.06)[..., None]
    # fibres nettes (traits clairs et sombres fins)
    sharp = p2.fft_noise(S, S, 0.9, ax=40, ay=0.5, seed=seed + 4)
    col = p2.blend(col, p2.hex_rgb('#fbf1d6'), p2.smoothstep(0.78, 0.9, sharp) * 0.35)
    col = p2.blend(col, p2.hex_rgb('#a8834f'), p2.smoothstep(0.24, 0.12, sharp) * 0.22)
    # taches d'humidité aux bords auréolés (répétables)
    stain = np.zeros((S, S), np.float32)
    ring = np.zeros((S, S), np.float32)
    for _ in range(4):
        cy, cx = rng.random() * S, rng.random() * S
        dy, dx = p2.wrap_dist(S, S, cy, cx)
        r0 = 90 + rng.random() * 140
        wob = p2.fft_noise(S, S, 2.6, seed=int(rng.integers(1000))) - 0.5
        d = np.sqrt(dx ** 2 + dy ** 2) / r0 + wob * 0.5
        stain = np.maximum(stain, p2.smoothstep(1.0, 0.6, d) * (0.4 + rng.random() * 0.4))
        ring = np.maximum(ring, np.exp(-((d - 0.98) / 0.04) ** 2) * 0.7)
    col = p2.blend(col, p2.hex_rgb('#c9a46a'), stain * 0.22)
    col = p2.blend(col, p2.hex_rgb('#9a7442'), ring * 0.12)
    # mouchetures (foxing)
    spk = np.zeros((S, S), np.float32)
    for _ in range(160):
        cy, cx = rng.random() * S, rng.random() * S
        dy, dx = p2.wrap_dist(S, S, cy, cx)
        r = 0.8 + rng.random() * 2.6
        spk = np.maximum(spk, p2.smoothstep(r, r * 0.4, np.sqrt(dx ** 2 + dy ** 2)) * (0.3 + rng.random() * 0.5))
    col = p2.blend(col, p2.hex_rgb('#8a5a2b'), spk * 0.55)
    # léger grain de papier
    grain = rng.random((S, S)).astype(np.float32)
    col *= (0.985 + grain * 0.03)[..., None]
    return np.clip(col, 0, 1)


def main():
    os.makedirs(UI, exist_ok=True)
    img = p2.to_blender_image('parchment', parchment())
    out = os.path.join(UI, 'parchment.webp')
    p2.save_webp(img, out, 84)
    size = os.path.getsize(out)
    # aperçu 2x2 pour vérifier la répétition
    prev = os.path.join(cm.PREVIEWS, 'ui_parchment_tile.webp')
    arr = np.array(img.pixels[:], np.float32).reshape(1024, 1024, 4)[::-1, :, :3]
    tiled = np.tile(arr[::2, ::2], (2, 2, 1))
    p2.save_webp(p2.to_blender_image('tile_prev', tiled), prev, 85)
    m = cm.manifest_load()
    found = False
    for e in m.get('ui', []):
        if e.get('id') == 'parchment':
            e.update(status='done', bytes=size)
            found = True
    if found:
        cm.manifest_update('ui', 'parchment', status='done', bytes=size)
    print(f'OK parchment {size / 1024:.0f} Ko -> {out}')


if __name__ == '__main__':
    main()
