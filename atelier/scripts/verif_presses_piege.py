# [claude-build]
"""verif_presses_piege.py - controle des presses et des dalles a arcs du Piege dans le build du mod (retours 1, points 4 et 6).

Lit mod/src/main/resources/data/interregne/structure/arene/piege.nbt et .../arene/piege.json (gimmick.presses,
gimmick.dallesArc, gimmick.moteurs) et verifie, sans jeu :
  - pour chaque presse : du laiton (create:brass_casing) sur toute l'emprise a `repos` (dessous de la tete au repos),
    de l'air de `bas` a `repos - 1` (la colonne ou la tete descend), un tapis Create sur toute l'emprise a `bas - 1`,
    l'emprise dans le volume du piege a marteaux de son couloir ; puis des decalages tous distincts ;
  - pour chaque dalle a arc : le bloc de sol en cuivre oxyde cire, jamais un tapis, ni sur la trappe, ni dans une zone
    sure ; au-dessus, de l'air puis un paratonnerre pendu (facing=down) sous un bloc plein ;
  - les moteurs des tapis : des moteurs creatifs Create (pour information).
Une ligne OK / PROBLEME par presse, une pour les dalles ; code de retour 1 s'il y a un probleme.
Usage : python verif_presses_piege.py [--nbt F] [--json F]
"""
import argparse
import sys

from arene_pvp_commun import ARENES_JSON, STRUCTURES, Structure, lire_json

AIRS = {"minecraft:air", "minecraft:cave_air", "air"}
TETE = "create:brass_casing"
TAPIS = "create:belt"
DALLE = "minecraft:waxed_oxidized_cut_copper"
TIGE = "minecraft:lightning_rod"

ap = argparse.ArgumentParser()
ap.add_argument("--nbt", default=str(STRUCTURES / "piege.nbt"))
ap.add_argument("--json", default=str(ARENES_JSON / "piege.json"))
args = ap.parse_args()

s = Structure.charger(args.nbt)
arene = lire_json(args.json)
origine = arene["couches"][0]["origine"]
gimmick = arene["gimmick"]


def bloc(p):
    """Le bloc du build a cette position du monde."""
    return s.get(tuple(int(p[i]) - origine[i] for i in range(3)))


def nom(p):
    n = bloc(p).nom
    return n if ":" in n else "minecraft:" + n


def dans(p, de, a, marge=0):
    return all(min(de[i], a[i]) - marge <= p[i] <= max(de[i], a[i]) + marge for i in range(3))


problemes = 0
presses = gimmick.get("presses", [])
pieges = {t["id"]: t for t in gimmick.get("pieges", [])}
if len(presses) != 6:
    print(f"PROBLEME : {len(presses)} presses dans gimmick.presses au lieu de 6")
    problemes += 1
for p in presses:
    defauts = []
    x0, x1 = sorted((p["de"][0], p["a"][0]))
    z0, z1 = sorted((p["de"][2], p["a"][2]))
    repos, bas = p["repos"], p["bas"]
    if repos - bas != 3:
        defauts.append(f"repos {repos} - bas {bas} != 3")
    cases = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)]
    for x, z in cases:
        if nom((x, repos, z)) != TETE:
            defauts.append(f"pas de laiton en {[x, repos, z]} ({nom((x, repos, z))})")
        for y in range(bas, repos):
            if nom((x, y, z)) not in AIRS:
                defauts.append(f"colonne bouchee en {[x, y, z]} ({nom((x, y, z))})")
        if nom((x, bas - 1, z)) != TAPIS:
            defauts.append(f"pas de tapis sous la presse en {[x, bas - 1, z]} ({nom((x, bas - 1, z))})")
    couloir = pieges.get(f"marteaux_{p.get('couloir')}")
    if couloir is None:
        defauts.append(f"pas de piege marteaux_{p.get('couloir')}")
    else:
        v = couloir["volume"]
        if not all(dans((x, bas, z), v["de"], v["a"]) for x, z in cases):
            defauts.append(f"emprise hors du volume de marteaux_{p['couloir']}")
    if defauts:
        problemes += 1
        print(f"PROBLEME presse {p['id']} : " + " ; ".join(defauts[:6]) + (f" (+{len(defauts) - 6})" if len(defauts) > 6 else ""))
    else:
        print(f"OK presse {p['id']} ({p['couloir']}) : tete {len(cases)} blocs a Y{repos}, Y{bas}-{repos - 1} libres, tapis a Y{bas - 1}, "
              f"decalage {p['decalage']}")
decalages = [p["decalage"] for p in presses]
if len(set(decalages)) != len(decalages):
    problemes += 1
    print(f"PROBLEME : decalages en double {decalages}")

dalles = gimmick.get("dallesArc", [])
defauts = []
if len(dalles) != 10:
    defauts.append(f"{len(dalles)} dalles au lieu de 10")
trappe = pieges.get("trappe_noyau", {}).get("plancher")
zones = arene.get("zonesSures", [])
for d in dalles:
    x, y, z = d
    if nom(d) != DALLE:
        defauts.append(f"{d} : sol {nom(d)} au lieu du cuivre oxyde cire")
    if trappe and dans(d, trappe["de"], trappe["a"]):
        defauts.append(f"{d} : sur la trappe du Noyau")
    if any(dans((x, y + 1, z), zone["de"], zone["a"], 2) for zone in zones):
        defauts.append(f"{d} : dans ou contre une zone sure")
    for p in presses:
        if min(p["de"][0], p["a"][0]) <= x <= max(p["de"][0], p["a"][0]) and min(p["de"][2], p["a"][2]) <= z <= max(p["de"][2], p["a"][2]):
            defauts.append(f"{d} : sous une presse")
    haut = y + 1
    while haut < y + 16 and nom((x, haut, z)) in AIRS:
        haut += 1
    if haut - y < 4:
        defauts.append(f"{d} : ligne libre de {haut - y - 1} bloc(s) seulement")
    tige = bloc((x, haut, z))
    if nom((x, haut, z)) != TIGE or tige.props.get("facing") != "down":
        defauts.append(f"{d} : pas de paratonnerre pendu au-dessus (trouve {tige!r} en Y{haut})")
    elif nom((x, haut + 1, z)) in AIRS:
        defauts.append(f"{d} : paratonnerre sans plafond en Y{haut + 1}")
if defauts:
    problemes += 1
    print("PROBLEME dalles : " + " ; ".join(defauts))
else:
    print(f"OK dalles : {len(dalles)} dalles a arcs hors tapis, trappe et zones sures, chacune sous un paratonnerre pendu au plafond")

for m in gimmick.get("moteurs", []):
    print(f"info moteur {m} : {nom(m)} {bloc(m).props}")
sys.exit(1 if problemes else 0)
