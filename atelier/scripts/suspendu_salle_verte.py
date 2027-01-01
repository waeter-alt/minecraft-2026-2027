# [claude-build] Donjon Suspendu : 4e porte (verte) et salle des vagues (demande de Luca, 2026-12-11, pour garder le rythme).
#  - La cle de l'enigme musicale (salle bleue) devient la cle VERTE ; elle ouvre une 4e porte, percee dans le mur en biais sud-ouest de la
#    salle 1. Derriere : un couloir puis une grande salle ronde couverte (pierres moussues, 8 piliers pour se cacher des archers).
#  - Dans la salle ronde : 3 vagues (8, 12 puis 16 : jeunes rodeurs, sentinelles, archers ; mod donjon 4.32.0). La suivante ne vient que la
#    salle videe et un joueur present ; les 3 derniers brillent ; une barre en haut donne la vague et les monstres restants ; un egare revient au centre. Apres la 3e : un coffre avec la cle JAUNE.
#  - Le Rodeur des Racines redevient seul dans sa salle (une version precedente y avait mis les vagues : ses fichiers sont retires).
#  - La salle est posee dans le monde par le datapack, une seule fois, quand ses chunks sont charges (forceload le temps de la pose).
#    Score #verte2 : la salle agrandie se repose aussi dans un monde qui avait la premiere (plus petite, entierement recouverte).
# A lancer apres suspendu_retours.py et suspendu_monstres_musique.py. Le relancer ne change rien.
#   python atelier/scripts/suspendu_salle_verte.py "<monde>/datapacks/atelier"
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from suspendu_monstres_musique import brancher_tag, remplacer_bloc  # noqa: E402
from suspendu_outils import AIR, S, ecrire_structure, h01  # noqa: E402

R2 = math.sqrt(0.5)
PORTE = (-7.5, -18.5)                    # milieu du mur en biais sud-ouest de la salle 1 (releve dans le monde de Luca), a hauteur de sol
N = (-R2, R2)                            # vers l'exterieur (sud-ouest) : l'axe du couloir
W = (R2, R2)                             # le long du mur
SOL = 29                                 # dessus du sol de la salle 1
DEMI_LARGEUR = 3.0                       # porte et couloir : 6 blocs de large
HAUTEUR_PORTE = 8                        # comme les trois autres portes
COULOIR_FIN = 15.0                       # le couloir s'arrete dans la salle ronde
RAYON = 18                               # salle ronde : interieur jusqu'a 18,5 blocs du centre, mur jusqu'a 20 (12 au debut : trop petit, dit Luca)
DISTANCE_SALLE = COULOIR_FIN + RAYON - 1.5   # du milieu de la porte au centre de la salle ronde : le couloir y entre de 2 blocs
CENTRE_X = PORTE[0] + N[0] * DISTANCE_SALLE
CENTRE_Z = PORTE[1] + N[1] * DISTANCE_SALLE
CENTRE = (math.floor(CENTRE_X), SOL + 1, math.floor(CENTRE_Z))
Y_TOIT_COULOIR = SOL + HAUTEUR_PORTE + 1
Y_TOIT_SALLE = SOL + 15
VAGUES = ((4, 2, 2), (6, 3, 3), (8, 4, 4))   # jeunes rodeurs, sentinelles, archers
DELAI_VAGUE = 60
BARRE = "atelier:suspendu_sv"            # la barre en haut de l'ecran pendant les vagues
MARQUE = "# [claude-build] salle verte"
FIN = "# [claude-build] fin salle verte"
ANCIENS = ("suspendu_ss1_vague_1", "suspendu_ss1_vague_2", "suspendu_ss1_vague_3", "suspendu_ss1_vague_suivante", "suspendu_ss1_rodeur",
           "suspendu_ss1_vagues_tick", "suspendu_ss1_vagues_reset")


