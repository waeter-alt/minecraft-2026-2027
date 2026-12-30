# -*- coding: utf-8 -*-
"""
donjons_datapack.py - met les donjons de Luca dans le mod, chacun dans sa dimension (interregne:donjon_1, donjon_2).

Luca construit chaque donjon dans un monde à lui (atelier/scripts/donjon_*.py, qui applique aussi ses retouches) : un
datapack « atelier » qui pose le donjon dans l'Overworld de ce monde, à des coordonnées fixes. Sur le serveur, il n'y a
qu'un monde, celui de la cité : chaque donjon va dans sa propre dimension, aux mêmes coordonnées.

Ce script ne touche à aucun fichier de Luca. Il recopie atelier/ dans un dossier temporaire, y lance ses générateurs, puis
recopie le datapack obtenu dans mod/src/main/resources/data/atelier/ en le transformant :
  - chaque commande passe par « execute in interregne:donjon_N run … » : elle agit dans la dimension du donjon, même
    lancée par un « schedule » (qui part toujours de l'Overworld) ;
  - chaque sélecteur @a @e @p @r @n reçoit « distance=0.. » quand il n'a ni distance ni x/y/z/dx/dy/dz : il ne voit
    plus que la dimension du donjon (un @a nu verrait aussi les joueurs de la cité) ;
  - les réglages qui valent pour tout le serveur disparaissent (gamerule doMobSpawning, spawnRadius…) : la dimension
    du donjon n'a déjà aucune apparition naturelle (biome interregne:donjon) ;
  - les tags minecraft:load et minecraft:tick deviennent interregne:donjon_N_charger et donjon_N_tick : c'est le mod qui
    les lance (DonjonInstances), seulement dans le monde de la cité, au lieu de les lancer dans tous les mondes ;
  - la pose de Luca avance par « schedule », une étape tous les 2 ticks : le serveur se figeait dans la première minute
    d'un monde neuf, sous les yeux des joueurs. Ses étapes deviennent des listes que le mod joue d'une traite avant
    l'entrée du premier joueur : interregne:donjon_N_chunks (le chargement), interregne:donjon_N_terrain (les « fill » du
    terrain, sans effet dans une dimension vierge, donc joués seulement pour reprendre une pose coupée) et
    interregne:donjon_N_pose (les gabarits). Seules la remise à zéro et la fin passent encore par « schedule » (voir
    enchainer_pose) ;
  - la fonction de pose de Luca qui ne pose qu'une fois (charger_<donjon>) n'est pas reprise : le mod pose le donjon, et la
    fin de la pose laisse dans le monde la version posée (score #donjon_N interregne_donjons, voir version_posee). Une pose
    coupée par un arrêt du serveur n'en laisse pas, un donjon changé depuis en a une autre : dans les deux cas,
    DonjonInstances le repose au démarrage suivant.

Relancer après chaque PR de Luca sur ces donjons :
  python mod/tools/donjons_datapack.py
"""
import gzip
import json
import re
import shutil
import subprocess
import sys
import tempfile
import zlib
from pathlib import Path

RACINE = Path(__file__).resolve().parents[2]
SORTIE = RACINE / "mod/src/main/resources/data"

# Chaque donjon : son générateur, son préfixe de fonctions.
DONJONS = [
    {"id": "donjon_1", "nom": "Donjon Suspendu", "prefixe": "suspendu", "generateur": "donjon_suspendu.py"},
    {"id": "donjon_2", "nom": "Donjon de la Station", "prefixe": "station", "generateur": "donjon_station.py"},
]

SELECTEUR = re.compile(r"@[aeprn](?![a-zA-Z0-9_])")
CLES_MONDE = {"distance", "x", "y", "z", "dx", "dy", "dz"}


def _fin_crochets(texte, debut):
    """Index juste après le ']' qui ferme le '[' en texte[debut] (crochets, accolades et guillemets imbriqués compris)."""
    profondeur, guillemet, i = 0, None, debut
    while i < len(texte):
        c = texte[i]
        if guillemet:
            if c == "\\":
                i += 1
            elif c == guillemet:
                guillemet = None
        elif c in "\"'":
            guillemet = c
        elif c in "[{":
            profondeur += 1
        elif c in "]}":
            profondeur -= 1
            if profondeur == 0:
                return i + 1
        i += 1
    raise ValueError(f"sélecteur non fermé : {texte[debut:debut + 80]}")


