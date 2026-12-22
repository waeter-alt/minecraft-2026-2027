# [claude-build] Les sons de la roue du butin (ButinRoueEcran), synthetises ici, rien de repris d'un jeu :
#  - clic : un petit toc sec de cliquet, joue a chaque case qui passe le repere (le jeu le monte en hauteur quand la bande ralentit) ;
#  - revele : l'objet gagne, un accord bref et brillant (le jeu le monte d'un cran par rarete).
#   python atelier/scripts/son_butin.py           (demande numpy et soundfile)
from pathlib import Path

import numpy as np
import soundfile as sf

TAUX = 44100
SORTIE = Path(__file__).resolve().parents[1] / "donjon/arene/src/main/resources/assets/donjon/sounds/butin"


def temps(d):
    return np.arange(int(d * TAUX)) / TAUX


def normer(x, crete=0.85):
    return (x / (np.max(np.abs(x)) + 1e-9) * crete).astype(np.float32)


def clic(rng):
    t = temps(0.05)
    bruit = rng.standard_normal(len(t)) * np.exp(-t * 400)
    toc = np.sin(2 * np.pi * 2300 * t) * np.exp(-t * 180) + 0.5 * np.sin(2 * np.pi * 3700 * t) * np.exp(-t * 260)
    return normer(0.35 * bruit + toc)


def revele(rng):
    d = 1.6
    t = temps(d)
    p = np.zeros(len(t))
    for k, f in enumerate((523.25, 659.25, 783.99, 1046.5)):        # do majeur, en arpege tres serre
        u = np.clip(t - 0.03 * k, 0, None)
        p += (u > 0) * sum((0.55 ** h) * np.sin(2 * np.pi * f * (h + 1) * u) * np.exp(-u * (2.2 + 1.8 * h)) for h in range(4))
    for k in range(8):                                                # scintillement
        u = np.clip(t - 0.08 - 0.09 * k - 0.02 * rng.random(), 0, None)
        f = 2093 * (1 + 0.5 * rng.random())
        p += 0.12 * (u > 0) * np.sin(2 * np.pi * f * u) * np.exp(-u * 9)
    return normer(p * np.minimum(1, (d - t) / 0.3))


def main():
    rng = np.random.default_rng(20261218)
    SORTIE.mkdir(parents=True, exist_ok=True)
    for nom, x in (("clic", clic(rng)), ("revele", revele(rng))):
        sf.write(SORTIE / f"{nom}.ogg", x, TAUX, format="OGG", subtype="VORBIS")
    print(f"sons du butin ecrits dans {SORTIE}")


if __name__ == "__main__":
    main()
