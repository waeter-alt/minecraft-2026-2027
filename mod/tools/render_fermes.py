"""Rendus isometriques des fermes reecrites par merge_farms.py (chantier fermes-champ, conception §7 E3). PAS des captures en jeu.

Depuis la racine du repo :
    python -I -X utf8 mod/tools/render_fermes.py                 # les 25 variantes aux niveaux 1 et 5, et les 3 variantes
                                                                 # de reference (FULL) aux 5 niveaux, avec leur planche
    python -I -X utf8 mod/tools/render_fermes.py nordic 1 3      # les variantes dont le chemin contient "nordic", niveaux 1 et 3
Lit mod/src/main/resources/interregne_fermes/index.txt et fields.json. Ecrit screenshots/fermes/rendus/<variante>_niveauN.png
(deux vues cote a cote : cote champ, cote porte), les planches des 3 variantes de reference et controle.txt.

Meme moteur que render_relais.py / render_caserne.py (textures du jar client vanilla, blocs MineColonies et Domum en texture
de remplacement : l'image montre la forme, pas les materiaux). La pose est simulee sur un terrain plat dont la surface est la
couche du champ (yg) : `blocksubstitution` garde le terrain (herbe jusqu'a yg, air au-dessus), `blocksolidsubstitution` le
comble partout (terre). Un bloc en l'air, un trou ou une tranchee du plan se voient donc comme ils se verraient en jeu.
Sur chaque case etiquetee `interregne_champ`, une plante de remplacement (ble mur) montre l'emprise du champ.

Controle automatique par image (ecrit dans controle.txt et imprime) :
- en l'air : blocs non relies au terrain par une face ;
- trous : cases de surface a l'air libre dans la boite, et celles qui touchent le champ (tranchee) ;
- champ : chaque case etiquetee est une terre labouree a la surface, posee sur du plein, sans rien au-dessus d'elle
  (chevauchement avec le batiment) ;
- porte : positions des portes relatives a la hutte, comparees au niveau 1.
Pour « en l'air » et « trous », le plan du jar est pose de la meme facon : « dont N absents du plan du jar » compte ce
qui est de notre fait (0 = defauts herites de MineColonies).
"""
import collections
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtlib  # noqa: E402
from PIL import Image, ImageDraw, ImageFont  # noqa: E402

import render_relais as RR  # noqa: E402

ROOT = RR.ROOT
SRC = os.path.join(ROOT, 'mod', 'src', 'main', 'resources', 'interregne_fermes')
OUT = os.path.join(ROOT, 'screenshots', 'fermes', 'rendus')
TAG = 'interregne_champ'
FULL = ('medievaloak/agriculture/horticulture/farmer', 'caledonia/agriculture/horticulture/alfarmer',
        'nordic/agriculture/horticulture/farmer')
EMPTY = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air'}
SUB, SOLID_SUB = 'structurize:blocksubstitution', 'structurize:blocksolidsubstitution'
MARGIN = 3
DEPTH = 3  # couches de terrain rendues sous la surface
DIRS = {'north': (0, -1), 'east': (1, 0), 'south': (0, 1), 'west': (-1, 0)}
CW = ['north', 'east', 'south', 'west']
PLANT = ('interregne:plante', {})

_face = RR.face_textures


def face_textures(name, props):
    n = name.split(':')[1]
    if name == PLANT[0]:
        return (RR.T.get('wheat_stage7'),) * 3
    if n.endswith('_leaves'):
        return (RR.T.tint(n, (90, 150, 60)),) * 3
    if n == 'farmland':
        return RR.T.get('farmland_moist'), RR.T.get('dirt'), RR.T.get('dirt')
    if name.startswith('minecolonies:blockhut'):
        return (RR.T.solid((200, 40, 40, 255)),) * 3
    if name.startswith('domum_ornamentum:') or name.startswith('structurize:') or name.startswith('minecolonies:'):
        return (RR.T.get('spruce_planks'),) * 3 if n != 'shingle' else (RR.T.get('deepslate_tiles'),) * 3
    return _face(name, props)


_boxes = RR.boxes


def boxes(name, props):
    if name == PLANT[0]:
        return [(1, 0, 1, 15, 14, 15)]
    if name == 'minecraft:farmland':
        return [(0, 0, 0, 16, 15, 16)]
    return _boxes(name, props)


