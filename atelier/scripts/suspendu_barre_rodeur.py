# [claude-build] Donjon Suspendu : barre de vie du Rodeur des Racines, le mini-boss du sous-sol 1 (demande de Luca, 2026-12-12).
# Une barre rouge en haut de l'ecran, pour les joueurs de la grande salle, tant que le Rodeur est en vie ; son maximum suit la vie reglee dans
# la config du mod (rodeurVie). Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_barre_rodeur.py "<monde>/datapacks/atelier"
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from suspendu_monstres_musique import brancher_tag, remplacer_bloc  # noqa: E402

BARRE = "atelier:suspendu_rodeur"
RODEUR = "@e[type=donjon:rodeur,tag=suspendu_ss1m,limit=1]"
SALLE = "-30 -26 -30"                    # la grande salle du sous-sol 1, ou il sort de la mousse
PORTEE = 40
MARQUE = "# [claude-build] barre du rodeur"
FIN = "# [claude-build] fin barre du rodeur"


def fonctions():
    return {
        "suspendu_rodeur_barre": [
            "# [claude-build] Chaque tick : la barre de vie du Rodeur des Racines apparait avec lui, suit sa vie, disparait avec lui.",
            f"execute unless score #rbarre suspendu matches 1 if entity {RODEUR} run function atelier:suspendu_rodeur_barre_debut",
            f"execute if score #rbarre suspendu matches 1 store result bossbar {BARRE} value run data get entity {RODEUR} Health",
            f"execute if score #rbarre suspendu matches 1 positioned {SALLE} run bossbar set {BARRE} players @a[distance=..{PORTEE}]",
            f"execute if score #rbarre suspendu matches 1 unless entity {RODEUR} run function atelier:suspendu_rodeur_barre_fin"],
        "suspendu_rodeur_barre_debut": [
            "# [claude-build] Le Rodeur est la : sa barre de vie (maximum = sa vie de depart, reglee dans la config du mod).",
            f"bossbar remove {BARRE}",
            f"bossbar add {BARRE} " + '{"text":"Rôdeur des Racines","color":"red"}',
            f"bossbar set {BARRE} color red",
            f"bossbar set {BARRE} style notched_10",
            f"execute store result bossbar {BARRE} max run attribute {RODEUR} minecraft:generic.max_health get",
            "scoreboard players set #rbarre suspendu 1"],
        "suspendu_rodeur_barre_fin": [
            "# [claude-build] Le Rodeur est vaincu (ou le donjon remis a zero) : plus de barre.",
            f"bossbar remove {BARRE}",
            "scoreboard players set #rbarre suspendu 0"],
    }


def main():
    pack = Path(sys.argv[1])
    dossier = pack / "data/atelier/function"
    reset = dossier / "suspendu_reset.mcfunction"
    assert reset.exists(), f"pas de datapack du Donjon Suspendu dans {pack}"
    for nom, lignes in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text("\n".join(lignes) + "\n", encoding="utf-8")
    remplacer_bloc(reset, MARQUE, FIN, ["function atelier:suspendu_rodeur_barre_fin"])
    brancher_tag(pack, "tick", "atelier:suspendu_rodeur_barre")
    print("barre de vie du Rodeur des Racines ajoutee")


if __name__ == "__main__":
    main()
