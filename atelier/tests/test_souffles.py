# [claude-build]
"""La Tour des Souffles, version 1 (du Parvis a la salle des soufflets) : le parcours controle sur les blocs poses (a pied, a la nage, au
grappin), les mecanismes, les cinematiques, les courants du Puits et leurs vols simules, sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles
"""
import math
import os
import re
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import capture_retouches_souffles as capture  # noqa: E402
import donjon_souffles as ds  # noqa: E402
import souffles_grappin as grappin  # noqa: E402
import souffles_aile_b  # noqa: E402
import souffles_couronne  # noqa: E402
import souffles_explications  # noqa: E402
import souffles_logique  # noqa: E402
import souffles_puits as puits  # noqa: E402
import verif_souffles as verif  # noqa: E402
from suspendu_outils import AIR, lire_structure  # noqa: E402
from test_suspendu_cine import PARTICULES_1_21_1  # noqa: E402

PARTS, INFOS = ds.construire()
BLOCS = ds.tout(PARTS)
F = ds.fonctions(PARTS, INFOS)
RESSOURCES = Path(__file__).resolve().parent.parent / "donjon/arene/src/main/resources/assets/donjon/blockstates"
MARGE_MAIN = 4.5                                                                   # la portee de la main, en blocs


def lignes(nom):
    return [ligne for ligne in F[nom].splitlines() if ligne and not ligne.startswith("#")]


def cases(boite):
    x0, y0, z0, x1, y1, z1 = boite
    return [(x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)]


def dans(c, boite):
    return all(boite[i] <= c[i] <= boite[i + 3] for i in range(3))


def nom(c):
    return BLOCS.get(c, AIR)[0]


def etat(c):
    return dict(BLOCS[c][1])


POTERNE = (-7, 21, 29, 7, 27, 40)
GALERIE_HAUTE = (-54, 30, -18, -24, 40, 18)                                        # corniche haute et haut de la salle
ESCALIER = (-32, 21, -17, -28, 40, -13)                                            # derriere la grille
SOUFFLETS = (-53, 21, -17, -25, 23, 17)


def pres(atteint, cible, portee):
    """Des cases atteintes d'ou le centre du joueur est a `portee` du milieu de la case `cible`."""
    c = tuple(v + 0.5 for v in cible)
    return [a for a in atteint if math.dist((a[0] + 0.5, a[1] + 0.9, a[2] + 0.5), c) <= portee]


class TestParcours(unittest.TestCase):
    """Le chemin sur les blocs poses : ce qu'un joueur atteint depuis l'arrivee, selon ce qu'il porte."""

    @classmethod
    def setUpClass(cls):
        cls.tout = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True)
        cls.sans_grappin = verif.atteindre(BLOCS, INFOS, grappin=False, cape=True)
        cls.sans_cape = verif.atteindre(BLOCS, INFOS, grappin=True, cape=False)
        cls.avant_les_roues = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True, evenements=("la grille de la galerie",))

    def test_avec_le_grappin_et_la_cape_on_va_du_parvis_aux_soufflets(self):
        for etape in ("parvis", "poterne", "puits", "soufflets"):
            perche = INFOS["plateformes"][etape]["perche"]
            self.assertIn(tuple(math.floor(v) for v in perche[:3]), self.tout, etape)
        for roue in INFOS["roues"]:
            nage = [a for a in pres(self.tout, roue["pos"], 3.4) if nom(a) == "minecraft:water"]
            self.assertTrue(nage, f"aucune eau d'ou lancer la roue {roue['pos']}")
        self.assertTrue(pres(self.tout, INFOS["rappel"], MARGE_MAIN))
        for coffre in INFOS["coffres"]:
            self.assertTrue(pres(self.tout, coffre, MARGE_MAIN), coffre)

    def test_avant_les_deux_roues_ni_les_balcons_ni_la_corniche_haute_ni_l_escalier(self):
        self.assertFalse([c for c in self.avant_les_roues if c[1] >= 30][:8])
        self.assertFalse([c for c in self.avant_les_roues if dans(c, ESCALIER) or dans(c, GALERIE_HAUTE)][:8])

    def test_sans_le_grappin_on_reste_sur_le_parvis(self):
        ailleurs = [c for c in self.sans_grappin if c[2] < 50]
        self.assertFalse(ailleurs[:8])

    def test_sans_la_cape_on_s_arrete_a_la_poterne(self):
        self.assertIn(tuple(math.floor(v) for v in INFOS["plateformes"]["poterne"]["perche"][:3]), self.sans_cape)
        # la poterne, son bassin et le bout de galerie de son cote de la grille (z 26 et 27) ; rien au-dela, pertuis compris
        self.assertFalse([c for c in self.sans_cape if c[2] < 26][:8])

    def test_on_sort_de_chaque_bassin_sans_aucun_objet(self):
        departs = {"bassin de la poterne": (0, 13, 32), "le pied du pertuis": (0, 13, 15),
                   "la premiere fosse": (-46, 15, -7), "la seconde fosse": (-46, 15, 7)}
        for quoi, depart in departs.items():
            self.assertEqual(nom(depart), "minecraft:water", quoi)
            atteint = verif.atteindre(BLOCS, INFOS, grappin=False, cape=False, depart=depart)
            self.assertTrue([c for c in atteint if c[1] >= 21 and nom((c[0], c[1] - 1, c[2])) != "minecraft:water"], quoi)

    def test_le_bouton_de_la_grille_ne_se_touche_que_du_cote_du_puits(self):
        self.assertFalse(pres(self.sans_cape, INFOS["porte"]["bouton"], MARGE_MAIN + 0.5))
        self.assertTrue(pres(self.tout, INFOS["porte"]["bouton"], MARGE_MAIN))
        self.assertEqual(nom(INFOS["porte"]["bouton"]), "donjon:bouton_carillon")
        for c in INFOS["porte"]["cases"]:
            self.assertEqual(nom(c), "minecraft:iron_bars", c)

    def test_la_gorge_est_un_vide(self):
        leve = set(INFOS["pont"]["leve"])
        pleins = [c for c in cases((-14, -26, 41, 14, 27, 49)) if c not in leve and nom(c) not in ("minecraft:air", "donjon:nuage")]
        self.assertFalse(pleins[:8])

    def test_toute_eau_sous_le_seuil_de_chute_est_epargnee_par_le_rattrapage(self):
        oubliees = [p for p, b in BLOCS.items() if p[1] <= INFOS["chute"] and (b[0] == "minecraft:water" or dict(b[1]).get("waterlogged") == "true")
                    and not any(x0 <= p[0] <= x1 and z0 <= p[2] <= z1 for x0, z0, x1, z1 in INFOS["bassin"])]
        self.assertFalse(oubliees[:8])

    def test_le_pertuis_ramene_vers_la_poterne_sur_toute_sa_section_et_sans_fuite(self):
        pertuis = set(INFOS["pertuis"])
        self.assertEqual(pertuis, set(cases((-2, 13, 16, 2, 16, 29))))
        for c in pertuis:
            self.assertEqual(nom(c), "donjon:courant_pertuis", c)
            self.assertEqual((etat(c)["facing"], etat(c)["waterlogged"]), ("south", "true"), c)
            self.assertGreaterEqual(int(etat(c)["vitesse"]), 8, c)
        for x, y, z in pertuis:                                                    # ses flancs, son sol et sa voute sont pleins
            for q in ((x + 1, y, z), (x - 1, y, z), (x, y + 1, z), (x, y - 1, z)):
                if q not in pertuis:
                    self.assertNotIn(nom(q), ("minecraft:air", "minecraft:water"), q)


