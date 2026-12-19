# [claude-build]
"""station_logique.py - les fonctions de datapack de la suite du Donjon de la Station (station_secteurs.py) : ecluses, Drain, secteurs A, B, C, pompes et niveaux de la Cuve,
Cheminee, Poste et levier general, Reservoir, boss et Exutoire, et leur remise a zero.
fonctions(infos, infos1, blocs, txt) -> ({nom: texte}, lignes du tick, lignes de la remise a zero, scenes de cinematique)."""
import math

import station_acte1 as a1
import station_cine
import station_create
import station_vannes
import suspendu_cine as sc

DUREE_BAISSE = 170
DUREE_VANNE_D = 180
DUREE_BONDE = 170                       # le levier general : la bonde s'ouvre au fond de la Cuve, le tourbillon se forme                     # la troisieme pompe : la camera plonge du haut de la Cuve jusqu'a la vanne D (9 s)
NAGE = "predicate=atelier:nage"
NIVEAUX = (a1.NIVEAUX["haut"], a1.NIVEAUX["median"], a1.NIVEAUX["bas"])


def etat(b):
    nom, props = b
    return nom + ("[" + ",".join(f"{k}={v}" for k, v in props) + "]" if props else "")


def _decalage(txt):
    return [int(v) for v in txt((0, 0, 0)).split()]


def monde_dx(txt):
    return _decalage(txt)[0]


def monde_dy(txt):
    return _decalage(txt)[1]


def monde_dz(txt):
    return _decalage(txt)[2]


# Les anciens verrous (la sortie d'une salle attendait la mort de ses monstres), retires le 12/12 ; gardes pour ouvrir ceux qui attendaient dans un monde deja joue
VERROUS = {"pA": "station_pompe_a", "col": "station_b_ouvrir_3", "pB": "station_pompe_b", "t1": "station_c_trappe_1", "pC": "station_pompe_c"}
FORT = (',active_effects:[{id:"minecraft:speed",amplifier:1,duration:-1,show_particles:0b},'
        '{id:"minecraft:strength",amplifier:0,duration:-1,show_particles:0b}]')
# Les vagues du Poste (Luca, 11/12, « comme dans Call of Duty ») : toute la salle aux trous du haut de la Cheminee (Luca : « 16 monstres dans un si petit
# endroit c'est pas bien ») - les trois fosses, leurs passerelles et les ponts des deux bouts - plus le couloir et la niche devant la porte du Poste.
# La porte reste fermee ; tomber dans une fosse, c'est quitter le combat (tout repart a zero). Les monstres naissent sur toutes les passerelles.
ARENE_POSTE = ((145, 179, 78, 92, 36, 56), (146, 148, 85, 90, 57, 66), (144, 145, 85, 90, 64, 66))
GRILLE_POSTE = (151, 85, 36, 151, 92, 56)                                    # l'ancienne grille (avant l'arene agrandie) : on la retire encore d'un monde ou elle serait restee
# Luca (11/12) a couvert la 1re et la 3e fosse (caillebotis, tuf et cuivre ; reste le trou du milieu) : les monstres naissent tout autour, sur ce nouveau sol
POINTS_VAGUE = ((147, 85, 38), (153, 85, 42), (158, 85, 38), (167, 85, 38), (172, 85, 42), (177, 85, 38),
                (177, 85, 54), (172, 85, 50), (167, 85, 54), (158, 85, 54), (153, 85, 50), (147, 85, 54))
TYPES_VAGUE = ("minecraft:drowned", "donjon:baigneur_noye", "donjon:crabe_rouille")
RENFORTS = ((-10, 0), (10, -10), (-8, 8), (12, -4), (-8, -12), (4, 6))      # autour du Leviathan (cases d'eau), appeles en 2e phase : anguilles et noyes en alternance
TRIDENT = ',HandItems:[{id:"minecraft:trident",count:1},{}],HandDropChances:[0.0f,0.0f]'


