# [claude-build]
"""
souffles_logique_e3.py - les fonctions de datapack de l'etage 3 de la Tour des Souffles (version 4) : la porte du Nid que la cle du Nid ouvre,
l'Aire de la Bourrasque (le combat, la herse de sortie et les trois coffres a la victoire ; l'entree reste ouverte), le Sanctuaire (la
paravoile dans le coffre du Nid, une pour chaque joueur) et le premier envol (a l'atterrissage sur la plateforme 11, les quatre courants du Grand
Souffle se levent l'un apres l'autre). Les cinematiques : la victoire, la paravoile, l'envol. Aucun texte qui donne une solution.

Le combat (dossier § 7.2) : la Bourrasque est une Brise de Minecraft sans cerveau (NoAI), dont le datapack tient les mouvements.
  1 · les rafales (20 s) : elle tourne a 9 blocs, intouchable ; des courants d'air poussent vers le bassin ;
  2 · elle boit (6 s) : elle descend a la surface du bassin ; touchable : le tourbillon de la cape, par-dessous, lui dechire le manteau
      (12 points de vie perdus d'un coup : on passe a la phase 3 tout de suite) ; sinon elle remonte ;
  3 · a nu (7 s) : sonnee au-dessus d'un mat, touchable : on s'y tire au grappin (l'ancrage du mat est pose pour le combat) et on frappe.
Sous la moitie de sa vie, l'eau du bassin tourne pendant qu'elle boit (sauf juste sous elle). Vaincue : le vent tombe, la herse de sortie se
leve, trois coffres apparaissent. Si tous les joueurs quittent l'Aire, le combat recommence.
construire(infos, txt, pos) rend {"f", "tick", "reset", "scenes", "charger"} comme souffles_logique_e1 et _e2.
"""
import math

COMPTEURS = ("nidporte", "aire", "boss", "phase", "pt", "pv", "hp", "diff", "ang", "mat", "sanct", "parav", "rempli", "vide", "envol", "parmsg")
PV_MAX = 80
DUREES = {1: 400, 2: 120, 3: 140}                                # phases 1, 2 et 3, en ticks
DECHIRURE = 12                                                   # points de vie perdus pendant « elle boit » : le manteau est dechire
POSITIONS_ORBITE = 72                                            # une position tous les 5 degres
LORE_PARAVOILE = (r'''[minecraft:lore=["{\"text\":\"Plane au-dessus du vide : saute, puis ouvre-la en l'air avec Espace\",'''
                  r'''\"color\":\"gray\",\"italic\":false}","{\"text\":\"Au dos (case Back), elle s'ouvre même le grappin en main\",'''
                  r'''\"color\":\"gray\",\"italic\":false}"]]''')
BOSS = (f'{{NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Tags:["souffles_boss","souffles_mob"],CustomName:\'{{"text":"La Bourrasque","color":"aqua"}}\','
        f'CustomNameVisible:1b,Health:{PV_MAX}.0f,attributes:[{{id:"minecraft:generic.max_health",base:{PV_MAX}.0}}]}}')


def _fichier(titre, *lignes):
    return "\n".join([f"# [claude-build] {titre}", *lignes]) + "\n"