RR.face_textures = face_textures
RR.boxes = boxes

ALIAS = {'grass': 'short_grass', 'tall_grass': 'tall_grass_top', 'wall_torch': 'torch', 'large_fern': 'large_fern_top',
         'soul_wall_torch': 'soul_torch', 'redstone_wall_torch': 'redstone_torch'}


class Textures(RR.Textures):
    """Textures du jar avec quelques alias (bois des barrieres et escaliers, plantes renommees en 1.21)."""

    def get(self, name):
        if name not in self.cache:
            if not hasattr(self, 'names'):
                self.names = set(self.zip.namelist())
            has = lambda t: 'assets/minecraft/textures/block/%s.png' % t in self.names
            wood = name.split('_')[0] if not name.startswith('dark_oak') else 'dark_oak'
            guesses = (ALIAS.get(name, name), name + '_planks', name.replace('_block', ''), name + '_top', name + '_side',
                       name.replace('stripped_', '').replace('_wood', '_log'), name.replace('_carpet', '_wool'),
                       name.replace('_brick', '_bricks'), name.replace('_wall_sign', '_planks'),
                       wood + '_planks' if name.endswith(('_button', '_sign')) else name,
                       'flower_pot' if name.startswith('potted_') else name, 'oak_planks' if 'chest' in name else name,
                       'stone' if name.endswith('_button') else name, 'magma' if name == 'fire' else name, name + '_block')
            for alt in guesses:
                if has(alt):
                    if alt != name:
                        self.cache[name] = super().get(alt)
                    break
        return super().get(name)


_opaque = RR.is_opaque_cube


def is_opaque_cube(entry):
    if entry is None or entry == PLANT:
        return False
    n = entry[0].split(':')[1]
    if any(w in n for w in ('grass', 'fern', 'torch', 'flower', 'sapling', 'button', 'door', 'leaves', 'farmland', 'crop',
                            'wheat', 'carrots', 'potatoes', 'beetroots', 'sign', 'rail', 'pressure_plate', 'vine')):
        return False
    return _opaque(entry)


RR.is_opaque_cube = is_opaque_cube


def solid(entry):
    return entry is not None and entry[0] not in EMPTY


def read(key, level):
    root = nbtlib.load(os.path.join(SRC, *(key + '%d.blueprint' % level).split('/')))
    sx, sy, sz = int(root['size_x']), int(root['size_y']), int(root['size_z'])
    palette = []
    for e in root['palette']:
        props = {str(k): str(v) for k, v in e['Properties'].items()} if 'Properties' in e else {}
        palette.append((str(e['Name']), props))
    idx = []
    for v in root['blocks']:
        v = int(v) & 0xffffffff
        idx.append(v >> 16)
        idx.append(v & 0xffff)
    off = root['optional_data']['structurize']['primary_offset']
    off = (int(off['x']), int(off['y']), int(off['z']))
    cells = {}
    for y in range(sy):
        for z in range(sz):
            for x in range(sx):
                cells[(x, y, z)] = palette[idx[(y * sz + z) * sx + x]]
    tags = []
    for te in root['tile_entities']:
        if 'blueprintDataProvider' in te:
            for t in te['blueprintDataProvider']['posTagMap']:
                if any(str(n['tagName']) == TAG for n in t['tagNameList']):
                    p = t['tagPos']
                    tags.append((int(p['x']) + off[0], int(p['y']) + off[1], int(p['z']) + off[2]))
    return cells, (sx, sy, sz), off, tags


def simulate(cells, size, surface, tags):
    """Le plan pose sur un terrain plat (surface = couche yg), dans le repere du plan."""
    sx, sy, sz = size
    scene = {}
    for x in range(-MARGIN, sx + MARGIN):
        for z in range(-MARGIN, sz + MARGIN):
            for y in range(surface - DEPTH, max(sy, surface + 1)):
                inside = 0 <= x < sx and 0 <= y < sy and 0 <= z < sz
                e = cells[(x, y, z)] if inside else None
                if e is None or e[0] == SUB:
                    if y <= surface:
                        scene[(x, y, z)] = 'terrain'
                elif e[0] == SOLID_SUB:
                    scene[(x, y, z)] = 'terrain'
                elif e[0] not in EMPTY:
                    scene[(x, y, z)] = e
    for (x, y, z) in tags:
        if (x, y + 1, z) not in scene:
            scene[(x, y + 1, z)] = PLANT
    terrain = [p for p, e in scene.items() if e == 'terrain']
    for p in terrain:
        above = scene.get((p[0], p[1] + 1, p[2]))
        covered = above == 'terrain' or (above is not None and above != PLANT and RR.is_opaque_cube(above))
        scene[p] = ('minecraft:dirt', {}) if covered else ('minecraft:grass_block', {})
    return scene


