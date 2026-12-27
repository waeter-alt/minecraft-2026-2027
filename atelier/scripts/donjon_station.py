# [claude-build]
"""
donjon_station.py - le Donjon de la Station (le donjon 2), construit d'apres son dossier de conception, un acte a la fois. Les actes I et II (station_acte1.py : le Hall, le Vestiaire, le Sas, la Grande Cuve et sa mise en eau)
et la suite (station_secteurs.py et station_logique.py : le Drain, les secteurs A, B, C, la Cheminee et le Poste, le Reservoir du boss et l'Exutoire).
Ce script cree le monde s'il n'existe pas (superflat profond : la plaine est a y 46), ecrit les structures, les fonctions de datapack (volants, embuscade, casier, Sas, mise en eau,
cinematiques, pose, remise a zero) et, avec --zip, le monde pret a copier.
  test-local/venv/Scripts/python.exe atelier/scripts/donjon_station.py [--monde "Donjon de la Station"] [--zip]
En jeu : la pose se fait a la premiere ouverture. Remise a zero : /function atelier:station_reset ; reposer : /scoreboard players set #station atelier 0 puis /reload.
"""
import argparse
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import monde_atelier  # noqa: E402
import station_acte1 as a1  # noqa: E402
import station_cine  # noqa: E402
import station_create  # noqa: E402
import station_logique  # noqa: E402
import station_scenes  # noqa: E402
import station_secteurs  # noqa: E402
import suspendu_cine as sc  # noqa: E402
from suspendu_outils import ecrire_structure  # noqa: E402

RACINE = Path(__file__).resolve().parent.parent
SAVES = RACINE.parent / "mod/run/client/saves"
NOM_MONDE = "Donjon de la Station"
COUCHES = [("minecraft:bedrock", 1), ("minecraft:stone", 107), ("minecraft:dirt", 2), ("minecraft:grass_block", 1)]     # herbe a y 46
HERBE = -64 + 1 + 107 + 2
ORIGINE = (-120, HERBE - a1.PLAINE, -238)                    # monde = gabarit + ORIGINE : l'entree du pavillon est en (-1, 47, 0)
SX, SY, SZ = a1.SX, a1.SY, a1.SZ
Z_COUPURE = 131                                              # deux structures : la Cuve (z <= 130) et le Hall, le Sas, le Vestiaire, l'escalier et le pavillon (z >= 131)
DUREE_EAU = 300                                              # la mise en eau : 15 s, la camera monte avec la surface
DUREE_SAS = 110
CAPE = "donjon:cape_lestee"
# Une cape par joueur (Luca, 23/12 ; donjon 4.47.0). Le mod donne le contenu d'un casier marque CHACUN a chaque joueur, une fois par tour du donjon
# (le compteur du butin), sans le vider ; a la fin de la scene du joueur, il l'ajoute a la liste SERVIS du casier, celle du TOUR note a cote.
# EN_SCENE : l'etiquette du joueur pendant cette scene, du clic a la cape.
CHACUN, SERVIS, TOUR, EN_SCENE = "par_joueur", "par_joueur_pris", "par_joueur_tour", "donjon_trouvaille"



# Les tags de fonctions ecrits dans le datapack : tick et chargement ; le mod appelle donjon:leviathan_phase2 quand le Leviathan passe en 2e phase.
ETIQUETTES = (("minecraft", "tick", ["atelier:station_tick"]), ("minecraft", "load", ["atelier:station_charger"]),
              ("donjon", "leviathan_phase2", ["atelier:station_boss_renforts"]))

def monde(p):
    return tuple(ORIGINE[i] + p[i] for i in range(3))


def txt(p):
    return " ".join(str(round(v)) if isinstance(v, float) and v == int(v) else str(round(v, 3)) if isinstance(v, float) else str(v) for v in monde(p))


def boite(x0, y0, z0, x1, y1, z1):
    """Le selecteur dx/dy/dz d'une boite, et son coin en coordonnees monde."""
    return txt((x0, y0, z0)), f"dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"


def tuiles(x0, x1, y0, y1, z0, z1, bloc):
    cmds = []
    for a in range(x0, x1 + 1, 31):
        for b in range(y0, y1 + 1, 31):
            for c in range(z0, z1 + 1, 31):
                cmds.append(f"fill {txt((a, b, c))} {txt((min(a + 30, x1), min(b + 30, y1), min(c + 30, z1)))} {bloc}")
    return cmds


def scene_sas(infos):
    """Dans le Hall, un travelling avant vers la vanne du Sas (on regarde vers le nord-nord-ouest, loin de +-180)."""
    cible = (120.5, a1.SOL + 3.0, a1.SAS[3] + 0.5)
    return sc.travelling(cible, (cible[0] + 7.0, cible[1] + 4.5, cible[2] + 24.0))


