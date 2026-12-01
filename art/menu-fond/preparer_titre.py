"""Titre animé de l'écran titre : recadre les images rendues par rendre-titre.sh (trois couches), les réduit à la
taille voulue, encode les deux couches animées en AFMA (format d'animation de FancyMenu, avec transparence : intro
jouée une fois + boucle) et copie le tout dans mod/env/ et launcher/pack/.

Couches (empilées dans cet ordre par le layout, toutes de même taille et au même endroit) :
  titre_fond.afma   les grands cercles de runes qui tournent, derrière les lettres
  titre_fixe.png    les lettres KODISTAN et le sous-titre (image fixe)
  titre_avant.afma  le O-couronne qui tourne, l'épée qui balance et ses éclairs

Usage (depuis art/menu-fond), après `bash rendre-titre.sh` :
    python preparer_titre.py [--largeur 720] [--preset smallest_file]
Il faut les jars de FancyMenu et Konkrete dans mod/run/client/mods (./gradlew syncEnv) et `java` 21.
"""
import argparse
import glob
import os
import shutil
import subprocess

import numpy as np
from PIL import Image

ICI = os.path.dirname(os.path.abspath(__file__))
RACINE = os.path.abspath(os.path.join(ICI, '..', '..'))
FRAMES = os.path.join(ICI, '..', 'menu-titre', 'frames')
TRAVAIL = os.path.join(ICI, 'titre_travail')  # ignoré par git
DESTINATIONS = [
    os.path.join(RACINE, 'mod', 'env', 'config', 'fancymenu', 'assets', 'kodistan'),
    os.path.join(RACINE, 'launcher', 'pack', 'config', 'fancymenu', 'assets', 'kodistan'),
]
FRAME_MS = 80  # 12,5 images par seconde, comme rendre-titre.sh
COUCHES = ('fond', 'avant')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--largeur', type=int, default=900, help="largeur de l'image fixe (lettres), en pixels")
    ap.add_argument('--largeur-fond', type=int, default=560, help="largeur des images de la couche fond (cercles), en pixels")
    ap.add_argument('--largeur-avant', type=int, default=640, help="largeur des images de la couche avant (O et épée), en pixels")
    ap.add_argument('--avec-intro', action='store_true', help="encode aussi l'intro (le titre se dessine) : une quarantaine d'images de plus par couche")
    ap.add_argument('--preset', default='smallest_file')
    ap.add_argument('--sans-copie', action='store_true')
    ap.add_argument('--pas-fond', type=int, default=2, help="couche fond : une image sur N (les cercles tournent lentement : 6,25 images/s suffisent)")
    ap.add_argument('--pas-avant', type=int, default=1, help="couche avant : une image sur N (les petites couronnes tournent vite et les éclairs scintillent : 12,5 images/s)")
    ap.add_argument('--couches', nargs='*', default=list(COUCHES))
    ap.add_argument('--extra', nargs=argparse.REMAINDER, default=[], help="options passées telles quelles à l'encodeur AFMA")
    a = ap.parse_args()

    def liste(k):
        return sorted(glob.glob(os.path.join(FRAMES, k, '*.png')))

    toutes = liste('titre-fixe') + [f for c in COUCHES for ph in ('intro', 'boucle') for f in liste(f'titre-{ph}-{c}')]
    # zone commune à toutes les images (les couches se superposent pixel pour pixel) : union des boîtes d'opacité
    x0 = y0 = 10 ** 9
    x1 = y1 = 0
    for f in toutes:
        al = np.asarray(Image.open(f).convert('RGBA'))[:, :, 3]
        ys, xs = np.where(al > 3)
        if len(xs):
            x0, y0, x1, y1 = min(x0, xs.min()), min(y0, ys.min()), max(x1, xs.max() + 1), max(y1, ys.max() + 1)
    box = (int(x0), int(y0), int(x1), int(y1))
    ratio = (y1 - y0) / (x1 - x0)
    print('zone', box, 'ratio largeur/hauteur', round(1 / ratio, 4))

    def pret(f, larg):
        return Image.open(f).convert('RGBA').crop(box).resize((larg, round(larg * ratio)), Image.LANCZOS)

    shutil.rmtree(TRAVAIL, ignore_errors=True)
    os.makedirs(TRAVAIL)
    pret(liste('titre-fixe')[0], a.largeur).save(os.path.join(TRAVAIL, 'titre_fixe.png'), optimize=True)
    mods = os.path.join(RACINE, 'mod', 'run', 'client', 'mods')
    cp = ';'.join([glob.glob(os.path.join(mods, 'fancymenu_neoforge_*.jar'))[0], glob.glob(os.path.join(mods, 'konkrete_neoforge_*.jar'))[0]])
    for c in a.couches:
        larg = {'fond': a.largeur_fond, 'avant': a.largeur_avant}[c]
        pas = {'fond': a.pas_fond, 'avant': a.pas_avant}[c]
        for nom, ph in (('intro', 'intro'), ('main', 'boucle')) if a.avec_intro else (('main', 'boucle'),):
            d = os.path.join(TRAVAIL, f'{c}_{nom}')
            os.makedirs(d)
            for i, f in enumerate(liste(f'titre-{ph}-{c}')[::pas]):
                pret(f, larg).save(os.path.join(d, f'{i:04d}.png'))
        subprocess.run(['java', '-Xmx4g', '-cp', cp, 'de.keksuccino.fancymenu.util.resource.resources.texture.afma.creator.AfmaEncodeStandaloneTool',
                        '--main', os.path.join(TRAVAIL, f'{c}_main')] + (['--intro', os.path.join(TRAVAIL, f'{c}_intro')] if a.avec_intro else []) + [
                        '--output', os.path.join(TRAVAIL, f'titre_{c}.afma'), '--preset', a.preset,
                        '--frame-time', str(FRAME_MS * pas), '--intro-frame-time', str(FRAME_MS * pas), '--loop-count', '0'] + a.extra,
                       check=True, stdout=subprocess.DEVNULL)
    total = 0
    noms = ['titre_fixe.png'] + [f'titre_{c}.afma' for c in a.couches]
    for nom in noms:
        t = os.path.getsize(os.path.join(TRAVAIL, nom))
        total += t
        print(nom, t // 1024, 'Ko')
    print('total', total // 1024, 'Ko')
    if not a.sans_copie:
        for d in DESTINATIONS:
            os.makedirs(d, exist_ok=True)
            for nom in noms:
                shutil.copyfile(os.path.join(TRAVAIL, nom), os.path.join(d, nom))


if __name__ == '__main__':
    main()
