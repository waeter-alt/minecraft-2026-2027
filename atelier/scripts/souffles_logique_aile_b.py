# [claude-build]
"""
souffles_logique_aile_b.py - les fonctions de datapack de l'aile B de la Tour des Souffles (version 5) : les trois courants qui rabattent de la
Fosse (3 s de souffle, 4 s de silence, leurs manches a air), les perchoirs et leurs points de reapparition, la salle noyee de la Roue Maitresse
(deux noyes, le courant que seul le leste remonte), les trois freins de bois et la roue, la penne de cuivre et la lampe de cuivre du perron
de l'etage 4, que la penne allume pendant une cinematique. Aucun texte qui donne une solution, rien dans le chat.
construire(infos, txt, pos) rend {"f", "tick", "reset", "scenes", "charger", "arrivee", "objectif"} comme souffles_logique_aile_a.

L'aile B se fait avant ou apres les autres : elle n'ecrit jamais dans #etape ; sa penne appelle le compte commun des lampes (aile C).
Son propre avancement est #progb (0 : rien ; 1 : la Fosse ; 2 : le perchoir ; 3 : la corniche ; 4 : la salle noyee ; 5 : les freins ont cede ;
6 : la roue tourne ; 7 : la penne est prise), qui ne fait que monter ; sa ligne d'objectif ne s'affiche que dans la Fosse.
#aile dit laquelle des deux ailes on a visitee en dernier (1 : A, 2 : B) : c'est elle qui choisit le point de reapparition d'un joueur qui arrive.

La roue : un tourbillon brise les freins ET lance la roue du meme coup. Le datapack ne laisse donc jamais tourner une roue tant que les freins
n'ont pas ete vus brises (elle est remise a l'arret), puis un SECOND tourbillon la lance pour de bon.
"""
import souffles_explications as ex
import souffles_logique_aile_a as ail
import souffles_monstres as mon

COMPTEURS = ("aile", "progb", "rabat", "perchb", "cornib", "salleb", "freins", "roueb", "penneb")
CYCLE_SOUFFLE, CYCLE_TOTAL = 60, 140                       # ticks : les courants soufflent de 0 a 59, se taisent de 60 a 139
CYCLE_DEPART = 60                                          # le compteur d'un monde neuf : on arrive en plein silence
AVERTISSEMENT = 128                                        # le grondement qui annonce le souffle, 12 ticks avant
PENNE_B = ail.PENNE.replace('Tags:["souffles_penne"]', 'Tags:["souffles_penne_b"]')
ROUE = lambda ouverte: ("donjon:roue_aubes[facing=east,lancee={0},fixee={0},phase=0,elan=0,waterlogged=true]".format(ouverte))    # noqa: E731


def _fichier(titre, *lignes):
    return "\n".join([f"# [claude-build] {titre}", *lignes]) + "\n"


