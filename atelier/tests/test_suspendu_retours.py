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

    def test_cloches_seulement_salle_resolue(self):
        sys.argv = ["x", str(self.pack)]
        suspendu_retours.main()
        tick = self.lire("suspendu_tick")
        for nom, coffre, cle in (("jaune", "12 13 -36", "cle_verte"), ("rouge", "153 -17 100", "cle_rouge")):    # cle prise dans son coffre
            self.assertIn(f"scoreboard players set #prise_{nom} suspendu 0", tick)
            self.assertIn(f"execute if block {coffre} minecraft:chest unless data block {coffre} Items[{{id:\"donjon:{cle}\"}}] "
                          f"run scoreboard players set #prise_{nom} suspendu 1", tick)
            self.assertLess(tick.index(f"#prise_{nom} suspendu 0"), tick.index(f"run function atelier:suspendu_cloche_{nom}"))
        for nom, condition in (("jaune", "#prise_jaune suspendu matches 1"), ("rouge", "#prise_rouge suspendu matches 1"), ("boss", "#boss suspendu matches 3")):
            pose = [l for l in tick.splitlines() if l.endswith(f"run function atelier:suspendu_cloche_{nom}")]
            retire = [l for l in tick.splitlines() if l.endswith(f"run function atelier:suspendu_cloche_{nom}_retire")]
            self.assertEqual(1, len(pose), nom)
            self.assertIn(f"if score {condition}", pose[0])
            self.assertEqual(1, len(retire), nom)
            self.assertIn(f"unless score {condition}", retire[0])
            self.assertIn(f"if score #cloche_{nom} suspendu matches 1", retire[0])
            r = self.lire(f"suspendu_cloche_{nom}_retire")
            self.assertIn(f"scoreboard players set #cloche_{nom} suspendu 0", r)
            self.assertIn("minecraft:air", r)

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
