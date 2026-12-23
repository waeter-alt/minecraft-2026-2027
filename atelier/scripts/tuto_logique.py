# [claude-build]
"""tuto_logique.py - les fonctions de datapack du Cloitre des Trois Sceaux (donjon 4, ancien donjon TUTO) : la pose (refaite d'elle-meme quand la version change), l'arrivee, les chutes
rattrapees au dernier perchoir, les trois ailes (herse du Tirant, cloches et levier de fin d'aile, sceaux de la stele), la Cour d'Armes et son
Mannequin d'armes, le souffle du Preau, le Belvedere et son Precepteur, et la remise a zero (/function atelier:tuto_reset).
Quatre scenes seulement (Luca, 21/12 : un donjon qu'on refait pour farmer) : l'arrivee et son titre, la presentation du Mannequin et celle du
Gardien (a la Zelda : gros plan, NOM et surnom), la montee du souffle apres les trois sceaux. Le reste (sceaux, coffres) se passe sur place,
son et particules, sans prendre la camera. Aucun autre texte a l'ecran (pas meme le nom des salles), aucune direction cardinale. Les joueurs arrivent avec le grappin, la cape lestee et la
paravoile : rien ici ne les donne ni ne les reprend. Les neuf coffres portent la marque butin « tuto » (roue de butin, nouveau tirage a
chaque remise a zero). Les ailes des Racines et de la Station sont ouvertes des le depart ; celle des Souffles est derriere le Mannequin.
fonctions(infos, places, bornes, version, origine) rend {nom: texte} ; `places` : [(structure, coin du gabarit)]."""
import station_cine
import suspendu_cine

OBJECTIFS = ("tuto", "tuto_perche", "cine", "cine_mode", "butin")
REGLES = ("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule keepInventory true",
          "gamerule fallDamage false", "gamerule commandBlockOutput false", "gamerule sendCommandFeedback false", "gamerule announceAdvancements false",
          "gamerule spawnRadius 0", "difficulty normal", "time set 6000", "weather clear")
COMPTEURS = ("racines", "station", "armes", "souffles", "boss", "vents", "herse", "colonne", "vu", "parvis", "n", "fosse", "tirant", "atelier_s1")
NOM = "Le Cloître des Trois Sceaux"
MANNEQUIN = ("MANNEQUIN D'ARMES", "Il a retenu tous vos gestes")
# un grand titre de plus de 17 lettres sort de l'ecran (vu en jeu le 21/12) : le reste du nom passe en sous-titre
TITRE = ("Le Cloître", "des Trois Sceaux · Donjon 4")
PRECEPTEUR = ("LE GARDIEN", "des Sceaux, le dernier examen")


def _fichier(titre, *lignes):
    return "\n".join([f"# [claude-build] {titre}", *lignes]) + "\n"


def _avant(cible, depart, reste, duree):
    """Un travelling avant : la camera avance en ligne droite de `depart` vers `cible` (il en reste `reste`), sans jamais tourner."""
    fin = tuple(cible[i] + (depart[i] - cible[i]) * reste for i in range(3))
    return [(1, depart), (duree, fin)], [(1, cible), (duree, cible)]


