# [claude-build] Donjon Suspendu : le coffre du grappin donne un grappin a chaque joueur, une fois par partie (demande de Luca, 2026-12-23 : « un coffre unique
# a chacun, comme pour les coffres de butin »). Avant, le premier vidait le coffre et les autres ne pouvaient plus avancer.
# Le coffre porte la marque par_joueur du mod donjon 4.47.0 (voir Trouvaille.java) ; sa valeur est le compteur de parties du donjon, celui du butin
# (suspendu_butin.py, a passer avant), que la remise a zero avance. Les coffres des cles ne changent pas : une cle pour le groupe.
# Le contenu reste maintenant dans le coffre : si la remise a zero, lancee de loin, n'a pas pu l'enlever, le tick l'enleve des que la zone est chargee
# (sinon il donnerait le grappin sans avoir vaincu le Rodeur). suspendu_ss1_boss_fin met #s4 a 2 avant de poser le coffre.
# Dans un monde deja joue, un coffre pose avant cette retouche, encore plein, recoit la marque du tick.
# Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_coffre_par_joueur.py "<monde>/datapacks/atelier"
import sys
from pathlib import Path

COFFRE = "-19 -5 14"
CONTENU = '{Items:[{Slot:13b,id:"donjon:grappin",count:1}]}'
MARQUE = '{NeoForgeData:{par_joueur:"suspendu"},' + CONTENU[1:]
TOUR = "scoreboard players add suspendu butin 1"
RODEUR = "run function atelier:suspendu_ss1_boss_fin"
RANGER = [
    "# [claude-build] pas de coffre du grappin tant que le Rodeur n'est pas vaincu, meme si la remise a zero a ete lancee de loin",
    f"execute unless score #s4 suspendu matches 2 if loaded {COFFRE} if block {COFFRE} donjon:coffre_racines run setblock {COFFRE} minecraft:air",
    f"execute if score #s4 suspendu matches 2 if loaded {COFFRE} if block {COFFRE} donjon:coffre_racines if data block {COFFRE} Items[{{id:\"donjon:grappin\"}}] "
    f"unless data block {COFFRE} NeoForgeData.par_joueur run data merge block {COFFRE} {{NeoForgeData:{{par_joueur:\"suspendu\"}}}}"]


def main():
    dossier = Path(sys.argv[1]) / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {sys.argv[1]}"
    lire = lambda nom: (dossier / f"{nom}.mcfunction").read_text(encoding="utf-8")
    assert TOUR in lire("suspendu_reset"), "la remise a zero ne compte pas les parties : passer suspendu_butin.py d'abord"
    coffre = lire("suspendu_ss1_boss_coffre")
    assert MARQUE in coffre or coffre.count(CONTENU) == 1, "suspendu_ss1_boss_coffre ne ressemble pas a ce qu'on attend"
    lignes = [l for l in lire("suspendu_tick").splitlines() if l not in RANGER]
    fins = [i for i, l in enumerate(lignes) if l.endswith(RODEUR)]
    assert len(fins) == 1, "suspendu_tick ne termine pas le combat du Rodeur comme on l'attend"
    lignes[fins[0] + 1:fins[0] + 1] = RANGER
    (dossier / "suspendu_ss1_boss_coffre.mcfunction").write_text(coffre.replace(CONTENU, MARQUE), encoding="utf-8")
    (dossier / "suspendu_tick.mcfunction").write_text("\n".join(lignes) + "\n", encoding="utf-8")
    print("coffre du grappin : un grappin par joueur et par partie")


if __name__ == "__main__":
    main()
