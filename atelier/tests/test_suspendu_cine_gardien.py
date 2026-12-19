# [claude-build] Tests de atelier/scripts/suspendu_cine_gardien.py : en entrant dans la caverne, une cinematique sans texte montre le Gardien qui sort de la lave.
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_cine_gardien as cg  # noqa: E402

ANNONCE = """# [claude-build] Un joueur est arrive sur la plateforme de depart de la salle du boss.
scoreboard players set #boss suspendu 1
execute positioned 205 -58 -20 run title @a[distance=..90] times 10 60 20
execute positioned 205 -58 -20 run title @a[distance=..90] subtitle {"text":"Tenez-vous prets","color":"gray"}
execute positioned 205 -58 -20 run title @a[distance=..90] title {"text":"Le Gardien se reveille...","color":"gold"}
execute positioned 205 -58 -20 run playsound minecraft:block.beacon.power_select master @a[distance=..90] ~ ~ ~ 3 0.6
schedule function atelier:suspendu_ss3_invoque 100t
"""
CADRE = ("execute if score #id cine matches 40 run function atelier:suspendu_cine_boss\n"
         "execute unless score #id cine matches 60 unless score #id cine matches 61 unless score #id cine matches 62 unless score #id cine matches 63 "
         "unless score #id cine matches 64 if score #t cine matches 112.. run function atelier:suspendu_cine_fin\n"
         "execute if score #id cine matches 60 if score #t cine matches 212.. run function atelier:suspendu_cine_fin\n")
TEXTES = ("title ", "tellraw", "actionbar", "say ")


class TestCineGardien(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, t in (("suspendu_ss3_annonce", ANNONCE), ("suspendu_cine_cadre", CADRE), ("suspendu_reset", "say reset\n")):
            (self.d / f"{nom}.mcfunction").write_text(t, encoding="utf-8")
        sys.argv = ["x", str(self.pack)]
        cg.main()

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_annonce_lance_la_cinematique_sans_texte(self):
        a = self.lire("suspendu_ss3_annonce")
        self.assertIn("scoreboard players set #boss suspendu 1", a)
        self.assertIn("execute if score #libre cine matches 0 run function atelier:suspendu_cine_debut_gardien", a)
        self.assertIn("execute unless score #libre cine matches 0 run schedule function atelier:suspendu_ss3_invoque 100t", a)
        for mot in TEXTES:
            self.assertNotIn(mot, a)

    def test_le_gardien_apparait_pendant_la_scene(self):
        scene = self.lire("suspendu_cine_gardien")
        self.assertIn(f"matches {cg.INVOCATION} run function atelier:suspendu_ss3_invoque", scene)
        self.assertEqual(cg.DUREE, scene.count("run tp @e[type=minecraft:armor_stand,tag=cine_cam]"))
        for mot in TEXTES:
            self.assertNotIn(mot, scene)
        self.assertIn(f"scoreboard players set #id cine {cg.ID}", self.lire("suspendu_cine_debut_gardien"))

    def test_scene_plus_longue_que_les_autres(self):
        cadre = self.lire("suspendu_cine_cadre")
        self.assertIn(f"execute if score #id cine matches {cg.ID} run function atelier:suspendu_cine_gardien", cadre)
        generale = next(l for l in cadre.splitlines() if "112.." in l)
        self.assertIn(f"unless score #id cine matches {cg.ID} ", generale)                   # la fin a 112 ticks ne la coupe pas
        self.assertIn(f"execute if score #id cine matches {cg.ID} if score #t cine matches {cg.DUREE + 2}.. run function atelier:suspendu_cine_fin", cadre)
        self.assertGreater(cg.DUREE - cg.INVOCATION, 100)                                         # on voit toute la sortie de la lave (100 ticks)

    def test_deux_plans_sans_rotation_dans_chacun(self):
        ims = cg.images()
        self.assertEqual(cg.DUREE, len(ims))
        for plan in (ims[:cg.COUPE], ims[cg.COUPE:]):
            self.assertLess(max(i[4] for i in plan) - min(i[4] for i in plan), 0.01)
            self.assertLess(max(i[3] for i in plan) - min(i[3] for i in plan), 0.01)

    def test_relancer_ne_change_rien(self):
        avant = {f.name: f.read_bytes() for f in self.d.iterdir()}
        cg.main()
        self.assertEqual(avant, {f.name: f.read_bytes() for f in self.d.iterdir()})


if __name__ == "__main__":
    unittest.main()
