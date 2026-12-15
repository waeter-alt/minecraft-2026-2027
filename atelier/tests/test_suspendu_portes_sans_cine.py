# [claude-build] Tests de atelier/scripts/suspendu_portes_sans_cine.py : les portes a cle s'ouvrent sans cinematique.
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_portes_sans_cine as psc  # noqa: E402


def ouvrir(n, couleur):
    return (f"# [claude-build] Ouvre la porte {n} ({couleur}) : une cinematique montre la porte qui se leve.\n"
            f"clear @s donjon:cle_{couleur} 1\n"
            f"scoreboard players set #p{n} suspendu 1\n"
            "scoreboard players operation #libre cine = #t cine\n"
            f"execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_porte{n}\n"
            f"execute unless score #libre cine matches 0 run function atelier:suspendu_p{n}_lever\n")


PM1 = ("scoreboard players set #pm1 suspendu 1\nscoreboard players operation #libre cine = #t cine\n"
       "execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_portem1\n"
       "execute unless score #libre cine matches 0 run function atelier:suspendu_pm1_lever\n")


class TestPortes(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for n, c in ((1, "bleue"), (2, "jaune"), (3, "rouge")):
            (self.d / f"suspendu_ouvrir_p{n}.mcfunction").write_text(ouvrir(n, c), encoding="utf-8")
        (self.d / "suspendu_ouvrir_pm1.mcfunction").write_text(PM1, encoding="utf-8")
        (self.d / "suspendu_reset.mcfunction").write_text("say reset\n", encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        psc.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_portes_a_cle_sans_cinematique(self):
        for n, c in ((1, "bleue"), (2, "jaune"), (3, "rouge")):
            t = self.lire(f"suspendu_ouvrir_p{n}")
            self.assertNotIn("cine", t.replace("cinematique", ""), n)
            self.assertIn(f"clear @s donjon:cle_{c} 1", t)
            self.assertIn(f"scoreboard players set #p{n} suspendu 1", t)
            self.assertTrue(t.rstrip().endswith(f"function atelier:suspendu_p{n}_lever"), n)

    def test_porte_du_sous_sol_garde_la_sienne(self):
        self.assertEqual(PM1, self.lire("suspendu_ouvrir_pm1"))

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        psc.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})


if __name__ == "__main__":
    unittest.main()
