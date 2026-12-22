#!/usr/bin/env python3
"""Planches de comparaison des maquettes de la carte des quêtes (tuto-interface).

Assemble les captures UiShot `maq-<actuelle|a|b|c>-<état>_<L>x<H>_s<échelle>.png` (cibles `screen=maq`,
code `client/dev/MaquetteCarte.java`) :
  - une planche par état et par taille : « Actuelle | A | B | C », captures entières ;
  - une planche de synthèse par taille : 5 états clés, le haut de l'écran seulement ;
  - une planche de la séquence de changement de consigne (avec et sans récompense), à la première taille.

Usage (depuis mod/) :
    python tools/planche_maquettes.py [--source run/client/uishot/out] [--sortie ../.claude/oneshot/tuto-interface/maquettes/carte]

Les PNG bruts sont recopiés dans <sortie>/brut/. Rien n'est supposé en place : les dossiers sont créés, une capture
absente donne une case grise « pas de capture ».
"""
import argparse
import re
import shutil
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

COLONNES = [("actuelle", "Actuelle"), ("a", "A · La consigne seule"), ("b", "B · La consigne et ses pas"), ("c", "C · Le bandeau d'objectif")]
ETATS = [
    ("explorer", "Avant la ville"),
    ("cheval", "Le cheval offert"),
    ("diriger", "Ouvrir l'hôtel de ville"),
    ("stock1", "Entrepôt : à construire"),
    ("chantier", "Entrepôt : en chantier"),
    ("stock2", "Entrepôt : à ouvrir (flèche)"),
    ("binome", "Binôme"),
    ("loger", "Habitations 2/5"),
    ("or2", "Or : 2e tâche sur 3"),
    ("toutpret", "« Tu as tout » : niveau 2 possible"),
    ("garnison3", "Garnison : 3e tâche sur 3"),
    ("murailles", "Murailles"),
    ("fin", "Fin du tutoriel"),
    ("longue", "La consigne la plus longue"),
    ("relance", "Relance : version longue (binôme)"),
    ("relance-explorer", "Relance : version longue (avant la ville)"),
    ("barre", "Avec une barre de chantier"),
]
SYNTHESE = ["explorer", "stock1", "stock2", "or2", "longue"]
SEQUENCE = [("seq-120", "Payé · 0,1 s : la plaque entre"), ("seq-800", "Payé · 0,8 s : réussite et récompense"),
            ("seq-2400", "Payé · 2,4 s : la nouvelle consigne et sa raison"), ("seq-5500", "Payé · 5,5 s : la plaque glisse vers la carte"),
            ("seq-5800", "Payé · 5,8 s : la carte en place"), ("seqsans-600", "Sans récompense · 0,6 s : la consigne au centre"),
            ("seqsans-2700", "Sans récompense · 2,7 s : elle glisse"), ("seqsans-3000", "Sans récompense · 3 s : en place")]

FOND = (34, 28, 22)
ENCRE = (240, 228, 200)
PALE = (170, 150, 120)
CASE = 760
MARGE = 14
TITRE = 44
ENTETE = 34


