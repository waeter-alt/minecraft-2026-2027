# [claude-build]
"""
souffles_logique_couronne.py - les fonctions de datapack de la fin de la Tour des Souffles (version 6a) : la Porte des Trois Pennes qui
s'ouvre quand les trois lampes brillent, la Couronne (le garde-corps de l'est qui s'ouvre a l'arrivee : le Grand Saut), le lac et ses
cloches, le rattrapage de l'escalier et de la Couronne. Aucun texte qui donne une solution, rien dans le chat. construire(infos, txt, pos)
rend {"f", "tick", "reset", "scenes", "charger", "arrivee", "apres"} comme les ailes.

Le Seraphin se bat dans l'Aire (souffles_logique_e3, decision de Luca du 4/12) : la Couronne attend le boss final, pas encore modelise.
D'ici la, y arriver suffit : #couronne 2 (comme une victoire pour le lac, la delivrance et le rattrapage), sans coffres.
"""
COMPTEURS = ("porte3", "couronne", "lac")
PLATEFORMES = ("pied_escalier", "haut_escalier", "couronne", "lac")
SOUS_ESCALIER, SOUS_COURONNE = 82, 90                       # les pieds sous cette hauteur : tombe de l'escalier, de la Couronne
TOIT_DU_PUITS = (-22, 90, -22, 22, 130, 22)                 # de l'escalier ou de la Couronne, on ne va pas au faite du Puits (ni en planant)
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
    # -------------------------------------------------------------------------------------------- la Couronne : le Grand Saut
    bord = c["bord_est"]
    f["souffles_couronne_atteinte"] = _fichier(
        "La premiere fois qu'on entre sur la Couronne : le point de reapparition est a l'entree, le garde-corps de l'est s'ouvre.",
        "scoreboard players set #couronne souffles 2", avant(24), f"spawnpoint @a {apparition(perche('couronne'))}",
        "function atelier:souffles_expl_couronne", "function atelier:souffles_saut_ouvre")
    tick.append(f"execute if score #couronne souffles matches 0 if entity {joueurs(c['entree'])} run function atelier:souffles_couronne_atteinte")
    f["souffles_saut_ouvre"] = _fichier(
        "Le garde-corps de l'est disparait : le Grand Saut.", *[f"setblock {txt(p)} minecraft:air" for p in bord],
        f"playsound minecraft:block.beacon.activate master @a {xyz(bord[2])} 6 0.8",
        f"particle minecraft:end_rod {xyz(bord[2], 0.5)} 0.4 0.4 1.6 0.03 50")
    tick.append(f"execute if score #couronne souffles matches 2 if score #t cine matches 0 if block {txt(bord[0])} donjon:garde_corps "
                "run function atelier:souffles_saut_ouvre")
    reset += [f"setblock {txt(p)} {BORD}" for p in bord]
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
        }

    return {"f": f, "tick": tick, "reset": reset, "scenes": scenes, "charger": [], "arrivee": arrivee, "apres": apres}
