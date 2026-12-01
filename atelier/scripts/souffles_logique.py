# [claude-build]
"""
souffles_logique.py - les fonctions de datapack de la Tour des Souffles (etape 1) : la pose (refaite d'elle-meme quand la version change),
l'arrivee et l'equipement, le Grand et le Petit Souffle (blocs donjon:courant_air poses et retires, manches a air, sons), les boutons du
pupitre, le rattrapage des chutes. Aucun bloc de commande.
fonctions(infos, places, bornes, version, txt, pos) rend {nom: texte}. `places` : [(structure, coin monde)] ; `bornes` : la boite du
gabarit ; `txt(p)` : une case du gabarit en coordonnees monde ; `pos(p)` : le meme point (x, y, z reels) en coordonnees monde.
"""
import json

OBJECTIFS = ("souffles", "souffles_perche")
REGLES = ("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule keepInventory true",
          "gamerule fallDamage false", "gamerule commandBlockOutput false", "gamerule announceAdvancements false", "gamerule spawnRadius 0",
          "difficulty peaceful", "time set noon", "weather clear")
SONS = ("minecraft:block.amethyst_block.chime", "minecraft:block.note_block.flute")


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


def _souffle(groupe, courants, allume, txt):
    lignes = []
    for c in courants:
        if c["groupe"] != groupe:
            continue
        x0, y0, z0, x1, y1, z1 = c["boite"]
        zone = f"fill {txt((x0, y0, z0))} {txt((x1, y1, z1))}"
        if allume:
            lignes.append(f"{zone} donjon:courant_air[facing={c['sens']},force={c['force']}] replace minecraft:air")
        else:
            lignes.append(f"{zone} minecraft:air replace donjon:courant_air")
        lignes.append(f"setblock {txt(c['temoin'])} donjon:manche_a_air[facing={c['temoin_face']},force={2 if allume else 0}]")
    return lignes