def scene_eau(infos):
    """Dans la Cuve, la camera monte avec la surface de l'eau (3 blocs au dessus d'elle), en regardant vers le nord : camera et cible montent ensemble, l'angle ne change pas."""
    cx, cz = a1.CUVE
    bas, haut = a1.FOND_CUVE + 1, a1.NIVEAUX["haut"]
    cam = [(1, (cx + 4.0, bas + 3.0, cz + 22.0)), (DUREE_EAU, (cx + 4.0, haut + 3.0, cz + 22.0))]
    vise = [(1, (cx, bas, cz - 14.0)), (DUREE_EAU, (cx, haut, cz - 14.0))]
    return cam, vise


def panneau(p, face, lignes):
    textes = ",".join("'" + '{"text":"' + l.replace("\\", "\\\\").replace("'", "\\'") + '"}' + "'" for l in (list(lignes) + ["", "", "", ""])[:4])
    return f"setblock {txt(p)} minecraft:oak_wall_sign[facing={face}]{{front_text:{{color:\"white\",has_glowing_text:1b,messages:[{textes}]}},is_waxed:1b}}"


def panneau_debout(p, rotation, lignes, eau):
    textes = ",".join("'" + '{"text":"' + l.replace("\\", "\\\\").replace("'", "\\'") + '"}' + "'" for l in (list(lignes) + ["", "", "", ""])[:4])
    return f"setblock {txt(p)} minecraft:oak_sign[rotation={rotation},waterlogged={'true' if eau else 'false'}]{{front_text:{{color:\"white\",has_glowing_text:1b,messages:[{textes}]}},is_waxed:1b}}"


def panneaux(infos):
    """(case du panneau, sens ou il regarde, lignes). Seulement les reperes de niveau de la Cuve : Luca ne veut aucun panneau qui dise quoi faire (18/11)."""
    return []                                                       # refonte (Luca, 10/12 : « tout retirer ») : le calcaire de la paroi et une bouee marquent les niveaux


def tick_couche(y):
    """Le tick de la mise en eau ou la couche y se remplit : la surface suit la camera (qui demarre et s'arrete en douceur), elle reste 2 blocs sous l'objectif."""
    images = sc.images(*scene_eau(None), DUREE_EAU)
    return next((t for t, im in enumerate(images, start=1) if im[1] >= y + 2.5), DUREE_EAU)


