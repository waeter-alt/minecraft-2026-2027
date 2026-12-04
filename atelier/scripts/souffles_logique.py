# [claude-build]
"""
souffles_logique.py - les fonctions de datapack de la Tour des Souffles (version 1, du Parvis a la salle des soufflets) : la pose (refaite
d'elle-meme quand la version change), l'arrivee et l'equipement, le pont-levis, la grille de la galerie, les deux roues et ce que la Tour
fait quand elle reprend son souffle, les noyes, la cloche de rappel, l'objectif en barre d'action, le rattrapage des chutes, les quatre
cinematiques. Aucun bloc de commande, aucun texte qui donne une solution.
fonctions(infos, places, bornes, version, txt, pos) rend {nom: texte}. `places` : [(structure, coin monde)] ; `bornes` : la boite du
gabarit ; `txt(p)` : une case du gabarit en coordonnees monde ; `pos(p)` : le meme point (x, y, z reels) en coordonnees monde.
"""
import souffles_explications as ex
import souffles_logique_aile_a as ail
import souffles_logique_aile_b as ailb
import souffles_logique_aile_c as ailc
import souffles_logique_couronne as sommet
import souffles_logique_e1 as e1l
import souffles_logique_e2 as e2l
import souffles_logique_e3 as e3l
import station_cine
import suspendu_cine

OBJECTIFS = ("souffles", "souffles_perche", "cine", "cine_mode")
REGLES = ("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule keepInventory true",
          "gamerule fallDamage false", "gamerule commandBlockOutput false", "gamerule announceAdvancements false", "gamerule spawnRadius 0",
          "difficulty normal", "time set noon", "weather clear")
SONS = ("minecraft:block.amethyst_block.chime", "minecraft:block.note_block.flute")
ELAN_ROUE = 25              # RoueCalcul.DUREE : un clic vaut un coup de tourbillon
ETAPES = ex.ETAPES
COMPTEURS = ("etape", "souffle", "noyes", "pont", "porte", "parvis", "vu", "tic", "obj", "anim", "grand", *e1l.COMPTEURS, *e2l.COMPTEURS, *e3l.COMPTEURS,
              *ail.COMPTEURS, *ailb.COMPTEURS, *ailc.COMPTEURS,
             *sommet.COMPTEURS)


def _commandes_de_zone(bornes, txt, bloc):
    """Des `fill` de 32 de cote (32 768 blocs au plus) sur toute la boite."""
    (x0, y0, z0), (x1, y1, z1) = bornes
    cmds = []
    for a in range(x0, x1 + 1, 32):
        for b in range(y0, y1 + 1, 32):
            for c in range(z0, z1 + 1, 32):
                cmds.append(f"fill {txt((a, b, c))} {txt((min(a + 31, x1), min(b + 31, y1), min(c + 31, z1)))} {bloc}")
    return cmds


def _selecteur(p, y0, y1, pos):
    """La boite dx/dy/dz d'une plateforme, de la hauteur `y0` a `y1` au-dessus de son sol."""
    x0, x1, z0, z1 = p["boite"]
    coin = pos((x0, p["y"] + y0, z0))
    return f"x={coin[0]},y={coin[1]},z={coin[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"


def _zone(boite, pos):
    x0, y0, z0, x1, y1, z1 = boite
    coin = pos((x0, y0, z0))
    return f"x={coin[0]},y={coin[1]},z={coin[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"


def _courants(courants, allume, txt):
    lignes = []
    for c in courants:
        x0, y0, z0, x1, y1, z1 = c["boite"]
        zone = f"fill {txt((x0, y0, z0))} {txt((x1, y1, z1))}"
        if allume:
            lignes.append(f"{zone} donjon:courant_air[facing=up,force=2] replace minecraft:air")
        else:
            lignes.append(f"{zone} minecraft:air replace donjon:courant_air")
        lignes.append(f"setblock {txt(c['temoin'])} donjon:manche_a_air[facing={c['temoin_face']},force={2 if allume else 0}]")
    return lignes


def _fichier(titre, *lignes):
    return "\n".join([f"# [claude-build] {titre}", *lignes]) + "\n"


