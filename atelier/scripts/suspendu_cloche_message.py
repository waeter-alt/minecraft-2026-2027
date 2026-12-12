# [claude-build] Donjon Suspendu : quand on regarde une cloche de racine de pres, un message dit ce qu'elle fait (demande de Luca, 2026-12-12).
# Pour les joueurs a moins de PRES blocs d'une cloche, le regard avance par pas de PAS bloc (5 blocs au plus) ; s'il tombe sur une cloche,
# le message s'affiche au-dessus de la barre d'objets. Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_cloche_message.py "<monde>/datapacks/atelier"
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from suspendu_monstres_musique import brancher_tag  # noqa: E402
from suspendu_retours import CLOCHES  # noqa: E402

MESSAGE = "Sonnez la cloche pour revenir devant les portes"
PRES = 8
PAS = 0.25
PAS_MAX = 20


def fonctions():
    return {
        "suspendu_cloche_regard": [
            "# [claude-build] Chaque tick : les joueurs pres d'une cloche de racine regardent-ils la cloche ?",
            *[f"execute positioned {x} {y} {z} as @a[distance=..{PRES},gamemode=!spectator] at @s run function atelier:suspendu_cloche_regard_joueur"
              for x, y, z, *_ in CLOCHES.values()]],
        "suspendu_cloche_regard_joueur": [
            "# [claude-build] Le regard d'un joueur part de ses yeux. Execute en tant que ce joueur.",
            "scoreboard players set #pas suspendu 0",
            "execute anchored eyes positioned ^ ^ ^ run function atelier:suspendu_cloche_vise"],
        "suspendu_cloche_vise": [
            "# [claude-build] Un pas du regard : sur une cloche, le message ; sinon un pas plus loin (rend 1 si une cloche est vue).",
            "execute if block ~ ~ ~ donjon:cloche_racine run title @s actionbar " + '{"text":"' + MESSAGE + '","color":"gold"}',
            "execute if block ~ ~ ~ donjon:cloche_racine run return 1",
            "scoreboard players add #pas suspendu 1",
            f"execute if score #pas suspendu matches ..{PAS_MAX} positioned ^ ^ ^{PAS} run return run function atelier:suspendu_cloche_vise",
            "return 0"],
    }


def main():
    pack = Path(sys.argv[1])
    dossier = pack / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {pack}"
    for nom, lignes in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text("\n".join(lignes) + "\n", encoding="utf-8")
    brancher_tag(pack, "tick", "atelier:suspendu_cloche_regard")
    print("message des cloches de racine ajoute")


if __name__ == "__main__":
    main()
