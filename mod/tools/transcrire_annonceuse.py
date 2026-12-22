"""Dit ce que prononce chaque clip multi-éliminations de l'annonceuse (voix privées, lecture seule).

Trois mesures par clip. Les deux premières avec faster-whisper (modèle déjà en cache, rien à installer) :
- la transcription libre ;
- la vraisemblance de chaque mot candidat, imposé au modèle. Elle tranche quand la transcription libre hésite
  entre deux mots voisins (quadruplé, quintuplé) : le candidat le plus probable n'est pas forcément un mot que la
  transcription libre aurait écrit ;
- sa place dans l'enregistrement d'origine, s'il est à côté de sorted/ : la voix monte les rangs dans l'ordre
  (doublé, triplé, quadruplé, quintuplé, sextuplé, à chaque rang les siennes puis les ennemies), ce qui départage
  deux mots que l'oreille du modèle confond.

La correspondance qui en sort est écrite à la main dans mod/env/annonceuse.json.

    python mod/tools/transcrire_annonceuse.py [--source <dossier sorted>] [--modele medium] [--json <fichier>]

Lourd (un modèle Whisper sur le processeur) : à lancer sous heavy.sh. N'écrit rien dans le dossier des clips.
"""

import argparse
import json
import math
import subprocess
import sys
from pathlib import Path

import numpy as np
from faster_whisper import WhisperModel
from faster_whisper.audio import pad_or_trim
from faster_whisper.tokenizer import Tokenizer

DOSSIERS = ("doublée", "triplée", "quadruplé", "sextuplé", "_a_verifier")
CANDIDATS = ("Doublé", "Triplé", "Quadruplé", "Quintuplé", "Sextuplé", "Pentakill")


def dossier_des_clips() -> Path:
    """Comme la tâche Gradle : atelier/ du dépôt courant, sinon celui du dépôt principal (worktree)."""
    racine = Path(__file__).resolve().parents[2]
    local = racine / "atelier/arenePVP/sorted"
    if local.is_dir():
        return local
    sortie = subprocess.run(["git", "-C", str(racine), "worktree", "list", "--porcelain"],
                            capture_output=True, text=True, encoding="utf-8", check=True).stdout
    principal = next(ligne[len("worktree "):] for ligne in sortie.splitlines() if ligne.startswith("worktree "))
    return Path(principal) / "atelier/arenePVP/sorted"


def lire(clip: Path, frequence: int = 16000) -> np.ndarray:
    """Mono. Par ffmpeg : le décodeur de faster-whisper dépend d'une version de PyAV qu'on n'impose pas."""
    brut = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(clip), "-ac", "1", "-ar", str(frequence), "-f", "f32le", "-"],
                          capture_output=True, check=True).stdout
    return np.frombuffer(brut, dtype=np.float32)


def instant(enregistrement: np.ndarray, clip: np.ndarray) -> float:
    """Secondes depuis le début de l'enregistrement, là où la corrélation normalisée avec le clip est la plus forte."""
    taille = len(enregistrement) + len(clip)
    croisee = np.fft.irfft(np.fft.rfft(enregistrement, taille) * np.conj(np.fft.rfft(clip, taille)), taille)
    cumul = np.concatenate([[0.0], np.cumsum(enregistrement.astype(np.float64) ** 2)])
    fenetres = cumul[len(clip):] - cumul[:-len(clip)]
    # Une fenêtre quasi silencieuse gonflerait le quotient : elle ne peut de toute façon pas contenir le clip
    audible = fenetres > 0.05 * float(np.sum(clip.astype(np.float64) ** 2))
    scores = np.where(audible, croisee[:len(fenetres)] / np.sqrt(np.where(audible, fenetres, 1.0)), 0.0)
    return float(np.argmax(scores)) / 8000


def transcrire(modele: WhisperModel, audio) -> str:
    segments, _ = modele.transcribe(audio, language="fr", beam_size=5, temperature=0.0,
                                    condition_on_previous_text=False)
    return " ".join(s.text.strip() for s in segments)


def vraisemblances(modele: WhisperModel, audio, textes) -> dict:
    """Somme des log-probabilités des jetons de chaque texte, imposé au décodeur sur ce clip."""
    jetons = Tokenizer(modele.hf_tokenizer, modele.model.is_multilingual, task="transcribe", language="fr")
    features = modele.feature_extractor(audio)
    encodage = modele.encode(pad_or_trim(features))
    scores = {}
    for texte in textes:
        resultat = modele.model.align(encodage, jetons.sot_sequence, [jetons.encode(" " + texte)],
                                      features.shape[-1], median_filter_width=7)[0]
        scores[texte] = sum(math.log(max(p, 1e-12)) for p in resultat.text_token_probs)
    return scores


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--source", type=Path, help="dossier sorted/ des clips")
    parser.add_argument("--modele", default="medium")
    parser.add_argument("--json", type=Path, help="écrire aussi le détail dans ce fichier")
    args = parser.parse_args()
    source = args.source or dossier_des_clips()
    if not source.is_dir():
        sys.exit(f"Dossier des clips introuvable : {source}")

    modele = WhisperModel(args.modele, device="cpu", compute_type="int8", local_files_only=True)
    original = source.parent / "Annonceuse LoL.wav"
    enregistrement = lire(original, 8000) if original.is_file() else None
    resultats = []
    print(f"| clip | dans l'enregistrement | transcription ({args.modele}) | mot le plus probable (écart avec le suivant) |")
    print("|---|---|---|---|")
    for dossier in sorted(d for d in source.iterdir() if d.is_dir() and d.name.startswith(DOSSIERS)):
        ennemi = " ennemi" if dossier.name.endswith(("_ennemi", "_ennemie")) else ""
        for clip in sorted(dossier.glob("*.wav")):
            audio = lire(clip)
            texte = transcrire(modele, audio)
            scores = vraisemblances(modele, audio, [c + ennemi for c in CANDIDATS])
            premier, second = sorted(scores, key=scores.get, reverse=True)[:2]
            ecart = scores[premier] - scores[second]
            chemin = f"{dossier.name}/{clip.name}"
            debut = None if enregistrement is None else instant(enregistrement, lire(clip, 8000))
            place = "?" if debut is None else f"{debut:.1f} s"
            print(f"| `{chemin}` | {place} | {texte} | {premier} (+{ecart:.1f} sur {second}) |", flush=True)
            resultats.append({"clip": chemin, "instant_s": debut, "transcription": texte, "scores": scores})
    if args.json:
        args.json.write_text(json.dumps(resultats, ensure_ascii=False, indent=2), encoding="utf-8")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    main()