def fonctions(infos, places, bornes, version, txt, pos):
    f = {}
    plateformes = list(infos["plateformes"].items())
    arrivee = infos["arrivee"]

    def point(p):
        x, y, z, lacet = p
        q = pos((x, y, z))
        return f"{q[0]} {q[1]} {q[2]} {lacet} 0"

    f["souffles_charger"] = "\n".join([
        "# [claude-build] A chaque chargement : les objectifs ; si le monde n'est pas a cette version de la pose, on repose.",
        *[f"scoreboard objectives add {o} dummy" for o in OBJECTIFS],
        f"execute unless score #version souffles matches {version} run function atelier:souffles_preparer"]) + "\n"
    f["souffles_preparer"] = "\n".join([
        "# [claude-build] Avant la pose : les joueurs flottent en spectateurs (le monde est vide dessous), puis la pose commence.",
        "scoreboard players set #pret souffles 0", "gamemode spectator @a", "tag @a remove souffles_ici",
        'tellraw @a {"text":"La Tour des Souffles se construit : une vingtaine de secondes, ne mets pas en pause.","color":"gold"}',
        "schedule function atelier:souffles_pose 100t"]) + "\n"
    (x0, _, z0), (x1, _, z1) = bornes
    coins = f"{txt((x0, 0, z0)).split()[0]} {txt((x0, 0, z0)).split()[2]} {txt((x1, 0, z1)).split()[0]} {txt((x1, 0, z1)).split()[2]}"
    f["souffles_pose"] = "\n".join(["# [claude-build] Charge toute l'emprise, puis pose.", f"forceload add {coins}",
                                    "schedule function atelier:souffles_pose_2 60t"]) + "\n"
    vider = _commandes_de_zone(bornes, txt, "minecraft:air")
    etapes = [vider[i:i + 12] for i in range(0, len(vider), 12)] + [[f"place template atelier:{nom} {txt(coin)}"] for nom, coin in places]
    for i, cmds in enumerate(etapes):
        suite = f"schedule function atelier:souffles_pose_{i + 3} 2t" if i + 1 < len(etapes) else "schedule function atelier:souffles_pose_fin 20t"
        f[f"souffles_pose_{i + 2}"] = "\n".join([f"# [claude-build] Pose, etape {i + 1} sur {len(etapes)}.", *cmds, suite]) + "\n"
    f["souffles_pose_fin"] = "\n".join([
        "# [claude-build] La pose est faite : etat de depart, regles du monde, version retenue.", "kill @e[type=minecraft:item]",
        *REGLES, "defaultgamemode adventure", f"setworldspawn {' '.join(str(int(v)) for v in pos(arrivee[:3]))} {arrivee[3]}",
        "function atelier:souffles_reset", f"forceload remove {coins}", f"scoreboard players set #version souffles {version}",
        "scoreboard players set #pret souffles 1", 'tellraw @a {"text":"La Tour des Souffles est prête.","color":"green"}']) + "\n"
    f["souffles_reset"] = "\n".join([
        "# [claude-build] Etat de depart : leviers baisses, panneaux, Grand Souffle endormi, Petit Souffle allume.",
        *[f"setblock {txt(p)} donjon:levier_girouette[face=floor,facing=north,powered=false]" for p in infos["leviers_grand"]],
        "function atelier:souffles_panneaux", "scoreboard players set #grand souffles 0", "scoreboard players set #tic souffles 0",
        "function atelier:souffles_grand_off", "function atelier:souffles_petit_on"]) + "\n"
    panneaux = ["# [claude-build] Les panneaux des aides d'essai (aucun ne dit comment reussir quoi que ce soit)."]
    for p in infos["panneaux"]:
        textes = (list(p["lignes"]) + ["", "", "", ""])[:4]
        messages = ",".join("'" + json.dumps({"text": t}, ensure_ascii=False).replace("'", "\\'") + "'" for t in textes)
        panneaux.append(f"setblock {txt(p['pos'])} minecraft:oak_sign[rotation={p['rotation']},waterlogged=false]"
                        f"{{front_text:{{color:\"black\",messages:[{messages}]}},is_waxed:1b}}")
    f["souffles_panneaux"] = "\n".join(panneaux) + "\n"
    # les deux souffles
    f["souffles_grand_on"] = "\n".join(["# [claude-build] Le Grand Souffle se leve : les quatre courants, les quatre manches tendues.",
                                        "scoreboard players set #grand souffles 1", *_souffle("grand", infos["courants"], True, txt),
                                        *[f"playsound minecraft:block.beacon.activate master @a {txt(c['temoin'])} 3 1.4"
                                          for c in infos["courants"] if c["groupe"] == "grand"]]) + "\n"
    f["souffles_grand_off"] = "\n".join(["# [claude-build] Le Grand Souffle s'endort : courants retires, manches molles.",
                                         "scoreboard players set #grand souffles 0", *_souffle("grand", infos["courants"], False, txt),
                                         *[f"playsound minecraft:block.beacon.deactivate master @a {txt(c['temoin'])} 1 1.4"
                                           for c in infos["courants"] if c["groupe"] == "grand"]]) + "\n"
    f["souffles_petit_on"] = "\n".join(["# [claude-build] Le Petit Souffle, toujours leve.", *_souffle("petit", infos["courants"], True, txt)]) + "\n"
    son = ["# [claude-build] Le son des courants leves, toutes les deux secondes : un carillon au milieu de chacun.", "scoreboard players set #tic souffles 0"]
    for k, c in enumerate(infos["courants"]):
        x0, y0, z0, x1, y1, z1 = c["boite"]
        milieu = txt(((x0 + x1) // 2, min(y0 + 4, y1), (z0 + z1) // 2))
        condition = "execute if score #grand souffles matches 1 run " if c["groupe"] == "grand" else ""
        son.append(f"{condition}playsound {SONS[k % 2]} ambient @a {milieu} 1.4 {0.7 + 0.15 * k:.2f}")
    f["souffles_son"] = "\n".join(son) + "\n"
    # le tick
    leviers = infos["leviers_grand"]
    tick = ["# [claude-build] Chaque tick : rien avant la fin de la pose ; arrivees, leviers, boutons, perchoirs, chutes, sons.",
            # pendant la pose, qui est la flotte (un joueur d'un monde deja joue arrive apres souffles_preparer) et reviendra a l'arrivee
            "execute unless score #pret souffles matches 1 run tag @a remove souffles_ici",
            "execute unless score #pret souffles matches 1 run gamemode spectator @a[gamemode=!spectator]",
            "execute unless score #pret souffles matches 1 run return 0",
            "execute as @a[tag=!souffles_ici] run function atelier:souffles_arrivee"]
    levier = lambda p, v: f"block {txt(p)} donjon:levier_girouette[powered={v}]"                                       # noqa: E731
    tick += [f"execute if score #grand souffles matches 0 if {levier(p, 'true')} run function atelier:souffles_grand_on" for p in leviers]
    eteints = " ".join(f"if {levier(p, 'false')}" for p in leviers)
    tick.append(f"execute if score #grand souffles matches 1 {eteints} run function atelier:souffles_grand_off")
    for i, b in enumerate(infos["boutons"]):
        q = txt(b["pos"])
        tick.append(f"execute if block {q} minecraft:stone_button[powered=true] positioned {q} as @p[distance=..3.5] "
                    f"run function atelier:souffles_va_{b['vers']}")
    for k, (cle, p) in enumerate(plateformes, start=1):
        tick.append(f"execute as @a[{_selecteur(p, 1, 3, pos)},gamemode=!spectator] run scoreboard players set @s souffles_perche {k}")
    # les pieds sous le chemin de ronde, hors du bassin : on a manque son perchoir (a cote de l'ile, sous un essai, hors de la paroi)
    for x0, z0, x1, z1 in infos["bassin"]:
        coin = pos((x0, -26, z0))
        tick.append(f"tag @a[x={coin[0]},y={coin[1]},z={coin[2]},dx={x1 - x0},dy={infos['chute'] + 27},dz={z1 - z0}] add souffles_bassin")
    tick += ["execute as @a[gamemode=!spectator,gamemode=!creative,tag=!souffles_bassin] at @s "       # `at @s` : la colonne du joueur
             f"if entity @s[y=-64,dy={pos((0, infos['chute'], 0))[1] + 64}] run function atelier:souffles_rattrape",
             "tag @a remove souffles_bassin",
             "scoreboard players add #tic souffles 1", "execute if score #tic souffles matches 40.. run function atelier:souffles_son"]
    f["souffles_tick"] = "\n".join(tick) + "\n"
    f["souffles_arrivee"] = "\n".join([
        "# [claude-build] Un joueur arrive (ou revient apres une nouvelle pose) : mode aventure, ile d'arrivee, equipement.",
        "tag @s add souffles_ici", "gamemode adventure @s", f"tp @s {point(arrivee)}",
        f"spawnpoint @s {' '.join(str(int(v)) for v in pos(arrivee[:3]))} {arrivee[3]}", "scoreboard players set @s souffles_perche 0",
        "execute unless entity @s[tag=souffles_kit] run function atelier:souffles_kit"]) + "\n"
    f["souffles_kit"] = "\n".join([
        "# [claude-build] L'equipement, une fois : le grappin, la Cape lestee (a porter dans son emplacement), la paravoile en main gauche.",
        "tag @s add souffles_kit", "give @s donjon:grappin", "give @s donjon:cape_lestee",
        "item replace entity @s weapon.offhand with donjon:paravoile",
        'tellraw @s {"text":"Porte la Cape lestée dans son emplacement « cape » (inventaire). La paravoile est dans ta main gauche.","color":"aqua"}']) + "\n"
    rattrape = ["# [claude-build] Tombe : retour au dernier perchoir foule, sans degats."]
    rattrape.append("effect give @s minecraft:resistance 3 4 true")
    rattrape.append(f"execute unless score @s souffles_perche matches 1.. run tp @s {point(arrivee)}")
    for k, (cle, p) in enumerate(plateformes, start=1):
        rattrape.append(f"execute if score @s souffles_perche matches {k} run tp @s {point(p['perche'])}")
    rattrape.append("playsound minecraft:entity.enderman.teleport player @s ~ ~ ~ 0.5 1.4")
    f["souffles_rattrape"] = "\n".join(rattrape) + "\n"
    for cle in sorted({b["vers"] for b in infos["boutons"]}):
        p = infos["plateformes"][cle]
        k = [c for c, _ in plateformes].index(cle) + 1
        f[f"souffles_va_{cle}"] = "\n".join([
            f"# [claude-build] Un bouton envoie sur « {p['nom']} ».", f"scoreboard players set @s souffles_perche {k}",
            "effect give @s minecraft:resistance 3 4 true", f"tp @s {point(p['perche'])}"]) + "\n"
    return f
