#!/usr/bin/env python3
"""Prépare et contrôle le morceau du Domaine impérial (voir mod/docs/musiques.md, « Boucle du Domaine impérial »).

    python mod/tools/musique_domaine.py preparer SOURCE.wav SORTIE.ogg   fabrique le .ogg, écrit ses points de boucle
    python mod/tools/musique_domaine.py verifier SORTIE.ogg [--extrait X.wav]   mesure le raccord sur trois tours

SOURCE : le morceau décodé tel quel (ffmpeg -i source.webm -ac 2 -ar 44100 -c:a pcm_f32le source.wav).

Le morceau fait 24 mesures à 120 BPM (48 s) puis un accord final qui s'éteint. La boucle remplace cet accord par le premier
temps du début. Comme la dernière note de flûte est encore tenue à cet endroit, la couper s'entendrait : le fichier contient
donc un premier tour propre, puis les premières mesures du tour suivant avec la résonance de cette note par-dessus. Le saut du
jeu (LoopedPcm) se fait deux mesures plus loin, entre deux passages identiques. numpy, soundfile et ffmpeg seulement.
"""

import argparse
import json
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
import soundfile as sf

import boucles_musique as B

PISTE = "music.domaine.hogwarts_day"
BPM, MESURES = 120.0, 24
SR = 44100
CIBLE_LUFS = -17.8  # le thème de la cité, mesuré par ebur128
CRETE_MAX_DB = -1.0
SEUIL_SILENCE = 10 ** (-50 / 20)
AVANCE_S = 0.011  # le début attaque 11 ms plus tard sur la grille que les accords de la fin : le tour est raccourci d'autant
SORTIE_S = 0.040  # la fin du tour s'efface en 40 ms...
SORTIE_APRES_S = 0.008  # ...finis 8 ms après le retour, avant l'attaque de l'accord final
RESONANCE_S = 1.6  # durée de la résonance ajoutée (-60 dB)
REPRISE_MESURES = 2  # le saut du jeu se fait après ce nombre de mesures du tour suivant
FONDU_S = 0.050


def lufs(x):
    with tempfile.TemporaryDirectory() as d:
        f = Path(d) / "x.wav"
        sf.write(f, x, SR, subtype="FLOAT")
        r = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-i", str(f), "-af", "ebur128=peak=true", "-f", "null", "-"],
                           capture_output=True, text=True, encoding="utf-8", errors="replace").stderr
    resume = r[r.rindex("Summary:"):]
    return float(resume.split("I:")[1].split()[0]), float(resume.split("Peak:")[1].split()[0])


