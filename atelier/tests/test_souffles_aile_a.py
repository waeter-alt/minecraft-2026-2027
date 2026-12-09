# [claude-build]
"""La Tour des Souffles, version 5, aile A (couloir de droite, salle des Travers, Perchoir, penne d'azur et sa lampe) : la forme des salles, les
vols simules sur les blocs poses (avec et sans le bon courant), le parcours, la logique du datapack, sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_aile_a
"""
import math
import re
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import donjon_souffles as ds  # noqa: E402
import souffles_aile_a as aa  # noqa: E402
import souffles_etage1 as e1  # noqa: E402
import souffles_explications as ex  # noqa: E402
import souffles_vol as sv  # noqa: E402
import verif_souffles as verif  # noqa: E402
from suspendu_outils import AIR  # noqa: E402
from test_souffles import BLOCS, F, INFOS, PARTS, images, lignes, nom, rien_devant  # noqa: E402

VIDES = ("minecraft:air", "minecraft:light")
SENS = {"south": (0, 1), "north": (0, -1), "east": (1, 0), "west": (-1, 0)}
TRANSPARENTS = sv.TRAVERSABLES


def vide(c):
    return nom(c) in VIDES


def solide(c):
    return c in BLOCS and BLOCS[c][0].split(":", 1)[1] not in TRANSPARENTS


def travers(c1=True, c2="east"):
    liste = []
    if c1:
        liste.append((aa.COURANT_1["boite"], SENS[aa.COURANT_1["sens"]], 2))
    if c2:
        liste.append((aa.COURANT_2["boite"], SENS[c2], 2))
    return liste


def vole(monde, depart, lacet, vitesse=0.2, pilote=None):
    a = math.radians(lacet)
    v = (-math.sin(a) * vitesse, -0.1, math.cos(a) * vitesse)
    fin, trace = sv.vol(monde, depart, v, pilote or (lambda t, p, monte: (lacet, 0.0, 1)))
    return fin, trace[-1][1], len(trace)


def sur(boite, p, y):
    x0, x1, z0, z1 = boite
    return fin_pose(p, y) and x0 - 0.01 <= p[0] <= x1 + 1.01 and z0 - 0.01 <= p[2] <= z1 + 1.01


def fin_pose(p, y):
    return abs(p[1] - y) < 0.01


