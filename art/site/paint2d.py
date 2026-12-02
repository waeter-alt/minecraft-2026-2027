"""Peinture 2D procédurale en numpy (textures répétables, décalques, parchemin).

Toutes les fonctions travaillent en flottants sRGB [0, 1], tableaux (h, w, c),
ligne 0 = haut de l'image. to_blender_image() retourne l'image (origine en bas).
Le bruit est généré par filtrage FFT : il est donc naturellement répétable.
"""
import numpy as np


def hex_rgb(h):
    h = h.lstrip('#')
    return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)], dtype=np.float32)


def ramp(t, hexes, positions=None):
    t = np.clip(t, 0, 1)
    cols = np.stack([hex_rgb(h) for h in hexes])
    n = len(hexes)
    pos = np.linspace(0, 1, n) if positions is None else np.array(positions)
    out = np.empty(t.shape + (3,), np.float32)
    for c in range(3):
        out[..., c] = np.interp(t, pos, cols[:, c])
    return out


def fft_noise(h, w, beta=2.0, ax=1.0, ay=1.0, seed=0, lowcut=1.0):
    """Bruit 1/f^beta répétable. ax > 1 étire le motif le long de x (fréquences x écrasées)."""
    rng = np.random.default_rng(seed)
    wn = rng.standard_normal((h, w))
    fy = np.fft.fftfreq(h)[:, None] * h
    fx = np.fft.fftfreq(w)[None, :] * w
    f = np.sqrt((fx / ax) ** 2 + (fy / ay) ** 2)
    f[0, 0] = 1.0
    amp = 1.0 / np.maximum(f, lowcut) ** (beta / 2)
    amp[0, 0] = 0
    out = np.real(np.fft.ifft2(np.fft.fft2(wn) * amp))
    out -= out.min()
    out /= max(out.max(), 1e-6)
    return out.astype(np.float32)


def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def blend(base, col, a):
    a = np.asarray(a, np.float32)
    if a.ndim == base.ndim - 1:
        a = a[..., None]
    return base * (1 - a) + np.asarray(col, np.float32) * a


def wrap_dist(h, w, cy, cx):
    """Distances (dy, dx) répétables (tore) au point (cy, cx)."""
    yy = np.arange(h)[:, None] - cy
    xx = np.arange(w)[None, :] - cx
    yy = (yy + h / 2) % h - h / 2
    xx = (xx + w / 2) % w - w / 2
    return yy.astype(np.float32), xx.astype(np.float32)


def blur(a, r):
    """Flou gaussien répétable (FFT)."""
    if r <= 0:
        return a
    h, w = a.shape[:2]
    fy = np.fft.fftfreq(h)[:, None]
    fx = np.fft.fftfreq(w)[None, :]
    g = np.exp(-2 * (np.pi * r) ** 2 * (fx ** 2 + fy ** 2))
    if a.ndim == 2:
        return np.real(np.fft.ifft2(np.fft.fft2(a) * g)).astype(np.float32)
    return np.stack([np.real(np.fft.ifft2(np.fft.fft2(a[..., c]) * g)) for c in range(a.shape[2])], -1).astype(np.float32)


def to_blender_image(name, rgb, alpha=None):
    import bpy
    h, w = rgb.shape[:2]
    a = np.ones((h, w), np.float32) if alpha is None else alpha
    px = np.concatenate([np.clip(rgb, 0, 1), np.clip(a, 0, 1)[..., None]], -1)[::-1]
    img = bpy.data.images.new(name, w, h, alpha=alpha is not None)
    img.pixels.foreach_set(px.astype(np.float32).ravel())
    img.update()
    return img


def save_webp(img, path, quality=85):
    img.filepath_raw = path
    img.file_format = 'WEBP'
    img.save(filepath=path, quality=quality)
    img.filepath_raw = path


# ------------------------------------------------------------------ bois de table répétable
WALNUT = ['#2a160b', '#3e2213', '#6b3f22', '#8a5530', '#b9773f']