def preparer(source, sortie):
    x, sr = sf.read(source, dtype="float64", always_2d=True)
    assert sr == SR and x.shape[1] == 2, "source attendue : 44,1 kHz stéréo"
    premier = int(np.argmax(np.abs(x).max(1) > SEUIL_SILENCE))
    x = x[max(0, premier - int(0.005 * SR)):]
    tour = int(round((MESURES * 4 * 60 / BPM - AVANCE_S) * SR))
    sortie_n = int(SORTIE_S * SR)
    coupe = tour + int(SORTIE_APRES_S * SR) - sortie_n

    # la fin du tour, effacée avant l'accord final, et la résonance qui prend sa place
    t = (np.arange(sortie_n) + 1) / (sortie_n + 1) * np.pi / 2
    fin = x[:coupe + sortie_n].copy()
    fin[coupe:] *= np.cos(t)[:, None]
    n = int(RESONANCE_S * SR)
    bruit = np.random.default_rng(1).standard_normal((n, 2)) * np.exp(-6.9 * np.arange(n) / n)[:, None]
    morceau = fin[coupe - SR // 2:]
    taille = 1 << int(np.ceil(np.log2(len(morceau) + n)))
    resonance = np.fft.irfft(np.fft.rfft(morceau, taille, axis=0) * np.fft.rfft(bruit, taille, axis=0), taille, axis=0)[SR // 2:]
    resonance = resonance[:n]
    reference = np.sqrt(np.mean(x[coupe - SR // 10:coupe] ** 2))
    resonance *= 0.8 * reference / np.sqrt(np.mean(resonance[:SR // 10] ** 2))
    resonance[:sortie_n] *= np.sin(t)[:, None]
    resonance[-SR // 10:] *= np.linspace(1, 0, SR // 10)[:, None]

    reprise = int(round(REPRISE_MESURES * 4 * 60 / BPM * SR))
    fondu = int(FONDU_S * SR)
    marge = SR // 2
    y = np.concatenate([x[:tour], x[:reprise + marge]])
    y[coupe:tour] = 0
    y[coupe:coupe + sortie_n] += fin[coupe:]
    y[coupe:coupe + n] += resonance

    niveau, _ = lufs(y[:tour])
    y *= 10 ** ((CIBLE_LUFS - niveau) / 20)
    _, crete = lufs(y)
    if crete > CRETE_MAX_DB:
        y *= 10 ** ((CRETE_MAX_DB - crete) / 20)
    sortie.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as d:
        wav = Path(d) / "x.wav"
        sf.write(wav, y, SR, subtype="FLOAT")
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(wav), "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
                        "-c:a", "libvorbis", "-q:a", "6", str(sortie)], check=True)

    points = json.loads(B.POINTS.read_text(encoding="utf-8"))
    points[PISTE] = {"sha256": B.empreinte(sortie), "sampleRate": SR, "frames": len(sf.read(sortie)[0]), "loopStart": reprise,
                     "loopEnd": reprise + tour, "crossfade": fondu, "bpm": BPM, "bars": MESURES}
    B.POINTS.write_text(json.dumps(points, indent=2) + "\n", encoding="utf-8", newline="\n")


def niveaux(x, pas):
    m = len(x) // pas
    return 10 * np.log10(np.mean(x[:m * pas].reshape(m, -1) ** 2, axis=1) + 1e-12)


def verifier(fichier, extrait):
    p = json.loads(B.POINTS.read_text(encoding="utf-8"))[PISTE]
    x, sr = B.lire(fichier)
    x = x.astype(np.float64)
    echecs = []

    def note(nom, valeur, ok):
        print("%-58s %-34s %s" % (nom, valeur, "OK" if ok else "ÉCHEC"))
        if not ok:
            echecs.append(nom)

    note("empreinte et longueur", p["sha256"][:12], B.empreinte(fichier) == p["sha256"] and len(x) == p["frames"])
    debut, fin, fondu = p["loopStart"], p["loopEnd"], p["crossfade"]
    tour = fin - debut
    # trois tours comme LoopedPcm les joue
    corps = np.concatenate([x[debut:fin - fondu], B.fondu(x, debut, fin, fondu)])
    son = np.concatenate([x[:fin - fondu], B.fondu(x, debut, fin, fondu), corps, corps, x[debut:debut + 10 * sr]])
    i, crete = lufs(son)
    note("volume perçu (cité %.1f LUFS) et crête vraie" % CIBLE_LUFS, "%.1f LUFS, %.1f dBTP" % (i, crete), abs(i - CIBLE_LUFS) < 1 and crete < -0.5)

    mono = son.mean(1)
    temps, env, _ = B.attaques(mono.astype(np.float32), sr)
    sauts = np.abs(np.diff(son, axis=0)).max(1)
    quart = niveaux(son, sr // 4)
    temps_barres = [k * tour for k in (1, 2, 3)]
    naturelles = [k * sr * 2 for k in range(1, MESURES)]

    def ecart(b):
        n = int(B.FENETRE_S * sr)
        return B.ecarts_raccord(son[b - n:b], son[b:b + n], sr)

    e_nat, s_nat = zip(*[ecart(b) for b in naturelles])
    for k, b in enumerate(temps_barres, 1):
        zone = sauts[b - sr // 10:b + sr // 10].max()
        note("tour %d : clic au retour (saut max, 99,9e centile)" % k, "%.4f / %.4f" % (zone, np.percentile(sauts, 99.9)), zone <= np.percentile(sauts, 99.9))
        jeu = b + debut
        zone = sauts[jeu - fondu - 50:jeu + 50].max()
        meme = sauts[debut + tour * (k - 1) - fondu - 50:debut + tour * (k - 1) + 50].max()
        note("tour %d : clic au saut du jeu (saut max, même endroit avant)" % k, "%.4f / %.4f" % (zone, meme), zone <= meme * 1.5 + 0.002)
        e, s = ecart(b)
        note("tour %d : marche de volume (entre barres du morceau)" % k, "%+.1f dB (%+.1f à %+.1f)" % (e, min(e_nat), max(e_nat)), min(e_nat) <= e <= max(e_nat))
        note("tour %d : écart de timbre (max du morceau)" % k, "%.1f / %.1f dB" % (s, max(s_nat)), s <= max(s_nat))
        autour = quart[int((b / sr - 2) * 4):int((b / sr + 2) * 4)]
        note("tour %d : trou (quart de seconde le plus faible, ±2 s)" % k, "%.1f / %.1f dB" % (autour.min(), np.percentile(quart, 1)), autour.min() >= np.percentile(quart, 1) - 1)
        # rythme : les accords de la coda (à 6, 5, 3 et 2 s du retour), le retour, puis les temps suivants, sur la même grille
        coda = [attaque(temps, env, b / sr - d) + d for d in (6, 5, 3, 2)]
        suite = [attaque(temps, env, b / sr + d) - d for d in (0, 2.5, 3, 3.5, 4)]
        d = 1000 * (np.median(suite) - np.median(coda))
        note("tour %d : rythme (temps d'après contre accords d'avant)" % k, "%+.1f ms" % d, abs(d) <= 15)
    note("longueur du tour", "%.3f s pour %d mesures" % (tour / sr, MESURES), abs(tour / sr - MESURES * 4 * 60 / BPM) <= 0.015)
    if extrait:
        b = tour
        extrait.parent.mkdir(parents=True, exist_ok=True)
        sf.write(extrait, son[b - 10 * sr:b + 10 * sr], sr, subtype="PCM_16")
        print("extrait (10 s avant, 10 s après le retour) : %s" % extrait)
    return echecs


def attaque(temps, env, instant):
    """Instant (s) de l'attaque la plus forte à moins de 80 ms."""
    sel = np.abs(temps - instant) < 0.080
    return float(temps[sel][np.argmax(env[sel])])


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    s = a.add_subparsers(dest="quoi", required=True)
    p = s.add_parser("preparer")
    p.add_argument("source", type=Path)
    p.add_argument("sortie", type=Path)
    v = s.add_parser("verifier")
    v.add_argument("sortie", type=Path)
    v.add_argument("--extrait", type=Path)
    args = a.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    if args.quoi == "preparer":
        preparer(args.source, args.sortie)
    echecs = verifier(args.sortie, getattr(args, "extrait", None))
    sys.exit(1 if echecs else 0)


if __name__ == "__main__":
    main()
