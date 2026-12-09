# [claude-build]
"""Verifie la repartition des ancrages du grappin dans une arene (chantier arenes-gameplay, conception 7.1 et 7.2) :
  - au moins N ancrages (defaut 12), aucun a moins de 6 blocs d'une zone sure ;
  - depuis chaque case de sol praticable (echantillonnee), un ancrage visible a 25 blocs au plus (le crochet porte a 30).
Les ancrages sont les blocs donjon:ancrage de la structure (et, s'il y en a, ceux listes dans "ancrages").

Usage : verif_ancrages.py <structure.nbt> <cibles.json> [--diag]
Cibles (coordonnees de la structure, ou monde avec "origine") :
  {"origine": [..], "zones": [{"de": [..], "a": [..]}], "ancrages": [[..]], "minimum": 12, "portee": 25, "pas": 2,
   "departs": [[..]]   (facultatif : seulement les sols atteignables depuis ces cases), "sol": 18, "couverture": 1.0}
Sortie : 0 si tout va bien, 1 sinon.
"""
import math
import sys

from arene_pvp_commun import ANCRAGE, Origine, Structure, dans_boite, est_passable, lire_json, parcours, sols_praticables

s = Structure.charger(sys.argv[1])
conf = lire_json(sys.argv[2])
o = Origine(*conf["origine"]) if "origine" in conf else Origine(0, 0, 0)
zones = [(o.local(z["de"]), o.local(z["a"])) for z in conf.get("zones", [])]
portee = conf.get("portee", 25)
minimum = conf.get("minimum", 12)
pas = max(1, conf.get("pas", 2))
couverture = conf.get("couverture", 1.0)
sol_y = conf.get("sol")
if sol_y is not None and "origine" in conf:
    sol_y -= o.o[1]

ancrages = set(s.chercher(ANCRAGE)) | {o.local(p) for p in conf.get("ancrages", [])}
ok = True
print(f"ancrages : {len(ancrages)} (minimum {minimum})")
ok &= len(ancrages) >= minimum
proches = [p for p in ancrages if any(dans_boite(p, de, a, 6) for de, a in zones)]
print(f"ancrages a moins de 6 blocs d'une zone sure : {len(proches)}", [o.monde(p) for p in proches[:5]])
ok &= not proches


def libre(p):
    return est_passable(s.nom(p))


def visible(oeil, cible):
    """Rayon de l'oeil au centre du bloc d'ancrage : toutes les cases traversees libres, sauf la cible."""
    ox, oy, oz = oeil
    cx, cy, cz = cible[0] + 0.5, cible[1] + 0.5, cible[2] + 0.5
    d = math.dist((ox, oy, oz), (cx, cy, cz))
    n = max(1, int(d * 3))
    for k in range(1, n):
        t = k / n
        p = (math.floor(ox + (cx - ox) * t), math.floor(oy + (cy - oy) * t), math.floor(oz + (cz - oz) * t))
        if p != tuple(cible) and not libre(p):
            return False
    return True


if "departs" in conf:
    sols = sorted(parcours(s, [o.local(p) for p in conf["departs"]], saut_haut=1, sol_y=sol_y))
else:
    sols = sorted(sols_praticables(s, sol_y))
sols = [p for p in sols if not any(dans_boite(p, de, a) for de, a in zones) and p[0] % pas == 0 and p[2] % pas == 0]
liste = sorted(ancrages)
sans = []
for p in sols:
    oeil = (p[0] + 0.5, p[1] + 1.6, p[2] + 0.5)
    candidats = sorted((math.dist(oeil, (a[0] + 0.5, a[1] + 0.5, a[2] + 0.5)), a) for a in liste)
    if not any(d <= portee and visible(oeil, a) for d, a in candidats if d <= portee):
        sans.append(p)
part = 1 - len(sans) / len(sols) if sols else 1.0
print(f"cases de sol verifiees : {len(sols)} (une sur {pas} en x et z), sans ancrage visible a {portee} blocs : {len(sans)}"
      f" ({part:.0%} couvertes, exige {couverture:.0%})")
for p in sans[:10]:
    print("    sans ancrage :", o.monde(p))
ok &= part >= couverture
print("RESULTAT :", "ancrages bien repartis" if ok else "PROBLEME")
if "--diag" not in sys.argv:
    sys.exit(0 if ok else 1)
