# [claude-build] Les blocs de la piscine (refonte du Donjon de la Station, zone 1 : Hall et Vestiaire) : exporte les .bbmodel de
# atelier/modeles/piscine/ (copies du dossier atelier/docs/donjon_station/refonte/, retouchables dans Blockbench) en modeles de bloc
# dans assets/donjon/models/block/piscine/, et ecrit pour chaque bloc son blockstate, son modele d'objet, son butin et ses traductions.
# Le code des blocs (forme, collision, lumiere) est dans StationBlocs.java. A relancer apres une retouche dans Blockbench :
#   python atelier/scripts/piscine_blocs.py
import json
import subprocess
import sys
from pathlib import Path

RACINE = Path(__file__).resolve().parents[2]
MODELES = RACINE / "atelier/modeles/piscine"
RES = RACINE / "atelier/donjon/arene/src/main/resources"
ASSETS = RES / "assets/donjon"
DATA = RES / "data/donjon"
EXPORT = RACINE / "atelier/scripts/bbmodel_vers_bloc.py"

# id du bloc -> (propriete booleenne ou None, {valeur: modele}) ; un seul modele quand il n'y a pas de propriete
BLOCS = {
    "plongeoir_planche": (None, "plongeoir_planche"),
    "plongeoir_pied": (None, "plongeoir_pied"),
    "ligne_eau": (None, "ligne_eau"),
    "echelle_bassin": (None, "echelle_bassin"),
    "bouee": (None, "bouee"),
    "transat_tete": (None, "transat_tete"),
    "transat_pied": (None, "transat_pied"),
    "chrono_mural": (None, "chrono_mural"),
    "grille_bonde": (None, "grille_bonde"),
    "cabine": ("occupee", {"false": "cabine_libre", "true": "cabine_occupe"}),
    "lampe_cage": ("allumee", {"false": "lampe_cage_eteinte", "true": "lampe_cage_allumee"}),
    # zones 2 a 6 : la station de pompage
    "conduite_droit": (None, "conduite_droit"),
    "conduite_coude": (None, "conduite_coude"),
    "conduite_jonction": (None, "conduite_jonction"),
    "conduite_bride": (None, "conduite_bride"),
    "filtre_sable": (None, "filtre_sable"),
    "armoire_elec": ("allumee", {"false": "armoire_elec_eteinte", "true": "armoire_elec_allumee"}),
    "caillebotis": (None, "caillebotis"),
    "hublot": (None, "hublot"),
    "rotor_turbine": ("marche", {"false": "rotor_turbine_repos", "true": "rotor_turbine_marche"}),
}
NOMS = {
    "plongeoir_planche": ("Planche de plongeoir", "Diving board"),
    "plongeoir_pied": ("Pied de plongeoir", "Diving board stand"),
    "ligne_eau": ("Ligne de nage", "Lane rope"),
    "echelle_bassin": ("Échelle de bassin", "Pool ladder"),
    "bouee": ("Bouée", "Life buoy"),
    "transat_tete": ("Transat (dossier)", "Deckchair (back)"),
    "transat_pied": ("Transat (pied)", "Deckchair (foot)"),
    "chrono_mural": ("Horloge de bassin", "Pool clock"),
    "grille_bonde": ("Grille d'évacuation", "Floor drain"),
    "cabine": ("Porte de cabine", "Changing cubicle door"),
    "lampe_cage": ("Lampe de service", "Cage lamp"),
    "conduite_droit": ("Conduite en fonte", "Cast iron pipe"),
    "conduite_coude": ("Coude de conduite", "Pipe elbow"),
    "conduite_jonction": ("Jonction de conduite", "Pipe tee"),
    "conduite_bride": ("Bride de conduite", "Pipe flange"),
    "filtre_sable": ("Filtre à sable", "Sand filter"),
    "armoire_elec": ("Armoire électrique", "Electrical cabinet"),
    "caillebotis": ("Caillebotis", "Grating"),
    "hublot": ("Hublot", "Porthole"),
    "rotor_turbine": ("Rotor de turbine", "Turbine rotor"),
}
ROTATION = {"north": 0, "east": 90, "south": 180, "west": 270}


def ecrire(p, donnees):
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(donnees, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def exporter(python):
    for bb in sorted(MODELES.glob("*.bbmodel")):
        subprocess.run([python, str(EXPORT), str(bb), "--dossier", "piscine", "--textures", "--objet"], check=True, cwd=RACINE)


def blockstate(bloc):
    prop, modeles = BLOCS[bloc]
    variantes = {}
    for f, y in ROTATION.items():
        for val, nom in ({"": modeles}.items() if prop is None else modeles.items()):
            cle = f"facing={f}" + ("" if prop is None else f",{prop}={val}")
            v = {"model": f"donjon:block/piscine/{nom}"}
            if y:
                v["y"] = y
            variantes[cle] = v
    return {"variants": variantes}


def butin(bloc):
    return {"type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"donjon:{bloc}"}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}],
            "random_sequence": f"donjon:blocks/{bloc}"}


def langue(fichier, i):
    p = ASSETS / "lang" / fichier
    d = json.loads(p.read_text(encoding="utf-8"))
    for bloc, noms in NOMS.items():
        d[f"block.donjon.{bloc}"] = noms[i]
    ecrire(p, d)


def grimpable():
    p = RES / "data/minecraft/tags/block/climbable.json"
    d = json.loads(p.read_text(encoding="utf-8"))
    if "donjon:echelle_bassin" not in d["values"]:
        d["values"].append("donjon:echelle_bassin")
    ecrire(p, d)


def main():
    exporter(sys.argv[1] if len(sys.argv) > 1 else sys.executable)
    for bloc, (prop, modeles) in BLOCS.items():
        ecrire(ASSETS / "blockstates" / f"{bloc}.json", blockstate(bloc))
        objet = modeles if prop is None else modeles["false"]
        ecrire(ASSETS / "models/item" / f"{bloc}.json", {"parent": f"donjon:block/piscine/{objet}_objet"})
        ecrire(DATA / "loot_table/blocks" / f"{bloc}.json", butin(bloc))
    langue("fr_fr.json", 0)
    langue("en_us.json", 1)
    grimpable()


if __name__ == "__main__":
    main()
