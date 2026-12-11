# [claude-build]
"""
souffles_rotors.py - l'enigme des rotors de la Tour des Souffles (salle 6) : la grille du dossier de conception (progression.py, figure 6),
copiee ici telle quelle, son souffle et sa solution. Cases de 2 blocs : x vers la droite des plans (l'est), z vers le bas (le sud) ; les
directions sont celles du dossier : h (haut, le nord), d (droite, l'est), b (bas, le sud), g (gauche, l'ouest).
Un souffle entre par la source, va tout droit, est renvoye par chaque deflecteur dans le sens de sa fleche, traverse les rotors sans
s'arreter, et s'arrete a un mur ou au bord de la grille. Reussite : les trois rotors sont traverses.
"""
from itertools import product

DIRS = {"h": (0, -1), "d": (1, 0), "b": (0, 1), "g": (-1, 0)}
FACINGS = {"h": "north", "d": "east", "b": "south", "g": "west"}
TAILLE = (9, 7)
SOURCE = ((0, 3), "d")
ROTORS = [(3, 1), (5, 0), (4, 5)]
DEFLECTEURS = [(3, 3), (3, 0), (7, 0), (7, 5), (6, 3)]            # A a E
MURS = [(6, 1), (2, 5), (8, 3), (1, 1), (1, 5)]
DEPART = ("d", "g", "b", "h", "h")                                # le reglage de depart : il ne gagne pas


def souffle_dirige(orient):
    """Les cases que traverse le souffle, chacune avec le sens dans lequel il la quitte, pour les orientations `orient` des cinq
    deflecteurs (dans l'ordre A a E)."""
    (x, y), d = SOURCE
    chemin, vus = [], set()
    while 0 <= x < TAILLE[0] and 0 <= y < TAILLE[1] and (x, y) not in MURS:
        if (x, y) in DEFLECTEURS:
            d = orient[DEFLECTEURS.index((x, y))]
        if (x, y, d) in vus:
            break
        vus.add((x, y, d))
        chemin.append(((x, y), d))
        x, y = x + DIRS[d][0], y + DIRS[d][1]
    return chemin


def souffle(orient):
    """Les cases que traverse le souffle, pour les orientations `orient` des cinq deflecteurs (dans l'ordre A a E)."""
    return [case for case, _ in souffle_dirige(orient)]


def tous_tournent(orient):
    chemin = souffle(orient)
    return all(r in chemin for r in ROTORS)


def resoudre():
    """Les reglages gagnants, avec « · » pour un deflecteur hors du chemin (son sens est alors indifferent)."""
    sols = []
    for o in product("hdbg", repeat=len(DEFLECTEURS)):
        chemin = souffle(o)
        if all(r in chemin for r in ROTORS):
            utiles = tuple(o[i] if DEFLECTEURS[i] in chemin else "·" for i in range(len(o)))
            if utiles not in sols:
                sols.append(utiles)
    return sols
