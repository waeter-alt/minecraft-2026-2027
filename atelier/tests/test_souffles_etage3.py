# [claude-build]
"""La Tour des Souffles, version 4 (la galerie du Nid, l'Aire de la Bourrasque, le Sanctuaire, le premier envol) : la forme des salles, le
parcours controle sur les blocs poses (la cle du Nid ouvre la porte ; aucun raccourci vers l'Aire ni le Sanctuaire), le vol de la paravoile
simule depuis la fenetre jusqu'a la plateforme 11, sans lancer le jeu.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_etage3
"""
import math
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import souffles_etage2 as e2  # noqa: E402
import souffles_etage3 as e3  # noqa: E402
import souffles_grappin as grappin  # noqa: E402
import souffles_vol as sv  # noqa: E402
import verif_souffles as verif  # noqa: E402
from test_souffles import BLOCS, INFOS, nom  # noqa: E402

VIDES = ("minecraft:air", "minecraft:light")
ANCRES = [tuple(a) for a in INFOS["ancres"]]


def vide(c):
    return nom(c) in VIDES


class TestGalerieDuNid(unittest.TestCase):
    def test_la_galerie_monte_d_un_demi_bloc_par_colonne_de_51_a_64_puis_le_pont_jusqu_a_67(self):
        z = e3.GAL_Z[0] + 1
        hauteurs = []
        for j in range(e3.GAL_PLAT + e3.GAL_COLONNES):
            x = e3.GAL_X0 + j
            y = next(y for y in range(75, 40, -1) if nom((x, y, z)) in ("minecraft:smooth_quartz_slab",))
            hauteurs.append(y + (0.5 if dict(BLOCS[(x, y, z)][1])["type"] == "bottom" else 1.0))
        self.assertEqual(hauteurs[:2], [51.0, 51.0])
        self.assertEqual(hauteurs[-1], 64.0)
        for a, b in zip(hauteurs[2:], hauteurs[3:]):
            self.assertEqual(b - a, 0.5)
        xp = e3.PONT_X[0] + 1
        pont = [next(y for y in range(75, 40, -1) if nom((xp, y, zz)) == "minecraft:smooth_quartz_slab" or nom((xp, y, zz)) in (
            "minecraft:smooth_quartz", "donjon:pierre_blonde")) for zz in range(e3.PONT_Z0, e3.PONT_Z1 - 1, -1)]
        self.assertEqual(pont[-1] + 1, e3.PIEDS3)

    def test_aucun_garde_corps_ne_barre_l_entree_du_pont_ni_la_porte_du_nid(self):
        for x in range(e3.PONT_X[0], e3.PONT_X[1] + 1):
            for y in range(60, 70):
                self.assertNotEqual(nom((x, y, e3.GAL_Z[0] - 1)), "donjon:garde_corps", (x, y))
        px, py, pz = e2.PORTE_NID
        for dx in (1, 2):
            for dy in (0, 1, 2):
                self.assertTrue(vide((px + dx, py + dy, pz)), (dx, dy))


