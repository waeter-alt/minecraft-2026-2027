# [claude-build]
"""Les fonctions et la geometrie des actes I et II du Donjon de la Station (donjon_station.py, station_acte1.py, station_cine.py). Le parcours (a pied, au grappin, la lumiere) : verif_station.py."""
import copy
import math
import re
import sys
import unittest
from pathlib import Path

import nbtlib

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import capture_retouches_station as capture  # noqa: E402
import donjon_station as ds  # noqa: E402
import station_acte1 as a1  # noqa: E402
import station_retouches  # noqa: E402
import station_logique as sl  # noqa: E402
import station_secteurs as s2  # noqa: E402
import suspendu_cine as sc  # noqa: E402
from test_suspendu_cine import PARTICULES_1_21_1  # noqa: E402

BLOCS, INFOS = a1.construire()
F = ds.fonctions(INFOS, {n: (0, 0, 0) for n in ("station_cuve", "station_hall") + s2.ORDRE})
PARTS, INFOS2 = s2.construire()
TOUT = s2.tout()


def lignes(nom):
    return [ligne for ligne in F[nom].splitlines() if ligne and not ligne.startswith("#")]


class TestFonctions(unittest.TestCase):
    def test_toutes_les_fonctions_appelees_existent(self):
        for nom, texte in F.items():
            for m in re.finditer(r"function atelier:([a-z_0-9]+)", texte):
                self.assertIn(m.group(1), F, nom)

    def test_les_particules_existent_dans_le_jeu(self):
        for nom, texte in F.items():
            for m in re.finditer(r"particle minecraft:([a-z_]+)", texte):
                self.assertIn(m.group(1), PARTICULES_1_21_1 | {"block"}, nom)          # « block » n'a pas de fichier de particule, mais existe

    def test_les_noms_de_fonction_sont_valides(self):
        for nom in F:
            self.assertRegex(nom, r"^[a-z0-9_]+$")                # une majuscule fait refuser la fonction

    def test_aucun_fill_ne_depasse_la_limite_du_jeu(self):
        for nom, texte in F.items():
            for m in re.finditer(r"fill (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) ", texte):
                a = [int(v) for v in m.groups()]
                self.assertLessEqual((abs(a[3] - a[0]) + 1) * (abs(a[4] - a[1]) + 1) * (abs(a[5] - a[2]) + 1), 32768, nom)

    def test_la_valve_du_bassin_ne_depend_plus_de_l_embuscade_mais_un_coffre_apparait(self):
        tick = lignes("station_tick")
        valve2 = [ligne for ligne in tick if "station_volant_2" in ligne]
        self.assertEqual(len(valve2), 1)
        self.assertNotIn("#emb", valve2[0])                                              # les trois valves s'ouvrent sans contrainte
        self.assertNotIn("station_volant_2_refus", F)
        fin = F["station_embuscade_fin"]
        self.assertIn("set #emb station 2", fin)
        x, y, z = INFOS["coffre_piscine"]
        self.assertIn(f"setblock {ds.txt((x, y, z))} donjon:coffre_station[", fin)           # tous les monstres vaincus : un coffre apparait dans la piscine
        self.assertIn(f"setblock {ds.txt((x, y, z))} minecraft:air", F["station_reset"])
        self.assertEqual(BLOCS[(x, y, z)][0], "minecraft:air")                           # la piscine est vide
        emb = F["station_embuscade"]
        self.assertEqual(emb.count("summon donjon:baigneur_noye"), 8)                                # les baigneurs noyes de la refonte (10/12)
        for p in INFOS["embuscade"]:
            self.assertEqual(BLOCS[p], a1.AIR, p)

    def test_trois_valves_allument_trois_voyants_puis_ouvrent_la_porte_du_vestiaire(self):
        for k in (1, 2, 3):
            self.assertIn(f"run function atelier:station_volant_{k}", "\n".join(lignes("station_tick")))
            self.assertIn(f"summon minecraft:marker", F[f"station_volant_{k}"])             # le trait de lumiere part de la valve
            self.assertIn(f'Tags:["station_trait_{k}"]', F[f"station_volant_{k}"])
            self.assertIn("run function atelier:station_trait_fin_" + str(k), F[f"station_trait_{k}"])
            fin = F[f"station_trait_fin_{k}"]
            self.assertIn("scoreboard players add #temoins station 1", fin)
            self.assertIn("lit=true", fin)
            self.assertIn("matches 3 run function atelier:station_vestiaire_ouvrir", fin)
        self.assertIn("Ouverte set value 1b", F["station_vestiaire_ouvrir"])
        self.assertIn("station_porte_vestiaire", F["station_vestiaire_ouvrir"])
        self.assertIn("replace minecraft:barrier", F["station_vestiaire_barriere"])

    def test_les_voyants_sont_au_dessus_de_la_porte_du_vestiaire(self):
        porte = INFOS["portes"]["vestiaire"]
        for (x, y, z) in INFOS["temoins_sas"]:
            self.assertGreater(y, a1.SOL + 5)                                               # au dessus du linteau (la porte fait 5 de haut)
            self.assertLessEqual(abs(x - porte["x"]), 2)
            self.assertTrue(porte["z"] - porte["largeur"] / 2 <= z + 0.5 <= porte["z"] + porte["largeur"] / 2)

    def test_la_cape_est_dans_une_cabine_orange_et_le_levier_du_sas_apparait_quand_on_la_prend(self):
        x, y, z = INFOS["casier"]
        self.assertEqual(dict(BLOCS[(x, y, z)][1])["couleur"], "orange")
        self.assertEqual(dict(BLOCS[(x, y + 1, z)][1])["half"], "upper")
        reset = F["station_reset"]
        self.assertIn(f"setblock {ds.txt((x, y, z))} donjon:casier[facing=north,couleur=orange]{{Items:[{{Slot:13b,id:\"{ds.CAPE}\"", reset)
        oranges = {(px, pz) for (px, py, pz), b in BLOCS.items() if b[0] == "donjon:casier" and dict(b[1])["couleur"] == "orange" and dict(b[1])["half"] == "lower"}
        self.assertGreater(len(oranges), 3)                                                 # une cabine orange parmi plusieurs
        tick = "\n".join(lignes("station_tick"))
        self.assertIn(f"unless data block {ds.txt((x, y, z))} Items[{{id:\"{ds.CAPE}\"}}] run function atelier:station_cape_prise", tick)
        self.assertIn("if score #vest station matches 1 if score #cape station matches 0", tick)      # on ne regarde le casier que si quelqu'un est entre au Vestiaire
        lv = INFOS["levier_sas"]
        self.assertEqual(BLOCS[lv], a1.AIR)                                                 # la case du levier est libre tant que la cape n'est pas prise
        self.assertIn(f"setblock {ds.txt(lv)} donjon:levier_station[", F["station_cape_prise"])
        self.assertIn(f"if block {ds.txt(lv)} donjon:levier_station[powered=true] run function atelier:station_levier_sas", tick)
        self.assertNotIn(BLOCS[(lv[0] + 1, lv[1], lv[2])][0], ("minecraft:air", "minecraft:water"))                # un levier au mur (face=wall, facing=west) tient au mur est
        t = F["station_levier_sas"]
        self.assertIn("matches 0 run function atelier:station_cine_debut_sas", t)
        self.assertIn("unless score #libre cine matches 0 run function atelier:station_sas_ouvrir", t)
        self.assertNotIn("cabines orange", F["station_vestiaire_entree"])                    # plus de message : la scene « cape » montre le casier (refonte, 10/12)

    def test_les_portes_du_vestiaire_et_du_sas_sont_des_cloisons_a_barriere(self):
        for nom, cases in (("sas", INFOS["vanne_sas"]), ("vestiaire", INFOS["porte_vestiaire"])):
            p = INFOS["portes"][nom]
            self.assertTrue(all(BLOCS[c][0] == "minecraft:barrier" for c in cases), nom)
            self.assertIn(f"summon donjon:porte_station", F["station_reset"])
            self.assertIn(f"station_porte_{nom}", F["station_reset"])
            self.assertEqual(p["hauteur"], 5)
        self.assertEqual(len(INFOS["vanne_sas"]), 7 * 5)
        self.assertIn("Ouverte set value 1b", F["station_sas_ouvrir"])
        self.assertIn("replace minecraft:barrier", F["station_sas_barriere"])
        self.assertIn("minecraft:barrier", F["station_reset"])
        self.assertIn("replace minecraft:air", F["station_eau_40"])
        tout = "\n".join(F.values())
        self.assertNotIn("minecraft:iron_bars", tout)                                       # plus aucune grille vanilla dans les portes

    def test_la_mise_en_eau_remplit_chaque_couche_une_fois(self):
        cine = F["station_cine_eau"]
        for y in range(a1.FOND_CUVE + 1, a1.NIVEAUX["haut"] + 1):
            self.assertEqual(cine.count(f"run function atelier:station_eau_{y}\n"), 1, y)
            self.assertIn(f"function atelier:station_eau_{y}", F["station_eau_tout"])
        self.assertNotIn(f"station_eau_{a1.NIVEAUX['haut'] + 1}", F)

    def test_l_eau_ne_remplace_que_l_interieur_de_la_cuve(self):
        for (xa, xb, z) in INFOS["cuve"]["rangees"]:
            for x in (xa, xb):
                self.assertLess(math.hypot(x + 0.5 - a1.CUVE[0], z + 0.5 - a1.CUVE[1]), a1.R_CUVE + 1)

    def test_la_camera_monte_au_dessus_de_l_eau_sans_tourner(self):
        cam, vise = ds.scene_eau(INFOS)
        images = sc.images(cam, vise, ds.DUREE_EAU)
        surface = a1.FOND_CUVE
        couches = {ds.tick_couche(y): y for y in range(a1.FOND_CUVE + 1, a1.NIVEAUX["haut"] + 1)}
        for t, (x, y, z, yaw, pitch) in enumerate(images, start=1):
            surface = max(surface, couches.get(t, surface))
            self.assertGreater(y, surface + 1, t)
            self.assertLess(math.hypot(x - a1.CUVE[0], z - a1.CUVE[1]), a1.R_CUVE - 2)
            self.assertAlmostEqual(yaw, images[0][3], places=3)
            self.assertAlmostEqual(pitch, images[0][4], places=3)

    def test_les_cinematiques_finissent_et_rendent_les_joueurs(self):
        cadre = F["station_cine_cadre"]
        self.assertIn(f"matches {ds.DUREE_EAU + 2}.. run function atelier:station_cine_fin", cadre)
        self.assertIn(f"matches {ds.DUREE_SAS + 2}.. run function atelier:station_cine_fin", cadre)
        self.assertIn("station_cine_retour_joueur", F["station_cine_fin"])
        self.assertIn("function atelier:station_cine_fin", F["station_reset"])

    def test_la_pose_finit_par_la_remise_a_zero(self):
        etapes = sorted((nom for nom in F if nom.startswith("station_pose_2")), key=lambda n: int(n.split("_")[-1]) if n != "station_pose_2" else 0)
        self.assertIn("function atelier:station_reset", F[etapes[-1]])
        self.assertIn("place template atelier:station_hall", "".join(F[n] for n in etapes))
        self.assertIn("place template atelier:station_cuve", "".join(F[n] for n in etapes))


class TestGeometrie(unittest.TestCase):
    def test_les_temoins_sont_dans_les_murs(self):
        for p in INFOS["temoins_sas"] + INFOS["temoins_pompes"]:
            self.assertEqual(BLOCS[p][0], "minecraft:waxed_copper_bulb", p)

    def test_les_valves_de_la_piscine_sont_des_blocs_3d(self):
        for k, p in INFOS["leviers"].items():
            self.assertEqual(BLOCS[p][0], "donjon:valve_station", p)
            self.assertNotIn(BLOCS[(p[0], p[1] - 1, p[2])][0], ("minecraft:air", "minecraft:water"), p)
            self.assertIn(f"if block {ds.txt(p)} donjon:valve_station[tournee=true] run function atelier:station_volant_{k}", F["station_tick"])
            self.assertIn(f"setblock {ds.txt(p)} donjon:valve_station[couleur=", F["station_reset"])

    def test_les_ancrages_sont_poses(self):
        for (nom, x, y, z) in INFOS["ancrages"]:
            self.assertEqual(BLOCS[(x, y, z)][0], "donjon:ancrage", nom)

    def test_l_escalier_a_vingt_quatre_marches(self):
        self.assertEqual(len({(y, z) for (_, y, z) in INFOS["marches"]}), a1.NB_MARCHES)

    def test_la_coupure_entre_les_deux_structures_ne_coupe_pas_la_cuve(self):
        self.assertTrue(all(z < ds.Z_COUPURE for (_, _, z) in INFOS["cuve"]["rangees"]))