def construire(infos, txt, pos):
    e = infos["etage3"]
    aire = e["aire"]
    cx, cz = aire["centre"]
    f, tick, reset = {}, [], []
    y_pieds = infos["plateformes"]["aire"]["y"] + 1

    def zone(boite):
        x0, y0, z0, x1, y1, z1 = boite
        c = pos((x0, y0, z0))
        return f"x={c[0]},y={c[1]},z={c[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"

    def apparition(p):
        return f"{' '.join(str(int(v // 1)) for v in pos(p[:3]))} {p[3]}"

    def xyz(p, dy=0.0):
        return " ".join(str(v) for v in pos((p[0] + 0.5, p[1] + dy, p[2] + 0.5)))

    def mondial(x, y, z):
        return " ".join(str(v) for v in pos((x, y, z)))

    sur_etape = lambda minimum, maximum: f"execute if score #etape souffles matches {minimum}..{maximum} run "      # noqa: E731
    boss = "@e[type=minecraft:breeze,tag=souffles_boss,limit=1]"
    sans_scene = "if score #t cine matches 0"
    # -------------------------------------------------------------------------------------------- la porte du Nid
    porte = e["porte_nid"]
    bas, haut = porte["cases"]
    etat = lambda moitie, ouverte: f"minecraft:iron_door[facing=west,half={moitie},hinge=left,open={ouverte},powered=false]"   # noqa: E731

    def poser_la_porte(ouverte):
        """Voir souffles_logique_e2 : une porte se pose par ses deux moities, retirees d'abord (le haut en premier)."""
        return [f"setblock {txt(haut)} minecraft:air", f"setblock {txt(bas)} minecraft:air", f"setblock {txt(bas)} {etat('lower', ouverte)}",
                f"setblock {txt(haut)} {etat('upper', ouverte)}"]

    f["souffles_porte_nid"] = _fichier(
        "La cle du Nid est dans l'inventaire de quelqu'un tout pres de la porte du Nid : elle s'ouvre, pour de bon.",
        "scoreboard players set #nidporte souffles 1", *poser_la_porte("true"), "function atelier:souffles_expl_porte_nid",
        f"playsound minecraft:block.iron_door.open block @a {xyz(bas)} 3 0.6", f"particle minecraft:cloud {xyz(bas, 1.0)} 0.5 0.8 0.5 0.02 24",
        sur_etape(0, 10) + "scoreboard players set #etape souffles 11")
    tick.append(f"execute if score #nidporte souffles matches 0 positioned {xyz(bas)} if entity @a[distance=..3.5,gamemode=!spectator,"
                'nbt={Inventory:[{id:"donjon:cle_nid"}]}] run function atelier:souffles_porte_nid')
    reset += poser_la_porte("false")
    # -------------------------------------------------------------------------------------------- la herse de sortie et les mats
    barreaux = "minecraft:iron_bars[east=true,west=true]"                                # le chemin va du sud au nord : la herse court d'est en ouest
    herse = aire["sortie"]                                                              # l'entree reste ouverte : seule la sortie a une herse
    f["souffles_herse_sortie_ferme"] = _fichier("La herse de sortie de l'Aire tombe.", *[f"setblock {txt(c)} {barreaux}" for c in herse],
                                                f"playsound minecraft:block.iron_door.close block @a {xyz(herse[5])} 4 0.6",
                                                f"playsound minecraft:block.chain.fall block @a {xyz(herse[5])} 3 0.7")
    f["souffles_herse_sortie_ouvre"] = _fichier("La herse de sortie de l'Aire se leve.", *[f"setblock {txt(c)} minecraft:air" for c in herse],
                                                f"playsound minecraft:block.iron_door.open block @a {xyz(herse[5])} 4 0.6",
                                                f"playsound minecraft:block.chain.break block @a {xyz(herse[5])} 3 0.7")
    f["souffles_mats_prets"] = _fichier("Les quatre mats de l'Aire prennent leur ancrage pour le combat.",
                                        *[f"setblock {txt(a)} donjon:ancrage" for a in aire["ancres_mats"]],
                                        *[f"playsound minecraft:block.chain.place block @a {xyz(a)} 3 0.8" for a in aire["ancres_mats"]])
    f["souffles_mats_repos"] = _fichier("Les mats retrouvent leur tete inerte.",
                                        *[f"setblock {txt(a)} minecraft:lightning_rod[facing=up,powered=false]" for a in aire["ancres_mats"]])
    # -------------------------------------------------------------------------------------------- le vent de l'Aire et le bassin
    r = aire["rayon"] - 2
    bouches = (((cx - r, cz - r, cx - 9, cz + r), "east"), ((cx + 9, cz - r, cx + r, cz + r), "west"),
               ((cx - 8, cz - r, cx + 8, cz - 9), "south"), ((cx - 8, cz + 9, cx + 8, cz + r), "north"))
    f["souffles_vent_aire_on"] = _fichier(
        "Les rafales : de l'air pousse vers le bassin depuis les quatre bords de l'Aire.",
        *[f"fill {txt((x0, y_pieds, z0))} {txt((x1, y_pieds + 3, z1))} donjon:courant_air[facing={sens},force=2] replace minecraft:air"
          for (x0, z0, x1, z1), sens in bouches])
    f["souffles_vent_aire_off"] = _fichier(
        "Le vent tombe sur l'Aire.", *[f"fill {txt((x0, y_pieds, z0))} {txt((x1, y_pieds + 3, z1))} minecraft:air replace donjon:courant_air"
                                       for (x0, z0, x1, z1), sens in bouches])
    bx0, bx1, bz0, bz1 = aire["bassin"]
    bassin = f"{txt((bx0, y_pieds - 5, bz0))} {txt((bx1, y_pieds - 1, bz1))}"
    centre_bassin = ((bx0 + bx1 + 1) // 2 - 1, (bz0 + bz1 + 1) // 2 - 1)
    calme = f"{txt((centre_bassin[0] - 1, y_pieds - 5, centre_bassin[1] - 1))} {txt((centre_bassin[0] + 2, y_pieds - 1, centre_bassin[1] + 2))}"
    f["souffles_bassin_tourne"] = _fichier(
        "L'eau du bassin tourne (courant vers l'est), sauf un carre calme au milieu, juste sous la Bourrasque.",
        f"fill {bassin} donjon:courant_pertuis[facing=east,vitesse=8,waterlogged=true] replace minecraft:water",
        f"fill {calme} minecraft:water replace donjon:courant_pertuis")
    f["souffles_bassin_calme"] = _fichier("L'eau du bassin retombe.", f"fill {bassin} minecraft:water replace donjon:courant_pertuis")
    # -------------------------------------------------------------------------------------------- le combat
    f["souffles_aire_atteinte"] = _fichier(
        "La porte franchie : les mats prennent leur ancrage et la Bourrasque apparait. Ni herse d'entree ni cinematique (Luca, 4/12).",
        "scoreboard players set #aire souffles 1", sur_etape(0, 11) + "scoreboard players set #etape souffles 12", "function atelier:souffles_expl_aire",
        "function atelier:souffles_mats_prets", f"kill @e[type=minecraft:breeze,tag=souffles_boss]",
        f"summon minecraft:breeze {mondial(cx + 9.0, y_pieds + 4.5, cz + 0.5)} {BOSS}",
        f"spawnpoint @a {apparition(infos['plateformes']['aire']['perche'])}", "function atelier:souffles_bourrasque_debut")
    # deux boites : on entre en combat une fois la porte passee ; on ne le quitte que parti pour de bon (mats, bassin et seuil compris)
    tick.append(f"execute if score #aire souffles matches 0 if score #boss souffles matches 0 if entity @a[{zone(aire['declenche'])},gamemode=!spectator] "
                "run function atelier:souffles_aire_atteinte")
    f["souffles_bourrasque_debut"] = _fichier("Le combat commence : phase 1, les rafales.", "scoreboard players set #boss souffles 1",
                                              "scoreboard players set #pt souffles 0", "scoreboard players set #ang souffles 0",
                                              "scoreboard players set #mat souffles 0", "function atelier:souffles_phase_1")
    f["souffles_phase_1"] = _fichier("Phase 1 : les rafales (20 s). Elle tourne, intouchable ; le vent pousse vers le bassin.",
                                     "scoreboard players set #phase souffles 1", "scoreboard players set #pt souffles 0",
                                     f"data merge entity {boss} {{Invulnerable:1b}}", "function atelier:souffles_bassin_calme", "function atelier:souffles_vent_aire_on",
                                     f"playsound minecraft:entity.breeze.idle_air hostile @a {mondial(cx + 0.5, y_pieds + 4, cz + 0.5)} 4 0.6")
    f["souffles_phase_2"] = _fichier(
        "Phase 2 : elle boit (6 s). Elle descend au bassin, touchable ; le tourbillon, par-dessous, lui dechire le manteau.",
        "scoreboard players set #phase souffles 2", "scoreboard players set #pt souffles 0", "function atelier:souffles_vent_aire_off",
        f"data merge entity {boss} {{Invulnerable:0b}}", f"execute store result score #pv souffles run data get entity {boss} Health",
        f"execute if score #pv souffles matches ..{PV_MAX // 2} run function atelier:souffles_bassin_tourne",
        f"tp {boss} {mondial(centre_bassin[0] + 0.5, y_pieds + 1.4, centre_bassin[1] + 0.5)}",
        f"playsound minecraft:entity.breeze.inhale hostile @a {mondial(centre_bassin[0] + 0.5, y_pieds, centre_bassin[1] + 0.5)} 4 0.8")
    f["souffles_phase_3"] = _fichier(
        "Phase 3 : a nu (7 s). Sans manteau, elle remonte au-dessus d'un mat, sonnee ; on s'y tire au grappin et on frappe.",
        "scoreboard players set #phase souffles 3", "scoreboard players set #pt souffles 0", "function atelier:souffles_bassin_calme",
        f"data merge entity {boss} {{Invulnerable:0b}}",
        *[f"execute if score #mat souffles matches {k} run tp {boss} {mondial(mx + 0.5, aire['ancres_mats'][k][1] + 1.0, mz + 0.5)}"        # a portee d'epee d'un joueur tire au mat
          for k, (mx, mz) in enumerate(aire["mats"])],
        f"playsound minecraft:entity.breeze.hurt hostile @a {mondial(cx + 0.5, y_pieds + 4, cz + 0.5)} 4 0.5",
        f"particle minecraft:cloud {mondial(cx + 0.5, y_pieds + 6, cz + 0.5)} 6 3 6 0.05 120")
    orbite = [f"execute if score #ang souffles matches {k} run tp {boss} "
              f"{mondial(cx + 0.5 + 9 * math.cos(2 * math.pi * k / POSITIONS_ORBITE), y_pieds + 4.5, cz + 0.5 + 9 * math.sin(2 * math.pi * k / POSITIONS_ORBITE))}"
              for k in range(POSITIONS_ORBITE)]
    f["souffles_bourrasque_orbite"] = _fichier("Phase 1 : un pas sur le cercle de 9 blocs (toutes les 3 ticks).", *orbite,
                                               f"execute as {boss} at @s run tp @s ~ ~ ~ facing {mondial(cx + 0.5, y_pieds + 4, cz + 0.5)}")
    f["souffles_bourrasque_tick"] = _fichier(
        "Chaque tick du combat (jamais pendant une cinematique) : la mort de la Bourrasque, le chronometre, la phase en cours.",
        "execute unless score #boss souffles matches 1 run return 0", f"execute unless entity {boss} run function atelier:souffles_bourrasque_vaincue",
        "execute unless score #boss souffles matches 1 run return 0", "scoreboard players add #pt souffles 1",
        f"execute if score #phase souffles matches 1 if score #pt souffles matches {DUREES[1]}.. run function atelier:souffles_phase_2",
        f"execute if score #phase souffles matches 2 if score #pt souffles matches {DUREES[2]}.. run function atelier:souffles_phase_1",
        f"execute if score #phase souffles matches 3 if score #pt souffles matches {DUREES[3]}.. run function atelier:souffles_mat_suivant",
        "execute if score #phase souffles matches 1 run function atelier:souffles_phase_1_pas",
        "execute if score #phase souffles matches 2 run function atelier:souffles_phase_2_pas")
    f["souffles_phase_1_pas"] = _fichier("Un tick de rafales : un pas sur le cercle tous les 3 ticks.",
                                         "scoreboard players operation #hp souffles = #pt souffles", "scoreboard players operation #hp souffles %= #trois souffles",
                                         "execute if score #hp souffles matches 0 run scoreboard players add #ang souffles 1",
                                         f"execute if score #ang souffles matches {POSITIONS_ORBITE}.. run scoreboard players set #ang souffles 0",
                                         "execute if score #hp souffles matches 0 run function atelier:souffles_bourrasque_orbite")
    f["souffles_phase_2_pas"] = _fichier(
        "Un tick de « elle boit » : le manteau est-il dechire ? (12 points de vie perdus depuis le debut de la phase).",
        f"execute store result score #hp souffles run data get entity {boss} Health", "scoreboard players operation #diff souffles = #pv souffles",
        "scoreboard players operation #diff souffles -= #hp souffles",
        f"execute if score #diff souffles matches {DECHIRURE}.. run function atelier:souffles_phase_3")
    f["souffles_mat_suivant"] = _fichier("Fin de la phase 3 : elle change de mat, puis les rafales reprennent.", "scoreboard players add #mat souffles 1",
                                         "execute if score #mat souffles matches 4.. run scoreboard players set #mat souffles 0",
                                         "function atelier:souffles_phase_1")
    tick.append(f"execute if score #boss souffles matches 1 {sans_scene} if entity @a[{zone(aire['zone'])}] run function atelier:souffles_bourrasque_tick")
    f["souffles_bourrasque_recommence"] = _fichier(
        "Tous les joueurs ont quitte l'Aire : le combat recommencera quand l'un d'eux y rentrera.",
        "scoreboard players set #boss souffles 0", "scoreboard players set #aire souffles 0", "scoreboard players set #phase souffles 0",
        "kill @e[type=minecraft:breeze,tag=souffles_boss]", "function atelier:souffles_vent_aire_off", "function atelier:souffles_bassin_calme",
        "function atelier:souffles_mats_repos")
    tick.append(f"execute if score #boss souffles matches 1 {sans_scene} unless entity @a[{zone(aire['zone'])}] run function atelier:souffles_bourrasque_recommence")
    reset += ["kill @e[type=minecraft:breeze,tag=souffles_boss]", "function atelier:souffles_vent_aire_off", "function atelier:souffles_bassin_calme",
              "function atelier:souffles_mats_repos", *[f"setblock {txt(c)} {barreaux}" for c in aire["sortie"]], "tag @a remove souffles_paravoile"]
    # -------------------------------------------------------------------------------------------- la victoire
    coffres = [(cx + dx, y_pieds, cz - 12) for dx in (-4, 0, 4)]
    f["souffles_bourrasque_vaincue"] = _fichier(
        "La Bourrasque est vaincue : le vent tombe, la herse de sortie se leve, trois coffres apparaissent (vides pour l'instant).",
        "scoreboard players set #boss souffles 2", "scoreboard players set #phase souffles 0", "function atelier:souffles_vent_aire_off",
        "function atelier:souffles_bassin_calme", sur_etape(0, 12) + "scoreboard players set #etape souffles 13",
        "function atelier:souffles_expl_bourrasque_vaincue", "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_bourrasque",
        "execute unless score #libre cine matches 0 run function atelier:souffles_herse_sortie_ouvre",
        "execute unless score #libre cine matches 0 run function atelier:souffles_coffres_aire")
    f["souffles_coffres_aire"] = _fichier("Les trois coffres de la victoire apparaissent (vides pour l'instant).",
                                          *[f"setblock {txt(c)} minecraft:chest[facing=south]" for c in coffres],
                                          *[f"particle minecraft:happy_villager {xyz(c, 0.8)} 0.4 0.4 0.4 0 16" for c in coffres])
    reset += [f"setblock {txt(c)} minecraft:air" for c in coffres]
    # -------------------------------------------------------------------------------------------- le Sanctuaire et la paravoile
    s = e["sanctuaire"]
    f["souffles_sanctuaire_atteint"] = _fichier(
        "La premiere fois qu'on entre au Sanctuaire : l'objectif et le point de reapparition.", "scoreboard players set #sanct souffles 1",
        sur_etape(0, 13) + "scoreboard players set #etape souffles 14", "function atelier:souffles_expl_sanctuaire",
        f"spawnpoint @a {apparition(infos['plateformes']['sanctuaire']['perche'])}")
    tick.append(f"execute if score #sanct souffles matches 0 if score #boss souffles matches 2 if entity @a[{zone(s['zone'])},gamemode=!spectator] "
                "run function atelier:souffles_sanctuaire_atteint")
    coffre = txt(s["coffre"])
    dedans = f'data block {coffre} Items[{{id:"donjon:paravoile"}}]'
    f["souffles_paravoile_coffre"] = _fichier(
        "La paravoile attend au milieu du coffre du Nid : a la victoire, puis quand un autre joueur le trouve vide.",
        f"item replace block {coffre} container.13 with donjon:paravoile{LORE_PARAVOILE}", "scoreboard players set #rempli souffles 1",
        "scoreboard players set #vide souffles 0")
    f["souffles_paravoile_prise"] = _fichier(
        "Un joueur a pris sa paravoile (une fois par joueur) ; la premiere fois, la cinematique.",
        "tag @s add souffles_paravoile", "function atelier:souffles_expl_paravoile",
        "scoreboard players set #etape souffles 15", "scoreboard players set #parmsg souffles 0",
        "playsound minecraft:ui.toast.challenge_complete player @s ~ ~ ~ 1 1",
        "execute if score #parav souffles matches 0 run function atelier:souffles_paravoile_premiere")
    f["souffles_paravoile_premiere"] = _fichier(
        "La premiere paravoile donnee : la cinematique du coffre du Nid (tout de suite si une autre scene est en cours).",
        "scoreboard players set #parav souffles 1", "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_paravoile")
    # la prise d'abord : une paravoile sortie d'un maj-clic compte avant qu'on regarnisse le coffre. Une paravoile tenue au curseur n'est pas
    # encore dans l'inventaire : on ne regarnit donc qu'apres une premiere prise reelle (#parav), et 3 s plus tard.
    tick += ['execute if score #boss souffles matches 2 as @a[tag=!souffles_paravoile,gamemode=!spectator,'
             'nbt={Inventory:[{id:"donjon:paravoile"}]}] at @s run function atelier:souffles_paravoile_prise',
             f"execute if score #boss souffles matches 2 if score #rempli souffles matches 0 if block {coffre} minecraft:chest "
             "run function atelier:souffles_paravoile_coffre",
             f"execute if {dedans} run scoreboard players set #vide souffles 0",
             f"execute if score #boss souffles matches 2 if score #rempli souffles matches 1 if score #parav souffles matches 1.. unless {dedans} "
             f"positioned {xyz(s['coffre'])} if entity @a[distance=..8,tag=!souffles_paravoile,gamemode=!spectator] "
             "run scoreboard players add #vide souffles 1",
             "execute if score #vide souffles matches 60.. run function atelier:souffles_paravoile_coffre"]
    reset.append(f"data remove block {coffre} Items")
    # « Tu as la paravoile... » s'efface 7 s apres la prise (Luca, 4/12) ; les ticks de la cinematique, qui cache l'ecran, ne comptent pas.
    # L'objectif cesse de l'afficher a 140 (voir souffles_objectif) ; au premier tick on l'envoie sans attendre son tour.
    efface = f"execute if score #etape souffles matches 15 {sans_scene} if score #parmsg souffles matches "
    tick += [f"{efface}..140 run scoreboard players add #parmsg souffles 1",
             f"{efface}1 run scoreboard players set #obj souffles 40",
             f'{efface}140 run title @a[tag=!cine] actionbar {{"text":""}}']
    # -------------------------------------------------------------------------------------------- le premier envol et le Grand Souffle
    grand = [c for c in infos["courants"] if c["groupe"] == "grand"]
    for k, c in enumerate(grand, start=1):
        x0, y0, z0, x1, y1, z1 = c["boite"]
        f[f"souffles_grand_on_{k}"] = _fichier(
            f"Le courant {k} du mat se leve.", f"fill {txt((x0, y0, z0))} {txt((x1, y1, z1))} donjon:courant_air[facing=up,force=2] replace minecraft:air",
            f"setblock {txt(c['temoin'])} donjon:manche_a_air[facing={c['temoin_face']},force=2]",
            f"playsound minecraft:block.beacon.activate master @a {xyz(c['temoin'])} 4 {0.8 + 0.15 * k:.2f}",
            f"particle minecraft:cloud {xyz(c['temoin'], 1.0)} 0.5 1 0.5 0.05 30")
    levier = infos["leviers_grand"][0]
    f["souffles_grand_fin"] = _fichier(
        "Le dernier courant s'est leve : le Grand Souffle est reveille (son levier, sur la corniche, passe en position haute).",
        "scoreboard players set #grand souffles 1", f"setblock {txt(levier)} donjon:levier_girouette[face=floor,facing=north,powered=true]",
        f"playsound minecraft:entity.ender_dragon.growl master @a {xyz(levier)} 6 0.5")
    p11 = e["plateforme_11"]
    f["souffles_envol_atteint"] = _fichier(
        "La premiere fois qu'on se pose sur la plateforme du premier envol : l'objectif, puis le Grand Souffle se leve (cinematique).",
        "scoreboard players set #envol souffles 1", sur_etape(0, 15) + "scoreboard players set #etape souffles 16", "function atelier:souffles_expl_envol",
        "scoreboard players operation #libre cine = #t cine", "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_envol",
        "execute unless score #libre cine matches 0 run function atelier:souffles_grand_tous")
    f["souffles_grand_tous"] = _fichier("Les quatre courants se levent l'un apres l'autre (sans cinematique : tous ensemble).",
                                        *[f"function atelier:souffles_grand_on_{k}" for k in range(1, len(grand) + 1)], "function atelier:souffles_grand_fin")
    tick.append(f"execute if score #envol souffles matches 0 if score #boss souffles matches 2 if entity @a[{zone(p11['zone'])},gamemode=!spectator] "
                "run function atelier:souffles_envol_atteint")

    def scenes(scene, note):
        return {
            # la victoire : la herse de sortie se leve, les trois coffres apparaissent
            "bourrasque": scene((cx - 10.5, y_pieds + 8.0, cz - 14.5), (cx + 6.5, y_pieds + 12.0, cz + 8.5), 0.5, 120, (cx, y_pieds, cz), 30,
                                {30: ["function atelier:souffles_herse_sortie_ouvre"], 60: ["function atelier:souffles_coffres_aire"],
                                 70: [note("chime", 1.0)], 95: [note("chime", 1.3)]}),
            # le coffre du Nid, vu de la fenetre : la paravoile
            "paravoile": scene((s["coffre"][0] + 0.5, s["coffre"][1] + 1.0, s["coffre"][2] + 0.5), (s["coffre"][0] + 9.5, s["coffre"][1] + 4.0, s["coffre"][2] + 6.5),
                               0.4, 100, (s["coffre"][0], s["coffre"][1], s["coffre"][2]), 24,
                               {20: [note("chime", 0.8)], 50: [note("flute", 1.0)], 80: [note("flute", 1.4)]}),
            # le premier envol : de la plateforme, le regard monte le long du mat ; un a un, les quatre courants se levent
            "envol": scene((3.5, 80.0, 3.5), (p11["boite"][1] - 1.5, 60.5, p11["boite"][3] - 0.5), 0.55, 160, (16, 55, 1), 26,
                           {15: ["function atelier:souffles_grand_on_1"], 45: ["function atelier:souffles_grand_on_2"],
                            75: ["function atelier:souffles_grand_on_3"], 105: ["function atelier:souffles_grand_on_4"],
                            130: ["function atelier:souffles_grand_fin"]}),
        }

    return {"f": f, "tick": tick, "reset": reset, "scenes": scenes, "charger": ["scoreboard players set #trois souffles 3"]}
