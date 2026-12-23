# [claude-build] Donjon Suspendu : la cinematique qui montre le coffre du grappin apres la mort du Rodeur n'affiche plus aucun texte
# (demande de Luca, 2026-12-12 : « laisse juste la cinematique seule »). La camera, le coffre, les sons et les particules restent ;
# les autres cinematiques ne bougent pas. Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_cine_coffre_sans_texte.py "<monde>/datapacks/atelier"
import re
import sys
from pathlib import Path

FONCTIONS = ("suspendu_cine_boss", "suspendu_ss1_boss_coffre")
TEXTE = re.compile(r"\b(title|tellraw|say)\b")


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    retirees = 0
    for nom in FONCTIONS:
        f = dossier / f"{nom}.mcfunction"
        lignes = f.read_text(encoding="utf-8").splitlines(keepends=True)
        gardees = [l for l in lignes if l.lstrip().startswith("#") or not TEXTE.search(l)]
        retirees += len(lignes) - len(gardees)
        f.write_text("".join(gardees), encoding="utf-8")
    print(f"cinematique du coffre du Rodeur : {retirees} texte(s) retire(s)")


if __name__ == "__main__":
    main()
