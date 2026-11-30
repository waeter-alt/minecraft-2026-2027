# [claude-build] Les portes et barrages du Donjon de la Station, modeles Blockbench « Java Block » : PLUS AUCUNE grille de bloc vanilla.
#   vanne_station   : la vanne de la Station (une grille a lames dans un cadre de cuivre riveté, d'un bord a l'autre de la case) : ferme les bouches de la Cuve, les jets, les colonnes ;
#                     le datapack la retire (setblock) pour ouvrir. Posee dans le plan x (axis=x) ou z (axis=z) ; la ou la porte tourne (mur courbe, coin de cage),
#                     vanne_station_poteau (le montant d'angle) et un vanne_station_bras (demi-grille) vers chaque voisine.
#   plaque_station(_enfoncee) : la plaque lestee, une seule piece en tronc de pyramide sur un socle a frise, un embleme original au sommet (goutte et chevrons) ; seul un joueur leste
#                     (Cape lestee, « bottes lourdes ») l'enfonce : elle s'abaisse et son embleme s'allume ;
#   echelle_station : l'echelle de service de la Grande Cuve (climbable, gardant l'eau) ;
#   planche_station : un barrage de planches clouees en travers d'un passage, que la cape lestee brise d'un coup de tourbillon (tag donjon:cassable).
# Meme fabrique que vestiaire_3d.py (station_decor_3d.py : cubes coupes aux multiples de 16, UV par projection, avant au NORD).
# Ecrit atelier/modeles/station/<bloc>.bbmodel et les textures dans assets/donjon/textures/block/station/. Ensuite :
#   bash atelier/scripts/station_decor_modeles.sh <python>
# Une fois retouches dans Blockbench, les .bbmodel sont la source : ne plus relancer ce script.
import json
import math
import random
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from station_decor_3d import SORTIE, TEXTURES, Modele, bbmodel, bruit, rivets, textures as textures_de_base  # noqa: E402


def textures():
    t = {k: v for k, v in textures_de_base().items() if k in ("cuivre", "cuivre_rivets", "fonte", "fonte_rivets", "laiton")}
    bois = Image.new("RGBA", (16, 16))
    a = random.Random(31)
    for y in range(16):
        for x in range(16):
            veine = 0.5 + 0.5 * math.sin(y * 0.8 + 1.6 * math.sin(x * 0.45))
            c = (int(120 - 26 * veine), int(86 - 20 * veine), int(52 - 14 * veine))
            if a.random() < 0.07:
                c = (78, 54, 32)
            if y % 8 == 0:
                c = (58, 40, 24)                                                        # le joint entre deux planches
            bois.putpixel((x, y), c + (255,))
    t["planche_bois"] = bois
    t["planche_bout"] = bruit([(150, 112, 70), (134, 98, 58), (170, 128, 84)], [4, 4, 2], 33)
    t["clou"] = bruit([(150, 150, 156), (110, 110, 118), (190, 190, 196)], [4, 3, 1], 34)
    t["plaque_bronze"] = bruit([(168, 120, 44), (190, 142, 54), (212, 166, 68), (140, 98, 36), (96, 128, 96)], [6, 6, 3, 2, 0.4], 41)
    t["plaque_frise"] = frise()
    t["plaque_embleme"] = embleme(False)
    t["plaque_embleme_actif"] = embleme(True)
    return t


def frise():
    """Le socle de la plaque : une frise de petits flots carres, or sur bronze sombre (16 x 16, a carreler)."""
    img = Image.new("RGBA", (16, 16), (74, 52, 22, 255))
    motif = ("11111110", "10000010", "10111010", "10101010", "10100010", "10111110", "10000000", "11111111")
    for y in range(16):
        for x in range(16):
            if motif[y % 8][x % 8] == "1":
                img.putpixel((x, y), (226, 182, 76, 255) if (x + y) % 5 else (246, 212, 120, 255))
    return img


