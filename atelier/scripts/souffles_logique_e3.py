# [claude-build]
"""
souffles_logique_e3.py - les fonctions de datapack de l'etage 3 de la Tour des Souffles (version 4) : la porte du Nid que la cle du Nid ouvre,
l'Aire du Seraphin (le combat ; la herse de sortie et les trois coffres a la victoire ; l'entree reste ouverte), le Sanctuaire du Nid (la
paravoile dans le coffre du Nid a la victoire, une pour chaque joueur) et le premier envol (a l'atterrissage sur la plateforme 11, les quatre
courants du Grand Souffle se levent l'un apres l'autre). Les cinematiques : la victoire, l'envol. Aucun texte qui donne une solution.

Le combat : le Seraphin du mod, au Siege (invoque avec une « Perche »), garde dans son « Arene » (donjon 4.17.0), un mini-boss de VIE
points. Les ancrages des mats sont poses pour le combat. A sa mort le mod appelle le tag donjon:seraphin_mort, que
donjon_souffles.py ecrit : souffles_seraphin_mort. Le combat est declare par #boss 1 ; tout ce qui tue le Seraphin sans que ce soit une
victoire remet d'abord #boss a 0. Une fois venu, il reste tel qu'il est jusqu'a sa mort ou la remise a zero : partir ne le soigne pas.
construire(infos, txt, pos) rend {"f", "tick", "reset", "scenes", "charger"} comme souffles_logique_e1 et _e2.
"""
import souffles_butin as butin
import suspendu_cine

COMPTEURS = ("nidporte", "aire", "boss", "sanct", "parav", "rempli", "vide", "envol")
VIE = 120                                                        # les points de vie du Seraphin de la Tour (la config reste a l'ancien donjon) ; 150 jusqu'au 8/12
LORE_PARAVOILE = (r'''[minecraft:lore=["{\"text\":\"Plane au-dessus du vide : saute, puis ouvre-la en l'air avec Espace\",'''
                  r'''\"color\":\"gray\",\"italic\":false}","{\"text\":\"Au dos (case Back), elle s'ouvre même le grappin en main\",'''
                  r'''\"color\":\"gray\",\"italic\":false}"]]''')
