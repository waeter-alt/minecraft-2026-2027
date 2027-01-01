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
  voisins (2026-12-02, check_blueprints sur medievalspruce). Un bloc de substitution de la tour garde le bloc de la caserne,
  plein ou non : dans colonial et ancientathens, « plein » veut dire « le mur de la caserne passe ici », et le coller
  effacait ce mur.
- Une tour posee plus tot que dans MineColonies ne trouve pas toujours dessous ce qui la porte : RAISED (tours a l'etage)
  et DRAWN_TOWERS (tours dessinees dans la caserne) le lui donnent. Controles : check_flottants.py, check_acces_casernes.py.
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
SOLID_SUBSTITUTION = 'structurize:blocksolidsubstitution'
AIRS = ('minecraft:air', 'minecraft:cave_air', 'minecraft:void_air')
# Facing 2D data value, as Direction.get2DDataValue: a quarter turn clockwise adds one
FACINGS = ['south', 'west', 'north', 'east']
# Entity Facing byte (Direction 3D data value) of the horizontal directions, in the FACINGS order
FACING_BYTES = [3, 4, 2, 5]
# Casernes laissees de cote, avec la raison (elles ne sont alors pas proposees au catalogue)
EXCLUDED = {}
# Styles dont les tours sont dessinees dans la caserne elle-meme (plan de tour d'un seul bloc) : MineColonies ne les
# dessine qu'au fil des niveaux, et basses au debut. Chez nous les 4 tours sont la des le niveau 1 (Duncan, 2026-12-02) :
# graft_drawn_towers() recopie, tournee, la tour d'un emplacement de reference sur les emplacements ou elle manque.
#   reference  : emplacement (x, z) de hutte de tour, relatif a la hutte, dont la tour sert de modele ; None : chaque
#                emplacement reprend sa propre tour de first_form, sur place (Cite perdue : deux blocs-tours de deux
#                emplacements chacun, le second n'apparait qu'au niveau 2)
#   first_form : niveau dont la tour de reference sert aux niveaux en dessous (le premier ou elle est vraiment haute)
#   radius     : demi-cote de la fenetre ou l'on cherche la tour autour de son emplacement
#   rise       : une colonne fait partie de la tour si son sommet depasse l'emplacement d'au moins ce nombre de blocs
# ou, quand chaque emplacement a son modele :
#   spots      : emplacement -> (emplacement modele, niveau du modele), pour les niveaux ou MineColonies ne le dessine pas
#   boxes      : emplacement modele -> (x min, x max, z min, z max) des colonnes a recopier
# materials    : niveau -> blocs du modele a remplacer par ceux de ce niveau (la forme reste)
DRAWN_TOWERS = {
    'acacia': {'reference': (-9, 9), 'first_form': 3, 'radius': 7, 'rise': 3},
    'jungle': {'reference': (14, -9), 'first_form': 2, 'radius': 5, 'rise': 3},
    'shire': {'reference': (-21, 14), 'first_form': 3, 'radius': 3, 'rise': 3},
    'spacewars': {'reference': (-8, 8), 'first_form': 2, 'radius': 6, 'rise': 3},
    'lostcity': {'reference': None, 'first_form': 2, 'radius': 5, 'rise': 3},
    # Les tours y sont les pavillons d'angle du batiment ; le niveau 1 n'en a que la moitie arriere
    'colonial': {'reference': None, 'first_form': 2, 'radius': 3, 'rise': 1},
    # Les plans de tour n'y sont que l'interieur des deux ailes : sans l'aile, planchers et echelles pendaient dans le vide
    'ancientathens': {
        'spots': {(-2, 15): ((-2, 15), 3), (10, 13): ((-2, 15), 3)},
        'boxes': {(-2, 15): (-7, -1, 11, 17)},
        # MineColonies' own flag there (levels 4-5) stands 2 blocks lower than the left one: the pole loses rows 8 and 9
        'without_rows': {(10, 13): (8, 10)},
        'materials': {1: {'stone_bricks': 'cobblestone', 'stone_brick_slab': 'cobblestone_slab', 'stone_brick_stairs': 'cobblestone_stairs',
                          'spruce_slab': 'oak_slab', 'spruce_planks': 'oak_planks', 'spruce_fence': 'oak_fence'}},
    },
    # Les plans de tour n'y sont que des lits et des armoires
    'incan': {
        'spots': {(-13, -2): ((-13, -2), 3), (12, -2): ((-13, -2), 3), (-5, 5): ((5, 5), 1)},
        'boxes': {(-13, -2): (-15, -11, -4, 0), (5, 5): (3, 7, 3, 7)},
        'materials': {1: {'andesite': 'cobblestone', 'andesite_wall': 'cobblestone_wall'}, 2: {'andesite': 'cobblestone', 'andesite_wall': 'cobblestone_wall'}},
    },
}
# Styles dont des tours sont a l'etage, sur un corps de batiment que MineColonies ne construit qu'au niveau ou elles
# apparaissent (pagoda : 3 a gauche, 4 a droite). Aux niveaux d'avant, carry() monte ce corps, dans les blocs de la tour.
RAISED = {'pagoda'}
# Casernes -> emplacements (x, z) dont le plan de tour est l'amenagement d'une piece de la caserne. Au niveau 1 la piece est
# plus basse : ce qui atteint son toit n'est pas pose, sinon lits, poteaux et torches le percent.
ROOMS = {
    'fortress/military/altbarracks': {(-4, -15), (-4, -12), (-4, 9), (-4, 12)},
    'ancientathens/military/barracks': {(11, 2)},
}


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
    style = folder[len(PACKS):].split('/')[0]
    own_spots = {(x, y, z_) for x, y, z_, _, _ in hut_spots(root)}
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
        roof = {}
        if (hx, hz) in ROOMS.get(folder[len(PACKS):] + prefix + 'barracks', ()):
            under = {(hx + dx, hz + dz) for dx, dz in (rotate_xz(x - tox, z_ - toz, k) for x in range(tx) for z_ in range(tz))}
            for (x, y, z_), entry in cells.items():
                if (x, z_) in under and y >= hy and full_or_slope(entry):
                    roof[(x, z_)] = max(roof.get((x, z_), y), y)
            if max(roof.values()) - hy < 3:
                # Nobody stands under so low a roof: no room there yet, nor its ladder
                continue
            roof = {c: roof.get(c, max(roof.values())) for c in under}
        rotated = {}
        for i, p in enumerate(tflat):
            x, z_, y = i % tx, (i // tx) % tz, i // (tx * tz)
            name_ = str(tpal[p]['Name'])
            if name_ == SUBSTITUTION or name_ in AIRS and y > top.get((x, z_), -1):
                continue
            dx, dz = rotate_xz(x - tox, z_ - toz, k)
            pos = (hx + dx, hy + y - toy, hz + dz)
            if name_ == SOLID_SUBSTITUTION and (y >= toy or str(cells.get(pos, air)['Name']) not in (*AIRS, SUBSTITUTION)):
                continue
            # The tower hut becomes air too: on a lower level, the level 5 tower spot can sit on the barracks roof (lostcity)
            if (name_ in AIRS or name_ == TOWER_HUT) and pos in held and str(cells.get(pos, air)['Name']) not in AIRS:
                continue
            if pos[1] >= roof.get((pos[0], pos[2]), pos[1] + 1):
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
        if style in RAISED and hy > 0 and (hx, hy, hz) not in own_spots:
            columns = {}
            for i, p in enumerate(tflat):
                if i // (tx * tz) == toy and full(tpal[p]):
                    dx, dz = rotate_xz(i % tx - tox, (i // tx) % tz - toz, k)
                    columns[(hx + dx, hz + dz)] = rotate_state(tpal[p], k)
            carry(z, folder, prefix, level, (hx, hy, hz), columns, cells, tiles)
    return root, cells, tiles, entities, ground, mods


def full(entry):
    return re.search(r'(_log|_wood|_planks|bricks|cobblestone|stone|framed|blockpaperwall|_concrete|_terracotta)$', str(entry['Name'])) is not None


def full_or_slope(entry):
    return full(entry) or re.search(r'(_slab|_stairs|shingle\w*|_compat)$', str(entry['Name'])) is not None


def carry(z, folder, prefix, level, spot, columns, cells, tiles):
    """RAISED: the walls and the floor that carry a tower standing above the ground, down to the first solid block. Their
    shape (doorways included) is that of the first level where MineColonies draws the spot; each wall column is made of the
    tower's own bottom block (`columns`), so the tower reads as one building with its body."""
    for form in range(level + 1, 6):
        root = load(z, folder + prefix + 'barracks%d.blueprint' % form)
        if spot in {t[:3] for t in hut_spots(root)}:
            break
    flat, (sx, sy, sz) = decode(root)
    ox, oy, oz = offset(root)
    x0, x1 = min(c[0] for c in columns), max(c[0] for c in columns)
    z0, z1 = min(c[1] for c in columns), max(c[1] for c in columns)
    planks = Compound({'Name': String('minecraft:oak_planks')})
    ladders = [c for c, e in cells.items() if str(e['Name']) == 'minecraft:ladder' and x0 < c[0] < x1 and z0 < c[2] < z1 and c[1] < spot[1] - 1]
    entrances = doorways(cells, x0, x1, z0, z1, range(-oy, spot[1] - 3)) if ladders else []
    for x in range(x0, x1 + 1):
        for z_ in range(z0, z1 + 1):
            edge = x in (x0, x1) or z_ in (z0, z1)
            for y in range(spot[1] - 1, -oy, -1) if edge else [spot[1] - 1]:
                here = cells.get((x, y, z_))
                if here is not None and (full(here) or str(here['Name']) == SOLID_SUBSTITUTION):
                    if edge:
                        break
                    continue
                if full(root['palette'][flat[((y + oy) * sz + z_ + oz) * sx + x + ox]]):
                    cells[(x, y, z_)] = columns.get((x, z_), planks) if edge else planks
                    tiles.pop((x, y, z_), None)
    # A ladder the lower level left under this floor climbs through it, with the post it leans on: the room above has no other way in
    for x, y, z_ in ladders:
        entry = cells[(x, y, z_)]
        if y < spot[1] - 4 or str(cells[(x, y + 1, z_)]['Name']) == 'minecraft:ladder':
            continue
        dx, dz = {'north': (0, 1), 'south': (0, -1), 'east': (-1, 0), 'west': (1, 0)}[str(entry['Properties']['facing'])]
        for up in range(y + 1, spot[1]):
            cells[(x, up, z_)] = entry
            if not full(cells[(x + dx, up, z_ + dz)]):
                cells[(x + dx, up, z_ + dz)] = cells[(x + dx, y, z_ + dz)]
    # A path is lower than a block: standing on it, one's feet are not in the ladder and walking into it does not climb
    for x, y, z_ in ladders:
        if str(cells.get((x, y - 1, z_), planks)['Name']) == 'minecraft:dirt_path':
            cells[(x, y - 1, z_)] = Compound({'Name': String('minecraft:dirt')})
    # The yard round that ladder was open: the new walls keep a door where one walked in, the nearest to the ladder, framed in
    # the wall's own block (the drawn wall is full of gaps and posts there)
    if entrances:
        x, y, z_ = min(entrances, key=lambda c: (min(abs(c[0] - l[0]) + abs(c[2] - l[2]) for l in ladders), c))
        side = z_ in (z0, z1)
        out = ('south' if z_ == z1 else 'north') if side else ('east' if x == x1 else 'west')
        for along in (-1, 0, 1):
            for up in (0, 1, 2):
                pos = (x + along, y + up, z_) if side else (x, y + up, z_ + along)
                tiles.pop(pos, None)
                if along == 0 and up < 2:
                    cells[pos] = Compound({'Name': String('minecraft:oak_door'), 'Properties': Compound({
                        'facing': String(FACINGS[(FACINGS.index(out) + 2) % 4]), 'half': String('upper' if up else 'lower'),
                        'hinge': String('left'), 'open': String('false'), 'powered': String('false')})})
                elif (pos[0], pos[2]) not in ((x0, z0), (x0, z1), (x1, z0), (x1, z1)):
                    cells[pos] = columns.get((pos[0], pos[2]), planks)


def doorways(cells, x0, x1, z0, z1, floors):
    """The cells of the rectangle's sides (corners left out) where one walks in on the level, before walls close them."""
    def name(x, y, z_):
        return str(cells.get((x, y, z_), {'Name': SUBSTITUTION})['Name'])

    def walk(x, y, z_):
        under = name(x, y - 1, z_)
        return name(x, y, z_) in AIRS and name(x, y + 1, z_) in AIRS and (
            under == SOLID_SUBSTITUTION or full_or_slope(cells[(x, y - 1, z_)]) or under.endswith(('dirt', 'dirt_path', 'grass_block')))

    sides = [(x, z_, 0, d) for z_, d in ((z0, -1), (z1, 1)) for x in range(x0 + 1, x1)] + [(x, z_, d, 0) for x, d in ((x0, -1), (x1, 1)) for z_ in range(z0 + 1, z1)]
    return [(x, y, z_) for x, z_, dx, dz in sides for y in floors if walk(x, y, z_) and walk(x + dx, y, z_ + dz) and walk(x - dx, y, z_ - dz)]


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


def leaves(entry):
    # A tree next to a tower (shire) is not part of it: its leaves are neither copied nor dug, or they float
    return str(entry['Name']).endswith('leaves')


def tower_columns(cells, spot, radius, rise):
    """The (x, z) columns of the tower drawn round a spot: those whose top is at least `rise` above the spot, connected to
    the spot's column within the window, plus one column all round (eaves, stairs)."""
    sx_, sy_, sz_ = spot
    tops = {}
    for (x, y, z_), entry in cells.items():
        if abs(x - sx_) <= radius and abs(z_ - sz_) <= radius and str(entry['Name']) not in AIRS and str(entry['Name']) != SUBSTITUTION and not leaves(entry):
            tops[(x, z_)] = max(tops.get((x, z_), y), y)
    high = {c for c, top in tops.items() if top >= sy_ + rise}
    start = min(high, key=lambda c: (abs(c[0] - sx_) + abs(c[1] - sz_), c), default=None)
    if start is None:
        return set()
    seen, todo = {start}, [start]
    while todo:
        x, z_ = todo.pop()
        for c in ((x + 1, z_), (x - 1, z_), (x, z_ + 1), (x, z_ - 1)):
            if c in high and c not in seen:
                seen.add(c)
                todo.append(c)
    ring = {(x + dx, z_ + dz) for x, z_ in seen for dx in (-1, 0, 1) for dz in (-1, 0, 1)}
    return {c for c in ring if abs(c[0] - sx_) <= radius and abs(c[1] - sz_) <= radius and c in tops}


def in_materials(entry, names):
    space, name = str(entry['Name']).split(':')
    if space != 'minecraft' or name not in names:
        return entry
    entry = Compound(entry)
    entry['Name'] = String('minecraft:' + names[name])
    return entry


def graft_drawn_towers(z, folder, prefix, levels, spots5, style):
    """DRAWN_TOWERS: at each level, the spots whose tower MineColonies has not drawn yet (and every spot below first_form)
    get the reference tower of that level (of first_form below it), turned to the spot's facing; without a reference, each
    spot below first_form gets its own tower of first_form, where it is. Whole columns are copied (stilts, foundations,
    roof), so the level up looks like the tower grown, not another one."""
    conf = DRAWN_TOWERS[style]
    own = conf.get('spots')
    sources = {n: (dict(levels[n][1]), dict(levels[n][2]), list(levels[n][3])) for n in levels}
    for n, (root, cells, tiles, entities, ground, mods) in levels.items():
        drawn = {(s[0], s[2]) for s in hut_spots(load(z, folder + prefix + 'barracks%d.blueprint' % n))}
        grafts = []
        for s, spot in enumerate(spots5):
            if own is not None:
                if (spot[0], spot[2]) in own and (spot[0], spot[2]) not in drawn:
                    model, first = own[(spot[0], spot[2])]
                    x0, x1, z0, z1 = conf['boxes'][model]
                    columns = {(x, z_) for x in range(x0, x1 + 1) for z_ in range(z0, z1 + 1)}
                    grafts.append((s, spot, next(r for r in spots5 if (r[0], r[2]) == model), columns, max(n, first)))
                continue
            form = max(n, conf['first_form'])
            if n >= conf['first_form'] and (conf['reference'] is None or (spot[0], spot[2]) in drawn):
                continue
            ref = spot if conf['reference'] is None else next(r for r in spots5 if (r[0], r[2]) == conf['reference'])
            if conf['reference'] is not None and (ref[0], ref[2]) not in {(r[0], r[2]) for r in hut_spots(load(z, folder + prefix + 'barracks%d.blueprint' % form))}:
                sys.exit('%s : la tour de reference %s n\'est pas dessinee au niveau %d' % (style, conf['reference'], form))
            columns = tower_columns(sources[form][0], (ref[0], ref[1], ref[2]), conf['radius'], conf['rise'])
            if (0, 0) in columns:
                sys.exit('%s : la tour de %s touche la hutte de caserne' % (style, (ref[0], ref[2])))
            grafts.append((s, spot, ref, columns, form))
        for s, (hx, hy, hz, facing, _), ref, columns, form in grafts:
            src_cells, src_tiles, src_entities = sources[form]
            k = (FACINGS.index(facing) - FACINGS.index(ref[3])) % 4
            moved = {}
            for (x, z_) in columns:
                dx, dz = rotate_xz(x - ref[0], z_ - ref[2], k)
                moved[(x, z_)] = (hx + dx, hz + dz)
            targets = set(moved.values())
            cut, resume = conf.get('without_rows', {}).get((hx, hz), (0, 0))
            for pos in [p for p in cells if (p[0], p[2]) in targets and not leaves(cells[p])]:
                del cells[pos]
            for pos in [p for p in tiles if (p[0], p[2]) in targets]:
                del tiles[pos]
            entities[:] = [e for e in entities if (int(float(e['Pos'][0]) // 1), int(float(e['Pos'][2]) // 1)) not in targets]
            rotated = {}
            for (x, y, z_), entry in src_cells.items():
                if (x, z_) in moved and not leaves(entry) and not cut <= y < resume:
                    key = str(entry)
                    if key not in rotated:
                        rotated[key] = in_materials(rotate_state(entry, k), conf.get('materials', {}).get(n, {}))
                    tx, tz = moved[(x, z_)]
                    cells[(tx, hy + y - ref[1] - (resume - cut if y >= resume else 0), tz)] = rotated[key]
            for (x, y, z_), t in src_tiles.items():
                if (x, z_) in moved and (x, y, z_) != (0, 0, 0) and not cut <= y < resume:
                    tx, tz = moved[(x, z_)]
                    tiles[(tx, hy + y - ref[1] - (resume - cut if y >= resume else 0), tz)] = Compound(t)
            # A door of the copied tower may meet a wall of this level that its own level does not have: the wall opens there
            for (x, y, z_), entry in src_cells.items():
                if (x, z_) not in moved or not str(entry['Name']).endswith('_door'):
                    continue
                for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if (x + dx, z_ + dz) in moved or str(src_cells.get((x + dx, y, z_ + dz), entry)['Name']) not in AIRS:
                        continue
                    ax, az = rotate_xz(x + dx - ref[0], z_ + dz - ref[2], k)
                    pos = (hx + ax, hy + y - ref[1], hz + az)
                    if pos in cells and str(cells[pos]['Name']) not in AIRS:
                        cells[pos] = src_cells[(x + dx, y, z_ + dz)]
                        tiles.pop(pos, None)
            for m, e in enumerate(src_entities):
                if (int(float(e['Pos'][0]) // 1), int(float(e['Pos'][2]) // 1)) in moved:
                    e = shifted(turned(e, ref[0], ref[1], ref[2], k), hx, hy, hz)
                    e['UUID'] = uuid(folder, prefix, n, 'graft', s, m)
                    entities.append(e)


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
    style = folder[len(PACKS):].split('/')[0]
    if style in DRAWN_TOWERS:
        graft_drawn_towers(z, folder, prefix, levels, spots5, style)
    lo =[min(min(p[i] for p in levels[n][1]) for n in levels) for i in range(3)]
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