class TestAire(unittest.TestCase):
    def test_un_cercle_de_18_de_rayon_a_ciel_ouvert_avec_un_bassin_carre_de_12_et_5_de_fond(self):
        cx, cz = e3.AIRE_C
        for x, z in ((cx + 17, cz), (cx - 17, cz), (cx, cz + 17), (cx, cz - 17)):
            self.assertNotIn(nom((x, e3.E3, z)), VIDES, (x, z))
        for x, z in ((cx + 19, cz), (cx, cz - 19)):
            self.assertIn(nom((x, e3.E3, z)), VIDES, (x, z))
        for x in range(cx - 17, cx + 18, 6):
            for y in range(e3.E3 + 9, e3.E3 + 20):
                self.assertTrue(vide((x, y, cz)) or nom((x, y, cz)) == "donjon:ancrage", (x, y))                # pas de toit
        bx0, bx1, bz0, bz1 = e3.BASSIN
        self.assertEqual((bx1 - bx0 + 1, bz1 - bz0 + 1), (12, 12))
        for x in range(bx0, bx1 + 1):
            for z in range(bz0, bz1 + 1):
                for y in range(e3.BASSIN_FOND + 1, e3.E3 + 1):
                    self.assertEqual(nom((x, y, z)), "minecraft:water", (x, y, z))
                self.assertNotIn(nom((x, e3.BASSIN_FOND, z)), VIDES)
        self.assertEqual(e3.E3 - e3.BASSIN_FOND, 5)

    def test_quatre_mats_de_8_dont_l_ancrage_n_existe_que_pendant_le_combat(self):
        self.assertEqual(len(e3.MATS), 4)
        for mx, mz in e3.MATS:
            for y in range(e3.E3 + 1, e3.E3 + 1 + e3.HAUT_MAT):
                self.assertEqual(nom((mx, y, mz)), "minecraft:stripped_oak_log")
            haut = (mx, e3.E3 + 1 + e3.HAUT_MAT, mz)
            self.assertEqual(nom(haut), "minecraft:waxed_lightning_rod")                                          # inerte au depart
            self.assertNotIn(haut, INFOS["ancres"])
        self.assertEqual(INFOS["etage3"]["aire"]["ancres_mats"], [(mx, e3.E3 + 9, mz) for mx, mz in e3.MATS])
        self.assertFalse([p for p, b in BLOCS.items() if b[0] == "donjon:ancrage" and p[1] >= e3.E3 + 5 and p[0] > -30 and p[2] < 60 and p[2] > 20])

    def test_l_entree_est_ouverte_et_la_sortie_fermee_par_une_herse_de_trois_de_large_et_4_de_haut(self):
        aire = INFOS["etage3"]["aire"]
        self.assertEqual(len(aire["entree"]), 12)
        self.assertEqual(len(aire["sortie"]), 12)
        for c in aire["entree"]:
            self.assertTrue(vide(c), c)
        for c in aire["sortie"]:
            self.assertEqual(nom(c), "minecraft:iron_bars", c)


class TestSanctuaire(unittest.TestCase):
    def test_une_immense_fenetre_dans_le_mur_et_la_paroi_du_puits_et_un_sol_continu_jusqu_au_balcon_3(self):
        x0, x1, z0, z1 = e3.SANCTUAIRE
        f0, f1 = e3.FENETRE
        self.assertGreaterEqual(f1 - f0 + 1, 13)
        for z in range(f0, f1 + 1):
            for y in range(e3.PIEDS3, e3.PIEDS3 + 10):
                for x in range(x1 - 1, -19):
                    self.assertTrue(vide((x, y, z)), (x, y, z))
            for x in range(x1 - 1, -21):
                self.assertNotIn(nom((x, e3.E3, z)), VIDES, (x, z))                                  # le seuil de la fenetre, sur toute sa largeur
            if -4 <= z <= 4:
                for x in range(-21, -10):
                    self.assertNotIn(nom((x, e3.E3, z)), VIDES, (x, z))                              # puis le Balcon 3 jusqu'au bout
        self.assertEqual((x1 - x0 + 1, z1 - e3.SANCTUAIRE[2] + 1), (31, 28))

    def test_le_nid_et_son_coffre_et_la_porte_du_couloir(self):
        self.assertEqual(nom(e3.COFFRE_NID_SALLE), "minecraft:chest")
        self.assertTrue(any(nom((e3.COFFRE_NID_SALLE[0] + dx, e3.PIEDS3, e3.COFFRE_NID_SALLE[2] + dz)) == "minecraft:hay_block"
                            for dx in range(-6, 7) for dz in range(-6, 7)))
        x0, x1, z0, z1 = e3.SANCTUAIRE
        for x in range(e3.SORTIE_X[0], e3.SORTIE_X[1] + 1):
            for y in range(e3.PIEDS3, e3.PIEDS3 + 3):
                self.assertTrue(vide((x, y, z1)), (x, y))
                self.assertTrue(vide((x, y, z1 + 3)), (x, y))


