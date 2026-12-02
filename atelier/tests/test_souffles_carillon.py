# [claude-build]
"""L'enigme du Carillon (salle 8, version 3) : la table des boutons du dossier de conception (copiee dans souffles_carillon.py), sa solution
unique et la regle de bascule. Le dossier dit : appuyer sur A, C et D, une fois chacun, dans n'importe quel ordre ; B ne sert pas.
    cd atelier/tests && ../../../../minecraft-2026-2027/test-local/venv/Scripts/python.exe -m unittest test_souffles_carillon
"""
import itertools
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
import souffles_carillon as sc  # noqa: E402


class TestTableDuDossier(unittest.TestCase):
    def test_cinq_fanions_quatre_boutons(self):
        self.assertEqual(sc.FANIONS, 5)
        self.assertEqual(len(sc.BOUTONS), 4)

    def test_une_seule_combinaison_A_C_D(self):
        self.assertEqual(sc.resoudre(), [(0, 2, 3)])                              # A, C, D

    def test_l_ordre_et_les_appuis_en_double_ne_changent_rien(self):
        for ordre in itertools.permutations((0, 2, 3)):
            self.assertEqual(sc.fanions(ordre), {0, 1, 2, 3, 4})
        self.assertEqual(sc.fanions((0, 1, 1, 2, 3, 0, 0)), {0, 1, 2, 3, 4})       # B deux fois, A trois : A, C, D restent a l'etat voulu
        self.assertEqual(sc.fanions(()), set())

    def test_le_bouton_B_est_un_leurre_et_aucun_autre_ensemble_ne_reussit(self):
        reussis = [m for m in range(16) if sc.fanions([k for k in range(4) if m >> k & 1]) == set(range(5))]
        self.assertEqual(reussis, [0b1101])                                       # A (bit 0), C (bit 2), D (bit 3)

    def test_chaque_bouton_bascule_plusieurs_fanions_et_aucun_ne_les_allume_tous(self):
        for bouton in sc.BOUTONS:
            self.assertGreaterEqual(len(bouton), 3)
            self.assertLess(len(bouton), sc.FANIONS)

    def test_masques_et_basculement_pour_le_datapack(self):
        self.assertEqual([sc.masque(k) for k in range(4)], [0b11001, 0b00111, 0b11010, 0b11100])


if __name__ == "__main__":
    unittest.main()
