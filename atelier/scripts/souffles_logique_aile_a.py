# [claude-build]
"""
souffles_logique_aile_a.py - les fonctions de datapack de l'aile A de la Tour des Souffles (version 5) : le ruban d'air du couloir de la salle
des Deux Souffles (il se leve quand une paravoile existe et que le Seraphin est tombe), la porte de cuivre qui s'ouvre pour de bon quand on se tient sur la rive d'en
face, la Salle des Travers (un fantome, deux courants de travers dont le second se retourne au levier-girouette), le Perchoir (la penne
d'azur sur son piedestal) et la lampe d'azur du perron de l'etage 4, que la penne allume pendant une cinematique. Aucun texte qui donne une
solution, rien dans le chat.
construire(infos, txt, pos) rend {"f", "tick", "reset", "scenes", "charger"} comme souffles_logique_e1, _e2 et _e3.

Ecart avec le dossier de conception : les lampes sont de simples blocs de Minecraft (un verre teinte devant un fond), pas le bloc `lampe_penne`
du mod : l'aile A ne change pas le jar du mod. Le bloc du mod pourra les remplacer plus tard (dans un jar suivant, avec l'accord de Duncan).
"""
import souffles_monstres as mon

COMPTEURS = ("droite", "cuivre", "salle12", "perch12", "travb", "perch13", "pennea")
FANTOME = '{PersistenceRequired:1b,Tags:["souffles_mob","souffles_fantome"]}'
# la penne : un objet flottant (il n'est jamais dans l'inventaire), qui regarde toujours le joueur de face ; le datapack le pose quand on arrive
PENNE = ('{item:{id:"minecraft:feather",count:1},item_display:"fixed",billboard:"vertical",Tags:["souffles_penne"],'
         'brightness:{sky:15,block:15},transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[1.4f,1.4f,1.4f]}}')
VERRE_ETEINT, FOND_ETEINT = "minecraft:gray_stained_glass", "minecraft:black_concrete"
FOND_ALLUME = "minecraft:sea_lantern"


def _fichier(titre, *lignes):
    return "\n".join([f"# [claude-build] {titre}", *lignes]) + "\n"