def plank_tile(W=2048, H=1024, blocks_x=8, blocks_y=4, per_block=2, seed=3, palette=WALNUT):
    """Planches le long de x, `per_block` planches larges par bloc (chacune redivisée par un trait
    peint léger : on garde le rythme Minecraft de 4 lames par bloc sans effet parquet) ;
    motif répétable de blocks_x x blocks_y blocs, joints calés sur la grille des blocs."""
    rng = np.random.default_rng(seed)
    n = blocks_y * per_block
    ph = H // n
    bpx = W // blocks_x
    grain = fft_noise(H, W, 2.4, ax=12, ay=0.9, seed=seed + 1)
    fine = fft_noise(H, W, 1.1, ax=8, ay=1.0, seed=seed + 2)
    mott = fft_noise(H, W, 3.2, seed=seed + 3)
    t = np.zeros((H, W), np.float32)
    gap = np.zeros((H, W), np.float32)
    shade = np.zeros((H, W), np.float32)
    nails = np.zeros((H, W), np.float32)
    xs = np.arange(W)
    yy_all, xx_all = np.mgrid[0:H, 0:W].astype(np.float32)
    for k in range(n):
        y0, y1 = k * ph, (k + 1) * ph
        rows = slice(y0, y1)
        ly = (np.arange(ph) + 0.5) / ph
        c0 = int(rng.integers(0, blocks_x)) * bpx
        cuts = [c0]
        if rng.random() < 0.7:
            cuts.append((c0 + int(rng.integers(2, blocks_x - 1)) * bpx) % W)
        cuts = sorted(set(cuts))
        seg = np.zeros(W, np.int32)
        for c in cuts:
            seg[xs >= c] += 1
        seg = seg % len(cuts)
        seg_tone = rng.random(len(cuts)) * 0.16 - 0.08
        shift = int(rng.integers(0, W))
        g = np.roll(grain, shift, axis=1)[rows]
        ph0 = rng.random()
        wave = np.sin((ly[:, None] * 3.0 + g * 9.0 + ph0) * np.pi * 2)
        rings = smoothstep(0.55, 0.95, wave)            # traits de veinure nets, peints
        soft = 0.5 + 0.5 * wave
        tone = 0.52 + seg_tone[seg][None, :] + (rng.random() - 0.5) * 0.1
        t[rows] = tone - rings * 0.2 + (soft - 0.5) * 0.1 + (np.roll(fine, shift, 1)[rows] - 0.5) * 0.14
        # biseau peint de la planche : arête haute claire, bas plus sombre
        shade[rows] = ((1 - smoothstep(0.0, 0.1, ly)) * 0.22 - smoothstep(0.8, 1.0, ly) * 0.18)[:, None]
        # trait de séparation léger au milieu (rythme 4 lames / bloc)
        mid = np.exp(-((ly - 0.5) / 0.012) ** 2)
        shade[rows] -= (mid * 0.16)[:, None]
        shade[rows] += (np.exp(-((ly - 0.52) / 0.02) ** 2) * 0.08)[:, None]
        gp = np.maximum(1 - smoothstep(0.0, 0.03, ly), smoothstep(0.975, 1.0, ly))
        gap[rows] = np.maximum(gap[rows], gp[:, None])
        for c in cuts:
            d = np.abs(((xs - c + W / 2) % W) - W / 2)
            gap[rows] = np.maximum(gap[rows], (1 - smoothstep(1.0, 3.5, d))[None, :] * 0.9)
            shade[rows] += ((1 - smoothstep(3, 18, d)) * 0.08)[None, :]
            for side in (-1, 1):
                cx = (c + side * 12) % W
                for cy in (y0 + ph * 0.25, y0 + ph * 0.75):
                    yy = np.arange(int(cy) - 7, int(cy) + 8) % H
                    xx = np.arange(int(cx) - 7, int(cx) + 8) % W
                    r = np.sqrt((np.arange(-7, 8)[:, None] + int(cy) - cy) ** 2
                                + (np.arange(-7, 8)[None, :] + int(cx) - cx) ** 2)
                    nails[np.ix_(yy, xx)] = np.maximum(nails[np.ix_(yy, xx)], 1 - smoothstep(3.0, 4.4, r))
        # nœud du bois (un plank sur trois)
        if rng.random() < 0.35:
            kx, ky = rng.random() * W, y0 + ph * (0.3 + rng.random() * 0.4)
            dx = ((xx_all[rows] - kx + W / 2) % W - W / 2) / 3.2
            dy = yy_all[rows] - ky
            r = np.sqrt(dx ** 2 + dy ** 2)
            knot = 1 - smoothstep(5, 9, r)
            ring = np.exp(-((r - 13) / 3) ** 2) * 0.6
            t[rows] -= knot * 0.3 + ring * 0.15
    t += (mott - 0.5) * 0.2
    col = ramp(t, palette)
    col *= (1 + shade)[..., None]
    col = blend(col, hex_rgb('#1a0d06'), gap * 0.9)
    # clous : tête de fer sombre avec point de lumière
    col = blend(col, hex_rgb('#2e2f34'), nails)
    # rayures claires fines
    scr = fft_noise(H, W, 0.6, ax=30, ay=0.3, seed=seed + 7)
    col = blend(col, hex_rgb('#b9773f'), smoothstep(0.86, 0.95, scr) * 0.3)
    return np.clip(col, 0, 1)
