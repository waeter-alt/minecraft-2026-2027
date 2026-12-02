"""Fond les tours de la caserne MineColonies dans la caserne elle-meme (point 15 : la caserne devient un seul batiment).

Dans MineColonies, `barracksN` ne pose que la caserne et des blocs de hutte de tour ; chaque tour est un autre plan
(`barrackstowerN`), pose plus tard par son propre chantier. Chez nous la caserne se construit d'un coup avec ses tours :
ce script ecrit, pour chaque caserne du jar (chaque style, chaque variante), cinq `barracksN` ou les tours du niveau N
sont deja dessinees aux emplacements des tours du niveau 5 (donc toutes les tours sont la des le niveau 1), et ou il ne
reste aucun bloc de hutte de tour.

- Les plans sont lus dans le jar MineColonies de `mod/libs` (rien n'est copie du jar dans le repo, sauf le resultat).
- Le plan de tour d'un emplacement : le nom ecrit dans l'entite du bloc de hutte de tour (`path`, sans son chiffre), cherche
  dans le dossier de la caserne, au niveau N ; `<prefixe>barrackstower` quand l'entite n'en dit rien.
- La tour est tournee comme MineColonies la tournerait (orientation du bloc de hutte de tour dans la caserne, moins celle
  du bloc de hutte dans le plan de tour) et calee sur le bloc de hutte de tour. Ses entites (porte-armures, cadres,
  tableaux) suivent.
- La tour remplace ce qui est dans sa silhouette (ses blocs, et l'air sous son sommet dans les colonnes qu'elle occupe).
  L'air autour d'elle dans sa boite ne creuse plus la caserne : le chantier de tour le faisait en jeu, et trouait les toits
  voisins (2026-12-02, check_blueprints sur medievalspruce). Un bloc de substitution de la tour garde le bloc de la caserne.
  Ni l'air d'une tour ni sa hutte ne creusent un bloc qui tient une tuile deja posee (dessous, ou derriere cote faite).
- Les cinq niveaux partagent une seule boite, calee sur la hutte. Quand une tour sort de la boite du plan MineColonies, la
  boite grandit (comme pad_blueprints.py) : ce qui est ajoute est de la substitution sous le niveau du sol (le terrain
  reste) et de l'air au-dessus. Le niveau du sol est le tag `groundlevel` de la hutte, sinon le bas du plan d'origine.

Sortie : mod/src/main/resources/interregne_caserne/<chemin dans le pack>, et index.txt (une caserne par ligne, sans le
niveau), lus a la place des plans du jar par StructurePacksMixin (ce dossier n'est PAS un pack Structurize : rien ne s'y
ajoute au catalogue). Les casernes absentes de l'index ne sont pas proposees (Caserne.converted).

Usage (depuis la racine du repo ; pip install nbtlib) :
    python -I -X utf8 mod/tools/merge_barracks.py            # toutes les casernes du jar, sauf EXCLUDED
    python -I -X utf8 mod/tools/merge_barracks.py medievalspruce nordic   # seulement ces styles (l'index garde les autres)
Puis : python -I -X utf8 mod/tools/check_blueprints.py mod/src/main/resources/interregne_caserne
On peut le relancer : le resultat ne change plus.
"""
import glob
import gzip
import hashlib
import io
import os
import re
import sys
import zipfile

import nbtlib
from nbtlib.tag import Byte, Compound, Double, Float, Int, IntArray, List, Short, String

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
OUT = os.path.join(ROOT, 'mod', 'src', 'main', 'resources', 'interregne_caserne')
PACKS = 'blueprints/minecolonies/'
HUT = 'minecolonies:blockhutbarracks'
TOWER_HUT = 'minecolonies:blockhutbarrackstower'
SUBSTITUTION = 'structurize:blocksubstitution'
AIRS = ('minecraft:air', 'minecraft:cave_air', 'minecraft:void_air')
# Facing 2D data value, as Direction.get2DDataValue: a quarter turn clockwise adds one
FACINGS = ['south', 'west', 'north', 'east']
# Entity Facing byte (Direction 3D data value) of the horizontal directions, in the FACINGS order
FACING_BYTES = [3, 4, 2, 5]
# Casernes laissees de cote, avec la raison (elles ne sont alors pas proposees au catalogue)
EXCLUDED = {}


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


def offset(root):
    off = root['optional_data']['structurize']['primary_offset']
    return int(off['x']), int(off['y']), int(off['z'])