def _cles(arguments):
    """Les clés de premier niveau des arguments d'un sélecteur (sans les crochets)."""
    cles, profondeur, guillemet, courant = set(), 0, None, ""
    for i, c in enumerate(arguments):
        if guillemet:
            if c == guillemet and arguments[i - 1] != "\\":
                guillemet = None
            continue
        if c in "\"'":
            guillemet = c
        elif c in "[{":
            profondeur += 1
        elif c in "]}":
            profondeur -= 1
        elif profondeur == 0 and c == "=":
            cles.add(courant.strip())
            courant = ""
            continue
        elif profondeur == 0 and c == ",":
            courant = ""
            continue
        if profondeur == 0 and c not in "[{]}":
            courant += c
    return cles


def borner_selecteurs(ligne):
    """Ajoute distance=0.. à chaque sélecteur qui verrait les autres dimensions."""
    sortie, i = [], 0
    while True:
        m = SELECTEUR.search(ligne, i)
        if not m:
            sortie.append(ligne[i:])
            return "".join(sortie)
        sortie.append(ligne[i:m.end()])
        j = m.end()
        if j < len(ligne) and ligne[j] == "[":
            fin = _fin_crochets(ligne, j)
            arguments = ligne[j + 1:fin - 1]
            if _cles(arguments) & CLES_MONDE:
                sortie.append(ligne[j:fin])
            else:
                sortie.append("[distance=0.." + ("," + arguments if arguments.strip() else "") + "]")
            i = fin
        else:
            sortie.append("[distance=0..]")
            i = j


def renommer_objectifs(ligne, suffixe):
    """cine → cine_<suffixe> (et cine_mode) partout où c'est un objectif : sinon le tick d'un donjon ferait avancer la
    cinématique de l'autre quand les deux sont occupés. Le tag « cine » des joueurs reste tel quel (borné à la dimension)."""
    for obj in OBJECTIFS_PROPRES:
        nouveau = f"{obj}_{suffixe}"
        o = re.escape(obj) + r"(?![\w])"
        for motif in (r"(scoreboard objectives (?:add|remove|modify|setdisplay \S+) )" + o,
                      r"(scoreboard players (?:set|add|remove|reset|get|enable|operation|display \S+) \S+ )" + o,
                      r"(\bscore \S+ )" + o,
                      r"((?:<|<=|=|>=|>|%=|\+=|-=|\*=|/=|><) \S+ )" + o,
                      r"(\"objective\"\s*:\s*\")" + o):
            ligne = re.sub(motif, lambda m: m.group(1) + nouveau, ligne)
        ligne = re.sub(r"(scores=\{[^}]*?)(?<![\w])" + o + r"(?==)", lambda m: m.group(1) + nouveau, ligne)
    return ligne


# Objectifs que les deux donjons partagent par leur nom ; « butin » reste partagé : le mod donjon le lit sous ce nom.
OBJECTIFS_PROPRES = ["cine", "cine_mode"]


def transformer_fonction(texte, dimension):
    lignes = []
    for brute in texte.splitlines():
        ligne = brute.strip()
        if not ligne or ligne.startswith("#"):
            lignes.append(brute)
            continue
        if re.match(r"^\$?(gamerule|difficulty|setworldspawn|defaultgamemode|worldborder|weather|time set)\b", ligne):
            lignes.append("# [interregne] « " + ligne + " » retiré : ce réglage vaut pour tout le serveur, la cité comprise")
            continue
        macro = ligne.startswith("$")
        corps = renommer_objectifs(borner_selecteurs(ligne[1:] if macro else ligne), "d" + dimension.rsplit("_", 1)[-1])
        lignes.append(("$" if macro else "") + f"execute in {dimension} run " + corps)
    return "\n".join(lignes) + "\n"


