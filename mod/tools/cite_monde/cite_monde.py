"""Pose la cité impériale (copie de Cite_test_80, retouchée par Duncan) dans un monde neuf, avec douves et
terraformation de raccord, hors ligne (Python + numpy, aucun Minecraft lancé).

Mode d'emploi
  python cite_monde.py --brut <monde neuf prégénéré> --cite <copie de Cite_ref> --sortie <dossier du monde fini>
                       --dx <multiple de 16> --dz <multiple de 16> [--dy 105] [--sans-douves] [--sans-chemin]
                       [--sans-passerelles] [--rendus <dossier>] [--etape dessin|tout]

  Monde de playtest (2026-12-17) : --brut run/monde-travail/Couronne_vacante_brut --dx -2944 --dz 1968 --dy 105
  --sortie run/monde-travail/Couronne_vacante (graine et choix : DC/graine.md de M1).

  - Le monde neuf doit être prégénéré (chunks « full ») sur la boîte de travail : boîte de la cité décalée
    + MARGE blocs de chaque côté (le script le vérifie et s'arrête sinon).
  - --sortie est créé par copie du monde neuf (il ne doit pas exister) ; le monde neuf et la cité ne sont jamais écrits.
  - Végétation du terrain refait (outil serveur, depuis mod/, le monde est déplacé pendant le run : masque hors du monde) :
      cp <sortie>/interregne/cite_monde/vegetation.irmq <sortie>_travail/
      bash ~/.claude/skills/oneshot/heavy.sh M2-vegetation -- bash tools/monde_playtest.sh <nom> - cite-monde-vegetation \
           masque=<chemin absolu de <sortie>_travail/vegetation.irmq>
  - Puis : python verifier.py --cite ... --sortie ... [--brut ...] (contrôles + rendus PNG dans <sortie>_travail/verif).

Ce qui est fait, dans l'ordre : scans 2D (cité, monde neuf) -> dessin (dessin.py) -> arbres du monde neuf à retirer
(arbres.py) -> écriture des chunks (ecriture.py : blocs, biomes, block entities, ticks, structures, lumière) ->
entités -> data/*.dat de la cité décalés -> cite_verrouillee.txt -> level.dat.
"""
from __future__ import annotations

import argparse
import json
import os
import shutil
import sys
import time

import numpy as np

ICI = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, ICI)

# ------------------------------------------------------------------ paramètres
PARAMS = dict(
    fx=3000, fz=0,                 # fontaine de la cité dans le monde source
    anneau=28,                     # largeur gardée autour de l'axe des murs (talus de Duncan)
    plancher_src=-56,              # on copie la cité à partir de ce Y source (-56 + 105 = 49)
    comble=16,                     # grottes / aquifères comblés sur cette épaisseur sous le plancher
    niveau_eau=62,                 # surface des douves (= surface du fleuve source -43 + dy)
    largeur_douve=(16, 26),
    meandre=10,                    # écart latéral du tracé des douves (blocs)
    ondulation=3.0,                # relief doux ajouté au pied du raccord (blocs)
    prof_douve=(4, 6),
    berge_int=(6, 75),             # largeur de la berge intérieure (masque -> eau), selon la hauteur du bord
    k_berge=2.8,                   # largeur de berge par bloc de dénivelé (pente moyenne ~ 1/2,8)
    berge_ext_larg=7, berge_ext_haut=1.6,
    raccord=(100, 180),            # largeur du raccord vers le terrain naturel
    k_raccord=4.2,                 # largeur de raccord par bloc de dénivelé
    raccord_taper_deg=24,          # la boucle s'arrête à cet angle avant le fleuve, l'entonnoir prend le relais
    petit_lac=6000,                # plan d'eau naturel coupé entièrement s'il est plus petit (colonnes)
    chemin=True, chemin_long=105,
    ravin_r=7, ravin_dist=110,     # ravins (creux < 15 de large) rebouchés à moins de ravin_dist de l'eau
    rayon_jonction=9,              # arrondi des jonctions fleuve / douves (fermeture de l'eau)
    clairiere_seuil=0.28,          # bruit au-dessus duquel le terrain refait reste en clairière (herbe, fleurs)
    passerelles=True,              # petits ponts devant les portes ouest et est (proposition, --sans-passerelles)
    douves=True,
    graine=20261216,
    marge=300,                     # boîte de travail = boîte de la cité + marge
)
DY_DEFAUT = 105


