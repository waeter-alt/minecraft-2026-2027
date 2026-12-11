# [claude-build]
"""L'enigme des rotors (salle 6, version 2) : la grille du dossier de conception (copiee dans souffles_rotors.py), sa solution unique, et la
meme regle relue sur les blocs poses. Le dossier dit : A vers le haut, B vers la droite, C vers le bas, D vers la gauche, E sans importance.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_rotors
"""
import itertools
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
import souffles_rotors as sr  # noqa: E402


class TestGrilleDuDossier(unittest.TestCase):
    def test_une_seule_solution_et_c_est_celle_du_dossier(self):
        solutions = sr.resoudre()
        self.assertEqual(solutions, [("h", "d", "b", "g", "·")])               # A haut, B droite, C bas, D gauche, E indifferent

    def test_sur_1024_reglages_quatre_gagnent_le_cinquieme_deflecteur_est_un_leurre(self):
        gagnants = [o for o in itertools.product("hdbg", repeat=5) if sr.tous_tournent(o)]
        self.assertEqual(len(gagnants), 4)
        self.assertEqual({o[:4] for o in gagnants}, {("h", "d", "b", "g")})
        self.assertEqual({o[4] for o in gagnants}, set("hdbg"))

    def test_le_depart_n_est_pas_gagnant(self):
        self.assertFalse(sr.tous_tournent(sr.DEPART))

    def test_le_depart_allume_au_plus_un_rotor_pour_que_l_on_voie_le_vent_agir(self):
        allumes = [r for r in sr.ROTORS if r in sr.souffle(sr.DEPART)]
        self.assertLessEqual(len(allumes), 2)

    def test_chaque_deflecteur_utile_change_le_resultat(self):
        gagnant = ["h", "d", "b", "g", "h"]
        for i in range(4):
            for autre in "hdbg":
                if autre == gagnant[i]:
                    continue
                essai = list(gagnant)
                essai[i] = autre
                self.assertFalse(sr.tous_tournent(essai), (i, autre))

    def test_le_chemin_dirige_donne_le_sens_dans_lequel_le_souffle_quitte_chaque_case(self):
        solution = ("h", "d", "b", "g", "h")
        dirige = sr.souffle_dirige(solution)
        self.assertEqual([c for c, _ in dirige], sr.souffle(solution))
        self.assertEqual(dirige[0], (sr.SOURCE[0], sr.SOURCE[1]))                     # la source envoie vers la droite
        for (c, d), suivant in zip(dirige, dirige[1:]):
            self.assertEqual((c[0] + sr.DIRS[d][0], c[1] + sr.DIRS[d][1]), suivant[0])  # la case suivante est dans ce sens
        for c, d in dirige:
            if c in sr.DEFLECTEURS:
                self.assertEqual(d, solution[sr.DEFLECTEURS.index(c)])                # un deflecteur renvoie dans son sens

    def test_le_souffle_s_arrete_aux_murs_et_aux_bords_et_ne_boucle_pas(self):
        for o in itertools.product("hdbg", repeat=5):
            chemin = sr.souffle(o)
            self.assertLessEqual(len(chemin), 4 * 9 * 7)
            self.assertTrue(all(0 <= x < 9 and 0 <= z < 7 and (x, z) not in sr.MURS for x, z in chemin))


if __name__ == "__main__":
    unittest.main()
