"""Ajoute un champ aux fermes MineColonies et retire leurs epouvantails (chantier fermes-champ, conception §4).

Chez nous il n'y a plus de champ a epouvantail : chaque ferme a son propre champ, dans son plan, qui grandit avec elle.
Ce script ecrit, pour chaque ferme du jar (les variantes `(alt|al)?farmer` des styles du catalogue ; les styles de
StylePacks.EXCLUDED gardent la ferme du jar), ses cinq
niveaux avec :
- un champ colle au bord de la boite d'origine, a l'arriere de la hutte par defaut (jamais a l'avant : la porte ne
  bouge pas), centre sur elle et large de 1,75 fois (la boite moins 2, entre 5 et 15) : il deborde de la boite sur
  les cotes quand il le faut. Profond de 6, 8, 10, 12 et 14 rangees aux niveaux 1 a 5, avec une bordure de buches
  autour du champ du niveau. Duncan voulait des champs 3 a 4 fois plus grands (2026-12-07) : 1,75 x 2 = 3,5 fois les
  cases de la premiere version (3 a 7 rangees, large de la boite moins 2), un champ lisible plutot qu'une longue bande.
  Le long du batiment, la boite agrandie laisse le terrain tel quel (blocksubstitution) : rien n'y est creuse. La place des rangees des niveaux suivants est reservee (la boite est
  la meme aux cinq niveaux) mais laissee au terrain (blocksolidsubstitution sous de l'air) : un champ plus petit et
  entier, pas un grand champ a moitie vide ;
- chaque case de terre labouree etiquetee `interregne_champ` dans le posTagMap de la hutte : le code (FarmFields) y
  plante la culture choisie, Structurize tourne les etiquettes avec la hutte ;
- plus aucun `minecolonies:blockhutfield` (les deux moities, et l'entite-bloc) ;
- une etiquette `groundlevel` a y=yg (voir ground_tag) : l'outil de construction pose le champ au ras du sol.

Le sol `yg` du champ est pris sur le bord de la boite d'origine cote champ ; table GROUND pour le forcer. Les couches
des cases ajoutees : air au-dessus (cave_air sous le niveau de la hutte, que check_blueprints accepte comme creusement
voulu), terre labouree / buche / blocksolidsubstitution a yg (place des niveaux suivants comprise), blocksolidsubstitution sous le champ et
blocksubstitution ailleurs en dessous. Si yg-1 sort de la boite, elle descend d'une couche (primary_offset.y + 1).

Rien n'est ecrit si un garde-fou echoue (conception B2.8), dont : aucun probleme check_blueprints nouveau par rapport
au plan du jar, dans le repere de la hutte.

Sortie : mod/src/main/resources/interregne_fermes/<chemin dans le pack><prefixe>farmer<N>.blueprint, index.txt (une
variante par ligne, sans le niveau) et fields.json (par variante : yg et sa source, le cote, la boite d'origine relative
a la hutte, et les cases du champ par niveau, relatives a la hutte ; lu par les tests et les rendus).

Usage (depuis la racine du repo ; pip install nbtlib) :
    python -I -X utf8 mod/tools/merge_farms.py                  # les 18 variantes
    python -I -X utf8 mod/tools/merge_farms.py nordic caledonia # seulement ces styles (index et fields.json gardent les autres)
Puis : python -I -X utf8 mod/tools/check_blueprints.py --baseline
On peut le relancer : le resultat ne change plus.
"""
import collections
import io
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nbtlib.tag import Compound, Int, List, Short, String  # noqa: E402

import check_blueprints  # noqa: E402
from merge_barracks import AIRS, FACINGS, PACKS, ROOT, SUBSTITUTION, decode, encode, jar, load, offset, shifted  # noqa: E402

