"""Planche du comparatif cité 100 % / 80 % (chantier cite-reduction, conception §2.11).

Une ligne par vue (100 % à gauche, 80 % à droite, légendée), puis les deux cartes du ciel côte à côte à la même
échelle : barre de 50 blocs, contour de l'hexagone 100 % en pointillé sur la carte 80 %.

Les vues sont lues dans le fichier de poses (mod/docs/oneshot/cite-reduction-poses.txt) : ordre et noms de la liste
« Cite_test », poses chauffe_* ignorées. Chaque vue attend <dossier>/<nom>.jpg (ou .png) dans les deux dossiers de
captures. Une sortie en .jpg est écrite en qualité JPEG_QUALITE : la planche PNG pesait 14 Mo dans git.

Échoue (code 1) si les deux cartes n'ont pas la même taille en pixels, si une carte ne correspond pas au cadre
annoncé, si une capture manque ou si les deux listes de poses n'ont pas les mêmes noms.

Usage :
  python planche_comparatif.py --poses POSES --dir100 D100 --dir80 D80 --ciel100 C100.png --ciel80 C80.png --out planche.png
  python planche_comparatif.py --factice DOSSIER [--factice-tailles-differentes]
      génère des captures et des cartes factices dans DOSSIER puis la planche DOSSIER/planche.png (preuve sans client).
"""
import argparse
import math
import os
import re
import sys

from PIL import Image, ImageDraw, ImageFont

# Hexagone de l'enceinte 100 %, coordonnées du plan, tel qu'au commit de référence 4b118d3e
# (plan.json → enceinte.hexagone). C'est la référence du comparatif : il ne doit pas suivre le plan 80 %.
HEXAGONE_100 = [(0, -300), (245, -175), (245, 80), (0, 150), (-245, 80), (-245, -175)]

# Cadre commun des deux cartes (bornes 100 %, conception §2.11), 1 pixel par bloc.
CADRE = (-520, 560, -440, 470)  # x0, x1, z0, z1

# Qualité des JPG du comparatif (planche et captures) : le texte des légendes reste net à 88.
JPEG_QUALITE = 88


def capture(dossier, vue):
    """Chemin de la capture d'une vue : .jpg d'abord, sinon .png ; None si aucune."""
    for ext in (".jpg", ".png"):
        chemin = os.path.join(dossier, vue + ext)
        if os.path.isfile(chemin):
            return chemin
    return None

LEGENDES = {
    "porte_sud_depuis_barbacane": "Porte sud, depuis la barbacane",
    "axe_sud_1_z128": "Axe sud, z 128 (entrée)",
    "axe_sud_2_z108": "Axe sud, z 108",
    "axe_sud_3_z88": "Axe sud, z 88",
    "axe_sud_4_z68": "Axe sud, z 68",
    "axe_sud_5_z48": "Axe sud, z 48",
    "axe_sud_6_z34": "Axe sud, z 34 (fontaine)",
    "place_sud": "Place, côté sud",
    "place_est": "Place, côté est",
    "place_ouest": "Place, côté ouest",
    "escalier_1_pied": "Pied du grand escalier",
    "escalier_3_palier_C": "Escalier, palier C",
    "escalier_6_haut": "Escalier, haut des volées",
    "rangee_emplacement": "Emplacement de la rangée, depuis la diagonale SO (100 % : rangée ; 80 % : maison m3 et dégagé)",
    "ecuries": "Écuries, depuis l'axe",
    "coin_SO_haut": "Coin sud-ouest : poterne et péage (vue haute)",
    "coin_SE_haut": "Coin sud-est : atelier d'armes et poterne (vue haute)",
    "hourd_mur_ouest": "Hourds du mur ouest, de près",
    "rue_huttes_ouest": "Rue des terrasses à huttes ouest (quartier 26), regard vers le rempart",
    "rue_huttes_est": "Rue des terrasses à huttes est (quartier 27), regard vers le rempart",
    "terrasses_haut": "Terrasses à huttes ouest, vue haute depuis la même rue",
    "poterne_SO": "Poterne sud-ouest, depuis l'intérieur",
    "poterne_SE": "Poterne sud-est, depuis l'intérieur",
    "mur_ouest_longe": "Le long du mur ouest, vers le nord",
    "devanture_enchanteur": "Devanture de l'enchanteur",
    "etoile_enchanteur_pres": "Étoile de l'enchanteur, à 1 bloc",
}
NOTES = {
    "escalier_1_pied": "borne présente seulement dans le 100 %",
    "rue_huttes_ouest": "le rempart du fond : environ 150 blocs en 100 %, 96 en 80 %",
    "rue_huttes_est": "le rempart du fond : environ 150 blocs en 100 %, 96 en 80 %",
    "poterne_SO": "la poterne n'est pas au même endroit : 100 % vers (-125, 112), 80 % vers (-95, 126)",
    "poterne_SE": "la poterne n'est pas au même endroit : 100 % vers (125, 112), 80 % vers (95, 126)",
    "mur_ouest_longe": "100 % : mur droit ; 80 % : mur oblique, caméra parallèle au mur",
    "devanture_enchanteur": "même modèle dans les deux mondes (il vient du mod, pas du monde) : étoile à 8 branches",
    "etoile_enchanteur_pres": "même modèle dans les deux mondes (il vient du mod, pas du monde) : étoile à 8 branches",
}

