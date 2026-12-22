# [claude-build] Les bruitages des monstres du Donjon Suspendu (demande de Luca, 2026-12-13 : « les monstres font toujours un bruit de zombie, cree-leur
# un nouveau bruitage »). Tout est synthetise ici (aucun son repris d'un jeu) dans la DA du donjon, racines et ecorce :
#  - la sentinelle de racines (un zombie) : gemissement de vieux bois qui grince, ecorce qui craque quand on la frappe, effondrement en eclats, pas lourds et etouffes ;
#  - l'archer d'ecorce (un squelette) : cliquetis de brindilles seches, branche qui claque, il s'effrite en mourant, pas qui froissent des feuilles.
# Ecrit des .ogg mono (positionnes dans le monde) dans les assets du mod ; meme graine, memes fichiers. Les fichiers sont petits : ils vont dans le jar
# (les musiques, elles, n'y vont jamais : voir mod/docs/musiques.md).
#   python atelier/scripts/bruitages_racines.py           (demande numpy et soundfile)
from pathlib import Path

import numpy as np
import soundfile as sf

TAUX = 44100
SORTIE = Path(__file__).resolve().parents[1] / "donjon/arene/src/main/resources/assets/donjon/sounds/monstres"


# ---------------------------------------------------------------- briques
def temps(duree):
    return np.arange(int(duree * TAUX)) / TAUX


def filtre(x, bandes, pente=0.0):
    """Faconne le spectre de x : une somme de bosses gaussiennes (frequence, largeur, gain), plus un plancher qui monte ou descend (pente en dB/octave depuis 1 kHz)."""
    n = len(x)
    f = np.fft.rfftfreq(n, 1 / TAUX)
    gain = np.zeros_like(f)
    for centre, largeur, g in bandes:
        gain += g * np.exp(-0.5 * ((f - centre) / largeur) ** 2)
    if pente:
        gain *= (np.maximum(f, 20) / 1000.0) ** (pente / 6.02)
    return np.fft.irfft(np.fft.rfft(x) * gain, n)


def enveloppe(n, attaque, chute, forme=3.0):
    t = np.arange(n) / TAUX
    e = np.minimum(1.0, t / max(attaque, 1e-4))
    fin = n / TAUX
    e *= np.clip(1 - np.maximum(0, t - (fin - chute)) / max(chute, 1e-4), 0, 1) ** forme if chute else 1
    return e


def grincement(rng, duree, f0, f1, corps, rugosite=0.3, sous=0.0):
    """Le bois qui frotte (adherence-glissement) : un train d'impulsions dont la cadence glisse de f0 a f1 Hz, irregulier, dans la caisse du bois (corps)."""
    t = temps(duree)
    cadence = f0 + (f1 - f0) * (0.5 - 0.5 * np.cos(np.pi * t / duree))           # glissement doux
    cadence *= 1 + rugosite * np.convolve(rng.standard_normal(len(t)), np.ones(800) / 800, "same") * 8
    phase = np.cumsum(np.maximum(cadence, 4) / TAUX)
    x = np.zeros(len(t))
    pics = np.nonzero(np.diff(np.floor(phase)) > 0)[0]
    x[pics] = 0.6 + 0.4 * rng.random(len(pics))
    impulsion = np.exp(-np.arange(200) / 25.0)
    x = np.convolve(x, impulsion)[: len(t)]
    x += 0.04 * rng.standard_normal(len(t))
    y = filtre(x, corps)
    if sous:                                                                        # le fond, plus grave et plus sourd
        y += sous * filtre(x, [(90, 40, 1.0), (160, 50, 0.6)])
    return y


def craquement(rng, duree, eclats, clair=1.0):
    """L'ecorce qui casse : un coup sec, puis des eclats de plus en plus espaces."""
    n = int(duree * TAUX)
    x = np.zeros(n)
    instants = np.sort(np.concatenate([[0.0], rng.exponential(duree / 4, eclats)]))
    for k, t0 in enumerate(instants[instants < duree * 0.9]):
        i = int(t0 * TAUX)
        longueur = int((0.03 if k == 0 else 0.008 + 0.012 * rng.random()) * TAUX)
        bruit = rng.standard_normal(longueur) * np.exp(-np.arange(longueur) / (longueur / 4))
        x[i:i + longueur] += bruit[: n - i] * (1.0 if k == 0 else 0.35 + 0.4 * rng.random())
    return filtre(x, [(700 * clair, 300, 1.0), (1800 * clair, 600, 0.8), (3500 * clair, 1200, 0.4 * clair), (250, 100, 0.5)])


def froissement(rng, duree, grains, bandes):
    """Des feuilles ou des brindilles froissees : du bruit en grains courts."""
    n = int(duree * TAUX)
    x = np.zeros(n)
    for _ in range(grains):
        i = rng.integers(0, max(1, n - 2000))
        longueur = rng.integers(300, 2000)
        g = rng.standard_normal(longueur) * np.hanning(longueur) * (0.3 + rng.random())
        x[i:i + longueur] += g[: n - i]
    return filtre(x, bandes)


def cliquetis(rng, duree, coups, hauteur):
    """Des brindilles seches qui s'entrechoquent : de petits coups boises, chacun avec sa note."""
    n = int(duree * TAUX)
    x = np.zeros(n)
    t = np.arange(1500) / TAUX
    for _ in range(coups):
        i = rng.integers(0, n - 1500)
        f = hauteur * (0.7 + 0.6 * rng.random())
        coup = np.sin(2 * np.pi * f * t) * np.exp(-t * (90 + 60 * rng.random()))
        coup += 0.6 * rng.standard_normal(len(t)) * np.exp(-t * 600)
        x[i:i + 1500] += coup * (0.4 + 0.6 * rng.random())
    return filtre(x, [(hauteur, hauteur * 0.6, 1.0), (hauteur * 2.3, hauteur, 0.5)])


