# [claude-build]
"""souffles_retouches.py - les retouches faites a la main, en jeu, sur la Tour des Souffles (capturees par capture_retouches_souffles.py).
atelier/donjon/souffles_retouches.json : {"blocs": {"x,y,z": "minecraft:bloc[prop=val]"}} en coordonnees du gabarit. Le generateur les
pose par-dessus tout."""
import json
from pathlib import Path

from station_retouches import etat, lire_etat

FICHIER = Path(__file__).resolve().parent.parent / "donjon" / "souffles_retouches.json"


def charger():
    """{(x, y, z): (nom, props)} ; vide s'il n'y a pas encore de retouches."""
    if not FICHIER.exists():
        return {}
    d = json.loads(FICHIER.read_text(encoding="utf-8"))
    return {tuple(int(v) for v in k.split(",")): lire_etat(e) for k, e in d.get("blocs", {}).items()}


def enregistrer(blocs, fichier=FICHIER):
    fichier.parent.mkdir(parents=True, exist_ok=True)
    fichier.write_text(json.dumps({"description": "Retouches faites a la main en jeu sur la Tour des Souffles (coordonnees du gabarit) ; "
                                                  "reposees par le generateur par-dessus tout.",
                                   "blocs": {f"{x},{y},{z}": etat(b) for (x, y, z), b in sorted(blocs.items())}},
                                  indent=1, ensure_ascii=False), encoding="utf-8")
