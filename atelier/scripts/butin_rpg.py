# [claude-build] Le butin des coffres vides des trois donjons (demande de Luca, 2026-12-18) : un objet des mods Wizard RPG Series, tire au
# hasard dans une des quatre raretes a nous (commun 60 %, rare 25 %, epique 12 %, legendaire 3 % : ButinLogique). Ce script lit les jars de
# ces mods (dans le client de test : mod/run/client/mods), classe chaque objet, et ecrit :
#  - les tags d'objet donjon:butin/<rarete> (entrees "required": false : sans ces mods, le tag est vide au lieu de casser le chargement) ;
#  - atelier/docs/butin-rpg.md, la liste classee a montrer a Luca, avec les objets ecartes et pourquoi.
#   python atelier/scripts/butin_rpg.py [dossier des mods]
import json
import re
import sys
import zipfile
from pathlib import Path

RACINE = Path(__file__).resolve().parents[2]
MODS = Path(sys.argv[1]) if len(sys.argv) > 1 else RACINE.parents[1] / "minecraft-2026-2027/mod/run/client/mods"
if not MODS.exists():
    MODS = RACINE / "mod/run/client/mods"
TAGS = RACINE / "atelier/donjon/arene/src/main/resources/data/donjon/tags/item/butin"
DOC = RACINE / "atelier/docs/butin-rpg.md"
JARS = ("wizards-", "elemental_wizards_rpg-", "archers-", "paladins-", "rogues-", "arsenal-", "armory-", "jewelry-", "runes-")
RARETES = ("commun", "rare", "epique", "legendaire")
NOMS = {"commun": "Commun (vert, 60 %)", "rare": "Rare (bleu, 25 %)", "epique": "Épique (violet, 12 %)", "legendaire": "Légendaire (jaune, 3 %)"}

# Ecartes : ce ne sont pas des objets qu'on est content de trouver au fond d'un donjon, ou ils cassent l'interet du tirage.
ECARTES = [
    (r"^spell_(book|scroll)/", "livre ou parchemin de sort : on les fabrique, et un parchemin est un consommable"),
    (r"^(citrine|jade|ruby|sapphire|tanzanite|topaz)$", "pierre brute : matériau d'artisanat"),
    (r"^elemental_essence$", "matériau d'artisanat"),
    (r"^socket_mount$", "matériau d'artisanat"),
    (r"_upgrade_crystal$|^epic_armor_upgrade$", "cristal d'amélioration : matériau d'artisanat"),
    (r"_stone$", "rune (pierre) : munition des sorts, se fabrique par 2"),
]


def rarete(ns, nom):
    if nom.startswith("unique_"):
        return "legendaire"                                   # les armes et bijoux « uniques » des mods
    if ns == "armory_rpgs":
        return "epique"                                       # les panoplies de fin de jeu d'Armory
    if "netherite" in nom or nom.startswith(("aether", "aeternium")):
        return "epique"
    if re.search(r"(ruby|crystal|smaragdant)_", nom) and ("staff" in nom or "wand" in nom):
        return "epique"                                       # baton a gemme
    if nom == "staff_elemental" or nom.startswith("elemental_") or nom == "auto_fire_hook" or nom.startswith("large_"):
        return "epique"
    if nom.startswith(("wooden_", "stone_", "flint_", "golden_", "iron_", "copper_", "gold_")):
        return "commun"
    if nom in ("wand_novice", "acolyte_wand", "wand_clay", "wand_feather", "wand_kelp", "small_quiver", "small_rune_pouch", "holy_wand",
               "composite_longbow", "crystal_shortbow", "staff_wizard"):
        return "commun"
    if nom.startswith(("wizard_robe", "priest_robe", "rogue_armor", "warrior_armor", "archer_armor", "paladin_armor", "kelp_", "dripstone_", "wind_")):
        return "commun"                                       # premiere panoplie de chaque classe
    return "rare"                                             # diamant, rubis, deuxieme panoplie, batons et baguettes d'ecole, bijoux a gemme...


def objets():
    for jar in sorted(MODS.glob("*.jar")):
        if not jar.name.startswith(JARS):
            continue
        with zipfile.ZipFile(jar) as z:
            for nom in z.namelist():
                m = re.match(r"assets/([a-z0-9_]+)/lang/en_us\.json$", nom)
                if not m:
                    continue
                ns = m.group(1)
                langue = json.loads(z.read(nom).decode("utf-8"))
                for cle, texte in langue.items():
                    if cle.startswith(f"item.{ns}.") and cle.count(".") == 2:
                        yield ns, cle.split(".", 2)[2], texte


def main():
    classes = {r: [] for r in RARETES}
    ecartes = []
    vus = set()
    for ns, nom, texte in objets():
        if (ns, nom) in vus:
            continue
        vus.add((ns, nom))
        raison = next((p for motif, p in ECARTES if re.search(motif, nom)), None)
        if raison:
            ecartes.append((ns, nom, texte, raison))
        else:
            classes[rarete(ns, nom)].append((ns, nom, texte))
    if not vus:
        sys.exit(f"aucun jar Wizard RPG dans {MODS}")
    TAGS.mkdir(parents=True, exist_ok=True)
    for r, liste in classes.items():
        liste.sort()
        valeurs = [{"id": f"{ns}:{nom}", "required": False} for ns, nom, _ in liste]
        (TAGS / f"{r}.json").write_text(json.dumps({"replace": False, "values": valeurs}, indent=2) + "\n", encoding="utf-8")
    lignes = ["# Butin des coffres vides : les objets par rareté", "",
              "Généré par `atelier/scripts/butin_rpg.py` depuis les jars des mods. Un coffre vide donne **un** objet par joueur : "
              "d'abord la rareté au hasard, puis un objet au hasard dans cette rareté.", ""]
    for r in RARETES:
        lignes += [f"## {NOMS[r]} — {len(classes[r])} objets", ""]
        lignes += [f"- {texte} (`{ns}:{nom}`)" for ns, nom, texte in classes[r]] + [""]
    lignes += [f"## Écartés — {len(ecartes)} objets", ""]
    lignes += [f"- {texte} (`{ns}:{nom}`) : {raison}" for ns, nom, texte, raison in sorted(ecartes)] + [""]
    DOC.write_text("\n".join(lignes), encoding="utf-8")
    print({r: len(v) for r, v in classes.items()}, "ecartes", len(ecartes))


if __name__ == "__main__":
    main()