def construire(infos, txt, pos):
    a = infos["aile_a"]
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

    levier = lambda p, v: f"block {txt(p)} donjon:levier_girouette[powered={v}]"                                  # noqa: E731
    cloche = lambda p: f"block {txt(p)} donjon:bouton_carillon[powered=true]"                                      # noqa: E731
    sur_etape = lambda minimum, maximum: f"execute if score #etape souffles matches {minimum}..{maximum} run "  # noqa: E731
    entre = lambda boite: f"entity @a[{zone(boite)},gamemode=!spectator]"                                          # noqa: E731
    # -------------------------------------------------------------------------------------------- le ruban d'air du couloir de la salle des Deux Souffles
    d = a["couloir"]["courant"]
    manche = lambda force: f"setblock {txt(d['temoin'])} donjon:manche_a_air[facing={d['temoin_face']},force={force}]"        # noqa: E731
    f["souffles_droite_on"] = _fichier(
        "Le Seraphin est tombe : le ruban d'air se leve au milieu du vide du second couloir de la salle des Deux Souffles.",
        remplir(d["boite"], "donjon:courant_air[facing=up,force=2]", "minecraft:air"), manche(2), "scoreboard players set #droite souffles 1",
        f"playsound minecraft:block.beacon.activate master @a {txt(d['temoin'])} 3 1.2")
    f["souffles_droite_off"] = _fichier(
        "Le ruban d'air du second couloir retombe, sa manche redevient molle.",
        remplir(d["boite"], "minecraft:air", "donjon:courant_air"), manche(0), "scoreboard players set #droite souffles 0")
    f["souffles_droite_atteint"] = _fichier(
        "La premiere fois qu'on entre dans le second couloir une fois le ruban leve : ce qui a change.", "scoreboard players set #droite souffles 2",
        "function atelier:souffles_expl_droite")
    # la paravoile ne s'obtient qu'apres le Seraphin (5/12) ; la seconde condition reste en garde-fou : l'aile A ne s'ouvre jamais avant lui
    tick.append("execute if score #droite souffles matches 0 if score #parav souffles matches 1.. if score #boss souffles matches 2 "
                "run function atelier:souffles_droite_on")
    tick.append(f"execute if score #droite souffles matches 1 if {entre(a['couloir']['zone'])} run function atelier:souffles_droite_atteint")
    reset.append("function atelier:souffles_droite_off")
    # -------------------------------------------------------------------------------------------- la porte de cuivre
    bas, haut = a["porte"]["cases"]
    etat = lambda moitie, ouverte: f"minecraft:iron_door[facing=west,half={moitie},hinge=left,open={ouverte},powered=false]"   # noqa: E731

    def poser_la_porte(ouverte):
        """Voir souffles_logique_e2 : une porte se pose par ses deux moities, retirees d'abord (le haut en premier)."""
        return [f"setblock {txt(haut)} minecraft:air", f"setblock {txt(bas)} minecraft:air", f"setblock {txt(bas)} {etat('lower', ouverte)}",
                f"setblock {txt(haut)} {etat('upper', ouverte)}"]

    f["souffles_porte_cuivre"] = _fichier(
        "Quelqu'un se tient sur la rive d'en face : la porte de cuivre s'ouvre, pour de bon.", "scoreboard players set #cuivre souffles 1",
        *poser_la_porte("true"), "function atelier:souffles_expl_porte_cuivre", f"playsound minecraft:block.iron_door.open block @a {xyz(bas)} 3 0.6",
        f"particle minecraft:cloud {xyz(bas, 1.0)} 0.5 0.8 0.5 0.02 24", sur_etape(0, 16) + "scoreboard players set #etape souffles 17")
    tick.append(f"execute if score #cuivre souffles matches 0 if {entre(a['porte']['rive'])} run function atelier:souffles_porte_cuivre")
    reset += poser_la_porte("false")
    # -------------------------------------------------------------------------------------------- la Salle des Travers
    s12 = a["salle12"]
    f["souffles_salle12_atteinte"] = _fichier(
        "La premiere fois qu'on met le pied dans la Salle des Travers : un fantome y vole (un seul, jamais deux).", "scoreboard players set #salle12 souffles 1",
        "scoreboard players set #aile souffles 1", "function atelier:souffles_expl_travers", *[f"summon minecraft:phantom {' '.join(str(v) for v in pos(s12['fantome']))} {FANTOME}" for _ in range(mon.RENFORT)])
    tick.append(f"execute if score #salle12 souffles matches 0 if {entre(s12['zone'])} run function atelier:souffles_salle12_atteinte")
    c1, c2 = a["courants"]
    f["souffles_trava_on"] = _fichier(
        "Le premier courant de travers souffle en permanence : il contourne le mur de roche.",
        remplir(c1["boite"], f"donjon:courant_air[facing={c1['sens']},force=2]", "minecraft:air"),
        f"setblock {txt(c1['temoin'])} donjon:manche_a_air[facing={c1['temoin_face']},force=2]")
    for suffixe, sens, vers in (("sens", c2["sens"], 0), ("autre", c2["autre"], 1)):
        f[f"souffles_travb_{suffixe}"] = _fichier(
            f"Le second courant de travers souffle {'comme au depart' if not vers else 'dans l autre sens'} : l ancien disparait, le nouveau se leve, la manche tourne.",
            f"scoreboard players set #travb souffles {vers}", remplir(c2["boite"], "minecraft:air", "donjon:courant_air"),
            remplir(c2["boite"], f"donjon:courant_air[facing={sens},force=2]", "minecraft:air"),
            f"setblock {txt(c2['temoin'])} donjon:manche_a_air[facing={sens},force=2]",
            f"playsound minecraft:block.beacon.activate master @a {xyz(c2['temoin'])} 3 {1.4 if vers else 1.0}")
    tick += [f"execute if score #travb souffles matches 0 if {levier(a['levier'], 'true')} run function atelier:souffles_travb_autre",
             f"execute if score #travb souffles matches 1 if {levier(a['levier'], 'false')} run function atelier:souffles_travb_sens"]
    reset += [f"setblock {txt(a['levier'])} donjon:levier_girouette[face=floor,facing=north,powered=false]", "function atelier:souffles_trava_on",
              "function atelier:souffles_travb_sens"]
    p12 = infos["plateformes"]["perchoir_12"]["perche"]
    f["souffles_perchoir12_atteint"] = _fichier(
        "La premiere fois qu'on se pose sur le perchoir de la Salle des Travers : le point de reapparition.", "scoreboard players set #perch12 souffles 1",
        "scoreboard players set #aile souffles 1", f"spawnpoint @a {apparition(p12)}")
    tick.append(f"execute if score #perch12 souffles matches 0 if {entre(a['perchoir12']['zone'])} run function atelier:souffles_perchoir12_atteint")
    # -------------------------------------------------------------------------------------------- le Perchoir et la penne d'azur
    p13 = a["perchoir13"]
    piedestal = p13["piedestal"]
    f["souffles_perchoir13_atteint"] = _fichier(
        "La premiere fois qu'on se pose au Perchoir : l'objectif, le point de reapparition, la penne apparait sur son piedestal.",
        "scoreboard players set #perch13 souffles 1", "scoreboard players set #aile souffles 1", sur_etape(0, 17) + "scoreboard players set #etape souffles 18",
        f"spawnpoint @a {apparition(infos['plateformes']['perchoir_13']['perche'])}", "function atelier:souffles_expl_perchoir",
        "kill @e[type=minecraft:item_display,tag=souffles_penne]",
        f"summon minecraft:item_display {' '.join(str(v) for v in pos((piedestal[0] + 0.5, piedestal[1] + 1.6, piedestal[2] + 0.5)))} {PENNE}")
    tick.append(f"execute if score #perch13 souffles matches 0 if {entre(p13['zone'])} run function atelier:souffles_perchoir13_atteint")
    lampe = a["lampes"]["azur"]
    f["souffles_lampe_azur_allume"] = _fichier(
        "La lampe d'azur du perron de l'etage 4 s'allume : un verre bleu clair devant un fond lumineux. Les deux autres restent eteintes.",
        f"setblock {txt(lampe['verre'])} minecraft:{lampe['teinte']}", f"setblock {txt(lampe['fond'])} {FOND_ALLUME}",
        f"playsound minecraft:block.beacon.activate master @a {xyz(lampe['fond'])} 6 1.4",
        f"particle minecraft:end_rod {xyz(lampe['verre'], 0.5)} 0.3 0.3 0.3 0.04 30")
    f["souffles_penne_a"] = _fichier(
        "Quelqu'un prend la penne d'azur : elle disparait du piedestal, la lampe d'azur s'allume (cinematique, ou tout de suite si une autre scene est en cours).",
        "scoreboard players set #pennea souffles 1", "kill @e[type=minecraft:item_display,tag=souffles_penne]",
        f"playsound minecraft:entity.allay.item_thrown master @a {xyz(piedestal, 1.0)} 3 1.6",
        f"particle minecraft:end_rod {xyz(piedestal, 1.6)} 0.2 0.3 0.2 0.05 24", "function atelier:souffles_expl_penne_azur",
        sur_etape(0, 18) + "scoreboard players set #etape souffles 19", "function atelier:souffles_lampes_etape",
        "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_penne_a",
        "execute unless score #libre cine matches 0 run function atelier:souffles_lampe_azur_allume")
    tick.append(f"execute if score #pennea souffles matches 0 if score #perch13 souffles matches 1 if score #t cine matches 0 positioned {xyz(piedestal)} "
                "if entity @a[distance=..2.5,gamemode=!spectator] run function atelier:souffles_penne_a")
    reset += ["kill @e[type=minecraft:item_display,tag=souffles_penne]", f"setblock {txt(lampe['verre'])} {VERRE_ETEINT}",
              f"setblock {txt(lampe['fond'])} {FOND_ETEINT}"]
    # -------------------------------------------------------------------------------------------- les cloches de rappel
    for p in a["rappels"]:
        tick.append(f"execute if {cloche(p)} positioned {txt(p)} as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_haut")

    def scenes(scene, note):
        return {
            # de l'interieur du Puits, la camera s'approche de la lampe d'azur : elle s'allume en chemin
            "penne_a": scene((lampe["verre"][0] + 0.5, lampe["verre"][1] + 0.5, lampe["verre"][2] + 0.5), (4.5, 92.5, -9.5), 0.33, 110, piedestal, 14,
                             {25: [note("chime", 0.8)], 55: ["function atelier:souffles_lampe_azur_allume"], 60: [note("chime", 1.2)],
                              75: [note("flute", 1.5)], 95: [note("bell", 1.0, 2)]}),
        }

    return {"f": f, "tick": tick, "reset": reset, "scenes": scenes, "charger": []}
