# [claude-build]
"""Compare deux structures .nbt case par case : combien de cases different, par type de bloc.
Sert a savoir si un generateur reproduit encore l'export valide (chantier arenes-gameplay, conception 7.1) : si non,
la reconstruction part de l'export actuel, jamais du generateur, pour ne perdre aucune retouche.

Usage : compare_nbt.py <reference.nbt> <autre.nbt> [--proprietes] [--tolerance N] [--max-lignes N]
  --proprietes : compte aussi les cases au meme bloc mais aux proprietes differentes (orientation...)
  --tolerance N : sortie 0 tant qu'au plus N cases different (defaut 0)
Sortie : 0 si identiques (dans la tolerance), 1 sinon.
"""
import argparse
import sys
from collections import Counter

from arene_pvp_commun import Structure

ap = argparse.ArgumentParser()
ap.add_argument("reference")
ap.add_argument("autre")
ap.add_argument("--proprietes", action="store_true")
ap.add_argument("--tolerance", type=int, default=0)
ap.add_argument("--max-lignes", type=int, default=25)
args = ap.parse_args()

a = Structure.charger(args.reference)
b = Structure.charger(args.autre)
print(f"reference : {args.reference}  taille {a.taille}  {len(a.blocs)} blocs")
print(f"autre     : {args.autre}  taille {b.taille}  {len(b.blocs)} blocs")
if a.taille != b.taille:
    print("TAILLES DIFFERENTES : les positions ne se correspondent pas forcement")

enleves, ajoutes, changes, props = Counter(), Counter(), Counter(), Counter()
for p in set(a.blocs) | set(b.blocs):
    x, y = a.blocs.get(p), b.blocs.get(p)
    if x is None:
        ajoutes[y.nom] += 1
    elif y is None:
        enleves[x.nom] += 1
    elif x.nom != y.nom:
        changes[(x.nom, y.nom)] += 1
    elif args.proprietes and x.props != y.props:
        props[x.nom] += 1

total = sum(enleves.values()) + sum(ajoutes.values()) + sum(changes.values()) + sum(props.values())


def montrer(titre, compteur, fmt):
    if not compteur:
        return
    print(f"{titre} ({sum(compteur.values())}) :")
    for cle, n in compteur.most_common(args.max_lignes):
        print(f"  {n:>7}  {fmt(cle)}")
    if len(compteur) > args.max_lignes:
        print(f"  ... {len(compteur) - args.max_lignes} types de plus")


montrer("retires dans l'autre", enleves, lambda k: k)
montrer("ajoutes dans l'autre", ajoutes, lambda k: k)
montrer("remplaces", changes, lambda k: f"{k[0]} -> {k[1]}")
montrer("memes blocs, proprietes differentes", props, lambda k: k)
print(f"cases differentes : {total}")
ok = total <= args.tolerance
print("RESULTAT :", "identiques" if total == 0 else ("dans la tolerance" if ok else "DIFFERENTS"))
sys.exit(0 if ok else 1)
