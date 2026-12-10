# [claude-build]
"""Le vol simule de la paravoile connait les courants d'air de travers (aile A de la Tour des Souffles) : meme calcul que le mod
(CourantAirCalcul.travers et ParavoileClient.piloter) - la derive rattrape sa cible d'un quart d'ecart par tick, deux courants opposes
s'annulent, la force 3 pousse 30 % plus fort que la 2 et la 1 30 % de moins.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_vol_travers
"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
import souffles_vol as sv  # noqa: E402

LARGE = (0, 0, -40, 80, 80, 40)             # une boite de courant qui couvre tout l'espace de l'essai
SANS_BLOC = {}


def tout_droit(lacet=-90.0):
    """Un pilote qui garde le cap (lacet -90 : vers l'est, +x) et Avancer."""
    return lambda t, p, monte: (lacet, 0.0, 1)


def vole(travers, ticks=30, depart=(0.5, 60.0, 0.5), vitesse=(0.0, 0.0, 0.0), pilote=None):
    monde = sv.Monde(SANS_BLOC, [], travers)
    fin, trace = sv.vol(monde, depart, vitesse, pilote or tout_droit(), ticks)
    return trace[-1][1], trace


class TestCourantsDeTravers(unittest.TestCase):
    def test_sans_courant_de_travers_le_vol_ne_derive_pas(self):
        fin, _ = vole([])
        self.assertAlmostEqual(fin[2], 0.5, delta=0.01)

    def test_un_courant_vers_le_sud_pousse_vers_z_positif_et_pas_vers_x(self):
        sans, _ = vole([])
        avec, _ = vole([(LARGE, (0, 1), 2)])
        self.assertGreater(avec[2] - sans[2], 3.0)                                  # ~ 0,25 b/tick, apres la montee en prise
        self.assertAlmostEqual(avec[0], sans[0], delta=0.01)

    def test_la_derive_monte_en_douceur_et_se_stabilise_pres_de_0_25_par_tick(self):
        _, trace = vole([(LARGE, (0, 1), 2)], ticks=60)
        z = [0.5] + [p[2] for _, p, _ in trace]
        pas = [b - a for a, b in zip(z, z[1:])]
        self.assertAlmostEqual(pas[0], 0.25 * 0.25, delta=0.001)                    # le premier pas : un quart de l'ecart a la cible
        self.assertAlmostEqual(pas[-1], 0.25, delta=0.01)
        self.assertTrue(all(b >= a - 1e-9 for a, b in zip(pas, pas[1:])), pas)      # jamais de retour en arriere

    def test_deux_courants_opposes_s_annulent(self):
        fin, _ = vole([(LARGE, (0, 1), 2), (LARGE, (0, -1), 2)])
        self.assertAlmostEqual(fin[2], 0.5, delta=0.01)

    def test_la_force_3_pousse_30_pour_cent_plus_fort_et_la_force_1_30_pour_cent_moins(self):
        d1 = vole([(LARGE, (0, 1), 1)], ticks=60)[0][2] - 0.5
        d2 = vole([(LARGE, (0, 1), 2)], ticks=60)[0][2] - 0.5
        d3 = vole([(LARGE, (0, 1), 3)], ticks=60)[0][2] - 0.5
        self.assertAlmostEqual(d1 / d2, 0.7, delta=0.03)
        self.assertAlmostEqual(d3 / d2, 1.3, delta=0.03)

    def test_hors_de_la_boite_du_courant_rien_ne_pousse(self):
        loin = (0, 0, 20, 80, 80, 30)                                               # le vol part de z 0,5 vers l'est : jamais dedans
        fin, _ = vole([(loin, (0, 1), 2)])
        self.assertAlmostEqual(fin[2], 0.5, delta=0.01)

    def test_un_courant_de_travers_n_empeche_pas_un_mur_d_arreter_le_vol(self):
        mur = {(x, y, z): ("minecraft:stone", ()) for x in (10,) for y in range(50, 70) for z in range(-20, 20)}
        monde = sv.Monde(mur, [], [(LARGE, (0, 1), 2)])
        fin, trace = sv.vol(monde, (0.5, 60.0, 0.5), (0.0, 0.0, 0.0), tout_droit(), 80)
        self.assertLess(max(p[0] for _, p, _ in trace), 10.0)                       # le mur arrete la glisse en x


if __name__ == "__main__":
    unittest.main()