def boite_cite_cible(P):
    """Boîte (x0, x1, z0, z1) du masque de la cité en coordonnées cibles (bornes du plan + anneau + pont)."""
    fx, fz = P['fx'] + P['dx'], P['fz'] + P['dz']
    return fx - 290, fx + 290, fz - 345, fz + 345


def boite_travail(P):
    x0, x1, z0, z1 = boite_cite_cible(P)
    mg = P['marge']
    return x0 - mg, x1 + mg, z0 - mg, z1 + mg


def scans(P, brut, cite, cache):
    from scan import scanner, sauver
    from charge import charger
    os.makedirs(cache, exist_ok=True)
    fs = os.path.join(cache, 'scan_cite.npz')
    if not os.path.exists(fs):
        fx, fz = P['fx'], P['fz']
        d, reg, bio = scanner(cite, fx - 340, fx + 340, fz - 395, fz + 395)
        sauver(fs, d, reg, bio)
    x0, x1, z0, z1 = boite_travail(P)
    fb = os.path.join(cache, f'scan_brut_{x0}_{z0}_{x1}_{z1}.npz')
    if not os.path.exists(fb):
        d, reg, bio = scanner(brut, x0, x1, z0, z1)
        sauver(fb, d, reg, bio)
    src, sreg, sbio = charger(fs)
    br, breg, bbio = charger(fb)
    manque = ~br['present']
    if manque.any():
        zz, xx = np.nonzero(manque)
        raise SystemExit(f'monde neuf non prégénéré sur la boîte de travail : {int(manque.sum())} colonnes manquent '
                         f'(x {xx.min() + x0}..{xx.max() + x0}, z {zz.min() + z0}..{zz.max() + z0})')
    return (src, sreg, sbio), (br, breg, bbio)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--brut', required=True); ap.add_argument('--cite', required=True)
    ap.add_argument('--sortie', required=True)
    ap.add_argument('--dx', type=int, required=True); ap.add_argument('--dz', type=int, required=True)
    ap.add_argument('--dy', type=int, default=DY_DEFAUT)
    ap.add_argument('--douves', dest='douves', action='store_true', default=True)
    ap.add_argument('--sans-douves', dest='douves', action='store_false')
    ap.add_argument('--sans-chemin', dest='chemin', action='store_false', default=True)
    ap.add_argument('--raser', action='append', default=[], metavar='x0:x1:z0:z1',
                    help='boîte (monde fini) d une structure du monde neuf à raser, terrain et arbres refaits')
    ap.add_argument('--sans-passerelles', dest='passerelles', action='store_false', default=True)
    ap.add_argument('--rendus', default=None)
    ap.add_argument('--cache', default=None)
    ap.add_argument('--etape', default='tout', choices=['dessin', 'tout'])
    a = ap.parse_args()
    if a.dx % 16 or a.dz % 16:
        raise SystemExit('dx et dz doivent être des multiples de 16 (un chunk source = un chunk cible)')
    P = dict(PARAMS, dx=a.dx, dy=a.dy, dz=a.dz, douves=a.douves, chemin=a.chemin, passerelles=a.passerelles,
             raser=[tuple(int(v) for v in r.split(':')) for r in a.raser])
    P['niveau_eau'] = -43 + a.dy
    cache = a.cache or os.path.join(a.sortie + '_travail')
    rendus = a.rendus or os.path.join(cache, 'rendus')
    os.makedirs(rendus, exist_ok=True)
    t = time.time()
    (src, sreg, sbio), (br, breg, bbio) = scans(P, a.brut, a.cite, cache)
    print(f'scans : {time.time() - t:.0f} s')
    from dessin import concevoir
    D = concevoir(P, src, sreg, br, breg)
    import apercu
    apercu.dessin(D, br, breg, rendus, P)
    g = D['grille']
    np.savez_compressed(os.path.join(cache, 'dessin.npz'), box=np.array([g.x0, g.x1, g.z0, g.z1]),
                        **{k: D[k] for k in ('masque', 'modif', 'W', 'G', 'inner', 's', 'chemin', 'eau_nat_gardee', 'passerelle', 'clairiere')})
    json.dump(P, open(os.path.join(cache, 'params.json'), 'w'), indent=1)
    print(f'dessin : {time.time() - t:.0f} s, aperçus dans {rendus}')
    if a.etape == 'dessin':
        return
    import ecriture
    ecriture.ecrire(P, D, a.brut, a.cite, a.sortie, (src, sreg, sbio), (br, breg, bbio), cache)
    print(f'fini en {time.time() - t:.0f} s -> {a.sortie}')


if __name__ == '__main__':
    main()
