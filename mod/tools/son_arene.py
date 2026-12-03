"""Installe un son libre déjà téléchargé à la place du son vanilla d'un événement de l'arène.

Le fichier est converti en Ogg Vorbis mono (ffmpeg), rangé dans assets/interregne/sounds/arene/, l'entrée de
sounds.json est réécrite, et la source est ajoutée au tableau « Arène » de mod/docs/credits-sons.md. Aucun code Java
à changer : les événements arene.* sont déjà déclarés.

Le script ne télécharge rien : le fichier source est choisi et récupéré à la main, après accord.

Exemples (depuis la racine du dépôt) :
  python mod/tools/son_arene.py arene.batte.impact ~/Downloads/baseballbat.ogg \
      --source https://opengameart.org/content/rpg-sound-effect-pack --auteur "Delta12 Studio" --licence CC0
  python mod/tools/son_arene.py arene.foule.grand acclamations.wav --debut 0.5 --duree 4 --ajouter \
      --source <page> --auteur <nom> --licence "CC BY 4.0"

--ajouter garde les sons déjà en place (variantes tirées au hasard), sauf le son vanilla d'attente, toujours retiré.
"""
import argparse
import json
import re
import subprocess
import sys
from pathlib import Path

MOD = Path(__file__).resolve().parent.parent
NAME = re.compile(r"^[a-z0-9_]+$")


def paths(mod: Path):
    assets = mod / "src/main/resources/assets/interregne"
    return assets / "sounds.json", assets / "sounds/arene", mod / "docs/credits-sons.md"


def convert(ffmpeg: str, source: Path, target: Path, start: float | None, duration: float | None):
    cmd = [ffmpeg, "-y", "-loglevel", "error"]
    if start is not None:
        cmd += ["-ss", str(start)]
    cmd += ["-i", str(source)]
    if duration is not None:
        cmd += ["-t", str(duration)]
    cmd += ["-ac", "1", "-c:a", "libvorbis", "-q:a", "5", str(target)]
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        sys.exit(f"ffmpeg a échoué sur {source} :\n{result.stderr}")


def update_sounds(sounds_json: Path, event: str, name: str, add: bool):
    # Réécrit tel quel (indentation 2, accents gardés, pas de saut de ligne final) : le diff ne montre que l'entrée
    data = json.loads(sounds_json.read_text(encoding="utf-8"))
    entry = data[event]
    kept = [s for s in entry["sounds"] if add and not (isinstance(s, dict) and s.get("type") == "event")]
    location = f"interregne:arene/{name}"
    kept = [s for s in kept if (s.get("name") if isinstance(s, dict) else s) != location]
    entry["sounds"] = kept + [{"name": location}]
    sounds_json.write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding="utf-8", newline="\n")


def update_credits(credits: Path, event: str, name: str, source: str, author: str, licence: str):
    lines = credits.read_text(encoding="utf-8").split("\n")
    start = lines.index("## Arène (mode PvP)")
    header = next(i for i in range(start, len(lines)) if lines[i].startswith("| Usage |"))
    end = header + 2
    while end < len(lines) and lines[end].startswith("|"):
        end += 1
    row = f"| `{event}` : `arene/{name}.ogg` | {source} | {author} | {licence} |"
    rows = [l for l in lines[header + 2:end] if "aucun fichier pour l'instant" not in l and f"`arene/{name}.ogg`" not in l]
    lines[header + 2:end] = rows + [row]
    credits.write_text("\n".join(lines), encoding="utf-8", newline="\n")


def main(argv=None):
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("evenement", help="événement de sounds.json, par exemple arene.batte.impact")
    parser.add_argument("fichier", type=Path, help="son téléchargé (wav, ogg, mp3…)")
    parser.add_argument("--source", required=True, help="page d'où vient le son")
    parser.add_argument("--auteur", required=True)
    parser.add_argument("--licence", required=True, help="CC0, CC BY 4.0…")
    parser.add_argument("--nom", help="nom du .ogg sans extension (par défaut : l'événement sans « arene. », points en _)")
    parser.add_argument("--debut", type=float, help="secondes à couper au début")
    parser.add_argument("--duree", type=float, help="durée gardée, en secondes")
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
    update_sounds(sounds_json, args.evenement, name, args.ajouter)
    update_credits(credits, args.evenement, name, args.source, args.auteur, args.licence)
    print(f"+ {target.relative_to(args.mod)} -> {args.evenement}")


if __name__ == "__main__":
    main()
