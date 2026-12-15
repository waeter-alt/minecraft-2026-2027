"""Tests du contrôleur du plan logique (conception §4.4) : chaque défaut fabriqué sur un mini-plan doit être trouvé,
puis disparaître une fois corrigé.

python -m unittest discover -s mod/tools/cite_imperiale -p "test_*.py"
"""
import contextlib
import copy
import io
import json
import math
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import check_plan_logique as cpl  # noqa: E402


def base_plan():
    """Une enceinte large, un fleuve loin au sud, aucune rue."""
    return {
        "fleuve": {"y": 62, "largeur": 10, "points": [[-400, 380], [400, 380]]},
        "enceinte": {"hexagone": [[-300, -300], [300, -300], [300, 300], [-300, 300]], "tours": [], "murs_interieurs": []},
        "eau": [],
        "routes": [],
        "elements": [],
    }


def base_circ():
    return {"hub": [[-200, -200], [200, -200], [200, 200], [-200, 200]], "chemins": [], "places": [], "ponts": [],
            "degages": [], "traversables": [], "batiments": {}, "hors_centre": [],
            "eaux": {"variantes": {"rigole": [], "suppression": [], "actuel": []}, "defaut": "rigole"},
            "ne_pas_toucher": {"ids": [], "cles": ["fleuve", "enceinte"]}}


def sources(plan=None, circ=None):
    return {"plan": plan or base_plan(), "annexes": [], "circulation": circ if circ is not None else base_circ()}


def chemin(cid, line, largeur=4, rang=2, **k):
    d = {"id": cid, "rang": rang, "line": line, "largeur": largeur}
    d.update(k)
    return d


def bat(name, rect, **k):
    d = {"name": name, "kind": "batiment", "y": 70, "rect": rect}
    d.update(k)
    return d


def ids(rep, ctrl):
    return {d.id for d in rep.ctrl(ctrl)}


class Geometrie(unittest.TestCase):
    def test_arc_quatre_points(self):
        # Place du Croissant : centre (0, -140), rayons 115-150, angles 55-125.
        arc = cpl.Shape("arc", [0, -140, 115, 150, 55, 125])
        self.assertTrue(arc.contains(0, -10))     # r 130, angle 90
        self.assertFalse(arc.contains(0, -40))    # r 100 : sous le rayon intérieur
        self.assertFalse(arc.contains(130, -140))  # angle 0 : hors du secteur
        self.assertTrue(arc.contains(120 * 0.5, -140 + 120 * 0.866))  # r 120, angle 60

    def test_rect_au_bloc(self):
        self.assertEqual(len(cpl.Shape("rect", [0, 0, 3, 2]).cells()), 6)

    def test_slug(self):
        self.assertEqual(cpl.slug("Banque impériale"), "banque_imperiale")
        self.assertEqual(cpl.slug("Porte principale et barbacane-pont"), "porte_principale_et_barbacane_pont")