def fonctions(infos, places, bornes, version, origine):
    ox, oy, oz = origine

    def m(p):
        """Un point du gabarit en coordonnees monde (reels)."""
        return (p[0] + ox, p[1] + oy, p[2] + oz)

    def t(p):
        """Une case du gabarit en coordonnees monde (texte)."""
        q = m(p)
        return " ".join(str(int(v)) if float(v).is_integer() else f"{v:g}" for v in q)

    def point(p):
        x, y, z, lacet = p
        return f"{t((x, y, z))} {lacet} 0"

    def case(p):
        return " ".join(str(int(v // 1)) for v in m(p[:3]))

    def zone(b):
        x0, y0, z0, x1, y1, z1 = b
        c = m((x0, y0, z0))
        return f"x={c[0]},y={c[1]},z={c[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"

    def doubles(*pts):
        return ",".join(f"{v:.1f}d" for p in pts for v in m(p))

    f = {}
    # -------------------------------------------------------------------------------------------- la pose
    f["tuto_charger"] = _fichier(
        "A chaque chargement : les objectifs ; si le monde n'est pas a cette version de la pose, on repose.",
        *[f"scoreboard objectives add {o} dummy" for o in OBJECTIFS],
        f"execute unless score #version tuto matches {version} run function atelier:tuto_preparer")
    (x0, y0, z0), (x1, y1, z1) = bornes
    coins = f"{x0 + ox} {z0 + oz} {x1 + ox} {z1 + oz}"
    vider = []
    for a in range(x0, x1 + 1, 32):
        for b in range(y0, y1 + 1, 32):
            for c in range(z0, z1 + 1, 32):
                vider.append(f"fill {t((a, b, c))} {t((min(a + 31, x1), min(b + 31, y1), min(c + 31, z1)))} minecraft:air")
    eau = [v.replace("minecraft:air", "minecraft:air replace minecraft:water") for v in vider]
    f["tuto_pose_eau"] = _fichier("L'eau d'abord, d'un seul coup : sinon elle coulerait des tranches pas encore videes.", *eau)
    vider[0:0] = ["function atelier:tuto_pose_eau"]
    etapes = [vider[i:i + 12] for i in range(0, len(vider), 12)] + [[f"place template atelier:{nom} {t(coin)}"] for nom, coin in places]
    noms = ["tuto_pose", *[f"tuto_pose_{i + 2}" for i in range(len(etapes))], "tuto_pose_fin"]
    f["tuto_preparer"] = _fichier(
        "Avant la pose : une scene en cours s'arrete, les joueurs flottent en spectateurs, puis la pose commence.",
        "scoreboard players set #pret tuto 0", "function atelier:tuto_cine_fin", "gamemode spectator @a", "tag @a remove tuto_ici",
        f'tellraw @a {{"text":"{NOM} se construit : une vingtaine de secondes, ne mets pas en pause.","color":"gold"}}',
        *[f"schedule clear atelier:{n}" for n in noms], "schedule function atelier:tuto_pose 100t")
    f["tuto_pose"] = _fichier("Charge toute l'emprise, puis pose.", f"forceload add {coins}", "schedule function atelier:tuto_pose_2 60t")
    for i, cmds in enumerate(etapes):
        suite = f"schedule function atelier:tuto_pose_{i + 3} 2t" if i + 1 < len(etapes) else "schedule function atelier:tuto_pose_fin 20t"
        f[f"tuto_pose_{i + 2}"] = _fichier(f"Pose, etape {i + 1} sur {len(etapes)}.", *cmds, suite)
    ax, ay, az, _ = infos["arrivee"]
    f["tuto_pose_fin"] = _fichier(
        "La pose est faite : regles du monde, etat de depart, version retenue.", "kill @e[type=minecraft:item]",
        *REGLES, "defaultgamemode adventure", f"setworldspawn {case((ax, ay, az))}", "function atelier:tuto_reset_suite",
        f"forceload remove {coins}", f"scoreboard players set #version tuto {version}", "scoreboard players set #pret tuto 1",
        f'tellraw @a {{"text":"{NOM} est prêt.","color":"green"}}')

    # -------------------------------------------------------------------------------------------- les objets du decor qui changent
    def barres(cases, axe):
        etat = "east=true,west=true" if axe == "x" else "north=true,south=true"
        return [f"setblock {t(p)} minecraft:iron_bars[{etat}]" for p in cases]

    def air(cases):
        return [f"setblock {t(p)} minecraft:air" for p in cases]

    def courant(boite, allume):
        x0_, y0_, z0_, x1_, y1_, z1_ = boite
        if allume:
            return [f"fill {t((x0_, y0_, z0_))} {t((x1_, y1_, z1_))} donjon:courant_air[facing=up,force=2] replace minecraft:air"]
        return [f"fill {t((x0_, y0_, z0_))} {t((x1_, y1_, z1_))} minecraft:air replace donjon:courant_air"]

    def coffre(bloc, p, face, contenu=None):
        donnees = f'{{Items:[{{Slot:13b,id:"{contenu}",count:1}}]}}' if contenu else '{NeoForgeData:{butin:"tuto"}}'
        return [f"setblock {t(p)} minecraft:air", f"setblock {t(p)} donjon:{bloc}[facing={face}]{donnees}"]

    def coffres(bloc, cle, face):
        """Le coffre `cle` et ses deux voisins (trois par salle)."""
        return [c for p in [infos[cle]] + infos["coffres_en_plus"][cle] for c in coffre(bloc, p, face)]

    sceau = {n: t(p) for n, p in infos["sceaux"].items()}
    perches = infos["perches"]
    mannequin = (f"summon donjon:mannequin_armes {t(infos['apparition_mannequin'])} {{Tags:[\"tuto_mannequin\",\"tuto_mob\"],PersistenceRequired:1b,"
                 f"Rotation:[-28f,0f],Perches:[{doubles(*perches)}],Fond:[{doubles(infos['fond'])}],Retour:[{doubles(infos['retour'])}]}}")
    postes = infos["postes"]
    precepteur = (f"summon donjon:precepteur {t(postes[0])} {{Tags:[\"tuto_precepteur\",\"tuto_mob\"],PersistenceRequired:1b,Endormi:1b,"
                  f"Rotation:[143f,0f],Postes:[{doubles(*postes)}]}}")
    cloche_r, levier_s, cloche_s, cloche_f = infos["cloche_racines"], infos["levier_station"], infos["cloche_souffles"], infos["cloche_fin"]
    f["tuto_reset_suite"] = _fichier(
        "Etat de depart : ailes des Racines et de la Station ouvertes, herses fermees, sceaux eteints, souffle du Preau endormi, coffres "
        "regarnis (nouveau tirage du butin), gardiens retires. Le grappin, la cape et la paravoile restent aux joueurs (ce sont les leurs).",
        "function atelier:tuto_cine_fin", *[f"scoreboard players set #{c} tuto 0" for c in COMPTEURS],
        "kill @e[tag=tuto_mob]", "kill @e[type=minecraft:arrow]", "kill @e[type=minecraft:evoker_fangs]",
        *barres(infos["herse_racines"], "z"), f"setblock {t(infos['anneau'])} donjon:anneau_traction[facing=east,tire=false]",
        *air(infos["grille_station"]), *air(infos["grille_armes"]), *air(infos["herse_entree"]), *barres(infos["herse_sortie"], "x"),
        *[f"setblock {t(p)} donjon:planche_station[axis=z,waterlogged=true]" for p in infos["barrage"]],
        *[f"setblock {s} minecraft:polished_deepslate" for s in sceau.values()],
        f"setblock {t(cloche_r)} donjon:cloche_racine[face=floor,facing=east,powered=false]",
        f"setblock {t(levier_s)} donjon:levier_station[face=wall,facing=west,powered=false]",
        f"setblock {t(cloche_s)} donjon:bouton_carillon[face=floor,facing=south,powered=false,rappel=true]",
        f"setblock {t(cloche_f)} minecraft:air",
        *coffres("coffre_racines", "garde_racines", "south"), *coffres("coffre_station", "garde_station", "south"),
        *[f"setblock {t(p)} minecraft:air" for p in [infos["coffre_armes"]] + infos["coffres_en_plus"]["coffre_armes"]],
        *coffres("coffre_racines", "butin_racines", "east"), *coffres("coffre_station", "butin_station", "east"),
        *coffres("coffre_souffles", "butin_souffles", "south"),
        *[f"setblock {t(p)} minecraft:air" for p in infos["coffres_fin"].values()],
        *courant(infos["colonne_preau"], False), f"setblock {t(infos['temoin_preau'])} minecraft:air",
        *[c for v in infos["vents"] for c in courant(v, False)], *courant(infos["courant_tirant"], True),
        "scoreboard players add tuto butin 1",
        *[f"tag @a remove tuto_vu_{k}" for k in range(len(infos["salles"]))], "tag @a remove tuto_ici")

    # -------------------------------------------------------------------------------------------- l'arrivee, les perchoirs, les chutes
    f["tuto_reset_suite"] += f"forceload remove {coins}\n"
    # le donjon s'etend sur 165 blocs : une remise a zero lancee du Parvis (ou de la cloche) doit d'abord charger les ailes lointaines, sinon
    # les coffres, les planches et l'anneau du bout des ailes ne sont pas remis (un setblock dans un chunk non charge echoue sans bruit)
    f["tuto_reset"] = _fichier("Remise a zero : charge toute l'emprise, puis remet tout en place.", f"forceload add {coins}",
                               "schedule function atelier:tuto_reset_suite 40t")
    f["tuto_arrivee"] = _fichier(
        "Un joueur arrive (ou revient apres une remise a zero) : mode aventure, le Parvis, puis le donjon montre une fois.",
        "tag @s add tuto_ici", "gamemode adventure @s", f"tp @s {point(infos['arrivee'])}", f"spawnpoint @s {case(infos['arrivee'])}",
        "scoreboard players set @s tuto_perche 1",
        "execute if score #vu tuto matches 0 run scoreboard players set #parvis tuto 40", "scoreboard players set #vu tuto 1")
    tick_perches = []
    rattrape = ["effect give @s minecraft:resistance 3 4 true"]
    for k, (nom, boite, p) in enumerate(infos["perchoirs"], start=1):
        f[f"tuto_perche_{k}"] = _fichier(f"Le joueur foule le perchoir « {nom} » : c'est la qu'il revient s'il tombe ou meurt.",
                                         f"scoreboard players set @s tuto_perche {k}", f"spawnpoint @s {case(p)} {p[3]}")
        tick_perches.append(f"execute as @a[{zone(boite)},gamemode=!spectator] unless score @s tuto_perche matches {k} "
                            f"run function atelier:tuto_perche_{k}")
        rattrape.append(f"execute if score @s tuto_perche matches {k} run tp @s {point(p)}")
    rattrape.append("execute at @s run playsound minecraft:entity.enderman.teleport player @s ~ ~ ~ 0.5 1.4")
    f["tuto_rattrape"] = _fichier("Tombe dans le vide : retour au dernier perchoir foule, sans degats.", *rattrape)

    # -------------------------------------------------------------------------------------------- les monstres, tires au sort a chaque partie
    def tirage(nom, apparitions):
        lignes = [f"scoreboard players set #{nom} tuto 1", "execute store result score #n tuto run random value 1..3"]
        for seuil, (type_, p) in apparitions:
            lignes.append(f"execute if score #n tuto matches {seuil}.. run summon {type_} {t(p)} {{Tags:[\"tuto_mob\"],PersistenceRequired:1b}}")
        return lignes
    sent = infos["sentinelles"]
    f["tuto_monstres_fosse"] = _fichier("De l'autre cote du Fosse : une a deux sentinelles de racines, au hasard.",
                                        *tirage("fosse", [(1, ("donjon:sentinelle_racines", sent[0])), (3, ("donjon:sentinelle_racines", sent[1]))]))
    f["tuto_monstres_tirant"] = _fichier("Le Tirant : un archer d'ecorce, ou rien, au hasard.",
                                         *tirage("tirant", [(2, ("donjon:archer_ecorce", infos["archer"]))]))
    f["tuto_monstres_atelier"] = _fichier("La salle du coffre de la Station : un crabe de rouille, ou deux, au hasard.",
                                          *tirage("atelier_s1", [(1, ("donjon:crabe_rouille", infos["crabe"])),
                                                                 (3, ("donjon:crabe_rouille", (infos["crabe"][0] + 2, 1, infos["crabe"][2] - 6)))]))

    # -------------------------------------------------------------------------------------------- les trois ailes
    f["tuto_herse_racines"] = _fichier("L'anneau du Tirant est tire : la herse se leve.", "scoreboard players set #herse tuto 1",
                                       *air(infos["herse_racines"]),
                                       f"playsound minecraft:block.iron_door.open block @a {t(infos['herse_racines'][4])} 2 0.6",
                                       f"playsound minecraft:block.chain.break block @a {t(infos['anneau'])} 2 0.8")
    preau = point(infos["preau"])
    f["tuto_rappel"] = _fichier("Une cloche (ou le levier) de fin d'aile : retour au Preau.", "effect give @s minecraft:resistance 3 4 true",
                                f"tp @s {preau}", "execute at @s run playsound minecraft:block.bell.use player @s ~ ~ ~ 1 1.2")
    # Luca (21/12) : un donjon qu'on refait pour farmer, peu de scenes ; un sceau s'allume sur place (son, particules), sans prendre la camera
    for n, aile in (("racines", "des Racines"), ("station", "de la Station"), ("souffles", "des Souffles")):
        f[f"tuto_{n}_fini"] = _fichier(f"L'aile {aile} est finie : son sceau s'allume sur la stele.",
                                       f"scoreboard players set #{n} tuto 1", f"function atelier:tuto_sceau_{n}",
                                       f"particle minecraft:end_rod {sceau[n]} 0.4 0.4 0.4 0.03 25",
                                       *[f"playsound minecraft:block.note_block.chime master @a {sceau[n]} 1.5 {h}" for h in (0.75, 1.12, 1.5)])
    f["tuto_sceau_racines"] = _fichier("Le sceau vert.", f"setblock {sceau['racines']} minecraft:verdant_froglight",
                                       f"playsound minecraft:block.amethyst_block.resonate master @a {sceau['racines']} 2 0.8")
    f["tuto_sceau_station"] = _fichier("Le sceau de cuivre.", f"setblock {sceau['station']} minecraft:ochre_froglight",
                                       f"playsound minecraft:block.amethyst_block.resonate master @a {sceau['station']} 2 1.0")
    f["tuto_sceau_souffles"] = _fichier("Le sceau d'azur.", f"setblock {sceau['souffles']} minecraft:pearlescent_froglight",
                                        f"playsound minecraft:block.amethyst_block.resonate master @a {sceau['souffles']} 2 1.2")
    f["tuto_colonne_on"] = _fichier("Le souffle du Preau se leve : il monte jusqu'au Belvedere.", "scoreboard players set #colonne tuto 1",
                                    *courant(infos["colonne_preau"], True),
                                    f"setblock {t(infos['temoin_preau'])} donjon:manche_a_air[facing=north,force=2]",
                                    f"playsound minecraft:block.beacon.activate master @a {t(infos['temoin_preau'])} 3 1.4")

    # -------------------------------------------------------------------------------------------- la Cour d'Armes
    f["tuto_armes_debut"] = _fichier(
        "On entre dans la Cour d'Armes : la herse retombe derriere, le Mannequin d'armes se dresse (sa presentation).",
        "scoreboard players set #armes tuto 1", *barres(infos["herse_entree"], "x"),
        f"playsound minecraft:block.iron_door.close block @a {t(infos['herse_entree'][4])} 2 0.6",
        mannequin, "function atelier:tuto_cine_debut_mannequin")
    f["tuto_armes_victoire"] = _fichier("Le Mannequin d'armes est vaincu : son coffre de butin apparait, les herses se levent (sans scene).",
                                        "scoreboard players set #armes tuto 2", "function atelier:tuto_coffre_armes", "function atelier:tuto_herses_armes",
                                        f"particle minecraft:end_rod {t(infos['coffre_armes'])} 0.5 0.5 0.5 0.05 30",
                                        f"playsound minecraft:block.beacon.activate master @a {t(infos['coffre_armes'])} 2 1.2")
    f["tuto_coffre_armes"] = _fichier("Les trois coffres du Mannequin (roue de butin).", *coffres("coffre_souffles", "coffre_armes", "south"))
    f["tuto_herses_armes"] = _fichier("Les deux herses de la Cour d'Armes se levent.", *air(infos["herse_entree"]), *air(infos["herse_sortie"]),
                                      f"playsound minecraft:block.iron_door.open block @a {t(infos['herse_sortie'][4])} 2 0.7")

    # -------------------------------------------------------------------------------------------- le Belvedere
    f["tuto_boss_debut"] = _fichier("On arrive au Belvedere : le Gardien des Sceaux s'eveille au sommet de son pilier (sa presentation).",
                                    "scoreboard players set #boss tuto 1", precepteur, "function atelier:tuto_cine_debut_precepteur")
    f["tuto_boss_reveil"] = _fichier("Le Precepteur se leve.", "data merge entity @e[type=donjon:precepteur,tag=tuto_precepteur,limit=1] {Endormi:0b}")
    f["tuto_vents_on"] = _fichier("Troisieme lecon : les quatre bouches du Belvedere soufflent.", "scoreboard players set #vents tuto 1",
                                  *[c for v in infos["vents"] for c in courant(v, True)],
                                  f"playsound minecraft:entity.breeze.wind_burst master @a {t((0, 34, 0))} 3 0.7")
    f["tuto_boss_vaincu"] = _fichier("Le Precepteur est vaincu (appelee par le mod a sa mort) : les souffles tombent, les coffres apparaissent (sans scene).",
                                     "execute unless score #boss tuto matches 1 run return 0", "scoreboard players set #boss tuto 2",
                                     *[c for v in infos["vents"] for c in courant(v, False)], "function atelier:tuto_coffres_fin",
                                     *[f"particle minecraft:end_rod {t(p)} 0.5 0.5 0.5 0.05 30" for p in infos["coffres_fin"].values()],
                                     f"playsound minecraft:block.beacon.activate master @a {t((0, 34, 0))} 3 1.2",
                                     f"playsound minecraft:ui.toast.challenge_complete master @a {t((0, 34, 0))} 3 1")
    cf = infos["coffres_fin"]
    f["tuto_coffres_fin"] = _fichier("Les trois coffres du Belvedere, un par sceau (roue de butin), et la cloche du retour.",
                                     *coffre("coffre_racines", cf["coffre_racines"], "south"), *coffre("coffre_station", cf["coffre_station"], "south"),
                                     *coffre("coffre_souffles", cf["coffre_souffles"], "south"),
                                     f"setblock {t(cloche_f)} donjon:bouton_carillon[face=floor,facing=south,powered=false,rappel=true]")
    f["tuto_fin"] = _fichier("La cloche du Belvedere : retour au Parvis, et le donjon se remet a zero (nouveau tirage du butin).", "effect give @s minecraft:resistance 3 4 true",
                             f"tp @s {point(infos['arrivee'])}", "execute at @s run playsound minecraft:block.bell.use player @s ~ ~ ~ 1 1.0",
                             "function atelier:tuto_reset")

    # -------------------------------------------------------------------------------------------- le tick
    def bloc(p, etat):
        return f"block {t(p)} {etat}"
    zone_armes = zone(infos["zone_armes"])
    zone_belv = zone(infos["zone_belvedere"])
    salle = {nom: k for k, (nom, _) in enumerate(infos["salles"])}
    tick = [
        "execute unless score #pret tuto matches 1 run tag @a remove tuto_ici",
        "execute unless score #pret tuto matches 1 run gamemode spectator @a[gamemode=!spectator]",
        "execute unless score #pret tuto matches 1 run return 0",
        "execute as @a[tag=!tuto_ici] run function atelier:tuto_arrivee",
        "execute if score #t cine matches 1.. run function atelier:tuto_cine_cadre",
        "execute if score #parvis tuto matches 1 if score #t cine matches 0 run function atelier:tuto_cine_debut_parvis",
        "execute if score #parvis tuto matches 1.. run scoreboard players remove #parvis tuto 1",
        # aile des Racines
        f"execute if score #herse tuto matches 0 if {bloc(infos['anneau'], 'donjon:anneau_traction[tire=true]')} run function atelier:tuto_herse_racines",
        f"execute if {bloc(cloche_r, 'donjon:cloche_racine[powered=true]')} positioned {t(cloche_r)} as @a[distance=..6,gamemode=!spectator] "
        "run function atelier:tuto_rappel",
        f"execute if score #racines tuto matches 0 if score #t cine matches 0 if {bloc(cloche_r, 'donjon:cloche_racine[powered=true]')} "
        "run function atelier:tuto_racines_fini",
        # aile de la Station (le levier se rabat tout seul apres le retour)
        f"execute if {bloc(levier_s, 'donjon:levier_station[powered=true]')} positioned {t(levier_s)} as @a[distance=..6,gamemode=!spectator] "
        "run function atelier:tuto_rappel",
        f"execute if score #station tuto matches 0 if score #t cine matches 0 "
        f"if {bloc(levier_s, 'donjon:levier_station[powered=true]')} run function atelier:tuto_station_fini",
        f"execute if {bloc(levier_s, 'donjon:levier_station[powered=true]')} if score #t cine matches 0 "
        f"run setblock {t(levier_s)} donjon:levier_station[face=wall,facing=west,powered=false]",
        # la Cour d'Armes
        f"execute if score #armes tuto matches 0 if score #t cine matches 0 "
        f"if entity @a[{zone_armes},gamemode=!spectator] run function atelier:tuto_armes_debut",
        f"execute if score #armes tuto matches 1 if score #t cine matches 0 if entity @a[{zone_armes},gamemode=!spectator] "
        "unless entity @e[type=donjon:mannequin_armes,tag=tuto_mannequin] run function atelier:tuto_armes_victoire",
        # aile des Souffles
        f"execute if {bloc(cloche_s, 'donjon:bouton_carillon[powered=true]')} positioned {t(cloche_s)} as @a[distance=..6,gamemode=!spectator] "
        "run function atelier:tuto_rappel",
        f"execute if score #souffles tuto matches 0 if score #armes tuto matches 2 if score #t cine matches 0 "
        f"if {bloc(cloche_s, 'donjon:bouton_carillon[powered=true]')} run function atelier:tuto_souffles_fini",
        # les trois sceaux allumes : le souffle du Preau se leve (scene)
        "execute if score #colonne tuto matches 0 if score #racines tuto matches 1 if score #station tuto matches 1 "
        "if score #souffles tuto matches 1 if score #t cine matches 0 run function atelier:tuto_cine_debut_souffle",
        # le Belvedere
        f"execute if score #boss tuto matches 0 if score #colonne tuto matches 1 if score #t cine matches 0 "
        f"if entity @a[{zone_belv},gamemode=!spectator] run function atelier:tuto_boss_debut",
        "execute if score #boss tuto matches 1 if score #vents tuto matches 0 "
        "if entity @e[type=donjon:precepteur,tag=tuto_precepteur,nbt={Phase:3}] run function atelier:tuto_vents_on",
        f"execute if score #boss tuto matches 2 if {bloc(cloche_f, 'donjon:bouton_carillon[powered=true]')} positioned {t(cloche_f)} "
        "as @a[distance=..6,gamemode=!spectator] run function atelier:tuto_fin",
        # les monstres, a la premiere entree
        f"execute if score #fosse tuto matches 0 if entity @a[{zone(infos['salles'][salle['Le Fossé']][1])},gamemode=!spectator] "
        "run function atelier:tuto_monstres_fosse",
        f"execute if score #tirant tuto matches 0 if entity @a[{zone(infos['salles'][salle['Le Tirant']][1])},gamemode=!spectator] "
        "run function atelier:tuto_monstres_tirant",
        f"execute if score #atelier_s1 tuto matches 0 if entity @a[{zone(infos['salles'][salle['L' + chr(39) + 'Aile de la Station']][1])},gamemode=!spectator] "
        "run function atelier:tuto_monstres_atelier",
        *tick_perches,
        # tombe dans le vide (sous le donjon) : retour au dernier perchoir
        f"execute as @a[gamemode=!spectator,gamemode=!creative] at @s if entity @s[y=-64,dy={oy - 20 + 64}] run function atelier:tuto_rattrape",
    ]
    f["tuto_tick"] = _fichier("Chaque tick : rien avant la fin de la pose ; puis les arrivees, les ailes, les gardiens, les chutes.", *tick)

    # -------------------------------------------------------------------------------------------- les cinematiques
    note = station_cine.son

    def scene(cles, duree, centre, rayon, evenements):
        return {"cles": cles, "duree": duree, "centre": t(centre), "rayon": rayon, "evenements": evenements}

    def carte(nom, surnom, tick_):
        return {tick_: ["title @a[tag=cine] times 5 50 15", f'title @a[tag=cine] subtitle {{"text":"{surnom}","color":"gray","italic":true}}',
                        f'title @a[tag=cine] title {{"text":"{nom}","color":"red","bold":true}}',
                        "execute as @a[tag=cine] at @s run playsound minecraft:block.bell.resonate master @s ~ ~ ~ 1 0.6"]}

    mq = infos["apparition_mannequin"]
    tete_mq = (mq[0], mq[1] + 1.9, mq[2])
    p1 = postes[0]
    tete_pr = (p1[0], p1[1] + 3.0, p1[2])
    carillon = [note("chime", 0.75), note("chime", 0.94), note("chime", 1.12), note("chime", 1.5)]
    scenes = {
        # en arrivant : du ciel derriere le Parvis, la camera file vers le Preau
        "parvis": scene(_avant((0.5, 3.0, 0.5), (0.5, 16.0, 46.0), 0.5, 130), 130, (0, 1, 26), 30,
                        {10: [note("flute", 0.6)], 35: ["title @a[tag=cine] times 10 60 20",
                                                         f'title @a[tag=cine] subtitle {{"text":"{TITRE[1]}","color":"gold","italic":true}}',
                                                         f'title @a[tag=cine] title {{"text":"{TITRE[0]}","color":"white","bold":true}}'],
                         60: [note("flute", 0.8)], 90: [note("flute", 0.9)]}),
        # les trois sceaux brillent : le souffle du Preau se leve, la camera monte avec lui jusqu'au Belvedere ; sans texte
        "souffle": scene(([(1, (5.0, 4.0, 4.0)), (40, (4.0, 3.0, -2.0)), (120, (4.0, 24.0, -4.0))],
                          [(1, (0.5, 3.5, -0.5)), (35, (0.5, 3.5, -0.5)), (70, (0.5, 10.0, -7.5)), (120, (0.5, 30.0, -7.5))]),
                         120, (0, 1, 0), 24,
                         {10: [carillon[0]], 14: [carillon[1]], 18: [carillon[2]], 22: [carillon[3]], 40: ["function atelier:tuto_colonne_on"]}),
        # le Mannequin d'armes, en gros plan, puis sa carte
        "mannequin": scene(_avant(tete_mq, (tete_mq[0] + 4.0, tete_mq[1] + 0.6, tete_mq[2] + 7.5), 0.45, 110), 110, infos["centre_armes"], 30,
                           {5: ["execute as @a[tag=cine] at @s run playsound minecraft:item.armor.equip_leather master @s ~ ~ ~ 1 0.6"],
                            25: ["execute as @a[tag=cine] at @s run playsound minecraft:entity.player.attack.sweep master @s ~ ~ ~ 1 0.7"],
                            **carte(*MANNEQUIN, 45)}),
        # le Gardien des Sceaux s'eveille au sommet de son pilier : gros plan, puis sa carte
        "precepteur": scene(_avant(tete_pr, (tete_pr[0] - 6.0, tete_pr[1] - 1.0, tete_pr[2] - 8.0), 0.5, 120), 120, (0, 33, 0), 34,
                            {15: ["function atelier:tuto_boss_reveil"], 60: carte(*PRECEPTEUR, 60)[60]}),
    }
    cine = station_cine.fonctions(scenes, origine, suspendu_cine.AFFICHAGE)       # une camera qu'aucun spectateur ne voit
    for nom, texte in cine.items():
        f[nom.replace("station_", "tuto_")] = texte.replace("atelier:station_", "atelier:tuto_")
    f["tuto_cine_joueur"] += "title @s clear\n"
    return f