class TestGrappin(unittest.TestCase):
    def test_au_rez_de_chaussee_un_seul_ancrage_celui_de_la_poterne(self):
        self.assertEqual([p for p, b in BLOCS.items() if b[0] == "donjon:ancrage" and p[1] < 36], [INFOS["ancre"]])

    def tir(self, pieds):
        cible = tuple(v + 0.5 for v in INFOS["ancre"])
        return grappin.tir(grappin.monde(BLOCS), pieds, cible, [INFOS["ancre"]])

    def test_depuis_le_bord_du_parvis_et_le_point_d_arrivee_on_se_pose_dans_la_poterne(self):
        pleins = grappin.monde(BLOCS).solides
        departs = [(x + 0.5, 21.0, z + 0.5) for x in (-3, -2, 0, 2, 3) for z in (50, 52, 55, 58)
                   if (x, 21, z) not in pleins and (x, 22, z) not in pleins] + [INFOS["arrivee"][:3]]
        self.assertGreater(len(departs), 15)
        for pieds in departs:
            r = self.tir(pieds)
            self.assertEqual(r["fin"], "pose", (pieds, r))
            x, y, z = r["pieds"]
            self.assertAlmostEqual(y, 21.0, places=2, msg=(pieds, r))
            self.assertTrue(-7 <= x <= 7.7 and 35.3 <= z <= 40.7, (pieds, r))

    def test_le_point_d_arrivee_est_a_portee(self):
        self.assertLessEqual(math.dist(INFOS["arrivee"][:3], tuple(v + 0.5 for v in INFOS["ancre"])), grappin.PORTEE - 2)


class TestAccroches(unittest.TestCase):
    def test_leviers_boutons_et_portes_reposent_sur_un_bloc_plein(self):
        """Vu sur le serveur d'essai : posee sur une colonne (plus etroite qu'un bloc), une cloche tombe a la pose."""
        pleins = {"donjon:pierre_blonde", "minecraft:smooth_quartz", "minecraft:quartz_block", "donjon:carreaux_bassin", "minecraft:moss_block"}
        poses = [p for p, b in BLOCS.items() if (b[0] in ("donjon:bouton_carillon", "donjon:levier_girouette") and dict(b[1])["face"] == "floor")
                 or (b[0] == "minecraft:iron_door" and dict(b[1])["half"] == "lower")]
        self.assertGreaterEqual(len(poses), 5)
        for x, y, z in poses:
            self.assertIn(nom((x, y - 1, z)), pleins, (x, y, z))


class TestPoterneEtGalerie(unittest.TestCase):
    def test_le_levier_baisse_le_pont_dix_secondes(self):
        pont = INFOS["pont"]
        q = ds.txt(pont["levier"])
        self.assertIn(f"execute if score #pont souffles matches 0 if block {q} donjon:levier_girouette[powered=true] run function atelier:souffles_pont_baisse",
                      lignes("souffles_tick"))
        self.assertIn("scoreboard players set #pont souffles 200", lignes("souffles_pont_baisse"))
        self.assertTrue(any(l.startswith("setblock ") and "donjon:levier_girouette" in l and "powered=false" in l for l in lignes("souffles_pont_leve")))
        for c in pont["baisse"]:
            self.assertEqual(nom(c), "minecraft:air", c)
        self.assertEqual({c[2] for c in pont["baisse"]}, set(range(41, 50)))
        self.assertEqual({c[1] for c in pont["baisse"]}, {20})
        for c in pont["leve"]:
            self.assertEqual(nom(c), "minecraft:spruce_planks", c)

    def test_la_grille_s_ouvre_cinq_secondes_et_ne_se_referme_sur_personne(self):
        q = ds.txt(INFOS["porte"]["bouton"])
        self.assertIn(f"execute if score #porte souffles matches 0 if block {q} donjon:bouton_carillon[powered=true] run function atelier:souffles_porte_ouvre",
                      lignes("souffles_tick"))
        self.assertIn("scoreboard players set #porte souffles 100", lignes("souffles_porte_ouvre"))
        ferme = lignes("souffles_porte_ferme")
        self.assertTrue(any(l.startswith("execute if entity @a[") and l.endswith("run scoreboard players set #porte souffles 20") for l in ferme))
        self.assertTrue(any(l.startswith("execute unless entity @a[") and "minecraft:iron_bars" in l for l in ferme))


class TestSoufflets(unittest.TestCase):
    def test_deux_roues_noyees_a_l_arret(self):
        self.assertEqual(len(INFOS["roues"]), 2)
        for roue in INFOS["roues"]:
            p = roue["pos"]
            self.assertEqual(nom(p), "donjon:roue_aubes")
            e = etat(p)
            self.assertEqual((e["lancee"], e["fixee"], e["waterlogged"]), ("false", "false", "true"))
            self.assertEqual(nom((p[0], p[1] + 1, p[2])), "minecraft:water")
        a, b = (r["pos"] for r in INFOS["roues"])
        self.assertGreater(math.dist(a, b), 12)                                    # un tourbillon n'en lance qu'une

    def test_la_reussite_demande_les_deux_roues_ensemble_et_n_arrive_qu_une_fois(self):
        a, b = (ds.txt(r["pos"]) for r in INFOS["roues"])
        attendu = (f"execute if score #souffle souffles matches 0 if block {a} donjon:roue_aubes[lancee=true] if block {b} "
                   "donjon:roue_aubes[lancee=true] run function atelier:souffles_reussite")
        self.assertIn(attendu, lignes("souffles_tick"))
        r = lignes("souffles_reussite")
        self.assertIn("scoreboard players set #souffle souffles 1", r)
        self.assertIn("scoreboard players set #etape souffles 2", r)
        for roue in INFOS["roues"]:
            self.assertTrue(any(l.startswith(f"setblock {ds.txt(roue['pos'])} donjon:roue_aubes[") and "fixee=true" in l and "lancee=true" in l
                                and "waterlogged=true" in l for l in r), roue)
        self.assertIn("function atelier:souffles_corniche_on", r)

    def test_la_grille_de_l_escalier_ne_s_ouvre_qu_apres_la_reussite(self):
        for c in INFOS["grille"]:
            self.assertEqual(nom(c), "minecraft:iron_bars", c)
        self.assertIn("schedule function atelier:souffles_escalier", F["souffles_reussite"])
        ouvre = F["souffles_grille"]
        self.assertIn("minecraft:air", ouvre)
        appels = [n for n, t in F.items() if "function atelier:souffles_grille" in t]
        self.assertTrue(appels)
        for n in appels:                                                           # la cinematique de l'escalier, ou son remplacement
            self.assertRegex(n, r"^souffles_(escalier|cine_escalier)$")
        self.assertIn("minecraft:iron_bars", F["souffles_reset"] + F.get("souffles_grille_fermer", ""))

    def test_les_noyes_ne_viennent_qu_une_fois_et_restent(self):
        self.assertTrue(any(l.startswith("execute if score #noyes souffles matches 0 if entity @a[") and l.endswith("run function atelier:souffles_noyes")
                            for l in lignes("souffles_tick")))
        n = lignes("souffles_noyes")
        self.assertIn("scoreboard players set #noyes souffles 1", n)
        invocations = [l for l in n if l.startswith("summon minecraft:drowned ")]
        self.assertEqual(len(invocations), 4)                                   # doubles (Luca, 9/12)
        self.assertTrue(all("PersistenceRequired:1b" in l for l in invocations))
        self.assertIn("difficulty normal", lignes("souffles_pose_fin"))
        self.assertEqual(ds.options(INFOS)["difficulte"], 2)

    def test_la_cloche_de_rappel_ramene_au_fond_du_puits(self):
        p = INFOS["rappel"]
        self.assertEqual((nom(p), etat(p)["rappel"]), ("donjon:bouton_carillon", "true"))
        self.assertIn(f"if block {ds.txt(p)} donjon:bouton_carillon[powered=true]", F["souffles_tick"])
        self.assertIn("souffles_rappel", F["souffles_tick"])
        x, y, z = ds.monde(INFOS["plateformes"]["puits"]["perche"][:3])
        self.assertIn(f"tp @s {x} {y} {z}", F["souffles_rappel"])

    def test_le_courant_haut_des_soufflets_dort_puis_se_leve(self):
        c = INFOS["corniche_souffle"]
        for p in cases(c["boite"]):
            self.assertEqual(BLOCS.get(p, AIR), AIR, p)
        self.assertIn("donjon:courant_air[facing=up", F["souffles_corniche_on"])
        self.assertIn("replace donjon:courant_air", F["souffles_corniche_off"])
        self.assertIn("function atelier:souffles_corniche_off", lignes("souffles_reset"))