class Controles(unittest.TestCase):
    def run_plan(self, plan, circ, variante="rigole"):
        return cpl.run(sources(plan, circ), variante=variante)

    # 1
    def test_chemins_disjoints(self):
        c = base_circ()
        c["chemins"] = [chemin("a", [[0, 0], [20, 0]], fin="coin:x"), chemin("b", [[0, 30], [20, 30]], fin="coin:x")]
        self.assertTrue(self.run_plan(base_plan(), c).ctrl(1))
        c["chemins"].append(chemin("c", [[10, 0], [10, 30]]))
        self.assertFalse(self.run_plan(base_plan(), c).ctrl(1))

    # 2
    def test_impasse_sans_fin(self):
        p = base_plan()
        c = base_circ()
        c["places"] = [{"id": "pl", "rect": [-10, -10, 10, 10]}]
        c["chemins"] = [chemin("a", [[0, 0], [40, 0]])]
        r = self.run_plan(p, c)
        self.assertIn("a", ids(r, 2))
        p["elements"].append({"id": "x", "name": "Puits", "kind": "decor", "y": 70, "rect": [40, -3, 46, 3]})
        c["chemins"][0]["fin"] = "coin:x"
        self.assertNotIn("a", ids(self.run_plan(p, c), 2))

    def test_fin_qui_ne_justifie_rien(self):
        p = base_plan()
        p["elements"].append({"id": "x", "name": "Puits", "kind": "decor", "y": 70, "rect": [80, 80, 86, 86]})
        c = base_circ()
        c["places"] = [{"id": "pl", "rect": [-10, -10, 10, 10]}]
        c["chemins"] = [chemin("a", [[0, 0], [40, 0]], fin="coin:x")]
        self.assertIn("a", ids(self.run_plan(p, c), 2))

    # 3
    def test_canal_sans_puis_avec_pont(self):
        p = base_plan()
        p["eau"].append({"name": "Canal", "line": [[20, -50], [20, 50]], "largeur": 3})
        c = base_circ()
        c["places"] = [{"id": "pl", "rect": [-10, -10, 0, 10]}, {"id": "pl2", "rect": [40, -10, 50, 10]}]
        c["chemins"] = [chemin("a", [[0, 0], [40, 0]])]
        self.assertIn("a", ids(self.run_plan(p, c), 3))
        c["ponts"] = [{"id": "pont", "line": [[14, 0], [26, 0]], "largeur": 6}]
        self.assertNotIn("a", ids(self.run_plan(p, c), 3))

    def test_bassin_circulaire(self):
        p = base_plan()
        p["eau"].append({"name": "Bassin", "circle": [20, 0, 5]})
        c = base_circ()
        c["places"] = [{"id": "pl", "rect": [-10, -10, 0, 10]}, {"id": "pl2", "rect": [40, -10, 50, 10]}]
        c["chemins"] = [chemin("a", [[0, 0], [40, 0]])]
        self.assertIn("a", ids(self.run_plan(p, c), 3))

    # 4
    def mini_rue(self):
        """Une rue est-ouest en z = 0 (cases z -2..1) et une boutique au nord, façade sud sur la rue."""
        p = base_plan()
        p["elements"].append(bat("Boutique", [0, -20, 10, -10]))
        c = base_circ()
        c["chemins"] = [chemin("rue", [[-30, 0], [40, 0]], largeur=4, fin="coin:x")]
        c["batiments"] = {"boutique": {"categorie": "boutique", "porte": [5, -10], "facade": "sud", "regarde": "rue"}}
        return p, c

    def test_porte_a_cinq_blocs(self):
        # Rue de largeur 4 en z = 0 : cases z -2..1, bord nord en z = -2.
        p, c = self.mini_rue()
        p["elements"][0]["rect"] = [0, -20, 10, -7]
        c["batiments"]["boutique"]["porte"] = [5, -7]
        self.assertIn("boutique", ids(self.run_plan(p, c), 4))
        p["elements"][0]["rect"] = [0, -20, 10, -3]
        c["batiments"]["boutique"]["porte"] = [5, -3]
        self.assertNotIn("boutique", ids(self.run_plan(p, c), 4))

    def test_porte_decentree(self):
        p, c = self.mini_rue()
        p["elements"][0]["rect"] = [0, -20, 10, -2]
        c["batiments"]["boutique"]["porte"] = [1, -2]
        self.assertIn("boutique", ids(self.run_plan(p, c), 4))
        c["batiments"]["boutique"]["porte_decentree"] = "vitrine au centre"
        self.assertNotIn("boutique", ids(self.run_plan(p, c), 4))

    def test_porte_hors_du_bord(self):
        p, c = self.mini_rue()
        c["batiments"]["boutique"]["porte"] = [5, -15]
        self.assertIn("boutique", ids(self.run_plan(p, c), 4))

    def test_porte_du_batiment_en_retrait(self):
        # Boutique [0, -20, 10, -2], façade sud, entrée de parcelle en (5, -2) : profondeur 18, retrait admis jusqu'à 9.
        p, c = self.mini_rue()
        p["elements"][0]["rect"] = [0, -20, 10, -2]
        c["batiments"]["boutique"]["porte"] = [5, -2]
        c["batiments"]["boutique"]["porte_batiment"] = [5, -6]
        self.assertNotIn("boutique", ids(self.run_plan(p, c), 4))
        c["batiments"]["boutique"]["porte_batiment"] = [5, -15]
        self.assertIn("boutique", ids(self.run_plan(p, c), 4))  # côté arrière
        c["batiments"]["boutique"]["porte_batiment"] = [5, -25]
        self.assertIn("boutique", ids(self.run_plan(p, c), 4))  # hors de l'emprise
        c["batiments"]["boutique"]["porte_batiment"] = "au fond"
        self.assertIn("boutique", ids(self.run_plan(p, c), 4))  # pas un point

    def test_entree_ouverte_booleenne(self):
        p, c = self.mini_rue()
        p["elements"][0]["rect"] = [0, -20, 10, -2]
        c["batiments"]["boutique"]["porte"] = [5, -2]
        c["batiments"]["boutique"]["entree_ouverte"] = True
        self.assertNotIn("boutique", ids(self.run_plan(p, c), 4))
        c["batiments"]["boutique"]["entree_ouverte"] = "oui"
        self.assertIn("boutique", ids(self.run_plan(p, c), 4))

    # 5
    def test_facade_vers_un_mur(self):
        p, c = self.mini_rue()
        p["elements"][0]["rect"] = [0, -20, 10, -2]
        c["batiments"]["boutique"].update({"porte": [5, -20], "facade": "nord"})
        self.assertIn("boutique", ids(self.run_plan(p, c), 5))
        c["batiments"]["boutique"].update({"porte": [5, -2], "facade": "sud"})
        self.assertNotIn("boutique", ids(self.run_plan(p, c), 5))

    def test_facade_vers_sa_propre_allee_arriere(self):
        p, c = self.mini_rue()
        p["elements"][0]["rect"] = [0, -20, 10, -4]
        c["batiments"]["boutique"].update({"porte": [5, -20], "facade": "nord", "regarde": "allee"})
        c["chemins"].append(chemin("allee", [[5, -21], [5, -30], [-25, -30], [-25, 0]], largeur=3, rang=3, fin="entree:boutique"))
        r = self.run_plan(p, c)
        self.assertIn("boutique", ids(r, 5))

    def test_batiment_dans_l_arc_vers_la_place(self):
        p = base_plan()
        p["elements"].append(bat("Echoppe", [-5, -37, 5, -26]))
        c = base_circ()
        c["places"] = [{"id": "croissant", "arc": [0, -140, 115, 150, 55, 125]}]
        c["batiments"] = {"echoppe": {"categorie": "boutique", "porte": [0, -26], "facade": "sud", "regarde": "croissant"}}
        r = self.run_plan(p, c)
        self.assertNotIn("echoppe", ids(r, 4))
        self.assertNotIn("echoppe", ids(r, 5))

    # 6
    def test_kiosque_sur_chemin(self):
        p, c = self.mini_rue()
        p["elements"].append({"id": "kiosque", "name": "Kiosque", "kind": "decor", "y": 70, "rect": [20, -2, 26, 4]})
        self.assertIn("kiosque", ids(self.run_plan(p, c), 6))
        p["elements"][-1]["rect"] = [20, 5, 26, 11]
        self.assertNotIn("kiosque", ids(self.run_plan(p, c), 6))

    def test_allee_qui_entre_dans_sa_porte(self):
        p, c = self.mini_rue()
        p["elements"][0]["rect"] = [0, -20, 10, -8]
        c["batiments"]["boutique"]["porte"] = [5, -8]
        c["chemins"].append(chemin("allee", [[5, -1], [5, -8]], largeur=3, rang=3, fin="entree:boutique"))
        r = self.run_plan(p, c)
        self.assertNotIn("boutique", ids(r, 6) | ids(r, 9))
        self.assertNotIn("allee", ids(r, 2))

    # 7
    def test_deplace_sur_le_palais(self):
        p = base_plan()
        p["elements"].append(bat("Palais impérial", [-50, -250, 50, -190]))
        c = base_circ()
        c["batiments"] = {"palais_imperial": {"categorie": "service", "deplace": {"rect": [0, 0, 10, 10]}}}
        self.assertIn("palais_imperial", ids(self.run_plan(p, c), 7))

    def test_chemin_sur_le_fleuve_a_valider(self):
        c = base_circ()
        c["chemins"] = [chemin("gue", [[0, 370], [0, 390]], largeur=4, fin="coin:x")]
        r = self.run_plan(base_plan(), c)
        self.assertIn("gue", {d.id for d in r.a_valider})
        self.assertFalse(r.ctrl(7))

    def test_deplace_dans_un_quartier_reserve_a_valider(self):
        p = base_plan()
        p["elements"] += [bat("Forge", [0, 0, 10, 10]),
                          {"name": "Quartier 26", "kind": "zone_libre", "y": 78, "rect": [50, 50, 90, 90]}]
        c = base_circ()
        c["batiments"] = {"forge": {"categorie": "boutique", "deplace": {"rect": [60, 60, 70, 70]}}}
        r = self.run_plan(p, c)
        self.assertIn("forge", {d.id for d in r.a_valider})
        c["batiments"]["forge"]["deplace"] = {"rect": [20, 20, 30, 30]}
        self.assertNotIn("forge", {d.id for d in self.run_plan(p, c).a_valider})

    def test_deplace_sur_le_fleuve_a_valider(self):
        p = base_plan()
        p["elements"].append(bat("Forge", [0, 0, 10, 10]))
        c = base_circ()
        c["batiments"] = {"forge": {"categorie": "boutique", "deplace": {"rect": [0, 370, 10, 385]}}}
        self.assertIn("forge", {d.id for d in self.run_plan(p, c).a_valider})

    # 4 et 5 hors les murs
    def test_batiment_hors_les_murs_ignore(self):
        p = base_plan()
        p["elements"].append(bat("Peage", [320, 0, 330, 10]))
        c = base_circ()
        c["batiments"] = {"peage": {"categorie": "service"}}
        r = self.run_plan(p, c)
        self.assertNotIn("peage", ids(r, 4) | ids(r, 5))
        p["elements"][0]["rect"] = [200, 0, 210, 10]
        self.assertIn("peage", ids(self.run_plan(p, c), 4))

    # 8
    def test_centre_a_cinquante_pour_cent(self):
        p = base_plan()
        p["elements"] += [bat("A", [0, 0, 5, 5]), bat("B", [20, 0, 25, 5])]
        c = base_circ()
        c["batiments"] = {"a": {"categorie": "boutique"}, "b": {"categorie": "maison"}}
        r = self.run_plan(p, c)
        self.assertIn("hub", ids(r, 8))
        self.assertAlmostEqual(r.centre["pourcentage"], 0.5)
        c["batiments"]["b"]["categorie"] = "service"
        self.assertNotIn("hub", ids(self.run_plan(p, c), 8))

    def test_batiment_du_hub_absent(self):
        p = base_plan()
        p["elements"] += [bat("A", [0, 0, 5, 5])]
        self.assertIn("a", ids(self.run_plan(p, base_circ()), 8))

    def test_decor_refuse_pour_un_batiment(self):
        p = base_plan()
        p["elements"] += [bat("A", [0, 0, 5, 5])]
        c = base_circ()
        c["batiments"] = {"a": {"categorie": "decor", "pourquoi": "joli"}}
        self.assertIn("a", ids(self.run_plan(p, c), 8))

    def test_etals_comptes_dans_le_hub(self):
        # L'arc des étals (kind « marche ») est un service posé sur le croissant : le contrôle 8 l'ignorait.
        p = base_plan()
        p["elements"] += [bat("A", [0, 0, 5, 5]), {"name": "Etals", "kind": "marche", "y": 70, "rect": [20, 0, 25, 5]}]
        c = base_circ()
        c["batiments"] = {"a": {"categorie": "parcelle_hutte"}}
        self.assertIn("etals", ids(self.run_plan(p, c), 8))
        c["batiments"]["etals"] = {"categorie": "service"}
        r = self.run_plan(p, c)
        self.assertEqual((r.centre["gameplay"], r.centre["denominateur"]), (1, 2))

    def test_maison_refusee_dans_le_hub_meme_au_seuil(self):
        p = base_plan()
        p["elements"] += [bat(n, [20 * k, 0, 20 * k + 5, 5]) for k, n in enumerate("ABCDE")]
        p["elements"][-1]["kind"] = "maisons"
        c = base_circ()
        c["batiments"] = {n: {"categorie": "boutique"} for n in "abcd"}
        c["batiments"]["e"] = {"categorie": "maison"}
        r = self.run_plan(p, c)
        self.assertAlmostEqual(r.centre["pourcentage"], 0.8)
        self.assertNotIn("hub", ids(r, 8))
        self.assertIn("e", ids(r, 8))
        c["batiments"]["e"]["categorie"] = "parcelle_hutte"
        self.assertNotIn("e", ids(self.run_plan(p, c), 8))

    def test_marge_du_centre(self):
        # 4 sur 5 : 80 % pile, la moindre parcelle de plus fait tomber le centre. 9 sur 10 : une de plus tient (9/11 = 82 %).
        def centre(n_gameplay, n_parcelles):
            p, c = base_plan(), base_circ()
            for k in range(n_gameplay + n_parcelles):
                p["elements"].append(bat(f"B{k}", [20 * k - 190, 0, 20 * k - 185, 5]))
                c["batiments"][f"b{k}"] = {"categorie": "boutique" if k < n_gameplay else "parcelle_hutte"}
            return self.run_plan(p, c).centre
        self.assertEqual(centre(4, 1)["marge"], 0)
        self.assertEqual(centre(9, 1)["marge"], 1)
        self.assertEqual(centre(4, 2)["marge"], 0)

    # 9
    def test_recouvrement_apres_deplacement(self):
        p = base_plan()
        p["elements"] += [bat("A", [0, 0, 5, 5]), bat("B", [20, 0, 25, 5])]
        c = base_circ()
        c["batiments"] = {"a": {"categorie": "boutique"}, "b": {"categorie": "boutique", "deplace": {"rect": [3, 3, 8, 8]}}}
        self.assertTrue(self.run_plan(p, c).ctrl(9))

    # eaux
    def test_variante_qui_supprime_un_canal(self):
        p = base_plan()
        p["eau"].append({"name": "Canal sud", "line": [[0, 0], [0, 60]], "largeur": 3})
        c = base_circ()
        c["places"] = [{"id": "pl", "rect": [-10, -10, 10, 0]}]
        c["chemins"] = [chemin("axe", [[0, 0], [0, 60]], largeur=8, rang=1, fin="coin:x")]
        c["eaux"]["variantes"] = {"suppression": [{"supprime": "Canal sud"}], "actuel": []}
        self.assertNotIn("axe", ids(self.run_plan(p, c, "suppression"), 3))
        self.assertIn("axe", ids(self.run_plan(p, c, "actuel"), 3))
        c["eaux"]["variantes"]["suppression"] = [{"supprime": "Canal Sud"}]
        self.assertTrue(self.run_plan(p, c, "suppression").ctrl(0))

    def test_temoin_actuel(self):
        p = base_plan()
        p["eau"].append({"name": "Canal sud", "line": [[0, 0], [0, 60]], "largeur": 3})
        c = base_circ()
        c["chemins"] = [chemin("axe", [[0, 0], [0, 60]], largeur=8, rang=1)]
        c["eaux"]["variantes"] = {"rigole": [{"remplace": "Canal sud", "line": [[8, 0], [8, 60]], "largeur": 1}], "actuel": []}
        reports, _ = cpl.run_variantes(sources(p, c))
        actuel = [r for r in reports if r.title.endswith("actuel")][0]
        self.assertTrue(any("échoue bien" in s for s in actuel.infos))

    def test_temoin_actuel_ignore_une_autre_eau(self):
        # L'axe ne coupe que le bassin, pas le canal que les variantes changent : le témoin ne doit pas s'en contenter.
        p = base_plan()
        p["eau"] += [{"name": "Canal sud", "line": [[40, 0], [40, 60]], "largeur": 3}, {"name": "Bassin", "circle": [0, 30, 5]}]
        c = base_circ()
        c["chemins"] = [chemin("axe", [[0, 0], [0, 60]], largeur=8, rang=1)]
        c["eaux"]["variantes"] = {"suppression": [{"supprime": "Canal sud"}], "actuel": []}
        reports, ok = cpl.run_variantes(sources(p, c))
        actuel = [r for r in reports if r.title.endswith("actuel")][0]
        self.assertIn("axe", ids(actuel, 3))
        self.assertTrue(any("NE détecte PAS" in s for s in actuel.infos))
        self.assertFalse(ok)

    # escalier
    def test_volee_coupee_net(self):
        s = cpl.Shape.of({"line": [[-8.5, -24], [-8.5, -130]], "largeur": 11, "escalier": True})
        zs = {z for _, z in s.cells()}
        xs = {x for x, _ in s.cells()}
        self.assertEqual((min(zs), max(zs)), (-130, -25))
        self.assertEqual((min(xs), max(xs)), (-14, -4))
        rue = cpl.Shape.of({"line": [[-8.5, -24], [-8.5, -130]], "largeur": 11})
        self.assertLess(min(z for _, z in rue.cells()), -130)  # une rue garde ses bouts ronds

    def test_volee_reliee_au_palier_apres_le_joint(self):
        c = base_circ()
        c["places"] = [{"id": "haut", "rect": [-20, -50, 20, -41]}, {"id": "bas", "rect": [-20, 0, 20, 10]}]
        c["chemins"] = [chemin("volee", [[0, 0], [0, -40]], largeur=11, rang=1, escalier=True)]
        r = self.run_plan(base_plan(), c)
        self.assertFalse(r.ctrl(1))
        self.assertNotIn("volee", ids(r, 2))
        c["places"][0]["rect"] = [-20, -50, 20, -43]
        self.assertTrue(self.run_plan(base_plan(), c).ctrl(1))

    # --avant
    def test_avant_porte_deduite(self):
        p = base_plan()
        p["routes"].append({"name": "Rue", "line": [[30, -40], [30, 40]], "largeur": 6})
        p["elements"].append(bat("Tour", [0, -5, 20, 5]))
        r = cpl.run(sources(p, None), avant=True)
        m = cpl.Model(sources(p, None), True, None, cpl.Report("t"))
        self.assertEqual(m.portes["tour"]["facade"], "est")
        self.assertEqual(m.portes["tour"]["porte"], (20.0, 0.0))
        self.assertIn("tour", ids(r, 4))  # porte en x 20, rue à partir de x 27


