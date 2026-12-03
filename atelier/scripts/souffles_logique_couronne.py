# [claude-build]
"""
souffles_logique_couronne.py - les fonctions de datapack de la fin de la Tour des Souffles (version 6a) : la Porte des Trois Pennes qui
s'ouvre quand les trois lampes brillent, le combat contre le Seraphin du mod sur la Couronne, la victoire (six coffres, le garde-corps de
l'est qui s'ouvre : le Grand Saut), le lac et ses cloches, le rattrapage de l'escalier et de la Couronne. Aucun texte qui donne une solution,
rien dans le chat. construire(infos, txt, pos) rend {"f", "tick", "reset", "scenes", "charger", "arrivee", "apres"} comme les ailes.

Le Seraphin se bat avec sa propre intelligence (donjon 4.16.0 : invoque avec une « Perche », il tient le Siege). A sa mort le mod appelle le tag donjon:seraphin_mort, que donjon_souffles.py
ecrit : souffles_seraphin_mort. Le combat est declare par #couronne 1 ; tout ce qui tue le Seraphin sans que ce soit une victoire remet
d'abord #couronne a 0.
"""
COMPTEURS = ("porte3", "couronne", "absent", "lac")
PLATEFORMES = ("pied_escalier", "haut_escalier", "couronne", "lac")
ABSENCE = 200                                               # ticks sans personne a la Couronne avant que le combat recommence
LOIN = 40                                                   # au-dela, le Seraphin est ramene
SOUS_ESCALIER, SOUS_COURONNE = 82, 90                       # les pieds sous cette hauteur : tombe de l'escalier, de la Couronne
TOIT_DU_PUITS = (-22, 90, -22, 22, 130, 22)                 # de l'escalier ou de la Couronne, on ne va pas au faite du Puits (ni en planant)
SERAPHIN = 'donjon:seraphin'
# NoGravity : un /summon relit ce drapeau dans les donnees ; sans lui le Seraphin de donjon 4.15.0 tombe (4.16.0 le remet lui-meme)
BOSS = '{{PersistenceRequired:1b,NoGravity:1b,Perche:[{perche}],Tags:["souffles_seraphin","souffles_mob"]}}'
BORD = "donjon:garde_corps[north=true,south=true,east=false,west=false]"


def _fichier(titre, *lignes):
    return "\n".join([f"# [claude-build] {titre}", *lignes]) + "\n"


