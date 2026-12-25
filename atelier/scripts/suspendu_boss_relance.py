# [claude-build] Donjon Suspendu : la remise a zero de la salle du boss marche aussi quand personne n'est pres d'elle (playtest a trois joueurs, 2026-12-23).
# Avant, relancer le donjon de loin, boss vivant, cassait la partie suivante : le Gardien de la partie precedente etait encore la (sauve avec la zone), ou
# son corps, que suspendu_ss3_invoque comptait comme un boss ; aucun boss neuf ne venait et la sortie restait fermee. Et apres une victoire, la grille de
# la sortie, hors de portee de la remise a zero, restait ouverte. Maintenant c'est le tick qui range la salle, des que quelqu'un s'en approche :
# - tant que le combat n'a pas commence (#boss a 0), un Gardien qui traine est enleve ; ce n'est jamais une victoire (suspendu_ss3_mort attend #boss a 2) ;
# - le combat ne commence que dans une salle chargee, donc rangee (un Gardien invoque dans une zone absente ne serait pas vu, et il en viendrait plusieurs) ;
# - tant que le boss n'est pas vaincu (#boss a 3), la grille ouverte se referme.
# Va avec le mod donjon 4.47.0, ou /kill enleve le Gardien tout de suite, sans laisser de corps.
# Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_boss_relance.py "<monde>/datapacks/atelier"
import sys
from pathlib import Path

SALLE = "205 -58 -20"                    # la ou suspendu_ss3_invoque fait apparaitre le Gardien, qui n'en bouge pas
GRILLE = "233 4 -29"                     # un coin de la grille de suspendu_ss3_fermer_sortie
GARDIEN = "@e[type=donjon:golem,distance=..150]"        # le compte de suspendu_ss3_invoque : avec une distance, @e voit aussi les pieces du Gardien
ANNONCE = "run function atelier:suspendu_ss3_annonce"
LIBRE = "execute if score #boss suspendu matches 0 "
RANGER = [
    "# [claude-build] salle du boss rangee des qu'on s'en approche, meme si la remise a zero a ete lancee de loin",
    f"{LIBRE}positioned {SALLE} run kill {GARDIEN}",
    f"execute unless score #boss suspendu matches 3 if loaded {GRILLE} if block {GRILLE} minecraft:air run function atelier:suspendu_ss3_fermer_sortie"]


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    lire = lambda nom: (dossier / f"{nom}.mcfunction").read_text(encoding="utf-8")
    assert f"execute positioned {SALLE} unless entity {GARDIEN} run summon" in lire("suspendu_ss3_invoque"), "suspendu_ss3_invoque ne ressemble pas a ce qu'on attend"
    assert f"fill {GRILLE} " in lire("suspendu_ss3_fermer_sortie"), "suspendu_ss3_fermer_sortie ne ressemble pas a ce qu'on attend"
    lignes = [l for l in lire("suspendu_tick").splitlines() if l not in RANGER]
    annonces = [i for i, l in enumerate(lignes) if l.startswith(LIBRE) and l.endswith(ANNONCE)]
    assert len(annonces) == 1, "suspendu_tick ne declenche pas le combat comme on l'attend"
    i = annonces[0]
    if f"if loaded {SALLE} " not in lignes[i]:
        lignes[i] = lignes[i].replace(LIBRE, f"{LIBRE}if loaded {SALLE} ", 1)
    lignes[i:i] = RANGER
    (dossier / "suspendu_tick.mcfunction").write_text("\n".join(lignes) + "\n", encoding="utf-8")
    print("salle du boss : rangee des qu'on s'en approche, meme apres une remise a zero lancee de loin")


if __name__ == "__main__":
    main()