def control(scene, size, surface, tags, top):
    """Defauts vus dans la scene simulee (repere du plan)."""
    sx, sy, sz = size
    bottom = surface - DEPTH
    seen = set(p for p in scene if p[1] == bottom)
    todo = collections.deque(seen)
    while todo:
        x, y, z = todo.popleft()
        for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            q = (x + d[0], y + d[1], z + d[2])
            if q in scene and q not in seen:
                seen.add(q)
                todo.append(q)
    floating = sorted(p for p in scene if p not in seen)
    tagset = set(tags)
    holes, trench = [], []
    for x in range(sx):
        for z in range(sz):
            if (x, surface, z) in scene:
                continue
            if any((x, y, z) in scene for y in range(surface + 1, top)):
                continue  # sous un toit ou un plancher : pas a l'air libre
            holes.append((x, surface, z))
            if any((x + dx, surface, z + dz) in tagset for dx, dz in DIRS.values()):
                trench.append((x, surface, z))
    bad_ground, buried, covered, unsupported = [], [], [], []
    for (x, y, z) in tags:
        if scene.get((x, y, z), (None,))[0] != 'minecraft:farmland':
            bad_ground.append((x, y, z))
        if y != surface:
            buried.append((x, y, z))
        if not solid(scene.get((x, y - 1, z))):
            unsupported.append((x, y, z))
        if scene.get((x, y + 1, z)) != PLANT or any((x, yy, z) in scene for yy in range(y + 2, top)):
            covered.append((x, y, z))
    return {'en_l_air': floating, 'trous': holes, 'tranchee': trench, 'sol_champ': bad_ground, 'champ_hors_surface': buried,
            'champ_sans_appui': unsupported, 'champ_couvert': covered}


def doors(cells, off):
    return sorted((x - off[0], y - off[1], z - off[2]) for (x, y, z), e in cells.items()
                  if e[0].endswith('_door') and e[1].get('half', 'lower') == 'lower')


_jar = []


def jar_cells(key, level):
    """Le plan du jar, en cases relatives a la hutte (entrees nbtlib)."""
    import merge_farms as M
    if not _jar:
        _jar.append(M.jar())
    return M.read_level(_jar[0], M.PACKS + key + '%d.blueprint' % level)[1]


def jar_defects(key, level, size, off, surface, top):
    """Les defauts du plan du jar pose de la meme facon, dans notre repere : ce qui y est deja n'est pas de notre fait."""
    cells = {(x, y, z): (SUB, {}) for x in range(size[0]) for y in range(size[1]) for z in range(size[2])}
    for (x, y, z), e in jar_cells(key, level).items():
        props = {str(k): str(v) for k, v in e['Properties'].items()} if 'Properties' in e else {}
        cells[(x + off[0], y + off[1], z + off[2])] = (str(e['Name']), props)
    return control(simulate(cells, size, surface, []), size, surface, [], top)


def changed(key, level, cells, off):
    """Cases du plan du jar (porte comprise) qui ne sont plus les memes chez nous, hors epouvantails retires et ce qui
    etait pose sur leur tete."""
    import merge_farms as M
    jc = jar_cells(key, level)
    out = []
    for (x, y, z), e in jc.items():
        name = str(e['Name'])
        if name == M.SCARECROW:
            continue
        below = jc.get((x, y - 1, z))
        if below is not None and str(below['Name']) == M.SCARECROW and any(w in name for w in M.PERCHED):
            continue
        props = {str(k): str(v) for k, v in e['Properties'].items()} if 'Properties' in e else {}
        if cells.get((x + off[0], y + off[1], z + off[2])) != (name, props):
            out.append((x + off[0], y + off[1], z + off[2]))
    return out


def rotate_props(props, k):
    if not k:
        return props
    out = dict(props)
    turn = lambda d: CW[(CW.index(d) + k) % 4] if d in CW else d
    if 'facing' in props:
        out['facing'] = turn(props['facing'])
    if 'axis' in props and k % 2 and props['axis'] in ('x', 'z'):
        out['axis'] = 'z' if props['axis'] == 'x' else 'x'
    for d in CW:
        if d in props:
            out[turn(d)] = props[d]
    return out


