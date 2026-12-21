#!/usr/bin/env python3
"""Prépare et contrôle le morceau du Domaine impérial (voir mod/docs/musiques.md, « Le Domaine impérial »).

    python mod/tools/musique_domaine.py preparer SOURCE.wav SORTIE.ogg   fabrique le .ogg, écrit ses points de boucle
    python mod/tools/musique_domaine.py verifier SORTIE.ogg              mesure le raccord sur trois tours

SOURCE : le morceau décodé tel quel (ffmpeg -i source.webm -ac 2 -ar 44100 -c:a pcm_f32le source.wav).

Le morceau est joué EN ENTIER : ses 24 mesures, puis l'accord final qui s'éteint jusqu'au silence. Il reprend alors au début,
comme le fait le fichier d'origine (qui commence par un fondu d'entrée). Le fichier porte 50 ms de silence avant le morceau :
la boucle revient à cet endroit et le fondu enchaîné du jeu (LoopedPcm) se fait entre deux silences. numpy, soundfile et
ffmpeg seulement.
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
BPM = 120.0
SR = 44100
CIBLE_LUFS = -17.8  # le thème de la cité, mesuré par ebur128
CRETE_MAX_DB = -1.0
FONDU_S = 0.050  # aussi le silence ajouté avant le morceau
SEUIL_FIN_DB = -62.0  # la queue de l'accord final est coupée quand elle passe sous ce niveau (par blocs de 50 ms)
SORTIE_S = 0.200  # ...avec une sortie douce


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
    bloc = SR // 20
    niveaux = [20 * np.log10(np.sqrt(np.mean(x[i:i + bloc] ** 2)) + 1e-12) for i in range(0, len(x) - bloc, bloc)]
    dernier = max(i for i, n in enumerate(niveaux) if n > SEUIL_FIN_DB)
    fin = min(len(x), (dernier + 1) * bloc + int(SORTIE_S * SR))
    x = x[:fin].copy()
    sortie_n = int(SORTIE_S * SR)
    x[-sortie_n:] *= np.cos((np.arange(sortie_n) + 1) / (sortie_n + 1) * np.pi / 2)[:, None]
    fondu = int(FONDU_S * SR)
    y = np.concatenate([np.zeros((fondu, 2)), x])

    niveau, _ = lufs(y)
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
    frames = len(sf.read(sortie)[0])
    points[PISTE] = {"sha256": B.empreinte(sortie), "sampleRate": SR, "frames": frames, "loopStart": fondu,
                     "loopEnd": frames, "crossfade": fondu, "bpm": BPM, "bars": 24}
    B.POINTS.write_text(json.dumps(points, indent=2) + "\n", encoding="utf-8", newline="\n")


def verifier(fichier):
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
    note("le morceau est joué en entier (la boucle va jusqu'au bout du fichier)", "%.2f s" % ((fin - debut) / sr), fin == len(x) and debut == fondu)
    corps = np.concatenate([x[debut:fin - fondu], B.fondu(x, debut, fin, fondu)])
    son = np.concatenate([x[:fin - fondu], B.fondu(x, debut, fin, fondu), corps, corps])
    i, crete = lufs(son)
    note("volume perçu (cité %.1f LUFS) et crête vraie" % CIBLE_LUFS, "%.1f LUFS, %.1f dBTP" % (i, crete), abs(i - CIBLE_LUFS) < 1 and crete < -0.5)
    sauts = np.abs(np.diff(son, axis=0)).max(1)
    for k in (1, 2, 3):
        b = fin - fondu + (k - 1) * (fin - debut)
        zone = sauts[b - 50:b + fondu + 50].max()
        note("tour %d : clic au raccord (saut max, en dessous de 0,001)" % k, "%.5f" % zone, zone < 0.001)
    return echecs


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    s = a.add_subparsers(dest="quoi", required=True)
    p = s.add_parser("preparer")
    p.add_argument("source", type=Path)
    p.add_argument("sortie", type=Path)
    v = s.add_parser("verifier")
    v.add_argument("sortie", type=Path)
    args = a.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    if args.quoi == "preparer":
        preparer(args.source, args.sortie)
    sys.exit(1 if verifier(args.sortie) else 0)


if __name__ == "__main__":
    main()
