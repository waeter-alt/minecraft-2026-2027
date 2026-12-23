# [claude-build]
"""
souffles_logique_e2.py - les fonctions de datapack de l'etage 2 de la Tour des Souffles (version 3) : la porte d'etain que la cle ouvre, la
Citerne Haute (les trois noyes, la cinematique), le Carillon (squelettes et Brise, les quatre boutons qui basculent les cinq fanions, le
coffre de la cle du Nid) et leurs cinematiques. Aucun texte qui donne une solution.
Les boutons-carillons sont des impulsions : un appui = un seul basculement, meme si le bouton reste enfonce plusieurs ticks. Les fanions
sont des manches a air (molles ou tendues). La table des boutons est celle du dossier (souffles_carillon.py).
construire(infos, txt, pos) rend {"f": fonctions, "tick": lignes du tick, "reset": lignes de remise a zero, "scenes": fabrique de scenes,
"charger": lignes du chargement}.
"""
import souffles_carillon as car
import souffles_monstres as mon

COMPTEURS = ("etain", "citerne", "carillon", "nid", "bA", "bB", "bC", "bD", "f0", "f1", "f2", "f3", "f4")
LORE_NID = r'''components:{"minecraft:lore":["{\"text\":\"Ouvre la porte du Nid, au Carillon\",\"color\":\"gray\",\"italic\":false}"]}'''
LETTRES = "ABCD"


def _fichier(titre, *lignes):
    return "\n".join([f"# [claude-build] {titre}", *lignes]) + "\n"