LARGEUR_VUE = 640
MARGE = 16
GOUTTIERE = 12
FOND = (24, 24, 28)
TEXTE = (235, 235, 235)
NOTE = (255, 196, 80)
POINTILLE = (255, 60, 60)


class ErreurPlanche(Exception):
    pass


def police(taille):
    for nom in ("arial.ttf", "DejaVuSans.ttf", "LiberationSans-Regular.ttf"):
        try:
            return ImageFont.truetype(nom, taille)
        except OSError:
            pass
    return ImageFont.load_default(size=taille)


def lire_poses(chemin):
    """Renvoie {monde: [noms]} dans l'ordre du fichier, sections « # === monde: <nom> === »."""
    mondes, courant = {}, None
    with open(chemin, encoding="utf-8") as f:
        for ligne in f:
            m = re.match(r"#\s*===\s*monde:\s*(\S+)\s*===", ligne)
            if m:
                courant = m.group(1)
                mondes[courant] = []
                continue
            ligne = ligne.strip()
            if not ligne or ligne.startswith("#"):
                continue
            if courant is None:
                raise ErreurPlanche(f"pose hors section de monde : {ligne}")
            mondes[courant].append(ligne.split()[0])
    return mondes


def vues_du_comparatif(poses):
    if len(poses) != 2:
        raise ErreurPlanche(f"il faut exactement deux listes de poses, trouvé : {list(poses)}")
    (m100, n100), (m80, n80) = poses.items()
    v100 = [n for n in n100 if not n.startswith("chauffe_")]
    v80 = [n for n in n80 if not n.startswith("chauffe_")]
    if set(v100) != set(v80):
        raise ErreurPlanche(f"les listes {m100} et {m80} n'ont pas les mêmes vues : "
                            f"{sorted(set(v100) ^ set(v80))}")
    return v100


def verifier_cartes(c100, c80, cadre):
    if c100.size != c80.size:
        raise ErreurPlanche(f"les deux cartes du ciel n'ont pas la même taille : 100 % {c100.size[0]}x{c100.size[1]}, "
                            f"80 % {c80.size[0]}x{c80.size[1]} px")
    x0, x1, z0, z1 = cadre
    w, h = c100.size
    # 1 px par bloc ; on tolère une bande d'un pixel (bornes incluses ou non).
    if abs(w - (x1 - x0)) > 1 or abs(h - (z1 - z0)) > 1:
        raise ErreurPlanche(f"carte {w}x{h} px, attendu {x1 - x0}x{z1 - z0} (±1) pour le cadre {cadre} à 1 px/bloc")


def ajuster(img, largeur):
    if img.width == largeur:
        return img.convert("RGB")
    h = round(img.height * largeur / img.width)
    return img.convert("RGB").resize((largeur, h), Image.LANCZOS)