def fonctions(infos, decalages):
    f = {}
    infos2 = station_secteurs.construire()[1]
    f_suite, tick_suite, reset_suite, scenes_suite = station_logique.fonctions(infos2, infos, station_secteurs.tout(), txt)
    f.update(f_suite)
    lev = {k: txt(p) for k, p in infos["leviers"].items()}
    cuve_c = (round(a1.CUVE[0]), a1.SOL + 4, round(a1.CUVE[1]))
    f["station_charger"] = ("# [claude-build] A chaque chargement : les objectifs du donjon et des cinematiques, pas d'apparition de monstres.\n"
                            "scoreboard objectives add station dummy\nscoreboard objectives add cine dummy\nscoreboard objectives add cine_mode dummy\n"
                            "execute unless score #t cine matches 0.. run scoreboard players set #t cine 0\ngamerule doMobSpawning false\n"
                            "bossbar remove atelier:station\n"                                        # la vieille barre « pompes n/3 » d'un monde deja joue
                            # le chrono des deux valves des Turbines : cache tant qu'aucune n'attend l'autre
                            "bossbar add atelier:station_chrono \"\"\nbossbar set atelier:station_chrono max 100\nbossbar set atelier:station_chrono color red\n"
                            "bossbar set atelier:station_chrono style notched_10\nbossbar set atelier:station_chrono visible false\n"
                            "bossbar add atelier:station_vagues \"\"\nbossbar set atelier:station_vagues color red\nbossbar set atelier:station_vagues visible false\n"
                            # la barre de vie du Scaphandrier rouille (Luca, 12/12) : comme celle du Leviathan, cachee tant qu'on n'est pas pres de lui
                            "bossbar add atelier:station_scaph \"Scaphandrier rouillé\"\nbossbar set atelier:station_scaph color red\n"
                            "bossbar set atelier:station_scaph style notched_10\nbossbar set atelier:station_scaph visible false\n"
                            + "".join(f"execute unless score {v} station matches -2147483648.. run scoreboard players set {v} station 0\n"
                                      for v in station_logique.VARIABLES + ("#v1", "#v2", "#v3", "#temoins", "#emb", "#eau", "#tic", "#obj", "#vest", "#cape", "#sasp",
                                                                                  "#dep", "#sclev", "#attente", "#etape", "#calme") + station_scenes.FILE)
                            + 'bossbar set atelier:station_chrono name ""\n'
                            + "function atelier:station_a3_sortir_lits\n"
                            + "function atelier:station_coffres_convertir\n"
                            + "scoreboard objectives add butin dummy\n")                 # le butin des coffres vides (donjon 4.40.0) : un tour par remise a zero                # un monde deja joue garde le vieux nom de la barre
    # Le coffre de la Station (Luca, 16/12) remplace les coffres de Minecraft. Un monde deja joue garde les siens tant qu'on ne repose pas le
    # donjon : au chargement, chacun devient un coffre de la Station, avec ce qu'il contenait (Items, ou sa table de butin pas encore ouverte).
    coffres = sorted({p for p, b in station_secteurs.tout().items() if b[0] == "donjon:coffre_station"}
                     | {tuple(p) for k in ("c", "r") for p in infos2[k]["coffres_boss"]} | {tuple(infos["coffre_piscine"])})
    conv = ["# [claude-build] Chaque vieux coffre de Minecraft du donjon devient un coffre de la Station, avec son contenu."]
    for k, p in enumerate(coffres):
        for face in ("north", "south", "east", "west"):
            for eau in ("true", "false"):
                nom = f"station_coffre_{k}_{face}_{eau}"
                conv.append(f"execute if block {txt(p)} minecraft:chest[facing={face},waterlogged={eau}] run function atelier:{nom}")
                f[nom] = "\n".join([
                    f"# [claude-build] Le vieux coffre {txt(p)} devient un coffre de la Station (meme sens, meme eau, meme contenu).",
                    "data remove storage atelier:station coffre",
                    f"data modify storage atelier:station coffre set from block {txt(p)}",
                    "data remove storage atelier:station coffre.id", "data remove storage atelier:station coffre.x",
                    "data remove storage atelier:station coffre.y", "data remove storage atelier:station coffre.z",
                    f"setblock {txt(p)} donjon:coffre_station[facing={face},waterlogged={eau}]",
                    f"data modify block {txt(p)} {{}} merge from storage atelier:station coffre",
                    "# (le contenu copie : Items, ou LootTable et LootTableSeed)"]) + "\n"
    f["station_coffres_convertir"] = "\n".join(conv) + "\n"
    # Le butin (Luca, 18/12 ; donjon 4.40.0) : chaque coffre vide porte la marque butin "station", le mod tire un objet par joueur ; jamais de
    # LootTable, jamais le casier de la cape. Marque posee des que le chunk du coffre est charge (un monde deja joue, un coffre de structure).
    marque = '{NeoForgeData:{butin:"station"}}'
    tick_butin = [f"execute if loaded {txt(p)} if block {txt(p)} donjon:coffre_station unless data block {txt(p)} NeoForgeData.butin run data merge block {txt(p)} {marque}"
                  for p in coffres]
    x0, x1, z0, z1 = infos["bassin50"]
    coin50, boite50 = boite(x0, infos["fond50"] + 1, z0, x1, a1.SOL, z1)
    rc = int(a1.R_COURSIVE)
    coin_cuve, boite_cuve = boite(round(a1.CUVE[0]) - rc, a1.FOND_CUVE + 1, round(a1.CUVE[1]) - rc, round(a1.CUVE[0]) + rc, a1.PLAFOND_CUVE - 1, Z_COUPURE - 1)
    voyants = infos["temoins_sas"]
    portes = infos["portes"]
    ctr = lambda p: txt((p[0] + 0.5, p[1] + 0.5, p[2] + 0.5))                                         # noqa: E731  le centre d'une case, en coordonnees monde
    vx0, vx1, vz0, vz1 = a1.VESTIAIRE
    cv, bv = boite(vx0, a1.SOL + 1, vz0, vx1, a1.SOL + 3, vz1)
    casier, marque_chacun = txt(infos["casier"]), f'NeoForgeData:{{{CHACUN}:"station"}}'
    servi = f"execute if score #vest station matches 1 if score #cape station matches 0 if data block {casier} NeoForgeData.{SERVIS}[0]"
    tick = ["# [claude-build] Chaque tick : les cinematiques, les valves et leurs traits de lumiere, l'embuscade, le Vestiaire, le levier du Sas, la mise en eau, le bruit du Drain.",
            "execute if score #t cine matches 1.. run function atelier:station_cine_cadre",
            "execute unless score #t cine matches 1.. as @a[tag=cine] run function atelier:station_cine_retour_joueur",
            *[f"execute if score #v{k} station matches 0 if block {lev[k]} donjon:valve_station[tournee=true] run function atelier:station_volant_{k}" for k in (1, 2, 3)],
            *[f"execute as @e[type=minecraft:marker,tag=station_trait_{k}] at @s facing {ctr(voyants[k - 1])} run function atelier:station_trait_{k}" for k in (1, 2, 3)],
            "scoreboard players add #obj station 1", "execute if score #obj station matches 40.. run function atelier:station_objectif",
            f"execute if score #emb station matches 0 positioned {coin50} if entity @a[gamemode=!spectator,{boite50}] run function atelier:station_embuscade",
            "execute if score #emb station matches 1 unless entity @e[tag=station_emb] run function atelier:station_embuscade_fin",
            f"execute if score #vest station matches 0 if score #temoins station matches 3 positioned {cv} if entity @a[gamemode=!spectator,{bv}] run function atelier:station_vestiaire_entree",
            # la marque du casier : celui de la remise a zero, et celui d'un monde deja joue. Jamais dans le setblock : NeoForge ne recopie pas NeoForgeData, ce
            # que le mod y ecrit (les servis) resterait dans la commande et reviendrait avec le casier neuf (vu sur un serveur d'essai, 23/12)
            f"execute if score #cape station matches 0 if loaded {casier} if block {casier} donjon:casier unless data block {casier} NeoForgeData.{CHACUN} run data merge block {casier} {{{marque_chacun}}}",
            # une remise a zero lancee de loin ne repose pas le casier : sa liste est alors celle d'un tour passe, que le mod oublie au clic suivant ; elle
            # ne compte pas. « unless ... < » et non « if ... = » : avant la premiere remise a zero, le compteur du butin n'existe pas
            f"{servi} store result score #tour station run data get block {casier} NeoForgeData.{TOUR}",
            f"{servi} unless score #tour station < station butin run function atelier:station_cape_prise",
            # le filet : la cape a quitte le casier (un mod d'avant la 4.47.0 l'y prend) ; sans lui, le Sas ne s'ouvrirait plus jamais
            f"execute if score #vest station matches 1 if score #cape station matches 0 unless data block {casier} Items[{{id:\"{CAPE}\"}}] run function atelier:station_cape_prise",
            # la scene du levier (#sclev : elle reste a montrer) attend ceux qui sont en pleine scene devant le casier : ils ne la verraient pas (vu sur un
            # serveur d'essai, 24/12). Seul, ou avec un mod d'avant la 4.47.0 (sans etiquette), rien ne change : elle part une seconde apres la cape
            f"execute if score #sclev station matches 1 positioned {ctr(infos['casier'])} if entity @a[tag={EN_SCENE},distance=..8] run schedule function atelier:station_scene_levier_sas 20t",
            f"execute if score #cape station matches 1 if score #sasp station matches 0 if block {txt(infos['levier_sas'])} donjon:levier_station[powered=true] run function atelier:station_levier_sas",
            f"execute if score #eau station matches 0 positioned {coin_cuve} if entity @a[gamemode=!spectator,{boite_cuve}] run function atelier:station_mise_en_eau",
            *station_scenes.tick(*boite(115, a1.SOL + 1, 204, 124, a1.SOL + 3, a1.HALL[3])),
            *tick_butin,
            *tick_suite]
    f["station_tick"] = "\n".join(tick) + "\n"
    # les trois valves de la piscine (un clic droit chacune, dans n'importe quel ordre) : un trait de lumiere part de la valve vers son voyant, au-dessus de la porte du Vestiaire, et l'allume en arrivant
    for k in (1, 2, 3):
        v, voy = infos["leviers"][k], voyants[k - 1]
        f[f"station_volant_{k}"] = "\n".join([
            f"# [claude-build] La valve {k} est tournee : un trait de lumiere part vers son voyant (au-dessus de la porte du Vestiaire) qu'il allume en arrivant.",
            f"scoreboard players set #v{k} station 1",
            f"summon minecraft:marker {txt((v[0] + 0.5, v[1] + 1.2, v[2] + 0.5))} {{Tags:[\"station_trait_{k}\"]}}",
            f"execute positioned {txt(v)} run playsound minecraft:block.beacon.power_select master @a[distance=..40] ~ ~ ~ 1.5 1.6",
            f"execute positioned {txt(v)} run particle minecraft:electric_spark ~0.5 ~1.2 ~0.5 0.3 0.3 0.3 0.2 25 force"]) + "\n"
        f[f"station_trait_{k}"] = "\n".join([
            f"# [claude-build] Le trait de lumiere de la valve {k}, un tick : il avance de 1,6 bloc vers son voyant (execute en tant que lui, tourne vers le voyant) et l'allume au contact.",
            "particle minecraft:end_rod ~ ~ ~ 0.03 0.03 0.03 0 3 force", "particle minecraft:electric_spark ~ ~ ~ 0.06 0.06 0.06 0.1 2 force",
            "execute unless entity @s[tag=arrive] run tp @s ^ ^ ^1.6",
            f"execute positioned {ctr(voy)} if entity @s[distance=..1.7,tag=!arrive] run function atelier:station_trait_fin_{k}"]) + "\n"
        f[f"station_trait_fin_{k}"] = "\n".join([
            f"# [claude-build] Le trait de la valve {k} touche son voyant : il s'allume ; le troisieme ouvre la porte du Vestiaire.",
            "tag @s add arrive", "scoreboard players add #temoins station 1",
            f"setblock {txt(voy)} minecraft:waxed_copper_bulb[lit=true,powered=false]",
            f"execute positioned {ctr(voy)} run playsound minecraft:block.copper_bulb.turn_on master @a[distance=..80] ~ ~ ~ 2 0.8",
            f"execute positioned {ctr(voy)} run playsound minecraft:block.note_block.chime master @a[distance=..60] ~ ~ ~ 2 {0.7 + 0.25 * k:.2f}",
            f"execute positioned {ctr(voy)} run particle minecraft:end_rod ~ ~ ~ 0.3 0.3 0.3 0.1 25 force",
            f"function atelier:station_scene_volant_{k}",
            "execute if score #temoins station matches 3 run function atelier:station_vestiaire_ouvrir", "kill @s"]) + "\n"
    f["station_embuscade"] = "\n".join([
        "# [claude-build] Un joueur descend dans le bassin de 50 m : embuscade (une seule fois) : huit baigneurs noyes surgissent du fond (Luca, 10/12 :",
        "# des zombies et des squelettes sans arc n'ont pas de sens dans une piscine).",
        "scoreboard players set #emb station 1",
        *[f"summon donjon:baigneur_noye {txt(p)} {{Tags:[\"station_emb\"],PersistenceRequired:1b}}" for p in infos["embuscade"]],
        *[f"execute positioned {txt(p)} run particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.05 20" for p in infos["embuscade"]],
        f"execute positioned {coin50} run playsound minecraft:entity.drowned.ambient hostile @a[distance=..60] ~ ~ ~ 2 0.6"]) + "\n"
    cp = infos["coffre_piscine"]
    f["station_embuscade_fin"] = "\n".join([
        "# [claude-build] Les monstres du bassin sont tous vaincus : un coffre apparait au fond de la piscine, qui est vide (a remplir par Luca).", "scoreboard players set #emb station 2",
        f"setblock {txt(cp)} donjon:coffre_station[facing=north,waterlogged=false]{{NeoForgeData:{{butin:\"station\"}}}}",
        f"execute positioned {txt(cp)} run particle minecraft:end_rod ~0.5 ~0.6 ~0.5 0.3 0.8 0.3 0.05 40 force",
        f"execute positioned {txt(cp)} run playsound minecraft:block.beacon.activate master @a[distance=..70] ~ ~ ~ 2 1.3"]) + "\n"
    # la porte du Vestiaire : les trois voyants allumes, elle monte dans son linteau (la barriere invisible part quand elle a fini de lever)
    pv, ps = portes["vestiaire"], portes["sas"]
    f["station_vestiaire_ouvrir"] = "\n".join([
        "# [claude-build] Les trois voyants sont allumes : la porte du Vestiaire s'ouvre.",
        "data modify entity @e[type=donjon:porte_station,tag=station_porte_vestiaire,limit=1] Ouverte set value 1b",
        f"execute positioned {txt((pv['x'], pv['y'] + 1, pv['z']))} run playsound minecraft:block.piston.extend master @a[distance=..60] ~ ~ ~ 3 0.5",
        f"execute positioned {txt((pv['x'], pv['y'] + 1, pv['z']))} run playsound minecraft:block.iron_door.open master @a[distance=..60] ~ ~ ~ 2 0.5",
        "schedule function atelier:station_vestiaire_barriere 40t", "function atelier:station_scene_cape"]) + "\n"
    cases_v = infos["porte_vestiaire"]
    f["station_vestiaire_barriere"] = ("# [claude-build] La porte du Vestiaire a fini de monter : le passage est libre.\n"
                                       f"fill {txt(min(cases_v))} {txt(max(cases_v))} minecraft:air replace minecraft:barrier\n")
    f["station_vestiaire_entree"] = "\n".join([
        "# [claude-build] Un joueur entre au Vestiaire (une seule fois). Plus de message : la scene « cape » a montre le casier (refonte, 10/12).",
        "scoreboard players set #vest station 1"]) + "\n"
    lv = infos["levier_sas"]
    f["station_cape_prise"] = "\n".join([
        "# [claude-build] Un premier joueur a sa cape : un levier apparait dans le Vestiaire (au mur, pres de l'entree) : il ouvre la grande porte du Sas.", "scoreboard players set #cape station 1",
        f"setblock {txt(lv)} donjon:levier_station[{a1.LEVIER_SAS_ETAT}]",
        f"execute positioned {txt(lv)} run particle minecraft:end_rod ~0.5 ~1 ~0.5 0.3 0.6 0.3 0.05 40 force",
        f"execute positioned {txt(lv)} run playsound minecraft:block.beacon.activate master @a[distance=..80] ~ ~ ~ 2 1.4",
        "scoreboard players set #sclev station 1", "schedule function atelier:station_scene_levier_sas 20t"]) + "\n"          # la cape arrive a la fin de la scene du mod (donjon 4.39.0) : une seconde pour rendre la vue au joueur
    f["station_levier_sas"] = "\n".join([
        "# [claude-build] Le levier du Sas est tire : la porte du Sas monte, en cinematique (ou tout de suite si une autre est en cours).",
        "scoreboard players set #sasp station 1", "scoreboard players set #etape station 0", "scoreboard players set #calme station 0",
        "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:station_cine_debut_sas",
        "execute unless score #libre cine matches 0 run function atelier:station_sas_ouvrir"]) + "\n"
    vanne = infos["vanne_sas"]
    va, vb = txt(min(vanne)), txt(max(vanne))
    f["station_sas_ouvrir"] = "\n".join([
        "# [claude-build] La porte du Sas monte dans son linteau : le chemin de la Grande Cuve est ouvert.",
        "data modify entity @e[type=donjon:porte_station,tag=station_porte_sas,limit=1] Ouverte set value 1b",
        f"playsound minecraft:block.piston.contract master @a {txt(vanne[len(vanne) // 2])} 3 0.5",
        f"playsound minecraft:block.iron_door.open master @a {txt(vanne[len(vanne) // 2])} 3 0.6",
        "schedule function atelier:station_sas_barriere 40t"]) + "\n"
    f["station_sas_barriere"] = ("# [claude-build] La porte du Sas a fini de monter : le passage est libre.\n"
                                f"fill {va} {vb} minecraft:air replace minecraft:barrier\n")
    # la mise en eau : couche par couche, de 31 a 76 (HAUT) ; chaque couche, une fonction
    rangees = infos["cuve"]["rangees"]
    ensemble = station_secteurs.tout()
    bas, haut = a1.FOND_CUVE + 1, a1.NIVEAUX["haut"]
    for y in range(bas, haut + 1):
        f[f"station_eau_{y}"] = "\n".join([f"# [claude-build] La mise en eau : la couche {y} de la Grande Cuve.",
                                          *[f"fill {txt((xa, y, z))} {txt((xb, y, z))} minecraft:water replace minecraft:air" for (xa, xb, z) in rangees],
                                          *a1.commandes_echelles(infos["echelles"], y, True, txt)]) + "\n"
    f["station_cuve_noyes"] = "\n".join(["# [claude-build] La Cuve est pleine : trois noyes a trident y rodent (refonte : des monstres d'eau, la ou ils ont du sens).",
        *[f"summon minecraft:drowned {txt(p)} {{Tags:[\"station_emb\"],PersistenceRequired:1b,HandItems:[{{id:\"minecraft:trident\",count:1}},{{}}],HandDropChances:[0.0f,0.0f]{station_logique.FORT}}}"
          for p in ((108.5, 60, 92.5), (131.5, 52, 101.5), (118.5, 44, 84.5), (125.5, 56, 80.5), (112.5, 48, 104.5))]]) + "\n"
    f["station_eau_tout"] = "\n".join(["# [claude-build] La Cuve se remplit d'un coup (une autre cinematique est en cours).", "function atelier:station_cuve_noyes", "function atelier:station_scene_bouche_a", *[f"function atelier:station_eau_{y}" for y in range(bas, haut + 1)], f"scoreboard players set #niv station {haut}", "function atelier:station_bouches_ouvrir",
                                       ]) + "\n"
    f["station_vider"] = "\n".join(["# [claude-build] Vide la Grande Cuve (remise a zero) : l'eau redevient de l'air, couche par couche.",
                                    *[f"fill {txt((xa, y, z))} {txt((xb, y, z))} minecraft:air replace minecraft:water" for y in range(bas, a1.SOL) for (xa, xb, z) in rangees],
                                    *[c for y in range(bas, a1.SOL) for c in a1.commandes_echelles(infos["echelles"], y, False, txt)],
                                    *[c for y in range(bas, a1.SOL) for c in a1.commandes_decor(ensemble, rangees, y, txt)]]) + "\n"
    f["station_mise_en_eau"] = "\n".join([
        "# [claude-build] Un joueur entre dans la Grande Cuve (par le Sas) : la station se met en route et la Cuve se remplit, en cinematique (ou d'un coup si une autre est en cours). Une seule fois.",
        "scoreboard players set #eau station 1", "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:station_cine_debut_eau",
        "execute unless score #libre cine matches 0 run function atelier:station_eau_tout"]) + "\n"
    # les deux cinematiques
    ev_sas = {12: ["execute as @a[tag=cine] at @s run playsound minecraft:block.copper_grate.step master @s ~ ~ ~ 1 0.5", "execute as @a[tag=cine] at @s run playsound minecraft:block.chain.place master @s ~ ~ ~ 1 0.5"],
              25: ["function atelier:station_sas_ouvrir", "execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.activate master @s ~ ~ ~ 1 1.2"],
              34: [station_cine.son("chime", 0.75)], 38: [station_cine.son("chime", 0.94)], 42: [station_cine.son("chime", 1.12)], 47: [station_cine.son("chime", 1.5)]}
    ev_eau = {2: ["execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.activate master @s ~ ~ ~ 1 0.5",
                  "execute as @a[tag=cine] at @s run playsound minecraft:block.piston.extend master @s ~ ~ ~ 1 0.4"]}
    for y in range(bas, haut + 1):
        ev_eau.setdefault(tick_couche(y), []).append(f"function atelier:station_eau_{y}")
    for t in range(10, DUREE_EAU - 10, 30):
        ev_eau.setdefault(t, []).append("execute as @a[tag=cine] at @s run playsound minecraft:block.water.ambient master @s ~ ~ ~ 1 0.7")
        ev_eau.setdefault(t + 5, []).append(f"execute positioned {txt(cuve_c)} run particle minecraft:bubble_column_up ~ ~-40 ~ 12 2 12 0.1 200 force")
    ev_eau.setdefault(DUREE_EAU - 14, []).append(station_cine.son("chime", 1.0))
    ev_eau.setdefault(DUREE_EAU - 10, []).append(station_cine.son("chime", 1.26))
    ev_eau.setdefault(DUREE_EAU - 6, []).append(station_cine.son("chime", 1.5))
    ev_eau.setdefault(DUREE_EAU - 4, []).extend([f"scoreboard players set #niv station {haut}", "function atelier:station_bouches_ouvrir",
                                                 "function atelier:station_cuve_noyes", "function atelier:station_scene_bouche_a"])      # puis les trois bouches, a la suite
    scenes = {"sas": {"cles": scene_sas(infos), "duree": DUREE_SAS, "centre": txt((120, a1.SOL + 1, 190)), "rayon": 140, "evenements": ev_sas},
              "eau": {"cles": scene_eau(infos), "duree": DUREE_EAU, "centre": txt(cuve_c), "rayon": 50, "evenements": ev_eau}}
    scenes.update(scenes_suite)
    scenes.update(station_scenes.scenes(txt, station_cine.son, infos2))
    # l'item_display : aucun spectateur ne voit la camera ; un joueur devant le casier, en pleine scene de sa cape, reste a sa place
    f.update(station_cine.fonctions(scenes, ORIGINE, camera=sc.AFFICHAGE, sauf=EN_SCENE))
    f.update(station_scenes.fonctions())
    obj = ["# [claude-build] Plus d'objectif affiche (refonte, Luca : « tout retirer ») : les scenes montrent ou aller. Reste le compteur.",
           "scoreboard players set #obj station 0"]
    f["station_objectif"] = "\n".join(obj) + "\n"
    # les panneaux : ou l'on est, ou l'on va (poses a la pose et a chaque remise a zero)
    f["station_panneaux"] = "\n".join(["# [claude-build] Les panneaux de la station (une seule rangee de texte par ligne).",
                                       *[panneau(p, face, lignes) for (p, face, lignes) in panneaux(infos)]]) + "\n"
    # la remise a zero
    f["station_reset"] = "\n".join([
        "# [claude-build] Remise a zero : cinematique arretee, monstres retires, volants baisses, temoins eteints, Sas referme, casier referme, Cuve videe, scores a zero.",
        "function atelier:station_cine_fin", "kill @e[tag=station_emb]",
        "scoreboard players add station butin 1",                                   # les coffres vides redonnent un objet a chaque joueur
        *[f"setblock {txt(p)} minecraft:waxed_copper_bulb[lit=false,powered=false]" for p in infos["temoins_sas"] + infos["temoins_pompes"]],
        "kill @e[type=minecraft:marker,tag=station_trait_1]", "kill @e[type=minecraft:marker,tag=station_trait_2]", "kill @e[type=minecraft:marker,tag=station_trait_3]",
        "schedule clear atelier:station_vestiaire_barriere", "schedule clear atelier:station_sas_barriere", "schedule clear atelier:station_scene_levier_sas",
        "kill @e[type=donjon:porte_station]",
        *[f"summon donjon:porte_station {txt((p['x'], p['y'], p['z']))} {{Tags:[\"station_porte_{nom}\"],Rotation:[{p['yaw']}f,0f],Largeur:{p['largeur']}f,Hauteur:{p['hauteur']}f,Ouverte:0b}}" for nom, p in portes.items()],
        f"fill {va} {vb} minecraft:barrier", f"fill {txt(min(cases_v))} {txt(max(cases_v))} minecraft:barrier",
        *[f"setblock {txt(p)} donjon:valve_station[couleur={station_create.COULEURS_VALVES[k]},tournee=false]" for k, p in infos["leviers"].items()],
        f"setblock {txt(infos['levier_sas'])} minecraft:air", f"setblock {txt(infos['coffre_piscine'])} minecraft:air",
        f"setblock {txt((infos['casier'][0], infos['casier'][1] + 1, infos['casier'][2]))} minecraft:air", f"setblock {casier} minecraft:air",
        f"setblock {casier} donjon:casier[facing=north,couleur=orange]{{Items:[{{Slot:13b,id:\"{CAPE}\",count:1}}]}}",      # sans la marque : le tick la met (voir la-bas)
        "function atelier:station_vider", *reset_suite,
        *[f"scoreboard players set {v} station 0" for v in ("#v1", "#v2", "#v3", "#cv1", "#cv2", "#cv3", "#temoins", "#emb", "#eau", "#tic", "#obj", "#vest", "#cape", "#sasp",
                                                                "#dep", "#sclev", "#attente", "#etape", "#calme") + station_scenes.FILE],
        'tellraw @a {"text":"Station remise à zéro.","color":"gray"}']) + "\n"
    # la pose : le gabarit tient en 225 chunks (moins des 256 d'un forceload)
    a, b = monde((0, 0, 0)), monde((SX - 1, 0, SZ - 1))
    f["station_pose"] = "\n".join([
        "# [claude-build] Pose la station (sans pause).", f"forceload add {a[0]} {a[2]} {b[0]} {b[2]}",
        'tellraw @a {"text":"Station : 30 secondes de chargement, puis la pose par morceaux (le jeu peut ralentir). Ne mets pas en pause.","color":"gold"}',
        "schedule function atelier:station_pose_2 600t"]) + "\n"
    haut_pierre = a1.PLAINE - 3
    terrain = [*tuiles(0, SX - 1, 0, haut_pierre, 0, SZ - 1, "minecraft:stone"), *tuiles(0, SX - 1, haut_pierre + 1, a1.PLAINE - 1, 0, SZ - 1, "minecraft:dirt"),
               *tuiles(0, SX - 1, a1.PLAINE, a1.PLAINE, 0, SZ - 1, "minecraft:grass_block"), *tuiles(0, SX - 1, a1.PLAINE + 1, SY + 9, 0, SZ - 1, "minecraft:air")]     # 10 de plus au-dessus du gabarit : efface les debris d'une ancienne pose
    places = [f"place template atelier:{nom} {txt(decalages[nom])}" for nom in ("station_cuve", "station_hall") + station_secteurs.ORDRE + ("station_retouches",) if nom in decalages]
    etapes = [terrain[i:i + 40] for i in range(0, len(terrain), 40)] + [[ligne] for ligne in places]
    for i, cmds in enumerate(etapes):
        suite = [f"schedule function atelier:station_pose_2_{i + 1} 2t"] if i + 1 < len(etapes) else ["kill @e[type=item]", "function atelier:station_reset", "schedule function atelier:station_pose_3 100t"]
        f["station_pose_2" if i == 0 else f"station_pose_2_{i}"] = "\n".join([f"# [claude-build] Pose de la station, etape {i + 1} sur {len(etapes)}.", *cmds, *suite]) + "\n"
    f["station_pose_3"] = "\n".join(["# [claude-build] Decharge le gabarit et annonce.", f"forceload remove {a[0]} {a[2]} {b[0]} {b[2]}",
                                     monde_atelier.message_entree("La Station est prête.", txt(infos["entree"]))]) + "\n"
    return f


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--monde", default=NOM_MONDE)
    ap.add_argument("--zip", action="store_true")
    ap.add_argument("--saves", type=Path, default=SAVES, help="dossier des mondes (par defaut celui du client de test)")
    args = ap.parse_args()
    options = {"couches": COUCHES, "difficulte": 2, "apparition": (-1, HERBE + 1, 3), "mode_jeu": 0}
    save = monde_atelier.trouver_ou_creer_monde(args.monde, args.saves, **options)
    print(f"[0] monde « {args.monde} » -> dossier {save.name}", flush=True)
    exports = RACINE / "exports"
    dp = monde_atelier.datapack(save)
    blocs, infos = a1.construire()
    decalages = {"station_cuve": ecrire_structure({p: s for p, s in blocs.items() if p[2] < Z_COUPURE}, exports / "station_cuve.nbt"),
                 "station_hall": ecrire_structure({p: s for p, s in blocs.items() if p[2] >= Z_COUPURE}, exports / "station_hall.nbt")}
    parts, _ = station_secteurs.construire()
    for nom in station_secteurs.ORDRE:
        decalages[nom] = ecrire_structure(parts[nom], exports / f"{nom}.nbt")
    import station_retouches
    retouches = station_retouches.charger()                                 # les retouches a la main de Luca : posees en dernier, par-dessus tout
    if retouches:
        decalages["station_retouches"] = ecrire_structure(retouches, exports / "station_retouches.nbt")
        print(f"{len(retouches)} retouche(s) a la main reposee(s)")
    elif (dp / "data/atelier/structure/station_retouches.nbt").exists():
        (dp / "data/atelier/structure/station_retouches.nbt").unlink()
    (dp / "data/atelier/predicate").mkdir(parents=True, exist_ok=True)
    (dp / "data/atelier/predicate/nage.json").write_text(json.dumps({"condition": "minecraft:entity_properties", "entity": "this",
                                                                    "predicate": {"flags": {"is_swimming": True}}}, indent=2), encoding="utf-8")
    for nom in decalages:
        (dp / "data/atelier/structure" / f"{nom}.nbt").write_bytes((exports / f"{nom}.nbt").read_bytes())
    textes = fonctions(infos, decalages)
    fn = dp / "data/atelier/function"
    for ancien in fn.glob("station_*.mcfunction"):                  # le menage d'abord : Windows ignore la casse, un nettoyage apres coup effacerait des fichiers tout juste ecrits
        ancien.unlink()
    for nom, texte in textes.items():
        (fn / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    for espace, etiquette, valeurs in ETIQUETTES:
        chemin = dp / f"data/{espace}/tags/function/{etiquette}.json"
        chemin.parent.mkdir(parents=True, exist_ok=True)
        existantes = json.loads(chemin.read_text(encoding="utf-8"))["values"] if chemin.exists() else []
        chemin.write_text(json.dumps({"values": existantes + [v for v in valeurs if v not in existantes]}, indent=2), encoding="utf-8")
    monde_atelier.installer_pose_auto(save, "station_pose", "station")
    print(f"Ecrit : {len(blocs) + sum(len(v) for v in parts.values())} blocs, {len(textes)} fonctions ; entree en {txt(infos['entree'])}")
    if args.zip:
        monde_atelier.zipper_monde(save, args.monde, RACINE / "mondes", **options)


if __name__ == "__main__":
    main()
