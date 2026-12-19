# [claude-build] Les sons de la trouvaille, l'animation commune des coffres a objet des trois donjons (demande de Luca, 2026-12-16 : « comme dans
# les jeux Zelda ») : tout est synthetise ici, aucun son ni air repris d'un jeu.
#  - ouverture : le couvercle qui se souleve (bois sourd) et une lumiere qui monte du coffre (souffle clair qui monte, clochettes) ;
#  - fanfare : quatre notes de harpe qui montent, puis un accord tenu, scintillant, au moment ou le joueur leve l'objet.
# Ecrit deux .ogg dans les assets du mod ; meme graine, memes fichiers.
#   python atelier/scripts/son_trouvaille.py           (demande numpy et soundfile)
from pathlib import Path

import numpy as np
import soundfile as sf

TAUX = 44100
SORTIE = Path(__file__).resolve().parents[1] / "donjon/arene/src/main/resources/assets/donjon/sounds/trouvaille"


def temps(duree):
    return np.arange(int(duree * TAUX)) / TAUX


def note(nom):
    """Frequence d'une note (C4 = do du milieu)."""
    gamme = {"C": -9, "D": -7, "E": -5, "F": -4, "G": -2, "A": 0, "B": 2}
    return 440.0 * 2 ** ((gamme[nom[0]] + 12 * (int(nom[-1]) - 4)) / 12)


def harpe(f, duree, eclat=1.0):
    """Une corde pincee : quelques harmoniques qui s'eteignent, les aigues plus vite."""
    t = temps(duree)
    x = sum((0.6 ** k) * np.sin(2 * np.pi * f * (k + 1) * t) * np.exp(-t * (3 + 2.5 * k)) for k in range(5))
    attaque = np.minimum(1, t / 0.004)
    return eclat * x * attaque


def cloche(f, duree):
    """Une clochette : partiels inharmoniques, longue resonance."""
    t = temps(duree)
    return sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-t * d) for r, a, d in ((1, 1, 2.2), (2.76, 0.45, 3.5), (5.4, 0.25, 6), (8.9, 0.1, 9)))


def place(piste, x, depart):
    i = int(depart * TAUX)
    piste[i:i + len(x)] += x[: len(piste) - i]


def normer(x, crete=0.89):
    return (x / (np.max(np.abs(x)) + 1e-9) * crete).astype(np.float32)


def ouverture(rng):
    d = 2.2
    t = temps(d)
    p = np.zeros(len(t))
    bruit = rng.standard_normal(len(t))
    spectre = np.fft.rfft(bruit)
    f = np.fft.rfftfreq(len(t), 1 / TAUX)
    sourd = np.fft.irfft(spectre * np.exp(-0.5 * ((f - 120) / 60) ** 2), len(t))       # le bois du couvercle, sourd
    p += 0.9 * sourd * np.exp(-t * 6) * np.minimum(1, t / 0.02)
    souffle = np.zeros(len(t))                                                          # un souffle clair qui monte (balayage de 600 a 3000 Hz)
    for k in range(0, len(t) - 4096, 2048):
        fenetre = bruit[k:k + 4096] * np.hanning(4096)
        centre = 600 + 2400 * (k / len(t)) ** 1.5
        s = np.fft.rfft(fenetre)
        ff = np.fft.rfftfreq(4096, 1 / TAUX)
        souffle[k:k + 4096] += np.fft.irfft(s * np.exp(-0.5 * ((ff - centre) / (centre * 0.15)) ** 2), 4096)
    p += 0.5 * souffle * np.minimum(1, t / 0.8) * np.minimum(1, (d - t) / 0.5)
    for k in range(14):                                                                 # des clochettes de plus en plus serrees et aigues
        depart = 0.35 + 1.5 * (k / 14) ** 0.8 + 0.03 * rng.random()
        place(p, 0.12 * cloche(note(rng.choice(["E6", "G6", "A6", "C6", "D6"])) * (1 + 0.5 * k / 14), 1.2), depart)
    return normer(p * np.minimum(1, (d - t) / 0.3))


def fanfare(rng):
    d = 3.0
    p = np.zeros(int(d * TAUX))
    for k, (n, depart) in enumerate((("D5", 0.0), ("F5", 0.12), ("A5", 0.24), ("C6", 0.36))):     # quatre notes qui montent
        place(p, harpe(note(n), 1.2, 0.8 + 0.1 * k), depart)
    for n in ("F5", "A5", "C6", "E6"):                                                            # l'accord tenu, en arpege tres serre
        place(p, harpe(note(n), 2.4, 1.0), 0.52 + 0.015 * "FACE".index(n[0]))
        t = temps(2.4)
        tenu = 0.25 * np.sin(2 * np.pi * note(n) * t) * np.minimum(1, t / 0.15) * np.exp(-t * 1.1)  # une nappe douce sous l'accord
        place(p, tenu, 0.52)
    for k in range(10):                                                                           # le scintillement
        place(p, 0.1 * cloche(note(rng.choice(["E6", "F6", "A6", "C6"])) * 2, 1.0), 0.6 + 0.16 * k + 0.04 * rng.random())
    t = temps(d)
    return normer(p * np.minimum(1, (d - t) / 0.4))


def main():
    rng = np.random.default_rng(20261216)
    SORTIE.mkdir(parents=True, exist_ok=True)
    for nom, x in (("ouverture", ouverture(rng)), ("fanfare", fanfare(rng))):
        sf.write(SORTIE / f"{nom}.ogg", x, TAUX, format="OGG", subtype="VORBIS")
    print(f"sons de la trouvaille ecrits dans {SORTIE}")


if __name__ == "__main__":
    main()
