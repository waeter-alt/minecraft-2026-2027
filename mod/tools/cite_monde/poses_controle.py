"""Poses RouteShot du contrôle en jeu du monde fini (nom x y z yaw pitch [heure]), calculées sur le monde lui-même.

  python poses_controle.py --sortie <monde fini> [--travail <sortie>_travail] > poses.txt

Sol des quatre côtés (berge intérieure vers l'extérieur, berge extérieure vers la cité), pont-levis, bout du pont de
pierre (vers le sud et vers la cité), passerelles et sentiers est/ouest, remparts vers l'extérieur, 4 vues obliques
de loin, 1 du ciel, intérieur (place, salle des portails, boutique, trésor du palais).
Lacet Minecraft : 0 = sud (+z), 90 = ouest, 180 = nord, -90 = est.
"""
from __future__ import annotations

import argparse
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from blocs import Biomes, Classes, Registre  # noqa: E402
import rendu  # noqa: E402

MATIN = 1500


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--sortie', required=True)
    ap.add_argument('--travail')
    a = ap.parse_args()
    trav = a.travail or a.sortie + '_travail'
    P = json.load(open(os.path.join(trav, 'params.json')))
    Dz = np.load(os.path.join(trav, 'dessin.npz'))
    x0, x1, z0, z1 = (int(v) for v in Dz['box'])
    W = Dz['W'].astype(bool)
    reg, bio = Registre(), Biomes()
    cl = Classes(reg)
    L = rendu.Lecteur(a.sortie, reg, bio)
    fx, fz = P['fx'] + P['dx'], P['fz'] + P['dz']
    dy = P['dy']

    def sol(x, z, ymax=319):
        c = L.colonne(int(math.floor(x)), int(math.floor(z)))
        for y in range(ymax, -64, -1):
            b = int(c[y + 64])
            if not (cl.air[b] or cl.feuille[b] or cl.plante[b] or cl.decor[b]):
                return y
        return 64

    def lacet(dx_, dz_):
        return math.degrees(math.atan2(-dx_, dz_))

    poses = []

    def pose(nom, x, z, yaw, pitch=4.0, y=None, oeil=1.7):
        yy = (sol(x, z) + 1 + oeil) if y is None else y
        poses.append(f'{nom} {x + .5:.1f} {yy:.1f} {z + .5:.1f} {yaw:.1f} {pitch:.1f} {MATIN}')

    # sol des quatre côtés : rayon depuis la fontaine jusqu'aux douves
    for nom, ang in (('nord', 180), ('ouest', 90), ('est', -90), ('nord_ouest', 135), ('nord_est', -135),
                     ('sud_ouest', 66), ('sud_est', -66)):
        ux, uz = -math.sin(math.radians(ang)), math.cos(math.radians(ang))
        t, ent, sortie_ = 50.0, None, None
        while t < 800:
            x, z = fx + ux * t, fz + uz * t
            i, j = int(z) - z0, int(x) - x0
            if not (0 <= i < W.shape[0] and 0 <= j < W.shape[1]):
                break
            if W[i, j] and ent is None:
                ent = t
            if ent is not None and not W[i, j]:
                sortie_ = t
                break
            t += 1
        if ent is None or sortie_ is None:
            continue
        k = 5
        while k < 40 and W[int(fz + uz * (ent - k)) - z0, int(fx + ux * (ent - k)) - x0]:
            k += 1
        xi, zi = fx + ux * (ent - k - 3), fz + uz * (ent - k - 3)
        pose(f'sol_{nom}_berge_int', xi, zi, lacet(ux, uz), 2)
        xo, zo = fx + ux * (sortie_ + 10), fz + uz * (sortie_ + 10)
        pose(f'sol_{nom}_berge_ext', xo, zo, lacet(-ux, -uz), 6)
    # jonctions fleuve / douves, vues de la berge extérieure
    for nom, (jx_, jz_), s_ in (('sud_ouest', (fx - 186, fz + 129), -1), ('sud_est', (fx + 172, fz + 129), 1)):
        px, pz = jx_ + s_ * 45, jz_ + 45
        while W[int(pz) - z0, int(px) - x0]:
            px += s_ * 2; pz += 2
        pose(f'jonction_{nom}', px, pz, lacet(jx_ - px, jz_ - pz), 8, oeil=2.5)
    # pont-levis et pont de pierre (axe sud de la cité)
    pose('pont_levis', fx, fz + 236, 0, 2)
    pose('pont_pierre_bout_vers_sud', fx, fz + 345, 0, 4)
    pose('pont_pierre_bout_vers_cite', fx, fz + 350, 180, 8)
    pose('chemin_sud_vers_cite', fx + 6, fz + 420, 175, 6)
    # portes et passerelles ouest / est
    for nom, s in (('ouest', -1), ('est', 1)):
        gx, gz = fx + s * 189.24, fz - 55
        t, ent, sortie_ = 0.0, None, None
        while t < 400:
            x = gx + s * t
            i, j = int(gz) - z0, int(x) - x0
            if not (0 <= j < W.shape[1]):
                break
            if W[i, j] and ent is None:
                ent = t
            if ent is not None and not W[i, j]:
                sortie_ = t
                break
            t += 1
        if ent is None:
            continue
        pose(f'passerelle_{nom}', gx + s * (ent + 6), gz, lacet(s, 0), 4, y=P['niveau_eau'] + 2 + 1.7)
        pose(f'sentier_{nom}_vers_porte', gx + s * (sortie_ + 25), gz, lacet(-s, 0), 6)
        pose(f'porte_{nom}_vers_dehors', gx + s * 3, gz, lacet(s, 0), 2)
        hx, hz = max(((gx + i, gz + 4 + k) for i in range(-3, 4) for k in range(0, 5)), key=lambda q: sol(*q))
        pose(f'rempart_{nom}_vers_dehors', hx, hz, lacet(s, 0), 22, oeil=3.6)
    # remparts : tour sud-est vers le sud
    cand = [(fx + i, fz + k) for i in range(20, 140, 3) for k in range(60, 160, 3)]
    cand = [q for q in cand if 96 <= sol(*q) <= 104] or cand
    hx, hz = max(cand, key=lambda q: q[1] - abs(q[0] - fx - 70) * 0.3)
    pose('rempart_sud_vers_dehors', hx, hz + 2, 0, 22, oeil=3.6)
    # vues de loin, du ciel
    for nom, ang in (('sud', 0), ('ouest', 90), ('nord', 180), ('est', -90)):
        ux, uz = -math.sin(math.radians(ang)), math.cos(math.radians(ang))
        x, z = fx + ux * 400, fz + uz * 400
        poses.append(f'loin_{nom} {x:.1f} 165 {z:.1f} {lacet(-ux, -uz):.1f} 13 {MATIN}')
    poses.append(f'ciel {fx + .5} 185 {fz + 20.5} 180 89.9 {MATIN}')
    # intérieur : place de la fontaine, salle des portails (portier), boutique, trésor du palais
    pose('place_fontaine', fx, fz + 24, 180, 6)
    pose('salle_portails', 2968 + P['dx'], -92 + P['dz'] + 5, 180, 5, y=-26 + dy + 1.7)
    pose('boutiques_rue', fx - 40, fz + 70, 180, 4)
    pose('palais_tresor', 2955 + P['dx'], -222 + P['dz'] + 10, 180, 12, y=-1 + dy + 2.5)
    pose('palais_vers_place', fx, fz - 230, 0, 8)
    print('\n'.join(poses))


if __name__ == '__main__':
    main()
