# [claude-build]
"""
souffles_logique_e1.py - les fonctions de datapack de l'etage 1 de la Tour des Souffles (version 2) : la Galerie (les deux leviers qui
retournent les courants de travers, les squelettes), la Salle des Deux Souffles (la Brise, l'anneau qui leve la grille), la Chambre des
Rotors (le souffle qui suit les cinq deflecteurs, les trois rotors, le coffre de la cle d'etain, le levier de remise), les cloches de rappel
et les deux cinematiques. Aucun texte qui donne une solution.

Le souffle des rotors n'est pas calcule en jeu : le dossier de conception fixe la grille, et il n'y a que 16 trajets possibles parmi les
1 024 reglages des cinq deflecteurs. Chaque trajet est une fonction toute faite (ecrite d'apres souffles_rotors.py) ; le jeu ne fait que
lire le reglage (un nombre de 0 a 1 023) et appeler la bonne.
construire(infos, txt, pos) rend {"f": fonctions, "tick": lignes du tick, "reset": lignes de remise a zero, "scenes": fabrique de scenes}.
"""
import itertools

import souffles_rotors as rot

COMPTEURS = ("galerie", "trav1", "trav2", "anneau", "salle5", "rotors", "rt")
LORE_ETAIN = r'''components:{"minecraft:lore":["{\"text\":\"Ouvre la porte d'étain de la salle des soufflets\",\"color\":\"gray\",\"italic\":false}"]}'''
SQUELETTE = ('{PersistenceRequired:1b,Tags:["souffles_mob"],ArmorItems:[{},{},{},{id:"minecraft:leather_helmet",count:1,'
             'components:{"minecraft:unbreakable":{}}}],ArmorDropChances:[0.0f,0.0f,0.0f,0.0f]}')
ETATS = "hdbg"                                                  # l'ordre des sens d'un deflecteur dans le reglage (base 4)
BARREAUX = "minecraft:iron_bars[north=true,south=true]"


def _fichier(titre, *lignes):
    return "\n".join([f"# [claude-build] {titre}", *lignes]) + "\n"


def reglage(orient):
    """Le nombre de 0 a 1 023 que le jeu lit : le sens de chaque deflecteur (A a E) en base 4."""
    return sum(ETATS.index(o) * 4 ** i for i, o in enumerate(orient))


def trajets():
    """[(trajet, [reglages])] : les trajets distincts du souffle et les reglages qui y menent, dans un ordre fixe."""
    groupes = {}
    for orient in itertools.product(ETATS, repeat=len(rot.DEFLECTEURS)):
        groupes.setdefault(tuple(rot.souffle_dirige(orient)), []).append(reglage(orient))
    return list(groupes.items())


