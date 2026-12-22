# [claude-build]
"""Verifie qu'aucune zone sure d'une arene n'est atteignable depuis l'arene (chantier arenes-gameplay, conception 3.4
et 3.6), puis, au choix, que chaque atterrissage mene aux cibles.

Usage : verif_zones_sures.py <structure.nbt> <cibles.json> [--diag]
Le fichier de cibles (coordonnees de la structure, ou du monde avec "origine") :
  {
    "origine": [-52, 68, -52],             (facultatif : alors toutes les positions sont en coordonnees monde)
    "sol": 18,                              (facultatif : sous cette hauteur, une case absente est pleine)
    "zones": [ {"de": [..], "a": [..]} ],   les zones sures, glissieres comprises (on ne doit jamais y entrer)
    "departs": [[..], ..],                  cases (pieds) de l'arene d'ou l'on part ; par defaut tous les sols praticables hors zones
    "saut": 4,                              hauteur d'un saut sur place (4 : Rage et Bond) ; defaut 4
    "marge": 6,                             aucun bloc grimpable ni ancrage a moins de ce nombre de blocs d'une zone ; defaut 6
    "atterrissages": [[..], ..],            (facultatif) depuis chacun, chaque cible doit etre atteinte
    "cibles": {"nom": [..]}                 (facultatif)
  }
Sortie : 0 si tout va bien, 1 sinon.
"""
import sys

from arene_pvp_commun import ANCRAGE, GRIMPABLES, Origine, Structure, dans_boite, lire_json, parcours, sols_praticables

s = Structure.charger(sys.argv[1])
conf = lire_json(sys.argv[2])
o = Origine(*conf["origine"]) if "origine" in conf else Origine(0, 0, 0)


def loc(p):
    return o.local(p)


zones = [(loc(z["de"]), loc(z["a"])) for z in conf["zones"]]
sol_y = conf.get("sol")
if sol_y is not None and "origine" in conf:
    sol_y -= o.o[1]
saut = conf.get("saut", 4)
marge = conf.get("marge", 6)


def en_zone(p, m=0):
    return any(dans_boite(p, de, a, m) for de, a in zones)


ok = True
# 1. Rien de grimpable, aucun ancrage pres d'une zone (on ne s'y hisse pas, on ne s'y accroche pas)
proches = [(p, b.nom) for p, b in s.blocs.items() if (b.nom in GRIMPABLES or b.nom == ANCRAGE) and en_zone(p, marge) and not en_zone(p)]
print(f"blocs grimpables ou ancrages a moins de {marge} blocs d'une zone : {len(proches)}")
for p, nom in proches[:10]:
    print("   ", nom, o.monde(p))
ok &= not proches

# 2. Depuis tout le sol de l'arene, avec les sauts hauts, aucune case des zones n'est atteinte
departs = [loc(p) for p in conf["departs"]] if "departs" in conf else [p for p in sols_praticables(s, sol_y) if not en_zone(p, 1)]
vus = parcours(s, departs, saut_haut=saut, sol_y=sol_y)
entrees = sorted(p for p in vus if en_zone(p))
print(f"departs : {len(departs)}, cases atteintes : {len(vus)}, cases de zone atteintes : {len(entrees)}")
for p in entrees[:10]:
    print("    ENTREE en", o.monde(p))
ok &= not entrees

# 3. Depuis chaque atterrissage, les cibles sont atteintes (a pied, sauts ordinaires, zones scellees)
if conf.get("atterrissages") and conf.get("cibles"):
    scellees = frozenset(p for de, a in zones for p in [(x, y, z) for x in range(min(de[0], a[0]), max(de[0], a[0]) + 1)
                                                         for y in range(min(de[1], a[1]), max(de[1], a[1]) + 1)
                                                         for z in range(min(de[2], a[2]), max(de[2], a[2]) + 1)])
    for att in conf["atterrissages"]:
        depuis = parcours(s, [loc(att)], saut_haut=1, sol_y=sol_y, bloquees=scellees)
        manquent = [n for n, c in conf["cibles"].items() if loc(c) not in depuis]
        print(f"  depuis l'atterrissage {att} : {len(depuis)} cases, cibles manquees : {manquent or 'aucune'}")
        ok &= not manquent

print("RESULTAT :", "zones sures inaccessibles depuis l'arene" if ok else "PROBLEME")
if "--diag" not in sys.argv:
    sys.exit(0 if ok else 1)
