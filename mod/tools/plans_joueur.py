"""Les plans tels que le jeu les sert aux joueurs : ceux du jar MineColonies, remplaces par les notres (casernes, fermes)
comme le fait StructurePacksMixin, et notre pack commun. Lu par planches_plans.py et check_flottants.py.
"""
import functools
import json
import os
import re

import nbtlib

import merge_barracks as M

RES = os.path.join(M.ROOT, 'mod', 'src', 'main', 'resources')
OWN = 'interregne/'                    # cles de notre pack commun (interregne/commerce/relais1)
# StylePacks.EXCLUDED : styles absents du catalogue
EXCLUDED_STYLES = {'cavern', 'truedwarven', 'jungle', 'darkoak', 'warped', 'spacewars'}
# CatalogueIndex.HIDDEN : batiments que le catalogue ne montre jamais (la tour de caserne est fondue dans la caserne) ;
# BuildingUnlocks.RETIRES : l'universite
HIDDEN = re.compile(r'/(alt)?(builder|courier|deliveryman|barrackstower|university)[a-z]*\d*$')
# CatalogueIndex.GABARITS : les reperes de decoupage du style Fortress
GABARITS = re.compile(r'/decorations/misc/(fullchunk|halfchunk|twowide|twosquared|threelong)$')


@functools.lru_cache(maxsize=1)
def jar():
    z = M.jar()
    return z, frozenset(z.namelist())


@functools.lru_cache(maxsize=1)
def _hauteurs():
    z, names = jar()
    packs = {n.split('/')[2]: json.loads(z.read(n))['name'] for n in names if re.fullmatch(re.escape(M.PACKS) + r'[^/]+/pack\.json', n)}
    with open(os.path.join(RES, 'interregne', 'ancres_sol.txt'), encoding='utf8') as f:
        return packs, dict(line.rstrip('\n').split('\t') for line in f if '\t' in line)


def ground(key, root):
    """La rangee de la boite qui arrive au ras du terrain, comme AncreSol.decalage la donne au jeu."""
    packs, corrected = _hauteurs()
    folder, name = key.split('/')[-2:]
    ox, oy, oz = M.offset(root)
    fixed = corrected.get('%s|%s/%s' % (packs.get(key.split('/')[0], ''), folder, re.sub('[1-5]$', '', name)))
    if fixed is not None:
        return oy - int(fixed)
    for t in root['tile_entities']:
        if (int(t['x']), int(t['y']), int(t['z'])) == (ox, oy, oz):
            for tag in t.get('blueprintDataProvider', {}).get('posTagMap', []):
                if any(str(n['tagName']) == 'groundlevel' for n in tag['tagNameList']):
                    return oy + int(tag['tagPos']['y'])
    return oy - 1


def _served(key):
    if key.startswith(OWN):
        return os.path.join(RES, 'blueprints', 'interregne', *key.split('/')) + '.blueprint'
    for folder in ('interregne_caserne', 'interregne_fermes'):
        path = os.path.join(RES, folder, *key.split('/')) + '.blueprint'
        if os.path.exists(path):
            return path
    return None


def replaced(key):
    return not key.startswith(OWN) and _served(key) is not None


def exists(key):
    served = _served(key)
    return os.path.exists(served) if served else M.PACKS + key + '.blueprint' in jar()[1]


def load(key):
    served = _served(key)
    return nbtlib.load(served) if served else load_stock(key)


def load_stock(key):
    path = M.PACKS + key + '.blueprint'
    return M.load(jar()[0], path) if path in jar()[1] else None


def scarecrow(root):
    """Un champ a epouvantail : le catalogue ne le propose plus, chaque ferme a le sien (BuildingUnlocks.hasScarecrow)."""
    return any(str(p['Name']) == 'minecolonies:blockhutfield' for p in root['palette'])


def keys(offered=True):
    """Tous les plans (cle avec le niveau) ; `offered` : seulement ceux que le catalogue propose."""
    out = []
    for name in sorted(jar()[1]):
        if name.startswith(M.PACKS) and name.endswith('.blueprint'):
            key = name[len(M.PACKS):-len('.blueprint')]
            if not offered or key.split('/')[0] not in EXCLUDED_STYLES and not HIDDEN.search(key) and not GABARITS.search(key):
                out.append(key)
    own = os.path.join(RES, 'blueprints', 'interregne', 'interregne')
    for d, _, names in os.walk(own):
        for n in names:
            if n.endswith('.blueprint'):
                out.append(OWN + os.path.relpath(os.path.join(d, n), own).replace(os.sep, '/')[:-len('.blueprint')])
    return sorted(out)
