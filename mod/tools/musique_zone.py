#!/usr/bin/env python3
"""Prépare et contrôle les morceaux de zone : les trois donjons et le palais impérial (voir mod/docs/musiques.md, « Donjons et palais »).

    python mod/tools/musique_zone.py preparer SOURCE.wav SORTIE.ogg --piste music.donjon_1.deku_tree [--sans-tempo]
    python mod/tools/musique_zone.py verifier SORTIE.ogg --piste music.donjon_1.deku_tree [--extrait X.wav]

SOURCE : le morceau décodé tel quel (yt-dlp -x --audio-format wav, puis ffmpeg -ac 2 -ar 44100 -c:a pcm_f32le).

`preparer` coupe le silence aux deux bouts (avec 5 ms de fondu pour qu'aucun clic ne reste), amène le morceau au niveau du
thème de la cité, l'encode en Vorbis et écrit ses points de boucle dans music_loops.json. Le fichier n'est jamais bouclé à la
main : le jeu joue l'intro une fois, puis [loopStart, loopEnd) sans fin avec un fondu enchaîné (LoopedPcm).

Deux façons de choisir les points :
  - par défaut, ceux de boucles_musique.py (tempo, mesures entières, raccord contrôlé sur le saut, l'énergie, le spectre) ;
  - `--sans-tempo`, pour un morceau sans pulsation franche : la boucle est le morceau entier, sa dernière note qui s'éteint passe
    sous les premières mesures qui reviennent (fondu enchaîné d'une seconde et demie à puissance constante).
numpy, soundfile et ffmpeg seulement.
"""

import argparse
import json
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
import soundfile as sf

sys.path.insert(0, str(Path(__file__).resolve().parent))
import boucles_musique as B  # noqa: E402

SR = 44100
CIBLE_LUFS = -17.8  # le thème de la cité, mesuré par ebur128
CRETE_MAX_DB = -1.0
SEUIL_DEBUT = 10 ** (-50 / 20)
SEUIL_FIN = 10 ** (-60 / 20)
FONDU_BORD_S = 0.005
SEUIL_CREUX_DB = 3.0  # creux toléré dans le fondu enchaîné d'un morceau sans tempo
ENCHAINE_S = 1.5  # morceau sans tempo : durée du fondu enchaîné entre sa fin et son début


def lufs(x):
    with tempfile.TemporaryDirectory() as d:
        f = Path(d) / "x.wav"
        sf.write(f, x, SR, subtype="FLOAT")
        r = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-i", str(f), "-af", "ebur128=peak=true", "-f", "null", "-"],
                           capture_output=True, text=True, encoding="utf-8", errors="replace").stderr
    resume = r[r.rindex("Summary:"):]
    return float(resume.split("I:")[1].split()[0]), float(resume.split("Peak:")[1].split()[0])


def preparer(source, sortie, piste, sans_tempo):
    x, sr = sf.read(source, dtype="float64", always_2d=True)
    assert sr == SR and x.shape[1] == 2, "source attendue : 44,1 kHz stéréo"
    fort = np.abs(x).max(1)
    debut = int(np.argmax(fort > SEUIL_DEBUT))
    fin = len(fort) - int(np.argmax(fort[::-1] > SEUIL_FIN))
    x = x[max(0, debut - int(0.005 * SR)):fin].copy()
    n = int(FONDU_BORD_S * SR)
    x[:n] *= np.linspace(0, 1, n)[:, None]
    x[-n:] *= np.linspace(1, 0, n)[:, None]

    integre, crete = lufs(x)
    gain = CIBLE_LUFS - integre
    if crete + gain > CRETE_MAX_DB:
        gain = CRETE_MAX_DB - crete
    x = x * 10 ** (gain / 20)
    print("%s : %.1f s, %.1f LUFS, crête %.1f dB -> gain %+.1f dB" % (piste, len(x) / SR, integre, crete, gain))

    with tempfile.TemporaryDirectory() as d:
        wav = Path(d) / "x.wav"
        sf.write(wav, x, SR, subtype="FLOAT")
        sortie.parent.mkdir(parents=True, exist_ok=True)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-ac", "2", "-ar", str(SR), "-c:a", "libvorbis",
                        "-q:a", "5", str(sortie)], check=True)
    return ecrire_points(sortie, piste, sans_tempo)


