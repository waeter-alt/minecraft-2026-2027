"""Pose les consoles des pièges du toit du Piège (retours 2, point 5) dans piege.nbt.

Les pièges `toit_*` et leurs consoles sont écrits à la main dans data/interregne/arene/piege.json ; ce script ne fait
que poser les blocs `interregne:arena_console` correspondants dans la structure, tournés vers l'extérieur du piège (le
joueur se tient derrière la console et regarde le piège). Idempotent : une console déjà là n'est pas reposée.

Il refuse (sans rien écrire) :
  - une console qui n'a pas d'air à sa place et au-dessus, ou pas de sol plein dessous ;
  - une console dans un volume ou un plancher de piège (anciens et nouveaux) ou dans une zone sûre ;
  - une console à moins de 2 blocs d'un atterrissage, d'un socle ou d'une autre console (les 11 existantes comprises) ;
  - un volume ou un plancher de piège du toit qui contient une console.

Usage, depuis mod/ : python tools/piege_toit.py [--verifier]   (--verifier : contrôle seul, n'écrit rien)
"""
import json
import math
import os
import sys

import nbtlib
from nbtlib.tag import Compound, Int, List, String

MOD = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JSON = os.path.join(MOD, 'src/main/resources/data/interregne/arene/piege.json')
NBT = os.path.join(MOD, 'src/main/resources/data/interregne/structure/arene/piege.nbt')
CONSOLE = 'interregne:arena_console'
MIN_GAP = 2.0
# Ce que « sol plein » veut dire ici et dans PiegeRoofTrapsTest : ni barreaux ni grilles, ni dalle ni escalier.
NOT_SOLID = ('air', 'structure_void', 'iron_bars', 'grate', 'slab', 'stairs', 'light', 'chain', 'trapdoor', 'carpet', 'pane')


def box(b):
    lo, hi = b['de'], b['a']
    return tuple(min(lo[i], hi[i]) for i in range(3)), tuple(max(lo[i], hi[i]) for i in range(3))


def inside(p, b):
    lo, hi = b
    return all(lo[i] <= p[i] <= hi[i] for i in range(3))


def solid(name):
    return name is not None and not any(k in name for k in NOT_SOLID)


def facing(console, volume):
    lo, hi = volume
    dx = console[0] - (lo[0] + hi[0]) / 2
    dz = console[2] - (lo[2] + hi[2]) / 2
    if abs(dx) >= abs(dz):
        return 'east' if dx > 0 else 'west'
    return 'south' if dz > 0 else 'north'


def main(check_only):
    with open(JSON, encoding='utf-8') as f:
        arena = json.load(f)
    ox, oy, oz = arena['couches'][0]['origine']
    structure = nbtlib.load(NBT)
    palette = structure['palette']
    names = [str(p['Name']) for p in palette]
    at = {}
    for i, b in enumerate(structure['blocks']):
        p = tuple(int(v) for v in b['pos'])
        at[(p[0] + ox, p[1] + oy, p[2] + oz)] = i

    def name(p):
        i = at.get(p)
        return None if i is None else names[int(structure['blocks'][i]['state'])]

    traps = arena['gimmick']['pieges']
    roof = [t for t in traps if t['id'].startswith('toit_')]
    if not roof:
        sys.exit('aucun piège toit_* dans piege.json')
    zones = [box(t['volume']) for t in traps] + [box(t['plancher']) for t in traps if 'plancher' in t]
    safe = [box(z) for z in arena.get('zonesSures', [])]
    landings = [tuple(z['atterrissage']) for z in arena.get('zonesSures', []) if 'atterrissage' in z]
    landings += [tuple(t['atterrissage']) for t in arena.get('tremplins', [])]
    socles = [tuple(s['pos']) for s in arena.get('socles', [])]
    all_consoles = [tuple(c) for t in traps for c in t['consoles']]

    problems = []
    for t in roof:
        for b in [box(t['volume'])] + ([box(t['plancher'])] if 'plancher' in t else []):
            for c in all_consoles:
                if inside(c, b):
                    problems.append('%s : la console %s est dans son volume ou son plancher' % (t['id'], c))
    todo = []
    for t in roof:
        volume = box(t['volume'])
        for c in map(tuple, t['consoles']):
            where = '%s, console %s' % (t['id'], c)
            mine = name(c)
            if mine != CONSOLE and mine is not None:
                problems.append('%s : la place est prise par %s' % (where, mine))
            if name((c[0], c[1] + 1, c[2])) is not None:
                problems.append("%s : pas d'air au-dessus" % where)
            if not solid(name((c[0], c[1] - 1, c[2]))):
                problems.append('%s : pas de sol plein dessous (%s)' % (where, name((c[0], c[1] - 1, c[2]))))
            for z in zones:
                if inside(c, z):
                    problems.append('%s : dans le volume ou le plancher %s' % (where, z))
            for z in safe:
                if inside(c, z):
                    problems.append('%s : dans la zone sûre %s' % (where, z))
            for kind, points in (('atterrissage', landings), ('socle', socles), ('console', all_consoles)):
                for p in points:
                    if p != c and math.dist(p, c) < MIN_GAP:
                        problems.append('%s : à moins de %s blocs du %s %s' % (where, MIN_GAP, kind, p))
            if mine != CONSOLE:
                todo.append((c, facing(c, volume)))
    if problems:
        for p in problems:
            print('REFUS :', p)
        sys.exit(1)
    if check_only or not todo:
        print('rien à poser' if not todo else '%d console(s) à poser (--verifier : rien écrit)' % len(todo))
        return
    for c, face in todo:
        state = None
        for i, p in enumerate(palette):
            props = p.get('Properties', {})
            if str(p['Name']) == CONSOLE and str(props.get('facing')) == face and str(props.get('pret')) == 'true':
                state = i
        if state is None:
            palette.append(Compound({'Name': String(CONSOLE), 'Properties': Compound({'facing': String(face), 'pret': String('true')})}))
            state = len(palette) - 1
        structure['blocks'].append(Compound({'pos': List[Int]([Int(c[0] - ox), Int(c[1] - oy), Int(c[2] - oz)]), 'state': Int(state)}))
        print('posée :', c, face)
    structure.save()


if __name__ == '__main__':
    main('--verifier' in sys.argv)
