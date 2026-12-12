"""Les scènes de la Station refaite : une par étape, sans aucun texte, et la liste de tout ce qui disparaît.

    python scenes.py     (affiche l'inventaire des textes du générateur actuel et la scène qui remplace chacun)
Les trajets de caméra se décrivent par les lieux, jamais par une direction. Aucun mot de ces scènes ne s'affiche en jeu :
c'est la description pour le dossier et pour qui construira les caméras.
"""
import re
import sys
from pathlib import Path

sys.dont_write_bytecode = True
ICI = Path(__file__).resolve().parent
SCRIPTS = ICI.parents[2] / "scripts"

ETAPES = ["depart", "volant_1", "volant_2", "volant_3", "cape", "levier_sas", "mise_en_eau", "bouches", "plaques_b", "valves_c",
          "scaphandrier", "pompe_1", "pompe_2", "pompe_3", "poste", "bonde", "leviathan", "sortie"]

# déclencheur, trajet de la caméra, ce qu'elle montre, ce que le joueur doit en tirer, existe (une scène actuelle retouchée) ou non (nouvelle).
# Établi d'après le générateur (atelier/scripts/donjon_station.py, station_acte1.py, station_logique.py), pas d'après la fiche
# donjon_station.md, qui décrit encore le secteur C, le Vestiaire et la Cheminée d'avant le 25/11.
SCENES = {
    "depart": {"declencheur": "Le joueur pose le pied au bas de l'escalier, dans le Hall.",
               "camera": "Elle s'élève au-dessus des bassins vides, passe au ras de la tour des plongeoirs, longe le bassin de 50 m, "
                         "monte le long de la tour du toboggan, puis revient sur la porte fermée du Vestiaire et ses trois voyants éteints au-dessus.",
               "montre": "Les trois volants (rouge en haut du plongeoir, jaune au bout du bassin, bleu au sommet du toboggan) et la porte du Vestiaire.",
               "comprendre": "Trois volants à tourner, dans l'ordre qu'on veut, pour ouvrir le Vestiaire ; deux se gagnent en hauteur, au grappin.",
               "existe": False},
    "volant_1": {"declencheur": "Le volant rouge du plongeoir a tourné.",
                 "camera": "Courte : elle suit le trait de lumière qui part du volant jusqu'à son voyant, au-dessus de la porte du Vestiaire.",
                 "montre": "Le voyant rouge allumé ; ceux qui restent éteints.",
                 "comprendre": "Ce volant compte ; la porte attend les trois voyants.", "existe": False},
    "volant_2": {"declencheur": "Le volant jaune du bassin de 50 m a tourné (les baigneurs noyés abattus).",
                 "camera": "Courte : le trait de lumière, du bout du bassin jusqu'au voyant jaune.",
                 "montre": "Le voyant jaune allumé ; ceux qui restent éteints.", "comprendre": "Ce volant compte aussi.", "existe": False},
    "volant_3": {"declencheur": "Le volant bleu du toboggan a tourné.",
                 "camera": "Courte : le trait de lumière, du sommet du toboggan jusqu'au voyant bleu.",
                 "montre": "Le voyant bleu allumé ; ceux qui restent éteints.", "comprendre": "Ce volant compte aussi.", "existe": False},
    "cape": {"declencheur": "Le troisième voyant allumé (enchaîne sur la scène de son volant).",
             "camera": "La porte du Vestiaire monte ; la caméra entre, longe les cabines et s'arrête sur la cabine orange où pend la Cape lestée.",
             "montre": "La porte ouverte et la cabine de la cape.",
             "comprendre": "La cape se trouve dans cette cabine.", "existe": False},
    "levier_sas": {"declencheur": "La cape prise (un levier apparaît alors au mur du Vestiaire).",
                   "camera": "Du joueur au levier qui vient d'apparaître, puis le long du couloir jusqu'à la grande porte du Sas, fermée.",
                   "montre": "Le levier, et la porte qu'il commande.", "comprendre": "Ce levier ouvre le Sas.", "existe": False},
    "mise_en_eau": {"declencheur": "Le levier du Sas tiré (scène actuelle du Sas), puis le premier pas sur la Coursive (par le Sas ou par le Drain).",
                    "camera": "La porte du Sas monte. Sur la Coursive, elle plonge au fond sec de la Cuve, puis remonte lentement avec l'eau, "
                              "jusqu'à la surface, au niveau des trois bouches.",
                    "montre": "La Cuve qui se remplit ; les trois bouches juste sous la surface.",
                    "comprendre": "La Cuve se nage ; les bouches sont la suite.", "existe": True},
    "bouches": {"declencheur": "La fin de la mise en eau (enchaîne sur la scène précédente).",
                "camera": "Sous l'eau, elle passe d'une bouche à l'autre ; les barreaux de chacune tombent au passage.",
                "montre": "Les trois bouches ouvertes, chacune avec sa station de pompage éteinte au-dessus, sur la Coursive.",
                "comprendre": "Trois secteurs, trois pompes à remettre en marche, dans l'ordre qu'on veut.", "existe": False},
    "plaques_b": {"declencheur": "Chaque plaque lestée de la salle des chaudières.",
                  "camera": "De la plaque où se tient le joueur jusqu'à la cage qui s'ouvre (plaque 1 et 2), puis jusqu'à la colonne de bulles "
                            "qui monte vers la halle haute (plaque 3).",
                  "montre": "Ce que la plaque vient d'ouvrir.", "comprendre": "Se tenir debout au fond ouvre la suite ; la dernière remonte vers la halle.",
                  "existe": True},
    "valves_c": {"declencheur": "L'arrivée au premier étage des Turbines, puis les deux valves tournées à moins de 5 s d'écart.",
                 "camera": "À l'arrivée : d'une valve à l'autre, aux deux bouts de la chambre, puis la trappe fermée dans la grille du plafond. "
                           "Après les deux valves : la trappe 1 qui s'ouvre.",
                 "montre": "Les deux valves, loin l'une de l'autre, et la trappe qu'elles commandent.",
                 "comprendre": "Tourner les deux, vite : il faut nager de l'une à l'autre.", "existe": False},
    "scaphandrier": {"declencheur": "La mort du Scaphandrier rouillé, au deuxième étage (scène actuelle).",
                     "camera": "Du Scaphandrier tombé à la trappe 2 qui s'ouvre, puis à la grille de la salle de la Pompe C qui se lève.",
                     "montre": "Le chemin ouvert vers la pompe.", "comprendre": "Monter : la pompe C attend en haut.", "existe": True},
    "pompe_1": {"declencheur": "La première pompe repartie, quel que soit son secteur.",
                "camera": "De la pompe à sa station sur la Coursive, qui se rallume, puis au centre de la Cuve : la surface baisse jusqu'au balcon du niveau médian. "
                          "Enfin le raccourci de ce secteur, ouvert vers la Cuve.",
                "montre": "Le témoin de la pompe, l'eau qui baisse, le raccourci ouvert.",
                "comprendre": "Chaque pompe fait baisser la Cuve ; un raccourci ramène vers elle.", "existe": True},
    "pompe_2": {"declencheur": "La deuxième pompe.",
                "camera": "Même trajet ; l'eau descend jusqu'au balcon du bas.",
                "montre": "Deuxième témoin, la Cuve presque vide.", "comprendre": "Plus qu'une pompe.", "existe": True},
    "pompe_3": {"declencheur": "La troisième pompe.",
                "camera": "Les trois stations allumées sur la Coursive, puis une longue descente au fond de la Cuve, jusqu'à la vanne D qui se lève "
                          "et à l'entrée de la Cheminée derrière elle.",
                "montre": "La vanne D ouverte, la galerie de la Cheminée.",
                "comprendre": "La suite se trouve au fond de la Cuve, derrière la vanne D.", "existe": True},
    "poste": {"declencheur": "L'arrivée dans le Poste (cabine vitrée).",
              "camera": "Du Poste, elle glisse sur le levier général, puis dehors sur le plongeoir de la Coursive face au Poste.",
              "montre": "Le levier général et le plongeoir.", "comprendre": "Le levier commande la bonde ; le plongeoir sert ensuite.", "existe": False},
    "bonde": {"declencheur": "Le levier général tiré.",
              "camera": "Du Poste, elle suit la porte qui s'ouvre, file au-dessus du plongeoir et plonge dans le tourbillon qui se forme au fond de la Cuve.",
              "montre": "Le tourbillon de la bonde ouverte.", "comprendre": "Sauter du plongeoir dans le tourbillon.", "existe": True},
    "leviathan": {"declencheur": "L'arrivée dans le Réservoir.",
                  "camera": "Elle tourne autour d'un pilier en ruine, découvre les cristaux qui brillent sur les piliers, puis le Léviathan qui surgit.",
                  "montre": "Les cristaux, puis le boss.", "comprendre": "Les cristaux qui brillent le soignent : les briser d'abord.", "existe": True},
    "sortie": {"declencheur": "Le Léviathan mort.",
               "camera": "Du corps du Léviathan à l'Exutoire qui s'ouvre au bord du Réservoir, puis le long de son puits jusqu'à la lumière.",
               "montre": "L'Exutoire ouvert et la colonne de bulles qui monte au lac de la plaine.",
               "comprendre": "Remonter par l'Exutoire.", "existe": True},
}