SERAPHIN = "donjon:seraphin"
# le premier envol (Luca, 12/12) : la paravoile prise, on saute tout en bas du Puits ; au sol, plan fixe puis la camera monte le long du mat.
# Une colonne libre de y 21 a 85, a l'est du tronc (atelier/tests : test_la_paravoile_en_main_...) ; le regard, lui, ne bouge jamais.
ENVOL_CAMERA, ENVOL_REGARD, ENVOL_HAUT, ENVOL_DUREE, ENVOL_FIXE = (14.5, 22.6, -3.5), (-14.0, 5.0, 3.0), 76.0, 200, 40
FOND_DU_PUITS = (-17, 8, -17, 17, 21, 17)                         # du fond du bassin aux pieds sur le chemin de ronde
# sa carte, a la Zelda (Luca, 12/12) : le surnom en petit, le nom en grand
SURNOM, NOM = "Gardien ailé de l'Aire", "SÉRAPHIN"
# NoGravity : un /summon relit ce drapeau dans les donnees ; sans lui le Seraphin de donjon 4.15.0 tombe (4.16.0 le remet lui-meme)
BOSS = ('{{PersistenceRequired:1b,NoGravity:1b,Perche:[{perche}],Arene:[{arene}],'
        'attributes:[{{id:"minecraft:generic.max_health",base:{vie}d}}],Health:{vie}f,Tags:["souffles_seraphin","souffles_mob"]}}')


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
    # -------------------------------------------------------------------------------------------- la porte du Nid
    porte = e["porte_nid"]
    bas, haut = porte["cases"]
    etat = lambda moitie, ouverte: f"minecraft:iron_door[facing=west,half={moitie},hinge=left,open={ouverte},powered=false]"   # noqa: E731

    def poser_la_porte(ouverte):
        """Voir souffles_logique_e2 : une porte se pose par ses deux moities, retirees d'abord (le bas en premier)."""
        return [f"setblock {txt(bas)} minecraft:air", f"setblock {txt(haut)} minecraft:air", f"setblock {txt(bas)} {etat('lower', ouverte)}",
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
    # -------------------------------------------------------------------------------------------- le combat
    ax, az, rayon, plafond = aire["arene"]
    wx, wy, wz = pos((ax, plafond, az))
    boss = BOSS.format(perche=",".join(f"{v}d" for v in pos(aire["perche"])), arene=f"{wx}d,{wz}d,{rayon}.0d,{wy}.0d", vie=VIE)
    menage = [f"kill @e[type={SERAPHIN},tag=souffles_seraphin]", "kill @e[type=donjon:plume]"]
    f["souffles_aire_atteinte"] = _fichier(
        "La porte franchie : les mats prennent leur ancrage ; le Seraphin vient des qu'aucune scene ne joue. Ni herse d'entree (Luca, 4/12).",
        *menage, "scoreboard players set #aire souffles 1", "scoreboard players set #boss souffles 1", "scoreboard players set #venu souffles 0",
        sur_etape(0, 11) + "scoreboard players set #etape souffles 12", "function atelier:souffles_expl_aire",
        "function atelier:souffles_mats_prets", f"spawnpoint @a {apparition(infos['plateformes']['aire']['perche'])}")
    # on entre en combat une fois la porte passee, et on n'en sort que par sa mort
    tick.append(f"execute if score #aire souffles matches 0 if score #boss souffles matches 0 if entity @a[{zone(aire['declenche'])},gamemode=!spectator] "
                "run function atelier:souffles_aire_atteinte")
    f["souffles_seraphin_vient"] = _fichier(
        "Le Seraphin apparait et la camera le presente (une seule fois) : les joueurs regardent en spectateurs, il ne vise personne.",
        "scoreboard players set #venu souffles 1", f"summon {SERAPHIN} {mondial(*aire['apparition'])} {boss}",
        "function atelier:souffles_cine_debut_seraphin_presente")
    tick.append("execute if score #boss souffles matches 1 if score #venu souffles matches 0 if score #t cine matches 0 "
                "run function atelier:souffles_seraphin_vient")
    reset += [*menage, "scoreboard players set #venu souffles 0", "function atelier:souffles_mats_repos", *[f"setblock {txt(c)} {barreaux}" for c in aire["sortie"]],
              "tag @a remove souffles_paravoile"]
    # -------------------------------------------------------------------------------------------- la victoire
    coffres = [(cx + dx, y_pieds, cz - 12) for dx in (-4, 0, 4)]
    f["souffles_seraphin_mort"] = _fichier(
        "Le mod appelle ceci a la mort du Seraphin (tag donjon:seraphin_mort) : une victoire seulement pendant le combat. La herse de sortie se "
        "leve, trois coffres apparaissent.",
        "execute unless score #boss souffles matches 1 run return 0", "scoreboard players set #boss souffles 2", "kill @e[type=donjon:plume]",
        sur_etape(0, 12) + "scoreboard players set #etape souffles 13", "function atelier:souffles_expl_seraphin_vaincu",
        "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_seraphin",
        "execute unless score #libre cine matches 0 run function atelier:souffles_herse_sortie_ouvre",
        "execute unless score #libre cine matches 0 run function atelier:souffles_coffres_aire")
    f["souffles_coffres_aire"] = _fichier("Les trois coffres de la victoire apparaissent : le butin, un objet tire pour chaque joueur.",
                                          *[f"setblock {txt(c)} donjon:coffre_souffles[facing=south]{butin.MARQUE}" for c in coffres],
                                          *[f"particle minecraft:happy_villager {xyz(c, 0.8)} 0.4 0.4 0.4 0 16" for c in coffres])
    reset += [f"setblock {txt(c)} minecraft:air" for c in coffres]
    # -------------------------------------------------------------------------------------------- le Sanctuaire
    s = e["sanctuaire"]
    f["souffles_sanctuaire_atteint"] = _fichier(
        "La premiere fois qu'on entre au Sanctuaire apres la victoire : l'objectif (le coffre du Nid) et le point de reapparition.",
        "scoreboard players set #sanct souffles 1", sur_etape(0, 13) + "scoreboard players set #etape souffles 14",
        "function atelier:souffles_expl_sanctuaire",
        f"spawnpoint @a {apparition(infos['plateformes']['sanctuaire']['perche'])}")
    tick.append(f"execute if score #sanct souffles matches 0 if score #boss souffles matches 2 if entity @a[{zone(s['zone'])},gamemode=!spectator] "
                "run function atelier:souffles_sanctuaire_atteint")
    # -------------------------------------------------------------------------------------------- la paravoile, dans le coffre du Nid
    # elle s'obtient apres le mini-boss (Luca, 5/12) : les trois regles du tick attendent la victoire
    coffre = txt(s["coffre"])
    dedans = f'data block {coffre} Items[{{id:"donjon:paravoile"}}]'
    vaincu = "execute if score #boss souffles matches 2 "
    f["souffles_paravoile_coffre"] = _fichier(
        "La paravoile attend au milieu du coffre du Nid : a la victoire, puis quand un autre joueur le trouve vide.",
        # la trouvaille (donjon 4.38.0) marque le coffre une fois ouvert : on efface la marque pour que le joueur suivant la voie aussi
        f"data remove block {coffre} NeoForgeData.trouvee",
        f"item replace block {coffre} container.13 with donjon:paravoile{LORE_PARAVOILE}", "scoreboard players set #rempli souffles 1",
        "scoreboard players set #vide souffles 0")
    f["souffles_paravoile_prise"] = _fichier(
        "Un joueur a pris sa paravoile (une fois par joueur) : comment la porter, et ou aller.",
        "tag @s add souffles_paravoile", "scoreboard players set #parav souffles 1", "function atelier:souffles_expl_paravoile",
        "title @s times 10 80 20", 'title @s subtitle {"text":"Saute tout en bas du Puits","color":"aqua","italic":true}',
        'title @s title {"text":""}',
        # un second joueur qui la prend plus tard ne ramene pas l'objectif de tous en arriere
        sur_etape(0, 14) + "scoreboard players set #etape souffles 15",
        "playsound minecraft:ui.toast.challenge_complete player @s ~ ~ ~ 1 1")
    # la prise d'abord : une paravoile sortie d'un maj-clic compte avant qu'on regarnisse le coffre. Une paravoile tenue au curseur n'est pas
    # encore dans l'inventaire : on ne regarnit donc qu'apres une premiere prise reelle (#parav), et 3 s plus tard.
    tick += [vaincu + 'as @a[tag=!souffles_paravoile,gamemode=!spectator,'
             'nbt={Inventory:[{id:"donjon:paravoile"}]}] at @s run function atelier:souffles_paravoile_prise',
             vaincu + f"if score #rempli souffles matches 0 if block {coffre} donjon:coffre_souffles run function atelier:souffles_paravoile_coffre",
             f"execute if {dedans} run scoreboard players set #vide souffles 0",
             vaincu + f"if score #rempli souffles matches 1 if score #parav souffles matches 1.. unless {dedans} "
             f"positioned {xyz(s['coffre'])} if entity @a[distance=..8,tag=!souffles_paravoile,gamemode=!spectator] "
             "run scoreboard players add #vide souffles 1",
             "execute if score #vide souffles matches 60.. run function atelier:souffles_paravoile_coffre"]
    reset.append(f"data remove block {coffre} Items")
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
    f["souffles_envol_atteint"] = _fichier(
        "La premiere fois qu'un joueur a sa paravoile touche le fond du Puits : l'objectif, puis le Grand Souffle se leve (cinematique).",
        "scoreboard players set #envol souffles 1", sur_etape(0, 15) + "scoreboard players set #etape souffles 16", "function atelier:souffles_expl_envol",
        "scoreboard players operation #libre cine = #t cine", "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_envol",
        "execute unless score #libre cine matches 0 run function atelier:souffles_grand_tous")
    f["souffles_grand_tous"] = _fichier("Les quatre courants se levent l'un apres l'autre (sans cinematique : tous ensemble).",
                                        *[f"function atelier:souffles_grand_on_{k}" for k in range(1, len(grand) + 1)], "function atelier:souffles_grand_fin")
    tick.append(f"execute if score #envol souffles matches 0 if score #boss souffles matches 2 "
                f"if entity @a[{zone(FOND_DU_PUITS)},tag=souffles_paravoile,gamemode=!spectator] run function atelier:souffles_envol_atteint")

    bx, by, bz = aire["apparition"]

    bas = ENVOL_CAMERA
    haut = (bas[0], ENVOL_HAUT, bas[2])
    monte = lambda f: tuple(bas[i] + (haut[i] - bas[i]) * f for i in range(3))                                      # noqa: E731
    camera = [(1, bas), (ENVOL_FIXE, bas), (ENVOL_FIXE + 1, bas), (ENVOL_FIXE + 20, monte(0.03)), (ENVOL_DUREE, haut)]
    envol_cles = (camera, [(t, tuple(p[i] + ENVOL_REGARD[i] for i in range(3))) for t, p in camera])
    y_camera = suspendu_cine.chemin(camera)
    envol = {15: ["function atelier:souffles_grand_on_1"], ENVOL_DUREE - 15: ["function atelier:souffles_grand_fin"]}
    for k, c in enumerate(grand[1:], start=2):
        t = next(t for t in range(ENVOL_FIXE, ENVOL_DUREE) if y_camera(t)[1] >= c["boite"][1] - 8)
        envol[t] = [f"function atelier:souffles_grand_on_{k}"]

    def scenes(scene, note):
        sx, sy, sz = pos((bx, by + 1.5, bz))
        battement = f"playsound minecraft:entity.ender_dragon.flap hostile @a[tag=cine] {sx} {sy} {sz} 3 0.7"
        carte = ["title @a[tag=cine] times 5 55 15", f'title @a[tag=cine] subtitle {{"text":"{SURNOM}","color":"gray","italic":true}}',
                 f'title @a[tag=cine] title {{"text":"{NOM}","color":"gold","bold":true}}',
                 f"playsound minecraft:entity.ender_dragon.growl hostile @a[tag=cine] {sx} {sy} {sz} 4 0.9"]
        return {
            # sa presentation : de l'entree de l'Aire, la camera monte vers lui et finit en gros plan, son nom s'inscrit
            "seraphin_presente": scene((bx, by + 1.5, bz), (cx + 6.5, y_pieds + 2.0, cz + 11.5), 0.3, 110, (cx, y_pieds, cz), 30,
                                       {1: [note("bass", 0.5, 2), battement], 20: [battement], 30: [f"particle minecraft:cloud {sx} {sy} {sz} 1.5 1 1.5 0.02 30"],
                                        40: [battement], 45: carte, 85: [note("bell", 0.8, 2)]}),
            # la victoire : la herse de sortie se leve, les trois coffres apparaissent
            "seraphin": scene((cx - 10.5, y_pieds + 8.0, cz - 14.5), (cx + 6.5, y_pieds + 12.0, cz + 8.5), 0.5, 120, (cx, y_pieds, cz), 30,
                              {30: ["function atelier:souffles_herse_sortie_ouvre"], 60: ["function atelier:souffles_coffres_aire"],
                               70: [note("chime", 1.0)], 95: [note("chime", 1.3)]}),
            # le premier envol : au fond du Puits, plan fixe sur le pied du mat (le premier courant s'y leve), puis la camera monte et les
            # trois autres se levent a mesure qu'elle arrive a leur hauteur
            "envol": scene(None, None, None, ENVOL_DUREE, (0, 21, 0), 30, envol, cles=envol_cles),
        }

    return {"f": f, "tick": tick, "reset": reset, "scenes": scenes, "charger": []}
