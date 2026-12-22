# [claude-build]
"""
souffles_explications.py - ce que la Tour des Souffles dit et montre au joueur. Luca (10/12) : « les joueurs comprennent quoi faire
uniquement grace aux cinematiques ». Plus de phrase d'objectif ni de sous-titre : chaque etape a sa scene (SCENE_ETAPE, SCENE_FOSSE),
qui va de la cause a la consequence et se rejoue a qui bloque depuis 3 minutes. Un lieu n'a plus que son nom, en titre. Rien dans le chat.
Tout est ici ; souffles_logique*.py n'en fait que des commandes.
"""
# la scene qui montre quoi faire a chaque etape (#etape) ; c'est elle qu'on rejoue a qui bloque. A 25 la Tour est delivree.
SCENE_ETAPE = {
    0: "parvis", 1: "puits", 2: "escalier", 3: "galerie", 4: "anneau", 5: "chambre", 6: "cle_etain", 7: "porte_etain", 8: "citerne",
    9: "fanions", 10: "porte_nid", 11: "galerie_nid", 12: "galerie_nid", 13: "seraphin", 14: "seraphin", 15: "fenetre", 16: "ruban",
    17: "vide_cuivre", 18: "perchoir", 19: "lampes", 20: "lampes", 21: "pennes", 22: "pennes", 23: "roc", 24: "grand_saut",
}
# dans la Fosse aux Rabattants (aile B), par avancement (#progb de 1 a 7) ; 1 et 2 (le couloir lui-meme) n'en ont pas : on y voit seul ou aller
SCENE_FOSSE = {3: "fosse_roue", 4: "fosse_roue", 5: "fosse_roue", 6: "fosse_penne", 7: "lampes"}

# par lieu : son nom, en titre seul (plus de sous-titre : il disait quoi faire)
LIEUX = {
    "parvis": "La Tour des Souffles",
    "puits": "Le fond du Puits",
    "soufflets": "La Tour respire",
    "escalier": "L'escalier est ouvert",
    "galerie": "La Galerie des Girouettes",
    "salle5": "La Salle des Deux Souffles",
    "chambre": "La Chambre des Rotors",
    "cle_etain": "La clé d'étain",
    "porte_etain": "La porte d'étain s'ouvre",
    "citerne": "La Citerne Haute",
    "carillon": "Le Carillon",
    "cle_nid": "La clé du Nid",
    "porte_nid": "La porte du Nid s'ouvre",
    "aire": "L'Aire du Séraphin",
    "seraphin_vaincu": "Le Séraphin est tombé",
    "sanctuaire": "Le Sanctuaire du Nid",
    "paravoile": "La Paravoile",
    "envol": "Le Grand Souffle s'éveille",
    "droite": "Le second couloir",
    "porte_cuivre": "La porte de cuivre s'ouvre",
    "travers": "La Salle des Travers",
    "perchoir": "Le Perchoir",
    "penne_azur": "La penne d'azur",
    "fosse": "La Fosse aux Rabattants",
    "perchoir_fosse": "Le perchoir de la Fosse",
    "corniche_roue": "La corniche de la Roue",
    "roue_maitresse": "La Roue Maîtresse",
    "freins": "Les freins ont cédé",
    "roue_lancee": "La Roue Maîtresse tourne",
    "penne_cuivre": "La penne de cuivre",
    "voliere": "La Volière",
    "perchoir16": "Le second perchoir",
    "courant17": "Un souffle se lève",
    "tour": "Le Paratonnerre",
    "penne_orage": "La penne d'orage",
    "porte_pennes": "La Porte des Trois Pennes s'ouvre",
    "couronne": "La Couronne",
    "roc_vaincu": "Le Roc des Souffles est tombé",
    "lac": "Le Grand Saut",
    "delivree": "La Tour des Souffles est délivrée",
}


def titre(cle):
    """Les commandes qui annoncent un lieu : son nom, seul, et jamais a qui regarde une cinematique (Luca, 12/12)."""
    return ["title @a[tag=!cine] times 10 70 20", f'title @a[tag=!cine] title {{"text":"{LIEUX[cle]}","color":"gold"}}']


def fonctions():
    """{nom de fonction: texte} : une fonction par lieu."""
    return {f"souffles_expl_{cle}": "\n".join([f"# [claude-build] Explication : {LIEUX[cle]}.", *titre(cle)]) + "\n" for cle in LIEUX}