def embleme(actif):
    """Le dessus de la plaque : une goutte d'eau sur deux chevrons vers le bas (« du poids ici »), grave dans le bronze ; il s'illumine bleu-vert quand la plaque est enfoncee."""
    fond = (232, 188, 74) if not actif else (150, 128, 66)
    trait = (30, 22, 12) if not actif else (120, 255, 236)
    img = Image.new("RGBA", (16, 16))
    a = random.Random(43)
    for y in range(16):
        for x in range(16):
            v = a.randint(-9, 9)
            bord = x in (0, 15) or y in (0, 15)
            img.putpixel((x, y), (250, 220, 130, 255) if bord else (fond[0] + v, fond[1] + v, fond[2] + v // 2, 255))
    dessin = ("................",
              "................",
              ".......##.......",
              "......####......",
              ".....######.....",
              "....########....",
              "....########....",
              ".....######.....",
              "................",
              "..##........##..",
              "...###....###...",
              ".....######.....",
              "..##...##...##..",
              "...###....###...",
              ".....######.....",
              "................")
    for y, ligne in enumerate(dessin):
        for x, c in enumerate(ligne):
            if c == "#":
                img.putpixel((x, y), trait + (255,))
    return img


def vanne():
    m = Modele("vanne_station")
    z0, z1 = 5.5, 10.5
    m.cube("cadre_haut", (0, 13, z0), (16, 16, z1), "cuivre_rivets")
    m.cube("cadre_bas", (0, 0, z0), (16, 3, z1), "cuivre_rivets")
    m.cube("montant_g", (0, 3, z0), (2.5, 13, z1), "cuivre")
    m.cube("montant_d", (13.5, 3, z0), (16, 13, z1), "cuivre")
    for k, x in enumerate((3.75, 7.25, 10.75)):                                         # les lames verticales de la grille
        m.cube(f"lame{k}", (x, 3, 7), (x + 1.5, 13, 9), "fonte")
    for k, y in enumerate((5, 9.5)):                                                    # les traverses
        m.cube(f"traverse{k}", (2.5, y, 7.5), (13.5, y + 1.5, 8.5), "fonte_rivets")
    m.cube("axe", (7, 13, 7), (9, 16.5, 9), "laiton")                                   # l'axe de levage, qui depasse en haut
    m.cube("oeil", (6, 15.5, 6.5), (10, 17, 9.5), "laiton")
    for k, (x, y) in enumerate(((1, 1.5), (15, 1.5), (1, 14.5), (15, 14.5))):
        m.cube(f"boulon{k}", (x - 0.6, y - 0.6, z0 - 0.4), (x + 0.6, y + 0.6, z0), "laiton")
    return m


def vanne_poteau():
    """Le montant d'angle : la ou la porte tourne, un poteau de cuivre rivete a deux colliers de laiton, au centre de la case."""
    m = Modele("vanne_station_poteau")
    m.cube("montant", (5.5, 0, 5.5), (10.5, 16, 10.5), "cuivre_rivets")
    for k, y in enumerate((3, 11.5)):
        m.cube(f"collier{k}", (5, y, 5), (11, y + 1.5, 11), "laiton")
    return m


def vanne_bras():
    """La demi-grille qui part du montant d'angle vers une face de la case (ici le NORD ; les etats du bloc la tournent) : cadre haut et bas, montant au raccord, une lame."""
    m = Modele("vanne_station_bras")
    m.cube("cadre_haut", (5.5, 13, 0), (10.5, 16, 5.5), "cuivre_rivets", sans=("south",))
    m.cube("cadre_bas", (5.5, 0, 0), (10.5, 3, 5.5), "cuivre_rivets", sans=("south",))
    m.cube("montant", (5.5, 3, 0), (10.5, 13, 2.5), "cuivre")
    m.cube("lame", (7, 3, 3.25), (9, 13, 4.75), "fonte")
    for k, y in enumerate((5, 9.5)):
        m.cube(f"traverse{k}", (7.5, y, 2.5), (8.5, y + 1.5, 5.5), "fonte_rivets", sans=("south",))
    return m


def echelle():
    """L'echelle de service (pour remonter la Grande Cuve) : deux montants de cuivre, quatre barreaux de laiton par case, des pattes de fonte vissees au mur (au SUD) ; elle se
    repete d'une case a l'autre."""
    m = Modele("echelle_station")
    for k, x in enumerate((1.5, 12.5)):
        m.cube(f"montant{k}", (x, 0, 13), (x + 2, 16, 15), "cuivre")
        m.cube(f"patte{k}", (x + 0.5, 7, 15), (x + 1.5, 9, 15.5), "fonte", sans=("south",))
        m.cube(f"platine{k}", (x - 0.5, 6.5, 15.5), (x + 2.5, 9.5, 16), "fonte_rivets")
    for k, y in enumerate((1.25, 5.25, 9.25, 13.25)):
        m.cube(f"barreau{k}", (3.5, y, 13.25), (12.5, y + 1.5, 14.75), "laiton", sans=("east", "west"))
    return m


def _plaque(nom, marches, haut):
    """Une plaque lestee, d'un seul tenant (elle deborde de 3 unites autour de sa case) : le socle a frise, `marches` degres de 1 unite qui font les flancs en pente,
    et le plateau grave au sommet (`haut` : sa texture)."""
    m = Modele(nom)
    m.cube("socle", (-3, 0, -3), (19, 1, 19), "plaque_frise")
    for k in range(marches - 1):
        r = -1 + k
        m.cube(f"flanc{k}", (r, 1 + k, r), (16 - r, 2 + k, 16 - r), "plaque_bronze")
    r = -1 + marches - 1
    nom_haut = "lueur_embleme" if haut.endswith("_actif") else "plateau"
    m.cube(nom_haut, (r, marches, r), (16 - r, marches + 1, 16 - r), "plaque_bronze", faces={"up": (haut, "plein")})
    return m


def plaque():
    return _plaque("plaque_station", 6, "plaque_embleme")


def plaque_enfoncee():
    return _plaque("plaque_station_enfoncee", 2, "plaque_embleme_actif")


def planche():
    m = Modele("planche_station")
    m.cube("poteau_g", (1.5, 0, 5.5), (4.5, 16, 8.5), "planche_bois", faces={"up": "planche_bout", "down": "planche_bout"})
    m.cube("poteau_d", (11.5, 0, 7.5), (14.5, 16, 10.5), "planche_bois", faces={"up": "planche_bout", "down": "planche_bout"})
    for k, (x0, x1, y0, y1, z0, z1) in enumerate(((0, 15, 0.5, 4, 8.5, 10.5), (1, 16, 4.5, 8, 5.5, 7.5), (0, 14, 8.5, 12, 8.5, 10.5), (2, 16, 12.5, 16, 5.5, 7.5))):
        m.cube(f"planche{k}", (x0, y0, z0), (x1, y1, z1), "planche_bois", faces={"east": "planche_bout", "west": "planche_bout"})
    for k, (x, y, z) in enumerate(((3, 2.2, 10.5), (9, 2.2, 10.5), (7, 6.2, 5.5), (13, 6.2, 5.5), (4, 10.2, 10.5), (10, 10.2, 10.5), (8, 14.2, 5.5))):
        m.cube(f"clou{k}", (x - 0.5, y - 0.5, z - (0.4 if z > 8 else 0)), (x + 0.5, y + 0.5, z + (0 if z > 8 else 0.4)), "clou")
    return m


def main():
    tex = textures()
    for nom in ("planche_bois", "planche_bout", "clou", "plaque_bronze", "plaque_frise", "plaque_embleme", "plaque_embleme_actif"):
        tex[nom].save(TEXTURES / f"{nom}.png")
    for fabrique in (vanne, vanne_poteau, vanne_bras, echelle, planche, plaque, plaque_enfoncee):
        m = fabrique()
        (SORTIE / f"{m.nom}.bbmodel").write_text(json.dumps(bbmodel(m, tex), indent=1) + "\n", encoding="utf-8")
        print(m.nom, len(m.cubes), "cubes")


if __name__ == "__main__":
    main()
