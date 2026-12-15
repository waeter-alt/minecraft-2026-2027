"""Régénère tous les livrables du lot A (modèles, plaques de fond, UI) puis les vérifie.

    python build_all.py [--fast]        (Blender 5.3 : variable BLENDER ou chemin par défaut)

--fast : plaques de fond à 48 échantillons (aperçu) au lieu de 160.
"""
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
BLENDER = os.environ.get('BLENDER', r'C:/Program Files/Blender Foundation/Blender 5.3/blender.exe')
STEPS = [('build_chest.py', []), ('build_table.py', []), ('render_backgrounds.py', []),
         ('build_props.py', ['all']), ('paint_ui.py', [])]


def run(script, args):
    cmd = [BLENDER, '-b', '--factory-startup', '--python', os.path.join(HERE, script), '--'] + args
    print('>>', script, *args, flush=True)
    r = subprocess.run(cmd, capture_output=True, text=True, encoding='utf-8', errors='replace')
    for line in r.stdout.splitlines():
        if line.startswith(('OK', '[stats', '[warn', '[preview')) or ' -> ' in line or 'Error' in line:
            print('  ', line)
    if r.returncode != 0:
        print(r.stdout[-2000:], r.stderr[-2000:])
        raise SystemExit(f'échec : {script}')


def main():
    fast = '--fast' in sys.argv
    for script, args in STEPS:
        if script == 'render_backgrounds.py' and fast:
            args = ['--fast']
        run(script, args)
    sys.exit(subprocess.call([sys.executable, os.path.join(HERE, 'check_assets.py')]))


if __name__ == '__main__':
    main()
