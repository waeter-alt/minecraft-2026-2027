# [claude-build]
"""
souffles_carillon.py - l'enigme du Carillon de la Tour des Souffles (salle 8) : la table du dossier de conception (progression.py),
copiee ici telle quelle. Quatre boutons-carillons (A a D) basculent chacun plusieurs des cinq fanions (du dossier : numerotes de 1 a 5 ;
ici de 0 a 4) ; il faut les cinq au vent. Un appui bascule, deux appuis annulent : la seule combinaison est A, C et D.
"""
FANIONS = 5
BOUTONS = [(0, 3, 4), (0, 1, 2), (1, 3, 4), (2, 3, 4)]          # bouton k : les fanions qu'il bascule (A : 1, 4, 5 au dossier)


def masque(bouton):
    """Les fanions que bascule le bouton, en bits (le fanion 0 est le bit 0)."""
    return sum(1 << f for f in BOUTONS[bouton])


def fanions(appuis):
    """Les fanions au vent apres ces appuis (dans l'ordre que l'on veut, chaque appui bascule)."""
    vent = set()
    for k in appuis:
        vent ^= set(BOUTONS[k])
    return vent


def resoudre():
    """Les ensembles de boutons (appuyes une fois chacun) qui mettent les cinq fanions au vent."""
    n = len(BOUTONS)
    return [tuple(k for k in range(n) if m >> k & 1) for m in range(1 << n)
            if fanions([k for k in range(n) if m >> k & 1]) == set(range(FANIONS))]
