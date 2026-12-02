"""Fond les tours de la caserne MineColonies dans la caserne elle-meme (point 15 : la caserne devient un seul batiment).

Dans MineColonies, `barracksN` ne pose que la caserne et des blocs de hutte de tour ; chaque tour est un autre plan
(`barrackstowerN`), pose plus tard par son propre chantier. Chez nous la caserne se construit d'un coup avec ses tours :
ce script ecrit, pour un style, cinq `barracksN` ou les tours du niveau N sont deja dessinees aux emplacements des tours
du niveau 5 (donc les 4 tours sont la des le niveau 1), et ou il ne reste aucun bloc de hutte de tour.

- Les plans sont lus dans le jar MineColonies de `mod/libs` (rien n'est copie du jar dans le repo, sauf le resultat).
- Le plan de tour de chaque emplacement est celui ecrit dans l'entite du bloc de hutte de tour (`path`), au niveau N.
- La tour est tournee comme MineColonies la tournerait (orientation du bloc de hutte de tour dans la caserne, moins
  celle du bloc de hutte dans le plan de tour) et calee sur le bloc de hutte de tour.
- La tour remplace tout ce qui est dans sa boite (air compris), comme son chantier le faisait en jeu ; un bloc de
  substitution de la tour garde le bloc de la caserne.
- Les cinq niveaux gardent la taille du plan MineColonies (deja la meme aux 5 niveaux). Si une tour depasse la boite, le
  script s'arrete : ce style est a traiter a part (boite a agrandir, voir docs/caserne-unique-exploration.md).

Sortie : mod/src/main/resources/interregne_caserne/<style>/<prefixe>barracksN.blueprint, lue a la place du plan du jar
par StructurePacksMixin (ce dossier n'est PAS un pack Structurize : rien ne s'y ajoute au catalogue).

Usage (depuis la racine du repo ; pip install nbtlib) :
    python -I -X utf8 mod/tools/merge_barracks.py medievalspruce
    python -I -X utf8 mod/tools/merge_barracks.py medievalspruce alt      # la variante altbarracks
Puis : python -I -X utf8 mod/tools/check_blueprints.py mod/src/main/resources/interregne_caserne
On peut le relancer : le resultat ne change plus.
"""
import glob
import gzip
import io
import os
import sys
import zipfile

import nbtlib
from nbtlib.tag import Compound, Int, IntArray, List, Short, String

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
OUT = os.path.join(ROOT, 'mod', 'src', 'main', 'resources', 'interregne_caserne')
TOWER_HUT = 'minecolonies:blockhutbarrackstower'
SUBSTITUTION = 'structurize:blocksubstitution'
# Facing 2D data value, as Direction.get2DDataValue: a quarter turn clockwise adds one
FACINGS = ['south', 'west', 'north', 'east']


def jar():
    hits = glob.glob(os.path.join(ROOT, 'mod', 'libs', 'minecolonies-*.jar'))
    if not hits:
        sys.exit('jar MineColonies introuvable dans mod/libs')
    return zipfile.ZipFile(hits[0])


def load(z, path):
    with z.open(path) as f:
        return nbtlib.File.parse(io.BytesIO(gzip.decompress(f.read())))


def decode(root):
    sx, sy, sz = int(root['size_x']), int(root['size_y']), int(root['size_z'])
    flat = []
    for v in root['blocks']:
        v = int(v) & 0xffffffff
        flat += [(v >> 16) & 0xffff, v & 0xffff]
    return flat[:sx * sy * sz], (sx, sy, sz)


def encode(flat):
    ints = []
    for i in range(0, len(flat), 2):
        value = (flat[i] << 16) | (flat[i + 1] if i + 1 < len(flat) else 0)
        ints.append(value - 0x100000000 if value >= 0x80000000 else value)
    return IntArray(ints)


def rotate_xz(x, z, k):
    """BlockPos.rotate(CLOCKWISE_90) k times: (x, z) -> (-z, x)."""
    for _ in range(k % 4):
        x, z = -z, x
    return x, z


def rotate_state(entry, k):
    """A palette entry turned k quarter turns clockwise (facing, axis, rotation, and the four sides of fences/walls/panes)."""
    if k % 4 == 0 or 'Properties' not in entry:
        return entry
    props = dict(entry['Properties'])
    out = {}
    for key, value in props.items():
        value = str(value)
        if key in ('facing', 'horizontal_facing') and value in FACINGS:
            out[key] = String(FACINGS[(FACINGS.index(value) + k) % 4])
        elif key == 'axis' and value in ('x', 'z') and k % 2 == 1:
            out[key] = String('z' if value == 'x' else 'x')
        elif key == 'rotation':
            out[key] = String(str((int(value) + 4 * k) % 16))
        elif key in FACINGS:
            out[FACINGS[(FACINGS.index(key) + k) % 4]] = String(value)
        else:
            out[key] = String(value)
    rotated = Compound({'Name': entry['Name'], 'Properties': Compound(out)})
    return rotated


