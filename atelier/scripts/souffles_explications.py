# [claude-build]
"""
souffles_explications.py - ce que la Tour des Souffles dit au joueur pour qu'il sache toujours POURQUOI il fait ce qu'il fait : l'objectif
du moment (barre d'action : un but, puis la raison), et pour chaque lieu un titre et un sous-titre. Rien dans le chat : Luca (2/12) ne veut
pas de lignes qui s'empilent. Jamais la solution d'une enigme, jamais de point cardinal : on dit le but, la raison, ce qui a change.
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
    "Un ruban d'air s'est levé : le couloir de la salle des Deux Souffles se franchit en vol",          # 16
    "La porte de cuivre est ouverte : plus loin, le sol manque, il faudra voler",                       # 17
    "Une penne repose sur son piédestal : prends-la, elle réveille quelque chose",                      # 18
    "La lampe d'azur est allumée : deux autres attendent, ailleurs dans la Tour",                       # 19
    "Deux lampes sont allumées : la dernière attend, ailleurs dans la Tour",                            # 20
    "Les trois lampes brillent : la Porte des Trois Pennes s'ouvre, sur le perron",                    # 21
    "La porte est ouverte : monte vers la Couronne",                                                    # 22
    "La Couronne : le Séraphin retient le vent, abats-le",                                              # 23
    "Le Séraphin est tombé : le Grand Saut t'attend au bord de la Couronne",                            # 24
    "La Tour des Souffles est délivrée : le vent y chante de nouveau",                                  # 25
)

# l'objectif dans la Fosse aux Rabattants (aile B), par avancement (#progb de 1 a 7) : il remplace l'objectif ci-dessus tant qu'on y est
ETAPES_B = (
    "La Fosse aux Rabattants : trois courants s'abattent, un perchoir t'attend au-delà",                 # 1
    "Un bassin, puis un vide plus large : une corniche t'attend au-delà",                               # 2
    "Une salle noyée s'ouvre sous la corniche : une roue y est retenue",                                # 3
    "La Roue Maîtresse est retenue : libère-la, l'eau cessera de te repousser",                         # 4
    "Les freins ont cédé : la roue n'attend plus qu'un nouvel élan pour tourner",                       # 5
    "La roue tourne et l'eau s'apaise : une penne de cuivre luit sur la corniche",                      # 6
    "La lampe de cuivre est allumée : d'autres attendent, ailleurs dans la Tour",                       # 7
)

# par lieu : (titre, sous-titre)
LIEUX = {
    "parvis": ("La Tour des Souffles", "Elle est muette depuis des siècles"),
    "puits": ("Le fond du Puits", "Des balcons, un grand mât, pas un souffle"),
    "soufflets": ("La Tour respire", "L'orgue chante, une grille s'ouvre"),
    "escalier": ("L'escalier est ouvert", "Il monte vers le premier étage"),
    "galerie": ("La Galerie des Girouettes", "Quatre plateformes, trois vides"),
    "salle5": ("La Salle des Deux Souffles", "Deux couloirs, un seul s'ouvre"),
    "chambre": ("La Chambre des Rotors", "Rien ne t'attaque ici : réfléchis"),
    "cle_etain": ("La clé d'étain", "Elle ouvre une porte, bien plus bas"),
    "porte_etain": ("La porte d'étain s'ouvre", "Un escalier monte vers l'étage 2"),
    "citerne": ("La Citerne Haute", "Un courant qui repousse, une corniche trop haute"),
    "carillon": ("Le Carillon", "Cinq fanions, quatre piliers"),
    "cle_nid": ("La clé du Nid", "Elle ouvre la porte scellée du Carillon"),
    "porte_nid": ("La porte du Nid s'ouvre", "Une galerie monte vers l'Aire de la Bourrasque"),
    "aire": ("L'Aire de la Bourrasque", "La herse est tombée : il n'y a plus que le combat"),
    "bourrasque_vaincue": ("La Bourrasque est vaincue", "Le vent tombe, la herse du Sanctuaire se lève"),
    "sanctuaire": ("Le Sanctuaire du Nid", "Le calme après le vent"),
    "paravoile": ("La Paravoile", "Saute, puis ouvre-la en l'air"),
    "envol": ("Le Grand Souffle s'éveille", "Les quatre courants du mât se lèvent"),
    "droite": ("Le second couloir", "Un ruban d'air s'est levé au milieu du vide"),
    "porte_cuivre": ("La porte de cuivre s'ouvre", "Au-delà, le sol manque"),
    "travers": ("La Salle des Travers", "Le vent n'y souffle pas droit"),
    "perchoir": ("Le Perchoir", "Un piédestal, une penne"),
    "penne_azur": ("La penne d'azur", "Quelque part, une lampe s'allume"),
    "fosse": ("La Fosse aux Rabattants", "Trois courants s'abattent, puis se taisent"),
    "perchoir_fosse": ("Le perchoir de la Fosse", "Un bassin, puis un autre vide"),
    "corniche_roue": ("La corniche de la Roue", "Dessous, une salle noyée"),
    "roue_maitresse": ("La Roue Maîtresse", "Elle est retenue, et l'eau te repousse"),
    "freins": ("Les freins ont cédé", "Elle n'attend plus qu'un élan"),
    "roue_lancee": ("La Roue Maîtresse tourne", "L'eau s'apaise, un éclat brille en haut"),
    "penne_cuivre": ("La penne de cuivre", "Quelque part, une lampe s'allume"),
    "voliere": ("La Volière", "Un vide, et un perchoir plus haut que toi"),
    "perchoir16": ("Le second perchoir", "Une passerelle repart d'ici"),
    "courant17": ("Un souffle se lève", "Au-dessus du gouffre, l'air monte"),
    "tour": ("Le Paratonnerre", "L'orage gronde, une penne luit"),
    "penne_orage": ("La penne d'orage", "Quelque part, une lampe s'allume"),
    "porte_pennes": ("La Porte des Trois Pennes s'ouvre", "Un escalier monte vers le ciel"),
    "couronne": ("La Couronne", "Le Séraphin retient le vent"),
    "seraphin_vaincu": ("Le Séraphin est tombé", "Au bord, le garde-corps s'ouvre : le Grand Saut"),
    "lac": ("Le Grand Saut", "Une cloche attend sur la rive"),
    "delivree": ("La Tour des Souffles est délivrée", "Le vent y chante de nouveau"),
}


def titre(cle):
    """Les commandes qui annoncent un lieu : titre et sous-titre (d'abord : il s'affiche avec le titre)."""
    t, s = LIEUX[cle]
    return ["title @a times 10 70 20", f'title @a subtitle {{"text":"{s}","color":"gray"}}', f'title @a title {{"text":"{t}","color":"gold"}}']


def fonctions():
    """{nom de fonction: texte} : une fonction par lieu."""
    return {f"souffles_expl_{cle}": "\n".join([f"# [claude-build] Explication : {LIEUX[cle][0]}.", *titre(cle)]) + "\n" for cle in LIEUX}
