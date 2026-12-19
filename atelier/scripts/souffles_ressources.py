# [claude-build]
"""
souffles_ressources.py - les fichiers du mod qui accompagnent les modeles des iles (souffles_blocs.py) : blockstates, modeles d'objets,
butins, noms (fr et en) et outil de minage. Tout est reecrit a chaque lancement (rien ne s'y retouche a la main).
    python atelier/scripts/souffles_ressources.py
"""
import json
from pathlib import Path

RACINE = Path(__file__).resolve().parents[1] / "donjon/arene/src/main/resources"
ASSETS, DATA = RACINE / "assets/donjon", RACINE / "data/donjon"
FACADES = ("north", "east", "south", "west")                                   # un quart de tour de plus a chaque fois
COULEURS = ("mauve", "rose_bleu", "pastel", "flamboyant")
PENDANTS = {"cerisier_grappe": "cerisier", "lierre_rideau": "lierre", "racines_pendantes": "racines"}

NOMS = {
    "pierre_blonde": ("Pierre blonde", "Golden Stone"), "colonne_blonde": ("Colonne de pierre blonde", "Golden Stone Column"),
    "arc_blond": ("Arc de pierre blonde", "Golden Stone Arch"), "margelle_blanche": ("Margelle blanche", "White Coping"),
    "carreaux_bassin": ("Carreaux de bassin", "Pool Tiles"), "enduit_ciel": ("Enduit bleu ciel", "Sky Blue Plaster"),
    "dalle_lumineuse": ("Dalle lumineuse", "Light Panel"), "plafond_lames": ("Plafond à lames", "Slatted Ceiling"),
    "nuage": ("Nuage", "Cloud"), "coeur_bleu": ("Cœur bleu", "Blue Core"), "garde_corps": ("Garde-corps de verre", "Glass Railing"),
    "parterre_mauve": ("Parterre d'asters mauves", "Mauve Flower Bed"), "parterre_rose_bleu": ("Parterre rose et bleu", "Pink and Blue Flower Bed"),
    "parterre_pastel": ("Parterre pastel", "Pastel Flower Bed"), "parterre_flamboyant": ("Parterre flamboyant", "Blazing Flower Bed"),
    "cerisier_grappe": ("Grappe de fleurs de cerisier", "Cherry Blossom Cluster"), "lierre_rideau": ("Rideau de lierre", "Ivy Curtain"),
    "racines_pendantes": ("Longues racines pendantes", "Long Hanging Roots"), "manche_a_air": ("Manche à air", "Windsock"),
    "levier_girouette": ("Levier-girouette", "Weathervane Lever"), "roue_aubes": ("Roue à aubes", "Water Wheel"),
    "soufflet": ("Grand soufflet", "Great Bellows"), "tuyau_orgue": ("Tuyaux d'orgue", "Organ Pipes"),
    "bouton_carillon": ("Bouton-carillon", "Chime Button"), "anneau_traction": ("Anneau de traction", "Traction Ring"),
    "deflecteur": ("Déflecteur", "Deflector"), "rotor_vent": ("Moulinet à vent", "Wind Pinwheel"),
    "nid_brindilles": ("Nid de brindilles", "Twig Nest"),
    "coffre_souffles": ("Coffre des Souffles", "Chest of the Winds"),
}
# les inventaires qui s'ouvrent : leur titre (container.donjon.<nom>)
CONTENEURS = {"coffre_souffles": ("Coffre des Souffles", "Chest of the Winds")}
OBJETS = {"cle_etain": ("Clé d'étain", "Tin Key"), "cle_nid": ("Clé du Nid", "Nest Key")}    # objets sans bloc : modele plat, texture 16 x 16
# les blocs invisibles, sans objet ni butin : {nom: ((fr, en), blockstate)}
INVISIBLES = {"courant_pertuis": (("Courant du pertuis", "Sluice Current"),
                                  {"multipart": [{"apply": {"model": "donjon:block/courant_station"}}]})}
OBJET = {"arc_blond": "arc_blond_gauche", "garde_corps": "garde_corps_objet", "manche_a_air": "manche_a_air_demi_objet",
         "levier_girouette": "levier_girouette_gauche_objet", "roue_aubes": "roue_aubes_arret_objet", "soufflet": "soufflet_gonfle_objet",
         "tuyau_orgue": "tuyau_orgue_muet_objet", "bouton_carillon": "bouton_carillon_repos", "anneau_traction": "anneau_traction_repos_objet",
         "deflecteur": "deflecteur_objet", "rotor_vent": "rotor_vent_objet", "nid_brindilles": "nid_brindilles_a_objet"}
PIOCHE = ("pierre_blonde", "colonne_blonde", "arc_blond", "margelle_blanche", "carreaux_bassin", "enduit_ciel", "dalle_lumineuse",
          "plafond_lames", "coeur_bleu", "coffre_souffles")