def axe(x, z):
    """(t, s) du centre du bloc : t le long du couloir depuis le milieu de la porte (positif dehors), s le long du mur."""
    dx, dz = x + 0.5 - PORTE[0], z + 0.5 - PORTE[1]
    return dx * N[0] + dz * N[1], dx * W[0] + dz * W[1]


def rayon(x, z):
    return math.hypot(x + 0.5 - CENTRE_X, z + 0.5 - CENTRE_Z)


def piliers():
    return [(CENTRE_X + 12 * math.cos(math.radians(a + 22.5)), CENTRE_Z + 12 * math.sin(math.radians(a + 22.5))) for a in range(0, 360, 45)]


def points():
    """12 points d'apparition : 8 entre les piliers, 4 autour du centre (hors du coffre)."""
    out = []
    for a in range(0, 360, 45):
        out.append((math.floor(CENTRE_X + 13 * math.cos(math.radians(a))), SOL + 1, math.floor(CENTRE_Z + 13 * math.sin(math.radians(a)))))
    for a in (45, 135, 225, 315):
        out.append((math.floor(CENTRE_X + 6 * math.cos(math.radians(a))), SOL + 1, math.floor(CENTRE_Z + 6 * math.sin(math.radians(a)))))
    return tuple(out)


POINTS = points()


def mur(x, y, z):
    h = h01(x, y, z, 7)
    return S("mossy_stone_bricks") if h < 0.35 else S("cracked_stone_bricks") if h < 0.5 else S("stone_bricks")


def construire():
    """{(x, y, z): bloc} de la porte, du couloir et de la salle ronde ; et les barrieres de la porte."""
    blocs, barrieres = {}, []
    pil = piliers()
    xs = range(math.floor(CENTRE_X) - RAYON - 4, math.ceil(PORTE[0]) + 6)
    zs = range(math.floor(PORTE[1]) - 6, math.ceil(CENTRE_Z) + RAYON + 4)
    for x in xs:
        for z in zs:
            t, s = axe(x, z)
            r = rayon(x, z)
            salle_int, salle_mur = r <= RAYON + 0.5, RAYON + 0.5 < r <= RAYON + 2
            ouverture = abs(s) <= DEMI_LARGEUR and -2.6 <= t < 2.5
            couloir_int = abs(s) <= DEMI_LARGEUR and 2.5 <= t <= COULOIR_FIN
            couloir_mur = DEMI_LARGEUR < abs(s) <= DEMI_LARGEUR + 1.4 and 2.5 <= t <= COULOIR_FIN
            if salle_int:
                pilier = any(math.hypot(x + 0.5 - px, z + 0.5 - pz) <= 1.7 for px, pz in pil)
                centre = r <= 2.2
                blocs[(x, SOL, z)] = S("chiseled_stone_bricks") if centre else (S("moss_block") if h01(x, 0, z, 3) < 0.12 else mur(x, SOL, z))
                for y in range(SOL + 1, Y_TOIT_SALLE):
                    blocs[(x, y, z)] = mur(x, y, z) if pilier else AIR
                if not pilier and y and h01(x, 1, z, 5) < 0.04 and r > 3:
                    blocs[(x, Y_TOIT_SALLE - 1, z)] = S("hanging_roots")
                lampe = (x - CENTRE[0]) % 5 == 0 and (z - CENTRE[2]) % 5 == 0 and not pilier
                blocs[(x, Y_TOIT_SALLE, z)] = S("shroomlight") if lampe else mur(x, Y_TOIT_SALLE, z)
            elif couloir_int or ouverture:
                if t >= 0.5:                                    # sous la porte, cote salle 1, le sol reste tel quel (lanterne)
                    blocs[(x, SOL, z)] = mur(x, SOL, z)
                for y in range(SOL + 1, SOL + 1 + HAUTEUR_PORTE):
                    blocs[(x, y, z)] = AIR
                if couloir_int:
                    lampe = abs(s) < 0.8 and round(t) % 4 == 0
                    blocs[(x, Y_TOIT_COULOIR, z)] = S("shroomlight") if lampe else mur(x, Y_TOIT_COULOIR, z)
                if abs(t) <= 1.0:
                    barrieres += [(x, y, z) for y in range(SOL + 1, SOL + 1 + HAUTEUR_PORTE)]
            elif salle_mur:
                for y in range(SOL, Y_TOIT_SALLE + 1):
                    blocs[(x, y, z)] = mur(x, y, z)
            elif couloir_mur:
                for y in range(SOL, Y_TOIT_COULOIR + 1):
                    blocs[(x, y, z)] = mur(x, y, z)
    return blocs, sorted(barrieres)


