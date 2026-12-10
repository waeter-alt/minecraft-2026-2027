# [claude-build]
"""
souffles_logique_aile_c.py - les fonctions de datapack de l'aile C de la Tour des Souffles (version 5) : la Voliere (trois fantomes, le second
perchoir), le Paratonnerre (l'anneau qui leve le courant au-dessus du gouffre, la tour, l'orage qui n'est qu'un decor), la penne d'orage et sa
lampe sur le perron, le rattrapage des chutes sous l'aile et les cloches. Aucun texte qui donne une solution, rien dans le chat.
construire(infos, txt, pos) rend {"f", "tick", "reset", "scenes", "charger", "arrivee"} comme souffles_logique_aile_a et _b, et "apres" : les
lignes du tick a poser apres celles qui retiennent la derniere plateforme foulee (le rattrapage les lit).

L'aile se fait dans n'importe quel ordre avec A et B : elle n'ecrit dans #etape que quand deux ou trois lampes brillent
(souffles_lampes_etape, que les trois pennes appellent).
"""
import souffles_logique_aile_a as aile_a
import souffles_monstres as mon

COMPTEURS = ("voliere", "perch16", "anneauc", "tour17", "pennec", "lampes", "orage")
PENNE_C = aile_a.PENNE.replace('Tags:["souffles_penne"]', 'Tags:["souffles_penne_c"]')
assert PENNE_C != aile_a.PENNE                              # sinon prendre la penne d azur retirerait aussi la penne d orage
PLATEFORMES = ("voliere", "perchoir_16", "depart_17", "tour_17")
CADENCE_ORAGE = 90                                          # ticks entre deux coups de tonnerre


def _fichier(titre, *lignes):
    return "\n".join([f"# [claude-build] {titre}", *lignes]) + "\n"


