"""Contrôle les bruitages de l'arène : format des fichiers et clés arene.* encore sur un son du jeu.

  python -I mod/tools/controle_sons.py

Code 1 si un fichier sort des bornes (Ogg Vorbis mono, 0,05 à 8 s, crête et niveau moyen), s'il manque ou ne sert à
rien, ou si une clé arene.* absente des listes ci-dessous pointe vers un son de Minecraft (ou si une clé d'une de ces
listes joue un de nos fichiers).
"""
import json
import sys
from pathlib import Path

import numpy as np
import soundfile as sf

MOD = Path(__file__).resolve().parent.parent

# Sons de matière (pas, pistons, enclumes des pièges, objets lancés) : les seuls qui ont le droit de rester ceux du jeu.
# Liste fermée, la même que dans ArenaSoundsReplacedTest.
MATIERE = {
    "arene.rage.pas",
    "arene.piege.trappe", "arene.piege.marteaux", "arene.piege.flechettes", "arene.piege.ressort", "arene.piege.gaz",
    "arene.presse.monte", "arene.presse.frappe",
    "arene.renforts.plante", "arene.renforts.atterrit", "arene.renforts.fumee",
    "arene.feu.lave", "arene.batte.impact",
    "arene.objet.grenade", "arene.objet.grenade_grave", "arene.objet.grenade_queue", "arene.objet.fumigene",
    "arene.objet.foudre", "arene.objet.perle",
}

# Choix de Duncan à l'oreille (2026-12-15), les mêmes listes que dans ArenaSoundsReplacedTest
GARDE = {f"arene.{n}" for n in """
  tremplin zone.ejection zone.tictac objectif.capture eclat cristal touche kill
  socle.courant socle.rare socle.epique rage.debut rage.pop batte.tictac
  ramassage.bonus ramassage.grand_bonus ramassage.objet ramassage.relique
  largage.descente largage.ouvre roue.tic
  ko.coup ko.eclat ko.scintillement
  piege.signal piege.alarme piege.arc piege.pret piege.transfert noyau.surcharge
  piege.surtension_preavis piege.surtension_debut piege.surtension_foudre piege.surtension_fin
  glace.blizzard jungle.orage portes.passage portes.doree
  feu.eruption feu.forge_ardente feu.grondement feu.fin_eruption
  feu.cheminee_entree feu.cheminee_sortie feu.bombe_depart feu.bombe_impact
  feu.forge_prise feu.lame_enclume feu.lame_fin feu.forge_tiedit feu.forge_cloche
  tenebres.panne tenebres.bruit tenebres.preavis tenebres.vacille tenebres.sanctuaire tenebres.flamme tenebres.retour
  abysses.maelstrom abysses.maelstrom_grondement abysses.pulsation
  bonus.effet frenesie.preavis
""".split()}
A_TROUVER = {f"arene.{n}" for n in "foule.kill foule.grand coeur_or largage.annonce roue.verrou".split()}


DUREE = (0.05, 8.0)
CRETE_DB = (-6.0, -0.1)
# Au-delà, son_arene.py normalise au volume perçu et non à la crête : la crête peut alors descendre plus bas
LONG = 3.0
CRETE_MIN_LONG_DB = -16.0
# En dessous, le son se perd sous la musique
MOYEN_MIN_DB = -35.0


def db(value: float) -> float:
    return 20 * np.log10(max(value, 1e-9))


def defauts(path: Path) -> list[str]:
    info = sf.info(str(path))
    found = []
    if (info.format, info.subtype) != ("OGG", "VORBIS"):
        found.append(f"format {info.format}/{info.subtype} au lieu d'Ogg Vorbis")
    if info.channels != 1:
        found.append(f"{info.channels} canaux au lieu d'un (le son ne serait pas placé dans l'espace)")
    if not DUREE[0] <= info.duration <= DUREE[1]:
        found.append(f"durée {info.duration:.2f} s hors de {DUREE[0]} à {DUREE[1]} s")
    data, _ = sf.read(str(path), dtype="float32")
    if len(data):
        peak, mean = db(float(np.abs(data).max())), db(float(np.sqrt(np.mean(np.square(data)))))
        low = CRETE_MIN_LONG_DB if info.duration > LONG else CRETE_DB[0]
        if not low <= peak <= CRETE_DB[1]:
            found.append(f"crête {peak:.1f} dBFS hors de {low} à {CRETE_DB[1]}")
        if mean < MOYEN_MIN_DB:
            found.append(f"niveau moyen {mean:.1f} dBFS sous {MOYEN_MIN_DB}")
    return found


def controle(mod: Path = MOD) -> int:
    assets = mod / "src/main/resources/assets/interregne"
    events = json.loads((assets / "sounds.json").read_text(encoding="utf-8"))
    errors, vanilla, used = [], [], set()
    for key, entry in events.items():
        if not key.startswith("arene."):
            continue
        for sound in entry["sounds"]:
            sound = sound if isinstance(sound, dict) else {"name": sound}
            if sound.get("type") != "event" and sound["name"].startswith("interregne:"):
                file = assets / "sounds" / f"{sound['name'].removeprefix('interregne:')}.ogg"
                used.add(file)
                if not file.is_file():
                    errors.append(f"{key} : fichier absent {sound['name']}")
                if key in MATIERE | GARDE | A_TROUVER:
                    errors.append(f"{key} : joue un de nos fichiers, à retirer de sa liste")
            elif key not in MATIERE | GARDE | A_TROUVER and key not in vanilla:
                vanilla.append(key)
    errors += [f"{key} : dans la liste matière mais pas dans sounds.json" for key in sorted(MATIERE - events.keys())]
    files = sorted((assets / "sounds/arene").glob("*.ogg"))
    for file in files:
        errors += [f"{file.name} : {d}" for d in defauts(file)]
        if file not in used:
            errors.append(f"{file.name} : aucune clé ne le joue")

    arena = sum(1 for key in events if key.startswith("arene."))
    print(f"{arena} clés arene.* ({len(MATIERE)} de matière), {len(files)} fichier(s) contrôlé(s)")
    for error in errors:
        print(f"ERREUR  {error}")
    if vanilla:
        print(f"ENCORE VANILLA : {len(vanilla)} clé(s) à remplacer")
        for key in vanilla:
            print(f"  {key}")
    print(f"À TROUVER (aucun candidat n'a convenu) : {', '.join(sorted(A_TROUVER))}")
    if not errors and not vanilla:
        print("OK")
    return 1 if errors or vanilla else 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(controle())