def _avant(cible, depart, reste, duree):
    """Un travelling avant : la camera avance en ligne droite de `depart` vers `cible` (il en reste `reste`), sans jamais tourner."""
    fin = tuple(cible[i] + (depart[i] - cible[i]) * reste for i in range(3))
    return [(1, depart), (duree, fin)], [(1, cible), (duree, cible)]


def _cinematiques(txt, origine, plus=None):
    def scene(cible, depart, reste, duree, centre, rayon, evenements):
        return {"cles": _avant(cible, depart, reste, duree), "duree": duree, "centre": txt(centre), "rayon": rayon, "evenements": evenements}

    note = station_cine.son
    scenes = {
        # la Tour, vue du ciel, quand on arrive
        "parvis": scene((0.5, 36.0, 0.5), (34.5, 36.5, 86.5), 0.55, 120, (0, 21, 58), 30,
                        {10: [note("flute", 0.6)], 25: ["function atelier:souffles_expl_parvis"], 40: [note("flute", 0.8)],
                         70: [note("flute", 0.9)]}),
        # le regard monte le long du grand arbre
        "puits": scene((0.5, 78.5, -1.5), (7.5, 22.5, 13.5), 0.55, 100, (0, 21, 17), 30,
                       {8: [note("chime", 0.8)], 30: [note("chime", 1.0)], 52: [note("chime", 1.2)]}),
        # la Tour reprend son souffle
        "soufflets": scene((-52.0, 22.5, 0.5), (-31.5, 29.5, 0.5), 0.55, 120, (-40, 22, 0), 26,
                           {4: [note("bass", 0.5, 2)], 44: [note("flute", 1.0, 2)], 84: [note("flute", 1.35, 2)]}),
        # la grille de l'escalier
        "escalier": scene((-29.5, 23.0, -11.5), (-36.5, 27.0, 0.5), 0.45, 90, (-40, 22, 0), 30,
                          {35: ["function atelier:souffles_grille"], 40: [note("bell", 1.0, 2)]}),
    }
    if plus:
        scenes.update(plus(scene, note))
    return {nom.replace("station_", "souffles_"): texte.replace("atelier:station_", "atelier:souffles_")
            for nom, texte in station_cine.fonctions(scenes, origine, suspendu_cine.AFFICHAGE).items()}      # une camera qu'aucun spectateur ne voit


