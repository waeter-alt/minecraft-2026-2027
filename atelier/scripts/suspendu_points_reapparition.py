# [claude-build] Donjon Suspendu : un point de reapparition au debut de chaque salle (demande de Luca, 2026-12-12 : si on meurt dans une salle, on y revient).
# Quand un joueur entre dans une salle, la premiere case ou il pose le pied (au sol, pas dans la lave) devient sa reapparition ; un petit son, pas de texte.
# On ne le refait qu'en changeant de salle : marcher dans la salle ne deplace pas le point. Dans la salle des trois portes, le point reste devant les portes,
# comme a l'arrivee et apres une cloche. Les zones reprennent celles qui declenchent deja chaque salle (meme centre).
# Retouche le datapack d'un monde deja pose ; le relancer ne change rien.
#   python atelier/scripts/suspendu_points_reapparition.py "<monde>/datapacks/atelier"
import json
import sys
from pathlib import Path

SALLES = [
    {"nom": "les trois portes", "zone": "positioned 1 30 -30 if entity @s[distance=..13]", "point": "0 30 -36 180"},
    {"nom": "la petite salle du sous-sol 1", "zone": "positioned 7 2 -3 if entity @s[distance=..9]"},
    {"nom": "la salle musicale", "zone": "positioned 15 13 -35 if entity @s[distance=..14]"},
    {"nom": "la salle du Rodeur", "zone": "positioned -30 -26 -30 if entity @s[distance=..22]"},
    {"nom": "la salle verte", "zone": "positioned -30 30 3 if entity @s[distance=..18]"},
    {"nom": "la salle des leviers (sous-sol 2)", "zone": "positioned 20 -22 -75 if entity @s[dx=150,dy=14,dz=200]"},
    {"nom": "l'entree de la caverne du Gardien", "zone": "positioned 203 -24 -37 if entity @s[dx=4,dy=5,dz=4]"},
]


def main():
    pack = Path(sys.argv[1])
    dossier = pack / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {pack}"
    fichiers = {
        "suspendu_cp_charger": "# [claude-build] Le score de la derniere salle ou chaque joueur a pris son point de reapparition.\n"
                               "scoreboard objectives add suspendu_cp dummy\n",
        "suspendu_cp": "# [claude-build] Chaque tick : les points de reapparition des salles (pas pendant une cinematique : les joueurs y sont en spectateur).\n"
                       "execute as @a[gamemode=!spectator,tag=suspendu_ici] at @s run function atelier:suspendu_cp_joueur\n",
    }
    joueur = ["# [claude-build] Un joueur qui vient d'entrer dans une salle, au sol et hors de la lave, y prend son point de reapparition."]
    for n, salle in enumerate(SALLES, start=1):
        joueur.append(f"execute unless score @s suspendu_cp matches {n} {salle['zone']} if entity @s[nbt={{OnGround:1b}}] "
                      f"unless block ~ ~ ~ minecraft:lava unless block ~ ~-1 ~ minecraft:lava run function atelier:suspendu_cp_{n}")
        fichiers[f"suspendu_cp_{n}"] = "\n".join([
            f"# [claude-build] Point de reapparition : {salle['nom']}.",
            f"scoreboard players set @s suspendu_cp {n}",
            f"spawnpoint @s {salle.get('point', '~ ~ ~ ~')}",
            "playsound minecraft:block.respawn_anchor.set_spawn player @s ~ ~ ~ 0.5 1.2"]) + "\n"
    fichiers["suspendu_cp_joueur"] = "\n".join(joueur) + "\n"
    for nom, texte in fichiers.items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    for tag, fonction in (("tick", "atelier:suspendu_cp"), ("load", "atelier:suspendu_cp_charger")):
        chemin = pack / f"data/minecraft/tags/function/{tag}.json"
        valeurs = json.loads(chemin.read_text(encoding="utf-8"))
        if fonction not in valeurs["values"]:
            valeurs["values"].append(fonction)
            chemin.write_text(json.dumps(valeurs, indent=2) + "\n", encoding="utf-8")
    print(f"points de reapparition : {len(SALLES)} salles")


if __name__ == "__main__":
    main()
