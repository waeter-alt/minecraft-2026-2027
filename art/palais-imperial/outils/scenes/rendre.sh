#!/usr/bin/env bash
# rendre.sh <travaux.json> : Blender derrière le verrou machine
ONESHOT_TIMEOUT=1500 bash ~/.claude/skills/oneshot/heavy.sh palais-maquettes -- "/c/Program Files/Blender Foundation/Blender 5.3/blender.exe" -b --python art/palais-imperial/outils/scene_blender.py -- "$1" 2>&1 | grep -E "SCENE|Error|error|Traceback|line |heavy|verrou|attend" | tail -40