class TestCoffres(unittest.TestCase):
    def test_chaque_coffre_peut_s_ouvrir_rien_de_plein_au_dessus(self):
        # un coffre sous un bloc plein ne s'ouvre pas (vu en jeu le 3/12 : la niche immergee de la Citerne)
        coffres = [c for c in BLOCS if nom(c) == "donjon:coffre_souffles"]
        for texte in F.values():
            for m in re.finditer(r"setblock (-?\d+) (-?\d+) (-?\d+) donjon:coffre_souffles", texte):
                coffres.append(tuple(int(v) - o for v, o in zip(m.groups(), ds.ORIGINE)))
        self.assertGreaterEqual(len(coffres), 11)
        libre = ("minecraft:air", "minecraft:water", "minecraft:light")
        self.assertEqual([c for c in coffres if nom((c[0], c[1] + 1, c[2])) not in libre], [])


class TestObjectifEtKit(unittest.TestCase):
    def test_l_etape_avance_au_fond_du_puits(self):
        self.assertIn("scoreboard players set #etape souffles 1", F["souffles_puits_atteint"])

    def test_la_tour_ne_donne_ni_ne_retire_l_equipement_des_joueurs(self):
        # Luca (10/12) : c'est le troisieme donjon, chacun vient avec son grappin, sa cape et son equipement ; le kit du Parvis ne ferait
        # qu'un doublon, et ses « clear » videraient ce qu'ils apportent.
        self.assertNotIn("souffles_kit", F)
        for n, texte in F.items():
            self.assertNotIn("souffles_kit", texte, n)
            for objet in ("donjon:grappin", "donjon:cape_lestee", "minecraft:iron_sword", "minecraft:cooked_beef"):
                self.assertFalse(re.search(r"\bgive \S+ " + objet, texte), (n, objet))
            self.assertFalse(re.search(r"\bclear \S+ donjon:(grappin|cape_lestee|paravoile)", texte), n)
        for n, texte in F.items():
            for ligne in texte.splitlines():
                self.assertFalse(re.search(r"\bgive \S+ donjon:paravoile", ligne), n)      # jamais donnee : on la prend dans le coffre du Nid
                if "with donjon:paravoile" in ligne:
                    self.assertEqual(n, "souffles_paravoile_coffre")

    def test_aucun_raccourci_d_essai(self):
        self.assertFalse([n for n in F if n.startswith("souffles_va_") or n == "souffles_panneaux"])
        # les retouches de Luca (atelier/donjon/souffles_retouches.json) en font partie : sans ce fichier, ce n'est pas sa Tour
        self.assertEqual(sorted(PARTS),
                         ["souffles_aile_a", "souffles_aile_b", "souffles_aile_c", "souffles_couronne", "souffles_etage1", "souffles_etage2",
                          "souffles_etage3", "souffles_nuages", "souffles_pied", "souffles_puits", "souffles_retouches"])
        poses = {b[0] for b in BLOCS.values()}
        self.assertNotIn("minecraft:stone_button", poses)
        self.assertNotIn("minecraft:oak_sign", poses)
        self.assertNotIn("minecraft:ladder", poses)

    def test_les_exports_sont_ceux_du_generateur(self):
        """Sept pieces de atelier/exports etaient restees celles d'une version d'avant (9 111 cases d'ecart pour le Puits)."""
        exports = Path(__file__).resolve().parent.parent / "exports"
        for n, coin in ds.places(PARTS):
            pose = lire_structure(exports / f"{n}.nbt", coin) if (exports / f"{n}.nbt").exists() else {}
            self.assertEqual(sum(pose.get(p) != PARTS[n].get(p) for p in pose.keys() | PARTS[n].keys()), 0, n)


class TestCinematiques(unittest.TestCase):
    # toutes les scenes de la Tour (10/12 : une par etape, pour comprendre sans texte) ; les dix premieres ne doivent jamais disparaitre
    SCENES = tuple(sorted(n[len("souffles_cine_debut_"):] for n in F if n.startswith("souffles_cine_debut_")))
    # « soufflets » est partie le 12/12 (Luca : une fois les deux roues enclenchees, « montre juste la porte des escaliers qui s'ouvre »)
    PREMIERES = ("parvis", "puits", "escalier", "galerie", "rotors", "citerne", "carillon", "seraphin", "envol")

    def test_les_deux_roues_ne_montrent_que_la_porte_de_l_escalier(self):
        reussite = lignes("souffles_reussite")
        self.assertFalse([l for l in reussite if "souffles_cine_debut" in l])
        self.assertIn("schedule function atelier:souffles_escalier 20t", reussite)
        self.assertNotIn("souffles_cine_soufflets", F)
        self.assertIn("function atelier:souffles_cine_debut_escalier", F["souffles_escalier"])

    def test_les_dix_scenes_existent(self):
        self.assertGreaterEqual(len(self.SCENES), 30)
        for s in self.PREMIERES:
            self.assertIn(f"souffles_cine_debut_{s}", F)
            self.assertIn(f"souffles_cine_{s}", F)
        self.assertIn("execute if score #t cine matches 1.. run function atelier:souffles_cine_cadre", lignes("souffles_tick"))
        self.assertFalse([n for n, t in F.items() if "station_" in t or n.startswith("station")])

    def test_la_camera_ne_tourne_pas_ne_frole_pas_le_demi_tour_et_ne_traverse_aucun_mur(self):
        libres = ("minecraft:air", "minecraft:light", "donjon:nuage", "donjon:lierre_rideau", "donjon:cerisier_grappe",
                  "donjon:racines_pendantes", "minecraft:water")
        for s in self.SCENES:
            images = [tuple(float(v) for v in m) for m in
                      re.findall(r"tp @e\[type=minecraft:item_display,tag=cine_cam\] (\S+) (\S+) (\S+) (\S+) (\S+)", F[f"souffles_cine_{s}"])]
            self.assertGreater(len(images), 60, s)
            lacets, tangages = {round(i[3]) for i in images}, {round(i[4]) for i in images}
            self.assertEqual((len(lacets), len(tangages)), (1, 1), (s, lacets, tangages))
            self.assertLess(abs(images[0][3]), 170, s)
            self.assertGreater(images[0][4], -80, s)
            for x, y, z, _, _ in images:                                           # un affichage de taille nulle : ses yeux sont a ses pieds
                c = (math.floor(x - ds.ORIGINE[0]), math.floor(y - ds.ORIGINE[1]), math.floor(z - ds.ORIGINE[2]))
                self.assertIn(nom(c), libres, (s, c))

    def test_la_camera_ne_se_voit_jamais_meme_d_un_spectateur(self):
        # Luca (2/12) a vu l'armor stand de la camera dans la premiere cinematique : un spectateur voit les entites invisibles (en fantome),
        # et son mod de vue a l'epaule (Shoulder Surfing) detache la vue de l'entite regardee, qui se dessine alors. Un item_display sans objet
        # ne dessine rien ; teleport_duration le fait glisser d'une image a l'autre, comme le faisait le porte-armure (sinon : des saccades).
        self.assertEqual([n for n, t in F.items() if "armor_stand" in t], [])
        for s in self.SCENES:
            invocations = [l for l in lignes(f"souffles_cine_debut_{s}") if l.startswith("summon ")]
            self.assertEqual(len(invocations), 1, s)
            self.assertTrue(invocations[0].startswith("summon minecraft:item_display "), s)
            self.assertIn('Tags:["cine_cam"]', invocations[0], s)
            self.assertIn("teleport_duration:3", invocations[0], s)
            self.assertNotIn("item:", invocations[0], s)                           # rien a dessiner
        self.assertIn("kill @e[type=minecraft:item_display,tag=cine_cam]", lignes("souffles_cine_fin"))
        self.assertIn("spectate @e[type=minecraft:item_display,tag=cine_cam,limit=1]", lignes("souffles_cine_joueur"))
        self.assertTrue(any("unless entity @e[type=minecraft:item_display,tag=cine_cam,distance=..1.5]" in l for l in lignes("souffles_cine_cadre")))

    def test_le_parvis_attend_que_le_joueur_soit_arrive(self):
        self.assertIn("function atelier:souffles_prevoir_parvis", F["souffles_arrivee"])
        self.assertNotIn("souffles_cine_debut_parvis", F["souffles_arrivee"])
        self.assertIn("execute if score #parvis souffles matches 1 if score #t cine matches 0 run function atelier:souffles_cine_debut_parvis",
                      lignes("souffles_tick"))
        tick = lignes("souffles_tick")
        self.assertLess(tick.index("execute unless score #pret souffles matches 1 run return 0"),
                        next(i for i, l in enumerate(tick) if "souffles_arrivee" in l))

    def test_une_scene_deja_en_cours_n_empeche_pas_l_escalier_de_s_ouvrir(self):
        escalier = lignes("souffles_escalier")
        self.assertIn("scoreboard players operation #libre cine = #t cine", escalier)
        self.assertIn("execute if score #libre cine matches 0 run function atelier:souffles_cine_debut_escalier", escalier)
        self.assertIn("execute unless score #libre cine matches 0 run function atelier:souffles_grille", escalier)

    def test_la_remise_a_zero_arrete_la_scene_en_cours(self):
        self.assertIn("function atelier:souffles_cine_fin", lignes("souffles_reset"))
        self.assertIn("scoreboard objectives add cine dummy", F["souffles_charger"])
        self.assertIn("scoreboard objectives add cine_mode dummy", F["souffles_charger"])


