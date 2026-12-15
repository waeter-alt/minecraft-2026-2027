#!/usr/bin/env python3
"""Contrôle du centrage de la roue des largages (arènes retours 3, critère 16).

Lit les captures UiShot `arene-roue-cases_*.png` (un objet par case sur un fond magenta pur) et mesure, pour chaque case,
l'écart entre le milieu de ce qui n'est pas magenta et le milieu de la case. Échoue au-delà d'un pixel GUI, si un objet
touche le bord de sa case ou si une case est vide.

    python tools/controle_roue.py [dossier des captures, défaut run/client/uishot/out]
"""
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image

KEY = (255, 0, 255)
TOLERANCE = 1.0


def runs(flags):
    """Les intervalles [début, fin[ de valeurs vraies."""
    edges = np.flatnonzero(np.diff(np.concatenate(([0], flags.astype(np.int8), [0]))))
    return list(zip(edges[::2], edges[1::2]))


def check(path):
    scale = int(re.search(r"_s(\d+)\.png$", path.name).group(1))
    mask = (np.asarray(Image.open(path).convert("RGB")) == KEY).all(axis=2)
    cells, failures = 0, []
    for x0, x1 in runs(mask.any(axis=0)):
        for y0, y1 in runs(mask[:, x0:x1].any(axis=1)):
            cells += 1
            name = f"case {cells}"
            item = ~mask[y0:y1, x0:x1]
            if not item.any():
                failures.append(f"{name} : vide")
                continue
            ys, xs = np.nonzero(item)
            dx = ((xs.min() + xs.max() + 1) / 2 - (x1 - x0) / 2) / scale
            dy = ((ys.min() + ys.max() + 1) / 2 - (y1 - y0) / 2) / scale
            width, height = (xs.max() + 1 - xs.min()) / scale, (ys.max() + 1 - ys.min()) / scale
            print(f"  {path.name} {name}: {width:.1f} x {height:.1f}, écart {dx:+.2f} ; {dy:+.2f} px GUI")
            if abs(dx) > TOLERANCE or abs(dy) > TOLERANCE:
                failures.append(f"{name} : décalée de {dx:+.2f} ; {dy:+.2f}")
            if xs.min() == 0 or ys.min() == 0 or xs.max() == x1 - x0 - 1 or ys.max() == y1 - y0 - 1:
                failures.append(f"{name} : touche le bord")
    if cells < 2:
        failures.append(f"{cells} case(s) trouvée(s), au moins 2 attendues")
    return [f"{path.name} {failure}" for failure in failures]


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    folder = Path(sys.argv[1] if len(sys.argv) > 1 else "run/client/uishot/out")
    shots = sorted(folder.glob("arene-roue-cases_*.png"))
    if not shots:
        print(f"ÉCHEC : aucune capture arene-roue-cases dans {folder}")
        return 1
    failures = [failure for shot in shots for failure in check(shot)]
    for failure in failures:
        print(f"ÉCHEC : {failure}")
    if not failures:
        print(f"OK : {len(shots)} capture(s), tous les objets centrés à {TOLERANCE:g} px GUI près")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