def pointille(draw, a, b, couleur, largeur=2, trait=8, vide=6):
    (xa, ya), (xb, yb) = a, b
    longueur = math.hypot(xb - xa, yb - ya)
    if longueur == 0:
        return
    ux, uy = (xb - xa) / longueur, (yb - ya) / longueur
    t = 0.0
    while t < longueur:
        fin = min(t + trait, longueur)
        draw.line([(xa + ux * t, ya + uy * t), (xa + ux * fin, ya + uy * fin)], fill=couleur, width=largeur)
        t += trait + vide


def barre_echelle(draw, x, y, px_par_bloc, fnt):
    longueur = 50 * px_par_bloc
    texte = draw.textlength("50 blocs", font=fnt)
    draw.rectangle([x - 4, y - 24, x + max(longueur, texte) + 4, y + 8], fill=(0, 0, 0))
    draw.rectangle([x, y, x + longueur, y + 4], fill=(255, 255, 255))
    draw.line([(x, y - 4), (x, y + 4)], fill=(255, 255, 255), width=2)
    draw.line([(x + longueur, y - 4), (x + longueur, y + 4)], fill=(255, 255, 255), width=2)
    draw.text((x, y - 24), "50 blocs", fill=(255, 255, 255), font=fnt)


def construire(poses_chemin, dir100, dir80, ciel100, ciel80, sortie, cadre=CADRE):
    vues = vues_du_comparatif(lire_poses(poses_chemin))
    c100 = Image.open(ciel100)
    c80 = Image.open(ciel80)
    verifier_cartes(c100, c80, cadre)

    manquantes = [os.path.join(d, v + ".jpg") for v in vues for d in (dir100, dir80) if capture(d, v) is None]
    if manquantes:
        raise ErreurPlanche("captures manquantes :\n  " + "\n  ".join(manquantes))

    f_titre, f_leg, f_note = police(28), police(20), police(18)
    largeur = 2 * LARGEUR_VUE + GOUTTIERE + 2 * MARGE

    lignes = []
    for v in vues:
        a = ajuster(Image.open(capture(dir100, v)).convert("RGB"), LARGEUR_VUE)
        b = ajuster(Image.open(capture(dir80, v)).convert("RGB"), LARGEUR_VUE)
        lignes.append((v, a, b))

    # Cartes : même facteur pour les deux (même taille d'entrée, même largeur de sortie) → même échelle.
    facteur = LARGEUR_VUE / c100.width
    k100 = ajuster(c100, LARGEUR_VUE)
    k80 = ajuster(c80, LARGEUR_VUE)

    h_leg = 34
    hauteur = MARGE + 44
    for _, a, b in lignes:
        hauteur += h_leg + (26 if _ in NOTES else 0) + max(a.height, b.height) + MARGE
    hauteur += h_leg + 30 + k100.height + 30 + MARGE

    planche = Image.new("RGB", (largeur, hauteur), FOND)
    d = ImageDraw.Draw(planche)
    d.text((MARGE, MARGE), "Cité impériale : 100 % (gauche) / 80 % (droite)", fill=TEXTE, font=f_titre)
    y = MARGE + 44
    x_g, x_d = MARGE, MARGE + LARGEUR_VUE + GOUTTIERE
    for v, a, b in lignes:
        d.text((x_g, y), LEGENDES.get(v, v), fill=TEXTE, font=f_leg)
        y += h_leg
        if v in NOTES:
            d.text((x_g, y - 6), NOTES[v], fill=NOTE, font=f_note)
            y += 26
        planche.paste(a, (x_g, y))
        planche.paste(b, (x_d, y))
        d.text((x_g + 8, y + 6), "100 %", fill=TEXTE, font=f_leg, stroke_width=2, stroke_fill=(0, 0, 0))
        d.text((x_d + 8, y + 6), "80 %", fill=TEXTE, font=f_leg, stroke_width=2, stroke_fill=(0, 0, 0))
        y += max(a.height, b.height) + MARGE

    d.text((x_g, y), "Vue du ciel, même cadre et même échelle (contour pointillé : enceinte 100 %)",
           fill=TEXTE, font=f_leg)
    y += h_leg
    d.text((x_g, y), "100 %", fill=TEXTE, font=f_leg)
    d.text((x_d, y), "80 %", fill=TEXTE, font=f_leg)
    y += 30
    planche.paste(k100, (x_g, y))
    planche.paste(k80, (x_d, y))

    x0, _, z0, _ = cadre
    sommets = [(x_d + (px - x0) * facteur, y + (pz - z0) * facteur) for px, pz in HEXAGONE_100]
    for i in range(len(sommets)):
        pointille(d, sommets[i], sommets[(i + 1) % len(sommets)], POINTILLE)
    for xb in (x_g, x_d):
        barre_echelle(d, xb + 14, y + k100.height - 14, facteur, f_note)

    if sortie.lower().endswith((".jpg", ".jpeg")):
        planche.save(sortie, quality=JPEG_QUALITE, optimize=True)
    else:
        planche.save(sortie)
    return sortie, len(vues)


