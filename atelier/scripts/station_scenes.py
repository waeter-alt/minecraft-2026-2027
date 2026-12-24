# [claude-build]
"""station_scenes.py - les scenes sans texte du Hall et du Vestiaire (refonte de la Station, zone 1 ; Luca, 10/12 : « une simple cinematique
doit faire comprendre au joueur quoi faire et ou aller »). Sur le modele de la Tour des Souffles (souffles_scenes.py) : chacune est un
travelling droit qui ne tourne jamais (le regard ne passe jamais par le nord, ou l'angle saute) ; une lueur s'allume sur ce qu'il faut voir.
Aucune ne change le monde : le declencheur le fait, la scene le montre ; on peut donc la rejouer.

SCENES : {nom: (cible, depart, centre, rayon, lueurs)} en coordonnees du gabarit ; centre et rayon : qui regarde ; lueurs : [(tick, case)].
Une scene qui ne peut pas partir (une autre joue) attend la fin de celle en cours : chacune a sa place dans la file (#q<numero>), elles partent
dans l'ordre d'ORDRE ; #attente dit s'il en reste une. Celui qui n'avance plus revoit, au bout de
3 minutes, la scene de l'etape ou il en est (#etape) : les trois volants, la cape, le levier du Sas."""
import math

import station_acte1 as a1
import suspendu_cine as sc

DUREE = sc.DUREE
REDIFFUSION = 3600                                  # 3 minutes sans avancer
SOL = a1.SOL
VOYANTS = tuple((x + 0.5, y + 0.5, z + 0.5) for (x, y, z) in a1.TEMOINS_SAS)
MILIEU_VOYANTS = VOYANTS[1]