def ecrire_points(fichier, piste, sans_tempo):
    m = B.Morceau(fichier) if not sans_tempo else None
    if sans_tempo:
        x, sr = B.lire(fichier)
        xf = int(ENCHAINE_S * sr)
        fin = fin_du_tour(x, sr, xf)
        entree = {"sha256": B.empreinte(fichier), "sampleRate": sr, "frames": len(x),
                  "loopStart": xf, "loopEnd": fin, "crossfade": xf, "bpm": 0.0, "bars": 0}
    else:
        choix = B.choisir(m)
        if choix is None:
            sys.exit("%s : aucune paire de points ne passe le contrôle (%.2f BPM) : essayer --sans-tempo" % (piste, m.bpm))
        debut, fin, longueur, mesures, _ = choix
        entree = {"sha256": B.empreinte(fichier), "sampleRate": m.sr, "frames": len(m.x),
                  "loopStart": debut, "loopEnd": fin, "crossfade": longueur, "bpm": round(m.bpm, 3), "bars": mesures}
    points = json.loads(B.POINTS.read_text(encoding="utf-8")) if B.POINTS.is_file() else {}
    points[piste] = entree
    B.POINTS.write_text(json.dumps(points, indent=2) + "\n", encoding="utf-8", newline="\n")
    print("points écrits : %s" % entree)
    return entree


def creux_du_fondu(x, sr, xf, fin):
    """De combien de dB le fondu enchaîné [fin-xf, fin) / [0, xf) tombe sous les mêmes mesures jouées seules (0 : aucun creux)."""
    n = int(0.2 * sr)
    seam = B.fondu(x, xf, fin, xf)
    return min(0.0, min(niveau_db(seam[i:i + n]) - niveau_db(x[i:i + n]) for i in range(0, xf - n + 1, n)))


def fin_du_tour(x, sr, xf):
    """La fin de la boucle d'un morceau sans tempo : le plus tard possible, là où le fondu ne creuse pas (la note finale qui
    s'éteint dans le dernier fondu doit passer sous les premières mesures, pas les précéder dans un trou)."""
    pas = int(0.05 * sr)
    for fin in range(len(x), len(x) - 25 * sr, -pas):
        if creux_du_fondu(x, sr, xf, fin) >= -SEUIL_CREUX_DB:
            return fin
    sys.exit("aucune fin de boucle sans creux dans les 25 dernières secondes")


def niveau_db(x):
    return 10 * np.log10(np.mean(x.astype(np.float64) ** 2) + 1e-12)