class TestLeVolDeLaParavoile(unittest.TestCase):
    def test_de_la_fenetre_la_paravoile_pose_sur_la_plateforme_11_depuis_tout_le_bord_du_balcon_3(self):
        monde = sv.Monde(BLOCS, [])                                                                    # les courants du Grand Souffle dorment encore
        plateforme = INFOS["plateformes"]["etage2"]
        for z in (-3.0, -1.5, 0.5, 2.0, 3.5):
            fin, arrive, ticks, haut = verif.envol(monde, INFOS, (-10.0, e3.PIEDS3 + 0.5, z))               # en l'air, au bord du Balcon 3
            self.assertEqual(fin, "pose", (z, fin, arrive, ticks))
            self.assertAlmostEqual(arrive[1], plateforme["y"] + 1, delta=0.01)
            self.assertLessEqual(ticks, sv.ENDURANCE * 0.8, (z, ticks))                                # dans la jauge, avec de la marge
            self.assertLessEqual(haut, e3.PIEDS3 + 0.6)                                                # on ne monte pas : la voile ne fait que descendre

    def test_la_plateforme_11_est_12_blocs_plus_bas_et_eclairee(self):
        self.assertEqual(INFOS["plateformes"]["etage3"]["y"] - INFOS["plateformes"]["etage2"]["y"], 12)
        self.assertEqual(e3.PIEDS3 - (INFOS["plateformes"]["etage2"]["y"] + 1), 12)
        lanternes = [p for p, b in BLOCS.items() if b[0] == "minecraft:sea_lantern" and p[1] == puits_etage2() + 1 and 11 <= p[0] <= 21]
        self.assertGreaterEqual(len(lanternes), 4)


def puits_etage2():
    return INFOS["plateformes"]["etage2"]["y"] + 1


class TestParcoursDeLEtage3(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tout = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True, paravoile=True)
        cls.sans_paravoile = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True)
        cls.sans_cle = verif.atteindre(BLOCS, INFOS, grappin=True, cape=True, evenements=(
            "la grille de la galerie", "la grille de l'escalier", "la grille de l'anneau", "la porte d'etain"))

    def _perche(self, cle):
        return tuple(math.floor(v) for v in INFOS["plateformes"][cle]["perche"][:3])

    def test_avec_la_cle_on_monte_a_l_aire_puis_au_sanctuaire_et_la_paravoile_mene_a_la_plateforme_11(self):
        for cle in ("galerie_nid", "aire", "sanctuaire"):
            self.assertIn(self._perche(cle), self.tout, cle)
        self.assertIn((-11, e3.PIEDS3, 0), self.tout)                                                  # le bord du Balcon 3
        self.assertIn(self._perche("etage2"), self.tout)                                              # la plateforme 11

    def test_sans_la_paravoile_la_plateforme_11_reste_hors_de_portee_depuis_l_etage_3(self):
        self.assertIn(self._perche("sanctuaire"), self.sans_paravoile)
        self.assertNotIn(self._perche("etage2"), self.sans_paravoile)

    def test_aucun_raccourci_vers_l_aire_ni_le_sanctuaire_sans_la_cle_du_nid(self):
        cx, cz = e3.AIRE_C
        aire = [c for c in self.sans_cle if c[1] >= e3.PIEDS3 - 1 and (c[0] - cx) ** 2 + (c[2] - cz) ** 2 < e3.AIRE_R ** 2]
        self.assertFalse(aire[:5])
        x0, x1, z0, z1 = e3.SANCTUAIRE
        self.assertFalse([c for c in self.sans_cle if c[1] >= e3.PIEDS3 and x0 <= c[0] <= x1 and z0 <= c[2] <= z1][:5])
        self.assertFalse([c for c in self.sans_cle if c[1] >= e3.PIEDS3][:5])                          # rien du tout a l'etage 3

    def test_le_toit_du_carillon_n_est_pas_un_chemin(self):
        toit = [c for c in self.tout if c[1] == e2.TOIT_C + 1 and e2.CARILLON[0] <= c[0] <= e2.CARILLON[1] and e2.CARILLON[2] <= c[2] <= e2.CARILLON[3]]
        self.assertFalse(toit[:5])


if __name__ == "__main__":
    unittest.main()
