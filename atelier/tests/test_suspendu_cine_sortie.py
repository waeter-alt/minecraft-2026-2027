# [claude-build] Tests de atelier/scripts/suspendu_cine_sortie.py : apres le Gardien, une cinematique montre la sortie qui s'ouvre.
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_cine_sortie as cs  # noqa: E402

VAINCU = ("# [claude-build] Le Gardien des Racines est mort : la sortie de la salle du boss s'ouvre.\n"
          "scoreboard players set #boss suspendu 3\n"
          "function atelier:suspendu_ss3_ouvrir_sortie\n"
          'execute positioned 205 -58 -20 run title @a[distance=..90] title {"text":"Le Gardien est vaincu","color":"green"}\n')
CADRE = ("scoreboard players add #t cine 1\n"
         "execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"
         "execute if score #id cine matches 60 run function atelier:suspendu_cine_cle\n"
         "execute unless score #id cine matches 60 if score #t cine matches 112.. run function atelier:suspendu_cine_fin\n")


class TestCineSortie(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.d = Path(self.tmp.name) / "data/atelier/function"
        self.d.mkdir(parents=True)
        (self.d / "suspendu_ss3_vaincu.mcfunction").write_text(VAINCU, encoding="utf-8")
        (self.d / "suspendu_cine_cadre.mcfunction").write_text(CADRE, encoding="utf-8")
        (self.d / "suspendu_reset.mcfunction").write_text("say reset\n", encoding="utf-8")
        sys.argv = ["x", self.tmp.name]
        cs.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_la_mort_du_gardien_lance_la_cinematique(self):
        v = self.lire("suspendu_ss3_vaincu")
        self.assertIn("scoreboard players set #boss suspendu 3", v)
        self.assertIn("execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_sortie", v)
        self.assertIn("execute unless score #libre cine matches 0 run function atelier:suspendu_ss3_ouvrir_sortie", v)
        self.assertNotIn("\nfunction atelier:suspendu_ss3_ouvrir_sortie", v)
        self.assertIn("Le Gardien est vaincu", v)

    def test_la_cinematique_ouvre_la_grille_sous_les_yeux(self):
        d = self.lire("suspendu_cine_debut_sortie")
        self.assertIn(f"scoreboard players set #id cine {cs.ID}", d)
        self.assertIn("positioned 205 -58 -20 as @a[distance=..90,gamemode=!spectator] at @s run function atelier:suspendu_cine_joueur", d)
        s = self.lire("suspendu_cine_sortie")
        self.assertEqual(110, sum(1 for l in s.splitlines() if " run tp @e[type=minecraft:armor_stand,tag=cine_cam] " in l))
        self.assertIn(f"execute if score #t cine matches {cs.OUVERTURE} run function atelier:suspendu_ss3_ouvrir_sortie", s)
        self.assertNotIn("actionbar", s)                       # pas de texte qui donne la solution
        self.assertNotIn("title", s)

    def test_la_camera_regarde_la_grille_depuis_la_caverne(self):
        x, y, z, yaw, pitch = cs.IMAGES[-1]
        self.assertLess(x, 233)                                # reste dans la caverne, devant la grille
        self.assertGreater(x, 222)
        self.assertTrue(-100 < yaw < -80, yaw)                 # tournee vers l'est (loin de +-180, ou l'angle saute)
        x0 = cs.IMAGES[0][0]
        self.assertLess(x0, 218)

    def test_branchee_dans_le_cadre_une_seule_fois(self):
        cs.main()
        c = self.lire("suspendu_cine_cadre")
        self.assertEqual(1, c.count(f"execute if score #id cine matches {cs.ID} run function atelier:suspendu_cine_sortie"))
        self.assertLess(c.index("suspendu_cine_sortie"), c.index("suspendu_cine_fin"))
        self.assertEqual(1, self.lire("suspendu_ss3_vaincu").count("suspendu_cine_debut_sortie"))


if __name__ == "__main__":
    unittest.main()