class TestCourants(unittest.TestCase):
    def test_cinq_courants_quatre_du_grand_souffle_et_le_petit(self):
        self.assertEqual(sorted(c["groupe"] for c in INFOS["courants"]), ["grand"] * 4 + ["petit"])

    def test_chaque_courant_fait_au_moins_3_par_2_en_travers_et_24_blocs_au_plus(self):
        for c in INFOS["courants"]:
            x0, y0, z0, x1, y1, z1 = c["boite"]
            petit, grand = sorted((x1 - x0 + 1, z1 - z0 + 1))
            self.assertGreaterEqual(grand, 3, c["nom"])
            self.assertGreaterEqual(petit, 2, c["nom"])
            self.assertLessEqual(y1 - y0 + 1, 24, c["nom"])

    def test_le_haut_depasse_le_perchoir_vise_de_six_blocs_sans_monter_de_plus_de_24(self):
        for c in INFOS["courants"]:
            arrivee, depart = INFOS["plateformes"][c["arrivee"]], INFOS["plateformes"][c["depart"]]
            dessus = c["boite"][4] + 1                                                  # la face haute du dernier bloc
            self.assertEqual(dessus - (arrivee["y"] + 1), puits.MARGE, c["nom"])        # pieds sur le perchoir : un bloc au-dessus de son sol
            self.assertLessEqual(dessus - (depart["y"] + 1), 24, c["nom"])

    def test_les_cases_des_courants_sont_vides_dans_les_structures(self):
        for c in INFOS["courants"]:
            pris = {p: BLOCS[p] for p in cases(c["boite"]) if BLOCS.get(p, AIR) not in (AIR,)}
            self.assertFalse(pris, f"{c['nom']} : {list(pris.items())[:5]}")

    def test_aucune_bouche_visible(self):
        self.assertFalse([b for b in BLOCS.values() if "bouche_" in b[0]])
        for n, texte in F.items():
            self.assertNotIn("bouche_", texte, n)

    def test_chaque_courant_a_son_temoin_visible_du_depart_et_change_avec_lui(self):
        for c in INFOS["courants"]:
            t = c["temoin"]
            self.assertEqual(BLOCS[t][0], "donjon:manche_a_air", c["nom"])
            depart = INFOS["plateformes"][c["depart"]]["saut"]
            self.assertLessEqual(math.hypot(t[0] + 0.5 - depart[0], t[2] + 0.5 - depart[1]), 24, c["nom"])
            x0, _, z0, x1, _, z1 = c["boite"]
            self.assertLessEqual(math.hypot((x0 + x1 + 1) / 2 - depart[0], (z0 + z1 + 1) / 2 - depart[1]), 24, c["nom"])
            marche, arret = f"souffles_{c['groupe']}_on", f"souffles_{c['groupe']}_off"
            coin = ds.txt((x0, c["boite"][1], z0))
            self.assertTrue(any(l.startswith(f"fill {coin} ") and "donjon:courant_air[facing=up,force=2]" in l for l in lignes(marche)), c["nom"])
            self.assertIn(f"setblock {ds.txt(t)} donjon:manche_a_air[facing={c['temoin_face']},force=2]", lignes(marche))
            self.assertTrue(any(l.startswith(f"fill {coin} ") and l.endswith("replace donjon:courant_air") for l in lignes(arret)), c["nom"])
            self.assertIn(f"setblock {ds.txt(t)} donjon:manche_a_air[facing={c['temoin_face']},force=0]", lignes(arret))

    def test_tous_les_courants_dorment_au_depart(self):
        reset = lignes("souffles_reset")
        self.assertIn("function atelier:souffles_grand_off", reset)
        self.assertIn("function atelier:souffles_petit_off", reset)
        self.assertNotIn("function atelier:souffles_petit_on", "\n".join(F.values()))
        tick = "\n".join(lignes("souffles_tick"))
        self.assertEqual(len(INFOS["leviers_grand"]), 1)                           # celui de la corniche (hors d'atteinte sans la paravoile)
        for p in INFOS["leviers_grand"]:
            self.assertIn(f"if block {ds.txt(p)} donjon:levier_girouette[powered=true]", tick)