def construire(infos, txt, pos):
    c = infos["couronne"]
    f, tick, reset = {}, [], []

    def zone(boite):
        x0, y0, z0, x1, y1, z1 = boite
        p = pos((x0, y0, z0))
        return f"x={p[0]},y={p[1]},z={p[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"

    def apparition(p):
        return f"{' '.join(str(int(v // 1)) for v in pos(p[:3]))} {p[3]}"

    def point(p):
        x, y, z, lacet = p
        return f"{' '.join(str(v) for v in pos((x, y, z)))} {lacet} 0"

    def xyz(p, dy=0.0):
        return " ".join(str(v) for v in pos((p[0] + 0.5, p[1] + dy, p[2] + 0.5)))

    joueurs = lambda boite: f"@a[{zone(boite)},gamemode=!spectator]"                                               # noqa: E731
    cloche = lambda p: f"block {txt(p)} donjon:bouton_carillon[powered=true]"                                      # noqa: E731
    perche = lambda cle: infos["plateformes"][cle]["perche"]                                                       # noqa: E731
    avant = lambda etape: f"execute if score #etape souffles matches ..{etape - 1} run scoreboard players set #etape souffles {etape}"   # noqa: E731
    libre = "scoreboard players operation #libre cine = #t cine"
    scene = lambda nom: f"execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_{nom}"      # noqa: E731
    sinon = lambda nom: f"execute unless score #libre cine matches 0 run function atelier:souffles_{nom}"             # noqa: E731
    # -------------------------------------------------------------------------------------------- la Porte des Trois Pennes
    porte = c["porte"]
    haut = max(p[1] for p in porte)
    metal = lambda p: "minecraft:waxed_chiseled_copper" if p[1] == haut else "minecraft:waxed_copper_block"        # noqa: E731
    milieu = porte[len(porte) // 2]
    f["souffles_porte_pennes"] = _fichier(
        "Les trois lampes brillent : la Porte des Trois Pennes s'ouvre (cinematique).", "scoreboard players set #porte3 souffles 1", avant(22),
        "function atelier:souffles_expl_porte_pennes", "function atelier:souffles_cine_debut_pennes")
    f["souffles_porte_pennes_ouvre"] = _fichier(
        "La porte de cuivre du perron disparait.", *[f"setblock {txt(p)} minecraft:air" for p in porte],
        f"playsound minecraft:block.iron_door.open block @a {xyz(milieu)} 6 0.5",
        f"particle minecraft:end_rod {xyz(milieu, 0.5)} 0.6 1.2 0.8 0.03 60")
    tick += ["execute if score #lampes souffles matches 3 if score #porte3 souffles matches 0 if score #t cine matches 0 "
             "run function atelier:souffles_porte_pennes",
             f"execute if score #porte3 souffles matches 1 if score #t cine matches 0 if block {txt(porte[0])} minecraft:waxed_copper_block "
             "run function atelier:souffles_porte_pennes_ouvre"]
    reset += [f"setblock {txt(p)} {metal(p)}" for p in porte]
    # -------------------------------------------------------------------------------------------- le combat
    centre = c["centre"]
    seraphin = f"@e[type={SERAPHIN},tag=souffles_seraphin"
    apparait = " ".join(str(v) for v in pos(c["apparition"]))
    boss = BOSS.format(perche=",".join(f"{v}d" for v in pos(c["perche"])))
    menage = [f"kill @e[type={SERAPHIN},tag=souffles_seraphin]", "kill @e[type=donjon:plume]"]
    f["souffles_couronne_atteinte"] = _fichier(
        "La premiere fois qu'on entre sur la Couronne : le Seraphin apparait, le point de reapparition est a l'entree, cinematique.", *menage,
        "scoreboard players set #couronne souffles 1", "scoreboard players set #absent souffles 0", avant(23),
        f"summon {SERAPHIN} {apparait} {boss}", f"spawnpoint @a {apparition(perche('couronne'))}", "function atelier:souffles_expl_couronne",
        libre, scene("couronne"))
    tick.append(f"execute if score #couronne souffles matches 0 if entity {joueurs(c['entree'])} run function atelier:souffles_couronne_atteinte")
    f["souffles_couronne_tick"] = _fichier(
        "Le combat : s'il n'y a plus personne, il recommencera ; le Seraphin ne quitte pas les parages.",
        f"execute if entity {joueurs(c['zone'])} run scoreboard players set #absent souffles 0",
        f"execute unless entity {joueurs(c['zone'])} run scoreboard players add #absent souffles 1",
        f"execute positioned {txt(centre)} as {seraphin},distance={LOIN}..] run tp @s {apparait}",
        f"execute if score #absent souffles matches {ABSENCE}.. run function atelier:souffles_couronne_recommence")
    tick.append("execute if score #couronne souffles matches 1 if score #t cine matches 0 run function atelier:souffles_couronne_tick")
    f["souffles_couronne_recommence"] = _fichier(
        "Plus personne sur la Couronne : le Seraphin disparait, il reviendra a la prochaine entree.",
        "scoreboard players set #couronne souffles 0", "scoreboard players set #absent souffles 0", *menage)
    reset += menage
    # -------------------------------------------------------------------------------------------- la victoire : les coffres, le Grand Saut
    bord, coffres = c["bord_est"], c["coffres"]
    f["souffles_seraphin_mort"] = _fichier(
        "Le mod appelle ceci a la mort du Seraphin (tag donjon:seraphin_mort) : une victoire seulement pendant le combat.",
        "execute unless score #couronne souffles matches 1 run return 0", "scoreboard players set #couronne souffles 2", avant(24),
        "kill @e[type=donjon:plume]", "function atelier:souffles_expl_seraphin_vaincu", libre, scene("seraphin"), sinon("saut_ouvre"),
        sinon("coffres_couronne"))
    f["souffles_saut_ouvre"] = _fichier(
        "Le garde-corps de l'est disparait : le Grand Saut.", *[f"setblock {txt(p)} minecraft:air" for p in bord],
        f"playsound minecraft:block.beacon.activate master @a {xyz(bord[2])} 6 0.8",
        f"particle minecraft:end_rod {xyz(bord[2], 0.5)} 0.4 0.4 1.6 0.03 50")
    f["souffles_coffres_couronne"] = _fichier(
        "Les six coffres de la victoire apparaissent (vides pour l'instant).",
        *[f"setblock {txt(p)} minecraft:chest[facing=east]" for p in coffres],
        *[f"particle minecraft:happy_villager {xyz(p, 0.8)} 0.4 0.4 0.4 0 12" for p in coffres])
    tick += [f"execute if score #couronne souffles matches 2 if score #t cine matches 0 if block {txt(bord[0])} donjon:garde_corps "
             "run function atelier:souffles_saut_ouvre",
             f"execute if score #couronne souffles matches 2 if score #t cine matches 0 unless block {txt(coffres[0])} minecraft:chest "
             "run function atelier:souffles_coffres_couronne"]
    reset += [*[f"setblock {txt(p)} {BORD}" for p in bord], *[f"setblock {txt(p)} minecraft:air" for p in coffres]]
    # -------------------------------------------------------------------------------------------- le lac et ses cloches
    lac = infos["plateformes"]["lac"]
    x0, x1, z0, z1 = lac["boite"]
    f["souffles_lac_atteint"] = _fichier(
        "La premiere fois qu'on arrive au lac apres la victoire : le point de reapparition, une cloche attend.",
        "scoreboard players set #lac souffles 1", f"spawnpoint @a {apparition(perche('lac'))}", "function atelier:souffles_expl_lac")
    tick.append(f"execute if score #couronne souffles matches 2 if score #lac souffles matches 0 if entity "
                f"{joueurs((x0, lac['y'], z0, x1, lac['y'] + 3, z1))} run function atelier:souffles_lac_atteint")
    f["souffles_delivrance"] = _fichier(
        "La Tour des Souffles est delivree.", "scoreboard players set #etape souffles 25", f"spawnpoint @s {apparition(infos['arrivee'])}",
        "function atelier:souffles_expl_delivree", "playsound minecraft:ui.toast.challenge_complete master @a ~ ~ ~ 1 1")
    f["souffles_rappel_lac"] = _fichier(
        "Les cloches du lac : apres la victoire elles ramenent au Parvis et la Tour est delivree ; sinon, au perron.",
        "playsound minecraft:block.bell.use block @a ~ ~ ~ 2 1.0", "effect give @s minecraft:resistance 3 4 true",
        f"execute if score #couronne souffles matches 2 run tp @s {point(infos['arrivee'])}",
        f"execute unless score #couronne souffles matches 2 run tp @s {point(perche('perron'))}",
        "execute if score #couronne souffles matches 2 run function atelier:souffles_delivrance",
        "scoreboard players set @s souffles_perche 0",
        "execute at @s run playsound minecraft:block.bell.use player @s ~ ~ ~ 1 1.2")
    for p in c["cloches"]:
        tick.append(f"execute if {cloche(p)} positioned {txt(p)} as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_lac")
    # -------------------------------------------------------------------------------------------- le rattrapage (lit la plateforme retenue)
    cles = list(infos["plateformes"])
    pied, sommet, couronne_ = (cles.index(k) + 1 for k in ("pied_escalier", "haut_escalier", "couronne"))
    de = lambda rangs: f"scores={{souffles_perche={rangs}}},gamemode=!spectator,gamemode=!creative"                  # noqa: E731
    sous = lambda h: f"at @s if entity @s[y=-64,dy={pos((0, h - 1, 0))[1] + 64}] run function atelier:souffles_rattrape"   # noqa: E731
    apres = [f"execute as @a[{de(f'{pied}..{sommet}')}] {sous(SOUS_ESCALIER)}",
             f"execute unless score #couronne souffles matches 2 as @a[{de(couronne_)}] {sous(SOUS_COURONNE)}",
             f"execute as @a[{de(f'{pied}..{couronne_}')},{zone(TOIT_DU_PUITS)}] run function atelier:souffles_rattrape"]
    arrivee = [f"execute if score #etape souffles matches 22 run spawnpoint @s {apparition(perche('perron'))}",
               f"execute if score #etape souffles matches 23..24 run spawnpoint @s {apparition(perche('couronne'))}",
               f"execute if score #etape souffles matches 25 run spawnpoint @s {apparition(infos['arrivee'])}"]

    def scenes(scene_, note):
        return {
            # du perron, la camera s'approche de la porte de cuivre : elle disparait
            # (rayon large : la derniere penne se prend loin du perron, on doit voir la porte s'ouvrir quand meme)
            "pennes": scene_((-15.5, 87.0, -10.5), (-8.5, 87.5, -10.5), 0.5, 100, (-15, 85, -11), 200,
                             {15: [note("bass", 0.6, 2)], 40: ["function atelier:souffles_porte_pennes_ouvre"], 70: [note("chime", 1.0)]}),
            # la Couronne vue d'au-dessus de l'entree : le Seraphin est la
            "couronne": scene_((0.5, 108.0, 66.5), (0.5, 113.0, 36.5), 0.45, 100, centre, 40,
                               {10: [note("bass", 0.5, 2)], 55: [note("bell", 0.7, 2)]}),
            # la victoire, vue de haut : le garde-corps de l'est s'ouvre, les coffres apparaissent
            "seraphin": scene_((0.5, 101.0, 60.5), (0.5, 126.0, 35.5), 0.6, 120, centre, 40,
                               {30: ["function atelier:souffles_saut_ouvre"], 60: ["function atelier:souffles_coffres_couronne"],
                                70: [note("chime", 1.0)], 95: [note("chime", 1.3)]}),
        }

    return {"f": f, "tick": tick, "reset": reset, "scenes": scenes, "charger": [], "arrivee": arrivee, "apres": apres}