def hut_spots(root):
    """(x, y, z, facing, tower path) of each tower hut block of a barracks blueprint."""
    flat, (sx, sy, sz) = decode(root)
    pal = root['palette']
    paths = {(int(t['x']), int(t['y']), int(t['z'])): str(t.get('path', '')) for t in root['tile_entities']}
    spots = []
    for i, p in enumerate(flat):
        if str(pal[p]['Name']) == TOWER_HUT:
            x, z, y = i % sx, (i // sx) % sz, i // (sx * sz)
            spots.append((x, y, z, str(pal[p]['Properties']['facing']), paths.get((x, y, z), '')))
    return spots


def palette_index(palette, entry, index):
    key = str(entry)
    if key not in index:
        index[key] = len(palette)
        palette.append(entry)
    return index[key]


def merge(z, base, style, prefix, level, spots5):
    root = load(z, base + prefix + 'barracks%d.blueprint' % level)
    flat, (sx, sy, sz) = decode(root)
    palette = list(root['palette'])
    index = {str(e): i for i, e in enumerate(palette)}
    air = palette_index(palette, Compound({'Name': String('minecraft:air')}), index)
    tiles = {(int(t['x']), int(t['y']), int(t['z'])): t for t in root['tile_entities']}
    mods = {str(m) for m in root['required_mods']}

    # The tower huts of this level go: no tower is ever a building of its own
    for i, p in enumerate(flat):
        if str(palette[p]['Name']) == TOWER_HUT:
            flat[i] = air
            tiles.pop((i % sx, i // (sx * sz), (i // sx) % sz), None)

    for (hx, hy, hz, facing, path) in spots5:
        # The path is from the pack's root, the barracks sits in its military/ folder
        # (written "military/barrackstower1.blueprint" or without the extension, depending on the style)
        stem = path[:-len('.blueprint')] if path.endswith('.blueprint') else path
        tower_path = base.rsplit('/', 2)[0] + '/' + stem.rstrip('0123456789') + '%d.blueprint' % level
        tower = load(z, tower_path)
        tflat, (tx, ty, tz) = decode(tower)
        tpal = tower['palette']
        off = tower['optional_data']['structurize']['primary_offset']
        ox, oy, oz = int(off['x']), int(off['y']), int(off['z'])
        own = str(tpal[tflat[(oy * tz + oz) * tx + ox]]['Properties']['facing'])
        k = (FACINGS.index(facing) - FACINGS.index(own)) % 4
        mods |= {str(m) for m in tower['required_mods']}
        rotated = {}
        for i, p in enumerate(tflat):
            x, z_, y = i % tx, (i // tx) % tz, i // (tx * tz)
            name = str(tpal[p]['Name'])
            if name == SUBSTITUTION:
                continue
            dx, dz = rotate_xz(x - ox, z_ - oz, k)
            wx, wy, wz = hx + dx, hy + (y - oy), hz + dz
            if not (0 <= wx < sx and 0 <= wy < sy and 0 <= wz < sz):
                if name in ('minecraft:air', 'minecraft:cave_air'):
                    continue
                sys.exit('%s niveau %d : la tour %s en %s depasse la boite de la caserne (%d,%d,%d) : style a traiter a part'
                         % (style, level, path, (hx, hy, hz), wx, wy, wz))
            if name == TOWER_HUT:
                entry = Compound({'Name': String('minecraft:air')})
            else:
                if p not in rotated:
                    rotated[p] = rotate_state(tpal[p], k)
                entry = rotated[p]
            flat[(wy * sz + wz) * sx + wx] = palette_index(palette, entry, index)
            tiles.pop((wx, wy, wz), None)
        for t in tower['tile_entities']:
            x, y, z_ = int(t['x']), int(t['y']), int(t['z'])
            if (x, y, z_) == (ox, oy, oz) or str(t['id']) == 'minecolonies:colonybuilding':
                continue
            dx, dz = rotate_xz(x - ox, z_ - oz, k)
            moved = Compound(t)
            moved['x'], moved['y'], moved['z'] = Short(hx + dx), Short(hy + y - oy), Short(hz + dz)
            tiles[(hx + dx, hy + y - oy, hz + dz)] = moved
        if len(tower['entities']):
            sys.exit('%s : la tour %s a des entites (cadres, ...) : a gerer dans le script' % (style, tower_path))

    # Unused palette entries out, air first is not required by Structurize but keep the order stable
    used = sorted(set(flat))
    remap = {old: new for new, old in enumerate(used)}
    root['palette'] = List[Compound]([palette[i] for i in used])
    root['blocks'] = encode([remap[p] for p in flat])
    root['tile_entities'] = List[Compound](sorted(tiles.values(), key=lambda t: (int(t['y']), int(t['z']), int(t['x']))))
    root['required_mods'] = List[String]([String(m) for m in sorted(mods)])
    return root


def main():
    args = sys.argv[1:]
    if not args:
        sys.exit(__doc__)
    style = args[0]
    prefix = args[1] if len(args) > 1 else ''
    z = jar()
    base = 'blueprints/minecolonies/%s/military/' % style
    spots5 = hut_spots(load(z, base + prefix + 'barracks5.blueprint'))
    if not spots5:
        sys.exit('%s : aucune tour dans %sbarracks5' % (style, prefix))
    print('%s %sbarracks : tours du niveau 5 en %s' % (style, prefix, [(s[0], s[1], s[2], s[3]) for s in spots5]))
    out = os.path.join(OUT, style)
    os.makedirs(out, exist_ok=True)
    for level in range(1, 6):
        root = merge(z, base, style, prefix, level, spots5)
        name = '%sbarracks%d.blueprint' % (prefix, level)
        buf = io.BytesIO()
        root.write(buf)
        with open(os.path.join(out, name), 'wb') as f:
            # mtime=0: relancer le script donne exactement le meme fichier
            f.write(gzip.compress(buf.getvalue(), mtime=0))
        print('  %s : %d entrees de palette, %d entites de bloc' % (name, len(root['palette']), len(root['tile_entities'])))


if __name__ == '__main__':
    main()