class TestDecorDuPied(unittest.TestCase):
    """Les defauts vus au premier passage du pilote (1/12)."""

    def test_plus_d_eau_au_pied_de_l_arbre_rien_que_la_bouche_du_pertuis(self):
        """Luca (12/12) : « enlever l'eau au pied de l'arbre central », tout le bassin. Il ne reste que le puisard ou debouche le pertuis."""
        bouche = set(cases((-2, 13, 13, 2, puits.EAU_HAUT, 15)))
        for c in bouche:
            self.assertEqual(nom(c), "minecraft:water", c)
        eau = [(x, y, z) for x in range(-17, 18) for z in range(-17, 18) for y in range(puits.EAU_BAS - 1, puits.SOL + 2)
               if math.hypot(x, z) < puits.R_BASSIN + 1 and (x, y, z) not in bouche and nom((x, y, z)) == "minecraft:water"]
        self.assertFalse(eau[:8])

    def test_le_fond_du_puits_est_un_sol_a_une_demi_marche_puis_une_autre_du_chemin_de_ronde(self):
        libres = ("minecraft:air", "donjon:parterre", "donjon:courant_air")
        sol = [(x, z) for x in range(-16, 17) for z in range(-16, 17)
               if puits.R_TRONC + 1.5 < math.hypot(x, z) < puits.R_BASSIN - 1 and not (-2 <= x <= 2 and 13 <= z <= 15)]
        for x, z in sol:
            self.assertNotIn(nom((x, puits.EAU_HAUT, z)), ("minecraft:air", "minecraft:water"), (x, z))
        couverts = [(x, z) for x, z in sol if nom((x, puits.EAU_HAUT + 1, z)) not in libres]
        self.assertLess(len(couverts), len(sol) // 10, couverts[:8])                       # quelques racines, pas un fouillis
        bord = [(x, z) for x in range(-16, 17) for z in range(-16, 17) if puits.R_BASSIN - 1 <= math.hypot(x, z) < puits.R_BASSIN
                and not (-3 <= x <= 3 and z >= 12)]
        for x, z in bord:                                                                  # la margelle en demi-marche : sans sauter
            b = BLOCS[(x, puits.SOL, z)]
            self.assertEqual((b[0], etat((x, puits.SOL, z)).get("type")), ("donjon:margelle_blanche", "bottom"), (x, z))
        self.assertFalse([c for c in cases((-17, puits.SOL + 1, -17, 17, puits.SOL + 1, 17)) if nom(c) == "donjon:margelle_blanche"][:8])
        atteint = verif.atteindre(BLOCS, INFOS, grappin=False, cape=False, depart=(-10, puits.EAU_HAUT + 1, 0))
        self.assertIn((0, puits.SOL + 1, 17), atteint)                                    # du fond, a pied, jusqu'au perchoir du Puits

    def test_la_salle_des_soufflets_est_en_pierre_blonde_vue_de_dehors(self):
        x0, _, z0, z1 = -54, -24, -18, 18
        bx0, bx1, bz0, bz1 = souffles_aile_b.HALL                  # la Fosse (aile B) remplace la peau de ce pan de mur : il est de pierre blonde vu d'elle
        dehors = [(x0 - 1, y, z) for y in range(22, 41) for z in range(z0, z1 + 1) if not (bx0 <= x0 - 1 <= bx1 and bz0 <= z <= bz1)]
        dehors += [(x, y, z) for y in range(22, 41) for x in range(x0, -33) for z in (z0 - 1, z1 + 1)]
        autres = [c for c in dehors if nom(c) not in ("donjon:pierre_blonde", "donjon:colonne_blonde", "donjon:enduit_ciel",
                                                      "donjon:margelle_blanche")]
        self.assertFalse(autres[:8])


def images(scene):
    """Les images d'une cinematique, en coordonnees du gabarit : [(x, y, z, lacet, tangage)]."""
    vues = re.findall(r"tp @e\[type=minecraft:item_display,tag=cine_cam\] (\S+) (\S+) (\S+) (\S+) (\S+)", F[f"souffles_cine_{scene}"])
    return [(float(x) - ds.ORIGINE[0], float(y) - ds.ORIGINE[1], float(z) - ds.ORIGINE[2], float(a), float(b)) for x, y, z, a, b in vues]


def rien_devant(oeil, but, case_but):
    """Aucun bloc (hors l'air et les lumieres invisibles) entre `oeil` et `but`, la case visee mise a part."""
    n = int(math.dist(oeil, but) / 0.1) + 1
    for k in range(1, n):
        c = tuple(math.floor(oeil[i] + (but[i] - oeil[i]) * k / n) for i in range(3))
        if c != case_but and nom(c) not in ("minecraft:air", "minecraft:light"):
            return False
    return True


class TestRetouchesDeDecor(unittest.TestCase):
    """Les trois faiblesses vues sur les photos du pilote (1/12) : Luca demande de les corriger."""

    # la cinematique des soufflets est partie le 12/12 (Luca : apres les deux roues, seule la porte de l'escalier) ; son test avec elle

    def test_les_soufflets_sont_sur_des_socles_devant_un_orgue(self):
        for s in INFOS["soufflets"]:
            x, y, z = s["pos"]
            self.assertEqual(nom((x, y - 1, z)), "donjon:pierre_blonde", s)
        self.assertGreaterEqual(len(INFOS["tuyaux"]), 12)
        for tuyau in INFOS["tuyaux"]:
            self.assertEqual(nom(tuyau["pos"]), "donjon:tuyau_orgue", tuyau)

    def test_la_cage_de_l_escalier_est_habillee(self):
        faces = [(x, y, -12) for x in range(-33, -26) for y in range(21, 41)]
        faces += [(x, y, z) for x in (-33, -27) for y in range(21, 41) for z in range(-17, -12)]
        self.assertGreaterEqual(sum(nom(c) == "donjon:garde_corps" for c in faces), 16)          # des fenetres
        for x in (-33, -27):                                                                     # des colonnes aux angles
            self.assertEqual({nom((x, y, -12)) for y in range(21, 41)}, {"donjon:colonne_blonde"})
        self.assertEqual({nom((x, 24, -12)) for x in (-31, -29)}, {"donjon:arc_blond"})          # une arche sur la porte
        self.assertEqual({nom((x, 23, -12)) for x in (-32, -28)}, {"donjon:dalle_lumineuse"})    # et deux lumieres
        self.assertTrue(any(nom((x, y, -11)) == "donjon:lierre_rideau" for x in range(-33, -26) for y in range(30, 41)))

    def test_la_salle_vue_de_dehors_a_des_fenetres_du_relief_et_un_jardin_sur_le_toit(self):
        self.assertGreaterEqual(sum(nom((x, y, 19)) == "donjon:enduit_ciel" for x in range(-54, -23) for y in range(25, 38)), 100)
        self.assertEqual(nom((-48, 30, 20)), "donjon:colonne_blonde")                            # les pilastres avancent
        dessus = cases((-54, 42, -18, -24, 56, 18))
        self.assertGreaterEqual(sum(nom(c) == "minecraft:grass_block" for c in dessus), 500)
        self.assertGreaterEqual(sum(nom(c) == "minecraft:cherry_leaves" for c in dessus), 40)


class TestMonde(unittest.TestCase):
    def test_le_bassin_est_sous_tous_les_balcons_interieurs(self):
        for n, p in INFOS["plateformes"].items():
            if not p.get("au_dessus_du_bassin"):
                continue
            x0, x1, z0, z1 = p["boite"]
            dedans = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)
                      if math.hypot(x, z) < puits.R_BASSIN - 0.5 and (x, p["y"], z) in BLOCS]
            self.assertTrue(dedans, n)
            for x, z in dedans:
                for y in range(puits.EAU_HAUT + 1, p["y"]):
                    self.assertIn(BLOCS.get((x, y, z), AIR)[0],
                                  ("minecraft:air", "donjon:racines_pendantes", "donjon:cerisier_grappe", "donjon:lierre_rideau",
                                   "donjon:parterre", "donjon:margelle_blanche", "donjon:courant_air"), (n, x, y, z))
                # sans degats de chute dans la Tour, on se pose sur le sol du Puits (l'eau est partie le 12/12), ou dans le puisard
                if not (-2 <= x <= 2 and 13 <= z <= 15):
                    self.assertNotIn(BLOCS.get((x, puits.EAU_HAUT, z), AIR)[0], ("minecraft:air", "minecraft:water"), (n, x, z))

    def test_chaque_point_ou_l_on_envoie_un_joueur_est_sur_un_sol_et_degage(self):
        points = [INFOS["arrivee"]] + [p["perche"] for p in INFOS["plateformes"].values()]
        for x, y, z, _ in points:
            case = (math.floor(x), math.floor(y), math.floor(z))
            self.assertNotEqual(BLOCS.get((case[0], case[1] - 1, case[2]), AIR), AIR, case)
            for dy in (0, 1):
                self.assertIn(BLOCS.get((case[0], case[1] + dy, case[2]), AIR), (AIR,), (case, dy))

    def test_les_blocs_du_mod_existent_avec_ces_etats(self):
        connus = {p.stem for p in RESSOURCES.glob("*.json")}
        for n, props in set(BLOCS.values()):
            if n.startswith("donjon:"):
                self.assertIn(n.split(":")[1], connus, n)
        for texte in F.values():
            for m in re.finditer(r"(?<!give @s )(?<!with )donjon:([a-z_]+)\[", texte):            # (un objet donne ou range n'est pas un bloc)
                self.assertIn(m.group(1), connus)

    def test_aucun_texte_en_jeu_ne_parle_de_points_cardinaux(self):
        textes = [m.group(1) for f in F.values() for m in re.finditer(r'"text":"([^"]*)"', f)]
        self.assertTrue(textes)
        for t in textes:
            self.assertNotRegex(t.lower(), r"\b(nord|sud|ouest)\b|(l'|côté )est\b", t)

    def test_toutes_les_cases_tiennent_sous_la_hauteur_du_monde_et_dans_l_emprise(self):
        ys = [p[1] + ds.ORIGINE[1] for p in BLOCS]
        self.assertGreaterEqual(min(ys), -64)
        self.assertLess(max(ys), 320)
        bas, haut = ds.BORNES
        self.assertFalse([p for p in BLOCS if not dans(p, (*bas, *haut))][:8])