class TestFormeDeLaSalleDesTravers(unittest.TestCase):
    def test_la_levre_le_perchoir_12_et_le_perchoir_13_font_10_puis_9_blocs_de_chute(self):
        self.assertEqual(aa.Y_LEVRE - aa.Y12, 10)
        self.assertEqual(aa.Y12 - aa.Y13, 9)
        for boite, y in ((aa.LEVRE, aa.Y_LEVRE), (aa.PERCHOIR_12, aa.Y12), (aa.PERCHOIR_13, aa.Y13)):
            x0, x1, z0, z1 = boite
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    self.assertTrue(solide((x, y, z)), (x, y, z))
                    self.assertTrue(vide((x, y + 1, z)) or nom((x, y + 1, z)).startswith(("donjon:", "minecraft:chest")), (x, y + 1, z))

    def test_le_premier_vide_fait_30_blocs_et_rien_ne_gene_le_vol_sauf_le_mur_de_roche(self):
        a, b = aa.VIDE_1
        self.assertEqual(b - a + 1, 30)
        self.assertEqual(aa.LEVRE[1] + 1, a)
        self.assertEqual(aa.PERCHOIR_12[0] - 1, b)
        mx0, mx1, mz0, mz1 = aa.MUR_1
        for x in range(a, b + 1):
            for z in range(aa.HALL_A[2], aa.HALL_A[3] + 1):
                for y in range(aa.Y12 + 2, aa.HAUT_A):
                    mur = mx0 <= x <= mx1 and mz0 <= z <= mz1
                    self.assertEqual(solide((x, y, z)), mur, (x, y, z))

    def test_le_mur_de_roche_barre_toute_la_route_de_la_levre_et_laisse_passer_au_sud(self):
        mx0, mx1, mz0, mz1 = aa.MUR_1
        self.assertEqual(mz0, aa.HALL_A[2])                                     # il part du mur du nord
        self.assertEqual(mz1 - mz0 + 1, 11)
        self.assertGreater(mz0, aa.HALL_A[2] - 1)
        for z in range(aa.LEVRE[2], aa.LEVRE[3] + 1):
            self.assertLessEqual(z, mz1, "chaque point de depart de la levre est face au mur")
        for y in range(aa.FOND + 1, aa.HAUT_A):
            self.assertTrue(solide((mx0, y, mz0)) and solide((mx1, y, mz1)), y)
        for y in range(aa.FOND + 1, aa.HAUT_A):
            self.assertFalse(solide((mx0, y, mz1 + 1)), y)

    def test_le_second_vide_fait_28_blocs_et_rien_ne_gene_le_vol(self):
        z0, z1 = aa.HALL_B[2], aa.HALL_B[3]
        self.assertEqual(z1 - z0 + 1, 28)
        self.assertEqual(aa.PERCHOIR_12[3] + 1, z0)
        self.assertEqual(aa.PERCHOIR_13[2], z1 + 1)
        for x in range(aa.HALL_B[0], aa.HALL_B[1] + 1):
            for z in range(z0, z1 + 1):
                for y in range(aa.Y13 + 2, aa.HAUT_B):
                    self.assertFalse(solide((x, y, z)), (x, y, z))

    def test_la_roche_a_l_est_du_perchoir_13_est_pleine_du_sol_au_plafond(self):
        x0, x1, z0, z1 = aa.ROCHE_SE
        self.assertEqual(x0, aa.PERCHOIR_13[1] + 1)
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                for y in range(aa.Y13, aa.HAUT_B):
                    self.assertTrue(solide((x, y, z)), (x, y, z))

    def test_la_porte_de_cuivre_ouvre_sur_la_levre_au_niveau_des_pieds(self):
        (bas, haut) = INFOS["aile_a"]["porte"]["cases"]
        self.assertEqual(nom(bas), "minecraft:iron_door")
        self.assertEqual(nom(haut), "minecraft:iron_door")
        self.assertEqual(bas, (aa.LEVRE[0] - 1, aa.Y_LEVRE + 1, e1.ZC_DROITE))
        for dy in (0, 1, 2):
            self.assertTrue(vide((aa.LEVRE[0], aa.Y_LEVRE + 1 + dy, e1.ZC_DROITE)), dy)

    def test_aucune_salle_n_a_de_ciel_ouvert_un_fantome_y_brulerait(self):
        """Un monstre qui brule au soleil (le fantome) ne doit voir le ciel d'aucune case ou il peut voler."""
        zones = [(aa.HALL_A, aa.Y12 + 2), (aa.HALL_B, aa.Y13 + 2), (aa.PERCHOIR_13, aa.Y13 + 1)]
        for (x0, x1, z0, z1), y in zones:
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    self.assertTrue(any(solide((x, yy, z)) for yy in range(y, 70)), (x, z))
        tx0, tx1 = aa.TUNNEL_X
        for x in range(tx0, tx1 + 1):
            for z in range(aa.TUNNEL_Z[0], aa.TUNNEL_Z[1] + 1):
                self.assertTrue(solide((x, aa.Y13 + 5, z)), (x, z))

    def test_l_aile_a_n_ecrase_rien_des_autres_parties_de_la_tour(self):
        autres = {}
        for cle, part in PARTS.items():
            if cle not in ("souffles_aile_a", "souffles_retouches"):
                autres.update(part)
        ecrases = [p for p, b in PARTS["souffles_aile_a"].items() if p in autres and autres[p] != AIR and autres[p] != b]
        self.assertEqual(ecrases, [])

    def test_les_garde_corps_de_l_arcade_du_puits_devant_la_porte_de_retour_sont_retires(self):
        tx0 = aa.TUNNEL_X[0]
        for x in range(tx0 - 4, tx0):
            for z in range(aa.TUNNEL_Z[0], aa.TUNNEL_Z[1] + 1):
                self.assertNotEqual(nom((x, aa.Y13 + 1, z)), "donjon:garde_corps", (x, z))


class TestLumiereDeLAileA(unittest.TestCase):
    def test_les_endroits_ou_l_on_se_tient_sont_eclaires_cinq_au_moins(self):
        cases_vues = []
        for boite, y in ((aa.LEVRE, aa.Y_LEVRE), (aa.PERCHOIR_12, aa.Y12), (aa.PERCHOIR_13, aa.Y13)):
            x0, x1, z0, z1 = boite
            cases_vues += [(x, y + 1, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)]
        tx0, tx1 = aa.TUNNEL_X
        cases_vues += [(x, aa.Y13 + 1, z) for x in range(tx0, tx1 + 1) for z in range(aa.TUNNEL_Z[0], aa.TUNNEL_Z[1] + 1)]
        cases_vues = [c for c in cases_vues if nom(c) in VIDES]
        sombres = verif.sombres(BLOCS, cases_vues)
        self.assertEqual(sombres, [], sombres[:10])