def rotate_scene(scene, k):
    """Tourne la scene de k quarts de tour dans le sens horaire (vu du dessus)."""
    out = {}
    cache = {}
    for (x, y, z), e in scene.items():
        for _ in range(k):
            x, z = -z, x
        key = (e[0], tuple(sorted(e[1].items())))
        if key not in cache:
            cache[key] = (e[0], rotate_props(e[1], k))
        out[(x, y, z)] = cache[key]
    return out


def draw(scene):
    """Rendu peint par profondeur (meme boucle que render_relais.render_level, sans pelouse ajoutee)."""
    xs = [p[0] for p in scene]
    ys = [p[1] for p in scene]
    zs = [p[2] for p in scene]
    corners = [RR.project(x, y, z) for x in (min(xs), max(xs) + 1) for z in (min(zs), max(zs) + 1) for y in (min(ys), max(ys) + 3)]
    minx, maxx = min(c[0] for c in corners), max(c[0] for c in corners)
    miny, maxy = min(c[1] for c in corners), max(c[1] for c in corners)
    canvas = Image.new('RGBA', (int(maxx - minx) + 40, int(maxy - miny) + 40), (0, 0, 0, 0))
    ox, oy = -minx + 20, -miny + 20
    opaque = {p for p, e in scene.items() if RR.is_opaque_cube(e)}
    order = sorted(scene.keys(), key=lambda p: (round(RR.depth(p[0], p[2]) * 1.4142 + p[1], 3), p[1]))
    cache = {}
    for p in order:
        x, y, z = p
        name, props = scene[p]
        if p in opaque and all(q in opaque for q in ((x, y + 1, z), (x + 1, y, z), (x, y, z - 1))):
            continue  # aucune face visible
        n = name.split(':')[1]
        key = (name, tuple(sorted(props.items())))
        if key not in cache:
            cache[key] = (face_textures(name, props), boxes(name, props))
        textures, bxs = cache[key]
        cull = {}
        if p in opaque:
            cull = {'top': (x, y + 1, z) in opaque, 'east': (x + 1, y, z) in opaque, 'north': (x, y, z - 1) in opaque}
        for box in bxs:
            if n.endswith('_log') or n == 'hay_block':
                axis = props.get('axis', 'y')
                if axis == 'x':
                    RR.draw_box_axis(canvas, x, y, z, box, textures, ox, oy, cull, 'east')
                    continue
                if axis == 'z':
                    RR.draw_box_axis(canvas, x, y, z, box, textures, ox, oy, cull, 'north')
                    continue
            if n == 'water':
                RR.draw_box(canvas, x, y, z, box, (RR.T.solid((50, 110, 215, 255)),) * 3, ox, oy, cull, True)
                continue
            if n in ('lantern', 'chain'):
                RR.draw_box(canvas, x, y, z, box, (RR.T.solid((250, 190, 90, 255) if n == 'lantern' else (60, 62, 70, 255)),) * 3, ox, oy, cull, False)
                continue
            RR.draw_box(canvas, x, y, z, box, textures, ox, oy, cull, n in ('glass_pane', 'water'))
    return RR.finish(canvas)


def font(size):
    try:
        return ImageFont.truetype('C:/Windows/Fonts/segoeuib.ttf', size)
    except OSError:
        return ImageFont.load_default()


def side_by_side(title, views):
    gap = 30
    w = sum(v.width for _, v in views) + gap * (len(views) - 1)
    h = max(v.height for _, v in views) + 50
    img = Image.new('RGB', (w, h), (150, 190, 235))
    x = 0
    d = ImageDraw.Draw(img)
    for caption, v in views:
        img.paste(v, (x, 50))
        d.text((x + 14, 56), caption, fill=(25, 30, 45), font=font(22))
        x += v.width + gap
    d.text((14, 10), title, fill=(25, 30, 45), font=font(26))
    return img


def small(img):
    """Palette de 256 couleurs : 4 a 5 fois plus leger dans git, sans difference visible sur ces rendus."""
    return img.quantize(256, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)


def name_of(key):
    return key.replace('/agriculture/horticulture/', '_').replace('/', '_')