RES = cpl.RES


@unittest.skipUnless((RES / "plan.json").exists(), "plan.json absent")
class PlanReel(unittest.TestCase):
    def test_avant_trouve_les_defauts_connus(self):
        r = cpl.run(cpl.load_sources(), avant=True)
        self.assertFalse(r.ok)
        isoles = " ".join(d.msg for d in r.ctrl(1))
        self.assertIn("rue_diagonale_so", isoles)
        self.assertIn("rue_diagonale_se", isoles)
        self.assertIn("avenue", ids(r, 1))
        self.assertIn("grand_rue_sud", ids(r, 3))
        self.assertIn("tour_du_mage", ids(r, 4))
        for d in r.ctrl(3):  # les volées s'arrêtent au rect du Grand escalier : pas de faux croisement au loin
            self.assertNotEqual((d.id, d.key[-1]), ("volee_ouest", "canal_du_croissant"))
            self.assertNotEqual((d.id, d.key[-1]), ("volee_est", "canal_du_croissant"))

    @unittest.skipUnless((RES / cpl.CIRCULATION).exists(), "plan-circulation.json pas encore écrit")
    def test_hub_contient_le_centre(self):
        hub = cpl.load_sources()["circulation"]["hub"]
        for x, z in [(78.5, 12.5), (44.5, 27), (-45.5, 27), (-78.5, 12.5), (48.5, 76), (0, 0),
                     (0, -28), (-60, -20), (60, -20), (-75, -25), (75, -25), (-62, -42), (62, -42)]:
            self.assertTrue(cpl.inside_poly(hub, x, z), f"({x}, {z}) hors du hub")

    @unittest.skipUnless((RES / cpl.CIRCULATION).exists(), "plan-circulation.json pas encore écrit")
    def test_hub_couvre_fontaine_et_croissant(self):
        # La fiche définit le hub comme « place, rue sud, abords de la fontaine » : le contrôle 8
        # ne prouve le critère 3 que si le polygone contient ces deux places en entier.
        m = cpl.Model(cpl.load_sources(), False, "rigole", cpl.Report("test"))
        hub = cpl.Shape("poly", pts=m.circ["hub"]).cells()
        places = {n.id: n for n in m.nodes}
        for pid in ("fontaine", "croissant"):
            manque = places[pid].shape.cells() - hub
            self.assertFalse(manque, f"{pid} : {len(manque)} cases hors du hub, ex. {sorted(manque)[:5]}")

    @unittest.skipUnless((RES / cpl.CIRCULATION).exists(), "plan-circulation.json pas encore écrit")
    def test_parcelles_colonie_au_bord_du_hub(self):
        # Fiche, critère 3 : les habitations vont aux bords. Les parcelles colonie (huttes à habitants) restent
        # derrière l'allée des colonies, hors du hub ; les boutiques de la rangée est de l'axe restent dedans.
        m = cpl.Model(cpl.load_sources(), False, "rigole", cpl.Report("test"))
        hub = cpl.Shape("poly", pts=m.circ["hub"]).cells()
        for i in ("parcelle_maisons_colonie_a", "parcelle_maisons_colonie_b"):
            self.assertFalse(m.elements[i].shape.cells() & hub, f"{i} touche le hub")
        for i in ("bijouterie", "bazar", "stand_de_tir_a_l_arc"):
            self.assertTrue(m.elements[i].shape.cells() <= hub, f"{i} pas entièrement dans le hub")
        self.assertTrue({n.id: n for n in m.nodes}["allee_colonies"].shape.cells() <= hub)
        hors = {h["id"] for h in m.circ["hors_centre"]}
        self.assertTrue({"parcelle_maisons_colonie_a", "parcelle_maisons_colonie_b"} <= hors)