class TestSuite(unittest.TestCase):
    """Le Drain, les secteurs, la Cheminee, le Reservoir (station_secteurs.py, station_logique.py)."""

    def test_toutes_les_variables_sont_initialisees(self):
        for v in sl.VARIABLES:
            self.assertIn(f"unless score {v} station matches", F["station_charger"])
            self.assertIn(f"scoreboard players set {v} station 0", F["station_reset"] + F["station_ecluses_fermer"])

    def test_la_cuve_reste_seche_avant_la_mise_en_eau(self):
        for (xa, xb, z) in INFOS["cuve"]["rangees"]:
            for x in (xa, (xa + xb) // 2, xb):
                for y in (31, 40, 60):
                    self.assertNotEqual(TOUT.get((x, y, z), ("minecraft:air", ()))[0], "minecraft:water", (x, y, z))

    def test_une_pompe_baisse_la_cuve_d_un_cran(self):
        pf = F["station_pompe_faite"]
        self.assertIn("matches 1 if score #libre cine matches 0 run function atelier:station_cine_debut_median", pf)
        self.assertIn("matches 2 if score #libre cine matches 0 run function atelier:station_cine_debut_bas", pf)
        self.assertIn("matches 3 if score #libre cine matches 0 run function atelier:station_cine_debut_vanne_d", pf)
        for nom in ("station_pompe_a", "station_pompe_b", "station_pompe_c"):
            self.assertIn("function atelier:station_pompe_faite", F[nom])
        self.assertIn(f"set #niv station {a1.NIVEAUX['median']}", F["station_baisse_median"])
        self.assertIn(f"set #niv station {a1.NIVEAUX['bas']}", F["station_baisse_bas"])
        for y in range(a1.NIVEAUX["bas"] + 1, a1.NIVEAUX["haut"] + 1):
            self.assertEqual(F["station_cine_median"].count(f"station_vide_{y}\n") + F["station_cine_bas"].count(f"station_vide_{y}\n"), 1, y)

    def test_les_bouches_s_ouvrent_pour_de_bon_quand_la_cuve_est_pleine(self):
        self.assertIn("function atelier:station_bouches_ouvrir", F["station_eau_tout"])
        self.assertIn("function atelier:station_bouches_ouvrir", F["station_cine_eau"])
        for s_, e in INFOS2["ecluses"].items():
            for p in e["externe"] + e["interne"]:
                self.assertIn(f"setblock {ds.txt(p)} minecraft:water", F["station_bouches_ouvrir"])
        self.assertNotIn("station_ecluses_fermer", F["station_pompe_faite"])          # baisser la Cuve ne rescelle rien
        self.assertIn("function atelier:station_ecluses_fermer", F["station_reset"])

    def test_le_toboggan_descend_du_sommet_au_bassin(self):
        r0, r1 = a1.TOBOGGAN["r"]
        anneau = [p for p, b in BLOCS.items() if r0 <= math.hypot(p[0] + 0.5 - a1.TOUR[0], p[2] + 0.5 - a1.TOUR[1]) < r1]
        self.assertFalse([p for p in anneau if BLOCS[p][0] == "minecraft:water"])                     # sans eau (demande de Luca)
        sols = {p[1] for p in anneau if BLOCS[p][0] in ("minecraft:light_blue_concrete", "minecraft:white_concrete") and BLOCS.get((p[0], p[1] + 1, p[2])) == ("minecraft:air", ())}
        self.assertIn(a1.TOBOGGAN["haut"], sols)
        self.assertIn(a1.FOND50, sols)                                                                  # la derniere marche est au niveau du fond du bassin
        self.assertGreaterEqual(a1.SOMMET_TOUR - a1.TOBOGGAN["haut"], 3)                                 # on saute dans la goulotte, on ne la remonte pas jusqu'au sommet

    def test_les_courants_sont_des_blocs_visibles_et_doux_pas_des_teleportations(self):
        self.assertFalse([ligne for ligne in F["station_tick"].splitlines() if " run tp @s ~" in ligne])        # plus de teleportation par tick : ca saccadait
        self.assertEqual(len(INFOS2["courants"]), 2)
        for c in INFOS2["courants"]:
            self.assertGreater(c["cases"], 100, c)
        coll = INFOS2["courants"][0]
        self.assertEqual((coll["sens"], coll["vitesse"]), ("west", 5))                                         # le collecteur de la Chaufferie : 0,5 bloc par tick vers l'ouest
        x0, x1, y0, y1, z0, z1 = coll["boite"]
        eau = [p for p, b in PARTS["station_b"].items() if x0 <= p[0] <= x1 and y0 <= p[1] <= y1 and z0 <= p[2] <= z1 and b[0] == "minecraft:water"]
        self.assertFalse(eau)                                                                                  # toute l'eau du collecteur est dans un bloc courant
        for p, b in PARTS["station_b"].items():
            if b[0] == "donjon:courant_station":
                self.assertEqual(dict(b[1])["waterlogged"], "true")

    def test_les_echelles_tiennent(self):
        dos = {"north": (0, 0, 1), "south": (0, 0, -1), "east": (-1, 0, 0), "west": (1, 0, 0)}
        for p, b in TOUT.items():
            if b[0] == "minecraft:ladder":
                d = dos[dict(b[1])["facing"]]
                q = (p[0] + d[0], p[1], p[2] + d[2])
                appui = TOUT.get(q, ("minecraft:stone", ()))[0]
                self.assertNotIn(appui, ("minecraft:air", "minecraft:water", "minecraft:ladder"), (p, q))

    def test_chaque_pompe_a_sa_valve_3d_au_bon_endroit(self):
        for cle, sect in (("pA", "a"), ("pB", "b"), ("pC", "c")):
            p = INFOS2[sect]["volant_pos"]
            self.assertEqual(TOUT[p][0], "donjon:valve_station", (cle, p))                  # une valve posee dans la roche ne se voit pas (bug du 18/11)
            self.assertNotIn(TOUT.get((p[0], p[1] - 1, p[2]), ("minecraft:water",))[0], ("minecraft:water", "minecraft:air"), (cle, p))
            self.assertIn(f"if block {ds.txt(p)} donjon:valve_station[tournee=true] run function atelier:station_pompe_{cle[1].lower()}", F["station_tick"])
            self.assertIn(f"setblock {ds.txt(p)} donjon:valve_station[couleur=", F["station_reset"])
        self.assertNotIn("InUse", "\n".join(F.values()))                                    # plus aucun volant Create

    def test_les_panneaux_n_ont_pas_d_apostrophe_qui_casse_la_fonction(self):
        import re
        for ligne in lignes("station_panneaux"):
            m = re.search(r"messages:\[(.*)\]\}", ligne)
            self.assertIsNotNone(m, ligne)
            libres = len(re.findall(r"(?<!\\)'", m.group(1)))
            self.assertEqual(libres, 8, ligne)                   # 4 chaines entre apostrophes ; une apostrophe non echappee fait refuser toute la fonction (bug du 18/11)

    def test_la_vanne_d_se_leve_rangee_par_rangee_en_cinematique(self):
        cine = F["station_cine_vanne_d"]
        rangs = sorted({p[1] for p in INFOS2["d"]["vanne_d"]})
        for y in rangs:
            self.assertIn(f"run function atelier:station_vanne_d_rang_{y}\n", cine)
        cases = [p for y in rangs for p in INFOS2["d"]["vanne_d"] if p[1] == y]
        self.assertEqual(len(cases), len(INFOS2["d"]["vanne_d"]))
        self.assertIn("function atelier:station_vanne_d_ouverte", cine)
        self.assertNotIn("yellow", F["station_objectif"])

    def test_le_boss_est_dans_une_fonction_a_part(self):
        for nom, texte in F.items():
            if "summon donjon:leviathan" in texte:
                self.assertEqual(nom, "station_boss_apparition")
        self.assertIn("unless entity @e[tag=station_boss] run function atelier:station_boss_vaincu", F["station_tick"])

    def test_la_bonde_est_scellee_jusqu_au_levier_general(self):
        for p in INFOS2["d"]["bonde"]:
            self.assertEqual(TOUT[p][0], "minecraft:waxed_copper_grate")
        for p in INFOS2["d"]["puits_bonde"]:
            self.assertNotIn(TOUT.get(p, ("minecraft:stone", ()))[0], ("minecraft:air", "minecraft:water"))
        self.assertIn("minecraft:magma_block", F["station_bonde_ouvrir"])
        self.assertIn("function atelier:station_cine_debut_bonde", F["station_levier_general"])
        self.assertIn("function atelier:station_bonde_ouvrir", F["station_cine_bonde"])
        self.assertNotIn("bonde est ouverte", F["station_levier_general"] + F["station_bonde_ouvrir"])


if __name__ == "__main__":
    unittest.main()


class TestVannesEtBarrages(unittest.TestCase):
    """Plus aucune porte en grille de bloc vanilla : les vannes et les barrages sont des blocs du mod (donjon:vanne_station, donjon:planche_station)."""

    def test_les_portes_ne_sont_plus_des_barreaux(self):
        gardes_corps = {p for p, b in TOUT.items() if b[0] == "minecraft:iron_bars"}
        portes = set(INFOS["bouches"]["A"] + INFOS["bouches"]["B"] + INFOS["bouches"]["C"] + INFOS["bouches"]["D"] + INFOS["vanne_sas"])
        for nom in ("A", "B", "C"):
            portes |= set(INFOS2["ecluses"][nom]["interne"])
        portes |= set(INFOS2["b"]["vanne_colonne"] + INFOS2["b"]["vanne_sortie"] + INFOS2["c"]["grille_salle"] + INFOS2["d"]["vanne_d"] + INFOS2["d"]["porte_poste"] + INFOS2["r"]["exutoire"])
        for cases in INFOS2["b"]["jets"].values():
            portes |= set(cases)
        self.assertFalse(portes & gardes_corps)
        for p in portes - set(INFOS["vanne_sas"]):
            self.assertEqual(TOUT[p][0], "donjon:vanne_station", p)

    def test_les_vannes_sont_dans_le_bon_plan(self):
        for p in INFOS2["ecluses"]["A"]["interne"]:
            self.assertEqual(dict(TOUT[p][1])["axis"], "z")                               # x constant : le plan est le long de z
        for p in INFOS2["ecluses"]["C"]["interne"]:
            self.assertEqual(dict(TOUT[p][1])["axis"], "x")
        for p in INFOS2["b"]["vanne_colonne"]:
            self.assertEqual(dict(TOUT[p][1])["axis"], "y")                               # la grille de la colonne de bulles est a plat
        for p in INFOS2["r"]["exutoire"]:
            self.assertEqual(dict(TOUT[p][1])["axis"], "x")

    def test_la_remise_a_zero_repose_les_vannes_du_mod(self):
        reset = "\n".join(F.values())
        self.assertIn("donjon:vanne_station[axis=", reset)
        for p in INFOS2["ecluses"]["A"]["interne"][:3]:
            self.assertIn(f"setblock {ds.txt(p)} donjon:vanne_station[axis=z,east=false,north=false,south=false,waterlogged=true,west=false]", F["station_ecluses_fermer"])

    def test_la_salle_des_lits_est_un_slalom_ferme_par_des_planches(self):
        lits = INFOS2["salle_lits"]
        self.assertGreater(len(lits["planches"]), 300)
        ax0, ax1, az0, az1, ay0, ay1 = INFOS2["a"]["a3"]
        for (x0, x1, z0, z1) in s2.LITS:                                                   # les lits montent jusqu'au plafond : on ne passe plus par dessus
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    self.assertNotIn(PARTS["station_a"][(x, ay1, z)][0], ("minecraft:air", "minecraft:water"), (x, z))
        for p, axe in lits["planches"]:
            self.assertEqual(PARTS["station_a"][p][0], "donjon:planche_station")
        for (x, z0, z1) in __import__("station_salle_lits").BARRAGES:                       # un barrage dans chaque passage du slalom
            for z in range(z0, z1 + 1):
                self.assertEqual(PARTS["station_a"][(x, 65, z)][0], "donjon:planche_station", (x, z))
        for nom in ("gardiens_a3", "noyes_a3"):
            for p in INFOS2["a"][nom]:
                self.assertNotEqual(PARTS["station_a"].get(p, ("",))[0], "donjon:planche_station", p)

    def test_la_salle_du_scaphandrier_a_quatre_cristaux_et_quatre_colonnes(self):
        C = INFOS2["c"]
        self.assertEqual(len(set(C["rotor_cristaux"])), 4)
        for p in C["rotor_cristaux"]:
            self.assertEqual(TOUT[(p[0], p[1] - 1, p[2])][0], "minecraft:waxed_copper_grate", p)       # le cristal repose sur la grille du sol
            self.assertEqual(TOUT.get(p, ("minecraft:water",))[0], "minecraft:water", p)
        for (px, pz) in C["colonnes_rotor"]:
            self.assertEqual(PARTS["station_c"][(px, 70, pz)][0], "create:copper_casing")
        rot = F["station_rotor_monstres"]
        self.assertIn("minecraft:resistance", rot)                                                    # protege des l'apparition
        self.assertEqual(rot.count("summon donjon:cristal_marin"), 4)
        self.assertIn("minecraft:resistance", F["station_rotor_remplacer"])
        self.assertIn("unless entity @e[tag=station_rotor_cristal] run function atelier:station_rotor_vulnerable", F["station_tick"])
        self.assertIn("effect clear @e[tag=station_rotor] minecraft:resistance", F["station_rotor_vulnerable"])
        self.assertIn("kill @e[tag=station_rotor_cristal]", F["station_reset"])
        self.assertIn("scoreboard players set #rvn station 0", F["station_reset"])
        self.assertFalse([n for n in F if n.startswith("station_rotor_valve")])

    def test_les_turbines_sont_refaites_sans_engrenage_a_foncer_ni_bouchon_a_briser(self):
        C = INFOS2["c"]
        tout = "\n".join(F.values())
        self.assertNotIn("station_c_turbine", tout)
        self.assertNotIn("station_c_tartre", tout)
        self.assertNotIn("dripstone_block", "\n".join(F[n] for n in F if n.startswith("station_c") or n == "station_reset" and False))
        for k in (1, 2):                                                                    # les trous des grilles sont des trappes du mod, a plat
            for p in C["tartres"][k]:
                self.assertEqual(PARTS["station_c"][p][0], "donjon:vanne_station", p)
                self.assertEqual(dict(PARTS["station_c"][p][1])["axis"], "y", p)
        for v in C["valves1"]:
            self.assertEqual(PARTS["station_c"][v][0], "donjon:valve_station")
            self.assertNotIn(TOUT.get((v[0], v[1] - 1, v[2]), ("minecraft:water",))[0], ("minecraft:water", "minecraft:air"), v)
        self.assertIn("run function atelier:station_c_trappe_1", F["station_c_v1a"])
        self.assertIn("run function atelier:station_c_trappe_1", F["station_c_v1b"])
        self.assertIn("tournee=false", F["station_c_v1_retombe"])
        self.assertIn("station_c_trappe_2", F["station_c_boss_ouvrir"])
        for p in C["moteurs"].values():
            self.assertEqual(PARTS["station_c"][p][0], "create:creative_motor", p)           # les turbines tournent des le depart

    def test_les_deux_valves_des_turbines_laissent_cinq_secondes(self):
        for s_ in ("a", "b"):
            self.assertIn("scoreboard players set #c1t station 100\n", F[f"station_c_v1{s_}"])
            self.assertIn("retombe dans 5 s", F[f"station_c_v1{s_}"])

    def test_un_chrono_s_affiche_tant_qu_une_valve_des_turbines_attend(self):
        self.assertIn("bossbar add atelier:station_chrono ", F["station_charger"])
        self.assertIn("bossbar set atelier:station_chrono max 100\n", F["station_charger"])
        self.assertIn("bossbar set atelier:station_chrono visible false\n", F["station_charger"])
        tick = lignes("station_tick")
        appel = [l for l in tick if l.endswith("run function atelier:station_c_chrono")]
        self.assertEqual(len(appel), 1)
        self.assertIn("if score #g1 station matches 0 if score #c1t station matches 1.. ", appel[0])
        retire = next(l for l in tick if l.endswith("scoreboard players remove #c1t station 1"))
        self.assertLess(tick.index(retire), tick.index(appel[0]))
        chrono = F["station_c_chrono"]
        self.assertIn("store result bossbar atelier:station_chrono value run scoreboard players get #c1t station", chrono)
        self.assertIn("bossbar set atelier:station_chrono visible true", chrono)
        self.assertIn("run bossbar set atelier:station_chrono players @a[dx=", chrono)
        self.assertNotIn("station_chrono name", chrono)                                                # la barre seule, sans mots (refonte, tache 8)
        for t in (80, 60, 40, 20):                                                                    # un tic a chaque seconde
            self.assertTrue([l for l in lignes("station_c_chrono") if f"matches {t} " in l and "playsound" in l], t)

    def test_le_chrono_couvre_les_deux_valves(self):
        coin, dx, dy, dz = re.search(r"positioned (-?\d+ -?\d+ -?\d+) run bossbar set atelier:station_chrono players @a\[dx=(\d+),dy=(\d+),dz=(\d+)\]", F["station_c_chrono"]).groups()
        x0, y0, z0 = (int(v) for v in coin.split())
        for v in INFOS2["c"]["valves1"]:
            x, y, z = (int(c) for c in ds.txt(v).split())
            self.assertTrue(x0 <= x <= x0 + int(dx) and y0 <= y <= y0 + int(dy) and z0 <= z <= z0 + int(dz), v)

    def test_le_chrono_disparait_quand_c_est_fini(self):
        cache = "bossbar set atelier:station_chrono visible false"
        for nom in ("station_c_v1_retombe", "station_c_trappe_1", "station_reset"):
            self.assertIn(cache, F[nom], nom)
        self.assertNotIn(cache, F["station_c_trappe_2"])

    def verifier_les_coffres(self, salle, nombre, mort):
        """Les coffres qui apparaissent a la mort d'un boss : dans l'eau, poses sur un sol, retires par la remise a zero, jamais pris pour une retouche."""
        cases = INFOS2[salle]["coffres_boss"]
        self.assertEqual(len(set(cases)), nombre)
        retouches, dynamiques = station_retouches.charger(), capture.cases_dynamiques()
        for p in cases:
            x, y, z = p
            self.assertEqual(TOUT.get(p, ("absente",))[0], "minecraft:water", p)                       # de l'eau, pas un bloc de lumiere ni du decor
            self.assertNotIn(TOUT.get((x, y - 1, z), ("minecraft:water",))[0], ("minecraft:water", "minecraft:air", "minecraft:light"), p)
            self.assertNotIn(p, retouches)
            self.assertIn(p, dynamiques)
            for q in cases:
                self.assertTrue(p == q or abs(x - q[0]) + abs(z - q[2]) >= 2, (p, q))                     # chaque coffre se voit a part
            self.assertRegex(F[mort], rf"setblock {ds.txt(p)} donjon:coffre_station\[facing=(north|south|east|west),waterlogged=true\]\{{NeoForgeData:\{{butin:\"station\"\}}\}}\n")
            self.assertIn(f"setblock {ds.txt(p)} minecraft:water\n", F["station_reset"])
            self.assertEqual(sum(f"setblock {ds.txt(p)} donjon:coffre_station[" in t for n, t in F.items() if not n.startswith("station_coffre_")), 1)    # ils n'apparaissent qu'a la mort (hors conversion d'un vieux coffre)
        return cases

    def test_la_mort_du_scaphandrier_fait_apparaitre_trois_coffres(self):
        C = INFOS2["c"]
        for x, y, z in self.verifier_les_coffres("c", 3, "station_c_boss_mort"):
            self.assertEqual(y, C["grilles"][0] + 1)                                                    # sur la grille de sa salle
            self.assertLess(math.hypot(x - C["puits"][0], z - C["puits"][1]), C["rayon"] - 1)
            self.assertNotIn((x, y - 1, z), C["tartres"][1])                                            # pas sur la trappe

    def test_la_mort_du_leviathan_fait_apparaitre_six_coffres(self):
        R = INFOS2["r"]
        for x, y, z in self.verifier_les_coffres("r", 6, "station_boss_vaincu"):
            self.assertEqual(y, 1)                                                                      # au fond du Reservoir
            self.assertTrue(4 <= math.hypot(x - R["centre"][0], z - R["centre"][1]) <= 8, (x, z))        # autour du centre, hors de la colonne du tourbillon

    def test_le_leviathan_n_est_pas_compte_mort_quand_le_reservoir_est_vide_de_joueurs(self):
        ligne = [l for l in lignes("station_tick") if l.endswith("run function atelier:station_boss_vaincu")]
        self.assertEqual(len(ligne), 1)
        self.assertIn("if entity @a[dx=", ligne[0])                                                     # hors du Reservoir charge, le boss est introuvable sans etre mort
        self.assertLess(ligne[0].index("if entity @a["), ligne[0].index("unless entity @e[tag=station_boss]"))

    def test_chaque_plaque_lestee_est_une_seule_plaque_que_seul_le_lest_enfonce(self):
        for k, cases in enumerate(INFOS2["b"]["plaques"], start=1):
            self.assertEqual(len(cases), 1)
            x, y, z = cases[0]
            self.assertEqual(PARTS["station_b"][(x, y, z)], ("donjon:plaque_station", (("active", "false"), ("waterlogged", "true"))))
            self.assertNotIn(TOUT[(x, y - 1, z)][0], ("minecraft:water", "minecraft:air"))               # posee sur le sol
            ligne = [l for l in lignes("station_tick") if f"station_b_plaque_{k}" in l]
            self.assertEqual(len(ligne), 1)
            self.assertIn(f"if block {ds.txt((x, y, z))} donjon:plaque_station[active=true]", ligne[0])    # plus de detection d'un joueur debout : le mod decide (leste)
            self.assertIn(f"setblock {ds.txt((x, y, z))} donjon:plaque_station[active=false,waterlogged=true]", F["station_reset"])

    def test_plus_de_message_pour_le_levier(self):
        self.assertFalse([l for l in lignes("station_objectif") if "le levier qui est apparu" in l])      # la scene levier_sas le montre (refonte, 10/12)

    def test_la_mort_du_scaphandrier_se_voit_en_deux_plans(self):
        mort = F["station_c_boss_mort"]
        self.assertIn("scoreboard players set #sm station 1", mort)
        self.assertIn("schedule function atelier:station_c_boss_scene 40t", mort)
        self.assertNotIn("minecraft:water", mort)                                         # rien ne s'ouvre avant la camera
        self.assertIn("if score #sm station matches 0", [l for l in lignes("station_tick") if "station_c_boss_mort" in l][0])    # une seule fois
        self.assertIn("function atelier:station_cine_debut_scaph\n", F["station_c_boss_scene"])
        self.assertIn("run function atelier:station_c_trappe_2", F["station_cine_scaph"])
        self.assertIn("run function atelier:station_c_boss_suite", F["station_cine_scaph"])
        suite = F["station_c_boss_suite"]
        self.assertLess(suite.index("station_cine_fin"), suite.index("station_cine_debut_scaph_grille"))
        self.assertIn("run function atelier:station_c_grille_salle", F["station_cine_scaph_grille"])
        for p in INFOS2["c"]["grille_salle"]:
            self.assertIn(f"setblock {ds.txt(p)} minecraft:air", F["station_c_grille_salle"])
        self.assertIn("schedule clear atelier:station_c_boss_scene", F["station_reset"])

    def test_chaque_plaque_montre_ce_qu_elle_ouvre(self):
        for k in (1, 2, 3):
            self.assertIn(f"function atelier:station_cine_debut_plaque{k}", F[f"station_b_plaque_{k}"])
            self.assertNotIn("minecraft:water", F[f"station_b_plaque_{k}"])
            self.assertEqual(F[f"station_cine_plaque{k}"].count(f"function atelier:station_b_ouvrir_{k}\n"), 1)
            self.assertIn("minecraft:water", F[f"station_b_ouvrir_{k}"])

    def test_les_cameras_des_nouvelles_scenes_voient_leur_sujet(self):
        """A chaque image : la camera est dans le vide ou dans l'eau, et rien de plein ne la separe du sujet (qui est la derniere partie du trajet)."""
        libre = ("minecraft:air", "minecraft:water", "minecraft:light", "donjon:courant_station",
                 "minecraft:barrier")                     # invisible : celle de la porte du Vestiaire, qui se leve pendant la scene « cape »
        o = ds.ORIGINE
        for nom in ("plaque1", "plaque2", "plaque3", "scaph", "scaph_grille", "depart", "volant_1", "volant_2", "volant_3", "cape", "levier_sas",
                    "bouche_a", "bouche_b", "bouche_c", "valves_c", "pompe_1", "pompe_2", "pompe_3", "poste", "leviathan"):
            images = [l.split() for l in lignes(f"station_cine_{nom}") if " run tp @e[type=minecraft:item_display,tag=cine_cam] " in l]
            self.assertGreater(len(images), 60, nom)
            for mots in images:
                i = mots.index("tp") + 2
                x, y, z, yaw, pitch = (float(v) for v in mots[i:i + 5])
                x, y, z = x - o[0], y - o[1], z - o[2]
                dx = -math.sin(math.radians(yaw)) * math.cos(math.radians(pitch))
                dy = -math.sin(math.radians(pitch))
                dz = math.cos(math.radians(yaw)) * math.cos(math.radians(pitch))
                for n in range(0, 17):                                                      # 4 blocs devant la camera, par quarts de bloc
                    q = (math.floor(x + dx * n / 4), math.floor(y + dy * n / 4), math.floor(z + dz * n / 4))
                    self.assertIn(TOUT.get(q, ("roche",))[0], libre, (nom, mots[i - 5], q))

    def test_les_raccourcis_menent_de_chaque_pompe_a_la_cuve_et_restent_fermes_avant(self):
        libre = ("minecraft:air", "minecraft:water", "minecraft:light", "donjon:courant_station", "minecraft:brick_stairs", "minecraft:prismarine_brick_stairs", "minecraft:ladder")
        R = INFOS2["raccourcis"]
        voisins = lambda p: ((p[0] + 1, p[1], p[2]), (p[0] - 1, p[1], p[2]), (p[0], p[1] + 1, p[2]), (p[0], p[1] - 1, p[2]), (p[0], p[1], p[2] + 1), (p[0], p[1], p[2] - 1))
        for k, rc in R.items():
            salle, au_bord = rc["salle"], rc["cuve"]
            self.assertEqual(len(salle), 9, k)
            self.assertEqual(len(au_bord), 12, k)                                                    # 3 x 3 sur la paroi courbe, plus la colonne du coude
            for p in salle + au_bord:
                self.assertEqual(TOUT[p][0], "donjon:vanne_station", (k, p))
            depart = (13 - 2, 62, 34) if k == "A" else ((189, 59, 85) if k == "B" else (112, 86, 7))     # dans la salle de la pompe, devant la vanne
            self.assertIn(TOUT[depart][0], libre, (k, depart, TOUT[depart]))
            for ouvert in (False, True):
                passe = set(salle + au_bord) if ouvert else set()
                vus, file, arrive = {depart}, [depart], False
                boite_salle = set()
                while file and not arrive:
                    p = file.pop()
                    for q in voisins(p):
                        if q in vus:
                            continue
                        couloir = any(x0 <= q[0] <= x1 and y0 <= q[1] <= y1 and z0 <= q[2] <= z1 for x0, x1, y0, y1, z0, z1 in
                                      (s2.RACC_A if k == "A" else ((s2.RACC_B,) if k == "B" else s2.RACC_C)))
                        if BLOCS.get(q, ("",))[0] == "minecraft:air":                        # le vide de l'acte I : la Cuve ou la Coursive
                            arrive = True
                            break
                        if couloir and (q in passe or TOUT.get(q, ("roche",))[0] in libre):
                            vus.add(q)
                            file.append(q)
                self.assertEqual(arrive, ouvert, (k, ouvert, len(vus)))
            f = F[f"station_raccourci_{k.lower()}"]
            for p in salle + au_bord:
                self.assertIn(f"setblock {ds.txt(p)} " + ("minecraft:water\n" if k == "A" else "minecraft:air"), f)
                self.assertIn(f"setblock {ds.txt(p)} donjon:vanne_station", F["station_reset"])
            self.assertNotIn("donjon:courant_station", f)                                             # de l'eau suffit (Luca, 27/11)
            ligne = [l for l in lignes("station_tick") if f"station_raccourci_{k.lower()}" in l]
            self.assertEqual(len(ligne), 1)
            self.assertIn(f"if score #p{k} station matches 1 ", ligne[0])
            self.assertIn(f"if score #niv station matches 1..{a1.NIVEAUX['median']} ", ligne[0])

    def test_l_eau_du_raccourci_a_ne_fuit_pas_dans_la_cuve_tant_qu_il_est_ferme(self):
        eaux = ("minecraft:water", "donjon:courant_station")
        for (x0, x1, y0, y1, z0, z1) in s2.RACC_A:
            for x in range(x0, x1 + 1):
                for y in range(y0, y1 + 1):
                    for z in range(z0, z1 + 1):
                        p = (x, y, z)
                        if TOUT.get(p, ("roche",))[0] not in eaux:
                            continue
                        for q in ((x + 1, y, z), (x - 1, y, z), (x, y - 1, z), (x, y, z + 1), (x, y, z - 1)):
                            self.assertNotIn(TOUT.get(q, ("minecraft:air",))[0], ("minecraft:air",), (p, q))

    def test_une_echelle_remonte_la_cuve_a_cote_des_bouches_a_et_c(self):
        """Du fond de la Cuve a la Coursive, un mur dans le dos, un passage dans le garde-corps, un pas de cote jusqu'au balcon de la bouche ; elle se mouille et seche avec l'eau."""
        vide = ("minecraft:air", "minecraft:water", "minecraft:light", "minecraft:iron_bars", "donjon:vanne_station", "donjon:echelle_station")
        for nom, (x, z, face) in a1.ECHELLES.items():
            dx, dz = a1.DOS[face]
            cases = INFOS["echelles"][nom]
            self.assertEqual(cases, [(x, y, z) for y in range(a1.FOND_CUVE + 1, a1.SOL + 1)])
            for p in cases:
                self.assertEqual(TOUT[p], ("donjon:echelle_station", (("facing", face), ("waterlogged", "false"))), (nom, p))
                self.assertNotIn(TOUT.get((p[0] + dx, p[1], p[2] + dz), ("minecraft:stone",))[0], vide, (nom, p))
            for h in (1, 2):
                self.assertEqual(TOUT[(x + dx, a1.SOL + h, z + dz)][0], "minecraft:air", (nom, h))
            self.assertTrue(any(abs(b[0] - x) + abs(b[2] - z) == 1 for b in INFOS["balcons"][nom]), nom)
            for (_, y, _) in cases[:-1]:
                bloc = f"setblock {ds.txt((x, y, z))} donjon:echelle_station[facing={face},waterlogged="
                self.assertIn(bloc + "false]", F["station_vider"])
                if y <= a1.NIVEAUX["haut"]:
                    self.assertIn(bloc + "true]", F[f"station_eau_{y}"])
                if a1.NIVEAUX["bas"] < y <= a1.NIVEAUX["haut"]:
                    self.assertIn(bloc + "false]", F[f"station_vide_{y}"])

    def test_le_decor_de_la_cuve_seche_avec_elle(self):
        """La Cuve pleine, le jeu mouille lui-meme les tuyaux, les conduites et les bouees pris dans l'eau. La vidange doit les secher, sinon l'eau en recoule."""
        jamais_mouilles = {"minecraft:air", "minecraft:smooth_quartz", "create:copper_casing", "create:copper_tiles"}
        cases = [(x, y, z) for y in range(a1.FOND_CUVE + 1, a1.SOL) for (xa, xb, z) in INFOS["cuve"]["rangees"] for x in range(xa, xb + 1)]
        decor = {p: TOUT[p] for p in cases if TOUT.get(p, a1.AIR)[0] not in jamais_mouilles}
        self.assertGreater(len([b for b in decor.values() if b[0] == "create:fluid_pipe"]), 1000)
        vider = set(lignes("station_vider"))
        oublies = [(p, nom) for p, (nom, props) in decor.items()
                   if f"setblock {ds.txt(p)} {station_retouches.etat((nom, sorted({**dict(props), 'waterlogged': 'false'}.items())))}" not in vider]
        self.assertEqual(oublies, [], f"{len(oublies)} blocs jamais seches")

    def test_les_portes_en_vannes_font_l_angle(self):
        """Mur courbe, coin de cage : jamais deux vannes debout qui ne se touchent que par un coin, et un angle (des bras) la ou la porte tourne, nulle part ailleurs."""
        debout = {p: dict(b[1]) for p, b in TOUT.items() if b[0] == "donjon:vanne_station" and dict(b[1])["axis"] != "y"}
        self.assertGreater(len(debout), 400)
        cotes = (("north", (0, -1)), ("east", (1, 0)), ("south", (0, 1)), ("west", (-1, 0)))
        angles = 0
        for (x, y, z), etat in debout.items():
            for dz in (-1, 1):
                if (x + 1, y, z + dz) in debout:
                    self.assertTrue((x + 1, y, z) in debout or (x, y, z + dz) in debout, ("coin a coin", (x, y, z)))
            voisines = {n for n, (a, b) in cotes if (x + a, y, z + b) in debout}
            bras = {n for n, _ in cotes if etat[n] == "true"}
            if voisines & {"east", "west"} and voisines & {"north", "south"}:
                self.assertEqual(bras, voisines, (x, y, z))
                angles += 1
            else:
                self.assertFalse(bras, (x, y, z))
        self.assertGreater(angles, 40)

    def test_les_fonctions_reposent_les_vannes_comme_a_la_pose(self):
        o, vues = ds.ORIGINE, 0
        for nom, texte in F.items():
            for m in re.finditer(r"setblock (-?\d+) (-?\d+) (-?\d+) donjon:vanne_station\[([^\]]*)\]", texte):
                p = tuple(int(m.group(i + 1)) - o[i] for i in range(3))
                if nom == "station_vagues_debut":                                          # la grille du Poste n'existe que pendant les vagues
                    continue
                self.assertEqual(TOUT[p][0], "donjon:vanne_station", (nom, p))
                attendu, vu = dict(TOUT[p][1]), dict(e.split("=") for e in m.group(4).split(","))
                attendu.pop("waterlogged"), vu.pop("waterlogged")
                self.assertEqual(vu, attendu, (nom, p))
                vues += 1
        self.assertGreater(vues, 400)

    def test_aucun_cristal_n_est_pris_dans_la_roche(self):
        libre = ("minecraft:water", "minecraft:air", "donjon:courant_station", "minecraft:light")
        for secteur, cle in (("r", "cristaux"), ("c", "rotor_cristaux")):
            for (x, y, z) in INFOS2[secteur][cle]:
                for a in (-1, 0, 1):
                    for b in (0, 1):
                        for c in (-1, 0, 1):                                                # le cristal fait 2 blocs de large et de haut : tout autour doit etre de l'eau
                            q = (x + a, y + b, z + c)
                            self.assertIn(TOUT.get(q, ("roche",))[0], libre, (secteur, (x, y, z), q))

    def test_apres_le_boss_une_cinematique_montre_la_porte_de_sortie_qui_s_ouvre(self):
        vaincu = F["station_boss_vaincu"]
        self.assertIn("schedule function atelier:station_sortie_scene 60t", vaincu)
        self.assertNotIn("minecraft:water", vaincu)                                              # la porte ne s'ouvre plus avant la cinematique
        self.assertIn("function atelier:station_cine_debut_sortie", F["station_sortie_scene"])
        self.assertEqual(F["station_cine_sortie"].count("function atelier:station_sortie_ouvrir\n"), 1)
        for p in INFOS2["r"]["exutoire"]:
            self.assertIn(f"setblock {ds.txt(p)} minecraft:water", F["station_sortie_ouvrir"])
        self.assertIn("schedule clear atelier:station_sortie_scene", F["station_reset"])


class TestRefontePiscine(unittest.TestCase):
    """La refonte du decor du Hall et du Vestiaire (atelier/docs/donjon_station/refonte_plan_zone1.md) : memes volumes, nouveaux blocs."""
    AVANT = a1.construire(refonte=False)[0]
    SANS_COLLISION = {"donjon:grille_bonde", "donjon:ligne_eau", "donjon:bouee", "donjon:chrono_mural", "donjon:lampe_cage"}

    def test_decor_hall_hors_passages(self):
        """Un nouveau bloc qui arrete le joueur ne prend que la place d'un bloc qui y etait deja : aucun passage ne se bouche."""
        for p, b in BLOCS.items():
            if b[0].startswith("donjon:conduite_") and a1.r_de(p[0], p[2], a1.CUVE) < a1.R_CUVE:
                continue                                    # les conduites de la Cuve, contre sa paroi : TestRefonteCuve les garde loin des bouches et des echelles
            if b[0].startswith("donjon:") and b[0] not in self.SANS_COLLISION and self.AVANT.get(p) != b:
                self.assertNotIn(self.AVANT.get(p, a1.AIR), (a1.AIR, None), f"{b[0]} pose dans le vide en {p}")
                self.assertFalse(self.AVANT[p][0] == "minecraft:water", p)

    def test_les_nouveaux_blocs_sont_poses(self):
        noms = {b[0] for b in BLOCS.values()}
        for n in ("plongeoir_planche", "ligne_eau", "echelle_bassin", "bouee", "transat_tete", "transat_pied", "chrono_mural",
                  "grille_bonde", "cabine", "lampe_cage"):
            self.assertIn("donjon:" + n, noms)

    def test_plus_d_echelle_ni_de_porte_de_bouleau_au_hall(self):
        for (x, y, z), b in BLOCS.items():
            if a1.HALL[0] <= x <= a1.HALL[1] and a1.HALL[2] <= z <= a1.HALL[3] and y <= a1.SOL + 1:
                self.assertNotEqual(b[0], "minecraft:ladder", (x, y, z))
        self.assertFalse(any(b[0] == "minecraft:birch_door" for b in BLOCS.values()))

    def test_plus_de_zombie_ni_squelette(self):
        texte = "\n".join(F.values())
        self.assertNotIn("summon minecraft:zombie", texte)
        self.assertNotIn("summon minecraft:skeleton", texte)

    def test_huit_baigneurs(self):
        self.assertEqual(8, sum(1 for l in lignes("station_embuscade") if l.startswith("summon donjon:baigneur_noye")))

    def test_casier_de_la_cape_reste_un_casier(self):
        self.assertEqual(BLOCS[a1.CASIER][0], "donjon:casier")

    def test_lampes_dans_les_sources(self):
        lampes = {p for p, b in BLOCS.items() if b[0] == "donjon:lampe_cage"}
        self.assertTrue(lampes and lampes <= {tuple(s[:3]) for s in INFOS["sources"]})

    def test_retouches_en_conflit_listees(self):
        import station_retouches_conflits as rc
        avant = {(0, 0, 0): ("minecraft:stone", ()), (1, 0, 0): ("minecraft:stone", ())}
        apres = {(0, 0, 0): ("donjon:transat_pied", ()), (1, 0, 0): ("minecraft:stone", ())}
        retouches = {(0, 0, 0): ("minecraft:air", ()), (1, 0, 0): ("minecraft:air", ()), (2, 0, 0): ("minecraft:glass", ())}
        self.assertEqual(rc.conflits(avant, apres, retouches), [((0, 0, 0), avant[(0, 0, 0)], apres[(0, 0, 0)], retouches[(0, 0, 0)])])


class TestScenesZone1(unittest.TestCase):
    """Les scenes sans texte du Hall et du Vestiaire (refonte, Luca 10/12 : une scene doit faire comprendre quoi faire et ou aller)."""
    ZONE1 = ("station_volant_", "station_trait_", "station_vestiaire_", "station_cape", "station_levier_sas", "station_scene_",
             "station_cine_depart", "station_cine_debut_depart", "station_cine_volant", "station_cine_debut_volant", "station_cine_cape",
             "station_cine_debut_cape", "station_cine_levier", "station_cine_debut_levier", "station_cine_sas", "station_attente", "station_rejoue")

    def test_zone1_sans_texte(self):
        for nom, texte in F.items():
            if nom.startswith(self.ZONE1):
                for mot in (" title ", "actionbar", "tellraw", "subtitle"):
                    self.assertNotIn(mot, " " + texte, f"{nom} : {mot}")
        objectif = F["station_objectif"]
        for phrase in ("tourne les 3 valves", "Prends la Cape", "Tire le levier"):
            self.assertNotIn(phrase, objectif)

    def test_camera_invisible(self):
        texte = "\n".join(t for n, t in F.items() if n.startswith("station_cine"))
        self.assertNotIn("armor_stand", texte)
        self.assertIn("item_display", texte)

    def test_les_scenes_existent(self):
        for nom in ("depart", "volant_1", "volant_2", "volant_3", "cape", "levier_sas"):
            self.assertIn(f"station_cine_debut_{nom}", F)

    def test_declencheurs(self):
        self.assertTrue(any("station_scene_depart" in l for l in lignes("station_tick")))
        for k in (1, 2, 3):
            self.assertIn("function atelier:station_scene_volant_" + str(k), F[f"station_trait_fin_{k}"])
        self.assertIn("function atelier:station_scene_cape", F["station_vestiaire_ouvrir"])
        self.assertIn("function atelier:station_scene_levier_sas", F["station_cape_prise"])

    def test_scenes_volants_en_file(self):
        """Une scene qui ne peut pas partir (une autre joue) attend la fin de celle en cours."""
        lancer = lignes("station_scene_volant_2")
        self.assertTrue(any("if score #libre cine matches 0 run function atelier:station_cine_debut_volant_2" in l for l in lancer))
        self.assertTrue(any("unless score #libre cine matches 0 run scoreboard players set #attente station" in l for l in lancer))
        self.assertTrue(any("#attente station matches 1.." in l and "station_attente" in l and "unless score #t cine matches 1.." in l
                            for l in lignes("station_tick")))
        attente = "".join(t for n, t in F.items() if n.startswith("station_attente"))
        for nom in ("volant_1", "volant_2", "volant_3", "cape", "levier_sas"):
            self.assertIn(f"function atelier:station_cine_debut_{nom}", attente)

    def test_depart_une_seule_fois(self):
        tick = [l for l in lignes("station_tick") if "station_scene_depart" in l]
        self.assertEqual(len(tick), 1)
        self.assertIn("#dep station matches 0", tick[0])
        self.assertIn("scoreboard players set #dep station 1", F["station_scene_depart"])
        self.assertIn("scoreboard players set #dep station 0", F["station_reset"])

    def test_rediffusion_3_min(self):
        tick = lignes("station_tick")
        self.assertTrue(any(l.endswith("scoreboard players add #calme station 1") for l in tick))
        self.assertTrue(any("#calme station matches 3600.." in l and "station_rejoue" in l and "unless score #t cine matches 1.." in l for l in tick))
        for nom in ("depart", "cape", "levier_sas"):
            self.assertIn("scoreboard players set #calme station 0", F[f"station_scene_{nom}"])
        rejoue = F["station_rejoue"]
        self.assertIn("scoreboard players set #calme station 0", rejoue)
        for nom in ("depart", "cape", "levier_sas"):
            self.assertIn(f"function atelier:station_cine_debut_{nom}", rejoue)

    def test_rediffusion_s_arrete_au_sas(self):
        self.assertIn("scoreboard players set #etape station 0", F["station_levier_sas"])

    def test_scenes_ne_changent_pas_le_monde(self):
        """Rejouees, elles ne doivent rien reposer : que des sons et des particules."""
        for nom in ("depart", "volant_1", "cape", "levier_sas"):
            for l in lignes(f"station_cine_{nom}"):
                if " run " in l and not l.split(" run ", 1)[1].startswith("tp "):
                    commande = l.split(" run ", 1)[1]
                    self.assertTrue(commande.startswith(("execute", "particle", "playsound")), f"{nom} : {commande}")
                    self.assertNotIn("setblock", commande)
                    self.assertNotIn("function", commande)


def _cuve_paroi(p):
    x, y, z = p
    return a1.R_CUVE <= a1.r_de(x, z, a1.CUVE) < a1.R_CUVE + 1.5 and z < a1.SAS[2] + 3 and a1.FOND_CUVE < y < a1.SOL


class TestRefonteCuve(unittest.TestCase):
    """La Grande Cuve refaite (refonte_plan_zones2a6.md, tache 5) : le calcaire marque les niveaux, des conduites sortent au-dessus des bouches,
    des bouees remplacent les panneaux, des grilles entourent la vanne D, trois noyes a trident dans la Cuve pleine, des scenes sans texte."""

    def test_le_calcaire_marque_les_trois_niveaux(self):
        for y in a1.NIVEAUX.values():
            bande = [p for p, b in BLOCS.items() if p[1] == y and _cuve_paroi(p) and b[0] == "minecraft:brown_terracotta"]
            self.assertGreater(len(bande), 100, y)
        self.assertFalse([p for p, b in BLOCS.items() if _cuve_paroi(p) and b[0] == "minecraft:cyan_terracotta"])

    def test_plus_aucun_panneau(self):
        for nom, texte in F.items():
            self.assertNotIn("_sign", texte, nom)

    def test_une_bouee_a_chaque_niveau(self):
        for y in a1.NIVEAUX.values():
            self.assertEqual(BLOCS[(120, y + 1, 124)][0], "donjon:bouee", y)

    def test_des_conduites_au_dessus_des_bouches_jamais_devant(self):
        bouches = INFOS["bouches"]
        conduites = [p for p, b in BLOCS.items() if b[0].startswith("donjon:conduite_")]
        for nom in "ABC":
            haut = max(p[1] for p in bouches[nom])
            pres = [p for p in conduites if p[1] == haut + 3 and min(abs(p[0] - q[0]) + abs(p[2] - q[2]) for q in bouches[nom]) <= 10]
            self.assertGreaterEqual(len(pres), 4, nom)
        for p in conduites:
            for q in [c for cases in bouches.values() for c in cases] + [c for cases in INFOS["echelles"].values() for c in cases]:
                self.assertGreater(max(abs(p[0] - q[0]), abs(p[1] - q[1]), abs(p[2] - q[2])), 1, (p, q))

    def test_des_grilles_autour_de_la_vanne_d(self):
        grilles = [p for p, b in BLOCS.items() if b[0] == "donjon:grille_bonde" and p[1] == a1.FOND_CUVE + 1]
        self.assertGreaterEqual(len(grilles), 6)
        for (x, y, z) in grilles:
            self.assertLess(abs((a1.az(x, z, a1.CUVE) - 40 + 180) % 360 - 180), 15)

    def test_trois_noyes_a_trident_dans_la_cuve_pleine(self):
        noyes = [l for l in lignes("station_cuve_noyes") if l.startswith("summon minecraft:drowned")]
        self.assertGreaterEqual(len(noyes), 3)
        self.assertTrue(all("minecraft:trident" in l and "station_emb" in l for l in noyes))
        self.assertIn("function atelier:station_cuve_noyes", F["station_eau_tout"])
        self.assertIn("function atelier:station_cuve_noyes", F["station_cine_eau"])

    def test_zone2_sans_texte(self):
        for nom in ("station_cine_eau", "station_eau_tout", "station_bouches_ouvrir", "station_cine_bouche_a", "station_cine_bouche_b", "station_cine_bouche_c"):
            for mot in ("title ", "tellraw", "actionbar"):
                self.assertNotIn(mot, F[nom], nom)
        self.assertNotIn("se remplit", F["station_objectif"])

    def test_les_trois_bouches_montrees_a_la_suite(self):
        self.assertIn("function atelier:station_scene_bouche_a", F["station_cine_eau"])
        self.assertIn("function atelier:station_scene_bouche_c", F["station_cine_bouche_a"])
        self.assertIn("function atelier:station_scene_bouche_b", F["station_cine_bouche_c"])
        self.assertIn("function atelier:station_cine_debut_bouche_a", F["station_rejoue"])       # rejouee a qui bloque


class TestRefonteA(unittest.TestCase):
    """Le secteur A, la Filtration (tache 6) : les lits deviennent des filtres a sable a la meme emprise, des conduites au plafond, des
    lampes mortes sauf autour de la pompe, des anguilles parmi les gardiens."""
    A = PARTS["station_a"]

    def test_les_cuves_ont_des_filtres_a_sable_a_la_meme_place(self):
        n = 0
        for (x0, x1, z0, z1) in s2.LITS:
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    for y in range(61, s2.A3[5] + 1):
                        self.assertNotIn(self.A[(x, y, z)][0] if (x in (x0, x1) or z in (z0, z1)) else "plein", ("minecraft:air", "minecraft:water"), (x, y, z))
                    n += sum(1 for y in range(62, 66) if self.A[(x, y, z)][0] == "donjon:filtre_sable")
        self.assertGreater(n, 300)

    def test_des_conduites_le_long_des_murs(self):
        y = s2.A3[5] - 3
        for z in (s2.A3[2] + 1, s2.A3[3] - 1):
            self.assertGreater(sum(1 for x in range(s2.A3[0], s2.A3[1] + 1) if self.A.get((x, y, z), ("",))[0].startswith("donjon:conduite_")), 20, z)
        self.assertFalse([p for p, b in self.A.items() if b[0] == "create:fluid_pipe" and p[1] == y and s2.A3[0] <= p[0] <= s2.A3[1]])

    def test_lampes_mortes_sauf_a_la_pompe(self):
        lampes = {p: b for p, b in self.A.items() if b[0] == "donjon:lampe_cage"}
        allumees = [p for p, b in lampes.items() if dict(b[1])["allumee"] in (True, "true")]
        self.assertTrue(lampes and allumees)
        for (x, y, z) in allumees:
            self.assertTrue(s2.A4[0] <= x <= s2.A4[1] and s2.A4[2] <= z <= s2.A4[3], (x, y, z))
            self.assertIn((x, y, z), {tuple(s[:3]) for s in INFOS2["sources"]})

    def test_trois_anguilles_dans_la_salle_des_lits(self):
        m = lignes("station_a3_monstres")
        self.assertEqual(sum(1 for l in m if l.startswith("summon donjon:anguille")), 3)
        self.assertEqual(sum(1 for l in m if l.startswith("summon minecraft:guardian")), 2)
        self.assertEqual(sum(1 for l in m if l.startswith("summon minecraft:drowned")), 2)

    def test_secteur_a_sans_texte(self):
        for nom in ("station_pompe_a", "station_raccourci_a"):
            self.assertNotIn("tellraw", F[nom])
            self.assertNotIn("title ", F[nom])


class TestRefonteB(unittest.TestCase):
    """Le secteur B, la Chaufferie (tache 7) : passerelles en caillebotis aux memes places, des crabes de rouille a la place des blazes,
    des armoires electriques qui s'allument quand la Pompe B repart, des hublots dans les chaudieres."""
    B = PARTS["station_b"]

    def test_passerelles_en_caillebotis_aux_memes_places(self):
        for (x0, x1) in s2.PASSERELLES[1:]:
            for x in range(x0, x1 + 1):
                for z in range(s2.Z_PASS[0], s2.Z_PASS[1] + 1):
                    self.assertEqual(self.B[(x, s2.Y_PASS, z)][0], "donjon:caillebotis", (x, z))
        for x in (199, 211, 220):                                                       # les trous entre les passerelles restent des trous
            self.assertEqual(self.B[(x, s2.Y_PASS, 96)][0], "minecraft:air")

    def test_des_crabes_a_la_place_des_blazes(self):
        m = "\n".join(lignes("station_b3_monstres"))
        self.assertNotIn("blaze", m)
        self.assertEqual(sum(1 for l in lignes("station_b3_monstres") if l.startswith("summon donjon:crabe_rouille")) >= 3, True)
        for (x, y, z) in INFOS2["b"]["crabes"]:                                         # au sol de la halle haute : un crabe ne vole pas
            self.assertNotIn(self.B[(x, y - 1, z)][0], ("minecraft:air", "minecraft:water"), (x, y, z))
            self.assertEqual(self.B.get((x, y, z), ("minecraft:air",))[0], "minecraft:air", (x, y, z))

    def test_armoires_qui_s_allument_avec_la_pompe_b(self):
        armoires = [p for p, b in self.B.items() if b[0] == "donjon:armoire_elec"]
        self.assertGreaterEqual(len(armoires), 2)
        for p in armoires:
            self.assertIn(dict(self.B[p][1])["allumee"], (False, "false"))
            self.assertLess(abs(p[0] - 227) + abs(p[2] - 97), 14, p)
        self.assertEqual(F["station_pompe_b"].count("donjon:armoire_elec[facing=west,allumee=true]"), len(armoires))

    def test_des_hublots_dans_les_chaudieres(self):
        self.assertGreaterEqual(sum(1 for b in self.B.values() if b[0] == "donjon:hublot"), 8)

    def test_plaques_sans_texte(self):
        for k in (1, 2, 3):
            for nom in (f"station_b_ouvrir_{k}", f"station_cine_plaque{k}", f"station_b_plaque_{k}"):
                self.assertNotIn("tellraw", F.get(nom, ""), nom)
                self.assertNotIn("actionbar", F.get(nom, ""), nom)


class TestRefonteC(unittest.TestCase):
    """Le secteur C, les Turbines (tache 8) : rotors de rechange arretes, conduites et hublots le long du puits, caillebotis et armoires dans
    la salle de la Pompe C, grilles et trappes intactes, chrono sans mots, scenes sans texte, et une scene a chaque pompe apres la baisse."""
    C = PARTS["station_c"]

    def _r(self, p):
        return math.hypot(p[0] + 0.5 - s2.PUITS_C[0], p[2] + 0.5 - s2.PUITS_C[1])

    def test_rotors_de_rechange_arretes(self):
        rotors = [b for b in self.C.values() if b[0] == "donjon:rotor_turbine"]
        self.assertGreaterEqual(len(rotors), 3)
        self.assertTrue(all(dict(b[1])["marche"] in (False, "false") for b in rotors))

    def test_conduites_et_hublots_le_long_du_puits(self):
        hublots = [p for p, b in self.C.items() if b[0] == "donjon:hublot" and 17 <= self._r(p) <= 20.5]
        conduites = [p for p, b in self.C.items() if b[0].startswith("donjon:conduite_") and self._r(p) <= 18.5]
        self.assertGreaterEqual(len(hublots), 8)
        self.assertGreaterEqual(len(conduites), 8)

    def test_salle_c_caillebotis_et_armoires(self):
        x0, x1, z0, z1, y0, _ = s2.SALLE_C
        self.assertGreaterEqual(sum(1 for (x, y, z), b in self.C.items() if b[0] == "donjon:caillebotis" and y == y0 - 1 and x0 <= x <= x1 and z0 <= z <= z1), 10)
        armoires = [p for p, b in self.C.items() if b[0] == "donjon:armoire_elec"]
        self.assertGreaterEqual(len(armoires), 2)
        self.assertTrue(all(dict(self.C[p][1])["allumee"] in (False, "false") for p in armoires))
        self.assertEqual(F["station_pompe_c"].count("donjon:armoire_elec[facing=west,allumee=true]"), len(armoires))

    def test_grilles_et_trappes_intactes(self):
        for k, y in enumerate(s2.GRILLES_C, start=1):
            trappe = set(INFOS2["c"]["tartres"][k])
            for (x, z) in s2.cyl(s2.PUITS_C, s2.R_PUITS_C):
                if (x, z) == (int(s2.PUITS_C[0]), int(s2.PUITS_C[1])):
                    continue                                                            # l'axe des turbines traverse les grilles
                attendu = "donjon:vanne_station" if (x, y, z) in trappe else "minecraft:waxed_copper_grate"
                self.assertEqual(self.C[(x, y, z)][0], attendu, (x, y, z))

    def test_chrono_sans_mots(self):
        self.assertNotIn("station_chrono name", F["station_c_chrono"])
        self.assertTrue(any('bossbar add atelier:station_chrono ""' in t for t in F.values()))

    def test_scenes_c_sans_texte(self):
        self.assertIn("function atelier:station_c_arrivee", F["station_tick"] if "station_tick" in F else "\n".join(F.values()))
        self.assertIn("function atelier:station_scene_valves_c", F["station_c_arrivee"])
        for nom in ("station_cine_valves_c", "station_cine_scaph", "station_cine_scaph_grille"):
            for mot in ("tellraw", "actionbar", "title "):
                self.assertNotIn(mot, F[nom], nom)

    def test_scene_pompe_apres_baisse(self):
        self.assertIn("function atelier:station_vanne_d_ouverte", F["station_cine_vanne_d"])           # la fin de la cinematique de la vanne D
        for k, (cine, baisse) in enumerate((("station_cine_median", "station_baisse_median"), ("station_cine_bas", "station_baisse_bas"),
                                            ("station_vanne_d_ouverte", "station_vanne_d")), start=1):
            self.assertIn(f"function atelier:station_scene_pompe_{k}", F[cine])
            self.assertIn(f"function atelier:station_scene_pompe_{k}", F[baisse])
        for nom in ("station_cine_median", "station_cine_bas", "station_baisse_median", "station_baisse_bas", "station_cine_pompe_1"):
            self.assertNotIn("tellraw", F[nom], nom)
            self.assertNotIn("actionbar", F[nom], nom)


class TestRefonteFin(unittest.TestCase):
    """La Cheminee, le Poste, le Reservoir et l'Exutoire (tache 9) ; plus aucun texte qui guide, nulle part."""
    CH = PARTS["station_cheminee"]
    RE = PARTS["station_reservoir"]

    def test_une_lampe_par_lacet_de_la_rampe(self):
        lampes = sorted(p[1] for p, b in self.CH.items() if b[0] == "donjon:lampe_cage" and dict(b[1])["allumee"] in (True, "true")
                        and s2.r_de(p[0], p[2], s2.CHEM) <= s2.R_CHEM)
        self.assertEqual(len(lampes), 3)
        self.assertTrue(all(b - a >= 8 for a, b in zip(lampes, lampes[1:])), lampes)

    def test_un_rotor_en_marche_pres_de_la_turbine(self):
        cx, y, cz = INFOS2["d"]["turbine"]["centre"]
        self.assertTrue([p for p, b in self.CH.items() if b[0] == "donjon:rotor_turbine" and dict(b[1])["marche"] in (True, "true")
                         and abs(p[0] - cx) + abs(p[1] - y) + abs(p[2] - cz) <= 5])

    def test_le_poste_armoires_et_caillebotis(self):
        armoires = [p for p, b in self.CH.items() if b[0] == "donjon:armoire_elec" and s2.POSTE[0] <= p[0] <= s2.POSTE[1]]
        self.assertGreaterEqual(len(armoires), 3)
        self.assertGreaterEqual(sum(1 for (x, y, z), b in self.CH.items() if b[0] == "donjon:caillebotis" and y == 84 and s2.POSTE[0] <= x <= s2.POSTE[1]), 20)
        lx, ly, lz = INFOS2["d"]["levier"]
        self.assertNotEqual(self.CH[(lx, ly - 1, lz)][0], "donjon:caillebotis")             # le levier reste pose sur un bloc plein

    def test_le_reservoir_hublots_conduites_brisees_lampes_mortes(self):
        self.assertGreaterEqual(sum(1 for b in self.RE.values() if b[0] == "donjon:hublot"), 12)
        self.assertGreaterEqual(sum(1 for b in self.RE.values() if b[0].startswith("donjon:conduite_")), 10)
        mortes = [b for b in self.RE.values() if b[0] == "donjon:lampe_cage"]
        self.assertGreaterEqual(len(mortes), 6)
        self.assertTrue(all(dict(b[1])["allumee"] in (False, "false") for b in mortes))

    def test_scenes_de_la_fin(self):
        self.assertIn("function atelier:station_scene_poste", "\n".join(F.values()))
        self.assertIn("function atelier:station_scene_leviathan", F["station_boss_debut"])
        for nom in ("poste", "leviathan", "bonde", "sortie"):
            self.assertIn(f"station_cine_{nom}", F)

    def test_station_sans_texte_qui_guide(self):
        permis = ("station_reset", "station_pose", "station_cine_scaph_intro")              # la remise a zero, la pose et son lien ; le nom du Scaphandrier (Luca, 12/12)
        for nom, texte in F.items():
            if not nom.startswith("station_") or nom.startswith(permis):
                continue
            for mot in ("tellraw", "title @", "actionbar", "bossbar set atelier:station name", "bossbar set atelier:station players"):
                self.assertNotIn(mot, texte, nom)
            self.assertFalse(re.search(r'bossbar set atelier:station_chrono name "[^"]', texte), nom)       # un nom vide (on efface le vieux) est permis
        self.assertIn("bossbar remove atelier:station\n", F["station_charger"])           # la vieille barre « pompes n/3 » d'un monde deja joue
        self.assertNotIn("bossbar add atelier:station \"", F["station_charger"])


class TestRelectureFinale(unittest.TestCase):
    """Les points de la relecture de toute la branche (refonte des zones 2 a 6)."""

    def test_le_chrono_perd_son_vieux_nom_dans_un_monde_deja_joue(self):
        self.assertIn('bossbar set atelier:station_chrono name ""\n', F["station_charger"])

    def test_deux_scenes_en_attente_partent_toutes_les_deux(self):
        import station_scenes as ss
        i_v, i_p = ss.ORDRE.index("valves_c") + 1, ss.ORDRE.index("pompe_2") + 1
        self.assertIn(f"scoreboard players set #q{i_v} station 1", F["station_scene_valves_c"])
        self.assertIn(f"scoreboard players set #q{i_p} station 1", F["station_scene_pompe_2"])
        attente = lignes("station_attente")
        self.assertTrue(any(f"#q{i_v} station matches 1" in l for l in attente))
        self.assertTrue(any(f"#q{i_p} station matches 1" in l for l in attente))
        self.assertIn(f"scoreboard players set #q{i_v} station 0", F[f"station_attente_{i_v}"])
        for i in range(1, len(ss.ORDRE) + 1):
            self.assertIn(f"scoreboard players set #q{i} station 0", F["station_reset"])
            self.assertIn(f"#q{i} station", F["station_charger"])

    def test_plus_de_rediffusion_apres_le_levier_general(self):
        for nom in ("station_levier_general", "station_boss_debut"):
            self.assertIn("scoreboard players set #etape station 0", F[nom], nom)

    def test_armoires_de_la_salle_c_pas_collees(self):
        a = sorted(p for p, b in PARTS["station_c"].items() if b[0] == "donjon:armoire_elec")
        self.assertTrue(all(abs(p[2] - q[2]) > 1 for p, q in zip(a, a[1:])), a)


class TestRetouchesRefusees(unittest.TestCase):
    """Luca (11/12) : le mur blanc du Vestiaire et la plaque en moins sur un transat ne sont pas voulus."""
    MUR = [(50, y, z) for y in (85, 86, 87) for z in (203, 204, 205, 206)]

    def test_chaque_plaque_de_pression_tient_sur_sa_barriere(self):
        b, _ = a1.construire()
        for p, v in b.items():
            if "pressure_plate" in v[0]:
                self.assertEqual(b.get((p[0], p[1] - 1, p[2]), ("",))[0], "minecraft:birch_fence", p)

    def test_le_mur_et_la_plaque_ne_sont_plus_des_retouches(self):
        gardees = station_retouches.charger()
        for p in self.MUR + [(164, 86, 200)]:
            self.assertNotIn(p, gardees)

    def test_une_case_refusee_n_est_jamais_recapturee(self):
        refusees = station_retouches.refusees()
        for p in self.MUR + [(164, 86, 200)]:
            self.assertIn(p, refusees)
        self.assertIn("refusees", capture.main.__code__.co_names + capture.main.__code__.co_varnames)


class TestCaptureDesRetouches(unittest.TestCase):
    """Ce que la capture garde. `pose` : ce que le datapack du monde y a pose ; `gardees` : station_retouches.json."""
    PIERRE, VERRE, BETON = (("minecraft:" + n, ()) for n in ("stone", "glass", "white_concrete"))
    CASES = [(x, a1.PLAINE + 5, 0) for x in range(4)]

    def nouvelles(self, monde, pose, gardees, dynamiques=()):
        return capture.nouvelles_retouches(monde.get, pose, gardees, set(dynamiques), self.CASES)

    def test_un_monde_pose_avant_les_retouches_ne_les_efface_pas(self):
        a, b, c, d = self.CASES
        pose = {a: self.PIERRE, b: self.PIERRE, d: self.PIERRE}
        gardees = {a: self.VERRE, b: self.VERRE, d: self.VERRE}
        monde = {a: self.PIERRE, b: self.VERRE, c: self.BETON, d: self.BETON}      # a : encore le bloc d'avant ; b : deja retouchee ici ; c, d : nouvelles
        self.assertEqual(self.nouvelles(monde, pose, gardees), {c: self.BETON, d: self.BETON})

    def test_une_retouche_defaite_a_la_main_est_vue(self):
        a, b, _, _ = self.CASES
        pose = {a: self.VERRE, b: self.VERRE}                                       # un monde a jour : ses retouches y ont ete posees
        self.assertEqual(self.nouvelles({a: self.PIERRE, b: self.VERRE}, pose, dict(pose)), {a: self.PIERRE})

    def test_ce_qui_change_en_jouant_n_est_pas_une_retouche(self):
        a, b, c, d = self.CASES
        planche, source, coule = ("donjon:planche_station", ()), ("minecraft:water", (("level", "0"),)), ("minecraft:water", (("level", "3"),))
        pose = {a: planche, b: self.PIERRE, c: self.PIERRE, d: source}
        monde = {a: coule, b: coule, c: self.BETON, d: coule}                       # a, b : barrages brises par la cape (b ajoute a la main) ; c : case du datapack
        self.assertEqual(self.nouvelles(monde, pose, {b: planche}, [c]), {})


class TestSceneDuCasier(unittest.TestCase):
    """Luca (11/12) : « rien n'indique que la cape se trouve dans un casier ». La scene du casier part quand la porte du Vestiaire s'ouvre,
    juste apres le 3e volant : celui qui l'a tourne est dans le Hall, il doit la voir ou qu'il soit."""

    def test_tout_le_hall_voit_la_scene_du_casier(self):
        import station_scenes as ss
        _, _, centre, rayon, _ = ss.SCENES["cape"]
        x0, x1, z0, z1 = a1.HALL
        for p in list(a1.LEVIERS.values()) + [(x, a1.SOL + 1, z) for x in (x0, x1) for z in (z0, z1)]:
            self.assertLessEqual(math.dist(centre, p), rayon - 3, p)


class TestBarreDeVieDuScaphandrier(unittest.TestCase):
    """Luca, 12/12 : « rajoute une vraie barre de vie pour le mini-boss Scaphandrier » (comme celle du Leviathan)."""

    def test_la_barre_existe_et_commence_cachee(self):
        ch = F["station_charger"]
        self.assertIn('bossbar add atelier:station_scaph', ch)
        self.assertIn("bossbar set atelier:station_scaph visible false", ch)
        self.assertIn("Scaphandrier", ch.split("bossbar add atelier:station_scaph", 1)[1].split("\n", 1)[0])

    def test_la_barre_suit_sa_vie(self):
        b = F["station_rotor_barre"]
        self.assertIn("execute store result bossbar atelier:station_scaph value run data get entity @e[type=donjon:scaphandrier,tag=station_rotor,limit=1] Health", b)
        self.assertIn("execute store result bossbar atelier:station_scaph max run attribute @e[type=donjon:scaphandrier,tag=station_rotor,limit=1] minecraft:generic.max_health get", b)
        self.assertIn("bossbar set atelier:station_scaph visible true", b)
        tick = "\n".join(lignes("station_tick"))
        self.assertIn("run function atelier:station_rotor_barre", tick)

    def test_la_barre_disparait(self):
        for nom in ("station_c_boss_mort", "station_reset"):
            self.assertIn("bossbar set atelier:station_scaph visible false", F[nom], nom)
        tick = lignes("station_tick")
        self.assertTrue(any("unless entity @a[distance=..40]" in l and "bossbar set atelier:station_scaph visible false" in l for l in tick))
class TestPresentationDuScaphandrier(unittest.TestCase):
    """Luca, 12/12 : « une petite animation pour presenter le mini-boss », comme dans Zelda : la camera sur lui, son nom en grand et un surnom."""

    def test_il_est_presente_a_son_arrivee(self):
        self.assertIn("function atelier:station_scene_scaph_intro", F["station_rotor_monstres"])
        import station_scenes as ss
        self.assertIn("scaph_intro", ss.ORDRE)                       # elle attend son tour si une autre scene joue

    def test_son_nom_et_son_surnom(self):
        sc = "\n".join(lignes("station_cine_scaph_intro"))
        self.assertIn('title @a[tag=cine] title {"text":"SCAPHANDRIER ROUILLÉ","bold":true', sc)
        self.assertIn('title @a[tag=cine] subtitle {"text":"L\'ouvrier englouti"', sc)

    def test_la_camera_ne_traverse_pas_de_mur(self):
        import station_secteurs as s2_
        T = s2_.tout()
        bx, by, bz = INFOS2["c"]["rotor"]
        for x in range(bx + 1, bx + 10):
            self.assertIn(T.get((x, by - 4, bz), ("minecraft:water",))[0], ("minecraft:water", "minecraft:air"), x)
class TestCoffreDeLaStation(unittest.TestCase):
    """Luca, 16/12 : un coffre dans la direction artistique du donjon (donjon:coffre_station, Blockbench), a la place des coffres de Minecraft."""

    def test_plus_aucun_coffre_de_minecraft(self):
        for nom, texte in F.items():
            if not nom.startswith(("station_coffre_", "station_coffres_")):                  # la conversion des vieux coffres les nomme
                self.assertNotIn("minecraft:chest", texte, nom)
        self.assertFalse([p for p, b in TOUT.items() if b[0] == "minecraft:chest"])
        coffres = [p for p, b in TOUT.items() if b[0] == "donjon:coffre_station"]
        self.assertEqual(len(coffres), 5)
        for p in coffres:
            etat = dict(TOUT[p][1])
            self.assertEqual(set(etat), {"facing", "waterlogged"}, p)

    def test_un_vieux_coffre_garde_son_contenu(self):
        """Un monde deja joue : chaque coffre de Minecraft du donjon devient un coffre de la Station, avec ce qu'il contenait."""
        self.assertIn("function atelier:station_coffres_convertir", F["station_charger"])
        conv = F["station_coffres_convertir"]
        p = ds.txt(INFOS2["c"]["coffre"])
        self.assertIn(f"execute if block {p} minecraft:chest[facing=west,waterlogged=false] run function atelier:station_coffre_", conv)
        fn = [l.split("run function atelier:")[1] for l in conv.splitlines() if l.startswith(f"execute if block {p} minecraft:chest[facing=west,waterlogged=false]")][0]
        t = F[fn].splitlines()
        i_copie = next(i for i, l in enumerate(t) if l.startswith(f"data modify storage atelier:station coffre set from block {p}"))
        i_pose = next(i for i, l in enumerate(t) if l.startswith(f"setblock {p} donjon:coffre_station[facing=west,waterlogged=false]"))
        i_rend = next(i for i, l in enumerate(t) if l.startswith(f"data merge block {p}") or l.startswith(f"data modify block {p}"))
        self.assertLess(i_copie, i_pose)
        self.assertLess(i_pose, i_rend)
        for cle in ("Items", "LootTable"):
            self.assertIn(cle, F[fn])


class TestCapeEnTrouvaille(unittest.TestCase):
    """Luca, 16/12 : la cape sort du casier dans une scene facon Zelda (le mod, donjon 4.39.0). La cape n'arrive qu'a la fin de cette scene ;
    la scene du levier attend une seconde de plus, pour ne pas partir pendant que le mod rend la vue au joueur."""

    def test_la_scene_du_levier_attend_la_fin_de_la_trouvaille(self):
        prise = F["station_cape_prise"]
        self.assertIn("schedule function atelier:station_scene_levier_sas 20t", prise)
        self.assertNotIn("\nfunction atelier:station_scene_levier_sas", prise)
        self.assertIn("schedule clear atelier:station_scene_levier_sas", F["station_reset"])


class TestUneCapeParJoueur(unittest.TestCase):
    """Luca, 23/12 : « un coffre unique à chacun », pour la cape aussi. Le casier ne contenait qu'une cape : à trois, deux joueurs n'en avaient pas.
    Le mod (donjon 4.47.0) donne une cape à chacun sans vider un casier marqué, et note dedans qui est servi. Le levier du Sas suit donc cette
    liste : la cape ne quitte plus le casier."""
    CASIER = ds.txt(INFOS["casier"])

    def test_le_casier_est_pose_sans_la_marque(self):
        """Dans un setblock, la marque garderait les servis d'une remise à zéro à l'autre (voir PetitMonde) : c'est le tick qui la met."""
        poses = [l for t in F.values() for l in t.splitlines() if l.startswith(f"setblock {self.CASIER} donjon:casier[")]
        self.assertEqual(len(poses), 1)
        self.assertTrue(poses[0].endswith('{Items:[{Slot:13b,id:"donjon:cape_lestee",count:1}]}'), poses[0])

    def test_le_tick_marque_le_casier(self):
        """Celui de la remise à zéro, et celui d'un monde déjà joué (chez Luca : plein et sans marque ; réinstaller le datapack ne le repose pas)."""
        c = self.CASIER
        self.assertEqual([l for l in lignes("station_tick") if "par_joueur:" in l],
                         [f"execute if score #cape station matches 0 if loaded {c} if block {c} donjon:casier unless data block {c} NeoForgeData.par_joueur "
                          f"run data merge block {c} {{NeoForgeData:{{par_joueur:\"station\"}}}}"])

    def test_seul_le_casier_de_la_cape_porte_la_marque(self):
        marques = [l for t in F.values() for l in t.splitlines() if "par_joueur" in l]
        self.assertTrue(marques)
        for l in marques:
            self.assertIn(self.CASIER, l)

    def test_le_levier_du_sas_apparait_des_le_premier_servi(self):
        """À ce tour du donjon : la liste d'un tour passé, qu'une remise à zéro lancée de loin a laissée dans le casier, ne compte pas."""
        si = f"execute if score #vest station matches 1 if score #cape station matches 0 if data block {self.CASIER} NeoForgeData.par_joueur_pris[0] "
        tick = lignes("station_tick")
        self.assertLess(tick.index(si + f"store result score #tour station run data get block {self.CASIER} NeoForgeData.par_joueur_tour"),
                        tick.index(si + "unless score #tour station < station butin run function atelier:station_cape_prise"))

    def test_le_datapack_n_ecrit_jamais_dans_la_liste_du_mod(self):
        for n, texte in F.items():
            for l in texte.splitlines():
                if "par_joueur_pris" in l or "par_joueur_tour" in l:
                    self.assertNotIn(" run data remove ", l, n)
                    self.assertNotIn(" run data merge ", l, n)

    def test_le_levier_du_sas_n_apparait_qu_une_fois(self):
        """Deux déclencheurs : un joueur servi, ou la cape sortie du casier (un mod plus ancien). Le premier ferme la porte à l'autre."""
        appels = [l for t in F.values() for l in t.splitlines() if l.endswith("function atelier:station_cape_prise")]
        self.assertEqual(len(appels), 2)
        for l in appels:
            self.assertIn("if score #cape station matches 0 ", l)
        self.assertEqual(lignes("station_cape_prise")[0], "scoreboard players set #cape station 1")

    def test_la_remise_a_zero_oublie_qui_est_servi(self):
        """La liste des servis est dans le casier : il est retiré puis reposé, jamais seulement regarni."""
        reset = lignes("station_reset")
        retire = reset.index(f"setblock {self.CASIER} minecraft:air")
        pose = next(i for i, l in enumerate(reset) if l.startswith(f"setblock {self.CASIER} donjon:casier["))
        self.assertLess(retire, pose)
        self.assertIn("scoreboard players set #cape station 0", reset)
        self.assertIn("scoreboard players add station butin 1", reset)       # le tour que lit la marque : le mod oublie ses servis lui aussi

    def test_la_scene_du_levier_attend_ceux_qui_prennent_leur_cape(self):
        """Le mod étiquette donjon_trouvaille un joueur pendant sa scène devant le casier. Une seule ligne attend, et seulement la scène du levier."""
        centre = ds.txt(tuple(v + 0.5 for v in INFOS["casier"]))
        attend = [l for t in F.values() for l in t.splitlines() if "tag=donjon_trouvaille" in l]
        self.assertEqual(attend, [f"execute if score #sclev station matches 1 positioned {centre} if entity @a[tag=donjon_trouvaille,distance=..8] "
                                  "run schedule function atelier:station_scene_levier_sas 20t"])
        self.assertIn("scoreboard players set #sclev station 0", lignes("station_reset"))

    def test_aucune_cinematique_n_arrache_un_joueur_a_sa_cape(self):
        """Celle du Sas, par exemple, si le premier servi court au levier pendant la scène d'un autre : elle le passerait en spectateur."""
        debuts = [n for n in F if n.startswith("station_cine_debut_")]
        self.assertGreater(len(debuts), 15)
        for n in debuts:
            qui = [l for l in lignes(n) if l.endswith("function atelier:station_cine_joueur")]
            self.assertEqual(len(qui), 1, n)
            self.assertIn(",gamemode=!spectator,tag=!donjon_trouvaille] at @s ", qui[0], n)

    def test_les_cinematiques_des_autres_donjons_ne_changent_pas(self):
        import station_cine
        scene = {"x": {"cles": ds.scene_sas(INFOS), "duree": 20, "centre": "0 0 0", "rayon": 10, "evenements": {}}}
        self.assertIn("as @a[distance=..10,gamemode=!spectator] at @s ", station_cine.fonctions(scene, (0, 0, 0))["station_cine_debut_x"])


class PetitMonde:
    """Juste assez de Minecraft pour exécuter les vraies lignes du datapack autour du casier et du levier du Sas : scores, blocs, NBT, fonctions
    programmées. Une ligne qu'il ne sait pas lire est une erreur. Le mod, lui, est imité (`servis`) : ce qu'il fait à la fin de la scène."""
    CASIER, LEVIER = ds.txt(INFOS["casier"]), ds.txt(INFOS["levier_sas"])
    SUJET = (CASIER, LEVIER, "#cape ", "#vest ", "#sasp ", "#sclev ", "station_scene_levier_sas", "station_cine_debut_levier_sas", "station butin")

    def __init__(self):
        self.scores, self.blocs, self.nbt, self.prevues, self.appels, self.capes = {}, {}, {}, {}, [], {}
        self.loin = set()                                                # les cases trop loin des joueurs, donc pas chargées
        self.commandes = {}                                              # les données de chaque setblock, lues une seule fois comme dans une vraie fonction
        self.scenes = {}                                                 # les scènes du mod en cours devant le casier (voir ouvre)

    def fonction(self, nom):
        self.appels.append(nom)
        for ligne in lignes(nom):
            if any(m in ligne for m in self.SUJET) and self.lance(ligne) == "return":
                return

    def tick(self, n=1):
        for _ in range(n):
            self.fonction("station_tick")
            self.prevues = {nom: reste - 1 for nom, reste in self.prevues.items()}
            for nom in [nom for nom, reste in self.prevues.items() if reste <= 0]:
                del self.prevues[nom]
                self.fonction(nom)
            self.mod()

    def ouvre(self, joueur, survit=True):
        """Un joueur pas encore servi clique le casier : sa scène commence, et le mod l'étiquette donjon_trouvaille jusqu'à la fin, 100 ticks plus tard."""
        self.scenes[joueur] = [0, self.nbt[self.CASIER], survit]

    def mod(self):
        """La fin du tick, côté mod : les scènes avancent. Joueur mort ou casier remplacé entre-temps : pas de cape."""
        for j, scene in list(self.scenes.items()):
            t, casier, survit = scene
            scene[0] += 1
            if t >= 100:
                del self.scenes[j]
                if survit and self.nbt[self.CASIER] is casier:
                    self.servis(j)

    def lance(self, ligne):
        mots = ligne.split(" ")
        if mots[0] == "execute":
            mots = mots[1:]
            while mots[0] != "run":
                if mots[0] == "positioned":
                    mots = mots[4:]
                    continue
                if mots[:3] == ["store", "result", "score"]:
                    self.assert_(mots[5:9] == ["run", "data", "get", "block"], ligne)
                    p, trouve = " ".join(mots[9:12]), []
                    if p in self.nbt and p not in self.loin:
                        trouve = self.nbt[p].get_all(nbtlib.Path(mots[12]))
                    self.scores[mots[3], mots[4]] = int(trouve[0]) if trouve else 0
                    return
                self.assert_(mots[0] in ("if", "unless"), ligne)
                if mots[1] == "score" and mots[4] == "<":
                    a, b, n = self.scores.get((mots[2], mots[3])), self.scores.get((mots[5], mots[6])), 7
                    vrai = a is not None and b is not None and a < b         # un score jamais écrit : la comparaison est fausse
                elif mots[1] == "score":
                    bas, points, haut = mots[5].partition("..")
                    v, n = self.scores.get((mots[2], mots[3]), 0), 6
                    vrai = int(bas or -2 ** 31) <= v <= int((haut if points else bas) or 2 ** 31)
                elif mots[1] == "entity":
                    self.assert_(mots[2] == "@a[tag=donjon_trouvaille,distance=..8]", ligne)
                    vrai, n = bool(self.scenes), 3
                elif mots[1] == "loaded":
                    vrai, n = " ".join(mots[2:5]) not in self.loin, 5
                elif mots[1] == "block":
                    bloc, _, etat = mots[5].rstrip("]").partition("[")
                    ici, _, etat_ici = self.blocs.get(" ".join(mots[2:5]), "minecraft:air").rstrip("]").partition("[")
                    vrai, n = bloc == ici and set(filter(None, etat.split(","))) <= set(etat_ici.split(",")), 6
                else:
                    self.assert_(mots[1:3] == ["data", "block"], ligne)
                    p = " ".join(mots[3:6])
                    if p not in self.nbt or p in self.loin:              # rien à lire à cette place : la commande échoue, « unless » compris
                        return
                    vrai, n = bool(self.nbt[p].get_all(nbtlib.Path(mots[6]))), 7
                if vrai != (mots[0] == "if"):
                    return
                mots = mots[n:]
            mots = mots[1:]
        if mots[0] == "return":
            return "return"
        if mots[0] == "function":
            self.fonction(mots[1].split(":")[1])
        elif mots[:3] == ["scoreboard", "players", "set"]:
            self.scores[mots[3], mots[4]] = int(mots[5])
        elif mots[:3] == ["scoreboard", "players", "add"]:
            self.scores[mots[3], mots[4]] = self.scores.get((mots[3], mots[4]), 0) + int(mots[5])
        elif mots[:2] == ["schedule", "clear"]:
            self.prevues.pop(mots[2].split(":")[1], None)
        elif mots[:2] == ["schedule", "function"]:
            self.prevues[mots[2].split(":")[1]] = int(mots[3][:-1])
        elif mots[0] == "setblock":
            p, (bloc, accolade, reste) = " ".join(mots[1:4]), " ".join(mots[4:]).partition("{")
            if p in self.loin:                                           # « cette position n'est pas chargée »
                return
            self.blocs[p] = bloc
            self.nbt.pop(p, None)                                        # un bloc neuf : l'ancien contenu et ses marques disparaissent
            if bloc.startswith("donjon:casier"):
                # NeoForge ne recopie pas NeoForgeData : le bloc et la commande partagent le même objet, donc ce que le mod y écrit revient à la
                # remise à zéro suivante (vu sur le serveur d'essai le 23/12)
                lu = self.commandes.setdefault(ligne, nbtlib.parse_nbt(accolade + reste or "{}"))
                self.nbt[p] = nbtlib.Compound({k: v if k == "NeoForgeData" else copy.deepcopy(v) for k, v in lu.items()})
        elif mots[:3] == ["data", "merge", "block"]:
            self.nbt[" ".join(mots[3:6])].merge(nbtlib.parse_nbt(" ".join(mots[6:])))
        else:
            self.assert_(mots[0] in ("particle", "playsound"), ligne)

    @staticmethod
    def assert_(vrai, ligne):
        if not vrai:
            raise AssertionError(f"ligne que le petit monde ne sait pas lire : {ligne}")

    def servis(self, *joueurs, chacun=True):
        """La fin de la scène de ces joueurs, au même tick. Un casier marqué garde sa cape et note qui est servi à ce tour du donjon (4.47.0) ; sans
        marque, ou avec un mod plus ancien (chacun=False), la cape part avec le premier."""
        casier = self.nbt[self.CASIER]
        for j in joueurs:
            donnees = casier.setdefault("NeoForgeData", nbtlib.Compound())
            tour = self.scores.get((donnees.get("par_joueur"), "butin"), 0)
            if donnees.get("par_joueur_tour", 0) != tour:                # un tour en retard : le mod efface la liste
                donnees.pop("par_joueur_pris", None)
                donnees["par_joueur_tour"] = nbtlib.Int(tour)
            if not casier.get("Items") or j in donnees.get("par_joueur_pris", []):
                continue
            if chacun and "par_joueur" in donnees:
                donnees["par_joueur_pris"] = nbtlib.List[nbtlib.String]([*donnees.get("par_joueur_pris", []), j])
            else:
                casier["Items"], donnees["trouvee"] = nbtlib.List[nbtlib.Compound](), nbtlib.Byte(1)
            self.capes[j] = self.capes.get(j, 0) + 1


class TestTroisJoueursAuCasier(unittest.TestCase):
    """Le défaut à trois joueurs (Luca, 23/12), joué dans le petit monde : une cape chacun, un seul levier, et tout revient à la remise à zéro."""

    def monde(self, deja_joue=False):
        m = PetitMonde()
        if deja_joue:                                                    # le monde de Luca : un casier posé avant, plein et sans marque
            m.lance(f'setblock {m.CASIER} donjon:casier[facing=north,couleur=orange]{{Items:[{{Slot:13b,id:"{ds.CAPE}",count:1}}]}}')
        else:
            m.fonction("station_reset")
        m.scores["#vest", "station"] = 1
        m.tick(5)
        self.assertNotIn("station_cape_prise", m.appels)                  # tant que personne n'a sa cape, pas de levier
        return m

    def verifie(self, m, tours=1):
        self.assertEqual(m.capes, {"a": tours, "b": tours, "c": tours})
        self.assertEqual(m.appels.count("station_cape_prise"), tours)
        self.assertEqual(m.appels.count("station_cine_debut_levier_sas"), tours)
        self.assertTrue(m.blocs[m.LEVIER].startswith("donjon:levier_station["))

    def test_servis_un_par_un(self):
        m = self.monde()
        m.servis("a")
        m.tick()
        self.assertTrue(m.blocs[m.LEVIER].startswith("donjon:levier_station["))      # dès le premier servi
        for j in "bc":
            m.tick(30)
            m.servis(j)
        m.tick(30)
        self.verifie(m)

    def test_servis_tous_ensemble(self):
        m = self.monde()
        m.servis("a", "b", "c")
        m.tick(30)
        self.verifie(m)

    def attend_la_scene(self, m, au_plus=400):
        """Avance jusqu'à la scène du levier ; renvoie les ticks passés."""
        for n in range(1, au_plus):
            m.tick()
            if "station_cine_debut_levier_sas" in m.appels:
                return n
        self.fail("la scène du levier n'est jamais partie")

    def test_seul_la_scene_du_levier_part_une_seconde_apres_la_cape(self):
        """Rien ne change en solo : le levier dès la cape, sa scène une seconde après (le temps de rendre la vue au joueur, Luca, 16/12)."""
        m = self.monde()
        m.ouvre("a")
        m.tick(101)                                                      # la scène du mod finit : sa cape
        self.assertEqual(m.capes, {"a": 1})
        m.tick()
        self.assertEqual(m.appels.count("station_cape_prise"), 1)
        self.assertEqual(self.attend_la_scene(m), 19)

    def test_la_scene_du_levier_attend_que_tout_le_monde_ait_sa_cape(self):
        """À trois, chacun ouvre le casier à quelques secondes d'écart. Partie dès le premier servi, la scène arrachait les autres à la leur pendant
        un quart de seconde, et ils ne la voyaient pas (vu sur le serveur d'essai, 24/12). Même un clic juste avant qu'elle parte la retient."""
        for ecart in (15, 40, 80, 105, 115, 119):
            m = self.monde()
            for j in "abc":
                m.tick(ecart if m.capes or m.scenes else 0)
                m.ouvre(j)
            while m.scenes:
                self.assertNotIn("station_cine_debut_levier_sas", m.appels, ecart)
                self.assertEqual(m.blocs[m.LEVIER].startswith("donjon:levier_station["), "station_cape_prise" in m.appels)      # le levier, lui, n'attend pas
                m.tick()
            self.assertIn(self.attend_la_scene(m), (19, 20), ecart)
            m.tick(100)
            self.verifie(m)

    def test_le_levier_tire_pendant_l_attente_annule_sa_scene(self):
        """Le premier servi peut courir au levier pendant que les autres prennent leur cape : on ne montre plus un levier déjà tiré."""
        m = self.monde()
        m.ouvre("a")
        m.tick(60)
        m.ouvre("b")
        m.tick(60)
        self.assertEqual(m.capes, {"a": 1})
        m.blocs[m.LEVIER] = m.blocs[m.LEVIER].replace("powered=false", "powered=true")
        m.tick(200)
        self.assertEqual(m.appels.count("station_levier_sas"), 1)
        self.assertNotIn("station_cine_debut_levier_sas", m.appels)

    def test_un_retardataire_ne_rejoue_pas_la_scene(self):
        m = self.monde()
        m.servis("a")
        m.tick(30)
        m.ouvre("b")
        m.tick(200)
        self.assertEqual(m.capes, {"a": 1, "b": 1})
        self.assertEqual(m.appels.count("station_cine_debut_levier_sas"), 1)

    def test_une_remise_a_zero_pendant_l_attente_oublie_la_scene(self):
        m = self.monde()
        m.ouvre("a")
        m.tick(60)
        m.ouvre("b")
        m.tick(60)
        m.fonction("station_reset")
        m.tick(100)
        m.scores["#vest", "station"] = 1
        m.ouvre("c", survit=False)                                       # le mod ne donne rien à un joueur mort en pleine scène : toujours pas de levier
        m.tick(200)
        self.assertEqual(m.blocs[m.LEVIER], "minecraft:air")
        self.assertNotIn("station_cine_debut_levier_sas", m.appels)

    def test_un_deuxieme_clic_ne_donne_rien(self):
        m = self.monde()
        for j in "abcabc":
            m.servis(j)
            m.tick(30)
        self.verifie(m)

    def test_un_casier_deja_pose_sert_aussi_tout_le_monde(self):
        m = self.monde(deja_joue=True)
        m.servis("a", "b", "c")
        m.tick(30)
        self.verifie(m)

    def test_un_deuxieme_clic_ne_donne_rien_meme_avant_l_ouverture_du_vestiaire(self):
        """Vu sur le serveur d'essai : effacer la liste du mod tant que le Vestiaire est fermé redonnait une cape à chaque clic. Elle est au mod."""
        m = self.monde()
        m.scores["#vest", "station"] = 0
        for j in "abcabc":
            m.servis(j)
            m.tick(5)
        self.assertEqual(m.capes, {"a": 1, "b": 1, "c": 1})
        self.assertNotIn("station_cape_prise", m.appels)
        m.scores["#vest", "station"] = 1
        m.tick(30)
        self.verifie(m)

    def test_le_levier_apparait_dans_un_monde_jamais_remis_a_zero(self):
        """Le compteur de tours n'existe pas avant la première remise à zéro : le mod compte alors 0."""
        m = self.monde(deja_joue=True)
        self.assertNotIn(("station", "butin"), m.scores)
        m.servis("a")
        m.tick(30)
        self.assertEqual(m.appels.count("station_cape_prise"), 1)

    def test_le_levier_tire_ne_revient_pas_pour_les_suivants(self):
        m = self.monde()
        m.servis("a")
        m.tick(30)
        m.blocs[m.LEVIER] = m.blocs[m.LEVIER].replace("powered=false", "powered=true")
        m.tick()
        m.servis("b", "c")
        m.tick(30)
        self.verifie(m)
        self.assertEqual(m.appels.count("station_levier_sas"), 1)
        self.assertIn("powered=true", m.blocs[m.LEVIER])

    def test_la_remise_a_zero_redonne_une_cape_a_tous(self):
        m = self.monde()
        m.servis("a", "b", "c")
        m.tick(30)
        m.fonction("station_reset")
        self.assertEqual(m.blocs[m.LEVIER], "minecraft:air")
        m.scores["#vest", "station"] = 1
        m.tick(30)
        self.assertEqual(m.appels.count("station_cape_prise"), 1)         # le levier attend de nouveau un premier servi
        m.servis("c", "a")
        m.tick(30)
        m.servis("b")
        m.tick(30)
        self.verifie(m, tours=2)

    def test_le_casier_remis_a_zero_ne_garde_rien_du_tour_d_avant(self):
        """Ni la liste des servis, ni la marque « déjà trouvé » d'un mod plus ancien (le casier s'ouvrirait sans sa scène)."""
        neuf = nbtlib.parse_nbt(f'{{Items:[{{Slot:13b,id:"{ds.CAPE}",count:1}}],NeoForgeData:{{par_joueur:"station"}}}}')
        for chacun in (True, False):
            m = self.monde()
            for _ in range(2):
                m.servis("a", "b", chacun=chacun)
                m.tick(30)
                m.fonction("station_reset")
                m.tick()
                self.assertEqual(m.nbt[m.CASIER], neuf)
                m.scores["#vest", "station"] = 1

    def test_une_remise_a_zero_lancee_de_loin_redonne_aussi_une_cape(self):
        """Trop loin, la remise à zéro ne peut pas reposer le casier : il garde la liste du tour d'avant. Elle ne doit pas faire apparaître le levier."""
        m = self.monde()
        m.servis("a", "b", "c")
        m.tick(30)
        m.loin = {m.CASIER}
        m.fonction("station_reset")
        m.loin = set()                                                   # les joueurs reviennent dans le Hall
        m.tick(5)
        m.scores["#vest", "station"] = 1
        m.tick(30)
        self.assertEqual(m.appels.count("station_cape_prise"), 1)
        m.servis("a", "b", "c")
        m.tick(30)
        self.verifie(m, tours=2)

    def test_avec_un_mod_plus_ancien_le_sas_s_ouvre_encore(self):
        """Avant la 4.47.0 la cape part avec le premier : les autres n'en ont pas, mais le levier apparaît, comme avant."""
        m = self.monde()
        m.servis("a", "b", "c", chacun=False)
        m.tick(30)
        self.assertEqual(m.capes, {"a": 1})
        self.assertEqual(m.appels.count("station_cape_prise"), 1)


class TestButinDesCoffresVides(unittest.TestCase):
    """Luca, 18/12 : les coffres vides donnent un objet tire au hasard (roue, donjon 4.40.0), un par joueur, a chaque passage.
    Le mod tire lui-meme : chaque coffre vide porte la marque NeoForgeData.butin = "station", jamais de LootTable ; le casier de la cape jamais."""
    MARQUE = '{NeoForgeData:{butin:"station"}}'

    def coffres(self):
        salles = [p for p, b in TOUT.items() if b[0] == "donjon:coffre_station"]
        boss = [tuple(p) for k in ("c", "r") for p in INFOS2[k]["coffres_boss"]]
        return salles + boss + [tuple(INFOS["coffre_piscine"])]

    def test_les_quinze_coffres_sont_marques(self):
        tick = lignes("station_tick")
        cs = self.coffres()
        self.assertEqual(len(set(cs)), 15)
        for p in cs:
            q = ds.txt(p)
            self.assertIn(f"execute if loaded {q} if block {q} donjon:coffre_station unless data block {q} NeoForgeData.butin run data merge block {q} {self.MARQUE}", tick, p)

    def test_les_coffres_qui_apparaissent_naissent_marques(self):
        for p in [tuple(p) for k in ("c", "r") for p in INFOS2[k]["coffres_boss"]] + [tuple(INFOS["coffre_piscine"])]:
            poses = [l for n, t in F.items() if not n.startswith("station_coffre_") for l in t.splitlines() if l.startswith(f"setblock {ds.txt(p)} donjon:coffre_station[")]
            self.assertTrue(poses, p)
            for l in poses:
                self.assertTrue(l.endswith("]" + self.MARQUE), l)

    def test_regarnis_a_chaque_remise_a_zero(self):
        self.assertIn("scoreboard objectives add butin dummy", F["station_charger"])
        self.assertIn("scoreboard players add station butin 1", F["station_reset"])

    def test_ni_table_de_butin_ni_casier(self):
        for nom, texte in F.items():
            self.assertNotIn("LootTable:", texte.replace("LootTable et LootTableSeed", ""), nom)
        for l in (l for t in F.values() for l in t.splitlines() if ds.txt(INFOS["casier"]) in l):       # jamais la marque du butin (le compteur de tours, lui, sert à la cape)
            self.assertNotRegex(l, r"butin(_\w+)?:|NeoForgeData\.butin")


class TestAnguillesHorsDesLits(unittest.TestCase):
    """Luca, 11/12 : une anguille coincee dans un lit (les cuves montent au plafond) bloquait le verrou de la pompe A."""

    def test_aucun_monstre_de_la_salle_des_lits_ne_nait_dans_une_cuve(self):
        import station_salle_lits
        origine = [int(v) for v in ds.txt((0, 0, 0)).split()]
        for l in lignes("station_a3_monstres"):
            if not l.startswith("summon"):
                continue
            x, y, z = (float(v) - o for v, o in zip(l.split()[2:5], origine))
            for (x0, x1, z0, z1) in station_salle_lits.LITS:
                self.assertFalse(x0 <= x <= x1 + 1 and z0 <= z <= z1 + 1, l)

    def test_au_chargement_les_monstres_coinces_sortent_des_lits(self):
        self.assertIn("function atelier:station_a3_sortir_lits", F["station_charger"])
        self.assertEqual(sum(1 for l in lignes("station_a3_sortir_lits") if "tag=station_m_a3" in l and " run tp @s " in l), 3)


class TestVaguesPosteToutLeSol(unittest.TestCase):
    """Luca, 11/12 : aller devant la porte du Poste pendant les vagues comptait comme une sortie, tout mourait et le levier se relevait."""

    def test_chaque_case_du_poste_compte_comme_dedans(self):
        blocs = s2.tout()
        libre = lambda p: blocs.get(p) is None or blocs[p][0] in ("minecraft:air", "minecraft:water")
        a_voir, vus = [(147, 85, 50)], set()
        while a_voir:
            x, y, z = a_voir.pop()
            if (x, y, z) in vus or not (libre((x, y, z)) and libre((x, y + 1, z))) or libre((x, y - 1, z)):
                continue
            vus.add((x, y, z))
            a_voir += [(x + 1, y, z), (x - 1, y, z), (x, y, z + 1), (x, y, z - 1)]
        self.assertGreater(len(vus), 400)
        for (x, y, z) in vus:
            self.assertTrue(any(x0 <= x <= x1 and y0 <= y <= y1 and z0 <= z <= z1 for (x0, x1, y0, y1, z0, z1) in sl.ARENE_POSTE), (x, y, z))


class TestMonstresPlusDurs(unittest.TestCase):
    """Luca (11/12) : « c'est trop facile, on peut juste les ignorer ». Les sorties des salles restent fermees tant que leurs monstres vivent,
    une deuxieme vague, des groupes la ou il n'y en avait pas, des noyes plus rapides et plus forts."""
    VERROUS = {"pA": ("station_pompe_a", ("a3", "a4")), "col": ("station_b_ouvrir_3", ("b2",)), "pB": ("station_pompe_b", ("b3",)),
               "t1": ("station_c_trappe_1", ("c1",)), "pC": ("station_pompe_c", ("c3",))}

    def test_plus_aucune_sortie_n_attend_la_mort_des_monstres(self):
        """Luca, 12/12 : « on enleve l'obligation de tuer tous les monstres pour continuer, sauf pour la salle des vagues »."""
        for v, (fn, salles) in self.VERROUS.items():
            self.assertNotIn("station_v_", F[fn], fn)
            self.assertNotIn(f"{fn}_attend", F)
            for s in salles:
                self.assertNotIn("station_v_", F[f"station_{s}_monstres"], s)
            self.assertFalse(any(f"unless entity @e[tag=station_v_{v}]" in l for l in lignes("station_tick")), v)

    def test_un_verrou_qui_attendait_s_ouvre_dans_un_monde_deja_joue(self):
        for v, (fn, salles) in self.VERROUS.items():
            reveil = [l for l in lignes("station_tick") if f"#att_{v} station matches 1" in l]
            self.assertEqual(reveil, [f"execute if score #att_{v} station matches 1 run function atelier:{fn}_reveil"], v)
            self.assertIn(f"function atelier:{fn}", F[f"{fn}_reveil"])
            self.assertIn(f"scoreboard players set #att_{v} station 0", F["station_reset"])

    def test_les_vagues_attendent_toujours_la_mort_des_monstres(self):
        self.assertTrue(any("#vgr" in l for l in lignes("station_vagues_tick")))

    def test_les_monstres_ne_reapparaissent_pas(self):
        """Luca (11/12) : « les mobs reapparaissent trop vite, ils ne devraient pas ». Une seule vague."""
        self.assertFalse([n for n in F if n.endswith("_vague2")])

    def test_des_groupes_la_ou_il_n_y_avait_rien(self):
        for s in ("galerie_a", "collecteur_b", "rampe_d"):
            self.assertGreaterEqual(sum(1 for l in lignes(f"station_{s}_monstres") if l.startswith("summon")), 4, s)
        self.assertGreaterEqual(sum(1 for l in lignes("station_cuve_noyes") if l.startswith("summon")), 5)

    def test_les_noyes_sont_plus_rapides_et_plus_forts(self):
        for s in ("a3", "b2", "c1", "c3", "collecteur_b", "rampe_d"):
            noyes = [l for l in lignes(f"station_{s}_monstres") if l.startswith("summon minecraft:drowned")]
            self.assertTrue(noyes, s)
            for l in noyes:
                self.assertIn('{id:"minecraft:speed",amplifier:1', l)
                self.assertIn('{id:"minecraft:strength"', l)


class TestLeviathanRenforts(unittest.TestCase):
    """Luca (11/12) : « le boss final trop simple ». En 2e phase il appelle des anguilles et des noyes (le mod appelle le tag donjon:leviathan_phase2)."""

    def test_le_tag_de_phase_2_appelle_les_renforts(self):
        import donjon_station
        self.assertIn(("donjon", "leviathan_phase2", ["atelier:station_boss_renforts"]), donjon_station.ETIQUETTES)

    def test_des_renforts_dans_l_eau_pendant_le_combat_seulement(self):
        l = lignes("station_boss_renforts")
        self.assertTrue(l[0].startswith("execute unless score #boss station matches 1 run return"))
        invocations = [x for x in l if x.startswith("summon")]
        self.assertGreaterEqual(len(invocations), 6)
        self.assertTrue(any("donjon:anguille" in x for x in invocations) and any("minecraft:drowned" in x for x in invocations))
        import station_secteurs, station_logique
        T, R = station_secteurs.tout(), station_secteurs.construire()[1]["r"]
        bx, by, bz = R["boss"]
        for dx, dz in station_logique.RENFORTS:
            self.assertIn(T.get((bx + dx, by, bz + dz), ("",))[0], ("minecraft:water", "donjon:courant_station"), (dx, dz))


class TestVaguesDuPoste(unittest.TestCase):
    """Luca (11/12) : entre le scaphandrier et le Leviathan, des vagues facon « Call of Duty ». On tire le levier du Poste : la grille se ferme
    derriere (plus de sortie), 3 vagues de 8, 12 puis 16 monstres ; la derniere finie, la porte du Poste et la bonde (le raccourci) s'ouvrent."""

    def test_le_levier_lance_les_vagues_avant_d_ouvrir(self):
        l = lignes("station_levier_general")
        self.assertTrue(l[0].startswith("execute if score #vg station matches 1..3 run return"))
        self.assertTrue(l[1].startswith("execute if score #vg station matches 0 run return run function atelier:station_vagues_debut"))
        self.assertTrue([x for x in l if "station_cine_debut_bonde" in x])

    def test_trois_vagues_de_8_12_16(self):
        t = F["station_vagues_tick"]
        for v, n in ((1, 8), (2, 12), (3, 16)):
            self.assertIn(f"execute if score #vg station matches {v} run scoreboard players set #vgmax station {n}", t)
        self.assertIn("function atelier:station_vagues_fin", F["station_vague_finie"])
        fin = F["station_vagues_fin"]
        self.assertIn("scoreboard players set #vg station 4", fin)
        self.assertIn("function atelier:station_levier_general", fin)

    def test_toute_la_salle_aux_trous_est_l_arene(self):
        # Luca (11/12) : « 16 monstres dans un si petit endroit c'est pas bien » ; plus de grille sur les fosses, l'ancienne est retiree d'un monde deja joue
        self.assertFalse([x for x in lignes("station_vagues_debut") if "donjon:vanne_station" in x])
        self.assertGreaterEqual(len({p[0] for p in sl.POINTS_VAGUE}), 4)
        for fn in ("station_vagues_fin", "station_vagues_echec", "station_reset"):
            self.assertTrue([x for x in lignes(fn) if x.startswith("fill") and x.endswith("minecraft:air replace donjon:vanne_station")], fn)

    def test_les_monstres_apparaissent_sur_le_sol_du_poste(self):
        import station_logique as sl
        T = __import__("station_secteurs").tout()
        for p in sl.POINTS_VAGUE:
            self.assertTrue(any(b[0] <= p[0] <= b[1] and b[2] <= p[1] <= b[3] and b[4] <= p[2] <= b[5] for b in sl.ARENE_POSTE), p)
            self.assertEqual(T.get(p, ("minecraft:air",))[0], "minecraft:air", p)
            self.assertNotEqual(T.get((p[0], p[1] - 1, p[2]), ("minecraft:air",))[0], "minecraft:air", p)
        self.assertEqual(sum(1 for x in lignes("station_vague_un") if x.startswith("execute") and "summon" in x), 3 * len(sl.POINTS_VAGUE))

    def test_si_plus_personne_dans_le_poste_tout_repart_a_zero(self):
        self.assertTrue([x for x in lignes("station_tick") if "#vg station matches 1..3" in x and x.endswith("function atelier:station_vagues_echec")])
        e = F["station_vagues_echec"]
        self.assertIn("kill @e[tag=station_vg]", e)
        self.assertIn("scoreboard players set #vg station 0", e)
        self.assertIn("powered=false", e)

    def test_la_barre_dit_la_vague_et_les_monstres_restants(self):
        import json
        ligne = [x for x in lignes("station_vagues_tick") if x.startswith("bossbar set atelier:station_vagues name ")]
        self.assertEqual(len(ligne), 1)
        noms = [c.get("score", {}).get("name") for c in json.loads(ligne[0].split(" name ", 1)[1])]
        self.assertIn("#vg", noms)
        self.assertIn("#vgr", noms)

    def test_sans_texte_et_remis_a_zero(self):
        self.assertIn('bossbar add atelier:station_vagues ""', F["station_charger"])
        self.assertIn("scoreboard players set #vg station 0", F["station_reset"])
        self.assertIn("bossbar set atelier:station_vagues visible false", F["station_reset"])
        import station_logique as sl
        self.assertIn("#vg", sl.VARIABLES)
