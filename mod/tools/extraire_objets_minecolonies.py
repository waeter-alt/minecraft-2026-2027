"""
Ajoute à mod/src/test/resources/objets_du_pack.txt les objets de MineColonies, lus dans le jar du dépôt
(mod/libs/minecolonies-*.jar, fichier de langue assets/minecolonies/lang/en_us.json) :

- toutes les clés « item.minecolonies.<nom> » (un nom sans point : les sous-clés d'infobulle sont écartées) ;
- les 15 cultures de la ferme, qui sont des blocs (« block.minecolonies.<culture> ») mais se tiennent en main.

À relancer à chaque nouvelle version du jar ; les lignes « minecolonies: » déjà présentes sont remplacées, les autres
gardées telles quelles. Sert à gen_boutiques.py (objet_connu) et à ShopCatalogTest.

    python -I -X utf8 mod/tools/extraire_objets_minecolonies.py
"""
import glob
import json
import os
import sys
import zipfile

ICI = os.path.dirname(os.path.abspath(__file__))
MOD = os.path.dirname(ICI)
LISTE = os.path.join(MOD, "src", "test", "resources", "objets_du_pack.txt")
CULTURES = ("tomato", "onion", "garlic", "corn", "rice", "eggplant", "bell_pepper", "cabbage", "chickpea", "durum",
            "soybean", "peas", "mint", "nether_pepper", "butternut_squash")


def objets(jar):
    with zipfile.ZipFile(jar) as z:
        langue = json.loads(z.read("assets/minecolonies/lang/en_us.json").decode("utf-8"))
        modeles = {n.rsplit("/", 1)[-1][:-5] for n in z.namelist()
                   if n.startswith("assets/minecolonies/models/item/") and n.endswith(".json")}
    trouves = set()
    for cle in langue:
        if cle.startswith("item.minecolonies."):
            nom = cle[len("item.minecolonies."):]
            if nom and "." not in nom:
                trouves.add("minecolonies:" + nom)
    manquantes = []
    for culture in CULTURES:
        if "block.minecolonies." + culture in langue and culture in modeles:
            trouves.add("minecolonies:" + culture)
        else:
            manquantes.append(culture)
    return trouves, manquantes


def main():
    jars = sorted(glob.glob(os.path.join(MOD, "libs", "minecolonies-*.jar")))
    if not jars:
        print("aucun jar minecolonies-*.jar dans mod/libs")
        return 1
    trouves, manquantes = objets(jars[-1])
    if manquantes:
        print("cultures absentes du jar : " + ", ".join(manquantes))
        return 1
    with open(LISTE, encoding="utf-8") as f:
        gardes = [l.strip() for l in f if l.strip() and not l.strip().startswith("minecolonies:")]
    lignes = sorted(set(gardes) | trouves)
    with open(LISTE, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lignes) + "\n")
    print(f"{os.path.basename(jars[-1])} : {len(trouves)} objets minecolonies, {len(lignes)} lignes au total")
    return 0


if __name__ == "__main__":
    sys.exit(main())
