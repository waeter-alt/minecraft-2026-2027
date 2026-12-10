# [claude-build] Tests de atelier/scripts/suspendu_retours.py : les monstres du donjon deviennent la sentinelle de racines et l'archer d'ecorce.
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import suspendu_retours  # noqa: E402

TICK = ("execute if score #s1 suspendu matches 1 unless entity @e[type=minecraft:zombie,tag=suspendu_s1] run function atelier:suspendu_s1_fin\n")
ENNEMIS = ("summon minecraft:zombie 20 13 -40 {Tags:[\"suspendu_ss2e\"],PersistenceRequired:1b}\n"
           "summon minecraft:skeleton 21 13 -40 {Tags:[\"suspendu_ss2e\"],PersistenceRequired:1b}\n"
           "playsound minecraft:entity.zombie.ambient master @a ~ ~ ~ 2 0.7\n")
DEBUT = 'title @a title {"text":"Vainquez les 3 zombies","color":"red"}\n'
AUTRE = "summon minecraft:zombie 0 0 0\n"


class TestMonstres(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.pack = Path(self.tmp.name)
        self.d = self.pack / "data/atelier/function"
        self.d.mkdir(parents=True)
        for nom, texte in (("suspendu_tick", TICK), ("suspendu_ss2_ennemis_b", ENNEMIS), ("suspendu_s1_debut", DEBUT),
                           ("suspendu_charger", "gamerule doFireTick false\n"), ("suspendu_ss3_decrocher", "say x\n"), ("autre", AUTRE)):
            (self.d / f"{nom}.mcfunction").write_text(texte, encoding="utf-8")

    def tearDown(self):
        self.tmp.cleanup()

    def lire(self, nom):
        return (self.d / f"{nom}.mcfunction").read_text(encoding="utf-8")

    def test_plus_aucun_zombie(self):
        self.assertEqual(3, suspendu_retours.remplacer_monstres(self.d))
        for f in self.d.glob("suspendu_*.mcfunction"):
            t = f.read_text(encoding="utf-8")
            self.assertNotIn("minecraft:zombie", t, f.name)
            self.assertNotIn("minecraft:skeleton", t, f.name)
        self.assertIn("@e[type=donjon:sentinelle_racines,tag=suspendu_s1]", self.lire("suspendu_tick"))
        self.assertIn("summon donjon:archer_ecorce 21 13 -40", self.lire("suspendu_ss2_ennemis_b"))
        self.assertIn("minecraft:entity.zombie.ambient", self.lire("suspendu_ss2_ennemis_b"))   # le son reste celui du zombie
        self.assertIn("Vainquez les 3 sentinelles", self.lire("suspendu_s1_debut"))
        self.assertEqual(AUTRE, self.lire("autre"))

    def test_idempotent(self):
        sys.argv = ["x", str(self.pack)]
        suspendu_retours.main()
        avant = {f.name: f.read_text(encoding="utf-8") for f in self.d.iterdir()}
        self.assertEqual(0, suspendu_retours.remplacer_monstres(self.d))
        suspendu_retours.main()
        apres = {f.name: f.read_text(encoding="utf-8") for f in self.d.iterdir()}
        self.assertEqual(avant, apres)
        self.assertEqual(1, apres["suspendu_tick.mcfunction"].count(suspendu_retours.MARQUE))


if __name__ == "__main__":
    unittest.main()
