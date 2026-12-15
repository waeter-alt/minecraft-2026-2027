# [claude-build] Donjon Suspendu : les portes a cle (1 bleue, 2 jaune, 3 rouge) s'ouvrent sans cinematique (demande de Luca, 2026-12-12 :
# on est juste devant, on la voit se lever). La porte du sous-sol (m1, qui s'ouvre de loin quand une salle est videe) et les leviers gardent
# la leur. Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_portes_sans_cine.py "<monde>/datapacks/atelier"
import sys
from pathlib import Path

PORTES = ((1, "bleue"), (2, "jaune"), (3, "rouge"))


def ouvrir(n, couleur):
    return (f"# [claude-build] Ouvre la porte {n} ({couleur}) avec sa cle : elle se leve tout de suite, sous les yeux du joueur (pas de cinematique).\n"
            f"clear @s donjon:cle_{couleur} 1\n"
            f"scoreboard players set #p{n} suspendu 1\n"
            f"function atelier:suspendu_p{n}_lever\n")


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    for n, couleur in PORTES:
        (dossier / f"suspendu_ouvrir_p{n}.mcfunction").write_text(ouvrir(n, couleur), encoding="utf-8")
    print("portes 1 a 3 : ouverture sans cinematique")


if __name__ == "__main__":
    main()