def ecrire(chemin, contenu):
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(json.dumps(contenu, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def m(nom, x=0, y=0):
    d = {"model": f"donjon:block/souffles/{nom}"}
    if x:
        d["x"] = x
    if y % 360:
        d["y"] = y % 360
    return d


def blockstates():
    e = {n: {"variants": {"": m(n)}} for n in ("pierre_blonde", "carreaux_bassin", "enduit_ciel", "dalle_lumineuse", "nuage", "coeur_bleu")}
    e["plafond_lames"] = {"variants": {"axis=x": m("plafond_lames"), "axis=y": m("plafond_lames", x=90), "axis=z": m("plafond_lames", y=90)}}
    e["colonne_blonde"] = {"variants": {"axis=y": m("colonne_blonde"), "axis=z": m("colonne_blonde", x=90),
                                        "axis=x": m("colonne_blonde", x=90, y=90)}}
    e["arc_blond"] = {"variants": {f"cote={c},facing={f}": m(f"arc_blond_{c}", y=90 * i)
                                   for c in ("gauche", "droite") for i, f in enumerate(FACADES)}}
    e["margelle_blanche"] = {"variants": {"type=bottom": m("margelle_blanche"), "type=top": m("margelle_blanche_haut"),
                                          "type=double": m("margelle_blanche_double")}}
    e["garde_corps"] = {"multipart": [{"apply": m("garde_corps_poteau")},
                                      *[{"when": {f: "true"}, "apply": m("garde_corps_pan", y=90 * i)} for i, f in enumerate(FACADES)]]}
    for c in COULEURS:                                                          # une touffe au hasard parmi deux, tournee au hasard
        e[f"parterre_{c}"] = {"variants": {"": [m(f"parterre_{c}_{'ab'[i % 2]}", y=90 * i) for i in range(4)]}}
    for n in PENDANTS:
        e[n] = {"variants": {"": [m(n), m(n, y=90)]}}
    e["nid_brindilles"] = {"variants": {"": [m(f"nid_brindilles_{'ab'[i % 2]}", y=90 * i) for i in range(4)]}}      # deux touffes, tournees au hasard
    e["manche_a_air"] = {"variants": {f"facing={f},force={force}": m(f"manche_a_air_{etat}", y=90 * (i - 1))
                                      for i, f in enumerate(FACADES) for force, etat in enumerate(("molle", "demi", "tendue"))}}
    # comme le levier du jeu : au sol, au mur, au plafond
    angles = {"floor": (0, {"north": 0, "east": 90, "south": 180, "west": 270}),
              "wall": (90, {"north": 0, "east": 90, "south": 180, "west": 270}),
              "ceiling": (180, {"north": 180, "east": 270, "south": 0, "west": 90})}
    e["levier_girouette"] = {"variants": {
        f"face={face},facing={f},powered={'true' if p else 'false'}": m(f"levier_girouette_{'droite' if p else 'gauche'}", x=x, y=ys[f])
        for face, (x, ys) in angles.items() for f in FACADES for p in (False, True)}}
    cloche = {("false", "false"): "repos", ("false", "true"): "rappel", ("true", "false"): "enfonce", ("true", "true"): "enfonce"}
    e["bouton_carillon"] = {"variants": {
        f"face={face},facing={f},powered={p},rappel={r}": m(f"bouton_carillon_{etat}", x=x, y=ys[f])
        for face, (x, ys) in angles.items() for f in FACADES for (p, r), etat in cloche.items()}}
    roue = {"lancee=false": "arret", "lancee=true,phase=0": "a", "lancee=true,phase=1": "b"}
    e["roue_aubes"] = {"variants": {f"facing={f},{cle}": m(f"roue_aubes_{etat}", y=90 * i)
                                    for i, f in enumerate(FACADES) for cle, etat in roue.items()}}
    e["anneau_traction"] = {"variants": {f"facing={f},tire={t}": m(f"anneau_traction_{'tire' if t == 'true' else 'repos'}", y=90 * i)
                                         for i, f in enumerate(FACADES) for t in ("false", "true")}}
    e["deflecteur"] = {"variants": {f"facing={f}": m("deflecteur", y=90 * (i - 1)) for i, f in enumerate(FACADES)}}      # la fleche du modele va vers l'est
    e["rotor_vent"] = {"variants": {f"facing={f},{cle}": m(f"rotor_vent_{etat}", y=90 * i)
                                    for i, f in enumerate(FACADES) for cle, etat in (("tourne=false", "arret"), ("tourne=true", "marche"))}}
                                                                               # l'helice tourne a part (RotorVentRendu) : la phase ne compte plus
    # le coffre (4.37.0, souffles_coffre_3d.py) : tout entier dessine par CoffreSoufflesRendu, son modele de bloc n'a que ses particules
    e["coffre_souffles"] = {"variants": {"": m("coffre_souffles")}}
    for nom, cle, etats in (("soufflet", "pompe", ("gonfle", "comprime")), ("tuyau_orgue", "sonne", ("muet", "sonne"))):
        e[nom] = {"variants": {f"facing={f},{cle}={v}": m(f"{nom}_{etat}", y=90 * i)
                               for i, f in enumerate(FACADES) for v, etat in zip(("false", "true"), etats)}}
    return e


def modele_objet(nom):
    plat = None
    if nom.startswith("parterre_"):
        plat = f"massif_{nom[len('parterre_'):]}"
    elif nom in PENDANTS:
        plat = PENDANTS[nom]
    if nom == "coffre_souffles":
        return {"parent": "minecraft:item/generated", "textures": {"layer0": "donjon:block/souffles/coffre_souffles_objet"}}
    if plat:
        return {"parent": "minecraft:item/generated", "textures": {"layer0": f"donjon:block/souffles/{plat}"}}
    return {"parent": f"donjon:block/souffles/{OBJET.get(nom, nom)}"}


def butin(nom):
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"donjon:{nom}"}],
                                                  "conditions": [{"condition": "minecraft:survives_explosion"}]}]}


