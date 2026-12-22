"""Isometric voxel renders of the Écurie blueprints (NOT in-game screenshots), same renderer and options as
render_mine.py (--rot, --cut, --keep-x, --keep-z, --scale, --focus, --name), plus --src DIR to draw the blueprints of
another folder (the mock-ups, before they go to the resources) and --from Y to leave out what is under height Y.

    python -I -X utf8 mod/tools/render_ecurie.py LEVEL [options]        -> screenshots/ecurie/<name>.png

It proves shapes and placement, not in-game looks nor the orientation of every block: the roof check is
check_blueprints.py, the rest check_ecurie.py.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtlib  # noqa: E402

import render_mine as RM  # noqa: E402

RR = RM.RR
SRC = os.path.join(RM.RES, 'blueprints', 'interregne', 'interregne', 'ecurie')
RR.OUT = os.path.join(RR.ROOT, 'screenshots', 'ecurie')
RR.SPECIAL.update({
    'ecurie': ('hay_block_top', 'stripped_spruce_log', 'spruce_planks'),
    'water_cauldron': ('water_still', 'cauldron_side', 'cauldron_bottom'),
    'blast_furnace': ('blast_furnace_top', 'blast_furnace_front_on', 'blast_furnace_top'),
    'smithing_table': ('smithing_table_top', 'smithing_table_front', 'smithing_table_bottom'),
    'colony_wall_banner': ('red_wool',) * 3,
    'yellow_carpet': ('yellow_wool',) * 3,
    'lightning_rod': ('copper_block',) * 3,
    'iron_bars': ('iron_bars',) * 3,
    'dirt_path': ('dirt_path_top', 'dirt_path_side', 'dirt'),
})

_load = nbtlib.load


def main():
    src = SRC
    if '--src' in sys.argv:
        i = sys.argv.index('--src')
        src = sys.argv[i + 1]
        del sys.argv[i:i + 2]
    RM.nbtlib.load = lambda p, *a, **k: _load(os.path.join(src, os.path.basename(p).replace('mine', 'ecurie')), *a, **k)
    low = None
    if '--from' in sys.argv:   # leave out everything under this hut-relative height (a floor plan of the loft)
        i = sys.argv.index('--from')
        low = int(sys.argv[i + 1])
        del sys.argv[i:i + 2]
        _scene = RM.scene
        RM.scene = lambda level, a: {p: e for p, e in _scene(level, a).items() if p[1] >= low}
    if '--name' not in sys.argv:
        sys.argv += ['--name', 'ecurie%s' % sys.argv[1]]
    _boxes = RM.boxes

    def boxes(name, props):
        n = name.split(':')[1]
        if n == 'colony_wall_banner':
            return [{'north': (2, -16, 14, 14, 16, 16), 'south': (2, -16, 0, 14, 16, 2), 'east': (0, -16, 2, 2, 16, 14),
                     'west': (14, -16, 2, 16, 16, 14)}[props.get('facing', 'north')]]
        if n == 'lightning_rod':
            return [(6, 0, 6, 10, 16, 10)]
        if n == 'iron_bars':
            return [(7, 0, 0, 9, 16, 16), (0, 0, 7, 16, 16, 9)]
        return _boxes(name, props)
    RR.boxes = boxes
    RR.FULL_OPAQUE_SKIP = RR.FULL_OPAQUE_SKIP + ('banner', 'lightning_rod', 'iron_bars', 'ecurie')
    RM.main()


if __name__ == '__main__':
    main()