def fonctions(infos, infos1, blocs, txt):
    f, tick, reset = {}, [], []
    scenes = {}

    def boite(b):
        """(x0, x1, y0, y1, z0, z1) -> (coin, selecteur dx/dy/dz)."""
        x0, x1, y0, y1, z0, z1 = b
        return txt((x0, y0, z0)), f"dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"

    def dans(b, extra=""):
        coin, sel = boite(b)
        return coin, f"@a[{sel},gamemode=!spectator{extra}]"

    def poser_cases(cases, bloc):
        if bloc.startswith("minecraft:iron_bars"):                                         # les anciennes grilles : ce sont maintenant les vannes du mod, dans le bon plan
            eau = "waterlogged=true" in bloc
            return [f"setblock {txt(p)} {station_vannes.commande_vanne(p, cases, eau)}" for p in cases]
        return [f"setblock {txt(p)} {bloc}" for p in cases]

    def remettre(cases):
        return [f"setblock {txt(p)} {etat(blocs.get(p, ('minecraft:stone', ())))}" for p in cases]

    def coffres_de_boss(cases, centre):
        """Les coffres (vides) qui apparaissent a la mort d'un boss, tournes vers le centre de sa salle ; la remise a zero rend leurs cases a l'eau."""
        apparition = []
        for p in cases:
            dx, dz = centre[0] - p[0], centre[1] - p[2]
            face = ("east" if dx > 0 else "west") if abs(dx) > abs(dz) else ("south" if dz > 0 else "north")
            apparition += [f"setblock {txt(p)} donjon:coffre_station[facing={face},waterlogged=true]{{NeoForgeData:{{butin:\"station\"}}}}",
                           f"execute positioned {txt(p)} run particle minecraft:end_rod ~0.5 ~0.8 ~0.5 0.3 0.6 0.3 0.05 30 force"]
            reset.append(f"setblock {txt(p)} minecraft:water")
        return apparition + [f"execute positioned {txt(cases[len(cases) // 2])} run playsound minecraft:block.beacon.activate master @a[distance=..60] ~ ~ ~ 2 1.3"]

    def pompe_bb(pompe, marche):
        """La pompe Blockbench de la salle : ses voyants s'allument (en_marche) quand la pompe repart."""
        if "pompe_bb" not in pompe:
            return []
        p, face, eau = pompe["pompe_bb"]
        return [f"setblock {txt(p)} donjon:pompe_station[facing={face},en_marche={'true' if marche else 'false'},waterlogged={'true' if eau else 'false'}]"]

    def milieu_de(cases):
        return tuple((min(p[i] for p in cases) + max(p[i] for p in cases)) / 2 + 0.5 for i in range(3))

    def scene_vers(nom, cible, depart, duree, jusque, evenements, centre, rayon):
        """Une courte scene : la camera part de `depart` et s'avance en douceur vers `cible` (la fraction `jusque` du chemin), sans jamais tourner."""
        fin = tuple(depart[i] + (cible[i] - depart[i]) * jusque for i in range(3))
        scenes[nom] = {"cles": ([(1, depart), (duree, fin)], [(1, cible), (duree, cible)]), "duree": duree, "centre": txt(centre), "rayon": rayon, "evenements": evenements}

    carillon = {40: [station_cine.son("chime", 1.0)], 46: [station_cine.son("chime", 1.26)], 52: [station_cine.son("chime", 1.5)]}

    def pousser(b, v, nom):
        """Un courant : pousse de v (blocs par tick) tout joueur qui flotte (de l'eau sous les pieds), si la case d'arrivee est de l'eau ; qui marche au fond (ou tient une echelle) n'est pas pousse."""
        coin, sel = boite(b)
        dx, dy, dz = v
        tick.append(f"execute positioned {coin} as @a[{sel},gamemode=!spectator] at @s if block ~ ~-0.6 ~ minecraft:water if block ~{dx} ~{dy} ~{dz} minecraft:water run tp @s ~{dx} ~{dy} ~{dz}")

    boites, drapeaux = {}, {}

    def monstres(nom, liste, condition_boite, drapeau):
        """Une seule fois, quand un joueur entre dans la boite : [(type, position, nbt en plus)]. Refonte (Luca, 11/12 : « on peut juste les ignorer ») :
        chaque monstre porte le tag de sa salle (station_m_<nom>) et, si la sortie de la salle l'attend, celui du verrou (station_v_<verrou>) ;
        les noyes sont plus rapides et plus forts. Pas de deuxieme vague : Luca (11/12) « ils ne devraient pas reapparaitre »."""
        coin, sel = boite(condition_boite)
        boites[nom], drapeaux[nom] = condition_boite, drapeau
        tags = ["station_emb", f"station_m_{nom}"]                     # plus de tag de verrou (Luca, 12/12 : seules les vagues du Poste obligent a tuer)

        def invoquer(numero):
            out = []
            for (typ, p, plus) in liste:
                ident = typ if ":" in typ else "minecraft:" + typ                  # les monstres du mod donjon gardent leur espace de noms
                if ident == "minecraft:drowned":
                    plus = FORT + plus
                etiquettes = "" if "Tags:" in plus else "Tags:[" + ",".join(f'\"{t}\"' for t in tags) + "],"
                out.append(f"summon {ident} {txt(p)} {{{etiquettes}PersistenceRequired:1b{plus}}}")
                out.append(f"execute positioned {txt(p)} run particle minecraft:bubble_pop ~ ~0.5 ~ 0.5 0.5 0.5 0.05 20")
            return out

        f[f"station_{nom}_monstres"] = "\n".join([f"# [claude-build] Un joueur entre : les monstres de « {nom} » apparaissent (une seule fois).",
                                                  f"scoreboard players set {drapeau} station 1", *invoquer(1)]) + "\n"
        tick.append(f"execute if score {drapeau} station matches 0 positioned {coin} if entity @a[{sel},gamemode=!spectator] run function atelier:station_{nom}_monstres")
        reset.append(f"scoreboard players set {drapeau} station 0")

    # ================================================================= le Drain

    # ================================================================= les bouches A, B, C : scellees tant que la Cuve est seche, grandes ouvertes ensuite (plus de sas a double vanne)
    ouvrir, fermer = ["# [claude-build] La Cuve est pleine : les bouches des secteurs A, B, C s'ouvrent pour de bon (leurs barreaux et ceux du fond du couloir disparaissent)."], \
        ["# [claude-build] Rescelle les bouches A, B, C (remise a zero) : barreaux en place, couloirs pleins."]
    for s_, e in infos["ecluses"].items():
        sas = e["sas"]
        ouvrir += poser_cases(e["externe"] + e["interne"], "minecraft:water")
        fermer += [*poser_cases(e["externe"], "minecraft:iron_bars[waterlogged=false]"), *poser_cases(e["interne"], "minecraft:iron_bars[waterlogged=true]"),
                   f"fill {txt(min(sas))} {txt(max(sas))} minecraft:water"]
    f["station_bouches_ouvrir"] = "\n".join(ouvrir) + "\n"
    f["station_ecluses_fermer"] = "\n".join(fermer) + "\n"
    reset.append("function atelier:station_ecluses_fermer")

    # ================================================================= les pompes : une balise (colonne de particules) tant qu'elles ne sont pas faites ; leur moteur Create au retour
    P = infos["pompes"]
    for k, drapeau in (("A", "#pA"), ("B", "#pB"), ("C", "#pC")):
        v = txt(P[k]["volant"])
        tick.append(f"execute if score #niv station matches 1.. if score {drapeau} station matches 0 positioned {v} run particle minecraft:end_rod ~0.5 ~1.5 ~0.5 0.15 2 0.15 0.01 3 force @a[distance=..96]")
        reset.extend(remettre([P[k]["moteur"]]))
        reset.extend(pompe_bb(P[k], False))
    reset += [f"setblock {txt(p)} donjon:pompe_station[facing={face},en_marche=false,waterlogged=true]" for p, face in infos["blockbench"]["pompes_reservoir"]]
    # ================================================================= secteur A
    A = infos["a"]
    monstres("a3", [("guardian", p, "") for p in A["gardiens_a3"]] + [("drowned", p, TRIDENT) for p in A["noyes_a3"]] + [("donjon:anguille", p, "") for p in A["anguilles_a3"]], (A["a3"][0], A["a3"][1], A["a3"][4], A["a3"][5], A["a3"][2], A["a3"][3]), "#a3")
    monstres("a4", [("guardian", p, "") for p in A["gardiens_a4"]] + [("donjon:anguille", (p[0] + 4, p[1], p[2]), "") for p in A["gardiens_a4"]],
             (A["a4"][0], A["a4"][1], A["a4"][4], A["a4"][5], A["a4"][2], A["a4"][3]), "#a4")
    import station_salle_lits
    f["station_a3_sortir_lits"] = "\n".join(["# [claude-build] Un monde deja joue : une anguille nee dans une cuve (avant le 11/12) retourne dans l'allee voisine."] + [
        f"execute as @e[tag=station_m_a3,{','.join(f'{k}={v}' for k, v in zip('xyz', txt((x0, 61, z0)).split()))},dx={x1 - x0},dy=13,dz={z1 - z0}] run tp @s {txt((x1 + 5, 66, (z0 + z1) // 2))}"
        for (x0, x1, z0, z1) in station_salle_lits.LITS]) + "\n"
    monstres("galerie_a", [("donjon:anguille", (76, 65, z), "") for z in (52, 68, 84)] + [("drowned", (76, 65, z), "") for z in (60, 76)], (75, 77, 64, 66, 43, 91), "#gA")
    tick += station_create.lignes_valve(txt(A["volant_pos"]), "station_pompe_a", "#pA")
    f["station_pompe_a"] = "\n".join([
        "# [claude-build] Le volant A est tourne : la pompe A repart.",
        "scoreboard players set #pA station 1",
        f"execute positioned {txt(A['pompe'][0])} run particle minecraft:bubble_column_up ~ ~2 ~ 1 3 1 0.2 200",
        f"execute positioned {txt(A['pompe'][0])} run playsound minecraft:block.beacon.power_select master @a[distance=..80] ~ ~ ~ 2 0.6", f"setblock {txt(P['A']['moteur'])} create:creative_motor[facing={P['A']['facing']}]", *pompe_bb(P['A'], True), *[f"setblock {txt(p)} donjon:pompe_station[facing={face},en_marche=true,waterlogged=true]" for p, face in infos["salle_lits"]["pompes"]], "function atelier:station_pompe_faite"]) + "\n"
    reset += [f"setblock {txt(p)} donjon:pompe_station[facing={face},en_marche=false,waterlogged=true]" for p, face in infos["salle_lits"]["pompes"]]
    reset += ["scoreboard players set #pA station 0"]
    for k, vp in (("A", A["volant_pos"]), ("B", infos["b"]["volant_pos"]), ("C", infos["c"]["volant_pos"])):                 # les valves des pompes se remettent a zero
        reset.append(f"setblock {txt(vp)} donjon:valve_station[couleur={station_create.COULEURS_POMPES['p' + k]},tournee=false,waterlogged={'true' if k == 'A' else 'false'}]")

    # ================================================================= secteur B
    B = infos["b"]
    # le courant du collecteur : le bloc courant du mod (voir station_secteurs), plus de teleportation par le datapack
    monstres("b2", [("drowned", p, TRIDENT if i % 2 else "") for i, p in enumerate(B["noyes"])], (B["b2"][0], B["b2"][1], B["b2"][4], B["b2"][5], B["b2"][2], B["b2"][3]), "#b2")
    monstres("b3", [("donjon:crabe_rouille", p, "") for p in B["crabes"]] + [("donjon:crabe_rouille", (p[0], p[1], p[2] - 10 if p[2] > 96 else p[2] + 10), "") for p in B["crabes"][:2]],
             (B["b3"][0], B["b3"][1], B["b3"][4], B["b3"][5], B["b3"][2], B["b3"][3]), "#b3")
    monstres("collecteur_b", [("drowned", (x, y + 1, 95), "") for (x, y) in ((166, 32), (174, 35), (182, 37))] + [("donjon:anguille", (x, y + 1, 95), "") for (x, y) in ((170, 33), (178, 36))],
             (161, 188, 31, 44, 93, 97), "#cB")
    effets = {1: ["# ouvre le jet qui garde la plaque 2", *poser_cases(B["jets"][2], "minecraft:water")],
              2: ["# ouvre le jet qui garde la plaque 3", *poser_cases(B["jets"][3], "minecraft:water")],
              3: ["# ouvre la colonne de bulles vers la halle haute", *poser_cases(B["vanne_colonne"], "minecraft:water"), *poser_cases(B["sable"], "minecraft:soul_sand"),
                  ]}
    for k, cases in enumerate(B["plaques"], start=1):                                 # le mod enfonce la plaque sous un joueur leste (« bottes lourdes ») ; le datapack lit son etat
        p = cases[0]
        tick.append(f"execute if score #pl{k} station matches 0 if block {txt(p)} donjon:plaque_station[active=true] run function atelier:station_b_plaque_{k}")
        f[f"station_b_plaque_{k}"] = "\n".join([
            f"# [claude-build] Plaque lestee {k} : un joueur leste s'est tenu dessus ; une courte cinematique montre ce qu'elle ouvre (ou ca s'ouvre tout de suite si une autre scene est en cours).",
            f"scoreboard players set #pl{k} station 1",
            f"execute positioned {txt(p)} run particle minecraft:wax_on ~0.5 ~0.5 ~0.5 0.8 0.2 0.8 0.1 30",
            f"execute positioned {txt(p)} run playsound minecraft:block.copper_bulb.turn_on master @a[distance=..40] ~ ~ ~ 2 0.7",
            "scoreboard players operation #libre cine = #t cine",
            f"execute if score #libre cine matches 0 run function atelier:station_cine_debut_plaque{k}",
            f"execute unless score #libre cine matches 0 run function atelier:station_b_ouvrir_{k}"]) + "\n"
        f[f"station_b_ouvrir_{k}"] = "\n".join([f"# [claude-build] Ce que la plaque lestee {k} ouvre.", *effets[k]]) + "\n"
        cible = milieu_de(B["vanne_colonne"] if k == 3 else B["jets"][k + 1])
        ecart = {1: (-4.0, 4.5, 12.0), 2: (3.5, 4.5, -11.5), 3: (-10.5, -8.5, -5.5)}[k]                 # d'ou la camera regarde : de l'eau libre, entre les chaudieres
        scene_vers(f"plaque{k}", cible, tuple(cible[i] + ecart[i] for i in range(3)), 80, 0.4,
                   {28: [f"function atelier:station_b_ouvrir_{k}"], **carillon}, p, 70)
        reset += [f"scoreboard players set #pl{k} station 0", f"setblock {txt(p)} donjon:plaque_station[active=false,waterlogged=true]"]
    for k, porte in B["jets"].items():
        reset += poser_cases(porte, "minecraft:iron_bars[waterlogged=true]")
        tick.append(f"execute if score #pl{k - 1} station matches 0 positioned {txt(porte[len(porte) // 2])} if entity @a[distance=..20] run particle minecraft:bubble_column_up ~ ~ ~ 1 2 0.2 0.3 6")
    reset += poser_cases(B["vanne_colonne"], "minecraft:iron_bars[waterlogged=true]") + remettre(B["sable"])
    tick += ["execute if score #b3 station matches 1.. run scoreboard players add #vap station 1", "execute if score #vap station matches 80.. run scoreboard players set #vap station 0"]
    for b in B["vapeur"]:
        coin, sel = boite(b)
        x0, x1, y0, y1, z0, z1 = b
        milieu = txt(((x0 + x1) // 2, y0, (z0 + z1) // 2))
        tick += [f"execute if score #b3 station matches 1.. if score #vap station matches 0..19 positioned {milieu} run particle minecraft:cloud ~ ~0.5 ~ {(x1 - x0) / 2 + 0.3} 1 1 0.02 12",
                 f"execute if score #vap station matches 0 positioned {milieu} run playsound minecraft:block.fire.extinguish master @a[distance=..30] ~ ~ ~ 1.5 0.6",
                 f"execute if score #vap station matches 5 positioned {coin} as @a[{sel},gamemode=!spectator] run damage @s 2 minecraft:hot_floor",
                 f"execute if score #vap station matches 15 positioned {coin} as @a[{sel},gamemode=!spectator] run damage @s 2 minecraft:hot_floor"]
    lev = txt(B["levier"])
    tick += station_create.lignes_valve(txt(B["volant_pos"]), "station_pompe_b", "#pB")
    f["station_pompe_b"] = "\n".join([
        "# [claude-build] Le volant B est tourne : la pompe B repart ; l'echelle de sortie vers les chaudieres s'ouvre.",
        "scoreboard players set #pB station 1", *poser_cases(B["vanne_sortie"], "minecraft:air"),
        *[f"setblock {txt(p)} donjon:armoire_elec[facing=west,allumee=true]" for p in B["armoires"]],
        f"execute positioned {txt(B['pompe'][0])} run particle minecraft:large_smoke ~ ~2 ~ 0.5 2 0.5 0.05 60",
        f"execute positioned {txt(B['pompe'][0])} run playsound minecraft:block.beacon.power_select master @a[distance=..80] ~ ~ ~ 2 0.6", f"setblock {txt(P['B']['moteur'])} create:creative_motor[facing={P['B']['facing']}]", *pompe_bb(P['B'], True), "function atelier:station_pompe_faite"]) + "\n"
    reset += [*poser_cases(B["vanne_sortie"], "minecraft:iron_bars[waterlogged=false]"),
              *[f"setblock {txt(p)} donjon:armoire_elec[facing=west,allumee=false]" for p in B["armoires"]],
              "scoreboard players set #pB station 0", "scoreboard players set #vap station 0"]

    # ================================================================= secteur C : les Turbines, REFAIT DE ZERO (25/11, Luca) : plus de turbine a lancer en fonçant dessus, plus de bouchon qui se brise.
    # Trois etages, deux trappes (des vannes a plat dans les trous des grilles) :
    #  etage 1 : deux valves aux deux bouts de la chambre ; les tourner a moins de 5 s d'ecart (la premiere retombe sinon), chrono affiche : il faut nager vite (la cape) ; une vague de monstres garde l'etage
    #  etage 2 : la salle du Scaphandrier (quatre cristaux des mers le soignent et le protegent) ; sa mort ouvre la trappe 2 et la grille de la salle de la pompe
    #  etage 3 : une vague de monstres, puis la salle de la pompe
    C = infos["c"]
    tx, _, tz = C["centre_tartre"]
    va, vb = C["valves1"]
    DELAI = 100
    cx0, cz0, r0 = int(C["puits"][0]), int(C["puits"][1]), int(C["rayon"])
    cacher_chrono = "bossbar set atelier:station_chrono visible false"
    monstres("c1", [("drowned", p, "") for p in C["vagues"][1][:3]] + [("guardian", C["vagues"][1][3], "")], (cx0 - r0, cx0 + r0, C["grilles"][0] - 13, C["grilles"][0] - 1, cz0 - r0, cz0 + r0), "#w1")
    monstres("c3", [("drowned", p, "") for p in C["vagues"][3][:3]] + [("guardian", C["vagues"][3][3], "")], (cx0 - r0, cx0 + r0, C["grilles"][1] + 1, C["grilles"][1] + 9, cz0 - r0, cz0 + r0), "#w3")
    for s_, v, autre in (("a", va, "b"), ("b", vb, "a")):
        tick += [f"execute if score #g1 station matches 0 if score #c1{s_} station matches 0 if block {txt(v)} donjon:valve_station[tournee=true] run function atelier:station_c_v1{s_}",
                 f"execute if score #g1 station matches 0 if score #c1{s_} station matches 1 positioned {txt(v)} run particle minecraft:end_rod ~0.5 ~1.3 ~0.5 0.1 0.3 0.1 0.01 1"]
        f[f"station_c_v1{s_}"] = "\n".join([
            f"# [claude-build] La valve {s_.upper()} de l'etage 1 est tournee : elle retombe dans {DELAI // 20} s ; si l'autre est tournee avant, la trappe 1 s'ouvre.",
            f"scoreboard players set #c1{s_} station 1", f"scoreboard players set #c1t station {DELAI}",
            f"execute positioned {txt(v)} run playsound minecraft:block.chain.break master @a[distance=..60] ~ ~ ~ 2 0.8",
            f"execute if score #c1{autre} station matches 1 run function atelier:station_c_trappe_1"]) + "\n"
    tick += ["execute if score #g1 station matches 0 if score #c1t station matches 1.. run scoreboard players remove #c1t station 1",
             "execute if score #g1 station matches 0 if score #c1t station matches 1.. run function atelier:station_c_chrono",
             "execute if score #g1 station matches 0 if score #c1t station matches 0 if score #c1a station matches 1 run function atelier:station_c_v1_retombe",
             "execute if score #g1 station matches 0 if score #c1t station matches 0 if score #c1b station matches 1 run function atelier:station_c_v1_retombe"]
    f["station_c_v1_retombe"] = "\n".join([
        f"# [claude-build] {DELAI // 20} secondes sans que l'autre valve soit tournee : la premiere retombe.", "scoreboard players set #c1a station 0", "scoreboard players set #c1b station 0", cacher_chrono,
        f"setblock {txt(va)} donjon:valve_station[couleur=rouge,tournee=false,waterlogged=true]", f"setblock {txt(vb)} donjon:valve_station[couleur=bleu,tournee=false,waterlogged=true]",
        f"execute positioned {txt(va)} run playsound minecraft:block.piston.contract master @a[distance=..60] ~ ~ ~ 2 0.6",
        f"execute positioned {txt(vb)} run playsound minecraft:block.piston.contract master @a[distance=..60] ~ ~ ~ 2 0.6"]) + "\n"
    coin, sel = boite((cx0 - r0, cx0 + r0, min(va[1], vb[1]), C["grilles"][0] - 1, cz0 - r0, cz0 + r0))             # l'etage 1, depuis le sol ou sont les valves
    f["station_c_chrono"] = "\n".join([
        "# [claude-build] Chaque tick tant qu'une valve de l'etage 1 attend l'autre : le chrono en haut de l'ecran, sans mots (la barre se vide, un tic par seconde), pour qui est a cet etage.",
        "execute store result bossbar atelier:station_chrono value run scoreboard players get #c1t station",
        f"execute positioned {coin} run bossbar set atelier:station_chrono players @a[{sel}]",
        "bossbar set atelier:station_chrono visible true",
        *[f"execute if score #c1t station matches {t} positioned {coin} as @a[{sel}] at @s run playsound minecraft:block.note_block.hat master @s ~ ~ ~ 1 {2.0 - t / 100:.1f}" for t in range(DELAI - 20, 0, -20)]]) + "\n"
    tick.append(f"execute if score #vc station matches 0 positioned {coin} if entity @a[{sel},gamemode=!spectator] run function atelier:station_c_arrivee")
    f["station_c_arrivee"] = ("# [claude-build] On entre a l'etage 1 des Turbines : la scene montre les deux valves, puis la trappe qu'elles ouvrent (une fois).\n"
                              "scoreboard players set #vc station 1\nfunction atelier:station_scene_valves_c\n")
    reset.append("scoreboard players set #vc station 0")
    for k, y in enumerate(C["grilles"], start=1):
        f[f"station_c_trappe_{k}"] = "\n".join([
            f"# [claude-build] La trappe {k} (la vanne dans le trou de la grille) s'ouvre : on peut monter a l'etage suivant.", f"scoreboard players set #g{k} station 1",
            *([cacher_chrono] if k == 1 else []),
            *poser_cases(C["tartres"][k], "minecraft:water"),
            f"execute positioned {txt((tx, y, tz))} run playsound minecraft:block.piston.extend master @a[distance=..60] ~ ~ ~ 3 0.6",
            f"execute positioned {txt((tx, y, tz))} run particle minecraft:bubble_column_up ~ ~-1 ~ 2 0.5 2 0.2 60 force"]) + "\n"
        reset += poser_cases(C["tartres"][k], "minecraft:iron_bars[waterlogged=true]") + [f"scoreboard players set #g{k} station 0"]
    reset += [f"setblock {txt(va)} donjon:valve_station[couleur=rouge,tournee=false,waterlogged=true]", f"setblock {txt(vb)} donjon:valve_station[couleur=bleu,tournee=false,waterlogged=true]",
              "scoreboard players set #c1a station 0", "scoreboard players set #c1b station 0", "scoreboard players set #c1t station 0", cacher_chrono]
    tick.append(f"execute if score #rotor station matches 1 if score #g2 station matches 0 if score #sm station matches 0 positioned {txt((cx0, 69, cz0))} if entity @a[distance=..40] unless entity @e[tag=station_rotor] run function atelier:station_c_boss_mort")
    f["station_c_boss_mort"] = "\n".join([
        "# [claude-build] Le Scaphandrier est vaincu : trois coffres apparaissent dans sa salle ; deux secondes plus tard, la cinematique montre ce qui s'ouvre.", "scoreboard players set #sm station 1",
        "bossbar set atelier:station_scaph visible false",
        *coffres_de_boss(C["coffres_boss"], C["puits"]),
        "schedule function atelier:station_c_boss_scene 40t"]) + "\n"
    f["station_c_boss_scene"] = "\n".join([
        "# [claude-build] La trappe 2 puis la grille de la salle de la pompe, en cinematique (ou tout de suite si une autre scene est en cours).",
        "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:station_cine_debut_scaph",
        "execute unless score #libre cine matches 0 run function atelier:station_c_boss_ouvrir"]) + "\n"
    f["station_c_boss_ouvrir"] = "# [claude-build] Les deux ouvertures d'un coup.\nfunction atelier:station_c_trappe_2\nfunction atelier:station_c_grille_salle\n"
    f["station_c_grille_salle"] = "\n".join([
        "# [claude-build] La grille de la salle de la pompe se leve.", *poser_cases(C["grille_salle"], "minecraft:air"),
        f"execute positioned {txt(C['grille_salle'][0])} run particle minecraft:end_rod ~3.5 ~2 ~0.5 2 1.2 0.2 0.03 60 force",
        f"execute positioned {txt(C['grille_salle'][0])} run playsound minecraft:block.iron_door.open master @a[distance=..60] ~ ~ ~ 2 0.7"]) + "\n"
    f["station_c_boss_suite"] = ("# [claude-build] Entre les deux plans : la camera de la trappe s'arrete, celle de la grille demarre (une coupe franche).\n"
                                 "function atelier:station_cine_fin\nfunction atelier:station_cine_debut_scaph_grille\n")
    trappe = (C["centre_tartre"][0] + 0.5, C["grilles"][1] + 0.5, C["centre_tartre"][2] + 0.5)
    centre_c = (cx0, 69, cz0)
    scene_vers("scaph", trappe, (trappe[0] - 6.0, trappe[1] - 10.5, trappe[2] + 6.0), 70, 0.4,
               {28: ["function atelier:station_c_trappe_2"], 40: [station_cine.son("chime", 1.0)], 70: ["function atelier:station_c_boss_suite"]}, centre_c, 60)
    grille = milieu_de(C["grille_salle"])
    scene_vers("scaph_grille", grille, (grille[0] + 2.0, grille[1] + 2.5, grille[2] + 13.0), 80, 0.45,
               {28: ["function atelier:station_c_grille_salle"], **carillon}, centre_c, 60)
    reset += ["schedule clear atelier:station_c_boss_scene", "scoreboard players set #sm station 0"]
    reset += remettre(C["sable"]) + poser_cases(C["grille_salle"], "minecraft:iron_bars[waterlogged=false]")
    cx, cz = C["puits"]
    r = int(C["rayon"])
    # Le mini-boss du rotor : le Scaphandrier rouille (mod donjon), a la place du gardien des profondeurs qui tenait la place.
    nom_rotor = 'CustomName:\'"Scaphandrier rouillé"\''
    monstres("rotor", [("donjon:scaphandrier", C["rotor"], ',Tags:["station_emb","station_rotor"],active_effects:[{id:"minecraft:resistance",amplifier:4,duration:-1,show_particles:0b}],' + nom_rotor)],
             (int(cx) - r, int(cx) + r, C["grilles"][0] + 1, C["grilles"][1] - 1, int(cz) - r, int(cz) + r), "#rotor")
    f["station_rotor_monstres"] = f["station_rotor_monstres"].replace('{Tags:["station_emb"],PersistenceRequired:1b,Tags:["station_emb","station_rotor"]', '{PersistenceRequired:1b,Tags:["station_emb","station_rotor"]')
    # La salle du Scaphandrier : quatre cristaux des mers le soignent (un rayon le relie a chacun) ; il est protege (resistance totale) tant qu'il en reste un ; un coup brise un cristal.
    cristaux_r = C["rotor_cristaux"]
    f["station_rotor_monstres"] += "\n".join([
        *[f"summon donjon:cristal_marin {txt((x + 0.5, y, z + 0.5))} {{ShowBottom:0b,Tags:[\"station_rotor_cristal\",\"station_emb\"]}}" for (x, y, z) in cristaux_r],
        *[f"execute positioned {txt((x + 0.5, y + 1, z + 0.5))} run particle minecraft:glow ~ ~ ~ 0.6 0.6 0.6 0.1 30 force" for (x, y, z) in cristaux_r]]) + "\n"
    # Sa presentation (Luca, 12/12 : « comme sur la video Zelda ») : la camera s'avance sur lui pendant qu'il coule, puis son nom en grand et un surnom.
    # Les joueurs sont spectateurs pendant la scene : il ne peut pas attaquer. Si une autre scene joue, celle-ci attend son tour (la file de station_scenes).
    f["station_rotor_monstres"] += "function atelier:station_scene_scaph_intro\n"
    bx, by, bz = C["rotor"]
    vise = (bx + 0.5, by - 5.5, bz + 0.5)                          # il coule de son point d'apparition jusqu'a la grille du fond
    scene_vers("scaph_intro", vise, (bx + 9.5, by - 3.0, bz + 0.5), 110, 0.45,
               {2: ["execute as @a[tag=cine] at @s run playsound minecraft:block.chain.place master @s ~ ~ ~ 1 0.5"],
                30: ["execute as @a[tag=cine] at @s run playsound minecraft:block.anvil.land master @s ~ ~ ~ 0.6 0.5"],
                40: ["title @a[tag=cine] times 10 50 15",
                     'title @a[tag=cine] subtitle {"text":"L\'ouvrier englouti","color":"gray","italic":true}',
                     'title @a[tag=cine] title {"text":"SCAPHANDRIER ROUILLÉ","bold":true,"color":"gold"}',
                     "execute as @a[tag=cine] at @s run playsound minecraft:block.bell.resonate master @s ~ ~ ~ 1 0.6"]},
               (cx0, 69, cz0), 40)
    tick.append(f"execute if score #rotor station matches 1 if score #rvn station matches 0 positioned {txt((cx0, 69, cz0))} if entity @a[distance=..40] unless entity @e[tag=station_rotor_cristal] run function atelier:station_rotor_vulnerable")
    tick.append("execute if score #rotor station matches 1 if score #rvn station matches 0 as @e[tag=station_rotor] at @s run particle minecraft:enchanted_hit ~ ~1 ~ 0.5 0.9 0.5 0.1 3")
    f["station_rotor_vulnerable"] = "\n".join([
        "# [claude-build] Les quatre cristaux sont brises : le Scaphandrier n'est plus protege.", "scoreboard players set #rvn station 1",
        "effect clear @e[tag=station_rotor] minecraft:resistance", "effect give @e[tag=station_rotor] minecraft:glowing 40 0 true",
        "execute as @e[tag=station_rotor] at @s run playsound minecraft:block.beacon.deactivate hostile @a[distance=..60] ~ ~ ~ 3 0.7",
        "execute as @e[tag=station_rotor] at @s run particle minecraft:explosion ~ ~1 ~ 0.4 0.6 0.4 0.1 6"]) + "\n"
    reset += ["kill @e[tag=station_rotor_cristal]", "scoreboard players set #rvn station 0"]
    # La barre de vie du Scaphandrier (Luca, 12/12) : en haut de l'ecran pour qui est a moins de 40 blocs de sa salle, tant qu'il vit.
    scaph = "@e[type=donjon:scaphandrier,tag=station_rotor,limit=1]"
    pres = f"positioned {txt((cx0, 69, cz0))}"
    tick += [f"execute if score #rotor station matches 1 if score #sm station matches 0 {pres} if entity @a[distance=..40] if entity {scaph} run function atelier:station_rotor_barre",
             f"execute {pres} unless entity @a[distance=..40] run bossbar set atelier:station_scaph visible false"]
    f["station_rotor_barre"] = "\n".join([
        "# [claude-build] Chaque tick pres du Scaphandrier : sa barre de vie suit ses points de vie.",
        f"execute store result bossbar atelier:station_scaph max run attribute {scaph} minecraft:generic.max_health get",
        f"execute store result bossbar atelier:station_scaph value run data get entity {scaph} Health",
        f"execute {pres} run bossbar set atelier:station_scaph players @a[distance=..40]",
        "bossbar set atelier:station_scaph visible true"]) + "\n"
    reset.append("bossbar set atelier:station_scaph visible false")
    # Un monde ou le gardien des profondeurs est deja apparu : il laisse sa place au Scaphandrier, la ou il nage.
    tick.append("execute as @e[type=minecraft:elder_guardian,tag=station_rotor] at @s run function atelier:station_rotor_remplacer")
    f["station_rotor_remplacer"] = "\n".join([
        "# [claude-build] L'ancien gardien du rotor (gardien des profondeurs) est remplace par le Scaphandrier rouille, a sa place.",
        "summon donjon:scaphandrier ~ ~ ~ {PersistenceRequired:1b,Tags:[\"station_emb\",\"station_rotor\"],active_effects:[{id:\"minecraft:resistance\",amplifier:4,duration:-1,show_particles:0b}]," + nom_rotor + "}",
        "tag @s remove station_rotor",
        "tp @s ~ -400 ~",
        "kill @s"]) + "\n"
    lev = txt(C["levier"])
    tick += station_create.lignes_valve(txt(C["volant_pos"]), "station_pompe_c", "#pC")
    f["station_pompe_c"] = "\n".join([
        "# [claude-build] Le volant C est tourne : la pompe C repart ; ses armoires electriques s'allument.", "scoreboard players set #pC station 1",
        *[f"setblock {txt(p)} donjon:armoire_elec[facing=west,allumee=true]" for p in C["armoires"]],
        f"execute positioned {txt(C['pompe'][0])} run particle minecraft:bubble_column_up ~ ~2 ~ 1 2 1 0.2 100",
        f"execute positioned {txt(C['pompe'][0])} run playsound minecraft:block.beacon.power_select master @a[distance=..80] ~ ~ ~ 2 0.6", f"setblock {txt(P['C']['moteur'])} create:creative_motor[facing={P['C']['facing']}]", *pompe_bb(P['C'], True), "function atelier:station_pompe_faite"]) + "\n"
    reset += ["scoreboard players set #pC station 0", *[f"setblock {txt(p)} donjon:armoire_elec[facing=west,allumee=false]" for p in C["armoires"]]]

    # ================================================================= les raccourcis : la manivelle d'une pompe tournee (et la Cuve descendue), un passage ramene de sa salle a la Grande Cuve
    for s_, rc in infos["raccourcis"].items():
        k = s_.lower()
        ouvert = "minecraft:water" if s_ == "A" else "minecraft:air"                      # la conduite A est noyee : de l'eau calme, sans courant
        tick.append(f"execute if score #p{s_} station matches 1 if score #rc{k} station matches 0 if score #niv station matches 1..{NIVEAUX[1]} run function atelier:station_raccourci_{k}")
        lignes = [f"# [claude-build] La pompe {s_} tourne et la Cuve est descendue : le raccourci {s_} s'ouvre, de la salle de la pompe a la Grande Cuve.", f"scoreboard players set #rc{k} station 1",
                  *poser_cases(rc["salle"], ouvert), *poser_cases(rc["cuve"], ouvert)]
        for porte in (rc["salle"], rc["cuve"]):
            m = txt(porte[len(porte) // 2])
            lignes += [f"execute positioned {m} run particle minecraft:end_rod ~0.5 ~0.5 ~0.5 0.8 0.8 0.8 0.03 40 force",
                       f"execute positioned {m} run playsound minecraft:block.piston.extend master @a[distance=..70] ~ ~ ~ 2 0.6"]
        f[f"station_raccourci_{k}"] = "\n".join(lignes) + "\n"
        reset.extend([*poser_cases(rc["salle"], f"minecraft:iron_bars[waterlogged={'true' if s_ == 'A' else 'false'}]"), *poser_cases(rc["cuve"], "minecraft:iron_bars[waterlogged=false]"),
                      f"scoreboard players set #rc{k} station 0"])

    # ================================================================= les pompes : un temoin, la Cuve baisse d'un cran (Haut -> Median -> Bas), a la troisieme la vanne D se leve
    cuve = infos1["cuve"]
    temoins = infos1["temoins_pompes"]
    f["station_pompe_faite"] = "\n".join([
        "# [claude-build] Une pompe de plus : son temoin s'allume sur la Coursive ; la Cuve baisse d'un cran (cinematique, ou tout de suite si une autre est en cours) ; a la troisieme, la vanne D se leve.",
        "scoreboard players add #pompes station 1",
        *[f"execute if score #pompes station matches {k + 1} run setblock {txt(p)} minecraft:waxed_copper_bulb[lit=true,powered=false]" for k, p in enumerate(temoins)],
        "scoreboard players operation #libre cine = #t cine",
        "execute if score #pompes station matches 1 if score #libre cine matches 0 run function atelier:station_cine_debut_median",
        "execute if score #pompes station matches 1 unless score #libre cine matches 0 run function atelier:station_baisse_median",
        "execute if score #pompes station matches 2 if score #libre cine matches 0 run function atelier:station_cine_debut_bas",
        "execute if score #pompes station matches 2 unless score #libre cine matches 0 run function atelier:station_baisse_bas",
        *[f"execute if score #pompes station matches 3 run setblock {txt(p)} donjon:pompe_station[facing={face},en_marche=true,waterlogged=true]"
          for p, face in infos["blockbench"]["pompes_reservoir"]],                    # les pompes du Reservoir repartent avec la troisieme
        "execute if score #pompes station matches 3 if score #libre cine matches 0 run function atelier:station_cine_debut_vanne_d",
        "execute if score #pompes station matches 3 unless score #libre cine matches 0 run function atelier:station_vanne_d"]) + "\n"
    rangees = cuve["rangees"]
    for y in range(NIVEAUX[2] + 1, NIVEAUX[0] + 1):
        f[f"station_vide_{y}"] = "\n".join([f"# [claude-build] La Cuve baisse : la couche {y} se vide.", *[f"fill {txt((xa, y, z))} {txt((xb, y, z))} minecraft:air replace minecraft:water" for (xa, xb, z) in rangees],
                                            *a1.commandes_echelles(infos1["echelles"], y, False, txt)]) + "\n"
    for nom, (haut, bas) in (("median", (NIVEAUX[0], NIVEAUX[1])), ("bas", (NIVEAUX[1], NIVEAUX[2]))):
        f[f"station_baisse_{nom}"] = "\n".join([f"# [claude-build] La Cuve passe d'un coup au niveau {nom} ({bas}).", *[f"function atelier:station_vide_{y}" for y in range(haut, bas, -1)],
                                                 f"scoreboard players set #niv station {bas}", f"function atelier:station_scene_pompe_{1 if nom == 'median' else 2}"]) + "\n"
    reset += [f"setblock {txt(p)} minecraft:waxed_copper_bulb[lit=false,powered=false]" for p in temoins] + ["scoreboard players set #pompes station 0", "scoreboard players set #niv station 0"]
    D = infos["d"]
    rangs_d = sorted({p[1] for p in D["vanne_d"]})
    for y in rangs_d:
        cases = [p for p in D["vanne_d"] if p[1] == y]
        f[f"station_vanne_d_rang_{y}"] = "\n".join([f"# [claude-build] La vanne D se leve : sa rangee {y} disparait (de bas en haut).", *poser_cases(cases, "minecraft:water"),
                                                    f"execute positioned {txt(cases[len(cases) // 2])} run particle minecraft:bubble_column_up ~0.5 ~ ~0.5 1.2 0.3 1.2 0.2 40 force",
                                                    f"execute positioned {txt(cases[len(cases) // 2])} run playsound minecraft:block.piston.contract master @a[distance=..120] ~ ~ ~ 2 {0.5 + 0.08 * (y - rangs_d[0]):.2f}"]) + "\n"
    f["station_vanne_d_ouverte"] = "\n".join(["# [claude-build] La vanne D est levee : la Cheminee est ouverte (fin de la cinematique).", "scoreboard players set #d station 1",
                                               "function atelier:station_scene_pompe_3"]) + "\n"
    f["station_vanne_d"] = "\n".join(["# [claude-build] La vanne D se leve : la Cheminee est ouverte.", "scoreboard players set #d station 1", "function atelier:station_scene_pompe_3", *poser_cases(D["vanne_d"], "minecraft:water"),
                                      f"execute positioned {txt(D['vanne_d'][0])} run playsound minecraft:block.piston.contract master @a[distance=..80] ~ ~ ~ 3 0.5",
                                      ]) + "\n"
    reset += poser_cases(D["vanne_d"], "minecraft:iron_bars[waterlogged=false]") + ["scoreboard players set #d station 0"]

    # les cinematiques : la camera suit la surface qui descend (elle reste 3 blocs au dessus) ; la vanne D vue de la Cuve
    cxu, czu = a1.CUVE
    for nom, (haut, bas) in (("median", (NIVEAUX[0], NIVEAUX[1])), ("bas", (NIVEAUX[1], NIVEAUX[2]))):
        cam = [(1, (cxu - 4.0, haut + 3.0, czu - 22.0)), (DUREE_BAISSE, (cxu - 4.0, bas + 3.0, czu - 22.0))]
        vise = [(1, (cxu, haut, czu + 14.0)), (DUREE_BAISSE, (cxu, bas, czu + 14.0))]
        images = sc.images(cam, vise, DUREE_BAISSE)
        ev = {2: ["execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.power_select master @s ~ ~ ~ 1 0.5"]}
        for y in range(haut, bas, -1):
            t = next((t for t, im in enumerate(images, start=1) if im[1] <= y + 2.0), DUREE_BAISSE)
            ev.setdefault(t, []).append(f"function atelier:station_vide_{y}")
        for t in range(10, DUREE_BAISSE - 10, 25):
            ev.setdefault(t, []).append("execute as @a[tag=cine] at @s run playsound minecraft:block.water.ambient master @s ~ ~ ~ 1 0.5")
        ev.setdefault(DUREE_BAISSE - 4, []).extend([f"scoreboard players set #niv station {bas}", station_cine.son("chime", 0.8),
                                                    f"function atelier:station_scene_pompe_{1 if nom == 'median' else 2}"])      # puis le temoin de la pompe, sur la Coursive
        scenes[nom] = {"cles": (cam, vise), "duree": DUREE_BAISSE, "centre": txt((int(cxu), a1.SOL, int(czu))), "rayon": 400, "evenements": ev}
    d0 = D["vanne_d"][len(D["vanne_d"]) // 2]
    cible = (d0[0] + 0.5, d0[1] + 0.5, d0[2] + 0.5)
    # la camera part du haut de la Cuve, cote oppose (sud-ouest), et plonge en ligne droite vers la vanne D, au fond : elle ne tourne jamais (fluidite) ;
    # la vanne se leve quand on la voit de pres, puis le message dit ou aller
    a_dep = math.radians(220)
    depart = (cxu + 18 * math.sin(a_dep), 82.0, czu - 18 * math.cos(a_dep))
    point = lambda k: tuple(depart[i] + (cible[i] - depart[i]) * k for i in range(3))                     # noqa: E731
    cam_d = [(1, depart), (55, point(0.6)), (85, point(0.86)), (DUREE_VANNE_D, point(0.9))]          # elle ralentit et s'arrete devant la vanne pour la regarder s'ouvrir
    vise_d = [(1, cible), (DUREE_VANNE_D, cible)]
    ev_d = {2: ["execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.power_select master @s ~ ~ ~ 1 0.6"],
            80: ["execute as @a[tag=cine] at @s run playsound minecraft:block.iron_door.open master @s ~ ~ ~ 1 0.5"],
            130: ["function atelier:station_vanne_d_ouverte", f"execute positioned {txt(d0)} run particle minecraft:bubble_column_up ~0.5 ~ ~0.5 1.5 2 1.5 0.2 120 force"],
            134: [station_cine.son("chime", 0.75)], 140: [station_cine.son("chime", 1.0)], 146: [station_cine.son("chime", 1.5)]}
    for k, y in enumerate(rangs_d):                                                             # la grille monte, une rangee toutes les 8 ticks
        ev_d.setdefault(88 + 8 * k, []).append(f"function atelier:station_vanne_d_rang_{y}")
    scenes["vanne_d"] = {"cles": (cam_d, vise_d), "duree": DUREE_VANNE_D, "centre": txt((int(cxu), a1.SOL, int(czu))), "rayon": 400, "evenements": ev_d}
    # la bonde : la camera, au-dessus de l'eau cote plongeoir, plonge vers le centre du fond ; la grille s'ouvre et le tourbillon se forme, sans texte
    centre_fond = (cxu, a1.FOND_CUVE + 0.5, czu)
    a_b = math.radians(40)
    dep_b = (cxu + 20 * math.sin(a_b), 74.0, czu - 20 * math.cos(a_b))
    pt_b = lambda k: tuple(dep_b[i] + (centre_fond[i] - dep_b[i]) * k for i in range(3))                    # noqa: E731
    surface = (cxu, a1.NIVEAUX["bas"], czu)
    ev_b = {2: ["execute as @a[tag=cine] at @s run playsound minecraft:block.lever.click master @s ~ ~ ~ 1 0.6",
                "execute as @a[tag=cine] at @s run playsound minecraft:block.beacon.power_select master @s ~ ~ ~ 1 0.5"],
            40: ["function atelier:station_bonde_ouvrir", f"execute positioned {txt(centre_fond)} run particle minecraft:bubble_column_up ~ ~1 ~ 2 3 2 0.3 200 force"]}
    for t in range(48, DUREE_BONDE - 5, 8):                                                     # le tourbillon : un anneau de remous qui tourne et se resserre
        k = (t - 48) / 8
        r = max(1.5, 6.0 - 0.35 * k)
        a = math.radians(k * 47)
        x, z = surface[0] + r * math.sin(a), surface[2] - r * math.cos(a)
        ev_b.setdefault(t, []).extend([f"particle minecraft:splash {x + monde_dx(txt):.2f} {surface[1] + 1 + monde_dy(txt):.2f} {z + monde_dz(txt):.2f} 1 0.2 1 0.3 40 force",
                                       f"particle minecraft:bubble_pop {surface[0] + monde_dx(txt):.2f} {surface[1] + monde_dy(txt):.2f} {surface[2] + monde_dz(txt):.2f} {r:.1f} 0.3 {r:.1f} 0.05 30 force"])
        if int(k) % 3 == 0:
            ev_b[t].append("execute as @a[tag=cine] at @s run playsound minecraft:block.bubble_column.whirlpool_ambient master @s ~ ~ ~ 1 0.7")
    ev_b.setdefault(DUREE_BONDE - 20, []).append(station_cine.son("chime", 0.6))
    scenes["bonde"] = {"cles": ([(1, dep_b), (70, pt_b(0.45)), (DUREE_BONDE, pt_b(0.58))], [(1, centre_fond), (DUREE_BONDE, centre_fond)]), "duree": DUREE_BONDE,
                       "centre": txt((int(cxu), a1.SOL, int(czu))), "rayon": 400, "evenements": ev_b}
    # une balise sur la vanne D tant que personne n'y est alle
    tick += [f"execute if score #d station matches 1 if score #dvu station matches 0 positioned {txt(d0)} run particle minecraft:end_rod ~0.5 ~1 ~0.5 0.3 5 0.3 0.02 6 force @a[distance=..120]",
             f"execute if score #d station matches 1 if score #dvu station matches 0 positioned {txt(d0)} if entity @a[distance=..5,gamemode=!spectator] run scoreboard players set #dvu station 1"]
    reset.append("scoreboard players set #dvu station 0")

    # ================================================================= la Cheminee
    monstres("rampe_d", [("drowned", p, TRIDENT if i == 1 else "") for i, p in enumerate(((161, 36, 52), (160, 46, 51), (159, 56, 51)))]
             + [("guardian", (159, 41, 40), ""), ("donjon:anguille", (158, 51, 40), "")], D["rampe_boite"], "#chD")
    # le courant de la rampe de la Cheminee : idem
    # Le plafond de la rampe est un barrage de planches que la Cape lestee brise (mod : tourbillon) ; la turbine tourne des le depart et le sable des ames du centre porte le courant qui monte.
    lev = txt(D["levier"])
    tick.append(f"execute if score #vp station matches 0 positioned {txt(D['levier'])} if entity @a[distance=..5,gamemode=!spectator] run function atelier:station_poste_arrivee")
    f["station_poste_arrivee"] = "# [claude-build] On entre au Poste : la scene montre le levier general (une fois).\nscoreboard players set #vp station 1\nfunction atelier:station_scene_poste\n"
    reset.append("scoreboard players set #vp station 0")
    tick.append(f"execute if score #lg station matches 0 if block {lev} donjon:levier_station[powered=true] run function atelier:station_levier_general")
    f["station_levier_general"] = "\n".join([
        "# [claude-build] Le levier general : d'abord les trois vagues ; elles finies, la porte du Poste s'ouvre sur la Coursive et la bonde de la Cuve s'ouvre en cinematique.",
        "execute if score #vg station matches 1..3 run return 0",
        "execute if score #vg station matches 0 run return run function atelier:station_vagues_debut",
        "scoreboard players set #lg station 1", "scoreboard players set #etape station 0", *poser_cases(D["porte_poste"], "minecraft:air"), "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:station_cine_debut_bonde",
        "execute unless score #libre cine matches 0 run function atelier:station_bonde_ouvrir"]) + "\n"
    f["station_bonde_ouvrir"] = "\n".join([
        "# [claude-build] La bonde s'ouvre : la grille du fond de la Cuve disparait, le puits se remplit, un tourbillon (colonne de bulles descendante) tire vers le Reservoir.",
        *poser_cases(D["bonde"] + D["puits_bonde"], "minecraft:water"), *poser_cases(D["magma"], "minecraft:magma_block"),
        f"playsound minecraft:block.beacon.deactivate master @a {txt((int(cxu), a1.SOL, int(czu)))} 4 0.5",
        f"playsound minecraft:block.bubble_column.whirlpool_inside master @a {txt((int(cxu), a1.NIVEAUX['bas'], int(czu)))} 4 0.6"]) + "\n"
    tick.append(f"execute if score #lg station matches 1 positioned {txt((int(cxu), a1.NIVEAUX['bas'], int(czu)))} run particle minecraft:bubble_column_up ~ ~-4 ~ 4 4 4 0.3 20")
    reset += [f"setblock {lev} donjon:levier_station[face=floor,facing=east,powered=false]", *poser_cases(D["porte_poste"], "minecraft:iron_bars[waterlogged=false]"),
              *remettre(D["bonde"] + D["puits_bonde"] + D["magma"]), "scoreboard players set #lg station 0"]

    # ================================================================= les vagues du Poste : 8, 12, puis 16 monstres ; on ne sort qu'apres
    gx0, gy0, gz0, gx1, gy1, gz1 = GRILLE_POSTE
    ouvrir_grille = f"fill {txt((gx0, gy0, gz0))} {txt((gx1, gy1, gz1))} minecraft:air replace donjon:vanne_station"
    centre_poste = txt((147, 86, 50))
    presence = [boite(b) for b in ARENE_POSTE]
    f["station_vagues_debut"] = "\n".join([
        "# [claude-build] Le levier est tire : la porte du Poste reste fermee, la premiere vague arrive dans la salle aux trous.",
        "scoreboard players set #vg station 1", "scoreboard players set #vgn station 0", "scoreboard players set #vgt station -40",
        f"playsound minecraft:block.iron_door.close master @a {centre_poste} 3 0.5", f"playsound minecraft:entity.elder_guardian.curse master @a {centre_poste} 2 0.6",
        "bossbar set atelier:station_vagues visible true", "bossbar set atelier:station_vagues players @a[distance=0..]"]) + "\n"
    un = ["# [claude-build] Un monstre de la vague sort d'une bouche du Poste (point et espece tournent)."]
    un += ["scoreboard players operation #vgp station = #vgn station", "scoreboard players operation #vgp station %= #pts station",
           "scoreboard players operation #vgk station = #vgn station", "scoreboard players operation #vgk station %= #trois station"]
    for i, p in enumerate(POINTS_VAGUE):
        for k, typ in enumerate(TYPES_VAGUE):
            plus = FORT if typ == "minecraft:drowned" else ""
            un.append(f"execute if score #vgp station matches {i} if score #vgk station matches {k} run summon {typ} {txt(p)} "
                      f"{{Tags:[\"station_emb\",\"station_vg\"],PersistenceRequired:1b{plus}}}")
        un.append(f"execute if score #vgp station matches {i} positioned {txt(p)} run particle minecraft:cloud ~0.5 ~0.5 ~0.5 0.3 0.6 0.3 0.05 15 force")
    un.append("scoreboard players add #vgn station 1")
    f["station_vague_un"] = "\n".join(un) + "\n"
    chute = boite((140, 182, 40, 81, 30, 70))
    f["station_vagues_tick"] = "\n".join([
        "# [claude-build] Pendant les vagues : un monstre toutes les 8 ticks jusqu'au compte de la vague ; la vague videe, la suivante apres 5 s.",
        f"scoreboard players set #pts station {len(POINTS_VAGUE)}", "scoreboard players set #trois station 3",
        *[f"execute if score #vg station matches {v} run scoreboard players set #vgmax station {n}" for v, n in ((1, 8), (2, 12), (3, 16))],
        f"execute positioned {chute[0]} run kill @e[tag=station_vg,{chute[1]}]",           # tombe dans une fosse (sous la grille) : compte comme tue
        "scoreboard players add #vgt station 1",
        "execute if score #vgt station matches 8.. if score #vgn station < #vgmax station run function atelier:station_vague_un",
        "execute if score #vgt station matches 8.. run scoreboard players set #vgt station 0",
        "execute store result score #vgr station if entity @e[tag=station_vg]",
        "scoreboard players operation #vgr station += #vgmax station", "scoreboard players operation #vgr station -= #vgn station",
        "execute store result bossbar atelier:station_vagues max run scoreboard players get #vgmax station",
        "execute store result bossbar atelier:station_vagues value run scoreboard players get #vgr station",
        # Luca (12/12) : sur la barre, la vague en cours et les monstres qui restent
        'bossbar set atelier:station_vagues name [{"text":"Vague "},{"score":{"name":"#vg","objective":"station"}},{"text":"/3  -  "},{"score":{"name":"#vgr","objective":"station"}},{"text":" monstres"}]',
        "execute if score #vgn station >= #vgmax station if score #vgr station matches 0 run function atelier:station_vague_finie"]) + "\n"
    f["station_vague_finie"] = "\n".join([
        "# [claude-build] Une vague videe : la suivante dans 5 s ; apres la troisieme, c'est fini.",
        "scoreboard players add #vg station 1", "scoreboard players set #vgn station 0", "scoreboard players set #vgt station -100",
        f"playsound minecraft:block.bell.use master @a {centre_poste} 3 0.6",
        "execute if score #vg station matches 4.. run function atelier:station_vagues_fin"]) + "\n"
    f["station_vagues_fin"] = "\n".join([
        "# [claude-build] Les trois vagues sont finies : la grille remonte, le levier agit enfin (porte du Poste, bonde : le raccourci).",
        "scoreboard players set #vg station 4", ouvrir_grille, "bossbar set atelier:station_vagues visible false",
        f"playsound minecraft:ui.toast.challenge_complete master @a {centre_poste} 1 1", "function atelier:station_levier_general"]) + "\n"
    f["station_vagues_echec"] = "\n".join([
        "# [claude-build] Plus personne dans le Poste pendant les vagues (mort, chute) : tout repart a zero, le levier se releve.",
        "kill @e[tag=station_vg]", "scoreboard players set #vg station 0", "scoreboard players set #vgn station 0", ouvrir_grille,
        "bossbar set atelier:station_vagues visible false", f"setblock {lev} donjon:levier_station[face=floor,facing=east,powered=false]"]) + "\n"
    tick.append("execute if score #vg station matches 1..3 run function atelier:station_vagues_tick")
    tick.append("execute if score #vg station matches 1..3 " + "".join(f"unless entity @a[{sel},gamemode=!spectator] ".replace("@a[", f"@a[x={coin.split()[0]},y={coin.split()[1]},z={coin.split()[2]},")
                                                                  for coin, sel in presence) + "run function atelier:station_vagues_echec")
    reset += ["kill @e[tag=station_vg]", "scoreboard players set #vg station 0", "scoreboard players set #vgn station 0", "scoreboard players set #vgt station 0",
              "scoreboard players set #vgmax station 0", ouvrir_grille,
              "bossbar set atelier:station_vagues visible false"]

    # ================================================================= le Reservoir, le boss, l'Exutoire
    R = infos["r"]
    rr = int(R["rayon"])
    coin, sel = boite((int(cxu) - rr, int(cxu) + rr, R["y"][0], R["y"][1], int(czu) - rr, int(czu) + rr))
    tick.append(f"execute if score #boss station matches 0 positioned {coin} if entity @a[{sel},gamemode=!spectator] run function atelier:station_boss_debut")
    f["station_boss_debut"] = "\n".join([
        "# [claude-build] Un joueur arrive dans le Reservoir : le Leviathan surgit ; la scene le montre, et ses cristaux.", "scoreboard players set #boss station 1", "scoreboard players set #etape station 0", "function atelier:station_boss_apparition",
        "function atelier:station_cristaux", "function atelier:station_scene_leviathan"]) + "\n"
    f["station_cristaux"] = "\n".join(["# [claude-build] Les cristaux des mers (mod donjon) apparaissent sur les piliers de l'anneau : tant qu'il en reste, ils soignent le Leviathan ; un coup en brise un.",
                                       *[f"summon donjon:cristal_marin {txt((x + 0.5, y, z + 0.5))} {{ShowBottom:0b,Tags:[\"station_cristal\",\"station_emb\"]}}" for (x, y, z) in R["cristaux"]],
                                       *[f"execute positioned {txt((x + 0.5, y, z + 0.5))} run particle minecraft:glow ~ ~ ~ 0.6 0.6 0.6 0.1 30 force" for (x, y, z) in R["cristaux"]],
                                       f"playsound minecraft:block.amethyst_cluster.place master @a {txt(R['boss'])} 4 0.6"]) + "\n"
    bx_, by_, bz_ = R["boss"]
    f["station_boss_renforts"] = "\n".join([
        "execute unless score #boss station matches 1 run return 0",
        "# [claude-build] Le Leviathan passe en 2e phase (tag donjon:leviathan_phase2 appele par le mod) : il appelle des renforts.",
        *[(f"summon donjon:anguille {txt((bx_ + dx, by_, bz_ + dz))} {{Tags:[\"station_emb\",\"station_renfort\"],PersistenceRequired:1b}}" if i % 2 == 0 else
           f"summon minecraft:drowned {txt((bx_ + dx, by_, bz_ + dz))} {{Tags:[\"station_emb\",\"station_renfort\"],PersistenceRequired:1b{FORT}{TRIDENT}}}")
          for i, (dx, dz) in enumerate(RENFORTS)],
        *[f"execute positioned {txt((bx_ + dx, by_, bz_ + dz))} run particle minecraft:bubble_column_up ~ ~ ~ 0.5 1 0.5 0.1 40 force" for dx, dz in RENFORTS]]) + "\n"
    f["station_boss_apparition"] = ("# [claude-build] Le Leviathan (mod grappin). A part : si l'entite manque, seule cette fonction est refusee au chargement.\n"
                                    f"summon donjon:leviathan {txt(R['boss'])} {{Tags:[\"station_boss\",\"station_emb\"],PersistenceRequired:1b}}\n")
    # un joueur doit etre dans le Reservoir : quand il se decharge (tout le monde mort ou parti), le Leviathan est introuvable sans etre mort
    tick.append(f"execute if score #boss station matches 1 positioned {coin} if entity @a[{sel}] unless entity @e[tag=station_boss] run function atelier:station_boss_vaincu")
    f["station_boss_vaincu"] = "\n".join([
        "# [claude-build] Le Leviathan est vaincu : six coffres apparaissent au fond, l'Exutoire s'ouvre, un courant ascendant ramene a la surface.", "scoreboard players set #boss station 2", "kill @e[tag=station_cristal]",
        *coffres_de_boss(R["coffres_boss"], R["centre"]),
        "schedule function atelier:station_sortie_scene 60t"]) + "\n"
    ex = R["exutoire"]
    cible = ((min(p[0] for p in ex) + max(p[0] for p in ex)) / 2 + 0.5, (min(p[1] for p in ex) + max(p[1] for p in ex)) / 2 + 0.5, ex[0][2] + 0.5)
    f["station_sortie_ouvrir"] = "\n".join([
        "# [claude-build] L'Exutoire s'ouvre, au sud du Reservoir : la vanne disparait, le sable des ames fait monter le courant jusqu'a la salle de sortie.",
        *poser_cases(R["exutoire"] + R["grille_puits"], "minecraft:water"), *poser_cases(R["sable"], "minecraft:soul_sand"),
        f"execute positioned {txt(cible)} run particle minecraft:bubble_column_up ~ ~-1 ~ 2 1 1 0.2 120 force",
        f"execute positioned {txt(cible)} run particle minecraft:end_rod ~ ~ ~ 2 1.5 0.5 0.03 60 force",
        f"playsound minecraft:block.piston.extend master @a {txt(cible)} 4 0.5", f"playsound minecraft:block.beacon.activate master @a {txt(cible)} 3 1.2"]) + "\n"
    f["station_sortie_scene"] = "\n".join([
        "# [claude-build] Trois secondes apres la mort du boss : la cinematique montre la porte de sortie qui s'ouvre (ou elle s'ouvre tout de suite si une autre scene est en cours).",
        "scoreboard players operation #libre cine = #t cine",
        "execute if score #libre cine matches 0 run function atelier:station_cine_debut_sortie",
        "execute unless score #libre cine matches 0 run function atelier:station_sortie_ouvrir"]) + "\n"
    scenes["sortie"] = {"cles": sc.travelling(cible, (cible[0] + 3.0, cible[1] + 4.0, cible[2] - 20.0)), "duree": 120, "centre": txt(R["boss"]), "rayon": 120,
                        "evenements": {45: ["function atelier:station_sortie_ouvrir"],
                                       60: [station_cine.son("chime", 1.0)], 66: [station_cine.son("chime", 1.26)], 72: [station_cine.son("chime", 1.5)]}}
    lac = R["lac"]                                                                              # le centre de la salle de sortie (sous terre)
    tick.append(f"execute if score #boss station matches 2 positioned {txt(lac)} if entity @a[distance=..10] run function atelier:station_victoire")
    dalle = R["dalle_sortie"]
    dx0, dz0 = min(p[0] for p in dalle), min(p[2] for p in dalle)
    dx1, dz1 = max(p[0] for p in dalle), max(p[2] for p in dalle)
    coin_d = txt((dx0, dalle[0][1] + 1, dz0))
    tick.append(f"execute if score #boss station matches 2.. positioned {txt(((dx0 + dx1) // 2, dalle[0][1] + 1, (dz0 + dz1) // 2))} run particle minecraft:end_rod ~0.5 ~0.5 ~0.5 0.8 1 0.8 0.01 3")
    tick.append(f"execute if score #boss station matches 2.. positioned {coin_d} as @a[dx={dx1 - dx0},dy=1,dz={dz1 - dz0},gamemode=!spectator] run function atelier:station_sortie")
    f["station_sortie"] = "\n".join(["# [claude-build] La dalle de sortie : elle ramene a l'entree du donjon (le pavillon, en surface).",
                                     f"tp @s {txt(infos1['entree'])} 180 0", "playsound minecraft:entity.enderman.teleport master @s ~ ~ ~ 1 1.2"]) + "\n"
    f["station_victoire"] = "\n".join(["# [claude-build] Retour a la lumiere.", "scoreboard players set #boss station 3",
                                       f"execute positioned {txt(lac)} run particle minecraft:firework ~ ~2 ~ 3 2 3 0.1 120", f"playsound minecraft:ui.toast.challenge_complete master @a {txt(lac)} 2 1"]) + "\n"
    reset += ["schedule clear atelier:station_sortie_scene", "kill @e[tag=station_boss]", "kill @e[tag=station_cristal]", *poser_cases(R["exutoire"] + R["grille_puits"], "minecraft:iron_bars[waterlogged=true]"), *remettre(R["sable"]), "scoreboard players set #boss station 0"]
    for drapeau in ("#a3", "#a4", "#b2", "#b3", "#rotor"):
        reset.append(f"scoreboard players set {drapeau} station 0")
    # ================================================================= les verrous retires (Luca, 12/12 : « on enleve l'obligation de tuer tous les monstres
    # pour continuer, sauf pour la salle des vagues ») : un mecanisme actionne s'ouvre tout de suite. Dans un monde deja joue, un verrou qui attendait
    # (#att_<verrou> a 1) s'ouvre au premier tick.
    for v, fn in VERROUS.items():
        tick.append(f"execute if score #att_{v} station matches 1 run function atelier:{fn}_reveil")
        f[f"{fn}_reveil"] = (f"# [claude-build] Un verrou qui attendait la mort des monstres (monde deja joue) : ce qu'on avait actionne s'ouvre.\n"
                             f"scoreboard players set #att_{v} station 0\nfunction atelier:{fn}\n")
        reset.append(f"scoreboard players set #att_{v} station 0")
    reset += ["scoreboard players set #gA station 0", "scoreboard players set #cB station 0", "scoreboard players set #chD station 0"]
    return f, tick, reset, scenes


VARIABLES = ("#vg", "#vgn", "#vgt", "#vgmax", "#gA", "#cB", "#chD", *[f"#att_{v}" for v in ("pA", "col", "pB", "t1", "pC")], "#vc", "#vp", "#niv", "#pompes", "#pA", "#pB", "#pC", "#a3", "#a4", "#b2", "#b3", "#rotor", "#pl1", "#pl2", "#pl3", "#vap",
             "#g1", "#g2", "#c1a", "#c1b", "#c1t", "#w1", "#w3", "#d", "#dvu", "#lg", "#boss", "#rvn", "#sm", "#rca", "#rcb", "#rcc")