OUT = os.path.join(ROOT, 'mod', 'src', 'main', 'resources', 'interregne_fermes')
HUT = 'minecolonies:blockhutfarmer'
SCARECROW = 'minecolonies:blockhutfield'
SOLID_SUB = 'structurize:blocksolidsubstitution'
TAG = 'interregne_champ'
DIRS = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}
ROWS = {1: 6, 2: 8, 3: 10, 4: 12, 5: 14}   # rangees de culture par niveau ; le niveau 5 donne la place du champ
FILE = re.compile(r'(%s[^/]+/agriculture/horticulture/(?:[^/]+/)?)((?:alt|al)?)farmer1\.blueprint$' % re.escape(PACKS))
# Cote du champ par variante (cle : chemin sans le niveau), apres la vue de dessus : 'back' (defaut), 'left', 'right'
# (gauche et droite vues depuis la hutte, en regardant vers sa porte)
SIDE = {}
# Dossiers des styles que StylePacks.EXCLUDED retire du catalogue (Cavern, Stalactite Caves, Jungle Treehouse, Dark Oak
# Treehouse, Warped Netherlands, Space Wars) : on ne les pose jamais, donc on ne reecrit pas leurs fermes (decision de
# Duncan).
EXCLUDED = {'cavern', 'truedwarven', 'jungle', 'darkoak', 'warped', 'spacewars'}
# Sol du champ force par variante (y relatif a la hutte), quand le bord ne dit pas la verite.
# medieval*/altfarmer : le bord n'est que de la substitution, la hutte retombe sur y=-1, mais la cour du jar (chemins,
# plein sous l'air de y=-1) est a y=-2 : a -1, le champ dominait une cour en fosse.
GROUND = {'medieval%s/agriculture/horticulture/altfarmer' % w: -2 for w in ('oak', 'birch', 'spruce', 'darkoak')}
PLANT_WORDS = ('grass', 'fern', 'flower', 'bush', 'sapling', 'torch', 'tulip', 'poppy', 'dandelion', 'orchid',
               'allium', 'bluet', 'daisy', 'lily', 'rose', 'peony', 'lilac', 'vine', 'carpet', 'button', 'snow', 'leaves')


PERCHED = ('lantern', 'torch', 'candle', 'flower_pot')


def entry(name, **props):
    return Compound({'Name': String(name), 'Properties': Compound({k: String(v) for k, v in props.items()})}) if props \
        else Compound({'Name': String(name)})


AIR, CAVE_AIR = entry('minecraft:air'), entry('minecraft:cave_air')
SUB, SOLID = entry(SUBSTITUTION), entry(SOLID_SUB)
FARMLAND = entry('minecraft:farmland', moisture='7')


def layer_air(y):
    # Sous le niveau de la hutte, de l'air ordinaire serait un trou oublie pour check_blueprints : cave_air y est voulu
    return CAVE_AIR if y < 0 else AIR


def ground_like(e):
    """Un bloc sur lequel on marche : ni air, ni substitution simple, ni plante."""
    name = str(e['Name'])
    if name in AIRS or name == SUBSTITUTION:
        return False
    short = name.split(':')[-1]
    return short == 'grass_block' or not any(w in short for w in PLANT_WORDS)