def construire(infos, txt, pos):
    b = infos["aile_b"]
    f, tick, reset = {}, [], []

    def zone(boite):
        x0, y0, z0, x1, y1, z1 = boite
        c = pos((x0, y0, z0))
        return f"x={c[0]},y={c[1]},z={c[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"

    def apparition(p):
        return f"{' '.join(str(int(v // 1)) for v in pos(p[:3]))} {p[3]}"

    def xyz(p, dy=0.0):
        return " ".join(str(v) for v in pos((p[0] + 0.5, p[1] + dy, p[2] + 0.5)))

    def remplir(boite, bloc, seulement):
        x0, y0, z0, x1, y1, z1 = boite
        return f"fill {txt((x0, y0, z0))} {txt((x1, y1, z1))} {bloc} replace {seulement}"

    sur_etape = lambda minimum, maximum: f"execute if score #etape souffles matches {minimum}..{maximum} run "          # noqa: E731
    sur_prog = lambda minimum, maximum, valeur: (f"execute if score #progb souffles matches {minimum}..{maximum} run "  # noqa: E731
                                                   f"scoreboard players set #progb souffles {valeur}")
    entre = lambda boite: f"entity @a[{zone(boite)},gamemode=!spectator]"                                              # noqa: E731
    cloche = lambda p: f"block {txt(p)} donjon:bouton_carillon[powered=true]"                                           # noqa: E731
    hall = b["hall"]
    # -------------------------------------------------------------------------------------------- la Fosse : les courants qui rabattent
    manche = lambda force: [f"setblock {txt(t['pos'])} donjon:manche_a_air[facing={t['face']},force={force}]" for t in b["temoins"]]   # noqa: E731
    sons = [xyz(((c["boite"][0] + c["boite"][3]) // 2, 32, 6)) for c in b["rabats"]]
    f["souffles_rabat_on"] = _fichier(
        "Les trois courants de la Fosse se mettent a souffler vers le bas : leurs manches se tendent.",
        *[remplir(c["boite"], "donjon:courant_air[facing=down,force=2]", "minecraft:air") for c in b["rabats"]], *manche(2),
        *[f"playsound minecraft:block.beacon.activate master @a {s} 4 0.6" for s in sons])
    f["souffles_rabat_off"] = _fichier(
        "Les trois courants de la Fosse se taisent : leurs manches retombent.",
        *[remplir(c["boite"], "minecraft:air", "donjon:courant_air") for c in b["rabats"]], *manche(0),
        *[f"playsound minecraft:block.beacon.deactivate master @a {s} 4 0.8" for s in sons])
    f["souffles_rabat_pas"] = _fichier(
        "Un tick du cycle des courants de la Fosse (il ne tourne que quand quelqu'un est dans la Fosse) : 3 s de souffle, 4 s de silence.",
        "scoreboard players add #rabat souffles 1", f"execute if score #rabat souffles matches {CYCLE_TOTAL}.. run scoreboard players set #rabat souffles 0",
        "execute if score #rabat souffles matches 0 run function atelier:souffles_rabat_on",
        f"execute if score #rabat souffles matches {CYCLE_SOUFFLE} run function atelier:souffles_rabat_off",
        *[f"execute if score #rabat souffles matches {AVERTISSEMENT} run playsound minecraft:entity.breeze.inhale ambient @a {s} 3 0.5" for s in sons])
    tick.append(f"execute if {entre(hall)} run function atelier:souffles_rabat_pas")
    reset += [*[remplir(c["boite"], "minecraft:air", "donjon:courant_air") for c in b["rabats"]], *manche(0),
              f"scoreboard players set #rabat souffles {CYCLE_DEPART}"]
    f["souffles_fosse_atteinte"] = _fichier(
        "La premiere fois qu'on passe l'arche : la Fosse aux Rabattants.", "scoreboard players set #progb souffles 1",
        "scoreboard players set #aile souffles 2", "function atelier:souffles_expl_fosse")
    tick.append(f"execute if score #progb souffles matches 0 if {entre(hall)} run function atelier:souffles_fosse_atteinte")
    # -------------------------------------------------------------------------------------------- les perchoirs
    perchoir = infos["plateformes"]["fosse_perchoir"]["perche"]
    f["souffles_perchoir_fosse_atteint"] = _fichier(
        "La premiere fois qu'on se pose sur le perchoir de la Fosse : le point de reapparition.", "scoreboard players set #perchb souffles 1",
        "scoreboard players set #aile souffles 2", sur_prog(0, 1, 2), f"spawnpoint @a {apparition(perchoir)}", "function atelier:souffles_expl_perchoir_fosse")
    tick.append(f"execute if score #perchb souffles matches 0 if {entre(b['perchoir']['zone'])} run function atelier:souffles_perchoir_fosse_atteint")
    corniche = infos["plateformes"]["fosse_corniche"]["perche"]
    f["souffles_corniche_roue_atteinte"] = _fichier(
        "La premiere fois qu'on se pose sur la corniche de la Roue Maitresse : le point de reapparition.", "scoreboard players set #cornib souffles 1",
        "scoreboard players set #aile souffles 2", sur_prog(0, 2, 3), f"spawnpoint @a {apparition(corniche)}", "function atelier:souffles_expl_corniche_roue")
    tick.append(f"execute if score #cornib souffles matches 0 if {entre(b['corniche']['zone'])} run function atelier:souffles_corniche_roue_atteinte")
    # -------------------------------------------------------------------------------------------- la Roue Maitresse
    roue = b["roue"]["pos"]
    freins = [fr["pos"] for fr in b["freins"]]
    f["souffles_salle15_atteinte"] = _fichier(
        "La premiere fois qu'on entre dans la salle noyee de la Roue Maitresse : deux noyes y nagent (jamais plus).", "scoreboard players set #salleb souffles 1",
        sur_prog(0, 3, 4), "function atelier:souffles_expl_roue_maitresse",
        *[f"summon minecraft:drowned {xyz(p)} {{PersistenceRequired:1b,Tags:[\"souffles_noye\"]}}" for p in b["salle"]["noyes"] for _ in range(mon.RENFORT)])
    tick.append(f"execute if score #salleb souffles matches 0 if {entre(b['salle']['zone'])} run function atelier:souffles_salle15_atteinte")
    f["souffles_roue_retenue"] = _fichier(
        "Un tourbillon a lance la roue alors que les freins la tiennent encore : elle est remise a l'arret.",
        f"setblock {txt(roue)} {ROUE('false')}", f"playsound minecraft:block.wood.hit block @a {xyz(roue)} 3 0.7",
        f"title @a[{zone(b['salle']['zone'])},tag=!cine] actionbar {{\"text\":\"La roue ne bouge pas : quelque chose la retient\",\"color\":\"aqua\"}}")
    f["souffles_freins_brises"] = _fichier(
        "Les trois freins sont partis : la roue reste a l'arret (le tourbillon qui les a brises ne la lance pas), il lui faut un autre elan.",
        "scoreboard players set #freins souffles 1", sur_prog(0, 4, 5), f"setblock {txt(roue)} {ROUE('false')}", "function atelier:souffles_expl_freins",
        f"playsound minecraft:block.wood.break block @a {xyz(roue)} 3 0.8", f"particle minecraft:bubble {xyz(roue, 0.5)} 1.2 1.2 1.2 0.05 40")
    tick.append(f"execute if score #freins souffles matches 0 if block {txt(roue)} donjon:roue_aubes[lancee=true] run function atelier:souffles_roue_retenue")
    tick.append("execute if score #freins souffles matches 0 if score #salleb souffles matches 1 "
                f"if {entre(b['salle']['zone'])} {' '.join(f'unless block {txt(p)} donjon:planche_station' for p in freins)} "
                "run function atelier:souffles_freins_brises")
    courant = b["courant"]
    pedestal = b["corniche"]["piedestal"]
    f["souffles_roue_lancee"] = _fichier(
        "La roue tourne pour de bon : elle ne s'arretera plus, le courant de la salle retombe, la penne de cuivre apparait sur son piedestal.",
        "scoreboard players set #roueb souffles 1", sur_prog(0, 5, 6), f"setblock {txt(roue)} {ROUE('true')}",
        remplir(courant["boite"], "minecraft:water", "donjon:courant_pertuis"), "function atelier:souffles_expl_roue_lancee",
        f"playsound minecraft:block.beacon.power_select master @a {xyz(roue)} 4 0.7", "kill @e[type=minecraft:item_display,tag=souffles_penne_b]",
        f"summon minecraft:item_display {xyz(pedestal, 1.6)} {PENNE_B}",
        f"playsound minecraft:block.amethyst_block.chime master @a {xyz(pedestal, 1.0)} 4 1.0")
    tick.append(f"execute if score #freins souffles matches 1 if score #roueb souffles matches 0 if block {txt(roue)} donjon:roue_aubes[lancee=true] "
                "run function atelier:souffles_roue_lancee")
    reset += [f"setblock {txt(roue)} {ROUE('false')}",
              *[f"setblock {txt(fr['pos'])} donjon:planche_station[axis={fr['axe']},waterlogged=true]" for fr in b["freins"]],
              remplir(courant["boite"], f"donjon:courant_pertuis[facing=east,vitesse={courant['vitesse']},waterlogged=true]", "minecraft:water"),
              "kill @e[type=minecraft:item_display,tag=souffles_penne_b]"]
    # -------------------------------------------------------------------------------------------- la penne de cuivre et sa lampe
    lampe = infos["aile_a"]["lampes"]["cuivre"]
    f["souffles_lampe_cuivre_allume"] = _fichier(
        "La lampe de cuivre du perron de l'etage 4 s'allume : un verre orange devant un fond lumineux. Les deux autres ne changent pas.",
        f"setblock {txt(lampe['verre'])} minecraft:{lampe['teinte']}", f"setblock {txt(lampe['fond'])} {ail.FOND_ALLUME}",
        f"playsound minecraft:block.beacon.activate master @a {xyz(lampe['fond'])} 6 1.0",
        f"particle minecraft:end_rod {xyz(lampe['verre'], 0.5)} 0.3 0.3 0.3 0.04 30")
    f["souffles_penne_b"] = _fichier(
        "Quelqu'un prend la penne de cuivre : elle disparait du piedestal, la lampe de cuivre s'allume (cinematique, ou tout de suite si une autre scene est en cours).",
        "scoreboard players set #penneb souffles 1", sur_prog(0, 6, 7), "kill @e[type=minecraft:item_display,tag=souffles_penne_b]",
        f"playsound minecraft:entity.allay.item_thrown master @a {xyz(pedestal, 1.0)} 3 1.2",
        f"particle minecraft:end_rod {xyz(pedestal, 1.6)} 0.2 0.3 0.2 0.05 24", "function atelier:souffles_expl_penne_cuivre",
        "function atelier:souffles_lampes_etape", "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_penne_b",
        "execute unless score #libre cine matches 0 run function atelier:souffles_lampe_cuivre_allume")
    tick.append(f"execute if score #penneb souffles matches 0 if score #roueb souffles matches 1 if score #t cine matches 0 positioned {xyz(pedestal)} "
                "if entity @a[distance=..2.5,gamemode=!spectator] run function atelier:souffles_penne_b")
    reset += [f"setblock {txt(lampe['verre'])} {ail.VERRE_ETEINT}", f"setblock {txt(lampe['fond'])} {ail.FOND_ETEINT}"]
    # -------------------------------------------------------------------------------------------- les cloches de rappel
    for p in b["rappels"]:
        tick.append(f"execute if {cloche(p)} positioned {txt(p)} as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_haut")
    # -------------------------------------------------------------------------------------------- l'arrivee d'un joueur, l'objectif
    arrivee = [f"execute if score #aile souffles matches 2 if score #perchb souffles matches 1 run spawnpoint @s {apparition(perchoir)}",
               f"execute if score #aile souffles matches 2 if score #cornib souffles matches 1 run spawnpoint @s {apparition(corniche)}"]
    objectif = [f'execute if score #progb souffles matches {k} run title @a[{zone(hall)},tag=!cine] actionbar {{"text":"{t}","color":"aqua"}}'
                for k, t in enumerate(ex.ETAPES_B, start=1)]

    def scenes(scene, note):
        return {
            # de l'interieur du Puits, la camera s'approche de la lampe de cuivre : elle s'allume en chemin
            "penne_b": scene((lampe["verre"][0] + 0.5, lampe["verre"][1] + 0.5, lampe["verre"][2] + 0.5), (4.5, 92.5, -9.5), 0.33, 110, pedestal, 14,
                             {25: [note("chime", 0.6)], 55: ["function atelier:souffles_lampe_cuivre_allume"], 60: [note("chime", 1.0)],
                              75: [note("flute", 1.2)], 95: [note("bell", 0.8, 2)]}),
        }

    return {"f": f, "tick": tick, "reset": reset, "scenes": scenes, "charger": [], "arrivee": arrivee, "objectif": objectif}