def rotate_xz(x, z, k):
    """BlockPos.rotate(CLOCKWISE_90) k times: (x, z) -> (-z, x)."""
    for _ in range(k % 4):
        x, z = -z, x
    return x, z


def rotate_state(entry, k):
    """A palette entry turned k quarter turns clockwise (facing, axis, rotation, and the four sides of fences/walls/panes)."""
    if k % 4 == 0 or 'Properties' not in entry:
        return entry
    out = {}
    for key, value in entry['Properties'].items():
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
    return Compound({'Name': entry['Name'], 'Properties': Compound(out)})


def hut_spots(root):
    """(x, y, z, facing, tower name) of each tower hut block of a barracks blueprint, relative to the barracks hut."""
    flat, (sx, sy, sz) = decode(root)
    pal = root['palette']
    ox, oy, oz = offset(root)
    names = {(int(t['x']), int(t['y']), int(t['z'])): str(t.get('path', '')) for t in root['tile_entities']}
    spots = []
    for i, p in enumerate(flat):
        if str(pal[p]['Name']) == TOWER_HUT:
            x, z, y = i % sx, (i // sx) % sz, i // (sx * sz)
            spots.append((x - ox, y - oy, z - oz, str(pal[p]['Properties']['facing']), names.get((x, y, z), '')))
    return spots


def tower_file(folder, prefix, name, level):
    """The tower blueprint of a spot: its name without the level digit, in the barracks' folder."""
    stem = os.path.basename(name[:-len('.blueprint')] if name.endswith('.blueprint') else name).rstrip('0123456789')
    return folder + (stem or prefix + 'barrackstower') + '%d.blueprint' % level


def uuid(*parts):
    digest = hashlib.md5(repr(parts).encode()).digest()
    return IntArray([int.from_bytes(digest[i:i + 4], 'big', signed=True) for i in range(0, 16, 4)])


def build(z, folder, prefix, level, spots5):
    """The level as cells relative to the barracks hut: {(x, y, z): palette entry}, tile entities, entities, ground y."""
    root = load(z, folder + prefix + 'barracks%d.blueprint' % level)
    flat, (sx, sy, sz) = decode(root)
    pal = root['palette']
    ox, oy, oz = offset(root)
    if str(pal[flat[(oy * sz + oz) * sx + ox]]['Name']) != HUT:
        sys.exit('%s%sbarracks%d : la hutte de caserne n\'est pas a l\'ancre' % (folder, prefix, level))
    air = Compound({'Name': String('minecraft:air')})
    cells = {}
    for i, p in enumerate(flat):
        x, z_, y = i % sx, (i // sx) % sz, i // (sx * sz)
        # The tower huts of this level go: no tower is ever a building of its own
        cells[(x - ox, y - oy, z_ - oz)] = air if str(pal[p]['Name']) == TOWER_HUT else pal[p]
    tiles = {}
    hut_te = None
    for t in root['tile_entities']:
        pos = (int(t['x']) - ox, int(t['y']) - oy, int(t['z']) - oz)
        if str(cells[pos]['Name']) in AIRS:
            continue
        tiles[pos] = t
        if pos == (0, 0, 0):
            hut_te = t
    entities = []
    for e in root['entities']:
        entities.append(shifted(e, -ox, -oy, -oz))
    ground = -oy
    if hut_te is not None and 'blueprintDataProvider' in hut_te:
        for tag in hut_te['blueprintDataProvider'].get('posTagMap', []):
            if any(str(n['tagName']) == 'groundlevel' for n in tag['tagNameList']):
                ground = int(tag['tagPos']['y'])
    mods = {str(m) for m in root['required_mods']}
    for s, (hx, hy, hz, facing, name) in enumerate(spots5):
        # What holds up the shingles already there (barracks and towers pasted before): the block under and the one behind,
        # ridge side. A tower's air never digs it, or the roof shows a hole where it meets the tower (check_blueprints,
        # medievalspruce and lostcity)
        held = supports(cells)
        path = tower_file(folder, prefix, name, level)
        if path not in z.namelist():
            # The hut may name a file the style renamed (lostcity: lostcitybarrackstowerN): the folder's only tower file then
            others = [n for n in z.namelist() if n.startswith(folder) and re.fullmatch(r'[a-z]*barrackstower%d\.blueprint' % level, n[len(folder):])]
            path = others[0] if len(others) == 1 else path
        if path not in z.namelist():
            sys.exit('%s : plan de tour introuvable (%s)' % (folder + prefix + 'barracks%d' % level, path))
        tower = load(z, path)
        tflat, (tx, ty, tz) = decode(tower)
        tpal = tower['palette']
        tox, toy, toz = offset(tower)
        anchor = tpal[tflat[(toy * tz + toz) * tx + tox]]
        own = str(anchor['Properties']['facing']) if 'Properties' in anchor and 'facing' in anchor['Properties'] else facing
        k = (FACINGS.index(facing) - FACINGS.index(own)) % 4
        mods |= {str(m) for m in tower['required_mods']}
        top = {}
        for i, p in enumerate(tflat):
            name_ = str(tpal[p]['Name'])
            if name_ not in AIRS and name_ != SUBSTITUTION:
                key = (i % tx, (i // tx) % tz)
                top[key] = max(top.get(key, -1), i // (tx * tz))
        rotated = {}
        for i, p in enumerate(tflat):
            x, z_, y = i % tx, (i // tx) % tz, i // (tx * tz)
            name_ = str(tpal[p]['Name'])
            if name_ == SUBSTITUTION or name_ in AIRS and y > top.get((x, z_), -1):
                continue
            dx, dz = rotate_xz(x - tox, z_ - toz, k)
            pos = (hx + dx, hy + y - toy, hz + dz)
            # The tower hut becomes air too: on a lower level, the level 5 tower spot can sit on the barracks roof (lostcity)
            if (name_ in AIRS or name_ == TOWER_HUT) and pos in held and str(cells.get(pos, air)['Name']) not in AIRS:
                continue
            if name_ == TOWER_HUT:
                entry = air
            else:
                if p not in rotated:
                    rotated[p] = rotate_state(tpal[p], k)
                entry = rotated[p]
            cells[pos] = entry
            tiles.pop(pos, None)
        for t in tower['tile_entities']:
            x, y, z_ = int(t['x']), int(t['y']), int(t['z'])
            if (x, y, z_) == (tox, toy, toz) or str(t['id']) == 'minecolonies:colonybuilding':
                continue
            dx, dz = rotate_xz(x - tox, z_ - toz, k)
            tiles[(hx + dx, hy + y - toy, hz + dz)] = Compound(t)
        for n, e in enumerate(tower['entities']):
            moved = turned(e, tox, toy, toz, k)
            moved = shifted(moved, hx, hy, hz)
            moved['UUID'] = uuid(folder, prefix, level, s, n)
            entities.append(moved)
    return root, cells, tiles, entities, ground, mods


def supports(cells):
    held = set()
    for (x, y, z_), entry in cells.items():
        props = entry.get('Properties', {})
        if str(entry['Name']) == 'domum_ornamentum:shingle' and str(props.get('facing', '')) in FACINGS:
            dx, dz = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[str(props['facing'])]
            held |= {(x, y - 1, z_), (x + dx, y, z_ + dz)}
    return held


def turned(e, ox, oy, oz, k):
    """An entity of a tower blueprint, turned k quarter turns round the tower's hut, relative to it."""
    e = Compound(e)
    px, py, pz = (float(v) for v in e['Pos'])
    dx, dz = rotate_xz(px - ox - 0.5, pz - oz - 0.5, k)
    e['Pos'] = List[Double]([Double(dx + 0.5), Double(py - oy), Double(dz + 0.5)])
    if 'TileX' in e:
        tx_, tz_ = rotate_xz(int(e['TileX']) - ox, int(e['TileZ']) - oz, k)
        e['TileX'], e['TileY'], e['TileZ'] = Int(tx_), Int(int(e['TileY']) - oy), Int(tz_)
    if 'Rotation' in e:
        e['Rotation'] = List[Float]([Float((float(e['Rotation'][0]) + 90 * k) % 360), e['Rotation'][1]])
    if 'Facing' in e and int(e['Facing']) in FACING_BYTES:
        e['Facing'] = Byte(FACING_BYTES[(FACING_BYTES.index(int(e['Facing'])) + k) % 4])
    return e


def shifted(e, dx, dy, dz):
    e = Compound(e)
    px, py, pz = (float(v) for v in e['Pos'])
    e['Pos'] = List[Double]([Double(px + dx), Double(py + dy), Double(pz + dz)])
    if 'TileX' in e:
        e['TileX'], e['TileY'], e['TileZ'] = Int(int(e['TileX']) + dx), Int(int(e['TileY']) + dy), Int(int(e['TileZ']) + dz)
    return e


def write(level_data, lo, hi, path):
    root, cells, tiles, entities, ground, mods = level_data
    size = tuple(hi[i] - lo[i] + 1 for i in range(3))
    sx, sy, sz = size
    palette, index = [], {}

    def idx(entry):
        key = str(entry)
        if key not in index:
            index[key] = len(palette)
            palette.append(entry)
        return index[key]

    air = idx(Compound({'Name': String('minecraft:air')}))
    sub = idx(Compound({'Name': String(SUBSTITUTION)}))
    flat = [0] * (sx * sy * sz)
    for y in range(sy):
        for z_ in range(sz):
            for x in range(sx):
                pos = (x + lo[0], y + lo[1], z_ + lo[2])
                entry = cells.get(pos)
                flat[(y * sz + z_) * sx + x] = idx(entry) if entry is not None else (sub if pos[1] < ground else air)
    used = sorted(set(flat))
    remap = {old: new for new, old in enumerate(used)}
    root['palette'] = List[Compound]([palette[i] for i in used])
    root['blocks'] = encode([remap[p] for p in flat])
    root['size_x'], root['size_y'], root['size_z'] = Short(sx), Short(sy), Short(sz)
    for axis, name in enumerate('xyz'):
        root['optional_data']['structurize']['primary_offset'][name] = Int(-lo[axis])
    out_tiles = []
    for (x, y, z_), t in sorted(tiles.items(), key=lambda item: (item[0][1], item[0][2], item[0][0])):
        t = Compound(t)
        t['x'], t['y'], t['z'] = Short(x - lo[0]), Short(y - lo[1]), Short(z_ - lo[2])
        if (x, y, z_) == (0, 0, 0) and 'blueprintDataProvider' in t:
            provider = t['blueprintDataProvider']
            for axis, name in enumerate('xyz'):
                provider['corner1'][name] = Int(lo[axis])
                provider['corner2'][name] = Int(hi[axis])
        out_tiles.append(t)
    root['tile_entities'] = List[Compound](out_tiles)
    root['entities'] = List[Compound]([shifted(e, -lo[0], -lo[1], -lo[2]) for e in entities])
    root['required_mods'] = List[String]([String(m) for m in sorted(mods)])
    buf = io.BytesIO()
    root.write(buf)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'wb') as f:
        # mtime=0: relancer le script donne exactement le meme fichier
        f.write(gzip.compress(buf.getvalue(), mtime=0))


def variants(z):
    """(folder, prefix) of every barracks of the jar: <pack>/military/[sub/](alt)barracks1..5.blueprint."""
    found = set()
    for name in z.namelist():
        m = re.match(r'(%s[^/]+/military/(?:[^/]+/)?)((?:alt)?)barracks1\.blueprint$' % re.escape(PACKS), name)
        if m:
            found.add((m.group(1), m.group(2)))
    return sorted(found)


def convert(z, folder, prefix):
    spots5 = hut_spots(load(z, folder + prefix + 'barracks5.blueprint'))
    levels = {n: build(z, folder, prefix, n, spots5) for n in range(1, 6)}
    lo = [min(min(p[i] for p in levels[n][1]) for n in levels) for i in range(3)]
    hi = [max(max(p[i] for p in levels[n][1]) for n in levels) for i in range(3)]
    rel = folder[len(PACKS):]
    for n, data in levels.items():
        write(data, lo, hi, os.path.join(OUT, rel, '%sbarracks%d.blueprint' % (prefix, n)))
    original = decode(load(z, folder + prefix + 'barracks5.blueprint'))[1]
    size = tuple(hi[i] - lo[i] + 1 for i in range(3))
    print('%-40s %d tour(s), boite %s%s' % (rel + prefix + 'barracks', len(spots5), size, '' if size == original else ' (MineColonies : %s)' % (original,)))
    return rel + prefix + 'barracks'


def main():
    only = set(sys.argv[1:])
    z = jar()
    index_path = os.path.join(OUT, 'index.txt')
    done = set()
    if only and os.path.exists(index_path):
        with open(index_path, encoding='utf8') as f:
            done = {line.strip() for line in f if line.strip() and line.split('/')[0] not in only}
    for folder, prefix in variants(z):
        style = folder[len(PACKS):].split('/')[0]
        key = folder[len(PACKS):] + prefix + 'barracks'
        if only and style not in only:
            continue
        if key in EXCLUDED:
            print('%-40s laissee de cote : %s' % (key, EXCLUDED[key]))
            continue
        done.add(convert(z, folder, prefix))
    with open(index_path, 'w', encoding='utf8', newline='\n') as f:
        f.write(''.join(line + '\n' for line in sorted(done)))


if __name__ == '__main__':
    main()