@unittest.skipUnless((RES / cpl.CIRCULATION).exists(), "plan-circulation.json pas encore écrit")
class ExportFausse(unittest.TestCase):
    """Conception B1 §4.1 : le contrôleur relit un export du plan généré (--res). Une porte que le générateur aurait
    posée ailleurs doit le faire échouer, sinon la preuve « sur le plan réellement généré » ne prouve rien."""

    def export(self, dossier):
        for f in RES.glob("plan*.json"):
            shutil.copy(f, Path(dossier) / f.name)
        return Path(dossier) / cpl.CIRCULATION

    @staticmethod
    def controle(dossier):
        with contextlib.redirect_stdout(io.StringIO()):
            return cpl.main(["--res", str(dossier), "--variante", "rigole"])

    def test_export_fidele_passe(self):
        with tempfile.TemporaryDirectory() as d:
            self.export(d)
            self.assertEqual(self.controle(d), 0)

    def test_porte_faussee_echoue(self):
        with tempfile.TemporaryDirectory() as d:
            circ_path = self.export(d)
            circ = cpl.read_json(circ_path)
            x, z = circ["batiments"]["banque_imperiale"]["porte"]
            circ["batiments"]["banque_imperiale"]["porte"] = [x + 30, z]  # hors de son bord, comme une porte mal posée
            with open(circ_path, "w", encoding="utf-8") as f:
                json.dump(circ, f, ensure_ascii=False)
            self.assertEqual(self.controle(d), 1)
            r = cpl.run(cpl.load_sources(d), variante="rigole")
            self.assertIn("banque_imperiale", ids(r, 4))