BLOCS, BARRIERES = construire()
DECALAGE = tuple(min(p[i] for p in BLOCS) for i in range(3))


def boite():
    xs = [p[0] for p in BLOCS]
    zs = [p[2] for p in BLOCS]
    return min(xs), min(zs), max(xs), max(zs)


def fonctions():
    cx, cy, cz = CENTRE
    x0, y0, z0 = DECALAGE
    bx0, bz0, bx1, bz1 = boite()
    px, pz = PORTE
    f = {}
    porte = (f"summon donjon:porte_donjon {px:.2f} {SOL + 1} {pz:.2f} {{Tags:[\"porte4\",\"suspendu_porte\"],Rotation:[-135.0f,0f],Couleur:3,"
             f"Largeur:{2 * DEMI_LARGEUR:.1f}f,Hauteur:{HAUTEUR_PORTE:.1f}f}}")
    f["suspendu_sv_charger"] = ["# [claude-build] La salle verte n'est pas encore posee : on charge ses chunks (la pose suit des qu'ils le sont).",
                                f"forceload add {bx0} {bz0} {bx1} {bz1}",
                                "scoreboard players set #verte2 suspendu 1"]
    f["suspendu_sv_pose"] = ["# [claude-build] Pose, une seule fois, de la 4e porte (verte), de son couloir et de la salle ronde des vagues.",
                             f"place template atelier:suspendu_salle_verte {x0} {y0} {z0}",
                             "function atelier:suspendu_p4_barrieres",
                             "kill @e[type=donjon:porte_donjon,tag=porte4]",
                             porte,
                             f"forceload remove {bx0} {bz0} {bx1} {bz1}",
                             "scoreboard players set #verte2 suspendu 2"]
    f["suspendu_p4_barrieres"] = ["# [claude-build] Les barrieres invisibles de la porte verte (fermee)."] + \
                                 [f"setblock {x} {y} {z} minecraft:barrier" for x, y, z in BARRIERES]
    bxs, bys, bzs = zip(*BARRIERES)
    f["suspendu_ouvrir_p4"] = ["# [claude-build] Ouvre la porte 4 (verte) avec la cle verte : la dalle monte, les barrieres s'en vont.",
                               "clear @s donjon:cle_verte 1",
                               "scoreboard players set #p4 suspendu 1",
                               "execute as @e[type=donjon:porte_donjon,tag=porte4] run data merge entity @s {Ouverte:1b}",
                               f"fill {min(bxs)} {min(bys)} {min(bzs)} {max(bxs)} {max(bys)} {max(bzs)} minecraft:air replace minecraft:barrier",
                               f"playsound minecraft:block.piston.extend master @a {px:.1f} {SOL + 3} {pz:.1f} 3 0.4",
                               f"schedule function atelier:suspendu_p4_glisse 2t",
                               'tellraw @a {"text":"La porte verte se lève.","color":"gray"}']
    f["suspendu_p4_glisse"] = ["# [claude-build] La dalle de la porte verte monte : le bruit de la pierre qui racle.",
                               f"playsound minecraft:block.grindstone.use master @a {px:.1f} {SOL + 3} {pz:.1f} 2 0.5",
                               "schedule function atelier:suspendu_p4_fin 38t"]
    f["suspendu_p4_fin"] = ["# [claude-build] La dalle de la porte verte a disparu dans le linteau.",
                            f"playsound minecraft:block.anvil.land master @a {px:.1f} {SOL + 3} {pz:.1f} 2 0.5"]
    for n, (jeunes, sentinelles, archers) in enumerate(VAGUES, start=1):
        types = []
        for i in range(max(jeunes, sentinelles, archers)):
            types += [t for t, k in (("jeune_rodeur", jeunes), ("sentinelle_racines", sentinelles), ("archer_ecorce", archers)) if i < k]
        lignes = [f"# [claude-build] Vague {n} sur 3 de la salle verte : {len(types)} monstres (summon apres execute : le doubleur ne les touche pas)."]
        for i, t in enumerate(types):
            x, y, z = POINTS[i % len(POINTS)]
            lignes.append(f'execute positioned {x}.5 {y} {z}.5 run summon donjon:{t} ~ ~ ~ {{Tags:["suspendu_sv"],PersistenceRequired:1b}}')
        lignes += [f"execute positioned {x}.5 {y} {z}.5 run particle minecraft:large_smoke ~ ~0.5 ~ 0.4 0.4 0.4 0.02 15" for x, y, z in POINTS]
        lignes += [f"execute positioned {cx} {cy} {cz} run playsound minecraft:entity.wolf.howl master @a[distance=..40] ~ ~ ~ 2 0.6",
                   f"bossbar set {BARRE} max {len(types)}",
                   "scoreboard players set #vpret suspendu 1"]
        f[f"suspendu_sv_vague_{n}"] = lignes
    titre = f"execute positioned {cx} {cy} {cz} run title @a[distance=..30]"
    f["suspendu_sv_debut"] = ["# [claude-build] Un joueur entre dans la salle ronde : les vagues commencent (une seule fois).",
                              "scoreboard players set #sv suspendu 1",
                              "scoreboard players set #vague suspendu 0",
                              f"{titre} times 10 50 20",
                              f'{titre} subtitle {{"text":"Trois vagues","color":"gray"}}',
                              f'{titre} title {{"text":"La meute des racines","color":"red"}}',
                              f"bossbar remove {BARRE}",
                              f'bossbar add {BARRE} ""',
                              f"bossbar set {BARRE} color red",
                              f"bossbar set {BARRE} style notched_10",
                              f"bossbar set {BARRE} value 0",
                              "function atelier:suspendu_sv_suivante"]
    f["suspendu_sv_suivante"] = [
        "# [claude-build] La salle est videe (ou le combat commence) : la vague suivante s'annonce puis arrive ; apres la 3e, la cle jaune.",
        "scoreboard players add #vague suspendu 1",
        "scoreboard players set #vpret suspendu 0",
        *[f'execute if score #vague suspendu matches {n} positioned {cx} {cy} {cz} run title @a[distance=..30] actionbar {{"text":"Vague {n} sur 3","color":"gold"}}'
          for n in (1, 2, 3)],
        *[f"execute if score #vague suspendu matches {n} run schedule function atelier:suspendu_sv_vague_{n} {DELAI_VAGUE}t" for n in (1, 2, 3)],
        f"execute if score #vague suspendu matches 1..3 positioned {cx} {cy} {cz} run playsound minecraft:entity.ravager.roar master @a[distance=..40] ~ ~ ~ 1 1.8",
        "execute if score #vague suspendu matches 4 run function atelier:suspendu_sv_fin"]
    f["suspendu_sv_fin"] = [
        "# [claude-build] Les 3 vagues sont vaincues : le coffre de la cle jaune apparait au centre (on repart d'une case vide).",
        "scoreboard players set #sv suspendu 2",
        f"setblock {cx} {cy} {cz} minecraft:air",
        f"setblock {cx} {cy} {cz} " + """minecraft:chest[facing=north]{Items:[{Slot:13b,id:"donjon:cle_jaune",count:1,components:{"minecraft:lore":['"Ouvre la porte jaune"']}}]}""",
        f"execute positioned {cx} {cy} {cz} run particle minecraft:happy_villager ~0.5 ~0.5 ~0.5 0.4 0.4 0.4 0.1 30",
        f"execute positioned {cx} {cy} {cz} run playsound minecraft:entity.player.levelup master @a[distance=..40] ~ ~ ~ 1 1",
        f'{titre} title {{"text":"La meute est vaincue","color":"gold"}}',
        f"bossbar remove {BARRE}"]
    f["suspendu_sv_tick"] = [
        "# [claude-build] Chaque tick : pose de la salle verte (une fois), porte verte, vagues.",
        "execute unless score #verte2 suspendu matches 1.. run function atelier:suspendu_sv_charger",
        f"execute if score #verte2 suspendu matches 1 if loaded {bx0} {SOL} {bz0} if loaded {bx1} {SOL} {bz0} if loaded {bx0} {SOL} {bz1} "
        f"if loaded {bx1} {SOL} {bz1} run function atelier:suspendu_sv_pose",
        f"execute if score #p4 suspendu matches 0 positioned {px} {SOL + 2} {pz} as @a[gamemode=!spectator,distance=..5] "
        "if items entity @s weapon.mainhand donjon:cle_verte run function atelier:suspendu_ouvrir_p4",
        f"execute if score #sv suspendu matches 0 positioned {cx} {cy} {cz} if entity @a[gamemode=!spectator,distance=..{RAYON - 2}] "
        "run function atelier:suspendu_sv_debut",
        f"execute if score #sv suspendu matches 1 if score #vpret suspendu matches 1 unless entity @e[tag=suspendu_sv] positioned {cx} {cy} {cz} "
        f"if entity @a[gamemode=!spectator,distance=..{RAYON + 2}] run function atelier:suspendu_sv_suivante",
        "execute if score #sv suspendu matches 1 store result score #vreste suspendu if entity @e[tag=suspendu_sv]",
        # la barre en haut : la vague et les monstres restants (les noms a score se calculent a chaque mise a jour)
        f"execute if score #sv suspendu matches 1 store result bossbar {BARRE} value run scoreboard players get #vreste suspendu",
        f"execute if score #sv suspendu matches 1 if score #vpret suspendu matches 1 run bossbar set {BARRE} name "
        '[{"text":"Vague ","color":"red"},{"score":{"name":"#vague","objective":"suspendu"}},{"text":" sur 3 — "},'
        '{"score":{"name":"#vreste","objective":"suspendu"}},{"text":" monstres restants"}]',
        f"execute if score #sv suspendu matches 1 if score #vpret suspendu matches 0 run bossbar set {BARRE} name "
        '[{"text":"La vague ","color":"red"},{"score":{"name":"#vague","objective":"suspendu"}},{"text":" arrive…"}]',
        f"execute if score #sv suspendu matches 1 positioned {cx} {cy} {cz} run bossbar set {BARRE} players @a[distance=..{RAYON + 6}]",
        "execute if score #sv suspendu matches 1 if score #vreste suspendu matches 1..3 run effect give @e[tag=suspendu_sv] minecraft:glowing 2 0 true",
        f"execute if score #sv suspendu matches 1 positioned {cx} {cy} {cz} as @e[tag=suspendu_sv,distance={RAYON + 3}..] run tp @s {cx} {cy} {cz}"]
    f["suspendu_sv_reset"] = [
        "# [claude-build] Remise a zero de la salle verte : monstres et coffre retires, porte verte refermee, cle verte reprise.",
        "kill @e[tag=suspendu_sv]",
        f"bossbar remove {BARRE}",
        "scoreboard players set #sv suspendu 0",
        "scoreboard players set #vague suspendu 0",
        "scoreboard players set #vpret suspendu 0",
        "scoreboard players set #p4 suspendu 0",
        *[f"schedule clear atelier:suspendu_sv_vague_{n}" for n in (1, 2, 3)],
        "schedule clear atelier:suspendu_p4_glisse",
        "schedule clear atelier:suspendu_p4_fin",
        f"setblock {cx} {cy} {cz} minecraft:air",
        "clear @a donjon:cle_verte",
        "execute if score #verte2 suspendu matches 2 run kill @e[type=donjon:porte_donjon,tag=porte4]",
        f"execute if score #verte2 suspendu matches 2 run {porte}",
        "execute if score #verte2 suspendu matches 2 run function atelier:suspendu_p4_barrieres"]
    return {nom: "\n".join(lignes) + "\n" for nom, lignes in f.items()}


