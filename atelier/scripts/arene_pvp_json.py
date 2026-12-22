# [claude-build]
"""Fusionne les positions d'une arene reconstruite dans son fichier d'arene du mod, et copie sa structure.
(chantier arenes-gameplay, conception 7.1 etape 3)

Usage : arene_pvp_json.py <id> [--positions F] [--nbt F] [--sans-activer] [--sans-copie] [--essai]
  lit   atelier/exports/<id>_pvp_positions.json (coordonnees monde) et atelier/exports/<id>_pvp.nbt
  ecrit mod/src/main/resources/data/interregne/arene/<id>.json et .../structure/arene/<id>.nbt

Ce qui vient du fichier de positions remplace le champ du meme nom (apparitions, guichets, socles, zonesLargage,
zonesSures, tremplins, equipement, gimmick, objectifs, ancrages, vueMort, mortSous, sol) ; le reste (nom, dimension,
type, bienvenue...) est garde tel qu'ecrit a la main. La couche pointe sur interregne:arene/<id> (origine du fichier
de positions si elle y est), la boite suit l'emprise de la structure + 4, et l'arene passe active.
--essai : montre le resultat sans rien ecrire.
"""
import argparse
import shutil
import sys

from arene_pvp_commun import ARENES_JSON, EXPORTS, STRUCTURES, Structure, lire_json

CHAMPS = ("apparitions", "guichets", "socles", "zonesLargage", "zonesSures", "tremplins", "equipement", "gimmick", "objectifs",
          "ancrages", "vueMort", "mortSous", "sol")
ORDRE = ("active", "nom", "dimension", "version", "type", "boite", "couches", "apparitions", "guichets", "zonesSures", "tremplins",
         "socles", "zonesLargage", "equipement", "gimmick", "objectifs", "ancrages", "vueMort", "mortSous", "sol", "bienvenue")
MARGE = 4

ap = argparse.ArgumentParser()
ap.add_argument("id")
ap.add_argument("--positions")
ap.add_argument("--nbt")
ap.add_argument("--sans-activer", action="store_true")
ap.add_argument("--sans-copie", action="store_true")
ap.add_argument("--essai", action="store_true")
args = ap.parse_args()

chemin_json = ARENES_JSON / f"{args.id}.json"
positions = lire_json(args.positions or EXPORTS / f"{args.id}_pvp_positions.json")
nbt = args.nbt or EXPORTS / f"{args.id}_pvp.nbt"
arene = lire_json(chemin_json)

for champ in CHAMPS:
    if champ in positions:
        arene[champ] = positions[champ]

ancienne = arene["couches"][0]["structure"]
origine = positions.get("origine", arene["couches"][0]["origine"])
arene["couches"] = [{"structure": f"interregne:arene/{args.id}", "origine": origine}]

s = Structure.charger(nbt)
de = [origine[i] - MARGE for i in range(3)]
a = [origine[i] + s.taille[i] - 1 + MARGE for i in range(3)]
de[1] = max(0, de[1])
a[1] = min(383, a[1])
if "boite" in positions:
    arene["boite"] = positions["boite"]
else:
    arene["boite"] = {"de": de, "a": a}
if not args.sans_activer:
    arene["active"] = True

# Controles simples (le vrai juge reste /arene verifier en jeu)
problemes = []
b = arene["boite"]


def dans(p):
    return all(min(b["de"][i], b["a"][i]) <= p[i] <= max(b["de"][i], b["a"][i]) for i in range(3))


for champ in ("apparitions", "guichets", "socles"):
    for e in arene.get(champ, []):
        if not dans(e["pos"]):
            problemes.append(f"{champ} {e['pos']} hors de la boite")
if "vueMort" in arene and dans(arene["vueMort"]):
    problemes.append(f"vueMort {arene['vueMort']} dans la boite (les morts doivent attendre dehors)")
if len(arene.get("apparitions", [])) != 4:
    problemes.append(f"{len(arene.get('apparitions', []))} apparitions au lieu de 4")
if arene.get("active") and len(arene.get("zonesSures", [])) != 4:
    problemes.append(f"{len(arene.get('zonesSures', []))} zones sures au lieu de 4")


def ecrire(v, retrait=0):
    """JSON au format des fichiers d'arene : objets indentes, listes de nombres sur une ligne."""
    pad = "  " * retrait
    if isinstance(v, dict):
        if not v:
            return "{}"
        lignes = [f'{pad}  "{k}": {ecrire(x, retrait + 1)}' for k, x in v.items()]
        return "{\n" + ",\n".join(lignes) + "\n" + pad + "}"
    if isinstance(v, list):
        if not v:
            return "[]"
        if all(isinstance(x, (int, float)) and not isinstance(x, bool) for x in v):
            return "[" + ", ".join(str(x) for x in v) + "]"
        return "[\n" + ",\n".join(f"{pad}  {ecrire(x, retrait + 1)}" for x in v) + "\n" + pad + "]"
    if isinstance(v, bool):
        return "true" if v else "false"
    if isinstance(v, str):
        import json
        return json.dumps(v, ensure_ascii=False)
    return str(v)


ordonne = {k: arene[k] for k in ORDRE if k in arene}
ordonne.update({k: v for k, v in arene.items() if k not in ordonne and not k.startswith("_")})
texte = ecrire(ordonne) + "\n"

print(f"arene {args.id} : couche {ancienne} -> interregne:arene/{args.id}, origine {origine}, boite {arene['boite']}")
print("champs pris dans les positions :", [c for c in CHAMPS if c in positions])
for p in problemes:
    print("  PROBLEME :", p)
if args.essai:
    print(texte)
    sys.exit(1 if problemes else 0)

with open(chemin_json, "w", encoding="utf-8", newline="\n") as f:
    f.write(texte)
print("ecrit", chemin_json)
if not args.sans_copie:
    cible = STRUCTURES / f"{args.id}.nbt"
    shutil.copyfile(nbt, cible)
    print("copie", nbt, "->", cible)
    if ancienne != f"interregne:arene/{args.id}":
        print(f"  l'ancienne structure {ancienne} n'est plus utilisee par cette arene : a retirer du mod si plus rien ne la cite")
sys.exit(1 if problemes else 0)