class Lots(unittest.TestCase):
    """Chaque maison d'un groupe, chaque étal, chaque boutique d'une rangée a sa façade et sa porte (zone portes et façades)."""

    def plan(self):
        p = base_plan()
        p["elements"].append({"name": "Groupe", "kind": "maisons", "y": 70, "poly": [[0, 0], [40, 0], [40, 20], [0, 20]]})
        c = base_circ()
        c["hub"] = [[500, 500], [501, 500], [501, 501]]
        c["chemins"] = [chemin("rue", [[-5, 22], [45, 22]], largeur=4, fin=["coin:x"])]
        p["elements"].append({"id": "x", "name": "Puits", "kind": "decor", "y": 70, "rect": [46, 19, 50, 25]})
        c["batiments"] = {"groupe": {"categorie": "maison"}}
        return p, c

    def test_groupe_sans_lots(self):
        p, c = self.plan()
        r = cpl.run(sources(p, c))
        self.assertIn("groupe", ids(r, 4))
        c["batiments"]["groupe"]["lots"] = [{"id": "m1", "rect": [2, 6, 14, 20], "facade": "sud", "porte": [8, 20], "regarde": "rue"}]
        r = cpl.run(sources(p, c))
        self.assertEqual(ids(r, 4), set())
        self.assertEqual(ids(r, 5), set())

    def test_lot_porte_loin_du_chemin(self):
        p, c = self.plan()
        c["batiments"]["groupe"]["lots"] = [{"id": "m1", "rect": [2, 2, 14, 14], "facade": "sud", "porte": [8, 14], "regarde": "rue"}]
        self.assertIn("groupe.m1", ids(cpl.run(sources(p, c)), 4))

    def test_lot_tourne_vers_le_mur(self):
        p, c = self.plan()
        c["batiments"]["groupe"]["lots"] = [{"id": "m1", "rect": [2, 6, 14, 20], "facade": "nord", "porte": [8, 6], "regarde": "rue"}]
        r = cpl.run(sources(p, c))
        self.assertIn("groupe.m1", ids(r, 4) | ids(r, 5))

    def test_lot_hors_du_groupe(self):
        p, c = self.plan()
        c["batiments"]["groupe"]["lots"] = [{"id": "m1", "rect": [30, 6, 46, 20], "facade": "sud", "porte": [38, 20], "regarde": "rue"}]
        self.assertIn("groupe.m1", ids(cpl.run(sources(p, c)), 4))

    def test_lots_qui_se_recouvrent(self):
        p, c = self.plan()
        c["batiments"]["groupe"]["lots"] = [
            {"id": "m1", "rect": [2, 6, 14, 20], "facade": "sud", "porte": [8, 20], "regarde": "rue"},
            {"id": "m2", "rect": [12, 6, 24, 20], "facade": "sud", "porte": [18, 20], "regarde": "rue"}]
        r = cpl.run(sources(p, c))
        self.assertTrue({"groupe.m1", "groupe.m2"} & ids(r, 9))

    def test_arc_sans_lots(self):
        p = base_plan()
        p["elements"].append({"name": "Etals", "kind": "marche", "y": 70, "arc": [0, 0, 40, 45, 60, 120]})
        c = base_circ()
        c["hub"] = [[500, 500], [501, 500], [501, 501]]
        c["places"] = [{"id": "place", "circle": [0, 0, 40]}]
        c["batiments"] = {"etals": {"categorie": "service"}}
        self.assertIn("etals", ids(cpl.run(sources(p, c)), 4))
        a = math.radians(90)
        c["batiments"]["etals"]["lots"] = [{"id": "e1", "circle": [42.5 * math.cos(a), 42.5 * math.sin(a), 2.5],
                                            "porte": [40 * math.cos(a), 40 * math.sin(a)], "facade": "vers la place",
                                            "regarde": "place"}]
        r = cpl.run(sources(p, c))
        self.assertEqual(ids(r, 4) | ids(r, 5), set())

    def test_etal_sur_l_eau(self):
        # Le cercle de l'étal frôle le canal ; c'est le coin du 5 × 5 tourné vers sa porte qui tombe dedans.
        p = base_plan()
        p["elements"].append({"name": "Etals", "kind": "marche", "y": 70, "arc": [0, 0, 40, 46, 60, 120]})
        p["eau"].append({"name": "Canal", "line": [[-30, 45.2], [30, 45.2]], "largeur": 1})
        c = base_circ()
        c["hub"] = [[500, 500], [501, 500], [501, 501]]
        c["places"] = [{"id": "place", "circle": [0, 0, 40]}]
        a = math.radians(80)
        lot = {"id": "e1", "circle": [42.5 * math.cos(a), 42.5 * math.sin(a), 2.5],
               "porte": [40 * math.cos(a), 40 * math.sin(a)], "facade": "vers la place", "regarde": "place"}
        c["batiments"] = {"etals": {"categorie": "service", "lots": [lot]}}
        m = cpl.Model(sources(p, c), False, "rigole", cpl.Report("t"))
        e = m.elements["etals.e1"]
        self.assertFalse(e.shape.cells() & m.water_cells, "le cercle seul reste hors de l'eau")
        self.assertIn("etals.e1", ids(cpl.run(sources(p, c)), 3))
        p["eau"][0]["line"] = [[-30, 49], [30, 49]]
        self.assertNotIn("etals.e1", ids(cpl.run(sources(p, c)), 3))

    def test_ruelle_est_un_chemin(self):
        p = base_plan()
        p["elements"].append(bat("Ruelle", [0, 0, 20, 5]))
        c = base_circ()
        c["hub"] = [[500, 500], [501, 500], [501, 501]]
        c["places"] = [{"id": "pl", "rect": [-10, -10, 0, 10]}]
        r = cpl.run(sources(p, c))
        self.assertIn("ruelle", ids(r, 4))
        c["chemins"] = [chemin("ruelle", [[0, 2.5], [20, 2.5]], largeur=5, rang=3, ref="ruelle")]
        r = cpl.run(sources(p, c))
        self.assertNotIn("ruelle", ids(r, 4) | ids(r, 9))
        self.assertIn("ruelle", ids(r, 2))  # le bout est (20, 2,5) ne mène nulle part