REDIFFUSION = "La scène de l'étape en cours se rejoue à qui n'a pas avancé depuis 3 minutes (comme dans la Tour des Souffles)."

# (fichier, motif) -> étape remplacée, ou None et la raison pour laquelle le texte reste. Le premier motif trouvé sur la ligne compte.
TABLE = [
    ("La valve retombe", None, "Le chrono des deux valves du secteur C (5 s), demandé par Luca le 30/11. Proposé : garder la barre, sans mots."),
    ("station_vagues", None, "La barre des vagues du Poste (Luca, 11/12) : ce qui reste a tuer."),
    ("Vague ", None, "Sur la barre des vagues, le numero de la vague et les monstres qui restent : demande de Luca (12/12)."),
    ("station_scaph", None, "La barre de vie du Scaphandrier rouillé (son nom et sa vie, comme le Léviathan) : demande de Luca (12/12)."),
    ("SCAPHANDRIER ROUILL", None, "La présentation du Scaphandrier rouillé (son nom et un surnom, comme dans Zelda) : demande de Luca (12/12)."), ("ouvrier englouti", None, "La présentation du Scaphandrier rouillé (son nom et un surnom, comme dans Zelda) : demande de Luca (12/12)."), ("title @a[tag=cine] times 10 50 15", None, "La présentation du Scaphandrier rouillé (son nom et un surnom, comme dans Zelda) : demande de Luca (12/12)."),
    ("station_chrono", None, "Le chrono des deux valves du secteur C (5 s), demandé par Luca le 30/11. Proposé : garder la barre, sans mots."),
    ("Station remise à zéro", None, "Message de la remise à zéro (commande d'administration), pas du jeu."),
    ("30 secondes de chargement", None, "Message de la pose du donjon à la première ouverture, pas du jeu."),
    ("Station : pompes", "pompe_1", None), ("bossbar set atelier:station players", "pompe_1", None),
    ("bossbar atelier:station value", "pompe_1", None), ("bossbar set atelier:station value", "pompe_1", None),
    ("function atelier:station_panneaux", "pompe_1", None),
    ("cabines orange", "cape", None), ("Prends la Cape", "cape", None),
    ("Tire le levier", "levier_sas", None), ("se remplit", "mise_en_eau", None), ("se met en route", "mise_en_eau", None),
    ("Cuve est pleine", "mise_en_eau", None),
    ("tourne les 3 valves", "depart", None),
    ("bouches des secteurs", "bouches", None),
    ("colonne de bulles monte", "plaques_b", None),
    ("pompe A (Filtration)", "pompe_1", None), ("pompe B (Chaufferie)", "pompe_1", None), ("pompe C (Turbines)", "pompe_1", None),
    ("raccourci vers la Grande Cuve", "pompe_1", None), ("la Cuve baisse", "pompe_1", None), ("Cuve baisse : niveau", "pompe_1", None),
    ("Niveau {nom.upper()}", "pompe_1", None),
    ("vanne D", "pompe_3", None), ("Va au fond de la Cuve", "pompe_3", None), ("Troisième pompe", "pompe_3", None), ("la Cheminée t", "pompe_3", None),
    ("Saute du plongeoir", "bonde", None),
    ("Brise les cristaux", "leviathan", None), ("Abats le Léviathan", "leviathan", None), ('"Le Léviathan","color"', "leviathan", None),
    ("Léviathan est vaincu", "sortie", None), ("Exutoire est ouvert", "sortie", None), ("porte de sortie", "sortie", None),
    ("Station est vaincue", "sortie", None),
]
# les barres d'action « … » des scènes du Sas et des secteurs B et C : rattachées par fichier et numéro d'ordre
POINTS = {"donjon_station.py": "mise_en_eau", "station_logique.py:b": "plaques_b", "station_logique.py:c": "scaphandrier"}
MOTIF = re.compile(r"title @|actionbar|bossbar (add|set \S+ (name|players|value))|store result bossbar|tellraw|function atelier:station_panneaux")