def construire(infos, txt, pos):
    e = infos["etage1"]
    f, tick, reset = {}, [], []

    def zone(boite):
        x0, y0, z0, x1, y1, z1 = boite
        c = pos((x0, y0, z0))
        return f"x={c[0]},y={c[1]},z={c[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"

    def apparition(p):
        return f"{' '.join(str(int(v // 1)) for v in pos(p[:3]))} {p[3]}"

    def xyz(p, dy=0.0):
        return " ".join(str(v) for v in pos((p[0] + 0.5, p[1] + dy, p[2] + 0.5)))

    levier = lambda p, v: f"block {txt(p)} donjon:levier_girouette[powered={v}]"                                  # noqa: E731
    cloche = lambda p: f"block {txt(p)} donjon:bouton_carillon[powered=true]"                                      # noqa: E731
    sur_etape = lambda minimum, maximum: f"execute if score #etape souffles matches {minimum}..{maximum} run "  # noqa: E731
    g = e["galerie"]
    perche = infos["plateformes"]["galerie1"]["perche"]
    # -------------------------------------------------------------------------------------------- la Galerie
    f["souffles_galerie_atteinte"] = _fichier(
        "La premiere fois qu'on sort de l'escalier : nouvel objectif, point de reapparition, la cinematique, les squelettes.",
        "scoreboard players set #galerie souffles 1", sur_etape(0, 2) + "scoreboard players set #etape souffles 3",
        f"spawnpoint @a {apparition(perche)}", "function atelier:souffles_squelettes", "function atelier:souffles_expl_galerie",
        "scoreboard players operation #libre cine = #t cine", "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_galerie")
    f["souffles_squelettes"] = _fichier(
        "Deux squelettes sur la Galerie (casque incassable : le jour ne les brule pas).",
        *[f"summon minecraft:skeleton {xyz(p)} {SQUELETTE}" for p in g["squelettes"]])
    for k, c in enumerate(g["courants"], start=1):
        x0, y0, z0, x1, y1, z1 = c["boite"]
        zone_fill = f"{txt((x0, y0, z0))} {txt((x1, y1, z1))}"
        for suffixe, sens, vers in (("sens", c["sens"], 0), ("autre", c["autre"], 1)):
            f[f"souffles_trav{k}_{suffixe}"] = _fichier(
                f"Le courant de travers {k} souffle {'comme au depart' if not vers else 'dans l autre sens'} : l ancien disparait, le nouveau se leve, la manche tourne.",
                f"scoreboard players set #trav{k} souffles {vers}", f"fill {zone_fill} minecraft:air replace donjon:courant_air",
                f"fill {zone_fill} donjon:courant_air[facing={sens},force=2] replace minecraft:air",
                f"setblock {txt(c['temoin'])} donjon:manche_a_air[facing={sens},force=2]",
                f"playsound minecraft:block.beacon.activate master @a {xyz(c['temoin'])} 3 {1.4 if vers else 1.0}")
        lev = g["leviers"][k - 1]
        tick += [f"execute if score #trav{k} souffles matches 0 if {levier(lev, 'true')} run function atelier:souffles_trav{k}_autre",
                 f"execute if score #trav{k} souffles matches 1 if {levier(lev, 'false')} run function atelier:souffles_trav{k}_sens"]
        reset += [f"setblock {txt(lev)} donjon:levier_girouette[face=floor,facing=north,powered=false]", f"function atelier:souffles_trav{k}_sens"]
    tick.insert(0, f"execute if score #galerie souffles matches 0 if entity @a[{zone(g['zone'])},gamemode=!spectator] "
                   "run function atelier:souffles_galerie_atteinte")
    # -------------------------------------------------------------------------------------------- la Salle des Deux Souffles
    s5 = e["salle5"]
    f["souffles_salle5_atteinte"] = _fichier(
        "La premiere fois qu'on entre dans la salle des Deux Souffles : la Brise.", "scoreboard players set #salle5 souffles 1",
        sur_etape(0, 3) + "scoreboard players set #etape souffles 4", "function atelier:souffles_expl_salle5",
        f'summon minecraft:breeze {xyz(s5["brise"])} {{PersistenceRequired:1b,Tags:["souffles_mob","souffles_brise"]}}')
    tick.append(f"execute if score #salle5 souffles matches 0 if entity @a[{zone(s5['zone'])},gamemode=!spectator] "
                "run function atelier:souffles_salle5_atteinte")
    an = e["anneau"]
    f["souffles_anneau"] = _fichier(
        "L'anneau de traction a ete tire : la grille du couloir se leve et reste ouverte.", "scoreboard players set #anneau souffles 1",
        *[f"setblock {txt(c)} minecraft:air" for c in an["grille"]],
        f"playsound minecraft:block.iron_door.open block @a {xyz(an['grille'][4])} 3 0.6",
        f"playsound minecraft:block.chain.break block @a {xyz(an['pos'])} 2 0.8",
        f"particle minecraft:cloud {xyz(an['grille'][4])} 0.4 1 0.8 0.02 40")
    tick.append(f"execute if score #anneau souffles matches 0 if block {txt(an['pos'])} donjon:anneau_traction[tire=true] "
                "run function atelier:souffles_anneau")
    reset += [f"setblock {txt(an['pos'])} donjon:anneau_traction[facing=south,tire=false]", *[f"setblock {txt(c)} {BARREAUX}" for c in an["grille"]]]
    # -------------------------------------------------------------------------------------------- la Chambre des Rotors
    r = e["rotors"]
    (gx, gz), (nc, nr) = r["grille"], r["taille"]
    y0 = r["deflecteurs"][0][1]
    box = f"{txt((gx, y0, gz))} {txt((gx + 2 * nc - 1, y0 + 2, gz + 2 * nr - 1))}"
    arret = lambda p: f"setblock {txt(p)} donjon:rotor_vent[facing=north,tourne=false,phase=0]"                   # noqa: E731
    f["souffles_vent_efface"] = _fichier("Plus de souffle dans la grille : les rubans disparaissent, les rotors s'arretent.",
                                         f"fill {box} minecraft:air replace donjon:courant_air", *[arret(p) for p in r["rotors"]])
    cases = lambda c, rr: (gx + 2 * c, y0, gz + 2 * rr)                                                          # noqa: E731
    groupes = trajets()
    dispatch = []
    for k, (trajet, reglages) in enumerate(groupes, start=1):
        lignes = []
        for (c, rr), d in trajet:
            a = cases(c, rr)
            lignes.append(f"fill {txt(a)} {txt((a[0] + 1, a[1] + 2, a[2] + 1))} donjon:courant_air[facing={rot.FACINGS[d]},force=1] replace minecraft:air")
        traverses = [i for i, rr in enumerate(rot.ROTORS) if rr in [c for c, _ in trajet]]
        lignes += [f"setblock {txt(r['rotors'][i])} donjon:rotor_vent[facing=north,tourne=true,phase=0]" for i in traverses]
        if len(traverses) == len(rot.ROTORS):
            lignes.append("execute if score #rotors souffles matches 0 run function atelier:souffles_rotors_reussi")
        f[f"souffles_vent_{k}"] = _fichier(f"Le trajet {k} du souffle ({len(reglages)} reglages) : ses rubans, ses rotors.", *lignes)
        dispatch += [f"execute if score #h souffles matches {n} run function atelier:souffles_vent_{k}" for n in reglages]
    f["souffles_vent"] = _fichier("Le reglage a change : on efface l'ancien souffle et l'on pose celui du nouveau reglage.",
                                  "function atelier:souffles_vent_efface", *sorted(dispatch, key=lambda l: int(l.split("matches ")[1].split()[0])),
                                  "scoreboard players operation #hv souffles = #h souffles")
    lecture = ["scoreboard players set #h souffles 0"]
    for i, p in enumerate(r["deflecteurs"]):
        lecture += [f"execute if block {txt(p)} donjon:deflecteur[facing={rot.FACINGS[o]}] run scoreboard players add #h souffles {n * 4 ** i}"
                    for n, o in enumerate(ETATS)]
    animation = []
    for p in r["rotors"]:
        animation += [f"execute if score #rt souffles matches 0 if block {txt(p)} donjon:rotor_vent[tourne=true,phase=0] run "
                      f"setblock {txt(p)} donjon:rotor_vent[facing=north,tourne=true,phase=1]",
                      f"execute if score #rt souffles matches 4 if block {txt(p)} donjon:rotor_vent[tourne=true,phase=1] run "
                      f"setblock {txt(p)} donjon:rotor_vent[facing=north,tourne=true,phase=0]"]
    f["souffles_rotors_tick"] = _fichier(
        "Quelqu'un est dans la chambre des rotors : on relit le reglage, on pose le souffle s'il a change, on fait tourner les rotors.",
        *lecture, "execute unless score #h souffles = #hv souffles run function atelier:souffles_vent",
        f"execute if {levier(r['levier'], 'true')} run function atelier:souffles_rotors_remise", *animation,
        "scoreboard players add #rt souffles 1", "execute if score #rt souffles matches 8.. run scoreboard players set #rt souffles 0")
    remise = [f"setblock {txt(p)} donjon:deflecteur[facing={d}]" for p, d in zip(r["deflecteurs"], r["depart"])]
    f["souffles_rotors_remise"] = _fichier(
        "Le levier remet les cinq deflecteurs au reglage de depart.", *remise,
        f"setblock {txt(r['levier'])} donjon:levier_girouette[face=floor,facing=north,powered=false]",
        f"playsound minecraft:block.piston.contract block @a {xyz(r['levier'])} 2 0.8")
    centre = (r["zone"][0] + 10, r["zone"][1] + 1, (r["zone"][2] + r["zone"][5]) // 2)
    f["souffles_rotors_reussi"] = _fichier(
        "Les trois rotors tournent ensemble : la cinematique, puis le coffre de la cle d'etain (tout de suite si une autre scene est en cours).",
        "scoreboard players set #rotors souffles 1", "scoreboard players set #etape souffles 6", "function atelier:souffles_expl_cle_etain",
        f"playsound minecraft:block.beacon.power_select master @a {xyz(centre)} 4 1.2", "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_rotors",
        "execute unless score #libre cine matches 0 run function atelier:souffles_coffre")
    f["souffles_coffre"] = _fichier(
        "Le coffre de la cle d'etain apparait.",
        f'setblock {txt(r["coffre"])} minecraft:chest[facing=east]{{Items:[{{Slot:13b,id:"donjon:cle_etain",count:1,{LORE_ETAIN}}}]}} replace',
        f"playsound minecraft:ui.toast.challenge_complete master @a {xyz(r['coffre'])} 2 1",
        f"particle minecraft:happy_villager {xyz(r['coffre'], 0.6)} 0.4 0.4 0.4 0 24")
    tick.append(f"execute if entity @a[{zone(r['zone'])},gamemode=!spectator] run function atelier:souffles_rotors_tick")
    f["souffles_chambre_atteinte"] = _fichier(
        "La premiere fois qu'on entre dans la chambre des rotors : l'objectif, puis ce que l'on trouve ici.",
        "scoreboard players set #etape souffles 5", "function atelier:souffles_expl_chambre")
    tick.append(f"execute if score #etape souffles matches 0..4 if entity @a[{zone(r['zone'])},gamemode=!spectator] "
                "run function atelier:souffles_chambre_atteinte")
    reset += [f"setblock {txt(r['levier'])} donjon:levier_girouette[face=floor,facing=north,powered=false]", "function atelier:souffles_rotors_remise",
              "function atelier:souffles_vent_efface", "scoreboard players set #hv souffles -1", f"setblock {txt(r['coffre'])} minecraft:air"]
    # -------------------------------------------------------------------------------------------- les cloches de rappel, la remise a zero
    soufflets = infos["plateformes"]["soufflets"]["perche"]
    f["souffles_rappel_haut"] = _fichier(
        "Les cloches de rappel des etages 1 et 2 ramenent a la salle des soufflets : elles sonnent a leur place, puis le message dit ou l'on arrive.",
        "playsound minecraft:block.bell.use block @a ~ ~ ~ 2 1.0", "effect give @s minecraft:resistance 3 4 true",
        f"tp @s {' '.join(str(v) for v in pos(soufflets[:3]))} {soufflets[3]} 0",
        'title @s actionbar {"text":"Tu reviens dans la salle des soufflets","color":"gold"}',
        "execute at @s run playsound minecraft:block.bell.use player @s ~ ~ ~ 1 1.2")
    for p in e["rappels"]:
        tick.append(f"execute if {cloche(p)} positioned {txt(p)} as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_haut")
    reset.append("kill @e[tag=souffles_mob]")

    def scenes(scene, note):
        return {
            # la Galerie, vue d'au-dessus du toit de la salle : on remonte du regard les quatre plateformes
            "galerie": scene((-37.5, 41.5, -60.5), (-24.5, 48.0, -12.5), 0.45, 140, (-38, 37, -45), 45,
                             {10: [note("flute", 0.7)], 50: [note("flute", 0.9)], 90: [note("flute", 1.1)]}),
            # la chambre vue depuis le fond, a hauteur de murs, jusqu'au coffre qui apparait
            "rotors": scene((r["coffre"][0] + 0.5, 37.8, r["coffre"][2] + 0.5), (58.5, 40.6, r["coffre"][2] + 0.5), 0.3, 120, (48, 38, -66), 30,
                            {30: [note("chime", 0.8)], 70: [note("chime", 1.0)], 85: ["function atelier:souffles_coffre"],
                             100: [note("bell", 1.0, 2)]}),
        }

    return {"f": f, "tick": tick, "reset": reset, "scenes": scenes}