def _scenes():
    lev = {k: (x + 0.5, y + 0.5, z + 0.5) for k, (x, y, z) in a1.LEVIERS.items()}
    hall = ((a1.HALL[0] + a1.HALL[1]) // 2, SOL + 1, (a1.HALL[2] + a1.HALL[3]) // 2)
    cx, cy, cz = a1.CASIER
    lx, ly, lz = a1.LEVIER_SAS
    s = {
        # au bas de l'escalier : de la tour du toboggan (volant bleu), au-dessus du bassin de 50 m (volant jaune) et du plongeon
        # (volant rouge), jusqu'a la porte du Vestiaire et ses trois voyants eteints : trois volants, une porte
        "depart": (MILIEU_VOYANTS, (156.5, 95.5, 186.5), hall, 70, [(8, lev[3]), (30, lev[2]), (60, lev[1]), (95, VOYANTS[0]), (95, VOYANTS[1]), (95, VOYANTS[2])]),
        # tout le Vestiaire ouvert : du couloir, jusqu'au casier orange de la cape
        "cape": ((cx + 0.5, cy + 0.5, cz + 0.5), (62.5, SOL + 3.5, 184.5), (40, SOL + 1, 185), 160, [(t, (cx + 0.5, cy + 1.0, cz + 0.5)) for t in (70, 85, 100)]),      # tout le Hall la voit : on vient de tourner le 3e volant, loin
        # la cape prise : le levier qui vient d'apparaitre au mur du Vestiaire
        "levier_sas": ((lx + 0.5, ly + 0.5, lz + 0.5), (38.5, SOL + 3.5, 189.5), (40, SOL + 1, 185), 40, [(60, (lx + 0.5, ly + 0.5, lz + 0.5))]),
    }
    for k in (1, 2, 3):                              # un volant tourne : son voyant s'est allume au-dessus de la porte du Vestiaire
        s[f"volant_{k}"] = (VOYANTS[k - 1], (78.5, SOL + 6.5, 186.5), hall, 70, [(50, VOYANTS[k - 1])])
    cuve = (a1.CUVE[0], 60, a1.CUVE[1])
    for nom in "ACB":                                # la Cuve pleine : de son centre, sous l'eau, vers chaque bouche qui vient de s'ouvrir (A, puis C, puis B)
        a_deg, y0, y1 = a1.BOUCHES[nom]
        a = math.radians(a_deg)
        bouche = (a1.CUVE[0] + 29.0 * math.sin(a), (y0 + y1) / 2 + 0.5, a1.CUVE[1] - 29.0 * math.cos(a))
        depart = (a1.CUVE[0] + 9.0 * math.sin(a), (y0 + y1) / 2 + 2.5, a1.CUVE[1] - 9.0 * math.cos(a))
        s[f"bouche_{nom.lower()}"] = (bouche, depart, cuve, 50, [(55, bouche)])
    for k, (x, y, z) in enumerate(a1.TEMOINS_POMPES, start=1):     # une pompe repart : apres la baisse de la Cuve, son temoin allume sur la Coursive
        t = (x + 0.5, y + 0.5, z + 0.5)
        s[f"pompe_{k}"] = (t, (120.5, y + 2.5, z - 16.5), (int(a1.CUVE[0]), SOL, int(a1.CUVE[1])), 400, [(60, t)])
    return s


def scenes_secteurs(infos2):
    """Les scenes qui ont besoin de l'infos des secteurs (station_secteurs) : l'arrivee aux Turbines (des deux valves de l'etage 1 a la trappe
    qu'elles ouvrent), le Poste (son levier general), le Leviathan (lui, puis ses cristaux, un par un)."""
    s = {}
    c = infos2["c"]
    va, vb = ((x + 0.5, y + 0.5, z + 0.5) for (x, y, z) in c["valves1"])
    tx, _, tz = c["centre_tartre"]
    trappe = (tx + 0.5, c["grilles"][0] + 0.5, tz + 0.5)
    cx, cz = c["puits"]
    s["valves_c"] = (trappe, (cx + 0.5, va[1] + 3.0, cz + 15.5), (int(cx), int(va[1]) + 3, int(cz)), 30, [(20, va), (45, vb), (85, trappe)])
    lx, ly, lz = infos2["d"]["levier"]
    lev = (lx + 0.5, ly + 0.5, lz + 0.5)
    s["poste"] = (lev, (lx + 18.5, ly + 3.5, lz + 0.5), (lx, ly, lz), 20, [(60, lev)])
    R = infos2["r"]
    bx, by, bz = R["boss"]
    boss = (bx + 0.5, by + 1.0, bz + 0.5)
    a = math.radians(220)                            # un angle ou aucun pilier ne cache le Leviathan
    s["leviathan"] = (boss, (boss[0] + 18 * math.sin(a), by + 5.0, boss[2] - 18 * math.cos(a)), (bx, by, bz), 60,
                      [(15 + 12 * i, (x + 0.5, y + 0.5, z + 0.5)) for i, (x, y, z) in enumerate(R["cristaux"])] + [(95, boss)])
    return s


SCENES = _scenes()
# l'ordre fixe l'identifiant d'attente (#attente station) ; les scenes qu'on rejoue a qui bloque, avec leur numero d'etape (#etape station)
# « scaph_intro » : la presentation du Scaphandrier (station_logique.py), dans la file pour ne jamais etre sautee (Luca, 12/12)
ORDRE = ("depart", "volant_1", "volant_2", "volant_3", "cape", "levier_sas", "bouche_a", "bouche_c", "bouche_b", "valves_c", "scaph_intro", "pompe_1", "pompe_2", "pompe_3",
         "poste", "leviathan")
ETAPES = {"depart": 1, "cape": 2, "levier_sas": 3, "bouche_a": 4, "pompe_1": 5, "pompe_2": 6, "pompe_3": 7, "poste": 8}
SUITES = {"bouche_a": "bouche_c", "bouche_c": "bouche_b"}       # une scene qui en appelle une autre a sa fin (elle attend la fin de celle-ci)


def scenes(txt, note, infos2):
    """{nom: scene} pour station_cine.fonctions : quelques notes, et une lueur sur ce qu'il faut voir. infos2 : l'infos des secteurs."""
    def lueur(c):
        return f"particle minecraft:end_rod {txt(c)} 0.3 0.4 0.3 0.02 30 force @a[tag=cine]"

    sortie = {}
    for nom, (cible, depart, centre, rayon, lueurs) in {**SCENES, **scenes_secteurs(infos2)}.items():
        ev = {6: [note("chime", 0.8)], 50: [note("chime", 1.0)], 90: [note("chime", 1.2)]}
        for t, c in lueurs:
            ev.setdefault(t, []).append(lueur(c))
        if nom in SUITES:
            ev.setdefault(DUREE - 2, []).append(f"function atelier:station_scene_{SUITES[nom]}")
        sortie[nom] = {"cles": sc.travelling(cible, depart), "duree": DUREE, "centre": txt(centre), "rayon": rayon, "evenements": ev}
    return sortie


def fonctions():
    """Les fonctions qui lancent les scenes (ou les mettent en attente), l'attente elle-meme et la rediffusion."""
    f = {}
    for i, nom in enumerate(ORDRE, start=1):
        lignes = [f"# [claude-build] Lance la scene « {nom} », ou la met en attente si une autre joue.",
                  "scoreboard players operation #libre cine = #t cine",
                  f"execute if score #libre cine matches 0 run function atelier:station_cine_debut_{nom}",
                  f"execute unless score #libre cine matches 0 run scoreboard players set #q{i} station 1",
                  "execute unless score #libre cine matches 0 run scoreboard players set #attente station 1"]
        if nom == "depart":
            lignes.insert(1, "scoreboard players set #dep station 1")
        if nom == "levier_sas":                      # elle a pu attendre au casier (voir station_tick) : on ne montre pas un levier deja tire
            lignes[1:1] = ["scoreboard players set #sclev station 0", "execute if score #sasp station matches 1 run return 0"]
        if nom in ETAPES:
            lignes += [f"scoreboard players set #etape station {ETAPES[nom]}", "scoreboard players set #calme station 0"]
        f[f"station_scene_{nom}"] = "\n".join(lignes) + "\n"
    f["station_attente"] = "\n".join(["# [claude-build] La scene en cours est finie : la premiere de la file part ; les autres attendent la fin de celle-ci.",
                                      "scoreboard players set #lance station 0",
                                      *[f"execute if score #lance station matches 0 if score #q{i} station matches 1 run function atelier:station_attente_{i}" for i in range(1, len(ORDRE) + 1)],
                                      "scoreboard players set #attente station 0",
                                      *[f"execute if score #q{i} station matches 1 run scoreboard players set #attente station 1" for i in range(1, len(ORDRE) + 1)]]) + "\n"
    for i, nom in enumerate(ORDRE, start=1):
        f[f"station_attente_{i}"] = (f"# [claude-build] La scene « {nom} » sort de la file et part.\nscoreboard players set #q{i} station 0\n"
                                     f"scoreboard players set #lance station 1\nfunction atelier:station_cine_debut_{nom}\n")
    f["station_rejoue"] = "\n".join(["# [claude-build] Trois minutes sans avancer : la scene de l'etape ou l'on en est se rejoue (sans rien changer au monde).",
                                     "scoreboard players set #calme station 0",
                                     *[f"execute if score #etape station matches {e} run function atelier:station_cine_debut_{nom}" for nom, e in ETAPES.items()]]) + "\n"
    return f


def tick(coin_hall, boite_hall):
    """Les lignes du tick : la scene de depart (une fois), l'attente, la rediffusion."""
    return [f"execute if score #dep station matches 0 positioned {coin_hall} if entity @a[gamemode=!spectator,{boite_hall}] run function atelier:station_scene_depart",
            "execute if score #attente station matches 1.. unless score #t cine matches 1.. run function atelier:station_attente",
            "execute if score #etape station matches 1.. run scoreboard players add #calme station 1",
            f"execute if score #calme station matches {REDIFFUSION}.. unless score #t cine matches 1.. run function atelier:station_rejoue"]


FILE = tuple(f"#q{i}" for i in range(1, len(ORDRE) + 1)) + ("#lance",)          # les scores de la file, a initialiser et a remettre a zero