def _rattacher(fichier, ligne):
    for motif, etape, raison in TABLE:
        if motif in ligne:
            return etape, raison
    if '"text":"…"' in ligne:
        if fichier == "donjon_station.py":
            return POINTS[fichier], None
        return POINTS["station_logique.py:" + ("b" if "station_b_ouvrir" in ligne else "c")], None
    raise ValueError(f"texte sans étape : {fichier} : {ligne.strip()[:120]}")


def inventaire_textes():
    """Chaque ligne du générateur actuel qui affiche un texte, et chaque panneau posé : ce qui le remplace, ou pourquoi il reste."""
    inv = []
    for nom in ("donjon_station.py", "station_logique.py", "station_acte1.py", "station_secteurs.py"):
        for n, ligne in enumerate((SCRIPTS / nom).read_text(encoding="utf-8").splitlines(), 1):
            if ligne.lstrip().startswith("#") or not MOTIF.search(ligne) or "def " in ligne:
                continue
            etape, raison = _rattacher(nom, ligne)
            texte = re.findall(r'"text":"([^"]*)"|bossbar \S+ \S+ "([^"]*)"', ligne)
            mots = " / ".join(a or b for a, b in texte) or ligne.strip()[:80]
            inv.append({"fichier": nom, "ligne": n, "texte": mots, "remplace_par": etape, "garde": raison})
    sys.path.insert(0, str(SCRIPTS))
    import donjon_station as ds
    import station_acte1 as a1
    _, infos = a1.construire()
    for p, _, lignes in ds.panneaux(infos):
        inv.append({"fichier": "panneau", "ligne": 0, "texte": " ".join(l for l in lignes if l), "remplace_par": "pompe_1", "garde": None})
    return inv


