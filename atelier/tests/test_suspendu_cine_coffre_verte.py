# [claude-build] Tests de atelier/scripts/suspendu_cine_coffre_verte.py : apres les 3 vagues de la salle verte, une cinematique sans texte montre le coffre.
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_cine_coffre_verte as cv  # noqa: E402

SV_FIN = """# [claude-build] Les 3 vagues sont vaincues : le coffre de la cle jaune apparait au centre (on repart d'une case vide).
scoreboard players set #sv suspendu 2
setblock -30 30 3 minecraft:air
setblock -30 30 3 minecraft:chest[facing=north]{Items:[{Slot:13b,id:"donjon:cle_jaune",count:1}]}
execute positioned -30 30 3 run particle minecraft:happy_villager ~0.5 ~0.5 ~0.5 0.4 0.4 0.4 0.1 30
execute positioned -30 30 3 run playsound minecraft:entity.player.levelup master @a[distance=..40] ~ ~ ~ 1 1
execute positioned -30 30 3 run title @a[distance=..30] title {"text":"La meute est vaincue","color":"gold"}
bossbar remove atelier:suspendu_sv
"""
CADRE = ("execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"
         "execute if score #t cine matches 112.. run function atelier:suspendu_cine_fin\n")
TEXTES = ("title ", "tellraw", "actionbar", "say ")


class TestCoffreVerte(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, t in (("suspendu_sv_fin", SV_FIN), ("suspendu_cine_cadre", CADRE), ("suspendu_reset", "say reset\n")):
            (self.d / f"{nom}.mcfunction").write_text(t, encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        cv.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_fin_des_vagues_lance_la_cinematique(self):
        fin = self.lire("suspendu_sv_fin")
        self.assertIn("scoreboard players set #sv suspendu 2", fin)
        self.assertIn("bossbar remove atelier:suspendu_sv", fin)
        self.assertNotIn("-30 30 3", fin)
        self.assertIn("execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_verte", fin)
        self.assertIn("execute unless score #libre cine matches 0 run function atelier:suspendu_sv_coffre", fin)
        for mot in TEXTES:
            self.assertNotIn(mot, fin)

    def test_coffre_sans_texte(self):
        coffre = self.lire("suspendu_sv_coffre")
        self.assertIn('id:"donjon:cle_jaune"', coffre)
        self.assertLess(coffre.index("minecraft:air"), coffre.index("minecraft:chest"))
        for mot in TEXTES:
            self.assertNotIn(mot, coffre)

    def test_cinematique_sans_texte_et_branchee(self):
        scene = self.lire("suspendu_cine_verte")
        self.assertIn(f"matches {cv.APPARITION} run function atelier:suspendu_sv_coffre", scene)
        for mot in TEXTES:
            self.assertNotIn(mot, scene)
        self.assertIn(f"scoreboard players set #id cine {cv.ID}", self.lire("suspendu_cine_debut_verte"))
        self.assertIn(f"execute if score #id cine matches {cv.ID} run function atelier:suspendu_cine_verte", self.lire("suspendu_cine_cadre"))
        self.assertNotIn(cv.ID, (10, 21, 22, 23, 24, 40, 41, 42, 60, 61, 62, 63, 64))

    def test_camera_finit_pres_du_coffre(self):
        x, y, z, yaw, pitch = cv.IMAGES[-1]
        self.assertLess(((x + 29.5) ** 2 + (y - 30.5) ** 2 + (z - 3.5) ** 2) ** 0.5, 7)
        self.assertGreater(pitch, 0)

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        cv.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})


if __name__ == "__main__":
    unittest.main()