def construire(infos, txt, pos):
    e = infos["etage2"]
    f, tick, reset = {}, [], []

    def zone(boite):
        x0, y0, z0, x1, y1, z1 = boite
        c = pos((x0, y0, z0))
        return f"x={c[0]},y={c[1]},z={c[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"

    def apparition(p):
        return f"{' '.join(str(int(v // 1)) for v in pos(p[:3]))} {p[3]}"

    def xyz(p, dy=0.0):
        return " ".join(str(v) for v in pos((p[0] + 0.5, p[1] + dy, p[2] + 0.5)))

    sur_etape = lambda minimum, maximum: f"execute if score #etape souffles matches {minimum}..{maximum} run "      # noqa: E731
    # -------------------------------------------------------------------------------------------- la porte d'etain
    porte = e["porte"]
    bas, haut = porte["cases"]
    etat = lambda moitie, ouverte: (f"minecraft:iron_door[facing=north,half={moitie},hinge=left,open={ouverte},powered=false]")  # noqa: E731

    def poser_la_porte(ouverte):
        """Une porte se pose par ses deux moities : chacune reprend l'etat de l'autre (le jeu refuse « Could not set the block » si l'autre
        est encore la, vue sur le serveur d'essai), donc on retire les deux d'abord, le bas en premier : retirer le haut
        casse le bas, qui lache l'objet porte en fer (Luca, 10/12) ; le haut, lui, tombe sans rien lacher."""
        return [f"setblock {txt(bas)} minecraft:air", f"setblock {txt(haut)} minecraft:air",
                f"setblock {txt(bas)} {etat('lower', ouverte)}", f"setblock {txt(haut)} {etat('upper', ouverte)}"]

    f["souffles_porte_etain"] = _fichier(
        "La cle d'etain est dans l'inventaire de quelqu'un tout pres de la porte du sud de la salle des soufflets : elle s'ouvre, pour de bon.",
        "scoreboard players set #etain souffles 1", *poser_la_porte("true"), "function atelier:souffles_expl_porte_etain",
        f"playsound minecraft:block.iron_door.open block @a {xyz(bas)} 3 0.7", f"particle minecraft:cloud {xyz(bas, 1.0)} 0.5 0.8 0.5 0.02 24",
        sur_etape(0, 6) + "scoreboard players set #etape souffles 7")
    tick.append(f"execute if score #etain souffles matches 0 positioned {xyz(bas)} if entity @a[distance=..3.5,gamemode=!spectator,"
                'nbt={Inventory:[{id:"donjon:cle_etain"}]}] run function atelier:souffles_porte_etain')
    reset += poser_la_porte("false")
    # -------------------------------------------------------------------------------------------- la Citerne Haute
    c = e["citerne"]
    f["souffles_citerne_atteinte"] = _fichier(
        "La premiere fois qu'on arrive a l'embarcadere : l'objectif, le point de reapparition, trois noyes dans le bassin, la cinematique.",
        "scoreboard players set #citerne souffles 1", sur_etape(0, 7) + "scoreboard players set #etape souffles 8",
        "function atelier:souffles_expl_citerne", f"spawnpoint @a {apparition(infos['plateformes']['embarcadere']['perche'])}",
        *[f"summon minecraft:drowned {xyz(p)} {{PersistenceRequired:1b,Tags:[\"souffles_mob\"]}}" for p in c["noyes"] for _ in range(mon.RENFORT)],
        "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_citerne")
    tick.append(f"execute if score #citerne souffles matches 0 if entity @a[{zone(c['zone'])},gamemode=!spectator] "
                "run function atelier:souffles_citerne_atteinte")
    # -------------------------------------------------------------------------------------------- le toit
    toit = e["toit"]                                    # qui s'y pose (de l'Aire, en planant) repart comme apres une chute dans le vide
    tick += [f"execute as @a[{zone(b)},gamemode=!spectator,gamemode=!creative] at @s unless entity @s[{zone(toit['sauf'])}] "
             "run function atelier:souffles_rattrape" for b in toit["boites"]]
    # -------------------------------------------------------------------------------------------- le Carillon
    k = e["carillon"]
    f["souffles_carillon_atteint"] = _fichier(
        "La premiere fois qu'on entre au Carillon : l'objectif, le point de reapparition, deux squelettes et une Brise.",
        "scoreboard players set #carillon souffles 1", sur_etape(0, 8) + "scoreboard players set #etape souffles 9",
        "function atelier:souffles_expl_carillon", f"spawnpoint @a {apparition(infos['plateformes']['carillon']['perche'])}",
        *[f"summon minecraft:skeleton {xyz(p)} {mon.SQUELETTE}" for p in k["squelettes"] for _ in range(mon.RENFORT)],
        *[f'summon minecraft:breeze {xyz(k["brise"])} {{PersistenceRequired:1b,Tags:["souffles_mob","souffles_brise"]}}' for _ in range(mon.RENFORT)])
    tick.append(f"execute if score #carillon souffles matches 0 if entity @a[{zone(k['zone'])},gamemode=!spectator] "
                "run function atelier:souffles_carillon_atteint")
    boutons, fanions = k["boutons"], k["fanions"]
    maj = []
    for i, p in enumerate(fanions):
        maj += [f"execute if score #f{i} souffles matches 1 run setblock {txt(p)} donjon:manche_a_air[facing=east,force=2]",
                f"execute if score #f{i} souffles matches 0 run setblock {txt(p)} donjon:manche_a_air[facing=east,force=0]"]
    tous = " ".join(f"if score #f{i} souffles matches 1" for i in range(car.FANIONS))
    f["souffles_fanions"] = _fichier(
        "Les cinq fanions prennent le vent (tendus) ou l'abandonnent (mous) selon leur etat ; les cinq au vent : la reussite, une seule fois.",
        *maj, f"execute {tous} if score #nid souffles matches 0 run function atelier:souffles_carillon_reussi")
    lecture = []
    for j, p in enumerate(boutons):
        lettre = LETTRES[j]
        enfonce = f"block {txt(p)} donjon:bouton_carillon[powered=true]"
        f[f"souffles_bouton_{lettre.lower()}"] = _fichier(
            f"Le bouton {lettre} est enfonce : il bascule ses fanions (un appui, un basculement).", f"scoreboard players set #b{lettre} souffles 1",
            *[line for fan in car.BOUTONS[j] for line in (f"scoreboard players add #f{fan} souffles 1",
                                                           f"scoreboard players operation #f{fan} souffles %= #deux souffles")],
            "function atelier:souffles_fanions",
            f"playsound minecraft:block.note_block.chime block @a {xyz(p, 0.5)} 2 {0.7 + 0.2 * j:.2f}")
        lecture += [f"execute if {enfonce} if score #b{lettre} souffles matches 0 run function atelier:souffles_bouton_{lettre.lower()}",
                    f"execute unless {enfonce} run scoreboard players set #b{lettre} souffles 0"]
    f["souffles_carillon_tick"] = _fichier("Quelqu'un est au Carillon : on lit les quatre boutons.", *lecture)
    tick.append(f"execute if entity @a[{zone(k['zone'])},gamemode=!spectator] run function atelier:souffles_carillon_tick")
    f["souffles_carillon_reussi"] = _fichier(
        "Les cinq fanions sont au vent : la cinematique, puis le coffre de la cle du Nid (tout de suite si une autre scene est en cours).",
        "scoreboard players set #nid souffles 1", "scoreboard players set #etape souffles 10", "function atelier:souffles_expl_cle_nid",
        f"playsound minecraft:block.beacon.power_select master @a {xyz(k['coffre'], 3)} 4 1.4", "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_carillon",
        "execute unless score #libre cine matches 0 run function atelier:souffles_coffre_nid")
    f["souffles_coffre_nid"] = _fichier(
        "Le coffre de la cle du Nid apparait.",
        f'setblock {txt(k["coffre"])} donjon:coffre_souffles[facing=north]{{Items:[{{Slot:13b,id:"donjon:cle_nid",count:1,{LORE_NID}}}]}} replace',
        f"playsound minecraft:ui.toast.challenge_complete master @a {xyz(k['coffre'])} 2 1",
        f"particle minecraft:happy_villager {xyz(k['coffre'], 0.6)} 0.4 0.4 0.4 0 24")
    for p in k["rappels"]:
        cloche = f"block {txt(p)} donjon:bouton_carillon[powered=true]"
        tick.append(f"execute if {cloche} positioned {txt(p)} as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_haut")
    reset += [f"setblock {txt(p)} donjon:bouton_carillon[face=floor,facing=north,powered=false,rappel=false]" for p in boutons]
    reset += ["function atelier:souffles_fanions", f"setblock {txt(k['coffre'])} minecraft:air"]

    def scenes(scene, note):
        return {
            # la Citerne vue de l'embarcadere : le bassin sous sa voute, jusqu'a la cheminee
            "citerne": scene((-60.5, 54.6, 27.5), (-36.5, 54.6, 27.5), 0.4, 120, (-50, 53, 30), 36,
                             {10: [note("chime", 0.7)], 50: [note("chime", 0.9)], 90: [note("bass", 0.6, 2)]}),
            # le Carillon vu de l'entree : les cinq fanions au vent, puis le coffre
            "carillon": scene((-56.5, 54.0, k["coffre"][2] + 0.5), (-56.5, 55.5, 58.5), 0.35, 120, (-56, 52, 68), 34,
                              {20: [note("chime", 1.0)], 50: [note("chime", 1.2)], 80: ["function atelier:souffles_coffre_nid"],
                               100: [note("bell", 1.0, 2)]}),
        }

    return {"f": f, "tick": tick, "reset": reset, "scenes": scenes, "charger": ["scoreboard players set #deux souffles 2"]}