def version_posee(pack, prefixe):
    """Un nombre qui change avec ce que la pose met dans le monde : les gabarits (décompressés : gzip change leurs octets à
    chaque écriture) et les fonctions qui les posent. Au moins 2 : toute pose d'avant les versions laissait 1."""
    contenus = [gzip.decompress(f.read_bytes()) for f in sorted((pack / "data/atelier/structure").glob(f"{prefixe}_*.nbt"))]
    contenus += [f.read_text(encoding="utf-8").encode("utf-8") for f in sorted((pack / "data/atelier/function").glob(f"{prefixe}_*pose*.mcfunction"))]
    somme = 0
    for contenu in contenus:
        somme = zlib.crc32(contenu, somme)
    return max(2, somme & 0x7FFFFFFF)


def enchainer_pose(fonctions, prefixe, charger):
    """Les étapes de la pose dans l'ordre, sans les « schedule » qui les reliaient ; renvoie ({nom: texte}, [noms]).

    La dernière étape gardait, après son gabarit, le ménage des objets au sol et la remise à zéro : ils ont besoin du monde
    qui tourne (entités chargées, eau des gabarits réveillée peu à peu par le mod), ils partent donc dans
    <prefixe>_pose_fin, 6 s après le démarrage."""
    textes, ordre, nom = {}, [], f"{prefixe}_pose"
    suite = re.compile(rf"schedule function atelier:({prefixe}_pose\w*) \d+t")
    while True:
        lignes = (fonctions / f"{nom}.mcfunction").read_text(encoding="utf-8").splitlines()
        suivantes = [m.group(1) for m in map(suite.fullmatch, lignes) if m]
        assert len(suivantes) == 1, f"{nom} : une seule suite attendue, trouvé {suivantes}"
        ordre.append(nom)
        menage = next((i for i, l in enumerate(lignes) if l == "kill @e[type=item]"), None)
        if menage is not None:
            fin = f"{prefixe}_pose_fin"
            textes[nom] = "\n".join(lignes[:menage] + [f"schedule function atelier:{fin} 120t"]) + "\n"
            # Les entités d'une ancienne version partent ici : au démarrage, elles ne sont pas encore chargées. Aucun gabarit n'en a
            textes[fin] = "\n".join(["# [interregne] Fin de la pose : ménage et remise à zéro, une fois le monde lancé.",
                                     "kill @e[type=!player,type=!item]", *lignes[menage:]]) + "\n"
            # Un monde coupé pendant la pose garde dans level.dat l'étape programmée d'alors (c'est le cas du monde publié
            # Couronne_vacante) : jouée après coup, elle recouvrirait le donjon de pierre
            annuler = [f"schedule clear atelier:{n}" for n in sorted(f.stem for f in fonctions.glob(f"{prefixe}_pose*.mcfunction")) + [fin]]
            # Par-dessus une ancienne version, on repart comme dans un monde neuf : la salle verte du Suspendu, que son tick
            # pose une fois pour toutes, ne reviendrait pas après le terrain
            oublier = [f"scoreboard players reset * {prefixe}"] + [f"function {f}" for f in charger]
            textes[ordre[0]] += "\n".join(annuler + oublier) + "\n"
            return textes, ordre
        textes[nom] = "\n".join(l for l in lignes if not suite.fullmatch(l)) + "\n"
        nom = suivantes[0]


def generer(tmp, donjon):
    """Lance le générateur de Luca dans la copie temporaire ; renvoie le dossier du datapack obtenu."""
    scripts = tmp / "atelier/scripts"
    monde = "Gen " + donjon["nom"]
    subprocess.run([sys.executable, str(scripts / donjon["generateur"]), "--monde", monde], check=True, cwd=tmp)
    saves = tmp / "mod/run/client/saves"
    dossier = next(d for d in saves.iterdir() if (d / "level.dat").exists() and d.name.startswith("Gen ") and donjon["nom"] in d.name)
    return dossier / "datapacks/atelier"