class TestFonctions(unittest.TestCase):
    def test_une_porte_en_fer_qu_on_ouvre_ne_lache_pas_son_objet(self):
        """Luca (10/12) : « quand on l'ouvre ça casse la porte et on récupère l'item porte en fer ». Retirer le haut d'une porte casse le
        bas (plus rien au-dessus), et c'est le bas qui lâche l'objet ; retirer le bas d'abord ne fait tomber que le haut, qui ne lâche rien."""
        import re
        vues = 0
        for fonction, texte in F.items():
            lignes_f = texte.splitlines()
            for i, l in enumerate(lignes_f):
                m = re.match(r"setblock (-?\d+) (-?\d+) (-?\d+) minecraft:iron_door\[.*half=upper", l)
                if not m:
                    continue
                x, y, z = map(int, m.groups())
                haut, bas = f"setblock {x} {y} {z} minecraft:air", f"setblock {x} {y - 1} {z} minecraft:air"
                avant = lignes_f[:i]
                if haut in avant:
                    vues += 1
                    self.assertIn(bas, avant, fonction)
                    self.assertLess(avant.index(bas), avant.index(haut), f"{fonction} : le haut de la porte {x} {y} {z} est retiré avant le bas")
        self.assertGreaterEqual(vues, 6)                                    # trois portes, ouvertes et remises a zero

    def test_une_pose_coupee_ne_repart_pas_en_meme_temps_que_la_suivante(self):
        """Vu le 12/12 sur une copie du monde de Luca : quitté 4 s après le début d'une pose, le monde gardait « souffles_pose_2 » en
        attente ; à la réouverture cette vieille chaîne repartait à côté de la nouvelle, et ses tranches vidées à l'air passaient après
        les gabarits (88 000 blocs manquants). La préparation annule d'abord toute étape de pose en attente."""
        prep = lignes("souffles_preparer")
        etapes = sorted(n for n in F if re.fullmatch(r"souffles_pose(_\d+|_fin)?", n))
        self.assertGreater(len(etapes), 20)
        lancement = prep.index("schedule function atelier:souffles_pose 100t")
        for n in etapes:
            self.assertIn(f"schedule clear atelier:{n}", prep[:lancement], n)

    def test_toutes_les_fonctions_appelees_existent(self):
        for n, texte in F.items():
            for m in re.finditer(r"function atelier:([a-z_0-9]+)", texte):
                self.assertIn(m.group(1), F, n)

    def test_les_noms_de_fonction_sont_valides(self):
        for n in F:
            self.assertRegex(n, r"^[a-z0-9_]+$")

    def test_aucun_fill_ne_depasse_la_limite_du_jeu(self):
        for n, texte in F.items():
            for m in re.finditer(r"fill (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) ", texte):
                a = [int(v) for v in m.groups()]
                self.assertLessEqual((abs(a[3] - a[0]) + 1) * (abs(a[4] - a[1]) + 1) * (abs(a[5] - a[2]) + 1), 32768, n)

    def test_les_particules_existent_dans_le_jeu(self):
        for n, texte in F.items():
            for m in re.finditer(r"particle minecraft:([a-z_]+)", texte):
                self.assertIn(m.group(1), PARTICULES_1_21_1 | {"block"}, n)

    def test_la_pose_se_refait_quand_la_version_change_et_seulement_alors(self):
        v = ds.version(PARTS, INFOS)
        self.assertIn(f"unless score #version souffles matches {v} run function atelier:souffles_preparer", F["souffles_charger"])
        self.assertIn(f"scoreboard players set #version souffles {v}", F["souffles_pose_fin"])
        autre = dict(PARTS["souffles_puits"])
        autre[next(iter(autre))] = ("minecraft:glass", ())
        self.assertNotEqual(ds.version(dict(PARTS, souffles_puits=autre), INFOS), v)

    def test_la_pose_vide_la_zone_avant_de_poser(self):
        poses = [n for n in F if re.fullmatch(r"souffles_pose_\d+", n)]
        texte = "\n".join(F[n] for n in sorted(poses, key=lambda n: int(n.rsplit("_", 1)[1])))
        self.assertLess(texte.index("minecraft:air"), texte.index("place template atelier:souffles_puits"))

    def test_l_eau_part_d_un_seul_coup_avant_le_vidage_par_tranches(self):
        """La pose vide par tranches de 32 ; l'eau d'une tranche pas encore videe coulerait dans celle qui vient de l'etre et y laisserait
        des cascades (vu a la pose de l'aile B : la frontiere x -49 / -48 coupait les fosses des soufflets, x -17 / -16 la citerne)."""
        corps = F["souffles_pose_2"].splitlines()[1:]
        self.assertEqual(corps[0], "function atelier:souffles_pose_eau")
        eau = [ligne for ligne in F["souffles_pose_eau"].splitlines() if not ligne.startswith("#")]
        self.assertTrue(eau)
        self.assertFalse([ligne for ligne in eau if "schedule" in ligne])                     # tout dans le meme tick
        boite = re.compile(r"fill (-?\d+ -?\d+ -?\d+ -?\d+ -?\d+ -?\d+) minecraft:air( replace minecraft:water)?$")
        boites_eau = {boite.fullmatch(ligne).group(1) for ligne in eau if boite.fullmatch(ligne) and boite.fullmatch(ligne).group(2)}
        self.assertEqual(len(boites_eau), len(eau))                                        # chaque ligne ne retire que l'eau
        poses = [n for n in F if re.fullmatch(r"souffles_pose_\d+", n)]
        vides = {m.group(1) for n in poses for m in map(boite.fullmatch, F[n].splitlines()) if m and not m.group(2)}
        self.assertEqual(boites_eau, vides)                                                   # et partout ou l'on vide ensuite

    def test_en_attendant_la_pose_les_joueurs_flottent_en_spectateurs(self):
        self.assertIn("gamemode spectator @a", F["souffles_preparer"])
        self.assertIn("gamemode adventure @s", F["souffles_arrivee"])
        self.assertIn("unless score #pret souffles matches 1", F["souffles_tick"])

    def test_un_joueur_deja_la_pendant_une_nouvelle_pose_flotte_puis_revient_a_l_arrivee(self):
        """Au chargement d'un monde deja joue, le joueur rejoint apres la fonction de chargement : c'est le tick qui le met a l'abri."""
        tick = lignes("souffles_tick")
        retour = tick.index("execute unless score #pret souffles matches 1 run return 0")
        for attendue in ("execute unless score #pret souffles matches 1 run tag @a remove souffles_ici",
                         "execute unless score #pret souffles matches 1 run gamemode spectator @a[gamemode=!spectator]"):
            self.assertIn(attendue, tick)
            self.assertLess(tick.index(attendue), retour)

    def test_on_tombe_sous_les_nuages_avant_d_etre_ramene(self):
        """Luca (12/12) : « fait en sorte que la chute dure plus longtemps avant d'être re-téléporté ». On était ramené 4 blocs sous le
        Parvis ; on traverse maintenant la mer de nuages (sans collision) et l'on n'est ramené que sous elle. Sous l'ancien seuil, seule la
        chute libre continue : qui s'y pose, plane à la paravoile ou pend au grappin (les trois remettent FallDistance à zéro) est ramené
        aussitôt ; sinon on irait sous les îles et l'on remonterait par en dessous."""
        tick = lignes("souffles_tick")
        libre = INFOS["chute_libre"]
        nuages = [p[1] for p, b in BLOCS.items() if b[0] == "donjon:nuage"]
        self.assertLess(libre, min(nuages) - 5)
        self.assertGreaterEqual(ds.souffles_pied.SOL - libre, 50)                                # au moins 50 blocs sous le Parvis
        vide = (f"execute as @a[gamemode=!spectator,gamemode=!creative,tag=!souffles_bassin] at @s "
                f"if entity @s[y=-64,dy={ds.monde((0, libre, 0))[1] + 64}] run function atelier:souffles_rattrape")
        sous = f"at @s if entity @s[y=-64,dy={ds.monde((0, INFOS['chute'], 0))[1] + 64}]"
        mesure = (f"execute as @a[gamemode=!spectator,gamemode=!creative,tag=!souffles_bassin] {sous} "
                  "store result score @s souffles_chute run data get entity @s FallDistance 10")
        pose = (f"execute as @a[gamemode=!spectator,gamemode=!creative,tag=!souffles_bassin,scores={{souffles_chute=..9}}] {sous} "
                "run function atelier:souffles_rattrape")
        self.assertIn("souffles_chute", souffles_logique.OBJECTIFS)
        self.assertIn(vide, tick)
        self.assertEqual(tick.index(mesure) + 1, tick.index(pose))                              # la mesure juste avant, du meme tick
        ancien = f"if entity @s[y=-64,dy={ds.monde((0, INFOS['chute'], 0))[1] + 64}] run function atelier:souffles_rattrape"
        self.assertEqual([l for l in tick if l.endswith(ancien)], [pose])                        # plus de rattrapage en plein vol a 17

    def test_tomber_ramene_au_dernier_perchoir_sans_degats(self):
        tick = "\n".join(lignes("souffles_tick"))
        self.assertIn("run function atelier:souffles_rattrape", tick)
        r = F["souffles_rattrape"]
        self.assertIn("effect give @s minecraft:resistance", r)
        for k, p in enumerate(INFOS["plateformes"].values(), start=1):
            self.assertIn(f"scoreboard players set @s souffles_perche {k}", tick)
            self.assertIn(f"matches {k} run tp @s", r)
        self.assertIn("gamerule fallDamage false", "\n".join(F.values()))
        self.assertEqual(len(souffles_logique.OBJECTIFS), len(set(souffles_logique.OBJECTIFS)))