def render(key, level, info, door_ref):
    cells, size, off, tags = read(key, level)
    surface = info['yg'] + off[1]
    top = size[1] + 1
    scene = simulate(cells, size, surface, tags)
    report = control(scene, size, surface, tags, top)
    jar = jar_defects(key, level, size, off, surface, top)
    report['du_jar'] = {k: set(jar[k]) for k in ('en_l_air', 'trous')}
    ds = doors(cells, off)
    if door_ref is not None:
        report['porte_deplacee'] = [] if (set(door_ref) & set(ds)) or not door_ref else ds
    report['batiment_modifie'] = changed(key, level, cells, off)
    if os.environ.get('NODRAW'):
        return None, report, ds, len(tags)
    # cote champ face a la camera (nord), puis cote porte
    back = CW[(CW.index(info['facing']) + 2) % 4]
    k_field = (4 - CW.index(back)) % 4
    k_door = (4 - CW.index(info['facing'])) % 4
    views = [('cote champ', draw(rotate_scene(scene, k_field))), ('cote porte', draw(rotate_scene(scene, k_door)))]
    title = 'Ferme %s - niveau %d (%d cases de champ)' % (key.replace('/agriculture/horticulture/', ' '), level, len(tags))
    img = side_by_side(title, views)
    path = os.path.join(OUT, '%s_niveau%d.png' % (name_of(key), level))
    small(img).save(path, optimize=True)
    return img, report, ds, len(tags)


def summary(report):
    bad = []
    labels = {'en_l_air': 'en l\'air', 'trous': 'trous a l\'air libre', 'tranchee': 'tranchee contre le champ',
              'sol_champ': 'case de champ pas en terre labouree', 'champ_hors_surface': 'champ enterre ou en fosse',
              'champ_sans_appui': 'champ sans appui', 'champ_couvert': 'champ chevauche par le batiment',
              'porte_deplacee': 'porte deplacee', 'batiment_modifie': 'bloc du batiment du jar modifie'}
    for k, label in labels.items():
        v = report.get(k)
        if v and k in ('en_l_air', 'trous'):
            added = [p for p in v if p not in report['du_jar'][k]]
            bad.append('%s %d dont %d absents du plan du jar (ex. %s)' % (label, len(v), len(added), (added or v)[0]))
        elif v:
            bad.append('%s %d (ex. %s)' % (label, len(v), v[0]))
    return '; '.join(bad) if bad else 'OK'


def main():
    args = sys.argv[1:]
    only = [a for a in args if not a.isdigit()]
    levels = [int(a) for a in args if a.isdigit()]
    with open(os.path.join(SRC, 'index.txt'), encoding='utf-8') as f:
        keys = [line.strip() for line in f if line.strip()]
    with open(os.path.join(SRC, 'fields.json'), encoding='utf-8') as f:
        fields = json.load(f)
    if only:
        keys = [k for k in keys if any(o in k for o in only)]
    RR.T = Textures()
    os.makedirs(OUT, exist_ok=True)
    lines = []
    for key in keys:
        todo = levels or ([1, 2, 3, 4, 5] if key in FULL else [1, 5])
        ref = doors(*read(key, 1)[0:3:2]) if 1 not in todo else None
        images = {}
        for lvl in todo:
            img, report, ds, n = render(key, lvl, fields[key], ref)
            if lvl == 1:
                ref = ds
            images[lvl] = img
            line = '%s niveau %d (%d cases) : %s' % (name_of(key), lvl, n, summary(report))
            lines.append(line)
            print(line, flush=True)
        if len(images) == 5 and None not in images.values():
            scale = 0.4
            thumbs = [images[lv].resize((int(images[lv].width * scale), int(images[lv].height * scale)), Image.LANCZOS) for lv in range(1, 6)]
            sheet = Image.new('RGB', (max(i.width for i in thumbs) + 20, sum(i.height for i in thumbs) + 10 * 6), (232, 238, 245))
            y = 10
            for im in thumbs:
                sheet.paste(im, (10, y))
                y += im.height + 10
            small(sheet).save(os.path.join(OUT, '%s_planche.png' % name_of(key)), optimize=True)
    if not only and not levels:
        with open(os.path.join(OUT, 'controle.txt'), 'w', encoding='utf-8') as f:
            f.write('\n'.join(lines) + '\n')


if __name__ == '__main__':
    main()