class TestLesVolsDeLAileA(unittest.TestCase):
    def test_le_couloir_de_droite_se_traverse_en_montant_dans_le_ruban_puis_en_planant_jusqu_a_la_rive(self):
        monde = sv.Monde(BLOCS, [e1.COURANT_DROITE["boite"]], [])
        zc = e1.ZC_DROITE + 0.5
        rive = (e1.RIVE[0], e1.RIVE[1], e1.ZC_DROITE - 1, e1.ZC_DROITE + 1)

        def pilote(haut):
            return lambda t, p, monte: (-90.0, 0.0, 0 if (monte and p[1] < haut) else 1)       # dans le ruban, on lache Avancer : on monte

        for haut in (41.0, 43.0):
            for x, y, v in ((17.5, 36.5, 0.2), (17.5, 35.5, 0.2), (17.5, 36.5, 0.0), (18.5, 36.0, 0.3)):
                fin, trace = sv.vol(monde, (x, y, zc), (v, -0.1, 0.0), pilote(haut))
                self.assertEqual(fin, "pose", (haut, x, y, v))
                self.assertTrue(sur(rive, trace[-1][1], e1.PIEDS + 3), (haut, x, y, v, trace[-1]))
                self.assertLessEqual(len(trace), sv.ENDURANCE * 0.8, (haut, x, y, v, len(trace)))

    def test_sans_le_ruban_d_air_la_traversee_du_couloir_de_droite_est_impossible(self):
        monde = sv.Monde(BLOCS, [], [])
        zc = e1.ZC_DROITE + 0.5
        for y in (36.5, 38.0):
            fin, trace = sv.vol(monde, (17.5, y, zc), (0.2, -0.1, 0.0), lambda t, p, monte: (-90.0, 0.0, 1))
            self.assertFalse(fin == "pose" and trace[-1][1][1] > e1.PIEDS + 2, (y, fin, trace[-1]))

    def test_le_ruban_du_couloir_de_droite_descend_assez_bas_pour_prendre_qui_plane_sous_le_sol(self):
        x0, y0, z0, x1, y1, z1 = e1.COURANT_DROITE["boite"]
        self.assertLessEqual(y0, e1.PIEDS - 8)
        self.assertGreaterEqual(y1, e1.HAUT_DROITE - 1)

    def test_le_premier_vol_pose_sur_le_perchoir_12_grace_au_courant_de_travers_depuis_toute_la_levre(self):
        monde = sv.Monde(BLOCS, [], travers(c1=True))
        for z in (-55.5, -53.5, -51.5, -50.3):
            for y, v in ((39.0, 0.2), (38.0, 0.2), (39.0, 0.0)):
                fin, arrive, ticks = vole(monde, (aa.LEVRE[1] + 1.5, y, z), -90, v)
                self.assertEqual(fin, "pose", (z, y, v, arrive))
                self.assertTrue(sur(aa.PERCHOIR_12, arrive, aa.Y12 + 1), (z, y, v, arrive))
                self.assertLessEqual(ticks, sv.ENDURANCE * 0.8, (z, y, v, ticks))

    def test_sans_le_courant_de_travers_le_mur_arrete_le_premier_vol_tout_droit(self):
        monde = sv.Monde(BLOCS, [], travers(c1=False))
        for z in (-55.5, -53.5, -51.5, -50.3):
            fin, arrive, ticks = vole(monde, (aa.LEVRE[1] + 1.5, 39.0, z), -90)
            self.assertFalse(sur(aa.PERCHOIR_12, arrive, aa.Y12 + 1), (z, fin, arrive))

    def test_le_second_vol_pose_sur_le_perchoir_13_quand_le_courant_a_ete_retourne_vers_l_ouest(self):
        monde = sv.Monde(BLOCS, [], travers(c2="west"))
        x0, x1, _, _ = aa.PERCHOIR_12
        for x in (x0 + 0.5, x0 + 3.5, x1 - 1.5, x1 + 0.5):
            for y, v in ((29.0, 0.2), (28.0, 0.2), (29.0, 0.0)):
                fin, arrive, ticks = vole(monde, (x, y, aa.PERCHOIR_12[3] + 1.5), 0, v)
                self.assertEqual(fin, "pose", (x, y, v, arrive))
                self.assertTrue(sur(aa.PERCHOIR_13, arrive, aa.Y13 + 1), (x, y, v, arrive))
                self.assertGreater(arrive[0], aa.PERCHOIR_13[0] + 1.5, (x, y, v, arrive))          # pas contre le mur de l'ouest
                self.assertLessEqual(ticks, sv.ENDURANCE * 0.8, (x, y, v, ticks))

    def test_le_second_vol_rate_tant_que_le_courant_pousse_vers_l_est(self):
        monde = sv.Monde(BLOCS, [], travers(c2="east"))
        x0, x1, _, _ = aa.PERCHOIR_12
        for x in (x0 + 0.5, x0 + 3.5, x1 - 1.5, x1 + 0.5):
            fin, arrive, ticks = vole(monde, (x, 29.0, aa.PERCHOIR_12[3] + 1.5), 0)
            self.assertFalse(sur(aa.PERCHOIR_13, arrive, aa.Y13 + 1), (x, fin, arrive))