class Enceinte(unittest.TestCase):
    """Contrôle 11 (conception cite-reduction §2.6) : rien sur l'emprise réelle du rempart, rien hors de l'enceinte."""

    @staticmethod
    def msgs(rep):
        return " | ".join(d.msg for d in rep.ctrl(11))

    def test_batiment_pousse_de_trois_blocs_sur_le_rempart(self):
        # Mur est en x = 300 : cœur de 6 blocs, cases x 297..302. Entre les tours de flanc z -25 et z 25.
        p = base_plan()
        p["elements"].append(bat("Forge", [280, -10, 296, 10]))
        self.assertNotIn("forge", ids(cpl.run(sources(p, base_circ())), 11))
        p["elements"][0]["rect"] = [283, -10, 299, 10]
        r = cpl.run(sources(p, base_circ()))
        self.assertIn("forge", ids(r, 11))
        self.assertIn("mur 1", self.msgs(r))

    def test_batiment_dans_le_bastion_nord_hors_de_la_bande(self):
        # Sommet nord (0, -300) : bastion de rayon 14, alors que le bâtiment est à plus de 7 blocs de l'axe des murs.
        p = base_plan()
        p["enceinte"]["hexagone"] = [[0, -300], [300, -100], [300, 300], [-300, 300], [-300, -100]]
        p["elements"].append(bat("Kiosque", [-5, -288, 5, -280]))
        m = cpl.Model(sources(p, base_circ()), False, "rigole", cpl.Report("t"))
        axe = min(cpl.dist_polyline(p["enceinte"]["hexagone"], True, x + 0.5, z + 0.5) for x, z in m.elements["kiosque"].shape.cells())
        self.assertGreater(axe, 3 + 2)
        r = cpl.run(sources(p, base_circ()))
        self.assertIn("kiosque", ids(r, 11))
        self.assertIn("bastion nord", self.msgs(r))
        p["elements"][0]["rect"] = [-5, -260, 5, -250]
        self.assertNotIn("kiosque", ids(cpl.run(sources(p, base_circ())), 11))

    def test_chemin_par_un_percement_mais_pas_ailleurs(self):
        p = base_plan()
        p["routes"].append({"name": "Route de l'est", "line": [[200, 0], [400, 0]], "largeur": 6})
        c = base_circ()
        r = cpl.run(sources(p, c))
        self.assertNotIn("route_de_l_est", ids(r, 11))
        # Une allée (rang 3) qui finit contre le mur ne le perce pas : elle bute sur la courtine.
        c["chemins"] = [chemin("allee", [[250, 100], [299, 100]], largeur=3, rang=3, fin="coin:x")]
        self.assertIn("allee", ids(cpl.run(sources(p, c)), 11))

    def test_poterne_declaree_sans_percement(self):
        p = base_plan()
        c = base_circ()
        c["poternes"] = [{"id": "poterne_est", "c": [300, 0]}]
        self.assertIn("poterne_est", ids(cpl.run(sources(p, c)), 11))
        p["routes"].append({"name": "Route de l'est", "line": [[200, 0], [400, 0]], "largeur": 6})
        self.assertNotIn("poterne_est", ids(cpl.run(sources(p, c)), 11))

    def test_porte_sud_exceptee(self):
        # La boîte du châtelet (Rempart.GATE) est dessinée par la porte elle-même : un pont-levis y passe.
        p = base_plan()
        p["enceinte"]["hexagone"] = [[0, -300], [245, -175], [245, 80], [0, 150], [-245, 80], [-245, -175]]
        c = base_circ()
        c["chemins"] = [chemin("axe_sud", [[0, 100], [0, 158]], largeur=8, rang=1, fin="coin:x")]
        self.assertNotIn("axe_sud", ids(cpl.run(sources(p, c)), 11))

    def test_debord_hors_de_l_enceinte(self):
        p = base_plan()
        p["elements"].append(bat("Halle", [270, -50, 320, -40]))
        r = cpl.run(sources(p, base_circ()))
        self.assertIn("déborde hors de l'enceinte", self.msgs(r))

    def test_decor_et_reserve_a_valider(self):
        p = base_plan()
        p["elements"].append({"id": "arbre", "name": "Arbre", "kind": "decor", "y": 70, "rect": [283, -10, 299, 10]})
        r = cpl.run(sources(p, base_circ()))
        self.assertNotIn("arbre", ids(r, 11))
        self.assertIn("arbre", {d.id for d in r.a_valider if d.ctrl == 11})

    def test_murs_json_remplace_la_reconstruction(self):
        p = base_plan()
        p["elements"].append(bat("Forge", [0, 0, 4, 4]))
        s = sources(p, base_circ())
        s["murs"] = {"rempart": [[2, 2]], "passages": []}
        r = cpl.run(s)
        self.assertIn("forge", ids(r, 11))
        self.assertTrue(any("murs.json" in i for i in r.infos))

    def test_tour_porte_d_un_mur_interieur(self):
        # Mur intérieur x = 0 (cases x -3..2), percé en z = 0 par une rue de 6 (demi-percement 5) : la tour-porte de
        # PortesDeVille couvre s 192..208 (z -8..7) et d -5..5 (x -5..4), son passage voûté |s - 200| <= 4,5 (z -5..4).
        p = base_plan()
        p["enceinte"]["murs_interieurs"] = [{"name": "Mur du test", "line": [[0, -200], [0, 200]]}]
        p["routes"].append({"name": "Rue du test", "line": [[-100, 0], [100, 0]], "largeur": 6})
        p["elements"].append(bat("Echoppe", [4, 6, 10, 12]))
        m = cpl.Model(sources(p, base_circ()), False, "rigole", cpl.Report("t"))
        r = cpl.Rempart(m)
        self.assertIn((4, 7), r.tours_portes)
        self.assertNotIn((4, 8), r.tours_portes)
        self.assertNotIn((5, 7), r.tours_portes)
        self.assertIn((-5, 4), r.tours_portes_passages)
        self.assertNotIn((-5, 5), r.tours_portes_passages)
        # La tour sort du mur : l'échoppe collée à sa face est sur l'emprise, la rue passe sous la voûte
        rep = cpl.run(sources(p, base_circ()))
        self.assertIn("echoppe", ids(rep, 11))
        self.assertIn("tour-porte", self.msgs(rep))
        self.assertNotIn("rue_du_test", ids(rep, 11))
        p["elements"][0]["rect"] = [4, 10, 10, 16]
        self.assertNotIn("echoppe", ids(cpl.run(sources(p, base_circ())), 11))
        # Une allée qui longe la face du mur passe sous la voûte mais bute sur les piles de la tour
        c = base_circ()
        c["chemins"] = [chemin("allee_du_test", [[4.5, -50], [4.5, 50]], largeur=1, rang=3)]
        rep = cpl.run(sources(p, c))
        self.assertIn("allee_du_test", ids(rep, 11))
        self.assertIn("tour-porte", self.msgs(rep))

    def test_flancs_comme_le_java(self):
        # Rempart.flanks : un côté de 600 blocs porte round(600 / 52) = 12 flancs, à 3 blocs vers la campagne.
        m = cpl.Model(sources(base_plan(), base_circ()), False, "rigole", cpl.Report("t"))
        flancs = [t for t in cpl.Rempart(m).rounds if t[0] == "tour de flanc"]
        est = sorted(t[2] for t in flancs if t[1] > 0 and abs(t[1] - 303) <= 1)
        self.assertEqual(len(est), 12)
        self.assertEqual(est[0], -275)


