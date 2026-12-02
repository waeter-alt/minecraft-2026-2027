# [claude-build]
"""
souffles_explications.py - ce que la Tour des Souffles dit au joueur pour qu'il sache toujours POURQUOI il fait ce qu'il fait : l'objectif
du moment (barre d'action : un but, puis la raison), et pour chaque lieu un titre, un sous-titre et une ligne de journal (la discussion de la
Tour avec le joueur). Jamais la solution d'une enigme, jamais de point cardinal : on dit le but, la raison, ce qui a change.
Tout est ici ; souffles_logique*.py n'en fait que des commandes.
"""
# l'objectif du moment, par numero d'etape (#etape) : « but : raison »
ETAPES = (
    "Entre dans la Tour endormie : elle est muette, il faut lui rendre son souffle",                    # 0
    "Les soufflets sont à l'arrêt : rends-leur leur souffle pour ouvrir l'escalier",                    # 1
    "L'escalier est ouvert : monte chercher d'où le vent peut revenir",                                 # 2
    "Remonte la Galerie des Girouettes : la suite de la Tour est au bout",                              # 3
    "Une grille ferme un couloir : trouve ce qui la lève pour continuer",                               # 4
    "Fais tourner les trois rotors : ils gardent une clé",                                              # 5
    "Tu tiens la clé d'étain : elle ouvre une porte tout en bas, aux soufflets",                        # 6
    "La porte d'étain est ouverte : l'escalier monte vers la Citerne Haute",                            # 7
    "Remonte la Citerne Haute : la suite est au bout de l'eau",                                         # 8
    "Cinq fanions sont mous : fais-les tous flotter pour obtenir la clé du Nid",                        # 9
    "Tu tiens la clé du Nid : une porte scellée du Carillon l'attend",                                  # 10
    "La porte du Nid est ouverte : monte, la Bourrasque garde ce qui se cache plus haut",               # 11
    "La Bourrasque garde le Nid : vaincs-la pour que la herse du Sanctuaire se lève",                   # 12
    "La herse est levée : entre au Sanctuaire, un coffre y attend",                                     # 13
    "Ouvre le coffre du Nid : il contient de quoi franchir le vide",                                    # 14
    "Tu as la paravoile : lance-toi par la grande fenêtre, une plateforme éclairée t'attend",           # 15
    "Le Grand Souffle est réveillé : la Tour est ouverte à qui peut voler, la suite arrive",            # 16
)

# par lieu : (titre, sous-titre, ligne de journal)
LIEUX = {
    "parvis": ("La Tour des Souffles", "Elle est muette depuis des siècles",
               "Le vent a quitté la Tour. Entre, et rends-lui son souffle : chaque porte qui s'ouvre te rapproche du sommet."),
    "puits": ("Le fond du Puits", "Des balcons, un grand mât, pas un souffle",
              "Les soufflets de la Tour font respirer tout l'édifice. Tant qu'ils sont à l'arrêt, l'escalier reste fermé : trouve-les."),
    "soufflets": ("La Tour respire", "L'orgue chante, une grille s'ouvre",
                  "Les deux roues ont relancé les soufflets. Derrière la grille, un escalier mène plus haut : c'est la suite."),
    "escalier": ("L'escalier est ouvert", "Il monte vers le premier étage",
                 "La grille s'est levée : l'escalier mène à l'étage où le vent souffle déjà de travers."),
    "galerie": ("La Galerie des Girouettes", "Quatre plateformes, trois vides",
                "Le vent souffle de travers sur la Galerie. Les girouettes et les manches à air disent ce qu'il fait ; les leviers le changent."),
    "salle5": ("La Salle des Deux Souffles", "Deux couloirs, un seul s'ouvre",
               "Un couloir est fermé par une grille, l'autre se perd dans le vide. Il faut trouver ce qui lève la grille."),
    "chambre": ("La Chambre des Rotors", "Rien ne t'attaque ici : réfléchis",
                "Trois rotors dorment au bout du souffle. Tu peux tout déplacer, et un levier remet tout au départ."),
    "cle_etain": ("La clé d'étain", "Elle ouvre une porte, bien plus bas",
                  "Une porte d'étain ferme le rez-de-chaussée de la salle des soufflets. Cette clé est faite pour elle."),
    "porte_etain": ("La porte d'étain s'ouvre", "Un escalier monte vers l'étage 2",
                    "La clé a fait céder la porte. Derrière, un escalier monte jusqu'à la Citerne Haute."),
    "citerne": ("La Citerne Haute", "Un courant qui repousse, une corniche trop haute",
                "Le courant ramène vers le départ tous ceux qui nagent. Au bout de l'eau, une corniche domine la surface de très haut."),
    "carillon": ("Le Carillon", "Cinq fanions, quatre piliers",
                 "Cinq fanions pendent au fond de la salle, mous. Les boutons-carillons des piliers leur rendent le vent, chacun à sa façon."),
    "cle_nid": ("La clé du Nid", "Elle ouvre la porte scellée du Carillon",
                "Les cinq fanions flottent : la salle te donne sa clé. Une porte scellée l'attend, dans cette même salle."),
    "porte_nid": ("La porte du Nid s'ouvre", "Une galerie monte vers l'Aire de la Bourrasque",
                  "La clé a fait céder la porte scellée du Carillon. Derrière, une longue galerie monte jusqu'à l'Aire de la Bourrasque, un esprit du vent."),
    "aire": ("L'Aire de la Bourrasque", "La herse est tombée : il n'y a plus que le combat",
             "Un esprit du vent garde le Nid. Elle n'est pas toujours intouchable : observe-la, et cherche ce qui peut l'atteindre."),
    "bourrasque_vaincue": ("La Bourrasque est vaincue", "Le vent tombe, la herse du Sanctuaire se lève",
                           "Trois coffres sont apparus dans l'Aire. Le chemin vers le Sanctuaire du Nid est libre."),
    "sanctuaire": ("Le Sanctuaire du Nid", "Le calme après le vent",
                   "Un coffre repose dans le nid. Ce qu'il contient permet de franchir ce qui était infranchissable. Une grande fenêtre s'ouvre sur le puits."),
    "paravoile": ("La Paravoile", "Saute, puis ouvre-la en l'air",
                  "Avec la paravoile tu planes au-dessus du vide : saute, puis appuie sur Espace en l'air. Une plateforme éclairée t'attend de l'autre côté du puits, plus bas."),
    "envol": ("Le Grand Souffle s'éveille", "Les quatre courants du mât se lèvent",
              "Les vents du puits montent de nouveau, un étage à la fois. Avec la paravoile, ce qui était fermé peut s'ouvrir : la suite arrive."),
}


def titre(cle):
    """Les commandes qui annoncent un lieu : titre, sous-titre (d'abord : il s'affiche avec le titre), ligne de journal."""
    t, s, j = LIEUX[cle]
    return ["title @a times 10 70 20", f'title @a subtitle {{"text":"{s}","color":"gray"}}', f'title @a title {{"text":"{t}","color":"gold"}}',
            f'tellraw @a [{{"text":"Journal de la Tour  ","color":"dark_gray"}},{{"text":"{j}","color":"white"}}]']


def fonctions():
    """{nom de fonction: texte} : une fonction par lieu."""
    return {f"souffles_expl_{cle}": "\n".join([f"# [claude-build] Explication : {LIEUX[cle][0]}.", *titre(cle)]) + "\n" for cle in LIEUX}
