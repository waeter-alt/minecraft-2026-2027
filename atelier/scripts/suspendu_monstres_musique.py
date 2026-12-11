# [claude-build] Donjon Suspendu : plus de monstres et melodie au hasard (demande de Luca, 2026-12-11).
#  - Monstres : chaque sentinelle de racines et chaque archer d'ecorce du donjon apparait en double, au meme endroit (25 -> 50).
#    Le Rodeur des Racines et le Gardien restent seuls.
#  - Enigme musicale : l'ordre des 5 blocs de la melodie est tire au hasard a chaque remise a zero (suspendu_reset), et au premier
#    chargement d'un monde qui n'a pas encore de tirage. Avant, c'etait toujours 2, 4, 1, 5, 3.
# A lancer APRES suspendu_retours.py (qui change les zombies en sentinelles). Le relancer ne double rien de plus.
#   python atelier/scripts/suspendu_monstres_musique.py "<monde>/datapacks/atelier"
import json
import re
import sys
from pathlib import Path

MARQUE = "# [claude-build] renforts"
MARQUE_RESET = "# [claude-build] melodie au hasard"
FIN_RESET = "# [claude-build] fin melodie au hasard"
SUMMON = re.compile(r"^summon donjon:(sentinelle_racines|archer_ecorce) ")
TITRES = (("Vainquez les 3 sentinelles", "Vainquez les 6 sentinelles"),)

# bloc musical n : (z, son, hauteur, couleur de sa lampe) ; tous en x 3, bloc en y 14, lampe en y 16
BLOCS = {1: (-37, "bell", 0.7071, "red"),
         2: (-35, "chime", 0.8409, "blue"),
         3: (-33, "bit", 0.9439, "lime"),
         4: (-31, "iron_xylophone", 1.0595, "yellow"),
         5: (-29, "xylophone", 1.2599, "purple")}
TEMPS = (20, 45, 70, 95, 120)          # la k-ieme note s'allume a ce tick et s'eteint 15 ticks apres
FIN = 155


def doubler(dossier):
    """Ajoute, en fin de fichier, une 2e copie de chaque summon de sentinelle ou d'archer. Renvoie le nombre de fichiers changes."""
    changes = 0
    for f in sorted(dossier.glob("suspendu_*.mcfunction")):
        avant = f.read_text(encoding="utf-8")
        base = avant[:avant.index(MARQUE)].rstrip("\n") + "\n" if MARQUE in avant else avant
        for ancien, nouveau in TITRES:
            base = base.replace(ancien, nouveau)
        copies = [l for l in base.splitlines() if SUMMON.match(l)]
        texte = base + "\n".join([MARQUE] + copies) + "\n" if copies else base
        if texte != avant:
            f.write_text(texte, encoding="utf-8")
            changes += 1
    return changes