def factice(dossier, tailles_differentes=False):
    """Écrit des captures et des cartes factices puis construit la planche dans dossier/planche.png."""
    ici = os.path.dirname(os.path.abspath(__file__))
    poses = os.path.normpath(os.path.join(ici, "..", "..", "docs", "oneshot", "cite-reduction-poses.txt"))
    vues = vues_du_comparatif(lire_poses(poses))
    d100, d80 = os.path.join(dossier, "v100"), os.path.join(dossier, "v80")
    os.makedirs(d100, exist_ok=True)
    os.makedirs(d80, exist_ok=True)
    fnt = police(40)
    for i, v in enumerate(vues):
        for d, teinte in ((d100, (70, 110, 160)), (d80, (150, 100, 60))):
            img = Image.new("RGB", (854, 480), tuple((c + 9 * i) % 256 for c in teinte))
            ImageDraw.Draw(img).text((30, 200), v, fill=(255, 255, 255), font=fnt)
            img.save(os.path.join(d, v + ".png"))
    x0, x1, z0, z1 = CADRE
    w, h = x1 - x0, z1 - z0
    cartes = []
    for nom, echelle in (("ciel_100.png", 1.0), ("ciel_80.png", 0.89)):
        ww, hh = (w, h) if not (tailles_differentes and nom == "ciel_80.png") else (w - 40, h)
        img = Image.new("RGB", (ww, hh), (60, 120, 50))
        dr = ImageDraw.Draw(img)
        dr.polygon([(px * echelle - x0, pz * (1.0 if pz < 0 else echelle) - z0) for px, pz in HEXAGONE_100],
                   fill=(150, 140, 120), outline=(40, 40, 40))
        chemin = os.path.join(dossier, nom)
        img.save(chemin)
        cartes.append(chemin)
    return construire(poses, d100, d80, cartes[0], cartes[1], os.path.join(dossier, "planche.png"))


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--poses")
    p.add_argument("--dir100")
    p.add_argument("--dir80")
    p.add_argument("--ciel100")
    p.add_argument("--ciel80")
    p.add_argument("--out")
    p.add_argument("--cadre", help="x0,x1,z0,z1 du cadre commun des cartes (défaut : %s)" % ",".join(map(str, CADRE)))
    p.add_argument("--factice", metavar="DOSSIER")
    p.add_argument("--factice-tailles-differentes", action="store_true")
    a = p.parse_args(argv)
    try:
        if a.factice:
            sortie, n = factice(a.factice, a.factice_tailles_differentes)
        else:
            manque = [k for k in ("poses", "dir100", "dir80", "ciel100", "ciel80", "out") if not getattr(a, k)]
            if manque:
                p.error("arguments manquants : " + ", ".join("--" + k for k in manque))
            cadre = tuple(int(v) for v in a.cadre.split(",")) if a.cadre else CADRE
            sortie, n = construire(a.poses, a.dir100, a.dir80, a.ciel100, a.ciel80, a.out, cadre)
    except ErreurPlanche as e:
        print("ERREUR : " + str(e), file=sys.stderr)
        return 1
    print(f"planche écrite : {sortie} ({n} vues + 2 cartes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