def construire(infos, txt, pos):
    c = infos["aile_c"]
    f, tick, reset = {}, [], []

    def zone(boite):
        x0, y0, z0, x1, y1, z1 = boite
        p = pos((x0, y0, z0))
        return f"x={p[0]},y={p[1]},z={p[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"

    def apparition(p):
        return f"{' '.join(str(int(v // 1)) for v in pos(p[:3]))} {p[3]}"

    def xyz(p, dy=0.0):
        return " ".join(str(v) for v in pos((p[0] + 0.5, p[1] + dy, p[2] + 0.5)))

    entre = lambda boite: f"entity @a[{zone(boite)},gamemode=!spectator]"                                          # noqa: E731
    cloche = lambda p: f"block {txt(p)} donjon:bouton_carillon[powered=true]"                                      # noqa: E731
    perche = lambda cle: infos["plateformes"][cle]["perche"]                                                       # noqa: E731
    # -------------------------------------------------------------------------------------------- la Voliere
    v = c["voliere"]
    # sous l'ancrage cache, une chaine et sa lanterne pendent jusque sous le pan : des affichages, que ni le vol ni le grappin ne rencontrent
    retrait_repere = "kill @e[type=minecraft:block_display,tag=souffles_repere]"
    affiche = lambda p, bloc, etat: (f"summon minecraft:block_display {' '.join(str(x) for x in pos(p))} "           # noqa: E731
                                     f'{{block_state:{{Name:"minecraft:{bloc}",Properties:{{{etat}}}}},'
                                     'brightness:{sky:15,block:15},Tags:["souffles_repere"]}')
    f["souffles_voliere_atteinte"] = _fichier(
        "La premiere fois qu'on entre dans la Voliere : trois fantomes y tournent (trois seulement), le repere de l'ancrage se pend.",
        "scoreboard players set #voliere souffles 1",
        "scoreboard players set #aile souffles 3", f"spawnpoint @a {apparition(perche('voliere'))}", "function atelier:souffles_expl_voliere",
        *[f"summon minecraft:phantom {' '.join(str(x) for x in pos(p))} {aile_a.FANTOME}" for p in v["fantomes"] for _ in range(mon.RENFORT)],
        retrait_repere, *[affiche(p, "chain", 'axis:"y"') for p in v["repere"]["chaine"]],
        affiche(v["repere"]["lanterne"], "lantern", 'hanging:"true"'))
    reset.append(retrait_repere)
    tick.append(f"execute if score #voliere souffles matches 0 if {entre(v['zone'])} run function atelier:souffles_voliere_atteinte")
    f["souffles_perchoir16_atteint"] = _fichier(
        "La premiere fois qu'on se pose sur le second perchoir de la Voliere : le point de reapparition.", "scoreboard players set #perch16 souffles 1",
        "scoreboard players set #aile souffles 3", f"spawnpoint @a {apparition(perche('perchoir_16'))}", "function atelier:souffles_expl_perchoir16")
    tick.append(f"execute if score #perch16 souffles matches 0 if {entre(c['perchoir16']['zone'])} run function atelier:souffles_perchoir16_atteint")
    # -------------------------------------------------------------------------------------------- le Paratonnerre : l'anneau et son courant
    anneau, d = c["anneau"]["pos"], c["courant"]
    x0, y0, z0, x1, y1, z1 = d["boite"]
    manche = lambda force: f"setblock {txt(d['temoin'])} donjon:manche_a_air[facing={d['temoin_face']},force={force}]"        # noqa: E731
    f["souffles_orage_on"] = _fichier(
        "L'anneau est tire : un courant monte au-dessus du gouffre, pour de bon.", "scoreboard players set #anneauc souffles 1",
        f"fill {txt((x0, y0, z0))} {txt((x1, y1, z1))} donjon:courant_air[facing=up,force=2] replace minecraft:air", manche(2),
        f"playsound minecraft:block.beacon.activate master @a {xyz(d['temoin'])} 4 0.8", "function atelier:souffles_expl_courant17")
    tick.append(f"execute if score #anneauc souffles matches 0 if block {txt(anneau)} donjon:anneau_traction[tire=true] run function atelier:souffles_orage_on")
    reset += [f"setblock {txt(anneau)} donjon:anneau_traction[facing=south,tire=false]",
              f"fill {txt((x0, y0, z0))} {txt((x1, y1, z1))} minecraft:air replace donjon:courant_air", manche(0)]
    # -------------------------------------------------------------------------------------------- la tour, l'orage et la penne
    t = c["tour"]
    piedestal, (gx, gz) = t["piedestal"], t["tige"]
    pointe = (gx, t["haut"] + 9, gz)
    f["souffles_tour_atteinte"] = _fichier(
        "La premiere fois qu'on se pose sur la tour : le point de reapparition, la penne d'orage apparait sur son socle.",
        "scoreboard players set #tour17 souffles 1", "scoreboard players set #aile souffles 3", f"spawnpoint @a {apparition(perche('tour_17'))}",
        "function atelier:souffles_expl_tour", "kill @e[type=minecraft:item_display,tag=souffles_penne_c]",
        f"summon minecraft:item_display {' '.join(str(x) for x in pos((piedestal[0] + 0.5, piedestal[1] + 1.6, piedestal[2] + 0.5)))} {PENNE_C}")
    tick.append(f"execute if score #tour17 souffles matches 0 if {entre(t['zone'])} run function atelier:souffles_tour_atteinte")
    f["souffles_tonnerre"] = _fichier(
        "L'orage : un coup de tonnerre et des etincelles sur la tige. Un decor : aucun eclair n'est appele, rien ne blesse ni ne brule.",
        "scoreboard players set #orage souffles 0", f"playsound minecraft:entity.lightning_bolt.thunder weather @a {xyz(pointe)} 4 1.2",
        f"particle minecraft:electric_spark {xyz(pointe)} 0.4 1.5 0.4 0.2 60 force")
    tick.append(f"execute if {entre(c['orage']['zone'])} run scoreboard players add #orage souffles 1")
    tick.append(f"execute if score #orage souffles matches {CADENCE_ORAGE}.. run function atelier:souffles_tonnerre")
    lampe = infos["aile_a"]["lampes"]["orage"]
    f["souffles_lampe_orage_allume"] = _fichier(
        "La lampe d'orage du perron de l'etage 4 s'allume : un verre violet devant un fond lumineux. Les deux autres ne changent pas.",
        f"setblock {txt(lampe['verre'])} minecraft:{lampe['teinte']}", f"setblock {txt(lampe['fond'])} {aile_a.FOND_ALLUME}",
        f"playsound minecraft:block.beacon.activate master @a {xyz(lampe['fond'])} 6 0.7",
        f"particle minecraft:end_rod {xyz(lampe['verre'], 0.5)} 0.3 0.3 0.3 0.04 30")
    f["souffles_penne_c"] = _fichier(
        "Quelqu'un prend la penne d'orage : elle disparait du socle, la lampe d'orage s'allume (cinematique, ou tout de suite si une autre scene est en cours).",
        "scoreboard players set #pennec souffles 1", "kill @e[type=minecraft:item_display,tag=souffles_penne_c]",
        f"playsound minecraft:entity.allay.item_thrown master @a {xyz(piedestal, 1.0)} 3 0.9",
        f"particle minecraft:end_rod {xyz(piedestal, 1.6)} 0.2 0.3 0.2 0.05 24", "function atelier:souffles_expl_penne_orage",
        "function atelier:souffles_lampes_etape", "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_penne_c",
        "execute unless score #libre cine matches 0 run function atelier:souffles_lampe_orage_allume")
    tick.append(f"execute if score #pennec souffles matches 0 if score #tour17 souffles matches 1 if score #t cine matches 0 positioned {xyz(piedestal)} "
                "if entity @a[distance=..2.5,gamemode=!spectator] run function atelier:souffles_penne_c")
    reset += ["kill @e[type=minecraft:item_display,tag=souffles_penne_c]", f"setblock {txt(lampe['verre'])} {aile_a.VERRE_ETEINT}",
              f"setblock {txt(lampe['fond'])} {aile_a.FOND_ETEINT}"]
    f["souffles_lampes_etape"] = _fichier(
        "Combien de lampes brillent ? Deux : l'objectif attend la derniere. Trois : la Porte des Trois Pennes.",
        "scoreboard players set #lampes souffles 0",
        *[f"execute if score #{n} souffles matches 1 run scoreboard players add #lampes souffles 1" for n in ("pennea", "penneb", "pennec")],
        "execute if score #lampes souffles matches 2 run scoreboard players set #etape souffles 20",
        "execute if score #lampes souffles matches 3 run scoreboard players set #etape souffles 21")
    # -------------------------------------------------------------------------------------------- les cloches et le rattrapage
    x, y, z, lacet = infos["plateformes"]["perron"]["perche"]
    f["souffles_rappel_perron"] = _fichier(
        "Les cloches de l'aile C ramenent au perron, devant les trois lampes : elles sonnent a leur place, puis le message dit ou l'on arrive.",
        "playsound minecraft:block.bell.use block @a ~ ~ ~ 2 1.0", "effect give @s minecraft:resistance 3 4 true",
        f"tp @s {' '.join(str(v) for v in pos((x, y, z)))} {lacet} 0", 'title @s actionbar {"text":"Tu reviens au perron","color":"gold"}',
        "execute at @s run playsound minecraft:block.bell.use player @s ~ ~ ~ 1 1.2")
    for p in c["rappels"]:
        tick.append(f"execute if {cloche(p)} positioned {txt(p)} as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_perron")
    # qui a foule l'aile en dernier et la quitte (en planant, en tombant) revient a sa plateforme, ou qu'il soit
    cles = list(infos["plateformes"])
    rangs = [cles.index(k) + 1 for k in PLATEFORMES]
    de_l_aile = f"scores={{souffles_perche={min(rangs)}..{max(rangs)}}},gamemode=!spectator,gamemode=!creative"
    r = c["rattrapage"]
    apres = [f"execute as @a[{de_l_aile}] at @s if entity @s[y=-64,dy={pos((0, r['sous'] - 1, 0))[1] + 64}] run function atelier:souffles_rattrape",
             *[f"execute as @a[{de_l_aile},{zone(b)}] run function atelier:souffles_rattrape" for b in r["boites"]]]
    arrivee = [f"execute if score #aile souffles matches 3 if score #{n} souffles matches 1 run spawnpoint @s {apparition(perche(cle))}"
               for n, cle in (("voliere", "voliere"), ("perch16", "perchoir_16"), ("tour17", "tour_17"))]

    def scenes(scene, note):
        return {
            # de l'interieur du Puits, la camera s'approche de la lampe d'orage : elle s'allume en chemin
            "penne_c": scene((lampe["verre"][0] + 0.5, lampe["verre"][1] + 0.5, lampe["verre"][2] + 0.5), (4.5, 92.5, -9.5), 0.33, 110, piedestal, 14,
                             {25: [note("chime", 0.5)], 55: ["function atelier:souffles_lampe_orage_allume"], 60: [note("chime", 0.8)],
                              75: [note("flute", 0.9)], 95: [note("bell", 0.6, 2)]}),
        }

    return {"f": f, "tick": tick, "reset": reset, "scenes": scenes, "charger": [], "arrivee": arrivee, "apres": apres}
