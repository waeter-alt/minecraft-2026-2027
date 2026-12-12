#!/usr/bin/env bash
# Lance un script bpy en arrière-plan : ./blender.sh build_chest.py [-- args]
BL="${BLENDER:-/c/Program Files/Blender Foundation/Blender 5.3/blender.exe}"
HERE="$(cd "$(dirname "$0")" && pwd)"
script="$1"; shift
exec "$BL" -b --factory-startup --python "$HERE/$script" -- "$@"