BOSS_DEBUT = """# [claude-build] Un joueur s'approche du mini-boss de la grande salle : le Rodeur des Racines sort de la mousse (une seule fois). Sa vie et ses degats se reglent dans la config du mod donjon (rodeur*).
scoreboard players set #s4 suspendu 1
summon donjon:rodeur -30 -26 -30 {Tags:["suspendu_ss1m"],PersistenceRequired:1b,CustomName:'{"text":"Rôdeur des Racines","color":"red"}',CustomNameVisible:1b}
execute positioned -30 -26 -30 run title @a[distance=..60] times 10 50 20
execute positioned -30 -26 -30 run title @a[distance=..60] subtitle {"text":"Le coffre du grappin apparaîtra sur l'estrade","color":"gray"}
execute positioned -30 -26 -30 run title @a[distance=..60] title {"text":"Vainquez le Rôdeur des Racines","color":"red"}
execute positioned -30 -26 -30 run playsound minecraft:entity.ravager.roar master @a[distance=..60] ~ ~ ~ 2 1.4
"""


def retirer_tag(pack, tag_nom, fonction):
    chemin = pack / f"data/minecraft/tags/function/{tag_nom}.json"
    tag = json.loads(chemin.read_text(encoding="utf-8"))
    if fonction in tag["values"]:
        tag["values"].remove(fonction)
        chemin.write_text(json.dumps(tag, indent=2) + "\n", encoding="utf-8")


