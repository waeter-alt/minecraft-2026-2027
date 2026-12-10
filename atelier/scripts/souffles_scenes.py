# [claude-build]
"""
souffles_scenes.py - les scenes qui font comprendre quoi faire, une par etape (Luca, 10/12 : « les joueurs comprennent quoi faire
uniquement grace aux cinematiques »). Chacune est un travelling droit qui ne tourne jamais : elle part de la cause et file vers ce qu'il
faut atteindre, en le regardant ; une lueur s'y allume a mi-chemin. Aucune ne change le monde : le declencheur le fait, la scene le montre.
Les departs ont ete cherches bloc par bloc (aucun mur traverse, la cible toujours en vue, jamais face au nord ou l'angle saute).

SCENES : {nom: (cible, depart, centre, rayon)} en coordonnees du gabarit ; centre et rayon : qui regarde quand l'etape la lance.
LANCEES : {fonction qui fait avancer l'etape: scene}. ENCHAINEES : {fonction: (scene, delai en ticks)} : la consequence apres la cause.
"""
DUREE = 120
RESTE = 0.4                                 # la camera s'arrete a 40 % de sa distance de depart : la cible remplit l'image sans la toucher

SCENES = {
    # la grille du couloir est fermee : l'anneau, au mur, la leve
    "anneau": ((4.5, 40.5, -70.5), (8.6, 43.9, -64.5), (-8, 37, -60), 30),
    # la Chambre : les trois rotors
    "chambre": ((48.0, 38.0, -70.0), (35.8, 40.4, -63.5), (48, 37, -67), 20),
    # la cle d'etain : sa porte, tout en bas aux soufflets
    "cle_etain": ((-29.5, 22.0, 18.5), (-47.1, 31.3, 9.1), (48, 37, -67), 20),
    # la porte d'etain ouverte : l'escalier mene a la Citerne Haute
    "porte_etain": ((-37.5, 54.0, 27.5), (-43.9, 55.4, 22.9), (-30, 21, 18), 20),
    # le Carillon : les piliers, puis les fanions mous
    "fanions": ((-55.5, 55.0, 80.5), (-47.7, 58.1, 64.6), (-56, 52, 69), 30),
    # la cle du Nid : la porte scellee du Carillon
    "porte_nid": ((-35.5, 52.0, 69.5), (-57.4, 53.9, 71.0), (-56, 52, 69), 30),
    # la porte du Nid ouverte : la galerie monte jusqu'a l'Aire
    "galerie_nid": ((-8.0, 68.5, 59.5), (-27.3, 66.4, 73.6), (-36, 51, 69), 25),
    # la paravoile prise : de la grande fenetre, la plateforme eclairee de l'autre cote du vide
    "fenetre": ((16.0, 56.0, 1.0), (-15.8, 68.3, -10.6), (-39, 67, 0), 25),
    # le Grand Souffle leve : le ruban d'air du couloir
    "ruban": ((13.0, 38.5, -53.0), (-6.9, 47.8, -51.6), (16, 55, 1), 20),
    # la porte de cuivre ouverte : le sol manque, le perchoir est de l'autre cote
    "vide_cuivre": ((84.5, 31.0, -52.5), (66.9, 41.1, -39.7), (43, 40, -53), 20),
    # le Perchoir : le piedestal et sa penne
    "perchoir": ((79.5, 21.5, 8.5), (73.6, 24.9, 4.2), (76, 21, 6), 20),
    # les trois lampes du Puits : celles qui restent eteintes disent ce qu'il manque (rediffusion seulement)
    "lampes": ((-14.5, 90.5, -10.5), (-2.4, 86.7, 7.5), (0, 21, 0), 40),
    # le Roc tombe : du bord de la Couronne, la cloche sur la rive, tout en bas
    "grand_saut": ((36.5, 29.5, 43.5), (24.4, 102.9, 59.0), (0, 101, 58), 40),
    # la Fosse : le perchoir au-dela des courants qui s'abattent
    "fosse_perchoir": ((-86.5, 24.0, 6.5), (-58.3, 34.3, 6.5), (-60, 34, 6), 30),
    # du perchoir : la corniche au-dela du bassin
    "fosse_corniche": ((-132.0, 24.0, 6.5), (-96.1, 27.1, 6.5), (-86, 24, 6), 20),
    # sous la corniche : la roue retenue dans la salle noyee
    "fosse_roue": ((-139.5, 14.5, 6.5), (-129.1, 20.5, 6.5), (-132, 24, 6), 20),
    # la roue tourne : la penne de cuivre luit sur la corniche
    "fosse_penne": ((-133.5, 24.0, 10.5), (-139.4, 27.4, 6.2), (-132, 20, 6), 25),
}
LANCEES = {
    "souffles_salle5_atteinte": "anneau", "souffles_chambre_atteinte": "chambre", "souffles_porte_etain": "porte_etain",
    "souffles_carillon_atteint": "fanions", "souffles_porte_nid": "galerie_nid", "souffles_paravoile_prise": "fenetre",
    "souffles_porte_cuivre": "vide_cuivre", "souffles_perchoir13_atteint": "perchoir", "souffles_roc_mort": "grand_saut",
    "souffles_fosse_atteinte": "fosse_perchoir", "souffles_perchoir_fosse_atteint": "fosse_corniche",
    "souffles_corniche_roue_atteinte": "fosse_roue", "souffles_roue_lancee": "fosse_penne",
}
ENCHAINEES = {"souffles_rotors_reussi": ("cle_etain", 125), "souffles_carillon_reussi": ("porte_nid", 125), "souffles_envol_atteint": ("ruban", 165)}


def scenes(scene, note, origine):
    """{nom: scene} pour souffles_logique._cinematiques : quelques notes, et une lueur sur la cible a mi-chemin."""
    def lueur(c):
        x, y, z = (c[i] + origine[i] for i in range(3))
        return f"particle minecraft:end_rod {x:.2f} {y:.2f} {z:.2f} 0.3 0.4 0.3 0.02 30"

    return {nom: scene(cible, depart, RESTE, DUREE, centre, rayon,
                       {6: [note("chime", 0.8)], 50: [note("chime", 1.0), lueur(cible)], 90: [note("chime", 1.2), lueur(cible)]})
            for nom, (cible, depart, centre, rayon) in SCENES.items()}


def lancer(nom):
    """Les lignes qui lancent une scene si aucune autre ne joue (une rediffusion en cours est coupee avant : voir souffles_logique)."""
    return ["scoreboard players operation #libre cine = #t cine", f"execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_{nom}"]