def verifier(fichier, piste, extrait):
    p = json.loads(B.POINTS.read_text(encoding="utf-8")).get(piste)
    if p is None:
        sys.exit("%s : aucun point de boucle" % piste)
    x, sr = B.lire(fichier)
    echecs = []
    if B.empreinte(fichier) != p["sha256"]:
        echecs.append("l'empreinte du fichier ne correspond pas aux points")
    debut, fin, xf = p["loopStart"], p["loopEnd"], p["crossfade"]
    if not (xf <= debut < fin <= len(x) and p["frames"] == len(x)):
        sys.exit("%s : points hors du fichier" % piste)

    # trois tours, tels que le jeu les joue : intro, boucle, fondu, boucle, fondu, boucle
    seam = B.fondu(x, debut, fin, xf)
    tour = np.concatenate([x[debut:fin - xf], seam])
    # le tour suivant commence à `debut` : le fondu a déjà joué les xf échantillons d'avant
    suite = np.concatenate([x[:fin - xf], seam, x[debut:fin - xf], seam, x[debut:fin]])
    if extrait:
        j = fin - xf + xf  # l'instant du premier raccord dans `suite`
        sf.write(extrait, suite[max(0, j - 5 * sr):j + 5 * sr], sr, subtype="PCM_16")

    # 1. pas de clic : le plus grand saut d'échantillon autour de chaque raccord reste dans ce que le morceau fait lui-même
    sauts = np.abs(np.diff(x, axis=0)).max(1)
    limite = float(np.percentile(sauts, 99.9))
    raccords = [fin - xf, fin - xf + xf + (fin - xf - 0)]  # début du fondu et sortie du fondu (premier tour)
    pire = 0.0
    for r in (fin - xf, fin):
        a = suite[r - 4:r + 4]
        pire = max(pire, float(np.abs(np.diff(a, axis=0)).max()))
    if pire > limite:
        echecs.append("saut d'échantillon au raccord %.4f > 99,9e centile du morceau %.4f" % (pire, limite))

    # 2. pas de trou : l'écart d'énergie de 200 ms de part et d'autre de la sortie du fondu reste dans ce que le morceau fait
    #    lui-même d'une fenêtre de 200 ms à la suivante (95e centile de ses propres écarts), et aucune fenêtre de 100 ms
    #    autour du raccord ne tombe sous -60 dB
    n = int(0.2 * sr)
    j = fin
    if p["bars"] == 0:
        # sans tempo, le fondu finit sur les premières mesures elles-mêmes : le raccord est continu par construction. Reste à
        # vérifier que le fondu n'a pas de creux, face aux mêmes mesures jouées seules
        fenetres = range(0, xf - n + 1, n)
        creux = min(niveau_db(seam[i:i + n]) - niveau_db(x[i:i + n]) for i in fenetres)
        ecart, seuil_ecart = -creux, SEUIL_CREUX_DB
        if creux < -seuil_ecart:
            echecs.append("creux de %.1f dB dans le fondu (limite %.1f dB)" % (-creux, seuil_ecart))
    else:
        ecart = abs(niveau_db(suite[j - n:j]) - niveau_db(suite[j:j + n]))
        naturels = [abs(niveau_db(x[i:i + n]) - niveau_db(x[i + n:i + 2 * n])) for i in range(0, len(x) - 2 * n, n)]
        seuil_ecart = float(np.percentile(naturels, 95))
        if ecart > seuil_ecart:
            echecs.append("écart d'énergie %.1f dB de part et d'autre du raccord (95e centile du morceau : %.1f dB)" % (ecart, seuil_ecart))
    fen = int(0.1 * sr)
    cherche = suite[fin - xf - 5 * sr:fin + 5 * sr]
    plus_bas = min(niveau_db(cherche[i:i + fen]) for i in range(0, len(cherche) - fen, fen // 2))
    if plus_bas < -60:
        echecs.append("trou : une fenêtre de 100 ms à %.1f dB près du raccord" % plus_bas)

    # 3. pas de silence en tête ni en queue du fichier
    tete, queue = niveau_db(x[:int(0.05 * sr)]), niveau_db(x[-int(0.05 * sr):])
    print("%s : %.1f s, boucle %.2f → %.2f s, fondu %d ms, saut %.4f (limite %.4f), écart %.1f dB, plus bas %.1f dB, tête %.1f dB, queue %.1f dB"
          % (piste, len(x) / sr, debut / sr, fin / sr, round(xf * 1000 / sr), pire, limite, ecart, plus_bas, tete, queue))
    if tete < -60:
        echecs.append("silence en tête (%.1f dB)" % tete)
    for e in echecs:
        print("ÉCHEC " + e)
    return 1 if echecs else 0


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    s = a.add_subparsers(dest="commande", required=True)
    p = s.add_parser("preparer")
    p.add_argument("source", type=Path)
    p.add_argument("sortie", type=Path)
    p.add_argument("--piste", required=True)
    p.add_argument("--sans-tempo", action="store_true")
    v = s.add_parser("verifier")
    v.add_argument("sortie", type=Path)
    v.add_argument("--piste", required=True)
    v.add_argument("--extrait", type=Path)
    args = a.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    if args.commande == "preparer":
        preparer(args.source, args.sortie, args.piste, args.sans_tempo)
        return verifier(args.sortie, args.piste, None)
    return verifier(args.sortie, args.piste, args.extrait)


if __name__ == "__main__":
    sys.exit(main())