def fonctions():
    f = {}
    melange = ["# [claude-build] Tire au hasard l'ordre des 5 blocs de la melodie (#m1 a #m5 : quel bloc joue la 1re, 2e... note).",
               *[f"scoreboard players set #m{i} suspendu {i}" for i in range(1, 6)]]
    for i in range(5, 1, -1):                                                            # melange de Fisher-Yates
        melange.append(f"execute store result score #r suspendu run random value 1..{i}")
        melange += [f"execute if score #r suspendu matches {j} run scoreboard players operation #m{i} suspendu >< #m{j} suspendu"
                    for j in range(1, i)]
    f["suspendu_mus_melange"] = melange
    f["suspendu_mus_charger"] = ["# [claude-build] Au chargement : un monde qui n'a pas encore de melodie tiree en recoit une.",
                                 "scoreboard objectives add suspendu dummy",
                                 "execute unless score #m5 suspendu matches 1.. run function atelier:suspendu_mus_melange"]
    for n, (z, son, hauteur, couleur) in BLOCS.items():
        f[f"suspendu_mus_allume{n}"] = [f"# [claude-build] La lampe du bloc musical {n} s'allume, avec sa note.",
                                        f"setblock 3 16 {z} minecraft:sea_lantern",
                                        f"execute positioned 3 14 {z} run playsound minecraft:block.note_block.{son} master @a[distance=..30] ~ ~ ~ 2 {hauteur}"]
        f[f"suspendu_mus_eteint{n}"] = [f"# [claude-build] La lampe du bloc musical {n} s'eteint.",
                                        f"setblock 3 16 {z} minecraft:{couleur}_concrete"]
        f[f"suspendu_mus_joue{n}"] = [f"# [claude-build] Le bloc musical {n} est frappe : on le compare a la note attendue.",
                                      f"scoreboard players set #mf suspendu {n}",
                                      "function atelier:suspendu_mus_juge"]
    cadre = ["# [claude-build] Chaque tick pendant la melodie : la k-ieme lampe tiree (#mk) s'allume tous les 25 ticks avec sa note, et s'eteint 15 ticks "
             "plus tard ; la melodie finie, le joueur peut jouer.",
             "scoreboard players add #mt suspendu 1"]
    for k, t in enumerate(TEMPS, start=1):
        cadre += [f"execute if score #mt suspendu matches {t} if score #m{k} suspendu matches {n} run function atelier:suspendu_mus_allume{n}" for n in BLOCS]
        cadre += [f"execute if score #mt suspendu matches {t + 15} if score #m{k} suspendu matches {n} run function atelier:suspendu_mus_eteint{n}" for n in BLOCS]
    f["suspendu_mus_cadre"] = cadre + [f"execute if score #mt suspendu matches {FIN} run scoreboard players set #mt suspendu 0"]
    f["suspendu_mus_juge"] = ["# [claude-build] #mf = bloc frappe, #mc = bloc attendu (celui de la note numero #mq+1). Bon avant faux : bon avance #mq, "
                              "mais faux relit #mf et #mc, qui n'ont pas change.",
                              *[f"execute if score #mq suspendu matches {k} run scoreboard players operation #mc suspendu = #m{k + 1} suspendu" for k in range(5)],
                              "execute if score #mf suspendu = #mc suspendu run function atelier:suspendu_mus_bon",
                              "execute unless score #mf suspendu = #mc suspendu run function atelier:suspendu_mus_faux"]
    return {nom: "\n".join(lignes) + "\n" for nom, lignes in f.items()}


def remplacer_bloc(chemin, debut, fin, lignes):
    """Remplace (ou ajoute en fin de fichier) le bloc de lignes entre `debut` et `fin`, sans toucher aux blocs des autres scripts.
    Un ancien bloc sans ligne de fin (versions d'avant) court jusqu'au bout du fichier : il etait alors le dernier."""
    texte = chemin.read_text(encoding="utf-8")
    if debut in texte:
        i = texte.index(debut)
        j = texte.index(fin, i) + len(fin) if fin in texte[i:] else len(texte)
        texte = texte[:i] + texte[j:].lstrip("\n")
    chemin.write_text(texte.rstrip("\n") + "\n" + "\n".join([debut, *lignes, fin]) + "\n", encoding="utf-8")


def brancher_reset(chemin):
    remplacer_bloc(chemin, MARQUE_RESET, FIN_RESET, ["function atelier:suspendu_mus_melange"])


def brancher_tag(pack, tag_nom, fonction):
    chemin = pack / f"data/minecraft/tags/function/{tag_nom}.json"
    tag = json.loads(chemin.read_text(encoding="utf-8"))
    if fonction not in tag["values"]:
        tag["values"].append(fonction)
        chemin.write_text(json.dumps(tag, indent=2) + "\n", encoding="utf-8")


def main():
    pack = Path(sys.argv[1])
    dossier = pack / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {pack}"
    print(f"monstres doubles : {doubler(dossier)} fichiers")
    for nom, texte in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    brancher_reset(dossier / "suspendu_reset.mcfunction")
    brancher_tag(pack, "load", "atelier:suspendu_mus_charger")
    print("melodie : tiree au hasard a chaque remise a zero")


if __name__ == "__main__":
    main()