def installer(pack, donjon):
    """Recopie le datapack transformé ; renvoie les fonctions de chargement et de tick."""
    dimension = "interregne:" + donjon["id"]
    prefixe = donjon["prefixe"]
    marque = "#" + donjon["id"]
    tags = {e: json.loads((pack / f"data/minecraft/tags/function/{e}.json").read_text(encoding="utf-8"))["values"] for e in ("load", "tick")}
    pose_une_fois = f"atelier:charger_{prefixe}"
    charger = [f for f in tags["load"] if f != pose_une_fois]
    fonctions = pack / "data/atelier/function"
    # La dernière étape de la pose est celle qui décharge le gabarit (forceload remove)
    fin_pose = [f.stem for f in fonctions.glob(f"{prefixe}_pose*.mcfunction") if "forceload remove" in f.read_text(encoding="utf-8")]
    assert len(fin_pose) == 1, f"{donjon['nom']} : fin de la pose introuvable ({fin_pose})"
    textes_pose, etapes = enchainer_pose(fonctions, prefixe, charger)
    for nom, texte in textes_pose.items():
        (fonctions / f"{nom}.mcfunction").write_text(texte, encoding="utf-8", newline="\n")
    version = version_posee(pack, prefixe)
    for nom, lignes in ((fin_pose[0], [f"scoreboard players set {marque} interregne_donjons {version}"]),
                        (f"{prefixe}_charger", ["# [interregne] La version que le mod apporte",
                                                "scoreboard objectives add interregne_donjons dummy",
                                                f"scoreboard players set {marque}_version interregne_donjons {version}"])):
        with (fonctions / f"{nom}.mcfunction").open("a", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lignes) + "\n")
    for source in pack.rglob("*"):
        if source.is_dir():
            continue
        relatif = source.relative_to(pack)
        if relatif.parts[0] != "data" or relatif.parts[1] == "minecraft":
            continue
        if relatif.as_posix() == f"data/atelier/function/charger_{prefixe}.mcfunction":
            continue
        cible = SORTIE / Path(*relatif.parts[1:])
        cible.parent.mkdir(parents=True, exist_ok=True)
        if source.suffix == ".mcfunction":
            cible.write_text(transformer_fonction(source.read_text(encoding="utf-8"), dimension), encoding="utf-8", newline="\n")
        else:
            shutil.copyfile(source, cible)
    etiquettes = SORTIE / "interregne/tags/function"
    etiquettes.mkdir(parents=True, exist_ok=True)
    for nom, valeurs in ((f"{donjon['id']}_charger", charger), (f"{donjon['id']}_tick", tags["tick"])):
        (etiquettes / f"{nom}.json").write_text(json.dumps({"values": valeurs}, indent=2) + "\n", encoding="utf-8", newline="\n")
    terrain = [e for e in etapes[1:] if " fill " in f" {textes_pose[e]}".replace("\n", " ")]
    gabarits = [e for e in etapes[1:] if e not in terrain]
    assert all("place template" not in textes_pose[e] for e in terrain) and etapes[1:] == terrain + gabarits, f"{donjon['nom']} : terrain et gabarits mêlés"
    for nom, valeurs in (("chunks", etapes[:1]), ("terrain", terrain), ("pose", gabarits)):
        (etiquettes / f"{donjon['id']}_{nom}.json").write_text(
            json.dumps({"values": [f"atelier:{e}" for e in valeurs]}, indent=2) + "\n", encoding="utf-8", newline="\n")
    (etiquettes / f"{donjon['id']}_reset.json").write_text(json.dumps({"values": [f"atelier:{prefixe}_reset"]}, indent=2) + "\n", encoding="utf-8", newline="\n")


def main():
    for vieux in (SORTIE / "atelier", SORTIE / "donjon"):
        if vieux.exists():
            shutil.rmtree(vieux)
    with tempfile.TemporaryDirectory(prefix="donjons-") as t:
        tmp = Path(t)
        for dossier in ("scripts", "modeles", "exports", "docs"):
            shutil.copytree(RACINE / "atelier" / dossier, tmp / "atelier" / dossier)
        (tmp / "atelier/donjon").mkdir(parents=True)
        for f in (RACINE / "atelier/donjon").glob("*.json"):
            shutil.copyfile(f, tmp / "atelier/donjon" / f.name)
        (tmp / "mod/run/client/saves").mkdir(parents=True)
        for donjon in DONJONS:
            pack = generer(tmp, donjon)
            installer(pack, donjon)
            print(f"{donjon['nom']} -> interregne:{donjon['id']}", flush=True)


if __name__ == "__main__":
    main()