def cle_etain():
    """La cle d'etain : un anneau, une tige et deux dents, en tons d'etain."""
    return _cle((185, 196, 204, 255), (123, 135, 145, 255), (228, 236, 241, 255))


def cle_nid():
    """La cle du Nid : la meme cle, en vert-de-gris."""
    return _cle((86, 160, 120, 255), (50, 104, 80, 255), (170, 226, 190, 255))


def _cle(base, ombre, clair):
    from PIL import Image
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for dx, dy in ((-2, 0), (2, 0), (0, -2), (0, 2), (-1, -1), (1, -1), (-1, 1), (1, 1)):          # l'anneau, creux
        img.putpixel((5 + dx, 4 + dy), base)
    for dx, dy in ((-2, -1), (-2, 1), (2, -1), (2, 1), (-1, -2), (1, -2)):
        img.putpixel((5 + dx, 4 + dy), ombre)
    img.putpixel((4, 2), clair)
    img.putpixel((3, 3), clair)
    for k in range(7, 15):                                                                          # la tige, en diagonale
        img.putpixel((k - 1, k - 2), base)
        img.putpixel((k, k - 2), ombre)
    for x, y in ((12, 11), (13, 11), (10, 13), (11, 13), (12, 13)):                                 # les dents
        img.putpixel((x, y), ombre)
        img.putpixel((x, y - 1), base)
    return img


def main():
    etats = blockstates()
    assert sorted(etats) == sorted(NOMS), set(etats) ^ set(NOMS)
    for nom, etat in etats.items():
        ecrire(ASSETS / "blockstates" / f"{nom}.json", etat)
        ecrire(ASSETS / "models/item" / f"{nom}.json", modele_objet(nom))
        ecrire(DATA / "loot_table/blocks" / f"{nom}.json", butin(nom))
    ecrire(ASSETS / "models/block/souffles/coffre_souffles.json", {"textures": {"particle": "donjon:block/souffles/coffre_souffles"}})
    for nom, (_, etat) in INVISIBLES.items():
        ecrire(ASSETS / "blockstates" / f"{nom}.json", etat)
    for nom in OBJETS:
        ecrire(ASSETS / "models/item" / f"{nom}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"donjon:item/{nom}"}})
    (ASSETS / "textures/item").mkdir(parents=True, exist_ok=True)
    cle_etain().save(ASSETS / "textures/item/cle_etain.png")
    cle_nid().save(ASSETS / "textures/item/cle_nid.png")
    ancrages = RACINE / "data/donjon/tags/block/ancrages.json"
    t = json.loads(ancrages.read_text(encoding="utf-8"))
    t["values"] += [v for v in ("donjon:anneau_traction",) if v not in t["values"]]
    ecrire(ancrages, t)
    for langue, i in (("fr_fr", 0), ("en_us", 1)):
        chemin = ASSETS / "lang" / f"{langue}.json"
        textes = json.loads(chemin.read_text(encoding="utf-8"))
        textes.update({f"block.donjon.{n}": v[i] for n, v in NOMS.items()})
        textes.update({f"block.donjon.{n}": noms[i] for n, (noms, _) in INVISIBLES.items()})
        textes.update({f"item.donjon.{n}": v[i] for n, v in OBJETS.items()})
        textes.update({f"container.donjon.{n}": v[i] for n, v in CONTENEURS.items()})
        ecrire(chemin, textes)
    pioche = RACINE / "data/minecraft/tags/block/mineable/pickaxe.json"
    t = json.loads(pioche.read_text(encoding="utf-8"))
    t["values"] += [f"donjon:{n}" for n in PIOCHE if f"donjon:{n}" not in t["values"]]
    ecrire(pioche, t)
    print(f"{len(etats)} blocs : blockstates, objets, butins, noms")


if __name__ == "__main__":
    main()