def main():
    pack = Path(sys.argv[1])
    dossier = pack / "data/atelier/function"
    assert (dossier / "suspendu_reset.mcfunction").exists(), f"pas de datapack du Donjon Suspendu dans {pack}"
    # le Rodeur redevient seul : on retire les vagues qu'une version precedente avait mises dans sa salle
    for nom in ANCIENS:
        (dossier / f"{nom}.mcfunction").unlink(missing_ok=True)
    retirer_tag(pack, "tick", "atelier:suspendu_ss1_vagues_tick")
    reset = dossier / "suspendu_reset.mcfunction"
    reset.write_text(reset.read_text(encoding="utf-8").replace("function atelier:suspendu_ss1_vagues_reset\n", ""), encoding="utf-8")
    (dossier / "suspendu_ss1_boss_debut.mcfunction").write_text(BOSS_DEBUT, encoding="utf-8")
    # l'enigme musicale donne la cle verte
    fin = dossier / "suspendu_mus_fin.mcfunction"
    texte = fin.read_text(encoding="utf-8").replace('"donjon:cle_jaune"', '"donjon:cle_verte"').replace("Ouvre la porte jaune", "Ouvre la porte verte")
    assert '"donjon:cle_verte"' in texte, "l'enigme musicale ne donne pas la cle verte : la base du donjon est trop ancienne"
    fin.write_text(texte, encoding="utf-8")
    decalage = ecrire_structure(BLOCS, pack / "data/atelier/structure/suspendu_salle_verte.nbt")
    assert decalage == DECALAGE
    for nom, texte in fonctions().items():
        (dossier / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")
    remplacer_bloc(reset, MARQUE, FIN, ["function atelier:suspendu_sv_reset"])
    brancher_tag(pack, "tick", "atelier:suspendu_sv_tick")
    print(f"salle verte : centre {CENTRE}, porte {PORTE}, {len(BLOCS)} blocs, {len(BARRIERES)} barrieres")


if __name__ == "__main__":
    main()