# ce qui reste dans le mod (Java), avec la raison
RESTE_MOD = [
    "La barre de vie du Léviathan, avec son nom : elle dit combien il lui reste, pas quoi faire.",
    "Les messages et l'infobulle de la Cape lestée (« Lesté : on coule »…) : ils servent dans tous les donjons, pas seulement ici.",
]

RETRAITS = [
    "Tous les titres, sous-titres et barres d'action des scènes (« Va au fond de la Cuve », « Niveau MÉDIAN », « Le Léviathan »…).",
    "L'objectif écrit en barre d'action toutes les 2 secondes.",
    "La barre « Station : pompes n/3 » en haut de l'écran.",
    "Les messages dans le chat (« La pompe A tourne », « Un raccourci vers la Grande Cuve s'est ouvert »…).",
    "Les trois panneaux de niveau de la Cuve (HAUT, MÉDIAN, BAS) : des repères de décor les remplacent (bouées et lampes à chaque niveau).",
    "Les 6 zombies et les 2 squelettes de l'embuscade du bassin de 50 m.",
    "Les 3 blazes de la halle haute de la Chaufferie.",
    "Dans le mod (à changer en Java, donc dans une nouvelle version du mod) : le message « La perle est exposée ! » du Léviathan, qui donne la solution, "
    "et « Le Léviathan se déchaîne ! » à sa deuxième phase.",
    "La caméra en porte-armure (visible pour un spectateur avec Shoulder Surfing) : elle devient un affichage d'objet invisible.",
]


if __name__ == "__main__":
    for t in inventaire_textes():
        print(f"{t['fichier']}:{t['ligne']}  {t['texte'][:60]!r} -> {t['remplace_par'] or 'GARDÉ : ' + t['garde']}")
