#!/usr/bin/env bash
# guerre_simple.sh avec un ou deux clients cachés (runPilote1 = Duncan, runPilote2 = Luca) : bash tools/guerre_simple/clients.sh 1|2
# Fichier à part pour que heavy.sh, qui lit le script lancé, prenne aussi le verrou « client » ici et pas en mode réduit.
case "${1:-}" in 1) M=un_client ;; 2) M=deux_clients ;; *) echo "usage : clients.sh 1|2" >&2; exit 2 ;; esac
CLIENTS="$1" exec bash "$(dirname "$0")/../guerre_simple.sh" "$M"