def police(taille):
    for nom in ("segoeui.ttf", "arial.ttf", "DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(nom, taille)
        except OSError:
            continue
    return ImageFont.load_default()


def tailles(source):
    """Les tailles présentes, dans l'ordre : la plus grande échelle d'abord."""
    vues = set()
    for f in source.glob("maq-*_*x*_s*.png"):
        m = re.search(r"_(\d+x\d+_s\d+)\.png$", f.name)
        if m:
            vues.add(m.group(1))
    return sorted(vues, key=lambda t: (-int(t.split("_s")[1]), -int(t.split("x")[0])))


def case(source, variante, etat, taille, haut):
    """La capture ramenée à CASE de large ; `haut` (0..1) ne garde que le haut de l'écran."""
    f = source / f"maq-{variante}-{etat}_{taille}.png"
    l, h = (int(x) for x in taille.split("_s")[0].split("x"))
    hauteur = round(CASE * h * haut / l)
    if not f.exists():
        vide = Image.new("RGB", (CASE, hauteur), (60, 54, 48))
        ImageDraw.Draw(vide).text((CASE // 2, hauteur // 2), "pas de capture", fill=PALE, font=police(20), anchor="mm")
        return vide
    image = Image.open(f).convert("RGB")
    image = image.crop((0, 0, image.width, round(image.height * haut)))
    return image.resize((CASE, hauteur), Image.LANCZOS)


def planche(titre, lignes, colonnes, source, taille, haut, sortie):
    """lignes : [(clé d'état, libellé)] ; colonnes : [(variante, libellé)]."""
    l, h = (int(x) for x in taille.split("_s")[0].split("x"))
    ch = round(CASE * h * haut / l)
    etiquette = 26 if len(lignes) > 1 else 0
    largeur = MARGE + len(colonnes) * (CASE + MARGE)
    hauteur = TITRE + ENTETE + len(lignes) * (ch + etiquette + MARGE) + MARGE
    image = Image.new("RGB", (largeur, hauteur), FOND)
    d = ImageDraw.Draw(image)
    d.text((MARGE, 10), titre, fill=ENCRE, font=police(24))
    for i, (_, nom) in enumerate(colonnes):
        d.text((MARGE + i * (CASE + MARGE), TITRE + 4), nom, fill=(255, 201, 64), font=police(20))
    y = TITRE + ENTETE
    for etat, libelle in lignes:
        if etiquette:
            d.text((MARGE, y + 2), libelle, fill=ENCRE, font=police(17))
        for i, (variante, _) in enumerate(colonnes):
            image.paste(case(source, variante, etat, taille, haut), (MARGE + i * (CASE + MARGE), y + etiquette))
        y += ch + etiquette + MARGE
    sortie.parent.mkdir(parents=True, exist_ok=True)
    image.save(sortie, optimize=True)
    return sortie


def lisible(taille):
    l, s = taille.split("_s")
    return f"{l.replace('x', '×')} à l'échelle {s}"


def main():
    ici = Path(__file__).resolve().parent.parent
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--source", type=Path, default=ici / "run" / "client" / "uishot" / "out")
    p.add_argument("--sortie", type=Path, default=ici.parent / ".claude" / "oneshot" / "tuto-interface" / "maquettes" / "carte")
    a = p.parse_args()
    brut = a.sortie / "brut"
    brut.mkdir(parents=True, exist_ok=True)
    if a.source.resolve() != brut.resolve():
        for f in a.source.glob("maq-*.png"):
            if not re.match(r"maq-(actuelle|a|b|c)-", f.name):
                continue
            shutil.copy2(f, brut / f.name)
        controle = a.source.parent / "maq-controle.txt"
        if controle.exists():
            shutil.copy2(controle, brut / controle.name)
        # Today's answer to a paid objective is the small banner: it stands in the « Actuelle » column of the sequence
        for f in a.source.glob("tuto-bandeau_*.png"):
            shutil.copy2(f, brut / f.name.replace("tuto-bandeau_", "maq-actuelle-seq-800_"))
    liste = tailles(brut)
    if not liste:
        sys.exit(f"Aucune capture maq-* dans {a.source} ni dans {brut}")
    faites = []
    for taille in liste:
        for etat, libelle in ETATS:
            faites.append(planche(f"{libelle} · {lisible(taille)}", [(etat, libelle)], COLONNES, brut, taille, 1.0, a.sortie / f"etat_{etat}_{taille}.png"))
        faites.append(planche(f"Synthèse · {lisible(taille)} · le haut de l'écran", [(e, dict(ETATS)[e]) for e in SYNTHESE], COLONNES, brut, taille, 0.5,
                              a.sortie / f"synthese_{taille}.png"))
    faites.append(planche(f"Le changement de consigne · {lisible(liste[0])} · le haut de l'écran", SEQUENCE, COLONNES, brut, liste[0], 0.5,
                          a.sortie / f"sequence_{liste[0]}.png"))
    for f in faites:
        print(f)


if __name__ == "__main__":
    main()