def txt(p):
    return ds.txt(p)


def zone(boite):
    """Le selecteur d'une boite (x0, y0, z0, x1, y1, z1), tel que le jeu le lit."""
    x0, y0, z0, x1, y1, z1 = boite
    c = ds.monde((x0, y0, z0))
    return f"x={c[0]},y={c[1]},z={c[2]},dx={x1 - x0},dy={y1 - y0},dz={z1 - z0}"


def toutes_les_lignes():
    return "\n".join(F.values())


class TestLogiqueDeLAileA(unittest.TestCase):
    def test_le_ruban_du_couloir_de_droite_se_leve_avec_la_premiere_paravoile_et_se_couche_a_la_remise_a_zero(self):
        # la voile ne s'obtient qu'apres le Seraphin (5/12) ; le ruban verifie quand meme sa defaite
        self.assertIn("execute if score #droite souffles matches 0 if score #parav souffles matches 1.. if score #boss souffles matches 2 "
                      "run function atelier:souffles_droite_on",
                      lignes("souffles_tick"))
        x0, y0, z0, x1, y1, z1 = e1.COURANT_DROITE["boite"]
        boite = f"{txt((x0, y0, z0))} {txt((x1, y1, z1))}"
        temoin = txt(e1.COURANT_DROITE["temoin"])
        on = lignes("souffles_droite_on")
        self.assertIn(f"fill {boite} donjon:courant_air[facing=up,force=2] replace minecraft:air", on)
        self.assertIn(f"setblock {temoin} donjon:manche_a_air[facing=east,force=2]", on)
        self.assertIn("scoreboard players set #droite souffles 1", on)
        off = lignes("souffles_droite_off")
        self.assertIn(f"fill {boite} minecraft:air replace donjon:courant_air", off)
        self.assertIn(f"setblock {temoin} donjon:manche_a_air[facing=east,force=0]", off)
        self.assertIn("scoreboard players set #droite souffles 0", off)
        self.assertIn("function atelier:souffles_droite_off", lignes("souffles_reset"))

    def test_la_porte_de_cuivre_s_ouvre_pour_de_bon_des_qu_on_se_tient_sur_la_rive(self):
        bas, haut = INFOS["aile_a"]["porte"]["cases"]
        regle = next(l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_porte_cuivre"))
        self.assertTrue(regle.startswith("execute if score #cuivre souffles matches 0 if entity @a["), regle)
        self.assertIn(zone(INFOS["aile_a"]["porte"]["rive"]), regle)
        self.assertIn("gamemode=!spectator", regle)
        ouvre = lignes("souffles_porte_cuivre")
        self.assertIn("scoreboard players set #cuivre souffles 1", ouvre)
        poses = [l for l in ouvre if l.startswith("setblock")]
        self.assertEqual(poses[:2], [f"setblock {txt(haut)} minecraft:air", f"setblock {txt(bas)} minecraft:air"])   # on retire les deux moities, le haut d'abord
        self.assertEqual(poses[2], f"setblock {txt(bas)} minecraft:iron_door[facing=west,half=lower,hinge=left,open=true,powered=false]")
        self.assertEqual(poses[3], f"setblock {txt(haut)} minecraft:iron_door[facing=west,half=upper,hinge=left,open=true,powered=false]")
        self.assertIn("function atelier:souffles_expl_porte_cuivre", ouvre)
        self.assertIn("execute if score #etape souffles matches 0..16 run scoreboard players set #etape souffles 17", ouvre)
        reset = lignes("souffles_reset")
        self.assertIn(f"setblock {txt(bas)} minecraft:iron_door[facing=west,half=lower,hinge=left,open=false,powered=false]", reset)
        self.assertIn(f"setblock {txt(haut)} minecraft:iron_door[facing=west,half=upper,hinge=left,open=false,powered=false]", reset)

    def test_un_seul_fantome_apparait_la_premiere_fois_qu_on_entre_dans_la_salle_des_travers(self):
        regle = next(l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_salle12_atteinte"))
        self.assertTrue(regle.startswith("execute if score #salle12 souffles matches 0 if entity @a["), regle)
        self.assertIn(zone(INFOS["aile_a"]["salle12"]["zone"]), regle)
        corps = lignes("souffles_salle12_atteinte")
        fantomes = [l for l in corps if "summon minecraft:phantom" in l]
        self.assertEqual(len(fantomes), 2)                                     # doubles (Luca, 9/12)
        self.assertTrue(fantomes[0].startswith("summon minecraft:phantom " + " ".join(str(v) for v in ds.monde(aa.FANTOME))), fantomes[0])
        self.assertIn('Tags:["souffles_mob","souffles_fantome"]', fantomes[0])
        self.assertIn("PersistenceRequired:1b", fantomes[0])
        self.assertIn("scoreboard players set #salle12 souffles 1", corps)
        self.assertIn("function atelier:souffles_expl_travers", corps)
        self.assertIn("kill @e[tag=souffles_mob]", lignes("souffles_reset"))                  # la remise a zero retire aussi le fantome

    def test_le_levier_girouette_retourne_le_second_courant_et_sa_manche(self):
        c = INFOS["aile_a"]["courants"][1]
        x0, y0, z0, x1, y1, z1 = c["boite"]
        boite = f"{txt((x0, y0, z0))} {txt((x1, y1, z1))}"
        for fonction, sens, vers in (("souffles_travb_sens", c["sens"], 0), ("souffles_travb_autre", c["autre"], 1)):
            corps = lignes(fonction)
            self.assertIn(f"scoreboard players set #travb souffles {vers}", corps)
            self.assertLess(corps.index(f"fill {boite} minecraft:air replace donjon:courant_air"),
                            corps.index(f"fill {boite} donjon:courant_air[facing={sens},force=2] replace minecraft:air"))
            self.assertIn(f"setblock {txt(c['temoin'])} donjon:manche_a_air[facing={sens},force=2]", corps)
        levier = INFOS["aile_a"]["levier"]
        lev = lambda v: f"block {txt(levier)} donjon:levier_girouette[powered={v}]"                  # noqa: E731
        tick = lignes("souffles_tick")
        self.assertIn(f"execute if score #travb souffles matches 0 if {lev('true')} run function atelier:souffles_travb_autre", tick)
        self.assertIn(f"execute if score #travb souffles matches 1 if {lev('false')} run function atelier:souffles_travb_sens", tick)
        reset = lignes("souffles_reset")
        self.assertIn(f"setblock {txt(levier)} donjon:levier_girouette[face=floor,facing=north,powered=false]", reset)
        self.assertIn("function atelier:souffles_travb_sens", reset)

    def test_le_premier_courant_de_travers_souffle_des_la_remise_a_zero(self):
        c = INFOS["aile_a"]["courants"][0]
        x0, y0, z0, x1, y1, z1 = c["boite"]
        corps = lignes("souffles_trava_on")
        self.assertIn(f"fill {txt((x0, y0, z0))} {txt((x1, y1, z1))} donjon:courant_air[facing={c['sens']},force=2] replace minecraft:air", corps)
        self.assertIn(f"setblock {txt(c['temoin'])} donjon:manche_a_air[facing={c['sens']},force=2]", corps)
        self.assertIn("function atelier:souffles_trava_on", lignes("souffles_reset"))

    def test_prendre_la_penne_allume_la_seule_lampe_d_azur_et_lance_la_cinematique(self):
        px, py, pz = INFOS["aile_a"]["perchoir13"]["piedestal"]
        regle = next(l for l in lignes("souffles_tick") if l.endswith("run function atelier:souffles_penne_a"))
        self.assertTrue(regle.startswith("execute if score #pennea souffles matches 0 if score #perch13 souffles matches 1 "
                                         "if score #t cine matches 0 positioned "), regle)                 # la penne n'existe qu'une fois arrive au Perchoir
        self.assertIn(" ".join(str(v) for v in ds.monde((px + 0.5, py + 0.0, pz + 0.5))), regle)
        self.assertIn("distance=..2.5", regle)
        self.assertIn("gamemode=!spectator", regle)
        corps = lignes("souffles_penne_a")
        self.assertIn("scoreboard players set #pennea souffles 1", corps)
        self.assertIn("kill @e[type=minecraft:item_display,tag=souffles_penne]", corps)
        self.assertIn("function atelier:souffles_expl_penne_azur", corps)
        self.assertIn("execute if score #etape souffles matches 0..18 run scoreboard players set #etape souffles 19", corps)
        self.assertIn("scoreboard players operation #libre cine = #t cine", corps)
        self.assertIn("execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_penne_a", corps)
        self.assertIn("execute unless score #libre cine matches 0 run function atelier:souffles_lampe_azur_allume", corps)
        lampes = INFOS["aile_a"]["lampes"]
        allume = lignes("souffles_lampe_azur_allume")
        self.assertIn(f"setblock {txt(lampes['azur']['verre'])} minecraft:light_blue_stained_glass", allume)
        self.assertIn(f"setblock {txt(lampes['azur']['fond'])} minecraft:sea_lantern", allume)
        for autre in ("cuivre", "orage"):                                                      # les deux autres lampes restent eteintes
            for cle in ("verre", "fond"):
                self.assertFalse([l for l in allume if txt(lampes[autre][cle]) in l], (autre, cle))
        reset = lignes("souffles_reset")
        self.assertIn(f"setblock {txt(lampes['azur']['verre'])} minecraft:gray_stained_glass", reset)
        self.assertIn(f"setblock {txt(lampes['azur']['fond'])} minecraft:black_concrete", reset)

    def test_la_penne_est_un_objet_flottant_pose_a_l_arrivee_et_retire_a_la_remise_a_zero(self):
        # posee quand le joueur arrive (la salle est alors chargee : un `summon` dans un morceau de monde decharge echouerait en silence)
        px, py, pz = INFOS["aile_a"]["perchoir13"]["piedestal"]
        arrivee = lignes("souffles_perchoir13_atteint")
        pose = [l for l in arrivee if "summon minecraft:item_display" in l and "souffles_penne" in l]
        self.assertEqual(len(pose), 1, pose)
        self.assertIn('item:{id:"minecraft:feather"', pose[0])
        self.assertTrue(pose[0].startswith("summon minecraft:item_display " + " ".join(str(v) for v in ds.monde((px + 0.5, py + 1.6, pz + 0.5)))), pose[0])
        self.assertLess(arrivee.index("kill @e[type=minecraft:item_display,tag=souffles_penne]"), arrivee.index(pose[0]))   # une seule, jamais deux
        reset = lignes("souffles_reset")
        self.assertIn("kill @e[type=minecraft:item_display,tag=souffles_penne]", reset)
        self.assertFalse([l for l in reset if "summon" in l and "souffles_penne" in l])
        self.assertIn("scoreboard players set #perch13 souffles 1", arrivee)
        self.assertIn("function atelier:souffles_expl_perchoir", arrivee)
        self.assertIn("execute if score #etape souffles matches 0..17 run scoreboard players set #etape souffles 18", arrivee)

    def test_la_cinematique_de_la_penne_allume_la_lampe_en_son_milieu_et_la_montre(self):
        quand = [l for l in lignes("souffles_cine_penne_a") if l.endswith("run function atelier:souffles_lampe_azur_allume")]
        self.assertEqual(len(quand), 1, quand)
        t = int(re.search(r"#t cine matches (\d+) run", quand[0]).group(1))
        self.assertTrue(40 <= t <= 120, t)                                                        # une fois la penne prise et la camera en route, pas a la fin
        self.assertIn("summon minecraft:item_display", F["souffles_cine_debut_penne_a"])             # la camera : jamais un armor stand
        self.assertNotIn("armor_stand", toutes_les_lignes())

    def test_la_camera_de_la_penne_traverse_l_air_du_puits_et_voit_la_lampe_sans_rien_devant(self):
        libres = ("minecraft:air", "minecraft:light", "donjon:nuage", "donjon:lierre_rideau", "donjon:cerisier_grappe", "donjon:racines_pendantes")
        vues = images("penne_a")
        self.assertGreater(len(vues), 60)
        self.assertEqual(({round(v[3]) for v in vues}, {round(v[4]) for v in vues}) and (len({round(v[3]) for v in vues}), len({round(v[4]) for v in vues})), (1, 1))
        lampe = INFOS["aile_a"]["lampes"]["azur"]["verre"]
        but = (lampe[0] + 0.5, lampe[1] + 0.5, lampe[2] + 0.5)
        for x, y, z, lacet, _ in vues:
            self.assertIn(nom((math.floor(x), math.floor(y), math.floor(z))), libres, (x, y, z))
            self.assertTrue(rien_devant((x, y, z), but, lampe), (x, y, z))
            self.assertLess(abs(lacet), 170)
        self.assertLess(math.dist(vues[-1][:3], but), 9)                                    # on finit assez pres pour la voir briller
        self.assertGreater(math.dist(vues[0][:3], but), 12)                                 # on la decouvre de plus loin

    def test_les_nouveaux_perchoirs_sont_des_points_de_rattrapage_et_de_reapparition(self):
        for cle in ("travers_levre", "perchoir_12", "perchoir_13"):
            self.assertIn(cle, INFOS["plateformes"])
        cles = list(INFOS["plateformes"])
        for cle in ("perchoir_12", "perchoir_13"):
            self.assertIn(f"execute if score @s souffles_perche matches {cles.index(cle) + 1} run tp @s", F["souffles_rattrape"])
        arrivee = F["souffles_arrivee"]
        for etape, cle in ((17, "travers_levre"), (18, "perchoir_13")):
            x, y, z, lacet = INFOS["plateformes"][cle]["perche"]
            point = " ".join(str(int(v // 1)) for v in ds.monde((x, y, z)))
            self.assertIn(f"execute if score #etape souffles matches {etape}.. run spawnpoint @s {point} {lacet}", arrivee)

    def test_les_cloches_de_rappel_de_l_aile_sont_sur_le_modele_des_autres_etages(self):
        for p in INFOS["aile_a"]["rappels"]:
            self.assertEqual(nom(p), "donjon:bouton_carillon")
            self.assertIn(f"execute if block {txt(p)} donjon:bouton_carillon[powered=true] positioned {txt(p)} "
                          "as @a[distance=..4,gamemode=!spectator] run function atelier:souffles_rappel_haut", lignes("souffles_tick"))

    def test_la_penne_ne_donne_aucun_objet_et_le_chat_reste_vide(self):
        for fonction in ("souffles_penne_a", "souffles_lampe_azur_allume", "souffles_porte_cuivre", "souffles_salle12_atteinte"):
            for l in lignes(fonction):
                self.assertNotRegex(l, r"(^|run )(give|tellraw|say|msg|tell) ", (fonction, l))

    def test_les_objectifs_et_les_lieux_de_l_aile_a_existent(self):
        self.assertGreaterEqual(len(ex.ETAPES), 20)
        for cle in ("droite", "porte_cuivre", "travers", "perchoir", "penne_azur"):
            self.assertIn(cle, ex.LIEUX)
            self.assertIn(f"souffles_expl_{cle}", F)
        for fonction, cle in (("souffles_droite_atteint", "droite"), ("souffles_porte_cuivre", "porte_cuivre"), ("souffles_salle12_atteinte", "travers"),
                              ("souffles_perchoir13_atteint", "perchoir"), ("souffles_penne_a", "penne_azur")):
            self.assertIn(f"function atelier:souffles_expl_{cle}", lignes(fonction), fonction)

    def test_les_compteurs_de_l_aile_sont_remis_a_zero_avec_le_reste(self):
        reset = lignes("souffles_reset")
        for c in ("droite", "cuivre", "salle12", "travb", "perch13", "pennea"):
            self.assertIn(f"scoreboard players set #{c} souffles 0", reset, c)


if __name__ == "__main__":
    unittest.main()