def coup_sourd(duree, f=55, ):
    t = temps(duree)
    return np.sin(2 * np.pi * f * t * (1 - 0.3 * t / duree)) * np.exp(-t * 18)


def fini(x, attaque=0.005, chute=0.05):
    x = x * enveloppe(len(x), attaque, chute, 1.0)
    return x / (np.max(np.abs(x)) + 1e-9) * 0.89            # -1 dB


# ---------------------------------------------------------------- les sons
BOIS_GRAVE = [(140, 50, 1.0), (330, 90, 0.9), (620, 140, 0.5), (1100, 250, 0.25)]
BOIS_SEC = [(450, 120, 0.8), (980, 220, 1.0), (2100, 500, 0.5)]


def sentinelle(rng):
    s = {}
    for k in range(3):                                   # elle gemit : un long grincement grave qui monte puis retombe
        d = 1.3 + 0.5 * rng.random()
        a = grincement(rng, d, 18 + 6 * k, 30 + 8 * rng.random(), BOIS_GRAVE, 0.35, sous=0.8)
        a *= enveloppe(len(a), 0.25, 0.5, 2.0)
        a += 0.25 * froissement(rng, d, 25, [(300, 150, 1.0), (900, 300, 0.4)])
        s[f"sentinelle_gemit{k + 1}"] = fini(a, 0.1, 0.3)
    for k in range(3):                                   # touchee : l'ecorce craque, un bref grincement de douleur
        c = craquement(rng, 0.45, 6 + 2 * k, 0.8)
        g = grincement(rng, 0.45, 45, 25, BOIS_GRAVE, 0.4) * enveloppe(int(0.45 * TAUX), 0.02, 0.3)
        s[f"sentinelle_touchee{k + 1}"] = fini(c + 0.6 * g)
    mort = np.zeros(int(2.4 * TAUX))                     # elle s'effondre : craquements en chaine, un long grincement qui descend, la chute
    mort[: int(1.2 * TAUX)] += craquement(rng, 1.2, 22, 0.9)
    g = grincement(rng, 1.8, 40, 9, BOIS_GRAVE, 0.5, sous=1.0) * enveloppe(int(1.8 * TAUX), 0.05, 1.0, 1.5)
    mort[int(0.2 * TAUX): int(0.2 * TAUX) + len(g)] += 0.8 * g
    chute = coup_sourd(0.5) + 0.5 * froissement(rng, 0.5, 40, [(400, 200, 1.0), (1500, 500, 0.5)])
    mort[int(1.8 * TAUX): int(1.8 * TAUX) + len(chute)] += chute[: len(mort) - int(1.8 * TAUX)]
    s["sentinelle_mort"] = fini(mort, 0.002, 0.3)
    for k in range(4):                                   # ses pas : un poids sourd sur la mousse, des racines qui froissent
        p = 0.7 * coup_sourd(0.25, 50 + 10 * rng.random()) + froissement(rng, 0.25, 12, [(250, 120, 1.0), (700, 250, 0.4)])
        s[f"sentinelle_pas{k + 1}"] = fini(p, 0.003, 0.08)
    return s


def archer(rng):
    s = {}
    for k in range(3):                                   # il cliquette : des brindilles seches qui s'entrechoquent, un petit grincement aigu
        d = 0.9 + 0.4 * rng.random()
        a = cliquetis(rng, d, 9 + 3 * k, 1300 + 200 * k)
        a += 0.35 * grincement(rng, d, 70, 110, BOIS_SEC, 0.3) * enveloppe(int(d * TAUX), 0.2, 0.4)
        s[f"archer_cliquette{k + 1}"] = fini(a, 0.02, 0.2)
    for k in range(3):                                   # touche : une branche seche qui claque, quelques brindilles
        c = craquement(rng, 0.3, 4 + k, 1.5)
        c += 0.4 * cliquetis(rng, 0.3, 5, 1700)
        s[f"archer_touche{k + 1}"] = fini(c)
    mort = np.zeros(int(1.8 * TAUX))                     # il s'effrite : la branche casse, les brindilles tombent et roulent, la poussiere
    mort[: int(0.4 * TAUX)] += craquement(rng, 0.4, 8, 1.5)
    mort[int(0.15 * TAUX):] += 0.7 * cliquetis(rng, 1.65, 40, 1500) * np.linspace(1, 0.2, len(mort) - int(0.15 * TAUX))
    mort += 0.3 * froissement(rng, 1.8, 60, [(3000, 1200, 1.0), (6000, 2000, 0.5)]) * np.linspace(0.3, 1, len(mort))
    s["archer_mort"] = fini(mort, 0.002, 0.4)
    for k in range(4):                                   # ses pas : des feuilles seches froissees, une brindille
        p = froissement(rng, 0.2, 14, [(2500, 1000, 1.0), (5000, 1500, 0.6)]) + 0.5 * cliquetis(rng, 0.2, 1, 1400)
        s[f"archer_pas{k + 1}"] = fini(p, 0.003, 0.06)
    return s


def tous():
    rng = np.random.default_rng(20261213)
    return {**sentinelle(rng), **archer(rng)}


def main():
    SORTIE.mkdir(parents=True, exist_ok=True)
    for nom, x in tous().items():
        sf.write(SORTIE / f"{nom}.ogg", x.astype(np.float32), TAUX, format="OGG", subtype="VORBIS")
    print(f"{len(tous())} bruitages dans {SORTIE}")


if __name__ == "__main__":
    main()