def read_level(z, path):
    """Le niveau en cases relatives a la hutte : root, {pos: entree de palette}, {pos: entite-bloc}, entites, facing."""
    root = load(z, path)
    flat, (sx, sy, sz) = decode(root)
    pal = root['palette']
    ox, oy, oz = offset(root)
    hut = pal[flat[(oy * sz + oz) * sx + ox]]
    if str(hut['Name']) != HUT:
        sys.exit('%s : la hutte de fermier n\'est pas a l\'ancre (%s)' % (path, hut['Name']))
    cells = {}
    for i, p in enumerate(flat):
        cells[(i % sx - ox, i // (sx * sz) - oy, (i // sx) % sz - oz)] = pal[p]
    tiles = {(int(t['x']) - ox, int(t['y']) - oy, int(t['z']) - oz): t for t in root['tile_entities']}
    entities = [shifted(e, -ox, -oy, -oz) for e in root['entities']]
    return root, cells, tiles, entities, str(hut['Properties']['facing']), (sx, sy, sz), (ox, oy, oz)


def remove_scarecrows(cells, tiles):
    """Les deux moities de chaque epouvantail. La moitie basse devient le bloc qui l'entoure le plus souvent dans sa
    couche s'il porte quelque chose (sol, substitution), sinon l'air de sa couche ; la haute, l'air de sa couche, et ce
    qui etait pose dessus (lanterne, torche) part avec elle."""
    found = [p for p, e in cells.items() if str(e['Name']) == SCARECROW]
    done = []
    for p in found:
        e = cells[p]
        x, y, z_ = p
        if str(e.get('Properties', {}).get('half', 'lower')) == 'upper':
            cells[p] = layer_air(y)
            # truedwarven pose une lanterne ou une torche sur la tete de l'epouvantail : sans lui, elle flotterait
            top = (x, y + 1, z_)
            if top in cells and any(w in str(cells[top]['Name']) for w in PERCHED)                     and str(cells[top].get('Properties', {}).get('hanging', 'false')) != 'true':
                cells[top] = layer_air(y + 1)
                tiles.pop(top, None)
        else:
            around = [cells[n] for n in ((x + 1, y, z_), (x - 1, y, z_), (x, y, z_ + 1), (x, y, z_ - 1))
                      if n in cells and str(cells[n]['Name']) != SCARECROW]
            common = collections.Counter(str(a) for a in around).most_common(1)
            pick = next((a for a in around if common and str(a) == common[0][0]), None)
            if pick is None or str(pick['Name']) in AIRS or not (ground_like(pick) or str(pick['Name']) == SUBSTITUTION):
                pick = layer_air(y)
            cells[p] = pick
        tiles.pop(p, None)
        done.append(p)
    return done


def most_common_log(cells):
    logs = collections.Counter(str(e['Name']) for e in cells.values()
                               if str(e['Name']).startswith('minecraft:') and str(e['Name']).endswith('_log'))
    return logs.most_common(1)[0][0] if logs else 'minecraft:oak_log'


def find_ground(cells, lo, hi, edge):
    """yg et sa source : la plus haute couche sous la hutte dont au moins la moitie du bord porte quelque chose (bloc,
    blocksolidsubstitution, ou blocksubstitution : MineColonies y garde le terrain) et dont la couche du dessus est en
    majorite de l'air, que le plan degage. Les medieval*/farmer ont ainsi leur sol a y=-2 (substitution sous de l'air)."""
    for y in range(-1, lo[1] - 1, -1):
        row = [cells[(x, y, z_)] for x, z_ in edge]
        above = [cells.get((x, y + 1, z_), AIR) for x, z_ in edge]
        if 2 * sum(ground_like(e) or str(e['Name']) == SUBSTITUTION for e in row) >= len(row)                 and 2 * sum(str(e['Name']) in AIRS for e in above) > len(above):
            return y, 'bord'
    return None, None


def real_ground(cells, y, edge):
    """La moitie du bord porte-t-elle a y un vrai bloc ou de la blocksolidsubstitution (sans compter blocksubstitution) ?"""
    row = [cells[(x, y, z_)] for x, z_ in edge]
    return 2 * sum(ground_like(e) for e in row) >= len(row)


def plan_field(lo, hi, facing, side):
    """Geometrie du champ : direction vers l'exterieur, fonction (rangee t depuis le bord, coordonnee laterale) -> (x, z),
    et les bornes laterales du champ."""
    fx, fz = DIRS[facing]
    d = {'back': (-fx, -fz), 'left': (fz, -fx), 'right': (-fz, fx)}[side]
    along_x = d[0] != 0
    edge = (hi[0] if d[0] > 0 else lo[0]) if along_x else (hi[2] if d[1] > 0 else lo[2])
    a, b = (lo[2], hi[2]) if along_x else (lo[0], hi[0])
    width = int(1.75 * max(5, min(15, b - a + 1 - 2)) + 0.5)
    start = a + (b - a + 1 - width) // 2

    def at(t, lat):
        return (edge + d[0] * t, lat) if along_x else (lat, edge + d[1] * t)

    edge_cells = [at(0, lat) for lat in range(a, b + 1)]
    return at, start, width, along_x, edge_cells


def convert(z, folder, prefix):
    key = folder[len(PACKS):] + prefix + 'farmer'
    levels = {n: read_level(z, folder + prefix + 'farmer%d.blueprint' % n) for n in range(1, 6)}
    shapes = {(lv[4], lv[5], lv[6]) for lv in levels.values()}
    if len(shapes) > 1:
        sys.exit('%s : les 5 niveaux n\'ont pas la meme taille, le meme decalage ou le meme facing : %s' % (key, shapes))
    facing, size, off = next(iter(shapes))
    lo = tuple(-off[i] for i in range(3))
    hi = tuple(size[i] - 1 - off[i] for i in range(3))
    side = SIDE.get(key, 'back')
    at, start, width, along_x, edge = plan_field(lo, hi, facing, side)

    scarecrows = {n: remove_scarecrows(levels[n][1], levels[n][2]) for n in levels}
    cells1 = levels[1][1]
    if key in GROUND:
        yg, source = GROUND[key], 'table'
    else:
        yg, source = find_ground(cells1, lo, hi, edge)
        if yg is None:
            tag = None
            provider = levels[1][2].get((0, 0, 0), {}).get('blueprintDataProvider', {})
            for t in provider.get('posTagMap', []):
                if any(str(n['tagName']) == 'groundlevel' for n in t['tagNameList']):
                    tag = (int(t['tagPos']['x']), int(t['tagPos']['y']), int(t['tagPos']['z']))
            if tag is not None and all(lo[i] <= tag[i] <= hi[i] for i in range(3)) and tag[1] <= -1:
                yg, source = tag[1], 'etiquette groundlevel'
            else:
                yg, source = -1, 'hutte'
        lowest = min(y for (_, y, _), e in cells1.items() if str(e['Name']) not in AIRS
                     and str(e['Name']) not in (SUBSTITUTION, SOLID_SUB))
        if source == 'bord' and lowest < yg and not real_ground(cells1, yg, edge):
            # Le bord n'a de sol a yg que par de la blocksubstitution alors que le batiment descend plus bas : le champ
            # flotterait (cas jungle avant sa ligne GROUND). Une ligne GROUND tranche.
            sys.exit('%s : sol du bord a y=%d porte par de la substitution seule, batiment jusqu\'a y=%d : '
                     'ajouter la variante a GROUND' % (key, yg, lowest))
    yg = min(yg, -1)
    log = most_common_log(cells1)

    # Colonnes ajoutees : champ (avec sa rangee), bordure de chaque niveau (autour de ses rangees) ; columns = l'emprise
    # du niveau 5, la meme a tous les niveaux
    far = {n: ROWS[n] + 2 for n in ROWS}
    field, border = {}, {n: set() for n in ROWS}
    for t in range(1, far[5] + 1):
        for lat in range(start - 1, start + width + 1):
            col = at(t, lat)
            if t not in (1, far[5]) and lat not in (start - 1, start + width):
                field[col] = t - 1
            for n in ROWS:
                if t <= far[n] and (t in (1, far[n]) or lat in (start - 1, start + width)):
                    border[n].add(col)
    border_all = set().union(*border.values())
    columns = set(field) | border_all
    if any(lo[0] <= x <= hi[0] and lo[2] <= z_ <= hi[2] for x, z_ in columns):
        sys.exit('%s : le champ chevauche la boite d\'origine' % key)
    nlo = (min(lo[0], min(c[0] for c in columns)), min(lo[1], yg - 1), min(lo[2], min(c[1] for c in columns)))
    nhi = (max(hi[0], max(c[0] for c in columns)), hi[1], max(hi[2], max(c[1] for c in columns)))
    lat_axis = 'z' if along_x else 'x'
    out_axis = 'x' if along_x else 'z'

    def log_at(col, n):
        lat = col[1] if along_x else col[0]
        return entry(log, axis=out_axis if lat in (start - 1, start + width) and col not in
                     {at(1, lat), at(far[n], lat)} else lat_axis)

    def inside(x, y, z_):
        return lo[0] <= x <= hi[0] and lo[1] <= y <= hi[1] and lo[2] <= z_ <= hi[2]

    results = {}
    tagged = {}
    for n, (root, cells, tiles, entities, _, _, _) in levels.items():
        rows = ROWS[n]
        new = {}
        here = []
        for x in range(nlo[0], nhi[0] + 1):
            for z_ in range(nlo[2], nhi[2] + 1):
                col = (x, z_)
                for y in range(nlo[1], nhi[1] + 1):
                    if inside(x, y, z_):
                        new[(x, y, z_)] = cells[(x, y, z_)]
                        continue
                    if lo[0] <= x <= hi[0] and lo[2] <= z_ <= hi[2]:
                        new[(x, y, z_)] = SUB   # couche ajoutee sous le batiment : le terrain reste
                        continue
                    special = col in columns
                    if not special:
                        e = SUB   # le long du batiment, hors du champ : le terrain reste
                    elif y > yg:
                        e = layer_air(y)
                    elif y == yg:
                        if col in border[n]:
                            e = log_at(col, n)
                        elif col in field and field[col] <= rows:
                            e = FARMLAND
                            here.append((x, y, z_))
                        else:
                            e = SOLID
                    elif y == yg - 1:
                        e = SOLID if special else SUB
                    else:
                        e = SUB
                    new[(x, y, z_)] = e
        tagged[n] = sorted(here)
        hut_te = tiles[(0, 0, 0)]
        provider = hut_te.get('blueprintDataProvider')
        if provider is None:
            provider = hut_te['blueprintDataProvider'] = Compound({
                'corner1': Compound({k: Int(0) for k in 'xyz'}), 'corner2': Compound({k: Int(0) for k in 'xyz'}),
                'schematicName': String(prefix + 'farmer%d' % n), 'posTagMap': List[Compound]([])})
        kept = [t for t in provider.get('posTagMap', []) if not any(str(m['tagName']) == TAG for m in t['tagNameList'])]
        ground_tag(key, n, kept, yg)
        provider['posTagMap'] = List[Compound](kept + [Compound({
            'tagPos': Compound({'x': Int(x), 'y': Int(y), 'z': Int(z_)}),
            'tagNameList': List[Compound]([Compound({'tagName': String(TAG)})])}) for x, y, z_ in here])
        results[n] = assemble(root, new, tiles, entities, nlo, nhi)

    guards(key, levels, results, tagged, yg, columns, lo, hi, nlo, z, folder, prefix)
    info = {'yg': yg, 'source': source, 'side': side, 'facing': facing, 'log': log,
            'box': {'lo': list(lo), 'hi': list(hi)}, 'grown': {'lo': list(nlo), 'hi': list(nhi)},
            'scarecrows': sum(len(v) for v in scarecrows.values()),
            'levels': {str(n): [list(p) for p in tagged[n]] for n in tagged}}
    print('%-50s yg=%-3d (%s) cote %-5s champ %2dx%d..%d  boite %s -> %s%s' % (
        key, yg, source, side, width, ROWS[1], ROWS[5], size,
        tuple(nhi[i] - nlo[i] + 1 for i in range(3)),
        ', %d moitie(s) d\'epouvantail retiree(s)' % info['scarecrows'] if info['scarecrows'] else ''))
    return key, results, info


def ground_tag(key, n, tags, yg):
    """Le plan dit ou est son sol : etiquette `groundlevel` a y=yg, que l'outil de construction (BuildMode, comme
    Structurize) pose sur le bloc vise. Sans elle, c'est la couche y=-1 qui s'y pose : les fermes dont le sol est plus
    bas (medieval*, darkoak, jungle) auraient leur champ en fosse. Une etiquette du jar est gardee, a condition qu'elle
    soit deja a yg (acacia, caledonia, lostcity, original, pagoda)."""
    ys = {int(t['tagPos']['y']) for t in tags if any(str(m['tagName']) == 'groundlevel' for m in t['tagNameList'])}
    if ys:
        if ys != {yg}:
            sys.exit('%s niveau %d : etiquette groundlevel a y=%s, sol du champ a y=%d' % (key, n, sorted(ys), yg))
        return
    for t in tags:
        if (int(t['tagPos']['x']), int(t['tagPos']['y']), int(t['tagPos']['z'])) == (0, yg, 0):
            t['tagNameList'].append(Compound({'tagName': String('groundlevel')}))
            return
    tags.append(Compound({'tagPos': Compound({'x': Int(0), 'y': Int(yg), 'z': Int(0)}),
                          'tagNameList': List[Compound]([Compound({'tagName': String('groundlevel')})])}))


def assemble(root, cells, tiles, entities, lo, hi):
    """Le plan d'un niveau, dans la boite lo..hi relative a la hutte (sur le modele de merge_barracks.write)."""
    # root reste le nbtlib.File lu dans le jar : un Compound ne s'ecrirait pas avec son en-tete
    root['optional_data'] = Compound({'structurize': Compound({'primary_offset': Compound(
        {name: Int(-lo[axis]) for axis, name in enumerate('xyz')})})})
    sx, sy, sz = (hi[i] - lo[i] + 1 for i in range(3))
    palette, index = [], {}
    flat = [0] * (sx * sy * sz)
    for (x, y, z_), e in cells.items():
        k = str(e)
        if k not in index:
            index[k] = len(palette)
            palette.append(e)
        flat[((y - lo[1]) * sz + (z_ - lo[2])) * sx + (x - lo[0])] = index[k]
    root['palette'] = List[Compound](palette)
    root['blocks'] = encode(flat)
    root['size_x'], root['size_y'], root['size_z'] = Short(sx), Short(sy), Short(sz)
    out_tiles = []
    for (x, y, z_), t in sorted(tiles.items(), key=lambda item: (item[0][1], item[0][2], item[0][0])):
        t = Compound(t)
        t['x'], t['y'], t['z'] = Short(x - lo[0]), Short(y - lo[1]), Short(z_ - lo[2])
        if (x, y, z_) == (0, 0, 0) and 'blueprintDataProvider' in t:
            for axis, name in enumerate('xyz'):
                t['blueprintDataProvider']['corner1'][name] = Int(lo[axis])
                t['blueprintDataProvider']['corner2'][name] = Int(hi[axis])
        out_tiles.append(t)
    root['tile_entities'] = List[Compound](out_tiles)
    root['entities'] = List[Compound]([shifted(e, -lo[0], -lo[1], -lo[2]) for e in entities])
    return root


def guards(key, levels, results, tagged, yg, columns, lo, hi, nlo, z, folder, prefix):
    problems = []
    for n, root in results.items():
        g = check_blueprints.decode(root)
        hut = check_blueprints.hut_pos(root)

        def at(p):
            return g.get((p[0] + hut[0], p[1] + hut[1], p[2] + hut[2]), ('', {}))[0]

        if any(name == SCARECROW for name, _ in g.values()):
            problems.append('niveau %d : il reste un epouvantail' % n)
        for p in tagged[n]:
            if at(p) != 'minecraft:farmland' or at((p[0], p[1] + 1, p[2])) not in ('minecraft:air', 'minecraft:cave_air') \
                    or at((p[0], p[1] - 1, p[2])) != SOLID_SUB:
                problems.append('niveau %d : case %s mal posee (%s sur %s, sous %s)' % (
                    n, p, at(p), at((p[0], p[1] - 1, p[2])), at((p[0], p[1] + 1, p[2]))))
                break
        holes = [(x, yg, z_) for x, z_ in sorted(columns) if at((x, yg, z_)) in AIRS]
        if holes:
            problems.append('niveau %d : air a yg dans la zone ajoutee, ex. %s' % (n, holes[:3]))
        stock = load(z, folder + prefix + 'farmer%d.blueprint' % n)
        new_p = check_blueprints.problems_relative(root)
        old_p = check_blueprints.problems_relative(stock)
        for kind, where in sorted(new_p - old_p, key=str)[:5]:
            problems.append('niveau %d : probleme check_blueprints nouveau : %s %s' % (n, kind, where))
    counts = [len(tagged[n]) for n in sorted(tagged)]
    if any(b <= a for a, b in zip(counts, counts[1:])):
        problems.append('le nombre de cases du champ ne croit pas strictement : %s' % counts)
    if check_blueprints.same_entrance(results) and not check_blueprints.same_entrance(
            {n: load(z, folder + prefix + 'farmer%d.blueprint' % n) for n in results}):
        problems.append('la porte n\'est plus au meme endroit sur les 5 niveaux')
    if problems:
        for p in problems:
            print('PROBLEME', key, p)
        sys.exit('%s : %d probleme(s), rien n\'est ecrit' % (key, len(problems)))


def variants(z):
    found = set()
    for name in z.namelist():
        m = FILE.match(name)
        if m:
            found.add((m.group(1), m.group(2)))
    return sorted(found)


def main():
    only = set(sys.argv[1:])
    z = jar()
    index_path = os.path.join(OUT, 'index.txt')
    fields_path = os.path.join(OUT, 'fields.json')
    done, fields = set(), {}
    if only and os.path.exists(index_path):
        with open(index_path, encoding='utf8') as f:
            done = {line.strip() for line in f if line.strip() and line.split('/')[0] not in only}
        with open(fields_path, encoding='utf8') as f:
            fields = {k: v for k, v in json.load(f).items() if k in done}
    written = []
    for folder, prefix in variants(z):
        style = folder[len(PACKS):].split('/')[0]
        if style in EXCLUDED or (only and style not in only):
            continue
        key, results, info = convert(z, folder, prefix)
        written.append((key, results))
        fields[key] = info
        done.add(key)
    # Tout est verifie : on ecrit
    import gzip
    for key, results in written:
        for n, root in results.items():
            path = os.path.join(OUT, key + '%d.blueprint' % n)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            buf = io.BytesIO()
            root.write(buf)
            with open(path, 'wb') as f:
                # mtime=0 : relancer le script donne exactement le meme fichier
                f.write(gzip.compress(buf.getvalue(), mtime=0))
    with open(index_path, 'w', encoding='utf8', newline='\n') as f:
        f.write(''.join(line + '\n' for line in sorted(done)))
    with open(fields_path, 'w', encoding='utf8', newline='\n') as f:
        json.dump({k: fields[k] for k in sorted(fields)}, f, separators=(',', ':'))
        f.write('\n')
    print('%d variante(s), %d plan(s) ecrit(s) dans %s' % (len(written), 5 * len(written), os.path.relpath(OUT, ROOT)))


if __name__ == '__main__':
    main()
