# [claude-build] Donjon Suspendu : quitter le jeu en plein combat puis revenir ne fait plus gagner la salle (demande de Luca, 2026-12-24).
# Un combat est gagne quand ses monstres sont introuvables. Au retour dans le monde, les blocs sont la quelques ticks avant les monstres : la salle se croyait
# gagnee, et son coffre ou sa porte arrivait avec les monstres encore vivants. Maintenant la fin du combat attend que toute la salle soit chargee : dans le jeu,
# « if loaded » n'est vrai que si les monstres du chunk sont charges aussi. Il faut un point par chunk ou un monstre peut etre.
# Reste un cas rare, qui ne bloque rien : un monstre entraine loin de sa salle avant de quitter (l'entree est ouverte sur la plaine).
# Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_combats_retour.py "<monde>/datapacks/atelier"
import re
import sys
from pathlib import Path

# fin du combat : sa fonction, le debut de sa ligne, puis la zone a attendre (hauteur, chunks en x, chunks en z)
COMBATS = {
    "suspendu_s1_fin": ("suspendu_tick", "execute if score #s1 suspendu matches 1 ", 30, range(-2, 3), range(-4, 2)),           # l'entree, son couloir, et un chunk autour
    "suspendu_ss1_petite_fin": ("suspendu_tick", "execute if score #s2 suspendu matches 1 ", 2, range(0, 3), range(-3, 1)),      # la petite salle et son escalier
    "suspendu_ss1_boss_fin": ("suspendu_tick", "execute if score #s4 suspendu matches 1 ", -26, range(-4, 1), range(-4, 2)),     # la grande salle du Rodeur
    "suspendu_sv_suivante": ("suspendu_sv_tick", "execute if score #sv suspendu matches 1 if score #vpret suspendu matches 1 ", 30, range(-3, 0), range(-2, 2))}


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    fonctions = {nom: (dossier / f"{nom}.mcfunction").read_text(encoding="utf-8").splitlines() for nom in ("suspendu_tick", "suspendu_sv_tick")}
    for fin, (nom, debut, y, xs, zs) in COMBATS.items():
        lignes = fonctions[nom]
        trouvees = [i for i, l in enumerate(lignes) if l.startswith(debut) and l.endswith(f"run function atelier:{fin}")]
        assert len(trouvees) == 1, f"{nom} ne termine pas le combat ({fin}) comme on l'attend"
        suite = re.sub(r"^(if loaded \S+ \S+ \S+ )+", "", lignes[trouvees[0]][len(debut):])
        assert suite.startswith("unless entity @e["), f"{nom} ne cherche pas les monstres ({fin}) comme on l'attend"
        lignes[trouvees[0]] = debut + "".join(f"if loaded {16 * x} {y} {16 * z} " for x in xs for z in zs) + suite
    for nom, lignes in fonctions.items():
        (dossier / f"{nom}.mcfunction").write_text("\n".join(lignes) + "\n", encoding="utf-8")
    print("combats : une salle n'est gagnee que si elle est toute chargee, ses monstres compris")


if __name__ == "__main__":
    main()