class TestVols(unittest.TestCase):
    """Les vols simules sur la geometrie posee, avec le calcul de vol du mod (souffles_vol.py) : ils serviront des que la paravoile sera la."""

    @classmethod
    def setUpClass(cls):
        cls.resultats = verif.vols(BLOCS, INFOS)

    def test_sans_toucher_avancer_chaque_courant_mene_a_son_perchoir(self):
        for r in self.resultats:
            if r["variante"] in ("sans toucher", "sans toucher, en regardant ailleurs"):
                self.assertTrue(r["ok"], r)

    def test_en_gardant_avancer_vers_le_tronc_aussi(self):
        """Sur l'arbre du generateur. Luca y a ouvert deux passages (4/12, « conserve ce que j'ai fait ») : devant le premier et le
        troisieme courant, qui garde Avancer les traverse et se pose plus bas, sans mal ; il suffit de le lacher."""
        arbre = ds.tout({n: p for n, p in PARTS.items() if n != "souffles_retouches"})
        vus = [r for r in verif.vols(arbre, INFOS) if r["variante"] == "avancer tenu"]
        self.assertEqual(len(vus), 4)                                            # les quatre courants du Grand Souffle
        for r in vus:
            self.assertTrue(r["ok"], r)
        self.assertEqual({r["fin"] for r in self.resultats}, {"pose"})           # avec ses passages, personne ne finit dans le vide

    def test_en_regardant_vers_le_bas_a_la_sortie_aussi(self):
        for r in self.resultats:
            if r["variante"] == "regard 20 degres vers le bas":
                self.assertTrue(r["ok"], r)

    def test_chaque_vol_tient_dans_la_jauge(self):
        for r in self.resultats:
            self.assertLessEqual(r["secondes"], 9.0, r)


class TestAspect(unittest.TestCase):
    def test_le_tronc_les_perchoirs_et_les_salles_sont_eclaires(self):
        """Vu en jeu le 1/12 : sous la couronne de feuilles, le tronc etait noir. Cinq de lumiere au moins partout ou l'on va."""
        cases_vues = [(x, y, z) for y in range(puits.SOL + 1, 91) for x, z in ((4, 0), (-4, 0), (0, 4), (0, -4))]
        cases_vues += [tuple(math.floor(v) for v in p["perche"][:3]) for n, p in INFOS["plateformes"].items()          # le Parvis a le ciel
                       if n != "parvis" and (math.hypot(p["perche"][0], p["perche"][2]) < puits.R_DEHORS or n in ("poterne", "soufflets"))]
        salles = (cases((-53, 21, -11, -34, 21, 11)), cases((-6, 21, 35, 6, 21, 39)), cases((-2, 13, 17, 2, 13, 29)), cases((5, 21, 21, 7, 21, 27)),
                  cases((-23, 21, -2, -20, 21, 2)))
        salles += (cases((-52, 33, -10, -48, 33, 10)),)                                    # la corniche haute, a regarder d'en bas
        cases_vues += [c for salle in salles for c in salle if nom(c) in ("minecraft:air", "minecraft:water", "donjon:courant_pertuis")]
        sombres = verif.sombres(BLOCS, cases_vues)
        self.assertFalse(sombres, sombres[:8])

    def test_le_parvis_sous_la_couronne_est_eclaire_comme_en_plein_jour(self):
        """Luca (8/12) : « la zone d'apparition est sacrément assombrie », puis « éclairé comme s'il n'y avait pas d'ombre ». La Couronne,
        posée au-dessus, cache le ciel à tout le Parvis : la lumière pleine (15) partout où l'on marche, 14 sur une fleur."""
        import souffles_pied
        sol = souffles_pied.SOL
        x0, x1, z0, z1 = souffles_pied.PARVIS
        parvis = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if souffles_pied._dans_le_parvis(x, z)]
        sans_ciel = [(x, z) for x, z in parvis if any((x, y, z) in BLOCS and nom((x, y, z)) not in ("minecraft:air", "minecraft:light")
                                                     for y in range(sol + 3, 160))]
        self.assertEqual(len(sans_ciel), len(parvis))                                       # d'où la lumière à poser
        pieds = [(x, sol + 1, z) for x, z in parvis if (x, sol, z) in BLOCS
                 and not any(m in nom((x, sol + 1, z)) for m in ("colonne", "log", "quartz_pillar", "slab", "garde_corps"))]
        self.assertGreater(len(pieds), 300)
        sombres = verif.sombres(BLOCS, pieds, minimum=14)
        self.assertFalse(sombres, f"{len(sombres)} cases sous 14 : {sombres[:8]}")
        arrivee = tuple(math.floor(v) for v in INFOS["arrivee"][:3])                       # de l'air pur, éclairé par ses voisines (14)
        retouches = PARTS.get("souffles_retouches", {})                                    # quatre lumieres otees a la main : 14 la aussi
        libres = [c for c in pieds if nom(c) in ("minecraft:air", "minecraft:light") and c != arrivee and c not in retouches]
        self.assertFalse(verif.sombres(BLOCS, libres, minimum=15))
        visibles = {nom((x, y, z)) for x, z in parvis for y in (sol + 1, sol + 2) if "light" in nom((x, y, z))}
        self.assertLessEqual(visibles, {"minecraft:light"})                               # aucune lanterne : rien de visible ne change

    def test_le_dessous_des_balcons_n_est_pas_de_la_terre(self):
        for n, p in INFOS["plateformes"].items():
            x0, x1, z0, z1 = p["boite"]
            if p["y"] <= puits.SOL:
                continue
            sols = {BLOCS[(x, p["y"], z)][0] for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if (x, p["y"], z) in BLOCS}
            self.assertNotIn("minecraft:grass_block", sols, n)