def fonctions(infos, places, bornes, version, txt, pos):
    f = {}
    origine = pos((0, 0, 0))
    plateformes = list(infos["plateformes"].items())
    arrivee = infos["arrivee"]

    def point(p):
        x, y, z, lacet = p
        q = pos((x, y, z))
        return f"{q[0]} {q[1]} {q[2]} {lacet} 0"

    def apparition(p):
        return f"{' '.join(str(int(v)) for v in (c // 1 for c in pos(p[:3])))} {p[3]}"

    puits_perche = infos["plateformes"]["puits"]["perche"]
    etage1 = e1l.construire(infos, txt, pos)
    etage2 = e2l.construire(infos, txt, pos)
    etage3 = e3l.construire(infos, txt, pos)
    aile_a = ail.construire(infos, txt, pos)
    aile_b = ailb.construire(infos, txt, pos)
    aile_c = ailc.construire(infos, txt, pos)
    couronne = sommet.construire(infos, txt, pos)
    # -------------------------------------------------------------------------------------------- le clic sur les roues
    # En aventure, un clic gauche sur un bloc ne part pas du client : chaque roue porte une zone cliquable, qui la lance comme un tourbillon.
    zones_clic, tick_clic = ["kill @e[type=minecraft:interaction,tag=souffles_roue_clic]"], []
    for k, (p, facing) in enumerate(infos["clics_roues"]):
        x, y, z = pos(p)
        nom = f"souffles_roue_clic_{k}"
        zones_clic.append(f'summon minecraft:interaction {x + 0.5} {y} {z + 0.5} {{Tags:["souffles_roue_clic","{nom}"],width:1.8f,height:2.0f,'
                          "response:1b}")
        tick_clic.append(f"execute as @e[type=minecraft:interaction,tag={nom}] if data entity @s attack run function atelier:{nom}")
        libre = f"execute if block {txt(p)} donjon:roue_aubes[fixee=false] run "
        f[nom] = _fichier(
            "Un coup sur cette roue : elle repart, sauf si elle est deja verrouillee.",
            f"{libre}playsound minecraft:block.wooden_trapdoor.open block @a {x} {y} {z} 1.5 0.6",
            f"{libre}playsound minecraft:block.bubble_column.whirlpool_ambient block @a {x} {y} {z} 2 1",
            f"{libre}setblock {txt(p)} donjon:roue_aubes[facing={facing},lancee=true,fixee=false,phase=0,elan={ELAN_ROUE},waterlogged=true]",
            "data remove entity @s attack")
    # -------------------------------------------------------------------------------------------- la pose
    f["souffles_charger"] = _fichier(
        "A chaque chargement : les objectifs ; si le monde n'est pas a cette version de la pose, on repose.",
        *[f"scoreboard objectives add {o} dummy" for o in OBJECTIFS], *etage2["charger"], *etage3["charger"],
        f"execute unless score #version souffles matches {version} run function atelier:souffles_preparer")
    f["souffles_preparer"] = _fichier(
        "Avant la pose : une scene en cours s'arrete, les joueurs flottent en spectateurs (le monde est vide dessous), puis la pose commence.",
        "scoreboard players set #pret souffles 0", "function atelier:souffles_cine_fin", "gamemode spectator @a", "tag @a remove souffles_ici",
        'tellraw @a {"text":"La Tour des Souffles se construit : une vingtaine de secondes, ne mets pas en pause.","color":"gold"}',
        "schedule function atelier:souffles_pose 100t")
    (x0, _, z0), (x1, _, z1) = bornes
    coins = f"{txt((x0, 0, z0)).split()[0]} {txt((x0, 0, z0)).split()[2]} {txt((x1, 0, z1)).split()[0]} {txt((x1, 0, z1)).split()[2]}"
    f["souffles_pose"] = _fichier("Charge toute l'emprise, puis pose.", f"forceload add {coins}", "schedule function atelier:souffles_pose_2 60t")
    vider = _commandes_de_zone(bornes, txt, "minecraft:air")
    # L'eau part d'abord, toute dans le meme tick : on vide par tranches de 32, et l'eau d'une tranche pas encore videe coulerait dans celle
    # qui vient de l'etre (cascades qui restent dans le monde, elles lavent les nuages dessous). Vu a la pose de l'aile B : la frontiere des
    # tranches (x -49 / -48 et -17 / -16) coupait les fosses des soufflets et la citerne.
    f["souffles_pose_eau"] = _fichier("L'eau d'abord, d'un seul coup (voir souffles_pose_2).", *_commandes_de_zone(bornes, txt, "minecraft:air replace minecraft:water"))
    vider[0:0] = ["function atelier:souffles_pose_eau"]
    etapes = [vider[i:i + 12] for i in range(0, len(vider), 12)] + [[f"place template atelier:{nom} {txt(coin)}"] for nom, coin in places]
    for i, cmds in enumerate(etapes):
        suite = f"schedule function atelier:souffles_pose_{i + 3} 2t" if i + 1 < len(etapes) else "schedule function atelier:souffles_pose_fin 20t"
        f[f"souffles_pose_{i + 2}"] = _fichier(f"Pose, etape {i + 1} sur {len(etapes)}.", *cmds, suite)
    f["souffles_pose_fin"] = _fichier(
        "La pose est faite : etat de depart, regles du monde, version retenue.", "kill @e[type=minecraft:item]", *zones_clic,
        *REGLES, "defaultgamemode adventure", f"setworldspawn {apparition(arrivee)}", "function atelier:souffles_reset",
        f"forceload remove {coins}", f"scoreboard players set #version souffles {version}", "scoreboard players set #pret souffles 1",
        'tellraw @a {"text":"La Tour des Souffles est prête.","color":"green"}')
    # -------------------------------------------------------------------------------------------- l'etat de depart
    roues, grille = infos["roues"], infos["grille"]
    roue = lambda r, lancee: (f"setblock {txt(r['pos'])} donjon:roue_aubes[facing={r['facing']},lancee={lancee},fixee={lancee},"       # noqa: E731
                              "phase=0,elan=0,waterlogged=true]")
    soufflet = lambda s, v: f"setblock {txt(s['pos'])} donjon:soufflet[facing={s['facing']},pompe={v}]"                                # noqa: E731
    tuyau = lambda s, v: f"setblock {txt(s['pos'])} donjon:tuyau_orgue[facing={s['facing']},sonne={v}]"                                # noqa: E731
    barreaux = "minecraft:iron_bars[east=true,west=true]"
    f["souffles_reset"] = _fichier(
        "Etat de depart : tout est ferme, endormi, a l'arret ; les joueurs repartent du Parvis.",
        "function atelier:souffles_cine_fin", "schedule clear atelier:souffles_escalier",
        *[f"scoreboard players set #{c} souffles 0" for c in COMPTEURS],
        *[f"setblock {txt(p)} donjon:levier_girouette[face=floor,facing=north,powered=false]" for p in infos["leviers_grand"]],
        "function atelier:souffles_pont_leve", *[f"setblock {txt(c)} {barreaux}" for c in infos["porte"]["cases"]],
        *[f"setblock {txt(c)} {barreaux}" for c in grille], *[roue(r, "false") for r in roues],
        *[soufflet(s, "false") for s in infos["soufflets"]], *[tuyau(s, "false") for s in infos["tuyaux"]],
        "function atelier:souffles_corniche_off", "function atelier:souffles_grand_off", "function atelier:souffles_petit_off",
        "kill @e[type=minecraft:drowned,tag=souffles_noye]", "tag @a remove souffles_ici",
        # les cles repartent (une cle gardee ouvre sa porte toute seule) et l'equipement de depart sera redonne a l'arrivee
        "clear @a donjon:cle_etain", "clear @a donjon:cle_nid", "tag @a remove souffles_kit_v1",
        *etage1["reset"], *etage2["reset"], *etage3["reset"], *aile_a["reset"], *aile_b["reset"], *aile_c["reset"], *couronne["reset"])
    # -------------------------------------------------------------------------------------------- les courants (endormis dans cette version)
    for groupe in ("grand", "petit"):
        liste = [c for c in infos["courants"] if c["groupe"] == groupe]
        f[f"souffles_{groupe}_on"] = _fichier(
            f"Le {groupe} Souffle se leve : ses courants, ses manches tendues.",
            *(["scoreboard players set #grand souffles 1"] if groupe == "grand" else []), *_courants(liste, True, txt),
            *[f"playsound minecraft:block.beacon.activate master @a {txt(c['temoin'])} 3 1.4" for c in liste])
        f[f"souffles_{groupe}_off"] = _fichier(
            f"Le {groupe} Souffle dort : courants retires, manches molles.",
            *(["scoreboard players set #grand souffles 0"] if groupe == "grand" else []), *_courants(liste, False, txt))
    corniche = infos["corniche_souffle"]
    f["souffles_corniche_on"] = _fichier("Le souffle remonte vers la corniche haute de la salle des soufflets.", *_courants([corniche], True, txt),
                                         f"playsound minecraft:block.beacon.activate master @a {txt(corniche['temoin'])} 2 1.2")
    f["souffles_corniche_off"] = _fichier("Le souffle de la corniche haute dort.", *_courants([corniche], False, txt))
    cx0, cy0, cz0, cx1, _, cz1 = corniche["boite"]
    f["souffles_son"] = _fichier(
        "Le son des courants leves, toutes les deux secondes : un carillon au milieu de chacun.", "scoreboard players set #tic souffles 0",
        *[f"execute if score #grand souffles matches 1 run playsound {SONS[k % 2]} ambient @a "
          f"{txt(((c['boite'][0] + c['boite'][3]) // 2, c['boite'][1] + 4, (c['boite'][2] + c['boite'][5]) // 2))} 1.4 {0.7 + 0.15 * k:.2f}"
          for k, c in enumerate(c for c in infos["courants"] if c["groupe"] == "grand")],
        f"execute if score #souffle souffles matches 1 run playsound {SONS[0]} ambient @a "
        f"{txt(((cx0 + cx1) // 2, cy0 + 4, (cz0 + cz1) // 2))} 1.2 0.9")
    # -------------------------------------------------------------------------------------------- le pont-levis et la grille
    pont = infos["pont"]
    levier = lambda p, v: f"block {txt(p)} donjon:levier_girouette[powered={v}]"                                       # noqa: E731
    centre_pont = txt((0, 22, 41))
    f["souffles_pont_baisse"] = _fichier(
        "Le pont-levis s'abaisse pour dix secondes.", "scoreboard players set #pont souffles 200",
        *[f"setblock {txt(c)} minecraft:air" for c in pont["leve"]], *[f"setblock {txt(c)} minecraft:spruce_planks" for c in pont["baisse"]],
        f"playsound minecraft:block.chain.break block @a {centre_pont} 3 0.6", f"playsound minecraft:block.wooden_door.open block @a {centre_pont} 3 0.5")
    f["souffles_pont_leve"] = _fichier(
        "Le pont-levis se releve, le levier avec lui.",
        *[f"setblock {txt(c)} minecraft:air" for c in pont["baisse"]], *[f"setblock {txt(c)} minecraft:spruce_planks" for c in pont["leve"]],
        f"setblock {txt(pont['levier'])} donjon:levier_girouette[face=floor,facing=north,powered=false]",
        f"playsound minecraft:block.wooden_door.close block @a {centre_pont} 3 0.5")
    porte = infos["porte"]
    xs, ys, zs = zip(*porte["cases"])
    seuil = _zone((min(xs), min(ys), min(zs) - 1, max(xs), max(ys), max(zs) + 1), pos)
    f["souffles_porte_ouvre"] = _fichier(
        "La grille de la galerie s'ouvre pour cinq secondes.", "scoreboard players set #porte souffles 100",
        *[f"setblock {txt(c)} minecraft:air" for c in porte["cases"]],
        f"playsound minecraft:block.iron_door.open block @a {txt(porte['cases'][4])} 2 0.7")
    f["souffles_porte_ferme"] = _fichier(
        "La grille se referme, sauf si quelqu'un est dans le passage (elle reessaie une seconde apres).",
        f"execute if entity @a[{seuil},gamemode=!spectator] run scoreboard players set #porte souffles 20",
        *[f"execute unless entity @a[{seuil},gamemode=!spectator] run setblock {txt(c)} {barreaux}" for c in porte["cases"]],
        f"execute unless entity @a[{seuil},gamemode=!spectator] run playsound minecraft:block.iron_door.close block @a {txt(porte['cases'][4])} 2 0.7")
    # -------------------------------------------------------------------------------------------- la salle des soufflets
    f["souffles_puits_atteint"] = _fichier(
        "On est au fond du Puits : nouvel objectif, point de reapparition, le regard vers le haut.", "scoreboard players set #etape souffles 1",
        f"spawnpoint @a {apparition(puits_perche)}", "function atelier:souffles_expl_puits", "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_puits")
    f["souffles_reussite"] = _fichier(
        "Les deux roues tournent ensemble : la Tour reprend son souffle.", "scoreboard players set #souffle souffles 1",
        "scoreboard players set #etape souffles 2", "scoreboard players set #anim souffles 0", *[roue(r, "true") for r in roues],
        "function atelier:souffles_corniche_on", "function atelier:souffles_expl_soufflets",
        f"playsound minecraft:block.beacon.power_select master @a {txt(infos['soufflets'][0]['pos'])} 4 0.6",
        "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_soufflets",
        "schedule function atelier:souffles_escalier 140t")
    f["souffles_escalier"] = _fichier(
        "Apres le reveil des soufflets : la grille de l'escalier (sa cinematique, ou tout de suite si une autre scene est en cours).",
        "execute unless score #souffle souffles matches 1 run return 0", "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_escalier",
        "execute unless score #libre cine matches 0 run function atelier:souffles_grille")
    g = grille[1]
    gx, gy, gz = pos((g[0] + 0.5, g[1] + 0.5, g[2] + 0.5))
    f["souffles_grille"] = _fichier(
        "La grille de l'escalier s'ouvre.", "function atelier:souffles_expl_escalier", *[f"setblock {txt(c)} minecraft:air" for c in grille],
        f"playsound minecraft:block.iron_door.open block @a {txt(g)} 3 0.5", f"particle minecraft:cloud {gx} {gy} {gz} 0.3 1 0.3 0.02 40")
    anime = ["scoreboard players add #anim souffles 1", "execute if score #anim souffles matches 41.. run scoreboard players set #anim souffles 1"]
    for tick, gonfle, son, hauteur in ((1, "true", "minecraft:entity.breeze.inhale", 0.7), (21, "false", "minecraft:entity.breeze.shoot", 0.5)):
        quand = f"execute if score #anim souffles matches {tick} run "
        for k, s in enumerate(infos["soufflets"]):
            anime += [quand + soufflet(s, gonfle), quand + f"playsound {son} block @a {txt(s['pos'])} 0.45 {hauteur + 0.05 * k:.2f}"]
        for k, s in enumerate(infos["tuyaux"]):
            sonne = "true" if (k % 2 == 0) == (gonfle == "true") else "false"
            anime.append(quand + tuyau(s, sonne))
            if sonne == "true":
                anime.append(quand + f"playsound minecraft:block.note_block.flute block @a {txt(s['pos'])} 0.5 {0.6 + 0.12 * k:.2f}")
    f["souffles_anime"] = _fichier("La Tour respire : les soufflets pompent, les tuyaux sonnent (toutes les deux secondes).", *anime)
    f["souffles_noyes"] = _fichier(
        "La premiere fois qu'on entre dans la salle des soufflets : deux noyes dans les fosses.", "scoreboard players set #noyes souffles 1",
        *[f"summon minecraft:drowned {' '.join(str(v) for v in pos((x + 0.5, y, z + 0.5)))} "
          "{PersistenceRequired:1b,Tags:[\"souffles_noye\"]}" for x, y, z in infos["noyes"]])
    f["souffles_rappel"] = _fichier(
        "La cloche de rappel ramene au fond du Puits : elle sonne a sa place, puis le message dit ou l'on arrive (sans lui on ne saurait pas).",
        "playsound minecraft:block.bell.use block @a ~ ~ ~ 2 1.0", "effect give @s minecraft:resistance 3 4 true", f"tp @s {point(puits_perche)}",
        'title @s actionbar {"text":"Tu reviens au fond du Puits","color":"gold"}',
        "execute at @s run playsound minecraft:block.bell.use player @s ~ ~ ~ 1 1.2")
    # -------------------------------------------------------------------------------------------- l'arrivee, l'objectif, les chutes
    f["souffles_arrivee"] = _fichier(
        "Un joueur arrive (ou revient apres une nouvelle pose) : mode aventure, le Parvis, l'equipement, puis la Tour montree une fois.",
        "tag @s add souffles_ici", "gamemode adventure @s", f"tp @s {point(arrivee)}", f"spawnpoint @s {apparition(arrivee)}",
        f"execute if score #etape souffles matches 1.. run spawnpoint @s {apparition(puits_perche)}",
        f"execute if score #etape souffles matches 3.. run spawnpoint @s {apparition(infos['plateformes']['galerie1']['perche'])}",
        f"execute if score #etape souffles matches 8.. run spawnpoint @s {apparition(infos['plateformes']['embarcadere']['perche'])}",
        f"execute if score #etape souffles matches 9.. run spawnpoint @s {apparition(infos['plateformes']['carillon']['perche'])}",
        f"execute if score #etape souffles matches 12..13 run spawnpoint @s {apparition(infos['plateformes']['aire']['perche'])}",
        f"execute if score #etape souffles matches 14.. run spawnpoint @s {apparition(infos['plateformes']['sanctuaire']['perche'])}",
        f"execute if score #etape souffles matches 17.. run spawnpoint @s {apparition(infos['plateformes']['travers_levre']['perche'])}",
        f"execute if score #etape souffles matches 18.. run spawnpoint @s {apparition(infos['plateformes']['perchoir_13']['perche'])}",
        *aile_b["arrivee"], *aile_c["arrivee"], *couronne["arrivee"], "scoreboard players set @s souffles_perche 0",
        "execute unless entity @s[tag=souffles_kit_v1] run function atelier:souffles_kit", "function atelier:souffles_prevoir_parvis")
    f["souffles_prevoir_parvis"] = _fichier(
        "La premiere arrivee : la cinematique du Parvis dans deux secondes (le temps que le monde s'affiche).",
        "execute if score #vu souffles matches 0 run scoreboard players set #parvis souffles 40", "scoreboard players set #vu souffles 1")
    f["souffles_kit"] = _fichier(
        "L'equipement, une fois : le grappin, la Cape lestee (a porter dans son emplacement), une epee et des vivres.",
        "tag @s add souffles_kit_v1", "clear @s donjon:paravoile", "clear @s donjon:grappin", "clear @s donjon:cape_lestee",
        "give @s donjon:grappin", "give @s donjon:cape_lestee", "give @s minecraft:iron_sword", "give @s minecraft:cooked_beef 16",
        'tellraw @s {"text":"Porte la Cape lestée dans son emplacement « cape » (inventaire).","color":"aqua"}')
    encore = {15: "if score #parmsg souffles matches ..139 "}      # « Tu as la paravoile... » : 7 s seulement (voir souffles_logique_e3)
    f["souffles_objectif"] = _fichier(
        "L'objectif du moment, en barre d'action (jamais pendant une cinematique).", "scoreboard players set #obj souffles 0",
        *[f'execute if score #etape souffles matches {k} {encore.get(k, "")}run title @a[tag=!cine] actionbar {{"text":"{t}","color":"aqua"}}'
          for k, t in enumerate(ETAPES)], *aile_b["objectif"])       # dans la Fosse, sa ligne vient apres et remplace celle du moment
    rattrape = ["effect give @s minecraft:resistance 3 4 true", f"execute unless score @s souffles_perche matches 1.. run tp @s {point(arrivee)}"]
    for k, (cle, p) in enumerate(plateformes, start=1):
        rattrape.append(f"execute if score @s souffles_perche matches {k} run tp @s {point(p['perche'])}")
    rattrape.append("playsound minecraft:entity.enderman.teleport player @s ~ ~ ~ 0.5 1.4")
    f["souffles_rattrape"] = _fichier("Tombe : retour au dernier perchoir foule, sans degats.", *rattrape)
    # -------------------------------------------------------------------------------------------- le tick
    tick = [  # pendant la pose, qui est la flotte (un joueur d'un monde deja joue arrive apres souffles_preparer) et reviendra a l'arrivee
        "execute unless score #pret souffles matches 1 run tag @a remove souffles_ici",
        "execute unless score #pret souffles matches 1 run gamemode spectator @a[gamemode=!spectator]",
        "execute unless score #pret souffles matches 1 run return 0",
        "execute as @a[tag=!souffles_ici] run function atelier:souffles_arrivee",
        "execute if score #t cine matches 1.. run function atelier:souffles_cine_cadre",
        "execute if score #parvis souffles matches 1 if score #t cine matches 0 run function atelier:souffles_cine_debut_parvis",
        "execute if score #parvis souffles matches 1.. run scoreboard players remove #parvis souffles 1", *tick_clic]
    leviers = infos["leviers_grand"]
    tick += [f"execute if score #grand souffles matches 0 if {levier(p, 'true')} run function atelier:souffles_grand_on" for p in leviers]
    eteints = " ".join(f"if {levier(p, 'false')}" for p in leviers)
    cloche = lambda p: f"block {txt(p)} donjon:bouton_carillon[powered=true]"                                           # noqa: E731
    deux_roues = " ".join(f"if block {txt(r['pos'])} donjon:roue_aubes[lancee=true]" for r in roues)
    tick += [f"execute if score #grand souffles matches 1 {eteints} run function atelier:souffles_grand_off",
             f"execute if score #pont souffles matches 0 if {levier(pont['levier'], 'true')} run function atelier:souffles_pont_baisse",
             f"execute if score #pont souffles matches 60 run playsound minecraft:block.note_block.hat block @a {centre_pont} 3 0.8",
             "execute if score #pont souffles matches 1 run function atelier:souffles_pont_leve",
             "execute if score #pont souffles matches 1.. run scoreboard players remove #pont souffles 1",
             f"execute if score #porte souffles matches 0 if {cloche(porte['bouton'])} run function atelier:souffles_porte_ouvre",
             "execute if score #porte souffles matches 1 run function atelier:souffles_porte_ferme",
             "execute if score #porte souffles matches 1.. run scoreboard players remove #porte souffles 1",
             f"execute if score #etape souffles matches 0 if entity @a[{_zone(infos['zones']['puits'], pos)},gamemode=!spectator] "
             "run function atelier:souffles_puits_atteint",
             f"execute if score #noyes souffles matches 0 if entity @a[{_zone(infos['zones']['soufflets'], pos)},gamemode=!spectator] "
             "run function atelier:souffles_noyes",
             f"execute if score #souffle souffles matches 0 {deux_roues} run function atelier:souffles_reussite",
             "execute if score #souffle souffles matches 1 run function atelier:souffles_anime",
             f"execute if {cloche(infos['rappel'])} positioned {txt(infos['rappel'])} as @a[distance=..4,gamemode=!spectator] "
             "run function atelier:souffles_rappel"]
    tick += etage1["tick"] + etage2["tick"] + etage3["tick"] + aile_a["tick"] + aile_b["tick"] + aile_c["tick"] + couronne["tick"]
    for k, (cle, p) in enumerate(plateformes, start=1):
        tick.append(f"execute as @a[{_selecteur(p, 1, 3, pos)},gamemode=!spectator] run scoreboard players set @s souffles_perche {k}")
    tick += aile_c["apres"] + couronne["apres"]              # ils lisent la plateforme qu'on vient de retenir
    # les pieds sous le chemin de ronde, hors des eaux : on a manque son passage (la gorge, le bord d'une ile)
    for bx0, bz0, bx1, bz1 in infos["bassin"]:
        coin = pos((bx0, -26, bz0))
        tick.append(f"tag @a[x={coin[0]},y={coin[1]},z={coin[2]},dx={bx1 - bx0},dy={infos['chute'] + 27},dz={bz1 - bz0}] add souffles_bassin")
    tick += ["execute as @a[gamemode=!spectator,gamemode=!creative,tag=!souffles_bassin] at @s "       # `at @s` : la colonne du joueur
             f"if entity @s[y=-64,dy={pos((0, infos['chute'], 0))[1] + 64}] run function atelier:souffles_rattrape",
             "tag @a remove souffles_bassin",
             "scoreboard players add #tic souffles 1", "execute if score #tic souffles matches 40.. run function atelier:souffles_son",
             "scoreboard players add #obj souffles 1", "execute if score #obj souffles matches 40.. run function atelier:souffles_objectif"]
    f["souffles_tick"] = _fichier("Chaque tick : rien avant la fin de la pose ; puis les arrivees, les mecanismes, les chutes, les sons.", *tick)
    f.update(_cinematiques(txt, origine, lambda scene, note: {**etage1["scenes"](scene, note), **etage2["scenes"](scene, note),
                                                               **etage3["scenes"](scene, note), **aile_a["scenes"](scene, note),
                                                               **aile_b["scenes"](scene, note),
                                                               **aile_c["scenes"](scene, note),
                                                               **couronne["scenes"](scene, note)}))
    f.update(etage1["f"])
    f.update(etage2["f"])
    f.update(etage3["f"])
    f.update(aile_a["f"])
    f.update(aile_b["f"])
    f.update(aile_c["f"])
    f.update(couronne["f"])
    f.update(ex.fonctions())
    return f
