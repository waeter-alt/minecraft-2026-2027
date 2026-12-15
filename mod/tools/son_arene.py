"""Installe un son déjà téléchargé à la place du son vanilla d'un événement de l'arène.

Le fichier est converti en Ogg Vorbis mono et normalisé (ffmpeg), rangé dans assets/interregne/sounds/arene/,
l'entrée de sounds.json est réécrite, et la source est ajoutée au tableau « Arène » de mod/docs/credits-sons.md.
Aucun code Java à changer : les événements arene.* sont déjà déclarés.

Le script ne télécharge rien : le fichier source est choisi et récupéré avant, dans un dossier hors du dépôt.

Exemples (depuis la racine du dépôt) :
  python mod/tools/son_arene.py arene.touche <dossier>/tick_001.ogg --source <page> --volume 0.5
  python mod/tools/son_arene.py arene.foule.grand <dossier>/acclamations.wav --debut 0.5 --duree 4 --source <page>

--ajouter garde les sons déjà en place (variantes tirées au hasard), sauf le son vanilla d'attente, toujours retiré.
Deux événements peuvent partager un fichier : leur donner le même --nom.
"""
import argparse
import json
import re
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
import soundfile as sf

from controle_sons import LONG, defauts

MOD = Path(__file__).resolve().parent.parent
NAME = re.compile(r"^[a-z0-9_]+$")
PEAK_DB = -1.5
HEADER = "| Événement : fichier | Page source | Taille |"


def paths(mod: Path):
    assets = mod / "src/main/resources/assets/interregne"
    return assets / "sounds.json", assets / "sounds/arene", mod / "docs/credits-sons.md"


def run(cmd: list[str], source: Path):
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        sys.exit(f"ffmpeg a échoué sur {source} :\n{result.stderr}")


def convert(ffmpeg: str, source: Path, target: Path, start: float | None, duration: float | None):
    with tempfile.TemporaryDirectory() as folder:
        mono = Path(folder) / "mono.wav"
        cmd = [ffmpeg, "-y", "-loglevel", "error"]
        if start is not None:
            cmd += ["-ss", str(start)]
        cmd += ["-i", str(source)]
        if duration is not None:
            cmd += ["-t", str(duration)]
        run(cmd + ["-ac", "1", "-c:a", "pcm_f32le", str(mono)], source)
        data, rate = sf.read(str(mono), dtype="float32")
        if not len(data) or not np.abs(data).max():
            sys.exit(f"Rien à garder dans {source} (silence)")
        # Un son long normalisé à la crête reste trop faible ou trop fort à l'oreille : on le normalise au volume perçu
        if len(data) / rate > LONG:
            normalize = f"loudnorm=I=-16:TP={PEAK_DB}:LRA=11"
        else:
            normalize = f"volume={PEAK_DB - 20 * np.log10(np.abs(data).max()):.2f}dB"
        run([ffmpeg, "-y", "-loglevel", "error", "-i", str(mono), "-af", normalize, "-ar", "48000",
             "-c:a", "libvorbis", "-q:a", "5", str(target)], source)


def update_sounds(sounds_json: Path, event: str, name: str, add: bool, volume: float | None):
    # Réécrit tel quel (indentation 2, accents gardés, pas de saut de ligne final) : le diff ne montre que l'entrée
    data = json.loads(sounds_json.read_text(encoding="utf-8"))
    entry = data[event]
    kept = [s for s in entry["sounds"] if add and not (isinstance(s, dict) and s.get("type") == "event")]
    location = f"interregne:arene/{name}"
    kept = [s for s in kept if (s.get("name") if isinstance(s, dict) else s) != location]
    sound = {"name": location} if volume is None else {"name": location, "volume": volume}
    entry["sounds"] = kept + [sound]
    sounds_json.write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding="utf-8", newline="\n")


def update_credits(credits: Path, event: str, name: str, source: str, size: int):
    lines = credits.read_text(encoding="utf-8").split("\n")
    header = lines.index(HEADER)
    end = header + 2
    while end < len(lines) and lines[end].startswith("|"):
        end += 1
    usage = f"`{event}` : `arene/{name}.ogg`"
    row = f"| {usage} | {source} | {size / 1000:.1f} ko |"
    lines[header + 2:end] = [l for l in lines[header + 2:end] if usage not in l] + [row]
    credits.write_text("\n".join(lines), encoding="utf-8", newline="\n")


def main(argv=None):
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("evenement", help="événement de sounds.json, par exemple arene.touche")
    parser.add_argument("fichier", type=Path, help="son téléchargé (wav, ogg, mp3…)")
    parser.add_argument("--source", required=True, help="page d'où vient le son")
    parser.add_argument("--auteur", help="ajouté à côté de la page source")
    parser.add_argument("--licence", help="accepté pour les anciennes commandes, non reporté")
    parser.add_argument("--nom", help="nom du .ogg sans extension (par défaut : l'événement sans « arene. », points en _)")
    parser.add_argument("--debut", type=float, help="secondes à couper au début")
    parser.add_argument("--duree", type=float, help="durée gardée, en secondes")
    parser.add_argument("--volume", type=float, help="volume de lecture dans sounds.json (le fichier est normalisé fort)")
    parser.add_argument("--ajouter", action="store_true", help="garde les fichiers déjà en place comme variantes")
    parser.add_argument("--ffmpeg", default="ffmpeg")
    parser.add_argument("--mod", type=Path, default=MOD, help=argparse.SUPPRESS)
    args = parser.parse_args(argv)

    sounds_json, folder, credits = paths(args.mod)
    events = json.loads(sounds_json.read_text(encoding="utf-8"))
    if not args.evenement.startswith("arene.") or args.evenement not in events:
        known = ", ".join(k for k in events if k.startswith("arene."))
        sys.exit(f"Événement inconnu : {args.evenement}. Événements de l'arène : {known}")
    if not args.fichier.is_file():
        sys.exit(f"Fichier introuvable : {args.fichier}")
    name = args.nom or args.evenement.removeprefix("arene.").replace(".", "_")
    if not NAME.match(name):
        sys.exit(f"Nom refusé par Minecraft : {name} (seulement a-z, 0-9, _)")

    folder.mkdir(parents=True, exist_ok=True)
    target = folder / f"{name}.ogg"
    convert(args.ffmpeg, args.fichier, target, args.debut, args.duree)
    update_sounds(sounds_json, args.evenement, name, args.ajouter, args.volume)
    source = f"{args.source} ({args.auteur})" if args.auteur else args.source
    update_credits(credits, args.evenement, name, source, target.stat().st_size)
    print(f"+ {target.relative_to(args.mod)} -> {args.evenement}")
    for defect in defauts(target):
        print(f"ATTENTION {target.name} : {defect}")


if __name__ == "__main__":
    main()