class TestRetouches(unittest.TestCase):
    def test_un_monde_deja_joue_ne_se_repose_qu_apres_la_capture_des_retouches(self):
        with tempfile.TemporaryDirectory() as dossier:
            monde = Path(dossier)
            ds.verifier_avant_repose(monde, False)                               # jamais ouvert : rien a garder
            (monde / "region").mkdir()
            with self.assertRaises(SystemExit) as refus:
                ds.verifier_avant_repose(monde, False)
            self.assertIn("capture_retouches_souffles.py", str(refus.exception))
            ds.verifier_avant_repose(monde, True)

    def test_la_capture_ne_retient_que_les_retouches_faites_a_la_main(self):
        courant = INFOS["courants"][0]["boite"][:3]
        roue = INFOS["roues"][0]["pos"]
        porte = INFOS["porte"]["cases"][0]
        libre = (40, 60, 40)
        pose = {(41, 60, 40): ("minecraft:smooth_quartz", ()), (42, 60, 40): ("minecraft:smooth_quartz", ())}
        vu = {libre: ("donjon:pierre_blonde", ()),                              # un bloc ajoute a la main
              (42, 60, 40): ("minecraft:smooth_quartz", ()),                      # inchange
              courant: ("donjon:courant_air", (("facing", "up"), ("force", "2"))),      # pose par le jeu
              roue: ("donjon:roue_aubes", (("lancee", "true"),)),                 # lancee en jouant
              porte: ("minecraft:air", ())}                                       # ouverte en jouant
        vus = capture.differences(lambda p: vu.get(p, ("minecraft:air", ())), pose, capture.cases_dynamiques(F),
                                  [libre, (41, 60, 40), (42, 60, 40), courant, roue, porte])
        self.assertEqual(vus, {libre: ("donjon:pierre_blonde", ()), (41, 60, 40): ("minecraft:air", ())})   # ajoute, et casse

    def test_un_monde_pose_avant_les_retouches_ne_les_efface_pas(self):
        """Les retouches de Luca sont sur GitHub : quelqu'un dont la Tour date d'avant y a encore les buches qu'il a retirees."""
        buche, pierre = ("minecraft:oak_log", (("axis", "y"),)), ("donjon:pierre_blonde", ())
        a, b, c, d = ((40 + i, 60, 40) for i in range(4))
        pose = {p: buche for p in (a, b, c, d)}
        gardees = {a: AIR, b: AIR, c: AIR}
        vu = {a: buche,                                                          # sa Tour a encore la buche : ce n'est pas une retouche
              b: AIR,                                                             # deja retiree, comme dans le fichier
              c: pierre, d: pierre}                                               # posees a la main dans ce monde : deux vraies retouches
        self.assertEqual(capture.nouvelles_retouches(vu.get, pose, gardees, set(), list(pose)), {c: pierre, d: pierre})

    def test_la_capture_refuse_un_monde_pas_rouvert_depuis_la_derniere_installation(self):
        """Capturer alors prendrait l'ancien decor pour des retouches (58 000 faux blocs le 1/12) : un monde installe ne se reprend qu'apres
        avoir ete ouvert puis ferme, c'est-a-dire une fois reposé."""
        with tempfile.TemporaryDirectory() as dossier:
            monde = Path(dossier)
            fonction = monde / "datapacks/atelier/data/atelier/function/souffles_charger.mcfunction"
            fonction.parent.mkdir(parents=True)
            fonction.write_text("# [claude-build]\\n", encoding="utf-8")
            niveau = monde / "level.dat"
            niveau.write_bytes(b"x")
            os.utime(niveau, (1000, 1000))
            os.utime(fonction, (2000, 2000))                                   # le datapack a ete installe apres la derniere fermeture du monde
            self.assertFalse(capture.rouvert_depuis_l_installation(monde))
            os.utime(niveau, (3000, 3000))                                     # puis le monde a ete ouvert et ferme
            self.assertTrue(capture.rouvert_depuis_l_installation(monde))
            niveau.unlink()
            self.assertFalse(capture.rouvert_depuis_l_installation(monde))

    def test_la_pose_ne_compte_pas_comme_une_case_du_jeu(self):
        """Le grand effacement avant la pose ne doit pas faire de toute l'emprise une zone ou l'on ne cherche plus rien."""
        dynamiques = capture.cases_dynamiques(F)
        # les courants de travers (version 2) en font ~3 500 de plus, ceux de l'Aire (version 4) en ajoutent encore (9 423), l'aile A 13 253 de
        # plus (deux courants de travers de 8 400 et 4 560 cases, le ruban du couloir) : 22 676 en tout ; le grand effacement, lui, en ferait des millions
        self.assertLess(len(dynamiques), 30000)
        self.assertIn(INFOS["pont"]["baisse"][0], dynamiques)
        e = INFOS["etage1"]                                                      # ce que les joueurs tournent, tirent ou ouvrent n'est pas une retouche
        for p in (*e["rotors"]["deflecteurs"], *e["rotors"]["rotors"], e["rotors"]["levier"], e["rotors"]["coffre"], e["anneau"]["pos"],
                  *e["anneau"]["grille"], *e["galerie"]["leviers"]):
            self.assertIn(tuple(p), dynamiques, p)

    def test_une_vitre_qui_se_raccorde_a_son_mur_n_est_pas_une_retouche(self):
        # Vu sur une copie du monde de Luca apres l'aile A : 1 235 « differences », toutes des vitres teintees des salles dont le jeu avait relie les
        # montants au mur ; le generateur les pose sans liaison. Une capture les aurait gardees comme 1 235 retouches.
        pose = ("minecraft:light_blue_stained_glass_pane", (("east", "false"), ("north", "false"), ("south", "false"), ("waterlogged", "false"), ("west", "false")))
        vue = ("minecraft:light_blue_stained_glass_pane", (("east", "false"), ("north", "true"), ("south", "true"), ("waterlogged", "false"), ("west", "false")))
        self.assertTrue(capture.meme(vue, pose))
        self.assertFalse(capture.meme(("minecraft:glass_pane", vue[1]), pose))                 # un autre bloc, lui, en est une

    def test_une_roue_de_la_couronne_qui_tourne_n_est_pas_une_retouche(self):
        """Vu le 4/12 sur le monde de Luca : les roues de la Couronne, lancees par la Cape, etaient gardees comme retouches (et reposees
        en train de tourner). Aucune fonction du datapack ne les vise : elles ne sont pas ecartees avec les cases dynamiques."""
        roue = (-4, 95, 58)                     # ou elle etait (retiree le 10/12) : la regle vaut pour toute roue qu'on lance a la main
        self.assertNotIn(roue, capture.cases_dynamiques(F))
        etat = {"facing": "east", "fixee": "false", "lancee": "false", "elan": "0", "phase": "0", "waterlogged": "true"}
        pose = {roue: ("donjon:roue_aubes", tuple(sorted(etat.items())))}
        vue = lambda **change: {roue: ("donjon:roue_aubes", tuple(sorted({**etat, **change}.items())))}      # noqa: E731
        tourne = vue(lancee="true", elan="10", phase="1")
        self.assertEqual(capture.differences(tourne.get, pose, set(), [roue]), {})
        for retouche in (vue(facing="west"), vue(fixee="true")):                       # ce que le jeu ne change pas seul reste une retouche
            self.assertEqual(capture.differences(retouche.get, pose, set(), [roue]), retouche)
        self.assertEqual(capture.differences(tourne.get, {}, set(), [roue]), tourne)           # une roue posee a la main aussi

    def test_l_herbe_qui_meurt_sous_un_bloc_n_est_pas_une_retouche(self):
        """Vu sur le monde d'essai : le jeu change seul l'herbe couverte en terre (et l'inverse)."""
        pose = {(1, 20, 1): ("minecraft:grass_block", (("snowy", "false"),)), (2, 20, 1): ("minecraft:dirt", ())}
        vu = {(1, 20, 1): ("minecraft:dirt", ()), (2, 20, 1): ("minecraft:grass_block", (("snowy", "false"),))}
        self.assertEqual(capture.differences(vu.get, pose, set(), list(pose)), {})


if __name__ == "__main__":
    unittest.main()