@unittest.skipUnless((RES / "plan.json").exists(), "plan.json absent")
class EnceinteReelle(unittest.TestCase):
    def test_plan_livre_sans_erreur_c11(self):
        r = cpl.run(cpl.load_sources(), variante="rigole")
        self.assertEqual([d.line() for d in r.ctrl(11)], [])

    EXPORT = cpl.HERE.parents[1] / "build" / "cite-plan-effectif"

    @unittest.skipUnless((EXPORT / cpl.MURS_EXPORT).exists(), "pas d'export murs.json (./gradlew test)")
    def test_reconstruction_egale_l_export(self):
        s = cpl.load_sources(self.EXPORT)
        m = cpl.Model(s, False, "rigole", cpl.Report("t"))
        ecart = cpl.ecart_emprises(m)
        self.assertEqual(ecart["export_seul"][:10], [])
        self.assertEqual(ecart["reconstruction_seule"][:10], [])

    @unittest.skipUnless("_reduction" in cpl.read_json(RES / "plan.json") if (RES / "plan.json").exists() else False,
                         "plan 80 % pas encore livré (tâche T1)")
    def test_lots_apres_retrait_de_la_rangee(self):
        # 25 lots à 100 % : rangée 4, colombages ouest 3 (m1, m2, m3). À 80 % : rangée retirée, m3 seul sur son emprise.
        # B2a : les 14 étals de l'arc du croissant laissent la place aux 8 étals de la fontaine (7 maisons + 8 étals).
        m = cpl.Model(cpl.load_sources(), False, "rigole", cpl.Report("t"))
        self.assertEqual(sum(len(v) for v in m.lots.values()), 15)
        self.assertEqual(len(m.lots["etals_de_la_fontaine"]), 8)
        self.assertNotIn("etals_du_marche", m.lots)
        self.assertEqual(m.elements["etals_du_marche"].kind, "place")
        self.assertNotIn("rangee_grand_rue_ouest", m.elements)
        self.assertEqual(sorted(l.rsplit(".", 1)[1] for l in m.lots["maisons_a_colombages_ouest"]), ["m1", "m2"])
        seuls = [p for p, v in m.lots.items() if p != "maisons_a_colombages_ouest" and len(v) == 1 and "m3" in (p + v[0])]
        self.assertEqual(len(seuls), 1, f"m3 autonome introuvable : {sorted(m.lots)}")

    def test_etals_de_la_fontaine_hors_de_l_eau(self):
        # Revue B2a : les étals du nord mordaient sur le Canal du Croissant (z -20 à -23), cercle déclaré et 5 × 5 tourné.
        for v in ("rigole", "suppression"):
            m = cpl.Model(cpl.load_sources(), False, v, cpl.Report("t"))
            for lid in m.lots["etals_de_la_fontaine"]:
                self.assertEqual(cpl.emprise_posee(m.elements[lid]) & m.water_cells, set(), f"{lid} ({v})")


if __name__ == "__main__":
    unittest.main()
